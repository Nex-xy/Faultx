"""Merges per-ABI index/report fragments into index.json + build-report.txt."""
import glob
import json
import os

OUT = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), "out")
packs = []
for p in sorted(glob.glob(os.path.join(OUT, "index-*.json"))):
    with open(p, encoding="utf-8") as f:
        packs += json.load(f)
    os.remove(p)
with open(os.path.join(OUT, "index.json"), "w", encoding="utf-8") as f:
    json.dump({"version": 1, "packs": packs}, f)
lines = []
for p in sorted(glob.glob(os.path.join(OUT, "report-*.txt"))):
    with open(p, encoding="utf-8") as f:
        lines += f.read().splitlines()
    os.remove(p)
with open(os.path.join(OUT, "build-report.txt"), "w", encoding="utf-8") as f:
    f.write("\n".join(lines) + "\n")
print("index: %d packs" % len(packs))
