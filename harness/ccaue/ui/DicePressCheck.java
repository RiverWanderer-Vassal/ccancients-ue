// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;

import ccaue.engine.*;
import ccue.engine.GameError;
import java.awt.Point;
import java.awt.event.MouseEvent;
import java.awt.event.MouseListener;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.*;
import javax.swing.*;

/** Dice on the battlefield take a press only on a die or a caption: a unit beside or between the rolls, inside the box
 *  round them all, keeps its own press (core DiceLanding.pressed, v0.202.0; Neptune found the one box, 31 Dec 2026).
 *  xvfb-run java -cp "build/mod:<out>:$V/*" ccaue.ui.DicePressCheck  (prints DICE PRESS OK) */
public final class DicePressCheck {
  static int fails, checks, found, gapPoints, unitPoints, unitPresses, partPoints;
  static void check(boolean ok, String what) { checks++; if (!ok) { fails++; System.out.println("FAIL " + what); } }
  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccaue.art", "art"));
    for (String code : System.getProperty("codes", "001,002,005,012,EPIC01").split(",")) for (int seed = 1; seed <= 3; seed++) run(code, seed);
    System.out.println("rolls checked " + found + ", points on dice/captions " + partPoints + ", points between " + gapPoints + ", on units " + unitPoints + ", unit presses sent " + unitPresses);
    check(found > 0 && gapPoints > 0 && unitPoints > 0 && unitPresses > 0, "found a unit inside the dice's box but off the dice");
    System.out.println(fails == 0 ? "DICE PRESS OK (" + checks + " checks)" : fails + " FAILED of " + checks);
    System.exit(fails == 0 ? 0 : 1);
  }
  static void run(String code, int seed) throws Exception {
    SwingUtilities.invokeAndWait(() -> {
      ViewOptions.setQuiet(ViewOptions.Opt.DICE_ON_BOARD, true); ViewOptions.setQuiet(ViewOptions.Opt.COMBAT_WINDOW, true);
      ViewOptions.setQuiet(ViewOptions.Opt.BATTLE_CLOSEUP, false);
      Game g = new Game(Scenario.parse(Scenarios.text(code)), new Random(seed));
      Standalone s = new Standalone(g); GamePanel p = s.panel = new GamePanel(s);
      p.setSize(1440, 810); Standalone.layout(p); g.start(); p.refresh();
      RandomPlayer rp = new RandomPlayer(new Random(seed * 31));
      BoardCanvas b = p.board(); int here = 0;
      for (int i = 0; i < 3000 && here < 8 && g.phase() != Game.Phase.OVER; i++) {
        int n = g.rolls.size();
        try { g.apply(rp.choose(g)); } catch (GameError e) { continue; }
        if (g.rolls.size() == n) continue;
        p.refresh();
        b.paint(new BufferedImage(b.getWidth(), b.getHeight(), BufferedImage.TYPE_INT_ARGB).createGraphics());
        if (b.cwBounds == null || b.cwParts == null || b.cwParts.size() < 2) continue;
        found++; here++;
        Point unit = null;
        for (int x = 0; x < b.getWidth(); x += 5) for (int y = 0; y < b.getHeight(); y += 5) {
          if (!b.hitsUpright(b.cwBounds, x, y)) continue;
          boolean onPart = false; for (Rectangle2D r : b.cwParts) if (b.hitsUpright(r, x, y)) onPart = true;
          Point pt = new Point(x, y);
          if (onPart) { partPoints++; check(b.cwHit(pt), code + " a die or caption takes the press at " + pt); continue; }
          gapPoints++;
          check(!b.cwHit(pt), code + " the board between the dice took their press at " + pt);
          Board.Hex h = null; try { h = b.hexAt(pt); } catch (RuntimeException e) { }
          if (h != null && g.unitAt(h) != null) { unitPoints++; if (unit == null) unit = pt; }
        }
        if (unit != null) {   // a real press on that unit: the dice must not take it
          MouseEvent e = new MouseEvent(b, MouseEvent.MOUSE_PRESSED, System.currentTimeMillis(), MouseEvent.BUTTON1_DOWN_MASK, unit.x, unit.y, 1, false, MouseEvent.BUTTON1);
          for (MouseListener l : b.getMouseListeners()) l.mousePressed(e);
          unitPresses++;
          check(b.cwPress == null, code + " the dice took the press on a unit at " + unit);
          MouseEvent u = new MouseEvent(b, MouseEvent.MOUSE_RELEASED, System.currentTimeMillis(), 0, unit.x, unit.y, 1, false, MouseEvent.BUTTON1);
          for (MouseListener l : b.getMouseListeners()) l.mouseReleased(u);
          p.refresh();
        }
      }
    });
  }
}
