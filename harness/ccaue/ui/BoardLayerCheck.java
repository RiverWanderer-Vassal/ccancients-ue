// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;
import ccaue.engine.*;
import java.awt.*; import java.awt.image.BufferedImage; import java.util.*;
import javax.swing.SwingUtilities;
/**
 * The board picture kept between frames ({@link BoardLayer}): each frame drawn from it must match the board drawn
 * directly, pixel for pixel, at screen scales 1, 1.25 and 2 and with the battlefield turned; with {@code -Dtime=1} it
 * times a board frame both ways instead. Needs the art (a folder of the module's images) and a display (xvfb-run).
 * <pre>xvfb-run -a java -cp "&lt;out&gt;:build/mod:$V/*" ccaue.ui.BoardLayerCheck &lt;images folder&gt; &lt;scenario code&gt;</pre>
 * Exits 1 when a frame differs in more than a few pixels (an animation's own movement between two frames).
 */
public class BoardLayerCheck {
  public static void main(String[] a) throws Exception {
    Standalone.setArt(a[0]);
    SwingUtilities.invokeAndWait(() -> { try { run(a[1]); } catch (Exception e) { throw new RuntimeException(e); } });
    System.exit(bad ? 1 : 0);
  }
  static boolean bad;
  static int diff(BufferedImage x, BufferedImage y) { int n = 0; for (int i = 0; i < x.getWidth(); i++) for (int j = 0; j < x.getHeight(); j++) { int p = x.getRGB(i, j), q = y.getRGB(i, j); for (int s = 0; s < 32; s += 8) if (Math.abs((p >> s & 255) - (q >> s & 255)) > 2) { n++; break; } } return n; }
  static BufferedImage shot(GamePanel p, double dpr, boolean layer) throws Exception {
    BoardLayer.ON = layer;
    BufferedImage im = new BufferedImage((int) (1440 * dpr), (int) (810 * dpr), BufferedImage.TYPE_INT_RGB);
    Graphics2D g = im.createGraphics(); g.scale(dpr, dpr);

    p.printAll(g); g.dispose(); return im;
  }
  static void run(String code) throws Exception {
    Game g = new Game(Scenario.parse(Scenarios.text(code)), new Random(3));
    Standalone s = new Standalone(g); s.panel = new GamePanel(s); g.start(Standalone.startOptions());
    GamePanel p = s.panel; p.setSize(1440, 810); Standalone.layout(p); p.refresh(); Standalone.layout(p);
    if (System.getProperty("time") != null) {
      for (double dpr : new double[] { 1, 2 }) for (boolean on : new boolean[] { false, true, false, true }) {
        BoardLayer.ON = on; BufferedImage im = new BufferedImage((int) (1440 * dpr), (int) (810 * dpr), BufferedImage.TYPE_INT_RGB);
        for (int i = 0; i < 20; i++) { Graphics2D gg = im.createGraphics(); gg.scale(dpr, dpr); p.board.paint(gg); gg.dispose(); }
        long t0 = System.nanoTime(); int n = 100;
        for (int i = 0; i < n; i++) { Graphics2D gg = im.createGraphics(); gg.scale(dpr, dpr); p.board.paint(gg); gg.dispose(); }
        System.out.printf("%s dpr=%.0f layer=%s: %.1f ms per board frame%n", code, dpr, on, (System.nanoTime() - t0) / 1e6 / n);
      }
      return;
    }
    for (boolean flip : new boolean[] { false, true }) for (double dpr : new double[] { 1, 1.25, 2 }) {
      p.board.flipped = flip;
      int r0 = p.board.boardLayer.redraws();
      BufferedImage a = shot(p, dpr, false), b0 = shot(p, dpr, true), b = shot(p, dpr, true);
      int r1 = p.board.boardLayer.redraws();
      int dn = diff(a, b); if (dn > 20) bad = true;
      System.out.println(code + " flip=" + flip + " dpr=" + dpr + " differing pixels (direct vs second cached frame): " + dn + " redraws " + (r1 - r0));
    }
    // dragging the map at 125%, 150% and 175% display scaling moves the kept picture, no board redraw at each step
    // (BoardCanvas.layoutView puts the board's corner on a whole screen pixel; Napoleonics PR 462, 2 Jan 2027)
    p.board.flipped = false;
    boolean wz = ViewOptions.on(ViewOptions.Opt.WHEEL_ZOOM); ViewOptions.setQuiet(ViewOptions.Opt.WHEEL_ZOOM, true);
    for (double dpr : new double[] { 1.25, 1.5, 1.75 }) {
      shot(p, dpr, true); p.board.userZoom = 1.4; p.board.layoutView(); shot(p, dpr, true);
      int r0 = p.board.boardLayer.redraws();
      for (int i = 0; i < 10; i++) { p.board.panX += 13; p.board.panY += 7; p.board.layoutView(); shot(p, dpr, true); }
      int r1 = p.board.boardLayer.redraws();
      if (r1 - r0 > 0) bad = true;
      System.out.println(code + " dpr=" + dpr + " drag of 10 steps: board redraws " + (r1 - r0));
    }
    p.board.userZoom = 1; p.board.panX = p.board.panY = 0; p.board.layoutView(); ViewOptions.setQuiet(ViewOptions.Opt.WHEEL_ZOOM, wz);
  }
}
