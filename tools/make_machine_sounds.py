#!/usr/bin/env python3
# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
"""War machine fire (Mark, 24 Nov 2026: "War Machines - will need a slower, heavier (but lower number) of sounds similar
to the slingers"): made from the slingers' own sound, snd_sling.wav. The sling's whirl slowed and lowered (the throwing
arm winding and loosing), a moment's flight, then a few heavy stones striking: the sling's strikes slowed and darkened.

    python3 tools/make_machine_sounds.py <art dir>

Reads <art>/snd_sling.wav, writes <art>/snd_machine.wav (hits), snd_machine_soft.wav (a light result) and
snd_machine_miss.wav (into the earth)."""
import sys, wave, numpy as np

ART = sys.argv[1]
SR = 44100
rng = np.random.default_rng(218)   # the Trebia

def load(name):
    with wave.open(f'{ART}/{name}') as w: return np.frombuffer(w.readframes(w.getnframes()), np.int16).astype(float) / 32768
def save(name, x, peak):
    x = x / (np.max(np.abs(x)) + 1e-9) * peak
    with wave.open(f'{ART}/{name}', 'wb') as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR); w.writeframes((np.clip(x, -1, 1) * 32767).astype(np.int16).tobytes())
def slow(x, f):   # played at f of its speed: longer and lower
    n = int(len(x) / f); return np.interp(np.arange(n) * f, np.arange(len(x)), x)
def lowpass(x, taps):   # a plain moving average, darker for more taps
    return np.convolve(x, np.ones(taps) / taps, mode='same')
def fade(x, a, b):
    x = x.copy(); na, nb = int(a * SR), int(b * SR)
    if na: x[:na] *= np.linspace(0, 1, na)
    if nb: x[-nb:] *= np.linspace(1, 0, nb)
    return x
def add(buf, x, at, g):
    i = int(at * SR); j = min(len(buf), i + len(x)); buf[i:j] += x[:j - i] * g

sling = load('snd_sling.wav')
whirl = fade(lowpass(slow(sling[:int(0.75 * SR)], 0.62), 3), 0.05, 0.25)
strikes = sling[int(1.25 * SR):int(2.0 * SR)]
def strike(depth):   # one heavy stone: a short piece of the sling's strikes, slowed and darkened
    s = int(rng.uniform(0, 0.5) * SR); piece = strikes[s:s + int(0.16 * SR)]
    return fade(lowpass(slow(piece, depth), 9), 0.003, 0.2)

def machine(level):
    b = np.zeros(int(3.0 * SR))
    add(b, whirl, 0.0, 0.55)
    n = {'hit': 3, 'soft': 2, 'miss': 2}[level]
    for k in range(n):
        at = 1.45 + k * rng.uniform(0.28, 0.4)
        x = strike(rng.uniform(0.45, 0.55))
        if level == 'miss': x = lowpass(x, 25)   # into the earth: dull
        add(b, x, at, {'hit': 1.0, 'soft': 0.6, 'miss': 0.5}[level] * rng.uniform(0.85, 1.0))
    # a little room
    d = int(0.09 * SR); r = np.zeros_like(b); r[d:] = b[:-d] * 0.25; b = b + lowpass(r, 15)
    return fade(b, 0.01, 0.5)

save('snd_machine.wav', machine('hit'), 0.9)
save('snd_machine_soft.wav', machine('soft'), 0.55)
save('snd_machine_miss.wav', machine('miss'), 0.42)
print('written to', ART)
