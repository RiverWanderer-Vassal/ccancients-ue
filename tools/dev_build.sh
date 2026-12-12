#!/bin/bash
# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
# Compile engine + UI + VASSAL classes into build/mod with the i18n bundles and scenarios (for tests and Standalone).
set -e
ROOT=$(cd "$(dirname "$0")/.." && pwd); V=${VASSAL_LIB:-$("$(dirname "$0")/vassal-lib.sh")}
rm -rf $ROOT/build/mod && mkdir -p $ROOT/build/mod
javac -Xlint:-options --release 11 -cp "$V/*" -d $ROOT/build/mod $(find $ROOT/engine/src $ROOT/core $ROOT/vassal/src -name '*.java') 2>&1 | grep -v "Picked up\|^Note" || true
compgen -G "$ROOT/engine/src/ccaue/scenarios/*.txt" >/dev/null && [ -f $ROOT/vassal/src/ccaue/ui/ccnet_logo.png ] || bash $ROOT/tools/get-scenarios.sh
mkdir -p $ROOT/build/mod/ccaue/i18n $ROOT/build/mod/ccaue/scenarios $ROOT/build/mod/ccaue/lessons
cp $ROOT/engine/src/ccaue/lessons/*.txt $ROOT/build/mod/ccaue/lessons/   # the tutorial (both builds: the Guest has it too)
cp $ROOT/engine/src/ccaue/i18n/*.properties $ROOT/build/mod/ccaue/i18n/
cp $ROOT/vassal/src/ccaue/ui/*.png $ROOT/build/mod/ccaue/ui/   # small UI pictures of our own (the commandsandcolors.net logo)
cp $ROOT/engine/src/ccaue/scenarios/*.txt $ROOT/engine/src/ccaue/scenarios/*.tsv $ROOT/build/mod/ccaue/scenarios/
