// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
import VASSAL.build.GameModule;
import VASSAL.build.module.BasicLogger;
import java.awt.*;
import java.io.*;
import javax.swing.*;

/**
 * Back and forward through a log being read (Mark, 24 Nov 2026: "log file replay - does undo not work? (Pg Up should also
 * do it and Ctrl/Cmd-Z)"): in the real VASSAL Player, a log is opened and stepped through; Undo steps the screen back,
 * Redo forward, and VASSAL's next step comes back to where the log is and goes on.
 *   xvfb-run java -cp <VASSAL lib>/*:build/harness ReplayBackCheck <vmod> <vlog> <steps>
 */
public class ReplayBackCheck {
  /** The module's component, in the module's own class loader. */
  static final class M {
    final Object o; M(Object o) { this.o = o; }
    Object call(String name) { try { java.lang.reflect.Method mm = o.getClass().getMethod(name); return mm.invoke(o); } catch (Exception e) { throw new RuntimeException(e); } }
    boolean canUndo() { return (Boolean) call("canUndo"); }
    boolean canRedo() { return (Boolean) call("canRedo"); }
    int redoSteps() { return (Integer) call("redoSteps"); }
    G game() { return new G(call("game")); }
  }
  static final class G {
    final Object o; G(Object o) { this.o = o; }
    int historySize() { try { return (Integer) o.getClass().getMethod("historySize").invoke(o); } catch (Exception e) { throw new RuntimeException(e); } }
    @SuppressWarnings("unchecked") java.util.List<String> encodedHistory() { try { return (java.util.List<String>) o.getClass().getMethod("encodedHistory").invoke(o); } catch (Exception e) { throw new RuntimeException(e); } }
  }
  static int fails;
  static void check(boolean ok, String what) { System.out.println((ok ? "OK   " : "FAIL ") + what); if (!ok) fails++; }
  static void idle() throws Exception { for (int i = 0; i < 6; i++) { SwingUtilities.invokeAndWait(() -> { }); Thread.sleep(120); } }
  public static void main(String[] a) throws Exception {
    System.setProperty("ccaue.testReports", "off");
    new Thread(() -> { try { VASSAL.launch.Player.main(new String[] { "--load", a[0] }); } catch (Throwable t) { t.printStackTrace(); } }).start();
    long t0 = System.currentTimeMillis();
    while (GameModule.getGameModule() == null || GameModule.getGameModule().getPlayerWindow() == null || !GameModule.getGameModule().getPlayerWindow().isVisible()) {
      Thread.sleep(300); if (System.currentTimeMillis() - t0 > 120000) { System.out.println("TIMEOUT loading"); Runtime.getRuntime().halt(2); }
    }
    GameModule gm = GameModule.getGameModule();
    Thread.sleep(3000); idle();
    Object comp = null; for (Object o : gm.getComponentsOf(Object.class)) if (o.getClass().getName().equals("ccaue.vassal.CCAUEModule")) comp = o;
    M m = new M(comp);
    SwingUtilities.invokeAndWait(() -> { for (Window w : Window.getWindows()) if (w instanceof JDialog && w.isShowing()) w.dispose(); });
    SwingUtilities.invokeAndWait(() -> gm.getGameState().loadGame(new File(a[1]), false));
    for (int i = 0; i < 100 && !gm.getBasicLogger().isReplaying(); i++) Thread.sleep(200);
    idle(); Thread.sleep(1500); idle();
    check(gm.getBasicLogger().isReplaying(), "the log is being read");
    java.lang.reflect.Method step = BasicLogger.class.getDeclaredMethod("step"); step.setAccessible(true);
    int n = Integer.parseInt(a[2]);
    for (int i = 0; i < n; i++) { SwingUtilities.invokeAndWait(() -> { try { step.invoke(gm.getBasicLogger()); } catch (Exception e) { throw new RuntimeException(e); } }); idle(); }
    int live = m.game().historySize(); String liveLast = m.game().encodedHistory().get(live - 1);
    System.out.println("read " + n + " log steps: history " + live);
    check(m.canUndo(), "Undo offered while the log is read");
    for (int i = 0; i < 3; i++) SwingUtilities.invokeAndWait(() -> m.call("requestUndo"));
    idle();
    check(m.game().historySize() == live - 3, "three steps back: " + m.game().historySize());
    check(m.canRedo() && m.redoSteps() >= 1, "Redo offered");
    SwingUtilities.invokeAndWait(() -> m.call("requestRedo")); idle();
    check(m.game().historySize() == live - 2, "one forward again: " + m.game().historySize());
    SwingUtilities.invokeAndWait(() -> { try { step.invoke(gm.getBasicLogger()); } catch (Exception e) { throw new RuntimeException(e); } }); idle(); Thread.sleep(500); idle();
    check(m.game().historySize() >= live && m.game().encodedHistory().get(live - 1).equals(liveLast), "VASSAL's next step goes on from where the log was: " + m.game().historySize());
    check(!m.canRedo(), "nothing left to redo after it");
    System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
    Runtime.getRuntime().halt(fails == 0 ? 0 : 1);
  }
}
