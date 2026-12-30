// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;

import ccue.engine.Msg;
import ccue.engine.Side;
import ccaue.engine.Board.Hex;
import ccaue.engine.Game;
import ccaue.engine.Piece;
import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.util.*;
import java.util.List;
import javax.swing.*;

/**
 * A side's Victory Banner track (cc-ue-core standards, "The Victory Banner track"), opened by clicking the banner count on
 * its bar: core's {@link ccue.ui.BannerTrack} (v0.124.0, from CCN's with CCA's army-coloured blocks), told here what each
 * slot shows: the block of each enemy unit eliminated (its strength when the step that eliminated it began; army colour
 * behind it) or leader lost (named), a banner for anything else (a camp, a unit off the far side, a hex captured: its
 * words on hover), the turn under each; then the banners still to win as empty slots.
 */
final class BannerTrack {
  private BannerTrack() { }

  static void toggle(Component near, GamePanel panel, Side s) {
    if (panel.c.game() == null) return;
    ccue.ui.BannerTrack.toggle(near, panel, s, host(panel, s));
  }
  /** Repaints any open tracks (after each step of play). */
  static void refreshAll() { ccue.ui.BannerTrack.refreshAll(); }
  /** Closes them all (a game closed). */
  static void closeAll() { ccue.ui.BannerTrack.closeAll(); }

  static ccue.ui.BannerTrack.Host host(GamePanel panel, Side s) {
    return new ccue.ui.BannerTrack.Host() {
      Game g() { return panel.c.game(); }
      public String title() { Game g = g(); return I18n.t("ui.track.title", g == null ? s.name() : I18n.side(g, s)); }
      public Color sideColor() { return panel.board.sideColor(s); }
      public int needed() { Game g = g(); return g == null ? 0 : g.bannersNeeded(s); }
      public int count() { Game g = g(); return g == null ? 0 : g.banners(s); }
      public BufferedImage banner() { Game g = g(); return g == null ? null : BoardCanvas.bannerImage(g, s); }
      public void decorate(JDialog d) { d.getRootPane().putClientProperty("ccaue.keep", true); }
      public boolean numeral() { return !ViewOptions.on(ViewOptions.Opt.FIGURES); }   // the numeral wherever the board shows it (core v0.199.0)
      public List<ccue.ui.BannerTrack.Slot> won() {
        List<ccue.ui.BannerTrack.Slot> out = new ArrayList<>();
        Game g = g(); if (g == null) return out;
        List<Msg> log = g.bannerLog(s); List<int[]> info = g.bannerInfo(s);
        int heldN = panel.heldBanners(s); if (heldN > 0) log = log.subList(0, Math.max(0, log.size() - heldN));   // still being won on the battlefield
        int have = Math.max(0, g.banners(s) - heldN);   // a banner counts once its battle has been shown
        for (int i = 0; i < Math.max(have, log.size()); i++) {
          Msg m = i < log.size() ? log.get(i) : null; int[] in = i < info.size() ? info.get(i) : null;
          String under = in != null && in[0] > 0 ? I18n.t("ui.track.turn", (in[0] + 1) / 2) : null;
          Piece p = m != null && "banner.piece".equals(m.key) && m.args.length > 0 && m.args[0] instanceof Msg.P ? g.piece(((Msg.P) m.args[0]).id) : null;
          if (p != null) {
            boolean leader = p.isLeader();
            String badge = !leader && in != null && in[1] > 0 ? String.valueOf(in[1]) : null;
            String tip = leader ? I18n.t("ui.track.leader", I18n.piece(g, p)) : I18n.t("ui.track.unit", I18n.piece(g, p), in == null ? 0 : in[1]);
            out.add(ccue.ui.BannerTrack.Slot.unit(BoardCanvas.art(p), panel.board.armyColour(p), badge, under, tip));
          } else out.add(ccue.ui.BannerTrack.Slot.banner(under, m != null ? I18n.r(g, m) : I18n.t("ui.track.banner")));   // a banner without a log entry too
        }
        return out;
      }
    };
  }
}
