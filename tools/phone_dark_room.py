"""Dark room mode, using the emulator's light sensor. Usage: python phone_dark_room.py <screenshot-dir> [serial]"""
import time

from phone_lib import *

def light(lux): adb('emu', 'sensor', 'set', 'light', str(lux))

sh('logcat -b crash -c'); light(300)
try:
    fresh()
    tap('Dark room'); time.sleep(2); wait_overlays(0, 'bright room: filter waits')
    top(); shot('34-dark-room-waiting'); note_has('Turns on when the room is dark', 'notification says it waits')
    light(1); time.sleep(3); assert overlays() == 0, 'switched too fast'; print('PASS short darkness ignored')
    time.sleep(4); wait_overlays(1, 'dark room: filter turns on')
    light(300); time.sleep(3); wait_overlays(0, 'bright again: filter turns off')
    light(1); time.sleep(7); wait_overlays(1, 'dark again')
    top(); tap('Night filter is on'); wait_overlays(0, 'switch wins over dark room'); shot('35-dark-room-off-for-now')
    time.sleep(6); wait_overlays(0, 'stays off while still dark')
    light(300); time.sleep(4); light(1); time.sleep(7); wait_overlays(1, 'follows the light again after it was bright')
    light(300); time.sleep(3); tap('Sunset to sunrise'); time.sleep(1.5); shot('36-sunset')
    tap('Off'); top()
    if overlays(): tap('Night filter is on')
    wait_overlays(0, 'all off')
finally:
    light(300)
no_crash()
