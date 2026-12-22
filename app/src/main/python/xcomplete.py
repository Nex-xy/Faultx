"""Editor intelligence: completion suggestions + live syntax check."""
import builtins
import importlib
import json
import keyword
import re
import sys

_WORD = re.compile(r"[A-Za-z_][A-Za-z0-9_]*")


def _imports(src):
    """alias -> module name, from `import a.b as c` / `import a` / `from a import b`."""
    m = {}
    for a, b in re.findall(r"^\s*import\s+([\w.]+)(?:\s+as\s+(\w+))?", src, re.M):
        m[b or a.split(".")[0]] = a if b else a.split(".")[0]
    for mod, name, alias in re.findall(r"^\s*from\s+([\w.]+)\s+import\s+(\w+)(?:\s+as\s+(\w+))?", src, re.M):
        m[alias or name] = mod + ":" + name
    return m


def _resolve(base, src):
    parts = base.split(".")
    first = parts[0]
    obj = None
    imp = _imports(src)
    try:
        if first in imp:
            target = imp[first]
            if ":" in target:
                mod, name = target.split(":")
                obj = getattr(importlib.import_module(mod), name)
            else:
                obj = importlib.import_module(target)
        elif first in sys.modules:
            obj = sys.modules[first]
        elif hasattr(builtins, first):
            obj = getattr(builtins, first)
        else:
            return None
        for p in parts[1:]:
            obj = getattr(obj, p)
        return obj
    except Exception:
        return None


def _jedi(src, line, col):
    try:
        import jedi
    except Exception:
        return None
    try:
        out = []
        for c in jedi.Script(src).complete(line, col)[:40]:
            out.append(c.name + ("()" if c.type in ("function", "class") else ""))
        return out
    except Exception:
        return None


def _fallback(src, token):
    if "." in token:
        base, _, part = token.rpartition(".")
        obj = _resolve(base, src)
        if obj is None:
            return []
        out = []
        for n in dir(obj):
            if not n.startswith(part):
                continue
            if n.startswith("_") and not part.startswith("_"):
                continue
            try:
                a = getattr(obj, n)
                out.append(n + ("()" if callable(a) else ""))
            except Exception:
                out.append(n)
            if len(out) >= 40:
                break
        return out
    pool = set(keyword.kwlist) | set(dir(builtins)) | set(_WORD.findall(src)) | set(_imports(src))
    res = []
    for w in sorted(pool, key=lambda x: (len(x), x)):
        if w.startswith(token) and w != token:
            if w in keyword.kwlist:
                res.append(w)
            elif hasattr(builtins, w) and callable(getattr(builtins, w)):
                res.append(w + "()")
            else:
                res.append(w)
    return res[:40]


def suggest(src, line, col, token):
    r = _jedi(src, line, col)
    if r is None or (not r and "." not in token):
        r = _fallback(src, token)
    return json.dumps(r[:40])


def check(src):
    try:
        compile(src, "<editor>", "exec")
        return "null"
    except SyntaxError as e:
        return json.dumps({"line": e.lineno or 1, "msg": e.msg})
    except Exception:
        return "null"
