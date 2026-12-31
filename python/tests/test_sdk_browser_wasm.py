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

"""The rules and the build step of a browser kernel file (drishti_sdk/_browser_wasm.py), the one home ``drishti.py module pack|check``
and the console ask: each static rule refuses its hand-made fixture in words (the files drishti-math's checker reads), the declarations
are checked, the SHA-256 lands in its row and nothing else moves, and the build step verifies, stops on other bytes, or says "not
verified" without a toolchain (a fake ``cargo`` stands in for Rust here; the real build is proven where a crate lives)."""
import hashlib
import json
import os
import stat
import subprocess
import sys
import textwrap
from pathlib import Path

import pytest

PYTHON = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(PYTHON))
from drishti_sdk import _browser_wasm as W  # noqa: E402

FIXTURES = Path(__file__).resolve().parent / "fixtures" / "wasm-refusals"
VALID = (FIXTURES / "valid.wasm").read_bytes()

EXPECT = {
    "import.wasm": "it has 1 imports",
    "start.wasm": "it has a start section",
    "no-maximum.wasm": "its memory has no declared maximum",
    "maximum-too-large.wasm": "is above 1073741824",
    "shared-memory.wasm": "its memory is shared",
    "memory64.wasm": "Memory64",
    "foreign-export.wasm": "foreign ['spin']",
    "export-wrong-kind.wasm": "the export memory is of kind 0, not a memory",
    "export-wrong-signature.wasm": "the export dr_alloc has the signature",
    "export-function-as-global.wasm": "the export dr_call is of kind 3, not a function",
    "simd-opcode.wasm": "function 1 uses SIMD",
    "atomics-opcode.wasm": "function 1 uses threads (atomics)",
    "no-abi-section.wasm": "no drishti.abi section",
    "abi-bad-name.wasm": "the function name 'Spin'",
}


def test_the_fixtures_are_the_pinned_bytes():
    pinned = dict(reversed(line.split()) for line in (FIXTURES / "SHA256SUMS").read_text().splitlines() if line.strip())
    assert sorted(pinned) == sorted(p.name for p in FIXTURES.glob("*.wasm"))
    for name, digest in pinned.items():
        assert hashlib.sha256((FIXTURES / name).read_bytes()).hexdigest() == digest, name
    assert sorted(EXPECT) == sorted(set(pinned) - {"valid.wasm"}), "a rule per fixture"


@pytest.mark.parametrize("name, words", sorted(EXPECT.items()))
def test_each_static_rule_refuses_in_words(name, words):
    why = W.file_problems((FIXTURES / name).read_bytes())
    assert len(why) == 1 and words in why[0], why
    assert W.abi_of((FIXTURES / name).read_bytes()) is None


def test_a_good_file_passes_and_names_its_functions():
    assert W.file_problems(VALID, ["f"]) == []
    assert W.abi_of(VALID)["functions"][0]["name"] == "f"
    assert W.file_problems(VALID, ["f", "g"]) == ["the function g is not in its drishti.abi table"]


def test_the_declared_maximum_is_held_to_the_row():
    # valid.wasm declares 16 384 pages (1 024 MiB): above a row's 64
    [why] = W.file_problems(VALID, ["f"], max_memory_mb=64)
    assert "is above 67108864 (maxMemoryMb 64)" in why


def test_a_broken_file_is_refused_never_raised():
    assert W.file_problems(VALID[:40])[0].startswith(("section", "not a well-formed module"))
    assert W.file_problems(b"#!/bin/sh\n") == ["not a WebAssembly 1 module"]
    assert W.file_problems(b"\0asm\x01\0\0\0" + b"\0" * (W.MAX_FILE_BYTES)) == ["larger than 16 MiB"]


def _module(tmp: Path, text: str, data: bytes = VALID) -> Path:
    folder = tmp / "rust_sample"
    (folder / "lib").mkdir(parents=True, exist_ok=True)
    (folder / "lib" / "kernel.wasm").write_bytes(data)
    (folder / "module.yaml").write_text(textwrap.dedent(text), encoding="utf-8")
    return folder


ROW = {"file": "lib/kernel.wasm", "functions": ["f"], "maxMemoryMb": 1024}


@pytest.mark.parametrize("manifest, said", [
    ({"engines": {"wasm": [{"id": "x"}]}}, "engines.wasm is not in this release"),
    ({"browser": {"wasm": "lib/kernel.wasm"}}, "must be a list"),
    ({"browser": {"wasm": [ROW] * 9}}, "at most 8 files"),
    ({"browser": {"wasm": ["lib/kernel.wasm"]}}, "row 0 is not a mapping"),
    ({"browser": {"wasm": [dict(ROW, file="../x.wasm")]}}, "not a .wasm path inside the module"),
    ({"browser": {"wasm": [dict(ROW, file="lib/kernel.js")]}}, "not a .wasm path inside the module"),
    ({"browser": {"wasm": [dict(ROW, functions=[])]}}, "functions must be"),
    ({"browser": {"wasm": [dict(ROW, functions=["Tail"])]}}, "functions must be"),
    ({"browser": {"wasm": [dict(ROW, functions=["f", "f"])]}}, "named twice"),
    ({"browser": {"wasm": [dict(ROW, maxMemoryMb=2048)]}}, "maxMemoryMb must be"),
    ({"browser": {"wasm": [dict(ROW, maxMemoryMb=True)]}}, "maxMemoryMb must be"),
    ({"browser": {"wasm": [dict(ROW, sha256="ABC")]}}, "sha256 must be"),
    ({"browser": {"wasm": [ROW, ROW]}}, "names a file twice"),
    ({"browser": {"wasm": [ROW]}, "rust": {"crate": "nope", "file": "lib/kernel.wasm"}}, "rust.crate nope is not a folder"),
    ({"browser": {"wasm": [ROW]}, "rust": {"crate": "rust", "file": "lib/other.wasm"}}, "rust.file lib/other.wasm"),
    ({"browser": {"wasm": [ROW]}, "rust": {"crate": "rust", "file": "lib/kernel.wasm", "toolchain": "1.98.1"}}, "only crate and file"),
])
def test_declarations_that_break_a_rule_are_refused_in_words(tmp_path, manifest, said):
    folder = _module(tmp_path, "id: rust_sample\n")
    (folder / "rust").mkdir()
    (folder / "rust" / "Cargo.toml").write_text("[package]\n", encoding="utf-8")
    (folder / "rust" / "rust-toolchain.toml").write_text('[toolchain]\nchannel = "1.98.1"\n', encoding="utf-8")
    why = W.problems(folder, manifest)
    assert any(said in w for w in why), why
    ok, lines = W.pack_step(folder, manifest, tmp_path / "target", cargo="")
    assert not ok and lines == why


def test_a_file_that_differs_from_its_stated_sha256_is_refused(tmp_path):
    folder = _module(tmp_path, "id: rust_sample\n")
    assert W.problems(folder, {"browser": {"wasm": [dict(ROW, sha256="0" * 64)]}}) == [
        "lib/kernel.wasm: its SHA-256 is not the one the row states"]
    assert W.problems(folder, {"browser": {"wasm": [dict(ROW, file="lib/none.wasm")]}}) == ["lib/none.wasm: no such file in the module"]


MANIFEST = """\
    id: rust_sample
    version: 0.1.0
    browser:
      wasm:
        - file: lib/kernel.wasm   # the sample kernel
          functions: [f]
          maxMemoryMb: 1024
    """


def test_the_step_writes_the_sha256_into_its_row_and_nothing_else(tmp_path):
    folder = _module(tmp_path, MANIFEST)
    before = (folder / "module.yaml").read_text(encoding="utf-8")
    manifest = {"browser": {"wasm": [ROW]}}
    ok, lines = W.pack_step(folder, manifest, tmp_path / "target", cargo="")
    digest = hashlib.sha256(VALID).hexdigest()
    assert ok, lines
    assert lines == [f"lib/kernel.wasm: {len(VALID)} bytes, sha256 {digest} (no crate in the module: packed as committed)",
                     "lib/kernel.wasm: sha256 written into module.yaml"]
    after = (folder / "module.yaml").read_text(encoding="utf-8")
    assert after == before + f"      sha256: {digest}\n"
    ok, lines = W.pack_step(folder, {"browser": {"wasm": [dict(ROW, sha256=digest)]}}, tmp_path / "target", cargo="")
    assert ok and len(lines) == 1, "a row that already holds the digest is left alone"


def test_the_sha256_replaces_an_old_one_in_place_and_keeps_line_ends():
    text = "browser:\r\n  wasm:\r\n    - sha256: old\r\n      file: 'a.wasm'\r\n    - file: b.wasm\r\nrust:\r\n  file: a.wasm\r\n"
    assert W.with_sha256(text, "a.wasm", "d" * 64) == text.replace("sha256: old", "sha256: " + "d" * 64)
    assert W.with_sha256(text, "b.wasm", "e" * 64) == text.replace("    - file: b.wasm\r\n", "    - file: b.wasm\r\n      sha256: " + "e" * 64 + "\r\n")
    with pytest.raises(ValueError, match="add sha256"):
        W.with_sha256("browser: {wasm: [{file: a.wasm}]}\nrust:\n  file: a.wasm\n", "a.wasm", "f" * 64)


def _crate(folder: Path):
    crate = folder / "rust"
    crate.mkdir(exist_ok=True)
    (crate / "Cargo.toml").write_text('[package]\nname = "k"\n', encoding="utf-8")
    (crate / "rust-toolchain.toml").write_text('[toolchain]\nchannel = "1.98.1"\ntargets = ["wasm32-unknown-unknown"]\n', encoding="utf-8")


def _fake_cargo(tmp: Path, built: bytes, fail: bool = False) -> str:
    """A ``cargo`` that answers ``metadata`` with one cdylib and ``build`` by writing ``built`` where cargo would, recording its
    environment."""
    (tmp / "built.bin").write_bytes(built)
    exe = tmp / "cargo"
    exe.write_text(textwrap.dedent(f"""\
        #!{sys.executable}
        import json, os, sys
        from pathlib import Path
        log = Path({str(tmp / 'calls.jsonl')!r})
        with log.open("a") as f:
            f.write(json.dumps({{"argv": sys.argv[1:], "cwd": os.getcwd(), "RUSTFLAGS": os.environ.get("RUSTFLAGS"),
                                 "RUSTUP_AUTO_INSTALL": os.environ.get("RUSTUP_AUTO_INSTALL"), "RUSTUP_TOOLCHAIN": os.environ.get("RUSTUP_TOOLCHAIN"),
                                 "CARGO_TARGET_DIR": os.environ.get("CARGO_TARGET_DIR")}}) + "\\n")
        if sys.argv[1] == "metadata":
            print(json.dumps({{"packages": [{{"targets": [{{"name": "k", "crate_types": ["rlib"]}}]}},
                                            {{"targets": [{{"name": "k-wasm", "crate_types": ["cdylib", "rlib"]}}]}}]}}))
            sys.exit(0)
        if {fail!r}:
            print("error: toolchain '1.98.1' is not installed", file=sys.stderr)
            sys.exit(101)
        out = Path(os.environ["CARGO_TARGET_DIR"]) / "wasm32-unknown-unknown" / "release"
        out.mkdir(parents=True, exist_ok=True)
        (out / "k_wasm.wasm").write_bytes(Path({str(tmp / 'built.bin')!r}).read_bytes())
        """), encoding="utf-8")
    exe.chmod(exe.stat().st_mode | stat.S_IXUSR)
    return str(exe)


RUST_MANIFEST = {"browser": {"wasm": [ROW]}, "rust": {"crate": "rust", "file": "lib/kernel.wasm"}}


def test_the_step_verifies_the_committed_bytes_with_the_one_command(tmp_path, monkeypatch):
    folder = _module(tmp_path, MANIFEST)
    _crate(folder)
    monkeypatch.setenv("RUSTUP_TOOLCHAIN", "nightly")
    cargo = _fake_cargo(tmp_path, VALID)
    ok, lines = W.pack_step(folder, RUST_MANIFEST, tmp_path / "target", cargo=cargo)
    assert ok, lines
    assert lines[0] == f"lib/kernel.wasm: verified: rust builds the committed bytes (sha256 {hashlib.sha256(VALID).hexdigest()})"
    calls = [json.loads(x) for x in (tmp_path / "calls.jsonl").read_text().splitlines()]
    build = calls[-1]
    assert build["argv"] == ["build", "--release", "--offline", "--locked", "--target", "wasm32-unknown-unknown"]
    assert build["cwd"] == str((folder / "rust").resolve())
    assert build["RUSTUP_AUTO_INSTALL"] == "0" and build["RUSTUP_TOOLCHAIN"] is None, "the pin decides; nothing is installed"
    assert f"--max-memory={1024 * 1048576}" in build["RUSTFLAGS"] and "-C target-cpu=mvp" in build["RUSTFLAGS"]
    assert f"--remap-path-prefix={(folder / 'rust').resolve()}=/drishti" in build["RUSTFLAGS"]
    assert build["CARGO_TARGET_DIR"] == str((tmp_path / "target").resolve())


def test_other_bytes_stop_the_step(tmp_path):
    folder = _module(tmp_path, MANIFEST)
    _crate(folder)
    before = (folder / "module.yaml").read_bytes()
    ok, lines = W.pack_step(folder, RUST_MANIFEST, tmp_path / "target", cargo=_fake_cargo(tmp_path, VALID + b"\0"))
    assert not ok and lines[-1].startswith("lib/kernel.wasm is not what its source builds")
    assert (folder / "module.yaml").read_bytes() == before, "nothing is written when the step stops"


def test_a_failed_build_stops_the_step_with_cargo_words(tmp_path):
    folder = _module(tmp_path, MANIFEST)
    _crate(folder)
    ok, lines = W.pack_step(folder, RUST_MANIFEST, tmp_path / "target", cargo=_fake_cargo(tmp_path, VALID, fail=True))
    assert not ok and "the build of rust failed (toolchain 1.98.1)" in lines[-1] and "is not installed" in lines[-1]


def test_no_toolchain_packs_the_committed_file_but_never_for_a_release(tmp_path):
    folder = _module(tmp_path, MANIFEST)
    _crate(folder)
    ok, lines = W.pack_step(folder, RUST_MANIFEST, tmp_path / "target", cargo="", write=False)
    assert ok and lines == [f"lib/kernel.wasm: Rust module not verified: no toolchain (sha256 {hashlib.sha256(VALID).hexdigest()})"]
    ok, lines = W.pack_step(folder, RUST_MANIFEST, tmp_path / "target", cargo="", write=False, require_verified=True)
    assert not ok and "a release needs it verified: install Rust 1.98.1 with the target wasm32-unknown-unknown" in lines[-1]


def test_a_build_folder_inside_the_crate_stops_the_step(tmp_path):
    folder = _module(tmp_path, MANIFEST)
    _crate(folder)
    (folder / "rust" / "target").mkdir()
    ok, lines = W.pack_step(folder, RUST_MANIFEST, tmp_path / "target", cargo="")
    assert not ok and lines == ["rust/target is a build folder inside the module: remove it (the packer would carry it); the step builds "
                                "in a folder of its own"]


def test_a_module_without_browser_kernels_is_left_alone(tmp_path):
    assert W.pack_step(tmp_path, {"id": "plain", "engines": {"python": []}}, tmp_path / "t") == (True, [])


def test_standard_library_only():
    code = ("import sys; sys.path.insert(0, %r); import drishti_sdk._browser_wasm; "
            "bad = [m for m in sys.modules if m.split('.')[0] in ('yaml', 'numpy', 'pyarrow', 'requests')]; print(bad)") % str(PYTHON)
    assert subprocess.run([sys.executable, "-c", code], capture_output=True, text=True, env={**os.environ, "PYTHONPATH": ""}).stdout.strip() == "[]"
