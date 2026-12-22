// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.vassal;

import java.awt.*;
import java.io.*;
import java.util.*;
import java.util.List;
import javax.swing.*;

import VASSAL.build.GameModule;
import ccaue.engine.*;
import ccue.engine.Side;
import ccaue.ui.I18n;

/**
 * The live v4.3 bridge from the real module (Join › Legacy (v4.3) › Host a v4.3 game): this Vassal loads the CCA UE .vmod,
 * hosts a v4.3 room through {@link LegacyRooms.Run} (its hidden v4.3 player a child Java, as for a player), and plays its
 * own side's decisions with the random player through the module's act(), as clicks would; the v4.3 player is a second
 * hidden V4Room with -Dv4room.auto (started by the test script). Reports the steps made, the v4.3 player's steps that
 * came back, and anything refused.
 * <pre>xvfb-run java -Duser.home=&lt;home with the module's prefs&gt; -Dccaue.v4room.server=localhost:&lt;port&gt; -cp &lt;h&gt;:&lt;Vassal lib&gt;/*:&lt;vmod&gt;
 *   ccaue.vassal.BridgeUe &lt;UE vmod&gt; &lt;v4.3 vmod&gt; &lt;code&gt; &lt;TOP|BOTTOM&gt; &lt;room&gt; &lt;steps&gt; &lt;seconds&gt; [seed]</pre>
 */
public final class BridgeUe {
  static PrintStream log = System.out;
  public static void main(String[] a) throws Exception {
    System.setProperty("ccaue.testReports", "off");
    String vmod = a[0], v4 = a[1], code = a[2], room = a[4]; Side me = Side.valueOf(a[3]);
    int steps = Integer.parseInt(a[5]); long secs = Long.parseLong(a[6]); Random rnd = new Random(a.length > 7 ? Long.parseLong(a[7]) : 7);
    killDialogs();
    new Thread(() -> { try { VASSAL.launch.Player.main(new String[] { "--load", vmod }); } catch (Throwable t) { t.printStackTrace(log); } }).start();
    long t0 = System.currentTimeMillis();
    while (GameModule.getGameModule() == null || GameModule.getGameModule().getPlayerWindow() == null || !GameModule.getGameModule().getPlayerWindow().isVisible()) {
      Thread.sleep(300); if (System.currentTimeMillis() - t0 > 120000) { log.println("TIMEOUT loading"); Runtime.getRuntime().halt(2); }
    }
    Thread.sleep(3000);
    CCAUEModule m = CCAUEModule.getInstance();
    List<String> lines = Collections.synchronizedList(new ArrayList<>());
    LegacyRooms.Run.tap = l -> { lines.add(l); if (l.startsWith("V4ROOM ") && !l.startsWith("V4ROOM log ")) log.println("child: " + l); else if (l.contains("PROBLEM") || l.contains("Exception")) log.println("child: " + l); };
    LegacyRooms.Run[] run = new LegacyRooms.Run[1];
    SwingUtilities.invokeAndWait(() -> { run[0] = new LegacyRooms.Run(GameModule.getGameModule().getPlayerWindow(), new File(v4), room, me, code); run[0].start(); });
    int made = 0, refused = 0, came = 0; boolean dealt = false; String lastSeen = "", lastFail = null;
    t0 = System.currentTimeMillis();
    while (System.currentTimeMillis() - t0 < secs * 1000 && made < steps && !run[0].done) {
      Thread.sleep(700);
      synchronized (lines) { for (String l : lines) if (l.startsWith("V4ROOM act ")) came++; lines.clear(); }
      // the deal: once the other player is in the room and the battle is the UE player's to begin
      if (!dealt && run[0].draw.isEnabled()) {
        Game g = m.game;
        if (g != null && g.active() == me) { Thread.sleep(20000); SwingUtilities.invokeAndWait(() -> run[0].draw.doClick()); dealt = true; log.println("pressed Deal the hands"); }
      }
      if (CCAUEModule.bridgeWaiting || CCAUEModule.bridgeOut == null) continue;
      final int[] r = { 0 };
      SwingUtilities.invokeAndWait(() -> {
        Game g = m.game; if (g == null) return;
        Decision d = g.decision();
        if (d == null || d.side == null || !m.canActOn(d) || g.phase() == Game.Phase.OVER) return;
        Game c = g.copy(); if (c == null) return;
        ccaue.engine.Action x = new RandomPlayer(rnd).choose(c);
        if (x == null) return;
        if (Boolean.getBoolean("bridge.fs") && d.kind == Decision.Kind.RESPOND && g.active() != d.side && d.options.contains("FIRST_STRIKE")) x = new ccaue.engine.Action(ccaue.engine.Action.Type.RESPOND, "FIRST_STRIKE");   // (-Dbridge.fs=true: whenever it can)
        if (x.type == ccaue.engine.Action.Type.RESPOND && String.valueOf(x.arg(0)).startsWith("FIRST_STRIKE") && g.active() != d.side) { fsPlayed++; log.println("plays First Strike against the v4.3 attack"); }
        try { m.act(x); r[0] = 1; } catch (RuntimeException e) { r[0] = -1; log.println("refused " + x.encode() + ": " + e.getMessage()); }
        // now and then the step taken back at once (-Dbridge.undo=chance), as the Back button does, when it may be
        if (r[0] == 1 && rnd.nextDouble() < UNDO && m.canUndo()) { int n = m.game.historySize(); m.requestUndo(); undos++; log.println("pressed Back at " + n); }
      });
      if (r[0] == 1) made++; else if (r[0] < 0) refused++;
      String now = m.game == null ? "" : m.game.historySize() + " " + m.game.decision();
      if (!now.equals(lastSeen)) {
        lastSeen = now; log.println("UE game: " + now);
        try (PrintWriter w = new PrintWriter("ue-history.txt", "UTF-8")) { if (m.game != null) for (String h : m.game.encodedHistory()) w.println(h); }
      }
      String rf = m.receiveFailed; if (rf != null && !rf.equals(lastFail)) { lastFail = rf; log.println("RECEIVE FAILED: " + rf); }
    }
    log.println("BRIDGEUE First Strikes " + fsPlayed + ", Backs " + undos);
    log.println("BRIDGEUE made " + made + " steps, " + came + " v4.3 steps came back, " + refused + " refused, history " + (m.game == null ? 0 : m.game.historySize()));
    try (PrintWriter w = new PrintWriter(a[4].replaceAll("\\W", "_") + "-ue-history.txt", "UTF-8")) { if (m.game != null) for (String h : m.game.encodedHistory()) w.println(h); }
    SwingUtilities.invokeAndWait(() -> run[0].stop());
    for (int i = 0; i < 60 && !run[0].done; i++) Thread.sleep(500);
    System.out.flush();
    Runtime.getRuntime().halt(0);
  }

  static final double UNDO = Double.parseDouble(System.getProperty("bridge.undo", "0.1"));
  static int fsPlayed, undos;

  /** Closes Vassal's and the module's dialogs as they come (not the room window). */
  static void killDialogs() {
    Thread t = new Thread(() -> {
      while (true) {
        try {
          Thread.sleep(400);
          for (Window w : Window.getWindows()) if (w instanceof JDialog && w.isVisible()) {
            JDialog d = (JDialog) w;
            if (String.valueOf(d.getTitle()).startsWith(I18n.t("ui.v4room.title"))) continue;
            log.println("DIALOG: '" + d.getTitle() + "'");
            List<JButton> bs = new ArrayList<>(); buttons(d.getContentPane(), bs);
            JButton pick = null;
            for (JButton b : bs) { String bt = String.valueOf(b.getText()); if (bt.matches("(?i)ok|finish|yes|close|continue|not now")) { pick = b; break; } }
            final JButton p = pick;
            SwingUtilities.invokeLater(() -> { if (p != null) p.doClick(); else d.dispose(); });
            Thread.sleep(500);
          }
        } catch (Throwable e) { }
      }
    });
    t.setDaemon(true); t.start();
  }
  static void buttons(Container c, List<JButton> out) { for (Component k : c.getComponents()) { if (k instanceof JButton) out.add((JButton) k); if (k instanceof Container) buttons((Container) k, out); } }
}
