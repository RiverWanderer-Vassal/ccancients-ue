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
 * Flags on the board (Mark, 19 Nov 2026): at every flags decision in random games, each lit hex is where the retreat
 * really ends after ignoring the flags it says, one click there makes the whole answer and retreat, and a click on the unit
 * with one flag to ignore holds it (ignores one).
 */
public final class FlagsOnBoardCheck {
  static long maxMs; static int decisions, endClicks, holds, multi;
  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccaue.art", "art"));
    ViewOptions.setQuiet(ViewOptions.Opt.ANIMATION, false); ViewOptions.setQuiet(ViewOptions.Opt.MOVE_ANIM, false); ViewOptions.setQuiet(ViewOptions.Opt.SOUND, false);
    ViewOptions.setQuiet(ViewOptions.Opt.BATTLE_CLOSEUP, false);
    String[] codes = System.getProperty("codes", "001,002,003,004,005,006,007,008,009,010,EPIC01,MF20_Issus").split(",");
    int games = Integer.getInteger("games", 4);
    for (String code : codes) for (int s = 0; s < games; s++) run(code, s);
    System.out.println("FLAGS ON BOARD OK: " + decisions + " flag choices, " + endClicks + " retreats by a lit hex (" + multi + " ignoring some), " + holds + " holds by the unit, slowest " + maxMs + " ms (worked out off the event thread)");
    if (endClicks == 0 || holds == 0) { System.out.println("FAIL too few cases"); System.exit(1); }
    System.exit(0);
  }
  static void run(String code, int seed) throws Exception {
    Object[] h = new Object[3];
    SwingUtilities.invokeAndWait(() -> {
      String text; try { text = Scenarios.text(code); } catch (RuntimeException e) { text = null; }
      if (text == null) return;
      Game g = new Game(Scenario.parse(text), new Random(seed * 31 + code.hashCode()));
      Standalone s = new Standalone(g); GamePanel p = s.panel = new GamePanel(s);
      p.setSize(1440, 810); Standalone.layout(p); g.start(); p.refresh();
      h[0] = g; h[1] = p; h[2] = new RandomPlayer(new Random(seed + 7));
    });
    if (h[0] == null) { System.out.println(code + ": no such scenario"); return; }
    Game g = (Game) h[0]; GamePanel p = (GamePanel) h[1]; RandomPlayer rp = (RandomPlayer) h[2];
    BoardCanvas b = p.board();
    Random pick = new Random(seed);
    for (int step = 0; step < 3000 && g.phase() != Game.Phase.OVER; step++) {
      Object[] r = new Object[4];
      boolean[] wait = new boolean[1];
      SwingUtilities.invokeAndWait(() -> { Decision d0 = g.decision(); if (d0 != null && d0.kind == Decision.Kind.IGNORE_FLAGS) { b.flagEnds(); wait[0] = true; } });
      if (wait[0]) { long w0 = System.currentTimeMillis(); while (true) { boolean[] ok = new boolean[1]; SwingUtilities.invokeAndWait(() -> ok[0] = b.flagReady != null && b.flagReady.equals(b.flagKeyForTest())); if (ok[0]) break; Thread.sleep(20); check(System.currentTimeMillis() - w0 < 15000, code + ": flag hexes never worked out"); } maxMs = Math.max(maxMs, System.currentTimeMillis() - w0); }
      SwingUtilities.invokeAndWait(() -> {
        Decision d = g.decision();
        if (d != null && d.kind == Decision.Kind.IGNORE_FLAGS) {
          decisions++;
          Map<Hex, Object[]> m = b.flagEnds();
          Piece u = g.piece(d.subject);
          int hist = g.historySize();
          if (!m.isEmpty() && pick.nextInt(3) > 0) {
            List<Hex> keys = new ArrayList<>(m.keySet()); Hex end = keys.get(pick.nextInt(keys.size()));
            int k = (Integer) m.get(end)[0];
            // the same answer and steps on a copy end there
            Game cp = Game.replay(g.scenario, g.encodedHistory(), new Random(0)); cp.apply(new Action(Action.Type.IGNORE_FLAGS, "" + k));
            @SuppressWarnings("unchecked") List<Hex> way = (List<Hex>) m.get(end)[1];
            for (Hex w : way) cp.apply(new Action(Action.Type.RETREAT, w.toString()));
            check(cp.piece(d.subject).gone || end.equals(cp.piece(d.subject).hex), code + ": lit hex " + end + " but the copy ends on " + cp.piece(d.subject).hex);
            click(b, end); r[0] = end; r[1] = d.subject; r[2] = k; r[3] = hist;
            return;
          }
          if (d.max == 1 && u.hex != null) {
            click(b, u.hex);
            check(g.historySize() == hist + 1 && g.encodedHistory().get(hist).contains("IGNORE_FLAGS") , code + ": the unit's click did not ignore a flag: " + (g.historySize() > hist ? g.encodedHistory().get(hist) : "nothing"));
            holds++; p.refresh(); return;
          }
        }
        Action ra = rp.choose(g); if (ra == null) { r[0] = -1; return; }
        try { g.apply(ra); } catch (GameError e) { }
        p.refresh();
      });
      if (r[0] instanceof Integer) break;
      if (r[0] == null) continue;
      Hex end = (Hex) r[0]; int unit = (Integer) r[1], k = (Integer) r[2];
      endClicks++; if (k > 0) multi++;
      long t0 = System.currentTimeMillis();
      while (true) {
        Thread.sleep(40);
        boolean[] done = new boolean[1];
        SwingUtilities.invokeAndWait(() -> { p.refresh(); done[0] = b.retreatQueue == null || b.retreatQueue.isEmpty(); });
        if (done[0]) break;
        check(System.currentTimeMillis() - t0 < 10000, code + ": retreat steps never finished");
      }
      Thread.sleep(150);
      SwingUtilities.invokeAndWait(() -> {
        Piece u = g.piece(unit); Decision d = g.decision();
        check(u.gone || end.equals(u.hex), code + ": the unit is on " + u.hex + ", not the lit hex " + end);
        check(d == null || d.kind != Decision.Kind.RETREAT || d.subject != unit, code + ": still retreating after a click on " + end);
        check(g.encodedHistory().get((Integer) r[3]).contains("IGNORE_FLAGS"), code + ": no flags answer");
      });
    }
    System.out.println(code + " game " + seed + ": " + decisions + " flag choices so far");
  }
  static void click(BoardCanvas b, Hex h) {
    java.awt.geom.Point2D cp = b.centre(h); int sx = (int) (b.ox + cp.getX() * b.scale), sy = (int) (b.oy + cp.getY() * b.scale);
    b.click(h, new MouseEvent(b, MouseEvent.MOUSE_CLICKED, System.currentTimeMillis(), 0, sx, sy, 1, false, MouseEvent.BUTTON1));
  }
  static void check(boolean ok, String what) { if (!ok) { System.out.println("FAIL " + what); System.exit(1); } }
}
