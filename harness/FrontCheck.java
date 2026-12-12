// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
import VASSAL.build.GameModule;
import ccaue.vassal.CCAUEModule;
import java.awt.*;
import java.io.*;
import javax.swing.*;

/**
 * The front door and Help › About (core FrontDoor; standards "The About page and front door"): the picture at its own
 * size on both, at start-up and from the menu.
 *   xvfb-run -a -s "-screen 0 1920x1200x24" java -cp "build/mod:$V/*:build/h" FrontCheck <vmod> <out>   (-Dw=1440 -Dh=875)
 */
public class FrontCheck {
  public static void main(String[] a) throws Exception {
    System.setProperty("ccaue.testReports", "off");
    String vmod = a[0], out = a[1]; new File(out).mkdirs();
    PrintStream log = new PrintStream(new FileOutputStream(out + "/front.log"), true, "UTF-8"); CCAHarness.log = log; 
    new Thread(() -> {   // VASSAL's first-run name and password: a test name and a throw-away test password
      for (int i = 0; i < 200; i++) { try { Thread.sleep(250); SwingUtilities.invokeAndWait(() -> {
        for (Window x : Window.getWindows()) if (x instanceof JDialog && x.isShowing() && String.valueOf(((JDialog) x).getTitle()).startsWith("Set your username")) {
          java.util.List<Component> all = new java.util.ArrayList<>(); walk(((JDialog) x).getContentPane(), all);
          for (Component c : all) if (c instanceof javax.swing.text.JTextComponent && ((javax.swing.text.JTextComponent) c).isEditable()) ((javax.swing.text.JTextComponent) c).setText(c instanceof JPasswordField ? "test" : "Tester");
          for (Component c : all) if (c instanceof JButton && "OK".equals(((JButton) c).getText())) ((JButton) c).doClick();
        } }); } catch (Exception e) { } }
    }).start();
    new Thread(() -> { try { VASSAL.launch.Player.main(new String[] { "--load", vmod }); } catch (Throwable t) { t.printStackTrace(log); } }).start();
    long t0 = System.currentTimeMillis();
    while (GameModule.getGameModule() == null || GameModule.getGameModule().getPlayerWindow() == null || !GameModule.getGameModule().getPlayerWindow().isVisible()) { Thread.sleep(300); if (System.currentTimeMillis() - t0 > 120000) { log.println("TIMEOUT"); Runtime.getRuntime().halt(2); } }
    GameModule gm = GameModule.getGameModule(); CCAUEModule m = CCAUEModule.getInstance();
    int w = Integer.getInteger("w", 1440), h = Integer.getInteger("h", 875);
    SwingUtilities.invokeAndWait(() -> { JFrame f = gm.getPlayerWindow(); f.setExtendedState(Frame.NORMAL); f.setSize(w, h); f.setLocation(0, 0); });
    // a new install starts with the Quick setup: Skip setup goes on to the Start Screen
    for (int i = 0; i < 60; i++) { JButton[] sk = new JButton[1]; SwingUtilities.invokeAndWait(() -> { for (Window x : Window.getWindows()) if (x.isShowing() && sk[0] == null) sk[0] = find(x, ccue.setup.SetupStrings.t((k, y) -> ccaue.ui.I18n.has(k) ? ccaue.ui.I18n.t(k, y) : null, "setup.skip")); });
      if (sk[0] != null) { CCAHarness.snap(gm, out + "/quick_setup.png"); SwingUtilities.invokeAndWait(sk[0]::doClick); log.println("CHECK Quick setup first, skipped"); break; } Thread.sleep(500); }
    for (int i = 0; i < 40 && (m.frontCard == null || !m.frontCard.isShowing()); i++) Thread.sleep(500);
    Thread.sleep(1500); CCAHarness.idle();
    log.println("CHECK Start Screen shown in the window: " + (m.frontCard != null && m.frontCard.isShowing()));
    log.println("CHECK picture at start-up: " + picture(m.frontCard));
    log.println("CHECK its buttons: " + buttons(m.frontCard) + "; default " + def(gm));
    log.println("CHECK the toolbar's first button: " + (gm.getToolBar().getComponent(0) instanceof JButton ? ((JButton) gm.getToolBar().getComponent(0)).getText() : "?"));
    CCAHarness.snap(gm, out + "/front_startup.png");
    SwingUtilities.invokeAndWait(() -> gm.getPlayerWindow().getRootPane().getDefaultButton().doClick()); Thread.sleep(3000); CCAHarness.idle();
    JButton back = find(m.holder, ccaue.vassal.CCAUEModule.st("start.back"));
    log.println("CHECK New game shows the browser: " + (m.browser != null && m.browser.isShowing()) + ", its ‹ Start Screen " + (back != null && back.isShowing()) + ", default now " + def(gm));
    CCAHarness.snap(gm, out + "/browser.png");
    if (back != null) { SwingUtilities.invokeAndWait(back::doClick); Thread.sleep(1500); }
    log.println("CHECK ‹ Start Screen goes back: " + m.frontCard.isShowing());
    SwingUtilities.invokeAndWait(m::showAbout); Thread.sleep(1500); CCAHarness.idle();
    for (Window x : Window.getWindows()) if (x instanceof JDialog && x.isShowing()) {
      JDialog d = (JDialog) x; log.println("CHECK About: " + d.getTitle() + " " + d.getWidth() + "x" + d.getHeight() + ", picture " + picture(d.getContentPane()) + ", buttons " + buttons(d.getContentPane()));
      shot(d, out + "/about.png"); d.dispose();
    }
    SwingUtilities.invokeAndWait(() -> m.videoFromLog()); Thread.sleep(1500); CCAHarness.idle();
    for (Window x : Window.getWindows()) if (x instanceof JDialog && x.isShowing()) {
      JDialog d = (JDialog) x; log.println("CHECK Report a game: " + d.getTitle() + ", buttons " + buttons(d.getContentPane()));
      shot(d, out + "/report.png"); d.dispose();
    }
    log.println("DONE"); Runtime.getRuntime().halt(0);
  }
  static void shot(JDialog d, String f) throws IOException {
    java.awt.image.BufferedImage im = new java.awt.image.BufferedImage(d.getContentPane().getWidth(), d.getContentPane().getHeight(), java.awt.image.BufferedImage.TYPE_INT_RGB);
    Graphics2D g = im.createGraphics(); d.getContentPane().paint(g); g.dispose(); javax.imageio.ImageIO.write(im, "png", new File(f));
  }
  static JButton find(Container c, String text) {
    java.util.List<Component> all = new java.util.ArrayList<>(); walk(c, all);
    for (Component x : all) if (x instanceof JButton && text.equals(((JButton) x).getText())) return (JButton) x;
    return null;
  }
  static String buttons(Container c) {
    if (c == null) return "none";
    java.util.List<Component> all = new java.util.ArrayList<>(); walk(c, all); StringBuilder b = new StringBuilder();
    for (Component x : all) if (x instanceof JButton && x.isShowing() && ((JButton) x).getText() != null && !((JButton) x).getText().isEmpty()) b.append('[').append(((JButton) x).getText()).append(x.isEnabled() && !ccue.ui.FrontDoor.suppressed((JButton) x) ? "" : " (greyed)").append(']');
    return b.toString();
  }
  static String def(GameModule gm) { JButton d = gm.getPlayerWindow().getRootPane().getDefaultButton(); return d == null ? "none" : d.getText(); }
  static void walk(Container c, java.util.List<Component> out) { for (Component k : c.getComponents()) { out.add(k); if (k instanceof Container) walk((Container) k, out); } }
  static String picture(Container c) {
    if (c == null) return "none";
    for (Component k : c.getComponents()) {
      if (k instanceof JLabel && ((JLabel) k).getIcon() != null) { Icon i = ((JLabel) k).getIcon(); return i.getIconWidth() + "x" + i.getIconHeight(); }
      if (k instanceof Container) { String s = picture((Container) k); if (!s.equals("none")) return s; }
    }
    return "none";
  }
}
