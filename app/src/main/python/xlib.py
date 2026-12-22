"""X-Droid library store: downloads prebuilt library packs from the GitHub Release
(tag 'libs') of your repo, unpacks them into app storage, and makes them importable offline."""
import ctypes
import glob
import importlib
import io
import json
import os
import re
import shutil
import struct
import sys
import urllib.request
import zipfile


def _norm(n):
    return re.sub(r"[-_.]+", "-", n).lower()


# import-name / alternative-name -> pack name
_ALIAS = {
    "cv2": "opencv-python-headless", "opencv": "opencv-python-headless",
    "opencv-python": "opencv-python-headless", "opencv-contrib-python": "opencv-python-headless",
    "opencv-contrib-python-headless": "opencv-python-headless",
    "pil": "pillow", "sklearn": "scikit-learn", "skimage": "scikit-image", "yaml": "pyyaml",
    "bs4": "beautifulsoup4", "dateutil": "python-dateutil", "docx": "python-docx",
    "pptx": "python-pptx", "crypto": "pycryptodome", "nacl": "pynacl", "serial": "pyserial",
    "telegram": "python-telegram-bot", "attr": "attrs", "jwt": "pyjwt", "magic": "python-magic",
    "slugify": "python-slugify", "dotenv": "python-dotenv", "fitz": "pymupdf", "tf": "tensorflow",
    "telebot": "pytelegrambotapi", "discord": "discord-py", "lightgbm": "lightgbm",
}

_cfg = {"repo": "", "libs": "", "site": ""}


def configure(repo, libs, site):
    _cfg["repo"] = repo
    _cfg["libs"] = libs
    _cfg["site"] = site


def install_default(name, cb):
    smart_install(name, _cfg["repo"], _cfg["libs"], _cfg["site"], cb)


def abi():
    bits = struct.calcsize("P") * 8
    m = os.uname().machine.lower()
    if "x86" in m or "amd64" in m:
        return "x86_64" if bits == 64 else "x86"
    return "arm64_v8a" if bits == 64 else "armeabi_v7a"


def _get(url, cb=None, label=""):
    req = urllib.request.Request(url, headers={"User-Agent": "X-Droid/1.0"})
    with urllib.request.urlopen(req, timeout=60) as r:
        total = int(r.headers.get("Content-Length") or 0)
        buf = io.BytesIO()
        done = 0
        last = -1
        while True:
            chunk = r.read(262144)
            if not chunk:
                break
            buf.write(chunk)
            done += len(chunk)
            if cb is not None and total:
                step = done * 10 // total
                if step != last:
                    last = step
                    cb.write("   %s %d%%\n" % (label, step * 10))
        return buf.getvalue()


def _base(repo):
    if repo.startswith("file://") or repo.startswith("http"):
        return repo.rstrip("/") + "/"
    return "https://github.com/%s/releases/download/libs/" % repo.strip("/")


def fetch_index(repo):
    try:
        data = json.loads(_get(_base(repo) + "index.json").decode("utf-8"))
        a = abi()
        packs = [p for p in data.get("packs", []) if p.get("abi") == a]
        return json.dumps({"ok": True, "abi": a, "packs": packs})
    except Exception as e:
        return json.dumps({"ok": False, "error": str(e)})


def _meta(target):
    return os.path.join(target, ".packs")


def list_packs(target):
    d = _meta(target)
    if not os.path.isdir(d):
        return json.dumps([])
    return json.dumps(sorted(f[:-4] for f in os.listdir(d) if f.endswith(".txt")))


def activate(target):
    os.makedirs(target, exist_ok=True)
    if target not in sys.path:
        sys.path.append(target)
    libdir = os.path.join(target, "chaquopy", "lib")
    if os.path.isdir(libdir):
        pending = sorted(glob.glob(os.path.join(libdir, "*.so")),
                         key=lambda p: (0 if "c++_shared" in p else 1, p))
        for _ in range(4):
            left = []
            for p in pending:
                try:
                    ctypes.CDLL(p, mode=ctypes.RTLD_GLOBAL)
                except OSError:
                    left.append(p)
            pending = left
            if not pending:
                break
    importlib.invalidate_caches()


def install_pack(repo, name, target, cb):
    """Returns True if installed, False if the pack is not in the store."""
    key = _norm(re.split(r"[<>=!~\[ ;]", name.strip(), 1)[0])
    key = _ALIAS.get(key, key)
    idx = json.loads(fetch_index(repo))
    if not idx.get("ok"):
        cb.write("Cannot load the library list: %s\n" % idx.get("error"))
        return False
    pk = None
    for p in idx["packs"]:
        if _norm(p["name"]) == key or key in [_norm(a) for a in p.get("aliases", [])]:
            pk = p
            break
    if pk is None:
        return False
    cb.write("-> %s (%.1f MB)\n" % (pk["name"], pk["size"] / 1048576.0))
    blob = _get(_base(repo) + pk["file"], cb, pk["name"])
    os.makedirs(target, exist_ok=True)
    root = os.path.realpath(target)
    names = []
    with zipfile.ZipFile(io.BytesIO(blob)) as z:
        for info in z.infolist():
            if info.is_dir():
                continue
            dest = os.path.realpath(os.path.join(target, info.filename))
            if not dest.startswith(root):
                continue
            os.makedirs(os.path.dirname(dest), exist_ok=True)
            if os.path.exists(dest):
                os.chmod(dest, 0o644)
                os.remove(dest)
            with z.open(info) as src, open(dest, "wb") as out:
                shutil.copyfileobj(src, out)
            os.chmod(dest, 0o444 if dest.endswith(".so") else 0o644)
            names.append(info.filename)
    os.makedirs(_meta(target), exist_ok=True)
    with open(os.path.join(_meta(target), pk["name"] + ".txt"), "w") as f:
        f.write("\n".join(names))
    activate(target)
    cb.write("   OK %s installed (works offline now)\n" % pk["name"])
    return True


def remove_pack(name, target):
    meta = os.path.join(_meta(target), _norm(name) + ".txt")
    if not os.path.exists(meta):
        return False
    with open(meta) as f:
        mine = set(f.read().split("\n"))
    others = set()
    for fn in os.listdir(_meta(target)):
        if fn.endswith(".txt") and fn != os.path.basename(meta):
            with open(os.path.join(_meta(target), fn)) as f:
                others |= set(f.read().split("\n"))
    root = os.path.realpath(target)
    for rel in mine - others:
        p = os.path.realpath(os.path.join(target, rel))
        if p.startswith(root) and os.path.isfile(p):
            try:
                os.chmod(p, 0o644)
                os.remove(p)
            except OSError:
                pass
    skip = (target, _meta(target))
    for dp, dn, fn in os.walk(target, topdown=False):
        if dp not in skip and not os.listdir(dp):
            os.rmdir(dp)
    os.remove(meta)
    return True


def _report_lines(repo):
    txt = _get(_base(repo) + "build-report.txt").decode("utf-8", "replace")
    a = abi()
    return [l for l in txt.splitlines() if ("[%s]" % a) in l]


def fetch_report(repo):
    try:
        return json.dumps({"ok": True, "text": "\n".join(_report_lines(repo))})
    except Exception as e:
        return json.dumps({"ok": False, "error": str(e)})


def _reason(repo, key):
    try:
        for l in _report_lines(repo):
            m = re.match(r"SKIP (\S+) \[\S+\]: (.*)", l)
            if m and _norm(m.group(1)) == key:
                return m.group(2)[:140]
    except Exception:
        pass
    return ""


_CV_SHIM = ("# X-Droid cv2 lite shim\nfrom xcv2 import *\nfrom xcv2 import __version__\n\n\n"
            "def __getattr__(n):\n    import xcv2\n    return getattr(xcv2, n)\n")


def _install_cv_shim(repo, target, cb):
    try:
        import PIL  # noqa: F401
    except ImportError:
        cb.write("   Installing Pillow (needed by cv2 lite)...\n")
        try:
            install_pack(repo, "pillow", target, cb)
        except Exception as e:
            cb.write("   Pillow: %s\n" % e)
    os.makedirs(_meta(target), exist_ok=True)
    with open(os.path.join(target, "cv2.py"), "w") as f:
        f.write(_CV_SHIM)
    with open(os.path.join(_meta(target), "opencv-lite.txt"), "w") as f:
        f.write("cv2.py")
    activate(target)
    cb.write("   Real OpenCV has no Android build for this Python version.\n"
             "   Installed 'cv2 lite': imread, imwrite, resize, cvtColor, blur, GaussianBlur,\n"
             "   threshold, Canny, drawing, flip/rotate, morphology, bitwise ops. (no camera/video)\n"
             "   `import cv2` works now.\n")


def smart_install(name, repo, target, site, cb):
    """Library store first; falls back to pure-Python PyPI install."""
    if not repo:
        repo = _cfg["repo"]
    target = target or _cfg["libs"]
    site = site or _cfg["site"]
    try:
        if install_pack(repo, name, target, cb):
            return
    except Exception as e:
        cb.write("[store error] %s\n" % e)
        return
    key = _norm(re.split(r"[<>=!~\[ ;]", name.strip(), 1)[0])
    key = _ALIAS.get(key, key)
    reason = _reason(repo, key)
    if key == "opencv-python-headless":
        if reason:
            cb.write("   Store: %s\n" % reason)
        _install_cv_shim(repo, target, cb)
        return
    if reason:
        cb.write("   Not built for Android (build report): %s\n" % reason)
    import xpip
    xpip.install(name, site, cb)
