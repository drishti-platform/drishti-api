# Drishti Engine · engines by contract, proven with a JDK only.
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

"""Shared set-up of the guard tests: the supervisor's ``guard`` module on the path, and big files under the lane's scratch folder."""
from __future__ import annotations

import os
import shutil
import sys
from pathlib import Path

import pytest

PROCESS = Path(__file__).resolve().parents[2] / "main" / "resources" / "com" / "ash" / "drishtiplatform" / "api" / "engine" / "host" / "process"
sys.path.insert(0, str(PROCESS))

import guard  # noqa: E402

MB = 1 << 20


@pytest.fixture
def work():
    """A folder under ``~/drishti-bench-scratch/tmp/m8`` (never /tmp: that is RAM), removed at the end of the test."""
    root = Path(os.environ.get("TMPDIR") or Path.home() / "drishti-bench-scratch" / "tmp") / "m8"
    root.mkdir(parents=True, exist_ok=True)
    d = Path(os.path.join(root, f"t{os.getpid()}-{id(object())}"))
    d.mkdir()
    yield d
    shutil.rmtree(d, ignore_errors=True)


def big_file(folder: Path, size: int) -> Path:
    """A file of ``size`` bytes whose every page differs a little (so a touch is a real read)."""
    p = folder / "big.bin"
    with open(p, "wb") as f:
        block = bytes(range(256)) * 16 * 256                            # 1 MiB
        for _ in range(size // len(block)):
            f.write(block)
    return p


def lease_of(path: Path, **override) -> dict:
    st = os.stat(path)
    d = {"path": str(path), "size": st.st_size, "mtime_ns": st.st_mtime_ns, "dev": st.st_dev, "ino": st.st_ino}
    d.update(override)
    return d


def in_child(fn) -> tuple[int, bytes]:
    """Runs ``fn(write_fd)`` in a forked child; returns (exit code, what it wrote)."""
    r, w = os.pipe()
    pid = os.fork()
    if pid == 0:
        code = 0
        try:
            os.close(r)
            fn(w)
        except BaseException as e:  # noqa: BLE001
            os.write(w, ("ERR " + type(e).__name__ + ": " + str(e)).encode())
            code = 1
        finally:
            os._exit(code)
    os.close(w)
    data = b""
    while True:
        chunk = os.read(r, 65536)
        if not chunk:
            break
        data += chunk
    os.close(r)
    _, status = os.waitpid(pid, 0)
    return os.waitstatus_to_exitcode(status), data
