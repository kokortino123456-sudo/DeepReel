#!/usr/bin/env bash
# Installs DeepReel on a running emulator and takes screenshots of every screen,
# so UI changes can be checked by eye. Run by .github/workflows/screenshots.yml.
# Usage: tools/screenshots.sh path/to/app-debug.apk output-dir
# Never fails the job: whatever was captured gets uploaded.
set -u
APK="$1"
OUT="$2"
mkdir -p "$OUT"
cd "$(dirname "$0")/.."

shot() { adb exec-out screencap -p > "$OUT/$1.png"; echo "shot $1"; }
dump() { adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1; adb pull /sdcard/ui.xml /tmp/ui.xml > /dev/null 2>&1; }
has() { dump; grep -q "$1" /tmp/ui.xml; }
wait_for() { for _ in $(seq 1 "$2"); do has "$1" && return 0; sleep 2; done; return 1; }
tap() { dump; python3 tools/ui_tap.py "$@" || true; sleep 2; }
swipe_up() { adb shell input swipe 540 1750 540 450 220; sleep 4; }
launch() { adb shell am start -n app.deepreel/.MainActivity > /dev/null; }

adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard
adb install -r "$APK" || { echo "install failed"; exit 0; }
adb shell getprop ro.product.model
adb shell wm size
launch
sleep 1
shot 00-loading

# Wait for the first reel (its rail has a Share button), then let the photo fade in.
wait_for "Share" 45 || echo "feed did not load in time"
sleep 4
shot 01-feed
for i in 2 3 4 5 6 7; do
  swipe_up
  shot "0$i-feed"
done

# Expand the text of the current reel, if it has a "Read more".
tap "Read more"
shot 08-expanded
# Save the current reel, then look at the Saved tab and open the reel from it.
tap "Save"
shot 09-saved-reel
dump
cp /tmp/ui.xml "$OUT/ui-feed.xml" 2>/dev/null
python3 tools/ui_tap.py --tab 1 || true
sleep 2
shot 10-saved-tab
dump
python3 - <<'EOF'
# Tap the first tile of the saved grid (a clickable node in the grid area).
import re, subprocess, xml.etree.ElementTree as ET
best = None
for n in ET.parse("/tmp/ui.xml").iter("node"):
    m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", n.get("bounds", ""))
    if m and n.get("clickable") == "true":
        x1, y1, x2, y2 = map(int, m.groups())
        if y1 > 150 and y2 < 2150 and (x2 - x1) > 300 and (y2 - y1) > 300:
            best = ((x1 + x2) // 2, (y1 + y2) // 2)
            break
if best:
    subprocess.run(["adb", "shell", "input", "tap", str(best[0]), str(best[1])])
EOF
sleep 3
shot 11-saved-viewer
adb shell input keyevent KEYCODE_BACK
sleep 2

dump
python3 tools/ui_tap.py --tab 2 || true
sleep 2
shot 12-settings
adb shell input swipe 540 1700 540 400 300
sleep 1
shot 13-settings-middle
adb shell input swipe 540 1700 540 200 300
sleep 1
shot 14-settings-bottom
# Pick Claude as the AI provider and look at its key editor.
dump
python3 tools/ui_tap.py "Claude" || true
sleep 1
shot 14b-settings-claude

# Big system text: does the reel still fit?
adb shell settings put system font_scale 1.5
adb shell am force-stop app.deepreel
launch
wait_for "Share" 45 || echo "feed did not load in time (big text)"
sleep 4
shot 15-feed-big-text
adb shell settings put system font_scale 1.0

ls -la "$OUT"
exit 0
