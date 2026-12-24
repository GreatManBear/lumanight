"""GitHub edition: device controls. A made-up backlight setting stands in for a real TV's. Set LUMA_PKG=com.lumanight.tv.plus.
Part tv = settings, sound = Night Sound in another app (needs the normal edition installed too).
Usage: python plus_device.py <screenshot-dir> <serial> [tv]"""
from tv_lib import *
TV = 'tv' in sys.argv[3:]
get = lambda k: sh(f'settings get global {k}').strip()
def until(k, ok, label):
    for _ in range(20):
        if ok(get(k)): print('PASS', label, get(k), flush=True); return
        time.sleep(.5)
    shot('FAIL'); raise AssertionError(f'{label}: {k}={get(k)}')
zone = afternoon(); sh('logcat -b crash -c')
try:
    if 'sound' in sys.argv[3:]:
        for p in ('WRITE_SECURE_SETTINGS', 'DUMP'): sh(f'pm grant {PKG} android.permission.{p}')
        fresh(); time.sleep(1); key('DOWN', 2); key('LEFT'); press('Turn On Now'); wait_overlays(1, 'Plus is on')
        sh('pm clear com.lumanight.tv; am start -n com.lumanight.tv/.MainActivity'); time.sleep(3)
        page('Sound'); go('Play the Demo'); key('CENTER'); time.sleep(6)
        dump = sh('dumpsys audio'); me = sh(f'pm list packages -U {PKG}').split('uid:')[1].split()[0]
        print([l.strip()[:230] for l in dump.splitlines() if 'state:started' in l])
        time.sleep(18); effects = sh('dumpsys media.audio_flinger'); (OUT / 'flinger.txt').write_text(effects, encoding='utf8'); print('uid', me)
        sys.exit()
    sh('settings put global picture_backlight 80; settings put global picture_contrast 50')
    for p in ('WRITE_SECURE_SETTINGS', 'DUMP'): sh(f'pm revoke {PKG} android.permission.{p}')
    fresh(); time.sleep(1)
    if TV: page('Device'); time.sleep(.5)
    else: tap('More settings'); [sh('input swipe 540 1900 540 700 200') for _ in range(4)]; time.sleep(1)
    shot('95-locked'); assert 'pm grant' in screen(), 'no command shown'; print('PASS shows the command while locked')
    sh(f'for p in WRITE_SECURE_SETTINGS DUMP; do pm grant {PKG} android.permission.$p; done'); time.sleep(3); shot('96-unlocked')
    assert 'pm grant' not in screen(), 'did not unlock'; print('PASS unlocks by itself')
    if TV:
        key('RIGHT'); press('Lower the Backlight'); key('LEFT'); page('Tonight'); key('DOWN', 2); key('LEFT'); press('Turn On Now')
        until('picture_backlight', lambda v: v == '48', 'backlight goes to 60% of normal'); page('Device'); shot('97-night')
        page('Tonight'); key('DOWN', 2); key('LEFT'); press('Turn Off Now'); until('picture_backlight', lambda v: v == '80', 'and back to normal')
        page('Device')
        press('Lower the Backlight'); key('DOWN', 2); key('RIGHT'); key('CENTER'); time.sleep(1); shot('98-edited')
        assert (get('picture_backlight'), get('picture_contrast')) != ('80', '50'), 'nothing edited'; print('PASS picture edited', get('picture_backlight'), get('picture_contrast'))
        press('Undo My Picture'); until('picture_backlight', lambda v: v == '80', 'undone'); until('picture_contrast', lambda v: v == '50', 'undone')
    else:
        tap('Lower the backlight at night'); top(); tap('Night filter')
        until('picture_backlight', lambda v: v == '48', 'backlight goes to 60% of normal')
        sh(f'am kill {PKG}; am crash {PKG}'); time.sleep(3); home_app(); time.sleep(1); print('after a crash:', get('picture_backlight'))
        top(); tap('Night filter'); time.sleep(1)
        if get('picture_backlight') != '80': top(); tap('Night filter')
        until('picture_backlight', lambda v: v == '80', 'normal again, even after a crash')
    if TV: no_crash()
finally:
    sh('settings delete global picture_backlight; settings delete global picture_contrast; cmd alarm set-timezone ' + zone)
