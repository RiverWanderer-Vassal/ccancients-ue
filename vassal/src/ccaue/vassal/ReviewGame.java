// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.vassal;

import ccaue.engine.Game;
import ccaue.engine.Scenario;
import ccaue.ui.I18n;
import java.awt.*;
import java.awt.event.*;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import ccue.vassal.ActionComments;
import javax.swing.*;

/**
 * Review games (from CCN UE, ccnapoleonics-ue #464, the bot thread, 17 Nov 2026): a game Varrobot played against itself,
 * written as a ".game" (the encoded actions, one a line, from the START line; "&lt;code&gt;-&lt;seed&gt;.game", from
 * ccaue.engine.BotReview), is opened, stepped through and commented on as one's own games are, and the comments go to
 * the issue tracker as a review report.
 * <ul>
 * <li>More… › Open a review game…: the game is shown at its start; Page Down / Page Up (or the review bar's buttons) step
 *     one action, Home and End go to either end. Nothing can be played: both sides watch.</li>
 * <li>Comment on the last action (F8) works as in a game: the step commented on is the action stepped to.</li>
 * <li>Send review…: the comments and the .game (with its .log.txt, when beside it) go to the issue tracker as "Review:
 *     &lt;scenario&gt; &lt;seed&gt;", with no seats and no player names.</li>
 * </ul>
 */
final class ReviewGame {
  private ReviewGame() {}
  static List<String> lines; static String text, name, code; static File file; static int at;
  private static JDialog bar; private static JLabel where; private static boolean keys;

  static boolean on() { return lines != null; }

  static void open(CCAUEModule m) {
    File icloud = new File(System.getProperty("user.home"), "Library/Mobile Documents/com~apple~CloudDocs/CCUE/CCA/review");
    File f = ccue.ui.FilePicker.openOne(m.holder, I18n.t("ui.review.files"), icloud.isDirectory() ? icloud : null, I18n.t("ui.review.files"), "game");
    if (f == null) return;
    openFile(m, f);
  }
  static void openFile(CCAUEModule m, File f) {
    try {
      List<String> l = new ArrayList<>(); for (String s : Files.readAllLines(f.toPath(), StandardCharsets.UTF_8)) if (!s.trim().isEmpty()) l.add(s.trim());
      if (l.isEmpty() || !l.get(0).contains("START")) throw new IllegalArgumentException("no START line");
      String n = f.getName().replaceFirst("\\.game$", ""), c = n.contains("-") ? n.substring(0, n.lastIndexOf('-')) : n;
      String t = m.textFor(c);
      if (t == null) throw new IllegalArgumentException("no scenario " + c);
      Game.replay(Scenario.parse(t), l);   // it replays: refused here, not half-way through
      lines = l; text = t; name = n; code = c; file = f; at = 1;
      if (!keys) { keys = true; KeyboardFocusManager.getCurrentKeyboardFocusManager().addKeyEventDispatcher(e -> key(CCAUEModule.getInstance(), e)); }
      show(m);
      showBar(m);
    } catch (Exception | Error e) {
      JOptionPane.showMessageDialog(m.holder, I18n.t("ui.review.cannot", f.getName(), String.valueOf(e.getMessage())), I18n.t("ui.review.title"), JOptionPane.WARNING_MESSAGE);
    }
  }
  /** The game as it stood after "at" actions. */
  static void show(CCAUEModule m) {
    at = Math.max(1, Math.min(lines.size(), at));
    m.game = Game.replay(Scenario.parse(text), lines.subList(0, at));
    m.scenarioName = code; m.scenarioText = text;
    m.showGame();
    if (m.panel != null) m.panel.refresh();
    if (where != null) where.setText(I18n.t("ui.review.step", at, lines.size()));
  }
  static void step(CCAUEModule m, int d) { if (!on()) return; at += d; show(m); }
  static void end(CCAUEModule m, boolean last) { if (!on()) return; at = last ? lines.size() : 1; show(m); }

  /** Page Up / Page Down, Home, End while a review is open. */
  static boolean key(CCAUEModule m, KeyEvent e) {
    if (m == null || !on() || e.getID() != KeyEvent.KEY_PRESSED) return false;
    if (KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner() instanceof javax.swing.text.JTextComponent) return false;
    switch (e.getKeyCode()) {
      case KeyEvent.VK_PAGE_DOWN: step(m, 1); return true;
      case KeyEvent.VK_PAGE_UP: step(m, -1); return true;
      case KeyEvent.VK_HOME: end(m, false); return true;
      case KeyEvent.VK_END: end(m, true); return true;
      default: return false;
    }
  }

  private static void showBar(CCAUEModule m) {
    if (bar != null) bar.dispose();
    Window owner = SwingUtilities.getWindowAncestor(m.holder);
    bar = new JDialog(owner, I18n.t("ui.review.title") + ": " + name, Dialog.ModalityType.MODELESS);
    bar.setFocusableWindowState(false);
    JPanel p = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 6));
    JButton first = new ccue.ui.ReadableButton("|◀"), back = new ccue.ui.ReadableButton("◀"), fwd = new ccue.ui.ReadableButton("▶"), last = new ccue.ui.ReadableButton("▶|");
    first.addActionListener(e -> end(m, false)); back.addActionListener(e -> step(m, -1)); fwd.addActionListener(e -> step(m, 1)); last.addActionListener(e -> end(m, true));
    first.setToolTipText("Home"); back.setToolTipText("Page Up"); fwd.setToolTipText("Page Down"); last.setToolTipText("End");
    where = new JLabel(I18n.t("ui.review.step", at, lines.size()));
    JButton comment = new ccue.ui.ReadableButton(I18n.t("ui.comment.menu")); comment.addActionListener(e -> TestReports.comment(m));
    JButton send = new ccue.ui.ReadableButton(I18n.t("ui.review.send")); send.addActionListener(e -> send(m));
    JButton close = new ccue.ui.ReadableButton(I18n.t("ui.about.close")); close.addActionListener(e -> close(m));
    // what Send does with the review, and the Privacy link (cc-ue-core docs/privacy.md)
    send.setToolTipText(ccue.ui.Tip.wrap(I18n.t("ui.privacy.reportNote")));
    for (JComponent c : new JComponent[] { first, back, where, fwd, last, comment, send, ccue.ui.PrivacyNotice.link(I18n::t, null), close }) p.add(c);
    bar.setContentPane(p); bar.pack();
    if (owner != null) bar.setLocation(owner.getX() + (owner.getWidth() - bar.getWidth()) / 2, owner.getY() + owner.getHeight() - bar.getHeight() - 60);
    bar.addWindowListener(new WindowAdapter() { @Override public void windowClosing(WindowEvent e) { close(m); } });
    bar.setVisible(true);
  }

  static void close(CCAUEModule m) {
    if (bar != null) { bar.dispose(); bar = null; }
    lines = null; where = null;
    if (m.panel != null) m.panel.refresh();
  }

  /** The review's comments and its game, to the issue tracker (kept beside the .game when it can't be sent). */
  static void send(CCAUEModule m) {
    if (!on()) return;
    List<String> comments = ActionComments.fromChat(TestReports.chatLines());
    if (comments.isEmpty() && JOptionPane.showConfirmDialog(m.holder, I18n.t("ui.review.noComments"), I18n.t("ui.review.title"), JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return;
    Game full = Game.replay(Scenario.parse(text), lines);
    ccue.vassal.TestReportPrompt.Draft d = TestReports.build(m, full, name);
    String seed = name.substring(name.lastIndexOf('-') + 1);
    String title = "[" + BugReports.MODULE + " " + CCAUEModule.VERSION + "] Review: " + full.scenario.name + " (" + full.scenario.code + ") " + seed;
    Map<String, String> f = d.fields;
    f.put("what-happened", f.get("what-happened").replaceFirst("(?m)^Played: .*$", "Played: the computer against itself (review game " + file.getName() + ")"));
    d.files.clear();
    for (String suffix : new String[] { ".game", ".log.txt", ".why" }) {
      File x = new File(file.getParentFile(), name + suffix);
      try { if (x.isFile()) d.files.put(x.getName(), Files.readAllBytes(x.toPath())); } catch (Exception ignored) { }
    }
    File keepAt = new File(file.getParentFile(), name + " review.zip");
    VASSAL.build.GameModule.getGameModule().warn(I18n.t("ui.test.sending"));
    Thread t = new Thread(() -> {
      byte[] zip = null; try { zip = ccue.vassal.TestReport.zip(null, null, d.files); } catch (Exception ignored) { }
      try {
        ccue.vassal.ReportRelay.Result r = ccue.vassal.TestReport.send(TestReports.RELAY_MODULE, title, f, zip, d.picture);
        SwingUtilities.invokeLater(() -> VASSAL.build.GameModule.getGameModule().warn(I18n.t("ui.test.sent", r.issue, r.url)));
      } catch (Exception e) {
        String kept = ccue.vassal.TestReport.keep(keepAt, title, f, zip, d.picture);
        SwingUtilities.invokeLater(() -> VASSAL.build.GameModule.getGameModule().warn(I18n.t("ui.test.failed", String.valueOf(e.getMessage()), kept == null ? keepAt.getPath() : kept)));
      }
    }, "ccaue review report");
    t.setDaemon(true); t.start();
  }
}
