set -eu
pkg=it.vfsfitvnm.vimusic.winter2026
mkdir -p winter-check
adb install WEST-Winter-Wonderland-2026-TEST.apk
adb shell am start -W -n "$pkg/it.vfsfitvnm.vimusic.MainActivity"
sleep 6
adb shell uiautomator dump /sdcard/ui.xml
adb pull /sdcard/ui.xml ui.xml
python3 - <<'PY'
import subprocess, re, xml.etree.ElementTree as ET
for n in ET.parse("ui.xml").iter("node"):
    if n.get("text","").lower()=="skip":
        a,b,c,d=map(int,re.findall(r'\d+',n.get('bounds')))
        subprocess.run(["adb","shell","input","tap",str((a+c)//2),str((b+d)//2)],check=True)
        break
PY
sleep 5
adb exec-out screencap -p > winter-check/early.png
sleep 23
adb exec-out screencap -p > winter-check/settled.png
adb shell pidof "$pkg"
adb logcat -b crash -d >winter-check/crashes.txt
if grep -F "Process: $pkg," winter-check/crashes.txt; then exit 1; fi
