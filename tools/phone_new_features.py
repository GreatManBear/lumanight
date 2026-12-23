"""1.2.0 features: timer extension, notification buttons, black screen tile, shortcuts.
Usage: python phone_new_features.py <screenshot-dir> [serial]"""
import time

from phone_lib import *

def shortcut(action): sh(f'am start -a com.lumanight.tv.action.{action} -n {PKG}/.QuickActionActivity'); time.sleep(1)

sh('logcat -b crash -c')
fresh(); assert overlays() == 0, 'something is on by default'
print('PASS nothing on by default')
shot('30-home-off')
# Timer
tap('30 min'); wait_overlays(1, 'timer turns filter on'); wait_text('+15 min', 'extend button')
shot('31-timer'); tap('+15 min')
assert any(find(f'{m} min left') for m in (45, 44, 43)), 'timer not extended'; print('PASS +15 min extends timer')
note_has('+15 min', 'notification offers +15 min'); note_has('Black screen', 'notification offers black screen')
tap('Stop timer'); wait_overlays(0, 'stopping the timer puts back the filter it turned on')
top(); tap('Night filter'); wait_overlays(1, 'filter on'); tap('30 min'); time.sleep(1); tap('Stop timer'); wait_overlays(1, 'a filter that was already on stays')
top(); tap('Night filter'); wait_overlays(0, 'off')
# Shortcuts, from the launcher
sh('input keyevent HOME'); time.sleep(1)
shortcut('QUICK_TOGGLE'); wait_overlays(1, 'shortcut turns filter on')
shortcut('QUICK_TOGGLE'); wait_overlays(0, 'shortcut turns filter off')
shortcut('QUICK_TIMER'); wait_overlays(1, 'shortcut starts timer'); note_has('Timer: ', 'notification shows timer')
shortcut('QUICK_TOGGLE'); wait_overlays(0, 'shortcut off ends timer')
# Black screen tile, with the filter off
tile = f'{PKG}/.service.BlackScreenTileService'
sh(f'cmd statusbar add-tile {tile}'); time.sleep(.5)
sh('cmd statusbar expand-settings'); time.sleep(2.5); shot('32-tiles')
sh(f'cmd statusbar click-tile {tile}'); time.sleep(2.5); shot('33-black-from-tile')
assert overlays() >= 1, 'tile did not start black screen'; print('PASS tile starts black screen')
sh('cmd statusbar collapse'); time.sleep(1); sh('input keyevent BACK'); wait_overlays(0, 'Back ends black screen')
no_crash()
