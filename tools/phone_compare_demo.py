"""Phone: picture compare and sound demo. Usage: python phone_compare_demo.py <screenshot-dir> [serial]"""
from phone_lib import *

sh('logcat -b crash -c'); fresh(); tap('Night filter'); wait_overlays(1, 'filter on')
tap('Compare before and after'); wait_overlays(0, 'the real filter steps aside'); shot('90-compare')
w, h = map(int, re.findall(r'(\d+)x(\d+)', sh('wm size'))[-1])
sh(f'input swipe {w//2} {h//2} {w//4} {h//2} 500'); time.sleep(.6); shot('91-dragged')
tap('Strong', 0); time.sleep(1); wait_overlays(0, 'still aside'); shot('92-strong'); tap('Done', 0); wait_overlays(1, 'filter comes back')
tap('More settings'); tap('Play a before and after'); time.sleep(1.5); shot('93-demo'); wait_text('Without', 'demo plays')
tap('Stop', 0); wait_text('Play a before and after', 'and stops'); shot('94-off')
top(); tap('Night filter'); wait_overlays(0, 'off'); no_crash()
