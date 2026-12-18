#!/usr/bin/env python3
# Project Drishti · Any data. Any domain. One grammar.
#
# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>.
# All rights reserved.
#
# PROPRIETARY AND CONFIDENTIAL.
#
# This file is the confidential and proprietary property of Ashutosh Sinha.
# Unauthorised copying, use, modification, distribution or disclosure of this
# file, via any medium, is strictly prohibited except with the express prior
# written permission of the copyright holder.
#
# See the LICENSE file in the root of this repository for the full terms.

"""A small Drishti client for scripts and notebooks: Python's standard library only, read-only.

    from drishti_client import Drishti
    d = Drishti("https://drishti.bank.example:18480", token="drk_…")   # a token from My account → API tokens
    d.field("trade", "MX-20000001", "mtm")                                   # 1875863.0
    d.document("trade", "MX-20000001")["legs"][0]["rate"]
    rows = d.search("TRD productType=Revolver")                         # list of dicts: kind, id, title, then the columns
    d.search("TRD where notional > 250m order by mtm desc limit 20", as_of="2026-09-29")
    d.diff("trade", "MX-20000001", "2026-09-25", "2026-09-30")              # what changed between two business dates

    python3 drishti_client.py --url … --token … search "TRD productType=Revolver" > revolvers.csv

A token reads what its owner may read, and nothing else; every call is as that user.
"""
from __future__ import annotations

import argparse
import csv
import json
import os
import sys
import urllib.error
import urllib.parse
import urllib.request


class DrishtiError(Exception):
    """The server said no: ``code`` (DRS-…), ``status`` (HTTP) and ``detail``."""

    def __init__(self, status: int, code: str, detail: str):
        super().__init__(f"{code} {detail}")
        self.status, self.code, self.detail = status, code, detail


def _entity(kind: str, id_: str) -> tuple[str, dict]:
    """``kind/id`` for a path, and its query: an id a path cannot carry (with ``/`` or ``\\``, or ``.``, ``..``, ``~``)
    goes in the query as ``id`` with ``~`` in its place, as every ``{kind}/{id}`` endpoint accepts (API_REFERENCE)."""
    k = urllib.parse.quote(kind, safe="")
    if "/" in id_ or "\\" in id_ or id_ in (".", "..", "~"):
        return f"{k}/~", {"id": id_}
    return f"{k}/{urllib.parse.quote(id_, safe='')}", {}


EARLIER_TABLE_PREFIX = "drishti."   # the prefix of table properties written before Drishti Lake (read by ``drishti_lake.props``): refused there


def connection(url: str | None = None, token: str | None = None, flight_url: str | None = None) -> tuple[str, str, str | None]:
    """The one reader of the connection settings, for a library that connects as the caller (``drishti_lake.source``): the server's
    address (``url``, else ``DRISHTI_URL``), the personal API token (else ``DRISHTI_TOKEN``) and the Flight address (else
    ``DRISHTI_FLIGHT_URL``, or none). Unlike ``Drishti`` there is no default address: a missing address or token is refused in words
    (``ValueError``)."""
    url = url or os.environ.get("DRISHTI_URL")
    if not url:
        raise ValueError("give the server's address: url=... or DRISHTI_URL")
    token = token or os.environ.get("DRISHTI_TOKEN")
    if not token:
        raise ValueError("give a personal API token: token=... or DRISHTI_TOKEN")
    return url.rstrip("/"), token, flight_url or os.environ.get("DRISHTI_FLIGHT_URL") or None


def client(url: str, token: str) -> "Drishti":
    """The HTTP client of ``url`` as the token's owner."""
    return Drishti(url, token)


class Drishti:
    """A read-only client of one server: ``url`` (else ``DRISHTI_URL``, else ``http://localhost:18480``) and a personal API
    ``token`` (else ``DRISHTI_TOKEN``); every call reads as the token's owner."""

    def __init__(self, url: str | None = None, token: str | None = None, timeout: float = 30.0):
        self.url = (url or os.environ.get("DRISHTI_URL") or "http://localhost:18480").rstrip("/")
        self.token = token or os.environ.get("DRISHTI_TOKEN")
        self.timeout = timeout

    # ---- transport ------------------------------------------------------------------------------------------------
    def _get(self, path: str, as_of: str | None = None, known_at: str | None = None, raw: bool = False, **params):
        query = urllib.parse.urlencode({k: v for k, v in params.items() if v is not None})
        req = urllib.request.Request(f"{self.url}/api/v1{path}" + (f"?{query}" if query else ""))
        if self.token:
            req.add_header("Authorization", f"Bearer {self.token}")
        if as_of:
            req.add_header("X-Drishti-As-Of", as_of)                 # a business date, YYYY-MM-DD
        if known_at:
            req.add_header("X-Drishti-Known-At", known_at)          # as known at an instant, ISO-8601
        try:
            with urllib.request.urlopen(req, timeout=self.timeout) as r:
                body = r.read().decode("utf-8")
        except urllib.error.HTTPError as e:
            try:
                p = json.loads(e.read().decode("utf-8") or "{}")
            except ValueError:
                p = {}
            raise DrishtiError(e.code, p.get("code", f"HTTP-{e.code}"), p.get("detail", e.reason)) from None
        return body if raw else json.loads(body)

    # ---- reads --------------------------------------------------------------------------------------------------
    def document(self, kind: str, id_: str, as_of: str | None = None) -> dict:
        """The entity's document as its source holds it (fields you may not see are masked)."""
        where, q = _entity(kind, id_)
        return self._get(f"/entities/{where}/raw", as_of, **q)["data"]

    def field(self, kind: str, id_: str, path: str, as_of: str | None = None) -> object:
        """One value by path: "mtm", "counterparty.name", "legs[0].rate"."""
        node = self.document(kind, id_, as_of)
        for part in path.replace("]", "").replace("[", ".").split("."):
            if part == "":
                continue
            node = node[int(part)] if isinstance(node, list) else (node or {}).get(part)
        return node

    def view(self, kind: str, id_: str, as_of: str | None = None) -> dict:
        """The view model: strip, panels and provenance, as the console shows them."""
        where, q = _entity(kind, id_)
        return self._get(f"/views/{where}", as_of, **q)

    def search(self, query: str, as_of: str | None = None) -> list[dict]:
        """A pick list or search (TRD MX-200000, TRD productType=Revolver, TRD where …): one dict per entity."""
        r = self._get("/search", as_of, q=query)
        labels = r.get("labels", {})
        return [{"kind": row["ref"]["kind"], "id": row["ref"]["id"], "title": row.get("title"),
                 **{labels.get(c, c): row["values"].get(c) for c in r.get("columns", [])}} for row in r.get("rows", [])]

    def search_csv(self, query: str, as_of: str | None = None) -> str:
        """The search as CSV text, as the console's export writes it."""
        return self._get("/search/csv", as_of, raw=True, q=query)

    def diff(self, kind: str, id_: str, date_from: str, date_to: str) -> dict:
        """What changed in an entity between two business dates."""
        where, q = _entity(kind, id_)
        return self._get(f"/history/{where}/diff", None, **{"from": date_from, "to": date_to}, **q)

    def history(self, kind: str, id_: str, days: int | None = None, range_: str | None = None, date_from: str | None = None,
                date_to: str | None = None, fields: list[str] | None = None, diff: bool = False, known_at: str | None = None) -> dict:
        """One entity over business days (rows oldest first): ``days=30`` the last 30 days with data, ``range_="3M"`` (30D, 2W, 1Y, YTD,
        MTD, QTD) or ``date_from``/``date_to``; ``diff=True`` adds each day's changes. Masks apply as in the console."""
        where, q = _entity(kind, id_)
        if days is None and range_ is None and date_from is None:
            days = 30
        return self._get(f"/history/{where}", None, days=days, range=range_, fields=",".join(fields) if fields else None,
                         diff="true" if diff else None, knownAt=known_at, **{"from": date_from, "to": date_to}, **q)

    def history_rows(self, kind: str, id_: str, **kw: object) -> list[dict]:
        """The history as one flat dict per day, newest first: ``date``, every column by its path, ``changed`` (the paths)."""
        r = self.history(kind, id_, **kw)
        return [{"date": row["date"], **(row.get("values") or {}), "changed": row.get("changed") or []} for row in reversed(r.get("rows") or [])]

    def to_pandas(self, query: str, as_of: str | None = None) -> "pandas.DataFrame":  # noqa: F821 - pandas is optional
        """The search as a pandas DataFrame (needs pandas)."""
        import pandas as pd  # noqa: PLC0415 - optional

        return pd.DataFrame(self.search(query, as_of))


def main(argv: list[str] | None = None) -> int:
    """The command line: ``search`` (CSV), ``field`` and ``document`` (JSON) on standard output; the exit code is 1 when the server says no."""
    ap = argparse.ArgumentParser(description="Read from a Drishti server with a personal API token.")
    ap.add_argument("--url", default=os.environ.get("DRISHTI_URL"))
    ap.add_argument("--token", default=os.environ.get("DRISHTI_TOKEN"), help="or DRISHTI_TOKEN")
    ap.add_argument("--as-of", help="business date, YYYY-MM-DD")
    sub = ap.add_subparsers(dest="cmd", required=True)
    s = sub.add_parser("search", help="a search or pick list, as CSV on stdout")
    s.add_argument("query")
    f = sub.add_parser("field", help="one value")
    f.add_argument("kind")
    f.add_argument("id")
    f.add_argument("path")
    g = sub.add_parser("document", help="an entity's document as JSON")
    g.add_argument("kind")
    g.add_argument("id")
    a = ap.parse_args(argv)
    d = Drishti(a.url, a.token)
    try:
        if a.cmd == "search":
            rows = d.search(a.query, a.as_of)
            if rows:
                w = csv.DictWriter(sys.stdout, fieldnames=list(rows[0]))
                w.writeheader()
                w.writerows(rows)
        elif a.cmd == "field":
            print(json.dumps(d.field(a.kind, a.id, a.path, a.as_of)))
        else:
            print(json.dumps(d.document(a.kind, a.id, a.as_of), indent=2))
    except DrishtiError as e:
        print(f"{e.code} {e.detail}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
