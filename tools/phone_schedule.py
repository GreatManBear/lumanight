"""1.3.0 features: fewer/more settings, weekly schedule, gentle wake-up, saved looks.
Usage: python phone_schedule.py <screenshot-dir> <serial> [looks|week|wake]   (every part when left out)"""
import re, time

from phone_lib import *

def describe(desc):
    sh('rm -f /sdcard/ui.xml; uiautomator dump /sdcard/ui.xml')
    m = re.search(r'content-desc="(%s)"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"' % desc, sh('cat /sdcard/ui.xml'))
    return m and (m[1], (int(m[2]) + int(m[4])) // 2, (int(m[3]) + int(m[5])) // 2)

def tap_desc(desc, scrolls=5):
    for _ in range(scrolls + 1):
        d = describe(desc)
        if d: sh(f'input tap {d[1]} {d[2]}'); time.sleep(1.2); return
        sh('input swipe 540 1700 540 1000 600'); time.sleep(1.2)  # let the page settle before tapping
    raise AssertionError(f'not found: {desc}')

def nights(choice): tap('Nights'); tap(choice, 0)

def absent(text, label):
    assert not find(text), f'{label}: "{text}" is showing'; print('PASS', label, flush=True)

PART = sys.argv[3] if len(sys.argv) > 3 else 'all'
sh('logcat -b crash -c')

def looks():
    fresh()
    shot('40-simple')
    # The first screen hides the extras, More settings shows them and is remembered
    [sh('input swipe 540 1900 540 300 200') for _ in range(2)]; time.sleep(1); shot('41-simple-bottom')
    absent('Sleep sound', 'extras are hidden at first'); wait_text('Privacy', 'privacy policy is always there')
    top(); tap('More settings')
    sh(f'am force-stop {PKG}'); home_app()
    tap('Save this look', 10); shot('42-name'); sh('input text Movie'); time.sleep(.5); tap('Save', 0)
    wait_text('Remove', 'look saved'); shot('43-looks')
    top(); wait_text('Movie', 'saved look appears with the others')
    tap('Strong'); wait_overlays(1, 'look turns filter on'); tap('Movie'); wait_text('10%', 'saved look brings its levels back')
    tap('Night filter'); wait_overlays(0, 'off')

def week():
    fresh(); tap('More settings')
    tap('Hours'); nights('Week + weekend'); shot('44-week')
    sh('input swipe 540 1700 540 1000 600'); time.sleep(1); wait_text('Fri and Sat', 'weekend hours shown')
    nights('Pick nights'); shot('45-pick')
    tap_desc('Friday, start [^"]*'); shot('46-time-picker'); assert find('OK') or find('Cancel'), 'time picker did not open'; print('PASS time picker opens'); sh('input keyevent BACK'); time.sleep(.6)
    for day in ('Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday', 'Sunday'): tap_desc(day)
    shot('47-none'); top(); wait_text('No nights are picked', 'says when no night is picked'); wait_overlays(0, 'no night, no filter')
    note_has('No nights picked', 'notification says so too')
    tap('Night filter'); wait_overlays(1, 'main switch still works without nights')
    tap('Night filter'); wait_overlays(0, 'and off again')
    tap_desc(['Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday', 'Sunday'][(int(sh('date +%u')) + 2) % 7])
    top(); sh('rm -f /sdcard/ui.xml; uiautomator dump /sdcard/ui.xml'); xml = sh('cat /sdcard/ui.xml')
    status = re.search(r'text="(Turns on \w+day at [^"]+)"', xml); status or shot('FAIL'); assert status, 'day missing in status'; print('PASS', status[1])

def wake():
    fresh(); tap('More settings'); tap('Hours'); tap('Gentle wake-up'); tap('30 min'); shot('48-wake'); wait_text('30 min', 'wake-up length chosen')
    # Narrow and large text
    sh('settings put system font_scale 1.5'); time.sleep(2); top(); shot('49-large-top'); nights('Pick nights'); shot('50-large-pick')
    sh('settings put system font_scale 1.0')

if PART in ('all', 'looks'): looks()
if PART in ('all', 'week'): week()
if PART in ('all', 'wake'): wake()
no_crash()
