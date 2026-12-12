// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;
import ccue.engine.GameError;

import ccaue.engine.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.util.*;
import javax.swing.*;

/**
 * Rolls are shown near the combat and never off screen, even during the battle close-up's zoom, and the close-up
 * returns to the player's own zoom and pan (Mark, 18 Nov 2026). Plays random games from the player's own zoomed-in
 * view, frame by frame through each close-up, in both the combat window and the dice-on-the-table views; a wheel turn
 * during a close-up must still leave the player on their own view.
 */
public final class DiceInViewCheck {
  static int shot, frames, closeUps, rolls, wheels;
  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccaue.art", "art"));
    String[] codes = System.getProperty("codes", "001,005,EPIC01").split(",");
    for (boolean board : new boolean[] { false, true }) for (String code : codes) run(code, board);
    System.out.println("DICE IN VIEW OK: " + rolls + " rolls, " + closeUps + " close-ups, " + frames + " frames, " + wheels + " wheel turns");
    System.exit(0);
  }
  static void run(String code, boolean board) throws Exception {
    Object[] h = new Object[3];
    SwingUtilities.invokeAndWait(() -> {
      ViewOptions.setQuiet(ViewOptions.Opt.DICE_ON_BOARD, board);
      ViewOptions.setQuiet(ViewOptions.Opt.BATTLE_CLOSEUP, true); ViewOptions.setQuiet(ViewOptions.Opt.WHEEL_ZOOM, true); ViewOptions.setQuiet(ViewOptions.Opt.COMBAT_WINDOW, true);
      Game g = new Game(Scenario.parse(Scenarios.text(code)), new Random(11));
      Standalone s = new Standalone(g); GamePanel p = s.panel = new GamePanel(s);
      p.setSize(1440, 810); Standalone.layout(p); g.start(); p.refresh();
      h[0] = g; h[1] = p; h[2] = new RandomPlayer(new Random(5));
    });
    Game g = (Game) h[0]; GamePanel p = (GamePanel) h[1]; RandomPlayer rp = (RandomPlayer) h[2];
    BoardCanvas b = p.board();
    Random rnd = new Random(code.hashCode() + (board ? 1 : 0));
    int closeUpsHere = 0;
    for (int step = 0; step < 4000 && closeUpsHere < 14 && g.phase() != Game.Phase.OVER; step++) {
      double[] mine = new double[3];
      boolean[] started = new boolean[1];
      SwingUtilities.invokeAndWait(() -> {
        // the player's own view: zoomed in somewhere on the battlefield (or the whole field)
        if (b.cuPhase() == 0) {
          b.userZoom = rnd.nextInt(3) == 0 ? 1 : 1 + rnd.nextDouble() * 1.5;
          b.panX = (rnd.nextDouble() - 0.5) * 900; b.panY = (rnd.nextDouble() - 0.5) * 500; b.layoutView();
        }
        mine[0] = b.userZoom; mine[1] = b.panX; mine[2] = b.panY;
        int n = g.rolls.size();
        while (g.rolls.size() == n && g.phase() != Game.Phase.OVER) { try { g.apply(rp.choose(g)); } catch (GameError e) { } }
        p.refresh(); started[0] = b.cuPhase() != 0;
        if (g.rolls.size() > n) rolls++;
      });
      if (!started[0]) { SwingUtilities.invokeAndWait(() -> checkFrame(b, g, false)); continue; }
      closeUps++; closeUpsHere++;
      boolean wheel = rnd.nextInt(4) == 0; long wheelAt = 150 + rnd.nextInt(1500);
      long t0 = System.currentTimeMillis();
      double[] after = null;
      while (true) {
        Thread.sleep(25);
        boolean[] done = new boolean[1]; double[][] got = new double[1][];
        long el = System.currentTimeMillis() - t0;
        boolean doWheel = wheel && el >= wheelAt;
        if (doWheel) wheel = false;
        SwingUtilities.invokeAndWait(() -> {
          if (doWheel) {   // a trackpad scroll during the close-up: back on the player's view, then moved by it
            if (b.cuPhase() != 0) {
              wheels++;
              MouseWheelEvent e = new MouseWheelEvent(b, MouseEvent.MOUSE_WHEEL, System.currentTimeMillis(), 0, 700, 400, 0, false, MouseWheelEvent.WHEEL_UNIT_SCROLL, 1, 0);
              for (MouseWheelListener l : b.getMouseWheelListeners()) l.mouseWheelMoved(e);
              check(b.cuPhase() == 0, "close-up ended by the wheel");
              check(Math.abs(b.userZoom - mine[0]) < 1e-9, "wheel during close-up: zoom back to the player's " + mine[0] + ", got " + b.userZoom);
              mine[1] = b.panX; mine[2] = b.panY;   // the wheel moved the player's own view
            }
          }
          checkFrame(b, g, true); frames++;
          if (b.cuPhase() == 0) { done[0] = true; got[0] = new double[] { b.userZoom, b.panX, b.panY }; }
        });
        if (done[0]) { after = got[0]; break; }
        if (el > 20000) check(false, "close-up never ended");
      }
      check(Math.abs(after[0] - mine[0]) < 1e-9 && Math.abs(after[1] - mine[1]) < 0.5 && Math.abs(after[2] - mine[2]) < 0.5,
          code + ": back to the player's view " + Arrays.toString(mine) + ", got " + Arrays.toString(after));
      Thread.sleep(80);   // dice settling
      SwingUtilities.invokeAndWait(() -> checkFrame(b, g, false));
    }
    System.out.println(code + (board ? " (dice on the table)" : " (combat window)") + ": " + closeUpsHere + " close-ups");
  }
  /** The rolls on show are inside the battlefield on screen, and the combat window keeps off the units it is about. */
  static void checkFrame(BoardCanvas b, Game g, boolean cu) {
    BufferedImage im = new BufferedImage(b.getWidth(), b.getHeight(), BufferedImage.TYPE_INT_RGB);
    Graphics2D gr = im.createGraphics(); b.paintComponent(gr); gr.dispose();
    String shots = System.getProperty("shots");
    if (shots != null && b.cuPhase() == 2 && shot++ % 40 == 0) try { javax.imageio.ImageIO.write(im, "png", new java.io.File(shots, "cu" + shot + ".png")); } catch (Exception e) { }
    Rectangle2D r = b.cwBounds; if (r == null) return;
    double x0 = b.ox + r.getX() * b.scale, y0 = b.oy + r.getY() * b.scale, x1 = b.ox + r.getMaxX() * b.scale, y1 = b.oy + r.getMaxY() * b.scale;
    double tol = 2;
    check(x0 >= -tol && y0 >= -tol && x1 <= b.getWidth() + tol && y1 <= b.getHeight() - b.shelfH() + tol,
        "rolls on screen: [" + (int) x0 + "," + (int) y0 + " - " + (int) x1 + "," + (int) y1 + "] in " + b.getWidth() + "x" + (b.getHeight() - b.shelfH()) + " (phase " + b.cuPhase() + ")");
    if (!ViewOptions.on(ViewOptions.Opt.DICE_ON_BOARD) && !g.rolls.isEmpty()) {   // the window clear of the target's hex
      Game.Roll last = g.rolls.get(g.rolls.size() - 1);
      if (last.targetId > 0) {
        Piece t = g.piece(last.targetId);
        if (t.hex != null) { Point2D c = b.centre(t.hex); check(!r.contains(c), "window over the target's hex: phase " + b.cuPhase() + " window " + r + " target " + c + " dice view " + b.diceView() + " live " + b.liveView() + " cwPos " + b.cwPos); }
      }
    }
  }
  static void check(boolean ok, String what) { if (!ok) { System.out.println("FAIL " + what); System.exit(1); } }
}
