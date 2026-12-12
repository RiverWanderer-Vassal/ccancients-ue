#!/usr/bin/env python3
# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
"""Battle sounds for CCA UE built from real recordings (Mark, 17 Nov 2026: the synthesised clashes, trumpets and shouts
were rejected; "check for other real sounds"). Every source is CC0 from OpenGameArt (no credit required):

  independent_nu_ljudbank-wood_crack_hit_destruction  35 wooden cracks/hits/destructions (Independent.nu)
  independent_nu_ljudbank-hits_and_punches            37 hits/punches (Independent.nu)
  100-CC0-wood-metal-SFX                              100 CC0 metal and wood SFX (rubberduck)
  80-CC0-RPG-SFX_0                                    80 CC0 RPG SFX (rubberduck): blades, metal, stones, wood
  rpg_sound_pack                                      RPG Sound Pack (artisticdude): chainmail, swings, metal
  swoshes                                             Swish - bamboo stick weapon swooshes (Independent.nu)
  swishes                                             Swishes Sound Pack (artisticdude)
  tinysized                                           Fantasy Sound Effects (Tinysized SFX) (Jan Schupke): wood rattle
  yelling_sounds                                      Male Grunt/Yelling sounds (HaelDB; used under its CC0 option)

    python3 tools/sounds_real_ancients.py <samples dir: one folder per pack, mono 44.1 kHz WAVs> <out dir> [CCN's snd_gallop.wav]

The packs are kept in iCloud CCUE/CCA/src/sound-candidates/real/ (not in git). Writes snd_<name>.wav:
  clash_real         foot close combat: shields and bodies colliding, blades and metal, chainmail, the press
  clash_real_yells   the same with men yelling and grunting under it
  arrows_real        an arrow volley: real swooshes as the arrows' flight, landing on wood and ground
  sling_real         slingers: slings whirled (swishes), stones striking shields and stones
  javelins_real      a few javelins: heavy swooshes, thunks into wood
  chariots_real_heavy / chariots_real_light   CCN's gallop with real wooden creaks and rattles
"""
import os, sys, wave, glob
import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
SRC, OUT = sys.argv[1], sys.argv[2]
sys.argv = [sys.argv[0], OUT]   # sounds_ancients reads its out dir from argv
sys.path.insert(0, HERE)
import sounds_ancients as A
from sounds_ancients import SR, lp, hp, bp, env, secs, add, fade, reverb, save, speed

rng = np.random.default_rng(331)   # Gaugamela

def load(path):
    with wave.open(path) as w: x = np.frombuffer(w.readframes(w.getnframes()), np.int16).astype(float) / 32768
    x = x / (np.max(np.abs(x)) + 1e-9)
    loud = np.nonzero(np.abs(x) > 0.02)[0]   # trim silence at both ends
    return x[max(0, loud[0] - 200):loud[-1] + 2000] if len(loud) else x
def pack(name, pattern="*.wav", exclude=()):
    fs = sorted(glob.glob(os.path.join(SRC, name, pattern)))
    return [load(f) for f in fs if not any(e in os.path.basename(f) for e in exclude)]
def pick(lst): return lst[int(rng.integers(len(lst)))]
def vary(x, lo=0.9, hi=1.1): return speed(x, rng.uniform(lo, hi))
def place(buf, x, at, level, far=False):
    if far: x = lp(x, 2500)
    add(buf, x * level, at)

WOOD = pack("independent_nu_ljudbank-wood_crack_hit_destruction", "impactwood*") + pack("100-CC0-wood-metal-SFX", "wood_hit*")
HITS = pack("independent_nu_ljudbank-hits_and_punches")
METAL = pack("100-CC0-wood-metal-SFX", "metal_hit*") + pack("80-CC0-RPG-SFX_0", "blade_*") + pack("80-CC0-RPG-SFX_0", "metal_*")
MAIL = pack("rpg_sound_pack", "chainmail*") + pack("rpg_sound_pack", "armor-light*")
STONE = pack("80-CC0-RPG-SFX_0", "item_stone*")
SWOSH = pack("swoshes"); SWISH = pack("swishes")
SQUEAK = pack("100-CC0-wood-metal-SFX", "wood_squeak*"); RATTLE = pack("tinysized", "chimes-wood-rattle*")
YELLS = pack("yelling_sounds")

def clash(yells=False):
    dur = 2.6; b = secs(dur)
    press = lp(rng.standard_normal(int(dur * SR)), 500) * 0.06   # the shuffle and press of feet under it all
    add(b, press * np.minimum(1, np.arange(len(press)) / (0.15 * SR)), 0)
    for k in range(18): place(b, vary(pick(WOOD)), rng.uniform(0, dur - 0.3), rng.uniform(0.4, 1.0), rng.random() < 0.4)
    for k in range(10): place(b, vary(pick(HITS)), rng.uniform(0, dur - 0.3), rng.uniform(0.3, 0.7), rng.random() < 0.5)
    for k in range(9): place(b, vary(pick(METAL), 0.85, 1.05), rng.uniform(0.05, dur - 0.4), rng.uniform(0.2, 0.55), rng.random() < 0.5)
    for k in range(4): place(b, vary(pick(MAIL)), rng.uniform(0, dur - 0.5), rng.uniform(0.15, 0.3), True)
    if yells:
        for k in range(7): place(b, vary(pick(YELLS), 0.92, 1.06), rng.uniform(0, dur - 0.6), rng.uniform(0.15, 0.4), rng.random() < 0.6)
    return fade(reverb(b, 0.22), 0.01, 0.4)

SHORT_SWOOSH = [x for x in SWOSH + SWISH if len(x) < 0.6 * SR]   # single swings only: the long takes are several, and some end in a hit
def thunk(near):
    """An arrow striking: a short, dull thunk (a shield's hide or wood, or earth), never a crash (Mark, 18 Nov 2026:
    "still ending with a crash that is very unrealistic"; the 'wood cracks' samples are wood breaking)."""
    t = A.strike_wood(1.0) if rng.random() < 0.6 else A.strike_ground(1.0)
    return lp(t, 1400 if near else 900)
def arrows(dense=False):
    """Loosed in uneven waves; each arrow a single real swoosh (sped up, the near ones louder and brighter, the far ones
    dull), most landing as a soft thunk when its flight ends; the volley fades out with the last of them."""
    dur = 3.0; b = secs(dur)
    waves = [0.0, rng.uniform(0.18, 0.3)] + ([rng.uniform(0.45, 0.6)] if dense else [])
    for k in range(36 if dense else 20):
        loose = waves[int(rng.integers(len(waves)))] + abs(rng.normal(0, 0.08))
        near = rng.random() < 0.18
        s_ = speed(pick(SHORT_SWOOSH), rng.uniform(1.1, 1.4) if near else rng.uniform(0.6, 0.85))   # the far ones longer and lower
        fl = len(s_) / SR
        place(b, s_, loose, rng.uniform(0.6, 1.0) if near else rng.uniform(0.08, 0.3), not near)
        if rng.random() < 0.6:
            land = loose + fl * rng.uniform(1.0, 1.6) + 0.12
            add(b, thunk(near) * rng.uniform(0.18, 0.4) * (1.3 if near else 1), land)
    return fade(reverb(b, 0.2), 0.005, 0.8)

def sling():
    dur = 2.6; b = secs(dur)
    for k in range(7):   # slings whirled: a short swish repeated quickly
        sw = speed(pick(SWISH), rng.uniform(1.3, 1.6)); at = rng.uniform(0, 0.15); lvl = rng.uniform(0.12, 0.3)
        for r in range(4): place(b, sw, at + r * rng.uniform(0.17, 0.21), lvl, True)
    for k in range(14):
        at = 1.0 + rng.uniform(0, 0.6)
        r = rng.random()
        place(b, vary(pick(STONE) if r < 0.5 else pick(WOOD)), at, rng.uniform(0.3, 0.9), rng.random() < 0.4)
    return fade(reverb(b, 0.22), 0.01, 0.4)

def javelins():
    dur = 2.4; b = secs(dur)
    for k in range(5):
        at = rng.uniform(0, 0.35); s = speed(pick(SWOSH), rng.uniform(0.7, 0.85))
        place(b, s, at, rng.uniform(0.5, 0.9))
        place(b, vary(pick(WOOD), 0.85, 0.95), at + len(s) / SR + rng.uniform(0.05, 0.15), rng.uniform(0.7, 1.0))
    return fade(reverb(b, 0.25), 0.01, 0.5)

def chariots(gallop_wav, light=False):
    """CCN's strides (heavy slower and deeper, light quicker and higher) with the synthesised wheel rumble kept subtle and
    real wooden creaks and rattles on top."""
    base = A.chariots(gallop_wav, light)
    n = len(base); extra = np.zeros(n)
    for k in range(3 if light else 4): place(extra, vary(pick(SQUEAK), 1.1 if light else 0.8, 1.3 if light else 0.95), rng.uniform(0.1, n / SR - 0.6), rng.uniform(0.15, 0.3))
    for k in range(3): place(extra, vary(pick(RATTLE), 1.2 if light else 0.75, 1.4 if light else 0.9), rng.uniform(0, n / SR - 0.8), rng.uniform(0.15, 0.3), not light)
    return fade(base / (np.max(np.abs(base)) + 1e-9) + extra, 0.1, 0.35)

MUD = pack("tinysized", "mud-steps*")

def elephant_charge(trumpet_wav, gallop_wav, real_feet=True):
    """Elephants charging (Mark, 17 Nov 2026: "elephants freesounds with heavy animal charging"): CCN's real gallop
    slowed right down (each hoof a deep, heavy thud) as the beasts' stride, quicker than their walk; under it the
    synthesised sub-bass footfalls for weight and a ground rumble; real heavy steps (mud steps and body hits, slowed)
    for the near beasts; over it the Freesound trumpets (craigsmith, CC0), overlapping and not prominent."""
    dur = 3.4; b = secs(dur)
    with wave.open(gallop_wav) as w: g = np.frombuffer(w.readframes(w.getnframes()), np.int16).astype(float) / 32768
    for k in range(3):   # three layers of slowed gallop, offset: a herd of heavy strides
        gs = lp(speed(g, rng.uniform(0.5, 0.6)), 900); gs = gs / (np.max(np.abs(gs)) + 1e-9)
        st = rng.uniform(0, 0.4)
        add(b, gs[:int((dur - st) * SR)] * rng.uniform(0.5, 0.8), st)
    feet = secs(dur)
    for beast in range(8):   # deep footfalls at a charge: quicker than the walk
        dist = rng.uniform(0.3, 1.0); at = rng.uniform(0, 0.5); stride = rng.uniform(0.5, 0.62)
        while at < dur - 0.4:
            add(feet, A.elephant_foot(rng.uniform(0.8, 1.0) * dist), at); add(feet, A.elephant_foot(rng.uniform(0.6, 0.8) * dist), at + stride * 0.45)
            at += stride
    b = b / (np.max(np.abs(b)) + 1e-9) + feet / (np.max(np.abs(feet)) + 1e-9) * 0.8
    if real_feet:
        near = secs(dur)
        for k in range(14): add(near, lp(speed(pick(MUD + HITS), rng.uniform(0.45, 0.6)), 1200) * rng.uniform(0.4, 0.9), rng.uniform(0, dur - 0.5))
        b = b + near / (np.max(np.abs(near)) + 1e-9) * 0.5
    rumble = lp(rng.standard_normal(len(b)), 70) * np.minimum(1, np.arange(len(b)) / (0.4 * SR))
    b = b + rumble / (np.max(np.abs(rumble)) + 1e-9) * 0.35
    calls = A.load_calls(trumpet_wav); tr = secs(dur)
    for k in range(5):
        c = speed(pick(calls), rng.uniform(0.9, 1.1))
        if len(c) > 1.6 * SR: st = int(rng.uniform(0, len(c) - 1.6 * SR)); c = fade(c[st:st + int(1.6 * SR)], 0.03, 0.3)
        dist = rng.uniform(0.35, 0.9)
        if dist < 0.6: c = lp(c, 2500)
        add(tr, c * dist, rng.uniform(0.1, dur - 1.2))
    b = b / (np.max(np.abs(b)) + 1e-9) + reverb(tr, 0.3) / (np.max(np.abs(tr)) + 1e-9) * 0.35
    return fade(reverb(np.tanh(b * 1.2), 0.15), 0.05, 0.6)

def charge_into(approach, yells=True, crash=0):
    """A mounted unit charging into the line (Mark, 17 Nov 2026: "cav = horse sounds for movement - add clash sound
    (real) for melee"): the approach (gallop or chariots), fading as the clash comes in over it; crash adds that many real
    wooden cracks at the moment of impact (chariots striking shields)."""
    a = approach / (np.max(np.abs(approach)) + 1e-9)
    c = clash(yells); c = c / (np.max(np.abs(c)) + 1e-9)
    hit = int(0.7 * SR); n = max(len(a), hit + len(c)); b = np.zeros(n)
    t = np.arange(len(a)) / SR; a = a * np.clip(1 - (t - 0.7) / 0.9, 0.25, 1)   # the hooves carry on, quieter, under the fight
    b[:len(a)] += a * 0.85; b[hit:hit + len(c)] += c
    cracks = pack("independent_nu_ljudbank-wood_crack_hit_destruction", "crack*")
    for k in range(crash): add(b, vary(pick(cracks), 0.85, 1.0) * rng.uniform(0.5, 0.9), 0.62 + rng.uniform(0, 0.25))
    return fade(b, 0.05, 0.5)

save('clash_real', clash(False)); save('clash_real_yells', clash(True))
save('arrows_real', arrows(False)); save('arrows_real_dense', arrows(True))
save('sling_real', sling()); save('javelins_real', javelins())
if len(sys.argv) > 2 or os.path.exists(os.path.join(SRC, 'snd_gallop.wav')):
    g = os.path.join(SRC, 'snd_gallop.wav')
    save('chariots_real_heavy', chariots(g, False)); save('chariots_real_light', chariots(g, True))
    with wave.open(g) as w: gal = np.frombuffer(w.readframes(w.getnframes()), np.int16).astype(float) / 32768
    save('cav_melee', charge_into(gal, True))
    save('chariot_melee_heavy', charge_into(chariots(g, False), True, 3)); save('chariot_melee_light', charge_into(chariots(g, True), True, 2))
trumpet = os.path.join(SRC, 'elephant_trumpeting.wav')
if os.path.exists(trumpet):
    g = os.path.join(SRC, 'snd_gallop.wav')
    save('elephants_charge_a', elephant_charge(trumpet, g, False)); save('elephants_charge_b', elephant_charge(trumpet, g, True))

# ---- ranged fire by its effect (Mark, 18 Nov 2026: "don't make a crash sound unless there's a hit. If it's 1 hit on a
# 4 block unit or a retreat only, make it a softer sound"): each missile sound in two more versions, made after the
# others so they are unchanged. _miss: the flight and nothing striking home (a few dull earth thuds at most); _soft: a
# few soft strikes, quieter. The full versions above are kept for real hits.
def arrows_level(level):
    dur = 3.0; b = secs(dur); waves = [0.0, rng.uniform(0.18, 0.3)]
    for k in range(20):
        loose = waves[int(rng.integers(len(waves)))] + abs(rng.normal(0, 0.08)); near = rng.random() < 0.18
        s_ = speed(pick(SHORT_SWOOSH), rng.uniform(1.1, 1.4) if near else rng.uniform(0.6, 0.85)); fl = len(s_) / SR
        place(b, s_, loose, rng.uniform(0.6, 1.0) if near else rng.uniform(0.08, 0.3), not near)
        land = loose + fl * rng.uniform(1.0, 1.6) + 0.12
        if level == 'miss' and rng.random() < 0.25: add(b, lp(A.strike_ground(1.0), 700) * rng.uniform(0.06, 0.14), land)
        if level == 'soft' and rng.random() < 0.3: add(b, thunk(False) * rng.uniform(0.12, 0.25), land)
    return fade(reverb(b, 0.2), 0.005, 0.8)
def sling_level(level):
    dur = 2.2; b = secs(dur)
    for k in range(7):
        sw = speed(pick(SWISH), rng.uniform(1.3, 1.6)); at = rng.uniform(0, 0.15); lvl = rng.uniform(0.12, 0.3)
        for r in range(4): place(b, sw, at + r * rng.uniform(0.17, 0.21), lvl, True)
    for k in range(6 if level == 'miss' else 8):
        at = 1.0 + rng.uniform(0, 0.6)
        if level == 'miss': add(b, lp(A.strike_ground(1.0), 800) * rng.uniform(0.08, 0.18), at)   # stones into the earth
        else: place(b, vary(pick(STONE)), at, rng.uniform(0.15, 0.35), True)                      # a few striking, dull
    return fade(reverb(b, 0.22), 0.01, 0.4)
def javelins_level(level):
    dur = 2.0; b = secs(dur)
    for k in range(5):
        at = rng.uniform(0, 0.35); s_ = speed(pick(SWOSH), rng.uniform(0.7, 0.85)); place(b, s_, at, rng.uniform(0.5, 0.9))
        land = at + len(s_) / SR + rng.uniform(0.05, 0.15)
        if level == 'miss': add(b, lp(A.strike_ground(1.0), 700) * rng.uniform(0.1, 0.2), land)   # into the ground
        elif k < 3: add(b, thunk(False) * rng.uniform(0.25, 0.4), land)                           # into a shield, dull
    return fade(reverb(b, 0.25), 0.01, 0.5)
def machine_level(level):
    b = secs(2.6)
    n = int(0.35 * SR); t = np.arange(n) / SR
    thump = (np.sin(2 * np.pi * 55 * t) * env(n, 0.002, 0.09) + lp(rng.standard_normal(n), 300) * env(n, 0.001, 0.05))
    creak = bp(rng.standard_normal(int(0.4 * SR)), 300, 900) * (0.5 + 0.5 * np.sin(2 * np.pi * 22 * np.arange(int(0.4 * SR)) / SR)) * 0.15
    add(b, creak, 0.0); add(b, thump, 0.35); add(b, A.whoosh(1.1, 250, 1300, 0.9), 0.4)
    n2 = int(0.5 * SR); t2 = np.arange(n2) / SR
    impact = lp(rng.standard_normal(n2), 250) * env(n2, 0.001, 0.12) + np.sin(2 * np.pi * 48 * t2) * env(n2, 0.002, 0.15)
    add(b, impact * (0.35 if level == 'miss' else 0.7), 1.45)   # the stone into the earth: dull, no cracking
    if level == 'soft':
        for k in range(2): add(b, A.stone_crack(rng.uniform(0.1, 0.2)), 1.5 + rng.uniform(0, 0.3))
    return fade(reverb(b, 0.38), 0.005, 0.6)
for lv, gain in (('miss', 0.45), ('soft', 0.6)):
    save('arrows_' + lv, arrows_level(lv), gain); save('sling_' + lv, sling_level(lv), gain)
    save('javelins_' + lv, javelins_level(lv), gain); save('machine_' + lv, machine_level(lv), gain)
print('written to', OUT)
