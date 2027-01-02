// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.engine;
import ccue.engine.Side;
import ccue.engine.Msg;

import ccaue.engine.Board.*;
import ccaue.engine.Game.Phase;
import ccaue.engine.Types.*;
import java.util.*;

/** Ordering units and leaders with the Command card played (rule book 7 and 18). */
final class Orders {
  private Orders() {}

  // ------------------------------------------------------------------ start of the order phase

  static void begin(Game g) {
    Card c = g.effective; Side s = g.active;
    g.oneUnitChoice = false;
    if (g.scored.contains("releaseNow:" + g.turn)) { release(g, s); return; }   // JB06
    if (g.scored.contains("minMove:" + g.turn)) { g.oneUnitChoice = true; g.log("log.minMove", s); g.phase = Phase.ORDER; autoOrder(g); return; }   // JB01
    defect(g, c, s);
    switch (c) {
      case CLASH_OF_SHIELDS: {
        int n = 0;
        for (Piece u : g.units(s)) if (g.adjacentEnemyUnit(u.hex, s) && epicOk(g, u)) { u.ordered = true; n++; }
        g.log("log.clashOrders", n);
        if (n == 0) { g.noOrdersPossible(); return; }
        if (g.epic != null) { done(g); return; }
        Combat.begin(g); return;
      }
      case DARKEN_THE_SKY: {
        int n = 0;
        for (Piece u : g.units(s)) if ((u.missile() || XRules.fireNear(g, u)) && epicOk(g, u)) { u.ordered = true; n++; }
        if (n == 0 && g.option(Game.OB1) && !noneOnBoard(g, named(g, c))) { g.noOrdersPossible(); return; }   // OB1: missile units elsewhere, never 1 unit of choice
        if (n == 0) { g.oneUnitChoice = true; g.log("log.oneUnitChoice"); break; }
        g.log("log.darkenOrders", n);
        if (g.epic != null) { done(g); return; }
        Combat.begin(g); return;
      }
      case I_AM_SPARTACUS:
        if (XRules.spartacusPass(g)) { g.log("log.spartacusPass", s); g.noOrdersPossible(); return; }   // X35: the Romans play it only to pass and reshuffle
        rollSymbols(g, "roll.spartacus");
        if (diceStep(g)) { g.phase = Phase.ORDER; g.push(new DiceProc(true)); return; }   // the Overall Commander gives the dice to sections first
        break;
      case RALLY: {
        boolean leader = g.epic != null; for (Piece p : g.own(s)) if (p.isLeader()) leader = true;   // Epic Rally needs no leader
        if (!leader) { g.oneUnitChoice = true; g.log("log.oneUnitChoice"); break; }
        rollSymbols(g, "roll.rally");
        g.push(new RallyProc());
        if (diceStep(g)) g.push(new DiceProc(false));
        return;
      }
      default:
        if (needsFallback(g, c)) { g.oneUnitChoice = true; g.log("log.oneUnitChoice"); }
    }
    g.phase = Phase.ORDER;
    autoOrder(g);
  }

  /** 608 Tanagra: a unit marked defect=side/CARD/art goes over to that side when it plays that card (a Counter-Attack
   *  played as it counts), with the new side's art; it is ordered by that card (one of its orders) and stays with it. */
  static void defect(Game g, Card c, Side s) {
    for (Piece p : new ArrayList<>(g.pieces)) {
      if (p.gone || p.defect == null || p.hex == null || p.side == s) continue;
      String[] d = p.defect.split("/");
      if (d[1].equals("ROLL")) continue;   // TT03: by the roll (Game.defectRoll)
      if (Side.valueOf(d[0]) != s || c != Card.valueOf(d[1])) continue;
      Piece n = new Piece(g.nextPieceId(), s, p.kind, null, d.length > 2 ? d[2] : p.art, p.hex);   // as RV1's defection: a new piece in its place
      n.blocks = d.length > 3 && d[3].equals("full") ? p.startBlocks : p.blocks; n.startBlocks = p.startBlocks; n.turnHex = p.hex; n.special = p.special; n.ordered = true;   // MM03 ".../full": at full strength
      Piece led = g.attachedLeader(p);
      p.gone = true; p.hex = null;
      g.pieces.add(n);
      g.log("log.goesOver", Msg.p(n), s);
      if (led != null) g.push(new Combat.LeaderEvade(led.id));
    }
  }

  /**
   * As CCN UE: when every eligible unit (and lone leader) can be ordered together, they are ordered for the player. With
   * no attached leader that could be ordered to detach there is nothing to choose, so play moves on; otherwise the
   * orders stay open for the player to confirm or change. The 1-unit alternative and Leadership (a leader to choose)
   * are always left to the player.
   */
  static void autoOrder(Game g) {
    if (XRules.extraOrders(g, g.active) > 0 && g.epic == null) { orderDecisionOrEnd(g); return; }   // X55: the player gives the extra orders
    if (g.oneUnitChoice || g.effective.group == Card.Group.LEADERSHIP || flankUnit(g) != null) { orderDecision(g); return; }   // DC03: the flanking march is offered first
    if (g.effective == Card.DOUBLE_TIME && g.option(Game.EP3)) {   // EP3: just one linked group in reach is ordered whole; else the player picks
      Piece any = null;
      for (Piece p : g.own(g.active)) if (!p.ordered && !p.detached && p.hex != null && !p.isLeader() && p.kind.foot && canAdd(g, p)) { any = p; break; }
      List<Piece> grp = any == null || orderedCount(g) > 0 ? null : doubleTimeGroup(g, any);
      if (grp == null) { orderDecisionOrEnd(g); return; }
      for (Piece u : grp) u.ordered = true;
      Epic.Issue is = g.epic == null ? null : g.epic.current(g);
      if (is != null && is.widens()) g.epic.span(g, is);
      g.log("log.autoOrdered", g.active, g.effective, grp.size()); done(g); return;
    }
    List<Piece> units = new ArrayList<>(); boolean attached = false;
    Epic.Issue wi = g.epic == null ? null : g.epic.current(g);
    boolean widen = wi != null && wi.widens();   // a card that may widen: only its own section is ordered for him, and he chooses
    for (Piece p : g.own(g.active)) {
      if (p.ordered || p.detached || !canAdd(g, p)) continue;
      if (widen && !g.epic.inSecs(g, p)) continue;
      if (p.isLeader() && !g.isLoneLeader(p)) { attached = true; continue; }
      units.add(p);
    }
    boolean offChoice = false;
    for (Piece r : g.reserves(g.active)) if (!r.ordered && eachReserve(g, r) && reserveCallable(g, r) && canAdd(g, r)) offChoice = true;
    if (units.isEmpty()) { orderDecision(g); return; }
    List<Piece> done = new ArrayList<>();
    for (Piece p : units) { if (!canAdd(g, p)) break; p.ordered = true; done.add(p); }
    boolean all = done.size() == units.size();
    for (Piece w : g.wagons) if (!w.gone && w.hex != null && w.side == g.active && !w.ordered && canAdd(g, w)) all = false;   // a wagon to order: the player chooses
    if (offChoice) all = false;   // X36/X37: an off-map unit could take an order: the player chooses
    if (all) for (Piece p : g.own(g.active)) if (!p.ordered && !p.detached && canAdd(g, p) && !(p.isLeader() && !g.isLoneLeader(p)) && !(widen && !g.epic.inSecs(g, p))) all = false;
    if (!all) { for (Piece p : done) p.ordered = false; orderDecisionOrEnd(g); return; }
    if (!attached && !widen) { g.log("log.autoOrdered", g.active, g.effective, done.size()); done(g); return; }
    g.log("log.preOrdered", g.active, g.effective, done.size());
    orderDecisionOrEnd(g);
  }

  /** Line Command and Double Time order a group: a click orders the unit and the foot units linked to it (Double Time: up to 4). */
  static void orderGroup(Game g, Piece first) {
    if (g.oneUnitChoice || (g.effective != Card.LINE_COMMAND && g.effective != Card.DOUBLE_TIME) || first.isLeader() || (g.effective == Card.LINE_COMMAND && XRules.lineAny2(g, g.active))) return;
    if (g.effective == Card.DOUBLE_TIME && g.option(Game.EP3)) {   // the player picks the units, unless just one group fits
      List<Piece> grp = orderedCount(g) == 1 ? doubleTimeGroup(g, first) : null;   // a later click: the player is choosing
      if (grp == null) return;
      int n = 0; for (Piece u : grp) if (!u.ordered) { u.ordered = true; n++; }
      if (g.epic != null) { Epic.Issue is = g.epic.current(g); if (is != null && is.widens()) g.epic.span(g, is); }   // across the line: the card widens
      if (n > 0) g.log("log.groupOrdered", n);
      return;
    }
    Deque<Piece> q = new ArrayDeque<>(); Set<Integer> seen = new HashSet<>(); q.add(first); seen.add(first.id);
    // a card that may widen fills its group within the sections it now spans (the click's own section included); a
    // further section is the player's to add, unit by unit
    int added = 0;
    while (!q.isEmpty()) {
      Piece p = q.poll();
      for (Hex n : g.board.neighbours(p.hex)) {
        Piece u = g.unitAt(n);
        if (u == null || u.side != g.active || !u.kind.foot || !seen.add(u.id)) continue;
        if (!u.ordered) { if (!canAdd(g, u) || (g.epic != null && !g.epic.inSecs(g, u))) continue; u.ordered = true; added++; }
        q.add(u);
      }
    }
    if (added > 0) g.log("log.groupOrdered", added);
  }

  /**
   * EP3 (Mark, Issus Game 010: "you have to allow the player to select the linked units. only auto do it if there's just
   * exactly one group of up to four linked infantry in the section"; 19 Nov: "may split across 2 sections"): Double Time
   * orders a group by itself (when played, or at the first click) only when the foot units it may order, in every section the card can reach
   * (first included), form exactly one linked group of four or fewer that one play of the card covers. The group, or null.
   */
  static List<Piece> doubleTimeGroup(Game g, Piece first) {
    Epic.Issue is = g.epic == null ? null : g.epic.current(g);
    EnumSet<Flank> reach = is == null || is.army ? null : g.epic.reach(g);
    List<Piece> cand = new ArrayList<>();
    for (Piece u : g.units(g.active)) {
      if (u.hex == null || !u.kind.foot) continue;
      if (u != first && (u.ordered || u.detached || !epicOk(g, u))) continue;
      if (reach != null && Collections.disjoint(reach, g.board.flanks(u.hex, g.active))) continue;
      cand.add(u);
    }
    if (cand.size() > 4) return null;
    Set<Integer> seen = new HashSet<>(); Deque<Piece> q = new ArrayDeque<>(); q.add(first); seen.add(first.id);
    while (!q.isEmpty()) { Piece p = q.poll(); for (Hex n : g.board.neighbours(p.hex)) { Piece u = g.unitAt(n); if (u != null && cand.contains(u) && seen.add(u.id)) q.add(u); } }
    if (seen.size() != cand.size() || !twoSections(g, cand)) return null;
    if (is != null && !is.army) {   // one play of the card covers them all: its sections, or one of the spans it may widen to
      List<EnumSet<Flank>> plays = is.widens() ? is.spans : Collections.singletonList(is.secs);
      boolean fits = false;
      for (EnumSet<Flank> sp : plays) { boolean all = true; for (Piece u : cand) if (Collections.disjoint(sp, g.board.flanks(u.hex, g.active))) { all = false; break; } if (all) fits = true; }
      if (!fits) return null;
    }
    return cand;
  }

  /** Cards that order a kind of unit: if the side has none of them, it may order 1 unit of its choice. */
  private static boolean needsFallback(Game g, Card c) {
    if (g.option(Game.OB1) && c.inspiredFlank() == null && !(g.epic == null && g.played == Card.COUNTER_ATTACK && c == Card.LEADERSHIP_ANY)) { java.util.function.Predicate<Piece> f = named(g, c); if (f != null) return noneOnBoard(g, f); }   // OB1: the whole battlefield, in every format
    switch (c) {
      case ORDER_LIGHT: case MOVE_FIRE_MOVE: return none(g, u -> u.kind.weight == Weight.LIGHT);
      case ORDER_MEDIUM: return none(g, u -> u.kind.weight == Weight.MEDIUM);
      case ORDER_HEAVY: return none(g, u -> u.kind.weight == Weight.HEAVY);
      case ORDER_MOUNTED: case MOUNTED_CHARGE: return none(g, u -> u.kind.mounted() || u.hoplite);   // hoplites count (Hoplite Infantry rule)
      case DOUBLE_TIME: return none(g, u -> u.kind.foot && !XRules.noDoubleTime(g, u));
      case LINE_COMMAND: return !XRules.lineAny2(g, g.active) && none(g, u -> u.kind.foot || XRules.cmdLed(g, u));
      case LEADERSHIP_ANY: case INSPIRED_LEFT: case INSPIRED_CENTER: case INSPIRED_RIGHT: return leadershipLeaders(g).isEmpty();
      default: return false;
    }
  }
  /** The units a card names ("if you have none of them, order 1 unit of your choice"), or null: the card names none, or
   *  (Line Command) can order any 2 units here. The Leadership cards are left out: their printed "or order one unit of
   *  your choice" is a plain choice, always offered (Mark, 30 Dec 2026: "only if printed on the card as an option"). */
  static java.util.function.Predicate<Piece> named(Game g, Card c) {
    switch (c) {
      case ORDER_LIGHT: case MOVE_FIRE_MOVE: return u -> !u.isLeader() && u.kind != null && u.kind.weight == Weight.LIGHT;
      case ORDER_MEDIUM: return u -> !u.isLeader() && u.kind != null && u.kind.weight == Weight.MEDIUM;
      case ORDER_HEAVY: return u -> !u.isLeader() && u.kind != null && u.kind.weight == Weight.HEAVY;
      case ORDER_MOUNTED: case MOUNTED_CHARGE: return u -> !u.isLeader() && u.kind != null && (u.kind.mounted() || u.hoplite);
      case DOUBLE_TIME: return u -> !u.isLeader() && u.kind != null && u.kind.foot && !XRules.noDoubleTime(g, u);
      case LINE_COMMAND: return XRules.lineAny2(g, g.active) ? null : u -> !u.isLeader() && u.kind != null && (u.kind.foot || XRules.cmdLed(g, u));
      case DARKEN_THE_SKY: return u -> !u.isLeader() && (u.missile() || XRules.fireNear(g, u));
      default: return null;
    }
  }
  /** None of these on the battlefield for the active side (any section). */
  static boolean noneOnBoard(Game g, java.util.function.Predicate<Piece> f) { for (Piece u : g.own(g.active)) if (u.hex != null && !u.gone && f.test(u)) return false; return true; }
  private static boolean none(Game g, java.util.function.Predicate<Piece> f) { for (Piece u : g.units(g.active)) if (f.test(u) && epicOk(g, u)) return false; return true; }
  /** Epic: the piece is in the sections of the card being issued (always true in the standard game). */
  static boolean epicOk(Game g, Piece p) { return (g.allies == null || g.allies.mine(g, p)) && (g.epic == null || g.epic.allows(g, p)); }   // four players: the card player's own army only

  private static void rollSymbols(Game g, String title) {
    int n = g.command;
    if (g.effective == Card.I_AM_SPARTACUS && g.option("SPARTACUS_SLAVE:" + g.active)) for (Piece l : g.pieces()) if (l.isLeader() && !l.gone && l.hex != null && l.side == g.active && l.name != null && l.name.contains("Spartacus")) { n += 2; break; }   // Expansion 2: 'I Am Spartacus' Slave player rule
    if (g.effective == Card.I_AM_SPARTACUS && g.option("SPARTACUS_ALL:" + g.active)) n = Math.max(n, 7);   // X35: the rebels roll all seven dice
    if (g.effective == Card.RALLY) for (String o : g.rules()) if (o.startsWith("RALLY_DICE:" + g.active + "=")) n += Integer.parseInt(o.substring(o.indexOf('=') + 1));   // TT37: Julia Maesa and Julia Soaemias, two dice more
    List<Face> f = g.rollDice(n);
    g.cardDice.clear(); g.cardDice.addAll(f);
    g.symbolsLeft = new int[4];
    for (Face x : f) { if (x.weight() != null) g.symbolsLeft[x.weight().ordinal()]++; else if (x == Face.LEADER || (x == Face.SWORD && g.effective == Card.RALLY && g.option("RALLY_SWORDS"))) g.symbolsLeft[3]++; }   // X19: a sword rallies any unit
    Game.Roll r = g.showRoll(g.active, Msg.of(title), f, -1);
    r.result = Msg.of("result.symbols", g.symbolsLeft[0], g.symbolsLeft[1], g.symbolsLeft[2], g.symbolsLeft[3]);
    if (diceOrders(g)) g.log("log.diceOrdersRoll", g.active, Msg.dice(f)); else g.log("log.cardRoll", g.active, g.effective, Msg.dice(f));
  }

  // ------------------------------------------------------------------ the order decision

  static boolean canAddFor(Game g, Piece p) { return canAdd(g, p); }
  /** SHIP_PANIC:SIDE=n (JB03): that side's ships may not be ordered in its first n turns. */
  static boolean shipPanic(Game g, Piece p) { String k = "SHIP_PANIC:" + p.side + "="; for (String o : g.rules()) if (o.startsWith(k)) return g.sideTurns(p.side) < Integer.parseInt(o.substring(k.length())); return false; }
  /** May p's order be taken back, judged under its own card (EPIC_SIM: that card need not be the one being ordered)? */
  static boolean canUnorderFor(Game g, Piece p) {
    if (g.epic == null || p.issue == g.curIssue) return canUnorder(g, p);
    Epic.Issue i = g.epic.issue(p.issue);
    if (i == null || !g.epic.switchable(g)) return false;
    Object[] saved = g.epic.save(g), sn = g.epic.snap();
    try { g.epic.context(g, i); return canUnorder(g, p); } finally { g.epic.restore(g, saved); g.epic.unsnap(sn); }
  }
  /** Epic, cards first: orders given now belong to the card being ordered (another card may be ordered in between). */
  static void stamp(Game g) {
    if (g.epic == null || !Epic.seq(g)) return;
    for (Piece p : g.pieces) if (!p.gone && p.side == g.active && (p.ordered || p.detached) && p.issue == 0) p.issue = g.curIssue;
  }
  /**
   * OA1 (games from 0.1.91; Mark, 19 Nov 2026: "fulfilling all possible orders" ends ordering): once no (other) unit or
   * leader can take an order, ordering ends as if Done were pressed (an order can still be taken back before its
   * unit moves). Older games wait for Done, as they were played.
   */
  /** Any own piece that could still be ordered at no cost (ROLL_ORDERS). */
  static boolean freeAdd(Game g) { for (Piece q : g.own(g.active)) if (!q.ordered && !q.detached && q.hex != null && canAdd(g, q)) return true; return false; }
  static void orderDecisionOrEnd(Game g) {
    orderDecision(g);
    if (g.option(Game.OA1) && g.decision != null && g.decision.kind == Decision.Kind.ORDER && g.decision.pieces.isEmpty()
        && !mustUseDice(g)) done(g);   // also a card that can order nothing at all (an Epic Field card in an empty section)
  }
  static void orderDecision(Game g) {
    stamp(g);
    boolean pickLeader = g.effective.group == Card.Group.LEADERSHIP && !g.oneUnitChoice && g.leadershipLeader <= 0 && orderedCount(g) == 0;
    g.decision = pickLeader ? g.dec(Decision.Kind.ORDER, g.active, "prompt.orderLeadership", g.active, g.effective, linked(g, g.effective))
        : g.epic != null && g.epic.armyPlayed() && remaining(g) >= 0 ? g.dec(Decision.Kind.ORDER, g.active, "prompt.orderArmy", g.active, g.effective, g.command, remainingText(g))   // the Army Command shown (Issus game 6)
        : Epic.sim(g) && Seats.players(g) > 2 ? g.dec(Decision.Kind.ORDER, g.active, "prompt.orderSim", g.active, openCards(g))   // EPIC_SIM: every general at once
        : diceOrders(g) ? g.dec(Decision.Kind.ORDER, g.active, "prompt.orderDice", g.active, Msg.dice(g.cardDice), remainingText(g))   // 310: by the dice, no card
        : g.dec(Decision.Kind.ORDER, g.active, "prompt.order", g.active, g.effective, remainingText(g));
    for (Piece p : g.own(g.active)) if (!p.ordered && !p.detached && canAdd(g, p)) g.decision.pieces.add(p.id);
    for (Piece w : g.wagons) if (!w.gone && w.hex != null && w.side == g.active && !w.ordered && canAdd(g, w)) g.decision.pieces.add(w.id);
    for (Piece p : g.reserves(g.active)) if (!p.ordered && reserveCallable(g, p) && (eachReserve(g, p) ? canAdd(g, p) : orderedCount(g) == 0)) g.decision.pieces.add(p.id);   // X36/X37: an "each" reserve unit is one order among others
    g.decision.max = remaining(g) + (pairOpen(g) ? 1 : 0);   // JB17: the second of a pair
    if (mustUseDice(g)) g.decision.options.add("MUST_ORDER");   // Done waits until every die that can order has
    if (flankUnit(g) != null) g.decision.options.add("FLANK");   // DC03: Coenus' flanking march
    if (pickLeader && g.option(Game.OB1)) g.decision.options.add("ONE_UNIT");   // OB1: a Leadership card's printed "or order one unit of your choice"
    if (g.option(Game.EP3)) for (Piece p : g.own(g.active)) if (!p.ordered && !p.detached && !g.decision.pieces.contains(p.id) && p.hex != null && rebalance(g, p) != null) g.decision.pieces.add(p.id);
    if (g.epic != null && g.epic.switchable(g))   // cards first: units of the other cards' sections may be ordered too, in any order
      for (Piece p : g.own(g.active)) if (!p.ordered && !p.detached && !g.decision.pieces.contains(p.id) && p.hex != null && g.epic.otherFor(g, p, false) != null) g.decision.pieces.add(p.id);
    if (Epic.sim(g)) {
      if (g.epic.switchable(g))   // EPIC_SIM: a card already done may still take one with an order to spare (ORDER|piece|card)
        for (Piece p : g.own(g.active)) if (!p.ordered && !p.detached && !g.decision.pieces.contains(p.id) && p.hex != null && !g.epic.orderTargets(g, p).isEmpty()) g.decision.pieces.add(p.id);
      for (char ch : g.epic.earlyDice(g).toCharArray()) g.decision.options.add("INIT:" + ch);   // the Initiative dice beside the ordering
    }
  }
  /**
   * EP3 (Mark, Issus Game 010: "allowance to order a boundary hex unit was dependent on the sequence. needs to be
   * independent - take the order from wherever is free and re-evaluate in the event of a block"): Epic, cards first. When
   * the card being ordered is full, a unit on a section line already ordered with it may take its order from another
   * section card that has room in its section instead, so that p can be ordered. Returns {that unit, that card} or null.
   */
  static Object[] rebalance(Game g, Piece p) {
    if (g.epic == null || !g.option(Game.EP3) || !Epic.seq(g) || g.phase != Phase.ORDER || p.ordered || p.detached || p.hex == null || p.isLeader() || g.oneUnitChoice) return null;
    if (canAdd(g, p)) return null;
    Epic.Issue cur = g.epic.current(g);
    if (cur == null || cur.army) return null;
    EnumSet<Flank> pf = g.board.flanks(p.hex, g.active);
    for (Epic.Issue t : g.epic.issues) {   // the card that should take p: a section card of p's section
      if (t.army || t.eff.group != Card.Group.SECTION || t.widens() || Collections.disjoint(pf, t.secs)) continue;
      if (t != cur && !g.epic.switchable(g)) continue;
      for (Piece q : g.pieces) {   // a line unit ordered with it that could take its order from another card
        if (q.gone || q.side != g.active || !q.ordered || q.detached || q.isLeader() || q.hex == null || q.issue != t.index || q.moved > 0 || q.moveDone) continue;
        EnumSet<Flank> fl = g.board.flanks(q.hex, g.active); if (fl.size() < 2) continue;
        if (!roomFor(g, t, p, q)) continue;
        for (Epic.Issue o : g.epic.issues) {
          if (o == t || o.army || o.done && o != cur || o.eff.group != Card.Group.SECTION || o.widens() || Collections.disjoint(fl, o.secs)) continue;
          if (roomFor(g, o, q, null)) return new Object[] { q, o, t };
        }
      }
    }
    return null;
  }
  /** Room on section card o for x besides the pieces already ordered with it (a line hex counts in either section),
   *  leaving out the piece "without". */
  private static boolean roomFor(Game g, Epic.Issue o, Piece x, Piece without) {
    int m = o.inspired ? 2 : 1;
    int[] cap = new int[3];
    for (Flank f : Flank.values()) cap[f.ordinal()] = o.secs.contains(f) ? o.eff.orders(f) * m : 0;
    List<EnumSet<Flank>> need = new ArrayList<>();
    for (Piece y : g.pieces) if (y != without && !y.gone && y.side == g.active && y.hex != null && (y.ordered || y.detached) && (y.issue == o.index || y.issue == 0 && o.index == g.curIssue)) for (int k = 0; k < g.orderCost(y); k++) need.add(g.board.flanks(y.hex, g.active));
    for (int k = 0; k < g.orderCost(x); k++) need.add(g.board.flanks(x.hex, g.active));
    return assign(need, 0, cap);
  }
  /** The line unit q now takes its order from card o (logged); then the card t that p belongs to is ordered (reopened
   *  if it had closed when it filled). */
  private static void moveToCard(Game g, Piece q, Epic.Issue o, Epic.Issue t) {
    stamp(g);
    q.issue = o.index; q.orderCard = o.eff; q.oneUnit = false; q.seat = Epic.seatFor(g, q, o);
    o.begun = true;
    g.log("log.epicLineMoved", Msg.p(q), o.card);
    if (t.index != g.curIssue) { t.done = false; g.epic.switchTo(g, t); }
  }
  private static int openCards(Game g) { int n = 0; for (Epic.Issue i : g.epic.issues) if (!i.done) n++; return n; }
  /** Orders still available (-1: unlimited within the card's rule). */
  static int remaining(Game g) {
    Card c = g.effective;
    int n = orderedCount(g);
    if (g.oneUnitChoice) return 1 - n;
    switch (c.group) {
      case SECTION: return (c.orders(Flank.LEFT) + c.orders(Flank.CENTER) + c.orders(Flank.RIGHT)) * (g.epic == null ? 1 : g.epic.multiplier(g)) - n;
      case TROOP: return g.command - n;
      case LEADERSHIP: return g.leadershipLeader > 0 ? linked(g, c) - linkedOrdered(g) : 1 - n;
      default:
        switch (c) {
          case DOUBLE_TIME: return 4 - n;
          case LINE_COMMAND: if (XRules.lineAny2(g, g.active)) return 2 - n; return XRules.lineMax(g) > 0 ? XRules.lineMax(g) - n : -1;
          case PART_RANKS: case RETIRE_REFORM: return 3 - n;
          case MOVE_FIRE_MOVE: case MOUNTED_CHARGE: return g.command - n;
          case I_AM_SPARTACUS: if (XRules.rollOrdering(g)) return XRules.rollLeft(g); if (diceOrders(g)) return diceOrdersLeft(g); return g.symbolsLeft == null ? 0 : g.symbolsLeft[0] + g.symbolsLeft[1] + g.symbolsLeft[2] + g.symbolsLeft[3] - n;
          default: return -1;
        }
    }
  }
  private static Object remainingText(Game g) { int r = remaining(g); return r < 0 ? Msg.of("orders.group") : (Object) Math.max(0, r); }

  /** Pieces carrying an order of their own: ordered units, ordered lone leaders, leaders ordered to detach. */
  static List<Piece> orderedPieces(Game g) {
    List<Piece> l = new ArrayList<>();
    for (Piece p : g.pieces) if (!p.gone && p.side == g.active && (p.ordered || p.detached) && (p.issue == 0 || p.issue == g.curIssue)) l.add(p);
    for (Piece p : g.wagons) if (!p.gone && p.side == g.active && p.ordered) l.add(p);   // Baggage Wagons take an order like a leader
    return l;
  }
  static int orderedCount(Game g) { List<Piece> l = orderedPieces(g); if (XRules.extraOrders(g, g.active) > 0) l.removeIf(q -> XRules.isExtra(g, q)); return cost(g, l); }
  /** Orders these pieces take (two for a unit in 603's grove or one woken by its order, C3i14). */
  static int cost(Game g, List<Piece> ps) { int n = 0, pairs = 0; for (Piece p : ps) { if (pairEntering(g, p)) pairs++; else n += g.orderCost(p); } return n + (pairs + 1) / 2; }   // JB17: a "pair" reserve enters two to an order

  static boolean canAdd(Game g, Piece p) {
    if (g.allies != null && !g.allies.mine(g, p)) return false;   // four players: only the card player's own army
    if (cardTakes(g, p)) return true;
    return !p.ordered && !p.detached && XRules.extraOrders(g, g.active) > 0 && baseOk(g, p) && XRules.extraFits(g, p);   // X55: an extra order
  }
  /** Not barred from any order this turn (the checks before the card's own). */
  private static boolean baseOk(Game g, Piece p) {
    if (g.druid(p)) return false;
    { List<String> fk = g.freeKinds(); if (fk != null && !p.isLeader() && !fk.contains(p.kind.name())) return false; }
    if (g.orderCardBars(p) || (g.turncoat(p) && !g.turncoatTry(p)) || XRules.unorderable(g, p)) return false;
    if (g.asleep(p) && !g.option("WAKE_ORDER:" + p.side)) return false;
    return true;
  }
  /** May the card itself give p an order? */
  static boolean cardTakes(Game g, Piece p) {
    if (p.ordered || p.detached) return false;
    if (g.allies != null && !g.allies.mine(g, p)) return false;   // four players: a card orders units of one army only
    if (g.druid(p)) return false;   // C3i17: Druids never move
    { List<String> fk = g.freeKinds(); if (fk != null && !p.isLeader() && !fk.contains(p.kind.name())) return false; }   // FREE_CARD:...:KINDS (JD11: the elephants only)
    if (g.ship(p) && (g.effective == Card.LINE_COMMAND || g.effective == Card.DOUBLE_TIME || g.effective.group == Card.Group.LEADERSHIP || shipPanic(g, p))) return false;   // JB02, JB03: the ships
    if (g.baggage(p) && (g.oneUnitChoice || !(g.effective.section() || g.effective == Card.ORDER_MOUNTED || g.effective == Card.MOUNTED_CHARGE))) return false;   // TT14: the baggage by section and mounted cards only
    if (g.orderCardBars(p)) return false;   // JD121: the defectors by those cards only
    if (g.turncoat(p) && !g.turncoatTry(p)) return false;   // JD91: Stesenor's men only by an attempt
    if (XRules.unorderable(g, p)) return false;   // X19: wagons, the sheltered Helvetii, the Roman recruits
    if (g.asleep(p) && !g.option("WAKE_ORDER:" + p.side)) return false;   // GC01: not yet active (C3i14: two orders wake it)
    if (g.epic != null && g.epic.current(g) != null && g.epic.current(g).reinforce != null) return false;   // C3i19: the reinforcement is the whole play
    if (!epicOk(g, p)) return false;
    // try it: mark, validate, unmark
    if (p.isLeader() && !g.isLoneLeader(p)) { p.detached = true; } else { p.ordered = true; }
    boolean ok;
    int lead = g.leadershipLeader;
    try { ok = valid(g, p); } finally { p.ordered = false; p.detached = false; g.leadershipLeader = lead; }
    return ok;
  }

  /** Is the current set of orders (with p just added) legal for the card? May choose the Leadership leader. */
  private static boolean valid(Game g, Piece added) {
    Card c = g.effective; Side s = g.active;
    List<Piece> ord = orderedPieces(g);
    if (XRules.extraOrders(g, s) > 0) ord.removeIf(q -> XRules.isExtra(g, q));   // X55: the extra orders are outside the card
    // An attached leader ordered to detach needs a card with the helmet symbol; Leadership orders its leader whole.
    for (Piece p : ord) if (p.detached && !(c.allowsDetach() && !g.oneUnitChoice)) {
      if (c.group == Card.Group.LEADERSHIP && !g.oneUnitChoice) continue;
      return false;
    }
    for (Piece p : ord) if (p.wagon && !Wagons.cardOrders(g, c, p)) return false;   // Expansion 4: Section, Order Mounted, Mounted Charge only
    if (g.oneUnitChoice) return ord.size() <= 1 && cost(g, ord) <= 1 && (ord.isEmpty() || !ord.get(0).isLeader());
    if (g.option("ARMIES:" + s)) {   // 210: a card orders units of one army only
      String army = null;
      for (Piece p : ord) if (p.army != null) { if (army == null) army = p.army; else if (!army.equals(p.army)) return false; }
    }
    if (c.group == Card.Group.LEADERSHIP && g.option("LEADERSHIP_ARMIES:" + s)) {   // TT18 and others: a Leadership card orders the units of one army (army=, none an army too)
      Set<String> armies = new HashSet<>(); for (Piece p : ord) if (!p.isLeader()) armies.add(String.valueOf(p.army));
      if (armies.size() > 1) return false;
    }
    Epic.Issue is = g.epic == null ? null : g.epic.current(g);
    if (is != null && is.allot != null) {   // team play: each Field General orders no more than the Overall Commander gave him
      List<EnumSet<Flank>> need = new ArrayList<>();
      for (Piece p : ord) need.add(g.board.flanks(p.hex, s));
      if (!assign(need, 0, is.allot.clone())) return false;
    }
    switch (c.group) {
      case SECTION: return sectionFit(g, ord, c);
      case TROOP: {
        if (cost(g, ord) > g.command) return false;
        for (Piece p : ord) {
          if (p.isLeader() || p.wagon) { if (c != Card.ORDER_MOUNTED) return false; continue; }
          if (!troopFits(c, p.kind) && !(c == Card.ORDER_MOUNTED && p.hoplite)) return false;   // Hoplite Infantry rule
        }
        return true;
      }
      case LEADERSHIP: return leadershipValid(g, ord, added, c);
      default: break;
    }
    switch (c) {
      case DOUBLE_TIME: {
        if (cost(g, ord) > 4) return false;
        for (Piece p : ord) if (p.isLeader() || !p.kind.foot || XRules.noDoubleTime(g, p)) return false;   // X series: no Double Time for a phalanx
        return linked(g, ord) && twoSections(g, ord);
      }
      case LINE_COMMAND: {
        if (XRules.lineAny2(g, g.active)) return ord.size() <= 2;   // X05: any two units or leaders
        for (Piece p : ord) if (p.isLeader() || !(p.kind.foot || XRules.cmdLed(g, p))) return false;   // RH: a commander's chariot by Line Command
        if (XRules.lineMax(g) > 0 && ord.size() > XRules.lineMax(g)) return false;   // X series: at most n units
        return linked(g, ord);
      }
      case MOVE_FIRE_MOVE: {
        if (cost(g, ord) > g.command) return false;
        for (Piece p : ord) if (p.isLeader() || p.kind.weight != Weight.LIGHT) return false;
        return true;
      }
      case MOUNTED_CHARGE: {
        if (cost(g, ord) > g.command) return false;
        for (Piece p : ord) if (!p.wagon && (p.isLeader() || !(p.kind.mounted() || p.hoplite))) return false;   // Hoplite Infantry rule; wagons too
        return true;
      }
      case I_AM_SPARTACUS: return spartacusFit(g, ord);
      case PART_RANKS: {   // Epic: 3 or fewer units in one section
        if (ord.size() > 3) return false;
        for (Piece p : ord) if (p.isLeader()) return false;
        return true;
      }
      case RETIRE_REFORM: {   // Epic: 3 or fewer units that can retire 2 hexes; not elephants or chariots
        if (ord.size() > 3) return false;
        for (Piece p : ord) if (p.isLeader() || p.kind.elephant() || p.kind.chariot() || Moves.destinations(g, p).isEmpty()) return false;
        return true;
      }
      default: return false;
    }
  }

  static boolean troopFits(Card c, Kind k) {
    switch (c) {
      case ORDER_LIGHT: return k.weight == Weight.LIGHT;
      case ORDER_MEDIUM: return k.weight == Weight.MEDIUM;
      case ORDER_HEAVY: return k.weight == Weight.HEAVY;
      case ORDER_MOUNTED: return k.mounted();
      default: return false;
    }
  }

  /** Section cards: every ordered piece fits one of its sections' allotments (a hex on a dotted line counts in either). */
  private static boolean sectionFit(Game g, List<Piece> ord, Card c) {
    int m = g.epic == null ? 1 : g.epic.multiplier(g);   // Epic Inspired Field General: two identical cards
    int[] cap = { c.orders(Flank.LEFT) * m, c.orders(Flank.CENTER) * m, c.orders(Flank.RIGHT) * m };
    List<EnumSet<Flank>> need = new ArrayList<>();
    int pairs = 0;   // JB17: off-map units of a "pair" reserve enter two to an order
    for (Piece p : ord) { if (pairEntering(g, p)) { pairs++; continue; } for (int k = 0; k < g.orderCost(p); k++) need.add(XRules.anySecIn(g, p) ? EnumSet.allOf(Flank.class) : p.hex == null ? entryFlanks(g, p) : g.board.flanks(p.hex, g.active)); }
    for (int k = 0; k < (pairs + 1) / 2; k++) need.add(EnumSet.allOf(Flank.class));
    if (assign(need, 0, cap)) return true;
    if (g.option("FLANK_ANY") && cap[Flank.CENTER.ordinal()] == 0 && (cap[Flank.LEFT.ordinal()] == 0) != (cap[Flank.RIGHT.ordinal()] == 0)) {   // GB04: a left or right card goes to any one section
      int n = cap[Flank.LEFT.ordinal()] + cap[Flank.RIGHT.ordinal()];
      for (Flank f : Flank.values()) { int[] c2 = new int[3]; c2[f.ordinal()] = n; if (assign(need, 0, c2)) return true; }
    }
    Flank b = g.blankFlank(g.active);   // JD41: the blank section's orders go to one other section
    if (b == null || cap[b.ordinal()] == 0) return false;
    for (Flank f : Flank.values()) if (f != b) {
      int[] c2 = cap.clone(); c2[f.ordinal()] += c2[b.ordinal()]; c2[b.ordinal()] = 0;
      if (assign(need, 0, c2)) return true;
    }
    return false;
  }
  private static boolean assign(List<EnumSet<Flank>> need, int i, int[] cap) {
    if (i == need.size()) return true;
    for (Flank f : need.get(i)) if (cap[f.ordinal()] > 0) { cap[f.ordinal()]--; boolean ok = assign(need, i + 1, cap); cap[f.ordinal()]++; if (ok) return true; }
    return false;
  }

  /** Units (or lone leaders) in a chain of adjacent hexes. */
  static boolean linked(Game g, List<Piece> ord) {
    if (ord.size() <= 1) return true;
    Set<Hex> hs = new HashSet<>(); for (Piece p : ord) hs.add(p.hex);
    return chain(g, ord.get(0).hex, hs, true);
  }
  /** Every hex of hs joins start through adjacent hexes of hs (X29: not through a hedge). LOOSE_CHAIN:SIDE (JD75 the
   *  Maccabees' loose order): one vacant hex may be part of the chain. */
  static boolean chain(Game g, Hex start, Set<Hex> hs, boolean hedge) {
    if (reach(g, start, hs, null, hedge)) return true;
    if (!g.option("LOOSE_CHAIN:" + g.active)) return false;
    Set<Hex> near = new HashSet<>(); near.add(start); near.addAll(hs);
    for (Hex h : near) for (Hex v : g.board.neighbours(h)) if (!hs.contains(v) && !v.equals(start) && g.board.onBoard(v) && g.unitAt(v) == null && g.leaderAt(v) == null && reach(g, start, hs, v, hedge)) return true;
    return false;
  }
  private static boolean reach(Game g, Hex start, Set<Hex> hs, Hex gap, boolean hedge) {
    Deque<Hex> q = new ArrayDeque<>(); Set<Hex> seen = new HashSet<>();
    q.add(start); seen.add(start);
    while (!q.isEmpty()) { Hex h = q.poll(); for (Hex n : g.board.neighbours(h)) if ((hs.contains(n) || n.equals(gap)) && !(hedge && XRules.hedged(g, h, n)) && seen.add(n)) q.add(n); }
    for (Hex h : hs) if (!seen.contains(h)) return false;
    return true;
  }
  /** Double Time: the group may span two sections. */
  private static boolean twoSections(Game g, List<Piece> ord) {
    for (Flank a : Flank.values()) for (Flank b : Flank.values()) {
      boolean all = true;
      for (Piece p : ord) { EnumSet<Flank> f = g.board.flanks(p.hex, g.active); if (!f.contains(a) && !f.contains(b)) { all = false; break; } }
      if (all) return true;
    }
    return false;
  }

  /** I Am Spartacus: each unit takes a symbol of its weight or a leader symbol; leaders take leader symbols. */
  private static boolean spartacusFit(Game g, List<Piece> ord) {
    if (g.symbolsLeft == null) return false;
    if (XRules.rollOrdering(g)) return XRules.rollFit(g, ord);   // X45: the rolled number of orders, anything
    if (diceOrders(g)) {   // 310: a colour orders a unit of that colour; a helmet a leader, and the unit he is with
      int[] n = new int[3]; int leaders = 0;
      for (Piece p : ord) { if (p.isLeader()) leaders++; else { Piece l = g.leaderAt(p.hex); if (l == null || l.side != p.side || !ord.contains(l)) n[p.kind.weight.ordinal()]++; } }
      for (int w = 0; w < 3; w++) if (n[w] > g.symbolsLeft[w]) return false;
      return leaders <= g.symbolsLeft[3];
    }
    if (g.diceSec != null || g.option(Game.EPIC_RULES)) return assignDice(g, ord) != null;   // die by die (and by section once allotted)
    int[] n = new int[3]; int leaders = 0;
    for (Piece p : ord) { if (p.isLeader()) leaders++; else n[p.kind.weight.ordinal()]++; }
    int excess = leaders;
    for (int w = 0; w < 3; w++) excess += Math.max(0, n[w] - g.symbolsLeft[w]);
    return excess <= g.symbolsLeft[3];
  }

  /** Leaders a Leadership card may be issued to (Inspired: in its section). */
  static List<Piece> leadershipLeaders(Game g) {
    List<Piece> l = new ArrayList<>();
    Flank f = g.effective.inspiredFlank();
    for (Piece p : g.own(g.active)) if (p.isLeader() && !g.druid(p) && !g.asleep(p) && p.hex != null && g.inFlank(f, p.hex, g.active) && counterSection(g, p.hex) && epicOk(g, p)) l.add(p);
    return l;
  }
  /** Counter Attack on Leadership Any Section: the orders are in the section the opponent chose. */
  private static boolean counterSection(Game g, Hex h) {
    if (g.played != Card.COUNTER_ATTACK || g.effective != Card.LEADERSHIP_ANY) return true;
    Set<Section> secs = g.lastLeadershipSections.get(g.active.other());
    if (secs == null) return true;
    for (Section s : g.board.screenSections(h)) if (secs.contains(s)) return true;
    return false;
  }
  private static boolean inSection(Game g, Hex h) {
    Flank f = g.effective.inspiredFlank();
    return g.inFlank(f, h, g.active) && counterSection(g, h);
  }

  /** Option LEADER_ARMY:side (JD37): that side's leaders order with a Leadership card only units of their own army
   *  (army= on units and leaders; none is an army too). */
  static boolean armyLeads(Game g, Piece l, Piece u) {
    if (l != null && u != null && !u.isLeader() && l.name != null) for (String o : g.rules()) if (o.startsWith("LEADER_KINDS:" + l.name.replace(' ', '_') + "=") && !Arrays.asList(o.substring(o.indexOf('=') + 1).split("/")).contains(u.kind.name())) return false;   // LEADER_KINDS:name=KINDS (JD53: Statorius orders only the medium infantry)
    if (l == null || u == null || u.isLeader() || !g.option("LEADER_ARMY:" + l.side)) return true;
    return "*".equals(l.army) || Objects.equals(l.army, u.army);   // TT05: army=* leads every army
  }
  private static boolean leadershipValid(Game g, List<Piece> ord, Piece added, Card c) {
    // The card's leader: an ordered leader (lone or attached; a Leadership leader never detaches, he moves with his unit).
    Piece leader = null;
    for (Piece p : ord) if (p.isLeader()) { if (leader != null) { if (p.id != g.leadershipLeader && leader.id != g.leadershipLeader) return false; } if (leader == null || p.id == g.leadershipLeader) leader = p; }
    if (leader == null && g.leadershipLeader > 0) leader = g.piece(g.leadershipLeader);
    if (leader == null) {
      // a unit with an attached leader chooses that leader; otherwise the one-unit alternative
      // a unit chosen first takes the card's leader from its own hex, else from a neighbouring hex (the leader is then
      // ordered with it); only a unit with no eligible leader beside it is the "1 unit of your choice" alternative
      if (ord.size() == 1) {
        Piece u = ord.get(0); List<Piece> ls = leadershipLeaders(g);
        Piece l = g.attachedLeader(u);
        if (l == null || !ls.contains(l) || !armyLeads(g, l, u)) { l = null; for (Piece c2 : ls) if (g.board.adjacent(c2.hex, u.hex) && counterSection(g, u.hex) && !g.poorLeader(c2) && armyLeads(g, c2, u)) { l = c2; break; } }
        if (l != null) g.leadershipLeader = l.id;
        return true;
      }
      return false;
    }
    if (!leadershipLeaders(g).contains(leader)) return false;
    g.leadershipLeader = leader.id;
    Hex lh = leader.hex;
    List<Piece> others = new ArrayList<>();
    for (Piece p : ord) if (p != leader && !p.hex.equals(lh)) others.add(p);
    if (cost(g, others) > linked(g, c)) return false;
    if (!others.isEmpty() && g.poorLeader(leader)) return false;   // MF17: a satrap's Leadership orders only his own unit
    for (Piece p : ord) if (!armyLeads(g, leader, p)) return false;   // JD37: Ambhi orders only his garrison, Eudamus only the Greeks
    // linked units may be in other sections (rule book 18, Leadership cards); only the leader is in the Inspired card's section
    for (Piece p : others) { if (!counterSection(g, p.hex)) return false; if (p.isLeader() && !g.isLoneLeader(p)) return false; }
    // linked: every hex joins the leader's hex through adjacent ordered hexes
    Set<Hex> hs = new HashSet<>(); for (Piece p : others) hs.add(p.hex);
    hs.remove(lh);
    return chain(g, lh, hs, false);
  }
  private static int linkedOrdered(Game g) {
    if (g.leadershipLeader <= 0) return 0;
    Hex lh = g.piece(g.leadershipLeader).hex; int n = 0;
    for (Piece p : orderedPieces(g)) if (p.id != g.leadershipLeader && !p.hex.equals(lh)) n += g.orderCost(p);
    return n;
  }

  // ------------------------------------------------------------------ input

  static void accept(Game g, Action a) {
    switch (a.type) {
      case ORDER: {
        Piece p = g.piece(a.intArg(0));
        g.need(p.side == g.active && !p.gone, "err.notYours");
        if (p.hex == null && !eachReserve(g, p)) {   // a reserve called in: the card orders its whole force
          g.need(orderedCount(g) == 0 && reserveCallable(g, p), "err.cannotOrder", Msg.p(p), g.effective);
          Scenario.Reserve rv = g.scenario.reserve(p.reserve);
          String with = rv == null ? null : rv.with;
          g.oneUnitChoice = false;   // the card calls the whole force
          for (Piece q : g.reserves(g.active)) if (p.reserve.equals(q.reserve) || q.reserve.equals(with)) q.ordered = true;
          g.log("log.reserveCalled", g.active, p.reserve);
          g.reserveEnters(p.reserve);
          if (with != null) { g.log("log.reserveCalled", g.active, with); g.reserveEnters(with); }   // VV03: both Goth cavalry groups
          Moves.begin(g); return;
        }
        if (p.hex == null && pairReserve(g, p)) g.scored.add("pairIn:" + p.id + ":" + g.turn);   // JB17: still one of a pair once on the map this turn
        if (Epic.sim(g) && a.arg(1) != null && !a.arg(1).isEmpty()) {   // EPIC_SIM: under this card (a move from another card)
          Epic.Issue t = g.epic.issue(a.intArg(1));
          g.need(t != null && (t.index == g.curIssue || !g.epic.ordersItself(g, t)), "err.notLegalNow");
          if (p.ordered || p.detached) {   // taken back from its own card first
            g.need(p.issue != t.index, "err.notLegalNow");
            Epic.Issue from = g.epic.issue(p.issue);
            g.need(from != null, "err.cannotUnorder", Msg.p(p));
            if (from.index != g.curIssue) { g.need(g.epic.switchable(g), "err.epicFinishCard", g.effective); stamp(g); boolean wasDone = from.done; g.epic.switchTo(g, from); from.done = wasDone; }
            g.need(canUnorder(g, p), "err.cannotUnorder", Msg.p(p));
            p.ordered = false; p.detached = false; p.issue = 0;
            g.log("log.epicOrderMoved", Msg.p(p), from.card, t.card);
          }
          if (t.index != g.curIssue) { g.need(g.epic.switchable(g), "err.epicFinishCard", g.effective); stamp(g); boolean wasDone = t.done; g.epic.switchTo(g, t); t.done = wasDone; }
          g.need(canAdd(g, p), "err.cannotOrder", Msg.p(p), g.effective);
          orderPiece(g, p);
          if (t.done) { stamp(g); Epic.Issue nx = g.epic.nextPending(g); if (nx == null) { g.epic.toInitiative(g); return; } if (nx.begun) g.epic.switchTo(g, nx); else { g.epic.beginIssue(g, nx); return; } orderDecisionOrEnd(g); return; }   // a done card stays done
          if (remaining(g) == 0) { done(g); return; }
          orderDecisionOrEnd(g);
          break;
        }
        if (g.epic != null && Epic.seq(g) && !canAdd(g, p)) {   // cards first: a unit of another card's section switches to that card
          Epic.Issue o = g.epic.otherFor(g, p, false);
          if (o != null) { g.need(g.epic.switchable(g), "err.epicFinishCard", g.effective); stamp(g); g.epic.switchTo(g, o); }
        }
        if (Epic.sim(g) && !canAdd(g, p)) {   // EPIC_SIM: a card already done that has an order to spare
          List<Epic.Issue> t = g.epic.orderTargets(g, p);
          if (!t.isEmpty()) { accept(g, new Action(Action.Type.ORDER, String.valueOf(p.id), String.valueOf(t.get(0).index))); return; }
        }
        if (!canAdd(g, p)) { Object[] r = rebalance(g, p); if (r != null) moveToCard(g, (Piece) r[0], (Epic.Issue) r[1], (Epic.Issue) r[2]); }   // EP3: a line unit makes room
        g.need(canAdd(g, p), "err.cannotOrder", Msg.p(p), g.effective);
        if (g.turncoat(p)) { if (!g.turncoatRoll(p)) orderDecisionOrEnd(g); return; }   // JD91: the attempt
        orderPiece(g, p);
        if (remaining(g) == 0 && !pairOpen(g) && !(XRules.rollOrdering(g) && freeAdd(g)) && !(XRules.extraLeft(g) && freeAdd(g))) { done(g); return; }   // X55: extra orders still to give   // X45: a son's partner, or a free cart, may still join
        orderDecisionOrEnd(g);
        break;
      }
      case UNORDER: {
        Piece p = g.piece(a.intArg(0));
        g.need(p.ordered || p.detached, "err.notOrdered");
        if (g.epic != null && Epic.seq(g) && p.issue != 0 && p.issue != g.curIssue) {   // cards first: back to that card's orders
          Epic.Issue o = g.epic.otherFor(g, p, true);
          if (o != null) { g.need(g.epic.switchable(g), "err.epicFinishCard", g.effective); stamp(g); boolean wasDone = o.done; g.epic.switchTo(g, o); if (Epic.sim(g)) o.done = wasDone; }
        }
        g.need(canUnorder(g, p), "err.cannotUnorder", Msg.p(p));
        p.ordered = false; p.detached = false; g.scored.remove("xo:" + g.turn() + ":" + p.id);
        if (g.epic != null && Epic.seq(g)) p.issue = 0;
        g.log("log.unordered", Msg.p(p));   // the log keeps step with the board: an order taken back says so
        if (p.id == g.leadershipLeader) { g.leadershipLeader = 0; Piece u = g.unitAt(p.hex); if (u != null) u.ordered = false; }
        if (!orderedPieces(g).isEmpty() && g.effective.group == Card.Group.LEADERSHIP && g.leadershipLeader > 0) g.need(valid(g, null), "err.breaksChain");
        Epic.Issue ci = g.epic == null ? null : g.epic.current(g);
        if (Epic.sim(g) && ci != null && ci.done) {   // EPIC_SIM: a done card stays done, with an order to spare; on with the others
          stamp(g); ci.ordered = 0; for (Piece q : g.pieces) if (!q.gone && q.side == g.active && (q.ordered || q.detached) && q.issue == ci.index) ci.ordered++;
          Epic.Issue nx = g.epic.nextPending(g);
          if (nx == null) { g.epic.toInitiative(g); return; }
          if (nx.begun) g.epic.switchTo(g, nx); else { g.epic.beginIssue(g, nx); return; }
        }
        orderDecision(g);
        break;
      }
      case CHOOSE_CARD: {
        if ("ONE_UNIT".equals(a.arg(0))) {   // OB1: the Leadership card's other choice
          g.need(g.decision != null && g.decision.options.contains("ONE_UNIT"), "err.notLegalNow");
          g.oneUnitChoice = true; g.log("log.oneUnitChosen", g.active);
          orderDecision(g);
          break;
        }
        g.need("FLANK".equals(a.arg(0)) && flankUnit(g) != null, "err.notLegalNow");
        g.push(new FlankMarch(flankUnit(g)));
        break;
      }
      case ORDERS_DONE: {
        g.need(!mustUseDice(g), "err.useDice");
        if (Epic.sim(g) && a.arg(0) != null && !a.arg(0).isEmpty() && a.intArg(0) != g.curIssue) {   // EPIC_SIM: another general's Done
          Epic.Issue t = g.epic.issue(a.intArg(0));
          g.need(t != null && !t.done && !g.epic.ordersItself(g, t), "err.notLegalNow");
          stamp(g); g.epic.finishOther(g, t);
          orderDecisionOrEnd(g);
          break;
        }
        done(g); break;
      }
      case ROLL: case DECLINE:
        g.need(Epic.sim(g) && !g.epic.earlyDice(g).isEmpty(), "err.orderOrFinish");
        g.epic.earlyInitiative(g, a); break;
      default: throw g.err("err.orderOrFinish");
    }
  }

  /**
   * Mark, 4 Nov 2026: an order may be taken back until the first battle or anything else that rolls dice (a marsh check,
   * say): from the movement or combat phase the orders re-open. A piece that has moved keeps its order; cards that order
   * by themselves (Clash of Shields, Darken the Sky, Rally) and called-in reserves are not re-opened.
   */
  static boolean canUnorder(Game g, Piece p) {
    if (!(p.ordered || p.detached) || p.side != g.active || p.gone || p.hex == null) return false;
    if (Epic.sim(g) && g.phase != Phase.ORDER) return canTakeBackSpare(g, p);   // EPIC_SIM: in movement, as a spare order
    if (g.epic != null && (g.phase != Phase.ORDER || (p.issue != 0 && p.issue != g.curIssue))) return false;   // Epic: while the card is being ordered
    if (p.moved > 0 || p.moveDone || p.secondMoveDone || p.battled) return false;
    if (p.id == g.leadershipLeader) { Piece u = g.unitAt(p.hex); if (u != null && (u.moved > 0 || u.moveDone)) return false; }
    Card c = g.effective;
    if (c == null || c == Card.CLASH_OF_SHIELDS || c == Card.DARKEN_THE_SKY || c == Card.RALLY) return false;
    if (c.group == Card.Group.LEADERSHIP && !g.oneUnitChoice && g.leadershipLeader > 0 && !keepsChain(g, p)) return false;
    if (c.group == Card.Group.LEADERSHIP && !g.oneUnitChoice && g.leadershipLeader > 0 && g.option(Game.LU1) && leadersOwnUnitRelied(g, p)) return false;
    if (g.phase == Phase.ORDER) return true;
    if (g.phase != Phase.MOVE && g.phase != Phase.COMBAT) return false;
    return g.rolls.size() == g.rollsAtOrders && !Combat.anyBattled(g) && g.procs.isEmpty();
  }
  /** LU1: the unit in the Leadership card's Leader's own hex, while pieces outside that hex are ordered through him. */
  private static boolean leadersOwnUnitRelied(Game g, Piece p) {
    if (p.isLeader()) return false;
    Piece l = g.piece(g.leadershipLeader);
    if (l.hex == null || !l.hex.equals(p.hex)) return false;
    for (Piece q : orderedPieces(g)) if (q != p && q != l && q.hex != null && !q.hex.equals(l.hex)) return true;
    return false;
  }
  /** Leadership: the remaining orders still form the leader's linked group without this piece. */
  private static boolean keepsChain(Game g, Piece p) {
    boolean o = p.ordered, d = p.detached; int lead = g.leadershipLeader;
    if (p.id == lead) { int others = 0; Hex lh = p.hex; for (Piece q : orderedPieces(g)) if (q != p && !q.hex.equals(lh)) others++; return others == 0; }
    p.ordered = false; p.detached = false;
    try { return orderedPieces(g).isEmpty() || valid(g, null); } finally { p.ordered = o; p.detached = d; g.leadershipLeader = lead; }
  }
  // ------------------------------------------------------------------ spare orders (EPIC_SIM)

  /**
   * Spare orders in Epic (EPIC_SIM; CCN UE's LATE_ORDERS as Mark ruled on 18 Nov 2026, docs/spare-orders.md, with the
   * Ancients leaders): an order a card left unused may be given in the movement phase, and in the combat phase until the
   * first battle (which opens movement again); an order is taken back while nothing in its chain has moved. An attached
   * leader may be given one to detach while his unit has not moved, with a card that has the helmet; a unit and its
   * leader may each take one. Not with cards whose orders are not counted one by one (Clash of Shields, Darken the Sky,
   * Rally, I Am Spartacus, Line Command, the Leadership cards, Counter Attack, an Army card shared out), nor a card
   * played for its one-unit alternative. Initiative orders are never taken back.
   */
  static boolean spareWindow(Game g) {
    return Epic.sim(g) && g.procs.isEmpty() && (g.phase == Phase.MOVE || (g.phase == Phase.COMBAT && !Combat.anyBattled(g)));
  }
  static boolean spareCard(Game g, Epic.Issue i) {
    if (g.epic.ordersItself(g, i) || i.eff == Card.LINE_COMMAND || i.eff.group == Card.Group.LEADERSHIP || i.card == Card.COUNTER_ATTACK) return false;
    for (Piece p : g.pieces) if (p.issue == i.index && p.oneUnit) return false;
    return true;
  }
  private static boolean unmoved(Piece p) { return p.moved == 0 && !p.moveDone && !p.secondMoveDone && !p.battled; }
  /** The cards that could give p a spare order now. */
  public static List<Epic.Issue> spareTargets(Game g, Piece p) {
    List<Epic.Issue> l = new ArrayList<>();
    if (!spareWindow(g) || p.side != g.active || p.gone || p.hex == null || p.ordered || p.detached || !unmoved(p)) return l;
    if (p.isLeader() && !g.isLoneLeader(p)) { Piece u = g.unitAt(p.hex); if (u != null && !unmoved(u)) return l; }
    Phase ph = g.phase; Object[] saved = g.epic.save(g), sn = g.epic.snap();
    try {
      g.phase = Phase.ORDER;
      for (Epic.Issue i : g.epic.issues) { if (!spareCard(g, i)) continue; g.epic.context(g, i); if (canAdd(g, p)) l.add(i); }
    } finally { g.phase = ph; g.epic.restore(g, saved); g.epic.unsnap(sn); }
    return l;
  }
  /** Could any piece take a spare order now (the movement and combat phases then wait for Done)? */
  static boolean anySpare(Game g) {
    if (!spareWindow(g)) return false;
    for (Piece p : g.own(g.active)) if (!spareTargets(g, p).isEmpty()) return true;
    return false;
  }
  static boolean canTakeBackSpare(Game g, Piece p) {
    if (!spareWindow(g) || !(p.ordered || p.detached) || !unmoved(p)) return false;
    Epic.Issue i = g.epic.issue(p.issue);
    if (i == null || !spareCard(g, i)) return false;   // an Initiative order, or a card not counted one by one
    if (!p.isLeader()) { Piece l = g.attachedLeader(p); if (l != null && !unmoved(l)) return false; }
    return true;
  }
  /** ORDER|piece[|card] or UNORDER|piece in the movement or combat phase (EPIC_SIM). */
  static void spare(Game g, Action a) {
    Piece p = g.piece(a.intArg(0));
    g.need(p.side == g.active && !p.gone, "err.notYours");
    if (a.type == Action.Type.UNORDER) {
      g.need(canTakeBackSpare(g, p), "err.cannotUnorder", Msg.p(p));
      Epic.Issue i = g.epic.issue(p.issue);
      p.ordered = false; p.detached = false; p.issue = 0; p.orderCard = null; p.seat = null;
      if (i != null) i.ordered = Math.max(0, i.ordered - 1);
      g.log("log.unordered", Msg.p(p));
    } else {
      List<Epic.Issue> t = spareTargets(g, p);
      g.need(!t.isEmpty(), "err.cannotOrder", Msg.p(p), g.effective == null ? Card.ORDER_1_CENTER : g.effective);
      Epic.Issue is = t.get(0);
      if (a.arg(1) != null && !a.arg(1).isEmpty()) { is = g.epic.issue(a.intArg(1)); g.need(t.contains(is), "err.notLegalNow"); }
      Phase ph = g.phase; Object[] saved = g.epic.save(g);
      try {
        g.phase = Phase.ORDER; g.epic.context(g, is);
        if (p.isLeader() && !g.isLoneLeader(p)) p.detached = true; else p.ordered = true;
        if (is.widens()) g.epic.span(g, is);
        p.issue = is.index; p.orderCard = is.eff; p.oneUnit = false; p.seat = Epic.seatFor(g, p, is);
      } finally { g.phase = ph; g.epic.restore(g, saved); }
      is.ordered++;
      g.log("log.spareOrder", Msg.p(p), is.card);
    }
    g.phase = Phase.MOVE;
    Moves.decision(g);
  }

  /** Give p its order under the card being ordered (canAdd checked): a Leadership leader brings his unit; an attached
   *  leader is ordered to detach; Line Command and Double Time take the linked group. */
  static void orderPiece(Game g, Piece p) {
    if (XRules.extraOrders(g, g.active) > 0 && !cardTakes(g, p)) { g.scored.add("xo:" + g.turn() + ":" + p.id); p.ordered = true; g.log("log.extraOrder", Msg.p(p)); return; }   // X55
    Piece with = null;   // the unit an attached leader is ordered with: the log names it too (Mark, 8 Dec 2026)
    if (p.isLeader() && !g.isLoneLeader(p)) {
      if (g.effective.group == Card.Group.LEADERSHIP && !g.oneUnitChoice) { p.ordered = true; Piece u = g.unitAt(p.hex); if (u != null && u != p) { u.ordered = true; with = u; } }
      else p.detached = true;
    } else p.ordered = true;
    if (g.effective.group == Card.Group.LEADERSHIP && !g.oneUnitChoice) {
      valid(g, p);   // fixes the card's leader
      if (g.leadershipLeader > 0) { Piece l = g.piece(g.leadershipLeader); l.ordered = true; Piece u = g.unitAt(l.hex); if (u != null) u.ordered = true; }
    }
    if (with != null) g.log("log.orderedWith", Msg.p(p), Msg.p(with)); else g.log("log.ordered", Msg.p(p));
    orderGroup(g, p);
  }
  /** Take back an order from the movement or combat phase: the orders re-open. */
  static void reopen(Game g, Action a) {
    Piece p = g.piece(a.intArg(0));
    g.need(canUnorder(g, p), "err.cannotUnorder", Msg.p(p));
    g.phase = Phase.ORDER;
    g.log("log.ordersReopened", g.active);
    accept(g, a);
  }

  static void done(Game g) {
    g.rollsAtOrders = g.rolls.size();
    for (Piece p : orderedPieces(g)) if (p.dormant && !p.isLeader() && g.option("WAKE_ORDER:" + p.side)) { p.dormant = false; p.moveDone = true; g.log("log.activated", Msg.p(p)); }   // C3i14: woken: no move this turn, it may battle
    if (g.effective == Card.I_AM_SPARTACUS && !diceOrders(g) && !XRules.rollOrdering(g)) for (Piece p : orderedPieces(g)) p.extraDice = 1;   // not the dice orders of 310
    if (g.effective.group == Card.Group.LEADERSHIP && g.leadershipLeader > 0) {
      Piece l = g.piece(g.leadershipLeader);
      Set<Section> secs = EnumSet.noneOf(Section.class); secs.addAll(g.board.screenSections(l.hex));
      if (g.effective == Card.LEADERSHIP_ANY) g.lastLeadershipSections.put(g.active, secs);
    }
    g.waver();   // JD54: the Numidians' loyalty
    if (g.phase == Phase.OVER) return;
    bonusOrder(g);   // JD86: the 2nd Legion's Double Time
    g.firstChargeOrders();   // JD31
    g.orderCardsJoined(orderedPieces(g));   // JD121
    if (g.epic != null) { if (orderedPieces(g).isEmpty()) g.log("log.noOrders", g.active); g.epic.issueDone(g); return; }
    if (orderedPieces(g).isEmpty()) { g.noOrdersPossible(); return; }
    Moves.begin(g);
  }

  /** BONUS_ORDER:SIDE=n:CARD:special (JD86): in that side's n-th turn its units of that special, and leaders with them,
   *  are ordered as by that card besides the card played (no card is used for them). */
  static void bonusOrder(Game g) {
    if (g.epic != null) return;
    for (String o : g.rules()) if (o.startsWith("BONUS_ORDER:" + g.active + "=")) {
      String[] w = o.substring(o.indexOf('=') + 1).split(":");
      if (g.sideTurns(g.active) + 1 != Integer.parseInt(w[0])) continue;
      Card c = Card.valueOf(w[1]); boolean any = false;
      for (Piece p : g.units(g.active)) if (p.hex != null && !p.ordered && p.specialIs(w[2].replace('_', ' '))) {
        p.ordered = true; p.orderCard = c; p.oneUnit = false; any = true;
        Piece l = g.attachedLeader(p); if (l != null && !l.ordered) { l.ordered = true; l.orderCard = c; l.oneUnit = false; }
      }
      if (any) g.log("log.bonusOrder", g.active, w[2].replace('_', ' '), c);
    }
  }

  // ------------------------------------------------------------------ DC03 Hydaspes: Coenus' flanking march
  /** Option FLANK_MARCH:leader=KIND (DC03): once a game, with that leader attached to a unit of that kind not next to
   *  any enemy, a card that could order the unit if it stood in the side's left section may instead pick the two up and
   *  set them on a vacant hex of the side's left board edge; they are ordered and move and battle as usual, and nothing
   *  else is ordered that turn. Null if not open now. */
  static Piece flankUnit(Game g) {
    if (g.epic != null || g.phase != Phase.ORDER || !g.procs.isEmpty() || orderedCount(g) != 0) return null;
    for (String o : g.rules()) {
      if (!o.startsWith("FLANK_MARCH:")) continue;
      String[] f = o.substring(12).split("=");
      if (g.scored.contains("flankMarch:" + f[0])) continue;
      for (Piece l : g.own(g.active)) {
        if (!l.isLeader() || l.name == null || !l.name.replace('_', ' ').equalsIgnoreCase(f[0].replace('_', ' '))) continue;
        Piece u = g.unitAt(l.hex);
        if (u == null || u.side != l.side || (f.length > 1 && u.kind != Kind.valueOf(f[1])) || g.adjacentEnemy(u.hex, u.side)) continue;
        List<Hex> to = flankHexes(g, u);
        if (to.isEmpty()) continue;
        Hex was = u.hex; boolean ok;
        u.hex = to.get(0); l.hex = u.hex;
        try { ok = canAdd(g, u); } finally { u.hex = was; l.hex = was; }
        if (ok) return u;
      }
    }
    return null;
  }
  /** The vacant hexes of the side's left board edge (seen from its own edge). */
  static List<Hex> flankHexes(Game g, Piece u) {
    List<Hex> l = new ArrayList<>();
    for (Hex h : g.board.allHexes()) {
      int last = h.r % 2 == 1 ? g.board.cols : g.board.cols - 1;
      if (h.c != (u.side == Side.BOTTOM ? 1 : last)) continue;
      if (g.unitAt(h) != null || g.leaderAt(h) != null || !Moves.enterable(g, u, h)) continue;
      l.add(h);
    }
    return l;
  }
  static final class FlankMarch implements Game.Proc {
    final int unit; boolean done;
    FlankMarch(Piece u) { unit = u.id; }
    @Override public Decision run(Game g) {
      if (done) return null;
      Piece u = g.piece(unit);
      Decision d = g.dec(Decision.Kind.PLACE_LEADER, g.active, "prompt.flankMarch", Msg.p(u));
      d.hexes.addAll(flankHexes(g, u)); d.subject = u.id;
      return d;
    }
    @Override public boolean accept(Game g, Action a) {
      Piece u = g.piece(unit), l = g.attachedLeader(u);
      if (a.type != Action.Type.SELECT_HEX || !flankHexes(g, u).contains(a.hex(0))) return false;
      Hex from = u.hex, to = a.hex(0);
      u.hex = to; if (l != null) l.hex = to;
      for (String o : g.rules()) if (o.startsWith("FLANK_MARCH:")) g.scored.add("flankMarch:" + o.substring(12).split("=")[0]);
      g.log("log.flankMarch", Msg.p(u), from, to);
      done = true;
      g.need(canAdd(g, u), "err.cannotOrder", Msg.p(u), g.effective);
      orderPiece(g, u);
      done(g);   // nothing else is ordered this turn
      return true;
    }
  }

  /** An "each" reserve unit (X36, X37): ordered one at a time by Section cards, as one of the card's orders. */
  static boolean eachReserve(Game g, Piece p) {
    if (p.reserve == null || p.hex != null) return false;
    Scenario.Reserve r = g.scenario.reserve(p.reserve);
    return r != null && r.each;
  }
  /** A "pair" reserve unit (JB17): two of them enter for one order, from any section. */
  /** One of a pair ordered, and its partner could still come for the same order (JB17). */
  static boolean pairOpen(Game g) {
    int n = 0; for (Piece q : orderedPieces(g)) if (pairEntering(g, q)) n++;
    if (n % 2 == 0) return false;
    for (Piece r : g.reserves(g.active)) if (!r.ordered && pairReserve(g, r) && reserveCallable(g, r) && canAdd(g, r)) return true;
    return false;
  }
  static boolean pairEntering(Game g, Piece p) { return pairReserve(g, p) && (p.hex == null || g.scored.contains("pairIn:" + p.id + ":" + g.turn)); }
  static boolean pairReserve(Game g, Piece p) {
    if (p.reserve == null) return false;
    Scenario.Reserve r = g.scenario.reserve(p.reserve);
    return r != null && r.each && r.pair;
  }
  /** The sections an off-map "each" unit could enter in. */
  static EnumSet<Flank> entryFlanks(Game g, Piece p) {
    EnumSet<Flank> f = EnumSet.noneOf(Flank.class);
    Scenario.Reserve ar = p.reserve == null ? null : g.scenario.reserve(p.reserve);
    if (ar != null && ar.anySec) return EnumSet.allOf(Flank.class);   // X72: an order from any section
    for (Hex h : Moves.entryHexes(g, p, false)) f.addAll(g.board.flanks(h, p.side));
    return f;
  }
  /** Would the card still fit with this off-map unit entering at h? */
  static boolean entryFits(Game g, Piece p, Hex h) {
    Card c = g.effective;
    if (c == null || c.group != Card.Group.SECTION) return true;
    Hex was = p.hex; p.hex = h;
    try { return sectionFit(g, orderedPieces(g), c); } finally { p.hex = was; }
  }
  /** A stream reserve (ML02): only units (its leader comes with the first), each after those listed before it and after
   *  the whole of the group it follows have been ordered in. */
  static boolean queueNext(Game g, Piece p, Scenario.Reserve r) {
    if (p.isLeader()) return false;
    for (Piece q : g.pieces) {
      if (q.gone || q.isLeader() || q.hex != null || q.ordered || q.reserve == null) continue;
      if (q.reserve.equals(r.prev)) return false;
      if (q.reserve.equals(r.group) && q.id < p.id) return false;
    }
    return true;
  }
  /** A reserve may be called in by one of its cards, after its side's first turns (e.g. Mago's ambush at the Trebbia). */
  static boolean reserveCallable(Game g, Piece p) {
    if (p.reserve == null || p.hex != null) return false;
    Scenario.Reserve r = g.scenario.reserve(p.reserve);
    if (g.oneUnitChoice && !(r != null && g.effective != null && g.effective.group == Card.Group.LEADERSHIP && r.cards.contains(g.effective))) return false;   // AC03: a Leadership card with no leader in its section still calls the reserve it names
    if (r != null && r.rolled) { Epic.Issue is = g.epic == null ? null : g.epic.current(g); if (is == null || !r.group.equals(is.reinforce)) return false; }   // C3i19: rolled for, brought in by an Army card
    if (r != null && r.legal && g.epic != null) { Epic.Issue is = g.epic.current(g); if (is == null || (!is.army && Collections.disjoint(is.secs, r.sections))) return false; }   // C3i19: a card that could order units there
    if (r != null && r.armyCard) { Epic.Issue is = g.epic == null ? null : g.epic.current(g); if (is == null || !is.army) return false; }   // GC03: an Army card
    if (r != null && r.needs != null && (!g.reserveCalled(r.needs) || g.scored.contains("entered:" + r.needs + ":" + g.turn))) return false;   // BS05: Caesar's force only once Labienus' is in play (by an earlier card)
    if (r != null && r.together && g.reserveCalled(r.group) && !g.scored.contains("entered:" + r.group + ":" + g.turn)) return false;   // TT06: all on the same turn
    if (r != null && r.max > 0) { int n = 0; for (Piece q : g.pieces) if (q.ordered && q.hex == null && r.group.equals(q.reserve)) n++; if (n >= r.max) return false; }   // GC03: 3 a turn
    if (r != null && r.queue && !queueNext(g, p, r)) return false;   // ML02: the relief army in its order
    if (XRules.recycleBars(g, p)) return false;   // X72: one cavalry a turn, and each kind's limit
    if (r != null && r.fit && (g.effective == null || (g.effective.group != Card.Group.SECTION && g.effective.group != Card.Group.TROOP) || g.oneUnitChoice)) return false;   // X47: a Section or Troop card
    if (r != null && r.each && !r.fit && (g.effective == null || g.effective.group != Card.Group.SECTION || g.oneUnitChoice)) return false;   // X36/X37: Section cards only
    return r != null && r.side == p.side && (r.anyCard || r.each || r.cards.contains(g.effective)) && g.sideTurns(p.side) >= r.afterTurns && !Moves.entryHexes(g, p, false).isEmpty();
  }

  // ------------------------------------------------------------------ the card dice, die by die (Mark, 13 Nov 2026)

  /** Epic (games with EPIC_RULES), I Am Spartacus and Rally: the dice are used die by die, and every die that can order a
   *  unit (or rally a block) must before the orders are done. */
  static boolean diceRule(Game g) {
    return g.epic != null && g.option(Game.EPIC_RULES) && (g.effective == Card.I_AM_SPARTACUS || g.effective == Card.RALLY) && g.symbolsLeft != null;
  }
  /** Team play: the Overall Commander gives each die to a section before they are used. */
  static boolean diceStep(Game g) { return g.epic != null && g.option(Game.EPIC_RULES) && Seats.players(g) >= 4 && g.allies == null && !g.cardDice.isEmpty(); }
  static boolean mustUseDice(Game g) {
    if (!diceRule(g) || g.effective != Card.I_AM_SPARTACUS) return false;
    for (Piece p : g.own(g.active)) if (!p.ordered && !p.detached && canAdd(g, p)) return true;
    return false;
  }
  /** May this die serve this piece? Its section (once allotted) must be one of the piece's. */
  private static boolean dieFor(Game g, int die, Piece p, boolean helmet) {
    Face f = g.cardDice.get(die);
    if (helmet ? f != Face.LEADER : (p.isLeader() || f.weight() != p.kind.weight)) return false;
    if (g.diceSec == null || p.hex == null) return true;
    return g.board.flanks(p.hex, g.active).contains(Board.Flank.values()[g.diceSec.get(die)]);
  }
  /** I Am Spartacus: a die for each ordered piece, a unit taking its own weight's die before a helmet (so the helmets wait
   *  until they are needed); null if they cannot all be served. */
  static int[] assignDice(Game g, List<Piece> ord) {
    List<Piece> ps = new ArrayList<>(ord);
    ps.sort(Comparator.comparingInt(p -> p.isLeader() ? 0 : 1));   // leaders need helmets: placed first
    int[] at = new int[ps.size()]; boolean[] used = new boolean[g.cardDice.size()];
    if (!assign(g, ps, 0, at, used)) return null;
    int[] out = new int[ord.size()];
    for (int i = 0; i < ps.size(); i++) out[ord.indexOf(ps.get(i))] = at[i];
    return out;
  }
  private static boolean assign(Game g, List<Piece> ps, int i, int[] at, boolean[] used) {
    if (i == ps.size()) return true;
    Piece p = ps.get(i);
    for (int pass = 0; pass < 2; pass++) {
      if (pass == 0 && p.isLeader()) continue;
      for (int d = 0; d < used.length; d++) {
        if (used[d] || !dieFor(g, d, p, pass == 1)) continue;
        used[d] = true; at[i] = d;
        if (assign(g, ps, i + 1, at, used)) return true;
        used[d] = false;
      }
    }
    return false;
  }
  /** The dice taken so far (I Am Spartacus: by the orders as they stand; Rally: the blocks rallied). */
  static boolean[] diceUsed(Game g) {
    boolean[] u = new boolean[g.cardDice.size()];
    if (g.effective == Card.RALLY) { for (int d : g.rallyDice) if (d < u.length) u[d] = true; return u; }
    if (g.effective != Card.I_AM_SPARTACUS) { int[] left = g.symbolsLeft; if (left == null) return u; int[] seen = new int[4]; for (int d = 0; d < u.length; d++) { Face f = g.cardDice.get(d); int k = f.weight() != null ? f.weight().ordinal() : f == Face.LEADER ? 3 : -1; u[d] = k < 0 || seen[k]++ >= left[k]; } return u; }
    List<Piece> ord = orderedPieces(g);
    int[] at = assignDice(g, ord);
    if (at != null) for (int d : at) u[d] = true;
    for (int d = 0; d < u.length; d++) { Face f = g.cardDice.get(d); if (f.weight() == null && f != Face.LEADER) u[d] = true; }   // flags and swords order nothing
    return u;
  }
  /** Rally: the units a die could still rally a block to. */
  static List<Integer> rallyOptions(Game g) { List<Integer> l = new ArrayList<>(); for (Piece u : g.units(g.active)) if (rallyable(g, u) && rallyDie(g, u) >= 0) l.add(u.id); return l; }
  /** Rally: the die a block for this unit takes: its weight's in one of its sections, else a helmet; -1 if none. */
  static int rallyDie(Game g, Piece u) {
    for (int pass = 0; pass < 2; pass++)
      for (int d = 0; d < g.cardDice.size(); d++) if (!g.rallyDice.contains(d) && dieFor(g, d, u, pass == 1)) return d;
    return -1;
  }
  /** Team play: the Overall Commander gives each die to a section (EPIC_DICE, ALLOT with one of L, C, R per die). */
  // ------------------------------------------------------------------ 310 Utica: orders by two dice instead of a card

  /** Option DICE_ORDERS:side (310): the side has no Command cards; at the start of its turn it rolls 2 dice. A colour
   *  orders one unit of that colour, a helmet a leader (and the unit he is with); for a flag the enemy picks one of its
   *  units to retreat a full move, for crossed swords one to lose a block. */
  static boolean diceOrders(Game g) { return g.played == null && g.effective == Card.I_AM_SPARTACUS && g.option("DICE_ORDERS:" + g.active); }
  /** Dice not yet used, or 1 while a unit with an ordered leader may still go with him. */
  private static int diceOrdersLeft(Game g) {
    if (g.symbolsLeft == null) return 0;
    int used = 0; boolean free = false;
    List<Piece> ord = orderedPieces(g);
    for (Piece p : ord) { if (p.isLeader()) used++; else { Piece l = g.leaderAt(p.hex); if (l == null || l.side != p.side || !ord.contains(l)) used++; } }
    for (Piece l : ord) if (l.isLeader() && l.hex != null) { Piece u = g.unitAt(l.hex); if (u != null && !u.ordered) free = true; }
    int left = g.symbolsLeft[0] + g.symbolsLeft[1] + g.symbolsLeft[2] + g.symbolsLeft[3] - used;
    return Math.max(left, free ? 1 : 0);
  }
  static void beginDiceOrders(Game g) {
    g.played = null; g.effective = Card.I_AM_SPARTACUS; g.command = 2; g.oneUnitChoice = false; g.phase = Phase.ORDER;
    g.log("log.diceOrders", g.active);
    rollSymbols(g, "roll.diceOrders");
    int flags = 0, swords = 0;
    for (Face f : g.cardDice) { if (f == Face.FLAG) flags++; else if (f == Face.SWORD) swords++; }
    if (flags + swords > 0) { g.push(new DiceEffects(flags, swords)); return; }
    autoOrder(g);
  }
  /** The dice orders start once the step that began the turn has finished (pump runs it, never half way through). */
  /** CARD_AS:side=CARD/CARD>AS (BS08 Sargon's Swift Javelin): that side may use the cards named as the other card.
   *  Returns true when the choice waits. */
  /** Linked hexes a Leadership card orders (KR02: +n for Claudius' inspired centre). */
  static int linked(Game g, Card c) { int n = c.linkedHexes(); for (String x : g.scored) if (x.startsWith("linkedPlus:")) n += Integer.parseInt(x.substring(11)); return n; }
  static boolean cardAs(Game g) {
    if (XRules.lineRunOffered(g)) { g.push(new XRules.LineRun()); g.pump(); return true; }
    if (XRules.campBuildOffered(g)) { g.push(new XRules.CampBuild()); g.pump(); return true; }   // JB19: Metellus' camp, by a Leadership card
    if (XRules.cavReturnOffered(g)) { g.push(new XRules.CavReturn()); g.pump(); return true; }   // X34: the Caesarian horse comes back, once   // GC05: the Athenian run, once a game
    if (g.epic == null && releaseOffered(g)) { g.push(new Release()); g.pump(); return true; }   // JB06: Asellus' force
    if (g.epic == null && g.option("MIN_MOVE:" + g.active) && g.effective != null) { g.push(new MinMove()); g.pump(); return true; }   // JB01: the Roman minimum move
    g.scored.removeIf(x -> x.startsWith("linkedPlus:"));
    for (String o : g.rules()) if (o.startsWith("CARD_AS_FEW:" + g.active + "=") && g.effective != null) {   // KR02: Claudius' inspired centre, in the first turns, a few times
      String[] f = o.substring(o.indexOf('=') + 1).split(":");
      Card as = Card.valueOf(f[0]); int used = 0;
      for (String x : g.scored) if (x.startsWith("cardAsFew:" + g.active + ":")) used++;
      if (g.effective == as || g.sideTurns(g.active) >= Integer.parseInt(f[1]) || used >= Integer.parseInt(f[2])) continue;
      CardAs ca = new CardAs(as); ca.few = used + 1; ca.plus = f.length > 3 ? Integer.parseInt(f[3]) : 0; g.push(ca); g.pump(); return true;
    }
    for (String o : g.rules()) if (o.startsWith("CARD_AS:" + g.active + "=")) {
      String[] f = o.substring(o.indexOf('=') + 1).split(">");
      Card as = Card.valueOf(f[1]);
      for (String c : f[0].split("/")) if (Card.valueOf(c) == g.effective) { g.push(new CardAs(as)); g.pump(); return true; }
    }
    if (!g.scored.contains("cardAsOnce:" + g.active)) for (String o : g.rules()) if (o.startsWith("CARD_AS_ONCE:" + g.active + "=")) {   // JD16: the All Out Assault, once a game
      String[] f = o.substring(o.indexOf('=') + 1).split(">");
      for (String c : f[0].split("/")) if ((c.equals("ANY") && g.effective != Card.valueOf(f[1])) || (!c.equals("ANY") && Card.valueOf(c) == g.effective)) { CardAs ca = new CardAs(Card.valueOf(f[1])); ca.once = true; g.push(ca); g.pump(); return true; }   // MM17 ANY: Brasidas' sortie
    }
    return false;
  }
  /** MIN_MOVE:SIDE (JB01 Roman Minimum Move): that side may use any card it plays to order one unit of its choice
   *  instead of the card's own orders. */
  static final class MinMove implements Game.Proc {
    @Override public Decision run(Game g) {
      Decision d = g.dec(Decision.Kind.CARD_AS, g.active, "prompt.minMove", g.effective);
      d.options.add("AS_PLAYED"); d.options.add("ONE_UNIT");
      return d;
    }
    @Override public boolean accept(Game g, Action a) {
      if (a.type != Action.Type.RESPOND) return false;
      String o = a.arg(0);
      if (!o.equals("AS_PLAYED") && !o.equals("ONE_UNIT")) return false;
      g.procs.remove(this);
      if (o.equals("ONE_UNIT")) g.scored.add("minMove:" + g.turn);
      for (String r : g.rules()) if (r.startsWith("CARD_AS:" + g.active + "=") && o.equals("AS_PLAYED")) { String[] f = r.substring(r.indexOf('=') + 1).split(">"); for (String c : f[0].split("/")) if (Card.valueOf(c) == g.effective) { g.push(new CardAs(Card.valueOf(f[1]))); g.pump(); return true; } }
      begin(g);
      return true;
    }
  }
  /** RELEASE (JB06): after its first turn, the side may play one of the cards named to release its dormant force instead. */
  static boolean releaseOffered(Game g) {
    String cs = g.releaseCards(g.active);
    if (cs == null || g.effective == null || g.sideTurns(g.active) < 1) return false;
    boolean any = false; for (Piece p : g.pieces) if (p.side == g.active && !p.gone && p.dormant) any = true;
    if (!any) return false;
    for (String c : cs.split("/")) if (c.equals("LEADERSHIP") ? g.effective.group == Card.Group.LEADERSHIP : Card.valueOf(c) == g.effective) return true;
    return false;
  }
  /** The release: the force's units and leaders wake and are ordered, alone; the units move up to 2 hexes and battle with
   *  1 more die this turn (Moves.allowance, Combat dice), and the enemy's HILL_BAR is lifted. */
  static void release(Game g, Side s) {
    int n = 0;
    for (Piece p : g.pieces) if (p.side == s && !p.gone && p.dormant) { p.dormant = false; p.ordered = true; g.scored.add("release:" + g.turn + ":" + p.id); if (!p.isLeader()) n++; }
    g.scored.add("released:" + s);
    g.log("log.release", s, n);
    g.phase = Phase.ORDER;
    done(g);
  }
  static final class Release implements Game.Proc {
    @Override public Decision run(Game g) {
      Decision d = g.dec(Decision.Kind.CARD_AS, g.active, "prompt.release", g.effective);
      d.options.add("AS_PLAYED"); d.options.add("RELEASE");
      return d;
    }
    @Override public boolean accept(Game g, Action a) {
      if (a.type != Action.Type.RESPOND) return false;
      String o = a.arg(0);
      if (!o.equals("AS_PLAYED") && !o.equals("RELEASE")) return false;
      g.procs.remove(this);
      if (o.equals("RELEASE")) g.scored.add("releaseNow:" + g.turn);
      begin(g);
      return true;
    }
  }
  static final class CardAs implements Game.Proc {
    final Card as;
    boolean once; int few, plus;
    CardAs(Card as) { this.as = as; }
    @Override public Decision run(Game g) {
      Decision d = g.dec(Decision.Kind.CARD_AS, g.active, "prompt.cardAs", g.effective, as);
      d.options.add("AS_PLAYED"); d.options.add(as.name());
      return d;
    }
    @Override public boolean accept(Game g, Action a) {
      if (a.type != Action.Type.RESPOND) return false;
      String o = a.arg(0);
      if (!o.equals("AS_PLAYED") && !o.equals(as.name())) return false;
      g.procs.remove(this);
      if (!o.equals("AS_PLAYED")) { g.effective = as; g.log("log.cardAs", g.played, as); if (once) g.scored.add("cardAsOnce:" + g.active); if (few > 0) g.scored.add("cardAsFew:" + g.active + ":" + few); if (plus > 0) g.scored.add("linkedPlus:" + plus); }
      begin(g);
      return true;
    }
  }
  static final class DiceStart implements Game.Proc {
    @Override public Decision run(Game g) { g.procs.remove(this); beginDiceOrders(g); return null; }
    @Override public boolean accept(Game g, Action a) { return false; }
  }
  static final class DiceEffects implements Game.Proc {
    int flags, swords;
    DiceEffects(int flags, int swords) { this.flags = flags; this.swords = swords; }
    @Override public Decision run(Game g) {
      if (flags + swords > 0) {
        List<Integer> ids = new ArrayList<>(); for (Piece u : g.units(g.active)) if (u.hex != null) ids.add(u.id);
        if (!ids.isEmpty()) {
          Decision d = g.dec(Decision.Kind.SELECT_PIECE, g.active.other(), flags > 0 ? "prompt.diceFlag" : "prompt.diceSword", g.active);
          d.pieces.addAll(ids); d.options.add("PICK_LIST");   // the panel lists them as buttons too
          return d;
        }
      }
      g.procs.remove(this);   // done: off the stack before the orders begin (they may push steps of their own)
      g.phase = Phase.ORDER; autoOrder(g);
      return null;
    }
    @Override public boolean accept(Game g, Action a) {
      if (a.type != Action.Type.SELECT_PIECE || flags + swords == 0) return false;
      Piece u = g.piece(a.intArg(0));
      if (u == null || u.gone || u.hex == null || u.side != g.active || u.isLeader()) return false;
      if (flags > 0) {
        flags--;
        int n = u.kind == Kind.WR ? 2 : u.kind.move;
        g.log("log.diceFlag", Msg.p(u), n);
        g.push(new Combat.Retreat(new Combat.Seq(), u.id, n));
      } else {
        swords--;
        g.log("log.diceSword", Msg.p(u));
        Piece l = g.attachedLeader(u);
        int lost = g.removeBlocks(u, 1, null);
        if (l != null && lost > 0 && g.phase != Phase.OVER) Combat.leaderCheck(g, new Combat.Seq(), l, u.gone);
      }
      return true;
    }
  }

  static final class DiceProc implements Game.Proc {
    final boolean thenOrder;
    DiceProc(boolean thenOrder) { this.thenOrder = thenOrder; }
    @Override public Decision run(Game g) {
      if (g.diceSec == null) {
        Decision d = g.dec(Decision.Kind.EPIC_DICE, g.active, "prompt.epicDice", g.active, g.cardDice.size());
        d.max = g.cardDice.size();
        return d;
      }
      if (thenOrder) { g.phase = Phase.ORDER; autoOrder(g); }
      return null;
    }
    @Override public boolean accept(Game g, Action a) {
      if (a.type != Action.Type.ALLOT || a.args.size() != g.cardDice.size()) return false;
      List<Integer> l = new ArrayList<>(); int[] n = new int[3];
      for (String x : a.args) { int k = "LCR".indexOf(x); if (x.length() != 1 || k < 0) return false; l.add(k); n[k]++; }
      g.diceSec = l;
      List<List<Face>> by = new ArrayList<>(); for (int k = 0; k < 3; k++) by.add(new ArrayList<>());
      for (int d = 0; d < l.size(); d++) by.get(l.get(d)).add(g.cardDice.get(d));
      g.log("log.epicDice", g.active, Msg.dice(by.get(0)), Msg.dice(by.get(1)), Msg.dice(by.get(2)));
      return true;
    }
  }

  // ------------------------------------------------------------------ Rally

  /** Rally: each die rolled restores one block to an under-strength unit in or next to a leader's hex; rallied units are ordered. */
  /** A free Rally before the card is played (JD22): dice as for the card, and a unit given a block is not ordered by it. */
  static void freeRally(Game g) {
    g.command = g.solo != null ? g.solo.level.get(g.active) : g.hands.get(g.active).size();
    RallyProc rp = new RallyProc(true); rp.was = g.effective; rp.wasPlayed = g.played;
    g.effective = Card.RALLY;
    g.log("log.freeRally", g.active);
    rollSymbols(g, "roll.rally");
    g.phase = Phase.ORDER;
    g.push(rp);
  }
  static final class RallyProc implements Game.Proc {
    final boolean free; Card was, wasPlayed;
    RallyProc() { this(false); }
    RallyProc(boolean free) { this.free = free; }
    @Override public Decision run(Game g) {
      List<Integer> ok = diceRule(g) ? rallyOptions(g) : new ArrayList<>();
      if (!diceRule(g)) for (Piece u : g.units(g.active)) if (rallyable(g, u) && symbolFor(g, u) >= 0) ok.add(u.id);
      if (ok.isEmpty()) { finish(g); return null; }
      Decision d = g.dec(Decision.Kind.SELECT_PIECE, g.active, "prompt.rally", g.symbolsLeft[0], g.symbolsLeft[1], g.symbolsLeft[2], g.symbolsLeft[3]);
      d.pieces.addAll(ok); d.canDecline = !diceRule(g);
      return d;
    }
    @Override public boolean accept(Game g, Action a) {
      if (a.type == Action.Type.DECLINE) {
        if (diceRule(g) && !rallyOptions(g).isEmpty()) return false;   // every die that can rally a block must
        g.procs.pop(); finish(g); return true;
      }
      if (a.type != Action.Type.SELECT_PIECE) return false;
      Piece u = g.piece(a.intArg(0));
      if (u.side != g.active || !rallyable(g, u)) return false;
      if (diceRule(g)) { int die = rallyDie(g, u); if (die < 0) return false; g.rallyDice.add(die); Face f = g.cardDice.get(die); g.symbolsLeft[f.weight() != null ? f.weight().ordinal() : 3]--; }
      else { int s = symbolFor(g, u); if (s < 0) return false; g.symbolsLeft[s]--; }
      u.blocks++; u.ordered = true;
      g.log("log.rallied", Msg.p(u), u.blocks);
      return true;
    }
    private void finish(Game g) {
      if (free) { for (Piece p : g.pieces()) p.ordered = false; g.effective = was; g.played = wasPlayed; g.symbolsLeft = null; g.cardDice.clear(); g.phase = Phase.CARD; g.turnCards(); return; }   // JD22: then the turn goes on as usual
      if (g.epic != null) { Orders.done(g); return; }
      if (Orders.orderedCount(g) == 0) {   // say why the card restored nothing (Mark's Akragas game, 23 Nov 2026)
        boolean any = false; for (Piece u : g.units(g.active)) any |= rallyable(g, u);
        g.log(any ? "log.rallyNoMatch" : "log.rallyNoLeader", g.active);
        g.noOrdersPossible(); return;
      }
      Moves.begin(g);
    }
  }
  static boolean rallyable(Game g, Piece u) {
    if (u.gone || u.isLeader() || u.blocks >= XRules.rallyMax(g, u) || u.kind.elephant() || u.kind.chariot()) return false;   // X29: RALLY_MAX
    if (g.allies != null && !g.allies.mine(g, u)) return false;   // four players: the card player's own army
    if (g.epic != null) return true;   // Epic Rally: anywhere, no leader needed
    boolean stacked = g.option("RALLY_STACKED");   // JD41 Night Rules: only units with a leader attached
    for (Piece l : g.own(g.active)) if (l.isLeader() && l.hex != null && (l.hex.equals(u.hex) || !stacked && g.board.adjacent(l.hex, u.hex))) return true;
    return false;
  }
  /** The symbol a Rally die gives this unit: its own weight first, else a leader symbol; -1 if none left. */
  private static int symbolFor(Game g, Piece u) {
    int w = u.kind.weight.ordinal();
    if (g.symbolsLeft[w] > 0) return w;
    return g.symbolsLeft[3] > 0 ? 3 : -1;
  }
}
