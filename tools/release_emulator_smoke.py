"""Release smoke test and 45 s demo video on the Android TV emulator (not a physical TV). Usage: python release_emulator_smoke.py <screenshot-dir> [serial]"""
import json, subprocess
from tv_lib import *
STORE = Path(__file__).resolve().parents[1] / 'store'

sh('logcat -b crash -c'); zone = afternoon()
try:
    fresh(); time.sleep(1); wait_overlays(0, 'off after install')
    video = subprocess.Popen([ADB, '-s', SERIAL, 'shell', 'screenrecord --time-limit 45 --bit-rate 6000000 /sdcard/demo.mp4'])
    time.sleep(2); key('CENTER'); time.sleep(3); wait_overlays(0, 'Auto Night Light waits for the night')
    key('DOWN'); key('RIGHT', 2); key('CENTER'); wait_overlays(1, 'Auto 3 is previewed'); time.sleep(8.5); wait_overlays(0, 'preview ends')
    key('LEFT', 2); key('DOWN'); key('CENTER'); wait_overlays(1, 'turn on now')
    sh('input keyevent HOME'); time.sleep(3); wait_overlays(1, 'filter stays over the launcher')
    home_app(); key('UP', 2); key('RIGHT'); key('CENTER'); wait_overlays(2, 'black screen on')
    sh('input keyevent VOLUME_DOWN'); time.sleep(1); wait_overlays(2, 'volume keeps the black screen')
    sh('input keyevent BACK'); wait_overlays(1, 'Back brings the picture back')
    sh('am start -a com.lumanight.tv.action.QUICK_TOGGLE -n com.lumanight.tv/.QuickActionActivity'); wait_overlays(0, 'shortcut turns it off')
    video.wait(60)
    adb('pull', '/sdcard/demo.mp4', str(STORE / 'lumanight-emulator-demo.mp4')); no_crash()
    (STORE / 'release-smoke.json').write_text(json.dumps({
        'device': 'Android_TV_1080p_API_36 emulator, Android 16, x86_64',
        'build': sh(f'dumpsys package {PKG} | grep -E "versionName|versionCode"').split(),
        'result': 'passed', 'limitations': ['no physical TV', 'no streaming app', 'no sound quality check'],
    }, indent=2))
finally:
    sh('cmd alarm set-timezone ' + zone)
