#!/usr/bin/env python3
"""Build the README images from phone screenshots.

Usage: python tools/make_readme_images.py <screenshot_dir>
Expects 1200x2670 captures named home.png, apps.png, check.png, features.png, device.png, light.png
(adb exec-out screencap -p > home.png). Needs Pillow, fonttools and brotli.
Writes docs/images/*.png.
"""
import io, math, os, sys
from fontTools.ttLib import TTFont
from PIL import Image, ImageChops, ImageDraw, ImageFilter, ImageFont

SRC = sys.argv[1]
ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
OUT = os.path.join(ROOT, 'docs', 'images')
VIOLET, BLUE, TEAL = (99, 102, 241), (56, 189, 248), (45, 212, 191)


def font(weight, size):
    f = TTFont(os.path.join(ROOT, 'web', 'assets', f'manrope-{weight}.woff2'))
    f.flavor = None
    b = io.BytesIO()
    f.save(b)
    b.seek(0)
    return ImageFont.truetype(b, size)


def phone(name, width):
    im = Image.open(os.path.join(SRC, name + '.png')).convert('RGB')
    w, h = im.size
    im = im.crop((0, int(h * 0.045), w, h - int(h * 0.024)))   # no status bar, no gesture bar
    im = im.resize((width, int(im.height * width / w)), Image.LANCZOS)
    pad = max(4, width // 45)
    r = int(width * 0.10)
    out = Image.new('RGBA', (im.width + 2 * pad, im.height + 2 * pad), (0, 0, 0, 0))
    d = ImageDraw.Draw(out)
    d.rounded_rectangle((0, 0, out.width - 1, out.height - 1), r + pad, fill=(30, 38, 54, 255), outline=(92, 106, 134, 255), width=max(1, width // 200))
    mask = Image.new('L', im.size, 0)
    ImageDraw.Draw(mask).rounded_rectangle((0, 0, im.width - 1, im.height - 1), r, fill=255)
    out.paste(im, (pad, pad), mask)
    return out


def mix(a, b, t):
    return tuple(round(x + (y - x) * t) for x, y in zip(a, b))


def banner(W=2400, H=1200):
    im = Image.new('RGB', (W, H), (6, 9, 18))
    for x, y, r, c in ((.10, .1, .42, (22, 58, 140)), (.92, .85, .45, (64, 44, 160)), (.66, .2, .36, (14, 92, 104))):
        g = Image.new('RGB', (W // 8, H // 8))
        ImageDraw.Draw(g).ellipse([v / 8 for v in (x * W - r * W * .6, y * H - r * W * .6, x * W + r * W * .6, y * H + r * W * .6)], fill=c)
        im = ImageChops.screen(im, g.filter(ImageFilter.GaussianBlur(W / 8 * .11)).resize((W, H), Image.BICUBIC))
    d = ImageDraw.Draw(im)
    cx, cy, R = 1640, 600, 545   # the icon's 48 frame ticks
    for i in range(48):
        a, t = -math.pi / 2 + (i + 9) * 2 * math.pi / 48, 1 - (47 - i) / 36
        c = (30, 38, 58) if t < 0 else mix((14, 18, 32), mix(VIOLET, BLUE, t * 2) if t < .5 else mix(BLUE, TEAL, t * 2 - 1), .3 + .7 * t)
        d.line([(cx + k * math.cos(a), cy + k * math.sin(a)) for k in (R - 62, R)], fill=c, width=17)
    for name, w, x in (('apps', 370, 1268), ('light', 370, 2012), ('home', 450, 1640)):
        p = phone(name, w)
        sh = Image.new('RGBA', (W, H), (0, 0, 0, 0))
        at = (x - p.width // 2, cy - p.height // 2)
        sh.paste((0, 0, 0, 200), (at[0], at[1] + 24), p.getchannel('A'))
        im.paste(sh.filter(ImageFilter.GaussianBlur(30)), (0, 0), sh.filter(ImageFilter.GaussianBlur(30)))
        im.paste(p, at, p)
    d = ImageDraw.Draw(im)
    big = font(800, 138)
    d.text((110, 360), 'Your games,', font=big, fill=(244, 247, 253))
    d.text((110, 510), 'at ', font=big, fill=(244, 247, 253))
    x, s = 110 + round(d.textlength('at ', font=big)), '120 Hz.'
    m = Image.new('L', (W, H), 0)
    ImageDraw.Draw(m).text((x, 510), s, font=big, fill=255)
    w = round(d.textlength(s, font=big))
    g = Image.new('RGB', (w, 1))
    for i in range(w):
        g.putpixel((i, 0), mix((76, 195, 255), (139, 123, 255), i / w))
    im.paste(g.resize((w, H)), (x, 0), m.crop((x, 0, x + w, H)))
    d.text((114, 715), 'Xiaomi, Redmi and POCO. No root. No PC.', font=font(500, 43), fill=(160, 174, 204))
    im.resize((W * 2 // 3, H * 2 // 3), Image.LANCZOS).save(os.path.join(OUT, 'banner.png'), optimize=True)


for n in ('home', 'apps', 'check', 'features', 'device', 'light'):
    phone(n, 392).save(os.path.join(OUT, n + '.png'), optimize=True)
banner()
print({f: os.path.getsize(os.path.join(OUT, f)) // 1024 for f in sorted(os.listdir(OUT))})
