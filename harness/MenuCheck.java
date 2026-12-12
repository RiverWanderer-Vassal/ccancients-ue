// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
import VASSAL.build.GameModule;
import ccaue.vassal.CCAUEModule;
import java.awt.*;
import java.io.*;
import javax.swing.*;

/**
 * The menus (Mark, 25 Nov 2026): Make a Game Report… under Tools below the dividing line, not under File; Vassal's Load
 * Continuation, Refresh Counters and Debug Window not shown. Lists File and Tools with what shows, and snaps Tools open.
 *   bash tools/package.sh <ver>; javac -cp "build/mod:$V/*" -d build/h harness/CCAHarness.java harness/MenuCheck.java
 *   xvfb-run -a -s "-screen 0 1920x1200x24" java -cp "build/mod:$V/*:build/h" MenuCheck build/CCAncientsUltimate.vmod <out>
 */
public class MenuCheck {
  public static void main(String[] a) throws Exception {
    System.setProperty("ccaue.testReports", "off");
    String vmod = a[0], out = a[1]; new File(out).mkdirs();
    PrintStream log = new PrintStream(new FileOutputStream(out + "/menus.log"), true, "UTF-8"); CCAHarness.log = log;
    new Thread(() -> {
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
    Thread.sleep(4000); CCAHarness.idle();
    GameModule gm = GameModule.getGameModule();
    SwingUtilities.invokeAndWait(() -> {
      JMenuBar mb = gm.getPlayerWindow().getJMenuBar();
      for (int i = 0; i < mb.getMenuCount(); i++) {
        JMenu m = mb.getMenu(i); if (m == null) continue;
        if (i != 0 && !"Tools".equals(m.getText())) continue;
        for (javax.swing.event.MenuListener l : m.getMenuListeners()) l.menuSelected(new javax.swing.event.MenuEvent(m));
        log.println("MENU " + m.getText());
        for (int k = 0; k < m.getMenuComponentCount(); k++) {
          Component c = m.getMenuComponent(k);
          log.println("  " + (c.isVisible() ? "shown " : "hidden") + " " + (c instanceof JSeparator ? "----" : c instanceof JMenuItem ? ((JMenuItem) c).getText() : c.toString()));
        }
        if ("Tools".equals(m.getText())) {
          JPopupMenu p = m.getPopupMenu(); p.setInvoker(m); p.pack(); Dimension d = p.getPreferredSize(); p.setSize(d); p.doLayout();
          java.awt.image.BufferedImage im = new java.awt.image.BufferedImage(Math.max(1, d.width), Math.max(1, d.height), java.awt.image.BufferedImage.TYPE_INT_RGB);
          Graphics2D g = im.createGraphics(); p.printAll(g); g.dispose();
          try { javax.imageio.ImageIO.write(im, "png", new File(out + "/tools.png")); } catch (IOException e) { log.println("ERR " + e); }
        }
      }
    });
    log.println("DONE"); Runtime.getRuntime().halt(0);
  }
  static void walk(Container c, java.util.List<Component> out) { for (Component k : c.getComponents()) { out.add(k); if (k instanceof Container) walk((Container) k, out); } }
}
