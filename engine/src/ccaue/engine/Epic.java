// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.engine;
import ccue.engine.Side;
import ccue.engine.Msg;

import ccaue.engine.Board.*;
import ccaue.engine.Game.Phase;
import ccaue.engine.Types.*;
import java.util.*;

/**
 * Commands &amp; Colors: Epic Ancients II (Expansion 5, second edition rules; commandsandcolors.net/ancients pages
 * "Epic Ancients 2" and "Epic Ancients II: Command Cards"), for one Overall Commander a side.
 *
 * <p>A turn: the Overall Commander plays either up to three Field Command cards, each issued to the Field General of a
 * section (or two adjacent sections, or all three, for cards that span them), or one Army Command card. A section may
 * receive only one card a turn, except Inspired Field General play (two identical section cards to one section, costing
 * two). A card costs one Field Command per section it orders in: Out Flanked 2, Coordinated Attack / Advance 3, a
 * Leadership, Double Time or Line Command card 1-3 by the sections it spans. Each card's units are ordered in turn; then
 * each Field General that had no unit ordered by a Field Command card may try Field General's Initiative (one die),
 * unless Coordinated Attack, Coordinated Advance or a three-section Line Command was played. Then all ordered units
 * move, then battle. At the end of the turn the Overall Commander draws two cards, never above the army's original
 * Command; if an Order One Unit card was played he draws three and keeps two (one if two would exceed it).
 *
 * <p>Army Command equals the cards in hand, including the card played. Field troop cards order 3 or fewer of the type
 * in one section; Mounted Charge and Move-Fire-Move 4 or fewer in one section; Clash of Shields and Darken the Sky the
 * units of one section. Counter Attack repeats one of the cards the opponent issued last turn, mirrored (or counters
 * his Army card). First Strike is a reaction card with one extra die. Rally rallies anywhere (no leader needed).
 */
public final class Epic implements java.io.Serializable {
  /** One card played this turn (an "issue"). */
  public static final class Issue implements java.io.Serializable {
    public Card card, eff; public boolean army, inspired; public String reinforce; public EnumSet<Flank> secs = EnumSet.noneOf(Flank.class);
    public int cost, ordered; public int index;
    /** Team play: an Army Command's orders as the Overall Commander shares them out (Left, Center, Right), or null. */
    public int[] allot;
    /** A card played to one section that may widen as it is used (Mark, 13 Nov 2026): the section it was played to, and
     *  the spans it may grow to (each holding that section, within the plays left and clear of the other cards' sections).
     *  Ordering a unit in the next section along widens it; secs and cost follow the units ordered. Null: fixed. */
    public EnumSet<Flank> base; public List<EnumSet<Flank>> spans;
    /** Cards first (games with EPIC_SEQ): the Command it gives, whether its ordering has begun, and whether it is done. */
    public int command; public boolean begun, done;
    Issue copy() { Issue i = new Issue(); i.card = card; i.eff = eff; i.army = army; i.reinforce = reinforce; i.inspired = inspired; i.secs = EnumSet.copyOf(secs); i.cost = cost; i.ordered = ordered; i.index = index; i.allot = allot == null ? null : allot.clone(); i.base = base == null ? null : EnumSet.copyOf(base); i.spans = spans; i.command = command; i.begun = begun; i.done = done; return i; }
    public boolean widens() { return spans != null && spans.size() > 1; }
  }
  public final List<Issue> issues = new ArrayList<>();
  public final EnumMap<Side, List<Issue>> lastIssues = new EnumMap<>(Side.class);
  /** Field General's Initiative: sections still to be asked, and the die rolled for the current one. */
  public final List<Flank> initiative = new ArrayList<>();
  public Face initFace; public Flank initSection;
  /** Order One Unit draw: the three cards drawn, how many may be kept, and how many have been kept. */
  public final List<Card> drawn = new ArrayList<>(); public int keep;
  /** Cards played this turn (both of an Inspired Field General pair). */
  public final List<Card> playedCards = new ArrayList<>();
  int nextIssue = 1;

  public static final String[] SECS = { "L", "C", "R" };
  public static String SECS_CODE(EnumSet<Flank> s) { return code(s); }
  static String code(EnumSet<Flank> s) { StringBuilder b = new StringBuilder(); for (Flank f : s) b.append(SECS[f.ordinal()]); return b.toString(); }
  static EnumSet<Flank> secs(String code) { EnumSet<Flank> s = EnumSet.noneOf(Flank.class); for (char ch : code.toCharArray()) s.add(Flank.values()["LCR".indexOf(ch)]); return s; }
  static EnumSet<Flank> mirror(EnumSet<Flank> s) { EnumSet<Flank> m = EnumSet.noneOf(Flank.class); for (Flank f : s) m.add(f == Flank.LEFT ? Flank.RIGHT : f == Flank.RIGHT ? Flank.LEFT : Flank.CENTER); return m; }

  // ================================================================== the card phase

  void start(Game g) {
    issues.clear(); initiative.clear(); initFace = null; initSection = null; drawn.clear(); keep = 0; playedCards.clear(); nextIssue = 1;
    g.curIssue = 0;
    playDecision(g);
  }
  public int costUsed() { int n = 0; for (Issue i : issues) n += i.cost; return n; }
  public boolean armyPlayed() { for (Issue i : issues) if (i.army) return true; return false; }
  EnumSet<Flank> usedSections() { EnumSet<Flank> s = EnumSet.noneOf(Flank.class); for (Issue i : issues) s.addAll(i.secs); return s; }

  /** The ways a card in hand may be played now: "F:<sections>" (Field), "F:<sections>:I" (Inspired Field General),
   *  "F:<sections>:C<n>" (Counter Attack of the opponent's n-th card last turn), "A" (Army), "A:C<n>". */
  public List<String> plays(Game g, Card c) {
    List<String> out = new ArrayList<>();
    if (armyPlayed()) return out;
    int left = 3 - costUsed();
    EnumSet<Flank> used = usedSections();
    List<Card> hand = g.hands.get(g.active);
    boolean first = issues.isEmpty();
    if (c == Card.FIRST_STRIKE) return out;
    if (c == Card.COUNTER_ATTACK) {
      List<Issue> opp = lastIssues.getOrDefault(g.active.other(), Collections.emptyList());
      for (int i = 0; i < opp.size(); i++) {
        Issue o = opp.get(i);
        if (o.army) { if (first) out.add("A:C" + i); continue; }
        EnumSet<Flank> m = mirror(o.secs);
        if (o.inspired) { if (left >= 2 && Collections.disjoint(m, used)) out.add("F:" + code(m) + ":C" + i); continue; }
        // Epic II rules p.5: against Leadership, Inspired Leadership, Double Time or Line Command he may include more or
        // fewer Field Generals than the opponent ordered, so long as one of them faces a section the opponent ordered in
        // (example 3: a Line Command on the opponent's Right cannot be countered in the Center alone)
        Card e = o.eff.mirrored();
        boolean flexible = e == Card.LEADERSHIP_ANY || e.inspiredFlank() != null || e == Card.DOUBLE_TIME || e == Card.LINE_COMMAND;
        List<EnumSet<Flank>> spans = flexible ? fieldSpans(e) : Collections.singletonList(m);
        for (EnumSet<Flank> s : spans) {
          if (s.size() > left || !Collections.disjoint(s, used) || Collections.disjoint(s, m)) continue;
          String p = "F:" + code(s) + ":C" + i;
          if (!out.contains(p)) out.add(p);
        }
      }
      return named(g, c, out);
    }
    if (first && c.epicArmy() && c != Card.COUNTER_ATTACK) out.add("A");
    if (first && c.epicArmy() && g.reinforceArmed != null) for (Flank fl : g.reinforceFlanks()) out.add("R:" + SECS[fl.ordinal()]);   // C3i19: a reinforcement brought in as the whole play
    if (!c.epicField()) return out;
    for (EnumSet<Flank> s : fieldSpans(c)) {
      if (s.size() > left || !Collections.disjoint(s, used)) continue;
      out.add("F:" + code(s));
    }
    Flank nf = c.namedFlank();
    int copies = cdg(g) ? g.solo.faceUpCopies(g.active, c) : Collections.frequency(g.hand(g.active), c);   // (hidden hands: the owner's own cards as they are; the play reveals both copies)   // CDG solo: a second face-up copy on the display
    if (nf != null && left >= 2 && !used.contains(nf) && copies >= 2) out.add("F:" + SECS[nf.ordinal()] + ":I");
    return named(g, c, out);
  }
  /** OB1 (Mark, 30 Dec 2026): a card naming a kind of unit is not issued to sections holding none of them while the side
   *  has any on the battlefield. */
  private List<String> named(Game g, Card c, List<String> plays) {
    if (!g.option(Game.OB1)) return plays;
    List<String> out = new ArrayList<>();
    for (String p : plays) {
      String[] f = p.split(":");
      if (!f[0].equals("F")) { out.add(p); continue; }
      Card e = c;
      if (f.length > 2 && f[2].startsWith("C")) { List<Issue> opp = lastIssues.getOrDefault(g.active.other(), Collections.emptyList()); int i = Integer.parseInt(f[2].substring(1)); e = i < opp.size() ? opp.get(i).eff.mirrored() : null; }
      java.util.function.Predicate<Piece> nm = e == null ? null : Orders.named(g, e);
      if (nm == null || Orders.noneOnBoard(g, nm)) { out.add(p); continue; }
      EnumSet<Flank> secs = secs(f[1]);
      boolean any = false;
      for (Piece u : g.own(g.active)) if (u.hex != null && !u.gone && nm.test(u) && !Collections.disjoint(g.board.flanks(u.hex, g.active), secs)) { any = true; break; }
      if (any) out.add(p);
    }
    return out;
  }
  /** The ways to offer as buttons on the card: a card that may span sections is played to one section (it widens as
   *  units in the next section are ordered), so its multi-section plays are left out where a one-section play can grow
   *  to them. All of plays() stay legal (bots, old saves). */
  /** May this one-section play widen to the next section as units there are ordered? */
  public boolean widensFrom(Game g, Card c, String play) {
    String[] f = play.split(":");
    if (!g.option(Game.EPIC_RULES) || !f[0].equals("F") || f[1].length() != 1 || (f.length > 2 && f[2].equals("I"))) return false;
    String tail = f.length > 2 ? ":" + f[2] : "";
    if (!grows(g, c, tail)) return false;
    for (String p : plays(g, c)) { String[] q = p.split(":"); if (q[0].equals("F") && q[1].length() > 1 && q[1].contains(f[1]) && (q.length > 2 ? ":" + q[2] : "").equals(tail)) return true; }
    return false;
  }
  /** Counter Attack (Epic): the opponent's last cards it may copy, by their place in {@link #lastIssues}. On s's own play
   *  only those it may be played as now (sections or plays left); otherwise every one it could copy. */
  public List<Integer> counterChoices(Game g, Side s) {
    List<Integer> out = new ArrayList<>();
    List<Issue> opp = s == null ? null : lastIssues.get(s.other());
    if (opp == null) return out;
    boolean now = g.decision != null && g.decision.kind == Decision.Kind.EPIC_PLAY && g.active == s;
    List<String> ps = now ? plays(g, Card.COUNTER_ATTACK) : null;
    for (int i = 0; i < opp.size(); i++) {
      Card e = opp.get(i).eff;
      if (e == null || e == Card.FIRST_STRIKE || e == Card.COUNTER_ATTACK) continue;
      if (ps != null) { boolean ok = false; for (String p : ps) if (p.endsWith(":C" + i)) ok = true; if (!ok) continue; }
      out.add(i);
    }
    return out;
  }
  /** The card a Counter Attack copying the opponent's i-th last card plays as. */
  public Card counterCopy(Side s, int i) { return lastIssues.get(s.other()).get(i).eff.mirrored(); }
  public List<String> buttonPlays(Game g, Card c) {
    List<String> all = plays(g, c), out = new ArrayList<>();
    if (!g.option(Game.EPIC_RULES)) return all;   // a game from before 0.1.22: as it was played
    for (String p : all) {
      String[] f = p.split(":");
      if (f[0].equals("F") && f[1].length() > 1 && !(f.length > 2 && f[2].equals("I"))) {
        String tail = f.length > 2 ? ":" + f[2] : "";
        boolean covered = false;
        for (char ch : f[1].toCharArray()) if (all.contains("F:" + ch + tail) && grows(g, c, tail)) covered = true;
        if (covered) continue;
      }
      out.add(p);
    }
    return out;
  }
  private boolean grows(Game g, Card c, String tail) {
    Card e = c;
    if (tail.startsWith(":C")) { List<Issue> opp = lastIssues.getOrDefault(g.active.other(), Collections.emptyList()); int i = Integer.parseInt(tail.substring(2)); if (i >= opp.size()) return false; e = opp.get(i).eff.mirrored(); }
    return flexible(e);
  }
  /** Cards whose group may span two sections (Line Command three): Epic II rules p.4-5. */
  public static boolean flexible(Card e) { return e == Card.LEADERSHIP_ANY || e.inspiredFlank() != null || e == Card.DOUBLE_TIME || e == Card.LINE_COMMAND; }
  /** The spans a one-section play of this card may grow to now. */
  private List<EnumSet<Flank>> growSpans(Game g, Card c, Card e, EnumSet<Flank> base, String counter) {
    int left = 3 - costUsed(); EnumSet<Flank> used = usedSections();
    List<EnumSet<Flank>> cand;
    if (counter != null) {
      Issue o = lastIssues.get(g.active.other()).get(Integer.parseInt(counter));
      EnumSet<Flank> m = mirror(o.secs); cand = new ArrayList<>();
      for (EnumSet<Flank> s : fieldSpans(e)) if (!Collections.disjoint(s, m)) cand.add(s);
    } else cand = fieldSpans(c);
    List<EnumSet<Flank>> l = new ArrayList<>();
    for (EnumSet<Flank> s : cand) if (s.containsAll(base) && s.size() <= left && Collections.disjoint(s, used)) l.add(s);
    l.sort(Comparator.comparingInt(EnumSet::size));
    return l;
  }

  /** The section sets a Field card may be issued to. */
  static List<EnumSet<Flank>> fieldSpans(Card c) {
    List<EnumSet<Flank>> l = new ArrayList<>();
    EnumSet<Flank> L = EnumSet.of(Flank.LEFT), C = EnumSet.of(Flank.CENTER), R = EnumSet.of(Flank.RIGHT);
    EnumSet<Flank> LC = EnumSet.of(Flank.LEFT, Flank.CENTER), CR = EnumSet.of(Flank.CENTER, Flank.RIGHT), ALL = EnumSet.allOf(Flank.class);
    if (c == Card.COORDINATED_ATTACK || c == Card.COORDINATED_ADVANCE) { l.add(ALL); return l; }
    if (c == Card.OUT_FLANKED) { l.add(EnumSet.of(Flank.LEFT, Flank.RIGHT)); return l; }
    Flank nf = c.namedFlank();
    if (nf != null) { l.add(EnumSet.of(nf)); return l; }
    Flank insp = c.inspiredFlank();
    if (insp != null) {   // Inspired Leadership: its own section, or with the adjacent one
      l.add(EnumSet.of(insp));
      if (insp == Flank.CENTER) { l.add(LC); l.add(CR); } else l.add(LC.contains(insp) ? LC : CR);
      return l;
    }
    l.add(L); l.add(C); l.add(R);
    if (c == Card.LEADERSHIP_ANY || c == Card.DOUBLE_TIME || c == Card.LINE_COMMAND) { l.add(LC); l.add(CR); }
    if (c == Card.LINE_COMMAND) l.add(ALL);
    return l;
  }

  /** The CDG Solo System's Epic playsheet is in play (Solo). */
  static boolean cdg(Game g) { return g.solo != null && g.solo.mode == Solo.Mode.CDG; }
  void playDecision(Game g) {
    if (g.allies != null && !issues.isEmpty()) { if (seq(g)) beginOrders(g); else toInitiative(g); return; }   // four players: one card each, then the moves
    g.phase = Phase.CARD;
    if (cdg(g)) { g.solo.epicPlayDecision(g); return; }   // each card by its own Fate Die roll
    Decision d = g.dec(Decision.Kind.EPIC_PLAY, g.active, issues.isEmpty() ? "prompt.epicPlay" : "prompt.epicPlayMore", g.active, 3 - costUsed());
    List<Card> hand = g.hands.get(g.active);
    for (Card c : hand) if (!d.cards.contains(c) && !plays(g, c).isEmpty()) d.cards.add(c);
    boolean open = !d.cards.isEmpty();   // a card every computer sees is playable
    if (g.hh != null && !armyPlayed() && costUsed() < 3) for (Card c : hand) if (c.isHidden() && !d.cards.contains(c)) d.cards.add(c);   // hidden hands: a hidden card may be playable (its owner's view keeps only those that are: Game.decision)
    if (!issues.isEmpty()) d.options.add("DONE");
    else if (!open) d.options.add("PASS");   // nothing playable (only First Strikes): the turn passes to the draw (hidden hands: its owner's view offers it only then)
    d.canDecline = !d.options.isEmpty();
    if (g.allies != null && issues.isEmpty() && g.allies.canDiscard(g)) d.options.add("DISCARD3");   // four players: three cards for three, no orders
    g.decision = d;
  }

  /** EPIC_PLAY: PLAY_CARD|card|play, or DECLINE (done issuing / pass). */
  void accept(Game g, Action a) {
    Decision.Kind k = g.decision.kind;
    if (k == Decision.Kind.EPIC_PLAY) { acceptPlay(g, a); return; }
    if (k == Decision.Kind.EPIC_INITIATIVE) { acceptInitiative(g, a); return; }
    if (k == Decision.Kind.EPIC_KEEP) { acceptKeep(g, a); return; }
    if (k == Decision.Kind.EPIC_ALLOT) { acceptAllot(g, a); return; }
    throw g.err("err.notLegalNow");
  }

  private void acceptPlay(Game g, Action a) {
    if (a.type == Action.Type.ROLL && cdg(g)) { g.solo.epicFate(g); return; }   // CDG solo: the Fate Die for another card
    if (a.type == Action.Type.CHOOSE_CARD && "DISCARD3".equals(a.arg(0)) && g.allies != null) { g.allies.startDiscard(g); return; }
    if (a.type == Action.Type.DECLINE) {
      g.need(g.decision.canDecline, "err.epicMustPlay");
      if (issues.isEmpty()) { g.log("log.epicPass", g.active); g.endTurn(); return; }
      if (seq(g)) { beginOrders(g); return; }
      toInitiative(g); return;
    }
    g.need(a.type == Action.Type.PLAY_CARD, "err.playCard");
    Card c = a.card(0);
    List<Card> hand = g.hands.get(g.active);
    g.need(hand.contains(c), "err.cardNotInHand");
    String play = a.args.size() > 1 ? a.arg(1) : null;
    List<String> ps = plays(g, c);
    if (play == null && ps.size() == 1) play = ps.get(0);
    g.need(play != null && ps.contains(play), "err.epicBadPlay", c);
    if (cdg(g)) g.need(g.decision.cards.contains(c), "err.soloNotAllowed");   // a card the Fate Die allows
    Issue is = new Issue(); is.card = c; is.eff = c; is.index = nextIssue++;
    String[] f = play.split(":");
    is.army = f[0].equals("A") || f[0].equals("R");
    if (!is.army) is.secs = secs(f[1]);
    if (f[0].equals("R")) { is.reinforce = g.reinforceArmed; is.secs = secs(f[1]); }
    for (int i = 2; i < f.length; i++) {
      if (f[i].equals("I")) is.inspired = true;
      if (f[i].startsWith("C")) {
        Issue o = lastIssues.get(g.active.other()).get(Integer.parseInt(f[i].substring(1)));
        is.eff = o.eff.mirrored(); is.inspired = o.inspired;
      }
    }
    if (f[0].equals("A") && f.length > 1 && f[1].startsWith("C")) { Issue o = lastIssues.get(g.active.other()).get(Integer.parseInt(f[1].substring(1))); is.eff = o.eff.mirrored(); }
    String counter = null; for (int i = 2; i < f.length; i++) if (f[i].startsWith("C")) counter = f[i].substring(1);
    if (!is.army && !is.inspired && is.secs.size() == 1 && flexible(is.eff) && g.option(Game.EPIC_RULES)) {
      List<EnumSet<Flank>> sp = growSpans(g, c, is.eff, is.secs, counter);
      if (sp.size() > 1) { is.base = EnumSet.copyOf(is.secs); is.spans = sp; }
    }
    is.cost = is.army ? 3 : is.inspired ? 2 : is.secs.size();
    // Army Command = cards in hand including the card played
    g.command = is.army ? (cdg(g) ? g.solo.level.get(g.active) : hand.size()) : fieldLimit(is.eff);   // CDG solo: the Max Hand Size marker
    boolean pair = is.inspired && c != Card.COUNTER_ATTACK;
    if (cdg(g)) g.solo.playedEpic(g, c, is.eff, pair);
    else { hand.remove(c); if (pair) hand.remove(c); }
    playedCards.add(c);
    if (pair) playedCards.add(c);
    issues.add(is);
    g.played = c; g.effective = is.eff; g.curIssue = is.index; g.leadershipLeader = 0; g.symbolsLeft = null; g.oneUnitChoice = false;
    g.cardDice.clear(); g.diceSec = null; g.rallyDice.clear();
    if (g.allies != null) g.log(is.army ? "log.allyCardArmy" : "log.allyCard", g.allies.acting(), c, g.command);   // four players: no Field Generals
    else if (is.army) g.log("log.epicArmy", g.active, c, g.command);
    else g.log(is.inspired ? "log.epicInspired" : "log.epicField", g.active, c, Msg.k("epic.secs." + code(is.secs)));
    if (is.eff != c) g.log("log.counterBecomes", is.eff);
    is.command = g.command;
    if (seq(g)) {   // cards first (Mark, 16 Nov 2026): every card is played, then the orders are given
      boolean more = !is.army && costUsed() < 3 && g.allies == null;   // four players: one card each
      if (more) { more = false; for (Card x : g.hands.get(g.active)) if (x.isHidden() || !plays(g, x).isEmpty()) more = true; }   // (hidden hands: a hidden card may be playable)
      if (more) playDecision(g); else beginOrders(g);
      return;
    }
    g.phase = Phase.ORDER;
    if (is.army && is.eff.group == Card.Group.TROOP && Seats.players(g) >= 4 && g.allies == null) {   // he allocates the orders to his Field Generals
      g.phase = Phase.CARD;
      Decision d = g.dec(Decision.Kind.EPIC_ALLOT, g.active, "prompt.epicAllot", g.active, g.command);
      d.max = g.command;
      g.decision = d;
      return;
    }
    Orders.begin(g);
  }
  /** EPIC_ALLOT: ALLOT|left|center|right, together no more than the Army Command. */
  private void acceptAllot(Game g, Action a) {
    g.need(a.type == Action.Type.ALLOT && a.args.size() == 3, "err.notLegalNow");
    int[] n = new int[3]; int sum = 0;
    for (int i = 0; i < 3; i++) { n[i] = a.intArg(i); g.need(n[i] >= 0, "err.epicAllot", g.command); sum += n[i]; }
    g.need(sum <= g.command, "err.epicAllot", g.command);
    current(g).allot = n;
    g.log("log.epicAllot", g.active, n[0], n[1], n[2]);
    g.phase = Phase.ORDER;
    Orders.begin(g);
  }
  /** Field use: troop cards 3 or fewer, Mounted Charge / Move-Fire-Move / Double Time 4 or fewer (Spartacus, Rally:
   *  Army only). */
  static int fieldLimit(Card c) {
    if (c.group == Card.Group.TROOP) return 3;
    if (c == Card.MOUNTED_CHARGE || c == Card.MOVE_FIRE_MOVE || c == Card.DOUBLE_TIME) return 4;
    if (c == Card.PART_RANKS || c == Card.RETIRE_REFORM) return 3;
    return 99;
  }
  public Issue current(Game g) { for (Issue i : issues) if (i.index == g.curIssue) return i; return null; }

  /** May this piece be ordered by the card being issued (its sections)? */
  boolean allows(Game g, Piece p) {
    Issue is = current(g);
    if (is == null) return false;
    if (p.isLeader() && p.hex == null) return false;
    if (is.army || p.hex == null) return true;
    if (is.widens()) span(g, is);
    EnumSet<Flank> f = g.board.flanks(p.hex, g.active);
    for (Flank x : f) if (is.secs.contains(x)) return true;
    if (is.widens()) for (Flank x : f) { EnumSet<Flank> w = EnumSet.copyOf(is.secs); w.add(x); for (EnumSet<Flank> s : is.spans) if (s.containsAll(w)) return true; }
    return false;
  }
  /** Within the card's sections as they stand (before any widening)? */
  boolean inSecs(Game g, Piece p) {
    Issue is = current(g);
    if (is == null || is.army || p.hex == null) return true;
    if (is.widens()) span(g, is);
    for (Flank x : g.board.flanks(p.hex, g.active)) if (is.secs.contains(x)) return true;
    return false;
  }
  /** A widening card's sections and cost: the smallest span it may grow to that holds every unit it has ordered. */
  void span(Game g, Issue is) {
    List<EnumSet<Flank>> need = new ArrayList<>();
    for (Piece p : g.pieces) if (!p.gone && p.side == g.active && p.hex != null && (p.ordered || p.detached) && (p.issue == 0 || p.issue == is.index)) need.add(g.board.flanks(p.hex, g.active));
    for (EnumSet<Flank> s : is.spans) {
      boolean ok = true;
      for (EnumSet<Flank> n : need) if (Collections.disjoint(n, s)) { ok = false; break; }
      if (ok) { is.secs = EnumSet.copyOf(s); is.cost = s.size(); return; }
    }
  }
  /** The sections a widening card could still reach (for the seats that may order). */
  public EnumSet<Flank> reach(Game g) {
    Issue is = current(g);
    if (is == null || is.army) return EnumSet.allOf(Flank.class);
    EnumSet<Flank> r = EnumSet.copyOf(is.secs);
    if (is.widens()) for (EnumSet<Flank> s : is.spans) if (s.containsAll(is.secs)) r.addAll(s);
    return r;
  }
  /** Inspired Field General play doubles a section card's orders. */
  int multiplier(Game g) {
    Issue is = current(g);
    if (is == null) return 1;
    if (is.inspired) return 2;
    // optional rule (MMcG02 Sentinum): once Decius Mus is lost, the Roman Left section cards count as Inspired Field General
    if (!is.army && g.deciusLost(g.active) && (is.card == Card.ORDER_1_LEFT || is.card == Card.ORDER_2_LEFT || is.card == Card.ORDER_3_LEFT || is.card == Card.ORDER_4_LEFT)) return 2;
    return 1;
  }
  /** Retire and Reform units must make their retreat move before the movement phase ends. */
  boolean retireDone(Game g) {
    if (g.phase == Game.Phase.MOVE2) return true;   // the retreat move is the first move's; Move-Fire-Move's second move is its own (MK08 soak deadlock, 22 Nov 2026)
    for (Piece p : g.pieces) if (!p.gone && p.side == g.active && p.ordered && p.orderCard == Card.RETIRE_REFORM && !p.oneUnit && !p.moveDone && !Moves.destinations(g, p).isEmpty()) return false;
    return true;
  }

  /** The card's orders are done (Orders.done): stamp the pieces, then the next card, Initiative or movement. */
  void issueDone(Game g) {
    Issue is = current(g);
    if (is != null && is.widens()) {
      span(g, is);
      if (!is.secs.equals(is.base)) g.log("log.epicWidened", g.active, is.card, Msg.k("epic.secs." + code(is.secs)), is.cost);
    }
    int n = 0;
    for (Piece p : g.pieces) {
      if (p.gone || p.side != g.active || !(p.ordered || p.detached) || (p.issue != 0 && p.issue != g.curIssue)) continue;
      if (p.issue == 0 || p.orderCard == null) { p.issue = g.curIssue; p.orderCard = is == null ? Card.ORDER_1_CENTER : is.eff; p.oneUnit = g.oneUnitChoice; p.seat = seatFor(g, p, is); }
      n++;
    }
    if (is != null) is.ordered = n;
    if (seq(g)) {
      if (is != null) is.done = true;
      Issue nx = nextPending(g);
      if (nx == null) { toInitiative(g); return; }
      if (sim(g) && nx.begun) { switchTo(g, nx); Orders.orderDecisionOrEnd(g); return; }   // its general carries on where he was
      beginIssue(g, nx); return;
    }
    if (is != null && is.army) { toInitiative(g); return; }
    if (costUsed() >= 3) { toInitiative(g); return; }
    boolean any = false; for (Card c : g.hands.get(g.active)) if (!plays(g, c).isEmpty()) any = true;
    if (!any) { toInitiative(g); return; }
    playDecision(g);
  }

  /** The Field General(s) who move and battle a piece this card ordered: its section(s) within the card's. */
  static String seatFor(Game g, Piece p, Issue is) {
    if (p.hex == null) return "";
    EnumSet<Flank> f = g.board.flanks(p.hex, p.side);
    if (is != null && !is.army) { EnumSet<Flank> x = EnumSet.copyOf(f); x.retainAll(is.secs); if (!x.isEmpty()) f = x; }
    return code(f);
  }

  // ================================================================== cards first, then orders (games with EPIC_SEQ)

  /** Games with this start option (from 0.1.56; Mark, 16 Nov 2026): the Overall Commander plays all his cards first,
   *  then the orders are given card by card, in any order (a unit of another card's section switches to that card), then
   *  Initiative, movement and battle. Older games replay as they were played. */
  public static final String SEQ = "EPIC_SEQ";
  static boolean seq(Game g) { return g.option(SEQ); }
  /** Games with this start option (from 0.1.136; Mark, 22 Nov 2026: "can epic ordering be independent/simultaneous - with
   *  allowance made for unpicking/re-allocating orders"): with the cards played, every Field General orders under his own
   *  card at the same time, in any order, and presses his own Done; an order is taken back, or moved to another card
   *  that has room (ORDER|piece|card), until the last card is done; a Field General with no card rolls his Initiative die
   *  at once, beside the ordering; and a spare order may be given in the movement phase (docs/spare-orders.md).
   *  Older games replay as they were played. */
  public static final String SIM = "EPIC_SIM";
  public static boolean sim(Game g) { return g.epic != null && g.allies == null && seq(g) && g.option(SIM); }   // four players: one card each, no generals at once
  public Issue issue(int index) { for (Issue i : issues) if (i.index == index) return i; return null; }
  /** Cards that order by themselves when their turn comes, or share their orders out first: no Done of their own. */
  boolean ordersItself(Game g, Issue i) {
    return i.eff == Card.CLASH_OF_SHIELDS || i.eff == Card.DARKEN_THE_SKY || i.eff == Card.RALLY || i.eff == Card.I_AM_SPARTACUS
        || (i.army && i.eff.group == Card.Group.TROOP && Seats.players(g) >= 4 && g.allies == null);
  }
  /** The cards not yet done whose Field General may press Done now (EPIC_SIM): the one being ordered, and each other one
   *  that orders unit by unit. */
  public List<Issue> finishable(Game g) {
    List<Issue> l = new ArrayList<>();
    if (!sim(g) || g.phase != Phase.ORDER) return l;
    for (Issue i : issues) if (!i.done && (i.index == g.curIssue || !ordersItself(g, i))) l.add(i);
    return l;
  }
  /** EPIC_SIM: Done for a card other than the one being ordered: its orders are counted and it is done; the card being
   *  ordered stays as it is. */
  void finishOther(Game g, Issue t) {
    Object[] saved = save(g);
    try {
      context(g, t);
      if (t.widens()) { span(g, t); if (!t.secs.equals(t.base)) g.log("log.epicWidened", g.active, t.card, Msg.k("epic.secs." + code(t.secs)), t.cost); }
      int n = 0;
      for (Piece p : g.pieces) if (!p.gone && p.side == g.active && (p.ordered || p.detached) && p.issue == t.index) n++;
      t.ordered = n;
      if (n == 0) g.log("log.noOrders", g.active);
    } finally { restore(g, saved); }
    t.done = true;
    g.log("log.epicCardDone", g.active, t.card, Msg.k("epic.secs." + (t.army ? "LCR" : code(t.secs))));
  }
  /** The cards' sections and costs as they stand (a widening card's are worked out as it is asked about): a question about
   *  the orders puts them back as they were, so asking changes nothing (live play and its replay ask different questions). */
  Object[] snap() { Object[] o = new Object[issues.size() * 2]; for (int k = 0; k < issues.size(); k++) { o[2 * k] = EnumSet.copyOf(issues.get(k).secs); o[2 * k + 1] = issues.get(k).cost; } return o; }
  @SuppressWarnings("unchecked")
  void unsnap(Object[] o) { for (int k = 0; k < issues.size() && 2 * k + 1 < o.length; k++) { issues.get(k).secs = (EnumSet<Flank>) o[2 * k]; issues.get(k).cost = (Integer) o[2 * k + 1]; } }
  /** EPIC_SIM: the cards (other than p's own) that could take p's order instead, were it taken back. */
  public List<Issue> switchTargets(Game g, Piece p) {
    List<Issue> l = new ArrayList<>();
    if (!sim(g) || g.phase != Phase.ORDER || !(p.ordered || p.detached) || p.issue == 0 || issue(p.issue) == null || !switchable(g)) return l;
    if (!Orders.canUnorderFor(g, p)) return l;
    boolean o = p.ordered, d = p.detached; int was = p.issue;
    Object[] saved = save(g), sn = snap();
    p.ordered = false; p.detached = false; p.issue = 0;
    try {
      for (Issue i : issues) {
        if (i.index == was || ordersItself(g, i)) continue;
        context(g, i);
        if (Orders.canAddFor(g, p)) l.add(i);
      }
    } finally { p.ordered = o; p.detached = d; p.issue = was; restore(g, saved); unsnap(sn); }
    return l;
  }
  /** EPIC_SIM: the cards that could order leader l to detach once his unit u is ordered with card iu ("order both"). */
  public List<Issue> leaderAfter(Game g, Piece u, Issue iu, Piece l) {
    boolean o = u.ordered; int was = u.issue;
    try { u.ordered = true; u.issue = iu.index; return orderTargets(g, l); } finally { u.ordered = o; u.issue = was; }
  }
  /** EPIC_SIM: the cards that could take p's order now (it is not ordered): for the click menu and ORDER|piece|card. */
  public List<Issue> orderTargets(Game g, Piece p) {
    List<Issue> l = new ArrayList<>();
    if (!sim(g) || g.phase != Phase.ORDER || p.ordered || p.detached) return l;
    Issue cur = current(g);
    Object[] sn = snap();
    try {
      if (cur != null && Orders.canAddFor(g, p)) l.add(cur);
      if (!switchable(g)) return l;
      Object[] saved = save(g);
      try {
        for (Issue i : issues) {
          if (i == cur || ordersItself(g, i)) continue;
          context(g, i);
          if (Orders.canAddFor(g, p)) l.add(i);
        }
      } finally { restore(g, saved); }
    } finally { unsnap(sn); }
    return l;
  }
  /** The first card whose orders are not done, or null. */
  Issue nextPending(Game g) { for (Issue i : issues) if (!i.done) return i; return null; }
  void beginOrders(Game g) { Issue nx = nextPending(g); if (nx == null) { toInitiative(g); return; } beginSim(g); beginIssue(g, nx); }
  /** Make this card the one being ordered: its Command and state, as when it was played. */
  void context(Game g, Issue is) {
    g.played = is.card; g.effective = is.eff; g.curIssue = is.index; g.command = is.command;
    g.leadershipLeader = 0; g.symbolsLeft = null; g.oneUnitChoice = false; g.cardDice.clear(); g.diceSec = null; g.rallyDice.clear();
  }
  void beginIssue(Game g, Issue is) {
    context(g, is); is.begun = true;
    g.phase = Phase.ORDER;
    if (is.army && is.eff.group == Card.Group.TROOP && Seats.players(g) >= 4 && g.allies == null) {
      g.phase = Phase.CARD;
      Decision d = g.dec(Decision.Kind.EPIC_ALLOT, g.active, "prompt.epicAllot", g.active, g.command);
      d.max = g.command; g.decision = d; return;
    }
    Orders.begin(g);
  }
  /** The card being ordered holds nothing that a switch would lose (a Leadership leader, dice, the one-unit choice). */
  boolean switchable(Game g) {
    return seq(g) && g.leadershipLeader <= 0 && g.symbolsLeft == null && g.cardDice.isEmpty() && g.rallyDice.isEmpty() && !g.oneUnitChoice && g.procs.isEmpty();
  }
  /** Another card not yet done whose orders may take p (as a unit of its section), or null. */
  Issue otherFor(Game g, Piece p, boolean unorder) {
    if (!seq(g) || g.phase != Phase.ORDER) return null;
    Issue cur = current(g);
    for (Issue i : issues) {
      if (i == cur) continue;
      if (unorder) { if (i.begun && p.issue == i.index && (!i.done || sim(g))) return i; continue; }   // EPIC_SIM: a done card re-opens
      if (i.done) continue;
      if (i.eff == Card.CLASH_OF_SHIELDS || i.eff == Card.DARKEN_THE_SKY || i.eff == Card.RALLY || i.eff == Card.I_AM_SPARTACUS) continue;   // they order by themselves when their turn comes
      if (i.army && i.eff.group == Card.Group.TROOP && Seats.players(g) >= 4 && g.allies == null) continue;   // its orders are shared out first
      Object[] saved = save(g);
      try { context(g, i); if (Orders.canAddFor(g, p)) return i; } finally { restore(g, saved); }
    }
    return null;
  }
  Object[] save(Game g) { return new Object[] { g.played, g.effective, g.curIssue, g.command, g.leadershipLeader, g.symbolsLeft, g.oneUnitChoice, g.diceSec == null ? null : new ArrayList<>(g.diceSec), new ArrayList<>(g.cardDice), new ArrayList<>(g.rallyDice) }; }
  @SuppressWarnings("unchecked")
  void restore(Game g, Object[] o) {
    g.played = (Card) o[0]; g.effective = (Card) o[1]; g.curIssue = (Integer) o[2]; g.command = (Integer) o[3]; g.leadershipLeader = (Integer) o[4];
    g.symbolsLeft = (int[]) o[5]; g.oneUnitChoice = (Boolean) o[6]; g.diceSec = o[7] == null ? null : new ArrayList<>((List<Integer>) o[7]);
    g.cardDice.clear(); g.cardDice.addAll((List) o[8]); g.rallyDice.clear(); g.rallyDice.addAll((List) o[9]);
  }
  /** Switch the orders to this card (its section's unit was clicked). */
  void switchTo(Game g, Issue is) {
    context(g, is); is.begun = true; is.done = false; g.phase = Phase.ORDER;
    g.log("log.epicSwitch", g.active, is.card, Msg.k("epic.secs." + (is.army ? "LCR" : code(is.secs))));
  }

  // ================================================================== Field General's Initiative

  /** EPIC_SIM with EP3: the Field Generals given no card may roll at once, beside the ordering (Mark, 22 Nov 2026: "initiative
   *  roll follows immediately - eligible players get a die icon by their name simultaneously and may click or reject it
   *  individually"). Set when the orders begin; the sections still to roll stay in {@link #initiative}. */
  public boolean initEarly;
  void beginSim(Game g) {
    if (!sim(g) || !g.option(Game.EP3)) return;
    eligible(g);
    initEarly = true;
  }
  /** EPIC_SIM: the sections whose Field General may roll now, beside the ordering ("" outside it). */
  public String earlyDice(Game g) {
    if (!initEarly || g.phase != Phase.ORDER || !g.procs.isEmpty()) return "";
    StringBuilder b = new StringBuilder(); for (Flank f : initiative) b.append(SECS[f.ordinal()]); return b.toString();
  }
  /** EPIC_SIM: the section an Initiative action names (ROLL|L, DECLINE|L), or the first one still to roll. */
  private Flank initArg(Game g, Action a) {
    String x = a.arg(0);
    if (x == null || x.isEmpty()) return initiative.isEmpty() ? null : initiative.get(0);
    int k = "LCR".indexOf(x.charAt(0)); g.need(x.length() == 1 && k >= 0, "err.notLegalNow");
    Flank f = Flank.values()[k]; g.need(initiative.contains(f), "err.notLegalNow");
    return f;
  }
  /** EPIC_SIM: ROLL|L or DECLINE|L from the ordering: that Field General's Initiative now, then back to the orders. */
  void earlyInitiative(Game g, Action a) {
    g.need(initEarly && g.procs.isEmpty(), "err.notLegalNow");
    Flank f = initArg(g, a); g.need(f != null, "err.notLegalNow");
    initSection = f; initFace = null;
    g.phase = Phase.CARD;
    acceptInitiative(g, a);
  }
  /** The sections whose Field General may try his Initiative (Epic II rules p.7), into {@link #initiative}. */
  private void eligible(Game g) {
    initiative.clear();
    if (g.allies != null) return;   // the four-player game: no Field General's Initiative
    boolean field = false, blocked = false;
    for (Issue i : issues) {
      if (i.army) continue;
      field = true;
      if (i.eff == Card.COORDINATED_ATTACK || i.eff == Card.COORDINATED_ADVANCE || (i.eff == Card.LINE_COMMAND && i.secs.size() == 3)) blocked = true;
    }
    if (field && !blocked) {
      for (Flank f : Flank.values()) {
        // Epic II rules p.7: a Field General none of whose units in his section a Field Command card ordered (a card
        // spanning two sections that ordered units only in the other one leaves him free to try)
        boolean ordered = false;
        if (g.option(Game.EP3)) { for (Issue i : issues) if (!i.army && i.secs.contains(f)) ordered = true; }   // Mark, 19 Nov 2026: "can't play a card to a section and do initiative roll"; a rule anomaly, not a house rule (docs/handover.md, 0.1.94)
        else if (g.option(Game.EPIC_RULES)) for (Piece p : g.pieces) {
          if (p.gone || p.side != g.active || p.hex == null || p.issue == 0 || !(p.ordered || p.detached)) continue;
          Issue i = null; for (Issue x : issues) if (x.index == p.issue) i = x;
          if (i != null && !i.army && i.secs.contains(f) && g.board.flanks(p.hex, g.active).contains(f)) ordered = true;
        }
        else for (Issue i : issues) if (!i.army && i.secs.contains(f) && i.ordered > 0) ordered = true;   // games before 0.1.22: the card's sections
        if (!ordered && !candidates(g, f, null).isEmpty()) initiative.add(f);
      }
    }
  }
  /** EPIC_SIM: each card's count of orders, from the pieces (orders move between cards, and done cards take spares). */
  void recount(Game g) {
    for (Issue i : issues) { int n = 0; for (Piece p : g.pieces) if (!p.gone && p.side == g.active && (p.ordered || p.detached) && p.issue == i.index) n++; i.ordered = n; }
  }
  void toInitiative(Game g) {
    if (sim(g)) { Orders.stamp(g); recount(g); }
    if (!initEarly) eligible(g);
    else initiative.removeIf(f -> candidates(g, f, null).isEmpty());   // EPIC_SIM: those still to roll (the orders may have taken every unit)
    initEarly = false;
    nextInitiative(g);
  }
  void nextInitiative(Game g) {
    initFace = null;
    if (initEarly && nextPending(g) != null) {   // EPIC_SIM: back to the ordering
      initSection = null; initiative.removeIf(f -> candidates(g, f, null).isEmpty());
      Issue cur = current(g);
      if (cur == null || cur.done) { Issue nx = nextPending(g); if (!nx.begun) { beginIssue(g, nx); return; } switchTo(g, nx); }
      g.phase = Phase.ORDER; Orders.orderDecisionOrEnd(g); return;
    }
    if (initiative.isEmpty()) { initSection = null; g.curIssue = 0; g.effective = null; Moves.begin(g); return; }
    initSection = initiative.get(0);
    g.phase = Phase.CARD;
    boolean many = sim(g) && initiative.size() > 1;   // EPIC_SIM: every Field General still to roll, at once, each for himself
    StringBuilder secs = new StringBuilder(); for (Flank f : initiative) secs.append(SECS[f.ordinal()]);
    Decision d = many ? g.dec(Decision.Kind.EPIC_INITIATIVE, g.active, "prompt.epicInitiativeMany", g.active, Msg.k("epic.secs." + secs))
        : g.dec(Decision.Kind.EPIC_INITIATIVE, g.active, "prompt.epicInitiative", g.active, Msg.k("epic.secs." + SECS[initSection.ordinal()]));
    d.options.add("ROLL"); d.canDecline = true; d.subject = initSection.ordinal();
    if (sim(g)) for (Flank f : initiative) d.options.add("ROLL:" + SECS[f.ordinal()]);
    g.decision = d;
  }
  /** Pieces of the section a die result lets the Field General pick (null face: any unit or leader). */
  List<Piece> candidates(Game g, Flank f, Face face) {
    List<Piece> l = new ArrayList<>();
    for (Piece p : g.own(g.active)) {
      if (p.hex == null || p.gone || p.ordered || p.detached) continue;
      if (!g.board.flanks(p.hex, g.active).contains(f)) continue;
      if (p.isLeader()) { if (face == null || face == Face.LEADER) l.add(p); continue; }
      if (face == null || face == Face.LEADER || face == Face.FLAG || face == Face.SWORD) { l.add(p); continue; }
      if (initWeight(g, p.kind) == face.weight()) l.add(p);
    }
    return l;
  }
  /** Initiative die weights: the unit's own (Epic II rules p.7 list camels and cataphract camels with the medium units). */
  static Weight initWeight(Game g, Kind k) { return k.camel() && !g.option(Game.EPIC_RULES) ? Weight.LIGHT : k.weight; }   // games before 0.1.22: camels light

  private void acceptInitiative(Game g, Action a) {
    if (initFace == null && sim(g)) { Flank x = initArg(g, a); if (x != null) initSection = x; }   // EPIC_SIM: ROLL|L, DECLINE|L
    Flank f = initSection;
    if (initFace == null) {
      if (a.type == Action.Type.DECLINE) { g.log("log.epicInitSkip", g.active, Msg.k("epic.secs." + SECS[f.ordinal()])); initiative.remove(f); nextInitiative(g); return; }
      g.need(a.type == Action.Type.ROLL, "err.notLegalNow");
      Face face = g.rollDie();
      Game.Roll r = g.showRoll(g.active, Msg.of("roll.epicInitiative", Msg.k("epic.short." + SECS[f.ordinal()])), Collections.singletonList(face), -1);   // the section named, so its die lands there (display only)
      g.log("log.epicInitRoll", g.active, Msg.k("epic.secs." + SECS[f.ordinal()]), Msg.dice(Collections.singletonList(face)));
      initFace = face;
      List<Piece> c = candidates(g, f, face);
      if (face != Face.LEADER) c.removeIf(Piece::isLeader);
      if (c.isEmpty()) { r.result = Msg.of("result.epicNoEffect"); g.log("log.epicInitNone"); initiative.remove(f); nextInitiative(g); return; }
      String key = face == Face.FLAG ? "prompt.epicInitRetreat" : face == Face.SWORD ? "prompt.epicInitLoss" : "prompt.epicInitOrder";
      Decision d = g.dec(Decision.Kind.EPIC_INITIATIVE, g.active, key, g.active, Msg.k("epic.secs." + SECS[f.ordinal()]));   // the section named (Issus game 6)
      for (Piece p : c) d.pieces.add(p.id);
      d.canDecline = face != Face.FLAG && face != Face.SWORD;   // an order need not be taken; a retreat or loss must
      d.subject = f.ordinal();
      g.decision = d;
      return;
    }
    if (a.type == Action.Type.DECLINE) {
      g.need(initFace != Face.FLAG && initFace != Face.SWORD, "err.notLegalNow");
      initiative.remove(f); nextInitiative(g); return;
    }
    g.need(a.type == Action.Type.SELECT_PIECE, "err.notLegalNow");
    Piece p = g.piece(a.intArg(0));
    g.need(g.decision.pieces.contains(p.id), "err.notLegalNow");
    initiative.remove(f);
    Face face = initFace;
    if (face == Face.FLAG) {
      g.log("log.epicInitRetreatUnit", Msg.p(p));
      Combat.Seq seq = new Combat.Seq();
      final int hexes = p.kind.retreat;
      g.push(new Game.Proc() {
        boolean pushed;
        @Override public Decision run(Game gg) {
          if (!pushed) {
            pushed = true;
            // RV1: an Elephant's standard retreat is the Rampage, then the blocked-path rule (Epic II p.7; rule book p.15)
            if (p.kind.elephant() && gg.option(Game.RV1)) { gg.push(new Combat.ElephantRetreat(seq, p.id, p.id, hexes)); gg.push(new Combat.Rampage(p.id, p.side)); return null; }
            gg.push(new Combat.Retreat(seq, p.id, hexes)); return null;
          }
          gg.procs.pop(); gg.epic.nextInitiative(gg); return gg.decision;
        }
        @Override public boolean accept(Game gg, Action aa) { return false; }
      });
      return;
    }
    if (face == Face.SWORD) {
      g.log("log.epicInitLossUnit", Msg.p(p));
      g.removeBlocks(p, 1, Msg.of("banner.epicInitiative"));
      if (g.phase != Phase.OVER) nextInitiative(g);
      return;
    }
    // an order: a unit (or with a helmet, a leader: a lone leader, or an attached leader detached)
    if (p.isLeader() && !g.isLoneLeader(p)) p.detached = true; else p.ordered = true;
    p.issue = nextIssue++; p.orderCard = Card.values()[Card.ORDER_1_LEFT.ordinal() + f.ordinal()]; p.oneUnit = false; p.seat = SECS[f.ordinal()];
    g.log("log.epicInitOrdered", Msg.p(p));
    nextInitiative(g);
  }

  /** Movement-phase helper: an Epic turn moves Move-Fire-Move units a second time after battle. */
  boolean anyMoveFireMove(Game g) {
    for (Piece p : g.pieces) if (!p.gone && p.side == g.active && p.ordered && p.orderCard == Card.MOVE_FIRE_MOVE && !p.oneUnit) return true;
    return false;
  }

  // ================================================================== end of turn: draws

  /** End of turn: discard the cards played; First Strike replacements first; then two cards (never above the army's
   *  Command), or Order One Unit: draw three and keep two (one if two would exceed it). Returns true when a keep
   *  decision is pending. */
  boolean endTurnDraw(Game g) {
    Side s = g.active;
    g.discard.addAll(playedCards);
    boolean spartacus = playedCards.contains(Card.I_AM_SPARTACUS);
    if (g.option(Game.RV1)) for (Issue i : issues) if (i.eff == Card.I_AM_SPARTACUS) spartacus = true;   // RV1: a Counter Attack copy reshuffles too
    List<Issue> mine = new ArrayList<>(); for (Issue i : issues) mine.add(i.copy());
    lastIssues.put(s, mine);
    if (cdg(g)) return g.solo.epicEnd(g, spartacus, playedCards.size());   // the displays are refilled; no draws (Max Hand Size N/A)
    if (spartacus) { g.spartacusShuffle(g.active); g.log("log.spartacusReshuffle"); }
    boolean hidden = g.hh != null;   // hidden hands (0.1.416): every card dealt to its own hand's seat (open games draw as they always did)
    for (Side o : new ArrayList<>(g.firstStrikeDraws)) { g.hands.get(o).add(hidden ? g.drawCard(o) : g.drawCard()); g.log("log.firstStrikeDraw", o); }
    g.firstStrikeDraws.clear();
    int cap = g.commandCards(s), hand = g.hands.get(s).size();
    int lostDraws = g.drawsLost.getOrDefault(s, 0); g.drawsLost.remove(s);   // MF20: a named leader lost this turn
    boolean one = false; for (Issue i : issues) if (i.card.orderOne() || i.eff.orderOne()) one = true;
    if (one) {
      drawn.clear(); for (int i = 0; i < 3; i++) drawn.add(hidden ? g.drawCard(s, 3 - i) : g.drawCard());   // hidden: dealt to the Overall Commander alone, kept face down
      keep = Math.max(0, Math.min(2, cap - hand) - lostDraws);
      g.log("log.epicDrawThree", s, keep);
      if (keep == 0) { discardDrawn(g); return false; }
      g.phase = Phase.END;
      Decision d = g.dec(Decision.Kind.EPIC_KEEP, s, "prompt.epicKeep", s, keep);
      d.cards.addAll(drawn); d.max = keep;
      g.decision = d;
      return true;
    }
    int n = Math.max(0, Math.min(2, cap - hand) - lostDraws);
    for (int i = 0; i < n; i++) g.hands.get(s).add(hidden ? g.drawCard(s, n - i) : g.drawCard());
    g.log("log.epicDraws", s, n);
    return false;
  }
  private void acceptKeep(Game g, Action a) {
    g.need(a.type == Action.Type.CHOOSE_CARD, "err.notLegalNow");
    Card c = a.card(0);
    g.need(drawn.contains(c) && keep > 0, "err.notLegalNow");
    drawn.remove(c); g.hands.get(g.active).add(c); keep--;
    if (c.isHidden()) g.log("log.epicKept", g.active); else g.log("log.epicKept", g.active, c);   // hidden hands: the stand-in is not passed on (the words never name the card)
    if (keep > 0 && !drawn.isEmpty()) {
      Decision d = g.dec(Decision.Kind.EPIC_KEEP, g.active, "prompt.epicKeep", g.active, keep);
      d.cards.addAll(drawn); d.max = keep; g.decision = d; return;
    }
    discardDrawn(g);
    g.finishEndTurn();
  }
  private void discardDrawn(Game g) {
    boolean sp = drawn.contains(Card.I_AM_SPARTACUS);
    g.discard.addAll(drawn); drawn.clear(); keep = 0;
    if (sp) { g.spartacusShuffle(g.active); g.log("log.spartacusReshuffle"); }   // still reshuffles (Epic II rules)
  }

  Epic copy() {
    Epic e = new Epic();
    for (Issue i : issues) e.issues.add(i.copy());
    for (Map.Entry<Side, List<Issue>> en : lastIssues.entrySet()) { List<Issue> l = new ArrayList<>(); for (Issue i : en.getValue()) l.add(i.copy()); e.lastIssues.put(en.getKey(), l); }
    e.initiative.addAll(initiative); e.initFace = initFace; e.initSection = initSection; e.initEarly = initEarly;
    e.drawn.addAll(drawn); e.keep = keep; e.playedCards.addAll(playedCards); e.nextIssue = nextIssue;
    return e;
  }
}
