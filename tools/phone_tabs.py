"""1.7.0 on the phone: first start without any prompt, the three tabs, extra dim, in several layouts.
Usage: python phone_tabs.py <screenshot-dir> <serial> [use|look]   (both when left out)"""
from phone_lib import *

PART = sys.argv[3] if len(sys.argv) > 3 else 'all'
sh('logcat -b crash -c')

def use():
    assert 'POST_NOTIFICATIONS' not in sh(f'dumpsys package {PKG}'), 'still asks for notifications'; print('PASS no notification permission')
    fresh(); wait_overlays(0, 'nothing on by default'); shot('01-tonight')
    for choice in ('Hours', 'Sunset', 'Dark room'):
        tap(choice); time.sleep(.5); no_prompt(f'{choice} asks for nothing'); shot(f'02-{choice.lower().replace(" ", "-")}')
    tap('Off'); top()
    if overlays(): tap('Night filter')
    wait_overlays(0, 'off again')
    tap('Extra dim'); wait_overlays(1, 'extra dim turns the filter on'); no_prompt('extra dim asks for nothing'); shot('03-extra-dim')
    tap('Extra dim'); wait_overlays(0, 'and takes it off again')
    tap('Night filter'); wait_overlays(1, 'filter on'); tap('Extra dim'); time.sleep(.5); tap('Extra dim'); wait_overlays(1, 'a filter that was on stays on')
    tap('Extra dim'); tap('Night filter'); wait_overlays(0, 'filter off'); tap('Night filter'); wait_overlays(1, 'filter on again'); shot('04-extra-gone'); tap('Night filter')
    tab('Sleep'); wait_text('Go black', 'sleep tab'); shot('05-sleep'); tap('30 min'); wait_text('Stop timer', 'timer runs'); no_prompt('timer asks for nothing'); shot('06-timer'); tap('Stop timer')
    tab('Settings'); wait_text('Add widget', 'settings tab'); shot('07-settings'); sh('input swipe 540 1900 540 500 300'); time.sleep(1); shot('08-settings-end')
    wait_text('Privacy', 'privacy policy is there')
    sh('input keyevent BACK'); wait_text('Compare', 'Back goes to Tonight')

def look():
    fresh(); tap('Hours'); time.sleep(1)
    def tour(name):
        for t in ('Tonight', 'Sleep', 'Settings'): tab(t); shot(f'{name}-{t.lower()}')
        tab('Tonight')
    try:
        sh('settings put system font_scale 1.5'); time.sleep(2); tour('20-large')
        sh('settings put system font_scale 1.0; settings put system accelerometer_rotation 0; settings put system user_rotation 1'); time.sleep(2.5); tour('21-side')
        sh('settings put system user_rotation 0; wm size 1440x2560; wm density 240'); time.sleep(3); tour('22-tablet')
        sh('wm size 720x1280; wm density 320'); time.sleep(3); tour('23-small')
    finally:
        sh('settings put system font_scale 1.0; settings put system user_rotation 0; wm size reset; wm density reset')

if PART in ('all', 'use'): use()
if PART in ('all', 'look'): look()
no_crash()
