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

"""The resident private measure, the backstop, ChildWatch and the warm watchdog (M8 Z1)."""
from __future__ import annotations

import mmap
import os
import signal
import statistics
import subprocess
import sys
import time

import pytest

import guard
from conftest import MB, PROCESS, big_file

pytestmark = pytest.mark.skipif(not sys.platform.startswith("linux"), reason="the real measures run on Linux; the others are in test_measures_by_patch")


def statm_resident() -> int:
    with open("/proc/self/statm", "rb") as f:
        return int(f.read().split()[1]) * os.sysconf("SC_PAGE_SIZE")


def test_measure_excludes_mapped_pages(work):
    p = big_file(work, 512 * MB)
    before, before_statm = guard.resident_private_bytes(), statm_resident()
    with open(p, "rb") as f, mmap.mmap(f.fileno(), 0, access=mmap.ACCESS_READ) as m:
        for off in range(0, len(m), 4096):
            m[off]
        grown, grown_statm = guard.resident_private_bytes() - before, statm_resident() - before_statm
    assert grown < 16 * MB
    assert grown_statm > 400 * MB


def test_measure_counts_anonymous():
    before = guard.resident_private_bytes()
    blob = bytearray(200 * MB)
    for off in range(0, len(blob), 4096):
        blob[off] = 1
    assert guard.resident_private_bytes() - before >= 190 * MB
    del blob


def test_backstop_formula():
    assert guard.backstop(0, 123) == 0
    assert guard.backstop(1 << 30, 0) == 8 << 30
    assert guard.backstop(4 << 30, 3 << 30) == (19 << 30)


def _child_that(fn):
    pid = os.fork()
    if pid == 0:
        code = 0
        try:
            fn()
        except BaseException:  # noqa: BLE001
            code = 70
        finally:
            os._exit(code)
    return pid


def test_child_watch_kills_over_cap():
    def grab():
        blob = bytearray(300 * MB)
        for off in range(0, len(blob), 4096):
            blob[off] = 1
        time.sleep(30)

    started = time.monotonic()
    pid = _child_that(grab)
    status, killed = guard.ChildWatch(pid, 128 * MB).wait()
    assert killed is True
    assert os.WIFSIGNALED(status) and os.WTERMSIG(status) == signal.SIGKILL
    assert time.monotonic() - started < 1.5          # 250 ms steps; the fill itself takes a part of it


def test_child_watch_lets_a_large_map_pass(work):
    p = big_file(work, 512 * MB)

    def read_it():
        with open(p, "rb") as f, mmap.mmap(f.fileno(), 0, access=mmap.ACCESS_READ) as m:
            total = 0
            for off in range(0, len(m), 4096):
                total += m[off + 1]
        os._exit(0 if total > 0 else 1)

    pid = _child_that(read_it)
    status, killed = guard.ChildWatch(pid, 128 * MB).wait()
    assert killed is False and os.WIFEXITED(status) and os.WEXITSTATUS(status) == 0


def test_child_watch_no_latency():
    def one(watch):
        pid = _child_that(lambda: None)
        t = time.perf_counter()
        if watch:
            guard.ChildWatch(pid, 1 << 30).wait()
        else:
            os.waitpid(pid, 0)
        return time.perf_counter() - t

    plain = statistics.median(one(False) for _ in range(200))
    watched = statistics.median(one(True) for _ in range(200))
    assert watched - plain <= 0.002


def test_child_watch_without_a_limit_is_waitpid():
    pid = _child_that(lambda: os._exit(3))
    status, killed = guard.ChildWatch(pid, 0).wait()
    assert os.WEXITSTATUS(status) == 3 and killed is False


def _run(code: str):
    return subprocess.run([sys.executable, "-I", "-B", "-c", "import sys; sys.path.insert(0, %r)\n" % str(PROCESS) + code],
                          capture_output=True, text=True, timeout=60)


def test_warm_watchdog_exit_86():
    r = _run("import guard, time\nguard.start_watchdog(100 << 20, 0.05)\nb = bytearray(300 << 20)\n"
             "for i in range(0, len(b), 4096): b[i] = 1\ntime.sleep(10)\n")
    assert r.returncode == 86
    assert "resident memory above the limit of 100 MB" in r.stderr


def test_unreadable_measure_says_so():
    r = _run("import guard, resource\ndef bad(text): raise ValueError('x')\nguard.parse_status = bad\n"
             "assert guard.resident_private_bytes() is None and guard.resident_private_bytes() is None\n"
             "guard.set_limits(1 << 30, 0)\nprint(resource.getrlimit(resource.RLIMIT_AS)[0])\n")
    assert r.returncode == 0, r.stderr
    assert r.stderr.count("cannot be read here") == 1
    assert r.stdout.strip() == str(8 << 30)


def test_measures_by_patch():
    status = "Name:\tx\nRssAnon:\t   2048 kB\nRssFile:\t 99999 kB\nRssShmem:\t  1024 kB\n"
    assert guard.parse_status(status) == 3 * 1024 * 1024
    assert guard.parse_status(status + "VmSwap:\t 4096 kB\nHugetlbPages:\t 1024 kB\n") == (3 + 4 + 1) * 1024 * 1024
    assert guard.parse_status("Name:\tx\nState:\tZ\n") is None             # just ended: gone, and nothing said
    words = [0] * 21
    words[9] = 777
    assert guard.footprint_of(words) == 777


def test_cgroup_probe_answers_a_bool():
    assert guard.cgroup_v2_delegated() in (True, False)


def test_a_gone_process_is_none_and_says_nothing():
    r = _run("import guard, os\nassert guard.resident_private_bytes(2**22 + 1) is None\n")
    assert r.returncode == 0 and r.stderr == ""


def test_swapped_pages_stay_in_the_measure():
    # VmSwap is part of the sum, so a leak is not hidden when the kernel swaps it out
    assert guard.parse_status("RssAnon:\t0 kB\nRssShmem:\t0 kB\nVmSwap:\t2048 kB\n") == 2 * MB


def test_child_watch_without_pidfd_uses_the_exit_pipe(monkeypatch):
    monkeypatch.delattr(os, "pidfd_open")                            # the path macOS and old kernels take
    r, w = os.pipe()

    def grab():
        os.close(r)
        blob = bytearray(300 * MB)
        for off in range(0, len(blob), 4096):
            blob[off] = 1
        time.sleep(30)

    pid = _child_that(grab)
    os.close(w)                                                      # only the child holds the write end
    status, killed = guard.ChildWatch(pid, 128 * MB, exit_fd=r).wait()
    os.close(r)
    assert killed is True and os.WTERMSIG(status) == signal.SIGKILL


def test_child_watch_without_pidfd_has_no_latency(monkeypatch):
    monkeypatch.delattr(os, "pidfd_open")

    def one(watch):
        r, w = os.pipe()
        pid = _child_that(lambda: os.close(r))
        os.close(w)
        t = time.perf_counter()
        if watch:
            guard.ChildWatch(pid, 1 << 30, exit_fd=r).wait()
        else:
            os.waitpid(pid, 0)
        d = time.perf_counter() - t
        os.close(r)
        return d

    assert statistics.median(one(True) for _ in range(100)) - statistics.median(one(False) for _ in range(100)) <= 0.002


def test_oom_score_adj_is_raised_in_the_child():
    r = _run("import guard\nguard.set_limits(1 << 30, 0)\nprint(open('/proc/self/oom_score_adj').read().strip())\n")
    assert r.returncode == 0, r.stderr
    assert r.stdout.strip() == "1000"
