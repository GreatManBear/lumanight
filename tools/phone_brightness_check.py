"""Checks the optional system-brightness switch lowers and restores brightness. Usage: python phone_brightness_check.py <screenshot-dir> [serial]"""
import re, time

from phone_lib import *


def b(): return tuple(sh('settings get system ' + k).strip() for k in ('screen_brightness', 'screen_brightness_mode'))
sh('settings put system screen_brightness_mode 1; settings put system screen_brightness 150')
fresh(); sh(f'appops set {PKG} WRITE_SETTINGS allow'); sh('input keyevent HOME'); time.sleep(1); home_app()
before = b(); print('before', before)
tap('Advanced'); tap('Lower system brightness too', 10); shot('switch')
top(); tap('Night filter is off'); time.sleep(1); during = b(); print('filter on', during)
# A change the user makes while the filter is on must stay (the service refreshes every 20 s).
sh('settings put system screen_brightness 90'); time.sleep(23); kept = b()[0]; print('user change after 23 s', kept)
tap('Night filter is on'); time.sleep(1.5); after = b(); print('filter off', after)
# A screen that is already darker than the night level must not light up.
sh('settings put system screen_brightness_mode 0; settings put system screen_brightness 20'); top(); tap('Night filter is off'); time.sleep(1.5)
dark = b()[0]; print('started at 20, filter on', dark); tap('Night filter is on'); time.sleep(1)
sh(f'appops set {PKG} WRITE_SETTINGS default')
assert dark == '20', 'filter raised the brightness'
assert kept == '90', 'app fought the user over brightness'
assert during != before and after == before, 'brightness not lowered/restored'
print('PASS brightness lowered and restored')
