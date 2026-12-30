#!/bin/bash
# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
# Compile engine + UI + VASSAL classes into build/mod with the i18n bundles and scenarios (for tests and Standalone).
set -e
ROOT=$(cd "$(dirname "$0")/.." && pwd); V=${VASSAL_LIB:-$("$(dirname "$0")/vassal-lib.sh")}
rm -rf $ROOT/build/mod && mkdir -p $ROOT/build/mod
(cd "$ROOT" && python3 -I tools/standards_check.py) || exit 1   # core's register of checkable standards (v0.163.0); standards-owed.txt only shrinks
javac -Xlint:-options --release 11 -cp "$V/*" -d $ROOT/build/mod $(find $ROOT/engine/src $ROOT/core $ROOT/vassal/src -name '*.java') 2>&1 | grep -v "Picked up\|^Note" || true
# the silent sound stand-ins for the hidden v4.3 player (core's vassal/hush, copied to vassal/hush), kept in the module
# as ccaue/vassal/hush/*.bin so the player's own Vassal never loads them
rm -rf $ROOT/build/hush && mkdir -p $ROOT/build/hush $ROOT/build/mod/ccaue/vassal/hush && javac -Xlint:-options --release 11 -cp "$V/*" -d $ROOT/build/hush $(find $ROOT/vassal/hush -name '*.java') 2>&1 | grep -v "Picked up" || true
for c in $ROOT/build/hush/VASSAL/tools/*.class; do cp "$c" $ROOT/build/mod/ccaue/vassal/hush/$(basename "$c" .class).bin; done
compgen -G "$ROOT/engine/src/ccaue/scenarios/*.txt" >/dev/null && [ -f $ROOT/vassal/src/ccaue/ui/ccnet_logo.png ] || bash $ROOT/tools/get-scenarios.sh
mkdir -p $ROOT/build/mod/ccaue/i18n $ROOT/build/mod/ccaue/scenarios $ROOT/build/mod/ccaue/lessons
cp $ROOT/engine/src/ccaue/lessons/*.txt $ROOT/build/mod/ccaue/lessons/   # the tutorial (both builds: the Guest has it too)
cp $ROOT/engine/src/ccaue/i18n/*.properties $ROOT/build/mod/ccaue/i18n/
cp $ROOT/vassal/src/ccaue/ui/*.png $ROOT/build/mod/ccaue/ui/   # small UI pictures of our own (the commandsandcolors.net logo)
cp $ROOT/engine/src/ccaue/scenarios/*.txt $ROOT/engine/src/ccaue/scenarios/*.tsv $ROOT/build/mod/ccaue/scenarios/
