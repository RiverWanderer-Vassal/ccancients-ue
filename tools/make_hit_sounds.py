#!/usr/bin/env python3
# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
"""Hit, elimination and banner sounds for the battle films (Mark, 24 Nov 2026, chose option B of three samples): a soft low
thud for each block lost, a quieter collapse with a short low horn note for a unit eliminated, and a light chime as the
won banner lands in the winning side's bar. Made with ffmpeg; the collapse from the module's own snd_collapse.wav.

    python3 tools/make_hit_sounds.py <art dir>

Writes <art>/snd_hit_thud.wav, snd_elim_horn.wav and snd_banner_chime.wav (mono, 44.1 kHz)."""
import os, subprocess, sys, tempfile

ART = sys.argv[1]
MONO = 'aformat=sample_rates=44100:channel_layouts=mono'
def ff(*a): subprocess.run(['ffmpeg', '-loglevel', 'error', '-y', *a], check=True)

with tempfile.TemporaryDirectory() as t:
    horn = os.path.join(t, 'horn.wav')
    ff('-f', 'lavfi', '-i', 'sine=f=70:d=0.35', '-f', 'lavfi', '-i', 'anoisesrc=d=0.35:c=brown:a=0.6:seed=331',
       '-filter_complex', f'[0][1]amix=inputs=2,lowpass=f=400,afade=t=out:st=0.02:d=0.33:curve=exp,volume=2.2,{MONO}',
       f'{ART}/snd_hit_thud.wav')
    ff('-f', 'lavfi', '-i', 'sine=f=110:d=0.9', '-f', 'lavfi', '-i', 'sine=f=165:d=0.9',
       '-filter_complex', f'[0][1]amix=inputs=2,lowpass=f=600,afade=t=in:d=0.08,afade=t=out:st=0.4:d=0.5,volume=0.6,{MONO}', horn)
    ff('-i', f'{ART}/snd_collapse.wav', '-i', horn, '-filter_complex',
       f'[0]lowpass=f=2200,volume=-4dB,{MONO}[a];[1]adelay=250[b];[a][b]amix=inputs=2:duration=longest:normalize=0',
       f'{ART}/snd_elim_horn.wav')
    ff('-f', 'lavfi', '-i', 'sine=f=880:d=0.6', '-f', 'lavfi', '-i', 'sine=f=1320:d=0.6',
       '-filter_complex', f'[0][1]amix=inputs=2,afade=t=out:st=0.02:d=0.58:curve=exp,volume=0.35,volume=14dB,{MONO}',
       f'{ART}/snd_banner_chime.wav')
