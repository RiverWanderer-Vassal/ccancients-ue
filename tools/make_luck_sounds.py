#!/usr/bin/env python3
# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
"""The calls for an unusually lucky or unlucky battle roll (Mark, 23 Nov 2026: "Sound effects for super lucky or unlucky
rolls - not LCC ones. Only for spartacus and rally rolls if most of the dice are useless"), synthesised with the leader
calls' brass voice (tools/make_leader_sounds.py), so they carry no rights at all:

  snd_luck_good.wav  a bright rising call, "ta-ta-taaa" (G4 C5 E5 G5), the last note held
  snd_luck_bad.wav   a muted falling "wah wah wah waaah" (a sad trombone, a semitone down each time)
  snd_first_strike.wav  a sharp war-horn blast over a drum strike, for First Strike played (Mark, 23 Nov 2026: "Sound effect
                     when fs is played")

44.1 kHz mono 16-bit, as the module's other sounds.  Usage: make_luck_sounds.py <art dir>
"""
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from make_leader_sounds import brass, drum, mix, room, seq, wah, write  # noqa: E402
import numpy as np  # noqa: E402


def main(out):
    good = seq([brass(392.0, 0.12, bright=1.2, seed=41), brass(523.25, 0.12, bright=1.2, seed=42),
                brass(659.25, 0.12, bright=1.2, seed=43), brass(783.99, 0.62, bright=1.25, vib=0.01, seed=44)], gap=0.03)
    write(os.path.join(out, 'snd_luck_good.wav'), room(good, wet=0.25, length=0.6), peak=0.62)
    bad = seq([brass(233.08, 0.30, mute=wah(0.30), seed=51), brass(220.0, 0.30, mute=wah(0.30), seed=52),
               brass(207.65, 0.30, mute=wah(0.30), seed=53), brass(196.0, 1.0, vib=0.03, mute=wah(1.0, hi=2200), seed=54)], gap=0.05)
    write(os.path.join(out, 'snd_luck_bad.wav'), room(bad, wet=0.2, length=0.5), peak=0.62)
    horn = seq([brass(293.66, 0.09, bright=1.4, scoop=0.08, seed=61), brass(440.0, 0.55, bright=1.4, vib=0.008, scoop=0.05, seed=62)], gap=0.02)
    horn = horn / max(1e-9, np.max(np.abs(horn)))
    strike = mix(horn * 0.8, drum(0.6, seed=63) * 0.9, 0.0)
    write(os.path.join(out, 'snd_first_strike.wav'), room(strike, wet=0.22, length=0.6), peak=0.7)


if __name__ == '__main__':
    main(sys.argv[1] if len(sys.argv) > 1 else 'art')
