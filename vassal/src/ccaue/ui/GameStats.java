// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;

import ccue.engine.Side;
import ccue.engine.Msg;
import ccaue.engine.*;
import ccaue.engine.Types.*;
import ccaue.results.GameFigures;
import ccaue.results.MatchScore;
import java.awt.*;
import java.util.*;
import java.util.List;
import javax.swing.*;

/**
 * The Statistics page of the Player aids (Mark, 22 Nov 2026: "There should be a stats page in the CCA player aids (core
 * from CCN, but adapted for the game, obviously)"). CCN UE's page (its GameStats), laid out the same way, with CCA's
 * own figures: the result so far (Victory Banners by kind, side turns), the dice (hits against expected, each face
 * against its expected count, the rolls by kind, Leader casualty checks), the losses (blocks, units foot and mounted,
 * Leaders) and turn by turn. CCA has no results-service summariser, so the figures come from the game's own record
 * replayed off the event thread, each roll counted on the side turn it was thrown in. Only what both players have
 * seen is shown (never a hand). Display only: no rule reads it. Possibly core: the page layout (core seeding.md).
 */
public final class GameStats extends JPanel {
  private final java.util.function.Supplier<Game> game;
  private final JEditorPane pane = new JEditorPane("text/html", "");
  private final javax.swing.Timer timer;
  private Object shownFor; private int shownSize = -1; private String shownLast; private boolean busy;

  GameStats(java.util.function.Supplier<Game> game) {
    super(new BorderLayout());
    this.game = game;
    pane.setEditable(false); pane.putClientProperty(JEditorPane.HONOR_DISPLAY_PROPERTIES, Boolean.TRUE);
    pane.setFont(new JLabel().getFont());
    JScrollPane sp = new JScrollPane(pane); sp.getVerticalScrollBar().setUnitIncrement(20); sp.setBorder(null);
    add(sp);
    pane.setText(page(I18n.t("ui.aids.stats.working")));
    timer = new javax.swing.Timer(2000, e -> refresh());   // live while on screen, worked out again when the game has moved on
    addHierarchyListener(e -> { if (isShowing()) { timer.start(); refresh(); } else timer.stop(); });
  }

  void refresh() {
    Game g = game.get();
    if (g == null) { pane.setText(page(I18n.t("ui.aids.stats.noGame"))); shownFor = null; return; }
    String last = g.historySize() == 0 ? "" : g.encodedHistory().get(g.historySize() - 1);
    if (busy || (g == shownFor && g.historySize() == shownSize && last.equals(shownLast))) return;
    busy = true;
    final List<String> hist = g.encodedHistory(); final Scenario sc = g.scenario; final int size = g.historySize();
    new SwingWorker<String, Void>() {
      @Override protected String doInBackground() { return html(sc, hist); }
      @Override protected void done() {
        busy = false;
        try { String h = get(); shownFor = g; shownSize = size; shownLast = last; int y = scrollY(); pane.setText(h); restore(y); }
        catch (Exception ex) { pane.setText(page(I18n.t("ui.aids.stats.failed"))); }
      }
    }.execute();
  }
  int scrollY() { JViewport v = (JViewport) SwingUtilities.getAncestorOfClass(JViewport.class, pane); return v == null ? 0 : v.getViewPosition().y; }
  void restore(int y) { SwingUtilities.invokeLater(() -> { JViewport v = (JViewport) SwingUtilities.getAncestorOfClass(JViewport.class, pane); if (v != null) v.setViewPosition(new Point(0, Math.max(0, Math.min(y, pane.getHeight() - v.getHeight())))); }); }

  /** The rolls of the game, each with the side turn it was thrown in (the turn before the action that threw it). */
  static final class Counted { final Game.Roll roll; final int turn; Counted(Game.Roll r, int t) { roll = r; turn = t; } }

  /** The page for a game's record (static: a harness draws it without a window). */
  static String html(Scenario sc, List<String> hist) {
    Game g = new Game(sc, new Random(0));
    List<Counted> rolls = new ArrayList<>();
    Map<Integer, Side> movers = new TreeMap<>();
    for (String e : hist) {
      int t = g.turn(); Side mover = g.active(); int before = g.rolls.size();
      g.applyRecorded(ccaue.engine.Action.decode(e));
      if (t > 0) movers.putIfAbsent(t, mover);
      for (int i = before; i < g.rolls.size(); i++) rolls.add(new Counted(g.rolls.get(i), t));
    }
    MatchScore.Figures f = GameFigures.of(g);
    Side[] sides = { Side.TOP, Side.BOTTOM };
    StringBuilder b = new StringBuilder();
    b.append("<h2>").append(esc(I18n.t("ui.aids.stats.heading", sc.name))).append("</h2>");
    b.append("<p class=sub>").append(esc(I18n.t(g.phase() == Game.Phase.OVER ? "ui.aids.stats.over" : "ui.aids.stats.live", g.phase() == Game.Phase.OVER ? (Object) g.turn() : TurnRef.of(I18n.side(g, g.active()), g.turn()), g.historySize()))).append("</p>");

    // ---- the result so far
    section(b, I18n.t("ui.aids.stats.result"), g);
    row(b, I18n.t("ui.aids.stats.banners", g.bannersNeeded()), "" + f.banners[0], "" + f.banners[1], true);
    String[] kinds = { "piece", "camp", "capture", "exit", "wagon", "wagonExit", "epicInitiative", "manual" };
    int[][] byKind = new int[2][kinds.length]; int[] logged = new int[2];
    for (int i = 0; i < 2; i++) for (Msg m : g.bannerLog(sides[i])) {
      logged[i]++;
      String k = m.key == null ? "" : m.key.startsWith("banner.") ? m.key.substring(7) : m.key;
      int at = Arrays.asList(kinds).indexOf(k);
      if (at >= 0) byKind[i][at]++;
    }
    int[] units = new int[2], leadersB = new int[2], other = new int[2];
    for (int i = 0; i < 2; i++) for (Msg m : g.bannerLog(sides[i])) if ("banner.piece".equals(m.key) && m.args.length > 0 && m.args[0] instanceof Msg.P) {
      if (g.piece(((Msg.P) m.args[0]).id).isLeader()) leadersB[i]++; else units[i]++;
    }
    sub(b, I18n.t("ui.aids.stats.banner.unit"), units);
    sub(b, I18n.t("ui.aids.stats.banner.leader"), leadersB);
    for (int k = 1; k < kinds.length; k++) sub(b, I18n.t("ui.aids.stats.banner." + kinds[k]), new int[] { byKind[0][k], byKind[1][k] });
    for (int i = 0; i < 2; i++) other[i] = Math.max(0, f.banners[i] - logged[i]);   // objectives held now, and the like
    sub(b, I18n.t("ui.aids.stats.banner.objective"), other);
    int[] sideTurns = new int[2];
    for (Side s : movers.values()) sideTurns[s == Side.TOP ? 0 : 1]++;
    row(b, I18n.t("ui.aids.stats.sideTurns"), "" + sideTurns[0], "" + sideTurns[1], false);
    b.append("</table>");

    // ---- orders and cards: the film's end figures, here too (Mark, 26 Nov 2026: "this is all feedback into the module ...
    // stats"): useful orders, bonus dice from cards, and each side's First Strikes
    section(b, I18n.t("ui.aids.stats.play"), g);
    int[][] now = g.ordersNow();
    int[] given = { g.ordersGiven[0] + now[0][0], g.ordersGiven[1] + now[1][0] }, used = { g.ordersUsed[0] + now[0][1], g.ordersUsed[1] + now[1][1] };
    row(b, I18n.t("ui.aids.stats.usefulOrders"), I18n.t("ui.aids.stats.ofWhich", used[0], given[0]), I18n.t("ui.aids.stats.ofWhich", used[1], given[1]), true);
    int[] bonus = GameFilm.cardBonusDice(g, Side.TOP, Side.BOTTOM);
    row(b, I18n.t("ui.aids.stats.cardDice"), "" + bonus[0], "" + bonus[1], false);
    int[][] fs = GameFilm.firstStrikes(g, Side.TOP, Side.BOTTOM);
    row(b, I18n.t("ui.aids.stats.fsPlayed"), "" + fs[0][0], "" + fs[1][0], false);
    if (fs[0][0] + fs[1][0] > 0) {
      sub(b, I18n.t("ui.aids.stats.fsStopped"), new int[] { fs[0][4] + fs[0][5], fs[1][4] + fs[1][5] });
      sub(b, I18n.t("ui.aids.stats.fsHits"), new int[] { fs[0][1], fs[1][1] });
      sub(b, I18n.t("ui.aids.stats.fsBanners"), new int[] { fs[0][2], fs[1][2] });
    }
    b.append("</table>");

    // ---- the dice
    section(b, I18n.t("ui.aids.stats.dice"), g);
    row(b, I18n.t("ui.aids.stats.luck"), luck(f.hits[0], f.expected[0]), luck(f.hits[1], f.expected[1]), true);
    int[] hitRolls = new int[2], hitDice = new int[2], thrown = new int[2];
    int[][] faces = new int[2][Face.values().length];
    Map<String, double[][]> byKey = new LinkedHashMap<>();   // roll kind: per side {rolls, dice, hits, expected}
    int[][] checks = new int[2][2];   // Leader casualty checks: rolled, Leaders hit
    TreeMap<Integer, double[][]> byTurn = new TreeMap<>();
    for (Counted c : rolls) {
      Game.Roll r = c.roll; int s = r.side == Side.TOP ? 0 : 1;
      thrown[s] += r.faces.size();
      for (Face x : r.faces) faces[s][x.ordinal()]++;
      String key = r.title == null ? "" : r.title.key;
      if ("roll.leaderCheck".equals(key)) { checks[s][0]++; continue; }
      if (GameFigures.initiative(r)) {   // Field General's Initiative: a sword or flag is the other side's hit (GameFigures.initiative)
        int o = 1 - s; double exp = r.faces.size() * GameFigures.INITIATIVE_HIT_FACES / 6.0, h = GameFigures.initiativeHits(r);
        double[] k = byKey.computeIfAbsent(key, x -> new double[2][4])[o]; k[0]++; k[1] += r.faces.size(); k[2] += h; k[3] += exp;
        double[] t = byTurn.computeIfAbsent(c.turn, x -> new double[2][3])[o]; t[1] += h; t[2] += exp;
        continue;
      }
      if (r.hits < 0 || r.hitFaces == null || r.hitFaces.isEmpty() || r.faces.isEmpty()) continue;
      double exp = r.faces.size() * r.hitFaces.size() / 6.0;
      hitRolls[s]++; hitDice[s] += r.faces.size();
      double[] k = byKey.computeIfAbsent(key, x -> new double[2][4])[s];
      k[0]++; k[1] += r.faces.size(); k[2] += r.hits; k[3] += exp;
      double[] t = byTurn.computeIfAbsent(c.turn, x -> new double[2][3])[s];
      t[0] += r.faces.size(); t[1] += r.hits; t[2] += exp;
    }
    for (int i = 0; i < 2; i++) { checks[i][1] = GameFigures.leadersLost(g, sides[i].other()); }
    row(b, I18n.t("ui.aids.stats.hitRolls"), hitRolls[0] + " · " + hitDice[0], hitRolls[1] + " · " + hitDice[1], false);
    row(b, I18n.t("ui.aids.stats.thrown"), "" + thrown[0], "" + thrown[1], false);
    for (Face face : Face.DIE) {
      String[] v = new String[2];
      for (int i = 0; i < 2; i++) { int n = faces[i][face.ordinal()]; double exp = thrown[i] / 6.0; v[i] = n + " / " + String.format(Locale.ROOT, "%.1f", exp) + (exp > 0 ? "  (" + Math.round(100 * n / exp) + "%)" : ""); }
      row(b, "&nbsp;&nbsp;&nbsp;" + esc(I18n.t("ui.aids.stats.face", I18n.t("face." + face.name()))), v[0], v[1], false, true);
    }
    for (Map.Entry<String, double[][]> e : byKey.entrySet()) {
      String label = I18n.text().rawOr("ui.aids.stats.kind." + e.getKey().replace("roll.", ""), e.getKey().replace("roll.", ""));
      row(b, label, kindCell(e.getValue()[0]), kindCell(e.getValue()[1]), false);
    }
    row(b, I18n.t("ui.aids.stats.leaderChecks"), I18n.t("ui.aids.stats.ofWhichHit", checks[0][0], checks[0][1]), I18n.t("ui.aids.stats.ofWhichHit", checks[1][0], checks[1][1]), false);
    b.append("</table>");

    // ---- the losses
    section(b, I18n.t("ui.aids.stats.losses"), g);
    row(b, I18n.t("ui.aids.stats.blocks"), "" + f.blocksLost[0], "" + f.blocksLost[1], true);
    int[][] lost = new int[2][3]; int[] leaders = new int[2];
    for (Piece p : g.pieces()) {
      if (!p.gone) continue;
      int s = p.side == Side.TOP ? 0 : 1;
      if (p.isLeader()) { leaders[s]++; continue; }
      lost[s][0]++; lost[s][p.kind != null && p.kind.foot ? 1 : 2]++;
    }
    row(b, I18n.t("ui.aids.stats.units"), "" + lost[0][0], "" + lost[1][0], false);
    if (lost[0][1] + lost[1][1] > 0) row(b, "&nbsp;&nbsp;&nbsp;" + esc(I18n.t("ui.aids.stats.foot")), "" + lost[0][1], "" + lost[1][1], false, true);
    if (lost[0][2] + lost[1][2] > 0) row(b, "&nbsp;&nbsp;&nbsp;" + esc(I18n.t("ui.aids.stats.mounted")), "" + lost[0][2], "" + lost[1][2], false, true);
    row(b, I18n.t("ui.aids.stats.leaders"), "" + f.leaders[0], "" + f.leaders[1], false);
    row(b, I18n.t("ui.aids.stats.dicePerBlock"), per(hitDice[0], f.blocksLost[1]), per(hitDice[1], f.blocksLost[0]), false);
    b.append("</table>");

    // ---- turn by turn
    if (!byTurn.isEmpty()) {
      section(b, I18n.t("ui.aids.stats.byTurn"), g);
      double[][] run = new double[2][2];
      for (Map.Entry<Integer, double[][]> e : byTurn.entrySet()) {
        int t = e.getKey(); Side mover = movers.get(t);
        String[] v = new String[2];
        for (int i = 0; i < 2; i++) {
          double[] x = e.getValue()[i];
          run[i][0] += x[1]; run[i][1] += x[2];
          v[i] = x[0] == 0 ? "–" : esc(I18n.t("ui.aids.stats.turnCell", (int) x[0], (int) x[1], String.format(Locale.ROOT, "%.1f", x[2]), pct(x[1], x[2])))
              + "  <span class=soft>" + esc(I18n.t("ui.aids.stats.soFar", pct(run[i][0], run[i][1]))) + "</span>";
        }
        row(b, esc(mover == null ? I18n.t("ui.aids.stats.turnNo", t) : I18n.cap(I18n.t("ui.aids.stats.turn", TurnRef.of(I18n.side(g, mover), t)))), v[0], v[1], false, true, true);
      }
      b.append("</table><p class=note>").append(esc(I18n.t("ui.aids.stats.turnNote"))).append("</p>");
    }
    b.append("<p class=note>").append(esc(I18n.t("ui.aids.stats.note"))).append("</p>");
    return page(b.toString());
  }

  static void sub(StringBuilder b, String label, int[] v) { if (v[0] + v[1] > 0) row(b, "&nbsp;&nbsp;&nbsp;" + esc(label), "" + v[0], "" + v[1], false, true); }
  static String kindCell(double[] k) {
    if (k == null || k[0] == 0) return "–";
    return I18n.t("ui.aids.stats.kindCell", (int) k[0], (int) k[1], (int) k[2], String.format(Locale.ROOT, "%.1f", k[3])) + (k[3] > 0 ? " (" + Math.round(100 * k[2] / k[3]) + "%)" : "");
  }
  static String page(String body) {
    return "<html><head><style>body{font-family:sans-serif;font-size:12pt;color:#2b2418;background:#fffdf6;margin:10px 16px}"
        + "h2{font-size:16pt;margin:4px 0 2px 0} h3{font-size:13pt;margin:14px 0 4px 0;color:#6b5a37}"
        + "p.sub{color:#6b5a37;margin:0 0 4px 0} p.note{color:#6b5a37;font-size:10pt;font-style:italic;margin:6px 0}"
        + "td{padding:3px 10px 3px 4px;border-bottom:1px solid #e6dcc2} th{padding:3px 10px 3px 4px;border-bottom:2px solid #2b2418;text-align:left}"
        + "td.sub{color:#4a3f2a;font-size:11pt} .soft{color:#8c8577}</style></head><body>" + body + "</body></html>";
  }
  static void section(StringBuilder b, String title, Game g) {
    b.append("<h3>").append(esc(title)).append("</h3><table cellspacing=0 width='100%'><tr><th width='44%'></th><th width='28%'>").append(esc(I18n.side(g, Side.TOP)))
        .append("</th><th width='28%'>").append(esc(I18n.side(g, Side.BOTTOM))).append("</th></tr>");
  }
  static void row(StringBuilder b, String label, String a, String c, boolean bold) { row(b, label, a, c, bold, false); }
  static void row(StringBuilder b, String label, String a, String c, boolean bold, boolean sub) { row(b, label, a, c, bold, sub, false); }
  static void row(StringBuilder b, String label, String a, String c, boolean bold, boolean sub, boolean html) {
    String o = bold ? "<b>" : "", x = bold ? "</b>" : "", cls = sub ? " class=sub" : "";
    b.append("<tr><td").append(cls).append('>').append(o).append(label.contains("&nbsp;") || html ? label : esc(label)).append(x).append("</td><td").append(cls).append('>')
        .append(o).append(html || a.contains("<span") ? a : esc(a)).append(x).append("</td><td").append(cls).append('>').append(o).append(html || c.contains("<span") ? c : esc(c)).append(x).append("</td></tr>");
  }
  static String luck(double hits, double expected) {
    if (expected <= 0) return "–";
    return Math.round(hits) + " / " + String.format(Locale.ROOT, "%.1f", expected) + "  (" + Math.round(100 * hits / expected) + "%)";
  }
  static String pct(double hits, double expected) { return expected > 0 ? Math.round(100 * hits / expected) + "%" : "–"; }
  static String per(int dice, int blocks) { return blocks <= 0 ? "–" : String.format(Locale.ROOT, "%.1f", dice / (double) blocks); }
  static String esc(String s) { return s == null ? "" : s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;"); }
}
