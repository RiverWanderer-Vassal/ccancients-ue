// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.vassal;

import ccue.engine.Msg;
import ccue.engine.Side;
import ccaue.engine.Game;
import ccaue.results.BattleReport;
import ccaue.results.GameFigures;
import ccue.results.MatchScore;
import ccue.results.MatchScore.Tie;
import ccue.ui.EndDialog;
import ccaue.ui.I18n;
import ccaue.ui.ScenarioBrowser;
import ccaue.ui.ViewOptions;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.*;
import java.util.List;
import javax.swing.*;
import VASSAL.build.GameModule;

/**
 * What happens when a game ends (cc-ue-core standards, "Game over and what next"; after CCN UE's GameFlow): the score
 * and how it was won; then Play again, Swap sides (the return game of a Match), or Save and exit (the save, a picture
 * of the battlefield with the score, a battle report). A Match is two games of one scenario with the sides changed for
 * the second, won on banners over both, then by CCA's tie-breaks (luck, leaders lost, blocks lost; Mark 16 Nov 2026),
 * each of which can be switched off. Restart and Restart with sides swapped are on More… during the game. With another
 * player at the table, a restart is asked of him first, and each client changes its own seat. Only a full module sets
 * a game out (the Guest Module asks its opponent to).
 */
final class GameFlow implements ccue.ui.GameOver.Host, ccue.ui.GameOver.WorstScore {
  final CCAUEModule m;
  /** Core's game-over and Match windows (v0.177.0: Log result, Top/Bottom Army, luck share, the lead-in). */
  final ccue.ui.GameOver over;
  GameFlow(CCAUEModule m) { this.m = m; this.over = new ccue.ui.GameOver(this); }
  static final Side[] SIDES = { Side.TOP, Side.BOTTOM };

  // ---------------------------------------------------------------- game over

  /** After each refresh: the game has just ended (not while a log is stepped through): show the score once the
   *  battlefield has shown the deciding battle (core standard "The board never runs ahead of the game"). The test
   *  report is offered when the game is closed, not now (Mark, 6 Dec 2026). */
  void afterAction() {
    Game g = m.game;
    if (g != null && g.phase() != Game.Phase.OVER && g.historySize() > 0 && !replaying()) over.matchBegins();
    if (g == null || g.phase() != Game.Phase.OVER || replaying() || g.historySize() == 0) return;
    over.gameEnded(g.encodedHistory().get(0) + "#" + g.historySize());
  }
  static boolean replaying() {
    GameModule gm = GameModule.getGameModule();
    return gm != null && gm.getBasicLogger() != null && gm.getBasicLogger().isReplaying();
  }
  void showOver() { Game g = m.game; if (g != null && g.phase() == Game.Phase.OVER) over.showOver(); }
  void showMatch() { over.showMatch(); }

  // ---------------------------------------------------------------- core GameOver.Host
  @Override public String text(String key, Object... args) { return I18n.has(key) ? I18n.t(key, args) : null; }
  @Override public Component owner() { return m.holder; }
  @Override public String sideName(int side) { return m.game == null ? "" : I18n.side(m.game, SIDES[side]); }
  @Override public String player(int side) { return m.playerName(SIDES[side]); }
  /** The lead-in's sentences read "the {0} have won...": "the Syracusan army" in English (CCA's side names are adjectives). */
  @Override public String armyName(int side) { return I18n.t("ui.flow.armyName", sideName(side)); }
  @Override public String winsLine(int side) { return I18n.t("ui.flow.over.wins", sideName(side)); }
  @Override public String endLine() { return m.game == null ? null : endLine(m.game); }
  @Override public int turns() { return m.game == null ? 0 : (m.game.turn() + 1) / 2; }
  @Override public int actions() { return m.game == null ? 0 : m.game.historySize(); }
  @Override public MatchScore.Figures figures() { return GameFigures.of(m.game); }
  @Override public int bannersNeeded() { return m.game == null ? 0 : m.game.bannersNeeded(); }
  @Override public List<EndDialog.Row> extraRows() { return m.game == null ? Collections.emptyList() : extraRows(m.game); }
  @Override public Collection<String> options() { return m.game == null ? Collections.<String>emptySet() : m.game.options(); }
  @Override public boolean canStart() { return mayRestart(); }
  @Override public void saveAndExit() { exitDialog(); }
  @Override public boolean busy() { return m.panel != null && m.panel.board().showingResults(); }
  @Override public boolean tie(Tie t) { return ViewOptions.on(opt(t)); }
  @Override public void setTie(Tie t, boolean on) { ViewOptions.set(opt(t), on); }
  /** A Match begun before 0.1.370 keeps the tie-breaks it began with: luck, leaders and blocks on (Mark, 16 Nov 2026),
   *  objective banners as set. */
  @Override public boolean tieBefore(Tie t) { return t == Tie.OBJECTIVES ? tie(t) : true; }
  // Log result (core v0.177.0; Mark, 30 Dec 2026: "providing that it is also offered as a button on the game finish as
  // "log result", along with a clear indication in the results list as to which is the official "top army" side")
  @Override public boolean sitePages() { return true; }
  @Override public String scenarioPage() { return m.game == null ? null : ccaue.ui.BattleNotes.scenarioUrl(m.game.scenario); }
  @Override public java.time.LocalDate endDate() { return ccue.results.GameEnd.live(0).date(); }
  @Override public String botName() { return m.computerGame() ? CCAUEModule.BOT_NAME : null; }
  @Override public double[] dieChances(int side) { return m.game == null ? null : dieChances(m.game, side); }
  @Override public int[] siteFigures() {
    if (m.game == null || !ccaue.ui.Ccnet.present()) return null;
    String code = m.game.scenario.code; String[] r = ccaue.ui.Ccnet.row(code);
    int n = ccaue.ui.Ccnet.games(code), a = ccaue.ui.Ccnet.pct(r, 4), b = ccaue.ui.Ccnet.pct(r, 5);
    return n > 0 && a >= 0 && b >= 0 ? new int[] { n, a, b } : null;
  }
  @Override public int worstDeficit(int side) { int[] w = m.game == null ? null : worstScore(m.game, SIDES[side]); return w == null ? -1 : w[1] - w[0]; }
  @Override public int[] worstScore(int side) { return m.game == null ? null : worstScore(m.game, SIDES[side]); }
  @Override public ccue.ui.GameOver.Finish finish() { return m.game == null ? null : finish(m.game); }
  @Override public String gameKey() { return m.game == null || m.game.historySize() == 0 ? "" : m.game.encodedHistory().get(0); }

  /** The log's closing line (who won and how), in the player's language, or null. */
  static String endLine(Game g) {
    List<Msg> l = g.logMsgs();
    for (int i = l.size() - 1; i >= 0; i--) if (BattleReport.END.contains(l.get(i).key)) return I18n.r(g, l.get(i));
    return null;
  }
  /** Banner lines that mean a unit could not retreat (as Napoleonics' NO_RETREAT). */
  static final Set<String> NO_RETREAT = new HashSet<>(Arrays.asList("log.retreatBlocked"));
  /** Ranged attacks; any other attack roll is close combat. */
  static final Set<String> RANGED = new HashSet<>(Arrays.asList("roll.ranged", "roll.rolling", "roll.parthian"));
  /** How the last banner came, for the game-over window's first line (core GameOver.Host#finish, v0.177.0; as
   *  Napoleonics' GameFlow.finish): several banners in the winner's last turn, a Leader lost, a unit that could not
   *  retreat, a unit down to its last block picked off, or an objective taken; with the deciding attack and its chance.
   *  Null when the last banner did not come in the game's final turn (held objectives counted at the turn's start). */
  static ccue.ui.GameOver.Finish finish(Game g) {
    Side w = g.winner(); if (w == null) return null;
    List<Msg> why = g.bannerLog(w); List<int[]> info = g.bannerInfo(w);
    if (why.isEmpty() || info.size() != why.size()) return null;
    Msg last = why.get(why.size() - 1); int lastTurn = info.get(info.size() - 1)[0];
    if (last == null || lastTurn != g.turn()) return null;
    int inTurn = 0; for (int[] x : info) if (x[0] == lastTurn) inTurn++;
    ccue.ui.GameOver.Finish f;
    if (("banner.seize".equals(last.key) || "banner.capture".equals(last.key)) && last.args.length > 0 && last.args[0] instanceof ccaue.engine.Board.Hex) {
      f = new ccue.ui.GameOver.Finish(inTurn >= 3 ? ccue.ui.GameOver.Finish.Kind.STORM : ccue.ui.GameOver.Finish.Kind.OBJECTIVE);
      f.banners = inTurn; f.place = I18n.place(g, (ccaue.engine.Board.Hex) last.args[0]);
      return f.kind == ccue.ui.GameOver.Finish.Kind.OBJECTIVE && f.place == null ? null : f;
    }
    ccaue.engine.Piece lost = null;
    if ("banner.piece".equals(last.key) && last.args.length > 0 && last.args[0] instanceof Msg.P) {
      try { lost = g.piece(((Msg.P) last.args[0]).id); } catch (RuntimeException e) { lost = null; }
    }
    int before = info.get(info.size() - 1)[1];   // the unit's blocks before the hit that eliminated it
    boolean noRetreat = false;
    if (lost != null) {
      List<Msg> l = g.logMsgs();
      int b = -1;
      for (int i = l.size() - 1; i >= 0; i--) if ("log.banner".equals(l.get(i).key) && l.get(i).args.length > 0 && l.get(i).args[0] == w) { b = i; break; }
      for (int i = b - 1; i >= 0 && !"log.banner".equals(l.get(i).key); i--) {
        Msg x = l.get(i);
        if (NO_RETREAT.contains(x.key) && x.args.length > 0 && x.args[0] instanceof Msg.P && ((Msg.P) x.args[0]).id == lost.id) { noRetreat = true; break; }
      }
    }
    ccue.ui.GameOver.Finish.Kind k = inTurn >= 3 ? ccue.ui.GameOver.Finish.Kind.STORM
        : lost == null ? ccue.ui.GameOver.Finish.Kind.OTHER
        : lost.isLeader() ? ccue.ui.GameOver.Finish.Kind.LEADER
        : noRetreat ? ccue.ui.GameOver.Finish.Kind.NO_RETREAT
        : before == 1 ? ccue.ui.GameOver.Finish.Kind.PICKED_OFF : ccue.ui.GameOver.Finish.Kind.OTHER;
    f = new ccue.ui.GameOver.Finish(k);
    f.banners = inTurn;
    if (lost != null) f.unit = lost.isLeader() ? I18n.piece(g, lost) : unitPhrase(g, lost);
    if (lost != null) {   // the deciding attack: the winner's last roll at that unit
      for (int i = g.rolls.size() - 1; i >= 0; i--) {
        Game.Roll r = g.rolls.get(i);
        if (r.side != w || r.targetId != lost.id || r.title == null || r.title.args.length < 2 || !(r.title.args[0] instanceof Msg.P)) continue;
        if (!r.title.key.startsWith("roll.")) continue;
        ccaue.engine.Piece a; try { a = g.piece(((Msg.P) r.title.args[0]).id); } catch (RuntimeException e) { break; }
        if (a.isLeader() || a.kind == null) break;
        f.attackers = I18n.t(RANGED.contains(r.title.key) ? "ui.flow.lead.byFire" : "ui.flow.lead.byMelee", unitPhrase(g, a));
        if (!noRetreat && !lost.isLeader() && r.hitFaces != null && !r.hitFaces.isEmpty() && !r.faces.isEmpty()) {
          double[] d = new double[r.faces.size()]; Arrays.fill(d, r.hitFaces.size() / 6.0);
          f.chance = ccue.results.LuckShare.atLeast(d, Math.max(1, before));
        }
        break;
      }
    }
    return f;
  }
  /** "a Roman Light Infantry unit": the game's formal unit name with its article (Mark, 30 Dec 2026). */
  static String unitPhrase(Game g, ccaue.engine.Piece p) {
    String n = I18n.t("unit.named", I18n.side(g, p.side), I18n.t("kind." + p.kind.name()));
    boolean vowel = !n.isEmpty() && "AEIOUaeiou".indexOf(n.charAt(0)) >= 0;
    return I18n.t(vowel ? "ui.flow.lead.unitAn" : "ui.flow.lead.unit", n);
  }
  /** CCA's rows after core's: the dice rolled and the orders used, side by side (as Napoleonics; Mark, 18 Nov and 2 Dec 2026). */
  static List<EndDialog.Row> extraRows(Game g) {
    List<EndDialog.Row> r = new ArrayList<>();
    int[] dice = new int[2]; for (Game.Roll ro : g.rolls) if (ro.side != null) dice[ro.side == Side.TOP ? 0 : 1] += ro.faces.size();
    r.add(new EndDialog.Row(I18n.t("ui.flow.row.dice"), "" + dice[0], "" + dice[1]));
    int[][] now = g.ordersNow();
    int[] given = { g.ordersGiven[0] + now[0][0], g.ordersGiven[1] + now[1][0] }, used = { g.ordersUsed[0] + now[0][1], g.ordersUsed[1] + now[1][1] };
    r.add(new EndDialog.Row(I18n.t("ui.flow.row.ordersUsed"), I18n.t("ui.flow.row.ordersUsedVal", used[0], given[0]), I18n.t("ui.flow.row.ordersUsedVal", used[1], given[1]), null, false, I18n.t("ui.flow.row.ordersUsedTipCca")));
    return r;
  }
  /** Each die counted in a side's hits, as its chance of a hit, the same dice GameFigures.luck counts (an Epic
   *  Initiative die's sword or flag is the other side's hit): "Luck better than this share of games". */
  static double[] dieChances(Game g, int side) {
    List<Double> l = new ArrayList<>();
    for (Game.Roll x : g.rolls) {
      if (GameFigures.initiative(x)) { if ((x.side == Side.TOP ? 1 : 0) == side) for (int k = 0; k < x.faces.size(); k++) l.add(GameFigures.INITIATIVE_HIT_FACES / 6.0); continue; }
      if (x.hits < 0 || x.hitFaces == null || x.hitFaces.isEmpty() || x.faces.isEmpty()) continue;
      if ((x.side == Side.TOP ? 0 : 1) != side) continue;
      for (int k = 0; k < x.faces.size(); k++) l.add(x.hitFaces.size() / 6.0);
    }
    double[] d = new double[l.size()];
    for (int i = 0; i < d.length; i++) d[i] = l.get(i);
    return d;
  }
  /** {s's banners, the other's} at s's worst moment (from the log's banner lines), or null with none logged. */
  static int[] worstScore(Game g, Side s) {
    int[] b = new int[2]; int worst = -1; int[] at = null;
    for (Msg x : g.logMsgs()) {
      if (!"log.banner".equals(x.key) || x.args.length < 2 || !(x.args[0] instanceof Side) || !(x.args[1] instanceof Integer)) continue;
      b[x.args[0] == Side.TOP ? 0 : 1] = (Integer) x.args[1];
      int mine = b[s == Side.TOP ? 0 : 1], theirs = b[s == Side.TOP ? 1 : 0];
      if (theirs - mine > worst) { worst = theirs - mine; at = new int[] { mine, theirs }; }
    }
    return at;
  }

  // ---------------------------------------------------------------- Match tie-breaks

  /** The Match tie-breaks: blocks lost on by default, luck, objective banners and leaders lost offered (core v0.189.0,
   *  Mark 30 Dec 2026; before that luck, leaders and blocks were on, Mark 16 Nov 2026). */
  static ViewOptions.Opt opt(Tie t) {
    switch (t) {
      case LUCK: return ViewOptions.Opt.MATCH_BY_LUCK;
      case OBJECTIVES: return ViewOptions.Opt.MATCH_BY_OBJECTIVES;
      case LEADERS: return ViewOptions.Opt.MATCH_BY_LEADERS;
      default: return ViewOptions.Opt.MATCH_BY_BLOCKS;
    }
  }

  // ---------------------------------------------------------------- restart, play again, Match

  /** A restart can be made here: a full module (the Guest never sets a game out), or another player at the table to do it. */
  boolean mayRestart() { return m.setup != null || !Lobby.others().isEmpty(); }

  /** Start this scenario again with the same options: the same sides, or the sides changed. asMatch: the new game is
   *  the return game of a Match (game 1 just ended), or game 1 of a new Match. With another player at the table, he is
   *  asked first; the one with a full module sets it out (the asker when he can). */
  @Override public void restart(boolean swap, boolean asMatch) {
    Game g = m.game; if (g == null || m.scenarioName == null) return;
    String tag = asMatch ? over.matchTag() : "";   // the starter's tie-breaks, for both players (Mark, 30 Dec 2026)
    if (!Lobby.others().isEmpty() && m.mySide() != null) {
      String id = m.requestTag + "-x" + (++m.requestSeq) + tag;
      String kind = asMatch ? "MATCH" : swap ? "SWAP" : "SAME";
      pending.put(id, new Object[] { swap, asMatch });
      GameModule.getGameModule().getServer().sendToOthers(new CCAUEModule.RequestCmd(id, "RESTART", m.mySide().name(), kind + (m.setup != null ? "" : ":THEY")));
      m.panelFlash(I18n.t("ui.flow.restartProposed"));
      return;
    }
    if (m.setup == null) { m.panelFlash(I18n.t("ui.flow.guestRestart")); return; }
    doRestart(swap, asMatch, true);
  }
  /** From More… during a game: confirm first (the game in hand ends; its log is kept). */
  void restartAsked(boolean swap) {
    Game g = m.game; if (g == null || g.historySize() == 0) return;
    int ok = JOptionPane.showConfirmDialog(m.holder, I18n.t(swap ? "ui.flow.restartAskSwap" : "ui.flow.restartAsk"), I18n.t("ui.flow.restartTitle"), JOptionPane.OK_CANCEL_OPTION);
    if (ok == JOptionPane.OK_OPTION) restart(swap, false);
  }
  final Map<String, Object[]> pending = new HashMap<>();

  /** The other player asks to restart: agree (and change seats here when the sides change) or refuse. When the asker
   *  has only the Guest Module (":THEY"), this full module sets the new game out. */
  void answerRestart(CCAUEModule.RequestCmd r) {
    Game g = m.game; if (g == null) return;
    String[] p = r.payload.split(":");
    String kind = p[0]; boolean weSetUp = p.length > 1 && "THEY".equals(p[1]);
    String who = I18n.side(g, Side.valueOf(r.from));
    String q = I18n.t("MATCH".equals(kind) ? "ui.flow.askMatch" : "SWAP".equals(kind) ? "ui.flow.askSwap" : "ui.flow.askRestart", who);
    if ("MATCH".equals(kind)) q = over.askMatch(q, r.id);   // tie-breaks that differ from the standard, told before the start (Mark, 30 Dec 2026)
    int ok = JOptionPane.showConfirmDialog(m.holder, q, I18n.t("ui.flow.restartTitle"), JOptionPane.YES_NO_OPTION);
    boolean yes = ok == JOptionPane.YES_OPTION && (!weSetUp || m.setup != null);
    if (yes && !"SAME".equals(kind)) swapMySeat();
    GameModule.getGameModule().getServer().sendToOthers(new CCAUEModule.ReplyCmd(r.id, yes));
    if (yes && weSetUp) doRestart(!"SAME".equals(kind), "MATCH".equals(kind), false);
  }
  /** A reply to our restart request; true when it was one. */
  boolean onReply(CCAUEModule.ReplyCmd r) {
    Object[] run = pending.remove(r.id); if (run == null) return false;
    SwingUtilities.invokeLater(() -> {
      if (!r.accepted) { m.panelFlash(I18n.t("ui.module.declined")); return; }
      boolean swap = (Boolean) run[0], asMatch = (Boolean) run[1];
      if (m.setup != null) doRestart(swap, asMatch, true);
      else if (swap) swapMySeat();   // the Guest: the opponent's full module sets it out; our seat changes here
    });
    return true;
  }

  /** This computer's player takes the other side (a side held here; solo and hot-seat play both and keep them). */
  void swapMySeat() {
    Side mine = m.mySide(); if (mine == null || m.game == null) return;
    m.claimSide(CCAUEModule.toChoice(CCAUEModule.rosterName(mine.other())));
  }

  /** mySwap: this client changes its own seat (the asker; the answerer changed his before replying). */
  void doRestart(boolean swap, boolean asMatch, boolean mySwap) {
    Game g = m.game; if (g == null || m.setup == null) return;
    String scen = m.scenarioName;
    Set<String> o = new TreeSet<>();
    for (String x : g.options()) {
      if (x.startsWith("DICE:")) { o.add("SECURE_DICE"); continue; }   // secure dice again, from a new service game
      if (x.startsWith("BY:") || x.startsWith(MatchScore.OPTION)) continue;
      if (x.equals(ccaue.engine.HiddenHands.OPTION) || x.equals(ccaue.engine.HiddenHands.PROOF) || x.equals(ccaue.engine.HiddenHands.ROLLS) || x.equals(ccaue.engine.HiddenHands.DECK1) || x.equals(ccaue.engine.HiddenHands.RULES) || x.equals(ccaue.engine.HiddenHands.EPIC) || x.equals(ccaue.engine.HiddenHands.MORE) || x.equals(ccaue.engine.HiddenHands.ARMIES) || x.equals(ccaue.engine.HiddenHands.COUNTS) || x.equals(ccaue.engine.HiddenHands.DAYS) || x.startsWith(ccaue.engine.HiddenHands.PILE2)) continue;   // hidden hands: the new game asks again
      if (x.startsWith("AI:") && swap) {   // the computer takes the side the player leaves
        String[] f = x.split(":", 3);
        if (f.length >= 2) { o.add("AI:" + (f[1].equals("TOP") ? "BOTTOM" : "TOP") + (f.length > 2 ? ":" + f[2] : "")); continue; }
      }
      o.add(x);
    }
    if (asMatch) {
      String id = Integer.toHexString(g.encodedHistory().get(0).hashCode() & 0x7fffffff);
      o.add(over.nextMatchOption(id, GameFigures.of(g)));
    }
    if (swap && mySwap && m.mySide() != null) swapMySeat();
    over.close();
    AutoLog.end();   // this game's log is finished; the new game is logged on its own
    m.startNew(scen, o);
    m.startGame();
  }

  // ---------------------------------------------------------------- save and exit

  /** The folder and base name for the game's exports: beside its log, or a new game folder in the scenario's logs. */
  File[] exportBase() {
    File log = AutoLog.current;
    if (log != null) return new File[] { log.getParentFile(), new File(log.getParentFile(), log.getName().replaceFirst("\\.vlog$", "")) };
    File dir = AutoLog.folder(m.logName()); dir.mkdirs();
    File f = AutoLog.nextFile(dir);
    return new File[] { f.getParentFile(), new File(f.getParentFile(), f.getName().replaceFirst("\\.vlog$", "")) };
  }

  void exitDialog() {
    Game g = m.game; if (g == null) return;
    // the photo and the video are the map's own buttons, not here (Mark, 21 Nov 2026)
    JCheckBox vsav = new JCheckBox(I18n.t("ui.flow.exit.vsav"), true), blog = new JCheckBox(I18n.t("ui.flow.exit.blog"), true);
    JPanel p = new JPanel(); p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
    for (JComponent c : new JComponent[] { vsav, blog }) p.add(c);
    p.add(Box.createVerticalStrut(6));
    p.add(new JLabel(I18n.t("ui.flow.exit.where", exportBase()[0].getPath())));
    Object[] opts = { I18n.t("ui.flow.exit.saveExit"), I18n.t("ui.flow.exit.saveOnly"), I18n.t("ui.flow.exit.cancel") };
    int ch = JOptionPane.showOptionDialog(m.holder, p, I18n.t("ui.flow.exit.title"), JOptionPane.DEFAULT_OPTION, JOptionPane.PLAIN_MESSAGE, null, opts, opts[0]);
    if (ch != 0 && ch != 1) return;
    List<String> done = save(vsav.isSelected(), false, blog.isSelected());
    File dir = exportBase()[0];
    if (!done.isEmpty()) GameModule.getGameModule().warn(I18n.t("ui.flow.saved", String.join(", ", done)));
    Runnable close = ch == 0 ? () -> SwingUtilities.invokeLater(() -> GameModule.getGameModule().getGameState().closeGame()) : null;
    List<File> files = new ArrayList<>(); for (String n : done) files.add(new File(dir, n));
    String msg = I18n.t("ui.saved.done", files.size()) + (ch == 0 ? "\n" + I18n.t("ui.saved.thenClose") : "");
    if (files.isEmpty() && close != null) close.run();
    else if (!files.isEmpty()) ccaue.ui.SavedFiles.show(m.holder, I18n.t("ui.flow.exit.title"), msg, files, close);
  }

  /** Save the chosen exports beside the game's log; the files written. */
  List<String> save(boolean vsav, boolean jpg, boolean blog) {
    List<String> out = new ArrayList<>();
    Game g = m.game; if (g == null) return out;
    AutoLog.flush();
    File base = exportBase()[1];
    String pic = null;
    if (jpg) {
      File f = new File(base.getPath() + ".jpg");
      try { javax.imageio.ImageIO.write(picture(g), "jpg", f); out.add(f.getName()); pic = f.getName(); } catch (Exception e) { GameModule.getGameModule().warn(I18n.t("ui.flow.saveFailed", f.getName(), String.valueOf(e.getMessage()))); }
    }
    if (blog) {
      File f = new File(base.getPath() + " report.md");
      String md = BattleReport.markdown(g, new String[] { m.playerName(Side.TOP), m.playerName(Side.BOTTOM) }, CCAUEModule.VERSION, pic, java.time.LocalDate.now());
      try { java.nio.file.Files.write(f.toPath(), md.getBytes(java.nio.charset.StandardCharsets.UTF_8)); out.add(f.getName()); } catch (Exception e) { GameModule.getGameModule().warn(I18n.t("ui.flow.saveFailed", f.getName(), String.valueOf(e.getMessage()))); }
    }
    if (vsav) {
      File f = new File(base.getPath() + ".vsav");
      try { GameModule.getGameModule().getGameState().saveGame(f); out.add(f.getName()); } catch (Exception e) { GameModule.getGameModule().warn(I18n.t("ui.flow.saveFailed", f.getName(), String.valueOf(e.getMessage()))); }
    }
    return out;
  }

  /** The map's photo button (Mark, 21 Nov 2026): the picture's file, in the game's folder, named by the game and the
   *  action it shows ("… action 123.jpg"), or "… end.jpg" once the game is over. */
  File photoFile() {
    Game g = m.game; if (g == null || g.historySize() == 0) return null;
    return new File(exportBase()[1].getPath() + (g.phase() == Game.Phase.OVER ? " end" : " action " + g.historySize()) + ".jpg");
  }
  /** Takes the photo (the battlefield as it stands, with its band) into the game's folder; its name on the prompt bar. */
  void takePhoto() {
    Game g = m.game; File f = photoFile(); if (g == null || f == null || f.exists()) return;
    AutoLog.flush();
    try { javax.imageio.ImageIO.write(picture(g), "jpg", f); m.panel.note(I18n.t("ui.photo.saved", f.getName())); }
    catch (Exception e) { GameModule.getGameModule().warn(I18n.t("ui.flow.saveFailed", f.getName(), String.valueOf(e.getMessage()))); }
    m.panel.board().repaint();
  }
  /** The battlefield as it stands, with a band above it naming the battle and the score. */
  BufferedImage picture(Game g) {
    JComponent board = m.panel.board();
    int w = Math.max(400, board.getWidth()), h = Math.max(300, board.getHeight()), band = 44;
    BufferedImage im = new BufferedImage(w, h + band, BufferedImage.TYPE_INT_RGB);
    Graphics2D g2 = im.createGraphics();
    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON); g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    g2.setColor(new Color(0x2b2a33)); g2.fillRect(0, 0, w, band);
    MatchScore.Figures f = GameFigures.of(g);
    boolean over = g.phase() == Game.Phase.OVER;
    String title = I18n.text().scenarioPart(g.scenario, "name") + "  —  " + (!over ? I18n.t("ui.photo.action", g.historySize()) : f.winner < 0 ? I18n.t("ui.flow.over.draw") : I18n.t("ui.flow.over.wins", I18n.side(g, f.winner == 0 ? Side.TOP : Side.BOTTOM)))
        + "  " + I18n.side(g, Side.TOP) + " " + f.banners[0] + " – " + f.banners[1] + " " + I18n.side(g, Side.BOTTOM);
    g2.setColor(new Color(0xf3ecd6)); g2.setFont(new Font("SansSerif", Font.BOLD, 18)); g2.drawString(title, 14, 29);
    g2.translate(0, band);
    if (board.getWidth() > 0 && board.getHeight() > 0) board.printAll(g2);
    g2.dispose();
    return im;
  }
}
