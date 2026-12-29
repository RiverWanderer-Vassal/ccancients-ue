// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.vassal;

import java.awt.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.swing.*;

import VASSAL.build.GameModule;
import ccaue.legacy.V4Log;
import ccaue.legacy.V4Replay;
import ccaue.ui.I18n;
import ccue.engine.Side;
import ccue.legacy.V4Child;

/**
 * Join › Legacy (v4.3) › Watch (as CCN's V4Watch; Mark's CCM/CCA level-up, 29 Dec 2026): UE's hidden v4.3 player
 * ({@link V4Room} with -Dv4room.watch) goes into a room of the classic CCA v4.3 module as an observer and keeps what the
 * room plays in v4.3's own log; each time the game moves on, the classic-log reader (V4Replay, as for imported logs) reads
 * it, and this window shows the turns read and, turn by turn, anything the rules don't allow (a watcher who came in
 * later does not see the hands, so a card swapped into a hand to match the log is not listed). Stop (or closing the
 * window) takes the hidden player out of the room and keeps the room's game as a v4.3 log in the module's log folder.
 */
final class V4Watch {
  private V4Watch() { }

  /** One watch: the hidden player's process, its window and the reader. */
  static final class Run {
    final Component owner; final File v4; final String room;
    final JDialog win; final JTextArea status = area(2), notes = area(14);
    final ccue.ui.ReadableButton halt = new ccue.ui.ReadableButton(I18n.t("ui.v4watch.stop"));
    Path home, out, stop; Process proc; volatile boolean done;
    /** The battle, once the log names it (V4Replay.identify). */
    String code;

    Run(Component owner, File v4, String room) {
      this.owner = owner; this.v4 = v4; this.room = room;
      Window w = owner instanceof Window ? (Window) owner : owner == null ? null : SwingUtilities.getWindowAncestor(owner);
      win = new JDialog(w, I18n.t("ui.v4watch.title") + " — " + room, Dialog.ModalityType.MODELESS);
      halt.addActionListener(e -> stop());
      JPanel c = new JPanel(new BorderLayout(0, 8)); c.setBorder(BorderFactory.createEmptyBorder(12, 14, 12, 14));
      c.add(status, BorderLayout.NORTH);
      JScrollPane sp = new JScrollPane(notes); sp.setPreferredSize(new Dimension(560, 300)); c.add(sp, BorderLayout.CENTER);
      ccue.ui.ReadableButton logs = new ccue.ui.ReadableButton(I18n.t("ui.v4watch.showLog"));
      logs.addActionListener(e -> {
        File dir = folder(); dir.mkdirs();
        try { Desktop.getDesktop().open(dir); } catch (Exception x) { show(dir.toString()); }
      });
      JPanel south = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0)); south.add(logs); south.add(halt); c.add(south, BorderLayout.SOUTH);
      win.setContentPane(c); win.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
      win.addWindowListener(new java.awt.event.WindowAdapter() { @Override public void windowClosing(java.awt.event.WindowEvent e) { stop(); } });
      win.pack(); win.setLocationRelativeTo(w);
      if (w != null && w.isShowing()) { Rectangle r = w.getBounds(); win.setLocation(Math.max(r.x, r.x + r.width - win.getWidth() - 24), r.y + 64); }
      status.setText(I18n.t("ui.v4watch.connecting"));
    }

    static File folder() { return new File(AutoLog.base(), "v4.3 rooms"); }

    static JTextArea area(int rows) {
      JTextArea a = new JTextArea(rows, 50); a.setLineWrap(true); a.setWrapStyleWord(true); a.setEditable(false); a.setOpaque(false);
      return a;
    }

    void start() {
      win.setVisible(true);
      Thread t = new Thread(this::run, "ccaue-v4-watch"); t.setDaemon(true); t.start();
    }

    void run() {
      String fail = null;
      try {
        home = Files.createTempDirectory("ccaue-v4watch-");
        out = home.resolve("room.vlog"); stop = home.resolve("stop");
        String ue = GameModule.getGameModule().getDataArchive().getName();
        Object me = GameModule.getGameModule().getPrefs().getValue(GameModule.REAL_NAME);
        String player = me == null || String.valueOf(me).trim().isEmpty() ? "UE player" : String.valueOf(me).trim();
        List<String> props = new ArrayList<>(Collections.singletonList("-Dv4room.watch=true"));
        Object pw = GameModule.getGameModule().getPrefs().getValue(GameModule.SECRET_NAME);
        if (pw != null && !String.valueOf(pw).isEmpty()) {   // (to the hidden player in a file it reads once and deletes; never printed)
          Path sf = home.resolve("secret");
          Files.write(sf, String.valueOf(pw).getBytes(StandardCharsets.UTF_8));
          try { Files.setPosixFilePermissions(sf, java.nio.file.attribute.PosixFilePermissions.fromString("rw-------")); } catch (UnsupportedOperationException | IOException ignored) { }
          props.add("-Dv4room.secretFile=" + sf);
        }
        String alt = System.getProperty("ccaue.v4room.server");   // a private server ("host:port"), for tests
        if (alt != null) props.add("-Dv4room.server=" + alt);
        List<String> cmd = V4Child.command(home, ue, "ccaue/vassal/hush/", "ccaue.vassal.V4Room", props, v4.toString(), player, room, out.toString(), stop.toString());
        ProcessBuilder pb = new ProcessBuilder(cmd).redirectErrorStream(true);
        pb.environment().put("APPDATA", home.resolve("AppData").toString());
        proc = pb.start();
        Runtime.getRuntime().addShutdownHook(new Thread(() -> { if (proc.isAlive()) proc.destroy(); }));
        try (BufferedReader in = new BufferedReader(new InputStreamReader(proc.getInputStream(), StandardCharsets.UTF_8))) {
          for (String l; (l = in.readLine()) != null; ) {
            java.util.function.Consumer<String> tp = tap; if (tp != null) tp.accept(l);
            if (!l.startsWith("V4ROOM ")) continue;
            String x = l.substring(7);
            if (x.startsWith("FAILED ")) fail = x.substring(7);
            else if (x.startsWith("joined ")) show(I18n.t("ui.v4watch.joined", room));
            else if (x.startsWith("loading")) show(I18n.t("ui.v4watch.loading", room));
            else if (x.startsWith("synched")) show(I18n.t("ui.v4watch.waiting", room));
            else if (x.startsWith("log ")) read();
          }
        }
        proc.waitFor();
      } catch (Exception e) { fail = String.valueOf(e.getMessage()); }
      finish(fail);
    }
    /** For tests: every line the hidden v4.3 player writes. */
    static volatile java.util.function.Consumer<String> tap;

    /** The log so far, read by the classic-log reader; the turns and what the rules don't allow shown. */
    void read() {
      try {
        if (!Files.isRegularFile(out)) return;   // nothing played since joining: Vassal writes no log until the first move
        V4Log log = V4Log.read(Files.readAllBytes(out));
        if (code == null) code = V4Replay.identify(log, ccaue.ui.Scenarios.all());
        if (code == null) { show(I18n.t("ui.v4room.notBattle")); return; }
        V4Replay.Result r = V4Replay.run(log, code, ccaue.ui.Scenarios.text(code));
        String body = notes(r);
        String head = r.turns == 0 ? I18n.t("ui.v4watch.waiting", room) : I18n.t("ui.v4watch.watching", room, r.turns);
        SwingUtilities.invokeLater(() -> { status.setText(head); notes.setText(body); notes.setCaretPosition(0); });
      } catch (Exception | LinkageError e) { show(I18n.t("ui.v4watch.failed", String.valueOf(e.getMessage()))); }
    }

    /** The reader's notes as a player reads them: turn, the army's name, what the rules don't allow (no hexes, no numbers). */
    static String notes(V4Replay.Result r) {
      StringBuilder b = new StringBuilder(); String last = null;
      for (String n : r.notes) {
        String s = note(r, n);
        if (s == null || s.equals(last)) continue;
        b.append(s).append('\n'); last = s;
      }
      return b.length() == 0 ? I18n.t("ui.v4watch.none") : b.toString();
    }
    static final Pattern TURN = Pattern.compile("^T(\\d+) (TOP|BOTTOM): (.*)$");
    static String note(V4Replay.Result r, String n) {
      Matcher m = TURN.matcher(n);
      if (!m.matches()) return null;
      if (r.lastOpen != null && n.startsWith(r.lastOpen + ":")) return null;   // the turn still being played: judged once it is over
      if (r.firstPartial != null && n.startsWith(r.firstPartial + ":")) return null;   // came in part-way through that turn
      String text = m.group(3), what;
      if (text.startsWith("move ") && text.contains("not a legal move")) what = "move";
      else if (text.startsWith("roll ") && text.contains("no attack the rules allow")) what = "attack";
      else if (text.startsWith("roll not used")) what = "unused";
      else if (text.startsWith("short roll") || text.startsWith("short battle back")) what = "short";
      else if (text.startsWith("no card played")) what = "noCard";
      else return null;
      String army = m.group(2);
      try { if (r.scenario != null) army = r.scenario.sideName.get(Side.valueOf(m.group(2))); } catch (RuntimeException ignored) { }
      String name = army == null ? m.group(2) : I18n.text().rawOr("army." + army, army);
      return I18n.t("ui.v4watch.turn", m.group(1), name, I18n.t("ui.v4watch." + what));
    }

    void show(String s) { SwingUtilities.invokeLater(() -> status.setText(s)); }

    volatile boolean leaving;
    void stop() {
      if (done) { win.dispose(); return; }
      try { if (stop != null) Files.write(stop, new byte[0]); } catch (IOException ignored) { }
      if (proc == null) { done = true; win.dispose(); return; }
      if (!leaving) { leaving = true; halt.setEnabled(false); show(I18n.t("ui.v4watch.stopping")); }
    }

    void finish(String fail) {
      done = true;
      String saved = null;
      try {
        if (out != null && Files.isRegularFile(out)) {   // the room's game, kept as a v4.3 log
          File dir = folder(); dir.mkdirs();
          String stamp = new SimpleDateFormat("yyyy-MM-dd HH-mm").format(new Date());
          File f = new File(dir, room.replaceAll("[\\\\/:*?\"<>|]", "_") + " " + stamp + ".vlog");
          Files.copy(out, f.toPath(), StandardCopyOption.REPLACE_EXISTING);
          saved = f.toString();
        }
      } catch (IOException e) { if (fail == null) fail = String.valueOf(e.getMessage()); }
      if (home != null) V4Child.deleteTree(home.toFile());
      final String why = fail, where = saved;
      SwingUtilities.invokeLater(() -> {
        if (where != null) GameModule.getGameModule().warn(I18n.t("ui.v4watch.saved", where));
        if (why != null) { status.setText(I18n.t("ui.v4watch.failed", why)); halt.setText(I18n.t("ui.module.close")); halt.setEnabled(true); win.setVisible(true); win.toFront(); return; }
        if (leaving) { win.dispose(); return; }
        status.setText(where != null ? I18n.t("ui.v4watch.saved", where) : I18n.t("ui.v4watch.ended"));
        halt.setText(I18n.t("ui.module.close")); halt.setEnabled(true);
      });
    }
  }
}
