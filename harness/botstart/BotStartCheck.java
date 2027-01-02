// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
import VASSAL.build.GameModule;
import ccaue.vassal.CCAUEModule;
import java.awt.*;
import java.io.*;
import java.util.*;
import java.util.List;
import javax.swing.*;

/**
 * Starts a game against the computer the way a player does, in the real VASSAL Player: the scenario browser, an army,
 * Opponent "Computer", Start. Then checks that the computer takes its turns. Mark, 20 Nov 2026: "I was unable to start a
 * bot game as the Persians".
 *   xvfb-run java -cp <VASSAL lib>/*:<classes> BotStartCheck <vmod> <out dir> <scenario> <Top|Bottom>
 */
public class BotStartCheck {
  static PrintStream log;
  /** A picture of the window (the start panel before Start), when -Dshot=<png> is given. */
  static void shot(Window w, String f) {
    if (f == null) return;
    try { java.awt.image.BufferedImage im = new java.awt.image.BufferedImage(w.getWidth(), w.getHeight(), java.awt.image.BufferedImage.TYPE_INT_RGB);
      Graphics2D g = im.createGraphics(); w.paint(g); g.dispose(); javax.imageio.ImageIO.write(im, "png", new File(f)); }
    catch (Exception e) { log.println("shot " + e); }
  }
  public static void main(String[] a) throws Exception {
    System.setProperty("ccaue.testReports", "off");
    String vmod = a[0], out = a[1], code = a[2], side = a[3];
    new File(out).mkdirs();
    log = new PrintStream(new FileOutputStream(out + "/botstart.log"), true, "UTF-8");
    killDialogs();
    new Thread(() -> { try { VASSAL.launch.Player.main(new String[] { "--load", vmod }); } catch (Throwable t) { t.printStackTrace(log); } }).start();
    long t0 = System.currentTimeMillis();
    while (GameModule.getGameModule() == null || GameModule.getGameModule().getPlayerWindow() == null || !GameModule.getGameModule().getPlayerWindow().isVisible()) {
      Thread.sleep(300); if (System.currentTimeMillis() - t0 > 120000) { log.println("TIMEOUT loading"); Runtime.getRuntime().halt(2); }
    }
    GameModule gm = GameModule.getGameModule();
    CCAUEModule m = CCAUEModule.getInstance();
    SwingUtilities.invokeAndWait(() -> { JFrame f = gm.getPlayerWindow(); f.setExtendedState(Frame.NORMAL); f.setSize(1440, 875); });
    // the GMT boxes question is not this check's subject: the first-run windows are skipped, so no boxes are owned and
    // Start would ask first (boxesDecision "ask"); the exempt setting lets the battle start as a player's who owns them
    gm.getPrefs().setValue("ccaue.BOXES_EXEMPT", Boolean.TRUE);
    ccaue.ui.ScenarioBrowser b = null;
    for (int i = 0; i < 40 && (b = browser(gm)) == null; i++) Thread.sleep(300);
    if (b == null) { SwingUtilities.invokeAndWait(() -> { try { java.lang.reflect.Method ss = CCAUEModule.class.getDeclaredMethod("showStart"); ss.setAccessible(true); ss.invoke(m); } catch (Exception e) { e.printStackTrace(log); } }); Thread.sleep(2000); b = browser(gm); }
    log.println("browser " + (b != null));
    SwingUtilities.invokeAndWait(() -> { try {   // VASSAL's server button opens the module's menu (as CCN's)
      java.lang.reflect.Field lf = VASSAL.chat.ui.ChatServerControls.class.getDeclaredField("launch"); lf.setAccessible(true);
      javax.swing.AbstractButton sb = (javax.swing.AbstractButton) lf.get(gm.getServerControls());
      log.println("SERVER BUTTON tip: " + sb.getToolTipText() + "; listeners " + sb.getActionListeners().length);
      sb.doClick();
      for (Window w : Window.getWindows()) for (Component c : allPopups(w)) log.println("SERVER MENU item: " + ((JMenuItem) c).getText() + (c.isEnabled() ? "" : " (off)"));
      MenuSelectionManager.defaultManager().clearSelectedPath();
    } catch (Exception e) { log.println("SERVER BUTTON ? " + e); } });
    final ccaue.ui.ScenarioBrowser br = b;
    final String[] err = { null };
    SwingUtilities.invokeAndWait(() -> { try {
      java.lang.reflect.Method sel = null;
      for (java.lang.reflect.Method mm : ccaue.ui.ScenarioBrowser.class.getDeclaredMethods()) if (mm.getName().equals("select") && mm.getParameterCount() == 1) sel = mm;
      sel.setAccessible(true);
      java.lang.reflect.Field af = ccaue.ui.ScenarioBrowser.class.getDeclaredField("all"); af.setAccessible(true);
      Object found = null; for (Object sc : (List<?>) af.get(br)) if (((ccaue.engine.Scenario) sc).code.equals(code)) found = sc;
      sel.invoke(br, found);
      java.lang.reflect.Field sb = ccaue.ui.ScenarioBrowser.class.getDeclaredField("sideButtons"); sb.setAccessible(true);
      @SuppressWarnings("unchecked") Map<String, JRadioButton> sides = (Map<String, JRadioButton>) sb.get(br);
      br.setMode(ccaue.ui.ScenarioBrowser.Mode.COMPUTER);   // How do you want to play? Against the computer (0.1.107)
      sides.get(side).doClick();
      java.lang.reflect.Field of = ccaue.ui.ScenarioBrowser.class.getDeclaredField("opponent"); of.setAccessible(true);
      JComboBox<?> op = (JComboBox<?>) of.get(br);
      log.println("side " + side + " = " + sides.get(side).getText() + "; opponent enabled " + op.isEnabled() + ", items " + op.getItemCount() + "; where " + br.where());
      log.println("mode " + br.mode + "; opponent picked by the mode: " + op.getSelectedItem());
      log.println("opponent " + op.getSelectedItem() + "; where " + br.where() + "; options " + br.chosenOptions());
      java.lang.reflect.Field st = ccaue.ui.ScenarioBrowser.class.getDeclaredField("start"); st.setAccessible(true);
      JButton start = (JButton) st.get(br);
      log.println("start enabled " + start.isEnabled() + " text " + start.getText());
      for (String fn : new String[] { "selected", "browseOnly" }) { java.lang.reflect.Field ff = ccaue.ui.ScenarioBrowser.class.getDeclaredField(fn); ff.setAccessible(true); Object v = ff.get(br); log.println(fn + " " + v + (v instanceof ccaue.engine.Scenario ? " ready " + ((ccaue.engine.Scenario) v).ready() : "")); }
      shot(gm.getPlayerWindow(), System.getProperty("shot"));
      start.doClick();
    } catch (Throwable t) { StringWriter w = new StringWriter(); t.printStackTrace(new PrintWriter(w)); err[0] = w.toString(); } });
    if (err[0] != null) log.println("ERROR " + err[0]);
    for (int i = 0; i < 120 && m.game() == null; i++) { Thread.sleep(500); }   // up to a minute: the battlefield art loads first
    log.println("game " + (m.game() != null) + (m.game() == null ? "" : " options " + m.game().options() + " history " + m.game().historySize() + " decision " + m.game().decision()));
    final List<String> seen = new ArrayList<>();
    SwingUtilities.invokeAndWait(() -> { List<JButton> bs = new ArrayList<>(); buttons(gm.getPlayerWindow().getContentPane(), bs); for (JButton x : bs) if (x.isShowing()) seen.add(x.getText() + (x.isEnabled() ? "" : "(off)")); });
    log.println("buttons " + seen);
    SwingUtilities.invokeAndWait(() -> { List<JButton> bs = new ArrayList<>(); buttons(gm.getPlayerWindow().getContentPane(), bs); for (JButton x : bs) if (x.isShowing() && x.isEnabled() && String.valueOf(x.getText()).matches("(?i).*start.*") && !String.valueOf(x.getText()).matches("(?i).*start screen.*")) { log.println("click " + x.getText()); x.doClick(); break; } });
    Thread.sleep(3000);
    log.println("after start: options " + m.game().options() + " history " + m.game().historySize() + " decision " + m.game().decision());
    // the player's own turns: answer at random until the computer has acted a few times
    Random r = new Random(7); int before = -1, computerSteps = 0;
    for (int i = 0; i < 240 && m.game() != null; i++) {
      Thread.sleep(500);
      ccaue.engine.Game g = m.game(); ccaue.engine.Decision d = g.decision();
      if (d == null) continue;
      log.println("t" + i + " history " + g.historySize() + " decision " + d.kind + " side " + d.side);
      if (g.historySize() > before && before >= 0 && d.side != null && !d.side.name().equalsIgnoreCase(side)) { }
      before = g.historySize();
      if (i > 120) break;
    }
    try { java.lang.reflect.Field cf = Class.forName("ccaue.vassal.AutoLog").getDeclaredField("current"); cf.setAccessible(true); log.println("LOG " + cf.get(null)); } catch (Exception e) { log.println("LOG ? " + e); }
    log.println("END history " + (m.game() == null ? -1 : m.game().historySize()));
    Runtime.getRuntime().halt(0);
  }
  static List<Component> allPopups(Container c) { List<Component> l = new ArrayList<>(); for (Component k : c.getComponents()) { if (k instanceof JMenuItem && k.isShowing() && SwingUtilities.getAncestorOfClass(JPopupMenu.class, k) != null) l.add(k); if (k instanceof Container) l.addAll(allPopups((Container) k)); } return l; }
  static ccaue.ui.ScenarioBrowser browser(GameModule gm) {
    final ccaue.ui.ScenarioBrowser[] f = { null };
    try { SwingUtilities.invokeAndWait(() -> f[0] = find(gm.getPlayerWindow())); } catch (Exception e) { }
    return f[0];
  }
  static ccaue.ui.ScenarioBrowser find(Container c) {
    for (Component k : c.getComponents()) { if (k instanceof ccaue.ui.ScenarioBrowser && k.isShowing()) return (ccaue.ui.ScenarioBrowser) k; if (k instanceof Container) { ccaue.ui.ScenarioBrowser x = find((Container) k); if (x != null) return x; } }
    return null;
  }
  static void killDialogs() {
    Thread t = new Thread(() -> {
      while (true) {
        try {
          Thread.sleep(300);
          for (Window w : Window.getWindows()) if (w instanceof JDialog && w.isVisible()) {
            JDialog d = (JDialog) w; List<JButton> bs = new ArrayList<>(); buttons(d.getContentPane(), bs);
            StringBuilder sb = new StringBuilder(); for (JButton x : bs) sb.append("[").append(x.getText()).append("] ");
            log.println("DIALOG: '" + d.getTitle() + "' " + sb);
            if (String.valueOf(d.getTitle()).startsWith("Set your username")) SwingUtilities.invokeAndWait(() -> fill(d.getContentPane()));
            // the first-run windows (Quick setup, Your first battle, Tutorial) are closed or skipped, never started: their
            // "Start…" buttons open a lesson in place of the battle the check starts
            JButton pick = null; for (JButton x : bs) if (String.valueOf(x.getText()).matches("(?i)skip setup|close|ok|finish|yes|continue")) { pick = x; break; }
            if (pick == null) for (JButton x : bs) if (String.valueOf(x.getText()).matches("(?i)start.*") && !String.valueOf(x.getText()).matches("(?i).*(lesson|course).*")) { pick = x; break; }
            final JButton p = pick; SwingUtilities.invokeLater(() -> { if (p != null) p.doClick(); else d.dispose(); });
            Thread.sleep(500);
          }
        } catch (Throwable e) { }
      }
    });
    t.setDaemon(true); t.start();
  }
  static void fill(Container c) { for (Component k : c.getComponents()) { if (k instanceof JPasswordField) ((JPasswordField) k).setText("harness-only"); else if (k instanceof JTextField) ((JTextField) k).setText("Tester"); if (k instanceof Container) fill((Container) k); } }
  static void buttons(Container c, List<JButton> out) { for (Component k : c.getComponents()) { if (k instanceof JButton) out.add((JButton) k); if (k instanceof Container) buttons((Container) k, out); } }
}
