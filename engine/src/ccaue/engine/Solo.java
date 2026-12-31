// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.engine;
import ccue.engine.Side;
import ccue.engine.Msg;

import ccaue.engine.Board.*;
import ccaue.engine.Types.*;
import java.util.*;

/**
 * Solitaire card systems, chosen at start-up (game options SOLO:CDG or SOLO:PO3, with FS_FOG for the First Strike
 * fog-of-war feature).
 *
 * <p><b>CDG Solo System</b> (GMT 2022, rules summary and the Commands &amp; Colors: Ancients playsheet by Chris Crane).
 * Each side's hand is a Card Display of five slots A-E, one card each, dealt face down; A and B are flipped face up.
 * When one side's Command is larger, the difference adds second (face-down) cards: 1 = A; 2 = A, D; 3 = A, B, D;
 * 4+ = A, B, D, E. At the start of a turn the Fate Die is rolled (six faces: A or B; A, B or C; C or the lowest
 * order-count face-up card; C, D or E; D or E; a face-up Tactic card or the lowest order-count face-up card), the
 * named slots are flipped, and one of the cards the result allows is played. The played card's slot is refilled face
 * down. A result that allows no playable card is rolled again; with all five slots face up and nothing playable, slot
 * A's card is discarded and cards are drawn until a playable one appears, which is played. First Strike may answer a
 * Close Combat only when it is face up on the defender's display; its slot is refilled face down. "Equal to Command"
 * is the side's Command (Max Hand Size), not the number of cards on the display.
 *
 * <p><b>CDG Solo System, Epic</b> (CDG Solo System Pack 2, "Commands &amp; Colors: Epic Ancients II" playsheet by Luc
 * Boyer and Ken Kuhn). The same displays, the Max Hand Size marker at the side's Command (the Epic hand size has no
 * other use). Each card of the turn is chosen by its own Fate Die roll: the first at once, each further Field Command
 * card when the side rolls again for it (up to three Field Commands, one per section, or one Army Command card). Inspired
 * Field General play needs a second face-up copy on the display (both slots are refilled). Counter Attack copies the
 * card of the opponent's last turn the side chooses. Lowest order-count counts only cards that can be played now, as
 * they would order. Order One Unit refills its slot with one card, face up (no draw three, keep two). At the end of the
 * turn every slot played from is refilled face down; a side that played only one card turns one face-down card up.
 * Field General's Initiative is as the Epic rules.
 *
 * <p><b>Power of Three</b> (Richard Borg's solo method, as adapted for C&amp;C Ancients). Each side holds three
 * cards. On its turn a side plays one; then it keeps one of the others (known to it) and discards the rest, and draws
 * back up to three (the new cards stay unseen until its next turn). A First Strike in hand is played first, before
 * the Command card: a free strike by one of its units adjacent to an enemy unit, with its Battle Back dice (games
 * from 0.1.62, option PO3_FS_BB; before that its attack dice); the target may not Evade and does not Battle Back; no
 * Momentum Advance or bonus combat; no card dice (no effect if no unit is adjacent). "Equal to Command" is the
 * scenario's Command. (Rulings confirmed by Mark, 4 Nov 2026; Battle Back dice, 16 Nov 2026.)
 *
 * <p><b>First Strike? (fog of war)</b>, the unofficial feature of the v4.3 VASSAL module (Mark Benson): when a Close
 * Combat is declared the defender may try a First Strike. Any First Strike the player already knows about (face up
 * on a CDG display; the kept card in Power of Three) goes back into the draw deck and is replaced; then a First
 * Strike is played only if one is among the defender's cards. So the attacker cannot tell from the open cards.
 */
public final class Solo {
  /** Start option (games from 0.1.62): Power of Three's First Strike rolls the unit's Battle Back dice, as the standard rule. */
  public static final String PO3_FS_BB = "PO3_FS_BB";
  public enum Mode { CDG, PO3 }
  public static final String[] FATE = { "AB", "ABC", "C", "CDE", "DE", "T" };
  public static final String SLOTS = "ABCDE";

  /** A card on a CDG display. */
  public static final class Slotted {
    public final Card card; public boolean up;
    Slotted(Card c, boolean up) { card = c; this.up = up; }
    Slotted copy() { return new Slotted(card, up); }
  }

  public final Mode mode;
  public final boolean fog;
  /** CDG: each side's five slots (A-E); a slot may hold a second card for a larger Command. */
  public final EnumMap<Side, List<List<Slotted>>> display = new EnumMap<>(Side.class);
  /** CDG: slots that keep a second card when refilled (from the Command difference). */
  public final EnumMap<Side, Set<Integer>> doubled = new EnumMap<>(Side.class);
  /** The side's Command (Max Hand Size), for "equal to Command". */
  public final EnumMap<Side, Integer> level = new EnumMap<>(Side.class);
  /** CDG: this turn's Fate Die face (index into FATE), or -1. */
  public int fate = -1;
  /** CDG: slots the current Fate result allows. */
  public final Set<Integer> allowed = new TreeSet<>();
  /** CDG: slot of the card played this turn; slots emptied by a First Strike played in defence. */
  public int playedSlot = -1;
  public final List<int[]> fsSlots = new ArrayList<>();   // {side ordinal, slot}
  /** CDG: face-up cards still to be turned for the Tactic result (the player picks the slots). */
  public int flipsNeeded;
  /** CDG: the forced play when the whole display is face up and unplayable. */
  public Card forced;
  /** Epic: the slots played from this turn (each refilled at its end), and those of Order One Unit cards (refilled face up). */
  public final List<Integer> epicSlots = new ArrayList<>();
  public final Set<Integer> faceUpRefill = new TreeSet<>();
  /** Epic: the end-of-turn turn-up (a side that played one card turns a face-down card up). */
  public boolean endFlip;
  /** PO3: the card each side kept (known to it); the rest of its hand is unseen until its turn. */
  public final EnumMap<Side, Card> kept = new EnumMap<>(Side.class);
  /** PO3: the side has looked at its hand (its turn has begun). */
  public final EnumMap<Side, Boolean> seen = new EnumMap<>(Side.class);
  /** PO3: First Strikes still to be played at the start of this turn. */
  public int po3Strikes;

  Solo(Mode m, boolean fog) { mode = m; this.fog = fog; }

  static Solo of(Game g) {
    Mode m = g.option("SOLO:CDG") ? Mode.CDG : g.option("SOLO:PO3") ? Mode.PO3 : null;
    if (g.board.isEpic() && m != Mode.CDG) return null;   // Epic: the CDG Solo System's Epic Ancients II playsheet (Power of Three is for the standard game)
    return m == null ? null : new Solo(m, g.option("FS_FOG"));
  }

  // ================================================================== set-up

  void deal(Game g) {
    for (Side s : Side.values()) { level.put(s, g.baseCards(s)); seen.put(s, false); }
    if (mode == Mode.PO3) {
      for (Side s : Side.values()) { for (int i = 0; i < 3; i++) g.hands.get(s).add(g.drawCard()); }
      g.log("log.po3Deal");
      return;
    }
    for (Side s : Side.values()) {
      List<List<Slotted>> d = new ArrayList<>();
      for (int i = 0; i < 5; i++) d.add(new ArrayList<>());
      display.put(s, d); doubled.put(s, new TreeSet<>());
    }
    for (int i = 0; i < 5; i++) for (Side s : Side.values()) display.get(s).get(i).add(new Slotted(g.drawCard(), false));
    Side big = level.get(Side.TOP) > level.get(Side.BOTTOM) ? Side.TOP : Side.BOTTOM;
    int diff = Math.abs(level.get(Side.TOP) - level.get(Side.BOTTOM));
    String[] sheet = scenarioDisplay(g);
    if (sheet != null) diff = Integer.parseInt(sheet[1]);   // the playsheet's scenario note fixes the set-up difference
    for (int slot : extraSlots(diff)) { display.get(big).get(slot).add(new Slotted(g.drawCard(), false)); doubled.get(big).add(slot); }
    for (Side s : Side.values()) for (int slot = 0; slot < 2; slot++) display.get(s).get(slot).get(0).up = true;   // A and B face up
    sync(g);
    g.log("log.cdgDeal", Side.TOP, level.get(Side.TOP), Side.BOTTOM, level.get(Side.BOTTOM));
  }
  /** Playsheet scenario notes (Lake Trasimenus, Brindisi Raid, Phyle): option CDG_DISPLAY:diff:slots — set up for that
   *  Command difference; the larger side's second cards in those slots are not refilled once played; the growing
   *  side's hand growth changes only its Command, not the displays. */
  static String[] scenarioDisplay(Game g) {
    for (String o : g.rules()) if (o.startsWith("CDG_DISPLAY:")) { String[] f = o.split(":"); return new String[] { f[0], f[1], f.length > 2 ? f[2] : "" }; }
    return null;
  }
  /** The variable hand size table: slots that take a second card for a Command difference. */
  static int[] extraSlots(int diff) {
    switch (Math.min(diff, 4)) {
      case 1: return new int[] { 0 };
      case 2: return new int[] { 0, 3 };
      case 3: return new int[] { 0, 1, 3 };
      case 4: return new int[] { 0, 1, 3, 4 };
      default: return new int[0];
    }
  }
  /** CDG: the cards on a side's display (what its hand holds by the rules). */
  public int displayCount(Side s) { int n = 0; for (List<Slotted> sl : display.get(s)) n += sl.size(); return n; }
  /** The engine's hand list mirrors the display (every card on it). */
  void sync(Game g) {
    if (mode != Mode.CDG) return;
    for (Side s : Side.values()) { List<Card> h = g.hands.get(s); h.clear(); for (List<Slotted> sl : display.get(s)) for (Slotted c : sl) h.add(c.card); }
  }

  // ================================================================== a turn

  /** Called at the start of a turn, after the normal PLAY_CARD decision was built. */
  void turnStart(Game g) {
    Side s = g.active;
    if (mode == Mode.PO3) {
      seen.put(s, true);
      po3Strikes = 0;
      for (Card c : g.hands.get(s)) if (c == Card.FIRST_STRIKE) po3Strikes++;
      if (po3Strikes == g.hands.get(s).size()) po3Strikes--;   // only First Strikes: the last is played as the turn's card
      if (po3Strikes > 0) { po3FirstStrike(g); return; }
      restrictPo3(g);
      return;
    }
    fate = -1; allowed.clear(); playedSlot = -1; forced = null; flipsNeeded = 0;
    rollFate(g);
  }

  private void rollFate(Game g) {
    Side s = g.active;
    for (int tries = 0; ; tries++) {
      if (g.epic != null && tries >= 200) { forcedDraw(g); return; }   // a guard: rerolls that never find a card
      fate = g.rand(6);
      g.log("log.fate", s, Msg.k("fate." + FATE[fate]));
      allowed.clear(); flipsNeeded = 0;
      switch (FATE[fate]) {
        case "AB": flip(s, 0, 1); allowed.addAll(Arrays.asList(0, 1)); break;
        case "ABC": flip(s, 0, 1, 2); allowed.addAll(Arrays.asList(0, 1, 2)); break;
        case "C": flip(s, 2); allowed.add(2); break;
        case "CDE": flip(s, 2, 3, 4); allowed.addAll(Arrays.asList(2, 3, 4)); break;
        case "DE": flip(s, 3, 4); allowed.addAll(Arrays.asList(3, 4)); break;
        case "T": {
          int up = faceUpCount(s), down = faceDownCount(s);
          flipsNeeded = Math.min(Math.max(0, 2 - up), down);
          break;
        }
      }
      sync(g);
      if (flipsNeeded > 0) { askFlip(g); return; }
      if (!playableCards(g).isEmpty()) { offer(g); return; }
      if (allFaceUp(s) && noneUsable(g, s)) { forcedDraw(g); return; }
      g.log("log.fateReroll", s);
    }
  }

  private void askFlip(Game g) {
    Decision d = g.dec(Decision.Kind.SOLO_FLIP, g.active, "prompt.soloFlip", g.active, flipsNeeded);
    for (int i = 0; i < 5; i++) for (Slotted c : display.get(g.active).get(i)) if (!c.up) { d.options.add(String.valueOf(SLOTS.charAt(i))); break; }
    g.decision = d;
  }
  /** SOLO_FLIP: turn the face-down card(s) in the chosen slot. */
  void acceptFlip(Game g, Action a) {
    g.need(a.type == Action.Type.CHOOSE_CARD && g.decision.options.contains(a.arg(0)), "err.notLegalNow");
    int slot = SLOTS.indexOf(a.arg(0));
    Slotted turned = null;
    for (Slotted c : display.get(g.active).get(slot)) if (!c.up) { c.up = true; turned = c; break; }   // one card at a time
    flipsNeeded--;
    g.log("log.soloFlipped", g.active, a.arg(0), turned.card);
    sync(g);
    if (endFlip) { endFlip = false; flipsNeeded = 0; g.finishEndTurn(); return; }   // Epic: the end-of-turn turn-up
    if (flipsNeeded > 0 && faceDownCount(g.active) > 0) { askFlip(g); return; }
    if (!playableCards(g).isEmpty()) { offer(g); return; }
    if (allFaceUp(g.active) && noneUsable(g, g.active)) { forcedDraw(g); return; }
    g.log("log.fateReroll", g.active);
    rollFate(g);
  }

  /** The cards the Fate result allows, as a PLAY_CARD decision. */
  private void offer(Game g) {
    if (g.epic != null) { offerEpic(g); return; }
    Decision d = g.dec(Decision.Kind.PLAY_CARD, g.active, "prompt.soloPlay", g.active, Msg.k("fate." + FATE[fate]));
    for (Card c : playableCards(g)) if (!d.cards.contains(c)) d.cards.add(c);
    g.decision = d;
  }
  /** Five face-up unplayable cards: discard slot A, draw until a playable card shows; it is played. */
  private void forcedDraw(Game g) {
    Side s = g.active;
    List<Slotted> a = display.get(s).get(0);
    Slotted gone = a.remove(0); g.discard.add(gone.card);
    g.log("log.cdgForced", s, gone.card);
    Card c;
    for (int n = 0; ; n++) {
      c = g.drawCard();
      if (g.epic != null ? !g.epic.plays(g, c).isEmpty() : c != Card.FIRST_STRIKE) break;
      if (g.epic != null && n >= 60) break;   // Epic: no card of the deck can be played now (every section given one)
      g.discard.add(c); g.log("log.cdgDiscardDrawn", c);
    }
    a.add(0, new Slotted(c, true));
    sync(g);
    if (g.epic != null && g.epic.plays(g, c).isEmpty()) { fate = -1; allowed.clear(); epicNone(g); return; }
    forced = c; allowed.clear(); allowed.add(0);
    Decision d = g.dec(g.epic != null ? Decision.Kind.EPIC_PLAY : Decision.Kind.PLAY_CARD, s, "prompt.soloForced", s, c);
    d.cards.add(c);
    g.decision = d;
  }

  /** Cards the active side may play now. */
  public List<Card> playableCards(Game g) {
    Side s = g.active;
    List<Card> out = new ArrayList<>();
    if (mode == Mode.PO3) { for (Card c : g.hands.get(s)) if (c != Card.FIRST_STRIKE) out.add(c); return out; }
    if (forced != null) { out.add(forced); return out; }
    List<List<Slotted>> d = display.get(s);
    String f = fate >= 0 ? FATE[fate] : "";
    for (int i : allowed) for (Slotted c : d.get(i)) if (c.up && usable(c.card, g)) out.add(c.card);
    if (f.equals("C") || f.equals("T")) {
      // ... or the lowest order-count face-up card (slots A, B, D, E for the C result; the whole display for T)
      List<Card> cand = new ArrayList<>();
      for (int i = 0; i < 5; i++) {
        if (f.equals("C") && i == 2) continue;
        for (Slotted c : d.get(i)) if (c.up && c.card.group != Card.Group.TACTIC && (g.epic == null || usable(c.card, g))) cand.add(c.card);   // Epic: only cards that can be played now
      }
      int low = Integer.MAX_VALUE;
      for (Card c : cand) low = Math.min(low, orderCount(g, c));
      for (Card c : cand) if (orderCount(g, c) == low) out.add(c);
      if (f.equals("T")) for (int i = 0; i < 5; i++) for (Slotted c : d.get(i)) if (c.up && c.card.group == Card.Group.TACTIC && usable(c.card, g)) out.add(c.card);
    }
    return out;
  }
  /** First Strike orders nothing on one's own turn (it answers a Close Combat). */
  private boolean usable(Card c, Game g) { return g.epic != null ? !g.epic.plays(g, c).isEmpty() : c != Card.FIRST_STRIKE; }   // Epic: a play the Epic rules allow now

  /** The playsheet's "order count": units the card can order with the battlefield as it is now. */
  public int orderCount(Game g, Card c) {
    Side s = g.active;
    List<Piece> units = new ArrayList<>();
    for (Piece p : g.own(s)) if (!p.isLeader() && p.hex != null && !p.gone) units.add(p);
    switch (c.group) {
      case SECTION: {
        int[] cap = { c.orders(Flank.LEFT), c.orders(Flank.CENTER), c.orders(Flank.RIGHT) };
        // units on one section first, then those on a dotted line (either section)
        List<EnumSet<Flank>> need = new ArrayList<>();
        for (Piece p : units) need.add(g.board.flanks(p.hex, s));
        need.sort(Comparator.comparingInt(EnumSet::size));
        int n = 0;
        for (EnumSet<Flank> fs : need) for (Flank f : fs) if (cap[f.ordinal()] > 0) { cap[f.ordinal()]--; n++; break; }
        return n;
      }
      case TROOP: {
        if (g.epic != null) return epicTroopCount(g, c, units);
        int n = 0;
        for (Piece p : units) if (Orders.troopFits(c, p.kind) || (c == Card.ORDER_MOUNTED && p.hoplite)) n++;
        return n == 0 ? Math.min(1, units.size()) : Math.min(n, level.get(s));
      }
      case LEADERSHIP: {
        Flank f = c.inspiredFlank(); int best = 0;
        for (Piece l : g.own(s)) {
          if (!l.isLeader() || l.hex == null || l.gone) continue;
          if (!g.inFlank(f, l.hex, s)) continue;
          int n = g.unitAt(l.hex) != null && g.unitAt(l.hex).side == s ? 1 : 0;
          Set<Hex> seen = new HashSet<>(); seen.add(l.hex); Deque<Hex> q = new ArrayDeque<>(); q.add(l.hex); int linked = 0;
          while (!q.isEmpty() && linked < c.linkedHexes()) {
            Hex h = q.poll();
            for (Hex nb : g.board.neighbours(h)) {
              if (linked >= c.linkedHexes() || !seen.add(nb)) continue;
              Piece u = g.unitAt(nb);
              if (u != null && u.side == s) { linked++; q.add(nb); }
            }
          }
          best = Math.max(best, n + linked);
        }
        return best == 0 ? Math.min(1, units.size()) : best;
      }
      default: return Integer.MAX_VALUE;
    }
  }

  /** Epic: a troop card's order count is what its best play now orders: as the Army Command card (the turn's first card,
   *  up to the Command), or as a Field Command card in one section not yet given a card (3 or fewer of the type). */
  private int epicTroopCount(Game g, Card c, List<Piece> units) {
    Side s = g.active;
    int best = 0;
    List<String> ps = g.epic.plays(g, c);
    int[] bySec = new int[3]; int all = 0;
    for (Piece p : units) {
      if (!(Orders.troopFits(c, p.kind) || (c == Card.ORDER_MOUNTED && p.hoplite))) continue;
      all++;
      for (Flank f : g.board.flanks(p.hex, s)) bySec[f.ordinal()]++;
    }
    for (String p : ps) {
      String[] f = p.split(":");
      if (f[0].equals("A")) best = Math.max(best, Math.min(all, level.get(s)));
      else if (f[0].equals("F") && f[1].length() == 1) best = Math.max(best, Math.min(bySec["LCR".indexOf(f[1].charAt(0))], Epic.fieldLimit(c)));
    }
    return best;
  }

  // ================================================================== Epic

  /** Epic: the card phase's decision (Epic.playDecision). The turn's first card: the Fate Die at once. A further card:
   *  roll the Fate Die for it (FATE) or be done (DONE). */
  void epicPlayDecision(Game g) {
    Side s = g.active;
    if (forced != null || fate >= 0) { if (forced != null) { Decision d = g.dec(Decision.Kind.EPIC_PLAY, s, "prompt.soloForced", s, forced); d.cards.add(forced); g.decision = d; } else offerEpic(g); return; }
    if (g.epic.issues.isEmpty()) {
      epicSlots.clear(); faceUpRefill.clear(); allowed.clear(); playedSlot = -1; flipsNeeded = 0; endFlip = false;
      if (!anyPlayable(g)) { epicNone(g); return; }
      rollFate(g);
      return;
    }
    Decision d = g.dec(Decision.Kind.EPIC_PLAY, s, "prompt.soloEpicMore", s, 3 - g.epic.costUsed());
    if (anyPlayable(g)) d.options.add("FATE");
    d.options.add("DONE");
    d.canDecline = true;
    g.decision = d;
  }
  /** Epic: ROLL (FATE): the Fate Die for the next card. */
  void epicFate(Game g) {
    g.need(g.decision.options.contains("FATE"), "err.notLegalNow");
    rollFate(g);
  }
  /** No card on the display can be played now: the first card passes the turn, a later one ends the card phase. */
  private void epicNone(Game g) {
    Side s = g.active;
    Decision d = g.dec(Decision.Kind.EPIC_PLAY, s, g.epic.issues.isEmpty() ? "prompt.soloEpicNone" : "prompt.soloEpicNoMore", s);
    d.options.add(g.epic.issues.isEmpty() ? "PASS" : "DONE"); d.canDecline = true;
    g.decision = d;
  }
  /** Epic: some card on the display (face up or down) could be played now (so a Fate Die roll can find it). */
  private boolean anyPlayable(Game g) {
    for (List<Slotted> sl : display.get(g.active)) for (Slotted c : sl) if (usable(c.card, g)) return true;
    return false;
  }
  /** Epic: the cards the Fate result allows, as an EPIC_PLAY decision (a further card may still be declined: Done). */
  private void offerEpic(Game g) {
    Side s = g.active;
    Decision d = g.dec(Decision.Kind.EPIC_PLAY, s, g.epic.issues.isEmpty() ? "prompt.soloEpicPlay" : "prompt.soloEpicPlayMore", s, Msg.k("fate." + FATE[fate]), 3 - g.epic.costUsed());
    for (Card c : playableCards(g)) if (!d.cards.contains(c)) d.cards.add(c);
    if (!g.epic.issues.isEmpty()) { d.options.add("DONE"); d.canDecline = true; }
    g.decision = d;
  }
  /** Epic: the face-up copies of a card on the side's display (Inspired Field General play needs two). */
  public int faceUpCopies(Side s, Card c) { int n = 0; for (List<Slotted> sl : display.get(s)) for (Slotted x : sl) if (x.up && x.card == c) n++; return n; }
  /** Epic: card c (playing as eff) is played from the display; an Inspired Field General pair takes a second face-up copy. */
  void playedEpic(Game g, Card c, Card eff, boolean pair) {
    played(g, c);
    epicSlots.add(playedSlot);
    if (c.orderOne() || eff.orderOne()) faceUpRefill.add(playedSlot);
    if (pair) {
      List<List<Slotted>> d = display.get(g.active);
      int slot = -1;
      for (int i = 0; i < 5 && slot < 0; i++) for (Iterator<Slotted> it = d.get(i).iterator(); it.hasNext(); ) { Slotted x = it.next(); if (x.up && x.card == c) { it.remove(); slot = i; break; } }
      g.need(slot >= 0, "err.cardNotInHand");
      epicSlots.add(slot);
      if (c.orderOne()) faceUpRefill.add(slot);
      sync(g);
    }
    playedSlot = -1; fate = -1; allowed.clear(); flipsNeeded = 0;
  }
  /** Epic end of turn (after the cards are discarded): Spartacus' reshuffle, every slot played from refilled (Order One
   *  Unit face up), First Strike slots refilled; one card played: one face-down card turned up (SOLO_FLIP, true). */
  boolean epicEnd(Game g, boolean spartacus, int cardsPlayed) {
    Side s = g.active;
    if (spartacus) { spartacusReshuffle(g); g.log("log.spartacusReshuffle"); }
    for (int[] f : fsSlots) refillSlot(g, Side.values()[f[0]], f[1]);
    fsSlots.clear();
    for (int slot : epicSlots) {
      int before = display.get(s).get(slot).size();
      refillSlot(g, s, slot);
      if (faceUpRefill.contains(slot)) { List<Slotted> sl = display.get(s).get(slot); for (int i = before; i < sl.size(); i++) sl.get(i).up = true; }
    }
    if (!faceUpRefill.isEmpty()) g.log("log.cdgOneUnitUp", s);
    epicSlots.clear(); faceUpRefill.clear(); fate = -1; allowed.clear(); forced = null; playedSlot = -1;
    sync(g);
    if (cardsPlayed == 1 && faceDownCount(s) > 0) {
      endFlip = true; flipsNeeded = 1;
      g.phase = Game.Phase.END;
      Decision d = g.dec(Decision.Kind.SOLO_FLIP, s, "prompt.soloEpicTurnUp", s);
      for (int i = 0; i < 5; i++) for (Slotted c : display.get(s).get(i)) if (!c.up) { d.options.add(String.valueOf(SLOTS.charAt(i))); break; }
      g.decision = d;
      return true;
    }
    return false;
  }

  /** PLAY_CARD in a solo mode: take the card off the display (from an allowed slot). */
  void played(Game g, Card c) {
    if (mode == Mode.PO3) { g.hands.get(g.active).remove(c); kept.remove(g.active); return; }
    List<List<Slotted>> d = display.get(g.active);
    int slot = -1;
    if (forced != null) slot = 0;
    else {
      for (int i : allowed) if (slot < 0) for (Slotted s : d.get(i)) if (s.up && s.card == c) { slot = i; break; }
      if (slot < 0) for (int i = 0; i < 5 && slot < 0; i++) for (Slotted s : d.get(i)) if (s.up && s.card == c) { slot = i; break; }
    }
    g.need(slot >= 0, "err.cardNotInHand");
    List<Slotted> sl = d.get(slot);
    for (Iterator<Slotted> it = sl.iterator(); it.hasNext(); ) { Slotted s = it.next(); if (s.up && s.card == c) { it.remove(); break; } }
    playedSlot = slot; forced = null;
    sync(g);
  }

  /** End of turn (CDG): refill the played slot face down; refill slots emptied by a defensive First Strike. */
  void refill(Game g) {
    for (int[] f : fsSlots) refillSlot(g, Side.values()[f[0]], f[1]);
    fsSlots.clear();
    if (playedSlot >= 0) refillSlot(g, g.active, playedSlot);
    playedSlot = -1;
    sync(g);
  }
  private void refillSlot(Game g, Side s, int slot) {
    List<Slotted> sl = display.get(s).get(slot);
    String[] sheet = scenarioDisplay(g);
    if (sheet != null && sheet[2].indexOf(SLOTS.charAt(slot)) >= 0 && doubled.get(s).remove(slot) && !sl.isEmpty()) return;   // its second card is not refilled
    int want = doubled.get(s).contains(slot) ? 2 : 1;
    while (sl.size() < want) sl.add(new Slotted(g.drawCard(), false));
  }

  // ================================================================== Power of Three

  private void restrictPo3(Game g) {
    g.decision.cards.clear();
    for (Card c : g.hands.get(g.active)) if (c != Card.FIRST_STRIKE && !g.decision.cards.contains(c)) g.decision.cards.add(c);
    if (g.decision.cards.isEmpty()) g.decision.cards.addAll(g.hands.get(g.active));   // only First Strikes: one is played as the turn's card
  }
  /** A First Strike in hand is played first: pick a unit adjacent to an enemy unit and its target. */
  private void po3FirstStrike(Game g) {
    Side s = g.active;
    Decision d = g.dec(Decision.Kind.SOLO_FIRST_STRIKE, s, "prompt.po3FirstStrike", s);
    for (Piece p : g.own(s)) if (!p.isLeader() && p.hex != null && !p.gone && g.adjacentEnemyUnit(p.hex, s)) d.pieces.add(p.id);
    g.hands.get(s).remove(Card.FIRST_STRIKE); g.discard.add(Card.FIRST_STRIKE); po3Strikes--;
    if (d.pieces.isEmpty()) {
      g.log("log.po3FirstStrikeNone", s);
      if (po3Strikes > 0) { po3FirstStrike(g); return; }
      g.decision = g.dec(Decision.Kind.PLAY_CARD, s, "prompt.playCard", s); restrictPo3(g);
      return;
    }
    g.log("log.po3FirstStrike", s);
    g.decision = d;
  }
  /** SOLO_FIRST_STRIKE: ATTACK|unit|target: a First Strike with no Battle Back. */
  void acceptPo3Strike(Game g, Action a) {
    g.need(a.type == Action.Type.ATTACK, "err.notLegalNow");
    Piece p = g.piece(a.intArg(0)); Hex t = a.hex(1);
    g.need(g.decision.pieces.contains(p.id) && Board.distance(p.hex, t) == 1, "err.notLegalNow");
    Piece e = g.unitAt(t);
    g.need(e != null && e.side != p.side, "err.notLegalNow");
    g.log("log.po3Strikes", Msg.p(p), Msg.p(e));
    Combat.Seq seq = new Combat.Seq(); seq.full(p); seq.full(e);
    g.push(new Game.Proc() {
      boolean done;
      @Override public Decision run(Game gg) {
        if (done) { gg.solo.afterPo3Strike(gg); return null; }
        done = true;
        Combat.Strike st = new Combat.Strike(seq, p, e, Combat.Strike.Type.FIRST_STRIKE);
        // the standard rule: the unit's Battle Back dice (Mark, 16 Nov 2026; CCA FAQ). Games before 0.1.62 rolled attack
        // dice and replay as played. No Evade, Battle Back, advance or card dice either way.
        st.attackDice = !gg.option(PO3_FS_BB);
        gg.push(st); return null;
      }
      @Override public boolean accept(Game gg, Action aa) { return false; }
    });
  }
  void afterPo3Strike(Game g) {
    if (g.phase == Game.Phase.OVER) return;
    if (po3Strikes > 0) { po3FirstStrike(g); return; }
    g.decision = g.dec(Decision.Kind.PLAY_CARD, g.active, "prompt.playCard", g.active); restrictPo3(g);
  }
  /** End of turn: keep one of the remaining cards (if more than one), discard the rest, draw back up to three. */
  boolean needsKeep(Game g) { return mode == Mode.PO3 && g.hands.get(g.active).size() > 1; }
  void askKeep(Game g) {
    Decision d = g.dec(Decision.Kind.SOLO_KEEP, g.active, "prompt.po3Keep", g.active);
    for (Card c : g.hands.get(g.active)) if (!d.cards.contains(c)) d.cards.add(c);
    g.decision = d;
  }
  void acceptKeep(Game g, Action a) {
    g.need(a.type == Action.Type.CHOOSE_CARD, "err.notLegalNow");
    Card k = a.card(0);
    List<Card> h = g.hands.get(g.active);
    g.need(h.contains(k), "err.cardNotInHand");
    List<Card> rest = new ArrayList<>(h); rest.remove(k);
    g.discard.addAll(rest); h.clear(); h.add(k); kept.put(g.active, k);
    g.log("log.po3Kept", g.active, rest.size());
  }
  void po3Draw(Game g, Side s) {
    List<Card> h = g.hands.get(s);
    while (h.size() < 3) h.add(g.drawCard());
    seen.put(s, false);
  }

  // ================================================================== First Strike in defence

  /** RESPOND options for First Strike: the card itself (CDG: only face up), and "First Strike?" with fog of war. */
  List<String> fsResponses(Game g, Side def) {
    List<String> o = new ArrayList<>();
    if (mode == Mode.CDG && faceUpFs(def) != null) o.add("FIRST_STRIKE");
    if (fog) o.add("FIRST_STRIKE_TRY");   // offered whatever the defender holds: the attacker cannot tell
    return o;
  }
  /** Remove a First Strike played in defence (CDG: a face-up one first); its slot is refilled at the end of the turn. */
  void removeFs(Game g, Side s) {
    if (mode == Mode.PO3) { g.hands.get(s).remove(Card.FIRST_STRIKE); if (kept.get(s) == Card.FIRST_STRIKE) kept.remove(s); return; }
    int[] at = faceUpFs(s);
    if (at == null) at = anyFs(s);
    display.get(s).get(at[0]).remove(at[1]);
    fsSlots.add(new int[] { s.ordinal(), at[0] });
    sync(g);
  }
  /** "First Strike?": known First Strikes go back to the deck and are replaced; then one is played if in hand. */
  boolean tryFs(Game g, Side s) {
    int returned = 0;
    if (mode == Mode.CDG) {
      for (List<Slotted> sl : display.get(s)) for (int i = 0; i < sl.size(); i++) {
        Slotted c = sl.get(i);
        if (c.up && c.card == Card.FIRST_STRIKE) {
          Card r = g.drawCard(); g.deck.add(c.card); returned++;   // replace first, so the same card cannot come straight back
          sl.set(i, new Slotted(r, true));   // the replacement takes the slot as it was (face up)
        }
      }
      sync(g);
    } else if (kept.get(s) == Card.FIRST_STRIKE) {
      g.hands.get(s).remove(Card.FIRST_STRIKE); kept.remove(s); returned++;
      g.hands.get(s).add(g.drawCard()); g.deck.add(Card.FIRST_STRIKE);
    }
    if (returned > 0) g.log("log.fsFogReturned", s, returned);
    boolean has = g.hands.get(s).contains(Card.FIRST_STRIKE);
    if (!has) g.log("log.fsFogNone", s);
    return has;
  }

  /** I Am Spartacus in the CDG Solo System: discard every face-down card from both displays, shuffle the draw deck and
   *  the discards together, and replace each discarded card face down. */
  void spartacusReshuffle(Game g) {
    List<int[]> holes = new ArrayList<>();
    for (Side s : Side.values()) {
      List<List<Slotted>> d = display.get(s);
      for (int i = 0; i < 5; i++) for (Iterator<Slotted> it = d.get(i).iterator(); it.hasNext(); ) { Slotted c = it.next(); if (!c.up) { g.discard.add(c.card); it.remove(); holes.add(new int[] { s.ordinal(), i }); } }
    }
    g.deck.addAll(g.discard); g.discard.clear();
    for (int[] h : holes) display.get(Side.values()[h[0]]).get(h[1]).add(new Slotted(g.drawCard(), false));
    g.log("log.cdgSpartacus", holes.size());
    sync(g);
  }

  // ================================================================== helpers

  private void flip(Side s, int... slots) { for (int i : slots) for (Slotted c : display.get(s).get(i)) c.up = true; }
  public int faceUpCount(Side s) { int n = 0; for (List<Slotted> sl : display.get(s)) for (Slotted c : sl) if (c.up) n++; return n; }
  public int faceDownCount(Side s) { int n = 0; for (List<Slotted> sl : display.get(s)) for (Slotted c : sl) if (!c.up) n++; return n; }
  private boolean allFaceUp(Side s) { return faceDownCount(s) == 0; }
  /** No card on the display can be played for any purpose (only First Strikes). */
  private boolean noneUsable(Game g, Side s) { for (List<Slotted> sl : display.get(s)) for (Slotted c : sl) if (usable(c.card, g)) return false; return true; }
  private int[] faceUpFs(Side s) { List<List<Slotted>> d = display.get(s); for (int i = 0; i < 5; i++) for (int j = 0; j < d.get(i).size(); j++) if (d.get(i).get(j).up && d.get(i).get(j).card == Card.FIRST_STRIKE) return new int[] { i, j }; return null; }
  private int[] anyFs(Side s) { List<List<Slotted>> d = display.get(s); for (int i = 0; i < 5; i++) for (int j = 0; j < d.get(i).size(); j++) if (d.get(i).get(j).card == Card.FIRST_STRIKE) return new int[] { i, j }; return null; }

  /** The side's Command changed (scenario rules: banners, hand growth, a leader lost): CDG adds a second card to the
   *  next slot of the table for an increase; for a decrease the doubled slot is not refilled. */
  void levelChanged(Game g, Side s, int newLevel) {
    level.put(s, newLevel);
    if (mode != Mode.CDG || scenarioDisplay(g) != null) return;
    int diff = level.get(s) - level.get(s.other());
    Set<Integer> want = new TreeSet<>(); for (int i : extraSlots(Math.max(0, diff))) want.add(i);
    Set<Integer> other = new TreeSet<>(); for (int i : extraSlots(Math.max(0, -diff))) other.add(i);
    for (int i : want) if (doubled.get(s).add(i) && (!g.option(Game.RV1) || display.get(s).get(i).size() < 2)) display.get(s).get(i).add(new Slotted(g.drawCard(), false));   // never a third card in a slot (RV1 games; older games replay as played)
    if (g.option(Game.RV1)) { dropSeconds(g, s, want); dropSeconds(g, s.other(), other); }   // RV1: the CDG playsheet (Hellespont note)
    doubled.get(s).retainAll(want);
    doubled.get(s.other()).retainAll(other);
    sync(g);
  }

  /** A slot no longer doubled: its second card is discarded, not refilled (CDG playsheet, Hellespont note). */
  private void dropSeconds(Game g, Side side, Set<Integer> keep) {
    for (int i : new ArrayList<>(doubled.get(side))) {
      if (keep.contains(i)) continue;
      List<Slotted> sl = display.get(side).get(i);
      if (sl.size() < 2) continue;
      Slotted c = sl.remove(sl.size() - 1);
      g.discard.add(c.card);
      g.log("log.cdgSecondDiscarded", side, String.valueOf("ABCDE".charAt(i)));
    }
  }

  Solo copy() {
    Solo o = new Solo(mode, fog);
    for (Side s : display.keySet()) { List<List<Slotted>> d = new ArrayList<>(); for (List<Slotted> sl : display.get(s)) { List<Slotted> c = new ArrayList<>(); for (Slotted x : sl) c.add(x.copy()); d.add(c); } o.display.put(s, d); }
    for (Side s : doubled.keySet()) o.doubled.put(s, new TreeSet<>(doubled.get(s)));
    o.level.putAll(level); o.fate = fate; o.allowed.addAll(allowed); o.playedSlot = playedSlot;
    for (int[] f : fsSlots) o.fsSlots.add(f.clone());
    o.flipsNeeded = flipsNeeded; o.forced = forced; o.kept.putAll(kept); o.seen.putAll(seen); o.po3Strikes = po3Strikes;
    o.epicSlots.addAll(epicSlots); o.faceUpRefill.addAll(faceUpRefill); o.endFlip = endFlip;
    return o;
  }
}
