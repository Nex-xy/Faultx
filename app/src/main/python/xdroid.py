"""X-Droid helper: স্ক্রিপ্ট থেকে Android ফিচার ব্যবহার করতে `import xdroid`।"""
from java import jclass

_B = jclass("com.xdroid.app.UiBridge")


def toast(msg):
    _B.toast(str(msg))


def vibrate(ms=200):
    _B.vibrate(int(ms))


def clipboard_set(text):
    _B.clipboardSet(str(text))


def clipboard_get():
    return str(_B.clipboardGet())


def device_info():
    return str(_B.deviceInfo())


def battery():
    return int(_B.battery())


def workspace():
    return str(_B.workspace())
