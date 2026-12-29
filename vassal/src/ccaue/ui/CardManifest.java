// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;

import ccue.engine.Side;
import ccaue.engine.Card;
import ccaue.engine.Game;

import java.awt.*;
import java.util.Map;
import javax.swing.*;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;

/**
 * Classic Vassal's Card Manifest (the v4.3 module's "Player aid: card manifest", an Inventory of the Command cards): every
 * card the battle plays with, how many copies, how many are in the discards, in play, in this player's own hand, and how
 * many are still to come (in the deck or a hand this player can't see). It follows the game as it goes. Game-only.
 */
public final class CardManifest {
  private CardManifest() {}
  static JDialog open;

  /** Opens the manifest, or closes it when it is open. */
  public static void toggle(Component near, java.util.function.Supplier<Game> game, java.util.function.Predicate<Side> seen) {
    if (open != null && open.isShowing()) { open.dispose(); open = null; return; }
    Game g = game.get(); if (g == null) return;
    Window w = near == null ? null : SwingUtilities.getWindowAncestor(near);
    JDialog d = new JDialog(w, I18n.t("ui.v4tb.manifestTitle"), Dialog.ModalityType.MODELESS);
    Model m = new Model(game, seen); m.reload();
    JTable t = new JTable(m);
    t.setRowHeight(Math.max(20, t.getFontMetrics(t.getFont()).getHeight() + 4));
    t.setAutoCreateRowSorter(true);
    DefaultTableCellRenderer num = new DefaultTableCellRenderer(); num.setHorizontalAlignment(SwingConstants.CENTER);
    for (int i = 1; i < m.getColumnCount(); i++) { t.getColumnModel().getColumn(i).setCellRenderer(num); t.getColumnModel().getColumn(i).setPreferredWidth(80); }
    t.getColumnModel().getColumn(0).setPreferredWidth(260);
    JLabel foot = new JLabel(); foot.setBorder(BorderFactory.createEmptyBorder(4, 6, 4, 6));
    Runnable upd = () -> { m.reload(); Game h = game.get(); if (h != null) foot.setText(I18n.t("ui.v4tb.manifestFoot", h.deckSize(), h.discardSize())); };
    upd.run();
    javax.swing.Timer tick = new javax.swing.Timer(1000, e -> upd.run()); tick.start();   // follows the game as cards are drawn and played
    d.addWindowListener(new java.awt.event.WindowAdapter() { @Override public void windowClosed(java.awt.event.WindowEvent e) { tick.stop(); if (open == d) open = null; } });
    d.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
    d.add(new JScrollPane(t), BorderLayout.CENTER); d.add(foot, BorderLayout.SOUTH);
    d.setSize(640, Math.min(720, 120 + t.getRowHeight() * m.getRowCount()));
    d.setLocationRelativeTo(near);
    d.setVisible(true);
    open = d;
  }

  static final class Model extends AbstractTableModel {
    final java.util.function.Supplier<Game> game; final java.util.function.Predicate<Side> seen;
    final java.util.List<Card> cards = new java.util.ArrayList<>();
    final java.util.List<int[]> rows = new java.util.ArrayList<>();
    Model(java.util.function.Supplier<Game> game, java.util.function.Predicate<Side> seen) { this.game = game; this.seen = seen; }
    void reload() {
      Game g = game.get(); if (g == null) return;
      java.util.List<Card> cs = new java.util.ArrayList<>(); java.util.List<int[]> rs = new java.util.ArrayList<>();
      for (Map.Entry<Card, Integer> e : g.makeup().entrySet()) {
        Card c = e.getKey(); int copies = e.getValue();
        int disc = 0; for (Card x : g.discardPile()) if (x == c) disc++;
        int play = g.played() == c ? 1 : 0;
        int mine = 0; for (Side s : Side.values()) if (seen.test(s)) for (Card x : g.hand(s)) if (x == c) mine++;
        if (play == 1) for (Side s : Side.values()) if (seen.test(s) && g.hand(s).contains(c)) { play = 0; break; }   // still shown in the hand it came from
        cs.add(c); rs.add(new int[] { copies, disc, play, mine, Math.max(0, copies - disc - play - mine) });
      }
      cards.clear(); cards.addAll(cs); rows.clear(); rows.addAll(rs);
      fireTableDataChanged();
    }
    @Override public int getRowCount() { return cards.size(); }
    @Override public int getColumnCount() { return 6; }
    @Override public String getColumnName(int c) {
      return I18n.t(new String[] { "ui.v4tb.colCard", "ui.v4tb.colCopies", "ui.v4tb.colDiscards", "ui.v4tb.colInPlay", "ui.v4tb.colYours", "ui.v4tb.colToCome" }[c]);
    }
    @Override public Class<?> getColumnClass(int c) { return c == 0 ? String.class : Integer.class; }
    @Override public Object getValueAt(int r, int c) { return c == 0 ? I18n.card(cards.get(r)) : (Object) rows.get(r)[c - 1]; }
  }
}
