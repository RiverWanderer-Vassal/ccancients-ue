// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.vassal;
import ccue.vassal.DiceService;
import ccue.engine.Side;
import ccue.engine.Fair;

import ccaue.engine.Action;
import ccaue.engine.*;
import ccaue.engine.Types.*;
import ccaue.ui.*;
import java.awt.*;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.*;
import java.util.List;
import javax.swing.*;
import VASSAL.build.AbstractConfigurable;
import VASSAL.build.Buildable;
import VASSAL.build.GameModule;
import VASSAL.build.module.GameComponent;
import VASSAL.build.module.PlayerRoster;
import VASSAL.build.module.documentation.HelpFile;
import VASSAL.command.Command;
import VASSAL.command.CommandEncoder;
import VASSAL.command.NullCommand;

/**
 * Commands & Colors: Ancients - Ultimate Edition for Vassal — the rules-enforced game, hosted in VASSAL.
 *
 * VASSAL provides the window, chat, server play, PBEM logs and save files; the rules engine (ccaue.engine) holds the
 * game. Every player input is one engine Action, carried in an {@link ActionCmd} with the dice and draws its
 * originating client generated, so all clients, logs and saves replay to the same state. Saves store the scenario
 * code and the action history ({@link StateCmd}).
 *
 * Sides: VASSAL's player roster has "Top", "Bottom" and "Solo". CCA armies change with every scenario (Carthaginian,
 * Roman, Greek…), so the roster names the scenario's two positions, as its set-up map does: Top is the army whose
 * baseline is the top edge in the published scenario, Bottom the other. The module shows them with the army's name
 * ("Top: Carthaginian").
 */
public final class CCAUEModule extends AbstractConfigurable implements GameComponent, CommandEncoder, Controller {
  static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(CCAUEModule.class);   // Vassal's errorLog (light graphics summary)
  static final String P_ACTION = "CCAUEA\t", P_STATE = "CCAUES\t", P_REQUEST = "CCAUEQ\t", P_REPLY = "CCAUEY\t", P_SETUP = "CCAUEU\t", P_TEXT = "CCAUET\t", P_GUEST = "CCAUEG\t", P_CHECK = "CCAUEK\t", P_TABLE = "CCAUEW\t", P_VERSION = "CCAUEV\t", P_SEATS = "CCAUEP\t";
  /** The pointer (Pointer.java), live: who, where, x, y, flashing, on; never logged. Its flashes in the log (by email).
   *  Older modules skip both. */
  static final String P_POINTER = "CCAUEX\t", P_POINTMARK = "CCAUEM\t";
  /** Player clocks (0.1.93): game key, record, whether to say it (Pause / Resume). Older modules skip it. */
  static final String P_CLOCKS = "CCAUEC\t";
  /** The game's wall-clock times (core GameTimes, v0.154.0; as CCN UE's CCN6T, Mark, 16 Nov 2026): the whole record after
   *  each saved or sent state, and in the starting state of the game's log, kept current, so one file holds the whole
   *  game with its times for posting. Older modules skip it and the actions are untouched. Never rename it. */
  static final String P_TIMES = "CCAUEI\t";
  /** This module's version: the build's, or for tests the one in -Dccaue.test.version. */
  static String version() { return System.getProperty("ccaue.test.version", VERSION); }
  public static final String VERSION = "0.1.428";
  /** GMT Games' Fan Creation Policy notice (Mark, 12 Dec 2026): these three lines, in Help › About (wrapped, never cut
   *  off), LICENSE.txt and the README. */
  public static final String[] GMT_NOTICE = {
      "Vassal module produced under GMT Games' Fan Creation Policy (gmtgames.com/t-licensing.aspx).",
      "All original game content for Commands & Colors: Ancients is copyright and TM GMT Games, LLC, and may be used only under that policy.",
      "An unofficial community project; not an official GMT Games release." };
  /** About's last line in place of the notice's third (Mark, 12 Dec 2026: "let's not keep repeating 'unofficial'"; the
   *  About picture's old wording, "nice and succinct"). LICENSE.txt and the README keep the notice's three lines. */
  static final String ABOUT_UNOFFICIAL = "Unofficial: not a GMT product, and not endorsed by GMT Games or Richard Borg.";
  /** GMT's notice as About shows it (an HTML line, which wraps; Mark, 12 Dec 2026): "Produced under GMT Games' Fan
   *  Creation Policy", the policy's name a link ({@link ccaue.ui.AboutLinks}), the copyright line, and
   *  {@link #ABOUT_UNOFFICIAL}. */
  static String gmtNoticeHtml() {
    return "Produced under GMT Games' " + ccaue.ui.AboutLinks.POLICY_LINK + ".<br>"
        + GMT_NOTICE[1].replace("&", "&amp;").replace("<", "&lt;") + "<br>" + ABOUT_UNOFFICIAL;
  }
  /** A line of sight thread shared with Cmd / Ctrl (LosThread): who, from, to, and a flag kept for 0.1.111 (no longer used). Never logged;
   *  older modules skip it. */
  static final String P_LOS = "CCAUEH\t";
  static final String ROSTER_TOP = "Top", ROSTER_BOTTOM = "Bottom";

  private static CCAUEModule instance;

  /** The live bridge (a game against a v4.3 player in a v4.3 room, through UE's hidden v4.3 player; LegacyRooms): where this
   *  player's steps go instead of the server; null otherwise. */
  static volatile java.util.function.Consumer<String> bridgeOut;
  /** The live bridge: the battle is on the board but the hands are not dealt yet (nobody's move). */
  static volatile boolean bridgeWaiting;
  /** The live bridge: the game as read from the v4.3 room (the scenario's code, the whole history), and this player's side. */
  static void bridgeState(String code, List<String> history, Side mine) {
    CCAUEModule m = instance; if (m == null) return;
    m.loadState(code, history);
    if (m.game != null && mine != null && m.mySide() != mine) m.claimSide(toChoice(rosterName(mine)), false);
  }
  /** The live bridge: one step of the v4.3 player's (or one of this player's, with the v4.3 player's dice), as read from the room. */
  static void bridgeAct(String enc) {
    CCAUEModule m = instance; if (m == null || m.game == null) return;
    ActionCmd c = new ActionCmd("", enc);
    try { GameModule.getGameModule().getLogger().log(c); } catch (RuntimeException ignored) { }
    m.receive(c);
  }
  /** The live bridge: the history size at which this player last let the v4.3 player's attack go by (sent once). */
  int bridgeStandAt = -1;
  /** The scenario's code (the key saves and logs carry). */
  String scenarioName;
  /** The text of the scenario in play (#20): it travels with the game (CCAUET), so a game replays as it was set out and the
   *  Guest Module, which has no library, can open it. */
  String scenarioText;
  Game game;
  GamePanel panel;
  public JPanel holder;
  JPanel startCard;
  int requestSeq;
  /** A random id for this run's requests. Never GameModule.getUserId(): in VASSAL that is the player's password. */
  final String requestTag = Fair.nonce().substring(0, 12);
  /** Game over and what next (core standards). */
  final GameFlow flow = new GameFlow(this);
  @Override public void restartGame(boolean swap) { flow.restartAsked(swap); }
  @Override public File photoFile() { return flow.photoFile(); }
  @Override public Map<String, String> seatHolders() {
    Map<String, String> m = new LinkedHashMap<>(); PlayerRoster pr = roster(); if (pr == null) return m;
    String me = GameModule.getUserId(); Set<String> here = playersHere();
    for (PlayerRoster.PlayerInfo pi : pr.getPlayers()) {
      if (pi.getSide() == null || !(me.equals(pi.playerId) || here.contains(pi.playerName))) continue;
      String c = toChoice(pi.getSide()); if (isSeat(c)) m.putIfAbsent(c, pi.playerName);
    }
    return m;
  }
  @Override public void takePhoto() { flow.takePhoto(); }
  @Override public void videoOfGame() { File p = flow.photoFile(); if (p != null) videoOfGame(new File(p.getPath().replaceFirst("\\.jpg$", ""))); }
  @Override public boolean canRestart() { return flow.mayRestart(); }
  @Override public void showGameOver() { flow.showOver(); }
  @Override public void afterRefresh() { flow.afterAction(); autoFlags(); autoForced(); tickClocks(); }

  // ---------------------------------------------------------------- player clocks (core v0.17.0; standards "Player clocks")
  /** The clocks, or null: online games only, from their start (an email, file, hot-seat or solo game has none, nor one
   *  that goes online part-way). They travel beside the record (ClocksCmd), never in it. */
  ccue.engine.PlayerClocks clocks;
  /** The game the clocks (or their absence) belong to: its first step; and the step they last saw. */
  String clocksGame; int clocksStep = -1;
  void tickClocks() {
    if (game == null || game.historySize() == 0) return;
    String key = game.scenario.code + "/" + game.encodedHistory().get(0);
    if (!key.equals(clocksGame)) {   // a new game: clocks when it starts online
      clocksGame = key; clocksStep = -1;
      clocks = opponentPresent() && game.historySize() <= 3 ? new ccue.engine.PlayerClocks(Side.TOP.name(), Side.BOTTOM.name()) : null;
    }
    if (clocks == null) return;
    long now = System.currentTimeMillis();
    clocks.hold(game.phase() == Game.Phase.OVER || panel != null && panel.board().busy(), now);
    if (game.historySize() != clocksStep) {   // a step: the clock flips to the side the game now waits on (and a pause ends)
      clocksStep = game.historySize();
      Decision d = game.decision();
      clocks.waitOn(d == null || d.side == null ? null : d.side.name(), now);
    }
  }
  @Override public void afterClockTick() { if (clocks != null && game != null) clocks.hold(game.phase() == Game.Phase.OVER || panel != null && panel.board().busy(), System.currentTimeMillis()); }
  @Override public String clockText(Side s) { return clocks == null ? null : ccue.engine.PlayerClocks.format(clocks.ms(s.name(), System.currentTimeMillis())); }
  @Override public boolean clocksPaused() { return clocks != null && clocks.paused(); }
  @Override public String clocksPausedBy() { return clocks == null ? null : clocks.pausedBy(); }
  @Override public void toggleClocks() {
    if (clocks == null || observer()) return;
    long now = System.currentTimeMillis();
    if (clocks.paused()) { clocks.resume(now); panelFlash(I18n.t("ui.clock.resumedBy", myName())); } else { clocks.pause(myName(), now); panelFlash(I18n.t("ui.clock.pausedBy", myName())); }
    if (onServer()) GameModule.getGameModule().getServer().sendToOthers(new ClocksCmd(clocksGame, clocks.encode(now), true));   // the table pauses together
  }
  /** The clocks beside the game: in saves and logs (restore), and to the table on Pause / Resume. */
  public static final class ClocksCmd extends Command {
    final String game, record; final boolean said;
    ClocksCmd(String game, String record, boolean said) { this.game = game; this.record = record; this.said = said; }
    @Override protected void executeCommand() {
      CCAUEModule m = instance; if (m == null) return;
      ccue.engine.PlayerClocks c = ccue.engine.PlayerClocks.decode(record, System.currentTimeMillis()); if (c == null) return;
      boolean wasPaused = m.clocks != null && m.clocks.paused();
      m.clocks = c; m.clocksGame = game; if (m.game != null) m.clocksStep = m.game.historySize();
      if (said && c.paused() != wasPaused) m.panelFlash(I18n.t(c.paused() ? "ui.clock.pausedBy" : "ui.clock.resumedBy", c.pausedBy() == null || c.pausedBy().isEmpty() ? "?" : c.pausedBy()));
      if (m.panel != null) m.panel.repaint();
    }
    @Override protected Command myUndoCommand() { return null; }
  }
  String forcedDoneFor;
  /** A retreat, evade or leader's retreat with only one way to go is made by itself, and animated like any move (Mark,
   *  16 Nov 2026: "make retreats automatically for those steps where there is no other option"). The engine already
   *  takes a step with one hex by itself; this answers what is left: a leader whose only way is off the battlefield,
   *  and any such choice with a single hex and nothing else. An ordinary logged action; never in Manual or for the computer. */
  void autoForced() {
    Game g = game; if (g == null) return;
    Decision d = g.decision();
    if (d == null || !canActOn(d) || g.manual(d.side) || computerSeatNow(g) != null || replayingLog()) return;
    if (!rollPending.isEmpty() || !awaitingCommit.isEmpty() || serviceBusy) return;
    Action a = null;
    if (d.kind == Decision.Kind.LEADER_RETREAT && d.hexes.isEmpty() && d.options.size() == 1 && d.options.contains("OFF")) a = new Action(Action.Type.LEADER_RETREAT, "OFF");
    else if ((d.kind == Decision.Kind.RETREAT || d.kind == Decision.Kind.LEADER_RETREAT) && d.hexes.size() == 1 && d.options.isEmpty() && !d.canDecline)
      a = new Action(d.kind == Decision.Kind.RETREAT ? Action.Type.RETREAT : Action.Type.LEADER_RETREAT, d.hexes.get(0).toString());
    if (a == null) return;
    String key = g.encodedHistory().get(0) + "#" + g.historySize();
    if (key.equals(forcedDoneFor)) return;
    forcedDoneFor = key;
    final Action act = a;
    javax.swing.Timer t = new javax.swing.Timer(450, e -> {   // a moment, so the step before it is seen
      Decision now = game == null ? null : game.decision();
      if (now == null || now.kind != d.kind || game.historySize() != g.historySize()) return;
      try { act(act); } catch (IllegalArgumentException ex) { /* the player answers */ }
    });
    t.setRepeats(false); t.start();
  }
  /** The flags decision answered here already (its game, history length). */
  String flagsDoneFor;
  /**
   * Flags answered by themselves (Mark, 16 Nov 2026): a flag that may be ignored, but whose retreat would cost blocks,
   * is ignored; the rest are taken. Worked out by trying each answer on a copy of the game (the retreat played out
   * along its only or first route): the fewest flags ignored that loses no more blocks than ignoring them all. When
   * taking every flag costs nothing, the player still chooses (retreat or hold). The answer is an ordinary logged action.
   * A rule, not a choice (Mark, 24 Nov 2026: "if the retreat would cause block loss and can be ignored, it should be
   * ignored"; as CCN since 3 Nov): always, for every player; never in Manual (the players keep the rules there) or for
   * the computer (it answers for itself).
   */
  void autoFlags() {
    Game g = game; if (g == null) return;
    Decision d = g.decision();
    if (d == null || d.kind != Decision.Kind.IGNORE_FLAGS || !canActOn(d) || g.manual(d.side) || computerSeatNow(g) != null) return;
    if (!rollPending.isEmpty() || !awaitingCommit.isEmpty() || serviceBusy || replayingLog()) return;
    String key = g.encodedHistory().get(0) + "#" + g.historySize();
    if (key.equals(flagsDoneFor)) return;
    flagsDoneFor = key;
    int unit = d.subject, max = d.max; int[] loss = new int[max + 1];
    List<String> h = g.encodedHistory();
    for (int k = 0; k <= max; k++) {
      try {
        Game c = g.copyOrReplay();
        int before = c.piece(unit).blocks;
        c.apply(new Action(Action.Type.IGNORE_FLAGS, String.valueOf(k)));
        for (int i = 0; i < 30; i++) {
          Decision x = c.decision();
          if (x == null || x.kind != Decision.Kind.RETREAT || x.subject != unit || x.hexes.isEmpty()) break;
          c.apply(new Action(Action.Type.RETREAT, x.hexes.get(0).toString()));
        }
        Piece u = c.piece(unit);
        loss[k] = before - (u.gone ? 0 : u.blocks);
      } catch (RuntimeException e) { return; }   // anything unexpected: the player answers
    }
    // the rule itself is core's (FlagIgnore.fewest, v0.136.0, from this code): the fewest flags that lose no more blocks
    // than any other answer; no card or counter in CCA changes a retreat once flags are rolled
    int k = ccue.engine.FlagIgnore.fewest(loss, false, false);
    if (k == ccue.engine.FlagIgnore.ASK || k == 0) return;   // ignoring saves nothing: the player chooses
    final int n = k;
    if (ccue.engine.FlagIgnore.askForMore(k, max)) {   // more may be ignored: voluntary, so asked at once, with k as the least (core v0.153.0; Mark, 29 Dec 2026)
      SwingUtilities.invokeLater(() -> {
        Decision now = game == null ? null : game.decision();
        if (now == null || now.kind != Decision.Kind.IGNORE_FLAGS || game.historySize() != g.historySize()) return;
        ccaue.ui.GamePanel.setFlagsLeast(game, now, n);
        if (panel != null) panel.refresh();
        panelFlash(I18n.t("ui.flags.least", I18n.piece(game, game.piece(unit)), n));
      });
      return;
    }
    SwingUtilities.invokeLater(() -> {
      Decision now = game == null ? null : game.decision();
      if (now == null || now.kind != Decision.Kind.IGNORE_FLAGS || game.historySize() != g.historySize()) return;
      try { act(new Action(Action.Type.IGNORE_FLAGS, String.valueOf(n))); panelFlash(I18n.t("ui.flags.auto", I18n.piece(game, game.piece(unit)), n)); }
      catch (IllegalArgumentException ex) { /* the player answers */ }
    });
  }
  @Override public boolean replayingLog() { GameModule gm = GameModule.getGameModule(); return gm != null && gm.getBasicLogger() != null && gm.getBasicLogger().isReplaying(); }
  final Map<String, Action> pendingOverrides = new HashMap<>();

  // ---------------------------------------------------------------- secure dice between the two clients (see Fair)
  /** This client's chain for this session: its secret, its published commitment and the links used so far. */
  String mySecret, myCommit; int myUsed;
  /** The opponent's commitment (the chain their responder answers our rolls from). */
  String peerCommit;
  /** What every computer checks a secured roll against (0.1.129; Mark, 22 Nov 2026): each side's announced chain, the
   *  last number of each chain seen this session (the next answer must be the very next number, not one further on, so
   *  a responder cannot pick among several), and the step each number was used for (a redo shows it again). */
  final Map<String, String> sideCommit = new HashMap<>(), chainHead = new HashMap<>(), linkCore = new HashMap<>();
  /** The roller's own value and the chain first asked, per action, kept when it has to ask again (a refusal or a
   *  restart), so staying silent or saying no can never get a different roll. */
  final Map<String, String> askValue = new HashMap<>(), askPin = new HashMap<>();
  /** Actions waiting for the opponent's answer: request id -> action (with the value sent). */
  final Map<String, Action> rollPending = new HashMap<>();
  final Map<String, String> rollValue = new HashMap<>(), rollPin = new HashMap<>();
  /** Actions waiting for the opponent's commitment before they can be sent as requests. */
  final List<Action> awaitingCommit = new ArrayList<>();
  javax.swing.Timer rollTimer;
  static final int ROLL_WAIT_MS = 20000;

  void resetSecure() { mySecret = myCommit = peerCommit = null; myUsed = 0; queued.clear(); sideCommit.clear(); chainHead.clear(); linkCore.clear(); askValue.clear(); askPin.clear(); rollPending.clear(); rollValue.clear(); awaitingCommit.clear(); if (rollTimer != null) rollTimer.stop(); }
  void sendCommit() {
    if (mySide() == null || GameModule.getGameModule().getServer() == null) return;
    if (!amResponder()) { GameModule.getGameModule().getServer().sendToOthers(new RequestCmd("c" + (++requestSeq), "COMMITQ", mySide().name(), "")); return; }   // ask the other side's responder
    if (mySecret == null) { mySecret = Fair.secret(); myCommit = Fair.link(mySecret, 0); myUsed = 0; }
    sideCommit.put(mySide().name(), myCommit); chainHead.putIfAbsent(myCommit, myCommit);
    GameModule.getGameModule().getServer().sendToOthers(new RequestCmd("c" + (++requestSeq), "COMMIT", mySide().name(), myCommit));
  }
  /** Both players online with sides: rolls and draws are agreed between the two clients. */
  boolean securePlay() { return game != null && game.options().contains("SEEDED") && opponentPresent(); }
  /** Would this action roll dice or draw cards? (tried on a copy of the game) */
  boolean needsRandom(Action a) {
    try { Game copy = game.copyOrReplay(); copy.applyRecorded(Action.decode(a.core())); return copy.lastStepRevealed(); }
    catch (RuntimeException ex) { return false; }
  }
  void requestRoll(Action a) {
    if (peerCommit == null) { awaitingCommit.add(a); sendCommit(); startRollTimer(); return; }
    String id = requestTag + "-r" + (++requestSeq), value = askValue.computeIfAbsent(a.core(), k -> Fair.nonce());
    askPin.putIfAbsent(a.core(), peerCommit);
    rollPending.put(id, a); rollValue.put(id, value); rollPin.put(id, peerCommit);
    GameModule.getGameModule().getServer().sendToOthers(new RequestCmd(id, "ROLL", mySide().name(), a.core() + "\u0001" + value + "\u0001" + peerCommit));
    panelFlash(I18n.t("ui.module.secureWaiting"));
    startRollTimer();
  }
  void startRollTimer() {
    if (rollTimer == null) { rollTimer = new javax.swing.Timer(ROLL_WAIT_MS, e -> rollTimeout()); rollTimer.setRepeats(false); }
    rollTimer.restart();
  }
  /** No answer from the opponent's client: the player may roll here instead (marked unsecured). */
  void rollTimeout() {
    if (rollPending.isEmpty() && awaitingCommit.isEmpty()) return;
    List<Action> waiting = new ArrayList<>(rollPending.values()); waiting.addAll(awaitingCommit);
    if (!diceQuiet()) {   // after "Don't interrupt again in this game": rolled here at once, the log says so (Mark, 22 Nov 2026)
      int ok = JOptionPane.showConfirmDialog(holder, I18n.t("ui.module.secureNoAnswer"), I18n.t("ui.module.secureTitle"), JOptionPane.YES_NO_OPTION);
      if (ok != JOptionPane.YES_OPTION) { startRollTimer(); return; }
    }
    rollPending.clear(); rollValue.clear(); awaitingCommit.clear();
    Side other = mySide() == null ? null : mySide().other();
    for (Action a : waiting) { askValue.remove(a.core()); askPin.remove(a.core()); diceNote(a, other, "SILENT", "-"); }
    for (Action a : waiting) { try { actLocal(Action.decode(a.core())); } catch (IllegalArgumentException ex) { panelFlash(I18n.err(game, ex)); } }
    drainQueued();
  }
  /** The opponent's client asks for our answer: check it, make the seed, apply the action and send it to everyone. */
  void answerRoll(RequestCmd r) {
    showAll();   // the opponent's earlier steps first, in order
    String[] p = r.payload.split("\u0001");
    if (p.length != 3 || myCommit == null || !p[2].equals(myCommit)) { GameModule.getGameModule().getServer().sendToOthers(new ReplyCmd(r.id, false)); sendCommit(); return; }
    Action x;
    try {
      x = Action.decode(p[0]);
      Decision d = game.decision();
      if (x.type != Action.Type.OVERRIDE && x.type != Action.Type.CONCEDE && (d == null || d.side == null || !d.side.name().equals(r.from))) throw new IllegalArgumentException("not their decision");
      String link = Fair.link(mySecret, myUsed + 1);
      x.withSeed('P', Fair.seed(p[1], link, x.core()), p[1] + ":" + link + ":" + myCommit);
      game.applyRecorded(x);
      timelineAction(false);
      myUsed++;
      chainHead.put(myCommit, link); linkCore.put(link, x.core());
    } catch (RuntimeException ex) { GameModule.getGameModule().getServer().sendToOthers(new ReplyCmd(r.id, false)); return; }
    GameModule.getGameModule().sendAndLog(new ActionCmd(r.from, x.encode()));
    recordPrint(); sendCheck();
    AutoLog.flushSoon();
    TestReports.acted(this);
    if (panel != null) panel.refresh();
  }
  /**
   * A secured roll arrived: every computer checks it on its own, with nothing sent and no wait (0.1.129; Mark, 22 Nov
   * 2026): its result is the one its proof gives, it comes from the other side's announced chain, and its number is the
   * very next one of that chain (or one already seen for this same step: a redo). The roller's computer checks too that
   * its own value was used and that the chain is the one it first asked. A roll that fails stands as played; the player
   * is told plainly what happened and what can be done, and the roller's computer puts the same words in the game log.
   */
  void checkSecured(Action a, String roller) {
    if (a.provenance() != 'P' || a.proof() == null) return;
    String core = a.core(), mine = null;
    for (Map.Entry<String, Action> e : rollPending.entrySet()) if (e.getValue().core().equals(core)) mine = e.getKey();
    String[] f = a.proof().split(":");
    String answerer = null;
    if (f.length == 3) for (Map.Entry<String, String> e : sideCommit.entrySet()) if (e.getValue().equals(f[2])) answerer = e.getKey();
    String why = verdict(a.proof(), core, a.seed(), roller, answerer, chainHead, linkCore, mine == null ? null : askValue.get(core), mine == null ? null : askPin.get(core));
    if ("redo".equals(why)) return;
    Side from = answerer != null ? Side.valueOf(answerer) : roller != null && !roller.isEmpty() ? Side.valueOf(roller).other() : null;
    if (mine != null) {
      rollPending.remove(mine); rollValue.remove(mine); rollPin.remove(mine); askValue.remove(core); askPin.remove(core);
      if (rollPending.isEmpty() && rollTimer != null) rollTimer.stop();
      drainQueued();
    }
    if (why == null) return;
    if (mine != null) {   // in the game log, for every computer; the roller may have it rolled again (its computer did not make it)
      final String w = why; final Side rs = mySide();
      SwingUtilities.invokeLater(() -> { diceNote(a, from, "BAD", w); diceAlert(a, from, "BAD", w, rs, true); });
    }
    else GameModule.getGameModule().warn(diceText(a, from, "BAD", why, roller == null || roller.isEmpty() ? null : Side.valueOf(roller)));
  }
  /**
   * The check every computer makes of a roll secured between two computers (possibly core: cc-ue-core fair-play.md):
   * null when it is sound, "redo" for a step shown again with the number it had, else why it fails (log.dice.why.*).
   * {@code heads}: each chain's last number seen (moved on here); {@code used}: each number's step (added to here);
   * {@code value}, {@code pin}: the roller's own value and the chain it first asked (null on other computers).
   */
  public static String verdict(String proof, String core, String seed, String roller, String answerer, Map<String, String> heads, Map<String, String> used, String value, String pin) {
    String[] f = proof.split(":");
    if (f.length != 3) return "form";
    String v = f[0], link = f[1], commit = f[2], why = null;
    String seen = used.get(link);
    if (seen != null && !seen.equals(core)) why = "reused";
    else if (seen != null && value == null) return "redo";
    String made; try { made = Fair.seed(v, link, core); } catch (RuntimeException ex) { made = null; }
    if (why == null && (made == null || !made.equals(seed))) why = "result";
    if (why == null && roller != null && !roller.isEmpty() && roller.equals(answerer)) why = "ownSide";
    String head = heads.get(commit);
    int steps = Fair.stepsTo(link, head != null ? head : commit, Fair.CHAIN);
    if (why == null && head == null && steps <= 0) why = "chain";   // a chain announced before this computer joined: only "further on" can be told
    if (why == null && head != null && steps != 1) why = steps > 1 ? "skipped" : "chain";
    if (why == null && value != null && !v.equals(value)) why = "value";
    if (why == null && pin != null && !commit.equals(pin)) why = "newChain";
    if (steps > 0) heads.put(commit, link);   // kept in step with the chain, whatever the verdict
    used.putIfAbsent(link, core);
    return why;
  }
  /** On the other side's commander's computer: a roll the roller made here unanswered (its note, then the roll itself). */
  void noticeUnanswered(Action a) {
    Side me = mySide(); if (me == null || game == null) return;
    if (a.type == Action.Type.NOTE && a.args.size() == 8 && "DICE".equals(a.arg(0)) && "SILENT".equals(a.arg(2)) && !me.name().equals(a.arg(1)) && amResponder()) { silentFrom = Side.valueOf(a.arg(1)); return; }
    if (silentFrom != null && a.type != Action.Type.NOTE) {
      Side roller = silentFrom; silentFrom = null;
      if (a.provenance() == 'P' || a.provenance() == 'S') return;   // secured after all
      final Action roll = a;
      SwingUtilities.invokeLater(() -> diceAlert(roll, me, "SILENT", "-", roller, true));
    }
  }
  /** The kind of roll, for the warning: a battle's dice, or another roll or card draw. */
  static String diceWhat(Action a) {
    switch (a.type) { case ATTACK: case BONUS_ATTACK: case RESPOND: return "battle"; default: return "other"; }
  }
  /** The name of the player whose computer secures {@code s}'s answers (its responder), never anything else of theirs. */
  String securerName(Side s) {
    PlayerRoster pr = roster(); if (pr == null || s == null) return I18n.t("ui.dice.someone");
    String best = null; int bestRank = 99; String bestId = null;
    for (PlayerRoster.PlayerInfo pi : pr.getPlayers()) if (sideOfRoster(pi.getSide()) == s) {
      int rank = "OCLRF".indexOf(ScenarioBrowser.seatOf(toChoice(pi.getSide())));
      if (rank < bestRank || (rank == bestRank && pi.playerId.compareTo(bestId) < 0)) { bestRank = rank; bestId = pi.playerId; best = pi.playerName; }
    }
    return best == null || best.trim().isEmpty() ? I18n.t("ui.dice.someone") : best;
  }
  /** What the player is told: the same words as the game log's line (log.dice.*). */
  String diceText(Action a, Side from, String kind, String why, Side roller) {
    Side r = roller != null ? roller : from != null ? from.other() : null;
    String rs = r == null ? "" : I18n.side(game, r), who = securerName(from);
    String what = I18n.t("log.dice.what." + diceWhat(a)), turn = String.valueOf(game == null ? 0 : game.turn());
    return "SILENT".equals(kind) ? I18n.t("log.dice.silent", rs, who, what, turn) : I18n.t("log.dice.bad", rs, who, what, turn, I18n.t("log.dice.why." + why));
  }
  /** Games in which the player chose "Don't interrupt again": later dice warnings go to the battle log only. */
  final Set<String> quietDice = new HashSet<>();
  boolean diceQuiet() { return game != null && quietDice.contains(gameKey(game)); }
  /**
   * The warning as a window, once the roll is on the board (Mark, 22 Nov 2026: "It should be allowable for an unverified
   * roll to be undo/redone. no need to switch to manual ... We don't want a stream of this popup"): to the player whose
   * computer did not make the roll (the roller when the other side's computer made it badly; the other side's commander
   * when the roller made it unanswered), with "Undo it and roll again (secured)" and "Don't interrupt again in this game".
   */
  void diceAlert(Action a, Side from, String kind, String why, Side roller, boolean canRedo) {
    if (game == null || diceQuiet()) return;
    JCheckBox quiet = new JCheckBox(I18n.t("ui.dice.quiet"));
    JLabel text = new JLabel("<html><div style='width:440px'>" + diceText(a, from, kind, why, roller).replace("&", "&amp;").replace("<", "&lt;") + "</div></html>");
    JPanel p = new JPanel(new BorderLayout(0, 10)); p.add(text, BorderLayout.CENTER); p.add(quiet, BorderLayout.SOUTH);
    Object[] opts = canRedo ? new Object[] { I18n.t("ui.dice.redo"), I18n.t("ui.dice.keep") } : new Object[] { I18n.t("ui.dice.keep") };
    int k = JOptionPane.showOptionDialog(holder, p, I18n.t("ui.module.secureTitle"), JOptionPane.DEFAULT_OPTION, JOptionPane.WARNING_MESSAGE, null, opts, opts[0]);
    if (quiet.isSelected() && game != null) quietDice.add(gameKey(game));
    if (canRedo && k == 0) redoRoll(a.core(), roller, kind, why);
  }
  /** Take an unverified roll back and roll it again through the secure dice: done by the roller's side (only it may act
   *  for it), asked for by the other side's commander. The same action, so nothing else can be chosen instead. */
  void redoRoll(String core, Side roller, String kind, String why) {
    if (roller == null || mySide() == null) return;
    if (mySide() == roller) { doRedo(core, kind, why, myName()); return; }
    GameModule.getGameModule().getServer().sendToOthers(new RequestCmd("d" + (++requestSeq), "REDOROLL", mySide().name(), core + "\u0001" + kind + "\u0001" + why + "\u0001" + myName()));
    panelFlash(I18n.t("ui.dice.redoAsked", securerName(roller)));
  }
  void doRedo(String core, String kind, String why, String asker) {
    showAll();
    if (game == null) return;
    List<String> h = game.encodedHistory();
    int at = -1;
    for (int i = h.size() - 1; i >= 0; i--) {
      Action x = Action.decode(h.get(i));
      if (x.core().equals(core)) { at = i; break; }
      if (!(x.type == Action.Type.NOTE && "DICE".equals(x.arg(0)))) break;   // only the roll, and its dice notes, may follow
    }
    Action roll = Action.decode(core);
    if (at < 0) { panelFlash(I18n.t("ui.dice.redoTooLate", I18n.t("log.dice.what." + diceWhat(roll)))); return; }
    if (!rollPending.isEmpty() || !awaitingCommit.isEmpty() || serviceBusy || checking) { panelFlash(I18n.t("ui.module.secureWaiting")); return; }
    List<String> back = new ArrayList<>(h.subList(0, at));
    loadState(scenarioName, back);
    sendAndLogEach(state(back));
    server.undone(back.size());
    try {
      actLocal(new Action(Action.Type.NOTE, "DICE", mySide().name(), "REDONE", asker, diceWhat(roll), why, String.valueOf(game.turn())));
      act(Action.decode(core));
    } catch (IllegalArgumentException ex) { refused(ex); }
  }
  /** The roller made a roll here, unanswered: the other side's commander is offered to have it rolled again, once it lands. */
  Side silentFrom; String silentWhy;
  /** The warning, put in the game's own log as a note so every computer, the saved game and the video carry it. */
  void diceNote(Action a, Side from, String kind, String why) {
    Side me = mySide();
    if (game == null || me == null) return;
    try { actLocal(new Action(Action.Type.NOTE, "DICE", me.name(), kind, securerName(from), diceWhat(a), why, String.valueOf(game.turn()))); }
    catch (RuntimeException ex) { GameModule.getGameModule().warn(diceText(a, from, kind, why, me)); }   // an older table: said here at least
  }

  public static CCAUEModule getInstance() { return instance; }

  // ---------------------------------------------------------------- Buildable / Configurable

  @Override public String[] getAttributeNames() { return new String[0]; }
  @Override public String[] getAttributeDescriptions() { return new String[0]; }
  @Override public Class<?>[] getAttributeTypes() { return new Class<?>[0]; }
  @Override public void setAttribute(String key, Object value) { }
  @Override public String getAttributeValueString(String key) { return null; }
  @Override public Class<?>[] getAllowableConfigureComponents() { return new Class<?>[0]; }
  @Override public HelpFile getHelpFile() { return null; }
  public static String getConfigureTypeName() { return "CCA Ultimate Edition rules engine"; }
  @Override public void removeFrom(Buildable parent) { }

  /** The module's Settings tabs, the same four as every UE game (core SettingsTabs; Mark, 30 Dec 2026): Game Display,
   *  Game Manual, Game Setup, Game System. No tab is named after the module. */
  static String DISPLAY_TAB = "Game Display", MANUAL_TAB = "Game Manual", SETUP_TAB = "Game Setup", SYSTEM_TAB = "Game System";
  /** Kept for callers that name one tab: what each new game starts with. */
  static String PREFS_TAB = SETUP_TAB;
  /** The settings (by key, without "ccaue.") that are not in Game Display. */
  static final java.util.Set<String> MANUAL_KEYS = new java.util.HashSet<>(Arrays.asList("MANUAL_CLICKOMATIC", "MANUAL_HINTS", "MANUAL_HOVER"));
  static final java.util.Set<String> SETUP_KEYS = new java.util.HashSet<>(Arrays.asList("QUICK_START", "SOLO_SHOW_HANDS", "PASS_AND_PLAY",
      "SOLO_RANDOM_FIRST_STRIKE", "AUTO_END_PHASE", "ASK_BEFORE_WASTE", "ASK_ONLY_WITH_CARD", "TEST_REPORTS",   // (pointer flashes in Display: core SettingsTabs.SHARED logPointers, v0.226.0)
      "MATCH_BY_LUCK", "MATCH_BY_OBJECTIVES", "MATCH_BY_LEADERS", "MATCH_BY_BLOCKS", "TOUR_MODE"));
  static final java.util.Set<String> SYSTEM_KEYS = new java.util.HashSet<>(Arrays.asList("AUTO_LOG", "DICE_URL", "START_AT_BROWSER",
      "UPDATE_CHECK", "DOCK_NAME"));
  /** The tab a setting sits in (core SettingsTabs.Tab), by its key. */
  static String tabOf(String key) {
    String k = key == null ? "" : key.replaceFirst("^ccaue\\.", "").replaceFirst("\\.choice$", "");
    if (key != null && key.equals(DOCK_NAME_PREF)) return SYSTEM_TAB;
    return MANUAL_KEYS.contains(k) ? MANUAL_TAB : SETUP_KEYS.contains(k) ? SETUP_TAB : SYSTEM_KEYS.contains(k) ? SYSTEM_TAB : DISPLAY_TAB;
  }

  /** The module's name in the Mac Dock (core DockName), on unless the player turns it off. */
  static final String DOCK_NAME_PREF = "ccaue.DOCK_NAME";
  @Override public void addTo(Buildable parent) {
    // the module's name in the Mac Dock, not "java" (core DockName, standard "The module's own Dock icon"; Mark, 8 Dec
    // 2026; as CCN UE): on stock Vassal the Player restarts once through a link named after the module
    if (ccue.vassal.DockName.restart(GameModule.getGameModule().getGameName(), DOCK_NAME_PREF)) return;
    instance = this;
    ccue.ui.GraphicsCards.start();   // the graphics card(s) for reports, read in the background (core v0.141.0)
    ScenarioBrowser.offerable = sc -> OfferWindow.any(sc, 0);   // Where › Find an opponent: a battle some place can play (core OfferScreen)
    AutoLog.onBegin = this::timelineBegan;
    AutoLog.names = () -> game == null ? null : new String[] { game.scenario.code, logPlayer(Side.TOP), logPlayer(Side.BOTTOM), gameKey(game) };
    // every window ends with the game's short id ("Chat · CCA 001 b0fa9e"), the main window names the battle (core
    // WindowNames/MainTitle v0.257.0, as Medieval)
    SwingUtilities.invokeLater(() -> ccue.vassal.MainTitle.install(GameModule.getGameModule(), "CCA", GameModule.getGameModule() == null ? null : GameModule.getGameModule().getGameName(),
        () -> game == null ? null : (game.scenario.code + " " + gameKey(game)).trim(), () -> game == null ? null : game.scenario.name, I18n::t));
    SwingUtilities.invokeLater(() -> ccue.vassal.VassalHooks.guard("chat log", () -> {   // the chat indexed by game position and saved beside the log (core ChatLog, standard "Chat log"; until 0.1.322 CCA had none)
      ccue.vassal.ChatLog.position = () -> { CCAUEModule m = getInstance(); return m == null || m.game == null ? null : TestReports.index(m.game); };
      ccue.vassal.ChatLog.install(GameModule.getGameModule().getChatter());
    }));
    BugReports.install(); BugReports.installFeedback();   // + Feedback… in the tutorial and the scenario browser (core v0.41.0)   // errors in this module's code come to its own issue form first (VASSAL 3.8 bug handlers)
    ccue.ui.ClickLatency.install();   // every click and key timed to the screen's answer, by control (core v0.34.0; shown in test reports)
    ccue.ui.WindowRules.install();   // no window of the module ever stays above another program's (core v0.31.0; Mark, 21 Nov 2026)
    GameModule gm = GameModule.getGameModule();
    // text bundles and scenarios live in the module archive (VASSAL's class loader does not serve them as resources)
    Text.setResourceLoader(name -> { try { return gm.getDataArchive().getInputStream(name); } catch (IOException e) { return null; } });
    Scenarios.setLoader(name -> { try { return gm.getDataArchive().getInputStream(name); } catch (IOException e) { return null; } });
    if (!Edition.GUEST) Scenarios.setUserTexts(UserScenarios::texts);   // My scenarios (Save scenario): the Full module only
    Text.setOverrides(lang -> {   // reviewers' corrections: <VASSAL conf dir>/ccaue/ccaue_<lang>.properties
      File f = new File(VASSAL.Info.getConfDir(), "ccaue/ccaue_" + lang + ".properties");
      try { return f.exists() ? new FileInputStream(f) : null; } catch (IOException e) { return null; }
    });
    I18n.setLanguage(VASSAL.i18n.Resources.getLocale().getLanguage());
    DISPLAY_TAB = I18n.t("ui.prefs.tabUi"); MANUAL_TAB = I18n.t("ui.prefs.tabManual");   // core SettingsTabs' keys
    SETUP_TAB = I18n.t("ui.prefs.tabGame"); SYSTEM_TAB = I18n.t("ui.prefs.tabSystem");
    PREFS_TAB = SETUP_TAB;
    // the four tabs in the standard order before any setting is added (core SettingsOrder, v0.226.0; the overnight review
    // found Ancients' tabs Display, Setup, System, Manual)
    ccue.vassal.SettingsOrder.open(gm.getPrefs(), I18n::t);
    gm.addCommandEncoder(this);
    installTable();
    gm.getGameState().addGameComponent(this);
    Art.setLoader(name -> {   // sounds in sounds/, pictures in art/ (core standards, "Art outside images/": VASSAL tiles
      // every picture in images/ on a new version's first opening, and the module never shows those tiles); images/ is
      // tried last, an older module's layout
      String first = name.matches("(?i).*\\.(wav|mp3|ogg)$") ? "sounds/" : "art/";
      for (String dir : new String[] { first, "images/" })
        try { return gm.getDataArchive().getInputStream(dir + name); } catch (IOException e) { }
      return null;
    });
    holder = new JPanel(new CardLayout());
    holder.setMinimumSize(new Dimension(300, 200));
    holder.add(new JPanel(), "empty");
    // VASSAL's chat (server play, PBEM messages) where the player chose: below the game, beside it, in its own window or
    // folded to the typing line (core v0.46.0 ChatPlace; Mark, 24 Nov 2026: "I think we need detach and/or placement options")
    gm.getPlayerWindow().getControlPanel().add(ccue.vassal.ChatPlaceLink.install("ccaue", DISPLAY_TAB, I18n::t, holder), BorderLayout.CENTER);
    ccaue.ui.BoardCanvas.stepsWaiting = this::stepsWaiting;   // the board is busy while received steps wait their turn (cause before effect)
    if (!GraphicsEnvironment.isHeadless()) ccaue.ui.TooltipStay.install();   // hover text stays while the pointer is on the control (core register tooltip.stays)
    ScreenLayoutsCca.install(this, gm);   // a layout for each set of screens (core v0.49.0; Mark, 26 Nov 2026)
    if (!Edition.GUEST) {   // tournament schedules (core ccue.tournament, as Medieval): the approved ones fetched at most once a day, off the event thread
      ccaue.ui.Tournaments.init(VERSION, new File(VASSAL.Info.getConfDir(), "ccaue/tournaments").toPath());
      // Recently played in the scenario browser (core RecentlyPlayed, v0.262.0): kept in the module's own folder, filled
      // the first time from the games already in the player's game folder
      try {
        ccue.ui.RecentlyPlayed rp = new ccue.ui.RecentlyPlayed(new File(VASSAL.Info.getConfDir(), "ccaue/recently-played.txt"));
        if (rp.isNew()) { java.util.Set<String> known = new java.util.HashSet<>(Scenarios.all().keySet()); rp.seedFrom(AutoLog.base(), "CCA", known::contains); }
        ScenarioBrowser.recent = rp;
      } catch (RuntimeException e) { e.printStackTrace(); }
      Thread tf = new Thread(ccaue.ui.Tournaments::refresh, "CCA tournaments"); tf.setDaemon(true); tf.start();
      // who the player is in a tournament: their Discord sign-in, the commandsandcolors.net name found from it, and the
      // secret their tournament codes come from (core TournamentSignIn)
      ccue.vassal.TournamentSignIn.wire(ccaue.ui.Tournaments.P, holder, I18n::t);
    }
    ccue.vassal.VassalHooks.guard("Discord status", this::startDiscord);   // the player's Discord status: "Playing Vassal · C&C Ancients · Issus (333 BC)" (core v0.50.0)
    ccaue.ui.GamePanel.comment = () -> TestReports.comment(this);   // F8, More… (test reports and comments)
    ccue.vassal.VassalHooks.guard("old settings", () -> migratePrefs(gm));   // the module's settings carried over from its old name (core v0.6.4 names)
    newInstall = gm.getPrefs().getStoredValue("ccaue.QUICK_START") == null;   // none of this module's settings yet: Quick setup first
    // display options in File > Preferences > CCA Ultimate Edition (persisted by VASSAL)
    java.util.Map<ViewOptions.Opt, VASSAL.configure.Configurer> optCfgs = new java.util.EnumMap<>(ViewOptions.Opt.class);   // shown, by option
    java.util.Map<ViewOptions.Several, VASSAL.configure.StringEnumConfigurer> severalCfgs = new java.util.EnumMap<>(ViewOptions.Several.class);
    for (ViewOptions.Opt o : ViewOptions.Opt.values()) {
      if (o == ViewOptions.Opt.CARD_ZOOM) { cardZoomPref(gm); continue; }   // Enlarge cards on hover: a choice of three (core CardZoom)
      if (o == ViewOptions.Opt.CARD_HINT) { cardHintPref(gm); continue; }   // the put-away hint: On hover / Always / Off (core CardLanding.Hint)
      if (ViewOptions.RETIRED.contains(o)) continue;   // the old Unit details ticks: neither offered nor read (core v0.223.0)
      ViewOptions.Several sv = ViewOptions.Several.of(o);
      if (sv != null) {   // ticks that contradicted each other, now one choice of several (core standard of 14 Dec 2026); each
        // option keeps its own stored key, not shown
        VASSAL.configure.BooleanConfigurer stored = new VASSAL.configure.BooleanConfigurer("ccaue." + o.name(), null, o.def);
        gm.getPrefs().addOption(null, stored); restorable(stored, o.def, I18n.t(sv.label) + ": " + o.text());
        ViewOptions.setQuiet(o, Boolean.TRUE.equals(stored.booleanValue()));
        stored.addPropertyChangeListener(e -> { ViewOptions.setQuiet(o, Boolean.TRUE.equals(stored.booleanValue())); syncSeveral(severalCfgs); });
        if (sv.listedAt(o) && !sv.sub()) { severalPref(gm, sv, severalCfgs); if (sv == ViewOptions.Several.FIGHTS) severalPref(gm, ViewOptions.Several.CLOSEUP_STYLE, severalCfgs); }
        continue;
      }
      Object[] ch = ViewOptions.choice(o);
      if (ch != null) {   // a choice of two in Preferences too (standards, "The same option, the same words"); stored as before
        VASSAL.configure.BooleanConfigurer stored = new VASSAL.configure.BooleanConfigurer("ccaue." + o.name(), null, o.def);
        gm.getPrefs().addOption(null, stored);   // kept, not shown
        String onT = I18n.t((String) ch[2]), offT = I18n.t((String) ch[3]);
        restorable(stored, o.def, I18n.t((String) ch[1]));
        VASSAL.configure.StringEnumConfigurer pick = new VASSAL.configure.StringEnumConfigurer("ccaue." + o.name() + ".choice", (ViewOptions.PARENT.containsKey(o) ? PREF_SUB_MARK : "") + I18n.t((String) ch[1]), new String[] { onT, offT });
        addPref(gm, pick);
        pick.setValue(Boolean.TRUE.equals(stored.booleanValue()) ? onT : offT);   // the stored setting decides (the shown words may change with the language)
        ViewOptions.setQuiet(o, Boolean.TRUE.equals(stored.booleanValue()));
        pick.addPropertyChangeListener(e -> { boolean v = onT.equals(pick.getValueString()); stored.setValue(v); ViewOptions.setQuiet(o, v); });
        stored.addPropertyChangeListener(e -> { boolean v = Boolean.TRUE.equals(stored.booleanValue()); ViewOptions.setQuiet(o, v); String t = v ? onT : offT; if (!t.equals(pick.getValueString())) pick.setValue(t); });
        optCfgs.put(o, pick);
        continue;
      }
      // a sub-option under its parent with the branch mark (core standard of 14 Dec 2026)
      VASSAL.configure.BooleanConfigurer cfg = new VASSAL.configure.BooleanConfigurer("ccaue." + o.name(), (ViewOptions.PARENT.containsKey(o) ? PREF_SUB_MARK : "") + o.text(), o.def);
      addPref(gm, cfg); restorable(cfg, o.def, o.text());
      ViewOptions.setQuiet(o, Boolean.TRUE.equals(cfg.booleanValue()));
      cfg.addPropertyChangeListener(e -> ViewOptions.setQuiet(o, Boolean.TRUE.equals(cfg.booleanValue())));
      optCfgs.put(o, cfg);
    }
    ccue.ui.UnitDetails.setSummary(ViewOptions.on(ViewOptions.Opt.UNIT_SUMMARY_ON_HOVER));   // Unit summary on hover (core v0.224.0); Shift always gives the full details
    syncSeveral(severalCfgs);   // each choice of several shows what its ticks now are (it was worked out before they were read)
    for (java.util.Map.Entry<ViewOptions.Opt, ViewOptions.Opt> e : ViewOptions.PARENT.entrySet()) {   // greyed while the parent is off
      VASSAL.configure.Configurer child = optCfgs.get(e.getKey()), up = optCfgs.get(e.getValue());
      if (child == null || !(up instanceof VASSAL.configure.BooleanConfigurer)) continue;
      VASSAL.configure.BooleanConfigurer pc = (VASSAL.configure.BooleanConfigurer) up;
      subOf(child, () -> Boolean.TRUE.equals(pc.booleanValue()), pc);
    }
    if (optCfgs.get(ViewOptions.Opt.TILT) != null && severalCfgs.get(ViewOptions.Several.PIECES) != null) {   // the tilted board: not with Labels (core v0.237.0)
      VASSAL.configure.StringEnumConfigurer pc = severalCfgs.get(ViewOptions.Several.PIECES);
      String labels = ViewOptions.Several.PIECES.text("LABELS");
      subOf(optCfgs.get(ViewOptions.Opt.TILT), () -> !labels.equals(pc.getValueString()), pc);
    }
    if (severalCfgs.get(ViewOptions.Several.CLOSEUP_STYLE) != null && severalCfgs.get(ViewOptions.Several.FIGHTS) != null) {   // the close-up's style: only with the close-up
      VASSAL.configure.StringEnumConfigurer fc = severalCfgs.get(ViewOptions.Several.FIGHTS);
      String closeUp = ViewOptions.Several.FIGHTS.text("CLOSEUP");
      subOf(severalCfgs.get(ViewOptions.Several.CLOSEUP_STYLE), () -> closeUp.equals(fc.getValueString()), fc);
    }
    // ---- The game's question is hard to miss (core v0.112.0 PromptAttention; Mark, 22 Dec 2026): the prompt strip's gold
    // edge while the game waits for this screen's answer, strongly in the first games / always / never
    { final String[] ak = { "FIRST_GAMES", "ALWAYS", "NEVER" }; final String[] an = new String[3];
      for (int i = 0; i < 3; i++) an[i] = I18n.t("ui.attention." + ak[i]);
      VASSAL.configure.StringEnumConfigurer ac = new VASSAL.configure.StringEnumConfigurer("ccaue.PROMPT_ATTENTION", I18n.t("ui.attention.pref"), an);
      ac.setValue(an[0]); addPref(gm, ac); restorable(ac, an[0], null);
      Runnable ap = () -> ccue.ui.PromptAttention.setMode(ccue.ui.PromptAttention.Mode.valueOf(ak[Math.max(0, java.util.Arrays.asList(an).indexOf(ac.getValueString()))]));
      ap.run(); ac.addPropertyChangeListener(e -> ap.run());
    }
    // ---- the answers' side in the question strip (core standard "Answer buttons on the left or right", v0.140.0, from CCN;
    // Mark, 22 Dec 2026: "a left hand mode that reverses the order to put the buttons from the left"): right by default
    { final String[] sk = { "RIGHT", "LEFT" }; final String[] sn = new String[2];
      for (int i = 0; i < 2; i++) sn[i] = I18n.t("ui.answers." + sk[i]);
      VASSAL.configure.StringEnumConfigurer sc = new VASSAL.configure.StringEnumConfigurer("ccaue.ANSWERS_SIDE", I18n.t("ui.answers.pref"), sn);
      sc.setValue(sn[0]); addPref(gm, sc); restorable(sc, sn[0], null);
      Runnable ap = () -> ccaue.ui.GamePanel.setAnswersLeft(java.util.Arrays.asList(sn).indexOf(sc.getValueString()) == 1);
      ap.run(); sc.addPropertyChangeListener(e -> ap.run());
    }
    // ---- Graphics (core v0.97.0 GraphicsPower; standard "Light graphics on slow computers"; Mark, 17 Dec 2026: "not just
    // allow - actually turn off and grey out the option to switch it on"): Automatic (light on a computer measured as
    // slow) / Full / Light; the heavy options greyed with the reason while light, the saved choices kept
    { final String[] gk = { "AUTO", "FULL", "LIGHT" }; final String[] gn = new String[3];
      for (int i = 0; i < 3; i++) gn[i] = I18n.t("ui.light." + gk[i]);
      VASSAL.configure.StringEnumConfigurer gc = new VASSAL.configure.StringEnumConfigurer("ccaue.GRAPHICS", I18n.t("ui.light.pref"), gn);
      gc.setValue(gn[0]); addPref(gm, gc); restorable(gc, gn[0], null);
      Runnable ap = () -> ccue.ui.GraphicsPower.setMode(ccue.ui.GraphicsPower.Mode.valueOf(gk[Math.max(0, java.util.Arrays.asList(gn).indexOf(gc.getValueString()))]));
      ap.run(); gc.addPropertyChangeListener(e -> ap.run());
      // hidden: the real frames found this computer too slow in an earlier session (cleared by choosing Full)
      final VASSAL.configure.BooleanConfigurer slow = new VASSAL.configure.BooleanConfigurer("ccaue.GRAPHICS_SLOW_2", null, false);   // _2: verdicts of 0.1.311, made at the screen's pixel count and from whole-board redraws, are dropped (Mark, 18 Dec 2026)
      gm.getPrefs().addOption(null, slow);
      ccue.ui.GraphicsPower.restore(Boolean.TRUE.equals(slow.booleanValue()));
      ccue.ui.GraphicsPower.setSaver(v -> SwingUtilities.invokeLater(() -> { slow.setValue(v); try { gm.getPrefs().save(); } catch (IOException ignored) { } }));
      gc.addPropertyChangeListener(e -> { if (gn[1].equals(gc.getValueString()) && Boolean.TRUE.equals(slow.booleanValue())) slow.setValue(false); });
      ccue.ui.GraphicsPower.addListener(() -> SwingUtilities.invokeLater(() -> {
        LOG.info("CCAue: " + ccue.ui.GraphicsPower.summary());
        ViewOptions.lightChanged(); lightPrefs(optCfgs, severalCfgs);
        if (ccue.ui.GraphicsPower.light() && panel != null && game != null) gm.warn(I18n.t("ui.light.now"));
      }));
      lightPrefs(optCfgs, severalCfgs);
    }
    { // dice to the table, once, for players who had the old default (Mark, 19 Nov 2026; core standards): the tray stays a choice
      VASSAL.configure.BooleanConfigurer moved = new VASSAL.configure.BooleanConfigurer("ccaue.DICE_TABLE_091", null, Boolean.FALSE);
      gm.getPrefs().addOption(null, moved);
      if (!Boolean.TRUE.equals(moved.booleanValue())) {
        moved.setValue(Boolean.TRUE);
        gm.getPrefs().setValue("ccaue." + ViewOptions.Opt.DICE_ON_BOARD.name(), Boolean.TRUE); ViewOptions.setQuiet(ViewOptions.Opt.DICE_ON_BOARD, true);
        try { gm.getPrefs().save(); } catch (IOException ignored) { }
      }
    }
    ViewOptions.setSaver((o, v) -> {
      gm.getPrefs().setValue("ccaue." + o.name(), v);
      try { gm.getPrefs().save(); } catch (IOException ignored) { }
    });
    ccue.vassal.VassalHooks.guard("tours", () -> Tours.register(gm));
    ScenarioBrowser.hiddenHandsOffered = HiddenPlay.OFFERED;   // hidden hands: built in, offered once switched on
    ScenarioBrowser.toursOff = Tours::off; ScenarioBrowser.setToursOff = Tours::setOff;
    ccaue.ui.GamePanel.debugHeader = () -> BugReports.environment();   // the debug details start with the module and computer
    { // the UE dice service's address (for testing another copy of the service; normally left as it is)
      if (System.getProperty("ccaue.diceUrl") != null) DiceService.url = System.getProperty("ccaue.diceUrl");   // the module's own test setting (core reads -Dccue.diceUrl)
      VASSAL.configure.StringConfigurer du = new VASSAL.configure.StringConfigurer("ccaue.DICE_URL", I18n.t("ui.module.diceUrl"), DiceService.HOME);
      addPref(gm, du); restorable(du, DiceService.HOME, null);
      if (System.getProperty("ccaue.diceUrl") == null && du.getValueString() != null && !du.getValueString().trim().isEmpty()) DiceService.url = du.getValueString().trim();
      du.addPropertyChangeListener(e -> { String v = du.getValueString(); if (v != null && !v.trim().isEmpty()) DiceService.url = v.trim(); });
      ccue.vassal.FairPlaySignIn.checkAtStart();   // signed in with Discord? new games then tell Fair Play who started them (core v0.95.0)
    }
    { // hover delay: VASSAL's own module-wide setting (General tab), registered here since the battlefield is the module's own
      String label, tab; try { label = VASSAL.i18n.Resources.getString("CounterDetailViewer.delay_prompt"); tab = VASSAL.i18n.Resources.getString("Prefs.general_tab"); }
      catch (RuntimeException e) { label = "Delay before automatic stack display (ms)"; tab = "General"; }
      VASSAL.configure.IntConfigurer hd = new VASSAL.configure.IntConfigurer(VASSAL.build.module.map.CounterDetailViewer.PREFERRED_DELAY, label, ViewOptions.hoverDelay());
      gm.getPrefs().addOption(tab, hd);
      ViewOptions.setHoverDelay(hd.getIntValue(ViewOptions.hoverDelay()));
      hd.addPropertyChangeListener(e -> ViewOptions.setHoverDelay(hd.getIntValue(ViewOptions.hoverDelay())));
    }
    SwingUtilities.invokeLater(() -> syncMute(gm));   // after VASSAL's own options are registered
    { // Double-click: no effect / skip to the next phase (always) / only if it can be undone
      String[] modes = ViewOptions.DOUBLE_CLICK_MODES, labels = new String[modes.length];
      for (int i = 0; i < modes.length; i++) labels[i] = I18n.t("ui.dblclick." + modes[i]);
      VASSAL.configure.StringEnumConfigurer dc = new VASSAL.configure.StringEnumConfigurer("ccaue.DOUBLE_CLICK", I18n.t("ui.dblclick"), labels);
      dc.setValue(labels[2]);
      addPref(gm, dc); restorable(dc, labels[2], null);
      java.util.function.Consumer<String> apply = v -> { for (int i = 0; i < modes.length; i++) if (labels[i].equals(v) || modes[i].equals(v)) ViewOptions.setDoubleClick(modes[i], false); };
      apply.accept(dc.getValueString());
      dc.addPropertyChangeListener(ev -> apply.accept(dc.getValueString()));
      ViewOptions.setDoubleClickSaver(m -> { for (int i = 0; i < modes.length; i++) if (modes[i].equals(m)) { dc.setValue(labels[i]); try { gm.getPrefs().save(); } catch (IOException ignored) { } } });
    }
    ccue.vassal.HangWatch.start("CCA UE " + VERSION, () -> AutoLog.folder("x").getParentFile());   // a stalled screen writes "hang <time>.txt" to the logs folder (cc-ue-core v0.8.0)
    new javax.swing.Timer(1000, e -> startWatch()).start();   // seats change while a battle waits to start: Start follows (#30)
    new javax.swing.Timer(5000, e -> heartbeat()).start();
    ScenarioBrowser.inMainRoom = Lobby::inMainRoom;   // #43
    ScenarioBrowser.onDisconnect = Lobby::disconnect;
    ScenarioBrowser.onJoin = Edition.GUEST ? this::guestJoin : this::joinGame;   // the browser's foot, beside Start (core standard, as CCN UE)
    ScenarioBrowser.onOpen = Edition.GUEST ? this::guestOpen : () -> Lobby.showOpen(holder, AutoLog.folder("x").getParentFile());
    ScenarioBrowser.onNewScenario = Edition.GUEST ? null : text -> ScenarioEditor.open(holder, text, myName(),   // New scenario (Full module only)
        (code, t) -> { File f = UserScenarios.save(code, t); Scenarios.reload(); SwingUtilities.invokeLater(() -> { if (browser != null && browser.isShowing()) showStart(); }); return f.getPath(); });   // the browser lists it at once
    {   // the start panel's last choice (mode|side|level), a hidden module preference (Mark, 20 Nov 2026)
      VASSAL.configure.StringConfigurer last = new VASSAL.configure.StringConfigurer("ccaue.START_CHOICE", "", "");
      gm.getPrefs().addOption(null, last);
      ScenarioBrowser.loadChoice = () -> { Object v = gm.getPrefs().getValue("ccaue.START_CHOICE"); return v == null || v.toString().isEmpty() ? null : v.toString(); };
      ScenarioBrowser.storeChoice = c -> gm.getPrefs().setValue("ccaue.START_CHOICE", c);
    }
    new javax.swing.Timer(1500, e -> seatGuard()).start();   // one player per seat (Mark's Issus Epic game, 21 Nov 2026)
    lessonsDonePref = new VASSAL.configure.StringConfigurer("ccaue.LESSONS_DONE", "", "");   // the tutorial's lessons finished (hidden)
    gm.getPrefs().addOption(null, lessonsDonePref);
    if (!Edition.LITE && !Edition.GUEST) {   // Start here (core StartHere; as CCN UE's First battle path): finished, hints wanted, hidden, new player, opened once
      firstDonePref = new VASSAL.configure.BooleanConfigurer("ccaue.FIRST_BATTLE_DONE", "", Boolean.FALSE); gm.getPrefs().addOption(null, firstDonePref);
      firstHintsPref = new VASSAL.configure.BooleanConfigurer("ccaue.FIRST_BATTLE_HINTS", "", Boolean.TRUE); gm.getPrefs().addOption(null, firstHintsPref);
      firstNeverPref = new VASSAL.configure.BooleanConfigurer("ccaue.FIRST_BATTLE_HIDE", "", Boolean.FALSE); gm.getPrefs().addOption(null, firstNeverPref);
      firstOpenedPref = new VASSAL.configure.BooleanConfigurer("ccaue.FIRST_BATTLE_OPENED", "", Boolean.FALSE); gm.getPrefs().addOption(null, firstOpenedPref);
      firstNewPref = new VASSAL.configure.StringConfigurer("ccaue.FIRST_NEW", "", ""); gm.getPrefs().addOption(null, firstNewPref);
      // a new player (as CCN UE, Mark, 15 Dec 2026, option A: "never shown to players who already have games"): decided once
      if (firstNewPref.getValueString() == null || firstNewPref.getValueString().isEmpty())
        firstNewPref.setValue(lessonsDone().isEmpty() && !anyGameLogged() ? "new" : "old");
      new javax.swing.Timer(200, e -> { try { watchFirstBattle(); } catch (RuntimeException ignored) { } }).start();   // the first battles' hints
    }
    quickSetup = ccue.vassal.QuickSetupLink.install("ccaue", SYSTEM_TAB, I18n::t);   // core v0.40.0: the answers, and the names in games
    { // the GMT boxes question (as CCN UE, Mark 24 Dec 2026): a player who set the module up before the question is never
      // locked and is asked only if they go back into Quick setup… ("testers only get asked if they go back into quick setup")
      boxesExemptPref = new VASSAL.configure.BooleanConfigurer("ccaue.BOXES_EXEMPT", "", Boolean.FALSE); gm.getPrefs().addOption(null, boxesExemptPref);
      VASSAL.configure.BooleanConfigurer boxesSeen = new VASSAL.configure.BooleanConfigurer("ccaue.BOXES_SEEN", "", Boolean.FALSE); gm.getPrefs().addOption(null, boxesSeen);
      if (!Boolean.TRUE.equals(boxesSeen.getValue())) {
        if (quickSetup != null && quickSetup.answered() && quickSetup.owned() == null) boxesExemptPref.setValue(Boolean.TRUE);
        boxesSeen.setValue(Boolean.TRUE);
      }
    }
    // the Start Screen (core standards, "The Start Screen and About"; Mark, 26 Nov 2026): start at the browser instead,
    // and the check for a new version at start-up (core ModuleUpdate; on by default)
    if (!Edition.LITE) { startAtBrowserPref = new VASSAL.configure.BooleanConfigurer("ccaue.START_AT_BROWSER", st("start.startAtBrowser"), Boolean.FALSE); addPref(gm, startAtBrowserPref); restorable(startAtBrowserPref, Boolean.FALSE, null); }
    if (ccue.vassal.DockName.offered()) addPref(gm, new VASSAL.configure.BooleanConfigurer(DOCK_NAME_PREF, I18n.t("ui.prefs.dockName"), Boolean.TRUE));   // from the next opening
    if (updatesPublished()) { updateCheckPref = new VASSAL.configure.BooleanConfigurer("ccaue.UPDATE_CHECK", st("update.checkPref"), Boolean.TRUE); addPref(gm, updateCheckPref); restorable(updateCheckPref, Boolean.TRUE, null); }
    // What I've changed (core ChangedSettings, v0.128.0, from CCN): every saved setting above away from its default, with
    // Reset and Reset all; from the Display menu and at the foot of this module's settings tab
    addPref(gm, new ccue.vassal.ChangedSettings.Row(gm, CHANGED_HOST, restorable, prefsApply));
    ccaue.ui.GamePanel.changedSettings = () -> ccue.vassal.ChangedSettings.show(gm, CHANGED_HOST, restorable, prefsApply, gm.getPlayerWindow());
    // no Start Screen button on the toolbar (Mark, 27 Nov 2026: "dump this button"; 29 Nov 2026) and nothing in File (core
    // standards, "Module utilities in Tools"): Tools › Start Screen opens it (addFileMenuVideo)
    if (!Edition.LITE) MapCache.dir = new File(AutoLog.folder("x").getParentFile(), "cache");   // the Guest's maps from commandsandcolors.net   // #51: a quiet table still compares its copies
    if (Edition.GUEST) {   // #20: the Guest Module says what it is, and tells the table so that Start passes over it
      SwingUtilities.invokeLater(() -> gm.warn(I18n.t("ui.guest.line")));
      new javax.swing.Timer(4000, e -> announceGuest()).start();
    } else computerSeatSetUp(gm);   // play against the computer (core v0.7.0 computer seat), when a computer player is here
    AutoLog.quietPrompts();   // games are logged automatically: no "Start new logfile?" question
    if (quickSetup != null && !quickSetup.answered() && !Edition.GUEST && !GraphicsEnvironment.isHeadless()) EarlierModules.start();   // the classic module looked for while the module opens (Quick setup's v4 look)
    ccue.vassal.VassalHooks.guard("quick start", () -> quickStart(gm));
    SwingUtilities.invokeLater(() -> ccue.vassal.VassalHooks.guard("server hooks", () -> {
      VASSAL.build.module.ServerConnection sv = gm.getServer();
      if (sv != null) sv.addPropertyChangeListener(VASSAL.build.module.ServerConnection.CONNECTED, ev -> SwingUtilities.invokeLater(() -> { updateRetire(); if (Boolean.TRUE.equals(ev.getNewValue())) openChat(CHAT_ONLINE); }));   // online: a chat strip below opens to a readable height
      updateRetire();
    }));
    ccue.vassal.VassalHooks.guard("Help menu", this::addHelpMenu);   // optional start-up steps never stop the module loading (core v0.91.0 VassalHooks.guard)
    JButton aids = new ccue.ui.ReadableButton(I18n.t("ui.panel.playerAids"));
    aids.setToolTipText(I18n.t("ui.module.playerAidsTip"));
    PlayerAids.game = () -> game;
    aids.addActionListener(e -> PlayerAids.show(gm.getPlayerWindow()));
    gm.getToolBar().add(aids); aidsButton = aids;
    lookSettings(gm);   // the Classic Vassal look: v4.3's toolbar in its place (its Charts are the player aids)
    measureGraphics();   // light graphics on a slow computer (core v0.97.0): the drawing timed a few seconds after opening
    // #50 (Mark, 14 Nov 2026): no Play online or Resync on the toolbar. Hosting and joining go through New game › Online
    // and Join; Get the game from… and Join a game… are on the More… menu during a game.
  }

  /** The Classic Vassal look's settings (as Napoleonics' v4 style; Mark, 29 Nov 2026: "If v4 is set - settings gives just
   *  the v4 game options"): the settings that stand for the v4.3 module's Game Options, besides the look's own two (core
   *  ClassicLook); every other setting keeps its value and works as before, unseen. Decided once, as the settings are made. */
  static final java.util.Set<String> V4_PREFS = new java.util.HashSet<>(Arrays.asList(
      "ccaue.CARD_ZOOM_MODE",         // Mouseover zooms cards in hand as well as on map (now Enlarge cards on hover, core CardZoom)
      "ccaue.SOLO_SHOW_HANDS",        // Solitaire may view your hand
      "ccaue.MANUAL_CLICKOMATIC",     // Click-o-Matic (Order & Combat by Click)
      "ccaue.DRAG_MOVES",             // v4.3's drag and drop
      "ccaue.SOUND_MODE",             // Play sound when you move a piece
      "ccaue.PIECES", "ccaue.V4_NUMBER.choice",   // Show unit blocks as (Number or Icons)
      "ccaue.LEADER_NAME_PLATES",     // Label special leaders & units
      "ccaue.UNIT_SUMMARY_ON_HOVER",  // Mouseover zooms units / leaders (now Unit summary on hover; Shift for the details)
      "ccaue.AUTO_LOG"));
  /** The Classic Vassal look (core v0.209.0 ClassicLook): the look setting, the settings filter, the Quick setup bridge. */
  ccue.vassal.ClassicLook look;
  ccue.vassal.ClassicLook look(GameModule gm) {
    if (look == null) look = new ccue.vassal.ClassicLook(gm, new ccue.vassal.ClassicLook.Host() {
      public String prefix() { return "ccaue."; }
      public String text(String key, Object... args) { String t = I18n.t(key, args); return t == null || t.equals(key) ? null : t; }
      public String classicModule() { return I18n.t("ui.classic.earlierModule"); }
      public java.util.Set<String> classicKeys() { return V4_PREFS; }
      public boolean guest() { return Edition.GUEST; }
      public void applied(boolean classic) { applyLook(classic); }
      public void subOf(VASSAL.configure.Configurer child, java.util.function.BooleanSupplier parentOn, VASSAL.configure.Configurer parent) { CCAUEModule.subOf(child, parentOn, parent); }
      public void restorable(VASSAL.configure.Configurer c, Object def, String name) { CCAUEModule.this.restorable(c, def, name); }
    });
    return look;
  }
  /**
   * Enlarge cards on hover (Mark, 31 Dec 2026, "zoom - yes happy"; core CardZoom): Automatic (the default: only a card too
   * small to read on this screen), Always, Never, in place of the tick. Every player is moved to Automatic once, whatever
   * the old tick said. The old option follows it (on unless Never), so anything that reads it still agrees.
   */
  void cardZoomPref(GameModule gm) {
    String[] modes = ccue.ui.CardZoom.MODES, labels = new String[modes.length];
    for (int i = 0; i < modes.length; i++) labels[i] = I18n.t("ui.cardZoom." + modes[i]);
    VASSAL.configure.StringConfigurer moved = new VASSAL.configure.StringConfigurer("ccaue." + ccue.ui.CardZoom.MOVED, null, "");
    gm.getPrefs().addOption(null, moved);
    VASSAL.configure.StringEnumConfigurer cz = new VASSAL.configure.StringEnumConfigurer("ccaue." + ccue.ui.CardZoom.PREF, I18n.t("ui.cardZoom.label"), labels);
    cz.setValue(labels[0]); addPref(gm, cz); restorable(cz, labels[0], null);
    java.util.function.Function<String, String> mode = v -> { for (int i = 0; i < modes.length; i++) if (labels[i].equals(v) || modes[i].equals(v)) return modes[i]; return modes[0]; };
    ccue.ui.CardZoom.migrateOnce(k -> k.equals(ccue.ui.CardZoom.MOVED) ? moved.getValueString() : mode.apply(cz.getValueString()),
        (k, v) -> { if (k.equals(ccue.ui.CardZoom.MOVED)) moved.setValue(v); else cz.setValue(labels[Arrays.asList(modes).indexOf(v)]); });
    Runnable ap = () -> { ccue.ui.CardZoom.set(ccue.ui.CardZoom.parse(mode.apply(cz.getValueString()))); ViewOptions.setQuiet(ViewOptions.Opt.CARD_ZOOM, ccue.ui.CardZoom.mode() != ccue.ui.CardZoom.Mode.NEVER); };
    ap.run(); cz.addPropertyChangeListener(e -> ap.run());
    ccaue.ui.GamePanel.cardZoomSaver = m -> cz.setValue(labels[Arrays.asList(modes).indexOf(m.name())]);
  }
  /** Played card: how to put it away: On hover (default) / Always / Off (core v0.207.0; Mark, 31 Dec 2026: "build this
   *  way, not forgetting card zoom"). The old tick's "off" is carried over once; the count of cards seen is kept. */
  void cardHintPref(GameModule gm) {
    String[] modes = ccue.ui.CardLanding.HINT_MODES, labels = new String[modes.length];
    for (int i = 0; i < modes.length; i++) labels[i] = I18n.t("ui.cardHint." + modes[i]);
    VASSAL.configure.StringConfigurer seen = new VASSAL.configure.StringConfigurer("ccaue." + ccue.ui.CardLanding.HINT_SEEN_PREF, null, "");
    gm.getPrefs().addOption(null, seen);
    String old = gm.getPrefs().getStoredValue("ccaue." + ViewOptions.Opt.CARD_HINT.name());   // the old tick, if it was ever saved
    boolean fresh = gm.getPrefs().getStoredValue("ccaue." + ccue.ui.CardLanding.HINT_PREF) == null;
    String first = labels[ccue.ui.CardLanding.fromOldTick(old == null ? null : Boolean.valueOf(old)).ordinal()];
    VASSAL.configure.StringEnumConfigurer ch = new VASSAL.configure.StringEnumConfigurer("ccaue." + ccue.ui.CardLanding.HINT_PREF, I18n.t("ui.cardHint.label"), labels);
    ch.setValue(labels[0]); addPref(gm, ch); restorable(ch, labels[0], null);
    if (fresh) ch.setValue(first);
    java.util.function.Function<String, ccue.ui.CardLanding.Hint> mode = v -> { for (int i = 0; i < modes.length; i++) if (labels[i].equals(v) || modes[i].equals(v)) return ccue.ui.CardLanding.Hint.valueOf(modes[i]); return ccue.ui.CardLanding.Hint.HOVER; };
    Runnable ap = () -> { ccue.ui.CardLanding.hint = mode.apply(ch.getValueString()); ViewOptions.setQuiet(ViewOptions.Opt.CARD_HINT, ccue.ui.CardLanding.hint != ccue.ui.CardLanding.Hint.OFF); };
    ap.run(); ch.addPropertyChangeListener(e -> ap.run());
    ccue.ui.CardLanding.hintSeen = () -> { try { return Integer.parseInt(seen.getValueString()); } catch (RuntimeException e) { return 0; } };
    ccue.ui.CardLanding.hintSeenSet = n -> seen.setValue(Integer.toString(n));
    ccaue.ui.GamePanel.cardHintSaver = m -> ch.setValue(labels[m.ordinal()]);
  }
  /** A setting in this module's tab, or kept unseen in the Classic Vassal look when v4.3 had no such Game Option. */
  void addPref(GameModule gm, VASSAL.configure.Configurer c) {
    if (c instanceof ccue.vassal.ChangedSettings.Row) gm.getPrefs().addOption(DISPLAY_TAB, c); else look(gm).add(tabOf(c.getKey()), c);
  }

  /** The Classic Vassal look this session (as Napoleonics' v4 style; Mark, 28 Nov 2026): the v4.3 module's toolbar, for a
   *  player who came from it, unless "Ultimate Edition features" is on. */
  static boolean CLASSIC;
  /** Settings: the look (core ClassicLook), starting from the Quick setup's answer ("Like the v4 module"). */
  void lookSettings(GameModule gm) {
    ccue.setup.Profile p = null;
    try { p = quickSetup == null || !quickSetup.answered() ? null : quickSetup.stored(); } catch (RuntimeException e) { p = null; }
    look(gm).settings(tabOf("ccaue.LOOK_SHOWN"), ccue.vassal.ClassicLook.cameFromClassic(p));
  }
  JButton aidsButton;
  /** Lays the toolbar out for the look chosen: v4.3's buttons (made once) or this module's Player Aids button. */
  void applyLook(boolean want) {
    CLASSIC = want;
    GameModule gm = GameModule.getGameModule(); if (gm == null) return;
    ccue.vassal.VassalHooks.guard("Classic Vassal toolbar", () -> {
      if (want && ClassicToolbar.made.isEmpty()) ClassicToolbar.install(this, gm.getToolBar());
      ClassicToolbar.shown(want && game != null);
      if (aidsButton != null) aidsButton.setVisible(!want);
      gm.getToolBar().revalidate(); gm.getToolBar().repaint();
    });
  }
  void applyLook() { applyLook(look != null && look.on()); }
  /** The Quick setup's answer changed where the player came from: the look follows. */
  void lookFromQuickSetup(boolean fromV4) { if (look != null) look.fromQuickSetup(fromV4); }

  /** The saved settings and their defaults, for What I've changed (core ChangedSettings): (configurer, default) pairs. */
  final List<Object[]> restorable = new ArrayList<>();
  /** Shown names for settings Vassal knows only by key (the stored ticks behind a choice). */
  final java.util.Map<VASSAL.configure.Configurer, String> restorableNames = new java.util.IdentityHashMap<>();
  /** After a reset: each setting's own listener has applied it; the battlefield is redrawn. */
  final List<Runnable> prefsApply = new ArrayList<>(java.util.Collections.singletonList(() -> { if (panel != null) panel.refresh(); }));
  void restorable(VASSAL.configure.Configurer c, Object def, String name) {
    if (c == null) return;
    restorable.add(new Object[] { c, def instanceof Boolean ? String.valueOf(def) : def });
    if (name != null) restorableNames.put(c, name.trim());
  }
  final ccue.vassal.ChangedSettings.Host CHANGED_HOST = new ccue.vassal.ChangedSettings.Host() {
    public String text(String key, Object... args) { return I18n.has(key) ? I18n.t(key, args) : null; }
    public String where(String key) { return tabOf(key); }
    public String name(VASSAL.configure.Configurer c) { String n = restorableNames.get(c); return n != null ? n : c.getName() == null ? null : c.getName().replace(PREF_SUB_MARK, "").trim(); }
    public String prefix() { return "ccaue."; }
  };
  /** The branch mark of a sub-option in Preferences (core standard of 14 Dec 2026). */
  static final String PREF_SUB_MARK = "    \u2514 ";
  /** Preferences: one choice of several in place of the ticks that contradicted each other; each option keeps its key. */
  void severalPref(GameModule gm, ViewOptions.Several sv, java.util.Map<ViewOptions.Several, VASSAL.configure.StringEnumConfigurer> cfgs) {
    String[] names = new String[sv.modes.length];
    for (int i = 0; i < names.length; i++) names[i] = sv.text(sv.modes[i]);
    VASSAL.configure.StringEnumConfigurer c = new VASSAL.configure.StringEnumConfigurer("ccaue." + sv.name(), (sv.sub() ? PREF_SUB_MARK : "") + I18n.t(sv.label), names);
    addPref(gm, c);
    c.setValue(sv.text(sv.chosen()));   // the stored options decide (the shown words may change with the language)
    c.addPropertyChangeListener(e -> {
      int i = java.util.Arrays.asList(names).indexOf(c.getValueString());
      if (i < 0 || sv.modes[i].equals(sv.chosen())) return;
      sv.choose(sv.modes[i], false);
      for (ViewOptions.Opt o : sv.members) gm.getPrefs().setValue("ccaue." + o.name(), ViewOptions.raw(o));
    });
    cfgs.put(sv, c);
  }
  /** A choice of several follows its options when they change elsewhere (the Display menu, the Quick setup). */
  static void syncSeveral(java.util.Map<ViewOptions.Several, VASSAL.configure.StringEnumConfigurer> cfgs) {
    for (java.util.Map.Entry<ViewOptions.Several, VASSAL.configure.StringEnumConfigurer> e : cfgs.entrySet()) {
      String t = e.getKey().text(e.getKey().chosen());
      if (!t.equals(e.getValue().getValueString())) e.getValue().setValue(t);
    }
  }
  /** A sub-option's control greyed while its parent does not call for it; follows the parent's control as it is changed
   *  in the dialog (Vassal holds back the preference's own change events until OK). */
  static void subOf(VASSAL.configure.Configurer child, java.util.function.BooleanSupplier parentOn, VASSAL.configure.Configurer parent) {
    Runnable ap = () -> SwingUtilities.invokeLater(() -> setControlsEnabled(child, parentOn.getAsBoolean() && !lightOff(child)));
    parent.addPropertyChangeListener(e -> ap.run());
    for (java.awt.Component x : all(parent.getControls())) {   // the dialog's own control, before OK
      if (x instanceof javax.swing.AbstractButton) ((javax.swing.AbstractButton) x).addActionListener(e -> ap.run());
      if (x instanceof JComboBox) ((JComboBox<?>) x).addActionListener(e -> ap.run());
    }
    ap.run();
  }
  static final String LIGHT_OFF = "ccaue.lightOff";
  /** Is this control greyed for light graphics just now (lightPrefs marks it)? */
  static boolean lightOff(VASSAL.configure.Configurer c) { return c.getControls() instanceof JComponent && Boolean.TRUE.equals(((JComponent) c.getControls()).getClientProperty(LIGHT_OFF)); }
  static void setControlsEnabled(VASSAL.configure.Configurer c, boolean on) { for (java.awt.Component x : all(c.getControls())) x.setEnabled(on); }
  /** The component and everything inside it. */
  static java.util.List<java.awt.Component> all(java.awt.Component c) {
    java.util.List<java.awt.Component> out = new java.util.ArrayList<>(); if (c == null) return out; out.add(c);
    if (c instanceof java.awt.Container) for (java.awt.Component k : ((java.awt.Container) c).getComponents()) out.addAll(all(k));
    return out;
  }
  /** Light graphics (core GraphicsPower): each heavy option's control greyed, with the reason as its hover, while the
   *  computer is judged too slow (its sub-options greyed with it); back as its parent says once it is not. The saved
   *  values stay. How fights are shown: greyed as a whole while both its heavy choices are off. */
  static void lightPrefs(java.util.Map<ViewOptions.Opt, VASSAL.configure.Configurer> cfgs, java.util.Map<ViewOptions.Several, VASSAL.configure.StringEnumConfigurer> several) {
    String tip = "<html><body style='width:340px'>" + ViewOptions.lightTip() + "</body></html>";
    java.util.List<Object[]> rows = new java.util.ArrayList<>();   // { configurer, light off now, on by its parent }
    for (java.util.Map.Entry<ViewOptions.Opt, VASSAL.configure.Configurer> e : cfgs.entrySet()) {
      ViewOptions.Opt o = e.getKey(), p = ViewOptions.PARENT.get(o);
      boolean off = ViewOptions.heavyOff(o) || p != null && ViewOptions.heavyOff(p);
      boolean byParent = p == null || !(cfgs.get(p) instanceof VASSAL.configure.BooleanConfigurer) || Boolean.TRUE.equals(((VASSAL.configure.BooleanConfigurer) cfgs.get(p)).booleanValue());
      rows.add(new Object[] { e.getValue(), off, byParent });
    }
    VASSAL.configure.StringEnumConfigurer fights = several.get(ViewOptions.Several.FIGHTS), style = several.get(ViewOptions.Several.CLOSEUP_STYLE);
    boolean fightsOff = ViewOptions.Several.FIGHTS.heavyOff("CLOSEUP") && ViewOptions.Several.FIGHTS.heavyOff("BALLOONS");
    if (fights != null) rows.add(new Object[] { fights, fightsOff, true });
    if (style != null) rows.add(new Object[] { style, fightsOff, fights == null || ViewOptions.Several.FIGHTS.text("CLOSEUP").equals(fights.getValueString()) });
    VASSAL.configure.StringEnumConfigurer pieces = several.get(ViewOptions.Several.PIECES);   // the units: Figures read as blocks meanwhile
    if (pieces != null) for (java.awt.Component x : all(pieces.getControls()))
      if (x instanceof JComboBox) ((JComboBox<?>) x).setToolTipText(ViewOptions.heavyOff(ViewOptions.Opt.FIGURES) ? "<html><body style='width:340px'>" + I18n.t("ui.light.figures") + " " + ViewOptions.lightTip() + "</body></html>" : null);
    if (fights != null && !fightsOff) for (java.awt.Component x : all(fights.getControls()))   // combat balloons: the flat board only (Mark, 2 Jan 2027)
      if (x instanceof JComboBox) ((JComboBox<?>) x).setToolTipText(ViewOptions.on(ViewOptions.Opt.TILT) ? "<html><body style='width:340px'>" + I18n.t("ui.balloon.notTilted") + "</body></html>" : null);
    for (Object[] r : rows) {
      VASSAL.configure.Configurer c = (VASSAL.configure.Configurer) r[0]; boolean off = (Boolean) r[1], byParent = (Boolean) r[2];
      if (c.getControls() instanceof JComponent) ((JComponent) c.getControls()).putClientProperty(LIGHT_OFF, off);
      for (java.awt.Component x : all(c.getControls())) {
        if (!(x instanceof JComponent)) continue;
        JComponent j = (JComponent) x;
        if (off) { j.setEnabled(false); j.setToolTipText(tip); }
        else { if (tip.equals(j.getToolTipText())) j.setToolTipText(null); j.setEnabled(byParent); }
      }
    }
  }
  /** Light graphics (core GraphicsPower; as CCN 0.1.420): a few seconds after the module opens, a battlefield-like drawing
   *  at the benchmark size (1440x875) is timed on a background thread. Once per session; never in a film's own process. */
  static boolean graphicsMeasured;
  void measureGraphics() {
    if (graphicsMeasured || Boolean.getBoolean("ccaue.noGraphicsMeasure") || java.awt.GraphicsEnvironment.isHeadless()) return;
    graphicsMeasured = true;
    javax.swing.Timer d = new javax.swing.Timer(4000, e -> {
      JFrame pw = GameModule.getGameModule().getPlayerWindow();
      if (pw == null) return;
      // the 13" laptop's battlefield (1440x875, the benchmark), whatever the screen: the timed drawing is done in memory by
      // the processor, while a Retina or 5K screen is drawn by the graphics chip, so timing the screen's own pixel count
      // judged Mark's 8-core 5K iMac slow (CCN, 18 Dec 2026)
      int w = 1440, h = 875;
      ccue.ui.GraphicsPower.measure(w, h, ccue.ui.GraphicsPower.typicalFrame(w, h), () -> LOG.info("CCAue: " + ccue.ui.GraphicsPower.summary() + " (" + w + "x" + h + ")"));
    });
    d.setRepeats(false); d.start();
  }

  static final int CHAT_ONLINE = 130;
  /** Open a chat strip below the game to at least h pixels (core ChatPlace: a column, window or folded line stays). */
  void openChat(int h) { ccue.ui.ChatPlace.openAtLeast(h); }

  boolean showServerPanel() {
    GameModule gm = GameModule.getGameModule();
    VASSAL.chat.ui.ChatServerControls sc = gm.getServerControls();
    if (sc == null) return false;
    JPanel cp = sc.getControls();
    try {
      if (cp.getTopLevelAncestor() == null) sc.toggleVisible();
      VASSAL.tools.swing.SplitPane sp = null;
      javax.swing.JSplitPane js = ccue.vassal.VassalHooks.chatSplit(sc);   // core's one door to Vassal's internals (v0.91.0)
      if (js instanceof VASSAL.tools.swing.SplitPane) sp = (VASSAL.tools.swing.SplitPane) js;
      if (sp != null) {
        sp.showRight();
        final VASSAL.tools.swing.SplitPane split = sp;
        SwingUtilities.invokeLater(() -> {
          split.revalidate();
          int w = split.getWidth();
          if (w > 900 && (split.getDividerLocation() > w - 300 || split.getDividerLocation() < 300)) split.setDividerLocation(w - 520);
        });
      } else {
        java.awt.Window w = SwingUtilities.getWindowAncestor(cp);
        if (w != null && w != gm.getPlayerWindow()) { w.setVisible(true); w.toFront(); }
      }
      return cp.getTopLevelAncestor() != null && (cp.isVisible() || (sp != null && sp.isRightVisible()));
    } catch (RuntimeException e) { return false; }
  }

  /**
   * The toolbar's Online button is core's (ccue.vassal.OnlineButton, v0.225.0; from Ancients' and Napoleonics' own, Mark,
   * 20 Nov 2026: "the Vassal server icon - CCN has made that easier to use / more transparent with dropdown options"):
   * connect or disconnect, Join a game…, leave this game's room for the Main Room, and the rooms and players in a window of
   * their own; Vassal's server toolbar pinned in place (CCN #170). Called until Vassal's button exists.
   */
  void hookServerButton() {
    ccue.vassal.OnlineButton.pinToolbar();
    ccue.vassal.OnlineButton.hook(new ccue.vassal.OnlineButton.Host() {
      @Override public String t(String key, Object... args) { return I18n.t(key, args); }
      @Override public String joinLabel() { return I18n.t("ui.browser.joinGame"); }
      @Override public void joinGame() { CCAUEModule.this.joinGame(); }
    });
  }

  /** Tools › Make a Game Report… below the dividing line, and Vassal's own Load Continuation, Refresh Counters and Debug
   *  Window kept out of Tools (Mark, 25 Nov 2026: "Make a Game Report... - the menu option currently under File - I'd put
   *  this under Tools ... I don't think we need Load Continuation, Refresh or Debug Window, Make a Game Report can go in
   *  that section below the dividing line"). Vassal builds the menu itself, so the items are hidden each time it opens.
   *  Possibly core (seeding candidate "Module menu tidy"). */
  void addFileMenuVideo() {
    try {
      JMenuBar mb = GameModule.getGameModule().getPlayerWindow().getJMenuBar();
      if (mb == null) return;
      JMenu tools = null;
      String toolsName = VASSAL.i18n.Resources.getString("General.tools");
      for (int i = 0; i < mb.getMenuCount(); i++) { JMenu m = mb.getMenu(i); if (m != null && toolsName.equals(m.getText())) tools = m; }
      if (tools == null) return;
      // the game's own utilities below Vassal's line (core ModuleMenus.Tools, standards "Module utilities in Tools"): Start
      // here as a new player, the Start Screen, Discord sign-in and notes, turn-based games and the claim, Make a Game
      // Report… and the v4.3 import; Vassal's unused entries hidden by core
      ccue.vassal.ModuleMenus.Tools tl = new ccue.vassal.ModuleMenus.Tools();
      if (firstNewPref != null) tl.startHereAsNew(I18n::t, this::previewFirstBattle);   // core v0.225.0: the Start Screen as a new player sees it, this session only   // the Start Screen as a new player sees it, this session only
      tl.item(st("start.title"), null, this::showFront);
      // Tools › Sign in with Discord… (Mark, 13 Dec 2026: "add discord sign in to all"; core FairPlaySignIn, v0.95.0)
      tl.item(ccue.vassal.FairPlaySignIn.t(I18n::t, "ui.signin.menu"), ccue.vassal.FairPlaySignIn.t(I18n::t, "ui.signin.menuTip"), () -> ccue.vassal.FairPlaySignIn.window(GameModule.getGameModule().getPlayerWindow(), I18n::t, null));
      // Turn-based games held online, the claim when the opponent is out of time, and Discord notes (from CCN UE)
      tl.item(I18n.t("ui.discord.notesMenu"), I18n.t("ui.discord.menuTip"), () -> server.discordNotes(GameModule.getGameModule().getPlayerWindow()));
      tl.item(I18n.t("ui.server.menu"), I18n.t("ui.server.menuTip"), () -> server.choose(GameModule.getGameModule().getPlayerWindow()));
      JMenuItem claim = tl.item(I18n.t("ui.server.claim"), null, () -> server.claim(GameModule.getGameModule().getPlayerWindow()));
      tl.gameReport(I18n::t, this::videoFromLog);   // Make a Game Report… in core's words (Mark, 30 Dec 2026)
      if (!Edition.LITE) tl.item(I18n.t("ui.v4.menu"), I18n.t("ui.v4.menuTip"), this::importV4);   // a v4.3 log into UE, straight to its video, and kept as a UE save (Mark, 27 Nov 2026)
      tl.install(tools);
      tools.addMenuListener(new javax.swing.event.MenuListener() {
        @Override public void menuSelected(javax.swing.event.MenuEvent e) { claim.setEnabled(server.mayClaim()); }
        @Override public void menuDeselected(javax.swing.event.MenuEvent e) { }
        @Override public void menuCanceled(javax.swing.event.MenuEvent e) { } });
      // Window: every open window by name, to bring one back from behind the board (core WindowMenu, v0.140.0, from CCN)
      { String help = null; try { help = VASSAL.i18n.Resources.getString("General.help"); } catch (RuntimeException e) { }
        ccue.vassal.WindowMenu.install(mb, I18n.t("ui.window.menu"), I18n.t("ui.window.none"), help); }
    } catch (RuntimeException e) { /* the More… menu has it too */ }
  }
  /** Tools › Import a v4.3 game log… (Mark, 27 Nov 2026: "CCA module needs to be able to import a CCA log file and send
   *  it straight to video, as well as ability to save the end result as a native CCA-ue vsav"): the log is played again
   *  as a UE game (V4Import) off the Swing thread, saved as a UE .vsav beside it, and then made into a video (the Report's
   *  own look and music questions), opened in the module, or both. */
  void importV4() {
    java.awt.Component owner = GameModule.getGameModule().getPlayerWindow();
    java.util.prefs.Preferences fp = java.util.prefs.Preferences.userRoot().node("ccaue/v4import");
    File log = ccue.ui.FilePicker.openOne(owner, I18n.t("ui.v4.menu"), new File(fp.get("dir", System.getProperty("user.home"))), I18n.t("ui.v4.filter"), "vlog");
    if (log == null) return;
    fp.put("dir", log.getAbsoluteFile().getParent());
    JProgressBar bar = new JProgressBar(); bar.setIndeterminate(true); bar.setString(I18n.t("ui.v4.working", log.getName())); bar.setStringPainted(true);
    bar.setPreferredSize(new Dimension(420, 24));
    JDialog dlg = new JDialog(SwingUtilities.getWindowAncestor(owner), I18n.t("ui.v4.title"), java.awt.Dialog.ModalityType.MODELESS);
    JPanel pp = new JPanel(new BorderLayout()); pp.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12)); pp.add(bar); dlg.setContentPane(pp);
    dlg.pack(); dlg.setLocationRelativeTo(owner); dlg.setVisible(true);
    String vmod = GameModule.getGameModule().getDataArchive().getName();
    Thread t = new Thread(() -> {
      V4Import.Made m = null; String err = null;
      try {
        String md = null;
        try (java.util.zip.ZipFile z = new java.util.zip.ZipFile(vmod)) { java.util.zip.ZipEntry e = z.getEntry("moduledata"); if (e != null) md = new String(z.getInputStream(e).readAllBytes(), java.nio.charset.StandardCharsets.UTF_8); } catch (IOException e) { }
        m = V4Import.convert(log, null, md);
      } catch (Exception | Error e) { err = e.getMessage() == null ? e.toString() : e.getMessage(); }
      final V4Import.Made made = m; final String error = err;
      SwingUtilities.invokeLater(() -> {
        dlg.dispose();
        if (made == null) { JOptionPane.showMessageDialog(owner, "<html><body style='width:380px'>" + Lobby.esc(I18n.t("ui.v4.failed", error)) + "</body></html>", I18n.t("ui.v4.title"), JOptionPane.WARNING_MESSAGE); return; }
        String scen = made.result.scenario == null ? made.code : made.code + " " + made.result.scenario.name;
        String msg = I18n.t("ui.v4.done", scen, made.result.turns, made.result.ruleTurns, made.result.correctedTurns, made.result.corrections, made.save.getName());
        Object[] opts = { I18n.t("ui.v4.video"), I18n.t("ui.v4.open"), I18n.t("ui.module.close") };
        int k = JOptionPane.showOptionDialog(owner, "<html><body style='width:420px'>" + Lobby.esc(msg).replace("\n", "<br>") + "</body></html>", I18n.t("ui.v4.title"),
            JOptionPane.DEFAULT_OPTION, JOptionPane.INFORMATION_MESSAGE, null, opts, opts[0]);
        if (k == 0) { ReportPreset p = new ReportPreset(); p.video = GameFilm.available(); p.level = "overview";
          report(made.save, made.save, made.save.getName().replaceAll("\\.vsav$", ""), false, p); }
        else if (k == 1) GameModule.getGameModule().getGameState().loadGameInBackground(made.save);
      });
    }, "CCAUE v4 import"); t.setDaemon(true); t.start();
  }
  /** Help menu entries (after the buildFile's links): player aids and this scenario's page. */
  /** Help › Battle notes: greyed while no game is open (core "Unavailable menu items are greyed out, not hidden"). */
  javax.swing.Action battleNotesAction;
  /** Help › Rules › Solo Rules: built once, greyed in a game that is not CDG solo or not of their format (core standards,
   *  "Rules in Help"). */
  final List<AbstractAction> soloRules = new ArrayList<>();
  void refreshSoloRules() {
    Game g = game; boolean cdg = g != null && g.solo != null && g.solo.mode == Solo.Mode.CDG, epic = g != null && g.epic != null;
    for (AbstractAction a : soloRules) a.setEnabled(g == null || (cdg && Boolean.TRUE.equals(a.getValue("epic")) == epic));
  }
  /** Help (as CCN UE, Mark 10–13 Nov 2026): Player Aids, Battle notes, the Community links in a menu of their own,
   *  Report an issue, and About (which holds the credits, buying the game and the licence). Copy debug details is on
   *  More…. Rules › opens GMT's rule books (0.1.143). Not yet in CCA: Submit (GitHub) › (its forms are not on the shared
   *  tracker yet). */
  /** Mark's CCA notebooks once he makes them public: none built in, so the links come only from ai/notebooks.json. */
  static final ccue.vassal.AiNotebooks AI_NOTEBOOKS = new ccue.vassal.AiNotebooks("cca", java.util.Map.of()).refresh();
  /** The game's format for Ask AI: "solo-cdg", "solo-po3", "epic", or null (a standard game, or none). */
  String aiFormat() {
    Game g = game;
    if (g == null) return null;
    if (g.solo != null) return g.solo.mode == Solo.Mode.CDG ? "solo-cdg" : "solo-po3";
    return g.epic != null ? "epic" : null;
  }
  /** The line Ask AI copies: game, format, scenario, and whose turn and phase it is. */
  String aiContext() {
    ccue.ui.Coach.signal("askai.open");   // asked as the menu item is chosen: the module tutorial's signal
    Game g = game;
    if (g == null || g.scenario == null) return I18n.t("ui.askNb.contextNone");
    String f = aiFormat();
    String fmt = f == null ? I18n.t("ui.askNb.fmt.base") : f.startsWith("solo") ? I18n.t("ui.askNb.fmt.solo") : I18n.t("ui.askNb.fmt.epic");
    String sc = g.scenario.name + (g.scenario.date == null || g.scenario.date.isEmpty() ? "" : " (" + g.scenario.date + ")");
    if (g.phase() == Game.Phase.OVER) return I18n.t("ui.askNb.contextOver", fmt, sc);
    String side = g.sideName(g.active());
    return I18n.t("ui.askNb.context", fmt, sc, side == null ? "" : side, g.turn(), I18n.t("ui.panel.phase." + g.phase()));
  }
  /** GMT's published rule books (Living Rules; read 12 Dec 2026). */
  static final ccue.vassal.RuleBooks RULE_BOOKS = new ccue.vassal.RuleBooks("ccaue", I18n::t)
      .add("ui.rules.base", "", "https://www.gmtgames.com/living_rules/CC_Rules_2009.pdf")
      .add("ui.rules.epic", "", "https://www.gmtgames.com/living_rules/CC-EPIC_Rules.pdf");
  /** Help › Rules › Solo Rules (Mark, 29 Nov 2026): GMT's CDG Solo System Rules Summary and playsheets, Pack 1 (Ancients)
   *  and Pack 2 (EPIC Ancients II). */
  static final ccue.vassal.RuleBooks SOLO_BOOKS = new ccue.vassal.RuleBooks("ccaue", I18n::t)
      .add("ui.rules.cdgSolo", "", "https://gmtwebsiteassets.s3.us-west-2.amazonaws.com/CDG_SoloSystem/CDG_Solo_System_Rules.pdf", "https://gmtwebsiteassets.s3.us-west-2.amazonaws.com/CDG_SoloSystem/Playsheets_Pack_1.pdf")
      .add("ui.rules.cdgSoloEpic", "", "https://gmtwebsiteassets.s3.us-west-2.amazonaws.com/CDG_Solo_Pack2/CDG_Solo_Pack2_Final_Rules.pdf", "https://gmtwebsiteassets.s3.us-west-2.amazonaws.com/CDG_Solo_Pack2/CDG_Solo_System_Pack2_Playsheets.pdf");
  /** Help, in core's standard order (core ModuleMenus; standards "Help menu"): Rules › (the CDG Solo rules greyed outside
   *  their format), Ask AI ›, Player Aids, the game's own (Tutorial, Board colours, Battle notes), the Guest's welcome,
   *  Community › (with this scenario's page, as before, until Mark rules where it sits), Submit ›, Report an issue,
   *  Privacy, Update this module, then About. */
  void addHelpMenu() {
    if (!Edition.LITE) SwingUtilities.invokeLater(() -> ccue.vassal.VassalHooks.guard("Tools menu", this::addFileMenuVideo));
    ccue.vassal.ModuleMenus.Help h = new ccue.vassal.ModuleMenus.Help();
    h.scenarioPageInCommunity(true);   // Ancients keeps the page in Community › (Mark's open ruling, core's one setting)
    // Help › Rules (core RuleBooks, standard "Every module has its rule books"): GMT's published copies in the browser,
    // as GMT's Fan Creation Policy asks (Mark, 12 Dec 2026)
    VASSAL.tools.menu.MenuProxy rules = new VASSAL.tools.menu.MenuProxy(I18n.t("ui.rules.menu"));
    for (ccue.vassal.RuleBooks.Book b : RULE_BOOKS.offered()) rules.add(new VASSAL.tools.menu.MenuItemProxy(new AbstractAction(I18n.t(b.labelKey)) {
      @Override public void actionPerformed(java.awt.event.ActionEvent e) { ccue.ui.Coach.signal("rules.open"); RULE_BOOKS.open(GameModule.getGameModule().getPlayerWindow(), b); }
    }));
    for (ccue.vassal.RuleBooks.Book b : SOLO_BOOKS.offered()) {   // the CDG Solo System's rules and playsheets: live with no game, or in a CDG game of their format
      AbstractAction a = new AbstractAction(I18n.t(b.labelKey)) {
        @Override public void actionPerformed(java.awt.event.ActionEvent e) { ccue.ui.Coach.signal("rules.open"); SOLO_BOOKS.open(GameModule.getGameModule().getPlayerWindow(), b); }
      };
      a.putValue("epic", b.labelKey.endsWith("Epic")); soloRules.add(a); rules.add(new VASSAL.tools.menu.MenuItemProxy(a));
    }
    refreshSoloRules();
    h.menu(ccue.vassal.ModuleMenus.Place.RULES, rules);
    // Help › Ask AI (core AiNotebooks, standard "Ask AI"; Mark, 18 Dec 2026). Links from vassal-module-issues ai/notebooks.json ("cca").
    h.menu(ccue.vassal.ModuleMenus.Place.ASK_AI, AI_NOTEBOOKS.menu(k -> I18n.t("ui." + k), this::aiFormat, this::aiContext));
    h.item(ccue.vassal.ModuleMenus.Place.PLAYER_AIDS, I18n.t("ui.module.menuPlayerAids"), () -> PlayerAids.show(GameModule.getGameModule().getPlayerWindow()));
    if (Edition.GUEST) {
      h.item(ccue.vassal.ModuleMenus.Place.GUEST, ccue.ui.GuestIntro.t(words(), "intro.menu"), this::showGuestWelcome);   // the Guest welcome again (core GuestIntro)
      h.item(ccue.vassal.ModuleMenus.Place.GUEST, I18n.t("ui.module.menuTutorial"), this::showTutorial);
    } else h.item(ccue.vassal.ModuleMenus.Place.OWN_AIDS, I18n.t("ui.module.menuTutorial"), this::showTutorial);   // the Tutorial (both builds)
    if (!Edition.LITE) addHelpExtras(h);   // the Guest (Mark, 20 and 21 Nov 2026): Player Aids, Tutorial, Report an issue, Privacy, About
    addHelpRest(h);
    h.install();
    // the module's own Dock icon (core DockIcon, standards "The module's own Dock icon"; Mark, 8 Dec 2026): images/ue_tile.png
    ccue.vassal.VassalHooks.guard("Dock icon", ccue.vassal.DockIcon::install);
  }
  /** Help's entries beyond the Guest's: Board colours, Battle notes, Community (with this scenario's page) and Submit. */
  void addHelpExtras(ccue.vassal.ModuleMenus.Help h) {
    h.item(ccue.vassal.ModuleMenus.Place.OWN_AIDS, I18n.t("ui.colours.menu"), () -> ccaue.ui.BoardColours.show(GameModule.getGameModule().getPlayerWindow()));
    // Help › Battle notes: greyed while no game is open (core "Unavailable menu items are greyed out, not hidden")
    battleNotesAction = h.item(ccue.vassal.ModuleMenus.Place.OWN_AIDS, I18n.t("ui.module.menuBattleNotes"), () -> { if (game != null) BattleNotes.show(GameModule.getGameModule().getPlayerWindow(), game); });
    battleNotesAction.setEnabled(game != null);
    h.item(ccue.vassal.ModuleMenus.Place.SCENARIO_PAGE, I18n.t("ui.module.menuScenarioPage"), () -> {
      String u = game == null ? null : BattleNotes.scenarioUrl(game.scenario);
      VASSAL.tools.BrowserSupport.openURL(u != null ? u : "https://www.commandsandcolors.net/ancients");
    });
    h.links(ccue.vassal.ModuleMenus.Place.COMMUNITY, I18n.t("ui.module.menuCommunity"), new String[][] {
        { "commandsandcolors.net", "https://www.commandsandcolors.net/ancients" },
        { "Rules FAQ", "https://www.commandsandcolors.net/ancients/the-game/main/faqs.html" },
        { "BGG Game Page", "https://boardgamegeek.com/boardgame/14105/commands-colors-ancients/forums/66" },
        { "Vassal Module Support forum", "https://forum.vassalengine.org/c/module-support/11" } });
    // Help › Submit: a scenario, a variation or a feature request, sent from the module as a request (as CCN UE)
    List<String> labels = new ArrayList<>(); List<Runnable> runs = new ArrayList<>();
    for (String kind : BugReports.SUBMIT_FORMS) { labels.add(I18n.t("ui.submit." + kind)); runs.add(() -> BugReports.submit(kind)); }
    h.submenu(ccue.vassal.ModuleMenus.Place.SUBMIT, I18n.t("ui.submit.menu"), labels, runs);
  }
  /** Help's last entries, in both builds: Report an issue, Privacy, Update this module and About. */
  void addHelpRest(ccue.vassal.ModuleMenus.Help h) {
    h.item(ccue.vassal.ModuleMenus.Place.REPORT, I18n.t("ui.module.menuReportIssue"), BugReports::reportManually);
    GamePanel.reportIssue = BugReports::reportManually;   // More… › Report an issue too
    h.item(ccue.vassal.ModuleMenus.Place.PRIVACY, I18n.t("ui.privacy.menu"), () -> ccue.ui.PrivacyNotice.show(GameModule.getGameModule().getPlayerWindow(), I18n::t));   // core PrivacyNotice (v0.11.0)
    // Help › Update this module… (core ModuleUpdate; Mark, 26 Nov 2026: "instead of going to the vassal page")
    if (updatesPublished()) h.item(ccue.vassal.ModuleMenus.Place.UPDATE, st("update.menu"), this::showUpdate);
    // About where the system puts it (core ModuleAbout, standards): Vassal's own About entry on every system
    h.about(Edition.GUEST ? I18n.t("ui.guest.aboutTitle") : I18n.t("ui.about.menu", "Commands & Colors: Ancients - Ultimate Edition for Vassal"), this::showAbout);
  }
  /** Help › About (the full module): the box picture, the title line, Credits, Find a copy, Licence and Close. */
  /** The module's picture (art/about.png: the box covers fanned, the title, the credits; tools/build_about.py), or null. */
  java.awt.image.BufferedImage aboutPicture;
  java.awt.image.BufferedImage aboutPicture() {
    if (aboutPicture != null) return aboutPicture;
    try (java.io.InputStream in = GameModule.getGameModule().getDataArchive().getInputStream("images/about.png")) { aboutPicture = javax.imageio.ImageIO.read(in); }   // closed once read
    catch (IOException | RuntimeException ex) { aboutPicture = null; }
    return aboutPicture;
  }

  /** Help › About and the Mac's About: the slim About (core FrontDoor.about; standards "The Start Screen and About";
   *  Mark, 26 Nov 2026: "About could have the credits and licence links"): the picture, the version, Credits, Find a copy,
   *  Licence, Privacy and Close. The start verbs are on the Start Screen. */
  public void showAbout() {
    if (ccue.ui.OneWindow.front("cca.about")) return;   // one window of each kind (core standards)
    java.awt.Window owner = GameModule.getGameModule().getPlayerWindow();
    ccue.ui.FrontDoor.AboutSpec a = new ccue.ui.FrontDoor.AboutSpec();
    a.t = I18n::t;
    a.title = Edition.GUEST ? I18n.t("ui.guest.aboutTitle") : I18n.t("ui.about.menu", "Commands & Colors: Ancients - Ultimate Edition for Vassal");
    a.name = "Commands & Colors: Ancients";
    String line = Edition.GUEST ? I18n.t("ui.guest.title", VERSION) : I18n.t("ui.browser.version", VERSION);
    int dot = line.lastIndexOf(" · ");
    a.picture = ccaue.ui.AboutTitle.withVersion(aboutPicture(), dot < 0 ? line : line.substring(0, dot), dot < 0 ? "v" + VERSION : line.substring(dot + 3));
    if (a.picture == null || a.picture == aboutPicture()) a.versionLine = line;   // a picture without the version keeps the line
    if (!Edition.LITE) a.pictureAreas = ccaue.ui.Boxes.aboutAreas();   // each box opens its own page at GMT
    // all About's words are here, readable, none in the picture (Mark, 12 Dec 2026: "rationalise why text is in the top
    // box"): what the module is and covers, then GMT's notice, once each
    a.line = st("about.line") + "<br><br>" + gmtNoticeHtml();   // no scope line (Mark, 13 Dec 2026: "drop that")
    a.buttons.add(ccue.ui.FrontDoor.Action.staying(I18n.t("ui.module.menuCredits"), null, this::showCredits));
    if (!Edition.LITE) a.buttons.add(new ccue.ui.FrontDoor.Action(I18n.t("ui.guest.buy"), null, (w, btn) -> ccaue.ui.Boxes.show(btn)));
    a.buttons.add(ccue.ui.FrontDoor.Action.staying(I18n.t("ui.module.menuLicence"), null, this::showLicence));
    a.closeLabel = I18n.t("ui.module.close");
    a.footerRight = ccue.vassal.ModuleAbout.vassalBadge(new java.awt.Color(0x9aa4c0));   // VASSAL's badge, footer right
    JDialog d = ccue.ui.FrontDoor.about(owner, a);
    ccaue.ui.AboutLinks.apply(d);   // the policy's name clickable
    if (a.picture != null && a.pictureAreas != null) ccaue.ui.AboutLinks.liftBoxes(d, a.pictureAreas, ccaue.ui.Boxes.aboutLifts(), a.picture.getWidth());   // the box under the pointer comes to the front
    ccue.ui.OneWindow.track("cca.about", d);
  }
  /** The Start Screen's words (core StartStrings: this module's text, else core's English). */
  public static String st(String key, Object... args) { return ccue.ui.StartStrings.t((k, x) -> I18n.has(k) ? I18n.t(k, x) : null, key, args); }
  /** The Start Screen (core FrontDoor.card; standards "The Start Screen and About"; Mark, 26 Nov 2026: "separating a
   *  simplified About screen from the initial screen, and having an easy way to switch between that initial screen and
   *  the scenario browser / game start"; "just call it Start Screen"; in the module's own window): the picture, What's
   *  new, the update line, the verbs (Back to the game while one is in progress; New game, Join, Open, Report a game,
   *  Learn), then Quick setup…, About… and Quit, and "Start at the scenario browser next time". */
  ccue.ui.FrontDoor.Spec frontSpec() {
    GameModule gm = GameModule.getGameModule();
    boolean busy = game != null && game.phase() != Game.Phase.OVER;
    ccue.ui.FrontDoor.Spec s = new ccue.ui.FrontDoor.Spec();
    s.t = I18n::t; s.title = st("start.title");
    // the version beside the title in the picture, 2 pt smaller (Mark, 22 Nov 2026, core standard)
    String line = Edition.GUEST ? I18n.t("ui.guest.title", VERSION) : I18n.t("ui.browser.version", VERSION);
    int dot = line.lastIndexOf(" · ");
    s.picture = ccaue.ui.AboutTitle.withVersion(aboutPicture(), dot < 0 ? line : line.substring(0, dot), dot < 0 ? "v" + VERSION : line.substring(dot + 3));
    s.name = "Commands & Colors: Ancients";
    s.versionLine = s.picture == null || s.picture == aboutPicture() ? line : null;   // a picture of another size keeps the line
    s.privacy = false;   // on About (Mark, 26 Nov 2026)
    if (!Edition.LITE) { s.whatsNewLabel = I18n.t("ui.front.whatsNew", VERSION); s.whatsNew = ccue.ui.FrontDoor.whatsNewAll(changelog(), VERSION); }   // every version, newest first
    if (newerRelease != null) { s.updateText = st("start.updateLine", newerRelease.version); s.updateLink = st("start.updateLink"); s.onUpdate = this::showUpdate; }
    s.busy = busy; s.busyTip = I18n.t("ui.front.startBusy");
    if (busy) s.verbs.add(ccue.ui.FrontDoor.Action.staying(st("start.backToGame"), st("start.backToGameTip"), () -> show("game")).always());
    // turn-based games waiting for this player (from CCN UE): first, and the default, when there are any
    java.util.List<String> waitingGames = Edition.LITE ? null : ccue.vassal.ServerPlay.waiting;
    frontWaiting = waitingGames == null ? 0 : waitingGames.size();
    if (frontWaiting > 0 && !busy) s.verbs.add(ccue.ui.FrontDoor.Action.staying(I18n.t(frontWaiting == 1 ? "ui.server.waiting1" : "ui.server.waiting", frontWaiting),
        "<html>" + I18n.t("ui.server.waitingTip") + "<br>" + ccue.vassal.ServerPlay.waitingList() + "</html>", () -> server.chooseWaiting(holder)).always());
    if (Edition.LITE) {   // the Guest (Mark, 20 and 21 Nov 2026): Join, Open and the Tutorial
      s.verbs.add(ccue.ui.FrontDoor.Action.staying(I18n.t("ui.front.join"), I18n.t("ui.front.joinTip"), this::guestJoin));
      s.verbs.add(ccue.ui.FrontDoor.Action.staying(I18n.t("ui.front.open"), I18n.t("ui.front.openTip"), this::guestOpen));
      s.verbs.add(ccue.ui.FrontDoor.Action.staying(st("start.report"), st("start.reportTip"), () -> showReportDialog(null)).always());
      s.verbs.add(ccue.ui.FrontDoor.Action.staying(I18n.t("ui.front.tutorial"), I18n.t("ui.front.tutorialTip"), this::showTutorial).always());
    } else {
      if (Edition.GUEST) s.verbs.add(ccue.ui.FrontDoor.Action.staying(I18n.t("ui.guest.browse"), I18n.t("ui.guest.browseTip"), this::showStart));
      else {
        firstShown = !busy && offerFirstBattle();
        firstLabel = firstShown ? I18n.t("ui.first.buttonStep", ccaue.ui.FirstBattle.suggested(lessonsDone(), knowsBoardGame())) : null;
        if (firstShown) s.verbs.add(ccue.ui.FrontDoor.Action.staying(firstLabel, I18n.t("ui.first.buttonTip"), this::showFirstBattle));   // Start here: first, and the default, for a new player
        s.verbs.add(ccue.ui.FrontDoor.Action.staying(st("start.browse"), st("start.browseTip"), this::newGame));
      }
      s.verbs.add(ccue.ui.FrontDoor.Action.staying(I18n.t("ui.front.join"), I18n.t("ui.front.joinTip"), Edition.GUEST ? this::guestJoin : this::joinGame));
      s.verbs.add(ccue.ui.FrontDoor.Action.staying(I18n.t("ui.front.open"), I18n.t("ui.front.openTip"), Edition.GUEST ? this::guestOpen : () -> Lobby.showOpen(holder, AutoLog.folder("x").getParentFile())));
      s.verbs.add(ccue.ui.FrontDoor.Action.staying(st("start.report"), st("start.reportTip"), () -> showReportDialog(null)).always());
      s.verbs.add(ccue.ui.FrontDoor.Action.staying(I18n.t("ui.front.learn"), I18n.t("ui.front.learnTip"), this::learn).always());
    }
    s.defaultVerb = 0;   // Back to the game, else New game (Guest: Browse scenarios, Join); Enter presses it
    s.buttons.add(ccue.ui.QuickSetup.aboutButton(I18n::t, this::openQuickSetup));
    s.buttons.add(ccue.ui.FrontDoor.Action.staying(st("start.about"), st("start.aboutTip"), this::showAbout));
    if (!busy) s.buttons.add(ccue.ui.FrontDoor.Action.staying(I18n.t("ui.front.quit"), I18n.t("ui.front.quitTip"), () -> {
      JFrame w = gm.getPlayerWindow(); w.dispatchEvent(new java.awt.event.WindowEvent(w, java.awt.event.WindowEvent.WINDOW_CLOSING)); }));
    s.intro = true;
    if (!Edition.LITE && startAtBrowserPref != null) {   // "Start at the scenario browser next time" (Preferences has it too)
      s.dontShowLabel = st("start.startAtBrowser");
      s.dontShow = Boolean.TRUE.equals(startAtBrowserPref.getValue());
      s.onDontShow = v -> startAtBrowserPref.setValue(v);
    }
    return s;
  }
  // ---------------------------------------------------------------- Start here (core StartHere; ccaue.ui.FirstBattle)
  VASSAL.configure.BooleanConfigurer firstDonePref, firstHintsPref, firstNeverPref, firstOpenedPref; VASSAL.configure.StringConfigurer firstNewPref;
  boolean firstShown, firstPreview, firstPreviewOpen; String firstLabel;
  static boolean on(VASSAL.configure.BooleanConfigurer c, boolean dflt) { return c == null ? dflt : Boolean.TRUE.equals(c.getValue()); }
  /** The Start Screen offers Start here: full builds with the computer opponent, to a new player, until a battle against
   *  Varrobot is finished or the player says not to show it again. */
  boolean offerFirstBattle() {
    if (Edition.LITE || Edition.GUEST || firstNewPref == null || ccaue.ui.FirstBattle.starters(Scenarios.all().values()).isEmpty() || !ccue.seat.SeatPlayers.available()) return false;
    if (firstPreview) return true;
    return "new".equals(firstNewPref.getValueString()) && !on(firstDonePref, false) && !on(firstNeverPref, false);
  }
  void previewFirstBattle() { firstPreview = true; firstPreviewOpen = true; showFront(); }
  Set<String> lessonsDone() {
    Set<String> done = new TreeSet<>();
    String v = lessonsDonePref == null ? null : lessonsDonePref.getValueString();
    if (v != null) for (String x : v.split(",")) if (!x.trim().isEmpty()) done.add(x.trim());
    return done;
  }
  /** Any game logged on this computer (the logs folder holds one): the player is not new. */
  static boolean anyGameLogged() {
    try (java.util.stream.Stream<java.nio.file.Path> w = java.nio.file.Files.walk(AutoLog.base().toPath(), 4)) {
      return w.anyMatch(p -> { String n = p.getFileName().toString().toLowerCase(Locale.ROOT); return n.endsWith(".vlog") || n.endsWith(".vsav"); });
    } catch (Exception e) { return false; }
  }
  boolean knowsBoardGame() {
    try { return quickSetup.stored().experience == ccue.setup.Profile.Experience.BOARD_GAME; } catch (RuntimeException e) { return false; }
  }
  void showFirstBattle() {
    ccaue.ui.FirstBattle.Host h = new ccaue.ui.FirstBattle.Host();
    h.knowsBoardGame = knowsBoardGame(); h.lessonsDone = lessonsDone(); h.scenarios = Scenarios.all().values();
    h.openRules = () -> showTutorial(ccaue.ui.FirstBattle.RULES_LESSONS);
    h.openModule = () -> showTutorial(ccaue.ui.FirstBattle.MODULE_LESSONS);
    h.play = code -> { ScenarioBrowser.presetFirstBattle(code); showStart(); };
    // Start here ends in the battle (core StartHere.Host.start, v0.167.0): the starter set out in the browser against
    // Varrobot, a side at random, Here, and started at once (through the browser's own Start, so its boxes check holds)
    h.start = code -> { startHereCode = code; ScenarioBrowser.presetFirstBattle(code); showStart(); SwingUtilities.invokeLater(() -> { if (browser != null) browser.pressStart(); }); };
    h.hintsOn = () -> on(firstHintsPref, true);
    h.setHints = x -> { if (firstHintsPref != null) firstHintsPref.setValue(x); if (!x) ccaue.ui.FirstBattle.closeHints(); };
    h.never = () -> { if (firstNeverPref != null) firstNeverPref.setValue(Boolean.TRUE); firstPreview = false; showFront(); };
    ccaue.ui.FirstBattle.show(GameModule.getGameModule().getPlayerWindow(), h);
  }
  /** Five times a second: the first battles' hint window, when one is wanted. */
  void watchFirstBattle() {
    if (firstNewPref == null || on(firstDonePref, false)) return;
    if (!firstPreview && !"new".equals(firstNewPref.getValueString())) return;
    Side ai = null; if (game != null) for (String o : game.options()) if (o.startsWith("AI:")) { String[] f = o.split(":"); if (f.length > 1) try { ai = Side.valueOf(f[1]); } catch (IllegalArgumentException ignored) { } }
    Side me = mySide();
    boolean vsComputer = game != null && ai != null && me == ai.other() && !replayingLog();
    if (vsComputer && game.phase() == Game.Phase.OVER) { if (firstDonePref != null) firstDonePref.setValue(Boolean.TRUE); return; }   // done its job
    if (!on(firstHintsPref, true)) return;
    if (ccaue.ui.FirstBattle.currentGame == null) { ccaue.ui.FirstBattle.currentGame = () -> game; ccaue.ui.FirstBattle.mySide = this::mySide; }
    ccaue.ui.FirstBattle.watch(GameModule.getGameModule().getPlayerWindow(), panel != null && holder.isShowing() && panel.isShowing() ? game : null, me, vsComputer,
        () -> { if (firstDonePref != null) firstDonePref.setValue(Boolean.TRUE); },
        () -> { if (firstHintsPref != null) firstHintsPref.setValue(Boolean.FALSE); });
  }

  boolean startAtBrowser() { return startAtBrowserPref != null && Boolean.TRUE.equals(startAtBrowserPref.getValue()); }
  /** "Start at the scenario browser next time" (the Start Screen's tick box; Preferences). */
  VASSAL.configure.BooleanConfigurer startAtBrowserPref;
  /** The start-up check for a newer version (core ModuleUpdate; Mark, 26 Nov 2026: on by default), once a session. */
  VASSAL.configure.BooleanConfigurer updateCheckPref;
  ccue.vassal.ModuleUpdate.Release newerRelease;
  boolean updateChecked;
  /** The build this module checks for updates (cc-ue-issues releases/versions.json). */
  static String updateBuild() { return Edition.GUEST ? "guest" : "full"; }
  /** Whether this build is released to the public, so Update this module and the start-up check are offered (Mark,
   *  26 Nov 2026: "for the time being - only the guest module will be released to the public"). */
  static boolean updatesPublished() { return Edition.GUEST; }
  void checkForUpdate() {
    if (updateChecked || GraphicsEnvironment.isHeadless() || !updatesPublished()) return;
    updateChecked = true;
    if (updateCheckPref != null && !Boolean.TRUE.equals(updateCheckPref.getValue())) return;
    ccue.vassal.ModuleUpdate.checkAtStart("cca", updateBuild(), VERSION, r -> { newerRelease = r; if (frontCard != null && frontCard.isShowing()) showFrontCard(); });
  }
  /** Help › Update this module… (core ModuleUpdate; Mark, 26 Nov 2026: "instead of going to the vassal page"). */
  void showUpdate() {
    ccue.vassal.ModuleUpdate.showDialog(GameModule.getGameModule().getPlayerWindow(), "cca", updateBuild(), VERSION, newerRelease, (k, x) -> I18n.has(k) ? I18n.t(k, x) : null);
  }
  /** The button at the browser's top left: back to the Start Screen. */
  JComponent backToFront() { return ccue.ui.FrontDoor.backButton(st("start.back"), st("start.backTip"), this::showFront); }
  /** The About picture on a built page: each box opens its own page at GMT; the rest of it does nothing. */
  void linkBoxes(Container page) {
    java.awt.image.BufferedImage pic = aboutPicture(); if (pic == null) return;
    JLabel l = pictureLabel(page); if (l == null) return;
    double scale = (double) l.getIcon().getIconWidth() / pic.getWidth();
    java.util.List<ccue.ui.FrontDoor.Area> areas = ccaue.ui.Boxes.aboutAreas();
    ccue.ui.FrontDoor.link(l, areas, scale, null, null);   // only the box art links (Mark, 21 Nov 2026; core v0.30.5)
    ccaue.ui.AboutLinks.liftBoxes(page, areas, ccaue.ui.Boxes.aboutLifts(), pic.getWidth());   // the box under the pointer comes to the front, as on About
  }
  static JLabel pictureLabel(Container c) {
    for (Component k : c.getComponents()) {
      if (k instanceof JLabel && ((JLabel) k).getIcon() != null && ((JLabel) k).getIcon().getIconWidth() > 300) return (JLabel) k;
      if (k instanceof Container) { JLabel l = pictureLabel((Container) k); if (l != null) return l; }
    }
    return null;
  }
  /** The module's change log (CHANGELOG.txt in the module), or null. */
  static String changelog() {
    try (java.io.InputStream in = GameModule.getGameModule().getDataArchive().getInputStream("CHANGELOG.txt")) { return new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8); }
    catch (IOException | RuntimeException ex) { return null; }
  }
  /** Turn-based games waiting for this player: asked when the Start Screen shows (at most every two minutes) and every
   *  five minutes while Vassal runs; the Start Screen is redrawn with them, the Dock icon shows the count, and the first
   *  time a session the chat says so too (from CCN UE). */
  boolean waitingAnnounced; javax.swing.Timer waitingTimer;
  /** The count the Start Screen's "Your move" button shows. */
  int frontWaiting;
  void checkServerGames() {
    if (GraphicsEnvironment.isHeadless()) return;
    if (waitingTimer == null) {
      waitingTimer = new javax.swing.Timer(300_000, e -> { ccue.vassal.ServerPlay.checkedAt = 0; checkServerGames(); });
      waitingTimer.start();
    }
    if (System.currentTimeMillis() - ccue.vassal.ServerPlay.checkedAt < 120_000) return;
    ccue.vassal.ServerPlay.checkedAt = System.currentTimeMillis();
    ccue.vassal.ServerPlay.checkWaiting(() -> {
      java.util.List<String> w = ccue.vassal.ServerPlay.waiting;
      ccue.vassal.ServerPlay.badge(GameModule.getGameModule().getPlayerWindow());
      if (frontCard != null && frontCard.isShowing() && frontWaiting != (w == null ? 0 : w.size())) showFrontCard();
      if (w == null || w.isEmpty()) return;
      if (!waitingAnnounced) { waitingAnnounced = true; GameModule.getGameModule().warn(I18n.t(w.size() == 1 ? "ui.server.waitingChat1" : "ui.server.waitingChat", w.size())); }
    });
  }
  /** The front door in the module's own window: the About page centred, the default verb on Enter. */
  void showFrontCard() {
    if (frontCard != null) holder.remove(frontCard);
    firstShown = false; firstLabel = null;
    frontCard = ccue.ui.FrontDoor.card(frontSpec(), null); if (!Edition.LITE) linkBoxes(frontCard);
    if (firstShown && firstLabel != null) {
      ccaue.ui.FirstBattle.goldFrame(frontCard, firstLabel);   // Start here outlined in gold (as CCN UE, Mark, 15 Dec 2026)
      boolean auto = firstPreviewOpen || !on(firstOpenedPref, false);   // it opens by itself once (or once from Tools as a new player)
      if (auto && !quickSetupOpen()) { firstPreviewOpen = false; if (firstOpenedPref != null) firstOpenedPref.setValue(Boolean.TRUE); startHereFirst = true; }
    }
    { java.awt.GridBagConstraints lc = new java.awt.GridBagConstraints(); lc.gridx = 0; lc.gridy = 1; lc.fill = java.awt.GridBagConstraints.HORIZONTAL; lc.insets = new java.awt.Insets(6, 0, 0, 0);
      // "Play in your language" (core LanguageRow, v0.148.0): each language by its own name; a click says, in it, how to switch
      frontCard.add(ccue.ui.LanguageRow.row(I18n.t("ui.alpha.langs"), ccue.ui.LanguageRow.LANGS,
          code -> ccaue.engine.Text.of(code).t("ui.alpha.langHow", ccue.setup.Settings.where()), ccue.ui.FrontDoor.NAVY, ccue.ui.FrontDoor.CREAM, ccue.ui.FrontDoor.GOLD), lc); }
    holder.add(frontCard, "front");
    show("front");
    if (!Edition.LITE) checkServerGames();   // turn-based games waiting for this player
    JButton def = ccue.ui.FrontDoor.defaultButton(frontCard);
    if (def != null) SwingUtilities.invokeLater(() -> { JRootPane r = SwingUtilities.getRootPane(def); if (r != null) r.setDefaultButton(def); def.requestFocusInWindow(); });
    checkForUpdate();
    // the first run, one window at a time (core FirstRun, v0.167.0; the 30 Dec 2026 review): a new install's Quick setup
    // over the Start Screen (the Guest has its welcome instead), then Start here once it is closed, whatever the answers
    boolean setupFirst = quickSetup != null && !Edition.GUEST && quickSetup.showAtStart(newInstall);
    if (setupFirst || startHereFirst) {
      newInstall = false; boolean sh = startHereFirst; startHereFirst = false;
      ccue.ui.FirstRun fr = new ccue.ui.FirstRun();
      if (setupFirst) fr.step("setup", this::openQuickSetup);
      if (sh) fr.step("startHere", next -> {
        if (frontCard != null && frontCard.isShowing() && offerFirstBattle()) showFirstBattle();
        if (ccaue.ui.FirstBattle.open != null && ccaue.ui.FirstBattle.open.isDisplayable()) ccaue.ui.FirstBattle.open.addWindowListener(ccue.ui.FirstRun.closed(next)); else next.run();
      });
      fr.run();
    }
  }

  // ---------------------------------------------------------------- Quick setup (core v0.40.0; Mark, 22 Nov 2026)
  static ccue.vassal.QuickSetupLink quickSetup;
  /** No settings of this module stored when it opened: the Quick setup comes before the About page. */
  boolean newInstall;
  // ---------------------------------------------------------------- the GMT boxes (as CCN UE, Mark 24 Dec 2026)
  VASSAL.configure.BooleanConfigurer boxesExemptPref;
  /** Set the module up before the boxes question: never locked, asked only in Quick setup…. */
  boolean boxesExempt() { return boxesExemptPref != null && Boolean.TRUE.equals(boxesExemptPref.getValue()); }
  /** What starting a battle does about the boxes: "play", "ask" (the question first: never answered) or "lock". Played
   *  with a person (online, by email, pass and play) or watched: play (the players' boxes together are enough); on your
   *  own or against Varrobot: the battle's boxes must be your own. Exempt: play. Never answered: the question comes at
   *  the first battle on your own or against Varrobot, whatever boxes that battle needs (review 29 Dec 2026: a base-game
   *  battle against Varrobot started with the question never asked; Medieval asks at the first Start too). */
  static String boxesDecision(boolean alone, boolean exempt, Scenario sc, Set<Integer> owned) {
    if (!alone || exempt) return "play";
    if (owned == null) return "ask";
    return ccaue.ui.Boxes.missing(sc, owned).isEmpty() ? "play" : "lock";
  }
  /** Whether the battle chosen in the browser may start, as far as the GMT boxes go; otherwise the question, or why not
   *  (Find a copy…, Change my boxes…, Close). {@code retry} starts it again once the answer allows it. */
  boolean ownsBoxesFor(String code, ScenarioBrowser b, Runnable retry) {
    if (Edition.GUEST || GraphicsEnvironment.isHeadless() || quickSetup == null || b == null) return true;
    String text = textFor(code); Scenario sc; try { sc = Scenario.parse(text); } catch (RuntimeException e) { return true; }
    boolean alone = b.mode == ScenarioBrowser.Mode.COMPUTER || b.mode == ScenarioBrowser.Mode.SOLO;
    Set<Integer> owned = quickSetup.owned();
    String how = boxesDecision(alone, boxesExempt(), sc, owned);
    // Start here's battles are base-game battles, and the base game counts as owned for them (core StartHere.starters,
    // v0.167.0), so the first battle starts at once, even before the boxes question is answered
    if (code.equals(startHereCode)) { startHereCode = null; if ("ask".equals(how) && ccaue.ui.Boxes.needed(sc).equals(java.util.Collections.singleton(0))) how = "play"; }
    if ("play".equals(how)) return true;
    java.awt.Window w = GameModule.getGameModule().getPlayerWindow();
    if ("ask".equals(how)) {   // never answered: the question now, then the battle again (skipping it gains nothing)
      quickSetup.askBoxes(w, quickSetupGame(), o -> { if (o != null && ccaue.ui.Boxes.missing(sc, o).isEmpty()) SwingUtilities.invokeLater(retry); else if (o != null) SwingUtilities.invokeLater(() -> ownsBoxesFor(code, b, retry)); });
      return false;
    }
    StringBuilder html = new StringBuilder("<html><body style='width:420px'><p>").append(I18n.t("ui.boxes.lockIntro")).append("</p><ul>");
    for (int i : ccaue.ui.Boxes.missing(sc, owned)) html.append("<li>").append(ccaue.ui.Boxes.byNumber(i).title().replace("&", "&amp;").replace("<", "&lt;")).append("</li>");
    html.append("</ul><p>").append(I18n.t("ui.boxes.lockPerson")).append("</p></body></html>");
    JDialog d = new JDialog(w, I18n.t("ui.boxes.lockTitle"), java.awt.Dialog.ModalityType.APPLICATION_MODAL);
    JPanel p = new JPanel(new BorderLayout(10, 10)); p.setBorder(BorderFactory.createEmptyBorder(14, 16, 12, 16));
    p.add(new JLabel(html.toString()), BorderLayout.CENTER);
    JPanel bs = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
    int[] pick = { 0 };
    JButton find = new ccue.ui.ReadableButton(I18n.t("ui.boxes.find")), change = new ccue.ui.ReadableButton(I18n.t("ui.boxes.change")), close = new ccue.ui.ReadableButton(I18n.t("ui.boxes.close"));
    find.addActionListener(e -> ccaue.ui.Boxes.show(find));
    change.addActionListener(e -> { pick[0] = 1; d.dispose(); }); close.addActionListener(e -> d.dispose());
    bs.add(find); bs.add(change); bs.add(close);
    p.add(bs, BorderLayout.SOUTH); d.setContentPane(p); d.getRootPane().setDefaultButton(close);
    d.pack(); d.setLocationRelativeTo(w); d.setVisible(true);
    if (pick[0] == 1) quickSetup.askBoxes(w, quickSetupGame(), o -> { if (o != null && ccaue.ui.Boxes.missing(sc, o).isEmpty()) SwingUtilities.invokeLater(retry); });
    return false;
  }

  CcaQuickSetup quickSetupGame() {
    GameModule gm = GameModule.getGameModule();
    return new CcaQuickSetup(() -> quickSetup.stored(),
        () -> { Object v = gm.getPrefs().getValue("ccaue.START_CHOICE"); return v == null ? "" : v.toString(); },
        v -> gm.getPrefs().setValue("ccaue.START_CHOICE", v), Edition.GUEST, !Edition.GUEST);
  }
  /** The Quick setup over the module's window; then the About page (already behind it on the front page). */
  /** The Quick setup is on screen now. */
  boolean quickSetupOpen() {
    for (java.awt.Window w : java.awt.Window.getWindows()) if (w.isShowing() && w instanceof JDialog && quickSetupDialog == w) return true;
    return false;
  }
  JDialog quickSetupDialog;
  /** Start here opens by itself after this Start Screen (the first run's last step). */
  boolean startHereFirst;
  /** The battle Start here is starting (its boxes check passes for a base-game battle), or null. */
  String startHereCode;
  void openQuickSetup() { openQuickSetup(null); }
  /** The Quick setup; {@code then} runs once it is closed (the first run's next step), after the Start Screen is redrawn. */
  void openQuickSetup(Runnable then) {
    if (quickSetup == null || ccue.ui.OneWindow.front("cca.quicksetup")) { if (then != null) then.run(); return; }
    JDialog d = quickSetup.open(GameModule.getGameModule().getPlayerWindow(), quickSetupGame(), I18n::t, aboutPicture(), p -> { quickSetupDialog = null; if (frontCard != null && frontCard.isShowing()) showFrontCard(); if (then != null) then.run(); });
    if (d == null && then != null) then.run();
    if (d != null) { quickSetupDialog = d; ccue.ui.OneWindow.track("cca.quicksetup", d); }
  }

  /** Help > Credits: CREDITS.txt from the module in core's rolling credits window (the "Credits" standard), headed
   *  "Ultimate Edition for VASSAL". A line that does not start with "-" is a heading; "- " starts an entry, and indented
   *  lines carry it on. */
  void showCredits() {
    String text;
    try (java.io.InputStream in = GameModule.getGameModule().getDataArchive().getInputStream("CREDITS.txt")) { text = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8); }
    catch (IOException | RuntimeException ex) { text = ""; }
    StringBuilder html = new StringBuilder("<h1>Commands &amp; Colors: Ancients<br>Ultimate Edition for Vassal</h1>");
    StringBuilder entry = null; boolean first = true;
    for (String line : text.split("\\r?\\n")) {
      if (first) { first = false; continue; }   // the file's own title line
      String t = line.trim();
      if (t.isEmpty() || !line.startsWith(" ")) { if (entry != null) { html.append("<p class='names'>").append(entry).append("</p>"); entry = null; } }
      if (t.isEmpty()) continue;
      String esc = t.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
      if (t.startsWith("- ")) entry = new StringBuilder(esc.substring(2));
      else if (line.startsWith(" ") && entry != null) entry.append(' ').append(esc);
      else html.append("<h2>").append(esc).append("</h2>");
    }
    if (entry != null) html.append("<p class='names'>").append(entry).append("</p>");
    ccue.ui.ScrollingCredits.show(GameModule.getGameModule().getPlayerWindow(), I18n.t("ui.module.menuCredits"), html.toString(), I18n.t("ui.module.close"));
  }
  /** Help > Licence: LICENSE.txt from the module, in English (the legal text is not translated). */
  void showLicence() {
    String text;
    try (java.io.InputStream in = GameModule.getGameModule().getDataArchive().getInputStream("LICENSE.txt")) { text = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8); }
    catch (IOException | RuntimeException ex) { text = "See LICENSE.txt in the module."; }
    JTextArea ta = new JTextArea(text, 30, 80); ta.setEditable(false); ta.setFont(new java.awt.Font(java.awt.Font.MONOSPACED, java.awt.Font.PLAIN, 12)); ta.setCaretPosition(0);
    JOptionPane.showMessageDialog(GameModule.getGameModule().getPlayerWindow(), new JScrollPane(ta), I18n.t("ui.module.menuLicence"), JOptionPane.PLAIN_MESSAGE);
  }

  /** VASSAL's "Mute module sounds" and the module's own "Sound effects" setting are kept in step both ways. */
  void syncMute(GameModule gm) {
    try {
      VASSAL.configure.Configurer mute = gm.getPrefs().getOption(VASSAL.build.module.GlobalOptions.SOUND_GLOBAL_MUTE);
      if (mute == null) return;
      boolean[] busy = { false };
      Runnable fromVassal = () -> { if (busy[0]) return; busy[0] = true; try { boolean m = Boolean.TRUE.equals(mute.getValue()); if (ViewOptions.on(ViewOptions.Opt.SOUND) == m) ViewOptions.set(ViewOptions.Opt.SOUND, !m); } finally { busy[0] = false; } };
      mute.addPropertyChangeListener(e -> fromVassal.run());
      ViewOptions.addListener(() -> { if (busy[0]) return; busy[0] = true; try { boolean m = !ViewOptions.on(ViewOptions.Opt.SOUND); if (!Boolean.valueOf(m).equals(mute.getValue())) mute.setValue(m); } finally { busy[0] = false; } });
      if (Boolean.TRUE.equals(mute.getValue())) ViewOptions.setQuiet(ViewOptions.Opt.SOUND, false);
    } catch (Exception | LinkageError e) { }
  }

  /**
   * Straight to the scenario chooser: when the module opens, a new game is started at once instead of VASSAL's welcome
   * wizard (setting, on by default). A player who has not yet given VASSAL a name is asked for it first.
   */
  void quickStart(GameModule gm) {
    try {
      ccue.vassal.VassalHooks.set(gm, "VASSAL.build.GameModule", "wizardSupport", new VASSAL.build.module.WizardSupport() {
        @Override public void showWelcomeWizard() {
          if (!ViewOptions.on(ViewOptions.Opt.QUICK_START)) { super.showWelcomeWizard(); return; }
          gm.getPlayerWindow().setVisible(true);
          if (!gm.isRealName()) try { new VASSAL.tools.UsernameAndPasswordDialog(gm.getPlayerWindow()).setVisible(true); } catch (Exception | LinkageError e) { }
          SwingUtilities.invokeLater(() -> { if (game == null && !gm.getGameState().isGameStarted()) gm.getGameState().setup(true); });
        }
      });
    } catch (Exception | LinkageError e) { /* another VASSAL version: its wizard as usual */ }
    // With VASSAL's welcome wizard switched off (Preferences › General) the wizard code above never runs: start the new
    // game here once the window is up, unless a saved game or log is being opened. A dialog showing at that moment (a
    // name, a message) used to cancel this for good, so the module opened on an empty window (Mark, 12 Nov 2026): now
    // it waits for the dialog to close (up to two minutes).
    final long since = System.currentTimeMillis();
    javax.swing.Timer t = new javax.swing.Timer(800, null);
    t.addActionListener(e -> {
      if (!gm.getPlayerWindow().isShowing()) return;   // still loading
      if (!ViewOptions.on(ViewOptions.Opt.QUICK_START) || game != null || gm.getGameState().isGameStarted()) { t.stop(); return; }
      if (gm.getGameFileMode() == GameModule.GameFileMode.LOADED_GAME || (gm.getGameFile() != null && !gm.getGameFile().isEmpty())) { t.stop(); return; }
      boolean dialog = false;
      for (java.awt.Window w : java.awt.Window.getWindows()) if (w instanceof java.awt.Dialog && w.isShowing() && ((java.awt.Dialog) w).isModal()) dialog = true;
      if (dialog) { if (System.currentTimeMillis() - since > 120000) t.stop(); return; }   // the wizard or a name dialog is up
      t.stop();
      gm.getGameState().setup(true);
    });
    t.start();
  }

  /** Names the module had before (VASSAL keeps each module's preferences under its name), newest first. */
  static final String[] OLD_NAMES = { "Commands & Colors: Ancients Ultimate Edition", "Commands & Colors: Ancients UE", "Commands & Colors: Ancients - UE" };
  /**
   * The module was renamed "Commands & Colors: Ancients - Ultimate Edition for Vassal" (Mark, 30 Dec 2026; before that "… Ultimate Edition", 0.1.15, core v0.6.4 names; Mark, 12 Nov
   * 2026: "app name in full like CCN"): once, its preferences (player name and password, display settings) are carried
   * over from the old name, so nothing has to be set again. As CCN UE's CCNUEModule.migratePrefs.
   */
  static void migratePrefs(GameModule gm) {
    try {
      VASSAL.preferences.Prefs prefs = gm.getPrefs();
      File now = prefs.getFile();
      if (now == null) return;
      Properties mine = new Properties();   // what is saved under the module's name now; an empty value (a default Vassal
      // may already have written, such as SecretName=) is no setting, so it never hides the player's old one
      if (now.exists()) {
        Properties onDisk = new Properties();
        try (FileInputStream in = new FileInputStream(now)) { onDisk.load(in); }
        for (String k : onDisk.stringPropertyNames()) if (!onDisk.getProperty(k).isEmpty()) mine.setProperty(k, onDisk.getProperty(k));
      }
      for (String k : mine.stringPropertyNames()) if (k.startsWith("ccaue.")) return;   // already has this module's settings
      for (String old : OLD_NAMES) {
        File f = new File(now.getParentFile(), VASSAL.preferences.Prefs.sanitize(old));
        if (!f.exists() || f.equals(now)) continue;
        Properties p = new Properties();
        try (FileInputStream in = new FileInputStream(f)) { p.load(in); }
        // written to the new file at once: Vassal's Prefs.save() reads the file again and keeps only what is in it or
        // registered by then, so values held only in memory would be lost; anything already saved under the new name wins
        Properties merged = new Properties(); merged.putAll(p); merged.putAll(mine);
        try (java.io.FileOutputStream out = new java.io.FileOutputStream(now)) { merged.store(out, null); }
        Properties stored = ccue.vassal.VassalHooks.storedPrefs(prefs);
        for (String k : p.stringPropertyNames()) {
          if (mine.containsKey(k)) continue;
          VASSAL.configure.Configurer c = prefs.getOption(k);
          if (c != null) c.setValue(p.getProperty(k)); else if (stored != null) stored.setProperty(k, p.getProperty(k));
        }
        return;   // the old file is left as it was, so an older build still finds its settings
      }
    } catch (Exception | LinkageError e) { /* the settings start afresh */ }
  }

  /** VASSAL's Retire button is hidden: the module's own side button does the same job, solo, hot-seat and online. */
  void updateRetire() {
    hookServerButton();
    ccue.vassal.RetireHidden.keep();   // Vassal's Retire stays hidden, also after a game starts (core v0.225.0)
  }

  // ---------------------------------------------------------------- GameComponent

  @Override public void setup(boolean gameStarting) {
    resetSecure();
    if (battleNotesAction != null) SwingUtilities.invokeLater(() -> battleNotesAction.setEnabled(game != null));
    SwingUtilities.invokeLater(this::refreshSoloRules);
    SwingUtilities.invokeLater(ccue.vassal.RetireHidden::keep);   // Vassal shows Retire again as a game starts (core v0.225.0)
    if (!gameStarting) {
      AutoLog.flush();   // a write still waiting for a pause in play is made now
      AutoLog.battleLog(AutoLog.current);   // the battle log beside it, as it stands at the close (core GameFiles)
      // its test report offered, over or not, when actions were taken in it here (Mark, 6 Dec 2026: "Wait for the close of
      // the game or the module itself"); modal: Vassal waits for it, quitting too
      try { if (game != null) TestReports.closed(this, AutoLog.current); } catch (RuntimeException | LinkageError e) { e.printStackTrace(); }
      if (panel != null) panel.closeWindows();   // the game closed: its windows close with it (the log's place is remembered)
      server.close();   // a turn-based game: stop listening to its room
      game = null; scenarioName = null; scenarioText = null; carried.clear(); refusedGame = false;
      ccue.ui.WindowNames.refresh();   // the battle closed: the windows lose its id
      ClassicToolbar.shown(false);
      SwingUtilities.invokeLater(() -> { if (game == null) showFront(); });   // the game closed: back to the front page
      return;
    }
    if (game == null) SwingUtilities.invokeLater(() -> { if (game == null) { Runnable go = () -> { if (game == null) { if (newGameNow || startAtBrowser()) { newGameNow = false; showStart(); } else showFront(); } };
      if (TestReports.noticeNeeded() && !GraphicsEnvironment.isHeadless()) TestReports.notice(GameModule.getGameModule().getPlayerWindow(), go); else go.run(); } });   // the alpha's notice first, once (Mark, 16 Nov 2026, as CCN UE)   // a new game: the front page (New game: the scenario chooser)
  }

  /** The game's state to send or save: the scenario's own text (CCAUET), then the state line (CCAUES, unchanged). */
  Command state(List<String> history) {
    Command c = new StateCmd(scenarioName, history);
    if (scenarioText != null) c = new TextCmd(scenarioName, scenarioText, Scenarios.notes(scenarioName)).append(c);
    List<String> judged = history;
    if (history.isEmpty() && pendingOptions != null) {   // set out, not started: judged by the start it will have (with who presses it)
      Set<String> o = new TreeSet<>(pendingOptions); o.add(Starter.BY + "BOTTOM:O:x");
      judged = Collections.singletonList(Game.startAction(o).encode());
    }
    return new VersionCmd(VERSION, minVersion(judged)).append(c).append(timesAll());   // #47: checked before the game is opened
  }
  /** The whole times record of the game in play (an empty command when there is none). */
  static Command timesAll() { String k = ccue.results.GameTimes.key(); return k.isEmpty() ? new NullCommand() : new TimesCmd(k, ccue.results.GameTimes.all()); }
  /** Time the game's new actions here, now. received: an action that arrived; with no one else here it came from a log
   *  being stepped through (or a game opened), so it keeps the time it carries in the file. */
  void timesNow(boolean received) {
    if (game == null || game.firstAction() == null) return;
    boolean stepped = replayingLog() || received && Lobby.others().isEmpty();
    ccue.results.GameTimes.seen(game.firstAction(), game.historySize(), stepped);
    timesIntoLog();
  }
  private String logBase; private Object logSet;
  /** A log begun by hand (play by email): its starting state gets the game's times as they are now, as the automatic log
   *  does at each save (AutoLog.flush), so the file holds every move's time when Vassal writes it. */
  void timesIntoLog() {
    if (AutoLog.current != null) return;   // the automatic log does this itself
    GameModule gm = GameModule.getGameModule(); VASSAL.build.module.BasicLogger bl = gm == null ? null : gm.getBasicLogger();
    if (bl == null || !bl.isLogging() || bl.isReplaying() || ccue.results.GameTimes.key().isEmpty()) return;
    try {
      Object cur = AutoLog.beginning(bl);
      if (!(cur instanceof Command)) return;
      if (cur != logSet) logBase = gm.encode((Command) cur);   // a log begun since: its own starting state
      Command c = logBase == null ? null : gm.decode(logBase);
      if (c == null) return;
      c.append(timesAll()); AutoLog.setBeginning(bl, c); logSet = c;
    } catch (Exception ignored) { }
  }
  /** Sends and logs each command of a compound on its own (from CCSB 0.0.45). VASSAL's log is rewritten after every step,
   *  and each rewrite wraps the logged commands in BasicLogger.LogCommand, which strips the original's subcommands: from
   *  the second write on, a logged compound reaches the file as its first command alone (a Back logged only its version
   *  line, a seat change only its first roster entry). Sent one by one, every part stays in the log. Until core fixes
   *  LogSaver and VASSAL's own write is worked around there. */
  static void sendAndLogEach(Command c) {
    List<Command> all = new ArrayList<>(); flatten(c, all);
    for (Command x : all) GameModule.getGameModule().sendAndLog(x);
  }
  static void flatten(Command c, List<Command> into) {
    Command[] subs = c.getSubCommands(); c.stripSubCommands(); into.add(c);
    for (Command s : subs) flatten(s, into);
  }
  @Override public Command getRestoreCommand() {
    if (game == null) return new NullCommand();
    // a save holds every step received, shown or not, but applies none: Vassal calls this after every log write
    // (core LogSaver's setModified(false)), and a flush here played every waiting step at once (core v0.126.0)
    Command c = state(historyWithWaiting());
    if (game.historySize() == 0 && pendingOptions != null) c = c.append(new SetupCmd(scenarioName, pendingOptions));   // set out, not started: its options travel too (#30)
    if (hostId != null) c = c.append(new TableCmd("HOST", hostId, ""));   // a joiner learns whose order the table follows (#51)
    if (!seatNames.isEmpty()) c = c.append(new SeatsCmd(seatNames));   // the seat record travels with the game
    if (clocks != null && clocksGame != null) c = c.append(new ClocksCmd(clocksGame, clocks.encode(System.currentTimeMillis()), false));   // the clocks too (0.1.93)
    return c;
  }
  /** The game's history and then the steps received but still waiting their turn on the board (core StepQueue.pending),
   *  each only if it follows on (a step sent twice is dropped, as when it is applied). Nothing here is applied. */
  List<String> historyWithWaiting() {
    List<ActionCmd> w = showQueue.pending();
    if (w.isEmpty()) return game.encodedHistory();
    Game cp = game.copy(); if (cp == null) cp = game.again();
    for (ActionCmd a : w) { try { cp.applyRecorded(Action.decode(a.action)); } catch (RuntimeException ignored) { } }
    return cp.encodedHistory();
  }
  void announceHost() { if (hostId != null && onServer()) GameModule.getGameModule().getServer().sendToOthers(new TableCmd("HOST", hostId, "")); }

  // ---------------------------------------------------------------- encoding

  @Override public String encode(Command c) {
    if (c instanceof ActionCmd) return P_ACTION + ((ActionCmd) c).side + "\t" + ((ActionCmd) c).action;
    if (c instanceof StateCmd) { StateCmd s = (StateCmd) c; return P_STATE + s.scenario + "\t" + String.join("\u0001", s.history); }
    if (c instanceof RequestCmd) { RequestCmd r = (RequestCmd) c; return P_REQUEST + r.id + "\t" + r.kind + "\t" + r.from + "\t" + r.payload; }
    if (c instanceof ReplyCmd) { ReplyCmd r = (ReplyCmd) c; return P_REPLY + r.id + "\t" + r.accepted; }
    if (c instanceof GuestCmd) return P_GUEST + ((GuestCmd) c).id;
    if (c instanceof LosCmd) { LosCmd l = (LosCmd) c; return P_LOS + l.who + "\t" + l.from + "\t" + l.to + "\t" + (l.fort ? 1 : 0); }
    if (c instanceof TimesCmd) return P_TIMES + ((TimesCmd) c).key + "\t" + ((TimesCmd) c).payload;
    if (c instanceof ClocksCmd) { ClocksCmd k = (ClocksCmd) c; return P_CLOCKS + k.game.replace('\t', ' ') + "\t" + k.record + "\t" + (k.said ? "1" : "0"); }
    if (c instanceof SeatsCmd) { List<String> e = new ArrayList<>(); for (Map.Entry<String, String> x : ((SeatsCmd) c).names.entrySet()) e.add(x.getKey() + "\u0001" + x.getValue()); return P_SEATS + String.join("\u0002", e); }
    if (c instanceof VersionCmd) return P_VERSION + ((VersionCmd) c).made + "\t" + ((VersionCmd) c).min;
    if (c instanceof CheckCmd) { CheckCmd k = (CheckCmd) c; return P_CHECK + k.n + "\t" + k.list + "\t" + k.state + "\t" + k.from + "\t" + k.name + "\t" + k.version; }
    if (c instanceof TableCmd) { TableCmd t = (TableCmd) c; return P_TABLE + t.kind + "\t" + t.from + "\t" + t.payload; }
    if (c instanceof TextCmd) { TextCmd t = (TextCmd) c; Base64.Encoder b = Base64.getEncoder(); java.nio.charset.Charset u = java.nio.charset.StandardCharsets.UTF_8;
      return P_TEXT + t.scenario + "\t" + b.encodeToString(t.text.getBytes(u)) + (t.notes == null || t.notes.isEmpty() ? "" : "\t" + b.encodeToString(t.notes.getBytes(u))); }
    if (c instanceof SetupCmd) { SetupCmd u = (SetupCmd) c; return P_SETUP + u.scenario + "\t" + String.join("\u0001", u.options); }
    if (c instanceof PointerCmd) { PointerCmd p = (PointerCmd) c; return P_POINTER + p.who + "\t" + p.where + "\t" + p.x + "\t" + p.y + "\t" + (p.flash ? 1 : 0) + "\t" + (p.on ? 1 : 0); }
    if (c instanceof PointMarkCmd) { PointMarkCmd p = (PointMarkCmd) c; return P_POINTMARK + p.who + "\t" + p.where + "\t" + p.x + "\t" + p.y + "\t" + (p.live ? "L" : "E"); }
    return null;
  }

  @Override public Command decode(String s) {
    if (s.startsWith(P_ACTION)) { String[] p = s.substring(P_ACTION.length()).split("\t", 2); return new ActionCmd(p[0], p[1]); }
    if (s.startsWith(P_STATE)) {
      String[] p = s.substring(P_STATE.length()).split("\t", 2);
      List<String> h = p.length < 2 || p[1].isEmpty() ? new ArrayList<>() : new ArrayList<>(Arrays.asList(p[1].split("\u0001")));
      return new StateCmd(p[0], h);
    }
    if (s.startsWith(P_REQUEST)) { String[] p = s.substring(P_REQUEST.length()).split("\t", 4); return new RequestCmd(p[0], p[1], p[2], p.length > 3 ? p[3] : ""); }
    if (s.startsWith(P_GUEST)) return new GuestCmd(s.substring(P_GUEST.length()));
    if (s.startsWith(P_LOS)) { String[] p = s.substring(P_LOS.length()).split("\t", -1); return p.length < 4 ? null : new LosCmd(p[0], p[1], p[2], p[3].equals("1")); }
    if (s.startsWith(P_TIMES)) { String[] p = s.substring(P_TIMES.length()).split("\t", 2); return new TimesCmd(p[0], p.length > 1 ? p[1] : ""); }
    if (s.startsWith(P_CLOCKS)) { String[] p = s.substring(P_CLOCKS.length()).split("\t", -1); return p.length < 3 ? null : new ClocksCmd(p[0], p[1], "1".equals(p[2])); }
    if (s.startsWith(P_SEATS)) {
      Map<String, String> m = new TreeMap<>();
      for (String e : s.substring(P_SEATS.length()).split("\u0002")) { int i = e.indexOf('\u0001'); if (i > 0) m.put(e.substring(0, i), e.substring(i + 1)); }
      return new SeatsCmd(m);
    }
    if (s.startsWith(P_VERSION)) { String[] p = s.substring(P_VERSION.length()).split("\t", 2); return new VersionCmd(p[0], p.length > 1 ? p[1] : p[0]); }
    if (s.startsWith(P_CHECK)) { String[] p = s.substring(P_CHECK.length()).split("\t", -1); if (p.length < 6) return null;
      try { return new CheckCmd(Integer.parseInt(p[0]), p[1], p[2], p[3], p[4], p[5]); } catch (NumberFormatException e) { return null; } }
    if (s.startsWith(P_TABLE)) { String[] p = s.substring(P_TABLE.length()).split("\t", 3); return p.length < 2 ? null : new TableCmd(p[0], p[1], p.length > 2 ? p[2] : ""); }
    if (s.startsWith(P_TEXT)) {
      String[] p = s.substring(P_TEXT.length()).split("\t", 3);
      java.nio.charset.Charset u = java.nio.charset.StandardCharsets.UTF_8; Base64.Decoder d = Base64.getDecoder();
      try { return new TextCmd(p[0], new String(d.decode(p.length > 1 ? p[1].trim() : ""), u), p.length > 2 ? new String(d.decode(p[2].trim()), u) : null); }
      catch (IllegalArgumentException e) { return null; }
    }
    if (s.startsWith(P_SETUP)) {
      String[] p = s.substring(P_SETUP.length()).split("\t", 2);
      Set<String> o = new TreeSet<>(); if (p.length > 1 && !p[1].isEmpty()) o.addAll(Arrays.asList(p[1].split("\u0001")));
      return new SetupCmd(p[0], o);
    }
    if (s.startsWith(P_POINTER)) { String[] p = s.substring(P_POINTER.length()).split("\t", -1); if (p.length < 6) return null;
      try { return new PointerCmd(p[0], p[1], Double.parseDouble(p[2]), Double.parseDouble(p[3]), p[4].equals("1"), p[5].equals("1")); } catch (NumberFormatException e) { return null; } }
    if (s.startsWith(P_POINTMARK)) { String[] p = s.substring(P_POINTMARK.length()).split("\t", -1); if (p.length < 4) return null;
      try { return new PointMarkCmd(p[0], p[1], Double.parseDouble(p[2]), Double.parseDouble(p[3]), p.length < 5 || !"E".equals(p[4])); } catch (NumberFormatException e) { return null; } }
    if (s.startsWith(P_REPLY)) { String[] p = s.substring(P_REPLY.length()).split("\t", 2); return new ReplyCmd(p[0], Boolean.parseBoolean(p[1])); }
    return null;
  }

  // ---------------------------------------------------------------- commands

  /** One player input. Executed on receiving clients and on log replay; the sender has already applied it. */
  public static final class ActionCmd extends Command {
    final String side, action;
    ActionCmd(String side, String action) { this.side = side; this.action = action; }
    @Override protected void executeCommand() { if (instance != null) instance.receive(this); }
    @Override protected Command myUndoCommand() { return null; }
    @Override public String getDetails() { return action; }
  }
  /** The game's times (P_TIMES): merged into this client's record when it is this game's. */
  public static final class TimesCmd extends Command {
    final String key, payload;
    TimesCmd(String key, String payload) { this.key = key == null ? "" : key; this.payload = payload == null ? "" : payload; }
    @Override protected void executeCommand() { ccue.results.GameTimes.merge(key, payload); }
    @Override protected Command myUndoCommand() { return null; }
  }
  /** Whole-game state: scenario code + action history (saves, joins, resync, undo). */
  public static final class StateCmd extends Command {
    final String scenario; final List<String> history;
    StateCmd(String scenario, List<String> history) { this.scenario = scenario; this.history = history; }
    @Override protected void executeCommand() { if (instance != null) instance.loadState(scenario, history); }
    @Override protected Command myUndoCommand() { return null; }
  }
  /** Ask the opponent's client (an override's agreement, a secure roll). Sent to others only (never logged). */
  public static final class RequestCmd extends Command {
    final String id, kind, from, payload;
    RequestCmd(String id, String kind, String from, String payload) { this.id = id; this.kind = kind; this.from = from; this.payload = payload; }
    @Override protected void executeCommand() { if (instance != null) instance.onRequest(this); }
    @Override protected Command myUndoCommand() { return null; }
    @Override public boolean isLoggable() { return false; }
  }
  /** The scenario's own text, sent and saved just before the state line (#20). A game carrying its text replays from it
   *  (a Community scenario, or one changed since, replays exactly as played); the Guest Module needs it to open a game. */
  public static final class TextCmd extends Command {
    final String scenario, text, notes;   // notes: the battle notes it was played with (from 0.1.30), or null
    TextCmd(String scenario, String text, String notes) { this.scenario = scenario; this.text = text; this.notes = notes; }
    @Override protected void executeCommand() { if (instance != null) { instance.carried.put(scenario, text); if (notes != null) Scenarios.carryNotes(scenario, notes); } }
    @Override protected Command myUndoCommand() { return null; }
  }
  // ---------------------------------------------------------------- the seat record (standards, "Seat record")
  /** Who took each seat, by roster side and player name: the module's own record, beside VASSAL's (which is keyed to
   *  passwords and renamed as a game is opened), in saves and logs; older modules skip it. */
  /** Another player's pointer (P_POINTER): shown here as a pointing finger. Never logged. */
  public static final class PointerCmd extends Command {
    final String who, where; final double x, y; final boolean flash, on;
    PointerCmd(String who, String where, double x, double y, boolean flash, boolean on) { this.who = who; this.where = where; this.x = x; this.y = y; this.flash = flash; this.on = on; }
    @Override protected void executeCommand() { if (instance != null && !instance.replayingLog()) ccue.ui.Pointer.show(who, where, x, y, flash, on); }
    @Override protected Command myUndoCommand() { return null; }
    @Override public boolean isLoggable() { return false; }
  }
  /** A pointer flash in the log (P_POINTMARK): shown while the log is stepped through, when the display option is on. */
  public static final class PointMarkCmd extends Command {
    final String who, where; final double x, y;
    /** Made with another player at the table, live (not by email): a flash before 0.1.128 counts as live. */
    final boolean live;
    PointMarkCmd(String who, String where, double x, double y, boolean live) { this.who = who; this.where = where; this.x = x; this.y = y; this.live = live; }
    @Override protected void executeCommand() { if (instance != null && instance.replayingLog() && ccaue.ui.ViewOptions.on(live ? ccaue.ui.ViewOptions.Opt.LOG_POINTERS : ccaue.ui.ViewOptions.Opt.LOG_POINTERS_EMAIL)) ccue.ui.Pointer.markFromLog(who, where, x, y); }
    @Override protected Command myUndoCommand() { return null; }
  }
  /** The pointer (Pointer.java): live to the other players online, and its flashes into the log (by email). */
  void installPointer() {
    ccue.ui.Pointer.install(new ccue.ui.Pointer.Link() {
      public void send(String where, double x, double y, boolean flash, boolean on) {
        try { VASSAL.build.module.ServerConnection sv = GameModule.getGameModule().getServer(); if (sv != null && sv.isConnected()) sv.sendToOthers(new PointerCmd(me(), where, x, y, flash, on)); } catch (RuntimeException e) { }
      }
      public void mark(String where, double x, double y) {
        if (game == null || game.historySize() == 0 || replayingLog() || observer()) return;
        try { GameModule.getGameModule().sendAndLog(new PointMarkCmd(me(), where, x, y, livePlayersHere())); } catch (RuntimeException e) { }
      }
      public String me() { return myName(); }
    });
  }
  public static final class SeatsCmd extends Command {
    final Map<String, String> names;
    SeatsCmd(Map<String, String> names) { this.names = new TreeMap<>(names); }
    @Override protected void executeCommand() { if (instance != null) { instance.seatNames.clear(); instance.seatNames.putAll(names); } }
    @Override protected Command myUndoCommand() { return null; }
  }
  final Map<String, String> seatNames = new TreeMap<>();
  /** A screen whose password matches another player's seat: it watches (named here), and takes no seat. */
  String seatClash;
  /** The recorded holder of the seat VASSAL's roster gives this screen (by its password), when that is another name. */
  String recordedHolder() {
    String side = PlayerRoster.getMySide(); if (side == null || side.equals(PlayerRoster.OBSERVER)) return null;
    String n = seatNames.get(side); return n == null || n.equals(myName()) ? null : n;
  }
  String seatText(String rosterSide) { return ScenarioBrowser.sideText(toChoice(rosterSide), game == null ? null : game.scenario); }
  /** "This game's <side> seat was taken by <name>, and your VASSAL password matches theirs. Are you <name>?" Yes: the seat
   *  is recorded under this name (logged). No: this screen watches. Returns true when the seat is this player's. */
  boolean askHolder(String rec) {
    String side = PlayerRoster.getMySide();
    int a = JOptionPane.showConfirmDialog(holder, I18n.t("ui.seat.areYou", rec, seatText(side)), I18n.t("ui.join.samePasswordTitle"), JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE);
    if (a == JOptionPane.YES_OPTION) {
      Map<String, String> seats = new TreeMap<>(seatNames); seats.put(side, myName());
      Command c = new SeatsCmd(seats); c.execute(); GameModule.getGameModule().sendAndLog(c);
      return true;
    }
    seatClash = rec; if (panel != null) panel.refresh(); clashNote(false);
    return false;
  }
  void clashNote(boolean atTable) {
    String side = PlayerRoster.getMySide();
    JOptionPane.showMessageDialog(holder, I18n.t(atTable ? "ui.join.samePassword" : "ui.seat.notYours", seatClash, side == null ? "" : seatText(side)), I18n.t("ui.join.samePasswordTitle"), JOptionPane.WARNING_MESSAGE);
  }
  /** Joined a table: the seat VASSAL gave this screen by its password is checked against the record. A seat recorded
   *  under another name whose holder is at the table makes this screen a watcher; one whose holder is not here asks "Are
   *  you …?". Your own name on a seat is a rejoin, from any computer. Returns true when the seat question is settled. */
  boolean checkSeatOnJoin() {
    seatClash = null;
    String rec = recordedHolder();
    if (rec != null) {
      boolean there = false; for (VASSAL.chat.Player p : Lobby.others()) if (rec.equals(p.getName())) there = true;
      if (there) { seatClash = rec; if (panel != null) panel.refresh(); clashNote(true); return true; }
      return askHolder(rec);
    }
    String mine = PlayerRoster.getMySide();
    if (mine != null && !mine.equals(PlayerRoster.OBSERVER) && myName().equals(seatNames.get(mine))) return true;   // a rejoin
    if (mine == null || mine.equals(PlayerRoster.OBSERVER)) {   // not given a seat by password: one recorded under this name, if free
      Set<String> taken = takenChoices();
      for (Map.Entry<String, String> e : seatNames.entrySet()) if (e.getValue().equals(myName()) && !taken.contains(toChoice(e.getKey()))) { claimSide(toChoice(e.getKey())); return true; }
    }
    return false;
  }
  /** A game opened here (a save or log, by email or later): the seat VASSAL gives this screen is checked against who
   *  took it. Online, joining checks it. */
  void seatOwnerSoon() {
    if (!Lobby.others().isEmpty()) return;
    javax.swing.Timer t = new javax.swing.Timer(1500, e -> {
      if (game == null || seatClash != null || !Lobby.others().isEmpty()) return;
      String rec = recordedHolder(); if (rec != null) askHolder(rec);
    });
    t.setRepeats(false); t.start();
  }

  // ---------------------------------------------------------------- module versions (#47)
  /** The module a game was made with and the oldest that can play it: sent and saved just before the game (older modules
   *  ignore it). A module older than the game's oldest refuses it in plain words instead of failing part-way. */
  public static final class VersionCmd extends Command {
    final String made, min;
    VersionCmd(String made, String min) { this.made = made; this.min = min; }
    @Override protected void executeCommand() { if (instance != null) instance.versionAhead = this; }
    @Override protected Command myUndoCommand() { return null; }
  }
  /** The versions of the game about to be opened (set just before its state arrives), or null. */
  VersionCmd versionAhead;
  /** Where the modules are to be had. */
  static final String DOWNLOAD_URL = "https://www.commandsandcolors.net/ancients";
  /** Which module each rule option of a game's start, and each step kind, first came in (core RuleVersions, v0.249.0: one
   *  shared, checked list; RuleVersionsCheck fails on any option a new game can carry that is missing here). "PLAYERS:2" is
   *  the plain game and needs nothing. */
  public static final ccue.engine.RuleVersions RULES = new ccue.engine.RuleVersions("0.0.1")
      .old("SEEDED", "SOLO", "FS_FOG")   // in the first build
      .option("PLAYERS", "0.1.1").option("HISTORICAL_COMMAND", "0.1.2").option("FS_PAUSE", "0.1.3").option("DICE", "0.1.6")
      .option(Game.OPTIONAL_RULES, "0.1.7").option("TOURNAMENT", "0.1.20").option(Game.EPIC_RULES, "0.1.22").option("AI", "0.1.23")
      .option(Starter.BY, "0.1.27").option(ccaue.engine.Epic.SEQ, "0.1.56").option(ccaue.engine.Solo.PO3_FS_BB, "0.1.62")
      .option(Game.CMD_NOW, "0.1.69").option(Game.RV1, "0.1.71").option(Game.PR2, "0.1.72").option(Game.DS2, "0.1.79")
      .option(Game.OA1, "0.1.91").option(Game.EP3, "0.1.94").option(Game.EP4, "0.1.96").option(ccaue.engine.Epic.SIM, "0.1.136")
      .option(Game.LR1, "0.1.298")   // a leader evades by the way he is least likely to be lost (was missing: architecture review, 2 Jan 2027)
      .option(Game.END_CONFIRM, "0.1.331").option(Game.TOUCH_MOVE, "0.1.331").option(Game.CONFIRM_ROLLS, "0.1.357")
      .option(Game.OB1, "0.1.383")
      .option(Game.RS1, "0.1.393")   // the First Strike pause counts only cards both players see (was missing: review, 2 Jan 2027)
      .option(ccaue.engine.HiddenHands.OPTION, "0.1.396").option(ccaue.engine.HiddenHands.PROOF, "0.1.396")
      .option(Game.LU1, "0.1.428")   // a Leadership Leader's own unit keeps its order while linked units rely on it (core v0.251.0)
      .option(Game.CE1, "0.1.399").option(ccue.vassal.FairPlaySignIn.OPTION, "0.1.402")
      .option(ccaue.engine.HiddenHands.ROLLS, "0.1.404").option(ccaue.engine.Allies.OPTION, "0.1.407")
      .option(ccaue.engine.HiddenHands.DECK1, "0.1.410").option(ccaue.engine.HiddenHands.RULES, "0.1.412")
      .option(ccaue.engine.HiddenHands.EPIC, "0.1.416").option(ccaue.engine.HiddenHands.MORE, "0.1.417")
      .option(ccaue.engine.HiddenHands.ARMIES, "0.1.418").option(ccaue.engine.HiddenHands.COUNTS, "0.1.418").option(ccaue.engine.HiddenHands.PILE2, "0.1.418")
      .option(ccaue.engine.HiddenHands.DAYS, "0.1.419")
      .other("step", "ALLOT", "0.1.1").other("step", "NOTE", "0.1.1")
      .other("override", "MANUAL", "0.1.35").other("override", "ORDER", "0.1.35").other("override", "MANUAL_ALL", "0.1.92")
      .other("override", "SWAPC", "0.1.203")   // a v4.3 log's card correction (V4Import)
      .other("override", "CATCHUP", "0.1.415").other("override", "OPTION", "0.1.415");   // catch-up and optional rules changed in the game (core InGameRules)
  /** The rule options of a game's start (the plain two-player game's PLAYERS:2 left out). */
  static List<String> startOptions(List<String> history) {
    List<String> o = new ArrayList<>();
    for (String a : history) if (a.startsWith("CONCEDE|START")) for (String x : a.split("\\|")) if (!x.equals("CONCEDE") && !x.equals("START") && !x.equals("PLAYERS:2")) o.add(x);
    return o;
  }
  /** The oldest module that can play a game: from the rule options in its start and the steps it uses (core RuleVersions),
   *  never newer than this module itself (so a build numbered below an entry still plays its own games). */
  static String minVersion(List<String> history) {
    List<String[]> others = new ArrayList<>();
    for (String a : history) {
      if (a.startsWith("ALLOT")) others.add(new String[] { "step", "ALLOT" });
      else if (a.startsWith("NOTE")) others.add(new String[] { "step", "NOTE" });
      else if (a.startsWith("OVERRIDE|CATCHUP")) others.add(new String[] { "override", "CATCHUP" });
      else if (a.startsWith("OVERRIDE|OPTION")) others.add(new String[] { "override", "OPTION" });
      else if (a.startsWith("OVERRIDE|SWAPC")) others.add(new String[] { "override", "SWAPC" });
      else if (a.startsWith("OVERRIDE|MANUAL|ALL")) others.add(new String[] { "override", "MANUAL_ALL" });
      else if (a.startsWith("OVERRIDE|MANUAL")) others.add(new String[] { "override", "MANUAL" });
      else if (a.startsWith("OVERRIDE|ORDER")) others.add(new String[] { "override", "ORDER" });
    }
    return RULES.needs(startOptions(history), others, VERSION);
  }
  static String max(String a, String b) { return newer(b, a) ? b : a; }
  /** Opening a game: refused if it needs a newer module than this one. */
  /** This module refused the game in front of it as too new: its state, steps and fingerprints are ignored until another
   *  game is opened (said once, not again each time the table sends the game). */
  boolean refusedGame;
  boolean versionOk() {
    VersionCmd v = versionAhead; versionAhead = null;
    if (v == null || !newer(v.min, version())) { refusedGame = false; return true; }
    if (refusedGame) return false;
    refusedGame = true;
    String msg = I18n.t("ui.version.needs", v.min, version());
    GameModule.getGameModule().warn(msg);
    SwingUtilities.invokeLater(() -> {
      Object[] opts = { I18n.t("ui.version.download"), I18n.t("ui.module.close") };
      int k = JOptionPane.showOptionDialog(holder, "<html><body style='width:380px'>" + Lobby.esc(msg) + "</body></html>", I18n.t("ui.version.title"),
          JOptionPane.DEFAULT_OPTION, JOptionPane.WARNING_MESSAGE, null, opts, opts[0]);
      if (k == 0) VASSAL.tools.BrowserSupport.openURL(DOWNLOAD_URL);
    });
    return false;
  }
  /** At the table: a one-line note, once a player, when someone plays with another version of the module. */
  final Set<String> versionNoted = Collections.synchronizedSet(new HashSet<>());
  void noteVersion(String from, String name, String version) {
    if (version == null || version.equals(version()) || !versionNoted.add(from)) return;
    GameModule.getGameModule().warn(I18n.t("ui.version.table", name, version, version()));
  }

  // ---------------------------------------------------------------- Get the game from… (#50): a pull, not a push
  @Override public boolean online() { return !Lobby.others().isEmpty(); }
  @Override public void joinGame() { Lobby.showJoin(holder, watch -> { skipVassalSidePrompt(); if (watch) watchNext = true; else seatOffer = true; }); }
  /** This player's copy replaced by another's through VASSAL's synchronise: the host's (the room's owner) by default; at a
   *  table of three or more the player picks. Nothing is sent to the table as a game action or logged as one. */
  @Override public void getGame() {
    List<VASSAL.chat.Player> others = Lobby.others();
    if (others.isEmpty()) { JOptionPane.showMessageDialog(holder, I18n.t("ui.module.getGameNone"), I18n.t("ui.module.getGame"), JOptionPane.INFORMATION_MESSAGE); return; }
    VASSAL.chat.Player host = Lobby.hostOf(others), from = host;
    if (others.size() > 1) {
      List<String> names = new ArrayList<>(); for (VASSAL.chat.Player p : others) names.add(p == host ? I18n.t("ui.module.getGameHost", p.getName()) : p.getName());
      Object pick = JOptionPane.showInputDialog(holder, I18n.t("ui.module.getGameAsk"), I18n.t("ui.module.getGame"), JOptionPane.QUESTION_MESSAGE, null, names.toArray(), names.get(others.indexOf(host)));
      if (pick == null) return;
      from = others.get(names.indexOf(pick.toString()));
    }
    pullFrom(from);
  }
  void pullFrom(VASSAL.chat.Player from) { GameModule.getGameModule().warn(I18n.t("ui.module.gotGame", from.getName())); Lobby.pullFrom(from); }
  /** Out of step with a player whose module sends no fingerprints (#50): said once for each place, Get the game offered. */
  int outOfStepAt = -1;
  void outOfStep(String why) {
    GameModule.getGameModule().warn(I18n.t("ui.module.outOfStep", why));
    if (game == null || outOfStepAt == game.historySize() || Lobby.others().isEmpty()) return;
    outOfStepAt = game.historySize();
    VASSAL.chat.Player host = Lobby.hostOf(Lobby.others());
    String now = I18n.t("ui.module.getGameNow", host.getName()), later = I18n.t("ui.module.getGameLater");
    int c = JOptionPane.showOptionDialog(holder, I18n.t("ui.module.outOfStepBody", why), I18n.t("ui.module.outOfStepTitle"), JOptionPane.DEFAULT_OPTION, JOptionPane.WARNING_MESSAGE, null, new Object[] { now, later }, now);
    if (c == 0) pullFrom(host);
  }

  // ---------------------------------------------------------------- game fingerprints and recovery (#51)
  /** After each action sent online: the action count and the fingerprints of the action list and of the game it builds,
   *  with the sender and his module version. Sent to the others after the action, never logged. A client without them (an
   *  older module) is simply not checked. */
  public static final class CheckCmd extends Command {
    final int n; final String list, state, from, name, version;
    CheckCmd(int n, String list, String state, String from, String name, String version) { this.n = n; this.list = list; this.state = state; this.from = from; this.name = name; this.version = version; }
    @Override protected void executeCommand() { if (instance != null) instance.onCheck(this); }
    @Override protected Command myUndoCommand() { return null; }
    @Override public boolean isLoggable() { return false; }
  }
  /** The table's own messages: HOST (who hosts: the table's order is his), SYNC (a client asks the host for his copy). */
  public static final class TableCmd extends Command {
    final String kind, from, payload;
    TableCmd(String kind, String from, String payload) { this.kind = kind; this.from = from; this.payload = payload; }
    @Override protected void executeCommand() { if (instance != null) instance.onTable(this); }
    @Override protected Command myUndoCommand() { return null; }
    @Override public boolean isLoggable() { return false; }
  }
  final TableCheck check = new TableCheck();
  /** The player who hosts this table (his copy is the table's order), when known; else the table falls back to the seated
   *  player with the lowest id, which every client works out alike. */
  String hostId;
  String receiveFailed;
  boolean bugReported;
  /** Test hooks (harness): drop the incoming action that would make the history this long; salt this client's state print. */
  int testDrop = Integer.getInteger("ccaue.test.dropAction", 0);
  final String testSalt = System.getProperty("ccaue.test.stateSalt", "");
  final boolean testNoCheck = Boolean.getBoolean("ccaue.test.noCheck");   // test: this client neither sends nor reads fingerprints
  /** The game's state, written out for its fingerprint: everything a player can see or the rules use. */
  String stateDigest() {
    Game g = game; if (g == null) return "";
    StringBuilder b = new StringBuilder(testSalt);
    b.append(g.turn()).append('|').append(g.active()).append('|').append(g.phase()).append('|').append(g.deckSize());
    for (Side sd : Side.values()) b.append('|').append(g.banners(sd)).append(g.hiddenHands() ? "#" + g.hand(sd).size() : String.valueOf(g.hand(sd)));   // hidden hands: each computer sees only its own cards, so the size alone (else every check differed and wrote a "table difference" report)
    Decision d = g.decision(); b.append('|').append(d == null ? "-" : d.kind + ":" + d.side);
    for (Piece p : g.pieces()) b.append('|').append(p.id).append(':').append(p.hex).append(':').append(p.blocks).append(p.gone ? "x" : "");
    return b.toString();
  }
  void recordPrint() { if (game != null) check.recordState(game.historySize(), TableCheck.print(stateDigest())); }
  boolean onServer() { GameModule gm = GameModule.getGameModule(); return gm.getServer() != null && gm.getServer().isConnected(); }
  private String heartbeatSeen = ""; private long heartbeatAt;
  /** Every 5 s: if the game has not moved since the last look (no action carried fingerprints since), send them again, at
   *  most every 8 s, so that a parting after the last move is still found. */
  void heartbeat() {
    if (game == null || game.historySize() == 0 || !onServer() || observer()) return;
    String now = game.historySize() + ":" + TableCheck.listPrint(game.encodedHistory(), game.historySize());
    long t = System.currentTimeMillis();
    if (now.equals(heartbeatSeen) && t - heartbeatAt >= 8000) { heartbeatAt = t; sendCheck(); }
    if (!now.equals(heartbeatSeen)) { heartbeatSeen = now; heartbeatAt = t; }
  }
  void sendCheck() {
    if (game == null || !onServer() || testNoCheck) return;
    List<String> h = game.encodedHistory();
    GameModule.getGameModule().getServer().sendToOthers(new CheckCmd(h.size(), TableCheck.listPrint(h, h.size()), TableCheck.print(stateDigest()), GameModule.getUserId(), myName(), version()));
  }
  /** The table's host: the one who hosted it if he is still here, else the seated player with the lowest id. */
  String tableHost() {
    PlayerRoster pr = roster(); String low = null;
    if (pr != null) for (PlayerRoster.PlayerInfo pi : pr.getPlayers()) {
      if (pi.playerId.equals(hostId)) return hostId;
      if (sideOfRoster(pi.getSide()) != null && (low == null || pi.playerId.compareTo(low) < 0)) low = pi.playerId;
    }
    return low != null ? low : GameModule.getUserId();
  }
  boolean amHost() { return GameModule.getUserId().equals(tableHost()); }
  javax.swing.Timer behindTimer;
  void onCheck(CheckCmd k) {
    if (game == null || testNoCheck || refusedGame) return;
    if (showQueue.waiting()) { afterShowQueue(() -> onCheck(k)); return; }   // steps waiting their turn are not missing, only not yet shown
    replayCatchUp();   // stepped back through a log: judged against the game as far as the log has been read
    noteVersion(k.from, k.name, k.version);
    TableCheck.Result r = check.compare(game.encodedHistory(), k.n, k.list, k.state);
    switch (r) {
      case SAME: receiveFailed = null; return;
      case BEHIND:   // the action may still be on its way: look again shortly; still missing, a message was lost
        if (behindTimer != null) behindTimer.stop();
        behindTimer = new javax.swing.Timer(2500, e -> { if (game != null && game.historySize() < k.n) recover("lost", k); });
        behindTimer.setRepeats(false); behindTimer.start();
        return;
      case LISTS_DIFFER:
        if (receiveFailed != null && newer(k.version, version())) {   // an older module here cannot play what a newer one sent
          GameModule.getGameModule().warn(I18n.t("ui.table.update", k.name, k.version, version()));
          receiveFailed = null; return;
        }
        recover("crossed", k); return;
      case STATES_DIFFER:   // a bug: reported and repaired once a session; the same difference again changes nothing more
        if (bugReported) return;
        bugReported = true; recover("bug", k); return;
    }
  }
  static boolean newer(String a, String b) {
    try { String[] x = a.split("\\."), y = b.split("\\."); for (int i = 0; i < Math.max(x.length, y.length); i++) {
      int p = i < x.length ? Integer.parseInt(x[i]) : 0, q = i < y.length ? Integer.parseInt(y[i]) : 0; if (p != q) return p > q; } }
    catch (RuntimeException e) { }
    return false;
  }
  /** This client's history before it asked the host for his copy, and the steps it made itself (to say which lost the race). */
  List<String> beforeSync; final Set<String> madeHere = Collections.synchronizedSet(new HashSet<>());
  long lastBroadcast; String lastBroadcastPrint = "";
  /** The table parted: the host's copy is the table's order. The host sends his; anyone else asks him for it. */
  /** Recoveries this session, by cause (the harness reads them). */
  final Map<String, Integer> recoveries = new TreeMap<>();
  void recover(String why, CheckCmd k) {
    receiveFailed = null; recoveries.merge(why, 1, Integer::sum);
    if ("bug".equals(why)) reportDifference(k);
    if (amHost()) { broadcastState(why); return; }
    if (beforeSync == null) beforeSync = new ArrayList<>(game.encodedHistory());
    GameModule.getGameModule().getServer().sendToOthers(new TableCmd("SYNC", GameModule.getUserId(), why));
  }
  void broadcastState(String why) {
    if (game == null) return;
    long now = System.currentTimeMillis();
    String print = TableCheck.listPrint(game.encodedHistory(), game.historySize());
    if (now - lastBroadcast < 1500 && lastBroadcastPrint.equals(print)) return;   // one answer for a burst of asks about the same copy
    lastBroadcast = now; lastBroadcastPrint = print; recoveries.merge("sent host copy", 1, Integer::sum);
    sendAndLogEach(state(game.encodedHistory()));
    GameModule.getGameModule().warn(I18n.t("bug".equals(why) ? "ui.table.bugHost" : "ui.table.recoveredHost"));
  }
  void onTable(TableCmd t) {
    if (t.kind.equals("HOST")) { hostId = t.from; return; }
    if (t.kind.equals("SYNC") && amHost()) SwingUtilities.invokeLater(() -> broadcastState(t.payload));
  }
  /** After the host's copy arrived in answer to our ask: say so, and name any step of ours it does not have. */
  void afterSync(List<String> host) {
    if (beforeSync == null) return;
    List<String> mine = beforeSync; beforeSync = null;
    int lost = 0;
    for (int i = TableCheck.agreed(host, mine); i < mine.size(); i++) if (madeHere.contains(mine.get(i)) && !host.contains(mine.get(i))) lost++;
    recoveries.merge("synced", 1, Integer::sum); if (lost > 0) recoveries.merge("steps lost the race", lost, Integer::sum);
    GameModule.getGameModule().warn(I18n.t(lost > 0 ? "ui.table.recoveredLost" : "ui.table.recovered", lost));
  }
  /** Same actions, different games: a bug. The details go to a report file for Help › Report an issue. */
  void reportDifference(CheckCmd k) {
    try {
      File dir = new File(AutoLog.folder("x").getParentFile(), "Reports"); dir.mkdirs();
      File f = new File(dir, "table difference " + new java.text.SimpleDateFormat("yyMMdd-HHmmss").format(new Date()) + ".txt");
      StringBuilder b = new StringBuilder("CCA UE " + VERSION + (Edition.GUEST ? " (Guest Module)" : "") + "\n");
      b.append("After action ").append(k.n).append(": list ").append(k.list).append(" both; state here ").append(TableCheck.print(stateDigest()))
       .append(", at ").append(k.name).append(" (CCA UE ").append(k.version).append(") ").append(k.state).append("\n\nState here:\n").append(stateDigest()).append("\n\nActions:\n");
      for (String a : game.encodedHistory()) b.append(a).append("\n");
      java.nio.file.Files.write(f.toPath(), b.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
      GameModule.getGameModule().warn(I18n.t("ui.table.bug", k.name, f.getAbsolutePath()));
    } catch (IOException | RuntimeException e) { GameModule.getGameModule().warn(I18n.t("ui.table.bug", k.name, "-")); }
  }

  /** "This player uses the Guest Module" (#20): sent to the others, never logged. */
  /** A line of sight thread from another player (P_LOS): shown on this board for a while. Never logged. */
  public static final class LosCmd extends Command {
    final String who, from, to; final boolean fort;
    LosCmd(String who, String from, String to, boolean fort) { this.who = who == null ? "" : who; this.from = from; this.to = to; this.fort = fort; }
    @Override protected void executeCommand() {
      if (instance == null || instance.panel == null || instance.replayingLog()) return;
      try { Board.Hex a = Board.parse(from), b = Board.parse(to); SwingUtilities.invokeLater(() -> instance.panel.board().losFrom(who, a, b)); } catch (RuntimeException e) { }
    }
    @Override protected Command myUndoCommand() { return null; }
    @Override public boolean isLoggable() { return false; }
  }
  /** A line of sight thread drawn with Cmd / Ctrl held: to the other players online (LosThread). */
  @Override public void shareLos(Board.Hex from, Board.Hex to) {
    if (from == null || to == null) return;
    try { VASSAL.build.module.ServerConnection sv = GameModule.getGameModule().getServer(); if (sv != null && sv.isConnected()) sv.sendToOthers(new LosCmd(myName(), from.toString(), to.toString(), false)); } catch (RuntimeException e) { }
  }
  public static final class GuestCmd extends Command {
    final String id;
    GuestCmd(String id) { this.id = id; }
    @Override protected void executeCommand() { if (instance != null && instance.guests.add(id)) SwingUtilities.invokeLater(instance::startWatch); }
    @Override protected Command myUndoCommand() { return null; }
    @Override public boolean isLoggable() { return false; }
  }
  /** Scenario texts carried by the game being received or loaded (TextCmd), by code. */
  final Map<String, String> carried = new HashMap<>();
  /** The text for a scenario: the one the game carries, else this module's library (none in the Guest Module). */
  // ---------------------------------------------------------------- Turn-based games held online (ServerPlay, from CCN UE)
  /** New game › By email: the game is held online once it starts (Turn-based games…; Discord notes and game channels). */
  final ccue.vassal.ServerPlay server = new ccue.vassal.ServerPlay(new ServerHost(this));   // core v0.240.0
  /** Why the last action received was refused by this computer's rules check, or null; and why the last loadState could
   *  not rebuild its history. A turn-based game reports another seat's refused move to the room (ServerPlay.flag). */
  volatile String refusedWhy, rebuildWhy;
  /** A turn-based game is being opened from its room: the seat is the room's, so no seat question follows. */
  boolean serverOpening;
  static final String MODULE_NAME = "Commands & Colors: Ancients UE";
  /** A game against Varrobot (a "here" game: never held online). */
  boolean computerGame() {
    if (game != null) return ccue.seat.SeatPlayers.choice(game.options()) != null;
    return pendingOptions != null && ccue.seat.SeatPlayers.choice(pendingOptions) != null;
  }
  /** A room's label: the scenario's code (to find its text), then the battle's name for the game lists and Discord. */
  String serviceLabel() { return scenarioName + " " + battleName(); }
  /** The scenario text for a room's label (or a bare code), or null. */
  String scenarioText(String label) { return textFor(ServerHost.code(label)); }
  /** The name opponents see: the Discord account's player name when signed in, else the Quick setup's name. */
  static String localName() {
    try { String an = ccue.vassal.AccountIdentity.get().name(); if (an != null && !an.isEmpty()) return an; } catch (RuntimeException e) { /* not yet */ }
    return shownName();
  }
  /** "0.1.279" against "0.1.280": negative when a is older. */
  static int compareVersions(String a, String b) {
    String[] x = a.split("\\."), y = b.split("\\.");
    for (int i = 0; i < Math.max(x.length, y.length); i++) {
      int p = i < x.length ? verNum(x[i]) : 0, q = i < y.length ? verNum(y[i]) : 0;
      if (p != q) return Integer.compare(p, q);
    }
    return 0;
  }
  private static int verNum(String s) { try { return Integer.parseInt(s.replaceAll("[^0-9].*$", "")); } catch (NumberFormatException e) { return 0; } }

  String textFor(String code) {
    String t = carried.get(code);
    if (t == null && code != null && code.equals(scenarioName)) t = scenarioText;
    return t != null ? t : Scenarios.text(code);
  }
  /** A battle set out and not yet started: its scenario and start options, shared so that whichever seat presses
   *  Start (the side that moves first, #30) starts the same game. Older modules ignore it. */
  public static final class SetupCmd extends Command {
    final String scenario; final Set<String> options;
    SetupCmd(String scenario, Set<String> options) { this.scenario = scenario; this.options = new TreeSet<>(options); }
    @Override protected void executeCommand() { if (instance != null) instance.setupReceived(this); }
    @Override protected Command myUndoCommand() { return null; }
  }
  public static final class ReplyCmd extends Command {
    final String id; final boolean accepted;
    ReplyCmd(String id, boolean accepted) { this.id = id; this.accepted = accepted; }
    @Override protected void executeCommand() { if (instance != null) instance.onReply(this); }
    @Override protected Command myUndoCommand() { return null; }
    @Override public boolean isLoggable() { return false; }
  }

  // ---------------------------------------------------------------- state handling

  /** The name a scenario's logs are filed under: "Akragas - 406 BC". */
  String logName() { return game == null ? scenarioName : game.scenario.name + (game.scenario.date.isEmpty() ? "" : " - " + game.scenario.date); }
  /** The battle as a room names it: the scenario's name, without its date (CCN's standard, Mark 14 Nov 2026). */
  String battleName() { return game == null ? String.valueOf(scenarioName).replaceAll("\\s+-\\s+.*$", "") : game.scenario.name; }

  /** The game's key (CCN's standard, Mark 16 Nov 2026): six hex digits of SHA-256 of its first action (the START with its
   *  options and seed), the same on every player's computer, in its log's name and in its test report. "" before the start. */
  static String gameKey(Game g) {
    String first = g == null ? null : g.firstAction();
    if (first == null || first.isEmpty()) return "";
    try {
      byte[] d = java.security.MessageDigest.getInstance("SHA-256").digest(first.getBytes(java.nio.charset.StandardCharsets.UTF_8));
      StringBuilder h = new StringBuilder(); for (int i = 0; i < 3; i++) h.append(String.format("%02x", d[i]));
      return h.toString();
    } catch (java.security.NoSuchAlgorithmException e) { return ""; }
  }
  // ---------------------------------------------------------------- Discord status

  /** The Discord asset key of this module's box art in the shared "Vassal" Discord application (Mark uploads it as "cca"). */
  static final String DISCORD_ASSET = "cca";
  /** The Vassal library project slug (unused: Get the module opens the Guest's releases page; Find a game is core's C&C
   *  Discord, v0.52.0). */
  static final String LIBRARY_PROJECT = null;
  /**
   * The player's Discord status (core v0.50.0 UeDiscordStatus; Mark, 27 Nov 2026: "shall we do a C&C Ancient one too?"):
   * "Playing Vassal", then "C&C Ancients · Issus (333 BC)" and "Solo · vs Varrobot · Turn 6 · Macedonian 3 – 2 Persian"
   * (the battle and score from the level "The game and the battle" up; the other players' names only at "Everything").
   * Set in the module's Preferences tab.
   */
  void startDiscord() {
    ccue.vassal.UeDiscordStatus.Config c = new ccue.vassal.UeDiscordStatus.Config();
    c.name = "C&C Ancients";
    c.discordAsset = DISCORD_ASSET;
    c.libraryProject = LIBRARY_PROJECT;
    c.moduleUrl = ccue.vassal.UeDiscordStatus.releasesPage("cca");   // Get the module: the Guest's releases page in cc-ue-issues (core v0.52.0; Mark, 27 Nov 2026)
    c.prefsTab = SYSTEM_TAB;
    c.strings = I18n::t;
    c.game = new ccue.vassal.UeDiscordStatus.Game() {
      boolean inBattle() { return game != null && panel != null && panel.isShowing(); }
      @Override public String scenario() {
        if (!inBattle()) return null;
        Scenario sc = game.scenario;
        String name = sc == null || sc.name == null || sc.name.isEmpty() ? scenarioName : sc.name;
        String date = sc == null || sc.date == null ? "" : sc.date.trim();
        return name == null ? null : !date.isEmpty() && !name.contains(date) ? name + " (" + date + ")" : name;
      }
      @Override public String progress() {
        if (!inBattle()) return null;
        Game g = game;
        String turn = I18n.t("ui.discord.turn", g.turnLabel());
        String score = I18n.t("ui.discord.score", I18n.side(g, Side.TOP), g.banners(Side.TOP), g.banners(Side.BOTTOM), I18n.side(g, Side.BOTTOM));
        return turn + " · " + score;
      }
      @Override public String bot() { return inBattle() && ccue.seat.SeatPlayers.choice(game.options()) != null ? BOT_NAME : null; }
      @Override public boolean reviewing() { return replayingLog(); }
      // the battle's own box (core v0.51.0; Mark, 27 Nov 2026): Boxes.forBattle, named on hover
      @Override public String picture() { if (!inBattle()) return null; String k = ccaue.ui.Boxes.discordKey(ccaue.ui.Boxes.forBattle(game.scenario, game.board.isEpic())); return k.equals(DISCORD_ASSET) ? null : k; }
      @Override public String pictureText() { return inBattle() ? ccaue.ui.Boxes.forBattle(game.scenario, game.board.isEpic()).title() : null; }
    };
    ccue.vassal.UeDiscordStatus.start(c);
  }

  /** The computer opponent's name (Mark, 20 Nov 2026: "make sure the bot is referred to as VarRobot"; 22 Nov 2026: "Varrobot", lower case b deliberate). */
  static final String BOT_NAME = "Varrobot";
  /** Varrobot's badge beside its side's label on the army bar (as CCN's Bernabotte; the gap list of 29 Dec 2026). */
  @Override public java.awt.image.BufferedImage avatar(Side s) {
    if (game == null || s == null) return null;
    ccue.seat.SeatPlayers.Choice c = ccue.seat.SeatPlayers.choice(game.options());
    return c != null && s.name().equals(c.side) ? ccaue.ui.BotBadge.get() : null;
  }
  /** A side's player as the log's name gives it: the computer as Varrobot, else the player who took the side (the roster, or
   *  the seat record the game started with), or "Open". */
  String logPlayer(Side s) {
    if (game == null) return "Open";
    ccue.seat.SeatPlayers.Choice c = ccue.seat.SeatPlayers.choice(game.options());
    if (c != null && s.name().equals(c.side)) return BOT_NAME;
    String n = playerName(s);
    if (n == null || n.trim().isEmpty()) for (String o : game.options()) if (o.startsWith("BY:" + s.name() + ":")) { String[] f = o.split(":", 4); if (f.length == 4) n = f[3]; }
    return n == null || n.trim().isEmpty() ? "Open" : n;
  }

  void loadState(String scen, List<String> history) {
    if (!versionOk()) return;   // #47: a game this module is too old for
    rebuildWhy = null;
    showQueue.clear();   // the whole game comes with the state: steps still waiting are in it or replaced
    replayLive = null;   // the whole state comes again
    String text = textFor(scen);
    if (text == null) { GameModule.getGameModule().warn(I18n.t(Edition.GUEST ? "ui.guest.noText" : "ui.module.unknownScenario", scen)); return; }
    boolean another = false;
    try {
      Game ng = Game.replay(Scenario.parse(text), history);
      if (Edition.GUEST && ccue.seat.SeatPlayers.choice(ng.options()) != null) {   // core standard "The Guest Module" (5): no computer player
        GameModule.getGameModule().warn(I18n.t("ui.guest.computerGame")); return;
      }
      another = game == null || !scen.equals(scenarioName) || (game.historySize() > 0 && !history.isEmpty() && !history.get(0).equals(game.encodedHistory().get(0)));
      if (!another && !replayingLog()) {   // an undo (here or at another seat): its steps leave the VASSAL log, kept beside it (as CCN UE; Issus game 6)
        List<String> h = game.encodedHistory();
        if (history.size() < h.size() && h.subList(0, history.size()).equals(history)) AutoLog.undone(history.size(), new ArrayList<>(h.subList(history.size(), h.size())));
      }
      if (another) { seatNames.clear(); seatClash = null; }   // another game: its own record follows, if it has one
      game = ng;
      scenarioName = scen; scenarioText = text;
      check.truncate(game.historySize()); recordPrint();
      afterSync(history);
      if (game.historySize() > 0) pendingOptions = null;   // started (perhaps by another seat): nothing left to start
      if (computer != null) computer.cancel();   // a choice being made for the old state is dropped
    } catch (RuntimeException ex) {
      rebuildWhy = I18n.err(game, ex);
      GameModule.getGameModule().warn(I18n.t("ui.module.rebuildFailed", rebuildWhy));
      return;
    }
    final boolean opened = another && !serverOpening;   // a turn-based game's seat is its room's: no seat question
    if (game.firstAction() != null) {
      ccue.results.GameTimes.game(game.firstAction());
      // a save or log opened to play on: a new session from the next move here (the days between turns are not play)
      if (opened && !replayingLog() && Lobby.others().isEmpty()) ccue.results.GameTimes.resumed(game.firstAction(), game.historySize());
    }
    SwingUtilities.invokeLater(() -> {
      showGame(); if (game != null && game.historySize() > 0) { AutoLog.begin(logName()); AutoLog.flushSoon(); }
      if (seatOffer) { seatOffer = false; SwingUtilities.invokeLater(() -> { if (liveTable() == null && !checkSeatOnJoin()) changeSide(); restoreVassalSidePrompt(); }); }   // at a Table: its window seats him   // joined a game: take a seat
      else if (watchNext) { watchNext = false; claimSide(ScenarioBrowser.OBSERVER); restoreVassalSidePrompt(); }               // or look on
      else if (opened && game != null && game.historySize() > 0) seatOwnerSoon();   // a game opened here: whose seat is it?
    });
  }

  // ---------------------------------------------------------------- steps shown in turn (cause before effect)
  /**
   * Steps from the other player and from a log being stepped through, waiting their turn: each is applied only once the
   * board has taken in and shown the one before (its dice landed, hits fallen, moves made, sounds heard). Applied on
   * arrival, a step replaced the dice of the one still being shown, and several at once showed their hits and moves
   * before their dice (Mark: "a viewer always sees a cause before its effect"; CCN UE 14 Dec 2026). The rules are core's
   * ccue.show.StepQueue (v0.96.0) with this board's gate, ccaue.ui.ShowSteps. On the event thread.
   */
  final ccue.show.StepQueue<ActionCmd> showQueue = ccaue.ui.ShowSteps.queue(
      () -> panel == null || game == null || panel.board().caughtUp(),
      () -> panel != null && game != null && (panel.board().animating() || ccaue.ui.Sounds.pending()),
      c -> { if (game != null) applyReceived(c); }, System::currentTimeMillis);
  /** Steps are waiting their turn (the board counts as busy meanwhile: BoardCanvas.stepsWaiting). */
  boolean stepsWaiting() { return showQueue.waiting(); }
  /** Every step waiting applied now, in order (before a save, an undo, this player's own step, a fingerprint check). */
  void showAll() { showQueue.flush(); }
  /** Runs {@code r} once no received step waits its turn (at once if none; all applied after a minute at most). */
  void afterShowQueue(Runnable r) {
    if (!showQueue.waiting()) { r.run(); return; }
    long t0 = System.currentTimeMillis();
    javax.swing.Timer t = new javax.swing.Timer(100, null);
    t.addActionListener(e -> {
      if (showQueue.waiting() && System.currentTimeMillis() - t0 < 60000) return;
      ((javax.swing.Timer) e.getSource()).stop(); showAll(); r.run();
    });
    t.start();
  }

  void receive(ActionCmd c) {
    refusedWhy = null;
    if (refusedGame) return;
    if (game == null) { GameModule.getGameModule().warn(I18n.t("ui.module.actionBeforeSetup")); return; }
    if (panel != null && SwingUtilities.isEventDispatchThread() && ViewOptions.on(ViewOptions.Opt.ANIMATION) && !GraphicsEnvironment.isHeadless()) { showQueue.offer(c); return; }
    showAll();
    applyReceived(c);
  }
  /** One step from the other player or a log, applied here. */
  void applyReceived(ActionCmd c) {
    refusedWhy = null;
    if (refusedGame || game == null) return;
    replayCatchUp();   // stepped back through the log: VASSAL's next step goes on from where the log is
    if (testDrop > 0 && game.historySize() + 1 == testDrop) { testDrop = 0; return; }   // test: a message lost on the way (#51)
    try {
      Action a = Action.decode(c.action);
      try { game.applyRecorded(a); }
      catch (RuntimeException ex) {   // the same step sent twice (two seats, or sent again): already taken, so dropped quietly (Issus, 21 Nov 2026)
        if (GameFilm.repeatsRecent(game.encodedHistory(), c.action)) { SwingUtilities.invokeLater(() -> { if (panel != null) panel.refresh(); }); return; }
        throw ex;
      }
      timelineAction(false);
      checkSecured(a, c.side);
      noticeUnanswered(a);
      recordPrint();
    } catch (RuntimeException ex) {
      receiveFailed = I18n.err(game, ex); refusedWhy = receiveFailed;   // judged when the sender's fingerprints arrive (#51): crossed, lost, or an older module here
      final String why = receiveFailed;   // no fingerprints within 4 s (a sender without them): out of step, with Get the game (#50)
      javax.swing.Timer t = new javax.swing.Timer(4000, e -> { if (why.equals(receiveFailed)) { receiveFailed = null; outOfStep(why); } });
      t.setRepeats(false); t.start();
    }
    SwingUtilities.invokeLater(() -> { if (panel != null) panel.refresh(); AutoLog.flushSoon(); ccue.vassal.UeDiscordStatus.changed(); });
  }

  /** Options chosen in the browser for a game set out and not yet started. */
  Set<String> pendingOptions;
  @Override public Set<String> setOutOptions() { return pendingOptions; }
  /** Setting out and starting (the Setup class, left out of the Guest Module, #20): found by name; null in the Guest. */
  interface SetupHook { void startNew(String code, Set<String> options); void startGame(); void whereNext(String where); void saveForEmail(); }
  final SetupHook setup = findSetup();
  SetupHook findSetup() {
    try { return (SetupHook) Class.forName("ccaue.vassal.Setup").getDeclaredConstructor(CCAUEModule.class).newInstance(this); }
    catch (ReflectiveOperationException | LinkageError | ClassCastException e) { return null; }
  }
  void startNew(String code, Set<String> options) { if (setup != null) setup.startNew(code, options); }
  /** Players already at the table get the battle as set out, with its options (#30). */
  void shareSetup() {
    GameModule gm = GameModule.getGameModule();
    if (game == null || pendingOptions == null || gm.getServer() == null || !gm.getServer().isConnected()) return;
    gm.getServer().sendToOthers(state(game.encodedHistory()).append(new SetupCmd(scenarioName, pendingOptions)));
  }
  void setupReceived(SetupCmd u) {
    if (game == null || game.historySize() > 0 || !u.scenario.equals(scenarioName)) return;
    pendingOptions = new TreeSet<>(u.options);
    SwingUtilities.invokeLater(() -> { if (panel != null) panel.refresh(); });
  }
  /** Seated players (the roster), for the start rule. */
  List<Starter.Seat> seated() {
    List<Starter.Seat> l = new ArrayList<>(); PlayerRoster pr = roster();
    if (pr != null) for (PlayerRoster.PlayerInfo pi : pr.getPlayers()) {
      Side s = sideOfRoster(pi.getSide()); if (s == null) continue;
      l.add(new Starter.Seat(s, ScenarioBrowser.seatOf(toChoice(pi.getSide())), pi.playerId, pi.playerName, !isGuest(pi)));
    }
    return l;
  }
  /** A Guest Module at that seat (#20 will tell the others; until then every seat has the full module). */
  boolean isGuest(PlayerRoster.PlayerInfo pi) { return guests.contains(pi.playerId) || Edition.GUEST && pi.playerId.equals(GameModule.getUserId()); }
  /** Players at the table who use the Guest Module: each Guest Module says so every few seconds (GuestCmd, not logged). */
  final Set<String> guests = Collections.synchronizedSet(new HashSet<>());
  void announceGuest() {
    GameModule gm = GameModule.getGameModule();
    if (gm.getServer() == null || !gm.getServer().isConnected() || game == null || game.historySize() > 0) return;
    gm.getServer().sendToOthers(new GuestCmd(GameModule.getUserId()));
  }
  /** The seat that presses Start now, or null if no seat has a full module. */
  Starter.Seat starter() { return game == null ? null : Starter.pick(game.scenario.first, seated()); }
  private String startSeen;
  /** While a battle is set out and not started, redraw the prompt when who may press Start changes (a seat taken). */
  void startWatch() {
    if (game == null || game.historySize() > 0 || panel == null) { startSeen = null; return; }
    String now = mayStart() + "|" + startHint() + "|" + (pendingOptions != null);
    if (!now.equals(startSeen)) { startSeen = now; panel.refresh(); }
  }
  @Override public boolean isGuest() { return Edition.GUEST; }
  @Override public boolean mayStart() {
    if (game == null || observer() || Edition.GUEST) return false;
    ccue.table.TableHost th = liveTable();
    if (th != null && !th.record().started) return false;   // the Table's Start comes first (every army a CiC, everyone Ready)
    if (mySide() == null) return true;   // solo and hot-seat: this module presses Start, as before
    Starter.Seat s = starter();
    return s != null && s.id.equals(GameModule.getUserId());
  }
  @Override public String startHint() {
    if (game == null || mayStart()) return null;
    ccue.table.TableHost th = liveTable();
    if (th != null && !th.record().started) return I18n.t("ui.table.startAtTable");
    Starter.Seat s = starter();
    if (s == null) return I18n.t("ui.panel.startNobody");
    String army = ScenarioBrowser.army(game.scenario, s.side);
    boolean team = tablePlayers() > 2;
    return team ? I18n.t("ui.panel.startBySeat", s.name, army, ScenarioBrowser.seatName(game.scenario, s.side, s.pos, tablePlayers())) : I18n.t("ui.panel.startBy", s.name, army);
  }
  @Override public boolean toursOff() { return Tours.off(); }
  @Override public void setToursOff(boolean off) { Tours.setOff(off); }
  @Override public boolean tourWanted() { return !Edition.GUEST && scenarioName != null && Tours.wanted(scenarioName); }
  /** "Start game" on the set-out battlefield or at the end of the tour (the full module only). */
  @Override public void startGame() {
    if (game == null || game.historySize() > 0) return;
    if (setup == null) { panelFlash(I18n.t("ui.guest.cannotStart")); return; }   // #20: only a full module starts a game
    setup.startGame();
  }
  boolean startManual;
  void startWith(Action start) {
    if (start.args.contains(HiddenHands.OPTION)) {   // hidden hands: the opening deal from the service
      try { game.applyRecorded(start); }
      catch (HiddenHands.Need n) {
        String gid = null; for (String o : start.args) if (o.startsWith("DICE:")) gid = o.substring(5);
        hidden.resolve(game, gid, start, n, () -> { try { startWith(start); } catch (IllegalArgumentException ex) { panelFlash(I18n.err(game, ex)); } }, ex -> panelFlash(I18n.t("ui.hidden.serviceDown", String.valueOf(ex.getMessage()))));
        return;
      }
    } else game.applyRecorded(start);
    afterStart();
  }
  // ---------------------------------------------------------------- results recording (cc-ue-core docs/results.md)
  /** The next log to begin is for a game started on this computer (its START was made here), not a loaded one. */
  boolean startedHere;
  /** A log file has begun: the timeline starts (a new game here) or resumes (a game loaded or received), with the seats. */
  /** The game's scenario into Recently played once it has started here (new, online, against the bot, or a saved game or
   *  log opened to play on; not a log replayed to watch), once a game (core RecentlyPlayed, v0.262.0). */
  private String recentKey;
  void noteRecent() {
    try {
      if (game == null || game.historySize() == 0 || replayingLog() || ScenarioBrowser.recent == null) return;
      String k = game.scenario.code + "|" + gameKey(game);
      if (k.equals(recentKey)) return;
      recentKey = k; ScenarioBrowser.recent.played(game.scenario.code);
    } catch (RuntimeException e) { e.printStackTrace(); }
  }
  void timelineBegan() {
    ccaue.results.TimelineRecorder r = AutoLog.recorder; if (r == null || game == null) return;
    if (startedHere && game.historySize() == 1) r.action(0, true); else r.resume(game.historySize());
    startedHere = false;
    recordSeats();
  }
  /** After an action was applied here: made on this computer (local) or received. */
  void timelineAction(boolean local) {
    noteRecent();
    tableTurn();
    timesNow(!local);
    ccaue.results.TimelineRecorder r = AutoLog.recorder; if (r == null || game == null) return;
    r.action(game.historySize() - 1, local);
  }
  /** The seats this computer's player holds from now on ("*" for a whole side). */
  void recordSeats() {
    ccaue.results.TimelineRecorder r = AutoLog.recorder; if (r == null || game == null || observer()) return;
    int n = Seats.players(game);
    for (Side s : Side.values()) {
      if (!canAct(s)) continue;
      String held = seats(s);
      r.seats(game.historySize(), s.name(), n <= 2 || held.equals(Seats.ALL) ? "*" : held);
    }
  }
  void afterStart() {
    startedHere = true;
    if (startManual) { startManual = false; SwingUtilities.invokeLater(() -> {
      if (commandsAny() && !game.allManual()) try { requestOverride(new Action(Action.Type.OVERRIDE, "MANUAL", "ALL", "1", I18n.t("ui.manual.startedIn"))); } catch (IllegalArgumentException e) { }   // the whole table (0.1.92)
      if (panel != null) panel.refresh();
    }); }
    Tours.played(scenarioName);
    ccue.results.GameTimes.game(game.firstAction()); timesNow(false);   // timed from START
    sendAndLogEach(state(game.encodedHistory()));   // the opening deal travels with it
    showGame();
    String ln = logName();
    SwingUtilities.invokeLater(() -> AutoLog.begin(ln));   // every game is logged (Documents/C&C Ultimate Edition for Vassal/Ancients)
    if (emailNext) { emailNext = false; SwingUtilities.invokeLater(this::saveForEmail); }
    server.afterStart();   // New game › By email: held online from here (or, against Varrobot, saved as before)
  }

  // ---------------------------------------------------------------- starting up (ccnapoleonics-ue #352; built first in CCA)
  /** The chooser comes up at once (New game) instead of the front page. */
  boolean newGameNow;
  /** Joined a game online: offer a seat once its state has arrived. */
  boolean seatOffer;
  /** By email: save the first turn once the game has started. */
  boolean emailNext;
  /** Joined to watch: an observer once the game's state has arrived. */
  boolean watchNext;
  /** VASSAL asks a player joining a game for a side, offering the roster's bare names ("Top", "Bottom"); the module
   *  offers the seat itself instead, with the armies' names (changeSide), so VASSAL's question is skipped. */
  void skipVassalSidePrompt() {
    PlayerRoster pr = roster();
    if (pr == null || sideStepOut) return;
    try { GameModule.getGameModule().getGameState().removeGameSetupStep(pr); sideStepOut = true; }   // VASSAL's "which side?" step, until the seat is taken
    catch (RuntimeException | LinkageError e) { /* VASSAL asks as usual */ }
  }
  boolean sideStepOut;
  /** VASSAL's side step goes back once the seat is taken (other ways of joining ask as usual). */
  void restoreVassalSidePrompt() {
    PlayerRoster pr = roster();
    if (pr == null || !sideStepOut) return;
    sideStepOut = false;
    try { GameModule.getGameModule().getGameState().addGameSetupStep(pr); } catch (RuntimeException | LinkageError e) { }
  }
  public JPanel frontCard;
  /** The game's page at GMT ("Buy the game"; Mark, 15 Nov 2026). */
  static final String GMT_URL = "https://www.gmtgames.com/p-1250-commands-colors-ancients.aspx";
  /** The Guest Module's front page (#20): the same About page as the full module's, with Browse scenarios (no New game). */
  void showGuestFront() { showFrontCard(); if (!guestWelcomeShown) { guestWelcomeShown = true; SwingUtilities.invokeLater(this::showGuestWelcome); } }
  boolean guestWelcomeShown;
  static java.util.function.BiFunction<String, Object[], String> words() { return (k, a) -> I18n.has(k) ? I18n.t(k, a) : null; }
  /**
   * The Guest welcome (core GuestIntro v0.75.0; Mark, 3 Dec 2026: "an intro to the module for the guest users. fire it
   * every time with an option to skip and simple choices as to how they want to see their game (two or three buttons at
   * the most)"; "a 'Get you up and running' tour ... assume transferring from Vassal v4/5"). Each time the module opens,
   * over the Start Screen; Help › Welcome to the Guest edition… again. The looks show a Roman heavy infantry unit in
   * each: its block, its figures, and the v4 counter (the block with its block icons and code).
   */
  void showGuestWelcome() {
    ccue.ui.GuestIntro.Spec s = new ccue.ui.GuestIntro.Spec();
    s.words = words(); s.privacy = k -> I18n.t(k);
    s.game = "Commands & Colors: Ancients"; s.version = VERSION; s.picture = aboutPicture();
    java.awt.image.BufferedImage block = ccaue.ui.Art.get("rom_inf_hv.png"), fig = ccaue.ui.Art.get("fig_rom_inf_hv.png");
    s.look(ccue.setup.Profile.Units.BLOCKS, block).look(ccue.setup.Profile.Units.FIGURES, fig).look(ccue.setup.Profile.Units.LABELS, v4Counter(block, "HI", new Color(0x8c8c8c)));
    s.current = ccaue.ui.ViewOptions.raw(ccaue.ui.ViewOptions.Opt.FIGURES) ? ccue.setup.Profile.Units.FIGURES : ccaue.ui.ViewOptions.raw(ccaue.ui.ViewOptions.Opt.V4_COUNTERS) ? ccue.setup.Profile.Units.LABELS : ccue.setup.Profile.Units.BLOCKS;
    s.choose = u -> {   // the look only (as the Quick setup's Units answer, CcaQuickSetup.apply)
      ccaue.ui.ViewOptions.set(ccaue.ui.ViewOptions.Opt.FIGURES, u == ccue.setup.Profile.Units.FIGURES);
      ccaue.ui.ViewOptions.set(ccaue.ui.ViewOptions.Opt.V4_COUNTERS, u == ccue.setup.Profile.Units.LABELS);
      if (u != ccue.setup.Profile.Units.BLOCKS) { ccaue.ui.ViewOptions.set(ccaue.ui.ViewOptions.Opt.SINGLE_NUMBER, false); ccaue.ui.ViewOptions.set(ccaue.ui.ViewOptions.Opt.SINGLE_ICONS, false); }
    };
    s.words = (k, a) -> "intro.look.where".equals(k) ? I18n.t("ui.panel.more") + " › " + I18n.t("ui.panel.displayOptions") : I18n.has(k) ? I18n.t(k, a) : null;
    s.parts.addAll(ccue.ui.GuestIntro.standardWindow(s, I18n.has("intro.buttons") ? I18n.t("intro.buttons") : "Back and Reset (take back an action, or the phase), Player Aids (also Esc), Battle notes (the scenario's special rules) and More… (display options, comments, the battlefield turned, conceding)"));
    s.tips.addAll(ccue.ui.GuestIntro.standardTips(s, true));
    ccue.ui.GuestIntro.show(GameModule.getGameModule().getPlayerWindow(), s);
  }
  /** A v4 counter as the board draws it (BoardCanvas.paintV4): the block's picture, a row of block icons in the army's
   *  colour and the unit's code above. For the welcome's Labels button. */
  static java.awt.image.BufferedImage v4Counter(java.awt.image.BufferedImage block, String code, Color ac) {
    if (block == null) return null;
    int w = 150, h = 170;
    java.awt.image.BufferedImage out = new java.awt.image.BufferedImage(w, h, java.awt.image.BufferedImage.TYPE_INT_ARGB);
    Graphics2D g = out.createGraphics();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    int iw = 120, ih = 120, ix = (w - iw) / 2, iy = 26;
    g.drawImage(block, ix, iy, iw, ih, null);
    int k = 4; double sq = 17, gap = 4, d = 4, row = k * sq + (k - 1) * gap, x0 = w / 2.0 - row / 2, y0 = iy + ih - sq - d - 6;
    for (int i = 0; i < k; i++) {
      double x = x0 + i * (sq + gap);
      java.awt.geom.Path2D side = new java.awt.geom.Path2D.Double(); side.moveTo(x + sq, y0); side.lineTo(x + sq + d, y0 - d); side.lineTo(x + sq + d, y0 + sq - d); side.lineTo(x + sq, y0 + sq); side.closePath();
      java.awt.geom.Path2D top = new java.awt.geom.Path2D.Double(); top.moveTo(x, y0); top.lineTo(x + d, y0 - d); top.lineTo(x + sq + d, y0 - d); top.lineTo(x + sq, y0); top.closePath();
      g.setColor(ac.darker()); g.fill(side); g.setColor(ac.brighter()); g.fill(top);
      g.setColor(ac); g.fill(new java.awt.geom.Rectangle2D.Double(x, y0, sq, sq));
      g.setColor(Color.WHITE); g.draw(new java.awt.geom.Rectangle2D.Double(x, y0, sq, sq));
    }
    g.setFont(new Font("SansSerif", Font.BOLD, 16)); FontMetrics fm = g.getFontMetrics();
    double tw = fm.stringWidth(code) + 12, th = 21, tx = w / 2.0 - tw / 2, ty = 2;
    g.setColor(new Color(255, 255, 255, 235)); g.fill(new java.awt.geom.RoundRectangle2D.Double(tx, ty, tw, th, 8, 8));
    g.setColor(ac.darker()); g.draw(new java.awt.geom.RoundRectangle2D.Double(tx, ty, tw, th, 8, 8));
    g.setColor(new Color(0x2a1d0a)); g.drawString(code, (float) (tx + 6), (float) (ty + th - 5));
    g.dispose();
    return out;
  }
  void guestJoin() { Lobby.showJoin(holder, watch -> { skipVassalSidePrompt(); if (watch) watchNext = true; else seatOffer = true; }); }
  void guestOpen() { Lobby.showOpen(holder, AutoLog.folder("x").getParentFile()); }
  /** The front page: core's About page in the module's window (the "Starting up" and "The About page" standards). */
  void showFront() {
    TestReports.startUp();   // a game Vassal closed under last time: its report offered (once a session)
    if (Edition.GUEST) { showGuestFront(); return; }
    showFrontCard();
  }
  /** New game: the scenario chooser (a fresh game when one is open). */
  void newGame() {
    if (Edition.GUEST) { if (game == null) showStart(); else panelFlash(I18n.t("ui.guest.cannotStart")); return; }
    if (game == null && GameModule.getGameModule().getGameState().isGameStarted()) { showStart(); return; }
    newGameNow = true; GameModule.getGameModule().getGameState().setup(true);
    SwingUtilities.invokeLater(() -> { if (newGameNow && game == null) { newGameNow = false; showStart(); } });
  }
  /** Learn: the How-to-play video, the rules FAQ and the player aids. */
  void learn() {
    // the Tutorial first (Mark, 22 Nov 2026: "I'm not seeing one under the Learn button")
    Object[] opts = { I18n.t("ui.front.tutorial"), I18n.t("ui.front.video"), I18n.t("ui.front.faq"), I18n.t("ui.panel.playerAids"), I18n.t("ui.module.close") };
    int k = JOptionPane.showOptionDialog(holder, "<html><body style='width:360px'>" + I18n.t("ui.front.learnText") + "</body></html>", I18n.t("ui.front.learn"),
        JOptionPane.DEFAULT_OPTION, JOptionPane.PLAIN_MESSAGE, null, opts, opts[0]);
    if (k == 0) showTutorial();
    else if (k == 1) VASSAL.tools.BrowserSupport.openURL(HOW_TO_PLAY_URL);
    else if (k == 2) VASSAL.tools.BrowserSupport.openURL("https://www.commandsandcolors.net/ancients/the-game/main/faqs.html");
    else if (k == 3) PlayerAids.show(GameModule.getGameModule().getPlayerWindow());
  }
  /** The lessons finished on this computer (a hidden preference: the ticks on the course list). */
  VASSAL.configure.StringConfigurer lessonsDonePref;
  /** The Tutorial (as CCN UE's; Mark, 21 Nov 2026): the rule book's lessons and the reference sections, in the full module
   *  and the Guest alike (a lesson is no game: Guest Module rules, #20). */
  void showTutorial() { showTutorial(null); }
  /** A module-course step's "open:": the Start Screen ("front") or the scenario browser ("browser", or "browser.reset" for
   *  a fresh one with no search or filter), when no game is on (a game is never closed for a lesson). */
  void coachOpen(String what) {
    if (game != null || what == null) return;
    switch (what) {
      case "front": showFront(); break;
      case "browser": if (browser == null || !browser.isShowing()) showStart(); break;
      case "browser.reset": showStart(); break;
      default:
    }
  }
  /** The Tutorial; with lessons (Start here's step 1) the first of them not yet done starts at once, and finishing them
   *  brings Start here back with the step ticked. */
  void showTutorial(java.util.List<String> startAmong) {
    Set<String> done = lessonsDone();
    ccaue.ui.LessonWindow.opener = this::coachOpen;
    ccaue.ui.LessonWindow.showCourses(GameModule.getGameModule().getPlayerWindow(), done, id -> {
      done.add(id); if (lessonsDonePref != null) lessonsDonePref.setValue(String.join(",", done));
      if (startAmong != null && done.containsAll(startAmong) && startAmong.contains(id) && offerFirstBattle()) SwingUtilities.invokeLater(this::showFirstBattle);
    }, startAmong);
  }
  /** The How-to-play video; until the videos are published, the game's page on commandsandcolors.net. */
  static final String HOW_TO_PLAY_URL = "https://www.commandsandcolors.net/ancients";
  /** After the battle is set out: online, host it in one step; by email, start it and save the first turn. */
  void whereNext(String where) { if (setup != null) setup.whereNext(where); }
  /** The waiting room's list: each player in the game and the seat he has taken. */
  String seatsText() {
    StringBuilder sb = new StringBuilder();
    PlayerRoster pr = roster();
    if (pr != null) for (PlayerRoster.PlayerInfo pi : pr.getPlayers()) {
      String c = toChoice(pi.getSide());
      sb.append("• ").append(Lobby.esc(pi.playerName)).append(": ").append(Lobby.esc(ScenarioBrowser.sideText(c, game == null ? null : game.scenario))).append("<br>");
    }
    return sb.length() == 0 ? I18n.t("ui.lobby.nobody") : sb.toString();
  }
  void saveForEmail() { if (setup != null) setup.saveForEmail(); }

  // ---------------------------------------------------------------- UI

  void show(String card) {
    SwingUtilities.invokeLater(ccue.vassal.UeDiscordStatus::changed);   // the Start Screen, the browser or the battle: the Discord status follows
    ((CardLayout) holder.getLayout()).show(holder, card); holder.revalidate(); holder.repaint();
    PreGameBar.card(GameModule.getGameModule().getToolBar(), card);   // no toolbar, Vassal buttons or chat off the battlefield (as CCN UE)
    if (!"game".equals(card)) SwingUtilities.invokeLater(() -> fitWindow(card));   // the window fits the page (launch fit, as CCN UE)
    if (!"front".equals(card)) { JRootPane r = SwingUtilities.getRootPane(holder); if (r != null) r.setDefaultButton(null); }   // Enter belongs to the Start Screen only there
  }

  public ScenarioBrowser browser;
  void showStart() {
    if (Edition.LITE || Edition.GUEST && game != null) { showGuestFront(); return; }   // #20 (the Guest has no browser): browsing is for the start page, not over a game
    if (startCard != null) holder.remove(startCard);
    startCard = new JPanel(new GridBagLayout());
    startCard.setBackground(new Color(0x2b2a33));
    ScenarioBrowser[] ref = new ScenarioBrowser[1];
    ScenarioBrowser b = new ScenarioBrowser(Scenarios.all().values(), currentChoice(), takenChoices(), VERSION,
        (code, side) -> {
          if (!ownsBoxesFor(code, ref[0], ref[0]::pressStart)) return;   // GMT's requirement: the battle's boxes (as CCN UE)
          claimSide(side, false); startNew(code, ref[0].chosenOptions()); whereNext(ref[0].where()); });
    ref[0] = b; browser = b;
    if (Edition.GUEST) b.browseOnly(this::showGuestFront);   // Browse scenarios (Mark, 14 Nov 2026): read, never start
    GridBagConstraints bc = new GridBagConstraints(); bc.gridy = 0; bc.anchor = GridBagConstraints.WEST; bc.insets = new Insets(8, 10, 0, 10);
    startCard.add(backToFront(), bc);   // ‹ Start Screen (core standards, "The Start Screen and About")
    GridBagConstraints gc = new GridBagConstraints(); gc.gridy = 1; gc.fill = GridBagConstraints.BOTH; gc.weightx = gc.weighty = 1; gc.insets = new Insets(6, 10, 10, 10);
    Dimension nat = b.getPreferredSize();   // what its layout needs, at least 960 x 640 (the window fits it, within the screen)
    b.setPreferredSize(new Dimension(Math.max(960, nat.width), Math.max(640, nat.height)));
    startCard.add(b, gc);
    holder.add(startCard, "start");
    show("start");
  }
  /**
   * The window fits the page it shows (launch fit, Mark 9 Dec 2026: "when a module launches it should display it's
   * window at the lesser of max screen bound (height or width) and 'to fit' the contents of the panel being displayed";
   * from CCN UE): the Start Screen and the browser get the room they ask for, no more than the screen's usable area, the
   * window centred on its screen. At launch this is the size; later the window only grows to fit a page (it never
   * shrinks what the player made bigger). The battlefield asks for the whole screen (maximised once).
   */
  void fitWindow(String card) {
    JFrame w = GameModule.getGameModule().getPlayerWindow();
    if (w == null || !w.isShowing() || GraphicsEnvironment.isHeadless()) return;
    if ((w.getExtendedState() & Frame.MAXIMIZED_BOTH) != 0 && (launchFitted || windowSized)) return;
    Component page = null;
    for (Component c : holder.getComponents()) if (c.isVisible()) page = c;
    if (page == null || holder.getWidth() <= 0) return;
    Dimension want = page.getPreferredSize(), now = w.getSize();
    want = new Dimension(Math.max(want.width, 1024), Math.max(want.height, 720));   // never a cramped window: room for the browser's map and the Start Screen's pictures
    int ww = now.width - holder.getWidth() + want.width, wh = now.height - holder.getHeight() + want.height;
    GraphicsConfiguration gc = w.getGraphicsConfiguration();
    Rectangle scr = gc.getBounds(); Insets si = Toolkit.getDefaultToolkit().getScreenInsets(gc);
    Rectangle use = new Rectangle(scr.x + si.left, scr.y + si.top, scr.width - si.left - si.right, scr.height - si.top - si.bottom);
    ww = Math.min(ww, use.width); wh = Math.min(wh, use.height);
    if (launchFitted) { ww = Math.max(ww, now.width); wh = Math.max(wh, now.height); if (ww == now.width && wh == now.height) return; }
    launchFitted = true;
    if ((w.getExtendedState() & Frame.MAXIMIZED_BOTH) != 0) w.setExtendedState(Frame.NORMAL);
    w.setBounds(use.x + (use.width - ww) / 2, use.y + (use.height - wh) / 2, ww, wh);
    w.validate();
  }
  boolean launchFitted;
  void maximiseOnce() {
    if (windowSized) return;
    windowSized = true;
    JFrame w = GameModule.getGameModule().getPlayerWindow();
    if ((w.getExtendedState() & Frame.MAXIMIZED_BOTH) == 0) w.setExtendedState(w.getExtendedState() | Frame.MAXIMIZED_BOTH);
  }
  boolean windowSized;

  // ---------------------------------------------------------------- sides (VASSAL player roster)

  PlayerRoster roster() { List<PlayerRoster> l = GameModule.getGameModule().getComponentsOf(PlayerRoster.class); return l.isEmpty() ? null : l.get(0); }
  /** Roster sides: "Top" / "Bottom" (an army, or its Overall Commander in team play) and the Field General seats
   *  "Top Left", "Top Center", "Top Right", "Top Left+Right" (and Bottom...), the same strings as the side choices. */
  static String toRoster(String choice) {
    if (choice.startsWith(ScenarioBrowser.TOP) || choice.startsWith(ScenarioBrowser.BOTTOM)) return choice;
    switch (choice) { case ScenarioBrowser.SOLO: return PlayerRoster.SOLO; default: return PlayerRoster.OBSERVER; }
  }
  static String toChoice(String rosterSide) {
    if (rosterSide == null) return null;
    for (String b : new String[] { ROSTER_TOP, ROSTER_BOTTOM }) for (char p : ScenarioBrowser.SEAT_POS.toCharArray()) {
      String c = ScenarioBrowser.seatChoice(b, p); if (rosterSide.equalsIgnoreCase(c)) return c;
    }
    if (rosterSide.equals(PlayerRoster.OBSERVER)) return ScenarioBrowser.OBSERVER;
    return ScenarioBrowser.SOLO;
  }
  String currentChoice() { return toChoice(PlayerRoster.getMySide()); }
  Set<String> takenChoices() {
    Set<String> t = new HashSet<>(); PlayerRoster pr = roster(); if (pr == null) return t;
    String me = GameModule.getUserId();
    for (PlayerRoster.PlayerInfo pi : pr.getPlayers()) if (!me.equals(pi.playerId) && pi.getSide() != null) {
      String c = toChoice(pi.getSide()); if (c.startsWith(ScenarioBrowser.TOP) || c.startsWith(ScenarioBrowser.BOTTOM)) t.add(c);
    }
    return t;
  }
  /** A seat (an army or a Field General's) rather than Solo or Observer. */
  static boolean isSeat(String choice) { return choice != null && (choice.startsWith(ScenarioBrowser.TOP) || choice.startsWith(ScenarioBrowser.BOTTOM)); }
  /** The player at the table who holds {@code choice}, other than this one, or null. */
  String holderOf(String choice) {
    PlayerRoster pr = roster(); if (pr == null) return null;
    String me = GameModule.getUserId(); Set<String> here = playersHere();
    for (PlayerRoster.PlayerInfo pi : pr.getPlayers()) if (!me.equals(pi.playerId) && here.contains(pi.playerName) && pi.getSide() != null && choice.equals(toChoice(pi.getSide()))) return pi.playerName;
    return null;
  }
  /** The names of the other players online at the table now: only they hold seats against this one (a saved game's
   *  roster keeps players who have left; as CCN UE 0.1.217). */
  /** Another player who holds a seat is connected here now: the game is played live, not by email (pointer flashes in
   *  its log are hidden on playback unless chosen; Mark, 22 Nov 2026). */
  boolean livePlayersHere() {
    try {
      if (GameModule.getGameModule().getServer() == null || !GameModule.getGameModule().getServer().isConnected()) return false;
      Set<String> here = playersHere(); String me = myName();
      for (PlayerRoster pr : GameModule.getGameModule().getComponentsOf(PlayerRoster.class))
        for (PlayerRoster.PlayerInfo pi : pr.getPlayers())
          if (pi.playerName != null && !pi.playerName.equals(me) && here.contains(pi.playerName) && sideOfRoster(pi.getSide()) != null) return true;
    } catch (RuntimeException e) { }
    return false;
  }
  static Set<String> playersHere() { Set<String> s = new HashSet<>(); for (VASSAL.chat.Player p : Lobby.others()) s.add(p.getName()); return s; }
  /**
   * One player per seat (Mark, 21 Nov 2026, Issus Epic: two players had the Macedonian Left Field General). A seat
   * chosen from a list that was open while someone else took it is refused in claimSide; two claims that cross on the
   * network are settled here, every 1.5 s: of two players in one seat, the one whose VASSAL id sorts later gives it up
   * (every copy agrees which), is told so and offered the free seats.
   */
  void seatGuard() {
    if (seatGuardBusy) return;
    PlayerRoster pr = roster(); if (pr == null) return;
    String mine = currentChoice(); if (!isSeat(mine)) return;
    String me = GameModule.getUserId(); Set<String> here = playersHere(); if (here.isEmpty()) return;
    for (PlayerRoster.PlayerInfo pi : pr.getPlayers()) {
      if (me.equals(pi.playerId) || !here.contains(pi.playerName) || pi.getSide() == null || !mine.equals(toChoice(pi.getSide()))) continue;
      if (me.compareTo(pi.playerId) < 0) continue;   // ours: the other copy gives it up
      seatGuardBusy = true;
      String who = pi.playerName;
      claimSide(ScenarioBrowser.OBSERVER, false);
      SwingUtilities.invokeLater(() -> {
        try {
          GameModule.getGameModule().warn(I18n.t("ui.module.seatTaken", ScenarioBrowser.sideText(mine, game == null ? null : game.scenario), who));
          changeSide();
        } finally { seatGuardBusy = false; }
      });
      return;
    }
  }
  boolean seatGuardBusy;
  /** Take a side in the player roster (sent to the other players and logged). */
  void claimSide(String choice) { claimSide(choice, true); }
  void claimSide(String choice, boolean check) {
    PlayerRoster pr = roster(); if (pr == null || choice == null || seatClash != null) return;
    if (choice.equals(currentChoice())) return;
    String held = check && isSeat(choice) ? holderOf(choice) : null;
    if (held != null) {   // taken while the list of seats was open: never two players in one seat
      String what = ScenarioBrowser.sideText(choice, game == null ? null : game.scenario);
      GameModule.getGameModule().warn(I18n.t("ui.module.seatTaken", what, held));
      JOptionPane.showMessageDialog(holder, I18n.t("ui.module.seatTaken", what, held), I18n.t("ui.panel.changeSide"), JOptionPane.INFORMATION_MESSAGE);
      SwingUtilities.invokeLater(this::changeSide);
      return;
    }
    GameModule gm = GameModule.getGameModule();
    String uid = GameModule.getUserId();
    String name = shownName();
    Command c = new PlayerRoster.Remove(pr, uid);
    c = c.append(new PlayerRoster.Add(pr, uid, name, toRoster(choice)));
    // the seat record: who took the seat, by name (VASSAL's roster names change as a game is opened)
    Map<String, String> seats = new TreeMap<>(seatNames);
    String was = PlayerRoster.getMySide(); if (was != null && name.equals(seats.get(was))) seats.remove(was);
    if (!ScenarioBrowser.OBSERVER.equals(choice) && !ScenarioBrowser.SOLO.equals(choice)) seats.put(toRoster(choice), name);
    if (!seats.equals(seatNames)) c = c.append(new SeatsCmd(seats));
    c.execute();
    sendAndLogEach(c);
    recordSeats();   // results recording: the side taken
  }
  /** Players at the table: the game's, or before the start the set-out options' (PLAYERS:n, Epic only), so that joiners
   *  can take a Field General's seat before the start (#20 pilot: seats were Top/Bottom only until Start). */
  int tablePlayers() {
    if (game == null) return 2;
    if (game.historySize() > 0 || pendingOptions == null || !game.board.isEpic()) return Seats.players(game);
    for (String o : pendingOptions) if (o.startsWith("PLAYERS:")) try { int n = Integer.parseInt(o.substring(8)); if (n == 4 || n == 6 || n == 8) return n; } catch (NumberFormatException e) { }
    return 2;
  }
  @Override public void changeSide() {
    if (seatClash != null) { clashNote(!Lobby.others().isEmpty()); return; }
    Set<String> taken = takenChoices(); String cur = currentChoice();
    List<String> opts = new ArrayList<>();
    String posns = Seats.positions(tablePlayers());
    for (String b : new String[] { ScenarioBrowser.TOP, ScenarioBrowser.BOTTOM }) for (char p : posns.toCharArray()) { String o = ScenarioBrowser.seatChoice(b, p); if (!taken.contains(o)) opts.add(o); }
    for (String o : new String[] { ScenarioBrowser.SOLO, ScenarioBrowser.OBSERVER }) opts.add(o);
    List<String> labels = new ArrayList<>();
    for (String o : opts) labels.add(ScenarioBrowser.sideText(o, game == null ? null : game.scenario));
    String initial = labels.get(cur != null && opts.contains(cur) ? opts.indexOf(cur) : 0);
    Object pick = JOptionPane.showInputDialog(holder, I18n.t("ui.module.playAs"), I18n.t("ui.panel.changeSide"), JOptionPane.QUESTION_MESSAGE, null, labels.toArray(), initial);
    if (pick == null) return;
    Runnable left = hidden.leaving(); claimSide(opts.get(labels.indexOf(pick.toString()))); left.run();   // hidden hands: the seat left is free for another player
    if (panel != null) { Side m = mySide(); panel.board().setFlipped(m == Side.TOP); panel.refresh(); }
  }
  @Override public boolean isHotSeat() { return mySide() == null && !observer(); }
  @Override public boolean isObserver() { return observer(); }
  // ---------------------------------------------------------------- Record video (FilmRecorder, GameFilm)
  private FilmRecorder filmRec; private Game filmRecGame;
  @Override public FilmRecorder recorder() {
    if (game == null || game.historySize() == 0 || scenarioName == null) return null;
    if (filmRecGame != game) {   // once per game object (a new one after an undo or a reload): the note file is the same
      File f = FilmRecorder.fileFor(AutoLog.folder(logName()), scenarioName, game.encodedHistory().subList(0, 1));
      if (filmRec == null || !filmRec.fileEquals(f)) filmRec = new FilmRecorder(f);
      filmRecGame = game;
    }
    return filmRec;
  }
  private Process filming;
  @Override public boolean canMakeVideo() { return !Edition.LITE && GameFilm.available(); }
  @Override public boolean canReport() { return !Edition.LITE; }
  @Override public boolean canSaveScenario() { return !Edition.GUEST && game != null; }
  /** Save scenario (core standards): asks for its name and designer, writes Documents/CCAUE Scenarios/<code>.txt
   *  (ScenarioWriter) and lists it in the scenario browser under My scenarios. Nothing is sent to the other players: it is
   *  the player's own file. */
  @Override public void saveScenario() {
    Game g = game; if (g == null || !g.beforeFirstCard() || Edition.GUEST) return;
    JTextField nameF = new JTextField(I18n.t("ui.scenario.copyOf", g.scenario.name), 28), byF = new JTextField(myName(), 28);
    int ok = JOptionPane.showConfirmDialog(holder, new Object[] { I18n.t("ui.scenario.name"), nameF, I18n.t("ui.scenario.designer"), byF, I18n.t("ui.scenario.saveNote") },
        I18n.t("ui.scenario.save"), JOptionPane.OK_CANCEL_OPTION, JOptionPane.QUESTION_MESSAGE);
    if (ok != JOptionPane.OK_OPTION || nameF.getText().trim().isEmpty()) return;
    String code = ccaue.engine.ScenarioWriter.newCode(java.time.LocalDateTime.now());
    try {
      java.io.File f = UserScenarios.save(code, ccaue.engine.ScenarioWriter.write(g, code, nameF.getText(), byF.getText()));
      Scenarios.reload();
      JOptionPane.showMessageDialog(holder, I18n.t("ui.scenario.saved", nameF.getText().trim(), f.getPath()), I18n.t("ui.scenario.save"), JOptionPane.INFORMATION_MESSAGE);
    } catch (Exception e) {
      JOptionPane.showMessageDialog(holder, I18n.t("ui.scenario.saveFailed", String.valueOf(e.getMessage())), I18n.t("ui.scenario.save"), JOptionPane.ERROR_MESSAGE);
    }
  }
  /** Record video's Make the video: the recorded stretches of the game in hand. */
  @Override public void makeVideo() {
    if (ccue.ui.OneWindow.front("cca.film")) return;   // a film is being made: its window comes to the front (core standards)
    FilmRecorder fr = recorder(); if (fr == null || game == null) return;
    final int size = game.historySize(); final String spec = fr.spec(size);
    try {
      File tmp = File.createTempFile("ccaue-film", ".game");
      java.nio.file.Files.write(tmp.toPath(), (P_STATE + scenarioName + "\t" + String.join("\u0001", game.encodedHistory())).getBytes(java.nio.charset.StandardCharsets.UTF_8));
      film(tmp, spec, fr.steps(size), logName(), true);
    } catch (IOException e) { JOptionPane.showMessageDialog(panel, I18n.t("ui.film.failed", e.getMessage())); }
  }
  /** The whole game in hand as a video, saved straight into the game's own folder as {@code base}.mp4 (the end of the
   *  game; Mark, 21 Nov 2026: "save into the game's folder directly ... with an Open option"). */
  public void videoOfGame(File base) {
    if (ccue.ui.OneWindow.front("cca.film")) return;
    java.awt.Component owner = panel != null && panel.isShowing() ? panel : GameModule.getGameModule().getPlayerWindow();
    if (game == null) return;
    try {
      File tmp = File.createTempFile("ccaue-film", ".game");
      java.nio.file.Files.write(tmp.toPath(), (P_STATE + scenarioName + "\t" + String.join("\u0001", game.encodedHistory())).getBytes(java.nio.charset.StandardCharsets.UTF_8));
      report(tmp, AutoLog.current, logName(), true);
    } catch (IOException e) { JOptionPane.showMessageDialog(owner, I18n.t("ui.report.failed", e.getMessage())); }
  }
  /** Tools › Make a Game Report… and More…: core's Report a game (the open game, one file, several logs joined, or a
   *  match; core standards "Report a game"). */
  @Override public void videoFromLog() { showReportDialog(null); }
  /** Report a game (core ReportDialog; Mark, 26 Nov 2026: "chain multiple game logs together or print one individual
   *  file"): the game, the level and the Video tick box; then the video's look and music, if a video is asked for, and
   *  GameReport as before. */
  void showReportDialog(ccue.ui.ReportDialog.Source pre) {
    ccue.ui.Coach.signal("report.open");   // the module tutorial
    if (ccue.ui.OneWindow.front("cca.film")) return;   // a report is being made: its window comes to the front
    ccue.ui.ReportDialog.Spec s = new ccue.ui.ReportDialog.Spec();
    s.t = (k, x) -> I18n.has(k) ? I18n.t(k, x) : null;
    s.openGame = game == null ? null : logName();
    s.folder = AutoLog.current != null && AutoLog.current.getParentFile() != null ? AutoLog.current.getParentFile() : AutoLog.folder("x").getParentFile();
    s.videoOffered = !Edition.LITE;   // always offered; without ffmpeg the player is asked where it is (Mark, 30 Nov 2026: "where's the video option")
    s.source = pre != null ? pre : game != null ? ccue.ui.ReportDialog.Source.OPEN : ccue.ui.ReportDialog.Source.ONE;
    s.make = this::makeReport;
    ccue.ui.ReportDialog.show(GameModule.getGameModule().getPlayerWindow(), s);
  }
  /** What Report a game chose, made by report() (its own dialog only for the video's look and music). */
  static final class ReportPreset { String level = "overview"; boolean video; File ret, into; }
  /** A UE log or save (it holds the module's game state), not a classic v4.3 log. */
  static boolean isUe(java.nio.file.Path f) {
    try { ccue.results.GameLog gl = GameFilm.read(f); return gl != null && gl.scenarioRef != null; } catch (Exception | Error e) { return false; }
  }
  /** The module's own moduledata (V4Import writes it into the save), or null. */
  static String moduledata() {
    String vmod = GameModule.getGameModule().getDataArchive().getName();
    try (java.util.zip.ZipFile z = new java.util.zip.ZipFile(vmod)) { java.util.zip.ZipEntry e = z.getEntry("moduledata"); return e == null ? null : new String(z.getInputStream(e).readAllBytes(), java.nio.charset.StandardCharsets.UTF_8); }
    catch (IOException e) { return null; }
  }
  /** Report a game given classic v4.3 logs (Mark, 30 Nov 2026: "why won't it process a v4.3 CCA log files ??"): each is
   *  imported as Tools › Import a v4.3 game log does (a UE save beside it, "<log> (UE).vsav"), off the Swing thread, and
   *  the report is then made from the saves. False when every file is already UE (nothing to do here). */
  boolean importClassic(ccue.ui.ReportDialog.Request r) {
    List<java.nio.file.Path> todo = new ArrayList<>();
    if (r.game != null) { File l = V4Import.staleImport(r.game.toFile()); if (l != null) r.game = l.toPath(); }   // imported by an older module: again, from its log
    if (r.returnGame != null) { File l = V4Import.staleImport(r.returnGame.toFile()); if (l != null) r.returnGame = l.toPath(); }
    if (r.game != null && !isUe(r.game)) todo.add(r.game);
    if (r.returnGame != null && !isUe(r.returnGame)) todo.add(r.returnGame);
    if (todo.isEmpty()) return false;
    java.awt.Component owner = GameModule.getGameModule().getPlayerWindow();
    boolean chain = r.source == ccue.ui.ReportDialog.Source.CHAIN;
    File chainOut = !chain || r.logs.isEmpty() ? null : new File(r.logs.get(0).toFile().getAbsoluteFile().getParentFile(),
        r.logs.get(0).toFile().getName().replaceAll("\\.(vlog|vsav)$", "") + " " + st("report.joinedName") + " (UE).vsav");
    JProgressBar bar = new JProgressBar(); bar.setIndeterminate(true); bar.setStringPainted(true);
    bar.setString(I18n.t("ui.v4.working", (chain ? r.logs.get(0) : todo.get(0)).getFileName().toString())); bar.setPreferredSize(new Dimension(420, 24));
    JDialog dlg = new JDialog(SwingUtilities.getWindowAncestor(owner), I18n.t("ui.v4.title"), java.awt.Dialog.ModalityType.MODELESS);
    JPanel pp = new JPanel(new BorderLayout()); pp.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12)); pp.add(bar); dlg.setContentPane(pp);
    dlg.pack(); dlg.setLocationRelativeTo(owner); dlg.setVisible(true);
    Thread t = new Thread(() -> {
      String err = null; Map<java.nio.file.Path, java.nio.file.Path> made = new HashMap<>();
      try {
        String md = moduledata();
        for (java.nio.file.Path f : todo) made.put(f, V4Import.convert(f.toFile(), f == r.game ? chainOut : null, md).save.toPath());
      } catch (Exception | Error e) { err = e.getMessage() == null ? e.toString() : e.getMessage(); }
      final String error = err;
      SwingUtilities.invokeLater(() -> {
        dlg.dispose();
        if (error != null) { JOptionPane.showMessageDialog(owner, "<html><body style='width:380px'>" + Lobby.esc(I18n.t("ui.v4.failed", error)) + "</body></html>", I18n.t("ui.v4.title"), JOptionPane.WARNING_MESSAGE); return; }
        if (made.containsKey(r.game)) r.game = made.get(r.game);
        if (r.returnGame != null && made.containsKey(r.returnGame)) r.returnGame = made.get(r.returnGame);
        if (chain) { r.source = ccue.ui.ReportDialog.Source.ONE; }   // the joined game is now one UE save beside the first log
        makeReport(r);
      });
    }, "CCAUE v4 report import"); t.setDaemon(true); t.start();
    return true;
  }
  void makeReport(ccue.ui.ReportDialog.Request r) {
    if (r.source != ccue.ui.ReportDialog.Source.OPEN && importClassic(r)) return;   // a v4.3 log: imported first, then here again
    ReportPreset p = new ReportPreset();
    p.level = r.level.name().toLowerCase(Locale.ROOT); p.video = r.video;
    try {
      switch (r.source) {
        case OPEN: {
          if (game == null) return;
          File tmp = File.createTempFile("ccaue-film", ".game");
          java.nio.file.Files.write(tmp.toPath(), (P_STATE + scenarioName + "\t" + String.join("\u0001", game.encodedHistory())).getBytes(java.nio.charset.StandardCharsets.UTF_8));
          report(tmp, AutoLog.current, logName(), true, p); return;
        }
        case MATCH: p.ret = r.returnGame == null ? null : r.returnGame.toFile();   // and on, as one file
          if (p.ret != null && !returnGameOf(r.game.toFile(), p.ret)) {   // the same players on the same sides: not a return game
            Object[] o = { I18n.t("ui.report.matchAnyway"), I18n.t("ui.film.modeCancel") };
            if (JOptionPane.showOptionDialog(GameModule.getGameModule().getPlayerWindow(), "<html><body style='width:380px'>" + Lobby.esc(I18n.t("ui.report.notReturn", p.ret.getName())) + "</body></html>",
                I18n.t("ui.report.gameTitle"), JOptionPane.DEFAULT_OPTION, JOptionPane.WARNING_MESSAGE, null, o, o[1]) != 0) return;
          }
        case ONE: { File f = r.game.toFile(); report(f, f, f.getName().replaceAll("\\.(vlog|vsav)$", ""), false, p); return; }
        case CHAIN: {
          File first = r.logs.get(0).toFile();
          String base = first.getName().replaceAll("\\.(vlog|vsav)$", "") + " " + st("report.joinedName");
          if (r.saveJoined) {   // the joined log beside the first, to replay the whole game in one file
            File j = new File(first.getAbsoluteFile().getParentFile(), base + ".vlog");
            for (int n = 2; j.exists(); n++) j = new File(first.getAbsoluteFile().getParentFile(), base + " (" + n + ").vlog");
            java.nio.file.Files.copy(r.game, j.toPath());
            report(j, j, j.getName().replaceAll("\\.vlog$", ""), false, p);
          } else { p.into = first.getAbsoluteFile().getParentFile(); report(r.game.toFile(), r.game.toFile(), base, true, p); }
          return;
        }
      }
    } catch (IOException e) { JOptionPane.showMessageDialog(GameModule.getGameModule().getPlayerWindow(), I18n.t("ui.report.failed", e.getMessage())); }
  }

  // ---------------------------------------------------------------- the Report button (GameReport)

  /** The game a log's return game would be: the game numbered next to it (before or after) in the same scenario's folder,
   *  with the same two players on the other sides. Null if there is none. */
  static File returnGame(File log) {
    if (log == null || !log.isFile()) return null;
    java.util.regex.Matcher m = java.util.regex.Pattern.compile("Game (\\d+)").matcher(log.getName()); if (!m.find()) return null;
    int n = Integer.parseInt(m.group(1));
    File gameDir = log.getParentFile(), scenDir = gameDir == null ? null : gameDir.getParentFile();
    boolean ownFolder = gameDir != null && gameDir.getName().startsWith("Game ");
    Map<Side, String> mine = playersOf(log); if (mine == null || mine.size() < 2) return null;
    for (int d : new int[] { 1, -1 }) {
      String num = String.format("%03d", n + d);
      File f = ownFolder && scenDir != null ? new File(new File(scenDir, "Game " + num), "Game " + num + ".vlog") : new File(gameDir, "Game " + num + ".vlog");
      if (!f.isFile()) continue;
      Map<Side, String> them = playersOf(f);
      if (them != null && mine.get(Side.TOP).equals(them.get(Side.BOTTOM)) && mine.get(Side.BOTTOM).equals(them.get(Side.TOP))) return f;
    }
    return null;
  }
  /** True when {@code second} can be {@code first}'s return game: the same two players, on the other sides (or the
   *  players cannot be told). Two logs of the one game (each player's own) have them on the same sides. */
  static boolean returnGameOf(File first, File second) {
    Map<Side, String> a = playersOf(first), b = playersOf(second);
    if (a == null || b == null || a.get(Side.TOP) == null || b.get(Side.TOP) == null) return true;
    return !(a.get(Side.TOP).equals(b.get(Side.TOP)) && java.util.Objects.equals(a.get(Side.BOTTOM), b.get(Side.BOTTOM)));
  }
  static Map<Side, String> playersOf(File log) {
    try {
      ccue.results.GameLog gl = GameFilm.read(log.toPath()); if (gl == null) return null;
      String text = Scenarios.text(gl.scenarioRef); if (text == null) return null;
      Game g = Game.replay(Scenario.parse(text), GameFilm.asPlayed(gl.history, Scenario.parse(text), null));
      return GameFilm.players(g);
    } catch (Exception e) { return null; }
  }
  /** The Report dialog (Mark, 24 Nov 2026): a report, Overview by default, Extended or Full; a video ticked in (off by
   *  default) at the report's level or one of its own; the return game for a match. Then GameReport runs in a JVM of its
   *  own and the folder (Report (html), (txt), (mp4)) and the text on the clipboard are the result. */
  void report(File gameFile, File log, String name, boolean deleteAfter) { report(gameFile, log, name, deleteAfter, null); }
  /** As above; pre: what Report a game chose (the level, the return game, a video or not), so only the video's look
   *  and music are asked, and nothing when no video is wanted. */
  void report(File gameFile, File log, String name, boolean deleteAfter, ReportPreset pre) {
    java.awt.Component owner = panel != null && panel.isShowing() ? panel : GameModule.getGameModule().getPlayerWindow();
    if (filming != null && filming.isAlive()) { JOptionPane.showMessageDialog(owner, I18n.t("ui.report.busy"), I18n.t("ui.report.gameTitle"), JOptionPane.INFORMATION_MESSAGE); if (deleteAfter) gameFile.delete(); return; }
    java.util.prefs.Preferences fp = java.util.prefs.Preferences.userRoot().node("ccaue/report");
    String[] levels = { "overview", "extended", "full" };
    JRadioButton[] lv = new JRadioButton[3]; ButtonGroup lg = new ButtonGroup();
    for (int i = 0; i < 3; i++) { lv[i] = new JRadioButton(I18n.t("ui.report." + levels[i]), levels[i].equals(fp.get("level", "overview"))); lg.add(lv[i]); }
    File ret = pre != null ? pre.ret : returnGame(log);
    if (pre != null) for (int i = 0; i < 3; i++) lv[i].setSelected(levels[i].equals(pre.level));
    JCheckBox retBox = new JCheckBox(I18n.t("ui.report.returnGame", ret == null ? "" : ret.getName().replaceAll("\\.vlog$", "")), ret != null && fp.getBoolean("return", true));
    if (pre != null && pre.video && !GameFilm.available()) pre.video = findFfmpeg(owner);
    boolean ff = GameFilm.available();
    JCheckBox vid = new JCheckBox(I18n.t("ui.report.video") + (ff ? "" : "  " + I18n.t("ui.report.noFfmpeg")), false);   // off by default, every time
    vid.setEnabled(ff);
    if (pre != null) { vid.setSelected(ff && pre.video); retBox.setSelected(ret != null); }
    String[] vlevels = { "as", "overview", "extended", "full" };
    JComboBox<String> vlen = new JComboBox<>(new String[] { I18n.t("ui.report.videoAsReport"), I18n.t("ui.report.videoOverview"), I18n.t("ui.report.videoExtended"), I18n.t("ui.report.videoFull") });
    JRadioButton figs = new JRadioButton(I18n.t("ui.film.optFigures"), fp.getBoolean("figures", ccaue.ui.ViewOptions.on(ccaue.ui.ViewOptions.Opt.FIGURES))), blocks = new JRadioButton(I18n.t("ui.film.optBlocks"), !figs.isSelected());
    ButtonGroup vg = new ButtonGroup(); vg.add(figs); vg.add(blocks);
    JCheckBox balloons = new JCheckBox(I18n.t("ui.film.optBalloons"), fp.getBoolean("balloons", true));
    Runnable sync = () -> {
      boolean v = vid.isSelected(); vlen.setEnabled(v);
    };   // balloons are a free choice for figures too, kept for the next film (Mark, 29 Nov 2026: yes to "no balloons" for Figures)
    balloons.addActionListener(e -> fp.putBoolean("balloons", balloons.isSelected()));
    JCheckBox zoom = new JCheckBox(I18n.t("ui.film.optZoom"), fp.getBoolean("zoom", true));   // zoom into the action, an animation option (Mark, 29 Nov 2026)
    // combat panels, a film style (core FilmStyle.Combat.PANEL; Mark, 3 Dec 2026): each fight in a panel beside it, in
    // place of the balloons and the zoom; off by default
    JCheckBox panelBox = new JCheckBox(I18n.t("ui.film.optPanel"), fp.getBoolean("panel", false));
    Runnable panelSync = () -> { boolean pn = panelBox.isSelected(); balloons.setEnabled(!pn); zoom.setEnabled(!pn && !balloons.isSelected()); };
    zoom.setEnabled(!balloons.isSelected()); balloons.addActionListener(e -> panelSync.run()); zoom.addActionListener(e -> fp.putBoolean("zoom", zoom.isSelected()));
    panelBox.addActionListener(e -> { fp.putBoolean("panel", panelBox.isSelected()); panelSync.run(); }); panelSync.run();
    vid.addActionListener(e -> sync.run()); figs.addActionListener(e -> sync.run()); blocks.addActionListener(e -> sync.run()); sync.run();
    JPanel op = new JPanel(); op.setLayout(new BoxLayout(op, BoxLayout.Y_AXIS));
    if (pre == null) {
      JLabel h1 = new JLabel(I18n.t("ui.report.level")); h1.setFont(h1.getFont().deriveFont(Font.BOLD)); op.add(h1);
      for (JRadioButton r : lv) op.add(r);
      if (ret != null) op.add(retBox);
      op.add(Box.createVerticalStrut(10));
    }
    JPanel vrow = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0)); if (pre == null) { vrow.add(vid); vrow.add(Box.createHorizontalStrut(10)); } vrow.add(new JLabel(I18n.t("ui.report.videoLevel") + ": ")); vrow.add(vlen);
    op.add(vrow);
    op.add(new JLabel(I18n.t("ui.film.optLook"))); op.add(figs); op.add(blocks); op.add(balloons); op.add(zoom); op.add(panelBox);
    // the battlefield tour before the battle (Mark, 27 Nov 2026: "including this intro can be an option")
    JCheckBox tour = new JCheckBox(I18n.t("ui.film.optTour"), fp.getBoolean("tour", true)); op.add(tour);
    JComboBox<String> music = musicChoice(fp); op.add(musicRow(music));
    JComboBox<String> pace = paceChoice(fp); op.add(paceRow(pace));
    for (java.awt.Component c : op.getComponents()) ((JComponent) c).setAlignmentX(0f);
    Object[] opts = { I18n.t("ui.report.make"), I18n.t("ui.film.modeCancel") };
    int pick = pre != null && !vid.isSelected() ? 0   // Report a game asked all there is to ask
        : JOptionPane.showOptionDialog(owner, op, I18n.t(pre != null ? "ui.report.video" : "ui.report.gameTitle"), JOptionPane.DEFAULT_OPTION, JOptionPane.QUESTION_MESSAGE, null, opts, opts[0]);
    if (pick != 0) { if (deleteAfter) gameFile.delete(); return; }
    String level = "overview"; for (int i = 0; i < 3; i++) if (lv[i].isSelected()) level = levels[i];
    fp.put("music", MUSIC[music.getSelectedIndex()]); fp.put("pace", ccaue.ui.GameFilm.PACES[pace.getSelectedIndex()]);
    fp.putBoolean("tour", tour.isSelected());
    fp.put("level", level); if (ret != null) fp.putBoolean("return", retBox.isSelected()); fp.putBoolean("figures", figs.isSelected()); fp.putBoolean("balloons", balloons.isSelected());
    String video = !vid.isSelected() ? "none" : vlen.getSelectedIndex() == 0 ? level : vlevels[vlen.getSelectedIndex()];
    File logDir = pre != null && pre.into != null ? pre.into : log != null ? log.getAbsoluteFile().getParentFile() : AutoLog.folder(name.replaceAll(" Game \\d+$", ""));
    String stamp = new java.text.SimpleDateFormat("yyyy-MM-dd HH.mm").format(new java.util.Date());
    File dir = new File(new File(logDir, "Reports"), (name + " " + I18n.t("ui.report.level") + " " + level + " " + stamp).replaceAll("[\\\\/:*?\"<>|]", "-"));
    String vmod = GameModule.getGameModule().getDataArchive().getName();
    boolean figures = figs.isSelected(), withBalloons = balloons.isSelected();
    List<String> cmd = new ArrayList<>(Arrays.asList(new File(new File(System.getProperty("java.home"), "bin"), "java").getPath(),
        "-Xmx2500m", "-Djava.awt.headless=true", "-Dccaue.vmod=" + vmod, "-Dreport=" + level, "-Dvideo=" + video, "-Dccaue.opts=" + filmOptions(),
        "-Dfigures=" + (figures ? 1 : 0), "-Dballoons=" + (withBalloons && !panelBox.isSelected() ? 1 : 0), "-Dzoom=" + (zoom.isSelected() && !panelBox.isSelected() ? 1 : 0), "-Dpanel=" + (panelBox.isSelected() ? 1 : 0), "-Dplayed=" + playedAt(log != null ? log : gameFile), "-Dmusic=" + MUSIC[music.getSelectedIndex()], "-Dtour=" + (tour.isSelected() ? 1 : 0), "-Dpace=" + ccaue.ui.GameFilm.PACES[pace.getSelectedIndex()]));
    if (GameFilm.ffmpegPath() != null) cmd.add("-Dccaue.ffmpeg=" + GameFilm.ffmpegPath());
    if (deleteAfter && game != null) cmd.add("-Dplayers=TOP=" + logPlayer(Side.TOP) + "|BOTTOM=" + logPlayer(Side.BOTTOM));
    if (log != null && log.isFile()) cmd.add("-Dvlog=" + log.getPath());
    if (ret != null && retBox.isSelected()) cmd.add("-Dreturn=" + ret.getPath());
    cmd.addAll(Arrays.asList("-cp", System.getProperty("java.class.path") + File.pathSeparator + vmod, "ccaue.ui.GameReport", gameFile.getPath(), dir.getPath()));
    JProgressBar bar = new JProgressBar(0, 1); bar.setStringPainted(true); bar.setIndeterminate(true);
    JButton stop = new ccue.ui.ReadableButton(I18n.t("ui.film.cancel"));
    JDialog dlg = new JDialog(SwingUtilities.getWindowAncestor(owner), I18n.t("ui.report.gameTitle"), java.awt.Dialog.ModalityType.MODELESS); ccue.ui.OneWindow.track("cca.film", dlg); dlg.getRootPane().putClientProperty("ccaue.keep", true);
    JPanel pp = new JPanel(new BorderLayout(8, 8)); pp.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
    bar.setPreferredSize(new Dimension(360, 24)); pp.add(bar, BorderLayout.CENTER); pp.add(stop, BorderLayout.EAST);
    JLabel where = new JLabel("<html><div style='width:420px'>" + I18n.t("ui.report.where", dir.getPath()).replace("&", "&amp;").replace("<", "&lt;") + "</div></html>");
    where.setFont(where.getFont().deriveFont(11.5f)); pp.add(where, BorderLayout.SOUTH);
    dlg.setContentPane(pp); dlg.pack(); dlg.setLocationRelativeTo(owner); dlg.setVisible(true);
    Thread t = new Thread(() -> {
      String folder = null, error = null, report = null, zip = null, page = null, video0 = null;
      try {
        filming = new ProcessBuilder(GameFilm.niced(cmd)).redirectErrorStream(true).start();
        stop.addActionListener(e -> filming.destroy());
        try (BufferedReader r = new BufferedReader(new InputStreamReader(filming.getInputStream(), java.nio.charset.StandardCharsets.UTF_8))) {
          String l;
          while ((l = r.readLine()) != null) {
            if (l.startsWith("PROGRESS ")) { String[] p = l.split(" "); int d = Integer.parseInt(p[1]), n = Integer.parseInt(p[2]);
              SwingUtilities.invokeLater(() -> { if (d >= n) { bar.setIndeterminate(true); bar.setString(I18n.t("ui.report.finishing")); return; } bar.setIndeterminate(false); bar.setMaximum(Math.max(1, n)); bar.setValue(d); bar.setString(I18n.t("ui.report.making", d, n)); }); }   // the last step taken: the titles, music and sound are still to come
            else if (l.startsWith("FOLDER ")) folder = l.substring(7);
            else if (l.startsWith("REPORT ")) report = l.substring(7);
            else if (l.startsWith("PAGE ")) page = l.substring(5);
            else if (l.startsWith("ZIP ")) zip = l.substring(4);
            else if (l.startsWith("VIDEO ")) video0 = l.substring(6);
            else if (l.startsWith("ERROR ")) error = l.substring(6);
            else if (l.contains("Exception") && error == null) error = l;
          }
        }
        filming.waitFor();
      } catch (Exception e) { error = String.valueOf(e.getMessage()); }
      finally { if (deleteAfter) gameFile.delete(); }
      final String fo = folder, err = error, rep = report, z = zip, pg = page, vv = video0;
      SwingUtilities.invokeLater(() -> {
        dlg.dispose();
        if (fo == null || rep == null) { if (err != null) JOptionPane.showMessageDialog(owner, I18n.t("ui.report.failed", err), I18n.t("ui.report.gameTitle"), JOptionPane.WARNING_MESSAGE); return; }
        List<File> made = new ArrayList<>();
        if (pg != null) made.add(new File(pg));
        if (rep != null) made.add(new File(rep));
        if (vv != null) made.add(new File(vv));
        String msg = I18n.t("ui.report.done", new File(fo).getName());
        if (rep != null) try {
          String text = new String(java.nio.file.Files.readAllBytes(new File(rep).toPath()), java.nio.charset.StandardCharsets.UTF_8);
          java.awt.Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new java.awt.datatransfer.StringSelection(text), null);
          msg += "\n" + I18n.t("ui.report.copied");
        } catch (Exception | Error ignored) { }
        ccaue.ui.SavedFiles.show(owner, I18n.t("ui.report.gameTitle"), msg, made, null, true);
      });
    }, "CCAUE report"); t.setDaemon(true); t.start();
  }
  /** Video ticked but no ffmpeg found: say so and let the player point to it (kept for later), or go on without a
   *  video. True when a video can be made. */
  static boolean findFfmpeg(java.awt.Component owner) {
    Object[] opts = { I18n.t("ui.report.findFfmpeg"), I18n.t("ui.report.noVideo") };
    while (true) {
      int k = JOptionPane.showOptionDialog(owner, "<html><body style='width:380px'>" + I18n.t("ui.report.needFfmpeg") + "</body></html>", I18n.t("ui.report.video"),
          JOptionPane.DEFAULT_OPTION, JOptionPane.QUESTION_MESSAGE, null, opts, opts[0]);
      if (k != 0) return false;
      File f = ccue.ui.FilePicker.openOne(owner, I18n.t("ui.report.findFfmpeg"), new File("/usr/local/bin"), null);
      if (f == null) return false;
      if (GameFilm.use(f)) return true;
    }
  }
  /** The film's intro music (GameFilm.music): picked at random among the pieces that suit the battle's armies (Mark,
   *  30 Nov 2026), one piece by name, or none. The first three pieces are no longer offered here (a film can still ask). */
  static final String[] MUSIC = { "auto", "rome", "sparta", "macedon", "successors", "carthage_pipes", "carthage_war", "persia_horns",
      "persia_reed", "steppe_riders", "steppe_drone", "india", "numidia", "gaul", "german", "none" };
  /** The film's pace (Mark, 28 Nov 2026: "do we need a video pace ? slow medium fast ?"), remembered; Medium first time. */
  static JComboBox<String> paceChoice(java.util.prefs.Preferences fp) {
    JComboBox<String> c = new JComboBox<>(new String[] { I18n.t("ui.film.paceSlow"), I18n.t("ui.film.paceMedium"), I18n.t("ui.film.paceFast") });
    c.setSelectedIndex(Math.max(0, Arrays.asList(ccaue.ui.GameFilm.PACES).indexOf(fp.get("pace", "medium")))); return c;
  }
  static JPanel paceRow(JComboBox<String> c) { JPanel r = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0)); r.add(new JLabel(I18n.t("ui.film.pace") + ": ")); r.add(c); return r; }
  static JComboBox<String> musicChoice(java.util.prefs.Preferences fp) {
    String[] names = new String[MUSIC.length]; for (int i = 0; i < MUSIC.length; i++) names[i] = I18n.t("ui.film.music." + MUSIC[i]);
    JComboBox<String> c = new JComboBox<>(names); int k = Arrays.asList(MUSIC).indexOf(fp.get("music", "auto")); c.setSelectedIndex(Math.max(0, k));
    return c;
  }
  static JPanel musicRow(JComboBox<String> c) {
    JPanel r = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 4)); r.add(new JLabel(I18n.t("ui.film.music") + ": ")); r.add(c); return r;
  }
  /** The player's display options for the film (figures or blocks, dice on the battlefield, place names...). */
  static String filmOptions() {
    StringBuilder b = new StringBuilder();
    for (ccaue.ui.ViewOptions.Opt o : ccaue.ui.ViewOptions.Opt.values()) b.append(b.length() == 0 ? "" : ",").append(o.name()).append('=').append(ccaue.ui.ViewOptions.on(o) ? 1 : 0);
    return b.toString();
  }
  /** Runs GameFilm in a JVM of its own (the game stays responsive; art and scenarios from this module's file), with a
   *  progress window and a Stop button; the video goes to <logs>/<scenario>/Videos. */
  /** When a game was played (its timeline's first time), else now. */
  static long playedAt(File log) { long t = log == null ? 0 : GameFilm.playedAt(log); return t > 0 ? t : System.currentTimeMillis(); }
  void film(File gameFile, String spec, int steps, String name, boolean deleteAfter) { film(gameFile, spec, steps, name, deleteAfter, null); }
  /** As above; {@code into}: the video's file name without its extension (null: in Videos beside the log, dated). */
  void film(File gameFile, String spec, int steps, String name, boolean deleteAfter, File into) {
    java.awt.Component owner = panel != null && panel.isShowing() ? panel : GameModule.getGameModule().getPlayerWindow();
    if (filming != null && filming.isAlive()) { JOptionPane.showMessageDialog(owner, I18n.t("ui.film.busy"), I18n.t("ui.film.title"), JOptionPane.INFORMATION_MESSAGE); return; }
    // beside the game's log, in its own folder (logs are one folder a game): a log chosen from the File menu has its
    // video beside it; the game in hand, beside its auto-log (Mark, 20 Nov 2026: Game 012's video went to a new
    // "Game 012" folder at the top of the logs)
    File logDir = deleteAfter ? (AutoLog.current != null ? AutoLog.current.getParentFile() : null) : gameFile.getAbsoluteFile().getParentFile();
    File dir = into != null ? into.getParentFile() : new File(logDir != null ? logDir : AutoLog.folder(name.replaceAll(" Game \\d+$", "")), "Videos"); dir.mkdirs();
    // a whole game: its highlights or all of it (Mark, 23 Nov 2026: "two modes for video then? highlights report and full")
    // and how its units are shown (Mark, 24 Nov 2026: "game to video options to offer figures or blocks. Blocks have option
    // of combat animations - always on for figures"): the choice kept for the next video
    boolean highlights = false;
    java.util.prefs.Preferences fp = java.util.prefs.Preferences.userRoot().node("ccaue/film");
    JRadioButton hi = new JRadioButton(I18n.t("ui.film.modeHighlights"), fp.getBoolean("highlights", true)), full = new JRadioButton(I18n.t("ui.film.modeFull"), !hi.isSelected());
    ButtonGroup lg = new ButtonGroup(); lg.add(hi); lg.add(full);
    JRadioButton figs = new JRadioButton(I18n.t("ui.film.optFigures"), fp.getBoolean("figures", ccaue.ui.ViewOptions.on(ccaue.ui.ViewOptions.Opt.FIGURES))), blocks = new JRadioButton(I18n.t("ui.film.optBlocks"), !figs.isSelected());
    ButtonGroup vg = new ButtonGroup(); vg.add(figs); vg.add(blocks);
    JCheckBox balloons = new JCheckBox(I18n.t("ui.film.optBalloons"), fp.getBoolean("balloons", true));
    // balloons are a free choice for figures too, kept for the next film (Mark, 29 Nov 2026: yes to "no balloons" for Figures;
    // without them the fight plays on the board with the close-up camera, dust and jostling)
    balloons.addActionListener(e -> fp.putBoolean("balloons", balloons.isSelected()));
    JCheckBox zoom = new JCheckBox(I18n.t("ui.film.optZoom"), fp.getBoolean("zoom", true));   // zoom into the action, an animation option (Mark, 29 Nov 2026)
    // combat panels, a film style (core FilmStyle.Combat.PANEL; Mark, 3 Dec 2026): each fight in a panel beside it, in
    // place of the balloons and the zoom; off by default
    JCheckBox panelBox = new JCheckBox(I18n.t("ui.film.optPanel"), fp.getBoolean("panel", false));
    Runnable panelSync = () -> { boolean pn = panelBox.isSelected(); balloons.setEnabled(!pn); zoom.setEnabled(!pn && !balloons.isSelected()); };
    zoom.setEnabled(!balloons.isSelected()); balloons.addActionListener(e -> panelSync.run()); zoom.addActionListener(e -> fp.putBoolean("zoom", zoom.isSelected()));
    panelBox.addActionListener(e -> { fp.putBoolean("panel", panelBox.isSelected()); panelSync.run(); }); panelSync.run();
    JPanel op = new JPanel(); op.setLayout(new BoxLayout(op, BoxLayout.Y_AXIS));
    if (spec.isEmpty()) {
      for (String l : I18n.t("ui.film.modeQ").split("\n")) op.add(new JLabel(l));
      op.add(hi); op.add(full); op.add(Box.createVerticalStrut(10));
    }
    op.add(new JLabel(I18n.t("ui.film.optLook"))); op.add(figs); op.add(blocks); op.add(balloons); op.add(zoom); op.add(panelBox);
    JCheckBox tour = new JCheckBox(I18n.t("ui.film.optTour"), fp.getBoolean("tour", true)); op.add(tour);   // the battlefield tour (27 Nov 2026)
    // Animation and sound, each on or off and kept for the next film (as CCN: Mark, 2 Dec 2026, "animation and sound
    // options to cover the available animations"; "Closeup keeping blocks should be a selectable option")
    JCheckBox fxMoves = new JCheckBox(I18n.t("ui.film.fx.moves"), fp.getBoolean("fxMoves", true));
    JCheckBox fxArrows = new JCheckBox(I18n.t("ui.film.fx.arrows"), fp.getBoolean("fxArrows", true));
    JCheckBox fxSound = new JCheckBox(I18n.t("ui.film.fx.sound"), fp.getBoolean("fxSound", true));
    JCheckBox fxCuFig = new JCheckBox(I18n.t("ui.film.fx.cufigures"), fp.getBoolean("fxCuFigures", true));
    Runnable cuSync = () -> fxCuFig.setEnabled(blocks.isSelected() && zoom.isEnabled() && zoom.isSelected());
    for (AbstractButton b : new AbstractButton[] { blocks, figs, zoom, balloons, panelBox }) b.addActionListener(e -> cuSync.run()); cuSync.run();
    op.add(Box.createVerticalStrut(8)); op.add(new JLabel(I18n.t("ui.film.fx.head"))); op.add(fxMoves); op.add(fxArrows); op.add(fxCuFig); op.add(fxSound);
    JComboBox<String> music = musicChoice(fp); op.add(musicRow(music));
    JComboBox<String> pace = paceChoice(fp); op.add(paceRow(pace));
    for (java.awt.Component c : op.getComponents()) ((JComponent) c).setAlignmentX(0f);
    Object[] opts = { I18n.t("ui.film.optTitle"), I18n.t("ui.film.modeCancel") };
    int pick = JOptionPane.showOptionDialog(owner, op, I18n.t("ui.film.title"), JOptionPane.DEFAULT_OPTION, JOptionPane.QUESTION_MESSAGE, null, opts, opts[0]);
    if (pick != 0) { if (deleteAfter) gameFile.delete(); return; }
    highlights = spec.isEmpty() && hi.isSelected();
    if (spec.isEmpty()) fp.putBoolean("highlights", hi.isSelected());
    fp.putBoolean("fxMoves", fxMoves.isSelected()); fp.putBoolean("fxArrows", fxArrows.isSelected()); fp.putBoolean("fxSound", fxSound.isSelected()); fp.putBoolean("fxCuFigures", fxCuFig.isSelected());
    fp.putBoolean("figures", figs.isSelected()); fp.put("music", MUSIC[music.getSelectedIndex()]); fp.put("pace", ccaue.ui.GameFilm.PACES[pace.getSelectedIndex()]); fp.putBoolean("tour", tour.isSelected());
    final boolean filmTour = tour.isSelected();
    final String filmMusic = MUSIC[music.getSelectedIndex()];
    final boolean filmFigures = figs.isSelected(), filmPanel = panelBox.isSelected(), filmBalloons = balloons.isSelected() && !filmPanel, filmZoomOn = zoom.isSelected() && !filmPanel;
    File base = into != null ? new File(into.getPath() + (highlights ? " highlights" : "")) : new File(dir, name.replaceAll("[\\\\/:*?\"<>|]", "-") + (highlights ? " highlights " : " ") + new java.text.SimpleDateFormat("yyyy-MM-dd HH.mm").format(new java.util.Date()));
    String vmod = GameModule.getGameModule().getDataArchive().getName();
    List<String> cmd = new ArrayList<>(Arrays.asList(new File(new File(System.getProperty("java.home"), "bin"), "java").getPath(),
        "-Xmx2500m", "-Djava.awt.headless=true", "-Dccaue.vmod=" + vmod, "-Dsegments=" + spec, "-Dmode=" + (highlights ? "highlights" : "full"), "-Dccaue.opts=" + filmOptions(), "-Dfigures=" + (filmFigures ? 1 : 0), "-Dplayed=" + playedAt(deleteAfter && AutoLog.current != null ? AutoLog.current : gameFile), "-Dballoons=" + (filmBalloons ? 1 : 0), "-Dzoom=" + (filmZoomOn ? 1 : 0), "-Dpanel=" + (filmPanel ? 1 : 0), "-Dmusic=" + filmMusic, "-Dtour=" + (filmTour ? 1 : 0), "-DfxMoves=" + (fxMoves.isSelected() ? 1 : 0), "-DfxArrows=" + (fxArrows.isSelected() ? 1 : 0), "-DfxSound=" + (fxSound.isSelected() ? 1 : 0), "-DfxCuFigures=" + (fxCuFig.isSelected() ? 1 : 0), "-Dpace=" + ccaue.ui.GameFilm.PACES[pace.getSelectedIndex()], "-Dlevel=" + (highlights ? "extended" : "full"),
        "-Dplayers=" + (deleteAfter && game != null ? "TOP=" + logPlayer(Side.TOP) + "|BOTTOM=" + logPlayer(Side.BOTTOM) : ""),   // the end credits (23 Nov 2026)
        "-cp", System.getProperty("java.class.path") + File.pathSeparator + vmod, "ccaue.ui.GameFilm", gameFile.getPath(), base.getPath()));
    // the film's progress window (core v0.100.0 FilmProgress, standard "The film's progress window"; Mark, 18 Dec 2026):
    // "Making Video for Vassal: <battle>", the caption above the bar, Stop beside it; where the film goes below (Mark,
    // 21 Nov 2026: "advise the player what is happening")
    final Process[] proc = new Process[1];
    ccue.film.FilmProgress prog = new ccue.film.FilmProgress(SwingUtilities.getWindowAncestor(owner), name, (k, a) -> I18n.has(k) ? I18n.t(k, a) : null,
        () -> { if (proc[0] != null) proc[0].destroy(); });
    JDialog dlg = prog.window(); ccue.ui.OneWindow.track("cca.film", dlg); dlg.getRootPane().putClientProperty("ccaue.keep", true);
    JLabel where = new JLabel("<html><div style='width:420px'>" + I18n.t("ui.film.where", dir.getPath()).replace("&", "&amp;").replace("<", "&lt;") + "</div></html>");
    where.setFont(where.getFont().deriveFont(11.5f)); where.setBorder(BorderFactory.createEmptyBorder(0, 16, 12, 16));
    dlg.getContentPane().add(where, BorderLayout.SOUTH); dlg.pack(); dlg.setLocationRelativeTo(owner); prog.show();
    Thread t = new Thread(() -> {
      String video = null, error = null, report = null;
      try {
        filming = new ProcessBuilder(GameFilm.niced(cmd)).redirectErrorStream(true).start();   // low priority: the game stays quick
        proc[0] = filming;
        try (BufferedReader r = new BufferedReader(new InputStreamReader(filming.getInputStream(), java.nio.charset.StandardCharsets.UTF_8))) {
          String l;
          while ((l = r.readLine()) != null) {
            if (prog.feed(l)) {   // the last step filmed: the titles, music and sound are still to come
              String[] p = l.trim().split("\\s+");
              try { if (p[0].equals("PROGRESS") && p.length >= 3 && Integer.parseInt(p[1]) >= Integer.parseInt(p[2])) prog.feed("STAGE sound"); } catch (NumberFormatException ignored) { }
            }
            else if (l.startsWith("VIDEO ")) video = l.substring(6).replaceAll(" \\d+ s$", "");
            else if (l.startsWith("REPORT ")) report = l.substring(7);
            else if (l.startsWith("ERROR ")) error = l.substring(6);
            else if (l.contains("Exception") && error == null) error = l;
          }
        }
        filming.waitFor();
      } catch (Exception e) { error = String.valueOf(e.getMessage()); }
      finally { if (deleteAfter) gameFile.delete(); }
      final String v = video, err = error, rep = report;
      SwingUtilities.invokeLater(() -> {
        prog.close();
        if (v == null) { if (err != null) JOptionPane.showMessageDialog(owner, I18n.t("ui.film.failed", err), I18n.t("ui.film.title"), JOptionPane.WARNING_MESSAGE); return; }
        File vf = new File(v); List<File> made = new ArrayList<>(); made.add(vf);
        String msg = I18n.t("ui.film.done", vf.getName());
        // the game report beside it, and on the clipboard to paste into a commandsandcolors.net report (23 Nov 2026)
        if (rep != null && new File(rep).isFile()) {
          made.add(new File(rep));
          try {
            String text = new String(java.nio.file.Files.readAllBytes(new File(rep).toPath()), java.nio.charset.StandardCharsets.UTF_8);
            java.awt.Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new java.awt.datatransfer.StringSelection(text), null);
            msg += "\n" + I18n.t("ui.film.reportCopied");
          } catch (Exception | Error ignored) { }
        }
        ccaue.ui.SavedFiles.show(owner, I18n.t("ui.film.title"), msg, made);
      });
    }, "CCAUE video"); t.setDaemon(true); t.start();
  }

  @Override public void openDiceAudit(String g) { VASSAL.tools.BrowserSupport.openURL(DiceService.auditUrl(g)); }
  @Override public String sideLabel() { String c = currentChoice(); return ScenarioBrowser.sideText(c == null ? ScenarioBrowser.SOLO : c, game == null ? null : game.scenario); }

  void showGame() {
    if (battleNotesAction != null) battleNotesAction.setEnabled(game != null);
    refreshSoloRules();
    if (game == null) return;
    ccue.ui.WindowNames.refresh();   // a battle open: the windows carry its id
    noteRecent();
    if (panel == null) { panel = new GamePanel(this); holder.add(panel, "game"); installPointer(); }
    Side mine = mySide();
    panel.board().setFlipped(mine == Side.TOP);
    panel.refresh();
    show("game");
    if (CLASSIC) ClassicToolbar.shown(true);   // v4.3's toolbar while the battle is on the battlefield
    maximiseOnce();
  }

  // ---------------------------------------------------------------- Controller

  @Override public Game game() { return game; }
  /** Hidden hands: this computer's seat, key and own cards (HiddenPlay). */
  final HiddenPlay hidden = new HiddenPlay(HiddenPlay.of(this));
  /** At the Table with two or more players in an army, the army's hand is the CiC's alone: the player holding its CARDS
   *  command (with two a side both move any unit, but only the CiC sees and plays the cards; hidden hands, 0.1.416). */
  @Override public boolean canSeeHand(Side s) {
    ccue.table.TableHost th = liveTable();
    if (th != null && game != null && game.allies() != null) return Controller.super.canSeeHand(s);   // four armies: each army's player his own hand (seats O, L)
    if (th != null && game != null && s != null && canAct(s) && th.record().playing(s.name()).size() > 1) {
      ccue.table.SeatRecord.Row r = th.record().row(th.myTag());
      return r != null && r.holds.contains(s.name() + ":" + CcaTable.CARDS);
    }
    return Controller.super.canSeeHand(s);
  }
  /** The card steps (play, keep, discard) are the hand holder's: a teammate who cannot see the hand never answers them. */
  @Override public boolean canActOn(Decision d) {
    if (!Controller.super.canActOn(d)) return false;
    switch (d.kind) { case EPIC_PLAY: case EPIC_KEEP: case PLAY_CARD: case PASS_DISCARD: return canSeeHand(d.side); default: return true; }
  }
  /** The side whose hand this computer holds (hidden hands): its own side when it sees that hand (the Overall Commander in
   *  Epic team play; the player in every other game), else null: a Field General holds no card. */
  Side handSide() { Side s = mySide(); return s != null && canSeeHand(s) ? s : null; }
  /** Four armies with hidden hands: the armies whose seats this computer holds on its side (their cards are its own). */
  List<String> handArmies() {
    Side s = mySide(); if (game == null || game.allies() == null || s == null) return Collections.emptyList();
    String st = seats(s); List<String> l = new ArrayList<>();
    if (st.indexOf('O') >= 0 && game.allies().seatArmy(s, 0) != null) l.add(game.allies().seatArmy(s, 0));
    if (st.indexOf('L') >= 0 && game.allies().seatArmy(s, 1) != null) l.add(game.allies().seatArmy(s, 1));
    return l;
  }
  /** Four armies: the army whose hand this computer shows now (its own, or the deciding one of two it holds), or null. */
  String armyShown() { Side s = mySide(); return game == null || game.allies() == null || s == null || handArmies().isEmpty() ? null : game.allies().armyForSeats(game, s, seats(s)); }
  @Override public void beforeRefresh() { if (game != null && game.hiddenHands()) hidden.attach(game, handSide()); }

  /** The engine side this client plays, or null for solo/hot-seat (both) or observer. */
  Side mySide() {
    return sideOfRoster(PlayerRoster.getMySide());
  }
  static Side sideOfRoster(String s) {
    String c = toChoice(s);
    if (c == null) return null;
    if (c.startsWith(ROSTER_TOP)) return Side.TOP;
    if (c.startsWith(ROSTER_BOTTOM)) return Side.BOTTOM;
    return null;
  }

  // ---------------------------------------------------------------- the Table (core v0.37.0, docs/table.md; CCA pilots it)

  /** The Table: who sits where in an online game (Mark approved the spec, 22 Nov 2026: "get building"). */
  ccue.vassal.TableLink table;
  void installTable() {
    try {
      table = ccue.vassal.TableLink.install(new CcaTable(() -> game), I18n::t, version());
      table.seatsFile = () -> { File d = game == null ? null : AutoLog.folder(logName()); return d == null ? null : new File(d, logName() + ".seats").toPath(); };
      table.onBroadcast.add(t -> SwingUtilities.invokeLater(() -> askCicArrived(t)));
      table.onTable.add(h -> h.onRecord.add(r -> SwingUtilities.invokeLater(() -> {
        // the Table's Start: the seat that starts the battle (as before) starts it at once
        if (r.started && game != null && game.historySize() == 0 && liveTable() != null && mayStart()) startGame();
        if (panel != null) panel.refresh();
      })));
    } catch (RuntimeException | LinkageError e) { table = null; }   // the module plays on without it (seats as before)
  }
  @Override public boolean onlineTable() { return liveTable() != null; }
  /** The Table's host for a game played online at a table (null: offline, a game by email, or an older save without one). */
  ccue.table.TableHost liveTable() {
    ccue.vassal.TableLink l = table; ccue.table.TableHost h = l == null ? null : l.host();
    if (h == null || game == null || h.record().offline || h.record().rows.isEmpty()) return null;
    return h;
  }
  /** The positions (O, L, C, R) this player commands in an army: one or two players an army move anything (Seats.ALL),
   *  three or more each his own sections, the CiC also the ones nobody holds (TableHost.mayControl). */
  String tableSeats(ccue.table.TableHost th, Side s) {
    Set<String> c = th.controls(th.myTag(), s.name());
    if (c.isEmpty()) return "";
    if (game.allies() != null) {   // four armies: the armies this computer holds, whoever else plays the side (in two a side FREE would give both)
      ccue.table.SeatRecord.Row r = th.record().row(th.myTag()); StringBuilder b = new StringBuilder();
      if (r != null) for (String k : r.holds) if (ccue.table.TableGame.armyOf(k).equals(s.name())) b.append(CcaTable.position(k.substring(k.indexOf(':') + 1)));
      if (b.indexOf("O") < 0 && b.indexOf("L") < 0 || th.record().playing(s.name()).size() <= 1) return Seats.ALL;   // alone on the side: both armies
      return b.toString();
    }
    if (th.mode(s.name()) != ccue.table.TableHost.Mode.SECTIONS) return Seats.ALL;
    StringBuilder b = new StringBuilder(); for (String k : c) b.append(CcaTable.position(k));
    return b.toString();
  }
  private String tableTurnSeen;
  /** Seat changes asked for in play are made at the end of the turn (TableHost.turnEnded). */
  void tableTurn() {
    ccue.table.TableHost th = liveTable(); if (th == null) return;
    String k = gameKey(game) + "#" + game.turn() + "#" + game.active();
    if (tableTurnSeen != null && !k.equals(tableTurnSeen) && k.startsWith(tableTurnSeen.substring(0, tableTurnSeen.indexOf('#') + 1))) th.turnEnded();
    tableTurnSeen = k;
  }

  // ---------------------------------------------------------------- Ask CiC notes (the Table spec)

  static final String ASK_CIC = "ASKCIC\u0001";
  /** A Field General's note to his Overall Commander, shown on the board of everyone at that army's table. */
  @Override public void askCic() {
    ccue.table.TableHost th = liveTable(); Side m = mySide();
    if (th == null || m == null) { panelFlash(I18n.t("ui.askCic.teamOnly")); return; }
    String text = JOptionPane.showInputDialog(holder, I18n.t("ui.askCic.prompt"), I18n.t("ui.askCic.title"), JOptionPane.QUESTION_MESSAGE);
    if (text == null || text.trim().isEmpty()) return;
    text = text.trim(); if (text.length() > 200) text = text.substring(0, 200);
    String from = String.join(" & ", tableLabels(th, m));
    table.broadcast(ASK_CIC + m.name() + "\u0001" + myName() + "\u0001" + from + "\u0001" + text);
    showAskCic(m, myName(), from, text);
  }
  List<String> tableLabels(ccue.table.TableHost th, Side s) {
    List<String> l = new ArrayList<>(); ccue.table.SeatRecord.Row r = th.record().row(th.myTag());
    if (r != null) for (String k : r.holds) if (ccue.table.TableGame.armyOf(k).equals(s.name())) l.add(th.label(k));
    return l;
  }
  void askCicArrived(String t) {
    if (!t.startsWith(ASK_CIC)) return;
    String[] f = t.substring(ASK_CIC.length()).split("\u0001", 4); if (f.length < 4) return;
    Side s; try { s = Side.valueOf(f[0]); } catch (RuntimeException e) { return; }
    if (mySide() != s && !observer()) return;   // the other army never sees them
    showAskCic(s, f[1], f[2], f[3]);
  }
  void showAskCic(Side s, String who, String from, String text) {
    String line = I18n.t("ui.askCic.note", who, from, text);
    if (panel != null) panel.boardNote(line);
    GameModule.getGameModule().warn(line);   // and in the chat, where it stays
  }

  // ---------------------------------------------------------------- Epic team play (Seats)
  String myName() { return shownName(); }
  /** The name shown in games (seats, logs, rooms): Quick setup's "Name to show in games", else VASSAL's name, which is
   *  never changed (core v0.40.0). */
  static String shownName() {
    String n = quickSetup == null ? "" : quickSetup.displayName();
    if (n != null && !n.isEmpty()) return n;
    Object rn = GameModule.getGameModule().getPrefs().getValue(GameModule.REAL_NAME); return rn == null ? "Player" : rn.toString();
  }
  /** The position a roster player sits in now: his roster seat, or the seat he has taken (hot seat). */
  char sittingIn(Side s, String name, String rosterSide) {
    String hot = game == null ? null : game.hotSeats().get(s.name() + "|" + name);
    return hot != null ? hot.charAt(0) : ScenarioBrowser.seatOf(toChoice(rosterSide));
  }
  /** Positions at a side's table with nobody sitting in them. */
  String emptyPositions(Side s) {
    int n = Seats.players(game); StringBuilder e = new StringBuilder();
    Set<Character> sat = new HashSet<>();
    PlayerRoster pr = roster();
    if (pr != null) for (PlayerRoster.PlayerInfo pi : pr.getPlayers()) if (sideOfRoster(pi.getSide()) == s) sat.add(sittingIn(s, pi.playerName, pi.getSide()));
    if (mySide() == s) sat.add(position(s));
    for (char p : Seats.positions(n).toCharArray()) if (!sat.contains(p)) e.append(p);
    return e.toString();
  }
  @Override public char position(Side s) {
    if (game == null || observer()) return 0;
    Side m = mySide();
    if (m == null) return 'O';
    if (m != s) return 0;
    ccue.table.TableHost th = liveTable();
    if (th != null) { String held = tableSeats(th, s); return held.isEmpty() ? 0 : held.charAt(0); }
    return sittingIn(s, myName(), PlayerRoster.getMySide());
  }
  @Override public String seats(Side s) {
    if (game == null || !canAct(s)) return "";
    ccue.table.TableHost th = liveTable();
    if (th != null) return tableSeats(th, s);
    int n = Seats.players(game);
    if (n <= 2 || mySide() == null) return Seats.ALL;
    return Seats.effective(n, position(s), emptyPositions(s));
  }
  @Override public void seats() { hotSeat(); }
  /** More... > Seats (as CCN UE 0.1.55): take an empty seat at your army's table, or go back to your own (logged for everyone). */
  void hotSeat() {
    if (table != null && liveTable() != null) { table.showWindow(); return; }   // the Table window replaces the seat list (core v0.37.0)
    Side m = mySide();
    if (game == null || m == null || Seats.players(game) <= 2) { panelFlash(I18n.t("ui.module.seatsTeamOnly")); return; }
    char own = ScenarioBrowser.seatOf(toChoice(PlayerRoster.getMySide())), now = position(m);
    List<Character> opts = new ArrayList<>(); List<String> labels = new ArrayList<>();
    if (now != own) { opts.add(own); labels.add(I18n.t("ui.module.seatBack", ScenarioBrowser.seatName(game, m, own))); }
    for (char p : emptyPositions(m).toCharArray()) if (p != own) { opts.add(p); labels.add(ScenarioBrowser.seatName(game, m, p)); }
    if (opts.isEmpty()) { panelFlash(I18n.t("ui.module.seatsNone")); return; }
    Object pick = JOptionPane.showInputDialog(holder, I18n.t("ui.module.seatsAsk", ScenarioBrowser.seatName(game, m, now)), I18n.t("ui.module.seats"), JOptionPane.QUESTION_MESSAGE, null, labels.toArray(), labels.get(0));
    if (pick == null) return;
    char to = opts.get(labels.indexOf(pick.toString()));
    try { act(new Action(Action.Type.NOTE, "SEAT", m.name(), myName(), String.valueOf(own), String.valueOf(to))); } catch (IllegalArgumentException ex) { panelFlash(I18n.err(game, ex)); }
  }
  /** Secure dice in team play: one client a side answers roll requests and publishes the chain commitment — the
   *  Overall Commander's, else the first Field General present (Center, Left, Right, Left and Right). */
  boolean amResponder() {
    Side m = mySide(); if (m == null) return false;
    PlayerRoster pr = roster(); if (pr == null) return true;
    String best = null; int bestRank = 99;
    for (PlayerRoster.PlayerInfo pi : pr.getPlayers()) if (sideOfRoster(pi.getSide()) == m) {
      int rank = "OCLRF".indexOf(ScenarioBrowser.seatOf(toChoice(pi.getSide())));
      if (rank < bestRank || (rank == bestRank && pi.playerId.compareTo(best) < 0)) { bestRank = rank; best = pi.playerId; }
    }
    return best == null || best.equals(GameModule.getUserId());
  }
  static String rosterName(Side s) { return s == Side.TOP ? ROSTER_TOP : ROSTER_BOTTOM; }
  boolean observer() {
    if (ReviewGame.on()) return true;   // a review game: both sides watch
    String s = PlayerRoster.getMySide();
    return s != null && mySide() == null && !s.toLowerCase(Locale.ROOT).startsWith("solo") && !s.toLowerCase(Locale.ROOT).startsWith("referee") && !s.toLowerCase(Locale.ROOT).startsWith("moderator");
  }

  @Override public boolean canAct(Side s) {
    if (game == null || s == null || observer() || seatClash != null) return false;
    if (bridgeOut != null && bridgeWaiting) return false;   // a v4.3 room, the hands not dealt yet: nobody's move
    ccue.table.TableHost th = liveTable();
    if (th != null && (!th.record().started || th.controls(th.myTag(), s.name()).isEmpty())) return false;   // the Table: nothing before Start, nothing of an army not played
    Side m = mySide();
    return m == null || m == s;
  }
  @Override public Side viewSide() {
    Side m = mySide();
    if (m != null) return m;
    Decision d = game.decision();
    return d != null && d.side != null ? d.side : game.active();
  }
  @Override public String playerName(Side s) {
    ccue.seat.SeatPlayers.Choice ai = game == null ? null : ccue.seat.SeatPlayers.choice(game.options());
    if (ai != null && s.name().equals(ai.side)) return BOT_NAME + " (AI)";   // shown by its name, marked (AI), as CCN's bots
    String any = null;
    for (PlayerRoster pr : GameModule.getGameModule().getComponentsOf(PlayerRoster.class))
      for (PlayerRoster.PlayerInfo pi : pr.getPlayers()) {
        if (rosterName(s).equalsIgnoreCase(pi.getSide())) return pi.playerName;
        if (any == null && sideOfRoster(pi.getSide()) == s) any = pi.playerName;
      }
    return any;
  }

  @Override public void act(Action a) {
    // by email: nothing until the opponent's moves since the last visit have all been shown (Neptune's two-copy test,
    // 31 Dec 2026: an action made mid-replay was applied to a part-replayed game and then lost in the resync)
    if (server.playingBack()) { panelFlash(I18n.t("ui.server.playBackWait")); return; }
    showAll();   // never on a position missing a step already received
    Decision d = game.decision();
    boolean concede = a.type == Action.Type.CONCEDE && canAct(Side.valueOf(a.arg(0))) && canSeeHand(Side.valueOf(a.arg(0)));
    boolean note = a.type == Action.Type.NOTE && a.args.size() > 1 && canAct(Side.valueOf(a.arg(1))) && (!"VISIT".equals(a.arg(0)) || canSeeHand(Side.valueOf(a.arg(1))));
    if (a.type != Action.Type.OVERRIDE && !concede && !note && (d == null || !canActOn(d))) throw new IllegalArgumentException(I18n.t("ui.module.notYourDecision"));
    if (d != null && d.kind == Decision.Kind.ORDER && ccaue.engine.Seats.players(game) > 2 && a.type != Action.Type.OVERRIDE && !concede && !note) {
      // team play: a general next to the unit may order it or take its order back; the rest of the ordering (ending it,
      // a section) stays with the general(s) the card was given to (Mark, 22 Nov 2026)
      boolean piece = a.type == Action.Type.ORDER || a.type == Action.Type.UNORDER;
      Piece p = null; if (piece) try { p = game.piece(a.intArg(0)); } catch (RuntimeException e) { p = null; }
      boolean ok;
      if (piece) ok = p != null && canActPiece(d, p);
      else if (ccaue.engine.Epic.sim(game) && a.type == Action.Type.ORDERS_DONE && a.arg(0) != null && !a.arg(0).isEmpty()) {   // EPIC_SIM: his own card's Done
        ccaue.engine.Epic.Issue is = null; try { is = game.epic.issue(a.intArg(0)); } catch (RuntimeException e) { is = null; }
        ok = is != null && ccaue.engine.Seats.finishOk(game, is, seats(d.side));
      }
      else if (ccaue.engine.Epic.sim(game) && (a.type == Action.Type.ROLL || a.type == Action.Type.DECLINE)) ok = a.arg(0) != null && seats(d.side).contains(a.arg(0));   // his own Initiative die
      else ok = canFinish(d);
      if (!ok) throw new IllegalArgumentException(I18n.t("ui.module.notYourDecision"));
    }
    if (d != null && d.kind == Decision.Kind.EPIC_INITIATIVE && ccaue.engine.Epic.sim(game) && ccaue.engine.Seats.players(game) > 2 && a.arg(0) != null
        && (a.type == Action.Type.ROLL || a.type == Action.Type.DECLINE) && !seats(d.side).contains(a.arg(0)))
      throw new IllegalArgumentException(I18n.t("ui.module.notYourDecision"));   // EPIC_SIM: each Field General rolls his own die
    // against a v4.3 player (the live bridge): made here, as v4.3 rolls at the player's own table, and passed on to the hidden
    // v4.3 player, who does it in v4.3. Answering the v4.3 player's attack (standing, evading) is not made here: the attack's dice
    // are theirs, rolled in v4.3, and the step comes back from the room with them (boardgame pace, Mark, 21 Dec 2026)
    if (bridgeOut != null) {
      if (bridgeWaiting) { panelFlash(I18n.t("ui.v4room.notYet")); return; }
      // First Strike too: its card and dice are played in v4.3 at once, and the fight comes back from the room with the
      // attack's dice (rolled before it or after: they count only if the attacker stays; 22 Dec 2026)
      boolean fs = a.arg(0) != null && "FIRST_STRIKE".equals(a.arg(0));
      if (d != null && d.kind == Decision.Kind.RESPOND && game.active() != d.side && a.type == Action.Type.RESPOND && (fs || "STAND".equals(a.arg(0)) || "NONE".equals(a.arg(0)) || "EVADE".equals(a.arg(0)))) {
        if (bridgeStandAt != game.historySize()) { bridgeStandAt = game.historySize(); bridgeOut.accept(a.encode()); panelFlash(I18n.t(fs ? "ui.v4room.firstStrike" : "ui.v4room.theirDice")); }
        return;
      }
      actLocal(a); return;
    }
    // an action made while the one before is still being checked (two in a row, as a click that ends Orders and picks
    // the unit) waits its turn and is then checked in its turn: nothing is dropped (review of 0.1.128, 22 Nov 2026)
    if (checking || (!queued.isEmpty() && !queueDraining)) { queued.add(a); if (!checking) drainQueued(); return; }   // (nothing being checked: the waiting ones go now, in order)
    if (!rollPending.isEmpty() || !awaitingCommit.isEmpty() || serviceBusy) { panelFlash(I18n.t("ui.module.secureWaiting")); return; }
    // secure dice (the UE dice service, or agreed with a connected opponent): whether the action is legal and rolls or
    // draws is found on a copy of the game, a whole-game replay, on a worker (core standards "Use every core; nothing
    // slow on the event thread"; Mark, 22 Nov 2026: "the local player needs near-instant feedback that their action is
    // accepted (or not)"). The click is acknowledged at once and nothing else can be done until the answer is back.
    if (game.hiddenHands()) {   // hidden hands: checked as this computer sees it (own cards named shown), on a worker; a roll, a draw or a reshuffle goes to the service
      hidden.attach(game, handSide());
      final Game at = game; final List<String> h = at.encodedHistory(); final String core = a.core(); final Side me = handSide();
      final Game snap = at.copy();   // a copy with this computer's view, in a moment; a replay only when it cannot be copied
      checking = true; if (panel != null) panel.note(I18n.t("ui.module.checking"));
      ccue.engine.Workers.run(() -> {
        Game r = snap != null ? snap : Game.replayHidden(at.scenario, h, hidden::opener, me, false); r.noRestore = true; Action t = Action.decode(core); HiddenHands.prepare(r, t);   // (a copy thrown away: never put back)
        try { r.applyRecorded(t); return t.random(); }
        catch (HiddenHands.NeedDeal | HiddenHands.NeedBack | HiddenHands.NeedPass | HiddenHands.NeedPutBack n) { return true; }
        catch (HiddenHands.NeedReveal n) { return t.random(); }
      }, SwingUtilities::invokeLater, rolls -> {
        checking = false;
        if (panel != null) panel.note(null);
        if (game != at || game.historySize() != h.size()) { queued.addFirst(a); drainQueued(); return; }
        try { if (rolls) serviceRoll(Action.decode(core), null); else actLocal(a); } catch (IllegalArgumentException ex) { refused(ex); }
        drainQueued();
      }, ex -> { checking = false; if (panel != null) panel.note(null); refused(ex); drainQueued(); });
      return;
    }
    boolean dice = game.diceGame() != null, secure = !dice && securePlay();
    if (dice || secure) {
      final Game at = game; final List<String> h = at.encodedHistory(); final String core = a.core();
      final Game snap = at.copy();   // here, on the event thread, in a moment (0.1.137); a replay only if it cannot be copied
      checking = true; if (panel != null) panel.note(I18n.t("ui.module.checking"));
      ccue.engine.Workers.run(() -> {
        Game copy = snap != null ? snap : Game.replay(at.scenario, h); copy.applyRecorded(Action.decode(core));   // legal? (throws if not)
        return copy.lastStepRevealed();
      }, SwingUtilities::invokeLater, rolls -> {
        checking = false;
        if (panel != null) panel.note(null);
        // another seat acted meanwhile: this answer is for the old position, so the action is checked again on the
        // new one (legal there or refused there, never silently dropped: review of 0.1.128)
        if (game != at || game.historySize() != h.size()) { queued.addFirst(a); drainQueued(); return; }
        try {
          if (!rolls) actLocal(a);
          else if (dice) serviceRoll(Action.decode(core), null);
          else requestRoll(Action.decode(core));
        } catch (IllegalArgumentException ex) { refused(ex); }
        drainQueued();
      }, ex -> { checking = false; if (panel != null) panel.note(null); refused(ex); drainQueued(); });
      return;
    }
    actLocal(a);
  }
  /** An action checked in the background is waiting for its answer. */
  boolean checking;
  /** Actions made while one was being checked or rolled, in order: each goes in its turn. */
  final java.util.ArrayDeque<Action> queued = new java.util.ArrayDeque<>();
  boolean queueDraining;
  /** The next waiting action, once nothing is being checked or rolled (on the event thread). */
  void drainQueued() {
    if (!SwingUtilities.isEventDispatchThread()) { SwingUtilities.invokeLater(this::drainQueued); return; }
    if (queued.isEmpty() || checking || !rollPending.isEmpty() || !awaitingCommit.isEmpty() || serviceBusy || game == null) return;
    Action next = queued.poll();
    queueDraining = true;
    try { act(next); } catch (IllegalArgumentException ex) { refused(ex); } finally { queueDraining = false; }
    if (!checking && rollPending.isEmpty() && awaitingCommit.isEmpty() && !serviceBusy) drainQueued();
  }
  /** The game refused an action checked in the background: said as a refusal at the table is (flashed, with the beep). */
  void refused(Throwable ex) { if (panel != null) panel.refused(ex); else panelFlash(String.valueOf(ex.getMessage())); }
  /** Waiting for the dice service. */
  boolean serviceBusy;
  /** The highest dice-service number this client has been given (numbers used by undone actions stay used). */
  int serviceHigh;
  /** Ask the dice service for this action's seed (in the background), then apply it as usual. start: the options of a
   *  game being started (the opening deal), or null. If the service cannot be reached, the player may roll here instead. */
  void serviceRoll(Action x, Set<String> start) {
    String gid = start != null ? null : game.diceGame();
    if (start != null) for (String o : start) if (o.startsWith("DICE:")) gid = o.substring(5);
    final String g = gid; final int seq = start != null ? 1 : Math.max(game.nextServiceSeq(), serviceHigh + 1); final String hash = Fair.actionHash(x.core());
    serviceBusy = true; panelFlash(I18n.t("ui.module.serviceWaiting"));
    new Thread(() -> {
      DiceService.Roll r = null; Exception err = null;
      for (int attempt = 0; attempt < 2 && r == null; attempt++) {   // a network failure is tried once more
        try { r = DiceService.roll(g, seq, hash); err = null; }
        catch (DiceService.Refused e) { err = e; break; }
        catch (Exception e) { err = e; }
      }
      final DiceService.Roll res = r; final Exception fail = err;
      SwingUtilities.invokeLater(() -> {
        serviceBusy = false;
        if (res != null) {
          serviceHigh = Math.max(serviceHigh, res.n);
          x.withSeed('S', res.seed, res.n + ":" + res.sig);
          try { if (start != null) startWith(x); else actLocal(x); }
          catch (IllegalArgumentException ex) { panelFlash(I18n.err(game, ex)); }
          drainQueued();   // then the actions made meanwhile, in their turn
          return;
        }
        // capacity limits and network trouble: the player may roll here (unsecured); a refused number is a fault to report
        boolean fault = fail instanceof DiceService.Refused && !((DiceService.Refused) fail).capacity() && ((DiceService.Refused) fail).status == 409;
        String why = fail == null ? "" : (fail instanceof DiceService.Refused ? ((DiceService.Refused) fail).status + ": " : "") + fail.getMessage();
        // banned (core v0.95.0): said plainly once in the chat, and rolled here, marked not secured; no question
        int ok = ccue.vassal.FairPlaySignIn.refused(fail, holder, I18n::t, null) ? JOptionPane.YES_OPTION : JOptionPane.showConfirmDialog(holder, I18n.t(fault ? "ui.module.serviceRefused" : "ui.module.serviceDown", why), I18n.t("ui.module.secureTitle"), JOptionPane.YES_NO_OPTION, fault ? JOptionPane.WARNING_MESSAGE : JOptionPane.QUESTION_MESSAGE);
        if (ok != JOptionPane.YES_OPTION) { queued.clear(); return; }   // not rolled: what was made after it goes too
        Action local = Action.decode(x.core());
        try { if (start != null) startWith(local); else actLocal(local); } catch (IllegalArgumentException ex) { panelFlash(I18n.err(game, ex)); }
        drainQueued();
      });
    }, "ccaue-dice").start();
  }
  /** A game between two players begun with sign-in required (FairPlaySignIn.OPTION; Mark, 31 Dec 2026: "make it
   *  mandatory", solo aside): nobody acts in it without signing in with Discord; the action is made once they have. */
  private boolean signInFirst(Action a) {
    if (game == null || !game.option(ccue.vassal.FairPlaySignIn.OPTION) || mySide() == null || a.type == Action.Type.CONCEDE || a.type == Action.Type.NOTE
        || ccue.vassal.AccountIdentity.get().signedIn()) return false;
    SwingUtilities.invokeLater(() -> ccue.vassal.FairPlaySignIn.gate(holder, I18n::t, () -> { try { actLocal(a); } catch (IllegalArgumentException ex) { panelFlash(I18n.err(game, ex)); } }, null));
    return true;
  }

  /** Apply here and send to everyone (randomness, if any, made by this client: unsecured). */
  void actLocal(Action a) {
    if (signInFirst(a)) return;
    Decision d = game.decision();
    if (game.hiddenHands()) {   // hidden hands: own cards named are shown; what the service must do first is asked, then the action is made again
      hidden.attach(game, handSide());
      HiddenHands.prepare(game, a);
      try {
        Game c = game.copy();   // what the action needs, found on a copy first: the real game is not replayed for each card asked for
        if (c != null) { Action t = Action.decode(a.encode()); try { c.applyRecorded(t); } catch (HiddenHands.Need n) { if (a.seed() == null && t.seed() != null) a.withSeed('L', t.seed(), null); throw n; /* the dice this need was found with stay */ } catch (RuntimeException e) { /* the real game decides */ } }
        game.applyRecorded(a);
      }
      catch (HiddenHands.Need n) { hidden.resolve(game, game.hiddenGame(), a, n, () -> { try { actLocal(a); } catch (IllegalArgumentException ex) { panelFlash(I18n.err(game, ex)); } drainQueued(); },   // then the actions made meanwhile (the two-copy test, 31 Dec 2026: else they waited for ever)
          ex -> { panelFlash(I18n.t("ui.hidden.serviceDown", String.valueOf(ex.getMessage()))); queued.clear(); }); return; }   // not made: what was made after it goes too (as a roll not made)
    } else
    game.apply(a);
    redo.clear();   // a new step: nothing to put back   // throws if illegal; on success a carries its recorded dice and draws
    madeHere.add(a.encode());
    timelineAction(true);
    if (a.type == Action.Type.NOTE && "SEAT".equals(a.arg(0))) recordSeats();   // a hot seat taken or left
    if (bridgeOut != null) {   // the live bridge: to the hidden v4.3 player, who does it in v4.3; logged here only
      try { GameModule.getGameModule().getLogger().log(new ActionCmd(d == null || d.side == null ? "" : d.side.name(), a.encode())); } catch (RuntimeException ignored) { }
      bridgeOut.accept(a.encode());
    } else {
      GameModule.getGameModule().sendAndLog(new ActionCmd(d == null || d.side == null ? "" : d.side.name(), a.encode()));
      recordPrint(); sendCheck();
      server.sent(d == null || d.side == null ? "" : d.side.name());   // a turn-based game: its room gets it too
    }
    AutoLog.flushSoon();
    TestReports.acted(this);   // played here: its report is offered at its close or after a crash (Mark, 6 Dec 2026)
    if (panel != null) { if (SwingUtilities.isEventDispatchThread()) panel.refresh(); else SwingUtilities.invokeLater(panel::refresh); }
  }

  boolean opponentPresent() {
    Side m = mySide();
    if (m == null || GameModule.getGameModule().getServer() == null || !GameModule.getGameModule().getServer().isConnected()) return false;
    for (PlayerRoster pr : GameModule.getGameModule().getComponentsOf(PlayerRoster.class))
      for (PlayerRoster.PlayerInfo pi : pr.getPlayers()) if (sideOfRoster(pi.getSide()) == m.other()) return true;
    return false;
  }

  private String undoSeenAt, undoSeen;
  /** #30: Undo is greyed at a seat that did not take the last step, the hover saying whose it was (worked out once per step). */
  @Override public String undoHint() {
    if (game == null || observer() || mySide() == null || game.historySize() <= 1) return null;   // solo and hot-seat: always this player's
    String key = game.historySize() + "|" + PlayerRoster.getMySide() + "|" + seats(mySide());
    if (key.equals(undoSeenAt)) return undoSeen;
    // whose the last step was: the decision it answered, kept by the game (0.1.137; no replay to the step before)
    Decision bd = game.decisionBeforeLast();
    undoSeen = bd == null || bd.side == null || canActOn(bd) ? null : I18n.t("ui.panel.undoTheirs", ScenarioBrowser.army(game.scenario, bd.side));
    undoSeenAt = key;
    return undoSeen;
  }
  /** Undo and Redo (core Undo and UndoRedo; Mark, 19 Nov 2026: "standardise on the undo/redo rules in CCN"): the side
   *  whose limit applies, or null for none (solo and hot-seat). Against the computer, the person's side. */
  Side undoSide() {
    Side m = mySide();
    if (m != null) return m;
    ccue.seat.SeatPlayers.Choice c = game == null ? null : ccue.seat.SeatPlayers.choice(game.options());
    try { return c == null ? null : Side.valueOf(c.side).other(); } catch (RuntimeException e) { return null; }
  }
  /** Why the last step can't be undone here (translated; "" for nothing to say), or null if it can. Back one step at a
   *  time over this player's own steps, to the last that rolled dice or drew cards (core Undo.refusal); in Epic team
   *  play only a step this seat made (undoHint). */
  String undoRefusal() {
    if (game == null) return "";
    if (replayingLog()) return game.historySize() > 1 ? null : "";   // a log being read: back through it freely, only on this screen
    if (!ccue.engine.PlayFlow.undoAllowed(game.option(Game.TOUCH_MOVE))) return game.historySize() > 1 ? I18n.t("ui.module.undoTouchMove") : "";   // touch move: nothing is taken back, card play included
    if (bridgeOut != null && bridgeWaiting) return "";   // a v4.3 game not begun
    // a v4.3 game: Back takes back this player's own last step as anywhere (never past dice, a draw or the other player's
    // step), and the hidden v4.3 player takes it back in v4.3 (22 Dec 2026, Mark: "fix the ... undo")
    String k = ccue.engine.Undo.refusal(false, replayingLog(), observer(), false, game.historySize(), game::stepRevealed, game::stepActor, undoSide(), game::stepCorrection);
    if (k != null) return k.isEmpty() ? k : I18n.t(k);
    String theirs = undoHint();
    return theirs;
  }
  @Override public boolean canUndo() { return undoRefusal() == null; }
  @Override public String undoWhyNot() { return undoRefusal(); }
  @Override public void requestUndo() {
    showAll();   // Back takes back the last step received too, never one still waiting its turn
    if (replayingLog()) { replayBack(); return; }
    String why = undoRefusal();
    if (why != null) { if (!why.isEmpty()) panelFlash(why); return; }
    if (!rollPending.isEmpty() || !awaitingCommit.isEmpty() || serviceBusy) { panelFlash(I18n.t("ui.module.secureWaiting")); return; }
    List<String> h = game.encodedHistory();
    List<String> back = new ArrayList<>(h.subList(0, h.size() - 1));
    if (bridgeOut != null) {   // a v4.3 game: taken back here and in v4.3 (no Redo: make the step again)
      loadState(scenarioName, back);
      bridgeOut.accept("UNDO " + back.size());
      GameModule.getGameModule().warn(I18n.t("ui.module.undone"));
      return;
    }
    redo.undone(h.get(h.size() - 1), h.size()); redoGame = h.get(0);
    loadState(scenarioName, back);
    sendAndLogEach(state(back));
    server.undone(back.size());   // a turn-based game: its room takes back the same step
    GameModule.getGameModule().warn(I18n.t("ui.module.undone"));
  }
  // ---------------------------------------------------------------- back and forward through a log being read

  /** Mark, 24 Nov 2026: "log file replay - does undo not work? (Pg Up should also do it and Ctrl/Cmd-Z)". While VASSAL
   *  reads a log, Undo (Page Up, Ctrl/Cmd-Z) steps this screen back through the game, one step at a time, and Redo (Page
   *  Down, Ctrl/Cmd-Shift-Z) forward again; nothing is sent or logged. The game as far as the log has been read is kept
   *  here; VASSAL's own next step first comes back to it and then goes on. Possibly core (cc-ue-core seeding). */
  List<String> replayLive;
  void replayBack() {
    if (game == null || game.historySize() <= 1 || scenarioText == null) return;
    List<String> h = game.encodedHistory();
    if (replayLive == null) replayLive = new ArrayList<>(h);
    replayShow(new ArrayList<>(h.subList(0, h.size() - 1)));
  }
  void replayForward() {
    if (replayLive == null || game == null) return;
    int n = game.historySize();
    if (n >= replayLive.size()) { replayLive = null; return; }
    try { game.applyRecorded(Action.decode(replayLive.get(n))); }
    catch (RuntimeException ex) { replayShow(new ArrayList<>(replayLive.subList(0, n + 1))); return; }
    replayed();
  }
  /** Back to the game as far as the log has been read (before VASSAL's next step). */
  void replayCatchUp() {
    if (replayLive == null || game == null) return;
    List<String> live = replayLive; replayLive = null;
    if (game.historySize() < live.size()) {
      try { game = Game.replay(Scenario.parse(scenarioText), live); }
      catch (RuntimeException ex) { GameModule.getGameModule().warn(I18n.t("ui.module.rebuildFailed", I18n.err(game, ex))); }
    }
  }
  void replayShow(List<String> history) {
    try { game = Game.replay(Scenario.parse(scenarioText), history); }
    catch (RuntimeException ex) { GameModule.getGameModule().warn(I18n.t("ui.module.rebuildFailed", I18n.err(game, ex))); return; }
    replayed();
  }
  void replayed() {
    if (replayLive != null && game.historySize() >= replayLive.size()) replayLive = null;
    if (replayLive != null && game.historySize() == replayLive.size() - 1) panelFlash(I18n.t("ui.module.replayBack", game.historySize(), replayLive.size()));   // once, on the first step back
    SwingUtilities.invokeLater(() -> { if (panel != null) panel.refresh(); });
  }

  /** The steps undone in this game, for Redo (never saved; a new step clears them). */
  final ccue.engine.Undo.Redo redo = new ccue.engine.Undo.Redo();
  /** The game the redo list belongs to (its first action). */
  String redoGame;
  @Override public boolean canRedo() {
    if (replayingLog()) return game != null && replayLive != null && game.historySize() < replayLive.size();
    return game != null && !replayingLog() && !observer() && redoGame != null && game.historySize() > 0 && redoGame.equals(game.firstAction()) && redo.canRedo(game.historySize());
  }
  @Override public int redoSteps() { return !canRedo() ? 0 : replayingLog() ? replayLive.size() - game.historySize() : redo.size(); }
  /** Redo: the next undone step put back as it was played, with its recorded results (nothing new is rolled or drawn). */
  @Override public void requestRedo() {
    showAll();
    if (!canRedo()) return;
    if (replayingLog()) { replayForward(); return; }
    if (!rollPending.isEmpty() || !awaitingCommit.isEmpty() || serviceBusy) { panelFlash(I18n.t("ui.module.secureWaiting")); return; }
    String step = redo.redo(game.historySize());
    if (step == null) return;
    Decision d = game.decision();
    try { game.applyRecorded(Action.decode(step)); }
    catch (IllegalArgumentException ex) { redo.clear(); panelFlash(I18n.err(game, ex)); return; }
    madeHere.add(step);
    timelineAction(true);
    GameModule.getGameModule().sendAndLog(new ActionCmd(d == null || d.side == null ? "" : d.side.name(), step));
    recordPrint(); sendCheck();
    server.sent(d == null || d.side == null ? "" : d.side.name());
    GameModule.getGameModule().warn(I18n.t("ui.module.redone"));
    AutoLog.flushSoon();
    if (panel != null) panel.refresh();
  }

  @Override public void requestOverride(Action a) {
    if (!opponentPresent()) { act(a); return; }
    Game copy = game.copyOrReplay();   // legal? (throws if not)
    copy.apply(Action.decode(a.encode()));
    String id = requestTag + "-" + (++requestSeq);
    pendingOverrides.put(id, a);
    GameModule.getGameModule().getServer().sendToOthers(new RequestCmd(id, "OVERRIDE", mySide().name(), a.encode()));
    panelFlash(I18n.t("ui.module.overrideProposed"));
    if (panel != null) panel.refresh();   // the Turn rules off… button shows it waits
  }

  @Override public boolean manualAsked() { for (Action a : pendingOverrides.values()) if ("MANUAL".equals(a.arg(0)) && !"0".equals(a.arg(2))) return true; return false; }
  @Override public void withdrawManual() { pendingOverrides.values().removeIf(a -> "MANUAL".equals(a.arg(0)) && !"0".equals(a.arg(2))); if (panel != null) panel.refresh(); }

  void onRequest(RequestCmd r) {
    if (game != null && r.kind.equals("COMMIT")) { sideCommit.put(r.from, r.payload); chainHead.putIfAbsent(r.payload, r.payload); }   // every computer checks every secured roll
    if (game == null || mySide() == null || mySide().name().equals(r.from)) return;
    if (r.kind.equals("COMMITQ")) { if (amResponder()) sendCommit(); return; }
    if (r.kind.equals("COMMIT")) {   // the opponent's commitment: keep it, and send ours if they do not have it yet
      boolean fresh = !r.payload.equals(peerCommit);
      peerCommit = r.payload;
      if (fresh && amResponder()) sendCommit();
      if (!awaitingCommit.isEmpty()) { List<Action> w = new ArrayList<>(awaitingCommit); awaitingCommit.clear(); SwingUtilities.invokeLater(() -> { for (Action a : w) requestRoll(a); }); }
      return;
    }
    if (r.kind.equals("ROLL")) { if (amResponder()) SwingUtilities.invokeLater(() -> answerRoll(r)); return; }
    if (r.kind.equals("REDOROLL")) {   // the other side asks for an unverified roll of ours to be rolled again
      String[] p = r.payload.split("\u0001");
      boolean mine = false; if (p.length == 4) synchronized (madeHere) { for (String m : madeHere) if (Action.decode(m).core().equals(p[0])) mine = true; }   // the computer that made it
      if (mine) SwingUtilities.invokeLater(() -> doRedo(p[0], p[1], p[2], p[3]));
      return;
    }
    if (r.kind.equals("RESTART")) { if (amResponder()) SwingUtilities.invokeLater(() -> flow.answerRestart(r)); return; }
    if (!amResponder()) return;   // team play: the Overall Commander answers for his army
    SwingUtilities.invokeLater(() -> {
      String who = I18n.side(game, Side.valueOf(r.from));
      int ok = JOptionPane.showConfirmDialog(holder, I18n.t("ui.module.askOverride", who, describeOverride(r.payload)), I18n.t("ui.module.requestTitle"), JOptionPane.YES_NO_OPTION);
      GameModule.getGameModule().getServer().sendToOthers(new ReplyCmd(r.id, ok == JOptionPane.YES_OPTION));
    });
  }
  String describeOverride(String enc) {
    Action a = Action.decode(enc);
    if ("MANUAL".equals(a.arg(0)) && "ALL".equals(a.arg(1)) && game != null) return I18n.t("ui.manual.askAll", a.args.size() > 3 ? a.arg(3) : "");   // 0.1.92
    String why = a.args.isEmpty() ? "" : a.args.get(a.args.size() - 1);
    if ("CATCHUP".equals(a.arg(0)) && game != null && game.catchUpSide() != null) return I18n.t("ui.module.overrideDetail", I18n.t("ui.panel.catchUp", I18n.side(game, game.catchUpSide())), why);   // 0.1.416: words, not the tag
    if ("OPTION".equals(a.arg(0)) && game != null && a.args.size() > 2) return I18n.t("1".equals(a.arg(2)) ? "log.optionOn" : "log.optionOff", I18n.t(Game.optionKey(a.arg(1))), why);
    if ("MANUAL".equals(a.arg(0)) && game != null) return I18n.t("ui.manual.ask", I18n.side(game, Side.valueOf(a.arg(1))), a.args.size() > 3 ? a.arg(3) : "");   // #32
    return I18n.t("ui.module.overrideDetail", String.join(" ", a.args.subList(0, Math.max(0, a.args.size() - 1))), a.args.isEmpty() ? "" : a.args.get(a.args.size() - 1));
  }
  void onReply(ReplyCmd r) {
    if (flow.onReply(r)) return;
    if (rollPending.containsKey(r.id)) {   // the opponent's client could not answer (e.g. it restarted): ask again with its new commitment
      Action a = rollPending.remove(r.id); rollValue.remove(r.id); String pin = rollPin.remove(r.id);
      SwingUtilities.invokeLater(() -> {
        if (peerCommit != null && !peerCommit.equals(pin)) requestRoll(a);
        else { peerCommit = null; awaitingCommit.add(a); }
      });
      return;
    }
    if (!pendingOverrides.containsKey(r.id)) return;
    Action a = pendingOverrides.remove(r.id);
    SwingUtilities.invokeLater(() -> {
      if (!r.accepted) { panelFlash(I18n.t("ui.module.declined")); if (panel != null) panel.refresh(); return; }
      try { act(Action.decode(a.encode())); } catch (IllegalArgumentException ex) { panelFlash(I18n.err(game, ex)); }
      if (panel != null) panel.refresh();
    });
  }
  void panelFlash(String s) { GameModule.getGameModule().warn(I18n.t("ui.module.flash", s)); }

  // ---------------------------------------------------------------- the computer opponent (cc-ue-core v0.7.0 computer seat)
  /** Runs the computer's seat; null until set up. */
  ComputerSeatTimerRef computer;
  /** A thin holder so the rest of the module needs no generics. */
  static final class ComputerSeatTimerRef {
    final ccue.ui.ComputerSeatTimer<Game, Action> timer;
    ComputerSeatTimerRef(ccue.ui.ComputerSeatTimer<Game, Action> t) { timer = t; }
    void cancel() { timer.cancel(); }
    boolean thinking() { return timer.thinking(); }
  }
  /** The pace preference (Slow, Normal, Fast), set from the step bar too. */
  VASSAL.configure.StringEnumConfigurer aiPacePref; String[] aiPaces;
  /** Stepping through the computer's turn (core v0.82.0 BotStepBar): Pause, Next move, Auto and the pace. */
  final ccue.ui.BotStepBar.Host botStepHost = new ccue.ui.BotStepBar.Host() {
    public String botName() { return BOT_NAME; }
    public boolean botToPlay() { return computer != null && game != null && !replayingLog() && computerSeatNow(game) != null; }
    public boolean thinking() { return computer != null && computer.thinking(); }
    public boolean holding() { return computer != null && computer.timer.loop().holding(); }
    public void setPace(int i) { if (aiPacePref != null && i >= 0 && i < aiPaces.length) aiPacePref.setValue(aiPaces[i]); }
    public String text(String key, Object... args) { return I18n.has(key) ? I18n.t(key, args) : null; }
  };
  @Override public ccue.ui.BotStepBar.Host botSteps() { return computer == null ? null : botStepHost; }
  /** The seat the computer is playing in this game, kept between choices. */
  ccue.seat.SeatPlayer.Seat<Game, Action> computerSeat; Game computerSeatFor; String computerSeatLevel;
  boolean computerUnavailableSaid;
  void computerSeatSetUp(GameModule gm) {
    try { Class.forName("ccaue.vassal.ComputerPlayers").getDeclaredMethod("registerBuiltIn", String.class).invoke(null, VERSION); }   // the Guest Module carries no computer players (Mark, 16 Nov 2026)
    catch (ReflectiveOperationException | LinkageError e) { /* the Guest: no Opponent choice */ }
    if (!ccue.seat.SeatPlayers.available()) return;
    { // Preferences: the computer's pace, and whether it says why it made each choice
      String[] paces = { I18n.t("ui.prefs.aiPace.slow"), I18n.t("ui.prefs.aiPace.normal"), I18n.t("ui.prefs.aiPace.fast") };
      VASSAL.configure.StringEnumConfigurer pc = new VASSAL.configure.StringEnumConfigurer("ccaue.AI_PACE", I18n.t("ui.prefs.aiPace"), paces);
      pc.setValue(paces[1]);
      addPref(gm, pc);
      aiPacePref = pc; aiPaces = paces;
      Runnable ap = () -> { int i = Arrays.asList(paces).indexOf(pc.getValueString()); ccue.seat.SeatPlayers.paceMs = ccue.seat.SeatPlayers.PACE_MS[i < 0 ? 1 : i]; };
      ap.run(); pc.addPropertyChangeListener(e -> ap.run());
      VASSAL.configure.BooleanConfigurer why = new VASSAL.configure.BooleanConfigurer("ccaue.AI_WHY", I18n.t("ui.prefs.aiWhy"), Boolean.FALSE);
      addPref(gm, why);
      aiWhyPref = () -> Boolean.TRUE.equals(why.booleanValue());
      ccue.seat.SeatPlayers.sayWhy = aiWhyPref;   // told in the chat only when asked; kept beside the log always (reasoned, core v0.123.0)
    }
    ccue.ui.ComputerSeatTimer<Game, Action> t = new ccue.ui.ComputerSeatTimer<>(new ccue.seat.ComputerSeat.Host<Game, Action>() {
      public Game game() { return game; }
      public ccue.seat.SeatPlayer.Seat<Game, Action> seatFor(Game g) { return computerSeatNow(g); }
      // the computer thinks on a copy taken here, on the event thread, once per step; the worker copies that copy (0.1.137)
      Game pristine; Game pristineOf; int pristineAt = -1;
      public List<String> history(Game g) {
        if (g != pristineOf || g.historySize() != pristineAt) { pristine = g.copy(); pristineOf = g; pristineAt = g.historySize(); }
        return g.encodedHistory();
      }
      public Game copy(Game g, List<String> h) {
        Game p = pristine;
        if (p != null && pristineOf == g && p.historySize() == h.size()) { Game c = p.copy(); if (c != null) return c; }
        return Game.replay(g.scenario, h);
      }
      public void apply(Action a) {
        Decision d = game == null ? null : game.decision();
        whySide = d == null || d.side == null ? "" : d.side.name();
        computerAct(a);
      }
      public boolean busy() { return panel != null && panel.board().busy(); }
      public boolean revealed(Game g, Action a) { return g.lastStepRevealed() || a.type == Action.Type.PLAY_CARD; }
      // Mark, 31 Dec 2026: "the bot should pause for 5 seconds before ending a turn if a card is still displayed on any
      // other player screen". A game against the computer is played on this screen, so the card is this battlefield's:
      // the step that ends the computer's turn waits while its card is still landed here (core ComputerSeat.CARD_WAIT_MS)
      public boolean cardShown(Game g) { Side s = aiSideOf(g); return s != null && panel != null && panel.board().cardShown(s); }
      public boolean endsTurn(Game g, Action a) {   // tried on a copy, and only while a card is shown (the copy costs)
        return g != null && cardShown(g) && trialEndsTurn(g, a);
      }
      public void changed() { if (panel != null) panel.refresh(); }
      public void reasoned(Game g, Action a, int index, String reason) {   // every computer move's reason, kept beside the log (<log>.why)
        if (g != null && reason != null && !reason.isEmpty()) ccue.vassal.GameFiles.why(gameKey(g), index, whySide, a.encode(), reason);
      }
      public void said(String reason) { GameModule.getGameModule().warn(I18n.t("ui.ai.why", BOT_NAME, reason)); }
      public void failed(Throwable x) { panelFlash(I18n.t("ui.ai.failed", String.valueOf(x))); }
    }, "ccaue-ai");
    computer = new ComputerSeatTimerRef(t);
    t.start();
  }
  /** Does the step end the mover's turn (or the game)? Tried on a copy with a fresh copy of the step (Action.fresh): the
   *  trial's dice, seed and hidden-hand parts stay on the copy, never on the step the real game then makes, so no roll is
   *  decided in advance (Napoleonics 0.1.545's bot games all rolled the same dice from such a trial, 2 Jan 2027). */
  public static boolean trialEndsTurn(Game g, Action a) {
    try { Game c = g.copy(); if (c == null) return false; int t = c.turn(); Side act = c.active(); c.apply(a.fresh()); return c.turn() != t || c.active() != act || c.phase() == Game.Phase.OVER; }
    catch (RuntimeException ex) { return false; }
  }
  /** Whether the player asked for the computer's reasons in the chat (Settings); they are always kept in the .why file. */
  java.util.function.BooleanSupplier aiWhyPref = () -> false;
  /** The side whose computer step is being applied (for its reason in the .why file). */
  String whySide = "";
  /** The computer's seat when the decision in hand is its to answer here, else null. It plays only the side named in the
   *  game's start option, only on the computer of the person playing the other side, never while a person holds that
   *  side, and never while a start, roll or request is still being settled. */
  /** Review games (from CCN UE #464): a game the computer played against itself, stepped through and commented on. */
  @Override public void openReview() { ReviewGame.open(this); }
  @Override public boolean reviewing() { return ReviewGame.on(); }
  /** The computer's side in this game (its start option), or null. */
  static Side aiSideOf(Game g) {
    ccue.seat.SeatPlayers.Choice c = g == null ? null : ccue.seat.SeatPlayers.choice(g.options());
    try { return c == null ? null : Side.valueOf(c.side); } catch (RuntimeException e) { return null; }
  }
  ccue.seat.SeatPlayer.Seat<Game, Action> computerSeatNow(Game g) {
    if (g != null && g.anyManual() && !g.option("AI_MANUAL_OK")) {   // #32: the computer never plays a side in Manual; it plays its own (Mark, 16 Nov 2026: it stalled while the person's army was in Manual)
      ccue.seat.SeatPlayers.Choice c0 = ccue.seat.SeatPlayers.choice(g.options());
      Side ai0 = null; try { ai0 = c0 == null ? null : Side.valueOf(c0.side); } catch (RuntimeException e) { }
      if (ai0 == null || g.manual(ai0)) return null;
    }
    if (g == null || pendingOptions != null || serviceBusy || !rollPending.isEmpty() || !awaitingCommit.isEmpty() || observer()) return null;
    ccue.seat.SeatPlayers.Choice c = ccue.seat.SeatPlayers.choice(g.options());
    if (c == null) return null;
    Side ai; try { ai = Side.valueOf(c.side); } catch (RuntimeException e) { return null; }
    Decision d = g.decision();
    if (d == null || d.side != ai || d.kind == Decision.Kind.GAME_OVER || g.phase() == Game.Phase.OVER) return null;
    if (mySide() != ai.other() || opponentPresent()) return null;   // a person holds the computer's side: never play for him
    if (computerSeatFor != g || computerSeat == null || !c.level.equals(computerSeatLevel)) {
      ccue.seat.SeatPlayer<Game, Action> p = c.player();
      if (p == null) {   // the game was started with a computer player this module does not have
        if (!computerUnavailableSaid) { computerUnavailableSaid = true; panelFlash(I18n.t("ui.ai.unavailable", c.playerId.isEmpty() ? c.level : c.playerId)); }
        return null;
      }
      if (computerSeatFor != g) ccue.seat.BotSteps.SHARED.reset();   // a new game: the computer plays on (Auto)
      computerSeat = p.seat(c.level); computerSeatFor = g; computerSeatLevel = c.level;
    }
    return computerSeat;
  }
  /** The computer's choice, applied here as a player's own action: with secure dice its roll comes from the service. */
  void computerAct(Action a) {
    if (game.diceGame() != null && needsRandom(a)) {
      Game copy = game.copyOrReplay(); copy.applyRecorded(Action.decode(a.core()));   // legal? (throws if not)
      serviceRoll(Action.decode(a.core()), null); return;
    }
    actLocal(a);
  }
}
