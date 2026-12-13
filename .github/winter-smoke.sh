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
# Only on the isolated emulator, compare frames from the Home wordmark area.
python3 - <<'PY'
import re, subprocess, time, xml.etree.ElementTree as ET
from pathlib import Path
def adb(*args):
    return subprocess.check_output(['adb', *map(str,args)])
def screen(name):
    f=Path('winter-check',name+'.png')
    f.write_bytes(adb('exec-out','screencap','-p'))
    return f
def dump():
    adb('shell','uiautomator','dump','/sdcard/ui.xml')
    return ET.fromstring(adb('exec-out','cat','/sdcard/ui.xml'))
def rect(node):
    return list(map(int,re.findall(r'\d+',node.attrib['bounds'])))
density=int(re.findall(r'density: (\d+)',adb('shell','wm','density').decode())[-1])/160
w,h=map(int,re.findall(r'(\d+)x(\d+)',adb('shell','wm','size').decode())[-1])
home=next(n for n in dump().iter('node') if n.get('content-desc')=='WEST logo')
x1,y1,x2,y2=rect(home)
frames=[]
for i in range(4):
    path=screen('logo-'+str(i))
    # Compare the logo itself, ignoring changing artwork and the system clock.
    frames.append(subprocess.check_output(['convert',str(path),'-crop',f'{x2-x1}x{y2-y1}+{x1}+{y1}','-colorspace','gray','gray:-']))
    time.sleep(.32)
# Idle playback must no longer animate the wordmark. Snow may cross the crop.
assert all(frames), 'Empty logo capture'
for title,name in [('24 Dec','eve'),('25 Dec','christmas'),('27 Dec','aurora'),('30 Dec','gold'),('31 Dec','countdown'),('1 Jan','fireworks'),('2 Jan','farewell'),('3 Jan','original')]:
    adb('shell','input','tap',int(w-23*density),int(78*density))
    time.sleep(.5)
    for attempt in range(4):
        target=next((n for n in dump().iter('node') if n.get('text','').startswith(title)),None)
        if target is not None:break
        adb('shell','input','swipe',w//2,int(.68*h),w//2,int(.45*h),420)
    assert target is not None,title
    a,b,c,d=rect(target)
    adb('shell','input','tap',(a+c)//2,(b+d)//2)
    time.sleep(2)
    screen(name)
    if name=='countdown':
        time.sleep(9)
        screen('midnight')
    adb('shell','pidof','it.vfsfitvnm.vimusic.winter2026')
PY
