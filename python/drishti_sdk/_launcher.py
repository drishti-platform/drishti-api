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

"""The launchers' part of the settings rules: what ``drishti.py`` and the console's own start read from the command line and the
environment before any settings file (``--settings``, ``--profile``), the retired names of the server's address, and the trust rule of
the launch roots. Internal to the two launchers of the framework: outside the API 1.0 promise (``drishti_sdk/surface.txt`` does not list
it). Standard library only."""
from __future__ import annotations

from pathlib import Path

from drishti_sdk.settings._format import _HOME_PLACEHOLDER as HOME_PLACEHOLDER
from drishti_sdk.settings._format import SettingsError, home_value

__all__ = ["pop_option", "pop_profile", "HOME_PLACEHOLDER", "RETIRED_ENV", "retired_env", "NO_DEFAULT_TARGET", "names_home", "ROOT_VARS",
           "inside", "foreign_vars", "drop_foreign_vars"]


def pop_option(argv: list[str]) -> tuple[list[str], str | None]:
    """``argv`` without ``--settings <path>`` / ``--settings=<path>``, and the value (None when absent; not yet checked)."""
    rest: list[str] = []
    path = None
    it = iter(argv)
    for a in it:
        if a == "--settings":
            path = next(it, None)
            if path is None:
                raise SettingsError("--settings needs the absolute path of the settings file")
        elif a.startswith("--settings="):
            path = a.split("=", 1)[1]
        else:
            rest.append(a)
    return rest, path


def pop_profile(argv: list[str]) -> tuple[list[str], list[str]]:
    """``argv`` without ``--profile <name>`` / ``--profile=<name>`` (repeatable, or comma-joined), and the names in order."""
    rest: list[str] = []
    names: list[str] = []
    it = iter(argv)
    for a in it:
        if a == "--profile":
            v = next(it, None)
            if v is None:
                raise SettingsError("--profile needs a name (demo, samples, qa)")
            names += [x.strip() for x in v.split(",") if x.strip()]
        elif a.startswith("--profile="):
            names += [x.strip() for x in a.split("=", 1)[1].split(",") if x.strip()]
        else:
            rest.append(a)
    return rest, names


#: the retired environment names of the server's address (R2, docs/admin/PRODUCTION_STANDARD.md rule R2), each with its one replacement:
#: no alias is read; a process that finds one set refuses to start (the console, ``drishti.py``) and names the replacement.
RETIRED_ENV = {"DRISHTI_BACKEND_URL": "DRISHTI_SERVER", "DRISHTI_BACKEND_URLS": "DRISHTI_SERVERS", "DRISHTI_SERVER_URL": "DRISHTI_SERVER",
               "DRISHTI_NODE_URL": "DRISHTI_SERVER", "DRISHTI_SIGNAL_URL": "DRISHTI_SERVER"}


def retired_env(environ) -> list[str]:
    """One line for each retired name set (non-blank) in ``environ``, naming its replacement; empty when none is."""
    return [f"{old} is a retired name and is not read. Fix: rename it to {new} (docs/admin/PRODUCTION_STANDARD.md, rule R2)"
            for old, new in RETIRED_ENV.items() if str(environ.get(old) or "").strip()]


#: what a command or the console says under the production profile when nothing names the server it would talk to (R1)
NO_DEFAULT_TARGET = ("no server is named under the production profile: {who} has no default server. Fix: give --server, set DRISHTI_SERVER, "
                     "or name it in the settings file (console.backend.url); docs/admin/PRODUCTION_STANDARD.md, rule R1")


def names_home(entries: dict, home) -> bool:
    """True when a settings file's ``drishti.home`` names ``home`` (this checkout): the ONE test of "is this file mine", for the tools'
    default settings file, the bare console and a launcher's file (FIRST_RUN_ROBUSTNESS.md F4, R6). A file naming another folder, or none,
    is not this checkout's: its roots are never followed."""
    import os
    named = (entries.get("drishti.home") or "").strip()
    if not named:
        return False
    norm = lambda p: os.path.normcase(os.path.normpath(str(Path(p).expanduser().absolute()))).rstrip("\\/")
    try:
        if Path(named).exists() and os.path.samefile(named, home):
            return True
    except OSError:
        pass
    return norm(named) == norm(home)


#: every DRISHTI_* variable that names a folder (an old ``setx`` naming a folder outside this checkout is never followed)
ROOT_VARS = ("DRISHTI_HOME", "DRISHTI_DATA_DIR", "DRISHTI_MODULES_HOME", "DRISHTI_LIB_PATH", "DRISHTI_TMP_DIR")


def inside(path, root, flavour=None) -> bool:
    """Whether ``path`` is ``root`` or under it, compared as text in the platform's own way (``flavour``: ``ntpath`` or ``posixpath``,
    default this machine's ``os.path``): case and separators as Windows treats them on Windows. Nothing is resolved on the disk."""
    import os
    f = flavour or os.path

    def norm(x) -> str:
        return f.normcase(f.normpath(f.expanduser(str(x)))).rstrip("\\/") or f.sep
    p, r = norm(path), norm(root)
    return p == r or p.startswith(r + f.sep)


def foreign_vars(environ, home, flavour=None) -> list[tuple[str, str]]:
    """The ``DRISHTI_*`` folder variables (:data:`ROOT_VARS`) whose value names a folder outside ``home`` (this checkout): (name, value),
    in order. An old ``setx`` from an earlier copy: setup reports each as a WARNING and never uses it."""
    out = []
    for n in ROOT_VARS:
        v = (environ.get(n) or "").strip()
        if v and not inside(v, home, flavour):
            out.append((n, v))
    return out


def drop_foreign_vars(environ, home, entries: dict, scratch: str | None = None) -> list[str]:
    """The trust rule (FIRST_RUN_ROBUSTNESS.md R5), one for ``drishti.py`` and the console run directly: every ``DRISHTI_*`` folder
    variable naming a folder outside ``home`` is removed from ``environ``, unless it lies under ``scratch`` (the system temp folder: a
    test's run) or is the very folder the accepted settings file's ``entries`` name for it. Returns one ``[WARN]`` line per variable."""
    said = []
    for name, value in foreign_vars(environ, home):
        mine = home_value(str(entries.get(name.lower().replace("_", ".")) or "").strip(), home)
        if scratch and inside(value, scratch) or mine and inside(value, mine) and inside(mine, value):
            continue
        said.append(f"[WARN] {name}={value} names a folder outside this checkout: ignored (a settings file named with --settings may "
                    "point elsewhere); you may delete the variable")
        environ.pop(name, None)
    return said
