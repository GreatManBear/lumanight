"""Play Store phone (1080x1920) and tablet (1440x2560) screenshots. Usage: python phone_store_screenshots.py <screenshot-dir> <serial> [phone|tablet]"""
from phone_lib import *

PART = sys.argv[3] if len(sys.argv) > 3 else 'all'
def down(px): sh(f'input swipe 500 {300 + px} 500 300 900'); time.sleep(.8)
def widget():
    tab('Settings'); tap('Add widget', 0); time.sleep(1.5); tap('Add to home screen', 0); time.sleep(1.5); sh('input keyevent HOME'); time.sleep(2)

zone = afternoon()
try:
    if PART in ('all', 'phone'):
        sh('wm size 1080x1920'); time.sleep(3); fresh(); wait_text('Automatic', 'app is open')
        tap('Medium'); time.sleep(6); shot('phone-1-tonight')
        tap('Compare'); time.sleep(1.5); shot('phone-2-compare'); tap('Done', 0)
        widget(); shot('phone-3-widget')
        home_app(); tab('Tonight'); tap('Night filter'); tap('Hours'); tap('Nights'); tap('Week + weekend', 0); down(700); shot('phone-4-automatic')
        tab('Sleep'); time.sleep(1); shot('phone-5-sleep')
        tab('Settings'); time.sleep(1); shot('phone-6-settings')
    if PART in ('all', 'tablet'):
        sh('settings put system accelerometer_rotation 0; settings put system user_rotation 0; wm size 2560x1440; wm density 280'); time.sleep(4); fresh(); wait_text('Automatic', 'app is open'); tap('Hours'); time.sleep(1); shot('tablet-1-tonight')
        tap('Medium'); tap('Night filter'); time.sleep(6); shot('tablet-2-filter-on')
        tap('Compare'); time.sleep(1.5); shot('tablet-3-compare'); tap('Done', 0)
        tab('Sleep'); time.sleep(1); shot('tablet-4-sleep')
finally:
    sh('wm size reset; wm density reset; cmd alarm set-timezone ' + zone)
print('screenshots done')
