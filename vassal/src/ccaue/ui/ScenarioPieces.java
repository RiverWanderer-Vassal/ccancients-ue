// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;

import ccue.engine.Side;
import ccaue.engine.*;
import ccaue.engine.Board.Hex;
import ccaue.engine.Board.Terrain;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.*;
import java.util.List;
import javax.swing.*;

/**
 * The scenario browser's Game pieces list, the inventory of what to set out (core standard "The scenario browser"; as
 * CCN UE's, Mark 10-12 Nov 2026): counted from the scenario itself, so it always matches the map. For each army a
 * heading (its units, blocks and Leaders), then a row per block colour: each unit's block with its count (its blocks
 * in the hover), the Leaders' block with their number (named in the hover); then the terrain: each tile with its count,
 * the river and other tile pieces by shape. Every block is drawn at one scale, so each keeps its true size against the
 * others. A piece's hover card pops up over it, as on the battlefield. Zoom in and out and fit (kept for the session),
 * and the list can be saved as a text file ({@link #text}).
 */
final class ScenarioPieces extends JComponent implements Scrollable {
  static final Color INK = new Color(0x2b2418), SOFT = new Color(0x6b5a37), RULE = new Color(0xc9b88f), PAPER = new Color(0xfffdf6);
  /** One piece in a row: a picture (or text), how many, and its hover text. */
  static final class Entry {
    final BufferedImage pic; String text; final int count; final String tip;
    boolean block, tile;
    Hex hex; String card;
    String name; List<String> names;
    Entry(BufferedImage pic, String text, int count, String tip) { this.pic = pic; this.text = text; this.count = count; this.tip = tip; }
    Entry asBlock() { block = pic != null; return this; }
    Entry asTile() { tile = pic != null; return this; }
    Entry card(Hex h, String kind) { hex = h; card = kind; return this; }
    Entry named(String n) { name = n; if (pic == null && text == null) text = n; return this; }
  }
  /** An army's heading (big) or a row: its title at the left and its pieces. */
  static final class Group {
    final String title; final Color colour; final boolean big; final List<Entry> entries = new ArrayList<>();
    Group(String title, Color colour, boolean big) { this.title = title; this.colour = colour; this.big = big; }
  }
  final List<Group> groups = new ArrayList<>();
  Game game;

  ScenarioPieces() {
    setOpaque(true); setBackground(PAPER); ToolTipManager.sharedInstance().registerComponent(this);
    addMouseMotionListener(new java.awt.event.MouseMotionAdapter() { @Override public void mouseMoved(java.awt.event.MouseEvent ev) { hoverCard(ev); } });
    addMouseListener(new java.awt.event.MouseAdapter() { @Override public void mouseExited(java.awt.event.MouseEvent ev) { hovered = null; ccue.ui.Magnifier.hide(); } });
  }
  Entry hovered;
  Entry entryAt(Point p0) {
    List<Object[]> at = new ArrayList<>(); Graphics2D g = measure(); try { layout(g, logicalW(getWidth()), at); } finally { g.dispose(); }
    Point p = new Point((int) (p0.x / zoom), (int) (p0.y / zoom));
    for (Object[] o : at) if (o[0] instanceof Entry && ((Rectangle) o[1]).contains(p)) return (Entry) o[0];
    return null;
  }
  void hoverCard(java.awt.event.MouseEvent ev) {
    Entry e = entryAt(ev.getPoint());
    if (e == hovered) return;
    hovered = e; ccue.ui.Magnifier.hide();
    if (e == null || e.hex == null || game == null) return;
    JComponent c = e.names != null ? ccue.ui.Magnifier.piece(null, e.pic, "<html>" + e.tip + "</html>") : ScenarioBrowser.hoverCard(game, e.hex, e.card);
    if (c == null) return;
    Point sp = new Point(ev.getPoint()); SwingUtilities.convertPointToScreen(sp, this);
    ccue.ui.Magnifier.show(this, e, c, new Point(sp.x + 18, sp.y + 12));
  }

  /** The pieces of a scenario's opening position. */
  void show(Game g) {
    groups.clear(); game = g;
    if (g != null) build(g);
    revalidate(); repaint();
  }

  static String kindName(Piece p) { return I18n.kind(p.kind); }
  /** The block colour of an army's art ("rom" ...), from the scenario's own colour for the side's own art. */
  static String colourName(Scenario s, Side sd, String prefix) {
    String own = s.art.get(sd), c = own != null && own.equals(prefix) ? s.colour.get(sd) : null;
    if (c == null) return prefix;
    return I18n.text().rawOr("ui.pieces.colour." + c, I18n.cap(c));
  }
  static String prefix(Piece p) { int u = p.art.indexOf('_'); return u > 0 ? p.art.substring(0, u) : p.art; }

  void build(Game g) {
    Scenario s = g.scenario;
    for (Side sd : new Side[] { Side.TOP, Side.BOTTOM }) {
      Color c = BoardCanvas.colour(s.colour.get(sd));
      Map<String, Map<String, List<Piece>>> by = new LinkedHashMap<>();   // block colour (art prefix) -> art -> units
      Map<String, List<Piece>> leaders = new LinkedHashMap<>();
      int units = 0, blocks = 0, nl = 0;
      for (Piece p : g.pieces()) {
        if (p.side != sd || p.gone || p.hex == null || !g.board.onBoard(p.hex)) continue;
        if (p.isLeader()) { nl++; leaders.computeIfAbsent(prefix(p), k -> new ArrayList<>()).add(p); continue; }
        if (p.kind == null) continue;
        units++; blocks += p.blocks;
        by.computeIfAbsent(prefix(p), k -> new LinkedHashMap<>()).computeIfAbsent(p.art + "|" + p.kind, k -> new ArrayList<>()).add(p);
      }
      groups.add(new Group(ScenarioBrowser.army(s, sd).toUpperCase(Locale.ROOT) + " — " + I18n.t("ui.pieces.units", units, blocks) + (nl > 0 ? " · " + I18n.t("ui.pieces.leaders", nl) : ""), c, true));
      List<String> armies = new ArrayList<>(by.keySet());
      for (String a : leaders.keySet()) if (!armies.contains(a)) armies.add(a);
      armies.sort((a, b) -> count(by.get(b)) - count(by.get(a)));
      for (String a : armies) {
        Group gr = new Group(armies.size() > 1 ? colourName(s, sd, a) : I18n.t("ui.pieces.blocks", colourName(s, sd, a)), c, false); groups.add(gr);
        List<Map.Entry<String, List<Piece>>> l = new ArrayList<>(by.getOrDefault(a, Collections.emptyMap()).entrySet());
        l.sort((x, y) -> y.getValue().size() - x.getValue().size());
        for (Map.Entry<String, List<Piece>> t : l) {
          Piece p = t.getValue().get(0); int n = t.getValue().size();
          StringBuilder tip = new StringBuilder("<b>").append(I18n.t("ui.pieces.count", n, kindName(p))).append("</b>");
          Map<Integer, Integer> sizes = new TreeMap<>(Collections.reverseOrder()); for (Piece x : t.getValue()) sizes.merge(x.blocks, 1, Integer::sum);
          for (Map.Entry<Integer, Integer> e : sizes.entrySet()) tip.append("<br>").append(I18n.t("ui.pieces.withBlocks", e.getValue(), e.getKey()));
          Set<String> specials = new TreeSet<>(); for (Piece x : t.getValue()) if (x.special != null && !x.special.isEmpty()) specials.add(x.special);
          if (!specials.isEmpty()) tip.append("<br>").append(String.join(", ", specials));
          gr.entries.add(new Entry(BoardCanvas.art(p), null, n, tip.toString()).asBlock().named(kindName(p) + " (" + p.kind.name() + ")").card(p.hex, "U"));
        }
        List<Piece> ls = leaders.get(a);
        if (ls != null) {
          List<String> names = new ArrayList<>();
          for (Piece x : ls) names.add(I18n.piece(g, x));
          Entry e = new Entry(BoardCanvas.art(ls.get(0)), null, ls.size(), "<b>" + I18n.t("ui.pieces.leadersOf", ScenarioBrowser.army(s, sd), ls.size()) + "</b><br>" + String.join("<br>", names))
              .asBlock().named(I18n.t("ui.pieces.leader")).card(ls.get(0).hex, "L");
          e.names = names; gr.entries.add(e);
        }
      }
    }
    // the terrain: the tiles by kind, the river pieces and other tiles by their art
    Map<String, int[]> tiles = new LinkedHashMap<>(); Map<String, String> files = new HashMap<>(); Map<String, Hex> where = new HashMap<>();
    for (Hex h : g.board.allHexes()) {
      Terrain t = g.board.terrain(h); String f = BoardCanvas.tileFor(t); if (f == null) continue;
      tiles.computeIfAbsent(t.name(), k -> new int[1])[0]++; files.put(t.name(), f); where.putIfAbsent(t.name(), h);
    }
    Map<String, Integer> other = new TreeMap<>();
    for (Map.Entry<Hex, String[]> e : s.riverTiles.entrySet()) { other.merge(e.getValue()[0], 1, Integer::sum); where.putIfAbsent(e.getValue()[0], e.getKey()); }
    for (Map.Entry<Hex, String[]> e : s.tiles.entrySet()) { other.merge(e.getValue()[0], 1, Integer::sum); where.putIfAbsent(e.getValue()[0], e.getKey()); }
    int bridges = 0; for (Hex h : g.board.allHexes()) if (g.board.terrain(h) == Terrain.BRIDGE) bridges++;
    int all = 0; for (int[] n : tiles.values()) all += n[0]; for (int n : other.values()) all += n; all += bridges;
    groups.add(new Group(I18n.t("ui.pieces.terrain", all), INK, true));
    Group tg = new Group("", INK, false); groups.add(tg);
    List<Map.Entry<String, int[]>> tl = new ArrayList<>(tiles.entrySet()); tl.sort((a, b) -> b.getValue()[0] - a.getValue()[0]);
    for (Map.Entry<String, int[]> e : tl) { String n = I18n.text().rawOr("terrain." + e.getKey(), I18n.cap(e.getKey().toLowerCase(Locale.ROOT).replace('_', ' '))); tg.entries.add(new Entry(Art.get(files.get(e.getKey())), null, e.getValue()[0], I18n.t("ui.pieces.count", e.getValue()[0], n)).named(n).asTile().card(where.get(e.getKey()), "T")); }
    for (Map.Entry<String, Integer> e : other.entrySet()) {
      String n = I18n.text().rawOr("ui.pieces.tile." + e.getKey(), I18n.cap(e.getKey().replace('_', ' ')));
      BufferedImage im = Art.get(e.getKey() + ".png"); if (im == null) im = Art.get(e.getKey().replace('_', ' ') + ".png");
      tg.entries.add(new Entry(im, null, e.getValue(), I18n.t("ui.pieces.count", e.getValue(), n)).named(n).asTile().card(where.get(e.getKey()), "T"));
    }
    if (bridges > 0) { String n = I18n.t("ui.pieces.bridge"); tg.entries.add(new Entry(Art.get("bridge01-trasp.png"), null, bridges, I18n.t("ui.pieces.count", bridges, n)).named(n).asTile()); }
  }
  static int count(Map<String, List<Piece>> m) { int n = 0; if (m != null) for (List<Piece> l : m.values()) n += l.size(); return n; }

  /** The list as plain text: the scenario's code and name, then each army's units by type with their counts and blocks,
   *  the Leaders by name, then the terrain. */
  static String text(Game g) {
    ScenarioPieces p = new ScenarioPieces(); p.show(g);
    String nl = System.lineSeparator();
    StringBuilder b = new StringBuilder();
    Scenario sc = g.scenario;
    b.append(I18n.t("ui.pieces.textTitle")).append(nl);
    b.append(sc.code).append("  ").append(sc.name).append(sc.date.isEmpty() ? "" : " (" + sc.date + ")").append(nl);
    if (!sc.collection.isEmpty()) b.append(sc.collection).append(nl);
    for (Group gr : p.groups) {
      if (gr.big) { b.append(nl).append(gr.title).append(nl); continue; }
      if (!gr.title.isEmpty()) b.append("  ").append(gr.title).append(nl);
      String in = gr.title.isEmpty() ? "  " : "    ";
      for (Entry e : gr.entries) {
        if (e.names != null) {
          b.append(in).append(I18n.t("ui.pieces.leaders", e.count)).append(':').append(nl);
          for (String n : e.names) b.append(in).append("  ").append(n).append(nl);
        } else {
          b.append(in).append(String.format("%3d", e.count)).append(" × ").append(e.name != null ? e.name : e.text);
          if (e.block) b.append("  ").append(e.tip.replaceAll("<b>.*?</b>", "").replace("<br>", "; ").replaceFirst("^; ", "").replaceAll("<[^>]+>", ""));
          b.append(nl);
        }
      }
    }
    return b.toString();
  }
  /** Save the scenario's list as a UTF-8 text file the player chooses. */
  static void save(Component parent, Game g) {
    if (g == null) return;
    java.io.File f = ccue.ui.FilePicker.save(parent, I18n.t("ui.pieces.saveTitle"), null, (ScenarioBrowser.shortCode(g.scenario.code) + " " + g.scenario.name).replaceAll("[\\\\/:*?\"<>|]", "").trim() + " - " + I18n.t("ui.pieces.fileName") + ".txt");
    if (f == null) return;
    if (!f.getName().contains(".")) f = new java.io.File(f.getParentFile(), f.getName() + ".txt");
    try { java.nio.file.Files.write(f.toPath(), text(g).getBytes(java.nio.charset.StandardCharsets.UTF_8)); }
    catch (Exception ex) { JOptionPane.showMessageDialog(parent, I18n.t("ui.pieces.saveFailed", ex.getMessage()), I18n.t("ui.pieces.saveTitle"), JOptionPane.WARNING_MESSAGE); }
  }

  // ---------------------------------------------------------------- layout and painting
  static final int PAD = 12, ROW = 46, PIC = 30, HEAD = 28, GAP = 12, TITLE = 110, TILE = 45;
  /** The blocks' one scale: a foot block (90 pixels in the art) 30 high, so mounted (100), elephants and chariots (110)
   *  and Leaders (57) keep their true sizes against it. */
  static final double BLOCK = 30 / 90.0;
  static int picW(Entry e) {
    if (e.pic == null) return 0;
    if (e.block) return (int) Math.round(e.pic.getWidth() * BLOCK);
    int ph = e.tile ? TILE : PIC; double k = ph / (double) e.pic.getHeight();
    return (int) Math.round(Math.min(e.pic.getWidth() * k, ph * 1.6));
  }
  static int picH(Entry e) { return e.pic == null ? 0 : e.block ? (int) Math.round(e.pic.getHeight() * BLOCK) : Math.min(e.tile ? TILE : PIC, (int) Math.round(e.pic.getHeight() * picW(e) / (double) e.pic.getWidth())); }
  static int rowH(Group gr) { int h = ROW; for (Entry e : gr.entries) h = Math.max(h, picH(e) + 10); return h; }
  int layout(Graphics2D g, int w, List<Object[]> out) {
    Font base = font(); FontMetrics fm = g.getFontMetrics(base.deriveFont(Font.BOLD));
    int y = PAD;
    for (Group gr : groups) {   // a title too long for its place wraps and the group grows (core "Wrap, never truncate")
      if (gr.big) {
        FontMetrics bm = g.getFontMetrics(base.deriveFont(Font.BOLD, base.getSize2D() + 3));
        int hh = HEAD + (TextFit.count(bm, gr.title, w - 2 * PAD) - 1) * bm.getHeight();
        if (out != null) out.add(new Object[] { gr, new Rectangle(PAD, y, w - 2 * PAD, hh) }); y += hh + 6; continue;
      }
      int x0 = PAD + (gr.title.isEmpty() ? 0 : TITLE), x = x0, rh = rowH(gr), top = y;
      Object[] title = null;
      if (out != null && !gr.title.isEmpty()) out.add(title = new Object[] { gr, new Rectangle(PAD, y, TITLE - 6, rh) });
      for (Entry e : gr.entries) {
        int ew = (e.pic != null ? picW(e) : fm.stringWidth(e.text) + 6) + 4 + fm.stringWidth("×" + e.count);
        if (x > x0 && x + ew > w - PAD) { x = x0; y += rh; }
        if (out != null) out.add(new Object[] { e, new Rectangle(x, y, ew, rh) });
        x += ew + GAP;
      }
      int th = gr.title.isEmpty() ? 0 : TextFit.count(fm, gr.title, TITLE - 6) * fm.getHeight() + 4;
      y = Math.max(y + rh, top + th);
      if (title != null) ((Rectangle) title[1]).height = y - top;
      y += 2;
    }
    return y + PAD;
  }
  Font font() { return getFont() != null ? getFont() : new Font(Font.SANS_SERIF, Font.PLAIN, 12); }
  Graphics2D measure() { return new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB).createGraphics(); }
  /** The list's zoom, kept for the VASSAL session once set (as CCN UE: "inventory zoom levels should persist once set"). */
  static double zoom = 1;
  static final double MIN = 0.5, MAX = 3;
  Runnable onChange;
  int logicalW(int w) { return (int) Math.max(300, w / zoom); }
  boolean canZoomIn() { return zoom < MAX - 1e-6; }
  boolean canZoomOut() { return zoom > MIN + 1e-6; }
  void zoomBy(double k) { zoom = Math.max(MIN, Math.min(MAX, zoom * k)); changed(); }
  double fitValue() {
    int vw = getParent() instanceof JViewport ? getParent().getWidth() : getWidth(), vh = getParent() instanceof JViewport ? getParent().getHeight() : getHeight();
    if (vw <= 0 || vh <= 0) return zoom;
    Graphics2D g = measure();
    try { double best = MIN; for (double z = MIN; z <= MAX + 0.001; z += 0.05) if (layout(g, (int) Math.max(300, vw / z), null) * z <= vh) best = z; return Math.round(best * 100) / 100.0; } finally { g.dispose(); }
  }
  boolean scrolled() { return getParent() instanceof JViewport && ((JViewport) getParent()).getViewPosition().y > 0; }
  boolean canFit() { return Math.abs(fitValue() - zoom) > 0.005 || scrolled(); }
  void fitZoom() { zoom = fitValue(); if (getParent() instanceof JViewport) ((JViewport) getParent()).setViewPosition(new Point(0, 0)); changed(); }
  void changed() { revalidate(); repaint(); if (onChange != null) SwingUtilities.invokeLater(onChange); }
  @Override public Dimension getPreferredSize() {
    int w = getParent() instanceof JViewport ? getParent().getWidth() : Math.max(getWidth(), 600);
    Graphics2D g = measure(); try { return new Dimension(w, (int) Math.ceil(layout(g, logicalW(w), null) * zoom)); } finally { g.dispose(); }
  }
  @Override public String getToolTipText(java.awt.event.MouseEvent ev) {
    Entry e = entryAt(ev.getPoint());
    if (e == null || e.hex != null && game != null) return null;
    String t = e.tip; return t == null ? null : "<html><body style='width:300px'>" + t + "</body></html>";
  }
  @Override protected void paintComponent(Graphics g0) {
    Graphics2D g = (Graphics2D) g0.create();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    g.setColor(getBackground()); g.fillRect(0, 0, getWidth(), getHeight());
    g.scale(zoom, zoom);
    List<Object[]> at = new ArrayList<>(); layout(g, logicalW(getWidth()), at);
    Font base = font();
    for (Object[] o : at) {
      Rectangle r = (Rectangle) o[1];
      if (o[0] instanceof Group) {
        Group gr = (Group) o[0];
        g.setFont(base.deriveFont(Font.BOLD, gr.big ? base.getSize2D() + 3 : base.getSize2D())); g.setColor(gr.big ? gr.colour : SOFT);
        FontMetrics fm = g.getFontMetrics(); String t = gr.title; int n = TextFit.count(fm, t, r.width);
        TextFit.draw(g, t, r.x, gr.big ? r.y + fm.getAscent() + 4 : n == 1 ? r.y + (Math.min(r.height, rowH(gr)) + fm.getAscent() - fm.getDescent()) / 2 : r.y + fm.getAscent() + 2, r.width, -1);
        if (gr.big) { g.setColor(RULE); g.drawLine(r.x, r.y + r.height, r.x + r.width, r.y + r.height); }
        continue;
      }
      Entry e = (Entry) o[0];
      int px = r.x, pw;
      g.setFont(base.deriveFont(Font.BOLD)); FontMetrics fm = g.getFontMetrics();
      if (e.pic != null) { pw = picW(e); int h = picH(e); g.drawImage(e.pic, px, r.y + (r.height - h) / 2, pw, h, null); }
      else { g.setColor(INK); g.drawString(e.text, px, r.y + (r.height + fm.getAscent() - fm.getDescent()) / 2); pw = fm.stringWidth(e.text) + 6; }
      g.setColor(INK); g.drawString("×" + e.count, px + pw + 4, r.y + (r.height + fm.getAscent() - fm.getDescent()) / 2);
    }
    g.dispose();
  }
  @Override public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
  @Override public int getScrollableUnitIncrement(Rectangle v, int o, int d) { return 20; }
  @Override public int getScrollableBlockIncrement(Rectangle v, int o, int d) { return Math.max(20, v.height - 40); }
  @Override public boolean getScrollableTracksViewportWidth() { return true; }
  @Override public boolean getScrollableTracksViewportHeight() { return false; }
}
