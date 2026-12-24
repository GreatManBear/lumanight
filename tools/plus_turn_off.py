"""GitHub edition: "Turn Off TV" at the end of the sleep timer, and that the TV's own setting always goes back.
Set LUMA_PKG=com.lumanight.tv.plus. The TV waits five minutes without a button, so give every part its own emulator.
Usage: python plus_turn_off.py <screenshot-dir> <serial> off|button|more|killed|locked"""
import json, urllib.request
from tv_lib import *
PART = sys.argv[3]; PORT = 8700 + int(sys.argv[2][-2:])
setting = lambda: sh('settings get secure attentive_timeout').strip()
awake = lambda: 'mWakefulness=Awake' in sh('dumpsys power')

def check(ok, label):
    if not ok: shot('FAIL')
    assert ok, label
    print('PASS', label, flush=True)

def until(ok, label, seconds):
    end = time.time() + seconds
    while time.time() < end:
        if ok(): return check(True, label)
        time.sleep(1)
    check(False, f'{label} (setting {setting()}, awake {awake()})')

zone = afternoon(); sh('logcat -b crash -c; settings put global stay_on_while_plugged_in 0; settings put secure attentive_timeout -1')
stay = sh('settings get system screen_off_timeout').strip(); sh('settings put system screen_off_timeout 1800000; settings put secure sleep_timeout -1')
adb('emu', 'redir', 'add', f'tcp:{PORT}:8765')
try:
    sh(f'for p in WRITE_SECURE_SETTINGS DUMP; do pm grant {PKG} android.permission.$p; done'); fresh(); time.sleep(1)
    page('Phone Remote'); key('CENTER'); time.sleep(2)
    code = ''.join(re.search(r'Code  (\d{3}) (\d{3})', screen()).groups())
    def put(k, v):
        r = urllib.request.Request(f'http://127.0.0.1:{PORT}/api/set', data=f'{k}={v}'.encode(), headers={'X-LumaNight-Code': code})
        return json.loads(urllib.request.urlopen(r, timeout=8).read())
    check(put('timerEnd', 'turn_off_tv')['canTurnOff'], 'offered to the phone remote')
    page('Tonight'); go('60 min'); key('LEFT'); key('DOWN'); go('Turn Off TV', 'RIGHT', limit=5); shot('endings')
    check('Turn Off TV' in screen(), 'offered on the TV')
    if PART == 'locked':
        sh(f'pm revoke {PKG} android.permission.WRITE_SECURE_SETTINGS'); time.sleep(2); home_app(); time.sleep(2)
        check(not put('dim', 20)['canTurnOff'], 'not offered without the permission')
    put('timer', 1); sh('input keyevent HOME'); pressed = time.time(); check(setting() == '-1', 'nothing changed while the timer runs')
    if PART == 'locked':
        until(lambda: overlays() == 2, 'black screen instead', 100)
        check(setting() == '-1' and awake(), 'the setting was left alone'); sys.exit()
    until(lambda: setting() == '300000', 'timer ended, waiting for five minutes without a button', 100)
    if PART == 'more':
        put('extend', 1); until(lambda: setting() == '-1', '+15 min calls it off', 10)
    elif PART == 'killed':
        sh(f'am crash {PKG}'); until(lambda: setting() == '-1', 'the setting is back after the app was ended', 60)
    elif PART == 'button':
        time.sleep(40); sh('input keyevent DPAD_DOWN'); until(lambda: setting() == '-1', 'the setting is back', 330)
        time.sleep(60); check(awake(), 'a button press keeps the TV on')
    else:
        until(lambda: not awake(), 'the TV went off', 330); print('after', round(time.time() - pressed), 's without a button')
        until(lambda: setting() == '-1', 'the setting is back', 3)
        sh('input keyevent WAKEUP'); time.sleep(4); check(awake() and overlays() == 0, 'normal picture when it is switched on again'); shot('awake')
        time.sleep(20); check(awake() and setting() == '-1', 'and it stays on')
    if PART != 'killed': no_crash()
finally:
    print('setting at the end:', setting())
    sh(f'settings put secure attentive_timeout -1; settings put system screen_off_timeout {stay}; cmd alarm set-timezone ' + zone)
