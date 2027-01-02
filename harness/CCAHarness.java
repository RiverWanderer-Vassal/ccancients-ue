// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
import ccue.engine.Side;
import VASSAL.build.GameModule;
import ccaue.engine.*;
import ccaue.engine.Action;
import ccaue.vassal.CCAUEModule;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.util.*;
import java.util.List;
import javax.imageio.ImageIO;
import javax.swing.*;

/**
 * Headless check of the CCA UE module inside the real VASSAL Player: open the scenario browser, set out and start a
 * scenario, play random legal actions through the module's command path (CCAUEModule.act, as the interface does), save,
 * close, reload and compare. Screenshots of the browser, the opening, a battle with its dice and the reloaded game.
 *   xvfb-run java -cp <VASSAL lib>/*:build/harness CCAHarness <vmod> <out dir> <steps>   (-Dscen=001 -Dw=1440 -Dh=810)
 */
public class CCAHarness {
  static PrintStream log;
  /** The hand window docks by being dragged to the top, left or bottom edge of the game (standards). */
  /** -DmoreMenu: More…'s items as a player sees them (the 1 Jan 2027 gap list: Player Aids, Flip battlefield, Battlefield in
   *  its own window, Optional rules, Catch-up, Report an issue), and the Settings tabs in their order (core SettingsOrder). */
  static void moreMenu(GameModule gm, String out) throws Exception {
    ccaue.ui.GamePanel gp = null;
    for (Component c : allComponents(gm.getPlayerWindow())) if (c instanceof ccaue.ui.GamePanel) gp = (ccaue.ui.GamePanel) c;
    final ccaue.ui.GamePanel p = gp;
    SwingUtilities.invokeAndWait(() -> p.openMoreMenu(p));
    idle(); Thread.sleep(800); idle();
    snap(gm, out + "/more_menu.png");
    SwingUtilities.invokeAndWait(() -> {
      for (Window w : Window.getWindows()) for (Component c : allComponents(w)) if (c instanceof JPopupMenu && c.isShowing()) {
        for (Component k : ((JPopupMenu) c).getComponents()) if (k instanceof JMenuItem) { JMenuItem it = (JMenuItem) k;
          log.println("MORE " + (it instanceof JMenu ? "▸ " : "") + it.getText() + (it.isEnabled() ? "" : " (greyed)"));
          if (it instanceof JMenu) for (Component s2 : ((JMenu) it).getMenuComponents()) if (s2 instanceof JMenuItem) log.println("MORE     " + ((JMenuItem) s2).getText() + (((JMenuItem) s2).isSelected() ? " [on]" : ""));
        }
        c.setVisible(false);
      }
      java.util.List<String> tabs = new java.util.ArrayList<>();
      Object o = ccue.vassal.VassalHooks.get(gm.getPrefs().getEditor(), "VASSAL.preferences.PrefsEditor", "optionsTab");
      javax.swing.JTabbedPane tp = o instanceof javax.swing.JTabbedPane ? (javax.swing.JTabbedPane) o : null;
      if (tp != null) for (int i = 0; i < tp.getTabCount(); i++) tabs.add(tp.getTitleAt(i));
      log.println("SETTINGS TABS " + tabs);
    });
  }
  static void dockTest(GameModule gm, String out) throws Exception {
    ccaue.ui.GamePanel gp = null;
    for (Component c : allComponents(gm.getPlayerWindow())) if (c instanceof ccaue.ui.GamePanel) gp = (ccaue.ui.GamePanel) c;
    final ccaue.ui.GamePanel p = gp;
    for (String[] t : new String[][] { { "plain", null }, { "left", "COLUMN" }, { "bottom", "ROW" }, { "top", "BAND" } }) {
      SwingUtilities.invokeAndWait(() -> p.detachHandForTest());
      idle(); Thread.sleep(1200); idle();
      boolean open = p.handWin != null;
      boolean shift = !t[0].equals("plain");   // docks only with Shift held (core HandDock): a plain drag to the top must not
      { java.lang.reflect.Method ss = ccue.ui.HandDock.class.getDeclaredMethod("setShift", boolean.class); ss.setAccessible(true); ss.invoke(null, shift); }
      SwingUtilities.invokeAndWait(() -> {
        Point o = p.getLocationOnScreen(); Rectangle w = p.handWin.getBounds();
        if (t[0].equals("left")) p.handWin.setLocation(o.x, o.y + 200);
        else if (t[0].equals("bottom")) p.handWin.setLocation(o.x + 300, o.y + p.getHeight() - w.height);
        else p.handWin.setLocation(o.x + 300, o.y);
      });
      idle(); Thread.sleep(2000); idle();   // docks only when held at the edge a moment (1.3 s)
      boolean ok = t[1] == null ? p.handWin != null : ccaue.ui.ViewOptions.handLayout().equals(t[1]) && p.handWin == null;
      log.println("DOCK " + t[0] + ": window opened " + open + ", closed " + (p.handWin == null) + ", layout " + ccaue.ui.ViewOptions.handLayout() + (ok ? " OK" : " FAIL"));
      if (t[1] == null) { SwingUtilities.invokeAndWait(() -> { if (p.handWin != null) p.handWin.dispatchEvent(new java.awt.event.WindowEvent(p.handWin, java.awt.event.WindowEvent.WINDOW_CLOSING)); }); idle(); }
      snap(gm, out + "/dock_" + t[0] + ".png");
    }
  }
  static boolean shotInspired, shotCard, shotMove, shotCombat, shotBattle;
  /** Points the board at a hex, as the mouse would (for the hover shots). */
  static void hoverOn(GameModule gm, ccaue.engine.Board.Hex h) {
    for (Component c : allComponents(gm.getPlayerWindow())) if (c instanceof ccaue.ui.BoardCanvas) { ((ccaue.ui.BoardCanvas) c).hoverForTest(h); c.repaint(); }
  }
  /** -DhoverProbe: rests the pointer on every unit and Leader hex (as the mouse would) and reports which hover card
   *  shows: the small label (Unit details "With Shift key", no Shift) or the full card (Mark, 31 Dec 2026). */
  static void hoverProbe(GameModule gm, CCAUEModule m, String when) {
    try {
      if (Boolean.getBoolean("stuckShift")) {   // a Shift release the module never heard, then the pointer moves (no Shift)
        SwingUtilities.invokeAndWait(() -> {
          try {
            java.lang.reflect.Method ss = ccue.ui.UnitDetails.class.getDeclaredMethod("setShift", boolean.class); ss.setAccessible(true); ss.invoke(null, true);
            boolean before = ccue.ui.UnitDetails.shiftHeld();
            for (Component c : allComponents(gm.getPlayerWindow())) if (c instanceof ccaue.ui.BoardCanvas && c.isShowing())
              c.dispatchEvent(new java.awt.event.MouseEvent(c, java.awt.event.MouseEvent.MOUSE_MOVED, System.currentTimeMillis(), 0, c.getWidth() / 2, c.getHeight() / 2, 0, false));
            log.println("STUCKSHIFT held before " + before + " after the move " + ccue.ui.UnitDetails.shiftHeld());
          } catch (Exception e) { e.printStackTrace(log); }
        });
      }
      SwingUtilities.invokeAndWait(() -> {
        try {
          ccaue.ui.BoardCanvas bc = null; for (Component c : allComponents(gm.getPlayerWindow())) if (c instanceof ccaue.ui.BoardCanvas && c.isShowing()) bc = (ccaue.ui.BoardCanvas) c;
          if (bc == null) { log.println("HOVERPROBE " + when + " no battlefield"); return; }
          java.lang.reflect.Method show = ccaue.ui.BoardCanvas.class.getDeclaredMethod("showHover"); show.setAccessible(true);
          java.lang.reflect.Method centre = ccaue.ui.BoardCanvas.class.getDeclaredMethod("centre", ccaue.engine.Board.Hex.class); centre.setAccessible(true);
          java.lang.reflect.Method toScreen = ccaue.ui.BoardCanvas.class.getDeclaredMethod("toScreen", double.class, double.class); toScreen.setAccessible(true);
          java.lang.reflect.Field lm = ccaue.ui.BoardCanvas.class.getDeclaredField("lastMouse"); lm.setAccessible(true);
          java.lang.reflect.Field sc = ccue.ui.Magnifier.class.getDeclaredField("shownContent"); sc.setAccessible(true);
          int full = 0, small = 0, none = 0; String eg = "";
          Game g = m.game();
          for (ccaue.engine.Board.Hex h : g.board.allHexes()) {
            if (g.unitAt(h) == null && g.leaderAt(h) == null) continue;
            java.awt.geom.Point2D cc = (java.awt.geom.Point2D) centre.invoke(bc, h), ts = (java.awt.geom.Point2D) toScreen.invoke(bc, cc.getX(), cc.getY());
            lm.set(bc, new Point((int) ts.getX(), (int) ts.getY()));
            bc.hoverForTest(h); ccue.ui.Magnifier.hide(); show.invoke(bc);
            Object k = sc.get(null);
            if (k instanceof JComponent && ((JComponent) k).getComponentCount() == 1) k = ((JComponent) k).getComponent(0);
            if (k == null) none++; else if (k instanceof JLabel) small++; else { full++; if (eg.isEmpty()) eg = h + " " + k.getClass().getName(); }
          }
          ccue.ui.Magnifier.hide();
          log.println("HOVERPROBE " + when + " phase " + g.phase() + " side " + (g.decision() == null ? null : g.decision().side) + " | TOOLTIPS " + ccaue.ui.ViewOptions.on(ccaue.ui.ViewOptions.Opt.TOOLTIPS)
              + " SUMMARY " + ccue.ui.UnitDetails.summary() + " shift " + ccue.ui.UnitDetails.shiftHeld()
              + " pieces " + ccaue.ui.ViewOptions.Several.PIECES.chosen() + " | small " + small + " full " + full + " none " + none + (eg.isEmpty() ? "" : " e.g. " + eg)
              + (ccue.ui.UnitDetails.summary() && !ccue.ui.UnitDetails.shiftHeld() && full > 0 ? " HOVER FAIL: full card without Shift" : ""));
        } catch (Exception e) { e.printStackTrace(log); }
      });
    } catch (Exception e) { e.printStackTrace(log); }
  }
  /** The probe three ways (core v0.224.0): as set, then with Shift held (the full card, whatever the setting), then with
   *  Unit summary on hover off and no Shift (nothing shown on a unit). */
  static void hoverProbes(GameModule gm, CCAUEModule m, String when) {
    hoverProbe(gm, m, when);
    try {
      ccue.ui.UnitDetails.KeyState.override = () -> true;
      java.lang.reflect.Method ss = ccue.ui.UnitDetails.class.getDeclaredMethod("setShift", boolean.class); ss.setAccessible(true);
      SwingUtilities.invokeAndWait(() -> { try { ss.invoke(null, true); } catch (Exception e) { e.printStackTrace(log); } });
      hoverProbe(gm, m, when + "+shift");
      ccue.ui.UnitDetails.KeyState.override = () -> false;
      SwingUtilities.invokeAndWait(() -> { try { ss.invoke(null, false); } catch (Exception e) { e.printStackTrace(log); } ccaue.ui.ViewOptions.setQuiet(ccaue.ui.ViewOptions.Opt.UNIT_SUMMARY_ON_HOVER, false); });
      hoverProbe(gm, m, when + "+summaryOff");
      SwingUtilities.invokeAndWait(() -> ccaue.ui.ViewOptions.setQuiet(ccaue.ui.ViewOptions.Opt.UNIT_SUMMARY_ON_HOVER, true));
      ccue.ui.UnitDetails.KeyState.override = null;
    } catch (Exception e) { e.printStackTrace(log); }
  }
  static List<Component> allComponents(Container root) { List<Component> l = new ArrayList<>(); for (Component c : root.getComponents()) { l.add(c); if (c instanceof Container) l.addAll(allComponents((Container) c)); } return l; }
  public static void main(String[] a) throws Exception {
    if (Boolean.getBoolean("reportTest")) java.util.prefs.Preferences.userRoot().node("ccaue/testReports").put("notice", "1");   // -DreportTest: a game played to its end sends its report (to -Dccue.reportRelay)
    else if (System.getProperty("ccaue.testReports") == null) System.setProperty("ccaue.testReports", "off");   // no alpha notice or reports from the harness
    String vmod = a[0], out = a[1]; int steps = Integer.parseInt(a[2]);
    new File(out).mkdirs();
    log = new PrintStream(new FileOutputStream(out + "/harness.log"), true, "UTF-8");
    if (Boolean.getBoolean("firstShot")) keepTitle = "Your first battle|Hints";
    if (Boolean.getBoolean("classicShot")) keepTitle = "Card manifest";
    killDialogs();
    new Thread(() -> { try { VASSAL.launch.Player.main(new String[] { "--load", vmod }); } catch (Throwable t) { t.printStackTrace(log); } }).start();
    long t0 = System.currentTimeMillis();
    while (GameModule.getGameModule() == null || GameModule.getGameModule().getPlayerWindow() == null || !GameModule.getGameModule().getPlayerWindow().isVisible()) {
      Thread.sleep(300); if (System.currentTimeMillis() - t0 > 120000) { log.println("TIMEOUT loading"); Runtime.getRuntime().halt(2); }
    }
    GameModule gm = GameModule.getGameModule();
    log.println("MODULE LOADED in " + (System.currentTimeMillis() - t0) + "ms: " + gm.getGameName() + " " + gm.getGameVersion());
    log.println("CCAUE component present: " + (CCAUEModule.getInstance() != null));
    CCAUEModule m = CCAUEModule.getInstance();
    if (Boolean.getBoolean("bugTest") || Boolean.getBoolean("overTest")) GameModule.setUserId("harness-pw-7f3a9c");   // a password to look for in what is sent
    int w = Integer.getInteger("w", 1440), h = Integer.getInteger("h", 810);
    SwingUtilities.invokeAndWait(() -> { JFrame f = gm.getPlayerWindow(); f.setExtendedState(Frame.NORMAL); f.setSize(w, h); f.setLocation(0, 0); });
    for (int i = 0; i < 30 && m.game() == null && !browserShown(gm); i++) Thread.sleep(300);   // quick start opens the chooser by itself
    log.println("QUICKSTART chooser opened by itself: " + browserShown(gm));
    if (!browserShown(gm)) SwingUtilities.invokeAndWait(() -> gm.getGameState().setup(true));
    idle(); Thread.sleep(1500); idle();
    SwingUtilities.invokeAndWait(() -> { JFrame f = gm.getPlayerWindow(); f.setExtendedState(Frame.NORMAL); f.setSize(w, h); f.validate(); });
    idle();
    if (Boolean.getBoolean("firstShot")) {   // Start here (core StartHere): the Start Screen and the window, as a new player sees them
      keepTitle = "Your first battle|Hints";
      SwingUtilities.invokeAndWait(() -> { try { java.lang.reflect.Method f = CCAUEModule.class.getDeclaredMethod("showFront"); f.setAccessible(true); f.invoke(m); } catch (Exception e) { e.printStackTrace(log); } });
      idle(); Thread.sleep(2500); idle();
      snap(gm, out + "/first_front.png"); dialogShot(out + "/first_window.png", "Your first battle");
    }
    snap(gm, out + "/1_scenario_browser.png");
    if (Boolean.getBoolean("moduleCourse")) { moduleCourse(gm, m, out); Runtime.getRuntime().halt(0); }
    if (System.getProperty("handLayout") != null) ccaue.ui.ViewOptions.setHandLayout(System.getProperty("handLayout"));
    if (Boolean.getBoolean("coords")) ccaue.ui.ViewOptions.setQuiet(ccaue.ui.ViewOptions.Opt.HEX_COORDS, true);
    String code = System.getProperty("scen", "001");
    SwingUtilities.invokeAndWait(() -> { try {
        java.lang.reflect.Method s = CCAUEModule.class.getDeclaredMethod("startNew", String.class, Set.class); s.setAccessible(true);
        String side = System.getProperty("side");
        if (side != null) { java.lang.reflect.Method c = CCAUEModule.class.getDeclaredMethod("claimSide", String.class); c.setAccessible(true); c.invoke(m, side); }
        String op = System.getProperty("opts", "");
        if (Boolean.getBoolean("computer")) {   // the computer plays the side the harness does not (core v0.7.0 computer seat)
          String mine = System.getProperty("side", "Bottom").toUpperCase(), theirs = mine.equals("TOP") ? "BOTTOM" : "TOP";
          op = (op.isEmpty() ? "" : op + ",") + "AI:" + theirs + ":STANDARD";
        }
        s.invoke(m, code, op.isEmpty() ? new TreeSet<String>() : new TreeSet<String>(Arrays.asList(op.split(",")))); } catch (Exception e) { e.printStackTrace(log); } });
    idle(); Thread.sleep(800); idle();
    log.println("SET OUT: " + m.game().scenario.name + " history " + m.game().historySize());
    snap(gm, out + "/2_set_out.png");
    if (Boolean.getBoolean("tourShot")) {   // the tour's special rule step: its terrain lit in step with its words (TourBeats)
      SwingUtilities.invokeAndWait(() -> { try {
        java.lang.reflect.Field pf = CCAUEModule.class.getDeclaredField("panel"); pf.setAccessible(true); ccaue.ui.GamePanel gp = (ccaue.ui.GamePanel) pf.get(m);
        java.lang.reflect.Field ts = ccaue.ui.GamePanel.class.getDeclaredField("tourStep"); ts.setAccessible(true);
        java.lang.reflect.Method st = ccaue.ui.GamePanel.class.getDeclaredMethod("tourSteps", Game.class); st.setAccessible(true);
        int n = ((java.util.List<?>) st.invoke(gp, m.game())).size();
        ts.setInt(gp, Integer.getInteger("tourStep", n - 1)); gp.refresh();
        log.println("TOUR step " + n + " hexes " + gp.tourHexes() + " flash " + gp.tourFlash());
      } catch (Exception e) { e.printStackTrace(log); } });
      Thread.sleep(500); snap(gm, out + "/tour_a.png");
      Thread.sleep(1800); snap(gm, out + "/tour_b.png");
      SwingUtilities.invokeAndWait(() -> { try { java.lang.reflect.Field pf = CCAUEModule.class.getDeclaredField("panel"); pf.setAccessible(true); log.println("TOUR later hexes " + ((ccaue.ui.GamePanel) pf.get(m)).tourHexes() + " flash " + ((ccaue.ui.GamePanel) pf.get(m)).tourFlash()); } catch (Exception e) { e.printStackTrace(log); } });
    }
    SwingUtilities.invokeAndWait(() -> m.startGame());
    idle(); Thread.sleep(800); idle();
    log.println("STARTED: decision " + m.game().decision() + " players " + Seats.players(m.game()) + " seats TOP " + m.seats(Side.TOP) + " BOTTOM " + m.seats(Side.BOTTOM) + " label " + m.sideLabel());
    snap(gm, out + "/3_opening.png");
    if (System.getProperty("markVlog") != null) { markVlog(m, gm, out); Runtime.getRuntime().halt(0); }
    if (Boolean.getBoolean("offerShot")) {   // Find an opponent (core OfferScreen): the window and the browser's Where row
      keepTitle = "Find an opponent";
      final Object[] ow = new Object[1];
      SwingUtilities.invokeAndWait(() -> { try {
        Class<?> c = Class.forName("ccaue.vassal.OfferWindow"); java.lang.reflect.Method o = c.getDeclaredMethod("open", Component.class, ccaue.engine.Scenario.class, int.class); o.setAccessible(true);
        java.lang.reflect.Method a2 = c.getDeclaredMethod("any", ccaue.engine.Scenario.class, int.class); a2.setAccessible(true);
        log.println("OFFER any place: " + a2.invoke(null, m.game().scenario, 0));
        ow[0] = o.invoke(null, m.holder, m.game().scenario, 0); } catch (Exception e) { e.printStackTrace(log); } });
      Thread.sleep(6000); idle();
      SwingUtilities.invokeAndWait(() -> { for (Window ww : Window.getWindows()) log.println("WINDOW " + ww.getClass().getSimpleName() + " " + (ww instanceof Dialog ? ((Dialog) ww).getTitle() : "") + " showing " + ww.isShowing()); });
      SwingUtilities.invokeAndWait(() -> { for (Window ww : Window.getWindows()) if (ww instanceof Dialog && ((Dialog) ww).getTitle().startsWith("Set your")) ww.dispose(); });
      Thread.sleep(3000); idle();
      SwingUtilities.invokeAndWait(() -> { for (Window ww : Window.getWindows()) if (ww instanceof JDialog && ww.isShowing()) { Window w0 = ww; try {
        BufferedImage im = new BufferedImage(w0.getWidth(), w0.getHeight(), BufferedImage.TYPE_INT_RGB); Graphics2D g2 = im.createGraphics(); w0.paint(g2); g2.dispose();
        ImageIO.write(im, "png", new File(out + "/offer_" + ((JDialog) w0).getTitle().replaceAll("[^A-Za-z]", "") + ".png")); log.println("OFFER WINDOW " + ((JDialog) w0).getTitle() + " " + w0.getSize()); } catch (Exception e) { e.printStackTrace(log); } } });
      log.println("OFFER opened: " + (ow[0] != null));
    }
    if (Boolean.getBoolean("armyTest")) armyTest(m, gm, out);
    Random r = new Random(Long.getLong("seed", 42)); RandomPlayer rp = new RandomPlayer(r);
    int done = 0; boolean battleShot = false;
    boolean vsComputer = Boolean.getBoolean("computer");
    Side me = Side.valueOf(System.getProperty("side", "Bottom").toUpperCase());
    int computerSteps = 0, waited = 0;
    if (Boolean.getBoolean("figures")) SwingUtilities.invokeAndWait(() -> ccaue.ui.ViewOptions.set(ccaue.ui.ViewOptions.Opt.FIGURES, true));   // Figures view (core GroupShadow)
    if (System.getProperty("pieces") != null) SwingUtilities.invokeAndWait(() -> ccaue.ui.ViewOptions.Several.PIECES.choose(System.getProperty("pieces"), false));   // BLOCKS, BLOCK_NUMBER, BLOCK_ICONS, FIGURES, LABELS
    if (System.getProperty("leaderBlocks") != null) SwingUtilities.invokeAndWait(() -> ccaue.ui.ViewOptions.setQuiet(ccaue.ui.ViewOptions.Opt.LEADER_BLOCKS, Boolean.getBoolean("leaderBlocks")));
    if (Boolean.getBoolean("edgeBanners")) SwingUtilities.invokeAndWait(() -> { ccaue.ui.ViewOptions.set(ccaue.ui.ViewOptions.Opt.EDGE_BANNERS, true); });   // Victory Banners along the edge (core EdgeBanners)
    if (Boolean.getBoolean("v4num")) SwingUtilities.invokeAndWait(() -> { ccaue.ui.ViewOptions.set(ccaue.ui.ViewOptions.Opt.V4_COUNTERS, true); ccaue.ui.ViewOptions.set(ccaue.ui.ViewOptions.Opt.V4_NUMBER, true); });   // v4 counters with the strength as a number (core PieceLook.faceNumber)
    if (Boolean.getBoolean("bubble")) SwingUtilities.invokeAndWait(() -> { ccaue.ui.ViewOptions.set(ccaue.ui.ViewOptions.Opt.CHOICE_BUBBLE, true); ccaue.ui.GamePanel.setAnswersLeft(Boolean.getBoolean("answersLeft")); });   // choices beside the unit (core ChoiceBubble)
    int bubbleShots = 0; boolean shotEndTurn = false;
    for (int i = 0; i < steps && m.game().phase() != Game.Phase.OVER; i++) {
      if (Boolean.getBoolean("hoverProbe") && i % 5 == 0) hoverProbes(gm, m, "step " + i);
      if (vsComputer && m.game().decision() != null && m.game().decision().side != me) {   // the computer's decision: wait for it
        int h0 = m.game().historySize(); long tw = System.currentTimeMillis();
        while (m.game().historySize() == h0 && m.game().phase() != Game.Phase.OVER && System.currentTimeMillis() - tw < 30000) Thread.sleep(50);
        if (m.game().historySize() == h0) { log.println("COMPUTER DID NOT ACT within 30 s: " + m.game().decision()); break; }
        computerSteps += m.game().historySize() - h0; waited++; i--; continue;
      }
      SwingUtilities.invokeAndWait(() -> {
        Action act = rp.choose(m.game());
        try { m.act(act); } catch (IllegalArgumentException e) { log.println("REJECTED " + act + ": " + e.getMessage()); }
      });
      done++;
      if (Boolean.getBoolean("reportTest") && done == 12) SwingUtilities.invokeAndWait(() -> gm.getChatter().send("<Harness Player> - #comment rules on \"a test action\": a comment from the harness  [t1.2.11]"));
      Game g = m.game();
      if (Boolean.getBoolean("firstShot") && (done == 3 || done == 9)) { idle(); Thread.sleep(1500); idle(); snap(gm, out + "/first_hints_" + done + ".png"); dialogShot(out + "/first_hintwin_" + done + ".png", "Hints"); }
      if (Boolean.getBoolean("endTurnShot") && !shotEndTurn && g.decision() != null && g.decision().options.contains("END_TURN")) {   // End turn before the draw (core PlayFlow)
        idle(); Thread.sleep(5600); idle(); snap(gm, out + "/endturn.png"); shotEndTurn = true; log.println("END TURN ASKED " + g.decision().side + " hand " + g.hand(g.decision().side).size());
      }
      if (Boolean.getBoolean("bubble") && bubbleShots < 3 && g.decision() != null && ccaue.ui.GamePanel.BUBBLE_KINDS.contains(g.decision().kind)) {
        idle(); Thread.sleep(2500); idle();
        final boolean[] shown = new boolean[1]; SwingUtilities.invokeAndWait(() -> { for (Component c : allComponents(gm.getPlayerWindow())) if (c instanceof ccaue.ui.BoardCanvas) for (Component k : ((ccaue.ui.BoardCanvas) c).getComponents()) if (k.isShowing() && ((JComponent) k).getComponentCount() > 0) shown[0] = true; });
        snap(gm, out + "/bubble" + bubbleShots + ".png"); log.println("BUBBLE " + g.decision().kind + " shown " + shown[0]); bubbleShots++;
      }
      if (Boolean.getBoolean("stateShots") && g.turn() >= 3) {   // the board's state outlines (standards, "Unit states as outlines")
        Decision dd = g.decision();
        boolean movedOne = false; Piece mover = null;
        for (Piece p : g.pieces()) if (!p.gone && p.hex != null && p.side == g.active() && p.moved > 0) { movedOne = true; if (!p.isLeader()) mover = p; }
        boolean inspiredNow = false; java.util.List<String> lg = g.log(); for (int q = Math.max(0, lg.size() - 4); q < lg.size(); q++) if (lg.get(q).contains("(Inspired Field General)")) inspiredNow = true;
        if (!shotInspired && inspiredNow) { idle(); Thread.sleep(1200); idle(); snap(gm, out + "/s0b_inspired_landed.png"); shotInspired = true; log.println("STATE SHOT inspired");
          SwingUtilities.invokeAndWait(() -> { for (Component c : allComponents(gm.getPlayerWindow())) if (c instanceof ccaue.ui.BoardCanvas) ((ccaue.ui.BoardCanvas) c).sendOffAllForTest(); });
          Thread.sleep(300); snap(gm, out + "/s0c_flying_to_played.png"); Thread.sleep(900); snap(gm, out + "/s0d_in_played.png"); }
        if (!shotCard && dd != null && dd.kind == Decision.Kind.ORDER && g.played() != null && g.played().namedFlank() != null && g.active() == Side.TOP) {
          idle(); Thread.sleep(900); idle(); snap(gm, out + "/s0_card_landed.png"); shotCard = true; log.println("STATE SHOT card " + g.played());
        }
        if (!shotMove && dd != null && dd.kind == Decision.Kind.MOVE && movedOne && mover != null) {
          final Piece mv = mover; SwingUtilities.invokeAndWait(() -> hoverOn(gm, mv.hex));
          idle(); Thread.sleep(1500); idle(); snap(gm, out + "/s1_move_states.png"); shotMove = true; log.println("STATE SHOT move, hover on " + mv.hex);
        }
        if (!shotCombat && dd != null && dd.kind == Decision.Kind.COMBAT && g.rolls.size() == g.turnRollStart && dd.pieces.size() >= 2) {
          idle(); Thread.sleep(800); idle(); snap(gm, out + "/s2_combat_states.png"); shotCombat = true; StringBuilder sb = new StringBuilder(); for (Piece p : g.pieces()) if (p.ordered) sb.append(p.id).append(p.hex).append(p.battled ? "B" : "").append(p.noBattle ? "N" : "").append(" "); log.println("STATE SHOT combat " + dd.pieces + " ordered " + sb + " now " + m.game().decision().kind + m.game().decision().pieces);
        }
        if (!shotBattle && dd != null && (dd.kind == Decision.Kind.RESPOND || dd.kind == Decision.Kind.RETREAT || dd.kind == Decision.Kind.IGNORE_FLAGS)) {
          idle(); Thread.sleep(2500); idle(); snap(gm, out + "/s3_battle_states.png"); shotBattle = true; log.println("STATE SHOT battle " + dd.kind);
        }
      }
      // a battle on screen: its dice and result in the combat window, after a few turns
      if (!battleShot && g.turn() >= 4 && g.rolls.size() > g.turnRollStart && g.decision() != null && g.decision().kind == Decision.Kind.COMBAT) {
        Game.Roll last = g.rolls.get(g.rolls.size() - 1);
        boolean hits = last.result != null && last.result.args.length > 0 && last.result.args[0] instanceof Integer && (Integer) last.result.args[0] > 0;
        if (last.targetId > 0 && last.faces.size() >= 2 && hits) {
          Thread.sleep(2500); idle();   // let the combat animation finish
          snap(gm, out + "/4_battle_dice.png"); battleShot = true;
          log.println("BATTLE SHOT at turn " + g.turnLabel() + ": " + last);
        }
      }
    }
    idle(); Thread.sleep(1500); idle();
    if (vsComputer) {   // the computer's reasons beside the log (core GameFiles .why), whether or not the chat shows them
      java.lang.reflect.Field cf = Class.forName("ccaue.vassal.AutoLog").getDeclaredField("current"); cf.setAccessible(true);
      java.io.File f = (java.io.File) cf.get(null), why = f == null ? null : ccue.vassal.LogNames.beside(f, ".why");
      int lines = why != null && why.isFile() ? java.nio.file.Files.readAllLines(why.toPath()).size() : 0;
      log.println("GAMEFILES why " + lines + " lines for " + computerSteps + " computer steps " + (lines > 0 ? "OK" : "FAIL"));
    }
    snap(gm, out + "/5_after_play.png");
    if (Boolean.getBoolean("dockTest")) dockTest(gm, out);
    if (Boolean.getBoolean("moreMenu")) moreMenu(gm, out);
    if (System.getProperty("reviewGame") != null) {   // a review game (from BotReview): opened, stepped, nothing playable
      keepTitle = "Review";
      try {
        Class<?> rc = Class.forName("ccaue.vassal.ReviewGame");
        java.lang.reflect.Method of = rc.getDeclaredMethod("openFile", CCAUEModule.class, File.class); of.setAccessible(true);
        java.lang.reflect.Method st = rc.getDeclaredMethod("step", CCAUEModule.class, int.class); st.setAccessible(true);
        java.lang.reflect.Method on = rc.getDeclaredMethod("on"); on.setAccessible(true);
        SwingUtilities.invokeAndWait(() -> { try { of.invoke(null, m, new File(System.getProperty("reviewGame"))); } catch (Exception e) { e.printStackTrace(log); } });
        idle(); int h0 = m.game().historySize();
        SwingUtilities.invokeAndWait(() -> { try { for (int i = 0; i < 40; i++) st.invoke(null, m, 1); } catch (Exception e) { e.printStackTrace(log); } });
        idle(); Thread.sleep(800);
        java.lang.reflect.Method ob = CCAUEModule.class.getDeclaredMethod("observer"); ob.setAccessible(true);
        Decision d = m.game().decision();
        log.println("REVIEW open " + on.invoke(null) + " at " + h0 + " then " + m.game().historySize() + " observer " + ob.invoke(m) + " can act " + (d != null && m.canActOn(d)) + ((Boolean) on.invoke(null) && m.game().historySize() == h0 + 40 && !(d != null && m.canActOn(d)) ? " OK" : " FAIL"));
        snap(gm, out + "/review.png");
        for (Window ww : Window.getWindows()) if (ww instanceof Dialog && ww.isShowing() && String.valueOf(((Dialog) ww).getTitle()).startsWith("Review")) log.println("REVIEW bar " + ((Dialog) ww).getTitle() + " " + ww.getSize());
      } catch (Exception e) { e.printStackTrace(log); }
    }
    if (Boolean.getBoolean("timesTest")) {   // core GameTimes (v0.154.0): every action's time in the game's own log
      try {
        java.lang.reflect.Field cf = Class.forName("ccaue.vassal.AutoLog").getDeclaredField("current"); cf.setAccessible(true);
        SwingUtilities.invokeAndWait(() -> { try { java.lang.reflect.Method fl = Class.forName("ccaue.vassal.AutoLog").getDeclaredMethod("flush"); fl.setAccessible(true); fl.invoke(null); } catch (Exception e) { e.printStackTrace(log); } });
        Thread.sleep(500);
        java.io.File f = (java.io.File) cf.get(null);
        String st = f != null && f.exists() ? savedText(f) : "", key = ccue.results.GameTimes.key();
        String carried = ccue.results.LogTimes.collect(st, "CCAUEI", key);
        java.util.Set<String> idx = new java.util.TreeSet<>(); for (String e : carried.split(",")) if (e.contains(":")) idx.add(e.substring(0, e.indexOf(':')));
        int n = m.game().historySize();
        log.println("TIMES key " + key + " log " + (f == null ? "missing" : f.getName()) + ": " + idx.size() + " actions timed of " + n + (idx.size() >= n && n > 1 ? " OK" : " FAIL"));
        log.println("TIMES timeline lines " + ccue.results.GameTimes.timelineText().split("\n").length);
      } catch (Exception e) { e.printStackTrace(log); }
    }
    if (Boolean.getBoolean("undoTest")) undoTest(m, out);
    if (Boolean.getBoolean("bgLogTest")) bgLogTest(m, out);
    if (Boolean.getBoolean("overTest") && m.game().phase() == Game.Phase.OVER) {   // game over: the window, then Swap sides (a Match) and Play again
      keepTitle = "Game over";
      Thread.sleep(1500); idle();
      SwingUtilities.invokeAndWait(() -> { for (Window uw : Window.getWindows()) if (uw.isShowing() && uw.getClass().getSimpleName().equals("UsernameAndPasswordDialog")) uw.dispose(); });
      try { java.lang.reflect.Field ff0 = CCAUEModule.class.getDeclaredField("flow"); ff0.setAccessible(true); Object fl0 = ff0.get(m);
        java.lang.reflect.Field ov = fl0.getClass().getDeclaredField("over"); ov.setAccessible(true); Object go = ov.get(fl0);
        java.lang.reflect.Field sf = go.getClass().getDeclaredField("shownFor"); sf.setAccessible(true); java.lang.reflect.Field op = go.getClass().getDeclaredField("open"); op.setAccessible(true);
        log.println("OVERSTATE shownFor " + sf.get(go) + " open " + op.get(go) + " headless " + GraphicsEnvironment.isHeadless());
        if (op.get(go) == null || !((Window) op.get(go)).isVisible()) { java.lang.reflect.Method so = fl0.getClass().getDeclaredMethod("showOver"); so.setAccessible(true); SwingUtilities.invokeAndWait(() -> { try { so.invoke(fl0); } catch (Exception e) { e.printStackTrace(log); } }); log.println("OVERSTATE after showOver open " + op.get(go)); }
      } catch (Exception e) { e.printStackTrace(log); }
      Thread.sleep(9000); idle();   // core GameOver reads the scenario's page (8 s at most) before the Log result button settles
      SwingUtilities.invokeAndWait(() -> { for (Window tw : Window.getWindows()) log.println("WINDOW " + tw.getClass().getSimpleName() + " " + (tw instanceof Dialog ? ((Dialog) tw).getTitle() : "") + " visible " + tw.isVisible()); });
      SwingUtilities.invokeAndWait(() -> { for (Window tw : Window.getWindows()) if (tw instanceof JDialog && tw.isVisible() && !String.valueOf(((JDialog) tw).getTitle()).contains("username")) {
        String t = String.valueOf(((JDialog) tw).getTitle()); List<String> bs = new ArrayList<>();
        for (Component c : allComponents(((JDialog) tw).getContentPane())) if (c instanceof AbstractButton && c.isShowing()) bs.add(((AbstractButton) c).getText() + (c.isEnabled() ? "" : " (greyed)") + (((JComponent) c).getToolTipText() == null ? "" : " tip=" + ((JComponent) c).getToolTipText()));
        log.println("OVERWINDOW " + t + " buttons " + bs);
        BufferedImage im = new BufferedImage(tw.getWidth(), tw.getHeight(), BufferedImage.TYPE_INT_RGB); Graphics2D g2 = im.createGraphics(); ((JDialog) tw).getContentPane().paint(g2); g2.dispose();
        try { ImageIO.write(im, "png", new File(out + "/game_over.png")); } catch (Exception e) { } } });
      // a finished game's log holds no player's Vassal password (core RosterScrub; Fable's Medieval review, 29 Dec 2026):
      // a seat is taken now, so the log's roster gets a line carrying this player's password, which must not stay
      try {
        java.lang.reflect.Method cs = CCAUEModule.class.getDeclaredMethod("claimSide", String.class, boolean.class); cs.setAccessible(true);
        SwingUtilities.invokeAndWait(() -> { try { cs.invoke(m, ccaue.ui.ScenarioBrowser.BOTTOM, false); } catch (Exception e) { e.printStackTrace(log); } });
        idle();
        java.lang.reflect.Field cf = Class.forName("ccaue.vassal.AutoLog").getDeclaredField("current"); cf.setAccessible(true);
        SwingUtilities.invokeAndWait(() -> { try { java.lang.reflect.Method fl = Class.forName("ccaue.vassal.AutoLog").getDeclaredMethod("flush"); fl.setAccessible(true); fl.invoke(null); } catch (Exception e) { throw new RuntimeException(e); } });
        Thread.sleep(500);
        java.io.File f = (java.io.File) cf.get(null);
        String pw = GameModule.getUserId();
        String st = f != null && f.exists() ? savedText(f) : "";
        boolean has = st.contains(pw), roster = st.contains("PLAYER\t");
        java.io.File bt = f == null ? null : ccue.vassal.LogNames.beside(f, " battle.txt");
        log.println("GAMEFILES battle log " + (bt != null && bt.isFile() && bt.length() > 0 ? bt.length() + " bytes OK" : "missing FAIL"));
        log.println("SCRUB finished log " + (f == null ? "missing" : f.getName()) + ": roster line " + (roster ? "there" : "missing FAIL") + ", password " + (has ? "still there FAIL" : "gone OK"));
      } catch (Exception e) { e.printStackTrace(log); }
      try {
        java.lang.reflect.Field ff = CCAUEModule.class.getDeclaredField("flow"); ff.setAccessible(true); Object flow = ff.get(m);
        Class<?> fc = flow.getClass();
        java.lang.reflect.Method rs = fc.getDeclaredMethod("restart", boolean.class, boolean.class); rs.setAccessible(true);
        String first = m.game().encodedHistory().get(0);
        SwingUtilities.invokeAndWait(() -> { try { rs.invoke(flow, true, true); } catch (Exception e) { e.printStackTrace(log); } });
        Thread.sleep(2500); idle();
        log.println("OVERTEST swap: new game " + !m.game().encodedHistory().isEmpty() + " history " + m.game().historySize() + " options " + m.game().options() + " different " + (m.game().historySize() == 0 || !m.game().encodedHistory().get(0).equals(first)));
        snap(gm, out + "/7_return_game.png");
      } catch (Exception e) { e.printStackTrace(log); }
    }
    if (Boolean.getBoolean("trackShot")) {   // the Victory Banner track of the side with more banners
      SwingUtilities.invokeAndWait(() -> { try {
        ccaue.ui.GamePanel gp = null; for (Component c : allComponents(gm.getPlayerWindow())) if (c instanceof ccaue.ui.GamePanel) gp = (ccaue.ui.GamePanel) c;
        Side sd = m.game().banners(Side.TOP) >= m.game().banners(Side.BOTTOM) ? Side.TOP : Side.BOTTOM;
        Class<?> bt = Class.forName("ccaue.ui.BannerTrack"); java.lang.reflect.Method t = bt.getDeclaredMethod("toggle", Component.class, ccaue.ui.GamePanel.class, Side.class); t.setAccessible(true);
        t.invoke(null, null, gp, sd);
        log.println("TRACK " + sd + " banners " + m.game().banners(sd) + " log " + m.game().bannerLog(sd).size() + " info " + m.game().bannerInfo(sd).size());
      } catch (Exception e) { e.printStackTrace(log); } });
      Thread.sleep(800); idle();
      SwingUtilities.invokeAndWait(() -> { for (Window tw : Window.getWindows()) if (tw instanceof JDialog && tw.isVisible() && ((JDialog) tw).getTitle().contains("Victory Banners")) {
        BufferedImage im = new BufferedImage(tw.getWidth(), tw.getHeight(), BufferedImage.TYPE_INT_RGB); Graphics2D g2 = im.createGraphics(); ((JDialog) tw).getContentPane().paint(g2); g2.dispose();
        try { ImageIO.write(im, "png", new File(out + "/track.png")); } catch (Exception e) { } } });
    }
    if (Boolean.getBoolean("classicShot")) {   // the Classic Vassal toolbar (ccaue.vassal.ClassicToolbar): its buttons, the card manifest, a roll under the rules
      SwingUtilities.invokeAndWait(() -> { try {
        int n = 0; for (Component c : gm.getToolBar().getComponents()) if (c instanceof JButton && c.isVisible() && ((JButton) c).getToolTipText() != null) n++;
        Class<?> ct = Class.forName("ccaue.vassal.ClassicToolbar"); java.lang.reflect.Field mf = ct.getDeclaredField("made"); mf.setAccessible(true);
        log.println("CLASSIC toolbar buttons " + ((java.util.List<?>) mf.get(null)).size() + " visible tipped " + n);
        java.lang.reflect.Field otf = VASSAL.preferences.PrefsEditor.class.getDeclaredField("optionsTab"); otf.setAccessible(true);
        JTabbedPane tabs = (JTabbedPane) otf.get(gm.getPrefs().getEditor());
        for (int i = 0; i < tabs.getTabCount(); i++) if (tabs.getTitleAt(i).contains("Ultimate")) {
          Component tc = tabs.getComponentAt(i); List<String> names = new ArrayList<>();
          for (Component x : allComponents((Container) tc)) if (x instanceof JLabel && ((JLabel) x).getText() != null && !((JLabel) x).getText().isEmpty()) names.add(((JLabel) x).getText()); else if (x instanceof JCheckBox) names.add(((JCheckBox) x).getText());
          log.println("CLASSIC settings tab " + names.size() + ": " + names);
          tc.setSize(700, Math.max(200, tc.getPreferredSize().height)); layoutAll((Container) tc);
          BufferedImage im = new BufferedImage(700, tc.getHeight(), BufferedImage.TYPE_INT_RGB); Graphics2D g2 = im.createGraphics(); g2.setColor(Color.WHITE); g2.fillRect(0, 0, 700, tc.getHeight()); tc.paint(g2); g2.dispose();
          ImageIO.write(im, "png", new File(out + "/classic_settings.png"));
        }
        ccaue.ui.GamePanel gp = null; for (Component c : allComponents(gm.getPlayerWindow())) if (c instanceof ccaue.ui.GamePanel && c.isShowing()) gp = (ccaue.ui.GamePanel) c;
        gp.classicManifest();
        int before = m.game().historySize(); gp.classicRoll(3);
        log.println("CLASSIC roll under the rules: steps " + before + "->" + m.game().historySize() + " canRoll " + gp.classicCanRoll());
      } catch (Exception e) { e.printStackTrace(log); } });
      Thread.sleep(1500); idle();
      SwingUtilities.invokeAndWait(() -> { for (Window tw : Window.getWindows()) if (tw instanceof JDialog && tw.isVisible() && ((JDialog) tw).getTitle().contains("manifest")) {
        BufferedImage im = new BufferedImage(tw.getWidth(), tw.getHeight(), BufferedImage.TYPE_INT_RGB); Graphics2D g2 = im.createGraphics(); ((JDialog) tw).getContentPane().paint(g2); g2.dispose();
        try { ImageIO.write(im, "png", new File(out + "/manifest.png")); } catch (Exception e) { } log.println("CLASSIC manifest shown"); } });
      snap(gm, out + "/classic_board.png");
      SwingUtilities.invokeAndWait(() -> { try {
        m.act(new ccaue.engine.Action(ccaue.engine.Action.Type.OVERRIDE, "MANUAL", "ALL", "1", "harness"));
      } catch (Exception e) { e.printStackTrace(log); } });
      Thread.sleep(600); idle();
      SwingUtilities.invokeAndWait(() -> { try {
        ccaue.ui.GamePanel gp = null; for (Component c : allComponents(gm.getPlayerWindow())) if (c instanceof ccaue.ui.GamePanel && c.isShowing()) gp = (ccaue.ui.GamePanel) c;
        int before = m.game().historySize(), rolls = m.game().rolls.size(); gp.classicRoll(4);
        log.println("CLASSIC roll in Manual: canRoll " + gp.classicCanRoll() + " steps " + before + "->" + m.game().historySize());
      } catch (Exception e) { e.printStackTrace(log); } });
      Thread.sleep(2500); idle(); snap(gm, out + "/classic_manual_roll.png");
    }
    if (Boolean.getBoolean("trayShot")) {   // the dice tray window (core DiceTrayWindow): opened from the battlefield's dice button
      SwingUtilities.invokeAndWait(() -> { try {
        ccaue.ui.GamePanel gp = null; for (Component c : allComponents(gm.getPlayerWindow())) if (c instanceof ccaue.ui.GamePanel && c.isShowing()) gp = (ccaue.ui.GamePanel) c;
        log.println("DICE TRAY panel showing " + (gp != null));
        java.lang.reflect.Field f = ccaue.ui.GamePanel.class.getDeclaredField("diceTray"); f.setAccessible(true);
        ccue.ui.DiceTrayWindow<?> dt = (ccue.ui.DiceTrayWindow<?>) f.get(gp); dt.toggle();
        log.println("DICE TRAY open " + dt.isOpen() + " rolls shown " + dt.shown().size() + " of " + m.game().rolls.size());
        JComponent tc = dt.content(); java.awt.Dimension ps = tc.getPreferredSize(); tc.setSize(ps); tc.doLayout();
        BufferedImage im = new BufferedImage(Math.max(1, ps.width), Math.max(1, ps.height), BufferedImage.TYPE_INT_RGB); Graphics2D g2 = im.createGraphics(); tc.paint(g2); g2.dispose();
        ImageIO.write(im, "png", new File(out + "/dicetray.png"));
      } catch (Exception e) { e.printStackTrace(log); } });
    }
    if (Boolean.getBoolean("offBoardShot")) {   // Rules OFF's palette (core OffBoardPalette): the table in Manual, the palette, a piece dropped back
      SwingUtilities.invokeAndWait(() -> { try {
        m.act(new ccaue.engine.Action(ccaue.engine.Action.Type.OVERRIDE, "MANUAL", "ALL", "1", "harness"));
      } catch (Exception e) { e.printStackTrace(log); } });
      Thread.sleep(600); idle();
      SwingUtilities.invokeAndWait(() -> { try {
        ccaue.ui.BoardCanvas bc = null; for (Component c : allComponents(gm.getPlayerWindow())) if (c instanceof ccaue.ui.BoardCanvas && c.isShowing()) bc = (ccaue.ui.BoardCanvas) c;
        java.lang.reflect.Field f = ccaue.ui.BoardCanvas.class.getDeclaredField("offBoard"); f.setAccessible(true);
        ccue.ui.OffBoardPalette pal = (ccue.ui.OffBoardPalette) f.get(bc);
        JPanel pc = pal.content(); pc.setBackground(new Color(0x2b, 0x30, 0x2a)); pc.setOpaque(true); java.awt.Dimension ps = pc.getPreferredSize(); ps.width = Math.max(ps.width, 380); pc.setSize(ps); pc.validate(); layoutAll(pc);
        BufferedImage im = new BufferedImage(ps.width, Math.max(1, ps.height), BufferedImage.TYPE_INT_RGB); Graphics2D g2 = im.createGraphics(); pc.paint(g2); g2.dispose();
        ImageIO.write(im, "png", new File(out + "/offboard.png"));
        Game g = m.game(); Piece gone = null; for (Piece p : g.pieces()) if (p.gone && !p.isLeader()) { gone = p; break; }
        log.println("OFFBOARD manual " + g.anyManual() + " gone " + (gone == null ? "none" : gone.id));
        if (gone != null) {
          java.lang.reflect.Method hexAt = ccaue.ui.BoardCanvas.class.getDeclaredMethod("hexAt", Point.class); hexAt.setAccessible(true);
          java.lang.reflect.Method drop = ccaue.ui.BoardCanvas.class.getDeclaredMethod("offBoardDrop", String.class, Point.class); drop.setAccessible(true);
          Point at = null;
          for (int y = 40; y < bc.getHeight() - 40 && at == null; y += 9) for (int x = 40; x < bc.getWidth() - 40 && at == null; x += 9) {
            Object hx = hexAt.invoke(bc, new Point(x, y)); if (hx != null && g.board.onBoard((ccaue.engine.Board.Hex) hx) && g.unitAt((ccaue.engine.Board.Hex) hx) == null && g.leaderAt((ccaue.engine.Board.Hex) hx) == null && !g.board.impassable((ccaue.engine.Board.Hex) hx)) at = new Point(x, y);
          }
          int before = g.historySize();
          Object ok = drop.invoke(bc, "ccaue-offboard:" + gone.id, at);
          Piece back = m.game().piece(gone.id);
          log.println("OFFBOARD drop " + ok + " back " + !back.gone + " at " + back.hex + " blocks " + back.blocks + " steps " + before + "->" + m.game().historySize());
        }
      } catch (Exception e) { e.printStackTrace(log); } });
      Thread.sleep(800); idle(); snap(gm, out + "/offboard_board.png");
    }
    if (Boolean.getBoolean("changedShot")) {   // What I've changed (core ChangedSettings): one display tick changed, then the window
      SwingUtilities.invokeAndWait(() -> { try {
        gm.getPrefs().setValue("ccaue.HEX_COORDS", Boolean.TRUE);
        ccaue.ui.GamePanel.changedSettings.run();
      } catch (Exception e) { e.printStackTrace(log); } });
      Thread.sleep(800);
      SwingUtilities.invokeAndWait(() -> { for (Window tw : Window.getWindows()) if (tw instanceof JDialog && tw.isVisible() && ((JDialog) tw).getTitle().equals(ccaue.ui.I18n.t("ui.changed.title"))) {
        log.println("CHANGED window " + tw.getSize() + " " + texts(((JDialog) tw).getContentPane()));
        BufferedImage im = new BufferedImage(tw.getWidth(), tw.getHeight(), BufferedImage.TYPE_INT_RGB); Graphics2D g2 = im.createGraphics(); ((JDialog) tw).getContentPane().paint(g2); g2.dispose();
        try { ImageIO.write(im, "png", new File(out + "/changed.png")); } catch (Exception e) { }
        gm.getPrefs().setValue("ccaue.HEX_COORDS", Boolean.FALSE); tw.dispose(); } });
    }
    if (Boolean.getBoolean("report")) reportTest(gm, out);
    if (Boolean.getBoolean("bugTest")) bugTest(gm);
    if (Boolean.getBoolean("film")) filmTest(m, out);
    if (Boolean.getBoolean("windows")) windowsTest(gm, m, out);
    if (Boolean.getBoolean("pointer")) pointerTest(gm, m, out);
    List<String> before = m.game().encodedHistory(); List<String> logBefore = new ArrayList<>(m.game().log());
    if (vsComputer) log.println("COMPUTER played " + computerSteps + " actions in " + waited + " turns of play");
    log.println("PLAYED " + done + " actions; history " + before.size() + "; turn " + m.game().turnLabel() + "; banners "
        + m.game().banners(Side.TOP) + "-" + m.game().banners(Side.BOTTOM) + "; phase " + m.game().phase());
    File save = new File(out + "/" + code + "_test.vsav");
    final List<String>[] atSave = new List[] { before }; final List<String>[] logAtSave = new List[] { logBefore };
    SwingUtilities.invokeAndWait(() -> { try {
      atSave[0] = m.game().encodedHistory(); logAtSave[0] = new ArrayList<>(m.game().log());   // a computer seat may have moved since
      gm.getGameState().saveGame(save); } catch (Exception e) { e.printStackTrace(log); } });
    before = atSave[0]; logBefore = logAtSave[0];
    log.println("SAVED " + save.length() + " bytes");
    SwingUtilities.invokeAndWait(() -> gm.getGameState().setup(false));
    idle();
    log.println("CLOSED: game is " + (m.game() == null ? "null" : "still present"));
    SwingUtilities.invokeAndWait(() -> gm.getGameState().loadGameInForeground(save));
    idle(); Thread.sleep(1500); idle();
    List<String> after = m.game() == null ? null : m.game().encodedHistory();
    boolean same = before.equals(after), logSame = m.game() != null && logBefore.equals(m.game().log());
    if (vsComputer && after != null && after.size() >= before.size()) {   // the computer may already have moved again after the reload
      same = after.subList(0, before.size()).equals(before);
      List<String> la = m.game().log(); logSame = la.size() >= logBefore.size() && la.subList(0, logBefore.size()).equals(logBefore);
      log.println("RELOAD: computer moved " + (after.size() - before.size()) + " more after the reload (compared the saved part)");
    }
    log.println("RELOADED history " + (after == null ? "null" : after.size()) + " equal=" + same + " logEqual=" + logSame);
    try { java.lang.reflect.Field sf = CCAUEModule.class.getDeclaredField("seatNames"); sf.setAccessible(true); log.println("SEATS after reload " + sf.get(m)); } catch (Exception e) { log.println("SEATS ? " + e); }
    if (Boolean.getBoolean("seatTest")) {   // the seat record offline: a seat taken by another name, opened here (standards, "Seat record")
      try {
        java.lang.reflect.Field sf = CCAUEModule.class.getDeclaredField("seatNames"); sf.setAccessible(true);
        SwingUtilities.invokeAndWait(() -> { try { @SuppressWarnings("unchecked") Map<String, String> sn = (Map<String, String>) sf.get(m); sn.clear(); sn.put(VASSAL.build.module.PlayerRoster.getMySide(), "Someone Else");
          java.lang.reflect.Method so = CCAUEModule.class.getDeclaredMethod("seatOwnerSoon"); so.setAccessible(true); so.invoke(m); } catch (Exception e) { e.printStackTrace(log); } });
        Thread.sleep(4000); idle();
        log.println("SEATTEST after Yes " + sf.get(m) + " canAct " + m.canAct(Side.BOTTOM));
      } catch (Exception e) { e.printStackTrace(log); }
    }
    log.println("AUTOLOG file " + System.getProperty("user.home") + " " + java.util.Arrays.toString(new File(System.getProperty("user.home"), "Documents/C&C Ultimate Edition for Vassal/Ancients").list()));
    snap(gm, out + "/6_reloaded.png");
    int playOn = Integer.getInteger("playAfter", 0);   // results recording: play on after the reload (a new log resumes the timeline)
    for (int i = 0; i < playOn && m.game() != null && m.game().phase() != Game.Phase.OVER; i++) {
      SwingUtilities.invokeAndWait(() -> { Action act = rp.choose(m.game()); try { m.act(act); } catch (IllegalArgumentException e) { } });
    }
    if (playOn > 0) { idle(); Thread.sleep(1500); idle(); log.println("PLAYED ON to history " + m.game().historySize()); }
    File tdir = new File(System.getProperty("user.home"), "Documents/C&C Ultimate Edition for Vassal/Ancients");
    List<String> tf = new ArrayList<>(); listFiles(tdir, tf);
    for (String x : tf) if (x.endsWith("bytes)") && (x.contains(".times") || x.contains(".seats"))) log.println("TIMELINE FILE " + x);
    File logs = new File(System.getProperty("user.home"), "Documents/C&C Ultimate Edition for Vassal/Ancients");
    List<String> lf = new ArrayList<>(); listFiles(logs, lf);
    log.println("AUTO LOGS " + lf);
    log.println(same && logSame ? "RESULT OK" : "RESULT MISMATCH");
    log.println("DONE");
    Runtime.getRuntime().halt(0);
  }
  /** Mark's report (4 Nov): an Army troop card played as Roman, then no unit could be ordered. Plays one and clicks units. */
  static void armyTest(CCAUEModule m, GameModule gm, String out) throws Exception {
    if (System.getProperty("switchTo") != null) {   // as Mark: set out as Top, then change to Bottom
      SwingUtilities.invokeAndWait(() -> { try {
        java.lang.reflect.Method c = CCAUEModule.class.getDeclaredMethod("claimSide", String.class); c.setAccessible(true); c.invoke(m, System.getProperty("switchTo"));
        java.lang.reflect.Field pf = CCAUEModule.class.getDeclaredField("panel"); pf.setAccessible(true); Object panel = pf.get(m);
        Object b = panel.getClass().getMethod("board").invoke(panel); b.getClass().getMethod("setFlipped", boolean.class).invoke(b, false);
        panel.getClass().getMethod("refresh").invoke(panel);
      } catch (Exception e) { e.printStackTrace(log); } });
      idle();
    }
    Game g = m.game(); Decision d = g.decision();
    Card troop = null; for (Card c : d.cards) if (c.group == Card.Group.TROOP && g.epic.plays(g, c).contains("A")) troop = c;
    if (troop == null && Boolean.getBoolean("forceLight")) { troop = Card.ORDER_LIGHT; java.lang.reflect.Field hf = Game.class.getDeclaredField("hands"); hf.setAccessible(true); ((java.util.Map<Side, List<Card>>) hf.get(g)).get(d.side).set(0, Card.ORDER_LIGHT); }
    log.println("ARMY TEST hand " + g.hand(d.side) + " troop " + troop + " mySide seats " + m.seats(d.side));
    if (troop == null) return;
    final Card tc = troop;
    SwingUtilities.invokeAndWait(() -> m.act(new Action(Action.Type.PLAY_CARD, tc.name(), "A")));
    idle();
    log.println("AFTER PLAY " + m.game().decision());
    java.lang.reflect.Field pf = CCAUEModule.class.getDeclaredField("panel"); pf.setAccessible(true);
    Object panel = pf.get(m);
    Object board = panel.getClass().getMethod("board").invoke(panel);
    java.lang.reflect.Method click = board.getClass().getDeclaredMethod("click", Board.Hex.class, java.awt.event.MouseEvent.class); click.setAccessible(true);
    java.lang.reflect.Method centre = board.getClass().getDeclaredMethod("centre", Board.Hex.class); centre.setAccessible(true);
    java.lang.reflect.Method lv = board.getClass().getDeclaredMethod("layoutView"); lv.setAccessible(true);
    for (int i = 0; i < 3 && i < m.game().decision().pieces.size(); i++) {
      Piece p = m.game().piece(m.game().decision().pieces.get(i));
      final Piece fp = p; int h0 = m.game().historySize();
      SwingUtilities.invokeAndWait(() -> { try {
        lv.invoke(board);
        java.awt.geom.Point2D c = (java.awt.geom.Point2D) centre.invoke(board, fp.hex);
        java.lang.reflect.Field sf = board.getClass().getDeclaredField("scale"); sf.setAccessible(true); java.lang.reflect.Field ox = board.getClass().getDeclaredField("ox"); ox.setAccessible(true); java.lang.reflect.Field oy = board.getClass().getDeclaredField("oy"); oy.setAccessible(true);
        int x = (int) Math.round(ox.getDouble(board) + c.getX() * sf.getDouble(board)), y = (int) Math.round(oy.getDouble(board) + c.getY() * sf.getDouble(board));
        click.invoke(board, fp.hex, new java.awt.event.MouseEvent((java.awt.Component) board, java.awt.event.MouseEvent.MOUSE_RELEASED, System.currentTimeMillis(), 0, x, y, 1, false, java.awt.event.MouseEvent.BUTTON1));
      } catch (Exception e) { e.printStackTrace(log); } });
      idle();
      log.println("CLICK " + fp.kind + "@" + fp.hex + " history " + h0 + "->" + m.game().historySize() + " ordered " + m.game().piece(fp.id).ordered);
    }
    snap(gm, out + "/army_order.png");
  }
  /** Help › Report an issue…: the dialog (no GitHub button, no Add…), then a report sent to a stand-in relay: its zip (log, save, debug details) and picture (core v0.93.0). */
  /** -DbugTest: an error in the module's code reports itself through the relay (a local stand-in here), once for each
   *  place, with no dialog; the chat names the issue; the files sent carry no password. */
  static void bugTest(GameModule gm) throws Exception {
    List<String> got = java.util.Collections.synchronizedList(new ArrayList<>());
    com.sun.net.httpserver.HttpServer hs = com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("127.0.0.1", 0), 0);
    hs.createContext("/", ex -> {
      byte[] body = ex.getRequestBody().readAllBytes(); String path = ex.getRequestURI().getPath();
      got.add(ex.getRequestMethod() + " " + path + " " + body.length);
      if (path.endsWith(".zip")) { try (java.util.zip.ZipInputStream z = new java.util.zip.ZipInputStream(new java.io.ByteArrayInputStream(body))) {
        for (java.util.zip.ZipEntry e; (e = z.getNextEntry()) != null; ) { byte[] b = z.readAllBytes(); String n = e.getName();
          String t = n.endsWith(".vlog") || n.endsWith(".vsav") ? ccue.vlog.SavedGame.text(zipOf("savedGame", n, b)) : new String(b, java.nio.charset.StandardCharsets.UTF_8);
          got.add("ZIP " + n + " password=" + t.contains(GameModule.getUserId())); } } catch (Exception x) { got.add("ZIPFAIL " + x); } }
      if (path.equals("/reports") && new String(body, java.nio.charset.StandardCharsets.UTF_8).contains(GameModule.getUserId())) got.add("PASSWORD IN FIELDS");
      String ans = path.equals("/reports") ? "{\"reportId\":\"r1\",\"uploadToken\":\"t1\"}" : path.endsWith("/submit") ? "{\"issue\":99,\"url\":\"https://example.invalid/99\"}" : "{}";
      byte[] a = ans.getBytes(); ex.sendResponseHeaders(200, a.length); ex.getResponseBody().write(a); ex.close();
    });
    hs.start(); System.setProperty("ccue.reportRelay", "http://127.0.0.1:" + hs.getAddress().getPort());
    String was = System.getProperty("ccaue.testReports"); System.clearProperty("ccaue.testReports");
    for (int i = 0; i < 2; i++) {   // the same fault twice: one report
      IllegalStateException e = new IllegalStateException("harness bug test");
      e.setStackTrace(new StackTraceElement[] { new StackTraceElement("ccaue.ui.BoardCanvas", "paintComponent", "BoardCanvas.java", 1) });
      SwingUtilities.invokeAndWait(() -> VASSAL.tools.ErrorDialog.bug(e));
      Thread.sleep(4000);
    }
    if (was != null) System.setProperty("ccaue.testReports", was);
    boolean dialog = false; for (Window w : Window.getWindows()) if (w instanceof javax.swing.JDialog && w.isShowing() && !((javax.swing.JDialog) w).getTitle().contains("username")) { dialog = true; log.println("BUGTEST dialog " + ((javax.swing.JDialog) w).getTitle()); }
    long posts = got.stream().filter(x -> x.startsWith("POST /reports ")).count();
    log.println("BUGTEST relay " + got);
    log.println("BUGTEST " + (posts == 1 && !dialog && got.stream().noneMatch(x -> x.contains("password=true") || x.startsWith("PASSWORD")) ? "OK" : "FAIL") + " posts=" + posts + " dialog=" + dialog);
    hs.stop(0);
  }
  /** A zip holding one entry (a game file sent loose inside the report's zip). */
  static byte[] zipOf(String entry, String name, byte[] b) throws java.io.IOException {
    if (b.length > 1 && b[0] == 'P' && b[1] == 'K') return b;
    java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream();
    try (java.util.zip.ZipOutputStream z = new java.util.zip.ZipOutputStream(o)) { z.putNextEntry(new java.util.zip.ZipEntry(entry)); z.write(b); z.closeEntry(); }
    return o.toByteArray();
  }
  /** -DmarkVlog=file -Dupto=n -Dextra=a;b -Dpick=label: a player's game loaded into the real module (its computer seat
   *  as the log's options say), extra actions applied, a button pressed; every error and the decisions after are logged. */
  static void markVlog(CCAUEModule m, GameModule gm, String out) throws Exception {
    VASSAL.tools.ErrorDialog.addBugHandler(new VASSAL.tools.bug.BugHandler() {
      public boolean accept(Throwable t) { return true; }
      public void handle(Throwable t) { log.println("BUG " + t); t.printStackTrace(log); } });
    Thread.setDefaultUncaughtExceptionHandler((t, e) -> { log.println("UNCAUGHT " + e); e.printStackTrace(log); });
    String t = ccue.vlog.SavedGame.text(ccue.vassal.RosterScrub.strip(java.nio.file.Files.readAllBytes(new File(System.getProperty("markVlog")).toPath())));
    List<String> hist = new ArrayList<>();
    for (String s : t.split("\u001b")) { s = s.replace("\\\n", "").replaceAll("\\\\$", ""); if (s.startsWith("LOG")) s = s.substring(3).replaceFirst("^\\s+", "");
      if (s.startsWith("CCAUES\t")) { String[] p = s.substring(7).split("\t", 2); hist = new ArrayList<>(Arrays.asList(p[1].trim().split("\u0001"))); }
      else if (s.startsWith("CCAUEA\t")) { String[] p = s.substring(7).split("\t", 2); hist.add(p[1].trim()); } }
    List<String> h = new ArrayList<>(hist.subList(0, Integer.getInteger("upto", hist.size())));
    String ex = System.getProperty("extra"); if (ex != null) h.addAll(Arrays.asList(ex.split(";")));
    final List<String> fh = h;
    SwingUtilities.invokeAndWait(() -> { try { java.lang.reflect.Method l = CCAUEModule.class.getDeclaredMethod("loadState", String.class, List.class); l.setAccessible(true); l.invoke(m, System.getProperty("scen"), fh); } catch (Exception e) { e.printStackTrace(log); } });
    idle(); Thread.sleep(1500); idle();
    log.println("MARK loaded " + m.game().historySize() + " decision " + m.game().decision());
    snap(gm, out + "/mark_1.png");
    String pick = System.getProperty("pick");
    for (int round = 0; round < 3 && pick != null; round++) {
      SwingUtilities.invokeAndWait(() -> { for (javax.swing.AbstractButton b : buttons(gm.getPlayerWindow())) if (b.isShowing() && b.getText() != null && b.getText().startsWith(pick)) { log.println("MARK click " + b.getText()); b.doClick(); return; } log.println("MARK no button " + pick); });
      for (int i = 0; i < 20; i++) { Thread.sleep(500); idle(); }
      log.println("MARK after " + round + ": history " + m.game().historySize() + " decision " + m.game().decision());
      List<String> lg = new ArrayList<>(); for (Object o : m.game().logMsgs()) lg.add(ccaue.ui.I18n.r(m.game(), (ccue.engine.Msg) o));
      for (String l : lg.subList(Math.max(0, lg.size() - 6), lg.size())) log.println("   " + l);
      snap(gm, out + "/mark_" + (round + 2) + ".png");
    }
  }
  static List<javax.swing.AbstractButton> buttons(Container c) {
    List<javax.swing.AbstractButton> r = new ArrayList<>();
    for (Component x : c.getComponents()) { if (x instanceof javax.swing.AbstractButton) r.add((javax.swing.AbstractButton) x); if (x instanceof Container) r.addAll(buttons((Container) x)); }
    return r;
  }
  static void reportTest(GameModule gm, String out) throws Exception {
    Class<?> br = Class.forName("ccaue.vassal.BugReports"), ir = Class.forName("ccue.vassal.IssueReporter");
    java.lang.reflect.Field hf = br.getDeclaredField("HOST"); hf.setAccessible(true); Object host = hf.get(null);
    java.lang.reflect.Field ls = VASSAL.build.module.GameState.class.getDeclaredField("lastSave"); ls.setAccessible(true);
    Object lastBefore = ls.get(gm.getGameState());
    java.lang.reflect.Method rm = br.getDeclaredMethod("reportManually"); rm.setAccessible(true);
    // Vassal's own "Set your username and password" (a fresh harness home has none) would sit over the report window
    SwingUtilities.invokeAndWait(() -> { for (Window w : Window.getWindows()) if (w.isShowing() && w.getClass().getSimpleName().equals("UsernameAndPasswordDialog")) w.dispose(); });
    new Thread(() -> SwingUtilities.invokeLater(() -> { try { rm.invoke(null); } catch (Exception e) { e.printStackTrace(log); } })).start();
    Window dlg = null;   // the window opens once its files are ready (a few seconds)
    for (long end = System.currentTimeMillis() + 20000; dlg == null && System.currentTimeMillis() < end; ) {
      Thread.sleep(250);
      for (Window w : Window.getWindows()) if (w instanceof javax.swing.JDialog && w.isShowing() && "Report an issue".equals(((javax.swing.JDialog) w).getTitle())) dlg = w;
    }
    log.println("REPORT DIALOG " + (dlg == null ? "not shown" : ((javax.swing.JDialog) dlg).getTitle() + " " + dlg.getWidth() + "x" + dlg.getHeight()));
    if (dlg != null) {
      BufferedImage im = new BufferedImage(dlg.getWidth(), dlg.getHeight(), BufferedImage.TYPE_INT_RGB);
      final Window d2 = dlg; SwingUtilities.invokeAndWait(() -> { Graphics2D g = im.createGraphics(); d2.paint(g); g.dispose(); });
      ImageIO.write(im, "png", new File(out + "/7_report_dialog.png"));
      List<JButton> rb = new ArrayList<>(); buttons(((javax.swing.JDialog) d2).getContentPane(), rb);
      StringBuilder rs = new StringBuilder(); for (JButton b : rb) rs.append("[").append(b.getText()).append("] ");
      log.println("REPORT BUTTONS " + rs + "; GitHub or Add… offered: " + rs.toString().matches("(?s).*(GitHub|Add…).*"));
      SwingUtilities.invokeAndWait(d2::dispose);
    }
    // a stand-in relay: the report goes there, as it would to the fairplay service
    List<String> sent = java.util.Collections.synchronizedList(new ArrayList<>());
    com.sun.net.httpserver.HttpServer relay = com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("127.0.0.1", 0), 0);
    relay.createContext("/", ex -> {
      byte[] body = ex.getRequestBody().readAllBytes(); String path = ex.getRequestURI().getPath(), reply; int port = ex.getLocalAddress().getPort();
      if (path.equals("/reports")) {
        java.util.regex.Matcher mm = java.util.regex.Pattern.compile("\"name\":\"([^\"]+)\"").matcher(new String(body, java.nio.charset.StandardCharsets.UTF_8));
        StringBuilder up = new StringBuilder();
        while (mm.find()) up.append(up.length() == 0 ? "" : ",").append("{\"name\":\"").append(mm.group(1)).append("\",\"url\":\"http://127.0.0.1:").append(port).append("/reports/r/files/").append(mm.group(1).replace(" ", "%20")).append("\"}");
        reply = "{\"reportId\":\"r\",\"uploadToken\":\"t\",\"uploads\":[" + up + "]}";
      } else { if (path.contains("/files/")) sent.add(path.substring(path.lastIndexOf('/') + 1).replace("%20", " ") + " " + body.length); reply = path.endsWith("/submit") ? "{\"issue\":1,\"url\":\"https://example.invalid/1\"}" : "{}"; }
      byte[] o = reply.getBytes(java.nio.charset.StandardCharsets.UTF_8); ex.sendResponseHeaders(path.equals("/reports") ? 201 : 200, o.length); ex.getResponseBody().write(o); ex.close();
    });
    relay.start(); String relayWas = System.getProperty("ccue.reportRelay");
    System.setProperty("ccue.reportRelay", "http://127.0.0.1:" + relay.getAddress().getPort());
    java.lang.reflect.Method snd = null; for (java.lang.reflect.Method mm : ir.getDeclaredMethods()) if (mm.getName().equals("send") && mm.getParameterCount() == 11) snd = mm;
    snd.setAccessible(true);
    java.lang.reflect.Method cap = ir.getDeclaredMethod("capture", Window.class); cap.setAccessible(true);
    java.lang.reflect.Method glog = host.getClass().getMethod("gameLog"); glog.setAccessible(true);
    final java.lang.reflect.Method fs = snd; final Runnable fell = () -> log.println("REPORT RELAY failed");
    SwingUtilities.invokeAndWait(() -> { try { fs.invoke(null, host, false, null, "harness", "", "Harness report", "", glog.invoke(host), true, cap.invoke(null, gm.getPlayerWindow()), fell); } catch (Exception e) { e.printStackTrace(log); } });
    for (int i = 0; i < 60 && sent.size() < 2; i++) Thread.sleep(250);
    log.println("REPORT RELAY files " + sent);
    relay.stop(0); if (relayWas == null) System.clearProperty("ccue.reportRelay"); else System.setProperty("ccue.reportRelay", relayWas);
    File rep = new File(System.getProperty("user.home"), "Documents/C&C Ultimate Edition for Vassal/Ancients/Reports");
    List<String> lf = new ArrayList<>(); listFiles(rep, lf); log.println("REPORT FILES " + lf);
    File[] dirs = rep.listFiles(); File last = dirs == null || dirs.length == 0 ? null : dirs[dirs.length - 1];
    if (last != null) for (File f : last.listFiles()) if (f.getName().endsWith(".zip")) {
      try (java.util.zip.ZipFile z = new java.util.zip.ZipFile(f)) {
        List<String> names = new ArrayList<>(); z.stream().forEach(e -> names.add(e.getName() + " " + e.getSize()));
        log.println("ZIP " + f.getName() + " " + names);
        java.util.zip.ZipEntry ve = z.stream().filter(e -> e.getName().endsWith(".vsav")).findFirst().orElse(null);
        if (ve != null) {
          File tmp = new File(out, "from_report.vsav"); java.nio.file.Files.copy(z.getInputStream(ve), tmp.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
          VASSAL.command.Command c = gm.getGameState().decodeSavedGame(tmp);
          log.println("REPORT VSAV decodes: " + (c != null) + "; game still marked unsaved as before: " + java.util.Objects.equals(lastBefore, ls.get(gm.getGameState())));
        }
      }
    }
  }
  static void listFiles(File d, List<String> out) { File[] k = d.listFiles(); if (k == null) return; for (File f : k) { if (f.isDirectory()) listFiles(f, out); else out.add(d.getName() + "/" + f.getName() + " (" + f.length() + " bytes)"); } }
  static boolean browserShown(GameModule gm) { final boolean[] b = { false }; try { SwingUtilities.invokeAndWait(() -> b[0] = find(gm.getPlayerWindow(), "ScenarioBrowser")); } catch (Exception e) { } return b[0]; }
  static boolean find(Container c, String cls) { for (Component k : c.getComponents()) { if (k.getClass().getSimpleName().equals(cls) && k.isShowing()) return true; if (k instanceof Container && find((Container) k, cls)) return true; } return false; }
  static void idle() throws Exception { for (int i = 0; i < 6; i++) { SwingUtilities.invokeAndWait(() -> { }); Thread.sleep(150); } }
  static void layoutAll(Container c) { c.doLayout(); for (Component k : c.getComponents()) if (k instanceof Container) layoutAll((Container) k); }
  /** A dialog with this title, as shown now. */
  static void dialogShot(String f, String title) throws Exception {
    SwingUtilities.invokeAndWait(() -> { for (Window w : Window.getWindows()) if (w instanceof JDialog && w.isShowing() && String.valueOf(((JDialog) w).getTitle()).startsWith(title)) { try {
      BufferedImage im = new BufferedImage(w.getWidth(), w.getHeight(), BufferedImage.TYPE_INT_RGB); Graphics2D g2 = im.createGraphics(); w.paint(g2); g2.dispose();
      ImageIO.write(im, "png", new File(f)); log.println("DIALOG SHOT " + title + " " + w.getSize()); } catch (Exception e) { e.printStackTrace(log); } } });
  }
  static void snap(GameModule gm, String f) throws Exception {
    SwingUtilities.invokeAndWait(() -> {
      try {
        JFrame w = gm.getPlayerWindow(); w.validate();
        BufferedImage im = new BufferedImage(w.getWidth(), w.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = im.createGraphics(); w.getRootPane().paint(g); g.dispose();
        ImageIO.write(im, "png", new File(f));
      } catch (Exception e) { e.printStackTrace(log); }
    });
  }
  static void buttons(Container c, List<JButton> out) { for (Component k : c.getComponents()) { if (k instanceof JButton) out.add((JButton) k); if (k instanceof Container) buttons((Container) k, out); } }
  static String texts(Container c) { StringBuilder sb = new StringBuilder(); for (Component k : c.getComponents()) { if (k instanceof JLabel) sb.append(((JLabel) k).getText()).append(" | "); if (k instanceof Container) sb.append(texts((Container) k)); } return sb.toString(); }
  /** Answer VASSAL's dialogs (name, logs…) so the run never waits. */
  static volatile String keepTitle;
  static void killDialogs() {
    Thread t = new Thread(() -> {
      while (true) {
        try {
          Thread.sleep(300);
          for (Window w : Window.getWindows()) if (w instanceof JDialog && w.isVisible()) {
            JDialog d = (JDialog) w;
            if (Boolean.TRUE.equals(d.getRootPane().getClientProperty("ccaue.keep")) || Boolean.TRUE.equals(d.getRootPane().getClientProperty("ccue.keep"))) continue;
            if (keepTitle != null && java.util.Arrays.stream(keepTitle.split("\\|")).anyMatch(k -> String.valueOf(d.getTitle()).startsWith(k))) continue;   // a window under test (FrontCheck)   // the module's own windows (log, hand, video)
            List<JButton> bs = new ArrayList<>(); buttons(d.getContentPane(), bs);
            StringBuilder sb = new StringBuilder(); for (JButton b : bs) sb.append("[").append(b.getText()).append("] ");
            log.println("DIALOG: '" + d.getTitle() + "' " + sb + texts(d.getContentPane()));
            JButton pick = null;
            for (JButton b : bs) { String bt = String.valueOf(b.getText()); if (bt.matches("(?i)ok|finish|yes|close|continue")) { pick = b; break; } }
            final JButton p = pick;
            SwingUtilities.invokeLater(() -> { if (p != null) p.doClick(); else d.dispose(); });
            Thread.sleep(500);
          }
        } catch (Throwable e) { }
      }
    });
    t.setDaemon(true); t.start();
  }

  /** -Dfilm=true: Record video on for the last 30 steps, then Make the video, through the module's own path (a JVM of
   *  its own reading this .vmod); waits for the "ready" message and reports the video. */
  static void filmTest(CCAUEModule m, String out) throws Exception {
    final ccaue.ui.FilmRecorder[] fr = new ccaue.ui.FilmRecorder[1];
    SwingUtilities.invokeAndWait(() -> fr[0] = m.recorder());
    if (fr[0] == null) { log.println("FILM no recorder"); return; }
    int n = m.game().historySize();
    fr[0].start(Math.max(1, n - 30)); fr[0].stop(n);
    log.println("FILM recorder " + fr[0].spec(n) + " steps " + fr[0].steps(n) + " ffmpeg " + ccaue.ui.GameFilm.available());
    javax.swing.JMenuBar mb = VASSAL.build.GameModule.getGameModule().getPlayerWindow().getJMenuBar();
    for (int i = 0; mb != null && i < mb.getMenuCount(); i++) { javax.swing.JMenu jm = mb.getMenu(i); if (jm == null) continue;
      for (int k = 0; k < jm.getItemCount(); k++) { javax.swing.JMenuItem it = jm.getItem(k); if (it != null && it.getText() != null && it.getText().contains("video")) log.println("FILM MENU " + jm.getText() + " > " + it.getText()); } }
    SwingUtilities.invokeAndWait(m::makeVideo);
    long t0 = System.currentTimeMillis(); String seen = null;
    java.io.File vdir = new java.io.File(System.getProperty("user.home"), "Documents/C&C Ultimate Edition for Vassal/Ancients");
    while (System.currentTimeMillis() - t0 < 300000 && seen == null) {
      Thread.sleep(1000);
      try (java.util.stream.Stream<java.nio.file.Path> st = java.nio.file.Files.walk(vdir.toPath())) {   // the dialog may be answered by the dialog watcher first
        java.util.Optional<java.nio.file.Path> nv = st.filter(q -> q.toString().endsWith(".mp4") && q.toFile().lastModified() >= t0).findFirst();
        if (nv.isPresent()) { seen = "video file " + nv.get().getFileName(); break; }
      }
      for (java.awt.Window w : java.awt.Window.getWindows()) if (w.isShowing() && w instanceof javax.swing.JDialog) {
        String title = ((javax.swing.JDialog) w).getTitle();
        java.util.List<String> texts = new java.util.ArrayList<>(); collectTexts(w, texts);
        String all = String.join(" | ", texts);
        if (all.contains("ready") || all.contains("could not")) { seen = title + ": " + all; ((javax.swing.JDialog) w).dispose(); }
      }
    }
    log.println("FILM " + (seen == null ? "TIMEOUT" : seen));
    java.io.File vids = new java.io.File(System.getProperty("user.home"), "Documents/C&C Ultimate Edition for Vassal/Ancients");
    java.nio.file.Files.walk(vids.toPath()).filter(p -> p.toString().contains("/Videos/")).forEach(p -> log.println("FILM FILE " + p + " " + p.toFile().length()));
  }
  static void collectTexts(java.awt.Container c, java.util.List<String> out) {
    for (java.awt.Component k : c.getComponents()) {
      if (k instanceof javax.swing.JLabel) out.add(((javax.swing.JLabel) k).getText());
      else if (k instanceof javax.swing.JTextArea) out.add(((javax.swing.JTextArea) k).getText());
      else if (k instanceof javax.swing.text.JTextComponent) out.add(((javax.swing.text.JTextComponent) k).getText());
      if (k instanceof java.awt.Container) collectTexts((java.awt.Container) k, out);
    }
  }

  /** -Dwindows=true: the battle log out into its window (the battlefield then takes the width), the hand into its own,
   *  screenshots, then both back. The places are kept per computer, so they are reset at the end. */
  static void windowsTest(GameModule gm, CCAUEModule m, String out) throws Exception {
    java.lang.reflect.Field pf = CCAUEModule.class.getDeclaredField("panel"); pf.setAccessible(true);
    ccaue.ui.GamePanel p = (ccaue.ui.GamePanel) pf.get(m);
    java.lang.reflect.Method dl = ccaue.ui.GamePanel.class.getDeclaredMethod("detachLog"); dl.setAccessible(true);
    java.lang.reflect.Method dh = ccaue.ui.GamePanel.class.getDeclaredMethod("detachHand"); dh.setAccessible(true);
    SwingUtilities.invokeAndWait(() -> { try { dl.invoke(p); } catch (Exception e) { e.printStackTrace(log); } });
    idle(); Thread.sleep(800); idle(); snap(gm, out + "/7_log_window.png");
    { java.lang.reflect.Field lw = ccaue.ui.GamePanel.class.getDeclaredField("logWindow"); lw.setAccessible(true); ccue.ui.LogWindow w = (ccue.ui.LogWindow) lw.get(p);
      java.lang.reflect.Field lb = ccaue.ui.GamePanel.class.getDeclaredField("logBox"); lb.setAccessible(true); javax.swing.JComponent box = (javax.swing.JComponent) lb.get(p);
      log.println("WINDOWS log out: board width " + p.board().getWidth() + " of " + p.getWidth() + "; logWin " + (p.logWin != null) + " core out " + w.out() + " showing " + (w.window() != null && w.window().isShowing()) + " log in window " + (javax.swing.SwingUtilities.getWindowAncestor(box) == w.window())); }
    SwingUtilities.invokeAndWait(() -> { try { dh.invoke(p); } catch (Exception e) { e.printStackTrace(log); } });
    idle(); Thread.sleep(800); idle(); snap(gm, out + "/8_hand_window.png");
    // the hand window at several sizes: the cards fitted both ways, as a centred block (CCN UE's window layout)
    int[][] sizes = { { 620, 190 }, { 1000, 330 }, { 420, 640 }, { 760, 520 }, { 300, 150 } };
    for (int[] sz : sizes) {
      SwingUtilities.invokeAndWait(() -> { if (p.handWin != null) p.handWin.setSize(sz[0], sz[1]); });
      idle(); Thread.sleep(300); idle();
      SwingUtilities.invokeAndWait(() -> {
        if (p.handWin == null) return;
        java.awt.Container cp = ((javax.swing.RootPaneContainer) p.handWin).getContentPane();
        java.awt.image.BufferedImage im = new java.awt.image.BufferedImage(Math.max(1, cp.getWidth()), Math.max(1, cp.getHeight()), java.awt.image.BufferedImage.TYPE_INT_RGB);
        java.awt.Graphics2D g2 = im.createGraphics(); cp.paint(g2); g2.dispose();
        try { javax.imageio.ImageIO.write(im, "png", new java.io.File(out + "/8_hand_win_" + sz[0] + "x" + sz[1] + ".png")); } catch (java.io.IOException e) { e.printStackTrace(log); }
        try { java.lang.reflect.Field rf = p.hand.getClass().getDeclaredField("rects"); rf.setAccessible(true); log.println("WINDOWS hand " + sz[0] + "x" + sz[1] + ": cards " + rf.get(p.hand)); } catch (Exception e) { e.printStackTrace(log); }
      });
    }
    int open = 0; for (java.awt.Window w : java.awt.Window.getWindows()) if (w.isShowing() && w instanceof javax.swing.JDialog) open++;
    log.println("CORE PARTS online button hooked " + ccue.vassal.OnlineButton.hooked() + ", retire hidden " + ccue.vassal.RetireHidden.hidden());
    log.println("WINDOWS hand out: dialogs open " + open + "; handWin " + (p.handWin != null) + " showing " + (p.handWin != null && p.handWin.isShowing()) + "; logWin " + (p.logWin != null) + "; hand in " + (p.hand.getParent() == null ? "null" : p.hand.getParent().getClass().getName()) + "; same panel " + (pf.get(m) == p));
    SwingUtilities.invokeAndWait(p::closeWindows);
    idle(); log.println("WINDOWS closed: board width " + p.board().getWidth() + " of " + p.getWidth());
    java.util.prefs.Preferences.userRoot().node("ccaue/logWindow").putBoolean("detached", false);
    java.util.prefs.Preferences.userRoot().node("ccaue/handWindow").putBoolean("hand.detached", false); java.util.prefs.Preferences.userRoot().node("ccaue/handWindow").putBoolean("hand.outDefault", true);   // docked after the window default was applied (core v0.261.2)
  }

  /** -Dpointer=true: Alt + click on the battlefield turns the pointer on; what it would send, shown back here as another
   *  player's pointer, lands on the same screen point (board fractions); then off again. */
  static void pointerTest(GameModule gm, CCAUEModule m, String out) throws Exception {
    java.lang.reflect.Field pf = CCAUEModule.class.getDeclaredField("panel"); pf.setAccessible(true);
    ccaue.ui.GamePanel p = (ccaue.ui.GamePanel) pf.get(m);
    final java.util.List<Object[]> sent = new java.util.ArrayList<>();
    ccue.ui.Pointer.install(new ccue.ui.Pointer.Link() {
      public void send(String where, double x, double y, boolean flash, boolean on) { sent.add(new Object[] { where, x, y, flash, on }); }
      public void mark(String where, double x, double y) { }
      public String me() { return "Tester"; }
    });
    javax.swing.JComponent b = p.board();
    Point at = new Point(b.getWidth() / 3, b.getHeight() / 2);
    SwingUtilities.invokeAndWait(() -> {
      long t = System.currentTimeMillis();
      java.awt.event.MouseEvent e = new java.awt.event.MouseEvent(b, java.awt.event.MouseEvent.MOUSE_CLICKED, t, java.awt.event.InputEvent.ALT_DOWN_MASK | java.awt.event.InputEvent.BUTTON1_DOWN_MASK, at.x, at.y, 1, false, java.awt.event.MouseEvent.BUTTON1);
      java.awt.Toolkit.getDefaultToolkit().getSystemEventQueue().postEvent(e);
    });
    idle();
    log.println("POINTER on " + ccue.ui.Pointer.isOn() + ", sent " + sent.size());
    if (sent.isEmpty()) { log.println("POINTER FAIL nothing sent"); return; }
    Object[] s0 = sent.get(0);
    ccue.ui.Pointer.show("Opponent", (String) s0[0], (Double) s0[1], (Double) s0[2], true, true);
    idle(); Thread.sleep(400);
    Point want = ccue.ui.Pointer.board.fromFraction((Double) s0[1], (Double) s0[2]); SwingUtilities.convertPointToScreen(want, b);   // the board may have moved since (the prompt changed)
    java.awt.Window v = null; for (java.awt.Window w : java.awt.Window.getWindows()) if (w.isShowing() && "ccue.pointer".equals(w.getName())) v = w;
    Point tip = v == null ? null : new Point(v.getX() + 40, v.getY() + 40);
    log.println("POINTER where " + s0[0] + " " + s0[1] + "," + s0[2] + "; finger tip " + tip + " want " + want + (tip != null && tip.distance(want) <= 2 ? " OK" : " FAIL"));
    snap(gm, out + "/9_pointer.png");
    if (v != null) { final java.awt.Window vw = v; SwingUtilities.invokeAndWait(() -> {
      java.awt.image.BufferedImage im = new java.awt.image.BufferedImage(vw.getWidth(), vw.getHeight(), java.awt.image.BufferedImage.TYPE_INT_RGB);
      java.awt.Graphics2D g2 = im.createGraphics(); g2.setColor(new java.awt.Color(0xe8d9a0)); g2.fillRect(0, 0, im.getWidth(), im.getHeight()); ((javax.swing.RootPaneContainer) vw).getContentPane().paint(g2); g2.dispose();
      try { javax.imageio.ImageIO.write(im, "png", new java.io.File(out + "/9_pointer_finger.png")); } catch (java.io.IOException x) { }
    }); }
    SwingUtilities.invokeAndWait(() -> {
      long t = System.currentTimeMillis();
      java.awt.event.MouseEvent e = new java.awt.event.MouseEvent(b, java.awt.event.MouseEvent.MOUSE_CLICKED, t, java.awt.event.InputEvent.ALT_DOWN_MASK | java.awt.event.InputEvent.BUTTON1_DOWN_MASK, at.x, at.y, 1, false, java.awt.event.MouseEvent.BUTTON1);
      java.awt.Toolkit.getDefaultToolkit().getSystemEventQueue().postEvent(e);
    });
    idle();
    log.println("POINTER off " + !ccue.ui.Pointer.isOn() + ", last sent on=" + sent.get(sent.size() - 1)[4]);
    ccue.ui.Pointer.show("Opponent", null, 0, 0, false, false);
    // the log's bands (what happened since this side's last action), painted off screen at the log's width
    java.lang.reflect.Field lf = ccaue.ui.GamePanel.class.getDeclaredField("log"); lf.setAccessible(true);
    javax.swing.JTextPane lp = (javax.swing.JTextPane) lf.get(p);
    SwingUtilities.invokeAndWait(() -> {
      int w = Math.max(320, lp.getWidth()), h = lp.getPreferredSize().height;
      java.awt.image.BufferedImage im = new java.awt.image.BufferedImage(w, Math.min(h, 4000), java.awt.image.BufferedImage.TYPE_INT_RGB);
      java.awt.Graphics2D g2 = im.createGraphics(); lp.paint(g2); g2.dispose();
      try { javax.imageio.ImageIO.write(im.getSubimage(0, Math.max(0, im.getHeight() - 700), w, Math.min(700, im.getHeight())), "png", new java.io.File(out + "/9_log_bands.png")); } catch (java.io.IOException x) { }
    });
  }

  /** -DundoTest (Issus game 6): an undo takes its steps out of the automatic log (written beside it as "Game NNN.undo"),
   *  so the log's steps are the game's history. */
  static void undoTest(CCAUEModule m, String out) throws Exception {
    Random r = new Random(7); RandomPlayer rp = new RandomPlayer(r);
    for (int k = 0; k < 2; k++) {
      for (int i = 0; i < 3 && m.game().phase() != Game.Phase.OVER; i++) SwingUtilities.invokeAndWait(() -> { try { m.act(rp.choose(m.game())); } catch (IllegalArgumentException e) { } });
      idle();
      SwingUtilities.invokeAndWait(m::requestUndo);
      idle(); Thread.sleep(300);
      // the log written now, so the Back is in at least one write before the last (the fault showed from the second on)
      SwingUtilities.invokeAndWait(() -> { try { java.lang.reflect.Method fl = Class.forName("ccaue.vassal.AutoLog").getDeclaredMethod("flush"); fl.setAccessible(true); fl.invoke(null); } catch (Exception e) { throw new RuntimeException(e); } });
    }
    java.lang.reflect.Field cf = Class.forName("ccaue.vassal.AutoLog").getDeclaredField("current"); cf.setAccessible(true);
    java.io.File f = (java.io.File) cf.get(null);
    SwingUtilities.invokeAndWait(() -> { try { java.lang.reflect.Method fl = Class.forName("ccaue.vassal.AutoLog").getDeclaredMethod("flush"); fl.setAccessible(true); fl.invoke(null); } catch (Exception e) { throw new RuntimeException(e); } });
    Thread.sleep(500);
    if (f == null || !f.exists()) { log.println("UNDO FAIL no automatic log"); return; }
    java.util.List<String> logged = loggedSteps(f);
    java.util.List<String> h = m.game().encodedHistory();
    java.util.List<String> want = h;
    java.io.File u = new java.io.File(f.getParentFile(), f.getName().replace(".vlog", ".undo"));
    // the Back itself reaches the file: each Back logs the game as it now stands (version, then the state), and from the
    // second write on VASSAL's log kept only the first part of a compound, so the state went missing (CCSB 0.0.45)
    int states = loggedParts(f, "LOG\tCCAUES\t");
    log.println("UNDO BACKLOGGED states in the log " + states + " for 2 Backs " + (states >= 2 ? "OK" : "FAIL"));
    log.println("UNDO log steps " + logged.size() + ", history " + want.size() + (logged.equals(want) ? " OK" : " FAIL") + "; undo file " + (u.exists() ? u.length() + " bytes OK" : "missing FAIL"));
  }

  /** -DbgLogTest (core LogSaver, v0.45.1): after a pause in play the automatic log is written in the background, whole
   *  (no flush asked for here), its steps the game's history, and no half-written file left beside it. */
  static void bgLogTest(CCAUEModule m, String out) throws Exception {
    Random r = new Random(11); RandomPlayer rp = new RandomPlayer(r);
    java.lang.reflect.Field cf = Class.forName("ccaue.vassal.AutoLog").getDeclaredField("current"); cf.setAccessible(true);
    for (int round = 0; round < 3; round++) {
      for (int i = 0; i < 8 && m.game().phase() != Game.Phase.OVER; i++) SwingUtilities.invokeAndWait(() -> { try { m.act(rp.choose(m.game())); } catch (IllegalArgumentException e) { } });
      idle(); Thread.sleep(2500); ccue.vassal.LogSaver.idle(10000); idle();
      java.io.File f = (java.io.File) cf.get(null);
      if (f == null || !f.exists()) { log.println("BGLOG FAIL no automatic log"); return; }
      java.util.List<String> logged = loggedSteps(f), h = m.game().encodedHistory();
      java.io.File tmp = new java.io.File(f.getParentFile(), "." + f.getName() + ".saving");
      log.println("BGLOG round " + round + ": log steps " + logged.size() + ", history " + h.size() + (logged.equals(h) ? " OK" : " FAIL") + (tmp.exists() ? "; temp file left FAIL" : "; no temp file OK"));
    }
  }

  /** The game steps in an automatic log, as written to disk. */
  /** How many parts of the log file's saved game start with {@code head}. */
  static int loggedParts(java.io.File f, String head) throws Exception {
    int n = 0; for (String part : savedText(f).split("\u001b")) if (part.startsWith(head)) n++;
    return n;
  }
  static String savedText(java.io.File f) throws Exception {
    try (java.util.zip.ZipFile z = new java.util.zip.ZipFile(f)) {
      byte[] raw = z.getInputStream(z.getEntry("savedGame")).readAllBytes();
      String t = new String(raw, java.nio.charset.StandardCharsets.ISO_8859_1);
      if (!t.startsWith("!VCSK") && !t.startsWith("begin_save")) { try { t = new String(new org.tukaani.xz.XZInputStream(new java.io.ByteArrayInputStream(raw)).readAllBytes(), java.nio.charset.StandardCharsets.ISO_8859_1); } catch (Throwable e) { } }
      if (t.startsWith("!VCSK")) { int key = Integer.parseInt(t.substring(5, 7), 16); StringBuilder sb = new StringBuilder(); for (int i = 7; i + 1 < t.length(); i += 2) sb.append((char) (Integer.parseInt(t.substring(i, i + 2), 16) ^ key)); t = sb.toString(); }
      return t;
    }
  }
  static java.util.List<String> loggedSteps(java.io.File f) throws Exception {
    java.util.List<String> logged = new java.util.ArrayList<>();
    try (java.util.zip.ZipFile z = new java.util.zip.ZipFile(f)) {
      byte[] raw = z.getInputStream(z.getEntry("savedGame")).readAllBytes();
      String t = new String(raw, java.nio.charset.StandardCharsets.ISO_8859_1);
      if (!t.startsWith("!VCSK") && !t.startsWith("begin_save")) { try { t = new String(new org.tukaani.xz.XZInputStream(new java.io.ByteArrayInputStream(raw)).readAllBytes(), java.nio.charset.StandardCharsets.ISO_8859_1); } catch (Throwable e) { } }
      if (t.startsWith("!VCSK")) { int key = Integer.parseInt(t.substring(5, 7), 16); StringBuilder sb = new StringBuilder(); for (int i = 7; i + 1 < t.length(); i += 2) sb.append((char) (Integer.parseInt(t.substring(i, i + 2), 16) ^ key)); t = sb.toString(); }
      boolean began = false;
      for (String part : t.split("\u001b")) {
        if (!began && part.startsWith("CCAUES\t")) { began = true; logged.addAll(java.util.Arrays.asList(part.split("\t", 3)[2].split("\u0001"))); }
        if (part.startsWith("LOG\tCCAUEA\t")) logged.add(part.split("\t", 4)[3]);
      }
    }
    return logged;
  }

  /** The "Using the module" course in the real module (core Coach): the browser lesson's steps done as a player would,
   *  each lit anchor found, each signal heard; then the game-window lesson's battlefield anchors. */
  static void moduleCourse(GameModule gm, CCAUEModule m, String out) throws Exception {
    keepTitle = "Tutorial";
    SwingUtilities.invokeAndWait(() -> { for (Window ww : Window.getWindows()) if (ww instanceof Dialog && ww.isShowing() && ((Dialog) ww).isModal()) ww.dispose(); });   // Vassal's first-run name dialog
    java.lang.reflect.Method open = CCAUEModule.class.getDeclaredMethod("coachOpen", String.class); open.setAccessible(true);
    ccaue.ui.LessonWindow.opener = w -> { try { open.invoke(m, w); } catch (Exception e) { e.printStackTrace(log); } };
    java.util.Map<String, ccue.lesson.Lesson> by = new java.util.HashMap<>();
    for (ccue.lesson.Lesson l : ccaue.engine.LessonGame.library()) by.put(l.id, l);
    java.lang.reflect.Field lgf = ccaue.ui.LessonWindow.class.getDeclaredField("lg"); lgf.setAccessible(true);
    java.lang.reflect.Field wf = ccaue.ui.LessonWindow.class.getDeclaredField("win"); wf.setAccessible(true);
    final ccaue.ui.LessonWindow[] lw = new ccaue.ui.LessonWindow[1];
    SwingUtilities.invokeAndWait(() -> { lw[0] = new ccaue.ui.LessonWindow(gm.getPlayerWindow(), by.get("module-02"), id -> log.println("COURSE finished " + id)); lw[0].show(); });
    idle(); Thread.sleep(2000); idle();
    ccaue.engine.LessonGame lg = (ccaue.engine.LessonGame) lgf.get(lw[0]);
    java.awt.Robot robot = new java.awt.Robot();
    java.util.function.Consumer<String> shot = n -> { try { java.awt.image.BufferedImage im = robot.createScreenCapture(new Rectangle(Toolkit.getDefaultToolkit().getScreenSize())); javax.imageio.ImageIO.write(im, "png", new File(out, n)); } catch (Exception e) { e.printStackTrace(log); } };
    log.println("COURSE module-02 step " + lg.step + " lit " + ccue.ui.Coach.litNow().length + " browser " + browserShown(gm));
    shot.accept("course_1_list.png");
    // step 1: a battle chosen in the list
    SwingUtilities.invokeAndWait(() -> { for (Component c : allComponents(gm.getPlayerWindow())) if (c instanceof JTree && "coach.browser.list".equals(c.getName())) { JTree t = (JTree) c; for (int r = 0; r < t.getRowCount() && r < 40; r++) { t.expandRow(r); } for (int r = 0; r < t.getRowCount(); r++) { if (t.getModel().isLeaf(t.getPathForRow(r).getLastPathComponent())) { t.setSelectionRow(r); break; } } } });
    idle(); Thread.sleep(400);
    log.println("COURSE step 1 done " + lg.stepDone);
    String[] texts = { "Cannae", "" };
    for (int k = 0; k < 2; k++) {
      SwingUtilities.invokeAndWait(() -> lw[0].nextForTest());
      final String tx = texts[k];
      Thread.sleep(800); log.println("COURSE step " + (lg.step + 1) + " lit " + ccue.ui.Coach.litNow().length);
      if (k == 0) shot.accept("course_2_search.png");
      SwingUtilities.invokeAndWait(() -> { for (Component c : allComponents(gm.getPlayerWindow())) if (c instanceof JTextField && "coach.browser.search".equals(c.getName())) ((JTextField) c).setText(tx); });
      idle(); Thread.sleep(400); log.println("COURSE step " + (lg.step + 1) + " done " + lg.stepDone);
    }
    for (int k = 0; k < 2; k++) {
      SwingUtilities.invokeAndWait(() -> lw[0].nextForTest());
      final int idx = k == 0 ? 2 : 0;
      Thread.sleep(800); log.println("COURSE step " + (lg.step + 1) + " lit " + ccue.ui.Coach.litNow().length);
      SwingUtilities.invokeAndWait(() -> { for (Component c : allComponents(gm.getPlayerWindow())) if (c instanceof JComboBox && "coach.browser.length".equals(c.getName())) ((JComboBox<?>) c).setSelectedIndex(idx); });
      idle(); Thread.sleep(400); log.println("COURSE step " + (lg.step + 1) + " done " + lg.stepDone);
    }
    SwingUtilities.invokeAndWait(() -> lw[0].nextForTest());   // the Objectives tour: pressed as a click (Coach hears the mouse release)
    Thread.sleep(800); log.println("COURSE step " + (lg.step + 1) + " lit " + ccue.ui.Coach.litNow().length);
    shot.accept("course_3_tour.png");
    Rectangle[] lit = ccue.ui.Coach.litNow();
    if (lit.length > 0) { Rectangle r = lit[0]; robot.mouseMove(r.x + r.width / 2, r.y + r.height / 2); Thread.sleep(200); robot.mousePress(java.awt.event.InputEvent.BUTTON1_DOWN_MASK); Thread.sleep(80); robot.mouseRelease(java.awt.event.InputEvent.BUTTON1_DOWN_MASK); }
    idle(); Thread.sleep(800); log.println("COURSE step " + (lg.step + 1) + " done " + lg.stepDone + " recent " + ccue.ui.Coach.RECENT);
    for (int k = 0; k < 3; k++) { SwingUtilities.invokeAndWait(() -> lw[0].nextForTest()); Thread.sleep(500); log.println("COURSE step " + (lg.step + 1) + (lg.inTry() ? " (try)" : "") + " lit " + ccue.ui.Coach.litNow().length); }
    shot.accept("course_4_players.png");
    SwingUtilities.invokeAndWait(() -> ((Window) getField(wf, lw[0])).dispose());
    // the game window lesson: its battlefield anchors
    SwingUtilities.invokeAndWait(() -> { lw[0] = new ccaue.ui.LessonWindow(gm.getPlayerWindow(), by.get("module-04"), null); lw[0].show(); });
    idle(); Thread.sleep(1500); idle();
    ccaue.engine.LessonGame lg4 = (ccaue.engine.LessonGame) lgf.get(lw[0]);
    for (int k = 0; k < 4; k++) {
      log.println("COURSE module-04 step " + (lg4.step + 1) + " lit " + ccue.ui.Coach.litNow().length + " " + java.util.Arrays.toString(ccue.ui.Coach.litNow()));
      if (k == 2) { Rectangle r = ccue.ui.Coach.litNow().length > 0 ? ccue.ui.Coach.litNow()[0] : null; if (r != null) { robot.mouseMove(r.x + r.width / 2, r.y + r.height / 2); robot.mousePress(java.awt.event.InputEvent.BUTTON1_DOWN_MASK); robot.mouseRelease(java.awt.event.InputEvent.BUTTON1_DOWN_MASK); idle(); Thread.sleep(500); log.println("COURSE module-04 zoom done " + lg4.stepDone); shot.accept("course_5_zoom.png"); } }
      if (k == 1) { ccue.ui.Coach.signal("hover"); idle(); Thread.sleep(300); }
      SwingUtilities.invokeAndWait(() -> lw[0].nextForTest()); Thread.sleep(700);
    }
    boolean ok = true;
    log.println("COURSE RESULT " + (ok ? "see lines above" : ""));
  }
  static Object getField(java.lang.reflect.Field f, Object o) { try { return f.get(o); } catch (Exception e) { return null; } }
}
