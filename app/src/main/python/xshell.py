"""Makes shell-style commands work from inside Python scripts:
   os.system("pip install numpy"), subprocess.run(["pip", ...]), os.popen(...), ...
pip / python commands are handled in-process (the app has no real pip binary);
everything else goes to the Android shell (with busybox tools if installed)."""
import io
import os
import shlex
import subprocess
import sys
import traceback

import xlib
import xpip

_SH = "/system/bin/sh" if os.path.exists("/system/bin/sh") else "/bin/sh"
_cfg = {"bin": ""}
_orig = {}
_installed = False


def configure(bindir):
    _cfg["bin"] = bindir
    os.makedirs(bindir, exist_ok=True)
    _fix_path()


def _fix_path():
    b = _cfg["bin"]
    cur = os.environ.get("PATH", "/system/bin:/system/xbin")
    if b and b not in cur.split(":"):
        os.environ["PATH"] = b + ":" + cur


# ---------------------------------------------------------------- pip
def _pip(args):
    out = sys.stdout
    sub = args[0] if args else ""
    names = []
    it = iter(args[1:])
    for a in it:
        if a in ("-r", "--requirement"):
            try:
                with open(next(it)) as f:
                    for line in f:
                        line = line.split("#")[0].strip()
                        if line:
                            names.append(line)
            except Exception as e:
                out.write("pip: %s\n" % e)
                return 1, ""
        elif not a.startswith("-"):
            names.append(a)
    if sub == "install":
        if not names:
            out.write("pip install: nothing to install\n")
            return 1, ""
        for n in names:
            xlib.install_default(n, out)
        return 0, ""
    if sub == "uninstall":
        for n in names:
            ok = xlib.remove_pack(n, xlib._cfg["libs"]) or xpip.uninstall(n, xlib._cfg["site"])
            out.write(("Removed %s\n" if ok else "%s is not installed by you\n") % n)
        return 0, ""
    if sub in ("list", "freeze"):
        import json
        for n in json.loads(xlib.list_packs(xlib._cfg["libs"])):
            out.write(n + "\n")
        for s in xpip.list_installed(xlib._cfg["site"]):
            out.write(s + "\n")
        for s in xpip.list_bundled(xlib._cfg["site"]):
            out.write(s + "\n")
        return 0, ""
    if sub == "show":
        from importlib import metadata
        for n in names:
            try:
                m = metadata.metadata(n)
                out.write("Name: %s\nVersion: %s\nSummary: %s\n" % (m["Name"], m["Version"], m["Summary"]))
            except Exception:
                out.write("Package not found: %s\n" % n)
        return 0, ""
    out.write("usage: pip install|uninstall|list|show <name>\n")
    return 1, ""


# ------------------------------------------------------------- python
def _python(args):
    out = sys.stdout
    if not args:
        out.write("python: interactive mode is in the Output tab (type code at the bottom).\n")
        return 0, ""
    if args[0] in ("--version", "-V"):
        out.write("Python " + sys.version.split()[0] + "\n")
        return 0, ""
    if args[0] == "-c":
        src, fname, argv = (args[1] if len(args) > 1 else ""), "<string>", ["-c"] + args[2:]
    elif args[0] == "-m":
        if len(args) > 1 and args[1] == "pip":
            return _pip(args[2:])
        import runpy
        old = sys.argv
        sys.argv = args[1:]
        try:
            runpy.run_module(args[1], run_name="__main__", alter_sys=True)
            return 0, ""
        except SystemExit as e:
            return (e.code if isinstance(e.code, int) else 0), ""
        except BaseException:
            traceback.print_exc()
            return 1, ""
        finally:
            sys.argv = old
    else:
        try:
            with open(args[0], encoding="utf-8") as f:
                src = f.read()
        except Exception as e:
            out.write("python: can't open file '%s': %s\n" % (args[0], e))
            return 2, ""
        fname, argv = args[0], args
    old = sys.argv
    sys.argv = argv
    try:
        exec(compile(src, fname, "exec"), {"__name__": "__main__", "__file__": fname})
        return 0, ""
    except SystemExit as e:
        return (e.code if isinstance(e.code, int) else (0 if e.code is None else 1)), ""
    except BaseException:
        traceback.print_exc()
        return 1, ""
    finally:
        sys.argv = old


def handle_internal(cmdline):
    """Returns (exit_code, text) if the command is pip/python, else None."""
    try:
        toks = shlex.split(cmdline)
    except ValueError:
        return None
    if not toks:
        return None
    head = os.path.basename(toks[0])
    if head in ("pip", "pip3"):
        return _pip(toks[1:])
    if head in ("python", "python3", "python3.11"):
        return _python(toks[1:])
    return None


# ------------------------------------------------------------- hooks
def _cmdline(args):
    if isinstance(args, (list, tuple)):
        return " ".join(shlex.quote(str(a)) for a in args)
    return str(args)


def _in_console():
    return hasattr(sys.stdout, "cb")


def _shell_capture(cmd, cwd=None, env=None):
    p = _orig["run"]([_SH, "-c", cmd], stdout=subprocess.PIPE,
                     stderr=subprocess.STDOUT, cwd=cwd, env=env)
    return p.returncode, p.stdout.decode("utf-8", "replace")


def _os_system(cmd):
    r = handle_internal(cmd)
    if r is None:
        code, text = _shell_capture(cmd)
        sys.stdout.write(text)
    else:
        code = r[0]
    return (code << 8) if code else 0


def _os_popen(cmd, mode="r", buffering=-1):
    r = handle_internal(cmd)
    if r is None:
        _, text = _shell_capture(cmd)
    else:
        text = r[1]
    return io.StringIO(text)


def _run(args, *a, **kw):
    cl = _cmdline(args)
    r = handle_internal(cl)
    if r is not None:
        code, text = r
        want_text = kw.get("text") or kw.get("universal_newlines") or kw.get("encoding")
        if kw.get("capture_output") or kw.get("stdout") == subprocess.PIPE:
            out = text if want_text else text.encode()
            cp = subprocess.CompletedProcess(args, code, out, "" if want_text else b"")
        else:
            cp = subprocess.CompletedProcess(args, code)
        if kw.get("check") and code:
            raise subprocess.CalledProcessError(code, args)
        return cp
    if _in_console() and kw.get("stdout") is None and not kw.get("capture_output"):
        kw2 = dict(kw)
        kw2["stdout"] = subprocess.PIPE
        if kw2.get("stderr") is None:
            kw2["stderr"] = subprocess.STDOUT
        cp = _orig["run"](args, *a, **kw2)
        data = cp.stdout
        if data:
            sys.stdout.write(data if isinstance(data, str) else data.decode("utf-8", "replace"))
        cp.stdout = None
        return cp
    return _orig["run"](args, *a, **kw)


def _call(args, *a, **kw):
    return _run(args, *a, **kw).returncode


def _check_call(args, *a, **kw):
    kw["check"] = True
    _run(args, *a, **kw)
    return 0


def _getstatusoutput(cmd):
    r = handle_internal(cmd)
    if r is not None:
        return r[0], r[1].rstrip("\n")
    code, text = _shell_capture(cmd)
    return code, text.rstrip("\n")


def _getoutput(cmd):
    return _getstatusoutput(cmd)[1]


def install_hooks():
    global _installed
    if _installed:
        return
    _installed = True
    _orig["run"] = subprocess.run
    os.system = _os_system
    os.popen = _os_popen
    subprocess.run = _run
    subprocess.call = _call
    subprocess.check_call = _check_call
    subprocess.getstatusoutput = _getstatusoutput
    subprocess.getoutput = _getoutput
    _fix_path()


# ------------------------------------------------------- shell tools
def install_tools(bindir, repo, cb):
    """Downloads busybox (ls, grep, sed, awk, tar, wget, vi, ...) and links all applets."""
    os.makedirs(bindir, exist_ok=True)
    a = xlib.abi()
    urls = []
    if repo:
        urls.append(xlib._base(repo) + "busybox-" + a)
    ext = {"arm64_v8a": "armv8l", "armeabi_v7a": "armv7l", "x86_64": "x86_64", "x86": "i686"}.get(a)
    if ext:
        urls.append("https://busybox.net/downloads/binaries/1.31.0-defconfig-multiarch-musl/busybox-" + ext)
    data = None
    for u in urls:
        try:
            cb.write("Downloading %s\n" % u)
            d = xlib._get(u, cb, "busybox")
            if len(d) > 100000:
                data = d
                break
        except Exception as e:
            cb.write("  failed: %s\n" % e)
    if data is None:
        cb.write("Could not download the tools (check your internet).\n")
        return False
    path = os.path.join(bindir, "busybox")
    if os.path.exists(path):
        os.remove(path)
    with open(path, "wb") as f:
        f.write(data)
    os.chmod(path, 0o755)
    try:
        run = _orig.get("run", subprocess.run)
        r = run([path, "--list"], stdout=subprocess.PIPE, stderr=subprocess.STDOUT)
        names = r.stdout.decode().split()
        if r.returncode != 0 or not names:
            raise RuntimeError("busybox did not run: " + r.stdout.decode()[:200])
    except Exception as e:
        cb.write("Cannot execute busybox on this device: %s\n" % e)
        return False
    n = 0
    for name in names:
        link = os.path.join(bindir, name)
        if not os.path.lexists(link):
            try:
                os.symlink("busybox", link)
                n += 1
            except OSError:
                pass
    _fix_path()
    cb.write("Installed %d shell commands. Restarting shell...\n" % n)
    return True
