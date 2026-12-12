// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;

import VASSAL.build.GameModule;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.util.*;
import java.util.List;
import javax.imageio.ImageIO;
import javax.swing.*;

/**
 * The scenario browser's tours in pictures (0.1.116): the first steps of the Tutorial, Units, Leaders and Terrain tours,
 * their units, Leaders and terrain outlined (core standards "Tours outline what a step is about").
 *   xvfb-run -a -s "-screen 0 1920x1200x24" java -cp "build/mod:$V/*:build/h" ccaue.ui.TutorialCheck <vmod> <out>
 */
public class TourCheck {
  static PrintStream log;
  public static void main(String[] a) throws Exception {
    System.setProperty("ccaue.testReports", "off");
    String vmod = a[0], out = a[1]; new File(out).mkdirs();
    log = new PrintStream(new FileOutputStream(out + "/tour.log"), true, "UTF-8");
    new Thread(() -> {   // VASSAL's first-run name and password: a test name and a throw-away test password
      for (int i = 0; i < 200; i++) { try { Thread.sleep(250); SwingUtilities.invokeAndWait(() -> {
        for (Window x : Window.getWindows()) if (x instanceof JDialog && x.isShowing() && String.valueOf(((JDialog) x).getTitle()).startsWith("Set your username")) {
          List<Component> all = new ArrayList<>(); walk(((JDialog) x).getContentPane(), all);
          for (Component c : all) if (c instanceof javax.swing.text.JTextComponent && ((javax.swing.text.JTextComponent) c).isEditable()) ((javax.swing.text.JTextComponent) c).setText(c instanceof JPasswordField ? "test" : "Tester");
          for (Component c : all) if (c instanceof JButton && "OK".equals(((JButton) c).getText())) ((JButton) c).doClick();
        } }); } catch (Exception e) { } }
    }).start();
    new Thread(() -> { try { VASSAL.launch.Player.main(new String[] { "--load", vmod }); } catch (Throwable t) { t.printStackTrace(log); } }).start();
    long t0 = System.currentTimeMillis();
    while (GameModule.getGameModule() == null || GameModule.getGameModule().getPlayerWindow() == null || !GameModule.getGameModule().getPlayerWindow().isVisible()) { Thread.sleep(300); if (System.currentTimeMillis() - t0 > 120000) { log.println("TIMEOUT"); Runtime.getRuntime().halt(2); } }
    GameModule gm = GameModule.getGameModule(); Object m = Class.forName("ccaue.vassal.CCAUEModule").getMethod("getInstance").invoke(null);
    SwingUtilities.invokeAndWait(() -> { JFrame f = gm.getPlayerWindow(); f.setExtendedState(Frame.NORMAL); f.setSize(1440, 875); f.setLocation(0, 0); });
    Thread.sleep(3000); idle();
    try {
      // a scenario tour's units step
      java.lang.reflect.Method ss = m.getClass().getDeclaredMethod("showStart"); ss.setAccessible(true);
      SwingUtilities.invokeAndWait(() -> { try { ss.invoke(m); } catch (Exception e) { e.printStackTrace(log); } });
      Thread.sleep(2500); idle();
      java.lang.reflect.Field bf = m.getClass().getDeclaredField("browser"); bf.setAccessible(true);
      ScenarioBrowser b = (ScenarioBrowser) bf.get(m);
      if (b != null) {
        for (int mode : new int[] { Tour.TUTORIAL, Tour.UNITS, Tour.LEADERS, Tour.TERRAIN }) {
          SwingUtilities.invokeAndWait(() -> b.startTour(mode)); Thread.sleep(500); idle();
          int n = b.tourSteps().size();
          for (int i = 0; i < n; i++) {
            final int k = i; SwingUtilities.invokeAndWait(() -> b.tour(k)); Thread.sleep(400); idle();
            String[] stp = b.tourSteps().get(i);
            if (i < 6) { snapFrame(gm, out + "/tour" + mode + "_" + (i + 1) + ".png"); log.println("CHECK tour " + mode + " step " + (i + 1) + " " + stp[0] + " kind=" + Tour.pieceStep(stp, mode) + " lit=" + Tour.litStep(stp)); }
          }
        }
      } else log.println("CHECK no browser");
    } catch (Throwable t) { t.printStackTrace(log); }
    log.println("DONE"); Runtime.getRuntime().halt(0);
  }
  static void idle() throws Exception { for (int i = 0; i < 6; i++) { SwingUtilities.invokeAndWait(() -> { }); Thread.sleep(120); } }
  static void walk(Container c, List<Component> out) { for (Component k : c.getComponents()) { out.add(k); if (k instanceof Container) walk((Container) k, out); } }
  static void snap(Window w, String f) throws Exception {
    SwingUtilities.invokeAndWait(() -> {
      try {
        JRootPane r = ((RootPaneContainer) w).getRootPane();
        BufferedImage im = new BufferedImage(r.getWidth(), r.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = im.createGraphics(); r.paint(g); g.dispose(); ImageIO.write(im, "png", new File(f));
      } catch (Exception e) { e.printStackTrace(log); }
    });
  }
  static void snapFrame(GameModule gm, String f) throws Exception { snap(gm.getPlayerWindow(), f); }
  static void snapDialogs(String prefix) throws Exception {
    int i = 0; for (Window x : Window.getWindows()) if (x instanceof JDialog && x.isShowing()) { log.println("CHECK dialog " + ((JDialog) x).getTitle() + " " + x.getWidth() + "x" + x.getHeight()); snap(x, prefix + "_" + (i++) + ".png"); }
  }
  static void closeDialogs() throws Exception { SwingUtilities.invokeAndWait(() -> { for (Window x : Window.getWindows()) if (x instanceof JDialog && x.isShowing()) x.dispose(); }); }
}
