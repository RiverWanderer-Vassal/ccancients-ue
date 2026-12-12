// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
import VASSAL.build.GameModule;
import VASSAL.chat.ChatServerConnection;
import VASSAL.chat.ChatServerFactory;
import VASSAL.chat.node.NodeClientFactory;
import ccaue.engine.*;
import ccaue.engine.Action;
import ccaue.vassal.CCAUEModule;
import java.io.*;
import java.lang.management.*;
import java.lang.reflect.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.*;
import javax.swing.*;

/**
 * One seat of the responsiveness benchmark (cc-ue-core docs/responsiveness.md): a real VASSAL client on a local game
 * server that replays its own seat's steps of a played game through the module's own entry point (Controller.act, what
 * a click calls), after the pause the player took (scaled), and records when each step is taken, lands and is drawn
 * here, plus every freeze of the screen thread and the processor time it used. Works unchanged on old builds (0.1.115)
 * and new: it uses only act(), game(), loadState, claimSide and the Lobby, which every build since 0.1.90 has.
 *   -Dseat=TOP:O|BOTTOM:L|...|OBS  -Dhost=true (loads the start position and opens the room)  -Ddir=<run folder>
 *   -Dfrom=<first step to play> -Dto=<last> -Dscale=0.05 -DminPause=200 -DmaxPause=2500 -Dport=5051 -Dclients=9
 *   java ... BenchClient <vmod> <plan.tsv>
 */
public class BenchClient {
  static PrintStream ev;
  static long ms() { return System.currentTimeMillis(); }
  static synchronized void ev(String s) { ev.println(s); }

  public static void main(String[] a) throws Exception {
    System.setProperty("ccaue.testReports", "off");
    String vmod = a[0]; List<String[]> plan = new ArrayList<>(); String scen = null;
    for (String l : Files.readAllLines(Paths.get(a[1]))) { if (l.startsWith("# ")) { scen = l.substring(2).split("\t")[0]; continue; } plan.add(l.split("\t", 4)); }
    String seat = System.getProperty("seat"); boolean host = Boolean.getBoolean("host");
    File dir = new File(System.getProperty("dir")); dir.mkdirs();
    int from = Integer.getInteger("from", 1), to = Math.min(plan.size() - 1, Integer.getInteger("to", plan.size() - 1)), clients = Integer.getInteger("clients", 9);
    double scale = Double.parseDouble(System.getProperty("scale", "0.05")); int minP = Integer.getInteger("minPause", 200), maxP = Integer.getInteger("maxPause", 2500);
    ev = new PrintStream(new FileOutputStream(new File(dir, "ev-" + seat.replace(':', '_') + ".tsv")), true, "UTF-8");
    CCAHarness.log = new PrintStream(new FileOutputStream(new File(dir, "log-" + seat.replace(':', '_') + ".txt")), true, "UTF-8");
    CCAHarness.killDialogs();
    new Thread(() -> { try { VASSAL.launch.Player.main(new String[] { "--load", vmod }); } catch (Throwable t) { t.printStackTrace(CCAHarness.log); } }).start();
    long t0 = ms();
    while (GameModule.getGameModule() == null || GameModule.getGameModule().getPlayerWindow() == null || !GameModule.getGameModule().getPlayerWindow().isVisible()) { Thread.sleep(300); if (ms() - t0 > 180000) { ev("FAIL\tload"); Runtime.getRuntime().halt(2); } }
    GameModule gm = GameModule.getGameModule(); CCAUEModule m = CCAUEModule.getInstance();
    ev("LOADED\t" + (ms() - t0) + "\t" + gm.getGameVersion());
    SwingUtilities.invokeAndWait(() -> { JFrame f = gm.getPlayerWindow(); f.setExtendedState(java.awt.Frame.NORMAL); f.setSize(1440, 875); f.setLocation(0, 0); });
    Properties p = new Properties();
    p.setProperty(ChatServerFactory.TYPE_KEY, VASSAL.chat.node.PrivateNodeClientFactory.PRIVATE_TYPE);
    p.setProperty(NodeClientFactory.NODE_HOST, "localhost"); p.setProperty(NodeClientFactory.NODE_PORT, System.getProperty("port", "5051"));
    SwingUtilities.invokeAndWait(() -> VASSAL.chat.ServerAddressBook.getInstance().setCurrentServer(p));
    Thread.sleep(2000); CCAHarness.idle();
    Class<?> lobby = Class.forName("ccaue.vassal.Lobby");
    Method cn = lobby.getDeclaredMethod("connect", Runnable.class); cn.setAccessible(true);
    SwingUtilities.invokeAndWait(() -> { try { cn.invoke(null, (Runnable) () -> { }); } catch (Exception e) { e.printStackTrace(CCAHarness.log); } });
    long tc = ms(); while (!gm.getServer().isConnected() && ms() - tc < 30000) Thread.sleep(200);
    ev("CONNECTED\t" + gm.getServer().isConnected());
    SwingUtilities.invokeAndWait(() -> { try {
      Method k = CCAUEModule.class.getDeclaredMethod("skipVassalSidePrompt"); k.setAccessible(true); k.invoke(m);
      if (seat.equals("OBS")) { Field w = CCAUEModule.class.getDeclaredField("watchNext"); w.setAccessible(true); w.setBoolean(m, true); }
    } catch (Exception e) { e.printStackTrace(CCAHarness.log); } });
    final String sc = scen;
    if (host) {   // the start position: the played history before the first step to play, loaded as a resumed game
      List<String> hist = new ArrayList<>(); for (int i = 0; i < from; i++) hist.add(plan.get(i)[3]);
      SwingUtilities.invokeAndWait(() -> { try {
        ((ChatServerConnection) gm.getServer()).setRoom(new VASSAL.chat.SimpleRoom("Bench"));
        Method ls = CCAUEModule.class.getDeclaredMethod("loadState", String.class, List.class); ls.setAccessible(true); ls.invoke(m, sc, hist);
      } catch (Exception e) { e.printStackTrace(CCAHarness.log); } });
    } else {
      Thread.sleep(4000);   // the host's room first
      SwingUtilities.invokeAndWait(() -> ((ChatServerConnection) gm.getServer()).setRoom(new VASSAL.chat.SimpleRoom("Bench")));
    }
    long tg = ms(), lastPull = 0;
    while ((m.game() == null || m.game().historySize() < from) && ms() - tg < 180000) {
      Thread.sleep(300);
      if (!host && ms() - lastPull > 12000) {   // VASSAL's synchronise from the room's owner (the Join button does the same)
        lastPull = ms();
        SwingUtilities.invokeAndWait(() -> {
          ChatServerConnection s = (ChatServerConnection) gm.getServer(); VASSAL.chat.Room r = s.getRoom(); if (r == null) return;
          String owner = r instanceof VASSAL.chat.node.NodeRoom ? ((VASSAL.chat.node.NodeRoom) r).getOwner() : null;
          VASSAL.chat.Player from0 = null;
          for (VASSAL.chat.Player pl : r.getPlayerList()) if (!pl.getId().equals(s.getUserInfo().getId()) && (from0 == null || pl.getId().equals(owner))) from0 = pl;
          if (from0 == null) return;
          VASSAL.chat.ui.SynchAction.clearSynchRoom(); gm.getGameState().setModified(false);
          new VASSAL.chat.ui.SynchAction(from0, s).actionPerformed(null);
          ev("PULL\t" + from0.getName() + "\t" + r.getName() + "\t" + r.getPlayerList().size());
        });
      }
    }
    if (m.game() == null || m.game().historySize() != from) { ev("FAIL\tno start position: " + (m.game() == null ? "none" : m.game().historySize())); Thread.sleep(500); Runtime.getRuntime().halt(3); }
    Thread.sleep(1500);
    if (!seat.equals("OBS")) {
      String choice = rosterChoice(seat);
      SwingUtilities.invokeAndWait(() -> { try { Method c = CCAUEModule.class.getDeclaredMethod("claimSide", String.class); c.setAccessible(true); c.invoke(m, choice); } catch (Exception e) { e.printStackTrace(CCAHarness.log); } });
    }
    Thread.sleep(1500); CCAHarness.idle();
    ev("SEATED\t" + VASSAL.build.module.PlayerRoster.getMySide() + "\t" + m.seats(ccue.engine.Side.TOP) + "/" + m.seats(ccue.engine.Side.BOTTOM));
    // everyone in and seated before the first step
    new File(dir, "ready-" + seat.replace(':', '_')).createNewFile();
    long tr = ms(); while (ms() - tr < 300000) { File[] r = dir.listFiles((d, n) -> n.startsWith("ready-")); if (r != null && r.length >= clients) break; Thread.sleep(300); }
    Thread.sleep(3000);

    // the screen thread: its id (processor time) and a heartbeat every 10 ms (a late beat is a freeze)
    final long[] edt = new long[1]; SwingUtilities.invokeAndWait(() -> edt[0] = Thread.currentThread().getId());
    ThreadMXBean tmx = ManagementFactory.getThreadMXBean();
    final long cpu0 = tmx.getThreadCpuTime(edt[0]);
    ev("START\t" + ms() + "\t" + cpu0);
    AtomicBoolean running = new AtomicBoolean(true);
    Thread beat = new Thread(() -> {
      while (running.get()) {
        final long sent = System.nanoTime();
        try { SwingUtilities.invokeAndWait(() -> { long late = (System.nanoTime() - sent) / 1_000_000; if (late >= 50) ev("FREEZE\t" + (ms() - late) + "\t" + late); }); Thread.sleep(10); }
        catch (Exception e) { return; }
      }
    }, "bench-beat"); beat.setDaemon(true); beat.start();
    // steps as they land here, and when the screen is free again after each
    final AtomicInteger seen = new AtomicInteger(m.game().historySize());
    Thread watch = new Thread(() -> {
      while (running.get()) {
        try {
          Game g = m.game(); int h = g == null ? 0 : g.historySize(), s0 = seen.get();
          if (h < s0) { ev("RESET\t" + ms() + "\t" + s0 + "\t" + h); seen.set(h); }
          else if (h > s0) {
            long t = ms(); for (int i = s0; i < h; i++) ev("LAND\t" + i + "\t" + t);
            final int last = h - 1; seen.set(h);
            SwingUtilities.invokeLater(() -> SwingUtilities.invokeLater(() -> ev("FREE\t" + last + "\t" + ms() + "\t" + tmx.getThreadCpuTime(edt[0]))));
          }
          Thread.sleep(2);
        } catch (Exception e) { }
      }
    }, "bench-watch"); watch.setDaemon(true); watch.start();

    // this seat's steps, in the table's order
    Set<String> present = new HashSet<>(Arrays.asList(System.getProperty("seats", seat).trim().split("\\s+")));
    int refused = 0;
    for (int i = from; i <= to; i++) {
      String[] st = plan.get(i);
      long tw = ms();
      while (m.game().historySize() < i && ms() - tw < 180000) { Thread.sleep(5); takeHandoff(m, dir, plan, i - 1, seat); }
      if (m.game().historySize() < i) { ev("FAIL\tstalled before step " + i + " at " + m.game().historySize() + "\t" + m.game().decision()); break; }
      if (!actor(st[1], present).equals(seat)) continue;
      if (m.game().historySize() > i) { ev("SKIP\t" + i); continue; }
      long pause = Math.max(minP, Math.min(maxP, (long) (Long.parseLong(st[2]) * scale)));
      Thread.sleep(pause);
      if (m.game().historySize() > i) { ev("AUTO\t" + i); continue; }   // the module took it itself (auto flags and the like)
      Action x = Action.decode(st[3]);
      final Action act = x.core().equals(st[3]) ? x : Action.decode(x.core());   // a roll: the seed is asked for again (the stand-in service)
      final String[] err = new String[1]; final long[] took = new long[2];
      long c0 = tmx.getThreadCpuTime(edt[0]);
      SwingUtilities.invokeAndWait(() -> { long s = ms(); try { m.act(act); } catch (RuntimeException e) { err[0] = String.valueOf(e.getMessage()); } took[0] = s; took[1] = ms(); });
      ev("ACT\t" + i + "\t" + took[0] + "\t" + took[1] + "\t" + (tmx.getThreadCpuTime(edt[0]) - c0) + (err[0] == null ? "" : "\tREFUSED " + err[0]));
      for (int k = 0; err[0] != null && k < 30 && m.game().historySize() == i; k++) {   // still finishing the last step here: try again
        Thread.sleep(500); err[0] = null;
        SwingUtilities.invokeAndWait(() -> { try { m.act(act); } catch (RuntimeException e) { err[0] = String.valueOf(e.getMessage()); } });
      }
      if (err[0] == null) continue;
      if (m.game().historySize() > i) { ev("AUTO\t" + i); continue; }
      refused++; ev("HANDOFF\t" + i + "\t" + err[0] + "\t" + m.game().decision() + "\t" + m.seats(ccue.engine.Side.TOP) + "/" + m.seats(ccue.engine.Side.BOTTOM));
      new File(dir, "handoff-" + i).createNewFile();   // the plan's seat could not take it: any seat that may, does
    }
    long tw = ms(); while (m.game().historySize() <= to && ms() - tw < 120000) Thread.sleep(50);
    Thread.sleep(3000);
    running.set(false);
    ev("END\t" + ms() + "\t" + tmx.getThreadCpuTime(edt[0]) + "\t" + m.game().historySize() + "\t" + String.join("\u0001", m.game().encodedHistory()).hashCode() + "\t" + refused);
    new File(dir, "done-" + seat.replace(':', '_')).createNewFile();
    Thread.sleep(500); Runtime.getRuntime().halt(0);
  }
  static final Set<Integer> tried = new HashSet<>();
  /** A step its own seat could not take (handoff file): taken here if this seat may act on it. */
  static void takeHandoff(CCAUEModule m, File dir, List<String[]> plan, int i, String seat) throws Exception {
    if (i < 0 || tried.contains(i) || m.game().historySize() != i || !new File(dir, "handoff-" + i).exists() || seat.equals("OBS")) return;
    tried.add(i);
    Action x = Action.decode(plan.get(i)[3]); final Action act = x.core().equals(plan.get(i)[3]) ? x : Action.decode(x.core());
    final String[] err = new String[1];
    SwingUtilities.invokeAndWait(() -> { Decision d = m.game().decision(); if (d == null || !m.canActOn(d)) { err[0] = "-"; return; } try { m.act(act); } catch (RuntimeException e) { err[0] = e.getMessage(); } });
    if (err[0] == null) ev("TOOK\t" + i + "\t" + ms() + "\t" + m.game().decision());
  }
  /** Who takes a step: its seat if someone holds it, else that army's Overall Commander (as the rules: he covers empty seats). */
  static String actor(String planSeat, Set<String> present) {
    if (present.contains(planSeat)) return planSeat;
    if (planSeat.indexOf(':') < 0) return "TOP:O";
    return planSeat.split(":")[0] + ":O";
  }
  /** The VASSAL side for a seat: Top / Top Left / Top Center / Top Right (the Overall Commander is the army's side). */
  static String rosterChoice(String seat) {
    String[] s = seat.split(":"); String army = s[0].equals("TOP") ? "Top" : "Bottom";
    switch (s[1]) { case "L": return army + " Left"; case "C": return army + " Center"; case "R": return army + " Right"; default: return army; }
  }
}
