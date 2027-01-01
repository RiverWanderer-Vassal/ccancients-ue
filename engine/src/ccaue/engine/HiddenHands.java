package ccaue.engine;

import ccue.engine.Fair;
import ccue.engine.Hands;
import ccue.engine.Side;
import java.util.*;
import java.util.function.IntFunction;

/**
 * Hidden hands (cc-ue-core docs/fair-play.md rule 13; design agreed by Mark 22 Nov 2026; ported from Neptune UE's
 * HiddenHands 0.0.14, itself from CCN UE's, ccnapoleonics-ue PR 262 and the fixes of 28 Dec 2026). The fair play service
 * is the dealer: it keeps the Command deck and sends each card it deals locked to the seat that owns it. Every
 * computer's game is the same public view: a card nobody has shown is held as a stand-in ({@link Card#isHidden()},
 * H01..H60), bound here to the service's card number k and its fingerprint. Only the owner's computer knows what it is
 * ({@link #opener}); the rules decide everything on public information (Game.mayHold: First Strike, the Order Light
 * Troops card of an ambush).
 *
 * <p>Each action carries what the service did for it (Action: {@code |~HD} deals, {@code |~HR} reveals, {@code |~HB}
 * cards given back), so every computer and every replay reaches the same state. A fresh action that needs one of these
 * is refused with a {@link Need} naming it: the module asks the service, adds it to the action and applies it again (the
 * game restores itself after a refused action, as always).
 * <ul>
 * <li>A draw needs a deal for that side ({@link NeedDeal}); the action records the deal and every computer checks the
 *     service's signature. What is signed names the place in the game ({@link #place}), the deals used so far and the
 *     cards given back, so a deal asked for early or anywhere else is refused, and one asked for and not used leaves a gap
 *     in the numbers that both players are told of (review of 27 Dec 2026). Every CCA game with hidden hands has
 *     {@link #PROOF}.</li>
 * <li>A card that leaves its owner's hand must be shown ({@link NeedReveal}): played or discarded by its owner (who
 *     reveals it), or taken at random by a rule (a named leader lost, a scenario's lost card: the service reveals it,
 *     logged on its audit page). Every computer checks the card against its fingerprint before the rules run.</li>
 * <li>A reshuffle needs the played cards given back to the service's deck ({@link NeedBack}).</li>
 * </ul>
 * Off in bot, solo, hot-seat and offline games, and in battles whose special rules look into the deck or at a
 * hand's cards ({@link #supported}). Older games never carry the option and replay as they were.
 * The Command deck is Ancients' only deck with hidden cards, all of it dealt locked (core standard "Hidden hands protect
 * every card", hands.allCards). Checked by engine/test HiddenCardsCheck (saves, logs, commands sent, screen texts).
 */
public final class HiddenHands {
  /** The start option. */
  public static final String OPTION = "HIDDEN_HANDS";
  /** The start option of games whose deals are signed with their place in the game (every CCA game with hidden hands). */
  public static final String PROOF = "HANDS_PROOF";
  /** The start option of a game whose cards are tied to the dice as well (Mark, 31 Dec 2026; core v0.213.0): each deal
   *  depends on the number of the last service roll the game has used, so a card asked for before a turn's dice is not the
   *  card the game draws. Games without it go on as they were. */
  public static final String ROLLS = "HANDS_ROLLS";
  /** Start option (games from 0.1.410): the service deals from the battle's own deck, less the cards the scenario takes
   *  out (DECK_REMOVE). Older games were registered with the whole deck and keep it. */
  public static final String DECK1 = "HANDS_DECK1";
  /** Start option (games from 0.1.412; core v0.221.0, service 0.6.73): the scenario's card rules are registered with the
   *  game, so battles with START_CARD (a card a side starts with, face up) or HAND_EXCLUDE (cards kept out of a side's
   *  opening hand) are played with hidden hands too. The start cards come from the service as deal 0, shown; the
   *  service leaves the excluded cards out of that side's opening deal. */
  public static final String RULES = "HANDS_RULES";
  /** Start option (games from 0.1.416): an Epic battle, with two to eight players, played with hidden hands. Each army's
   *  hand is its Overall Commander's alone (a service seat a side, no passes); Field Generals see a card once it is issued.
   *  An Order One Unit draw is dealt face down to him and the cards he does not keep are discarded face up. */
  public static final String EPIC = "HANDS_EPIC";
  /** Start option (games from 0.1.418): the four-army game (JB21 Philippi, {@link Allies}) with hidden hands. Each army
   *  is a seat of its own (the seat is the army's name), and each side's own deck (SIDE_DECKS) is a service game of its
   *  own, a "pile": the bottom side's is the game's, the top side's the game {@link #PILE2} names, tied to the first. A
   *  card's number here is pile * {@link #PILE} + the service's number. A card one partner gives the other at the end of a
   *  joint turn is handed on by the service (locked again to the partner) and recorded with the action ({@link NeedPass}).
   *  The scenario's start cards are not the four-army game's (Allies.deal). */
  public static final String ARMIES = "HANDS_ARMIES";
  /** Start option (games from 0.1.418): whether a side may still hold a card is counted against the battle's own deck
   *  (Epic's 100 cards, cards taken out, both decks of a four-army game; Game.mayHold). Before, the standard deck's count
   *  was used, so in an Epic battle a second First Strike was not offered once the first had been seen. */
  public static final String COUNTS = "HANDS_COUNTS";
  /** The start option naming the top side's pile's service game in a four-army game: "HANDS_PILE2:id". */
  public static final String PILE2 = "HANDS_PILE2:";
  static final int PILE = 100000;
  /** The same, for the module. */
  public static final int PILE_SIZE = PILE;
  /** A card's pile and the service's number for it. */
  static int pileOf(int k) { return k / PILE; }
  static int raw(int k) { return k % PILE; }
  /** Start option (0.1.417): the card rules that need no new service step are played hidden too: FIRST_CARD (with its
   *  START_CARD), TURN_FIGHT (the card taken is shown to both, as at the table), SINGLE_COMBAT (the card lost is shown)
   *  and SPARTACUS_DRAW (I Am Spartacus kept out of the opening hands by the service, as HAND_EXCLUDE). BATTLE_DAYS and
   *  FIRST_CHOICE need the service's later rule steps: {@link #DAYS}. */
  public static final String MORE = "HANDS_MORE";
  /** Start option (0.1.419, service 0.6.74 rule steps): BATTLE_DAYS (X26, X28: each later day's new hand dealt without the
   *  cards its side keeps out, a "fresh" deal, up to newHands times a seat) and FIRST_CHOICE (JD31: the card the rule names
   *  dealt shown from the deck as a "choice" deal, and the random card of the hand it replaces put back unseen). */
  public static final String DAYS = "HANDS_DAYS";
  static final String[] DAYS_RULES = { "BATTLE_DAYS", "FIRST_CHOICE:" };
  static boolean daysRule(String o) { for (String r : DAYS_RULES) if (o.startsWith(r)) return true; return false; }
  /** The kind of the deal the rules draw now: "" (ordinary), {@link Hands#FRESH} or a choice ({@link Hands#choiceEnding}). */
  transient String dealKind = "";
  /** This action's cards put back unseen: k (engine number) -> the service's signature ("B!seat!k!sig"). */
  private transient Map<Integer, String> putBacks = new HashMap<>();
  static final String[] MORE_RULES = { "FIRST_CARD:", "TURN_FIGHT:", "SINGLE_COMBAT:" };
  /** The special rules {@link #RULES} registers with the game. */
  static final String[] CARD_RULES = { "START_CARD:", "HAND_EXCLUDE:" };
  /** The number of the last service roll used (0: none yet), or -1 in a game not tied to the dice. */
  int rolls = -1;
  /** Tests: deals made by a stand-in dealer carry no service signature. */
  static boolean verify = true;

  final String module, gameId; final boolean proof;
  /** The service game of each pile (one pile but in a four-army game). */
  final String[] games = new String[2];
  /** ARMIES: each army seat and its side; empty otherwise (the seats are the sides). */
  final Map<String, Side> armySide = new LinkedHashMap<>();
  /** Each stand-in held now and the card number k it stands for. */
  final EnumMap<Card, Integer> live = new EnumMap<>(Card.class);
  /** Every card dealt: its slot (fingerprint and the locked copy), its seat, and once shown its card and salt. */
  final TreeMap<Integer, Hands.Slot> slots = new TreeMap<>();
  final TreeMap<Integer, String> owner = new TreeMap<>();
  final TreeMap<Integer, String[]> shown = new TreeMap<>();
  /** Shown cards given back to the service's deck (a reshuffle). */
  final TreeSet<Integer> back = new TreeSet<>();
  /** The highest deal number applied, by pile. */
  final int[] last = new int[2];
  /** The deals used, by pile and number. */
  @SuppressWarnings("unchecked") final TreeSet<Integer>[] useds = new TreeSet[] { new TreeSet<Integer>(), new TreeSet<Integer>() };
  /** Where the game is: the sum of the actions so far ({@link Hands#nextPlace}), but notes, which either player may record
   *  at any moment. Zeros until the opening deal is made. */
  String place = Hands.OPENING;
  /** An action recorded: the game is at its next place. */
  void moved(Action a) {
    if (a.type == Action.Type.NOTE) return;
    place = Hands.nextPlace(place, a.core() + "|" + (a.seed == null ? "" : a.seed));
    if (rolls >= 0) rolls = Math.max(rolls, a.serviceN());
  }
  /** Deals asked of the service and used by no action, found by the action being applied (both players are told). */
  int unusedNow;
  /** The deals the service has numbered so far that this game never used. */
  int unused() { return last[0] - useds[0].size() + last[1] - useds[1].size(); }

  /** This computer's own cards (and every card once the game is published): k to {card, salt}, or null. Not state. */
  transient IntFunction<String[]> opener;
  /** The seat this computer plays (its hand is shown as the cards they are): a side's name, or an army's in a four-army
   *  game; or null. Not state. */
  transient String viewer;
  /** The game is over and published: every view shows the cards as they are. Not state. */
  transient boolean omniscient;

  // the action being applied
  private transient Deque<Object[]> pending;   // {d, seat, List<Slot>, int[] next, action hash, signature, pile}
  private transient String backNow;
  /** This action's reveals of cards it deals itself (drawn face up): k to {card, salt}. */
  private transient Map<Integer, String[]> faceUp;

  /** Cards of the other side this action shows, and how many of each that side held as it began: a rule must take them. */
  private transient Map<String, List<Card>> others; private transient Map<Card, Integer> heldBefore;
  /** This action's cards handed on by the service (ARMIES): k to {to, fp, locked}. */
  private transient Map<Integer, String[]> passes;

  HiddenHands(String module, String gameId, boolean proof) { this.module = module; this.gameId = gameId; this.proof = proof; games[0] = gameId; }

  /** A four-army game (ARMIES): the armies' seats, and the top side's pile's game. */
  void armies(Allies a, String pile2) {
    for (String x : a.armies()) armySide.put(x, a.side(x));
    if (pile2 == null || pile2.isEmpty()) throw new IllegalArgumentException("hidden hands: the second deck's game is missing");
    games[1] = pile2;
  }
  boolean armies() { return !armySide.isEmpty(); }
  /** The side a seat plays for. */
  Side sideOf(String seat) { Side s = armySide.get(seat); return s != null ? s : Side.valueOf(seat); }
  /** The pile a seat's cards come from. */
  int pileOfSeat(String seat) { return armies() && sideOf(seat) == Side.TOP ? 1 : 0; }
  /** A seat of this game (a deal's or a hand-on's), or an exception. */
  String seatNamed(String seat) {
    if (armies()) { if (!armySide.containsKey(seat)) throw new IllegalArgumentException("hidden hands: no seat " + seat); return seat; }
    return Side.valueOf(seat).name();
  }
  /** The hand a seat holds. */
  List<Card> handOf(Game g, String seat) {
    if (armies() && g.allies != null) { List<Card> h = g.allies.hands.get(seat); return h == null ? Collections.<Card>emptyList() : h; }
    return g.hands.get(sideOf(seat));
  }
  /** The seat that draws for side s now: the side, or in a four-army game the army Game.drawSeat names, else the army
   *  whose hand the side shows. */
  String drawer(Game g, Side s) {
    if (!armies()) return seat(s);
    if (g.drawSeat != null) return g.drawSeat;
    return g.allies == null ? null : g.allies.pointed.get(s);
  }
  /** Whether this computer's player holds the hand the side shows now. */
  boolean views(Game g, Side s) {
    if (viewer == null || s == null) return false;
    if (!armies()) return viewer.equals(seat(s));
    return g.allies != null && viewer.equals(g.allies.pointed.get(s));
  }
  /** The deals used of a pile, and its cards given back, as the service signs them (its own numbers). */
  String usedText(int p) { return Hands.numberText(useds[p]); }
  String backText(int p) { List<Integer> l = new ArrayList<>(); for (int k : back) if (pileOf(k) == p) l.add(raw(k)); return Hands.numberText(l); }

  HiddenHands copy() {
    HiddenHands h = new HiddenHands(module, gameId, proof);
    h.games[1] = games[1]; h.armySide.putAll(armySide);
    h.live.putAll(live); h.slots.putAll(slots); h.owner.putAll(owner); h.shown.putAll(shown); h.back.addAll(back); h.last[0] = last[0]; h.last[1] = last[1]; h.useds[0].addAll(useds[0]); h.useds[1].addAll(useds[1]); h.place = place; h.rolls = rolls; h.published = published;
    h.opener = opener; h.viewer = viewer; h.omniscient = omniscient;
    return h;
  }
  /** Takes the transient parts (this computer's key, side) from the game's previous state (a restore). */
  void keep(HiddenHands old) { if (old != null) { opener = old.opener; viewer = old.viewer; omniscient = old.omniscient; } }

  /** Special rules that look into the deck, move cards between hands or ask what a hand holds: a battle with any of them
   *  is played with open hands (CCA 0.1.321). */
  static final String[] OPEN_RULES = { "START_CARD:", "HAND_EXCLUDE:", "FIRST_CHOICE:", "FIRST_CARD:", "SINGLE_COMBAT:", "TURN_FIGHT:", "BATTLE_DAYS", "SIDE_DECKS", "ARMY_HANDS:" };
  /** Whether hidden hands can be used in this game (start options set): two Command hands, no solo system, no Epic, and
   *  no special rule of {@link #OPEN_RULES} (nor the I Am Spartacus redraw option). */
  public static boolean supported(Game g) {
    boolean more = g.options.contains(MORE) && g.options.contains(RULES), days = more && g.options.contains(DAYS);
    boolean four = g.options.contains(ARMIES) && (g.allies != null || Allies.wanted(g));   // the four-army game (0.1.418): each army a seat, each side's deck a pile
    if (g.solo != null || (g.allies != null || Allies.wanted(g)) && !four || (g.option("SPARTACUS_DRAW") && !more)) return false;   // Epic and team play from 0.1.416 (EPIC): one hand a side, the Overall Commander's
    if ((g.epic != null || g.board.isEpic()) && !g.options.contains(EPIC) && g.options.contains(OPTION)) return false;   // (an Epic game can only have begun hidden with EPIC)
    boolean registered = g.options.contains(RULES);
    for (String o : g.rules()) for (String r : OPEN_RULES) if (o.startsWith(r) && !(registered && cardRule(o)) && !(more && moreRule(o)) && !(days && daysRule(o)) && !(four && fourRule(o))) return false;
    return true;
  }
  static boolean cardRule(String o) { for (String r : CARD_RULES) if (o.startsWith(r)) return true; return false; }
  static boolean moreRule(String o) { for (String r : MORE_RULES) if (o.startsWith(r)) return true; return false; }
  /** The rules the four-army game plays with hidden hands: its own decks and hands, and the start cards it does not give. */
  static boolean fourRule(String o) { return o.equals("SIDE_DECKS") || o.startsWith(Allies.HANDS) || o.startsWith("START_CARD:"); }

  /** The scenario's card rules as the service registers them ({@link #RULES}), or null when it has none: fp is the
   *  SHA-256 of their lines as the scenario gives them, so both computers work out the same rules from their own copy.
   *  START_CARD cards, side TOP first, in the order written, are dealt face up; HAND_EXCLUDE cards are kept out of that
   *  side's opening hand. Nothing is taken out (DECK_REMOVE is the registered deck's, {@link #DECK1}). */
  public static Hands.Rules cardRules(Scenario sc, Set<String> startOptions) {
    List<String> lines = new ArrayList<>(sc.options); if (startOptions.contains(Game.OPTIONAL_RULES)) lines.addAll(sc.optionals);
    boolean more = startOptions.contains(MORE);
    if (startOptions.contains(ARMIES)) return null;   // the four-army game gives no start card (Allies.deal)
    boolean days = more && startOptions.contains(DAYS);
    lines.removeIf(o -> !cardRule(o) && !(more && o.equals("SPARTACUS_DRAW")) && !(days && daysRule(o)));
    if (lines.isEmpty()) return null;
    List<String[]> up = new ArrayList<>(), no = new ArrayList<>();
    for (Side s : Side.values()) for (String o : lines) {
      if (o.startsWith("START_CARD:" + s + "=")) for (String c : o.substring(o.indexOf('=') + 1).split(",")) up.add(new String[] { seat(s), Card.valueOf(c).name() });
      if (o.startsWith("HAND_EXCLUDE:" + s + "=") || o.equals("SPARTACUS_DRAW")) for (String c : (o.equals("SPARTACUS_DRAW") ? Card.I_AM_SPARTACUS.name() : o.substring(o.indexOf('=') + 1)).split(",")) { String n = Card.valueOf(c).name(); boolean had = false; for (String[] e : no) had |= e[0].equals(seat(s)) && e[1].equals(n); if (!had) no.add(new String[] { seat(s), n }); }
    }
    List<String[]> choice = new ArrayList<>(); int newHands = 0;
    if (days) for (String o : lines) {
      if (o.startsWith("FIRST_CHOICE:")) { String[] f = o.substring(13).split("[=:]"); choice.add(new String[] { seat(Side.valueOf(f[0])), Card.valueOf(f[1]).name() }); }
      if (o.startsWith("BATTLE_DAYS=") && !no.isEmpty()) newHands = Math.max(0, Math.min(4, Integer.parseInt(o.substring(12)) - 1));   // each later day a new hand without the cards kept out
    }
    return new Hands.Rules(Hands.sha256(String.join("\n", lines)), up, Collections.emptyList(), no, choice, newHands);
  }
  /** The START action's record of the card rules: "0!RULES!k:fp,...!sig" ("-" when no card is dealt face up), with
   *  each face-up card as a reveal. */
  public static final String RULES_SEAT = "RULES";
  public static String rulesText(List<Hands.FaceUp> up, String sig) {
    List<Hands.Slot> sl = new ArrayList<>(); for (Hands.FaceUp f : up) sl.add(new Hands.Slot(f.k, f.fp, null));
    return "0!" + RULES_SEAT + "!" + (sl.isEmpty() ? "-" : Hands.wire(sl)) + "!" + sig;
  }

  /** The Command deck a game deals from (card names, as the service registers it): the battle's own deck, less the
   *  cards the scenario takes out (DECK_REMOVE, as {@link Game}'s deck and {@link Game#makeup()}) in games started with
   *  {@link #DECK1}. Before 0.1.410 the whole 60-card deck was registered, so a scenario that removes cards (the Marian
   *  deck and 25 others) could be dealt one it had taken out; those games keep the deck they were registered with. */
  public static List<String> deckOf(Scenario sc, Set<String> startOptions) {
    List<String> l = new ArrayList<>();
    boolean epicDeck = startOptions.contains(EPIC) && sc.cols >= 20;   // an Epic battle (0.1.416): the Epic deck, as Game.makeup
    for (Card c : Card.values()) for (int i = 0; i < (epicDeck ? c.epicCount : c.count); i++) l.add(c.name());
    if (startOptions.contains(DECK1)) for (String o : sc.options) if (o.startsWith("DECK_REMOVE:")) for (String kv : o.substring(12).split(",")) {
      String[] f = kv.split("="); for (int i = 0; i < (f.length > 1 ? Integer.parseInt(f[1]) : 1); i++) l.remove(f[0]);
    }
    if (startOptions.contains(ARMIES)) for (String o : sc.options) if (o.startsWith(Allies.DECK_REMOVE)) for (String kv : o.substring(Allies.DECK_REMOVE.length()).split(",")) {   // each side's deck, as Allies.deckRemove
      String[] f = kv.split("="); for (int i = 0; i < (f.length > 1 ? Integer.parseInt(f[1]) : 1); i++) l.remove(f[0]);
    }
    return l;
  }
  /** The seat name a side's cards are dealt to. */
  static String seat(Side s) { return s.name(); }
  String context(int k, String seat) { return Hands.context(module, games[pileOf(k)], raw(k), seat); }
  /** The service game card k was dealt from. */
  String gameOf(int k) { return games[pileOf(k)]; }

  // ---------------------------------------------------------------- what the module asks the service for

  /** A refused fresh action: what it needs from the service before it can be applied. */
  public abstract static class Need extends IllegalArgumentException { Need(String m) { super(m); } }
  /** count cards dealt to side. */
  public static final class NeedDeal extends Need { public final Side side; public final int count;
    /** The seat dealt to (the side's name, or an army's), and the service game (the pile) it is dealt from. */
    public final String seat, game;
    /** Where the deal is made, the deals used before it and the cards given back: the service signs them. */
    public final String place, used, back; /** The last roll used, or -1 ({@link #ROLLS}). */ public final int rolls;
    /** The kind of deal (0.1.419): "" ordinary, {@link Hands#FRESH} a new hand, or "|choice:i" a rule's choice card
     *  (ask HandService.choice for entry {@link #choice}). */
    public final String kind; public final int choice;
    NeedDeal(Side s, String seat, String game, int n, String place, String used, String back, int rolls) { this(s, seat, game, n, place, used, back, rolls, ""); }
    NeedDeal(Side s, String seat, String game, int n, String place, String used, String back, int rolls, String kind) { super("hidden hands: a deal of " + n + " to " + seat + " is needed"); side = s; this.seat = seat; this.game = game; count = n; this.place = place; this.used = used; this.back = back; this.rolls = rolls;
      this.kind = kind == null ? "" : kind; choice = this.kind.startsWith("|choice:") ? Integer.parseInt(this.kind.substring(8)) : -1; } }
  /** Card k, held by seat, put back into the deck unseen (JD31's random card): its holder's computer asks the service. */
  public static final class NeedPutBack extends Need { public final int k; public final String seat, game;
    NeedPutBack(int k, String seat, String game) { super("hidden hands: card " + k + " must be put back"); this.k = k; this.seat = seat; this.game = game; } }
  /** A card put back unseen as an action records it: "B!seat!k!sig" (k the service's number). */
  public static String putBackText(String seat, int k, String sig) { return "B!" + seat + "!" + k + "!" + sig; }
  /** These cards shown (k: owner's computer reveals its own; another's through the service, for a rule). owners: each
   *  card's seat; games: the service game of each (ask it for the service's number, {@link #serviceNumber}). */
  public static final class NeedReveal extends Need { public final List<Integer> ks; public final List<String> owners, games; public final String reason;
    NeedReveal(List<Integer> ks, List<String> owners, List<String> games, String reason) { super("hidden hands: cards " + ks + " must be shown"); this.ks = ks; this.owners = owners; this.games = games; this.reason = reason; } }
  /** These shown cards given back to the service's deck: {k, card, salt}, all of one service game. */
  public static final class NeedBack extends Need { public final List<String[]> cards; public final String game;
    NeedBack(List<String[]> c, String game) { super("hidden hands: " + c.size() + " cards must go back to the deck"); cards = c; this.game = game; } }
  /** Card k handed on by its holder's computer to the seat to (a four-army game's trade): the service locks it again. */
  public static final class NeedPass extends Need { public final int k; public final String from, to, game;
    NeedPass(int k, String from, String to, String game) { super("hidden hands: card " + k + " must be handed on to " + to); this.k = k; this.from = from; this.to = to; this.game = game; } }
  /** The service's own number for card k (its pile's). */
  public static int serviceNumber(int k) { return raw(k); }
  /** A hand-on as an action records it: "P!to!k:fp:locked!sig" (k the service's number). */
  public static String passText(String to, Hands.Slot x, String sig) { return "P!" + to + "!" + Hands.wire(Collections.singletonList(x)) + "!" + sig; }

  /** A deal as an action records it: "d!seat!slots!sig". */
  public static String dealText(int d, String seat, List<Hands.Slot> slots, String sig) { return d + "!" + seat + "!" + Hands.wire(slots) + "!" + sig; }
  /** A shown card as an action records it: "k!card!salt". */
  public static String revealText(int k, String card, String salt) { return k + "!" + card + "!" + salt; }

  // ---------------------------------------------------------------- applying an action

  /** Before the rules: check the action's deals, and turn every held card it reveals into the card it is. */
  void begin(Game g, Action a) {
    others = new HashMap<>(); heldBefore = new HashMap<>(); unusedNow = 0; passes = new HashMap<>();
    Side actor = a.type == Action.Type.NOTE || a.type == Action.Type.OVERRIDE || g.decision == null ? null : g.decision.side;   // (a note or a change of the rules names any side: no card is shown on its word)
    pending = new ArrayDeque<>(); backNow = a.hback; faceUp = new HashMap<>(); putBacks = new HashMap<>(); dealKind = "";
    String hash = Fair.actionHash(a.core()); current = a.core();
    int[] d0 = { last[0], last[1] }; Set<Integer> dealtNow = new HashSet<>();
    startUp = null;
    if (g.turn == 0 && g.options.contains(RULES) && cardRules(g.scenario, g.options) != null) startCards(g, a);
    for (String t : a.hdeals) {
      String[] f = t.split("!", 4);
      if (f.length != 4) throw new IllegalArgumentException("hidden hands: bad deal");
      if (f[0].equals("0")) continue;   // the card rules (startCards)
      if (f[0].equals("P")) { pass(f, hash); continue; }   // a card handed on (ARMIES)
      if (f[0].equals("B")) {   // a card put back unseen (DAYS, JD31): checked as the rule puts it back (putBack)
        String s = seatNamed(f[1]); int k = pileOfSeat(s) * PILE + Integer.parseInt(f[2]);
        if (putBacks.containsKey(k)) throw new IllegalArgumentException("hidden hands: card " + f[2] + " put back twice");
        putBacks.put(k, s + "!" + f[3]); continue;
      }
      int d = Integer.parseInt(f[0]); String s = seatNamed(f[1]); int p = pileOfSeat(s); List<Hands.Slot> sl = Hands.unwire(f[2]);
      if (d <= d0[p] || sl.isEmpty()) throw new IllegalArgumentException("hidden hands: deal " + d + " out of order");
      for (Hands.Slot x : sl) { if (x.k < 1 || x.k >= PILE || slots.containsKey(p * PILE + x.k) || !dealtNow.add(p * PILE + x.k)) throw new IllegalArgumentException("hidden hands: card " + x.k + " dealt twice"); }
      if (verify && !proof && !Hands.dealSigned(module, games[p], d, hash, s, sl, f[3])) throw new IllegalArgumentException("hidden hands: deal " + d + " does not check out");
      d0[p] = d; pending.add(new Object[] { d, s, sl, new int[1], hash, f[3], p });   // (with proof its signature is checked as it is drawn: draw)
    }
    for (String t : a.hreveals) {
      String[] f = t.split("!", 3);
      if (f.length != 3) throw new IllegalArgumentException("hidden hands: bad reveal");
      int k = Integer.parseInt(f[0]); Card c = Card.valueOf(f[1]);
      if (c.isHidden()) throw new IllegalArgumentException("hidden hands: card " + k + " is not a card");
      if (isStartCard(k)) continue;   // a start card of the card rules (startCards)
      if (dealtNow.contains(k)) { faceUp.put(k, new String[] { f[1], f[2] }); continue; }   // dealt by this action: drawn face up
      Card ph = standIn(k);
      if (ph == null) throw new IllegalArgumentException("hidden hands: card " + k + " is not held");
      if (!slots.get(k).fp.equals(Hands.fingerprint(context(k, owner.get(k)), f[1], f[2]))) throw new IllegalArgumentException("hidden hands: card " + k + " does not match what was dealt");
      live.remove(ph); shown.put(k, new String[] { f[1], f[2] });
      g.swapCard(ph, c);
      if (sideOf(owner.get(k)) != actor) others.computeIfAbsent(owner.get(k), x -> new ArrayList<>()).add(c);
    }
    for (Map.Entry<String, List<Card>> e : others.entrySet()) for (Card c : e.getValue()) heldBefore.put(c, Collections.frequency(handOf(g, e.getKey()), c));
  }
  /** A card handed on by its holder to a partner (ARMIES): "P!to!k:fp:locked!sig", signed by the service for this action. */
  private void pass(String[] f, String hash) {
    if (!armies()) throw new IllegalArgumentException("hidden hands: a card handed on in a game without army seats");
    String to = seatNamed(f[1]); List<Hands.Slot> sl = Hands.unwire(f[2]);
    if (sl.size() != 1) throw new IllegalArgumentException("hidden hands: bad hand-on");
    Hands.Slot x = sl.get(0); int k = pileOfSeat(to) * PILE + x.k; String from = owner.get(k);
    if (from == null || !live.containsValue(k) || from.equals(to) || pileOfSeat(from) != pileOfSeat(to) || passes.containsKey(k)) throw new IllegalArgumentException("hidden hands: card " + x.k + " cannot be handed on to " + to);
    if (verify && !Fair.serviceSigned(Hands.passMessage(module, games[pileOfSeat(to)], hash, from, to, x.k, x.fp), f[3])) throw new IllegalArgumentException("hidden hands: the hand-on of card " + x.k + " does not check out");
    passes.put(k, new String[] { to, x.fp, x.locked });
  }
  /** This START action's face-up start cards, in order, not yet given to their side. */
  private transient Deque<Hands.FaceUp> startUp;
  /** Checks the START action's card rules against this computer's own scenario and the service's signature. */
  private void startCards(Game g, Action a) {
    Hands.Rules r = cardRules(g.scenario, g.options);
    String rec = null; for (String t : a.hdeals) if (t.startsWith("0!")) { if (rec != null) throw new IllegalArgumentException("hidden hands: card rules twice"); rec = t; }
    if (rec == null) throw new IllegalArgumentException("hidden hands: the card rules are missing");
    String[] f = rec.split("!", 4);
    if (f.length != 4 || !f[1].equals(RULES_SEAT)) throw new IllegalArgumentException("hidden hands: bad card rules");
    List<Hands.Slot> sl = f[2].equals("-") ? Collections.emptyList() : Hands.unwire(f[2]);
    List<Hands.FaceUp> up = new ArrayList<>();
    for (int i = 0; i < sl.size(); i++) {
      Hands.Slot x = sl.get(i); String[] c = null;
      for (String t : a.hreveals) { String[] v = t.split("!", 3); if (v.length == 3 && Integer.parseInt(v[0]) == x.k) c = new String[] { v[1], v[2] }; }
      if (c == null || i >= r.faceUp.size()) throw new IllegalArgumentException("hidden hands: start card " + x.k + " not shown");
      up.add(new Hands.FaceUp(x.k, r.faceUp.get(i)[0], c[0], c[1], x.fp));
    }
    if (verify ? !Hands.rulesSigned(module, gameId, r, up, f[3]) : !unsignedOk(r, up)) throw new IllegalArgumentException("hidden hands: the card rules do not check out");
    startUp = new ArrayDeque<>(up);
  }
  private boolean isStartCard(int k) { if (startUp != null) for (Hands.FaceUp u : startUp) if (u.k == k) return true; return false; }
  /** Tests (a stand-in dealer, no signature): the cards and fingerprints still match the rules. */
  private boolean unsignedOk(Hands.Rules r, List<Hands.FaceUp> up) {
    if (up.size() != r.faceUp.size()) return false;
    for (int i = 0; i < up.size(); i++) { Hands.FaceUp c = up.get(i);
      if (c.k != i + 1 || !c.card.equals(r.faceUp.get(i)[1]) || !c.fp.equals(Hands.fingerprint(Hands.context(module, gameId, c.k, c.seat), c.card, c.salt))) return false; }
    return true;
  }
  /** A start card the rules give side s: the next face-up card of the registration (shown, card k of deal 0). */
  Card startCard(Side s, Card want) {
    Hands.FaceUp f = startUp == null ? null : startUp.poll();
    if (f == null || !f.seat.equals(seat(s)) || !f.card.equals(want.name())) throw new IllegalArgumentException("hidden hands: start card " + want + " for " + s + " not dealt");
    slots.put(f.k, new Hands.Slot(f.k, f.fp, null)); owner.put(f.k, seat(s)); shown.put(f.k, new String[] { f.card, f.salt });
    return want;
  }
  /** Whether the opening deals leave the excluded cards out (the service did it): HAND_EXCLUDE is then not played here. */
  boolean excludedByService(Game g) { return g.options.contains(RULES); }
  /** DAYS: side s's later hands are dealt fresh (without the cards it keeps out), as the registered rules' newHands say. */
  boolean freshFor(Game g, Side s) {
    if (!g.options.contains(DAYS) || !excludedByService(g)) return false;
    Hands.Rules r = cardRules(g.scenario, g.options);
    if (r == null || r.newHands <= 0) return false;
    for (String[] x : r.notOpening) if (x[0].equals(seat(s))) return true;
    return false;
  }

  /** A shown card c of side from now held by side to (TURN_FIGHT): the card number follows it, so a reshuffle gives back
   *  the right copy. */
  void handedOver(Card c, Side from, Side to) {
    if (c.isHidden()) return;
    for (Map.Entry<Integer, String[]> e : shown.descendingMap().entrySet())
      if (seat(from).equals(owner.get(e.getKey())) && e.getValue()[0].equals(c.name()) && !back.contains(e.getKey()) && !live.containsValue(e.getKey())) { owner.put(e.getKey(), seat(to)); return; }
  }

  /** The stand-in held for card k, or null. */
  Card standIn(int k) { for (Map.Entry<Card, Integer> e : live.entrySet()) if (e.getValue() == k) return e.getKey(); return null; }

  /** A card drawn for side s: the next card of this action's deal to s (its stand-in, or the card itself when the action
   *  shows it as it is drawn). */
  Card draw(Game g, Side s, int want) {
    String seat = s == null ? null : drawer(g, s);
    if (seat == null) throw new IllegalStateException("hidden hands: a draw without its seat");
    int p = pileOfSeat(seat);
    Object[] d = pending.peek();
    if (d == null || !d[1].equals(seat)) throw new NeedDeal(s, seat, games[p], dealKind.startsWith("|choice:") ? 1 : Math.max(1, want), place, usedText(p), backText(p), rolls, dealKind);
    @SuppressWarnings("unchecked") List<Hands.Slot> sl = (List<Hands.Slot>) d[2]; int[] next = (int[]) d[3];
    if (next[0] == 0 && proof) {   // the deal was made here in the game, from this deck, for this action
      if (verify && !Hands.dealSigned(module, games[p], (Integer) d[0], place, (String) d[4], seat, sl, usedText(p), backText(p), rolls, dealKind, (String) d[5]))
        throw new IllegalArgumentException("hidden hands: deal " + d[0] + " does not check out");
      unusedNow += (Integer) d[0] - last[p] - 1;
    }
    Hands.Slot x0 = sl.get(next[0]++);
    if (next[0] >= sl.size()) { pending.remove(); last[p] = (Integer) d[0]; useds[p].add(last[p]); }
    int k = p * PILE + x0.k; Hands.Slot x = new Hands.Slot(k, x0.fp, x0.locked);
    slots.put(k, x); owner.put(k, seat);
    String[] up = faceUp.remove(k);
    if (up != null) {   // shown as it is drawn (no CCA card is; kept as CCN and Neptune have it)
      if (!x.fp.equals(Hands.fingerprint(context(k, seat), up[0], up[1]))) throw new IllegalArgumentException("hidden hands: card " + x0.k + " does not match what was dealt");
      shown.put(k, up);
      return Card.valueOf(up[0]);
    }
    for (Card c : Card.values()) if (c.isHidden() && !live.containsKey(c)) { live.put(c, k); return c; }
    throw new IllegalStateException("hidden hands: more hidden cards than stand-ins");
  }

  /** Stand-in ph of the hand goes back into the deck unseen (JD31's random card; DAYS): the action must carry the
   *  service's signed put-back, asked for by the holder's computer. */
  void putBack(Card ph) {
    Integer k = live.get(ph); if (k == null) throw new IllegalArgumentException("hidden hands: a card put back that is not held");
    String s = owner.get(k), x = putBacks.remove(k);
    if (x == null) throw new NeedPutBack(k, s, gameOf(k));
    String[] f = x.split("!", 2);
    if (!f[0].equals(s)) throw new IllegalArgumentException("hidden hands: card " + raw(k) + " put back by another seat");
    if (verify && !Hands.putBackSigned(module, gameOf(k), Fair.actionHash(current), s, raw(k), f[1])) throw new IllegalArgumentException("hidden hands: the put-back of card " + raw(k) + " does not check out");
    live.remove(ph); back.add(k);
  }
  /** The core of the action being applied (its fingerprint signs the put-back). */
  transient String current;

  /** The discards go back into the deck: the service must have them back first. */
  void reshuffle(Game g) { reshuffle(g, null); }
  /** The same for one side's own deck (ARMIES: its pile), or the one deck (side null). Returns the cards of the discard
   *  pile that go back into that deck: with two decks alike, a side's cards there are those its pile dealt, shown, and no
   *  longer in a hand nor the card it plays now (as Game.reshuffleSide). */
  List<Card> reshuffle(Game g, Side side) {
    // a card discarded by this same step is still face down here: shown first, or the cards given back would change once it is (31 Dec 2026)
    List<Integer> down = new ArrayList<>(); List<String> whose = new ArrayList<>(), in = new ArrayList<>();
    for (Card c : g.discard) if (c.isHidden() && live.containsKey(c)) { down.add(live.get(c)); whose.add(owner.get(live.get(c))); in.add(gameOf(live.get(c))); }
    if (!down.isEmpty()) throw new NeedReveal(down, whose, in, "a card leaves the hand");
    int p = side == null ? 0 : armies() && side == Side.TOP ? 1 : 0;
    boolean playing = side != null && g.played != null && g.active == side; Card now = g.played;
    List<String[]> give = new ArrayList<>(); Set<Integer> used = new HashSet<>(); List<Card> cards = new ArrayList<>();
    for (Card c : g.discard) for (Map.Entry<Integer, String[]> e : shown.entrySet())
      if (pileOf(e.getKey()) == p && (side == null || side == sideOf(owner.get(e.getKey()))) && !back.contains(e.getKey()) && !used.contains(e.getKey()) && e.getValue()[0].equals(c.name()) && !live.containsValue(e.getKey()) && !inHand(g, e.getKey(), c)) {
        if (playing && c == now) { playing = false; used.add(e.getKey()); continue; }   // (the copy it plays now)
        used.add(e.getKey()); give.add(new String[] { String.valueOf(e.getKey()), e.getValue()[0], e.getValue()[1] }); cards.add(c); break; }
    if (give.isEmpty()) return cards;
    StringBuilder ks = new StringBuilder(); for (String[] x : give) { if (ks.length() > 0) ks.append(','); ks.append(x[0]); }
    String want = backNow == null ? null : backNow.split(";", 2)[0];   // (one group for each reshuffle of the step, in order)
    if (!ks.toString().equals(want)) throw new NeedBack(give, games[p]);
    for (String[] x : give) back.add(Integer.parseInt(x[0]));
    backNow = backNow.contains(";") ? backNow.substring(backNow.indexOf(';') + 1) : null;
    return cards;
  }
  /** Shown card k is still one of the copies of c held in a hand (shown there, not yet played). */
  private boolean inHand(Game g, int k, Card c) {
    String s = owner.get(k); if (s == null || !handOf(g, s).contains(c)) return false;
    int held = Collections.frequency(handOf(g, s), c), later = 0;   // the hand's copies are the latest shown copies of c owned by s
    for (Map.Entry<Integer, String[]> e : shown.descendingMap().entrySet()) if (s.equals(owner.get(e.getKey())) && e.getValue()[0].equals(c.name()) && !back.contains(e.getKey())) { if (e.getKey() == k) return later < held; later++; }
    return false;
  }

  /** After the rules: every deal used, and every hidden card still in its owner's hand. */
  void end(Game g) {
    if (!pending.isEmpty()) throw new IllegalArgumentException("hidden hands: a deal was not used");
    if (startUp != null && !startUp.isEmpty()) throw new IllegalArgumentException("hidden hands: a start card was not given");
    startUp = null;
    if (!faceUp.isEmpty()) throw new IllegalArgumentException("hidden hands: a card shown that was not drawn");
    if (backNow != null) throw new IllegalArgumentException("hidden hands: cards given back without a reshuffle");
    if (!putBacks.isEmpty()) throw new IllegalArgumentException("hidden hands: a card put back that no rule puts back");
    for (Map.Entry<String, List<Card>> e : others.entrySet()) for (Card c : e.getValue())
      if (heldBefore.get(c) - Collections.frequency(handOf(g, e.getKey()), c) < Collections.frequency(e.getValue(), c)) throw new IllegalArgumentException("hidden hands: a card of the other side shown that no rule takes");
    List<Integer> ks = new ArrayList<>(); List<String> who = new ArrayList<>(), in = new ArrayList<>();
    for (Map.Entry<Card, Integer> e : live.entrySet()) {
      int k = e.getValue(); String s = owner.get(k);
      if (handOf(g, s).contains(e.getKey()) || g.epic != null && sideOf(s) == g.active && g.epic.drawn.contains(e.getKey())) { if (passes.containsKey(k)) throw new IllegalArgumentException("hidden hands: card " + raw(k) + " handed on but kept"); continue; }   // (Epic: the Order One Unit draw, face down until kept or discarded)
      String to = armies() ? g.allies.partner(s) : null;
      if (to != null && !to.equals(s) && handOf(g, to).contains(e.getKey())) {   // four armies: given to the partner (the trade): handed on by the service
        String[] x = passes.remove(k);
        if (x == null) throw new NeedPass(k, s, to, gameOf(k));
        if (!x[0].equals(to)) throw new IllegalArgumentException("hidden hands: card " + raw(k) + " handed on to another seat");
        owner.put(k, to); slots.put(k, new Hands.Slot(k, x[1], x[2]));
        continue;
      }
      ks.add(k); who.add(s); in.add(gameOf(k));
    }
    if (!passes.isEmpty()) throw new IllegalArgumentException("hidden hands: a card handed on that did not go to the partner");
    if (!ks.isEmpty()) throw new NeedReveal(ks, who, in, "a card leaves the hand");
    pending = null; faceUp = null; passes = null;
  }

  // ---------------------------------------------------------------- the game over: every card published

  /** The table note that records every card once the service has published them (the game is over):
   *  "NOTE|HANDS|side|k!card!salt;..". Saves and logs then carry every card, so replays, films and reports show them
   *  without the service (as CCN UE, PR 264). */
  public static final String PUBLISH = "HANDS";
  /** The publish note's text: every card dealt. cards: k to {card, salt}. */
  public static String publishText(Map<Integer, String[]> cards) {
    StringBuilder b = new StringBuilder();
    for (Map.Entry<Integer, String[]> c : new TreeMap<>(cards).entrySet()) {
      if (b.length() > 0) b.append(';');
      b.append(revealText(c.getKey(), c.getValue()[0], c.getValue()[1]));
    }
    return b.toString();
  }
  static Map<Integer, String[]> parsePublish(String text) {
    Map<Integer, String[]> m = new HashMap<>();
    if (text == null || text.isEmpty()) return m;
    for (String e : text.split(";")) {
      String[] f = e.split("!", 3);
      if (f.length != 3) throw new IllegalArgumentException("hidden hands: bad published card");
      m.put(Integer.parseInt(f[0]), new String[] { f[1], f[2] });
    }
    return m;
  }
  /** Every card in a recorded history's publish note, as an opener (null if it has none): replays then show them all. */
  static IntFunction<String[]> publishedIn(List<String> encoded) {
    Map<Integer, String[]> all = null;
    for (String e : encoded) if (e.startsWith("NOTE|" + PUBLISH + "|")) all = parsePublish(Action.decode(e).arg(2));
    if (all == null) return null;
    final Map<Integer, String[]> m = all;
    return m::get;
  }
  /** Applies a publish note: each card still hidden is checked against what was dealt and turned into the card it is. */
  void publish(Game g, String text) {
    Map<Integer, String[]> m = parsePublish(text);
    for (Map.Entry<Card, Integer> e : new ArrayList<>(live.entrySet())) {
      int k = e.getValue(); String[] c = m.get(k);
      if (c == null) throw new IllegalArgumentException("hidden hands: card " + k + " is not among the published cards");
      Card real;
      try { real = Card.valueOf(c[0]); } catch (IllegalArgumentException x) { throw new IllegalArgumentException("hidden hands: card " + k + " is not a card"); }
      if (real.isHidden() || !slots.get(k).fp.equals(Hands.fingerprint(context(k, owner.get(k)), c[0], c[1]))) throw new IllegalArgumentException("hidden hands: card " + k + " does not match what was dealt");
      live.remove(e.getKey()); shown.put(k, c); g.swapCard(e.getKey(), real);
    }
    published = true;
  }
  /** The cards have been published into the game (state). */
  boolean published;

  // ---------------------------------------------------------------- this computer's fresh actions

  /** The game went on after this action asked the service for something: its deals are for another place now, so they are
   *  dropped and asked for again (with the cards shown as they were dealt). */
  static void askAgain(Game g, Action a) {
    String now = g.hh == null ? Hands.OPENING : g.hh.place;
    if (a.askedAt != null && !a.askedAt.equals(now)) {
      Set<String> dealt = new HashSet<>(); for (String d : a.hdeals) if (!d.startsWith("0!") && !d.startsWith("P!") && !d.startsWith("B!")) { String[] f = d.split("!", 4); int p = g.hh == null ? 0 : g.hh.pileOfSeat(f[1]); for (Hands.Slot x : Hands.unwire(f[2])) dealt.add(String.valueOf(p * PILE + x.k)); }
      a.hreveals.removeIf(x -> dealt.contains(x.substring(0, x.indexOf('!')))); a.hdeals.removeIf(d -> !d.startsWith("0!")); a.hback = null;
    }
    a.askedAt = now;
  }
  /** Readies a fresh action of this computer's player: the hidden card it names (a card played, chosen or used to react)
   *  is revealed from this computer's own cards. */
  public static Action prepare(Game g, Action a) {
    HiddenHands h = g.hh;
    if (h != null && h.proof) askAgain(g, a);
    if (h == null || h.opener == null || h.viewer == null) return a;
    Decision d = g.decision;
    if (a.type == Action.Type.CHOOSE_CARD && "FIRST_CHARGE".equals(a.arg(0)) && g.firstChoice() != null) {   // JD31 (DAYS): a choice card held already is shown
      Card want = Card.valueOf(g.firstChoice()[1]); List<Card> mine = h.handOf(g, h.viewer);
      if (!mine.contains(want)) for (Card c : mine) if (c.isHidden() && h.seen(c) == want) { int k = h.live.get(c); String[] o = h.opener.apply(k); a.withReveal(revealText(k, o[0], o[1])); break; }
      return a;
    }
    Card named = null;
    try {
      if (a.type == Action.Type.PLAY_CARD || a.type == Action.Type.CHOOSE_CARD) named = a.arg(0) == null ? null : Card.valueOf(a.arg(0));
      else if (a.type == Action.Type.RESPOND) named = cardOfResponse(a.arg(0));
    } catch (IllegalArgumentException e) { named = null; }
    if (named == null || named.isHidden()) return a;
    String me = h.viewer; List<Card> mine = h.handOf(g, me);
    if (d != null && d.kind == Decision.Kind.ALLY && a.type == Action.Type.CHOOSE_CARD && g.allies != null && (g.allies.stage == 1 || g.allies.stage == 2)) {   // four armies, the trade: the card given stays face down (the action names its stand-in; the service hands it on)
      for (Card c : mine) if (c.isHidden() && h.seen(c) == named) { a.args.set(0, c.name()); return a; }
      return a;
    }
    if (d != null && d.kind == Decision.Kind.EPIC_KEEP && a.type == Action.Type.CHOOSE_CARD && g.epic != null) {   // Epic Order One Unit: the card kept stays face down (the action names its stand-in)
      for (Card c : g.epic.drawn) if (c.isHidden() && h.seen(c) == named) { a.args.set(0, c.name()); return a; }
      return a;
    }
    if (a.type == Action.Type.PLAY_CARD && g.epic != null && named != Card.COUNTER_ATTACK && a.args.size() > 1 && a.arg(1).endsWith(":I")) {   // Epic Inspired Field General: both copies are played
      int need = 2 - Collections.frequency(mine, named);
      for (Card c : mine) if (need > 0 && c.isHidden() && h.seen(c) == named) { int k = h.live.get(c); String[] o = h.opener.apply(k); a.withReveal(revealText(k, o[0], o[1])); need--; }
      return a;
    }
    if (mine.contains(named)) return a;   // shown already
    for (Card c : mine) if (c.isHidden() && h.seen(c) == named) {
      int k = h.live.get(c); String[] o = h.opener.apply(k);
      a.withReveal(revealText(k, o[0], o[1])); return a;
    }
    return a;
  }
  /** The card a reaction plays (First Strike; an ambush plays Order Light Troops), or null. */
  static Card cardOfResponse(String r) {
    if ("FIRST_STRIKE".equals(r)) return Card.FIRST_STRIKE;
    if ("AMBUSH".equals(r)) return Card.ORDER_LIGHT;
    return null;
  }
  /** Adds to the action the reveals of this computer's own cards among those needed; true when no other is needed. */
  public static boolean revealOwn(Game g, Action a, NeedReveal n) {
    HiddenHands h = g.hh; boolean all = true;
    for (int k : n.ks) {
      String[] o = h == null || h.opener == null ? null : h.opener.apply(k);
      if (o != null && h.slots.containsKey(k) && h.slots.get(k).fp.equals(Hands.fingerprint(h.context(k, h.owner.get(k)), o[0], o[1]))) a.withReveal(revealText(k, o[0], o[1]));
      else if (o != null && dealtHere(h, a, k, o)) a.withReveal(revealText(k, o[0], o[1]));   // dealt by this same action and gone from the hand at once (BATTLE_DAYS: the last draw of a day)
      else all = false;
    }
    return all;
  }

  /** Card k is one of this action's own deals, and o is it. */
  private static boolean dealtHere(HiddenHands h, Action a, int k, String[] o) {
    for (String t : a.hdeals) { String[] f = t.split("!", 4); if (f.length != 4 || f[0].equals("0") || f[0].equals("P") || f[0].equals("B")) continue;
      int p = h.pileOfSeat(f[1]);
      for (Hands.Slot x : Hands.unwire(f[2])) if (p * PILE + x.k == k) return x.fp.equals(Hands.fingerprint(h.context(k, f[1]), o[0], o[1])); }
    return false;
  }

  // ---------------------------------------------------------------- views

  /** The card a stand-in is, as this computer knows it (its own cards; every card once published), else the stand-in. */
  Card seen(Card c) {
    if (c == null || !c.isHidden() || opener == null) return c;
    Integer k = live.get(c); if (k == null) return c;
    if (!omniscient && viewer != null && !viewer.equals(owner.get(k))) return c;
    String[] o = opener.apply(k);
    return o != null && slots.get(k).fp.equals(Hands.fingerprint(context(k, owner.get(k)), o[0], o[1])) ? Card.valueOf(o[0]) : c;
  }
  List<Card> seen(List<Card> l) {
    boolean any = false; for (Card c : l) if (c.isHidden()) { any = true; break; }
    if (!any) return l;
    List<Card> out = new ArrayList<>(l.size()); for (Card c : l) out.add(seen(c)); return out;
  }
  int kOf(Card ph) { Integer k = live.get(ph); return k == null ? -1 : k; }
  List<Hands.Slot> held(String seat) { List<Hands.Slot> l = new ArrayList<>(); for (int k : live.values()) if (seat.equals(owner.get(k))) l.add(slots.get(k)); l.sort(Comparator.comparingInt(x -> x.k)); return l; }
  Map<Integer, String[]> shownCards() { return Collections.unmodifiableMap(shown); }

  /** A public digest of the hidden state (stand-ins and their numbers; the cards shown). */
  @Override public String toString() { return live + "|" + shown.keySet() + "|" + back + "|" + last[0] + (armies() ? "/" + last[1] : "") + (proof ? "|" + Hands.numberText(useds[0]) + (armies() ? "/" + Hands.numberText(useds[1]) : "") + "@" + place : "") + (published ? "|published" : ""); }
}
