"""Play Store TV screenshots (1920x1080) of the installed build. Usage: python tv_store_screenshots.py <screenshot-dir> [serial]"""
from tv_lib import *

zone = afternoon(); sh('logcat -b crash -c')
try:
    fresh(); time.sleep(1); key('CENTER'); time.sleep(1.5); shot('01-home')
    page('Schedule'); time.sleep(.5); shot('03-schedule')
    page('Phone Remote'); key('CENTER'); time.sleep(2); shot('04-phone-remote'); key('CENTER'); time.sleep(1)
    page('Tonight'); key('DOWN', 2); key('LEFT'); press('Turn On Now'); wait_overlays(1, 'filter on')
    key('UP', 2); time.sleep(1); shot('02-filter-on')
    sh('input keyevent HOME'); time.sleep(3); shot('05-over-other-apps'); wait_overlays(1, 'stays over other apps')
    sh(f'am start -a com.lumanight.tv.action.QUICK_CURTAIN -n {PKG}/.QuickActionActivity'); time.sleep(3)
    print('windows with the black screen:', overlays()); shot('06-black-screen')
    sh('input keyevent BACK'); time.sleep(1); wait_overlays(1, 'Back brings the picture back')
    no_crash()
finally:
    sh('cmd alarm set-timezone ' + zone)
