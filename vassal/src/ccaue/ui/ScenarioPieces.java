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
final class ScenarioPieces extends ccue.ui.PiecesList {
  static { BLOCK = 30 / 90.0; }   // CCA's blocks: a foot block (90 pixels in the art) 30 high, so mounted (100), elephants and chariots (110) and Leaders (57) keep their true sizes against it
  Game game;

  // the hover card of a piece, as on the battlefield (core PiecesList, v0.157.0, from CCN UE)
  @Override protected boolean hasCards() { return game != null; }
  @Override protected JComponent cardFor(Entry e) {
    return e.names != null ? ccue.ui.Magnifier.piece(null, e.pic, "<html>" + e.tip + "</html>") : ScenarioBrowser.hoverCard(game, (Hex) e.at, e.card);
  }
  @Override protected void showCard(Entry e, JComponent card, Point screen) { ccue.ui.Magnifier.show(this, e, card, screen); }
  @Override protected void hideCard() { ccue.ui.Magnifier.hide(); }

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
}
