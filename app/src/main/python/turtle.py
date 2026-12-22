"""X-Droid 'turtle lite': the classic turtle API drawn in the app's Display window (no Tk needed)."""
import math
import sys
import time

from PIL import Image, ImageColor, ImageDraw, ImageFont

import xdisplay

__all__ = ["Turtle", "Pen", "RawTurtle", "Screen", "TurtleScreen", "Terminator", "done", "mainloop", "exitonclick",
           "bye", "bgcolor", "title", "setup", "tracer", "update", "delay", "ontimer", "onscreenclick", "onclick",
           "onkey", "onkeypress", "listen", "colormode", "textinput", "numinput", "window_width", "window_height",
           "screensize", "clearscreen", "resetscreen", "mode", "forward", "fd", "backward", "back", "bk", "left", "lt",
           "right", "rt", "goto", "setpos", "setposition", "setx", "sety", "setheading", "seth", "home", "circle", "dot",
           "write", "stamp", "begin_fill", "end_fill", "filling", "color", "pencolor", "fillcolor", "pensize", "width",
           "speed", "penup", "pu", "up", "pendown", "pd", "down", "isdown", "hideturtle", "ht", "showturtle", "st",
           "isvisible", "position", "pos", "xcor", "ycor", "heading", "distance", "towards", "clear", "reset", "shape",
           "shapesize", "turtlesize", "undo", "clone"]

_W, _H = 540, 760
_STEP = {0: 0, 1: 2, 2: 4, 3: 7, 4: 10, 5: 14, 6: 20, 7: 28, 8: 40, 9: 60, 10: 90}
_SPEEDS = {"fastest": 0, "fast": 10, "normal": 6, "slow": 3, "slowest": 1}


class Terminator(Exception):
    pass


def _font(size):
    for p in ("/system/fonts/Roboto-Regular.ttf", "/system/fonts/DroidSans.ttf", "/system/fonts/NotoSans-Regular.ttf"):
        try:
            return ImageFont.truetype(p, size)
        except Exception:
            pass
    try:
        return ImageFont.load_default(size=size)
    except TypeError:
        return ImageFont.load_default()


class _Scr:
    def __init__(self):
        self.w, self.h = _W, _H
        self.bg = (255, 255, 255)
        self.lines = self.fills = None
        self.turtles = []
        self.started = False
        self.manual = False
        self.click = None
        self.timers = []
        self.last = 0.0
        self.title = "X-Droid Turtle"
        self.cm = 1.0

    def ensure(self):
        if not self.started:
            self.lines = Image.new("RGBA", (self.w, self.h), (0, 0, 0, 0))
            self.fills = Image.new("RGBA", (self.w, self.h), (0, 0, 0, 0))
            xdisplay.show(self.w, self.h, self.title)
            self.started = True
            self.push(True)

    def to_px(self, x, y):
        return (self.w / 2 + x, self.h / 2 - y)

    def to_turtle(self, px, py):
        return (px - self.w / 2, self.h / 2 - py)

    def compose(self):
        im = Image.new("RGBA", (self.w, self.h), self.bg + (255,))
        im.alpha_composite(self.fills)
        im.alpha_composite(self.lines)
        d = ImageDraw.Draw(im)
        for t in self.turtles:
            if t._visible:
                t._shape(d)
        return im

    def push(self, force=False):
        now = time.perf_counter()
        if force or (not self.manual and now - self.last > 0.025):
            xdisplay.frame(self.compose())
            self.last = now
        self.pump()

    def pump(self):
        if xdisplay.is_closed():
            raise SystemExit(0)
        for t, x, y in xdisplay.poll():
            if t == "d" and self.click:
                self.click(*self.to_turtle(x, y))
        if self.timers:
            now = time.perf_counter()
            due = [t for t in self.timers if t[0] <= now]
            self.timers = [t for t in self.timers if t[0] > now]
            for _, fn in due:
                fn()


_scr = _Scr()


def _rgb(args):
    if len(args) == 1:
        a = args[0]
        if isinstance(a, str):
            return ImageColor.getrgb(a)[:3]
        args = tuple(a)
    r, g, b = args[:3]
    k = 255 if _scr.cm == 255 else 1.0
    return tuple(int(max(0, min(255, v * (255 / k)))) for v in (r, g, b))


class Turtle:
    def __init__(self, shape="classic", undobuffersize=1000, visible=True):
        _scr.ensure()
        self.x = self.y = 0.0
        self.h = 0.0
        self._down = True
        self._pc = (0, 0, 0)
        self._fc = (0, 0, 0)
        self._size = 1
        self._speed = 3
        self._visible = visible
        self._poly = None
        _scr.turtles.append(self)
        _scr.push()

    # ---- drawing helpers
    def _seg(self, x0, y0, x1, y1):
        if self._down:
            d = ImageDraw.Draw(_scr.lines)
            w = max(1, int(self._size))
            p0, p1 = _scr.to_px(x0, y0), _scr.to_px(x1, y1)
            d.line([p0, p1], fill=self._pc + (255,), width=w)
            if w > 2:
                r = w / 2.0
                for px, py in (p0, p1):
                    d.ellipse([px - r, py - r, px + r, py + r], fill=self._pc + (255,))

    def _go(self, nx, ny):
        step = _STEP.get(self._speed, 7)
        dist = math.hypot(nx - self.x, ny - self.y)
        if step == 0 or _scr.manual or dist < 1:
            self._seg(self.x, self.y, nx, ny)
            self.x, self.y = nx, ny
            _scr.push()
        else:
            n = max(1, int(dist / step))
            x0, y0 = self.x, self.y
            for i in range(1, n + 1):
                cx, cy = x0 + (nx - x0) * i / n, y0 + (ny - y0) * i / n
                self._seg(self.x, self.y, cx, cy)
                self.x, self.y = cx, cy
                _scr.push()
                time.sleep(0.012)
        if self._poly is not None:
            self._poly.append((nx, ny))

    def _shape(self, d):
        r = math.radians(self.h)
        tip = (self.x + 12 * math.cos(r), self.y + 12 * math.sin(r))
        l = (self.x + 7 * math.cos(r + 2.5), self.y + 7 * math.sin(r + 2.5))
        rr = (self.x + 7 * math.cos(r - 2.5), self.y + 7 * math.sin(r - 2.5))
        pts = [_scr.to_px(*p) for p in (tip, l, (self.x, self.y), rr)]
        d.polygon(pts, fill=self._fc + (255,), outline=self._pc + (255,))

    # ---- movement
    def forward(self, d):
        r = math.radians(self.h)
        self._go(self.x + d * math.cos(r), self.y + d * math.sin(r))

    def backward(self, d):
        self.forward(-d)

    def left(self, a):
        self.h = (self.h + a) % 360
        _scr.push()

    def right(self, a):
        self.left(-a)

    def goto(self, x, y=None):
        if y is None:
            x, y = x
        self._go(float(x), float(y))

    def setx(self, x):
        self._go(float(x), self.y)

    def sety(self, y):
        self._go(self.x, float(y))

    def setheading(self, a):
        self.h = a % 360
        _scr.push()

    def home(self):
        self._go(0.0, 0.0)
        self.setheading(0)

    def circle(self, radius, extent=None, steps=None):
        if extent is None:
            extent = 360
        frac = abs(extent) / 360.0
        if steps is None:
            steps = 1 + int(min(11 + abs(radius) / 6.0, 59.0) * frac)
        w = 1.0 * extent / steps
        w2 = 0.5 * w
        l = 2.0 * radius * math.sin(math.radians(w2))
        if radius < 0:
            l, w, w2 = -l, -w, -w2
        self.left(w2)
        for _ in range(steps):
            self.forward(l)
            self.left(w)
        self.right(w2)

    def dot(self, size=None, *color):
        size = size or max(self._size + 4, self._size * 2)
        c = _rgb(color) if color else self._pc
        d = ImageDraw.Draw(_scr.lines)
        px, py = _scr.to_px(self.x, self.y)
        d.ellipse([px - size / 2, py - size / 2, px + size / 2, py + size / 2], fill=c + (255,))
        _scr.push()

    def write(self, arg, move=False, align="left", font=("Arial", 8, "normal")):
        text = str(arg)
        size = int(font[1]) * 2 if len(font) > 1 else 16
        f = _font(size)
        d = ImageDraw.Draw(_scr.lines)
        box = d.textbbox((0, 0), text, font=f)
        tw, th = box[2] - box[0], box[3] - box[1]
        px, py = _scr.to_px(self.x, self.y)
        if align == "center":
            px -= tw / 2
        elif align == "right":
            px -= tw
        d.text((px, py - th - 2), text, fill=self._pc + (255,), font=f)
        if move:
            self.x += tw
        _scr.push()

    def stamp(self):
        self._shape(ImageDraw.Draw(_scr.lines))
        _scr.push()

    # ---- fill
    def begin_fill(self):
        self._poly = [(self.x, self.y)]

    def end_fill(self):
        if self._poly and len(self._poly) > 2:
            ImageDraw.Draw(_scr.fills).polygon([_scr.to_px(*p) for p in self._poly], fill=self._fc + (255,))
        self._poly = None
        _scr.push()

    def filling(self):
        return self._poly is not None

    # ---- state
    def color(self, *args):
        if not args:
            return self._pc, self._fc
        if len(args) == 2:
            self._pc, self._fc = _rgb((args[0],)), _rgb((args[1],))
        else:
            self._pc = self._fc = _rgb(args)

    def pencolor(self, *args):
        if not args:
            return self._pc
        self._pc = _rgb(args)

    def fillcolor(self, *args):
        if not args:
            return self._fc
        self._fc = _rgb(args)

    def pensize(self, w=None):
        if w is None:
            return self._size
        self._size = w

    def speed(self, s=None):
        if s is None:
            return self._speed
        self._speed = _SPEEDS.get(s, s) if isinstance(s, str) else (0 if s > 10 or s < 0.5 else int(round(s)))

    def penup(self):
        self._down = False

    def pendown(self):
        self._down = True

    def isdown(self):
        return self._down

    def hideturtle(self):
        self._visible = False
        _scr.push()

    def showturtle(self):
        self._visible = True
        _scr.push()

    def isvisible(self):
        return self._visible

    def position(self):
        return (self.x, self.y)

    def xcor(self):
        return self.x

    def ycor(self):
        return self.y

    def heading(self):
        return self.h

    def distance(self, x, y=None):
        if y is None:
            x, y = (x.x, x.y) if isinstance(x, Turtle) else x
        return math.hypot(x - self.x, y - self.y)

    def towards(self, x, y=None):
        if y is None:
            x, y = (x.x, x.y) if isinstance(x, Turtle) else x
        return math.degrees(math.atan2(y - self.y, x - self.x)) % 360

    def clear(self):
        _scr.lines.paste((0, 0, 0, 0), (0, 0, _scr.w, _scr.h))
        _scr.fills.paste((0, 0, 0, 0), (0, 0, _scr.w, _scr.h))
        _scr.push()

    def reset(self):
        self.clear()
        self.x = self.y = 0.0
        self.h = 0.0
        self._pc = self._fc = (0, 0, 0)
        self._size = 1
        _scr.push()

    def shape(self, *a):
        return "classic"

    def shapesize(self, *a):
        return None

    def undo(self):
        return None

    def clone(self):
        t = Turtle()
        t.x, t.y, t.h, t._pc, t._fc, t._size, t._speed = self.x, self.y, self.h, self._pc, self._fc, self._size, self._speed
        return t

    turtlesize = shapesize
    fd = forward
    bk = back = backward
    lt = left
    rt = right
    setpos = setposition = goto
    seth = setheading
    pu = up = penup
    pd = down = pendown
    ht = hideturtle
    st = showturtle
    pos = position
    width = pensize


Pen = RawTurtle = Turtle


class _ScreenAPI:
    def bgcolor(self, *c):
        if not c:
            return _scr.bg
        _scr.bg = _rgb(c)
        _scr.push(True)

    def title(self, t):
        _scr.title = str(t)

    def setup(self, width=None, height=None, *a, **k):
        if not _scr.started and width and height:
            _scr.w = int(width) if width > 1 else _W
            _scr.h = int(height) if height > 1 else _H

    def tracer(self, n=None, delay=None):
        if n is None:
            return 0 if _scr.manual else 1
        _scr.manual = (n == 0)

    def update(self):
        _scr.ensure()
        _scr.push(True)

    def delay(self, d=None):
        return 0

    def onclick(self, fn, btn=1, add=None):
        _scr.click = fn

    onscreenclick = onclick

    def onkey(self, fn, key=None):
        pass

    onkeypress = onkeyrelease = onkey

    def listen(self, *a):
        pass

    def ontimer(self, fn, t=0):
        _scr.timers.append((time.perf_counter() + t / 1000.0, fn))

    def colormode(self, v=None):
        if v is None:
            return _scr.cm
        _scr.cm = float(v)

    def mode(self, m=None):
        return "standard"

    def window_width(self):
        return _scr.w

    def window_height(self):
        return _scr.h

    def screensize(self, *a):
        return (_scr.w, _scr.h)

    def clearscreen(self):
        for t in list(_scr.turtles):
            t.clear()

    resetscreen = clearscreen

    def textinput(self, title, prompt):
        return input(str(prompt) + " ")

    def numinput(self, title, prompt, default=None, minval=None, maxval=None):
        try:
            return float(input(str(prompt) + " "))
        except ValueError:
            return default

    def mainloop(self):
        _scr.ensure()
        _scr.push(True)
        while True:
            _scr.pump()
            time.sleep(0.03)

    done = mainloop

    def exitonclick(self):
        _scr.ensure()
        _scr.push(True)
        hit = []
        old = _scr.click
        _scr.click = lambda x, y: hit.append(1)
        while not hit:
            _scr.pump()
            time.sleep(0.03)
        _scr.click = old
        self.bye()

    def bye(self):
        xdisplay.close()


TurtleScreen = _ScreenAPI
_api = _ScreenAPI()
_default = None


def Screen():
    return _api


def _t():
    global _default
    if _default is None:
        _default = Turtle()
    return _default


for _n in ("forward fd backward back bk left lt right rt goto setpos setposition setx sety setheading seth home circle "
           "dot write stamp begin_fill end_fill filling color pencolor fillcolor pensize width speed penup pu up pendown "
           "pd down isdown hideturtle ht showturtle st isvisible position pos xcor ycor heading distance towards clear "
           "reset shape shapesize turtlesize undo clone").split():
    globals()[_n] = (lambda n: lambda *a, **k: getattr(_t(), n)(*a, **k))(_n)

for _n in ("bgcolor title setup tracer update delay ontimer onscreenclick onclick onkey onkeypress listen colormode "
           "textinput numinput window_width window_height screensize clearscreen resetscreen mode mainloop done "
           "exitonclick bye").split():
    globals()[_n] = getattr(_api, _n)
