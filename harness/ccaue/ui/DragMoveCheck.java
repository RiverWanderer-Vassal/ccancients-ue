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
 * Drag to move and attack (Opt.DRAG_MOVES; the Quick setup's "At the board game's pace", core v0.45.0): a unit dropped
 * on a hex it may reach moves there, dropped on a unit it may attack attacks it, dropped elsewhere does nothing, and a
 * press that does not travel is still a click (it picks the unit). The rules are checked as for the two clicks.
 */
public final class DragMoveCheck {
  static int moves, attacks, refused, clicks;
  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccaue.art", "art"));
    for (ViewOptions.Opt o : new ViewOptions.Opt[] { ViewOptions.Opt.ANIMATION, ViewOptions.Opt.MOVE_ANIM, ViewOptions.Opt.SOUND, ViewOptions.Opt.BATTLE_CLOSEUP }) ViewOptions.setQuiet(o, false);
    ViewOptions.setQuiet(ViewOptions.Opt.DRAG_MOVES, true);
    for (String code : System.getProperty("codes", "001,002,003,004,005").split(",")) for (int s = 0; s < 2; s++) run(code, s);
    System.out.println("DRAG MOVES OK: " + moves + " moves, " + attacks + " attacks, " + refused + " refused drops, " + clicks + " clicks");
    if (moves == 0 || attacks == 0 || refused == 0 || clicks == 0) { System.out.println("FAIL too few cases"); System.exit(1); }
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
    for (int step = 0; step < 1500 && g.phase() != Game.Phase.OVER; step++) {
      boolean[] stop = new boolean[1];
      SwingUtilities.invokeAndWait(() -> {
        Decision d = g.decision();
        if (d != null && (d.kind == Decision.Kind.MOVE || d.kind == Decision.Kind.COMBAT) && pick.nextInt(3) == 0) {
          List<Piece> can = new ArrayList<>();
          for (int id : d.pieces) { Piece q = g.piece(id); if (q != null && q.hex != null && !q.isLeader() && g.unitAt(q.hex) == q && (d.kind == Decision.Kind.MOVE ? !g.destinations(q).isEmpty() : !g.targets(q).isEmpty())) can.add(q); }
          if (!can.isEmpty()) {
            Piece q = can.get(pick.nextInt(can.size())); int n0 = g.historySize(); Hex from = q.hex;
            int r = pick.nextInt(4);
            if (r == 0) {   // a press that does not travel: a click, which picks the unit
              b.selected = null; drag(b, from, from, false);
              check(g.historySize() == n0 && Objects.equals(b.selected, q.id), code + ": a click on the unit did not pick it");
              b.selected = null; clicks++; return;
            }
            if (r == 1) {   // dropped where it may not go: nothing happens
              Hex bad = null;
              Set<Hex> ok = d.kind == Decision.Kind.MOVE ? g.destinations(q).keySet() : new HashSet<>(g.targets(q));
              for (Hex x : g.board.allHexes()) if (!x.equals(from) && !ok.contains(x)) { bad = x; break; }
              if (bad != null) { drag(b, from, bad, true); check(g.historySize() == n0, code + ": a drop on a hex it may not reach was played"); refused++; b.selected = null; return; }
            }
            if (d.kind == Decision.Kind.MOVE) {
              List<Hex> to = new ArrayList<>(g.destinations(q).keySet()); Hex t = to.get(pick.nextInt(to.size()));
              drag(b, from, t, true);
              check(g.historySize() > n0 && g.encodedHistory().get(n0).startsWith("MOVE") && t.equals(g.piece(q.id).hex), code + ": a drag to a reachable hex did not move the unit");
              moves++;
            } else {
              List<Hex> to = new ArrayList<>(g.targets(q)); Hex t = to.get(pick.nextInt(to.size()));
              drag(b, from, t, true);
              check(g.historySize() > n0, code + ": a drag onto an enemy it may attack did not attack");
              attacks++;
            }
            p.refresh(); return;
          }
        }
        Action ra = rp.choose(g); if (ra == null) { stop[0] = true; return; }
        try { g.apply(ra); } catch (GameError e) { }
        p.refresh();
      });
      if (stop[0]) break;
    }
  }
  static java.awt.Point at(BoardCanvas b, Hex hex) { java.awt.geom.Point2D cp = b.centre(hex); return new java.awt.Point((int) (b.ox + cp.getX() * b.scale), (int) (b.oy + cp.getY() * b.scale)); }
  static void drag(BoardCanvas b, Hex from, Hex to, boolean travel) {
    java.awt.Point f = at(b, from), t = at(b, to); long now = System.currentTimeMillis();
    b.dispatchEvent(new MouseEvent(b, MouseEvent.MOUSE_PRESSED, now, InputEvent.BUTTON1_DOWN_MASK, f.x, f.y, 1, false, MouseEvent.BUTTON1));
    if (travel) {
      b.dispatchEvent(new MouseEvent(b, MouseEvent.MOUSE_DRAGGED, now + 10, InputEvent.BUTTON1_DOWN_MASK, f.x + 12, f.y + 9, 0, false, MouseEvent.NOBUTTON));
      b.dispatchEvent(new MouseEvent(b, MouseEvent.MOUSE_DRAGGED, now + 20, InputEvent.BUTTON1_DOWN_MASK, t.x, t.y, 0, false, MouseEvent.NOBUTTON));
    }
    b.dispatchEvent(new MouseEvent(b, MouseEvent.MOUSE_RELEASED, now + 30, 0, travel ? t.x : f.x, travel ? t.y : f.y, 1, false, MouseEvent.BUTTON1));
  }
  static void check(boolean ok, String what) { if (!ok) { System.out.println("FAIL " + what); System.exit(1); } }
}
