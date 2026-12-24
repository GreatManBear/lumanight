"""Remote-key helpers for the TV scripts, on top of phone_lib. argv: <screenshot-dir> [serial]"""
import re, sys, time
if len(sys.argv) < 3: sys.argv.append('emulator-5554')
from phone_lib import *

def key(name, times=1):
    for _ in range(times): sh(f'input keyevent DPAD_{name}'); time.sleep(.3)

def screen(): return sh('rm -f /sdcard/ui.xml; uiautomator dump /sdcard/ui.xml >/dev/null; cat /sdcard/ui.xml')

def focused():
    """Text inside the focused control."""
    xml = screen()
    box = re.search(r'focused="true"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', xml)
    if not box: return ''
    x1, y1, x2, y2 = map(int, box.groups())
    return ' | '.join(t for t, a, b, c, d in re.findall(r'text="([^"]+)"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', xml)
                      if x1 <= int(a) and y1 <= int(b) and int(c) <= x2 and int(d) <= y2)

def go(text, direction='DOWN', limit=25, skip=0):
    key(direction, skip)  # reading the screen takes 2 s, so known steps are skipped quickly
    for _ in range(limit):
        if text in focused(): return
        key(direction)
    shot('FAIL'); raise AssertionError(f'cannot reach "{text}" with {direction}, at "{focused()}"')

def press(text, direction='DOWN', skip=0):
    go(text, direction, skip=skip); key('CENTER'); time.sleep(.7)

def page(name, order=('Tonight', 'Schedule', 'Picture', 'Sound', 'Device', 'Phone Remote', 'Help')):
    """Opens a page from the menu and goes to its first control."""
    for _ in range(4):
        key('LEFT')
        if focused() in (*order, 'More Settings', 'Fewer Settings'): break
    here = focused()
    up = here not in order or (name in order and order.index(name) < order.index(here))
    press(name, 'UP' if up else 'DOWN'); key('RIGHT'); time.sleep(.3)
