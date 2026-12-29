// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.engine;

import ccue.engine.Side;
import java.nio.file.*;
import java.util.*;

/** Core v0.143.0 PlayFlow in CCA: End turn before the draw (END_CONFIRM). Each turn waits for its player's End turn
 *  with the card not yet drawn; games without the option play on as before. Usage: PlayFlowTest <scenario files>. */
public final class PlayFlowTest {
  public static void main(String[] args) throws Exception {
    int pass = 0, fail = 0, turns = 0;
    for (String f : args) {
      String text = new String(Files.readAllBytes(Paths.get(f)), java.nio.charset.StandardCharsets.UTF_8);
      for (int seed = 1; seed <= 3; seed++) {
        Game g = new Game(Scenario.parse(text), new Random(seed));
        g.start(new TreeSet<>(Collections.singleton(Game.END_CONFIRM)));
        RandomPlayer rp = new RandomPlayer(new Random(seed));
        int asked = 0, steps = 0; String bad = null;
        while (g.phase() != Game.Phase.OVER && steps++ < 1500) {
          Decision d = g.decision();
          if (d == null) { bad = "no decision"; break; }
          if (d.kind == Decision.Kind.RESPOND && d.options.contains("END_TURN")) {
            asked++;
            if (d.options.size() != 1 || d.side != g.active()) { bad = "END_TURN decision " + d; break; }
            Side s = g.active(); int t = g.turn();
            g.apply(new Action(Action.Type.RESPOND, "END_TURN"));
            if (g.turn() == t && g.active() == s && g.phase() != Game.Phase.OVER && g.decision() != null && g.decision().options.contains("END_TURN")) { bad = "asked twice"; break; }
            continue;
          }
          Action a = rp.choose(g);
          try { g.apply(a); } catch (RuntimeException e) { /* a random pick the rules refuse: pick again */ }
        }
        turns += asked;
        if (bad == null && (asked > 0 || g.phase() == Game.Phase.OVER)) pass++; else { fail++; System.out.println("FAIL " + f + " seed " + seed + ": " + (bad != null ? bad : "never asked")); }
      }
      // without the option: never asked (games saved before play on as they were)
      Game g = new Game(Scenario.parse(text), new Random(7)); g.start();
      RandomPlayer rp = new RandomPlayer(new Random(7)); boolean asked = false;
      for (int i = 0; i < 400 && g.phase() != Game.Phase.OVER; i++) {
        Decision d = g.decision(); if (d != null && d.options.contains("END_TURN")) { asked = true; break; }
        try { g.apply(rp.choose(g)); } catch (RuntimeException e) { }
      }
      if (asked) { fail++; System.out.println("FAIL " + f + ": asked without the option"); } else pass++;
    }
    // hand corrections: a card drawn, one discarded at random, both logged and replayed the same
    if (args.length > 0) {
      String text = new String(Files.readAllBytes(Paths.get(args[0])), java.nio.charset.StandardCharsets.UTF_8);
      Game g = new Game(Scenario.parse(text), new Random(3)); g.start(new TreeSet<>(Collections.singleton(Game.END_CONFIRM)));
      int h0 = g.hand(Side.TOP).size(), d0 = g.discardPile().size();
      g.apply(new Action(Action.Type.OVERRIDE, "DRAW", "TOP", "test"));
      boolean ok = g.hand(Side.TOP).size() == h0 + 1;
      g.apply(new Action(Action.Type.OVERRIDE, "DISCARD", "TOP", "test"));
      ok &= g.hand(Side.TOP).size() == h0 && g.discardPile().size() == d0 + 1;
      Game r = Game.replay(g.scenario, g.encodedHistory());
      ok &= r.hand(Side.TOP).equals(g.hand(Side.TOP)) && r.discardPile().equals(g.discardPile());
      String last = g.log().get(g.log().size() - 1);
      if (ok) pass++; else { fail++; System.out.println("FAIL hand corrections: " + g.hand(Side.TOP) + " / " + r.hand(Side.TOP) + " " + last); }
      System.out.println("hand corrections: " + last);
    }
    System.out.println(fail == 0 ? "ALL OK (" + pass + " games, " + turns + " turns ended by their player)" : fail + " FAILED, " + pass + " passed");
    if (fail > 0) System.exit(1);
  }
}
