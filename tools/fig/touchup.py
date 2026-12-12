# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
"""Touch up a figure cut-out against its block sticker (Mark, 29 Nov 2026: sky and sand left between bow and string,
between reins and a horse's head; bows and strings lost).

1. Align: the cut-out is the sticker's picture at 2x (fig_<art>.png, from cutout.py), cropped to the figures.
2. Pockets: pixels of the cut-out close to the sticker's own background at that spot (the sky or sand colour of its
   row, read from the picture's margins) and in a sizeable patch go transparent, with their pale fringe.
3. Lost lines: thin pixels in the sticker clearly darker than its background there (a bow, a string, reins), lying
   where the cut-out has nothing, come back as dark lines, when they join the figures.

python3 -I tools/fig/touchup.py <art dir> <out dir> [names...]
"""
import sys, os
import numpy as np
from PIL import Image
from scipy import ndimage as ndi
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from rect import picture_rect_small
import json
_hp = os.path.join(os.path.dirname(os.path.abspath(__file__)), 'touchup_hints.json')
HINTS = json.load(open(_hp)) if os.path.exists(_hp) else {}


def lum(a): return (3 * a[..., 0] + 6 * a[..., 1] + a[..., 2]) / 10.0


def rowbg(s2, x0, y0, x1, y1):
    """The background colour of each row, from the picture's margins (the sky and sand change with height)."""
    h = s2.shape[0]; m = max(3, int((x1 - x0) * 0.08)); out = np.full((h, 3), np.nan)
    for y in range(y0, y1 + 1):
        seg = np.concatenate([s2[y, x0 + 2:x0 + m], s2[y, x1 - m:x1 - 1]]).astype(float)
        l = lum(seg); ok = l > np.percentile(l, 40)
        if ok.sum() >= 3: out[y] = np.median(seg[ok], 0)
    ys = np.where(~np.isnan(out[:, 0]))[0]
    for c in range(3): out[y0:y1 + 1, c] = np.interp(np.arange(y0, y1 + 1), ys, out[ys, c])
    out[y0:y1 + 1] = ndi.median_filter(out[y0:y1 + 1], size=(7, 1))
    return out


def align(f, s2):
    """Where the cut-out sits on the 2x sticker: the offset that matches best over its opaque pixels."""
    fa = f[..., 3] > 200; fc = f[..., :3].astype(float)
    best = None
    H, W = s2.shape[:2]; h, w = fa.shape
    for dy in range(0, H - h + 1):
        for dx in range(0, W - w + 1):
            d = np.abs(s2[dy:dy + h, dx:dx + w, :3].astype(float) - fc)[fa].mean()
            if best is None or d < best[0]: best = (d, dx, dy)
    return best[1], best[2]


def touchup(art, name, report=None):
    src = np.array(Image.open(os.path.join(art, name + '.png')).convert('RGBA'))
    f = np.array(Image.open(os.path.join(art, 'fig_' + name + '.png')).convert('RGBA'))
    s2 = np.array(Image.fromarray(src).resize((src.shape[1] * 2, src.shape[0] * 2), Image.LANCZOS))
    x0, y0, x1, y1 = [v * 2 for v in picture_rect_small(src)]; x0 += 3; y0 += 3; x1 -= 3; y1 -= 3
    dx, dy = align(f, s2)
    H, W = s2.shape[:2]
    # the cut-out on the sticker's canvas, so lost lines outside its crop can come back
    big = np.zeros((H, W, 4), np.uint8); h, w = f.shape[:2]; big[dy:dy + h, dx:dx + w] = f
    bg = rowbg(s2[..., :3], x0, y0, x1, y1)
    inside = np.zeros((H, W), bool); inside[y0:y1 + 1, x0:x1 + 1] = True
    # the weight symbol's corner is left alone
    sym = np.zeros((H, W), bool); sym[y0:y0 + int((y1 - y0) * 0.3), x0 + int((x1 - x0) * 0.7):x1 + 1] = True
    sc = s2[..., :3].astype(float); bgl = lum(np.nan_to_num(bg))[:, None]
    dbg_s = np.sqrt(((sc - np.nan_to_num(bg)[:, None, :]) ** 2).sum(-1))
    bc = big[..., :3].astype(float)
    dbg_f = np.sqrt(((bc - np.nan_to_num(bg)[:, None, :]) ** 2).sum(-1))
    op = big[..., 3] > 40
    # 2. pockets: split the cut-out into flat patches (bounded by its outlines and colour edges); a patch whose
    #    spot on the sticker is the sticker's own background there is sky or sand left behind, and goes.
    L = lum(bc)
    gy, gx = np.gradient(ndi.gaussian_filter(bc, (0.6, 0.6, 0)), axis=(0, 1))
    grad = np.sqrt((gx ** 2 + gy ** 2).sum(-1))
    flat = op & inside & (L > 120) & (grad < 22)
    lab, n = ndi.label(flat)
    removed = np.zeros((H, W), bool)
    hint = HINTS.get(name, {})
    force = set()
    for x, y in hint.get('clear', []):     # a seed: the sky or sand patch around it, however thin, up to the outlines
        seed = bc[dy + y, dx + x]
        grow = op & inside & (L > 125) & (np.sqrt(((bc - seed) ** 2).sum(-1)) < 45)
        gl, _ = ndi.label(grow)
        if gl[dy + y, dx + x]: removed |= gl == gl[dy + y, dx + x]
    spare = set(lab[dy + y, dx + x] for x, y in hint.get('keep', []))
    if n:
        idx = np.arange(1, n + 1)
        sz = ndi.sum(np.ones_like(lab), lab, idx)
        med = ndi.median(dbg_s, lab, idx)
        for k, z, m in zip(idx, sz, med):
            if k in spare: continue
            if k in force or (z >= 6 and m < 32): removed |= lab == k
        # the patch's soft fringe up to the outlines
        for _ in range(2): removed |= ndi.binary_dilation(removed) & op & ~flat & (L > 110)
    # 3. lost lines: drawn from hints traced off the sticker (a bow's limb, a string), in the cut-out's coordinates
    added = np.zeros((H, W), bool)
    out = big.copy()
    out[removed, 3] = 0
    for x0, y0, x1, y1 in hint.get('erase', []):   # a small sliver of sky in a box: its pale pixels go, the outlines stay
        box = np.zeros((H, W), bool); box[dy + y0:dy + y1 + 1, dx + x0:dx + x1 + 1] = True
        out[box & (L > 110), 3] = 0
    for x0, y0, x1, y1 in hint.get('outline', []):   # a part left without its outline: a dark edge round it, in a box
        box = np.zeros((H, W), bool); box[dy + y0:dy + y1 + 1, dx + x0:dx + x1 + 1] = True
        solid = out[..., 3] > 90; ring = box & solid & ~ndi.binary_erosion(solid)   # its edge pixels become the outline
        out[ring, :3] = (45, 35, 25); out[ring, 3] = 240
    for cp in hint.get('copy', []):   # a part lost on one figure, taken from its twin: {"from": [x0, y0, x1, y1], "to": [x, y]}
        x0, y0, x1, y1 = cp['from']; tx, ty = cp['to']; k = cp.get('scale', 1.0)
        part = Image.fromarray(big[dy + y0:dy + y1, dx + x0:dx + x1])
        if k != 1.0: part = part.resize((max(1, round((x1 - x0) * k)), max(1, round((y1 - y0) * k))), Image.LANCZOS)
        if cp.get('under'):   # laid behind what is there (a quiver behind an arm)
            canvas = Image.new('RGBA', (W, H)); canvas.alpha_composite(part, (dx + tx, dy + ty)); canvas.alpha_composite(Image.fromarray(out)); out[...] = np.array(canvas)
        elif cp.get('over'):   # laid over what is there (a head in front of its shoulders), else it replaces the box
            canvas = Image.fromarray(out); canvas.alpha_composite(part, (dx + tx, dy + ty)); out[...] = np.array(canvas)
        else:
            pa = np.array(part); out[dy + ty:dy + ty + pa.shape[0], dx + tx:dx + tx + pa.shape[1]] = pa
    for ln in hint.get('lines', []):   # each drawn over what is there, in order: an outline first, then its fill
        from PIL import ImageDraw
        S = 4; lay = Image.new('L', (W * S, H * S), 0); d = ImageDraw.Draw(lay)
        pts = [((dx + x + 0.5) * S, (dy + y + 0.5) * S) for x, y in ln['pts']]
        wd = ln.get('w', 2) * S
        d.line(pts, fill=255, width=max(1, int(round(wd))), joint='curve')
        if ln.get('round', True):
            for px, py in pts: d.ellipse([px - wd / 2, py - wd / 2, px + wd / 2, py + wd / 2], fill=255)
        cov = np.array(lay.resize((W, H), Image.LANCZOS)).astype(float) / 255
        col = np.array(ln.get('c', hint.get('colour', (40, 30, 25))), float)
        a0 = out[..., 3:4].astype(float) / 255; c = cov[..., None]
        na = c + a0 * (1 - c)
        out[..., :3] = np.clip(np.where(na > 0, (col * c + out[..., :3] * a0 * (1 - c)) / np.maximum(na, 1e-6), out[..., :3]), 0, 255).astype(np.uint8)
        out[..., 3] = (na[..., 0] * 255 + 0.5).astype(np.uint8)
        added |= cov > 0.5
    # specks left alone after a pocket is cleared go too
    cl, cn = ndi.label(out[..., 3] > 20, structure=np.ones((3, 3)))
    if cn:
        csz = ndi.sum(np.ones_like(cl), cl, np.arange(1, cn + 1))
        out[np.isin(cl, 1 + np.where(csz < 8)[0]), 3] = 0
    ys, xs = np.where(out[..., 3] > 20)
    res = Image.fromarray(out).crop((xs.min(), ys.min(), xs.max() + 1, ys.max() + 1))
    if report is not None: report[name] = (int(removed.sum()), int(added.sum()))
    if os.environ.get('TOUCHUP_DEBUG'):
        dbg = np.array(Image.new('RGBA', (W, H), (90, 90, 90, 255))); m = big[..., 3:4] / 255.0
        dbg[..., :3] = (big[..., :3] * m + dbg[..., :3] * (1 - m)).astype(np.uint8)
        dbg[removed] = (255, 0, 0, 255); dbg[added] = (0, 255, 0, 255)
        Image.fromarray(dbg).resize((W * 3, H * 3), Image.NEAREST).save(os.environ['TOUCHUP_DEBUG'] + '/dbg_' + name + '.png')
        Image.fromarray(s2).resize((W * 3, H * 3), Image.NEAREST).save(os.environ['TOUCHUP_DEBUG'] + '/s2_' + name + '.png')
    return res


def main():
    art, dst = sys.argv[1], sys.argv[2]; os.makedirs(dst, exist_ok=True)
    names = sys.argv[3:] or sorted(n[4:-4] for n in os.listdir(art) if n.startswith('fig_') and n.endswith('.png'))
    rep = {}
    for n in names:
        if not os.path.exists(os.path.join(art, n + '.png')): continue
        touchup(art, n, rep).save(os.path.join(dst, 'fig_' + n + '.png'), optimize=True)
        print(n, 'pocket px', rep[n][0], 'line px', rep[n][1])


if __name__ == '__main__':
    main()
