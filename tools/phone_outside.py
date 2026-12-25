"""Outside mode, with the emulator's light sensor: the screen's real brightness, full sun, back inside, the filter, the widget.
Usage: python phone_outside.py <screenshot-dir> <serial> [light|use|widget]   (all when left out)"""
from phone_lib import *
PART = sys.argv[3] if len(sys.argv) > 3 else 'all'

def light(lux): adb('emu', 'sensor', 'set', 'light', str(lux))
def override(): return re.search(r'mWindowManagerBrightnessOverride[^=]*=\s*(\S+)', sh('dumpsys display'))
def asks():
    m = override(); return bool(m) and m[1].startswith('1.0')
def screen(): return sh('rm -f /sdcard/ui.xml; uiautomator dump /sdcard/ui.xml >/dev/null; cat /sdcard/ui.xml')
def level():
    m = re.search(r'mActualBacklight=([\d.]+)', sh('dumpsys display')); return m and m[0]
def until(ok, label, seconds=8):
    end = time.time() + seconds
    while time.time() < end:
        if ok(): print('PASS', label, flush=True); return
        time.sleep(.4)
    shot('FAIL'); raise AssertionError(f'{label}: {override() and override()[0]}')
def adaptive(on): sh(f'settings put system screen_brightness_mode {int(on)}')
def outside_switch():
    tap('Outside mode')

def light_part():
    light(3000); adaptive(True); fresh(); before = level(); outside_switch()
    until(asks, 'full brightness is asked for'); time.sleep(3); print('  ', before, '->', level()); wait_overlays(1, 'with one pixel'); shot('70-on')
    light(30000); time.sleep(.8); assert asks(), 'gave way too fast'; until(lambda: not asks(), 'full sun: Android goes higher by itself')
    light(1000); until(asks, 'sun gone: full brightness again', 12)
    adaptive(False); light(30000); time.sleep(4); assert asks(), 'without adaptive brightness nothing goes higher'; print('PASS stays at full in the sun without adaptive brightness')
    light(150); time.sleep(15); assert asks(), 'ended too fast'; print('PASS a short time in the dark changes nothing')
    until(lambda: not asks() and overlays() == 0, 'ends when back inside', 40)
    outside_switch(); until(asks, 'on indoors'); time.sleep(36); assert asks(), 'ended although it was switched on inside'; print('PASS switched on inside it stays on')
    outside_switch(); until(lambda: not asks(), 'switched off by hand')

def use_part():
    light(3000); fresh(); tap('Night filter'); wait_overlays(1, 'filter on'); assert not asks()
    outside_switch(); until(asks, 'outside on'); wait_overlays(1, 'the filter is gone, only the pixel is left'); top(); wait_text('Waits until Outside mode ends', 'and says why'); shot('72-paused')
    outside_switch(); until(lambda: not asks(), 'outside off'); wait_overlays(1, 'the filter is back')
    outside_switch(); until(asks, 'outside on again'); top(); tap('Night filter'); until(lambda: not asks(), 'the filter switch ends outside mode'); wait_overlays(1, 'and the filter is on')
    top(); tap('Night filter'); wait_overlays(0, 'all off')
    sh(f'am start -n {PKG}/com.lumanight.tv.QuickActionActivity -a com.lumanight.tv.action.QUICK_OUTSIDE'); until(asks, 'shortcut turns it on')
    sh(f'am start -n {PKG}/com.lumanight.tv.QuickActionActivity -a com.lumanight.tv.action.QUICK_CURTAIN'); time.sleep(1.5); assert not asks(), 'bright behind the black screen'; print('PASS the black screen wins')
    sh('input keyevent BACK'); until(asks, 'then bright again', 25)
    sh(f'am force-stop {PKG}'); until(lambda: not asks() and overlays() == 0, 'normal brightness by itself when the app is ended'); home_app(); until(asks, 'and it goes on when the app is back')
    t = f'{PKG}/com.lumanight.tv.service.OutsideTileService'; sh(f'cmd statusbar add-tile {t}; cmd statusbar expand-settings'); time.sleep(2); on = asks(); shot('73-tile')
    sh(f'cmd statusbar click-tile {t}'); until(lambda: asks() != on, 'the tile switches it'); sh(f'cmd statusbar collapse; cmd statusbar remove-tile {t}')

def widget_part():
    light(3000); fresh(); tab('Settings'); tap('Add outside'); time.sleep(1.5); shot('74-pin'); tap('Add to home screen', 0); time.sleep(1.5); sh('input keyevent HOME'); time.sleep(1.5)
    def find_desc(d):
        m = re.search(r'content-desc="(Outside mode, %s[^"]*)"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"' % d, screen()); return m
    if not find_desc('off'): sh('input swipe 900 1200 150 1200 200'); time.sleep(1.5)
    def push(d):
        m = find_desc(d); assert m, d; sh(f'input tap {(int(m[2]) + int(m[4])) // 2} {(int(m[3]) + int(m[5])) // 2}')
    until(lambda: find_desc('off'), 'the widget is there'); shot('75-widget-off')
    push('off'); until(asks, 'the widget turns it on'); until(lambda: find_desc('on, 30 min left'), 'and counts'); shot('76-widget-on')
    push('on'); until(lambda: not asks(), 'and off'); until(lambda: find_desc('off'), 'and shows it')
    sh(f'appops set {PKG} SYSTEM_ALERT_WINDOW default'); push('off'); time.sleep(1); push('off') if find_desc('off') else None; wait_text('Set up', 'without the permission it opens the app'); allow()

sh('logcat -b crash -c')
try:
    for name, part in (('light', light_part), ('use', use_part), ('widget', widget_part)):
        if PART in ('all', name): part()
finally:
    light(300); adaptive(False)
crash = sh('logcat -d -b crash'); assert crash.count('FATAL EXCEPTION') == crash.count('shell-induced crash'), crash[:1500]; print('PASS no crashes')
