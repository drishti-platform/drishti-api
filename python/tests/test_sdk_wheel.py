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
"""The one wheel of drishti-api's Python part (distribution ``drishti-client``, part of the API 1.0 promise): built by the pinned hatchling
from exactly three top-level names, ``drishti_client``, ``drishti_flight`` and ``drishti_sdk`` (with its ``surface.txt``). The framework
pins the wheel's bytes by SHA-256 (``lib/api-wheel.pin``; ``tools/test_sdkwheel.py``)."""
import tomllib
from pathlib import Path

PYTHON = Path(__file__).resolve().parents[1]


def _project() -> dict:
    return tomllib.loads((PYTHON / "pyproject.toml").read_text(encoding="utf-8"))


def test_the_build_backend_is_the_pinned_hatchling():
    build = _project()["build-system"]
    assert build["requires"] == ["hatchling==1.32.3"] and build["build-backend"] == "hatchling.build"


def test_the_wheel_carries_the_three_names_and_the_surface():
    p = _project()
    assert p["project"]["name"] == "drishti-client" and p["project"]["dependencies"] == []
    assert p["tool"]["hatch"]["build"]["targets"]["wheel"]["only-include"] == ["drishti_client.py", "drishti_flight.py", "drishti_sdk"]
    assert (PYTHON / "drishti_sdk" / "surface.txt").is_file()                  # inside the package folder, so inside the wheel
    assert {f.name for f in PYTHON.glob("drishti_sdk/**/*.py")} >= {"__init__.py", "_launcher.py", "client.py", "version.py"}
