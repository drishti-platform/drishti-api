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

"""The product version, read from its one home: ``.mvn/maven.config`` (``-Drevision=<version>``) of the install, the file Maven reads for
the ``${revision}`` in every pom (API 1.0, frozen: the names in ``drishti_sdk/surface.txt``). The caller names the file it asks from (``start``): the root is the nearest of the three folders above it that
holds the version file, never further up (a console copied into a folder inside another checkout has no version of its own). Standard
library only."""
from __future__ import annotations

import re
from pathlib import Path

__all__ = ["root", "current"]

#: the version file, relative to the install root
_CONFIG = Path(".mvn") / "maven.config"
_REVISION = re.compile(r"-Drevision=(\S+)")


def root(start: Path) -> Path | None:
    """The repository (or install) root: the nearest of the three folders above ``start`` that holds the version file; None when there is
    none. Never further up: the files that ask sit at most two folders below the root (``drishti-console/core/``, ``tools/``)."""
    here = Path(start).resolve()
    for folder in here.parents[:3]:
        if (folder / _CONFIG).is_file():
            return folder
    return None


def current(start: Path, default: str = "dev") -> str:
    """The version in the version file above ``start``, or ``default`` when there is no such file (a copy of the console alone)."""
    base = root(start)
    if base is None:
        return default
    found = _REVISION.search((base / _CONFIG).read_text(encoding="utf-8"))
    return found.group(1) if found else default
