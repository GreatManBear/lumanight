"""TV: picture compare and sound demo. Usage: python tv_compare_demo.py <screenshot-dir> [serial]"""
from tv_lib import *

zone = afternoon(); sh('logcat -b crash -c')
try:
    fresh(); time.sleep(1); key('DOWN', 2); key('LEFT'); press('Turn On Now'); wait_overlays(1, 'filter on')
    go('Compare', 'RIGHT'); key('CENTER'); wait_overlays(0, 'the real filter steps aside'); shot('90-compare-gentle')
    assert 'Done' in focused(), focused(); print('PASS starts on Done')
    go('Strong', 'LEFT'); key('CENTER'); time.sleep(1.5); wait_overlays(0, 'still aside'); shot('91-compare-strong')
    sh('input keyevent BACK'); wait_overlays(1, 'filter comes back'); assert 'Compare' in focused(), focused(); print('PASS back on the Compare button')
    page('Sound'); go('Play the Demo'); key('CENTER'); time.sleep(2.5); shot('92-demo-without'); text = screen()
    assert 'Playing without Night Sound' in text, 'demo not playing'; print('PASS starts without'); assert focused() in ('With', 'Without', 'Stop'), focused(); print('PASS remote stays on the demo')
    for _ in range(12):
        if 'Playing with Night Sound' in screen(): break
    else: raise AssertionError('never switched')
    print('PASS switches to with by itself'); shot('93-demo-with')
    sh('input keyevent HOME'); time.sleep(2); home_app(); assert 'Play the Demo' in screen(), 'demo kept playing'; print('PASS stops when the app is left')
    no_crash()
finally: sh('cmd alarm set-timezone ' + zone)
