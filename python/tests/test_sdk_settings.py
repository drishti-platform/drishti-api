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

"""drishti_sdk.settings and drishti_sdk.version: the format, the layers of one install (DRISHTI_ENVS) and the precedence a caller builds
from them (command line > environment > file > default). Standard library only."""
import sys
from pathlib import Path

import pytest

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from drishti_sdk import _launcher as launch  # noqa: E402
from drishti_sdk import settings as s  # noqa: E402
from drishti_sdk import version as v  # noqa: E402


@pytest.fixture
def envs(tmp_path, monkeypatch):
    folder = tmp_path / "envs"
    folder.mkdir()
    (folder / "base.ini").write_text("drishti.data.dir=/d\nserver.port=1\n", encoding="utf-8")
    (folder / "acme.ini").write_text("[acme]\ndrishti.modules.home=/fw/modules,/app/modules\nserver.port=2\n", encoding="utf-8")
    (folder / "secrets.ini").write_text("[db.store]\npassword=x\n", encoding="utf-8")
    monkeypatch.setenv("DRISHTI_ENVS", str(folder))
    return folder


# -- the format -----------------------------------------------------------------------------------------------------------------------
def test_entries_sections_comments_and_a_byte_order_mark(tmp_path):
    f = tmp_path / "a.ini"
    f.write_text("﻿# c\n; c\n[paths]\ndrishti.data.dir = /x/y\n\n[lake.demo]\nroot=/r\n[more]\na.b=1=2\n", encoding="utf-8")
    assert s.read(f) == {"drishti.data.dir": "/x/y", "lake.demo.root": "/r", "a.b": "1=2"}


def test_a_later_file_beats_an_earlier_one(tmp_path):
    a, b = tmp_path / "a.ini", tmp_path / "b.ini"
    a.write_text("x=1\ny=1\n", encoding="utf-8")
    b.write_text("y=2\n", encoding="utf-8")
    assert s.read_all(f"{a}, {b}") == {"x": "1", "y": "2"}
    assert s.files(f"{a},,{b}") == [a, b]


def test_relative_missing_and_bad_lines_are_refused_in_words(tmp_path):
    with pytest.raises(s.SettingsError, match="absolute"):
        s.check("drishti.ini")
    with pytest.raises(s.SettingsError, match="not a file"):
        s.check(tmp_path / "nope.ini")
    bad = tmp_path / "bad.ini"
    bad.write_text("ok=1\nno equals here\n", encoding="utf-8")
    with pytest.raises(s.SettingsError, match=r"bad\.ini:2: expected key=value"):
        s.read(bad)


def test_the_command_line_option_and_profiles(tmp_path):            # --settings and --profile: the launchers' part (drishti_sdk._launcher)
    assert launch.pop_option(["a", "--settings", "/x.ini", "b"]) == (["a", "b"], "/x.ini")
    assert launch.pop_option(["--settings=/y.ini"]) == ([], "/y.ini")
    assert launch.pop_option(["a"]) == (["a"], None)
    with pytest.raises(s.SettingsError, match="absolute path"):
        launch.pop_option(["--settings"])
    assert launch.pop_profile(["--profile", "demo,qa", "x", "--profile=samples"]) == (["x"], ["demo", "qa", "samples"])
    home = tmp_path / "home"
    (home / "config" / "profiles").mkdir(parents=True)
    (home / "config" / "profiles" / "demo.ini").write_text("server.port=18580\n", encoding="utf-8")
    demo = str(s.profile_path(home, "demo"))
    assert s.with_profiles("/base.ini", home, ["demo", "demo"]) == f"/base.ini,{demo}"
    with pytest.raises(s.SettingsError, match="the profiles: demo"):
        s.profile_path(home, "nope")
    with pytest.raises(s.SettingsError, match="a profile is a name"):
        s.profile_path(home, "../x")
    assert s.home_value("${drishti.home}/data", home) == f"{home.resolve().as_posix()}/data"
    assert s.home_value("/abs/data", home) == "/abs/data"


def test_the_server_address_and_the_retired_names():
    assert s.server_url({"console.backend.url": "http://h:1/"}) == "http://h:1"
    assert s.server_url({"server.port": "18580"}, "h") == "http://h:18580"
    assert s.server_url({}) is None                                              # the caller's default (no implicit server)
    lines = launch.retired_env({"DRISHTI_BACKEND_URL": "x", "DRISHTI_SERVER": "y", "DRISHTI_NODE_URL": " "})
    assert len(lines) == 1 and "rename it to DRISHTI_SERVER" in lines[0]
    assert "{who}" in launch.NO_DEFAULT_TARGET and s.SERVER_KEY == "console.backend.url"


def test_the_trust_rule_of_the_launch_roots(tmp_path):
    home = tmp_path / "home"
    assert launch.inside(home / "a", home) and not launch.inside(tmp_path / "other", home)
    env = {"DRISHTI_DATA_DIR": str(tmp_path / "elsewhere"), "DRISHTI_HOME": str(home), "DRISHTI_LIB_PATH": str(tmp_path / "named")}
    assert launch.foreign_vars(env, home) == [("DRISHTI_DATA_DIR", str(tmp_path / "elsewhere")), ("DRISHTI_LIB_PATH", str(tmp_path / "named"))]
    said = launch.drop_foreign_vars(env, home, {"drishti.lib.path": str(tmp_path / "named")})       # the file names it: kept
    assert env == {"DRISHTI_HOME": str(home), "DRISHTI_LIB_PATH": str(tmp_path / "named")} and len(said) == 1
    assert launch.names_home({"drishti.home": str(home)}, home) and not launch.names_home({}, home)


# -- the layers of one install --------------------------------------------------------------------------------------------------------
def test_layers_in_order_and_the_application_file_wins(envs):
    assert [f.name for f in s.layered("acme")] == ["base.ini", "acme.ini", "secrets.ini"]
    assert [f.name for f in s.layered()] == ["base.ini", "secrets.ini"]
    keys = s.read_all(s.named("acme"))
    assert keys["server.port"] == "2" and keys["drishti.modules.home"] == "/fw/modules,/app/modules" and keys["db.store.password"] == "x"


def test_precedence_command_line_then_environment_then_file_then_default(envs, monkeypatch):
    """The rule every caller builds from these parts: an option given beats DRISHTI_SERVER, which beats the files, which beat the default."""
    def server(argv, environ):
        entries = s.read_all(s.named("acme", environ=environ))
        given = dict(a.split("=", 1) for a in argv if a.startswith("--server="))
        return given.get("--server") or environ.get("DRISHTI_SERVER") or s.server_url(entries, "h") or "no server"
    env = {"DRISHTI_ENVS": str(envs)}
    assert server([], env) == "http://h:2"                                           # the files: acme.ini beats base.ini
    assert server([], {**env, "DRISHTI_SERVER": "http://env:9"}) == "http://env:9"
    assert server(["--server=http://cli:8"], {**env, "DRISHTI_SERVER": "http://env:9"}) == "http://cli:8"
    (envs / "base.ini").write_text("drishti.data.dir=/d\n", encoding="utf-8")
    (envs / "acme.ini").write_text("[acme]\n", encoding="utf-8")
    assert server([], env) == "no server"                                            # the default


def test_secrets_optional_but_base_and_app_required(envs):
    (envs / "secrets.ini").unlink()
    assert [f.name for f in s.layered("acme")] == ["base.ini", "acme.ini"]
    with pytest.raises(s.LayerError, match=r"beta\.ini is missing"):
        s.layered("beta")
    (envs / "base.ini").unlink()
    with pytest.raises(s.LayerError, match=r"base\.ini is missing"):
        s.layered("acme")
    assert issubclass(s.LayerError, s.SettingsError)


def test_unset_or_relative_envs_refused(monkeypatch):
    monkeypatch.delenv("DRISHTI_ENVS", raising=False)
    with pytest.raises(s.LayerError, match="DRISHTI_ENVS is not set"):
        s.layered("acme")
    monkeypatch.setenv("DRISHTI_ENVS", "relative/dir")
    with pytest.raises(s.LayerError, match="not an absolute path"):
        s.envs_dir()


@pytest.mark.parametrize("name", ["base", "secrets", "console", "dev", "Acme", "_", "_a", "1", "", "asset-management"])
def test_bad_app_names_refused(name):
    with pytest.raises(s.LayerError):
        s.check_app(name)


def test_write_app_writes_only_its_own_file_and_refuses_install_keys(envs):
    before = {f.name: f.read_text(encoding="utf-8") for f in envs.iterdir()}
    target = s.write_app("beta", {"drishti.modules.home": "/fw/m,/g/m", "drishti.distribution": "/g/d.yaml"}, modules=["beta"])
    assert target == envs / "beta.ini" and s.read(target)["drishti.modules.home"] == "/fw/m,/g/m"
    assert {f.name: f.read_text(encoding="utf-8") for f in envs.iterdir() if f.name != "beta.ini"} == before
    with pytest.raises(s.LayerError, match="only its own settings file"):
        s.write_app("acme", {"drishti.distribution": "/d.yaml"}, modules=["beta"])
    for key, home in (("drishti.data.dir", "base.ini"), ("server.port", "base.ini"), ("db.store.password", "secrets.ini")):
        with pytest.raises(s.LayerError, match=home):
            s.write_app("acme", {key: "/x"})
    with pytest.raises(s.LayerError, match="absolute"):
        s.write_app("acme", {"drishti.engine-lib.path": "rel/engines"})
    (envs / "acme.ini").write_text("drishti.data.dir=/x\ndrishti.distribution=/d\n", encoding="utf-8")
    assert s.app_problems(envs / "acme.ini") == [f"{envs / 'acme.ini'}: drishti.data.dir does not belong in an application file; put it in base.ini"]


# -- the version ----------------------------------------------------------------------------------------------------------------------
def test_the_version_is_read_from_the_nearest_version_file_at_most_three_folders_up(tmp_path):
    (tmp_path / "r" / ".mvn").mkdir(parents=True)
    (tmp_path / "r" / ".mvn" / "maven.config").write_text("-Drevision=2.9.11.i12 -B\n", encoding="utf-8")
    assert v.current(tmp_path / "r" / "tools" / "x.py") == "2.9.11.i12"
    assert v.root(tmp_path / "r" / "a" / "b" / "x.py") == tmp_path / "r"
    assert v.current(tmp_path / "r" / "a" / "b" / "c" / "x.py", default="") == ""        # never further up than three folders
