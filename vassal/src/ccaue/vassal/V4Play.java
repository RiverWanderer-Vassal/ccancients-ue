// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.vassal;

import ccaue.engine.*;
import ccaue.engine.Action;
import ccaue.engine.Board.Hex;
import ccaue.engine.Types.Face;
import ccue.engine.Side;
import java.awt.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.List;
import javax.swing.*;
import VASSAL.build.GameModule;
import VASSAL.build.module.BasicLogger;
import VASSAL.build.module.PlayerRoster;
import VASSAL.build.module.PredefinedSetup;
import VASSAL.counters.*;
import VASSAL.command.Command;
import VASSAL.command.RemovePiece;

/**
 * A CCA UE game played again in the classic CCA v4.3 module (certified: 4.3.34), through that module's own controls, so
 * Vassal itself writes a genuine v4.3 log of it: the first half of CCA's live bridge to v4.3 players (Mark, 21 Dec 2026:
 * "kick it off for CCAUE / CCA v4.3 integration"), as CCN UE's V4Play is for CCN v4.2.11.
 *
 * Runs in a Vassal Player of its own (V4Driver: hidden, silent, its own Vassal home). It loads the scenario's own set-up
 * from v4.3's New Game menu, takes the seats (Player 1 = the top edge = UE's TOP), shows the active side's hand window
 * and deals both hands with its own "Deal hands &amp; start game" button, and then for each UE action does what a v4.3
 * player does: plays the card from the hand ("Play Card"; the opponent discards it), orders units and leaders ("Order
 * Unit", "Order"), moves them by dragging, marks the attacker and the target ("Attack", "Target"), rolls with the
 * toolbar's dice buttons, takes hits with the owner's "Take Hit", retreats by dragging, and ends the turn with "Draw 1
 * &amp; end turn". Vassal's random numbers are steered so that v4.3 deals the same cards and rolls the same dice as the UE
 * game. After each turn the v4.3 board and hands are checked against the UE game; any difference is a PROBLEM line.
 * <pre>java -Duser.home=&lt;temp&gt; -Dv4play.hidden=true -cp "&lt;Vassal lib&gt;/*:&lt;UE classes&gt;" ccaue.vassal.V4Play &lt;UE .vlog&gt; &lt;v4.3 .vmod&gt; &lt;out .vlog&gt;</pre>
 */
public class V4Play extends ccue.legacy.V4Driver {
  static final String MAIN = "Main Map";
  /** v4.3's standard battlefield (ccaue.legacy.V4Log.STANDARD). */
  final ccue.vlog.OffsetGrid grid = ccaue.legacy.V4Log.STANDARD;
  static final String CMD_DECK = "Draw Deck", DISCARD = "Discard Pile";
  /** v4.3's die by nextInt(6): LIT, MED, HVY, XSW, LDR, BAN (probe 21 Dec 2026). */
  static int face(Face f) {
    switch (f) { case LIGHT: return 0; case MEDIUM: return 1; case HEAVY: return 2; case SWORD: return 3; case LEADER: return 4; default: return 5; }
  }
  /** UE's side as v4.3's seat: Player 1 holds the top edge. */
  static String seat(Side s) { return s == Side.TOP ? "Player 1" : "Player 2"; }
  static String handMapName(Side s) { return seat(s) + "'s Hand"; }

  final Path out;
  String code; List<String> history = new ArrayList<>();
  Scenario sc; Game g;
  final Map<Side, String> playerName = new EnumMap<>(Side.class), playerId = new EnumMap<>(Side.class);
  /** UE piece id to v4.3 piece id, and what the v4.3 board shows of it (kept as the driver changes it). */
  final Map<Integer, String> v4 = new HashMap<>();
  final Map<Integer, Hex> shownHex = new HashMap<>();
  final Map<Integer, Integer> shownBlocks = new HashMap<>();
  final Set<Integer> shownGone = new HashSet<>(), shownOrdered = new HashSet<>();
  /** The live bridge (a UE player against a v4.3 player in a room): the UE player's side. Only that side's pieces, cards,
   *  dice and End Turn are handled here, at boardgame pace (Mark, 21 Dec 2026): the v4.3 player moves their own pieces,
   *  takes their own hits, rolls their own dice and discards the card the UE player played. Null: both sides (tests). */
  Side bridge;
  boolean mine(Side s) { return bridge == null || s == bridge; }
  /** A unit as v4.3 names it ("Carthaginian Heavy Infantry"). */
  String unitTitle(Piece q) { String id = v4.get(q.id); GamePiece v = id == null ? null : byId(id); return v == null ? q.kind.name() : name(v); }
  // the room player's (V4Room, V4Bridge) way in to the driver's own helpers
  VASSAL.build.GameModule module() { return gm; }
  void secret(String pw) { secret = pw; }
  void seatWanted(Side s) { wizardSide = seat(s); }
  /** Watching a room: the side wizard's observer seat (no army taken). */
  void wizardWatch() { wizardSide = "<observer>"; }
  /** The bridge: what a v4.3 player does for the other's play, done for the v4.3 player's: their played card discarded
   *  (First Strike too), and this side's own hits from their dice taken. */
  final Set<String> ownPlayed = new HashSet<>();
  void followUp() throws Exception {
    @SuppressWarnings("unchecked") List<GamePiece> table = (List<GamePiece>) onEdt(() -> {
      List<GamePiece> l = new ArrayList<>();
      for (GamePiece x : pieces(map(MAIN))) if (!(x instanceof Deck) && !(x.getParent() instanceof Deck) && ccaue.legacy.V4Replay.card(name(x)) != null && !ownPlayed.contains(x.getId()) && keyNamed(x, "Discard") != null) l.add(x);
      return l;
    });
    if (!table.isEmpty()) { as(bridge); for (GamePiece x : table) key(x, "Discard"); waitQuiet(300); }
    syncBoard(bridge);
  }
  String secret() { return secret; }
  void start() throws Exception { startVassal(); }
  int boardCount() { return pieces(map(MAIN)).size(); }
  /** The first player's "Deal hands & start game" (unsteered: the room's game deals). */
  void dealHands(Side s) throws Exception { as(s); showHand(s); pressTip(map(handMapName(s)), "Deal hands"); waitQuiet(1500); }
  /** A line in the room's chat, as this player (on the EDT). */
  void chat(String text) {
    VASSAL.build.module.Chatter ch = gm.getChatter();
    send(new VASSAL.build.module.Chatter.DisplayText(ch, "<" + playerName.getOrDefault(bridge, "UE") + "> - " + text));
  }
  /** The bridge: the game as read from the room's log, taken on as this player's (the board as v4.3 now shows it). */
  void adopt(Game ng) throws Exception {
    g = ng; rollSeen = g.rolls.size();
    onEdt(() -> {
      for (Piece q : g.pieces()) {
        String id = v4.get(q.id); if (id == null) continue;
        GamePiece v = byId(id); Hex h = v == null ? null : hexAt(v.getPosition());
        if (h == null) { shownHex.remove(q.id); if (!q.isLeader()) shownGone.add(q.id); continue; }
        shownHex.put(q.id, h); shownGone.remove(q.id);
        Object f = v.getProperty("Figures"); if (!q.isLeader() && f != null) try { shownBlocks.put(q.id, Integer.parseInt(String.valueOf(f))); } catch (NumberFormatException e) { }
        if (q.ordered) shownOrdered.add(q.id); else shownOrdered.remove(q.id);
      }
      return null;
    });
  }

  V4Play(Path v4mod, Path out, PrintStream say) { super(v4mod, say); this.out = out; }
  @Override protected String playerName() { return playerName.getOrDefault(g == null ? Side.TOP : g.active(), "Player"); }

  public static void main(String[] a) throws Exception {
    if (a.length < 3) { System.out.println("usage: V4Play <UE .vlog> <CCA v4.3 .vmod> <out .vlog>"); System.exit(64); }
    int code = 1;
    try {
      V4Play p = new V4Play(Paths.get(a[1]), Paths.get(a[2]), System.out);
      p.readUe(Paths.get(a[0]));
      p.run();
      code = p.report(a[2]);
    } catch (Throwable t) { System.out.println("V4PLAY FAILED " + t); t.printStackTrace(System.out); }
    System.out.flush();
    Runtime.getRuntime().halt(code);
  }
  int report(String what) {
    System.out.println("V4PLAY " + (problems.isEmpty() ? "OK" : "PROBLEMS " + problems.size()) + " " + what);
    for (String s : problems) System.out.println("PROBLEM " + s);
    return problems.isEmpty() ? 0 : 2;
  }

  /** The UE game of a CCA UE log (its scenario, history and players). */
  void readUe(Path ueLog) throws IOException {
    ccue.results.GameLog log = ccaue.ui.GameFilm.read(ueLog);
    if (log == null) throw new IOException(ueLog + ": no CCA UE game in it");
    String text = ccaue.ui.Scenarios.text(log.scenarioRef);
    if (text == null) throw new IOException("no scenario " + log.scenarioRef);
    use(log.scenarioRef, text, log.history);
  }
  /** A UE game given as its scenario and history (the first entry starts it). */
  void use(String code, String scenarioText, List<String> hist) {
    this.code = code; sc = Scenario.parse(scenarioText);
    history = new ArrayList<>(hist);
    g = new Game(sc, new Random(0));
    g.applyRecorded(Action.decode(history.get(0)));
    for (Side s : Side.values()) { playerName.putIfAbsent(s, g.sideName(s) + " player"); playerId.put(s, "ue-" + s.name().toLowerCase(Locale.ROOT)); }
    note("UE game " + code + ", " + history.size() + " actions; top " + playerName.get(Side.TOP) + ", bottom " + playerName.get(Side.BOTTOM));
  }

  void run() throws Exception {
    startVassal();
    loadSetup();
    beginLog();
    deal();
    seats();
    matchPieces();
    replay();
    finishLog();
  }

  // ====================================================================================================================
  // set-up

  /** The scenario's own set-up, from v4.3's New Game menu ("<code>.vsav"), its first player's seat taken in the wizard. */
  void loadSetup() throws Exception {
    PredefinedSetup ps = null;
    for (PredefinedSetup x : gm.getAllDescendantComponentsOf(PredefinedSetup.class)) if (!x.isMenu() && (code + ".vsav").equalsIgnoreCase(x.getFileName())) ps = x;
    if (ps == null) throw new IOException("v4.3's New Game menu has no set-up " + code + ".vsav");
    Side first = bridge != null ? bridge : g.active();   // (the bridge: the UE player's own seat)
    as(first);
    wizardSide = seat(first);
    final PredefinedSetup setup = ps;
    SwingUtilities.invokeLater(setup::launch);
    for (int i = 0; i < 600 && !(gm.getGameState().isGameStarted() && wizardDone); i++) Thread.sleep(200);
    if (!gm.getGameState().isGameStarted()) throw new IOException("the set-up " + code + " did not load");
    int last = -1, same = 0;
    for (int i = 0; i < 300 && same < 10; i++) { Thread.sleep(300); int n = (Integer) onEdt(() -> pieces(map(MAIN)).size()); same = n == last ? same + 1 : 0; last = n; }
    waitQuiet(1000);
    note("loaded the set-up " + ps.getAttributeValueString(PredefinedSetup.NAME) + " as " + PlayerRoster.getMySide());
  }

  /** Both seats, under the UE players' names (the first was taken through the wizard). */
  /** A shuffle of a deck that does not yet hold the wanted cards (v4.3 shuffles the Draw Deck as it stands before its
   *  I Am Spartacus reshuffle brings the discards back): left unsteered. The draw after the reshuffle is planned in full,
   *  and checkStreams and the hand checks still report any card v4.3 really failed to deal. */
  @Override protected void plan(Deck d, List<String> wanted) {
    List<String> in = new ArrayList<>(); for (int i = 0; i < d.getPieceCount(); i++) in.add(matchName(name(d.getPieceAt(i))));
    for (String w : wanted) if (!in.remove(matchName(w))) { if (DEBUG) debug("not yet in " + d.getDeckName() + ": " + w + " (" + d.getPieceCount() + " cards)"); return; }
    super.plan(d, wanted);
  }

  void seats() throws Exception {
    onEdt(() -> {
      PlayerRoster r = gm.getComponentsOf(PlayerRoster.class).get(0);
      for (Side s : Side.values()) {
        boolean has = false;
        for (PlayerRoster.PlayerInfo pi : r.getPlayers()) if (seat(s).equals(pi.getSide())) {
          has = true;
          // the seat the side wizard gave: Vassal may have taken the user id from the password typed there, so this
          // side acts under the id the roster holds (else v4.3 sees an observer: its solo-mode checks at End Turn)
          if (pi.playerId != null && !pi.playerId.equals(playerId.get(s))) { playerId.put(s, pi.playerId); if (me == s) { me = null; as(s); } }
        }
        if (has || bridge != null) continue;   // (the bridge: the other seat is the v4.3 player's)
        as(s); r.add(playerId.get(s), playerName.get(s), seat(s));
        ccue.vassal.VassalHooks.call(r, "VASSAL.build.module.PlayerRoster", "fireSideChange", new Class<?>[] { String.class, String.class }, PlayerRoster.OBSERVER, seat(s));   // core's one door to Vassal
      }
      return null;
    });
  }

  Side me;
  final Map<Side, Object> cName = new EnumMap<>(Side.class);
  /** Acts as that side's player from here on (Vassal's user id, name and side). */
  void as(Side s) {
    if (s == me) return;
    VASSAL.preferences.Prefs pr = GameModule.getGameModule().getPrefs();
    if (me != null && pr.getValue("cName") != null) cName.put(me, pr.getValue("cName"));
    me = s;
    GameModule.setUserId(playerId.get(s)); GameModule.setTempUserId(playerId.get(s));
    pr.setValue(GameModule.REAL_NAME, playerName.get(s));
    // v4.3 names the player in its reports from a private preference (cName, set as a seat is taken): each player's own
    if (pr.getOption("cName") != null) pr.setValue("cName", cName.getOrDefault(s, playerName.get(s)));
  }

  void beginLog() throws Exception {
    BasicLogger lg = gm.getBasicLogger();
    onEdt(() -> {
      set(lg, "outputFile", out.toFile());
      ((List<?>) get(lg, "logOutput")).clear();
      setInt(lg, "nextUndo", -1);
      set(lg, "beginningState", gm.getGameState().getRestoreCommand());
      setInt(lg, "dontUndoPast", 0);
      gm.setGameFile(out.getFileName().toString(), GameModule.GameFileMode.LOGGING_GAME);
      set(lg, "metadata", new VASSAL.build.module.metadata.SaveMetaData());
      return null;
    });
    if (!lg.isLogging()) throw new IOException("Vassal is not logging");
    note("logging to " + out);
  }
  void finishLog() throws Exception {
    BasicLogger lg = gm.getBasicLogger();
    onEdt(() -> { lg.write(); return null; });
    note("wrote " + out + " (" + Files.size(out) + " bytes)");
  }

  /** The opening hands, dealt by the first player with the hand window's own button (it deals that player's hand, then
   *  the other's), steered to the UE game's deal. */
  void deal() throws Exception {
    Side first = g.active();
    as(first);
    showHand(first);
    List<String> want = new ArrayList<>();
    for (Side s : new Side[] { first, first.other() }) for (Card c : g.hand(s)) want.add(v4Name(c));
    steerStream(CMD_DECK, want);
    AbstractButton b = findTip(map(handMapName(first)).getToolBar(), "Deal hands");
    debug("deal button " + (b == null ? "none" : "enabled=" + b.isEnabled() + " showing=" + b.isShowing()) + " mySide=" + PlayerRoster.getMySide() + " activeSide=" + gm.getProperty("activeSide"));
    pressTip(map(handMapName(first)), "Deal hands");
    waitQuiet(1500);
    checkStreams("the deal");
    checkHands("the deal");
    note("dealt the hands: " + seat(Side.TOP) + " " + g.hand(Side.TOP).size() + ", " + seat(Side.BOTTOM) + " " + g.hand(Side.BOTTOM).size());
  }
  /** A side's hand window, opened with its card icon on the main toolbar (v4.3 deals only into a shown hand). */
  void showHand(Side s) throws Exception {
    VASSAL.build.module.Map m = map(handMapName(s));
    if (m != null && m.getToolBar() != null && m.getToolBar().isShowing()) return;   // (its view counts as shown inside a closed window)
    pressTool(seat(s) + " (" + (s == Side.TOP ? "top" : "bottom") + " edge)");
    waitQuiet(800);
  }

  // ====================================================================================================================
  // matching the UE pieces to v4.3's counters

  static boolean isUnit(GamePiece p) { return "unit".equals(String.valueOf(p.getProperty("Type"))); }
  static boolean isLeader(GamePiece p) { return "leader".equals(String.valueOf(p.getProperty("Type"))); }
  int[] px(Hex h) { return grid.pixel(h.c, h.r); }
  Hex hexAt(Point p) {
    int[] h = grid.hex(p.x, p.y); int[] c = grid.pixel(h[0], h[1]);
    if (Math.hypot(c[0] - p.x, c[1] - p.y) > 45 || h[1] < 1 || h[1] > 9 || h[0] < 1 || h[0] > (h[1] % 2 == 1 ? 13 : 12)) return null;
    return Board.hex(h[0], h[1]);
  }

  void matchPieces() throws Exception {
    onEdt(() -> {
      List<GamePiece> left = new ArrayList<>(); for (GamePiece p : pieces(map(MAIN))) if (isUnit(p) || isLeader(p)) left.add(p);
      for (Piece q : g.pieces()) {
        if (q.hex == null || q.gone) continue;
        GamePiece hit = null;
        for (GamePiece v : left) {
          Hex h = hexAt(v.getPosition()); if (!q.hex.equals(h)) continue;
          if (q.isLeader() ? isLeader(v) : isUnit(v) && q.kind.name().equals(ccaue.legacy.V4Replay.unitCode(name(v)))) { hit = v; break; }
        }
        if (hit == null) for (GamePiece v : left) {   // the same hex, any piece of the right type (a scenario's special unit)
          Hex h = hexAt(v.getPosition()); if (q.hex.equals(h) && (q.isLeader() ? isLeader(v) : isUnit(v))) { hit = v; break; }
        }
        if (hit == null) { problem("no v4.3 piece for " + q + " at " + q.hex); continue; }
        left.remove(hit); v4.put(q.id, hit.getId());
        shownHex.put(q.id, q.hex); shownBlocks.put(q.id, q.blocks);
      }
      for (GamePiece v : left) if (hexAt(v.getPosition()) != null) problem("v4.3's " + name(v) + " at " + hexAt(v.getPosition()) + " has no UE piece");
      return null;
    });
    note("matched " + v4.size() + " pieces");
  }

  // ====================================================================================================================
  // the game

  int rollSeen;
  void replay() throws Exception {
    rollSeen = g.rolls.size();
    int stop = Integer.getInteger("v4play.stop", history.size());
    for (step = 1; step < Math.min(stop, history.size()); step++) mirror(Action.decode(history.get(step)));
    step = -1;
    checkBoard("the end");
  }

  Card turnCard;
  /** One UE action, with its recorded dice and draws, applied to the UE game and done in v4.3 as a v4.3 player does it. */
  void mirror(Action act) throws Exception {
    Side activeBefore = g.active(); int turnBefore = g.turn(); Decision asked = g.decision();
    Map<Side, List<Card>> handsBefore = new EnumMap<>(Side.class); for (Side s : Side.values()) handsBefore.put(s, new ArrayList<>(g.hand(s)));
    g.applyRecorded(act);
    Side actor = g.stepActor(g.historySize() - 1); if (actor == null) actor = activeBefore;
    boolean turnEnded = g.turn() != turnBefore || g.active() != activeBefore;
    // 1. a Command card played: from the hand to the table, and the opponent discards it (as v4 players do)
    if (act.type == Action.Type.PLAY_CARD) playCard(actor, handsBefore.get(actor), g.hand(actor));
    // 2. orders, as the turn goes (v4.3's End Turn clears them itself)
    if (!turnEnded) syncOrders();
    // 3. an attack: the attacker marked with its own "Attack", the target with "Target"
    if (act.type == Action.Type.ATTACK || act.type == Action.Type.BONUS_ATTACK) markers(actor, act);
    // 3b. the target's answer, before any die: its owner presses Evade on it, or plays First Strike from the hand
    if (act.type == Action.Type.RESPOND) respond(act, asked);
    // 3c. flags ignored: a unit that holds does not move, so its player says so (the other player, and the reader, know)
    if (act.type == Action.Type.IGNORE_FLAGS && bridge != null && mine(actor) && act.intArg(0) > 0) {
      Piece u = asked != null && !asked.pieces.isEmpty() ? g.piece(asked.pieces.get(0)) : null; final String what = (u == null ? "the unit" : unitTitle(u)) + " holds, ignoring " + act.arg(0) + (act.intArg(0) == 1 ? " flag" : " flags");
      as(actor); onEdt(() -> { chat(what); return null; });
    }
    // 4. the dice
    for (; rollSeen < g.rolls.size(); rollSeen++) roll(g.rolls.get(rollSeen));
    // 5. whatever else changed on the battlefield: hits, losses, moves, retreats
    syncBoard(actor);
    if (turnEnded && mine(activeBefore)) endTurn(activeBefore, handsBefore);
    chatDebug();
  }

  void playCard(Side s, List<Card> before, List<Card> after) throws Exception {
    List<Card> gone = new ArrayList<>(before); for (Card c : after) gone.remove(c);
    if (gone.size() != 1) { problem("a card play that took " + gone.size() + " cards from the hand"); return; }
    turnCard = gone.get(0);
    as(s); showHand(s);
    GamePiece card = cardIn(map(handMapName(s)), turnCard);
    if (card == null) { problem("no " + turnCard.title + " in v4.3's " + handMapName(s)); return; }
    key(card, "Play Card");
    waitQuiet(300);
    ownPlayed.add(card.getId());
    if (bridge != null) return;   // the v4.3 player discards it
    as(s.other());
    GamePiece played = byId(card.getId());
    if (keyNamed(played, "Discard") != null) key(played, "Discard"); else problem("the played " + turnCard.title + " has no Discard");
    as(s);
  }
  /** A UE card's name in v4.3 ("Order Three Units Left" is v4.3's "Order 3 Left"): the first v4.3 card that reads as it. */
  String v4Name(Card c) {
    for (VASSAL.build.module.Map m : VASSAL.build.module.Map.getMapList()) for (GamePiece p : pieces(m)) {
      if (p instanceof Deck) { Deck d = (Deck) p; for (int i = 0; i < d.getPieceCount(); i++) if (ccaue.legacy.V4Replay.card(name(d.getPieceAt(i))) == c) return name(d.getPieceAt(i)); }
      else if (ccaue.legacy.V4Replay.card(name(p)) == c) return name(p);
    }
    return c.title;
  }
  /** v4.3 names its cards "Order 3 Left" where UE has "Order Three Units Left", and the number matters: a card matches by the UE card it reads as. */
  @Override protected String matchName(String n) {
    Card c = ccaue.legacy.V4Replay.card(n);
    return c != null ? c.name() : java.text.Normalizer.normalize(n, java.text.Normalizer.Form.NFD).toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
  }
  GamePiece cardIn(VASSAL.build.module.Map m, Card c) {
    for (GamePiece p : pieces(m)) { Card k = ccaue.legacy.V4Replay.card(name(p)); if (k == c) return p; }
    return null;
  }

  void syncOrders() throws Exception {
    for (Piece p : g.pieces()) {
      String id = v4.get(p.id); if (id == null || p.gone || !mine(p.side)) continue;
      boolean want = p.ordered, shown = shownOrdered.contains(p.id);
      if (want == shown) continue;
      as(p.side);
      key(byId(id), p.isLeader() ? "Order" : "Order Unit");
      if (want) shownOrdered.add(p.id); else shownOrdered.remove(p.id);
    }
  }

  int lastAttacker = -1, lastTarget = -1;
  void respond(Action act) throws Exception { respond(act, null); }
  void respond(Action act, Decision asked) throws Exception {
    String how = act.arg(0);
    // the unit attacked: the one the decision asks about (the bridge: the attack was the other player's, marked by them)
    Piece t = asked != null && asked.kind == Decision.Kind.RESPOND && asked.subject >= 0 ? g.piece(asked.subject) : lastTarget < 0 ? null : g.piece(lastTarget);
    if ("EVADE".equals(how)) {
      if (t == null || v4.get(t.id) == null) { problem("an evade with no v4.3 target"); return; }
      as(t.side); key(byId(v4.get(t.id)), "Evade");
    } else if ("FIRST_STRIKE".equals(how)) {
      if (t == null) { problem("a First Strike with no target"); return; }
      as(t.side); showHand(t.side);
      GamePiece c = cardIn(map(handMapName(t.side)), Card.FIRST_STRIKE);
      if (c == null) { problem("no First Strike in v4.3's " + handMapName(t.side)); return; }
      key(c, "Play");
      waitQuiet(300);
      ownPlayed.add(c.getId());
      if (bridge != null) return;   // the v4.3 player discards it
      // v4.3 keeps its End Turn locked (FSpending) until the First Strike on the table is discarded: the other player
      // discards it, as with any card played (the replacement is drawn at the turn's end)
      GamePiece played = byId(c.getId());
      as(t.side.other());
      if (DEBUG) debug("First Strike played: keys " + describeKeys(played) + " FSpending=" + gm.getProperty("FSpending"));
      if (keyNamed(played, "Discard") != null) key(played, "Discard"); else problem("the played First Strike has no Discard");
      waitQuiet(300);
      if (DEBUG) debug("First Strike discarded: FSpending=" + gm.getProperty("FSpending") + " gLockEnd=" + gm.getProperty("gLockEnd"));
    }
  }
  void markers(Side actor, Action act) throws Exception {
    int aid = act.type == Action.Type.BONUS_ATTACK ? lastAttacker : act.intArg(0);
    Hex th = Board.parse(act.type == Action.Type.BONUS_ATTACK ? act.arg(0) : act.arg(1));
    lastAttacker = aid;
    String av = v4.get(aid);
    if (av == null) { problem("no v4.3 attacker for " + act.args); return; }
    as(actor);
    key(byId(av), "Attack");
    Piece t = null; for (Piece q : g.pieces()) if (!q.gone && th.equals(shownHex.get(q.id)) && !q.isLeader()) t = q;
    if (t == null) for (Piece q : g.pieces()) if (th.equals(shownHex.get(q.id))) t = q;
    if (t == null || v4.get(t.id) == null) { problem("no v4.3 target at " + th + " for " + act.args); return; }
    GamePiece tv = byId(v4.get(t.id));
    lastTarget = t.id;
    if (keyNamed(tv, "Target") == null && keyNamed(tv, "Clear Marker") != null) { as(t.side); key(tv, "Clear Marker"); as(actor); }   // still marked from an earlier attack
    key(tv, "Target");
  }

  void roll(Game.Roll r) throws Exception {
    if (!mine(r.side)) return;   // the v4.3 player rolls their own
    boolean lcc = r.title != null && "roll.leaderCheck".equals(r.title.key);
    if (!lcc) clearLeaderCheck();
    as(r.side);
    if (lcc) {   // v4.3's own prompt for it (an "LC1"/"LC2" marker, the other dice locked): rolled from the marker
      GamePiece m = null; for (GamePiece p : pieces(map(MAIN))) if (name(p).equals("LC" + r.faces.size())) m = p;
      if (m == null) for (GamePiece p : pieces(map(MAIN))) if (name(p).matches("LC[12]")) { clearLeaderCheck(); break; }   // a prompt for another count: not the rules' check
      if (m != null && keyNamed(m, "Leader Check") != null) {
        for (Face f : r.faces) rng.queue.add(face(f));
        key(m, "Leader Check");
        waitQuiet(400);
        if (!rng.queue.isEmpty()) { problem("v4.3's Leader Check did not roll the " + r.faces.size() + " dice as steered (" + rng.queue.size() + " left)"); rng.queue.clear(); }
        return;
      }
    }
    int n = r.faces.size();
    for (Face f : r.faces) rng.queue.add(face(f));
    if (n <= 6) pressTool(n + (n == 1 ? " die" : " dice"));
    else if (n <= 10) {   // v4.3's "7+" menu: 7, 8, 9 dice on Alt+7..9, 10 on Alt+Shift+0
      KeyStroke k = n == 10 ? KeyStroke.getKeyStroke(java.awt.event.KeyEvent.VK_0, java.awt.event.InputEvent.ALT_DOWN_MASK | java.awt.event.InputEvent.SHIFT_DOWN_MASK)
          : KeyStroke.getKeyStroke(java.awt.event.KeyEvent.VK_0 + n, java.awt.event.InputEvent.ALT_DOWN_MASK);
      onEdt(() -> { gm.fireKeyStroke(new VASSAL.tools.NamedKeyStroke(k)); return null; });
    }
    else { problem("a roll of " + n + " dice: v4.3 rolls at most 10"); rng.queue.clear(); return; }
    waitQuiet(400);
    if (!rng.queue.isEmpty()) { problem("v4.3 did not roll the " + n + " dice as steered (" + rng.queue.size() + " left)"); rng.queue.clear(); }
  }

  /** v4.3 asks for a Leader Casualty Check after every hit on a leader's unit (an "LC1"/"LC2" marker that locks the
   *  other dice); UE rolls the one the rules call for. A prompt still open when other dice are due is removed, as players do. */
  void clearLeaderCheck() throws Exception {
    if (!"true".equals(String.valueOf(gm.getProperty("gLClock"))) && !"true".equals(String.valueOf(gm.getProperty("gLC1lock")))) return;
    List<GamePiece> lc = new ArrayList<>();
    for (GamePiece p : pieces(map(MAIN))) if (name(p).matches("LC[12]")) lc.add(p);
    if (DEBUG) debug("leader check prompt open: " + lc.size() + " markers" + (lc.isEmpty() ? "" : ", keys " + describeKeys(lc.get(0))));
    for (GamePiece p : lc) {
      if (keyNamed(p, "Cancel") != null) key(p, "Cancel");
      else if (keyNamed(p, "Delete") != null) key(p, "Delete");
      else onEdt(() -> { Command c = new RemovePiece(p); c.execute(); send(c); return null; });
    }
    for (String k : new String[] { "gLClock", "gLC1lock" }) if ("true".equals(String.valueOf(gm.getProperty(k)))) {
      VASSAL.build.module.properties.MutableProperty mp = VASSAL.build.module.properties.MutableProperty.Util.findMutableProperty(k, Collections.singletonList(gm));
      if (mp != null) onEdt(() -> { send(mp.setPropertyValue("false")); return null; });
    }
    if (DEBUG) debug("leader check prompt cleared: gLClock=" + gm.getProperty("gLClock") + " gLC1lock=" + gm.getProperty("gLC1lock"));
  }
  /** The battlefield as the UE game now has it: each piece's hits taken by its owner, then moves and retreats dragged. */
  void syncBoard(Side actor) throws Exception {
    for (Piece q : g.pieces()) {
      String id = v4.get(q.id); if (id == null || shownGone.contains(q.id) || !mine(q.side)) continue;
      int want = q.gone || q.hex == null ? 0 : q.blocks, shown = shownBlocks.getOrDefault(q.id, 0);
      if (!q.isLeader() && want < shown) {
        as(q.side);
        for (int i = shown; i > want; i--) key(byId(id), "Take Hit");
        shownBlocks.put(q.id, want);
      }
      if (!q.isLeader() && want > shown && shown > 0) {   // blocks back (Rally, a Recover): the owner's "Recover", one per block
        as(q.side);
        for (int i = shown; i < want; i++) key(byId(id), "Recover");
        shownBlocks.put(q.id, want);
      }
      if (q.isLeader() && (q.gone || q.hex == null)) { leaderGone(q); continue; }
      if (want == 0 && !q.isLeader()) { shownGone.add(q.id); shownHex.remove(q.id); continue; }
      Hex h = shownHex.get(q.id);
      if (q.hex != null && !q.hex.equals(h)) {
        as(q.side);
        GamePiece v = byId(id); int[] p = px(q.hex);
        move(Collections.singletonList(v), map(MAIN), new Point(p[0], p[1]));
        shownHex.put(q.id, q.hex);
      }
    }
  }
  /** A leader killed or gone: taken off as a v4.3 player does (its Delete, else dragged off the battlefield). */
  void leaderGone(Piece q) throws Exception {
    GamePiece v = byId(v4.get(q.id)); shownGone.add(q.id); shownHex.remove(q.id);
    if (v == null) return;
    as(q.side);
    if (keyNamed(v, "Delete") != null) key(v, "Delete");
    else move(Collections.singletonList(v), map(MAIN), new Point(2295, 1250));
  }

  /** The bridge: a First Strike card still on the battlefield (played, not yet discarded by the other player). */
  boolean firstStrikeOnTable() {
    for (GamePiece x : pieces(map(MAIN))) if (!(x instanceof Deck) && !(x.getParent() instanceof Deck) && ccaue.legacy.V4Replay.card(name(x)) == Card.FIRST_STRIKE) return true;
    return false;
  }
  /** The bridge: the First Strike's replacement, drawn from this side's own hand (v4.3 keeps the other player's End Turn
   *  locked until it is). Unsteered: the room's draw is the game's. */
  void drawReplacement(Side s) throws Exception { as(s); showHand(s); pressTip(map(handMapName(s)), "Draw a Command card"); waitQuiet(1200); }

  /** v4.3's First Strike lock: a First Strike played whose replacement is not drawn yet. */
  boolean fsPending() { Object v = gm.getProperty("FSpending"); return v != null && !"0".equals(String.valueOf(v)) && !"false".equals(String.valueOf(v)) && !String.valueOf(v).isEmpty(); }

  /** The turn's end: v4.3's "Draw 1 & end turn", steered to the UE game's draw. */
  boolean endTurnEnabled() throws Exception {
    return (Boolean) onEdt(() -> { AbstractButton x = null; for (Window w : Window.getWindows()) if (x == null && w.isShowing()) x = find(w, "Draw 1 & end turn", true); return x != null && x.isEnabled(); });
  }
  static void listButtons(Container c, StringBuilder b) {
    for (Component x : c.getComponents()) {
      if (x instanceof AbstractButton && x.isShowing()) { AbstractButton a = (AbstractButton) x; String t = a.getToolTipText(); b.append("\n    [").append(a.getText()).append("] ").append(t == null ? "" : t.replaceAll("<[^>]*>", "").replaceAll("\\s+", " ")).append(a.isEnabled() ? "" : " (off)"); }
      if (x instanceof Container) listButtons((Container) x, b);
    }
  }
  void endTurn(Side s, Map<Side, List<Card>> handsBefore) throws Exception {
    // a First Strike played this turn: its player draws the replacement from their own hand's Draw (v4.3 locks the
    // active player's End Turn until then)
    Side o = s.other();
    List<Card> oDrawn = new ArrayList<>(g.hand(o)); for (Card c : handsBefore.get(o)) oDrawn.remove(c);
    if (bridge == null && !oDrawn.isEmpty() && !endTurnEnabled()) {   // (the bridge: the v4.3 player draws their own)
      as(o); showHand(o);
      List<String> ow = new ArrayList<>(); for (Card c : oDrawn) ow.add(v4Name(c));
      steerStream(CMD_DECK, ow);
      pressTip(map(handMapName(o)), "Draw a Command card");
      waitQuiet(1200);
      checkStreams("the First Strike replacement");
      if (DEBUG) debug("after the First Strike replacement: FSpending=" + gm.getProperty("FSpending") + " gLockEnd=" + gm.getProperty("gLockEnd") + " end turn " + endTurnEnabled());
    }
    List<Card> drawn = new ArrayList<>(g.hand(s)); for (Card c : handsBefore.get(s)) drawn.remove(c);
    as(s); showHand(s);
    List<String> want = new ArrayList<>(); for (Card c : drawn) want.add(v4Name(c));
    if (!want.isEmpty()) steerStream(CMD_DECK, want);
    if (DEBUG) debug("before End Turn: " + onEdt(() -> { StringBuilder b = new StringBuilder();
      for (String k : new String[] { "gLockEnd", "draw1EndLock", "FSpending", "activeSide", "gLastPlayed", "PlayerSide" }) b.append(k).append('=').append(gm.getProperty(k)).append(' ');
      AbstractButton x = null; for (Window w : Window.getWindows()) if (x == null && w.isShowing()) x = find(w, "Draw 1 & end turn", true);
      return b.append("button ").append(x == null ? "none" : x.isEnabled() ? "enabled" : "disabled").toString(); }));
    for (int i = 0; bridge != null && i < 600 && !endTurnEnabled() && fsPending(); i++) Thread.sleep(200);   // the bridge: a First Strike of the v4.3 player's still to be replaced by them
    // (v4.3 also keeps the button off after I Am Spartacus, FSpending 0: its own action still ends the turn and reshuffles,
    // so it is pressed at once: a 2-minute wait there let the other player's turn begin first, bridge test 22 Dec 2026)
    if (!endTurnEnabled() && fsPending()) {
      if (DEBUG) debug("End Turn locked; buttons: " + onEdt(() -> { StringBuilder b = new StringBuilder(); for (Window w : Window.getWindows()) if (w.isShowing()) listButtons(w, b); return b.toString(); }));
      problem("v4.3's End Turn is locked (FSpending=" + gm.getProperty("FSpending") + ")");
    }
    pressTool("Draw 1 & end turn");
    waitQuiet(1200);
    // (the bridge: the deck's count also moves with the other player's own play, so the hand says whether the draw came right)
    if (bridge != null) rng.streams.clear(); else checkStreams("the turn's draw");
    shownOrdered.clear(); turnCard = null;
    checkHands("turn " + g.turn());   // (the bridge: this side's only; the v4.3 player's are read from the room's log)
    if (bridge != null) return;
    checkBoard("turn " + g.turn());
  }

  // ====================================================================================================================
  // checks

  /** The cards in that side's v4.3 hand window. */
  List<Card> v4Hand(Side s) throws Exception {
    List<Card> out = new ArrayList<>();
    onEdt(() -> { for (GamePiece p : pieces(map(handMapName(s)))) { Card k = ccaue.legacy.V4Replay.card(name(p)); if (k != null) out.add(k); } return null; });
    return out;
  }
  void checkHands(String when) throws Exception {
    for (Side s : Side.values()) {
      if (!mine(s)) continue;
      List<String> want = new ArrayList<>(); for (Card c : g.hand(s)) want.add(c.name());
      List<String> have = new ArrayList<>(); for (GamePiece p : pieces(map(handMapName(s)))) { Card k = ccaue.legacy.V4Replay.card(name(p)); have.add(k == null ? name(p) : k.name()); }
      Collections.sort(want); Collections.sort(have);
      if (!want.equals(have)) problem(when + ": " + handMapName(s) + " holds " + have + ", the UE game " + want);
    }
  }
  void checkBoard(String when) throws Exception {
    onEdt(() -> {
      for (Piece q : g.pieces()) {
        String id = v4.get(q.id); if (id == null) continue;
        GamePiece v = byId(id);
        boolean onBoard = v != null && v.getMap() == map(MAIN) && hexAt(v.getPosition()) != null;
        if (q.gone || q.hex == null) { if (onBoard && q.isLeader()) problem(when + ": v4.3 still shows " + q + " at " + hexAt(v.getPosition())); continue; }
        if (!onBoard) { problem(when + ": v4.3 has no " + q + " on the battlefield (UE: " + q.hex + ")"); continue; }
        Hex h = hexAt(v.getPosition());
        if (!q.hex.equals(h)) problem(when + ": v4.3 has " + q + " at " + h + ", UE at " + q.hex);
        if (!q.isLeader()) { Object f = v.getProperty("Figures"); if (f != null && !String.valueOf(q.blocks).equals(String.valueOf(f))) problem(when + ": v4.3 has " + q + " at " + f + " blocks, UE " + q.blocks); }
      }
      return null;
    });
  }
}
