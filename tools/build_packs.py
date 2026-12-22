"""Builds per-library packs (all wheels + deps, unpacked) for each Android ABI.

Output: out/<lib>-<abi>.zip and out/index.json
Chaquopy's Android wheels come from https://chaquo.com/pypi-13.1
"""
import glob
import json
import os
import re
import shutil
import subprocess
import sys
import tempfile
import zipfile
from concurrent.futures import ThreadPoolExecutor

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, "out")
ABIS = os.environ.get("XD_ABIS", "arm64_v8a,armeabi_v7a").split(",")
INDEX_URL = "https://chaquo.com/pypi-13.1"
# If a package has no Android wheel, try these alternatives (first one that works wins).
FALLBACKS = {
    "opencv-python-headless": ["opencv-python", "opencv-contrib-python-headless", "opencv-contrib-python"],
    "psycopg2-binary": ["psycopg2"],
    "pyaudio": ["PyAudio"],
}
TRIPLE = {"arm64_v8a": "aarch64-linux-android", "armeabi_v7a": "arm-linux-androideabi",
          "x86_64": "x86_64-linux-android"}


def norm(n):
    return re.sub(r"[-_.]+", "-", n).lower()


def read_list(path):
    names = []
    with open(path, encoding="utf-8") as f:
        for line in f:
            s = line.split("#")[0].strip()
            if s:
                names.append(s)
    return names


def find_cxx(abi):
    for var in ("ANDROID_NDK_HOME", "ANDROID_NDK_LATEST_HOME", "ANDROID_NDK_ROOT", "ANDROID_NDK"):
        ndk = os.environ.get(var)
        if not ndk:
            continue
        pat = os.path.join(ndk, "toolchains", "llvm", "prebuilt", "*", "sysroot", "usr", "lib",
                           TRIPLE.get(abi, "none"), "libc++_shared.so")
        m = glob.glob(pat)
        if m:
            return m[0]
    return None


def download(lib, abi, dest, deps=True):
    cmd = [sys.executable, "-m", "pip", "download", lib, "-d", dest,
           "--only-binary=:all:", "--python-version", "3.11", "--implementation", "cp",
           "--abi", "cp311", "--abi", "abi3", "--abi", "none",
           "--extra-index-url", INDEX_URL, "--no-input", "--disable-pip-version-check"]
    if not deps:
        cmd.append("--no-deps")
    for api in (21, 22, 23, 24, 26, 28, 29, 30):
        cmd += ["--platform", "android_%d_%s" % (api, abi)]
    r = subprocess.run(cmd, capture_output=True, text=True)
    return r.returncode == 0, (r.stdout + r.stderr)[-500:]


def build_one(lib, abi, exclude):
    """Returns (entry_or_None, report_line)."""
    candidates = [lib] + FALLBACKS.get(lib, [])
    last = "?"
    for cand in candidates:
        tmp = tempfile.mkdtemp()
        try:
            ok, log = download(cand, abi, tmp)
            partial = False
            if not ok:
                # some dependency has no Android build: keep the library itself (without deps)
                ok2, log2 = download(cand, abi, tmp, deps=False)
                if ok2:
                    ok, partial = True, True
            if not ok:
                lines = [l for l in log.strip().splitlines() if l.strip()]
                last = lines[-1][:160] if lines else "?"
                continue
            stage = os.path.join(tmp, "stage")
            os.makedirs(stage)
            version = ""
            for w in sorted(glob.glob(os.path.join(tmp, "*.whl"))):
                parts = os.path.basename(w).split("-")
                if norm(parts[0]) == norm(cand):
                    version = parts[1]
                if norm(parts[0]) in exclude:
                    continue
                with zipfile.ZipFile(w) as z:
                    z.extractall(stage)
            has_native = any(f.endswith(".so") for _, _, fs in os.walk(stage) for f in fs)
            libdir = os.path.join(stage, "chaquopy", "lib")
            if has_native and not os.path.exists(os.path.join(libdir, "libc++_shared.so")):
                cxx = find_cxx(abi)
                if cxx:
                    os.makedirs(libdir, exist_ok=True)
                    shutil.copy(cxx, libdir)
            fname = "%s-%s.zip" % (norm(lib), abi)
            zpath = os.path.join(OUT, fname)
            with zipfile.ZipFile(zpath, "w", zipfile.ZIP_DEFLATED) as zf:
                for dp, _, fs in os.walk(stage):
                    for f in fs:
                        full = os.path.join(dp, f)
                        zf.write(full, os.path.relpath(full, stage))
            size = os.path.getsize(zpath)
            entry = {"name": norm(lib), "abi": abi, "file": fname, "size": size,
                     "version": version, "native": has_native, "source": cand, "partial": partial}
            note = "" if cand == lib else " (using %s)" % cand
            if partial:
                note += " (without dependencies)"
            return entry, "OK   %s [%s] %.1f MB%s" % (lib, abi, size / 1048576.0, note)
        finally:
            shutil.rmtree(tmp, ignore_errors=True)
    return None, "SKIP %s [%s]: %s" % (lib, abi, last)


def main():
    packs_file = os.environ.get("XD_PACKS", os.path.join(ROOT, "packs.txt"))
    libs = read_list(packs_file)
    exclude = set(norm(re.split(r"[<>=!~\[ ]", n, 1)[0]) for n in read_list(os.path.join(ROOT, "requirements.txt")))
    shutil.rmtree(OUT, ignore_errors=True)
    os.makedirs(OUT)
    workers = int(os.environ.get("XD_WORKERS", "6"))
    for abi in ABIS:
        entries = []
        report = []
        with ThreadPoolExecutor(max_workers=workers) as ex:
            futs = [ex.submit(build_one, lib, abi, exclude) for lib in libs]
            for f in futs:
                try:
                    entry, line = f.result()
                except Exception as e:  # never let one library kill the whole job
                    entry, line = None, "SKIP (error) [%s]: %s" % (abi, e)
                print(line, flush=True)
                report.append(line)
                if entry:
                    entries.append(entry)
        with open(os.path.join(OUT, "index-%s.json" % abi), "w", encoding="utf-8") as f:
            json.dump(entries, f)
        with open(os.path.join(OUT, "report-%s.txt" % abi), "w", encoding="utf-8") as f:
            f.write("\n".join(report) + "\n")
        print("[%s] built %d / %d packs" % (abi, len(entries), len(libs)))
    if not glob.glob(os.path.join(OUT, "*.zip")):
        sys.exit(1)


if __name__ == "__main__":
    main()
