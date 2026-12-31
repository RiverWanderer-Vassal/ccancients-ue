// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;

import VASSAL.build.GameModule;
import ccaue.engine.LessonGame;
import ccue.lesson.Lesson;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.util.*;
import java.util.List;
import javax.imageio.ImageIO;
import javax.swing.*;

/**
 * The Tutorial in pictures (0.1.115): its course list, steps of each reference section and of some rule-book lessons,
 * and a scenario tour's units step (outlined in the ordered blue). Every lesson is also opened and stepped through to
 * its end, each step's text expanded, and any exception reported.
 *   xvfb-run -a -s "-screen 0 1920x1200x24" java -cp "build/mod:$V/*:build/h" ccaue.ui.TutorialCheck <vmod> <out>
 */
public class TutorialCheck {
  static PrintStream log;
  public static void main(String[] a) throws Exception {
    System.setProperty("ccaue.testReports", "off");
    String vmod = a[0], out = a[1]; new File(out).mkdirs();
    log = new PrintStream(new FileOutputStream(out + "/tutorial.log"), true, "UTF-8");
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
      java.lang.reflect.Method st = m.getClass().getDeclaredMethod("showTutorial"); st.setAccessible(true);
      SwingUtilities.invokeAndWait(() -> { try { st.invoke(m); } catch (Exception e) { e.printStackTrace(log); } });
      Thread.sleep(1200); idle();
      snapDialogs(out + "/courses");
      closeDialogs();
      // every lesson stepped through (each step shown), pictures of the chosen ones
      Map<String, int[]> pics = new HashMap<>();
      pics.put("ref-units", new int[] { 0, 3, 13 }); pics.put("ref-leaders", new int[] { 1, 3 }); pics.put("ref-terrain", new int[] { 1, 6, 7, 10 });
      pics.put("ref-cards", new int[] { 0, 2, 12 }); pics.put("ref-cards-epic", new int[] { 2, 20 });
      pics.put("rules-01", new int[] { 0 }); pics.put("rules-05", new int[] { 0, 1 }); pics.put("rules-03", new int[] { 0 }); pics.put("cards-01", new int[] { 0 }); pics.put("cards-03", new int[] { 0 });
      List<Lesson> all = new ArrayList<>(ReferenceLessons.all()); all.addAll(LessonGame.library());
      for (Lesson l : all) {
        LessonWindow[] w = new LessonWindow[1];
        SwingUtilities.invokeAndWait(() -> { w[0] = new LessonWindow(gm.getPlayerWindow(), l, null); w[0].win.setSize(1300, 820); w[0].show(); });
        Thread.sleep(700); idle();
        int[] want = pics.getOrDefault(l.id, new int[0]);
        int steps = l.steps.size(), seen = 0;
        for (int s = 0; s < steps; s++) {
          final int k = s;
          if (Arrays.stream(want).anyMatch(x -> x == k)) { Thread.sleep(300); idle(); snap(w[0].win, out + "/" + l.id + "_" + (s + 1) + ".png"); }
          seen++;
          boolean[] moved = { false };
          SwingUtilities.invokeAndWait(() -> { if (w[0].coach.nextButton().isVisible() && !ccue.ui.FrontDoor.suppressed(w[0].coach.nextButton())) { w[0].coach.nextButton().doClick(); moved[0] = true; } });
          idle();
          if (!moved[0]) break;   // a step to play: the lesson tests play these
        }
        log.println("CHECK " + l.id + ": " + seen + " of " + steps + " steps shown");
        SwingUtilities.invokeAndWait(() -> w[0].win.dispose());
      }
      // a scenario tour's units step
      java.lang.reflect.Method ss = m.getClass().getDeclaredMethod("showStart"); ss.setAccessible(true);
      SwingUtilities.invokeAndWait(() -> { try { ss.invoke(m); } catch (Exception e) { e.printStackTrace(log); } });
      Thread.sleep(2500); idle();
      java.lang.reflect.Field bf = m.getClass().getDeclaredField("browser"); bf.setAccessible(true);
      ScenarioBrowser b = (ScenarioBrowser) bf.get(m);
      if (b != null) {
        for (int mode : new int[] { Tour.OBJECTIVES }) {
          SwingUtilities.invokeAndWait(() -> b.startTour(mode)); Thread.sleep(500); idle();
          int n = b.tourSteps().size();
          for (int i = 0; i < n; i++) {
            final int k = i; SwingUtilities.invokeAndWait(() -> b.tour(k)); Thread.sleep(400); idle();
            String[] stp = b.tourSteps().get(i);
            if ((Tour.pieceStep(stp, 0) != 0) || stp[0].equals("SECTIONS")) { snapFrame(gm, out + "/tour_" + (i + 1) + ".png"); log.println("CHECK tour step " + (i + 1) + " " + stp[0] + " units=" + (Tour.pieceStep(stp, 0) != 0)); }
          }
        }
        SwingUtilities.invokeAndWait(() -> b.startTour(Tour.UNITS)); Thread.sleep(500); idle(); snapFrame(gm, out + "/tour_units1.png");
        SwingUtilities.invokeAndWait(() -> b.startTour(Tour.TERRAIN)); Thread.sleep(500); idle(); snapFrame(gm, out + "/tour_terrain1.png");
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
