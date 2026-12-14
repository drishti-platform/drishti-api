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


# The supervisor's sandbox entry (review D7, P10): moved here from the python engine's worker package (drishti-engines
# python/worker/src/drishti_engine_python/guard.py, which lane W2 deletes); the supervisor extracts it beside boot.py and channel.py.
"""The worker's sandbox and limits .

- An audit hook (PEP 578) refuses sockets, new processes (``subprocess``, ``os.system``, ``os.exec*``, ``os.fork``) and any write, rename,
  removal or new folder outside the request's scratch folder. A hook cannot be removed once installed: in fork mode it is installed in the
  request's child only (the parent must still fork); in warm mode once, after the engines are imported, with the scratch folder switched
  per request.
- The strict sandbox (``--isolate strict``, Linux only, for code people write): the worker leaves the network at start (a user and a
  network namespace of its own, with no interface: no connection to anything, whatever library tries), and each request's fork child is
  held by the kernel (Landlock) to reading the Python installation, the system libraries and its scratch folder, and to writing its
  scratch folder only, before any of the request's code runs. Where either is missing the worker does not start, and says why.
- Limits: the memory limit is **resident private memory** (anonymous and shared-memory pages; clean pages of mapped files never count, so
  a worker may map a store far larger than its limit). A fork child is watched from outside by its parent (:class:`ChildWatch`: a pidfd
  or kqueue wait, a read every 250 ms, SIGKILL above the limit); a warm worker (Windows) watches itself every 250 ms and exits with
  :data:`EXIT_MEMORY`. ``RLIMIT_AS`` stays in the fork child only as a backstop (:func:`backstop`), as does ``RLIMIT_CPU`` for CPU seconds.
  The supervisor also enforces the wall time from outside.
- Leases: a request may name host-owned files to map read-only. The fork child opens them (:func:`open_leases`) before the strict
  sandbox closes, checks their identity, and keeps the descriptors; the sandbox then holds no rule for those paths.
"""
from __future__ import annotations

import os
import select
import signal
import stat
import sys
import threading

EXIT_MEMORY = 86

_WRITE_FLAGS = os.O_WRONLY | os.O_RDWR | os.O_CREAT | os.O_APPEND | os.O_TRUNC
_PROCESS_EVENTS = ("subprocess.Popen", "os.system", "os.exec", "os.posix_spawn", "os.spawn", "os.fork", "os.forkpty", "os.startfile",
                   "pty.spawn")
_PATH_EVENTS = {"os.remove": 0, "os.rmdir": 0, "os.mkdir": 0, "os.rename": (0, 1), "os.replace": (0, 1), "os.truncate": 0,
                "os.chmod": 0, "os.chown": 0, "os.link": (0, 1), "os.symlink": (0, 1), "shutil.rmtree": 0, "shutil.copyfile": 1,
                "shutil.move": (0, 1), "os.utime": 0}


class Sandbox:
    """The rules of the worker's sandbox, with the scratch folder of the request being run (None between requests: nothing may be
    written then)."""

    def __init__(self):
        self.scratch: str | None = None
        self.refused: str | None = None
        self.installed = False

    def allowed_path(self, path) -> bool:
        if isinstance(path, int):
            return True  # an open file descriptor: its opening was checked
        try:
            p = os.path.realpath(os.fsdecode(path))
        except (TypeError, ValueError):
            return False
        if p == os.path.realpath(os.devnull):
            return True
        root = self.scratch
        if root is None:
            return False
        root = os.path.realpath(root)
        return p == root or p.startswith(root + os.sep)

    def _refuse(self, what: str):
        self.refused = what
        raise PermissionError(f"the compute sandbox refuses {what}")

    def hook(self, event: str, args) -> None:
        if event.startswith("socket.") and event not in ("socket.gethostname",):
            self._refuse("network access (" + event + ")")
        if event.startswith(_PROCESS_EVENTS):
            self._refuse("starting processes (" + event + ")")
        if event == "open":
            path, mode, flags = (tuple(args) + (None, None, None))[:3]
            writes = (isinstance(mode, str) and any(c in mode for c in "wax+")) or (isinstance(flags, int) and flags & _WRITE_FLAGS)
            if writes and not self.allowed_path(path):
                self._refuse(f"writing outside the scratch folder ({path})")
        elif event in _PATH_EVENTS:
            idx = _PATH_EVENTS[event]
            for i in (idx if isinstance(idx, tuple) else (idx,)):
                if i < len(args) and not self.allowed_path(args[i]):
                    self._refuse(f"changing files outside the scratch folder ({event} {args[i]})")

    def install(self) -> None:
        if not self.installed:
            sys.addaudithook(self.hook)
            self.installed = True


def backstop(memory: int, mapped: int) -> int:
    """The address-space ceiling kept only as a last fence behind the resident watch: 0 (none) when there is no memory limit, else
    ``max(4 * memory, 8 GiB)`` plus the bytes of the files the request maps (a mapping counts in the address space, never in the limit)."""
    if memory <= 0:
        return 0
    return max(4 * memory, 8 << 30) + max(0, mapped)


def set_limits(memory: int, cpu_seconds: int, mapped: int = 0) -> None:
    """POSIX limits for the process (the fork child): the address-space backstop and CPU time. Nothing on Windows (the watchdog covers
    memory). The limit itself (``memory``, resident private bytes) is watched from outside, by :class:`ChildWatch`."""
    if sys.platform.startswith("linux"):
        try:                                                            # if the machine runs out, the kernel picks this child, not the server
            with open("/proc/self/oom_score_adj", "w", encoding="ascii") as f:
                f.write("1000")
        except OSError:
            pass
    try:
        import resource  # noqa: WPS433 (POSIX only)
    except ImportError:
        return
    fence = backstop(memory, mapped)
    if fence > 0:
        resource.setrlimit(resource.RLIMIT_AS, (fence, fence))
    if cpu_seconds > 0:
        resource.setrlimit(resource.RLIMIT_CPU, (cpu_seconds, cpu_seconds + 5))


# ---- the resident private measure -----------------------------------------------------------------------------------------------------

_said_unreadable = False


def _say_unreadable(why: str) -> None:
    """Says once, on standard error, that the memory limit cannot be measured here (the backstop alone applies): never a silent zero."""
    global _said_unreadable
    if not _said_unreadable:
        _said_unreadable = True
        sys.stderr.write(f"engine-python: the resident memory of a process cannot be read here ({why}); only the address-space backstop applies\n")
        sys.stderr.flush()


def parse_status(text: str) -> int | None:
    """``RssAnon + RssShmem + VmSwap`` (+ ``HugetlbPages`` when present) of a ``/proc/<pid>/status`` text, in bytes. Swapped-out pages
    stay in the measure, so a leak is not hidden by swap or zram. None when there is no ``RssAnon`` line (the process has just ended).
    Raises ValueError for a line that is not a number."""
    got = {}
    for line in text.splitlines():
        key, _, rest = line.partition(":")
        if key in ("RssAnon", "RssShmem", "VmSwap", "HugetlbPages"):
            parts = rest.split()
            if not parts:
                raise ValueError(key)
            got[key] = int(parts[0]) * 1024
    if "RssAnon" not in got:
        return None
    return got["RssAnon"] + got.get("RssShmem", 0) + got.get("VmSwap", 0) + got.get("HugetlbPages", 0)


#: ``ri_phys_footprint`` is the 8th 64-bit word after the 16-byte uuid of ``rusage_info_v2`` (macOS ``proc_pid_rusage``).
_RUSAGE_V2_FOOTPRINT_WORD = 2 + 7


def footprint_of(words) -> int:
    """The physical footprint out of the 64-bit words of a ``rusage_info_v2`` record (uuid first, two words)."""
    return int(words[_RUSAGE_V2_FOOTPRINT_WORD])


def _windows_private(pid) -> int | None:
    import ctypes  # noqa: WPS433 (Windows: psapi through the standard library, no extra package)
    from ctypes import wintypes

    class _Counters(ctypes.Structure):
        _fields_ = [("cb", wintypes.DWORD), ("PageFaultCount", wintypes.DWORD), ("PeakWorkingSetSize", ctypes.c_size_t),
                    ("WorkingSetSize", ctypes.c_size_t), ("QuotaPeakPagedPoolUsage", ctypes.c_size_t),
                    ("QuotaPagedPoolUsage", ctypes.c_size_t), ("QuotaPeakNonPagedPoolUsage", ctypes.c_size_t),
                    ("QuotaNonPagedPoolUsage", ctypes.c_size_t), ("PagefileUsage", ctypes.c_size_t),
                    ("PeakPagefileUsage", ctypes.c_size_t), ("PrivateUsage", ctypes.c_size_t)]
    c = _Counters()
    c.cb = ctypes.sizeof(c)
    kernel32 = ctypes.windll.kernel32
    handle = kernel32.GetCurrentProcess() if pid is None else kernel32.OpenProcess(0x1000, False, pid)   # PROCESS_QUERY_LIMITED_INFORMATION
    if not handle:
        return None
    try:
        ok = ctypes.windll.psapi.GetProcessMemoryInfo(handle, ctypes.byref(c), c.cb)
    finally:
        if pid is not None:
            kernel32.CloseHandle(handle)
    return int(c.PrivateUsage) if ok else None


def _macos_footprint(pid) -> int | None:
    import ctypes  # noqa: WPS433 (macOS: libproc is a system library)
    import ctypes.util
    lib = ctypes.CDLL(ctypes.util.find_library("proc"), use_errno=True)
    buf = (ctypes.c_uint64 * 32)()                                      # rusage_info_v2 is 21 words; room to spare
    if lib.proc_pid_rusage(ctypes.c_int(os.getpid() if pid is None else pid), ctypes.c_int(2), ctypes.byref(buf)) != 0:
        return None
    return footprint_of(buf)


def resident_private_bytes(pid: int | None = None) -> int | None:
    """The private resident memory of a process (this one when ``pid`` is None): the anonymous and shared-memory pages it holds. Clean
    pages of mapped files never count, so a worker may map a store far larger than its limit. Linux: ``RssAnon + RssShmem + VmSwap``; Windows:
    ``PrivateUsage``; macOS: ``ri_phys_footprint``. None when it cannot be read (said once on standard error)."""
    try:
        if sys.platform.startswith("linux"):
            with open("/proc/self/status" if pid is None else f"/proc/{pid}/status", "r", encoding="ascii", errors="replace") as f:
                return parse_status(f.read())                                   # None: the process has just ended
        if os.name == "nt":
            got = _windows_private(pid)
        elif sys.platform == "darwin":
            got = _macos_footprint(pid)
        else:
            _say_unreadable(f"no measure for {sys.platform}")
            return None
        if got is None:
            _say_unreadable("the system call failed")
        return got
    except (OSError, ValueError, AttributeError, TypeError) as e:
        if isinstance(e, FileNotFoundError) and pid is not None:
            return None                                                 # the process has just ended: nothing to say
        _say_unreadable(type(e).__name__)
        return None


def start_watchdog(memory: int, interval: float = 0.25) -> None:
    """A daemon thread that ends the process with EXIT_MEMORY when its resident private memory passes ``memory`` (warm workers)."""
    if memory <= 0:
        return

    def watch():
        ev = threading.Event()
        while not ev.wait(interval):
            used = resident_private_bytes()
            if used is not None and used > memory:
                sys.stderr.write(f"engine-python: resident memory above the limit of {memory >> 20} MB; the worker stops\n")
                sys.stderr.flush()
                os._exit(EXIT_MEMORY)

    threading.Thread(target=watch, name="drishti-memory-watchdog", daemon=True).start()


class ChildWatch:
    """Waits for one fork child from its PARENT and kills it (SIGKILL) when its resident private memory passes ``memory``. No thread, and
    no latency: it waits on the child's pidfd (Linux 5.3+), else on ``exit_fd``, the read end of the pipe whose write end only the child
    holds (it turns readable or hung up the moment the child answers or dies), and returns as soon as either does; the memory is read
    every ``interval`` seconds while it runs. ``memory <= 0``, or neither a pidfd nor an ``exit_fd``, is a plain ``waitpid`` (without a
    watch, said once on standard error)."""

    def __init__(self, pid: int, memory: int, interval: float = 0.25, exit_fd: int = -1):
        self.pid, self.memory, self.interval, self.exit_fd = pid, memory, interval, exit_fd
        self.killed = False

    def _over(self) -> None:
        used = resident_private_bytes(self.pid)
        if used is not None and used > self.memory:
            self.killed = True
            try:
                os.kill(self.pid, signal.SIGKILL)
            except ProcessLookupError:
                pass

    def _pidfd(self) -> int:
        if hasattr(os, "pidfd_open"):
            try:
                return os.pidfd_open(self.pid)
            except OSError:                                             # ENOSYS (before 5.3), EPERM: the pipe does the same
                return -1
        return -1

    def wait(self) -> tuple[int, bool]:
        """Returns ``(waitpid status, killed by this watch)``."""
        if self.memory <= 0:
            return os.waitpid(self.pid, 0)[1], False
        pidfd = self._pidfd()
        fd = pidfd if pidfd >= 0 else self.exit_fd
        if fd < 0:
            _say_unreadable("no pidfd and no exit pipe to wait on, so the child is not watched")
            return os.waitpid(self.pid, 0)[1], False
        try:
            poller = select.poll()
            poller.register(fd, select.POLLIN | select.POLLHUP)
            while not poller.poll(int(self.interval * 1000)):
                if not self.killed:
                    self._over()
        finally:
            if pidfd >= 0:
                os.close(pidfd)
        return os.waitpid(self.pid, 0)[1], self.killed


def cgroup_v2_delegated() -> bool:
    """True when this process's cgroup (v2) is one it may write: reported in the ready line only, never used."""
    try:
        with open("/proc/self/cgroup", "r", encoding="ascii") as f:
            for line in f:
                if line.startswith("0::"):
                    control = os.path.join("/sys/fs/cgroup", line[3:].strip().lstrip("/"), "cgroup.subtree_control")
                    return os.access(control, os.W_OK)
    except OSError:
        return False
    return False


def open_leases(leases: dict) -> dict:
    """Opens each leased file (name -> ``{path, size, mtime_ns, dev, ino}``) read-only, without following a link, and checks that it is
    the very file the host looked at: device, inode, size and modification time. Returns name -> descriptor. The fork child calls this
    BEFORE :func:`restrict_files`, so the sandbox needs no rule for the path and the request's code cannot open it again. Raises
    PermissionError (closing what it opened) when a file changed."""
    flags = os.O_RDONLY | getattr(os, "O_CLOEXEC", 0) | getattr(os, "O_NOFOLLOW", 0) | getattr(os, "O_NONBLOCK", 0) | getattr(os, "O_BINARY", 0)
    fds: dict = {}
    try:
        for name, lease in leases.items():
            fd = os.open(lease["path"], flags)
            fds[name] = fd
            st = os.fstat(fd)
            if not stat.S_ISREG(st.st_mode):
                raise PermissionError(f"the leased file {name} is not a regular file")
            same = st.st_size == lease["size"] and st.st_mtime_ns == lease["mtime_ns"]
            if lease.get("dev") or lease.get("ino"):                    # Windows: the host sends 0 and 0
                same = same and st.st_dev == lease["dev"] and st.st_ino == lease["ino"]
            if not same:
                raise PermissionError(f"the leased file {name} changed after the host checked it")
    except BaseException:
        for fd in fds.values():
            os.close(fd)
        raise
    return fds


def check_leases(leases: dict, fds: dict) -> None:
    """Asks each open lease descriptor again: size and modification time must still be what the host sent. A store rewritten in place
    while the request read it must never give a silent wrong number. Raises PermissionError."""
    for name, lease in leases.items():
        st = os.fstat(fds[name])
        if st.st_size != lease["size"] or st.st_mtime_ns != lease["mtime_ns"]:
            raise PermissionError(f"the leased file {name} changed while it was read")


# ---- the strict sandbox (Linux): a network namespace for the worker, a Landlock rule per request -------------------------------------

_SYS_LANDLOCK_CREATE_RULESET, _SYS_LANDLOCK_ADD_RULE, _SYS_LANDLOCK_RESTRICT_SELF = 444, 445, 446   # one number on every Linux architecture
_LANDLOCK_CREATE_RULESET_VERSION = 1
_RULE_PATH_BENEATH = 1
_PR_SET_NO_NEW_PRIVS = 38
_FS_EXECUTE, _FS_WRITE_FILE, _FS_READ_FILE, _FS_READ_DIR = 1 << 0, 1 << 1, 1 << 2, 1 << 3
#: Folders and files a request may read besides its scratch folder: system libraries, time zones, and what the interpreter and numeric
#: libraries read about the machine. Python's own folders and the module path are added at run time.
READ_ROOTS = ("/usr/lib", "/lib", "/lib64", "/usr/lib64", "/usr/local/lib", "/usr/share/zoneinfo", "/etc/localtime", "/etc/ld.so.cache",
              "/proc/self", "/proc/meminfo", "/proc/cpuinfo", "/proc/stat", "/sys/devices/system/cpu", "/sys/fs/cgroup", "/dev/null",
              "/dev/urandom", "/dev/zero", "/dev/random")


def _libc():
    import ctypes  # noqa: WPS433 (the worker's own use, before any request's code; a request may not import it)
    return ctypes, ctypes.CDLL(None, use_errno=True)


def landlock_abi() -> int:
    """The Landlock ABI the kernel offers (0: none)."""
    if not sys.platform.startswith("linux"):
        return 0
    ctypes, libc = _libc()
    v = libc.syscall(ctypes.c_long(_SYS_LANDLOCK_CREATE_RULESET), None, ctypes.c_size_t(0), ctypes.c_uint32(_LANDLOCK_CREATE_RULESET_VERSION))
    return int(v) if v > 0 else 0


def strict_unavailable(mode: str) -> str | None:
    """Why the strict sandbox cannot be had here, or None."""
    if not sys.platform.startswith("linux"):
        return f"it needs Linux (a network namespace and Landlock); this is {sys.platform}"
    if mode != "fork":
        return "it needs fork mode (a fresh child per request)"
    abi = landlock_abi()
    if abi < 1:
        return "the kernel offers no Landlock (Linux 5.13 or later, with Landlock enabled)"
    return None


def _unshare(flags: int) -> None:
    if hasattr(os, "unshare"):
        os.unshare(flags)
        return
    ctypes, libc = _libc()
    if libc.unshare(ctypes.c_int(flags)) != 0:
        e = ctypes.get_errno()
        raise OSError(e, os.strerror(e))


def leave_network() -> str:
    """Moves this process into a user namespace and a network namespace of its own (no interface but a loopback that is down): from here
    on nothing it or its children run can reach a network. Its own user and group are mapped to themselves, so files keep their owner."""
    uid, gid = os.getuid(), os.getgid()
    _unshare(0x10000000 | 0x40000000)                                   # CLONE_NEWUSER | CLONE_NEWNET
    with open("/proc/self/setgroups", "w", encoding="ascii") as f:
        f.write("deny")
    with open("/proc/self/uid_map", "w", encoding="ascii") as f:
        f.write(f"{uid} {uid} 1")
    with open("/proc/self/gid_map", "w", encoding="ascii") as f:
        f.write(f"{gid} {gid} 1")
    import socket  # noqa: WPS433 (the check that the namespace holds)
    s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    try:
        s.connect(("192.0.2.1", 9))
        raise OSError("a connection was still possible after leaving the network")
    except OSError as e:
        if "still possible" in str(e):
            raise
    finally:
        s.close()
    return "namespace"


def restrict_files(scratch: str, extra_read: tuple = ()) -> int:
    """Holds this process (a request's fork child) and its children to reading the Python installation, the module path, the system
    libraries and ``scratch``, and to writing ``scratch`` only (Landlock; TCP too, from ABI 4). Returns the ABI used; raises OSError."""
    ctypes, libc = _libc()
    abi = landlock_abi()
    if abi < 1:
        raise OSError("the kernel offers no Landlock")
    fs = (1 << 13) - 1                                                  # execute .. make symlink (ABI 1)
    if abi >= 2:
        fs |= 1 << 13                                                   # refer
    if abi >= 3:
        fs |= 1 << 14                                                   # truncate
    if abi >= 5:
        fs |= 1 << 15                                                   # ioctl on devices
    net = 0b11 if abi >= 4 else 0                                       # bind and connect TCP: no rule, so none
    scoped = 0b11 if abi >= 6 else 0                                    # abstract unix sockets and signals outside the sandbox

    class _Ruleset(ctypes.Structure):
        _fields_ = [("fs", ctypes.c_uint64), ("net", ctypes.c_uint64), ("scoped", ctypes.c_uint64)]

    class _PathBeneath(ctypes.Structure):
        _pack_ = 1
        _fields_ = [("allowed", ctypes.c_uint64), ("fd", ctypes.c_int32)]

    attr = _Ruleset(fs, net, scoped)
    size = 8 if abi < 4 else 16 if abi < 6 else 24
    rs = libc.syscall(ctypes.c_long(_SYS_LANDLOCK_CREATE_RULESET), ctypes.byref(attr), ctypes.c_size_t(size), ctypes.c_uint32(0))
    if rs < 0:
        e = ctypes.get_errno()
        raise OSError(e, "landlock_create_ruleset: " + os.strerror(e))
    try:
        read = _FS_EXECUTE | _FS_READ_FILE | _FS_READ_DIR
        roots = {os.path.realpath(p) for p in sys.path if p and os.path.isabs(p)}
        roots |= {os.path.realpath(p) for p in (sys.prefix, sys.base_prefix, sys.exec_prefix, sys.base_exec_prefix)}
        roots |= {os.path.realpath(os.path.dirname(sys.executable))}
        extra = {os.path.realpath(p) for p in extra_read}
        where = os.path.realpath(scratch)
        for root in sorted(roots | extra):
            if where == root or where.startswith(root.rstrip(os.sep) + os.sep):
                raise OSError(f"the module path {root} contains the scratch folder")
        rules = [(p, read) for p in sorted(roots | set(READ_ROOTS) | extra)] + [(os.path.realpath(scratch), fs)]
        for path, rights in rules:
            try:
                fd = os.open(path, os.O_PATH | os.O_CLOEXEC)
            except OSError:
                continue                                                # a root this machine does not have
            try:
                if not os.path.isdir(path):
                    # a file rule reads (EXECUTE only governs execve; dlopen and mmap need READ_FILE); /dev/null is also written, as the hook allows
                    rights = _FS_READ_FILE | (_FS_WRITE_FILE if path == "/dev/null" else 0)
                rule = _PathBeneath(rights & fs, fd)
                if libc.syscall(ctypes.c_long(_SYS_LANDLOCK_ADD_RULE), ctypes.c_int(rs), ctypes.c_int(_RULE_PATH_BENEATH), ctypes.byref(rule),
                                ctypes.c_uint32(0)) < 0:
                    e = ctypes.get_errno()
                    raise OSError(e, f"landlock_add_rule {path}: " + os.strerror(e))
            finally:
                os.close(fd)
        if libc.prctl(ctypes.c_int(_PR_SET_NO_NEW_PRIVS), ctypes.c_ulong(1), ctypes.c_ulong(0), ctypes.c_ulong(0), ctypes.c_ulong(0)) != 0:
            e = ctypes.get_errno()
            raise OSError(e, "no_new_privs: " + os.strerror(e))
        if libc.syscall(ctypes.c_long(_SYS_LANDLOCK_RESTRICT_SELF), ctypes.c_int(rs), ctypes.c_uint32(0)) < 0:
            e = ctypes.get_errno()
            raise OSError(e, "landlock_restrict_self: " + os.strerror(e))
    finally:
        os.close(rs)
    return abi
