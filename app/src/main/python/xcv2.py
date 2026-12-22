"""X-Droid 'cv2 lite': an OpenCV-compatible SUBSET built on numpy + Pillow.
Covers the common functions (imread/imwrite, resize, cvtColor, blur, threshold, Canny,
drawing, flips/rotations, morphology, bitwise ops). Camera/video and ML modules are not available."""
import numpy as np
from PIL import Image, ImageDraw, ImageFilter, ImageFont

__version__ = "4.0.0-xdroid-lite"

IMREAD_UNCHANGED, IMREAD_GRAYSCALE, IMREAD_COLOR = -1, 0, 1
COLOR_BGR2RGB = COLOR_RGB2BGR = 4
COLOR_BGR2GRAY, COLOR_RGB2GRAY = 6, 7
COLOR_GRAY2BGR = COLOR_GRAY2RGB = 8
COLOR_BGR2HSV, COLOR_RGB2HSV = 40, 41
COLOR_HSV2BGR, COLOR_HSV2RGB = 54, 55
INTER_NEAREST, INTER_LINEAR, INTER_CUBIC, INTER_AREA, INTER_LANCZOS4 = 0, 1, 2, 3, 4
THRESH_BINARY, THRESH_BINARY_INV, THRESH_TRUNC, THRESH_TOZERO, THRESH_TOZERO_INV = 0, 1, 2, 3, 4
THRESH_OTSU = 8
ROTATE_90_CLOCKWISE, ROTATE_180, ROTATE_90_COUNTERCLOCKWISE = 0, 1, 2
MORPH_RECT, MORPH_CROSS, MORPH_ELLIPSE = 0, 1, 2
BORDER_CONSTANT = 0
FONT_HERSHEY_SIMPLEX = FONT_HERSHEY_PLAIN = FONT_HERSHEY_DUPLEX = 0
LINE_4, LINE_8, LINE_AA = 4, 8, 16
FILLED = -1


def _to_pil(a):
    a = np.asarray(a)
    if a.ndim == 2:
        return Image.fromarray(a.astype(np.uint8), "L")
    if a.shape[2] == 4:
        return Image.fromarray(a[..., [2, 1, 0, 3]].astype(np.uint8), "RGBA")
    return Image.fromarray(a[..., ::-1].astype(np.uint8), "RGB")


def _from_pil(im):
    a = np.asarray(im)
    if a.ndim == 2:
        return a.copy()
    if a.shape[2] == 4:
        return a[..., [2, 1, 0, 3]].copy()
    return a[..., ::-1].copy()


def imread(path, flags=IMREAD_COLOR):
    try:
        im = Image.open(path)
        if flags == IMREAD_GRAYSCALE:
            im = im.convert("L")
        elif flags != IMREAD_UNCHANGED:
            im = im.convert("RGB")
        return _from_pil(im)
    except Exception:
        return None


def imwrite(path, img, params=None):
    try:
        _to_pil(img).save(path)
        return True
    except Exception:
        return False


def imshow(name, img):
    path = "%s.png" % name
    imwrite(path, img)
    print("[cv2 lite] imshow('%s') -> saved %s (open it from the Files tab)" % (name, path))


def waitKey(delay=0):
    return -1


def destroyAllWindows():
    pass


def namedWindow(*a, **k):
    pass


def cvtColor(src, code):
    src = np.asarray(src)
    if code in (COLOR_BGR2RGB,):
        return src[..., ::-1].copy()
    if code == COLOR_BGR2GRAY:
        return (src[..., 0] * 0.114 + src[..., 1] * 0.587 + src[..., 2] * 0.299).astype(np.uint8)
    if code == COLOR_RGB2GRAY:
        return (src[..., 0] * 0.299 + src[..., 1] * 0.587 + src[..., 2] * 0.114).astype(np.uint8)
    if code == COLOR_GRAY2BGR:
        return np.stack([src] * 3, axis=-1)
    if code in (COLOR_BGR2HSV, COLOR_RGB2HSV):
        rgb = src if code == COLOR_RGB2HSV else src[..., ::-1]
        h = np.asarray(Image.fromarray(rgb.astype(np.uint8), "RGB").convert("HSV")).astype(np.float32)
        h[..., 0] = h[..., 0] * 180.0 / 256.0
        return h.astype(np.uint8)
    if code in (COLOR_HSV2BGR, COLOR_HSV2RGB):
        h = src.astype(np.float32).copy()
        h[..., 0] = h[..., 0] * 256.0 / 180.0
        rgb = np.asarray(Image.fromarray(h.clip(0, 255).astype(np.uint8), "HSV").convert("RGB"))
        return rgb[..., ::-1].copy() if code == COLOR_HSV2BGR else rgb.copy()
    raise NotImplementedError("cv2 lite: cvtColor code %s" % code)


_RES = {0: Image.NEAREST, 1: Image.BILINEAR, 2: Image.BICUBIC, 3: Image.BOX, 4: Image.LANCZOS}


def resize(src, dsize, fx=0, fy=0, interpolation=INTER_LINEAR):
    h, w = np.asarray(src).shape[:2]
    if not dsize or dsize == (0, 0):
        nw, nh = max(1, int(w * fx)), max(1, int(h * fy))
    else:
        nw, nh = int(dsize[0]), int(dsize[1])
    return _from_pil(_to_pil(src).resize((nw, nh), _RES.get(interpolation, Image.BILINEAR)))


def flip(src, flipCode):
    a = np.asarray(src)
    if flipCode == 0:
        return np.flipud(a).copy()
    if flipCode > 0:
        return np.fliplr(a).copy()
    return np.flipud(np.fliplr(a)).copy()


def rotate(src, rotateCode):
    k = {ROTATE_90_CLOCKWISE: -1, ROTATE_180: 2, ROTATE_90_COUNTERCLOCKWISE: 1}[rotateCode]
    return np.rot90(np.asarray(src), k).copy()


def GaussianBlur(src, ksize, sigmaX=0, dst=None, sigmaY=0, borderType=0):
    k = ksize[0] if ksize and ksize[0] else 3
    s = sigmaX if sigmaX else 0.3 * ((k - 1) * 0.5 - 1) + 0.8
    return _from_pil(_to_pil(src).filter(ImageFilter.GaussianBlur(s)))


def blur(src, ksize, *a, **k):
    return _from_pil(_to_pil(src).filter(ImageFilter.BoxBlur(max(1, ksize[0] // 2))))


def medianBlur(src, ksize):
    return _from_pil(_to_pil(src).filter(ImageFilter.MedianFilter(ksize | 1)))


def _otsu(g):
    hist = np.bincount(g.ravel(), minlength=256).astype(np.float64)
    total = g.size
    sum_all = np.dot(np.arange(256), hist)
    wb = sb = 0.0
    best, thr = -1.0, 0
    for t in range(256):
        wb += hist[t]
        if wb == 0:
            continue
        wf = total - wb
        if wf == 0:
            break
        sb += t * hist[t]
        mb, mf = sb / wb, (sum_all - sb) / wf
        v = wb * wf * (mb - mf) ** 2
        if v > best:
            best, thr = v, t
    return thr


def threshold(src, thresh, maxval, type):
    a = np.asarray(src).astype(np.uint8)
    if type & THRESH_OTSU:
        thresh = _otsu(a if a.ndim == 2 else cvtColor(a, COLOR_BGR2GRAY))
    t = type & 7
    if t == THRESH_BINARY:
        out = np.where(a > thresh, maxval, 0)
    elif t == THRESH_BINARY_INV:
        out = np.where(a > thresh, 0, maxval)
    elif t == THRESH_TRUNC:
        out = np.minimum(a, thresh)
    elif t == THRESH_TOZERO:
        out = np.where(a > thresh, a, 0)
    else:
        out = np.where(a > thresh, 0, a)
    return float(thresh), out.astype(np.uint8)


def Canny(image, threshold1, threshold2, *a, **k):
    g = np.asarray(image)
    if g.ndim == 3:
        g = cvtColor(g, COLOR_BGR2GRAY)
    g = g.astype(np.float32)
    p = np.pad(g, 1, mode="edge")
    gx = (p[:-2, 2:] + 2 * p[1:-1, 2:] + p[2:, 2:]) - (p[:-2, :-2] + 2 * p[1:-1, :-2] + p[2:, :-2])
    gy = (p[2:, :-2] + 2 * p[2:, 1:-1] + p[2:, 2:]) - (p[:-2, :-2] + 2 * p[:-2, 1:-1] + p[:-2, 2:])
    mag = np.hypot(gx, gy) / 4.0
    strong = mag >= threshold2
    weak = mag >= threshold1
    grown = strong.copy()
    for _ in range(2):
        pad = np.pad(grown, 1)
        near = pad[:-2, 1:-1] | pad[2:, 1:-1] | pad[1:-1, :-2] | pad[1:-1, 2:]
        grown = grown | (weak & near)
    return (grown * 255).astype(np.uint8)


def _col(img, c):
    a = np.asarray(img)
    if a.ndim == 2:
        return int(c[0] if isinstance(c, (tuple, list)) else c)
    if isinstance(c, (int, float)):
        return (int(c),) * 3
    c = tuple(int(v) for v in c)
    return (c[2], c[1], c[0]) if len(c) >= 3 else (c[0],) * 3


def _draw(img, fn):
    im = _to_pil(img)
    d = ImageDraw.Draw(im)
    fn(d)
    img[...] = _from_pil(im)
    return img


def line(img, pt1, pt2, color, thickness=1, *a, **k):
    c = _col(img, color)
    return _draw(img, lambda d: d.line([tuple(pt1), tuple(pt2)], fill=c, width=max(1, thickness)))


def rectangle(img, pt1, pt2, color, thickness=1, *a, **k):
    c = _col(img, color)
    box = [tuple(pt1), tuple(pt2)]
    if thickness < 0:
        return _draw(img, lambda d: d.rectangle(box, fill=c))
    return _draw(img, lambda d: d.rectangle(box, outline=c, width=max(1, thickness)))


def circle(img, center, radius, color, thickness=1, *a, **k):
    c = _col(img, color)
    x, y = center
    box = [x - radius, y - radius, x + radius, y + radius]
    if thickness < 0:
        return _draw(img, lambda d: d.ellipse(box, fill=c))
    return _draw(img, lambda d: d.ellipse(box, outline=c, width=max(1, thickness)))


def polylines(img, pts, isClosed, color, thickness=1, *a, **k):
    c = _col(img, color)
    for poly in pts:
        p = [tuple(int(v) for v in xy) for xy in poly]
        if isClosed:
            p.append(p[0])
        _draw(img, lambda d, p=p: d.line(p, fill=c, width=max(1, thickness)))
    return img


def putText(img, text, org, fontFace, fontScale, color, thickness=1, *a, **k):
    c = _col(img, color)
    size = max(8, int(20 * fontScale))
    try:
        font = ImageFont.load_default(size=size)
    except TypeError:
        font = ImageFont.load_default()
    xy = (org[0], org[1] - size)
    return _draw(img, lambda d: d.text(xy, str(text), fill=c, font=font))


def addWeighted(src1, alpha, src2, beta, gamma, *a, **k):
    out = np.asarray(src1).astype(np.float32) * alpha + np.asarray(src2).astype(np.float32) * beta + gamma
    return out.clip(0, 255).astype(np.uint8)


def absdiff(a, b):
    return np.abs(np.asarray(a).astype(np.int16) - np.asarray(b).astype(np.int16)).astype(np.uint8)


def _bit(fn, a, b, mask):
    r = fn(np.asarray(a), np.asarray(b))
    if mask is not None:
        m = np.asarray(mask) > 0
        r = np.where(m if r.ndim == 2 else m[..., None], r, 0)
    return r


def bitwise_and(a, b, dst=None, mask=None):
    return _bit(np.bitwise_and, a, b, mask)


def bitwise_or(a, b, dst=None, mask=None):
    return _bit(np.bitwise_or, a, b, mask)


def bitwise_xor(a, b, dst=None, mask=None):
    return _bit(np.bitwise_xor, a, b, mask)


def bitwise_not(a, dst=None, mask=None):
    return np.bitwise_not(np.asarray(a))


def split(img):
    a = np.asarray(img)
    return [a[..., i].copy() for i in range(a.shape[2])]


def merge(chs):
    return np.stack(list(chs), axis=-1)


def copyMakeBorder(src, top, bottom, left, right, borderType=0, value=0):
    a = np.asarray(src)
    pad = ((top, bottom), (left, right)) + (((0, 0),) if a.ndim == 3 else ())
    return np.pad(a, pad, mode="constant", constant_values=value if np.isscalar(value) else 0)


def getStructuringElement(shape, ksize, anchor=None):
    return np.ones((ksize[1], ksize[0]), np.uint8)


def _morph(src, kernel, iterations, filt):
    k = max(np.asarray(kernel).shape[:2]) | 1
    im = _to_pil(src)
    for _ in range(iterations):
        im = im.filter(filt(k))
    return _from_pil(im)


def erode(src, kernel, iterations=1, *a, **k):
    return _morph(src, kernel, iterations, ImageFilter.MinFilter)


def dilate(src, kernel, iterations=1, *a, **k):
    return _morph(src, kernel, iterations, ImageFilter.MaxFilter)


def countNonZero(a):
    return int(np.count_nonzero(a))


def mean(src, mask=None):
    a = np.asarray(src).astype(np.float64)
    ch = [a.mean()] if a.ndim == 2 else [a[..., i].mean() for i in range(a.shape[2])]
    return tuple(ch + [0.0] * (4 - len(ch)))


class VideoCapture:
    """Camera / video decoding is not available in cv2 lite."""

    def __init__(self, *a, **k):
        pass

    def isOpened(self):
        return False

    def read(self):
        return False, None

    def release(self):
        pass

    def set(self, *a):
        return False

    def get(self, *a):
        return 0.0


def __getattr__(name):
    raise AttributeError("cv2 lite has no '%s'. It implements common image functions only." % name)
