"""X-Droid 'pygame lite': a pygame-compatible SUBSET drawn in the app's Display window.
Touch = mouse (MOUSEBUTTONDOWN/UP/MOTION). No audio. Not all of pygame is implemented."""
import math as _math
import os
import sys
import time as _time
import types as _types

from PIL import Image, ImageColor, ImageDraw, ImageFont

import xdisplay

__version__ = "2.5.0-xdroid-lite"
ver = version = __version__


class error(Exception):
    pass


# ----------------------------------------------------------------- constants
QUIT, ACTIVEEVENT, KEYDOWN, KEYUP = 256, 32768, 768, 769
MOUSEMOTION, MOUSEBUTTONDOWN, MOUSEBUTTONUP = 1024, 1025, 1026
USEREVENT, VIDEORESIZE = 32847, 32769
SRCALPHA, FULLSCREEN, RESIZABLE, DOUBLEBUF, HWSURFACE, NOFRAME, SCALED = 65536, -2147483648, 16, 1073741824, 1, 32, 512
BLEND_ADD = BLEND_SUB = BLEND_MULT = BLEND_RGBA_ADD = 0
K_BACKSPACE, K_TAB, K_RETURN, K_ESCAPE, K_SPACE = 8, 9, 13, 27, 32
K_UP, K_DOWN, K_RIGHT, K_LEFT = 1073741906, 1073741905, 1073741903, 1073741904
for _i in range(26):
    globals()["K_" + chr(97 + _i)] = 97 + _i
for _i in range(10):
    globals()["K_%d" % _i] = 48 + _i
_ANDROID_KEYS = {19: K_UP, 20: K_DOWN, 21: K_LEFT, 22: K_RIGHT, 66: K_RETURN, 62: K_SPACE, 111: K_ESCAPE,
                 67: K_BACKSPACE, 61: K_TAB}
for _i in range(26):
    _ANDROID_KEYS[29 + _i] = 97 + _i
for _i in range(10):
    _ANDROID_KEYS[7 + _i] = 48 + _i


# --------------------------------------------------------------------- color
def _rgba(c):
    if isinstance(c, Color):
        return (c.r, c.g, c.b, c.a)
    if isinstance(c, str):
        return tuple(ImageColor.getcolor(c, "RGBA"))
    if isinstance(c, int):
        return ((c >> 16) & 255, (c >> 8) & 255, c & 255, 255)
    t = tuple(int(v) for v in c)
    return t + (255,) if len(t) == 3 else t[:4]


class Color:
    def __init__(self, *a):
        v = _rgba(a[0] if len(a) == 1 else a)
        self.r, self.g, self.b, self.a = v

    def __iter__(self):
        return iter((self.r, self.g, self.b, self.a))

    def __getitem__(self, i):
        return (self.r, self.g, self.b, self.a)[i]

    def __len__(self):
        return 4

    def __eq__(self, o):
        try:
            return _rgba(o) == (self.r, self.g, self.b, self.a)
        except Exception:
            return False

    def __repr__(self):
        return "Color(%d, %d, %d, %d)" % (self.r, self.g, self.b, self.a)


# ---------------------------------------------------------------------- rect
class Rect:
    def __init__(self, *a):
        if len(a) == 1:
            a = tuple(a[0])
        if len(a) == 2:
            (x, y), (w, h) = a
        else:
            x, y, w, h = a
        self.x, self.y, self.w, self.h = x, y, w, h

    width = property(lambda s: s.w, lambda s, v: setattr(s, "w", v))
    height = property(lambda s: s.h, lambda s, v: setattr(s, "h", v))
    left = property(lambda s: s.x, lambda s, v: setattr(s, "x", v))
    top = property(lambda s: s.y, lambda s, v: setattr(s, "y", v))
    right = property(lambda s: s.x + s.w, lambda s, v: setattr(s, "x", v - s.w))
    bottom = property(lambda s: s.y + s.h, lambda s, v: setattr(s, "y", v - s.h))
    centerx = property(lambda s: s.x + s.w // 2, lambda s, v: setattr(s, "x", v - s.w // 2))
    centery = property(lambda s: s.y + s.h // 2, lambda s, v: setattr(s, "y", v - s.h // 2))
    center = property(lambda s: (s.centerx, s.centery), lambda s, v: (setattr(s, "centerx", v[0]), setattr(s, "centery", v[1])))
    topleft = property(lambda s: (s.x, s.y), lambda s, v: (setattr(s, "x", v[0]), setattr(s, "y", v[1])))
    topright = property(lambda s: (s.right, s.y), lambda s, v: (setattr(s, "right", v[0]), setattr(s, "y", v[1])))
    bottomleft = property(lambda s: (s.x, s.bottom), lambda s, v: (setattr(s, "x", v[0]), setattr(s, "bottom", v[1])))
    bottomright = property(lambda s: (s.right, s.bottom), lambda s, v: (setattr(s, "right", v[0]), setattr(s, "bottom", v[1])))
    midtop = property(lambda s: (s.centerx, s.y), lambda s, v: (setattr(s, "centerx", v[0]), setattr(s, "y", v[1])))
    midbottom = property(lambda s: (s.centerx, s.bottom), lambda s, v: (setattr(s, "centerx", v[0]), setattr(s, "bottom", v[1])))
    midleft = property(lambda s: (s.x, s.centery), lambda s, v: (setattr(s, "x", v[0]), setattr(s, "centery", v[1])))
    midright = property(lambda s: (s.right, s.centery), lambda s, v: (setattr(s, "right", v[0]), setattr(s, "centery", v[1])))
    size = property(lambda s: (s.w, s.h), lambda s, v: (setattr(s, "w", v[0]), setattr(s, "h", v[1])))

    def collidepoint(self, *p):
        x, y = p[0] if len(p) == 1 else p
        return self.x <= x < self.x + self.w and self.y <= y < self.y + self.h

    def colliderect(self, o):
        o = Rect(o)
        return self.x < o.x + o.w and o.x < self.x + self.w and self.y < o.y + o.h and o.y < self.y + self.h

    def collidelist(self, lst):
        for i, r in enumerate(lst):
            if self.colliderect(r):
                return i
        return -1

    def contains(self, o):
        o = Rect(o)
        return o.x >= self.x and o.y >= self.y and o.right <= self.right and o.bottom <= self.bottom

    def move(self, dx, dy=None):
        if dy is None:
            dx, dy = dx
        return Rect(self.x + dx, self.y + dy, self.w, self.h)

    def move_ip(self, dx, dy=None):
        if dy is None:
            dx, dy = dx
        self.x += dx
        self.y += dy

    def inflate(self, dw, dh=None):
        if dh is None:
            dw, dh = dw
        return Rect(self.x - dw // 2, self.y - dh // 2, self.w + dw, self.h + dh)

    def inflate_ip(self, dw, dh=None):
        r = self.inflate(dw, dh)
        self.x, self.y, self.w, self.h = r.x, r.y, r.w, r.h

    def clamp_ip(self, o):
        o = Rect(o)
        self.x = max(o.x, min(self.x, o.right - self.w))
        self.y = max(o.y, min(self.y, o.bottom - self.h))

    def copy(self):
        return Rect(self.x, self.y, self.w, self.h)

    def __iter__(self):
        return iter((self.x, self.y, self.w, self.h))

    def __getitem__(self, i):
        return (self.x, self.y, self.w, self.h)[i]

    def __len__(self):
        return 4

    def __eq__(self, o):
        try:
            return tuple(self) == tuple(Rect(o))
        except Exception:
            return False

    def __repr__(self):
        return "<rect(%d, %d, %d, %d)>" % (self.x, self.y, self.w, self.h)


# ------------------------------------------------------------------- surface
class Surface:
    def __init__(self, size, flags=0, depth=0, masks=None):
        w, h = int(size[0]), int(size[1])
        self.im = Image.new("RGBA", (w, h), (0, 0, 0, 0) if flags & SRCALPHA else (0, 0, 0, 255))
        self._ck = None
        self._alpha = None

    @staticmethod
    def _wrap(im):
        s = Surface.__new__(Surface)
        s.im, s._ck, s._alpha = im, None, None
        return s

    def get_width(self):
        return self.im.width

    def get_height(self):
        return self.im.height

    def get_size(self):
        return self.im.size

    def get_rect(self, **kw):
        r = Rect(0, 0, self.im.width, self.im.height)
        for k, v in kw.items():
            setattr(r, k, v)
        return r

    def fill(self, color, rect=None, special_flags=0):
        c = _rgba(color)
        if rect is None:
            self.im.paste(c, (0, 0, self.im.width, self.im.height))
        else:
            r = Rect(rect)
            self.im.paste(c, (r.x, r.y, r.right, r.bottom))
        return Rect(0, 0, self.im.width, self.im.height)

    def blit(self, source, dest, area=None, special_flags=0):
        pos = (dest.x, dest.y) if isinstance(dest, Rect) else (int(dest[0]), int(dest[1]))
        src = source.im
        if area is not None:
            a = Rect(area)
            src = src.crop((a.x, a.y, a.right, a.bottom))
        if source._ck is not None:
            src = src.copy()
            px = src.load()
            for yy in range(src.height):
                for xx in range(src.width):
                    if px[xx, yy][:3] == tuple(source._ck[:3]):
                        px[xx, yy] = (0, 0, 0, 0)
        if source._alpha is not None:
            src = src.copy()
            src.putalpha(src.getchannel("A").point(lambda v: v * source._alpha // 255))
        self.im.paste(src, pos, src)
        return Rect(pos[0], pos[1], src.width, src.height)

    def copy(self):
        s = Surface._wrap(self.im.copy())
        s._ck, s._alpha = self._ck, self._alpha
        return s

    def convert(self, *a):
        return self.copy()

    convert_alpha = convert

    def set_at(self, pos, color):
        self.im.putpixel((int(pos[0]), int(pos[1])), _rgba(color))

    def get_at(self, pos):
        return Color(self.im.getpixel((int(pos[0]), int(pos[1]))))

    def set_alpha(self, a, flags=0):
        self._alpha = a

    def set_colorkey(self, c, flags=0):
        self._ck = None if c is None else _rgba(c)

    def subsurface(self, rect):
        r = Rect(rect)
        return Surface._wrap(self.im.crop((r.x, r.y, r.right, r.bottom)))

    def get_bitsize(self):
        return 32

    def lock(self):
        pass

    def unlock(self):
        pass


# ---------------------------------------------------------------------- draw
def _draw_rect(s, color, rect, width=0, border_radius=0, **k):
    r = Rect(rect)
    d = ImageDraw.Draw(s.im)
    box = [r.x, r.y, r.right - 1, r.bottom - 1]
    if border_radius:
        d.rounded_rectangle(box, radius=border_radius, fill=_rgba(color) if width == 0 else None,
                            outline=_rgba(color) if width else None, width=max(1, width))
    elif width == 0:
        d.rectangle(box, fill=_rgba(color))
    else:
        d.rectangle(box, outline=_rgba(color), width=width)
    return r


def _draw_circle(s, color, center, radius, width=0, **k):
    cx, cy = center
    d = ImageDraw.Draw(s.im)
    box = [cx - radius, cy - radius, cx + radius, cy + radius]
    if width == 0:
        d.ellipse(box, fill=_rgba(color))
    else:
        d.ellipse(box, outline=_rgba(color), width=width)
    return Rect(cx - radius, cy - radius, radius * 2, radius * 2)


def _draw_ellipse(s, color, rect, width=0):
    r = Rect(rect)
    d = ImageDraw.Draw(s.im)
    box = [r.x, r.y, r.right - 1, r.bottom - 1]
    if width == 0:
        d.ellipse(box, fill=_rgba(color))
    else:
        d.ellipse(box, outline=_rgba(color), width=width)
    return r


def _draw_line(s, color, start, end, width=1):
    ImageDraw.Draw(s.im).line([tuple(start), tuple(end)], fill=_rgba(color), width=max(1, width))
    return Rect(min(start[0], end[0]), min(start[1], end[1]), abs(end[0] - start[0]) + 1, abs(end[1] - start[1]) + 1)


def _draw_lines(s, color, closed, points, width=1):
    pts = [tuple(p) for p in points]
    if closed:
        pts.append(pts[0])
    ImageDraw.Draw(s.im).line(pts, fill=_rgba(color), width=max(1, width), joint="curve")
    return Rect(0, 0, 1, 1)


def _draw_polygon(s, color, points, width=0):
    pts = [tuple(p) for p in points]
    d = ImageDraw.Draw(s.im)
    if width == 0:
        d.polygon(pts, fill=_rgba(color))
    else:
        d.line(pts + [pts[0]], fill=_rgba(color), width=width, joint="curve")
    return Rect(0, 0, 1, 1)


def _draw_arc(s, color, rect, start, stop, width=1):
    r = Rect(rect)
    ImageDraw.Draw(s.im).arc([r.x, r.y, r.right - 1, r.bottom - 1], -_math.degrees(stop), -_math.degrees(start),
                             fill=_rgba(color), width=max(1, width))
    return r


# --------------------------------------------------------------------- event
class Event:
    def __init__(self, type, dict=None, **kw):
        self.type = type
        self.__dict__.update(dict or {})
        self.__dict__.update(kw)

    def __repr__(self):
        return "<Event(%d %s)>" % (self.type, {k: v for k, v in self.__dict__.items() if k != "type"})


_queue = []
_mouse = {"pos": (0, 0), "down": False}
_keys = set()
_timers = {}
_quit_sent = [False]
_screen = [None]
_caption = ["pygame window"]
_t0 = _time.perf_counter()


def _pump():
    if xdisplay.is_closed() and not _quit_sent[0] and _screen[0] is not None:
        _quit_sent[0] = True
        _queue.append(Event(QUIT))
    for t, x, y in xdisplay.poll():
        if t == "d":
            _mouse["pos"], _mouse["down"] = (int(x), int(y)), True
            _queue.append(Event(MOUSEBUTTONDOWN, pos=(int(x), int(y)), button=1))
        elif t == "m":
            old = _mouse["pos"]
            _mouse["pos"] = (int(x), int(y))
            _queue.append(Event(MOUSEMOTION, pos=(int(x), int(y)), rel=(int(x) - old[0], int(y) - old[1]),
                                buttons=(1, 0, 0) if _mouse["down"] else (0, 0, 0)))
        elif t == "u":
            _mouse["pos"], _mouse["down"] = (int(x), int(y)), False
            _queue.append(Event(MOUSEBUTTONUP, pos=(int(x), int(y)), button=1))
        elif t == "k":
            key = _ANDROID_KEYS.get(int(x))
            if key is not None:
                if int(y):
                    _keys.add(key)
                    _queue.append(Event(KEYDOWN, key=key, unicode=chr(key) if 32 <= key < 127 else "", mod=0))
                else:
                    _keys.discard(key)
                    _queue.append(Event(KEYUP, key=key, mod=0))
        elif t == "q" and not _quit_sent[0]:
            _quit_sent[0] = True
            _queue.append(Event(QUIT))
    if _timers:
        now = _time.perf_counter()
        for ev, st in list(_timers.items()):
            if now >= st[1]:
                _queue.append(Event(ev))
                st[1] = now + st[0] / 1000.0
                if st[0] <= 0:
                    del _timers[ev]


def _ev_get(*a, **k):
    _pump()
    out = list(_queue)
    del _queue[:]
    return out


def _ev_poll():
    _pump()
    return _queue.pop(0) if _queue else Event(0)


def _ev_wait(timeout=0):
    while True:
        _pump()
        if _queue:
            return _queue.pop(0)
        _time.sleep(0.01)


def _ev_clear(*a):
    del _queue[:]


# ------------------------------------------------------------------- display
def _push():
    if _screen[0] is not None:
        xdisplay.frame(_screen[0].im)
    _pump()


def _set_mode(size=(0, 0), flags=0, depth=0, display=0, vsync=0):
    w, h = size
    if not w or not h:
        w, h = 480, 800
    _screen[0] = Surface((w, h))
    _quit_sent[0] = False
    del _queue[:]
    xdisplay.show(w, h, _caption[0])
    return _screen[0]


# ---------------------------------------------------------------------- time
class Clock:
    def __init__(self):
        self._last = _time.perf_counter()
        self._fps = 0.0
        self._dt = 0

    def tick(self, fps=0):
        _pump()
        now = _time.perf_counter()
        if fps:
            wait = 1.0 / fps - (now - self._last)
            if wait > 0:
                _time.sleep(wait)
                now = _time.perf_counter()
        dt = now - self._last
        self._last = now
        self._dt = int(dt * 1000)
        if dt > 0:
            self._fps = 0.9 * self._fps + 0.1 * (1.0 / dt) if self._fps else 1.0 / dt
        return self._dt

    tick_busy_loop = tick

    def get_fps(self):
        return self._fps

    def get_time(self):
        return self._dt

    get_rawtime = get_time


def _wait(ms):
    _time.sleep(ms / 1000.0)
    return int(ms)


def _set_timer(ev, ms, loops=0):
    if ms <= 0:
        _timers.pop(ev, None)
    else:
        _timers[ev] = [ms, _time.perf_counter() + ms / 1000.0]


# ---------------------------------------------------------------------- font
def _load_font(name, size):
    if name and os.path.exists(str(name)):
        try:
            return ImageFont.truetype(name, size)
        except Exception:
            pass
    for p in ("/system/fonts/Roboto-Regular.ttf", "/system/fonts/DroidSans.ttf", "/system/fonts/NotoSans-Regular.ttf"):
        try:
            return ImageFont.truetype(p, size)
        except Exception:
            pass
    try:
        return ImageFont.load_default(size=size)
    except TypeError:
        return ImageFont.load_default()


class Font:
    def __init__(self, name=None, size=20):
        self._f = _load_font(name, int(size))
        self._size = int(size)

    def size(self, text):
        b = self._f.getbbox(str(text))
        return (b[2], max(b[3], self._size))

    def get_height(self):
        return self._size

    get_linesize = get_ascent = get_height

    def render(self, text, antialias=True, color=(255, 255, 255), background=None):
        w, h = self.size(text)
        im = Image.new("RGBA", (max(1, w), max(1, h + 2)), _rgba(background) if background is not None else (0, 0, 0, 0))
        ImageDraw.Draw(im).text((0, 0), str(text), fill=_rgba(color), font=self._f)
        return Surface._wrap(im)

    def set_bold(self, v):
        pass

    set_italic = set_underline = set_bold


def _sysfont(name=None, size=20, bold=False, italic=False):
    return Font(None, size)


# --------------------------------------------------------------------- image
def _img_load(path, namehint=""):
    return Surface._wrap(Image.open(path).convert("RGBA"))


def _img_save(surface, path):
    im = surface.im
    if str(path).lower().endswith((".jpg", ".jpeg", ".bmp")):
        im = im.convert("RGB")
    im.save(path)


# ----------------------------------------------------------------- transform
def _scale(surf, size, dest=None):
    return Surface._wrap(surf.im.resize((int(size[0]), int(size[1])), Image.BILINEAR))


def _rotate(surf, angle):
    return Surface._wrap(surf.im.rotate(angle, expand=True, resample=Image.BICUBIC))


def _flip(surf, fx, fy):
    im = surf.im
    if fx:
        im = im.transpose(Image.FLIP_LEFT_RIGHT)
    if fy:
        im = im.transpose(Image.FLIP_TOP_BOTTOM)
    return Surface._wrap(im)


def _rotozoom(surf, angle, scale):
    s = _scale(surf, (surf.get_width() * scale, surf.get_height() * scale)) if scale != 1 else surf
    return _rotate(s, angle)


# ---------------------------------------------------------------------- math
class Vector2:
    def __init__(self, x=0, y=None):
        if y is None:
            x, y = (x if hasattr(x, "__iter__") else (x, x))
        self.x, self.y = float(x), float(y)

    def __iter__(self):
        return iter((self.x, self.y))

    def __getitem__(self, i):
        return (self.x, self.y)[i]

    def __len__(self):
        return 2

    def __add__(self, o):
        return Vector2(self.x + o[0], self.y + o[1])

    __radd__ = __add__

    def __sub__(self, o):
        return Vector2(self.x - o[0], self.y - o[1])

    def __rsub__(self, o):
        return Vector2(o[0] - self.x, o[1] - self.y)

    def __mul__(self, k):
        return Vector2(self.x * k, self.y * k) if not hasattr(k, "__iter__") else self.x * k[0] + self.y * k[1]

    __rmul__ = __mul__

    def __truediv__(self, k):
        return Vector2(self.x / k, self.y / k)

    def __neg__(self):
        return Vector2(-self.x, -self.y)

    def __eq__(self, o):
        return tuple(self) == tuple(o)

    def length(self):
        return _math.hypot(self.x, self.y)

    def length_squared(self):
        return self.x ** 2 + self.y ** 2

    def normalize(self):
        l = self.length()
        return Vector2(self.x / l, self.y / l) if l else Vector2(0, 0)

    def normalize_ip(self):
        n = self.normalize()
        self.x, self.y = n.x, n.y

    def distance_to(self, o):
        return _math.hypot(self.x - o[0], self.y - o[1])

    def dot(self, o):
        return self.x * o[0] + self.y * o[1]

    def angle_to(self, o):
        return _math.degrees(_math.atan2(o[1], o[0]) - _math.atan2(self.y, self.x))

    def rotate(self, deg):
        r = _math.radians(deg)
        c, s = _math.cos(r), _math.sin(r)
        return Vector2(self.x * c - self.y * s, self.x * s + self.y * c)

    def copy(self):
        return Vector2(self.x, self.y)

    def __repr__(self):
        return "<Vector2(%g, %g)>" % (self.x, self.y)


# -------------------------------------------------------------------- sprite
class Sprite:
    def __init__(self, *groups):
        self._groups = []
        self.image = None
        self.rect = None
        for g in groups:
            g.add(self)

    def update(self, *a, **k):
        pass

    def kill(self):
        for g in list(self._groups):
            g.remove(self)

    def alive(self):
        return bool(self._groups)

    def groups(self):
        return list(self._groups)


class Group:
    def __init__(self, *sprites):
        self._s = []
        for s in sprites:
            self.add(s)

    def add(self, *sprites):
        for s in sprites:
            if isinstance(s, (list, tuple, Group)):
                self.add(*list(s))
            elif s not in self._s:
                self._s.append(s)
                s._groups.append(self)

    def remove(self, *sprites):
        for s in sprites:
            if s in self._s:
                self._s.remove(s)
                if self in s._groups:
                    s._groups.remove(self)

    def sprites(self):
        return list(self._s)

    def update(self, *a, **k):
        for s in list(self._s):
            s.update(*a, **k)

    def draw(self, surface):
        for s in self._s:
            surface.blit(s.image, s.rect)

    def empty(self):
        for s in list(self._s):
            self.remove(s)

    def has(self, s):
        return s in self._s

    def __iter__(self):
        return iter(list(self._s))

    def __len__(self):
        return len(self._s)

    def __contains__(self, s):
        return s in self._s


def _collide_rect(a, b):
    return a.rect.colliderect(b.rect)


def _spritecollide(sprite, group, dokill, collided=None):
    f = collided or _collide_rect
    hit = [s for s in group if f(sprite, s)]
    if dokill:
        for s in hit:
            s.kill()
    return hit


def _groupcollide(g1, g2, k1, k2, collided=None):
    out = {}
    for s in list(g1):
        h = _spritecollide(s, g2, k2, collided)
        if h:
            out[s] = h
            if k1:
                s.kill()
    return out


# --------------------------------------------------------------------- audio
class _Sound:
    def __init__(self, *a, **k):
        pass

    def play(self, *a, **k):
        return None

    def stop(self):
        pass

    def set_volume(self, v):
        pass

    def get_length(self):
        return 0.0


class _Music:
    def load(self, *a): pass
    def play(self, *a, **k): pass
    def stop(self): pass
    def pause(self): pass
    def unpause(self): pass
    def set_volume(self, v): pass
    def get_busy(self): return False
    def fadeout(self, ms): pass


# ------------------------------------------------------------------- modules
class _KeyState:
    def __getitem__(self, k):
        return k in _keys


def _mk(_modname, **ns):
    m = _types.ModuleType("pygame." + _modname)
    m.__dict__.update(ns)
    sys.modules["pygame." + _modname] = m
    globals()[_modname] = m
    return m


_init_flag = [False]


def init():
    _init_flag[0] = True
    return (6, 0)


def quit():
    _init_flag[0] = False
    try:
        xdisplay.close()
    except Exception:
        pass


def get_init():
    return _init_flag[0]


display = _mk(
    "display", init=lambda: None, quit=lambda: None, get_init=lambda: True, set_mode=_set_mode, flip=_push,
    update=lambda rects=None: _push(), get_surface=lambda: _screen[0],
    set_caption=lambda t, i=None: _caption.__setitem__(0, str(t)), get_caption=lambda: (_caption[0], _caption[0]),
    set_icon=lambda s: None, toggle_fullscreen=lambda: 1, get_active=lambda: True,
    list_modes=lambda *a: [(480, 800)], get_window_size=lambda: _screen[0].get_size() if _screen[0] else (0, 0),
    Info=lambda: _types.SimpleNamespace(current_w=480, current_h=800))
draw = _mk("draw", rect=_draw_rect, circle=_draw_circle, ellipse=_draw_ellipse, line=_draw_line, aaline=_draw_line,
           lines=_draw_lines, aalines=_draw_lines, polygon=_draw_polygon, arc=_draw_arc)
event = _mk("event", get=_ev_get, poll=_ev_poll, wait=_ev_wait, pump=lambda: _pump(), clear=_ev_clear,
            post=lambda e: _queue.append(e), Event=Event, set_allowed=lambda *a: None, set_blocked=lambda *a: None,
            peek=lambda *a: bool(_queue), event_name=lambda t: str(t))
mouse = _mk("mouse", get_pos=lambda: _mouse["pos"], get_pressed=lambda *a, **k: (_mouse["down"], False, False),
            get_rel=lambda: (0, 0), set_visible=lambda v: None, set_pos=lambda p: None, get_focused=lambda: True)
key = _mk("key", get_pressed=lambda: _KeyState(), get_mods=lambda: 0, set_repeat=lambda *a: None,
          name=lambda k: chr(k) if 32 <= k < 127 else str(k), get_focused=lambda: True)
time = _mk("time", Clock=Clock, get_ticks=lambda: int((_time.perf_counter() - _t0) * 1000), wait=_wait, delay=_wait,
           set_timer=_set_timer)
font = _mk("font", init=lambda: None, quit=lambda: None, get_init=lambda: True, Font=Font, SysFont=_sysfont,
           get_fonts=lambda: ["default"], get_default_font=lambda: "default")
image = _mk("image", load=_img_load, save=_img_save)
transform = _mk("transform", scale=_scale, smoothscale=_scale, rotate=_rotate, flip=_flip, rotozoom=_rotozoom,
                scale2x=lambda s: _scale(s, (s.get_width() * 2, s.get_height() * 2)))
mixer = _mk("mixer", init=lambda *a, **k: None, quit=lambda: None, get_init=lambda: None, pre_init=lambda *a, **k: None,
            Sound=_Sound, music=_Music(), set_num_channels=lambda n: None)
math = _mk("math", Vector2=Vector2)
sprite = _mk("sprite", Sprite=Sprite, Group=Group, GroupSingle=Group, RenderUpdates=Group, LayeredUpdates=Group,
             spritecollide=_spritecollide, groupcollide=_groupcollide, collide_rect=_collide_rect)
surface = _mk("surface", Surface=Surface)
rect = _mk("rect", Rect=Rect)
color = _mk("color", Color=Color)
locals = _mk("locals", **{k: v for k, v in list(globals().items()) if k.isupper() or k.startswith("K_")
                          or k in ("Rect", "Color", "Surface")})
constants = locals
