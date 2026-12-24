"""The home screen widget: added from the app, every button, and a larger size.
Usage: python phone_widget.py <screenshot-dir> <serial>"""
from phone_lib import *

def cell(desc):
    m = re.search(r'content-desc="(%s)"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"' % desc, screen())
    return m and (m[1], (int(m[2]) + int(m[4])) // 2, (int(m[3]) + int(m[5])) // 2, tuple(map(int, m.groups()[1:])))
def screen(): return sh('rm -f /sdcard/ui.xml; uiautomator dump /sdcard/ui.xml >/dev/null; cat /sdcard/ui.xml')
def push(desc):
    c = cell(desc)
    if not c: shot('FAIL'); raise AssertionError(f'widget has no "{desc}"')
    sh(f'input tap {c[1]} {c[2]}'); time.sleep(1.2)
def shows(desc, label):
    for _ in range(8):
        if cell(desc): print('PASS', label, flush=True); return
        time.sleep(.4)
    shot('FAIL'); raise AssertionError(f'{label}: "{desc}" missing')

sh('logcat -b crash -c'); fresh()
tab('Settings'); tap('Add widget', 0); time.sleep(1.5); shot('60-pin')
tap('Add to home screen', 0); time.sleep(1.5); sh('input keyevent HOME'); time.sleep(1.5)
if not cell('Night filter, off'): sh('input swipe 900 1200 150 1200 200'); time.sleep(1.5)
shows('Night filter, off', 'widget is on the home screen'); shot('61-off')
push('Night filter, off'); wait_overlays(1, 'widget turns the filter on'); shows('Night filter, on', 'and shows it'); shot('62-on')
push('Extra dim, off'); shows('Extra dim, on', 'extra dim on'); shot('63-extra')
push('Extra dim, on'); shows('Extra dim, off', 'extra dim off'); wait_overlays(1, 'filter stays')
push('Night filter, on'); wait_overlays(0, 'widget turns the filter off')
push('Automatic, off'); shows('Automatic, on', 'automatic on'); no_prompt('widget asks for nothing'); shot('64-auto')
push('Automatic, on'); shows('Automatic, off', 'automatic off')
if overlays(): push('Night filter, on')
push('Black screen'); time.sleep(1); assert overlays() >= 1, 'no black screen'; print('PASS black screen from the widget'); sh('input keyevent BACK'); wait_overlays(0, 'Back ends it')
# The app was stopped: the widget still works
sh(f'am kill {PKG}'); push('Night filter, off'); wait_overlays(1, 'works after Android stopped the app'); push('Night filter, on'); wait_overlays(0, 'off')
# Without the permission it opens the app instead of failing
sh(f'appops set {PKG} SYSTEM_ALERT_WINDOW default'); push('Night filter, off'); push('Night filter, off'); wait_text('Set up', 'without the permission it opens the app'); allow()
sh('input keyevent HOME'); time.sleep(1)
no_crash()
