# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
"""Build the module's art folder from the v4.3.34 CCA module (GMT's art, used under GMT's VASSAL permission).

python3 -I tools/build_art.py <v4 module unpacked dir> <out dir (art/)>

Every file is copied as it is (no resizing or re-encoding). art/ is git-ignored: GMT's art is never stored in git.
"""
import os, re, shutil, sys

src, out = sys.argv[1], sys.argv[2]
images, sounds = os.path.join(src, 'images'), os.path.join(src, 'sounds')
here = os.path.dirname(os.path.abspath(__file__))
scen = os.path.join(here, '..', 'engine', 'src', 'ccaue', 'scenarios')
os.makedirs(out, exist_ok=True)

want = set()
want |= {'cca_map_hq.jpg', 'cca_epicmap_hq.jpg'}   # no 'box cover.JPG': the About image is ue_tile.png (below)
# terrain tiles
want |= {'hill.png', 'woods.png', 'broken ground.png', 'marsh.png', 'water.png', 'camp.png', 'buildings.png', 'laager.png', 'baggage.png',
         'bridge01-trasp.png', 'bridge02-trasp.png', 'Rampart Inner.png', 'rampart.png', 'rampart_corner.png'}
# dice faces, markers, reference sheets
want |= {'light.png', 'medium.png', 'heavy.png', 'leader.png', 'banner.png', 'sword.png', 'marker-NoRanged-circle.png', 'marker-bow-circle.png',
         'cca_refsheet1.jpg', 'cca_refsheet2.jpg', 'Terrain Chart.jpg', 'exp1ref1.jpg', 'exp1ref2.jpg', 'exp1ref3.jpg',
         'CCA Exp2 ref1.jpg', 'CCA Exp2 ref2.jpg', 'CCA Exp4 ref1.jpg', 'CCA Exp4 ref2.jpg', 'CCA_exp6_ref01.jpg', 'CCA_exp6_ref02.jpg',
         'CCA Foot.png', 'CCA Mounted.png'}   # the comprehensive unit sheets (v4.4.0; Mark, 16 Nov 2026)
# Command cards (base deck) and the Victory Banner blocks
for f in os.listdir(images):
    if f.endswith('.gif') and not f.startswith(('epic_', 'icn_', 'Card Count', 'CCAcard', 'draw3', 'banner_space')): want.add(f)
    if f.startswith('epic_card_') and f.endswith('.gif'): want.add(f)   # the Epic Ancients II deck
    if re.search(r'banner\.png$', f): want.add(f)
# everything the scenarios draw: unit and leader stickers, river, coast, wall and rampart tiles
for f in os.listdir(scen):
    if not f.endswith('.txt') or f.endswith('.notes.txt'): continue
    for line in open(os.path.join(scen, f), encoding='utf-8'):
        if line.startswith(('unit:', 'leader:')):
            for a in re.findall(r'\bart=(\S+)', line): want.add(a + '.png')
        m = re.match(r'(river|tile):\s+\S+\s+(\S+)', line)
        if m:
            n = m.group(2)
            want.add(n + '.png' if os.path.exists(os.path.join(images, n + '.png')) else n.replace('_', ' ') + '.png')
missing = []
for f in sorted(want):
    p = os.path.join(images, f)
    if os.path.exists(p): shutil.copy2(p, os.path.join(out, f))
    else: missing.append(f)
for f in ('Flip.wav', 'Roll_Dice.wav', 'Shuffle.wav', 'move_foot.wav'):
    shutil.copy2(os.path.join(sounds, f), os.path.join(out, f))
# the battle sounds (Mark, 17 Nov 2026) are not in the v4 module: copy art/snd_*.wav from iCloud CCUE/CCA/src/sounds/
# (made by tools/sounds_real_ancients.py and tools/sounds_ancients.py from the CC0 packs in src/sound-candidates/real/)
# and the leader-loss calls (Mark, 19 Nov 2026): python3 tools/make_leader_sounds.py art (synthesised, no source files)
# then the About and start-up picture: python3 tools/build_about.py art art/about.png (from the box covers, art/box_*.jpg)
# and the Module's square About image (Dock icon, VASSAL's About, the wizard): python3 tools/build_ue_tile.py art/box_base.jpg art/ue_tile.png
print('%d files in %s' % (len(os.listdir(out)), out))
if missing: print('missing:', missing)
