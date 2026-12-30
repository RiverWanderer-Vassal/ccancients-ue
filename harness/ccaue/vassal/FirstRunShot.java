package ccaue.vassal;

import java.awt.*;
import java.io.File;
import java.io.PrintStream;
import javax.swing.*;
import VASSAL.build.GameModule;

/**
 * A first run as a new player sees it (review 29 Dec 2026): run with the module's prefs file moved away. Checks that
 * the Quick setup opens alone (Start here waits), that the Start Screen has no toolbar or chat, that the window is
 * fitted and not maximised, then skips the Quick setup and checks that Start here opens over the Start Screen.
 * java -cp "build/hb:build/mod:$V/*" ccaue.vassal.FirstRunShot <vmod> <out>
 */
public class FirstRunShot {
  static PrintStream log;
  public static void main(String[] a) throws Exception {
    System.setProperty("ccaue.testReports", "off");
    String out = a[1]; new File(out).mkdirs();
    log = new PrintStream(new java.io.FileOutputStream(out + "/firstrun.log"), true, "UTF-8");
    Thread k = new Thread(() -> {   // Vassal's own first-run username window (not the module's): closed, as a player would
      while (true) { try { Thread.sleep(200); SwingUtilities.invokeAndWait(() -> { for (Window w : Window.getWindows()) if (w.isShowing() && w instanceof Dialog && String.valueOf(((Dialog) w).getTitle()).startsWith("Set your username")) { log.println("CLOSED Vassal's username window"); w.dispose(); } }); } catch (Exception e) { return; } }
    }); k.setDaemon(true); k.start();
    new Thread(() -> { try { VASSAL.launch.Player.main(new String[] { "--load", a[0] }); } catch (Throwable t) { t.printStackTrace(log); } }).start();
    long t0 = System.currentTimeMillis();
    while (GameModule.getGameModule() == null || GameModule.getGameModule().getPlayerWindow() == null || !GameModule.getGameModule().getPlayerWindow().isVisible()) {
      Thread.sleep(300); if (System.currentTimeMillis() - t0 > 120000) { log.println("TIMEOUT"); Runtime.getRuntime().halt(2); }
    }
    Thread.sleep(6000);
    GameModule gm = GameModule.getGameModule();
    boolean[] ok = { true };
    SwingUtilities.invokeAndWait(() -> {
      JFrame f = gm.getPlayerWindow();
      boolean max = (f.getExtendedState() & Frame.MAXIMIZED_BOTH) != 0;
      log.println("WINDOW " + f.getBounds() + " maximised " + max + " screen " + Toolkit.getDefaultToolkit().getScreenSize());
      log.println("TOOLBAR visible " + gm.getToolBar().isVisible());
      Component chat = PreGameBar.named(f, "ccue.chatBox");
      log.println("CHAT visible " + (chat != null && chat.isShowing()));
      boolean qs = false, sh = false;
      for (Window w : Window.getWindows()) if (w.isShowing() && w != f) { String t = w instanceof Dialog ? ((Dialog) w).getTitle() : w instanceof Frame ? ((Frame) w).getTitle() : ""; log.println("OPEN " + t + " " + w.getBounds()); if (t.contains("first battle")) sh = true; if (w == CCAUEModule.getInstance().quickSetupDialog) qs = true; }
      log.println("QUICK SETUP open " + qs + ", START HERE open " + sh);
      if (max || gm.getToolBar().isVisible() || (chat != null && chat.isShowing()) || !qs || sh) ok[0] = false;
    });
    shot(out + "/1_quick_setup.png");
    // skip the Quick setup: its Skip button, as a player would
    SwingUtilities.invokeAndWait(() -> {
      JDialog d = CCAUEModule.getInstance().quickSetupDialog; if (d == null) return;
      AbstractButton skip = find(d, "Skip");
      log.println("SKIP button " + (skip == null ? "none" : skip.getText()));
      if (skip != null) skip.doClick(); else d.dispose();
    });
    Thread.sleep(4000);
    boolean[] sh = { false };
    SwingUtilities.invokeAndWait(() -> { for (Window w : Window.getWindows()) if (w.isShowing() && w instanceof Dialog && ((Dialog) w).getTitle().contains("first battle")) sh[0] = true; });
    log.println("AFTER SKIP: START HERE open " + sh[0]);
    if (!sh[0]) ok[0] = false;
    shot(out + "/2_start_here.png");
    // Start here ends in the battle (core v0.167.0): the first starter's button starts the game at once, vs Varrobot
    SwingUtilities.invokeAndWait(() -> {
      for (Window w : Window.getWindows()) if (w.isShowing() && w instanceof Dialog && ((Dialog) w).getTitle().contains("first battle")) {
        AbstractButton b = find((Container) w, "<html><b>"); log.println("STARTER button " + (b == null ? "none" : b.getText()));
        if (b != null) b.doClick();
      }
    });
    boolean started = false;
    for (int i = 0; i < 40 && !started; i++) { Thread.sleep(500); started = CCAUEModule.getInstance().game != null; }
    log.println("GAME started " + started + (started ? " scenario " + CCAUEModule.getInstance().game.scenario.code : ""));
    if (!started) ok[0] = false;
    Thread.sleep(2000);
    shot(out + "/3_battle.png");
    log.println(ok[0] ? "FIRSTRUN OK" : "FIRSTRUN FAIL");
    Runtime.getRuntime().halt(0);
  }
  static AbstractButton find(Container c, String text) {
    for (Component k : c.getComponents()) {
      if (k instanceof AbstractButton && ((AbstractButton) k).getText() != null && ((AbstractButton) k).getText().contains(text) && k.isShowing()) return (AbstractButton) k;
      if (k instanceof Container) { AbstractButton b = find((Container) k, text); if (b != null) return b; }
    }
    return null;
  }
  static void shot(String file) throws Exception {
    Rectangle r = new Rectangle(Toolkit.getDefaultToolkit().getScreenSize());
    javax.imageio.ImageIO.write(new Robot().createScreenCapture(r), "png", new File(file));
  }
}
