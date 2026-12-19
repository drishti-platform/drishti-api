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

"""drishti_sdk.client, the frozen part (API 1.0): ``DrishtiError`` and ``entity_path``, and drishti_client using exactly these (one error
type, one entity-path rule), with no ``httpx`` anywhere on its import path."""
import subprocess
import sys
from pathlib import Path

import pytest

PYTHON = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(PYTHON))
import drishti_client  # noqa: E402
from drishti_sdk.client import DrishtiError, entity_path  # noqa: E402


def test_the_error_carries_status_code_and_detail():
    e = DrishtiError(404, "DRS-4040", "no trade T-9")
    assert (e.status, e.code, e.detail) == (404, "DRS-4040", "no trade T-9")
    assert str(e) == "DRS-4040 no trade T-9" and isinstance(e, Exception)
    with pytest.raises(DrishtiError, match="DRS-5010"):
        raise DrishtiError(401, "DRS-5010", "API token unknown")


@pytest.mark.parametrize("kind,id_,path,query", [
    ("trade", "MX-20000001", "trade/MX-20000001", {}),
    ("trade", "a b", "trade/a%20b", {}),                                  # a space is quoted
    ("trade", "x?y#z%", "trade/x%3Fy%23z%25", {}),                        # query and fragment marks are quoted
    ("trade", "€1", "trade/%E2%82%AC1", {}),                              # UTF-8
    ("my kind", "1", "my%20kind/1", {}),                                  # the kind is quoted too
    ("a/b", "1", "a%2Fb/1", {}),                                          # a slash in a kind never splits the path
    ("trade", "A/B", "trade/~", {"id": "A/B"}),                           # an id a path cannot carry goes in the query
    ("trade", "A\\B", "trade/~", {"id": "A\\B"}),
    ("trade", ".", "trade/~", {"id": "."}),
    ("trade", "..", "trade/~", {"id": ".."}),
    ("trade", "~", "trade/~", {"id": "~"}),
    ("trade", "...", "trade/...", {}),                                    # only the three dot names are special
])
def test_entity_path_for_every_case(kind, id_, path, query):
    assert entity_path(kind, id_) == (path, query)


def test_drishti_client_uses_the_one_error_type_and_the_one_path_rule():
    assert drishti_client.DrishtiError is DrishtiError
    assert drishti_client._entity is entity_path


def test_drishti_client_imports_with_httpx_blocked():
    """``sys.modules['httpx'] = None`` makes any import of httpx fail: drishti_client and drishti_sdk.client still import."""
    code = (f"import sys; sys.path.insert(0, {str(PYTHON)!r}); sys.modules['httpx'] = None; "
            "import drishti_client, drishti_sdk.client; print('ok', 'httpx' in sys.modules and sys.modules['httpx'] is None)")
    got = subprocess.run([sys.executable, "-I", "-c", code], capture_output=True, text=True)
    assert got.returncode == 0 and got.stdout.strip() == "ok True", got.stderr
