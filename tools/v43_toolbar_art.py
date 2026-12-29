#!/usr/bin/env python3
"""The Classic Vassal toolbar's icons (ccaue.vassal.ClassicToolbar): v4.3's own toolbar icons, taken from the
classic Commands & Colors: Ancients v4.3 module and saved under art/ as v43tb_*.png.

  python3 -I tools/v43_toolbar_art.py <CCAncientsV4-3-34.vmod> art
"""
import sys, zipfile, os

NAMES = {
    "hand_top": "icn_user_silhouette_up_red.png", "hand_bottom": "icn_user_silhouette_down_gray.png",
    "draw1": "icn_hourglassHand.png", "combat": "CCAcombatIcon.png",
    "notes": "script_yellow.png", "charts": "icn_clipboard_invoice.png", "manifest": "Card deck.png",
    "palette": "icn_layers_map.png", "options": "icn_bricks.png",
    "lost": "icn_unit_block_lost.png", "clocks": "nap clocks button.png",
}
for n in range(1, 8): NAMES["dice%d" % n] = "icn_dice_%d.png" % n

def main(vmod, out):
    os.makedirs(out, exist_ok=True)
    with zipfile.ZipFile(vmod) as z:
        for k, src in NAMES.items():
            data = z.read("images/" + src)
            with open(os.path.join(out, "v43tb_%s.png" % k), "wb") as f: f.write(data)
    print("v43tb icons:", len(NAMES))

if __name__ == "__main__":
    if len(sys.argv) != 3: sys.exit(__doc__)
    main(sys.argv[1], sys.argv[2])
