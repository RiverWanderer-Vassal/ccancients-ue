// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;
import ccaue.engine.*; import ccaue.engine.Board.Hex;
import java.awt.*; import java.awt.geom.Point2D; import java.awt.image.BufferedImage; import java.io.File; import java.util.*; import javax.imageio.ImageIO; import javax.swing.SwingUtilities;
/**
 * Every army's block colour in every block view (coordinator, 2 Jan 2027, after Medieval's red blocks lost their top and
 * side to its relabel code): a foot unit with its Leader and a mounted unit with its Leader for each of the eight army
 * arts, in Blocks flat and tilted, One block flat and tilted, and Labels. One sheet: an army a row pair, a view a column.
 * Look for blocks without a top or side, or shading unlike their Leader's.
 * Run: javac -cp "build/mod:$V/*" -d /tmp/h harness/ccaue/ui/ArmyColoursShot.java;
 *      xvfb-run java -Dccaue.art=art -cp "/tmp/h:build/mod:$V/*" ccaue.ui.ArmyColoursShot out.png
 */
public final class ArmyColoursShot {
  static final String[][] ARMIES = { { "car", "car_inf_hv", "car_cav_md", "car_leader" }, { "rom", "rom_inf_hv", "rom_cav_md", "rom_leader_grey" },
    { "bar", "bar_inf_lt", "bar_cav_med", "bar_leader" }, { "est", "est_inf_hvy", "est_cav_med", "est_leader" }, { "grk", "grk_inf_hop2", "grk_cav_med", "grk_leader" },
    { "spa", "spa_inf_hop", "spa_cav_med", "spa_leader" }, { "rom2", "rom2_inf_hvy", "rom2_cav_med", "rom2_leader" }, { "rom3", "rom3_inf_hvy", "rom3_cav_med", "rom3_leader" } };
  /** name, one block, labels, tilt */
  static final Object[][] VIEWS = { { "Blocks flat", false, false, false }, { "Blocks tilted", false, false, true }, { "One block flat", true, false, false },
    { "One block tilted", true, false, true }, { "Labels", false, true, false } };
  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccaue.art", "art"));
    StringBuilder t = new StringBuilder("code: ZZ2\ncollection: Test\nname: Test\ndate: 1 BC\nboard: 13 9\nside: TOP Carthaginian cards=5 colour=tan art=car\nside: BOTTOM Roman cards=5 first colour=red art=rom\nbanners: 5\n");
    java.util.List<String[]> cells = new ArrayList<>(); char id = 'A';
    for (int k = 0; k < ARMIES.length; k++) {
      String[] ar = ARMIES[k]; int col = 2 + (k % 4) * 3, row = k < 4 ? 2 : 6;
      t.append("unit: TOP HI ").append(col).append(',').append(row).append(" art=").append(ar[1]).append('\n');
      t.append("leader: TOP ").append(id++).append(' ').append(col).append(',').append(row).append(" art=").append(ar[3]).append('\n');
      t.append("unit: TOP MC ").append(col + 1).append(',').append(row + 1).append(" art=").append(ar[2]).append('\n');
      t.append("leader: TOP ").append(id++).append(' ').append(col + 1).append(',').append(row + 1).append(" art=").append(ar[3]).append('\n');
      cells.add(new String[] { ar[0] + " foot", col + "," + row }); cells.add(new String[] { ar[0] + " mounted", (col + 1) + "," + (row + 1) });
    }
    int w = 1440, h = 875, cell = 170;
    Object[] hold = new Object[2];
    SwingUtilities.invokeAndWait(() -> { Scenario sc = Scenario.parse(t.toString()); if (!sc.problems.isEmpty()) System.out.println("problems " + sc.problems);
      Game g = new Game(sc, new Random(3)); Standalone s = new Standalone(g); GamePanel p = s.panel = new GamePanel(s); p.setSize(w, h); Standalone.layout(p); g.start(); p.refresh(); hold[0] = g; hold[1] = p; });
    GamePanel p = (GamePanel) hold[1]; BoardCanvas b = p.board();
    BufferedImage sheet = new BufferedImage(150 + VIEWS.length * (cell + 10), 40 + cells.size() * (cell + 10), BufferedImage.TYPE_INT_RGB);
    Graphics2D sg = sheet.createGraphics(); sg.setColor(Color.WHITE); sg.fillRect(0, 0, sheet.getWidth(), sheet.getHeight());
    sg.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON); sg.setColor(Color.BLACK); sg.setFont(new Font("DejaVu Sans", Font.BOLD, 14));
    for (int v = 0; v < VIEWS.length; v++) sg.drawString((String) VIEWS[v][0], 150 + v * (cell + 10), 25);
    for (int k = 0; k < cells.size(); k++) sg.drawString(cells.get(k)[0], 10, 40 + k * (cell + 10) + cell / 2);
    for (int v = 0; v < VIEWS.length; v++) {
      Object[] vw = VIEWS[v];
      for (int k = 0; k < cells.size(); k++) {
        Hex hx = Board.parse(cells.get(k)[1]); BufferedImage im = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB); Point2D[] sp = new Point2D[1];
        SwingUtilities.invokeAndWait(() -> {
          ViewOptions.setQuiet(ViewOptions.Opt.FIGURES, false); ViewOptions.setQuiet(ViewOptions.Opt.V4_COUNTERS, (Boolean) vw[2]); ViewOptions.setQuiet(ViewOptions.Opt.SINGLE_NUMBER, (Boolean) vw[1] && !Boolean.getBoolean("icons"));
          ViewOptions.setQuiet(ViewOptions.Opt.SINGLE_ICONS, (Boolean) vw[1] && Boolean.getBoolean("icons"));   // -Dicons=true: One block with strength icons on the block's side ViewOptions.setQuiet(ViewOptions.Opt.TILT, (Boolean) vw[3]);
          b.userZoom = 1; b.panX = b.panY = 0; b.layoutView(); b.userZoom = 3.2; b.layoutView();
          for (int it = 0; it < 6; it++) { Point2D cc = b.centre(hx); Point2D s0 = b.toScreen(cc.getX(), cc.getY()); b.panX += b.getWidth() / 2.0 - s0.getX(); b.panY += b.getHeight() / 2.0 - s0.getY(); b.layoutView(); }
          p.refresh(); });
        if ((Boolean) vw[3]) { SwingUtilities.invokeAndWait(() -> { Graphics2D gr = im.createGraphics(); b.paintComponent(gr); gr.dispose(); }); for (int q = 0; q < 60; q++) { Thread.sleep(20); SwingUtilities.invokeAndWait(() -> { }); } }
        SwingUtilities.invokeAndWait(() -> { Graphics2D gr = im.createGraphics(); b.paintComponent(gr); gr.dispose(); Point2D cc = b.centre(hx); sp[0] = b.toScreen(cc.getX(), cc.getY()); });
        int half = (int) (BoardCanvas.R * 3.2 * 0.6), x0 = (int) sp[0].getX() - half, y0 = (int) sp[0].getY() - half;
        BufferedImage crop = new BufferedImage(2 * half, 2 * half, BufferedImage.TYPE_INT_RGB); Graphics2D cg = crop.createGraphics(); cg.drawImage(im, -x0, -y0, null); cg.dispose();
        sg.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        sg.drawImage(crop, 150 + v * (cell + 10), 35 + k * (cell + 10), cell, cell, null);
      }
    }
    ImageIO.write(sheet, "png", new File(a[0])); System.exit(0);
  }
}
