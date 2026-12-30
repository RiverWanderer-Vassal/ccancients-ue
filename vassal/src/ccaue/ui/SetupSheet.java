// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;

import ccue.engine.Side;
import ccaue.engine.*;
import ccaue.engine.Board.Hex;
import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.util.*;
import java.util.List;

/**
 * The scenario browser's GMT view (core standard "The scenario browser", Mark 23 Nov 2026: "GMT map format"): a
 * scenario's opening position laid out as GMT's CCA scenario books and commandsandcolors.net print a map. A title bar
 * (the scenario's number, its year, its name), and above and below the battlefield each army's strip: its Victory
 * Banners as boxes (a star beside the army that moves first), its name on a ribbon in its colour, and its Command cards.
 * On the battlefield each unit is its label with its blocks in a box at the corner (and its special name under it), each
 * Leader his label with his name; the terrain is the battlefield's own. The sheet is never turned round: the top army
 * is at the top, as printed.
 *
 * <p>The picture keeps the painted battlefield's hex layout ({@link BoardCanvas#probe}), only framed differently, so the
 * browser's hover cards and tours find the same hexes on it ({@link #probe}). Game-only (CCA's labels and strips); the
 * idea is CCN's SetupSheet and is in core's seeding candidates.
 */
final class SetupSheet {
  private SetupSheet() {}
  static final double R = BoardCanvas.R, SQ3 = BoardCanvas.SQ3;
  /** The title bar and each army's strip, in board units. */
  static final double HEAD = 0.78 * R, STRIP = 0.86 * R;
  static final Color STRIP_BG = new Color(0x4a3f2c), TITLE_BG = new Color(0xe07a1f), CODE_BG = new Color(0x161616), DATE_BG = new Color(0x2f5d2f);

  /** The sheet's height for its width, as laid out by {@link #probe}. */
  static double heightUnits(BoardCanvas bc) { return HEAD + STRIP + (bc.boardH() - 2 * BoardCanvas.BAND) + STRIP; }

  /**
   * The browser's battlefield laid out as the sheet (width pixels wide): the painted preview's hexes, moved down under
   * the title and the top army's strip. Its ox, oy and scale place the board on the picture, so it finds the hex under a
   * point of it as the painted preview's does.
   */
  static BoardCanvas probe(Game g, int width) {
    BoardCanvas bc = BoardCanvas.probe(g, width, false);
    double scale = width / bc.boardW();
    bc.scale = scale; bc.ox = 0; bc.oy = (HEAD + STRIP - BoardCanvas.BAND) * scale;
    bc.setSize(width, (int) Math.round(heightUnits(bc) * scale));
    return bc;
  }

  /** A scenario's battlefield with none of its pieces (the terrain under the sheet's own labels). */
  static Game bare(Game full) {
    try { Scenario sc = Scenario.parse(full.scenario.source); sc.units.clear(); sc.leaders.clear(); sc.wagons.clear(); return new Game(sc); }
    catch (RuntimeException e) { return full; }
  }

  /** The opening position as the sheet, width pixels wide. */
  static BufferedImage render(Game g, int width) {
    BoardCanvas bc = probe(g, width);
    BoardCanvas terrain = probe(bare(g), width);
    BufferedImage im = new BufferedImage(bc.getWidth(), bc.getHeight(), BufferedImage.TYPE_INT_RGB);
    Graphics2D gr = im.createGraphics();
    gr.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    gr.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    gr.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
    gr.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    gr.setColor(STRIP_BG); gr.fillRect(0, 0, im.getWidth(), im.getHeight());
    gr.scale(bc.scale, bc.scale);
    double W = bc.boardW(), fieldH = bc.boardH() - 2 * BoardCanvas.BAND;
    // the battlefield: its own art and terrain, without the painted view's army bands
    Graphics2D bf = (Graphics2D) gr.create();
    bf.clip(new Rectangle2D.Double(0, HEAD + STRIP, W, fieldH));
    bf.translate(0, HEAD + STRIP - BoardCanvas.BAND);
    // as GMT prints it (core SheetMap, v0.160.0; Mark, 30 Dec 2026: GMT-style maps for every scenario): white hexes with
    // grey outlines, the official terrain tiles on them, the dashed section lines; the books' labels and names over them
    ccue.ui.SheetMap.Sheet sh = new ccue.ui.SheetMap.Sheet(R);
    sh.frame = new Rectangle2D.Double(0, BoardCanvas.BAND, W, fieldH);
    for (Hex h : g.board.allHexes()) sh.hexes.add(terrain.centre(h));
    sh.terrain = q -> terrain.paintTerrainTiles(q);
    double secTop = BoardCanvas.BAND + R * 0.15, secBot = BoardCanvas.BAND + fieldH - R * 0.15;
    for (int ex : g.board.sectionLines()) sh.sections.add(new double[] { (terrain.x0() + ex * BoardCanvas.XSTEP) * BoardCanvas.S, secTop, secBot, 0 });
    sh.over = q -> { terrain.paintLabels(q); paintPieces(q, bc, g); };
    ccue.ui.SheetMap.paint(bf, sh);
    bf.dispose();
    title(gr, g, W);
    Side top = Side.TOP, bottom = Side.BOTTOM;
    strip(gr, g, bc, top, HEAD, W);
    strip(gr, g, bc, bottom, HEAD + STRIP + fieldH, W);
    gr.dispose();
    return im;
  }

  /** The title bar: the number on black, the year on green, the name on orange (as the scenario books). */
  static void title(Graphics2D g, Game gm, double W) {
    Scenario s = gm.scenario;
    String code = ScenarioBrowser.shortCode(s.code), date = I18n.text().scenarioPart(s, "date"), name = I18n.text().scenarioPart(s, "name");
    Font f = new Font("SansSerif", Font.BOLD, (int) Math.round(HEAD * 0.56));
    g.setFont(f); FontMetrics fm = g.getFontMetrics();
    double pad = HEAD * 0.28, x = 0;
    double cw = fm.stringWidth(code) + 2 * pad;
    g.setColor(CODE_BG); g.fill(new Rectangle2D.Double(x, 0, cw, HEAD)); g.setColor(Color.WHITE); g.drawString(code, (float) (x + pad), (float) (HEAD / 2 + fm.getAscent() / 2.0 - fm.getDescent() / 2.0));
    x += cw;
    if (!date.isEmpty()) {
      double dw = fm.stringWidth(date) + 2 * pad;
      g.setColor(DATE_BG); g.fill(new Rectangle2D.Double(x, 0, dw, HEAD)); g.setColor(Color.WHITE); g.drawString(date, (float) (x + pad), (float) (HEAD / 2 + fm.getAscent() / 2.0 - fm.getDescent() / 2.0));
      x += dw;
    }
    g.setPaint(new GradientPaint((float) x, 0, TITLE_BG, (float) W, 0, new Color(0xf0a24a))); g.fill(new Rectangle2D.Double(x, 0, W - x, HEAD));
    g.setColor(new Color(0x1d1206));
    String t = name;   // a long name: smaller type, then two lines in the head; never cut (core "Wrap, never truncate")
    int room = (int) (W - x - 2 * pad);
    if (fm.stringWidth(t) > room) { Font sf = TextFit.fitLines(g, TextFit.shrink(g, g.getFont(), t, room, (float) (g.getFont().getSize2D() * 0.7)), t, room, (int) Math.max(1, HEAD / g.getFontMetrics(g.getFont().deriveFont(g.getFont().getSize2D() * 0.7f)).getHeight()), g.getFont().getSize2D() * 0.45f); g.setFont(sf); fm = g.getFontMetrics(); }
    int n = TextFit.count(fm, t, room); if (n * fm.getHeight() > HEAD + 2) TextFit.cut("setup sheet head", t);
    TextFit.draw(g, t, W - pad - TextFit.widest(fm, t, room), (HEAD - n * fm.getHeight()) / 2.0 + fm.getAscent(), TextFit.widest(fm, t, room), 1);
    g.setColor(new Color(0, 0, 0, 120)); g.fill(new Rectangle2D.Double(0, HEAD - 2, W, 2));
  }

  /** An army's strip: its banners to win (a star by the army that moves first), its ribbon, its Command cards. */
  static void strip(Graphics2D g, Game gm, BoardCanvas bc, Side sd, double y, double W) {
    Scenario s = gm.scenario;
    double h = STRIP, box = h * 0.56, gap = box * 0.18, x = h * 0.3, cy = y + h / 2;
    int need = s.sideBanners.getOrDefault(sd, s.banners);
    for (int i = 0; i < need; i++) {   // the banners to win: black boxes, as the books print them
      RoundRectangle2D r = new RoundRectangle2D.Double(x, cy - box / 2, box * 0.82, box, box * 0.25, box * 0.25);
      g.setColor(new Color(0x111111)); g.fill(r); g.setColor(new Color(0xe9e2cf)); g.setStroke(new BasicStroke((float) (box * 0.06))); g.draw(r);
      x += box * 0.82 + gap;
    }
    if (s.first == sd) { x += gap; star(g, x + box / 2, cy, box * 0.55); }
    // the ribbon: the army's name in capitals, white on its colour, in the middle
    Color c = BoardCanvas.colour(s.colour.get(sd));
    String name = ScenarioBrowser.army(s, sd).toUpperCase(Locale.ROOT);
    Font f = new Font("Serif", Font.BOLD, (int) Math.round(h * 0.42)); g.setFont(f); FontMetrics fm = g.getFontMetrics();
    double rw = Math.max(fm.stringWidth(name) + h * 1.2, W * 0.16), rh = h * 0.62;
    RoundRectangle2D rb = new RoundRectangle2D.Double(W / 2 - rw / 2, cy - rh / 2, rw, rh, rh * 0.3, rh * 0.3);
    g.setColor(c); g.fill(rb); g.setColor(new Color(0xe9e2cf)); g.setStroke(new BasicStroke((float) (h * 0.05))); g.draw(rb);
    g.setColor(Color.WHITE); g.drawString(name, (float) (W / 2 - fm.stringWidth(name) / 2.0), (float) (cy + fm.getAscent() / 2.0 - fm.getDescent() / 2.0));
    // the Command cards: a box in the army's colour at the right
    String n = String.valueOf(s.cards.getOrDefault(sd, 0));
    double cb = h * 0.7, bx = W - h * 0.3 - cb;
    g.setColor(c.darker()); g.fill(new RoundRectangle2D.Double(bx, cy - cb / 2, cb, cb, cb * 0.2, cb * 0.2));
    g.setColor(new Color(0xe9e2cf)); g.draw(new RoundRectangle2D.Double(bx, cy - cb / 2, cb, cb, cb * 0.2, cb * 0.2));
    g.setFont(new Font("SansSerif", Font.BOLD, (int) Math.round(cb * 0.62))); fm = g.getFontMetrics();
    g.setColor(Color.WHITE); g.drawString(n, (float) (bx + cb / 2 - fm.stringWidth(n) / 2.0), (float) (cy + fm.getAscent() / 2.0 - fm.getDescent() / 2.0));
  }
  static void star(Graphics2D g, double cx, double cy, double r) {
    Path2D p = new Path2D.Double();
    for (int i = 0; i < 10; i++) { double a = -Math.PI / 2 + i * Math.PI / 5, rr = i % 2 == 0 ? r : r * 0.45; double x = cx + rr * Math.cos(a), y = cy + rr * Math.sin(a); if (i == 0) p.moveTo(x, y); else p.lineTo(x, y); }
    p.closePath(); g.setColor(new Color(0xf2b01e)); g.fill(p); g.setColor(new Color(0x6b4a07)); g.setStroke(new BasicStroke((float) (r * 0.1))); g.draw(p);
  }

  /** The units and Leaders as the books print them: the label, its blocks at its corner, names under them. */
  static void paintPieces(Graphics2D g, BoardCanvas bc, Game gm) {
    double hw = SQ3 * R, lab = hw * 0.6, ldr = hw * 0.36;
    for (Piece p : gm.pieces()) {
      if (p.gone || p.hex == null || p.isLeader() || !gm.board.onBoard(p.hex)) continue;
      Point2D c = bc.centre(p.hex);
      BufferedImage face = BoardCanvas.blockFace(BoardCanvas.art(p));
      double x = c.getX() - lab / 2, y = c.getY() - lab / 2 - R * 0.06;
      if (face != null) g.drawImage(face, (int) Math.round(x), (int) Math.round(y), (int) Math.round(lab), (int) Math.round(lab), null);
      else { g.setColor(BoardCanvas.colour(gm.scenario.colour.get(p.side))); g.fill(new Rectangle2D.Double(x, y, lab, lab)); }
      g.setColor(new Color(0x222222)); g.setStroke(new BasicStroke(1.4f)); g.draw(new Rectangle2D.Double(x, y, lab, lab));
      // the blocks: a white box at the label's lower right, as the books number them
      String n = String.valueOf(p.blocks); double nb = lab * 0.34;
      g.setColor(Color.WHITE); g.fill(new Rectangle2D.Double(x + lab - nb * 0.75, y + lab - nb * 0.75, nb, nb));
      g.setColor(new Color(0x222222)); g.draw(new Rectangle2D.Double(x + lab - nb * 0.75, y + lab - nb * 0.75, nb, nb));
      g.setFont(new Font("SansSerif", Font.BOLD, (int) Math.round(nb * 0.82))); FontMetrics fm = g.getFontMetrics();
      g.drawString(n, (float) (x + lab - nb * 0.75 + nb / 2 - fm.stringWidth(n) / 2.0), (float) (y + lab - nb * 0.75 + nb / 2 + fm.getAscent() / 2.0 - fm.getDescent() / 2.0));
      if (p.special != null && !p.special.isEmpty()) name(g, I18n.text().rawOr("special." + p.special, p.special), c.getX() - lab * 0.12, y + lab + nb * 0.25 + R * 0.24, R * 0.18);
    }
    for (Piece l : gm.pieces()) {
      if (l.gone || l.hex == null || !l.isLeader() || !gm.board.onBoard(l.hex)) continue;
      Point2D c = bc.centre(l.hex);
      boolean withUnit = gm.unitAt(l.hex) != null;
      double s = withUnit ? ldr : hw * 0.42, x = withUnit ? c.getX() + lab / 2 - s * 0.55 : c.getX() - s / 2, y = withUnit ? c.getY() - lab / 2 - R * 0.06 - s * 0.45 : c.getY() - s / 2 - R * 0.1;
      BufferedImage face = BoardCanvas.blockFace(BoardCanvas.art(l));
      if (face != null) g.drawImage(face, (int) Math.round(x), (int) Math.round(y), (int) Math.round(s), (int) Math.round(s), null);
      g.setColor(new Color(0x222222)); g.setStroke(new BasicStroke(1.2f)); g.draw(new Rectangle2D.Double(x, y, s, s));
      String nm = l.named() ? I18n.piece(gm, l) : null;   // no label on an unnamed leader (Mark, 27 Nov 2026)
      Piece under = withUnit ? gm.unitAt(l.hex) : null;
      double below = c.getY() - R * 0.06 + lab / 2 + lab * 0.34 * 0.25 + R * (under != null && under.special != null && !under.special.isEmpty() ? 0.52 : 0.26);
      if (nm != null && !nm.trim().isEmpty()) name(g, nm, c.getX(), withUnit ? below : y + s + R * 0.26, R * 0.21);
    }
  }
  /** A name in italic, dark with a light halo so it reads on any terrain. */
  static void name(Graphics2D g, String t, double cx, double baseline, double cap) {
    Font f = new Font("Serif", Font.BOLD | Font.ITALIC, (int) Math.round(cap * 1.45)); g.setFont(f);
    FontMetrics fm = g.getFontMetrics();
    double most = R * SQ3 * 0.98;   // a hex's width: a name never runs into its neighbour's
    if (fm.stringWidth(t) > most) { f = f.deriveFont((float) (f.getSize2D() * most / fm.stringWidth(t))); g.setFont(f); fm = g.getFontMetrics(); } float x = (float) (cx - fm.stringWidth(t) / 2.0), y = (float) baseline;
    java.awt.font.TextLayout tl = new java.awt.font.TextLayout(t, f, g.getFontRenderContext());
    Shape sh = tl.getOutline(AffineTransform.getTranslateInstance(x, y));
    g.setColor(new Color(255, 250, 235, 230)); g.setStroke(new BasicStroke((float) (cap * 0.32), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); g.draw(sh);
    g.setColor(new Color(0x1d1206)); g.fill(sh);
  }

  /** An objective hex (the sheet draws no marker: pointing at it lights the objective's hexes). */
  static boolean objective(Game gm, Hex h) {
    if (gm == null || h == null) return false;
    Scenario s = gm.scenario;
    for (Scenario.Hold o : s.holds) if (o.hexes.contains(h)) return true;
    for (Scenario.Exit o : s.exits) if (o.hexes.contains(h)) return true;
    return false;
  }

  /** What the sheet cannot draw for a game (empty: everything): a unit or Leader whose label art is missing, an army
   *  with no name for its ribbon. The harness's sheet sweep runs it over every scenario. */
  static List<String> check(Game gm) {
    List<String> out = new ArrayList<>();
    for (Piece p : gm.pieces()) {
      if (p.gone || p.hex == null || !gm.board.onBoard(p.hex)) continue;
      if (BoardCanvas.art(p) == null) out.add(p.hex + " " + (p.isLeader() ? "Leader" : String.valueOf(p.kind)) + ": no label art " + p.art);
    }
    for (Side sd : Side.values()) if (ScenarioBrowser.army(gm.scenario, sd).isEmpty()) out.add(sd + ": no army name for the ribbon");
    return out;
  }
}
