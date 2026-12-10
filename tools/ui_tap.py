#!/usr/bin/env python3
"""Taps an on-screen element found by its text or content description.

Reads /tmp/ui.xml (written by `uiautomator dump`) and runs `adb shell input tap`.
Usage: ui_tap.py TEXT [--prefix] [--bottom]
       ui_tap.py --tab INDEX
  --prefix  match "Saved" against "Saved · 3" too (default: exact match)
  --bottom  if several elements match, tap the lowest one on screen
  --tab N   tap the N-th (from 0, left to right) button of the bottom navigation bar,
            whatever text or badge it carries
"""
import re
import subprocess
import sys
import xml.etree.ElementTree as ET

def bounds_of(node):
    m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", node.get("bounds", ""))
    return tuple(map(int, m.groups())) if m else None


def tap(x, y):
    subprocess.run(["adb", "shell", "input", "tap", str(x), str(y)], check=False)


if "--tab" in sys.argv:
    # The three tabs share the bottom bar equally, so aim at the middle of the N-th third.
    # (A selected tab is not always reported as clickable, so don't rely on that.)
    index = int(sys.argv[sys.argv.index("--tab") + 1])
    nodes = [b for b in (bounds_of(n) for n in ET.parse("/tmp/ui.xml").iter("node")) if b]
    screen_w = max((b[2] for b in nodes), default=1080)
    screen_h = max((b[3] for b in nodes), default=2400)
    ys = sorted(
        (b[1] + b[3]) // 2
        for b in nodes
        if b[1] > screen_h * 0.75 and 100 <= b[3] - b[1] <= 300 and screen_w * 0.25 <= b[2] - b[0] <= screen_w * 0.45
    )
    y = ys[len(ys) // 2] if ys else screen_h - 220
    x = int(screen_w * (2 * index + 1) / 6)
    tap(x, y)
    print(f"tapped tab {index} at {x},{y}")
    sys.exit(0)

args = [a for a in sys.argv[1:] if not a.startswith("--")]
flags = {a for a in sys.argv[1:] if a.startswith("--")}
if not args:
    sys.exit("usage: ui_tap.py TEXT [--prefix] [--bottom] | --tab INDEX")
want = args[0]

hits = []
for node in ET.parse("/tmp/ui.xml").iter("node"):
    for attr in ("text", "content-desc"):
        value = node.get(attr, "")
        ok = value.startswith(want) if "--prefix" in flags else value == want
        if not ok:
            continue
        m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", node.get("bounds", ""))
        if m:
            x1, y1, x2, y2 = map(int, m.groups())
            if x2 > x1 and y2 > y1:
                hits.append(((x1 + x2) // 2, (y1 + y2) // 2, node.get("clickable") == "true"))
        break

if not hits:
    print("not found:", want)
    sys.exit(1)

clickable = [h for h in hits if h[2]] or hits
x, y, _ = max(clickable, key=lambda h: h[1]) if "--bottom" in flags else clickable[0]
subprocess.run(["adb", "shell", "input", "tap", str(x), str(y)], check=False)
print(f"tapped {want!r} at {x},{y}")
