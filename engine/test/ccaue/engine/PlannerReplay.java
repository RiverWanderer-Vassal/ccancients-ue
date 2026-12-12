// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.engine;

import ccue.ai.*;
import ccue.engine.Side;
import java.nio.file.*;
import java.util.*;

/**
 * The turn planner gives the same answers for the same game and Random, on one thread or several: plays games with
 * TurnPlanner on both sides and prints a hash of each game's record; at every card choice a second, fresh planner must
 * give the same card. Run it with -Dai.plan.threads=1 and =4: the hashes must match.
 *
 *   java -cp <classes> ccaue.engine.PlannerReplay [scenario code, default 309] [games, default 2]
 */
public final class PlannerReplay {
  public static void main(String[] a) throws Exception {
    String code = a.length > 0 ? a[0] : "309"; int n = a.length > 1 ? Integer.parseInt(a[1]) : 2;
    Scenario sc = Scenario.parse(new String(Files.readAllBytes(Paths.get(System.getProperty("dir", "engine/src/ccaue/scenarios"), code + ".txt")), "UTF-8"));
    int bad = 0;
    for (int i = 0; i < n; i++) {
      Game g = new Game(sc, new Random(500 + i)); g.start(new TreeSet<>());
      Map<Side, TurnPlanner> bots = new EnumMap<>(Side.class); Map<Side, Random> rand = new EnumMap<>(Side.class);
      for (Side s : Side.values()) { bots.put(s, new TurnPlanner()); rand.put(s, new Random(77 + i + 13 * s.ordinal())); }
      long h = 17; int steps = 0, cards = 0;
      while (g.phase() != Game.Phase.OVER && steps++ < 20000) {
        Decision d = g.decision(); if (d == null) break;
        long seed = rand.get(d.side).nextLong();
        Action act = bots.get(d.side).choose(g, new Random(seed));
        if (d.kind == Decision.Kind.PLAY_CARD) {
          cards++;
          Action again = new TurnPlanner().choose(g, new Random(seed));
          if (!String.valueOf(again).equals(String.valueOf(act))) { bad++; System.out.println("  DIFFERS game " + i + " step " + steps + ": " + act + " / " + again); }
        }
        try { g.apply(act); } catch (RuntimeException e) { g.apply(new RandomPlayer(new Random(seed)).choose(g)); }
        h = h * 31 + String.valueOf(act).hashCode();
      }
      System.out.printf(Locale.ROOT, "game %d: %d steps, %d card choices, winner %s, record hash %016x%n", i, steps, cards, g.winner(), h);
    }
    if (bad > 0) { System.out.println(bad + " card choices differ"); System.exit(1); }
  }
}
