// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
import VASSAL.build.GameModule;
import java.io.*;
import java.lang.reflect.*;

/**
 * Loads a .vmod in VASSAL exactly as a player does (the module's classes from the module file, through VASSAL's own
 * class loader; nothing of the module on the classpath) and reports which edition it took itself for and how many
 * scenarios its chooser has, plus ERROR lines in the errorLog. Compile against VASSAL only:
 *   javac -cp "$V/*" -d build/loadcheck harness/loadcheck/LoadCheck.java
 *   xvfb-run -a java -Duser.home=<home> -cp "$V/*:build/loadcheck" LoadCheck <module.vmod>
 * (0.1.38: the full module took itself for the Guest only under VASSAL's loader; tests with the module on the
 * classpath could not see it.)
 */
public class LoadCheck {
  public static void main(String[] a) throws Exception {
    if (System.getProperty("ccaue.testReports") == null) System.setProperty("ccaue.testReports", "off");   // no alpha notice or reports from the harness
    new Thread(() -> { try { VASSAL.launch.Player.main(new String[] { "--load", a[0] }); } catch (Throwable t) { t.printStackTrace(); } }).start();
    long t0 = System.currentTimeMillis();
    while (GameModule.getGameModule() == null || GameModule.getGameModule().getPlayerWindow() == null || !GameModule.getGameModule().getPlayerWindow().isVisible()) {
      Thread.sleep(300); if (System.currentTimeMillis() - t0 > 120000) { System.out.println("LOADCHECK TIMEOUT"); Runtime.getRuntime().halt(2); }
    }
    Thread.sleep(3000);
    Object comp = null; for (Object o : GameModule.getGameModule().getComponentsOf(Object.class)) if (o.getClass().getName().equals("ccaue.vassal.CCAUEModule")) comp = o;
    if (comp == null) { System.out.println("LOADCHECK no CCAUE component"); Runtime.getRuntime().halt(1); }
    ClassLoader cl = comp.getClass().getClassLoader();
    boolean guest = Class.forName("ccaue.ui.Edition", true, cl).getField("GUEST").getBoolean(null);
    int scen = ((java.util.Map<?, ?>) Class.forName("ccaue.ui.Scenarios", true, cl).getMethod("all").invoke(null)).size();
    String text001 = (String) Class.forName("ccaue.ui.Scenarios", true, cl).getMethod("text", String.class).invoke(null, "001");
    System.out.println("LOADCHECK " + GameModule.getGameModule().getGameName() + " " + GameModule.getGameModule().getGameVersion()
        + " | loader " + cl.getClass().getSimpleName() + " | GUEST " + guest + " | scenarios " + scen + " | playable 001 " + (text001 != null));
    // the pages every player sees first, built as the module builds them: a class the build left out fails here, not at a
    // player's table (the Guest's front page, 0.1.106-0.1.121: Boxes deleted, NoClassDefFoundError, cc-ue-issues #42-#66)
    final Object m = comp; final String[] bad = { null };
    javax.swing.SwingUtilities.invokeAndWait(() -> {
      for (String name : new String[] { "showFrontCard", "showAbout" }) {
        try { Method mm = m.getClass().getDeclaredMethod(name); mm.setAccessible(true); mm.invoke(m); }
        catch (Throwable t) { Throwable c = t instanceof InvocationTargetException ? t.getCause() : t; if (bad[0] == null) bad[0] = name + ": " + c; }
      }
      String shot = System.getProperty("shot");   // -Dshot=<file.png>: the About page as drawn
      for (java.awt.Window w : java.awt.Window.getWindows()) if (w instanceof javax.swing.JDialog && w.isShowing()) {
        if (shot != null && ((javax.swing.JDialog) w).getContentPane().getWidth() > 0) try {
          java.awt.Container cp = ((javax.swing.JDialog) w).getContentPane();
          java.awt.image.BufferedImage im = new java.awt.image.BufferedImage(cp.getWidth(), cp.getHeight(), java.awt.image.BufferedImage.TYPE_INT_RGB);
          java.awt.Graphics2D g = im.createGraphics(); cp.printAll(g); g.dispose(); javax.imageio.ImageIO.write(im, "png", new java.io.File(shot));
        } catch (java.io.IOException e) { System.out.println("LOADCHECK shot failed " + e); }
        w.dispose();
      }
    });
    System.out.println(bad[0] == null ? "LOADCHECK PAGES OK (front page, About)" : "LOADCHECK PAGES FAILED " + bad[0]);
    // the art and sounds from their own folders (art/, sounds/), not images/ (core standards, "Art outside images/")
    try {
      Class<?> art = Class.forName("ccaue.ui.Art", true, cl);
      Object im = art.getMethod("get", String.class).invoke(null, "Card Back.gif");
      Object snd = art.getMethod("stream", String.class).invoke(null, "snd_arrows.wav");
      // no GMT rule book in the module: Help › Rules links to GMT's published copies (GMT's Fan Creation Policy, 12 Dec 2026)
      boolean book = (Boolean) Class.forName("ccue.vassal.RuleBooks", true, cl).getMethod("has", String.class).invoke(null, "rules_base.pdf");
      System.out.println(im != null && snd != null && !book ? "LOADCHECK ART OK" : "LOADCHECK ART MISSING image " + (im != null) + " sound " + (snd != null) + " (or a GMT rule book carried: " + book + ")");
      if (snd instanceof java.io.Closeable) ((java.io.Closeable) snd).close();
    } catch (Throwable e) { System.out.println("LOADCHECK ART FAILED " + e); }
    if (Boolean.getBoolean("menus")) javax.swing.SwingUtilities.invokeAndWait(() -> {   // the Help menu as the player sees it
      javax.swing.JMenuBar mb = GameModule.getGameModule().getPlayerWindow().getJMenuBar();
      for (int i = 0; i < mb.getMenuCount(); i++) { javax.swing.JMenu mm = mb.getMenu(i); if (mm == null || !mm.getText().equals("Help")) continue;
        for (java.awt.Component c : mm.getMenuComponents()) print(c, "  "); }
    });
    Thread.sleep(500); Runtime.getRuntime().halt(0);
  }
  static void print(java.awt.Component c, String in) {
    if (c instanceof javax.swing.JMenu) { javax.swing.JMenu m = (javax.swing.JMenu) c; System.out.println("MENU" + in + m.getText() + " ›"); for (java.awt.Component k : m.getMenuComponents()) print(k, in + "    "); }
    else if (c instanceof javax.swing.JMenuItem) { javax.swing.JMenuItem m = (javax.swing.JMenuItem) c; System.out.println("MENU" + in + m.getText() + (m.isEnabled() ? "" : "  (greyed)")); }
    else if (c instanceof javax.swing.JSeparator) System.out.println("MENU" + in + "—");
  }
}
