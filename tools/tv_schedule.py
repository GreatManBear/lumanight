"""TV main flow by remote keys: waits for the night, preview, strengths, schedule, extra pages. 
Usage: python tv_schedule.py <screenshot-dir> [serial] [tonight|pages]   (both when left out)"""
from tv_lib import *

PART = sys.argv[3] if len(sys.argv) > 3 else 'all'
zone = afternoon(); sh('logcat -b crash -c')
try:
    if PART in ('all', 'tonight'):
        fresh(); time.sleep(1); wait_overlays(0, 'nothing on after install'); shot('60-tv-simple')
        assert 'Auto Night Light' in focused(), focused(); print('PASS starts on the main button')
        assert not find('Picture') and not find('Sound'), 'extra pages in simple view'; print('PASS simple view hides the extra pages')
        key('CENTER'); time.sleep(1.5); wait_overlays(0, 'switched on by day: the picture stays normal')
        assert 'Ready. Starts softly at' in screen(), 'no start time'; print('PASS says when it starts')
        go('Auto 1'); key('RIGHT', 2); key('CENTER'); wait_overlays(1, 'choosing a strength previews it'); time.sleep(8); wait_overlays(0, 'and goes back by itself')
        go('Preview'); key('LEFT'); press('Turn On Now'); wait_overlays(1, 'turn on now'); press('Turn Off Now'); wait_overlays(0, 'turn off now')
    if PART in ('all', 'pages'):
        fresh(); time.sleep(1); key('CENTER'); time.sleep(1)
        page('Schedule'); press('Weekdays'); shot('63-tv-week'); go('Pick', 'RIGHT'); key('CENTER'); time.sleep(.7)
        wait_text('Choose a night to change. A night belongs to the evening it starts.', 'pick nights opens')
        key('DOWN'); go('Night'); key('CENTER'); time.sleep(.7); shot('65-tv-night-off')
        wait_text('The TV stays normal this night', 'a night can be switched off')
        press('Gentle Wake-Up'); shot('66-tv-bottom')
        page('Help'); shot('66-tv-help'); key('LEFT'); assert focused() == 'Help', focused(); print('PASS Left goes to the menu')
        press('More Settings'); shot('67-tv-more')
        assert 'Simple View' in focused(), focused(); print('PASS focus stays on the view button')
        page('Picture'); shot('68-tv-picture'); go('−'); key('LEFT')
        assert focused() == 'Picture', focused(); print('PASS also from the + and - rows'); key('RIGHT')
        press('Save Current Look', skip=3); shot('69-tv-look')
        assert 'My look 1' in screen(), 'look not saved'; print('PASS look saved under its own name')
        page('Sound'); shot('70-tv-sound')
    no_crash()
finally:
    sh('cmd alarm set-timezone ' + zone)
