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

"""The rules and the build step of a browser kernel file: the ``browser.wasm`` rows of a module's ``module.yaml`` and the WebAssembly
files they name (ABI 1, run by Drishti Elements' ``drishti-analytics`` worker in the browser; the server never runs them).

**Static rules** (no Rust needed), each refused in words: the file is a WebAssembly 1 module with no import, no start section, exactly one
memory with a declared maximum no larger than the row's ``maxMemoryMb``, not shared, not Memory64; every instruction inside WebAssembly 1.0
plus mutable globals, sign extension, saturating conversions and bulk memory (SIMD, threads, exceptions, tail calls, reference types and
multi-memory are refused by name); the exports exactly ``memory``, ``dr_alloc``, ``dr_free``, ``dr_call`` with their ABI 1 signatures
(the linker's immutable globals ``__data_end`` and ``__heap_base`` tolerated); one ``drishti.abi`` custom section of at most 64 KiB naming
ABI 1 and 1 to 64 functions of known types; every function a row names is in that table.

**The build step** (``pack_step``): a module that keeps the crate of a file (``rust: {crate: <folder>, file: <the row's file>}``) is
rebuilt with the one command below on the toolchain its ``rust-toolchain.toml`` pins (never installed here: ``RUSTUP_AUTO_INSTALL=0``);
bytes that differ from the committed file stop the step ("... is not what its source builds"). A machine without ``cargo`` packs the
committed file and says "not verified: no toolchain"; release runs ask for ``require_verified`` and fail there. The step writes each
file's SHA-256 into its row. ``engines.wasm`` (a server-side wasm engine) is refused by name: the server keeps its Java maths.

The one build command, in the crate's folder::

    cargo build --release --offline --locked --target wasm32-unknown-unknown
    RUSTFLAGS="-C target-cpu=mvp -C target-feature=+mutable-globals,+sign-ext,+nontrapping-fptoint,+bulk-memory
               -C link-arg=--max-memory=<maxMemoryMb * 1048576> --remap-path-prefix=<crate folder>=/drishti"

One home for ``drishti.py module pack|check|verify`` and the console. Internal to the framework's tools and console: outside the API 1.0
promise (``drishti_sdk/surface.txt`` does not list it). Standard library only; the caller reads ``module.yaml``."""
from __future__ import annotations

import hashlib
import json
import os
import re
import shutil
import subprocess
from pathlib import Path

__all__ = ["MAGIC", "MAX_FILES", "MAX_FUNCTIONS", "MAX_FILE_BYTES", "MAX_MEMORY_MB", "MAX_SECTION", "EXPORTS", "SIGNATURES", "ABI_TYPES",
           "FEATURES", "BuildError", "file_problems", "abi_of", "declaration_problems", "problems", "rustflags", "build", "pack_step",
           "with_sha256"]

MAGIC = b"\0asm\x01\0\0\0"
MAX_FILES = 8
MAX_FUNCTIONS = 64
MAX_FILE_BYTES = 16 * 1024 * 1024
MAX_MEMORY_MB = 1024
MAX_SECTION = 64 * 1024
PAGE = 65536
EXPORTS = frozenset({"memory", "dr_alloc", "dr_free", "dr_call"})
TOLERATED = frozenset({"__data_end", "__heap_base"})
VALTYPES = {0x7F: "i32", 0x7E: "i64", 0x7D: "f32", 0x7C: "f64"}
SIGNATURES = {"dr_alloc": (("i32", "i32"), ("i32",)), "dr_free": (("i32", "i32", "i32"), ()), "dr_call": (("i32", "i32", "i32"), ("i32",))}
ABI_TYPES = frozenset({"f64[]", "i64[]", "i32[]", "u32[]", "bool[]", "f64[][]", "number", "integer", "boolean"})
NAME = re.compile(r"^[a-z][a-z0-9_]{0,47}$")
SHA = re.compile(r"^[0-9a-f]{64}$")
FEATURES = "+mutable-globals,+sign-ext,+nontrapping-fptoint,+bulk-memory"
#: opcodes outside the profile, refused by name
REFUSED = {0x06: "exceptions (try)", 0x07: "exceptions (catch)", 0x08: "exceptions (throw)", 0x09: "exceptions (rethrow)",
           0x18: "exceptions (delegate)", 0x19: "exceptions (catch_all)", 0x12: "tail calls (return_call)",
           0x13: "tail calls (return_call_indirect)", 0x14: "typed function references (call_ref)", 0x15: "typed function references",
           0x1C: "reference types (typed select)", 0x25: "reference types (table.get)", 0x26: "reference types (table.set)",
           0xD0: "reference types (ref.null)", 0xD1: "reference types (ref.is_null)", 0xD2: "reference types (ref.func)",
           0xFD: "SIMD (simd128 or relaxed-simd)", 0xFE: "threads (atomics)"}


class _Refused(Exception):
    pass


class BuildError(Exception):
    """The build step stopped: the words say why (a failed build, or rebuilt bytes that differ from the committed file)."""


def _leb(b, i):
    result = shift = 0
    while True:
        byte = b[i]
        i += 1
        result |= (byte & 0x7F) << shift
        shift += 7
        if byte < 0x80:
            return result, i


def _sleb(b, i):
    result = shift = 0
    while True:
        byte = b[i]
        i += 1
        result |= (byte & 0x7F) << shift
        shift += 7
        if byte < 0x80:
            if byte & 0x40:
                result -= 1 << shift
            return result, i


def _name(b, i):
    n, i = _leb(b, i)
    return b[i:i + n].decode("utf-8"), i + n


def _walk(b, i, end, where):
    """Decodes the instructions of one expression (immediates included) up to ``end``; refuses any opcode outside the profile by name.
    Returns the position after the final ``end``."""
    depth = 0
    while i < end:
        op = b[i]
        at = i
        i += 1
        if op in REFUSED:
            raise _Refused(f"{where} uses {REFUSED[op]} (opcode 0x{op:02x} at byte {at})")
        if op in (0x00, 0x01, 0x05, 0x0F, 0x1A, 0x1B) or 0x45 <= op <= 0xC4:
            pass
        elif op in (0x02, 0x03, 0x04):
            bt = b[i]
            if bt == 0x40 or bt in VALTYPES:
                i += 1
            elif bt in (0x7B, 0x70, 0x6F):
                raise _Refused(f"{where} has a block of type 0x{bt:02x} (SIMD or reference types) at byte {at}")
            else:
                _, i = _sleb(b, i)
            depth += 1
        elif op == 0x0B:
            if depth == 0:
                return i
            depth -= 1
        elif op in (0x0C, 0x0D, 0x10, 0x20, 0x21, 0x22, 0x23, 0x24):
            _, i = _leb(b, i)
        elif op == 0x0E:
            count, i = _leb(b, i)
            for _ in range(count + 1):
                _, i = _leb(b, i)
        elif op == 0x11:
            _, i = _leb(b, i)
            table, i = _leb(b, i)
            if table != 0:
                raise _Refused(f"{where} calls through table {table} (reference types) at byte {at}")
        elif 0x28 <= op <= 0x3E:
            align, i = _leb(b, i)
            if align >= 64:
                raise _Refused(f"{where} names a memory index (multi-memory) at byte {at}")
            _, i = _leb(b, i)
        elif op in (0x3F, 0x40):
            mem, i = _leb(b, i)
            if mem != 0:
                raise _Refused(f"{where} names memory {mem} (multi-memory) at byte {at}")
        elif op in (0x41, 0x42):
            _, i = _sleb(b, i)
        elif op == 0x43:
            i += 4
        elif op == 0x44:
            i += 8
        elif op == 0xFC:
            sub, i = _leb(b, i)
            if sub <= 7:
                pass
            elif sub == 8:
                _, i = _leb(b, i)
                i += 1
            elif sub == 9:
                _, i = _leb(b, i)
            elif sub == 10:
                i += 2
            elif sub == 11:
                i += 1
            else:
                raise _Refused(f"{where} uses table or reference operations (0xfc {sub}) at byte {at}")
        else:
            raise _Refused(f"{where} uses the opcode 0x{op:02x}, outside the profile, at byte {at}")
    raise _Refused(f"{where} does not end inside its body")


def _parse(data: bytes, max_memory_mb: int) -> dict:
    """The static rules; returns the ``drishti.abi`` document. Raises ``_Refused`` with the first rule broken."""
    def fail(why):
        raise _Refused(why)
    if data[:8] != MAGIC:
        fail("not a WebAssembly 1 module")
    i, abi, exports, memories = 8, None, [], []
    types, funcs, globals_mut = [], [], []
    while i < len(data):
        sid = data[i]
        size, j = _leb(data, i + 1)
        end = j + size
        if end > len(data):
            fail(f"section {sid} runs past the end of the file")
        if sid == 0:
            cname, k = _name(data, j)
            if cname == "drishti.abi":
                if abi is not None:
                    fail("two drishti.abi sections")
                abi = data[k:end]
        elif sid == 1:
            count, k = _leb(data, j)
            for _ in range(count):
                if data[k] != 0x60:
                    fail(f"type section form 0x{data[k]:02x} is not a function type")
                k += 1
                sig = []
                for _ in range(2):
                    n, k = _leb(data, k)
                    vt = []
                    for _ in range(n):
                        if data[k] not in VALTYPES:
                            fail(f"a function type uses the value type 0x{data[k]:02x} (SIMD or reference types)")
                        vt.append(VALTYPES[data[k]])
                        k += 1
                    sig.append(tuple(vt))
                types.append(tuple(sig))
        elif sid == 2:
            count, _ = _leb(data, j)
            if count:
                fail(f"it has {count} imports")
        elif sid == 3:
            count, k = _leb(data, j)
            for _ in range(count):
                t, k = _leb(data, k)
                funcs.append(t)
        elif sid == 4:
            tables, k = _leb(data, j)
            if tables > 1:
                fail(f"it has {tables} tables (reference types)")
            for _ in range(tables):
                if data[k] != 0x70:
                    fail(f"its table holds 0x{data[k]:02x}, not funcref")
                flags, k = _leb(data, k + 1)
                _, k = _leb(data, k)
                if flags & 1:
                    _, k = _leb(data, k)
                if flags & ~1:
                    fail(f"its table has the limit flags {flags}")
        elif sid == 5:
            count, k = _leb(data, j)
            for _ in range(count):
                flags, k = _leb(data, k)
                if flags & 2:
                    fail("its memory is shared")
                if flags & 4:
                    fail("its memory is a Memory64 memory")
                if flags != 1:
                    fail("its memory has no declared maximum" if flags == 0 else f"its memory has the limit flags {flags}")
                lo, k = _leb(data, k)
                hi, k = _leb(data, k)
                memories.append((lo, hi))
        elif sid == 6:
            count, k = _leb(data, j)
            for g in range(count):
                if data[k] not in VALTYPES:
                    fail(f"global {g} has the value type 0x{data[k]:02x}")
                mut = data[k + 1]
                if mut not in (0, 1):
                    fail(f"global {g} has the mutability byte {mut}")
                globals_mut.append(mut == 1)
                k = _walk(data, k + 2, end, f"the initial value of global {g}")
        elif sid == 7:
            count, k = _leb(data, j)
            for _ in range(count):
                ename, k = _name(data, k)
                kind = data[k]
                idx, k = _leb(data, k + 1)
                exports.append((ename, kind, idx))
        elif sid == 8:
            fail("it has a start section")
        elif sid == 9:
            count, k = _leb(data, j)
            for e in range(count):
                flags, k = _leb(data, k)
                if flags != 0:
                    fail(f"element segment {e} has the flags {flags} (reference types or bulk table operations)")
                k = _walk(data, k, end, f"the offset of element segment {e}")
                n, k = _leb(data, k)
                for _ in range(n):
                    _, k = _leb(data, k)
        elif sid == 10:
            count, k = _leb(data, j)
            if count != len(funcs):
                fail(f"{count} function bodies for {len(funcs)} functions")
            for f in range(count):
                body, k = _leb(data, k)
                body_end = k + body
                groups, k = _leb(data, k)
                for _ in range(groups):
                    _, k = _leb(data, k)
                    if data[k] not in VALTYPES:
                        fail(f"function {f} has a local of type 0x{data[k]:02x} (SIMD or reference types)")
                    k += 1
                if _walk(data, k, body_end, f"function {f}") != body_end:
                    fail(f"function {f} ends before its body does")
                k = body_end
        elif sid == 11:
            count, k = _leb(data, j)
            for d in range(count):
                flags, k = _leb(data, k)
                if flags == 0:
                    k = _walk(data, k, end, f"the offset of data segment {d}")
                elif flags != 1:
                    fail(f"data segment {d} has the flags {flags} (multi-memory)")
                n, k = _leb(data, k)
                k += n
        elif sid != 12:
            fail(f"it has the section {sid}, outside WebAssembly 1.0 + bulk memory")
        i = end
    if len(memories) != 1:
        fail(f"it has {len(memories)} memories")
    _, hi = memories[0]
    if hi * PAGE > max_memory_mb * 1024 * 1024:
        fail(f"its declared maximum {hi * PAGE} bytes is above {max_memory_mb * 1024 * 1024} (maxMemoryMb {max_memory_mb})")
    names = [e[0] for e in exports]
    missing = EXPORTS - set(names)
    foreign = set(names) - EXPORTS - TOLERATED
    if missing or foreign or len(names) != len(set(names)):
        fail(f"exports missing {sorted(missing)} or foreign {sorted(foreign)}")
    for ename, kind, idx in exports:
        if ename == "memory" and kind != 2:
            fail(f"the export memory is of kind {kind}, not a memory")
        if ename in SIGNATURES:
            if kind != 0:
                fail(f"the export {ename} is of kind {kind}, not a function")
            if idx >= len(funcs) or funcs[idx] >= len(types):
                fail(f"the export {ename} names no function")
            if types[funcs[idx]] != SIGNATURES[ename]:
                fail(f"the export {ename} has the signature {types[funcs[idx]]}, ABI 1 says {SIGNATURES[ename]}")
        if ename in TOLERATED and (kind != 3 or idx >= len(globals_mut) or globals_mut[idx]):
            fail(f"the export {ename} is not an immutable global")
    if abi is None:
        fail("no drishti.abi section")
    if len(abi) > MAX_SECTION:
        fail(f"drishti.abi has {len(abi)} bytes, above {MAX_SECTION}")
    doc = json.loads(abi.decode("utf-8"))
    fns = doc.get("functions") if isinstance(doc, dict) else None
    if not isinstance(doc, dict) or doc.get("abi") != 1 or not isinstance(fns, list) or not fns:
        fail("drishti.abi is not ABI 1 or names no function")
    if len(fns) > MAX_FUNCTIONS:
        fail(f"drishti.abi names {len(fns)} functions, above {MAX_FUNCTIONS}")
    seen = set()
    for f in fns:
        fname = f.get("name", "") if isinstance(f, dict) else ""
        if not isinstance(fname, str) or not NAME.match(fname) or fname in seen:
            fail(f"drishti.abi has the function name {fname!r} (twice, or not [a-z][a-z0-9_]{{0,47}})")
        seen.add(fname)
        for arg in list(f.get("in") or []) + list(f.get("out") or []):
            if not isinstance(arg, dict) or arg.get("type") not in ABI_TYPES:
                fail(f"drishti.abi function {fname} has the type {arg.get('type') if isinstance(arg, dict) else arg!r}")
    return doc


def file_problems(data: bytes, functions=(), max_memory_mb: int = MAX_MEMORY_MB) -> list[str]:
    """What a browser kernel file breaks (empty: nothing): the first static rule it breaks, then each of ``functions`` its ``drishti.abi``
    table does not name."""
    if len(data) > MAX_FILE_BYTES:
        return [f"larger than {MAX_FILE_BYTES // (1024 * 1024)} MiB"]
    try:
        doc = _parse(data, max_memory_mb)
    except _Refused as e:
        return [str(e)]
    except (IndexError, ValueError, UnicodeDecodeError) as e:
        return [f"not a well-formed module ({e})"]
    table = {f["name"] for f in doc["functions"]}
    return [f"the function {f} is not in its drishti.abi table" for f in functions if f not in table]


def abi_of(data: bytes, max_memory_mb: int = MAX_MEMORY_MB) -> dict | None:
    """The ``drishti.abi`` document of a file that passes the static rules, else None."""
    try:
        return _parse(data, max_memory_mb)
    except (_Refused, IndexError, ValueError, UnicodeDecodeError):
        return None


def _inside(folder: Path, name) -> Path | None:
    name = str(name or "")
    if not name or name.startswith("/") or "\\" in name or ".." in Path(name).parts:
        return None
    try:
        p = (folder / name).resolve()
        return p if p.is_relative_to(folder.resolve()) else None
    except OSError:
        return None


def _rows(manifest) -> list:
    browser = manifest.get("browser") if isinstance(manifest, dict) else None
    wasm = browser.get("wasm") if isinstance(browser, dict) else None
    return wasm if isinstance(wasm, list) else []


def declaration_problems(folder, manifest) -> list[str]:
    """What the declarations break (empty: nothing): ``engines.wasm`` (refused by name), the shape of ``browser.wasm`` and of each row
    (``file`` inside the module ending ``.wasm``, 1..64 ``functions`` named ``[a-z][a-z0-9_]``, ``maxMemoryMb`` 1..1024, ``sha256`` when
    given 64 hex digits), and ``rust:`` (``crate`` a folder of the module with a ``Cargo.toml`` and a ``rust-toolchain.toml``, ``file`` the
    file of one row)."""
    folder = Path(folder)
    out = []
    if not isinstance(manifest, dict):
        return ["module.yaml is not a mapping"]
    engines = manifest.get("engines")
    if isinstance(engines, dict) and "wasm" in engines:
        out.append("engines.wasm is not in this release: a Rust kernel runs in the browser only (browser.wasm); the server keeps its Java maths")
    browser = manifest.get("browser")
    wasm = browser.get("wasm") if isinstance(browser, dict) else None
    if wasm is not None and (not isinstance(wasm, list) or len(wasm) > MAX_FILES):
        out.append(f"browser.wasm must be a list of at most {MAX_FILES} files")
        wasm = []
    files = []
    for n, row in enumerate(wasm or []):
        if not isinstance(row, dict):
            out.append(f"browser.wasm row {n} is not a mapping")
            continue
        name = str(row.get("file") or "")
        files.append(name)
        if _inside(folder, name) is None or not name.endswith(".wasm"):
            out.append(f"file {name or '(none)'} is not a .wasm path inside the module")
            continue
        fns = row.get("functions")
        if not isinstance(fns, list) or not fns or len(fns) > MAX_FUNCTIONS or not all(isinstance(f, str) and NAME.match(f) for f in fns):
            out.append(f"{name}: functions must be 1..{MAX_FUNCTIONS} names [a-z][a-z0-9_]")
        elif len(set(fns)) != len(fns):
            out.append(f"{name}: a function is named twice")
        mem = row.get("maxMemoryMb")
        if isinstance(mem, bool) or not isinstance(mem, int) or not 1 <= mem <= MAX_MEMORY_MB:
            out.append(f"{name}: maxMemoryMb must be 1..{MAX_MEMORY_MB}")
        sha = row.get("sha256")
        if sha is not None and not (isinstance(sha, str) and SHA.match(sha)):
            out.append(f"{name}: sha256 must be 64 lower-case hex digits")
    if len(set(files)) != len(files):
        out.append("browser.wasm names a file twice")
    rust = manifest.get("rust")
    if rust is not None:
        crate = rust.get("crate") if isinstance(rust, dict) else None
        where = _inside(folder, crate) if crate else None
        if where is None or not (where / "Cargo.toml").is_file():
            out.append(f"rust.crate {crate or '(none)'} is not a folder of the module with a Cargo.toml")
        elif not (where / "rust-toolchain.toml").is_file():
            out.append(f"rust.crate {crate}: no rust-toolchain.toml pins the toolchain")
        if not isinstance(rust, dict) or rust.get("file") not in files:
            out.append(f"rust.file {rust.get('file') if isinstance(rust, dict) else None} is not the file of a browser.wasm row")
        if isinstance(rust, dict) and set(rust) - {"crate", "file"}:
            out.append(f"rust has the keys {sorted(set(rust) - {'crate', 'file'})}; only crate and file")
    return out


def problems(folder, manifest) -> list[str]:
    """Every static problem of a module's browser kernels (empty: nothing): the declarations, then each row's file and its stated SHA-256."""
    folder = Path(folder)
    out = declaration_problems(folder, manifest)
    if out:
        return out
    for row in _rows(manifest):
        name = row["file"]
        f = folder / name
        if not f.is_file():
            out.append(f"{name}: no such file in the module")
            continue
        data = f.read_bytes()
        out += [f"{name}: {w}" for w in file_problems(data, row["functions"], row["maxMemoryMb"])]
        if row.get("sha256") and row["sha256"] != hashlib.sha256(data).hexdigest():
            out.append(f"{name}: its SHA-256 is not the one the row states")
    return out


def rustflags(crate: Path, max_memory_mb: int) -> str:
    return (f"-C target-cpu=mvp -C target-feature={FEATURES} -C link-arg=--max-memory={max_memory_mb * 1024 * 1024} "
            f"--remap-path-prefix={Path(crate).resolve()}=/drishti")


def _toolchain(crate: Path) -> str:
    m = re.search(r'^\s*channel\s*=\s*"([^"]+)"', (crate / "rust-toolchain.toml").read_text(encoding="utf-8"), re.M)
    return m.group(1) if m else ""


def _env(crate: Path, target_dir: Path, max_memory_mb: int) -> dict:
    env = dict(os.environ)
    for k in ("RUSTUP_TOOLCHAIN", "CARGO_ENCODED_RUSTFLAGS", "RUSTC_WRAPPER", "RUSTC_WORKSPACE_WRAPPER", "RUSTC", "CARGO_BUILD_TARGET",
              "CARGO_BUILD_RUSTFLAGS", "CARGO_TARGET_WASM32_UNKNOWN_UNKNOWN_RUSTFLAGS", "CARGO_TARGET_DIR"):
        env.pop(k, None)  # the pin and the flags below decide, nothing in the caller's environment
    for k in [k for k in env if k.startswith("CARGO_PROFILE_")]:
        env.pop(k)
    env.update(RUSTFLAGS=rustflags(crate, max_memory_mb), CARGO_TARGET_DIR=str(target_dir), RUSTUP_AUTO_INSTALL="0")
    return env


def _cdylib(crate: Path, env: dict, cargo: str) -> str:
    """The one cdylib target of the crate's workspace: its file name in the target folder."""
    r = subprocess.run([cargo, "metadata", "--offline", "--locked", "--no-deps", "--format-version", "1"], cwd=crate, env=env,
                       capture_output=True, text=True)
    if r.returncode:
        raise BuildError(f"cargo metadata failed in {crate.name}: {(r.stderr or '').strip()[-400:]}")
    libs = [t["name"] for p in json.loads(r.stdout)["packages"] for t in p["targets"] if "cdylib" in t.get("crate_types", [])]
    if len(libs) != 1:
        raise BuildError(f"the crate {crate.name} has {len(libs)} cdylib targets; one builds the file")
    return libs[0].replace("-", "_") + ".wasm"


def build(crate, target_dir, max_memory_mb: int, cargo: str = "cargo") -> bytes:
    """The bytes the crate builds with the one command (module docstring). Raises ``BuildError`` in words."""
    crate, target_dir = Path(crate).resolve(), Path(target_dir).resolve()
    env = _env(crate, target_dir, max_memory_mb)
    out = _cdylib(crate, env, cargo)
    r = subprocess.run([cargo, "build", "--release", "--offline", "--locked", "--target", "wasm32-unknown-unknown"], cwd=crate, env=env,
                       capture_output=True, text=True)
    if r.returncode:
        raise BuildError(f"the build of {crate.name} failed (toolchain {_toolchain(crate) or 'unpinned'}): {(r.stderr or '').strip()[-600:]}")
    return (target_dir / "wasm32-unknown-unknown" / "release" / out).read_bytes()


def _depth(line: str) -> int:
    return len(line) - len(line.lstrip(" "))


def _row_span(lines: list, at: int, indent: int):
    """The lines ``[start, end)`` of the block-style list item whose key ``file:`` is at line ``at``, its keys at ``indent``; None when
    line ``at`` is not the key of such an item (a ``file:`` of another block, or a flow-style row)."""
    dash = indent - 2
    start = at
    while True:
        line = lines[start]
        if line.strip() and _depth(line) == dash and line.lstrip(" ").startswith("- "):
            break
        if start < at and line.strip() and (_depth(line) != indent or line.lstrip(" ").startswith("-")):
            return None
        start -= 1
        if start < 0 or dash < 0:
            return None
    end = at + 1
    while end < len(lines) and (not lines[end].strip() or _depth(lines[end]) >= indent) and not (
            lines[end].lstrip(" ").startswith("-") and _depth(lines[end]) == dash):
        end += 1
    while end > at + 1 and not lines[end - 1].strip():
        end -= 1
    return start, end


def with_sha256(text: str, file: str, digest: str) -> str:
    """``module.yaml`` text with ``sha256: <digest>`` in the block-style ``browser.wasm`` row of ``file`` (replaced, or added after the
    row's last line); everything else byte for byte. Raises ``ValueError`` when no such row is written in block style."""
    lines = text.splitlines(keepends=True)
    pat = re.compile(r"^(\s*)(-\s+)?file:\s*([\"']?)" + re.escape(file) + r"\3\s*(#.*)?$")
    for at, line in enumerate(lines):
        m = pat.match(line.rstrip("\r\n"))
        if not m:
            continue
        indent = len(m.group(1)) + len(m.group(2) or "")
        span = _row_span(lines, at, indent)
        if span is None:
            continue
        start, end = span
        nl = "\r\n" if line.endswith("\r\n") else "\n"
        for n in range(start, end):
            if lines[n][indent:].startswith("sha256:") and _depth(lines[n]) in (indent, indent - 2):
                lines[n] = f"{lines[n][:indent]}sha256: {digest}{nl}"
                return "".join(lines)
        if not lines[end - 1].endswith(("\n", "\r\n")):
            lines[end - 1] += nl
        lines.insert(end, f"{' ' * indent}sha256: {digest}{nl}")
        return "".join(lines)
    raise ValueError(f"no block-style browser.wasm row with file: {file} in module.yaml; add sha256: {digest} to its row")


def pack_step(folder, manifest, target_dir, *, write: bool = True, require_verified: bool = False, cargo: str | None = None):
    """The packager's step for the browser kernels of one module folder: the static rules, then the rebuild of the file a ``rust:`` crate
    builds (stopping when its bytes differ from the committed file), then each row's SHA-256 written into ``module.yaml`` (``write``).
    Returns ``(ok, lines)``: the words to show, one per file. A module with no ``browser.wasm`` row returns ``(True, [])``."""
    folder = Path(folder)
    m = manifest if isinstance(manifest, dict) else {}
    browser = m.get("browser") if isinstance(m.get("browser"), dict) else {}
    engines = m.get("engines") if isinstance(m.get("engines"), dict) else {}
    if browser.get("wasm") is None and m.get("rust") is None and "wasm" not in engines:
        return True, []
    rows = _rows(manifest)
    bad = problems(folder, manifest)
    if bad:
        return False, bad
    lines, ok = [], True
    rust = manifest.get("rust") or {}
    if rust and (folder / rust["crate"] / "target").exists():
        return False, [f"{rust['crate']}/target is a build folder inside the module: remove it (the packer would carry it); the step builds "
                       "in a folder of its own"]
    cargo = cargo if cargo is not None else shutil.which("cargo")
    for row in rows:
        name, data = row["file"], (folder / row["file"]).read_bytes()
        digest = hashlib.sha256(data).hexdigest()
        if rust.get("file") != name:
            lines.append(f"{name}: {len(data)} bytes, sha256 {digest} (no crate in the module: packed as committed)")
        elif not cargo:
            lines.append(f"{name}: Rust module not verified: no toolchain (sha256 {digest})")
            if require_verified:
                ok = False
                lines.append(f"{name}: a release needs it verified: install Rust {_toolchain(folder / rust['crate'])} with the target "
                             "wasm32-unknown-unknown")
        else:
            try:
                built = build(folder / rust["crate"], Path(target_dir), row["maxMemoryMb"], cargo)
            except BuildError as e:
                return False, lines + [f"{name}: {e}"]
            if built != data:
                return False, lines + [f"{name} is not what its source builds (built sha256 {hashlib.sha256(built).hexdigest()}, "
                                       f"committed {digest}): build it again and commit the file"]
            lines.append(f"{name}: verified: {rust['crate']} builds the committed bytes (sha256 {digest})")
        if write and row.get("sha256") != digest:
            path = folder / "module.yaml"
            try:
                path.write_bytes(with_sha256(path.read_bytes().decode("utf-8"), name, digest).encode("utf-8"))
            except ValueError as e:
                return False, lines + [str(e)]
            lines.append(f"{name}: sha256 written into module.yaml")
    return ok, lines
