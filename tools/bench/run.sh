#!/bin/bash
# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
# Responsiveness benchmark (cc-ue-core docs/responsiveness.md): replay a played game through real VASSAL clients.
#   tools/bench/run.sh quick|full <vmod with the art> <out dir> [plan] [extra -D... for the clients]
# quick: 3 clients (both CiCs and an observer), steps 400-600 (the late game). full: 9 clients, the whole game.
# The classes come from build/mod (tools/dev_build.sh first); the art and buildFile from the vmod (Mark's delivered
# module; GMT art is never committed). Shared parts (BenchDice, analyse.py, compare.py) come from a cc-ue-core clone
# beside this repo (CORE=... to point elsewhere). Needs xvfb-run. Then: python3 $CORE/tools/bench/compare.py
# tools/bench/baselines/<baseline>.json <out dir>/result.json
set -euo pipefail
MODE=${1:?quick or full}; VMOD=$(realpath "${2:?vmod}"); OUT=$(realpath -m "${3:?out dir}"); shift 3
ROOT=$(cd "$(dirname "$0")/../.." && pwd); CORE=${CORE:-$ROOT/../cc-ue-core}
PLAN=$ROOT/tools/bench/plans/issus-dcf127.tsv; if [ $# -gt 0 ] && [ -f "$1" ]; then PLAN=$(realpath "$1"); shift; fi
V=${VASSAL_LIB:-$("$ROOT/tools/vassal-lib.sh")}; MOD=$ROOT/build/mod
[ -f "$CORE/tools/bench/BenchDice.java" ] || { echo "No cc-ue-core clone with tools/bench at $CORE"; exit 2; }
[ -d "$MOD/ccaue" ] || { echo "Build first: tools/dev_build.sh"; exit 2; }
case $MODE in
  quick) SEATS=${SEATS:-"TOP:O BOTTOM:O OBS"}; RANGE=(-Dfrom=400 -Dto=600);;
  full)  SEATS=${SEATS:-"TOP:O BOTTOM:O TOP:L TOP:C TOP:R BOTTOM:L BOTTOM:C BOTTOM:R OBS"}; RANGE=();;
  *) echo "quick or full"; exit 2;;
esac
B=$OUT/classes; rm -rf "$OUT"; mkdir -p "$B" "$OUT/homes"
javac -nowarn -cp "$MOD:$V/*" -d "$B" "$ROOT/harness/CCAHarness.java" "$ROOT/tools/bench/BenchClient.java" "$CORE/tools/bench/BenchDice.java" 2>&1 | grep -v "Picked up\|^Note" || true
CP="$B:$MOD:$V/*:$VMOD"; N=$(echo $SEATS | wc -w); DPORT=${DPORT:-8787}
java -cp "$V/*" VASSAL.chat.node.Server -port ${PORT:-5051} -URL null > "$OUT/server.log" 2>&1 & SRV=$!
java -cp "$B:$MOD" -Dmodule=CCAue -Dlatency=${LATENCY:-150} BenchDice "$PLAN" $DPORT "$OUT/dicekey" > "$OUT/dice.log" 2>&1 & DICE=$!
trap 'kill $SRV $DICE 2>/dev/null || true' EXIT
for _ in $(seq 30); do [ -s "$OUT/dicekey" ] && break; sleep 1; done
KEY=$(cat "$OUT/dicekey"); URL=http://127.0.0.1:$DPORT; PIDS=()
for s in $SEATS; do
  h=$OUT/homes/${s/:/_}; mkdir -p "$h/.VASSAL/prefs"
  printf 'RealName=%s\nSecretName=pw-%s\n' "bench-${s/:/-}" "${s/:/-}" > "$h/.VASSAL/prefs/Commands_20__26__20_Colors_3A__20_Ancients_20_Ultimate_20_Edition"
  host=false; [ "$s" = "TOP:O" ] && host=true
  xvfb-run -a java -Xmx${XMX:-1g} -Duser.home="$h" -Dseat=$s -Dhost=$host -Ddir="$OUT" -Dclients=$N -Dseats="$SEATS" \
    -Dccue.diceUrl=$URL -Dccue.diceKey=$KEY -Dccaue.diceUrl=$URL -Dccaue.diceKey=$KEY ${RANGE[@]+"${RANGE[@]}"} "$@" \
    -cp "$CP" BenchClient "$VMOD" "$PLAN" > "$OUT/out-${s/:/_}.txt" 2>&1 & PIDS+=($!)
  [ "$s" = "TOP:O" ] && sleep 8
done
for p in "${PIDS[@]}"; do wait $p || true; done
python3 "$CORE/tools/bench/analyse.py" "$OUT" "${LABEL:-$MODE $(git -C "$ROOT" describe --always --dirty)}"
