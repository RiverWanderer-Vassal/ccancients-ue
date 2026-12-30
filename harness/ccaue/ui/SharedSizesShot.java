// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;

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
 * The Labels and One block views at the shared sizes (core PieceSizes; Mark, 30 Dec 2026, "go with medium"): for each
 * scenario, the first hexes holding a unit with a Leader (and one without), zoomed, in Blocks, One block (number), One
 * block (icons) and Labels, flat and tilted; saves &lt;out&gt;/shared_&lt;code&gt;.png, one row per view.
 *   xvfb-run -a java -Dccaue.art=&lt;art&gt; -cp "build/mod:$V/*" ccaue.ui.SharedSizesShot out 001 EPIC01
 */
public final class SharedSizesShot {
  public static void main(String[] a) throws Exception {
    String out = a[0]; new File(out).mkdirs();
    Standalone.setArt(System.getProperty("ccaue.art", "art"));
    int w = 1440, h = 875, cell = 260;
    String[][] views = { { "Blocks", "BLOCKS" }, { "One block, number", "BLOCK_NUMBER" }, { "One block, icons", "BLOCK_ICONS" }, { "Labels", "LABELS" } };
    for (int i = 1; i < a.length; i++) {
      String code = a[i]; Object[] hold = new Object[2];
      SwingUtilities.invokeAndWait(() -> {
        Game g = new Game(Scenario.parse(Scenarios.text(code)), new Random(3));
        Standalone s = new Standalone(g); GamePanel p = s.panel = new GamePanel(s);
        p.setSize(w, h); Standalone.layout(p); g.start(); p.refresh(); hold[0] = g; hold[1] = p;
      });
      Game g = (Game) hold[0]; GamePanel p = (GamePanel) hold[1]; BoardCanvas b = p.board();
      java.util.List<Hex> pick = new ArrayList<>();
      for (Hex hx : g.board.allHexes()) if (g.unitAt(hx) != null && g.leaderAt(hx) != null && pick.size() < 3 && (pick.isEmpty() || g.unitAt(hx).kind.foot != g.unitAt(pick.get(0)).kind.foot || pick.size() == 2)) pick.add(hx);
      for (Hex hx : g.board.allHexes()) if (g.unitAt(hx) != null && g.leaderAt(hx) == null && pick.size() < 4) { pick.add(hx); break; }
      for (Hex hx : g.board.allHexes()) if (g.unitAt(hx) == null && g.leaderAt(hx) != null && pick.size() < 5) { pick.add(hx); break; }
      int cols = pick.size() * 2, rows = views.length;
      BufferedImage sheet = new BufferedImage(170 + cols * cell, 30 + rows * cell, BufferedImage.TYPE_INT_RGB);
      Graphics2D sg = sheet.createGraphics(); sg.setColor(new Color(0xf8f6f0)); sg.fillRect(0, 0, sheet.getWidth(), sheet.getHeight());
      sg.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
      sg.setColor(Color.DARK_GRAY); sg.setFont(new Font("SansSerif", Font.BOLD, 14));
      for (int c = 0; c < cols; c++) sg.drawString(c % 2 == 0 ? "flat" : "tilted", 170 + c * cell + cell / 2 - 18, 20);
      for (int r = 0; r < rows; r++) {
        String[] v = views[r]; sg.setColor(Color.DARK_GRAY); sg.drawString(v[0], 8, 30 + r * cell + cell / 2);
        for (int c = 0; c < cols; c++) {
          Hex hx = pick.get(c / 2); boolean tilt = c % 2 == 1; BufferedImage im = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
          Point2D[] sp = new Point2D[1];
          SwingUtilities.invokeAndWait(() -> {
            ViewOptions.setQuiet(ViewOptions.Opt.FIGURES, false); ViewOptions.setQuiet(ViewOptions.Opt.V4_COUNTERS, v[1].equals("LABELS"));
            ViewOptions.setQuiet(ViewOptions.Opt.SINGLE_NUMBER, v[1].equals("BLOCK_NUMBER")); ViewOptions.setQuiet(ViewOptions.Opt.SINGLE_ICONS, v[1].equals("BLOCK_ICONS"));
            ViewOptions.setQuiet(ViewOptions.Opt.V4_NUMBER, true);
            ViewOptions.setQuiet(ViewOptions.Opt.LEADER_NAME_PLATES, Boolean.getBoolean("names"));   // -Dnames=true: Leader names on their plates
            ViewOptions.setQuiet(ViewOptions.Opt.LEADER_STANDARD, Boolean.getBoolean("standard"));   // -Dstandard=true: Leaders as standards
            ViewOptions.setQuiet(ViewOptions.Opt.TILT, tilt);
            b.userZoom = 1; b.panX = b.panY = 0; b.layoutView(); b.userZoom = 3.2; b.layoutView();
            for (int it = 0; it < 6; it++) {   // tilted, the projection moves with the pan: settle it
              Point2D cc = b.centre(hx); Point2D s0 = b.toScreen(cc.getX(), cc.getY());
              b.panX += b.getWidth() / 2.0 - s0.getX(); b.panY += b.getHeight() / 2.0 - s0.getY(); b.layoutView();
            }
            p.refresh();
          });
          for (int k = 0; k < 30 && tilt; k++) { Thread.sleep(20); SwingUtilities.invokeAndWait(() -> { }); }
          SwingUtilities.invokeAndWait(() -> { Graphics2D gr = im.createGraphics(); b.paintComponent(gr); gr.dispose(); Point2D cc = b.centre(hx); sp[0] = b.toScreen(cc.getX(), cc.getY()); });
          int half = (int) (BoardCanvas.R * 3.2 * 0.95);
          int x0 = (int) sp[0].getX() - half, y0 = (int) sp[0].getY() - half;
          BufferedImage crop = new BufferedImage(2 * half, 2 * half, BufferedImage.TYPE_INT_RGB);
          Graphics2D cg = crop.createGraphics(); cg.drawImage(im, -x0, -y0, null); cg.dispose();
          sg.drawImage(crop, 170 + c * cell + 5, 30 + r * cell + 5, cell - 10, cell - 10, null);
        }
      }
      sg.dispose();
      ImageIO.write(sheet, "png", new File(out, "shared_" + code + ".png"));
      System.out.println(code + ": " + pick);
    }
    System.exit(0);
  }
}
