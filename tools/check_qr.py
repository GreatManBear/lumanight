"""Reads the QR codes the unit test wrote with OpenCV, to prove a phone camera can."""
from pathlib import Path
import cv2, numpy as np
files = sorted((Path(__file__).resolve().parents[1] / 'app/build/qr').glob('*.txt'))
assert files, 'run the unit tests first'
for f in files:
    text, *rows = f.read_text().split('\n')
    image = np.array([[0 if c == '1' else 255 for c in r] for r in rows], np.uint8)
    image = cv2.resize(np.pad(image, 4, constant_values=255), None, fx=8, fy=8, interpolation=cv2.INTER_NEAREST)
    got = cv2.QRCodeDetector().detectAndDecode(image)[0]
    assert got == text, (text, got)
    print('PASS', got)
