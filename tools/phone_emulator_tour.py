"""Second walkthrough: timer, schedule, options, layouts. Usage: python phone_emulator_tour.py <screenshot-dir> [serial]"""
import re, time

from phone_lib import *



def on(): return overlays() >= 1

def volume(): return re.search(r'volume is (\d+)', sh('cmd media_session volume --stream 3 --get')).group(1)
zone = sh('getprop persist.sys.timezone').strip(); vol = volume()
sh('logcat -b crash -c'); sh(f'appops set {PKG} SYSTEM_ALERT_WINDOW allow'); sh(f'pm grant {PKG} android.permission.POST_NOTIFICATIONS')
try:
    fresh()
    if not on(): tap('Night filter is off')
    wait_overlays(1, 'filter on'); shot('10-covers-nav-bar')
    tap('30 min'); wait_text('Stop timer', 'timer starts'); shot('11-timer')
    top(); tap('Night filter is on'); wait_overlays(0, 'switch off also ends timer')
    # Schedule: at night it is on, by day it waits. The main switch overrides it without cancelling it.
    hour = int(sh('date +%H'))
    tap('Set hours'); wait_text('Which nights', 'hours shown'); shot('12-schedule')
    assert 'isForeground=true' in sh('dumpsys activity services ' + PKG), 'schedule service'
    print('PASS schedule service running')
    time.sleep(1.5); scheduled_on = on(); print('hour', hour, 'overlay from schedule', scheduled_on)
    top(); tap('Night filter is on' if scheduled_on else 'Night filter is off')
    wait_overlays(0 if scheduled_on else 1, 'main switch works while schedule is on')
    assert 'isForeground=true' in sh('dumpsys activity services ' + PKG), 'schedule was cancelled by the switch'
    print('PASS schedule survives the main switch')
    tap('Off'); top()
    if on(): tap('Night filter is on')
    wait_overlays(0, 'automatic off')
    # Same thing in the other half of the day: move the clock 12 hours by time zone.
    sh('cmd alarm set-timezone ' + ('Etc/GMT-12' if hour < 12 else 'Etc/GMT')); time.sleep(1)
    print('local hour now', sh('date +%H').strip())
    tap('Set hours'); time.sleep(1.5); second = on(); print('overlay from schedule', second); shot('12b-other-half')
    top(); tap('Night filter is on' if second else 'Night filter is off')
    wait_overlays(0 if second else 1, 'other half of the day: main switch works')
    shot('12c-overridden'); tap('Off'); top()
    if on(): tap('Night filter is on')
    wait_overlays(0, 'off again')
    assert volume() == vol, f'media volume changed {vol} -> {volume()}'
    print('PASS media volume untouched at', vol)
    top(); tap('Advanced'); sh('input swipe 540 1900 540 300 200'); time.sleep(.8); shot('13-more')
    sh('settings put system font_scale 1.5'); time.sleep(2); top(); shot('14-large-text')
    sh('settings put system font_scale 1.0')
    sh('settings put system accelerometer_rotation 0; settings put system user_rotation 1'); time.sleep(2); shot('15-landscape')
    sh('settings put system user_rotation 0')
    sh('wm size 1440x2560; wm density 240'); time.sleep(2); shot('16-tablet')
finally:
    sh('cmd alarm set-timezone ' + zone)
    sh('settings put system font_scale 1.0; settings put system user_rotation 0; wm size reset; wm density reset')
no_crash()
