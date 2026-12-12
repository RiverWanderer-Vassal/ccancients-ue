# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
"""The battle films' martial intro music, one or two pieces per culture of the game series, all synthesised here (no
samples, no recordings, nobody's rights), so a film can go on YouTube. Builds on make_film_music.py's instruments.

  python3 -I tools/make_martial_music.py art       # writes art/film_intro_<style>.wav for every style below

Mark, 30 Nov 2026: "offer more ancient martial music types ... at least two per army/ geographic or culture"; of the 22
pieces sampled he kept 01, 05, 07-14, 20 and 22 ("Usable. the rest not") and every piece with synthesised voices went, so
the Gauls', Britons' and Germans' two pieces were made again with instruments only. GameFilm.MUSIC_CULTURES says which
armies each piece suits; with Music "Random, to suit the armies" a film picks one at random among them (Mark, 30 Nov 2026).
"""
import os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import numpy as np
import make_film_music as M
from make_film_music import SR, t, env, band, reverb, note, lyre, reed, horn, drum, tap, drone, cymbal, put, write

rng = np.random.default_rng(3011)


def put(mix, x, at):
    i = int(at * SR)
    if i >= len(mix) or i < 0: return
    j = min(len(mix), i + len(x)); mix[i:j] += x[:j - i]
D = M.INTRO_S     # as long as the films' other intros (GameFilm cuts each to the titles)
FADE = M.INTRO_FADE


def fin(m, rv=(1.8, 0.28)):
    m = reverb(m, *rv)
    n = int(FADE * SR); m[-n:] *= np.linspace(1, 0, n) ** 1.5
    return m / np.max(np.abs(m)) * 0.89


def blank(d=D): return np.zeros(int(d * SR))


# ------------------------------------------------------------------ new instruments
FORMANTS = {'a': (730, 1090, 2440), 'o': (570, 840, 2410), 'u': (300, 870, 2240), 'e': (530, 1840, 2480), 'i': (390, 1990, 2550)}


def formant(x, vowel, q=0.12):
    """Shape a buzzy source into a vowel (three resonances, by the spectrum)."""
    n = len(x); f = np.fft.rfftfreq(n, 1 / SR); X = np.fft.rfft(x); g = np.zeros_like(f)
    for k, F in enumerate(FORMANTS[vowel]):
        bw = F * q; g += (1.0, 0.6, 0.3)[k] / (1 + ((f - F) / bw) ** 2)
    return np.fft.irfft(X * (g + 0.02), n)


def voices(f, d, vowel='a', men=8, amp=0.35, att=0.12):
    """A body of men singing or chanting one note together: each a little off in pitch and time."""
    n = int(d * SR); out = np.zeros(n)
    for _ in range(men):
        ff = f * 2 ** (rng.normal(0, 0.12) / 12); tt = t(d)
        ph = 2 * np.pi * np.cumsum(ff * (1 + 0.006 * np.sin(2 * np.pi * rng.uniform(4.5, 6) * tt + rng.uniform(0, 6)))) / SR
        x = sum(np.sin(k * ph) / k ** 0.8 for k in range(1, 30))
        x = formant(x, vowel) * env(n, att + rng.uniform(0, 0.08), 0.1, 0.9, 0.25)
        out += np.roll(x, int(rng.uniform(0, 0.05) * SR))
    out = band(out, 90, 4500)
    return out / (np.max(np.abs(out)) + 1e-9) * amp


def shout(d=1.2, amp=0.6, vowel='a', men=30):
    """A battle cry: many voices rising and breaking, with breath."""
    n = int(d * SR); out = np.zeros(n); tt = t(d)
    for _ in range(men):
        f0 = rng.uniform(140, 260); glide = f0 * (1 + 0.25 * np.clip(tt / 0.3, 0, 1) - 0.35 * np.clip((tt - 0.5) / 0.7, 0, 1))
        ph = 2 * np.pi * np.cumsum(glide * (1 + 0.02 * rng.standard_normal(n).cumsum() / np.sqrt(np.arange(1, n + 1)))) / SR
        x = sum(np.sin(k * ph) / k ** 0.7 for k in range(1, 25)) + 0.6 * rng.standard_normal(n)
        out += np.roll(formant(x, vowel, 0.2), int(rng.uniform(0, 0.12) * SR))
    out = band(out, 120, 5000) * env(n, 0.06, 0.2, 0.8, 0.5)
    return out / (np.max(np.abs(out)) + 1e-9) * amp


def carnyx(f, d, amp=0.45):
    """The Celtic war horn: a boar's-head bell, a raw growl (a fast flutter) and a nasal honk."""
    tt = t(d); n = len(tt)
    ph = 2 * np.pi * f * tt + 0.05 * np.sin(2 * np.pi * 3.5 * tt)
    x = sum(np.sin(k * ph) / k ** 0.6 for k in range(1, 22))
    x *= 1 + 0.45 * np.sin(2 * np.pi * 27 * tt) * np.clip(tt / 0.4, 0, 1)     # the growl
    x = formant(x, 'a', 0.25) + 0.3 * band(x, 200, 3000)
    x += 0.05 * band(rng.standard_normal(n), 500, 4000)
    return x * amp / np.max(np.abs(x) + 1e-9) * env(n, 0.12, 0.2, 0.85, 0.3)


def salpinx(f, d, amp=0.4):
    """The Greek war trumpet: bright, a hard attack, slightly sharp as it is pushed."""
    tt = t(d); n = len(tt)
    ff = f * (1 + 0.012 * np.clip(tt / 0.15, 0, 1)); ph = 2 * np.pi * np.cumsum(ff) / SR
    x = sum(1 / k ** 0.5 * np.sin(k * ph) for k in range(1, 24))
    x = band(x, 150, 6000) + 0.04 * band(rng.standard_normal(n), 2000, 7000)
    return x * amp / np.max(np.abs(x) + 1e-9) * env(n, 0.03, 0.12, 0.75, 0.15)


def karnay(f, d, amp=0.45):
    """The Persian long horn: deep, wide, slow to speak."""
    tt = t(d); n = len(tt)
    ph = 2 * np.pi * f * tt + 0.02 * np.sin(2 * np.pi * 2.2 * tt)
    x = sum((np.clip(tt / 0.8, 0.2, 1) ** (k - 1)) / k ** 0.8 * np.sin(k * ph) for k in range(1, 18))
    x = band(x, 40, 2500)
    return x * amp / np.max(np.abs(x) + 1e-9) * env(n, 0.35, 0.3, 0.9, 0.5)


def kettle(f=95, d=1.6, amp=0.8):
    """A kettledrum (naqqara, tympanon): a pitched boom that rings."""
    tt = t(d); n = len(tt)
    ff = f * (1 + 0.15 * np.exp(-tt * 20)); ph = 2 * np.pi * np.cumsum(ff) / SR
    x = (np.sin(ph) + 0.4 * np.sin(1.5 * ph) + 0.2 * np.sin(2 * ph)) * np.exp(-tt * 2.5)
    x += 0.3 * band(rng.standard_normal(n), 200, 2500) * np.exp(-tt * 45)
    return x * amp * 0.4


def conch(f, d, amp=0.45):
    """A conch shell blown: breathy, a scoop up to the note, wavering."""
    tt = t(d); n = len(tt)
    ff = f * (0.94 + 0.06 * np.clip(tt / 0.25, 0, 1)) * (1 + 0.008 * np.sin(2 * np.pi * 5 * tt))
    ph = 2 * np.pi * np.cumsum(ff) / SR
    x = sum(np.sin(k * ph) / k ** 1.6 for k in range(1, 10)) + 0.15 * band(rng.standard_normal(n), 300, 2500)
    return band(x, 80, 3000) * amp / np.max(np.abs(x) + 1e-9) * env(n, 0.15, 0.2, 0.85, 0.35)


def flute(f, d, amp=0.3, vib=5.0):
    """An open pipe: nearly pure, a chiff of air at the start."""
    tt = t(d); n = len(tt)
    ph = 2 * np.pi * np.cumsum(f * (1 + 0.007 * np.sin(2 * np.pi * vib * tt) * np.clip(tt / 0.4, 0, 1))) / SR
    x = np.sin(ph) + 0.25 * np.sin(2 * ph) + 0.08 * np.sin(3 * ph)
    x += 0.12 * band(rng.standard_normal(n), 1500, 7000) * (0.4 + np.exp(-tt * 20))
    return x * amp / np.max(np.abs(x) + 1e-9) * env(n, 0.05, 0.1, 0.85, 0.12)


def shield(amp=0.5):
    """Spear shaft on shield, or shield on shield: a wooden knock with a metal edge."""
    tt = t(0.4); n = len(tt)
    x = 0.8 * np.sin(2 * np.pi * 140 * tt) * np.exp(-tt * 30) + band(rng.standard_normal(n), 400, 4000) * np.exp(-tt * 40)
    x += 0.25 * band(rng.standard_normal(n), 3000, 9000) * np.exp(-tt * 18)
    return x * amp


def jingle(amp=0.25):
    """Sistrum or tambourine rings: little metal discs shaken."""
    tt = t(0.45); n = len(tt); x = np.zeros(n)
    for k in range(6):
        fr = rng.uniform(5000, 9000); at = int(rng.uniform(0, 0.03) * SR)
        x[at:] += np.sin(2 * np.pi * fr * tt[:n - at]) * np.exp(-tt[:n - at] * rng.uniform(12, 25))
    x += 0.4 * band(rng.standard_normal(n), 5000, 12000) * np.exp(-tt * 25)
    return x * amp / 3


def dhol(bass=True, amp=0.6):
    """A two-headed drum: the bass head's boom or the treble head's crack."""
    if bass: return drum(75, 0.8, amp * 1.4)
    tt = t(0.25); n = len(tt)
    x = np.sin(2 * np.pi * 420 * tt) * np.exp(-tt * 30) + 0.6 * band(rng.standard_normal(n), 1200, 6000) * np.exp(-tt * 50)
    return x * amp * 0.5


def elephant(d=1.6, amp=0.5):
    """An elephant's trumpet: a rising, rasping blare."""
    tt = t(d); n = len(tt)
    ff = 380 + 260 * np.clip(tt / 0.4, 0, 1) - 120 * np.clip((tt - 0.9) / 0.7, 0, 1)
    ph = 2 * np.pi * np.cumsum(ff) / SR
    x = sum(np.sin(k * ph) / k ** 0.7 for k in range(1, 14)) * (1 + 0.6 * np.sin(2 * np.pi * 38 * tt))
    x = band(x, 300, 5000) + 0.2 * band(rng.standard_normal(n), 1000, 5000)
    return x * amp / np.max(np.abs(x) + 1e-9) * env(n, 0.05, 0.2, 0.8, 0.4)


def gallop(D, bpm=104, amp=0.35):
    """Horses at the canter: three hoofbeats and a rest, a little ragged."""
    m = blank(D); bar = 60.0 / bpm
    for i in range(int(D / bar)):
        for k, off in enumerate((0, 0.11, 0.22)):
            tt = t(0.12); x = band(rng.standard_normal(len(tt)), 80, 1500) * np.exp(-tt * 45) + 0.6 * np.sin(2 * np.pi * 90 * tt) * np.exp(-tt * 40)
            put(m, x * amp * (1.0 if k == 0 else 0.7), i * bar + off + rng.normal(0, 0.008))
    return m


def tramp(D, bpm=104, men=40, amp=0.9):
    m = M.march(D, bpm, men); return m[:int(D * SR)] * amp


# ------------------------------------------------------------------ the samples
def legion_cornua():
    """Republican Rome 1: the cornua call over the legion's war drums (the films' present legion style, re-voiced)."""
    m = blank(); beat = 0.5
    for i in range(int(D / beat)):
        put(m, drum(52 if i % 4 == 0 else 60, 1.2, 0.85 if i % 4 == 0 else 0.5), i * beat)
    for again in (0.5, 7.5):
        for chord, at, d in [(['G3', 'D4'], 0, 1.3), (['G3', 'D4'], 1.5, 0.4), (['C4', 'G4'], 2.0, 0.4), (['D4', 'A4'], 2.5, 1.4), (['G3', 'D4', 'G4'], 4.2, 2.4)]:
            for k, nm in enumerate(chord): put(m, horn(note(nm), d, 0.3 - 0.05 * k), again + at)
        put(m, cymbal(3, 0.08, swell=1.0), again + 3.6)
    return fin(m, (1.5, 0.22))








def spartan_embateria():
    """Sparta 1: the advance to the aulos, slow and in step (Thucydides: the pipers keep the line together)."""
    m = blank(); step = 60 / 84
    m += tramp(D, 84, 45, 0.6)
    for i in range(int(D / step)): put(m, tap(0.32 if i % 2 == 0 else 0.16), i * step)
    tune = [('D4', 2), ('E4', 1), ('F4', 1), ('G4', 2), ('A4', 2), ('G4', 1), ('F4', 1), ('E4', 2), ('D4', 4),
            ('A4', 2), ('C5', 1), ('A4', 1), ('G4', 2), ('F4', 2), ('E4', 2), ('D4', 4)]
    at = step * 2
    for nm, b in tune:
        put(m, reed(note(nm), b * step * 1.02, 0.28), at); put(m, reed(note(nm) * 0.5, b * step * 1.02, 0.1), at)   # the second pipe an octave down
        at += b * step
    return fin(m, (1.4, 0.22))




def macedonian_salpinx():
    """Macedon 1: the salpinx sounds the advance, the phalanx's drums, sarissas clattering down."""
    m = blank(); beat = 0.45
    for i in range(int(D / beat)): put(m, drum(66 if i % 2 == 0 else 80, 1.0, 0.7 if i % 4 == 0 else 0.4), i * beat)
    for again in (0.5, 7.7):
        at = again
        for nm, d in [('G4', 0.25), ('G4', 0.25), ('D5', 0.9), ('G4', 0.25), ('B4', 0.25), ('D5', 0.25), ('G5', 1.6)]:
            put(m, salpinx(note(nm), d, 0.4), at); at += d + 0.05
    for i in range(14): put(m, shield(0.18), 4.2 + i * 0.09 + rng.uniform(0, 0.05))   # the sarissas lowered
    put(m, shout(1.6, 0.6, 'a', 30), 11.2)
    return fin(m, (1.6, 0.24))


def hellenistic_court():
    """The Successors 2: a Hellenistic court's war music, kithara and double pipes, tympanon and cymbals."""
    m = blank(); beat = 0.36
    for i in range(int(D / beat)):
        put(m, lyre(note(['E3', 'B3', 'E4', 'G4', 'B3', 'E4', 'D4', 'B3'][i % 8]), 1.6, 0.38), i * beat)
        if i % 4 == 0: put(m, kettle(110, 1.0, 0.6), i * beat)
        if i % 4 == 2: put(m, tap(0.25, hi=True), i * beat)
    at = 1.44
    for nm, b in [('B4', 2), ('C5', 1), ('B4', 1), ('A4', 2), ('G4', 2), ('A4', 1), ('B4', 1), ('E4', 4),
                  ('G4', 2), ('A4', 2), ('B4', 2), ('D5', 2), ('C5', 2), ('B4', 2), ('E5', 4)]:
        put(m, reed(note(nm), b * beat * 1.02, 0.25), at); put(m, reed(note('E4'), b * beat, 0.08), at); at += b * beat
    put(m, cymbal(3, 0.15), 0.0); put(m, cymbal(3, 0.15), 7.2)
    return fin(m, (2.0, 0.3))


def punic_pipes():
    """Carthage 1: Phoenician double pipes and frame drums, a quick, insistent dance-march."""
    m = blank(); beat = 0.24; pat = 'D-t-D-ttD-t-Dtt-'
    put(m, drone(note('D3'), D, 0.12), 0)
    for i in range(int(D / beat)):
        c = pat[i % len(pat)]
        if c == 'D': put(m, drum(110, 0.5, 0.4), i * beat)
        elif c == 't': put(m, tap(0.2, hi=True), i * beat)
    at = 0.96
    phrase = [('D4', 2), ('Eb4', 1), ('F#4', 1), ('G4', 2), ('A4', 2), ('Bb4', 1), ('A4', 1), ('G4', 1), ('F#4', 1), ('G4', 4)]
    for p in range(3):
        for nm, b in phrase:
            put(m, reed(note(nm) * (1.5 if p == 1 else 1), b * beat * 1.02, 0.27, vib=6.5, depth=0.02), at)
            put(m, reed(note('D4'), b * beat, 0.09), at); at += b * beat
        at += beat * 2
    return fin(m, (1.6, 0.25))


def carthage_war():
    """Carthage 2: war horns and big drums, the elephants trumpeting as the line comes on."""
    m = blank(); beat = 0.6
    for i in range(int(D / beat)): put(m, drum(50, 1.4, 0.9 if i % 2 == 0 else 0.5), i * beat)
    for at, chord, d in [(0.6, ['D3', 'A3'], 2.2), (3.6, ['F3', 'C4'], 1.2), (5.0, ['D3', 'A3'], 2.6), (9.0, ['Eb3', 'Bb3'], 1.2), (10.4, ['D3', 'A3'], 3.0)]:
        for k, nm in enumerate(chord): put(m, horn(note(nm), d, 0.35 - 0.08 * k), at)
    put(m, elephant(1.6, 0.4), 2.9); put(m, elephant(1.4, 0.3), 7.9); put(m, elephant(1.8, 0.45), 12.0)
    return fin(m, (2.0, 0.3))


def persian_karnay():
    """Persia 1: the karnay long horns and naqqara kettledrums of the royal army, the drums quickening."""
    m = blank()
    times = list(np.arange(0.0, 6, 0.6)) + list(np.arange(6, 11, 0.4)) + list(np.arange(11, D, 0.3))
    for k, at in enumerate(times): put(m, kettle(85 if k % 2 == 0 else 120, 1.2, 0.75 if k % 4 == 0 else 0.45), at)
    for at, nm, d in [(0.4, 'A2', 3.0), (3.6, 'E3', 2.0), (6.0, 'A2', 2.8), (9.0, 'G2', 1.4), (10.6, 'A2', 4.0)]:
        put(m, karnay(note(nm), d, 0.5), at); put(m, karnay(note(nm) * 1.5, d, 0.2), at + 0.05)
    put(m, cymbal(4, 0.12, swell=1.5), 9.5)
    return fin(m, (2.2, 0.32))


def persian_reed():
    """Persia 2: the surna's keening tune over a drone and the darbuka (the films' present east style, a new tune)."""
    m = blank(); put(m, drone(note('A2'), D, 0.16), 0); put(m, drone(note('E3'), D, 0.07), 0.5)
    beat = 0.3; pat = 'D-tkD-t-D-tkD-tk'
    for i in range(int(D / beat)):
        c = pat[i % len(pat)]
        if c == 'D': put(m, drum(95, 0.6, 0.45), i * beat)
        elif c in 'tk': put(m, tap(0.22 if c == 't' else 0.13, hi=True), i * beat)
    at = 1.2
    for nm, d in [('A4', 0.9), ('Bb4', 0.3), ('C#5', 0.3), ('D5', 1.2), ('E5', 0.6), ('F5', 0.3), ('E5', 0.3), ('D5', 0.6), ('C#5', 0.6), ('A4', 1.8),
                  ('D5', 0.6), ('C#5', 0.3), ('Bb4', 0.3), ('A4', 0.6), ('G4', 0.6), ('F4', 0.3), ('E4', 0.3), ('A4', 2.4)]:
        put(m, reed(note(nm), d * 1.05, 0.3, vib=6.2, depth=0.02), at); at += d
    return fin(m, (2.0, 0.3))


def steppe_riders():
    """The steppe 1 (Parthians, Scythians, Armenians): horse archers at the canter, kettledrums on the saddle, a horn."""
    m = blank(); m += gallop(D, 104, 0.4)
    bar = 60 / 104
    for i in range(int(D / bar)): put(m, kettle(105, 0.9, 0.55 if i % 2 == 0 else 0.35), i * bar)
    for at, nm, d in [(1.0, 'E3', 1.8), (3.2, 'B3', 0.6), (3.9, 'E4', 2.0), (8.0, 'E3', 1.8), (10.2, 'G3', 0.6), (10.9, 'E3', 3.0)]:
        put(m, horn(note(nm), d, 0.38), at)
    for i in range(10): put(m, tap(0.18, hi=True), 6.0 + i * 0.12)    # a volley of arrows' rattle
    return fin(m, (1.4, 0.22))


def steppe_drone():
    """The steppe 2: a low throat drone and a fiddle-like reed, the drum beating slow."""
    m = blank()
    put(m, voices(note('A1') * 2, D, 'o', 6, 0.35, att=0.8), 0)     # the drone sung
    put(m, voices(note('A1') * 2 * 3, D - 1, 'i', 3, 0.07, att=1.5), 1.0)   # its overtone whistled above
    for i in range(int(D / 1.2)): put(m, kettle(80, 1.6, 0.6), i * 1.2)
    at = 2.4
    for nm, d in [('E4', 1.2), ('D4', 0.6), ('E4', 0.6), ('G4', 1.2), ('A4', 2.4), ('G4', 0.6), ('E4', 0.6), ('D4', 1.2), ('E4', 3.0)]:
        put(m, reed(note(nm), d * 1.05, 0.22, vib=5.5, depth=0.02, breath=0.12), at); at += d
    return fin(m, (1.8, 0.28))












def indian_pipe():
    """India 2: a shawm (the shehnai's ancestor) over a drone and hand drums, in a raga-like mode."""
    m = blank(); put(m, drone(note('C3'), D, 0.14), 0); put(m, drone(note('G3'), D, 0.07), 0.3)
    beat = 0.25; pat = 'D-tkt-D-t-tkD-t-'
    for i in range(int(D / beat)):
        c = pat[i % len(pat)]
        if c == 'D': put(m, dhol(True, 0.4), i * beat)
        elif c in 'tk': put(m, dhol(False, 0.5 if c == 't' else 0.3), i * beat)
    at = 1.0
    for nm, d in [('C5', 0.5), ('Db5', 0.25), ('E5', 0.25), ('F5', 1.0), ('G5', 0.5), ('Ab5', 0.25), ('G5', 0.25), ('F5', 0.5), ('E5', 0.5), ('C5', 1.5),
                  ('G5', 0.5), ('F5', 0.25), ('E5', 0.25), ('Db5', 0.5), ('C5', 0.5), ('E5', 0.5), ('F5', 0.5), ('G5', 2.0), ('C5', 2.0)]:
        put(m, reed(note(nm), d * 1.05, 0.26, vib=6.8, depth=0.02), at); at += d
    return fin(m, (1.8, 0.28))




def numidian_flute():
    """Numidia and Africa 2: an end-blown flute's tune over the drums, the riders gathering."""
    m = blank(); beat = 0.4
    for i in range(int(D / beat)):
        put(m, drum(100 if i % 2 == 0 else 140, 0.5, 0.5 if i % 4 == 0 else 0.3), i * beat); put(m, tap(0.14, hi=True), i * beat + 0.2)
    at = 0.8
    tune = [('G4', 0.8), ('A4', 0.4), ('Bb4', 0.4), ('C5', 1.2), ('Bb4', 0.4), ('A4', 0.8), ('G4', 1.6), ('D5', 0.8), ('C5', 0.4), ('Bb4', 0.4), ('A4', 0.8), ('G4', 2.0)]
    for nm, d in tune + tune[:7]: put(m, flute(note(nm), d * 1.02, 0.3), at); at += d
    put(m, jingle(0.4), 0.0); put(m, jingle(0.4), 6.4)
    return fin(m, (1.8, 0.28))

def gaul_war():
    """Gaul and Britain: carnyces blaring in pairs over the war drums, spear on shield quickening to the charge (no voices)."""
    m = blank()
    for i in range(int(D / 0.55)): put(m, drum(55, 1.2, 0.9 if i % 2 == 0 else 0.55), i * 0.55)
    for at in list(np.arange(6.0, 10.0, 0.45)) + list(np.arange(10.0, 13.5, 0.25)): put(m, shield(0.3), at)
    for at, nm, d in [(0.3, 'D3', 2.5), (0.5, 'A3', 2.3), (3.4, 'C3', 1.2), (4.8, 'D3', 3.0), (5.0, 'D4', 2.6), (9.0, 'F3', 1.0),
                      (10.2, 'D3', 3.8), (10.3, 'A3', 3.6), (14.4, 'D3', 2.6), (14.5, 'A3', 2.4)]:
        put(m, carnyx(note(nm), d, 0.4), at)
    put(m, cymbal(3.5, 0.1, swell=1.5), 11.0)
    return fin(m, (1.6, 0.25))


def german_war():
    """Germanic tribes: big hide drums in a heavy three, the lur's two long notes, shields struck, the war band's tramp (no voices)."""
    m = blank(); beat = 0.42
    for i in range(int(D / beat)):
        put(m, drum(48, 1.3, 1.0 if i % 3 == 0 else 0.45), i * beat)
        if i % 3 == 2: put(m, shield(0.3), i * beat)
    for at in (1.0, 5.4, 9.8, 14.2):
        put(m, horn(note('D3'), 1.6, 0.42), at); put(m, horn(note('A2'), 2.2, 0.42), at + 1.7); put(m, horn(note('D2'), 2.2, 0.2), at + 1.7)
    m += tramp(D, 90, 30, 0.35)
    return fin(m, (2.2, 0.3))


# film_intro_<style>.wav: the style names GameFilm.MUSIC_STYLES uses (Mark's sample number in brackets)
STYLES = [
    ('rome', legion_cornua),            # 01
    ('sparta', spartan_embateria),      # 05
    ('macedon', macedonian_salpinx),    # 07
    ('successors', hellenistic_court),  # 08
    ('carthage_pipes', punic_pipes),    # 09
    ('carthage_war', carthage_war),     # 10
    ('persia_horns', persian_karnay),   # 11
    ('persia_reed', persian_reed),      # 12
    ('steppe_riders', steppe_riders),   # 13
    ('steppe_drone', steppe_drone),     # 14
    ('india', indian_pipe),             # 20
    ('numidia', numidian_flute),        # 22
    ('gaul', gaul_war),                 # new, instruments only
    ('german', german_war),             # new, instruments only
]

if __name__ == '__main__':
    out = sys.argv[1] if len(sys.argv) > 1 else 'art'; os.makedirs(out, exist_ok=True)
    only = sys.argv[2:]
    for k, (name, fn) in enumerate(STYLES):
        if only and name not in only: continue
        rng = np.random.default_rng(3011 + k)   # each piece its own seed, so one can be made again alone
        write(os.path.join(out, 'film_intro_' + name + '.wav'), fn()); print('wrote film_intro_' + name, flush=True)
