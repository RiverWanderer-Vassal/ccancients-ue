// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;

import ccaue.engine.*;
import ccaue.engine.Board.*;
import java.awt.*;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.*;
import javax.imageio.ImageIO;
import javax.swing.SwingUtilities;

/**
 * One block as Napoleonics (core v0.238.0; Mark, 1 Jan 2027, 12:16: "show me that example for each of the four games"):
 * a Leader with a foot, a mounted and a large unit (elephants or chariots), each from the first scenario in the list that
 * has one, in One block with a number, flat and tilted; then Labels flat. Saves &lt;out&gt;.
 *   xvfb-run -a java -Dccaue.art=art -cp "build/cuo:build/mod:$V/*" ccaue.ui.OneBlockShot out.png 001 002 ...
 */
public final class OneBlockShot {
  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccaue.art", "art"));
    int w = 1440, h = 875, cell = 300;
    String[] kinds = { "foot", "mounted", "large" };
    Object[][] found = new Object[3][];   // {code, hex}
    for (int i = 1; i < a.length && (found[0] == null || found[1] == null || found[2] == null); i++) {
      String code = a[i];
      Scenario sc; try { sc = Scenario.parse(Scenarios.text(code)); } catch (RuntimeException e) { continue; }
      Game g = new Game(sc, new Random(3));
      for (Hex hx : g.board.allHexes()) {
        Piece u = g.unitAt(hx); if (u == null || g.leaderAt(hx) == null) continue;
        BufferedImage im = BoardCanvas.art(u); if (im == null) continue;
        int wpx = im.getWidth(), k = wpx <= 95 ? 0 : wpx <= 105 ? 1 : 2;
        if (found[k] == null) found[k] = new Object[] { code, hx };
      }
    }
    String[][] rows = { { "One block, flat", "ONE", "0" }, { "One block, tilted", "ONE", "1" }, { "Labels, flat", "LABELS", "0" } };
    BufferedImage sheet = new BufferedImage(190 + 3 * cell, 34 + rows.length * cell, BufferedImage.TYPE_INT_RGB);
    Graphics2D sg = sheet.createGraphics(); sg.setColor(new Color(0xf8f6f0)); sg.fillRect(0, 0, sheet.getWidth(), sheet.getHeight());
    sg.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    sg.setColor(Color.DARK_GRAY); sg.setFont(new Font("SansSerif", Font.BOLD, 15));
    for (int c = 0; c < 3; c++) sg.drawString("Leader with " + kinds[c] + (found[c] == null ? " (none found)" : " (" + found[c][0] + ")"), 190 + c * cell + 10, 22);
    for (int c = 0; c < 3; c++) {
      if (found[c] == null) continue;
      String code = (String) found[c][0]; Hex hx = (Hex) found[c][1]; Object[] hold = new Object[2];
      SwingUtilities.invokeAndWait(() -> {
        Game g = new Game(Scenario.parse(Scenarios.text(code)), new Random(3));
        Standalone s = new Standalone(g); GamePanel p = s.panel = new GamePanel(s);
        p.setSize(w, h); Standalone.layout(p); g.start(); p.refresh(); hold[0] = g; hold[1] = p;
      });
      GamePanel p = (GamePanel) hold[1]; BoardCanvas b = p.board();
      for (int r = 0; r < rows.length; r++) {
        String[] v = rows[r]; boolean tilt = v[2].equals("1");
        if (c == 0) { sg.setColor(Color.DARK_GRAY); sg.drawString(v[0], 8, 34 + r * cell + cell / 2); }
        BufferedImage im = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB); Point2D[] sp = new Point2D[1];
        SwingUtilities.invokeAndWait(() -> {
          ViewOptions.setQuiet(ViewOptions.Opt.FIGURES, false); ViewOptions.setQuiet(ViewOptions.Opt.V4_COUNTERS, v[1].equals("LABELS"));
          ViewOptions.setQuiet(ViewOptions.Opt.SINGLE_NUMBER, v[1].equals("ONE")); ViewOptions.setQuiet(ViewOptions.Opt.SINGLE_ICONS, false);
          ViewOptions.setQuiet(ViewOptions.Opt.V4_NUMBER, true); ViewOptions.setQuiet(ViewOptions.Opt.TILT, tilt);
          b.userZoom = 1; b.panX = b.panY = 0; b.layoutView(); b.userZoom = 3.2; b.layoutView();
          for (int it = 0; it < 6; it++) { Point2D cc = b.centre(hx); Point2D s0 = b.toScreen(cc.getX(), cc.getY()); b.panX += b.getWidth() / 2.0 - s0.getX(); b.panY += b.getHeight() / 2.0 - s0.getY(); b.layoutView(); }
          p.refresh();
        });
        for (int k = 0; k < 30 && tilt; k++) { Thread.sleep(20); SwingUtilities.invokeAndWait(() -> { }); }
        SwingUtilities.invokeAndWait(() -> { Graphics2D gr = im.createGraphics(); b.paintComponent(gr); gr.dispose(); Point2D cc = b.centre(hx); sp[0] = b.toScreen(cc.getX(), cc.getY()); });
        int half = (int) (BoardCanvas.R * 3.2 * 1.05), x0 = (int) sp[0].getX() - half, y0 = (int) sp[0].getY() - half;
        BufferedImage crop = new BufferedImage(2 * half, 2 * half, BufferedImage.TYPE_INT_RGB);
        Graphics2D cg = crop.createGraphics(); cg.drawImage(im, -x0, -y0, null); cg.dispose();
        sg.drawImage(crop, 190 + c * cell + 5, 34 + r * cell + 5, cell - 10, cell - 10, null);
      }
    }
    sg.dispose(); ImageIO.write(sheet, "png", new File(a[0]));
    System.out.println("found " + Arrays.deepToString(found));
    System.exit(0);
  }
}
