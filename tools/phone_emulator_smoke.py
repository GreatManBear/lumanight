"""Quick phone-emulator walkthrough. Usage: python phone_emulator_smoke.py <screenshot-dir> [serial]"""
import re, time

from phone_lib import *

sh('logcat -b crash -c')
sh(f'pm clear {PKG}'); sh(f'appops set {PKG} SYSTEM_ALERT_WINDOW default'); sh(f'pm grant {PKG} android.permission.POST_NOTIFICATIONS')
home_app(); shot('01-first-run')
tap('Set up'); shot('02-disclosure'); assert find('Continue'), 'disclosure missing'
tap('Continue'); shot('03-system-permission'); print('PASS disclosure opens system settings')
sh(f'appops set {PKG} SYSTEM_ALERT_WINDOW allow')
home_app()
if overlays() == 0: tap('Night filter is off')
wait_overlays(1, 'filter on'); shot('04-filter-on')
tap('Bedtime'); shot('05-bedtime')
sh('input keyevent HOME'); time.sleep(1); wait_overlays(1, 'filter stays over launcher'); shot('06-launcher')
sh('am start -a android.settings.SETTINGS'); time.sleep(2)
sh('input tap 540 900'); time.sleep(1.5); shot('07-tap-through')
home_app()
tap('Go black'); wait_overlays(2, 'black screen on'); shot('08-black')
sh('input tap 540 1200'); time.sleep(1); wait_overlays(2, 'single tap keeps it black')
sh('input tap 540 1200; input tap 540 1200'); wait_overlays(1, 'double tap dismisses')
tap('Go black'); wait_overlays(2, 'black screen on again')
if 'mCurrentFocus=Window' in sh('dumpsys window') and 'ImmersiveModeConfirmation' in sh('dumpsys window | grep mCurrentFocus'):
    shot('09-system-fullscreen-tip'); tap('Got it', 0)  # Android's own first-time tip, not ours
sh('input keyevent BACK'); wait_overlays(1, 'Back dismisses')
sh(f'cmd statusbar add-tile {PKG}/.service.FilterTileService'); time.sleep(.5)
sh('input keyevent HOME'); time.sleep(.5)
sh('cmd statusbar expand-settings'); time.sleep(2)  # the system only delivers taps while the panel is open
sh(f'cmd statusbar click-tile {PKG}/.service.FilterTileService'); wait_overlays(0, 'tile turns filter off')
sh(f'cmd statusbar click-tile {PKG}/.service.FilterTileService'); wait_overlays(1, 'tile turns filter on from background')
sh('cmd statusbar collapse'); time.sleep(1); sh(f'am force-stop {PKG}'); wait_overlays(0, 'force-stop clears overlays')
sh('cmd statusbar expand-settings'); time.sleep(2.5)
sh(f'cmd statusbar click-tile {PKG}/.service.FilterTileService'); wait_overlays(1, 'one tile tap restores filter after Android kills the app')
sh('cmd statusbar collapse')
no_crash()
