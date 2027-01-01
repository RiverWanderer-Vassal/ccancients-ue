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
 * Off in bot, solo, hot-seat and offline games, in the four-army game, and in battles whose special rules look into the deck or at a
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
  /** Start option (0.1.417): the card rules that need no new service step are played hidden too: FIRST_CARD (with its
   *  START_CARD), TURN_FIGHT (the card taken is shown to both, as at the table), SINGLE_COMBAT (the card lost is shown)
   *  and SPARTACUS_DRAW (I Am Spartacus kept out of the opening hands by the service, as HAND_EXCLUDE). BATTLE_DAYS is
   *  ready here (hands discarded face up and given back between days, the new day's hands dealt to their seats) but stays
   *  open: both its battles keep I Am Spartacus out of each day's new hand, and the service leaves a card out of the
   *  opening deal only. */
  public static final String MORE = "HANDS_MORE";
  static final String[] MORE_RULES = { "FIRST_CARD:", "TURN_FIGHT:", "SINGLE_COMBAT:" };
  /** The special rules {@link #RULES} registers with the game. */
  static final String[] CARD_RULES = { "START_CARD:", "HAND_EXCLUDE:" };
  /** The number of the last service roll used (0: none yet), or -1 in a game not tied to the dice. */
  int rolls = -1;
  /** Tests: deals made by a stand-in dealer carry no service signature. */
  static boolean verify = true;

  final String module, gameId; final boolean proof;
  /** Each stand-in held now and the card number k it stands for. */
  final EnumMap<Card, Integer> live = new EnumMap<>(Card.class);
  /** Every card dealt: its slot (fingerprint and the locked copy), its seat, and once shown its card and salt. */
  final TreeMap<Integer, Hands.Slot> slots = new TreeMap<>();
  final TreeMap<Integer, Side> owner = new TreeMap<>();
  final TreeMap<Integer, String[]> shown = new TreeMap<>();
  /** Shown cards given back to the service's deck (a reshuffle). */
  final TreeSet<Integer> back = new TreeSet<>();
  /** The highest deal number applied. */
  int lastDeal;
  /** The deals used, by number. */
  final TreeSet<Integer> used = new TreeSet<>();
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
  int unused() { return lastDeal - used.size(); }

  /** This computer's own cards (and every card once the game is published): k to {card, salt}, or null. Not state. */
  transient IntFunction<String[]> opener;
  /** The side this computer plays (its hand is shown as the cards they are), or null. Not state. */
  transient Side viewer;
  /** The game is over and published: every view shows the cards as they are. Not state. */
  transient boolean omniscient;

  // the action being applied
  private transient Deque<Object[]> pending;   // {d, Side, List<Slot>, int[] next, action hash, signature}
  private transient String backNow;
  /** This action's reveals of cards it deals itself (drawn face up): k to {card, salt}. */
  private transient Map<Integer, String[]> faceUp;

  /** Cards of the other side this action shows, and how many of each that side held as it began: a rule must take them. */
  private transient Map<Side, List<Card>> others; private transient Map<Card, Integer> heldBefore;

  HiddenHands(String module, String gameId, boolean proof) { this.module = module; this.gameId = gameId; this.proof = proof; }

  HiddenHands copy() {
    HiddenHands h = new HiddenHands(module, gameId, proof);
    h.live.putAll(live); h.slots.putAll(slots); h.owner.putAll(owner); h.shown.putAll(shown); h.back.addAll(back); h.lastDeal = lastDeal; h.used.addAll(used); h.place = place; h.rolls = rolls; h.published = published;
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
    boolean more = g.options.contains(MORE) && g.options.contains(RULES);
    if (g.solo != null || g.allies != null || (g.option("SPARTACUS_DRAW") && !more)) return false;   // Epic and team play from 0.1.416 (EPIC): one hand a side, the Overall Commander's
    if ((g.epic != null || g.board.isEpic()) && !g.options.contains(EPIC) && g.options.contains(OPTION)) return false;   // (an Epic game can only have begun hidden with EPIC)
    boolean registered = g.options.contains(RULES);
    for (String o : g.rules()) for (String r : OPEN_RULES) if (o.startsWith(r) && !(registered && cardRule(o)) && !(more && moreRule(o))) return false;
    return true;
  }
  static boolean cardRule(String o) { for (String r : CARD_RULES) if (o.startsWith(r)) return true; return false; }
  static boolean moreRule(String o) { for (String r : MORE_RULES) if (o.startsWith(r)) return true; return false; }

  /** The scenario's card rules as the service registers them ({@link #RULES}), or null when it has none: fp is the
   *  SHA-256 of their lines as the scenario gives them, so both computers work out the same rules from their own copy.
   *  START_CARD cards, side TOP first, in the order written, are dealt face up; HAND_EXCLUDE cards are kept out of that
   *  side's opening hand. Nothing is taken out (DECK_REMOVE is the registered deck's, {@link #DECK1}). */
  public static Hands.Rules cardRules(Scenario sc, Set<String> startOptions) {
    List<String> lines = new ArrayList<>(sc.options); if (startOptions.contains(Game.OPTIONAL_RULES)) lines.addAll(sc.optionals);
    boolean more = startOptions.contains(MORE);
    lines.removeIf(o -> !cardRule(o) && !(more && o.equals("SPARTACUS_DRAW")));
    if (lines.isEmpty()) return null;
    List<String[]> up = new ArrayList<>(), no = new ArrayList<>();
    for (Side s : Side.values()) for (String o : lines) {
      if (o.startsWith("START_CARD:" + s + "=")) for (String c : o.substring(o.indexOf('=') + 1).split(",")) up.add(new String[] { seat(s), Card.valueOf(c).name() });
      if (o.startsWith("HAND_EXCLUDE:" + s + "=") || o.equals("SPARTACUS_DRAW")) for (String c : (o.equals("SPARTACUS_DRAW") ? Card.I_AM_SPARTACUS.name() : o.substring(o.indexOf('=') + 1)).split(",")) { String n = Card.valueOf(c).name(); boolean had = false; for (String[] e : no) had |= e[0].equals(seat(s)) && e[1].equals(n); if (!had) no.add(new String[] { seat(s), n }); }
    }
    return new Hands.Rules(Hands.sha256(String.join("\n", lines)), up, Collections.emptyList(), no);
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
    return l;
  }
  /** The seat name a side's cards are dealt to. */
  static String seat(Side s) { return s.name(); }
  String context(int k, Side s) { return Hands.context(module, gameId, k, seat(s)); }

  // ---------------------------------------------------------------- what the module asks the service for

  /** A refused fresh action: what it needs from the service before it can be applied. */
  public abstract static class Need extends IllegalArgumentException { Need(String m) { super(m); } }
  /** count cards dealt to side. */
  public static final class NeedDeal extends Need { public final Side side; public final int count;
    /** Where the deal is made, the deals used before it and the cards given back: the service signs them. */
    public final String place, used, back; /** The last roll used, or -1 ({@link #ROLLS}). */ public final int rolls;
    NeedDeal(Side s, int n, String place, String used, String back, int rolls) { super("hidden hands: a deal of " + n + " to " + s + " is needed"); side = s; count = n; this.place = place; this.used = used; this.back = back; this.rolls = rolls; } }
  /** These cards shown (k: owner's computer reveals its own; another's through the service, for a rule). */
  public static final class NeedReveal extends Need { public final List<Integer> ks; public final List<Side> owners; public final String reason;
    NeedReveal(List<Integer> ks, List<Side> owners, String reason) { super("hidden hands: cards " + ks + " must be shown"); this.ks = ks; this.owners = owners; this.reason = reason; } }
  /** These shown cards given back to the service's deck: {k, card, salt}. */
  public static final class NeedBack extends Need { public final List<String[]> cards;
    NeedBack(List<String[]> c) { super("hidden hands: " + c.size() + " cards must go back to the deck"); cards = c; } }

  /** A deal as an action records it: "d!seat!slots!sig". */
  public static String dealText(int d, String seat, List<Hands.Slot> slots, String sig) { return d + "!" + seat + "!" + Hands.wire(slots) + "!" + sig; }
  /** A shown card as an action records it: "k!card!salt". */
  public static String revealText(int k, String card, String salt) { return k + "!" + card + "!" + salt; }

  // ---------------------------------------------------------------- applying an action

  /** Before the rules: check the action's deals, and turn every held card it reveals into the card it is. */
  void begin(Game g, Action a) {
    others = new EnumMap<>(Side.class); heldBefore = new HashMap<>(); unusedNow = 0;
    Side actor = a.type == Action.Type.NOTE || a.type == Action.Type.OVERRIDE || g.decision == null ? null : g.decision.side;   // (a note or a change of the rules names any side: no card is shown on its word)
    pending = new ArrayDeque<>(); backNow = a.hback; faceUp = new HashMap<>();
    String hash = Fair.actionHash(a.core());
    int d0 = lastDeal; Set<Integer> dealtNow = new HashSet<>();
    startUp = null;
    if (g.turn == 0 && g.options.contains(RULES) && cardRules(g.scenario, g.options) != null) startCards(g, a);
    for (String t : a.hdeals) {
      String[] f = t.split("!", 4);
      if (f.length != 4) throw new IllegalArgumentException("hidden hands: bad deal");
      if (f[0].equals("0")) continue;   // the card rules (startCards)
      int d = Integer.parseInt(f[0]); Side s = Side.valueOf(f[1]); List<Hands.Slot> sl = Hands.unwire(f[2]);
      if (d <= d0 || sl.isEmpty()) throw new IllegalArgumentException("hidden hands: deal " + d + " out of order");
      for (Hands.Slot x : sl) { if (slots.containsKey(x.k) || !dealtNow.add(x.k)) throw new IllegalArgumentException("hidden hands: card " + x.k + " dealt twice"); }
      if (verify && !proof && !Hands.dealSigned(module, gameId, d, hash, seat(s), sl, f[3])) throw new IllegalArgumentException("hidden hands: deal " + d + " does not check out");
      d0 = d; pending.add(new Object[] { d, s, sl, new int[1], hash, f[3] });   // (with proof its signature is checked as it is drawn: draw)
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
      if (owner.get(k) != actor) others.computeIfAbsent(owner.get(k), x -> new ArrayList<>()).add(c);
    }
    for (Map.Entry<Side, List<Card>> e : others.entrySet()) for (Card c : e.getValue()) heldBefore.put(c, Collections.frequency(g.hands.get(e.getKey()), c));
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
    slots.put(f.k, new Hands.Slot(f.k, f.fp, null)); owner.put(f.k, s); shown.put(f.k, new String[] { f.card, f.salt });
    return want;
  }
  /** Whether the opening deals leave the excluded cards out (the service did it): HAND_EXCLUDE is then not played here. */
  boolean excludedByService(Game g) { return g.options.contains(RULES); }

  /** A shown card c of side from now held by side to (TURN_FIGHT): the card number follows it, so a reshuffle gives back
   *  the right copy. */
  void handedOver(Card c, Side from, Side to) {
    if (c.isHidden()) return;
    for (Map.Entry<Integer, String[]> e : shown.descendingMap().entrySet())
      if (owner.get(e.getKey()) == from && e.getValue()[0].equals(c.name()) && !back.contains(e.getKey()) && !live.containsValue(e.getKey())) { owner.put(e.getKey(), to); return; }
  }

  /** The stand-in held for card k, or null. */
  Card standIn(int k) { for (Map.Entry<Card, Integer> e : live.entrySet()) if (e.getValue() == k) return e.getKey(); return null; }

  /** A card drawn for side s: the next card of this action's deal to s (its stand-in, or the card itself when the action
   *  shows it as it is drawn). */
  Card draw(Game g, Side s, int want) {
    if (s == null) throw new IllegalStateException("hidden hands: a draw without its seat");
    Object[] d = pending.peek();
    if (d == null || d[1] != s) throw new NeedDeal(s, Math.max(1, want), place, Hands.numberText(used), Hands.numberText(back), rolls);
    @SuppressWarnings("unchecked") List<Hands.Slot> sl = (List<Hands.Slot>) d[2]; int[] next = (int[]) d[3];
    if (next[0] == 0 && proof) {   // the deal was made here in the game, from this deck, for this action
      if (verify && !Hands.dealSigned(module, gameId, (Integer) d[0], place, (String) d[4], seat(s), sl, Hands.numberText(used), Hands.numberText(back), rolls, (String) d[5]))
        throw new IllegalArgumentException("hidden hands: deal " + d[0] + " does not check out");
      unusedNow += (Integer) d[0] - lastDeal - 1;
    }
    Hands.Slot x = sl.get(next[0]++);
    if (next[0] >= sl.size()) { pending.remove(); lastDeal = (Integer) d[0]; used.add(lastDeal); }
    slots.put(x.k, x); owner.put(x.k, s);
    String[] up = faceUp.remove(x.k);
    if (up != null) {   // shown as it is drawn (no CCA card is; kept as CCN and Neptune have it)
      if (!x.fp.equals(Hands.fingerprint(context(x.k, s), up[0], up[1]))) throw new IllegalArgumentException("hidden hands: card " + x.k + " does not match what was dealt");
      shown.put(x.k, up);
      return Card.valueOf(up[0]);
    }
    for (Card c : Card.values()) if (c.isHidden() && !live.containsKey(c)) { live.put(c, x.k); return c; }
    throw new IllegalStateException("hidden hands: more hidden cards than stand-ins");
  }

  /** The discards go back into the deck: the service must have them back first. */
  void reshuffle(Game g) {
    // a card discarded by this same step is still face down here: shown first, or the cards given back would change once it is (31 Dec 2026)
    List<Integer> down = new ArrayList<>(); List<Side> whose = new ArrayList<>();
    for (Card c : g.discard) if (c.isHidden() && live.containsKey(c)) { down.add(live.get(c)); whose.add(owner.get(live.get(c))); }
    if (!down.isEmpty()) throw new NeedReveal(down, whose, "a card leaves the hand");
    List<String[]> give = new ArrayList<>(); Set<Integer> used = new HashSet<>();
    for (Card c : g.discard) for (Map.Entry<Integer, String[]> e : shown.entrySet())
      if (!back.contains(e.getKey()) && !used.contains(e.getKey()) && e.getValue()[0].equals(c.name()) && !live.containsValue(e.getKey()) && !inHand(g, e.getKey(), c)) {
        used.add(e.getKey()); give.add(new String[] { String.valueOf(e.getKey()), e.getValue()[0], e.getValue()[1] }); break; }
    if (give.isEmpty()) return;
    StringBuilder ks = new StringBuilder(); for (String[] x : give) { if (ks.length() > 0) ks.append(','); ks.append(x[0]); }
    String want = backNow == null ? null : backNow.split(";", 2)[0];   // (one group for each reshuffle of the step, in order)
    if (!ks.toString().equals(want)) throw new NeedBack(give);
    for (String[] x : give) back.add(Integer.parseInt(x[0]));
    backNow = backNow.contains(";") ? backNow.substring(backNow.indexOf(';') + 1) : null;
  }
  /** Shown card k is still one of the copies of c held in a hand (shown there, not yet played). */
  private boolean inHand(Game g, int k, Card c) {
    Side s = owner.get(k); if (s == null || !g.hands.get(s).contains(c)) return false;
    int held = Collections.frequency(g.hands.get(s), c), later = 0;   // the hand's copies are the latest shown copies of c owned by s
    for (Map.Entry<Integer, String[]> e : shown.descendingMap().entrySet()) if (owner.get(e.getKey()) == s && e.getValue()[0].equals(c.name()) && !back.contains(e.getKey())) { if (e.getKey() == k) return later < held; later++; }
    return false;
  }

  /** After the rules: every deal used, and every hidden card still in its owner's hand. */
  void end(Game g) {
    if (!pending.isEmpty()) throw new IllegalArgumentException("hidden hands: a deal was not used");
    if (startUp != null && !startUp.isEmpty()) throw new IllegalArgumentException("hidden hands: a start card was not given");
    startUp = null;
    if (!faceUp.isEmpty()) throw new IllegalArgumentException("hidden hands: a card shown that was not drawn");
    if (backNow != null) throw new IllegalArgumentException("hidden hands: cards given back without a reshuffle");
    for (Map.Entry<Side, List<Card>> e : others.entrySet()) for (Card c : e.getValue())
      if (heldBefore.get(c) - Collections.frequency(g.hands.get(e.getKey()), c) < Collections.frequency(e.getValue(), c)) throw new IllegalArgumentException("hidden hands: a card of the other side shown that no rule takes");
    List<Integer> ks = new ArrayList<>(); List<Side> who = new ArrayList<>();
    for (Map.Entry<Card, Integer> e : live.entrySet()) {
      Side s = owner.get(e.getValue());
      if (!g.hands.get(s).contains(e.getKey()) && !(g.epic != null && s == g.active && g.epic.drawn.contains(e.getKey()))) { ks.add(e.getValue()); who.add(s); }   // (Epic: the Order One Unit draw, face down until kept or discarded)
    }
    if (!ks.isEmpty()) throw new NeedReveal(ks, who, "a card leaves the hand");
    pending = null; faceUp = null;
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
      Set<String> dealt = new HashSet<>(); for (String d : a.hdeals) if (!d.startsWith("0!")) for (Hands.Slot x : Hands.unwire(d.split("!", 4)[2])) dealt.add(String.valueOf(x.k));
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
    Card named = null;
    try {
      if (a.type == Action.Type.PLAY_CARD || a.type == Action.Type.CHOOSE_CARD) named = a.arg(0) == null ? null : Card.valueOf(a.arg(0));
      else if (a.type == Action.Type.RESPOND) named = cardOfResponse(a.arg(0));
    } catch (IllegalArgumentException e) { named = null; }
    if (named == null || named.isHidden()) return a;
    Side me = h.viewer;
    if (d != null && d.kind == Decision.Kind.EPIC_KEEP && a.type == Action.Type.CHOOSE_CARD && g.epic != null) {   // Epic Order One Unit: the card kept stays face down (the action names its stand-in)
      for (Card c : g.epic.drawn) if (c.isHidden() && h.seen(c) == named) { a.args.set(0, c.name()); return a; }
      return a;
    }
    if (a.type == Action.Type.PLAY_CARD && g.epic != null && named != Card.COUNTER_ATTACK && a.args.size() > 1 && a.arg(1).endsWith(":I")) {   // Epic Inspired Field General: both copies are played
      int need = 2 - Collections.frequency(g.hands.get(me), named);
      for (Card c : g.hands.get(me)) if (need > 0 && c.isHidden() && h.seen(c) == named) { int k = h.live.get(c); String[] o = h.opener.apply(k); a.withReveal(revealText(k, o[0], o[1])); need--; }
      return a;
    }
    if (g.hands.get(me).contains(named)) return a;   // shown already
    for (Card c : g.hands.get(me)) if (c.isHidden() && h.seen(c) == named) {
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
    for (String t : a.hdeals) { String[] f = t.split("!", 4); if (f.length != 4 || f[0].equals("0")) continue;
      for (Hands.Slot x : Hands.unwire(f[2])) if (x.k == k) return x.fp.equals(Hands.fingerprint(h.context(k, Side.valueOf(f[1])), o[0], o[1])); }
    return false;
  }

  // ---------------------------------------------------------------- views

  /** The card a stand-in is, as this computer knows it (its own cards; every card once published), else the stand-in. */
  Card seen(Card c) {
    if (c == null || !c.isHidden() || opener == null) return c;
    Integer k = live.get(c); if (k == null) return c;
    if (!omniscient && viewer != owner.get(k) && viewer != null) return c;
    String[] o = opener.apply(k);
    return o != null && slots.get(k).fp.equals(Hands.fingerprint(context(k, owner.get(k)), o[0], o[1])) ? Card.valueOf(o[0]) : c;
  }
  List<Card> seen(List<Card> l) {
    boolean any = false; for (Card c : l) if (c.isHidden()) { any = true; break; }
    if (!any) return l;
    List<Card> out = new ArrayList<>(l.size()); for (Card c : l) out.add(seen(c)); return out;
  }
  int kOf(Card ph) { Integer k = live.get(ph); return k == null ? -1 : k; }
  List<Hands.Slot> held(Side s) { List<Hands.Slot> l = new ArrayList<>(); for (int k : live.values()) if (owner.get(k) == s) l.add(slots.get(k)); l.sort(Comparator.comparingInt(x -> x.k)); return l; }
  Map<Integer, String[]> shownCards() { return Collections.unmodifiableMap(shown); }

  /** A public digest of the hidden state (stand-ins and their numbers; the cards shown). */
  @Override public String toString() { return live + "|" + shown.keySet() + "|" + back + "|" + lastDeal + (proof ? "|" + Hands.numberText(used) + "@" + place : "") + (published ? "|published" : ""); }
}
