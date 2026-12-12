#!/usr/bin/env python3
# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
"""The bow icon of bow-armed units from C&C Medieval's own marker (Mark, 22 Nov 2026: use the original).

  python3 -I tools/build_bow_icon.py <CCMedievalV1_4/images/marker-bow.png> art/bow_icon.png

The CCM v1.4 module's marker-bow.png is 24 x 33 pixels; this enlarges it eight times, smoothly, and sharpens the
edges again so it stays crisp on the reference cards. BoardCanvas.bowIcon sets it in a white disc. The source is kept
in iCloud CCUE/CCA/src/marker-bow.png and /mnt/project-files/cca-art/marker-bow.png (not in the repo).
"""
import sys
from PIL import Image, ImageFilter

src, out = sys.argv[1], sys.argv[2]
im = Image.open(src).convert("RGBA")
k = 8
w, h = im.size
# dark ink on transparent: coverage from alpha and darkness together
px = im.load()
cov = Image.new("L", im.size)
cp = cov.load()
for y in range(h):
    for x in range(w):
        r, g, b, a = px[x, y]
        dark = 255 - (r + g + b) // 3
        cp[x, y] = a * dark // 255
big = cov.resize((w * k, h * k), Image.LANCZOS).filter(ImageFilter.GaussianBlur(k * 0.35))
# a soft threshold: crisp edges with a pixel or two of anti-aliasing
big = big.point(lambda v: 0 if v < 70 else 255 if v > 130 else (v - 70) * 255 // 60)
ink = Image.new("RGBA", big.size, (26, 26, 26, 0))
ink.putalpha(big)
ink.save(out)
print(out, ink.size)
