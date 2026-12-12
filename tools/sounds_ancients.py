#!/usr/bin/env python3
# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
"""Synthesise candidate battle sounds for CCA UE (Mark, 17 Nov 2026: "develop some sounds and let me choose").
No samples: every sound is made here, so it carries no rights. Deterministic (fixed seeds).

    python3 tools/sounds_ancients.py <out dir> [CCN's snd_gallop.wav, for the chariots] [trumpet recordings…]

Writes snd_<name>.wav (44.1 kHz mono 16-bit, as the module's other sounds):
  arrows_a     a volley of arrows: bowstrings, the hiss of the flight, arrows striking shields and ground
  arrows_b     "darken the sky": a denser, longer hiss and a rain of strikes
  sling_a      slingers: the whirl of the slings, the release, stones cracking on shields
  sling_b      a lighter, quicker sling volley
  javelins     a few heavy javelins: whoosh and thunk into wood
  machine      a war machine (bolt thrower / stone thrower): the torsion arm's thump, the flight, the impact
  clash_a      a shield wall meeting: wooden shields thudding, the push, a few clanks
  clash_b      a harder clash: more metal clanks
  chariots_heavy  heavy chariots: CCN's horse strides over a low rumble of wooden wheels
  chariots_light  light and barbarian chariots: lighter, higher wheels
  elephants_move  elephants moving: a heavy, slow thud-thud
"""
import os, sys, wave
import numpy as np
from scipy.signal import butter, lfilter

SR = 44100
OUT = sys.argv[1] if len(sys.argv) > 1 else "."
os.makedirs(OUT, exist_ok=True)
rng = np.random.default_rng(216)   # Cannae

def lp(x, f, o=4): b, a = butter(o, min(f, SR / 2 - 100) / (SR / 2), 'low'); return lfilter(b, a, x)
def hp(x, f, o=2): b, a = butter(o, f / (SR / 2), 'high'); return lfilter(b, a, x)
def bp(x, f1, f2, o=2): b, a = butter(o, [f1 / (SR / 2), min(f2, SR / 2 - 100) / (SR / 2)], 'band'); return lfilter(b, a, x)
def env(n, a, d): t = np.arange(n) / SR; return (1 - np.exp(-t / max(a, 1e-4))) * np.exp(-t / d)
def secs(s): return np.zeros(int(s * SR))
def add(buf, x, at):
    i = int(at * SR)
    if i >= len(buf): return
    j = min(len(buf), i + len(x)); buf[i:j] += x[:j - i]
def fade(x, a=0.02, b=0.3):
    n = len(x); t = np.arange(n) / SR; return x * np.clip(np.minimum(t / a, (n / SR - t) / b), 0, 1)
def reverb(x, decay=0.35, delays=(0.029, 0.043, 0.067, 0.101, 0.149, 0.211)):
    y = x.copy()
    for k, d in enumerate(delays):
        n = int(d * SR); g = decay ** (k + 1); y[n:] += g * lp(x, 2800)[:-n]
    return y
def save(name, x, gain=0.8):
    x = x / (np.max(np.abs(x)) + 1e-9) * gain
    loud = np.nonzero(np.abs(x) > 0.004)[0]   # the silence at the end trimmed, with a short fade
    if len(loud): end = min(len(x), loud[-1] + int(0.08 * SR)); x = x[:end] * np.clip((end - np.arange(end)) / (0.08 * SR), 0, 1)
    with wave.open(os.path.join(OUT, 'snd_' + name + '.wav'), 'wb') as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR); w.writeframes((x * 32767).astype(np.int16).tobytes())

# ---- pieces
def twang(f0=95.0, dur=0.22):
    """A bowstring released: a low plucked thrum with a quick pitch drop and a wooden knock."""
    n = int(dur * SR); t = np.arange(n) / SR
    f = f0 * (1 + 0.25 * np.exp(-t / 0.015))
    ph = 2 * np.pi * np.cumsum(f) / SR
    s = (np.sin(ph) + 0.4 * np.sin(2 * ph) + 0.15 * np.sin(3 * ph)) * env(n, 0.001, 0.05)
    knock = bp(rng.standard_normal(n), 600, 2200) * env(n, 0.0005, 0.012) * 0.6
    return s + knock
def whoosh(dur=0.7, f_lo=900, f_hi=4200, level=1.0):
    """One projectile passing: noise in a few fixed bands, cross-faded so its centre rises to the pass and falls away
    (smooth: no per-block filtering), louder in the middle."""
    n = int(dur * SR); t = np.arange(n) / SR; x = np.clip(t / dur, 0, 1)
    noise = rng.standard_normal(n)
    centres = np.geomspace(f_lo, f_hi, 6)
    want = f_lo * (f_hi / f_lo) ** (1 - np.abs(2 * x - 1))   # where the centre is now
    out = np.zeros(n)
    for c in centres:
        w = np.exp(-(np.log(want / c) / 0.35) ** 2)   # this band's share, by how close the centre is to it
        out += bp(noise, c / 1.35, c * 1.35) * w
    return out * np.sin(np.pi * x) ** 2 * level
def strike_wood(level=1.0):
    n = int(0.12 * SR)
    body = bp(rng.standard_normal(n), 180, 900) * env(n, 0.0005, 0.03)
    tick = hp(rng.standard_normal(n), 2500) * env(n, 0.0003, 0.004) * 0.6
    return (body + tick) * level
def strike_ground(level=1.0):
    n = int(0.08 * SR); return lp(rng.standard_normal(n), 500) * env(n, 0.001, 0.02) * level
def strike_bronze(f0, level=1.0, dur=0.5):
    n = int(dur * SR); t = np.arange(n) / SR; s = np.zeros(n)
    for k, (r, a, d) in enumerate([(1, 1, 0.18), (2.32, 0.6, 0.12), (3.9, 0.45, 0.08), (5.6, 0.3, 0.05), (7.1, 0.2, 0.03)]):
        s += a * np.sin(2 * np.pi * f0 * r * t + rng.uniform(0, 6)) * np.exp(-t / d)
    hit = hp(rng.standard_normal(n), 3000) * env(n, 0.0002, 0.006)
    return (s * 0.6 + hit * 0.8) * level
def clank(level=1.0, bright=1.0):
    """Metal on metal as a sound effect, not a note (Mark, 17 Nov 2026: the rung partials were "musical"): a burst of
    band noise with a very short, rough inharmonic ring (a few ms), plus the knock of the blow."""
    n = int(0.09 * SR); t = np.arange(n) / SR
    burst = bp(rng.standard_normal(n), 1800 * bright, 7500) * env(n, 0.0002, 0.012)
    ring = sum(np.sin(2 * np.pi * rng.uniform(1500, 4500) * t + rng.uniform(0, 6)) for _ in range(9)) / 9 * np.exp(-t / 0.006) * 0.5
    knock = lp(rng.standard_normal(n), 700) * env(n, 0.0005, 0.02) * 0.7
    return (burst + ring + knock) * level
def stone_crack(level=1.0):
    n = int(0.07 * SR); return (bp(rng.standard_normal(n), 900, 5000) * env(n, 0.0002, 0.012) + lp(rng.standard_normal(n), 400) * env(n, 0.001, 0.02) * 0.6) * level
def whirl(dur=1.0, rate=4.5, f=1400):
    """A sling whirled overhead: a pulsing whoosh."""
    n = int(dur * SR); t = np.arange(n) / SR
    am = (0.5 + 0.5 * np.sin(2 * np.pi * rate * t)) ** 3
    return bp(rng.standard_normal(n), f * 0.6, f * 1.6) * am * np.minimum(1, t / 0.3)

# ---- the candidates
def arrows(dense=False):
    """A volley, ragged as a real one (Mark, 17 Nov 2026: "the flight of the arrows is too uniform"): the archers loose
    in two or three uneven waves; each arrow has its own length of flight, pitch and distance (a far, quiet hiss; a few
    near ones passing close and loud, brighter and quicker); each lands when its own flight ends."""
    dur = 3.4 if dense else 2.8
    b = secs(dur)
    waves = [(0.0, 1.0), (rng.uniform(0.18, 0.3), 0.7)] + ([(rng.uniform(0.45, 0.6), 0.5)] if dense else [])
    arrows_n = 70 if dense else 34
    for k in range(arrows_n):
        w0, wl = waves[int(rng.integers(len(waves)))]
        loose = w0 + abs(rng.normal(0, 0.06))
        if rng.random() < 0.5: add(b, twang(rng.uniform(75, 130)) * rng.uniform(0.15, 0.45) * wl, loose)   # not every string heard
        near = rng.random() < (0.12 if dense else 0.15)
        if near:   # a close pass: short, loud, bright, with a quick drop in pitch as it goes by
            fl = rng.uniform(0.3, 0.5); lvl = rng.uniform(1.0, 1.6); lo, hi = rng.uniform(1200, 1800), rng.uniform(5000, 7000)
        else:      # the mass of the volley, further off: longer, quieter, duller, each a little different
            fl = rng.uniform(0.55, 1.15); lvl = rng.uniform(0.04, 0.22) * wl; lo, hi = rng.uniform(500, 1000), rng.uniform(2200, 4200)
        add(b, whoosh(fl, lo, hi, lvl), loose + 0.04)
        land = loose + 0.04 + fl * rng.uniform(0.85, 1.05)
        if rng.random() < 0.8:
            add(b, strike_wood(rng.uniform(0.3, 0.9) * (1.3 if near else 1)) if rng.random() < 0.6 else strike_ground(rng.uniform(0.3, 0.8)), land)
    return fade(reverb(b, 0.3), 0.005, 0.5)
def sling(light=False):
    dur = 2.2 if light else 2.6
    b = secs(dur)
    wd = 0.6 if light else 0.95
    for k in range(6 if light else 9):
        add(b, whirl(wd, rng.uniform(4.0, 5.5) * (1.25 if light else 1), rng.uniform(1100, 1700)) * 0.35, rng.uniform(0, 0.12))
    rel = wd
    for k in range(8 if light else 12):   # the release: a snap of the cord, the stone's short buzz
        at = rel + rng.uniform(0, 0.15)
        n = int(0.03 * SR); add(b, hp(rng.standard_normal(n), 2000) * env(n, 0.0002, 0.006) * 0.6, at)
        add(b, whoosh(rng.uniform(0.25, 0.4), 1500, 6000, 0.35), at)
    land = rel + 0.35
    for k in range(14 if light else 22):
        at = land + rng.uniform(0, 0.55)
        r = rng.random()
        add(b, stone_crack(rng.uniform(0.4, 1.0)) if r < 0.4 else strike_wood(rng.uniform(0.4, 1.0)) if r < 0.85 else strike_ground(rng.uniform(0.4, 0.8)), at)   # no rung metal: it tinkled (Mark, 17 Nov 2026)
    return fade(reverb(b, 0.28), 0.01, 0.4)
def javelins():
    b = secs(2.4)
    for k in range(5):
        at = rng.uniform(0, 0.3)
        n = int(0.06 * SR); add(b, lp(rng.standard_normal(n), 900) * env(n, 0.005, 0.03) * 0.5, at)   # the throw
        add(b, whoosh(rng.uniform(0.7, 0.9), 350, 1800, 0.8), at + 0.05)
        add(b, strike_wood(1.2) + np.concatenate([np.zeros(int(0.01 * SR)), strike_wood(0.6)])[:int(0.12 * SR)], at + 0.85)
    return fade(reverb(b, 0.32), 0.01, 0.5)
def machine():
    b = secs(2.8)
    n = int(0.35 * SR); t = np.arange(n) / SR
    thump = (np.sin(2 * np.pi * 55 * t) * env(n, 0.002, 0.09) + lp(rng.standard_normal(n), 300) * env(n, 0.001, 0.05)) * 1.0
    creak = bp(rng.standard_normal(int(0.4 * SR)), 300, 900) * (0.5 + 0.5 * np.sin(2 * np.pi * 22 * np.arange(int(0.4 * SR)) / SR)) * 0.15
    add(b, creak, 0.0); add(b, thump, 0.35)
    add(b, whoosh(1.1, 250, 1300, 0.9), 0.4)
    n2 = int(0.5 * SR); t2 = np.arange(n2) / SR
    impact = lp(rng.standard_normal(n2), 350) * env(n2, 0.001, 0.12) * 1.3 + np.sin(2 * np.pi * 48 * t2) * env(n2, 0.002, 0.15)
    add(b, impact, 1.45)
    for k in range(8): add(b, stone_crack(rng.uniform(0.2, 0.5)), 1.5 + rng.uniform(0, 0.4))
    return fade(reverb(b, 0.38), 0.005, 0.6)
def clash(hard=False):
    """Two bodies of foot meeting, as an effect (no rung notes): the push and scuffle, wooden shields thudding, and
    metal clanks; hard: more and brighter clanks."""
    dur = 2.4
    b = secs(dur); n = int(dur * SR)
    scuffle = (lp(rng.standard_normal(n), 900) * 0.25 + bp(rng.standard_normal(n), 150, 400) * 0.25) * np.minimum(1, np.arange(n) / (0.12 * SR))
    add(b, scuffle, 0)
    n_wood, n_metal = (12, 18) if hard else (20, 8)
    for k in range(n_wood): at = rng.uniform(0.0, dur - 0.3); add(b, strike_wood(rng.uniform(0.8, 1.6)), at); add(b, strike_ground(rng.uniform(0.3, 0.6)), at)
    for k in range(n_metal): add(b, clank(rng.uniform(0.5, 1.1), 1.2 if hard else 0.9), rng.uniform(0.05, dur - 0.4))
    return fade(reverb(b, 0.25), 0.01, 0.5)
def wooden_wheels(n, light=False):
    """Wooden wheels rolling on hard ground, subtle (Mark, 17 Nov 2026): a low, even rumble with no swell, the felloes'
    small knocks as the rim meets stones, and now and then a soft creak of the hub. Light (light or barbarian
    chariots): smaller wheels, so higher, thinner and quieter."""
    lo, hi = (150, 480) if light else (70, 260)
    rumble = bp(rng.standard_normal(n), lo, hi) * (0.22 if light else 0.32)
    knocks = np.zeros(n); at = 0.0
    while at < n / SR - 0.05:
        m = int(0.025 * SR)
        add(knocks, bp(rng.standard_normal(m), 400 if light else 250, 1800 if light else 1100) * env(m, 0.0005, 0.007) * rng.uniform(0.05, 0.18), at)
        at += rng.uniform(0.03, 0.09)
    creak = np.zeros(n)
    for k in range(2 if light else 3):   # a soft wooden creak: band noise swept slowly (no tone)
        m = int(rng.uniform(0.15, 0.25) * SR); ts = np.arange(m) / SR
        c = bp(rng.standard_normal(m), 500 if light else 350, 1100 if light else 800) * np.sin(np.pi * ts / ts[-1]) ** 2 * 0.05
        add(creak, c, rng.uniform(0.2, n / SR - 0.4))
    return rumble + knocks + creak
def speed(x, k):
    """Played faster (k > 1: shorter and higher, as smaller horses at a quicker stride) or slower (k < 1)."""
    idx = np.arange(0, len(x) - 1, k); return np.interp(idx, np.arange(len(x)), x)
def chariots(gallop_wav, light=False):
    """Chariots: CCN's horse strides (CC0 recordings) with the wooden wheels under them (Mark, 17 Nov 2026: "I can't tell
    a difference between light and heavy"): heavy, the strides slowed and deepened over a full rumble; light, the strides
    quicker and higher, thinned, with a quick light rattle and hardly any rumble."""
    with wave.open(gallop_wav) as w: g = np.frombuffer(w.readframes(w.getnframes()), np.int16).astype(float) / 32768
    if light:
        g = hp(speed(g, 1.2), 170); n = len(g)
        rattle = np.zeros(n); at = 0.0
        while at < n / SR - 0.03:
            m = int(0.015 * SR); add(rattle, bp(rng.standard_normal(m), 500, 2200) * env(m, 0.0004, 0.005) * rng.uniform(0.08, 0.2), at)
            at += rng.uniform(0.015, 0.035)
        wh = rattle + bp(rng.standard_normal(n), 300, 900) * 0.05
        g = g / (np.max(np.abs(g)) + 1e-9); wh = wh / (np.max(np.abs(wh)) + 1e-9)
        return fade(g * 0.9 + wh * 0.3, 0.1, 0.3)
    g = lp(speed(g, 0.86), 2500) * 1.2 + lp(speed(g, 0.86), 200) * 0.8; n = len(g)
    wh = wooden_wheels(n, False)
    g = g / (np.max(np.abs(g)) + 1e-9); wh = wh / (np.max(np.abs(wh)) + 1e-9)
    return fade(g * 0.7 + wh * 0.75, 0.15, 0.4)
def elephant_foot(level):
    """One elephant's footfall: a deep sub-bass blow (about 30 Hz falling from 55), the ground's shake after it and the
    body's thump, gently saturated for weight."""
    n = int(0.6 * SR); t = np.arange(n) / SR
    boom = np.sin(2 * np.pi * np.cumsum(30 + 25 * np.exp(-t / 0.04)) / SR) * env(n, 0.006, 0.16) * 1.6
    body = lp(rng.standard_normal(n), 160) * env(n, 0.004, 0.09) * 2.0
    shake = lp(rng.standard_normal(n), 90) * env(n, 0.03, 0.25) * 0.9
    slap = bp(rng.standard_normal(n), 250, 900) * env(n, 0.002, 0.025) * 0.35
    return np.tanh((boom + body + shake + slap) * 1.6) * level
def herd(dur=3.2, beasts=10):
    """Ten elephants on the move (Mark, 17 Nov 2026: "more like 10 elephants"): each its own slow thud-thud stride and
    distance (the near ones louder and fuller, the far ones duller), together a heavy rolling tread."""
    b = secs(dur)
    for beast in range(beasts):
        dist = rng.uniform(0.25, 1.0)   # 1 near, 0.25 far
        at = rng.uniform(0, 0.8); stride = rng.uniform(0.75, 0.95)
        while at < dur - 0.5:
            f = elephant_foot(rng.uniform(0.8, 1.0) * dist); f2 = elephant_foot(rng.uniform(0.55, 0.8) * dist)
            if dist < 0.6: f, f2 = lp(f, 400), lp(f2, 400)
            add(b, f, at); add(b, f2, at + stride * rng.uniform(0.40, 0.46))
            at += stride
    return b
def trumpet(dur=1.3, f0=420):
    """An elephant's trumpet, rough rather than musical (the clean one was rejected): a buzzy pulse with pitch jitter,
    breath noise louder than the tone, a nasal resonance through the trunk (formants), a quick rise and a ragged fall,
    and a fast flutter."""
    n = int(dur * SR); t = np.arange(n) / SR
    glide = np.where(t < 0.18, 0.75 + 0.45 * t / 0.18, 1.2 - 0.35 * np.clip((t - 0.18) / (dur - 0.18), 0, 1))
    jitter = 1 + 0.03 * lp(rng.standard_normal(n), 30) / 0.3
    f = f0 * glide * jitter
    ph = np.cumsum(f) / SR
    pulse = (2 * (ph % 1.0) - 1) ** 3   # a narrow, buzzy wave
    flutter = 0.55 + 0.45 * np.abs(np.sin(2 * np.pi * rng.uniform(55, 70) * t + 2 * lp(rng.standard_normal(n), 20)))
    breath = bp(rng.standard_normal(n), 900, 4500) * 0.3
    src = pulse * flutter * 1.5 + breath * (0.6 + 0.4 * flutter)
    voice = bp(src, 450, 900) * 1.0 + bp(src, 1300, 1900) * 0.8 + bp(src, 2600, 3400) * 0.5   # the trunk's resonances
    shape = np.minimum(1, t / 0.05) * np.clip(1 - np.maximum(0, t - dur * 0.55) / (dur * 0.45), 0, 1) ** 1.5
    v = voice * shape; return np.tanh(v / (np.max(np.abs(v)) + 1e-9) * 1.4)
def shout(word="hai", f0=170, dur=0.38, level=1.0):
    """A man shouting a short command (a mahout driving his elephant on): a breathy 'h', then a hoarse open vowel
    sliding to 'ee' (formants moved over a rough voice), pitch rising then falling, as a shout carries."""
    n = int(dur * SR); t = np.arange(n) / SR
    f = f0 * (1 + 0.25 * np.sin(np.pi * np.clip(t / dur, 0, 1))) * (1 + 0.02 * lp(rng.standard_normal(n), 25) / 0.3)
    ph = np.cumsum(f) / SR
    glottal = np.exp(-((ph % 1.0) / 0.12)) - 0.2 + bp(rng.standard_normal(n), 500, 4000) * 0.25   # a hoarse voice
    x = np.clip(t / dur, 0, 1); slide = np.clip((x - 0.45) / 0.4, 0, 1) if word == "hai" else np.zeros(n)
    F1 = 750 - 450 * slide; F2 = 1200 + 1100 * slide; F3 = 2600 + 300 * slide
    out = np.zeros(n); seg = int(0.01 * SR)
    for k in range(0, n, seg):   # vowel formants, moved in 10 ms steps over overlapping blocks (smooth enough at this level)
        i0, i1 = max(0, k - seg), min(n, k + 2 * seg); sl = glottal[i0:i1]
        y = bp(sl, F1[k] * 0.8, F1[k] * 1.25) * 1.0 + bp(sl, F2[k] * 0.85, F2[k] * 1.15) * 0.6 + bp(sl, F3[k] * 0.9, F3[k] * 1.1) * 0.3
        w = np.hanning(len(y)); out[i0:i1] += y * w
    h = bp(rng.standard_normal(n), 800, 3500) * np.exp(-t / 0.04) * 0.6   # the 'h'
    shape = np.minimum(1, t / 0.03) * np.clip((dur - t) / 0.08, 0, 1)
    return (out * shape + h) * level
def mahouts(dur=3.2):
    b = secs(dur)
    for k in range(5):
        at = rng.uniform(0.2, dur - 0.6)
        lvl = rng.uniform(0.25, 0.6); f0 = rng.uniform(140, 210)
        add(b, shout("hai", f0, rng.uniform(0.3, 0.45), lvl), at)
        if rng.random() < 0.6: add(b, shout("hai", f0 * 1.05, rng.uniform(0.25, 0.35), lvl * 0.9), at + rng.uniform(0.35, 0.5))   # "hai! hai!"
    return reverb(b, 0.3)
def elephants_move(layers="herd"):
    """Elephants moving: the herd, with (layers "trumpet") one or two trumpets, and (layers "all") the mahouts' shouts."""
    dur = 3.2
    b = herd(dur, 10); b = b / (np.max(np.abs(b)) + 1e-9)
    if layers in ("trumpet", "all"):   # a few trumpets, overlapping, at different times and distances, none prominent (Mark, 17 Nov 2026)
        tr = secs(dur)
        for k in range(5):
            dist = rng.uniform(0.3, 0.8)
            call = trumpet(rng.uniform(0.7, 1.3), rng.uniform(360, 600)) * dist
            if dist < 0.55: call = lp(call, 2200)   # the further ones duller
            add(tr, call, rng.uniform(0.2, dur - 1.0))
        b = b + reverb(tr, 0.35) / (np.max(np.abs(tr)) + 1e-9) * 0.25
    if layers == "all":
        m = mahouts(dur); b = b + m / (np.max(np.abs(m)) + 1e-9) * 0.35
    return fade(reverb(b, 0.15), 0.05, 0.6)
def elephant():
    dur = 1.6; n = int(dur * SR); t = np.arange(n) / SR
    f = 420 * (1 + 0.35 * np.sin(np.pi * np.clip(t / 0.5, 0, 1))) * (1 + 0.02 * np.sin(2 * np.pi * 7 * t)) * np.where(t > 0.9, 1 - 0.3 * (t - 0.9), 1)
    ph = 2 * np.pi * np.cumsum(f) / SR
    tone = sum(np.sin(k * ph) / k ** 0.7 for k in range(1, 14))
    rough = bp(rng.standard_normal(n), 800, 3500) * 0.5
    s = (tone * 0.6 + rough) * (0.6 + 0.4 * np.abs(np.sin(2 * np.pi * 31 * t)))   # the brassy rasp
    s = bp(s, 300, 4500)
    return fade(reverb(s * env(n, 0.06, 0.9), 0.3), 0.06, 0.4)

def load_calls(path, min_len=0.25):
    """The separate calls in a recording (Mark, 17 Nov 2026: real trumpets, not synthesised): mono, 44.1 kHz, rumble
    below 120 Hz removed, cut where its level stays above an eighth of the peak for a quarter second or more."""
    from scipy.io import wavfile
    from scipy.signal import resample_poly
    import warnings
    with warnings.catch_warnings():
        warnings.simplefilter("ignore"); sr, x = wavfile.read(path)
    x = x.astype(float); x = x.mean(axis=1) if x.ndim > 1 else x
    if sr != SR: x = resample_poly(x, SR, sr)
    x = hp(x / (np.max(np.abs(x)) + 1e-9), 120)
    n = int(0.05 * SR); r = np.sqrt(np.convolve(x ** 2, np.ones(n) / n, 'same')); on = r > 0.12 * r.max()
    calls, st = [], None
    for i in range(len(on)):
        if on[i] and st is None: st = i
        if (not on[i] or i == len(on) - 1) and st is not None:
            if i - st > min_len * SR: a, b = max(0, st - int(0.05 * SR)), min(len(x), i + int(0.15 * SR)); calls.append(fade(x[a:b], 0.02, 0.15))
            st = None
    return calls
def elephants_recorded(calls, n_calls=5, dur=3.2):
    """The herd of ten with real trumpet calls over it: a few, overlapping, at different times, pitches (played a little
    faster or slower) and distances (the far ones duller), none prominent."""
    b = herd(dur, 10); b = b / (np.max(np.abs(b)) + 1e-9)
    tr = secs(dur)
    for k in range(n_calls):
        c = calls[int(rng.integers(len(calls)))]
        c = speed(c, rng.uniform(0.88, 1.12))
        if len(c) > 1.6 * SR: st = int(rng.uniform(0, len(c) - 1.6 * SR)); c = fade(c[st:st + int(1.6 * SR)], 0.03, 0.3)
        dist = rng.uniform(0.35, 0.9)
        if dist < 0.6: c = lp(c, 2500)
        add(tr, c * dist, rng.uniform(0.1, dur - 1.2))
    return fade(b + reverb(tr, 0.3) / (np.max(np.abs(tr)) + 1e-9) * 0.35, 0.05, 0.6)

if __name__ == '__main__':
    save('arrows_a', arrows(False)); save('arrows_b', arrows(True))
    save('sling_a', sling(False)); save('sling_b', sling(True))
    save('javelins', javelins()); save('machine', machine())
    save('clash_a', clash(False)); save('clash_b', clash(True))
    if len(sys.argv) > 2:   # needs CCN's snd_gallop.wav
        save('chariots_heavy', chariots(sys.argv[2], False)); save('chariots_light', chariots(sys.argv[2], True))
    save('elephants_herd', elephants_move('herd'))   # the synthesised trumpets and shouts were rejected (Mark, 17 Nov 2026)
    for k, path in enumerate(sys.argv[3:]):   # real trumpet recordings: one herd with each
        save('elephants_rec_' + chr(ord('a') + k), elephants_recorded(load_calls(path)))
    # no elephant: the synthesised trumpet was rejected (Mark, 17 Nov 2026)
    print('written to', OUT)
