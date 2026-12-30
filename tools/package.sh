#!/bin/bash
# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
# Build build/CCAncientsUltimate.vmod: engine + UI + VASSAL classes, scenarios, i18n, art (as built by build_art.py,
# copied unchanged), buildFile, moduledata, CHANGELOG, CREDITS, LICENSE; and the full source as a private git bundle beside
# it. The module carries no source code (Mark, 12 Nov 2026, #29): a check after packaging fails the build if any gets in.
#   tools/package.sh [version]          (commit first: the bundle holds the committed history)
#   tools/package.sh [version] --guest  the Guest Module (#20), build/CCAncientsUltimate-Guest.vmod: the same code, name
#     and version WITHOUT the set-up code (ccaue/vassal/Setup, the stand-alone runner) and without the playable scenario
#     library; it carries a browse catalogue instead (headers, notes, preview pictures; tools/java BrowseCatalogue) (Mark,
#     14 Nov 2026). A check fails the build if any set-up class or any playable scenario gets in. No bundle.
#     Since 0.1.115 the Guest is the former Guest Lite, the only Guest build (Mark, 21 Nov 2026: "It's the only guest we're
#     doing now, so drop the lite"; first Mark, 20 Nov 2026: "the absolute minimum needed to join a game, and the basic
#     Help and About"): also without the browse catalogue, its map cache (ccaue/ui/MapCache, whose absence is
#     Edition.LITE) and the box covers (ccaue/ui/Boxes, art/box_*.jpg). Front page: Join, Open, Tutorial, Quit; Help:
#     Player Aids, Tutorial, Report an issue, Privacy, About. --guest-lite is the same build (the old name).
#   Runs on Linux and macOS (sed -i with a suffix; LoadCheck only where xvfb-run is).
set -e
ROOT=$(cd "$(dirname "$0")/.." && pwd); V=${VASSAL_LIB:-$("$(dirname "$0")/vassal-lib.sh")}
bash "$ROOT/tools/jdk-check.sh" engine vassal core || exit 1   # no JDK internals in what the module ships (core v0.39.6; cc-ue-issues #70)
(cd "$ROOT" && python3 -I tools/standards_check.py) || exit 1   # core's register of checkable standards (v0.163.0); standards-owed.txt only shrinks
VER=${1:-0.0.1}; GUEST=""; LITE=""; { [ "$2" = "--guest" ] || [ "$2" = "--guest-lite" ]; } && GUEST=1 && LITE=1
# the scenarios the Guest lists (Mark, 16 Nov 2026): the first, and this season's MF Epic battles MF16-MF22
GUEST_SCENARIOS='^(001|MF1[6-9]_.*|MF2[0-2]_.*)$'
OUT=CCAncientsUltimate.vmod; [ -n "$GUEST" ] && OUT=CCAncientsUltimate-Guest.vmod
[ -d "$ROOT/art" ] || { echo "art/ missing: run python3 -I tools/build_art.py <v4 module dir> art"; exit 1; }
# the Module's About image (buildFile aboutImage): drawn here from the base box cover when art/ has none, so no build
# needs a manual step (Mark, 22 Nov 2026)
[ -f "$ROOT/art/ue_tile.png" ] || python3 "$ROOT/tools/build_ue_tile.py" "$ROOT/art/box_base.jpg" "$ROOT/art/ue_tile.png" || { echo "art/ue_tile.png missing and could not be drawn from art/box_base.jpg (the buildFile names it as the About image)"; exit 1; }
[ -f "$ROOT/art/snd_luck_good.wav" ] && [ -f "$ROOT/art/snd_luck_bad.wav" ] && [ -f "$ROOT/art/snd_first_strike.wav" ] || python3 "$ROOT/tools/make_luck_sounds.py" "$ROOT/art" || exit 1
[ -f "$ROOT/art/snd_machine.wav" ] || python3 "$ROOT/tools/make_machine_sounds.py" "$ROOT/art" || exit 1
[ -f "$ROOT/art/film_intro_east.wav" ] && [ -f "$ROOT/art/snd_march.wav" ] || python3 -I "$ROOT/tools/make_film_music.py" "$ROOT/art" || exit 1   # the films' music and the march (made from nothing)
[ -f "$ROOT/art/film_intro_german.wav" ] || python3 -I "$ROOT/tools/make_martial_music.py" "$ROOT/art" || exit 1   # the cultures' intro pieces (Mark, 30 Nov 2026)
[ -f "$ROOT/art/snd_hit_thud.wav" ] && [ -f "$ROOT/art/snd_elim_horn.wav" ] && [ -f "$ROOT/art/snd_banner_chime.wav" ] || python3 "$ROOT/tools/make_hit_sounds.py" "$ROOT/art" || exit 1
[ -f "$ROOT/art/bow_icon.png" ] || { echo "art/bow_icon.png missing (the bow icon): run python3 -I tools/build_bow_icon.py <iCloud CCUE/CCA/src/marker-bow.png> art/bow_icon.png"; exit 1; }
[ -f "$ROOT/art/v43tb_clocks.png" ] || { echo "art/v43tb_*.png missing (the Classic Vassal toolbar icons): run python3 -I tools/v43_toolbar_art.py <the v4.3 module, CCAncientsV4-3-34.vmod> art"; exit 1; }
sed -i.bak "s/public static final String VERSION = \"[^\"]*\"/public static final String VERSION = \"$VER\"/" "$ROOT"/vassal/src/ccaue/vassal/CCAUEModule.java && rm -f "$ROOT"/vassal/src/ccaue/vassal/CCAUEModule.java.bak
rm -rf "$ROOT"/build/mod "$ROOT"/build/vmod && mkdir -p "$ROOT"/build/mod "$ROOT"/build/vmod/images "$ROOT"/build/vmod/art
javac -Xlint:-options --release 11 -cp "$V/*" -d "$ROOT"/build/mod @<(find "$ROOT"/engine/src "$ROOT"/core "$ROOT"/vassal/src -name '*.java' | sed 's/.*/"&"/') 2>&1 | grep -v "Picked up\|^Note" || true
# the silent sound stand-ins for the hidden v4.3 player (core's vassal/hush, copied to vassal/hush), kept in the module
# as ccaue/vassal/hush/*.bin so the player's own Vassal never loads them
rm -rf "$ROOT"/build/hush && mkdir -p "$ROOT"/build/hush "$ROOT"/build/mod/ccaue/vassal/hush && javac -Xlint:-options --release 11 -cp "$V/*" -d "$ROOT"/build/hush @<(find "$ROOT"/vassal/hush -name '*.java' | sed 's/.*/"&"/') 2>&1 | grep -v "Picked up" || true
for c in "$ROOT"/build/hush/VASSAL/tools/*.class; do cp "$c" "$ROOT"/build/mod/ccaue/vassal/hush/$(basename "$c" .class).bin; done
compgen -G "$ROOT/engine/src/ccaue/scenarios/*.txt" >/dev/null && [ -f "$ROOT"/vassal/src/ccaue/ui/ccnet_logo.png ] || bash "$ROOT"/tools/get-scenarios.sh
mkdir -p "$ROOT"/build/mod/ccaue/i18n "$ROOT"/build/mod/ccaue/scenarios "$ROOT"/build/mod/ccaue/lessons
cp "$ROOT"/engine/src/ccaue/lessons/*.txt "$ROOT"/build/mod/ccaue/lessons/   # the tutorial (both builds: the Guest has it too)
cp "$ROOT"/engine/src/ccaue/i18n/*.properties "$ROOT"/build/mod/ccaue/i18n/
cp "$ROOT"/vassal/src/ccaue/ui/*.png "$ROOT"/build/mod/ccaue/ui/   # small UI pictures of our own (the commandsandcolors.net logo)
cp "$ROOT"/engine/src/ccaue/scenarios/*.txt "$ROOT"/engine/src/ccaue/scenarios/*.tsv "$ROOT"/build/mod/ccaue/scenarios/
cp -r "$ROOT"/build/mod/ccaue "$ROOT"/build/mod/ccue "$ROOT"/build/vmod/   # the game and the shared core (ccue.*)
if [ -n "$GUEST" ]; then   # the Guest Module: no set-up code, no playable library; the browse catalogue instead
  rm -rf "$ROOT"/build/vmod/ccaue/scenarios "$ROOT"/build/vmod/ccaue/vassal/Setup*.class "$ROOT"/build/vmod/ccaue/ui/Standalone*.class
  # no computer players in the Guest (Mark, 16 Nov 2026): the game's bots, their rules adapter, the random player and core's
  # search and learning code; core's seat interfaces (Bot, Coaching, Rules) stay so the seat code links
  rm -f "$ROOT"/build/vmod/ccaue/engine/HeuristicBot*.class "$ROOT"/build/vmod/ccaue/engine/TurnPlanner*.class "$ROOT"/build/vmod/ccaue/engine/AiRules*.class "$ROOT"/build/vmod/ccaue/engine/RandomPlayer*.class "$ROOT"/build/vmod/ccaue/vassal/ComputerPlayers*.class
  for c in Lookahead Fit Features Match Cases Record Candidate Guard Search TrainingData AiReply RulesSoak; do rm -f "$ROOT"/build/vmod/ccue/ai/$c.class "$ROOT"/build/vmod/ccue/ai/$c\$*.class; done
  if [ -n "$LITE" ]; then   # the Guest: no scenario catalogue and no box covers (the art, below). Its classes stay: the
    # front page and About call Boxes, and deleting its classes left every Guest player without a front page (0.1.106 to
    # 0.1.121, cc-ue-issues #42-#66). A Guest removes data, not classes.
    :
  else
  rm -rf "$ROOT"/build/browsetool && mkdir -p "$ROOT"/build/browsetool
  javac -Xlint:-options -nowarn --release 11 -cp "$ROOT/build/mod:$V/*" -d "$ROOT"/build/browsetool @<(find "$ROOT"/tools/java -name '*.java' | sed 's/.*/"&"/') 2>&1 | grep -v "Picked up\|^Note" || true
  (cd "$ROOT" && java -Djava.awt.headless=true -cp "$ROOT/build/browsetool:$ROOT/build/mod:$V/*" ccaue.ui.BrowseCatalogue "$ROOT"/engine/src/ccaue/scenarios "$ROOT"/art "$ROOT"/build/vmod/ccaue/browse "$GUEST_SCENARIOS" 2>&1 | grep -v "Picked up")
  fi
fi
# pictures in art/, sounds in sounds/ (core standards, "Art outside images/"): VASSAL slices every picture in images/ into
# tiles on a new version's first opening, and the module reads its pictures itself, so images/ keeps only what VASSAL
# shows: the About picture and the buildFile's aboutImage (Mark, 25 Nov 2026)
cp "$ROOT"/art/* "$ROOT"/build/vmod/art/
mkdir -p "$ROOT"/build/vmod/sounds && mv "$ROOT"/build/vmod/art/*.wav "$ROOT"/build/vmod/sounds/ && { mv "$ROOT"/build/vmod/art/*.mp3 "$ROOT"/build/vmod/sounds/ 2>/dev/null || true; }   # sounds in sounds/ (core repo standard; VASSAL warned about .wav in images/)
for f in about.png ue_tile.png; do if [ -f "$ROOT"/build/vmod/art/$f ]; then mv "$ROOT"/build/vmod/art/$f "$ROOT"/build/vmod/images/; fi; done
[ -n "$LITE" ] && rm -f "$ROOT"/build/vmod/art/box_*.jpg
# no GMT rule book, playbook or CDG Solo System PDF in the module (GMT's Fan Creation Policy; Mark, 12 Dec 2026): Help ›
# Rules opens GMT's published copies
find "$ROOT"/build/vmod -iname '*.pdf' -print -delete | sed 's|^|left out: |'
sed "s/@VERSION@/$VER/" "$ROOT"/module/buildFile.xml > "$ROOT"/build/vmod/buildFile.xml
sed "s/@VERSION@/$VER/; s/@DATE@/$(date +%s)000/" "$ROOT"/module/moduledata > "$ROOT"/build/vmod/moduledata
if [ -n "$GUEST" ]; then   # Mark, 15 Nov 2026
  D="Taking Ancients fun to another level! (Guest)"
  sed -i.bak "s|<description>[^<]*</description>|<description>$D</description>|" "$ROOT"/build/vmod/moduledata && rm -f "$ROOT"/build/vmod/moduledata.bak
  # the library lists it by its own name (core standards, "The Guest Module"; Mark, 21 Nov 2026): a localized <name> per
  # VASSAL language; the plain <name> and the buildFile's name stay the full module's, so saves match
  N="Guest"
  # awk, not sed: macOS sed has no "\n" in a replacement and no bare -i (0.1.260 on the iMac, 1 Dec 2026)
  awk -v n="Commands &amp; Colors: Ancients - Ultimate Edition for Vassal ($N)" '{ print } /^  <name>[^<]*<\/name>$/ { split("en da de es fr it ja ko nl pl zh", L, " "); for (i = 1; i <= 11; i++) print "  <name lang=\"" L[i] "\">" n "</name>" }' \
    "$ROOT"/build/vmod/moduledata > "$ROOT"/build/vmod/moduledata.tmp && mv "$ROOT"/build/vmod/moduledata.tmp "$ROOT"/build/vmod/moduledata
fi
rm -f "$ROOT"/build/$OUT
# the full licence texts travel with every copy of the module (LICENSE-FAN-MODULE.md, section 1.4; Mark, 12 Dec 2026)
(cd "$ROOT"/build/vmod && cp "$ROOT"/module/CHANGELOG.txt "$ROOT"/module/CREDITS.txt "$ROOT"/module/LICENSE.txt "$ROOT"/LICENSE-FAN-MODULE.md "$ROOT"/LICENSE-LGPL-2.1.txt . && zip -qr -X ../$OUT buildFile.xml moduledata images art sounds ccaue ccue CHANGELOG.txt CREDITS.txt LICENSE.txt LICENSE-FAN-MODULE.md LICENSE-LGPL-2.1.txt)
ls -la "$ROOT"/build/$OUT
# No source in the module: no .java file, nothing under src/ or docs/ (javac's default debug lines are kept, so stack
# traces in bug reports still name classes, methods and lines).
BAD=$(unzip -Z1 "$ROOT"/build/$OUT | grep -E '\.java$|^src/|^docs/' || true)
[ -z "$BAD" ] || { echo "SOURCE IN MODULE, build refused:"; echo "$BAD" | head; rm -f "$ROOT"/build/$OUT; exit 1; }
echo "no source in the module: OK"

# Load it as a player would (VASSAL's own class loader, nothing on the classpath): the edition must be the one built.
if command -v xvfb-run >/dev/null 2>&1; then
  # -Dccue.dockNamed=1: never the Mac Dock-name restart (core DockName, 0.1.322), which would print the LOADCHECK lines in the restarted copy only
  mkdir -p "$ROOT"/build/loadcheck && javac -nowarn -cp "$V/*" -d "$ROOT"/build/loadcheck "$ROOT"/harness/loadcheck/LoadCheck.java 2>&1 | grep -v "Picked up" || true
  LC=$(cd /tmp && timeout 180 xvfb-run -a java -Dccue.dockNamed=1 -Duser.home=$(mktemp -d) -cp "$V/*:$ROOT/build/loadcheck" LoadCheck "$ROOT"/build/$OUT 2>&1 | grep LOADCHECK)
  echo "$LC"
  WANT="GUEST false"; [ -n "$GUEST" ] && WANT="GUEST true"
  echo "$LC" | grep -q "$WANT" || { echo "WRONG EDITION UNDER VASSAL'S LOADER, build refused"; rm -f "$ROOT"/build/$OUT; exit 1; }
  echo "$LC" | grep -q "LOADCHECK PAGES OK" || { echo "THE FRONT PAGE OR ABOUT FAILED UNDER VASSAL'S LOADER, build refused"; rm -f "$ROOT"/build/$OUT; exit 1; }
fi
if [ -n "$GUEST" ]; then   # the Guest Module can set up nothing: no set-up class, no playable scenario
  BAD=$(unzip -Z1 "$ROOT"/build/$OUT | grep -E '^ccaue/scenarios/|^ccaue/vassal/Setup|^ccaue/ui/Standalone' || true)
  [ -z "$BAD" ] || { echo "SET-UP CODE OR SCENARIO LIBRARY IN THE GUEST MODULE, build refused:"; echo "$BAD" | head; rm -f "$ROOT"/build/$OUT; exit 1; }
  PLAYABLE=$(unzip -p "$ROOT"/build/$OUT 'ccaue/browse/*.txt' 2>/dev/null | grep -cE '^(unit|leader|terrain|river|tile):' || true)
  [ "$PLAYABLE" = "0" ] || { echo "PLAYABLE SCENARIO LINES IN THE GUEST MODULE ($PLAYABLE), build refused"; rm -f "$ROOT"/build/$OUT; exit 1; }
  echo "Guest Module: no set-up code, no playable scenarios: OK"
  if [ -n "$LITE" ]; then   # the Guest browses nothing: no catalogue and no box covers (data only: its classes stay, 0.1.122)
    BAD=$(unzip -Z1 "$ROOT"/build/$OUT | grep -E '^ccaue/browse/|^(images|art)/box_' || true)
    [ -z "$BAD" ] || { echo "BROWSING OR BOX COVERS IN THE GUEST MODULE, build refused:"; echo "$BAD" | head; rm -f "$ROOT"/build/$OUT; exit 1; }
    echo "Guest Module: no browsing, no box covers: OK"
  fi
  exit 0
fi
(cd "$ROOT" && git bundle create -q "$ROOT"/build/ccaue-src.bundle --all) && ls -la "$ROOT"/build/ccaue-src.bundle
# the release guide (cc-ue-core docs/release-guide.md; Mark, 24 Nov 2026): the module description and reuse guide,
# build/<Module>-Guide.md, written from the source and the module just built; delivered beside the .vmod
python3 -I "$ROOT/tools/release_guide.py" "$VER"
