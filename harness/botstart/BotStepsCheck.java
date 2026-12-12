// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
import VASSAL.build.GameModule;
import ccaue.vassal.CCAUEModule;
import java.awt.*;
import java.io.*;
import java.util.*;
import java.util.List;
import javax.swing.*;

/**
 * Stepping through the computer's turn (core v0.82.0 BotStepBar; Mark, 7 Dec 2026): a game against the computer started
 * as BotStartCheck does, then, on the computer's turn: Pause holds it (no step for 6 s, the bar up and saying so), Next
 * move plays exactly one step, Auto lets it play on. Pictures of the bar: <out>/bar-*.png.
 *   xvfb-run java -cp <VASSAL lib>/*:<classes> BotStepsCheck <vmod> <out dir> <scenario> <Top|Bottom>
 */
public class BotStepsCheck {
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
      shot(gm.getPlayerWindow(), System.getProperty("shot"));
      start.doClick();
    } catch (Throwable t) { StringWriter w = new StringWriter(); t.printStackTrace(new PrintWriter(w)); err[0] = w.toString(); } });
    if (err[0] != null) log.println("ERROR " + err[0]);
    for (int i = 0; i < 20; i++) { Thread.sleep(500); }
    log.println("game " + (m.game() != null) + (m.game() == null ? "" : " options " + m.game().options() + " history " + m.game().historySize() + " decision " + m.game().decision()));
    final List<String> seen = new ArrayList<>();
    SwingUtilities.invokeAndWait(() -> { List<JButton> bs = new ArrayList<>(); buttons(gm.getPlayerWindow().getContentPane(), bs); for (JButton x : bs) if (x.isShowing()) seen.add(x.getText() + (x.isEnabled() ? "" : "(off)")); });
    log.println("buttons " + seen);
    SwingUtilities.invokeAndWait(() -> { List<JButton> bs = new ArrayList<>(); buttons(gm.getPlayerWindow().getContentPane(), bs); for (JButton x : bs) if (x.isShowing() && x.isEnabled() && String.valueOf(x.getText()).matches("(?i).*start.*")) { log.println("click " + x.getText()); x.doClick(); break; } });
    Thread.sleep(3000);
    log.println("after start: options " + m.game().options() + " history " + m.game().historySize() + " decision " + m.game().decision());
    // the computer's turn: Pause, then Next move, then Auto (the person's own turn is never played here)
    ccue.seat.BotSteps st = ccue.seat.BotSteps.SHARED;
    int bad = 0;
    SwingUtilities.invokeAndWait(st::pause);
    ccaue.ui.GamePanel gp = null;
    for (Component c : allComponents(gm.getPlayerWindow())) if (c instanceof ccaue.ui.GamePanel) gp = (ccaue.ui.GamePanel) c;
    final ccaue.ui.GamePanel p = gp;
    java.lang.reflect.Field bf = ccaue.ui.GamePanel.class.getDeclaredField("botBar"); bf.setAccessible(true);
    final ccue.ui.BotStepBar bar = (ccue.ui.BotStepBar) bf.get(p);
    log.println("bar " + (bar != null));
    Thread.sleep(4000);
    int h0 = m.game().historySize();
    Thread.sleep(6000);
    int h1 = m.game().historySize();
    boolean[] up = { false }; String[] words = { "" };
    SwingUtilities.invokeAndWait(() -> { up[0] = bar != null && bar.isShowing(); words[0] = bar == null ? "(no bar)" : bar.words(); });
    log.println("PAUSED: history " + h0 + " -> " + h1 + "; bar up " + up[0] + ": " + words[0] + "; decision " + m.game().decision());
    if (h1 != h0) { bad++; log.println("FAIL: the computer moved while paused"); }
    if (!up[0]) { bad++; log.println("FAIL: no bar on the computer's turn"); }
    shotPanel(p, out + "/bar-paused.png");
    SwingUtilities.invokeAndWait(() -> bar.nextButton().doClick());
    Thread.sleep(5000);
    int h2 = m.game().historySize();
    log.println("NEXT: history " + h1 + " -> " + h2 + "; paused " + st.paused() + " granted " + st.granted());
    if (h2 != h1 + 1) { bad++; log.println("FAIL: Next move made " + (h2 - h1) + " steps"); }
    Thread.sleep(4000);
    if (m.game().historySize() != h2) { bad++; log.println("FAIL: moved again after Next"); }
    shotPanel(p, out + "/bar-next.png");
    SwingUtilities.invokeAndWait(() -> bar.paceButton(2).doClick());
    log.println("FAST: paceMs " + ccue.seat.SeatPlayers.paceMs);
    SwingUtilities.invokeAndWait(() -> bar.autoButton().doClick());
    Thread.sleep(8000);
    int h3 = m.game().historySize();
    log.println("AUTO: history " + h2 + " -> " + h3 + "; paused " + st.paused());
    if (h3 <= h2 + 1) { bad++; log.println("FAIL: Auto did not play on"); }
    log.println(bad == 0 ? "ALL OK" : bad + " FAILED");
    try { java.lang.reflect.Field cf = Class.forName("ccaue.vassal.AutoLog").getDeclaredField("current"); cf.setAccessible(true); log.println("LOG " + cf.get(null)); } catch (Exception e) { log.println("LOG ? " + e); }
    log.println("END history " + (m.game() == null ? -1 : m.game().historySize()));
    Runtime.getRuntime().halt(0);
  }
  static List<Component> allComponents(Container c) { List<Component> l = new ArrayList<>(); for (Component k : c.getComponents()) { l.add(k); if (k instanceof Container) l.addAll(allComponents((Container) k)); } return l; }
  static void shotPanel(JComponent c, String f) {
    try { java.awt.image.BufferedImage[] im = { null };
      SwingUtilities.invokeAndWait(() -> { im[0] = new java.awt.image.BufferedImage(c.getWidth(), Math.min(c.getHeight(), 420), java.awt.image.BufferedImage.TYPE_INT_RGB); Graphics2D g = im[0].createGraphics(); c.paint(g); g.dispose(); });
      javax.imageio.ImageIO.write(im[0], "png", new File(f)); } catch (Exception e) { log.println("shot " + e); }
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
            JButton pick = null; for (JButton x : bs) if (String.valueOf(x.getText()).matches("(?i)ok|finish|yes|close|continue|start.*")) { pick = x; break; }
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
