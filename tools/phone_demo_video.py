"""Record a ~35 s phone demo (filter on, stays over other apps, off from the tile). Usage: python phone_demo_video.py <out.mp4>"""
import os, re, subprocess, sys, time
from pathlib import Path
ADB = [str(Path(os.environ['LOCALAPPDATA']) / 'Android/Sdk/platform-tools/adb.exe'), '-s', 'emulator-5556']
PKG = 'com.lumanight.tv'
def sh(c): return subprocess.run([*ADB, 'shell', c], capture_output=True, timeout=30).stdout.decode('utf-8', 'replace')
def tap(t):
    sh('rm -f /sdcard/ui.xml; uiautomator dump /sdcard/ui.xml')
    m = re.search(r'text="%s"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"' % re.escape(t), sh('cat /sdcard/ui.xml')); assert m, t
    sh(f'input tap {(int(m[1])+int(m[3]))//2} {(int(m[2])+int(m[4]))//2}')
def ours(): return sum('ty=APPLICATION_OVERLAY' in b and f'package={PKG} ' in b for b in sh('dumpsys window windows').split('Window #'))
tile = f'{PKG}/.service.FilterTileService'
sh(f'cmd statusbar add-tile {tile}'); sh(f'am start -n {PKG}/.MainActivity'); time.sleep(2)
for _ in range(3): sh('input swipe 540 700 540 2000 120')
if ours(): tap('Night filter'); time.sleep(6)
rec = subprocess.Popen([*ADB, 'shell', 'screenrecord --time-limit 35 --bit-rate 6000000 /sdcard/demo.mp4'])
time.sleep(3); tap('Night filter'); time.sleep(4); assert ours() == 1
sh('input keyevent HOME'); time.sleep(3); assert ours() == 1
sh('monkey -p com.google.android.youtube -c android.intent.category.LAUNCHER 1'); time.sleep(6); print('over other app:', ours())
sh('cmd statusbar expand-settings'); time.sleep(3)
sh(f'cmd statusbar click-tile {tile}'); time.sleep(3); assert ours() == 0
sh('cmd statusbar collapse'); rec.wait(40)
subprocess.run([*ADB, 'pull', '/sdcard/demo.mp4', sys.argv[1]], check=True, capture_output=True); print('saved', os.path.getsize(sys.argv[1]))
