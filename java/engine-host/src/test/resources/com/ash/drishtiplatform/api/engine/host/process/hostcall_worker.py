# Drishti Engine · engines by contract, proven with a JDK only.
# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved. PROPRIETARY AND CONFIDENTIAL.
# See the LICENSE file in the root of this repository for the full terms.
"""The test worker of HostCallWireTest: op ``ask`` makes ``n`` host calls named ``name`` (body ``payload`` + index) and answers every
answer as ``code|body`` lines; in fork mode a child makes them through the per-call pipe, in warm mode the worker itself."""
import json
import os
import signal
import sys

import channel

SETTINGS = channel.settings()
FORK = SETTINGS["mode"] == "fork"
CH = channel.Channel()
CHILD = [0]


def on_cancel(call_id):
    if CHILD[0]:
        os.kill(CHILD[0], signal.SIGKILL)


def ask(call_id, msg, ask_one):
    lines = []
    for i in range(msg["n"]):
        code, body = ask_one(call_id, msg["name"], (msg["payload"] + str(i)).encode("utf-8"))
        lines.append(code + "|" + body.decode("utf-8"))
    return "\n".join(lines).encode("utf-8")


def run_fork(call, msg):
    cb_r, cb_w = os.pipe()
    CH.relay_answers(call.id, cb_w)
    pid = os.fork()
    if pid == 0:
        code = 0
        try:
            os.close(cb_w)
            out = ask(call.id, msg, lambda i, n, b: channel.host_call_fd(1, cb_r, i, n, b, 30.0))
            CH.result(call.id, out)
        except BaseException:  # noqa: BLE001
            code = 70
        finally:
            os._exit(code)
    os.close(cb_r)
    CHILD[0] = pid
    _, status = os.waitpid(pid, 0)
    CHILD[0] = 0
    CH.relay_answers(call.id, None)
    os.close(cb_w)
    if status != 0:
        CH.error(call.id, "ENG-5010", "the child was stopped")


CH.ready()
for call in CH.calls(on_cancel):
    CH.running(call)
    try:
        msg = json.loads(call.body.decode("utf-8"))
        if call.op == "stray":  # a HOSTCALL for a call id nobody runs: the host drops it with a log line and the call goes on
            CH.send(channel.HOSTCALL, call.id + 999, "x", b"{}")
            CH.result(call.id, b"alive")
        elif call.op != "ask":
            CH.error(call.id, "ENG-9000", "no op " + call.op)
        elif FORK:
            run_fork(call, msg)
        else:
            CH.result(call.id, ask(call.id, msg, lambda i, n, b: CH.host_call(i, n, b, 30.0)))
    finally:
        CH.running(None)
