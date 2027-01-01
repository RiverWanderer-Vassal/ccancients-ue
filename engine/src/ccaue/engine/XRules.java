// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.engine;
import ccue.engine.Msg;
import ccue.engine.Side;

import ccaue.engine.Board.*;
import ccaue.engine.Game.Phase;
import ccaue.engine.Types.*;
import java.util.*;

/**
 * Rules shared by the commandsandcolors.net X series of scenarios (game-only): the phalanx (X_PHALANX:side), elephants
 * and terrain (ELEPHANT_NO_TERRAIN, ELEPHANT_BROKEN_GO), the Line Command limit and rally (LINE_MAX=n, LINE_RALLY), a
 * first unit of a kind worth no banner (NO_BANNER_FIRST:side=KIND), and a side's opening turns (FIRST_TURNS:side=n).
 * Every method does nothing without its option. Rulings where the rules are unclear are written in each scenario ("UE:").
 */
final class XRules {
  private XRules() {}

  // ------------------------------------------------------------------ the phalanx (X01 rule 1)

  /** That side's medium and heavy infantry are phalanx infantry (X_PHALANX:SIDE), or only its heavy (X_PHALANX:SIDE=HI). */
  static boolean phalanx(Game g, Piece p) {
    if (p == null || p.isLeader() || (p.kind != Kind.MI && p.kind != Kind.HI)) return false;
    return g.option("X_PHALANX:" + p.side) || g.option("X_PHALANX:" + p.side + "=" + p.kind.name());
  }
  /** The phalanx's two front hexes: toward the enemy's side of the battlefield. */
  static List<Hex> front(Game g, Piece p, Hex at) { return at == null ? Collections.<Hex>emptyList() : g.board.rearNeighbours(at, p.side.other()); }
  static boolean fromFront(Game g, Piece ph, Hex other) { return ph.hex != null && other != null && front(g, ph, ph.hex).contains(other); }
  /** Clear ground with no terrain tile. */
  static boolean clear(Game g, Hex h) { return h != null && g.board.terrain(h) == Board.Terrain.CLEAR && !g.scenario.tiles.containsKey(h) && !g.board.hasRamparts(h) && !ditch(g, h); }
  /** 1a: +1 die in Close Combat or Battle Back against enemy infantry, at 3 or 4 blocks, both in clear (not momentum). */
  static boolean clearBonus(Game g, Piece a, Piece d, boolean momentum) {
    return !momentum && !moveOnly(g) && phalanx(g, a) && a.blocks >= 3 && !d.isLeader() && d.kind.foot && !d.kind.warMachine() && clear(g, a.hex) && clear(g, d.hex);
  }
  /** 1c: a phalanx that moved, other than into one of its front hexes, may not battle. */
  static boolean turned(Game g, Piece p, Hex from, Hex to, int n) {
    return phalanx(g, p) && from != null && n > 0 && !(n == 1 && front(g, p, from).contains(to)) && !(n == 2 && moveOnly(g) && twoAhead(g, p, from, to));
  }
  /** PHALANX_MOVE_ONLY (X14): of the phalanx rules only the move-and-battle rule (1c) applies, and the phalanx may Double Time. */
  static boolean moveOnly(Game g) { return g.option("PHALANX_MOVE_ONLY"); }
  /** X14: a Double Time move of two hexes straight ahead (into a front hex of one of its front hexes). */
  static boolean twoAhead(Game g, Piece p, Hex from, Hex to) {
    for (Hex f : front(g, p, from)) if (front(g, p, f).contains(to)) return true;
    return false;
  }
  /** Double Time is barred to a phalanx unless PHALANX_MOVE_ONLY. */
  static boolean noDoubleTime(Game g, Piece p) { return phalanx(g, p) && !moveOnly(g); }
  /** 1c: after moving, a phalanx battles only a unit in a front hex. */
  static boolean frontOnly(Game g, Piece p) { return phalanx(g, p) && p.moved > 0; }
  /** 1d: Battle Back at a unit not in a front hex: at most 3 dice (6: at an elephant, at most 2). */
  static int backCap(Game g, Piece ph, Piece att) {
    if (moveOnly(g) || !phalanx(g, ph) || att.isLeader() || fromFront(g, ph, att.hex)) return 99;
    return att.kind.elephant() ? 2 : 3;
  }
  /** 1e: in clear at 3 or 4 blocks, the phalanx ignores the first sword from a unit in a front hex. */
  static boolean swordShield(Game g, Piece a, Piece d) { return (!moveOnly(g) || g.option("PHALANX_SHIELD")) && phalanx(g, d) && d.blocks >= 3 && clear(g, d.hex) && fromFront(g, d, a.hex); }
  /** 6: an elephant attacking a phalanx from outside its front rolls 4 dice. */
  static boolean elephantFlank(Game g, Piece a, Piece d) { return !moveOnly(g) && a.kind.elephant() && phalanx(g, d) && !fromFront(g, d, a.hex); }

  // ------------------------------------------------------------------ elephants (X01 rules 4 and 5)

  /** 4: an elephant's Close Combat (and its opponent's) takes no account of terrain for the dice. */
  static boolean noTerrain(Game g, Piece a, Piece d) {
    return g.option("ELEPHANT_NO_TERRAIN") && ((!a.isLeader() && a.kind.elephant()) || (!d.isLeader() && d.kind.elephant()));
  }
  /** 5: elephants do not halt on entering broken ground. */
  static boolean brokenGo(Game g, Piece p) { return !p.isLeader() && p.kind.elephant() && g.option("ELEPHANT_BROKEN_GO"); }

  // ------------------------------------------------------------------ banners and turns

  /** NO_BANNER_FIRST:side=KIND: the first unit of that kind the side loses gives the enemy no banner. */
  static boolean noBanner(Game g, Piece p) {
    if (p.isLeader()) return false;
    for (String o : g.rules()) if (o.startsWith("NO_BANNER_FIRST:" + p.side + "=")) {   // KIND, or KIND|KIND: the first of any of them
      String kinds = o.substring(o.indexOf('=') + 1);
      if (Arrays.asList(kinds.split("\\|")).contains(p.kind.name()) || (kinds.startsWith("@") && kinds.substring(1).equals(p.army))) return g.scored.add("nobanner:" + p.side + ":" + kinds);   // X20: @army, the first unit of that army
    }
    return false;
  }
  /** FIRST_TURNS:side=n: that side plays its first n turns in a row before the other side's first turn. */
  static boolean againFirst(Game g, Side s) {
    if (g.sideTurns(s.other()) > 0) return false;
    for (String o : g.rules()) if (o.startsWith("FIRST_TURNS:" + s + "=")) return g.sideTurns(s) < Integer.parseInt(o.substring(o.indexOf('=') + 1));
    return false;
  }

  // ------------------------------------------------------------------ Line Command (X01 rules 2 and 3)

  /** LINE_MAX=n: Line Command orders at most n linked infantry units (0: no limit). */
  static int lineMax(Game g) {
    for (String o : g.rules()) if (o.startsWith("LINE_MAX=")) return Integer.parseInt(o.substring(9));
    String k = "LINE_MAX:" + g.active + "=";   // X07: one side only
    for (String o : g.rules()) if (o.startsWith(k)) return Integer.parseInt(o.substring(k.length()));
    return 0;
  }
  /** LINE_RALLY: the rally roll after a Line Command turn is due now (before the card is drawn). */
  static boolean lineRallyDue(Game g) {
    return g.option("LINE_RALLY") && g.epic == null && g.solo == null && g.effective == Card.LINE_COMMAND && !g.oneUnitChoice && g.lineRallied != g.turn;
  }
  /** An infantry unit that may rally: lost blocks, did not move or battle this turn, within 2 hexes of a friendly leader. */
  static boolean rallyable(Game g, Piece u, Set<Integer> done) {
    if (u.gone || u.hex == null || u.isLeader() || !u.kind.foot || u.kind.warMachine() || u.side != g.active) return false;
    if (u.blocks >= u.startBlocks || u.moved > 0 || u.battled || done.contains(u.id)) return false;
    for (Piece l : g.own(g.active)) if (l.isLeader() && l.hex != null && Board.distance(l.hex, u.hex) <= rallyReach(g, l)) return true;
    return false;
  }
  /** LINE_RALLY_LEADER:name=n: that leader rallies units up to n hexes away (X02: Hannibal and Marcellus, 3). */
  static int rallyReach(Game g, Piece l) {
    for (String o : g.rules()) if (o.startsWith("LINE_RALLY_LEADER:") && l.name != null && l.name.equals(o.substring(18, o.indexOf('=')))) return Integer.parseInt(o.substring(o.indexOf('=') + 1));
    return 2;
  }
  /** WR_LEVY:SIDE: that side's warriors are levies: no extra die or flag at full strength (X04). */
  static boolean levy(Game g, Piece p) { return p.kind == Kind.WR && !p.isLeader() && g.option("WR_LEVY:" + p.side); }
  /** CHARIOT_ROUT:SIDE: that side's chariots get no support against fire, and one forced to retreat costs each friendly
   *  unit in the hexes behind it a block (X04, the scythed chariots at Magnesia). */
  static boolean chariotRout(Game g, Piece p) { return !p.isLeader() && p.kind.chariot() && (g.option("CHARIOT_ROUT:" + p.side) || g.option("SCYTHE:" + p.side)); }   // X21: SCYTHE tramples too
  static void chariotTrample(Game g, Combat.Seq seq, Piece u) {
    if (!chariotRout(g, u) || u.hex == null) return;
    Side edge = g.retreatEdge(u, u.hex);
    if (edge == null) return;
    for (Hex h : g.board.rearNeighbours(u.hex, edge)) {
      Piece f = g.unitAt(h);
      if (f == null || f.side != u.side || f.gone) continue;
      Piece led = g.attachedLeader(f);
      g.log("log.chariotTrample", Msg.p(u), Msg.p(f));
      int lost = g.removeBlocks(f, 1, null);
      if (g.phase == Phase.OVER) return;
      if (led != null && lost > 0) Combat.leaderCheck(g, seq, led, f.gone);
    }
  }
  /** DAMP_FIRE=n: until a side has taken n turns, its units may not move and fire in the same turn (X04). */
  static boolean dampFire(Game g, Piece p) {
    for (String o : g.rules()) if (o.startsWith("DAMP_FIRE=")) return g.sideTurns(p.side) < Integer.parseInt(o.substring(10));
    return false;
  }
  /** LINE_MOVE2:SIDE=KIND: ordered by Line Command, that side's units of that kind move 2 hexes and battle (X04: the
   *  Silver Shields). */
  static boolean lineMove2(Game g, Piece p) { return !p.isLeader() && g.option("LINE_MOVE2:" + p.side + "=" + p.kind.name()); }
  /** AX_EVADE_PHALANX:SIDE: that side's auxilia may evade a phalanx's Close Combat like light infantry (X03). */
  static boolean auxEvade(Game g, Piece d, Piece a) {
    return d.kind == Kind.AX && !d.isLeader() && g.option("AX_EVADE_PHALANX:" + d.side) && phalanx(g, a) && !axHolds(g, d) && !ditch(g, d.hex);   // X25: never out of a ditch
  }
  /** AX_HOLD_FORT:SIDE (X14): that side's auxilia on a camp or palisade (rampart) hex stand and do not evade. */
  static boolean axHolds(Game g, Piece d) {
    return g.option("AX_HOLD_FORT:" + d.side) && d.hex != null && (g.board.terrain(d.hex) == Terrain.CAMP || g.board.hasRamparts(d.hex));
  }
  /** LEADER_SWORD_BOTH:name: that leader cancels a sword hit and still a flag (X02: Hannibal, Marcellus). */
  static boolean swordAndFlag(Game g, Piece l) {
    return l != null && l.name != null && g.option("LEADER_SWORD_BOTH:" + l.name);
  }
  /** SLING_SWORDS:special=KIND/KIND: that special unit firing at 2 hexes hits on swords against those kinds (X02: the
   *  Balearic slingers against Roman light infantry and auxilia). */
  static boolean slingSwords(Game g, Piece a, Piece d) {
    if (a.isLeader() || d.isLeader() || a.special == null || a.hex == null || d.hex == null || Board.distance(a.hex, d.hex) != 2) return false;
    for (String o : g.rules()) if (o.startsWith("SLING_SWORDS:") && a.specialIs(o.substring(13, o.indexOf('='))))
      if (Arrays.asList(o.substring(o.indexOf('=') + 1).split("/")).contains(d.kind.name())) return true;
    return false;
  }

  // ------------------------------------------------------------------ X02: the drawn battle and the pass turn

  /** SPARTACUS_DRAW: I Am Spartacus is not in a starting hand; played for orders a second time, the battle is a draw. */
  static void startHands(Game g) {
    heldStart(g);   // X06
    handExclude(g);   // X41
    shelterStart(g);   // X19
    if (!g.option("SPARTACUS_DRAW") || (g.hh != null && g.hh.excludedByService(g) && g.options.contains(HiddenHands.MORE))) return;   // hidden hands: the service dealt the opening hands without it
    for (Side s : Side.values()) {
      List<Card> h = g.hands.get(s);
      for (int i = 0; i < h.size(); i++) if (h.get(i) == Card.I_AM_SPARTACUS) {
        Card c = null;
        for (int t = 0; t < 200 && c == null; t++) { Card x = g.drawCard(); if (x != Card.I_AM_SPARTACUS) c = x; else g.deck.add(x); }
        if (c == null) continue;
        g.deck.add(Card.I_AM_SPARTACUS); h.set(i, c);
      }
    }
  }
  /** Called when a card's effect is known: the second I Am Spartacus ends the battle as a draw. */
  static boolean spartacusDraw(Game g) {
    if (!g.option("SPARTACUS_DRAW") || g.effective != Card.I_AM_SPARTACUS) return false;
    g.spartacusPlays++;
    if (g.spartacusPlays < 2) return false;
    g.draw = true; g.phase = Phase.OVER; g.endReason = "draw";
    g.log("log.spartacusDraw");
    return true;
  }

  /** PASS_TURNS:side=n:leader: up to n times a game, at the start of a turn, the side discards 3 cards and draws 3
   *  instead of playing a card. Not in its first turn, not straight after the enemy's pass, not in two own turns in a
   *  row, and only while that leader is on the battlefield. */
  static boolean canPass(Game g) {
    Side s = g.active;
    if (g.epic != null || g.solo != null || g.phase != Phase.CARD) return false;
    for (String o : g.rules()) if (o.startsWith("PASS_TURNS:" + s + "=")) {
      String[] w = o.substring(o.indexOf('=') + 1).split(":");
      if (w.length > 2 && w[2].equals("day")) {   // X26: =n::day:m, n times each battle day, not in its first m own turns of the day, never two own turns in a row
        int d = day(g), used = 0; for (String k : g.scored) if (k.startsWith("dayPass:" + d + ":" + s + ":")) used++;
        return used < Integer.parseInt(w[0]) && dayTurns(g, s) >= (w.length > 3 ? Integer.parseInt(w[3]) : 0) && g.hands.get(s).size() >= 3 && g.passTurn.getOrDefault(s, -9) != g.turn - 2;
      }
      if (w.length > 3 && g.sideTurns(s) < Integer.parseInt(w[3])) return false;   // X66: =n:leader:free:m, not in the side's first m turns
      if (g.passes.getOrDefault(s, 0) >= Integer.parseInt(w[0]) || (g.sideTurns(s) == 0 && !(w.length > 2 && w[2].equals("free"))) || g.hands.get(s).size() < passCards(g, s)) return false;
      int mine = g.passTurn.getOrDefault(s, -9), theirs = g.passTurn.getOrDefault(s.other(), -9);
      boolean free = w.length > 2 && w[2].equals("free");   // X77: =n:leader:free, at any turn of its own
      if (!free && (theirs == g.turn - 1 || mine == g.turn - 2)) return false;
      if (w.length > 1 && !w[1].isEmpty()) { boolean on = false; for (Piece l : g.own(s)) if (l.isLeader() && l.hex != null && l.name != null && Arrays.asList(w[1].replace('_', ' ').split("/")).contains(l.name)) on = true; if (!on) return false; }   // X72: Manilius/Scipio, either
      return true;
    }
    return false;
  }
  static final class Pass implements Game.Proc {
    int left = 3, draw = 3;
    @Override public Decision run(Game g) {
      if (left > 0) {
        Decision d = g.dec(Decision.Kind.PASS_DISCARD, g.active, "prompt.passDiscard", left);
        d.cards.addAll(new LinkedHashSet<>(g.hands.get(g.active))); d.max = left;
        return d;
      }
      for (int i = 0; i < draw; i++) g.hands.get(g.active).add(g.drawCard(g.active, draw - i));
      if (draw == 3) g.log("log.passDraws", g.active); else g.log("log.passDrawsN", g.active, draw);
      g.played = null; g.effective = null;
      g.phase = Phase.END;
      g.finishEndTurn();
      return null;
    }
    @Override public boolean accept(Game g, Action a) {
      if (a.type != Action.Type.CHOOSE_CARD || left <= 0) return false;
      Card c;
      try { c = Card.valueOf(a.arg(0)); } catch (RuntimeException e) { return false; }
      if (!g.hands.get(g.active).remove(c)) return false;
      g.discard.add(c); left--;
      g.log("log.passDiscards", g.active, c);
      return true;
    }
  }
  static void pass(Game g) {
    g.need(canPass(g), "err.notLegalNow");
    g.passes.merge(g.active, 1, Integer::sum); g.passTurn.put(g.active, g.turn);
    { int d = day(g), k = 1; while (!g.scored.add("dayPass:" + d + ":" + g.active + ":" + k)) k++; }   // X26: counted by battle day
    g.log("log.passTurn", g.active, g.passes.get(g.active));
    { Pass ps = new Pass(); ps.left = ps.draw = passCards(g, g.active); g.push(ps); }
  }

  /** 3: three dice; each colour rallies a unit of that colour, a helmet any unit, a sword two medium or heavy infantry
   *  units, a flag a unit that retreats; one block each, at most one per unit. The player picks the units. */
  static final class LineRally implements Game.Proc {
    int[] left;   // light, medium, heavy, helmet, sword (in units: 2 per sword), flag
    final Set<Integer> done = new HashSet<>();
    boolean rolled;
    @Override public Decision run(Game g) {
      if (!rolled) {
        rolled = true; g.lineRallied = g.turn;
        List<Face> f = g.rollDice(3);
        left = new int[6];
        for (Face x : f) { if (x.weight() != null) left[x.weight().ordinal()]++; else if (x == Face.LEADER) left[3]++; else if (x == Face.SWORD) left[4] += 2; else if (x == Face.FLAG) left[5]++; }
        Game.Roll r = g.showRoll(g.active, Msg.of("roll.lineRally"), f, -1);
        r.result = Msg.of("result.symbols", left[0], left[1], left[2], left[3]);
        g.log("log.lineRallyRoll", g.active, Msg.dice(f));
      }
      List<Integer> ok = new ArrayList<>();
      for (Piece u : g.units(g.active)) if (die(g, u) >= 0) ok.add(u.id);
      if (ok.isEmpty()) { finish(g); return null; }
      Decision d = g.dec(Decision.Kind.SELECT_PIECE, g.active, "prompt.lineRally", left[0], left[1], left[2], left[3], left[4], left[5]);
      d.pieces.addAll(ok); d.canDecline = true;
      return d;
    }
    /** The result this unit would use: its colour first, then a sword (medium, heavy), a helmet, a flag (if it can retreat). */
    int die(Game g, Piece u) {
      if (!rallyable(g, u, done)) return -1;
      int w = u.kind.weight.ordinal();
      if (left[w] > 0) return w;
      if (left[4] > 0 && (u.kind == Kind.MI || u.kind == Kind.HI)) return 4;
      if (left[3] > 0) return 3;
      if (left[5] > 0 && !Combat.evadeSteps(g, u, u.hex).isEmpty()) return 5;
      return -1;
    }
    @Override public boolean accept(Game g, Action a) {
      if (a.type == Action.Type.DECLINE) { g.procs.pop(); finish(g); return true; }
      if (a.type != Action.Type.SELECT_PIECE) return false;
      Piece u = g.piece(a.intArg(0));
      int k = die(g, u);
      if (k < 0) return false;
      left[k]--; done.add(u.id);
      u.blocks++;
      g.log("log.rallied", Msg.p(u), u.blocks);
      if (k == 5) g.push(new Combat.Retreat(new Combat.Seq(), u.id, u.kind.retreat));   // the flag: a normal retreat
      return true;
    }
    private void finish(Game g) { if (g.phase != Phase.OVER) g.endTurn(); }
  }

  // ------------------------------------------------------------------ X55: Liris

  /** EXTRA_ORDERS:SIDE=n (X55): besides the card's orders, that side may order n more units or lone leaders of its
   *  choice each turn (outside the card's limits, ARMIES included); not with Clash of Shields, Darken the Sky or Rally. */
  static int extraOrders(Game g, Side s) {
    String k = "EXTRA_ORDERS:" + s + "=";
    for (String o : g.rules()) if (o.startsWith(k)) return Integer.parseInt(o.substring(k.length()));
    return 0;
  }
  static boolean isExtra(Game g, Piece p) { return g.scored.contains("xo:" + g.turn() + ":" + p.id); }
  static int extrasUsed(Game g) { int n = 0; for (Piece p : g.pieces) if (!p.gone && p.side == g.active && (p.ordered || p.detached) && isExtra(g, p)) n++; return n; }
  static boolean extraLeft(Game g) { return extraOrders(g, g.active) > extrasUsed(g); }
  static boolean extraFits(Game g, Piece p) {
    Card c = g.effective;
    if (c == null || g.epic != null || !extraLeft(g) || p.hex == null) return false;
    if (c == Card.CLASH_OF_SHIELDS || c == Card.DARKEN_THE_SKY || c == Card.RALLY) return false;
    return !p.isLeader() || g.isLoneLeader(p);
  }

  /** END_EXIT:SIDE=hex:n:army (X55: Lupus' bridge): from the end of that side's n-th turn, at the end of each of its turns
   *  one unit of that army on the hex, and one leader of the army there, may leave the battlefield (no banner to the
   *  enemy; they never return). END_EXIT_LEADER:name=m: that leader only while m or fewer units of his army are on the
   *  battlefield (counted before the unit leaves). */
  static String[] endExit(Game g) {
    String k = "END_EXIT:" + g.active + "=";
    for (String o : g.rules()) if (o.startsWith(k)) { String[] w = o.substring(k.length()).split(":"); if (g.sideTurns(g.active) + 1 >= Integer.parseInt(w[1])) return w; }
    return null;
  }
  static boolean endExitDue(Game g) {
    String[] w = endExit(g);
    if (w == null || g.scored.contains("endExit:" + g.turn())) return false;
    if (!endExitOpts(g, w, false, false).isEmpty()) return true;
    g.scored.add("endExit:" + g.turn()); return false;
  }
  static List<Piece> endExitOpts(Game g, String[] w, boolean unitGone, boolean leaderGone) {
    List<Piece> l = new ArrayList<>(); Hex h = Board.parse(w[0]);
    int left = 0; for (Piece u : g.units(g.active)) if (u.hex != null && w[2].equals(u.army)) left++;
    Piece u = g.unitAt(h);
    if (!unitGone && u != null && u.side == g.active && w[2].equals(u.army)) l.add(u);
    if (!leaderGone) for (Piece q : leadersAt(g, h)) if (q.side == g.active && w[2].equals(q.army) && endExitLeaderOk(g, q, left)) l.add(q);
    return l;
  }
  static boolean endExitLeaderOk(Game g, Piece q, int left) {
    if (q.name == null) return true;
    String k = "END_EXIT_LEADER:" + q.name.replace(' ', '_') + "=";
    for (String o : g.rules()) if (o.startsWith(k)) return left <= Integer.parseInt(o.substring(k.length()));
    return true;
  }
  static final class EndExit implements Game.Proc {
    boolean unitGone, leaderGone; int before = -1;
    @Override public Decision run(Game g) {
      String[] w = endExit(g);
      if (before < 0) { before = 0; for (Piece u : g.units(g.active)) if (u.hex != null && w[2].equals(u.army)) before++; }
      List<Piece> o = opts(g, w);
      if (o.isEmpty()) { finish(g); return null; }
      Decision d = g.dec(Decision.Kind.SELECT_PIECE, g.active, "prompt.endExit", Board.parse(w[0]));
      for (Piece p : o) d.pieces.add(p.id);
      d.canDecline = true;
      return d;
    }
    List<Piece> opts(Game g, String[] w) {
      List<Piece> l = new ArrayList<>(); Hex h = Board.parse(w[0]);
      Piece u = g.unitAt(h);
      if (!unitGone && u != null && u.side == g.active && w[2].equals(u.army)) l.add(u);
      if (!leaderGone) for (Piece q : leadersAt(g, h)) if (q.side == g.active && w[2].equals(q.army) && endExitLeaderOk(g, q, before)) l.add(q);
      return l;
    }
    @Override public boolean accept(Game g, Action a) {
      if (a.type == Action.Type.DECLINE) { g.procs.pop(); finish(g); return true; }
      if (a.type != Action.Type.SELECT_PIECE) return false;
      Piece p = g.piece(a.intArg(0));
      if (p == null || !opts(g, endExit(g)).contains(p)) return false;
      if (p.isLeader()) leaderGone = true; else unitGone = true;
      g.log("log.exits", Msg.p(p));
      p.gone = true; p.hex = null;
      return true;
    }
    private void finish(Game g) { g.scored.add("endExit:" + g.turn()); if (g.phase != Phase.OVER) g.endTurn(); }
  }

  // ------------------------------------------------------------------ X58: Pompeii

  /** (X74: GENERAL_RETREAT_UPTO:SIDE, each piece retreats 1 to n hexes as the player chooses, and loses one block only if
   *  it cannot retreat at all; GENERAL_RETREAT_PLAIN:SIDE, no blocks back and no change to the banners.) */
  /** GENERAL_RETREAT:SIDE=n:m[:KIND/KIND] (X58): once a game, from its (m+1)th turn and instead of a card, every unit and
   *  lone leader of the side retreats n hexes (those kinds never), in the order the player picks, with the usual losses
   *  when blocked. Legions that make the whole retreat get their pilum back; then the player gives a block back to up to
   *  4 retreated units (not above their start). The enemy then needs a banner more. After the enemy's General Retreat
   *  the side may make its own only from its third turn after it. No card is drawn. */
  static String[] genRetreat(Game g, Side s) {
    String k = "GENERAL_RETREAT:" + s + "=";
    for (String o : g.rules()) if (o.startsWith(k)) return o.substring(k.length()).split(":");
    return null;
  }
  static int grTurn(Game g, Side s) { for (String k : g.scored) if (k.startsWith("grTurn:" + s + ":")) return Integer.parseInt(k.substring(k.lastIndexOf(':') + 1)); return -1; }
  static boolean canGenRetreat(Game g) {
    Side s = g.active; String[] w = genRetreat(g, s);
    if (w == null || g.epic != null || g.phase != Phase.CARD || !g.procs.isEmpty() || grTurn(g, s) >= 0) return false;
    if (g.sideTurns(s) < Integer.parseInt(w[1])) return false;
    int t = grTurn(g, s.other());
    return t < 0 || (g.turn - t + 1) / 2 >= 3;
  }
  static void genRetreatStart(Game g) {
    g.need(canGenRetreat(g), "err.notLegalNow");
    Side s = g.active; String[] w = genRetreat(g, s);
    g.scored.add("grTurn:" + s + ":" + g.turn); g.scored.add("nodraw:" + g.turn);
    g.played = null; g.effective = null;
    g.log("log.genRetreat", s);
    GenRetreat gr = new GenRetreat(); gr.n = Integer.parseInt(w[0]);
    List<String> ex = w.length > 2 ? Arrays.asList(w[2].split("/")) : new ArrayList<>();
    boolean stay = g.option("GENERAL_RETREAT_STAY:" + s);   // X72: the stronghold's garrison stays
    for (Piece p : g.own(s)) if (!p.gone && p.hex != null && (p.isLeader() ? g.unitAt(p.hex) == null : !ex.contains(p.kind.name())) && !(stay && (g.board.terrain(p.hex) == Terrain.CAMP || g.board.hasRamparts(p.hex)))) { gr.todo.add(p.id); gr.start.put(p.id, p.hex.toString()); }
    g.phase = Phase.COMBAT;
    g.push(gr);
  }
  /** GENERAL_RETREAT_RAISE:SIDE=k[:full] (X72): k units get a block back (not 4), with "full" only those that retreated
   *  the whole distance. GENERAL_RETREAT_STAY:SIDE: its pieces on camp or rampart hexes do not retreat. */
  static int raiseMax(Game g) {
    String k = "GENERAL_RETREAT_RAISE:" + g.active + "=";
    for (String o : g.rules()) if (o.startsWith(k)) return Integer.parseInt(o.substring(k.length()).split(":")[0]);
    return 4;
  }
  static boolean raiseFull(Game g) {
    String k = "GENERAL_RETREAT_RAISE:" + g.active + "=";
    for (String o : g.rules()) if (o.startsWith(k)) return o.endsWith(":full");
    return false;
  }
  static final class GenRetreat implements Game.Proc {
    int n, stage, rallied; final Set<Integer> todo = new LinkedHashSet<>(), raised = new HashSet<>(); final Map<Integer, String> start = new LinkedHashMap<>();
    List<Integer> left(Game g) {
      List<Integer> l = new ArrayList<>();
      for (int id : todo) { Piece p = g.piece(id); if (!p.gone && p.hex != null && (!p.isLeader() || g.unitAt(p.hex) == null)) l.add(id); }
      return l;
    }
    List<Integer> raisable(Game g) {
      List<Integer> l = new ArrayList<>();
      if (rallied >= raiseMax(g) || g.option("GENERAL_RETREAT_PLAIN:" + g.active)) return l;   // X74: no blocks back
      boolean full = raiseFull(g);
      for (int id : start.keySet()) { Piece p = g.piece(id); if (!p.isLeader() && !p.gone && p.hex != null && !raised.contains(id) && p.blocks < p.startBlocks && !(full && Board.distance(Board.parse(start.get(id)), p.hex) < n)) l.add(id); }
      return l;
    }
    @Override public Decision run(Game g) {
      if (g.phase == Phase.OVER) return null;
      if (stage == 0) {
        List<Integer> l = left(g);
        if (!l.isEmpty()) { Decision d = g.dec(Decision.Kind.SELECT_PIECE, g.active, "prompt.genRetreat", n); d.pieces.addAll(l); d.options.add("PICK_LIST"); return d; }
        stage = 1;
        for (Map.Entry<Integer, String> e : start.entrySet()) {
          Piece p = g.piece(e.getKey());
          if (!p.gone && p.hex != null && legion(g, p, "PILUM_THROW") && Board.distance(Board.parse(e.getValue()), p.hex) >= n && g.scored.remove("pilum:" + p.id)) g.log("log.pilumBack", Msg.p(p));
        }
      }
      List<Integer> r = raisable(g);
      if (!r.isEmpty()) { Decision d = g.dec(Decision.Kind.SELECT_PIECE, g.active, "prompt.genRetreatRally", raiseMax(g) - rallied); d.pieces.addAll(r); d.canDecline = true; return d; }
      finish(g); return null;
    }
    @Override public boolean accept(Game g, Action a) {
      if (stage == 1 && a.type == Action.Type.DECLINE) { finish(g); return true; }
      if (a.type != Action.Type.SELECT_PIECE) return false;
      int id = a.intArg(0);
      if (stage == 0) {
        if (!left(g).contains(id)) return false;
        todo.remove(id);
        Piece p = g.piece(id);
        boolean upTo = g.option("GENERAL_RETREAT_UPTO:" + p.side);   // X74: 1 to n hexes, as the player likes
        if (p.isLeader()) { LeaderWithdraw w = new LeaderWithdraw(id, n); w.upTo = upTo; g.push(w); } else { Combat.Retreat r = new Combat.Retreat(new Combat.Seq(), id, n); r.upTo = upTo; g.push(r); }
        return true;
      }
      if (!raisable(g).contains(id)) return false;
      Piece p = g.piece(id); p.blocks++; raised.add(id); rallied++;
      g.log("log.rallied", Msg.p(p), p.blocks);
      return true;
    }
    private void finish(Game g) {
      g.procs.remove(this);
      if (g.phase == Phase.OVER) return;
      if (!g.option("GENERAL_RETREAT_PLAIN:" + g.active) && g.bannerWin(g.active.other())) needAdjust(g, g.active.other(), "gr", 1);   // X74: no change to the banners; X72: the Romans never win on banners
      g.endTurn();
    }
  }
  /** Banners a side needs, changed by the game (X58: the General Retreat, the Single Combat). */
  static void needAdjust(Game g, Side s, String why, int d) {
    g.scored.add("needAdj:" + s + ":" + why + ":" + d);
    g.log("log.needAdjust", s, g.bannersNeeded(s));
  }
  static int needAdjusted(Game g, Side s) {
    int n = 0;
    for (String k : g.scored) if (k.startsWith("needAdj:" + s + ":")) n += Integer.parseInt(k.substring(k.lastIndexOf(':') + 1));
    return n;
  }

  /** SINGLE_COMBAT:SIDE=KIND (X58: the Gaul and the Moor): once a game, while a unit of that kind of the side is within 2
   *  hexes of an enemy light unit or cavalry and the side has made its General Retreat, either player may, instead of
   *  his turn, discard a Leadership card (drawing another at once) to call it. A ten-sided die: 1-4 the challenger wins,
   *  8-10 the other side, 5-7 nothing. The winner needs 2 banners fewer and the loser loses a card for good (one at
   *  random). The side winning: it picks 4 enemy units within 3 hexes of its champions' kind to lose a block each. The
   *  enemy winning: each of those champions loses a block and retreats 2 hexes, and the enemy picks 2 other units of the
   *  side within 2 hexes of them to lose a block and retreat 1 hex. No card is drawn at the end of the turn. */
  static String[] singleCombat(Game g) {
    for (String o : g.rules()) if (o.startsWith("SINGLE_COMBAT:")) return new String[] { o.substring(14, o.indexOf('=')), o.substring(o.indexOf('=') + 1) };
    return null;
  }
  static List<Piece> champions(Game g, String[] w) {
    List<Piece> l = new ArrayList<>();
    for (Piece u : g.units(Side.valueOf(w[0]))) if (u.hex != null && u.kind.name().equals(w[1])) l.add(u);
    return l;
  }
  static boolean canSingleCombat(Game g) {
    String[] w = singleCombat(g);
    if (w == null || g.epic != null || g.phase != Phase.CARD || !g.procs.isEmpty() || g.scored.contains("singleCombat")) return false;
    Side gs = Side.valueOf(w[0]);
    if (grTurn(g, gs) < 0) return false;
    boolean lead = false; for (Card c : g.hands.get(g.active)) if (c.group == Card.Group.LEADERSHIP || c.isHidden()) lead = true;   // (hidden hands: a face-down card may be one; the owner's view asks for one, and the card discarded shows it)
    if (!lead) return false;
    for (Piece c : champions(g, w)) for (Piece e : g.units(gs.other())) if (e.hex != null && (e.kind.weight == Weight.LIGHT || e.kind.cavalry()) && Board.distance(c.hex, e.hex) <= 2) return true;
    return false;
  }
  static void singleCombatStart(Game g) {
    g.need(canSingleCombat(g), "err.notLegalNow");
    g.scored.add("singleCombat"); g.scored.add("nodraw:" + g.turn);
    g.played = null; g.effective = null;
    g.log("log.singleCombat", g.active);
    g.phase = Phase.COMBAT;
    g.push(new SingleCombat());
  }
  static final class SingleCombat implements Game.Proc {
    int stage, picks; Side winner; final Set<Integer> hit = new HashSet<>(), champs = new HashSet<>(); final Set<String> at = new LinkedHashSet<>();
    /** Measured from where the champions stood when the die was rolled. */
    List<Integer> targets(Game g) {
      List<Integer> l = new ArrayList<>(); String[] w = singleCombat(g); Side gs = Side.valueOf(w[0]);
      boolean gallic = winner == gs;
      for (Piece u : g.units(gallic ? gs.other() : gs)) {
        if (u.hex == null || hit.contains(u.id) || (!gallic && champs.contains(u.id))) continue;
        for (String h : at) if (Board.distance(Board.parse(h), u.hex) <= (gallic ? 3 : 2)) { l.add(u.id); break; }
      }
      return l;
    }
    @Override public Decision run(Game g) {
      if (g.phase == Phase.OVER) return null;
      if (stage == 0) {
        Decision d = g.dec(Decision.Kind.PASS_DISCARD, g.active, "prompt.singleCombatCard");
        for (Card c : new LinkedHashSet<>(g.hands.get(g.active))) if (c.group == Card.Group.LEADERSHIP || c.isHidden()) d.cards.add(c);   // (hidden hands: the owner's view keeps its Leadership cards, Game.decision)
        d.max = 1; return d;
      }
      if (stage == 1) {
        stage = 2;
        int v = g.rand(10) + 1;
        String[] w = singleCombat(g); Side gs = Side.valueOf(w[0]);
        for (Piece c : champions(g, w)) { champs.add(c.id); at.add(c.hex.toString()); }
        winner = v <= 4 ? g.active : v >= 8 ? g.active.other() : null;
        g.log(winner == null ? "log.singleCombatNone" : "log.singleCombatWon", v, winner);
        if (winner == null) { finish(g); return null; }
        needAdjust(g, winner, "sc", -2);
        discard(g, winner.other());
        picks = winner == gs ? 4 : 2;
        if (winner != gs) for (Piece c : new ArrayList<>(champions(g, w))) {
          g.removeBlocks(c, 1, null);
          if (g.phase == Phase.OVER) return null;
          if (!c.gone && c.hex != null) g.push(new Combat.Retreat(new Combat.Seq(), c.id, 2));
        }
        return null;
      }
      if (picks > 0) {
        List<Integer> t = targets(g);
        if (!t.isEmpty()) { Decision d = g.dec(Decision.Kind.SELECT_PIECE, winner, "prompt.singleCombatPick", picks); d.pieces.addAll(t); return d; }
      }
      finish(g); return null;
    }
    @Override public boolean accept(Game g, Action a) {
      if (stage == 0) {
        if (a.type != Action.Type.CHOOSE_CARD) return false;
        Card c; try { c = Card.valueOf(a.arg(0)); } catch (RuntimeException e) { return false; }
        if (c.group != Card.Group.LEADERSHIP || !g.hands.get(g.active).remove(c)) return false;
        g.discard.add(c); g.hands.get(g.active).add(g.drawCard(g.active));
        g.log("log.singleCombatCard", g.active, c);
        stage = 1; return true;
      }
      if (a.type != Action.Type.SELECT_PIECE || picks <= 0) return false;
      int id = a.intArg(0);
      if (!targets(g).contains(id)) return false;
      Piece u = g.piece(id); hit.add(id); picks--;
      String[] w = singleCombat(g);
      g.removeBlocks(u, 1, null);
      if (g.phase != Phase.OVER && winner != Side.valueOf(w[0]) && !u.gone && u.hex != null) g.push(new Combat.Retreat(new Combat.Seq(), id, 1));
      return true;
    }
    private void finish(Game g) { g.procs.remove(this); if (g.phase != Phase.OVER) g.endTurn(); }
  }

  // ------------------------------------------------------------------ X13: Tunes

  /** FIRST_ROLL:SIDE: each side rolls a six-sided die (a battle die read 1 to 6) and the higher moves first; a tie goes
   *  to that side. */
  static void firstRoll(Game g) { if (!freeSides(g).isEmpty()) return; firstRoll(g, true); }   // X31: after a free set-up instead
  static void firstRoll(Game g, boolean now) {
    Side tie = null;
    for (Side s : Side.values()) if (g.option("FIRST_ROLL:" + s)) tie = s;
    if (tie == null) return;
    List<Face> f = g.rollDice(2);
    int t = f.get(0).ordinal() + 1, b = f.get(1).ordinal() + 1;
    g.active = t > b ? Side.TOP : b > t ? Side.BOTTOM : tie;
    g.log("log.firstD6", Side.TOP, t, Side.BOTTOM, b, g.active);
  }
  /** CC_DICE:special=n: that special unit rolls n dice in Close Combat and Battle Back. */
  static int ccDice(Game g, Piece a, int n) {
    if (a.isLeader() || a.special == null) return n;
    for (String o : g.rules()) if (o.startsWith("CC_DICE:") && a.specialIs(o.substring(8, o.indexOf('=')).replace('_', ' '))) return Integer.parseInt(o.substring(o.indexOf('=') + 1));
    return n;
  }

  // ------------------------------------------------------------------ X12: Deluxe Cannae

  /** FIRST_CARD:SIDE=CARD: the side's first turn must play that card (when it holds one). */
  static boolean firstCardBars(Game g, Card c) {
    Side s = g.active;
    for (String o : g.rules()) if (o.startsWith("CARD_LATE:" + s + "=")) {   // X51: the Roman Mounted Charge held back for 3 turns
      String[] w = o.substring(o.indexOf('=') + 1).split(":");
      if (c == Card.valueOf(w[0]) && g.sideTurns(s) < Integer.parseInt(w[1])) return true;
    }
    for (String o : g.rules()) if (o.startsWith("FIRST_CARD:" + s + "=")) {
      Card f = Card.valueOf(o.substring(o.indexOf('=') + 1));
      return g.sideTurns(s) == 0 && c != f && g.hands.get(s).contains(f);
    }
    return false;
  }
  /** LINE_FORWARD:SIDE: units ordered by the side's Line Command move only into a hex row nearer the enemy's edge and
   *  battle in Close Combat only into the next row toward it (ranged fire in any direction). */
  static boolean lineForward(Game g, Piece p) { return !p.isLeader() && g.cardOf(p) == Card.LINE_COMMAND && !g.oneUnit(p) && g.option("LINE_FORWARD:" + p.side); }
  static boolean forward(Piece p, Hex from, Hex to) { return (to.r - from.r) * p.side.homeStep() < 0; }
  /** AX_EVADE:SIDE=KIND/KIND: the side's auxilia may evade Close Combat by those kinds. */
  static boolean auxEvadeKinds(Game g, Piece d, Piece a) {
    if (d.kind != Kind.AX || d.isLeader() || a.isLeader()) return false;
    for (String o : g.rules()) if (o.startsWith("AX_EVADE:" + d.side + "=") && Arrays.asList(o.substring(o.indexOf('=') + 1).split("/")).contains(a.kind.name())) return true;
    return false;
  }
  /** SWORDS_FIRE:special=KIND/KIND: that special unit's fire hits on swords against those kinds (any range). */
  static boolean swordsFire(Game g, Piece a, Piece d) {
    if (a.isLeader() || d.isLeader() || a.special == null || nileShip(g, d)) return false;   // JB18: never at the ships
    for (String o : g.rules()) if (o.startsWith("SWORDS_FIRE:") && a.specialIs(o.substring(12, o.indexOf('=')).replace('_', ' ')) && (o.endsWith("=*") || Arrays.asList(o.substring(o.indexOf('=') + 1).split("/")).contains(d.kind.name()))) return true;   // X21: =* any target
    return false;
  }
  /** SWORDS_BACK:special: that special (light) unit hits on swords when it battles back. */
  static boolean swordsBack(Game g, Piece a) { return !a.isLeader() && a.special != null && g.option("SWORDS_BACK:" + a.special.replace(' ', '_')); }
  /** KIND_MOVE:SIDE=KIND=n: that side's units of that kind move n hexes. */
  static int kindMove(Game g, Piece p, int m) {
    if (p.isLeader()) return m;
    String k = "KIND_MOVE:" + p.side + "=" + p.kind.name() + "=";
    for (String o : g.rules()) if (o.startsWith(k)) return Integer.parseInt(o.substring(k.length()));
    return m;
  }
  /** EVADE_AS:SIDE=KIND=KIND2: that side's units of the first kind evade as the second. */
  static Kind evadeAs(Game g, Piece d) {
    if (d.isLeader()) return d.kind;
    String k = "EVADE_AS:" + d.side + "=" + d.kind.name() + "=";
    for (String o : g.rules()) if (o.startsWith(k)) return Kind.valueOf(o.substring(k.length()));
    return d.kind;
  }
  /** LEADER_SAFE:name: when that leader's unit is eliminated he evades without a casualty roll. */
  static boolean leaderSafe(Game g, Piece l) { return l != null && l.name != null && g.option("LEADER_SAFE:" + l.name.replace(' ', '_')); }

  /** CAV_RETREAT:SIDE: the side's cavalry retreat 3 hexes for any number of flags, and may stop after 2; they retreat and
   *  evade in any direction, each step further from where they started; a step not toward their own edge may not enter a
   *  hex next to an enemy unit. Its leaders may evade so too (up to 3 hexes). */
  static boolean cavFree(Game g, Piece u) { return u != null && !u.isLeader() && u.kind.cavalry() && g.option("CAV_RETREAT:" + u.side); }
  static List<Hex> cavSteps(Game g, Piece u, Hex h) {
    List<Hex> l = new ArrayList<>();
    Piece led = g.attachedLeader(u);
    Hex from = u.retreatFrom != null ? u.retreatFrom : h;
    List<Hex> home = g.board.rearNeighbours(h, u.side);
    for (Hex n : g.board.neighbours(h)) {
      if (Board.distance(from, n) != Board.distance(from, h) + 1) continue;
      Piece un = g.unitAt(n);
      if (!Moves.enterable(g, u, n) || (un != null && !(un.emplaced && un.side == u.side))) continue;
      Piece ld = g.leaderAt(n);
      if (ld != null && (ld.side != u.side || (led != null && ld != led))) continue;
      if (!home.contains(n) && g.adjacentEnemyUnit(n, u.side)) continue;
      l.add(n);
    }
    return l;
  }
  /** A free cavalry retreat that has made its 2 hexes may end. */
  static boolean cavMayStop(Game g, Piece u, int moved) { return cavFree(g, u) && moved >= 2; }
  /** The leader's extra evade destinations: up to 3 hexes in any direction, never next to an enemy unit. */
  static void cavLeaderDests(Game g, Piece l, Map<Hex, List<Hex>> dests) {
    if (!g.option("CAV_RETREAT:" + l.side)) return;
    Map<Hex, List<Hex>> seen = new HashMap<>(); Deque<Hex> q = new ArrayDeque<>();
    seen.put(l.hex, new ArrayList<>()); q.add(l.hex);
    while (!q.isEmpty()) {
      Hex h = q.poll(); List<Hex> path = seen.get(h);
      if (path.size() >= 3) continue;
      for (Hex n : g.board.neighbours(h)) {
        if (seen.containsKey(n) || g.board.impassable(n) || g.adjacentEnemyUnit(n, l.side)) continue;
        Piece u = g.unitAt(n), ld = g.leaderAt(n);
        if ((u != null && u.side != l.side) || (ld != null && ld != l)) continue;
        List<Hex> p2 = new ArrayList<>(path); p2.add(n);
        seen.put(n, p2); q.add(n);
        if (!dests.containsKey(n)) dests.put(n, p2);
      }
    }
  }

  /** HI_MARCH:SIDE=n: once a game, after the side's first n turns, instead of a card, every heavy infantry unit of the
   *  side with 3 or 4 blocks is ordered, moves up to 2 hexes and battles with 1 extra die. No card is played or drawn.
   *  Not in a turn of the cavalry special move. */
  static boolean canMarch(Game g) {
    Side s = g.active;
    int after = ruleN(g, "HI_MARCH:" + s, 3);
    if (after < 0 || g.epic != null || g.solo != null || g.phase != Phase.CARD || !g.procs.isEmpty() || g.sideTurns(s) < after || g.scored.contains("march:" + s) || g.scored.contains("cavMove:" + s + ":" + g.sideTurns(s))) return false;
    for (Piece u : g.units(s)) if (u.kind == Kind.HI && u.blocks >= 3) return true;
    return false;
  }
  static boolean marching(Game g, Piece p) { return !p.isLeader() && p.kind == Kind.HI && g.played == null && g.scored.contains("marchTurn:" + g.turn) && p.side == g.active; }
  static void march(Game g) {
    g.need(canMarch(g), "err.notLegalNow");
    Side s = g.active;
    g.scored.add("march:" + s); g.scored.add("marchTurn:" + g.turn); g.scored.add("nodraw:" + g.turn);
    g.log("log.march", s);
    g.played = null; g.effective = null;
    for (Piece u : g.units(s)) if (u.kind == Kind.HI && u.blocks >= 3) { u.ordered = true; u.extraDice = 1; }
    g.phase = Phase.ORDER;
    Moves.begin(g);
  }
  /** No draw at the end of this turn (the march replaces the card). */
  static boolean noDraw(Game g) { return g.scored.contains("nodraw:" + g.turn); }

  /** PUNIC_TRICK:SIDE (optional rule): once a game, at the start of the side's 3rd or later turn, two adjacent enemy foot
   *  units on the enemy's left flank are each rolled 2 dice against, hitting on their colour, helmets and swords. */
  static boolean canTrick(Game g) {
    Side s = g.active;
    if (!g.option("PUNIC_TRICK:" + s) || g.epic != null || g.phase != Phase.CARD || !g.procs.isEmpty() || g.sideTurns(s) < 2 || g.scored.contains("trick:" + s)) return false;
    for (Piece u : g.units(s.other())) if (trickTarget(g, u, null)) return true;
    return false;
  }
  static boolean trickTarget(Game g, Piece u, Piece first) {
    if (u.isLeader() || u.hex == null || u.gone || !u.kind.foot || u.emplaced || !g.board.flanks(u.hex, u.side).contains(Flank.LEFT)) return false;
    if (first != null) return u != first && g.board.adjacent(u.hex, first.hex);
    for (Hex n : g.board.neighbours(u.hex)) { Piece v = g.unitAt(n); if (v != null && v.side == u.side && trickTarget(g, v, u)) return true; }
    return false;
  }
  static void trick(Game g) {
    g.need(canTrick(g), "err.notLegalNow");
    g.scored.add("trick:" + g.active);
    g.log("log.punicTrick", g.active);
    g.push(new PunicTrick());
  }
  static final class PunicTrick implements Game.Proc {
    int first; boolean rolled;
    @Override public Decision run(Game g) {
      if (rolled) { if (g.phase != Phase.OVER) g.turnCards(); return null; }
      List<Integer> ok = new ArrayList<>();
      Piece f = first == 0 ? null : g.piece(first);
      for (Piece u : g.units(g.active.other())) if (trickTarget(g, u, f)) ok.add(u.id);
      if (ok.isEmpty() || (f != null && f.gone)) { g.turnCards(); return null; }
      Decision d = g.dec(Decision.Kind.SELECT_PIECE, g.active, first == 0 ? "prompt.trickFirst" : "prompt.trickSecond");
      d.pieces.addAll(ok);
      return d;
    }
    @Override public boolean accept(Game g, Action a) {
      if (a.type != Action.Type.SELECT_PIECE) return false;
      Piece u = g.piece(a.intArg(0));
      if (u == null || !trickTarget(g, u, first == 0 ? null : g.piece(first))) return false;
      if (first == 0) { first = u.id; return true; }
      for (Piece t : new Piece[] { g.piece(first), u }) {
        if (t.gone || g.phase == Phase.OVER) continue;
        List<Face> f = g.rollDice(2);
        int hits = 0; for (Face x : f) if (x.weight() == t.kind.weight || x == Face.LEADER || x == Face.SWORD) hits++;
        Game.Roll r = g.showRoll(g.active, Msg.of("roll.trick", Msg.p(t)), f, t.id);
        r.hits = hits; r.flags = -1;
        g.log("log.trickHits", Msg.p(t), Msg.dice(f), hits);
        if (hits > 0) { Piece l = g.attachedLeader(t); int lost = g.removeBlocks(t, hits, null); if (g.phase != Phase.OVER && l != null && lost > 0) Combat.leaderCheck(g, null, l, t.gone); }
      }
      rolled = true;
      return true;
    }
  }

  // ------------------------------------------------------------------ X11: Beneventum

  /** Unit option "emplaced" (a war machine in its position; Piece.emplaced): ordered with the friendly unit sharing its
   *  hex, for free, when the orders are done. */
  static void emplacedOrders(Game g) {
    for (Piece w : g.units(g.active)) if (w.emplaced && w.kind.warMachine() && !w.ordered) { Piece u = g.unitAt(w.hex); if (u != null && u != w && u.ordered) { w.ordered = true; w.orderCard = u.orderCard; g.log("log.machineOrdered", Msg.p(w), Msg.p(u)); } }
  }
  /** An emplaced war machine's fire: 2 dice at 1 hex, 3 at 2 or 3, 4 at its first shot at an elephant. */
  static int machineDice(Game g, Piece a, Piece d) {
    for (String o : g.rules()) if (o.startsWith("MACHINE_DICE=")) { String[] w = o.substring(13).split("/"); return Integer.parseInt(w[Board.distance(a.hex, d.hex) <= 1 ? 0 : 1]); }   // X25: 1 die next door, 2 further
    if (Board.distance(a.hex, d.hex) <= 1) return 2;
    return !d.isLeader() && d.kind.elephant() && !g.scored.contains("machineElephant:" + a.id) ? 4 : 3;
  }
  /** FIRE_OVER:hex=hex/hex/…: the war machine on hex sees over the units in those hexes (at 2 or 3 hexes). */
  static boolean fireOver(Game g, Piece p, Hex t) {
    if (!p.emplaced || p.hex == null || Board.distance(p.hex, t) < 2) return false;
    Set<Hex> over = null;
    for (String o : g.rules()) if (o.startsWith("FIRE_OVER:" + p.hex + "=")) over = hexes(o.substring(o.indexOf('=') + 1));
    if (over == null) return false;
    Set<Hex> b = Combat.losBlockers(g, p.hex, t);
    if (b == null) return true;
    if (b.isEmpty()) return false;
    for (Hex h : b) if (!over.contains(h) || g.board.terrain(h) != Board.Terrain.CLEAR) return false;   // only the friendly units there, not terrain
    return true;
  }

  // ------------------------------------------------------------------ X10: Asculum

  /** AEC:SIDE: the side's unit with special AEC, the anti-elephant chariots: moves 1 hex; battles (and battles back)
   *  only elephants, with 3 dice, and elephants roll 2 against it; never takes a flag or a sword hit and is immune to
   *  fire (only its red symbols, and helmets, hit it in Close Combat); no help from a leader. */
  static boolean aec(Game g, Piece p) { return p != null && !p.isLeader() && p.specialIs("AEC") && g.option("AEC:" + p.side); }
  /** The anti-elephant chariots may not battle this enemy (only elephants). */
  static boolean aecBars(Game g, Piece a, Piece e) { return aec(g, a) && (e == null || e.isLeader() || !e.kind.elephant()); }

  /** WETLANDS: the scenario's marshes. No marsh roll. A unit retreating or evading into one stops there (the rest of
   *  the retreat is satisfied) and loses a block (a leader nothing); a unit moving or advancing in halts and may not
   *  battle; chariots and phalanxes never enter or battle into one; dice in or out as broken ground (2). */
  static boolean wetlands(Game g) { return g.option("WETLANDS"); }
  static boolean wet(Game g, Hex h) { return h != null && wetlands(g) && g.board.terrain(h) == Board.Terrain.MARSH; }
  static boolean wetBarred(Game g, Piece p, Hex h) { return wet(g, h) && !p.isLeader() && (p.kind.chariot() || phalanx(g, p)); }
  /** Retreating or evading into the wetlands: the unit loses a block (the caller ends the retreat). */
  static void wetRetreat(Game g, Combat.Seq seq, Piece u) {
    if (u.isLeader() || u.gone) return;
    g.log("log.wetlands", Msg.p(u));
    Piece l = g.attachedLeader(u);
    int lost = g.removeBlocks(u, 1, null);
    if (g.phase != Phase.OVER && l != null && lost > 0) Combat.leaderCheck(g, seq, l, u.gone);
  }

  // ------------------------------------------------------------------ X09: Heraclea

  /** ELEPHANT_SHOCK:SIDE: the side's elephants at full strength roll 1 extra die in Close Combat and Battle Back (the
   *  first elephants the Romans ever met). */
  static boolean elephantShock(Game g, Piece a) { return !a.isLeader() && a.kind.elephant() && g.option("ELEPHANT_SHOCK:" + a.side); }

  /** ARMOUR_SWITCH:SIDE: Pyrrhus and Megacles swapped armour. When the side's first leader is eliminated a die is
   *  rolled: a sword or a helmet means it was Pyrrhus, anything else Megacles, and the other leader is then the other.
   *  Pyrrhus eliminated is worth 2 banners, and the enemy then takes a block from each of up to 3 phalanx units (never
   *  their last). Called from Game.eliminate before the banner is given. */
  static void armour(Game g, Piece l) {
    if (!l.isLeader() || !g.option("ARMOUR_SWITCH:" + l.side)) return;
    boolean pyrrhus;
    if (g.scored.add("armour:" + l.side)) {
      List<Face> f = g.rollDice(1);
      pyrrhus = f.get(0) == Face.SWORD || f.get(0) == Face.LEADER;
      Game.Roll r = g.showRoll(l.side.other(), Msg.of("roll.armour", Msg.p(l)), f, l.id);
      r.result = Msg.of(pyrrhus ? "result.armourPyrrhus" : "result.armourMegacles");
    } else {
      pyrrhus = true;
      for (String k : g.scored) if (k.startsWith("pyrrhus:")) pyrrhus = false;
    }
    if (!pyrrhus) { g.log("log.armourMegacles", Msg.p(l)); return; }
    g.scored.add("pyrrhus:" + l.id);
    g.log("log.armourPyrrhus", Msg.p(l));
    g.push(new PhalanxShaken(l.side));
  }
  static boolean isPyrrhus(Game g, Piece l) { return l.isLeader() && g.scored.contains("pyrrhus:" + l.id); }
  /** Pyrrhus down: the enemy picks up to 3 phalanx units, each losing a block (not its last). */
  static final class PhalanxShaken implements Game.Proc {
    final Side side; int left = 3; final Set<Integer> done = new HashSet<>();
    PhalanxShaken(Side s) { side = s; }
    @Override public Decision run(Game g) {
      if (left <= 0) return null;
      List<Integer> ok = new ArrayList<>();
      for (Piece u : g.units(side)) if (u.hex != null && !done.contains(u.id) && u.blocks > 1 && phalanx(g, u)) ok.add(u.id);
      if (ok.isEmpty()) return null;
      Decision d = g.dec(Decision.Kind.SELECT_PIECE, side.other(), "prompt.phalanxShaken", left);
      d.pieces.addAll(ok);
      return d;
    }
    @Override public boolean accept(Game g, Action a) {
      if (a.type != Action.Type.SELECT_PIECE || left <= 0) return false;
      Piece u = g.piece(a.intArg(0));
      if (u == null || u.side != side || u.gone || done.contains(u.id) || u.blocks <= 1 || !phalanx(g, u)) return false;
      left--; done.add(u.id);
      g.removeBlocks(u, 1, null);
      return true;
    }
  }

  /** ELEPHANT_RESERVE:SIDE[=n]: once a game, after the side's first n turns (3), before its card, its elephants not next
   *  to an enemy unit may each move up to 4 hexes, never into a hex next to an enemy unit. The card is then played as
   *  usual. CAV_MOVE:SIDE[=n] (X12, the Carthaginian cavalry special move): the same for up to 5 cavalry units, 5 hexes
   *  each, twice a game, after the first n turns (2), never in two own turns in a row nor in a turn of the African
   *  infantry's march (HI_MARCH). */
  static boolean canReserve(Game g) { return canSpecialMove(g, false); }
  static boolean canCavMove(Game g) { return canSpecialMove(g, true); }
  private static int ruleN(Game g, String key, int dflt) {
    for (String o : g.rules()) if (o.equals(key)) return dflt; else if (o.startsWith(key + "=")) return Integer.parseInt(o.substring(o.indexOf('=') + 1));
    return -1;
  }
  static boolean canSpecialMove(Game g, boolean cav) {
    Side s = g.active;
    int after = ruleN(g, (cav ? "CAV_MOVE:" : "ELEPHANT_RESERVE:") + s, cav ? 2 : 3);
    if (after < 0 || g.epic != null || g.phase != Phase.CARD || !g.procs.isEmpty() || g.sideTurns(s) < after) return false;
    if (cav) {
      int used = 0; for (String k : g.scored) if (k.startsWith("cavMove:" + s + ":")) used++;
      if (used >= 2 || g.scored.contains("cavMove:" + s + ":" + (g.sideTurns(s) - 1)) || g.scored.contains("cavMove:" + s + ":" + g.sideTurns(s))) return false;
    } else if (g.scored.contains("elephantReserve:" + s)) return false;
    for (Piece u : g.units(s)) if (reserveMay(g, u, cav)) return true;
    return false;
  }
  static boolean reserveMay(Game g, Piece u, boolean cav) {
    if (u.isLeader() || u.gone || u.hex == null || !(cav ? u.kind.cavalry() : u.kind.elephant()) || g.adjacentEnemyUnit(u.hex, u.side)) return false;
    g.reserveMover = u.id; g.reserveHexes = cav ? 5 : 4;
    try { return !Moves.destinations(g, u).isEmpty(); } finally { g.reserveMover = 0; }
  }
  static void reserve(Game g) { specialMove(g, false); }
  static void cavMove(Game g) { specialMove(g, true); }
  static void specialMove(Game g, boolean cav) {
    g.need(canSpecialMove(g, cav), "err.notLegalNow");
    g.scored.add(cav ? "cavMove:" + g.active + ":" + g.sideTurns(g.active) : "elephantReserve:" + g.active);
    g.log(cav ? "log.cavMove" : "log.elephantReserve", g.active);
    g.push(new ElephantReserve(cav));
  }
  static final class ElephantReserve implements Game.Proc {
    final Set<Integer> done = new HashSet<>();
    int mover; final boolean cav;
    ElephantReserve(boolean cav) { this.cav = cav; }
    @Override public Decision run(Game g) {
      if (mover != 0) {
        Piece u = g.piece(mover);
        g.reserveMover = mover; g.reserveHexes = cav ? 5 : 4;
        Map<Hex, Integer> to;
        try { to = Moves.destinations(g, u); } finally { g.reserveMover = 0; }
        Decision d = g.dec(Decision.Kind.PLACE_LEADER, g.active, cav ? "prompt.cavMoveTo" : "prompt.elephantReserveTo", Msg.p(u));
        d.hexes.addAll(to.keySet()); d.subject = u.id;
        return d;
      }
      List<Integer> ok = new ArrayList<>();
      if (!cav || done.size() < 5) for (Piece u : g.units(g.active)) if (!done.contains(u.id) && reserveMay(g, u, cav)) ok.add(u.id);
      if (!ok.isEmpty()) {
        Decision d = g.dec(Decision.Kind.SELECT_PIECE, g.active, cav ? "prompt.cavMove" : "prompt.elephantReserve", 5 - done.size());
        d.pieces.addAll(ok); d.canDecline = true;
        return d;
      }
      g.turnCards();
      return null;
    }
    @Override public boolean accept(Game g, Action a) {
      if (mover == 0) {
        if (a.type == Action.Type.DECLINE) { if (mustPlace(g)) return false; g.procs.pop(); g.turnCards(); return true; }
        if (a.type != Action.Type.SELECT_PIECE) return false;
        Piece u = g.piece(a.intArg(0));
        if (u == null || u.side != g.active || done.contains(u.id) || (cav && done.size() >= 5) || !reserveMay(g, u, cav)) return false;
        mover = u.id;
        return true;
      }
      if (a.type != Action.Type.SELECT_HEX) return false;
      Hex h = a.hex(0);
      if (!g.decision.hexes.contains(h)) return false;
      Piece u = g.piece(mover), l = g.attachedLeader(u);
      Hex from = u.hex; u.hex = h; if (l != null) l.hex = h;
      g.log("log.elephantReserveMove", Msg.p(u), from, h);
      done.add(mover); mover = 0;
      return true;
    }
  }

  // ------------------------------------------------------------------ X08: the Great Plains

  /** ARMY_INTEGRITY (optional): a leader helps in combat only units of his own army (army= on units and leaders; none
   *  is the main army). */
  static boolean leaderHelps(Game g, Piece l, Piece u) {
    if (l != null && u != null && !u.isLeader() && l.name != null) for (String o : g.rules()) if (o.startsWith("LEADER_KINDS:" + l.name.replace(' ', '_') + "=") && !Arrays.asList(o.substring(o.indexOf('=') + 1).split("/")).contains(u.kind.name())) return false;   // X37: King Bogus helps only horse and light troops
    if (l != null && u != null && !u.isLeader() && l.name != null) for (String o : g.rules()) if (o.startsWith("LEADER_HELPS:" + l.name.replace(' ', '_') + "=") && !Arrays.asList(o.substring(o.indexOf('=') + 1).split("/")).contains(u.kind.name())) return false;   // JB18: Mithridates helps all but the heavy infantry
    if (l == null || u == null || !g.option("ARMY_INTEGRITY")) return true;
    return Objects.equals(l.army, u.army);
  }
  /** FLAG_IGNORE:special: those units always ignore 1 flag (the Celtiberians). */
  static boolean flagIgnore(Game g, Piece d) {
    if (d.isLeader() || d.special == null || !d.specialLed(g)) return false;   // MM04, MM12: SPECIAL_NEEDS, SPECIAL_ADJ
    for (String o : g.rules()) if (o.startsWith("FLAG_IGNORE:")) {   // X18: =n, only with at least n blocks (the Spartan hoplites, 3)
      String[] w = o.substring(12).split("=");
      if (d.specialIs(w[0].replace('_', ' ')) && (w.length < 2 || d.blocks >= Integer.parseInt(w[1]))) return true;
    }
    return false;
  }
  /** BACK_DICE:special=n: those units battle back with n dice (X08's raw troops, 2). */
  static int backDice(Game g, Piece a, int n) {
    if (tiredLegion(g, a)) n = Math.max(1, n - 1);   // X34: the tired legions, 1 die fewer
    if (a.isLeader() || a.special == null) return n;
    for (String o : g.rules()) if (o.startsWith("BACK_DICE:") && a.specialIs(o.substring(10, o.indexOf('=')).replace('_', ' '))) { int v = Integer.parseInt(o.substring(o.indexOf('=') + 1)); return v < 0 ? Math.max(1, n + v) : v; }   // X10: =-1, one die fewer
    return n;
  }
  /** OUTFLANKED (optional): a unit whose six neighbours each hold an enemy unit or are next to one (not on an edge)
   *  battles back with half its dice, rounded up, at most 2, and never hits on helmets. */
  static boolean outflanked(Game g, Piece u) {
    if (!g.option("OUTFLANKED") || u.isLeader() || u.hex == null) return false;
    List<Hex> ns = g.board.neighbours(u.hex);
    if (ns.size() < 6) return false;
    if (g.option("PALM_BACK1") && g.board.terrain(u.hex) == Terrain.PALM) return false;   // X78: never outflanked in the palms
    for (String o : g.rules()) if (o.startsWith("OUTFLANK_SAFE_AT=") && hexes(o.substring(17)).contains(u.hex)) return false;   // JB18: never in the villages
    if (refuge(g, u)) return false;   // X72: a unit in refuge is never outflanked
    for (String o : g.rules()) if (o.startsWith("OUTFLANK_SAFE:") && hexes(o.substring(14)).contains(u.hex) && g.board.hasRamparts(u.hex)) return false;   // X73: the special ramparts
    for (Hex n : ns) { Piece e = g.unitAt(n); if (!((e != null && e.side != u.side) || g.adjacentEnemyUnit(n, u.side))) return false; }
    return true;
  }
  /** VICTORY_NEEDS:SIDE=special: that side wins on banners only once an enemy unit of that special is eliminated. */
  static boolean victoryNeeds(Game g, Side s) {
    String k = "VICTORY_NEEDS:" + s + "=";
    for (String o : g.rules()) if (o.startsWith(k)) {
      String sp = o.substring(k.length()).replace('_', ' ');
      for (Piece p : g.pieces) if (p.side != s && p.gone && p.blocks == 0 && !p.isLeader() && p.specialIs(sp)) return true;
      return false;
    }
    return true;
  }

  // ------------------------------------------------------------------ X07: Telamon

  /** SEIZE:SIDE=hex[:card]: a unit of that side entering the hex scores a banner (and, with "card", the first time, a
   *  Command card and a bigger hand); the banner is lost if an enemy unit enters the hex later. */
  static void seize(Game g, Piece p) {
    if (p.isLeader() || p.hex == null || g.phase == Phase.OVER) return;
    String hx = p.hex.c + "," + p.hex.r;
    for (String o : g.rules()) {
      if (!o.startsWith("SEIZE:")) continue;
      Side s = Side.valueOf(o.substring(6, o.indexOf('=')));
      String[] w = o.substring(o.indexOf('=') + 1).split(":");
      if (!w[0].equals(hx)) continue;
      String key = "seized:" + s + ":" + hx;
      boolean keep = Arrays.asList(w).contains("keep");   // X12: the banner stays when the enemy comes back
      if (s == p.side && g.scored.add(key)) {
        g.log("log.seizes", Msg.p(p), p.hex);
        g.gainBanner(s, Msg.of("banner.seize", p.hex));
        if (w.length > 1 && w[1].equals("card") && g.scored.add("seizecard:" + s) && g.phase != Phase.OVER) { g.commandGained.merge(s, 1, Integer::sum); g.hands.get(s).add(g.drawCard(s)); g.log("log.bannerCards", s, 1); }
      } else if (s != p.side && !keep && g.scored.remove(key)) {
        g.loseBanner(s, "banner.seize");
        g.log("log.seizeLost", s, p.hex);
      }
    }
  }
  /** CHARIOT_WALL:SIDE: that side's chariots move 1 hex, are hit only by red symbols in Close Combat and Battle Back,
   *  are never fired on, ignore every flag, and roll no extra die at full strength (X07, the Gallic chariots). */
  static boolean chariotWall(Game g, Piece p) { return p != null && !p.isLeader() && p.kind.chariot() && g.option("CHARIOT_WALL:" + p.side); }
  /** FREE_RETREAT: horse retreat 2 hexes a flag but may stop after the first of the two (X07). */
  static boolean mayStopRetreat(Game g, Piece u, int moved) { return u != null && !u.isLeader() && !u.kind.foot && g.option("FREE_RETREAT") && moved % 2 == 1; }
  /** NOBLE:SIDE: that side's heavy cavalry (special Noble) move 3 and roll 3 dice, not 4 (X07). */
  static boolean noble(Game g, Piece p) { return !p.isLeader() && p.kind == Kind.HC && p.specialIs("Noble"); }
  /** LEADER_TO_NEAREST: an evading leader goes straight to the nearest hex with a friendly unit (X07). */
  static List<Hex> nearestFriends(Game g, Piece l) {
    List<Hex> out = new ArrayList<>(); int best = 99;
    for (Piece u : g.units(l.side)) {
      if (u.hex == null || u.hex.equals(l.hex) || g.leaderAt(u.hex) != null) continue;
      int d = Board.distance(l.hex, u.hex);
      if (d < best) { best = d; out.clear(); }
      if (d == best) out.add(u.hex);
    }
    return out;
  }

  // ------------------------------------------------------------------ X06: Hippo Regius

  /** HELD:SIDE=n:hexes: that side's pieces that began the game on those hexes may not move in its first n turns. */
  static boolean held(Game g, Piece p) {
    if (!g.scored.contains("held:" + p.id)) return false;
    for (String o : g.rules()) if (o.startsWith("HELD:" + p.side + "=")) return g.sideTurns(p.side) < Integer.parseInt(o.substring(o.indexOf('=') + 1).split(":")[0]);
    return false;
  }
  static void heldStart(Game g) {
    for (String o : g.rules()) if (o.startsWith("HELD:")) {
      Side s = Side.valueOf(o.substring(5, o.indexOf('=')));
      Set<Hex> hs = hexes(o.substring(o.indexOf('=') + 1).split(":", 2)[1]);
      for (Piece p : g.pieces) if (p.side == s && !p.gone && p.hex != null && hs.contains(p.hex)) g.scored.add("held:" + p.id);
    }
  }
  /** NO_FLANK_ENTRY:SIDE=FLANK:n: in its first n turns that side may not enter its own flank of that name. */
  static boolean flankBarred(Game g, Piece p, Hex h) {
    if (p == null || h == null || g.phase == Phase.OVER) return false;
    String k = "NO_FLANK_ENTRY:" + p.side + "=";
    for (String o : g.rules()) if (o.startsWith(k)) {
      String[] w = o.substring(k.length()).split(":");
      return g.sideTurns(p.side) < Integer.parseInt(w[1]) && g.board.flanks(h, p.side).contains(Flank.valueOf(w[0]));
    }
    return false;
  }
  /** Retreat hexes per flag (LC_MOVE3: light cavalry 3). */
  static int retreatHexes(Game g, Piece d) {
    if (!d.isLeader() && d.kind.cavalry() && mire(g, d.hex)) return Math.max(1, retreatHexes0(g, d) - 1);   // X68: cavalry retreating out of the marsh, 1 hex a flag fewer
    return retreatHexes0(g, d);
  }
  private static int retreatHexes0(Game g, Piece d) {
    if (d.special != null && specialRetreat(g, d, -1) > 0) return specialRetreat(g, d, -1);   // X23: the Mauretanian horse
    if (g.option("CAV_RETREAT2") && d.kind.cavalry()) return 2;   // X35: all cavalry 2 hexes a flag
    if (g.option("FREE_RETREAT")) return d.kind.foot ? 1 : 2;   // X07: foot 1 a flag, horse 1 or 2 (it may stop after 1)
    for (String o : g.rules()) if (o.startsWith("KIND_RETREAT:" + d.kind.name() + "=")) return Integer.parseInt(o.substring(o.indexOf('=') + 1));   // X78: light horse 3, medium 2
    for (String o : g.rules()) if (o.startsWith("SIDE_RETREAT:" + d.side + "=")) return Math.max(d.kind.retreat, Integer.parseInt(o.substring(o.indexOf('=') + 1)));   // MM10: the Athenian confusion, 2 hexes a flag
    return d.kind == Kind.LC && g.option("LC_MOVE3") ? 3 : d.kind.retreat;
  }
  /** LI_BACK3: light infantry battling back downhill, or from palm trees, roll 3 dice whatever the terrain. */
  static boolean liBack3(Game g, Piece a, Piece d) {
    if (!g.option("LI_BACK3") || a.isLeader() || a.kind != Kind.LI || d.hex == null || a.hex == null) return false;
    return (g.hill(a.hex) && !g.hill(d.hex)) || g.board.terrain(a.hex) == Terrain.PALM;
  }
  /** UPHILL_SAVE: a hit or flag from fire up a hill is cancelled on a roll (UE: one battle die each, a sword or flag, as
   *  a 5 or 6 on a six-sided die). */
  static boolean uphill(Game g, Piece a, Piece d) { return g.option("UPHILL_SAVE") && !d.isLeader() && g.hill(d.hex) && !g.hill(a.hex); }
  static int[] uphillSave(Game g, Piece d, int hits, int flags) {
    int[] out = new int[2];
    for (int i = 0; i < hits + flags; i++) {
      List<Face> f = g.rollDice(1);
      boolean save = f.get(0) == Face.SWORD || f.get(0) == Face.FLAG;
      Game.Roll r = g.showRoll(d.side, Msg.of("roll.uphillSave", Msg.p(d)), f, d.id);
      r.result = Msg.of(save ? "result.saved" : "result.notSaved");
      if (save) out[i < hits ? 0 : 1]++;
    }
    if (out[0] + out[1] > 0) g.log("log.uphillSave", Msg.p(d), out[0], out[1]);
    return out;
  }
  /** LEADER_ESCAPE_BANNER:name=n: that leader evading off the battlefield scores his side n banners. */
  static void escapeBanner(Game g, Piece l) {
    for (String o : g.rules()) if (o.startsWith("LEADER_ESCAPE_BANNER:") && l.name != null && l.name.replace(' ', '_').equals(o.substring(21, o.indexOf('=')).replace(' ', '_')))
      for (int i = Integer.parseInt(o.substring(o.indexOf('=') + 1)); i > 0 && g.phase != Phase.OVER; i--) g.gainBanner(l.side, Msg.of("banner.escape", Msg.p(l)));
  }

  // ------------------------------------------------------------------ X05: the ambush of Litana

  /** AMBUSH_RETREAT:SIDE: that side (ambushed) retreats in any direction, ending as far from where it began as the flags
   *  say, never through a clear hex next to an enemy unit; the other side retreats or evades toward either long map edge
   *  (one of them), avoiding hexes next to the enemy when it can. */
  static boolean ambushRetreat(Game g) { return ambushed(g) != null || g.option("FREE_RETREAT") || safeEnd(g); }
  static Side ambushed(Game g) {
    for (Side s : Side.values()) if (g.option("AMBUSH_RETREAT:" + s)) return s;
    return null;
  }
  static List<Hex> ambushSteps(Game g, Piece u, Hex h) {
    List<Hex> l = new ArrayList<>();
    boolean free = g.option("FREE_RETREAT");   // X07: every unit, any direction, never next to an enemy unit
    Side amb = free || safeEnd(g) ? u.side : ambushed(g);   // X34: any direction, judged at the end
    Piece led = g.attachedLeader(u);
    Hex from = u.retreatFrom != null ? u.retreatFrom : h;
    List<Hex> cand = new ArrayList<>();
    if (u.side == amb) {
      for (Hex n : g.board.neighbours(h)) if (Board.distance(from, n) == Board.distance(from, h) + 1) cand.add(n);
    } else {
      int dir = h.r - from.r;
      if (dir <= 0) cand.addAll(g.board.rearNeighbours(h, Side.TOP));
      if (dir >= 0) cand.addAll(g.board.rearNeighbours(h, Side.BOTTOM));
    }
    for (Hex n : cand) {
      if (!Moves.enterable(g, u, n) || g.unitAt(n) != null || bridgeCut(g, h, n)) continue;
      Piece ld = g.leaderAt(n);
      if (ld != null && (ld.side != u.side || (led != null && ld != led))) continue;
      if (u.side == amb && (free || g.board.terrain(n) == Terrain.CLEAR) && g.adjacentEnemyUnit(n, u.side)) continue;
      if (!l.contains(n)) l.add(n);
    }
    if (u.side != amb) {   // away from the enemy if it can
      List<Hex> safe = new ArrayList<>();
      for (Hex n : l) if (!g.adjacentEnemyUnit(n, u.side)) safe.add(n);
      if (!safe.isEmpty()) return safe;
    }
    return l;
  }
  private static final Map<String, Set<Hex>> HEXES = new java.util.concurrent.ConcurrentHashMap<>();
  private static Set<Hex> hexes(String list) {
    return HEXES.computeIfAbsent(list, k -> { Set<Hex> s = new HashSet<>(); for (String x : k.split("/")) s.add(Board.parse(x)); return s; });
  }
  /** SAFE_ZONE:SIDE=hexes: that side may not enter, retreat into, attack into or fire into those hexes. */
  static boolean barred(Game g, Piece p, Hex h) {
    if (p == null || h == null) return false;
    String k = "SAFE_ZONE:" + p.side + "=";
    for (String o : g.rules()) if (o.startsWith(k)) return hexes(o.substring(k.length())).contains(h);
    return false;
  }
  /** BRIDGE_ENDS=a/b: the bridge is entered and attacked only from these hexes (and left only to them). */
  static boolean bridgeCut(Game g, Hex a, Hex b) {
    if (a == null || b == null) return false;
    for (String o : g.rules()) if (o.startsWith("BRIDGE_ENDS=")) {
      Set<Hex> ends = hexes(o.substring(12));
      return (g.board.terrain(b) == Terrain.BRIDGE && !ends.contains(a)) || (g.board.terrain(a) == Terrain.BRIDGE && !ends.contains(b));
    }
    return false;
  }
  /** FOREST_MOVE:SIDE: forests do not stop that side's moves. */
  static boolean forestMove(Game g, Piece p) { return g.option("FOREST_MOVE:" + p.side); }
  /** LINE_ANY2:SIDE: that side's Line Command orders any two units or leaders instead. */
  static boolean lineAny2(Game g, Side s) { return g.effective == Card.LINE_COMMAND && g.option("LINE_ANY2:" + s); }
  /** FIRST_FIGHT:special: those units roll 1 more die in their first Close Combat or Battle Back of the game. */
  static boolean firstFight(Game g, Piece a) {
    if (a.isLeader() || a.special == null || g.scored.contains("fought:" + a.id)) return false;
    for (String o : g.rules()) if (o.startsWith("FIRST_FIGHT:")) {
      String[] w = o.substring(12).split("=");   // X07: =n, only with at least n blocks
      if (a.specialIs(w[0].replace('_', ' ')) && (w.length < 2 || a.blocks >= Integer.parseInt(w[1]))) return true;
    }
    return false;
  }
  /** AMBUSH_SHOCK:SIDE=n: that side battles back with 1 die fewer during the enemy's first n turns. */
  static boolean ambushShock(Game g, Piece a) {
    if (a.isLeader() || g.active == a.side) return false;
    String k = "AMBUSH_SHOCK:" + a.side + "=";
    for (String o : g.rules()) if (o.startsWith(k)) return g.sideTurns(a.side.other()) < Integer.parseInt(o.substring(k.length()));
    return false;
  }
  /** EXIT_WIN:SIDE: that side wins once so many of its units and leaders have left by its exits that the enemy can no
   *  longer reach its banners (X05: the Romans, five of their twelve), or when the enemy has no unit left on the
   *  battlefield. Checked after every exit. */
  static void exitWin(Game g, Side s, int k) {
    g.exitCount.merge(s, k, Integer::sum);
    drawGone(g);   // X45: the last Carthaginian gone
    if (g.option("EXIT_DRAW:" + s) && g.phase != Phase.OVER) {   // X57: every piece of the side gone off the battlefield, no one has won: a draw
      boolean any = false; for (Piece p : g.pieces) if (p.side == s && !p.gone && p.hex != null) any = true;
      if (!any) { g.draw = true; g.phase = Phase.OVER; g.endReason = "draw"; g.log("log.exitDraw", s); }
    }
    for (Side w : Side.values()) if (g.option("EXIT_DRAW_SHORT:" + w) && g.phase != Phase.OVER) {   // X74: the enemy can no longer reach its banners off the side's pieces left: a draw
      int left = 0; for (Piece p : g.pieces) if (p.side == w && !p.gone && p.hex != null) left += g.leaderBanners(p);
      if (g.banners(w.other()) + left < g.bannersNeeded(w.other())) { g.draw = true; g.phase = Phase.OVER; g.endReason = "draw"; g.log("log.exitDraw", w); }
    }
    for (Side w : Side.values()) if (g.option("EXIT_WIN:" + w) && g.phase != Phase.OVER) {
      Side e = w.other();
      int left = 0; for (Piece p : g.pieces) if (p.side == w && !p.gone && p.hex != null) left += g.leaderBanners(p);   // X66: each piece at what it is worth
      if (g.banners(e) + left < g.bannersNeeded(e) || g.units(e).isEmpty()) {
        g.winner = w; g.phase = Phase.OVER; g.endReason = "objective";
        g.log("log.exitWin", w, g.exitCount.getOrDefault(w, 0));
      }
    }
  }
  /** TREE_FALL:SIDE: before the first card, the enemy rolls 7 dice at that side's units: each colour a block from a unit
   *  of that colour and each sword a block from any unit (the enemy picks), each helmet a block from a unit the side
   *  picks; flags miss. One block per unit; never a leader. */
  static boolean treeFallDue(Game g) {
    if (g.turn != 1 || g.sideTurns(Side.TOP) + g.sideTurns(Side.BOTTOM) > 0) return false;
    for (Side s : Side.values()) if (g.option("TREE_FALL:" + s) && g.scored.add("treefall")) return true;
    return false;
  }
  static final class TreeFall implements Game.Proc {
    int[] left;   // light, medium, heavy, sword, helmet
    final Set<Integer> done = new HashSet<>();
    Side hit;
    int pick = -1;
    @Override public Decision run(Game g) {
      if (left == null) {
        for (Side s : Side.values()) if (g.option("TREE_FALL:" + s)) hit = s;
        List<Face> f = g.rollDice(7);
        left = new int[5];
        for (Face x : f) { if (x.weight() != null) left[x.weight().ordinal()]++; else if (x == Face.SWORD) left[3]++; else if (x == Face.LEADER) left[4]++; }
        Game.Roll r = g.showRoll(hit.other(), Msg.of("roll.treeFall"), f, -1);
        r.result = Msg.of("result.symbols", left[0], left[1], left[2], left[4]);
        g.log("log.treeFall", hit.other(), Msg.dice(f));
      }
      for (int k = 0; k < 5; k++) {
        if (left[k] <= 0) continue;
        List<Integer> ok = new ArrayList<>();
        for (Piece u : g.units(hit)) if (fits(u, k)) ok.add(u.id);
        if (ok.isEmpty()) { left[k] = 0; continue; }
        pick = k;
        Side who = k == 4 ? hit : hit.other();
        Decision d = g.dec(Decision.Kind.SELECT_PIECE, who, "prompt.treeFall", left[0], left[1], left[2], left[3], left[4]);
        d.pieces.addAll(ok);
        return d;
      }
      if (g.phase != Phase.OVER && !g.placeFollowersNext()) g.turnCards();
      return null;
    }
    boolean fits(Piece u, int k) {
      if (u.gone || u.hex == null || u.isLeader() || done.contains(u.id) || u.blocks <= 1) return false;
      return k >= 3 || u.kind.weight.ordinal() == k;
    }
    @Override public boolean accept(Game g, Action a) {
      if (a.type != Action.Type.SELECT_PIECE || pick < 0 || left[pick] <= 0) return false;
      Piece u = g.piece(a.intArg(0));
      if (u == null || u.side != hit || !fits(u, pick)) return false;
      left[pick]--; done.add(u.id);
      g.log("log.treeFallHits", Msg.p(u));
      g.removeBlocks(u, 1, null);
      return true;
    }
  }

  // ------------------------------------------------------------------ X14 Sellasia

  /** CAV_LIMITS (X14): cavalry may not move or close-combat across a palisade (rampart) side, nor into hill or camp hexes
   *  (Battle Back is not barred). */
  static boolean cavBars(Game g, Piece p, Hex from, Hex to) {
    if (g.campNoHorse(p, to)) return true;   // JD42
    if (cavNoHill(g, p, to)) return true;   // X56
    if (p == null || p.isLeader() || !p.kind.mounted() || to == null || !g.option("CAV_LIMITS")) return false;
    Terrain t = g.board.terrain(to);
    if (t == Terrain.HILL || t == Terrain.CAMP) return true;
    return from != null && (g.board.rampartsBetween(to, from) || g.board.rampartsBetween(from, to));
  }
  /** MARCH_BACK:SIDE=n:hexes (X59): that side's units battling back from those (road) hexes during the enemy's first n
   *  turns roll 1 die fewer. */
  static boolean marchBack(Game g, Piece a) {
    if (a.isLeader() || a.hex == null || g.active == a.side) return false;
    for (String o : g.rules()) if (o.startsWith("MARCH_BACK:" + a.side + "=")) {
      String[] f = o.substring(o.indexOf('=') + 1).split(":");
      if (g.sideTurns(a.side.other()) >= Integer.parseInt(f[0])) return false;
      for (String h : f[1].split("/")) if (Board.parse(h).equals(a.hex)) return true;
    }
    return false;
  }
  /** ARMOUR_ALL:special (X77, X80): that special unit (the cataphracts, with SPECIAL_SWORD for Close Combat) also ignores
   *  one sword from missile fire and the pilum. */
  static boolean armourAll(Game g, Piece d) { return !d.isLeader() && d.special != null && d.specialOpt(g, "ARMOUR_ALL"); }
  /** TOWER_PASS (X78): units may retreat or evade through a no-horse ("nomounted:") hex but never end there; it blocks
   *  the line of sight. */
  static boolean passOnly(Game g, Hex h) { return tower(g, h) || passHex(g, h); }   // X45: nor on the oxen carts' hex
  static boolean tower(Game g, Hex h) { return h != null && g.option("TOWER_PASS") && g.scenario.noMounted.contains(h); }
  static boolean towerPass(Game g, Piece u, Hex n) { return tower(g, n) && !u.isLeader() && g.board.onBoard(n) && !g.board.impassable(n) && g.leaderAt(n) == null; }
  /** HILL_UP2 (X78): a unit (not a leader alone) moving from a non-hill hex onto a hill spends 2 hexes of its move. */
  static boolean hillUp2(Game g, Piece p, Hex from, Hex to) { return !p.isLeader() && g.option("HILL_UP2") && g.hill(to) && !g.hill(from); }
  /** PALM_BACK1 (X78): a unit battling back from palm trees rolls 1 more die, and is never outflanked there. */
  static boolean palmBack(Game g, Piece a) { return !a.isLeader() && a.hex != null && g.option("PALM_BACK1") && g.board.terrain(a.hex) == Terrain.PALM; }
  /** HILL_DOWN3:special (X75): that special mounted unit battles from a hill with 3 dice at most, as foot does. */
  static boolean hillDown3(Game g, Piece a) {
    if (a.isLeader() || a.special == null) return false;
    for (String o : g.rules()) if (o.startsWith("HILL_DOWN3:") && a.specialIs(o.substring(11).replace('_', ' '))) return true;
    return false;
  }
  /** CAV_NO_HILL (X56): cavalry may not enter, retreat, evade or close-combat into a hill hex (Battle Back is not barred). */
  static boolean cavNoHill(Game g, Piece p, Hex to) {
    return p != null && !p.isLeader() && p.kind.mounted() && to != null && g.option("CAV_NO_HILL") && g.board.terrain(to) == Terrain.HILL;
  }
  /** PALISADE_ADVANCE:SIDE (X14): that side's phalanx moving (or advancing) from a palisade hex across the side it faces
   *  tears the palisade down. */
  static void palisadeAdvance(Game g, Piece p, Hex from, Hex to) {
    if (p.isLeader() || from == null || to == null || !g.option("PALISADE_ADVANCE:" + p.side) || !phalanx(g, p) || !g.board.rampartsBetween(from, to)) return;
    g.board.removeRamparts(from);
    g.log("log.rampartTorn", Msg.p(p), from);
  }
  /** CAMP_ATTACK_MINUS:SIDE (X14): that side attacking a unit on a camp in Close Combat (not Battle Back) rolls 1 die fewer. */
  static boolean campAttackMinus(Game g, Piece a, Piece d) {
    return !a.isLeader() && d.hex != null && g.board.terrain(d.hex) == Terrain.CAMP && g.option("CAMP_ATTACK_MINUS:" + a.side);
  }

  // ------------------------------------------------------------------ X16 Herdonia

  /** LC_EVADE_ANY:SIDE (X16): that side's light cavalry may instead evade in any direction, each step further from where
   *  it began and never into a hex next to an enemy unit. */
  static List<Hex> anyEvade(Game g, Piece u, Hex h, List<Hex> base) {
    base = coastSteps(g, u, h, base);   // X44: into the coastal hexes
    if (u == null || u.isLeader() || h == null || !((u.kind == Kind.LC && g.option("LC_EVADE_ANY:" + u.side)) || anyFor(g, "ANY_EVADE", u))) return base;   // X20, X23: ANY_EVADE
    List<Hex> l = new ArrayList<>(base);
    Hex from = u.retreatFrom != null ? u.retreatFrom : h;
    if (g.option("ANY_EVADE_FLANKED") && hemmed(g, u.side, from)) return base;   // X28: not when outflanked
    Piece led = g.attachedLeader(u);
    for (Hex n : g.board.neighbours(h)) {
      if (l.contains(n) || Board.distance(from, n) != Board.distance(from, h) + 1) continue;
      if (!Moves.enterable(g, u, n) || g.unitAt(n) != null || g.adjacentEnemyUnit(n, u.side)) continue;
      Piece ld = g.leaderAt(n);
      if (ld != null && (ld.side != u.side || (led != null && ld != led))) continue;
      l.add(n);
    }
    return l;
  }

  // ------------------------------------------------------------------ X18 300 Spartans

  /** MOVE_AS_AX:SIDE=KIND: that side's units of that kind move like auxilia (2 hexes, no battle after 2). */
  static boolean movesAsAux(Game g, Piece p) { return p != null && !p.isLeader() && (g.option("MOVE_AS_AX:" + p.side + "=" + p.kind.name()) || (p.special != null && g.option("MOVE_AS_AX:" + p.special.replace(' ', '_')))); }   // MM01: or a special unit (the Immortals)
  /** SWORDS_MISS:SIDE (or SWORDS_MISS:special): that side's (or that special unit's) swords never hit in Close Combat or Battle Back. */
  static boolean swordsMiss(Game g, Piece a) { return !a.isLeader() && (g.option("SWORDS_MISS:" + a.side) || a.specialOpt(g, "SWORDS_MISS")); }
  /** NO_BROKEN:SIDE: that side's cavalry and chariots may not enter, retreat or evade onto, or close-combat into broken ground. */
  static boolean noBroken(Game g, Piece p, Hex h) {
    return p != null && !p.isLeader() && h != null && p.kind.mounted() && g.board.terrain(h) == Terrain.BROKEN && g.option("NO_BROKEN:" + p.side);
  }
  /** RAMPART_GATE: the rampart tiles are the Middle Gate wall, with their own rules in place of the rule book's. */
  static boolean gate(Game g) { return g.option("RAMPART_GATE"); }
  static boolean acrossFront(Game g, Hex from, Hex to) { return from != null && to != null && (g.board.rampartsBetween(to, from) || g.board.rampartsBetween(from, to)); }
  /** Close Combat (not Battle Back) through a wall's front at the unit on it: 1 die fewer. */
  static boolean gateMinus(Game g, Piece a, Piece d) { return gate(g) && d.hex != null && a.hex != null && g.board.rampartsBetween(d.hex, a.hex); }
  /** NO_BROKEN's side (the Persian horse and chariots) never close-combats across a wall's front, either way. */
  static boolean gateBars(Game g, Piece p, Hex from, Hex to) {
    return gate(g) && p != null && !p.isLeader() && p.kind.mounted() && g.option("NO_BROKEN:" + p.side) && acrossFront(g, from, to);
  }
  /** Fire through a wall's front at the unit on it: each hit and flag is saved on a roll. */
  static boolean gateSave(Game g, Piece a, Piece d) {
    return gate(g) && !d.isLeader() && d.hex != null && a.hex != null && Boolean.TRUE.equals(Board.distance(a.hex, d.hex) == 1 ? g.board.rampartsBetween(d.hex, a.hex) : g.board.rampartsBetween(d.hex, Combat.towards(g, d.hex, a.hex)));
  }
  /** CAMP_OPEN: the camp is unfortified: it blocks the line of sight and stops movement, and gives no other cover. */
  static boolean campOpen(Game g) { return g.option("CAMP_OPEN"); }
  /** LEADER_OFF_LOST:name: that leader evading off the battlefield counts as eliminated. */
  static boolean offLost(Game g, Piece l) { return l.name != null && g.option("LEADER_OFF_LOST:" + l.name.replace(' ', '_')); }
  /** LEADER_OFF_CARD:name: that leader evading off the battlefield costs his side a card at once, and its hand stays 1 smaller. */
  static boolean offCard(Game g, Piece l) {
    if (l.name == null || !g.option("LEADER_OFF_CARD:" + l.name.replace(' ', '_'))) return false;
    l.gone = true; l.hex = null; g.log("log.leaderOff", Msg.p(l));   // not lost: the battle goes on (losewith counts only his elimination)
    discard(g, l.side);
    return true;
  }
  /** A random card discarded from that side's hand, the hand 1 smaller from now on. */
  static void discard(Game g, Side s) {
    List<Card> h = g.hands.get(s);
    g.commandLost.merge(s, 1, Integer::sum);
    if (g.solo != null && g.epic != null) { g.solo.levelChanged(g, s, Math.max(1, g.solo.level.get(s) - 1)); g.log("log.cardFewer", s, g.commandNow(s)); return; }   // Epic CDG solo: the Max Hand Size marker, as a named leader lost
    if (s == g.active || h.isEmpty()) { g.drawsLost.merge(s, 1, Integer::sum); g.log("log.cardFewer", s, g.commandNow(s)); return; }   // in its own turn: one card fewer drawn
    Card c = h.remove(g.rand(h.size()));
    g.discard.add(c);
    g.log("log.cardLost", s, c, g.commandNow(s));
  }
  /** LEADER_STAYS:name=n: that leader may not leave the unit he is with until it is down to n blocks. */
  static boolean leaderTied(Game g, Piece l) {
    if (l.hex != null && g.option("COMMANDER_CHARIOTS")) { Piece u = g.unitAt(l.hex); if (u != null && u.side == l.side && u.kind.chariot()) return true; }   // RH: the commander never leaves his chariot
    if (l.name == null || l.hex == null) return false;
    String k = "LEADER_STAYS:" + l.name.replace(' ', '_') + "=";
    for (String o : g.rules()) if (o.startsWith(k)) { Piece u = g.unitAt(l.hex); return u != null && u.side == l.side && u.blocks > Integer.parseInt(o.substring(k.length())); }
    return false;
  }

  /** REPLACE:SIDE=n:hexes: from its second turn, before playing its card, the side may bring on up to n replacements in all,
   *  each for an eliminated unit of its own (the same kind, at full strength), onto a vacant hex of the list. */
  static String replaceRule(Game g, Side s) { for (String o : g.rules()) if (o.startsWith("REPLACE:" + s + "=")) return o; return null; }
  static int replacesLeft(Game g, Side s) {
    String o = replaceRule(g, s); if (o == null) return 0;
    int n = Integer.parseInt(o.substring(o.indexOf('=') + 1, o.indexOf(':', o.indexOf('='))));
    for (String k : g.scored) if (k.startsWith("replaced:")) { Piece p = g.piece(Integer.parseInt(k.substring(9))); if (p != null && p.side == s) n--; }
    return n;
  }
  /** ENTER:SIDE=n:hexes: from its nth turn, before playing its card, the side may bring its off-map units (reserve=Offmap)
   *  onto vacant hexes of the list (X20); shares the REPLACE steps. */
  static String enterRule(Game g, Side s) { for (String o : g.rules()) if (o.startsWith("ENTER:" + s + "=")) return o; return null; }
  static List<Hex> replaceHexes(Game g, Side s) {
    String o = replaceRule(g, s); List<Hex> l = new ArrayList<>();
    if (o == null) o = enterRule(g, s);
    if (o == null) return l;
    for (Hex h : hexes(o.substring(o.indexOf(':', o.indexOf('=')) + 1))) if (g.unitAt(h) == null && g.leaderAt(h) == null && g.board.onBoard(h) && !g.board.impassable(h)) l.add(h);
    return l;
  }
  static List<Piece> replaceable(Game g, Side s) {
    List<Piece> l = new ArrayList<>();
    if (replaceRule(g, s) != null && replacesLeft(g, s) > 0)
      for (Piece p : g.pieces) if (p.side == s && p.gone && (!p.isLeader() || g.option("REPLACE_LEADERS:" + s)) && !p.wagon && !g.scored.contains("replaced:" + p.id) && p.blocks == 0) l.add(p);   // MM01: leaders too
    String e = enterRule(g, s);
    if (e != null && g.sideTurns(s) + 1 >= Integer.parseInt(e.substring(e.indexOf('=') + 1, e.indexOf(':', e.indexOf('=')))))
      for (Piece p : g.pieces) if (p.side == s && !p.gone && p.hex == null && "Offmap".equals(p.reserve)) l.add(p);
    return l;
  }
  static boolean canReplace(Game g) {
    Side s = g.active;
    return (replaceRule(g, s) != null ? g.sideTurns(s) >= 1 : enterRule(g, s) != null) && g.epic == null && g.phase == Phase.CARD && g.procs.isEmpty() && !replaceable(g, s).isEmpty() && !replaceHexes(g, s).isEmpty();
  }
  static void replace(Game g) { g.need(canReplace(g), "err.notLegalNow"); g.push(new Replace()); }
  static final class Replace implements Game.Proc {
    int lost;
    @Override public Decision run(Game g) {
      Side s = g.active;
      if (lost != 0) {
        Decision d = g.dec(Decision.Kind.PLACE_LEADER, s, "prompt.replaceTo", Msg.p(g.piece(lost)));
        d.hexes.addAll(replaceHexes(g, s)); d.subject = lost;
        return d;
      }
      if (!replaceHexes(g, s).isEmpty()) {
        List<Piece> l = replaceable(g, s);
        if (!l.isEmpty()) {
          Decision d = g.dec(Decision.Kind.SELECT_PIECE, s, "prompt.replace", l.size());
          for (Piece p : l) d.pieces.add(p.id);
          d.canDecline = true;
          return d;
        }
      }
      g.procs.pop(); g.turnCards();
      return null;
    }
    @Override public boolean accept(Game g, Action a) {
      if (lost == 0) {
        if (a.type == Action.Type.DECLINE) { if (mustPlace(g)) return false; g.procs.pop(); g.turnCards(); return true; }
        if (a.type != Action.Type.SELECT_PIECE || !g.decision.pieces.contains(a.intArg(0))) return false;
        lost = a.intArg(0);
        return true;
      }
      if (a.type != Action.Type.SELECT_HEX || !g.decision.hexes.contains(a.hex(0))) return false;
      Piece o = g.piece(lost);
      if (!o.gone && o.hex == null) { o.hex = a.hex(0); o.turnHex = o.hex; g.log("log.enters", Msg.p(o), o.hex); lost = 0; return true; }   // X20: an off-map unit comes on
      Piece n = new Piece(g.nextPieceId(), o.side, o.kind, null, o.art, a.hex(0));
      n.blocks = o.startBlocks; n.startBlocks = o.startBlocks; n.noRanged = o.noRanged; n.bow = o.bow; n.special = o.special; n.army = o.army; n.turnHex = n.hex;
      g.pieces.add(n);
      g.scored.add("replaced:" + o.id);
      g.log("log.replaced", Msg.p(n), n.hex);
      lost = 0;
      return true;
    }
  }

  // ------------------------------------------------------------------ X19 Bibracte

  /** ELEVATION: hills have levels (1, or 2 on hill2: hexes); camps and rampart hexes count as level 1. */
  static boolean elevation(Game g) { return g.option("ELEVATION"); }
  static int level(Game g, Hex h) {
    if (h == null) return 0;
    if (g.scenario.hill2.contains(h) || campLevel2(g, h)) return 2;
    Terrain t = g.board.terrain(h);
    return t == Terrain.HILL || t == Terrain.CAMP || g.board.hasRamparts(h) ? 1 : 0;
  }
  /** Fire up to a higher level reaches at most 2 hexes. */
  static int upRange(Game g, Piece p, Hex t, int r) { return elevation(g) && level(g, t) > level(g, p.hex) ? Math.min(r, 2) : r; }

  /** WAGONS:SIDE: that side's units with special Wagon never move, are never ordered and are never fired on; SHELTER:SIDE=n:
   *  its pieces that start on or next to a wagon may not be ordered or attacked until the enemy has taken n turns. */
  static boolean wagon(Game g, Piece p) { return p != null && !p.isLeader() && p.specialIs("Wagon") && g.option("WAGONS:" + p.side); }
  static void shelterStart(Game g) {
    for (String o : g.rules()) if (o.startsWith("PINNED:")) {
      Side s = Side.valueOf(o.substring(7, o.indexOf('=')));
      Set<Hex> hs = hexes(o.substring(o.indexOf('=') + 1).split(":", 2)[1]);
      for (Piece p : g.pieces) if (p.side == s && !p.gone && p.hex != null && hs.contains(p.hex)) g.scored.add("pinned:" + p.id);
    }
    for (String o : g.rules()) if (o.startsWith("PINNED_SAFE:")) {   // X29: the Roman recruits may not be attacked either
      Side s = Side.valueOf(o.substring(12, o.indexOf('=')));
      Set<Hex> hs = hexes(o.substring(o.indexOf('=') + 1).split(":", 2)[1]);
      for (Piece p : g.pieces) if (p.side == s && !p.gone && p.hex != null && hs.contains(p.hex)) g.scored.add("pinsafe:" + p.id);
    }
    for (String o : g.rules()) if (o.startsWith("SHELTER:")) {
      Side s = Side.valueOf(o.substring(8, o.indexOf('=')));
      List<Hex> wag = new ArrayList<>();
      for (Piece p : g.pieces) if (p.side == s && !p.gone && p.hex != null && p.specialIs("Wagon")) wag.add(p.hex);
      for (Piece p : g.pieces) if (p.side == s && !p.gone && p.hex != null) for (Hex w : wag) if (w.equals(p.hex) || g.board.adjacent(w, p.hex)) { g.scored.add("shelter:" + p.id); break; }
    }
  }
  static boolean sheltered(Game g, Piece p) {
    if (p == null || !g.scored.contains("shelter:" + p.id)) return false;
    String k = "SHELTER:" + p.side + "=";
    for (String o : g.rules()) if (o.startsWith(k)) return g.sideTurns(p.side.other()) < Integer.parseInt(o.substring(k.length()));
    return false;
  }
  /** A target the enemy may not attack now (ranged: also a wagon, never fired on). */
  static boolean untouchable(Game g, Piece e, boolean ranged) { return e != null && (sheltered(g, e) || pinSafe(g, e) || (ranged && (wagon(g, e) || redOnly(g, e)))); }   // X45: no fire at the oxen carts
  /** PINNED:SIDE=n:hexes: that side's units that start on those hexes may not be ordered in its first n turns. */
  static boolean pinned(Game g, Piece p) {
    if (p.isLeader() && !g.option("PINNED_LEADERS")) return false;   // X57: PINNED_LEADERS, the leaders there too
    String k = "PINNED:" + p.side + "=";
    for (String o : g.rules()) if (o.startsWith(k)) {
      String[] w = o.substring(k.length()).split(":", 2);
      if (g.sideTurns(p.side) < Integer.parseInt(w[0]) && g.scored.contains("pinned:" + p.id)) return true;
    }
    return false;
  }
  /** FIRST_LIGHT:SIDE (X66 the night attack): in that side's first turn only its light foot and light cavalry may be
   *  ordered; no other unit and no leader. */
  static boolean firstLight(Game g, Piece p) { return g.option("FIRST_LIGHT:" + p.side) && g.sideTurns(p.side) == 0 && (p.isLeader() || p.kind.weight != Weight.LIGHT); }
  static boolean unorderable(Game g, Piece p) { return rested(g, p) || firstBarred(g, p) || secondUsed(g, p) || firstLight(g, p) || wagon(g, p) || sheltered(g, p) || pinned(g, p) || pinnedArmy(g, p) || noiseHeld(g, p) || firstOnce(g, p); }
  /** A unit with its wagon on its hex battles back with 1 more die. */
  static boolean wagonBack(Game g, Piece u) {
    if (u.isLeader() || u.hex == null || wagon(g, u)) return false;
    Piece w = g.stackedMachine(u.hex);
    return w != null && wagon(g, w);
  }

  /** PILUM_THROW:SIDE: that side's heavy and medium infantry throw their pilum (1 die) just before their first Close Combat,
   *  attacking or attacked; with Darken the Sky, a unit next to the enemy may throw it instead (2 dice). */
  static boolean pilumReady(Game g, Piece p) {
    return legion(g, p, "PILUM_THROW") && !g.scored.contains("pilum:" + p.id);
  }
  static void pilumUsed(Game g, Piece p) { g.scored.add("pilum:" + p.id); }
  static boolean pilumVolley(Game g, Piece p) { return pilumReady(g, p) && !g.oneUnit(p) && g.cardOf(p) == Card.DARKEN_THE_SKY; }

  /** WR_RUSH:SIDE: that side's warriors at 1 or 2 blocks make no momentum combat without an attached leader. */
  static boolean rushLimited(Game g, Piece a) { return !a.isLeader() && a.kind == Kind.WR && a.blocks <= 2 && g.attachedLeader(a) == null && g.option("WR_RUSH:" + a.side); }
  /** BALK:SIDE: a warrior that moved 2 or more hexes into contact and then did not battle retreats 1 hex after the combats. */
  static void balkMark(Game g, Piece p, Hex to, int n) {
    if (!p.isLeader() && p.kind == Kind.WR && n >= 2 && g.option("BALK:" + p.side) && g.adjacentEnemyUnit(to, p.side)) g.scored.add("balk:" + g.turn + ":" + p.id);
  }
  static boolean balk(Game g) {
    if (!g.option("BALK:" + g.active)) return false;
    List<Piece> l = new ArrayList<>();
    for (Piece u : g.units(g.active)) if (!u.battled && u.hex != null && g.scored.contains("balk:" + g.turn + ":" + u.id) && g.scored.add("balked:" + g.turn + ":" + u.id)) l.add(u);
    if (l.isEmpty()) return false;
    g.push(new BalkDone());
    for (Piece u : l) { g.log("log.balk", Msg.p(u)); g.push(new Combat.Retreat(new Combat.Seq(), u.id, 1)); }
    return true;
  }
  static final class BalkDone implements Game.Proc {
    @Override public Decision run(Game g) { g.procs.remove(this); Combat.finish(g); return null; }
    @Override public boolean accept(Game g, Action a) { return false; }
  }

  /** LEADER_MOVE:name=n: that leader moving alone moves up to n hexes. */
  static int leaderMove(Game g, Piece l) {
    if (l.name == null) return 0;
    String k = "LEADER_MOVE:" + l.name.replace(' ', '_') + "=";
    for (String o : g.rules()) if (o.startsWith(k)) return Integer.parseInt(o.substring(k.length()));
    return 0;
  }
  /** LEADER_OFF_ENEMY:name=n: that leader evading off the battlefield gives the enemy n banners. */
  static void offEnemy(Game g, Piece l) {
    if (l.name == null) return;
    String k = "LEADER_OFF_ENEMY:" + l.name.replace(' ', '_') + "=";
    for (String o : g.rules()) if (o.startsWith(k)) for (int i = Integer.parseInt(o.substring(k.length())); i > 0 && g.phase != Phase.OVER; i--) g.gainBanner(l.side.other(), Msg.of("banner.leaderOff", Msg.p(l)));
  }
  /** RELIEF:SIDE: a heavy or medium infantry unit ordered by a Section card may instead change places with an adjacent
   *  unordered friendly heavy or medium infantry unit that has not moved, when at least one of them is not next to the enemy. */
  static List<Hex> reliefHexes(Game g, Piece p) {
    List<Hex> l = new ArrayList<>();
    if (p.isLeader() || p.hex == null || p.moved > 0 || g.phase != Phase.MOVE || !legion(g, p, "RELIEF")) return l;
    Card c = g.cardOf(p);
    if (c == null || !c.section() || g.oneUnit(p)) return l;
    for (Hex h : g.board.neighbours(p.hex)) {
      Piece u = g.unitAt(h);
      if (u == null || u == p || u.emplaced || u.side != p.side || u.ordered || u.moved > 0 || u.moveDone || !legion(g, u, "RELIEF") || unorderable(g, u)
          || (g.allies != null && !g.allies.mine(g, u))) continue;   // four players: only with a unit of the card player's own army
      if (g.adjacentEnemyUnit(p.hex, p.side) && g.adjacentEnemyUnit(h, p.side)) continue;
      if (hedged(g, p.hex, h)) continue;   // X29: never across a hedge
      l.add(h);
    }
    return l;
  }

  // ------------------------------------------------------------------ X20 Second Capua

  /** NO_ENTER:SIDE=hexes[:adj]: that side may not enter those hexes (with :adj, nor the hexes next to them); it may still
   *  attack into them. */
  static boolean noEnter(Game g, Piece p, Hex h) {
    if (p == null || h == null) return false;
    String k = "NO_ENTER:" + p.side + "=";
    for (String o : g.rules()) if (o.startsWith(k)) {
      String[] w = o.substring(k.length()).split(":");
      Set<Hex> hs = hexes(w[0]);
      if (hs.contains(h)) return true;
      if (w.length > 1 && w[1].equals("adj")) for (Hex x : hs) if (g.board.adjacent(x, h)) return true;
    }
    return false;
  }
  /** CAV_NO_FORT:SIDE: that side's cavalry may never enter, retreat or evade onto, or close-combat into a camp or rampart hex. */
  static boolean cavNoFort(Game g, Piece p, Hex h) {
    if (worksClosed(g, p, h)) return true;   // X44: the camp-works closed to Syracusan horse and Carthaginian chariots
    return p != null && h != null && !p.isLeader() && p.kind.cavalry() && g.option("CAV_NO_FORT:" + p.side) && (g.board.terrain(h) == Terrain.CAMP || g.board.hasRamparts(h));
  }
  /** CAMP_TAKE:SIDE=n:a/b/c;d/e/f: once a game, n banners when a unit of the side is in one of a camp's hexes and no enemy unit
   *  holds either of the others. */
  static void campTake(Game g, Piece p) {
    if (p.isLeader() || p.hex == null) return;
    String k = "CAMP_TAKE:" + p.side + "=";
    for (String o : g.rules()) if (o.startsWith(k)) {
      if (g.scored.contains("campTaken:" + p.side)) return;
      String[] w = o.substring(k.length()).split(":", 2);
      for (String camp : w[1].split(";")) {
        Set<Hex> hs = hexes(camp);
        if (!hs.contains(p.hex)) continue;
        boolean held = false;
        for (Hex h : hs) { Piece u = g.unitAt(h); if (u != null && u.side != p.side) held = true; }
        if (held) continue;
        g.scored.add("campTaken:" + p.side);
        for (int i = Integer.parseInt(w[0]); i > 0 && g.phase != Phase.OVER; i--) g.gainBanner(p.side, Msg.of("banner.capture", p.hex));
        return;
      }
    }
  }
  /** REACH:SIDE=max:hexes: a banner for each infantry or cavalry unit of that side's main army (no army=) that enters a hex next
   *  to those, at most max. */
  static void reach(Game g, Piece p) {
    if (p.isLeader() || p.hex == null || p.army != null || p.kind.elephant() || p.kind.chariot() || p.kind.warMachine()) return;
    String k = "REACH:" + p.side + "=";
    for (String o : g.rules()) if (o.startsWith(k)) {
      String[] w = o.substring(k.length()).split(":", 2);
      boolean near = false; for (Hex x : hexes(w[1])) if (g.board.adjacent(x, p.hex)) near = true;
      if (!near || g.scored.contains("reached:" + p.id)) return;
      int n = 0; for (String s : g.scored) if (s.startsWith("reached:")) n++;
      if (n >= Integer.parseInt(w[0])) return;
      g.scored.add("reached:" + p.id);
      g.gainBanner(p.side, Msg.of("banner.capture", p.hex));
    }
  }
  // ------------------------------------------------------------------ X21 Chaeronea

  /** HILL_ONLY:special: every hill is impassable except to units of that special (the Men of Chaeronea), and a unit of it
   *  on a hill may not be close-combated (it may be fired at and battled back at). */
  static boolean hillOnly(Game g) { for (String o : g.rules()) if (o.startsWith("HILL_ONLY:")) return true; return false; }
  static boolean hillBarred(Game g, Piece p, Hex h) {
    if (h == null || g.board.terrain(h) != Terrain.HILL) return false;
    for (String o : g.rules()) if (o.startsWith("HILL_ONLY:")) return p == null || p.isLeader() || !p.specialIs(o.substring(10).replace('_', ' '));
    return false;
  }
  static boolean hillSafe(Game g, Piece d) { return d != null && !d.isLeader() && d.hex != null && hillOnly(g) && g.board.terrain(d.hex) == Terrain.HILL; }
  /** DITCH_AT:hexes: ditch hexes (drawn as river tiles): entering one stops a unit or leader; a unit in one close-combats
   *  with one die fewer (2 at least) but battles back as usual; no other effect. */
  static boolean ditch(Game g, Hex h) {
    if (h == null) return false;
    if (ditchAt(g, h)) return true;
    for (String o : g.rules()) if (o.startsWith("DITCH_LOW:") && hexes(o.substring(10)).contains(h)) return true;
    return false;
  }
  /** A DITCH_AT ditch (X21: it stops movement; one die fewer out of it). */
  static boolean ditchAt(Game g, Hex h) {
    if (h != null) for (String o : g.rules()) if (o.startsWith("DITCH_AT:") && hexes(o.substring(9)).contains(h)) return true;
    return false;
  }
  /** SCYTHE:SIDE: that side's chariots are scythed chariots: never evade; never enter broken ground or a ditch; one forced
   *  to retreat costs each friendly unit in the hexes behind it a block; a blocked retreat costs it 1 block at most. */
  static boolean scythe(Game g, Piece p) { return p != null && !p.isLeader() && p.kind.chariot() && g.option("SCYTHE:" + p.side); }
  static boolean scytheBarred(Game g, Piece p, Hex h) { return scythe(g, p) && h != null && (g.board.terrain(h) == Terrain.BROKEN || ditch(g, h)); }
  /** PALISADE:SIDE: the rampart tiles are palisades against that side: its horse and chariots never enter them and
   *  close-combat a palisade hex only through a side that is not its front; its foot close-combats through the front with
   *  one die fewer (2 at least). A palisade gives no other cover. */
  static boolean palisade(Game g, Side s) { return g.option("PALISADE:" + s); }
  static boolean palisadeBarred(Game g, Piece p, Hex h) { return p != null && !p.isLeader() && p.kind.mounted() && palisade(g, p.side) && h != null && g.board.hasRamparts(h); }
  static boolean palisadeFrontBars(Game g, Piece p, Hex from, Hex to) { return p != null && !p.isLeader() && p.kind.mounted() && palisade(g, p.side) && to != null && g.board.hasRamparts(to) && Boolean.TRUE.equals(g.board.rampartsBetween(to, from)); }
  static boolean palisadeMinus(Game g, Piece a, Piece d) { return !a.isLeader() && a.kind.foot && palisade(g, a.side) && d.hex != null && g.board.hasRamparts(d.hex) && Boolean.TRUE.equals(g.board.rampartsBetween(d.hex, a.hex)); }
  /** VET_INIT:SIDE=n: up to n of that side's heavy infantry a turn, ordered by a Line Command or Order Heavy Troops card
   *  (=n:SEC: or a Section card), may move 2 hexes and still battle. */
  static boolean vetInit(Game g, Piece p) {
    if (p.isLeader() || p.kind != Kind.HI || g.oneUnit(p)) return false;
    Card c = g.cardOf(p);
    for (String o : g.rules()) if (o.startsWith("VET_INIT:" + p.side + "=")) {
      String[] w = o.substring(o.indexOf('=') + 1).split(":");   // X37: =n:OH, by Order Heavy Troops only; X76: =n:SEC, by a Section card too
      boolean sec = w.length > 1 && w[1].equals("SEC");
      if (c != Card.LINE_COMMAND && c != Card.ORDER_HEAVY && !(sec && c != null && c.section())) return false;
      if (w.length > 1 && w[1].equals("OH") && c != Card.ORDER_HEAVY) return false;
      if (w.length > 1 && w[1].equals("ELITE") && !p.specialIs("Elite")) return false;   // JB21: the elite heavy infantry only
      int n = 0; for (Piece q : g.pieces) if (q != p && q.side == p.side && !q.isLeader() && q.kind == Kind.HI && q.ordered && q.moved >= 2 && !q.noBattle) n++;   // X63: a legion's 2-hex march (no battle) is not a veteran's move
      return n < Integer.parseInt(w[0]);
    }
    return false;
  }
  /** LINE_MARCH:SIDE=KIND/KIND[:leader]: ordered by a Line Command, those units may move 2 hexes and battle (no extra
   *  die); with ":leader" only those that began the turn on or next to a leader of their side (X31 optional). */
  static boolean lineMarch(Game g, Piece p) {
    if (p.isLeader() || g.oneUnit(p) || g.cardOf(p) != Card.LINE_COMMAND) return false;
    for (String o : g.rules()) if (o.startsWith("LINE_MARCH:" + p.side + "=")) {
      String[] w = o.substring(o.indexOf('=') + 1).split(":");
      if (!Arrays.asList(w[0].split("/")).contains(p.kind.name())) continue;
      if (w.length < 2) return true;
      Hex st = p.turnHex != null ? p.turnHex : p.hex;
      for (Piece l : g.own(p.side)) if (l.isLeader() && l.hex != null && st != null && (l.hex.equals(st) || g.board.adjacent(l.hex, st))) return true;
    }
    return false;
  }
  /** LEADER_OWN:SIDE=name/name: that side's leaders help only the unit they are with, except those named (X21: Sulla and
   *  Archelaus help from next door too). */
  static boolean leaderOwnOnly(Game g, Piece l) {
    for (String o : g.rules()) if (o.startsWith("LEADER_OWN:" + l.side + "=")) return l.name == null || !Arrays.asList(o.substring(o.indexOf('=') + 1).split("/")).contains(l.name);
    return false;
  }
  /** A ditch hex next to h (X21: a turned phalanx may still battle into it). */
  static boolean ditchBeside(Game g, Hex h) { if (h != null) for (Hex n : g.board.neighbours(h)) if (ditch(g, n)) return true; return false; }
  /** PILUM_THROW:SIDE=KIND/KIND and RELIEF:SIDE=KIND/KIND: only those kinds are legionaries (X21: the heavy infantry). */
  static boolean legion(Game g, Piece p, String key) {
    if (p == null || p.isLeader()) return false;
    for (String o : g.rules()) {
      if (o.equals(key + ":" + p.side)) return p.kind == Kind.HI || p.kind == Kind.MI;
      if (o.startsWith(key + ":" + p.side + "=")) return Arrays.asList(o.substring(o.indexOf('=') + 1).split("/")).contains(p.kind.name());
    }
    return false;
  }
  // ------------------------------------------------------------------ X22 Deluxe Zama

  /** BANNER_HALF:SIDE=KIND/KIND: of that side's units lost, only those kinds (and leaders) give a full banner; any other
   *  unit gives half a banner, two halves making one. BANNER_NONE:SIDE=KIND/KIND: those give none. Returns 2 for a full
   *  banner, 1 for half, 0 for none. */
  static int bannerWorth(Game g, Piece p) {
    if (p.isLeader()) return 2;
    for (String o : g.rules()) if (o.startsWith("BANNER_NONE:" + p.side + "=")) for (String k : o.substring(o.indexOf('=') + 1).split("/")) if (k.equals(p.kind.name()) || p.specialIs(k.replace('_', ' '))) return 0;   // RL01: or a special unit
    for (String o : g.rules()) if (o.startsWith("BANNER_HALF:" + p.side + "=")) return Arrays.asList(o.substring(o.indexOf('=') + 1).split("/")).contains(p.kind.name()) ? 2 : 1;
    return 2;
  }
  /** Half a banner to side s: the second half scores it. */
  static void halfBanner(Game g, Side s, Piece p) {
    if (g.scored.remove("half:" + s)) { g.log("log.halfBannerMade", Msg.p(p)); g.gainBanner(s, Msg.of("banner.piece", Msg.p(p))); }
    else { g.scored.add("half:" + s); g.log("log.halfBanner", s, Msg.p(p)); }
  }
  /** NOISE_ATTACK:SIDE: before that side's first turn each of its elephants rolls a die: a flag retreats it 1 hex, a blue
   *  symbol 2, a red symbol costs it a block, a helmet keeps it from being ordered in that first turn. */
  static boolean noiseDue(Game g) {
    return g.option("NOISE_ATTACK:" + g.active) && g.sideTurns(g.active) == 0 && g.scored.add("noise:" + g.active);
  }
  static boolean noiseHeld(Game g, Piece p) { return !p.isLeader() && g.sideTurns(p.side) == 0 && g.scored.contains("noiseheld:" + p.id); }
  static final class NoiseAttack implements Game.Proc {
    List<Integer> els; int i;
    @Override public Decision run(Game g) {
      if (els == null) { els = new ArrayList<>(); for (Piece u : g.units(g.active)) if (u.kind.elephant() && u.hex != null) els.add(u.id); g.log("log.noiseAttack", g.active.other()); }
      while (i < els.size()) {
        Piece e = g.piece(els.get(i++));
        if (e.gone || e.hex == null) continue;
        List<Face> f = g.rollDice(1);
        Game.Roll r = g.showRoll(g.active.other(), Msg.of("roll.noise", Msg.p(e)), f, -1);
        Face x = f.get(0);
        g.log("log.noiseRoll", Msg.p(e), Msg.dice(f));
        if (x == Face.FLAG || x.weight() == Weight.MEDIUM) {
          int n = x == Face.FLAG ? 1 : 2;
          r.result = Msg.of("result.hits", 0, n);
          Combat.Seq seq = new Combat.Seq();
          g.push(new Combat.ElephantRetreat(seq, e.id, e.id, n)); g.push(new Combat.Rampage(e.id, g.active.other()));
          return null;
        }
        if (x.weight() == Weight.HEAVY) { r.result = Msg.of("result.hits", 1, 0); Piece l = g.attachedLeader(e); int lost = g.removeBlocks(e, 1, null); if (g.phase == Phase.OVER) return null; if (l != null && lost > 0) Combat.leaderCheck(g, new Combat.Seq(), l, e.gone); }
        else if (x == Face.LEADER) { r.result = Msg.of("result.noiseHeld"); g.scored.add("noiseheld:" + e.id); g.log("log.noiseHeld", Msg.p(e)); }
        else r.result = Msg.of("result.none");
      }
      if (g.phase != Phase.OVER && !g.placeFollowersNext()) g.turnCards();
      return null;
    }
    @Override public boolean accept(Game g, Action a) { return false; }
  }
  /** ELEPHANT_FIRST_LI:SIDE: in that side's first turn its elephants close-combat only light infantry (momentum combat
   *  aside). */
  static boolean elephantFirstBars(Game g, Piece a, Piece d) {
    return d != null && !a.isLeader() && a.kind.elephant() && g.option("ELEPHANT_FIRST_LI:" + a.side) && g.sideTurns(a.side) == 0 && (d.isLeader() || d.kind != Kind.LI);
  }
  /** EL_WEAK:SIDE: that side's elephants at 1 block roll one die fewer in Close Combat and Battle Back. AX_RAW:SIDE: that
   *  side's auxilia at 1 or 2 blocks roll 2 dice. */
  static boolean elWeak(Game g, Piece a) { return !a.isLeader() && a.kind.elephant() && a.blocks == 1 && g.option("EL_WEAK:" + a.side); }
  static boolean axRaw(Game g, Piece a) { return !a.isLeader() && a.kind == Kind.AX && a.blocks <= 2 && g.option("AX_RAW:" + a.side); }
  /** WR_NO_CHARGE:SIDE: that side's warriors move 1 hex to battle; Double Time moves them 2 (not 3), and they must battle. */
  static boolean wrNoCharge(Game g, Piece p) { return !p.isLeader() && p.kind == Kind.WR && g.option("WR_NO_CHARGE:" + p.side); }
  /** INFIGHT:SIDE: a warrior of that side whose retreat is blocked by two friendly units costs one of them a block (the
   *  enemy picks). */
  static List<Integer> infighters(Game g, Piece u) {
    List<Integer> l = new ArrayList<>();
    if (u.isLeader() || u.kind != Kind.WR || u.hex == null || !g.option("INFIGHT:" + u.side)) return l;
    Side edge = g.retreatEdge(u, u.hex);
    if (edge == null) return l;
    for (Hex h : g.board.rearNeighbours(u.hex, edge)) { Piece f = g.unitAt(h); if (f == null || f.side != u.side) return new ArrayList<>(); l.add(f.id); }
    return l.size() == 2 ? l : new ArrayList<>();
  }
  static final class Infight implements Game.Proc {
    final List<Integer> ids; boolean done;
    Infight(List<Integer> ids) { this.ids = ids; }
    @Override public Decision run(Game g) {
      if (done) return null;
      Piece a = g.piece(ids.get(0));
      Decision d = g.dec(Decision.Kind.SELECT_PIECE, a.side.other(), "prompt.infight");
      for (int id : ids) if (!g.piece(id).gone) d.pieces.add(id);
      if (d.pieces.isEmpty()) return null;
      return d;
    }
    @Override public boolean accept(Game g, Action a) {
      if (a.type != Action.Type.SELECT_PIECE || !g.decision.pieces.contains(a.intArg(0))) return false;
      Piece f = g.piece(a.intArg(0)); done = true;
      g.log("log.infight", Msg.p(f));
      Piece l = g.attachedLeader(f);
      int lost = g.removeBlocks(f, 1, null);
      if (g.phase != Phase.OVER && l != null && lost > 0) Combat.leaderCheck(g, new Combat.Seq(), l, f.gone);
      return true;
    }
  }
  /** PAUSE:SIDE=leader=n: once a game, instead of its turn, the side regroups: each of its medium and heavy infantry units
   *  not next to the enemy and within n hexes of that leader gets a block back. Not with the leader gone or next to an
   *  enemy unit. */
  static String pauseRule(Game g, Side s) { for (String o : g.rules()) if (o.startsWith("PAUSE:" + s + "=")) return o; return null; }
  static Piece pauseLeader(Game g, Side s) {
    String o = pauseRule(g, s); if (o == null) return null;
    String name = o.substring(o.indexOf('=') + 1, o.lastIndexOf('=')).replace('_', ' ');
    for (Piece l : g.own(s)) if (l.isLeader() && !l.gone && l.hex != null && name.equals(l.name)) return l;
    return null;
  }
  static boolean canPause(Game g) {
    Side s = g.active;
    if (g.epic != null || g.solo != null || g.phase != Phase.CARD || !g.procs.isEmpty() || g.scored.contains("paused:" + s)) return false;
    Piece l = pauseLeader(g, s);
    return l != null && !g.adjacentEnemyUnit(l.hex, s);
  }
  /** Blocks a pause would give back now. */
  static int pauseGain(Game g) {
    Side s = g.active; String o = pauseRule(g, s); Piece l = pauseLeader(g, s);
    if (o == null || l == null) return 0;
    int reach = Integer.parseInt(o.substring(o.lastIndexOf('=') + 1)), n = 0;
    for (Piece u : g.units(s)) if ((u.kind == Kind.MI || u.kind == Kind.HI) && u.blocks < u.startBlocks && !g.adjacentEnemyUnit(u.hex, s) && Board.distance(u.hex, l.hex) <= reach) n++;
    return n;
  }
  static void pause(Game g) {
    g.need(canPause(g), "err.notLegalNow");
    Side s = g.active; String o = pauseRule(g, s); Piece l = pauseLeader(g, s);
    int reach = Integer.parseInt(o.substring(o.lastIndexOf('=') + 1));
    g.scored.add("paused:" + s);
    g.log("log.pause", s, Msg.p(l));
    for (Piece u : g.units(s)) if ((u.kind == Kind.MI || u.kind == Kind.HI) && u.hex != null && u.blocks < u.startBlocks && !g.adjacentEnemyUnit(u.hex, s) && Board.distance(u.hex, l.hex) <= reach) { u.blocks++; g.log("log.reformed", Msg.p(u), u.blocks); }
    g.played = null; g.effective = null;
    g.phase = Phase.END;
    g.finishEndTurn();
  }

  // ------------------------------------------------------------------ X23 Lauron (and X20's free retreats and evasions)

  /** KEY:SIDE (every unit of the side), KEY:SIDE=@army (that army's units and leaders), or KEY:SIDE=KIND/KIND (LEADER for
   *  leaders). */
  static boolean anyFor(Game g, String key, Piece p) {
    if (p == null) return false;
    for (String o : g.rules()) {
      if (o.equals(key + ":" + p.side)) return true;
      if (!o.startsWith(key + ":" + p.side + "=")) continue;
      String v = o.substring(o.indexOf('=') + 1);
      if (v.startsWith("@")) { if (v.substring(1).equals(p.army)) return true; continue; }
      if (Arrays.asList(v.split("/")).contains(p.isLeader() ? "LEADER" : p.kind.name())) return true;
    }
    return false;
  }
  /** ANY_RETREAT: a retreat may instead step any way that takes the unit a hex further from where it began, never into a
   *  hex next to an enemy unit. */
  static List<Hex> anyRetreat(Game g, Piece u, Hex h, List<Hex> base) {
    base = coastSteps(g, u, h, base);   // X44: into the coastal hexes
    if (u == null || u.isLeader() || h == null || !anyFor(g, "ANY_RETREAT", u)) return base;
    List<Hex> l = new ArrayList<>(base);
    Hex from = u.retreatFrom != null ? u.retreatFrom : h;
    Piece led = g.attachedLeader(u);
    for (Hex n : g.board.neighbours(h)) {
      if (l.contains(n) || Board.distance(from, n) != Board.distance(from, h) + 1) continue;
      if (!Moves.enterable(g, u, n) || g.unitAt(n) != null || g.adjacentEnemyUnit(n, u.side)) continue;
      Piece ld = g.leaderAt(n);
      if (ld != null && (ld.side != u.side || (led != null && ld != led))) continue;
      l.add(n);
    }
    return l;
  }
  /** ANY_EVADE for a leader: 1 to 3 hexes any way, never into or through a hex next to an enemy unit. */
  static void anyLeaderDests(Game g, Piece l, Map<Hex, List<Hex>> dests) {
    if (l.hex == null || !anyFor(g, "ANY_EVADE", l)) return;
    if (g.option("ANY_EVADE_FLANKED") && hemmed(g, l.side, l.hex)) return;   // X28: not when outflanked
    Map<Hex, List<Hex>> seen = new HashMap<>(); seen.put(l.hex, new ArrayList<>());
    Deque<Hex> q = new ArrayDeque<>(); q.add(l.hex);
    while (!q.isEmpty()) {
      Hex h = q.poll(); List<Hex> path = seen.get(h);
      if (path.size() >= 3) continue;
      for (Hex n : g.board.neighbours(h)) {
        if (seen.containsKey(n) || !Moves.enterable(g, l, n) || g.adjacentEnemyUnit(n, l.side)) continue;
        Piece u = g.unitAt(n), ld = g.leaderAt(n);
        if ((u != null && u.side != l.side) || (ld != null && ld != l)) continue;
        List<Hex> p = new ArrayList<>(path); p.add(n); seen.put(n, p);
        dests.putIfAbsent(n, p);
        if (u == null) q.add(n);
      }
    }
  }
  /** AMBUSH_FIRST:SIDE=@army: in that side's first turn its units of that army close-combat with 1 more die, and the
   *  enemy units they attack lose their pilum without throwing it. */
  static boolean ambushFirst(Game g, Piece a) {
    if (a.isLeader() || a.army == null || g.sideTurns(a.side) != 0 || a.side != g.active) return false;
    return g.option("AMBUSH_FIRST:" + a.side + "=@" + a.army);
  }
  static boolean ambushStrips(Game g, Piece a, Piece d) { return ambushFirst(g, a) && pilumReady(g, d); }
  /** LINE_VET:SIDE=KIND/KIND: ordered by a Line Command, those units may move 2 hexes and battle, with 1 more die. */
  static boolean lineVet(Game g, Piece p) {
    if (p.isLeader() || g.oneUnit(p) || !p.ordered) return false;
    Card c = g.cardOf(p);   // X29: HEAVY_VET, by a Line Command or an Order Heavy Troops card
    for (String o : g.rules()) if ((c == Card.LINE_COMMAND && o.startsWith("LINE_VET:" + p.side + "=") || (c == Card.LINE_COMMAND || c == Card.ORDER_HEAVY) && o.startsWith("HEAVY_VET:" + p.side + "=")) && Arrays.asList(o.substring(o.indexOf('=') + 1).split("/")).contains(p.kind.name())) return true;
    return false;
  }
  /** SPECIAL_RETREAT:special=n: that special unit retreats n hexes a flag. */
  static int specialRetreat(Game g, Piece d, int n) {
    if (d.isLeader() || d.special == null) return n;
    for (String o : g.rules()) if (o.startsWith("SPECIAL_RETREAT:") && d.specialIs(o.substring(16, o.indexOf('=')).replace('_', ' '))) return Integer.parseInt(o.substring(o.indexOf('=') + 1));
    return n;
  }

  // ------------------------------------------------------------------ X24 Lutetia

  /** LIGHT_ONLY:hexes: only light foot (light infantry, bow and sling) and leaders may enter, evade or retreat into those
   *  hexes (X24: the swamps, played as broken ground drawn as marsh). */
  static boolean lightOnly(Game g, Piece p, Hex h) {
    if (p == null || p.isLeader() || h == null || p.kind == Kind.LI || p.kind == Kind.LB || p.kind == Kind.LS) return false;
    for (String o : g.rules()) if (o.startsWith("LIGHT_ONLY:") && hexes(o.substring(11)).contains(h)) return true;
    return false;
  }

  // ------------------------------------------------------------------ X25 Mantinea

  /** DITCH_LOW:hexes: a ditch with no movement effect: a unit in it close-combats and battles back with one die fewer,
   *  unless its opponent is in the ditch too. (DITCH_AT's ditches stop movement instead.) */
  static boolean ditchLow(Game g, Piece a, Piece d) {
    if (a.isLeader() || a.hex == null || d.hex == null) return false;
    for (String o : g.rules()) if (o.startsWith("DITCH_LOW:")) { Set<Hex> hs = hexes(o.substring(10)); return hs.contains(a.hex) && (!hs.contains(d.hex) || g.option("DITCH_MUD")); }   // X80: the muddy ditch always costs the die
    return false;
  }
  /** DITCH_MUD (X80 the muddy ditch): a DITCH_LOW unit always loses its die, opponent in the ditch or not, and a unit in
   *  the ditch neither gives support to its neighbours nor receives it. */
  static boolean mudNoSupport(Game g, Hex h) { return h != null && ((g.option("DITCH_MUD") && ditchLowAt(g, h)) || mire(g, h)); }   // X68: nor in the reed marsh
  /** WALL_BACK:SIDE: that side's infantry battling back from a rampart (wall) hex rolls 1 more die. */
  static boolean wallBack(Game g, Piece a) { return !a.isLeader() && a.kind.foot && a.hex != null && g.board.hasRamparts(a.hex) && g.option("WALL_BACK:" + a.side); }

  // ------------------------------------------------------------------ X27 Pharsalus

  /** GERMAN_ARMS:SIDE: that side's medium cavalry next to one of its light infantry units may evade an enemy medium
   *  cavalry's Close Combat, and the light infantry next to one of its medium cavalry hits on swords in Close Combat and
   *  Battle Back; either may stop its retreat after 1 hex a flag. */
  static boolean armsPair(Game g, Piece u, Kind self, Kind partner) { return u != null && armsPair(g, u, u.hex, self, partner); }
  static boolean armsPair(Game g, Piece u, Hex at, Kind self, Kind partner) {
    if (u == null || u.isLeader() || u.kind != self || at == null || !g.option("GERMAN_ARMS:" + u.side)) return false;
    for (Hex h : g.board.neighbours(at)) { Piece f = g.unitAt(h); if (f != null && f != u && f.side == u.side && f.kind == partner) return true; }
    return false;
  }
  static boolean armsEvade(Game g, Piece d, Piece a) { return !a.isLeader() && a.kind == Kind.MC && armsPair(g, d, Kind.MC, Kind.LI); }
  static boolean armsSwords(Game g, Piece a) { return armsPair(g, a, Kind.LI, Kind.MC); }
  static boolean armsStop(Game g, Piece u, int moved, int left) {
    Hex at = u == null ? null : u.retreatFrom != null ? u.retreatFrom : u.hex;   // judged where the retreat began
    if (moved <= 0 || u == null || !g.option("ARMS_HOLD:" + u.side) || !(armsPair(g, u, at, Kind.MC, Kind.LI) || armsPair(g, u, at, Kind.LI, Kind.MC))) return false;   // ARMS_HOLD:SIDE: X27's 1 hex a flag
    int per = Math.max(1, retreatHexes(g, u)), flags = (moved + left) / per;
    return moved >= flags;
  }

  // ------------------------------------------------------------------ X29 Sabis
  /** FIRST_ONCE:SIDE: with FIRST_TURNS, a unit that side ordered in its first turn may not be ordered in its second. */
  static boolean firstOnce(Game g, Piece p) {
    return !p.isLeader() && g.option("FIRST_ONCE:" + p.side) && g.sideTurns(p.side) == 1 && g.sideTurns(p.side.other()) == 0 && g.scored.contains("ord1:" + p.id);
  }
  static void firstOnceMark(Game g) {
    if (g.sideTurns(g.active) != 0 || !g.option("FIRST_ONCE:" + g.active)) return;
    for (Piece p : g.units(g.active)) if (p.ordered) g.scored.add("ord1:" + p.id);
  }
  /** CONTACT_STOP:SIDE=n: in its first n turns that side's units stop on entering a hex next to an enemy unit. */
  static boolean contactStop(Game g, Piece p, Hex h) {
    if (p.isLeader() || h == null) return false;
    String k = "CONTACT_STOP:" + p.side + "=";
    for (String o : g.rules()) if (o.startsWith(k)) return g.sideTurns(p.side) < Integer.parseInt(o.substring(k.length())) && g.adjacentEnemyUnit(h, p.side);
    return false;
  }
  /** PILUM_SURPRISE:SIDE=n: a legion that side attacks in Close Combat in its first n turns rolls a die before its first
   *  pilum throw: a colour symbol and it throws, anything else and the pilum is lost. True when the roll is due now. */
  static boolean pilumSurprise(Game g, Piece a, Piece d) {
    if (a.isLeader() || d.isLeader() || a.side != g.active || d.side == a.side || !pilumReady(g, d)) return false;
    String k = "PILUM_SURPRISE:" + a.side + "=";
    for (String o : g.rules()) if (o.startsWith(k)) return g.sideTurns(a.side) < Integer.parseInt(o.substring(k.length())) && g.scored.add("pilumchk:" + d.id);
    return false;
  }
  /** PILUM_RUSHED:SIDE=n: that side's legions, attacking or attacked in Close Combat in the first n turns of either side,
   *  roll a die before their first pilum throw, as PILUM_SURPRISE (X32). */
  static boolean pilumRushed(Game g, Piece t) {
    if (t.isLeader() || !pilumReady(g, t)) return false;
    String k = "PILUM_RUSHED:" + t.side + "=";
    for (String o : g.rules()) if (o.startsWith(k)) return g.sideTurns(g.active) < Integer.parseInt(o.substring(k.length())) && g.scored.add("pilumchk:" + t.id);
    return false;
  }
  /** RAMPART_REST:special: that special unit's retreat of 2 hexes a flag is satisfied by 1 hex when it reaches a rampart
   *  hex (X32: the Gallic allies). */
  static boolean rampartRest(Game g, Piece u, int moved, int left) {
    if (u == null || u.isLeader() || moved <= 0 || u.hex == null || !g.board.hasRamparts(u.hex) || !u.specialOpt(g, "RAMPART_REST")) return false;
    int per = Math.max(1, retreatHexes(g, u)), flags = (moved + left) / per;
    return moved >= flags;
  }
  /** EVADE_ONLY:SIDE=KIND:KIND/KIND: that side's units of the first kind evade only attackers of the listed kinds (X35:
   *  the rebel light infantry evades only the legions). */
  static boolean evadeBarred(Game g, Piece d, Piece a) {
    if (d.isLeader() || a.isLeader()) return false;
    if (d.special != null && d.specialOpt(g, "NO_EVADE_SPECIAL")) return true;   // X77: the cataphracts never evade
    for (String o : g.rules()) if (o.startsWith("NO_EVADE_VS:") && a.special != null) {   // X49: NO_EVADE_VS:special=KINDS, light foot never evade the Libyan chariots
      String[] w = o.substring(12).split("=");
      if (a.specialIs(w[0].replace('_', ' ')) && Arrays.asList(w[1].split("/")).contains(d.kind.name())) return true;
    }
    String k = "EVADE_ONLY:" + d.side + "=" + d.kind.name() + ":";
    for (String o : g.rules()) if (o.startsWith(k)) return !Arrays.asList(o.substring(k.length()).split("/")).contains(a.kind.name());
    return false;
  }
  /** LEADER_LOSS_CARD:name: that leader eliminated costs his side a card at once, its hand 1 smaller (X35: Spartacus). */
  static void lossCard(Game g, Piece l) {
    if (l.isLeader() && l.name != null && g.option("LEADER_LOSS_CARD:" + l.name.replace(' ', '_')) && g.phase != Phase.OVER) discard(g, l.side);
    if (l.isLeader() && l.name != null) for (String o : g.rules()) if (o.startsWith("LEADER_LOSS_CARD:" + l.name.replace(' ', '_') + "=")) for (int i = Integer.parseInt(o.substring(o.indexOf('=') + 1)); i > 0 && g.phase != Phase.OVER; i--) discard(g, l.side);   // MM00: Agamemnon, two cards
    if (l.isLeader() && l.name != null && g.option("LEADER_GAIN_CARD:" + l.name.replace(' ', '_')) && g.phase != Phase.OVER) {   // KR02: Claudius gone, the generals command 6 cards again
      g.commandGained.merge(l.side, 1, Integer::sum); g.hands.get(l.side).add(g.drawCard(l.side)); g.log("log.handGrows", l.side, g.commandNow(l.side));
    }
    if (l.isLeader() && g.option("LEADER_LOSS_CARD:ALL") && !g.option("LEADER_LOSS_CARD:" + l.name.replace(' ', '_')) && !lossCards(g, l) && g.phase != Phase.OVER) discard(g, l.side);   // MM00: every hero lost costs a card
  }
  static boolean lossCards(Game g, Piece l) { for (String o : g.rules()) if (o.startsWith("LEADER_LOSS_CARD:" + l.name.replace(' ', '_') + "=")) return true; return false; }
  /** SPARTACUS_PASS:SIDE: that side's I Am Spartacus gives no orders (the deck is still reshuffled). */
  static boolean spartacusPass(Game g) { return g.effective == Card.I_AM_SPARTACUS && g.option("SPARTACUS_PASS:" + g.active); }
  /** Rolls the surprise die; true when the pilum is lost. */
  static boolean pilumSurpriseRoll(Game g, Piece d) {
    List<Face> f = g.rollDice(1);
    Game.Roll r = g.showRoll(d.side, Msg.of("roll.pilumSurprise", Msg.p(d)), f, -1);
    boolean lost = f.get(0).weight() == null;
    r.result = Msg.of(lost ? "result.pilumLost" : "result.pilumKept");
    g.log(lost ? "log.pilumLost" : "log.pilumKept", Msg.p(d));
    if (lost) pilumUsed(g, d);
    return lost;
  }
  /** PINNED_SAFE:SIDE=n:hexes: that side's units that start on those hexes may not be attacked in its first n turns. */
  static boolean pinSafe(Game g, Piece p) {
    if (p == null || p.isLeader() || !g.scored.contains("pinsafe:" + p.id)) return false;
    String k = "PINNED_SAFE:" + p.side + "=";
    for (String o : g.rules()) if (o.startsWith(k)) return g.sideTurns(p.side) < Integer.parseInt(o.substring(k.length()).split(":", 2)[0]);
    return false;
  }
  /** RALLY_MAX:SIDE=n: that side's units rally to n blocks at most. */
  static int rallyMax(Game g, Piece u) {
    String k = "RALLY_MAX:" + u.side + "=";
    for (String o : g.rules()) if (o.startsWith(k)) return Math.min(u.startBlocks, Integer.parseInt(o.substring(k.length())));
    return u.startBlocks;
  }
  /** LEADER_SHUN:name=SPECIAL/SPECIAL: that leader may not end a move or evasion on a unit with one of those specials.
   *  LEADER_SEEK:name=SPECIAL/SPECIAL: nor on a warrior unit without one of them. */
  static boolean leaderBarred(Game g, Piece l, Hex h) {
    if (!l.isLeader() || l.name == null || h == null) return false;
    Piece u = g.unitAt(h);
    if (u == null || u.side != l.side) return false;
    if (otherArmy(g, l, u)) return true;   // X39: the Olcade chief and the Carpetani king keep to their own tribes
    for (String o : g.rules()) {
      boolean shun = o.startsWith("LEADER_SHUN:" + l.name + "="), seek = o.startsWith("LEADER_SEEK:" + l.name + "=");
      if (!shun && !seek) continue;
      boolean has = u.specialIs(o.substring(o.indexOf('=') + 1).split("/"));
      if (shun && has) return true;
      if (seek && !has && u.kind == Kind.WR) return true;
    }
    return false;
  }
  /** HEDGES (the scenario's "hedge:" hexsides): true when a hedge runs between the two hexes. */
  static boolean hedged(Game g, Hex a, Hex b) {
    return a != null && b != null && g.option("HEDGES") && g.scenario.hedges.contains(Scenario.side(a, b));
  }
  /** A hedge across the line between two hex centres (they block the line of sight). */
  static boolean hedgeAcross(Game g, Hex from, Hex to) {
    if (!g.option("HEDGES") || g.scenario.hedges.isEmpty()) return false;
    double[] a = Board.centre(from), b = Board.centre(to);
    for (List<Hex> e : g.scenario.hedgeList) {
      double[] p = Board.centre(e.get(0)), q = Board.centre(e.get(1));
      double mx = (p[0] + q[0]) / 2, my = (p[1] + q[1]) / 2, dx = q[0] - p[0], dy = q[1] - p[1], half = Math.hypot(dx, dy) / (2 * Math.sqrt(3)), len = Math.hypot(dx, dy);
      double ux = -dy / len * half, uy = dx / len * half;
      if (crosses(a[0], a[1], b[0], b[1], mx - ux, my - uy, mx + ux, my + uy)) return true;
    }
    return false;
  }
  private static boolean crosses(double ax, double ay, double bx, double by, double cx, double cy, double dx, double dy) {
    double d1 = cross(cx, cy, dx, dy, ax, ay), d2 = cross(cx, cy, dx, dy, bx, by), d3 = cross(ax, ay, bx, by, cx, cy), d4 = cross(ax, ay, bx, by, dx, dy);
    return d1 * d2 < -1e-9 && d3 * d4 < -1e-9;
  }
  private static double cross(double ax, double ay, double bx, double by, double px, double py) { return (bx - ax) * (py - ay) - (by - ay) * (px - ax); }

  // ------------------------------------------------------------------ X38 Nicopolis

  /** REROLL_HITS:special: in Close Combat and Battle Back each die of that unit's first roll that would hit (colour, sword
   *  or flag) is rolled again, and the second roll counts (X38: Deiotarus's native legions). */
  static boolean rerollHits(Game g, Piece a) { return !a.isLeader() && a.specialOpt(g, "REROLL_HITS"); }
  /** WALL_SORTIE:SIDE: that side's unit on a rampart hex close-combats out of it with one die fewer, and a missile unit
   *  there fires at an adjacent enemy unit (in place of Close Combat). */
  static boolean wallSortie(Game g, Piece a) { return !a.isLeader() && a.hex != null && g.board.hasRamparts(a.hex) && g.option("WALL_SORTIE:" + a.side); }
  static boolean wallFire(Game g, Piece a, Hex t) { return wallSortie(g, a) && t != null && Board.distance(a.hex, t) == 1 && Combat.rangedAllowed(g, a); }
  /** DITCH_HOLD: a unit in a DITCH_LOW ditch may never evade; cavalry stepping out of one to a hex outside it spends 2. */
  static boolean ditchLowAt(Game g, Hex h) {
    if (h != null) for (String o : g.rules()) if (o.startsWith("DITCH_LOW:") && hexes(o.substring(10)).contains(h)) return true;
    return false;
  }
  static boolean ditchHold(Game g, Piece p) { return !p.isLeader() && p.hex != null && g.option("DITCH_HOLD") && ditchLowAt(g, p.hex); }
  static int ditchStep(Game g, Piece p, Hex from, Hex to) { return !p.isLeader() && p.kind.cavalry() && g.option("DITCH_HOLD") && ditchLowAt(g, from) && !ditchLowAt(g, to) ? 2 : 1; }

  // ------------------------------------------------------------------ X39 Tagus

  /** FORD_CAV_PLUS:SIDE: that side's cavalry close-combating (not Battle Back) from a clear hex into a ford roll 1 more die. */
  static boolean fordCharge(Game g, Piece a, Piece d) {
    return !a.isLeader() && !d.isLeader() && a.kind.cavalry() && a.hex != null && d.hex != null && g.board.terrain(a.hex) == Terrain.CLEAR
        && g.board.terrain(d.hex) == Terrain.FORDABLE_RIVER && g.option("FORD_CAV_PLUS:" + a.side);
  }
  /** UNRELIABLE:special (X51: the turncoat Numidians): an ordinary die before that unit attacks in Close Combat, and on
   *  5 or 6 it refuses (no combat); attacked, if it could evade but does not, a die, and on 5 or 6 it evades anyway. */
  static boolean unreliable(Game g, Piece p) { return p != null && !p.isLeader() && p.specialOpt(g, "UNRELIABLE"); }
  static boolean unreliableFails(Game g, Piece p, boolean attacking) {
    List<Face> f = g.rollDice(1); int v = f.get(0).ordinal() + 1; boolean bad = v >= 5;
    Game.Roll r = g.showRoll(p.side, Msg.of("roll.unreliable", Msg.p(p)), f, p.id);
    r.result = Msg.of(bad ? (attacking ? "result.unreliableRefuses" : "result.unreliableEvades") : "result.unreliableHolds");
    g.log(bad ? (attacking ? "log.unreliableRefuses" : "log.unreliableEvades") : "log.unreliableHolds", Msg.p(p), v);
    return bad;
  }
  /** SWORDS_CLOSE:special: that special unit hits on swords in Close Combat and Battle Back (X39: the Numidian horse). */
  static boolean swordsClose(Game g, Piece a) { return !a.isLeader() && a.specialOpt(g, "SWORDS_CLOSE"); }
  /** EL_FIXED:SIDE=n: that side's elephants always roll n dice in Close Combat and Battle Back (0: not set). */
  static int elFixed(Game g, Piece a) {
    if (a.isLeader() || !a.kind.elephant()) return 0;
    String k = "EL_FIXED:" + a.side + "=";
    for (String o : g.rules()) if (o.startsWith(k)) return Integer.parseInt(o.substring(k.length()));
    return 0;
  }
  /** EL_FLAG_ROLL:SIDE: that side's elephant taking flags rolls a die: anything but a flag or swords (1 to 4 of a d6)
   *  and it ignores them all. True when the flags are ignored. */
  static boolean elFlagRoll(Game g, Piece d) {
    if (!d.kind.elephant() || !g.option("EL_FLAG_ROLL:" + d.side)) return false;
    List<Face> f = g.rollDice(1);
    Game.Roll r = g.showRoll(d.side, Msg.of("roll.elFlags", Msg.p(d)), f, -1);
    boolean keep = f.get(0) == Face.FLAG || f.get(0) == Face.SWORD;
    r.result = Msg.of(keep ? "result.elFlagsKept" : "result.elFlagsIgnored");
    g.log(keep ? "log.elFlagsKept" : "log.elFlagsIgnored", Msg.p(d));
    return !keep;
  }
  /** LEADER_OWN_ARMY:SIDE: that side's leaders never end a move on a unit of another army (army=). */
  static boolean otherArmy(Game g, Piece l, Piece u) { return u != null && !u.isLeader() && g.option("LEADER_OWN_ARMY:" + l.side) && !Objects.equals(l.army, u.army); }

  // ------------------------------------------------------------------ X40 Utica

  /** PANIC:SIDE: once a game, instead of a card, the side withdraws: every foot unit retreats 1 hex, every mounted unit and
   *  lone leader 2, rear ranks first (the player picks each path); then the side's legions lose their pila. No card is drawn. */
  static boolean canPanic(Game g) {
    Side s = g.active;
    return g.option("PANIC:" + s) && g.epic == null && g.phase == Phase.CARD && g.procs.isEmpty() && !g.scored.contains("panic:" + s);
  }
  static void panic(Game g) {
    g.need(canPanic(g), "err.notLegalNow");
    Side s = g.active;
    g.scored.add("panic:" + s); g.scored.add("nodraw:" + g.turn);
    g.played = null; g.effective = null;
    g.log("log.panic", s);
    List<Piece> l = new ArrayList<>();
    for (Piece p : g.own(s)) if (!p.gone && p.hex != null && (!p.isLeader() || g.unitAt(p.hex) == null)) l.add(p);
    int base = g.board.baselineRow(s);
    l.sort(Comparator.comparingInt((Piece p) -> Math.abs(p.hex.r - base)).thenComparingInt(p -> p.id));
    g.phase = Phase.COMBAT;
    g.push(new PanicDone());
    for (int i = l.size() - 1; i >= 0; i--) {
      Piece p = l.get(i);
      if (p.isLeader()) g.push(new LeaderWithdraw(p.id, 2));
      else g.push(new Combat.Retreat(new Combat.Seq(), p.id, p.kind.foot ? 1 : 2));
    }
  }
  static final class PanicDone implements Game.Proc {
    @Override public Decision run(Game g) {
      g.procs.remove(this);
      for (Piece u : g.units(g.active)) if (legion(g, u, "PILUM_THROW")) pilumUsed(g, u);
      g.log("log.panicPila", g.active);
      if (g.phase != Phase.OVER) g.endTurn();
      return null;
    }    @Override public boolean accept(Game g, Action a) { return false; }
  }
  /** A lone leader's withdrawal: up to n hexes, each one row nearer its own edge, never onto an enemy or another leader. */
  static final class LeaderWithdraw implements Game.Proc {
    final int id; int left, moved; boolean upTo; Hex origin;
    LeaderWithdraw(int id, int n) { this.id = id; left = n; }
    static List<Hex> steps(Game g, Piece l) { return steps(g, l, null); }
    static List<Hex> steps(Game g, Piece l, Hex origin) {
      List<Hex> out = new ArrayList<>();
      List<Hex> cand = new ArrayList<>();
      if (origin != null && safeEnd(g)) { for (Hex n : g.board.neighbours(l.hex)) if (Board.distance(origin, n) == Board.distance(origin, l.hex) + 1 && !(safeSteps(g) && enemyCamp(g, l.side, n))) cand.add(n); }   // X74: any way, each hex further
      else cand.addAll(g.board.rearNeighbours(l.hex, l.side));
      for (Hex n : cand) {
        if (g.board.impassable(n)) continue;
        Piece u = g.unitAt(n), o = g.leaderAt(n);
        if ((u != null && u.side != l.side) || o != null) continue;
        out.add(n);
      }
      return out;
    }
    @Override public Decision run(Game g) {
      Piece l = g.piece(id);
      if (origin == null) origin = l.hex;
      while (left > 0 && !l.gone && l.hex != null && g.unitAt(l.hex) == null) {
        List<Hex> opts = steps(g, l, origin);
        if (opts.isEmpty()) { left = 0; break; }
        if (opts.size() > 1 || (upTo && moved >= 1)) { Decision d = g.dec(Decision.Kind.RETREAT, l.side, "prompt.retreat", Msg.p(l), left); d.hexes.addAll(opts); d.subject = l.id; d.canDecline = upTo && moved >= 1; return d; }
        step(g, l, opts.get(0));
      }
      return null;
    }
    @Override public boolean accept(Game g, Action a) {
      if (a.type == Action.Type.DECLINE && upTo && moved >= 1) { left = 0; return true; }
      if (a.type != Action.Type.RETREAT) return false;
      Piece l = g.piece(id); Hex h = a.hex(0);
      if (!steps(g, l, origin).contains(h)) return false;
      step(g, l, h);
      return true;
    }
    private void step(Game g, Piece l, Hex h) { Hex from = l.hex; l.hex = h; left--; moved++; g.log("log.retreats", Msg.p(l), from, h); if (g.unitAt(h) != null) left = 0; }
  }

  // ------------------------------------------------------------------ X41 Zela

  /** HAND_EXCLUDE:SIDE=CARD,CARD: none of those cards in that side's starting hand; each is replaced from the deck and goes back into it. */
  static void handExclude(Game g) {
    if (g.hh != null && g.hh.excludedByService(g)) return;   // hidden hands: the service dealt the opening hands without them (HiddenHands.RULES)
    for (String o : g.rules()) if (o.startsWith("HAND_EXCLUDE:")) {
      Side s = Side.valueOf(o.substring(13, o.indexOf('=')));
      Set<Card> no = EnumSet.noneOf(Card.class); for (String c : o.substring(o.indexOf('=') + 1).split(",")) no.add(Card.valueOf(c));
      List<Card> h = g.hands.get(s); List<Card> back = new ArrayList<>();
      for (int i = 0; i < h.size(); i++) if (no.contains(h.get(i))) {
        Card c = null;
        for (int t = 0; t < 500 && c == null; t++) { Card x = g.drawCard(); if (!no.contains(x)) c = x; else back.add(x); }
        if (c == null) continue;
        back.add(h.get(i)); h.set(i, c);
      }
      g.deck.addAll(back);
    }
  }
  /** PLUS_DIE:special=n: that special unit rolls 1 more die in Close Combat and Battle Back while it has n or more blocks, above any terrain maximum. */
  static boolean plusDie(Game g, Piece a) {
    if (a.isLeader() || a.special == null) return false;
    for (String o : g.rules()) if (o.startsWith("PLUS_DIE:") && a.specialIs(o.substring(9, o.indexOf('=')).replace('_', ' ')) && a.blocks >= Integer.parseInt(o.substring(o.indexOf('=') + 1))) return true;
    return false;
  }
  /** MOMENTUM_FREE:special=n: that special foot unit makes momentum combat without a leader while it has n or more blocks. */
  static boolean momentumFree(Game g, Piece a) {
    if (a.isLeader() || a.special == null) return false;
    for (String o : g.rules()) if (o.startsWith("MOMENTUM_FREE:") && a.specialIs(o.substring(14, o.indexOf('=')).replace('_', ' ')) && a.blocks >= Integer.parseInt(o.substring(o.indexOf('=') + 1))) return true;
    return false;
  }
  /** UPHILL_FIRE1: fire (not the pilum) from a non-hill hex at a hill hex rolls 1 die, and only by a unit that did not move this turn. */
  static boolean uphillFire(Game g, Hex from, Hex to) { return g.option("UPHILL_FIRE1") && from != null && to != null && !g.hill(from) && g.hill(to); }
  /** ATTACK_IMPERATIVE:SIDE=n: in each of its first n turns that side must make a Close Combat attack (one the defender
   *  evades does not count), or the enemy gains a banner. */
  static void attackMade(Game g, Piece a) { if (a.side == g.active && ruleN(g, "ATTACK_IMPERATIVE:" + a.side, 0) > 0) g.scored.add("attacked:" + g.turn); }
  static void attackImperative(Game g) {
    int n = ruleN(g, "ATTACK_IMPERATIVE:" + g.active, 0);
    if (n <= 0 || g.sideTurns(g.active) >= n || g.scored.contains("attacked:" + g.turn)) return;
    g.log("log.noAttack", g.active);
    g.gainBanner(g.active.other(), Msg.of("banner.noAttack"));
  }
  /** CAV_ATTACK_FIRST:SIDE=n:m (JB20, optional): in its first turn that side must close-combat at least n different enemy
   *  cavalry units (an attack the defender evades counts too), or the enemy gains m banners. */
  static void cavAttacked(Game g, Piece a, Piece d) {
    if (a == null || d == null || d.isLeader() || !d.kind.cavalry() || a.side != g.active || g.sideTurns(a.side) != 0) return;
    if (cavAttackRule(g, a.side) != null) g.scored.add("cavAttacked:" + a.side + ":" + d.id);
  }
  static int[] cavAttackRule(Game g, Side s) {
    for (String o : g.rules()) if (o.startsWith("CAV_ATTACK_FIRST:" + s + "=")) { String[] q = o.substring(o.indexOf('=') + 1).split(":"); return new int[] { Integer.parseInt(q[0]), q.length > 1 ? Integer.parseInt(q[1]) : 1 }; }
    return null;
  }
  static void cavAttackFirst(Game g) {
    int[] r = cavAttackRule(g, g.active);
    if (r == null || g.sideTurns(g.active) != 0) return;
    int n = 0; for (String k : g.scored) if (k.startsWith("cavAttacked:" + g.active + ":")) n++;
    if (n >= r[0]) return;
    g.log("log.cavAttackFailed", g.active, r[0]);
    for (int i = 0; i < r[1] && g.phase != Phase.OVER; i++) g.gainBanner(g.active.other(), Msg.of("banner.cavAttack"));
  }
  /** THROUGH_FOOT:SIDE=KIND/KIND (JB20, the Roman horse): those units of that side may move through friendly foot units
   *  (never ending there). */
  static boolean throughFoot(Game g, Piece mover, Piece u) {
    if (mover == null || u == null || mover.isLeader() || u.isLeader() || u == mover || u.side != mover.side || !u.kind.foot) return false;
    for (String o : g.rules()) if (o.startsWith("THROUGH_FOOT:" + mover.side + "=") && Arrays.asList(o.substring(o.indexOf('=') + 1).split("/")).contains(mover.kind.name())) return true;
    return false;
  }
  // ------------------------------------------------------------------ JB18: the Nile
  /** NILE_SHIP:special=shooter (JB18 the Egyptian ships): those units sail only the water hexes and through each other,
   *  never close-combat and are never close-combated; only a unit with the shooter special may fire at them. A flag, or
   *  the last block lost, takes the ship out of play with no banner; once every such ship of a side is gone, the enemy
   *  gains a banner. */
  static boolean nileShip(Game g, Piece p) {
    if (p == null || p.isLeader() || p.special == null) return false;
    for (String o : g.rules()) if (o.startsWith("NILE_SHIP:") && o.indexOf('=') > 0 && p.specialIs(o.substring(10, o.indexOf('=')).replace('_', ' '))) return true;
    return false;
  }
  private static String shipShooter(Game g, Piece p) {
    for (String o : g.rules()) if (o.startsWith("NILE_SHIP:") && o.indexOf('=') > 0 && p.specialIs(o.substring(10, o.indexOf('=')).replace('_', ' '))) return o.substring(o.indexOf('=') + 1).replace('_', ' ');
    return null;
  }
  /** May a not attack e (ranged or not)? A Nile ship is attacked only by fire from the shooter special. */
  static boolean shipBars(Game g, Piece a, Piece e, boolean ranged) {
    if (!nileShip(g, e)) return false;
    if (!ranged || a == null || a.isLeader() || a.special == null) return true;
    String s = shipShooter(g, e); return s == null || !a.specialIs(s);
  }
  /** Every enemy unit next to p is a Nile ship (p may still fire, the ships do not pin it). */
  static boolean shipsOnlyNear(Game g, Piece p) {
    boolean any = false;
    for (Hex n : g.board.neighbours(p.hex)) { Piece u = g.unitAt(n); if (u != null && u.side != p.side) { if (!nileShip(g, u)) return false; any = true; } }
    return any;
  }
  /** A flag on a Nile ship: it leaves play, no banner. True when handled. */
  static boolean shipFlag(Game g, Piece d, int flags) {
    if (flags <= 0 || !nileShip(g, d) || d.gone) return false;
    shipAway(g, d);
    return true;
  }
  /** A Nile ship leaves play (a flag or its last block): no banner; the enemy gains one when all of them have gone. */
  static boolean shipAway(Game g, Piece d) {
    if (!nileShip(g, d)) return false;
    d.gone = true; d.blocks = 0; d.hex = null;
    g.log("log.shipAway", Msg.p(d));
    for (Piece p : g.pieces) if (!p.gone && p.side == d.side && nileShip(g, p)) return true;
    if (g.scored.add("shipsAway:" + d.side) && g.phase != Phase.OVER) g.gainBanner(d.side.other(), Msg.of("banner.shipsAway"));
    return true;
  }
  /** RAMPART_SWORDS:SIDE (JB18 the Egyptians): that side's units whose swords miss (SWORDS_MISS) still hit on swords
   *  battling back behind a rampart facing the attacker, if they normally hit on swords and are not outflanked. */
  static boolean rampartSwords(Game g, Piece a, Piece d, boolean back) {
    if (!back || a.isLeader() || !g.option("RAMPART_SWORDS:" + a.side) || !a.kind.swordHits() || outflanked(g, a)) return false;
    return a.hex != null && d.hex != null && g.board.hasRamparts(a.hex) && Board.distance(a.hex, d.hex) == 1 && g.board.rampartsBetween(a.hex, d.hex);
  }
  /** CAMP_PLAIN_AT=hexes (JB18 the Egyptian camp): the camp in those hexes has no combat effect (it still blocks sight). */
  static boolean campPlain(Game g, Hex h) {
    if (g.option("CAMP_PLAIN")) return true;
    if (h != null) for (String o : g.rules()) if (o.startsWith("CAMP_PLAIN_AT=") && hexes(o.substring(14)).contains(h)) return true;
    return false;
  }
  /** PASS_CARDS:SIDE=n (JB18 the Egyptians): that side's pass turn discards and draws n cards instead of 3. */
  public static int passCards(Game g, Side s) {
    for (String o : g.rules()) if (o.startsWith("PASS_CARDS:" + s + "=")) return Integer.parseInt(o.substring(o.indexOf('=') + 1));
    return 3;
  }

  /** NO_EVADE_EARLY:SIDE=n: that side's units never evade during the enemy's first n turns. */
  static boolean noEvadeEarly(Game g, Piece d) { int n = ruleN(g, "NO_EVADE_EARLY:" + d.side, 0); return n > 0 && g.active == d.side.other() && g.sideTurns(g.active) < n; }

  // ------------------------------------------------------------------ X44 Gela

  /** COAST:SIDE=hexes: coastal hexes only that side's light foot (light infantry, bow, sling) enters, stopping there. Its
   *  light foot may retreat or evade into one in any direction instead of rearward, which ends the retreat or evade in
   *  full; the enemy's Close Combat into one rolls 1 die fewer. (Evacuation by sea is an exit: line with evac.) */
  static Side coastSide(Game g, Hex h) {
    if (h == null) return null;
    for (String o : g.rules()) if (o.startsWith("COAST:")) { int e = o.indexOf('='); if (hexes(o.substring(e + 1)).contains(h)) return Side.valueOf(o.substring(6, e)); }
    return null;
  }
  static boolean coastUser(Game g, Piece p, Hex h) {
    Side s = coastSide(g, h);
    return s != null && p != null && !p.isLeader() && p.side == s && (p.kind == Kind.LI || p.kind == Kind.LB || p.kind == Kind.LS);
  }
  static boolean coastBarred(Game g, Piece p, Hex h) { return p != null && coastSide(g, h) != null && !coastUser(g, p, h); }
  /** Retreat or evade steps with the coastal hexes next to h added (any direction). */
  static List<Hex> coastSteps(Game g, Piece u, Hex h, List<Hex> base) {
    if (u == null || u.isLeader() || h == null || coastSide(g, h) != null) return base;
    List<Hex> l = null; Piece led = g.attachedLeader(u);
    for (Hex n : g.board.neighbours(h)) {
      if (base.contains(n) || !coastUser(g, u, n) || g.unitAt(n) != null) continue;
      Piece ld = g.leaderAt(n);
      if (ld != null && (ld.side != u.side || (led != null && ld != led))) continue;
      if (l == null) l = new ArrayList<>(base);
      l.add(n);
    }
    return l == null ? base : l;
  }
  /** Close Combat into a coastal hex by the other side: 1 die fewer. */
  static boolean coastMinus(Game g, Piece a, Piece d) { Side s = coastSide(g, d.hex); return s != null && a.side != s && !d.isLeader(); }

  /** CAMPWORKS:SIDE=hexes: that side's camp-work lines, drawn as ramparts and plain ground for everything else, until an
   *  enemy unit enters one (the capture: line then marks it taken, and it is plain ground). The enemy enters one only by
   *  a move that starts next to it, or by a Momentum Advance, and stops; never by a retreat or evade. Enemy cavalry and
   *  the side's own chariots never enter or attack into one. The side's units in one, not outflanked, battle back with
   *  1 more die; enemy auxilia and light infantry fire at them with 1 die. */
  static Side worksSide(Game g, Hex h) {
    if (h == null || g.captured(h)) return null;
    if (g.scored.contains("dug:" + h)) for (String o : g.rules()) if (o.startsWith("DIG:")) return Side.valueOf(o.substring(4, o.indexOf('=')));   // X68: dug in this game
    for (String o : g.rules()) if (o.startsWith("CAMPWORKS:")) { int e = o.indexOf('='); if (hexes(o.substring(e + 1)).contains(h)) return Side.valueOf(o.substring(10, e)); }
    return null;
  }
  static boolean worksClosed(Game g, Piece p, Hex h) {
    Side s = worksSide(g, h);
    if (s == null || p == null || p.isLeader()) return false;
    if (g.option("WORKS_OPEN")) return g.option("WORKS_NO_CAV") && p.side != s && p.kind.cavalry();   // X51: open works, but no enemy horse
    return p.side == s ? p.kind.chariot() || (p.kind.cavalry() && g.option("WORKS_CAV_ALL")) : p.kind.cavalry() && !g.option("WORKS_HORSE");   // X67: no cavalry of either side; X61: WORKS_HORSE, enemy horse enters like foot
  }
  /** A move from 'from' into works hex 'to': the enemy only from the hex its move started on. */
  static boolean worksMoveBar(Game g, Piece p, Hex from, Hex to) { Side s = worksSide(g, to); return s != null && !g.option("WORKS_OPEN") && p.side != s && (p.hex == null || !p.hex.equals(from)); }
  static boolean worksEnemy(Game g, Piece p, Hex h) { Side s = worksSide(g, h); return s != null && !g.option("WORKS_OPEN") && p != null && p.side != s; }
  static boolean worksBack(Game g, Piece a) { return !a.isLeader() && worksSide(g, a.hex) == a.side && !outflanked(g, a) && (a.kind.foot || !(g.option("WORKS_OPEN") || g.option("WORKS_HORSE"))); }   // X61: WORKS_HORSE, only foot gain the die
  /** WORKS_FIRE1=KINDS (X46: auxilia only) names the kinds that fire at the works with 1 die; auxilia and light infantry by default. */
  static boolean worksFire1(Game g, Piece a, Piece d) {
    Side s = worksSide(g, d.hex);
    if (s == null || a.side == s || a.isLeader() || g.option("WORKS_OPEN")) return false;
    for (String o : g.rules()) if (o.startsWith("WORKS_FIRE1=")) return Arrays.asList(o.substring(12).split("/")).contains(a.kind.name());
    return a.kind == Kind.AX || a.kind == Kind.LI;
  }

  // ------------------------------------------------------------------ X48 Defeat of Syphax

  /** ATTACK_DICE:special=n:b: that special unit attacks in Close Combat (not battle back) with n dice while it has b or
   *  more blocks. (FIRE_ONE:special, in Combat: it fires 1 die, moved or not.) */
  static int attackDice(Game g, Piece a, int n) {
    if (a.isLeader() || a.special == null) return n;
    for (String o : g.rules()) if (o.startsWith("ATTACK_DICE:")) {
      String[] w = o.substring(12).split("[=:]");
      if (a.specialIs(w[0].replace('_', ' ')) && (w.length < 3 || a.blocks >= Integer.parseInt(w[2]))) return Integer.parseInt(w[1]);
    }
    return n;
  }

  // ------------------------------------------------------------------ X53 Aufidius (the Social War)

  /** FIRE_ADJ_KINDS=KINDS: units of those kinds may fire at an adjacent enemy unit instead of close-combating it (their
   *  ranges are cut with KIND_RANGE); the attacker chooses when it declares the attack. */
  static boolean fireAdjChoice(Game g, Piece a, Hex target) {
    if (skirmisher(g, a) && a.hex != null && target != null && Board.distance(a.hex, target) == 1 && !g.cliff(a.hex, target)) { Piece e = g.unitAt(target); if (e != null && e.side != a.side) return true; }   // X36: skirmish or close combat
    if (a.isLeader() || a.hex == null || target == null || Board.distance(a.hex, target) != 1 || !a.missile() || !Combat.rangedAllowed(g, a)) return false;
    if ((a.kind == Kind.AX || a.julian) && a.moved >= 2) return false;   // auxilia fire only after moving 1 hex at most
    Piece d = g.unitAt(target);
    if (d == null || d.side == a.side) return false;
    for (String o : g.rules()) if (o.startsWith("FIRE_ADJ_KINDS=")) return Arrays.asList(o.substring(15).split("/")).contains(a.kind.name());
    return false;
  }
  /** FORD_RETREAT_LOSS: a foot unit whose retreat (not an evade) enters a fordable river hex loses 1 more block, once a retreat. */
  static boolean fordRetreatLoss(Game g, Piece u) { return g.option("FORD_RETREAT_LOSS") && !u.isLeader() && u.kind.foot; }
  /** HILL_MINUS1: Close Combat and Battle Back against a unit on higher ground (a hill, from below) roll 1 die fewer; down
   *  or level, no change (in place of the usual hill maximums). */
  static boolean hillMinus1(Game g) { return g.option("HILL_MINUS1"); }

  /** FAR_ONE:special (X80 the Mithridatic horse archers): firing at 3 hexes or more, that unit rolls 1 die, moved or not. */
  static boolean farOne(Game g, Piece a, Piece d) { return !a.isLeader() && a.hex != null && d.hex != null && a.specialOpt(g, "FAR_ONE") && Board.distance(a.hex, d.hex) >= 3; }

  // ------------------------------------------------------------------ X80 Zela: the centurion

  /** ASSASSIN:SIDE=leader (X80): once a game, after that side plays First Strike or I Am Spartacus from its hand (the
   *  card's own action done first), it rolls a six-sided die (a battle die read 1 to 6) against that enemy leader while
   *  he is on the battlefield: 6 he is killed (his banners count); 4-5 he is removed, no banner, and every unit of his
   *  side retreats 1 hex (rearmost first; a unit that cannot loses a block); 3 he moves 1 hex towards his own edge (off
   *  the battlefield from his baseline); 1-2 nothing. */
  static String[] assassin(Game g) {
    for (String o : g.rules()) if (o.startsWith("ASSASSIN:")) return new String[] { o.substring(9, o.indexOf('=')), o.substring(o.indexOf('=') + 1) };
    return null;
  }
  static Piece assassinTarget(Game g) {
    String[] w = assassin(g);
    if (w == null || g.scored.contains("assassinDone")) return null;
    for (Piece l : g.pieces) if (l.isLeader() && !l.gone && l.hex != null && l.name != null && l.side != Side.valueOf(w[0]) && l.name.replace(' ', '_').equals(w[1])) return l;
    return null;
  }
  /** First Strike played by side s: the attempt follows the strike. */
  static void assassinCard(Game g, Side s) { String[] w = assassin(g); if (w != null && Side.valueOf(w[0]) == s && assassinTarget(g) != null) g.scored.add("assassinNow"); }
  static boolean assassinNow(Game g) { return g.scored.remove("assassinNow") && assassinTarget(g) != null; }
  /** I Am Spartacus played: the attempt at the end of the turn, before the draw. */
  static boolean assassinDue(Game g) {
    String[] w = assassin(g);
    return w != null && g.epic == null && g.played == Card.I_AM_SPARTACUS && g.active == Side.valueOf(w[0]) && !g.scored.contains("assassinTurn:" + g.turn) && assassinTarget(g) != null;
  }
  static final class Assassin implements Game.Proc {
    final boolean endTurn; boolean rolled; int leader = -1; List<Hex> steps = new ArrayList<>();
    Assassin(boolean endTurn) { this.endTurn = endTurn; }
    @Override public Decision run(Game g) {
      if (!rolled) {
        rolled = true;
        if (endTurn) g.scored.add("assassinTurn:" + g.turn);
        Piece l = assassinTarget(g);
        if (l == null) { finish(g); return null; }
        g.scored.add("assassinDone");
        Side s = l.side.other();
        List<Face> f = g.rollDice(1);
        int n = f.get(0).ordinal() + 1;
        Game.Roll r = g.showRoll(s, Msg.of("roll.assassin", Msg.p(l)), f, l.id);
        r.result = Msg.of("result.d6", n);
        if (n == 6) { g.log("log.assassinKilled", Msg.p(l), n); g.eliminate(l, null); }
        else if (n >= 4) {
          g.log("log.assassinWounded", Msg.p(l), n);
          g.removeNoBanner(l, "log.assassinCarried");
          if (g.phase == Phase.OVER) return null;
          List<Piece> us = new ArrayList<>(g.units(l.side));
          int base = g.board.baselineRow(l.side);
          us.sort(Comparator.comparingInt((Piece u) -> -Math.abs(u.hex.r - base)));   // pushed front first: the rearmost retreats first
          for (Piece u : us) g.push(new Combat.Retreat(new Combat.Seq(), u.id, 1));
          return null;
        } else if (n == 3) {
          g.log("log.assassinGrazed", Msg.p(l), n);
          if (g.board.isBaseline(l.hex, l.side)) { g.removeNoBanner(l, "log.leaderOff"); offEnemy(g, l); finish(g); return null; }
          for (Hex h : g.board.rearNeighbours(l.hex, l.side)) { Piece e = g.unitAt(h), el = g.leaderAt(h); if ((e == null || e.side == l.side) && (el == null || el.side == l.side) && !leaderBarred(g, l, h)) steps.add(h); }
          if (steps.size() == 1) { step(g, l, steps.get(0)); finish(g); return null; }
          if (!steps.isEmpty()) {
            leader = l.id;
            Decision d = g.dec(Decision.Kind.LEADER_RETREAT, l.side, "prompt.leaderEvade", Msg.p(l));
            d.hexes.addAll(steps); d.subject = l.id;
            return d;
          }
          g.log("log.leaderCannotEvade", Msg.p(l));
        } else g.log("log.assassinFails", Msg.p(l), n);
        finish(g); return null;
      }
      finish(g); return null;
    }
    @Override public boolean accept(Game g, Action a) {
      if (leader < 0 || a.type != Action.Type.LEADER_RETREAT || a.hex(0) == null || !steps.contains(a.hex(0))) return false;
      g.procs.pop();
      step(g, g.piece(leader), a.hex(0));
      finish(g);
      return true;
    }
    private static void step(Game g, Piece l, Hex h) {
      Hex from = l.hex; l.hex = h;
      g.log("log.leaderEvades", Msg.p(l), from, h);
      Piece u = g.unitAt(h); if (u != null) g.log("log.leaderAttaches", Msg.p(l), Msg.p(u));
    }
    private boolean done;
    private void finish(Game g) { if (done) return; done = true; if (endTurn && g.phase != Phase.OVER) g.endTurn(); }
  }

  // ------------------------------------------------------------------ X57 Mount Falernus: the late forces

  /** reserve: Group SIDE after=n place max=m hexes=...: at the start of each of its turns from its (n+1)th, before its card,
   *  the side may set up to m of the group's off-map units on vacant hexes of those named; the card then orders them as
   *  any other unit. */
  static List<Piece> placeable(Game g) {
    List<Piece> l = new ArrayList<>();
    if (g.epic != null || g.phase != Phase.CARD) return l;
    for (Piece p : g.pieces) {
      if (p.gone || p.hex != null || p.reserve == null || p.side != g.active) continue;
      Scenario.Reserve r = g.scenario.reserve(p.reserve);
      if (r == null || !r.place || g.sideTurns(p.side) < r.afterTurns) continue;
      int n = 0; for (String k : g.scored) if (k.startsWith("placed:" + r.group + ":" + g.turn + ":")) n++;
      if (r.max > 0 && n >= r.max) continue;
      if (r.single && g.scored.contains("placedTurn:" + g.turn)) continue;   // X34: one off-map piece a turn in all
      if (r.prev != null) { boolean wait = false; for (Piece q : g.pieces) if (r.prev.equals(q.reserve) && q.hex == null && !q.gone) wait = true; if (wait) continue; }   // X34: after group prev has all come
      if (!placeHexes(g, p).isEmpty()) l.add(p);
    }
    return l;
  }
  /** X50 (reserve ... attach): the group's leader is set only on a unit of the group set this turn, as its attached leader. */
  static List<Hex> placeHexes(Game g, Piece p) {
    Scenario.Reserve r = g.scenario.reserve(p.reserve);
    if (r == null) return new ArrayList<>();
    if (!(r.attach && p.isLeader())) return placeHexes(g, r);
    List<Hex> l = new ArrayList<>();
    for (String k : g.scored) if (k.startsWith("placed:" + r.group + ":" + g.turn + ":")) { Piece u = g.piece(Integer.parseInt(k.substring(k.lastIndexOf(':') + 1))); if (u != null && !u.isLeader() && !u.gone && u.hex != null && g.leaderAt(u.hex) == null) l.add(u.hex); }
    return l;
  }
  static List<Hex> placeHexes(Game g, Scenario.Reserve r) {
    List<Hex> l = new ArrayList<>();
    for (Hex h : r.hexes) if (g.unitAt(h) == null && g.leaderAt(h) == null && !g.board.impassable(h) && !(r.safe && g.adjacentEnemyUnit(h, r.side))) l.add(h);   // X34 safe: not next to the enemy
    return l;
  }
  static boolean canEnter(Game g) { return !placeable(g).isEmpty(); }
  /** X58 (reserve ... place must): a due group's units are all set before the card. */
  static boolean mustPlace(Game g) { for (Piece p : placeable(g)) { Scenario.Reserve r = g.scenario.reserve(p.reserve); if (r != null && r.must) return true; } return false; }
  static void enter(Game g) { g.need(canEnter(g), "err.notLegalNow"); g.push(new Enter()); }
  static final class Enter implements Game.Proc {
    int unit;
    @Override public Decision run(Game g) {
      if (unit != 0) {
        Piece p = g.piece(unit);
        Decision d = g.dec(Decision.Kind.PLACE_LEADER, g.active, "prompt.enterWhere", Msg.p(p));
        d.hexes.addAll(placeHexes(g, p)); d.subject = p.id;
        return d;
      }
      List<Piece> ok = placeable(g);
      if (ok.isEmpty()) { g.turnCards(); return null; }
      Decision d = g.dec(Decision.Kind.SELECT_PIECE, g.active, "prompt.enterWhich");
      for (Piece p : ok) d.pieces.add(p.id);
      d.options.add("PICK_LIST"); d.canDecline = !mustPlace(g);
      return d;
    }
    @Override public boolean accept(Game g, Action a) {
      if (unit == 0) {
        if (a.type == Action.Type.DECLINE) { if (mustPlace(g)) return false; g.procs.pop(); g.turnCards(); return true; }
        if (a.type != Action.Type.SELECT_PIECE) return false;
        Piece p = g.piece(a.intArg(0));
        if (p == null || !placeable(g).contains(p)) return false;
        unit = p.id; return true;
      }
      if (a.type != Action.Type.SELECT_HEX || a.hex(0) == null) return false;
      Piece p = g.piece(unit);
      Scenario.Reserve r = g.scenario.reserve(p.reserve);
      if (!placeHexes(g, p).contains(a.hex(0))) return false;
      g.scored.add("placed:" + r.group + ":" + g.turn + ":" + p.id); g.scored.add("placedTurn:" + g.turn);
      p.hex = a.hex(0); p.reserve = null; p.turnHex = p.hex;
      g.log("log.entersBefore", Msg.p(p), p.hex);
      unit = 0;
      return true;
    }
  }

  // ------------------------------------------------------------------ X66 Dasteira

  /** STEEP_CLIMB: a unit enters a hill by an ordered move only from the hex next to it, and stops there; cavalry make no
   *  momentum move on from a hill and no momentum attack from one. */
  static boolean steepClimb(Game g, Piece p, Hex h) { return h != null && p != null && !p.isLeader() && g.option("STEEP_CLIMB") && g.hill(h); }
  /** LEGION_MARCH:SIDE: that side's legions (heavy and medium infantry) ordered by any card but Double Time or Line
   *  Command may move 2 clear hexes, never starting, passing or ending next to an enemy unit (and so not battling). */
  static boolean legionMarch(Game g, Piece p) {
    if (p.isLeader() || p.hex == null || !g.option("LEGION_MARCH:" + p.side) || (p.kind != Kind.HI && p.kind != Kind.MI)) return false;
    Card c = g.cardOf(p);
    return c != null && c != Card.DOUBLE_TIME && c != Card.LINE_COMMAND && !g.adjacentEnemyUnit(p.hex, p.side) && !(marchWet(g, p, p.hex) && !marchEnterOnly(g, p));
  }
  /** RETREAT_EITHER:SIDE=army (X61 Acilius' force, behind the enemy): that army's units and leaders retreat and evade
   *  toward either edge, chosen for each retreat; once a retreat has taken its first step it keeps that direction. */
  static boolean eitherArmy(Game g, Piece u) { return u != null && u.army != null && g.option("RETREAT_EITHER:" + u.side + "=" + u.army); }
  static boolean eitherOpen(Game g, Piece u, Hex h) { return eitherArmy(g, u) && (u.retreatFrom == null || u.retreatFrom.equals(h)); }
  static Side eitherEdge(Game g, Piece u, Hex h) {
    if (!eitherArmy(g, u) || eitherOpen(g, u, h) || h == null) return null;
    return h.r > u.retreatFrom.r ? Side.BOTTOM : Side.TOP;
  }
  static boolean marchSafe(Game g, Piece p, Hex h) { return (g.board.terrain(h) == Terrain.CLEAR || g.option("LEGION_MARCH_ANY")) && !g.adjacentEnemyUnit(h, p.side) && !marchWet(g, p, h); }
  /** LEGION_MARCH_DRY:SIDE=KINDS (X63: the Roman heavy infantry): those units never march through a river hex. */
  static boolean marchWet(Game g, Piece p, Hex h) {
    if (p == null || h == null || p.isLeader()) return false;
    Terrain t = g.board.terrain(h);
    if (t != Terrain.RIVER && t != Terrain.FORDABLE_RIVER) return false;
    for (String o : g.rules()) if (o.startsWith("LEGION_MARCH_DRY:" + p.side + "=") && Arrays.asList(o.substring(o.indexOf('=') + 1).split(":")[0].split("/")).contains(p.kind.name())) return true;
    return false;
  }
  /** LEGION_MARCH_DRY:SIDE=KINDS:enter (X72): only entering a river hex bars the march; one may start in it. */
  static boolean marchEnterOnly(Game g, Piece p) {
    for (String o : g.rules()) if (o.startsWith("LEGION_MARCH_DRY:" + p.side + "=") && o.endsWith(":enter")) return true;
    return false;
  }
  /** LEADER_NEAR_FOOT:name (X63 Mithridates): from a neighbouring hex that leader supports only foot units. */
  static boolean nearFootOnly(Game g, Piece l, Piece u) { return l != null && u != null && l.name != null && !u.isLeader() && !u.kind.foot && g.option("LEADER_NEAR_FOOT:" + l.name.replace(' ', '_')); }
  /** LEADER_NEAR_COVER:name=special (X63 the Roman tribune): units of that special next to that leader cancel a sword or
   *  ignore a flag as if he were with them. The leader with the unit, or that one beside it. */
  static Piece coverLeader(Game g, Piece d) {
    Piece l = g.attachedLeader(d);
    if (l != null || d == null || d.isLeader() || d.hex == null) return l;
    for (String o : g.rules()) if (o.startsWith("LEADER_NEAR_COVER:")) {
      String name = o.substring(18, o.indexOf('=')).replace('_', ' ');
      if (!d.specialIs(o.substring(o.indexOf('=') + 1).replace('_', ' '))) continue;
      for (Hex n : g.board.neighbours(d.hex)) { Piece x = g.leaderAt(n); if (x != null && x.side == d.side && name.equalsIgnoreCase(x.name == null ? "" : x.name.replace('_', ' '))) return x; }
    }
    return null;
  }
  /** BLOODY_DRAW:SIDE=lo:hi (X63): when that side ends one of its turns on lo or more banners while the enemy has more
   *  than hi, one more enemy turn and one more of its own are played; if neither side has won by then, it is a draw. */
  static void bloodyDraw(Game g) {
    for (String o : g.rules()) if (o.startsWith("BLOODY_DRAW:")) {
      Side s = Side.valueOf(o.substring(12, o.indexOf('=')));
      String[] w = o.substring(o.indexOf('=') + 1).split(":");
      String on = null; for (String x : g.scored) if (x.startsWith("bloody:")) on = x;
      if (on != null) {
        if (g.turn >= Integer.parseInt(on.substring(7))) { g.draw = true; g.phase = Phase.OVER; g.endReason = "draw"; g.log("log.bloodyDraw"); }
        return;
      }
      if (g.active == s && g.banners(s) >= Integer.parseInt(w[0]) && g.banners(s.other()) > Integer.parseInt(w[1])) { g.scored.add("bloody:" + (g.turn + 2)); g.log("log.bloodyDrawNear", s.other(), s); }
    }
  }   // X55: LEGION_MARCH_ANY, any ground

  // ------------------------------------------------------------------ X68 Forum Gallorum

  /** WORKS_OPEN (with CAMPWORKS): the works hold no one out and stop no one; the side's foot in them, not outflanked,
   *  battle back with 1 more die and ignore the first flag; they block line of sight; an enemy unit entering one removes
   *  it (a capture: line at= the hexes). */
  static boolean worksFlag(Game g, Piece d) { return (g.option("WORKS_OPEN") || (g.option("WORKS_FLAG") && d.kind.foot)) && worksBack(g, d); }   // X67: WORKS_FLAG, closed works too
  static boolean worksSight(Game g, Hex h) { return (g.option("WORKS_OPEN") || g.option("WORKS_SIGHT")) && worksSide(g, h) != null; }   // X67: WORKS_SIGHT
  /** A dug-in works hex taken by the enemy (the scenario's works are taken by its capture: lines). */
  static void worksTaken(Game g, Piece p) {
    if (p.isLeader() || p.hex == null || !g.scored.contains("dug:" + p.hex)) return;
    Side s = worksSide(g, p.hex);
    if (s == null || s == p.side || !g.scored.add("capture:" + p.hex)) return;
    g.log("log.worksRemoved", Msg.p(p), p.hex);
  }
  /** MIRE: the reed marsh. No marsh checks; foot enter one only from the hex next to it, at the start of the move, and
   *  stop; mounted units and lone leaders pay 2 for the first marsh hex they enter and go on; Close Combat into or out of
   *  one is 3 dice at most; units in one give and receive no support; cavalry in one never evade and retreat 1 hex a flag
   *  fewer; a unit in one never attacks onto the roadway. */
  static boolean mire(Game g, Hex h) { return h != null && g.option("MIRE") && g.board.terrain(h) == Terrain.MARSH; }
  static boolean mireNoEvade(Game g, Piece d) { return !d.isLeader() && d.kind.cavalry() && mire(g, d.hex); }
  static boolean mireRoad(Game g, Hex from, Hex to) { return mire(g, from) && roadwayHex(g, to); }
  /** ROADWAY:hexes: the elevated road. It blocks line of sight; Close Combat between two of its hexes, or between one
   *  and a clear hex, is 1 die fewer. */
  static boolean roadwayHex(Game g, Hex h) {
    if (h == null) return false;
    for (String o : g.rules()) if (o.startsWith("ROADWAY:") && hexes(o.substring(8)).contains(h)) return true;
    return false;
  }
  static boolean roadway(Game g, Hex a, Hex b) {
    return (roadwayHex(g, a) || roadwayHex(g, b)) && g.board.terrain(a) == Terrain.CLEAR && g.board.terrain(b) == Terrain.CLEAR;
  }
  /** FIRST_SWORD_MISS:special: the first sword those units roll in each Close Combat or Battle Back roll misses. */
  static boolean firstSwordMiss(Game g, Piece a) { return !a.isLeader() && a.special != null && specialRule(g, a, "FIRST_SWORD_MISS:"); }
  /** PILUM_NO_SWORD:special: their pilum never hits on swords. */
  static boolean pilumNoSword(Game g, Piece a) { return !a.isLeader() && a.special != null && specialRule(g, a, "PILUM_NO_SWORD:"); }
  private static boolean specialRule(Game g, Piece a, String key) {
    for (String o : g.rules()) if (o.startsWith(key) && a.specialIs(o.substring(key.length()).replace('_', ' '))) return true;
    return false;
  }
  /** BLOCK_WIN: victory is counted in blocks: each enemy block eliminated is one, a leader LEADER_DEFAULT=n (or his
   *  LEADER_BANNERS), and BLOCK_BONUS:CAVALRY/special one more for a whole unit of those eliminated. */
  static boolean blockWin(Game g) { return g.option("BLOCK_WIN"); }
  static int blockBonus(Game g, Piece p) {
    if (p.isLeader()) return 0;
    for (String o : g.rules()) if (o.startsWith("BLOCK_BONUS:")) for (String k : o.substring(12).split("/"))
      if ((k.equals("CAVALRY") && p.kind.cavalry()) || p.specialIs(k.replace('_', ' '))) return 1;
    return 0;
  }
  static int leaderDefault(Game g) {
    for (String o : g.rules()) if (o.startsWith("LEADER_DEFAULT=")) return Integer.parseInt(o.substring(15));
    return 1;
  }
  /** DIG:SIDE=n: that side's medium infantry on a clear hex with a leader, ordered by a Section card, not next to an
   *  enemy unit and not yet moved, may dig in instead of moving and battling: a works hex there at the end of the turn
   *  (n in the game). */
  static boolean canDig(Game g, Piece p) {
    if (p == null || p.isLeader() || p.gone || p.hex == null || p.kind != Kind.MI || p.side != g.active || !p.ordered || p.moveDone || p.moved > 0 || p.battled) return false;
    int n = ruleN(g, "DIG:" + p.side, -1);
    if (n <= 0 || g.epic != null) return false;
    int used = 0; for (String k : g.scored) if (k.startsWith("dig:")) used++;
    if (used >= n) return false;
    Card c = g.cardOf(p);
    if (c == null || c.group != Card.Group.SECTION) return false;
    Piece l = g.leaderAt(p.hex);
    if (l == null || l.side != p.side) return false;
    return g.board.terrain(p.hex) == Terrain.CLEAR && worksSide(g, p.hex) == null && !g.scored.contains("dig:" + p.hex) && !g.adjacentEnemyUnit(p.hex, p.side);
  }
  static void dig(Game g, Piece p) {
    g.need(canDig(g, p), "err.cannotMove", Msg.p(p));
    g.scored.add("dig:" + p.hex);
    p.moveDone = true; p.noBattle = true;
    Piece l = g.leaderAt(p.hex); if (l != null && l.side == p.side) l.moveDone = true;
    g.log("log.digs", Msg.p(p), p.hex);
  }
  /** At the end of the turn the dug works are in place. */
  static void digDone(Game g) {
    for (String k : new ArrayList<>(g.scored)) if (k.startsWith("dig:") && !g.scored.contains("dug:" + k.substring(4))) {
      g.scored.add("dug:" + k.substring(4)); g.log("log.dugIn", k.substring(4));
    }
  }
  /** REINF_ROLL:SIDE=group:t=n/t=n...: from the side's t-th turn, a die at the start of each of its turns; 1 to n (the
   *  last t not above this turn) makes the group available. Then, instead of its card, the side may set the group's
   *  leader on a vacant hex of the group's hexes=, a unit in his hex and the rest on vacant hexes within 2 of him; those
   *  units may then Close Combat, and no card is drawn. */
  static String[] reinfRule(Game g, Side s) {
    for (String o : g.rules()) if (o.startsWith("REINF_ROLL:" + s + "=")) return o.substring(o.indexOf('=') + 1).split(":", 2);
    return null;
  }
  static boolean reinfOff(Game g, String group) { for (Piece q : g.pieces) if (group.equals(q.reserve) && q.hex == null && !q.gone) return true; return false; }
  static void reinfRoll(Game g) {
    if (g.phase == Phase.OVER) return;
    String[] r = reinfRule(g, g.active);
    if (r == null || g.scored.contains("reinfReady:" + r[0]) || !reinfOff(g, r[0])) return;
    int turn = g.sideTurns(g.active) + 1, need = 0;
    for (String x : r[1].split("/")) { String[] w = x.split("="); if (turn >= Integer.parseInt(w[0])) need = Integer.parseInt(w[1]); }
    if (need == 0) return;
    List<Face> f = g.rollDice(1);
    int n = f.get(0).ordinal() + 1;
    Game.Roll x = g.showRoll(g.active, Msg.of("roll.reinf", r[0].replace('_', ' '), need), f, -1);
    x.result = Msg.of("result.d6", n);
    if (n <= need) { g.scored.add("reinfReady:" + r[0]); g.log("log.reinfReady", g.active, r[0].replace('_', ' '), n); }
    else g.log("log.reinfNot", g.active, r[0].replace('_', ' '), n);
  }
  static boolean canReinf(Game g) {
    String[] r = reinfRule(g, g.active);
    return r != null && g.epic == null && g.phase == Phase.CARD && g.procs.isEmpty() && g.scored.contains("reinfReady:" + r[0]) && reinfOff(g, r[0]) && !reinfLeaderHexes(g, r[0]).isEmpty();
  }
  private static List<Hex> reinfLeaderHexes(Game g, String group) {
    List<Hex> l = new ArrayList<>(); Scenario.Reserve rv = g.scenario.reserve(group);
    if (rv != null) for (Hex h : rv.hexes) if (g.unitAt(h) == null && g.leaderAt(h) == null && !g.board.impassable(h)) l.add(h);
    return l;
  }
  static void reinf(Game g) {
    g.need(canReinf(g), "err.notLegalNow");
    String group = reinfRule(g, g.active)[0];
    g.played = null; g.effective = null;
    g.scored.add("nodraw:" + g.turn);
    g.log("log.reinfEnter", g.active, group.replace('_', ' '));
    g.push(new Reinf(group));
  }
  static final class Reinf implements Game.Proc {
    final String group; int leader, unit; final List<Integer> placed = new ArrayList<>();
    Reinf(String group) { this.group = group; }
    private List<Piece> off(Game g, boolean leaders) { List<Piece> l = new ArrayList<>(); for (Piece q : g.pieces) if (group.equals(q.reserve) && q.hex == null && !q.gone && q.isLeader() == leaders) l.add(q); return l; }
    private List<Hex> unitHexes(Game g) {
      List<Hex> l = new ArrayList<>(); Hex at = g.piece(leader).hex;
      if (placed.isEmpty()) { if (g.unitAt(at) == null) l.add(at); return l; }
      for (Hex h : g.board.allHexes()) if (Board.distance(at, h) <= 2 && g.board.onBoard(h) && g.unitAt(h) == null && g.leaderAt(h) == null && !g.board.impassable(h)) l.add(h);
      return l;
    }
    @Override public Decision run(Game g) {
      if (leader == 0) {
        List<Piece> ls = off(g, true);
        if (ls.isEmpty()) { finish(g); return null; }
        Piece l = ls.get(0);
        Decision d = g.dec(Decision.Kind.PLACE_LEADER, g.active, "prompt.reinfLeader", g.active, Msg.p(l));
        d.subject = l.id; d.hexes.addAll(reinfLeaderHexes(g, group));
        return d;
      }
      List<Piece> us = off(g, false);
      if (!us.isEmpty() && !unitHexes(g).isEmpty()) {
        if (unit != 0) {
          Decision d = g.dec(Decision.Kind.PLACE_LEADER, g.active, "prompt.placeUnit", g.active, Msg.p(g.piece(unit)));
          d.subject = unit; d.hexes.addAll(unitHexes(g));
          return d;
        }
        if (us.size() == 1) { unit = us.get(0).id; return run(g); }
        Decision d = g.dec(Decision.Kind.SELECT_PIECE, g.active, "prompt.reinfWhich");
        for (Piece p : us) d.pieces.add(p.id);
        d.options.add("PICK_LIST");
        return d;
      }
      for (Piece p : us) { p.reserve = null; p.gone = true; g.log("log.noRoom", Msg.p(p)); }
      finish(g);
      return null;
    }
    private void finish(Game g) {
      g.procs.pop();
      for (int id : placed) { Piece p = g.piece(id); p.ordered = true; p.moveDone = true; }
      g.phase = Phase.ORDER;
      Combat.begin(g);
    }
    @Override public boolean accept(Game g, Action a) {
      if (leader == 0) {
        if (a.type != Action.Type.SELECT_HEX || !reinfLeaderHexes(g, group).contains(a.hex(0))) return false;
        Piece l = off(g, true).get(0);
        l.hex = a.hex(0); l.turnHex = l.hex; l.reserve = null; leader = l.id;
        g.log("log.enters", Msg.p(l), l.hex);
        return true;
      }
      if (unit == 0) {
        if (a.type != Action.Type.SELECT_PIECE) return false;
        Piece p = g.piece(a.intArg(0));
        if (p == null || !off(g, false).contains(p)) return false;
        unit = p.id; return true;
      }
      if (a.type != Action.Type.SELECT_HEX || !unitHexes(g).contains(a.hex(0))) return false;
      Piece p = g.piece(unit);
      p.hex = a.hex(0); p.turnHex = p.hex; p.reserve = null; placed.add(p.id); unit = 0;
      g.log("log.enters", Msg.p(p), p.hex);
      return true;
    }
  }

  // ------------------------------------------------------------------ X64 Corduba

  /** WORKS_FLAT (with HILL_MINUS1 levels): Close Combat into or out of intact works (a camp, a rampart hex) ignores the
   *  ground's level; once taken, the level counts. */
  static boolean worksFlat(Game g, Hex a, Hex b) {
    return g.option("WORKS_FLAT") && (g.board.terrain(a) == Terrain.CAMP || g.board.hasRamparts(a) || g.board.terrain(b) == Terrain.CAMP || g.board.hasRamparts(b));
  }
  /** WORKS_FIRE_ONE: fire at a unit in a camp, or at one on a rampart hex across its rampart side, is 1 die at most. */
  static boolean fortFire1(Game g, Piece a, Piece d) {
    return g.option("WORKS_FIRE_ONE") && !d.isLeader() && d.hex != null && a.hex != null && Boolean.TRUE.equals(Combat.fortificationsProtect(g, d.hex, a.hex));
  }
  /** HOLD:SIDE=hexes:n: the side whose unit last entered one of those hexes holds n banners for it, lost when an enemy
   *  unit enters it (and won back by entering again). */
  static void hold(Game g, Piece p) {
    if (p.isLeader() || p.hex == null || g.phase == Phase.OVER) return;
    for (String o : g.rules()) if (o.startsWith("HOLD:")) {
      Side s = Side.valueOf(o.substring(5, o.indexOf('=')));
      String[] w = o.substring(o.indexOf('=') + 1).split(":");
      if (!hexes(w[0]).contains(p.hex)) continue;
      int n = w.length > 1 ? Integer.parseInt(w[1]) : 1;
      String key = "hold:" + s + ":" + p.hex;
      if (p.side == s) { if (g.scored.add(key)) { g.log("log.seizes", Msg.p(p), p.hex); for (int i = 0; i < n && g.phase != Phase.OVER; i++) g.gainBanner(s, Msg.of("banner.seize", p.hex)); } }
      else if (g.scored.remove(key)) { for (int i = 0; i < n; i++) g.loseBanner(s, "banner.seize"); g.log("log.seizeLost", s, p.hex); }
    }
  }

  // ------------------------------------------------------------------ X73 Numantia

  /** FORT_ENTRY:SIDE: that side's camps and rampart hexes are entered by the enemy only by a unit's ordered move from the
   *  hex next to them, which stops there, or by a Momentum Advance (and a capture: line removes them); the enemy never
   *  retreats or evades into or through them, and its leaders never enter them alone. */
  static Side fortSide(Game g, Hex h) {
    if (h == null) return null;
    for (String o : g.rules()) if (o.startsWith("FORT_ENTRY:") && (g.board.terrain(h) == Terrain.CAMP || g.board.hasRamparts(h))) return Side.valueOf(o.substring(11));
    return null;
  }
  static boolean fortEnemy(Game g, Piece p, Hex h) { Side s = fortSide(g, h); return s != null && p != null && p.side != s; }
  /** EL_FIRST_FLAG:SIDE: the first flag inflicted on any of that side's elephants in the game is ignored. */
  static boolean elFirstFlag(Game g, Piece d) { return !d.isLeader() && d.kind.elephant() && g.option("EL_FIRST_FLAG:" + d.side) && g.scored.add("elFirstFlag:" + d.side); }
  /** EL_HELMET_SAFE:SIDE: helmets never hit that side's elephants until the enemy's elephant panic retreat is over. */
  static boolean elHelmetSafe(Game g, Piece d) { return !d.isLeader() && d.kind.elephant() && g.option("EL_HELMET_SAFE:" + d.side) && !g.scored.contains("elPanic:" + d.side.other()); }
  /** EL_PANIC:SIDE=n: once a game that side makes a tactical retreat instead of a card: it must at the start of its first
   *  turn after an enemy elephant first attacked in Close Combat, and may from its n-th turn on. Every unit and lone
   *  leader retreats 2 or 3 hexes (the player stops after 2 or goes on), rearmost first; a unit that cannot go 2 loses a
   *  block and stays. No card is drawn. */
  static int elPanicFrom(Game g, Side s) { for (String o : g.rules()) if (o.startsWith("EL_PANIC:" + s + "=")) return Integer.parseInt(o.substring(o.indexOf('=') + 1)); return -1; }
  static boolean elPanicDue(Game g) { Side s = g.active; return elPanicFrom(g, s) > 0 && !g.scored.contains("elPanic:" + s) && g.scored.contains("elAttack:" + s.other()); }
  static boolean canElPanic(Game g) {
    Side s = g.active; int n = elPanicFrom(g, s);
    return n > 0 && g.epic == null && g.phase == Phase.CARD && g.procs.isEmpty() && !g.scored.contains("elPanic:" + s) && (elPanicDue(g) || g.sideTurns(s) + 1 >= n);
  }
  static void elPanic(Game g) {
    g.need(canElPanic(g), "err.notLegalNow");
    Side s = g.active;
    g.scored.add("elPanic:" + s); g.scored.add("nodraw:" + g.turn);
    g.played = null; g.effective = null;
    g.log("log.elPanic", s);
    List<Piece> l = new ArrayList<>();
    for (Piece p : g.own(s)) if (!p.gone && p.hex != null && (!p.isLeader() || g.unitAt(p.hex) == null)) l.add(p);
    int base = g.board.baselineRow(s);
    l.sort(Comparator.comparingInt((Piece p) -> Math.abs(p.hex.r - base)).thenComparingInt(p -> p.id));
    g.phase = Phase.COMBAT;
    g.push(new ElPanicDone());
    for (int i = l.size() - 1; i >= 0; i--) g.push(new ElPanicStep(l.get(i).id));
  }
  /** One piece's tactical retreat, worked out when its turn comes (the pieces before it may have opened or closed a way). */
  static final class ElPanicStep implements Game.Proc {
    final int id; ElPanicStep(int id) { this.id = id; }
    @Override public Decision run(Game g) {
      g.procs.remove(this);
      Piece p = g.piece(id);
      if (p.gone || p.hex == null) return null;
      if (p.isLeader()) { if (g.unitAt(p.hex) == null) g.push(new LeaderWithdraw(p.id, 3)); return null; }
      int r = Combat.retreatReach(g, p, 3);
      if (r < 2) { g.log("log.elPanicBlocked", Msg.p(p)); Piece l = g.attachedLeader(p); int lost = g.removeBlocks(p, 1, null); if (l != null && lost > 0 && g.phase != Phase.OVER) Combat.leaderCheck(g, new Combat.Seq(), l, p.gone); return null; }
      if (r == 3) g.scored.add("panicStop:" + p.id);
      g.push(new Combat.Retreat(new Combat.Seq(), p.id, r));
      return null;
    }
    @Override public boolean accept(Game g, Action a) { return false; }
  }
  /** During the tactical retreat a unit may stop after 2 hexes. */
  static boolean panicStop(Game g, Piece u, int moved) { return u != null && moved >= 2 && g.scored.contains("panicStop:" + u.id); }
  static final class ElPanicDone implements Game.Proc {
    @Override public Decision run(Game g) {
      g.procs.remove(this);
      g.scored.removeIf(k -> k.startsWith("panicStop:"));
      if (g.phase != Phase.OVER) g.endTurn();
      return null;
    }
    @Override public boolean accept(Game g, Action a) { return false; }
  }

  // ------------------------------------------------------------------ X36 Britannia (the landing)

  /** SEA:SIDE=hexes and SHORE:SIDE=hexes (X36): the sea and the coastline, that side's only. The enemy never enters,
   *  retreats or evades into either. The side's units in the sea: heavy foot only step onto a vacant shore hex next to
   *  them (the whole move); light bow foot also sail the sea, war machines only sail it; a unit on the shore moves only
   *  inland; a unit on land never moves onto the shore or the sea (it may retreat or evade onto the shore), and none
   *  retreats or evades into the sea. Leaders move freely. Close Combat into or out of the shore: 3 dice at most before
   *  the card's. The side's light foot do not fire from the shore; its leaders, light foot and war machines at sea are
   *  never fired on. */
  static Side seaSide(Game g, Hex h) { return listSide(g, "SEA:", h); }
  static Side shoreSide(Game g, Hex h) { return listSide(g, "SHORE:", h); }
  private static Side listSide(Game g, String key, Hex h) {
    if (h == null) return null;
    for (String o : g.rules()) if (o.startsWith(key)) { int e = o.indexOf('='); if (hexes(o.substring(e + 1)).contains(h)) return Side.valueOf(o.substring(key.length(), e)); }
    return null;
  }
  /** Never enterable by the enemy of the landing side (moving, retreating, evading, advancing). */
  static boolean landingBarred(Game g, Piece p, Hex h) {
    Side s = seaSide(g, h); if (s == null) s = shoreSide(g, h);
    return s != null && p != null && p.side != s;
  }
  /** A step of a move from h to n by the landing side's unit, judged by where its move began. */
  static boolean landingMoveBars(Game g, Piece p, Hex h, Hex n, int d) {
    if (p == null || p.isLeader()) return false;
    boolean sea = seaSide(g, n) == p.side, shore = shoreSide(g, n) == p.side;
    Hex start = p.hex;
    if (start == null) return false;   // an off-map unit set on the sea (its entry hexes)
    if (seaSide(g, start) == p.side) {
      if (sea) return !(p.kind == Kind.LB || p.kind.warMachine());
      if (shore) return p.kind.warMachine() || d > 0 || g.unitAt(n) != null;
      return true;
    }
    if (p.kind.warMachine()) return shoreSide(g, start) == p.side;   // a war machine landed stays on the shore (not every war machine everywhere)
    return sea || shore;   // from the shore only inland; from land never back
  }
  /** Coming ashore ends the move. */
  static boolean landingStops(Game g, Piece p, Hex h) { return p != null && !p.isLeader() && p.hex != null && seaSide(g, p.hex) == p.side && shoreSide(g, h) == p.side; }
  /** Retreats and evades never go into the sea. */
  static boolean seaRetreatBars(Game g, Piece u, Hex n) { return u != null && !u.isLeader() && seaSide(g, n) == u.side; }
  static boolean shoreCap(Game g, Hex a, Hex b) { return shoreSide(g, a) != null || shoreSide(g, b) != null; }
  /** Wet bows: the landing side's light foot never fire from the shore. */
  static boolean wetBows(Game g, Piece p) { return p != null && !p.isLeader() && p.kind.foot && p.kind.weight == Types.Weight.LIGHT && shoreSide(g, p.hex) == p.side; }
  /** Leaders, light foot and war machines at sea are never fired on by the enemy. */
  static boolean seaSafe(Game g, Piece e) { return e != null && e.hex != null && seaSide(g, e.hex) == e.side && (e.isLeader() || e.kind.warMachine() || (e.kind.foot && e.kind.weight == Types.Weight.LIGHT)); }

  /** CLIFFS with CLIFF_CLOSE (X36): Close Combat goes across a cliff side (moving, retreating, evading and advancing
   *  still do not). CLIFF_SIGHT: a cliff tile blocks the line of sight, and a unit on one is never fired on across its
   *  cliff sides, except by a war machine. */
  static boolean cliffClose(Game g, Hex a, Hex b) { return g.option("CLIFF_CLOSE") && g.cliff(a, b); }
  static boolean cliffSight(Game g, Hex h) { return g.option("CLIFF_SIGHT") && g.board.hasRamparts(h); }
  static boolean cliffShield(Game g, Piece a, Hex t) {
    if (!g.option("CLIFF_SIGHT") || a == null || a.hex == null || t == null || !g.board.hasRamparts(t) || (!a.isLeader() && a.kind.warMachine())) return false;
    Hex n = Board.distance(a.hex, t) == 1 ? a.hex : Combat.towards(g, t, a.hex);
    return n != null && g.cliff(t, n);
  }

  /** SKIRMISH:special (X36, the British chariots): instead of Close Combat the unit may skirmish an adjacent enemy (not
   *  across a cliff): 1 die (FIRE_ONE) rolled as Ranged Combat, a sword rolled again until it shows something else. */
  static boolean skirmisher(Game g, Piece a) { return a != null && !a.isLeader() && a.specialOpt(g, "SKIRMISH"); }
  static boolean skirmishing(Game g, Piece a) { return skirmisher(g, a); }
  /** NO_LONE_LEADER:special: that special unit never fires at a lone leader. */
  static boolean noLoneLeader(Game g, Piece a, Piece e) { return a != null && !a.isLeader() && e != null && e.isLeader() && g.isLoneLeader(e) && a.specialOpt(g, "NO_LONE_LEADER"); }

  // ------------------------------------------------------------------ X67 Celtiberians III (the camp of Appius Claudius)

  /** CAMP_GATES:SIDE=hexes (X67): that side's camp gates until an enemy unit enters one (a capture: line marks it taken).
   *  Close Combat and Battle Back into or out of a gate roll 1 die fewer; the side's foot in one ignore the first flag. */
  static Side campGateSide(Game g, Hex h) {
    if (h == null || g.captured(h)) return null;
    for (String o : g.rules()) if (o.startsWith("CAMP_GATES:")) { int e = o.indexOf('='); if (hexes(o.substring(e + 1)).contains(h)) return Side.valueOf(o.substring(11, e)); }
    return null;
  }
  static boolean campGateMinus(Game g, Piece a, Piece d) { return a != null && d != null && (campGateSide(g, a.hex) != null || campGateSide(g, d.hex) != null); }
  static boolean campGateFlag(Game g, Piece d) { return d != null && !d.isLeader() && d.kind.foot && campGateSide(g, d.hex) == d.side; }
  /** WORKS_STAY:SIDE=hexes (X67): the side's foot never move (ordered or by a Momentum Advance) from one of its intact
   *  works hexes into a hex outside the camp (the hexes listed). */
  static boolean worksStay(Game g, Piece p, Hex from, Hex to) {
    if (p == null || p.isLeader() || !p.kind.foot || from == null || to == null || worksSide(g, from) != p.side) return false;
    for (String o : g.rules()) if (o.startsWith("WORKS_STAY:" + p.side + "=")) return !hexes(o.substring(o.indexOf('=') + 1)).contains(to);
    return false;
  }

  // ------------------------------------------------------------------ X50 Ecnomus

  /** SECOND_CARD:SIDE=n: in each of that side's first n turns, once the first card's orders are done (moves and battles),
   *  it may play a second card from its hand; no unit or leader the first card ordered may be ordered by the second. Each
   *  card played is discarded and replaced at the end of the turn. */
  static boolean secondCardDue(Game g) {
    if (g.epic != null || g.played == null || g.phase == Phase.OVER || g.scored.contains("card2:" + g.turn) || g.hands.get(g.active).isEmpty()) return false;
    String k = "SECOND_CARD:" + g.active + "=";
    for (String o : g.rules()) if (o.startsWith(k)) return g.sideTurns(g.active) < Integer.parseInt(o.substring(k.length()));
    return false;
  }
  static void secondCard(Game g) {
    g.scored.add("card2:" + g.turn);
    for (Piece p : g.pieces) if (p.side == g.active && p.ordered) g.scored.add("ord2:" + g.turn + ":" + p.id);
    if (!g.scored.contains("freecard:" + g.turn)) g.discard.add(g.played);
    g.lastPlayed.put(g.active, g.effective != null ? g.effective : g.played);
    if (g.played == Card.I_AM_SPARTACUS && !g.option("NO_SPARTACUS_SHUFFLE")) g.reshuffleDiscards("log.spartacusReshuffle");
    g.log("log.secondCard", g.active);
    g.secondCardPhase();
  }
  /** Ordered by the turn's first card (SECOND_CARD). */
  static boolean secondUsed(Game g, Piece p) { return p != null && g.scored.contains("ord2:" + g.turn + ":" + p.id); }
  /** SURPRISE_CLOSE:SIDE=n: in that side's first n turns (before the enemy's first) its Close Combats, momentum combats and
   *  attacks on evaders roll 1 more die. */
  static boolean surpriseClose(Game g, Piece a) {
    if (a == null || a.isLeader() || g.active != a.side || g.sideTurns(a.side.other()) > 0) return false;
    String k = "SURPRISE_CLOSE:" + a.side + "=";
    for (String o : g.rules()) if (o.startsWith(k)) return g.sideTurns(a.side) < Integer.parseInt(o.substring(k.length()));
    return false;
  }
  /** CAMP_LEVEL2 (with ELEVATION): camp and rampart hexes, and captured camp hexes turned hills, are level 2. */
  static boolean campLevel2(Game g, Hex h) {
    if (!g.option("CAMP_LEVEL2")) return false;
    Terrain t = g.board.terrain(h);
    return t == Terrain.CAMP || g.board.hasRamparts(h) || (t == Terrain.HILL && g.scored.contains("capture:" + h));
  }
  /** CAMP_BACK:SIDE: that side's units battle back from a camp hex with 1 more die. */
  static boolean campBack(Game g, Piece a) { return a != null && !a.isLeader() && a.hex != null && g.board.terrain(a.hex) == Terrain.CAMP && g.option("CAMP_BACK:" + a.side); }
  /** LEVEL_BAR=CARD/CARD: infantry ordered by one of those cards may not move up or down a hill level (ELEVATION). */
  static boolean levelBar(Game g, Piece p, Hex from, Hex to) {
    if (p == null || p.isLeader() || !p.kind.foot || from == null || to == null || !elevation(g)) return false;
    Card c = g.cardOf(p);
    if (c == null) return false;
    for (String o : g.rules()) if (o.startsWith("LEVEL_BAR=") && Arrays.asList(o.substring(10).split("/")).contains(c.name())) return level(g, from) != level(g, to);
    return false;
  }
  /** SWORDS_NEAR:special=n: that special unit's fire hits on swords at a target up to n hexes away. */
  static boolean swordsNear(Game g, Piece a, Piece d) {
    if (a.isLeader() || d.isLeader() || a.special == null || a.hex == null || d.hex == null) return false;
    for (String o : g.rules()) if (o.startsWith("SWORDS_NEAR:") && a.specialIs(o.substring(12, o.indexOf('=')).replace('_', ' '))) return Board.distance(a.hex, d.hex) <= Integer.parseInt(o.substring(o.indexOf('=') + 1));
    return false;
  }
  /** FIRE_ADJ2:special: that special missile unit may fire at an adjacent enemy unit while it has 2 or more blocks. */
  static boolean fireAdj2(Game g, Piece a) { return a != null && !a.isLeader() && a.blocks >= 2 && a.specialOpt(g, "FIRE_ADJ2"); }

  // ------------------------------------------------------------------ GC05 Marathon: the Athenian run

  /** LINE_RUN:SIDE=KIND (GC05): once a game, when the side plays Line Command it may make the run: its units of that kind
   *  ordered by the card move up to 3 hexes and may still battle, with 1 die fewer in Close Combat after moving 2 or 3. */
  static Kind lineRunKind(Game g, Side s) { String k = "LINE_RUN:" + s + "="; for (String o : g.rules()) if (o.startsWith(k)) return Kind.valueOf(o.substring(k.length())); return null; }
  static boolean lineRunOffered(Game g) { return g.epic == null && g.effective == Card.LINE_COMMAND && lineRunKind(g, g.active) != null && !g.scored.contains("lineRun:" + g.active) && g.scored.add("lineRunAsked:" + g.turn); }
  static boolean lineRunning(Game g, Piece p) { return p != null && !p.isLeader() && p.side == g.active && g.scored.contains("lineRunTurn:" + g.turn) && p.kind == lineRunKind(g, p.side) && g.cardOf(p) == Card.LINE_COMMAND && !g.oneUnit(p); }
  static boolean lineRunTired(Game g, Piece a) { return lineRunning(g, a) && a.moved >= 2; }
  static final class LineRun implements Game.Proc {
    @Override public Decision run(Game g) {
      Decision d = g.dec(Decision.Kind.CARD_AS, g.active, "prompt.lineRun", g.effective);
      d.options.add("AS_PLAYED"); d.options.add("LINE_RUN");
      return d;
    }
    @Override public boolean accept(Game g, Action a) {
      if (a.type != Action.Type.RESPOND) return false;
      String o = a.arg(0);
      if (!o.equals("AS_PLAYED") && !o.equals("LINE_RUN")) return false;
      g.procs.remove(this);
      if (o.equals("LINE_RUN")) { g.scored.add("lineRun:" + g.active); g.scored.add("lineRunTurn:" + g.turn); g.log("log.lineRun", g.active); }
      if (!Orders.cardAs(g)) Orders.begin(g);
      return true;
    }
  }

  // ------------------------------------------------------------------ MM19 River Centrites

  private static void win(Game g, Side s, String key) { if (g.phase == Phase.OVER) return; g.winner = s; g.phase = Phase.OVER; g.endReason = "objective"; g.log(key, s); }
  /** WAGON_WIN:SIDE: the side wins when it destroys an enemy wagon. */
  static void wagonWin(Game g) { if (g.option("WAGON_WIN:" + g.active)) win(g, g.active, "log.wagonWin"); }
  /** CLASS_WIN:SIDE=n: the side wins once it has destroyed n enemy units of one class, light or heavy (medium count as neither). */
  static void classWin(Game g) {
    for (Side s : Side.values()) for (String o : g.rules()) if (o.startsWith("CLASS_WIN:" + s + "=")) {
      int n = Integer.parseInt(o.substring(o.indexOf('=') + 1)), light = 0, heavy = 0;
      for (Piece p : g.pieces) if (p.side != s && !p.isLeader() && p.gone) { if (p.kind.weight == Weight.LIGHT) light++; else if (p.kind.weight == Weight.HEAVY) heavy++; }
      if (light >= n || heavy >= n) win(g, s, "log.classWin");
    }
  }
  /** ESCORT_WIN:SIDE=h:l: the side wins when a turn ends with its wagon, h heavy units and l light units on the enemy's bank
   *  of the river (not in the river). */
  static void escortWin(Game g) {
    for (Side s : Side.values()) for (String o : g.rules()) if (o.startsWith("ESCORT_WIN:" + s + "=")) {
      String[] f = o.substring(o.indexOf('=') + 1).split(":");
      Set<Hex> far = g.riverBank(s.other());
      boolean wagon = false; for (Piece w : g.wagons) if (w.side == s && !w.gone && w.hex != null && far.contains(w.hex)) wagon = true;
      int heavy = 0, light = 0;
      for (Piece p : g.units(s)) if (p.hex != null && far.contains(p.hex)) { if (p.kind.weight == Weight.HEAVY) heavy++; else if (p.kind.weight == Weight.LIGHT) light++; }
      if (wagon && heavy >= Integer.parseInt(f[0]) && light >= Integer.parseInt(f[1])) win(g, s, "log.escortWin");
    }
  }
  /** RETREAT_AWAY:SIDE: the side's units retreat and evade away from the edge their attacker retreats to (MM19: the Greeks
   *  between the Armenians and the Carducians, up from the Carducians, down from the Armenians). */
  static void retreatAway(Game g, Piece d, Piece a) {
    if (d == null || a == null || d.isLeader() || !g.option("RETREAT_AWAY:" + d.side)) return;
    Side e = a.retreatTo != null ? a.retreatTo : a.side;
    d.retreatTo = e.other();
    Piece l = g.attachedLeader(d); if (l != null) l.retreatTo = e.other();
  }

  // ------------------------------------------------------------------ RH Sumerian commander chariots

  /** COMMANDER_CHARIOTS (RH01-RH08): chariots only fire (2 dice at 2 hexes, even after moving), never close or battle back;
   *  a leader on a chariot never leaves it; Line Command orders a chariot with its leader; a lone leader never joins a unit,
   *  and no unit ends its move on a lone friendly leader; a chariot with its leader that moved next to the enemy's may
   *  challenge him to the Duel of the Leaders. */
  static boolean cmdChariot(Game g, Piece p) { return p != null && !p.isLeader() && p.kind != null && p.kind.chariot() && g.option("COMMANDER_CHARIOTS"); }
  static boolean cmdLed(Game g, Piece p) { return cmdChariot(g, p) && g.attachedLeader(p) != null; }
  /** A lone leader may not end on a friendly unit; a unit may not end on a lone friendly leader. */
  static boolean cmdNoJoin(Game g, Piece p, Hex h) {
    if (!g.option("COMMANDER_CHARIOTS") || h == null || h.equals(p.hex)) return false;
    if (p.isLeader()) { Piece u = g.unitAt(h); return u != null && u.side == p.side; }
    Piece l = g.leaderAt(h); return l != null && l.side == p.side && g.unitAt(h) == null && l != g.attachedLeader(p);
  }
  static List<Hex> duelTargets(Game g, Piece a) {
    List<Hex> l = new ArrayList<>();
    if (!cmdLed(g, a) || !a.ordered || a.moved == 0 || a.battled || a.hex == null) return l;
    for (Hex n : g.board.neighbours(a.hex)) { Piece e = g.unitAt(n); if (e != null && e.side != a.side && cmdLed(g, e)) l.add(n); }
    return l;
  }
  static final class Duel implements Game.Proc {
    final int att, def; int stage; Hex vacated;
    Duel(int att, int def) { this.att = att; this.def = def; }
    @Override public Decision run(Game g) {
      Piece a = g.piece(att), d = g.piece(def);
      if (stage == 0) {
        g.log("log.duelChallenge", Msg.p(g.attachedLeader(a)), Msg.p(g.attachedLeader(d)));
        stage = Combat.evadeSteps(g, d, d.hex).isEmpty() ? 2 : 1;
        if (stage == 1) { Decision x = g.dec(Decision.Kind.CARD_AS, d.side, "prompt.duel", Msg.p(g.attachedLeader(d))); x.options.add("ACCEPT_DUEL"); x.options.add("REFUSE_DUEL"); x.subject = d.id; return x; }
        g.log("log.duelForced", Msg.p(g.attachedLeader(d)));
      }
      if (stage == 2) {
        stage = 4;
        Piece la = g.attachedLeader(a), ld = g.attachedLeader(d);
        if (la == null || ld == null || a.gone || d.gone) return null;
        List<Face> fa = g.rollDice(g.commandNow(a.side) + 1), fd = g.rollDice(g.commandNow(d.side));
        int ha = 0, hd = 0; for (Face f : fa) if (f == Face.LEADER) ha++; for (Face f : fd) if (f == Face.LEADER) hd++;
        Game.Roll ra = g.showRoll(a.side, Msg.of("roll.duel", Msg.p(la)), fa, a.id); ra.hitFaces = EnumSet.of(Face.LEADER);
        Game.Roll rd = g.showRoll(d.side, Msg.of("roll.duel", Msg.p(ld)), fd, d.id); rd.hitFaces = EnumSet.of(Face.LEADER);
        if (ha == hd) { g.log("log.duelTie", Msg.p(la), Msg.p(ld)); return null; }
        Piece wu = ha > hd ? a : d, lu = ha > hd ? d : a, ll = ha > hd ? ld : la;
        g.log("log.duelWon", Msg.p(g.attachedLeader(wu)), Msg.p(ll));
        g.eliminate(ll, null);   // the winner's banner for the leader
        if (g.phase == Phase.OVER || lu.gone) return null;
        if (wu == a) { vacated = lu.hex; stage = 3; }
        g.push(new Combat.Retreat(new Combat.Seq(), lu.id, 2));
        return null;
      }
      if (stage == 3) {
        stage = 4;
        if (a.gone || vacated == null || g.unitAt(vacated) != null || g.leaderAt(vacated) != null) { vacated = null; return null; }
        Decision x = g.dec(Decision.Kind.ADVANCE, a.side, "prompt.advance", Msg.p(a), vacated);
        x.hexes.add(vacated); x.canDecline = true; x.subject = a.id;
        return x;
      }
      return null;
    }
    @Override public boolean accept(Game g, Action x) {
      if (stage == 1 && x.type == Action.Type.RESPOND && ("ACCEPT_DUEL".equals(x.arg(0)) || "REFUSE_DUEL".equals(x.arg(0)))) {
        if ("ACCEPT_DUEL".equals(x.arg(0))) { stage = 2; g.log("log.duelAccepted", Msg.p(g.attachedLeader(g.piece(def)))); return true; }
        stage = 4; Piece d = g.piece(def);
        g.log("log.duelRefused", Msg.p(g.attachedLeader(d)));
        discard(g, d.side);
        g.push(new Combat.EvadeMove(d.id));
        return true;
      }
      if (stage == 4 && vacated != null) {
        Piece a = g.piece(att);
        if (x.type == Action.Type.DECLINE) { vacated = null; return true; }
        if (x.type == Action.Type.ADVANCE && vacated.equals(x.hex(0))) {
          Piece l = g.attachedLeader(a); Hex from = a.hex;
          a.hex = vacated; if (l != null) l.hex = vacated;
          g.log("log.moves", Msg.p(a), from, vacated); vacated = null; return true;
        }
      }
      return false;
    }
  }

  // ------------------------------------------------------------------ X45 Death of Hamilcar

  /** ROLL_ORDERS:SIDE=a,b,c,d,e,f: no cards; at the start of each turn that side rolls a six-sided die (a battle die read
   *  1 to 6) and may order that many units or leaders, anywhere (an attached leader goes with his unit free). */
  static int[] rollTable(Game g, Side s) {
    for (String o : g.rules()) if (o.startsWith("ROLL_ORDERS:" + s + "=")) { String[] f = o.substring(o.indexOf('=') + 1).split(","); int[] t = new int[6]; for (int i = 0; i < 6; i++) t[i] = Integer.parseInt(f[i]); return t; }
    return null;
  }
  static boolean rollOrdersOn(Game g, Side s) { return g.epic == null && rollTable(g, s) != null; }
  /** The turn's orders are the rolled ones (ROLL_ORDERS). */
  static boolean rollOrdering(Game g) { return g.played == null && g.effective == Card.I_AM_SPARTACUS && rollOrdersOn(g, g.active); }
  /** ROLL_FIRST:SIDE=n[:free=special][:bar=KIND/KIND][:noleaders]: in that side's first turn no roll; n orders, the units
   *  of that special unit free besides, those kinds and (noleaders) the leaders not orderable. */
  static String[] rollFirst(Game g, Side s) {
    if (g.sideTurns(s) != 0) return null;
    for (String o : g.rules()) if (o.startsWith("ROLL_FIRST:" + s + "=")) return o.substring(o.indexOf('=') + 1).split(":");
    return null;
  }
  static void rollOrders(Game g) {
    Side s = g.active; int n;
    String[] first = rollFirst(g, s);
    if (first != null) { n = Integer.parseInt(first[0]); g.log("log.rollFirst", s, n); }
    else {
      List<Face> f = g.rollDice(1); int v = f.get(0).ordinal() + 1;
      n = rollTable(g, s)[v - 1];
      Game.Roll r = g.showRoll(s, Msg.of("roll.rollOrders"), f, -1); r.result = Msg.of("result.rollOrders", n);
      g.log("log.rollOrders", s, v, n);
    }
    g.played = null; g.effective = Card.I_AM_SPARTACUS; g.command = n; g.oneUnitChoice = false; g.symbolsLeft = new int[] { 0, 0, 0, n };
    g.phase = Phase.ORDER;
    Orders.autoOrder(g);
  }
  /** The orders the pieces take: a unit 1 (a free special unit in the first turn 0), a leader ordered alone or apart 1,
   *  two leaders of a PAIR_ORDER that start together 1 between them. */
  static int rollCost(Game g, List<Piece> ord) {
    String[] first = rollFirst(g, g.active);
    String free = null; if (first != null) for (String x : first) if (x.startsWith("free=")) free = x.substring(5).replace('_', ' ');
    int n = 0; List<Piece> pairs = new ArrayList<>();
    for (Piece p : ord) {
      if (p.isLeader()) { if (pairPartner(g, p) != null && ord.contains(pairPartner(g, p)) && Objects.equals(pairPartner(g, p).turnHex, p.turnHex)) { if (pairs.contains(pairPartner(g, p))) continue; pairs.add(p); } n++; continue; }
      if (free != null && p.specialIs(free)) continue;
      n++;
    }
    return n;
  }
  static boolean rollFit(Game g, List<Piece> ord) {
    String[] first = rollFirst(g, g.active);
    if (first != null) for (Piece p : ord) {
      for (String x : first) {
        if (x.equals("noleaders") && p.isLeader()) return false;
        if (x.startsWith("bar=") && !p.isLeader() && Arrays.asList(x.substring(4).split("/")).contains(p.kind.name())) return false;
      }
    }
    return rollCost(g, ord) <= g.command;
  }
  static int rollLeft(Game g) { return g.command - rollCost(g, Orders.orderedPieces(g)); }
  /** REST_TURN:SIDE=n: from that side's (n+1)th turn, a unit or leader it ordered in its previous turn (a leader with a unit
   *  ordered then counts as ordered), or a unit with such a leader, may not be ordered. */
  static boolean rested(Game g, Piece p) {
    if (p == null || p.hex == null) return false;
    String k = "REST_TURN:" + p.side + "=";
    for (String o : g.rules()) if (o.startsWith(k)) {
      int t = g.sideTurns(p.side);
      if (t < Integer.parseInt(o.substring(k.length()))) return false;
      if (g.scored.contains("rest:" + p.id + ":" + (t - 1))) return true;
      if (!p.isLeader()) for (Piece l : leadersAt(g, p.hex)) if (l.side == p.side && g.scored.contains("rest:" + l.id + ":" + (t - 1))) return true;
      return false;
    }
    return false;
  }
  /** End of a turn: what that side ordered (REST_TURN). */
  static void restMark(Game g) {
    boolean any = false; for (String o : g.rules()) if (o.startsWith("REST_TURN:" + g.active + "=")) any = true;
    if (!any) return;
    int t = g.sideTurns(g.active);
    Set<Hex> ordHexes = new HashSet<>();
    for (Piece p : g.pieces) if (p.side == g.active && !p.gone && (p.ordered || p.detached)) { g.scored.add("rest:" + p.id + ":" + t); if (!p.isLeader() && p.hex != null) ordHexes.add(p.hex); }
    for (Piece l : g.pieces) if (l.isLeader() && l.side == g.active && !l.gone && l.hex != null && ordHexes.contains(l.hex)) g.scored.add("rest:" + l.id + ":" + t);
  }
  /** ROLL_FIRST's barred units and leaders, in the side's first turn. */
  static boolean firstBarred(Game g, Piece p) {
    String[] first = rollFirst(g, p.side);
    if (first == null || g.active != p.side) return false;
    for (String x : first) {
      if (x.equals("noleaders") && p.isLeader()) return true;
      if (x.startsWith("bar=") && !p.isLeader() && Arrays.asList(x.substring(4).split("/")).contains(p.kind.name())) return true;
    }
    return false;
  }

  /** LEADER_PAIR:SIDE=A/B/C: up to two of that side's leaders may share a hex (and a unit); the first named of those there
   *  is the one the rules see as the hex's leader (support, cancels), the other goes with him. */
  static String[] pairRank(Game g, Side s) {
    for (String o : g.rules()) if (o.startsWith("LEADER_PAIR:" + s + "=")) return o.substring(o.indexOf('=') + 1).replace('_', ' ').split("/");
    return null;
  }
  static boolean pairOn(Game g) { for (String o : g.rules()) if (o.startsWith("LEADER_PAIR:")) return true; return false; }
  static int pairIndex(String[] rank, Piece l) { if (l.name != null) for (int i = 0; i < rank.length; i++) if (rank[i].equals(l.name)) return i; return rank.length; }
  /** All the leaders on h (one, or two with LEADER_PAIR). */
  static List<Piece> leadersAt(Game g, Hex h) {
    List<Piece> l = new ArrayList<>();
    if (h != null) for (Piece p : g.pieces) if (!p.gone && p.isLeader() && h.equals(p.hex)) l.add(p);
    return l;
  }
  /** May leader (or a unit with its leaders) p end on n, where friendly leaders are (two at most)? */
  static boolean pairRoom(Game g, Piece p, Hex n) {
    if (pairRank(g, p.side) == null) return false;
    List<Piece> there = leadersAt(g, n); there.remove(p);
    for (Piece q : there) if (q.side != p.side) return false;
    int mine = p.isLeader() ? 1 : leadersAt(g, p.hex).size();
    Piece q = p.isLeader() ? pairPartner(g, p) : null;
    if (q != null && Objects.equals(q.hex, p.hex) && (q.ordered || q.detached) && (p.ordered || p.detached) && Objects.equals(q.turnHex, p.turnHex)) mine = 2;   // the pair goes together
    return !there.isEmpty() && there.size() + mine <= 2;
  }
  /** The other leaders that go with a unit (or leader) moving from h, besides the one already moved. */
  static void pairFollow(Game g, Piece u, Hex from, Hex to, Piece moved, Set<Integer> skip) {
    if (from == null || to == null || from.equals(to) || !pairOn(g)) return;
    for (Piece q : g.pieces) if (q != moved && q != u && !q.gone && q.isLeader() && q.side == u.side && from.equals(q.hex) && !q.detached && (skip == null || !skip.contains(q.id))) { q.hex = to; if (q.moveDone == false && u.moveDone) q.moveDone = true; }
  }
  /** PAIR_ORDER:A/B: those two leaders ordered together from one hex take one order and move together. */
  static Piece pairPartner(Game g, Piece l) {
    if (l == null || l.name == null) return null;
    for (String o : g.rules()) if (o.startsWith("PAIR_ORDER:")) {
      String[] n = o.substring(11).replace('_', ' ').split("/");
      String other = n[0].equals(l.name) ? n[1] : n[1].equals(l.name) ? n[0] : null;
      if (other != null) for (Piece q : g.pieces) if (q.isLeader() && !q.gone && q.side == l.side && other.equals(q.name)) return q;
    }
    return null;
  }
  /** A pair ordered together moves together: the partner follows the leader's move. */
  static void pairMove(Game g, Piece l, Hex from, Hex to, int n) {
    Piece q = pairPartner(g, l);
    if (q == null || from == null || !from.equals(q.hex) || !(q.ordered || q.detached) || !(l.ordered || l.detached) || !Objects.equals(q.turnHex, l.turnHex)) return;
    q.hex = to; q.moved += n; q.moveDone = true;
    g.log("log.moves", Msg.p(q), from, to);
  }
  /** LEADER_NO_HALT:A/B: a unit retreating or evading through a hex where only those leaders are is not stopped there. */
  static boolean noHalt(Game g, Hex h) {
    List<Piece> ls = leadersAt(g, h);
    if (ls.isEmpty()) return false;
    for (String o : g.rules()) if (o.startsWith("LEADER_NO_HALT:")) {
      List<String> n = Arrays.asList(o.substring(15).replace('_', ' ').split("/"));
      for (Piece l : ls) if (l.name == null || !n.contains(l.name)) return false;
      return true;
    }
    return false;
  }
  /** LEADER_NO_HELMET:name: that leader gives no helmet hits (he may still cancel a hit). */
  static boolean noHelmet(Game g, Piece l) { return l != null && l.name != null && g.option("LEADER_NO_HELMET:" + l.name.replace(' ', '_')); }
  /** LEADER_EVADE1:A/B: those leaders evade 1 hex, or through enemy units to the hex beyond them. */
  static boolean evadeShort(Game g, Piece l) {
    if (l == null || l.name == null) return false;
    for (String o : g.rules()) if (o.startsWith("LEADER_EVADE1:") && Arrays.asList(o.substring(14).replace('_', ' ').split("/")).contains(l.name)) return true;
    return false;
  }

  /** CLEAR_ONLY:special: those units enter, and close-combat into, clear hexes only. */
  static boolean clearOnly(Game g, Piece p, Hex h) { return p != null && !p.isLeader() && h != null && p.specialOpt(g, "CLEAR_ONLY") && g.board.terrain(h) != Terrain.CLEAR; }
  /** RED_ONLY:special: only the red (heavy) symbol hits those units, in Close Combat or Battle Back; fire never touches them. */
  static boolean redOnly(Game g, Piece d) { return d != null && !d.isLeader() && d.specialOpt(g, "RED_ONLY"); }
  /** FIRST_DICE:special=n: those units attack with n dice in their side's first turn. */
  static int firstDice(Game g, Piece a, int n) {
    if (a.isLeader() || a.special == null || g.active != a.side || g.sideTurns(a.side) != 0) return n;
    for (String o : g.rules()) if (o.startsWith("FIRST_DICE:") && a.specialIs(o.substring(11, o.indexOf('=')).replace('_', ' '))) return Integer.parseInt(o.substring(o.indexOf('=') + 1));
    return n;
  }
  /** NO_ADVANCE:special: those units never advance after combat (nor make momentum combat). */
  static boolean noAdvance(Game g, Piece a) { return a != null && !a.isLeader() && (a.specialOpt(g, "NO_ADVANCE") || refuge(g, a)); }   // X72: nor a unit in refuge
  /** PASS_THROUGH:special: friendly units may move, retreat and evade through those units' hexes (never ending there). */
  static boolean passUnit(Game g, Piece mover, Piece u) { return u != null && mover != null && u != mover && !mover.isLeader() && u.side == mover.side && u.specialOpt(g, "PASS_THROUGH"); }
  static boolean passHex(Game g, Hex h) { if (h == null) return false; for (Piece u : g.pieces) if (!u.gone && !u.isLeader() && h.equals(u.hex) && u.specialOpt(g, "PASS_THROUGH")) return true; return false; }

  /** SWOLLEN:SIDE: the river hexes (fordable river terrain) are a swollen river. Nothing retreats or evades into them and
   *  nothing advances into them; only that side's leaders and cavalry enter them, by an ordered move from the hex next to
   *  them (the move ends there; a drowning roll follows). Units in them neither battle nor battle back, and never move on
   *  to another river hex; the other side's units never enter them and close-combat into them with 1 die fewer. */
  static Side swollenSide(Game g) { for (Side s : Side.values()) if (g.option("SWOLLEN:" + s)) return s; return null; }
  static boolean swollen(Game g, Hex h) { return h != null && swollenSide(g) != null && g.board.terrain(h) == Terrain.FORDABLE_RIVER; }
  /** May p (by its ordered move from h, d hexes so far) step into n? */
  static boolean swollenBar(Game g, Piece p, Hex h, Hex n, int d) {
    if (!swollen(g, n)) return false;
    if (p.side != swollenSide(g) || !(p.isLeader() || p.kind.mounted())) return true;
    return d > 0 || p.hex == null || swollen(g, h);
  }
  static boolean inSwollen(Game g, Piece p) { return p != null && !p.isLeader() && swollen(g, p.hex); }
  /** The drowning roll on entering: DROWN:name=k, a leader drowns on k or more; cavalry lose 0 on 1, 1 on 2-4, 2 on 5, all on 6. */
  static void drown(Game g, Piece p) {
    if (p.gone || !swollen(g, p.hex)) return;
    List<Piece> who = new ArrayList<>(); if (!p.isLeader()) who.add(p); for (Piece l : leadersAt(g, p.hex)) if (l.side == p.side) who.add(l);
    for (Piece x : who) {
      if (x.gone || g.phase == Phase.OVER) continue;
      List<Face> f = g.rollDice(1); int v = f.get(0).ordinal() + 1;
      Game.Roll r = g.showRoll(x.side.other(), Msg.of("roll.drown", Msg.p(x)), f, x.id);
      if (x.isLeader()) {
        int k = 7; for (String o : g.rules()) if (x.name != null && o.startsWith("DROWN:" + x.name.replace(' ', '_') + "=")) k = Integer.parseInt(o.substring(o.indexOf('=') + 1));
        boolean dead = v >= k;
        r.result = Msg.of(dead ? "result.drowned" : "result.none");
        g.log(dead ? "log.drowns" : "log.drownSafe", Msg.p(x), v);
        if (dead) { g.scored.add("drowned:" + x.id); g.eliminate(x, null); }
      } else {
        int lose = v == 1 ? 0 : v <= 4 ? 1 : v == 5 ? 2 : x.blocks;
        r.result = Msg.of(lose == 0 ? "result.none" : "result.hits", lose, 0);
        g.log("log.drownBlocks", Msg.p(x), v, lose);
        if (lose > 0) g.removeBlocks(x, lose, null);
      }
    }
  }
  /** DROWN_BANNERS:name=n: that leader drowned gives the enemy n banners. */
  static int drownBanners(Game g, Piece l) {
    if (l.name == null || !g.scored.contains("drowned:" + l.id)) return -1;
    for (String o : g.rules()) if (o.startsWith("DROWN_BANNERS:" + l.name.replace(' ', '_') + "=")) return Integer.parseInt(o.substring(o.indexOf('=') + 1));
    return -1;
  }

  /** EXIT_LAST:name=A/B[:n]: that leader may not leave the battlefield by an exit while A or B is still on it (unless with him),
   *  nor (with :n) while more than n of his side's units would stay on it. */
  static boolean exitLast(Game g, Piece p) {
    List<Piece> going = new ArrayList<>(); if (p.hex != null) for (Piece l : leadersAt(g, p.hex)) if (l.side == p.side && (p.isLeader() ? l == p : true)) going.add(l);
    for (Piece l : going) {
      if (l.name == null) continue;
      for (String o : g.rules()) if (o.startsWith("EXIT_LAST:" + l.name.replace(' ', '_') + "=")) {
        String[] w = o.substring(o.indexOf('=') + 1).split(":");
        List<String> n = Arrays.asList(w[0].replace('_', ' ').split("/"));
        for (Piece q : g.pieces) if (q.isLeader() && !q.gone && q.hex != null && q.side == p.side && n.contains(q.name) && !going.contains(q)) return true;
        if (w.length > 1) { int left = 0; for (Piece q : g.pieces) if (!q.isLeader() && !q.gone && q.hex != null && q.side == p.side && q != p && !q.hex.equals(p.hex)) left++; if (left > Integer.parseInt(w[1])) return true; }   // :n: nor while more than n units stay
      }
    }
    return false;
  }
  /** DRAW_GONE:SIDE: if every unit and leader of that side has been eliminated or has left, and no one has won, a draw. */
  static void drawGone(Game g) {
    if (g.phase == Phase.OVER) return;
    for (Side s : Side.values()) if (g.option("DRAW_GONE:" + s)) {
      boolean any = false; for (Piece p : g.pieces) if (p.side == s && !p.gone) any = true;
      if (!any) { g.draw = true; g.phase = Phase.OVER; g.endReason = "draw"; g.log("log.exitDraw", s); }
    }
  }

  // ------------------------------------------------------------------ X26 Orchomenus

  /** BATTLE_DAYS=n: the battle is fought over n days. A day ends at the end of the turn in which the cards are reshuffled
   *  for the second time that day (an exhausted deck or I Am Spartacus). At the end of the last day the battle ends
   *  (DAY_END_WIN:SIDE: that side wins then). Between days every unit and leader is taken off and set up again
   *  (REDEPLOY), units heal (DAY_HEAL), pila are renewed, hands are discarded and all the cards reshuffled. */
  static int days(Game g) { return ruleN(g, "BATTLE_DAYS", 0); }
  static int day(Game g) { int d = 1; while (g.scored.contains("day:" + (d + 1))) d++; return d; }
  static void dayShuffle(Game g) {
    if (days(g) <= 0 || g.turn == 0 || g.phase == Phase.OVER) return;
    int d = day(g), k = 1; while (!g.scored.add("dayShuffle:" + d + ":" + k)) k++;
    if (k == 2 && g.scored.add("dayOver:" + d)) g.log("log.dayEnds", d);
  }
  static boolean dayOver(Game g) { return days(g) > 0 && g.scored.contains("dayOver:" + day(g)); }
  /** The day ends (at the end of the turn). True when the game goes on to a redeployment or has ended. */
  static boolean newDay(Game g) {
    int d = day(g);
    if (d >= days(g)) {
      for (Side s : Side.values()) if (g.option("DAY_END_WIN:" + s)) { g.winner = s; g.phase = Phase.OVER; g.endReason = "objective"; g.log("log.dayEndWin", s); return true; }
      g.draw = true; g.phase = Phase.OVER; g.endReason = "draw"; g.log("log.dayEndDraw"); return true;
    }
    g.scored.add("day:" + (d + 1));
    g.log("log.dayStarts", d + 1);
    for (Side s : Side.values()) g.scored.add("dayTurns:" + (d + 1) + ":" + s + "=" + g.sideTurns(s));
    int heal = ruleN(g, "DAY_HEAL", 0);
    for (Piece p : g.pieces) {
      if (p.gone || p.hex == null) continue;
      if (!p.isLeader() && heal > 0) {
        int h = heal; if (p.kind != null) for (String o : g.rules()) if (o.startsWith("DAY_HEAL_KIND:" + p.kind.name() + "=")) h = Integer.parseInt(o.substring(o.indexOf('=') + 1));
        int was = p.blocks; p.blocks = Math.min(p.startBlocks, p.blocks + h);
        if (p.blocks > was) g.log("log.dayHeals", Msg.p(p), p.blocks);
      }
      p.hex = null;
    }
    for (String o : g.rules()) if (o.startsWith("DAY_RETURN:")) {   // DAY_RETURN:SIDE=KIND/KIND:n: one eliminated unit of each kind comes back with n blocks
      Side s = Side.valueOf(o.substring(11, o.indexOf('=')));
      String[] w = o.substring(o.indexOf('=') + 1).split(":");
      for (String k : w[0].split("/")) for (Piece p : g.pieces) if (p.side == s && p.gone && !p.isLeader() && p.kind != null && p.kind.name().equals(k)) {
        p.gone = false; p.blocks = Math.min(p.startBlocks, Integer.parseInt(w[1])); p.hex = null; g.log("log.dayReturns", Msg.p(p), p.blocks); break;
      }
    }
    g.scored.removeIf(k -> k.startsWith("pilum:"));   // a new pilum for each legion
    if (g.hh != null) {   // hidden hands: the hands are discarded face up and every discard goes back to the service's deck
      for (Side s : Side.values()) { g.discard.addAll(g.hands.get(s)); g.hands.get(s).clear(); }
      g.reshuffleDiscards(null);
    } else {
      for (Side s : Side.values()) { g.deck.addAll(g.hands.get(s)); g.hands.get(s).clear(); }
      g.deck.addAll(g.discard); g.discard.clear();
    }
    g.log("log.dayReshuffle");
    int t, b;
    do {
      List<Face> ft = g.rollDice(1), fb = g.rollDice(1);
      t = ft.get(0).ordinal() + 1; b = fb.get(0).ordinal() + 1;
      g.showRoll(Side.TOP, Msg.of("roll.firstMove"), ft, -1); g.showRoll(Side.BOTTOM, Msg.of("roll.firstMove"), fb, -1);
      g.log("log.dayRoll", Side.TOP, t, Side.BOTTOM, b);
    } while (t == b);
    Side first = t > b ? Side.TOP : Side.BOTTOM;
    g.scored.add("redeployFirst:" + first);
    g.log("log.dayFirst", first);
    for (Piece p : g.pieces) if (!p.gone && p.hex == null && p.reserve == null) {
      Set<Hex> zone = new LinkedHashSet<>();
      for (String o : g.rules()) if (o.startsWith("REDEPLOY:" + p.side + "=") || o.startsWith("REDEPLOY_OUT:" + p.side + "=")) { String v = o.substring(o.indexOf('=') + 1); if (o.startsWith("REDEPLOY_OUT")) v = v.substring(v.indexOf(':') + 1); zone.addAll(hexes(v)); }
      if (zone.isEmpty()) continue;
      p.reserve = Scenario.PLACE; p.placeAt = zone;
      p.ordered = false; p.detached = false;
    }
    g.active = first; g.turn++;
    g.phase = Phase.CARD; g.played = null; g.effective = null;
    return false;
  }
  /** The sides that set up before the first turn, or before a new battle day (the high roller first). */
  static List<Side> placeSides(Game g) {
    for (Side s : Side.values()) if (g.scored.contains("redeployFirst:" + s) && !g.scored.contains("redeployed:" + day(g))) return Arrays.asList(s, s.other());
    if (freeSetupOn(g)) return freeSides(g);   // X31
    if (g.option("ZONE_SETUP") && !g.scenario.placeLeaders.containsAll(Arrays.asList(Side.values()))) return Arrays.asList(Side.values());   // JB21 without an order: each side in turn
    return g.scenario.placeLeaders;
  }
  /** REDEPLOY_OUT:SIDE=n:hexes: at most n of that side's units on those hexes. */
  static boolean redeployFull(Game g, Piece p, Hex h) {
    if (p.isLeader()) return false;
    for (String o : g.rules()) if (o.startsWith("REDEPLOY_OUT:" + p.side + "=")) {
      String v = o.substring(o.indexOf('=') + 1); int n = Integer.parseInt(v.substring(0, v.indexOf(':'))); Set<Hex> out = hexes(v.substring(v.indexOf(':') + 1));
      if (!out.contains(h)) return false;
      int c = 0; for (Piece q : g.units(p.side)) if (q.hex != null && out.contains(q.hex)) c++;
      return c >= n;
    }
    return false;
  }
  /** All set up again: the new day's hands are dealt. */
  static void redeployDone(Game g) {
    setupDone(g);   // X31: the end of a free set-up
    if (day(g) < 2 || !g.scored.add("redeployed:" + day(g))) return;
    for (Side s : Side.values()) {
      int n = g.commandNow(s);
      String was = g.hh == null ? null : g.hh.dealKind;
      if (g.hh != null && g.hh.freshFor(g, s)) g.hh.dealKind = ccue.engine.Hands.FRESH;   // HiddenHands.DAYS: a new hand without the cards this side keeps out
      try { for (int i = 0; i < n; i++) g.hands.get(s).add(g.hh != null ? g.drawCard(s, n - i) : g.drawCard()); }   // (hidden hands: dealt to the side's seat)
      finally { if (g.hh != null) g.hh.dealKind = was; }
    }
    startHands(g);
    int d = day(g); g.scored.removeIf(k -> k.startsWith("dayShuffle:" + d + ":"));   // the deal itself is no reshuffle
  }
  /** The side's turns played this battle day. */
  static int dayTurns(Game g, Side s) {
    int d = day(g); if (d == 1) return g.sideTurns(s);
    String k = "dayTurns:" + d + ":" + s + "=";
    for (String x : g.scored) if (x.startsWith(k)) return g.sideTurns(s) - Integer.parseInt(x.substring(k.length()));
    return g.sideTurns(s);
  }

  /** DIG_RAMPART:SIDE=KIND: that side's units of the kind, ordered by a Section card, not yet moved or battled, not next to
   *  an enemy unit and at least 3 hexes from every FORT_TRACE hex, may dig a rampart tile on their own hex instead of moving
   *  and battling; the player picks its two front sides. RAMPART_SIDE:SIDE=hexes names the other side's ramparts. */
  static boolean canDigRampart(Game g, Piece p) {
    if (p == null || p.isLeader() || p.kind == null || p.gone || p.hex == null || p.side != g.active || !p.ordered || p.moveDone || p.moved > 0 || p.battled || g.epic != null) return false;
    if (!g.option("DIG_RAMPART:" + p.side + "=" + p.kind.name())) return false;
    Card c = g.cardOf(p);
    if (c == null || c.group != Card.Group.SECTION) return false;
    if (g.board.hasRamparts(p.hex) || g.board.terrain(p.hex) != Terrain.CLEAR || g.adjacentEnemyUnit(p.hex, p.side)) return false;
    return traceDistance(g, p.hex) >= 3;
  }
  static int traceDistance(Game g, Hex h) {
    int d = 99;
    for (String o : g.rules()) if (o.startsWith("FORT_TRACE=")) for (Hex t : hexes(o.substring(11))) d = Math.min(d, Board.distance(h, t));
    return d;
  }
  static void digRampart(Game g, Piece p) {
    g.need(canDigRampart(g, p), "err.cannotMove", Msg.p(p));
    p.moveDone = true; p.noBattle = true;
    Piece l = g.leaderAt(p.hex); if (l != null && l.side == p.side) l.moveDone = true;
    g.push(new DigFace(p.id));
  }
  /** The two front sides of the new rampart: a neighbouring hex, then one of the two beside it. */
  static final class DigFace implements Game.Proc {
    final int unit; Hex first;
    DigFace(int unit) { this.unit = unit; }
    @Override public Decision run(Game g) {
      Piece p = g.piece(unit);
      if (first != null && g.board.hasRamparts(p.hex)) return null;
      Decision d = g.dec(Decision.Kind.PLACE_LEADER, p.side, first == null ? "prompt.digFront1" : "prompt.digFront2", Msg.p(p));
      d.subject = p.id;
      List<Hex> ns = g.board.neighbours(p.hex);
      if (first == null) d.hexes.addAll(ns);
      else for (Hex n : ns) if (!n.equals(first) && Board.distance(n, first) == 1) d.hexes.add(n);
      if (d.hexes.isEmpty()) { g.board.addRampart(p.hex, first); finish(g, p); return null; }
      return d;
    }
    @Override public boolean accept(Game g, Action a) {
      if (a.type != Action.Type.SELECT_HEX || !g.decision.hexes.contains(a.hex(0))) return false;
      Piece p = g.piece(unit);
      if (first == null) { first = a.hex(0); return true; }
      g.board.addRampart(p.hex, first); g.board.addRampart(p.hex, a.hex(0));
      finish(g, p);
      return true;
    }
    private void finish(Game g, Piece p) {
      g.scored.remove("capture:" + p.hex);   // a rampart dug again where one was lost may be taken again
      g.scored.add("ownRampart:" + p.side + ":" + p.hex);
      g.log("log.digsRampart", Msg.p(p), p.hex);
      traceBanners(g, p.side);
      if (g.phase != Phase.OVER) Moves.decision(g);
    }
  }
  /** Whose rampart is on h: RAMPART_SIDE:SIDE=hexes (that side's), dug ones; otherwise the other side's. Null without the option. */
  static Side rampartSide(Game g, Hex h) {
    for (Side s : Side.values()) if (g.scored.contains("ownRampart:" + s + ":" + h)) return s;
    for (String o : g.rules()) if (o.startsWith("RAMPART_SIDE:")) { Side s = Side.valueOf(o.substring(13, o.indexOf('='))); return hexes(o.substring(o.indexOf('=') + 1)).contains(h) ? s : s.other(); }
    return null;
  }
  /** TRACE_BANNERS:SIDE=n:a-b: n banners, once, for an unbroken chain of that side's ramparts, every one a to b hexes from
   *  the FORT_TRACE, from one side edge of the board to the other. */
  static void traceBanners(Game g, Side s) {
    for (String o : g.rules()) if (o.startsWith("TRACE_BANNERS:" + s + "=")) {
      if (g.scored.contains("traceWon:" + s)) return;
      String[] w = o.substring(o.indexOf('=') + 1).split(":");
      int lo = Integer.parseInt(w[1].substring(0, w[1].indexOf('-'))), hi = Integer.parseInt(w[1].substring(w[1].indexOf('-') + 1));
      Set<Hex> mine = new HashSet<>();
      for (Hex h : g.board.allHexes()) if (g.board.hasRamparts(h) && rampartSide(g, h) == s) { int d = traceDistance(g, h); if (d >= lo && d <= hi) mine.add(h); }
      Deque<Hex> q = new ArrayDeque<>(); Set<Hex> seen = new HashSet<>();
      for (Hex h : mine) if (h.c == 1) { q.add(h); seen.add(h); }
      boolean across = false;
      while (!q.isEmpty() && !across) {
        Hex h = q.poll();
        if (!g.board.onBoard(Board.parse((h.c + 1) + "," + h.r))) across = true;
        for (Hex n : g.board.neighbours(h)) if (mine.contains(n) && seen.add(n)) q.add(n);
      }
      if (!across) return;
      g.scored.add("traceWon:" + s);
      g.log("log.traceWon", s);
      for (int i = Integer.parseInt(w[0]); i > 0 && g.phase != Phase.OVER; i--) g.gainBanner(s, Msg.of("banner.trace"));
      return;
    }
  }
  /** SWORD_CLEAR:special: that special unit ignores one sword in Close Combat and Battle Back while it and its enemy are
   *  both on clear ground (no terrain tile) and it is not outflanked. */
  static boolean swordClear(Game g, Piece a, Piece d) {
    return !d.isLeader() && d.kind != null && d.specialOpt(g, "SWORD_CLEAR") && clear(g, d.hex) && clear(g, a.hex) && !outflanked(g, d);
  }
  /** NO_ATTACK_KIND:SIDE=KIND/KIND: those units never attack in Close Combat (they still battle back). */
  static boolean noClose(Game g, Piece p) {
    if (p == null || p.isLeader() || p.kind == null) return false;
    for (String o : g.rules()) if (o.startsWith("NO_ATTACK_KIND:" + p.side + "=") && Arrays.asList(o.substring(o.indexOf('=') + 1).split("/")).contains(p.kind.name())) return true;
    return false;
  }
  /** SWAMP: the marsh hexes are swamp: only light foot and leaders enter them (moving on through them), and combat into or
   *  out of them is as broken ground. */
  static boolean swamp(Game g, Hex h) { return h != null && g.option("SWAMP") && g.board.terrain(h) == Terrain.MARSH; }
  static boolean swampBars(Game g, Piece p, Hex h) { return swamp(g, h) && !p.isLeader() && p.kind != null && !(p.kind.foot && p.kind.weight == Weight.LIGHT && !p.kind.warMachine()); }

  // ------------------------------------------------------------------ X31 free set-up

  /** FREE_SETUP:SIDE[=hidden]: that side's units and leaders start off the map and its player sets them up before play,
   *  the sides in the order of these options (a hidden side's pieces stay unseen by the enemy, and their hexes unlogged,
   *  until both have set up). SETUP_ROW:SIDE=row:c1-c2:u1-u2:l1-l2: a row the side sets up in, its columns, and how many
   *  units and leaders it holds. SETUP_CAV_FLANK: no cavalry wholly in the centre section. SETUP_LEADERS_APART=n: no two
   *  of a side's leaders in one section, or within n hexes. FIRST_ROLL then decides, after the set-up, who moves first. */
  static List<Side> freeSides(Game g) {
    List<Side> l = new ArrayList<>();
    for (String o : g.rules()) if (o.startsWith("FREE_SETUP:")) { String v = o.substring(11); Side s = Side.valueOf(v.contains("=") ? v.substring(0, v.indexOf('=')) : v); if (!l.contains(s)) l.add(s); }
    return l;
  }
  static void freeSetup(Game g) {
    List<Side> sides = freeSides(g);
    if (sides.isEmpty()) return;
    g.scored.add("freeSetup");
    for (Piece p : g.pieces) if (!p.gone && p.hex != null && sides.contains(p.side)) {
      Set<Hex> zone = new LinkedHashSet<>(); for (String[] w : setupRows(g, p.side)) zone.addAll(rowHexes(g, w));
      p.hex = null; p.reserve = Scenario.PLACE; p.placeAt = zone;
      if (g.option("FREE_SETUP:" + p.side + "=hidden")) p.hidden = "setup";
    }
    g.log("log.freeSetup");
  }
  static boolean freeSetupOn(Game g) { return g.scored.contains("freeSetup") && !g.scored.contains("freeSetupDone"); }
  static List<String[]> setupRows(Game g, Side s) {
    List<String[]> l = new ArrayList<>();
    for (String o : g.rules()) if (o.startsWith("SETUP_ROW:" + s + "=")) l.add(o.substring(o.indexOf('=') + 1).split(":"));
    return l;
  }
  static int lo(String r) { return Integer.parseInt(r.substring(0, r.indexOf('-'))); }
  static int hi(String r) { return Integer.parseInt(r.substring(r.indexOf('-') + 1)); }
  static List<Hex> rowHexes(Game g, String[] w) {
    List<Hex> l = new ArrayList<>(); int r = Integer.parseInt(w[0]);
    for (int c = lo(w[1]); c <= hi(w[1]); c++) { Hex h = Board.parse(c + "," + r); if (g.board.onBoard(h)) l.add(h); }
    return l;
  }
  /** May p not be set up on h (the row counts, cavalry and leader limits, and room left for the side's other leaders)? */
  static boolean setupBars(Game g, Piece p, Hex h) {
    if (!freeSetupOn(g) || !freeSides(g).contains(p.side)) return false;
    if (setupBars1(g, p, h)) return true;
    Hex old = p.hex; p.hex = h;
    try {
      int spare = 0;
      for (Piece x : g.pieces) if (!x.isLeader() && x.side == p.side && !x.gone && x.hex == null && x.placeAt != null && Scenario.PLACE.equals(x.reserve)) spare++;
      return !leadersFit(g, p.side, spare, new int[] { 4000 });
    } finally { p.hex = old; }
  }
  /** Can the side's leaders still to set up all find legal hexes, each with a unit there or on an empty hex one of the
   *  spare units still to set up could take (a short search, given up as fitting when long)? */
  static boolean leadersFit(Game g, Side s, int spare, int[] budget) {
    Piece q = null;
    for (Piece x : g.pieces) if (x.isLeader() && x.side == s && !x.gone && x.hex == null && x.placeAt != null && Scenario.PLACE.equals(x.reserve)) { q = x; break; }
    if (q == null || --budget[0] < 0) return true;
    for (Hex h : q.placeAt) {
      Piece u = g.unitAt(h);
      boolean empty = u == null && spare > 0 && !g.board.blocked(h) && !g.board.terrain(h).impassable();
      if (!empty && (u == null || u.side != s) || g.leaderAt(h) != null || setupBars1(g, q, h)) continue;
      q.hex = h; boolean ok;
      try { ok = leadersFit(g, s, empty ? spare - 1 : spare, budget); } finally { q.hex = null; }
      if (ok) return true;
    }
    return false;
  }
  static boolean setupBars1(Game g, Piece p, Hex h) {
    List<String[]> rows = setupRows(g, p.side);
    String[] mine = null; for (String[] w : rows) if (rowHexes(g, w).contains(h)) mine = w;
    if (mine == null) return true;
    int restU = 0, restL = 0;
    for (Piece q : g.pieces) if (q != p && q.side == p.side && !q.gone && q.hex == null && Scenario.PLACE.equals(q.reserve)) { if (q.isLeader()) restL++; else restU++; }
    int needU = 0, needL = 0;
    for (String[] w : rows) {
      List<Hex> hs = rowHexes(g, w); int u = 0, l = 0;
      for (Piece q : g.pieces) if (q.side == p.side && !q.gone && q.hex != null && hs.contains(q.hex)) { if (q.isLeader()) l++; else u++; }
      if (w == mine) { if (p.isLeader()) l++; else u++; }
      if (u > hi(w[2]) || l > hi(w[3])) return true;
      needU += Math.max(0, lo(w[2]) - u); needL += Math.max(0, lo(w[3]) - l);
    }
    if (needU > restU || needL > restL) return true;
    if (!p.isLeader() && p.kind != null && p.kind.mounted() && g.option("SETUP_CAV_FLANK") && g.board.flanks(h, p.side).equals(EnumSet.of(Flank.CENTER))) return true;
    int apart = ruleN(g, "SETUP_LEADERS_APART", 0);
    if (p.isLeader() && apart >= 0) for (Piece q : g.pieces) if (q != p && q.isLeader() && q.side == p.side && !q.gone && q.hex != null) {
      if (Board.distance(q.hex, h) <= apart) return true;
      EnumSet<Flank> a = g.board.flanks(h, p.side); a.retainAll(g.board.flanks(q.hex, p.side)); if (!a.isEmpty()) return true;
    }
    return false;
  }
  /** Both sides set up: the hidden pieces are shown and logged, then FIRST_ROLL decides who moves first. */
  static void setupDone(Game g) {
    if (!g.scored.contains("freeSetup") || !g.scored.add("freeSetupDone")) return;
    for (Piece p : g.pieces) if ("setup".equals(p.hidden)) { g.shown(); p.hidden = null; if (p.hex != null) g.log("log.leaderPlaced", Msg.p(p), p.hex); }
    g.log("log.freeSetupDone");
    firstRoll(g, true);
  }

  // ------------------------------------------------------------------ KP03 Magnesia

  /** LEADER_BOTH:A/B=n: when the second of those two leaders of a side is killed, the enemy gains n more banners. */
  static void leaderPair(Game g, Piece p) {
    if (!p.isLeader() || p.name == null) return;
    for (String o : g.rules()) if (o.startsWith("LEADER_BOTH:") && o.indexOf('=') > 0) {
      String[] two = o.substring(12, o.indexOf('=')).split("/"); int n = Integer.parseInt(o.substring(o.indexOf('=') + 1));
      if (two.length != 2) continue;
      int me = p.name.contains(two[0].replace('_', ' ')) ? 0 : p.name.contains(two[1].replace('_', ' ')) ? 1 : -1;
      if (me < 0) continue;
      boolean otherDead = false;
      for (Piece q : g.pieces) if (q != p && q.isLeader() && q.side == p.side && q.gone && q.name != null && q.name.contains(two[1 - me].replace('_', ' ')) && g.scored.contains("leaderKilled:" + q.id)) otherDead = true;
      g.scored.add("leaderKilled:" + p.id);
      if (!otherDead) continue;
      for (int i = 0; i < n && g.phase() != Game.Phase.OVER; i++) g.gainBanner(p.side.other(), Msg.of("banner.leaderBoth", Msg.p(p)));
    }
  }

  /** SETUP_MOVE:a=b/c=d...: an alternate set-up (an optional rule): the pieces on each hex a, with their leaders, start on b
   *  instead (all the moves at once, so two groups may change places). */
  static void setupMove(Game g) {
    for (String o : g.rules()) if (o.startsWith("SETUP_MOVE:")) {
      Map<Piece, Hex> to = new LinkedHashMap<>();
      for (String m : o.substring(11).split("/")) { String[] f = m.split("="); Hex a = Board.parse(f[0]), b = Board.parse(f[1]); for (Piece p : g.pieces) if (!p.gone && a.equals(p.hex)) to.put(p, b); }
      for (Map.Entry<Piece, Hex> e : to.entrySet()) e.getKey().hex = e.getValue();
      g.log("log.setupMove");
    }
  }

  // ------------------------------------------------------------------ RL01 Campi Catalaunii

  /** TOKEN:special: those units are token defenders: a friendly unit may move, retreat or evade onto their hex, which
   *  removes them (no banner). (They stay put with "fixed"; CC_DICE, FIRE_ONE and BANNER_NONE set their dice and banner.) */
  static boolean token(Game g, Piece p) { return p != null && !p.isLeader() && p.special != null && p.specialOpt(g, "TOKEN"); }
  /** May unit p step onto the hex of unit u, the side's token defenders? */
  static boolean tokenFor(Game g, Piece p, Piece u) { return u != null && p != null && u != p && u.side == p.side && token(g, u) && !token(g, p) && !p.isLeader(); }
  /** Unit p arrives on h: friendly token defenders there are removed. */
  static void tokenReplaced(Game g, Piece p, Hex h) {
    if (p == null || p.isLeader() || h == null) return;
    for (Piece t : new ArrayList<>(g.pieces)) if (t != p && !t.gone && h.equals(t.hex) && tokenFor(g, p, t)) g.removeNoBanner(t, "log.tokenReplaced");
  }

  // ------------------------------------------------------------------ X34 Curio's Last Stand

  /** SAFE_END_RETREAT (X34): retreats and evasions go any way, each step a hex further from where they began, and a
   *  retreat must end, its full distance made, in a hex not next to an enemy unit (on the way it may pass beside them);
   *  a retreat that cannot is made as far as a safe end allows and the hexes short cost blocks as usual. A unit evades to
   *  a safe hex 2 hexes away, or 1 if none is open, and may not evade if neither is. A lone leader evades 1 to 3 hexes
   *  any way, each further from where he began, and may end next to the enemy. */
  static boolean safeEnd(Game g) { return g.option("SAFE_END_RETREAT"); }
  static boolean safeHex(Game g, Piece u, Hex h) { return !g.adjacentEnemyUnit(h, u.side) || (safeSteps(g) && ownCamp(g, u.side, h)); }
  /** SAFE_STEPS (X74, with SAFE_END_RETREAT): every hex of a retreat or evasion, not only the last, must be clear of the
   *  enemy, unless it is one of the side's own camp-works or camp tiles; never onto the enemy's camp-works or camp. */
  static boolean safeSteps(Game g) { return g.option("SAFE_STEPS"); }
  static Side campOwner(Game g) { for (String o : g.rules()) if (o.startsWith("CAMPWORKS:")) return Side.valueOf(o.substring(10, o.indexOf('='))); return null; }
  static boolean ownCamp(Game g, Side s, Hex h) { return worksSide(g, h) == s || (g.board.terrain(h) == Terrain.CAMP && campOwner(g) == s); }
  static boolean enemyCamp(Game g, Side s, Hex h) { return ownCamp(g, s.other(), h); }
  /** One step of a safe-end retreat or evade from h, away from the origin. */
  static List<Hex> safeStepsFrom(Game g, Piece u, Hex origin, Hex h) {
    List<Hex> l = new ArrayList<>();
    Piece led = g.attachedLeader(u);
    for (Hex n : g.board.neighbours(h)) {
      if (Board.distance(origin, n) != Board.distance(origin, h) + 1) continue;
      if (!Moves.enterable(g, u, n) || g.unitAt(n) != null || bridgeCut(g, h, n) || g.noRetreatTo(n) || g.building(n)) continue;
      if (safeSteps(g) && (!safeHex(g, u, n) || enemyCamp(g, u.side, n))) continue;   // X74: every hex clear of the enemy
      Piece ld = g.leaderAt(n);
      if (ld != null && (ld.side != u.side || (led != null && ld != led))) continue;
      l.add(n);
    }
    return l;
  }
  private static boolean safeHalts(Game g, Piece u, Hex h) {
    Piece l = g.leaderAt(h);
    return (l != null && l.side == u.side && l != g.attachedLeader(u) && !g.druid(l) && !noHalt(g, h) && !passHex(g, h)) || coastSide(g, h) != null;
  }
  /** The most hexes (at most k) a retreat from h can still make and end safe, -1 if none ends safe. */
  private static int safeLen(Game g, Piece u, Hex origin, Hex h, int k, Map<Long, Integer> memo) {
    long key = ((long) h.c * 1000 + h.r) * 100 + k;
    Integer m = memo.get(key); if (m != null) return m;
    int best = safeHex(g, u, h) && !passOnly(g, h) && !g.druid(g.leaderAt(h)) ? 0 : -1;
    if (k > 0 && !safeHalts(g, u, h)) for (Hex n : safeStepsFrom(g, u, origin, h)) { int r = safeLen(g, u, origin, n, k - 1, memo); if (r >= 0) best = Math.max(best, r + 1); }
    memo.put(key, best);
    return best;
  }
  /** The steps of a safe-end retreat with left hexes to go: those on the longest safe retreat (or, with slack, on one
   *  that many hexes shorter, the legions' optional extra hex). */
  static List<Hex> safeRetreatSteps(Game g, Piece u, Hex from, int left, int slack) {
    Hex origin = u.retreatFrom != null ? u.retreatFrom : from;
    Map<Long, Integer> memo = new HashMap<>();
    Map<Hex, Integer> val = new LinkedHashMap<>(); int best = 0;
    for (Hex n : safeStepsFrom(g, u, origin, from)) { int r = safeLen(g, u, origin, n, left - 1, memo); if (r >= 0) { val.put(n, r + 1); best = Math.max(best, r + 1); } }
    List<Hex> out = new ArrayList<>();
    if (best == 0) return out;
    int need = Math.max(1, Math.min(best, left - slack));
    for (Map.Entry<Hex, Integer> e : val.entrySet()) if (e.getValue() >= need) out.add(e.getKey());
    return out;
  }
  /** The steps from h of a safe evade that must end exactly n more hexes on (each further from the origin) clear of the
   *  enemy. */
  static List<Hex> safeEvadeSteps(Game g, Piece u, Hex origin, Hex h, int n) {
    List<Hex> l = new ArrayList<>();
    Map<Long, Integer> memo = new HashMap<>();
    for (Hex m : safeStepsFrom(g, u, origin, h)) {
      if (n == 1) { if (safeExact(g, u, origin, m, 0, memo)) l.add(m); continue; }
      if (!safeHalts(g, u, m) && safeExact(g, u, origin, m, n - 1, memo)) l.add(m);   // a leader joining ends it short
    }
    return l;
  }
  private static boolean safeExact(Game g, Piece u, Hex origin, Hex h, int k, Map<Long, Integer> memo) {
    if (k == 0) return safeHex(g, u, h) && !passOnly(g, h) && !g.druid(g.leaderAt(h));
    if (safeHalts(g, u, h)) return false;
    long key = ((long) h.c * 1000 + h.r) * 100 + k;
    Integer m = memo.get(key); if (m != null) return m == 1;
    boolean ok = false;
    for (Hex n : safeStepsFrom(g, u, origin, h)) if (safeExact(g, u, origin, n, k - 1, memo)) { ok = true; break; }
    memo.put(key, ok ? 1 : 0);
    return ok;
  }
  /** PARTHIAN_LC:special (X33): that light cavalry, evading when not outflanked and surviving, shoots 1 die at its attacker
   *  (its unit symbol hits); a flag sends it 4 hexes (if it cannot, it evades as usual and loses a block). The attacker
   *  may then advance but not battle again. */
  static boolean parthianLc(Game g, Piece p) { return p != null && !p.isLeader() && p.kind == Kind.LC && p.special != null && g.option("PARTHIAN_LC:" + p.special.replace(' ', '_')); }
  /** A lone leader's safe-end evade: 1 to 3 hexes, each further from where he began, past or onto friendly units. */
  static void safeLeaderDests(Game g, Piece l, Map<Hex, List<Hex>> dests) {
    if (l.hex == null || !safeEnd(g)) return;
    Hex origin = l.hex;
    Map<Hex, List<Hex>> seen = new HashMap<>(); seen.put(origin, new ArrayList<>());
    Deque<Hex> q = new ArrayDeque<>(); q.add(origin);
    while (!q.isEmpty()) {
      Hex h = q.poll(); List<Hex> path = seen.get(h);
      if (path.size() >= 3) continue;
      for (Hex n : g.board.neighbours(h)) {
        if (seen.containsKey(n) || Board.distance(origin, n) != path.size() + 1 || !Moves.enterable(g, l, n) || g.board.impassable(n)) continue;
        if (safeSteps(g) && enemyCamp(g, l.side, n)) continue;   // X74: never into the enemy camp
        Piece u = g.unitAt(n), ld = g.leaderAt(n);
        if ((u != null && u.side != l.side) || (ld != null && ld != l)) continue;
        List<Hex> p = new ArrayList<>(path); p.add(n); seen.put(n, p);
        dests.putIfAbsent(n, p);
        q.add(n);
      }
    }
  }
  /** TIRED_LEGION:SIDE (X34): that side's legions (heavy and medium infantry) battle back with 1 die fewer, and move only
   *  1 hex by Double Time. */
  static boolean tiredLegion(Game g, Piece p) { return p != null && !p.isLeader() && (p.kind == Kind.HI || p.kind == Kind.MI) && g.option("TIRED_LEGION:" + p.side); }
  /** LEGION_RETREAT2:SIDE (X34): that side's legions may retreat 1 hex more than the flags ask (2 for the first flag). */
  static boolean legionRetreat2(Game g, Piece p) { return p != null && !p.isLeader() && (p.kind == Kind.HI || p.kind == Kind.MI) && g.option("LEGION_RETREAT2:" + p.side); }
  /** CAV_RETURN:SIDE=KIND:n:leader[:CARD/CARD] (X34, X28): once a game, when the side plays Order Medium Troops (or
   *  the cards named; as itself or copied),
   *  before its orders it may bring back one eliminated unit of that kind at full strength, on a vacant clear hex not
   *  next to an enemy unit within n hexes of that leader, while he is on the battlefield. */
  /** ANY_EVADE_FLANKED (X28): no ANY_EVADE from a hex whose six neighbours each hold an enemy unit or are next to one. */
  static boolean hemmed(Game g, Side s, Hex h) {
    if (!g.option("OUTFLANKED") || h == null) return false;
    List<Hex> ns = g.board.neighbours(h);
    if (ns.size() < 6) return false;
    for (Hex n : ns) { Piece e = g.unitAt(n); if (!((e != null && e.side != s) || g.adjacentEnemyUnit(n, s))) return false; }
    return true;
  }
  /** The first reshuffle of the battle has been made (BATTLE_DAYS counts them). */
  static boolean shuffledOnce(Game g) { for (String k : g.scored) if (k.startsWith("dayShuffle:")) return true; return false; }
  /** EXIT_AFTER_SHUFFLE:SIDE (X28): that side's voluntary exits only after the first reshuffle. */
  static boolean exitTooEarly(Game g, Piece p) { return g.option("EXIT_AFTER_SHUFFLE:" + p.side) && !shuffledOnce(g); }
  /** EXIT_NEAR:SIDE=n (X28): until the first reshuffle that side may not move or evade (retreats may) into a hex within n
   *  hexes of its exit hexes. */
  static boolean exitNear(Game g, Piece p, Hex h) {
    if (p == null || h == null) return false;
    String k = "EXIT_NEAR:" + p.side + "=";
    for (String o : g.rules()) if (o.startsWith(k)) {
      if (shuffledOnce(g)) return false;
      int n = Integer.parseInt(o.substring(k.length()));
      for (Scenario.Exit x : g.scenario.exits) if (x.side == p.side) for (Hex e : x.hexes) if (Board.distance(e, h) <= n) return true;
    }
    return false;
  }
  static String cavReturnRule(Game g, Side s) { for (String o : g.rules()) if (o.startsWith("CAV_RETURN:" + s + "=")) return o; return null; }
  static Piece cavReturnLeader(Game g, Side s, String o) {
    String name = o.substring(o.indexOf('=') + 1).split(":")[2].replace('_', ' ');
    for (Piece l : g.pieces) if (l.isLeader() && l.side == s && !l.gone && l.hex != null && name.equals(l.name)) return l;
    return null;
  }
  static List<Piece> cavReturnable(Game g, Side s, String o) {
    List<Piece> out = new ArrayList<>();
    Kind k = Kind.valueOf(o.substring(o.indexOf('=') + 1).split(":")[0]);
    for (Piece p : g.pieces) if (p.side == s && p.gone && !p.isLeader() && p.kind == k && p.blocks == 0 && !p.wagon && !p.ship) out.add(p);
    return out;
  }
  static List<Hex> cavReturnHexes(Game g, Side s, String o) {
    List<Hex> out = new ArrayList<>();
    Piece l = cavReturnLeader(g, s, o); if (l == null) return out;
    int n = Integer.parseInt(o.substring(o.indexOf('=') + 1).split(":")[1]);
    for (Hex h : g.board.allHexes()) if (Board.distance(h, l.hex) <= n && g.board.terrain(h) == Terrain.CLEAR && g.unitAt(h) == null && g.leaderAt(h) == null && !g.adjacentEnemyUnit(h, s)) out.add(h);
    return out;
  }
  static boolean cavReturnOffered(Game g) {
    String o = cavReturnRule(g, g.active);
    if (g.epic != null || o == null || g.effective == null) return false;
    String[] f = o.substring(o.indexOf('=') + 1).split(":");
    if (f.length > 3 ? !Arrays.asList(f[3].split("/")).contains(g.effective.name()) : g.effective != Card.ORDER_MEDIUM) return false;   // X28: =HC:3:Caesar:ORDER_HEAVY/I_AM_SPARTACUS
    if ( g.scored.contains("cavReturn:" + g.active) || g.scored.contains("cavReturnAsked:" + g.turn)) return false;
    if (cavReturnable(g, g.active, o).isEmpty() || cavReturnHexes(g, g.active, o).isEmpty()) return false;
    return g.scored.add("cavReturnAsked:" + g.turn);
  }
  static final class CavReturn implements Game.Proc {
    int unit;
    @Override public Decision run(Game g) {
      String o = cavReturnRule(g, g.active);
      if (unit != 0) {
        Decision d = g.dec(Decision.Kind.PLACE_LEADER, g.active, "prompt.replaceTo", Msg.p(g.piece(unit)));
        d.hexes.addAll(cavReturnHexes(g, g.active, o)); d.subject = unit;
        return d;
      }
      Decision d = g.dec(Decision.Kind.SELECT_PIECE, g.active, "prompt.cavReturn");
      for (Piece p : cavReturnable(g, g.active, o)) d.pieces.add(p.id);
      d.canDecline = true;
      return d;
    }
    @Override public boolean accept(Game g, Action a) {
      if (unit == 0) {
        if (a.type == Action.Type.DECLINE) { finish(g); return true; }
        if (a.type != Action.Type.SELECT_PIECE || !g.decision.pieces.contains(a.intArg(0))) return false;
        unit = a.intArg(0); return true;
      }
      if (a.type != Action.Type.SELECT_HEX || !g.decision.hexes.contains(a.hex(0))) return false;
      Piece o = g.piece(unit);
      Piece n = new Piece(g.nextPieceId(), o.side, o.kind, null, o.art, a.hex(0));
      n.blocks = o.startBlocks; n.startBlocks = o.startBlocks; n.special = o.special; n.army = o.army; n.turnHex = n.hex;
      g.pieces.add(n);
      g.scored.add("cavReturn:" + o.side); g.scored.add("replaced:" + o.id);
      g.log("log.cavReturn", Msg.p(n), n.hex);
      finish(g);
      return true;
    }
    private void finish(Game g) { g.procs.remove(this); if (!Orders.cardAs(g)) Orders.begin(g); }
  }

  // ------------------------------------------------------------------ JB19 Muthul

  /** CAMP_BUILD:SIDE=n (JB19 Metellus' camp): that side may build one camp. Its enemy holds n banners from the start and
   *  loses them when the camp is built; an enemy unit on the camp at the end of the side's turn takes them back and the
   *  camp is gone for good. The site: a clear hex next to a river, a foot unit of the side in it, another foot unit and a
   *  leader of the side next to it; the side builds it by playing a Leadership card instead of ordering. */
  static String campBuildRule(Game g, Side s) { for (String o : g.rules()) if (o.startsWith("CAMP_BUILD:" + s + "=") || o.equals("CAMP_BUILD:" + s)) return o; return null; }
  static int campBuildBanners(String o) { return o.contains("=") ? Integer.parseInt(o.substring(o.indexOf('=') + 1)) : 0; }
  /** The enemy's banners held from the start (called as the game starts). */
  static void campBuildStart(Game g) {
    for (Side s : Side.values()) { String o = campBuildRule(g, s); if (o == null) continue;
      for (int i = campBuildBanners(o); i > 0; i--) g.gainBanner(s.other(), Msg.of("banner.campUnbuilt")); }
  }
  static List<Hex> campSites(Game g, Side s) {
    List<Hex> l = new ArrayList<>();
    if (campBuildRule(g, s) == null || g.scored.contains("campBuilt:" + s) || g.scored.contains("campGone:" + s)) return l;
    for (Piece u : g.units(s)) {
      if (u.hex == null || !u.kind.foot || g.board.terrain(u.hex) != Terrain.CLEAR || g.leaderAt(u.hex) != null) continue;
      boolean river = false, foot = false, leader = false;
      for (Hex n : g.board.neighbours(u.hex)) {
        Terrain t = g.board.terrain(n);
        if (t == Terrain.RIVER || t == Terrain.FORDABLE_RIVER || t == Terrain.BRIDGE) river = true;
        Piece v = g.unitAt(n); if (v != null && v.side == s && v.kind.foot) foot = true;
        Piece ld = g.leaderAt(n); if (ld != null && ld.side == s) leader = true;
      }
      if (river && foot && leader) l.add(u.hex);
    }
    return l;
  }
  static boolean campBuildOffered(Game g) {
    if (g.epic != null || g.effective == null || g.effective.group != Card.Group.LEADERSHIP) return false;
    if (campSites(g, g.active).isEmpty()) return false;
    return g.scored.add("campBuildAsked:" + g.turn);
  }
  static final class CampBuild implements Game.Proc {
    boolean where;
    @Override public Decision run(Game g) {
      if (where) { Decision d = g.dec(Decision.Kind.PLACE_LEADER, g.active, "prompt.campWhere"); d.hexes.addAll(campSites(g, g.active)); return d; }
      Decision d = g.dec(Decision.Kind.CARD_AS, g.active, "prompt.campBuild", g.effective);
      d.options.add("AS_PLAYED"); d.options.add("CAMP_BUILD");
      return d;
    }
    @Override public boolean accept(Game g, Action a) {
      List<Hex> sites = campSites(g, g.active);
      if (!where) {
        if (a.type != Action.Type.RESPOND || !(a.arg(0).equals("AS_PLAYED") || a.arg(0).equals("CAMP_BUILD"))) return false;
        if (a.arg(0).equals("AS_PLAYED")) { g.procs.remove(this); if (!Orders.cardAs(g)) Orders.begin(g); return true; }
        if (sites.size() > 1) { where = true; return true; }
        build(g, sites.get(0)); return true;
      }
      if (a.type != Action.Type.SELECT_HEX || !sites.contains(a.hex(0))) return false;
      build(g, a.hex(0)); return true;
    }
    private void build(Game g, Hex h) {
      g.procs.remove(this);
      Side s = g.active;
      g.board.setTerrain(h, Terrain.CAMP);
      g.scored.add("campBuilt:" + s); g.scored.add("campAt:" + s + ":" + h);
      g.log("log.campBuilt", s, h);
      int n = campBuildBanners(campBuildRule(g, s));
      for (int i = 0; i < n; i++) g.loseBanner(s.other(), "banner.campUnbuilt");
      if (n > 0) g.log("log.campBannersLost", s.other(), n);
      g.endTurn();
    }
  }
  /** At the end of the building side's turn: an enemy unit on the camp takes the banners back and the camp is gone. */
  static void campBuildEnd(Game g) {
    Side s = g.active; String o = campBuildRule(g, s);
    if (o == null || !g.scored.contains("campBuilt:" + s) || g.scored.contains("campGone:" + s)) return;
    for (String x : new ArrayList<>(g.scored)) if (x.startsWith("campAt:" + s + ":")) {
      Hex h = Board.parse(x.substring(("campAt:" + s + ":").length()));
      Piece u = g.unitAt(h);
      if (u == null || u.side == s) return;
      g.scored.add("campGone:" + s);
      g.board.setTerrain(h, Terrain.CLEAR);
      g.log("log.campRemoved", Msg.p(u), h);
      for (int i = campBuildBanners(o); i > 0 && g.phase != Phase.OVER; i--) g.gainBanner(s.other(), Msg.of("banner.campTaken"));
      return;
    }
  }

  /** HILL_STOP:SIDE (JB19): that side's units entering a hill by an ordered move stop there and may not battle. */
  static boolean hillStop(Game g, Piece p, Hex to) { return p != null && !p.isLeader() && to != null && g.board.terrain(to) == Terrain.HILL && g.option("HILL_STOP:" + p.side); }
  /** EL_RETREAT_FOE:SIDE (JB19): the enemy picks the path of that side's elephants' retreats. */
  static Side elephantRetreatChooser(Game g, Piece e) { return g.option("EL_RETREAT_FOE:" + e.side) ? e.side.other() : e.side; }

  // ------------------------------------------------------------------ X72 Nepheris

  /** FIRE_NEAR:SIDE=KIND:leader (X72 Scipio's horse): that side's units of that kind with the leader or next to him fire
   *  as light cavalry. */
  static boolean fireNear(Game g, Piece p) {
    if (p == null || p.isLeader() || p.hex == null || p.kind == null) return false;
    for (String o : g.rules()) if (o.startsWith("FIRE_NEAR:" + p.side + "=")) {
      String[] w = o.substring(o.indexOf('=') + 1).split(":");
      if (!p.kind.name().equals(w[0])) continue;
      for (Piece l : g.own(p.side)) if (l.isLeader() && l.name != null && l.name.equals(w[1].replace('_', ' ')) && Board.distance(l.hex, p.hex) <= 1) return true;
    }
    return false;
  }
  /** LEVEL_ROWS=a-b (X72 the plateau): every hex of those rows stands at level 1 at least (its level 2 hills at 2). */
  static int plateau(Game g, Hex h, int lv) {
    if (lv >= 1 || h == null) return lv;
    for (String o : g.rules()) if (o.startsWith("LEVEL_ROWS=")) { String v = o.substring(11); if (h.r >= lo(v) && h.r <= hi(v)) return 1; }
    return lv;
  }
  /** The level for the X57/X72 elevation rules (LEVELS): hill2 hexes 2, hills, camps and ramparts 1, the plateau rows 1. */
  static int levelOf(Game g, Hex h) { return plateau(g, h, level(g, h)); }
  /** LEVEL_SIGHT (X72): no line of sight through a hex wholly higher than the firer's. */
  static boolean levelSight(Game g, Hex from, Hex h) { return g.option("LEVEL_SIGHT") && levelOf(g, h) > levelOf(g, from); }
  /** PINNED_ARMY:SIDE=n:army (X72 the stronghold garrison): that army's units and leaders may not be ordered in the side's
   *  first n turns. */
  static boolean pinnedArmy(Game g, Piece p) {
    if (p.army == null) return false;
    for (String o : g.rules()) if (o.startsWith("PINNED_ARMY:" + p.side + "=")) {
      String[] w = o.substring(o.indexOf('=') + 1).split(":");
      if (w[1].equals(p.army) && g.sideTurns(p.side) < Integer.parseInt(w[0])) return true;
    }
    return false;
  }
  /** SETUP_WITH:leader=KIND (X72 Scipio with a medium cavalry unit): that leader is set up only with a unit of that kind. */
  static boolean setupWithBars(Game g, Piece l, Piece u) {
    if (l.name == null || u == null) return false;
    String k = "SETUP_WITH:" + l.name.replace(' ', '_') + "=";
    for (String o : g.rules()) if (o.startsWith(k)) return !u.kind.name().equals(o.substring(k.length()));
    return false;
  }

  /** RECYCLE:SIDE=group:KIND=n/KIND=n (X72 the Carthaginian units return): each unit of the side eliminated goes back to
   *  the reserve group (an "each" reserve: one order of a Section card brings it on), at full strength; of each kind named
   *  at most n come back in the game; the group's max= a turn, and at most one cavalry unit a turn. Leaders never return. */
  static String[] recycleRule(Game g, Side s) {
    for (String o : g.rules()) if (o.startsWith("RECYCLE:" + s + "=")) return o.substring(o.indexOf('=') + 1).split(":");
    return null;
  }
  static void recycle(Game g, Piece p) {
    if (p.isLeader() || p.kind == null || g.phase == Phase.OVER) return;
    String[] w = recycleRule(g, p.side);
    if (w == null) return;
    Piece n = new Piece(g.nextPieceId(), p.side, p.kind, null, p.art, null);
    n.blocks = p.startBlocks; n.startBlocks = p.startBlocks; n.noRanged = p.noRanged; n.bow = p.bow; n.special = p.special; n.reserve = w[0];
    g.pieces.add(n);
    g.scored.add("recycled:" + n.id);
    g.log("log.recycleWait", Msg.p(n));
  }
  /** May this recycled unit not come back now (its kind's game limit, or a second cavalry unit this turn)? */
  static boolean recycleBars(Game g, Piece p) {
    if (p.isLeader() || !g.scored.contains("recycled:" + p.id)) return false;
    String[] w = recycleRule(g, p.side);
    if (w == null) return false;
    int back = 0, cav = 0;
    for (Piece q : g.pieces) if (q != p && q.kind != null && g.scored.contains("recycled:" + q.id)) {
      boolean pending = q.ordered && q.hex == null && !q.gone;
      if (q.kind == p.kind && (pending || g.scored.contains("recycleCame:" + q.id))) back++;
      if (q.kind.cavalry() && (pending || g.scored.contains("recycleIn:" + g.turn + ":" + q.id))) cav++;
    }
    if (p.kind.cavalry() && cav > 0) return true;
    if (w.length > 1) for (String k : w[1].split("/")) { String[] kv = k.split("="); if (kv[0].equals(p.kind.name()) && back >= Integer.parseInt(kv[1])) return true; }
    return false;
  }
  /** Copies of the side's units eliminated since the last sweep go to the RECYCLE group (made between steps, never while
   *  the pieces are being walked). */
  static void recycleSweep(Game g) {
    for (Piece p : new ArrayList<>(g.pieces)) if (p.gone && !p.isLeader() && p.kind != null && recycleRule(g, p.side) != null && !g.scored.contains("exited:" + p.id) && g.scored.add("recycleSrc:" + p.id)) recycle(g, p);
  }
  /** A recycled unit that came on this turn: its order counts in any section. */
  static boolean anySecIn(Game g, Piece p) {
    if (g.scored.contains("recycleIn:" + g.turn + ":" + p.id)) return true;
    Scenario.Reserve r = p.reserve == null ? null : g.scenario.reserve(p.reserve);
    return r != null && r.anySec && !g.scored.contains("recycleCame:" + p.id);
  }
  /** A recycled unit comes on: noted (for the limits). */
  static void recycleCame(Game g, Piece p) {
    if (p == null || !g.scored.contains("recycled:" + p.id)) return;
    g.scored.add("recycleCame:" + p.id); g.scored.add("recycleIn:" + g.turn + ":" + p.id);
  }

  /** OCCUPY_WIN:SIDE=n:hexes (X72 the stronghold): that side wins the moment n of its units stand on those hexes. */
  static void occupyWin(Game g, Piece p) {
    if (p == null || p.isLeader() || p.hex == null || g.phase == Phase.OVER) return;
    for (String o : g.rules()) if (o.startsWith("OCCUPY_WIN:" + p.side + "=")) {
      String[] w = o.substring(o.indexOf('=') + 1).split(":", 2);
      Set<Hex> hs = hexes(w[1]);
      if (!hs.contains(p.hex)) continue;
      int n = 0; for (Piece q : g.units(p.side)) if (hs.contains(q.hex)) n++;
      if (n >= Integer.parseInt(w[0])) { g.winner = p.side; g.phase = Phase.OVER; g.endReason = "sudden-death"; g.log("log.occupyWin", p.side, n); }
    }
  }
  /** MISSION:SIDE=n:a-b (X72 the Roman mission): once n of that side's units and leaders stand in rows a to b at the end
   *  of an enemy turn, the first part is done; the side then wins when it has none left on the battlefield (all its
   *  survivors gone by its aftermission exits), unless the enemy wins first. */
  static String[] missionRule(Game g, Side s) {
    for (String o : g.rules()) if (o.startsWith("MISSION:" + s + "=")) return o.substring(o.indexOf('=') + 1).split(":");
    return null;
  }
  static boolean missionDone(Game g, Side s) { return g.scored.contains("mission:" + s); }
  static void missionCheck(Game g) {
    Side s = g.active.other(); String[] w = missionRule(g, s);
    if (w == null || missionDone(g, s) || g.phase == Phase.OVER) return;
    int n = 0; for (Piece p : g.own(s)) if (p.hex.r >= lo(w[1]) && p.hex.r <= hi(w[1])) n++;
    if (n >= Integer.parseInt(w[0])) { g.scored.add("mission:" + s); g.log("log.missionFirst", s, n); }
  }
  static void missionWin(Game g, Side s) {
    if (missionRule(g, s) == null || !missionDone(g, s) || g.phase == Phase.OVER || !g.own(s).isEmpty()) return;
    boolean out = false; for (Piece p : g.pieces) if (p.side == s && p.gone && p.hex == null && g.scored.contains("exited:" + p.id)) out = true;
    if (!out) return;
    g.winner = s; g.phase = Phase.OVER; g.endReason = "sudden-death"; g.log("log.missionWin", s);
  }

  /** REFUGE:SIDE=KIND/KIND (X72 'taken refuge'): once the side's MISSION first part is done, at the end of each of its
   *  turns (before the draw) it may declare units of those kinds on level 2 hills, not next to an enemy unit, that neither
   *  moved nor battled this turn, to have taken refuge: each gets a block back (to 4 at most). Such a unit does not move
   *  (ordered or momentum) until relieved: ordered by a Leadership card, not in the side's next turn after the
   *  declaration, it moves off and the status ends (no new declaration that turn). Enemy fire at it only from units that
   *  have not moved, 1 die; it battles back with 1 more die, ignores the first sword of a Close Combat against it, ignores
   *  every flag and is never outflanked. */
  static boolean refuge(Game g, Piece p) { return p != null && !p.isLeader() && !p.gone && p.hex != null && g.scored.contains("refuge:" + p.id); }
  static int refugeTurn(Game g, Piece p) { for (String k : g.scored) if (k.startsWith("refugeAt:" + p.id + ":")) return Integer.parseInt(k.substring(k.lastIndexOf(':') + 1)); return -99; }
  /** May the refuge unit be relieved now (ordered by a Leadership card, not in the turn right after its declaration)? */
  static boolean relievable(Game g, Piece p) {
    Card c = g.cardOf(p);
    return c != null && c.group == Card.Group.LEADERSHIP && g.turn - refugeTurn(g, p) > 2;
  }
  /** Held by its refuge: no move unless it is being relieved; never a momentum advance. */
  static boolean refugeHeld(Game g, Piece p) { return refuge(g, p) && !relievable(g, p); }
  /** The unit left its refuge hex: the status ends. */
  static void refugeLeft(Game g, Piece p) {
    if (p == null || !g.scored.contains("refuge:" + p.id)) return;
    g.scored.remove("refuge:" + p.id); g.scored.removeIf(k -> k.startsWith("refugeAt:" + p.id + ":"));
    g.scored.add("relieved:" + p.id + ":" + g.turn);
    g.log("log.refugeRelieved", Msg.p(p));
  }
  static List<Integer> refugeCandidates(Game g) {
    List<Integer> l = new ArrayList<>();
    Side s = g.active;
    String kinds = null; for (String o : g.rules()) if (o.startsWith("REFUGE:" + s + "=")) kinds = o.substring(o.indexOf('=') + 1);
    if (kinds == null || !missionDone(g, s) || g.phase == Phase.OVER) return l;
    List<String> ks = Arrays.asList(kinds.split("/"));
    for (Piece u : g.units(s)) {
      if (!ks.contains(u.kind.name()) || refuge(g, u) || u.moved > 0 || u.battled || g.scored.contains("relieved:" + u.id + ":" + g.turn)) continue;
      if (!g.scenario.hill2.contains(u.hex) || g.adjacentEnemyUnit(u.hex, s) || g.scored.contains("refugeAsk:" + g.turn + ":" + u.id)) continue;
      l.add(u.id);
    }
    return l;
  }
  static boolean refugeDue(Game g) { return g.epic == null && !g.scored.contains("refugeDone:" + g.turn) && !refugeCandidates(g).isEmpty(); }
  static final class Refuge implements Game.Proc {
    @Override public Decision run(Game g) {
      List<Integer> l = refugeCandidates(g);
      if (l.isEmpty()) { finish(g); return null; }
      Decision d = g.dec(Decision.Kind.SELECT_PIECE, g.active, "prompt.refuge");
      d.pieces.addAll(l); d.canDecline = true;
      return d;
    }
    @Override public boolean accept(Game g, Action a) {
      if (a.type == Action.Type.DECLINE) { g.procs.pop(); finish(g); return true; }
      if (a.type != Action.Type.SELECT_PIECE || !refugeCandidates(g).contains(a.intArg(0))) return false;
      Piece u = g.piece(a.intArg(0));
      g.scored.add("refugeAsk:" + g.turn + ":" + u.id);
      g.scored.add("refuge:" + u.id); g.scored.add("refugeAt:" + u.id + ":" + g.turn);
      g.log("log.refuge", Msg.p(u));
      if (u.blocks < Math.min(4, u.startBlocks)) { u.blocks++; g.log("log.rallied", Msg.p(u), u.blocks); }
      return true;
    }
    private void finish(Game g) { g.scored.add("refugeDone:" + g.turn); if (g.phase != Phase.OVER) g.endTurn(); }
  }
  // ------------------------------------------------------------------ JB17 Lesnikia (31 Dec 2026)

  /** HEDGEHOG:SIDE=hexes (JB17): that side's hedgehogs, drawn as ramparts on all six sides. They cover against sword hits as a
   *  rampart does but cancel no flag, do not hold up movement, count as works for SUPPORT_WORKS_ONLY and
   *  RAMPART_RETREAT_LOSS, and are removed once an enemy unit enters them. Null: not a hedgehog (or already removed). */
  static Side hedgehogSide(Game g, Hex h) {
    if (h == null || !g.board.hasRamparts(h)) return null;
    for (String o : g.rules()) if (o.startsWith("HEDGEHOG:") && o.indexOf('=') > 9 && hexes(o.substring(o.indexOf('=') + 1)).contains(h)) return Side.valueOf(o.substring(9, o.indexOf('=')));
    return null;
  }
  static boolean hedgehog(Game g, Hex h) { return hedgehogSide(g, h) != null; }
  /** An enemy unit entering a hedgehog removes it (JB17). */
  static void hedgehogEntered(Game g, Piece p, Hex h) {
    if (p == null || p.isLeader() || h == null) return;
    Side s = hedgehogSide(g, h);
    if (s == null || s == p.side) return;
    g.board.removeRamparts(h);
    g.log("log.hedgehogGone", Msg.p(p), h);
  }
  /** TEETH_STOP (JB17): a unit or leader moving onto a rampart hex through its front sides must start next to it and stops
   *  there (it may still battle). Hedgehogs do not hold up movement. */
  static boolean teethStop(Game g, Hex from, Hex to) {
    return from != null && to != null && g.option("TEETH_STOP") && g.board.hasRamparts(to) && !hedgehog(g, to) && g.board.rampartsBetween(to, from);
  }
  /** SUPPORT_WORKS_ONLY=SIDE/SIDE (JB17 night): units give no support (Bolster Morale), except those sides' units and leaders
   *  standing in a camp, rampart or hedgehog hex, which support every adjacent friendly unit. True: the hex h gives d none. */
  static boolean supportWorksOnly(Game g, Piece d, Hex h) {
    for (String o : g.rules()) if (o.startsWith("SUPPORT_WORKS_ONLY=")) {
      if (!Arrays.asList(o.substring(19).split("/")).contains(d.side.name())) return true;
      return !(g.board.terrain(h) == Terrain.CAMP || g.board.hasRamparts(h));
    }
    return false;
  }
  /** RAMPART_RETREAT_LOSS (JB17): a unit whose retreat or evade enters a rampart or hedgehog hex as its first hex loses a block. */
  static boolean rampartRetreatLoss(Game g, Piece u, Hex first) { return g.option("RAMPART_RETREAT_LOSS") && u != null && !u.isLeader() && first != null && g.board.hasRamparts(first); }
  /** STREAM=hexes (JB17): stream hexes, plain ground for moving; medium and heavy units in one roll 1 die fewer in Close
   *  Combat and Battle Back. */
  static boolean streamMinus(Game g, Piece a) {
    if (a == null || a.isLeader() || a.hex == null || a.kind == null || a.kind.weight == Weight.LIGHT) return false;
    for (String o : g.rules()) if (o.startsWith("STREAM=") && hexes(o.substring(7)).contains(a.hex)) return true;
    return false;
  }
  static boolean stream(Game g, Hex h) { for (String o : g.rules()) if (o.startsWith("STREAM=") && hexes(o.substring(7)).contains(h)) return true; return false; }
  /** CAMP_HOLD_WIN:SIDE=hexes (JB17): at the end of the enemy's turn, a unit of that side on one of the hexes with no enemy
   *  unit next to it wins the battle. */
  static void campHoldWin(Game g) {
    if (g.phase == Phase.OVER) return;
    Side s = g.active.other();
    for (String o : g.rules()) if (o.startsWith("CAMP_HOLD_WIN:" + s + "=")) {
      for (Hex h : hexes(o.substring(o.indexOf('=') + 1))) {
        Piece u = g.unitAt(h);
        if (u == null || u.side != s || g.adjacentEnemyUnit(h, s)) continue;
        g.winner = s; g.phase = Phase.OVER; g.endReason = "sudden-death"; g.log("log.campHoldWin", Msg.p(u)); return;
      }
    }
  }
  /** KNOCK_RAMPART:SIDE (JB17): instead of moving, one ordered legionary (heavy or medium infantry) of that side a turn, on a
   *  rampart hex (not a hedgehog), not next to an enemy unit and with its pilum still unthrown, knocks the rampart down. */
  static boolean canKnockRampart(Game g, Piece p) {
    if (p == null || p.isLeader() || p.kind == null || p.gone || p.hex == null || p.side != g.active || !p.ordered || p.moveDone || p.moved > 0 || p.battled || g.epic != null) return false;
    if (!g.option("KNOCK_RAMPART:" + p.side) || (p.kind != Kind.HI && p.kind != Kind.MI) || !pilumReady(g, p)) return false;
    if (!g.board.hasRamparts(p.hex) || hedgehog(g, p.hex) || g.adjacentEnemyUnit(p.hex, p.side)) return false;
    return !g.scored.contains("knocked:" + p.side + ":" + g.turn);
  }
  static void knockRampart(Game g, Piece p) {
    g.need(canKnockRampart(g, p), "err.cannotMove", Msg.p(p));
    p.moveDone = true;
    Piece l = g.leaderAt(p.hex); if (l != null && l.side == p.side) l.moveDone = true;
    g.board.removeRamparts(p.hex);
    g.scored.add("knocked:" + p.side + ":" + g.turn);
    g.log("log.knocksRampart", Msg.p(p), p.hex);
  }

  // ------------------------------------------------------------------ JB21 Philippi (31 Dec 2026)

  /** CRAG=hexes (JB21): impassable crags (drawn as broken ground). */
  static boolean crag(Game g, Hex h) { for (String o : g.rules()) if (o.startsWith("CRAG=") && hexes(o.substring(5)).contains(h)) return true; return false; }
  /** WORKS_BANNER:SIDE=hexes=halves[=TERRAIN] (JB21): the first unit of that side to enter one of the hexes takes the works
   *  there: their ramparts are removed, a camp becomes the terrain named (clear ground when none), and the side gains
   *  that many half banners (2 = a banner). */
  static void worksTaken(Game g, Piece p, Hex h) {
    if (p == null || p.isLeader() || h == null || g.phase == Phase.OVER) return;
    for (String o : g.rules()) if (o.startsWith("WORKS_BANNER:" + p.side + "=")) {
      String[] w = o.substring(o.indexOf('=') + 1).split("=");
      if (w.length < 2 || !hexes(w[0]).contains(h) || !g.scored.add("worksTaken:" + h)) continue;
      g.board.removeRamparts(h);
      if (g.board.terrain(h) == Terrain.CAMP) g.board.setTerrain(h, w.length > 2 ? Terrain.valueOf(w[2]) : Terrain.CLEAR);
      g.log("log.worksTaken", Msg.p(p), h);
      int halves = Integer.parseInt(w[1]);
      for (int i = 0; i < halves / 2 && g.phase != Phase.OVER; i++) g.gainBanner(p.side, Msg.of("banner.capture", h));
      if (halves % 2 == 1 && g.phase != Phase.OVER) {
        if (g.scored.remove("half:" + p.side)) g.gainBanner(p.side, Msg.of("banner.capture", h));
        else g.scored.add("half:" + p.side);
      }
      return;
    }
  }
  /** LEADER_DESPAIR:name=n (JB21, Cassius' suicide): when that leader stands alone, with no friendly unit in his hex, and
   *  an enemy unit enters a hex up to n hexes from him by an ordered move or a momentum advance, one die is rolled; on a
   *  sword he is eliminated (the enemy scores him as usual). */
  static void leaderDespair(Game g, Piece mover, Hex to) {
    if (mover == null || mover.isLeader() || to == null || g.phase == Phase.OVER) return;
    for (String o : g.rules()) if (o.startsWith("LEADER_DESPAIR:")) {
      String[] w = o.substring(15).split("=");
      String name = w[0].replace('_', ' '); int n = w.length > 1 ? Integer.parseInt(w[1]) : 2;
      for (Piece l : g.pieces) {
        if (!l.isLeader() || l.gone || l.hex == null || l.side == mover.side || !name.equals(l.name)) continue;
        Piece u = g.unitAt(l.hex);
        if (u != null && u.side == l.side) continue;
        int d = Board.distance(l.hex, to);
        if (d < 1 || d > n) continue;
        List<Face> f = g.rollDice(1);
        boolean lost = f.get(0) == Face.SWORD;
        Game.Roll r = g.showRoll(mover.side, Msg.of("roll.despair", Msg.p(l)), f, l.id);
        r.result = Msg.of(lost ? "result.despairLost" : "result.despairHolds");
        if (lost) { g.log("log.despairLost", Msg.p(l)); g.eliminate(l, null); }
        else g.log("log.despairHolds", Msg.p(l));
      }
    }
  }
  /** ZONE_SETUP (JB21): every piece with a set-up zone (zone=) starts off the battlefield and is set up there before
   *  play; pieces that need a rule (if=, the optional war machines) leave the battle when that rule is not chosen. */
  static void zoneSetup(Game g) {
    g.pieces.removeIf(p -> p.ifOpt != null && !g.option(p.ifOpt));
    if (!g.option("ZONE_SETUP")) return;
    for (Piece p : g.pieces) if (!p.gone && p.zone != null) { p.hex = null; p.reserve = Scenario.PLACE; p.placeAt = p.zone; }
    g.log("log.freeSetup");
  }
  /** SETUP_ORDER=army/army/... (JB21): the armies set up one after another in this order. */
  static List<String> setupOrder(Game g) {
    for (String o : g.rules()) if (o.startsWith("SETUP_ORDER=")) return Arrays.asList(o.substring(12).split("/"));
    return Collections.emptyList();
  }
  /** SETUP_ALONE:name (JB21: Cassius, Octavian): that leader is set up alone, with no unit in his hex. */
  static boolean leaderAlone(Game g, Piece l) { return l.isLeader() && g.option("SETUP_ALONE:" + l.name.replace(' ', '_')); }
  /** SETUP_ALONE (JB21, Octavian alone in his camp): a unit never takes the last empty hex left for a leader still to be
   *  set up alone there (with the optional war machines a unit could take the camp before him). */
  static boolean aloneLeaderBars(Game g, Piece p, Hex h) {
    if (p.isLeader()) return false;
    for (Piece l : g.pieces) {
      if (l.gone || l.hex != null || l.side != p.side || !leaderAlone(g, l) || !Scenario.PLACE.equals(l.reserve) || l.placeAt == null || !l.placeAt.contains(h)) continue;
      boolean other = false;
      for (Hex x : l.placeAt) if (!x.equals(h) && g.unitAt(x) == null && g.leaderAt(x) == null && !g.board.blocked(x) && !g.board.terrain(x).impassable()) { other = true; break; }
      if (!other) return true;
    }
    return false;
  }
  /** SETUP_MUST:SIDE=hexes=KIND/KIND (JB21: Antony's legions on the ramparts by Cassius' marsh): each of those hexes must
   *  start held by a unit of those kinds; a placement that would leave too few such units to hold them is refused. */
  static boolean setupMustBars(Game g, Piece p, Hex h) {
    if (p.isLeader()) return false;
    for (String o : g.rules()) if (o.startsWith("SETUP_MUST:" + p.side + "=")) {
      String[] w = o.substring(o.indexOf('=') + 1).split("=");
      Set<Hex> must = hexes(w[0]); Set<String> kinds = new HashSet<>(Arrays.asList(w[1].split("/")));
      int open = 0; for (Hex m : must) if (!m.equals(h) && g.unitAt(m) == null) open++;
      int left = 0;
      for (Piece q : g.pieces) if (q != p && !q.gone && q.hex == null && q.side == p.side && !q.isLeader() && Scenario.PLACE.equals(q.reserve) && kinds.contains(q.kind.name()) && q.placeAt != null && !Collections.disjoint(q.placeAt, must)) left++;
      if (must.contains(h) && !kinds.contains(p.kind.name())) return true;
      if (left < open) return true;
    }
    return false;
  }
  /** WM_SWAMP_CLEAR (JB21, the optional war machines): a war machine never enters, retreats into or sets up in a hex next to
   *  a marsh hex. */
  static boolean wmSwampBars(Game g, Piece p, Hex h) {
    if (p == null || p.isLeader() || p.kind == null || !p.kind.warMachine() || h == null || !g.option("WM_SWAMP_CLEAR")) return false;
    if (g.board.terrain(h) == Terrain.MARSH) return true;
    for (Hex n : g.board.neighbours(h)) if (g.board.terrain(n) == Terrain.MARSH) return true;
    return false;
  }
}
