// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;

import ccaue.engine.*;
import ccaue.engine.Action;
import ccue.engine.Side;
import java.util.*;
import javax.swing.*;

/**
 * Manual, the whole table (0.1.92, Mark, 19 Nov 2026): one "Play in Manual…" for every army, offered only to a
 * commander-in-chief; while it is on, anyone seated corrects any piece, a hand stays its commander's, and only a
 * commander-in-chief has Back to the rules. Seats are modelled as a commander-in-chief, a Field General and an observer.
 */
public final class ManualTableCheck {
  static final class Seat implements Controller {
    final Standalone s; final Side side; final boolean cic;
    Seat(Standalone s, Side side, boolean cic) { this.s = s; this.side = side; this.cic = cic; }
    public Game game() { return s.game(); }
    public boolean canAct(Side x) { return side != null && x == side; }
    public boolean canSeeHand(Side x) { return cic && x == side; }
    public Side viewSide() { return side != null ? side : Side.BOTTOM; }
    public void act(Action a) { s.act(a); }
    public void requestUndo() { }
    public void requestOverride(Action a) { s.act(a); }
  }
  static int checks;
  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccaue.art", "art"));
    SwingUtilities.invokeAndWait(() -> {
      Game g = new Game(Scenario.parse(Scenarios.text("001")), new Random(5));
      Standalone st = new Standalone(g); st.panel = new GamePanel(st); g.start();
      Seat cic = new Seat(st, Side.TOP, true), fg = new Seat(st, Side.TOP, false), obs = new Seat(st, null, false);
      GamePanel pc = new GamePanel(cic), pf = new GamePanel(fg), po = new GamePanel(obs);
      check(has(pc.manualMenu(g), I18n.t("ui.manual.playInAll"), true), "a commander-in-chief is offered Play in Manual…");
      check(!has(pc.manualMenu(g), I18n.t("ui.manual.playIn", I18n.side(g, Side.TOP)), true), "no Manual per army");
      check(has(pf.manualMenu(g), I18n.t("ui.manual.noSide"), false) && !has(pf.manualMenu(g), I18n.t("ui.manual.playInAll"), true), "a Field General cannot switch Manual on");
      Piece mine = null, theirs = null;
      for (Piece p : g.pieces()) if (!p.isLeader() && p.hex != null) { if (p.side == Side.TOP && mine == null) mine = p; if (p.side == Side.BOTTOM && theirs == null) theirs = p; }
      check(!fg.canCorrect(Side.TOP), "no corrections before Manual");
      cic.requestOverride(new Action(Action.Type.OVERRIDE, "MANUAL", "ALL", "1", "check"));
      check(g.allManual(), "the whole table in Manual");
      check(fg.canCorrect(Side.TOP) && fg.canCorrect(Side.BOTTOM) && cic.canCorrect(Side.BOTTOM), "anyone seated corrects any army");
      check(!obs.canCorrect(Side.TOP) && !obs.canCorrect(Side.BOTTOM), "an observer does not");
      check(pf.board().manualMine(theirs) && pf.board().manualMine(mine), "the Field General's board takes the correction clicks");
      check(enabled(pf.manualMenu(g), I18n.t("ui.manual.rollDice")) && enabled(pf.manualMenu(g), I18n.t("ui.manual.bannerPlus", I18n.side(g, Side.BOTTOM))), "the Field General has dice and banners");
      check(!enabled(pf.manualMenu(g), I18n.t("ui.manual.draw")) && enabled(pc.manualMenu(g), I18n.t("ui.manual.draw")), "a hand stays its commander's");
      check(!has(pc.manualMenu(g), I18n.t("ui.manual.playInAll"), true), "no Play in Manual while it is on");
      pc.refresh(); pc.manualBadge();
      check(pc.canTurnRulesOn(g) && !po.canTurnRulesOn(g), "the Rules OFF strip turns the rules on for a commander-in-chief, not an observer");
      { JFrame fr = new JFrame(); fr.add(pc); fr.setSize(1440, 875); fr.setVisible(true); fr.validate();   // the strip, as drawn
        BoardCanvas b = pc.board(); java.awt.image.BufferedImage im = new java.awt.image.BufferedImage(Math.max(1, b.getWidth()), Math.max(1, b.getHeight()), java.awt.image.BufferedImage.TYPE_INT_RGB);
        java.awt.Graphics2D g2 = im.createGraphics(); b.paint(g2); g2.dispose();
        check(b.rulesStrip != null && b.onRulesStrip(new java.awt.Point(b.rulesStrip.x + 5, b.rulesStrip.y + 5)), "the Rules OFF strip is drawn and takes the click");
        String shot = System.getProperty("shot"); if (shot != null) try { javax.imageio.ImageIO.write(im, "png", new java.io.File(shot)); } catch (java.io.IOException e) { }
        fr.dispose(); }
      fg.act(GamePanel.manualAction("BLOCKS", String.valueOf(theirs.id), String.valueOf(theirs.blocks - 1)));
      cic.act(new Action(Action.Type.OVERRIDE, "MANUAL", "ALL", "0", "-", "STAND"));
      check(!g.anyManual(), "a commander-in-chief brings the table back to the rules");
      check(Game.replay(g.scenario, g.encodedHistory()).log().equals(g.log()), "replays");
      check(g.beforeFirstCard() && g.handShown(Side.TOP) == g.hand(Side.TOP).size(), "before the first card, the hand as it is");
    });
    System.out.println("MANUAL TABLE OK: " + checks + " checks");
    System.exit(0);
  }
  static boolean has(JMenu m, String text, boolean on) {
    for (int i = 0; i < m.getItemCount(); i++) { JMenuItem it = m.getItem(i); if (it != null && text.equals(it.getText()) && it.isEnabled() == on) return true; }
    return false;
  }
  static boolean enabled(JMenu m, String text) { return has(m, text, true); }
  static void check(boolean ok, String what) { checks++; if (!ok) { System.out.println("FAIL " + what); System.exit(1); } }
}
