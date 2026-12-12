// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.engine;

import ccue.ai.*;
import ccue.engine.Side;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

/**
 * Paired games between two bots on one scenario, several at once (the turn planner's gate, 9 Dec 2026: TurnPlanner v the
 * frozen 0.1.301 bot on 309 Ilerda must score 60%). Game i is played twice, A on each side, with the same seed. Every game
 * must end and replay identically (core's Match).
 *
 *   java -Dai.plan.threads=1 -cp <classes> ccaue.engine.PlannerMatch <scenario code> <games per side> [A class] [B class] [seed0]
 *        (defaults: ccaue.engine.TurnPlanner v ccaue.engine.HeuristicBot0301; -Dgames.threads=N games at once, default 4;
 *        -Ddir=engine/src/ccaue/scenarios)
 */
public final class PlannerMatch {
  @SuppressWarnings("unchecked")
  static Bot<Game, Action> make(String cls) throws Exception { return (Bot<Game, Action>) Class.forName(cls).getDeclaredConstructor().newInstance(); }

  public static void main(String[] a) throws Exception {
    String code = a[0]; int n = Integer.parseInt(a[1]);
    String ca = a.length > 2 ? a[2] : "ccaue.engine.TurnPlanner", cb = a.length > 3 ? a[3] : "ccaue.engine.HeuristicBot0301";
    long s0 = a.length > 4 ? Long.parseLong(a[4]) : 0;
    Scenario sc = Scenario.parse(new String(Files.readAllBytes(Paths.get(System.getProperty("dir", "engine/src/ccaue/scenarios"), code + ".txt")), "UTF-8"));
    AiRules rules = new AiRules(); Match.Tally t = new Match.Tally();
    ExecutorService ex = Executors.newFixedThreadPool(Integer.getInteger("games.threads", 4));
    long t0 = System.currentTimeMillis(); List<Future<?>> fs = new ArrayList<>();
    for (Side as : Side.values()) for (int i = 0; i < n; i++) {
      final long seed = s0 + 1000L * (i + 1) + as.ordinal(); final Side aSide = as;
      fs.add(ex.submit(() -> {
        try {
          Game g = new Game(sc, new Random(seed)); g.start(new TreeSet<>());
          Map<Side, Bot<Game, Action>> seats = new EnumMap<>(Side.class);
          seats.put(aSide, new Guard<>(rules, make(ca))); seats.put(aSide.other(), new Guard<>(rules, make(cb)));
          Map<Side, Random> rand = new EnumMap<>(Side.class); rand.put(Side.TOP, new Random(seed * 7919 + 13)); rand.put(Side.BOTTOM, new Random(seed * 104729 + 3));
          Match.Outcome o = Match.play(rules, g, seats, rand, 20000, EnumSet.of(aSide), null);
          synchronized (t) { t.add(o, aSide, code + " A " + aSide + " seed " + seed); }
        } catch (Throwable e) { e.printStackTrace(); }
      }));
    }
    for (Future<?> f : fs) f.get();
    ex.shutdown();
    for (String p : t.problems) System.out.println("  " + p);
    double[] ci = t.interval();
    System.out.printf(Locale.ROOT, "%s: %s v %s: A won %d of %d (%.0f%%, 95%% %.0f-%.0f%%; as TOP %d/%d, as BOTTOM %d/%d), draws/unfinished %d, %d s%n", code,
      ca.replace("ccaue.engine.", ""), cb.replace("ccaue.engine.", ""), t.wins, t.games, 100 * t.score(), 100 * ci[0], 100 * ci[1],
      t.winsAs[0], t.gamesAs[0], t.winsAs[1], t.gamesAs[1], t.draws + t.stuck, (System.currentTimeMillis() - t0) / 1000);
    if (!t.clean()) System.exit(1);
  }
}
