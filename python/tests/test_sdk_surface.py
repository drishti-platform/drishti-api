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

"""The SDK's frozen surface (API 1.0): the public names of each module ``surface.txt`` lists, with their kind and signature, equal the
file. A name that leaves or changes fails; a new public name must be written into the file (``python tests/test_sdk_surface.py --write``,
reviewed like the Java ``api-surface.txt``). Standard library only."""
import importlib
import inspect
import sys
from pathlib import Path, PurePath

PYTHON = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(PYTHON))
SURFACE = PYTHON / "drishti_sdk" / "surface.txt"
#: the modules of the 1.0 surface, in the file's order
MODULES = ("drishti_sdk", "drishti_sdk.settings", "drishti_sdk.version", "drishti_sdk.client")
#: modules of which only some names are frozen (the rest of the module is not part of 1.0)
FROZEN_ONLY: dict[str, tuple[str, ...]] = {"drishti_sdk.client": ("DrishtiError", "entity_path")}      # D1: of client, only these


def _line(module: str, name: str, value) -> str:
    if inspect.isclass(value):
        bases = ", ".join(b.__name__ for b in value.__bases__)
        return f"{module} class {name}({bases}) init{inspect.signature(value.__init__)}"
    if callable(value):
        return f"{module} func {name}{inspect.signature(value)}"
    kind = "Path" if isinstance(value, PurePath) else type(value).__name__      # the same line on every platform
    return f"{module} const {name}: {kind}"


def lines() -> list[str]:
    """Today's surface, one line per public name, sorted within each module."""
    out = []
    for module in MODULES:
        m = importlib.import_module(module)
        names = FROZEN_ONLY.get(module) or tuple(getattr(m, "__all__", ()))
        out += sorted(_line(module, n, getattr(m, n)) for n in names)
    return out


def render() -> str:
    head = ["# drishti_sdk surface 1.0: the frozen Python names (drishti-api python/tests/test_sdk_surface.py --write; never by hand).",
            "# A removed or changed line is a break (2.0); a new line is added with --write and reviewed."]
    return "\n".join(head + lines()) + "\n"


def test_the_surface_equals_the_file():
    assert SURFACE.read_text(encoding="utf-8") == render(), "drishti_sdk's public names differ from surface.txt (run --write only for an addition)"


def test_every_module_names_its_public_names():
    for module in MODULES:
        m = importlib.import_module(module)
        if module in FROZEN_ONLY:
            assert all(hasattr(m, n) for n in FROZEN_ONLY[module]), module
            continue
        assert isinstance(getattr(m, "__all__", None), list), f"{module} has no __all__"
        missing = [n for n in m.__all__ if not hasattr(m, n)]
        assert not missing, f"{module}.__all__ names {missing}, which it does not define"
        public = {n for n, v in vars(m).items() if not n.startswith("_") and getattr(v, "__module__", module).startswith(module)
                  and (inspect.isclass(v) or inspect.isfunction(v))}
        assert public <= set(m.__all__), f"{module} defines public {sorted(public - set(m.__all__))} outside __all__ (name it or make it private)"


def test_settings_and_version_import_only_the_standard_library():
    """settings, version and the launchers' part are standard library only (A5 D1): every module they load is stdlib or drishti_sdk."""
    import subprocess
    code = (f"import sys; sys.path.insert(0, {str(PYTHON)!r}); before = set(sys.modules); import drishti_sdk.settings, drishti_sdk.version, drishti_sdk._launcher; "
            "new = {m.split('.')[0] for m in set(sys.modules) - before}; std = set(sys.stdlib_module_names) | {'drishti_sdk'}; "
            "print(sorted(new - std))")
    got = subprocess.run([sys.executable, "-I", "-c", code], cwd=PYTHON, capture_output=True, text=True, check=True).stdout.strip()
    assert got == "[]", got


if __name__ == "__main__":
    if sys.argv[1:] == ["--write"]:
        SURFACE.write_text(render(), encoding="utf-8")
    print(render(), end="")
