# Drishti Engine · engines by contract, proven with a JDK only.
# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved. PROPRIETARY AND CONFIDENTIAL.
# See the LICENSE file in the root of this repository for the full terms.
"""The test worker of WorkerResidentTest: op ``alloc`` holds N megabytes, op ``mapsum`` reads a whole file through a map, op ``env`` answers
the environment's names. Fork mode runs a call in a child watched by ``guard.ChildWatch``; warm mode runs it in the process, under
``guard.start_watchdog``, exactly as the python engine's worker does."""
import json
import mmap
import os
import signal
import time

import channel
import guard

SETTINGS = channel.settings()
MEMORY = SETTINGS["memory"]
FORK = SETTINGS["mode"] == "fork"
CH = channel.Channel()


def work(msg):
    op = msg["op"]
    if op == "alloc":
        blob = bytearray(int(msg["mb"]) << 20)
        for i in range(0, len(blob), 4096):
            blob[i] = 1
        time.sleep(1.0)     # hold what was touched past one watchdog interval (0.25 s), as real work does
        return b"held"
    if op == "mapsum":
        with open(msg["path"], "rb") as f, mmap.mmap(f.fileno(), 0, access=mmap.ACCESS_READ) as m:
            total = 0
            for i in range(0, len(m), 4096):
                total += m[i + 1]
        return str(total).encode()
    return ",".join(sorted(os.environ)).encode()


ANS_R = [-1]


def run_fork(call, msg):
    ans_r, ans_w = os.pipe()
    ANS_R[0] = ans_r
    pid = os.fork()
    if pid == 0:
        code = 0
        try:
            os.close(ans_r)
            guard.set_limits(MEMORY, 0)
            CH.result(call.id, work(msg))
        except BaseException:  # noqa: BLE001
            code = 70
        finally:
            os._exit(code)
    os.close(ans_w)
    CH.started(call.id, pid)
    status, killed = guard.ChildWatch(pid, MEMORY, exit_fd=ANS_R[0]).wait()
    if killed:
        CH.error(call.id, "PYT-2072", f"resident memory above the limit of {MEMORY >> 20} MB")
    elif status != 0:
        CH.error(call.id, "PYT-2070", "the child ended abnormally")
    os.close(ans_r)


if not FORK:
    guard.start_watchdog(MEMORY)
CH.ready(cgroup="yes" if guard.cgroup_v2_delegated() else "no")
for call in CH.calls(lambda call_id: None):
    CH.running(call)
    try:
        msg = json.loads(call.body.decode("utf-8"))
        if FORK:
            run_fork(call, msg)
        else:
            CH.result(call.id, work(msg))
    finally:
        CH.running(None)
