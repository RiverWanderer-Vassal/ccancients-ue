#!/usr/bin/env python3
# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
"""Make the two leader-loss calls (Mark, 19 Nov 2026: "short sad sound for a leader loss on LCC1 or in melee, very sad
for a leader loss on 2 dice. CCN has example (lost temp banner)"), synthesised here so they carry no rights at all, with
CCN UE's muted-brass voice (tools/make_banner_sounds.py there), pitched low as a Roman cornu:

  snd_leader_lost.wav        a short sad "wah . waaah": two falling muted notes (a one-die check, a melee, a marsh)
  snd_leader_lost_grave.wav  a lament: four slow falling notes in a minor key, the last long and wavering, over two
                             muffled drum beats (lost on the two-dice check, where it was least likely)

44.1 kHz mono 16-bit, as the module's other sounds.  Usage: make_leader_sounds.py <art dir>
"""
import math
import os
import sys
import wave

import numpy as np

SR = 44100


def brass(freq, dur, bright=1.0, vib=0.0, scoop=0.03, mute=None, seed=0):
    """A brass-like note (as CCN UE's banner calls): harmonics opening with the attack, a small scoop into the note,
    optional vibrato, breath at the attack, and an optional mute (a moving low-pass 'wah')."""
    n = int(SR * dur)
    t = np.arange(n) / SR
    att = min(0.06, dur * 0.25)
    env = np.minimum(1, t / att) * np.minimum(1, (dur - t) / min(0.12, dur * 0.3))
    env = np.clip(env, 0, 1) ** 1.2
    f = freq * (1 - scoop * np.exp(-t / 0.025)) * (1 + vib * np.sin(2 * math.pi * 5.0 * t) * np.minimum(1, t / 0.3))
    phase = 2 * math.pi * np.cumsum(f) / SR
    open_ = np.minimum(1, t / (att * 1.5)) * bright
    out = np.zeros(n)
    for k in range(1, 16):
        if freq * k > 8000:
            break
        amp = (1.0 / k ** 0.85) * (open_ ** (0.4 * (k - 1)) if k > 1 else 1)
        if mute is not None:
            amp = amp * 1 / (1 + (freq * k / mute(t)) ** 4)
        out += amp * np.sin(k * phase)
    rng = np.random.default_rng(seed)
    out += 0.02 * rng.standard_normal(n) * np.exp(-t / 0.06)
    return out * env


def drum(dur=0.9, seed=0):
    """A muffled low drum: a falling sine thump with a little skin noise."""
    n = int(SR * dur); t = np.arange(n) / SR
    f = 55 + 35 * np.exp(-t / 0.05)
    body = np.sin(2 * math.pi * np.cumsum(f) / SR) * np.exp(-t / 0.28)
    rng = np.random.default_rng(seed)
    skin = rng.standard_normal(n) * np.exp(-t / 0.02) * 0.15
    return body + skin


def room(x, wet=0.22, length=0.9):
    rng = np.random.default_rng(42)
    n = int(SR * length)
    ir = rng.standard_normal(n) * np.exp(-np.arange(n) / (SR * 0.16))
    ir[:int(SR * 0.015)] = 0
    w = np.convolve(x, ir)[:len(x) + n]
    w = np.pad(w, (0, len(x) + n - len(w)))
    w /= max(1e-9, np.max(np.abs(w)))
    dry = np.concatenate([x / max(1e-9, np.max(np.abs(x))), np.zeros(n)])
    return dry + wet * w


def seq(notes, gap=0.0):
    parts = []
    for n in notes:
        parts.append(n)
        if gap:
            parts.append(np.zeros(int(SR * gap)))
    return np.concatenate(parts)


def mix(base, add, at):
    i = int(SR * at)
    end = i + len(add)
    if end > len(base):
        base = np.pad(base, (0, end - len(base)))
    base[i:end] += add
    return base


def write(path, x, peak=0.75):
    x = x / max(1e-9, np.max(np.abs(x))) * peak
    tail = int(SR * 0.02)
    x[-tail:] *= np.linspace(1, 0, tail)
    with wave.open(path, 'wb') as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR)
        w.writeframes((x * 32767).astype('<i2').tobytes())


def wah(dur, lo=350, hi=2000):
    return lambda t: lo + (hi - lo) * np.sin(math.pi * np.clip(t / dur, 0, 1)) ** 1.5


def main(out):
    # short and sad: "wah . waaah", a minor third down (A3 to F#3), the second note held a little
    short = seq([brass(220.0, 0.24, mute=wah(0.24), seed=11), brass(185.0, 0.55, vib=0.012, mute=wah(0.55, hi=2200), seed=12)], gap=0.06)
    write(os.path.join(out, 'snd_leader_lost.wav'), room(short, length=0.5), peak=0.7)

    # very sad: a lament, D4 C4 Bb3 A3 (D minor falling to the dominant), slow, the last long and wavering, two drum beats
    notes = [brass(293.66, 0.42, vib=0.006, mute=wah(0.42, hi=2400), seed=21), brass(261.63, 0.42, vib=0.006, mute=wah(0.42, hi=2300), seed=22),
             brass(233.08, 0.48, vib=0.008, mute=wah(0.48, hi=2200), seed=23), brass(220.0, 1.35, vib=0.018, mute=wah(1.35, lo=300, hi=2000), seed=24)]
    lament = seq(notes, gap=0.08)
    lament = mix(lament * 0.85 / max(1e-9, np.max(np.abs(lament))), drum(seed=31) * 0.55, 0.0)
    lament = mix(lament, drum(seed=32) * 0.5, 1.5)
    write(os.path.join(out, 'snd_leader_lost_grave.wav'), room(lament, length=0.9), peak=0.75)


if __name__ == '__main__':
    main(sys.argv[1] if len(sys.argv) > 1 else 'art')
