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

"""The Drishti client's shared part. API 1.0 freezes two names of this module (``surface.txt``): ``DrishtiError``, the one error a
refused call raises (the server's code, the HTTP status and the detail), and ``entity_path``, the one rule that turns a kind and an id
into the path of a ``{kind}/{id}`` endpoint. ``drishti_client`` (the script and notebook client) imports both. Standard library only:
nothing here imports ``httpx`` (a transport that needs it is not part of 1.0)."""
from __future__ import annotations

import urllib.parse

__all__ = ["DrishtiError", "entity_path"]


class DrishtiError(Exception):
    """The server said no: ``code`` (DRS-…), ``status`` (HTTP) and ``detail``."""

    def __init__(self, status: int, code: str, detail: str):
        super().__init__(f"{code} {detail}")
        self.status, self.code, self.detail = status, code, detail


def entity_path(kind: str, id_: str) -> tuple[str, dict]:
    """``kind/id`` for a path, and its query: an id a path cannot carry (with ``/`` or ``\\``, or ``.``, ``..``, ``~``) goes in the query
    as ``id`` with ``~`` in its place, as every ``{kind}/{id}`` endpoint accepts (API_REFERENCE)."""
    k = urllib.parse.quote(kind, safe="")
    if "/" in id_ or "\\" in id_ or id_ in (".", "..", "~"):
        return f"{k}/~", {"id": id_}
    return f"{k}/{urllib.parse.quote(id_, safe='')}", {}
