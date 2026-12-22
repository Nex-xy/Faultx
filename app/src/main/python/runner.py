import sys, os, threading, ctypes, traceback, code

_tid = None
_repl = None


class _Out:
    encoding = "utf-8"
    errors = "replace"

    def __init__(self, cb):
        self.cb = cb

    def write(self, s):
        if not isinstance(s, str):
            s = str(s)
        if s:
            self.cb.write(s)
        return len(s)

    def writelines(self, lines):
        for l in lines:
            self.write(l)

    def flush(self):
        pass

    def isatty(self):
        return False


class _In:
    encoding = "utf-8"

    def __init__(self, src):
        self.src = src

    def readline(self, size=-1):
        return self.src.readLine()

    def read(self, size=-1):
        parts = []
        while True:
            l = self.src.readLine()
            if not l:
                break
            parts.append(l)
        return "".join(parts)

    def isatty(self):
        return False

    def __iter__(self):
        return self

    def __next__(self):
        l = self.readline()
        if not l:
            raise StopIteration
        return l


def _app_first():
    """Make the app's own modules (turtle lite, pygame lite) win over the stdlib (which needs Tk)."""
    try:
        d = os.path.dirname(os.path.abspath(__file__))
        for p in list(sys.path):
            if os.path.abspath(p) == d:
                sys.path.remove(p)
                sys.path.insert(0, p)
                break
    except Exception:
        pass


def setup(site):
    _app_first()
    if site not in sys.path:
        sys.path.append(site)
    try:
        import xshell
        xshell.install_hooks()
    except Exception:
        pass
    base = os.path.dirname(site)
    os.environ.setdefault("MPLBACKEND", "agg")
    cfg = os.path.join(base, "mplconfig")
    try:
        os.makedirs(cfg, exist_ok=True)
        os.environ.setdefault("MPLCONFIGDIR", cfg)
    except Exception:
        pass


def run(path, out_cb, in_src):
    global _tid
    _tid = threading.get_ident()
    old = (sys.stdout, sys.stderr, sys.stdin, list(sys.argv), os.getcwd())
    out = _Out(out_cb)
    sys.stdout = out
    sys.stderr = out
    sys.stdin = _In(in_src)
    folder = os.path.dirname(path)
    sys.argv = [path]
    added = False
    if folder not in sys.path:
        sys.path.insert(0, folder)
        added = True
    try:
        os.chdir(folder)
        with open(path, "r", encoding="utf-8") as f:
            src = f.read()
        g = {"__name__": "__main__", "__file__": path}
        exec(compile(src, path, "exec"), g)
    except SystemExit as e:
        if e.code not in (None, 0):
            print("[exit %s]" % (e.code,))
    except KeyboardInterrupt:
        print("\n[Stopped]")
    except BaseException as e:
        tb = e.__traceback__
        while tb is not None and tb.tb_frame.f_code.co_filename.endswith("runner.py"):
            tb = tb.tb_next
        traceback.print_exception(type(e), e, tb)
    finally:
        _tid = None
        sys.stdout, sys.stderr, sys.stdin = old[0], old[1], old[2]
        sys.argv = old[3]
        try:
            os.chdir(old[4])
        except Exception:
            pass
        if added:
            try:
                sys.path.remove(folder)
            except ValueError:
                pass


def stop():
    tid = _tid
    if tid is not None:
        ctypes.pythonapi.PyThreadState_SetAsyncExc(
            ctypes.c_ulong(tid), ctypes.py_object(KeyboardInterrupt))


def repl_push(line, out_cb):
    global _repl
    if _repl is None:
        _repl = code.InteractiveConsole({"__name__": "__console__"})
    old = (sys.stdout, sys.stderr)
    out = _Out(out_cb)
    sys.stdout = out
    sys.stderr = out
    try:
        return bool(_repl.push(line))
    except SystemExit:
        print("(exit() is disabled in the console)")
        return False
    finally:
        sys.stdout, sys.stderr = old
