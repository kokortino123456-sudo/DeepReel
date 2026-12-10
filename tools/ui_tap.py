#!/usr/bin/env python3
"""Taps an on-screen element found by its text or content description.

Reads /tmp/ui.xml (written by `uiautomator dump`) and runs `adb shell input tap`.
Usage: ui_tap.py TEXT [--prefix] [--bottom]
  --prefix  match "Saved" against "Saved · 3" too (default: exact match)
  --bottom  if several elements match, tap the lowest one on screen
"""
import re
import subprocess
import sys
import xml.etree.ElementTree as ET

args = [a for a in sys.argv[1:] if not a.startswith("--")]
flags = {a for a in sys.argv[1:] if a.startswith("--")}
if not args:
    sys.exit("usage: ui_tap.py TEXT [--prefix] [--bottom]")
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
