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
 * A double-click on a unit already ordered (on to its move) keeps its order: the first click of the pair no longer takes
 * the order back and the second gives it again (Mark's Akragas games, 23 Nov 2026). A single click never takes it back
 * either (core v0.250.0, Mark, 2 Jan 2027): once the double-click time has passed it keeps every order, and picks the
 * unit up to move when ordering can end (else the orders stay as they are).
 */
public final class DoubleClickOrderCheck {
  static int doubles, singles;
  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccaue.art", "art"));
    for (ViewOptions.Opt o : new ViewOptions.Opt[] { ViewOptions.Opt.ANIMATION, ViewOptions.Opt.MOVE_ANIM, ViewOptions.Opt.SOUND, ViewOptions.Opt.BATTLE_CLOSEUP }) ViewOptions.setQuiet(o, false);
    for (String code : "001,002,003,004,005".split(",")) for (int s = 0; s < 3; s++) { run(code, s, true); run(code, s, false); }
    System.out.println("DOUBLE CLICK ORDER OK: " + doubles + " double-clicks kept the order, " + singles + " single clicks kept it");
    if (doubles == 0 || singles == 0) { System.out.println("FAIL too few cases"); System.exit(1); }
    System.exit(0);
  }
  static void run(String code, int seed, boolean dbl) throws Exception {
    Object[] h = new Object[3];
    SwingUtilities.invokeAndWait(() -> {
      Game g = new Game(Scenario.parse(Scenarios.text(code)), new Random(seed * 31 + code.hashCode()));
      Standalone s = new Standalone(g); GamePanel p = s.panel = new GamePanel(s);
      p.setSize(1440, 810); Standalone.layout(p); g.start(); p.refresh();
      h[0] = g; h[1] = p; h[2] = new RandomPlayer(new Random(seed + 7));
    });
    Game g = (Game) h[0]; GamePanel p = (GamePanel) h[1]; RandomPlayer rp = (RandomPlayer) h[2]; BoardCanvas b = p.board();
    for (int step = 0; step < 400 && g.phase() != Game.Phase.OVER; step++) {
      int[] found = { -1, -1 };
      SwingUtilities.invokeAndWait(() -> {
        Decision d = g.decision();
        if (d != null && d.kind == Decision.Kind.ORDER) for (Piece q : g.pieces()) if (!q.gone && q.kind != null && q.side == d.side && q.ordered && q.hex != null && g.leaderAt(q.hex) == null) { found[0] = q.id; found[1] = g.historySize(); return; }
        Action ra = rp.choose(g); if (ra == null) return;
        try { g.apply(ra); } catch (GameError e) { }
        p.refresh();
      });
      if (found[0] < 0) continue;
      Piece u = g.piece(found[0]); Hex hex = u.hex; int n0 = found[1];
      SwingUtilities.invokeAndWait(() -> click(b, hex, 1));
      if (dbl) {
        SwingUtilities.invokeAndWait(() -> click(b, hex, 2));
        Thread.sleep(800); SwingUtilities.invokeAndWait(() -> { });
        for (int i = n0; i < g.historySize(); i++) check(!g.encodedHistory().get(i).startsWith("UNORDER"), code + ": a double-click took the order back");
        check(g.piece(found[0]).ordered || g.phase() != Game.Phase.ORDER, code + ": the unit lost its order");
        doubles++;
      } else {
        SwingUtilities.invokeAndWait(() -> check(g.historySize() == n0, code + ": the single click acted at once"));
        Thread.sleep(800); SwingUtilities.invokeAndWait(() -> { });
        for (int i = n0; i < g.historySize(); i++) check(!g.encodedHistory().get(i).startsWith("UNORDER"), code + ": a single click took the order back");
        check(g.piece(found[0]).ordered, code + ": the unit lost its order");
        Decision nd = g.decision();
        check(g.historySize() == n0 || (nd != null && nd.kind == Decision.Kind.MOVE && Integer.valueOf(found[0]).equals(b.selected)), code + ": the single click neither kept the orders nor picked the unit up");
        singles++;
      }
      return;
    }
  }
  static void click(BoardCanvas b, Hex hex, int count) {
    java.awt.geom.Point2D cp = b.centre(hex); int sx = (int) (b.ox + cp.getX() * b.scale), sy = (int) (b.oy + cp.getY() * b.scale);
    b.click(hex, new MouseEvent(b, MouseEvent.MOUSE_CLICKED, System.currentTimeMillis(), 0, sx, sy, count, false, MouseEvent.BUTTON1));
  }
  static void check(boolean ok, String msg) { if (!ok) { System.out.println("FAIL " + msg); System.exit(1); } }
}
