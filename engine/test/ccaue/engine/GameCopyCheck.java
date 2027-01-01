// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.engine;

import java.util.*;

/** Game.copy() against the real game: random games of every ready scenario (Epic with the newest options too); at
 *  random steps a copy is taken and then fed every later step as recorded; at the end its log, record and decision
 *  must equal the original's, and the copy must not have changed the original. Also times copy against replay.
 *    java -cp build/mod:<out> ccaue.engine.GameCopyCheck [games] */
public final class GameCopyCheck {
  public static void main(String[] a) {
    int games = a.length > 0 ? Integer.parseInt(a[0]) : 1, fails = 0, copies = 0, nulls = 0;
    long tc = 0, tr = 0; int timed = 0;
    String only = a.length > 1 ? a[1] : null;   // optional: the codes to check (a pattern); the whole catalogue takes hours
    for (String code : ccaue.ui.Scenarios.all().keySet()) for (int k = 0; k < games; k++) {
      if (only != null && !code.matches(only)) continue;
      Scenario sc;
      try { sc = Scenario.parse(ccaue.ui.Scenarios.text(code)); } catch (RuntimeException e) { continue; }
      if (!sc.ready()) continue;
      Random r = new Random(k * 31L + code.hashCode());
      Game g = new Game(sc, r);
      Set<String> opts = new TreeSet<>(); if (g.board.isEpic()) { opts.add(Epic.SEQ); opts.add(Epic.SIM); if (k % 2 == 1) opts.add("PLAYERS:6"); }
      try {
        g.start(opts);
        RandomPlayer pl = new RandomPlayer(r);
        List<Game> shadows = new ArrayList<>();
        int steps = 0, rejects = 0;
        while (g.phase() != Game.Phase.OVER && steps < 20000) {
          if (r.nextInt(150) == 0 && shadows.size() < 6) {
            String before = String.join("\n", g.log()) + g.decision();
            long t0 = System.nanoTime(); Game c = g.copy(); long t1 = System.nanoTime();
            if (c == null) nulls++; else {
              copies++; shadows.add(c);
              if (timed < 40) { Game.replay(sc, g.encodedHistory()); tc += t1 - t0; tr += System.nanoTime() - t1; timed++; }
              if (!(String.join("\n", c.log()) + c.decision()).equals(before)) throw new IllegalStateException("copy differs at once");
            }
          }
          Action x = pl.choose(g);
          try { g.apply(x); rejects = 0; } catch (IllegalArgumentException e) { if (++rejects > 300) throw new IllegalStateException("stuck"); continue; }
          steps++;
          String rec = g.encodedHistory().get(g.historySize() - 1);
          for (Game c : shadows) c.applyRecorded(Action.decode(rec));
        }
        for (Game c : shadows) {
          if (!c.log().equals(g.log())) throw new IllegalStateException("copy's log differs");
          if (!c.encodedHistory().equals(g.encodedHistory())) throw new IllegalStateException("copy's record differs");
          if (!String.valueOf(c.decision()).equals(String.valueOf(g.decision()))) throw new IllegalStateException("copy's decision differs");
        }
        Game rep = Game.replay(sc, g.encodedHistory());
        if (!rep.log().equals(g.log())) throw new IllegalStateException("replay differs (the copy changed the original?)");
      } catch (Throwable e) { fails++; System.out.println("FAIL " + code + " game " + k + ": " + e); if (fails <= 2) e.printStackTrace(System.out); }
    }
    System.out.printf(Locale.ROOT, "copies %d (none while a step was half done: %d); copy %.2f ms, replay %.1f ms on average%n", copies, nulls, tc / 1e6 / Math.max(1, timed), tr / 1e6 / Math.max(1, timed));
    System.out.println(fails == 0 ? "GAME COPY OK" : fails + " FAILED"); if (fails == 0) System.out.println("ALL OK");   // tools/test-all.sh
    if (fails > 0) System.exit(1);
  }
}
