"""Shared helpers for the phone emulator scripts. argv: <screenshot-dir> [serial]"""
import os, re, subprocess, sys, time
from pathlib import Path

ADB = str(Path(os.environ['LOCALAPPDATA']) / 'Android/Sdk/platform-tools/adb.exe')
OUT = Path(sys.argv[1]); OUT.mkdir(parents=True, exist_ok=True)
SERIAL = sys.argv[2] if len(sys.argv) > 2 else 'emulator-5556'
PKG = os.environ.get('LUMA_PKG', 'com.lumanight.tv')  # com.lumanight.tv.plus for the GitHub edition

def adb(*args, binary=False):
    r = subprocess.run([ADB, '-s', SERIAL, *args], capture_output=True, timeout=30)
    return r.stdout if binary else r.stdout.decode('utf-8', 'replace')

def sh(cmd): return adb('shell', cmd)
def shot(name): (OUT / f'{name}.png').write_bytes(adb('exec-out', 'screencap', '-p', binary=True))

def find(text):
    sh('rm -f /sdcard/ui.xml; uiautomator dump /sdcard/ui.xml')
    m = re.search(r'text="%s"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"' % re.escape(text), sh('cat /sdcard/ui.xml'))
    return ((int(m[1]) + int(m[3])) // 2, (int(m[2]) + int(m[4])) // 2) if m else None

def tap(text, scrolls=5):
    for _ in range(scrolls + 1):
        p = find(text)
        if p:
            sh(f'input tap {p[0]} {p[1]}'); time.sleep(1.2); return
        sh('input swipe 540 1500 540 800 250'); time.sleep(.6)
    raise AssertionError(f'not found: {text}')

def overlays():
    # Other apps (e.g. the launcher) own overlays too, so count only ours.
    blocks = sh('dumpsys window windows').split('Window #')
    return sum('ty=APPLICATION_OVERLAY' in b and f'package={PKG} ' in b for b in blocks)

def wait_overlays(n, label):
    for _ in range(12):
        if overlays() == n: print('PASS', label, flush=True); return
        time.sleep(.4)
    shot('FAIL'); raise AssertionError(f'{label}: expected {n} overlays, got {overlays()}')

def home_app(): sh(f'am start -W -n {PKG}/com.lumanight.tv.MainActivity'); time.sleep(2)  # -W waits until it is on screen

def top():
    for _ in range(6): sh('input swipe 540 700 540 2000 120')
    time.sleep(.5)

def wait_text(text, label, tries=12):
    for _ in range(tries):
        if find(text): print('PASS', label, flush=True); return
        time.sleep(.4)
    shot('FAIL'); raise AssertionError(f'{label}: "{text}" not on screen')

def tab(name): tap(name, 0)  # Tonight, Sleep or Settings, always at its top

def no_prompt(label):
    """Nothing may ever ask for a permission on its own."""
    focus = sh('dumpsys activity activities | grep -E "ResumedActivity|mCurrentFocus"')
    assert 'permission' not in focus.lower(), f'{label}: {focus}'; print('PASS', label, flush=True)

def allow():
    sh(f'appops set {PKG} SYSTEM_ALERT_WINDOW allow')

def fresh():
    """Wipes only this app's data on the emulator, so every run starts from first-install defaults."""
    sh(f'pm clear {PKG}'); allow(); home_app()

def afternoon():
    """Moves the emulator to a time zone where it is about 2 PM, so a schedule waits. Returns the old zone to put back."""
    zone = sh('getprop persist.sys.timezone').strip(); offset = 14 - int(sh('date -u +%H'))
    sh('cmd alarm set-timezone ' + ('Etc/GMT%+d' % -offset if offset else 'Etc/GMT')); time.sleep(1)
    return zone

def no_crash():
    crash = sh('logcat -d -b crash'); assert PKG not in crash, crash[:2000]
    print('PASS no crashes')
