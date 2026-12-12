// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;

import ccaue.engine.*;
import ccue.engine.Side;
import ccaue.engine.Board.Hex;
import java.awt.*;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/**
 * The scenario browser's tilted preview (Mark, 25 Nov 2026: "Can this be a board view option for the scenario viewer as
 * well"; as CCN UE's harness): the picture is the tilted battlefield, its probe finds the hex under every hex centre (a
 * piece's face where there is one), and a hex's outline lies round its centre on the picture. Also the team-play seat
 * shading. Saves &lt;out&gt;/preview_&lt;code&gt;_{flat,tilt,seat}.png.
 *   bash tools/dev_build.sh; javac -cp "build/mod:$V/*" -d build/mod harness/ccaue/ui/TiltPreviewCheck.java
 *   xvfb-run -a java -Dccaue.art=art -cp "build/mod:$V/*" ccaue.ui.TiltPreviewCheck out 001 EPIC01
 */
public final class TiltPreviewCheck {
  public static void main(String[] a) throws Exception {
    String out = a[0]; new File(out).mkdirs();
    Standalone.setArt(System.getProperty("ccaue.art", "art"));
    int bad = 0, tried = 0;
    for (int i = 1; i < a.length; i++) {
      Game g = new Game(Scenario.parse(Scenarios.text(a[i])));
      for (boolean tilt : new boolean[] { false, true }) {
        long t0 = System.nanoTime();
        BufferedImage im = BoardCanvas.preview(g, 1600, false, null, null, tilt);
        long dt = System.nanoTime() - t0;
        ImageIO.write(im, "png", new File(out, "preview_" + a[i] + "_" + (tilt ? "tilt" : "flat") + ".png"));
        BoardCanvas p = BoardCanvas.probe(g, 1600, false, tilt);
        int badHere = 0, n = 0;
        if (p.getWidth() != im.getWidth() || p.getHeight() != im.getHeight()) { System.out.println("FAIL probe " + p.getWidth() + "x" + p.getHeight() + " picture " + im.getWidth() + "x" + im.getHeight()); bad++; }
        for (Hex h : g.board.allHexes()) {
          Point2D c = p.centre(h); boolean piece = g.unitAt(h) != null || g.leaderAt(h) != null;
          Point2D sp = p.toScreen(c.getX(), c.getY()); double up = piece ? BoardCanvas.R * 0.25 * p.scaleAt(c) : 0;
          n++;
          Hex got = p.hexAt(new Point((int) Math.round(sp.getX()), (int) Math.round(sp.getY() - up)));
          if (!h.equals(got)) { badHere++; if (badHere <= 3) System.out.println("  " + a[i] + (tilt ? " tilt" : " flat") + ": " + h + (piece ? " (piece)" : "") + " found " + got); }
          Rectangle2D ob = p.hexOutline(h).getBounds2D();
          if (!ob.contains(sp)) { badHere++; System.out.println("  outline of " + h + " " + ob + " misses " + sp); }
        }
        System.out.printf("%s %s: picture %dx%d in %.0f ms; hexes %d of %d right%n", a[i], tilt ? "tilt" : "flat", im.getWidth(), im.getHeight(), dt / 1e6, n - badHere, n);
        bad += badHere; tried += n;
      }
      BufferedImage seat = BoardCanvas.preview(g, 1600, false, Side.BOTTOM, "L", true);   // team play: all but the left shaded
      ImageIO.write(seat, "png", new File(out, "preview_" + a[i] + "_seat.png"));
    }
    System.out.println(bad == 0 ? "TILT PREVIEW OK (" + tried + " hexes)" : "TILT PREVIEW: " + bad + " wrong");
    System.exit(0);
  }
}
