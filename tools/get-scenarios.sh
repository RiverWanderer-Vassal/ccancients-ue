#!/bin/bash
# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
# The scenario set-ups and notes are GMT Games' publisher material, so they are not in this public repository: they live in
# the private art repo (RiverWanderer-Vassal/art-gmt, cc-ancients/scenarios). This fetches them (a shallow, sparse clone into
# ${VASSAL_ART_CACHE:-~/.cache/vassal-module-art}/art-gmt, never under iCloud, Dropbox or Documents; run again to update),
# checks cc-ancients/MANIFEST.sha256, and copies them to engine/src/ccaue/scenarios/, which is git-ignored, so the build and the tests find them where
# they always did. Needs read access to art-gmt (the owner's account).
set -euo pipefail
cd "$(dirname "$0")/.."
REPO=RiverWanderer-Vassal/art-gmt; GAME=cc-ancients; SUB=$GAME/scenarios
CACHE=${VASSAL_ART_CACHE:-${XDG_CACHE_HOME:-$HOME/.cache}/vassal-module-art}; CACHE=${CACHE/#\~/$HOME}
case "$CACHE" in *"Mobile Documents"*|*[Dd]ropbox*|*/Documents/*|*/Documents) echo "refusing an art cache under iCloud, Dropbox or Documents: $CACHE"; exit 2;; esac
CLONE="$CACHE/art-gmt"; export GIT_TERMINAL_PROMPT=0
if [ ! -d "$CLONE/.git" ]; then
  mkdir -p "$CACHE"
  git clone -q --depth 1 --filter=blob:none --sparse "https://github.com/$REPO.git" "$CLONE"
  git -C "$CLONE" sparse-checkout set --no-cone "/$SUB/" "/$GAME/ui/" "/$GAME/i18n/" "/$GAME/MANIFEST.sha256" "/$GAME/sources/rules/CCA Reference card-2018 HiRes.pdf" "/$GAME/sources/rules/CCA_terrain_V1.1.pdf" "/$GAME/sources/rules/CCA_Base_QRS7.pdf" "/$GAME/sources/aids/"
else
  git -C "$CLONE" sparse-checkout add "/$SUB/" "/$GAME/ui/" "/$GAME/i18n/" "/$GAME/MANIFEST.sha256" "/$GAME/sources/rules/CCA Reference card-2018 HiRes.pdf" "/$GAME/sources/rules/CCA_terrain_V1.1.pdf" "/$GAME/sources/rules/CCA_Base_QRS7.pdf" "/$GAME/sources/aids/"
  git -C "$CLONE" fetch -q --depth 1 origin HEAD
  git -C "$CLONE" reset -q --hard FETCH_HEAD
fi
[ -d "$CLONE/$SUB" ] || { echo "no $SUB in $REPO"; exit 1; }
( cd "$CLONE/$GAME" && python3 - <<'PY'
import hashlib, os, sys
bad = n = 0
for line in open('MANIFEST.sha256', encoding='utf-8'):
    if not line.strip(): continue
    h, f = line.rstrip('\n').split(None, 1); f = f.lstrip('*').removeprefix('./')
    if not f.startswith(('scenarios/', 'ui/', 'i18n/')): continue
    n += 1
    if not os.path.isfile(f) or hashlib.sha256(open(f, 'rb').read()).hexdigest() != h:
        bad += 1; print('MANIFEST MISMATCH:', f)
if bad or not n: sys.exit(1)
print(f'manifest: {n} files match')
PY
)
mkdir -p engine/src/ccaue/scenarios
cp "$CLONE/$SUB"/* engine/src/ccaue/scenarios/
mkdir -p vassal/src/ccaue/ui
cp "$CLONE/$GAME/ui"/* vassal/src/ccaue/ui/
echo "scenarios: $(ls engine/src/ccaue/scenarios | wc -l) files from $SUB"
# the sharp player aids (GMT's 2018 sheets, Tony Langston's army sheets) rendered into art/ (needs PyMuPDF: pip3 install
# pymupdf); without them the module shows the v4 scans
if [ -d art ]; then
  python3 -I tools/make_ref_aids.py "$CLONE/$GAME/sources/rules" art || echo "WARNING: player aid sheets not rendered (pip3 install pymupdf), the v4 scans stay"
  # GMT's expansion reference cards: the sharp scans where there are any, and the Exp 3 and Epic sheets (29 Dec 2026)
  if [ -d "$CLONE/$GAME/sources/aids" ]; then cp "$CLONE/$GAME/sources/aids"/*.jpg art/ 2>/dev/null || true; fi
fi
# The scenarios' text in the module's languages (art-gmt cc-ancients/i18n): built into git-ignored bundles.
rm -rf tools/i18n/scen; mkdir -p tools/i18n/scen
if [ -d "$CLONE/$GAME/i18n" ]; then cp "$CLONE/$GAME/i18n"/*.scen.json tools/i18n/scen/ 2>/dev/null || true; fi
python3 tools/i18n/scen.py write >/dev/null && echo "scenario text: $(ls tools/i18n/scen | grep -vc "^en\.") languages from $GAME/i18n"
