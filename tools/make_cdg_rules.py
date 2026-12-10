#!/usr/bin/env python3
"""Help > Rules > Solo Rules (CDG) (Mark, 29 Nov 2026: "include a link to the solo rules and relevant player sheet
(combined) ... for a CCA epic playing CDGSM style ... the basic CDGSM rules and the play sheet for CCA Epic"): GMT's
CDG Solo System Rules Summary joined with this game's playsheet, one PDF per format; each pack's Rules Summary with its
own playsheets (the two differ only in the paragraph on the "!!" symbol). The pages are copied as they are (poppler's
pdfseparate / pdfunite: no recompression). GMT material: art/ is git-ignored, and tools/package.sh leaves the PDFs out
of the Guest (the menu item opens GMT's own published PDFs there).

Sources (GMT's published PDFs; also iCloud CCUE/videos/art/cdg-solo-pack1|2 and the project's ccn-howto/cdg-solo-pack1|2):
  pack 1: CDG_Solo_System_Rules.pdf, Playsheets_Pack_1.pdf (C&C Ancients: pages 11-12)
          https://gmtwebsiteassets.s3.us-west-2.amazonaws.com/CDG_SoloSystem/
  pack 2: CDG_Solo_Pack2_Final_Rules.pdf, CDG_Solo_System_Pack2_Playsheets.pdf (EPIC Ancients II: pages 1-2)
          https://gmtwebsiteassets.s3.us-west-2.amazonaws.com/CDG_Solo_Pack2/

Usage: make_cdg_rules.py <pack 1 folder> <pack 2 folder> <art dir>   (needs poppler-utils)
Writes <art>/cdg_rules_cca.pdf (standard battles) and <art>/cdg_rules_cca_epic.pdf (Epic).
"""
import os, subprocess, sys, tempfile

p1, p2, art = sys.argv[1], sys.argv[2], sys.argv[3]
jobs = (('cdg_rules_cca.pdf', os.path.join(p1, 'CDG_Solo_System_Rules.pdf'), os.path.join(p1, 'Playsheets_Pack_1.pdf'), 11),
        ('cdg_rules_cca_epic.pdf', os.path.join(p2, 'CDG_Solo_Pack2_Final_Rules.pdf'), os.path.join(p2, 'CDG_Solo_System_Pack2_Playsheets.pdf'), 1))
with tempfile.TemporaryDirectory() as tmp:
    for out, rules, sheets, first in jobs:
        pages = []
        for p in (first, first + 1):
            f = os.path.join(tmp, '%s-%d.pdf' % (out, p))
            subprocess.run(['pdfseparate', '-f', str(p), '-l', str(p), sheets, f], check=True)
            pages.append(f)
        subprocess.run(['pdfunite', rules] + pages + [os.path.join(art, out)], check=True)
        print(out, os.path.getsize(os.path.join(art, out)))
