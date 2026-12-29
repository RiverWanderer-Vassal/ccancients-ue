// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.vassal;

import ccue.engine.Side;
import ccaue.ui.Art;
import ccaue.ui.GamePanel;
import ccaue.ui.I18n;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import javax.swing.*;

/**
 * The Classic Vassal toolbar (as Napoleonics' v4 style; Mark, 28 Nov 2026: v4 players "must be presented with this toolbar,
 * with the same underlying features. access to new features will be via a master option"): for a player who came from the
 * v4.3 module, the toolbar is laid out as v4.3's, with its icons (tools/v43_toolbar_art.py), unless the setting
 * "Ultimate Edition features" is on. Every button works through this module's own actions:
 * <ul>
 * <li>P1 and P2: show that side's hand (v4.3's hand buttons);</li>
 * <li>Draw 1 &amp; end turn (F12): the phase's finish button;</li>
 * <li>x1 to x6 and x7+: dice rolled by hand in Manual (under the rules the module rolls each attack's dice);</li>
 * <li>Combat: the Manual menu (hits, banners, combat by hand);</li>
 * <li>Notes, Charts and Card Manifest: the battle's notes, the player aids and the Command cards' manifest;</li>
 * <li>Terrain &amp; Markers: the pieces off the battlefield, as a palette, in Manual;</li>
 * <li>Lost Blocks: the game's figures (blocks, units and Leaders lost); the clocks: hold or start both clocks;</li>
 * <li>Game Options: the More… menu (Display, Manual, video, the dice record).</li>
 * </ul>
 * The buttons show only while a game is on the battlefield. Game-only.
 */
final class ClassicToolbar {
  private ClassicToolbar() {}
  static final List<JComponent> made = new ArrayList<>();

  static void install(CCAUEModule m, JToolBar tb) {
    made.clear();
    add(tb, button("v43tb_hand_top.png", null, I18n.t("ui.v4tb.handTop")), p -> p.classicHand(Side.TOP));
    add(tb, button("v43tb_hand_bottom.png", null, I18n.t("ui.v4tb.handBottom")), p -> p.classicHand(Side.BOTTOM));
    sep(tb);
    add(tb, button("v43tb_draw1.png", null, I18n.t("ui.v4tb.drawEnd")), GamePanel::classicFinish);
    sep(tb);
    for (int n = 1; n <= 6; n++) { final int k = n; JButton d = button("v43tb_dice" + n + ".png", null, I18n.t("ui.v4tb.dice", n)); add(tb, d, p -> p.classicRoll(k)); }
    JButton more = button("v43tb_dice7.png", null, I18n.t("ui.v4tb.diceMore"));
    more.addActionListener(e -> {
      JPopupMenu pm = new JPopupMenu();   // as v4.3's 7 to 10 dice menu, on to 16 for Epic
      for (int n = 7; n <= 16; n++) { final int k = n; JMenuItem it = new JMenuItem("x" + n, icon("v43tb_dice" + Math.min(n, 7) + ".png", 20));
        it.addActionListener(ev -> { if (m.panel != null) m.panel.classicRoll(k); }); pm.add(it); }
      pm.show(more, 0, more.getHeight());
    });
    tb.add(more); made.add(more);
    JButton combat = button("v43tb_combat.png", null, I18n.t("ui.v4tb.combat"));
    combat.addActionListener(e -> { if (m.panel != null) m.panel.classicCombat(combat); });
    tb.add(combat); made.add(combat);
    sep(tb);
    add(tb, button("v43tb_notes.png", null, I18n.t("ui.v4tb.notes")), GamePanel::classicNotes);
    add(tb, button("v43tb_charts.png", null, I18n.t("ui.v4tb.charts")), GamePanel::classicCharts);
    add(tb, button("v43tb_manifest.png", null, I18n.t("ui.v4tb.manifest")), GamePanel::classicManifest);
    sep(tb);
    add(tb, button("v43tb_palette.png", null, I18n.t("ui.v4tb.palette")), GamePanel::classicPalette);
    add(tb, button("v43tb_lost.png", null, I18n.t("ui.v4tb.lost")), GamePanel::classicLost);
    add(tb, button("v43tb_clocks.png", null, I18n.t("ui.v4tb.clocks")), GamePanel::classicClocks);
    JButton opts = button("v43tb_options.png", I18n.t("ui.v4tb.options"), I18n.t("ui.v4tb.optionsTip"));
    opts.setHorizontalTextPosition(SwingConstants.RIGHT);
    opts.addActionListener(e -> { if (m.panel != null) m.panel.openMoreMenu(opts); });
    tb.add(opts); made.add(opts);
    shown(false);
  }

  /** The buttons are there only while a game is on the battlefield (core standards: no toolbar before the game). */
  static void shown(boolean on) {
    for (JComponent c : made) c.setVisible(on);
    if (!made.isEmpty() && made.get(0).getParent() != null) { made.get(0).getParent().revalidate(); made.get(0).getParent().repaint(); }
  }

  static void add(JToolBar tb, JButton b, java.util.function.Consumer<GamePanel> act) {
    b.addActionListener(e -> { CCAUEModule m = CCAUEModule.getInstance(); if (m != null && m.panel != null) act.accept(m.panel); });
    tb.add(b); made.add(b);
  }
  static void sep(JToolBar tb) { JToolBar.Separator s = new JToolBar.Separator(); tb.add(s); made.add(s); }

  static JButton button(String art, String text, String tip) {
    JButton b = new ccue.ui.ReadableButton();
    if (text != null) b.setText(text);
    Icon ic = icon(art, 24);
    if (ic != null) b.setIcon(ic); else if (text == null) b.setText(tip);   // (no icon in this build: its name)
    b.setToolTipText(tip); b.setFocusable(false); b.setMargin(new Insets(1, 3, 1, 3));
    return b;
  }
  static Icon icon(String art, int h) {
    BufferedImage im = Art.get(art);
    if (im == null) return null;
    int w = Math.max(1, im.getWidth() * h / im.getHeight());
    return new ImageIcon(im.getScaledInstance(w, h, Image.SCALE_SMOOTH));
  }
}
