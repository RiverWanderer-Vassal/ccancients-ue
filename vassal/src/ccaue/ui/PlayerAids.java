// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;

import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import javax.swing.*;

/**
 * The player aids: this battle's notes, the CCA reference sheets, the Terrain Chart and the expansions' reference
 * cards (the GMT sheets of the v4 module). One window, a tab per sheet, fit-to-width with zoom.
 */
public final class PlayerAids {
  private PlayerAids() {}
  private static JFrame frame;

  static void add(JTabbedPane t, String title, Component c) { if (c != null) t.addTab(title, c); }
  /** One printed sheet, whole, in core's player aid viewer (core v0.156.0, standard "Player aids are whole sheets"). */
  static Component page(String img) {
    Dimension d = Art.size(img); if (d == null) return null;
    return new ccue.ui.AidViewer(d, () -> Art.fresh(img), (k, a) -> I18n.t(k, a));
  }
  /** Several printed pages as sub-tabs (those present). */
  /** Pages with their own tab names (null when none of the images is in the module). */
  static Component named(String[] imgs, String[] names) {
    JTabbedPane p = new JTabbedPane(JTabbedPane.BOTTOM); int n = 0; Component only = null;
    for (int i = 0; i < imgs.length; i++) { Component c = page(imgs[i]); if (c != null) { p.addTab(names[i], c); only = c; n++; } }
    return n == 0 ? null : n == 1 ? only : p;
  }
  /** A GMT sheet with the module's note above it (the sheet itself is left as printed). */
  static Component noted(Component c, String note) {
    if (c == null) return null;
    JPanel p = new JPanel(new BorderLayout());
    JLabel l = new JLabel("<html><div style='padding:4px 6px'>" + note + "</div></html>");
    l.setOpaque(true); l.setBackground(new Color(0xfff4d6));
    p.add(l, BorderLayout.NORTH); p.add(c, BorderLayout.CENTER);
    return p;
  }
  static Component pages(String... imgs) {
    JTabbedPane p = new JTabbedPane(); Component only = null; int n = 0;
    for (int i = 0; i < imgs.length; i++) { Component c = page(imgs[i]); if (c != null) { p.addTab(I18n.t("ui.aids.page", i + 1), c); only = c; n++; } }
    return n == 0 ? null : n == 1 ? only : p;
  }

  /** The sharp scan when the module has it, else the v4 module's 800-pixel sheet. */
  static String sharp(String scan, String v4) { return Art.size(scan) != null ? scan : v4; }

  static final String[] QRS = { "aid_qrs_1.jpg", "aid_qrs_2.jpg", "aid_qrs_3.jpg", "aid_qrs_4.jpg", "aid_qrs_5.jpg", "aid_qrs_6.jpg", "aid_qrs_7.jpg", "aid_qrs_8.jpg", "aid_qrs_9.jpg" };
  static String[] qrsNames() {
    String[] k = { "car", "rom", "grk", "eas", "bar", "romLate", "imp", "terrain1", "terrain2" }; String[] n = new String[k.length];
    for (int i = 0; i < k.length; i++) n[i] = I18n.t("ui.aids.qrs." + k[i]);
    return n;
  }

  /** The game whose Battle Notes head the aids (set by the host). */
  public static java.util.function.Supplier<ccaue.engine.Game> game = () -> null;
  private static Object shownFor;
  /** The page last shown (its tab's title), opened first next time. */
  private static String lastTab;
  /** Opens the player aids on the game's figures (Classic Vassal's Lost Blocks button). */
  public static void showStats(Component near) { lastTab = I18n.t("ui.aids.tabStats"); show(near); }
  /** F1: the aids, or closed again when they are open and in front. */
  public static void toggle(Component near) {
    if (frame != null && frame.isDisplayable() && frame.isVisible() && frame.isActive()) { frame.setVisible(false); return; }
    show(near);
  }
  /** Esc in the game: the aids closed when they are open (in front or not), else opened (Mark, 22 Nov 2026). */
  public static void escape(Component near) {
    if (frame != null && frame.isDisplayable() && frame.isVisible()) { frame.setVisible(false); return; }
    show(near);
  }
  public static void show(Component near) {
    ccue.ui.Coach.signal("aids.open");   // the module tutorial
    ccaue.engine.Game cur = game.get(); Object key = cur == null ? "" : cur.scenario;
    if (frame != null && frame.isDisplayable() && shownFor == key) { frame.setState(java.awt.Frame.NORMAL); frame.setVisible(true); frame.toFront(); return; }   // already open: bring it forward
    shownFor = key;
    if (frame != null) frame.dispose();
    frame = new JFrame(I18n.t("ui.aids.title"));
    JTabbedPane tabs = new JTabbedPane(JTabbedPane.TOP, JTabbedPane.SCROLL_TAB_LAYOUT);
    if (cur != null) { JScrollPane sp = new JScrollPane(BattleNotes.pane(cur.scenario, cur)); sp.getVerticalScrollBar().setUnitIncrement(20); tabs.addTab(I18n.t("ui.panel.battleNotes"), sp); }
    if (cur != null) tabs.addTab(I18n.t("ui.aids.tabStats"), new GameStats(game));   // the game's figures, live (Mark, 22 Nov 2026; CCN UE's page)
    add(tabs, I18n.t("ui.aids.units"), named(new String[] { "CCA Foot.png", "CCA Mounted.png" }, new String[] { I18n.t("ui.aids.foot"), I18n.t("ui.aids.mounted") }));   // every unit type, foot and mounted (the v4 module's sheets; Mark, 16 Nov 2026)
    // GMT's 2018 sheets at 300 dpi where the module has them (tools/make_ref_aids.py; Mark, 29 Dec 2026: "tip-top
    // resolution"), else the v4 module's 800-pixel scans
    Component ref = Art.get("aid_ref_1.jpg") != null ? pages("aid_ref_1.jpg", "aid_ref_2.jpg", "aid_ref_3.jpg", "aid_ref_4.jpg") : pages("cca_refsheet1.jpg", "cca_refsheet2.jpg");
    add(tabs, I18n.t("ui.aids.reference"), ref);
    add(tabs, I18n.t("ui.aids.terrain"), noted(Art.get("aid_terrain.jpg") != null ? page("aid_terrain.jpg") : page("Terrain Chart.jpg"), I18n.t("ui.aids.terrainNote")));   // the module's ford ruling (Mark, 18 Nov 2026)
    // Tony Langston's army quick reference sheets (Community, 2019; tools/make_ref_aids.py): one per army, and his
    // terrain charts (coordinator, 29 Dec 2026: Mark asked for more aids if useful)
    add(tabs, I18n.t("ui.aids.qrs"), noted(named(QRS, qrsNames()), I18n.t("ui.aids.qrsNote", "Tony Langston")));
    add(tabs, I18n.t("ui.aids.exp1"), pages("exp1ref1.jpg", "exp1ref2.jpg", "exp1ref3.jpg"));
    add(tabs, I18n.t("ui.aids.exp2"), pages("CCA Exp2 ref1.jpg", "CCA Exp2 ref2.jpg"));
    // GMT's expansion cards: the 2548-pixel scans where Mark has them (iCloud CCUE/CCA/src/exp-ref-cards, art-gmt
    // cc-ancients/sources/aids; 29 Dec 2026), else the v4 module's 800-pixel sheets
    add(tabs, I18n.t("ui.aids.exp3"), pages("exp3ref1.jpg", sharp("aid_exp3_mounted.jpg", "exp3ref2.jpg"), sharp("aid_exp3_cc.jpg", "exp3ref3.jpg")));   // the Light Chariot's range reads 3, GMT's misprint corrected on the sheet (Mark, 29 Dec 2026)
    add(tabs, I18n.t("ui.aids.exp4"), pages("CCA Exp4 ref1.jpg", sharp("aid_exp4_mounted.jpg", "CCA Exp4 ref2.jpg")));
    add(tabs, I18n.t("ui.aids.exp6"), pages(sharp("aid_exp6_foot.jpg", "CCA_exp6_ref01.jpg"), "CCA_exp6_ref02.jpg"));   // Heavy Chariot "1 Sword Hit" written on the Exp 4 and 6 sheets (rule book p.10; Mark, 29 Dec 2026)
    add(tabs, I18n.t("ui.aids.epicCards"), page("epic_cards.jpg"));   // GMT's sheet leaves out the Heavy Chariot's sword (Mark, 18 Nov 2026)
    if (tabs.getTabCount() == 0) tabs.addTab(I18n.t("ui.aids.tab"), new JLabel(I18n.t("ui.aids.missing"), SwingConstants.CENTER));
    int at = lastTab == null ? -1 : tabs.indexOfTab(lastTab);   // opens on the last page used (keyboard standard)
    if (at >= 0) tabs.setSelectedIndex(at);
    tabs.addChangeListener(e -> { int i = tabs.getSelectedIndex(); if (i >= 0) lastTab = tabs.getTitleAt(i); });
    frame.getRootPane().registerKeyboardAction(e -> frame.setVisible(false), KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), JComponent.WHEN_IN_FOCUSED_WINDOW);   // Esc closes it again
    frame.add(tabs);
    Dimension sc = Toolkit.getDefaultToolkit().getScreenSize();
    frame.setSize(Math.min(1000, sc.width - 80), Math.min(1000, sc.height - 80));
    frame.setLocationRelativeTo(near);
    frame.setDefaultCloseOperation(WindowConstants.HIDE_ON_CLOSE);
    frame.setVisible(true);
  }
}
