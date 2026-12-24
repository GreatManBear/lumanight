"""The home screen widget in every size, by dragging its handles in the launcher. Usage: python phone_widget_sizes.py <screenshot-dir> <serial>"""
from phone_lib import *

def screen(): return sh('rm -f /sdcard/ui.xml; uiautomator dump /sdcard/ui.xml >/dev/null; cat /sdcard/ui.xml')
def bounds(desc):
    m = re.search(r'content-desc="%s"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"' % desc, screen())
    return m and tuple(map(int, m.groups()))
def frame():
    """The launcher's box around the widget."""
    found = re.findall(r'content-desc="Night controls"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', screen())
    if not found: shot('FAIL'); raise AssertionError('widget not found')
    return tuple(map(int, found[-1]))  # the newest one, if earlier runs left some
def drag(dx, dy, name):
    x1, y1, x2, y2 = frame(); cx, cy = (x1 + x2) // 2, (y1 + y2) // 2
    sh(f'input motionevent DOWN {cx} {y1 + 12}; sleep 1; input motionevent UP {cx} {y1 + 12}'); time.sleep(1)
    if dy: sh(f'input swipe {cx} {y2} {cx} {y2 + dy} 700')
    if dx: sh(f'input swipe {x2} {cy} {x2 + dx} {cy} 700')
    time.sleep(1); sh('input tap 540 1700'); time.sleep(1.2); shot(name); print(name, frame(), flush=True)

sh('logcat -b crash -c'); fresh()
tab('Settings'); tap('Add widget', 0); time.sleep(1.5); tap('Add to home screen', 0); time.sleep(1.5); sh('input keyevent HOME'); time.sleep(2)
print('start', frame())
drag(0, 330, '70-tall')
if bounds('30 minute sleep timer') or find('Gentle'): print('PASS tall widget shows strengths and timer')
else: raise AssertionError('tall widget shows no strengths')
tap('Strong', 0); wait_overlays(1, 'a strength turns the filter on'); shot('71-strong')
tap('30 min', 0); time.sleep(1); shot('72-timer'); assert re.search(r'text="\d+ left"', screen()), 'timer not shown'; print('PASS timer from the widget')
p = re.search(r'text="\d+ left"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', screen()); a = tuple(map(int, p.groups())); sh(f'input tap {(a[0]+a[2])//2} {(a[1]+a[3])//2}'); time.sleep(1.2)
assert find('30 min'), 'timer did not stop'; print('PASS and stops it')
drag(-260, 0, '73-three'); drag(-260, -330, '74-two'); drag(-260, 0, '75-one')
no_crash()
