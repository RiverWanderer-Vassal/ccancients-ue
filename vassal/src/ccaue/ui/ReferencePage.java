// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;

import ccaue.engine.*;
import ccaue.engine.Board.Terrain;
import ccaue.engine.Types.Kind;
import java.awt.*;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.util.*;
import java.util.List;
import javax.swing.*;
import javax.swing.border.*;

/**
 * The tutorial's Units, Terrain and Leaders reference as one scrolling page each, with no battlefield, grouped by the
 * box each first came in (Mark, 22 Nov 2026: "the overall units page (same for terrain) should be organised by
 * expansion ... not sure that it helps to display them on a map window"; "Leaders should include the special, Caesar &amp;
 * Alexander by expansion"). Each unit has its hover card (MiniAid, in the chart layout) with its rules; each terrain its
 * tile and effects; each Leader his rules.
 */
public final class ReferencePage {
  private ReferencePage() {}

  /** The boxes, in order; the first scenario of each that brings a thing in decides where it is listed. */
  static final String[] GROUPS = { "base", "exp1", "exp23", "exp4", "exp6", "community" };

  // ---------------------------------------------------------------- what each box brought in

  /** Unit types by the box they first appear in (the GMT scenarios; the community scenarios for the rest). */
  static final Kind[][] KINDS = {
    { Kind.LI, Kind.LB, Kind.LS, Kind.AX, Kind.WR, Kind.MI, Kind.HI, Kind.LC, Kind.MC, Kind.HC, Kind.HCH, Kind.EL },
    { Kind.WM, Kind.LBC, Kind.CM },
    { Kind.LCH },
    { Kind.HCC, Kind.CCM },
    { },
    { Kind.LTC, Kind.LWM },
  };
  /** Special units by box: ReferenceLessons.SPECIALS rule keys (Sacred Band 002; Companions 107, Immortals 108, Silver
   *  Shields 113, bow auxilia 123; Marian legions 206, Legio X 215; Praetorian Guard 409; hoplites 601, Skiritae 613,
   *  veterans 620; bow camels MMcG01). */
  static final String[][] SPECIALS = {
    { "Sacred_Band" },
    { "Companions", "Immortals", "Silver_Shields", "Bow_auxilia" },
    { "Legion", "Legio_X" },
    { "Praetorian_Guard" },
    { "Hoplite", "Skiritae", "Veterans" },
    { "Bow_Camels" },
  };
  /** Terrain by box (first GMT scenario: hill, ford, river 002; seacoast 006; forest 010; camp 011; broken 012; ramparts
   *  102; marsh 220; water 202; bridge 407; laager 408; city walls 601, gate and buildings 612; baggage and palms in
   *  community scenarios). */
  static final String[][] TERRAIN = {
    { "HILL", "FOREST", "BROKEN", "CAMP", "FORDABLE_RIVER", "RIVER", "SEACOAST" },
    { "RAMPART" },
    { "MARSH", "WATER" },
    { "BRIDGE", "LAAGER" },
    { "CITY_WALL", "CITY_GATE", "BUILDINGS" },
    { "BAGGAGE", "PALM" },
  };
  /** Leaders by box: the Leader rules of the base game; Alexander (107, Granicus) and the poor Persian satraps there;
   *  Caesar (215 Sabis, the Julius Caesar Rule). */
  static final String[][] LEADERS = { { "leader" }, { "alexander", "poor" }, { "caesar" }, { }, { }, { } };

  // ---------------------------------------------------------------- the window

  /** "ref-units", "ref-terrain" or "ref-leaders": the lesson ids these pages stand in for in the course list. */
  public static boolean handles(String lessonId) { return lessonId.equals("ref-units") || lessonId.equals("ref-terrain") || lessonId.equals("ref-leaders"); }

  public static void show(Window owner, String lessonId) {
    String key = "cca.refpage." + lessonId;
    if (ccue.ui.OneWindow.front(key)) return;
    String what = lessonId.substring(4);
    JDialog d = new JDialog(owner, I18n.t("lesson.ref." + what), Dialog.ModalityType.MODELESS);
    JComponent body = page(what);
    JScrollPane sp = new JScrollPane(body, ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED, ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
    sp.getVerticalScrollBar().setUnitIncrement(24); sp.setBorder(null);
    JButton close = new ccue.ui.ReadableButton(I18n.t("ui.lessons.close")); close.addActionListener(e -> d.dispose());
    JPanel bs = new JPanel(new FlowLayout(FlowLayout.RIGHT)); bs.add(close);
    JPanel p = new JPanel(new BorderLayout()); p.add(sp, BorderLayout.CENTER); p.add(bs, BorderLayout.SOUTH);
    d.setContentPane(p);
    d.getRootPane().registerKeyboardAction(e -> d.dispose(), KeyStroke.getKeyStroke("ESCAPE"), JComponent.WHEN_IN_FOCUSED_WINDOW);
    int h = 800; try { h = Math.min(h, Toolkit.getDefaultToolkit().getScreenSize().height - 80); } catch (HeadlessException e) { }
    d.setSize(body.getPreferredSize().width + 40, h);
    d.setLocationRelativeTo(owner); ccue.ui.OneWindow.track(key, d); d.setVisible(true);
    SwingUtilities.invokeLater(() -> sp.getVerticalScrollBar().setValue(0));
  }

  /** The page's content ("units", "terrain" or "leaders"), for the window and for the checks. */
  static JComponent page(String what) {
    JPanel col = new ScrollPanel(); col.setLayout(new BoxLayout(col, BoxLayout.Y_AXIS));
    col.setBackground(new Color(0xebe3cb)); col.setBorder(new EmptyBorder(10, 12, 12, 12));
    col.add(left(text("<b style='font-size:15pt'>" + I18n.t("lesson.ref." + what) + "</b><br>" + I18n.t("ui.refpage.intro." + what), MiniAid.WIDTH + 140)));
    Game g = what.equals("terrain") ? null : game(what);
    for (int i = 0; i < GROUPS.length; i++) {
      List<JComponent> cards = new ArrayList<>();
      if (what.equals("units")) {
        for (Kind k : KINDS[i]) cards.add(unitCard(g, piece(g, "K:" + k.name())));
        for (String s : SPECIALS[i]) cards.add(specialCard(g, s));
      } else if (what.equals("terrain")) {
        for (String t : TERRAIN[i]) cards.add(terrainCard(t));
      } else {
        for (String l : LEADERS[i]) cards.add(leaderCard(g, l));
      }
      if (cards.isEmpty()) continue;
      col.add(Box.createVerticalStrut(10));
      col.add(left(header(I18n.t("ui.refpage.group." + GROUPS[i]))));
      for (JComponent c : cards) { col.add(Box.createVerticalStrut(6)); col.add(left(c)); }
    }
    return col;
  }
  /** Tracks the viewport's width, so the page scrolls only up and down. */
  static final class ScrollPanel extends JPanel implements Scrollable {
    @Override public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
    @Override public int getScrollableUnitIncrement(Rectangle r, int o, int dir) { return 24; }
    @Override public int getScrollableBlockIncrement(Rectangle r, int o, int dir) { return r.height - 40; }
    @Override public boolean getScrollableTracksViewportWidth() { return true; }
    @Override public boolean getScrollableTracksViewportHeight() { return false; }
  }
  static JComponent left(JComponent c) { c.setAlignmentX(Component.LEFT_ALIGNMENT); c.setMaximumSize(c.getPreferredSize()); return c; }
  static JComponent header(String s) {
    JLabel l = new JLabel(s); l.setFont(new Font("SansSerif", Font.BOLD, 15)); l.setForeground(Color.WHITE);
    l.setOpaque(true); l.setBackground(new Color(0x6b5a3a)); l.setBorder(new EmptyBorder(4, 10, 4, 10));
    return l;
  }
  /** HTML wrapped at {@code w}, as tall as that makes it. */
  static JLabel text(String html, int w) {
    JLabel t = new JLabel("<html>" + html + "</html>"); t.setFont(new Font("SansSerif", Font.PLAIN, 13)); t.setVerticalAlignment(SwingConstants.TOP);
    Object view = t.getClientProperty(javax.swing.plaf.basic.BasicHTML.propertyKey);
    if (view instanceof javax.swing.text.View) {
      javax.swing.text.View v = (javax.swing.text.View) view; v.setSize(w, 0);
      t.setPreferredSize(new Dimension(w, (int) Math.ceil(v.getPreferredSpan(javax.swing.text.View.Y_AXIS)) + 2));
    }
    return t;
  }
  static JComponent frame(JComponent art, JComponent text) {
    JPanel p = new JPanel(new BorderLayout(10, 0)); p.setOpaque(false);
    if (art != null) { art.setAlignmentY(0); JPanel a = new JPanel(new BorderLayout()); a.setOpaque(false); a.add(art, BorderLayout.NORTH); p.add(a, BorderLayout.WEST); }
    p.add(text, BorderLayout.CENTER);
    JPanel f = new JPanel(new BorderLayout()); f.setBackground(new Color(0xf6f0dc));
    f.setBorder(new CompoundBorder(new LineBorder(new Color(0x8c7a52), 3), new EmptyBorder(6, 6, 6, 6)));
    f.add(p); return f;
  }

  // ---------------------------------------------------------------- units and Leaders: a game holding one of each

  /** A small battle holding one unit of each type, each special unit, and the Leaders, so the cards read real pieces. */
  static Game game(String what) {
    StringBuilder b = new StringBuilder("code: REF\ncollection: Reference\nname: Reference\nboard: 13 9\nside: TOP Enemy cards=4\nside: BOTTOM Army cards=4 first\nbanners: 9\n");
    int[] n = { 0 };
    java.util.function.Supplier<String> hex = () -> { int i = n[0]++; return (1 + i % 12) + "," + (1 + i / 12); };
    for (Kind k : Kind.values()) b.append("unit: BOTTOM ").append(k.name()).append(' ').append(hex.get()).append(" art=").append(ReferenceLessons.art(k)).append('\n');
    for (String[] sp : ReferenceLessons.SPECIALS) b.append("unit: ").append(sp[0]).append(' ').append(sp[1]).append(' ').append(hex.get()).append(" art=").append(sp[3]).append(sp[4].isEmpty() ? "" : " " + sp[4]).append('\n');
    b.append("unit: BOTTOM MI 2,9 art=rom_inf_md\nleader: BOTTOM Leader 2,9 art=rom_leader_grey\n");
    b.append("unit: TOP HC 5,9 art=grk_cav_hvy\nleader: TOP Alexander 5,9 art=alex\n");
    b.append("unit: BOTTOM MC 7,9 art=est_cav_med\nleader: BOTTOM Mithridates 7,9 art=est_leader\n");
    b.append("unit: BOTTOM HI 9,9 art=rom2_inf_hvy\nleader: BOTTOM Caesar 9,9 art=caesar\n");
    b.append("option: HOPLITE MARIUS:TOP LEADER_DIE:Alexander LEADER_DIE:Caesar LEADER_MOVE2:Caesar POOR_LEADERS:Mithridates\n");
    Game g = new Game(Scenario.parse(b.toString()), new Random(1));
    g.start(Collections.<String>emptySet());
    return g;
  }
  /** "K:LI" the first plain unit of that type; "S:Sacred_Band" that special unit; "L:Caesar" that Leader. */
  static Piece piece(Game g, String key) {
    String v = key.substring(2);
    for (Piece p : g.pieces()) {
      if (key.startsWith("L:")) { if (p.isLeader() && v.equals(p.name)) return p; continue; }
      if (p.isLeader() || p.side != ccue.engine.Side.BOTTOM) continue;
      if (key.startsWith("K:") && p.kind.name().equals(v) && p.special == null && !p.bow && !p.hoplite) return p;
    }
    return null;
  }
  static JComponent specialCard(Game g, String rule) {
    int i = 0; for (String[] sp : ReferenceLessons.SPECIALS) { if (sp[5].equals(rule)) break; i++; }
    int at = Kind.values().length + i;   // as game() placed it: the unit types, then the special units
    Piece u = g.unitAt(Board.parse((1 + at % 12) + "," + (1 + at / 12)));
    return unitCard(g, u);
  }
  /** A unit's chart card as the mock-up showed it (its label beside its chart), its special rule, and the same unit in
   *  the other armies' colours along the foot. */
  static JComponent unitCard(Game g, Piece u) {
    StringBuilder h = new StringBuilder(MiniAid.unit(g, u, UnitStudy.name(u)));
    String sp = UnitStudy.specialRule(u);
    if (sp != null) h.append("<p style='margin-top:4px'><font size=2>").append(sp).append("</font></p>");
    BufferedImage art = BoardCanvas.markedArt(u);
    JLabel il = art == null ? null : new JLabel(new ImageIcon(art.getScaledInstance(art.getWidth() * 3 / 2, art.getHeight() * 3 / 2, Image.SCALE_SMOOTH)));
    JComponent f = frame(il, text(h.toString(), MiniAid.WIDTH + 4));
    List<String[]> vs = UnitStudy.versions(u);
    if (!vs.isEmpty()) {
      JPanel row = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2)); row.setOpaque(false);
      JLabel head = new JLabel(I18n.t("lesson.ref.versions") + ":"); head.setFont(new Font("SansSerif", Font.BOLD, 11)); row.add(head);
      for (String[] v : vs) {
        BufferedImage im = Art.get(v[0] + ".png"); int ih = 34, iw = Math.max(1, im.getWidth() * ih / Math.max(1, im.getHeight()));
        JLabel c = new JLabel(new ImageIcon(im.getScaledInstance(iw, ih, Image.SCALE_SMOOTH))); c.setToolTipText(v[1]); row.add(c);
      }
      ((JPanel) f.getComponent(0)).add(row, BorderLayout.SOUTH);
    }
    return f;
  }
  static JComponent leaderCard(Game g, String which) {
    String name = which.equals("alexander") ? "Alexander" : which.equals("caesar") ? "Caesar" : which.equals("poor") ? "Mithridates" : "Leader";
    Piece l = piece(g, "L:" + name);
    StringBuilder h = new StringBuilder();
    h.append("<table cellspacing=0 cellpadding=2 border=0><tr><td bgcolor='#6b5a3a' nowrap><b><font color='white'>&nbsp;")
      .append(I18n.t("ui.refpage.leader." + which)).append("&nbsp;</font></b></td></tr></table>");
    String[] lines = I18n.t("ui.refpage.leaderRules." + which).split("\\s*\\|\\s*");
    h.append("<font size=2>");
    for (String r : lines) h.append("• ").append(r).append("<br>");
    h.append("</font>");
    if (I18n.has("ui.refpage.leaderFrom." + which)) h.append("<font size=2><i>").append(I18n.t("ui.refpage.leaderFrom." + which)).append("</i></font>");
    BufferedImage art = l == null ? null : BoardCanvas.art(l);
    JLabel il = art == null ? null : new JLabel(new ImageIcon(art.getScaledInstance(art.getWidth() * 3 / 2, art.getHeight() * 3 / 2, Image.SCALE_SMOOTH)));
    return frame(il, text(h.toString(), MiniAid.WIDTH));
  }

  // ---------------------------------------------------------------- terrain

  static JComponent terrainCard(String t) {
    StringBuilder h = new StringBuilder("<b>").append(I18n.t(t.equals("RAMPART") ? "ui.refpage.rampart" : "terrain." + t)).append("</b>");
    String eff = t.equals("RAMPART") ? I18n.t("ui.aid.ramparts") : I18n.has("ui.aid.terrain." + t) ? I18n.t("ui.aid.terrain." + t) : null;
    if (eff != null) h.append("<br><font size=2>").append(MiniAid.lines(eff)).append("</font>");
    if (I18n.has("lesson.ref.terrain." + t)) h.append("<br><font size=2><i>").append(I18n.t("lesson.ref.terrain." + t)).append("</i></font>");
    return frame(new JLabel(new ImageIcon(tile(t))), text(h.toString(), MiniAid.WIDTH));
  }
  /** The terrain as a hex of the battlefield: its tile on open ground (rivers, coasts and walls as their tiles draw them). */
  static BufferedImage tile(String t) {
    int w = 78, h = 90;
    BufferedImage im = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
    Graphics2D g = im.createGraphics();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
    Path2D hex = new Path2D.Double();
    for (int i = 0; i < 6; i++) { double a = Math.toRadians(60 * i - 90); double x = w / 2.0 + (w / 2.0 - 1) * Math.cos(a) / Math.cos(Math.toRadians(30)) * 0.98, y = h / 2.0 + (h / 2.0 - 1) * Math.sin(a); if (i == 0) hex.moveTo(x, y); else hex.lineTo(x, y); }
    hex.closePath();
    g.setColor(new Color(0xc9c27a)); g.fill(hex);   // open ground, the colour of the battlefield
    g.setClip(hex);
    for (String f : files(t)) {
      BufferedImage a = Art.get(f); if (a == null) continue;
      if (a.getWidth() == 130) g.drawImage(a, 0, 0, w, h, null);   // a hex tile
      else { int bw = w * 2 / 3, bh = bw * a.getHeight() / a.getWidth(); g.drawImage(a, (w - bw) / 2, (h - bh) / 2, bw, bh, null); }   // laager, baggage: a block on the hex
    }
    g.setClip(null);
    g.setColor(new Color(0x6b5a3a)); g.setStroke(new BasicStroke(1.5f)); g.draw(hex);
    g.dispose();
    return im;
  }
  static String[] files(String t) {
    switch (t) {
      case "RIVER": return new String[] { "river.png" };
      case "FORDABLE_RIVER": return new String[] { "ford01.png" };
      case "BRIDGE": return new String[] { "river.png", "bridge01-trasp.png" };
      case "SEACOAST": return new String[] { "seacoast1.png" };
      case "WATER": return new String[] { "water.png" };
      case "CITY_WALL": return new String[] { "wall_straight.png" };
      case "CITY_GATE": return new String[] { "wall_gate1.png" };
      case "RAMPART": return new String[] { "rampart.png" };
      default: { String f = BoardCanvas.tileFor(Terrain.valueOf(t)); return f == null ? new String[0] : new String[] { f }; }
    }
  }
}
