#!/bin/bash
# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
# The live v4.3 bridge on a private Vassal server (no network needed):
#   tools/v43-bridge-test.sh <v4.3 .vmod> [UE .vmod] [seconds] [steps]
# With a UE .vmod: the real module (harness BridgeUe) hosts battle 001 through Join › Legacy (v4.3) and plays BOTTOM with
# the random player; else a hidden V4Room hosts. A second hidden V4Room (-Dv4room.auto) joins as the v4.3 player (TOP).
# V43_OPTS: more Java options for every player (e.g. -Dv4room.autoUndo=0.2: random steps taken back).
# Output in /tmp/v43bridge: ue.txt or host.txt, opp.txt; look for PROBLEM, refused, FAILED, OVERRIDE (a correction).
set -u
ROOT=$(cd "$(dirname "$0")/.." && pwd); V=${VASSAL_LIB:-$("$ROOT/tools/vassal-lib.sh")}
M=$1; UE=${2:-}; SECS=${3:-1200}; STEPS=${4:-150}
W=/tmp/v43bridge; rm -rf $W; mkdir -p $W/home/.VASSAL/prefs $W/h1 $W/h2
bash "$ROOT/tools/dev_build.sh" >/dev/null; cp -r "$ROOT/build/mod" $W/mod
javac -nowarn -cp "$W/mod:$V/*" -d $W/h "$ROOT/harness/ccaue/vassal/BridgeUe.java" 2>&1 | grep -v "Picked up" || true
PORT=$((5100 + RANDOM % 800))
java -cp "$V/*" VASSAL.chat.node.Server -port $PORT -URL null > $W/server.txt 2>&1 & SRV=$!
trap 'kill $SRV 2>/dev/null || true' EXIT
for _ in $(seq 30); do (echo > /dev/tcp/127.0.0.1/$PORT) 2>/dev/null && break; sleep 1; done
if [ -n "$UE" ]; then
  printf 'RealName=UE Host\nSecretName=pw-uehost\n' > "$W/home/.VASSAL/prefs/Commands_20__26__20_Colors_3A__20_Ancients_20_Ultimate_20_Edition"
  ( cd $W && timeout $((SECS+120)) xvfb-run -a -s "-screen 0 1920x1200x24" java -Xmx2g ${V43_OPTS:-} -Duser.home=$W/home -Dccaue.v4room.server=localhost:$PORT \
      -cp "$W/h:$V/*:$UE" ccaue.vassal.BridgeUe "$UE" "$M" 001 BOTTOM "bridge test" $STEPS $SECS 5 > $W/ue.txt 2>&1 ) & HOST=$!
else
  ( timeout $SECS xvfb-run -a -s "-screen 0 1920x1200x24" java ${V43_OPTS:-} -Duser.home=$W/h1 -Dv4play.hidden=true -Xmx2g -Dv4room.server=localhost:$PORT \
      -Dv4room.host=001 -Dv4room.side=BOTTOM -Dv4room.auto=1 -Dv4room.autoMax=$STEPS -cp "$W/mod:$V/*" ccaue.vassal.V4Room "$M" "UE Bottom" "bridge test" $W/host.vlog $W/stop > $W/host.txt 2>&1 ) & HOST=$!
fi
sleep 60
( timeout $SECS xvfb-run -a -s "-screen 0 1920x1200x24" java ${V43_OPTS:-} -Duser.home=$W/h2 -Dv4play.hidden=true -Xmx2g -Dv4room.server=localhost:$PORT \
    -Dv4room.side=TOP -Dv4room.auto=2 -Dv4room.autoMax=$STEPS -cp "$W/mod:$V/*" ccaue.vassal.V4Room "$M" "Opp Top" "bridge test" $W/opp.vlog $W/stop > $W/opp.txt 2>&1 ) &
wait $HOST; touch $W/stop; sleep 5
grep -h "BRIDGEUE\|PROBLEM\|refused\|FAILED\|OVERRIDE" $W/*.txt | head -40
