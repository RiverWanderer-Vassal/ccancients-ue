// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;

import ccaue.engine.*;
import ccaue.engine.Board.*;
import ccaue.engine.Action;
import java.awt.geom.Point2D;
import java.awt.*;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.*;
import javax.swing.*;

/** The board side of the scenario rules encoded from 22 Nov 2026: a Baggage Wagon is drawn, ordered and moved by
 *  clicks (406), and Rolling Fire is offered as buttons (210). Screenshots to outdir. Needs a display (xvfb-run).
 *    java ccaue.ui.SpecialRulesUiCheck outdir */
public final class SpecialRulesUiCheck {
  static int fail;
  static void yes(String what, boolean ok) { System.out.println((ok ? "ok   " : "FAIL ") + what); if (!ok) fail++; }
  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccaue.art", "art"));
    ViewOptions.setQuiet(ViewOptions.Opt.ANIMATION, false); ViewOptions.setQuiet(ViewOptions.Opt.MOVE_ANIM, false); ViewOptions.setQuiet(ViewOptions.Opt.SOUND, false);
    String out = a.length > 0 ? a[0] : "build/shots"; new File(out).mkdirs();
    SwingUtilities.invokeAndWait(() -> {
      try { wagons(out); rolling(out); diceOrders(out); cardAs(out); flankMarch(out); } catch (Exception e) { e.printStackTrace(); fail++; }
    });
    System.out.println(fail == 0 ? "ALL OK" : fail + " FAILED");
    System.exit(fail == 0 ? 0 : 1);
  }
  static GamePanel panel(Game g) { Standalone s = new Standalone(g); GamePanel p = s.panel = new GamePanel(s); JFrame f = new JFrame(); f.add(p); f.setSize(1440, 900); f.setVisible(true); p.setSize(1440, 875); Standalone.layout(p); p.refresh(); return p; }
  static void click(GamePanel p, Hex h) {
    BoardCanvas b = p.board(); Point2D c = b.centre(h);
    int x = (int) Math.round(b.ox + c.getX() * b.scale), y = (int) Math.round(b.oy + c.getY() * b.scale);
    b.click(h, new MouseEvent(b, MouseEvent.MOUSE_CLICKED, 0, 0, x, y, 1, false, MouseEvent.BUTTON1));
    p.refresh();
  }
  static void shot(GamePanel p, String file) throws Exception {
    BufferedImage im = new BufferedImage(p.getWidth(), p.getHeight(), BufferedImage.TYPE_INT_RGB);
    Graphics2D g = im.createGraphics(); p.printAll(g); g.dispose();
    javax.imageio.ImageIO.write(im, "png", new File(file));
  }
  static void wagons(String out) throws Exception {
    Game g = null; Piece w = null; Card sec = null;
    for (int seed = 1; sec == null && seed < 80; seed++) {
      g = new Game(Scenario.parse(Scenarios.text("406")), new Random(seed)); g.start();
      RandomPlayer rp = new RandomPlayer(new Random(seed));   // the Parthians move first: their turn by the random player
      for (int i = 0; i < 400 && !(g.active() == ccue.engine.Side.BOTTOM && g.decision().kind == Decision.Kind.PLAY_CARD); i++) g.apply(rp.choose(g));
      for (Piece x : g.wagons()) if (!x.gone) for (Card c : g.hand(ccue.engine.Side.BOTTOM)) if (c.section() && g.board.flanks(x.hex, ccue.engine.Side.BOTTOM).stream().anyMatch(f -> c.orders(f) > 0)) { sec = c; w = x; }
    }
    GamePanel p = panel(g);
    g.apply(new Action(Action.Type.PLAY_CARD, sec.name())); p.refresh();
    yes("the wagon can take an order", g.decision().kind == Decision.Kind.ORDER && g.decision().pieces.contains(w.id));
    shot(p, out + "/406-wagon-order.png");
    click(p, w.hex);
    yes("a click on its hex orders it", w.ordered);
    if (g.phase() == Game.Phase.ORDER) { g.apply(new Action(Action.Type.ORDERS_DONE)); p.refresh(); }
    click(p, w.hex);
    yes("a click in the movement picks it", p.board().selected != null && p.board().selected == w.id);
    Hex to = g.destinations(w).keySet().iterator().next();
    shot(p, out + "/406-wagon-move.png");
    click(p, to);
    yes("a click on a lit hex moves it", to.equals(w.hex));
  }
  /** 310: a flag on the Numidian orders dice: the Roman picks the unit, by a button or on the map. */
  static void diceOrders(String out) throws Exception {
    Game g = null;
    for (int seed = 1; seed < 400; seed++) {
      Game t = new Game(Scenario.parse("code: T\nname: Utica\nboard: 13 9\nside: TOP Numidian cards=0 first\nside: BOTTOM Roman cards=4\nbanners: 4\noption: DICE_ORDERS:TOP\nunit: TOP LC 3,2\nunit: TOP MI 8,2\nunit: BOTTOM MI 6,8\n"), new Random(seed));
      t.start();
      if (t.decision().kind == Decision.Kind.SELECT_PIECE) { g = t; break; }
    }
    yes("a flag or crossed swords asks the Romans", g != null);
    if (g == null) return;
    GamePanel p = panel(g);
    java.util.List<JButton> bs = new ArrayList<>(); collect(p, bs);
    JButton pick = null; for (JButton b : bs) if (b.getText().contains("Medium Infantry")) pick = b;
    yes("the Numidian units are offered as buttons", pick != null);
    shot(p, out + "/310-dice-pick.png");
    Piece mi = g.unitAt(Board.parse("8,2")); int before = g.historySize();
    click(p, mi.hex);
    yes("a click on the unit picks it", g.historySize() > before);
  }
  static void rolling(String out) throws Exception {
    Game g = null; Card sec = null;
    for (int seed = 1; sec == null && seed < 50; seed++) {
      g = new Game(Scenario.parse("code: T\nname: Rolling\nboard: 13 9\nside: TOP Slave cards=4 first\nside: BOTTOM Roman cards=4\nbanners: 9\noption: ROLLING_FIRE:TOP\nterrain: HILL 6,3\nunit: TOP MI 6,3\nunit: BOTTOM MI 6,4\nunit: BOTTOM HI 7,5\n"), new Random(seed));
      g.start();
      for (Card c : g.hand(ccue.engine.Side.TOP)) if (c.section() && c.orders(Board.Flank.CENTER) > 0) sec = c;
    }
    GamePanel p = panel(g);
    Piece sl = g.unitAt(Board.parse("6,3"));
    g.apply(new Action(Action.Type.PLAY_CARD, sec.name()));
    if (g.phase() == Game.Phase.ORDER) { if (!sl.ordered) g.apply(new Action(Action.Type.ORDER, "" + sl.id)); if (g.phase() == Game.Phase.ORDER) g.apply(new Action(Action.Type.ORDERS_DONE)); }
    if (g.phase() == Game.Phase.MOVE) g.apply(new Action(Action.Type.MOVES_DONE));
    p.refresh();
    click(p, sl.hex);
    java.util.List<JButton> bs = new ArrayList<>(); collect(p, bs);
    JButton rf = null; for (JButton b : bs) if (b.getText().startsWith("Rolling Fire")) rf = b;
    yes("Rolling Fire buttons offered (" + g.rollingPaths(sl).size() + " paths)", rf != null);
    shot(p, out + "/210-rolling-fire.png");
    if (rf != null) {
      rf.doClick();   // a menu of the paths
      JPopupMenu m = null; for (Window w : Window.getWindows()) for (Component x : allOf(w)) if (x instanceof JPopupMenu && x.isShowing()) m = (JPopupMenu) x;
      yes("a menu of the " + g.rollingPaths(sl).size() + " paths", m != null && m.getComponentCount() == g.rollingPaths(sl).size());
      shot(p, out + "/210-rolling-fire-menu.png");
      if (m != null) { int before = g.historySize(); ((JMenuItem) m.getComponent(0)).doClick(); yes("picking one fires", g.historySize() > before && sl.battled); }
    }
  }
  /** BS08: Double Time or Line Command played as it is or as a Mounted Charge, by two buttons. */
  static void cardAs(String out) throws Exception {
    Game g = new Game(Scenario.parse("code: T\nname: Sargon\nboard: 13 9\nside: TOP Urartu cards=4\nside: BOTTOM Assyrian cards=5 first\nbanners: 9\noption: CARD_AS:BOTTOM=DOUBLE_TIME/LINE_COMMAND>MOUNTED_CHARGE START_CARD:BOTTOM=LINE_COMMAND\nunit: BOTTOM HC 6,8\nunit: BOTTOM MI 7,8\nunit: TOP MI 6,2\n"), new Random(3));
    g.start();
    GamePanel p = panel(g);
    g.apply(new Action(Action.Type.PLAY_CARD, Card.LINE_COMMAND.name())); p.refresh();
    java.util.List<JButton> bs = new ArrayList<>(); collect(p, bs);
    JButton mc = null; for (JButton b : bs) if (b.getText().contains("Mounted Charge")) mc = b;
    yes("the Mounted Charge choice is a button", mc != null);
    shot(p, out + "/BS08-card-as.png");
    if (mc != null) { mc.doClick(); p.refresh(); yes("a click plays the card as a Mounted Charge (" + g.decision().kind + ")", g.log().stream().anyMatch(l -> l.contains("is used as"))); }
  }
  /** DC03: Coenus' flanking march is a button in the ordering; then a click on a left-edge hex sets him there. */
  static void flankMarch(String out) throws Exception {
    Game g = new Game(Scenario.parse("code: T\nname: Hydaspes\nboard: 13 9\nside: TOP Indian cards=4\nside: BOTTOM Macedonian cards=5 first\nbanners: 9\noption: FLANK_MARCH:Coenus=MC START_CARD:BOTTOM=ORDER_2_LEFT\nunit: BOTTOM MC 11,7\nleader: BOTTOM Coenus 11,7\nunit: BOTTOM MI 3,8\nunit: TOP MI 6,2\n"), new Random(3));
    g.start();
    GamePanel p = panel(g);
    g.apply(new Action(Action.Type.PLAY_CARD, Card.ORDER_2_LEFT.name())); p.refresh();
    java.util.List<JButton> bs = new ArrayList<>(); collect(p, bs);
    JButton fm = null; for (JButton b : bs) if (b.getText().contains("Flanking march")) fm = b;
    yes("the flanking march is a button", fm != null);
    if (fm == null) return;
    fm.doClick(); p.refresh();
    shot(p, out + "/DC03-flank-march.png");
    click(p, Board.parse("1,5")); p.refresh();
    Piece u = g.unitAt(Board.parse("1,5"));
    yes("a click on the left edge sets the unit there (" + g.decision().kind + ")", u != null && u.ordered);
  }
  static java.util.List<Component> allOf(Container c) { java.util.List<Component> l = new ArrayList<>(); for (Component x : c.getComponents()) { l.add(x); if (x instanceof Container) l.addAll(allOf((Container) x)); } return l; }
  static void collect(Container c, java.util.List<JButton> l) { for (Component x : c.getComponents()) { if (x instanceof JButton && x.isVisible()) l.add((JButton) x); if (x instanceof Container) collect((Container) x, l); } }
}
