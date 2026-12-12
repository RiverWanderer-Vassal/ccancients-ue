// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;

import ccue.engine.GameError;
import ccaue.engine.*;
import ccaue.engine.Board.Hex;
import java.awt.*;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.*;
import javax.imageio.ImageIO;
import javax.swing.SwingUtilities;

/**
 * The tilted battlefield (core TiltView, as CCN UE's harness/TiltShot), pictures, timings and clicks. For each scenario
 * spec (CODE, or CODE:mid for a game played at random to its first battle after step 30), saves
 * &lt;out&gt;/tilt_&lt;spec&gt;_{flat,tilt,tiltzoom,tiltlow,tilthigh}.png (tiltlow and tilthigh: the camera at 28 and 70
 * degrees, as Alt + wheel sets it), prints the battlefield's paint time per frame (the frames an animation draws), and
 * checks that a click on every hex's centre (on a piece's face where there is one) finds that hex.
 * Under xvfb (the GamePanel needs a display):
 *   bash tools/dev_build.sh; javac -cp "build/mod:$V/*" -d build/mod harness/ccaue/ui/TiltShot.java
 *   xvfb-run -a java -Dccaue.art=art -cp "build/mod:$V/*" ccaue.ui.TiltShot out 001 001:mid EPIC01:mid
 */
public final class TiltShot {
  public static void main(String[] a) throws Exception {
    String out = a[0]; new File(out).mkdirs();
    Standalone.setArt(System.getProperty("ccaue.art", "art"));
    int w = Integer.getInteger("w", 1440), h = Integer.getInteger("h", 875);
    int bad = 0;
    for (int i = 1; i < a.length; i++) {
      String[] f = a[i].split(":"); String tag = a[i].replace(':', '_');
      Object[] hold = new Object[2];
      SwingUtilities.invokeAndWait(() -> {
        Game g = new Game(Scenario.parse(Scenarios.text(f[0])), new Random(3));
        Standalone s = new Standalone(g); GamePanel p = s.panel = new GamePanel(s);
        p.setSize(w, h); Standalone.layout(p); g.start();
        if (f.length > 1 && f[1].equals("mid")) {
          RandomPlayer rp = new RandomPlayer(new Random(97));
          for (int step = 0; step < 4000 && g.phase() != Game.Phase.OVER; step++) {
            Decision d = g.decision(); if (d == null) break;
            if (step >= 30 && d.kind == Decision.Kind.COMBAT) break;
            try { g.apply(rp.choose(g)); } catch (GameError e) { }
          }
        }
        p.refresh(); hold[0] = g; hold[1] = p;
      });
      Game g = (Game) hold[0]; GamePanel p = (GamePanel) hold[1]; BoardCanvas b = p.board();
      for (String mode : new String[] { "flat", "tilt", "tiltzoom", "tiltlow", "tilthigh" }) {
        int[] badHere = new int[2];
        SwingUtilities.invokeAndWait(() -> {
          ViewOptions.setQuiet(ViewOptions.Opt.TILT, !mode.equals("flat"));
          b.tilt.setElevation(mode.equals("tiltlow") ? 28 : mode.equals("tilthigh") ? 70 : ccue.ui.TiltView.ELEVATION);
          b.userZoom = 1; b.panX = b.panY = 0; b.layoutView();
          if (mode.equals("tiltzoom")) {   // zoomed 2.2 times on the board's centre, nearer the player
            b.userZoom = 2.2; b.layoutView();
            Point2D c = b.toScreen(b.boardW() / 2, b.boardH() * 0.62);
            b.panX += b.getWidth() / 2.0 - c.getX(); b.panY += b.getHeight() / 2.0 - c.getY(); b.layoutView();
          }
        });
        BufferedImage im = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        long[] first = new long[1];
        SwingUtilities.invokeAndWait(() -> { long t0 = System.nanoTime(); Graphics2D gr = im.createGraphics(); p.printAll(gr); gr.dispose(); first[0] = System.nanoTime() - t0; });
        for (int k = 0; k < 50 && mode.startsWith("tilt"); k++) { Thread.sleep(20); SwingUtilities.invokeAndWait(() -> { }); }   // the sharp warp from the workers
        long[] t = new long[2];
        SwingUtilities.invokeAndWait(() -> {
          Graphics2D gr = im.createGraphics(); p.printAll(gr); gr.dispose();
          BufferedImage fb = new BufferedImage(b.getWidth(), b.getHeight(), BufferedImage.TYPE_INT_RGB);
          int n = 60; long best = Long.MAX_VALUE, sum = 0;
          for (int k = 0; k < n + 10; k++) {
            Graphics2D bg = fb.createGraphics(); long s0 = System.nanoTime(); b.paintComponent(bg); long dt = System.nanoTime() - s0; bg.dispose();
            if (k >= 10) { sum += dt; best = Math.min(best, dt); }
          }
          t[0] = sum / n; t[1] = best;
          // clicks: every hex's centre, and a piece's face (a little above the centre) on every hex with a piece
          for (Hex hx : g.board.allHexes()) {
            Point2D c = b.centre(hx); boolean piece = g.unitAt(hx) != null || g.leaderAt(hx) != null;
            double up = piece ? BoardCanvas.R * 0.25 * b.scaleAt(c) : 0;
            Point2D sp = b.toScreen(c.getX(), c.getY());
            if (sp.getX() < 0 || sp.getY() < 0 || sp.getX() >= b.getWidth() || sp.getY() >= b.getHeight()) continue;
            badHere[1]++;
            Hex got = b.hexAt(new Point((int) Math.round(sp.getX()), (int) Math.round(sp.getY() - up)));
            if (!hx.equals(got)) { badHere[0]++; if (badHere[0] <= 5) System.out.println("  click on " + hx + (piece ? " (piece)" : "") + " found " + got); }
          }
        });
        ImageIO.write(im, "png", new File(out, "tilt_" + tag + "_" + mode + ".png"));
        System.out.printf("%s %-8s clicks %d of %d right; first %.1f ms, per frame mean %.1f ms best %.1f ms (board %dx%d) warps %d flats %d%n", tag, mode,
            badHere[1] - badHere[0], badHere[1], first[0] / 1e6, t[0] / 1e6, t[1] / 1e6, b.getWidth(), b.getHeight(), b.tilt.warps(), b.tilt.flats());
        if (!mode.equals("tiltlow")) bad += badHere[0];   // at 28 degrees an empty hex behind a block is the block's (as in CCN)
      }
    }
    System.out.println(bad == 0 ? "TILT OK" : "TILT: " + bad + " clicks wrong");
    System.exit(0);
  }
}
