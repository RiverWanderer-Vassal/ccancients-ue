package ccaue.ui;
import ccaue.engine.*; import ccaue.engine.Board.Hex;
import java.awt.*; import java.awt.geom.Point2D; import java.awt.image.BufferedImage; import java.io.File; import java.util.*; import javax.imageio.ImageIO; import javax.swing.SwingUtilities;
/** Ancients hex mixes in the multi-block view (core FlatBlocks, the v12 sheet) or, with -Done=true, the One block view (core OneBlockLayout) (flat, or tilted with -Dtilt=true), one zoomed crop each, as a sheet. */
public final class FlatBlocksShot {
  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccaue.art", "art"));
    String[][] cases = {   // title, hex, lines
      { "Foot + Leader", "2,2", "unit: TOP MI 2,2 art=car_inf_md", "leader: TOP A 2,2 art=car_leader" },
      { "Cavalry + Leader", "4,2", "unit: TOP MC 4,2 art=car_cav_md", "leader: TOP B 4,2 art=car_leader" },
      { "Elephant + Leader", "6,2", "unit: TOP EL 6,2 art=car_elephant", "leader: TOP C 6,2 art=car_leader" },
      { "Chariot + Leader", "8,2", "unit: TOP HCH 8,2 art=car_char", "leader: TOP D 8,2 art=car_leader" },
      { "Special unit + Leader", "10,2", "unit: TOP HI 10,2 art=car_inf_hv special=Sacred_Band", "leader: TOP E 10,2 art=car_leader" },
      { "Foot on a base block", "2,5", "unit: TOP MI 2,5 art=car_inf_md", "wagon: TOP 2,5" },
      { "Cavalry on a base block", "4,5", "unit: TOP MC 4,5 art=car_cav_md", "wagon: TOP 4,5" },
      { "Elephant on a base block", "6,5", "unit: TOP EL 6,5 art=car_elephant", "wagon: TOP 6,5" },
      { "Leader on a base block", "8,5", "leader: TOP F 8,5 art=car_leader", "wagon: TOP 8,5" },
      { "Special foot + Leader on a base block", "10,5", "unit: TOP HI 10,5 art=car_inf_hv special=Sacred_Band", "leader: TOP G 10,5 art=car_leader", "wagon: TOP 10,5" },
      { "Base block alone", "2,8", "wagon: TOP 2,8" },
      { "Elephant alone", "4,8", "unit: TOP EL 4,8 art=car_elephant" },
      { "War machine", "6,8", "unit: TOP WM 6,8 art=rom_warmachine" },
      { "Foot, 2 blocks + Leader", "8,8", "unit: TOP MI 8,8 art=car_inf_md blocks=2", "leader: TOP H 8,8 art=car_leader" },
      { "Special unit, 3 blocks", "10,8", "unit: TOP HI 10,8 art=car_inf_hv blocks=3 special=Sacred_Band" },
      { "Special foot on a base block", "2,11", "unit: TOP HI 2,11 art=car_inf_hv special=Sacred_Band", "wagon: TOP 2,11" },
      { "Foot, 5 blocks, on a base block", "4,11", "unit: TOP MI 4,11 art=car_inf_md blocks=5", "wagon: TOP 4,11" },
      { "Foot, 5 blocks + Leader on a base block", "6,11", "unit: TOP MI 6,11 art=car_inf_md blocks=5", "leader: TOP J 6,11 art=car_leader", "wagon: TOP 6,11" },
      { "Special foot, 5 blocks, on a base block", "8,11", "unit: TOP HI 8,11 art=car_inf_hv blocks=5 special=Sacred_Band", "wagon: TOP 8,11" } };
    if (Boolean.getBoolean("pairs")) cases = new String[][] {   // a special unit with no Leader: unit and marker centred together (core CentredPair)
      { "Special foot, 1 block", "2,2", "unit: TOP HI 2,2 art=car_inf_hv blocks=1 special=Sacred_Band" },
      { "Special foot, 2 blocks", "4,2", "unit: TOP HI 4,2 art=car_inf_hv blocks=2 special=Sacred_Band" },
      { "Special foot, 3 blocks", "6,2", "unit: TOP HI 6,2 art=car_inf_hv blocks=3 special=Sacred_Band" },
      { "Special foot, 4 blocks", "8,2", "unit: TOP HI 8,2 art=car_inf_hv blocks=4 special=Sacred_Band" },
      { "Special cavalry, 2 blocks", "2,5", "unit: TOP HC 2,5 art=car_cav_hv blocks=2 special=Sacred_Band" },
      { "Special cavalry, 3 blocks", "4,5", "unit: TOP HC 4,5 art=car_cav_hv blocks=3 special=Sacred_Band" },
      { "Special cavalry, 4 blocks", "6,5", "unit: TOP HC 6,5 art=car_cav_hv blocks=4 special=Sacred_Band" },
      { "Special foot + Leader (unchanged)", "8,5", "unit: TOP HI 8,5 art=car_inf_hv special=Sacred_Band", "leader: TOP E 8,5 art=car_leader" } };
    if (Boolean.getBoolean("low")) cases = new String[][] {   // one block left plus a Leader (Mark, 2 Jan 2027: "too low in the hex")
      { "Foot, 1 block + Leader", "2,2", "unit: TOP MI 2,2 art=car_inf_md blocks=1", "leader: TOP A 2,2 art=car_leader" },
      { "Cavalry, 1 block + Leader", "4,2", "unit: TOP MC 4,2 art=car_cav_md blocks=1", "leader: TOP B 4,2 art=car_leader" },
      { "Special foot, 1 block + Leader", "6,2", "unit: TOP HI 6,2 art=car_inf_hv blocks=1 special=Sacred_Band", "leader: TOP C 6,2 art=car_leader" },
      { "Special cavalry, 1 block + Leader", "8,2", "unit: TOP HC 8,2 art=car_cav_hv blocks=1 special=Sacred_Band", "leader: TOP D 8,2 art=car_leader" } };
    StringBuilder t = new StringBuilder("code: ZZ1\ncollection: Test\nname: Test\ndate: 1 BC\nboard: 13 12\nside: TOP Carthaginian cards=5 colour=tan art=car\nside: BOTTOM Roman cards=5 first colour=red art=rom\nbanners: 6\n");
    java.util.List<String> wag = new ArrayList<>();
    for (String[] c : cases) for (int i = 2; i < c.length; i++) { if (c[i].startsWith("wagon: TOP ")) wag.add(c[i].substring(11)); else t.append(c[i]).append('\n'); }
    t.append("wagon: TOP ").append(String.join(" ", wag)).append('\n');
    t.append("unit: BOTTOM MI 12,12 art=rom_inf_md\nleader: BOTTOM Z 12,12 art=rom_leader_grey\n");
    boolean tilt = Boolean.getBoolean("tilt"); int w = 1440, h = 875, cell = Integer.getInteger("cell", 330), cols = Boolean.getBoolean("pairs") || Boolean.getBoolean("low") ? 4 : 5, rows = Boolean.getBoolean("low") ? 1 : Boolean.getBoolean("pairs") ? 2 : 4;
    Object[] hold = new Object[2];
    SwingUtilities.invokeAndWait(() -> { Scenario sc = Scenario.parse(t.toString()); if (!sc.problems.isEmpty()) System.out.println("problems " + sc.problems);
      Game g = new Game(sc, new Random(3)); Standalone s = new Standalone(g); GamePanel p = s.panel = new GamePanel(s); p.setSize(w, h); Standalone.layout(p); g.start(); p.refresh(); hold[0] = g; hold[1] = p; });
    Game g = (Game) hold[0]; GamePanel p = (GamePanel) hold[1]; BoardCanvas b = p.board();
    BufferedImage sheet = new BufferedImage(30 + cols * (cell + 20), 30 + rows * (cell + 40), BufferedImage.TYPE_INT_RGB);
    Graphics2D sg = sheet.createGraphics(); sg.setColor(Color.WHITE); sg.fillRect(0, 0, sheet.getWidth(), sheet.getHeight()); sg.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON); sg.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    for (int k = 0; k < cases.length; k++) {
      Hex hx = Board.parse(cases[k][1]); BufferedImage im = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB); Point2D[] sp = new Point2D[1];
      SwingUtilities.invokeAndWait(() -> {
        ViewOptions.setQuiet(ViewOptions.Opt.FIGURES, false); ViewOptions.setQuiet(ViewOptions.Opt.V4_COUNTERS, Boolean.getBoolean("labels")); ViewOptions.setQuiet(ViewOptions.Opt.SINGLE_NUMBER, Boolean.getBoolean("one")); ViewOptions.setQuiet(ViewOptions.Opt.SINGLE_ICONS, false); ViewOptions.setQuiet(ViewOptions.Opt.TILT, tilt);
        b.userZoom = 1; b.panX = b.panY = 0; b.layoutView(); b.userZoom = 3.2; b.layoutView();
        for (int it = 0; it < 6; it++) { Point2D cc = b.centre(hx); Point2D s0 = b.toScreen(cc.getX(), cc.getY()); b.panX += b.getWidth() / 2.0 - s0.getX(); b.panY += b.getHeight() / 2.0 - s0.getY(); b.layoutView(); }
        p.refresh(); });
      // tilted: the first paint asks core's TiltView for the board picture of this view (made on its worker, as in play, where a
      // repaint follows); the canvas is not on screen here, so paint, wait for the worker, then paint the picture used
      if (tilt) { SwingUtilities.invokeAndWait(() -> { Graphics2D gr = im.createGraphics(); b.paintComponent(gr); gr.dispose(); });
        for (int q = 0; q < Integer.getInteger("settle", 100); q++) { Thread.sleep(20); SwingUtilities.invokeAndWait(() -> { }); } }
      SwingUtilities.invokeAndWait(() -> { Graphics2D gr = im.createGraphics(); b.paintComponent(gr); gr.dispose(); Point2D cc = b.centre(hx); sp[0] = b.toScreen(cc.getX(), cc.getY()); });
      if (System.getProperty("full") != null && cases[k][1].equals(System.getProperty("full"))) ImageIO.write(im, "png", new File("/tmp/full-" + k + ".png"));
      int half = (int) (BoardCanvas.R * 3.2 * Double.parseDouble(System.getProperty("crop", "0.63"))), x0 = (int) sp[0].getX() - half, y0 = (int) sp[0].getY() - half;
      BufferedImage crop = new BufferedImage(2 * half, 2 * half, BufferedImage.TYPE_INT_RGB); Graphics2D cg = crop.createGraphics(); cg.drawImage(im, -x0, -y0, null); cg.dispose();
      int col = k % cols, row = k / cols, X = 30 + col * (cell + 20), Y = 30 + row * (cell + 40);
      sg.drawImage(crop, X, Y + 28, cell, cell, null); sg.setColor(Color.BLACK); sg.setFont(new Font("DejaVu Sans", Font.BOLD, 15)); FontMetrics fm = sg.getFontMetrics(); sg.drawString(cases[k][0], X + cell / 2 - fm.stringWidth(cases[k][0]) / 2, Y + 18);
    }
    ImageIO.write(sheet, "png", new File(a[0])); System.exit(0);
  }
}
