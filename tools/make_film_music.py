# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
"""The battle films' own music and ending sound, made from nothing (no samples, no recordings, nobody's rights): plucked
lyre, reed pipe (aulos), horns (cornu), frame and war drums, all synthesised here.

  python3 -I tools/make_film_music.py art          # writes art/film_intro_<style>.wav and art/film_end.wav

Mark, 25 Nov 2026: "Music for the intro suitable for the period and theme ... and an ending sound effect". Three intro
styles (GameFilm -Dmusic=<style>, the default set in GameFilm.MUSIC): hoplite (Greek: lyre and aulos, D Dorian), legion
(Roman: horns and war drums), east (Persian/Carthaginian: reed and drone, Phrygian dominant). Mono, 16-bit, 44.1 kHz.
"""
import os, sys, wave
import numpy as np

SR = 44100
rng = np.random.default_rng(2026)


def t(d): return np.arange(int(d * SR)) / SR


def env(n, a, d, s, r):
    """ADSR over n samples (seconds for a, d, r; s the sustain level)."""
    a, d, r = int(a * SR), int(d * SR), int(r * SR)
    e = np.full(n, s, dtype=float)
    a = min(a, n); e[:a] = np.linspace(0, 1, a, endpoint=False) if a else e[:a]
    d = min(d, n - a); e[a:a + d] = np.linspace(1, s, d, endpoint=False) if d else e[a:a + d]
    r = min(r, n); e[n - r:] *= np.linspace(1, 0, r) if r else 1
    return e


def band(x, lo, hi, soft=0.25):
    """Band-pass by the spectrum (soft edges, in octaves)."""
    n = len(x); f = np.fft.rfftfreq(n, 1 / SR); X = np.fft.rfft(x)
    g = np.ones_like(f)
    if lo: g *= 1 / (1 + (np.maximum(lo, 1) / np.maximum(f, 1)) ** (2 / soft * 0.5))
    if hi: g *= 1 / (1 + (f / hi) ** (2 / soft * 0.5))
    return np.fft.irfft(X * g, n)


def reverb(x, secs=1.6, mix=0.25, bright=4500):
    n = int(secs * SR); ir = rng.standard_normal(n) * np.exp(-6.9 * np.arange(n) / n)
    ir = band(ir, 120, bright); ir /= np.sqrt(np.sum(ir ** 2))
    m = len(x) + n; N = 1 << (m - 1).bit_length()
    wet = np.fft.irfft(np.fft.rfft(x, N) * np.fft.rfft(ir, N), N)[:len(x)]
    return x * (1 - mix) + wet * mix * 0.6


def note(name):
    names = {'C': 0, 'D': 2, 'E': 4, 'F': 5, 'G': 7, 'A': 9, 'B': 11}
    k = names[name[0]]; i = 1
    while i < len(name) and name[i] in '#b': k += 1 if name[i] == '#' else -1; i += 1
    return 440.0 * 2 ** ((k + 12 * (int(name[i:]) + 1) - 69) / 12)


# ---------------------------------------------------------------- instruments
def lyre(f, d=2.2, amp=0.5):
    """A plucked string (Karplus-Strong), bright then mellow."""
    N = max(2, int(SR / f)); n = int(d * SR)
    buf = band(rng.uniform(-1, 1, N * 4), 0, 6000)[:N]
    out = np.zeros(n); out[:N] = buf; decay = 0.996
    for s in range(N, n, N):
        prev = out[s - N:s]; blk = decay * 0.5 * (prev + np.roll(prev, 1))
        out[s:s + N] = blk[:min(N, n - s)]
    return out * amp * 1.8 * env(n, 0.002, 0.05, 1, 0.3)


def reed(f, d, amp=0.32, vib=5.2, depth=0.012, breath=0.06):
    """A double reed (aulos): odd-heavy harmonics, vibrato coming in, a breath of air."""
    tt = t(d); n = len(tt)
    v = 1 + depth * np.sin(2 * np.pi * vib * tt) * np.clip(tt / 0.5, 0, 1)
    ph = 2 * np.pi * np.cumsum(f * v) / SR
    x = sum((1.0 if k % 2 else 0.45) / k ** 1.1 * np.sin(k * ph) for k in range(1, 14))
    x += breath * band(rng.standard_normal(n), 900, 5000)
    x = band(x, 180, 4200)
    return x * amp / np.max(np.abs(x) + 1e-9) * env(n, 0.07, 0.15, 0.85, 0.18)


def horn(f, d, amp=0.4):
    """A long bronze horn (cornu): brightens as it is blown, a little rough."""
    tt = t(d); n = len(tt)
    bright = np.clip(tt / 0.25, 0, 1) * 0.7 + 0.3
    ph = 2 * np.pi * f * tt + 0.03 * np.sin(2 * np.pi * 4.5 * tt)
    x = sum((bright ** (k - 1)) / k ** 0.9 * np.sin(k * ph) for k in range(1, 16))
    x += 0.03 * band(rng.standard_normal(n), 300, 3000)
    x = band(x, 60, 3500)
    return x * amp / np.max(np.abs(x) + 1e-9) * env(n, 0.09, 0.2, 0.8, 0.25)


def drum(f0=58, d=1.3, amp=0.9):
    """A big war drum: a thump that falls in pitch, a slap of skin."""
    tt = t(d); n = len(tt)
    f = f0 * (1 + 1.4 * np.exp(-tt * 28)); ph = 2 * np.pi * np.cumsum(f) / SR
    x = np.sin(ph) * np.exp(-tt * 4.2) + 0.35 * band(rng.standard_normal(n), 150, 1800) * np.exp(-tt * 38)
    return x * amp * 0.35   # under the tune, not over it


def tap(amp=0.35, hi=False):
    """A frame drum's rim or a hand on the skin."""
    tt = t(0.35); n = len(tt)
    x = band(rng.standard_normal(n), 900 if hi else 300, 6000 if hi else 2500) * np.exp(-tt * (55 if hi else 30))
    x += (0 if hi else 0.5) * np.sin(2 * np.pi * 190 * tt) * np.exp(-tt * 22)
    return x * amp * 1.5


def drone(f, d, amp=0.12):
    tt = t(d); n = len(tt)
    x = sum(1 / k * np.sin(2 * np.pi * f * k * tt + k) * (1 + 0.15 * np.sin(2 * np.pi * (0.13 * k) * tt)) for k in range(1, 9))
    return band(x, 60, 2500) * amp * env(n, 1.2, 0.1, 1, 1.5)


def cymbal(d=3.5, amp=0.25, swell=0.0):
    tt = t(d); n = len(tt)
    x = band(rng.standard_normal(n), 3000, 12000)
    e = np.exp(-tt * 1.6)
    if swell: e = np.where(tt < swell, (tt / swell) ** 2, np.exp(-(tt - swell) * 1.6))
    return x * e * amp


def put(mix, x, at):
    i = int(at * SR); j = min(len(mix), i + len(x)); mix[i:j] += x[:j - i]


def finish(mix, fade=1.6, rv=(1.8, 0.28)):
    mix = reverb(mix, *rv)
    n = int(fade * SR); mix[-n:] *= np.linspace(1, 0, n) ** 1.5
    return mix / np.max(np.abs(mix)) * 0.89


# ---------------------------------------------------------------- the pieces
# An intro lasts as long as the film's opening titles (Mark, 25 Nov 2026: about 15 s to read them), and fades to silence
# with the titles' fade from the battlefield, over the last INTRO_FADE seconds, as the first card is dealt.
INTRO_S, INTRO_FADE = 18.0, 3.0
def hoplite(D=INTRO_S):
    """Greek: a lyre's ostinato in D Dorian, the frame drum, the aulos's tune over them."""
    m = np.zeros(int(D * SR)); beat = 0.42
    arp = ['D3', 'A3', 'D4', 'F4', 'A3', 'D4', 'C4', 'A3']
    for i in range(int(D / beat)):
        nm = ['C3', 'G3', 'C4', 'E4', 'G3', 'C4', 'Bb3', 'G3'][i % 8] if (i // 8) % 3 == 2 else arp[i % 8]
        put(m, lyre(note(nm), 1.8, 0.42), i * beat)
        put(m, tap(0.28 if i % 4 == 0 else 0.14, hi=i % 2 == 1), i * beat)
    tune = [('A4', 0.84), ('D5', 0.84), ('C5', 0.42), ('A4', 0.42), ('G4', 0.84), ('F4', 0.42), ('G4', 0.42), ('A4', 1.68),
            ('C5', 0.84), ('A4', 0.42), ('G4', 0.42), ('F4', 0.42), ('E4', 0.42), ('D4', 1.9)]
    at = 0.84
    for nm, d in tune + tune[:8]: put(m, reed(note(nm), d * 1.02, 0.30), at); at += d + (0.3 if nm == 'D4' else 0)   # the tune, then its first half again
    put(m, drum(70, 1.6, 0.6), 0); put(m, drum(70, 1.6, 0.5), D - 2.6)
    return finish(m, fade=INTRO_FADE)


def legion(D=INTRO_S):
    """Roman: the war drums' march, horns calling in open fifths and fourths, a swell into the battle."""
    m = np.zeros(int(D * SR)); beat = 0.5
    for i in range(int(D / beat)):
        put(m, drum(52 if i % 4 == 0 else 60, 1.2, 0.85 if i % 4 == 0 else 0.5), i * beat)
        if i % 2 == 1: put(m, tap(0.22), i * beat + 0.25)
    calls = [(['G3', 'D4'], 0.5, 1.4), (['G3', 'D4'], 2.0, 0.45), (['C4', 'G4'], 2.5, 0.45), (['D4', 'A4'], 3.0, 1.3),
             (['G3', 'D4', 'G4'], 4.5, 0.45), (['F3', 'C4', 'F4'], 5.0, 0.45), (['G3', 'D4', 'G4'], 5.5, 2.6)]
    for again in (0, 8.5):   # the calls twice
        for chord, at, d in calls:
            for k, nm in enumerate(chord): put(m, horn(note(nm), d, 0.30 - 0.05 * k), at + again)
        put(m, horn(note('G2'), 5.2, 0.22), 3.0 + again)
        put(m, cymbal(3.5, 0.10, swell=1.0), 4.6 + again)
    return finish(m, fade=INTRO_FADE, rv=(1.5, 0.22))


def east(D=INTRO_S):
    """Persian or Carthaginian: a drone, the darbuka's pattern, a reed's ornamented tune in E Phrygian dominant."""
    m = np.zeros(int(D * SR))
    put(m, drone(note('E2'), D, 0.16), 0); put(m, drone(note('B2'), D, 0.07), 0.6)
    beat = 0.3; pat = 'D-tkD-t-D-tkD-tk'
    for i in range(int(D / beat)):
        c = pat[i % len(pat)]
        if c == 'D': put(m, drum(95, 0.6, 0.45), i * beat)
        elif c == 't': put(m, tap(0.24, hi=True), i * beat)
        elif c == 'k': put(m, tap(0.14, hi=True), i * beat)
    tune = [('E4', 0.6), ('F4', 0.3), ('G#4', 0.3), ('A4', 0.9), ('G#4', 0.3), ('F4', 0.3), ('E4', 0.6), ('B4', 1.2),
            ('C5', 0.3), ('B4', 0.3), ('A4', 0.3), ('G#4', 0.3), ('F4', 0.6), ('E4', 1.8)]
    at = 1.2
    for nm, d in tune + [('-', 0.3)] + tune:   # the tune twice
        if nm == '-': at += d; continue
        put(m, reed(note(nm), d * 1.05, 0.30, vib=6.0, depth=0.018), at)
        if d >= 0.9: put(m, reed(note(nm) * 2 ** (1 / 12), 0.07, 0.18), at - 0.07)   # a grace note above
        at += d
    return finish(m, fade=INTRO_FADE, rv=(2.0, 0.3))


def ending(D=5.0):
    """The battle's end: a horn's falling call, a great drum, the cymbal ringing away."""
    m = np.zeros(int(D * SR))
    for nm, at, d in [('D4', 0.0, 0.45), ('A3', 0.45, 0.45), ('D3', 0.9, 2.2)]:
        put(m, horn(note(nm), d, 0.42), at); put(m, horn(note(nm) * 1.5, d, 0.16), at)
    put(m, drum(48, 2.4, 1.0), 0.9); put(m, drum(48, 2.0, 0.6), 1.25)
    put(m, cymbal(3.6, 0.22), 0.9)
    return finish(m, fade=1.2, rv=(2.4, 0.32))


def march(D=8.0, bpm=112, men=40):
    """An army on the march, for the film's arrows over a stretch left out (Mark, 25 Nov 2026: "if there are manoeuvre
    arrows - a marching sound as the arrows display"): the tramp of many feet, never quite together, with the rattle of
    kit on every other step; seamless when looped."""
    n = int(D * SR); m = np.zeros(n + SR); step = 60.0 / bpm
    for k in range(int(D / step)):
        at = k * step
        for _ in range(men):   # each man's foot a little early or late, some louder
            d = 0.07; tt = t(d)
            x = band(rng.standard_normal(len(tt)), 70, 900) * np.exp(-tt * 70) * rng.uniform(0.3, 1.0)
            put(m, x * 0.05, max(0.0, at + rng.normal(0, 0.018) + 0.03))
        if k % 2 == 0:
            tt = t(0.18); put(m, band(rng.standard_normal(len(tt)), 2500, 9000) * np.exp(-tt * 30) * 0.05, at + 0.05)
    m[:SR] += m[n:n + SR]; m = m[:n]   # the tail wraps round, so it loops without a seam
    m = reverb(m, 1.2, 0.22, 3500)
    return m / np.max(np.abs(m)) * 0.7


def write(path, x):
    v = (np.clip(x, -1, 1) * 32767).astype('<i2')
    with wave.open(path, 'wb') as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR); w.writeframes(v.tobytes())


if __name__ == '__main__':
    out = sys.argv[1] if len(sys.argv) > 1 else 'art'
    os.makedirs(out, exist_ok=True)
    for name, fn in [('film_intro_hoplite', hoplite), ('film_intro_legion', legion), ('film_intro_east', east), ('film_end', ending), ('snd_march', march)]:
        write(os.path.join(out, name + '.wav'), fn()); print('wrote', os.path.join(out, name + '.wav'))
