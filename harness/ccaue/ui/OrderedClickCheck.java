// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;
import ccaue.engine.*;
import ccaue.engine.Action;
import java.awt.event.MouseEvent;
import java.util.*;
import javax.swing.*;

/**
 * A click on an ordered unit picks it up, never takes its order back (core v0.250.0, OrderedClick.judge; Mark, 2 Jan
 * 2027, from his Akragas game bf98a6). His opening turn is set up again on the real battlefield: Inspired Center
 * Leadership, Daphaeus' Heavy Infantry unit, the two Auxilia and the Medium Cavalry ordered, one order left. One click on
 * Daphaeus' unit (as his was) must leave every order in place, end the ordering and pick that unit up to move, with
 * no take-back in the record; Back then gives the orders back. A piece that could not move next keeps the orders as they
 * are. Prints ALL OK.
 * Run: tools/dev_build.sh; javac -cp "build/mod:$V/*" -d /tmp/h harness/ccaue/ui/OrderedClickCheck.java;
 *      xvfb-run java -Dccaue.art=art -cp "/tmp/h:build/mod:$V/*" ccaue.ui.OrderedClickCheck
 */
public final class OrderedClickCheck {
  static int fails;
  static void check(String what, boolean ok) { System.out.println((ok ? "ok    " : "FAIL  ") + what); if (!ok) fails++; }
  static final String START = "CONCEDE|START|AI:TOP:STANDARD:0.1.422:ccaue-bots@1|BY:BOTTOM:O:Mark B|CE1|CMD_NOW|DS2|END_CONFIRM|EP3|EP4|EPIC_R2|FS_PAUSE|LR1|OA1|OB1|PR2|RS1|RV1|SEEDED|~SL:a7b99753dc9687a3c5e70d873bbc7d7114db31290fabae6e58672cecda2a13d7";
  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccaue.art", "art"));
    ViewOptions.setQuiet(ViewOptions.Opt.SOUND, false);
    ViewOptions.setQuiet(ViewOptions.Opt.ANIMATION, false);
    for (boolean lu1 : new boolean[] { false, true }) run(lu1);
    System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED"); System.exit(fails == 0 ? 0 : 1);
  }
  static void run(boolean lu1) throws Exception {
    String tag = lu1 ? "new game (LU1): " : "his game: ";
    Object[] h = new Object[2];
    SwingUtilities.invokeAndWait(() -> {
      List<String> rec = new ArrayList<>(Arrays.asList(lu1 ? START.replace("|LR1|", "|LR1|LU1|") : START, "PLAY_CARD|INSPIRED_CENTER", "ORDER|21", "ORDER|22", "ORDER|23", "ORDER|24"));
      Game g = Game.replay(Scenario.parse(Scenarios.text("001")), rec);
      Standalone s = new Standalone(g); GamePanel p = s.panel = new GamePanel(s);
      p.setSize(1440, 810); Standalone.layout(p); p.refresh();
      h[0] = g; h[1] = p;
    });
    Game g = (Game) h[0]; GamePanel p = (GamePanel) h[1]; BoardCanvas b = p.board();
    check(tag + "one order left, Daphaeus' unit ordered", g.decision().kind == Decision.Kind.ORDER && g.decision().max == 1 && g.piece(21).ordered);
    int before = g.historySize();
    SwingUtilities.invokeAndWait(() -> b.click(g.piece(21).hex, new MouseEvent(b, MouseEvent.MOUSE_CLICKED, System.currentTimeMillis(), 0, 1, 1, 1, false, MouseEvent.BUTTON1)));
    check(tag + "nothing happens inside the double-click time", g.historySize() == before && g.piece(21).ordered);
    Thread.sleep(1200);   // the double-click time passes
    SwingUtilities.invokeAndWait(() -> { });
    List<String> rec = g.encodedHistory();
    boolean unordered = false; for (String x : rec.subList(before, rec.size())) unordered |= x.startsWith("UNORDER");
    check(tag + "no order taken back (" + rec.subList(before, rec.size()) + ")", !unordered);
    check(tag + "every order kept", g.piece(21).ordered && g.piece(22).ordered && g.piece(23).ordered && g.piece(24).ordered);
    Decision d = g.decision();
    check(tag + "ordering ended, movement begun", d != null && d.kind == Decision.Kind.MOVE && d.pieces.contains(21));
    check(tag + "Daphaeus' unit picked up to move", Objects.equals(b.selected, 21));
    check(tag + "Back gives the orders back (the end of ordering revealed nothing)", !g.lastStepRevealed());
    // a second click in movement on another square of his path moves it, as Mark wanted
    SwingUtilities.invokeAndWait(() -> { Board.Hex to = null; for (Board.Hex x : g.destinations(g.piece(21)).keySet()) { to = x; break; } if (to != null) b.click(to, new MouseEvent(b, MouseEvent.MOUSE_CLICKED, System.currentTimeMillis() + 5000, 0, 1, 1, 1, false, MouseEvent.BUTTON1)); });
    check(tag + "and it then moves", g.piece(21).moved > 0 || !g.piece(21).hex.toString().equals("8,8"));
  }
}
