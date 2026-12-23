"""Draws the TV launcher banner and the app icon layers from shapes, so they stay sharp and fill their tiles."""
from pathlib import Path
from PIL import Image, ImageDraw, ImageFilter, ImageFont

ROOT = Path(__file__).resolve().parents[1]
RES = ROOT / 'app/src/main/res'
SCALE = 3  # draw large, then shrink for smooth edges

def moon(size, radius, center, cut=.80, shift=(.42, -.10)):
    """An amber crescent with a soft top-to-bottom gradient."""
    w, h = size
    mask = Image.new('L', size)
    draw = ImageDraw.Draw(mask)
    cx, cy = center
    draw.ellipse((cx - radius, cy - radius, cx + radius, cy + radius), fill=255)
    r = radius * cut
    dx, dy = cx + radius * shift[0], cy + radius * shift[1]
    draw.ellipse((dx - r, dy - r, dx + r, dy + r), fill=0)
    shade = Image.linear_gradient('L').resize((w, int(radius * 2)))
    full = Image.new('L', size, 255)
    full.paste(shade, (0, int(cy - radius)))
    color = Image.composite(Image.new('RGB', size, '#F0861F'), Image.new('RGB', size, '#FFC766'), full)
    color.putalpha(mask)
    return color

def night(size, glow_center, glow_radius):
    """Dark blue with a warm glow behind the moon."""
    base = Image.linear_gradient('L').resize(size)
    image = Image.composite(Image.new('RGB', size, '#0C111B'), Image.new('RGB', size, '#1B2740'), base)
    glow = Image.new('L', size)
    x, y = glow_center
    ImageDraw.Draw(glow).ellipse((x - glow_radius, y - glow_radius, x + glow_radius, y + glow_radius), fill=42)
    glow = glow.filter(ImageFilter.GaussianBlur(glow_radius / 2.2))
    image.paste(Image.new('RGB', size, '#C9762B'), mask=glow)
    return image.convert('RGBA')

def banner():
    w, h = 1280 * SCALE, 720 * SCALE
    center, radius = (258 * SCALE, 360 * SCALE), 186 * SCALE
    image = night((w, h), center, int(radius * 1.15))
    image.alpha_composite(moon((w, h), radius, center))
    font = ImageFont.truetype('C:/Windows/Fonts/seguisb.ttf', 146 * SCALE)
    ImageDraw.Draw(image).text((462 * SCALE, 352 * SCALE), 'LumaNight', font=font, fill='#FFF3E0', anchor='lm')
    return image.convert('RGB').resize((1280, 720), Image.LANCZOS)

def icon(size, moon_share):
    """moon_share: how much of the square the moon's circle covers."""
    s = size * SCALE
    radius = s * moon_share / 2
    center = (s * .5, s * .5)
    return (s, s), radius, (center[0] + radius * .06, center[1])

large = banner()
large.save(ROOT / 'store/graphics/launcher-banner-1280.png', optimize=True)
large.resize((320, 180), Image.LANCZOS).save(RES / 'drawable-xhdpi/tv_banner_release.png', optimize=True)

# Adaptive icon: 432 px canvas, of which launchers show the middle 288.
size, radius, center = icon(432, .44)
back = night(size, center, int(radius * 1.15))
back.convert('RGB').resize((432, 432), Image.LANCZOS).save(RES / 'drawable-nodpi/lumanight_launcher_background.png', optimize=True)
moon(size, radius, center).resize((432, 432), Image.LANCZOS).save(RES / 'drawable-nodpi/lumanight_launcher_foreground.png', optimize=True)
full = back.copy(); full.alpha_composite(moon(size, radius, center))
square = full.crop((72 * SCALE, 72 * SCALE, 360 * SCALE, 360 * SCALE))
square.convert('RGB').resize((512, 512), Image.LANCZOS).save(ROOT / 'store/graphics/app-icon-512.png', optimize=True)
