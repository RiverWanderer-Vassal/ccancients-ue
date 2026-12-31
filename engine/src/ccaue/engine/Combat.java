// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.engine;
import ccue.engine.Side;
import ccue.engine.Msg;

import ccaue.engine.Board.*;
import ccaue.engine.Game.Phase;
import ccaue.engine.Types.*;
import java.util.*;

/**
 * Battle (rule book 9 to 14): Ranged Combat, Close Combat with Evade, First Strike, Momentum Advance, bonus Close
 * Combat and Battle Back; hits, leader casualty checks, flags, bolstered morale, retreats and elephant rampages.
 */
final class Combat {
  private Combat() {}

  // =============================================================== the combat phase

  static void begin(Game g) {
    g.phase = Phase.COMBAT;
    decision(g);
  }

  static void decision(Game g) {
    Piece due = secondRoundDue(g);
    g.decision = due != null ? g.dec(Decision.Kind.COMBAT, g.active, "prompt.dsSecond", g.active, Msg.p(due)) : g.dec(Decision.Kind.COMBAT, g.active, "prompt.combat", g.active);
    for (Piece p : g.units(g.active)) if (!targets(g, p).isEmpty() || (due == null && !rollingPaths(g, p).isEmpty())) g.decision.pieces.add(p.id);
    if (due != null) g.decision.options.add(CANCEL_SECOND);
    // no (more) battles: the phase ends at once. Games before 0.1.399 (no CE1) did so only if there was no battle; after
    // one the player pressed Finish combat. Mark, 31 Dec 2026: "if the combat phase is completely over, don't ask to end
    // it" (core combat.endsItself): the skip is part of the last fight's own step, the turn still waits for End turn
    if (g.decision.pieces.isEmpty() && g.decision.options.isEmpty() && (!anyBattled(g) || g.option(Game.CE1)) && !Orders.anySpare(g)) finish(g);   // EPIC_SIM: not while a spare order could be given
  }
  /** DS2 (games from 0.1.79; Mark, 18 Nov 2026): under Darken the Sky each unit fires both its rounds before another
   *  unit battles. The unit that has fired once and still has a target in range; until it fires again or its second
   *  round is cancelled (DECLINE in the combat phase), no other unit may battle. */
  static final String CANCEL_SECOND = "CANCEL_SECOND";
  static Piece secondRoundDue(Game g) {
    if (!g.option(Game.DS2)) return null;
    for (Piece p : g.units(g.active))
      if (p.battled && p.fires == 1 && g.cardOf(p) == Card.DARKEN_THE_SKY && !g.oneUnit(p) && !targets0(g, p).isEmpty()) return p;
    return null;
  }
  static void cancelSecond(Game g, Action a) {
    Piece due = secondRoundDue(g);
    g.need(due != null, "err.notLegalNow");
    due.fires = 2;
    g.log("log.dsCancel", Msg.p(due));
    decision(g);
  }

  static boolean anyBattled(Game g) { for (Piece p : g.units(g.active)) if (p.battled) return true; return false; }

  static void finish(Game g) {
    if (XRules.balk(g)) return;   // X19: Barbarian Balk retreats first
    for (Piece p : g.units(g.active)) if (p.mustBattle && !p.battled && !targets(g, p).isEmpty()) throw g.err("err.warriorMustBattle", Msg.p(p));
    if (g.epic == null ? (g.effective == Card.MOVE_FIRE_MOVE && !g.oneUnitChoice) : g.epic.anyMoveFireMove(g)) { g.phase = Phase.MOVE2; Moves.decision(g); return; }
    g.endTurn();
  }

  // =============================================================== eligibility

  /** The dice the rules give a attacking d (ranged when not adjacent), for Manual's combat by hand (#32). */
  public static int diceByRules(Game g, Piece a, Piece d) {
    if (a == null || d == null || a.hex == null || d.hex == null) return 0;
    boolean ranged = Board.distance(a.hex, d.hex) > 1 || Siege.across(g, a.hex, d.hex);   // GC04: over the wall
    try { return Math.max(0, new Strike(new Seq(), a, d, ranged ? Strike.Type.RANGED : Strike.Type.CLOSE).dice(g, a, d)); } catch (RuntimeException e) { return 0; }
  }
  /** The die faces that would hit when a attacks d now, in the usual case (Click to Roll's preview, core RollPreview):
   *  the target's unit symbol, swords where they hit, helmets with a Leader's help; a Leader target only on helmets. The
   *  roll itself (Strike) stays the judge: scenario rules that change single faces are not all mirrored here. */
  public static List<Face> hitFaces(Game g, Piece a, Piece d) {
    List<Face> r = new ArrayList<>();
    if (a == null || d == null || a.hex == null || d.hex == null) return r;
    if (d.isLeader()) { r.add(Face.LEADER); return r; }
    boolean ranged = Board.distance(a.hex, d.hex) > 1 || Siege.across(g, a.hex, d.hex);
    try {
      if (XRules.chariotWall(g, d) || XRules.redOnly(g, d)) { if (!ranged) r.add(Face.HEAVY); return r; }
      r.add(Face.of(d.kind.weight));
      if (XRules.aec(g, d)) { if (!ranged && helmetsHit(g, a)) r.add(Face.LEADER); return r; }
      boolean sword = ranged ? (a.pilum && !XRules.pilumNoSword(g, a)) || Siege.swordsDown(g, a, d) || XRules.slingSwords(g, a, d) || XRules.swordsFire(g, a, d) || XRules.swordsNear(g, a, d)
          : !XRules.swordsMiss(g, a) && (a.kind.swordHits() || g.cutter(a, d) || XRules.swordsClose(g, a) || XRules.armsSwords(g, a));
      if (sword) r.add(Face.SWORD);
      if ((!ranged || g.druidBeside(a)) && helmetsHit(g, a) && !XRules.aec(g, a)) r.add(Face.LEADER);
    } catch (RuntimeException e) { /* a rule the preview cannot judge: the unit symbol alone */ }
    return r;
  }
  static boolean canBattle(Game g, Piece p) {
    if (p.isLeader() || p.gone || !p.ordered || p.noBattle || p.side != g.active || g.held(p)) return false;
    if (XRules.inSwollen(g, p)) return false;   // X45: no battle out of the swollen river
    if (p.battled) return g.cardOf(p) == Card.DARKEN_THE_SKY && !g.oneUnit(p) && p.fires < 2;
    return true;
  }
  static boolean rangedAllowed(Game g, Piece p) {
    if (!p.missile() && !XRules.cmdChariot(g, p) && !XRules.fireNear(g, p)) return false;   // RH: the commander chariots fire; X72: Scipio's horse
    if (g.rangeOf(p) <= 0) return false;   // JD92: KIND_RANGE ...=0
    if (g.noFire(p)) return false;   // JD45: the far bank of the Rhone
    if (XRules.wetBows(g, p)) return false;   // X36: no bow fire from the shore
    if (g.charging(p)) return false;   // GC02: charging, no ranged combat
    if (g.oneUnit(p)) return true;
    Card c = g.cardOf(p);
    return c != Card.CLASH_OF_SHIELDS && c != Card.DOUBLE_TIME && c != Card.MOUNTED_CHARGE;
  }
  static boolean closeAllowed(Game g, Piece p) {
    if (g.tower(p) || p.emplaced || g.baggage(p) || g.ship(p) || XRules.nileShip(g, p) || XRules.cmdChariot(g, p) || XRules.noClose(g, p)) return false;   // X26: NO_ATTACK_KIND   // RH: chariots only fire (and duel)
    // JB02: a ship never close-combats   // TT28: range only; X11: the war machines too; TT14: the baggage only battles back
    if (g.oneUnit(p)) return true;
    Card c = g.cardOf(p);
    return c != Card.MOVE_FIRE_MOVE && c != Card.DARKEN_THE_SKY;
  }

  /** Why the rules refuse this unit an attack on that hex, as a rule key for a rules note ("why.range:2"), or null when
   *  they allow it, there is no enemy there, or the reason is one of the rarer scenario rules (the plain refusal stays).
   *  Quick: no replay (core RulesNote; Mark, 30 Nov 2026: "rules commentary as a general service"). */
  static String whyNoAttack(Game g, Piece p, Hex h) {
    if (p == null || p.hex == null || h == null || p.isLeader()) return null;
    Piece e = enemyAt(g, h, p.side); if (e == null || targets(g, p).contains(h)) return null;
    if (p.noBattle) return "why.movedFar:" + p.kind.moveBattle;
    if (p.battled && p.side == g.active && !canBattle(g, p)) return "why.battled";
    if (!canBattle(g, p)) return null;
    int d = Board.distance(p.hex, h);
    if (d == 1) {
      if (g.wall(h) && (p.kind.mounted() || p.kind.warMachine()) && !(p.turnHex != null && g.board.adjacent(p.turnHex, h))) return "why.wallHorseCombat";
      return closeAllowed(g, p) ? null : "why.noCloseCard";
    }
    if (!rangedAllowed(g, p)) return p.missile() ? "why.noFireCard" : "why.noMissile";
    if (Siege.adjacentFoe(g, p.hex, p.side) && !p.emplaced) return "why.adjFire";
    if ((p.kind == Kind.AX || p.julian) && p.moved >= 2) return "why.axMoved";
    int r = XRules.upRange(g, p, h, g.rangeOf(p));
    if (d > r) return "why.range:" + r;
    if (!los(g, p.hex, h) && !losBlockers(g, p.hex, h).isEmpty()) return "why.los";
    return null;
  }

  /** Why an ordered unit has nothing to battle now, as a rule key ("why.battled"), or null when it has a target (core
   *  v0.206.0 "A unit that can't battle says why"): moved too far, battled already, else the reason for the nearest
   *  enemy unit, else none in range and sight. */
  static String whyNoBattle(Game g, Piece p) {
    if (p == null || p.hex == null || p.isLeader()) return null;
    if (p.noBattle) return "why.movedFar:" + p.kind.moveBattle;
    if (p.battled) return "why.battled";
    if (!targets(g, p).isEmpty()) return null;
    Piece near = null; int best = 99;
    for (Piece e : g.pieces) if (!e.gone && e.hex != null && e.side != p.side && !e.isLeader() && !g.hidden(e)) { int d = Board.distance(p.hex, e.hex); if (d < best) { best = d; near = e; } }
    String w = near == null ? null : whyNoAttack(g, p, near.hex);
    return w != null ? w : "why.noTarget";
  }

  /** Legal target hexes for an ordered unit: adjacent enemies (Close Combat), or enemies in range and sight (Ranged). */
  static List<Hex> targets(Game g, Piece p) {
    Piece due = secondRoundDue(g);
    if (due != null && due != p) return new ArrayList<>();   // DS2: the unit with its second round to fire goes first
    return targets0(g, p);
  }
  private static List<Hex> targets0(Game g, Piece p) {
    List<Hex> l = new ArrayList<>();
    if (!canBattle(g, p)) return l;
    boolean adjUnit = Siege.adjacentFoe(g, p.hex, p.side) && !XRules.shipsOnlyNear(g, p);   // JB18: the ships do not pin a unit
    l.addAll(XRules.duelTargets(g, p));   // RH: a challenge to the enemy commander next to it
    l.addAll(Siege.batterTargets(g, p));   // GC04 4.1: a ram batters the wall next to it
    l.addAll(assaultTargets(g, p));   // BS09: a siege engine assaults the wall next to it
    if (closeAllowed(g, p)) for (Hex n : g.board.neighbours(p.hex)) if (enemyAt(g, n, p.side) != null && !XRules.clearOnly(g, p, n) && !g.hidden(enemyAt(g, n, p.side)) && !g.untouchable(enemyAt(g, n, p.side)) && !XRules.shipBars(g, p, enemyAt(g, n, p.side), false) && !Siege.across(g, p.hex, n) && !XRules.bridgeCut(g, p.hex, n) && !XRules.cavBars(g, p, p.hex, n) && !XRules.gateBars(g, p, p.hex, n) && !XRules.noBroken(g, p, n) && !XRules.cavNoFort(g, p, n) && !XRules.untouchable(g, enemyAt(g, n, p.side), false) && !XRules.barred(g, p, n) && !g.hillBar(p, n) && !g.noClose(p.hex, n) && !g.roughBars(p, n) && !g.teethBar(p, p.hex, n) && !(g.temple(n) && p.kind.cavalry()) && !XRules.aecBars(g, p, enemyAt(g, n, p.side)) && !XRules.wetBarred(g, p, n) && !(XRules.lineForward(g, p) && !XRules.forward(p, p.hex, n)) && !l.contains(n) && !(XRules.frontOnly(g, p) && !XRules.front(g, p, p.hex).contains(n) && !XRules.ditch(g, n)) && !(p.ditchOnly && !XRules.ditch(g, n)) && !XRules.hillSafe(g, enemyAt(g, n, p.side)) && !XRules.palisadeFrontBars(g, p, p.hex, n) && !XRules.elephantFirstBars(g, p, enemyAt(g, n, p.side)) && !g.steepForestHill(n, p.hex) && !g.steepForestHill(p.hex, n) && !(g.hillCut(n, p.hex) && !XRules.cliffClose(g, p.hex, n)) && !(g.wall(n) && !p.isLeader() && (p.kind.mounted() || p.kind.warMachine()) && !(p.turnHex != null && g.board.adjacent(p.turnHex, n))) && !g.gateNoBattle(n) && !g.gateNoBattle(p.hex) && !XRules.mireRoad(g, p.hex, n)) l.add(n);   // horse and war machines attack a wall hex only if they began the turn next to it (Scalable City Walls; Fable, 30 Nov 2026: a move from one adjacent hex to another is allowed); RV1: no battle at a fortified city's gate
    if (XRules.pilumVolley(g, p)) for (Hex n : g.board.neighbours(p.hex)) { Piece e = enemyAt(g, n, p.side); if (e != null && !e.isLeader() && !g.hidden(e) && !XRules.untouchable(g, e, false) && !XRules.shipBars(g, p, e, false) && !l.contains(n)) l.add(n); }   // X19: the pilum thrown with Darken the Sky
    boolean wallFire = XRules.wallSortie(g, p) && rangedAllowed(g, p);   // X38: the Pontic missile units fire off the walls of Nicopolis
    boolean tFire = g.adjFire(p) && rangedAllowed(g, p);   // JB02: the marines and the ships too   // JB11: fire out of a temple at an adjacent enemy
    if (tFire && adjUnit) l.removeIf(n -> Board.distance(p.hex, n) == 1 && enemyAt(g, n, p.side) != null && !enemyAt(g, n, p.side).isLeader());
    if (tFire && adjUnit) wallFire = true;
    if ((adjUnit && !p.emplaced && !wallFire) || !rangedAllowed(g, p)) return l;   // next to an enemy unit: Close Combat only (X11: the war machines fire anyway)
    if (g.building(p.hex) || g.gateNoBattle(p.hex)) return l;   // RV1: no ranged combat out of a building (or a fortified city's gate)
    if ((p.kind == Kind.AX || p.julian) && p.moved >= 2) return l;
    if (p.moved > 0 && XRules.dampFire(g, p)) return l;   // X04: no moving and firing in the first turns
    for (Piece e : g.pieces) {
      if (e.gone || e.hex == null || e.side == p.side || (e.isLeader() && !g.isLoneLeader(e)) || g.hidden(e) || g.untouchable(e) || g.noFire(e)) continue;   // hidden: no target; JD42: nor a sleeping unit; JD45: nor across the Rhone
      int d = Board.distance(p.hex, e.hex);
      if (XRules.barred(g, p, e.hex) || XRules.shipBars(g, p, e, true) || XRules.chariotWall(g, e) || XRules.aec(g, e) || XRules.untouchable(g, e, true)) continue;
      if ((XRules.refuge(g, e) && p.moved > 0) || XRules.cavNoFort(g, p, e.hex)) continue;   // X72: only unmoved units fire at a unit in refuge; no Roman horse fire into the stronghold   // X19: the sheltered Helvetii, and wagons never fired on   // X10: nor the anti-elephant chariots   // X05: no fire into the safe zone; X07: the chariots are immune to fire
      if (XRules.seaSafe(g, e) || XRules.cliffShield(g, p, e.hex) || XRules.noLoneLeader(g, p, e)) continue;   // X36: the ships' crews, the cliffs, no war machine at a lone chief
      if (g.village(e.hex) && p.moved > 0) continue;
      if (g.temple(e.hex) && p.kind.cavalry()) continue;   // JB11: no horse fires into a temple   // JB01: only a unit that has not moved fires at the village
      if (g.building(e.hex) || g.gateNoBattle(e.hex)) continue;   // RV1: no ranged combat at a unit in a building (or a fortified city's gate)
      if (l.contains(e.hex)) continue;
      if (p.moved > 0 && XRules.uphillFire(g, p.hex, e.hex)) continue;   // X41: fire up a hill only by a unit that did not move
      if (p.moved > 0 && d >= 3 && p.specialOpt(g, "FAR_STILL")) continue;   // X33: the horse archers fire at 3 hexes only standing still
      if ((d >= 2 || (d == 1 && (Siege.across(g, p.hex, e.hex) || p.emplaced || wallFire))) && d <= XRules.upRange(g, p, e.hex, g.rangeOf(p)) && !(g.hillCut(e.hex, p.hex) && !g.cliff(e.hex, p.hex)) && (los(g, p.hex, e.hex) || hillSight(g, p, e.hex) || XRules.fireOver(g, p, e.hex) || Siege.freeSight(g, p, e.hex) || (p.specialOpt(g, "FIRE_THROUGH_OWN") && overOwn(g, p, e.hex)) || (g.tower(p) || p.specialOpt(g, "SEE_OVER")) && towerSight(g, p, e.hex))) l.add(e.hex);   // GC04 6.4: fire over the wall at a unit next to it; TT28 towers see over friends
    }
    if (tFire && p.specialOpt(g, "FIRE_ADJ_FRONT") && g.board.hasRamparts(p.hex)) l.removeIf(n -> Board.distance(p.hex, n) == 1 && !g.board.rampartsBetween(p.hex, n));   // JB17: the war machines fire at adjacent units only in front of their rampart
    return l;
  }
  // =============================================================== Rolling Fire (Expansion 2; 210 Picenum)

  /** Rolling Fire (option ROLLING_FIRE:side; Expansion 2 "New Special Rules"): that side's foot unit on a hill hex,
   *  ordered by a card that is not a Tactic card, may instead of moving and battling stay on the hill and roll fire
   *  down it: a chain of up to three hexes, each one row nearer the enemy's map edge, never into a hill, stopping in the
   *  first hex of other terrain. Rulings (22 Nov 2026, the page is silent): the unit must not have moved this turn; the
   *  fire always runs as far as it can (the player picks between the two hexes of each step); every unit in it is
   *  rolled against, the slaves' own too; nearest first; the firing unit then loses one block (it may be eliminated). */
  static boolean rollingFireAllowed(Game g, Piece p) {
    if (p.isLeader() || !p.kind.foot || !g.option("ROLLING_FIRE:" + p.side) || !canBattle(g, p) || p.battled) return false;
    if (p.moved > 0 || (p.turnHex != null && !p.turnHex.equals(p.hex)) || !g.hill(p.hex)) return false;
    Card c = p.orderCard != null ? p.orderCard : g.played;
    return c != null && c.group != Card.Group.TACTIC;
  }
  static List<List<Hex>> rollingPaths(Game g, Piece p) {
    List<List<Hex>> out = new ArrayList<>();
    if (!rollingFireAllowed(g, p)) return out;
    rollingWalk(g, p.side.other(), p.hex, new ArrayList<>(), out);
    return out;
  }
  private static void rollingWalk(Game g, Side edge, Hex h, List<Hex> path, List<List<Hex>> out) {
    List<Hex> next = new ArrayList<>();
    boolean stop = path.size() >= 3 || (!path.isEmpty() && g.board.terrain(h) != Terrain.CLEAR);
    if (!stop) for (Hex n : g.board.rearNeighbours(h, edge)) if (!g.hill(n)) next.add(n);
    if (next.isEmpty()) { if (!path.isEmpty()) out.add(path); return; }
    for (Hex n : next) { List<Hex> p2 = new ArrayList<>(path); p2.add(n); rollingWalk(g, edge, n, p2, out); }
  }
  static void declareRolling(Game g, Piece a, List<Hex> path) {
    g.need(a.side == g.active && !a.isLeader(), "err.notYours");
    g.need(rollingPaths(g, a).contains(path), "err.badTarget", Msg.p(a), path.isEmpty() ? a.hex : path.get(0));
    g.reveal(a);
    g.battleRollStart = g.rolls.size();
    a.battled = true;
    g.log("log.rollingFire", Msg.p(a), Msg.join(new ArrayList<Object>(path)));
    g.push(new RollingFire(a, path));
  }
  static final class RollingFire implements Game.Proc {
    final int att; final List<Hex> path; final Seq seq = new Seq(); int i; boolean done;
    RollingFire(Piece a, List<Hex> path) { att = a.id; this.path = new ArrayList<>(path); }
    @Override public Decision run(Game g) {
      Piece a = g.piece(att);
      if (g.phase == Phase.OVER) return null;
      while (i < path.size()) {
        Hex h = path.get(i++);
        Piece u = g.unitAt(h);
        if (u != null) { seq.full(u); g.push(new Strike(seq, a, u, Strike.Type.ROLLING)); return null; }
        Piece l = g.leaderAt(h);
        if (l != null) { g.log("log.rollingLeader", Msg.p(l)); g.push(new LeaderEvade(l.id, a.side.other())); return null; }
      }
      if (!done) { done = true; if (!a.gone) { g.log("log.rollingCost", Msg.p(a)); g.removeBlocks(a, 1, null); } }
      return null;
    }
    @Override public boolean accept(Game g, Action a) { return false; }
  }

  /** The enemy piece a battle in this hex would strike: a unit, or a lone leader. */
  static Piece enemyAt(Game g, Hex h, Side s) {
    Piece u = g.unitAt(h); if (u != null) return u.side != s ? u : null;
    Piece l = g.leaderAt(h); return l != null && l.side != s ? l : null;
  }

  // =============================================================== line of sight

  /** Line of sight between hex centres (rule book 10): units, leaders, forests, camps and hills block. */
  /** TT28: a tower fires over friendly units, but not at an enemy next to a friendly unit (then only with clear sight). */
  static final ThreadLocal<Side> SEE_OVER = new ThreadLocal<>();
  static final ThreadLocal<Boolean> CLEAR_OVER = new ThreadLocal<>();
  /** HILL_SHOT:special (JB02 the marine slingers): from a hill they fire over units (of either side) on clear hexes. */
  static boolean hillSight(Game g, Piece p, Hex t) {
    if (!p.isLeader() && p.hex != null && g.board.terrain(p.hex) == Terrain.HILL && g.board.hasRamparts(t) && g.option("HILL_SIGHT:" + p.side + ":" + p.kind)) return true;   // JT01: the Roman engines on the hills see every rampart hex
    if (p.isLeader() || p.hex == null || g.board.terrain(p.hex) != Terrain.HILL || !p.specialOpt(g, "HILL_SHOT")) return false;
    CLEAR_OVER.set(true);
    try { return los(g, p.hex, t); } finally { CLEAR_OVER.remove(); }
  }
  static boolean towerSight(Game g, Piece p, Hex t) {
    for (Hex n : g.board.neighbours(t)) { Piece u = g.unitAt(n); if (u != null && u.side == p.side) return false; }
    SEE_OVER.set(p.side);
    try { return los(g, p.hex, t); } finally { SEE_OVER.remove(); }
  }
  /** FIRE_THROUGH_OWN:special (X36, the war machines on the ships): its line of sight passes over its own side's units. */
  static boolean overOwn(Game g, Piece p, Hex t) { SEE_OVER.set(p.side); try { return los(g, p.hex, t); } finally { SEE_OVER.remove(); } }
  static boolean los(Game g, Hex from, Hex to) {
    if (Board.distance(from, to) <= 1) return !XRules.hedged(g, from, to);   // X29: a hedge blocks the line of sight
    if (XRules.hedgeAcross(g, from, to)) return false;
    double[] a = Board.centre(from), b = Board.centre(to);
    double dx = b[0] - a[0], dy = b[1] - a[1], len = Math.hypot(dx, dy);
    double nx = -dy / len * 1e-4, ny = dx / len * 1e-4;
    return !blockedLine(g, from, to, a[0] + nx, a[1] + ny, b[0] + nx, b[1] + ny)
        || !blockedLine(g, from, to, a[0] - nx, a[1] - ny, b[0] - nx, b[1] - ny);
  }
  /**
   * The line of sight thread (core standards, "The line of sight thread"; as CCN UE 0.1.214): null when from sees to (the
   * rules' line of sight for ranged combat), otherwise the hexes that block it on either of the two lines just either
   * side of the centre line (empty when only the battlefield's edge is in the way).
   */
  public static Set<Hex> losBlockers(Game g, Hex from, Hex to) {
    if (los(g, from, to)) return null;
    double[] a = Board.centre(from), b = Board.centre(to);
    double dx = b[0] - a[0], dy = b[1] - a[1], len = Math.hypot(dx, dy);
    double nx = -dy / len * 1e-4, ny = dx / len * 1e-4;
    Set<Hex> out = new LinkedHashSet<>();
    blockedLine(g, from, to, a[0] + nx, a[1] + ny, b[0] + nx, b[1] + ny, out);
    blockedLine(g, from, to, a[0] - nx, a[1] - ny, b[0] - nx, b[1] - ny, out);
    return out;
  }
  /** Do the fortifications on target cover a foot unit there from an attack out of from (a fortified camp; a rampart side
   *  facing the attack, as footCover; a scalable wall)? Null when target has none. */
  public static Boolean fortificationsProtect(Game g, Hex target, Hex from) {
    if (target == null || from == null) return null;
    if ((g.board.terrain(target) == Terrain.CAMP && !XRules.campOpen(g) && !XRules.campPlain(g, target)) || g.wall(target)) return true;   // JB14: CAMP_PLAIN, a camp with no combat effect
    if (!g.board.hasRamparts(target) || XRules.gate(g) || g.option("CLIFFS")) return null;   // X18: the Middle Gate and the open camp give no cover
    return Board.distance(from, target) == 1 ? g.board.rampartsBetween(target, from) : g.board.rampartsBetween(target, towards(g, target, from));
  }
  private static boolean blockedLine(Game g, Hex from, Hex to, double x0, double y0, double x1, double y1) { return blockedLine(g, from, to, x0, y0, x1, y1, null); }
  /** out == null: true at the first thing in the way; otherwise every blocking hex is added to out. */
  private static boolean blockedLine(Game g, Hex from, Hex to, double x0, double y0, double x1, double y1, Set<Hex> out) {
    Object[] cr = crossed(g.board, from, to, x0, y0, x1, y1);
    @SuppressWarnings("unchecked") Set<Hex> seen = (Set<Hex>) cr[1];
    boolean blocked = false;
    if ((Boolean) cr[0]) { if (out == null) return true; blocked = true; }   // the edge of the battlefield
    boolean fromHill = g.board.terrain(from) == Terrain.HILL, toHill = g.board.terrain(to) == Terrain.HILL;
    for (Hex h : seen) {
      if (!blocks(g, from, to, h, fromHill, toHill)) continue;
      if (out == null) return true;
      out.add(h); blocked = true;
    }
    return blocked;
  }
  /** The hexes a line between two hex centres crosses, and whether it leaves the battlefield: the board's own geometry,
   *  the same in every position, so worked out once (a replay of a long game asked it many thousand times: CCA 0.1.129,
   *  65% of the replay's time). {Boolean edge, Set<Hex> crossed}, the set not to be changed. */
  private static Object[] crossed(Board b, Hex from, Hex to, double x0, double y0, double x1, double y1) {
    String key = b.cols + "x" + b.rows + ":" + from + ">" + to + "@" + x0 + "," + y0 + "," + x1 + "," + y1;
    return CROSSED.computeIfAbsent(key, k -> {
      int steps = 200;
      Set<Hex> seen = new LinkedHashSet<>(); boolean edge = false;
      for (int i = 1; i < steps; i++) {
        double t = (double) i / steps;
        Hex h = b.hexAt(x0 + (x1 - x0) * t, y0 + (y1 - y0) * t);
        if (h == null) { edge = true; continue; }
        if (!h.equals(from) && !h.equals(to)) seen.add(h);
      }
      return new Object[] { edge, Collections.unmodifiableSet(seen) };
    });
  }
  private static final java.util.concurrent.ConcurrentHashMap<String, Object[]> CROSSED = new java.util.concurrent.ConcurrentHashMap<>();
  private static boolean blocks(Game g, Hex from, Hex to, Hex h, boolean fromHill, boolean toHill) {
    Terrain t = g.board.terrain(h);
    if ((t == Terrain.FOREST || t == Terrain.CAMP || t == Terrain.CITY_WALL || t == Terrain.CITY_GATE || t == Terrain.BUILDINGS || t == Terrain.PALM) && !g.scenario.seeThrough.contains(h)) return true;
    if (g.option("TOWER_PASS") && g.scenario.noMounted.contains(h)) return true;   // X78: the ruined tower
    if (g.scenario.blockSight.contains(h)) return true;   // JD42: the ramparts
    if (XRules.roadwayHex(g, h) || XRules.worksSight(g, h) || XRules.cliffSight(g, h)) return true;   // X36: the cliffs   // X68: the elevated roadway and the camp-works
    if ((t == Terrain.LAAGER || t == Terrain.BAGGAGE) && g.laagerSide() != null) return true;   // a wagon blocks line of sight (Expansion 4)
    if (g.wagonAt(h) != null && !g.wagonAt(h).ship) return true;   // a Baggage Wagon blocks line of sight (Expansion 4)
    if (g.wall(h) && !(g.wall(from) && g.wall(to))) return true;   // a scalable wall blocks, except along the wall
    if (g.tower(h)) return true;   // GC04 6.10: a siege tower blocks
    if (XRules.levelSight(g, from, h)) return true;   // X72: higher ground than the firer's blocks
    if (XRules.elevation(g)) { int lf = XRules.level(g, from), lt = XRules.level(g, to), lh = XRules.level(g, h); if (lh > Math.max(lf, lt) || g.board.hasRamparts(h)) return true; if (g.option("ELEV_DEAD") && lf != lt && lh == Math.max(lf, lt)) return true; }   // X19: higher ground blocks; the Roman ramparts too; X37: dead ground below a plateau
    else if (t == Terrain.HILL && !(fromHill && toHill)) return true;   // a hill blocks, except across a plateau
    if (Boolean.TRUE.equals(CLEAR_OVER.get()) && t == Terrain.CLEAR && g.occupied(h)) return false;   // JB02: the marines on a hill shoot over units on clear hexes
    Side over = SEE_OVER.get();
    if (over != null) { Piece u = g.unitAt(h), l = g.leaderAt(h); if ((u != null && u.side == over) || (u == null && l != null && l.side == over)) return false; }   // TT28: over its own units
    return g.occupied(h);
  }

  /** JD, the Mauryan Empire rules (option ELEPHANT_HORSE_OK:who, who a side, an army or a special unit): those mounted
   *  units suffer none of the usual penalties for battling elephants (the red square ignored, the elephant's flag, the
   *  double retreat). Horses used to elephants. */
  static boolean horseOk(Game g, Piece p) {
    if (p == null || p.isLeader()) return false;
    for (String o : g.rules()) if (o.startsWith("ELEPHANT_HORSE_OK:")) {
      String w = o.substring(18);
      if (w.equals(p.side.name()) || (p.army != null && p.army.equalsIgnoreCase(w)) || p.specialIs(w.replace('_', ' '))) return true;
    }
    return false;
  }

  // =============================================================== BS09 Lachish: siege engines at the wall

  /** Wall hexes (no enemy unit on them) a siege engine may assault: ordered, next to them since the start of its turn,
   *  not moved or battled (option SIEGE_ASSAULT). */
  static List<Hex> assaultTargets(Game g, Piece p) {
    List<Hex> l = new ArrayList<>();
    if (!g.engine(p) || !g.option("SIEGE_ASSAULT") || p.hex == null || p.moved > 0 || p.battled || (p.turnHex != null && !p.turnHex.equals(p.hex))) return l;
    for (Hex n : g.board.neighbours(p.hex)) if (g.wall(n) && g.unitAt(n) == null) l.add(n);
    return l;
  }
  /** The assault: 2 dice, a sword breaches the wall and the hex is removed from play (it becomes clear ground). A banner
   *  for each section destroyed; both gates destroyed win the battle. */
  static final class Assault implements Game.Proc {
    final int engine; final Hex wall; boolean done;
    Assault(Piece e, Hex w) { engine = e.id; wall = w; }
    @Override public Decision run(Game g) {
      if (done) return null;
      done = true;
      Piece e = g.piece(engine);
      e.battled = true;
      List<Face> f = g.rollDice(2);
      Game.Roll r = g.showRoll(e.side, Msg.of("roll.assault", Msg.p(e), wall), f, -1);
      r.hitFaces = EnumSet.of(Face.SWORD); r.flags = -1;
      boolean breach = f.contains(Face.SWORD);
      r.hits = breach ? 1 : 0;
      g.log("log.assault", Msg.p(e), wall, Msg.dice(f));
      if (!breach) { r.result = Msg.of("result.none"); return null; }
      r.result = Msg.of("result.breach");
      boolean gate = g.board.terrain(wall) == Terrain.CITY_GATE;
      g.scored.add("razed:" + wall);
      g.board.setTerrain(wall, Terrain.CLEAR);
      g.log("log.wallRazed", wall);
      g.gainBanner(e.side, Msg.of("banner.wallRazed", wall));
      if (g.phase == Phase.OVER) return null;
      if (gate) {
        boolean all = true;
        for (Map.Entry<Hex, Terrain> t : g.scenario.terrain.entrySet()) if (t.getValue() == Terrain.CITY_GATE && !g.scored.contains("razed:" + t.getKey())) all = false;
        if (all && g.option("GATES_WIN:" + e.side)) { g.winner = e.side; g.phase = Phase.OVER; g.endReason = "sudden-death"; g.log("log.gatesWin", e.side); }
      }
      return null;
    }
    @Override public boolean accept(Game g, Action a) { return false; }
  }
  /** BS09 (option FIRE_WALLS:side): that side's unit on a city wall hex sets a siege engine it battles on fire with any
   *  sword it rolls. */
  static boolean ignites(Game g, Piece a, Piece d) { return !d.isLeader() && g.engine(d) && a.side != d.side && g.wall(a.hex) && g.option("FIRE_WALLS:" + a.side); }

  // =============================================================== declaring a battle

  static void declare(Game g, Piece a, Hex t) {
    g.need(a.side == g.active && !a.isLeader(), "err.notYours");
    g.need(targets(g, a).contains(t), "err.badTarget", Msg.p(a), t);
    g.reveal(a);   // a hidden unit that battles is seen
    g.battleRollStart = g.rolls.size(); g.strengthAtCombat.clear();
    if (Siege.batters(g, a, t)) { g.push(new Siege.Batter(a, t)); return; }   // GC04: a ram at the wall
    if (assaultTargets(g, a).contains(t) && g.unitAt(t) == null) { g.push(new Assault(a, t)); return; }   // BS09
    Piece d = g.unitAt(t);
    if (XRules.duelTargets(g, a).contains(t)) { a.battled = true; g.push(new XRules.Duel(a.id, d.id)); return; }   // RH: the Duel of the Leaders
    if (d != null && d.dormant && g.option("WAKE_ALL:" + d.side)) for (Piece q : g.units(d.side)) if (q.dormant) { q.dormant = false; g.log("log.wakes", Msg.p(q)); }   // C3i14: one attacked, all of them
    g.push(new Battle(a, t, false));
    ready(g, a, d, Board.distance(a.hex, t) > 1 || Siege.across(g, a.hex, t));   // Confirmed rolls: the attacker's Ready
  }

  /** Confirmed rolls: the attacker presses Ready before an attack on d (fire when ranged), its dice shown. */
  static void ready(Game g, Piece a, Piece d, boolean ranged) {
    if (g.confirmRolls() && d != null && !d.gone && d.hex != null) g.push(new Confirm(a.side, a.id, d.id, diceByRules(g, a, d), ranged ? "prompt.confirmFire" : "prompt.confirmAttack", "READY"));
  }
  /** Confirmed rolls: side s sees a strike coming (a fire, a First Strike, a Battle Back) before its dice fall. */
  static void see(Game g, Side s, Strike st, Piece by, Piece at, String key) {
    if (g.confirmRolls()) g.push(new Confirm(s, by.id, at.id, diceOf(g, st, by, at), key, "SEEN"));
  }
  /** Confirmed rolls (Game.CONFIRM_ROLLS, as CCN UE's ReadyProc and AckProc, and Medieval's Confirm): one side presses
   *  READY (it is about to roll) or SEEN (it has seen the other side's roll coming): the piece rolling, its target and its
   *  dice are shown first. A logged RESPOND, so replays, undo and online play work as for any other step. */
  static final class Confirm implements Game.Proc {
    final Side side; final int pieceId, targetId, dice; final String key, option; boolean done;
    Confirm(Side side, int pieceId, int targetId, int dice, String key, String option) { this.side = side; this.pieceId = pieceId; this.targetId = targetId; this.dice = dice; this.key = key; this.option = option; }
    @Override public Decision run(Game g) {
      Piece p = g.piece(pieceId), t = g.piece(targetId);
      if (done || p.gone || t.gone || p.hex == null || t.hex == null) return null;
      Decision d = g.dec(Decision.Kind.RESPOND, side, key, Msg.p(p), Msg.p(t), dice);
      d.options.add(option); d.pieces.add(p.id); d.hexes.add(t.hex); d.subject = (p.side == side ? p : t).id;   // the deciding side's own piece (Epic seats: its commander answers)
      return d;
    }
    @Override public boolean accept(Game g, Action a) {
      if (done || a.type != Action.Type.RESPOND || !option.equals(a.arg(0))) return false;
      done = true; return true;
    }
  }
  /** The dice a strike will roll, for its confirmation (0 if they cannot be worked out here). */
  static int diceOf(Game g, Strike s, Piece by, Piece at) { try { return Math.max(0, s.dice(g, by, at)); } catch (RuntimeException e) { return 0; } }

  /** Shared by the steps of one combat sequence: one leader casualty check per unit; warriors' strength at its start. */
  static final class Seq implements java.io.Serializable {
    final Set<Integer> checked = new HashSet<>();
    final Map<Integer, Boolean> fullAtStart = new HashMap<>();
    boolean hero = true;   // MM00 HERO_CHECKS: the strike now being resolved is a close combat by a unit with a leader
    boolean full(Piece p) { return fullAtStart.computeIfAbsent(p.id, k -> p.full()); }
  }

  // =============================================================== one battle by an ordered unit

  /** A battle: Ranged Combat, or Close Combat with its Evade/First Strike, advance, bonus combat and Battle Back. */
  static final class Battle implements Game.Proc {
    final int att; final Hex target; final boolean bonus; final Seq seq = new Seq();
    int stage; Strike strike, firstStrike, back; int defId; boolean ranged, evaded, cavExtraOffered, fogTried, wallStruck, bbAsked, pilumDone;
    /** X53: FIRE_ADJ_KINDS, the attacker was asked whether to fire at the adjacent enemy or close-combat it (fireAdj: fire). */
    boolean fireAsked, fireAdj;
    /** JD127 Dositheus: the named enemy leader with the unit he charges (0: none). */
    int dosLeader;
    Hex vacated, attHex;

    Battle(Piece a, Hex t, boolean bonus) { att = a.id; target = t; this.bonus = bonus; }

    @Override public Decision run(Game g) {
      Decision r = run0(g);
      if (r == null && !g.procs.isEmpty() && g.procs.peek() == this && g.scored.remove("impetuous:" + att)) impetuous(g, g.piece(att));   // DC09: the battle and its bonus are over
      return r;
    }
    /** DC09 optional IMPETUOUS:SIDE=KIND: having destroyed a unit, the horse rolls 2 dice; a red symbol and it is lost in pursuit. */
    private static void impetuous(Game g, Piece a) {
      if (a == null || a.gone || a.hex == null) return;
      List<Face> f = g.rollDice(2);
      g.showRoll(a.side, Msg.of("roll.impetuous", Msg.p(a)), f, a.id);
      if (!f.contains(Face.HEAVY)) { g.log("log.impetuousHolds", Msg.p(a), Msg.dice(f)); return; }
      Piece led = g.attachedLeader(a);
      g.removeNoBanner(a, "log.impetuousLost");
      if (led != null) g.removeNoBanner(led, "log.impetuousLost");
    }
    static boolean impetuousKind(Game g, Piece a) { return !a.isLeader() && g.option("IMPETUOUS:" + a.side + "=" + a.kind); }

    private Decision run0(Game g) {
      Piece a = g.piece(att);
      switch (stage) {
        case 0: {
          Piece d = enemyAt(g, target, a.side);
          if (d == null) return null;
          if (!fireAsked && !bonus && XRules.fireAdjChoice(g, a, target)) {   // X53: fire at the adjacent enemy, or close combat
            fireAsked = true;
            Decision dd = g.dec(Decision.Kind.FIRE_OR_CLOSE, a.side, "prompt.fireOrClose", Msg.p(a), Msg.p(d));
            dd.options.add("CLOSE"); dd.options.add("FIRE"); dd.subject = a.id;
            return dd;
          }
          defId = d.id; attHex = a.hex;
          boolean volley = XRules.pilumVolley(g, a) && Board.distance(a.hex, target) == 1;   // X19
          ranged = Board.distance(a.hex, target) > 1 || Siege.across(g, a.hex, target) || volley || XRules.wallFire(g, a, target) || g.templeFire(a, target) || fireAdj;   // X53: chosen fire at an adjacent enemy   // JB11   // X38: fire off the walls   // GC04 6.4: over the wall, only fire
          a.battled = true;
          if (!ranged) XRules.cavAttacked(g, a, d);   // JB20: the Albanian first attack
          if (ranged && !machineReady(g, a)) { stage = 9; return null; }   // JB16: the engine not ready, the order wasted
          if (ranged) { a.fires++; seq.full(a); if (!d.isLeader()) seq.full(d); g.log("log.fires", Msg.p(a), Msg.p(d)); strike = new Strike(seq, a, d, Strike.Type.RANGED);
            if (volley) { strike.pilumDice = 2; XRules.pilumUsed(g, a); g.log("log.pilumThrown", Msg.p(a), Msg.p(d)); }
            if (Siege.pourOil(g, a, d)) { strike.oil = true; a.oil = false; g.log("log.hotOil", Msg.p(a), Msg.p(d)); }   // GC04 2.3: the hot oil, used once
            stage = 9; g.push(strike); see(g, d.side, strike, a, d, "prompt.seeFire"); return null; }   // Confirmed rolls: the target's side sees it coming
          if (XRules.unreliable(g, a) && XRules.unreliableFails(g, a, true)) { stage = 9; return null; }   // X51: the turncoat horse refuses
          seq.full(a); if (!d.isLeader()) seq.full(d);
          g.log(bonus ? "log.bonusCombat" : "log.closeCombat", Msg.p(a), Msg.p(d));
          if (d.isLeader()) { strike = new Strike(seq, a, d, Strike.Type.CLOSE); stage = 9; g.push(strike); return null; }
          stage = 1;
          List<String> opts = responses(g, a, d);
          if (opts.size() > 1 || respondPossible(g, a, d) || g.confirmRolls()) {   // pause whenever a First Strike could be held (hidden hands)   // Confirmed rolls: the defender always confirms
            Decision dd = g.dec(Decision.Kind.RESPOND, d.side, "prompt.respond", Msg.p(d), Msg.p(a));
            dd.options.addAll(opts); dd.subject = d.id;
            return dd;
          }
          stage = 2;
          return run(g);
        }
        case 2: {   // stand: the attack
          Piece d = g.piece(defId);
          if (!pilumDone) {   // X19: a Roman unit's pilum, thrown once just before its first Close Combat (X23: both sides' legions, the attacker's first)
            Piece thrower = XRules.pilumReady(g, a) ? a : XRules.pilumReady(g, d) ? d : null;
            if (XRules.ambushStrips(g, a, d)) { XRules.pilumUsed(g, d); g.log("log.pilumLost", Msg.p(d)); if (thrower == d) thrower = null; }   // X23: surprised by the ambush, the pilum is lost
            if (thrower == d && XRules.pilumSurprise(g, a, d) && XRules.pilumSurpriseRoll(g, d)) thrower = null;
            if (thrower != null && XRules.pilumRushed(g, thrower) && XRules.pilumSurpriseRoll(g, thrower)) { thrower = thrower == a && XRules.pilumReady(g, d) ? d : null; if (thrower != null && XRules.pilumRushed(g, thrower) && XRules.pilumSurpriseRoll(g, thrower)) thrower = null; }   // X32: the opening rush, either way   // X29: surprised in the Nervii rush, the pilum may be lost
            if (thrower == null) pilumDone = true;
            else {
              Piece victim = thrower == a ? d : a;
              XRules.pilumUsed(g, thrower); g.log("log.pilumThrown", Msg.p(thrower), Msg.p(victim));
              Strike ps = new Strike(seq, thrower, victim, Strike.Type.RANGED); ps.pilumDice = 1;
              stage = 14; g.push(ps); return null;
            }
          }
          if (!wallStruck && firstStrike == null && g.climbWall(d.hex) && !(g.wall(a.hex))) {   // a defender on a scalable wall battles first
            wallStruck = true;
            g.log("log.wallFirst", Msg.p(d));
            firstStrike = new Strike(seq, d, a, Strike.Type.FIRST_STRIKE);
            stage = 10; g.push(firstStrike); see(g, a.side, firstStrike, d, a, "prompt.seeFirstStrike"); return null;
          }
          Piece dl = g.dositheusTarget(a, d); if (dl != null) dosLeader = dl.id;   // JD127
          strike = new Strike(seq, a, d, bonus ? Strike.Type.BONUS : Strike.Type.CLOSE);
          stage = 3; g.push(strike); return null;
        }
        case 11: {  // "First Strike?" found none: the defender answers again (stand or evade)
          Piece d = g.piece(defId);
          List<String> opts = responses(g, a, d);
          if (opts.size() > 1 || respondPossible(g, a, d) || g.confirmRolls()) { stage = 1; Decision dd = g.dec(Decision.Kind.RESPOND, d.side, "prompt.respond", Msg.p(d), Msg.p(a)); dd.options.addAll(opts); dd.subject = d.id; return dd; }
          stage = 2; return run(g);
        }
        case 14: {  // X19: after the pilum
          if (a.gone || !attHex.equals(a.hex)) { g.log("log.firstStrikeStops", Msg.p(a)); return null; }
          Piece d = g.piece(defId);
          if (d.gone || !target.equals(d.hex)) { stage = 3; return run(g); }
          stage = 2; return run(g);
        }
        case 10: {  // after the defender's First Strike: the attacker, if still in place, attacks as ordered
          if (XRules.assassinNow(g)) { g.push(new XRules.Assassin(false)); return null; }   // X80: the centurion, once the strike is made
          if (a.gone || !attHex.equals(a.hex)) { g.log("log.firstStrikeStops", Msg.p(a)); return null; }
          Piece d = g.piece(defId);
          if (d.gone || !target.equals(d.hex)) return null;
          stage = 2; return run(g);
        }
        case 3: {   // after the attack: advance, or Battle Back
          Piece d = g.piece(defId);
          if (dosLeader != 0) { Piece dl = g.piece(dosLeader); dosLeader = 0; if (!g.dositheus(a, d, dl, target) || g.phase == Phase.OVER) return null; }   // JD127: Dositheus' charge at Gorgias
          if (a.gone || evaded) return null;
          if ((d.gone || !target.equals(d.hex)) && XRules.noAdvance(g, a)) return null;   // X45: the oxen carts never advance
          if (d.gone || !target.equals(d.hex)) {   // eliminated or retreated: successful Close Combat
            if (d.gone && !d.isLeader() && impetuousKind(g, a) && g.scored.add("impetuousTurn:" + g.turn())) g.scored.add("impetuous:" + a.id);   // DC09: once a turn
            if (!canAdvance(g, a, target)) return null;
            if (g.omenHalts(a, target)) return null;   // TT38: the Pear Tree of Theoclus
            stage = 4; vacated = target;
            Decision dd = g.dec(Decision.Kind.ADVANCE, a.side, "prompt.advance", Msg.p(a), target);
            dd.hexes.add(target); dd.canDecline = true; dd.subject = a.id;
            return dd;
          }
          if (firstStrike != null || evaded) return null;
          if (g.tower(d) || (d.emplaced && d.kind.warMachine()) || XRules.cmdChariot(g, d)) return null;   // RH: a chariot never battles back   // (X19: a wagon battles back)   // TT28: a tower never battles back; X11: nor a war machine
          if (XRules.inSwollen(g, d)) return null;   // X45: no battle back from the swollen river
          if (XRules.aec(g, d) && (a.isLeader() || !a.kind.elephant())) return null;   // X10: the anti-elephant chariots battle back only at elephants
          if (g.option(Game.RV1) && !bbAsked) {   // RV1: Battle Back is not mandatory (Battle FAQ: "key word is MAY")
            bbAsked = true; stage = 12;
            Decision dd = g.dec(Decision.Kind.BATTLE_BACK, d.side, "prompt.battleBack", Msg.p(d), Msg.p(a));
            dd.options.add("BATTLE_BACK"); dd.options.add("NO_BATTLE_BACK"); dd.subject = d.id;
            return dd;
          }
          stage = 8;
          g.log("log.battleBack", Msg.p(d), Msg.p(a));
          back = new Strike(seq, d, a, Strike.Type.BATTLE_BACK);
          g.push(back); see(g, a.side, back, d, a, "prompt.seeBattleBack"); return null;   // Confirmed rolls: the attacker sees the Battle Back coming
        }
        case 5: {   // advanced: the cavalry's extra hex
          if (!bonus && a.kind.cavalry() && !cavExtraOffered && cavExtraAllowed(g, a) && !XRules.steepClimb(g, a, a.hex)) {   // X66: the momentum move stops on a steep hill
            cavExtraOffered = true;
            List<Hex> hs = new ArrayList<>();
            for (Hex n : g.board.neighbours(a.hex)) if (Moves.enterable(g, a, n) && !Siege.across(g, a.hex, n) && g.unitAt(n) == null && (g.leaderAt(n) == null || (g.leaderAt(n).side == a.side && g.attachedLeader(a) == null && !g.druid(g.leaderAt(n))))) hs.add(n);
            if (!hs.isEmpty()) {
              stage = 6;
              Decision dd = g.dec(Decision.Kind.ADVANCE, a.side, "prompt.cavExtra", Msg.p(a));
              dd.hexes.addAll(hs); dd.canDecline = true; dd.subject = a.id;
              return dd;
            }
          }
          stage = 6; return run(g);
        }
        case 6: {   // bonus Close Combat
          if (bonus || !bonusAllowed(g, a)) return null;
          if (a.kind.cavalry() && XRules.steepClimb(g, a, a.hex)) return null;   // X66: no momentum attack from a steep hill
          List<Hex> hs = new ArrayList<>();
          for (Hex n : g.board.neighbours(a.hex)) if (enemyAt(g, n, a.side) != null && !XRules.clearOnly(g, a, n) && !Siege.across(g, a.hex, n) && !XRules.cavBars(g, a, a.hex, n) && !XRules.gateBars(g, a, a.hex, n) && !XRules.noBroken(g, a, n) && !XRules.cavNoFort(g, a, n) && !XRules.hillSafe(g, enemyAt(g, n, a.side)) && !XRules.palisadeFrontBars(g, a, a.hex, n) && !XRules.untouchable(g, enemyAt(g, n, a.side), false) && !XRules.aecBars(g, a, enemyAt(g, n, a.side)) && !XRules.wetBarred(g, a, n)) hs.add(n);
          if (hs.isEmpty()) return null;
          boolean mustBag = false;   // TT14: having attacked a unit next to the baggage, the bonus attack must be on the baggage
          for (Hex n : hs) { Piece e = g.unitAt(n); if (g.baggage(e) && Board.distance(target, n) == 1) { hs.clear(); hs.add(n); mustBag = true; break; } }
          stage = 7;
          Decision dd = g.dec(Decision.Kind.BONUS_ATTACK, a.side, "prompt.bonus", Msg.p(a));
          dd.hexes.addAll(hs); dd.canDecline = !mustBag; dd.subject = a.id;
          return dd;
        }
        case 13: {  // RV1: the defender battles back after all
          Piece d = g.piece(defId);
          stage = 8;
          g.log("log.battleBack", Msg.p(d), Msg.p(a));
          back = new Strike(seq, d, a, Strike.Type.BATTLE_BACK);
          g.push(back); see(g, a.side, back, d, a, "prompt.seeBattleBack"); return null;   // Confirmed rolls: the attacker sees the Battle Back coming
        }
        default: return null;   // 1, 4, 7, 12: waiting for input (handled in accept); 8, 9: done
      }
    }

    @Override public boolean accept(Game g, Action a) {
      Piece at = g.piece(att);
      if (stage == 0 && fireAsked && g.decision != null && g.decision.kind == Decision.Kind.FIRE_OR_CLOSE) {   // X53
        if (a.type != Action.Type.RESPOND || !g.decision.options.contains(a.arg(0))) return false;
        fireAdj = a.arg(0).equals("FIRE");
        return true;
      }
      switch (stage) {
        case 1: {
          if (a.type != Action.Type.RESPOND) return false;
          Piece d = g.piece(defId);
          String o = a.arg(0);
          if (!responses(g, at, d).contains(o)) return false;
          if (!o.equals("EVADE") && XRules.unreliable(g, d) && responses(g, at, d).contains("EVADE") && XRules.unreliableFails(g, d, false)) o = "EVADE";   // X51: it evades anyway
          if (o.equals("EVADE")) { evaded = true; g.log("log.evades", Msg.p(d)); strike = new Strike(seq, at, d, Strike.Type.EVADE); stage = 3; g.push(strike); return true; }
          if (o.equals("AMBUSH")) {   // C3i21: the hidden light infantry springs out beside the cavalry and strikes first
            Piece amb = g.ambusher(d.side); Hex ah = g.ambushHexes(at, d).get(0);
            g.need(g.hands.get(d.side).contains(Card.ORDER_LIGHT), "err.cardNotInHand"); g.hands.get(d.side).remove(Card.ORDER_LIGHT); g.discard.add(Card.ORDER_LIGHT); g.firstStrikeDraws.add(d.side);
            amb.hex = ah; amb.reserve = null; g.shown();   // the hidden ambushers are seen: no undo past here
            g.log("log.ambush", d.side, Msg.p(amb), amb.hex);
            firstStrike = new Strike(seq, amb, at, Strike.Type.FIRST_STRIKE); firstStrike.ambush = true;
            stage = 10; g.push(firstStrike); see(g, at.side, firstStrike, amb, at, "prompt.seeFirstStrike"); return true;
          }
          if (o.equals("FIRST_STRIKE_TRY") && !g.solo.tryFs(g, d.side)) { fogTried = true; stage = 11; return true; }
          if (o.equals("FIRST_STRIKE") || o.equals("FIRST_STRIKE_TRY")) {
            if (g.solo != null) { g.solo.removeFs(g, d.side); g.discard.add(Card.FIRST_STRIKE); if (g.solo.mode == Solo.Mode.PO3) g.firstStrikeDraws.add(d.side); }
            else { g.need(g.hands.get(d.side).contains(Card.FIRST_STRIKE), "err.cardNotInHand"); g.hands.get(d.side).remove(Card.FIRST_STRIKE); g.discard.add(Card.FIRST_STRIKE); g.firstStrikeDraws.add(d.side); if (g.allies != null) g.allies.fsPlayed(d); }
            g.log("log.firstStrike", d.side, Msg.p(d));
            XRules.assassinCard(g, d.side);   // X80: the centurion tries after the strike
            firstStrike = new Strike(seq, d, at, Strike.Type.FIRST_STRIKE);
            stage = 10; g.push(firstStrike); see(g, at.side, firstStrike, d, at, "prompt.seeFirstStrike"); return true;
          }
          stage = 2; return true;
        }
        case 12: {
          if (a.type != Action.Type.RESPOND) return false;
          String o = a.arg(0);
          if (o.equals("NO_BATTLE_BACK")) { g.log("log.noBattleBack", Msg.p(g.piece(defId)), Msg.p(at)); stage = 8; return true; }
          if (!o.equals("BATTLE_BACK")) return false;
          stage = 13; return true;
        }
        case 4: {
          if (a.type == Action.Type.DECLINE) { stage = 8; return true; }
          if (a.type != Action.Type.ADVANCE || !a.hex(0).equals(vacated)) return false;
          advance(g, at, vacated, "log.momentum");
          stage = 5; return true;
        }
        case 6: {
          if (a.type == Action.Type.DECLINE) { return true; }
          if (a.type != Action.Type.ADVANCE) return false;
          Hex h = a.hex(0);
          if (!g.decision.hexes.contains(h)) return false;
          advance(g, at, h, "log.cavExtra");
          return true;
        }
        case 7: {
          if (a.type == Action.Type.DECLINE) { stage = 8; return true; }
          if (a.type != Action.Type.BONUS_ATTACK) return false;
          Hex h = a.hex(0);
          if (!g.decision.hexes.contains(h)) return false;
          stage = 8;
          g.procs.pop();   // this battle is over; the bonus battle is its own
          g.push(new Battle(at, h, true));
          ready(g, at, enemyAt(g, h, at.side), false);   // Confirmed rolls: Ready for the bonus Close Combat
          return true;
        }
        default: return false;
      }
    }

    /** The defender's choices: stand, Evade (if eligible and it has room), First Strike (if in hand). */
    /**
     * Hidden hands (as CCSB UE, Mark 4 Nov 2026): the defender is asked whenever he could be holding a First Strike as
     * far as the attacker can see (copies not in the discards, in the attacker's hand or in play), so that a pause never
     * tells the attacker the defender holds one. New games only (option FS_PAUSE, set when a game starts); solo card
     * systems keep their own First Strike rules.
     */
    /** Whether a First Strike could still answer, judged only from what both players see (discard pile and face-up
     *  cards): never from the attacker's hand or the deck, which would tell the defender where the copies are (core
     *  v0.202.3, reactions row). */
    private boolean respondPossible(Game g, Piece a, Piece d) {
      if (g.allies != null) g.allies.point(g, d.side, g.allies.armyOf(d));
      if (g.options.contains(Game.RS1) && ambushPossible(g, a, d)) return true;   // C3i21: the ambush too, from what both players see
      if (!g.options.contains("FS_PAUSE") || g.solo != null || g.hands.get(d.side).isEmpty() || g.surprise(d.side)) return false;   // JD41: no First Strike when surprised
      int fs = g.board.isEpic() ? Card.FIRST_STRIKE.epicCount : Card.FIRST_STRIKE.count;
      for (Card c : g.discard) if (c == Card.FIRST_STRIKE) fs--;
      if (!g.options.contains(Game.RS1)) for (Card c : g.hands.get(a.side)) if (c == Card.FIRST_STRIKE) fs--;   // games before 0.1.393 replay as they were played
      if (g.epic != null) { for (Card c : g.epic.playedCards) if (c == Card.FIRST_STRIKE) fs--; }
      else if (g.played == Card.FIRST_STRIKE) fs--;
      return fs > 0;
    }
    /** C3i21: whether the hidden light infantry could spring, judged from what both players see: an Order Light Troops
     *  copy not in the discard pile or face up, and room beside both units (never from the defender's own hand). */
    private static boolean ambushPossible(Game g, Piece a, Piece d) {
      if (g.solo != null || g.hands.get(d.side).isEmpty() || d.isLeader() || a.isLeader() || d.kind != Kind.LC || !a.kind.mounted() || !g.option("AMBUSH:" + d.side) || g.ambusher(d.side) == null) return false;
      int n = Card.ORDER_LIGHT.count - Collections.frequency(g.discard, Card.ORDER_LIGHT) - (g.played == Card.ORDER_LIGHT ? 1 : 0);
      if (n <= 0) return false;
      for (Hex h : g.board.neighbours(d.hex)) if (g.board.adjacent(h, a.hex) && g.unitAt(h) == null && g.leaderAt(h) == null && Moves.enterable(g, g.ambusher(d.side), h)) return true;
      return false;
    }
    private List<String> responses(Game g, Piece a, Piece d) {
      if (g.allies != null) g.allies.point(g, d.side, g.allies.armyOf(d));   // four players: the First Strike comes from the attacked unit's army's hand
      List<String> o = new ArrayList<>(); o.add("STAND");
      if (canEvade(g, d, a)) o.add("EVADE");
      if (g.surprise(d.side)) { }   // JD41: surprised, no First Strike
      else if (g.solo != null) { if (!fogTried) o.addAll(g.solo.fsResponses(g, d.side)); }
      else if (g.mayHold(d.side, Card.FIRST_STRIKE)) o.add("FIRST_STRIKE");   // (hidden hands: while a hidden card may be one)
      if (g.solo == null && !g.ambushHexes(a, d).isEmpty()) o.add("AMBUSH");
      return o;
    }
    private boolean canAdvance(Game g, Piece a, Hex to) {
      if (a.fixed || a.gone || a.hex == null || g.baggageStopped(a)) return false;   // TT14: the baggage taken   // (caltrops may have destroyed the attacker)   // 306: the recruits stay in the camp
      if (a.kind.warMachine()) return false;
      if (g.looting(a)) return false;   // BS07: the Egyptians loot the camp
      if (g.occupied(to) || !Moves.enterable(g, a, to) || XRules.swollen(g, to)) return false;   // X45: never into the swollen river
      if (Siege.across(g, a.hex, to) || XRules.bridgeCut(g, a.hex, to) || XRules.cavBars(g, a, a.hex, to)) return false;
      if (g.option("CAMP_NO_HORSE") && !a.isLeader() && a.kind.elephant() && g.board.terrain(to) == Terrain.CAMP) return false;   // JD42: no elephant advances into a camp   // GC04: not over an intact wall; X05: onto the bridge only from its ends
      if (g.wallSideBarred(a.hex, to) || g.hillCut(to, a.hex) || XRules.worksStay(g, a, a.hex, to)) return false;   // X67: not out of the camp from its works   // BS09: the outer wall only from the ramp; AC09: not up out of the pass
      Terrain here = g.board.terrain(a.hex);
      if ((here == Terrain.FORDABLE_RIVER || (here == Terrain.MARSH && !g.option("MIRE"))) && (a.moved > 0 || (g.option(Game.RV1) && !a.hex.equals(a.turnHex)))) return false;   // only a unit that started the turn there advances out (RV1: a Momentum Advance into it counts too)
      return true;
    }
    private boolean cavExtraAllowed(Game g, Piece a) {
      if (a.gone || a.hex == null) return false;
      if (Moves.stops(g, a, a.hex)) return false;
      return true;
    }
    private boolean bonusAllowed(Game g, Piece a) {
      if (a.gone || g.baggageStopped(a)) return false;
      if (a.climbed) return false;
      if (g.scored.contains("noBonus:" + g.turn + ":" + a.id)) return false;   // X33: shot at by a Parthian horse archer
      if (XRules.rushLimited(g, a)) return false;   // X19: Barbarian Rush
      boolean ok = a.kind.bonusWithoutLeader() || (a.kind.foot && !a.kind.warMachine() && g.attachedLeader(a) != null) || XRules.momentumFree(g, a);   // X41: the veteran 6th
      if (!ok) return false;
      Terrain t = g.board.terrain(a.hex);
      if (t == Terrain.FOREST && !a.kind.forestFighter()) return false;
      if (t == Terrain.BROKEN && a.kind.mounted() && !g.option("DITCH")) return false;
      if (t == Terrain.BROKEN && (g.option("TRENCH") || g.option("BADLANDS"))) return false;   // X40: nor into the badlands   // BR07: advanced into a trench: no more battle this turn
      return true;
    }
    private void advance(Game g, Piece a, Hex to, String key) {
      Piece l = g.attachedLeader(a);
      Hex from = a.hex;
      a.hex = to; if (l != null) l.hex = to;
      XRules.pairFollow(g, a, from, to, l, null);   // X45: a second leader goes too
      g.log(key, Msg.p(a), from, to);
      if (g.option("STEEP_HILLS") && g.board.terrain(to) == Terrain.HILL && g.board.terrain(from) != Terrain.HILL) a.climbed = true;   // 223: no bonus combat after advancing up
      Moves.tearRampart(g, a, to);
      XRules.hedgehogEntered(g, a, to);   // JB17
      XRules.worksTaken(g, a, to);   // JB21
      XRules.leaderDespair(g, a, to);   // JB21: a momentum advance too
      XRules.palisadeAdvance(g, a, from, to);   // X14
      g.entrenchLeft(a, from, to);   // TT49
      Piece lone = g.leaderAt(to);
      if (lone != null && lone != l) g.log("log.leaderAttaches", Msg.p(lone), Msg.p(a));
      if (g.wetHex(to)) marshCheck(g, a, Msg.of("roll.marsh"));
      if (XRules.wet(g, to)) a.climbed = true;   // X10: no Momentum Combat out of the wetlands
      Moves.capture(g, a);
    }
  }

  // =============================================================== Evade eligibility

  static boolean canEvade(Game g, Piece d, Piece a) {
    if (d.isLeader() || XRules.chariotRout(g, d) || XRules.ditchHold(g, d) || XRules.mireNoEvade(g, d) || XRules.noEvadeEarly(g, d) || g.option("NO_EVADE:" + d.side) || g.noEvadeFirst(d) || XRules.evadeBarred(g, d, a) || g.baggage(d) || g.fixedFlags(d)) return false;   // X35: EVADE_ONLY; X38: the ditch   // TT14: the baggage never evades; TT42: nor the archers in the fortress   // X05: the ambushed never evade   // X04: the scythed chariots never evade
    Kind k = XRules.evadeAs(g, d), ak = a.kind;   // X12: heavy cavalry evade as medium
    boolean ok;
    if (k.weight == Weight.LIGHT && k != Kind.AX) ok = true;   // light units (incl. light barbarian chariots, light war machines)
    else if (k == Kind.AX && g.option("PELTASTS")) ok = ak.foot;   // AC04: the peltasts evade infantry
    else if (g.tower(d) || g.engine(d)) ok = false;   // TT28: a tower never evades; BS09: nor a siege engine
    else if (k.warMachine()) ok = true;
    else if (XRules.armsEvade(g, d, a)) ok = true;   // X27: Caesar's horse beside its light infantry
    else if (XRules.auxEvade(g, d, a) || XRules.auxEvadeKinds(g, d, a) || d.specialIs("Numidian Guard")) ok = true;   // X12: Carthaginian auxilia evade Roman legionaries   // X06: Masinissa's guard always may   // X03: Roman auxilia evade a phalanx
    else if (k == Kind.MC || k.camel()) ok = ak.foot || (ak.mounted() && ak.weight == Weight.HEAVY);
    else if (k == Kind.HC || k == Kind.HCC || k == Kind.HCH) ok = ak.foot || ak.elephant();
    else ok = false;
    if (ok && XRules.safeEnd(g)) return !XRules.safeEvadeSteps(g, d, d.hex, d.hex, 2).isEmpty() || !XRules.safeEvadeSteps(g, d, d.hex, d.hex, 1).isEmpty();   // X34: only to a hex clear of the enemy
    return ok && (XRules.anyEvade(g, d, d.hex, evadeSteps(g, d, d.hex)).stream().anyMatch(h -> !XRules.exitNear(g, d, h)) || !throughHexes(g, d).isEmpty());   // X28: not toward the exit early   // JB06: or through a friend   // X16: Numidian horse any direction
  }
  /** EVADE_THROUGH:special (JB06 the Balearic slingers): the empty hexes an evading unit reaches through a friendly unit in
   *  the first hex of its path (two hexes in one step). */
  static List<Hex> throughHexes(Game g, Piece u) {
    List<Hex> l = new ArrayList<>();
    if (!g.evadeThrough(u) || u.hex == null || XRules.cavFree(g, u) || XRules.ambushRetreat(g) || g.flee(u, u.hex) != null) return l;
    Side edge = g.retreatEdge(u, u.hex);
    if (edge == null) return l;
    for (Hex n : g.board.rearNeighbours(u.hex, edge)) {
      Piece f = g.unitAt(n);
      if (f == null || f.side != u.side || !Moves.enterable(g, u, n)) continue;
      for (Hex m : evadeSteps(g, u, n)) if (!l.contains(m) && !g.druid(g.leaderAt(m)) && !XRules.passOnly(g, m)) l.add(m);
    }
    return l;
  }
  /** MACHINE_READY:KIND=FACES (JB16): before that kind of war machine fires it rolls a die; on one of those faces (S sword,
   *  F flag/banner) it is not ready and does not fire. */
  static boolean machineReady(Game g, Piece a) {
    if (a.isLeader() || !a.kind.warMachine()) return true;
    String k = "MACHINE_READY:" + a.kind.name() + "=";
    for (String o : g.rules()) if (o.startsWith(k)) {
      Face f = g.rollDie();
      Game.Roll r = g.showRoll(a.side, Msg.of("roll.machineReady"), Collections.singletonList(f), a.id);
      boolean fail = (f == Face.SWORD && o.indexOf('S', k.length()) >= 0) || (f == Face.FLAG && o.indexOf('F', k.length()) >= 0);
      r.result = Msg.of(fail ? "result.notReady" : "result.ready");
      g.log(fail ? "log.machineNotReady" : "log.machineReady", Msg.p(a), Msg.dice(Collections.singletonList(f)));
      return !fail;
    }
    return true;
  }
  /** Hexes an evading (or retreating) unit may step to from h: one row nearer its own side, empty or a lone friendly leader. */
  static List<Hex> evadeSteps(Game g, Piece u, Hex h) {
    if (XRules.cavFree(g, u)) return XRules.cavSteps(g, u, h);   // X12: the Carthaginian cavalry, any direction
    if (XRules.ambushRetreat(g)) return XRules.ambushSteps(g, u, h);   // X05: the ambush's own retreats
    List<Hex> l = new ArrayList<>();
    Piece led = g.attachedLeader(u);
    Side edge = g.retreatEdge(u, h);
    if (edge == null) return l;   // 618: a Spartan on a ford goes no further
    Integer flee = g.flee(u, h);   // AC09: toward a side edge
    List<Hex> back = new ArrayList<>();
    if (flee == null && XRules.eitherOpen(g, u, h)) { back.addAll(g.board.rearNeighbours(h, Side.TOP)); back.addAll(g.board.rearNeighbours(h, Side.BOTTOM)); }   // X61: either way
    else if (flee == null) back = g.board.rearNeighbours(h, edge);
    else for (Hex n : g.board.neighbours(h)) if (flee == 0 ? n.x() != h.x() : Integer.signum(n.x() - h.x()) == flee) back.add(n);
    for (Hex n : back) {
      Piece un = g.unitAt(n);
      if ((!Moves.enterable(g, u, n) && !XRules.towerPass(g, u, n)) || (un != null && !(un.emplaced && un.side == u.side && !u.emplaced) && !XRules.passUnit(g, u, un) && !XRules.tokenFor(g, u, un))) continue;   // RL01: onto the token defenders
      if (XRules.swollen(g, n)) continue;   // X45: never into the swollen river   // X11: onto a friendly war machine's hex; X78: through the tower, never ending there
      if (g.hillCut(n, h)) continue;   // AC09: not up out of the pass
      if (XRules.seaRetreatBars(g, u, n)) continue;   // X36: never back into the sea
      if (g.building(n)) continue;   // RV1: no retreat or evade onto a building
      if (XRules.worksEnemy(g, u, n) || XRules.fortEnemy(g, u, n)) continue;   // X44: never into the enemy camp-works; X73: nor its camps and ramparts
      if (Siege.across(g, h, n)) continue;   // GC04 5.3: off the wall only into a siege tower
      Piece ld = g.leaderAt(n);
      if (ld != null && (ld.side != u.side || (led != null && ld != led))) continue;
      l.add(n);
    }
    return l;
  }

  // =============================================================== a strike: one roll of battle dice

  /** Hits on leader helmets in close combat: a friendly leader attached or adjacent (not for elephants); the Sacred Band
   *  always. Also counted by Manual dice at a target (EP4). */
  /** HORSE_GODS:SIDE=KIND:CARD/CARD (GI04 Castor and Pollux): units of that kind ordered by one of those cards act as if
   *  a leader were with them (helmets hit; a flag may be ignored when the enemy battles back). */
  static boolean horseGods(Game g, Piece a) {
    if (a == null || a.isLeader() || a.kind == null || !a.ordered || a.side != g.active) return false;
    for (String o : g.rules()) if (o.startsWith("HORSE_GODS:" + a.side + "=")) {
      String[] w = o.substring(o.indexOf('=') + 1).split(":");
      Card c = g.cardOf(a);
      if (a.kind.name().equals(w[0]) && c != null && java.util.Arrays.asList(w[1].split("/")).contains(c.name())) return true;
    }
    return false;
  }
  static boolean helmetsHit(Game g, Piece a) {
    if (a.leaderHitsAlways()) return true;
    if (g.devotioTurn(a)) return true;   // JD19, JD23: the turn after the Act of Devotio
    if (horseGods(g, a)) return true;   // GI04: Castor and Pollux ride with the Roman horse
    for (String o : g.rules()) if (o.startsWith("LEADER_HITS:") && a.specialIs(o.substring(12))) return true;   // MMcG01: the Companions hit on helmets even with no leader
    if (a.kind.elephant()) return g.option("ELEPHANT_LEADER_HIT:" + a.side) && g.attachedLeader(a) != null;   // JD: one helmet hits with a leader attached (capped below)
    if (g.attachedLeader(a) != null && XRules.leaderHelps(g, g.attachedLeader(a), a) && !XRules.noHelmet(g, g.attachedLeader(a))) return true;   // X45: Hannibal cancels but gives no helmets
    if (g.option("LEADER_OWN:" + a.side)) return false;   // C3i21: the Alamanni leaders help only the unit they are with
    for (Hex n : g.board.neighbours(a.hex)) { Piece l = g.leaderAt(n); if (l != null && l.side == a.side && !g.poorLeader(l) && !XRules.leaderOwnOnly(g, l) && XRules.leaderHelps(g, l, a) && !XRules.nearFootOnly(g, l, a) && !XRules.hedged(g, n, a.hex)) return true; }   // MF17: satraps help only their own unit; X29: not through a hedge
    return false;
  }
  static final class Strike implements Game.Proc {
    enum Type { RANGED, CLOSE, BONUS, BATTLE_BACK, FIRST_STRIKE, EVADE, PARTHIAN, ROLLING }
    final Seq seq; final int att, def; final Type type;
    int stage, flags, ignored, maxIgnore, hitsDone, pilumDice; boolean leaderAttachedBefore, ambush, oil, leaderSword, swordsRolled;   // X19: pilumDice, a pilum throw
    Hex defHex;

    /** Power of Three First Strike: an attack, so the unit rolls its Close Combat attack dice (Mark, 4 Nov 2026). */
    boolean attackDice;
    Strike(Seq seq, Piece a, Piece d, Type t) { this.seq = seq; att = a.id; def = d.id; type = t; }
    boolean close() { return type != Type.RANGED && type != Type.PARTHIAN && type != Type.ROLLING; }

    @Override public Decision run(Game g) {
      Piece a = g.piece(att), d = g.piece(def);
      if (g.allies != null) g.allies.striker = att;   // four players: its banners go to its army
      seq.hero = close() && !a.isLeader() && g.attachedLeader(a) != null;
      switch (stage) {
        case 0: {
          stage = 1;
          if (a.gone || d.gone) { stage = 9; return null; }
          defHex = d.hex;
          a.contact = true; d.contact = true;
          if (d.dormant && !g.heldDormant(d.side) && (type == Type.RANGED || type == Type.CLOSE)) {   // JB06: a held force wakes only by its release   // GC01: attacked, the unit is active
            d.dormant = false; g.log("log.wakes", Msg.p(d));
            if (g.option("WAKE_ALL:" + d.side)) for (Piece q : g.units(d.side)) if (q.dormant) { q.dormant = false; g.log("log.wakes", Msg.p(q)); }   // C3i14: one attacked, all of them
          }
          int n = dice(g, a, d);
          if (n <= 0) { g.log("log.noDice", Msg.p(a)); stage = 9; return null; }
          List<Face> faces = new ArrayList<>();
          int swordIgnore = !d.isLeader() && close() ? swordIgnores(g, a, d) : 0;
          if (!d.isLeader() && d.specialOpt(g, "SWORD_IMMUNE")) swordIgnore = 99;   // JB16: the elite Hyperborean horse
          int swordHits = 0, weightHits = 0, leaderHits = 0, caltropHits = 0; flags = 0;
          int swordsIgnored = 0, helmetsMissed = 0;   // why a symbol did not count, for the log (from Medieval, Mark 29 Dec 2026)
          boolean elephantRolls = close() && !d.isLeader() && ((a.kind.elephant() && !(d.kind.elephant() && g.option("EL_VS_EL_RETREAT:" + a.side))) || (a.specialOpt(g, "SWORD_REROLL") && type != Type.BATTLE_BACK && type != Type.EVADE));   // JB04: the scythed chariots roll their swords again when attacking
          if (!d.isLeader()) g.strengthAtCombat.putIfAbsent(d.id, d.blocks);   // its strength as this combat began (banners.strengthAtStart)
          List<Face> roll = g.rollDice(n);
          if (type == Type.RANGED && a.emplaced && !d.isLeader() && d.kind.elephant()) g.scored.add("machineElephant:" + a.id);   // X11: its first shot at an elephant is made
          if (close()) g.scored.add("fought:" + a.id);   // X05: the first fight is over
          if ((type == Type.CLOSE || type == Type.BONUS) && !a.isLeader() && a.kind.elephant()) g.scored.add("elAttack:" + a.side);   // X73: the first elephant attack
          if (type == Type.CLOSE || type == Type.BONUS) XRules.attackMade(g, a);   // X41: the Pontic attack imperative
          Deque<Face> q = new ArrayDeque<>(roll);
          boolean helmetsHit = (close() || type == Type.RANGED && g.druidBeside(a)) && !d.isLeader() && leaderHelmets(g, a) && !XRules.aec(g, a) && !(type == Type.BATTLE_BACK && XRules.outflanked(g, a));   // X08: not outflanked   // C3i17: a Druid beside: helmets hit at range too
          int blueIgnore = !d.isLeader() && close() && d.kind.camel() && a.kind.horse() ? 1 : 0;
          int redIgnore = !d.isLeader() && close() && d.kind.elephant() && a.kind.horse() && !horseOk(g, a) ? 1 : 0;   // (JD: Indian horses)
          boolean leaderHit = false;
          boolean reroll = type == Type.RANGED && g.tower(a); int rolled = roll.size(); boolean terror = g.option("TERROR:" + a.side);   // TT28: a tower re-rolls its symbol hits
          boolean redD = XRules.redOnly(g, d);
          boolean wall = XRules.chariotWall(g, d);   // X07: only red symbols in Close Combat; no flags
          boolean aecD = XRules.aec(g, d);   // X10: the anti-elephant chariots
          boolean nat = close() && XRules.rerollHits(g, a);   // X38: the native legions' hits are rolled again
          boolean rawMiss = close() && type != Type.EVADE && XRules.firstSwordMiss(g, a);   // X68: the recruits' first sword misses
          while (!q.isEmpty()) {
            Face f = q.poll(); faces.add(f);
            if (d.isLeader()) { if (f == Face.LEADER) leaderHit = true; continue; }
            if (wall) { if (f == Face.HEAVY && close() && type != Type.EVADE) weightHits++; continue; }
            if (redD) { if (f == Face.HEAVY && close()) weightHits++; continue; }   // X45: only the red symbol hits the oxen carts, and no flag
            if (aecD) { if (close() && type != Type.EVADE) { if (f.weight() == d.kind.weight) weightHits++; else if (f == Face.LEADER && helmetsHit) leaderHits++; } continue; }   // X10: no swords, no flags
            if (type == Type.PARTHIAN) { if (f.weight() == d.kind.weight) weightHits++; else if (f == Face.FLAG && XRules.parthianLc(g, a)) g.scored.add("parthianFlag:" + a.id); continue; }   // only the target's unit symbol hits; X33: a flag sends the shooter 4 hexes
            if (type == Type.EVADE) {
              if (f == Face.SWORD && caltrops(g, a, d)) caltropHits++;   // Expansion 4 Caltrops: each sword hits the mounted attacker
              if (f.weight() == d.kind.weight) { if (f == Face.MEDIUM && blueIgnore > 0) { blueIgnore--; continue; } weightHits++; }
              continue;
            }
            if (f.weight() != null) {
              if (f.weight() != d.kind.weight) continue;
              if (f == Face.MEDIUM && blueIgnore > 0) { blueIgnore--; continue; }
              if (f == Face.HEAVY && redIgnore > 0) { redIgnore--; continue; }
              if (nat && faces.size() <= rolled) { q.add(g.rollDie()); continue; }
              weightHits++;
              if (reroll && faces.size() <= rolled) q.add(g.rollDie());   // the re-roll may hit again (once)
            } else if (f == Face.SWORD) {
              if (type == Type.RANGED && XRules.skirmishing(g, a)) { q.add(g.rollDie()); continue; }   // X36: the chariot skirmish rolls a sword again
              if (close() && XRules.swordsMiss(g, a) && !XRules.rampartSwords(g, a, d, type == Type.BATTLE_BACK)) continue;   // X18: the Persian horde's swords miss
              if (close() ? !(a.kind.swordHits() || ambush || (g.cutter(a, d) && swordHits == 0) || (type == Type.BATTLE_BACK && XRules.swordsBack(g, a)) || XRules.swordsClose(g, a) || XRules.armsSwords(g, a)) : !(oil || (pilumDice > 0 && !XRules.pilumNoSword(g, a)) || Siege.swordsDown(g, a, d) || XRules.slingSwords(g, a, d) || XRules.swordsFire(g, a, d) || XRules.swordsNear(g, a, d))) continue;   // X12: the Balearic slingers and the Numidians   // GC04: oil, and fire down off the wall, hit on swords
              if (rawMiss) { rawMiss = false; continue; }
              if (nat && faces.size() <= rolled) { q.add(g.rollDie()); continue; }
              if (swordIgnore > 0) { swordIgnore--; swordsIgnored++; continue; }
              swordHits++;
              if (elephantRolls && swordHits + weightHits + leaderHits < d.blocks) q.add(g.rollDie());   // an elephant's sword is rolled again (not once the target is sure to be destroyed: the v4 module stops there too)
            } else if (f == Face.LEADER) { if (helmetsHit && !(a.kind.elephant() && leaderHits >= 1)) leaderHits++; else if (!helmetsHit) helmetsMissed++; }   // an elephant counts one helmet at most
            else if (f == Face.FLAG && nat && faces.size() <= rolled) q.add(g.rollDie());
            else if (f == Face.FLAG) { flags++; if (terror && faces.size() <= rolled) q.add(g.rollDie()); }   // BS08 Assyrian Terror: each flag rolled again (once), the result added
          }
          if (!d.isLeader() && weightHits > 0 && d.specialOpt(g, "ARMOUR_ROLL") && type != Type.EVADE) {   // JB04: the Mithridatic cataphracts: a die for each red hit, a flag or a sword saves it
            List<Face> saves = g.rollDice(weightHits); int saved = 0;
            for (Face x : saves) if (x == Face.FLAG || x == Face.SWORD) saved++;
            g.log("log.armourRoll", Msg.p(d), Msg.dice(saves), saved);
            weightHits -= saved;
          }
          if (g.tower(d)) flags = 0;   // TT28: flags have no effect on a tower
          if (g.baggage(d)) {   // TT14: one sword in Close Combat takes the baggage; nothing else counts; light infantry cannot take it
            boolean sw = faces.contains(Face.SWORD) && close() && type != Type.EVADE && !(a.kind.foot && a.kind.weight == Weight.LIGHT && a.kind != Kind.AX);
            weightHits = 0; leaderHits = 0; flags = 0; swordHits = sw ? d.blocks : 0;
            if (sw) g.baggageTaken(a, d);
          }
          if (g.baggage(a)) { swordHits = 0; leaderHits = 0; flags = 0; }   // TT14: only symbol hits count when the baggage battles back
          if (ignites(g, a, d) && type != Type.EVADE && !g.onFire(d)) {   // BS09: fire from the walls
            int swords = 0; for (Face x : faces) if (x == Face.SWORD) swords++;
            // a sword that would hit anyway (auxilia in Close Combat): ruling, it sets the fire unless the hit destroys the engine
            boolean fire = swords > swordHits || (swords > 0 && weightHits + swordHits + leaderHits < d.blocks);
            if (fire) { if (swords <= swordHits) swordHits--; g.scored.add("fire:" + d.id); g.log("log.fireSet", Msg.p(a), Msg.p(d)); }
          }
          swordsRolled = faces.contains(Face.SWORD);   // BS10 Teumann's Folly
          if (flags > 0 && d.specialOpt(g, "MUST_FLAG")) { flags--; g.log("log.mustFlag", Msg.p(d)); }   // JD: cataphracted elephants must ignore one flag
          if (flags > 0 && !close() && g.village(d.hex)) { g.log("log.flagsNone", Msg.p(d), flags); flags = 0; }   // JB01: fire at the village: flags ignored
          if (flags > 0 && g.flagsNone(d)) { g.log("log.flagsNone", Msg.p(d), flags); flags = 0; }   // AT02
          Game.Roll r = g.showRoll(a.side, Msg.of(rollTitle(), Msg.p(a), Msg.p(d)), faces, d.id);
          if (elephantRolls && faces.size() > rolled) r.again = rolled;   // the swords rolled again, shown as a second throw (display only)
          if (flags > 0 && !d.isLeader() && XRules.elFlagRoll(g, d)) flags = 0;   // X39: the elephant rolls to ignore its flags
          // results recording: the faces that could hit this target with this roll (the rules here, never what was rolled)
          r.hitFaces = EnumSet.noneOf(Face.class);
          if (d.isLeader()) r.hitFaces.add(Face.LEADER);
          else {
            r.hitFaces.add(Face.of(d.kind.weight));
            if (type != Type.EVADE && close() && a.kind.swordHits() && d.kind.ignoresSwords() < 99) r.hitFaces.add(Face.SWORD);   // an elephant ignores every sword (RB p.13): not a face that could hit it
            if (type != Type.EVADE && helmetsHit) r.hitFaces.add(Face.LEADER);
          }
          r.hits = d.isLeader() ? (leaderHit ? 1 : 0) : weightHits + swordHits + leaderHits; r.flags = d.isLeader() ? -1 : flags;
          if (d.isLeader()) {
            g.log("log.rollLeader", Msg.p(a), Msg.dice(faces), Msg.p(d));
            if (leaderHit) { r.result = Msg.of("result.leaderHit"); g.eliminate(d, null); stage = 9; return null; }
            r.result = Msg.of("result.leaderMissed");
            stage = 9; g.push(new LeaderEvade(d.id)); return null;
          }
          int sIgn = close() ? 0 : Math.min(weightHits + swordHits, Siege.rangedHitIgnores(g, a, d, oil));   // GC04: the wall (6.1), the testudo (1.3)
          if (sIgn > 0) { int w0 = Math.min(weightHits, sIgn); weightHits -= w0; swordHits -= sIgn - w0; r.hits -= sIgn; g.log("log.siegeIgnores", Msg.p(d), sIgn); }
          if (type == Type.RANGED && (XRules.uphill(g, a, d) || XRules.gateSave(g, a, d)) && weightHits + swordHits + flags > 0) {   // X06: firing uphill, each hit saved on a roll
            int[] sv = XRules.uphillSave(g, d, weightHits + swordHits, flags);
            int w1 = Math.min(weightHits, sv[0]); weightHits -= w1; swordHits -= sv[0] - w1; r.hits -= sv[0]; flags -= sv[1]; r.flags = flags;
          }
          if (helmetsHit && leaderHits > 0) { int cap = g.helmetCap(a); if (leaderHits > cap) { g.log("log.helmetCap", Msg.p(a), cap); r.hits -= leaderHits - cap; leaderHits = cap; } }   // X series: one helmet with a leader's support
          Piece cover = XRules.coverLeader(g, d);   // X63: or the tribune beside the Roman horse
          if ((close() || (pilumDice > 0 && g.option("PILUM_LEADER_SWORD") && cover == g.attachedLeader(d))) && swordHits > 0 && (g.option("LEADER_SWORD:" + d.side) || XRules.swordAndFlag(g, cover) || pilumDice > 0) && cover != null && !d.kind.elephant() && XRules.leaderHelps(g, cover, d)) {   // X series: the leader cancels a sword instead of a flag
            swordHits--; r.hits--; leaderSword = !XRules.swordAndFlag(g, cover); g.log("log.leaderSword", Msg.p(cover), Msg.p(d));
          }
          if (leaderHits > 0 && XRules.elHelmetSafe(g, d)) { r.hits -= leaderHits; leaderHits = 0; g.log("log.elHelmetSafe", Msg.p(d)); }   // X73: the Celtiberians cannot yet hurt the elephants
          int hits = weightHits + swordHits + leaderHits;
          r.result = Msg.of("result.hits", hits, flags);
          g.log("log.roll", Msg.p(a), Msg.dice(faces), hits, flags);
          if (why.size() > 1) g.log("log.diceWhy", n, Msg.join(why));
          if (helmetsMissed > 0 && close() && type != Type.EVADE && !leaderHelmets(g, a) && !d.isLeader() && !a.isLeader() && !a.kind.elephant() && !XRules.aec(g, a) && !g.baggage(a) && !g.baggage(d)) g.log("log.why.noLeader", helmetsMissed, Msg.p(a));
          if (swordsIgnored > 0 && swordsIgnored < 99 && !g.baggage(d)) g.log("log.why.swordIgnored", swordsIgnored, Msg.p(d));
          Piece led = g.attachedLeader(d);
          Piece aled = caltropHits > 0 ? g.attachedLeader(a) : null;
          if (caltropHits > 0) g.holdVictory = true;   // the two units' losses are taken together
          int lost = g.removeBlocks(d, hits, null);
          hitsDone = lost;
          if (caltropHits > 0) {
            g.log("log.caltrops", Msg.p(a), caltropHits);
            int alost = g.removeBlocks(a, caltropHits, null);
            g.holdVictory = false; g.checkVictory();
            if (g.phase != Phase.OVER && aled != null && alost > 0) leaderCheck(g, seq, aled, a.gone);
          }
          if (g.phase == Phase.OVER) { stage = 9; return null; }
          if (d.gone) {
            if (led != null) leaderCheck(g, seq, led, true);
            if (type == Type.EVADE && d.kind.warMachine()) { /* eliminated: the banner was given */ }
            stage = 9; return null;
          }
          stage = 5;
          if ((lost > 0 || type == Type.RANGED && g.leaderTargeted(a, led)) && led != null) { int before = g.procs.size(); leaderCheck(g, seq, led, false); if (g.procs.size() > before) return null; }   // the check waits for its roll
          return run(g);
        }
        case 5: {
          if (g.phase == Phase.OVER || d.gone) { stage = 9; return null; }
          if (type == Type.EVADE && folly(g, d)) { stage = 9; return null; }
          XRules.retreatAway(g, d, a);   // MM19
          if (type == Type.EVADE) {
            stage = 9; g.push(new EvadeMove(d.id));
            // optional Parthian Shot (MK06): a light bow cavalry unit that evades and survives shoots 2 dice at its attacker first
            if (d.kind == Kind.LBC && g.option("PARTHIAN_SHOT") && !a.gone && !a.isLeader()) g.push(new Strike(seq, d, a, Type.PARTHIAN));
            else if (XRules.parthianLc(g, d) && !a.gone && !a.isLeader() && !XRules.hemmed(g, d.side, d.hex)) { g.scored.add("noBonus:" + g.turn + ":" + a.id); g.push(new Strike(seq, d, a, Type.PARTHIAN)); }   // X33: the horse archers shoot as they evade; the attacker may then only advance
            return null;
          }
          if (flags > 0 && XRules.elFirstFlag(g, d)) { flags--; g.log("log.elFirstFlag", Msg.p(d)); }   // X73: the elephants' first flag of the game
          if (flags == 0) { stage = 9; return null; }
          if (XRules.refuge(g, d)) { g.log("log.refugeFlags", Msg.p(d), flags); stage = 9; return null; }   // X72: a unit in refuge ignores every flag
          if (XRules.shipFlag(g, d, flags)) { stage = 9; return null; }   // JB18: a flag sends a Nile ship away
          maxIgnore = ambush ? 0 : Math.min(flags, bolster(g, a, d));
          if (flags > 0 && g.mustTakeFlag(a, d)) maxIgnore = Math.min(maxIgnore, flags - 1);   // TT38: Aristomenes   // C3i21: the ambush's flags may not be ignored
          stage = 2;
          if (maxIgnore > 0) {
            Decision dd = g.dec(Decision.Kind.IGNORE_FLAGS, d.side, "prompt.ignoreFlags", Msg.p(d), flags, maxIgnore);
            dd.max = maxIgnore; dd.subject = d.id;
            return dd;
          }
          ignored = 0; stage = 3; return run(g);
        }
        case 3: {
          int accepted = flags - ignored;
          stage = 9;
          if (accepted <= 0) return null;
          if (folly(g, d)) return null;
          int hexes = accepted * XRules.retreatHexes(g, d);
          if (XRules.cavFree(g, d)) hexes = 3;   // X12: 2 or 3 hexes for any number of flags
          if (close() && !a.isLeader() && a.kind.elephant() && d.kind.elephant() && g.option("EL_VS_EL_RETREAT:" + d.side)) hexes += accepted;   // DC09: the small African elephants against the Indian
          if (close() && d.kind.horse() && (a.kind.camel() || (a.kind.elephant() && !horseOk(g, d)))) hexes += accepted;
          if (g.routed(d.side)) hexes += accepted;   // BS07: Canaan routs after its 4th banner lost   // horses shy from camels and elephants
          if (ignored > 0) g.log("log.ignoresFlags", Msg.p(d), ignored);
          if ((close() && g.breach(d.hex)) || g.fixedFlags(d)) {   // GC04 6.9: in a breach, each flag is a hit; TT42: the archers in the fortress
            g.log("log.breachFlags", Msg.p(d), accepted);
            Piece led = g.attachedLeader(d);
            int lost = g.removeBlocks(d, accepted, null);
            if (g.phase != Phase.OVER && led != null && lost > 0) leaderCheck(g, seq, led, d.gone);
            return null;
          }
          if (d.kind.elephant()) { g.push(new ElephantRetreat(seq, d.id, a.id, hexes)); g.push(new Rampage(d.id, a.side)); return null; }
          g.push(new Retreat(seq, d.id, hexes));
          return null;
        }
        default: return null;
      }
    }
    @Override public boolean accept(Game g, Action a) {
      if (stage != 2 || a.type != Action.Type.IGNORE_FLAGS) return false;
      int n = a.intArg(0);
      if (n < 0 || n > maxIgnore) return false;
      ignored = n; stage = 3; return true;
    }
    private String rollTitle() {
      switch (type) {
        case RANGED: return "roll.ranged"; case ROLLING: return "roll.rolling"; case BATTLE_BACK: return "roll.battleBack"; case FIRST_STRIKE: return "roll.firstStrike";
        case EVADE: return "roll.evade"; case PARTHIAN: return "roll.parthian"; case BONUS: return "roll.bonus"; default: return "roll.close";
      }
    }

    /** Battle dice for this strike (rule book 10, 11, 16; card bonuses after the terrain maximum). */
    /** What gave each die of the last dice() count (standards, "Dice reports name every die's source"): the base count
     *  first, then each change in order. */
    final List<Object> why = new ArrayList<>();
    int dice(Game g, Piece a, Piece d) {
      why.clear();
      if (type == Type.ROLLING) { why.add(Msg.of("dice.rolling", 2)); return 2; }   // 210 Rolling Fire: two dice against each unit
      if (pilumDice > 0) { why.add(Msg.of("dice.pilum", pilumDice)); return pilumDice; }   // X19: the thrown pilum
      Terrain ta = g.board.terrain(a.hex), td = g.board.terrain(d.hex);
      if (close() && XRules.noTerrain(g, a, d)) { ta = Terrain.CLEAR; td = Terrain.CLEAR; }   // X01: elephants' combat ignores terrain
      int n;
      if (type == Type.PARTHIAN) { int pn = XRules.parthianLc(g, a) ? 1 : 2; why.add(Msg.of("dice.parthian", pn)); return pn; }   // X33: the horse archers' shot, 1 die
      if (ambush) { why.add(Msg.of("dice.ambush", 3)); return 3; }
      if (oil) { why.add(Msg.of("dice.hotOil", 3)); return 3; }   // GC04 2.4
      if (!close()) {
        n = a.pilum ? 1 : a.moved == 0 || a.kind == Kind.LTC || XRules.cmdChariot(g, a) ? 2 : 1;   // RH: 2 dice even after moving   // light chariots fire 2 dice after moving; pilum 1 die
        why.add(Msg.of(a.pilum ? "dice.pilum" : n == 2 ? "dice.ranged" : "dice.rangedMoved", n));
        if (g.village(d.hex)) { n = 1; why.clear(); why.add(Msg.of("dice.rangedMoved", n)); }   // JB01: 1 die at the village
        if (XRules.refuge(g, d)) { n = 1; why.clear(); why.add(Msg.of("dice.cap", 1, Msg.k("dice.refuge"))); }   // X72: 1 die at a unit in refuge
        if (g.temple(d.hex) && !g.hopliteUnit(d)) { n = 1; why.clear(); why.add(Msg.of("dice.rangedMoved", n)); }   // JB11: 1 die at a non-hoplite in a temple
        if (XRules.farOne(g, a, d)) { n = 1; why.clear(); why.add(Msg.of("dice.rangedFar", n)); }   // X80: the horse archers at 3 hexes
        if (a.specialOpt(g, "PELTAST_ARMS") || a.specialOpt(g, "FIRE_ONE")) { n = 1; why.clear(); why.add(Msg.of("dice.rangedMoved", n)); }   // TT42: the Iphicrateans fire 1 die, moved or not; X48: so do Syphax's Roman-trained foot
        if (a.emplaced) { n = XRules.machineDice(g, a, d); why.clear(); why.add(Msg.of("dice.machine", n)); }
        if (a.specialOpt(g, "FIRE_PLUS1")) { n++; why.add(Msg.of("dice.plus", 1, Msg.k("dice.compositeBow"))); }   // RH03: the Akkadian compound bows   // X11: 2 dice next door, 3 further, 4 at its first elephant
      } else if (a.kind.elephant()) { n = d.isLeader() ? 1 : elephantDice(d.kind); if (!d.isLeader() && d.kind.elephant()) n = g.elephantVsElephant(a.side, n); if (!d.isLeader()) n = g.elephantDice(a.side, n); if (!d.isLeader() && XRules.elephantFlank(g, a, d)) n = 4; if (XRules.aec(g, d)) n = 2; why.add(Msg.of("dice.elephant", n, d.isLeader() ? Msg.k("dice.aLeader") : Msg.k("kind." + d.kind.name()))); }
      else {
        boolean back = type == Type.BATTLE_BACK || (type == Type.FIRST_STRIKE && !attackDice);
        n = back ? a.kind.battleBack : a.kind.cc;
        n = XRules.ccDice(g, a, n);   // X13: the weak Roman cavalry
        if (!back && type != Type.EVADE) n = XRules.firstDice(g, a, n);   // X45: the burning oxen carts' first charge
        if (!back && type != Type.EVADE) n = XRules.attackDice(g, a, n);   // X48: Syphax's Roman-trained foot attack with 4 at 3 or more blocks
        if (!back && a.specialOpt(g, "PELTAST_ARMS")) n = 2;   // TT42: the Iphicrateans close with 2 dice (3 battling back)
        if (g.cutter(a, d)) n = 3;   // GC02
        if (XRules.noble(g, a) && g.option("NOBLE:" + a.side)) n = 3;   // X07: Gallic noble cavalry
        if (back) n = XRules.backDice(g, a, n);   // X08: raw troops
        if (back && g.village(a.hex)) n++;   // JB01: battling back from the village
        if (back && g.altar(a.hex)) n++;   // JB11: battling back from the Main Altar
        if (!back && type != Type.EVADE && (g.altar(d.hex) || (g.temple(d.hex) && g.hopliteUnit(a)))) n--;   // JB11: into the altar; hoplites into a temple
        if (g.option("FORD_MINUS") && ta == Terrain.FORDABLE_RIVER) n--;   // JB11: out of the Cladaus
        if (g.option("BRIDGE_MINUS") && (ta == Terrain.BRIDGE || td == Terrain.BRIDGE)) n--;
        if (a.kind.cavalry() && g.option("CAMP_CAV_MINUS:" + a.side) && (ta == Terrain.CAMP || td == Terrain.CAMP)) n--;   // JB03: the Vitellian horse into or out of the Othonian camp   // JB16: into or out of a bridge, 1 die fewer (no maximum)
        if (back && XRules.wagonBack(g, a)) n++;   // X19: a unit with its wagon battles back with 1 more die
        if (XRules.aec(g, a)) n = 3;   // X10: the anti-elephant chariots against elephants
        why.add(Msg.of(back ? "dice.battleBack" : "dice.close", n, Msg.k("kind." + a.kind.name())));
      }
      if (close() && !d.isLeader() && a.kind == Kind.HCH && d.kind == Kind.HCH && g.option("WAR_CARTS:" + a.side) && n > 0) { n--; why.add(Msg.of("dice.minus", 1, Msg.k("dice.warCarts"))); }   // BS10: Elamite war carts against Assyrian chariots
      if (close() && XRules.lineRunTired(g, a) && n > 0) { n--; why.add(Msg.of("dice.minus", 1, Msg.k("dice.athensRun"))); }   // GC05: after running 2 or 3 hexes
      if (close() && !a.kind.elephant() && a.kind.fullStrengthBonus() && (seq.full(a) || g.leaderFull(a)) && !XRules.levy(g, a) && !XRules.chariotWall(g, a) && !XRules.aec(g, a)) { n++; why.add(Msg.of("dice.plus", 1, Msg.k("dice.fullStrength"))); }
      if (close() && XRules.elephantShock(g, a) && seq.full(a)) { n++; why.add(Msg.of("dice.plus", 1, Msg.k("dice.elephantShock"))); }   // X09: the first elephants
      if (close() && type != Type.EVADE && XRules.clearBonus(g, a, d, type == Type.BONUS)) { n++; why.add(Msg.of("dice.plus", 1, Msg.k("dice.phalanxClear"))); }   // X series: the phalanx in the open
      int cap = 99; Object capWhy = null;
      if (close() && g.option("STEEP_HILLS") && (ta == Terrain.HILL || td == Terrain.HILL)) {   // 223: very steep hills
        cap = ta != Terrain.HILL ? 1 : td != Terrain.HILL ? 2 : 3; capWhy = Msg.k("dice.steepHills");
      }
      if (close()) {
        if (XRules.hillMinus1(g) && g.option("LEVELS_BROKEN_FLAT") && (ta == Terrain.BROKEN || td == Terrain.BROKEN)) { }   // X58: no elevation into or out of broken ground
        else if (XRules.hillMinus1(g) && (!g.scenario.hill2.isEmpty() || g.option("LEVELS"))) { if (!XRules.worksFlat(g, a.hex, d.hex) && XRules.levelOf(g, a.hex) < XRules.levelOf(g, d.hex)) { n--; why.add(Msg.of("dice.minus", 1, Terrain.HILL)); } }   // X57: against a higher level, 1 die fewer
        else if (XRules.hillMinus1(g)) { if (ta != Terrain.HILL && td == Terrain.HILL) { n--; why.add(Msg.of("dice.minus", 1, Terrain.HILL)); } }   // X53: up a hill 1 die fewer, no hill maximums
        else if (XRules.elevation(g)) { int la = XRules.level(g, a.hex), ld = XRules.level(g, d.hex); if (la < ld && 2 < cap) { cap = 2; capWhy = Terrain.HILL; } else if (la > ld && 3 < cap) { cap = 3; capWhy = Terrain.HILL; } }   // X19: up a level 2 dice at most, down one 3
        else if (g.option("STEEP_HILLS") && (ta == Terrain.HILL || td == Terrain.HILL)) { }
        else if (ta == Terrain.HILL || g.scenario.hillAlso.contains(a.hex)) { int c = a.kind.foot || g.option("HILL_DOWN3") || XRules.hillDown3(g, a) ? 3 : 2; if (c < cap) { cap = c; capWhy = Terrain.HILL; } }
        else if (td == Terrain.HILL || g.scenario.hillAlso.contains(d.hex)) { if (2 < cap) { cap = 2; capWhy = Terrain.HILL; } }
        if ((ta == Terrain.FOREST || td == Terrain.FOREST) && 2 < cap) { cap = 2; capWhy = Terrain.FOREST; }
        int brokenCap = g.option("ROUGH") && type == Type.BATTLE_BACK && a.kind.foot && ta == Terrain.BROKEN ? 3 : 2;   // JB04: foot battle back out of rough ground with 3
        if ((ta == Terrain.BROKEN || (td == Terrain.BROKEN && !g.option("TRENCH"))) && !g.option("DITCH") && brokenCap < cap) { cap = brokenCap; capWhy = Terrain.BROKEN; }   // a ditch (212) has no battle effects; BR07, ML02: into a trench with the normal dice
        if (ta == Terrain.BROKEN && g.option("TRENCH") && 2 < cap) { cap = 2; capWhy = Terrain.BROKEN; }   // BR07: battling out of a trench, 2 dice at most
        if (g.option("FORD_IN3")) { if (ta == Terrain.FORDABLE_RIVER && 3 < cap) { cap = 3; capWhy = Terrain.FORDABLE_RIVER; } }   // X39: 3 dice at most out of a ford, none into it
        else if ((ta == Terrain.FORDABLE_RIVER || td == Terrain.FORDABLE_RIVER) && !g.option("FORD_NO_CAP") && 2 < cap) { cap = 2; capWhy = Terrain.FORDABLE_RIVER; }
        { int mc = g.option("MIRE") ? 3 : 2; if ((ta == Terrain.MARSH || td == Terrain.MARSH) && mc < cap) { cap = mc; capWhy = Terrain.MARSH; } }   // X68: the reed marsh, 3 dice at most
        if (XRules.shoreCap(g, a.hex, d.hex) && 3 < cap) { cap = 3; capWhy = Msg.k("dice.shore"); }   // X36: into or out of the shore, 3 dice at most
        if (XRules.roadway(g, a.hex, d.hex)) { n--; why.add(Msg.of("dice.minus", 1, Msg.k("dice.roadway"))); }   // X68: on or onto the elevated roadway
        if (XRules.hedged(g, a.hex, d.hex) && 2 < cap) { cap = 2; capWhy = Msg.k("dice.hedge"); }   // X29: through a hedge, 2 dice before card and rule dice
        if ((ta == Terrain.BRIDGE || td == Terrain.BRIDGE) && !g.option("BRIDGE_MINUS") && 2 < cap) { cap = 2; capWhy = Terrain.BRIDGE; }
        if (g.phalanxInflexible(a) && 3 < cap) { cap = 3; capWhy = Msg.k("dice.phalanx"); }
        if ((type == Type.BATTLE_BACK || (type == Type.FIRST_STRIKE && !attackDice)) && !d.isLeader()) { int bc = XRules.backCap(g, a, d); if (bc < cap) { cap = bc; capWhy = Msg.k("dice.phalanxFlank"); } }   // X series: a phalanx battling back to its flank   // optional rule (MF18): an unsupported phalanx
        if ((g.wall(a.hex) || g.wall(d.hex)) && 2 < cap) { cap = 2; capWhy = Msg.k("dice.wall"); }   // battling onto or off a scalable wall
        if ((g.building(a.hex) || g.building(d.hex)) && 2 < cap) { cap = 2; capWhy = Terrain.BUILDINGS; }   // RV1: battling into or out of a building
        if (g.option("TOWN_DICE") && (ta == Terrain.BUILDINGS || td == Terrain.BUILDINGS) && 3 < cap) { cap = 3; capWhy = Terrain.BUILDINGS; }   // TT36: 3 dice at most in a town hex
        if ((type == Type.BATTLE_BACK || (type == Type.FIRST_STRIKE && !attackDice)) && g.tacticalFlex(a, d) && 3 < cap) { cap = 3; capWhy = Msg.k("dice.tacticalFlex"); }   // optional rule: Roman Tactical Flexibility (First Strike is its battle back made first)
      } else {
        if (td == Terrain.FOREST && 1 < cap) { cap = 1; capWhy = Terrain.FOREST; }
        if (((ta == Terrain.FORDABLE_RIVER && !g.option("FORD_NO_CAP")) || (ta == Terrain.MARSH && !g.option("MIRE") && !XRules.swamp(g, a.hex)) || ta == Terrain.BRIDGE) && 1 < cap) { cap = 1; capWhy = ta; }
        if ((ta == Terrain.BROKEN || td == Terrain.BROKEN || XRules.swamp(g, a.hex) || XRules.swamp(g, d.hex)) && !g.option("DITCH") && 2 < cap) { cap = 2; capWhy = Terrain.BROKEN; }   // X26: the swamp as broken ground
        if (g.option("TOWN_DICE") && ta == Terrain.BUILDINGS && 2 < cap) { cap = 2; capWhy = Terrain.BUILDINGS; }   // TT36: fire out of a town, 2 dice
        if (g.option("TOWN_DICE") && td == Terrain.BUILDINGS) { n--; why.add(Msg.of("dice.minus", 1, Terrain.BUILDINGS)); }   // TT36: fire at a town hex, 1 die fewer
      }
      boolean campMinus = ta == Terrain.CAMP && !XRules.campOpen(g) && !XRules.campPlain(g, a.hex) && !(!close() && g.option("CAMP_RANGE_FULL")) && !g.option("CAMP_FULL:" + a.side);
      if (campMinus && !g.option("CAMP_AFTER_CAP")) { n--; why.add(Msg.of("dice.minus", 1, Terrain.CAMP)); }   // the fortified camp's die comes off before the terrain maximum (Units FAQ, Warrior); TT04: CAMP_FULL, the Carians at full strength on their shrine
      if ((type == Type.CLOSE || type == Type.BONUS) && XRules.swollen(g, d.hex)) { n--; why.add(Msg.of("dice.minus", 1, Terrain.FORDABLE_RIVER)); }   // X45: into the swollen river
      if (close() && type != Type.BATTLE_BACK && XRules.campAttackMinus(g, a, d)) { n--; why.add(Msg.of("dice.minus", 1, Terrain.CAMP)); }   // X14: attacking into the Spartan camp
      if (close() && type != Type.BATTLE_BACK && !a.isLeader() && !d.isLeader() && g.option("KIND_VS_MINUS:" + a.side + "=" + a.kind + ":" + d.kind)) { n--; why.add(Msg.of("dice.minus", 1, Msg.p(d))); }   // JD71: the Pontic chariots against the legions
      if (close() && !a.isLeader() && !d.isLeader() && d.kind.elephant() && g.option("VS_EL_MINUS:" + a.side)) { n--; why.add(Msg.of("dice.minus", 1, Msg.p(d))); }   // JD11: the Galatians against the elephants
      if (close() && XRules.elWeak(g, a)) { n--; why.add(Msg.of("dice.minus", 1, Msg.k("dice.elWeak"))); }   // X22: an untrained elephant at 1 block
      if (close() && XRules.axRaw(g, a) && n > 2) { n = 2; why.add(Msg.of("dice.cap", 2, Msg.k("dice.axRaw"))); }   // X22: raw auxilia at 1 or 2 blocks
      if (close() && type != Type.BATTLE_BACK && XRules.wallSortie(g, a)) { n--; why.add(Msg.of("dice.minus", 1, Msg.k("dice.rampart"))); }   // X38: out of the walls of Nicopolis
      if (close() && XRules.ditchLow(g, a, d)) { n--; why.add(Msg.of("dice.minus", 1, Msg.k("dice.ditch"))); }   // X25: out of the ditch
      if (type == Type.BATTLE_BACK && XRules.worksBack(g, a)) { n++; why.add(Msg.of("dice.plus", 1, Msg.k("dice.works"))); }   // X44: the Carthaginian camp-works
      if (type == Type.BATTLE_BACK && XRules.campBack(g, a)) { n++; why.add(Msg.of("dice.plus", 1, Terrain.CAMP)); }   // X50: the Carthaginians battling back from their camp
      if (type == Type.BATTLE_BACK && XRules.palmBack(g, a)) { n++; why.add(Msg.of("dice.plus", 1, Terrain.PALM)); }   // X78: battling back from the palms
      if (type == Type.BATTLE_BACK && XRules.refuge(g, a)) { n++; why.add(Msg.of("dice.plus", 1, Msg.k("dice.refuge"))); }   // X72: making a stand
      if (close() && type != Type.EVADE && XRules.campGateMinus(g, a, d)) { n--; why.add(Msg.of("dice.minus", 1, Msg.k("dice.campGate"))); }   // X67: into or out of a camp gate
      if (type == Type.BATTLE_BACK && XRules.marchBack(g, a)) { n--; why.add(Msg.of("dice.minus", 1, Msg.k("dice.march"))); }   // X59: caught in march column on the road
      if ((type == Type.CLOSE || type == Type.BONUS) && XRules.coastMinus(g, a, d)) { n--; why.add(Msg.of("dice.minus", 1, Msg.k("dice.coast"))); }   // X44: into the coast
      if (type == Type.BATTLE_BACK && XRules.wallBack(g, a)) { n++; why.add(Msg.of("dice.plus", 1, Msg.k("dice.wall"))); }   // X25: the walls of Mantinea
      if (close() && type != Type.BATTLE_BACK && n > 2 && (XRules.ditchAt(g, a.hex) || XRules.palisadeMinus(g, a, d))) { n--; why.add(Msg.of("dice.minus", 1, Msg.k(XRules.ditchAt(g, a.hex) ? "dice.ditch" : "dice.palisade"))); }   // X21: out of a ditch, or over a palisade's front: one die fewer, 2 at least
      if (close() && type != Type.BATTLE_BACK && XRules.gateMinus(g, a, d)) { n--; why.add(Msg.of("dice.minus", 1, Msg.k("dice.rampart"))); }   // X18: the Middle Gate wall
      if (type != Type.BATTLE_BACK && type != Type.EVADE && g.turnFightDie(a)) { n++; why.add(Msg.of("dice.plus", 1, Msg.k("dice.turnFight"))); }   // JD149 Turn and Fight
      if (type == Type.BATTLE_BACK && g.surprise(a.side)) { n--; why.add(Msg.of("dice.minus", 1, Msg.k("dice.surprised"))); }   // JD41 Surprise
      if (type == Type.BATTLE_BACK && XRules.ambushShock(g, a)) { n--; why.add(Msg.of("dice.minus", 1, Msg.k("dice.ambushed"))); }   // X05: surprised
      if (close() && type != Type.EVADE && XRules.streamMinus(g, a)) { n--; why.add(Msg.of("dice.minus", 1, Msg.k("dice.stream"))); }   // JB17: medium and heavy units in a stream
      if (g.wagonAt(a.hex) != null) { n--; why.add(Msg.of("dice.minus", 1, Msg.k("dice.wagon"))); }   // Expansion 4: on a hex with a Baggage Wagon
      if (ta == Terrain.LAAGER && g.laagerSide() != null && g.laagerSide() != a.side) { n--; why.add(Msg.of("dice.minus", 1, Msg.k("dice.enemyLaager"))); }   // on an enemy wagon laager: one die fewer
      { int tc = Siege.towerCap(g, a, d); if (tc < cap) { cap = tc; capWhy = Msg.k("dice.tower"); } }   // GC04 5.2
      if (!close() && !a.isLeader()) for (String o : g.rules()) if (o.startsWith("FIRE_CAP:" + a.side + "=")) { int fc = Integer.parseInt(o.substring(o.indexOf('=') + 1)); if (fc < cap) { cap = fc; capWhy = Msg.k("dice.shieldRoof"); } }   // KB01: the Belgae's shield roof
      if (cap < n) why.add(Msg.of("dice.cap", cap, capWhy));
      n = Math.min(n, cap);
      if (campMinus && g.option("CAMP_AFTER_CAP")) { n--; why.add(Msg.of("dice.minus", 1, Terrain.CAMP)); }   // DG04: the Acropolis, 3 for the hill less 1 for the camp
      if (type == Type.BATTLE_BACK && XRules.liBack3(g, a, d)) { n = 3; why.add(Msg.of("dice.liBack3")); }   // X06: downhill or from the palms
      if (type == Type.BATTLE_BACK && XRules.outflanked(g, a)) { n = Math.min(2, (n + 1) / 2); why.add(Msg.of("dice.outflanked", n)); }   // X08 optional: outflanked
      if (close() && !a.isLeader() && !d.isLeader() && a.special != null && d.kind.foot && g.option("PLUS_VS_FOOT:" + a.special)) { n++; why.add(Msg.of("dice.plus", 1, Msg.p(a))); }   // JD51: the Numidian veterans against infantry
      if (close() && !d.isLeader() && XRules.plusDie(g, a)) { n++; why.add(Msg.of("dice.plus", 1, Msg.p(a))); }   // X41: the 6th legion and Caesar's German horse
      if (type == Type.RANGED && XRules.fortFire1(g, a, d) && n > 1) { n = 1; why.add(Msg.of("dice.cap", 1, Msg.k("dice.rampart"))); }   // X64: fire at a camp or over a rampart, 1 die
      if (type == Type.RANGED && XRules.worksFire1(g, a, d) && n > 1) { n = 1; why.add(Msg.of("dice.cap", 1, Msg.k("dice.works"))); }   // X44: auxilia and light infantry at the camp-works
      if (type == Type.RANGED && pilumDice == 0 && XRules.uphillFire(g, a.hex, d.hex) && n > 1) { n = 1; why.add(Msg.of("dice.cap", 1, Terrain.HILL)); }   // X41: fire up a hill, 1 die
      if (close() && !d.isLeader() && XRules.elFixed(g, a) > 0) { n = XRules.elFixed(g, a); why.clear(); why.add(Msg.of("dice.elephant", n, Msg.k("kind." + d.kind.name()))); }   // X39: the elephants always roll 4
      if ((type == Type.CLOSE || type == Type.BONUS) && XRules.fordCharge(g, a, d)) { n++; why.add(Msg.of("dice.plus", 1, Terrain.FORDABLE_RIVER)); }   // X39: Carthaginian horse into a ford
      // Julius Caesar Rule / Alexander: one additional die in Close Combat, on top of the terrain maximum
      if (close() && !a.isLeader() && g.leaderDie(a) && !XRules.aec(g, a)) { n++; why.add(Msg.of("dice.plus", 1, Msg.p(g.attachedLeader(a)))); }
      if (close() && type != Type.BATTLE_BACK && XRules.ambushFirst(g, a)) { n++; why.add(Msg.of("dice.plus", 1, Msg.k("dice.ambushFirst"))); }   // X23: the ambush force's first blow
      if ((type == Type.CLOSE || type == Type.BONUS) && XRules.lineVet(g, a)) { n++; why.add(Msg.of("dice.plus", 1, Msg.k("dice.lineVet"))); }   // X23 optional: veteran initiative
      if ((type == Type.CLOSE || type == Type.BONUS || type == Type.EVADE) && XRules.surpriseClose(g, a)) { n++; why.add(Msg.of("dice.plus", 1, Msg.k("dice.surprise"))); }   // X50: the Syracusan surprise turns
      if (type != Type.BATTLE_BACK && !a.isLeader() && (g.surprise(a.side.other()) || g.surpriseDice(a))) { n++; why.add(Msg.of("dice.plus", 1, Msg.k("dice.surprise"))); }   // JD41 Surprise: the attacker's first turn
      if (close() && XRules.firstFight(g, a)) { n++; why.add(Msg.of("dice.plus", 1, Msg.k("dice.firstFight"))); }   // X05: the elite warriors' first fight
      if (close() && g.veteranDie(a)) { n++; why.add(Msg.of("dice.plus", 1, Msg.k("dice.veterans"))); }   // MF14: Xenophon's veterans beside their leader
      if (g.epic != null && type == Type.FIRST_STRIKE && !attackDice) { n++; why.add(Msg.of("dice.plus", 1, Msg.k("dice.epicFirstStrike"))); }   // Epic Ancients II: First Strike +1 die
      if ((type == Type.CLOSE || type == Type.RANGED) && a.side == g.active && g.releasedNow(a)) { n++; why.add(Msg.of("dice.plus", 1, Msg.k("dice.release"))); }   // JB06: the released force's first blow
      // Command card dice add to the maximum (only in the ordered side's own battles)
      if (a.side == g.active && (type == Type.CLOSE || type == Type.BONUS || type == Type.RANGED || type == Type.EVADE) && !g.oneUnit(a)) {
        Card ac = g.cardOf(a);
        if (ac == Card.CLASH_OF_SHIELDS && type != Type.BONUS && close()) { n += 2; why.add(Msg.of("dice.plus", 2, Card.CLASH_OF_SHIELDS)); }
        if (ac == Card.MOUNTED_CHARGE && close() && a.ordered && (a.kind.mounted() || a.hoplite)) { n += 1; why.add(Msg.of("dice.plus", 1, Card.MOUNTED_CHARGE)); }   // hoplites too
        if (a.extraDice > 0) { n += a.extraDice; why.add(Msg.of("dice.plus", a.extraDice, g.effective == null ? Msg.k("dice.march") : Card.I_AM_SPARTACUS)); }   // X12: the march   // I Am Spartacus
      }
      return n;
    }
    /** Caltrops (option CALTROPS:side): that side's light foot evading a mounted attacker strews caltrops. */
    private boolean caltrops(Game g, Piece a, Piece d) {
      return !d.isLeader() && (d.kind == Kind.LI || d.kind == Kind.LB || d.kind == Kind.LS) && !a.isLeader() && a.kind.mounted() && (g.option("CALTROPS:" + d.side) || g.caltropsZone(d));   // TT01: the hidden light infantry in the wheat
    }
    /** Sword hits the defender may ignore: its own (chariots, cataphracts, elephants) and its foot defences (camp, rampart). */
    /** BS10 Teumann's Folly (option FOLLY:leader): his unit retreating or evading from a roll with a sword in it is
     *  destroyed (a banner); he checks with one die and evades as for a lost unit. True when it happened. */
    private boolean folly(Game g, Piece d) {
      Piece l = g.attachedLeader(d);
      if (!swordsRolled || l == null || l.name == null || d.isLeader() || d.kind != Kind.HCH || !g.option("FOLLY:" + l.name)) return false;
      g.log("log.folly", Msg.p(l), Msg.p(d));
      g.removeBlocks(d, d.blocks, null);
      if (g.phase != Phase.OVER) leaderCheck(g, seq, l, true);
      return true;
    }
    /** BS10 Assyrian Combined Arms (option COMBINED_ARMS:side): medium infantry next to light foot, and light foot next to
     *  medium infantry, each ignore one sword and one flag. */
    static boolean combinedArms(Game g, Piece d) {
      if (d.isLeader() || d.hex == null || !g.option("COMBINED_ARMS:" + d.side)) return false;
      boolean mi = d.kind == Kind.MI, light = d.kind == Kind.LI || d.kind == Kind.LB || d.kind == Kind.LS;
      if (!mi && !light) return false;
      for (Hex h : g.board.neighbours(d.hex)) { Piece u = g.unitAt(h); if (u == null || u.side != d.side) continue; if (mi ? (u.kind == Kind.LI || u.kind == Kind.LB || u.kind == Kind.LS) : u.kind == Kind.MI) return true; }
      return false;
    }
    private int swordIgnores(Game g, Piece a, Piece d) {
      int n = d.kind.ignoresSwords();
      if (combinedArms(g, d)) n++;
      if (g.swordIgnoreZone(d)) n++;   // AT02 Cadmea
      if (g.village(d.hex) && type != Type.BATTLE_BACK) n++;   // JB01: defending in the village
      if (g.temple(d.hex) && type != Type.BATTLE_BACK && !g.hopliteUnit(d)) n++;   // JB11: a non-hoplite defending a temple
      if (d.kind.foot && footCover(g, a, d) && !(g.option("RAMPART_NO_SWORD") && g.board.hasRamparts(d.hex))) n++;   // X50: the camp ramparts cancel no swords
      if (d.specialSword(g) && close() && !(g.option("OUTFLANK_ARMOUR") && XRules.outflanked(g, d))) n++;
      if (close() && XRules.swordClear(g, a, d)) n++;   // X26: the Mithridatic phalanx on clear ground   // X39: the Libyans' armour fails when outflanked
      else if (!close() && (XRules.armourAll(g, d) || (pilumDice > 0 && d.specialOpt(g, "ARMOUR_PILUM")))) n++;   // X33: ARMOUR_PILUM, against the pilum only   // X77, X80: the cataphracts' armour against fire and the pilum too
      if (close() && g.ownLaager(d)) n++;   // a foot unit in its own wagon laager disregards one sword
      if (close() && g.wall(d.hex)) n++;      // a unit defending on a scalable wall disregards one sword
      if (close() && XRules.swordShield(g, a, d)) n++;   // X series: the phalanx's front
      if (close() && type != Type.BATTLE_BACK && XRules.refuge(g, d)) n++;   // X72: in refuge, the first sword of a Close Combat
      return n;
    }
    /** Hits on leader helmets: a friendly leader attached or adjacent (not for elephants); the Sacred Band always. */
    private boolean leaderHelmets(Game g, Piece a) { return helmetsHit(g, a); }
    /** Foot cover: a fortified camp, or a rampart side between the defender and the attack. */
    private boolean footCover(Game g, Piece a, Piece d) {
      Terrain t = g.board.terrain(d.hex);
      if (t == Terrain.CAMP) return !XRules.campOpen(g) && !XRules.campPlain(g, d.hex) && !(g.option("CAMP_VS_CAMP") && g.board.terrain(a.hex) == Terrain.CAMP);   // X18: the open Greek camp; X20: no cover against an attack out of another camp
      if (g.board.hasRamparts(d.hex) && !XRules.gate(g) && !XRules.palisade(g, a.side) && !g.option("NO_RAMPART_COVER") && !g.option("CLIFFS") && !g.rampartsOff(d)) {   // JD77: not yet manned   // X25: the walls of Mantinea give no rampart cover   // X21: the palisades give no cover   // X18: the Middle Gate's own rules instead
        if (Board.distance(a.hex, d.hex) == 1) return g.board.rampartsBetween(d.hex, a.hex);
        return g.board.rampartsBetween(d.hex, towards(g, d.hex, a.hex));
      }
      return false;
    }
    /** Flags the target may ignore (rule book 12, Bolster Morale): cumulative. */
    private int bolster(Game g, Piece a, Piece d) {
      if (type == Type.ROLLING) return 0;   // Rolling Fire: flags cannot be ignored
      if (close() && g.elephantFright(d, a)) return 0;   // 116 Heraclea: Fright at First Sight
      if (g.ambushTurnFlags(d)) return 0;   // TT11: the highland barbarians take every flag on the first turn
      if (d.specialOpt(g, "FLAG_IGNORE_ALL")) return 99;   // MM13: the deep Theban echelon ignores every flag
      int n = 0;
      if (type == Type.BATTLE_BACK && horseGods(g, d) && g.attachedLeader(d) == null) n++;   // GI04: as if a leader were with them
      if (g.flagIgnoreZone(d)) n++;   // DG04: on the Acropolis
      if (close() && type != Type.BATTLE_BACK && g.temple(d.hex) && !g.hopliteUnit(d)) n++;   // JB11: a non-hoplite defending a temple
      if (g.altar(d.hex)) n++;   // JB11: a defender on the Main Altar
      boolean el = d.kind.elephant();
      if (!el && XRules.coverLeader(g, d) != null && !leaderSword && XRules.leaderHelps(g, XRules.coverLeader(g, d), d)) n++;   // X63: or the tribune beside the Roman horse   // (X08 optional: only its own army's leader)   // (X series: not when the leader cancelled a sword)
      if (!el && g.druidBeside(d)) n++;   // C3i17: a Druid beside the unit
      if (XRules.flagIgnore(g, d)) n++;   // X08: the Celtiberians ignore their first flag
      if (XRules.worksFlag(g, d)) n++;   // X68: the Senate foot in their camp-works
      if (XRules.campGateFlag(g, d)) n++;   // X67: the Roman foot in a camp gate
      if (g.option("IMMORTAL_FLAG") && d.specialIs("Immortals")) n++;   // TT28: the Immortals ignore one more flag
      if (g.wall(d.hex) && g.wallFlag(d)) n++;   // TT10: the Mendeans on their own walls
      if (g.leaderAura(d)) n++;   // TT17: beside Cleandridas
      if (g.village(d.hex) && close() && type != Type.BATTLE_BACK) n++;   // JB01: defending in the village
      if (g.baselineFlag(d)) n++;   // TT37: the rebels on their own baseline
      if (!el) {
        int sup = 0;
        for (Hex h : g.board.neighbours(d.hex)) { Piece u = g.unitAt(h), l = g.leaderAt(h); if (g.supportBarred(d, h) || XRules.mudNoSupport(g, h) || XRules.mudNoSupport(g, d.hex) || XRules.supportWorksOnly(g, d, h)) continue;   /* JB17: the night */   /* X80: the muddy ditch */ if ((u != null && u.side == d.side) || (u == null && l != null && l.side == d.side && XRules.leaderHelps(g, l, d))) sup++; }
        if (sup >= 2 && !g.noSupport(d) && !(!close() && XRules.chariotRout(g, d) && g.option("CHARIOT_ROUT:" + d.side))) n++;   // X04: chariots get no support against fire
      }
      Terrain t = g.board.terrain(d.hex);
      if (d.kind.foot && (t == Terrain.BRIDGE || (footCover(g, a, d) && !XRules.hedgehog(g, d.hex)))) n++;   // JB17: a hedgehog cancels no flag
      if (d.kind.fullStrengthBonus() && (seq.full(d) || g.leaderFull(d)) && !XRules.levy(g, d) && !XRules.chariotWall(g, d)) n++;
      if (el && close() && a.kind.horse() && !horseOk(g, a)) n++;
      if (d.specialFlag() && d.specialLed(g)) n++;   // MM04: SPECIAL_NEEDS
      if (combinedArms(g, d)) n++;   // BS10
      if (g.ownLaager(d)) n++;   // ... and one flag (Close and Ranged Combat)
      if (g.wall(d.hex) && !Siege.wallIgnored(g, a, close())) n++;    // a unit defending on a scalable wall may disregard one flag (GC04 5.5: not against fire from a siege tower)
      if (!close()) n += Siege.rangedFlagIgnores(g, d, oil);   // GC04: testudo, the machines' crews
      return n;
    }
  }

  /** The neighbour of h nearest the line to another hex (the hexside a ranged attack comes through). */
  static Hex towards(Game g, Hex h, Hex far) {
    double[] a = Board.centre(h), b = Board.centre(far);
    Hex best = null; double bd = 1e9;
    for (Hex n : g.board.neighbours(h)) {
      double[] c = Board.centre(n);
      double ang = Math.abs(Math.atan2(b[1] - a[1], b[0] - a[0]) - Math.atan2(c[1] - a[1], c[0] - a[0]));
      if (ang > Math.PI) ang = 2 * Math.PI - ang;
      if (ang < bd) { bd = ang; best = n; }
    }
    return best;
  }

  /** Battle dice an elephant rolls against a target. */
  static int elephantDice(Kind target) { return Types.elephantDice(target); }

  // =============================================================== leader casualty checks

  /** Attached leader: two dice (two helmets hit) when his unit loses blocks; one die (a helmet) when it is eliminated. */
  static void leaderCheck(Game g, Seq seq, Piece l, boolean unitEliminated) {
    if (l != null && !l.gone && l.hex != null && g.leaderAt(l.hex) == l) for (Piece q : XRules.leadersAt(g, l.hex)) if (q != l && q.side == l.side) leaderCheck1(g, seq, q, unitEliminated);   // X45: two leaders, a check each
    leaderCheck1(g, seq, l, unitEliminated);
  }
  private static void leaderCheck1(Game g, Seq seq, Piece l, boolean unitEliminated) {
    if (l == null || l.gone) return;
    if (g.option("HERO_CHECKS") && (seq == null || !seq.hero)) { if (unitEliminated && g.phase != Phase.OVER) g.push(new LeaderEvade(l.id)); return; }   // MM00: only a hero's close combat can kill a hero
    if (unitEliminated && XRules.leaderSafe(g, l)) { if (g.phase != Phase.OVER) { g.log("log.leaderSafe", Msg.p(l)); g.push(new LeaderEvade(l.id)); } return; }   // X12: Hannibal escapes without a roll
    if (!unitEliminated && seq != null && !seq.checked.add(l.id)) return;
    // one leader casualty check per combat sequence (Leader FAQ 7): a leader already checked just evades when his unit goes
    if (unitEliminated && seq != null && !seq.checked.add(l.id)) { if (g.phase != Phase.OVER) g.push(new LeaderEvade(l.id)); return; }
    if (g.phase != Phase.OVER) g.push(new LeaderCheck(l.id, unitEliminated));
  }
  /**
   * A leader casualty check waits for its roll, so the players see it happen: the other side rolls (Mark, 3 Nov 2026),
   * by a button or a click on the leader (in solo, the solo player).
   */
  static final class LeaderCheck implements Game.Proc {
    final int leader; final boolean unitEliminated; boolean asked;
    LeaderCheck(int leader, boolean unitEliminated) { this.leader = leader; this.unitEliminated = unitEliminated; }
    @Override public Decision run(Game g) {
      Piece l = g.piece(leader);
      if (asked || l.gone) return null;
      Decision d = g.dec(Decision.Kind.LEADER_CHECK, l.side.other(), unitEliminated ? "prompt.leaderCheck1" : "prompt.leaderCheck2", Msg.p(l));
      d.subject = l.id; d.pieces.add(l.id);
      return d;
    }
    @Override public boolean accept(Game g, Action a) {
      if (a.type != Action.Type.ROLL) return false;
      asked = true;
      rollLeaderCheck(g, g.piece(leader), unitEliminated);
      return true;
    }
  }
  static void rollLeaderCheck(Game g, Piece l, boolean unitEliminated) {
    boolean one = unitEliminated || g.decius(l);   // optional rule (MMcG02): Decius Mus always checks with one die
    List<Face> f = g.rollDice(one ? 1 : 2);
    int helmets = 0; for (Face x : f) if (x == Face.LEADER) helmets++;
    boolean hit = one ? helmets >= 1 : helmets >= 2;
    Game.Roll r = g.showRoll(l.side.other(), Msg.of("roll.leaderCheck", Msg.p(l)), f, l.id);
    r.hitFaces = EnumSet.of(Face.LEADER); r.hits = hit ? 1 : 0;   // results recording: helmets hit (one die, or two dice needing two)
    r.result = Msg.of(hit ? "result.leaderHit" : "result.leaderMissed");
    g.log("log.leaderCheck", Msg.p(l), Msg.dice(f));
    if (hit) { g.eliminate(l, null); return; }
    if (unitEliminated && g.phase != Phase.OVER) g.push(new LeaderEvade(l.id));
  }

  /** Entering a marsh: one die; the unit's symbol costs a block, a helmet eliminates a lone leader. */
  /** BS04 entrenchments (option ENTRENCH): a unit or leader entering one rolls two dice, a hit for each sword (a lone
   *  leader is lost on a sword; a leader with the unit takes a leader check when it loses a block). */
  /** BS10 River of Death (option RIVER_DEATH:side): that side's unit retreating or evading into a river hex loses a block;
   *  a leader evading into one is lost. True when the piece is gone. */
  static boolean riverDeath(Game g, Piece p, Hex h) {
    if (p.gone || !g.option("RIVER_DEATH:" + p.side)) return false;
    Terrain t = g.board.terrain(h);
    if (t != Terrain.FORDABLE_RIVER && t != Terrain.RIVER) return false;
    g.log("log.riverDeath", Msg.p(p), h);
    if (p.isLeader()) { g.eliminate(p, null); return true; }
    Piece l = g.attachedLeader(p);
    g.removeBlocks(p, 1, null);
    if (l != null) leaderCheck(g, null, l, p.gone);
    return p.gone;
  }
  static void mantraps(Game g, Piece p) {
    if (p.gone) return;
    List<Face> f = g.rollDice(2);
    Game.Roll r = g.showRoll(p.side.other(), Msg.of("roll.mantraps"), f, p.id);
    g.log("log.mantraps", Msg.p(p), Msg.dice(f));
    int n = 0; for (Face x : f) if (x == Face.SWORD) n++;
    if (n == 0) { r.result = Msg.of("result.none"); return; }
    if (p.isLeader()) { r.result = Msg.of("result.leaderHit"); g.eliminate(p, null); return; }
    r.result = Msg.of("result.hits", n, 0);
    Piece l = g.attachedLeader(p);
    g.removeBlocks(p, n, null);
    if (l != null) leaderCheck(g, null, l, p.gone);
  }
  /** BR07 Alesia (option STARVE:SIDE=n:zone): from the side's n-th turn on, at its start before the card, a battle die
   *  for each of its units in the zone: one hit if it shows the unit's own symbol, every other face ignored. */
  static boolean starveDue(Game g) {
    for (String o : g.rules()) if (o.startsWith("STARVE:" + g.active + "=")) {
      String[] f = o.substring(o.indexOf('=') + 1).split(":");
      if (g.sideTurns(g.active) + 1 >= Integer.parseInt(f[0]) && !starving(g, f[1]).isEmpty()) return true;
    }
    return false;
  }
  private static List<Piece> starving(Game g, String zone) {
    List<Piece> l = new ArrayList<>(); Set<Hex> z = g.scenario.zones.getOrDefault(zone, Collections.emptySet());
    for (Piece u : g.units(g.active)) if (z.contains(u.hex)) l.add(u);
    return l;
  }
  static final class Starve implements Game.Proc {
    List<Integer> todo; boolean done;
    @Override public Decision run(Game g) {
      if (done) return null;
      if (todo == null) {
        todo = new ArrayList<>();
        for (String o : g.rules()) if (o.startsWith("STARVE:" + g.active + "=")) for (Piece u : starving(g, o.substring(o.indexOf('=') + 1).split(":")[1])) todo.add(u.id);
        g.log("log.starve", g.active, todo.size());
      }
      while (!todo.isEmpty()) {
        Piece u = g.piece(todo.remove(0));
        if (u.gone || u.hex == null) continue;
        Face f = g.rollDie();
        Game.Roll r = g.showRoll(u.side.other(), Msg.of("roll.starve"), Collections.singletonList(f), u.id);
        g.log("log.starveRoll", Msg.p(u), Msg.dice(Collections.singletonList(f)));
        if (f.weight() != u.kind.weight) { r.result = Msg.of("result.none"); continue; }
        r.result = Msg.of("result.hits", 1, 0);
        Piece l = g.attachedLeader(u);
        g.removeBlocks(u, 1, null);
        if (g.phase == Phase.OVER) return null;
        if (l != null) { leaderCheck(g, null, l, u.gone); if (g.procs.peek() != this) return null; }
      }
      done = true;
      if (g.phase != Phase.OVER && !g.placeFollowersNext()) { if (XRules.treeFallDue(g)) g.push(new XRules.TreeFall()); else g.turnCards(); }
      return null;
    }
    @Override public boolean accept(Game g, Action a) { return false; }
  }
  static void marshCheck(Game g, Piece p, Msg title) {
    if (p.gone || XRules.wetlands(g)) return;   // X10: no marsh roll in the wetlands
    Face f = g.rollDie();
    Game.Roll r = g.showRoll(p.side.other(), Msg.of(g.board.terrain(p.hex) == Terrain.FORDABLE_RIVER ? "roll.river" : "roll.marsh"), Collections.singletonList(f), p.id);
    g.log("log.marshCheck", Msg.p(p), Msg.dice(Collections.singletonList(f)));
    if (p.isLeader()) {
      if (f == Face.LEADER) { r.result = Msg.of("result.leaderHit"); g.eliminate(p, null); } else r.result = Msg.of("result.none");
      return;
    }
    if (f.weight() == p.kind.weight || (f == Face.LEADER && g.option("RIVER_CHECK_HELMET") && g.board.terrain(p.hex) == Terrain.FORDABLE_RIVER)) {   // JD109: the swollen river, a leader symbol too
      r.result = Msg.of("result.hits", 1, 0);
      Piece l = g.attachedLeader(p);
      g.removeBlocks(p, 1, null);
      if (l != null) leaderCheck(g, null, l, p.gone);
    } else r.result = Msg.of("result.none");
  }

  // =============================================================== retreat

  static boolean riverBehind(Game g, Piece u) {
    for (Hex n : g.board.rearNeighbours(u.hex, u.side)) if (g.board.terrain(n) == Terrain.RIVER) return true;
    return false;
  }
  /** A unit retreats hex by hex toward its own side (rule book 12); unfulfilled hexes cost a block each. */
  static final class Retreat implements Game.Proc {
    final Seq seq; final int unit; int left, moved; boolean started, fordLost, extra, upTo;   // X74 upTo: 1 to left hexes, a block lost only if none can be made
    final Set<Integer> passed = new HashSet<>();   // X45: leaders the unit is passing (LEADER_NO_HALT), left behind
    private int slack() { return upTo ? left - 1 : extra && left > 1 ? 1 : 0; }
    private boolean extraStop(Game g, Piece u) { return extra && left == 1 && XRules.safeHex(g, u, u.hex) && !u.hex.equals(u.retreatFrom); }
    Retreat(Seq seq, int unit, int hexes) { this.seq = seq; this.unit = unit; left = hexes; }
    @Override public Decision run(Game g) {
      Piece u = g.piece(unit);
      if (u.gone) return null;
      if (!started && u.emplaced) { started = true; g.log("log.emplacedLost", Msg.p(u)); Piece l = g.attachedLeader(u); g.removeBlocks(u, u.blocks, null); if (g.phase != Phase.OVER && l != null && g.unitAt(l.hex) == null) leaderCheck(g, seq, l, true); return null; }   // X11: a war machine forced from its position is lost
      if (!started && XRules.legionRetreat2(g, u)) { extra = true; left++; }   // X34: a legion may retreat a hex more
      if (!started) { started = true; u.retreatFrom = u.hex; g.log("log.mustRetreat", Msg.p(u), extra ? left - 1 : left); XRules.chariotTrample(g, seq, u); if (u.gone || g.phase == Phase.OVER) return null; }
      while (left > 0) {
        List<Hex> opts = bestSteps(g, u, u.hex, left, slack());
        if (opts.isEmpty() && XRules.cavMayStop(g, u, moved)) { left = 0; break; }   // X12: its 2 hexes made
        if (opts.isEmpty() && extra && left == 1) { left = 0; break; }   // X34: the legion's extra hex not taken
        if (opts.isEmpty() && extra) left--;   // X34: the extra hex is never a loss
        if (opts.isEmpty() && upTo) { if (moved >= 1) { left = 0; break; } left = 1; }   // X74: the general retreat, one block if it cannot move at all
        if (opts.isEmpty()) {
          if (XRules.cavFree(g, u)) left = Math.max(0, 2 - moved);   // X12: only the 2 hexes it needed
          Piece l = g.attachedLeader(u);
          g.log("log.retreatBlocked", Msg.p(u), left);
          if (g.option("REAR_CUT:" + u.side) && u.hex.r == g.board.baselineRow(u.side)) { g.log("log.rearCut", Msg.p(u)); left = u.blocks; }   // 214: Pompey behind the Slave army
          else if (g.fleesOff(u)) { g.log("log.fleesOff", Msg.p(u)); left = u.blocks; }   // AC09: off the side of the battlefield
          else if (g.option("RIVER_CUT:" + u.side) && (u.hex.r == g.board.baselineRow(u.side) || riverBehind(g, u))) { g.log("log.rearCut", Msg.p(u)); left = u.blocks; }   // 423: into the river or off the battlefield
          u.retreatFrom = null;
          List<Integer> infight = XRules.infighters(g, u);
          if (XRules.scythe(g, u)) left = Math.min(left, 1);   // X21: a scythed chariot loses 1 block at most for a blocked retreat
          int lost = g.removeBlocks(u, left, null);
          left = 0;
          if (g.phase == Phase.OVER) return null;
          if (l != null && lost > 0) leaderCheck(g, seq, l, u.gone);
          if (!infight.isEmpty() && g.phase != Phase.OVER) g.push(new XRules.Infight(infight));   // X22: Carthaginian infighting
          return null;
        }
        boolean mayStop = (upTo && moved >= 1) || extraStop(g, u) || XRules.panicStop(g, u, moved) || XRules.mayStopRetreat(g, u, moved) || XRules.cavMayStop(g, u, moved) || XRules.armsStop(g, u, moved, left) || XRules.rampartRest(g, u, moved, left);   // X32: the Gallic allies at the rampart; X27: Caesar's horse and foot together   // X07: horse may stop after 1 hex of a flag's 2
        if (opts.size() > 1 || mayStop) {
          Decision d = g.dec(Decision.Kind.RETREAT, u.side, "prompt.retreat", Msg.p(u), left);
          d.hexes.addAll(opts); d.subject = u.id; d.canDecline = mayStop;
          return d;
        }
        step(g, u, opts.get(0));
        if (u.gone || g.phase == Phase.OVER) return null;
      }
      u.retreatFrom = null;
      return null;
    }
    @Override public boolean accept(Game g, Action a) {
      if (a.type == Action.Type.DECLINE && (XRules.panicStop(g, g.piece(unit), moved) || XRules.cavMayStop(g, g.piece(unit), moved) || XRules.armsStop(g, g.piece(unit), moved, left) || XRules.rampartRest(g, g.piece(unit), moved, left))) { left = 0; g.log("log.retreatStops", Msg.p(g.piece(unit))); return true; }   // X12
      if (a.type == Action.Type.DECLINE && upTo && moved >= 1) { left = 0; g.log("log.retreatStops", Msg.p(g.piece(unit))); return true; }   // X74
      if (a.type == Action.Type.DECLINE && extraStop(g, g.piece(unit))) { left = 0; g.log("log.retreatStops", Msg.p(g.piece(unit))); return true; }   // X34
      if (a.type == Action.Type.DECLINE && XRules.mayStopRetreat(g, g.piece(unit), moved)) { left--; moved++; g.log("log.retreatStops", Msg.p(g.piece(unit))); return true; }
      if (a.type != Action.Type.RETREAT) return false;
      Piece u = g.piece(unit);
      Hex h = a.hex(0);
      if (!bestSteps(g, u, u.hex, left, slack()).contains(h)) return false;
      step(g, u, h);
      return true;
    }
    private void step(Game g, Piece u, Hex h) {
      Piece l = passed.contains(g.attachedLeader(u) == null ? -1 : g.attachedLeader(u).id) ? null : g.attachedLeader(u), lone = g.leaderAt(h);
      Hex from = u.hex;
      if (XRules.passHex(g, h)) lone = null;   // X45: a leader with the oxen carts halts nothing passing through
      boolean noHalt = lone != null && lone != l && XRules.noHalt(g, h);
      u.hex = h; if (l != null) l.hex = h;
      XRules.pairFollow(g, u, from, h, l, passed);   // X45: a second leader goes too
      passed.clear(); if (noHalt) for (Piece q : XRules.leadersAt(g, h)) if (q.hex.equals(h) && q != l) passed.add(q.id);
      left--; moved++;
      XRules.tokenReplaced(g, u, h);   // RL01: a friendly unit falls back onto the token defenders
      g.log("log.retreats", Msg.p(u), from, h);
      if (lone != null && lone != l && !g.druid(lone) && !noHalt) { g.log("log.leaderAttachesStop", Msg.p(lone), Msg.p(u)); left = 0; }   // X45: the Barca sons halt no retreat
      if (g.wetHex(h)) marshCheck(g, u, Msg.of("roll.marsh"));
      if (XRules.wet(g, h)) { left = 0; XRules.wetRetreat(g, seq, u); }   // X10: stops in the wetlands, a block lost
      if (XRules.coastSide(g, h) != null) left = 0;   // X44: the coast ends the retreat in full
      if (g.option("CAPTURE_ANY")) Moves.capture(g, u);   // X67: a camp tile entered by a retreat is taken too
      if (!fordLost && g.board.terrain(h) == Terrain.FORDABLE_RIVER && XRules.fordRetreatLoss(g, u)) { fordLost = true; g.log("log.fordRetreatLoss", Msg.p(u)); Piece fl = g.attachedLeader(u); int lost = g.removeBlocks(u, 1, null); if (fl != null && lost > 0 && g.phase != Phase.OVER) leaderCheck(g, seq, fl, u.gone); if (u.gone || g.phase == Phase.OVER) { left = 0; return; } }   // X53: a foot unit retreating into the river loses a block
      if (moved == 1 && XRules.rampartRetreatLoss(g, u, h)) { g.log("log.rampartRetreatLoss", Msg.p(u)); Piece rl = g.attachedLeader(u); int lost = g.removeBlocks(u, 1, null); if (rl != null && lost > 0 && g.phase != Phase.OVER) leaderCheck(g, seq, rl, u.gone); if (u.gone || g.phase == Phase.OVER) { left = 0; return; } }   // JB17: over the rampart in the dark
      if (g.entrenched(h)) mantraps(g, u);   // BS04: every hex of the entrenchments crossed
      if (g.groveBurns(u, h) && u.gone) left = 0;   // TT12: retreating into the burning grove
      if (riverDeath(g, u, h)) { /* BS10 */ }
    }
  }
  /**
   * Retreats in one go (Mark, 19 Nov 2026): for the retreat now waiting on a choice, every hex it can end on, each with
   * the hexes to choose on the way (one per decision; steps with a single way are taken by the retreat itself). Follows
   * the procedures above without changing anything: the no-loss path, a friendly leader ending the retreat, an elephant's
   * one hex per flag, a blocked retreat ending where it stands. A marsh check on the way is not foreseen. Of two ways to
   * the same hex, the one that costs the unit least on the way (Mark, 7 Dec 2026: "optimise the path, to maximum benefit
   * of the retreating player"): expected blocks lost to marsh or river checks, entrenchments, the River of Death, a
   * burning grove and a ford's block loss (routeRisk). Empty when no retreat is waiting.
   */
  static Map<Hex, List<Hex>> retreatEnds(Game g) {
    Map<Hex, List<Hex>> out = new LinkedHashMap<>();
    Game.Proc p = g.procs.peek();
    Piece u; int left; boolean eleph;
    if (p instanceof Retreat) { Retreat r = (Retreat) p; u = g.piece(r.unit); left = r.left; eleph = false; }
    else if (p instanceof ElephantRetreat) { ElephantRetreat r = (ElephantRetreat) p; u = g.piece(r.el); left = r.left; eleph = true; }
    else return out;
    if (u.gone || u.hex == null || left <= 0) return out;
    Map<Hex, Integer> cost = new HashMap<>();
    boolean fordDone = p instanceof Retreat && ((Retreat) p).fordLost;
    walk(g, u, u.hex, left, eleph, new ArrayList<>(), 0, fordDone, out, cost);
    return out;
  }
  private static void walk(Game g, Piece u, Hex from, int left, boolean eleph, List<Hex> path, int risk, boolean fordDone, Map<Hex, List<Hex>> out, Map<Hex, Integer> cost) {
    List<Hex> opts = left <= 0 ? Collections.emptyList() : eleph ? evadeSteps(g, u, from) : bestSteps(g, u, from, left);
    if (opts.isEmpty()) { if (!path.isEmpty()) { Integer had = cost.get(from); if (had == null || risk < had) { out.put(from, path); cost.put(from, risk); } } return; }
    for (Hex h : opts) {
      List<Hex> np = path; if (opts.size() > 1) { np = new ArrayList<>(path); np.add(h); }
      boolean ford = !eleph && !fordDone && g.board.terrain(h) == Terrain.FORDABLE_RIVER && XRules.fordRetreatLoss(g, u);
      int m = risk + routeRisk(g, u, h) + (ford ? 36 : 0);
      Piece lone = g.leaderAt(h);
      if ((lone != null && lone != g.attachedLeader(u) && !g.druid(lone) && !XRules.noHalt(g, h) && !XRules.passHex(g, h)) || XRules.coastSide(g, h) != null) walk(g, u, h, 0, eleph, np, m, fordDone || ford, out, cost);   // a lone leader joins: the retreat ends; X44: so does the coast
      else walk(g, u, h, left - 1, eleph, np, m, fordDone || ford, out, cost);
    }
  }
  /**
   * What a retreating or evading unit can expect to lose stepping into h, in 36ths of a block (Mark, 7 Dec 2026: of the
   * ways to one end, the one to the retreating player's best advantage): a marsh (or JD109 river) check 1 die on its
   * symbol (and the helmet on JD109's river: 2 faces); BS04 entrenchments 2 dice on swords; BS10's River of Death and a
   * burning grove (TT12) 1 block. X53's ford loss is counted once by the caller. Nothing changes in the game.
   */
  static int routeRisk(Game g, Piece u, Hex h) {
    if (u.isLeader()) return 0;
    int r = 0;
    if (g.wetHex(h) && !XRules.wetlands(g)) r += (g.board.terrain(h) == Terrain.FORDABLE_RIVER && g.option("RIVER_CHECK_HELMET")) ? 12 : 6;
    if (XRules.wet(g, h)) r += 36;   // X10: the wetlands cost a block
    if (g.entrenched(h)) r += 12;
    if (g.option("RIVER_DEATH:" + u.side) && (g.board.terrain(h) == Terrain.FORDABLE_RIVER || g.board.terrain(h) == Terrain.RIVER)) r += 36;
    if (g.groveHazard(u, h)) r += 36;
    return r;
  }
  /** Retreat steps that fulfil as much of the retreat as possible (a path without losses must be taken when there is one). */
  static List<Hex> bestSteps(Game g, Piece u, Hex from, int left) { return bestSteps(g, u, from, left, 0); }
  static List<Hex> bestSteps(Game g, Piece u, Hex from, int left, int slack) {
    if (XRules.safeEnd(g) && !u.isLeader()) return XRules.safeRetreatSteps(g, u, from, left, slack);   // X34: ending clear of the enemy
    List<Hex> steps = new ArrayList<>(XRules.anyRetreat(g, u, from, evadeSteps(g, u, from)));   // X20, X23: retreats in any direction
    steps.removeIf(g::noRetreatTo);   // TT42: never back onto the beach
    int best = -1; List<Hex> out = new ArrayList<>();
    for (Hex h : steps) {
      int r = reach(g, u, h, left - 1);
      if ((g.druid(g.leaderAt(h)) || XRules.passOnly(g, h)) && r == 0) continue;   // C3i17: through a Druid's hex, never ending there; X78: nor in the tower
      int v = r + 1;
      if (v > best) { best = v; out.clear(); }
      if (v == best) out.add(h);
    }
    return out;
  }
  /** Hexes of retreat that can still be made from h (a lone friendly leader ends the retreat in full). */
  /** The longest retreat open to u, up to n hexes. */
  static int retreatReach(Game g, Piece u, int n) { int best = 0; for (Hex h : XRules.anyRetreat(g, u, u.hex, evadeSteps(g, u, u.hex))) { if (g.noRetreatTo(h)) continue; int r = reach(g, u, h, n - 1); if ((g.druid(g.leaderAt(h)) || XRules.passOnly(g, h)) && r == 0) continue; best = Math.max(best, 1 + r); } return best; }
  private static int reach(Game g, Piece u, Hex h, int left) {
    if (left <= 0) return 0;
    if (XRules.coastSide(g, h) != null) return left;   // X44: the coast ends the retreat in full
    Piece l = g.leaderAt(h); if (l != null && l.side == u.side && l != g.attachedLeader(u) && !g.druid(l) && !XRules.noHalt(g, h) && !XRules.passHex(g, h)) return left;   // X45: a leader with the oxen carts halts nothing
    int best = 0;
    for (Hex n : XRules.anyRetreat(g, u, h, evadeSteps(g, u, h))) { if (g.noRetreatTo(n)) continue; int r = reach(g, u, n, left - 1); if ((g.druid(g.leaderAt(n)) || XRules.passOnly(g, n)) && r == 0) continue; best = Math.max(best, 1 + r); }
    return best;
  }

  // =============================================================== unit evade

  /** An evading unit moves 2 hexes toward its own side (1 only if that is all it can do). A war machine then leaves. */
  static final class EvadeMove implements Game.Proc {
    final int unit; int done, target; boolean finished;
    final Set<Integer> passed = new HashSet<>();   // X45: leaders passed by (LEADER_NO_HALT)
    EvadeMove(int unit) { this.unit = unit; }
    private List<Hex> safeOpts(Game g, Piece u) {   // X34: to a safe hex 2 away, else 1; X33: 4 after a Parthian Shot's flag
      if (done == 0) {
        if (target == 0) { target = 2; if (g.scored.remove("parthianFlag:" + u.id)) {
          target = 4;
          if (XRules.safeEvadeSteps(g, u, u.hex, u.hex, 4).isEmpty()) { target = 2; g.log("log.parthianShort", Msg.p(u)); g.removeBlocks(u, 1, null); if (u.gone) return new ArrayList<>(); }
        } }
        List<Hex> l = XRules.safeEvadeSteps(g, u, u.hex, u.hex, target);
        if (l.isEmpty() && target > 1) { target = 1; l = XRules.safeEvadeSteps(g, u, u.hex, u.hex, 1); }   // X34: 1 hex if no safe hex 2 away
        return l;
      }
      return done >= target ? new ArrayList<>() : XRules.safeEvadeSteps(g, u, u.retreatFrom, u.hex, target - done);
    }
    @Override public Decision run(Game g) {
      Piece u = g.piece(unit);
      if (u.gone) return null;
      if (done == 0 && u.retreatFrom == null) u.retreatFrom = u.hex;
      while (done < Math.max(2, target)) {
        if (XRules.safeEnd(g)) {
          List<Hex> opts = safeOpts(g, u);
          if (opts.isEmpty() || u.gone) break;
          if (opts.size() > 1) { Decision d = g.dec(Decision.Kind.EVADE, u.side, "prompt.evade", Msg.p(u)); d.hexes.addAll(opts); d.subject = u.id; return d; }
          if (step(g, u, opts.get(0))) done = 99;
          if (u.gone || g.phase == Phase.OVER) return null;
          continue;
        }
        List<Hex> opts = new ArrayList<>();
        for (Hex h : XRules.anyEvade(g, u, u.hex, evadeSteps(g, u, u.hex))) {
          if (XRules.exitNear(g, u, h)) continue;   // X28: no evade toward the exit before the first reshuffle
          if (done == 0) { Piece l = g.leaderAt(h); boolean stop = (l != null && l != g.attachedLeader(u) && !g.druid(l) && !XRules.noHalt(g, h)) || XRules.coastSide(g, h) != null; if ((stop && !XRules.passOnly(g, h)) || !XRules.anyEvade(g, u, h, evadeSteps(g, u, h)).isEmpty()) opts.add(h); }
          else if (!g.druid(g.leaderAt(h)) && !XRules.passOnly(g, h)) opts.add(h);   // C3i17: never ending on a Druid; X78: nor in the tower
        }
        if (opts.isEmpty() && done == 0) for (Hex h : XRules.anyEvade(g, u, u.hex, evadeSteps(g, u, u.hex))) if (!g.druid(g.leaderAt(h)) && !XRules.passOnly(g, h) && !XRules.exitNear(g, u, h)) opts.add(h);   // only one hex possible
        if (done == 0) for (Hex h : throughHexes(g, u)) if (!opts.contains(h)) opts.add(h);   // JB06: through a friendly unit
        if (opts.isEmpty() || u.gone) break;
        if (opts.size() > 1) { Decision d = g.dec(Decision.Kind.EVADE, u.side, "prompt.evade", Msg.p(u)); d.hexes.addAll(opts); d.subject = u.id; return d; }
        boolean thr = Board.distance(u.hex, opts.get(0)) == 2;
        if (step(g, u, opts.get(0)) || thr) done = 99;
        if (u.gone || g.phase == Phase.OVER) return null;
      }
      if (finished) return null;
      finished = true; u.retreatFrom = null;
      finish(g, u);
      return null;
    }
    @Override public boolean accept(Game g, Action a) {
      if (a.type != Action.Type.RETREAT) return false;
      Piece u = g.piece(unit); Hex h = a.hex(0);
      if (!g.decision.hexes.contains(h)) return false;
      boolean thr = Board.distance(u.hex, h) == 2;   // JB06: through a friendly unit
      if (step(g, u, h) || thr) done = 99;
      return true;
    }
    /** One evade step; true when it ends the evade (a lone friendly leader joins the unit). */
    private boolean step(Game g, Piece u, Hex h) {
      Piece l = passed.contains(g.attachedLeader(u) == null ? -1 : g.attachedLeader(u).id) ? null : g.attachedLeader(u), lone = g.leaderAt(h);
      if (XRules.passHex(g, h)) lone = null;   // X45: nor an evade
      boolean noHalt = lone != null && lone != l && XRules.noHalt(g, h);
      Hex from = u.hex; u.hex = h; if (l != null) l.hex = h; done++;
      XRules.pairFollow(g, u, from, h, l, passed);   // X45: a second leader goes too
      passed.clear(); if (noHalt) for (Piece q : XRules.leadersAt(g, h)) if (q != l) passed.add(q.id);
      XRules.tokenReplaced(g, u, h);   // RL01: a friendly unit falls back onto the token defenders
      g.log("log.evadeStep", Msg.p(u), from, h);
      if (g.wetHex(h)) marshCheck(g, u, Msg.of("roll.marsh"));
      if (XRules.wet(g, h)) { XRules.wetRetreat(g, null, u); return true; }   // X10: the evade stops in the wetlands, a block lost
      if (g.option("CAPTURE_ANY")) Moves.capture(g, u);   // X67: a camp tile entered by an evade is taken too
      if (XRules.coastSide(g, h) != null) return true;   // X44: the coast ends the evade
      if (done == 1 && XRules.rampartRetreatLoss(g, u, h)) { g.log("log.rampartRetreatLoss", Msg.p(u)); g.removeBlocks(u, 1, null); if (u.gone || g.phase == Phase.OVER) return true; }   // JB17: over the rampart in the dark
      if (g.entrenched(h)) mantraps(g, u);   // BS04: every hex of the entrenchments crossed
      g.groveBurns(u, h);   // TT12: evading into the burning grove
      if (riverDeath(g, u, h)) { /* BS10 */ }
      if (lone != null && lone != l && !g.druid(lone) && !noHalt) { g.log("log.leaderAttachesStop", Msg.p(lone), Msg.p(u)); return true; }   // X45: the Barca sons halt no evade
      return false;
    }
    private void finish(Game g, Piece u) {
      if (u.gone || !u.kind.warMachine()) return;
      g.removeNoBanner(u, "log.crewEscapes");   // an attached leader stays in the hex, alone
    }
  }

  // =============================================================== leader evade and escape

  /** A leader evades 1, 2 or 3 hexes toward his own side, or off it; through enemy units he must escape (rule book 13). */
  static final class LeaderEvade implements Game.Proc {
    final int leader;
    /** The map edge it evades towards (its own; 210's Rolling Fire: the Roman edge, whoever the leader is). */
    Side toward;
    LeaderEvade(int leader) { this.leader = leader; }
    LeaderEvade(int leader, Side toward) { this.leader = leader; this.toward = toward; }
    @Override public Decision run(Game g) {
      Piece l = g.piece(leader);
      if (l.gone) return null;
      Map<Hex, List<Hex>> dests = new LinkedHashMap<>(); List<Hex> offPath = new ArrayList<>();
      if (g.option("LEADER_TO_NEAREST")) for (Hex h : XRules.nearestFriends(g, l)) dests.put(h, new ArrayList<>(List.of(h)));   // X07: straight to the nearest friendly unit
      else paths(g, l, toward != null ? toward : l.retreatTo != null ? l.retreatTo : l.side, l.hex, new ArrayList<>(), dests, offPath);
      if (toward == null && l.retreatTo == null && XRules.eitherArmy(g, l) && !g.option("LEADER_TO_NEAREST")) paths(g, l, l.side.other(), l.hex, new ArrayList<>(), dests, offPath);   // X61: Acilius either way
      XRules.cavLeaderDests(g, l, dests);   // X12: or as the cavalry
      XRules.anyLeaderDests(g, l, dests);   // X23: the ambush leader evades any way
      XRules.safeLeaderDests(g, l, dests);   // X34: any way, further each hex
      dests.keySet().removeIf(h -> XRules.leaderBarred(g, l, h) || XRules.cmdNoJoin(g, l, h));   // X29: the tribal chiefs
      if (dests.isEmpty() && offPath.isEmpty()) { g.log("log.leaderCannotEvade", Msg.p(l)); g.eliminate(l, null); return null; }
      Decision d = g.dec(Decision.Kind.LEADER_RETREAT, l.side, "prompt.leaderEvade", Msg.p(l));
      d.hexes.addAll(dests.keySet()); if (!offPath.isEmpty()) d.options.add("OFF"); d.subject = l.id;
      return d;
    }
    @Override public boolean accept(Game g, Action a) {
      if (a.type != Action.Type.LEADER_RETREAT) return false;
      Piece l = g.piece(leader);
      Map<Hex, List<Hex>> dests = new LinkedHashMap<>(); List<Hex> offPath = new ArrayList<>();
      if (g.option("LEADER_TO_NEAREST")) for (Hex h : XRules.nearestFriends(g, l)) dests.put(h, new ArrayList<>(List.of(h)));
      else paths(g, l, toward != null ? toward : l.retreatTo != null ? l.retreatTo : l.side, l.hex, new ArrayList<>(), dests, offPath);
      if (toward == null && l.retreatTo == null && XRules.eitherArmy(g, l) && !g.option("LEADER_TO_NEAREST")) paths(g, l, l.side.other(), l.hex, new ArrayList<>(), dests, offPath);   // X61: Acilius either way
      XRules.cavLeaderDests(g, l, dests);   // X12: or as the cavalry
      XRules.anyLeaderDests(g, l, dests);
      XRules.safeLeaderDests(g, l, dests);
      dests.keySet().removeIf(h -> XRules.leaderBarred(g, l, h) || XRules.cmdNoJoin(g, l, h));
      boolean off = "OFF".equals(a.arg(0));
      List<Hex> path = off ? offPath : dests.get(a.hex(0));
      if (path == null || (off && offPath.isEmpty())) return false;
      g.procs.pop();
      Hex from = l.hex;
      for (Hex h : path) {
        Piece e = g.unitAt(h);
        l.hex = h;
        if (e != null && e.side != l.side) {
          int n = escapeDice(e);
          List<Face> f = g.rollDice(n);
          boolean hit = f.contains(Face.LEADER);
          Game.Roll r = g.showRoll(e.side, Msg.of("roll.escape", Msg.p(l)), f, l.id);
          r.at = h;   // rolled in the enemy unit's hex, the leader there with it
          r.result = Msg.of(hit ? "result.leaderHit" : "result.leaderMissed");
          g.log("log.escape", Msg.p(l), Msg.p(e), Msg.dice(f));
          if (hit) { g.eliminate(l, null); return true; }
        } else if (e == null && g.wetHex(h)) {
          marshCheck(g, l, Msg.of("roll.marsh"));
          if (l.gone) return true;
        }
        if (e == null && g.entrenched(h)) { mantraps(g, l); if (l.gone) return true; }   // BS04
        if (riverDeath(g, l, h)) return true;   // BS10
      }
      if (off && l.name != null && g.option("LEADER_OFF_CHECK:" + l.name.replace(' ', '_'))) {   // JD46: the attempt on Alexander's life at the Acheron
        List<Face> f = g.rollDice(1);
        Game.Roll r = g.showRoll(l.side.other(), Msg.of("roll.leaderCheck", Msg.p(l)), f, l.id);
        boolean hit = f.contains(Face.LEADER);
        r.result = Msg.of(hit ? "result.leaderHit" : "result.leaderMissed");
        if (hit) { g.eliminate(l, null); return true; }
      }
      if (off) { if (XRules.offLost(g, l)) { g.log("log.leaderOffLost", Msg.p(l)); g.eliminate(l, null); return true; } if (XRules.offCard(g, l)) { XRules.offEnemy(g, l); return true; } g.removeNoBanner(l, "log.leaderOff"); XRules.escapeBanner(g, l); XRules.offEnemy(g, l); return true; }   // X18: Leonidas disgraced; Xerxes gone, a card fewer
      g.log("log.leaderEvades", Msg.p(l), from, l.hex);
      Piece u = g.unitAt(l.hex);
      if (u != null) g.log("log.leaderAttaches", Msg.p(l), Msg.p(u));
      return true;
    }
    /** Destinations and, for each, the path with the fewest escapes; the shortest path off the battlefield. */
    private static void paths(Game g, Piece l, Side to, Hex h, List<Hex> path, Map<Hex, List<Hex>> dests, List<Hex> offPath) {
      if (path.size() >= 3) return;
      if (XRules.evadeShort(g, l) && !path.isEmpty()) { Piece pu = g.unitAt(path.get(path.size() - 1)); if (pu == null || pu.side == l.side) return; }   // X45: 1 hex, or past enemy units
      List<Hex> rear = g.board.rearNeighbours(h, to);
      if (g.board.isBaseline(h, to) && (offPath.isEmpty() || escapes(g, l, path) < escapes(g, l, offPath))) { offPath.clear(); offPath.addAll(path); if (offPath.isEmpty()) offPath.add(h); }
      for (Hex n : rear) {
        if (g.board.impassable(n) || g.fordBars(l, n) || XRules.hillBarred(g, l, n) || XRules.swollen(g, n)) continue;   // X21: the hills   // 407: leaders do not ford Medway   // X45: nor into the swollen river
        Piece u = g.unitAt(n), ld = g.leaderAt(n);
        List<Hex> p2 = new ArrayList<>(path); p2.add(n);
        boolean enemy = (u != null && u.side != l.side) || (u == null && ld != null && ld.side != l.side);
        boolean friendLeader = ld != null && ld.side == l.side && ld != l;
        if (g.druid(l) && u != null && u.side == l.side) friendLeader = true;   // C3i17: a Druid never joins a unit (it may pass)
        if (!enemy && !friendLeader) {
          List<Hex> cur = dests.get(n);
          if (cur == null || escapes(g, l, p2) < escapes(g, l, cur)) dests.put(n, p2);
        }
        paths(g, l, to, n, p2, dests, offPath);
      }
    }
    private static int escapes(Game g, Piece l, List<Hex> p) {
      if (g.option(Game.LR1)) return (int) Math.round(1e6 * lossChance(g, l, p));
      int n = 0; for (Hex h : p) { Piece u = g.unitAt(h); if (u != null && u.side != l.side) n += 10 + escapeDice(u); } return n;
    }
    /** LR1 (games from 0.1.298; Mark, 7 Dec 2026: the route "to maximum benefit" of the retreating player): the chance the
     *  leader is lost on the way, as accept() would roll it: an escape (a helmet on any of the unit's dice), a marsh or
     *  JD109 river check (a helmet), BS04 entrenchments (a sword on 2 dice), BS10's River of Death (always). */
    static double lossChance(Game g, Piece l, List<Hex> p) {
      double live = 1;
      for (Hex h : p) {
        Piece e = g.unitAt(h);
        if (e != null && e.side != l.side) live *= Math.pow(5.0 / 6, escapeDice(e));
        else if (e == null && g.wetHex(h) && !XRules.wetlands(g)) live *= 5.0 / 6;
        if (e == null && g.entrenched(h)) live *= 25.0 / 36;
        if (g.option("RIVER_DEATH:" + l.side) && (g.board.terrain(h) == Terrain.FORDABLE_RIVER || g.board.terrain(h) == Terrain.RIVER)) live = 0;
      }
      return 1 - live;
    }
    /** An escaping leader faces the dice the unit rolls when it attacks (Leader FAQ): full-strength warriors 4, barbarian chariots 3. */
    static int escapeDice(Piece e) { return e.kind.elephant() ? 1 : e.kind.cc + (e.kind.fullStrengthBonus() && e.full() ? 1 : 0); }
  }

  // =============================================================== elephants

  /** Elephant Rampage: two dice against every unit and lone leader next to the retreating elephant, friend or foe. */
  static final class Rampage implements Game.Proc {
    final int el; final Side causer; boolean done;
    /** RV1: the units and lone leaders still to roll against (the causer picks the order), and leaders that survived. */
    List<Integer> left; final List<Integer> evaders = new ArrayList<>();
    Rampage(int el, Side causer) { this.el = el; this.causer = causer; }
    @Override public Decision run(Game g) {
      if (done) return null;
      if (left == null) {
        Piece e = g.piece(el);
        if (e.gone) { done = true; return null; }
        g.log("log.rampage", Msg.p(e));
        List<Piece> victims = new ArrayList<>();
        for (Hex h : g.board.neighbours(e.hex)) { Piece u = g.unitAt(h); if (u != null) victims.add(u); else { Piece l = g.leaderAt(h); if (l != null) victims.add(l); } }
        // before RV1 the order is fixed: the side that did not cause it first
        victims.sort(Comparator.comparingInt(p -> p.side == causer ? 1 : 0));
        left = new ArrayList<>(); for (Piece v : victims) left.add(v.id);
      }
      while (!left.isEmpty()) {
        left.removeIf(id -> g.piece(id).gone);
        if (left.isEmpty() || g.phase == Phase.OVER) break;
        if (g.option(Game.RV1) && left.size() > 1) {   // RV1 (rule book p.15): the player who caused the Rampage settles the order
          Decision d = g.dec(Decision.Kind.RAMPAGE_ORDER, causer, "prompt.rampageOrder", Msg.p(g.piece(el)));
          d.pieces.addAll(left); d.subject = el;
          return d;
        }
        roll(g, g.piece(left.remove(0)));
      }
      done = true;
      for (int id : evaders) if (!g.piece(id).gone) g.push(new LeaderEvade(id));
      return null;
    }
    @Override public boolean accept(Game g, Action a) {
      if (a.type != Action.Type.SELECT_PIECE || left == null) return false;
      int id = a.intArg(0);
      if (!left.contains(id)) return false;
      left.remove(Integer.valueOf(id));
      roll(g, g.piece(id));
      return true;
    }
    private void roll(Game g, Piece v) {
      if (v.gone || g.phase == Phase.OVER) return;
      List<Face> f = g.rollDice(2);
      Game.Roll r = g.showRoll(v.side.other(), Msg.of("roll.rampage", Msg.p(v), Msg.p(g.piece(el))), f, v.id);   // the elephant too: the board shows it charging at each one
      g.log("log.rampageRoll", Msg.p(v), Msg.dice(f));
      if (v.isLeader()) {
        if (f.contains(Face.LEADER)) { r.result = Msg.of("result.leaderHit"); g.eliminate(v, null); }
        else { r.result = Msg.of("result.leaderMissed"); evaders.add(v.id); }
        return;
      }
      int hits = 0; for (Face x : f) if (x.weight() == v.kind.weight) hits++;
      r.result = Msg.of("result.hitsOnly", hits);   // a Rampage's flags do nothing: not reported (Mark, 1 Dec 2026)
      if (hits > 0) {
        Piece l = g.attachedLeader(v);
        g.removeBlocks(v, hits, null);
        if (l != null && g.phase != Phase.OVER) leaderCheck(g, null, l, v.gone);
      }
    }
  }

  /** An elephant's retreat (1 hex per flag): blocked by units or a lone enemy leader, they lose the blocks instead. */
  static final class ElephantRetreat implements Game.Proc {
    final Seq seq; final int el, causer; int left; boolean started;
    ElephantRetreat(Seq seq, int el, int causer, int hexes) { this.seq = seq; this.el = el; this.causer = causer; left = hexes; }
    @Override public Decision run(Game g) {
      Piece e = g.piece(el);
      if (e.gone) return null;
      if (!started) { started = true; if (XRules.safeEnd(g)) e.retreatFrom = e.hex; g.log("log.mustRetreat", Msg.p(e), left); }
      while (left > 0) {
        List<Hex> opts = steps(g, e);   // X34
        if (opts.isEmpty()) { e.retreatFrom = null; blocked(g, e); return null; }
        if (opts.size() > 1) { Decision d = g.dec(Decision.Kind.RETREAT, XRules.elephantRetreatChooser(g, e), "prompt.retreat", Msg.p(e), left); d.hexes.addAll(opts); d.subject = e.id; return d; }   // JB19: the enemy picks the path
        step(g, e, opts.get(0));
        if (e.gone || g.phase == Phase.OVER) return null;
      }
      e.retreatFrom = null;
      return null;
    }
    @Override public boolean accept(Game g, Action a) {
      if (a.type != Action.Type.RETREAT) return false;
      Piece e = g.piece(el); Hex h = a.hex(0);
      if (!steps(g, e).contains(h)) return false;
      step(g, e, h);
      return true;
    }
    /** The next hexes of the retreat. EL_SAFE_LAST (JB19): an elephant that cannot end clear of the enemy retreats as usual
     *  (it may end next to it). */
    private List<Hex> steps(Game g, Piece e) {
      if (!XRules.safeEnd(g) || safeFailed) return evadeSteps(g, e, e.hex);
      List<Hex> l = XRules.safeRetreatSteps(g, e, e.hex, left, 0);
      if (l.isEmpty() && g.option("EL_SAFE_LAST")) { safeFailed = true; return evadeSteps(g, e, e.hex); }
      return l;
    }
    boolean safeFailed;
    private void step(Game g, Piece e, Hex h) {
      Piece l = g.attachedLeader(e), lone = g.leaderAt(h);
      Hex from = e.hex; e.hex = h; if (l != null) l.hex = h; left--;
      XRules.pairFollow(g, e, from, h, l, null);   // X45: a second leader goes too
      XRules.tokenReplaced(g, e, h);   // RL01: a friendly unit falls back onto the token defenders
      g.log("log.retreats", Msg.p(e), from, h);
      if (lone != null && lone != l) { g.log("log.leaderAttachesStop", Msg.p(lone), Msg.p(e)); left = 0; }
      if (g.wetHex(h)) marshCheck(g, e, Msg.of("roll.marsh"));
      if (XRules.wet(g, h)) { left = 0; XRules.wetRetreat(g, seq, e); }   // X10
      if (g.groveBurns(e, h) && e.gone) left = 0;   // TT12
      if (riverDeath(g, e, h)) left = 0;
      if (g.entrenched(h)) mantraps(g, e);   // BS04: every hex of the entrenchments crossed
    }
    private void blocked(Game g, Piece e) {
      List<Piece> inPath = new ArrayList<>(); List<Piece> leaders = new ArrayList<>();
      for (Hex h : g.board.rearNeighbours(e.hex, e.side)) {
        if (!g.board.onBoard(h)) continue;
        Piece u = g.unitAt(h), l = g.leaderAt(h);
        if (u != null) inPath.add(u); else if (l != null && l.side != e.side) leaders.add(l);
      }
      int k = left; left = 0;
      if (inPath.isEmpty() && leaders.isEmpty()) {   // the battlefield edge or impassable terrain: the elephant loses the blocks
        g.log("log.retreatBlocked", Msg.p(e), k);
        Piece l = g.attachedLeader(e);
        int lost = g.removeBlocks(e, k, null);
        if (l != null && lost > 0 && g.phase != Phase.OVER) leaderCheck(g, seq, l, e.gone);
        return;
      }
      g.log("log.elephantBlocked", Msg.p(e), k);
      g.holdVictory = true;
      try {
        // each one trampled is shown as a roll without dice (display only), so the board shows the elephant charging at it
        // before its blocks come off, as a Rampage's are (Mark, 28 Nov 2026)
        for (Piece l : leaders) { Game.Roll r = g.showRoll(e.side, Msg.of("roll.trampled", Msg.p(l), Msg.p(e)), new ArrayList<>(), l.id); r.result = Msg.of("result.leaderHit"); g.eliminate(l, null); }
        for (Piece u : inPath) { Piece l = g.attachedLeader(u); Game.Roll r = g.showRoll(e.side, Msg.of("roll.trampled", Msg.p(u), Msg.p(e)), new ArrayList<>(), u.id); int lost = g.removeBlocks(u, k, null); r.result = Msg.of("result.hitsOnly", lost); if (l != null && !l.gone) leaderCheck(g, null, l, u.gone); }
      } finally { g.holdVictory = false; }
      g.checkVictory();
    }
  }
}
