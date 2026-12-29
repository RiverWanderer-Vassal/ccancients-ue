#!/usr/bin/env python3
"""Sharp player aids from GMT's 2018 high-resolution PDFs (Mark, 29 Dec 2026: "the whole player aid in tip-top
resolution, easily zoomed in"). Replaces the 800-pixel scans of the v4 module for the base game's sheets:

  aid_ref_1.jpg .. aid_ref_4.jpg  the CCA Reference card (2018 HiRes, 4 pages), trimmed to the 8.5 x 11 in page
  aid_terrain.jpg                 the Terrain chart (CCA_terrain_V1.1)
  aid_qrs_1.jpg .. aid_qrs_9.jpg  Tony Langston's Community army quick reference and terrain sheets (CCA_Base_QRS7,
                                  2019; author named in the PDF, no terms printed on it), at 250 dpi

at 300 dpi (2550 px wide). The PDFs are in the private art-gmt repo, cc-ancients/sources/rules.

  python3 -I tools/make_ref_aids.py <art-gmt>/cc-ancients/sources/rules art
"""
import sys, os
import pymupdf

src, out = sys.argv[1], sys.argv[2]
os.makedirs(out, exist_ok=True)
DPI = 300
ref = pymupdf.open(os.path.join(src, "CCA Reference card-2018 HiRes.pdf"))
for i, p in enumerate(ref):   # printer's marks outside the 8.5 x 11 in page, centred on the 660 x 846 pt sheet
    clip = pymupdf.Rect((p.rect.width - 612) / 2, (p.rect.height - 792) / 2, (p.rect.width + 612) / 2, (p.rect.height + 792) / 2)
    p.get_pixmap(dpi=DPI, clip=clip).save(os.path.join(out, "aid_ref_%d.jpg" % (i + 1)), jpg_quality=90)
ter = pymupdf.open(os.path.join(src, "CCA_terrain_V1.1.pdf"))
ter[0].get_pixmap(dpi=DPI).save(os.path.join(out, "aid_terrain.jpg"), jpg_quality=90)
qrs = pymupdf.open(os.path.join(src, "CCA_Base_QRS7.pdf"))
for i, p in enumerate(qrs):
    p.get_pixmap(dpi=250).save(os.path.join(out, "aid_qrs_%d.jpg" % (i + 1)), jpg_quality=90)
print("made aid_ref_1..%d.jpg and aid_terrain.jpg in %s" % (len(ref), out))
