// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.vassal;

import java.awt.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.List;
import javax.swing.*;

import VASSAL.build.GameModule;
import ccaue.engine.Game;
import ccaue.engine.Scenario;
import ccaue.ui.I18n;
import ccue.engine.Side;
import ccue.legacy.V4Child;
import ccue.legacy.V4RoomList;

/**
 * Join › Legacy (v4.3): CCA UE against a player of the classic CCA v4.3 module, in a v4.3 room on the Vassal server (Mark,
 * 21 Dec 2026: "kick it off for CCAUE / CCA v4.3 integration"; the CCA side of CCN's LegacyRooms and V4Watch). The UE player
 * hosts a v4.3 game (the room opened under v4.3's module name, the battle set up from v4.3's own New Game menu) or plays in
 * a room a v4.3 player opened; UE's hidden v4.3 player ({@link V4Room}, its own Java, out of sight) sits at the UE player's
 * seat there. The game is played on UE's board at boardgame pace: each player moves their own pieces, rolls their own
 * dice, takes their own hits and presses their own End Turn; nothing is assumed for the v4.3 player.
 */
final class LegacyRooms {
  private LegacyRooms() { }

  /** The module name the Vassal server files v4.3's rooms under. */
  static final String V43_NAME = "Commands & Colors Ancients";

  /** The v4.3 module: the one chosen here before, else the newest v4.3 in Vassal's module library; null if none. */
  static File v43Module() {
    String chosen = java.util.prefs.Preferences.userRoot().node("ccaue/v4room").get("module", null);
    if (chosen != null && v43Version(new File(chosen)) != null) return new File(chosen);
    File best = null; String bestVer = null;
    for (File f : libraryModules()) {
      String v = v43Version(f);
      if (v != null && (bestVer == null || v.compareTo(bestVer) > 0)) { best = f; bestVer = v; }
    }
    return best;
  }
  /** The module's version if it is a classic CCA v4.3 module (its moduledata; not UE), else null. */
  static String v43Version(File f) {
    if (f == null || !f.isFile() || !f.getName().toLowerCase(Locale.ROOT).endsWith(".vmod")) return null;
    try (java.util.zip.ZipFile z = new java.util.zip.ZipFile(f)) {
      java.util.zip.ZipEntry e = z.getEntry("moduledata"); if (e == null) return null;
      if (z.getEntry("ccaue/vassal/CCAUEModule.class") != null) return null;   // UE itself
      String md = new String(z.getInputStream(e).readAllBytes(), StandardCharsets.UTF_8);
      java.util.regex.Matcher n = java.util.regex.Pattern.compile("<name>([^<]*)</name>").matcher(md);
      java.util.regex.Matcher v = java.util.regex.Pattern.compile("<version>([^<]*)</version>").matcher(md);
      if (!n.find() || !V43_NAME.equals(n.group(1).trim()) || !v.find()) return null;
      String ver = v.group(1).trim();
      return ver.startsWith("4.3") ? ver : null;
    } catch (Exception e) { return null; }
  }
  /** The .vmod files in Vassal's module library (the Module Manager's list), read only. */
  static List<File> libraryModules() {
    List<File> out = new ArrayList<>();
    try {
      VASSAL.preferences.Prefs g = VASSAL.preferences.Prefs.getGlobalPrefs();
      for (String key : new String[] { "Modules", "modules" }) {
        String list = g.getStoredValue(key);
        if (list != null && !list.isEmpty()) for (String p : VASSAL.configure.StringArrayConfigurer.stringToArray(list)) if (p != null && !p.isEmpty()) out.add(new File(p));
      }
    } catch (Exception | LinkageError e) { /* no library known */ }
    return out;
  }
  /** The v4.3 module, asked for once if it is not in the library (and remembered). */
  static File v43ModuleOrAsk(Component owner) {
    File f = v43Module(); if (f != null) return f;
    JOptionPane.showMessageDialog(owner, I18n.t("ui.v4room.findModule"), I18n.t("ui.v4room.title"), JOptionPane.INFORMATION_MESSAGE);
    File c = ccue.ui.FilePicker.openOne(owner, I18n.t("ui.v4room.findModuleTitle"), null, I18n.t("ui.v4room.moduleFilter"), "vmod");
    if (c == null) return null;
    if (v43Version(c) == null) { JOptionPane.showMessageDialog(owner, I18n.t("ui.v4room.notV43", c.getName()), I18n.t("ui.v4room.title"), JOptionPane.WARNING_MESSAGE); return null; }
    java.util.prefs.Preferences.userRoot().node("ccaue/v4room").put("module", c.getAbsolutePath());
    return c;
  }

  /** A battle this module and the v4.3 module both have (a set-up in v4.3's New Game menu); Epic battles left out. */
  static final class Battle {
    final String code, name; final String[] sides = new String[2];
    Battle(Scenario sc) { code = sc.code; name = sc.name; sides[0] = sc.sideName.get(Side.TOP); sides[1] = sc.sideName.get(Side.BOTTOM); }
    @Override public String toString() { return code + "  " + name; }
  }
  static List<Battle> battles(File v4) {
    Set<String> setups = new HashSet<>();
    try (java.util.zip.ZipFile z = new java.util.zip.ZipFile(v4)) {
      for (Enumeration<? extends java.util.zip.ZipEntry> en = z.entries(); en.hasMoreElements(); ) {
        String n = en.nextElement().getName();
        if (!n.contains("/") && n.toLowerCase(Locale.ROOT).endsWith(".vsav")) setups.add(n.substring(0, n.length() - 5).toLowerCase(Locale.ROOT));
      }
    } catch (IOException e) { return new ArrayList<>(); }
    List<Battle> out = new ArrayList<>();
    for (Map.Entry<String, String> e : ccaue.ui.Scenarios.all().entrySet()) {
      if (!setups.contains(e.getKey().toLowerCase(Locale.ROOT))) continue;
      try {
        Scenario sc = Scenario.parse(e.getValue());
        if (new Game(sc, new Random(0)).board.isEpic()) continue;   // Epic v4.3 games are a later step
        out.add(new Battle(sc));
      } catch (RuntimeException ignored) { /* a battle UE cannot set up is left out */ }
    }
    return out;
  }

  /** The window: the v4.3 rooms open on the server, a room name typed in, the seat, and Play in this room / Host. */
  static void show(Component near) {
    Window w = near == null ? null : SwingUtilities.getWindowAncestor(near);
    if (ccue.ui.OneWindow.front("cca.lobby.legacy")) return;
    JDialog d = new JDialog(w, I18n.t("ui.v4room.title"), Dialog.ModalityType.MODELESS); ccue.ui.OneWindow.track("cca.lobby.legacy", d);
    DefaultListModel<V4RoomList.Row> rows = new DefaultListModel<>();
    JList<V4RoomList.Row> list = new JList<>(rows); list.setVisibleRowCount(8);
    list.setCellRenderer((l, r, i, sel, foc) -> {
      JLabel x = new JLabel(r.players.isEmpty() ? r.name : I18n.t("ui.v4room.row", r.name, String.join(", ", r.players)));
      x.setBorder(BorderFactory.createEmptyBorder(4, 6, 4, 6)); x.setOpaque(true); x.setBackground(sel ? new Color(0xc9d6f0) : Color.WHITE); return x;
    });
    JLabel state = new JLabel(I18n.t("ui.v4room.loading"));
    JTextField typed = new JTextField(18);
    JComboBox<String> seat = new JComboBox<>(new String[] { I18n.t("ui.v4room.seatTop"), I18n.t("ui.v4room.seatBottom") });
    seat.setSelectedIndex(1);
    JButton play = new ccue.ui.ReadableButton(I18n.t("ui.v4room.play")), host = new ccue.ui.ReadableButton(I18n.t("ui.v4room.host")), close = new ccue.ui.ReadableButton(I18n.t("ui.module.close"));
    play.setToolTipText(I18n.t("ui.v4room.playTip")); host.setToolTipText(I18n.t("ui.v4room.hostTip"));
    JButton watch = new ccue.ui.ReadableButton(I18n.t("ui.v4watch.button")); watch.setToolTipText(I18n.t("ui.v4watch.buttonTip"));
    watch.addActionListener(e -> {   // as an observer: its turns read as they are played (V4Watch, as CCN)
      String room = typed.getText().trim();
      if (room.isEmpty() && list.getSelectedValue() != null) room = list.getSelectedValue().name;
      if (room.isEmpty()) return;
      File v4 = v43ModuleOrAsk(d); if (v4 == null) return;
      d.dispose();
      new V4Watch.Run(near, v4, room).start();
    });
    play.addActionListener(e -> {
      String room = typed.getText().trim();
      if (room.isEmpty() && list.getSelectedValue() != null) room = list.getSelectedValue().name;
      if (room.isEmpty()) return;
      File v4 = v43ModuleOrAsk(d); if (v4 == null) return;
      d.dispose();
      new Run(near, v4, room, seat.getSelectedIndex() == 0 ? Side.TOP : Side.BOTTOM, null).start();
    });
    host.addActionListener(e -> {
      File v4 = v43ModuleOrAsk(d); if (v4 == null) return;
      Object[] h = askHost(d, v4); if (h == null) return;
      d.dispose();
      new Run(near, v4, (String) h[2], (Side) h[1], (String) h[0]).start();
    });
    close.addActionListener(e -> d.dispose());
    list.addListSelectionListener(e -> { if (!e.getValueIsAdjusting() && list.getSelectedValue() != null) typed.setText(""); });
    list.addMouseListener(new java.awt.event.MouseAdapter() { @Override public void mouseClicked(java.awt.event.MouseEvent e) { if (e.getClickCount() == 2) play.doClick(); } });
    Runnable fill = () -> new Thread(() -> {
      List<V4RoomList.Row> got;
      try { got = V4RoomList.rooms(V43_NAME); } catch (RuntimeException | LinkageError e) { got = null; }
      final List<V4RoomList.Row> r = got;
      SwingUtilities.invokeLater(() -> {
        V4RoomList.Row keep = list.getSelectedValue();
        rows.clear();
        if (r == null) { state.setText(I18n.t("ui.v4room.unreachable")); return; }
        for (V4RoomList.Row x : r) rows.addElement(x);
        state.setText(r.isEmpty() ? I18n.t("ui.v4room.none") : " ");
        if (keep != null) for (int i = 0; i < rows.size(); i++) if (rows.get(i).name.equals(keep.name)) list.setSelectedIndex(i);
      });
    }, "ccaue-legacy-rooms").start();
    fill.run();
    javax.swing.Timer t = new javax.swing.Timer(15000, e -> fill.run()); t.start();
    d.addWindowListener(new java.awt.event.WindowAdapter() { @Override public void windowClosed(java.awt.event.WindowEvent e) { t.stop(); } });

    JPanel p = new JPanel(new BorderLayout(8, 8)); p.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
    JPanel top = new JPanel(new BorderLayout(0, 4));
    top.add(new JLabel("<html><body style='width:480px'>" + I18n.t("ui.v4room.intro") + "</body></html>"), BorderLayout.NORTH); top.add(state, BorderLayout.SOUTH);
    p.add(top, BorderLayout.NORTH); p.add(new JScrollPane(list), BorderLayout.CENTER);
    JPanel south = new JPanel(new BorderLayout(0, 6));
    JPanel ask = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
    ask.add(new JLabel(I18n.t("ui.v4room.other"))); ask.add(typed); ask.add(new JLabel(I18n.t("ui.v4room.seat"))); ask.add(seat);
    JPanel b = new JPanel(new FlowLayout(FlowLayout.RIGHT)); b.add(host); b.add(watch); b.add(play); b.add(close);
    south.add(ask, BorderLayout.NORTH); south.add(b, BorderLayout.SOUTH);
    p.add(south, BorderLayout.SOUTH);
    d.setContentPane(p); d.pack(); d.setLocationRelativeTo(near);
    d.setVisible(true);
  }

  /** Which battle to host, the player's side and the room's name: {code, Side, room}, or null if cancelled. */
  static Object[] askHost(Component owner, File v4) {
    List<Battle> bs = battles(v4);
    if (bs.isEmpty()) { JOptionPane.showMessageDialog(owner, I18n.t("ui.v4room.noBattles"), I18n.t("ui.v4room.title"), JOptionPane.WARNING_MESSAGE); return null; }
    JComboBox<Battle> battle = new JComboBox<>(bs.toArray(new Battle[0])); battle.setMaximumRowCount(20);
    JComboBox<String> side = new JComboBox<>();
    JTextField room = new JTextField(24);
    Runnable fill = () -> {
      Battle x = (Battle) battle.getSelectedItem(); if (x == null) return;
      int keep = Math.max(0, side.getSelectedIndex());
      side.removeAllItems(); side.addItem(I18n.t("ui.v4room.army", x.sides[0], 1)); side.addItem(I18n.t("ui.v4room.army", x.sides[1], 2)); side.setSelectedIndex(keep);
      room.setText(x.name);
    };
    battle.addActionListener(e -> fill.run()); fill.run(); side.setSelectedIndex(1);
    JPanel p = new JPanel(new GridBagLayout());
    GridBagConstraints c = new GridBagConstraints();
    c.insets = new Insets(4, 4, 4, 4); c.anchor = GridBagConstraints.WEST; c.fill = GridBagConstraints.HORIZONTAL;
    String[] labels = { "ui.v4room.battle", "ui.v4room.side", "ui.v4room.room" };
    JComponent[] fields = { battle, side, room };
    for (int i = 0; i < labels.length; i++) {
      c.gridy = i; c.gridx = 0; c.weightx = 0; p.add(new JLabel(I18n.t(labels[i])), c);
      c.gridx = 1; c.weightx = 1; p.add(fields[i], c);
    }
    c.gridy = labels.length; c.gridx = 0; c.gridwidth = 2;
    p.add(new JLabel("<html><body style='width:420px'>" + I18n.t("ui.v4room.hostIntro") + "</body></html>"), c);
    if (JOptionPane.showConfirmDialog(owner, p, I18n.t("ui.v4room.hostTitle"), JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION) return null;
    Battle x = (Battle) battle.getSelectedItem(); String name = room.getText().trim();
    if (x == null || name.isEmpty()) return null;
    return new Object[] { x.code, side.getSelectedIndex() == 0 ? Side.TOP : Side.BOTTOM, name };
  }

  /** One game in a v4.3 room: the hidden v4.3 player's process, the little room window, and the bridge to UE's board. */
  static final class Run {
    final Component owner; final File v4; final String room, hostCode; final Side side;
    final JDialog win; final JLabel status = new JLabel(" "); final JTextArea notes = new JTextArea(6, 46);
    final ccue.ui.ReadableButton draw = new ccue.ui.ReadableButton(I18n.t("ui.v4room.draw")), leave = new ccue.ui.ReadableButton(I18n.t("ui.v4room.leave"));
    Path home, out, stop; Process proc; volatile boolean done, drew, begun, leaving;
    volatile PrintWriter toChild;
    /** Find an opponent (OfferWindow): the battle comes to UE's board, and UE's steps go to the room, only once this room
     *  is chosen (its v4.3 player arrived first); what the offer hears: the room open, who is in it, the end. */
    volatile boolean offer, chosen; volatile Path heldPreview;
    Runnable onOpen; java.util.function.Consumer<String> onPlayers, onEnd;
    /** This room's opponent arrived first: the battle on UE's board and UE's steps to the room from now on. */
    void chosen() {
      chosen = true;
      PrintWriter o = toChild; if (o != null) CCAUEModule.bridgeOut = enc -> { synchronized (o) { o.println("ACT " + enc); } };
      Path p = heldPreview; heldPreview = null;
      if (p != null) { CCAUEModule.bridgeWaiting = true; state(p, true); }
    }

    Run(Component owner, File v4, String room, Side side, String hostCode) {
      this.owner = owner; this.v4 = v4; this.room = room; this.side = side; this.hostCode = hostCode;
      Window w = owner instanceof Window ? (Window) owner : owner == null ? null : SwingUtilities.getWindowAncestor(owner);
      win = new JDialog(w, I18n.t("ui.v4room.title") + " — " + room, Dialog.ModalityType.MODELESS);
      notes.setLineWrap(true); notes.setWrapStyleWord(true); notes.setEditable(false);
      JPanel c = new JPanel(new BorderLayout(0, 8)); c.setBorder(BorderFactory.createEmptyBorder(12, 14, 12, 14));
      c.add(status, BorderLayout.NORTH); c.add(new JScrollPane(notes), BorderLayout.CENTER);
      JPanel south = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0)); south.add(draw); south.add(leave); c.add(south, BorderLayout.SOUTH);
      draw.setEnabled(false); draw.setToolTipText(I18n.t("ui.v4room.drawTip"));
      draw.addActionListener(e -> { PrintWriter o = toChild; if (o != null) { draw.setEnabled(false); drew = true; synchronized (o) { o.println("DRAW"); } } });
      leave.addActionListener(e -> stop());
      win.setContentPane(c); win.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
      win.addWindowListener(new java.awt.event.WindowAdapter() { @Override public void windowClosing(java.awt.event.WindowEvent e) { stop(); } });
      win.pack();
      if (w != null && w.isShowing()) { Rectangle r = w.getBounds(); win.setLocation(Math.max(r.x, r.x + r.width - win.getWidth() - 24), r.y + 64); }   // top right, off the battlefield (as CCN)
      show(I18n.t(hostCode != null ? "ui.v4room.opening" : "ui.v4room.joining", room));
    }

    void start() {
      win.setVisible(true);
      Thread t = new Thread(this::run, "ccaue-v4-room"); t.setDaemon(true); t.start();
    }

    void run() {
      String fail = null;
      try {
        home = Files.createTempDirectory("ccaue-v4room-");
        out = home.resolve("room.vlog"); stop = home.resolve("stop");
        String ue = GameModule.getGameModule().getDataArchive().getName();
        Object me = GameModule.getGameModule().getPrefs().getValue(GameModule.REAL_NAME);
        String player = me == null || String.valueOf(me).trim().isEmpty() ? "UE player" : String.valueOf(me).trim();
        List<String> props = new ArrayList<>(Collections.singletonList("-Dv4room.side=" + side.name()));
        // the player's Vassal password (their user id) goes to the hidden player in a file it reads once and deletes; never printed
        Object pw = GameModule.getGameModule().getPrefs().getValue(GameModule.SECRET_NAME);
        if (pw != null && !String.valueOf(pw).isEmpty()) {
          Path sf = home.resolve("secret");
          Files.write(sf, String.valueOf(pw).getBytes(StandardCharsets.UTF_8));
          try { Files.setPosixFilePermissions(sf, java.nio.file.attribute.PosixFilePermissions.fromString("rw-------")); } catch (UnsupportedOperationException | IOException ignored) { }
          props.add("-Dv4room.secretFile=" + sf);
        }
        if (hostCode != null) props.add("-Dv4room.host=" + hostCode);
        String alt = System.getProperty("ccaue.v4room.server");   // a private server ("host:port"), for tests
        if (alt != null) props.add("-Dv4room.server=" + alt);
        List<String> cmd = V4Child.command(home, ue, "ccaue/vassal/hush/", "ccaue.vassal.V4Room", props, v4.toString(), player, room, out.toString(), stop.toString());
        ProcessBuilder pb = new ProcessBuilder(cmd).redirectErrorStream(true);
        pb.environment().put("APPDATA", home.resolve("AppData").toString());
        proc = pb.start();
        PrintWriter pw2 = new PrintWriter(new OutputStreamWriter(proc.getOutputStream(), StandardCharsets.UTF_8), true);
        toChild = pw2;
        if (!offer || chosen) CCAUEModule.bridgeOut = enc -> { synchronized (pw2) { pw2.println("ACT " + enc); } };
        Runtime.getRuntime().addShutdownHook(new Thread(() -> { if (proc.isAlive()) proc.destroy(); }));
        try (BufferedReader in = new BufferedReader(new InputStreamReader(proc.getInputStream(), StandardCharsets.UTF_8))) {
          for (String l; (l = in.readLine()) != null; ) line(l);
        }
        proc.waitFor();
        if (fail == null) fail = failed;
      } catch (Exception e) { fail = String.valueOf(e.getMessage()); }
      finish(fail);
    }

    volatile String failed;
    /** One line from the hidden v4.3 player. */
    void line(String l) {
      if (tap != null) tap.accept(l);
      if (!l.startsWith("V4ROOM ")) return;
      String x = l.substring(7);
      if (x.startsWith("FAILED ")) {
        String f = x.substring(7);
        failed = f.contains("SEAT_TAKEN") ? I18n.t("ui.v4room.seatTaken") : f.contains("NOT_A_BATTLE") ? I18n.t("ui.v4room.notBattle") : f;
      }
      else if (x.startsWith("joined ")) show(I18n.t("ui.v4room.joined", room));
      else if (x.startsWith("hosting ")) { show(I18n.t("ui.v4room.open", room)); if (onOpen != null) onOpen.run(); }
      else if (x.startsWith("seated ")) show(I18n.t("ui.v4room.seated", room));
      else if (x.startsWith("players ")) {
        String who = x.substring(8).trim();
        if (onPlayers != null) onPlayers.accept(who);
        if (!begun) show(who.isEmpty() ? I18n.t("ui.v4room.open", room) : I18n.t("ui.v4room.arrived", who));
        boolean on = !who.isEmpty() && !drew && !begun; SwingUtilities.invokeLater(() -> draw.setEnabled(on));
      }
      else if (x.startsWith("drawn")) { drew = true; SwingUtilities.invokeLater(() -> draw.setEnabled(false)); }
      else if (x.startsWith("preview ")) { if (offer && !chosen) { heldPreview = Paths.get(x.substring(8).trim()); return; } CCAUEModule.bridgeWaiting = true; state(Paths.get(x.substring(8).trim()), true); }
      else if (offer && !chosen && (x.startsWith("state ") || x.startsWith("act "))) return;   // not chosen (yet): nothing reaches UE's board
      else if (x.startsWith("state ")) { CCAUEModule.bridgeWaiting = false; state(Paths.get(x.substring(6).trim()), false); }
      else if (x.startsWith("act ")) { String a = x.substring(4).trim(); SwingUtilities.invokeLater(() -> CCAUEModule.bridgeAct(a)); }
      else if (x.startsWith("note ")) { String n = x.substring(5).trim(); SwingUtilities.invokeLater(() -> notes.append(n + "\n")); }
    }
    /** For tests: every line the hidden v4.3 player writes. */
    static volatile java.util.function.Consumer<String> tap;

    /** The game from the room onto UE's board: a preview (the battle set out, the hands not dealt), or the game under way
     *  (then the room window goes out of sight: Mark, 21 Dec 2026, CCN). */
    void state(Path f, boolean preview) {
      try {
        String code = null; List<String> h = new ArrayList<>();
        for (String s : Files.readAllLines(f, StandardCharsets.UTF_8)) {
          if (s.startsWith("SCENARIO ")) code = s.substring(9).trim();
          else if (s.startsWith("H ")) h.add(s.substring(2));
        }
        final String c = code;
        SwingUtilities.invokeLater(() -> {
          CCAUEModule.bridgeState(c, h, side);
          if (preview) return;   // (the room window keeps its Draw button until the hands are dealt)
          if (!begun) { begun = true; draw.setEnabled(false); GameModule.getGameModule().warn(I18n.t("ui.v4room.playing", room)); win.setVisible(false); }
        });
      } catch (IOException e) { show(I18n.t("ui.v4room.failed", String.valueOf(e.getMessage()))); }
    }

    void show(String s) { SwingUtilities.invokeLater(() -> { status.setText("<html><body style='width:380px'>" + s + "</body></html>"); win.pack(); }); }

    /** Leave the room: one press (Mark, 21 Dec 2026, CCN); the leaving and the saved log are said in the chat. */
    void stop() {
      if (done) { win.dispose(); return; }
      try { if (stop != null) Files.write(stop, new byte[0]); } catch (IOException ignored) { }
      if (proc == null) { done = true; win.dispose(); return; }
      if (!leaving) { leaving = true; leave.setEnabled(false); win.setVisible(false); GameModule.getGameModule().warn(I18n.t("ui.v4room.left", room)); }
    }

    void finish(String fail) {
      done = true;
      if (onEnd != null) onEnd.accept(fail);
      if (offer && !chosen) { if (home != null) V4Child.deleteTree(home.toFile()); SwingUtilities.invokeLater(win::dispose); return; }   // an offer that lost: UE's board is not this room's
      CCAUEModule.bridgeOut = null; CCAUEModule.bridgeWaiting = false;
      String saved = null;
      try {
        if (out != null && Files.isRegularFile(out)) {   // the room's game, kept as a v4.3 log
          File dir = new File(AutoLog.base(), "v4.3 rooms"); dir.mkdirs();
          String stamp = new SimpleDateFormat("yyyy-MM-dd HH-mm").format(new Date());
          File f = new File(dir, room.replaceAll("[\\\\/:*?\"<>|]", "_") + " " + stamp + ".vlog");
          Files.copy(out, f.toPath(), StandardCopyOption.REPLACE_EXISTING);
          saved = f.toString();
        }
      } catch (IOException e) { if (fail == null) fail = String.valueOf(e.getMessage()); }
      if (home != null) V4Child.deleteTree(home.toFile());
      final String why = fail, where = saved;
      SwingUtilities.invokeLater(() -> {
        if (where != null) GameModule.getGameModule().warn(I18n.t("ui.v4room.saved", where));
        if (why != null) { status.setText("<html><body style='width:380px'>" + I18n.t("ui.v4room.failed", why) + "</body></html>"); leave.setText(I18n.t("ui.module.close")); leave.setEnabled(true); win.pack(); win.setVisible(true); win.toFront(); return; }
        win.dispose();
      });
    }
  }
}
