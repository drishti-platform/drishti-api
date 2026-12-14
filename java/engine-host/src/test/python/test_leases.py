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

"""Leased files and the strict sandbox (M8 Z3a): opened before Landlock, identity checked, never reopenable, never executable."""
from __future__ import annotations

import mmap
import os
import shutil
import sys
import threading
import zlib

import pytest

import guard
from conftest import in_child, lease_of

pytestmark = pytest.mark.skipif(guard.strict_unavailable("fork") is not None, reason="never skipped here: strict is available on this machine")


@pytest.fixture
def leased(work):
    folder = work / "lease"
    folder.mkdir()
    p = folder / "m.bin"
    p.write_bytes(bytes(range(256)) * 4096)
    (folder / "sibling.txt").write_text("not leased")
    scratch = work / "scratch"
    scratch.mkdir()
    return p, scratch


def test_strict_is_available_here():
    assert guard.strict_unavailable("fork") is None


def test_open_before_restrict_reads(leased):
    p, scratch = leased
    expected = zlib.crc32(p.read_bytes())

    def child(w):
        fds = guard.open_leases({"m": lease_of(p)})
        guard.restrict_files(str(scratch))
        with mmap.mmap(fds["m"], 0, access=mmap.ACCESS_READ) as m:
            os.write(w, str(zlib.crc32(m[:])).encode())

    code, data = in_child(child)
    assert code == 0 and data == str(expected).encode()


def test_path_not_reopenable(leased):
    p, scratch = leased

    def child(w):
        guard.open_leases({"m": lease_of(p)})
        guard.restrict_files(str(scratch))
        seen = []
        for target in (p, p.parent / "sibling.txt"):
            try:
                open(target, "rb")
                seen.append("opened")
            except PermissionError:
                seen.append("refused")
        os.write(w, ",".join(seen).encode())

    code, data = in_child(child)
    assert code == 0 and data == b"refused,refused"


def test_identity_checked(leased):
    p, _ = leased
    with pytest.raises(PermissionError, match="the leased file m changed"):
        guard.open_leases({"m": lease_of(p, size=p.stat().st_size + 1)})
    with pytest.raises(PermissionError, match="the leased file m changed"):
        guard.open_leases({"m": lease_of(p, mtime_ns=1)})
    with pytest.raises(PermissionError, match="the leased file m changed"):
        guard.open_leases({"m": lease_of(p, ino=p.stat().st_ino + 1)})


def test_nothing_stays_open_when_one_lease_is_refused(leased):
    p, _ = leased
    before = len(os.listdir("/proc/self/fd"))
    with pytest.raises(PermissionError):
        guard.open_leases({"a": lease_of(p), "b": lease_of(p, size=1)})
    assert len(os.listdir("/proc/self/fd")) == before


def test_symlink_refused(leased):
    p, _ = leased
    link = p.parent / "link.bin"
    os.symlink(p, link)
    with pytest.raises(OSError):
        guard.open_leases({"m": lease_of(link)})


def test_no_write_through_lease(leased):
    p, _ = leased
    fds = guard.open_leases({"m": lease_of(p)})
    try:
        with pytest.raises(OSError):
            mmap.mmap(fds["m"], 0, access=mmap.ACCESS_WRITE)
        with pytest.raises(OSError):
            os.write(fds["m"], b"x")
    finally:
        os.close(fds["m"])


def _executable_copy(folder):
    target = folder / "runme"
    shutil.copy(shutil.which("true"), target)
    target.chmod(0o755)
    return target


def test_file_rule_has_no_execute(leased):
    _, scratch = leased
    bindir = scratch.parent / "bin"
    bindir.mkdir()
    exe = _executable_copy(bindir)

    def run_with(extra):
        def child(w):
            guard.restrict_files(str(scratch), extra_read=extra)
            try:
                os.execv(str(exe), [str(exe)])
            except PermissionError:
                os.write(w, b"refused")
        return in_child(child)

    code, data = run_with((str(exe),))                      # a file rule: read only
    assert data == b"refused"
    code, data = run_with((str(exe.parent),))               # control: a folder rule keeps EXECUTE, so the program runs (exit 0, no write)
    assert code == 0 and data == b""


def test_watch_thread_order(leased):
    _, scratch = leased

    def child(w):
        guard.restrict_files(str(scratch))
        os.write(w, str(threading.active_count()).encode())

    code, data = in_child(child)
    assert code == 0 and data == b"1"


def test_a_fifo_or_folder_is_not_a_lease(leased):
    p, _ = leased
    fifo = p.parent / "pipe"
    os.mkfifo(fifo)
    before = len(os.listdir("/proc/self/fd"))
    with pytest.raises(PermissionError, match="not a regular file"):
        guard.open_leases({"a": lease_of(p), "f": lease_of(fifo, size=0)})      # opens without blocking, then refuses; closes what it opened
    assert len(os.listdir("/proc/self/fd")) == before


def test_check_leases_sees_a_rewrite_in_place(leased):
    p, _ = leased
    lease = {"m": lease_of(p)}
    fds = guard.open_leases(lease)
    try:
        guard.check_leases(lease, fds)
        with open(p, "ab") as f:
            f.write(b"more")
        with pytest.raises(PermissionError, match="the leased file m changed while it was read"):
            guard.check_leases(lease, fds)
    finally:
        os.close(fds["m"])


def test_every_file_rule_is_read_only(leased):
    """A file rule has no EXECUTE: the system's own file roots too (S1); /dev/null may be written."""
    _, scratch = leased

    def child(w):
        guard.restrict_files(str(scratch))
        with open("/dev/null", "wb") as f:
            f.write(b"x")
        try:
            os.execv("/etc/ld.so.cache", ["x"])
        except PermissionError:
            os.write(w, b"refused")
        except OSError as e:
            os.write(w, b"os-" + str(e.errno).encode())

    code, data = in_child(child)
    assert code == 0 and data == b"refused"


def test_a_module_path_over_the_scratch_folder_is_refused(leased, monkeypatch):
    _, scratch = leased

    def child(w):
        sys.path.insert(0, str(scratch.parent))                      # a code folder that is an ancestor of the scratch root
        try:
            guard.restrict_files(str(scratch))
        except OSError as e:
            os.write(w, str(e).encode())

    code, data = in_child(child)
    assert b"contains the scratch folder" in data


def test_an_extra_read_folder_over_the_scratch_folder_is_refused(leased):
    _, scratch = leased

    def child(w):
        try:
            guard.restrict_files(str(scratch), extra_read=(str(scratch.parent),))
        except OSError as e:
            os.write(w, str(e).encode())

    code, data = in_child(child)
    assert b"contains the scratch folder" in data
