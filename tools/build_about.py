# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
"""The About and start-up picture (art/about.png), as CCN UE's (Mark, 17 Nov 2026, cc-ue-issues #23: "missing the
fanfold display of the cca series box covers (style used in CCN)"): the base game box in front with the five expansion
boxes fanned out behind it, the title, and the credit lines. The version is not in the picture (the screens show it).
    python3 tools/build_about.py <art dir> <out.png>
<art dir> holds box_base.jpg, box_exp1.jpg, box_exp23.jpg, box_exp4.jpg, box_exp5.jpg and box_exp6.jpg (the box covers,
GMT Games; art is git-ignored)."""
import sys, os, math
from PIL import Image, ImageDraw, ImageFont, ImageFilter
import numpy as np

src, out = sys.argv[1], sys.argv[2]
W, H = 900, 600
NAVY, NAVY2, GOLD, CREAM = (16, 28, 64), (38, 58, 112), (217, 165, 32), (246, 236, 214)

px = np.zeros((H, W, 3), float)
for c in range(3): px[..., c] = np.linspace(NAVY2[c], NAVY[c], H)[:, None]
yy, xx = np.mgrid[0:H, 0:W]
px = np.clip(px + (np.exp(-(((xx - W / 2) / 360.0) ** 2 + ((yy - 190) / 220.0) ** 2)) * 38)[..., None], 0, 255)
bg = Image.fromarray(px.astype(np.uint8)).convert('RGBA')

def box(name, h):
    im = Image.open(os.path.join(src, name)).convert('RGBA')
    im = im.resize((round(im.width * h / im.height), h), Image.LANCZOS)
    ImageDraw.Draw(im).rectangle((0, 0, im.width - 1, im.height - 1), outline=(0, 0, 0, 160), width=1)
    return im

def place(canvas, im, cx, cy, angle):
    r = im.rotate(-angle, resample=Image.BICUBIC, expand=True)
    sh = Image.new('RGBA', r.size, (0, 0, 0, 0)); sh.putalpha(r.split()[3].point(lambda v: int(v * 0.55))); sh = sh.filter(ImageFilter.GaussianBlur(7))
    canvas.alpha_composite(sh, (int(cx - r.width / 2 + 6), int(cy - r.height / 2 + 9)))
    canvas.alpha_composite(r, (int(cx - r.width / 2), int(cy - r.height / 2)))

# the fan: the expansions in order, left to right, pivoting below the base box like a hand of cards
fan = Image.new('RGBA', (W, H), (0, 0, 0, 0))
pivot, rad = (W / 2, 440), 318
names = ['box_exp1.jpg', 'box_exp23.jpg', 'box_exp4.jpg', 'box_exp5.jpg', 'box_exp6.jpg']
angles = [-48, -24, 0, 24, 48]
for i in sorted(range(len(names)), key=lambda i: -abs(angles[i])):   # outermost first, so nearer boxes overlap them
    a = angles[i]
    place(fan, box(names[i], 206), pivot[0] + rad * math.sin(math.radians(a)), pivot[1] - rad * math.cos(math.radians(a)), a)
fa = np.array(fan); ramp = np.clip((340 - np.arange(H)) / 34.0, 0, 1)
fa[..., 3] = (fa[..., 3] * ramp[:, None]).astype(np.uint8); bg.alpha_composite(Image.fromarray(fa))
place(bg, box('box_base.jpg', 232), W / 2, 210, 0)

d = ImageDraw.Draw(bg)
FONTS = '/usr/share/fonts/truetype/'
def centred(text, y, font, fill, shadow=False):
    w = d.textlength(text, font=font); x = (W - w) / 2
    if shadow: d.text((x + 2, y + 2), text, font=font, fill=(0, 0, 0, 180))
    d.text((x, y), text, font=font, fill=fill)
centred('Commands & Colors: Ancients', 346, ImageFont.truetype(FONTS + 'dejavu/DejaVuSerif-Bold.ttf', 40), CREAM, True)
centred('Ultimate Edition for VASSAL', 402, ImageFont.truetype(FONTS + 'dejavu/DejaVuSerif-Italic.ttf', 24), GOLD)
d.line((250, 442, 650, 442), fill=GOLD + (160,), width=1)
small = ImageFont.truetype(FONTS + 'dejavu/DejaVuSans.ttf', 13)
for k, t in enumerate(['Standard and EPIC battles  ·  base game and expansions 1–6',
                       'Game design: Richard Borg  ·  Published by GMT Games',
                       'Unofficial: not a GMT product, and not endorsed by GMT Games or Richard Borg.',
                       'Game and box art © GMT Games, used with GMT’s permission for VASSAL modules.']):
    centred(t, 454 + k * 21, small, CREAM)
d.rectangle((6, 6, W - 7, H - 7), outline=GOLD, width=2)
bg.convert('RGB').save(out, optimize=True)
print('wrote', out, bg.size)
