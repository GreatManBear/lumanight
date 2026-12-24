"""TV sunset schedule: shows the sun's hours, no region question, offset still there. Usage: python tv_sunset.py <screenshot-dir> [serial]"""
from tv_lib import *

zone = afternoon(); sh('logcat -b crash -c')
try:
    fresh(); time.sleep(1); key('CENTER'); time.sleep(1)
    page('Schedule'); press('Follow Sunset'); time.sleep(1); shot('71-tv-sunset')
    text = screen()
    assert re.search(r'Today from .+ to .+, every night', text), 'no sun hours'; print('PASS shows tonight\'s sun hours')
    assert re.search('full strength at 9:30|full strength at 21:30', text), 'winter full strength not at 9:30'; print('PASS says when full strength starts')
    key('LEFT'); press('More Settings'); page('Schedule'); key('DOWN', 6)
    time.sleep(.5); shot('72-tv-sunset-more'); text = screen()
    assert 'Region' not in text, 'region still asked'; assert 'Start Before or After Sunset' in text, 'offset missing'
    print('PASS only the offset is left'); no_crash()
finally:
    sh('cmd alarm set-timezone ' + zone)
