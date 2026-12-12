// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;
import ccue.engine.GameError;

import ccaue.engine.*;
import ccaue.engine.Action;
import java.util.*;
import javax.swing.*;

/**
 * Full auto (Quick setup, core v0.40.0; Mark, 22 Nov 2026): with AUTO_END_PHASE on, a movement or battle phase with
 * nothing left to do ends by itself straight after the player's own step through the panel; with it off it never does;
 * a step applied to the game directly (as a log or the other side's move arrives) never ends a phase.
 */
public final class AutoEndCheck {
  static int moveEnds, combatEnds, offHolds, directHolds;
  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccaue.art", "art"));
    for (ViewOptions.Opt o : new ViewOptions.Opt[] { ViewOptions.Opt.ANIMATION, ViewOptions.Opt.MOVE_ANIM, ViewOptions.Opt.SOUND, ViewOptions.Opt.BATTLE_CLOSEUP }) ViewOptions.setQuiet(o, false);
    for (String code : System.getProperty("codes", "001,002,003,004,005,006,007,008").split(","))
      for (int s = 0; s < Integer.getInteger("games", 3); s++) { run(code, s, true); run(code, s, false); }
    System.out.println("AUTO END " + (moveEnds > 0 && combatEnds > 0 && offHolds > 0 && directHolds > 0 ? "OK" : "FAIL too few cases") + ": movement ended " + moveEnds
        + ", battle ended " + combatEnds + "; held with the option off " + offHolds + ", held after a direct step " + directHolds);
    System.exit(moveEnds > 0 && combatEnds > 0 && offHolds > 0 && directHolds > 0 ? 0 : 1);
  }
  static boolean nothingLeft(Game g) {
    Decision d = g.decision(); if (d == null) return false;
    if (d.kind == Decision.Kind.MOVE) return d.pieces.isEmpty();
    if (d.kind == Decision.Kind.COMBAT && g.secondRoundDue() == null) { for (int id : d.pieces) if (!g.targets(g.piece(id)).isEmpty()) return false; return true; }
    return false;
  }
  static void run(String code, int seed, boolean on) throws Exception {
    ViewOptions.setQuiet(ViewOptions.Opt.AUTO_END_PHASE, on);
    Object[] h = new Object[3];
    SwingUtilities.invokeAndWait(() -> {
      Game g = new Game(Scenario.parse(Scenarios.text(code)), new Random(seed * 31 + code.hashCode()));
      Standalone s = new Standalone(g); GamePanel p = s.panel = new GamePanel(s);
      p.setSize(1440, 810); Standalone.layout(p); g.start(); p.refresh();
      h[0] = g; h[1] = p; h[2] = new RandomPlayer(new Random(seed + 7));
    });
    Game g = (Game) h[0]; GamePanel p = (GamePanel) h[1]; RandomPlayer rp = (RandomPlayer) h[2];
    Random coin = new Random(seed);
    for (int step = 0; step < 1500 && g.phase() != Game.Phase.OVER; step++) {
      boolean[] stop = new boolean[1]; Object[] st = new Object[3];
      SwingUtilities.invokeAndWait(() -> {
        Action ra = rp.choose(g); if (ra == null) { stop[0] = true; return; }
        if (ra.type == Action.Type.MOVES_DONE || ra.type == Action.Type.COMBAT_DONE) { try { g.apply(ra); } catch (GameError e) { } p.refresh(); return; }
        boolean viaPanel = coin.nextInt(3) > 0;
        Decision d0 = g.decision(); Decision.Kind k0 = d0 == null ? null : d0.kind;
        if (viaPanel) p.act(ra); else { try { g.apply(ra); } catch (GameError e) { return; } p.refresh(); }
        st[0] = viaPanel; st[1] = k0; st[2] = nothingLeft(g) ? g.historySize() : -1;
      });
      if (stop[0]) break;
      if (st[2] == null || (int) st[2] < 0) continue;
      SwingUtilities.invokeAndWait(() -> { });   // the panel's invokeLater runs
      SwingUtilities.invokeAndWait(() -> {
        int at = (int) st[2]; boolean via = (boolean) st[0];
        boolean ended = g.historySize() > at;
        String last = ended ? g.encodedHistory().get(at) : "";
        if (via && on) {
          if (!ended || !(last.startsWith("MOVES_DONE") || last.startsWith("COMBAT_DONE"))) { System.out.println("FAIL " + code + ": nothing left to do, but the phase did not end (" + g.decision().kind + ")"); System.exit(1); }
          if (last.startsWith("MOVES_DONE")) moveEnds++; else combatEnds++;
        } else {
          if (ended) { System.out.println("FAIL " + code + ": the phase ended by itself " + (on ? "after a direct step" : "with the option off") + ": " + last); System.exit(1); }
          if (on) directHolds++; else offHolds++;
        }
      });
    }
  }
}
