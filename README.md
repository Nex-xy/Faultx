# X-Droid

Offline Python IDE for Android (Kotlin + Chaquopy, Python 3.11).
English / Bengali / Hindi, red-black default theme, fully customizable.

## Small APK + library store
- The APK bundles only light libraries (requirements.txt).
- 900+ more libraries (incl. AI/ML: torch, tensorflow, transformers, ... skipped automatically if no Android build exists) are listed in packs.txt. The "Build Library Packs" workflow builds them for
  ARM64 + ARMv7 (in parallel) and publishes them to this repo's Release (tag: libs),
  together with build-report.txt (which libraries were skipped and why).
- In the app: Libraries -> Library store -> Download. After that they work offline.
- Names like cv2, PIL, sklearn, yaml, bs4 are mapped to the right pack automatically.

## Steps
1. Push everything to the ROOT of a PUBLIC GitHub repo.
2. Actions -> "Build Library Packs" -> Run workflow (20-90 min).
3. Actions -> "Build X-Droid APK" -> download Artifacts -> X-Droid-APK.
4. In the app: Libraries -> Download what you need.

## Terminal
- Real Android shell. Type `tools install` once to add ls, grep, sed, awk, tar, wget, vi... (busybox).
- Built in: python file.py, python -c "code", python -m pip ..., pip install/uninstall/list.

## os.system / subprocess
os.system("pip install numpy"), subprocess.run(["pip", "install", "x"]), os.popen(...) work inside scripts.
Output appears in the Output tab. Other shell commands run through the Android shell.

## Editor settings
File tabs top/bottom, auto-scroll on/off, visible lines while typing, keep previous output (off by default).

## New in this version
- Editor: find bar with up/down arrows + Replace / Replace all, pinch-to-zoom, auto-complete chips (+snippets),
  live syntax-error banner (tap to jump), outline / go to line, indent / comment keys.
- Fonts: built-in, downloadable (JetBrains Mono, Fira Code, ...) or your own .ttf/.otf.
- Storage: workspace folder can be any path (e.g. /storage/emulated/0/XDroid); all-files permission; Files tab "Locations" menu.
- Libraries: remembers scroll position, "Build report" viewer (why a library was skipped).
- cv2 lite: if no real OpenCV build exists, `pip install opencv-python` installs a numpy/Pillow-based subset (imread, resize, cvtColor, Canny, drawing...).
- Terminal: `storage` (permission), `tools install` (busybox), works with /sdcard paths.

## Added in this version
- About: tap the X logo (top-left) or Settings -> About. Made by Syntax X.
- Libraries tab: the install box is at the very top, the live log appears right under it, store list below.
  Typing in the box also filters the store list.
- Files tab: long-press = multi-select. Copy / Cut / Paste, Compress (zip), Extract here, Delete selected,
  Import several files at once, Search inside files (jump to the line).
- pygame lite and turtle lite: `import pygame` / `import turtle` open an in-app full-screen Display window
  (touch = mouse). tkinter and kivy cannot run on Android here.
- Output tab shows thumbnails of images your script just created (matplotlib, PIL, cv2, turtle...).
