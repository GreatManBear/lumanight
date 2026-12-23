"""Play Store phone (1080x1920) and tablet (1440x2560) screenshots. Usage: python phone_store_screenshots.py <screenshot-dir> [serial]"""
import re, time

from phone_lib import *


def down(px): sh(f'input swipe 500 {300 + px} 500 300 900'); time.sleep(.8)

zone = afternoon()
try:
    sh('wm size 1080x1920'); time.sleep(2); fresh()
    wait_text('Automatic', 'app is open'); time.sleep(1); shot('phone-1-home')
    tap('Medium'); time.sleep(6); shot('phone-2-filter-on')
    sh('input keyevent HOME'); time.sleep(1.5); shot('phone-3-over-other-apps')
    home_app(); tap('Go black'); time.sleep(1)
    if find('Got it'): tap('Got it')
    time.sleep(1); shot('phone-4-black-screen'); sh('input keyevent BACK'); time.sleep(1)
    top(); tap('Night filter'); down(1100); shot('phone-5-sleep-timer')
    tap('Hours'); tap('Nights'); tap('Week + weekend', 0); down(900); shot('phone-6-schedule')
    sh('wm size 1440x2560; wm density 240'); time.sleep(3); fresh(); wait_text('Automatic', 'app is open'); time.sleep(1); shot('tablet-1-home')
    tap('Medium'); time.sleep(6); shot('tablet-2-filter-on')
    sh('input keyevent HOME'); time.sleep(1.5); shot('tablet-3-over-other-apps')
    home_app(); tap('Go black'); time.sleep(1.5); shot('tablet-4-black-screen'); sh('input keyevent BACK')
finally:
    sh('wm size reset; wm density reset; cmd alarm set-timezone ' + zone)
print('screenshots done')
