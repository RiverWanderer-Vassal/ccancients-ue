// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.engine;
import ccue.engine.Side;
import ccue.engine.Msg;
import ccue.engine.GameError;
import ccue.engine.Fair;

import ccaue.engine.Board.*;
import ccaue.engine.Decision.Kind;
import ccaue.engine.Types.*;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.security.SecureRandom;
import java.util.*;
import java.util.function.Consumer;

/**
 * The rules engine for Commands & Colors: Ancients. A game is fully determined by its scenario text plus the list of
 * encoded actions (each carrying its own recorded randomness), so saves, network play, logs and undo all reduce to replay.
 * Turn sequence (rule book 5): play a Command card, order units and leaders, move, battle, draw a new card.
 */
public final class Game {
  static {   // core's shared pieces, set for this module (cc-ue-core engine split, v0.2.0)
    ccue.engine.Fair.SERVICE_MODULE = "CCAue";
    ccue.engine.Fair.addKey(System.getProperty("ccaue.diceKey"));   // the module's own test-key setting
    ccue.engine.Msg.english = m -> Text.EN.render(null, m);
  }
  public enum Phase { CARD, ORDER, MOVE, COMBAT, MOVE2, END, OVER }

  public final Scenario scenario;
  public final Board board;
  final List<Piece> pieces = new ArrayList<>();
  final EnumMap<Side, List<Card>> hands = new EnumMap<>(Side.class);
  final List<Card> deck = new ArrayList<>(), discard = new ArrayList<>();
  /** SIDE_DECKS (JB21): the top side's own Command deck (the bottom side draws from {@code deck}); empty otherwise. */
  final List<Card> deckTop = new ArrayList<>();
  final EnumMap<Side, Integer> banners = new EnumMap<>(Side.class);
  final EnumMap<Side, List<Msg>> bannerLog = new EnumMap<>(Side.class);
  /** For the Victory Banner track (display only): beside each banner in bannerLog, { the turn it was won, the strength
   *  the eliminated unit had when the step that eliminated it began (0: not a unit) }. */
  final EnumMap<Side, List<int[]>> bannerInfo = new EnumMap<>(Side.class);
  final Map<Integer, Integer> strengthBeforeLoss = new HashMap<>();
  /** A unit's blocks just before the loss that eliminated it (-1 if not eliminated by a loss): display only. */
  public int strengthBeforeLoss(int id) { return strengthBeforeLoss.getOrDefault(id, -1); }
  /** A unit's blocks as the roll that hit it in the current attack began (core v0.206.3 banners.strengthAtStart: an
   *  eliminated unit's banner shows its strength before that combat's hits and any retreat losses); cleared at each attack. */
  final Map<Integer, Integer> strengthAtCombat = new HashMap<>();
  /** The card each side played last (as it took effect), and the section a Leadership Any Section leader was in. */
  final EnumMap<Side, Card> lastPlayed = new EnumMap<>(Side.class);
  final EnumMap<Side, Set<Section>> lastLeadershipSections = new EnumMap<>(Side.class);
  /** Sides that played First Strike this turn: they draw first at the end of the turn. */
  final List<Side> firstStrikeDraws = new ArrayList<>();
  final Deque<Proc> procs = new ArrayDeque<>();
  final List<Action> history = new ArrayList<>();
  final List<String> log = new ArrayList<>();       // English (tests, logs on disk)
  final List<Msg> logMsgs = new ArrayList<>();      // rendered by each client in its own language
  /** The history step that wrote each log line (-1: none, e.g. set-out) and the side whose action each step was (from
   *  CCN UE #183, for the log's bands): display only, never in a save. */
  final List<Integer> logStep = new ArrayList<>();
  final List<Side> stepActor = new ArrayList<>();
  /** Steps that showed hidden information without dice or a draw (a hidden unit revealed, a hidden set-up shown): Undo,
   *  Back and Reset stop there as at a roll (Mark, 3 Dec 2026: "No undo of hidden information"). */
  final Set<Integer> stepShown = new HashSet<>();
  boolean shownNow;
  /** Hidden information is being shown in the step now applied: it cannot be undone. */
  void shown() { shownNow = true; }
  final List<Integer> stepTurn = new ArrayList<>();   // the turn each history step was taken in (its index, Dice record)
  final List<Phase> stepPhase = new ArrayList<>();   // the phase each history step was taken in (Reset: core standards "Back and Reset")
  /** For each log line: ' ' no randomness, 'S' from a secured roll or draw, 'U' from an unsecured one, 'R' a re-roll. */
  final List<Character> logMark = new ArrayList<>();
  static final String SEEDED = "SEEDED";
  final Map<String, String> chainHeads = new TreeMap<>();
  public final List<Roll> rolls = new ArrayList<>(); // dice shown to the UI, newest last
  /** Each piece's last move, hex by hex along a legal route (Moves.route), for the board's and films' animation. */
  public final Map<Integer, List<Board.Hex>> routes = new HashMap<>();
  public int turnRollStart, battleRollStart;
  /** Optional rules in force (travel with the START action). */
  final Set<String> options = new TreeSet<>();
  /** Turns each side has completed (scenario rules that start after a side's first turn). */
  final EnumMap<Side, Integer> sideTurns = new EnumMap<>(Side.class);
  /** Scenario objectives already scored (camps captured, extra cards drawn). */
  final Set<String> scored = new TreeSet<>();
  /** Has a capture: line taken this hex (X41: a captured hex is drawn as its real terrain)? */
  public boolean captured(Board.Hex h) { return scored.contains("capture:" + h); }
  public int sideTurns(Side s) { return sideTurns.getOrDefault(s, 0); }

  Side active; int turn; Phase phase = Phase.CARD; Side winner; boolean draw;
  /** Why the game ended (results recording): banners, sudden-death, concession, draw; null while it goes on. */
  String endReason;
  public String endReason() { return endReason; }
  /** The card played, the card it acts as (Counter Attack), the side's Command when it was played. */
  Card played, effective; int command;
  /** Solitaire card system (CDG Solo System, Power of Three), or null. */
  public Solo solo;
  Decision decision;
  int overrides;
  /** The sides playing in Manual (#32, as CCN UE #282), and those of them Supervised (the rules monitor reports). */
  final java.util.EnumSet<Side> manual = java.util.EnumSet.noneOf(Side.class), supervised = java.util.EnumSet.noneOf(Side.class);
  /** Is side s playing in Manual? */
  public boolean manual(Side s) { return s != null && manual.contains(s); }
  /** Is any side in Manual (the computer does not play then)? */
  public boolean anyManual() { return !manual.isEmpty(); }
  /** The line of sight thread (LosThread): null when from sees to, else the hexes in the way (Combat.losBlockers). */
  public Set<Board.Hex> losBlockers(Board.Hex from, Board.Hex to) { return Combat.losBlockers(this, from, to); }
  /** The line of sight thread's Shift test: do to's fortifications cover it from from? Null when it has none. */
  public Boolean fortificationsProtect(Board.Hex to, Board.Hex from) { return Combat.fortificationsProtect(this, to, from); }
  /** No Command card played yet in this battle (Save scenario is offered until then; core standards). */
  public boolean beforeFirstCard() {
    if (phase == Phase.OVER || played != null || !lastPlayed.isEmpty()) return false;
    if (epic != null) { if (!epic.playedCards.isEmpty()) return false; for (List<Epic.Issue> l : epic.lastIssues.values()) if (!l.isEmpty()) return false; }
    return true;
  }
  /** The whole table in Manual (every army). */
  public boolean allManual() { return manual.size() == Side.values().length; }
  /** The dice the rules give a attacking d now (#32 combat by hand). */
  public int diceByRules(Piece a, Piece d) { return Combat.diceByRules(this, a, d); }
  /** The faces that would hit a attacking d (Click to Roll's preview). */
  public List<Types.Face> hitFaces(Piece a, Piece d) { return Combat.hitFaces(this, a, d); }
  /** When each side went into Manual (the action count) and its hand then (#32: the return-to-rules check counts the cards). */
  final Map<Side, Integer> manualFrom = new EnumMap<>(Side.class), manualHand = new EnumMap<>(Side.class);
  /** The spans of actions played with an army in Manual, [first, last] (1-based), for the log and the results. */
  final List<int[]> manualSpans = new ArrayList<>();
  public List<int[]> manualSpans() { List<int[]> l = new ArrayList<>(); for (int[] x : manualSpans) l.add(x.clone()); if (!manual.isEmpty()) { int f = Integer.MAX_VALUE; for (int v : manualFrom.values()) f = Math.min(f, v); l.add(new int[] { f, history.size() }); } return l; }
  /** Back to the rules (#32): what must be put right first (empty when the position is sound): one unit and one Leader a
   *  hex, blocks within strength, and as many Command cards in the side's hand as when Manual began. */
  public List<Msg> returnCheck(Side s) {
    List<Msg> l = new ArrayList<>(); Map<Hex, Integer> units = new HashMap<>(), leaders = new HashMap<>();
    for (Piece p : pieces) {
      if (p.gone || p.hex == null) continue;
      (p.isLeader() ? leaders : units).merge(p.hex, 1, Integer::sum);
      if (!p.isLeader() && (p.blocks < 1 || p.blocks > Math.max(p.kind.blocks, p.startBlocks))) l.add(Msg.of("check.blocks", Msg.p(p), p.blocks));
    }
    for (Map.Entry<Hex, Integer> e : units.entrySet()) if (e.getValue() > 1) l.add(Msg.of("check.stackUnits", e.getKey()));
    for (Map.Entry<Hex, Integer> e : leaders.entrySet()) if (e.getValue() > 1) l.add(Msg.of("check.stackLeaders", e.getKey()));
    // the hand against the army's Command (Mark, 16 Nov 2026: the size when Manual began was a spurious challenge once the
    // turn's own draw had been made): Epic, never more than its Command; otherwise its Command, less the card in play
    if (options.contains(CMD_NOW)) { handCheck(s, l); return l; }
    int n = hands.get(s).size(), cmd = commandCards(s), want = cmd - (epic == null && s == active && played != null && !hands.get(s).contains(played) ? 1 : 0);
    if (epic != null ? n > cmd : n != want) l.add(Msg.of("check.cardsCommand", s, n, want));   // games before 0.1.69: as they were played
    return l;
  }
  /** Back to the rules (games from 0.1.69, #127): the hand against what the rules say it holds now. Epic: no more than
   *  the Command now. CDG solo: every card on the side's display. Power of Three: three cards (on the side's own turn,
   *  one to three while its card is played and kept). Otherwise: the Command now, less the card in play on its own turn
   *  and a First Strike played in defence this turn (drawn back at the turn's end). */
  private void handCheck(Side s, List<Msg> l) {
    int n = hands.get(s).size();
    if (solo != null && solo.mode == Solo.Mode.CDG) { int want = solo.displayCount(s); if (n != want) l.add(Msg.of("check.cardsDisplay", s, n, want)); return; }   // (Epic too)
    if (epic != null) { int cmd = commandNow(s); if (n > cmd) l.add(Msg.of("check.cardsCommand", s, n, cmd)); return; }
    int fs = Collections.frequency(firstStrikeDraws, s);   // First Strikes played in defence, drawn back at the turn's end
    if (solo != null) { if (s == active ? n < 1 || n > 3 : n != 3 - fs) l.add(Msg.of("check.cardsPo3", s, n)); return; }
    int want = commandNow(s) - (s == active && played != null ? 1 : 0) - fs;   // the card in play (another copy may still be in hand)
    if (n != want) l.add(Msg.of("check.cardsCommand", s, n, want));
  }
  /** Play resumes at the start of a side's turn (#32): the card in play goes back to its hand, the turn begins again. */
  void resumeTurn(Side s) {
    if (played != null && !hands.get(active).contains(played) && !discard.contains(played)) hands.get(active).add(played);
    procs.clear(); active = s;
    for (Piece p : pieces) p.resetTurn();
    for (Piece p : wagons) p.resetTurn();
    phase = Phase.CARD; played = effective = null; leadershipLeader = 0; symbolsLeft = null; cardDice.clear(); diceSec = null; rallyDice.clear(); oneUnitChoice = false; endHeld = false;
    log("log.resumeTurn", s);
    turnCards();
  }
  public boolean supervised(Side s) { return s != null && supervised.contains(s); }
  /** Leadership: the leader the card was issued to (0: none chosen yet; -1: the one-unit alternative). */
  int leadershipLeader;
  /** I Am Spartacus and Rally: the dice rolled, and those still to use (light, medium, heavy, leader). */
  int[] symbolsLeft; List<Face> cardDice = new ArrayList<>();
  /** Epic team play (games with EPIC_RULES): the section each card die was given to by the Overall Commander (0 Left,
   *  1 Center, 2 Right), in the order of cardDice; null while not allotted, or in a game where the dice are one pool. */
  List<Integer> diceSec;
  /** Rally: the dice used so far (by their place in cardDice). */
  final List<Integer> rallyDice = new ArrayList<>();
  /** The "order 1 unit of your choice" alternative is in force for this card. */
  boolean oneUnitChoice;
  /** The turn whose Line Command rally (LINE_RALLY, X series) has been rolled. */
  int lineRallied = -1;
  /** X02: pass turns taken (PASS_TURNS) and the turn of each side's last; I Am Spartacus plays (SPARTACUS_DRAW); the
   *  side given a last turn to reach its banners too (LAST_CHANCE) and the count of its turns that ends it. */
  final EnumMap<Side, Integer> passes = new EnumMap<>(Side.class), passTurn = new EnumMap<>(Side.class);
  /** Units and leaders off the battlefield by the scenario's exits (X05: EXIT_WIN). */
  final EnumMap<Side, Integer> exitCount = new EnumMap<>(Side.class);
  int spartacusPlays; Side chaser; int chaseUntil;
  /** X09: the elephant making the Elephant Reserve Move (ELEPHANT_RESERVE), or 0. */
  int reserveMover, reserveHexes;
  /** Epic: the issue (card played) now being ordered; 0 in the standard game. */
  int curIssue;
  /** Epic Ancients II turn state, or null for the standard game. */
  public Epic epic;
  /** The card that ordered this piece (Epic: its own; standard: the turn's card). */
  public Card cardOf(Piece p) { return p.orderCard != null ? p.orderCard : effective; }
  /** The piece was ordered as "1 unit of your choice" (no card effects). */
  public boolean oneUnit(Piece p) { return p.orderCard != null ? p.oneUnit : oneUnitChoice; }
  /** Rolls made when the orders were given: an order can be taken back until anything more is rolled. */
  int rollsAtOrders;

  private final Random rng;
  Action current;
  private Consumer<String> logListener;

  /** Dice shown to the players: who rolled, why, the faces, and the result once known. */
  public static final class Roll implements java.io.Serializable {
    public final Side side; public final Msg title; public final List<Face> faces; public final int targetId; public Msg result;
    /** Results recording (cc-ue-core docs/results-hooks.md): the faces that would have hit for this roll, as the rules
     *  decided when it was counted (empty for rolls not made for hits, null if not recorded), and the hits and flags
     *  counted (-1 when they don't apply). A recording only: replays are unchanged. */
    public Set<Face> hitFaces; public int hits = -1, flags = -1;
    /** Where it was rolled, when not where its target ends the step: a leader's escape through an enemy unit's hex (Mark,
     *  25 Nov 2026: "Escape dice, like LCC should be shown near the leader who is escaping, the leader should be shown in
     *  the same hex as the unit ... through which he is escaping"). Null: at the target. Display only. */
    public Board.Hex at;
    /** An elephant's swords rolled again (Mark, 28 Nov 2026: "show elephant re-rolls on swords separately"): the faces
     *  from this index on are the second throw; -1 when there is none. Display and figures only. */
    public int again = -1;
    Roll(Side s, Msg t, List<Face> f, int target) { side = s; title = t; faces = new ArrayList<>(f); targetId = target; }
    @Override public String toString() { return title + ": " + faces + (result == null ? "" : " — " + result); }
  }

  // ------------------------------------------------------------------ construction / replay

  public Game(Scenario s) { this(s, new SecureRandom()); }
  public Game(Scenario s, Random rng) {
    this.scenario = s; this.board = s.buildBoard(); this.rng = rng;
    for (Side sd : Side.values()) { hands.put(sd, new ArrayList<>()); banners.put(sd, 0); bannerLog.put(sd, new ArrayList<>()); bannerInfo.put(sd, new ArrayList<>()); }
    int id = 1;
    for (Scenario.UnitDef u : s.units) {
      Piece p = new Piece(id++, u.side, u.kind, null, u.art, u.hex);
      p.blocks = u.blocks; p.startBlocks = Math.max(u.blocks, u.of);   // JR01 of=: its full strength   // a scenario may field a unit above or below the normal strength
      p.noRanged = u.noRanged; p.bow = u.bow; p.javelin = u.javelin; p.special = u.special; p.reserve = u.reserve; p.army = u.army; p.fixed = u.fixed; p.emplaced = u.emplaced; p.dormant = u.dormant; p.confine = u.confine; p.placeAt = u.placeAt; p.zone = u.zone; p.ifOpt = u.ifOpt; p.defect = u.defect; p.retreatTo = u.retreat; p.hidden = u.hidden;
      pieces.add(p);
    }
    for (Scenario.LeaderDef l : s.leaders) { Piece p = new Piece(id++, l.side, null, l.name, l.art, l.hex); p.dormant = l.dormant; p.reserve = l.reserve; p.army = l.army; p.confine = l.confine; p.placeAt = l.placeAt; p.zone = l.zone; p.retreatTo = l.retreat; p.special = l.special; p.hidden = l.hidden; pieces.add(p); }
    for (Scenario.WagonDef w : s.wagons) { Piece p = new Piece(1000 + id++, w.side, null, w.ship ? "Ship" : "Baggage Wagon", w.ship ? "ship" : "baggage", w.hex); p.wagon = true; p.ship = w.ship; wagons.add(p); }
    boolean epicDeck = s.cols >= 20;   // the Epic battlefield plays with the 100-card Epic Ancients II deck
    for (Card c : Card.values()) for (int i = 0; i < (epicDeck ? c.epicCount : c.count); i++) deck.add(c);
    for (String o : s.options) if (o.startsWith("DECK_REMOVE:")) for (String kv : o.substring(12).split(",")) { String[] f = kv.split("="); for (int i = 0; i < (f.length > 1 ? Integer.parseInt(f[1]) : 1); i++) deck.remove(Card.valueOf(f[0])); }   // X19: the Marian deck
    if (s.option("SIDE_DECKS")) deckTop.addAll(deck);   // JB21: each side its own deck, never combined
    applyScenarioRules();
    for (Board.Hex h : scenario.scalable) board.removeRamparts(h);   // scalable walls: their own rules, not rampart sides
    towers.addAll(scenario.siegeTowers);
    for (Piece p : pieces) if (!p.isLeader() && p.hex != null && scenario.siegeOil.contains(p.hex)) p.oil = true;
    for (Side sd : Side.values()) turnHolds(sd, false);   // BR07: the side holding the majority at the start has the banner
    for (String o : rules()) if (o.startsWith("SEIZE:") && o.endsWith(":start")) {   // TT15: the side holds the seized hex's banner from the start
      Side sd = Side.valueOf(o.substring(6, o.indexOf('='))); String hx = o.substring(o.indexOf('=') + 1).split(":")[0];
      if (scored.add("seized:" + sd + ":" + hx)) { Msg why = Msg.of("banner.seize", Board.parse(hx)); banners.put(sd, banners.get(sd) + 1); bannerLog.get(sd).add(why); noteBanner(sd, why); }
    }
  }
  /** Order cost (603 Sepeia, option GROVE:side): that side's unit in a forest hex of the Sacred Grove needs two orders
   *  from a Section card. */
  public int orderCost(Piece p) {
    if (!p.isLeader() && p.dormant && option("WAKE_ORDER:" + p.side)) return 2;   // C3i14: two orders wake an inactive unit
    return !p.isLeader() && option("GROVE:" + p.side) && p.hex != null && board.terrain(p.hex) == Board.Terrain.FOREST ? 2 : 1;
  }
  /** A hill for battle, or a hex the scenario says counts as one (308: the Gallic camps). */
  public boolean hill(Board.Hex h) { return h != null && (board.terrain(h) == Board.Terrain.HILL || scenario.hillAlso.contains(h)); }
  /** 308: a hill next to a forest is too steep to climb from that forest, and they do not battle each other. */
  public boolean steepForestHill(Board.Hex hill, Board.Hex forest) {
    return option("HILL_FOREST_STEEP") && hill != null && forest != null && board.terrain(hill) == Board.Terrain.HILL && board.terrain(forest) == Board.Terrain.FOREST && board.adjacent(hill, forest);
  }
  /** A unit's missile range: RANGE_MAX:n (JD41 Night Rules) caps every range at n hexes. */
  public int rangeOf(Piece p) {
    int r = XRules.cmdChariot(this, p) ? 2 : XRules.fireNear(this, p) && !p.missile() ? Types.Kind.LC.range : p.range();   // X72: Scipio's horse fire as light cavalry   // RH: the commander chariots, 2 hexes
    for (String o : rules()) if (o.startsWith("RANGE:") && o.indexOf('=') > 0 && p.specialIs(o.substring(6, o.indexOf('=')).replace('_', ' '))) r = Integer.parseInt(o.substring(o.indexOf('=') + 1));   // X42: RANGE:special=n, the Libyan chariots fire at 2
    for (String o : rules()) if (o.startsWith("RANGE_MAX:")) r = Math.min(r, Integer.parseInt(o.substring(10)));
    for (String o : rules()) if (o.startsWith("RANGE_EARLY:")) { String[] f = o.substring(12).split("="); if (turn <= Integer.parseInt(f[0])) r = Math.min(r, Integer.parseInt(f[1])); }   // X66: RANGE_EARLY:n=m, the night: m hexes in the first n player-turns
    if (!p.isLeader()) for (String o : rules()) if (o.startsWith("KIND_RANGE:" + p.kind.name() + "=")) r = Math.min(r, Integer.parseInt(o.substring(o.indexOf('=') + 1)));   // JB16: the war machines' shorter range
    if (!p.isLeader()) for (String o : rules()) if (o.startsWith("KIND_RANGE:" + p.side + ":" + p.kind.name() + "=")) r = Math.min(r, Integer.parseInt(o.substring(o.indexOf('=') + 1)));   // JD92: one side's auxilia (0: no fire)
    if (!p.isLeader()) for (String o : rules()) if (o.startsWith("KIND_FIRE_FROM:" + p.side + ":" + p.kind.name() + "=") && sideTurns(p.side) < Integer.parseInt(o.substring(o.indexOf('=') + 1)) - 1) r = 0;   // KP02: the war machine fires from the side's n-th turn
    return r;
  }
  /** BLANK_SECTION:LEFT|RIGHT (JD41: the board section on that side of the screen is not in play): the flank it is for
   *  side s (null: none). A card for that flank may be used for one of the other sections. */
  public Board.Flank blankFlank(Side s) {
    for (String o : rules()) if (o.startsWith("BLANK_SECTION:")) {
      boolean left = o.substring(14).equals("LEFT");
      return left == (s == Side.BOTTOM) ? Board.Flank.LEFT : Board.Flank.RIGHT;
    }
    return null;
  }
  /** Is hex h in flank f for side s, as an Inspired card's section (null: any), the blank section's card going anywhere? */
  public boolean inFlank(Board.Flank f, Board.Hex h, Side s) { return f == null || f == blankFlank(s) || board.flanks(h, s).contains(f); }
  /** SURPRISE:SIDE (JD41): during that side's first turn its attacks roll 1 more die, and the enemy (side s here)
   *  battles back with 1 die fewer and may not play First Strike. Is side s surprised now? */
  /** SURPRISE_DICE:SIDE (JD08): only the attack die of a surprise, in that side's first turn (the enemy battles back as usual). */
  public boolean surpriseDice(Piece a) { return active == a.side && sideTurns(a.side) == 0 && option("SURPRISE_DICE:" + a.side); }
  /** RAMPART_OFF_FIRST:SIDE (JD77): in the enemy's first turn that side's ramparts give no cover (not yet manned). */
  public boolean rampartsOff(Piece d) { Side x = d.side.other(); return active == x && sideTurns(x) == 0 && option("RAMPART_OFF_FIRST:" + d.side); }
  public boolean surprise(Side s) { Side x = s.other(); return active == x && sideTurns(x) == 0 && option("SURPRISE:" + x); }
  /** DORMANT_SAFE:SIDE (JD42): that side's dormant units may not be attacked until they wake. */
  public boolean untouchable(Piece p) { return p != null && ((option("DORMANT_SAFE:" + p.side) && asleep(p)) || ship(p) || safeUntilOrdered(p) || turncoat(p)); }   // JD91: the turncoats stand apart   // JB02: the ships are never attacked
  /** WAKE_ROLL:SIDE=FACE (JD42): at the end of each of that side's turns, while it has dormant units or leaders, it rolls
   *  1 die; that symbol wakes them all. */
  /** WAKE_BEHIND:SIDE=n (JD18): that side's dormant units and leaders wake when one of its turns starts with it n or
   *  more banners behind (not when attacked). */
  void wakeBehind() {
    for (String o : rules()) if (o.startsWith("WAKE_BEHIND:" + active + "=") && banners(active.other()) - banners(active) >= Integer.parseInt(o.substring(o.indexOf('=') + 1)))
      for (Piece p : pieces) if (p.side == active && !p.gone && p.dormant) { p.dormant = false; log("log.roused", Msg.p(p)); }
  }
  /** DEVOTIO:SIDE[=Name] (JD19, JD23 Act of Devotio): once a game, at the start of a turn of that side with it 2 or more
   *  banners behind, it may move a leader (the one named) up to 4 hexes next to an enemy unit and remove him: the side
   *  gains a banner (the enemy none). In its next turn its units hit on helmets in Close Combat without a leader, and at
   *  the end of that turn it draws a card more (its hand 1 larger). The leaders who may make it now. */
  List<Piece> devotioLeaders() {
    List<Piece> l = new ArrayList<>();
    if (scored.contains("devotio:" + active) || phase != Phase.CARD) return l;
    String name = null; boolean on = false;
    for (String o : rules()) if (o.equals("DEVOTIO:" + active) || o.startsWith("DEVOTIO:" + active + "=")) { on = true; if (o.contains("=")) name = o.substring(o.indexOf('=') + 1).replace('_', ' '); }
    if (!on || banners(active.other()) - banners(active) < 2) return l;
    for (Piece p : pieces) if (p.side == active && p.isLeader() && !p.gone && p.hex != null && (name == null || name.equals(p.name)) && !asleep(p)) {
      boolean ok = false;
      for (Board.Hex h : board.allHexes()) if (Board.distance(p.hex, h) <= 4 && !board.impassable(h) && (unitAt(h) == null || unitAt(h).side == active) && adjacentEnemyUnit(h, active)) { ok = true; break; }
      if (ok) l.add(p);
    }
    return l;
  }
  /** The turn after the Act of Devotio, for a unit of that side. */
  public boolean devotioTurn(Piece a) { return a.side == active && scored.contains("devotioTurn:" + active + ":" + sideTurns(active)); }
  /** The Act of Devotio: the leader is chosen (pieces), then the card is played as usual. */
  static final class Devotio implements Proc {
    @Override public Decision run(Game g) {
      Decision d = g.dec(Kind.SELECT_PIECE, g.active, "prompt.devotio", g.active);
      for (Piece p : g.devotioLeaders()) d.pieces.add(p.id);
      return d;
    }
    @Override public boolean accept(Game g, Action a) {
      if (a.type != Action.Type.SELECT_PIECE) return false;
      Piece l = g.piece(Integer.parseInt(a.arg(0)));
      if (l == null || !g.devotioLeaders().contains(l)) return false;
      g.procs.remove(this);
      g.scored.add("devotio:" + g.active); g.scored.add("devotioTurn:" + g.active + ":" + (g.sideTurns(g.active) + 1));
      g.log("log.devotio", Msg.p(l));
      g.removeNoBanner(l, "log.devotioGone");
      g.gainBanner(g.active, Msg.of("banner.devotio"));
      if (g.phase != Phase.OVER) g.turnCards();
      return true;
    }
  }
  /** WAKE_REACH:SIDE=OTHER:n (JD88): the side's dormant units and leaders wake when a turn of OTHER ends with one of its
   *  units on a hill or within n rows of the side's own edge ("woken:SIDE"; WAKE_AFTER and reserves when=woken count from it). */
  void wakeReach() {
    for (String o : rules()) if (o.startsWith("WAKE_REACH:")) {
      Side s = Side.valueOf(o.substring(11, o.indexOf('='))); String[] w = o.substring(o.indexOf('=') + 1).split(":");
      Side by = Side.valueOf(w[0]); int n = Integer.parseInt(w[1]);
      if (active != by || scored.contains("woken:" + s)) continue;
      boolean hit = false;
      for (Piece u : units(by)) if (u.hex != null && (board.terrain(u.hex) == Board.Terrain.HILL || (s == Side.TOP ? u.hex.r <= n : u.hex.r > board.rows - n))) hit = true;
      if (!hit) continue;
      scored.add("woken:" + s); scored.add("wokenAt:" + s + ":" + sideTurns(s) + ":" + (sideTurns(by) + 1));
      log("log.wakeReach", s);
      for (Piece p : pieces) if (p.side == s && !p.gone && p.dormant) { p.dormant = false; log("log.roused", Msg.p(p)); }
    }
  }
  /** Turns of side s (completed, or started for the active side) since side w was woken by WAKE_REACH; -1 if not yet. */
  int turnsSinceWoken(Side w, Side s) {
    for (String x : scored) if (x.startsWith("wokenAt:" + w + ":")) { String[] q = x.split(":"); int at = Integer.parseInt(q[s == w ? 2 : 3]); return sideTurns(s) + (active == s ? 1 : 0) - at; }
    return -1;
  }
  /** WAKE_AFTER:SIDE=group:OTHER:n (JD88): the side's dormant units wake once the enemy reserve group has been called in, or
   *  at the start of the side's n-th turn after OTHER was woken (WAKE_REACH). */
  void wakeAfter() {
    for (String o : rules()) if (o.startsWith("WAKE_AFTER:")) {
      Side s = Side.valueOf(o.substring(11, o.indexOf('='))); String[] w = o.substring(o.indexOf('=') + 1).split(":");
      int since = turnsSinceWoken(Side.valueOf(w[1]), s);
      if (!reserveCalled(w[0]) && !scored.contains("arrive:" + w[0]) && !(active == s && since >= Integer.parseInt(w[2]))) continue;
      for (Piece p : pieces) if (p.side == s && !p.gone && p.dormant) { p.dormant = false; log("log.roused", Msg.p(p)); }
    }
  }
  /** HILL_BY:SIDE=n (JD88): the enemy wins if no unit of the side has ended one of its turns on a hill by the end of its n-th turn. */
  void hillBy() {
    for (String o : rules()) if (o.startsWith("HILL_BY:" + active + "=")) {
      for (Piece u : units(active)) if (u.hex != null && board.terrain(u.hex) == Board.Terrain.HILL) scored.add("onHill:" + active);
      if (!scored.contains("onHill:" + active) && sideTurns(active) + 1 >= Integer.parseInt(o.substring(o.indexOf('=') + 1)) && phase != Phase.OVER) {
        winner = active.other(); phase = Phase.OVER; endReason = "objective"; log("log.hillBy", winner, active);
      }
    }
  }
  /** TURN_FIRE:SIDE=n:HILL / TURN_FIRE:SIDE=n:KIND (JD71): at the start of each of the side's turns, every enemy unit on a
   *  hill takes n dice of missile fire; with a kind, the side may fire n dice at one enemy unit of that kind. */
  boolean turnFireDue() { for (String o : rules()) if (o.startsWith("TURN_FIRE:" + active + "=")) return true; return false; }
  static final class TurnFire implements Proc {
    List<Integer> hill; int i; boolean chosen, finished;
    int dice(Game g, boolean onHill) {
      for (String o : g.rules()) if (o.startsWith("TURN_FIRE:" + g.active + "=")) { String[] w = o.substring(o.indexOf('=') + 1).split(":"); if (w[1].equals("HILL") == onHill) return Integer.parseInt(w[0]); }
      return 0;
    }
    String kind(Game g) { for (String o : g.rules()) if (o.startsWith("TURN_FIRE:" + g.active + "=")) { String[] w = o.substring(o.indexOf('=') + 1).split(":"); if (!w[1].equals("HILL")) return w[1]; } return null; }
    List<Integer> marks(Game g) { List<Integer> out = new ArrayList<>(); String k = kind(g); if (k != null) for (Piece u : g.units(g.active.other())) if (u.hex != null && (k.equals("MARSH") ? g.board.terrain(u.hex) == Board.Terrain.MARSH : u.kind.name().equals(k))) out.add(u.id); return out; }   // JD20 MARSH: the Athenian fleet at a unit in the marshes
    @Override public Decision run(Game g) {
      if (finished || g.phase == Phase.OVER) return null;
      if (hill == null) { hill = new ArrayList<>(); if (dice(g, true) > 0) for (Piece u : g.units(g.active.other())) if (u.hex != null && g.board.terrain(u.hex) == Board.Terrain.HILL) hill.add(u.id); }
      while (i < hill.size()) {
        Piece u = g.piece(hill.get(i++));
        if (u.gone || u.hex == null) continue;
        if (fire(g, u, dice(g, true))) return null;
      }
      if (!chosen && kind(g) != null && !marks(g).isEmpty()) {
        Decision d = g.dec(Kind.SELECT_PIECE, g.active, "prompt.turnFire", Msg.k("kind." + kind(g)));
        d.pieces.addAll(marks(g)); d.canDecline = true;
        return d;
      }
      finished = true;
      if (!g.placeFollowersNext()) g.turnCards();
      return null;
    }
    @Override public boolean accept(Game g, Action a) {
      if (a.type == Action.Type.DECLINE) { chosen = true; return true; }
      if (a.type != Action.Type.SELECT_PIECE || chosen || !marks(g).contains(a.intArg(0))) return false;
      chosen = true; fire(g, g.piece(a.intArg(0)), dice(g, false), "MARSH".equals(kind(g)));
      return true;
    }
    /** n dice of missile fire at u: its symbol hits, flags retreat it (a leader or two supporting pieces ignore one each);
     *  true when a retreat was pushed. */
    static boolean fire(Game g, Piece u, int n) { return fire(g, u, n, false); }
    /** colourOnly (JD20): only the coloured symbols count, flags are ignored. */
    static boolean fire(Game g, Piece u, int n, boolean colourOnly) {
      List<Face> f = g.rollDice(n);
      Roll r = g.showRoll(g.active, Msg.of("roll.turnFire", Msg.p(u)), f, -1);
      int hits = 0, flags = 0;
      for (Face x : f) { if (x == Face.FLAG) { if (!colourOnly) flags++; } else if (x.weight() != null && x.weight() == u.kind.weight) hits++; }
      r.result = Msg.of("result.hits", hits, flags);
      g.log("log.turnFire", Msg.p(u), Msg.dice(f));
      Piece l = g.attachedLeader(u);
      if (hits > 0) { int lost = g.removeBlocks(u, hits, null); if (g.phase == Phase.OVER) return false; if (l != null && lost > 0) Combat.leaderCheck(g, new Combat.Seq(), l, u.gone); }
      if (u.gone || flags == 0) return false;
      int ignore = l != null && !l.gone ? 1 : 0, sup = 0;
      for (Board.Hex h : g.board.neighbours(u.hex)) { Piece v = g.unitAt(h), w = g.leaderAt(h); if ((v != null && v.side == u.side) || (v == null && w != null && w.side == u.side)) sup++; }
      if (sup >= 2) ignore++;
      int take = flags - Math.min(flags, ignore);
      if (take < flags) g.log("log.ignoresFlags", Msg.p(u), flags - take);
      if (take <= 0) return false;
      g.push(new Combat.Retreat(new Combat.Seq(), u.id, take * XRules.retreatHexes(g, u)));
      return true;
    }
  }
  /** The groups of a reserve pool not yet called in (JD68). */
  List<Scenario.Reserve> poolLeft(String pool) {
    List<Scenario.Reserve> out = new ArrayList<>();
    for (Scenario.Reserve r : scenario.reserves) if (pool.equals(r.pool) && !scored.contains("arrive:" + r.group)) for (Piece q : pieces) if (r.group.equals(q.reserve) && q.hex == null && !q.gone) { out.add(r); break; }
    return out;
  }
  /** The vacant hexes of the reserve's list linked to h hold all the group's units. */
  boolean roomFrom(Scenario.Reserve r, Board.Hex h, List<Piece> group) {
    int need = 0; for (Piece q : group) if (!q.isLeader()) need++;
    Set<Board.Hex> free = new HashSet<>(); for (Board.Hex x : r.hexes) if (unitAt(x) == null && leaderAt(x) == null && !board.blocked(x)) free.add(x);
    if (!free.contains(h)) return false;
    Set<Board.Hex> seen = new HashSet<>(); seen.add(h); Deque<Board.Hex> q = new ArrayDeque<>(); q.add(h);
    while (!q.isEmpty()) { Board.Hex x = q.poll(); for (Board.Hex y : board.neighbours(x)) if (free.contains(y) && seen.add(y)) q.add(y); }
    return seen.size() >= need;
  }
  /** Reserve "room" (MM06): enough vacant hexes of its list, linked to each other, for all its units. */
  boolean roomFor(Scenario.Reserve r) {
    int need = 0; for (Piece q : pieces) if (r.group.equals(q.reserve) && q.hex == null && !q.gone && !q.isLeader()) need++;
    Set<Board.Hex> free = new HashSet<>(); for (Board.Hex h : r.hexes) if (unitAt(h) == null && leaderAt(h) == null && !board.blocked(h)) free.add(h);
    Set<Board.Hex> seen = new HashSet<>();
    for (Board.Hex h : free) {
      if (!seen.add(h)) continue;
      int n = 0; Deque<Board.Hex> q = new ArrayDeque<>(); q.add(h);
      while (!q.isEmpty()) { Board.Hex x = q.poll(); n++; for (Board.Hex y : board.neighbours(x)) if (free.contains(y) && seen.add(y)) q.add(y); }
      if (n >= need) return true;
    }
    return false;
  }
  /** GO_TELL:SIDE (MM01 Thermopylae): at the start of each of its turns the side may take off, with no banner, light units
   *  nearer its own baseline than any enemy unit and not next to one. */
  List<Piece> goTell() {
    List<Piece> out = new ArrayList<>();
    if (!option("GO_TELL:" + active)) return out;
    int base = board.baselineRow(active);
    for (Piece u : units(active)) {
      if (u.hex == null || u.kind.weight != Types.Weight.LIGHT || adjacentEnemyUnit(u.hex, active)) continue;
      boolean nearer = true;
      for (Piece e : units(active.other())) if (e.hex != null && Math.abs(e.hex.r - base) <= Math.abs(u.hex.r - base)) nearer = false;
      if (nearer) out.add(u);
    }
    return out;
  }
  /** WALL_TEAR:SIDE=hexes[:win] (MM10 the Syracusan counterwall): a unit of the side ending its turn on one of the hexes
   *  tears its rampart down; with ":win", the side wins once all of them are torn down. */
  void wallTear() {
    for (String o : rules()) if (o.startsWith("WALL_TEAR:" + active + "=")) {
      String[] w = o.substring(o.indexOf('=') + 1).split(":");
      boolean all = true;
      for (String x : w[0].split("/")) {
        Board.Hex h = Board.parse(x); Piece u = unitAt(h);
        if (board.hasRamparts(h) && u != null && u.side == active) { board.removeRamparts(h); log("log.rampartTorn", Msg.p(u), h); }
        if (board.hasRamparts(h)) all = false;
      }
      if (all && w.length > 1 && w[1].equals("win") && phase != Phase.OVER) { winner = active; phase = Phase.OVER; endReason = "objective"; log("log.wallTornWin", active); }
    }
  }
  /** OUTNUMBER_WIN:SIDE=hexes (MM00 Troy and the Greek camp): the side wins when one of its turns ends with more of its
   *  units than the enemy's in those hexes. */
  void outnumberWin() {
    for (String o : rules()) if (o.startsWith("OUTNUMBER_WIN:" + active + "=") && phase != Phase.OVER) {
      int us = 0, them = 0;
      for (String x : o.substring(o.indexOf('=') + 1).split("/")) { Piece u = unitAt(Board.parse(x)); if (u != null) { if (u.side == active) us++; else them++; } }
      if (us > them) { winner = active; phase = Phase.OVER; endReason = "objective"; log("log.outnumberWin", active); }
    }
  }
  /** HILL_BY still to be met by side s (for the bot). */
  boolean hillByPending(Side s) { if (scored.contains("onHill:" + s)) return false; for (String o : rules()) if (o.startsWith("HILL_BY:" + s + "=")) return true; return false; }
  /** Reserve deadline=n (JD88): a reserve available once woken that is not called in by the side's n-th turn after is lost. */
  void reserveDeadline() {
    for (Scenario.Reserve r : scenario.reserves) if (r.deadline > 0 && r.whenWoken && r.side == active && !scored.contains("arrive:" + r.group) && turnsSinceWoken(r.side, r.side) > r.deadline)
      for (Piece p : pieces) if (r.group.equals(p.reserve) && p.hex == null && !p.gone) { p.gone = true; p.reserve = null; log("log.noRoom", Msg.p(p)); }
  }
  /** The hexes a reserve may be placed on: its list, or (nearhill=n) the vacant hexes within n of a hill but not on one. */
  Set<Board.Hex> reserveHexes(Scenario.Reserve r) {
    if (r.nearHill <= 0) return r.hexes;
    Set<Board.Hex> hills = new HashSet<>(), out = new LinkedHashSet<>();
    for (int c = 1; c <= board.cols; c++) for (int rr = 1; rr <= board.rows; rr++) { Board.Hex h = board.hex(c, rr); if (h != null && board.onBoard(h) && board.terrain(h) == Board.Terrain.HILL) hills.add(h); }
    for (int c = 1; c <= board.cols; c++) for (int rr = 1; rr <= board.rows; rr++) {
      Board.Hex h = board.hex(c, rr); if (h == null || !board.onBoard(h) || hills.contains(h)) continue;
      for (Board.Hex x : hills) if (board.distance(h, x) <= r.nearHill) { out.add(h); break; }
    }
    return out;
  }
  /** A dormant force that only its own rule wakes (RELEASE, WAKE_BEHIND): an attack does not. */
  public boolean heldDormant(Side s) {
    if (releaseCards(s) != null) return true;
    for (String o : rules()) if (o.startsWith("WAKE_BEHIND:" + s + "=")) return true;
    return false;
  }
  /** LEADER_MOVED_CARDS:SIDE=Name (JD18 Camillus): at the end of the side's first turn in which that leader moved, it
   *  draws a card more (its hand 1 larger) and the enemy loses a card at random (its hand 1 smaller). */
  void leaderMovedCards() {
    for (String o : rules()) if (o.startsWith("LEADER_MOVED_CARDS:" + active + "=") && !scored.contains("leaderMovedCards:" + active)) {
      String n = o.substring(o.indexOf('=') + 1).replace('_', ' ');
      for (Piece l : pieces) if (l.side == active && l.isLeader() && n.equals(l.name) && !l.gone && l.moved > 0) {
        scored.add("leaderMovedCards:" + active);
        commandGained.merge(active, 1, Integer::sum);
        if (solo != null) solo.levelChanged(this, active, solo.level.get(active) + 1); else hands.get(active).add(drawCard(active));
        log("log.bannerCards", active, 1);
        XRules.discard(this, active.other());
      }
    }
  }
  void wakeEndRoll() {
    for (String o : rules()) if (o.startsWith("WAKE_ROLL:" + active + "=")) {
      Face want = Face.valueOf(o.substring(o.indexOf('=') + 1));
      boolean any = false; for (Piece p : pieces) if (p.side == active && !p.gone && p.dormant) any = true;
      if (!any) return;
      List<Face> f = rollDice(1);
      showRoll(active, Msg.of("roll.wake"), f, -1);
      if (f.get(0) == want) for (Piece p : pieces) if (p.side == active && !p.gone && p.dormant) { p.dormant = false; log("log.roused", Msg.p(p)); }
    }
  }
  /** CAMP_CAPTURE:SIDE (JD43): a unit of that side that ends its turn on a camp hex captures it and is removed from play
   *  (no banner); once every camp hex is captured the side wins. */
  void campCaptures() {
    for (String o : rules()) if ((o.equals("CAMP_END:" + active) || o.startsWith("CAMP_END:" + active + "=")) && !scored.contains("campEnd:" + active))   // JD17: a unit ending its turn on the enemy camp, a banner once
      for (Piece u : units(active)) if (u.hex != null && board.terrain(u.hex) == Board.Terrain.CAMP) {
        scored.add("campEnd:" + active);
        log("log.captures", Msg.p(u), u.hex);
        String[] cw = o.contains("=") ? o.substring(o.indexOf('=') + 1).split(":") : new String[0];
        int n = cw.length > 0 && !cw[0].isEmpty() ? Integer.parseInt(cw[0]) : 1;
        if (cw.length > 1 && cw[1].equals("burn")) { board.setTerrain(u.hex, Board.Terrain.CLEAR); scored.add("raid:" + u.hex); log("log.campRemoved", Msg.p(u), u.hex); }   // JD45: the camp set on fire
        for (int i = 0; i < n && phase != Phase.OVER; i++) gainBanner(active, Msg.of("banner.capture", u.hex));
        break;
      }
    if (phase == Phase.OVER) return;
    if (!option("CAMP_CAPTURE:" + active)) return;
    for (Piece u : new ArrayList<>(units(active))) if (u.hex != null && board.terrain(u.hex) == Board.Terrain.CAMP) {
      Board.Hex h = u.hex;
      if (scored.add("campTaken:" + h)) log("log.campTaken", Msg.p(u), h);
      removeNoBanner(u, "log.campUnitRemoved");
    }
    int all = 0, taken = 0;
    for (Board.Hex h : board.allHexes()) if (board.terrain(h) == Board.Terrain.CAMP) { all++; if (scored.contains("campTaken:" + h)) taken++; }
    if (all > 0 && taken == all && phase != Phase.OVER) { winner = active; phase = Phase.OVER; endReason = "objective"; log("log.campsAllTaken", active); }
  }
  /** The rules run once as a turn ends (the end of a turn may be re-entered after a proc, such as X01's Line rally). */
  void endTurnRules() {
    XRules.campBuildEnd(this);   // JB19: the camp taken
    for (Scenario.Reserve r : scenario.reserves) if (r.whenFort) { for (Piece q : pieces) if (!q.gone && q.hex != null && !q.isLeader()) fortEntry(q.hex); break; }   // JD151: advances and retreats too
    String k = "ended:" + turn;
    if (!scored.add(k)) return;
    scored.removeIf(x -> x.startsWith("ended:") && !x.equals(k));
    burnEngines(); if (phase == Phase.OVER) return;   // BS09
    XRules.missionCheck(this); XRules.missionWin(this, active); XRules.missionWin(this, active.other()); if (phase == Phase.OVER) return;   // X72: the Roman mission
    XRules.recycleSweep(this);   // X72: the eliminated Carthaginian units wait to come back
    campCaptures(); if (phase == Phase.OVER) return;   // JD43
    wakeReach(); hillBy(); if (phase == Phase.OVER) return;   // JD88
    outnumberWin(); if (phase == Phase.OVER) return;   // MM00
    XRules.classWin(this); XRules.escortWin(this); if (phase == Phase.OVER) return;   // MM19
    wallTear(); if (phase == Phase.OVER) return;   // MM10
    for (String o : rules()) if (o.startsWith("DRAW_TIE:") && banners(Side.TOP) == banners(Side.BOTTOM) && Arrays.asList(o.substring(9).split("/")).contains(String.valueOf(banners(Side.TOP)))) { draw = true; phase = Phase.OVER; endReason = "draw"; log("log.drawTie", banners(Side.TOP)); return; }   // JD62, JD20: a turn ends level at these banners
    entrenchTaken();   // TT49
    wakeEndRoll();   // JD42
    if (phase == Phase.OVER) return;
    beachAttrition(); if (phase == Phase.OVER) return;   // TT42
    endHolds();   // TT42
    handGrow();   // JB14
    XRules.bloodyDraw(this); if (phase == Phase.OVER) return;   // X63
    leaderMovedCards();   // JD18
    for (Piece q : pieces) if (q.side == active && q.ordered && q.special != null && option("SAFE_UNTIL_ORDERED:" + active + "=" + q.special)) scored.add("safeOrdered:" + active + ":" + q.special);   // JD45: Hanno's force shows itself
    endUnitRows(); if (phase == Phase.OVER) return;   // JD44
    if (scored.remove("devotioTurn:" + active + ":" + sideTurns(active))) { commandGained.merge(active, 1, Integer::sum); if (solo != null) solo.levelChanged(this, active, solo.level.get(active) + 1); else hands.get(active).add(drawCard(active)); log("log.bannerCards", active, 1); }   // JD19: the Devotio turn ends, a card more
    for (Piece q : pieces) if (q.side == active && q.ordered && q.special != null && option("FOREST_BAR:" + active.other() + "=" + q.special)) scored.add("wasOrdered:" + q.id);   // JD17
    XRules.attackImperative(this);   // X41
    XRules.cavAttackFirst(this);   // JB20
    XRules.campHoldWin(this);   // JB17: Caesar in the Pompeian camp
  }
  /** HAND_GROW:SIDE=n/m (JB14 Hanno's growing army, JB03, JB05): at the end of that side's n-th (and m-th...) turn it draws
   *  an extra Command card, its hand one card larger from then on (the scenario line handgrow: grows it every turn instead). */
  private void handGrow() {
    String k = "HAND_GROW:" + active + "=";
    for (String o : rules()) if (o.startsWith(k)) for (String x : o.substring(k.length()).split("/")) if (Integer.parseInt(x) == sideTurns(active) + 1) {
      commandGained.merge(active, 1, Integer::sum);
      if (solo != null) solo.levelChanged(this, active, solo.level.get(active) + 1); else hands.get(active).add(drawCard(active));   // (solo: the playsheet hand grows)
      log("log.bannerCards", active, 1);
    }
  }
  /** BEACH:SIDE:zone (TT42): no unit retreats onto the zone's hexes; that side's units still on them at the end of its turn
   *  lose 2 blocks (attrition). */
  private String beachZone(Side s) { for (String o : rules()) if (o.startsWith("BEACH:" + s + ":")) return o.substring(7 + s.name().length()); return null; }
  public boolean noRetreatTo(Board.Hex h) {
    if (h == null) return false;
    for (String o : rules()) if (o.startsWith("BEACH:") && scenario.zones.getOrDefault(o.substring(o.indexOf(':', 6) + 1), Collections.emptySet()).contains(h)) return true;
    return false;
  }
  /** TT42: would p, ending its turn on h, suffer the beach attrition? */
  public boolean onBeach(Piece p, Board.Hex h) { String z = beachZone(p.side); return z != null && !p.isLeader() && scenario.zones.getOrDefault(z, Collections.emptySet()).contains(h); }
  private void beachAttrition() {
    String z = beachZone(active); if (z == null) return;
    Set<Board.Hex> beach = scenario.zones.getOrDefault(z, Collections.emptySet());
    for (Piece u : new ArrayList<>(units(active))) if (u.hex != null && beach.contains(u.hex) && phase != Phase.OVER) { log("log.beachAttrition", Msg.p(u)); removeBlocks(u, 2, null); }
  }
  /** END_HOLD:SIDE=hex[@army] (TT42): a unit of that side (and army) ending its turn on the hex gains a banner, once. */
  private void endHolds() {
    for (String o : rules()) {
      if (!o.startsWith("END_HOLD:" + active + "=")) continue;
      String v = o.substring(o.indexOf('=') + 1), army = v.contains("@") ? v.substring(v.indexOf('@') + 1) : null;
      Board.Hex h = Board.parse(v.contains("@") ? v.substring(0, v.indexOf('@')) : v);
      Piece u = unitAt(h);
      if (u == null || u.side != active || (army != null && !army.equals(u.army)) || !scored.add("endHold:" + h)) continue;
      log("log.endHold", Msg.p(u), h);
      gainBanner(active, Msg.of("banner.seize", h));
      if (phase == Phase.OVER) return;
    }
  }
  /** FIXED_FLAGS:SIDE (TT42): that side's fixed units lose a block for each flag instead of retreating. */
  public boolean fixedFlags(Piece d) { return (d.fixed && !d.isLeader() && option("FIXED_FLAGS:" + d.side)) || riverStuck(d); }
  /** RIVER_STUCK (JD45): a unit in a river hex may not retreat (each flag is a hit). */
  public boolean riverStuck(Piece d) { return d != null && !d.isLeader() && d.hex != null && option("RIVER_STUCK") && (board.terrain(d.hex) == Board.Terrain.FORDABLE_RIVER || board.terrain(d.hex) == Board.Terrain.RIVER); }
  /** NO_FIRE_ROW:SIDE=r/r (JD45): that side's units in those rows neither fire nor are fired on. */
  public boolean noFire(Piece p) {
    if (p == null || p.hex == null) return false;
    for (String o : rules()) if (o.startsWith("NO_FIRE_ROW:" + p.side + "=")) for (String r : o.substring(o.indexOf('=') + 1).split("/")) if (Integer.parseInt(r) == p.hex.r) return true;
    return false;
  }
  /** SUPPORT_BAR:SIDE=r (JD45): that side's units in a river hex get no support from its units in row r. */
  public boolean supportBarred(Piece d, Board.Hex from) {
    for (String o : rules()) if (o.startsWith("SUPPORT_BAR:" + d.side + "=") && from.r == Integer.parseInt(o.substring(o.indexOf('=') + 1)) && (board.terrain(d.hex) == Board.Terrain.FORDABLE_RIVER || board.terrain(d.hex) == Board.Terrain.RIVER)) return true;
    return false;
  }
  /** SAFE_UNTIL_ORDERED:SIDE=special (JD45 Hanno's force): those units and leaders may not be attacked until one of them
   *  has been ordered. */
  boolean safeUntilOrdered(Piece p) {
    if (p == null || p.special == null) return false;
    for (String o : rules()) if (o.equals("SAFE_UNTIL_ORDERED:" + p.side + "=" + p.special)) return !scored.contains("safeOrdered:" + p.side + ":" + p.special);
    return false;
  }
  /** END_UNIT_ROWS:SIDE=n:a-b (JD44): from its n-th turn on, a turn of the side that ends without one of its units in
   *  rows a to b gives the enemy a banner. */
  void endUnitRows() {
    for (String o : rules()) if (o.startsWith("END_UNIT_ROWS:" + active + "=")) {
      String[] w = o.substring(o.indexOf('=') + 1).split(":"); String[] r = w[1].split("-");
      if (sideTurns(active) + 1 < Integer.parseInt(w[0])) continue;
      int lo = Integer.parseInt(r[0]), hi = Integer.parseInt(r[1]); boolean ok = false;
      for (Piece u : units(active)) if (u.hex != null && u.hex.r >= lo && u.hex.r <= hi) ok = true;
      if (!ok) { log("log.endUnitRows", active); gainBanner(active.other(), Msg.of("banner.endUnitRows")); }
    }
  }
  /** DECK_END_WIN:SIDE (JD43): that side wins when the last card of the deck is drawn. */
  void deckEnd() {
    for (Side s : Side.values()) if (option("DECK_END_WIN:" + s) && deck.isEmpty() && phase != Phase.OVER) { winner = s; phase = Phase.OVER; endReason = "objective"; log("log.deckEndWin", s); }
  }
  /** CAMP_NO_HORSE (JD42): mounted units other than elephants may not move or close combat into a camp hex (elephants
   *  stop on entering one and make no Momentum Advance into one). */
  public boolean campNoHorse(Piece p, Board.Hex to) {
    return p != null && !p.isLeader() && to != null && p.kind.mounted() && !p.kind.elephant() && board.terrain(to) == Board.Terrain.CAMP && option("CAMP_NO_HORSE");
  }
  /** WALL_FLAG:special (TT10): those units ignore one more flag on a scalable wall hex. */
  public boolean wallFlag(Piece d) {
    if (d == null || d.isLeader()) return false;
    for (String o : rules()) if (o.startsWith("WALL_FLAG:") && d.specialIs(o.substring(10).replace('_', ' '))) return true;
    return false;
  }
  /** LEADER_TARGET:SIDE=name (TT23 Tomyris's archers): that side's bow units firing at a unit the named leader is with
   *  always make the leader casualty check, losses or not. */
  public boolean leaderTargeted(Piece a, Piece led) {
    if (a == null || led == null || led.name == null || a.isLeader() || !(a.kind == Types.Kind.LB || a.kind == Types.Kind.LBC || a.bow)) return false;
    return option("LEADER_TARGET:" + a.side + "=" + led.name.replace(' ', '_'));
  }
  /** LEADER_AURA:name (TT17 Cleandridas): the units of his side next to the named leader (or with him) ignore one flag. */
  public boolean leaderAura(Piece d) {
    if (d == null || d.isLeader() || d.hex == null) return false;
    for (String o : rules()) if (o.startsWith("LEADER_AURA:")) {
      String n = o.substring(12).replace('_', ' ');
      for (Piece l : pieces) if (l.isLeader() && !l.gone && l.hex != null && l.side == d.side && n.equals(l.name == null ? null : l.name.replace('_', ' ')) && (l.hex.equals(d.hex) || board.adjacent(l.hex, d.hex))) return true;
    }
    return false;
  }
  /** BASELINE_FLAG:SIDE=FLANK (TT37): that side's units on their own baseline hexes in that section ignore one flag. */
  public boolean baselineFlag(Piece d) {
    if (d == null || d.isLeader() || d.hex == null || d.hex.r != board.baselineRow(d.side)) return false;
    for (String o : rules()) if (o.startsWith("BASELINE_FLAG:" + d.side + "=") && board.flanks(d.hex, d.side).contains(Board.Flank.valueOf(o.substring(o.indexOf('=') + 1)))) return true;
    return false;
  }
  /** FORCE_FLAG:leader[:special] (TT38 Aristomenes): an enemy unit without a leader attached (and not that special)
   *  must take at least one flag rolled against it by a unit the leader is with. */
  public boolean mustTakeFlag(Piece a, Piece d) {
    if (a == null || d == null || a.isLeader() || d.isLeader() || attachedLeader(d) != null) return false;
    Piece l = attachedLeader(a); if (l == null || l.name == null) return false;
    for (String o : rules()) if (o.startsWith("FORCE_FLAG:")) {
      String[] w = o.substring(11).split(":");
      if (w[0].replace('_', ' ').equals(l.name.replace('_', ' ')) && !(w.length > 1 && d.specialIs(w[1].replace('_', ' ')))) return true;
    }
    return false;
  }
  /** ADVANCE_OMEN:leader=hex (TT38 the Pear Tree of Theoclus): a unit the leader is with, advancing onto that hex or one
   *  of the six round it, first rolls a die: only a leader symbol or a sword lets it advance. True: it halts. */
  boolean omenHalts(Piece a, Board.Hex to) {
    Piece l = attachedLeader(a); if (l == null || l.name == null || to == null) return false;
    for (String o : rules()) if (o.startsWith("ADVANCE_OMEN:")) {
      String[] w = o.substring(13).split("=");
      if (!w[0].replace('_', ' ').equals(l.name.replace('_', ' '))) continue;
      Board.Hex tree = Board.parse(w[1]);
      if (!to.equals(tree) && !board.adjacent(to, tree)) continue;
      List<Face> f = rollDice(1);
      showRoll(a.side, Msg.of("roll.omen", Msg.p(l)), f, a.id);
      boolean go = f.get(0) == Face.LEADER || f.get(0) == Face.SWORD;
      log(go ? "log.omenPassed" : "log.omenHalts", Msg.p(a), Msg.dice(f));
      return !go;
    }
    return false;
  }
  /** ENTRENCH_LOSS:SIDE (TT49 the hilltop entrenchments): the side's rampart hexes, as a group of adjacent ones, are
   *  removed for the rest of the game when one of its units moves forward out of one, or when an enemy unit stands on
   *  one at the end of the enemy's turn. */
  void entrenchLeft(Piece p, Board.Hex from, Board.Hex to) {
    if (p == null || p.isLeader() || from == null || to == null || !option("ENTRENCH_LOSS:" + p.side) || !board.hasRamparts(from)) return;
    boolean forward = p.side == Side.BOTTOM ? to.r < from.r : to.r > from.r;
    if (forward) removeEntrenchment(from, p);
  }
  private void removeEntrenchment(Board.Hex h, Piece by) {
    Deque<Board.Hex> q = new ArrayDeque<>(); Set<Board.Hex> seen = new HashSet<>(); q.add(h); seen.add(h);
    while (!q.isEmpty()) { Board.Hex x = q.poll(); for (Board.Hex n : board.neighbours(x)) if (board.hasRamparts(n) && seen.add(n)) q.add(n); }
    for (Board.Hex x : seen) board.removeRamparts(x);
    log("log.entrenchRemoved", Msg.p(by), h);
  }
  void entrenchTaken() {
    for (Side s : Side.values()) if (s != active && option("ENTRENCH_LOSS:" + s))
      for (Piece u : new ArrayList<>(units(active))) if (u.hex != null && board.hasRamparts(u.hex)) removeEntrenchment(u.hex, u);
  }
  /** GATE_TRAP:SIDE=hex (TT30 Olynthus): once an enemy unit stands on that side's open gate, all its mounted units are
   *  eliminated (banners for the enemy). */
  void gateTrap(Piece p) {
    if (p == null || p.isLeader() || p.hex == null || phase == Phase.OVER) return;
    for (String o : rules()) if (o.startsWith("GATE_TRAP:" + p.side.other() + "=") && p.hex.equals(Board.parse(o.substring(o.indexOf('=') + 1))) && scored.add("gatetrap:" + p.side.other())) {
      log("log.gateTrap", Msg.p(p), p.hex);
      for (Piece u : new ArrayList<>(units(p.side.other()))) if (u.kind.mounted() && phase != Phase.OVER) removeBlocks(u, u.blocks, null);
    }
  }
  /** DEFECT_ROLL:SIDE=n:leader[:newleader] (TT03 the Curian Nobles): from that side's nth turn, before its card, it rolls
   *  a die (2 dice when the enemy leader named is not with the unit) for each enemy unit marked defect=SIDE/ROLL/art; a
   *  leader symbol brings the unit over (with that art). The named leader, if with it, is removed and counts as a banner;
   *  the new leader (off board) is set with the unit. */
  void defectRoll() {
    if (phase == Phase.OVER) return;
    for (String o : rules()) if (o.startsWith("DEFECT_ROLL:" + active + "=")) {
      String[] w = o.substring(o.indexOf('=') + 1).split(":");
      if (sideTurns(active) + 1 < Integer.parseInt(w[0])) return;
      for (Piece p : new ArrayList<>(pieces)) {
        if (p.gone || p.hex == null || p.defect == null || p.side == active) continue;
        String[] d = p.defect.split("/");
        if (d.length < 2 || !d[1].equals("ROLL") || Side.valueOf(d[0]) != active) continue;
        Piece led = attachedLeader(p);
        boolean with = led != null && led.name != null && led.name.replace('_', ' ').equals(w[1].replace('_', ' '));
        List<Face> f = rollDice(with ? 1 : 2);
        showRoll(active, Msg.of("roll.defect", Msg.p(p)), f, p.id);
        if (!f.contains(Face.LEADER)) { log("log.defectHolds", Msg.p(p), Msg.dice(f)); continue; }
        Piece n = new Piece(nextPieceId(), active, p.kind, null, d.length > 2 ? d[2] : p.art, p.hex);
        n.blocks = p.blocks; n.startBlocks = p.startBlocks; n.turnHex = p.hex; n.special = p.special;
        p.gone = true; p.hex = null; pieces.add(n);
        log("log.goesOver", Msg.p(n), active);
        if (led != null) {
          if (with) { led.gone = true; led.hex = null; log("log.defectLeaderLost", Msg.p(led)); gainBanner(active, Msg.of("banner.piece", Msg.p(led))); }
          else push(new Combat.LeaderEvade(led.id));
        }
        if (w.length > 2) for (Piece l : pieces) if (l.isLeader() && l.side == active && !l.gone && l.hex == null && l.name != null && l.name.replace('_', ' ').equals(w[2].replace('_', ' '))) { l.hex = n.hex; l.reserve = null; log("log.defectLeaderJoins", Msg.p(l), Msg.p(n)); break; }
        if (phase == Phase.OVER) return;
      }
    }
  }
  /** DEFECT_NEAR:Leader=special:art (JD29 Craterus): once a game, when that leader ends a move within 2 hexes of the
   *  enemy unit so named and in its line of sight, a die is rolled; a leader symbol brings the unit over (that art) and it
   *  is ordered at once. */
  void defectNear(Piece l) {
    if (l == null || l.name == null || l.hex == null || phase == Phase.OVER) return;
    for (String o : rules()) if (o.startsWith("DEFECT_NEAR:" + l.name.replace(' ', '_') + "=") && !scored.contains("defectNear:" + l.side)) {
      String[] w = o.substring(o.indexOf('=') + 1).split(":");
      for (Piece p : new ArrayList<>(pieces)) {
        if (p.gone || p.hex == null || p.side == l.side || p.isLeader() || !p.specialIs(w[0].replace('_', ' '))) continue;
        if (Board.distance(l.hex, p.hex) > 2 || (Board.distance(l.hex, p.hex) > 1 && !Combat.los(this, l.hex, p.hex))) continue;
        scored.add("defectNear:" + l.side);
        List<Face> f = rollDice(1);
        showRoll(l.side, Msg.of("roll.defect", Msg.p(p)), f, p.id);
        if (!f.contains(Face.LEADER)) { log("log.defectHolds", Msg.p(p), Msg.dice(f)); return; }
        Piece led = attachedLeader(p);
        Piece n = new Piece(nextPieceId(), l.side, p.kind, null, w.length > 1 ? w[1] : p.art, p.hex);
        n.blocks = p.blocks; n.startBlocks = p.startBlocks; n.turnHex = p.hex; n.special = p.special;
        p.gone = true; p.hex = null; pieces.add(n);
        log("log.goesOver", Msg.p(n), l.side);
        if (l.side == active) n.ordered = true;   // ordered at once
        if (led != null) push(new Combat.LeaderEvade(led.id));
        return;
      }
    }
  }
  /** DESERT_AT:SIDE=special:hexes|CAMP:art (MM02 the Ionians): when a unit of the side stops on or advances onto one of the
   *  hexes (CAMP: a camp hex or one next to it), every enemy unit so named comes over at full strength (that art) and is ordered at once. */
  void desertNear(Piece u) {
    if (u == null || u.isLeader() || u.hex == null || phase == Phase.OVER) return;
    for (String o : rules()) if (o.startsWith("DESERT_AT:" + u.side + "=") && !scored.contains("deserted:" + o)) {
      String[] w = o.substring(o.indexOf('=') + 1).split(":");
      boolean in = false;
      if (w[1].equals("CAMP")) { if (board.terrain(u.hex) == Board.Terrain.CAMP) in = true; for (Board.Hex h : board.neighbours(u.hex)) if (board.terrain(h) == Board.Terrain.CAMP) in = true; }   // the camp or a hex next to it
      else for (String x : w[1].split("/")) if (Board.parse(x).equals(u.hex)) in = true;
      if (!in) continue;
      scored.add("deserted:" + o);
      for (Piece p : new ArrayList<>(pieces)) {
        if (p.gone || p.hex == null || p.side == u.side || p.isLeader() || !p.specialIs(w[0].replace('_', ' '))) continue;
        Piece led = attachedLeader(p);
        Piece n = new Piece(nextPieceId(), u.side, p.kind, null, w.length > 2 ? w[2] : p.art, p.hex);
        n.blocks = n.startBlocks = p.startBlocks; n.turnHex = p.hex;
        p.gone = true; p.hex = null; pieces.add(n);
        log("log.goesOver", Msg.p(n), u.side);
        if (u.side == active) n.ordered = true;
        if (led != null) push(new Combat.LeaderEvade(led.id));
      }
    }
  }
  /** GROVE_FIRE:SIDE:zone (TT12 the Sacred Grove of Argos): at the start of a turn of that side with one of its units next
   *  to the zone (it stayed there since its last turn), the grove is fired. From then on a unit in the grove loses a block
   *  at the start of each of its side's turns, and one for each grove hex it moves, retreats or evades into or through;
   *  the enemy's turn straight after the firing is free of losses (the units may get out). */
  private String groveZone() { for (String o : rules()) if (o.startsWith("GROVE_FIRE:")) return o.split(":")[2]; return null; }
  private boolean inGrove(Board.Hex h) { String z = groveZone(); return z != null && h != null && scenario.zones.getOrDefault(z, Collections.emptySet()).contains(h); }
  private int groveFired() { for (String x : scored) if (x.startsWith("groveFired:")) return Integer.parseInt(x.substring(11)); return -1; }
  private boolean groveBurning() { int f = groveFired(); return f >= 0 && turn != f + 1; }
  void groveFire() {
    String z = groveZone(); if (z == null || phase == Phase.OVER) return;
    if (groveFired() < 0) {
      Side s = null; for (String o : rules()) if (o.startsWith("GROVE_FIRE:")) s = Side.valueOf(o.split(":")[1]);
      if (s != active) return;
      for (Piece u : units(active)) if (u.hex != null && !inGrove(u.hex)) for (Board.Hex n : board.neighbours(u.hex)) if (inGrove(n)) { scored.add("groveFired:" + turn); log("log.groveFired", Msg.p(u)); return; }
      return;
    }
    if (!groveBurning() || turn == groveFired()) return;
    for (Piece u : new ArrayList<>(units(active))) if (inGrove(u.hex) && phase != Phase.OVER) { log("log.groveBurns", Msg.p(u)); removeBlocks(u, 1, null); }
  }
  void groveMove(Piece p, Board.Hex from, Board.Hex to, int n) {
    if (p.isLeader() || !groveBurning() || to == null) return;
    int k = (inGrove(to) ? 1 : 0) + (n >= 2 && inGrove(from) ? n - 1 : 0);
    if (k > 0 && phase != Phase.OVER) { log("log.groveBurns", Msg.p(p)); removeBlocks(p, Math.min(k, p.blocks), null); }
  }
  /** A unit stepping into h now loses a block to the burning grove (TT12); nothing changes. */
  boolean groveHazard(Piece u, Board.Hex h) { return u != null && !u.isLeader() && !u.gone && groveBurning() && inGrove(h) && phase != Phase.OVER; }
  boolean groveBurns(Piece u, Board.Hex h) {
    if (u == null || u.isLeader() || u.gone || !groveBurning() || !inGrove(h) || phase == Phase.OVER) return false;
    log("log.groveBurns", Msg.p(u)); removeBlocks(u, 1, null); return true;
  }
  /** LEADER_FULL:Leader=special (JD108): while that leader is with the special unit, it keeps its full-strength bonus. */
  public boolean leaderFull(Piece u) {
    if (u.isLeader()) return false;
    Piece l = attachedLeader(u);
    if (l == null || l.side != u.side || l.name == null) return false;
    for (String o : rules()) if (o.startsWith("LEADER_FULL:") && o.indexOf('=') > 0 && l.name.replace('_', ' ').contains(o.substring(12, o.indexOf('=')).replace('_', ' ')) && u.specialIs(o.substring(o.indexOf('=') + 1).replace('_', ' '))) return true;
    return false;
  }
  /** A hex that calls for the marsh casualty check on entry: a marsh, or with RIVER_CHECK (JD109) a fordable river. */
  public boolean wetHex(Board.Hex h) { Board.Terrain t = board.terrain(h); if (option("MIRE") || XRules.swamp(this, h)) return false; return t == Board.Terrain.MARSH || (t == Board.Terrain.FORDABLE_RIVER && option("RIVER_CHECK")); }
  /** PRE_CHECK:SIDE=KIND:n:FACE (JD109 the burning ox carts): before play each unit of that kind rolls n dice and loses a
   *  block for each FACE (LIGHT, MEDIUM, HEAVY, LEADER, FLAG or SWORD). */
  void preCheck() {
    for (String o : rules()) if (o.startsWith("PRE_CHECK:")) {
      Side s = Side.valueOf(o.substring(10, o.indexOf('=')));
      String[] w = o.substring(o.indexOf('=') + 1).split(":");
      Types.Kind k = Types.Kind.valueOf(w[0]); int n = Integer.parseInt(w[1]); String face = w[2];
      for (Piece u : new ArrayList<>(units(s))) {
        if (u.kind != k || u.hex == null || u.gone || phase == Phase.OVER) continue;
        List<Face> f = rollDice(n);
        Roll r = showRoll(s.other(), Msg.of("roll.preCheck", Msg.p(u)), f, u.id);
        int hits = 0; for (Face x : f) if (x.name().equals(face)) hits++;
        r.result = Msg.of("result.hits", hits, 0);
        log("log.preCheck", Msg.p(u), Msg.dice(f), hits);
        if (hits > 0) removeBlocks(u, Math.min(hits, u.blocks), null);
      }
    }
  }
  /** ORDER_CARDS:SIDE=special:CARD/CARD:n[:Leader] (JD121 Harpagus' defectors): until first ordered, that side's special
   *  units (and the named leader) are ordered only by those cards, and not in the side's first n turns. */
  public boolean orderCardBars(Piece p) {
    for (String o : rules()) if (o.startsWith("ORDER_CARDS:" + p.side + "=")) {
      String[] w = o.substring(o.indexOf('=') + 1).split(":");
      boolean mine = p.isLeader() ? w.length > 3 && p.name != null && p.name.replace('_', ' ').equals(w[3].replace('_', ' ')) : p.specialIs(w[0].replace('_', ' '));
      if (!mine || scored.contains("joined:" + p.side + ":" + w[0])) continue;
      if (sideTurns(p.side) < Integer.parseInt(w[2]) || effective == null || !Arrays.asList(w[1].split("/")).contains(effective.name())) return true;
    }
    return false;
  }
  /** ORDER_CARDS: once one of them is ordered, the group has joined (marked when the orders are given). */
  void orderCardsJoined(List<Piece> ordered) {
    for (String o : rules()) if (o.startsWith("ORDER_CARDS:" + active + "=")) {
      String[] w = o.substring(o.indexOf('=') + 1).split(":");
      for (Piece p : ordered) if (!p.isLeader() && p.specialIs(w[0].replace('_', ' ')) && scored.add("joined:" + active + ":" + w[0])) { log("log.joined", active, w[0].replace('_', ' ')); break; }
    }
  }
  /** DOSITHEUS:special=Leader (JD127): once, when that special unit close-combats an enemy unit with the named leader
   *  attached, the leader then makes a 1-die casualty check (a helmet), besides any other; if he and the unit are still
   *  there, the attacker loses a block before Battle Back. Null when not that attack. */
  public Piece dositheusTarget(Piece a, Piece d) {
    if (a.isLeader() || a.special == null || d == null || d.isLeader() || scored.contains("dositheus")) return null;
    for (String o : rules()) if (o.startsWith("DOSITHEUS:") && o.indexOf('=') > 0 && a.specialIs(o.substring(10, o.indexOf('=')).replace('_', ' '))) {
      Piece l = attachedLeader(d);
      if (l != null && l.side == d.side && l.name != null && l.name.replace('_', ' ').contains(o.substring(o.indexOf('=') + 1).replace('_', ' '))) return l;
    }
    return null;
  }
  /** The Dositheus check after the attack; false when the attacker is gone (no Battle Back). */
  boolean dositheus(Piece a, Piece d, Piece l, Board.Hex target) {
    scored.add("dositheus");
    if (!l.gone) {
      List<Face> f = rollDice(1);
      Roll r = showRoll(a.side, Msg.of("roll.dositheus", Msg.p(l)), f, l.id);
      log("log.dositheus", Msg.p(a), Msg.p(l), Msg.dice(f));
      if (f.get(0) == Face.LEADER) { r.result = Msg.of("result.leaderHit"); eliminate(l, null); } else r.result = Msg.of("result.leaderMissed");
    }
    if (phase == Phase.OVER) return false;
    if (!l.gone && !d.gone && target.equals(d.hex) && target.equals(l.hex) && !a.gone) {
      log("log.dositheusLoss", Msg.p(a));
      removeBlocks(a, 1, null);
    }
    return !a.gone;
  }
  /** TURN_FIGHT:SIDE=Leader (JD149 Viriathus): once, at the start of a turn behind on banners with the leader in play,
   *  the side may Turn and Fight: it takes a random card from the enemy's hand (its Command one more, the enemy's one
   *  less), and its ordered units battle with a die more that turn. Until then the enemy's pieces that began on a camp
   *  hex may not move. */
  public boolean turnFightOpen() {
    if (scored.contains("turnFight") || phase == Phase.OVER) return false;
    for (String o : rules()) if (o.startsWith("TURN_FIGHT:" + active + "=")) {
      if (banners(active) >= banners(active.other())) return false;
      String n = o.substring(o.indexOf('=') + 1).replace('_', ' ');
      for (Piece l : pieces) if (l.isLeader() && !l.gone && l.side == active && l.name != null && l.name.replace('_', ' ').equals(n)) return true;
    }
    return false;
  }
  void turnFight() {
    scored.add("turnFight"); scored.add("turnFightTurn:" + turn);
    Side e = active.other(); List<Card> h = hands.get(e);
    commandGained.merge(active, 1, Integer::sum); commandLost.merge(e, 1, Integer::sum);
    if (!h.isEmpty()) { Card c = h.remove(rand(h.size())); hands.get(active).add(c); if (hh != null) hh.handedOver(c, e, active); }   // hidden hands: the card is shown to both (end: it left its hand), as the taker sees it and the loser knows it
    log("log.turnFight", active, e);
  }
  public boolean turnFightDie(Piece a) { return !a.isLeader() && a.side == active && a.ordered && scored.contains("turnFightTurn:" + turn); }
  void turnFightStart() {
    for (String o : rules()) if (o.startsWith("TURN_FIGHT:")) {
      Side s = Side.valueOf(o.substring(11, o.indexOf('=')));
      for (Piece p : pieces) if (p.side != s && !p.gone && p.hex != null && board.terrain(p.hex) == Board.Terrain.CAMP) scored.add("campHeld:" + p.id);
    }
  }
  public boolean turnFightHeld(Piece p) { return scored.contains("campHeld:" + p.id) && !scored.contains("turnFight"); }
  /** TURNCOATS:SIDE=special:CARDS:n:old>new (JD91 Stesenor): that side's pieces of that special stand apart, ordered by
   *  neither side and attacked by neither, until it tries to order one with one of the cards (a Leadership card if CARDS
   *  names LEADERSHIP) from its n-th turn: a die; a coloured symbol or a helmet, they join and the card orders them only;
   *  a flag, not this turn (the card orders others as usual); swords, they stay with the enemy for good (art old>new) and
   *  the card is lost. */
  String[] turncoatRule() { for (String o : rules()) if (o.startsWith("TURNCOATS:")) return o.substring(10).split("[=:]"); return null; }
  public boolean turncoat(Piece p) {
    String[] w = turncoatRule();
    return w != null && p != null && !p.gone && p.special != null && p.specialIs(w[1].replace('_', ' ')) && !scored.contains("turncoats:done");
  }
  public boolean turncoatTry(Piece p) {
    String[] w = turncoatRule();
    if (!turncoat(p) || p.side != active || p.isLeader() || Side.valueOf(w[0]) != active || effective == null) return false;
    if (sideTurns(active) + 1 < Integer.parseInt(w[3]) || scored.contains("turncoatTry:" + turn)) return false;
    for (String c : w[2].split("/")) if (c.equals(effective.name()) || (c.equals("LEADERSHIP") && effective.group == Card.Group.LEADERSHIP)) return true;
    return false;
  }
  /** The roll on an attempt; true when the turncoats are then ordered (the card's orders end). */
  boolean turncoatRoll(Piece p) {
    String[] w = turncoatRule();
    List<Face> f = rollDice(1);
    Roll r = showRoll(active, Msg.of("roll.turncoats"), f, p.id);
    Face x = f.get(0);
    List<Piece> group = new ArrayList<>(); for (Piece q : pieces) if (turncoat(q)) group.add(q);
    if (x == Face.FLAG) { r.result = Msg.of("result.turncoatsWait"); scored.add("turncoatTry:" + turn); log("log.turncoatsWait"); return false; }
    scored.add("turncoats:done");
    for (Piece q : pieces) if (q.side == active) { q.ordered = false; q.detached = false; }
    if (x == Face.SWORD) {
      r.result = Msg.of("result.turncoatsStay");
      String[] art = w.length > 4 ? w[4].split(">") : null;
      for (Piece q : group) {
        Piece n = new Piece(nextPieceId(), active.other(), q.kind, q.name, art != null && q.art != null ? q.art.replace(art[0], art[1]) : q.art, q.hex);
        n.blocks = q.blocks; n.startBlocks = q.startBlocks; n.turnHex = q.hex;
        q.gone = true; q.hex = null; pieces.add(n);
      }
      log("log.turncoatsStay", active.other());
      noOrdersPossible();
      return true;
    }
    r.result = Msg.of("result.turncoatsJoin");
    log("log.turncoatsJoin", active);
    for (Piece q : group) if (!q.isLeader() && q.hex != null) q.ordered = true;
    Orders.done(this);
    return true;
  }
  /** FIRST_CHOICE:SIDE=CARD:KIND (JD31 Alcetas): the side due to move first chooses: take that card into its starting hand
   *  (for a random one of its own), play it in its first turn and battle with its unit(s) of that kind; or concede the
   *  first move to the enemy. */
  String[] firstChoice() { for (String o : rules()) if (o.startsWith("FIRST_CHOICE:")) return o.substring(13).split("[=:]"); return null; }
  boolean firstChoiceOpen() { String[] fc = firstChoice(); return fc != null && Side.valueOf(fc[0]) == active && turn == 1 && sideTurns(active) == 0 && !scored.contains("firstChoice"); }
  void firstChoose(boolean charge) {
    String[] fc = firstChoice(); scored.add("firstChoice");
    if (charge) {
      Card c = Card.valueOf(fc[1]); List<Card> h = hands.get(active);
      if (hh != null && !h.contains(c)) {   // hidden hands (HiddenHands.DAYS): the card from the deck shown as the rule's choice deal,
        // and a random card of the hand back into the deck unseen (a card held already was shown by its player's computer)
        if (!h.isEmpty()) { Card out = h.remove(rand(h.size())); if (!out.isHidden()) throw new IllegalStateException("hidden hands: a shown card put back"); hh.putBack(out); deck.add(c); }   // (the opening hand: every card face down)
        String was = hh.dealKind; hh.dealKind = ccue.engine.Hands.choiceEnding(0);
        try { h.add(draw(active, 1)); } finally { hh.dealKind = was; }
        scored.add("firstCharge");
        log("log.firstCharge", active, c);
        turnCards();
        return;
      }
      if (!h.contains(c)) {
        if (!deck.remove(c)) discard.remove(c);
        if (!h.isEmpty()) deck.add(rand(deck.size() + 1), h.remove(rand(h.size())));
        h.add(c);
      }
      scored.add("firstCharge");
      log("log.firstCharge", active, c);
      turnCards();
      return;
    }
    log("log.firstConceded", active, active.other());
    if (fc.length > 3) {   // JD31: Alcetas and his horse set up behind instead
      Board.Hex to = Board.parse(fc[3]);
      for (Piece u : units(active)) if (u.hex != null && u.kind.name().equals(fc[2]) && unitAt(to) == null) { Piece l = attachedLeader(u); u.hex = to; u.turnHex = to; if (l != null) { l.hex = to; l.turnHex = to; } log("log.setUp", Msg.p(u), to); break; }
    }
    active = active.other();
    turnStart();
  }
  /** FIRST_CHOICE: the charging kind is ordered by the card and must battle. */
  void firstChargeOrders() {
    String[] fc = firstChoice();
    if (fc == null || !scored.contains("firstCharge") || Side.valueOf(fc[0]) != active || sideTurns(active) != 0) return;
    for (Piece u : units(active)) if (u.hex != null && u.kind.name().equals(fc[2])) { if (!u.ordered && Orders.canAdd(this, u)) u.ordered = true; if (u.ordered) u.mustBattle = true; }
  }
  /** The secret entry hex picked for a reserve (JD22), or null. */
  String secretEntry(Scenario.Reserve r) { return scored.contains("entryChosen:" + r.group) ? "" : null; }
  /** NO_DRAW:SIDE=a/b (JD85): that side draws no card at the end of its a-th and b-th turns. */
  boolean noDrawTurn() {
    for (String o : rules()) if (o.startsWith("NO_DRAW:" + active + "=") && Arrays.asList(o.substring(o.indexOf('=') + 1).split("/")).contains(String.valueOf(sideTurns(active) + 1))) return true;
    return false;
  }
  /** NO_BANNER_WIN:SIDE (JD42, JD43): that side wins only by its objective, never on banners. */
  public boolean bannerWin(Side s) { return !option("NO_BANNER_WIN:" + s); }
  /** AC09 Caudine Forks (option HILLS_CUT:zone): a hill is out of reach from the zone (the floor of the pass): no unit
   *  or leader steps onto it from there (moving, retreating or evading) and none battles up into it, in Close Combat or
   *  by ranged fire (Mark, 22 Nov 2026: "no battling uphill" covers both). */
  /** CLIFFS (JD57): the rampart sides are cliffs, with no movement, close combat, advance or retreat across them (fire
   *  crosses them, and they give no cover). */
  public boolean cliff(Board.Hex a, Board.Hex b) { return a != null && b != null && option("CLIFFS") && (board.rampartsBetween(a, b) || board.rampartsBetween(b, a)); }
  public boolean hillCut(Board.Hex hill, Board.Hex from) {
    if (cliff(hill, from)) return true;
    if (hill == null || from == null || board.terrain(hill) != Board.Terrain.HILL) return false;
    for (String o : rules()) if (o.startsWith("HILLS_CUT:") && scenario.zones.getOrDefault(o.substring(10), Collections.emptySet()).contains(from)) return true;
    return false;
  }
  /** AC09 (option FLEE_SIDEWAYS:side): that side's units retreat and evade toward a side edge, not their own: on the left
   *  flank (seen from the side's own edge) to the left, on the right flank to the right, in the centre either way (kept
   *  for the whole retreat). -1: toward column 1, 1: toward the last column, 0: either, null: the rule is not on. */
  public Integer flee(Piece u, Board.Hex h) {
    if (u == null || !option("FLEE_SIDEWAYS:" + u.side) || h == null) return null;
    Board.Hex at = u.retreatFrom != null ? u.retreatFrom : h;
    int[] lines = board.sectionLines();
    int dir = at.x() < lines[0] ? -1 : at.x() > lines[1] ? 1 : 0;   // the dotted-line hexes are in the centre too: a free choice
    if (dir == 0 && u.retreatFrom != null && h.x() != at.x()) dir = Integer.signum(h.x() - at.x());   // the way it went
    return dir;
  }
  /** AC09: a unit fleeing sideways from a hex at that side edge of the battlefield leaves it (it is lost). */
  public boolean fleesOff(Piece u) {
    Integer dir = flee(u, u.hex);
    if (dir == null || dir == 0) return false;
    for (Board.Hex n : board.neighbours(u.hex)) if (Integer.signum(n.x() - u.hex.x()) == dir) return false;
    return true;
  }
  /** BR05 Motya (option VICTORY_CAPTURE:side): the side wins on banners only once one of them is from a capture. */
  boolean captureNeeded(Side s) { return !option("VICTORY_CAPTURE:" + s) || scored.contains("captured:" + s); }
  /** 407 Medway (option LIGHT_FORD): the river is fordable by light foot units only; other units and leaders treat it as
   *  impassable for movement and in retreat. */
  public boolean fordBars(Piece p, Board.Hex h) {
    if (option("LIGHT_FORD_MOUNTED")) return h != null && board.terrain(h) == Board.Terrain.FORDABLE_RIVER && scenario.terrain.get(h) == Board.Terrain.RIVER && p.kind != null && !p.kind.lightFoot() && !p.kind.mounted();   // KR02: light foot and mounted ford the Chelmer
    return option("LIGHT_FORD") && h != null && board.terrain(h) == Board.Terrain.FORDABLE_RIVER && scenario.terrain.get(h) == Board.Terrain.RIVER && (p.kind == null || !p.kind.lightFoot());
  }
  /** A Scalable City Wall hex. */
  public boolean entrenched(Board.Hex h) { return h != null && board.terrain(h) == Board.Terrain.BROKEN && option("ENTRENCH"); }
  public boolean wall(Board.Hex h) { return h != null && scenario.scalable.contains(h) && !breaches.contains(h) && !scored.contains("razed:" + h); }
  /** A scalable wall with the old climbing rules (not a siege, whose walls are moved along as clear hexes: GC04 6.3, 6.6). */
  public boolean climbWall(Board.Hex h) { return wall(h) && scenario.siegeSide == null; }
  /** Siege state (GC04): wall damage from the rams, the breaches made, and where the siege towers stand. */
  final Map<Board.Hex, Integer> wallDamage = new HashMap<>();
  final Set<Board.Hex> breaches = new LinkedHashSet<>();
  final List<Board.Hex> towers = new ArrayList<>();
  public boolean breach(Board.Hex h) { return h != null && breaches.contains(h); }
  public boolean tower(Board.Hex h) { return h != null && towers.contains(h); }
  public int wallDamage(Board.Hex h) { return wallDamage.getOrDefault(h, 0); }
  public boolean canTestudo(Piece p) { return Siege.canTestudo(this, p); }
  /** JB17: this ordered legionary may knock down the rampart it stands on instead of moving. */
  public boolean canKnockRampart(Piece p) { return XRules.canKnockRampart(this, p); }
  public boolean canDig(Piece p) { return XRules.canDig(this, p) || XRules.canDigRampart(this, p); }
  /** X68: works dug in this game and not taken (drawn as a camp). */
  public boolean dug(Board.Hex h) { return scored.contains("dug:" + h) && !captured(h); }
  /** Helmet hits a unit may count with a leader's support (X series: option HELMET_CAP:side=n, BOTH for both sides;
   *  HELMET_CAP_LEADER:name=n raises it when that leader is attached or next to the unit). 99 when no limit. */
  public int helmetCap(Piece a) {
    int cap = 99;
    for (String o : rules()) if (o.startsWith("HELMET_CAP:" + a.side + "=") || o.startsWith("HELMET_CAP:BOTH=")) cap = Math.min(cap, Integer.parseInt(o.substring(o.indexOf('=') + 1)));
    if (cap == 99 || a.hex == null) return cap;
    List<Piece> support = new ArrayList<>();   // the leaders giving the support: the attached one, else those next to it
    Piece l = attachedLeader(a);
    if (l != null) support.add(l);
    else for (Board.Hex h : board.neighbours(a.hex)) { Piece q = leaderAt(h); if (q != null && q.side == a.side) support.add(q); }
    if (support.isEmpty()) return 99;   // a unit hitting on helmets without a leader (the Sacred Band): no limit
    for (String o : rules()) if (o.startsWith("HELMET_CAP_LEADER:")) {
      String name = o.substring(18, o.indexOf('=')), v = o.substring(o.indexOf('=') + 1);
      boolean attachedOnly = v.endsWith(":attached"); int n = Integer.parseInt(attachedOnly ? v.substring(0, v.length() - 9) : v);   // X10: =2:attached, only in the same hex
      for (Piece q : support) if (name.equals(q.name) && (!attachedOnly || q == l)) cap = Math.max(cap, n);
    }
    return cap;
  }
  /** Scenario rule switches that change units (option: lines): MARIUS:side, IMPERIAL:side, JULIAN:side, HOPLITE. */
  private void applyScenarioRules() {
    for (Piece p : pieces) {
      if (p.isLeader()) continue;
      boolean legion = p.kind == Types.Kind.HI || p.kind == Types.Kind.MI;
      boolean julianKind = true; for (String o : rules()) if (o.startsWith("JULIAN_KIND:" + p.side + "=")) julianKind = o.substring(o.indexOf('=') + 1).equals(p.kind.name());   // JD133, JD134: the heavy legions only
      if (legion && (option("MARIUS:" + p.side) || option("IMPERIAL:" + p.side) || (option("JULIAN:" + p.side) && julianKind))) p.pilum = true;
      if (p.specialIs("Legio X")) p.pilum = true;   // the Tenth Legion: heavy infantry with pilum and sword (Expansion 2)
      if (legion && option("JULIAN:" + p.side) && julianKind) p.julian = true;
      if (legion && option("LEGION_MOVE2:" + p.side)) p.julian = true;   // EPIC02/04 optional rule: move 1 and battle, or 2 and no battle; no pilum
      if (p.kind == Types.Kind.MI && option("HOPLITE") && p.art.contains("hop")) p.hoplite = true;
    }
  }
  /** Scenario leader rules (option LEADER_DIE:name): +1 Close Combat die, added after terrain maximums, for a unit
   *  the named leader is attached to (Julius Caesar Rule, Alexander). */
  public boolean leaderDie(Piece u) {
    Piece l = attachedLeader(u); if (l == null || l.name == null) return false;
    for (String o : rules()) if (o.startsWith("LEADER_DIE:")) {
      String[] w = o.substring(11).split("=", 2);   // JB17: LEADER_DIE:name=KINDS, only for a unit of those kinds (Labienus' horse)
      if (l.name.contains(w[0].replace('_', ' ')) && (w.length < 2 || Arrays.asList(w[1].split("/")).contains(u.kind.name()))) return true;
    }
    return false;
  }
  /** Scenario veterans (option VETERANS:leader; units special=Veterans; MF14 Coronea, Xenophon's Ten Thousand): a veteran
   *  unit in the named leader's hex or a hex adjacent to it battles with one additional die in Close Combat. */
  public boolean veteranDie(Piece u) {
    if (u.isLeader() || !u.specialIs("Veterans") || u.hex == null) return false;
    for (String o : rules()) if (o.startsWith("VETERANS:")) {
      String name = o.substring(9).replace('_', ' ');
      for (Piece l : pieces) if (l.isLeader() && !l.gone && l.hex != null && l.side == u.side && l.name != null && l.name.contains(name)
        && (l.hex.equals(u.hex) || board.adjacent(l.hex, u.hex))) return true;
    }
    return false;
  }
  /** Poor leadership (option POOR_LEADERS:name,name...; MF17 Granicus, the Persian satraps): the named leaders count
   *  leader symbols only for the unit they are attached to, not adjacent units, and a Leadership card issued to one
   *  orders only the unit he is attached to. He bolsters the morale of his own unit as usual. */
  public boolean poorLeader(Piece l) {
    if (l == null || !l.isLeader() || l.name == null) return false;
    for (String o : rules()) if (o.startsWith("POOR_LEADERS:")) for (String n : o.substring(13).split(",")) if (!n.isEmpty() && l.name.contains(n.replace('_', ' '))) return true;
    return false;
  }
  /** Named leaders (option NAMED_LEADERS:name,name...; MF20 Hellespont): see {@link #namedLeaderLost}. */
  public boolean namedLeader(Piece l) {
    if (l == null || !l.isLeader() || l.name == null) return false;
    for (String o : rules()) if (o.startsWith("NAMED_LEADERS:")) for (String n : o.substring(14).split(",")) if (!n.isEmpty() && l.name.equals(n.replace('_', ' '))) return true;
    return false;
  }
  /** Banners a leader is worth (rule LEADER_BANNERS:name=n, e.g. the optional "if Alexander is killed, he is worth 2
   *  Victory Banners"); 1 for every other piece. */
  public int leaderBanners(Piece p) {
    if (!p.isLeader()) {   // UNIT_BANNERS:[side:]KIND=n (C3i15 Leuctra: heavy infantry eliminated count as 2 banners)
      for (String o : rules()) if (o.startsWith("UNIT_BANNERS:")) {
        String[] f = o.substring(13).split("="); if (f.length != 2) continue;
        String[] k = f[0].split(":"); String kind = k[k.length - 1];
        if (k.length == 2 && !k[0].equals(p.side.name())) continue;
        if (p.kind != null && (p.kind.name().equals(kind) || p.specialIs(kind.replace('_', ' ')))) return Integer.parseInt(f[1]);   // (JD37: or a special unit)
      }
      return 1;
    }
    if (XRules.isPyrrhus(this, p)) return 2;   // X09: the armour switch
    if (XRules.drownBanners(this, p) >= 0) return XRules.drownBanners(this, p);   // X45: Hamilcar drowned, 1 banner
    if (p.name == null) return XRules.leaderDefault(this);
    for (String o : rules()) if (o.startsWith("LEADER_BANNERS:")) { String[] f = o.substring(15).split("="); if (f.length == 2 && p.name.contains(f[0].replace('_', ' '))) return Integer.parseInt(f[1]); }
    return XRules.leaderDefault(this);   // X68: LEADER_DEFAULT, 4 blocks a leader
  }
  /** Elephants battling elephants (rule ELEPHANT_VS_ELEPHANT:side=n, MMcG01: the Roman, smaller North African elephants
   *  battle other elephants with only 2 dice). */
  public int elephantVsElephant(Side s, int n) {
    for (String o : rules()) if (o.startsWith("ELEPHANT_VS_ELEPHANT:" + s + "=")) return Integer.parseInt(o.substring(22 + s.name().length()));
    return n;
  }
  /** Decius Mus (optional rule DECIUS:name, MMcG02 Sentinum): this leader checks with one die, a helmet eliminating him. */
  /** ELEPHANT_DICE:side=n: the side's elephants roll n dice against every unit (GC01: the few elephants at the Metaurus). */
  public int elephantDice(Side s, int n) {
    for (String o : rules()) if (o.startsWith("ELEPHANT_DICE:" + s + "=")) return Integer.parseInt(o.substring(o.indexOf('=') + 1));
    return n;
  }
  /** A dormant unit not yet woken: by an attack on it, or (WAKE:side=N) at the start of its side's Nth turn. */
  public boolean asleep(Piece p) {
    if (!p.dormant) return false;
    for (String o : rules()) if (o.startsWith("WAKE:" + p.side + "=")) {
      int n = Integer.parseInt(o.substring(o.indexOf('=') + 1)), done = sideTurns(p.side);
      if (done >= n || (done == n - 1 && active == p.side)) return false;
    }
    return true;
  }
  /** CHARGE:side (GC02 Argentoratum): the side's foot other than light infantry, bows and slings, until their first contact with the enemy, move
   *  exactly 3 hexes toward the enemy when they move (fewer only to reach contact), and may not battle at range. */
  public boolean charging(Piece p) {
    if (p.isLeader() || p.hex == null || !p.kind.foot || p.kind == Types.Kind.LI || p.kind == Types.Kind.LB || p.kind == Types.Kind.LS || p.contact || !option("CHARGE:" + p.side)) return false;
    return !adjacentEnemyUnit(p.hex, p.side);
  }
  /** Hexes from h to the nearest enemy unit of side s (99: none). */
  public int nearestEnemy(Board.Hex h, Side s) { int b = 99; for (Piece u : units(s.other())) if (u.hex != null) b = Math.min(b, board.distance(h, u.hex)); return b; }
  /** CUTTERS:<special> (GC02: the Alamanni light infantry trained to hamstring horses): in Close Combat against a mounted
   *  unit it rolls 3 dice and one sword hits. */
  public boolean cutter(Piece a, Piece d) {
    if (a.isLeader() || d.isLeader() || !d.kind.mounted()) return false;
    for (String o : rules()) if (o.startsWith("CUTTERS:") && a.specialIs(o.substring(8).replace('_', ' '))) return true;
    return false;
  }
  /** WAKE_DOUBLE:side=n (GC02): once the side has n banners, it rolls 2 dice at the start of each of its turns; a double
   *  of anything but swords rouses its dormant units. */
  /** Reserves at=roll:FACE (JD147 Cato's flank march): at the start of each of the side's turns a die; that face brings them. */
  void arriveRoll() {
    for (Scenario.Reserve r : scenario.reserves) if (r.rollFace != null && r.side == active && !scored.contains("arrive:" + r.group)) {
      boolean off = false; for (Piece q : pieces) if (r.group.equals(q.reserve) && q.hex == null && !q.gone) off = true;
      if (!off) continue;
      int n = 1;
      if (r.pool != null) {   // JD68: one roll for the pool, a die more each turn until a group comes
        if (scored.contains("poolWin:" + r.pool) || !scored.add("poolRolled:" + r.pool + ":" + turn)) continue;
        int from = r.rollFrom; for (String x : scored) if (x.startsWith("poolStart:" + r.pool + ":")) from = Integer.parseInt(x.substring(x.lastIndexOf(':') + 1));
        n = sideTurns(active) + 1 - from + 1;
        if (n <= 0) continue;
        List<Face> f = rollDice(n);
        Roll x = showRoll(active, Msg.of("roll.arrive", r.pool.replace('_', ' ')), f, -1);
        if (f.contains(Face.valueOf(r.rollFace))) { x.result = Msg.of("result.arrive"); scored.add("poolWin:" + r.pool); } else x.result = Msg.of("result.none");
        continue;
      }
      if (r.rollFrom > 0) {   // JD22: from the side's n-th turn, a die more each turn, and sure on the last
        n = sideTurns(active) + 1 - r.rollFrom + 1;
        if (n <= 0) continue;
        if (sideTurns(active) + 1 >= r.rollAuto) { scored.add("arrive:" + r.group); log("log.arrive", active, r.group.replace('_', ' ')); continue; }
      }
      List<Face> f = rollDice(n);
      Roll x = showRoll(active, Msg.of("roll.arrive", r.group.replace('_', ' ')), f, -1);
      if (f.contains(Face.valueOf(r.rollFace))) { x.result = Msg.of("result.arrive"); scored.add("arrive:" + r.group); log("log.arrive", active, r.group.replace('_', ' ')); }
      else x.result = Msg.of("result.none");
    }
  }
  /** JD151 (reserve when=fort): a unit of either side has entered a rampart or camp hex. */
  void fortEntry(Board.Hex h) { if (h != null && (board.hasRamparts(h) || board.terrain(h) == Board.Terrain.CAMP)) scored.add("fortEntered"); }
  void wakeRoll() {
    if (phase == Phase.OVER) return;
    arriveRoll();   // JD147
    for (String o : rules()) if (o.startsWith("WAKE_ROLL_START:" + active + "=")) {   // JD95: at the start of each turn, that symbol brings the flanking force in (":banner": and a banner)
      String[] w = o.substring(o.indexOf('=') + 1).split(":");
      boolean any = false; for (Piece p : pieces) if (p.side == active && !p.gone && p.dormant) any = true;
      if (!any) continue;
      List<Face> f = rollDice(1);
      showRoll(active, Msg.of("roll.wake"), f, -1);
      if (f.get(0) != Face.valueOf(w[0])) continue;
      for (Piece p : pieces) if (p.side == active && !p.gone && p.dormant) { p.dormant = false; log("log.roused", Msg.p(p)); }
      if (w.length > 1 && w[1].equals("banner")) gainBanner(active, Msg.of("banner.arrive"));
      if (phase == Phase.OVER) return;
    }
    for (String o : rules()) if (o.startsWith("WAKE_DOUBLE:" + active + "=")) {
      if (banners(active) < Integer.parseInt(o.substring(o.indexOf('=') + 1))) return;
      boolean any = false; for (Piece p : units(active)) if (p.dormant) any = true;
      if (!any) return;
      List<Face> f = rollDice(2);
      showRoll(active, Msg.of("roll.rouse"), f, -1);
      if (f.get(0) == f.get(1) && f.get(0) != Face.SWORD) for (Piece p : units(active)) if (p.dormant) { p.dormant = false; log("log.roused", Msg.p(p)); }
    }
  }
  /** ROUT:side=n (BS07): once the side has lost its nth banner, each flag against its units retreats them a hex more. */
  public boolean routed(Side s) {
    for (String o : rules()) if (o.startsWith("ROUT:" + s + "=")) return banners(s.other()) >= Integer.parseInt(o.substring(o.indexOf('=') + 1));
    return false;
  }
  /** LOOT:side=n[:leader] (BS07 Looting): while the side has n or more banners and more than the enemy, its units make
   *  no Momentum Advance, unless the leader named is attached. */
  public boolean looting(Piece a) {
    for (String o : rules()) if (o.startsWith("LOOT:" + a.side + "=")) {
      String[] f = o.substring(o.indexOf('=') + 1).split(":");
      if (banners(a.side) < Integer.parseInt(f[0]) || banners(a.side) <= banners(a.side.other())) return false;
      Piece l = attachedLeader(a);
      return !(f.length > 1 && l != null && f[1].replace('_', ' ').equals(l.name == null ? null : l.name.replace('_', ' ')));
    }
    return false;
  }
  /** AMBUSH:side (C3i21): the side's hidden light infantry (unit reserve=Ambush, off the battlefield). */
  public Piece ambusher(Side s) { for (Piece p : pieces) if (p.side == s && !p.gone && p.hex == null && "Ambush".equals(p.reserve)) return p; return null; }
  /** Where the ambush may spring when a's mounted unit attacks d, a light cavalry unit of the ambushing side, in Close
   *  Combat (with Order Light Troops in hand): empty hexes next to both. Empty when it may not. */
  public List<Board.Hex> ambushHexes(Piece a, Piece d) {
    List<Board.Hex> l = new ArrayList<>();
    if (d.isLeader() || a.isLeader() || d.kind != Types.Kind.LC || !a.kind.mounted() || !option("AMBUSH:" + d.side) || ambusher(d.side) == null || !mayHold(d.side, Card.ORDER_LIGHT)) return l;   // (hidden hands: while a hidden card may be one)
    for (Board.Hex h : board.neighbours(d.hex)) if (board.adjacent(h, a.hex) && unitAt(h) == null && leaderAt(h) == null && Moves.enterable(this, ambusher(d.side), h)) l.add(h);
    return l;
  }
  /** FORCES:side=n:A,B (C3i19 Adrianople): reserves (rolled) the side may bring in, A then B on the opposite flank. Once
   *  both armies together have n banners, it rolls 2 dice at the start of each of its turns while one waits; a double of
   *  anything but swords lets it play an Army card as the whole turn to bring that force in (Epic play R:L or R:R). */
  String reinforceArmed;
  Board.Flank reinforceFlankA;
  int reinforceTurnA = -1;
  void reinforceRoll() {
    reinforceArmed = null;
    if (phase == Phase.OVER) return;
    for (String o : rules()) if (o.startsWith("FORCES:" + active + "=")) {
      String[] f = o.substring(o.indexOf('=') + 1).split(":");
      if (banners(Side.TOP) + banners(Side.BOTTOM) < Integer.parseInt(f[0])) return;
      String next = null; String[] gs = f[1].split(",");
      for (int i = 0; i < gs.length && next == null; i++) {
        boolean off = false; for (Piece p : pieces) if (gs[i].equals(p.reserve) && p.hex == null && !p.gone) off = true;
        if (!off) continue;
        if (i > 0 && (reinforceTurnA < 0 || reinforceTurnA >= turn)) return;   // the next force: on a later turn than the first
        next = gs[i];
      }
      if (next == null) return;
      List<Face> d = rollDice(2);
      showRoll(active, Msg.of("roll.reinforce"), d, -1);
      if (d.get(0) == d.get(1) && d.get(0) != Face.SWORD) {
        boolean army = false; for (Card c : hands.get(active)) if (c.epicArmy()) army = true;
        if (army) { reinforceArmed = next; log("log.reinforceArmed", active, next); }
      }
    }
  }
  /** The flanks the armed force may enter on: either for the first, the other one's opposite for the next. */
  public List<Board.Flank> reinforceFlanks() {
    if (reinforceFlankA == null) return Arrays.asList(Board.Flank.LEFT, Board.Flank.RIGHT);
    return Collections.singletonList(reinforceFlankA == Board.Flank.LEFT ? Board.Flank.RIGHT : Board.Flank.LEFT);
  }
  /** A reserve group called in: the force's flank and turn (FORCES), and its Command change (reserve command=+n). */
  void reserveEnters(String group) {
    Scenario.Reserve r = scenario.reserve(group);
    if (r == null) return;
    scored.add("entered:" + group + ":" + turn);   // BS05: a group that needs another may not come in on the same card
    if (r.rolled && reinforceFlankA == null && epic != null && epic.current(this) != null) { reinforceFlankA = epic.current(this).secs.iterator().next(); reinforceTurnA = turn; }
    if (r.command > 0 && scored.add("command:" + group)) {
      commandGained.merge(r.side, r.command, Integer::sum);
      for (int i = 0; i < r.command; i++) hands.get(r.side).add(drawCard(r.side, r.command - i));
      log("log.bannerCards", r.side, r.command);
    }
  }
  /** FIRST_ORDERS:side=leader (C3i19): in the side's first turn no unit moves until a unit of the group around that
   *  leader (the units joined to his, hex to hex, as the turn began) has been ordered. */
  public boolean firstOrdersBlock(Piece p) {
    for (String o : rules()) if (o.startsWith("FIRST_ORDERS:" + p.side + "=")) {
      if (sideTurns(p.side) > 0) return false;
      String name = o.substring(o.indexOf('=') + 1).replace('_', ' ');
      Piece l = null; for (Piece q : pieces) if (q.isLeader() && q.side == p.side && q.name != null && q.name.replace('_', ' ').equals(name)) l = q;
      if (l == null || l.turnHex == null) return false;
      Set<Board.Hex> grp = new HashSet<>(); Deque<Board.Hex> q = new ArrayDeque<>(); grp.add(l.turnHex); q.add(l.turnHex);
      Map<Board.Hex, Piece> start = new HashMap<>(); for (Piece u : units(p.side)) if (u.turnHex != null) start.put(u.turnHex, u);
      while (!q.isEmpty()) { Board.Hex h = q.poll(); for (Board.Hex n : board.neighbours(h)) if (start.containsKey(n) && grp.add(n)) q.add(n); }
      boolean any = false; for (Board.Hex h : grp) { Piece u = start.get(h); if (u != null && (u.ordered || u.moved > 0 || u.battled)) any = true; }
      return !any && !grp.contains(p.turnHex);
    }
    return false;
  }
  public boolean decius(Piece l) {
    if (l == null || !l.isLeader() || l.name == null) return false;
    for (String o : rules()) if (o.startsWith("DECIUS:") && l.name.equals(o.substring(7).replace('_', ' '))) return true;
    return false;
  }
  /** Side s has lost its Decius Mus: its Left section cards are then played as Inspired Field General. */
  public boolean deciusLost(Side s) { for (Piece p : pieces) if (p.side == s && p.gone && decius(p)) return true; return false; }
  /** Phalanx tactical inflexibility (rule PHALANX_INFLEXIBLE:side, optional in MF18 Issus): that side's heavy infantry,
   *  unsupported (fewer than two adjacent friendly units or leaders), battles with no more than 3 dice in Close Combat. */
  public boolean phalanxInflexible(Piece u) {
    if (u.isLeader() || u.kind != Types.Kind.HI || u.hex == null || !option("PHALANX_INFLEXIBLE:" + u.side)) return false;
    return !supported(u);
  }
  /** Supported: two or more adjacent hexes hold friendly units or leaders (as for bolstered morale). */
  public boolean supported(Piece u) {
    int sup = 0;
    for (Board.Hex h : board.neighbours(u.hex)) { Piece f = unitAt(h), l = leaderAt(h); if ((f != null && f.side == u.side) || (f == null && l != null && l.side == u.side)) sup++; }
    return sup >= 2;
  }
  /** Roman Tactical Flexibility (rule TACTICAL_FLEX:side, optional in 120 Cynoscephalae, 121 Magnesia, 124 Pydna; with
   *  ":open", not when the phalanx stands in broken ground): that side's unsupported heavy infantry battles back against
   *  medium or heavy infantry with no more than 3 dice. */
  public boolean tacticalFlex(Piece phalanx, Piece attacker) {
    if (phalanx.isLeader() || phalanx.hex == null || attacker.isLeader()) return false;
    if (attacker.kind != Types.Kind.MI && attacker.kind != Types.Kind.HI) return false;
    for (String o : rules()) if (o.startsWith("TACTICAL_FLEX_NOT:") && attacker.specialIs(o.substring(18).replace('_', ' '))) return false;   // JD114, JD117: the allied Greeks have no Roman flexibility
    for (String o : rules()) if (o.startsWith("TACTICAL_FLEX:" + phalanx.side)) {
      if (phalanx.kind != (o.contains(":MI") ? Types.Kind.MI : Types.Kind.HI)) return false;   // JD72: ":MI", the Pontic medium infantry
      if (o.endsWith(":open") && board.terrain(phalanx.hex) == Board.Terrain.BROKEN) return false;
      return !supported(phalanx);
    }
    return false;
  }
  /** A unit of the side has exited the battlefield for banners. */
  int exitBanners(Side s) { int n = 0; for (Msg m : bannerLog.get(s)) if (m != null && "banner.exit".equals(m.key)) n++; return n; }
  boolean exited(Side s) { for (Msg m : bannerLog.get(s)) if (m != null && "banner.exit".equals(m.key)) return true; return false; }
  /** Sunset (optional rule SUNSET, VV02): at the start of each turn two dice are rolled; a pair moves the sun down; the
   *  third ends the battle in a draw. */
  int sunset;
  void sunsetRoll() {
    if (!option("SUNSET") || phase == Phase.OVER) return;
    List<Face> f = rollDice(2);
    showRoll(active, Msg.of("roll.sunset"), f, -1);
    if (f.get(0) == f.get(1)) { sunset++; log("log.sunset", Msg.dice(f), sunset); }
    if (sunset >= 3) { draw = true; phase = Phase.OVER; endReason = "draw"; log("log.sunsetDraw"); }
  }
  /** Wagon Laager rule (option LAAGER:side, Expansion 4): the side whose wagon laager hexes they are, or null. */
  public Side laagerSide() { for (Side s : Side.values()) if (option("LAAGER:" + s)) return s; return null; }
  /** A foot unit in its own side's wagon laager. */
  public boolean ownLaager(Piece u) { return !u.isLeader() && u.kind.foot && u.hex != null && board.terrain(u.hex) == Board.Terrain.LAAGER && laagerSide() == u.side; }
  /** Start of a turn: a unit on an enemy wagon laager with no enemy unit next to it destroys it, for a banner. */
  void laagerRaids() {
    Side owner = laagerSide();
    if (owner == null || owner == active) return;
    for (Piece u : units(active)) {
      if (board.terrain(u.hex) != Board.Terrain.LAAGER) continue;
      boolean enemyNear = false;
      for (Board.Hex n : board.neighbours(u.hex)) { Piece e = unitAt(n); if (e != null && e.side != active) enemyNear = true; }
      if (enemyNear) continue;
      board.setTerrain(u.hex, option("LAAGER_HILL") ? Board.Terrain.HILL : Board.Terrain.CLEAR);   // C3i19: the laagers stand on hills
      log("log.laagerDestroyed", Msg.p(u), u.hex);
      if (phase != Phase.OVER) gainBanner(active, Msg.of("banner.camp"));
    }
  }
  /** Fright at First Sight (rule ELEPHANT_FRIGHT:side, 116 Heraclea): that side's infantry may not ignore flags rolled
   *  by an elephant in Close Combat, leader or support notwithstanding. */
  public boolean elephantFright(Piece target, Piece elephant) {
    if (target.isLeader() || !elephant.kind.elephant()) return false;
    if (option("ELEPHANT_FRIGHT_ALL:" + target.side)) return true;   // 417: any Roman unit, the Praetorian Guard too
    return target.kind.foot && !target.kind.warMachine() && option("ELEPHANT_FRIGHT:" + target.side);
  }
  /** Command cards each side has lost with its named leaders (MF20). */
  final EnumMap<Side, Integer> commandLost = new EnumMap<>(Side.class);
  /** Draws a side forgoes at the end of its own turn (a named leader lost during that turn; MF20). */
  final EnumMap<Side, Integer> drawsLost = new EnumMap<>(Side.class);
  /** The army's Command: the scenario's cards less those lost with named leaders. */
  /** The side's Command cards: the scenario's, or CARDS:SIDE=n (X64: an optional rule's bigger hand). */
  public int baseCards(Side s) { for (String o : rules()) if (o.startsWith("CARDS:" + s + "=")) return Integer.parseInt(o.substring(o.indexOf('=') + 1)); return scenario.cards.get(s); }
  public int commandCards(Side s) { return Math.max(0, baseCards(s) - commandLost.getOrDefault(s, 0)); }
  /** Command cards a side has gained by the scenario's rules: hand growth (handgrow:) and extra cards at a banner count
   *  (bannercards:). */
  final EnumMap<Side, Integer> commandGained = new EnumMap<>(Side.class);
  /** The army's Command now (its Max Hand Size): the scenario's cards, plus those its rules have added since, less those
   *  lost with named leaders (#127). */
  /** The army's Command as shown on its bar (Issus game 6; Mark: "Command is the number of cards in hand including the
   *  card played"): in Epic the cards held plus those played this turn; otherwise the Command now. */
  public int armyCommand(Side s) {
    if (epic == null) return commandNow(s);
    if (solo != null && solo.mode == Solo.Mode.CDG) return solo.level.get(s);   // CDG solo: the Max Hand Size marker
    int n = hands.get(s).size();
    if (s == active && phase != Phase.OVER && (decision == null || decision.kind != Decision.Kind.EPIC_KEEP)) n += epic.playedCards.size();
    return n;
  }
  /** The UI's retreats in one go: each hex the waiting retreat can end on, with the hexes to choose on the way. */
  public Map<Hex, List<Hex>> retreatEnds() { return Combat.retreatEnds(this); }
  public int commandNow(Side s) { return Math.max(0, baseCards(s) + commandGained.getOrDefault(s, 0) - commandLost.getOrDefault(s, 0)); }
  /** Games from 0.1.69: Back to the rules checks the hand against the Command now and the solo systems' own hands (#127). */
  public static final String CMD_NOW = "CMD_NOW";
  /** Start marker (games from 0.1.71): Mark's rulings on Fable's rules review (18 Nov 2026, project doc
   *  claude/cca-ue-rules-review.md): Battle Back may be declined; Counter Attack copying I Am Spartacus reshuffles;
   *  Part Ranks moves straight forward or back; an Elephant's mixed blocked retreat rampages into the occupied hex;
   *  Momentum Advance out of a ford or marsh only from the hex the unit started the turn in; the causing player orders
   *  Rampage rolls; Light War Machine range 5; City Gates and Buildings; the CDG second cards discarded when Command falls;
   *  an Elephant's Field General's Initiative flag is its standard retreat. Older games keep the old rules on replay. */
  public static final String RV1 = "RV1";
  /** Start marker (games from 0.1.72): Part Ranks and Pass Through moves every ordered unit up to 2 hexes, mounted units
   *  included (Mark, 18 Nov 2026: "two hexes" on the card; "may", so fewer is allowed). */
  public static final String PR2 = "PR2";
  /** Start marker (games from 0.1.79): under Darken the Sky each unit fires both its rounds before another unit battles;
   *  its second round may be cancelled (Mark, 18 Nov 2026, Issus game 6). */
  public static final String DS2 = "DS2";
  /** Start marker (games from 0.1.91): ordering ends by itself once no other unit or leader can take an order (Mark, 19 Nov 2026). */
  public static final String OA1 = "OA1";
  /** Games from 0.1.94 (Mark's comments on Issus Game 010, 19 Nov 2026): a Field General given a card never rolls for
   *  initiative; a unit on a section line takes its order from whichever card has room; Double Time orders a linked
   *  group by itself only when exactly one group of up to four fits, else the player picks. */
  public static final String EP3 = "EP3";
  /** Games from 0.1.96 (Mark's comments on Issus Game 011, 20 Nov 2026): Manual dice at a target count leader hits as in
   *  battle (close combat, a leader with or beside the unit rolling). */
  public static final String EP4 = "EP4";
  /** Start marker (games from 0.1.298; Mark, 7 Dec 2026: "optimise the path, to maximum benefit of the retreating
   *  player"): of a leader's evade paths to one hex, the one he is least likely to be lost on (escapes, marsh checks,
   *  entrenchments, the River of Death weighed as chances). Older games keep fewest escapes, then fewest dice. */
  public static final String LR1 = "LR1";
  /** Start marker (games from 0.1.383; Mark, 30 Dec 2026, all games): a card that orders a named kind of unit ("if you
   *  have none, order 1 unit of your choice") cannot be played to a section with none of them while the side has any on
   *  the battlefield, and "order 1 unit" applies only when it has none on the battlefield, in every format. */
  public static final String OB1 = "OB1";
  /** Start marker (games from 0.1.399; Mark, 31 Dec 2026, core combat.endsItself): a combat phase with nothing left to
   *  battle or give ends by itself, also after a battle, so no Finish combat press is asked; the turn still waits for
   *  End turn before the draw. Older games replay as they were played (Finish combat pressed after a battle). */
  public static final String CE1 = "CE1";
  /** Start marker (games from 0.1.393; core v0.202.3/v0.203.0, known and unknown cards): the First Strike pause counts
   *  only the cards both players see (the discard pile and face-up cards), never the attacker's hand. Older games keep
   *  counting the attacker's hand too, so they replay as they were played. */
  public static final String RS1 = "RS1";
  /** Start marker (games from 0.1.428; core v0.251.0, from Mark's Akragas game bf98a6): with a Leadership card, the unit
   *  in the card's Leader's own hex keeps its order while units linked through that Leader are ordered (they rely on
   *  it). Older games replay as they were played (that unit's order could be taken back alone). */
  public static final String LU1 = "LU1";
  /** DS2: the unit that has its second Darken the Sky round to fire before any other unit battles, or null. */
  public Piece secondRoundDue() { return phase == Phase.COMBAT ? Combat.secondRoundDue(this) : null; }
  /** MF20: a named leader lost reduces his army's Command by one card. In his own army's turn it draws one card fewer at
   *  the end of the turn; in the opponent's turn one of his army's cards, chosen at random, is discarded. An army that
   *  loses both its named leaders loses the battle at once. */
  void namedLeaderLost(Piece p) {
    if (!namedLeader(p)) return;
    Side s = p.side;
    commandLost.merge(s, 1, Integer::sum);
    if (solo != null) { solo.levelChanged(this, s, Math.max(1, solo.level.get(s) - 1)); log("log.namedLeaderOwnTurn", Msg.p(p), s, solo.level.get(s)); }   // solo systems: the hand size marker (CDG playsheet)
    else if (s == active || option("NAMED_SKIP_DRAW")) { drawsLost.merge(s, 1, Integer::sum);   // TT28: the side does not draw at the end of its next turn
      log("log.namedLeaderOwnTurn", Msg.p(p), s, commandCards(s)); }
    else if (!hands.get(s).isEmpty()) { Card c = hands.get(s).remove(rand(hands.get(s).size())); discard.add(c); log("log.namedLeaderDiscard", Msg.p(p), s, c, commandCards(s)); }
    else log("log.namedLeaderOwnTurn", Msg.p(p), s, commandCards(s));
    int named = 0, lost = 0;
    for (Piece l : pieces) if (l.side == s && namedLeader(l)) { named++; if (l.gone) lost++; }
    if (named >= 2 && lost == named && phase != Phase.OVER) { winner = s.other(); phase = Phase.OVER; endReason = "sudden-death"; log("log.namedLeadersLost", s, winner); }
  }
  /** Julius Caesar Rule (option LEADER_MOVE2:name): a foot unit (not a war machine) with the named leader attached may
   *  move two hexes and still Close Combat. */
  public boolean leaderMove2(Piece u) {
    if (u.isLeader() || !u.kind.foot || u.kind.warMachine()) return false;
    Piece l = attachedLeader(u); if (l == null || l.name == null) return false;
    for (String o : rules()) if (o.startsWith("LEADER_MOVE2:") && l.name.contains(o.substring(13).replace('_', ' '))) return true;
    return false;
  }

  /** Deals the opening hands. Recorded as the first history entry. */
  public void start() { start(Collections.emptySet()); }
  public void start(Set<String> opts) { apply(startAction(opts)); }
  public static Action startAction(Set<String> opts) {
    Set<String> o = new TreeSet<>(opts); o.add(SEEDED);
    o.add("FS_PAUSE");   // games from 0.1.3: the First Strike pause keeps hands hidden
    o.add(EPIC_RULES);   // games from 0.1.22: Epic II rules as checked against the rule book (Epic.java)
    o.add(CMD_NOW);      // games from 0.1.69: Back to the rules checks the hand against the Command now (#127)
    o.add(PR2);          // games from 0.1.72: Part Ranks moves every unit up to 2 hexes (Mark, 18 Nov 2026)
    o.add(DS2);          // games from 0.1.79: Darken the Sky, each unit's two rounds together (Mark, 18 Nov 2026)
    o.add(OA1);          // games from 0.1.91: ordering ends once nothing more can be ordered (Mark, 19 Nov 2026)
    o.add(EP3);          // games from 0.1.94: Epic initiative, line units and Double Time as Mark ruled (Issus Game 010)
    o.add(EP4);          // games from 0.1.96: Manual dice count leader hits (Issus Game 011)
    o.add(RS1);          // games from 0.1.393: the First Strike pause counts only cards both players see (core v0.203.0)
    o.add(LU1);          // games from 0.1.428: a Leadership Leader's own unit keeps its order while linked units rely on it (core v0.251.0)
    o.add(CE1);          // games from 0.1.399: combat ends by itself when nothing is left (Mark, 31 Dec 2026; core combat.endsItself)
    o.add(OB1);          // games from 0.1.383: "if you have none, order 1 unit" counts the whole battlefield (Mark, 30 Dec 2026)
    o.add(LR1);          // games from 0.1.298: a leader evades by the way he is least likely to be lost (Mark, 7 Dec 2026)
    o.add(RV1);          // games from 0.1.71: Mark's rulings on the rules review of 18 Nov 2026
    if (o.contains("SOLO:PO3")) o.add(Solo.PO3_FS_BB);   // games from 0.1.62: Power of Three's First Strike rolls Battle Back dice
    List<String> a = new ArrayList<>(); a.add("START"); a.addAll(o);
    return new Action(Action.Type.CONCEDE, a.toArray(new String[0]));
  }
  public boolean option(String o) { return options.contains(o) || scenario.option(o) || (options.contains(OPTIONAL_RULES) && scenario.optionals.contains(o)); }
  /** Start option: the scenario's optional rules (its "optional:" keys) are in force. */
  public static final String OPTIONAL_RULES = "OPTIONAL_RULES";
  /** Start marker (games from 0.1.22): the Epic II rules as checked against the rule book. Cards that may span sections
   *  are played to one and widen as they are used; Field General's Initiative is open to a General none of whose units
   *  a Field Command card ordered; camels answer the medium symbol. Older games replay as they were played. */
  public static final String EPIC_RULES = "EPIC_R2";
  /** The scenario's rule keys in force: its options, and its optional rules when the players chose them. */
  /** RV1, City Gate (Expansion 6 terrain): the side allied to the city (scenario option GATE:side), or null. */
  public Side gateSide() { for (String o : rules()) if (o.startsWith("GATE:")) return Side.valueOf(o.substring(5)); return null; }
  /** RV1: a city gate this unit or leader may not pass (an enemy of the city; the walls are fortified, so as they are). */
  public boolean gateClosed(Board.Hex h, Piece p) {
    if (h == null || !option(RV1) || board.terrain(h) != Board.Terrain.CITY_GATE) return false;
    Side s = gateSide(); return s != null && p.side != s;
  }
  /** RV1, Buildings (Expansion 6 terrain): a building hex under the RV1 rules. */
  public boolean building(Board.Hex h) { return h != null && option(RV1) && !option("VILLAGE") && board.terrain(h) == Board.Terrain.BUILDINGS; }
  /** VILLAGE (JB01 Tribola): the buildings hexes are a village. Defenders there ignore a sword and a flag in Close Combat
   *  and battle back with 1 more die; only a unit that has not moved may fire at it, with 1 die, and its flags are ignored.
   *  It blocks line of sight; otherwise the rule book's terrain (RV1's building rules do not apply). */
  public boolean village(Board.Hex h) { return h != null && option("VILLAGE") && board.terrain(h) == Board.Terrain.BUILDINGS; }
  /** HILL_BAR:SIDE=FLANK:n (JB06 Grumentum): during that side's first n turns its units may not move, retreat or evade into,
   *  nor close-combat into, the hill hexes of its own flank of that name (fire and battle back are allowed). The bar is
   *  lifted at once when the enemy releases its held force (RELEASE). */
  public boolean hillBar(Piece p, Board.Hex h) {
    if (p == null || h == null || p.isLeader() || board.terrain(h) != Board.Terrain.HILL) return false;
    String k = "HILL_BAR:" + p.side + "=";
    for (String o : rules()) if (o.startsWith(k)) {
      String[] w = o.substring(k.length()).split(":");
      if (sideTurns(p.side) >= Integer.parseInt(w[1]) || scored.contains("released:" + p.side.other())) return false;
      return board.flanks(h, p.side).contains(Flank.valueOf(w[0]));
    }
    return false;
  }
  /** RELEASE:SIDE=CARDS (JB06 Asellus' outflanking force): the cards (a "/" list; LEADERSHIP for any Leadership card) with
   *  which that side, after its first turn, may release its dormant units and leaders instead of the card's own orders.
   *  Null when the side has no such rule. Until released, an attack does not wake them. */
  public String releaseCards(Side s) {
    String k = "RELEASE:" + s + "=";
    for (String o : rules()) if (o.startsWith(k)) return o.substring(k.length());
    return null;
  }
  /** Was this piece released this turn (it moves up to 2 hexes and battles with 1 more die)? */
  public boolean releasedNow(Piece p) { return p != null && scored.contains("release:" + turn + ":" + p.id); }
  /** EVADE_THROUGH:special (JB06 the Balearic slingers): the unit may evade through a friendly unit in the first hex of its path. */
  public boolean evadeThrough(Piece u) { return u != null && !u.isLeader() && u.special != null && option("EVADE_THROUGH:" + u.special.replace(' ', '_')); }
  /** TEMPLES (JB11 Olympia): the buildings hexes (but the ALTAR) are public buildings and temples: no cavalry enters,
   *  retreats or evades into them or attacks into them (fire included); a non-hoplite defending there ignores a sword and a
   *  flag of Close Combat attacks, and is fired on with 1 die; hoplites attack into them with 1 die fewer; a missile foot
   *  unit there fires at an adjacent enemy unit instead of Close Combat. They block line of sight. */
  public boolean temple(Board.Hex h) { return h != null && option("TEMPLES") && board.terrain(h) == Board.Terrain.BUILDINGS && !altar(h); }
  /** ALTAR=hex (JB11): the Main Altar: battle back from it with 1 more die; Close Combat attacks into it 1 die fewer; a
   *  defender there ignores a flag. */
  public boolean altar(Board.Hex h) { if (h != null) for (String o : rules()) if (o.startsWith("ALTAR=") && Board.parse(o.substring(6)).equals(h)) return true; return false; }
  /** A hoplite (special=Hoplite, JB11). */
  public boolean hopliteUnit(Piece p) { return p != null && !p.isLeader() && p.specialIs("Hoplite"); }
  /** JB11: a missile foot unit in a temple fires at an adjacent enemy unit (instead of Close Combat). */
  public boolean templeFire(Piece a, Board.Hex t) { return adjFire(a) && t != null && Board.distance(a.hex, t) == 1 && Combat.rangedAllowed(this, a); }
  /** NO_CLOSE:a-b[/c-d] (JB11 the hill and the Temple of Hera): no Close Combat either way between those hexes. */
  public boolean noClose(Board.Hex x, Board.Hex y) {
    if (x == null || y == null) return false;
    for (String o : rules()) if (o.startsWith("NO_CLOSE:")) for (String pr : o.substring(9).split("/")) { String[] w = pr.split("-"); Board.Hex a = Board.parse(w[0]), b = Board.parse(w[1]); if ((a.equals(x) && b.equals(y)) || (a.equals(y) && b.equals(x))) return true; }
    return false;
  }
  /** OBJECTIVES:SIDE=hexes (JB11): a unit of the side entering one of the hexes scores a banner for it; an enemy unit
   *  entering it later takes the banner away, and that hex never scores again. */
  public void objective(Piece p) {
    if (p == null || p.isLeader() || p.hex == null || phase == Phase.OVER) return;
    for (String o : rules()) if (o.startsWith("OBJECTIVES:")) {
      Side s = Side.valueOf(o.substring(11, o.indexOf('=')));
      boolean in = false; for (String x : o.substring(o.indexOf('=') + 1).split("/")) if (Board.parse(x).equals(p.hex)) in = true;
      if (!in) continue;
      String key = "objective:" + p.hex;
      if (p.side == s) { if (!scored.contains("objectiveLost:" + p.hex) && scored.add(key)) { log("log.seizes", Msg.p(p), p.hex); gainBanner(s, Msg.of("banner.seize", p.hex)); } }
      else if (scored.remove(key)) { scored.add("objectiveLost:" + p.hex); loseBanner(s, "banner.seize"); log("log.seizeLost", s, p.hex); }
    }
  }
  /** A ship with its Medium Infantry aboard (special=Ship, JB02/JB03 the Misenum fleet): moves as Medium Infantry on the
   *  sea hexes only, fires 3 hexes (into an adjacent seacoast hex too), never close-combats and is never attacked; not
   *  ordered by Line Command, Double Time or a Leadership card (nor, SHIP_PANIC:SIDE=n, in that side's first n turns).
   *  Ordered and not yet moved, it lands its infantry on an adjacent vacant seacoast hex: the unit is then ordinary
   *  Medium Infantry ashore (no battle that turn) and the empty ship leaves play. */
  public boolean ship(Piece p) { return p != null && !p.isLeader() && p.specialIs("Ship"); }
  /** The Othonian ship lands its infantry (JB02): a new Medium Infantry piece in the seacoast hex, the ship gone. */
  void land(Piece p) {
    if (!ship(p) || p.hex == null || board.terrain(p.hex) != Board.Terrain.SEACOAST) return;
    String art = p.art.endsWith("_ship") ? p.art.substring(0, p.art.length() - 5) + "_inf_md" : p.art;
    Piece n = new Piece(nextPieceId(), p.side, p.kind, null, art, p.hex);
    n.blocks = p.blocks; n.startBlocks = p.startBlocks; n.turnHex = p.hex; n.ordered = true; n.moveDone = true; n.noBattle = true; n.moved = p.moved;
    p.gone = true; p.hex = null;
    pieces.add(n);
    log("log.lands", Msg.p(n), n.hex);
  }
  /** FIRE_ADJ:special (JB02 the marines) or a missile foot unit in a temple (JB11): fires at adjacent enemy units instead of Close Combat. */
  public boolean adjFire(Piece a) { return a != null && !a.isLeader() && a.missile() && (a.specialOpt(this, "FIRE_ADJ") || XRules.fireAdj2(this, a) || (a.kind.foot && temple(a.hex)) || ship(a) || XRules.nileShip(this, a)); }
  /** NO_SUPPORT:SIDE=n (JB03 the surprise): during that side's first n turns its units give each other no support. */
  /** Cards a pass turn discards and draws for that side (PASS_CARDS, 3 otherwise). */
  public int passCards(Side s) { return XRules.passCards(this, s); }
  /** A Nile ship (NILE_SHIP, JB18): sails the water hexes. */
  public boolean nileShip(Piece p) { return XRules.nileShip(this, p); }
  public boolean noSupport(Piece d) {
    String k = "NO_SUPPORT:" + d.side + "=";
    for (String o : rules()) if (o.startsWith(k)) { String v = o.substring(k.length()); if (v.contains(":")) return sideTurns(Side.valueOf(v.substring(0, v.indexOf(':')))) < Integer.parseInt(v.substring(v.indexOf(':') + 1)); return sideTurns(d.side) < Integer.parseInt(v); }   // X26: =SIDE:n, until that side's n-th turn is over
    return false;
  }
  /** CONTROL:SIDE=hexes (JB03 the Othonian camp): a banner while that side's units were the last to enter every one of the hexes. */
  void control(Piece p) {
    if (p == null || p.isLeader() || p.hex == null || phase == Phase.OVER) return;
    for (String o : rules()) if (o.startsWith("CONTROL:")) {
      Side s = Side.valueOf(o.substring(8, o.indexOf('=')));
      List<Board.Hex> hs = new ArrayList<>(); for (String x : o.substring(o.indexOf('=') + 1).split("/")) hs.add(Board.parse(x));
      if (!hs.contains(p.hex)) continue;
      if (p.side == s) scored.add("ctl:" + p.hex); else scored.remove("ctl:" + p.hex);
      boolean all = true; for (Board.Hex h : hs) if (!scored.contains("ctl:" + h)) all = false;
      String key = "ctlBanner:" + o;
      if (all && scored.add(key)) { log("log.seizes", Msg.p(p), p.hex); gainBanner(s, Msg.of("banner.seize", p.hex)); }
      else if (!all && scored.remove(key)) { loseBanner(s, "banner.seize"); log("log.seizeLost", s, p.hex); }
    }
  }
  /** ROUGH (JB04): broken ground is rough ground: no mounted unit enters it or close-combats into it; foot and leaders
   *  enter it only from a hex next to it at the start of a move; foot battle back out of it with up to 3 dice. */
  public boolean roughBars(Piece p, Board.Hex h) { return p != null && h != null && !p.isLeader() && p.kind.mounted() && option("ROUGH") && board.terrain(h) == Board.Terrain.BROKEN; }
  /** TEETH (JB05 the Teutoburg barricades): no cavalry moves or close-combats across a rampart side; foot cross one only
   *  from the hex next to it, into the next hex, and may not battle after. */
  public boolean teethBar(Piece p, Board.Hex from, Board.Hex to) { return p != null && !p.isLeader() && p.kind.mounted() && teeth(from, to); }
  public boolean teeth(Board.Hex from, Board.Hex to) { return from != null && to != null && option("TEETH") && (board.rampartsBetween(to, from) || board.rampartsBetween(from, to)); }
  /** RV1: a fortified city's gate allows no battle into or out of it (Expansion 6: as a fortified city wall). */
  public boolean gateNoBattle(Board.Hex h) { return h != null && option(RV1) && board.terrain(h) == Board.Terrain.CITY_GATE && gateSide() != null; }

  public List<String> rules() {
    List<String> l = new ArrayList<>(scenario.options);
    if (options.contains(OPTIONAL_RULES)) l.addAll(scenario.optionals);
    return l;
  }
  public Set<String> options() { return Collections.unmodifiableSet(options); }
  // ------------------------------------------------------------------ hidden hands (HiddenHands; as CCN UE and Neptune UE)
  /** Hidden hands (option HiddenHands.OPTION with service dice), or null. */
  HiddenHands hh;
  /** The hidden-hands view a replay into this game starts with (restore, replayHidden). */
  transient HiddenHands hhBefore;
  /** Hidden hands are in use: cards nobody has shown are held as stand-ins (HiddenHands). */
  public boolean hiddenHands() { return hh != null; }
  /** Hidden hands: this computer's own cards (k to {card, salt}, or null) and its side, so its own hand shows the cards
   *  they are; omniscient once the game's cards are published. */
  public void hiddenView(java.util.function.IntFunction<String[]> opener, Side viewer, boolean omniscient) { hiddenViewSeat(opener, viewer == null ? null : HiddenHands.seat(viewer), omniscient); }
  /** The same with this computer's seat: a side's name, or in a four-army game its army's. */
  public void hiddenViewSeat(java.util.function.IntFunction<String[]> opener, String viewer, boolean omniscient) {
    HiddenHands v = new HiddenHands("", "", true); v.opener = opener; v.viewer = viewer; v.omniscient = omniscient; hhBefore = v;
    if (hh != null) hh.keep(v);
  }
  public List<ccue.engine.Hands.Slot> hiddenHeld(String seat) { return hh == null ? Collections.emptyList() : hh.held(seat); }
  public ccue.engine.Hands.Slot hiddenSlot(int k) { return hh == null ? null : hh.slots.get(k); }
  /** The seat holding card k (a side's name, or an army's), or null. */
  public String hiddenOwner(int k) { return hh == null ? null : hh.owner.get(k); }
  /** Hidden hands in a four-army game: each army a seat, each side's deck a service game of its own. */
  public boolean hiddenArmies() { return hh != null && hh.armies(); }
  /** The service game card k was dealt from, and the service's own number for it. */
  public String hiddenGameOf(int k) { return hh == null ? null : hh.gameOf(k); }
  /** The service games of the game's decks (one but in a four-army game: the bottom side's, then the top side's). */
  public List<String> hiddenGames() { return hh == null ? Collections.emptyList() : hh.armies() ? Arrays.asList(hh.games) : Collections.singletonList(hh.gameId); }
  /** The seat this computer's cards are dealt to for a side, or army. */
  public String hiddenSeatOf(Side s, String army) { return hh != null && hh.armies() ? army : s == null ? null : HiddenHands.seat(s); }
  /** Hidden hands: whether the deals are signed with their place in the game (every CCA game with hidden hands), and that place. */
  public boolean hiddenProof() { return hh != null && hh.proof; }
  public String hiddenPlace() { return hh == null ? ccue.engine.Hands.OPENING : hh.place; }
  /** Whether the game has shown card k (played, discarded), or published every card. */
  public boolean hiddenWasShown(int k) { return hh != null && (hh.published || hh.shown.containsKey(k)); }
  public int hiddenLastDeal() { return hh == null ? 0 : hh.last[0]; }
  /** Hidden hands: the deals asked for so far that this game never used (a turn taken back, or a card asked for early). */
  public int hiddenUnused() { return hh == null ? 0 : hh.unused(); }
  public int hiddenK(Card standIn) { return hh == null ? -1 : hh.kOf(standIn); }
  public Map<Integer, String[]> hiddenShown() { return hh == null ? Collections.emptyMap() : hh.shownCards(); }
  public String hiddenGame() { return hh == null ? null : hh.gameId; }
  public String hiddenModule() { return hh == null ? null : hh.module; }
  public static String hiddenSeat(Side s) { return HiddenHands.seat(s); }
  /** Hidden hands: the card a stand-in is, as this computer knows it (its own cards), else the card as given. */
  public Card seen(Card c) { return hh == null ? c : hh.seen(c); }
  /** Whether side s may hold card c as every computer sees it: in hand, or (hidden hands) among its hidden cards while
   *  not every copy has been seen. The rules ask on this, never on a hidden card itself. */
  boolean mayHold(Side s, Card c) {
    List<Card> h = hands.get(s);
    if (h.contains(c)) return true;
    if (hh == null) return false;
    boolean hidden = false; for (Card x : h) if (x.isHidden()) { hidden = true; break; }
    if (!hidden) return false;
    int seen = Collections.frequency(discard, c) + (played == c ? 1 : 0);
    if (allies != null) for (List<Card> ah : allies.hands.values()) seen += Collections.frequency(ah, c);   // four armies: every army's hand (and both decks' copies)
    else for (Side sd : Side.values()) seen += Collections.frequency(hands.get(sd), c);
    if (!options.contains(HiddenHands.COUNTS)) return seen < c.count;   // (games before 0.1.418: the standard deck's count, which an Epic battle's second First Strike outnumbers)
    return seen < makeupAll().getOrDefault(c, 0);   // the battle's own deck: Epic's counts, cards taken out, both decks
  }
  /** Hidden hands: a stand-in is turned into the card it is wherever it lies (every computer, as the action reveals it). */
  void swapCard(Card ph, Card c) {
    for (Side sd : Side.values()) Collections.replaceAll(hands.get(sd), ph, c);
    if (allies != null) for (List<Card> ah : allies.hands.values()) Collections.replaceAll(ah, ph, c);   // four armies: each army's own hand
    if (decision != null) Collections.replaceAll(decision.cards, ph, c);
    if (epic != null) Collections.replaceAll(epic.drawn, ph, c);   // Epic Order One Unit: a card drawn face down, shown as it is discarded
  }
  /** Replays a history with hidden hands seen by this computer (opener: its own cards, or every card once published). */
  public static Game replayHidden(Scenario s, List<String> encoded, java.util.function.IntFunction<String[]> opener, Side viewer, boolean omniscient) { return replayHiddenSeat(s, encoded, opener, viewer == null ? null : HiddenHands.seat(viewer), omniscient); }
  public static Game replayHiddenSeat(Scenario s, List<String> encoded, java.util.function.IntFunction<String[]> opener, String viewer, boolean omniscient) {
    HiddenHands v = new HiddenHands("", "", true); v.opener = opener; v.viewer = viewer; v.omniscient = omniscient;
    return replay(s, encoded, new SecureRandom(), v);
  }
  /** Hidden hands: the game's cards have been published into it (the game is over). */
  public boolean hiddenPublished() { return hh != null && hh.published; }
  public String diceGame() { for (String o : options) if (o.startsWith("DICE:")) return o.substring(5); return null; }
  /** A four-army game with hidden hands: the service game of the top side's deck (HiddenHands.PILE2), or null. */
  public String hiddenPile2() { for (String o : options) if (o.startsWith(HiddenHands.PILE2)) return o.substring(HiddenHands.PILE2.length()); return null; }
  /** Four armies with hidden hands: the army a draw is for (Allies sets it around its draws), else null. */
  transient String drawSeat;
  /** A card drawn for an army of side s (four armies). */
  Card drawCard(Side s, int want, String army) { String was = drawSeat; drawSeat = army; try { return draw(s, want); } finally { drawSeat = was; } }
  public int nextServiceSeq() { return lastServiceN() + 1; }
  /** The highest dice-service number used so far in this game's history (numbers taken by undone actions are not
   *  seen here; the service then says which number comes next). */
  public int lastServiceN() { int n = 0; for (Action a : history) n = Math.max(n, a.serviceN()); return n; }
  /** The action being applied came from the dice service with a number after a gap (numbers used by undone actions). */
  transient boolean serviceReroll;

  /** The game rebuilt from its actions. Rolls still to come are drawn fresh (a SecureRandom): a game reloaded after an
   *  Undo must never draw the same dice again (Issus Game 008, 0.1.84: each Undo rebuilt it on Random(0), so the rolls
   *  after it repeated those after the previous one). */
  public static Game replay(Scenario s, List<String> encoded) { return replay(s, encoded, new SecureRandom()); }
  /** A deep copy of the game as it stands (GameCopy), or null while a step is half done. */
  public Game copy() { return GameCopy.of(this); }
  /** This game replayed in full; with hidden hands as this computer sees it (its own cards known), as CCN UE (31 Dec 2026). */
  public Game again() { return againFrom(encodedHistory(), new SecureRandom()); }
  /** As again, for a record taken earlier (off the event thread). */
  public Game againFrom(List<String> h, Random rng) { HiddenHands v = hh; return v == null ? replay(scenario, h, rng) : replay(scenario, h, rng, v.copy()); }
  /** The game as it stands, the caller's own: a copy (fast), else a replay of the record. Call it where the game is
   *  changed (the event thread), then hand the copy to a worker. */
  public Game copyOrReplay() { Game c = copy(); return c != null ? c : replay(scenario, encodedHistory()); }
  public static Game replay(Scenario s, List<String> encoded, Random rng) {
    java.util.function.IntFunction<String[]> pub = HiddenHands.publishedIn(encoded);   // hidden hands, published: every card shown
    if (pub == null) return replay(s, encoded, rng, null);
    HiddenHands v = new HiddenHands("", "", true); v.opener = pub; v.omniscient = true;
    return replay(s, encoded, rng, v);
  }
  static Game replay(Scenario s, List<String> encoded, Random rng, HiddenHands view) {
    Game g = new Game(s, rng); g.hhBefore = view;
    for (String e : encoded) g.applyRecorded(Action.decode(e));
    return g;
  }
  public List<String> encodedHistory() { List<String> l = new ArrayList<>(); for (Action a : history) l.add(a.encode()); return l; }
  public void setLogListener(Consumer<String> l) { logListener = l; }

  // ------------------------------------------------------------------ public queries

  public Decision decision() {
    if (hh != null && decision != null && decision.kind == Kind.RESPOND && decision.side != null && (hh.views(this, decision.side) || epic != null)) {   // hidden hands: a reply only with the card in the seen hand (Epic team play: a Field General answering holds no card)
      List<Card> mine = hh.views(this, decision.side) ? hh.seen(hands.get(decision.side)) : Collections.<Card>emptyList();
      Decision d = decision.copyWithCards(decision.cards);
      if (!mine.contains(Card.FIRST_STRIKE)) d.options.remove("FIRST_STRIKE");
      if (!mine.contains(Card.ORDER_LIGHT)) d.options.remove("AMBUSH");
      return d;
    }
    if (hh != null && decision != null && decision.kind == Kind.EPIC_PLAY && epic != null && hh.views(this, decision.side)) {   // hidden hands, Epic: the Overall Commander's own playable cards; Pass only when none is
      Decision d = decision.copyWithCards(hh.seen(decision.cards));
      d.cards.removeIf(c -> c.isHidden() || epic.plays(this, c).isEmpty());
      if (d.cards.isEmpty() && epic.issues.isEmpty() && !d.options.contains("PASS")) d.options.add("PASS");
      if (!d.cards.isEmpty()) d.options.remove("PASS");
      d.canDecline = !d.options.isEmpty();
      return d;
    }
    if (hh != null && decision != null && decision.options.contains("SINGLE_COMBAT") && hh.views(this, decision.side)) {   // X58 hidden: called only with a Leadership card in the seen hand
      boolean lead = false; for (Card c : hh.seen(hands.get(decision.side))) if (c.group == Card.Group.LEADERSHIP) lead = true;
      if (!lead) { Decision d = decision.copyWithCards(hh.seen(decision.cards)); d.options.remove("SINGLE_COMBAT"); return d; }
    }
    if (hh != null && decision != null && decision.msg != null && "prompt.singleCombatCard".equals(decision.msg.key)) {   // X58 hidden: the Leadership card to discard, from the seen hand
      Decision d = decision.copyWithCards(hh.seen(decision.cards)); d.cards.removeIf(c -> c.group != Card.Group.LEADERSHIP); return d;
    }
    if (hh == null || decision == null || hh.seen(decision.cards) == decision.cards) return decision;
    Decision d = decision.copyWithCards(hh.seen(decision.cards));   // hidden hands: this computer's own cards as they are
    if (d.kind == Kind.PLAY_CARD && d.side != null) {   // First Strike is offered only when the seen hand has nothing else
      boolean other = false; for (Card c : d.cards) if (!c.isHidden() && c != Card.FIRST_STRIKE) other = true;
      if (other) d.cards.removeIf(c -> c == Card.FIRST_STRIKE);
    }
    return d;
  }
  /** The decision the last step answered (Undo's "whose step was it", without a replay to the step before; 0.1.137). */
  public Decision decisionBeforeLast() { return history.isEmpty() ? null : beforeLast; }
  Decision beforeLast;   // (package-private: GameCopy copies it without setAccessible, core register vassal.oneDoor)
  public Side active() { return active != null ? active : scenario.first; }
  /** A battle (or other procedure) is part-way through: leaving Manual then resumes from the start of the active side's turn. */
  public boolean halfFought() { return !procs.isEmpty(); }
  public int turn() { return turn; }
  public Phase phase() { return phase; }
  public Side winner() { return winner; }
  public boolean isDraw() { return draw; }
  public Card played() { return played; }
  public Card effectiveCard() { return effective; }
  /** The card a Counter-Attack played now by s would become (the other side's last card, mirrored), or null when it would
   *  copy nothing. Only public facts. */
  public Card counterAttackCopy(Side s) {
    Card opp = s == null ? null : lastPlayed.get(s.other());
    return opp == null || opp == Card.FIRST_STRIKE || opp == Card.COUNTER_ATTACK ? null : opp.mirrored();
  }
  /**
   * Whether a Counter-Attack held by side s has a card to show now (core standard "Last turn's cards and Counter-Attack",
   * Mark, 3 Dec 2026: "don't display out of date counterattack options ... The c/attack option is void between my card
   * play and my opponent's"): from the other side's card play until s plays its own card; void from s's own card play
   * until the other side has played its next card. Epic: on s's own turn (it issues several cards), never on the other side's.
   */
  public boolean counterAttackLive(Side s) {
    if (s == null || phase == Phase.OVER) return false;
    if (active == s) return epic != null || played == null;   // Epic: more cards may be issued this turn, each may still copy
    return epic == null && played != null;
  }
  /** What a Counter-Attack held by s would copy, as far as is known now (only when {@link #counterAttackLive}): on s's own
   *  turn the other side's last card; on the other side's turn, once it has played, the card it played (as it became). */
  public Card counterAttackPreview(Side s) {
    if (!counterAttackLive(s)) return null;
    if (active == s) return counterAttackCopy(s);
    Card opp = effective != null ? effective : played;
    return opp == null || opp == Card.FIRST_STRIKE || opp == Card.COUNTER_ATTACK ? null : opp.mirrored();
  }
  public int command(Side s) { return hands.get(s).size(); }
  /** The hand's size as shown (core standards, "A hand's size keeps the card played this turn"; Mark, 20 Nov 2026): the
   *  cards in s's hand plus the card it played from that hand this turn, until the turn's draw, so playing a card does
   *  not make the count drop by one. Epic: every card issued from the hand this turn. Only a card played counts (not one
   *  discarded by a correction or a special rule); the solo systems' cards are not played from this hand. */
  public int handShown(Side s) {
    int n = hands.get(s).size();
    if (s != active || phase == Phase.OVER || phase == Phase.END) return n;
    if (solo != null && solo.mode == Solo.Mode.CDG) return n;   // the display (Epic too)
    if (epic != null) return decision != null && decision.kind == Decision.Kind.EPIC_KEEP ? n : n + epic.playedCards.size();
    return solo == null && played != null ? n + 1 : n;
  }
  public List<Card> hand(Side s) { return Collections.unmodifiableList(hh == null ? hands.get(s) : hh.seen(hands.get(s))); }   // (hidden hands: this computer's own cards as they are)
  /** The Command cards the battle plays with, card by card (the deck as it was made: Epic's 100 cards on an Epic
   *  battlefield, less any the scenario takes out): Classic Vassal's Card Manifest. */
  public Map<Card, Integer> makeup() {
    Map<Card, Integer> m = new EnumMap<>(Card.class);
    boolean epicDeck = scenario.cols >= 20;
    for (Card c : Card.values()) { int n = epicDeck ? c.epicCount : c.count; if (n > 0) m.put(c, n); }
    for (String o : scenario.options) if (o.startsWith("DECK_REMOVE:")) for (String kv : o.substring(12).split(",")) { String[] f = kv.split("="); Card c = Card.valueOf(f[0]); m.merge(c, -(f.length > 1 ? Integer.parseInt(f[1]) : 1), Integer::sum); if (m.get(c) <= 0) m.remove(c); }
    if (Allies.wanted(this)) Allies.deckRemove(this, m);   // the four-player game takes more out
    return m;
  }
  public int deckSize() { return deck.size() + deckTop.size(); }
  public int discardSize() { return discard.size(); }
  public List<Card> discardPile() { return Collections.unmodifiableList(discard); }
  public int banners(Side s) { return banners.get(s) + (dynamicBanners() ? heldBanners(s) : 0); }
  public List<Msg> bannerLog(Side s) { return Collections.unmodifiableList(bannerLog.get(s)); }
  /** { turn won, strength of the unit eliminated (0: none) } for each banner of bannerLog(s), in the same order. */
  public List<int[]> bannerInfo(Side s) { return Collections.unmodifiableList(bannerInfo.get(s)); }
  void noteBanner(Side s, Msg why) {
    int str = 0;
    if (why != null && why.args.length > 0 && why.args[0] instanceof Msg.P && "banner.piece".equals(why.key)) { Piece p = piece(((Msg.P) why.args[0]).id); str = p.isLeader() ? 0 : Math.max(strengthAtCombat.getOrDefault(p.id, 0), strengthBeforeLoss.getOrDefault(p.id, 1)); }
    bannerInfo.get(s).add(new int[] { turn, str });
  }
  public int bannersNeeded() { return scenario.banners; }
  /** The banners a side needs: more once a reserve that raises it has been called in (410 Mons Graupius). */
  public int bannersNeeded(Side s) {
    int n = scenario.sideBanners.getOrDefault(s, scenario.banners);
    for (String o : rules()) if (o.startsWith("BANNERS:" + s + "=")) n = Integer.parseInt(o.substring(o.indexOf('=') + 1));   // X64: an optional rule's victory level
    if (option("NAMED_RAISE")) for (Piece l : pieces) if (l.side == s && l.gone && namedLeader(l)) n++;   // TT27: a named leader lost raises the side's victory by a banner
    for (Scenario.Reserve r : scenario.reserves) if (r.side == s && r.extraBanners > 0 && reserveCalled(r.group)) n += r.extraBanners;
    n += XRules.needAdjusted(this, s);   // X58: the General Retreat, the Single Combat
    return n;
  }
  /** A reserve group has been called onto the battlefield. */
  public boolean reserveCalled(String group) { for (Piece p : pieces) if (group.equals(p.reserve) && (p.hex != null || p.gone)) return true; return false; }
  public List<String> log() { return Collections.unmodifiableList(log); }
  public List<Msg> logMsgs() { return Collections.unmodifiableList(logMsgs); }
  public int overrideCount() { return overrides; }
  public String sideName(Side s) { return scenario.sideName.get(s); }
  public List<Piece> pieces() { return Collections.unmodifiableList(pieces); }
  public Piece piece(int id) { for (Piece p : pieces) if (p.id == id) return p; for (Piece p : wagons) if (p.id == id) return p; throw Action.bad(); }
  /** Baggage Wagons (Expansion 4): not in pieces (they are neither units nor leaders); see Wagons. */
  public final List<Piece> wagons = new ArrayList<>();
  public List<Piece> wagons() { return Collections.unmodifiableList(wagons); }
  public Piece wagonAt(Hex h) { if (h == null) return null; for (Piece p : wagons) if (!p.gone && h.equals(p.hex)) return p; return null; }   // no such piece: a damaged step (#129)
  public int historySize() { return history.size(); }
  public List<Face> cardDice() { return Collections.unmodifiableList(cardDice); }
  /** The section each card die was allotted to (0-2), or null: one pool. */
  public List<Integer> cardDiceSections() { return diceSec == null ? null : Collections.unmodifiableList(diceSec); }
  /** Which card dice the orders (or rallied blocks) so far take: a unit its own weight's die before a helmet, so the
   *  helmets are kept until needed; a die freed when an order is taken back. */
  public boolean[] cardDiceUsed() { return Orders.diceUsed(this); }
  /** I Am Spartacus and Rally: the symbols rolled and not yet used (light, medium, heavy, leader), or null. */
  public int[] symbolsLeft() { return symbolsLeft == null ? null : symbolsLeft.clone(); }
  /** Step i rolled dice or drew cards (hidden information revealed): Undo stops there (core Undo). */
  /** A Manual step (an override: Manual on or off, or a correction): Undo stops at it (core v0.18.0, Mark, 19 Nov 2026). */
  public boolean stepCorrection(int i) { return i >= 1 && i < history.size() && history.get(i).type == Action.Type.OVERRIDE; }
  public boolean stepRevealed(int i) { if (i < 0 || i >= history.size()) return false; Action a = history.get(i); return !a.rolls.isEmpty() || a.seed != null || (a.hiddenParts() && !a.onlyPlayedCardShown()) || stepShown.contains(i); }   // (a card play that only shows the played card: taken back, the card is hidden again; core v0.237.0)
  /** The smallest record length the player on side me may undo back to (core Undo.limit; null: solo and hot-seat). */
  public int undoLimit(Side me) { return ccue.engine.Undo.limit(history.size(), this::stepRevealed, this::stepActor, me); }
  /** The first action of the record (which game a redo list belongs to), or null. */
  public String firstAction() { return history.isEmpty() ? null : history.get(0).encode(); }
  public boolean lastStepRevealed() { return !history.isEmpty() && stepRevealed(history.size() - 1); }

  public Piece unitAt(Hex h) {
    if (h == null) return null;
    Piece wm = null;
    for (Piece p : pieces) if (!p.gone && !p.isLeader() && h.equals(p.hex)) { if (p.emplaced) { wm = p; continue; } return p; }   // X11: a unit sharing a war machine's hex is the hex's unit
    return wm;
  }
  /** X11: the emplaced war machine sharing h with another unit, or null. */
  public Piece stackedMachine(Hex h) {
    if (h == null) return null;
    Piece u = unitAt(h);
    if (u == null || u.emplaced) return null;
    for (Piece p : pieces) if (!p.gone && p.emplaced && h.equals(p.hex)) return p;
    return null;
  }
  public Piece leaderAt(Hex h) {
    if (h == null) return null;
    Piece first = null; String[] rank = null; int best = 0;
    for (Piece p : pieces) if (!p.gone && p.isLeader() && h.equals(p.hex)) {
      if (first == null) { first = p; if (pairRule == null) pairRule = XRules.pairOn(this); if (!pairRule) return p; rank = XRules.pairRank(this, p.side); if (rank == null) return p; best = XRules.pairIndex(rank, p); continue; }
      int i = XRules.pairIndex(rank, p); if (i < best) { first = p; best = i; }   // X45 LEADER_PAIR: the first named of the two
    }
    return first;
  }
  /** Every leader on h (X45 LEADER_PAIR: two may share a hex). */
  public List<Piece> leadersAt(Hex h) { return XRules.leadersAt(this, h); }
  /** LEADER_PAIR in force (worked out once). */
  transient Boolean pairRule;
  public boolean occupied(Hex h) { return unitAt(h) != null || leaderAt(h) != null; }
  public Piece attachedLeader(Piece unit) { return unit.hex == null || unit.isLeader() ? null : leaderAt(unit.hex); }
  public boolean isLoneLeader(Piece p) { return p.isLeader() && !p.gone && unitAt(p.hex) == null; }
  /** A side's pieces on the battlefield. */
  List<Piece> own(Side s) { List<Piece> l = new ArrayList<>(); for (Piece p : pieces) if (!p.gone && p.hex != null && p.side == s) l.add(p); return l; }
  List<Piece> units(Side s) { List<Piece> l = new ArrayList<>(); for (Piece p : pieces) if (!p.gone && p.hex != null && p.side == s && !p.isLeader()) l.add(p); return l; }
  /** Pieces waiting off the battlefield to enter (e.g. an ambush force). */
  public List<Piece> reserves(Side s) { List<Piece> l = new ArrayList<>(); for (Piece p : pieces) if (!p.gone && p.hex == null && p.side == s) l.add(p); return l; }
  /** An enemy unit (not a lone leader) next to this hex. */
  /** Zone rules (AT02): who=zone, where who is a side or a special unit's name; true when p is one and stands in the zone. */
  private boolean zoneRule(String key, Piece p) {
    if (p == null || p.hex == null || p.isLeader()) return false;
    for (String o : rules()) if (o.startsWith(key + ":")) {
      String[] f = o.substring(key.length() + 1).split("=");
      if (f.length < 2) continue;
      String who = f[0].replace('_', ' ');
      boolean me = who.equals(p.side.name()) || (p.special != null && p.specialIs(who));
      Set<Hex> z = scenario.zones.get(f[1].split(":")[0]);
      if (me && z != null && z.contains(p.hex)) return true;
    }
    return false;
  }
  /** CALTROPS_ZONE:who=zone (TT01): the Caltrops rule for these units while there. */
  public boolean caltropsZone(Piece p) { return zoneRule("CALTROPS_ZONE", p); }
  /** FLAGS_NONE:who=zone (AT02): all flags ignored there. */
  public boolean flagsNone(Piece p) { return zoneRule("FLAGS_NONE", p); }
  /** FLAGS_ALL:SIDE[=@army] (TT11, TT14 ambush rules): that side's units (of that army) ignore no flags in the enemy's first turn. */
  public boolean ambushTurnFlags(Piece d) { return !d.isLeader() && active != d.side && sideTurns(active) == 0 && (option("FLAGS_ALL:" + d.side) || (d.army != null && option("FLAGS_ALL:" + d.side + "=@" + d.army))); }
  /** FLAG_IGNORE_ZONE:who=zone (DG04): one flag may be ignored there. */
  public boolean flagIgnoreZone(Piece p) { return zoneRule("FLAG_IGNORE_ZONE", p); }
  /** SWORD_IGNORE:who=zone (AT02): one sword ignored there. */
  public boolean swordIgnoreZone(Piece p) { return zoneRule("SWORD_IGNORE", p); }
  /** KEPT:who=zone:n (AT02 Cadmea): the unit may not battle or leave the zone until n other units of its side are in
   *  the second zone (KEPT:who=zone:n:zone2). */
  public boolean held(Piece p) {
    if (p == null || p.hex == null || p.isLeader()) return false;
    for (String o : rules()) if (o.startsWith("KEPT:")) {
      String[] f = o.substring(5).split("=");
      String who = f[0].replace('_', ' '); String[] r = f[1].split(":");
      if (!(p.special != null && p.specialIs(who)) || !scenario.zones.getOrDefault(r[0], Collections.emptySet()).contains(p.hex)) continue;
      Set<Hex> z2 = scenario.zones.getOrDefault(r.length > 2 ? r[2] : r[0], Collections.emptySet());
      int n = 0; for (Piece u : units(p.side)) if (u != p && z2.contains(u.hex)) n++;
      if (n < Integer.parseInt(r[1])) return true;
    }
    return false;
  }
  /** Hidden pieces (AC01, BR01, TT01): unseen by the enemy, never a target, until revealed. */
  public boolean hidden(Piece p) { return p != null && p.hidden != null && !p.gone; }
  /** Reveal a hidden piece, with its leader or unit on the hex, and every piece of its group (hidden=group). */
  void reveal(Piece p) {
    if (!hidden(p)) return;
    String grp = p.hidden;
    List<Piece> l = new ArrayList<>();
    for (Piece q : pieces) if (q.hidden != null && !q.gone && q.side == p.side && (q == p || (!grp.equals("#") && grp.equals(q.hidden)) || (q.hex != null && q.hex.equals(p.hex)))) l.add(q);
    if (!l.isEmpty()) shown();   // no undo past a hidden piece shown
    for (Piece q : l) { q.hidden = null; if (q.hex != null) log("log.revealed", Msg.p(q), q.hex); }
  }
  /** DISCOVER:side (TT01): an enemy unit moved from one hex to another (n hexes): hidden pieces next to where it ended, or next to every way
   *  it could have gone, are discovered (TT01: "moving into or through an adjacent hex"). */
  void discover(Piece m, Hex from, Hex to, int n) {
    if (m.isLeader() || from == null || to == null || !option("DISCOVER:" + m.side.other())) return;   // TT01 names it; AC01, AC03, BR01 stay hidden until they move or battle
    for (Piece q : new ArrayList<>(pieces)) {
      if (!hidden(q) || q.side == m.side || q.hex == null) continue;
      if (board.adjacent(to, q.hex) || !Moves.avoids(this, m, from, to, n, q.hex)) reveal(q);
    }
  }
  boolean adjacentEnemyUnit(Hex h, Side s) { for (Hex n : board.neighbours(h)) { Piece u = unitAt(n); if (u != null && u.side != s) return true; } return false; }
  /** Any enemy piece (unit or lone leader) next to this hex. */
  boolean adjacentEnemy(Hex h, Side s) { for (Hex n : board.neighbours(h)) { Piece u = unitAt(n), l = leaderAt(n); if ((u != null && u.side != s) || (u == null && l != null && l.side != s)) return true; } return false; }

  /** Where an ordered piece may move now (destination -> hexes moved). */
  /** The rule that bars a unit's move to a hex (an i18n key, "why.far:N" with the allowance), or null. */
  public String whyNot(Piece p, Hex want) { return Moves.whyNot(this, p, want); }
  /** Why the rules refuse this unit an attack on that hex ("why.range:2"), or null (core RulesNote). */
  public String whyNoAttack(Piece p, Hex h) { return Combat.whyNoAttack(this, p, h); }
  public String whyNoBattle(Piece p) { return Combat.whyNoBattle(this, p); }
  public Map<Hex, Integer> destinations(Piece p) { return Moves.canMove(this, p) ? Moves.destinations(this, p) : Collections.emptyMap(); }
  /** The Movement signs for moving p to one of its destinations: {stops there, could not battle after} (nothing changed). */
  public boolean[] moveSigns(Piece p, Hex to, int n) { return Moves.signs(this, p, to, n); }
  /** The order on this piece may still be taken back (UNORDER), re-opening the orders if need be. */
  public boolean canUnorder(Piece p) { return Orders.canUnorder(this, p); }
  /** EPIC_SIM: may this order be taken back, under its own card (which need not be the one being ordered)? */
  public boolean canUnorderAny(Piece p) { return Orders.canUnorderFor(this, p); }
  /** EPIC_SIM: the cards that could give this piece a spare order now (movement, or combat before the first battle). */
  public List<Epic.Issue> spareTargets(Piece p) { return Orders.spareTargets(this, p); }
  /** The unit may leave the battlefield now for banners (MOVE|id|OFF). */
  public boolean canExit(Piece p) { return Moves.canExit(this, p); }
  /** What an ordered unit may battle now. */
  /** Rolling Fire paths open to this unit now (option ROLLING_FIRE:side; ATTACK|id|ROLLING|h1|h2|h3). */
  public List<List<Hex>> rollingPaths(Piece p) { return phase == Phase.COMBAT ? Combat.rollingPaths(this, p) : Collections.emptyList(); }
  public List<Hex> targets(Piece p) { return phase == Phase.COMBAT ? Combat.targets(this, p) : Collections.emptyList(); }
  /** Battle dice the unit would roll against this target now (before any Evade or First Strike), for the UI. */
  public int previewDice(Piece a, Hex t) {
    Piece d = Combat.enemyAt(this, t, a.side); if (d == null) return 0;
    Combat.Strike s = new Combat.Strike(new Combat.Seq(), a, d, Board.distance(a.hex, t) > 1 ? Combat.Strike.Type.RANGED : Combat.Strike.Type.CLOSE);
    return Math.max(0, s.dice(this, a, d));
  }

  // ------------------------------------------------------------------ action entry

  /** Apply a fresh local action (randomness is generated and recorded). Throws IllegalArgumentException if illegal. */
  public void apply(Action a) {
    if (!a.rolls.isEmpty()) throw new IllegalArgumentException("Fresh actions carry no randomness");
    applyRecorded(a);
  }

  /** Apply an action that may carry recorded randomness (from the network, a log or a save). */
  public void applyRecorded(Action a) {
    List<String> before = encodedHistory();
    // hidden hands: a step that waits for the dealer (a HiddenHands.Need) is put back from a copy taken now, not by a
    // replay of the whole game, which on a big board (Philippi) took minutes late in the battle, on every card drawn
    Game snap = hh != null && !noRestore ? GameCopy.of(this) : null;
    try {
      current = a; a.resetDraws();
      if (a.prov == 'P') {
        String[] f = a.proof == null ? new String[0] : a.proof.split(":");
        if (f.length != 3 || !Fair.seed(f[0], f[1], a.core()).equals(a.seed)) throw new IllegalArgumentException("Secure roll does not check out");
        String head = chainHeads.getOrDefault(f[2], f[2]);
        if (Fair.stepsTo(f[1], head, Fair.CHAIN) < 0) throw new IllegalArgumentException("Secure roll does not check out");
        chainHeads.put(f[2], f[1]);
      }
      serviceReroll = false;
      if (a.prov == 'S') {   // from the dice service: proof "n:signature" over this game's id, n, the action's own fingerprint and the seed
        String gid = diceGame();
        if (gid == null && a.type == Action.Type.CONCEDE && "START".equals(a.arg(0))) for (String o : a.args) if (o.startsWith("DICE:")) gid = o.substring(5);
        int n = a.serviceN(), last = lastServiceN();
        String sig = a.proof == null || a.proof.indexOf(':') < 0 ? "" : a.proof.substring(a.proof.indexOf(':') + 1);
        // numbers only go up; a jump means numbers were used by actions later undone (shown as a re-roll)
        boolean ok = gid != null && n > last && (last > 0 || n == 1) && signed(Fair.serviceMessage(gid, n, Fair.actionHash(a.core()), a.seed), sig);
        if (!ok) throw new IllegalArgumentException("Dice service roll does not check out");
        serviceReroll = n > last + 1;
      }
      Side actor = actorOf(a); int atTurn = turn; Phase atPhase = phase; Decision was = decision; shownNow = false;
      if (hh != null) hh.begin(this, a);   // hidden hands: the service's deals checked, revealed cards turned up
      dispatch(a);
      pump();
      if (dynamicBanners() && phase != Phase.OVER) { checkVictory(); if (phase == Phase.OVER) pump(); }   // held objectives count at once
      if (hh != null) { hh.end(this); if (hh.unusedNow > 0) log("log.handsUnused", hh.unusedNow); hh.moved(a); }   // hidden hands: every deal used, every card that left its owner's hand shown
      history.add(a); stepActor.add(actor); stepTurn.add(atTurn); stepPhase.add(atPhase); if (shownNow) stepShown.add(history.size() - 1); beforeLast = was;
    } catch (RuntimeException ex) {
      if (!noRestore) { if (snap != null && ex instanceof HiddenHands.Need) restoreFrom(snap, hh != null ? hh : hhBefore); else restore(before); }   // a lesson (LessonGame) rebuilds itself: its hands are not the scenario's
      throw ex instanceof IllegalArgumentException ? ex : new IllegalArgumentException(ex.toString(), ex);
    } finally { current = null; }
  }

  /** A tutorial lesson's game (LessonGame): a refused action is not undone here by a replay of the scenario, which would
   *  deal other hands; the lesson rebuilds the game itself. */
  public boolean noRestore;
  /** Put the game back as it was (after a rejected action): replay, then take every field of the replayed game. */
  private void restore(List<String> enc) {
    HiddenHands oldHh = hh != null ? hh : hhBefore;
    restoreFrom(replay(scenario, enc, new SecureRandom(), oldHh), oldHh);
  }
  /** Take every field of g (a replay, or a copy taken before the step). */
  private void restoreFrom(Game g, HiddenHands oldHh) {
    try {
      for (Field f : Game.class.getDeclaredFields()) {
        int m = f.getModifiers();
        if (Modifier.isStatic(m)) continue;
        String n = f.getName();
        if (n.equals("scenario") || n.equals("board") || n.equals("rng") || n.equals("current") || n.equals("logListener") || n.startsWith("steer")) continue;   // (the game's own fields: no setAccessible needed here)
        Object v = f.get(g);
        if (!Modifier.isFinal(m)) { f.set(this, v); continue; }
        Object mine = f.get(this);
        if (mine instanceof Collection) { ((Collection<Object>) mine).clear(); ((Collection<Object>) mine).addAll((Collection<?>) v); }
        else if (mine instanceof Map) { ((Map<Object, Object>) mine).clear(); ((Map<Object, Object>) mine).putAll((Map<?, ?>) v); }
      }
    } catch (IllegalAccessException e) { throw new IllegalStateException(e); }
    board.copyTerrain(g.board);
    if (hh != null) hh.keep(oldHh);   // hidden hands: this computer's key and side stay
  }

  /** Steering for a game rebuilt from another module's log (ccaue.legacy.V4Replay; null in play): the card the next draw
   *  should take and the face the next die should show, as that log has them. A steered draw is recorded as the
   *  action's roll, so the game replays without the steering (and without any seed). */
  public transient java.util.function.Supplier<Card> steerCard;
  public transient java.util.function.Supplier<Face> steerDie;
  /** An import: the roll stops short here (the log's players rolled fewer dice than the rules give). */
  public transient java.util.function.BooleanSupplier steerNone;
  /** The dice an imported log's players left unrolled, so far, and the rules' count of the last such roll (the story flags it). */
  public transient int shortDice, shortOf;
  /** While steering, every draw is recorded (the wish or, without one, the game's own generator). */
  public transient boolean steering;
  int rand(int n) { return rand(n, null); }
  int rand(int n, java.util.function.IntSupplier wish) { return rand(n, wish, false); }
  /** none: the value n may stand for "no die" (an imported log whose players rolled fewer dice than the rules give: the
   *  film shows the dice they rolled, Mark, 29 Nov 2026: "I thought I saw 3 in that clip"). Only an import asks for it. */
  int rand(int n, java.util.function.IntSupplier wish, boolean none) {
    if (steering && current != null && current.rollCursor >= current.rolls.size()) {
      if (none && steerNone != null && steerNone.getAsBoolean()) { current.rolls.add(n); current.rollCursor++; return n; }
      int w = wish == null ? -1 : wish.getAsInt();
      // (no wish: the action's own seed if it carries one, a UE player's step in a live v4.3 reading, ccaue.legacy.V4Replay.live)
      int v = w >= 0 && w < n ? w : current.seed != null ? current.next(n) : rng.nextInt(n);
      current.rolls.add(v); current.rollCursor++;
      return v;
    }
    int v;
    if (current != null && current.rollCursor < current.rolls.size()) {
      v = current.rolls.get(current.rollCursor++);
      if (none && v == n) return v;
      if (v < 0 || v >= n) throw new IllegalArgumentException("Recorded random value out of range");
    } else if (current != null && (current.seed != null || options.contains(SEEDED))) {
      if (current.seed == null) { byte[] b = new byte[32]; for (int i = 0; i < 32; i++) b[i] = (byte) rng.nextInt(256); current.withSeed('L', Fair.hex(b), null); }
      current.drew = true;
      v = current.next(n);
    } else {
      v = rng.nextInt(n);
      if (current != null) { current.rolls.add(v); current.rollCursor++; }
    }
    return v;
  }
  /** Hexes a unit retreats for each flag (the scenario's rules included). */
  public int retreatHexes(Piece u) { return XRules.retreatHexes(this, u); }
  Face rollDie() { return Face.DIE[rand(6, () -> { Face f = steerDie == null ? null : steerDie.get(); return f == null ? -1 : f.ordinal(); })]; }
  /** A roll of n dice; an imported log's short roll has fewer (rand's none). */
  List<Face> rollDice(int n) {
    List<Face> l = new ArrayList<>();
    for (int i = 0; i < n; i++) { int v = rand(6, () -> { Face f = steerDie == null ? null : steerDie.get(); return f == null ? -1 : f.ordinal(); }, true); if (v < 6) l.add(Face.DIE[v]); else { shortDice++; shortOf = n; } }
    return l;
  }
  /** A roll shown to the players; rolls not made for hits record no hit faces (results recording). */
  Roll showRoll(Side s, Msg title, List<Face> f, int target) { Roll r = new Roll(s, title, f, target); r.hitFaces = EnumSet.noneOf(Face.class); rolls.add(r); return r; }

  void log(String key, Object... args) { log(new Msg(key, args)); }
  void log(Msg m) {
    String s; Text.PLAIN.set(Boolean.TRUE); try { s = Text.EN.render(this, m); } finally { Text.PLAIN.set(Boolean.FALSE); }
    logMsgs.add(m); log.add(s); logStep.add(current != null ? history.size() : -1);
    logMark.add(current != null && current.drew ? (current.secured() ? (serviceReroll ? 'R' : 'S') : 'U') : ' ');
    if (logListener != null) logListener.accept(s);
  }
  /** The history step that wrote log line i, or -1 (#183, from CCN UE). */
  public int logStep(int i) { return i < logStep.size() ? logStep.get(i) : -1; }
  /** The side whose action a history step was, or null. */
  /** The phase step was taken in (null outside the record). */
  public Phase stepPhase(int step) { return step >= 0 && step < stepPhase.size() ? stepPhase.get(step) : null; }
  public int stepTurn(int step) { return step >= 0 && step < stepTurn.size() ? stepTurn.get(step) : -1; }
  public Side stepActor(int step) { return step >= 0 && step < stepActor.size() ? stepActor.get(step) : null; }
  Side actorOf(Action a) {
    if (a.type == Action.Type.OVERRIDE && !a.args.isEmpty()) { try { return a.side(0); } catch (RuntimeException e) { } }
    return decision != null ? decision.side : null;
  }
  /** A history step's index as the battle log and the Dice record show it ("t4.57": turn 4, step 57; core standards "Dice record"), or null. */
  public String stepIndex(int step) { return step < 0 || step >= stepTurn.size() ? null : "t" + stepTurn.get(step) + "." + step; }
  /** The Fair Play service's roll number of a history step, or 0 (not rolled through the service). */
  public int serviceNAt(int step) { if (step < 0 || step >= history.size()) return 0; Action a = history.get(step); return a.prov == 'S' ? a.serviceN() : 0; }
  /** How a history step's dice or draw were secured: ' ' none rolled or drawn, 'S' secured (service or both players), 'L' not secured. */
  public char randomAt(int step) { if (!stepRevealed(step)) return ' '; return history.get(step).secured() ? 'S' : 'L'; }
  public char logMark(int i) { return i < logMark.size() ? logMark.get(i) : ' '; }
  public boolean secureGame() { for (Action a : history) if (a.secured()) return true; return false; }
  public String en(Msg m) { return Text.EN.render(this, m); }
  Decision dec(Kind k, Side s, String key, Object... args) {
    if (k == Kind.GAME_OVER && allies != null && !allies.resulted) { allies.resulted = true; allies.result(this); }   // four players: each player's total
    Msg m = new Msg(key, args); return new Decision(k, s, m, en(m));
  }
  GameError err(String key, Object... args) { Msg m = new Msg(key, args); return new GameError(m, en(m)); }
  void need(boolean ok, String key, Object... args) { if (!ok) throw err(key, args); }

  // ------------------------------------------------------------------ dispatch

  private void dispatch(Action a) {
    if (a.type == Action.Type.CONCEDE && "START".equals(a.arg(0))) {
      for (int i = 1; i < a.args.size(); i++) options.add(a.args.get(i));
      doStart(); return;
    }
    if (a.type == Action.Type.OVERRIDE) { Overrides.apply(this, a); return; }
    if (a.type == Action.Type.NOTE) { note(a); return; }
    if (a.type == Action.Type.CONCEDE) {
      Side s = a.side(0); winner = s.other(); phase = Phase.OVER; endReason = "concession";
      log("log.concedes", s, winner); decision = dec(Kind.GAME_OVER, null, "prompt.gameOver"); procs.clear();
      return;
    }
    need(decision != null && phase != Phase.OVER, "err.gameOver");
    if (!procs.isEmpty()) { need(procs.peek().accept(this, a), "err.notLegalNow"); return; }
    switch (decision.kind) {
      case PLAY_CARD:
        if (a.type == Action.Type.CHOOSE_CARD && a.arg(0) != null && a.arg(0).startsWith("ENTRY:")) {   // JD22: the secret entry hex
          Scenario.Reserve sr = null; for (Scenario.Reserve r : scenario.reserves) if (r.secret && r.side == active && secretEntry(r) == null) sr = r;
          need(sr != null && sr.hexes.contains(Board.parse(a.arg(0).substring(6))), "err.notLegalNow");
          scored.add("entry:" + sr.group + ":" + Board.parse(a.arg(0).substring(6))); scored.add("entryChosen:" + sr.group);
          turnCards(); break;
        }
        if (a.type == Action.Type.CHOOSE_CARD && a.arg(0) != null && a.arg(0).startsWith("GOTELL:")) {   // MM01: a light unit sent off
          Piece u = piece(Integer.parseInt(a.arg(0).substring(7)));
          need(u != null && goTell().contains(u), "err.notLegalNow");
          removeNoBanner(u, "log.goTell"); turnCards(); break;
        }
        if (a.type == Action.Type.CHOOSE_CARD && a.arg(0) != null && a.arg(0).startsWith("GROUP:")) {   // JD68: the group the roll brings
          Scenario.Reserve pr = null; for (Scenario.Reserve r : scenario.reserves) if (r.pool != null && r.side == active && scored.contains("poolWin:" + r.pool) && poolLeft(r.pool).contains(r) && r.group.equals(a.arg(0).substring(6))) pr = r;
          need(pr != null, "err.notLegalNow");
          String pool = pr.pool; scored.remove("poolWin:" + pool); scored.removeIf(x -> x.startsWith("poolStart:" + pool + ":")); scored.add("poolStart:" + pool + ":" + (sideTurns(active) + 2));
          scored.add("arrive:" + pr.group); log("log.arrive", active, pr.group.replace('_', ' '));
          if (!placeFollowersNext()) turnCards();
          break;
        }
        for (Scenario.Reserve r : scenario.reserves) if (r.pool != null && r.side == active && scored.contains("poolWin:" + r.pool)) need(false, "err.notLegalNow");
        for (Scenario.Reserve r : scenario.reserves) if (r.secret && r.side == active && secretEntry(r) == null) need(false, "err.notLegalNow");
        if (a.type == Action.Type.CHOOSE_CARD && ("FIRST_CHARGE".equals(a.arg(0)) || "FIRST_CONCEDE".equals(a.arg(0)))) { need(firstChoiceOpen(), "err.notLegalNow"); firstChoose("FIRST_CHARGE".equals(a.arg(0))); break; }   // JD31
        if (firstChoiceOpen()) need(false, "err.notLegalNow");   // JD31: choose first
        if (a.type == Action.Type.CHOOSE_CARD && "TURN_FIGHT".equals(a.arg(0))) { need(turnFightOpen(), "err.notLegalNow"); turnFight(); turnCards(); break; }   // JD149
        if (a.type == Action.Type.CHOOSE_CARD && "ARRIVE".equals(a.arg(0))) { Scenario.Reserve r = arrivals(); need(r != null, "err.notLegalNow"); scored.add("arrive:" + r.group); log("log.arrive", active, r.group.replace('_', ' ')); if (r.skip) scored.add("skipTurn:" + turn); wakeAfter(); if (!placeFollowersNext()) turnCards(); break; }   // JD110
        if (a.type == Action.Type.CHOOSE_CARD && "DEVOTIO".equals(a.arg(0))) { need(!devotioLeaders().isEmpty(), "err.notLegalNow"); push(new Devotio()); break; }   // JD19, JD23
        if (a.type == Action.Type.CHOOSE_CARD && "PASS".equals(a.arg(0))) { XRules.pass(this); break; }   // X02
        if (a.type == Action.Type.CHOOSE_CARD && "SKIP_CARD".equals(a.arg(0))) { need(decision != null && decision.options.contains("SKIP_CARD"), "err.notLegalNow"); log("log.secondSkip", active); endTurn(); break; }   // X50: no second card
        if (a.type == Action.Type.CHOOSE_CARD && "REINF".equals(a.arg(0))) { XRules.reinf(this); break; }   // X68
        if (a.type == Action.Type.CHOOSE_CARD && "ENTER".equals(a.arg(0))) { XRules.enter(this); break; }   // X57
        if (a.type == Action.Type.CHOOSE_CARD && "RESERVE".equals(a.arg(0))) { XRules.reserve(this); break; }   // X09
        if (a.type == Action.Type.CHOOSE_CARD && "CAVMOVE".equals(a.arg(0))) { XRules.cavMove(this); break; }   // X12
        if (a.type == Action.Type.CHOOSE_CARD && "MARCH".equals(a.arg(0))) { XRules.march(this); break; }   // X12
        if (a.type == Action.Type.CHOOSE_CARD && "TRICK".equals(a.arg(0))) { XRules.trick(this); break; }   // X12
        if (a.type == Action.Type.CHOOSE_CARD && "PANIC".equals(a.arg(0))) { XRules.panic(this); break; }   // X40
        if (a.type == Action.Type.CHOOSE_CARD && "GEN_RETREAT".equals(a.arg(0))) { XRules.genRetreatStart(this); break; }   // X58
        if (a.type == Action.Type.CHOOSE_CARD && "SINGLE_COMBAT".equals(a.arg(0))) { XRules.singleCombatStart(this); break; }   // X58
        if (a.type == Action.Type.CHOOSE_CARD && "EL_PANIC".equals(a.arg(0))) { XRules.elPanic(this); break; }   // X73
        if (a.type == Action.Type.CHOOSE_CARD && "REPLACE".equals(a.arg(0))) { XRules.replace(this); break; }   // X18
        if (a.type == Action.Type.CHOOSE_CARD && "PAUSE".equals(a.arg(0))) { XRules.pause(this); break; }   // X22
        need(a.type == Action.Type.PLAY_CARD, "err.playCard"); playCard(a.card(0)); break;
      case PLACE_LEADER: placeLeader(a); break;
      case CHAMPION_BLOCK: championBlock(a); break;
      case SOLO_FLIP: solo.acceptFlip(this, a); break;
      case EPIC_PLAY: case EPIC_INITIATIVE: case EPIC_KEEP: case EPIC_ALLOT: epic.accept(this, a); break;
      case ALLY: need(allies != null, "err.notLegalNow"); allies.accept(this, a); break;
      case SOLO_KEEP: solo.acceptKeep(this, a); endTurn(); break;
      case SOLO_FIRST_STRIKE: solo.acceptPo3Strike(this, a); break;
      case ORDER: Orders.accept(this, a); break;
      case MOVE:
        if ((a.type == Action.Type.ORDER || a.type == Action.Type.UNORDER) && Orders.spareWindow(this)) { Orders.spare(this, a); break; }   // EPIC_SIM: a spare order, or one taken back
        if (a.type == Action.Type.MOVES_DONE) { need(epic == null || epic.retireDone(this), "err.mustRetire"); Moves.done(this); break; }
        if (a.type == Action.Type.UNORDER) { Orders.reopen(this, a); break; }
        need(a.type == Action.Type.MOVE, "err.moveOrFinish");
        if ("OFF".equals(a.arg(1))) { Moves.exit(this, piece(a.intArg(0))); if (phase != Phase.OVER) Moves.decision(this); break; }
        if ("KNOCK".equals(a.arg(1))) { XRules.knockRampart(this, piece(a.intArg(0))); Moves.decision(this); break; }   // JB17: a rampart knocked down
        if ("DIG".equals(a.arg(1)) && XRules.canDigRampart(this, piece(a.intArg(0)))) { XRules.digRampart(this, piece(a.intArg(0))); break; }   // X26: a Roman rampart dug
        if ("DIG".equals(a.arg(1))) { XRules.dig(this, piece(a.intArg(0))); Moves.decision(this); break; }   // X68
        if ("TESTUDO".equals(a.arg(1))) { Siege.testudo(this, piece(a.intArg(0))); Moves.decision(this); break; }   // GC04
        Moves.move(this, piece(a.intArg(0)), a.hex(1));
        break;
      case COMBAT:
        if ((a.type == Action.Type.ORDER || a.type == Action.Type.UNORDER) && Orders.spareWindow(this)) { Orders.spare(this, a); break; }   // EPIC_SIM: movement opens again for a spare order
        if (a.type == Action.Type.COMBAT_DONE) { Combat.finish(this); break; }
        if (a.type == Action.Type.DECLINE) { Combat.cancelSecond(this, a); break; }
        if (a.type == Action.Type.UNORDER) { Orders.reopen(this, a); break; }
        need(a.type == Action.Type.ATTACK, "err.battleOrFinish");
        if ("ROLLING".equals(a.arg(1))) { List<Board.Hex> path = new ArrayList<>(); for (int i = 2; i < a.args.size(); i++) path.add(a.hex(i)); Combat.declareRolling(this, piece(a.intArg(0)), path); break; }   // 210: ATTACK|id|ROLLING|h1|h2|h3
        Combat.declare(this, piece(a.intArg(0)), a.hex(1));
        break;
      default: throw new IllegalArgumentException("Unexpected action " + a);
    }
  }

  /** Table notes (team play): a Field General reports he has finished; a player takes an empty seat or returns to his
   *  own (hot seat). They change nothing in the game. */
  /** A dice-service signature, checked once a session (Ed25519 is slow; a replay checked every one again: CCA 0.1.129,
   *  28% of a long game's replay). Only good signatures are kept. */
  static boolean signed(String message, String sig) {
    String k = message + "|" + sig;
    if (SIGNED.contains(k)) return true;
    boolean ok = Fair.serviceSigned(message, sig);
    if (ok) SIGNED.add(k);
    return ok;
  }
  private static final Set<String> SIGNED = java.util.concurrent.ConcurrentHashMap.newKeySet();
  private void note(Action a) {
    if (a.args.size() == 8 && "DICE".equals(a.arg(0))) {   // a secure roll that failed its check or went unanswered (0.1.129): said in the log
      Side s = a.side(1); String who = a.arg(3), turnNo = a.arg(6);
      Object what = Msg.k("log.dice.what." + ("battle".equals(a.arg(4)) ? "battle" : "other"));
      if ("SILENT".equals(a.arg(2))) log("log.dice.silent", s, who, what, turnNo);
      else if ("REDONE".equals(a.arg(2))) log("log.dice.redone", s, what, turnNo, who);
      else { need("BAD".equals(a.arg(2)) && a.arg(5).matches("[a-zA-Z]+"), "err.notLegalNow"); log("log.dice.bad", s, who, what, turnNo, Msg.k("log.dice.why." + a.arg(5))); }
      return;
    }
    need(a.args.size() >= 3 && turn > 0, "err.notLegalNow");
    Side s = a.side(1);
    switch (a.arg(0)) {
      case HiddenHands.PUBLISH:   // hidden hands: the game over, every card published (either computer may record it)
        need(hh != null && phase == Phase.OVER, "err.notLegalNow");
        if (!hh.published) { hh.publish(this, a.arg(2)); log("log.handsPublished"); }
        break;
      case "READY": need(a.arg(2).length() == 1 && "OLCRF".contains(a.arg(2)), "err.notLegalNow"); log("log.seatReady", s, Msg.k("seat.pos." + a.arg(2))); break;
      case "VISIT": {   // the Overall Commander's one talk a turn (Epic Ancients II, section 3)
        need(s == active && a.arg(2).length() == 1 && "LCRF".contains(a.arg(2)) && !option("HISTORICAL_COMMAND") && visits.getOrDefault(s, -1) != turn, "err.notLegalNow");
        visits.put(s, turn);
        log("log.visit", s, Msg.k("seat.pos." + a.arg(2))); break;
      }
      case "SEAT": need(a.args.size() == 5 && a.arg(4).length() == 1 && "OLCRF".contains(a.arg(4)), "err.notLegalNow");
        log(a.arg(3).equals(a.arg(4)) ? "log.seatBack" : "log.seatTaken", s, a.arg(2), Msg.k("seat.pos." + a.arg(4))); break;
      default: throw err("err.notLegalNow");
    }
  }
  /** The turn in which each side's Overall Commander last rode out to a Field General (VISIT note). */
  final EnumMap<Side, Integer> visits = new EnumMap<>(Side.class);
  public boolean visitedThisTurn(Side s) { return visits.getOrDefault(s, -1) == turn; }
  /** Hot seats taken (from the notes): player -> position, per side (a player back in his own seat is not listed). */
  public Map<String, String> hotSeats() {
    Map<String, String> m = new LinkedHashMap<>();
    for (Action a : history) if (a.type == Action.Type.NOTE && a.args.size() == 5 && "SEAT".equals(a.arg(0))) {
      String key = a.arg(1) + "|" + a.arg(2);
      if (a.arg(3).equals(a.arg(4))) m.remove(key); else m.put(key, a.arg(4));
    }
    return m;
  }

  /** Run pending procedures until one needs input; then fall back to the phase decision. */
  void pump() {
    while (!procs.isEmpty() && phase != Phase.OVER) {
      Proc p = procs.peek();
      Decision d = p.run(this);
      if (phase == Phase.OVER) break;
      if (procs.peek() != p) continue;          // a child procedure was pushed: run it first
      if (d != null) { decision = d; return; }
      procs.pop();
    }
    if (phase == Phase.OVER) { procs.clear(); decision = draw ? dec(Kind.GAME_OVER, null, "prompt.draw") : dec(Kind.GAME_OVER, null, "prompt.wins", winner); return; }
    if (procs.isEmpty()) { phaseDecision(); if (!procs.isEmpty()) pump(); }   // a turn that ended there may start with a step (310's dice orders)
  }

  // ------------------------------------------------------------------ turn sequence

  private void doStart() {
    need(turn == 0, "err.alreadyStarted");
    if (board.isEpic()) epic = new Epic();
    solo = Solo.of(this);
    boolean hhNew = false;
    if (options.contains(HiddenHands.OPTION) && hh == null) {   // hidden hands: the service deals from here on
      need(diceGame() != null && HiddenHands.supported(this), "err.notLegalNow");
      hh = new HiddenHands(Fair.SERVICE_MODULE, diceGame(), true); if (options.contains(HiddenHands.ROLLS)) hh.rolls = 0; hh.keep(hhBefore); hhNew = true;
    }
    allies = Allies.of(this);
    if (hhNew) {   // (the opening deals read once the armies are known)
      if (allies != null) { need(options.contains(HiddenHands.ARMIES), "err.notLegalNow"); hh.armies(allies, hiddenPile2()); }
      hh.begin(this, current);
    }
    if (solo != null) solo.deal(this);
    else if (allies != null) allies.deal(this);   // four players: each army its own hand, at random (no Line Command given)
    else for (Side s : Side.values()) {
      int n = baseCards(s);
      for (String o : rules()) if (o.startsWith("START_CARD:" + s + "=")) for (String cn : o.substring(o.indexOf('=') + 1).split(",")) { Card c = Card.valueOf(cn); if (hh != null && options.contains(HiddenHands.RULES)) { hands.get(s).add(hh.startCard(s, c)); deck.remove(deck.size() - 1); n--; } else if (deckFor(s).remove(c)) { hands.get(s).add(c); n--; } }   /* X12: =LINE_COMMAND,LINE_COMMAND */   // AC19: the Romans start with a Line Command card (one of their hand)
      for (int i = 0; i < n; i++) hands.get(s).add(drawCard(s, n - i));
    }
    XRules.startHands(this);   // X02: no I Am Spartacus in a starting hand
    if (scenario.date.isEmpty()) log("log.scenarioName", Msg.k("@scen.name")); else log("log.scenario", Msg.k("@scen.name"), Msg.k("@scen.date"));
    for (int i = 0; i < scenario.specialRules.size(); i++) log("log.specialRule", Msg.k("@scen.rule." + (i + 1)));
    if (!scenario.optionals.isEmpty() && options.contains(OPTIONAL_RULES)) log("log.optionalRulesOn");
    if (option(TOUCH_MOVE)) log("log.optTouchMove");
    if (confirmRolls()) log("log.optConfirmRolls");
    if (Seats.players(this) > 2 && allies == null) { log("log.teamGuide", Seats.players(this)); if (option("HISTORICAL_COMMAND")) log("log.teamHistorical"); }
    for (String o : options) if (o.startsWith(Starter.BY)) {   // who pressed Start (games from 0.1.27; #30)
      String[] b = o.substring(Starter.BY.length()).split(":", 3);
      if (b.length < 3) break;
      Side by; try { by = Side.valueOf(b[0]); } catch (RuntimeException e) { throw Action.bad(); }   // #129
      String who = b[2].isEmpty() ? "?" : b[2];
      if (allies != null && !b[1].isEmpty()) log("log.startedBySeat", who, by, allies.seatArmy(by, b[1].charAt(0) == 'F' ? 1 : 0));   // four players: the commander's name
      else if (Seats.players(this) > 2) log("log.startedBySeat", who, by, Msg.k("ui.seat." + b[1])); else log("log.startedBy", who, by);
      break;
    }
    XRules.campBuildStart(this);   // JB19: the banners held until the camp is built
    active = scenario.first; turn = 1;
    preCheck();   // JD109: the ox carts
    turnFightStart();   // JD149
    if (option("FIRST_BY_LEADERS")) firstByLeaders();   // 407 Medway
    XRules.firstRoll(this);   // X13: a die each, the higher moves first
    if (scenario.champions > 0) { championsBattle(); if (championBlockNext()) return; }
    XRules.setupMove(this);   // KP03: an alternate set-up
    XRules.freeSetup(this);   // X31: the optional free set-up
    XRules.zoneSetup(this);   // JB21: each army set up in its zones
    if (!placeLeaderNext()) { XRules.redeployDone(this); turnStart(); }
  }
  /** Champion blocks each side still has to add to its hoplite units after the Battle of Champions. */
  final EnumMap<Side, Integer> championsLeft = new EnumMap<>(Side.class);
  /** Hoplite units that have had a champion block (one each). */
  final Set<Integer> championed = new TreeSet<>();
  /** Expansion 6, Battle of Champions: both sides roll two dice together until one side has two or fewer champions; a
   *  blue triangle or a sword kills an enemy champion, and two flags disgrace one. More survivors move first. */
  private void championsBattle() {
    int top = scenario.champions, bottom = scenario.champions, round = 0;
    log("log.championsStart", scenario.champions);
    while (top > 2 && bottom > 2 && round++ < 200) {
      List<Face> t = rollDice(2), b = rollDice(2);
      int hitB = 0, hitT = 0;
      for (Face f : t) if (f == Face.MEDIUM || f == Face.SWORD) hitB++;
      if (t.get(0) == Face.FLAG && t.get(1) == Face.FLAG) hitB++;
      for (Face f : b) if (f == Face.MEDIUM || f == Face.SWORD) hitT++;
      if (b.get(0) == Face.FLAG && b.get(1) == Face.FLAG) hitT++;
      top = Math.max(0, top - hitT); bottom = Math.max(0, bottom - hitB);
      showRoll(Side.TOP, Msg.of("roll.champions"), t, -1); showRoll(Side.BOTTOM, Msg.of("roll.champions"), b, -1);
      log("log.championsRound", Side.TOP, Msg.dice(t), Side.BOTTOM, Msg.dice(b), top, bottom);
    }
    Side first = top > bottom ? Side.TOP : bottom > top ? Side.BOTTOM : scenario.championsTie;
    active = first;
    championsLeft.put(Side.TOP, top); championsLeft.put(Side.BOTTOM, bottom);
    log("log.championsEnd", Side.TOP, top, Side.BOTTOM, bottom, first);
  }
  /** 407 Medway (option FIRST_BY_LEADERS): both sides roll dice equal to their Command; the most Leader symbols moves
   *  first; a tie rolls again. */
  private void firstByLeaders() {
    for (int round = 0; round < 200; round++) {
      List<Face> t = rollDice(baseCards(Side.TOP)), b = rollDice(baseCards(Side.BOTTOM));
      int nt = 0, nb = 0; for (Face f : t) if (f == Face.LEADER) nt++; for (Face f : b) if (f == Face.LEADER) nb++;
      showRoll(Side.TOP, Msg.of("roll.firstMove"), t, -1); showRoll(Side.BOTTOM, Msg.of("roll.firstMove"), b, -1);
      log("log.firstMoveRoll", Side.TOP, Msg.dice(t), nt, Side.BOTTOM, Msg.dice(b), nb);
      if (nt != nb) { active = nt > nb ? Side.TOP : Side.BOTTOM; log("log.firstMove", active); return; }
    }
  }
  private boolean championBlockNext() {
    for (Side s : new Side[] { active, active.other() }) {
      if (championsLeft.getOrDefault(s, 0) <= 0) continue;
      List<Integer> ok = new ArrayList<>();
      for (Piece u : units(s)) if (u.hoplite && !championed.contains(u.id)) ok.add(u.id);
      if (ok.isEmpty()) { championsLeft.put(s, 0); continue; }
      decision = dec(Kind.CHAMPION_BLOCK, s, "prompt.championBlock", s, championsLeft.get(s));
      decision.pieces.addAll(ok);
      return true;
    }
    return false;
  }
  private void championBlock(Action a) {
    need(a.type == Action.Type.SELECT_PIECE, "err.notLegalNow");
    Piece u = piece(a.intArg(0));
    need(decision.pieces.contains(u.id), "err.notLegalNow");
    u.blocks++; u.startBlocks++; championed.add(u.id);
    championsLeft.merge(decision.side, -1, Integer::sum);
    log("log.championJoins", Msg.p(u), u.blocks);
    if (championBlockNext()) return;
    if (!placeLeaderNext()) turnStart();
  }
  /** Reserves that follow another (reserve ... follows=Group): placed by their side before its next turn once that group
   *  has entered (308: the Roman reinforcement after the Gallic one). Returns true when a placement waits. */
  boolean placeFollowersNext() {
    for (Scenario.Reserve r : scenario.reserves) if (((r.at > 0 && sideTurns(active) >= r.at) || ((r.choose || r.rollFace != null) && scored.contains("arrive:" + r.group))) && r.side == active) {   // JD07: placed after the side's N-th turn; JD110: when the player calls it
      List<Piece> group = new ArrayList<>(), placed = new ArrayList<>();
      for (Piece p : pieces) if (r.group.equals(p.reserve) && !p.gone) (p.hex == null ? group : placed).add(p);
      group.sort((a, b) -> Boolean.compare(a.isLeader(), b.isLeader()));   // units first, then their leaders
      if (r.waitRoom && placed.isEmpty() && !group.isEmpty()) {   // JD21: not enough room, they come the next turn
        int units = 0, room = 0;
        for (Piece p : group) if (!p.isLeader()) units++;
        for (Board.Hex h : r.hexes) if (board.onBoard(h) && unitAt(h) == null && leaderAt(h) == null && !board.blocked(h) && !board.terrain(h).impassable()) room++;
        if (room < units) { if (scored.add("noRoomYet:" + turn + ":" + r.group)) log("log.noRoomYet", active, r.group.replace('_', ' ')); continue; }
      }
      for (Piece p : group) {
        decision = dec(Kind.PLACE_LEADER, active, p.isLeader() ? "prompt.placeLeader" : "prompt.placeUnit", active, Msg.p(p));
        decision.subject = p.id;
        for (Board.Hex h : reserveHexes(r)) {
          if (r.secret && !scored.contains("entry:" + r.group + ":" + h)) continue;   // JD22: the hex picked before play
          Piece u = unitAt(h);
          if (p.isLeader()) { if (u != null && placed.contains(u) && (u.kind.foot || r.loose) && leaderAt(h) == null) decision.hexes.add(h); continue; }
          if (!board.onBoard(h) || u != null || leaderAt(h) != null || board.blocked(h) || board.terrain(h).impassable()) continue;
          boolean next = placed.isEmpty();
          for (Piece q : placed) if (!q.isLeader() && board.adjacent(q.hex, h)) next = true;
          if (r.room && placed.isEmpty() && !roomFrom(r, h, group)) next = false;   // MM06: where the whole trireme can land
          if (r.apart) { next = true; for (Piece q : placed) if (!q.isLeader() && board.adjacent(q.hex, h)) next = false; }   // JD88: not adjacent to each other
          else if (r.loose) next = !r.oneSide || placed.isEmpty() || (2 * h.c <= board.cols) == (2 * placed.get(0).hex.c <= board.cols);   // JD147: anywhere on the list; JD119 (oneside): all on one side of the board
          if (next) decision.hexes.add(h);
        }
        if (decision.hexes.isEmpty()) { p.reserve = null; p.gone = true; log("log.noRoom", Msg.p(p)); continue; }
        followerPlacing = true;
        return true;
      }
    }
    for (Scenario.Reserve r : scenario.reserves) {
      if (r.side != active || r.follows == null || !reserveCalled(r.follows) || reserveCalled(r.group)) continue;
      for (Piece p : pieces) if (r.group.equals(p.reserve) && p.hex == null && !p.gone) {
        decision = dec(Kind.PLACE_LEADER, active, "prompt.placeUnit", active, Msg.p(p));
        decision.subject = p.id;
        decision.hexes.addAll(Moves.entryHexes(this, p));
        if (decision.hexes.isEmpty()) continue;
        followerPlacing = true;
        return true;
      }
    }
    return false;
  }
  /** FOREST_BAR:SIDE=special (JD17): that side may not enter a forest hex until the enemy's special unit (the
   *  muleteers) has been ordered (or is gone). */
  boolean forestBar(Piece p, Board.Hex h) {
    if (board.terrain(h) != Board.Terrain.FOREST) return false;
    for (String o : rules()) if (o.startsWith("FOREST_BAR:" + p.side + "=")) {
      String sp = o.substring(o.indexOf('=') + 1).replace('_', ' ');
      for (Piece q : pieces) if (q.side != p.side && !q.gone && q.specialIs(sp) && !scored.contains("wasOrdered:" + q.id)) return true;
    }
    return false;
  }
  /** LEADER_JUMP:Name=a/b>c/d (JD27 Scopas): ordered on one of the first hexes and not yet moved, the leader may be
   *  picked up and set on one of the second hexes free of enemy units, and then make his move from there. */
  public List<Board.Hex> leaderJump(Piece l) {
    List<Board.Hex> out = new ArrayList<>();
    if (l.name == null || l.hex == null) return out;
    for (String o : rules()) if (o.startsWith("LEADER_JUMP:" + l.name.replace(' ', '_') + "=")) {
      String[] f = o.substring(o.indexOf('=') + 1).split(">");
      boolean on = false; for (String x : f[0].split("/")) if (Board.parse(x).equals(l.hex)) on = true;
      if (!on) continue;
      for (String x : f[1].split("/")) { Board.Hex h = Board.parse(x); Piece u = unitAt(h), ld = leaderAt(h); if ((u == null || u.side == l.side) && ld == null && !board.impassable(h)) out.add(h); }
    }
    return out;
  }
  /** NO_EVADE_FIRST:SIDE=CAVALRY|KIND/KIND (JD40): those units of the side may not evade in the enemy's first turn. */
  public boolean noEvadeFirst(Piece d) {
    if (d.isLeader() || active != d.side.other() || sideTurns(active) != 0) return false;
    for (String o : rules()) if (o.startsWith("NO_EVADE_FIRST:" + d.side + "=")) { String k = o.substring(o.indexOf('=') + 1); if (k.equals("CAVALRY") ? d.kind.cavalry() : Arrays.asList(k.split("/")).contains(d.kind.name())) return true; }
    return false;
  }
  /** WAVER:SIDE=special (JD54 the Numidians at the Himeras): once that side has ordered any of those units, before the
   *  orders are carried out it rolls a die: a helmet and they obey, with no more rolls; a flag (banner) and every one of
   *  them leaves the battlefield, a banner to the enemy; anything else and the ordered ones lose their orders. */
  void waver() {
    for (String o : rules()) if (o.startsWith("WAVER:" + active + "=") && !scored.contains("waverDone:" + active)) {
      String sp = o.substring(o.indexOf('=') + 1).replace('_', ' ');
      List<Piece> ord = new ArrayList<>(); for (Piece p : units(active)) if (p.ordered && p.specialIs(sp)) ord.add(p);
      if (ord.isEmpty()) return;
      List<Face> f = rollDice(1);
      Roll r = showRoll(active, Msg.of("roll.waver"), f, ord.get(0).id);
      if (f.get(0) == Face.LEADER) { scored.add("waverDone:" + active); r.result = Msg.of("result.waverObey"); log("log.waverObey", active); return; }
      if (f.get(0) == Face.FLAG) {
        scored.add("waverDone:" + active); r.result = Msg.of("result.waverGone"); log("log.waverGone", active);
        for (Piece p : new ArrayList<>(units(active))) if (p.specialIs(sp)) { Piece l = attachedLeader(p); if (l != null) push(new Combat.LeaderEvade(l.id)); removeNoBanner(p, "log.waverLeaves"); }
        gainBanner(active.other(), Msg.of("banner.waver"));
        return;
      }
      r.result = Msg.of("result.waverHold"); log("log.waverHold", active);
      for (Piece p : ord) { p.ordered = false; Piece l = attachedLeader(p); if (l != null) l.ordered = false; }
    }
  }
  /** Reserve "bar" (JD07): p's side may not enter the hexes of an enemy "at=" reserve not yet on the battlefield. */
  /** A reserve with at=choose (JD110) the active side may call in now, before its card: null if none. */
  Scenario.Reserve arrivals() {
    for (Scenario.Reserve r : scenario.reserves) if (r.choose && r.side == active && !scored.contains("arrive:" + r.group) && sideTurns(active) + 1 >= r.chooseFrom && (!r.whenFort || scored.contains("fortEntered")) && (!r.whenWoken || scored.contains("woken:" + r.side)) && (r.needs == null || reserveCalled(r.needs)) && (!r.room || roomFor(r)))
      for (Piece q : pieces) if (r.group.equals(q.reserve) && q.hex == null && !q.gone) return r;
    return null;
  }
  boolean reserveBars(Piece p, Board.Hex h) {
    for (Scenario.Reserve r : scenario.reserves) if (r.bar && (r.side != p.side || r.barAll) && r.hexes.contains(h)) for (Piece q : pieces) if (r.group.equals(q.reserve) && q.hex == null && !q.gone) return true;
    return false;
  }
  /** A follower reserve is being placed (the turn then goes on to its card). */
  boolean followerPlacing;
  /** Leaders placed before the first turn (scenario placeleaders): the next one's decision, or false when all are placed. */
  private boolean placeLeaderNext() {
    List<String> order = XRules.setupOrder(this);
    if (!order.isEmpty()) {   // JB21: army by army in the scenario's order, each army's units before its leaders
      for (String army : order) for (int pass = 0; pass < 2; pass++) for (Piece p : pieces) if (army.equals(p.army) && !p.gone && p.hex == null && p.placeAt != null && Scenario.PLACE.equals(p.reserve) && p.isLeader() == (pass == 1)) {
        decision = dec(Kind.PLACE_LEADER, p.side, p.isLeader() ? "prompt.placeLeader" : "prompt.placeUnit", p.side, Msg.p(p));
        decision.subject = p.id;
        for (Board.Hex h : board.allHexes()) if (placeableAt(p, h)) decision.hexes.add(h);
        if (decision.hexes.isEmpty()) { p.reserve = null; continue; }   // nowhere left: stays off
        return true;
      }
      return false;
    }
    for (Side s : XRules.placeSides(this)) for (int pass = XRules.freeSetupOn(this) ? 0 : 1; pass < 2; pass++) for (Piece p : pieces) if ((p.isLeader() || p.placeAt != null) && !p.gone && p.hex == null && Scenario.PLACE.equals(p.reserve) && p.side == s && (pass == 1 || !p.isLeader())) {   // X26: or a new battle day's redeployment; X31: a free set-up's units before its leaders
      decision = dec(Kind.PLACE_LEADER, s, p.isLeader() ? "prompt.placeLeader" : "prompt.placeUnit", s, Msg.p(p));
      decision.subject = p.id;
      for (Board.Hex h : board.allHexes()) if (p.placeAt != null ? placeableAt(p, h) : placeable(s, h)) decision.hexes.add(h);
      if (decision.hexes.isEmpty()) { p.reserve = null; continue; }   // nowhere left: stays off
      return true;
    }
    return false;
  }
  /** C3i21: a leader with a friendly unit (that has none) on one of its hexes; a unit on an empty one. */
  private boolean placeableAt(Piece p, Board.Hex h) {
    if (!p.placeAt.contains(h) || board.blocked(h) || board.terrain(h).impassable() || XRules.redeployFull(this, p, h) || XRules.swampBars(this, p, h) || XRules.setupBars(this, p, h)) return false;
    Piece u = unitAt(h);
    if (p.isLeader() && option("SETUP_LEADER_ANY")) {   // JB21: a leader alone or with a friendly unit, never next to the enemy
      if (leaderAt(h) != null || adjacentEnemyUnit(h, p.side)) return false;
      return XRules.leaderAlone(this, p) ? u == null : u == null || u.side == p.side;
    }
    if (p.isLeader()) return u != null && u.side == p.side && leaderAt(h) == null && !XRules.setupWithBars(this, p, u);   // X72: Scipio with a medium cavalry unit
    if (XRules.setupMustBars(this, p, h) || XRules.aloneLeaderBars(this, p, h)) return false;   // JB21: hexes that must start held; the last hex left for a leader set up alone
    return u == null && leaderAt(h) == null && (board.terrain(h) != Board.Terrain.CAMP || option("CAMP_SETUP")) && board.terrain(h) != Board.Terrain.LAAGER && !adjacentEnemyUnit(h, p.side);   // C3i19: not next to the enemy
  }
  /** A leader is placed with a friendly unit that has none, or alone on an empty hex next to a friendly unit. */
  private boolean placeable(Side s, Board.Hex h) {
    if (leaderAt(h) != null || board.blocked(h) || board.terrain(h).impassable()) return false;
    Piece u = unitAt(h);
    if (u != null) return u.side == s;
    for (Board.Hex n : board.neighbours(h)) { Piece f = unitAt(n); if (f != null && f.side == s) return true; }
    return false;
  }
  private void placeLeader(Action a) {
    need(a.type == Action.Type.SELECT_HEX, "err.notLegalNow");
    Board.Hex h = a.hex(0);
    need(decision.hexes.contains(h), "err.notLegalNow");
    Piece p = piece(decision.subject);
    p.hex = h;
    if (followerPlacing) {   // a reserve that follows another: it keeps its group (so it counts as called), the turn goes on
      followerPlacing = false;
      log("log.leaderPlaced", Msg.p(p), h);
      if (!placeFollowersNext()) turnCards();
      return;
    }
    p.reserve = null;
    if (hidden(p)) log("log.setupHidden", p.side); else log("log.leaderPlaced", Msg.p(p), h);   // X31: a hidden set-up keeps its hexes secret
    if (!placeLeaderNext()) { XRules.redeployDone(this); turnStart(); }
  }

  /** A card drawn into side s's hand; want: how many this draw is the first of (hidden hands: one deal for them all). */
  Card drawCard(Side s, int want) { return draw(s, want); }
  Card drawCard(Side s) { return draw(s, 1); }
  /** The discards go back into the Command deck (hidden hands: back to the service's deck first). */
  /** SIDE_DECKS (JB21, "each side has its own Marian deck, never combined"): each side draws from its own deck. */
  public boolean sideDecks() { return option("SIDE_DECKS"); }
  /** The deck side s draws from. */
  List<Card> deckFor(Side s) { return sideDecks() && s == Side.TOP ? deckTop : deck; }
  /** SIDE_DECKS: side s's own cards in the discard pile go back into its deck. The two decks are alike, so its cards
   *  there are the copies it owns less those in its deck, its hand and in play by it. */
  void reshuffleSide(Side s, String logKey) {
    List<Card> d = deckFor(s);
    if (hh != null) {   // hidden hands: the side's cards in the discard pile are those its pile dealt and showed (HiddenHands.reshuffle)
      for (Card c : hh.reshuffle(this, s)) { discard.remove(c); d.add(c); }
      if (logKey != null) log("log.deckExhaustedSide", s);
      return;
    }
    for (Map.Entry<Card, Integer> e : makeup().entrySet()) {
      Card c = e.getKey(); int k = e.getValue();
      for (Card x : d) if (x == c) k--;
      for (List<Card> h : allies != null ? allies.sideHands(s) : Collections.singletonList(hands.get(s))) for (Card x : h) if (x == c) k--;   // four players: both partners' hands
      if (played == c && active == s) k--;
      for (; k > 0 && discard.remove(c); k--) d.add(c);
    }
    if (logKey != null) log("log.deckExhaustedSide", s);
  }
  /** I Am Spartacus: the discards back into the deck (SIDE_DECKS: the player's own, into his own deck). */
  void spartacusShuffle(Side s) { if (sideDecks()) reshuffleSide(s, null); else reshuffleDiscards(null); }
  /** The Command cards in the game: both decks' with SIDE_DECKS. */
  public Map<Card, Integer> makeupAll() { Map<Card, Integer> m = makeup(); if (sideDecks()) m.replaceAll((c, n) -> 2 * n); return m; }
  void reshuffleDiscards(String logKey) { if (hh != null) hh.reshuffle(this); deck.addAll(discard); discard.clear(); if (logKey != null) log(logKey); }
  /** A card drawn for no hand (a rule that looks at the deck): never with hidden hands (HiddenHands.supported). */
  Card drawCard() {
    if (hh != null) throw new IllegalStateException("hidden hands: a draw without its seat");
    return draw(null, 1);
  }
  private Card draw(Side s, int want) {
    if (sideDecks() && s != null) {   // JB21: the side's own deck, its own discards reshuffled into it
      List<Card> d = deckFor(s);
      if (d.isEmpty()) reshuffleSide(s, "log.deckExhausted");
      if (d.isEmpty()) throw new IllegalStateException("No cards left");
      if (hh != null) {   // four armies, hidden (0.1.418): the side's own pile at the service picks the card
        Card c = hh.draw(this, s, Math.min(want, d.size()));
        d.remove(d.size() - 1);
        return c;
      }
      return d.remove(rand(d.size(), () -> { Card c = steerCard == null ? null : steerCard.get(); return c == null ? -1 : d.indexOf(c); }));
    }
    if (deck.isEmpty()) { reshuffleDiscards("log.deckExhausted"); XRules.dayShuffle(this); }   // X26: a battle day ends at its second reshuffle
    if (deck.isEmpty()) throw new IllegalStateException("No cards left");
    if (hh != null) {   // the service picks the card: the deck here only counts
      Card c = hh.draw(this, s, Math.min(want, deck.size()));
      deck.remove(deck.size() - 1);
      return c;
    }
    return deck.remove(rand(deck.size(), () -> { Card c = steerCard == null ? null : steerCard.get(); return c == null ? -1 : deck.indexOf(c); }));
  }

  /** Results recording: units ordered in the turns finished, and those of them that moved or fought, by side (TOP 0,
   *  BOTTOM 1); a film's "Useful orders" (Mark, 26 Nov 2026). A recording only: replays are unchanged. */
  public int[] ordersGiven = new int[2], ordersUsed = new int[2];
  /** The orders of the turn so far: {given, used} by side; ordersTally adds them to the record as the turn ends. */
  public int[][] ordersNow() {
    int[][] n = new int[2][2];
    for (Piece p : pieces) if (p.ordered && !p.isLeader() && p.side != null) { int i = p.side == Side.TOP ? 0 : 1; n[i][0]++; if (p.moved > 0 || p.battled || p.fires > 0) n[i][1]++; }
    return n;
  }
  void ordersTally() { int[][] n = ordersNow(); for (int i = 0; i < 2; i++) { ordersGiven[i] += n[i][0]; ordersUsed[i] += n[i][1]; } }

  void turnStart() {
    turnRollStart = battleRollStart = rolls.size();
    ordersTally();
    for (Piece p : pieces) p.resetTurn();
    for (Piece p : wagons) p.resetTurn();
    phase = Phase.CARD; played = effective = null; leadershipLeader = 0; symbolsLeft = null; cardDice.clear(); diceSec = null; rallyDice.clear(); oneUnitChoice = false; endHeld = false;
    log("log.turn", active, turnLabel());
    campRaids(); startHolds(); acrossWin(); embolden(); wakeBehind(); wakeAfter(); reserveDeadline();
    if (defectsPending > 0 && phase != Phase.OVER) { push(new Defect()); return; }   // RV1: the defection is settled before the card (turnCards follows)
    laagerRaids(); Wagons.raids(this);
    for (Piece p : pieces) if (!p.gone && p.hex != null && !p.isLeader() && adjacentEnemyUnit(p.hex, p.side)) p.contact = true;
    for (Scenario.Reserve r : scenario.reserves) if (r.returns && r.side == active)   // GC03: the side's eliminated units come back as this reserve
      for (Piece p : pieces) if (p.side == active && p.gone && !p.isLeader() && p.hex == null) { p.gone = false; p.blocks = p.startBlocks; p.reserve = r.group; log("log.returns", Msg.p(p)); }
    wakeRoll();
    defectRoll();   // TT03
    groveFire();   // TT12
    reinforceRoll();
    XRules.reinfRoll(this);   // X68: Hirtius
    sunsetRoll();
    if (phase == Phase.OVER) { decision = draw ? dec(Kind.GAME_OVER, null, "prompt.draw") : dec(Kind.GAME_OVER, null, "prompt.wins", winner); return; }
    if (Combat.starveDue(this)) { push(new Combat.Starve()); return; }   // BR07: the hunger rolls, before the card
    if (placeFollowersNext()) return;   // 308: a reinforcement placed before the turn
    if (XRules.treeFallDue(this)) { push(new XRules.TreeFall()); return; }   // X05: the tree fall opens the ambush
    if (XRules.noiseDue(this)) { push(new XRules.NoiseAttack()); return; }   // X22: Scipio's noise attack on the elephants
    if (turnFireDue()) { push(new TurnFire()); return; }   // JD71: the siege engines and the hill fire
    turnCards();
  }
  /** X50: the first card's orders done, the turn's card phase begins again for the second card (units and leaders it
   *  ordered stay unorderable: XRules.secondUsed). */
  void secondCardPhase() {
    procs.clear();
    ordersTally();
    for (Piece p : pieces) p.resetTurn();
    for (Piece p : wagons) p.resetTurn();
    phase = Phase.CARD; played = effective = null; leadershipLeader = 0; symbolsLeft = null; cardDice.clear(); diceSec = null; rallyDice.clear(); oneUnitChoice = false; endHeld = false;
    turnCards();
    if (decision != null && decision.kind == Kind.PLAY_CARD) decision.options.add("SKIP_CARD");
  }
  /** The rest of the turn's start: the card phase. */
  void turnCards() {
    if (epic != null) { if (allies != null) allies.cardPhase(this); curIssue = 0; epic.start(this); return; }
    if (XRules.rollOrdersOn(this, active)) { XRules.rollOrders(this); return; }   // X45: no cards, a die for the orders
    if (option("DICE_ORDERS:" + active)) { phase = Phase.ORDER; push(new Orders.DiceStart()); return; }   // 310: no cards, two dice
    if (freeCard()) return;   // JD11: the first turn's card is given, none is played or drawn
    if (scored.contains("skipTurn:" + turn)) { endTurn(); return; }   // MM06: the landing took the turn
    for (Scenario.Reserve r : scenario.reserves) if (r.foeCards > 0 && reserveCalled(r.group) && scored.add("foeCards:" + r.group)) for (int i = 0; i < r.foeCards; i++) XRules.discard(this, r.side.other());   // MM16: the Ambraciots lose a card
    for (Scenario.Reserve r : scenario.reserves) if (r.gain > 0 && reserveCalled(r.group) && scored.add("gain:" + r.group)) { banners.merge(r.side, r.gain, Integer::sum); log("log.reserveBanner", r.side, r.group.replace('_', ' ')); checkVictory(); if (phase == Phase.OVER) return; }   // JD22: a banner on arrival
    for (Scenario.Reserve r : scenario.reserves) if (r.rally && r.side == active && reserveCalled(r.group) && scored.add("freeRally:" + r.group)) { Orders.freeRally(this); return; }   // JD22: a free Rally on arrival
    if (XRules.mustPlace(this) && procs.isEmpty()) { push(new XRules.Enter()); return; }   // X58: the foragers return
    decision = dec(Kind.PLAY_CARD, active, "prompt.playCard", active);
    for (Card c : hands.get(active)) if (playable(c)) decision.cards.add(c);
    if (!devotioLeaders().isEmpty()) decision.options.add("DEVOTIO");   // JD19, JD23
    if (arrivals() != null && decision.kind == Kind.PLAY_CARD) { decision.options.add("ARRIVE"); if (arrivals().must && units(active).stream().noneMatch(u -> u.hex != null)) decision.cards.clear(); }   // JD110; MM06: no unit on the board, it must land
    if (turnFightOpen() && decision.kind == Kind.PLAY_CARD) decision.options.add("TURN_FIGHT");   // JD149
    if (decision.kind == Kind.PLAY_CARD) for (Piece u : goTell()) decision.options.add("GOTELL:" + u.id);   // MM01 Go Tell the Spartans
    for (Scenario.Reserve r : scenario.reserves) if (r.pool != null && r.side == active && decision.kind == Kind.PLAY_CARD && scored.contains("poolWin:" + r.pool)) { decision.cards.clear(); decision.options.clear(); for (Scenario.Reserve q : poolLeft(r.pool)) decision.options.add("GROUP:" + q.group); break; }   // JD68: which group comes
    for (Scenario.Reserve r : scenario.reserves) if (r.secret && r.side == active && decision.kind == Kind.PLAY_CARD && secretEntry(r) == null) { decision.cards.clear(); decision.options.clear(); for (Board.Hex h : r.hexes) decision.options.add("ENTRY:" + h); break; }   // JD22: the entry hex first
    if (firstChoiceOpen() && decision.kind == Kind.PLAY_CARD) { decision.cards.clear(); decision.options.add("FIRST_CHARGE"); decision.options.add("FIRST_CONCEDE"); }   // JD31
    if (XRules.canPass(this)) decision.options.add("PASS");   // X02: a pass turn
    if (XRules.canReinf(this)) decision.options.add("REINF");   // X68: Hirtius comes on instead of the card
    if (XRules.canEnter(this)) decision.options.add("ENTER");   // X57: off-map units set on the edge before the card
    if (XRules.canReserve(this)) decision.options.add("RESERVE");   // X09: the Elephant Reserve Move
    if (XRules.canCavMove(this)) decision.options.add("CAVMOVE");   // X12: the cavalry special move
    if (XRules.canMarch(this)) decision.options.add("MARCH");   // X12: the African infantry's march
    if (XRules.canTrick(this)) decision.options.add("TRICK");   // X12: the Punic trick
    if (XRules.canPanic(this)) decision.options.add("PANIC");   // X40: Varus's panicked withdrawal
    if (XRules.canGenRetreat(this)) decision.options.add("GEN_RETREAT");   // X58: the General Retreat
    if (XRules.canSingleCombat(this)) decision.options.add("SINGLE_COMBAT");   // X58: the Gaul and the Moor
    if (XRules.canReplace(this)) decision.options.add("REPLACE");   // X18: the Persian replacements
    if (XRules.canPause(this)) decision.options.add("PAUSE");   // X22: Scipio's pause to regroup
    if (XRules.canElPanic(this)) { if (XRules.elPanicDue(this)) { decision.cards.clear(); decision.options.clear(); } decision.options.add("EL_PANIC"); }   // X73: the Celtiberian tactical retreat (forced after the first elephant attack)
    if (solo != null) solo.turnStart(this);
  }
  /** Scenario camp raids, before the Command card is played. */
  void campRaids() {
    for (Scenario.CampRaid c : scenario.campRaids) {
      if (c.side != active) continue;
      List<Piece> on = new ArrayList<>();
      for (Piece u : units(active)) if (raidable(c, u.hex)) on.add(u);
      if (on.isEmpty() || on.size() < c.min) continue;
      for (Piece u : on) {
        if (board.terrain(u.hex) == Board.Terrain.CAMP) board.setTerrain(u.hex, Board.Terrain.CLEAR);
        scored.add("raid:" + u.hex);
        int n = campsRaided.merge(active, 1, Integer::sum);
        log("log.campRemoved", Msg.p(u), u.hex);
        if (option(RV1) && defectRule(active) != null) defectsPending++;   // 607 Mycale: an Ionian unit joins the attack
        if (c.min <= 1 && n >= c.from && (n - c.from + 1) % c.per == 0) for (int i = 0; i < c.banners && phase != Phase.OVER; i++) gainBanner(active, Msg.of("banner.camp"));
      }
      if (c.min > 1) for (int i = 0; i < c.banners && phase != Phase.OVER; i++) gainBanner(active, Msg.of("banner.camp"));   // 211: two or more together, once
    }
  }
  /** RV1, scenario option DEFECT:side:kind:art (607 Mycale): for each camp the side removes, it picks an enemy unit of
   *  that kind; its blocks are replaced by the side's own (that art), and the side orders it for the rest of the battle. */
  String[] defectRule(Side s) { for (String o : rules()) if (o.startsWith("DEFECT:" + s + ":")) return o.split(":"); return null; }
  /** Camps removed whose defection is still to be settled (RV1). */
  int defectsPending;
  List<Piece> defectors(Side s) {
    String[] r = defectRule(s); List<Piece> l = new ArrayList<>();
    if (r == null) return l;
    for (Piece p : pieces) if (!p.gone && p.hex != null && !p.isLeader() && p.side == s.other() && p.kind.name().equals(r[2])) l.add(p);
    return l;
  }
  /** The defection itself, then the turn's card phase (laager raids and the rest of the turn start run first). */
  final class Defect implements Proc {
    boolean rest;
    @Override public Decision run(Game g) {
      while (defectsPending > 0 && phase != Phase.OVER) {
        List<Piece> l = defectors(active);
        if (l.isEmpty()) { defectsPending = 0; log("log.noDefector", active); break; }
        Decision d = dec(Kind.DEFECT, active, "prompt.defect", active);
        for (Piece p : l) d.pieces.add(p.id);
        return d;
      }
      if (!rest && phase != Phase.OVER) {
        rest = true;
        laagerRaids(); Wagons.raids(Game.this); sunsetRoll();
        if (phase == Phase.OVER) return null;
        procs.pop();   // done: the rest of the turn start may place pieces or start the card phase
        if (!placeFollowersNext()) turnCards();
        return decision;
      }
      return null;
    }
    @Override public boolean accept(Game g, Action a) {
      if (a.type != Action.Type.SELECT_PIECE || decision == null || decision.kind != Kind.DEFECT) return false;
      Piece p = piece(a.intArg(0));
      if (!decision.pieces.contains(p.id)) return false;
      String[] r = defectRule(active);
      Piece n = new Piece(nextPieceId(), active, p.kind, null, r[3], p.hex);
      n.blocks = p.blocks; n.startBlocks = p.startBlocks; n.turnHex = p.hex;
      Piece led = attachedLeader(p);
      p.gone = true; p.hex = null;
      pieces.add(n);
      defectsPending--;
      log("log.defects", Msg.p(n), n.hex);
      if (led != null) push(new Combat.LeaderEvade(led.id));
      return true;
    }
  }
  int nextPieceId() { int m = 0; for (Piece p : pieces) m = Math.max(m, p.id); return m + 1; }
  private boolean raidable(Scenario.CampRaid c, Board.Hex h) {
    if (h == null) return false;
    if (c.hexes.isEmpty()) return board.terrain(h) == Board.Terrain.CAMP;
    return c.hexes.contains(h) && !scored.contains("raid:" + h);
  }
  /** Hill control (option HILL_CONTROL, 202 Telamon): the side holding it and its banners. */
  Side hillHolder;
  /** Sections cleared of the enemy (option SECTION_HOLD:side, 219 Foraging Party): a banner each while still clear. */
  final Set<Board.Flank> sectionsHeld = EnumSet.noneOf(Board.Flank.class);
  /** End of a player turn: hill control changes hands (202); the side clears sections (219). */
  void endTurnObjectives() {
    if (option("HILL_CONTROL")) {
      int top = 0, bottom = 0;
      for (Piece u : units(Side.TOP)) if (board.terrain(u.hex) == Board.Terrain.HILL) top++;
      for (Piece u : units(Side.BOTTOM)) if (board.terrain(u.hex) == Board.Terrain.HILL) bottom++;
      Side now = top > bottom ? Side.TOP : bottom > top ? Side.BOTTOM : null;
      if (now != hillHolder) { if (now == null) log("log.hillsLost", hillHolder); else log("log.hillsTaken", now); hillHolder = now; }
    }
    for (Side s : Side.values()) if (option("SECTION_HOLD:" + s) && s == active)
      for (Board.Flank f : Board.Flank.values()) if (!enemyIn(s, f) && sectionsHeld.add(f)) log("log.sectionCleared", s, Msg.k("epic.short." + "LCR".charAt(f.ordinal())));
    checkVictory();
  }
  private boolean enemyIn(Side s, Board.Flank f) {
    for (Piece u : units(s.other())) if (board.flanks(u.hex, s).contains(f)) return true;
    return false;
  }
  // ------------------------------------------------------------------ Druids (C3i17 Mona Insulis; leader special=Druid)
  /** A Druid: a leader that never moves (it evades as a leader), never shares a hex with a friendly unit (units move and
   *  retreat through it), and lets the units beside it ignore a flag and hit on helmets in ranged and close combat. */
  /** TT28 Thymbra: a Persian mobile tower (a war machine with special=Tower): range 4, fires after moving one hex (one
   *  die), over friendly units, no Close Combat or Battle Back, never evades or retreats, flags have no effect, re-rolls
   *  its symbol hits; only the loss of every tower of its side gives the enemy a banner. */
  /** BAGGAGE_TRAIN:SIDE (TT14 Pedasos): that side's unit with special Baggage, the Persian baggage train. */
  public boolean baggage(Piece p) { return p != null && !p.isLeader() && p.specialIs("Baggage") && option("BAGGAGE_TRAIN:" + p.side); }
  /** TT14: the baggage is taken by a (a sword hit in Close Combat). Every enemy unit next to it ends its turn, and the
   *  unit that took it loses a block to the looting. */
  void baggageTaken(Piece a, Piece bag) {
    log("log.baggageTaken", Msg.p(a), Msg.p(bag));
    for (Piece u : units(a.side)) if (u.hex != null && (u == a || board.adjacent(u.hex, bag.hex))) { u.moveDone = true; u.battled = true; u.noBattle = true; scored.add("baggageStop:" + turn + ":" + u.id); }
    log("log.baggageLoot", Msg.p(a));
    removeBlocks(a, 1, null);
  }
  public boolean baggageStopped(Piece a) { return scored.contains("baggageStop:" + turn + ":" + a.id); }
  public boolean tower(Piece p) { return p != null && !p.isLeader() && p.specialIs("Tower"); }
  /** BS09 Lachish: an Assyrian siege engine (special=Siege_Engine, a 3-block heavy war machine): moves 1, fires 2 dice
   *  (1 after moving) at range 2, never evades, assaults the wall next to it. */
  public boolean engine(Piece p) { return p != null && !p.isLeader() && p.specialIs("Siege Engine"); }
  /** BS09 (option WALL_RAMP:ramp:city): a wall hex is entered from outside the city only from a ramp hex. */
  public boolean wallSideBarred(Board.Hex from, Board.Hex to) {
    if (from == null || !wall(to) || wall(from)) return false;
    for (String o : rules()) if (o.startsWith("WALL_RAMP:")) {
      String[] z = o.substring(10).split(":");
      Set<Board.Hex> ramp = scenario.zones.getOrDefault(z[0], Collections.emptySet()), city = scenario.zones.getOrDefault(z.length > 1 ? z[1] : "", Collections.emptySet());
      return !ramp.contains(from) && !city.contains(from);
    }
    return false;
  }
  /** BS09: a siege engine set on fire from the walls (until doused or destroyed). */
  public boolean onFire(Piece p) { return p != null && scored.contains("fire:" + p.id); }
  /** BS09: at the end of the engines' side's turn, an engine on fire loses a block, unless it was ordered and neither
   *  moved nor battled (nor assaulted): then the fire is doused. */
  void burnEngines() {
    for (Piece u : new ArrayList<>(units(active))) {
      if (!onFire(u)) continue;
      if (u.ordered && u.moved == 0 && !u.battled) { scored.remove("fire:" + u.id); log("log.fireDoused", Msg.p(u)); continue; }
      log("log.fireBurns", Msg.p(u));
      removeBlocks(u, 1, null);
      if (u.gone) scored.remove("fire:" + u.id);
      if (phase == Phase.OVER) return;
    }
  }
  public boolean druid(Piece p) { return p != null && p.isLeader() && p.specialIs("Druid"); }
  boolean druidBeside(Piece u) {
    if (u == null || u.hex == null || u.isLeader()) return false;
    for (Board.Hex n : board.neighbours(u.hex)) { Piece l = leaderAt(n); if (druid(l) && l.side == u.side) return true; }
    return false;
  }
  /** Embolden leaders (option EMBOLDEN:side, C3i17): the sections where one of the side's leaders was across the river at
   *  the start of one of its turns; there its units may enter the river without a leader. */
  final Set<Board.Flank> emboldened = EnumSet.noneOf(Board.Flank.class);
  void embolden() {
    if (!option("EMBOLDEN:" + active)) return;
    Set<Board.Hex> far = riverBank(active.other());
    for (Piece l : own(active)) if (l.isLeader() && !l.gone && l.hex != null && far.contains(l.hex))
      for (Board.Flank f : board.flanks(l.hex, active)) if (emboldened.add(f)) log("log.emboldened", Msg.p(l));
  }
  boolean riverBarred(Piece p, Board.Hex h) {
    if (p.isLeader() || p.wagon || !option("EMBOLDEN:" + p.side) || !riverHex(h) || attachedLeader(p) != null || p.hex == null) return false;
    for (Board.Flank f : board.flanks(p.hex, p.side)) if (emboldened.contains(f)) return false;
    return true;
  }

  // ------------------------------------------------------------------ a river across the battlefield (618 River Centrites)
  /** The hexes reached from a side's baseline without crossing a river hex (fordable or not). */
  Set<Board.Hex> riverBank(Side s) {
    Set<Board.Hex> seen = new HashSet<>(); Deque<Board.Hex> q = new ArrayDeque<>();
    for (Board.Hex h : board.allHexes()) if (board.isBaseline(h, s) && !riverHex(h) && seen.add(h)) q.add(h);
    while (!q.isEmpty()) for (Board.Hex n : board.neighbours(q.poll())) if (!riverHex(n) && seen.add(n)) q.add(n);
    return seen;
  }
  boolean riverHex(Board.Hex h) { Board.Terrain t = board.terrain(h); return t == Board.Terrain.RIVER || t == Board.Terrain.FORDABLE_RIVER; }
  /** The edge a unit retreats or evades toward from h; null: no step at all. Its own edge, or the one the scenario gives
   *  it; option RIVER_RETREAT:side (618): toward the river from either bank, and no further once on a ford. */
  Side retreatEdge(Piece u, Board.Hex h) {
    if (u.retreatTo != null) return u.retreatTo;
    Side either = XRules.eitherEdge(this, u, h); if (either != null) return either;   // X61: Acilius' force, the way the retreat went
    for (String o : rules()) if (o.startsWith("RETREAT_ROW:" + u.side + "=")) {   // JD56: the Gauls caught between two armies retreat toward the middle row, and no further
      int r = Integer.parseInt(o.substring(o.indexOf('=') + 1));
      return h.r == r ? null : h.r < r ? Side.BOTTOM : Side.TOP;
    }
    for (String o : rules()) if (o.startsWith("RETREAT_SPLIT:" + u.side + "=")) {   // JD75: Hasmoneans from row r toward their own edge, beyond it toward the enemy's
      int r = Integer.parseInt(o.substring(o.indexOf('=') + 1));
      boolean own = u.side == Side.BOTTOM ? h.r >= r : h.r <= r;
      return own ? u.side : u.side.other();
    }
    if (option("RIVER_RETREAT:" + u.side)) {
      if (riverHex(h)) return null;
      return riverBank(Side.TOP).contains(h) ? Side.BOTTOM : Side.TOP;
    }
    return u.side;
  }
  /** Option ACROSS_WIN:side (618): at the start of its turn, every unit of the side on the battlefield across the river
   *  on the enemy's bank (not on a ford) wins the game. */
  void acrossWin() {
    if (phase == Phase.OVER || !option("ACROSS_WIN:" + active)) return;
    Set<Board.Hex> far = riverBank(active.other()); boolean any = false;
    for (Piece u : units(active)) { if (u.hex == null) continue; if (!far.contains(u.hex)) return; any = true; }
    if (!any) return;
    winner = active; phase = Phase.OVER; endReason = "sudden-death"; log("log.acrossWin", active);
  }

  /** Units holding a "start" objective (610): "hold index:piece id", taken at the start of their side's turn. */
  final Set<String> startHeld = new HashSet<>();
  private boolean inHold(Scenario.Hold h, Piece u) { return u.hex != null && (h.hexes.isEmpty() ? board.terrain(u.hex) == h.terrain : h.hexes.contains(u.hex)); }
  /** Majority holds taken at the start of a turn (hold: ... turn, BR07 Alesia): the side with more units there than the
   *  enemy takes the banner (from the enemy, if it had it); a side without the majority loses its own. */
  private int majority(Scenario.Hold h, Side s) { int k = 0; for (Piece u : units(s)) if (inHold(h, u)) k++; for (Piece u : units(s.other())) if (inHold(h, u)) k--; return k; }
  private boolean turnHolds(Side s, boolean say) {
    boolean ch = false;
    for (int i = 0; i < scenario.holds.size(); i++) {
      Scenario.Hold h = scenario.holds.get(i);
      if (!h.turn || h.side != s) continue;
      boolean had = scored.contains("turnhold:" + i), now = majority(h, s) > 0;
      if (now == had) continue;
      ch = true;
      if (now) {
        scored.add("turnhold:" + i); if (say) log("log.holdTaken", s);
        for (int j = 0; j < scenario.holds.size(); j++) { Scenario.Hold o = scenario.holds.get(j); if (o.turn && o.side != s && o.hexes.equals(h.hexes)) scored.remove("turnhold:" + j); }
      } else { scored.remove("turnhold:" + i); if (say) log("log.holdLost", s); }
    }
    return ch;
  }
  /**
   * Whether the battle has begun (its first turn has started). Before it, the set-up itself is judged for the objectives
   * held "at the start of a turn": a side already on one holds it from the set-up on (core standards, "The set-up shows the
   * banners held at the start"; Mark, 1 Dec 2026: "in set up, evaluate and apply the banner state 'at turn start' -
   * applying it to the setup itself ... a general core rule applying to all scenarios in all game types").
   */
  boolean battleBegun;
  public boolean battleBegun() { return battleBegun; }
  /** The battle begins: both sides take the "at turn start" objectives they hold on the set-up, logged once. */
  void setupHolds() {
    boolean any = false;
    for (Side s : Side.values()) {
      any |= turnHolds(s, true);
      for (int i = 0; i < scenario.holds.size(); i++) {
        Scenario.Hold h = scenario.holds.get(i);
        if (!h.start || h.side != s) continue;
        for (Piece u : units(s)) if (inHold(h, u) && startHeld.add(i + ":" + u.id)) { log("log.holdsArea", Msg.p(u)); any = true; }
      }
    }
    if (any) checkVictory();
  }
  void startHolds() {
    if (!battleBegun) { battleBegun = true; setupHolds(); if (phase == Phase.OVER) return; }
    boolean any = turnHolds(active, true);
    for (int i = 0; i < scenario.holds.size(); i++) {
      Scenario.Hold h = scenario.holds.get(i);
      if (!h.start || h.side != active) continue;
      for (Piece u : units(active)) if (inHold(h, u) && startHeld.add(i + ":" + u.id)) { log("log.holdsArea", Msg.p(u)); any = true; }
    }
    if (any) checkVictory();
  }
  /** Banners for objectives held now (scenario hold: lines): they count while a unit stays on them. */
  public int heldBanners(Side s) {
    int n = 0;
    for (Scenario.Hold h : scenario.holds) {
      if (h.side != s) continue;
      int k = 0, e = 0;
      if (h.turn) { if (battleBegun ? scored.contains("turnhold:" + scenario.holds.indexOf(h)) : majority(h, s) > 0) n += h.banners; continue; }
      if (h.start && !battleBegun) {   // the set-up: held already by the units on it (setupHolds takes them when the battle begins)
        for (Piece u : units(s)) if (inHold(h, u)) k++;
        n += Math.min(k, h.max) * h.banners; continue;
      }
      if (h.start) {   // 610: only units there since the start of a turn, while they stay
        int i = scenario.holds.indexOf(h);
        for (Iterator<String> it = startHeld.iterator(); it.hasNext(); ) {
          String key = it.next(); if (!key.startsWith(i + ":")) continue;
          Piece u = piece(Integer.parseInt(key.substring(key.indexOf(':') + 1)));
          if (u == null || u.gone || !inHold(h, u)) it.remove(); else k++;
        }
        n += Math.min(k, h.max) * h.banners; continue;
      }
      if (h.empty) {   // JD10: the Greek camp, a banner while no Macedonian is in it
        boolean there = false, enemy = false;
        for (Board.Hex x : board.allHexes()) if (h.hexes.isEmpty() ? board.terrain(x) == h.terrain : h.hexes.contains(x) && !scored.contains("raid:" + x)) { there = true; Piece u = unitAt(x); if (u != null && u.side != s) enemy = true; }
        if (there && !enemy) n += h.banners;
        continue;
      }
      if (h.any) { for (Piece u : pieces) if (!u.isLeader() && !u.gone && inHold(h, u)) k++; n += Math.min(k, h.max) * h.banners; continue; }   // MM20: the pursuit into Mantinea
      if (h.foe) { for (Piece u : units(s.other())) if (inHold(h, u)) k++; n += Math.min(k, h.max) * h.banners; continue; }   // MM11: the Greeks who fled to Mount Helicon
      for (Piece u : units(s)) if (h.hexes.isEmpty() ? board.terrain(u.hex) == h.terrain : h.hexes.contains(u.hex)) k++;
      if (h.more) { for (Piece u : units(s.other())) if (h.hexes.contains(u.hex)) e++; n += k > e ? h.banners : 0; continue; }
      if (k >= h.min) n += Math.min(k, h.max) * h.banners;
    }
    if (option("HILL_CONTROL") && hillHolder == s) n += 2;
    for (Side g : Side.values()) if (option("GROVE:" + g)) {   // 603: both sides a banner for every two grove-side units in the forest
      int k = 0; for (Piece u : units(g)) if (board.terrain(u.hex) == Board.Terrain.FOREST) k++;
      n += k / 2;
    }
    if (option("SECTION_HOLD:" + s)) {
      for (Iterator<Board.Flank> it = sectionsHeld.iterator(); it.hasNext(); ) if (enemyIn(s, it.next())) it.remove();   // an enemy unit back in the section: the banner is lost
      n += sectionsHeld.size();
    }
    return n;
  }
  /** Objectives that come and go (held hexes, hill control, cleared sections). */
  boolean dynamicBanners() { return !scenario.holds.isEmpty() || option("HILL_CONTROL") || option("SECTION_HOLD:TOP") || option("SECTION_HOLD:BOTTOM") || option("GROVE:TOP") || option("GROVE:BOTTOM"); }
  final EnumMap<Side, Integer> campsRaided = new EnumMap<>(Side.class);
  public String turnLabel() { return String.valueOf((turn + 1) / 2); }
  /** First Strike is played only in answer to a Close Combat, unless it is the only card left (then it orders nothing). */
  boolean playable(Card c) {
    if (XRules.firstCardBars(this, c)) return false;   // X12: the Roman battle plan
    { String[] fc = firstChoice(); if (fc != null && scored.contains("firstCharge") && sideTurns(active) == 0 && Side.valueOf(fc[0]) == active && c != Card.valueOf(fc[1])) return false; }   // JD31: the charge card first
    if (c != Card.FIRST_STRIKE) return true;
    for (Card o : hands.get(active)) if (o != Card.FIRST_STRIKE && !o.isHidden()) return false;   // (hidden hands: a hidden card may be a First Strike too)
    return true;
  }

  private void playCard(Card c) {
    List<Card> hand = hands.get(active);
    need(hand.contains(c), "err.cardNotInHand");
    need(playable(c) || (solo != null && decision.cards.contains(c)), "err.firstStrikeOnlyDefending");
    if (solo != null) { need(decision.cards.contains(c), "err.soloNotAllowed"); command = solo.level.get(active); solo.played(this, c); }
    else { command = hand.size(); hand.remove(c); }
    played = c; effective = c; phase = Phase.ORDER;
    log("log.plays", active, c);
    if (XRules.spartacusDraw(this)) return;   // X02: the second I Am Spartacus
    if (c == Card.FIRST_STRIKE) { log("log.firstStrikeNoOrders", active); endTurn(); return; }
    if (c == Card.COUNTER_ATTACK) {
      Card opp = lastPlayed.get(active.other());
      if (opp == null || opp == Card.FIRST_STRIKE || opp == Card.COUNTER_ATTACK) { log("log.counterNoCopy"); noOrdersPossible(); return; }
      effective = opp.mirrored();
      if (XRules.spartacusDraw(this)) return;
      log("log.counterBecomes", effective);
    }
    if (Orders.cardAs(this)) return;   // BS08: Double Time or Line Command played as a Mounted Charge, if chosen
    Orders.begin(this);
  }

  /** FREE_CARD:SIDE=CARD[:KIND/KIND] (JD11, JD122): in the side's first turn it is taken to have played that card (only
   *  for units of those kinds, if named); no card leaves its hand and it draws none at the end of the turn. */
  boolean freeCard() {
    if (sideTurns(active) != 0 || scored.contains("freecard:" + turn)) return false;
    Card c = null;
    boolean all = false;
    for (String o : rules()) if (o.startsWith("FREE_CARD:" + active + "=")) { String v = o.substring(o.indexOf('=') + 1).split(":")[0]; if (v.equals("ALL")) { all = true; c = Card.ORDER_4_CENTER; } else c = Card.valueOf(v); }
    if (c == null) return false;
    scored.add("freecard:" + turn);
    command = solo != null ? solo.level.get(active) : hands.get(active).size();
    played = c; effective = c; phase = Phase.ORDER;
    if (all) {   // JD75 Ambush: every unit and leader ordered
      log("log.freeAll", active);
      for (Piece p : pieces) if (p.side == active && !p.gone && p.hex != null && !asleep(p)) p.ordered = true;
      Orders.done(this);
      return true;
    }
    log("log.freeCard", active, c);
    Orders.begin(this);
    return true;
  }
  /** The kinds a FREE_CARD may order this turn (null: any). */
  List<String> freeKinds() {
    if (!scored.contains("freecard:" + turn)) return null;
    for (String o : rules()) if (o.startsWith("FREE_CARD:" + active + "=")) { String[] w = o.substring(o.indexOf('=') + 1).split(":"); return w.length > 1 ? Arrays.asList(w[1].split("/")) : null; }
    return null;
  }
  void noOrdersPossible() { log("log.noOrders", active); if (epic != null) { epic.issueDone(this); return; } endTurn(); }

  void phaseDecision() {
    if (phase == Phase.MOVE || phase == Phase.MOVE2) Moves.decision(this);
    else if (phase == Phase.COMBAT) Combat.decision(this);
    else if (phase == Phase.ORDER) Orders.orderDecisionOrEnd(this);
  }

  /** End turn before the draw (core PlayFlow.askEndTurn, standard "End turn before the draw", v0.143.0; CCN 0.1.476,
   *  Mark, 21 Dec 2026: "the step prior to end turn (card draws) should not automatically proceed to the card draw, but
   *  needs button confirmation ... so that undo is possible"): in every game started from the module from 0.1.331, the
   *  turn's player ends it (RESPOND END_TURN) before anything is drawn. The computer answers at once; games saved before
   *  play on as they were. */
  public static final String END_CONFIRM = "END_CONFIRM";
  /** Touch move (core PlayFlow.undoAllowed, standard "Touch move"; CCN, Mark, 3 Nov 2026): nothing can be taken back,
   *  Command card play included; said in the log at the start. A tick in the browser for a game against a person. */
  public static final String TOUCH_MOVE = "TOUCH_MOVE";
  /** Confirmed rolls (core docs/confirmed-rolls.md, as CCN and Medieval UE): before each roll the side about to roll
   *  presses Ready, and the other side sees each roll coming (the defender stands or answers, and sees a fire, a First
   *  Strike or a Battle Back) before the dice fall. A tick in the browser for a game against a person. */
  public static final String CONFIRM_ROLLS = "CONFIRM_ROLLS";
  public boolean confirmRolls() { return options.contains(CONFIRM_ROLLS); }
  /** END_CONFIRM: this turn's player has ended it. */
  boolean endHeld;
  /** A scenario's four-player game (JB21): the four armies' hands and the joint turn, or null. */
  Allies allies;
  public Allies allies() { return allies; }
  void endTurn() {
    if (XRules.secondCardDue(this)) { XRules.secondCard(this); return; }   // X50: the surprise turn's second card
    if (!endHeld && phase != Phase.OVER && ccue.engine.PlayFlow.askEndTurn(false, false, !option(END_CONFIRM))) { procs.clear(); push(new HoldEndProc()); return; }
    if (catchUp) { endCatchUp(); return; }   // a catch-up ends: no discard, no draw (both made when the turn first ended)
    phase = Phase.END; procs.clear();
    XRules.digDone(this);   // X68: the dug works are in place
    if (XRules.refugeDue(this)) { push(new XRules.Refuge()); return; }   // X72: units take refuge, before the draw
    endTurnRules(); if (phase == Phase.OVER) { decision = draw ? dec(Kind.GAME_OVER, null, "prompt.draw") : dec(Kind.GAME_OVER, null, "prompt.wins", winner); return; }   // BS09: before the card is drawn
    if (XRules.assassinDue(this)) { push(new XRules.Assassin(true)); return; }   // X80: the centurion, after I Am Spartacus
    if (XRules.endExitDue(this)) { push(new XRules.EndExit()); return; }   // X55: Lupus' men leave by the bridge
    if (XRules.lineRallyDue(this)) { push(new XRules.LineRally()); return; }   // X01: the Line Command rally, before the draw
    if (solo != null && solo.needsKeep(this)) { solo.askKeep(this); return; }   // Power of Three: keep one card
    if (allies != null) { allies.endSub(this); return; }   // four players: the partner's card, or the joint turn's draws, trade and loans
    if (epic != null) { if (epic.endTurnDraw(this)) return; finishEndTurn(); return; }
    boolean free = scored.contains("freecard:" + turn);
    if (played != null) {
      if (!free) discard.add(played);   // FREE_CARD: no card of the deck was played
      lastPlayed.put(active, effective != null ? effective : played);
      if (effective != Card.LEADERSHIP_ANY) lastLeadershipSections.remove(active);
      if ((played == Card.I_AM_SPARTACUS || (option(RV1) && effective == Card.I_AM_SPARTACUS && !option("CA_NO_SHUFFLE"))) && !option("NO_SPARTACUS_SHUFFLE")) {   // X28: a Counter Attack copying it does not reshuffle   // JD43: no reshuffle   // RV1: Counter Attack copying it reshuffles too (Mark, 18 Nov 2026)
        if (solo != null && solo.mode == Solo.Mode.CDG) solo.spartacusReshuffle(this);   // the playsheet: face-down cards go back too
        else spartacusShuffle(active);
        log("log.spartacusReshuffle");
        XRules.dayShuffle(this);
      }
    }
    Integer grow = scenario.handGrow.get(active);
    Integer every = scenario.handGrowEvery.get(active);
    boolean growNow = every == null || (sideTurns(active) + 1) % every == 0;   // X44: the hand grows only at the end of every n-th own turn
    if (solo != null) {
      if (solo.mode == Solo.Mode.CDG) solo.refill(this);
      else { for (Side s : firstStrikeDraws) solo.po3Draw(this, s); solo.po3Draw(this, active); }
      firstStrikeDraws.clear();
      if (grow != null && growNow && solo.level.get(active) < grow) { commandGained.merge(active, 1, Integer::sum); solo.levelChanged(this, active, solo.level.get(active) + 1); log("log.handGrows", active, solo.level.get(active)); }
    } else {
      for (Side s : new ArrayList<>(firstStrikeDraws)) { hands.get(s).add(drawCard(s)); log("log.firstStrikeDraw", s); }
      firstStrikeDraws.clear();
      if (free) log("log.freeCardNoDraw", active);
      else if (noDrawTurn()) log("log.fatigueNoDraw", active, sideTurns(active) + 1);   // JD85: the Gauls tire
      else if (drawsLost.getOrDefault(active, 0) > 0) { drawsLost.merge(active, -1, Integer::sum); log("log.namedLeaderNoDraw", active); }
      else if (option("DICE_ORDERS:" + active) || XRules.rollOrdersOn(this, active)) { finishEndTurn(); return; }   // 310: a side ordered by dice draws no card (X45 too)
      else if (XRules.noDraw(this)) log("log.marchNoDraw", active);   // X12: the march replaced the card
      else if (grow != null && hands.get(active).size() >= grow) log("log.handShrinks", active, hands.get(active).size());   // TT15: a hand above its size draws nothing until it comes down to it
      else hands.get(active).add(drawCard(active));
      if (grow != null && growNow && hands.get(active).size() < grow) { commandGained.merge(active, 1, Integer::sum); hands.get(active).add(drawCard(active)); log("log.handGrows", active, hands.get(active).size()); }
      if (played != null && scored.contains("card2:" + turn)) { hands.get(active).add(drawCard(active)); log("log.secondDraw", active); }   // X50: two cards played, two drawn
    }
    log("log.draws", active);
    deckEnd(); if (phase == Phase.OVER) { decision = dec(Kind.GAME_OVER, null, "prompt.wins", winner); return; }   // JD43: the last card drawn
    finishEndTurn();
  }
  /** The turn passes to the other side. */
  void finishEndTurn() {
    lastTurn = catchUpKept() ? new TurnRecord(this) : null;   // catch-up (core InGameRules): the turn as it ended
    if (option("HILL_CONTROL") || option("SECTION_HOLD:" + active)) { endTurnObjectives(); if (phase == Phase.OVER) { pump(); return; } }
    XRules.firstOnceMark(this);   // X29: the units of the first Nervii turn
    XRules.restMark(this);   // X45: what was ordered this turn rests next turn
    sideTurns.merge(active, 1, Integer::sum);
    if (chaser != null && active == chaser && sideTurns(chaser) >= chaseUntil && phase != Phase.OVER) { winner = chaser.other(); phase = Phase.OVER; endReason = "banners"; log("log.wins", winner); pump(); return; }   // X02: the last chance missed
    if (XRules.dayOver(this)) {   // X26: the battle day is over
      if (XRules.newDay(this)) { pump(); return; }
      if (!placeLeaderNext()) { XRules.redeployDone(this); turnStart(); }
      return;
    }
    if (XRules.againFirst(this, active)) log("log.againFirst", active); else active = active.other();   // FIRST_TURNS: the opening turns in a row
    turn++;
    turnStart();
  }

  // ------------------------------------------------------------------ banners and victory

  /** A unit or leader of side s.other()'s enemy was eliminated: side s gains a Victory Banner. */
  /** X07: a banner taken back (a seized hex retaken): the last one scored for this reason. */
  void loseBanner(Side s, String key) {
    List<Msg> l = bannerLog.get(s);
    for (int i = l.size() - 1; i >= 0; i--) if (l.get(i) != null && key.equals(l.get(i).key)) { l.remove(i); bannerInfo.get(s).remove(i); banners.put(s, banners.get(s) - 1); return; }
  }
  void gainBanner(Side s, Msg why) {
    banners.put(s, banners.get(s) + 1); bannerLog.get(s).add(why); noteBanner(s, why);
    if (allies != null) allies.credit(this, s);   // four players: the army that won it
    log("log.banner", s, banners.get(s), bannersNeeded(s));
    bannerCards(s);
    checkVictory();
  }
  /** Scenario rule: at a number of banners a side draws extra Command cards (its Command grows). */
  void bannerCards(Side s) {
    int[] bc = scenario.bannerCards.get(s);
    if (bc != null && banners.get(s) >= bc[0] && scored.add("cards:" + s)) {
      commandGained.merge(s, bc[1], Integer::sum);
      if (solo != null) solo.levelChanged(this, s, solo.level.get(s) + bc[1]); else for (int i = 0; i < bc[1]; i++) hands.get(s).add(drawCard(s, bc[1] - i));
      log("log.bannerCards", s, bc[1]);
    }
  }
  /** Scenario rule: losing this leader loses the battle at once. */
  void leaderLost(Piece p) {
    if (p.isLeader() && p.name != null && p.name.equals(scenario.loseWith.get(p.side)) && phase != Phase.OVER) { winner = p.side.other(); phase = Phase.OVER; endReason = "sudden-death"; log("log.leaderLostBattle", Msg.p(p), winner); }
  }
  void checkVictory() {
    if (phase == Phase.OVER) return;
    boolean top = bannerWin(Side.TOP) && banners(Side.TOP) >= bannersNeeded(Side.TOP) && XRules.victoryNeeds(this, Side.TOP) && captureNeeded(Side.TOP), bottom = bannerWin(Side.BOTTOM) && banners(Side.BOTTOM) >= bannersNeeded(Side.BOTTOM) && XRules.victoryNeeds(this, Side.BOTTOM) && captureNeeded(Side.BOTTOM);   // X08: a Celtiberian among them
    int margin = 0; for (String o : rules()) if (o.startsWith("VICTORY_MARGIN:")) margin = Integer.parseInt(o.substring(15));
    if ((top || bottom) && margin > 0 && Math.abs(banners(Side.TOP) - banners(Side.BOTTOM)) < margin) { draw = true; phase = Phase.OVER; endReason = "draw"; log("log.drawMargin", margin); return; }   // decisive victory needs the margin
    for (Side s : Side.values()) if ((s == Side.TOP ? top : bottom) && option("MUST_EXIT:" + s) && !exited(s)) {   // C3i09: no win without a unit off the far side
      draw = true; phase = Phase.OVER; endReason = "draw"; log("log.drawNoExit", s); return;
    }
    for (Side cs : Side.values()) if (option("PYRRHIC:" + cs)) {   // X09: the enemy's victory gives this side one more turn; reaching its banners then wins (a Pyrrhic victory)
      boolean mine = cs == Side.TOP ? top : bottom, theirs = cs == Side.TOP ? bottom : top;
      if (chaser == cs) { if (mine) { winner = cs; phase = Phase.OVER; endReason = "banners"; log("log.pyrrhicVictory", cs); } return; }
      if (theirs && !mine) { chaser = cs; chaseUntil = sideTurns(cs) + (active == cs ? 2 : 1); log("log.pyrrhicChance", cs.other(), cs); return; }
    }
    if (option("LAST_CHANCE")) {   // X02: the other side has until the end of its next turn to reach its banners too: a draw
      if (chaser != null) { if (chaser == Side.TOP ? top : bottom) { draw = true; phase = Phase.OVER; endReason = "draw"; log("log.lastChanceDraw", chaser); } return; }
      if (top != bottom) { chaser = top ? Side.BOTTOM : Side.TOP; chaseUntil = sideTurns(chaser) + (active == chaser ? 2 : 1); log("log.lastChance", chaser.other(), chaser); return; }
    }
    if (top && bottom) { draw = true; phase = Phase.OVER; endReason = "draw"; log("log.draw"); }
    else if (top || bottom) { winner = top ? Side.TOP : Side.BOTTOM; phase = Phase.OVER; endReason = "banners"; log("log.wins", winner); }
    else for (Side s : Side.values()) if (refugeExit(s) && units(s).isEmpty() && !hasReserveUnits(s)) {   // BS06: the Canaanites gone (escaped into Megiddo and the last one lost): the other side wins
      winner = s.other(); phase = Phase.OVER; endReason = "sudden-death"; log("log.noUnitsLeft", s, winner); return;
    }
    XRules.drawGone(this);   // X45: the Carthaginians all gone, no one won
  }
  private boolean refugeExit(Side s) { for (Scenario.Exit x : scenario.exits) if (x.side == s && x.refuge) return true; return false; }
  private boolean hasReserveUnits(Side s) { for (Piece p : reserves(s)) if (!p.isLeader()) return true; return false; }
  /** Simultaneous losses (an elephant's blocked retreat): banners are counted together, so both sides may reach victory. */
  boolean holdVictory;

  /** Remove a unit's blocks; returns the blocks actually removed. Gives the banner when the last block goes. */
  int removeBlocks(Piece u, int n, Msg why) {
    if (n <= 0 || u.gone) return 0;
    int k = Math.min(n, u.blocks);
    if (k >= u.blocks) strengthBeforeLoss.put(u.id, u.blocks);   // the banner track shows it
    u.blocks -= k;
    if (XRules.blockWin(this) && !u.isLeader()) for (int i = 0; i < k && phase != Phase.OVER; i++) gainBanner(u.side.other(), Msg.of("banner.block", Msg.p(u)));   // X68: victory in blocks
    if (u.blocks <= 0) eliminate(u, why); else log("log.loses", Msg.p(u), k, u.blocks);
    return k;
  }
  void eliminate(Piece p, Msg why) {
    if (XRules.shipAway(this, p)) return;   // JB18: a Nile ship's last block: away, no banner
    int left = p.blocks;
    p.gone = true; p.blocks = 0;
    log(p.isLeader() ? "log.leaderEliminated" : "log.eliminated", Msg.p(p));
    leaderLost(p);
    namedLeaderLost(p);
    XRules.lossCard(this, p);   // X35: Spartacus lost, a card fewer
    XRules.armour(this, p);   // X09: was it Pyrrhus?
    if (XRules.blockWin(this) && !p.isLeader()) {   // X68: the blocks it still had, and one more for a whole cavalry or Praetorian unit
      int w = left + XRules.blockBonus(this, p);
      for (int i = 0; i < w && phase != Phase.OVER; i++) gainBanner(p.side.other(), Msg.of(i < left ? "banner.block" : "banner.blockBonus", Msg.p(p)));
      p.hex = null; return;
    }
    if (tower(p)) for (Piece t : pieces) if (t != p && !t.gone && t.side == p.side && tower(t)) { log("log.towerNoBanner", Msg.p(p)); p.hex = null; return; }   // TT28: one banner for both towers
    if (!p.isLeader() && p.special != null) for (String o : rules()) if (o.startsWith("GROUP_BANNER:") && p.specialIs(o.substring(13).replace('_', ' ')))   // JD136: one banner when the last of them is gone
      for (Piece t : pieces) if (t != p && !t.gone && t.side == p.side && !t.isLeader() && t.specialIs(o.substring(13).replace('_', ' '))) { log("log.groupNoBanner", Msg.p(p)); p.hex = null; return; }
    if (!p.isLeader() && p.special != null) for (String o : rules()) if (o.startsWith("BANNER_ROLL:") && o.indexOf('=') > 0 && p.specialIs(o.substring(12, o.indexOf('=')).replace('_', ' '))) {   // JD146: did Mucius die?
      List<Face> f = rollDice(1);
      Roll r = showRoll(p.side, Msg.of("roll.bannerRoll", Msg.p(p)), f, -1);
      if (f.get(0) != Face.valueOf(o.substring(o.indexOf('=') + 1))) { r.result = Msg.of("result.none"); log("log.bannerRollNone", Msg.p(p)); p.hex = null; return; }
      r.result = Msg.of("result.bannerRoll");
    }
    int worth = XRules.bannerWorth(this, p);   // X22: half banners, none for the elephants
    if (XRules.noBanner(this, p)) log("log.noBannerFirst", Msg.p(p));   // X01: the first Roman elephant lost
    else if (worth == 0) log("log.noBannerUnit", Msg.p(p));
    else if (worth == 1) XRules.halfBanner(this, p.side.other(), p);
    else if (holdVictory) { banners.put(p.side.other(), banners.get(p.side.other()) + 1); Msg bw = Msg.of("banner.piece", Msg.p(p)); bannerLog.get(p.side.other()).add(bw); noteBanner(p.side.other(), bw); log("log.banner", p.side.other(), banners.get(p.side.other()), bannersNeeded(p.side.other())); }
    else gainBanner(p.side.other(), Msg.of("banner.piece", Msg.p(p)));
    for (int i = 1; i < leaderBanners(p) && phase != Phase.OVER; i++) gainBanner(p.side.other(), Msg.of("banner.piece", Msg.p(p)));
    XRules.leaderPair(this, p);   // KP03: father and son both killed
    p.hex = null;
  }
  /** Taken off without a banner (a leader evading off the battlefield, a war machine crew that escaped). */
  void removeNoBanner(Piece p, String key) { p.gone = true; p.hex = null; log(key, Msg.p(p)); leaderLost(p); namedLeaderLost(p); }

  // ------------------------------------------------------------------ procedures

  interface Proc extends java.io.Serializable {   // GameCopy copies a half-fought battle by serialization
    /** Advance; return a Decision when input is needed, or null when finished. */
    Decision run(Game g);
    /** Accept input for the current decision; return false if it is not valid. */
    boolean accept(Game g, Action a);
  }
  void push(Proc p) { procs.push(p); }
  /** END_CONFIRM: the turn's play is over; its player ends it (RESPOND END_TURN), and only then is the card drawn. */
  // ---------------------------------------------------------------- catch-up (core InGameRules, v0.225.0; as CCN UE)

  /** A side's turn as it ended: its card and every piece's per-turn state, and the dice rolled by then. */
  static final class TurnRecord implements java.io.Serializable {
    final Side side; final int turn, rolls; final Card played, effective; final int command, leadershipLeader;
    final int[] symbolsLeft; final List<Face> cardDice; final List<Integer> diceSec, rallyDice; final boolean oneUnitChoice;
    final Map<Integer, Piece> pieces = new TreeMap<>(), wagons = new TreeMap<>();
    TurnRecord(Game g) {
      side = g.active; turn = g.turn; rolls = g.rolls.size(); played = g.played; effective = g.effective; command = g.command; leadershipLeader = g.leadershipLeader;
      symbolsLeft = g.symbolsLeft == null ? null : g.symbolsLeft.clone(); cardDice = new ArrayList<>(g.cardDice);
      diceSec = g.diceSec == null ? null : new ArrayList<>(g.diceSec); rallyDice = new ArrayList<>(g.rallyDice); oneUnitChoice = g.oneUnitChoice;
      for (Piece p : g.pieces) pieces.put(p.id, p.copy());
      for (Piece p : g.wagons) wagons.put(p.id, p.copy());
    }
  }
  /** The turn as it ended, for a catch-up (null in Epic, four-army and solitaire games: not offered there), and whether a
   *  catch-up is being played (the side catching up is the active side). */
  TurnRecord lastTurn; boolean catchUp;
  /** Catch-up is kept for the standard two-sided game (not Epic, four armies or the solitaire systems). */
  boolean catchUpKept() { return epic == null && allies == null && solo == null; }
  /**
   * Catch-up is possible from the end of a side's turn until the other side plays its Command card, while no dice have
   * been rolled since (the start of the other side's turn rolls none: dice are never taken back) and nobody plays in Manual.
   */
  public boolean catchUpAvailable() {
    TurnRecord r = lastTurn;
    if (catchUp || r == null || !catchUpKept() || active == null || r.side != active.other() || r.turn != turn - 1 || !procs.isEmpty() || anyManual()) return false;
    if (rolls.size() != r.rolls || phase != Phase.CARD) return false;
    return decision != null && decision.kind == Kind.PLAY_CARD;
  }
  /** The optional rules that may change in this game now (core InGameRules' Optional rules ▸), and their text keys. */
  public List<String> changeableOptions() { return Overrides.changeableOptions(this); }
  public static String optionKey(String o) { return Overrides.optKey(o); }
  /** After an optional rule changed in the middle of a phase: the units that may move or battle, worked out again. */
  void refreshAfterOption() {
    if (!procs.isEmpty() || decision == null) return;
    if (phase == Phase.MOVE && decision.kind == Kind.MOVE) Moves.decision(this);
    else if (phase == Phase.COMBAT && decision.kind == Kind.COMBAT) Combat.decision(this);
  }
  /** A catch-up is in progress. */
  public boolean catchingUp() { return catchUp; }
  /** The side that may catch up now, or null. */
  public Side catchUpSide() { return catchUpAvailable() ? lastTurn.side : null; }
  /** Whether the side that may catch up has anything left to do: a unit or leader ordered and not yet moved, or a unit
   *  that may still battle. */
  public boolean catchUpUseful() {
    Game c = copy(); if (c == null || c.lastTurn == null || !c.catchUpAvailable()) return false;
    c.startCatchUp();
    if (c.decision != null && c.decision.kind == Kind.MOVE && c.decision.pieces.isEmpty()) Moves.done(c);   // nothing left to move: any battle?
    return c.decision != null && (c.decision.kind == Kind.MOVE || c.decision.kind == Kind.COMBAT) && !c.decision.pieces.isEmpty();
  }
  /** The side whose turn has just ended finishes it: its units ordered then may still move (if they have not) and battle
   *  (if they have not). No new orders; the card stays in the discards and the hand as it is. */
  void startCatchUp() {
    TurnRecord r = lastTurn;
    catchUp = true; procs.clear();
    active = r.side; turn = r.turn;
    played = r.played; effective = r.effective; command = r.command; leadershipLeader = r.leadershipLeader;
    symbolsLeft = r.symbolsLeft == null ? null : r.symbolsLeft.clone(); cardDice.clear(); cardDice.addAll(r.cardDice);
    diceSec = r.diceSec == null ? null : new ArrayList<>(r.diceSec); rallyDice.clear(); rallyDice.addAll(r.rallyDice); oneUnitChoice = r.oneUnitChoice;
    endHeld = false; turnRollStart = battleRollStart = rolls.size();
    for (Piece p : pieces) { Piece q = r.pieces.get(p.id); if (q != null) p.copyTurn(q); else p.resetTurn(); if (p.moved > 0) p.moveDone = true; }
    for (Piece p : wagons) { Piece q = r.wagons.get(p.id); if (q != null) p.copyTurn(q); else p.resetTurn(); if (p.moved > 0) p.moveDone = true; }
    log("log.catchUpStart", active, played);
    Moves.begin(this);
  }
  /** The catch-up ends (End turn): the other side's turn begins again at its card, its start-of-turn events as they were. */
  void endCatchUp() {
    catchUp = false; procs.clear();
    for (Side s : new ArrayList<>(firstStrikeDraws)) { hands.get(s).add(drawCard(s)); log("log.firstStrikeDraw", s); }   // First Strikes played against it
    firstStrikeDraws.clear();
    lastTurn = new TurnRecord(this);   // a further catch-up starts from here
    log("log.catchUpEnd", active);
    active = active.other(); turn++;
    for (Piece p : pieces) p.resetTurn();
    for (Piece p : wagons) p.resetTurn();
    phase = Phase.CARD; played = effective = null; leadershipLeader = 0; symbolsLeft = null; cardDice.clear(); diceSec = null; rallyDice.clear(); oneUnitChoice = false; endHeld = false;
    turnRollStart = battleRollStart = rolls.size();
    turnCards();
  }

  static final class HoldEndProc implements Proc {
    @Override public Decision run(Game g) {
      Decision d = g.dec(Kind.RESPOND, g.active, "prompt.endTurnConfirm", g.active);
      d.options.add("END_TURN");
      return d;
    }
    @Override public boolean accept(Game g, Action a) {
      if (a.type != Action.Type.RESPOND || !"END_TURN".equals(a.arg(0))) return false;
      g.procs.pop(); g.endHeld = true;
      g.endTurn();
      return true;
    }
  }
  /** The battle being fought now (the innermost), as { attacker id, defender id (0 until it is known), target hex }, or
   *  null. For the board's outlines only (standards, "Unit states as outlines"). */
  public Object[] battleNow() {
    for (Proc p : procs) if (p instanceof Combat.Battle) { Combat.Battle b = (Combat.Battle) p; return new Object[] { b.att, b.defId, b.target }; }
    return null;
  }
  Action currentAction() { return current; }
}
