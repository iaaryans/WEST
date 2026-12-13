set -eu
pkg=it.vfsfitvnm.vimusic.winter2026
mkdir -p west-check
adb install WEST-ANDROID-TEST.apk
adb shell am start -W -n "$pkg/it.vfsfitvnm.vimusic.MainActivity"
python3 - <<'PY'
import re
import subprocess
import time
import xml.etree.ElementTree as ET

def adb(*args):
    return subprocess.check_output(["adb", *map(str, args)])

def dump():
    adb("shell", "uiautomator", "dump", "/sdcard/ui.xml")
    return list(ET.fromstring(adb("exec-out", "cat", "/sdcard/ui.xml")).iter("node"))

for attempt in range(8):
    nodes = dump()
    if any(node.get("content-desc") == "WEST logo" for node in nodes):
        break
    skip = next((node for node in nodes if node.get("text") == "Skip"), None)
    if skip is not None:
        x1, y1, x2, y2 = map(int, re.findall(r"\d+", skip.get("bounds")))
        adb("shell", "input", "tap", (x1 + x2) // 2, (y1 + y2) // 2)
    time.sleep(3)
else:
    raise AssertionError("WEST Home did not appear")

seasonal = ("Winter Wonderland", "First Snow", "Christmas Eve", "Winter Studio", "❄")
assert not any((node.get("text") or "").startswith(seasonal) for node in nodes)
with open("west-check/home.png", "wb") as screenshot:
    screenshot.write(adb("exec-out", "screencap", "-p"))
PY
adb shell pidof "$pkg"
adb logcat -b crash -d >west-check/crashes.txt
if grep -F "Process: $pkg," west-check/crashes.txt; then exit 1; fi
