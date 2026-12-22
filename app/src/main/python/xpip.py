"""X-Droid mini pip: downloads pure-Python wheels from PyPI for offline use."""
import io, json, os, re, shutil, urllib.request, zipfile


def _get(url):
    req = urllib.request.Request(url, headers={"User-Agent": "X-Droid/1.0"})
    with urllib.request.urlopen(req, timeout=60) as r:
        return r.read()


def _norm(n):
    return re.sub(r"[-_.]+", "-", n).lower()


def _name_of(spec):
    return re.split(r"[<>=!~;\[\s(]", spec.strip(), 1)[0]


def _install(spec, target, cb, seen):
    name = _name_of(spec)
    if not name:
        return
    key = _norm(name)
    if key in seen:
        return
    seen.add(key)
    cb.write("-> %s\n" % name)
    try:
        from importlib import metadata
        v = metadata.version(name)
        cb.write("   OK already included (%s %s)\n" % (name, v))
        return
    except Exception:
        pass
    try:
        data = json.loads(_get("https://pypi.org/pypi/%s/json" % name))
    except Exception as e:
        cb.write("   Not found / network problem: %s\n" % e)
        return
    version = data["info"]["version"]
    wheel = None
    for f in data.get("urls", []):
        if f.get("packagetype") == "bdist_wheel" and f["filename"].endswith("-none-any.whl"):
            wheel = f
            break
    if wheel is None:
        cb.write("   Native library: cannot be installed at runtime.\n   Add it to requirements.txt and rebuild on GitHub (it will be bundled offline).\n")
        return
    blob = _get(wheel["url"])
    os.makedirs(target, exist_ok=True)
    with zipfile.ZipFile(io.BytesIO(blob)) as z:
        z.extractall(target)
    cb.write("   OK %s %s\n" % (name, version))
    for req in data["info"].get("requires_dist") or []:
        cond = ""
        if ";" in req:
            req, cond = req.split(";", 1)
        if "extra" in cond:
            continue
        if re.search(r"win32|Windows|darwin|Darwin", cond) and "!=" not in cond:
            continue
        _install(req, target, cb, seen)


def install(spec, target, cb):
    try:
        _install(spec, target, cb, set())
        cb.write("\nDone.\n")
    except Exception as e:
        cb.write("\n[Error] %s\n" % e)


def _dist_infos(target):
    if not os.path.isdir(target):
        return []
    return sorted(d for d in os.listdir(target) if d.endswith(".dist-info"))


def list_installed(target):
    res = []
    for d in _dist_infos(target):
        base = d[:-len(".dist-info")]
        name, _, ver = base.rpartition("-")
        res.append("%s==%s" % (name or base, ver))
    return res


def uninstall(name, target):
    key = _norm(name)
    for d in _dist_infos(target):
        base = d[:-len(".dist-info")]
        n = base.rpartition("-")[0] or base
        if _norm(n) != key:
            continue
        rec = os.path.join(target, d, "RECORD")
        root = os.path.realpath(target)
        if os.path.exists(rec):
            with open(rec, encoding="utf-8") as f:
                for line in f:
                    rel = line.split(",")[0].strip()
                    if not rel:
                        continue
                    p = os.path.realpath(os.path.join(target, rel))
                    if p.startswith(root) and os.path.isfile(p):
                        os.remove(p)
        shutil.rmtree(os.path.join(target, d), ignore_errors=True)
        for dp, dn, fn in os.walk(target, topdown=False):
            if dp != target and not os.listdir(dp):
                os.rmdir(dp)
        return True
    return False


def list_bundled(target):
    res = []
    try:
        from importlib import metadata
        user = set(x.split("==")[0].lower() for x in list_installed(target))
        seen = set()
        for dist in metadata.distributions():
            n = dist.metadata["Name"]
            if not n or n.lower() in user or n.lower() in seen:
                continue
            seen.add(n.lower())
            res.append("%s==%s" % (n, dist.version))
    except Exception:
        pass
    return sorted(res, key=str.lower)
