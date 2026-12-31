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

"""The review rules of a browser function (drishti_sdk/_browser_python.py: Drishti Elements' drishti-python, preview), the one home the
console and ``drishti.py module check|verify`` both ask: each rule refuses in words, a good function passes, a malformed declaration is
refused alone and never takes the module's other functions down, and the module imports the standard library only."""
import subprocess
import sys
import textwrap
from pathlib import Path

import pytest

PYTHON = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(PYTHON))
from drishti_sdk import _browser_python as B  # noqa: E402

GOOD = textwrap.dedent('''\
    # Copyright (c) 2026 the publisher. All rights reserved.
    """A browser preview of a quantile."""
    import math

    import numpy as np

    RULE = "R7"


    def _sorted(x):
        return np.sort(np.asarray(x, dtype=np.float64))


    def var_preview(pnl, level):
        s = _sorted(pnl)
        return {"var": float(-s[max(0, math.floor((1 - level) * len(s)) - 1)]), "tail": s[:3]}
    ''')


def _module(tmp: Path, source: str = GOOD, **decl):
    """A module folder with one browser function and its manifest (as its reader has it: a mapping)."""
    folder = tmp / "risk"
    (folder / "browser").mkdir(parents=True, exist_ok=True)
    (folder / "browser" / "var_preview.py").write_text(source, encoding="utf-8")
    (folder / "browser" / "var_preview.vectors.json").write_text('{"cases": []}', encoding="utf-8")
    d = {"name": "var_preview", "file": "browser/var_preview.py", "packages": ["numpy"], "in": {"pnl": "float64[]", "level": "number"},
         "out": {"var": "number", "tail": "float64[]"}, "timeoutMs": 2000, "vectors": "browser/var_preview.vectors.json"}
    d.update({k: v for k, v in decl.items()})
    for k in [k for k, v in d.items() if v is None]:
        del d[k]
    return folder, {"id": "risk", "version": "1.0.0", "browser": {"python": [d]}}


@pytest.mark.parametrize("change, said", [
    ({"source": GOOD.replace("import math", "import os")}, "imports os"),
    ({"source": GOOD.replace("import math", "import js")}, "imports js"),
    ({"source": GOOD.replace("import math", "import pyodide")}, "imports pyodide"),
    ({"source": GOOD.replace("import math", "from importlib import import_module")}, "imports from importlib"),
    ({"source": GOOD.replace("import math", "import ctypes")}, "imports ctypes"),
    ({"source": GOOD.replace("import math", "import sys")}, "imports sys"),
    ({"source": GOOD.replace("import math", "import io")}, "imports io"),
    ({"source": GOOD.replace("s = _sorted(pnl)", "s = eval('_sorted(pnl)')")}, "names eval"),
    ({"source": GOOD.replace("s = _sorted(pnl)", "exec('1'); s = _sorted(pnl)")}, "names exec"),
    ({"source": GOOD.replace("s = _sorted(pnl)", "compile('1', 'x', 'eval'); s = _sorted(pnl)")}, "names compile"),
    ({"source": GOOD.replace("s = _sorted(pnl)", "open('/etc/passwd'); s = _sorted(pnl)")}, "names open"),
    ({"source": GOOD.replace("s = _sorted(pnl)", "__import__('os'); s = _sorted(pnl)")}, "names __import__"),
    ({"source": GOOD.replace("s = _sorted(pnl)", "s = _sorted(pnl).__class__")}, "reaches __class__"),
    ({"source": GOOD.replace('RULE = "R7"', "cache = {}")}, "module state besides constants"),
    ({"source": GOOD.replace('RULE = "R7"', "RULE = np.zeros(3)")}, "module state besides constants"),
    ({"source": GOOD.replace('RULE = "R7"', "CACHE = {}")}, "module state besides constants"),
    ({"source": GOOD.replace('RULE = "R7"', "CACHE = []")}, "module state besides constants"),
    ({"source": GOOD.replace('RULE = "R7"', "CACHE = {1, 2}")}, "module state besides constants"),
    ({"source": GOOD.replace("import math", "import math\nimport statistics").replace("s = _sorted(pnl)", "statistics.sys.modules['js']; s = _sorted(pnl)")}, "reaches sys"),
    ({"source": GOOD.replace("import math", "import math\nimport statistics").replace("s = _sorted(pnl)", "m = statistics.modules; s = _sorted(pnl)")}, "reaches modules"),
    ({"source": GOOD.replace("s = _sorted(pnl)", "x = level.meta_path[-1].jsproxies; s = _sorted(pnl)")}, "reaches meta_path"),
    ({"source": GOOD.replace("import math", "from operator import attrgetter")}, "imports attrgetter"),
    ({"source": GOOD.replace("import math", "import operator").replace("s = _sorted(pnl)", "f = operator.attrgetter('x'); s = _sorted(pnl)")}, "reaches attrgetter"),
    ({"source": GOOD + "\n\ndef other(x):\n    global RULE\n    return x\n"}, "global state"),
    # every listed route past the review
    ({"source": GOOD + "\n\ndef other(x):\n    match x:\n        case object(real=m):\n            return m\n    return 0\n"}, "match"),
    ({"source": GOOD.replace("s = _sorted(pnl)", "b = (i for i in ()).gi_frame; s = _sorted(pnl)")}, "reaches gi_frame"),
    ({"source": GOOD.replace("s = _sorted(pnl)", "b = level.f_builtins; s = _sorted(pnl)")}, "reaches f_builtins"),
    ({"source": GOOD.replace("s = _sorted(pnl)", "b = level.tb_frame; s = _sorted(pnl)")}, "reaches tb_frame"),
    ({"source": GOOD.replace("s = _sorted(pnl)", "b = level.cr_frame; s = _sorted(pnl)")}, "reaches cr_frame"),
    ({"source": GOOD.replace("import math", "import math\nimport collections").replace("s = _sorted(pnl)", "m = collections._sys; s = _sorted(pnl)")}, "reaches _sys"),
    ({"source": GOOD.replace("import math", "import math\nimport dataclasses").replace("s = _sorted(pnl)", "m = dataclasses.inspect; s = _sorted(pnl)")}, "reaches inspect"),
    ({"source": GOOD.replace("s = _sorted(pnl)", "m = np.ctypeslib; s = _sorted(pnl)")}, "reaches ctypeslib"),
    ({"source": GOOD.replace("import math", "from operator import *")}, "imports *"),
    ({"source": GOOD.replace("import math", "from collections import _sys")}, "imports _sys"),
    ({"source": GOOD.replace("import math", "import math\nimport typing").replace("s = _sorted(pnl)", "h = typing.get_type_hints(level); s = _sorted(pnl)")}, "reaches get_type_hints"),
    ({"source": GOOD.replace("import math", "from typing import get_type_hints")}, "imports get_type_hints"),
    ({"source": GOOD.replace("import math", "from dataclasses import inspect")}, "imports inspect"),
    ({"source": GOOD.replace("import math", "import math\nimport functools").replace("s = _sorted(pnl)", "t = functools.types; s = _sorted(pnl)")}, "reaches types"),
    ({"source": GOOD.replace("s = _sorted(pnl)", "g = gc; s = _sorted(pnl)")}, "names gc"),
    ({"source": GOOD.replace("s = _sorted(pnl)", "p = pickle; s = _sorted(pnl)")}, "names pickle"),
    ({"source": GOOD.replace("import math", "import math as inspect")}, "imports as inspect"),
    ({"source": GOOD.replace("def var_preview(pnl, level)", "def var_preview(pnl, level, extra)")}, "does not take exactly the declared in"),
    ({"source": GOOD.replace("def var_preview", "def var_preview2")}, "has no public function var_preview"),
    ({"source": GOOD + "#" * (21 * 1024)}, "larger than 20 KB"),
    ({"source": "def var_preview(pnl, level:\n"}, "does not parse"),
    ({"packages": ["pandas"]}, "package pandas is not in the runtime"),
    ({"packages": ["micropip"]}, "package micropip is not in the runtime"),
    ({"in": {"pnl": "float128[]", "level": "number"}}, "in is a mapping"),
    ({"out": "frame"}, "out is a kind"),
    ({"timeoutMs": 600000}, "timeoutMs"),
    ({"mirrors": "somewhere:quantile"}, "mirrors names a drishti-math function"),
    ({"vectors": None}, "carries vectors"),
    ({"vectors": "browser/missing.json"}, "vectors browser/missing.json is not in the module"),
    ({"file": "../outside.py"}, "file is a .py path inside the module"),
    ({"file": "browser/absent.py"}, "is not in the module"),
    ({"name": "Var-Preview"}, "a Python function name"),
])
def test_each_rule_is_refused_in_words(tmp_path, change, said):
    source = change.pop("source", GOOD)
    folder, manifest = _module(tmp_path, source, **change)
    found = B.problems(folder, manifest)
    assert len(found) == 1
    why = next(iter(found.values()))
    assert any(said in w for w in why), why


def test_the_good_function_passes(tmp_path):
    folder, manifest = _module(tmp_path)
    assert B.problems(folder, manifest) == {"var_preview": []}


def test_a_malformed_declaration_is_refused_alone(tmp_path):
    folder, manifest = _module(tmp_path)
    assert B.problems(folder, {"id": "broken", "browser": {"python": {"name": "x"}}}) == {"browser.python": ["browser.python is a list of function declarations"]}
    assert B.problems(folder, ["just", "a list"]) == {"manifest": ["it is not a mapping"]}
    assert B.problems(folder, {"id": "none"}) == {}
    manifest["browser"]["python"] += ["not a mapping", {"name": "odd", "file": "browser/var_preview.py", "packages": 5, "in": ["pnl"], "out": {"x": 1},
                                                        "vectors": 7}]
    found = B.problems(folder, manifest)
    assert found["var_preview"] == [] and found["entry 2"] and found["odd"]
    assert any("packages is a list" in w for w in found["odd"]) and any("vectors is a path" in w for w in found["odd"])
    manifest["browser"]["python"].append(dict(manifest["browser"]["python"][0]))
    assert "var_preview is declared twice" in B.problems(folder, manifest)["var_preview"]


def test_the_rules_import_the_standard_library_only():
    code = (f"import sys; sys.path.insert(0, {str(PYTHON)!r}); before = set(sys.modules); import drishti_sdk._browser_python; "
            "new = {m.split('.')[0] for m in set(sys.modules) - before}; std = set(sys.stdlib_module_names) | {'drishti_sdk'}; print(sorted(new - std))")
    assert subprocess.run([sys.executable, "-I", "-c", code], cwd=PYTHON, capture_output=True, text=True, check=True).stdout.strip() == "[]"
