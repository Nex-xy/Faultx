"""Bridge to the in-app full-screen Display window (used by pygame lite and turtle lite)."""
from java import jclass

_B = None


def _bridge():
    global _B
    if _B is None:
        _B = jclass("com.xdroid.app.DisplayBridge")
    return _B


def show(w, h, title=""):
    _bridge().show(int(w), int(h), str(title))


def frame(img):
    if img.mode != "RGBA":
        img = img.convert("RGBA")
    _bridge().frame(img.width, img.height, img.tobytes())


def poll():
    """Returns [(type, x, y)]: d/m/u = touch down/move/up, k = key (x=android keycode, y=1 down/0 up), q = quit."""
    out = []
    for line in str(_bridge().poll()).split("\n"):
        if not line:
            continue
        t, x, y = line.split(",")
        out.append((t, float(x), float(y)))
    return out


def is_closed():
    return bool(_bridge().isClosed())


def close():
    _bridge().close()
