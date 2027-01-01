// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.vassal;

import VASSAL.build.GameModule;
import VASSAL.chat.ChatServerConnection;
import VASSAL.chat.Room;
import ccaue.engine.*;
import ccaue.engine.Action;
import ccue.engine.Side;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.List;
import javax.swing.*;

/**
 * Catch-up between two real copies of the module on a local Vassal server (coordinator, 1 Jan 2027: "Catch-up works in
 * real Vassal, including the other player agreeing"). Varrobot plays both sides, each on its own computer. At the first
 * useful catch-up point the side whose turn has just ended presses More… › Catch-up (the real menu item), gives a
 * reason, and the other player is asked: the first time they decline, the second time they agree. Then the catching-up
 * side plays on under its last card, ends its turn, and the game goes on to its end. Both computers must end the same.
 *   java -cp "$V/*" VASSAL.chat.node.Server -port 5072 -URL null
 *   xvfb-run -a java -Duser.home=H1 -cp "out:build/mod:$V/*" ccaue.vassal.CatchUpOnlineCheck host <vmod> <out> 5072 <code>
 *   xvfb-run -a java -Duser.home=H2 ... join <vmod> <out> 5072 <code>
 */
public final class CatchUpOnlineCheck {
  static PrintStream log; static String out, role; static int fails; static int asked;
  static final List<String> askTexts = Collections.synchronizedList(new ArrayList<>());
  static void check(boolean ok, String what) { log.println((ok ? "ok    " : "FAIL  ") + what); if (!ok) fails++; }
  static boolean on(String f) { return new File(out, f).exists(); }
  static void mark(String f) throws IOException { new File(out, f).createNewFile(); }
  static void both(String f, int secs) throws Exception { mark(f + "-" + role); for (int i = 0; i < secs * 4 && !(on(f + "-host") && on(f + "-join")); i++) Thread.sleep(250); }

  public static void main(String[] a) throws Exception {
    if (System.getProperty("ccaue.testReports") == null) System.setProperty("ccaue.testReports", "off");
    role = a[0]; String vmod = a[1]; out = a[2]; int port = Integer.parseInt(a[3]); String code = a[4];
    new File(out).mkdirs(); log = new PrintStream(new FileOutputStream(out + "/" + role + ".log"), true, "UTF-8");
    try { run(vmod, port, code, role.equals("host")); } catch (Throwable t) { t.printStackTrace(log); fails++; }
    log.println(fails == 0 ? "ALL OK" : "FAILURES " + fails); Thread.sleep(500); Runtime.getRuntime().halt(fails == 0 ? 0 : 1);
  }

  static void run(String vmod, int port, String code, boolean host) throws Exception {
    dialogs();
    new Thread(() -> { try { VASSAL.launch.Player.main(new String[] { "--load", vmod }); } catch (Throwable t) { t.printStackTrace(log); } }).start();
    long t0 = System.currentTimeMillis();
    while (GameModule.getGameModule() == null || GameModule.getGameModule().getPlayerWindow() == null || !GameModule.getGameModule().getPlayerWindow().isVisible()) { Thread.sleep(300); if (System.currentTimeMillis() - t0 > 120000) throw new IllegalStateException("the module did not open"); }
    GameModule gm = GameModule.getGameModule(); CCAUEModule m = CCAUEModule.getInstance();
    String who = host ? "Mark" : "Nick";
    SwingUtilities.invokeAndWait(() -> { gm.getPrefs().setValue(GameModule.REAL_NAME, who); gm.getPrefs().setValue(GameModule.SECRET_NAME, who + "-pw"); GameModule.setUserId(who + "-pw");
      gm.getPlayerWindow().setSize(1440, 875);
      Properties p = new Properties(); p.setProperty(VASSAL.chat.ChatServerFactory.TYPE_KEY, VASSAL.chat.node.PrivateNodeClientFactory.PRIVATE_TYPE);
      p.setProperty(VASSAL.chat.node.NodeClientFactory.NODE_HOST, "localhost"); p.setProperty(VASSAL.chat.node.NodeClientFactory.NODE_PORT, String.valueOf(port));
      VASSAL.chat.ServerAddressBook.getInstance().setCurrentServer(p); });
    Thread.sleep(2500); idle();
    signIn(who);   // two-player games need a Discord sign-in: this test stands one in locally (no service is reached)
    Set<String> opts = new TreeSet<>();
    if (host) {
      SwingUtilities.invokeAndWait(() -> gm.getGameState().setup(true)); idle();
      SwingUtilities.invokeAndWait(() -> { m.claimSide("Bottom"); m.startNew(code, opts); m.setup.whereNext(ccaue.ui.ScenarioBrowser.ONLINE); });
      long tw = System.currentTimeMillis();
      while (System.currentTimeMillis() - tw < 30000) { Room r = room(gm); if (r != null && r.getName().startsWith("CCAUE ")) break; Thread.sleep(300); }
      log.println("hosted in room " + (room(gm) == null ? null : room(gm).getName()));
      tw = System.currentTimeMillis();
      while (th(m) == null && System.currentTimeMillis() - tw < 20000) Thread.sleep(300);
      if (th(m) != null) {
        while (System.currentTimeMillis() - tw < 120000 && th(m).record().rows.size() < 2) Thread.sleep(500);
        SwingUtilities.invokeAndWait(() -> { th(m).request(ccue.table.TableMsg.Kind.LAYOUT, "1", "1"); th(m).request(ccue.table.TableMsg.Kind.READY, "1"); });
        while (System.currentTimeMillis() - tw < 120000 && !th(m).canStart()) Thread.sleep(500);
        SwingUtilities.invokeAndWait(() -> th(m).request(ccue.table.TableMsg.Kind.START)); Thread.sleep(2500);
        log.println("table started " + th(m).record().started);
      }
      for (int i = 0; i < 40 && !m.mayStart(); i++) Thread.sleep(500);
      if (m.mayStart() && m.game().historySize() == 0) SwingUtilities.invokeAndWait(() -> m.startGame());
    } else {
      List<Room> rooms = new ArrayList<>(); long tw = System.currentTimeMillis();
      SwingUtilities.invokeAndWait(() -> Lobby.connect(() -> { }));
      while (System.currentTimeMillis() - tw < 90000) {
        @SuppressWarnings("unchecked") final List<Room>[] got = new List[1];
        SwingUtilities.invokeAndWait(() -> got[0] = Lobby.rooms());
        rooms = got[0]; if (rooms != null && !rooms.isEmpty()) break; Thread.sleep(500);
      }
      if (rooms == null || rooms.isEmpty()) { check(false, "a room to join"); return; }
      Room r0 = rooms.get(0);
      SwingUtilities.invokeAndWait(() -> { m.skipVassalSidePrompt(); m.seatOffer = true; ((ChatServerConnection) gm.getServer()).setRoom(r0); });
      tw = System.currentTimeMillis();
      while (System.currentTimeMillis() - tw < 30000 && m.game() == null) Thread.sleep(300);
      for (int i = 0; i < 50 && th(m) == null; i++) Thread.sleep(300);
      if (th(m) != null) {
        long tt = System.currentTimeMillis();
        while (System.currentTimeMillis() - tt < 60000 && (th(m).record().row(th(m).myTag()) == null || !th(m).record().row(th(m).myTag()).seated())) Thread.sleep(300);
        SwingUtilities.invokeAndWait(() -> th(m).request(ccue.table.TableMsg.Kind.READY, "1"));
        while (System.currentTimeMillis() - tt < 60000 && !th(m).record().started) Thread.sleep(300);
      } else SwingUtilities.invokeAndWait(() -> m.claimSide("Top"));
      Thread.sleep(3000);
      if (m.mayStart() && m.game().historySize() == 0) SwingUtilities.invokeAndWait(() -> m.startGame());
    }
    for (int i = 0; i < 360 && (m.game() == null || m.game().historySize() == 0); i++) Thread.sleep(250);
    Side me = m.mySide();
    check(m.game() != null && me != null && !m.game().hiddenHands(), "the game is on, open hands (" + (m.game() == null ? null : m.game().historySize() + " actions, my side " + me) + ")");
    if (m.game() == null || me == null) return;
    int[] n = play(m, me, host);
    log.println("PLAYED " + n[0] + " actions here, " + n[1] + " refused, " + m.game().historySize() + " in the game, " + m.game().phase());
    check(n[1] == 0, "no step refused");
    check(m.game().phase() == Game.Phase.OVER, "the game was played to its end");
    String logText = String.join("\n", m.game().log());
    check(logText.contains("catches up on its last turn"), "the log records the catch-up");
    check(logText.contains("catch-up ended"), "the log records its end");
    if (host) {
      check(on("declined-seen"), "the first request was declined, and nothing changed");
      check(on("caughtup-here"), "this side caught up, playing under its last card");
    } else {
      check(asked >= 2, "this player was asked twice (" + asked + ")");
      for (String t : askTexts) check(t.contains("Catch-up:") && !t.contains("CATCHUP"), "the question is in words: " + t.replace('\n', ' '));
      check(on("caughtup-seen"), "this computer saw the other side catching up");
    }
    both("over", 120); Thread.sleep(2500);
    write("end-" + role, new StringBuilder(String.join("\n", m.game().encodedHistory()))); both("ended", 60);
    check(read("end-host").equals(read("end-join")), "both computers end with the same game");
  }

  /** Plays this side to the end. The host asks for the catch-up at useful points (declined once, then agreed); the join
   *  side holds its card at each such point until the host has decided. */
  static int[] play(CCAUEModule m, Side me, boolean host) throws Exception {
    HeuristicBot bot = new HeuristicBot(); Random r = new Random(host ? 1 : 2); RandomPlayer rp = new RandomPlayer(r);
    int[] n = new int[2]; long quiet = System.currentTimeMillis(); int seen = -1; int[] requests = { 0 }; boolean[] waiting = { false };
    long end = System.currentTimeMillis() + 1500 * 1000L;
    while (System.currentTimeMillis() < end && m.game().phase() != Game.Phase.OVER) {
      int[] st = { 0 };
      SwingUtilities.invokeAndWait(() -> {
        Game g = m.game(); Decision d = g.decision();
        if (g.catchingUp()) { try { if (host && d != null && d.side == me) mark("caughtup-here"); else if (!host) mark("caughtup-seen"); } catch (IOException e) { } }
        if (waiting[0]) return;
        boolean point = d != null && d.side == me.other() && d.kind == Decision.Kind.PLAY_CARD && g.catchUpAvailable() && g.catchUpUseful();
        String f = "cu-" + g.historySize();
        if (host && point && !on(f)) {
          if (requests[0] < 2) {
            ccue.ui.InGameRules.Host h = hostOf(m, g);
            JMenuItem it = ccue.ui.InGameRules.catchUp(h);
            if (it == null || !it.isEnabled()) { log.println("menu item missing or greyed at " + g.historySize() + ": " + it); try { mark(f); } catch (IOException e) { } return; }
            log.println("REQUEST catch-up at " + g.historySize() + ": '" + it.getText() + "'");
            requests[0]++; waiting[0] = true; int h0 = g.historySize(), req = requests[0];
            SwingUtilities.invokeLater(() -> it.doClick());
            new Thread(() -> { try {   // wait for the answer: declined (nothing changes) or agreed (the game moves on)
              for (int i = 0; i < 240 && m.pendingOverrides.isEmpty(); i++) Thread.sleep(250);
              for (int i = 0; i < 240 && !m.pendingOverrides.isEmpty(); i++) Thread.sleep(250);
              Thread.sleep(1500);
              if (req == 1) { if (m.game().historySize() == h0 && !m.game().catchingUp()) mark("declined-seen"); log.println("after the first request: " + m.game().historySize() + " actions, catching up " + m.game().catchingUp()); }
              else log.println("after the second request: " + m.game().historySize() + " actions, catching up " + m.game().catchingUp());
              if (req == 1) mark("cu-" + h0); else mark(f);
            } catch (Exception e) { e.printStackTrace(log); } finally { waiting[0] = false; } }).start();
            return;
          }
          try { mark(f); } catch (IOException e) { }
          return;
        }
        if (d == null || !m.canAct(d.side) || m.serviceBusy || !m.rollPending.isEmpty() || !m.awaitingCommit.isEmpty() || m.server.playingBack() || !m.pendingOverrides.isEmpty()) return;
        if (!host && d.side == me && d.kind == Decision.Kind.PLAY_CARD && g.catchUpAvailable() && g.catchUpUseful() && !on(f)) return;   // the other player may ask first
        Action x = null;
        for (int i = 0; i < 20 && x == null; i++) { Action y; try { y = i < 3 ? bot.choose(g, r) : rp.choose(g); } catch (RuntimeException e) { continue; } if (y != null && y.type != Action.Type.CONCEDE && y.type != Action.Type.OVERRIDE) x = y; }
        if (x == null) return;
        try { m.act(x); n[0]++; st[0] = 1; } catch (IllegalArgumentException e) { n[1]++; log.println("REFUSED " + x + " at " + d + ": " + e.getMessage()); }
      });
      int h = m.game().historySize(); if (h != seen) { if (h / 50 != seen / 50) log.println("at " + h + " actions, " + m.game().phase() + " " + new Date()); seen = h; quiet = System.currentTimeMillis(); }
      if (System.currentTimeMillis() - quiet > 90000) { check(false, "stuck at " + h + " actions: " + m.game().decision()); break; }
      Thread.sleep(st[0] == 1 ? 40 : 80);
    }
    Thread.sleep(3000);
    return n;
  }
  static void signIn(String who) throws Exception {
    SwingUtilities.invokeAndWait(() -> { try {
      byte[] seed = new byte[32]; new Random(who.hashCode()).nextBytes(seed);
      ccue.table.Identity id = ccue.table.Identity.fromSeed(seed);
      java.lang.reflect.Method st = ccue.vassal.AccountIdentity.class.getDeclaredMethod("store", String.class, ccue.table.Identity.class, boolean.class, String.class);
      st.setAccessible(true); st.invoke(ccue.vassal.AccountIdentity.get(), ccue.engine.Fair.hex(seed), id, true, who);
      log.println("signed in (stand-in) " + ccue.vassal.AccountIdentity.get().signedIn());
    } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); } });
  }
  static Side lastSide(Game g) { Decision d = g.decision(); return d == null ? null : d.side; }
  static ccue.ui.InGameRules.Host hostOf(CCAUEModule m, Game g) {
    try { java.lang.reflect.Method k = m.panel.getClass().getDeclaredMethod("inGameRules", Game.class); k.setAccessible(true); return (ccue.ui.InGameRules.Host) k.invoke(m.panel, g); }
    catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
  }

  static void idle() throws Exception { for (int i = 0; i < 6; i++) { SwingUtilities.invokeAndWait(() -> { }); Thread.sleep(150); } }
  static Room room(GameModule gm) { return gm.getServer() instanceof ChatServerConnection ? ((ChatServerConnection) gm.getServer()).getRoom() : null; }
  static ccue.table.TableHost th(CCAUEModule m) { return m.table == null ? null : m.table.host(); }
  static void write(String f, StringBuilder s) throws IOException { Files.write(Paths.get(out, f), s.toString().getBytes(StandardCharsets.UTF_8)); }
  static String read(String f) throws IOException { return new String(Files.readAllBytes(Paths.get(out, f)), StandardCharsets.UTF_8); }

  /** Answers dialogs: the reason box gets a reason; the other player's question is declined once, then agreed. */
  static void dialogs() {
    Thread t = new Thread(() -> {
      while (true) {
        try {
          Thread.sleep(300);
          for (java.awt.Window w : java.awt.Window.getWindows()) if (w instanceof JDialog && w.isVisible()) {
            JDialog d = (JDialog) w;
            if (Boolean.TRUE.equals(d.getRootPane().getClientProperty("ccaue.keep")) || Boolean.TRUE.equals(d.getRootPane().getClientProperty("ccue.keep"))) continue;
            List<JButton> bs = new ArrayList<>(); buttons(d.getContentPane(), bs);
            List<javax.swing.text.JTextComponent> fs = new ArrayList<>(); fields(d.getContentPane(), fs);
            StringBuilder sb = new StringBuilder(); for (JButton b : bs) sb.append("[").append(b.getText()).append("] ");
            StringBuilder tx = new StringBuilder(); texts(d.getContentPane(), tx); log.println("DIALOG: '" + d.getTitle() + "' " + sb + tx);
            if ("Table".equals(d.getTitle())) continue;
            boolean ask = tx.toString().contains("Do you agree?");
            String want = "(?i)ok|finish|yes|close|continue|no";
            if (ask) { asked++; askTexts.add(tx.toString()); want = asked == 1 ? "(?i)no" : "(?i)yes"; log.println("ANSWER " + (asked == 1 ? "No" : "Yes")); }
            for (javax.swing.text.JTextComponent f : fs) if (f.isEditable() && f.getText().isEmpty()) { SwingUtilities.invokeAndWait(() -> f.setText("I forgot my second move")); }
            JButton pick = null;
            for (JButton b : bs) { String bt = String.valueOf(b.getText()); if (bt.matches(want)) { pick = b; break; } }
            final JButton p = pick;
            SwingUtilities.invokeLater(() -> { if (p != null) p.doClick(); else d.dispose(); });
            Thread.sleep(700);
          }
        } catch (Throwable e) { }
      }
    });
    t.setDaemon(true); t.start();
  }
  static void texts(java.awt.Container c, StringBuilder sb) { for (java.awt.Component k : c.getComponents()) { if (k instanceof JLabel) sb.append(" | ").append(((JLabel) k).getText()); if (k instanceof javax.swing.text.JTextComponent) sb.append(" | ").append(((javax.swing.text.JTextComponent) k).getText()); if (k instanceof java.awt.Container) texts((java.awt.Container) k, sb); } }
  static void fields(java.awt.Container c, List<javax.swing.text.JTextComponent> out) { for (java.awt.Component k : c.getComponents()) { if (k instanceof JTextField) out.add((JTextField) k); if (k instanceof java.awt.Container) fields((java.awt.Container) k, out); } }
  static void buttons(java.awt.Container c, List<JButton> out) { for (java.awt.Component k : c.getComponents()) { if (k instanceof JButton) out.add((JButton) k); if (k instanceof java.awt.Container) buttons((java.awt.Container) k, out); } }
}
