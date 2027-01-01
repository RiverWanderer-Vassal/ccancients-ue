// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.engine;
import ccue.engine.Side;
import ccue.engine.Msg;

import ccaue.engine.Types.*;
import java.util.*;

/**
 * A scenario's own four-player game (JB21 Philippi: Brutus and Cassius against Antony and Octavian), played on the Epic
 * battlefield with four players (PLAYERS:4 and FOUR_ARMIES) when the scenario names its armies' hands
 * ({@code ARMY_HANDS:Brutus=5/Cassius=5/Antony=6/Octavian=4}, each side's armies in the order of its seats).
 *
 * <p>Each army is one player's: its own hand, drawn from the side's deck ({@code ARMY_DECK_REMOVE:} takes more cards out
 * of each side's deck), and its hand size is its Command. In a side's joint turn each of its two players plays one card,
 * for the units of his own army only, and orders, moves and battles with them before his partner plays; the Field
 * General's Initiative, Army Command sharing and the one-card-a-section limit are not used. At the end of the joint turn
 * each draws back up to his hand size; then the partners may trade one card for one, and lend units in the Center to each
 * other. A player may instead of a card discard three and draw three (three times a game, never in his side's first three
 * joint turns nor in two joint turns running, and only while his own named leader is on the battlefield). Each player
 * scores the banners his own army wins; at the end the side that reached the banners gives each of its players 2 more,
 * and a player whose own leader was lost has 2 fewer; the highest wins.
 *
 * <p>The scenario leaves some points to the players; this module's readings (READINGS below, easy to change):
 * <ul>
 * <li>Who goes first in a joint turn: each partner rolls a die (a plain six-sided one), highest first, every joint turn,
 *     and that player plays his whole card (orders, moves and battles) before his partner plays his.</li>
 * <li>A lent unit is ordered, moved and battled by the player it was lent to; the banners it wins are scored for the
 *     player who lent it.</li>
 * <li>A banner won in the other side's turn (a battle back) goes to the army of the unit or leader that won it; one won
 *     with no unit (a camp, a works hex, Cassius alone) to the army whose turn it is, or in the enemy's turn to the army of
 *     the unit last attacked.</li>
 * <li>A First Strike played in the enemy's turn is replaced at once, as in the standard game.</li>
 * </ul>
 */
public final class Allies implements java.io.Serializable {
  public static final String HANDS = "ARMY_HANDS:", DECK_REMOVE = "ARMY_DECK_REMOVE:";
  /** The start option that plays it (games from 0.1.407; a four-player game of the scenario from before keeps Epic team play). */
  public static final String OPTION = "FOUR_ARMIES";
  // ---- readings (see the class note): change here
  /** A die roll each joint turn decides which partner plays first (false: the side's first seat always does). */
  static final boolean ROLL_EACH_JOINT_TURN = true;
  /** A lent unit's banners go to the army that lent it (false: to the army it now belongs to). */
  static final boolean LENT_SCORES_FOR_OWNER = true;
  static final int LEND_MAX = 2, DISCARD_USES = 3, DISCARD_NOT_BEFORE = 3, WIN_BONUS = 2, LEADER_LOSS = 2;

  /** The armies, each side's in seat order (first: seat 'O', second: seat 'L'). */
  final List<String> armies = new ArrayList<>();
  final Map<String, Side> sideOf = new HashMap<>();
  final Map<String, Integer> size = new HashMap<>();
  final Map<String, List<Card>> hands = new HashMap<>();
  /** Lent units: id to the army that owns it (scores its banners). */
  final Map<Integer, String> owner = new HashMap<>();
  final Map<String, Integer> won = new HashMap<>(), discards = new HashMap<>(), lastDiscard = new HashMap<>();
  /** The joint turn: whose card it is, the order of play, which of the two is playing (0, 1). */
  String acting; final List<String> order = new ArrayList<>(); int sub; int jointTurn = -1;
  /** The cards the side's players issued this joint turn (Counter Attack copies them next turn). */
  final List<Epic.Issue> jointIssues = new ArrayList<>();
  /** The armies whose hand each side's pointer shows now (Game.hands). */
  final EnumMap<Side, String> pointed = new EnumMap<>(Side.class);
  /** First Strikes played this turn: the armies to draw a replacement. */
  final List<String> fsDraws = new ArrayList<>();
  /** The piece striking now (banners won with it go to its army). */
  int striker;
  /** End of joint turn steps: 0 trade (who gives), 1 the giver's card, 2 the card back, 3 lending, 4 discard (3 cards). */
  int stage = -1; String giver; int lent; int discardLeft; boolean resulted;

  private Allies() {}

  /** Played: the Epic battlefield, four players, and the scenario names its armies' hands. */
  public static boolean wanted(Game g) { return g.board.isEpic() && Seats.players(g) == 4 && spec(g.scenario) != null && g.options.contains(OPTION); }
  /** The scenario's ARMY_HANDS option, or null. */
  public static String spec(Scenario s) { for (String o : s.options) if (o.startsWith(HANDS)) return o.substring(HANDS.length()); return null; }
  /** The army names at a side's two seats (seat order), from the scenario: for seat labels before a game. */
  public static List<String> armies(Scenario s, Side side) {
    List<String> l = new ArrayList<>(); String sp = spec(s); if (sp == null) return l;
    for (String kv : sp.split("/")) { String a = kv.split("=")[0]; if (sideOf(s, a) == side) l.add(a); }
    return l;
  }
  private static Side sideOf(Scenario s, String army) {
    for (Scenario.LeaderDef l : s.leaders) if (army.equals(l.army)) return l.side;
    for (Scenario.UnitDef u : s.units) if (army.equals(u.army)) return u.side;
    return null;
  }

  static Allies of(Game g) {
    if (!wanted(g)) return null;
    Allies a = new Allies();
    for (String kv : spec(g.scenario).split("/")) {
      String[] f = kv.split("="); Side s = sideOf(g.scenario, f[0]); if (s == null) continue;
      a.armies.add(f[0]); a.sideOf.put(f[0], s); a.size.put(f[0], Integer.parseInt(f[1])); a.hands.put(f[0], new ArrayList<>());
      a.won.put(f[0], 0); a.discards.put(f[0], 0);
    }
    return a;
  }
  /** Each side's deck loses ARMY_DECK_REMOVE's cards (a side deck each: from both). */
  static void deckRemove(Game g, Map<Card, Integer> m) {
    for (String o : g.scenario.options) if (o.startsWith(DECK_REMOVE)) for (String kv : o.substring(DECK_REMOVE.length()).split(",")) {
      String[] f = kv.split("="); Card c = Card.valueOf(f[0]); m.merge(c, -(f.length > 1 ? Integer.parseInt(f[1]) : 1), Integer::sum); if (m.get(c) <= 0) m.remove(c);
    }
  }
  /** The start: the cards out of the decks, then each army's hand, at random. */
  void deal(Game g) {
    for (String o : g.scenario.options) if (o.startsWith(DECK_REMOVE)) for (String kv : o.substring(DECK_REMOVE.length()).split(",")) {
      String[] f = kv.split("="); Card c = Card.valueOf(f[0]); int n = f.length > 1 ? Integer.parseInt(f[1]) : 1;
      for (Side s : g.sideDecks() ? Side.values() : new Side[] { Side.BOTTOM }) for (int i = 0; i < n; i++) g.deckFor(s).remove(c);
    }
    for (String a : armies) { int n = size.get(a); for (int i = 0; i < n; i++) hands.get(a).add(g.drawCard(sideOf.get(a), n - i, a)); }   // (hidden hands: dealt to the army's seat)
    for (Side s : Side.values()) point(g, s, seatArmy(s, 0));
  }

  // ------------------------------------------------------------------ who is who
  public List<String> armies() { return Collections.unmodifiableList(armies); }
  public List<String> armies(Side s) { List<String> l = new ArrayList<>(); for (String a : armies) if (sideOf.get(a) == s) l.add(a); return l; }
  public String seatArmy(Side s, int i) { List<String> l = armies(s); return i < l.size() ? l.get(i) : null; }
  public Side side(String army) { return sideOf.get(army); }
  public String acting() { return acting; }
  public String partner(String army) { for (String a : armies(sideOf.get(army))) if (!a.equals(army)) return a; return army; }
  /** The seat letter of an army: its side's first 'O', second 'L' (Seats' four-player positions O and F hold them). */
  public char seat(String army) { Side s = sideOf.get(army); return s != null && armies(s).indexOf(army) == 1 ? 'L' : 'O'; }
  /** The army a piece belongs to now (lent units: the borrower's). */
  public String armyOf(Piece p) { return p == null || p.army == null || !sideOf.containsKey(p.army) ? seatArmy(p == null ? Side.BOTTOM : p.side, 0) : p.army; }
  /** The army that scores a piece's banners. */
  String scorer(Piece p) { String o = owner.get(p.id); return LENT_SCORES_FOR_OWNER && o != null ? o : armyOf(p); }
  /** May the acting army give this piece an order? */
  boolean mine(Game g, Piece p) { return p.side != g.active || acting == null || acting.equals(armyOf(p)); }
  /** The army a holder of these seats sees the hand of: the one army he holds, else the one deciding now, else the one shown. */
  public String armyForSeats(Game g, Side s, String seats) {
    String a0 = seatArmy(s, 0), a1 = seatArmy(s, 1);
    boolean h0 = seats != null && seats.indexOf('O') >= 0, h1 = seats != null && seats.indexOf('L') >= 0;
    if (h0 && !h1) return a0;
    if (h1 && !h0) return a1;
    Decision d = g.decision();
    if (d != null && d.side == s) { String da = deciding(g, d); if (da != null) return da; }
    return pointed.getOrDefault(s, a0);
  }
  /** The army whose player answers a decision (null: either of the side's). */
  public String deciding(Game g, Decision d) {
    if (d == null || d.side == null) return null;
    if (d.kind == Decision.Kind.ALLY) {
      switch (stage) {
        case 1: return giver;
        case 2: return partner(giver);
        case 4: return acting;
        default: return null;
      }
    }
    switch (d.kind) {   // a unit's own answers: its army's player
      case RESPOND: case RETREAT: case EVADE: case BATTLE_BACK: case IGNORE_FLAGS: case LEADER_RETREAT: case ADVANCE: case BONUS_ATTACK: case FIRE_OR_CLOSE: case LEADER_CHECK: {
        Piece p = d.subject > 0 ? g.piece(d.subject) : null;
        if (p != null && p.side == d.side) return armyOf(p);
        break;
      }
      default:
    }
    if (d.side == g.active) return acting;
    return pointed.get(d.side);
  }
  public List<Card> hand(String army) { List<Card> h = hands.get(army); return h == null ? Collections.<Card>emptyList() : Collections.unmodifiableList(h); }
  public int handSize(String army) { Integer n = size.get(army); return n == null ? 0 : n; }
  public int won(String army) { return won.getOrDefault(army, 0); }
  public int discardsLeft(String army) { return DISCARD_USES - discards.getOrDefault(army, 0); }
  /** The armies whose hands the side's cards are counted from (both of the side's). */
  List<List<Card>> sideHands(Side s) { List<List<Card>> l = new ArrayList<>(); for (String a : armies(s)) l.add(hands.get(a)); return l; }
  /** Game.hands shows this army's hand for its side (the card rules read the side's hand). */
  void point(Game g, Side s, String army) { if (army == null || !hands.containsKey(army)) return; g.hands.put(s, hands.get(army)); pointed.put(s, army); }

  // ------------------------------------------------------------------ the joint turn
  /** The card phase: a new joint turn rolls for the order of play; then the acting army's hand is the side's. */
  void cardPhase(Game g) {
    if (jointTurn != g.turn) {
      jointTurn = g.turn; sub = 0; order.clear(); jointIssues.clear(); lent = 0; stage = -1;
      List<String> l = armies(g.active);
      if (l.size() == 2 && ROLL_EACH_JOINT_TURN) {
        int x, y;
        do { x = g.rand(6) + 1; y = g.rand(6) + 1; } while (x == y);
        String first = x > y ? l.get(0) : l.get(1);
        g.log("log.allyRoll", l.get(0), x, l.get(1), y, first);
        order.add(first); order.add(first.equals(l.get(0)) ? l.get(1) : l.get(0));
      } else order.addAll(l);
      joinLeaders(g);
    }
    striker = 0;
    acting = order.get(Math.min(sub, order.size() - 1));
    point(g, g.active, acting);
    g.log("log.allyPlays", acting);
  }
  /** EPIC_PLAY's extra choice: discard three and draw three. */
  boolean canDiscard(Game g) {
    if (acting == null || hands.get(acting).size() < 3) return false;
    if (discards.getOrDefault(acting, 0) >= DISCARD_USES || g.sideTurns(g.active) < DISCARD_NOT_BEFORE) return false;
    Integer last = lastDiscard.get(acting); if (last != null && last == g.sideTurns(g.active) - 1) return false;
    for (Piece p : g.pieces) if (p.isLeader() && acting.equals(p.name) && p.side == g.active) return !p.gone && p.hex != null;
    return false;
  }
  void startDiscard(Game g) {
    g.need(canDiscard(g) && g.epic.issues.isEmpty(), "err.notLegalNow");
    stage = 4; discardLeft = 3;
    discardDecision(g);
  }
  private void discardDecision(Game g) {
    Decision d = g.dec(Decision.Kind.ALLY, g.active, "prompt.allyDiscard", acting, discardLeft);
    d.cards.addAll(hands.get(acting)); d.max = discardLeft;
    g.decision = d;
  }
  /** The sub-turn is over (Game.endTurn): its cards to the discards; the partner plays next, or the joint turn ends. */
  void endSub(Game g) {
    Epic e = g.epic;
    g.discard.addAll(e.playedCards);
    boolean spartacus = e.playedCards.contains(Card.I_AM_SPARTACUS);
    if (g.option(Game.RV1)) for (Epic.Issue i : e.issues) if (i.eff == Card.I_AM_SPARTACUS) spartacus = true;
    for (Epic.Issue i : e.issues) jointIssues.add(i.copy());
    e.playedCards.clear();
    if (spartacus) { g.spartacusShuffle(g.active); g.log("log.spartacusReshuffle"); }
    fsReplace(g);
    joinLeaders(g);
    if (sub + 1 < order.size()) {   // the partner's card
      sub++;
      g.ordersTally();
      for (Piece p : g.pieces) p.resetTurn();
      for (Piece p : g.wagons) p.resetTurn();
      g.phase = Game.Phase.CARD; g.played = g.effective = null; g.leadershipLeader = 0; g.symbolsLeft = null; g.cardDice.clear(); g.diceSec = null; g.rallyDice.clear(); g.oneUnitChoice = false; g.endHeld = false;
      g.turnCards();
      return;
    }
    e.lastIssues.put(g.active, new ArrayList<>(jointIssues));
    for (String a : armies(g.active)) {   // each draws back up to his hand size
      List<Card> h = hands.get(a); int n = 0;
      while (h.size() < size.get(a)) { h.add(g.drawCard(g.active, size.get(a) - h.size(), a)); n++; }
      g.log("log.allyDraws", a, n);
    }
    point(g, g.active, acting);
    g.deckEnd(); if (g.phase == Game.Phase.OVER) { g.decision = g.dec(Decision.Kind.GAME_OVER, null, "prompt.wins", g.winner); return; }
    tradeStart(g);
  }
  /** First Strikes played in this turn: each army that played one draws its replacement. */
  void fsReplace(Game g) {
    for (String a : fsDraws) { hands.get(a).add(g.drawCard(sideOf.get(a), 1, a)); g.log("log.firstStrikeDraw", a); }
    fsDraws.clear(); g.firstStrikeDraws.clear();
  }
  /** A First Strike (or the ambush's card) left this army's hand: a replacement at the end of the turn. */
  void fsPlayed(Piece d) { fsDraws.add(armyOf(d)); }
  /** End of the joint turn: one card for one between the partners. */
  private void tradeStart(Game g) {
    List<String> l = armies(g.active);
    if (l.size() < 2 || hands.get(l.get(0)).isEmpty() || hands.get(l.get(1)).isEmpty()) { lendStart(g); return; }
    stage = 0; giver = null;
    Decision d = g.dec(Decision.Kind.ALLY, g.active, "prompt.allyTrade", l.get(0), l.get(1));
    for (String a : l) d.options.add("GIVE:" + a);
    d.canDecline = true;
    g.decision = d;
  }
  private void lendStart(Game g) {
    if (lent >= LEND_MAX || lendable(g).isEmpty()) { done(g); return; }
    stage = 3;
    Decision d = g.dec(Decision.Kind.ALLY, g.active, "prompt.allyLend", g.active, LEND_MAX - lent);
    for (Piece p : lendable(g)) d.pieces.add(p.id);
    d.canDecline = true;
    g.decision = d;
  }
  /** Units in the Center next to a partner's unit or leader, with no leader of their own. */
  List<Piece> lendable(Game g) {
    List<Piece> l = new ArrayList<>();
    for (Piece p : g.pieces) {
      if (p.gone || p.hex == null || p.isLeader() || p.side != g.active || p.wagon) continue;
      if (!g.board.flanks(p.hex, p.side).contains(Board.Flank.CENTER) || g.leaderAt(p.hex) != null) continue;
      String mine = armyOf(p), other = partner(mine);
      boolean near = false;
      for (Board.Hex n : g.board.neighbours(p.hex)) for (Piece q : g.pieces) if (!q.gone && n.equals(q.hex) && q.side == p.side && other.equals(armyOf(q))) near = true;
      if (near) l.add(p);
    }
    return l;
  }
  private void done(Game g) { stage = -1; giver = null; g.decision = null; g.finishEndTurn(); }

  /** Kind.ALLY answers. */
  void accept(Game g, Action a) {
    switch (stage) {
      case 0: {
        if (a.type == Action.Type.DECLINE) { g.log("log.allyNoTrade", g.active); lendStart(g); return; }
        g.need(a.type == Action.Type.CHOOSE_CARD && a.arg(0) != null && a.arg(0).startsWith("GIVE:") && g.decision.options.contains(a.arg(0)), "err.notLegalNow");
        giver = a.arg(0).substring(5); stage = 1;
        Decision d = g.dec(Decision.Kind.ALLY, g.active, "prompt.allyGive", giver, partner(giver));
        d.cards.addAll(hands.get(giver)); d.canDecline = true;
        g.decision = d; return;
      }
      case 1: {
        if (a.type == Action.Type.DECLINE) { g.log("log.allyNoTrade", g.active); lendStart(g); return; }
        g.need(a.type == Action.Type.CHOOSE_CARD, "err.notLegalNow");
        Card c = a.card(0); g.need(hands.get(giver).remove(c), "err.cardNotInHand");
        hands.get(partner(giver)).add(c);
        g.log("log.allyGive", giver, partner(giver));
        stage = 2;
        Decision d = g.dec(Decision.Kind.ALLY, g.active, "prompt.allyGiveBack", partner(giver), giver);
        for (Card x : hands.get(partner(giver))) if (x != c || Collections.frequency(hands.get(partner(giver)), c) > 1) d.cards.add(x);   // one back, never the same card
        if (d.cards.isEmpty()) d.cards.addAll(hands.get(partner(giver)));
        g.decision = d; return;
      }
      case 2: {
        g.need(a.type == Action.Type.CHOOSE_CARD && g.decision.cards.contains(a.card(0)), "err.notLegalNow");
        Card c = a.card(0); String p = partner(giver);
        g.need(hands.get(p).remove(c), "err.cardNotInHand");
        hands.get(giver).add(c);
        g.log("log.allyGiveBack", p, giver);
        lendStart(g); return;
      }
      case 3: {
        if (a.type == Action.Type.DECLINE) { done(g); return; }
        g.need(a.type == Action.Type.SELECT_PIECE, "err.notLegalNow");
        Piece p = g.piece(a.intArg(0)); g.need(p != null && lendable(g).contains(p), "err.notLegalNow");
        lend(g, p, partner(armyOf(p)), "log.allyLend");
        lent++;
        lendStart(g); return;
      }
      case 4: {
        g.need(a.type == Action.Type.CHOOSE_CARD, "err.notLegalNow");
        Card c = a.card(0); g.need(hands.get(acting).remove(c), "err.cardNotInHand");
        g.discard.add(c); discardLeft--;
        if (discardLeft > 0) { discardDecision(g); return; }
        List<Card> h = hands.get(acting);
        for (int i = 0; i < 3; i++) h.add(g.drawCard(g.active, 3 - i, acting));
        discards.merge(acting, 1, Integer::sum); lastDiscard.put(acting, g.sideTurns(g.active));
        g.log("log.allyDiscard", acting, discardsLeft(acting));
        stage = -1;
        g.endTurn(); return;
      }
      default: throw g.err("err.notLegalNow");
    }
  }
  private void lend(Game g, Piece p, String to, String key) {
    String from = armyOf(p);
    if (!owner.containsKey(p.id)) owner.put(p.id, from);
    if (to.equals(owner.get(p.id))) owner.remove(p.id);   // lent back
    p.army = to;
    g.log(key, from, Msg.p(p), to);
  }
  /** A leader that ends with a unit of his partner's army takes it into his own. */
  void joinLeaders(Game g) {
    for (Piece l : g.pieces) {
      if (!l.isLeader() || l.gone || l.hex == null || !sideOf.containsKey(armyOf(l))) continue;
      Piece u = g.unitAt(l.hex);
      if (u == null || u.side != l.side || armyOf(u).equals(armyOf(l))) continue;
      lend(g, u, armyOf(l), "log.allyJoins");
    }
  }

  // ------------------------------------------------------------------ banners and the result
  /** A banner side s has won: whose. */
  void credit(Game g, Side s) {
    Piece st = striker > 0 ? g.piece(striker) : null;
    String a = st != null && st.side == s ? scorer(st) : s == g.active ? acting : pointed.get(s);
    if (a == null || sideOf.get(a) != s) a = seatArmy(s, 0);
    won.merge(a, 1, Integer::sum);
  }
  /** Each player's total: his army's banners, the winning side's bonus, his own leader's loss. */
  public int total(Game g, String army) {
    int t = won(army);
    if (g.winner != null && g.winner == sideOf.get(army)) t += WIN_BONUS;
    if (leaderLost(g, army)) t -= LEADER_LOSS;
    return t;
  }
  public boolean leaderLost(Game g, String army) { for (Piece p : g.pieces) if (p.isLeader() && army.equals(p.name) && p.side == sideOf.get(army)) return p.gone; return false; }
  /** The players with the highest total. */
  public List<String> winners(Game g) {
    int best = Integer.MIN_VALUE; List<String> l = new ArrayList<>();
    for (String a : armies) { int t = total(g, a); if (t > best) { best = t; l.clear(); } if (t == best) l.add(a); }
    return l;
  }
  /** At the end of the battle: the four results in the log. */
  void result(Game g) {
    for (String a : armies) g.log("log.allyScore", a, won(a), total(g, a));
    List<String> w = winners(g);
    if (w.size() == 1) g.log("log.allyWinner", w.get(0), total(g, w.get(0)));
    else g.log("log.allyTie", String.join(" & ", w), total(g, w.get(0)));
  }
}
