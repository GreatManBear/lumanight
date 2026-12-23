"""Updating from an older build keeps what matters. Usage: python upgrade_check.py <screenshot-dir> <serial> <old.apk> <new.apk> [tv]"""
from tv_lib import *
OLD, NEW, TV = sys.argv[3], sys.argv[4], 'tv' in sys.argv[5:]
def version(): return sh(f'dumpsys package {PKG} | grep versionName').strip()
zone = afternoon(); sh('logcat -b crash -c')
try:
    adb('uninstall', PKG); adb('install', OLD); allow(); home_app(); time.sleep(1); print(version())
    if TV:
        key('CENTER'); wait_overlays(1, 'old: the easy button switches on right away'); shot('80-old')
    else:
        tap('Bedtime'); wait_overlays(1, 'old: Bedtime look on'); tap('Set hours'); time.sleep(1.5); shot('80-old')
    adb('install', '-r', NEW); time.sleep(5); print(version()); assert '1.4.0' in version()
    sh(f'am start -S -n {PKG}/.MainActivity'); time.sleep(3); shot('81-new')
    if TV:
        xml = screen(); assert 'Auto Night Light' in xml and 'Auto 1' in xml, 'new screen missing'; print('PASS new screen')
        print('status:', re.findall(r'text="((?:Ready|On|Off)[^"]*)"', xml)); print('overlays', overlays())
    else:
        top(); wait_text('55%', 'dim kept'); wait_text('65%', 'warmth kept')
        for _ in range(8):
            if find('Every night') and find('10:30 PM'): break
            sh('input swipe 540 1500 540 1000 600'); time.sleep(1)
        else: shot('FAIL'); raise AssertionError('schedule lost')
        print('PASS schedule kept')
    no_crash()
finally:
    sh('cmd alarm set-timezone ' + zone)
