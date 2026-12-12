# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
import sys
from PIL import Image
art, figs, out = sys.argv[1], sys.argv[2], sys.argv[3]; ns = sys.argv[4:]
im = Image.new('RGB', (len(ns) * 230, 470), (70, 70, 70))
for i, n in enumerate(ns):
    a = Image.open('%s/%s.png' % (art, n)).convert('RGBA'); a = a.resize((220, int(220 * a.height / a.width)), Image.LANCZOS); im.paste(a, (i * 230, 0), a)
    o = Image.open('%s/fig_%s.png' % (figs, n)); sc = 220 / max(o.size); o = o.resize((int(o.width * sc), int(o.height * sc)), Image.LANCZOS); im.paste(o, (i * 230, 240), o)
im.save(out)
