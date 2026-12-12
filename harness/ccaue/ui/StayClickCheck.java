// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;
import ccue.engine.GameError;

import ccaue.engine.*;
import ccaue.engine.Board.*;
import ccaue.engine.Action;
import java.awt.event.*;
import java.util.*;
import javax.swing.*;

/**
 * Stay by a click (Mark, 19 Nov 2026): at a Momentum Advance, a cavalry's extra hex or a bonus Close Combat, a click on
 * the unit itself stays (DECLINE), and a click on another unit still to fight stays and picks that unit.
 */
public final class StayClickCheck {
  static int self, next, nextPicked;
  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccaue.art", "art"));
    for (ViewOptions.Opt o : new ViewOptions.Opt[] { ViewOptions.Opt.ANIMATION, ViewOptions.Opt.MOVE_ANIM, ViewOptions.Opt.SOUND, ViewOptions.Opt.BATTLE_CLOSEUP }) ViewOptions.setQuiet(o, false);
    String[] codes = System.getProperty("codes", "001,002,003,004,005,006,007,008,009,010,EPIC01").split(",");
    for (String code : codes) for (int s = 0; s < Integer.getInteger("games", 4); s++) run(code, s);
    System.out.println("STAY CLICK OK: " + self + " stays on the unit, " + next + " on the next unit (" + nextPicked + " picked it)");
    if (self == 0 || next == 0) { System.out.println("FAIL too few cases"); System.exit(1); }
    System.exit(0);
  }
  static void run(String code, int seed) throws Exception {
    Object[] h = new Object[3];
    SwingUtilities.invokeAndWait(() -> {
      Game g = new Game(Scenario.parse(Scenarios.text(code)), new Random(seed * 31 + code.hashCode()));
      Standalone s = new Standalone(g); GamePanel p = s.panel = new GamePanel(s);
      p.setSize(1440, 810); Standalone.layout(p); g.start(); p.refresh();
      h[0] = g; h[1] = p; h[2] = new RandomPlayer(new Random(seed + 7));
    });
    Game g = (Game) h[0]; GamePanel p = (GamePanel) h[1]; RandomPlayer rp = (RandomPlayer) h[2]; BoardCanvas b = p.board();
    Random pick = new Random(seed);
    for (int step = 0; step < 3000 && g.phase() != Game.Phase.OVER; step++) {
      boolean[] stop = new boolean[1];
      SwingUtilities.invokeAndWait(() -> {
        Decision d = g.decision();
        if (d != null && (d.kind == Decision.Kind.ADVANCE || d.kind == Decision.Kind.BONUS_ATTACK) && d.canDecline && pick.nextBoolean()) {
          Piece s = g.piece(d.subject); int n0 = g.historySize();
          List<Piece> others = new ArrayList<>();
          for (Piece q : g.pieces()) if (!q.gone && q.kind != null && q.side == s.side && q.ordered && q.id != s.id && q.hex != null && !d.hexes.contains(q.hex)) others.add(q);
          Piece target = !others.isEmpty() && pick.nextBoolean() ? others.get(pick.nextInt(others.size())) : s;
          click(b, target.hex);
          check(g.historySize() == n0 + 1 && g.encodedHistory().get(n0).startsWith("DECLINE"), code + ": a click on " + (target == s ? "the unit" : "the next unit") + " did not stay (" + d.kind + ")");
          if (target == s) self++; else { next++; Decision x = g.decision(); if (x != null && x.kind == Decision.Kind.COMBAT && x.pieces.contains(target.id)) { check(Objects.equals(b.selected, target.id), code + ": the next unit was not picked"); nextPicked++; } }
          return;
        }
        Action ra = rp.choose(g); if (ra == null) { stop[0] = true; return; }
        try { g.apply(ra); } catch (GameError e) { }
        p.refresh();
      });
      if (stop[0]) break;
    }
  }
  static void click(BoardCanvas b, Hex hex) {
    java.awt.geom.Point2D cp = b.centre(hex); int sx = (int) (b.ox + cp.getX() * b.scale), sy = (int) (b.oy + cp.getY() * b.scale);
    b.click(hex, new MouseEvent(b, MouseEvent.MOUSE_CLICKED, System.currentTimeMillis(), 0, sx, sy, 1, false, MouseEvent.BUTTON1));
  }
  static void check(boolean ok, String what) { if (!ok) { System.out.println("FAIL " + what); System.exit(1); } }
}
