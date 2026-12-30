package ccaue.vassal;

import java.awt.*;
import java.io.File;
import java.io.PrintStream;
import javax.swing.*;
import VASSAL.build.GameModule;

/**
 * Every line of the module window's menus (text, tooltip, shown, enabled; submenus indented), as a player sees them on
 * the Start Screen and then in a game: to compare a menu change line by line in real Vassal (core ModuleMenus, 30 Dec
 * 2026). java -cp "build/hb:build/mod:$V/*" ccaue.vassal.MenuDump <vmod> <out.txt>
 */
public class MenuDump {
  public static void main(String[] a) throws Exception {
    System.setProperty("ccaue.testReports", "off");
    PrintStream out = new PrintStream(new java.io.FileOutputStream(a[1]), true, "UTF-8");
    Thread k = new Thread(() -> { while (true) { try { Thread.sleep(200); SwingUtilities.invokeAndWait(() -> { for (Window w : Window.getWindows()) if (w.isShowing() && w instanceof JDialog && GameModule.getGameModule() != null && w != GameModule.getGameModule().getPlayerWindow()) w.dispose(); }); } catch (Exception e) { return; } } });
    k.setDaemon(true); k.start();   // first-run windows (Quick setup, Start here, Vassal's own) out of the way
    new Thread(() -> { try { VASSAL.launch.Player.main(new String[] { "--load", a[0] }); } catch (Throwable t) { t.printStackTrace(out); } }).start();
    long t0 = System.currentTimeMillis();
    while (GameModule.getGameModule() == null || GameModule.getGameModule().getPlayerWindow() == null || !GameModule.getGameModule().getPlayerWindow().isVisible()) { Thread.sleep(300); if (System.currentTimeMillis() - t0 > 120000) Runtime.getRuntime().halt(2); }
    Thread.sleep(6000);
    dump(out, "START SCREEN");
    SwingUtilities.invokeAndWait(() -> { try { java.lang.reflect.Method m = CCAUEModule.class.getDeclaredMethod("startNew", String.class, java.util.Set.class); m.setAccessible(true); GameModule.getGameModule().getGameState().setup(true); m.invoke(CCAUEModule.getInstance(), "001", new java.util.HashSet<String>()); } catch (Exception e) { e.printStackTrace(out); } });
    Thread.sleep(5000);
    dump(out, "IN A GAME");
    Runtime.getRuntime().halt(0);
  }
  static void dump(PrintStream out, String when) throws Exception {
    SwingUtilities.invokeAndWait(() -> {
      out.println("== " + when);
      JMenuBar mb = GameModule.getGameModule().getPlayerWindow().getJMenuBar();
      for (int i = 0; i < mb.getMenuCount(); i++) { JMenu m = mb.getMenu(i); if (m == null) continue;
        // a menu's listeners run as it opens (Vassal hides and greys there)
        for (javax.swing.event.MenuListener l : m.getMenuListeners()) l.menuSelected(new javax.swing.event.MenuEvent(m));
        out.println("[" + m.getText() + "]"); items(out, m, "  "); }
    });
  }
  static void items(PrintStream out, JMenu m, String ind) {
    for (int i = 0; i < m.getMenuComponentCount(); i++) {
      Component c = m.getMenuComponent(i);
      if (c instanceof JSeparator) { if (c.isVisible()) out.println(ind + "----"); continue; }
      if (!(c instanceof JMenuItem)) continue;
      JMenuItem it = (JMenuItem) c; if (!it.isVisible()) continue;
      out.println(ind + it.getText() + (it.isEnabled() ? "" : "  (greyed)") + (it.getToolTipText() == null ? "" : "  ~ " + it.getToolTipText().replace('\n', ' ')));
      if (it instanceof JMenu) items(out, (JMenu) it, ind + "  ");
    }
  }
}
