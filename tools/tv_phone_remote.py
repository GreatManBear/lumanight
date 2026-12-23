"""Phone remote on the TV emulator, through the real network path. Usage: python tv_phone_remote.py <screenshot-dir> [serial]"""
import json, re, socket, sys, time, urllib.error, urllib.request
from tv_lib import *
PORT = 8765

def ask(path, code='', body=None, host=None):
    request = urllib.request.Request(f'http://127.0.0.1:{PORT}{path}', data=body.encode() if body else None)
    if code: request.add_header('X-LumaNight-Code', code)
    if host: request.add_header('Host', host)
    try:
        with urllib.request.urlopen(request, timeout=8) as r: return r.status, r.read().decode()
    except urllib.error.HTTPError as e: return e.code, e.read().decode()
    except (OSError, ConnectionError) as e: return 0, str(e)

def check(ok, label):
    if not ok: shot('FAIL')
    assert ok, label
    print('PASS', label, flush=True)

zone = afternoon(); sh('logcat -b crash -c')
adb('emu', 'redir', 'add', f'tcp:{PORT}:{PORT}')
try:
    fresh(); time.sleep(1)
    check(ask('/')[0] == 0, 'nothing answers before it is switched on')
    page('Phone Remote'); key('CENTER'); time.sleep(2); shot('remote-tv')
    xml = sh('uiautomator dump /sdcard/ui.xml; cat /sdcard/ui.xml')
    code = re.search(r'Code  (\d{3}) (\d{3})', xml); code = code[1] + code[2]
    check(f'http://10.0.2.15:{PORT}' in xml, 'the TV shows its address and code')
    check(ask('/')[0] == 200 and ask('/api/state')[0] == 401, 'the page opens but shows nothing without the code')
    check(ask('/api/state', code, host='evil.example')[0] == 403, 'other websites are refused')
    get = lambda: json.loads(ask('/api/state', code)[1])
    def put(k, v):
        status, text = ask('/api/set', code, f'{k}={v}'); assert status == 200, (k, v, status, text); return json.loads(text)
    check(get()['status'] == 'Off' and get()['allowed'], 'state is read')
    check(put('auto', 1)['status'].startswith('Ready. Starts softly at'), 'auto can be switched on, and waits for the night')
    wait_overlays(0, 'nothing on screen by day')
    check(put('level', 'auto_3')['dim'] == 40, 'strength changes'); wait_overlays(1, 'and is previewed'); time.sleep(8); wait_overlays(0, 'then the picture goes back')
    s = put('dim', 30); check((s['dim'], s['level']) == (30, ''), 'own level')
    check(put('sound', 'ocean')['sound'] == 'ocean', 'sleep sound'); check(put('start', 1320)['start'] == 1320, 'start time')
    put('on', 1); wait_overlays(1, 'turn on now'); put('black', 1); wait_overlays(2, 'black screen on'); put('black', 0); wait_overlays(1, 'black screen off')
    check(put('timer', 30)['timer'] == 30 and put('extend', 1)['timer'] in (44, 45), 'timer and +15 min'); put('timer', 0)
    put('on', 0); wait_overlays(0, 'turn off now')
    check(all(ask('/api/set', code, b)[0] == 400 for b in ('dim=99', 'dim=x', 'level=red', 'nothing=1', 'start=1440')), 'nonsense is refused')
    (OUT / 'code.txt').write_text(code)
    if '--keep' in sys.argv: sys.exit()
    for i in range(5): ask('/api/state', f'{i:06d}'[::-1] if f'{i:06d}'[::-1] != code else '999999')
    check(ask('/api/state', code)[0] == 429, 'guessing locks it')
    key('CENTER'); time.sleep(1.5); check(ask('/')[0] == 0, 'switched off means gone')
    key('CENTER'); time.sleep(2); new = re.search(r'Code  (\d{3}) (\d{3})', sh('uiautomator dump /sdcard/ui.xml; cat /sdcard/ui.xml')); new = new[1] + new[2]
    check(new != code and ask('/api/state', code)[0] == 401 and ask('/api/state', new)[0] == 200, 'a new code each time')
    no_crash()
finally:
    if '--keep' not in sys.argv: adb('emu', 'redir', 'del', f'tcp:{PORT}')
    sh('cmd alarm set-timezone ' + zone)
