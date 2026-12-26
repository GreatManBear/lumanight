"""An older signed build to a newer one on a phone. Usage: python upgrade_signed.py <screenshot-dir> <serial> <old.apk> <new.apk> <new version>"""
from phone_lib import *
adb('uninstall', PKG); print(adb('install', sys.argv[3])[-10:]); allow(); home_app(); sh('logcat -b crash -c')
tap('Strong'); wait_overlays(1, 'old: on'); tap('Hours'); time.sleep(1); shot('80-old')
print(adb('install', '-r', sys.argv[4])[-10:]); time.sleep(4); sh(f'am start -S -n {PKG}/com.lumanight.tv.MainActivity'); time.sleep(3); shot('81-new')
assert sys.argv[5] in sh(f'dumpsys package {PKG} | grep versionName'); wait_text('40%', 'dim kept'); wait_text('0%', 'no tint any more'); wait_text('10:30 PM', 'schedule kept')
assert 'EVALUATE_SCHEDULE' in sh('dumpsys alarm') and 'repeatInterval=900000' in sh(f'dumpsys alarm | grep -A4 {PKG}'), 'no repeating check'; print('PASS repeating check is set')
no_crash()
