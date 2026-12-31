// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.engine;
import ccue.engine.Msg;

import ccaue.engine.Board.*;
import ccaue.engine.Game.Phase;
import ccaue.engine.Types.*;
import java.util.*;

/** Movement (rule book 8, terrain 16). Each ordered unit or leader makes one move, chosen by its destination. */
final class Moves {
  private Moves() {}

  static void begin(Game g) {
    g.phase = Phase.MOVE;
    XRules.emplacedOrders(g);   // X11: a war machine is ordered with the unit in its hex
    if (g.epic == null && (g.effective == Card.CLASH_OF_SHIELDS || g.effective == Card.DARKEN_THE_SKY)) { Combat.begin(g); return; }
    decision(g);
  }

  static void decision(Game g) {
    g.decision = g.dec(Decision.Kind.MOVE, g.active, g.phase == Phase.MOVE2 ? "prompt.move2" : "prompt.move", g.active);
    for (Piece p : g.pieces) if (!p.gone && p.side == g.active && canMove(g, p) && (!destinations(g, p).isEmpty() || canExit(g, p) || Siege.canTestudo(g, p))) g.decision.pieces.add(p.id);
    for (Piece w : g.wagons) if (canMove(g, w) && (!destinations(g, w).isEmpty() || canExit(g, w))) g.decision.pieces.add(w.id);
    // nothing (more) to move: on at once only if nothing has moved yet; after a move the player ends the phase (Done)
    if (g.decision.pieces.isEmpty() && !anyMoved(g) && !Orders.anySpare(g)) done(g);   // EPIC_SIM: not while a spare order could be given
  }
  static boolean anyMoved(Game g) {
    for (Piece p : g.pieces) if (p.side == g.active && (g.phase == Phase.MOVE2 ? p.secondMoveDone : p.moveDone)) return true;
    return false;
  }

  static void done(Game g) {
    if (g.phase == Phase.MOVE2) { g.endTurn(); return; }
    Combat.begin(g);
  }

  /** Ordered and still free to move (an attached leader moves with his unit; a leader ordered to detach moves alone). */
  static boolean canMove(Game g, Piece p) {
    if (p.wagon) return Wagons.canMove(g, p);
    if (p.gone || p.side != g.active) return false;
    boolean second = g.phase == Phase.MOVE2;
    if (second ? p.secondMoveDone : p.moveDone) return false;
    if (p.leaderJoined || p.fixed || g.held(p) || g.turnFightHeld(p)) return false;   // JD149: the Romans in the camp until Turn and Fight   // AT02: the Cadmea garrison
    if (XRules.held(g, p)) return false;   // X06: Vermina's ambush waits
    if (XRules.refugeHeld(g, p)) return false;   // X72: taken refuge, until relieved
    if (g.firstOrdersBlock(p)) return false;   // C3i19: the Roman first orders
    Card pc = g.cardOf(p);
    if (!g.oneUnit(p) && (pc == Card.CLASH_OF_SHIELDS || pc == Card.DARKEN_THE_SKY)) return false;
    if (second && g.epic != null && (pc != Card.MOVE_FIRE_MOVE || g.oneUnit(p))) return false;   // Epic: only Move-Fire-Move units move again
    if (p.isLeader() && p.detached && p.name != null && g.option("FOLLY:" + p.name) && g.unitAt(p.hex) != null && g.unitAt(p.hex).side == p.side && g.unitAt(p.hex).kind == Kind.HCH) return false;   // BS10: Teumann never leaves his war cart by choice
    if (p.isLeader() && !p.ordered && !p.detached && rushing(g, p)) return true;   // KR01: Boudica to the fight
    if (p.isLeader()) return (p.ordered && (p.hex == null || g.isLoneLeader(p))) || p.detached;
    return p.ordered;
  }

  /** Movement allowance for this move. */
  static int allowance(Game g, Piece p) {
    if (g.reserveMover != 0 && g.reserveMover == p.id) return g.reserveHexes;
    if (!p.isLeader() && g.releasedNow(p)) return 2;   // JB06: the released force moves up to 2 hexes   // X09, X12: the Elephant Reserve Move, the cavalry special move
    if (p.isLeader() && XRules.leaderTied(g, p)) return 0;   // X18: Xerxes stays with his Immortals
    if (p.isLeader() && XRules.leaderMove(g, p) > 0) return XRules.leaderMove(g, p);   // X19: Caesar 4 hexes
    if (p.isLeader()) return (p.hex != null && g.board.terrain(p.hex) == Terrain.LAAGER && g.laagerSide() != null) || g.climbWall(p.hex) || g.building(p.hex) ? 1 : 3;
    Card c = g.cardOf(p); Kind k = p.kind;
    int m = k == Kind.WR ? 2 : k.move;
    if (XRules.movesAsAux(g, p)) m = Kind.AX.move;   // X18: the Immortals move like auxilia
    m = XRules.kindMove(g, p, m);   // X12: the Carthaginian heavy cavalry move 3
    if (XRules.marching(g, p) && p.ordered) return 2;   // X12: the African infantry's march
    if (XRules.legionMarch(g, p)) m = Math.max(m, 2);   // X66: the legions' march, 2 clear hexes away from the enemy
    if (p.julian || g.leaderMove2(p) || p.specialIs("Skiritae") || p.specialIs("Legio X") || p.specialOpt(g, "SPECIAL_MOVE2") || p.specialOpt(g, "SPECIAL_MOVE2B") || p.specialOpt(g, "SPECIAL_MOVE2DT")) m = Math.max(m, 2);   // SPECIAL_MOVE2B:name (TT38 Messenian Heroes): 2 hexes and battle   // SPECIAL_MOVE2:name (the Hypaspists) too   // Legio X: 2 hexes and no battle   // Julian legions; Caesar leading a foot unit; Skiritae
    if (!g.oneUnit(p)) {
      if (c == Card.LINE_COMMAND && !XRules.lineAny2(g, p.side)) m = XRules.lineMove2(g, p) ? 2 : 1;   // X04: the Silver Shields move 2
      if (XRules.vetInit(g, p) || XRules.lineVet(g, p) || XRules.lineMarch(g, p)) m = Math.max(m, 2);   // X21: Roman veteran initiative; X23 optional
      if (c == Card.PART_RANKS && !k.warMachine()) m = g.option(Game.PR2) ? 2 : Math.max(m, 2);   // Epic: move 2 and battle (PR2: up to 2 for every unit, Mark 18 Nov 2026)
      if (c == Card.RETIRE_REFORM) m = 2;                                  // Epic: exactly 2 hexes back
      if (c == Card.DOUBLE_TIME && k.foot && !k.warMachine()) m = k == Kind.WR && !XRules.wrNoCharge(g, p) ? 3 : Math.max(m, 2);   // X22: no 3-hex warrior run
      if (c == Card.DOUBLE_TIME && p.specialOpt(g, "SPECIAL_MOVE2DT")) m = 3;   // X47: the Extraordinarii, 2 hexes or 3 by Double Time
      if (c == Card.DOUBLE_TIME && XRules.tiredLegion(g, p)) m = 1;   // X34: the tired legions
      if (c == Card.MOUNTED_CHARGE && k.mounted() && k.weight == Weight.HEAVY) m = 3;
    }
    if (g.charging(p)) m = 3;   // GC02: the Alamanni charge
    if (XRules.lineRunning(g, p)) m = 3;   // GC05: the Athenian run
    if (p.hex != null && g.board.terrain(p.hex) == Terrain.MARSH && !g.option("MIRE") && !XRules.swamp(g, p.hex)) m = Math.min(m, 1);   // leaving a marsh: one hex only
    if (g.climbWall(p.hex)) m = Math.min(m, 1);   // off a scalable wall: one hex only
    if (p.testudo) m = Math.min(m, 1);   // GC04 1.2: a testudo moves 1 hex
    if (p.kind == Kind.LC && g.option("LC_MOVE3")) m = Math.min(m, 3);   // X06: light cavalry 3 hexes
    if (XRules.chariotWall(g, p) || XRules.aec(g, p)) m = Math.min(m, 1);   // X07: the chariots block, 1 hex
    if (XRules.noble(g, p) && g.option("NOBLE:" + p.side)) m = Math.max(m, 3);   // X07: noble cavalry 3 hexes
    if (g.building(p.hex)) m = Math.min(m, 1);   // RV1: off a building: one hex only
    if (p.hex != null && g.board.terrain(p.hex) == Terrain.LAAGER && g.laagerSide() != null) m = Math.min(m, 1);   // leaving a wagon laager: one hex
    return m;
  }
  /** Hexes a unit may move and still battle (warriors: 2 only when charging into Close Combat). */
  static int battleAllowance(Game g, Piece p) {
    Card c = g.cardOf(p); Kind k = p.kind;
    if (g.charging(p)) return 3;   // GC02: a charge may end in Close Combat
    if (XRules.lineRunning(g, p)) return 3;   // GC05: the run, and battle
    if (!p.isLeader() && g.releasedNow(p)) return 2;   // JB06: the released force moves 2 and battles
    if (XRules.marching(g, p)) return 2;   // X12: the march, and battle
    if (!g.oneUnit(p)) {
      if (c == Card.PART_RANKS && !k.warMachine()) return Math.max(k.moveBattle, 2);
      if (c == Card.RETIRE_REFORM) return 0;
      if (c == Card.LINE_COMMAND && XRules.lineMove2(g, p)) return 2;   // X04: and battle
      if (XRules.vetInit(g, p) || XRules.lineVet(g, p) || XRules.lineMarch(g, p)) return 2;   // X21; X23
      if (c == Card.DOUBLE_TIME && XRules.tiredLegion(g, p)) return 1;   // X34
      if (c == Card.DOUBLE_TIME && k.foot && !k.warMachine()) return k == Kind.WR && !XRules.wrNoCharge(g, p) ? 3 : 2;
      if (c == Card.MOUNTED_CHARGE && k.mounted() && k.weight == Weight.HEAVY) return 3;
    }
    if (g.leaderMove2(p)) return Math.max(k.moveBattle, 2);   // Julius Caesar Rule: move 2 and Close Combat
    if (p.specialIs("Skiritae")) return Math.max(k.moveBattle, 2);   // Spartan Skiritae: move 2 and battle
    if (p.specialOpt(g, "SPECIAL_MOVE2B")) return Math.max(k.moveBattle, 2);   // TT38, TT37
    if (XRules.wrNoCharge(g, p)) return 1;   // X22: no warrior charge but by Double Time
    if (g.tower(p) || g.engine(p)) return 1;   // TT28; BS09: a siege engine fires after moving (with 1 die)
    return k.moveBattle;   // Julian legions: move 2 and forgo battle (Double Time above: 2 and may battle)
  }

  /** May this unit pass through friendly units (light foot and auxilia on Order Light Troops and Move-Fire-Move)? */
  private static boolean passThrough(Game g, Piece p) {
    if (p.isLeader() || g.oneUnit(p)) return false;
    Card c = g.cardOf(p);
    if (c == Card.PART_RANKS) return true;   // Epic: any ordered unit passes through friendly units
    return p.kind.lightFootOrAux() && (c == Card.ORDER_LIGHT || c == Card.MOVE_FIRE_MOVE);
  }

  /** Movement stops on entering this hex. */
  static boolean stops(Game g, Piece p, Hex h) {
    Terrain t = g.board.terrain(h);
    if (t == Terrain.FOREST && XRules.forestMove(g, p)) return false;   // X05: the Gauls move through their forest
    if (t == Terrain.MARSH && g.option("MIRE")) return !p.isLeader() && p.kind.foot;   // X68: foot stop in the reed marsh, horse and leaders go on
    if (XRules.swamp(g, h)) return false;   // X26: light foot and leaders move on through the swamp
    if (t == Terrain.FOREST || t == Terrain.MARSH) return true;
    if (XRules.steepClimb(g, p, h)) return true;   // X66: a steep hill ends the move
    if (XRules.swollen(g, h)) return true;   // X45: the swollen river ends the move
    if (g.option("ROUGH") && t == Terrain.BROKEN) return true;   // JB04: rough ground ends the move
    if (t == Terrain.SEACOAST && g.ship(p)) return true;   // JB02: landing ends the move
    if (XRules.landingStops(g, p, h)) return true;   // X36: coming ashore is the whole move
    if (t == Terrain.BROKEN && (g.option("BADLANDS") || g.option("TRENCH"))) return true;   // X40: the badlands stop units and leaders; BR07, ML02: so does a trench
    if (t == Terrain.FORDABLE_RIVER && !g.option("FORD_NO_STOP")) return true;   // MK08: the fords do not stop movement
    if (g.wagonAt(h) != null) return true;   // Expansion 4: a unit or leader moving onto a wagon's hex stops
    if (t == Terrain.LAAGER && g.laagerSide() != null) return true;   // a wagon laager stops units and leaders
    if (t == Terrain.CAMP && !p.isLeader() && p.special != null && g.option("CAMP_STOP:" + p.special)) return true;   // DC11: the Ne'arin chariots stop in a camp
    if (t == Terrain.CAMP && XRules.campOpen(g)) return true;   // X18: the open Greek camp stops movement
    if (t == Terrain.CAMP && !p.isLeader() && p.kind.elephant() && g.option("CAMP_NO_HORSE")) return true;   // JD42: elephants stop in a camp
    if (t == Terrain.BROKEN && p.isLeader() && g.option("LEADER_BROKEN_GO")) return false;   // X18: leaders cross broken ground as clear
    if (t == Terrain.BROKEN && (p.isLeader() || p.kind.mounted() || g.option("DITCH") || g.option("BROKEN_STOP")) && !XRules.brokenGo(g, p)) return true;   // X45: BROKEN_STOP: foot stop on broken ground too   // (X01: elephants go on)   // a ditch stops every unit (212)
    if (XRules.ditchAt(g, h)) return true;   // X21: a ditch stops every unit and leader
    if (XRules.contactStop(g, p, h)) return true;
    if (XRules.fortEnemy(g, p, h)) return true;   // X73: into the enemy works, and stop
    if (XRules.coastSide(g, h) != null || XRules.worksEnemy(g, p, h)) return true;   // X44: the coast and the enemy camp-works stop   // X29: the Nervii rush stops at the first contact
    if (g.entrenched(h)) return true;   // BS04: the entrenchments stop every unit and leader   // a ditch stops every unit (212)
    if (g.building(h)) return true;   // RV1: entering a building stops the unit or leader
    return false;
  }
  /** 223: a rampart is torn down when a unit of the side (option RAMPART_BREAK:side) occupies it. */
  static void tearRampart(Game g, Piece p, Hex h) {
    if (p.isLeader() || h == null || !g.board.hasRamparts(h) || !g.option("RAMPART_BREAK:" + p.side)) return;
    g.board.removeRamparts(h);
    g.log("log.rampartTorn", Msg.p(p), h);
  }
  /** Could the move from one hex to another (n hexes) have kept clear of the hexes next to this one? */
  static boolean avoids(Game g, Piece p, Hex from, Hex to, int n, Hex away) {
    if (n <= 1) return !g.board.adjacent(to, away);
    Map<Hex, Integer> dist = new HashMap<>(); dist.put(from, 0);
    Deque<Hex> q = new ArrayDeque<>(); q.add(from);
    while (!q.isEmpty()) {
      Hex h = q.poll(); int d = dist.get(h);
      if (h.equals(to)) return true;
      if (d >= n || (d > 0 && stops(g, p, h))) continue;
      for (Hex x : g.board.neighbours(h)) {
        if (dist.containsKey(x) || x.equals(away) || g.board.adjacent(x, away) || !enterable(g, p, x)) continue;
        Piece u = g.unitAt(x); if (u != null && !x.equals(to)) continue;
        dist.put(x, d + 1); q.add(x);
      }
    }
    return false;
  }
  static boolean enterable(Game g, Piece p, Hex h) {
    Terrain t = g.board.terrain(h);
    if (XRules.nileShip(g, p)) return g.board.onBoard(h) && g.board.terrain(h) == Terrain.WATER;   // JB18: the Nile ships sail the river only
    if (g.ship(p)) { Terrain st = g.board.terrain(h); return g.board.onBoard(h) && !g.board.blocked(h) && (st == Terrain.WATER || (st == Terrain.SEACOAST && p.hex != null && Board.distance(p.hex, h) == 1 && p.moved == 0 && !p.battled && g.unitAt(h) == null && g.leaderAt(h) == null)); }   // JB02: a ship sails the sea, and lands its infantry on the coast
    if (!g.board.onBoard(h) || g.board.impassable(h)) return false;
    if (XRules.barred(g, p, h) || XRules.flankBarred(g, p, h)) return false;
    if (XRules.clearOnly(g, p, h)) return false;   // X45: the oxen carts on clear ground only
    if (XRules.wmSwampBars(g, p, h)) return false;   // JB21: the war machines keep clear of the marsh
    if (g.hillBar(p, h) || XRules.cavNoHill(g, p, h)) return false;   // X56: no horse on the hills
    if (g.reserveBars(p, h) || g.forestBar(p, h)) return false;   // JD17: the muleteers' woods   // JD07: not into the hexes of a reinforcement still to come
    if (g.roughBars(p, h)) return false;   // JB04: no horse in the rough ground
    if (XRules.swampBars(g, p, h)) return false;   // X26: only light foot and leaders in the swamp
    if (g.temple(h) && !p.isLeader() && p.kind.cavalry()) return false;   // JB11: no horse in the temples   // JB06: the hills of the Carthaginian left, closed in the first turns   // X05: the Gallic safe zone; X06: the flank closed in the first turns
    if (t == Terrain.HILL && g.baggage(p)) return false;   // TT14: the baggage never enters a hill
    if (!p.isLeader() && p.kind.mounted() && g.scenario.noMounted.contains(h)) return false;   // C3i11: Agathocles' tower
    if (g.wall(h) && !p.isLeader() && (p.kind.mounted() || p.kind.warMachine())) return false;   // scalable walls: no horse or war machine
    if (t == Terrain.BROKEN && g.option("TRENCH") && !p.isLeader() && p.kind.warMachine()) return false;   // BR07: no war machine in the trenches
    if (g.building(h) && !p.isLeader() && (p.kind.mounted() || p.kind.warMachine())) return false;   // RV1: buildings: no horse or war machine
    if (g.gateClosed(h, p)) return false;   // RV1: only units allied to the city pass its gate
    if (p.confine != null && !p.confine.contains(h)) return false;
    if (XRules.noEnter(g, p, h) || XRules.cavNoFort(g, p, h)) return false;
    if (p.retreatFrom == null && XRules.exitNear(g, p, h)) return false;   // X28: kept back from the exit until the first reshuffle (a retreat may go there)
    if (XRules.coastBarred(g, p, h) || XRules.landingBarred(g, p, h)) return false;   // X36: the sea and the shore, Roman only   // X44: the coast, Syracusan light foot only   // X20: the walls of Capua; the Roman works closed to Carthaginian horse
    if (XRules.lightOnly(g, p, h) || XRules.hillBarred(g, p, h) || XRules.scytheBarred(g, p, h) || XRules.palisadeBarred(g, p, h)) return false;   // X21: hills only for the Men of Chaeronea; chariots out of ditches and broken ground; horse off the palisades
    if (XRules.noBroken(g, p, h)) return false;   // X18: no Persian horse or chariots on broken ground
    if (g.fordBars(p, h)) return false;
    if (XRules.wetBarred(g, p, h)) return false;   // X10: no chariot or phalanx in the wetlands   // 407: the river, light foot only
    if (g.riverBarred(p, h)) return false;   // C3i17: Embolden Roman Leaders
    if (t == Terrain.CAMP && g.wagonAt(h) != null) return false;   // Expansion 4: a wagon on a Fortified Camp: no one enters
    if (!p.isLeader() && p.kind.warMachine() && (t == Terrain.BROKEN || t == Terrain.MARSH)) return false;
    return true;
  }

  /**
   * Why a unit may not move to a hex: the rule that bars it, as an i18n key under "why." (with the allowance for "why.far"),
   * or null when no one rule can be named. For an imported log's slips (Mark, 30 Nov 2026: "the warning about wrong
   * position ... should be accompanied by reference to the rule that has been broken").
   */
  static String whyNot(Game g, Piece p, Hex want) {
    if (p.hex == null || want == null || want.equals(p.hex)) return null;
    int d = Board.distance(p.hex, want), m = allowance(g, p);
    if (d > 1 && g.climbWall(p.hex)) return "why.wallOff";
    if (d > 1 && g.building(p.hex)) return "why.buildingOff";
    if (d > 1 && p.testudo) return "why.testudo";
    if (d > 1 && g.board.terrain(p.hex) == Terrain.MARSH && m <= 1) return "why.marshOff";
    if (d > m) return "why.far:" + m;
    if (!enterable(g, p, want)) return g.wall(want) ? "why.wallHorse" : "why.terrain";
    if (d > 1 && g.climbWall(want)) return "why.wallClimb";
    Piece u = g.unitAt(want);
    if (u != null && u != p) return "why.occupied";
    // a path of plain steps within the allowance: one that only a wall hex on the way, or only the units in the way, cut
    if (!openPath(g, p, want, m, true, true)) {
      if (openPath(g, p, want, m, false, true)) return "why.wallStop";
      if (openPath(g, p, want, m, true, false)) return "why.blocked";
    }
    return null;
  }
  /** Whether a unit could walk to {@code want} in {@code m} hexes, a hex at a time, over enterable hexes (stopping in a wall
   *  hex when {@code walls}, and not through other units when {@code units}). */
  static boolean openPath(Game g, Piece p, Hex want, int m, boolean walls, boolean units) {
    Map<Hex, Integer> dist = new HashMap<>(); Deque<Hex> q = new ArrayDeque<>(); dist.put(p.hex, 0); q.add(p.hex);
    while (!q.isEmpty()) {
      Hex h = q.poll(); int d = dist.get(h);
      if (h.equals(want)) return true;
      if (d >= m || d > 0 && walls && (g.climbWall(h) || stops(g, p, h))) continue;
      for (Hex n : g.board.neighbours(h)) {
        if (dist.containsKey(n) || !enterable(g, p, n)) continue;
        Piece u = g.unitAt(n);
        if (units && u != null && u != p && !n.equals(want)) continue;
        dist.put(n, d + 1); q.add(n);
      }
    }
    return false;
  }

  /** Legal destinations, with the number of hexes moved to reach each. */
  static Map<Hex, Integer> destinations(Game g, Piece p) { return destinations(g, p, null); }
  /** The hexes a legal move to {@code to} goes through, start and end included (from the same search as
   *  {@link #destinations}), or null when it is not a step-by-step move (a reserve entering, a leader set down far off).
   *  For the board and films: a move is drawn along a legal route, never through hexes the rules bar (Mark, 3 Dec 2026:
   *  "don't show move via illegal routes, show a legal route!!!!"). */
  static List<Hex> route(Game g, Piece p, Hex to) {
    if (p.hex == null || to == null || p.wagon) return null;
    Map<Hex, Hex> prev = new HashMap<>();
    if (!destinations(g, p, prev).containsKey(to)) return null;
    LinkedList<Hex> r = new LinkedList<>();
    for (Hex h = to; h != null && r.size() < 64; h = prev.get(h)) { r.addFirst(h); if (h.equals(p.hex)) return r; }
    return null;
  }
  /** As {@link #destinations(Game, Piece)}, noting in {@code prev} (when not null) the hex each hex was reached from. */
  static Map<Hex, Integer> destinations(Game g, Piece p, Map<Hex, Hex> prev) {
    if (p.wagon) return Wagons.destinations(g, p);
    Map<Hex, Integer> out = new LinkedHashMap<>();
    int max = allowance(g, p);
    if (max <= 0) return out;
    boolean leader = p.isLeader(), through = passThrough(g, p);
    Piece myLeader = leader ? null : g.attachedLeader(p);
    Map<Hex, Integer> dist = new HashMap<>(); Deque<Hex> q = new ArrayDeque<>();
    Set<Hex> mired = new HashSet<>();   // X68: reached through a marsh hex already
    if (p.hex == null) {   // a reserve entering: set onto an empty hex of the enemy baseline (the first hex of its move)
      Scenario.Reserve rv = p.reserve == null ? null : g.scenario.reserve(p.reserve);
      if (rv != null && rv.steps > 0) max = Math.min(max, rv.steps);   // JB19: the entry hex and one more
      for (Hex e : entryHexes(g, p)) { dist.put(e, 1); out.put(e, 1); if (rv == null || !rv.stay) q.add(e); }   // 410: set on the baseline, no further
    } else { dist.put(p.hex, 0); q.add(p.hex); }
    if (leader && p.hex != null && p.moved == 0) for (Hex j : g.leaderJump(p)) { dist.put(j, 0); out.put(j, 0); q.add(j); }   // JD27: Scopas picked up and set down on the far wing
    while (!q.isEmpty()) {
      Hex h = q.poll(); int d = dist.get(h);
      if (d >= max) continue;
      if (d > 0 && stops(g, p, h)) continue;
      for (Hex n : g.board.neighbours(h)) {
        int step = g.board.terrain(n) == Terrain.PALM && !g.option("PALM_EASY") ? 2 : XRules.ditchStep(g, p, h, n);   // X06: palm trees count 2 hexes (X78: not there); X38: cavalry climbing out of the ditch
        if (XRules.hillUp2(g, p, h, n)) step = Math.max(step, 2);   // X78: up a hill costs 2
        boolean mireIn = XRules.mire(g, n);
        if (mireIn && (leader || !p.kind.foot) && !mired.contains(h)) step = Math.max(step, 2);   // X68: horse and leaders pay 2 for the first marsh hex
        if (mireIn && !leader && p.kind.foot && (d > 0 || p.hex == null)) continue;   // X68: foot only from the hex next to it
        if ((dist.containsKey(n) && dist.get(n) <= d + step) || !enterable(g, p, n) || d + step > max) continue;
        if (!leader && g.board.hasRamparts(h) && g.option("RAMPART_EXIT_BAR:" + p.side) && (g.board.terrain(n) == Terrain.FORDABLE_RIVER || g.board.terrain(n) == Terrain.BROKEN)) continue;   // JT01: the Judeans leave the walls only by the Eastern Gate
        if (g.steepForestHill(n, h) || g.hillCut(n, h) || g.wallSideBarred(h, n)) continue;   // BS09: the outer wall only from the ramp   // 308: no climbing from the forest; AC09: nor out of the pass
        if (XRules.bridgeCut(g, h, n) || XRules.cavBars(g, p, h, n)) continue;
        if (XRules.fortEnemy(g, p, n) && (leader || d > 0 || p.hex == null)) continue;   // X73: the enemy works only from the hex next to them, never by a lone leader
        if (XRules.landingMoveBars(g, p, h, n, d) || XRules.worksStay(g, p, h, n) || XRules.levelBar(g, p, h, n)) continue;   // X50: no climb by Line Command or Double Time   // X67: not out of the camp from its works   // X36: the landing's moves
        if (XRules.worksMoveBar(g, p, h, n)) continue;   // X44: into the camp-works only from next to them   // X05: the bridge only from its ends; X14: cavalry not over a palisade or onto a hill or camp
        if (g.reserveMover != 0 && g.reserveMover == p.id && g.adjacentEnemyUnit(n, p.side)) continue;   // X09: the reserve move keeps away from the enemy
        if (Siege.across(g, h, n)) continue;   // GC04 6.3: not over an intact wall (only by a siege tower or a breach)
        if (g.breach(n) && (d > 0 || p.hex == null)) continue;   // GC04 6.8: entering a breach is the whole move
        if (p.testudo && g.board.terrain(n) != Terrain.CLEAR) continue;   // GC04 1.2: a testudo only on clear hexes
        if (g.climbWall(n) && (d > 0 || p.hex == null)) continue;   // a scalable wall is climbed only from a hex next to it, at the start of the move
        if (g.building(n) && (d > 0 || p.hex == null)) continue;
        if (g.option("COAST_OPEN") && g.board.terrain(n) == Terrain.SEACOAST && (d > 0 || p.hex == null)) continue;
        if (g.option("ROUGH") && g.board.terrain(n) == Terrain.BROKEN && (d > 0 || p.hex == null)) continue;
        if (XRules.steepClimb(g, p, n) && (d > 0 || p.hex == null)) continue;   // X66: a steep hill only from the hex next to it
        if (d + step == 2 && XRules.legionMarch(g, p) && (!XRules.marchSafe(g, p, h) || !XRules.marchSafe(g, p, n))) continue;   // X66: the legion's second hex only on clear ground away from the enemy   // JB04: rough ground only from the hex next to it
        if (g.teeth(h, n) && (leader || p.kind.mounted() || d > 0)) continue;
        if (XRules.teethStop(g, h, n) && (d > 0 || p.hex == null)) continue;   // JB17: through a rampart's front only from the hex next to it   // JB05: through the barricade's teeth, foot only, from the hex next to it   // JB02: the seacoast is entered only from a hex next to it   // RV1: a building is entered only from a hex next to it, at the start of the move
        boolean hedge = !leader && XRules.hedged(g, h, n);   // X29: a hedge is crossed only from the start hex, and it ends the move
        if (hedge && (d > 0 || p.hex == null)) continue;
        if (mireIn || mired.contains(h)) mired.add(n); else mired.remove(n);
        if (XRules.swollenBar(g, p, h, n, d)) continue;   // X45: the swollen river, by Carthaginian leaders and horse from the hex next to it
        Piece u = g.unitAt(n), l = g.leaderAt(n);
        if (leader) {
          if (u != null && u.side != p.side) continue;
          if (u == null && l != null && l.side != p.side) continue;
          dist.put(n, d + step); if (prev != null) prev.put(n, h);
          boolean end = (l == null || l == p || XRules.pairRoom(g, p, n));   // may not end on another friendly leader (X45: two may share a hex)
          if (end) out.put(n, d + step);
          if (!g.climbWall(n) && !XRules.teethStop(g, h, n)) q.add(n);   // JB17: a rampart front stops a leader too   // leaders move through friendly units and leaders; a scalable wall hex ends a leader's move too (Scalable City Walls: "A foot unit or leader that enters ... must stop")
          continue;
        }
        if (XRules.tokenFor(g, p, u)) { if (!hedge) { dist.put(n, d + step); if (prev != null) prev.put(n, h); out.put(n, d + step); } continue; }   // RL01: a friendly unit replaces the token defenders there, and stops
        if (u != null && u.emplaced && u.side == p.side && !p.emplaced) u = null;   // X11: a friendly unit may share a war machine's hex
        if (hedge && u != null) continue;
        if (u != null) {
          if (u.side == p.side && (through || XRules.passUnit(g, p, u) || XRules.throughFoot(g, p, u) || (XRules.nileShip(g, p) && XRules.nileShip(g, u))) && d + step < max && !(g.cardOf(p) == Card.PART_RANKS && u.ordered)) { dist.put(n, d + step); if (prev != null) prev.put(n, h); q.add(n); }   // X45: through the Spanish oxen carts   // pass through, may not stop (Part Ranks: not through an ordered unit)
          continue;
        }
        if (l != null) {
          if (l.side != p.side) continue;
          if (g.druid(l)) { dist.put(n, d + step); if (prev != null) prev.put(n, h); q.add(n); continue; }   // C3i17: through a Druid, never onto it
          if (myLeader == null || XRules.pairRoom(g, p, n)) { dist.put(n, d + step); if (prev != null) prev.put(n, h); out.put(n, d + step); }   // joins a lone friendly leader and stops (X45: up to two leaders)
          continue;
        }
        if (hedge) { out.putIfAbsent(n, d + step); continue; }   // the hex is not a step on to anywhere else
        dist.put(n, d + step); if (prev != null) prev.put(n, h); out.put(n, d + step);
        if (XRules.hillStop(g, p, n)) continue;   // JB19: the Romans stop on entering a hill
        if (g.option("STEEP_HILLS") && g.board.terrain(n) == Terrain.HILL && g.board.terrain(h) != Terrain.HILL) continue;   // 223: climbing a steep hill stops the unit
        if (XRules.teethStop(g, h, n)) continue;   // JB17: and stops there
        if (g.climbWall(n) || g.breach(n) || Siege.towerStep(g, h, n)) continue;   // entering a scalable wall stops the unit (GC04: a breach, or the step between a siege tower and the wall)
        q.add(n);
      }
    }
    if (p.hex != null) out.remove(p.hex);
    if (leader) out.keySet().removeIf(h -> XRules.leaderBarred(g, p, h));   // X29: the tribal chiefs keep to their own warriors
    if (XRules.lineForward(g, p) && p.hex != null) out.keySet().removeIf(h -> !XRules.forward(p, p.hex, h));   // X12: the Roman line only forward
    hillPassage(g, p, out);
    // Epic Retire and Reform: exactly 2 hexes toward the own baseline
    if (!leader && !g.oneUnit(p) && g.cardOf(p) == Card.RETIRE_REFORM && p.hex != null) out.keySet().removeIf(h -> (h.r - p.hex.r) * p.side.homeStep() != 2 || out.get(h) != 2);
    // RV1, Part Ranks and Pass Through (Mark, 18 Nov 2026): straight forward or back, a hex at a time (every hex a row nearer or further)
    if (!leader && !g.oneUnit(p) && g.cardOf(p) == Card.PART_RANKS && p.hex != null && g.option(Game.RV1)) out.keySet().removeIf(h -> Math.abs(h.r - p.hex.r) != out.get(h));
    // warriors moving their second hex charge: they must end next to an enemy unit
    // (commandsandcolors.net rules 8: a warrior's charge may end next to an enemy unit or an enemy leader)
    if (!leader && g.charging(p)) {   // GC02: the charge: toward the enemy, 3 hexes or into contact (fewer only if no such hex)
      int d0 = g.nearestEnemy(p.hex, p.side);
      out.keySet().removeIf(h -> g.nearestEnemy(h, p.side) >= d0);
      boolean full = false; for (Map.Entry<Hex, Integer> e : out.entrySet()) if (e.getValue() == 3 || g.adjacentEnemyUnit(e.getKey(), p.side)) full = true;
      if (full) out.entrySet().removeIf(e -> e.getValue() != 3 && !g.adjacentEnemyUnit(e.getKey(), p.side));
      else { int far = 0; for (int v : out.values()) far = Math.max(far, v); final int f = far; out.values().removeIf(v -> v != f); }
      return out;
    }
    if (!leader && p.kind == Kind.WR) out.entrySet().removeIf(e -> e.getValue() >= 2 && g.phase != Phase.MOVE2 && !g.adjacentEnemy(e.getKey(), p.side));
    if (!leader) for (Hex h : XRules.reliefHexes(g, p)) out.put(h, 1);   // X19: the Relief/Cohort Maneuver
    if (leader && !p.ordered && !p.detached && rushing(g, p)) out.keySet().removeIf(h -> { Piece u = g.unitAt(h); return u == null || u.side != p.side || !g.adjacentEnemyUnit(h, p.side); });
    if (g.option("COMMANDER_CHARIOTS")) out.keySet().removeIf(h -> XRules.cmdNoJoin(g, p, h));   // RH: no joining a lone leader, nor a lone leader a unit
    return out;
  }
  /** LEADER_RUSH:Name (KR01 Boudica): not ordered, and not with a unit next to the enemy, the leader may move (3 hexes)
   *  to join a friendly unit that is next to an enemy unit. */
  static boolean rushing(Game g, Piece l) {
    if (l.name == null || l.hex == null || !g.option("LEADER_RUSH:" + l.name.replace(' ', '_'))) return false;
    Piece u = g.unitAt(l.hex);
    return u == null || u.side != l.side || !g.adjacentEnemyUnit(l.hex, l.side);
  }

  /** 604 Thermopylae, Passage through the Hills (option HILL_PASSAGE:SIDE): under a Leadership card, a unit or leader of
   *  that side on a broken-ground hex of its own baseline may instead be set on any vacant broken-ground hex of the
   *  enemy baseline. The passage is the whole move (counted as 1 hex); the unit may then battle, momentum advance and
   *  bonus combat as usual. */
  static void hillPassage(Game g, Piece p, Map<Hex, Integer> out) {
    if (p.hex == null || p.wagon || !g.option("HILL_PASSAGE:" + p.side) || g.phase == Phase.MOVE2) return;
    Card c = g.cardOf(p);
    if (c == null || c.group != Card.Group.LEADERSHIP) return;
    if (p.hex.r != g.board.baselineRow(p.side) || g.board.terrain(p.hex) != Terrain.BROKEN) return;
    int row = g.board.baselineRow(p.side.other());
    for (Hex h : g.board.allHexes()) {
      if (h.r != row || g.board.terrain(h) != Terrain.BROKEN || g.unitAt(h) != null) continue;
      if (g.leaderAt(h) != null) continue;   // vacant hexes only
      out.putIfAbsent(h, 1);
    }
  }

  /** Scenario exits: the unit may leave the battlefield over the enemy baseline (in the sections named) for banners. */
  static Scenario.Exit exitRule(Game g, Piece p) {
    for (Scenario.Exit x : g.scenario.exits) {
      if (x.side != p.side) continue;
      if (p.isLeader()) { if (x.leaders && g.isLoneLeader(p) && (x.leader == null || x.leader.equals("*") || x.leader.replace('_', ' ').equals(p.name))) return x; continue; }
      if (x.leadersOnly) continue;   // RH: only lone leaders leave
      if ((!x.footOnly || p.kind.foot) && (!x.mountedOnly || p.kind.mounted()) && (!x.fullOnly || p.blocks >= p.startBlocks) && (x.kinds.isEmpty() || x.kinds.contains(p.kind))) return x;
    }
    return null;
  }
  static boolean canExit(Game g, Piece p) {
    if (p.wagon) return Wagons.canExit(g, p);
    Scenario.Exit x = exitRule(g, p);
    if (x == null || p.hex == null || g.phase != Phase.MOVE || !canMove(g, p)) return false;
    if (XRules.exitLast(g, p)) return false;   // X45: Hamilcar not before his sons
    if (x.afterGr && XRules.grTurn(g, p.side) < 0) return false;   // X74: only after the Gallic tactical retreat
    if (x.afterMission && !XRules.missionDone(g, p.side)) return false;   // X72: only after the first part of the mission
    if (XRules.exitTooEarly(g, p)) return false;   // X28: not before the first reshuffle
    if (!x.cards.isEmpty()) { Card c = g.cardOf(p); if (c == null || !(x.cards.contains(c.name()) || (c.section() && x.cards.contains("SECTION")))) return false; }   // X44: by a Section or Order Light card
    if (!x.notCards.isEmpty()) { Card c = g.cardOf(p); if (c != null && x.notCards.contains(c.name())) return false; }   // X57: never by a Line Command
    if (!x.left.isEmpty() && exitShort(g, x, p, true) > 0) return false;   // X57/X66: too many units would stay
    if (x.start) return p.moved == 0 && x.hexes.contains(p.hex) && (!x.fleet || Wagons.shipBeside(g, p.side, p.hex) != null);   // BR08: onto a ship next to it   // BS07: into Megiddo as the unit's whole move, from a hex next to the walls
    int max = allowance(g, p), enemyBase = g.board.baselineRow(x.own ? p.side : p.side.other());   // 421: off their own side
    Map<Hex, Integer> d = new HashMap<>(destinations(g, p)); d.put(p.hex, 0);
    for (Map.Entry<Hex, Integer> e : d.entrySet()) {
      Hex h = e.getKey();
      if (e.getValue() >= max || (e.getValue() > 0 && stops(g, p, h)) || g.leaderAt(h) != null && !h.equals(p.hex) && !p.isLeader()) continue;
      if (!x.ships.isEmpty()) { if (shipBeside(g, x, h) != null) return true; continue; }   // TT06: onto a ship beside the hex
      if (!x.hexes.isEmpty()) { if (x.hexes.contains(h)) return true; continue; }   // 311: from the hexes named
      if (h.r != enemyBase) continue;
      for (Flank f : g.board.flanks(h, p.side)) if (x.flanks.contains(f)) return true;
    }
    return false;
  }
  /** X57/X66 left=: the strictest limit on the units left on the battlefield for this exit (the unit's own as mounted,
   *  and the named leader's, alone or with the unit), or -1 for none. */
  static int exitLimit(Game g, Scenario.Exit x, Piece p) {
    int lim = -1;
    Piece led = p.isLeader() ? p : g.attachedLeader(p);
    if (!p.isLeader() && p.kind.mounted() && x.left.containsKey("MOUNTED")) lim = x.left.get("MOUNTED");
    if (led != null && led.name != null && x.left.containsKey(led.name)) { int n = x.left.get(led.name); lim = lim < 0 ? n : Math.min(lim, n); }
    return lim;
  }
  /** How many more units must leave this turn for p's exit to keep within its limit (0: none). Optimistic: counts the
   *  other units that could still exit this turn (if not, they are not enough and the exit is barred). */
  static int exitShort(Game g, Scenario.Exit x, Piece p, boolean optimistic) {
    int lim = exitLimit(g, x, p);
    if (lim < 0) return 0;
    int stay = g.units(p.side).size() - (p.isLeader() ? 0 : 1);
    if (stay <= lim) return 0;
    if (!optimistic) return stay - lim;
    return stay - lim > exitHelpers(g, x, p, lim).size() ? stay - lim : 0;
  }
  /** Other units that may exit this turn without breaking a limit tighter than lim. */
  static List<Piece> exitHelpers(Game g, Scenario.Exit x, Piece p, int lim) {
    List<Piece> l = new ArrayList<>();
    for (Piece u : g.units(p != null ? p.side : x.side)) {
      if (u == p || exitRule(g, u) != x) continue;
      int ul = exitLimit(g, x, u);
      if (ul >= 0 && ul < lim) continue;
      Map<String, Integer> keep = new LinkedHashMap<>(x.left); x.left.clear();
      try { if (canExit(g, u)) l.add(u); } finally { x.left.putAll(keep); }
    }
    return l;
  }
  /** After a limited exit that relied on other units leaving: the player picks them, and they exit now. */
  static final class ExitMore implements Game.Proc {
    final int lim; final Scenario.Exit x;
    ExitMore(Scenario.Exit x, int lim) { this.x = x; this.lim = lim; }
    List<Piece> opts(Game g) { return g.units(g.active).size() > lim ? exitHelpers(g, x, null, lim) : new ArrayList<>(); }
    @Override public Decision run(Game g) {
      List<Piece> o = opts(g);
      if (o.isEmpty()) return null;
      Decision d = g.dec(Decision.Kind.SELECT_PIECE, g.active, "prompt.exitMore", g.units(g.active).size() - lim);
      for (Piece u : o) d.pieces.add(u.id);
      d.options.add("PICK_LIST");
      return d;
    }
    @Override public boolean accept(Game g, Action a) {
      if (a.type != Action.Type.SELECT_PIECE) return false;
      Piece u = g.piece(a.intArg(0));
      if (u == null || !opts(g).contains(u)) return false;
      Map<String, Integer> keep = new LinkedHashMap<>(x.left); x.left.clear();
      try { exit(g, u); } finally { x.left.putAll(keep); }
      return true;
    }
  }
  /** TT06: a ship not yet taken next to hex h. */
  static Hex shipBeside(Game g, Scenario.Exit x, Hex h) { for (Hex s : x.ships) if (g.board.adjacent(s, h) && !g.scored.contains("shipGone:" + s)) return s; return null; }
  static void exit(Game g, Piece p) {
    if (p.wagon) { Wagons.exit(g, p); return; }
    g.need(p.side == g.active && canExit(g, p), "err.cannotExit", Msg.p(p));
    Scenario.Exit x = exitRule(g, p);
    int more = x.left.isEmpty() ? 0 : exitShort(g, x, p, false), lim = x.left.isEmpty() ? -1 : exitLimit(g, x, p);
    Piece led = g.attachedLeader(p);
    p.moveDone = true;
    if (!x.ships.isEmpty()) { Hex sh = null; Map<Hex, Integer> d = new HashMap<>(destinations(g, p)); d.put(p.hex, 0); for (Hex h : d.keySet()) if (d.get(h) < allowance(g, p) && shipBeside(g, x, h) != null) { sh = shipBeside(g, x, h); break; } if (sh != null) { g.scored.add("shipGone:" + sh); g.log("log.boardsShip", Msg.p(p), sh); } }
    if (x.fleet) { Piece sh = Wagons.shipBeside(g, p.side, p.hex); if (sh != null) { g.log("log.boardsShip", Msg.p(p), sh.hex); g.log("log.shipSails", Msg.p(sh)); sh.gone = true; sh.hex = null; } }   // BR08: each ship takes one unit, then sails off
    g.log(x.evac ? "log.evacuates" : "log.exits", Msg.p(p));
    Hex was = p.hex;
    p.gone = true; p.hex = null;
    if (led != null) { led.hex = null; led.gone = true; g.log("log.exits", Msg.p(led)); }
    if (led != null && x.leader != null && (x.leader.equals("*") || x.leader.replace('_', ' ').equals(led.name)) && g.phase != Phase.OVER) g.gainBanner(p.side, Msg.of("banner.exit", Msg.p(led)));
    if (!p.isLeader()) for (Piece q : XRules.leadersAt(g, was)) if (q.side == p.side) {   // X45: a second leader with the unit leaves too
      q.hex = null; q.gone = true; g.log("log.exits", Msg.p(q));
      if (x.leader != null && (x.leader.equals("*") || x.leader.replace('_', ' ').equals(q.name)) && g.phase != Phase.OVER) g.gainBanner(p.side, Msg.of("banner.exit", Msg.p(q)));
    }
    boolean payExit = true;
    if (x.per > 1 && !p.isLeader()) { int k = 1; while (!g.scored.add("exitPer:" + p.side + ":" + k)) k++; payExit = k % x.per == 0; }   // X45: a banner for every second unit   // TT06: Histiaeus counts a banner by himself
    for (int i = 0; i < x.banners && payExit && g.phase != Phase.OVER && g.exitBanners(p.side) < x.max; i++) g.gainBanner(p.side, Msg.of("banner.exit", Msg.p(p)));   // BS02: at most max= banners this way
    g.scored.add("exited:" + p.id); if (led != null) g.scored.add("exited:" + led.id);
    XRules.exitWin(g, p.side, led != null ? 2 : 1);
    XRules.missionWin(g, p.side);   // X72: the last Roman off the map
    if (more > 0 && g.phase != Phase.OVER) g.push(new ExitMore(x, lim));   // X57/X66: the units it relied on leave too
    if (x.refuge && g.units(p.side).isEmpty() && g.reserves(p.side).stream().allMatch(Piece::isLeader) && g.phase != Phase.OVER) { g.winner = p.side.other(); g.phase = Phase.OVER; g.endReason = "sudden-death"; g.log("log.lastRefuge", Msg.p(p), g.winner); }   // BS07: the last Canaanite unit into Megiddo
  }

  /** Reserve entry hexes: empty hexes of the enemy baseline (or the reserve's own, or around a forest), in the section the
   *  card names (any for Leadership Any Section, unless the reserve names its sections). */
  static List<Hex> entryHexes(Game g, Piece p) { return entryHexes(g, p, true); }
  /** fit: an "each" reserve unit only where the card can still order it (X36/X37). */
  static List<Hex> entryHexes(Game g, Piece p, boolean fit) {
    List<Hex> l = new ArrayList<>();
    Scenario.Reserve rv = p.reserve == null ? null : g.scenario.reserve(p.reserve);
    int row = g.board.baselineRow(rv != null && rv.own ? p.side : p.side.other());
    Card pc = g.cardOf(p);
    Flank f = pc == null ? null : pc.inspiredFlank();
    for (Hex h : g.board.allHexes()) {
      if (g.unitAt(h) != null || !enterable(g, p, h)) continue;
      if (rv != null && !rv.hexes.isEmpty()) { if (!rv.hexes.contains(h)) continue; }   // 308: the hexes named (G1-G5)
      else if (rv != null && rv.forest) { if (!forestOrBeside(g, h)) continue; }
      else if (rv != null && rv.deep > 1 ? Math.abs(h.r - row) >= rv.deep : h.r != row) continue;   // AC03: deep=2, the baseline or the row in front
      Piece ld = g.leaderAt(h); if (ld != null && (ld.side != p.side || p.isLeader())) continue;
      if (rv != null && rv.safe && rv.anySec && g.adjacentEnemyUnit(h, p.side)) continue;   // X72: not next to a Roman unit
      if (f != null && (rv == null || rv.hexes.isEmpty()) && !g.inFlank(f, h, p.side)) continue;   // named entry hexes: any Leadership card
      Set<Flank> rs = rv == null ? null : rv.sections;
      if (rv != null && rv.rolled && g.epic != null && g.epic.current(g) != null) rs = g.epic.current(g).secs;   // C3i19: the flank chosen with the play
      if (rs != null && !rs.isEmpty()) { boolean in = false; for (Flank x : g.board.flanks(h, p.side)) if (rs.contains(x)) in = true; if (!in) continue; }
      if (fit && rv != null && rv.each && p.ordered && !Orders.entryFits(g, p, h)) continue;
      l.add(h);
    }
    return l;
  }
  private static boolean forestOrBeside(Game g, Hex h) {
    if (g.board.terrain(h) == Terrain.FOREST) return true;
    for (Hex n : g.board.neighbours(h)) if (g.board.terrain(n) == Terrain.FOREST) return true;
    return false;
  }

  static void move(Game g, Piece p, Hex to) {
    if (p.wagon) { Wagons.move(g, p, to); return; }
    g.need(p.side == g.active && canMove(g, p), "err.cannotMove", Msg.p(p));
    Map<Hex, Integer> d = destinations(g, p);
    g.need(d.containsKey(to), "err.badDestination", Msg.p(p), to);
    int n = d.get(to);
    Hex from = p.hex;
    List<Hex> way = route(g, p, to);   // the legal way it went, for the board's animation
    g.routes.remove(p.id); if (way != null) g.routes.put(p.id, way);
    boolean second = g.phase == Phase.MOVE2;
    if (second) p.secondMoveDone = true; else p.moveDone = true;
    if (p.isLeader()) { moveLeader(g, p, to, n); return; }
    Piece led = g.attachedLeader(p);
    XRules.tokenReplaced(g, p, to);   // RL01: the token defenders give way
    Piece partner = from == null ? null : g.unitAt(to);   // X19: the Relief/Cohort Maneuver: the two units change places
    if (partner != null && (partner == p || partner.side != p.side || partner.emplaced || p.emplaced)) partner = null;
    Piece partnerLed = partner == null ? null : g.attachedLeader(partner);
    p.hex = to; p.moved += n;
    if (!second) p.firstMove = n;
    if (partner != null) {
      partner.hex = from; partner.moved = 1; partner.ordered = true; partner.moveDone = true; partner.orderCard = p.orderCard;
      if (partnerLed != null) { partnerLed.hex = from; partnerLed.moveDone = true; }
      g.log("log.relief", Msg.p(p), Msg.p(partner));
    }
    if (led != null) { led.hex = to; led.moveDone = true; led.detached = false; g.routes.remove(led.id); if (way != null) g.routes.put(led.id, way); }
    XRules.pairFollow(g, p, from, to, led, null);   // X45: a second leader goes too
    if (from == null) g.log("log.enters", Msg.p(p), to); else g.log("log.moves", Msg.p(p), from, to);
    if (from == null) XRules.recycleCame(g, p);   // X72: the limits on returned units
    if (from != null) XRules.refugeLeft(g, p);   // X72: relieved, off the refuge hill
    if (from == null && !p.isLeader() && p.reserve != null && g.scenario.reserve(p.reserve) != null && g.scenario.reserve(p.reserve).queue && led == null && g.leaderAt(to) == null)   // ML02: the group's leader comes in with its first unit
      for (Piece l : g.pieces) if (l.isLeader() && !l.gone && l.hex == null && p.reserve.equals(l.reserve)) { l.hex = to; l.moveDone = true; g.log("log.enters", Msg.p(l), to); break; }
    g.reveal(p); g.discover(p, from, to, n);   // AC01, BR01, TT01: hidden units
    tearRampart(g, p, to);
    XRules.hedgehogEntered(g, p, to);   // JB17: a Caesarean unit clears the hedgehog
    XRules.worksTaken(g, p, to);   // JB21: works taken by occupation
    XRules.leaderDespair(g, p, to);   // JB21: Cassius alone sees the enemy close
    XRules.palisadeAdvance(g, p, from, to);   // X14: a Spartan phalanx tears down the palisade it moves out across
    g.entrenchLeft(p, from, to);   // TT49
    g.groveMove(p, from, to, n);   // TT12
    g.fortEntry(to);   // JD151
    XRules.balkMark(g, p, to, n);   // X19: a warrior's long move into contact
    // after the move: battle restrictions
    if (!second) {
      Kind k = p.kind;
      if (barsBattle(g, p, from, to, n)) p.noBattle = true;
      if (g.cardOf(p) == Card.RETIRE_REFORM && !g.oneUnit(p)) {   // Epic: no battle; the unit reforms (one lost block back)
        if (p.blocks < p.startBlocks) { p.blocks++; g.log("log.reformed", Msg.p(p), p.blocks); }
      }
      if (k == Kind.WR && n >= 2 && (!XRules.wrNoCharge(g, p) || (g.cardOf(p) == Card.DOUBLE_TIME && !g.oneUnit(p)))) p.mustBattle = true;   // X22: a warrior moving 2 without Double Time does not battle
    }
    Siege.moved(g, p, from, to, n);   // GC04: pushing a siege tower
    Piece lone = g.leaderAt(to);
    if (lone != null && lone != led) { g.log("log.leaderAttaches", Msg.p(lone), Msg.p(p)); }
    if (g.wetHex(to)) Combat.marshCheck(g, p, Msg.of("roll.marsh"));
    if (g.entrenched(to)) { p.secondMoveDone = true; Combat.mantraps(g, p); }   // BS04: stops for the turn; the mantraps
    capture(g, p);
    XRules.drown(g, p);   // X45: into the swollen river
    g.land(p);   // JB02: the Urban Cohorts ashore
    if (!p.gone) g.defectNear(g.attachedLeader(p));   // JD29: Craterus near the phalanx
  }

  /** Whether a first move of n hexes from {@code from} to {@code to} bars the unit from battling this turn (the rules
   *  {@link #move} applies; also read, nothing changed, for the Movement signs). */
  static boolean barsBattle(Game g, Piece p, Hex from, Hex to, int n) {
    Kind k = p.kind;
    if (from == null && p.reserve != null && g.scenario.reserve(p.reserve) != null && g.scenario.reserve(p.reserve).quiet) return true;   // X72: a returned unit does nothing more this turn
    if (n > battleAllowance(g, p)) return true;
    if (n == 1 && XRules.hedged(g, from, to)) return true;   // X29: through a hedge, no battle this turn (going round it is 2 hexes or more)
    if ((k == Kind.AX || XRules.movesAsAux(g, p)) && n >= 2 && !g.releasedNow(p) && !((g.cardOf(p) == Card.DOUBLE_TIME || g.cardOf(p) == Card.PART_RANKS) && !g.oneUnit(p))) return true;
    if (g.cardOf(p) == Card.RETIRE_REFORM && !g.oneUnit(p)) return true;   // Epic: no battle; the unit reforms
    if (k.warMachine() && !g.tower(p) && !g.engine(p)) return true;   // TT28: a tower fires after moving; BS09 a siege engine too
    if (Siege.pushes(g, p, from, to, n)) return true;   // GC04 3.9: pushing a siege tower, no battle
    if (XRules.turned(g, p, from, to, n)) { if (XRules.ditchBeside(g, to)) { p.ditchOnly = true; return false; } return true; }   // X21: a phalanx may always battle into a ditch after moving   // X series: a phalanx battles after moving only straight ahead   // GC04 3.9: pushing a siege tower, no battle
    Terrain t = g.board.terrain(to);
    if (n >= 1 && g.teeth(from, to)) return true;   // JB05: through the teeth, no battle
    if (t == Terrain.FOREST && !k.forestFighter() && !g.option("FOREST_FIGHT:" + p.side)) return true;   // JB05: the Germans fight on in their forest
    if (XRules.wet(g, to)) return true;   // X10: halts in the wetlands, no battle
    if (t == Terrain.BROKEN && (g.option("TRENCH") || g.option("BADLANDS")) && n > 0) return true;   // X40: nor one entering the badlands   // BR07: a unit entering a trench may not battle this turn
    if (t == Terrain.BROKEN && k.mounted() && !g.option("DITCH")) return true;
    if (g.option("STEEP_HILLS") && t == Terrain.HILL && from != null && g.board.terrain(from) != Terrain.HILL) return true;   // 223: climbed: no battle
    if (n >= 1 && from != null && !from.equals(to) && XRules.hillStop(g, p, to)) return true;   // JB19: entered a hill, no battle
    return false;
  }
  /** Movement signs (core standards, MoveSigns): {stop, noBattle} for moving {@code p} to {@code to}, one of its
   *  destinations: the terrain stops its movement there; it could not battle after moving there. Nothing changed. */
  static boolean[] signs(Game g, Piece p, Hex to, int n) {
    if (p.wagon) return new boolean[] { n > 0 && Wagons.stops(g, to), false };   // a wagon never battles
    Hex from = p.hex;
    boolean stop = n > 0 && (stops(g, p, to) || g.climbWall(to) || g.breach(to) || Siege.towerStep(g, from, to)
        || g.option("STEEP_HILLS") && g.board.terrain(to) == Terrain.HILL && from != null && g.board.terrain(from) != Terrain.HILL);
    boolean bar = p.noBattle;
    if (!p.isLeader() && !bar && g.phase != Phase.MOVE2 && n > 0) {   // read as the move reads it: from where it arrives (a leader there now leads it)
      Piece led = g.attachedLeader(p); Hex lh = led == null ? null : led.hex;
      try { p.hex = to; if (led != null) led.hex = to; bar = barsBattle(g, p, from, to, n); }
      finally { p.hex = from; if (led != null) led.hex = lh; }
    }
    return new boolean[] { stop, !p.isLeader() && bar };
  }

  /** Scenario captures: a unit that stops on (or advances onto) an objective tile gains banners, once per hex. */
  static void capture(Game g, Piece p) {
    if (p.gone || p.isLeader() || p.hex == null) return;
    Siege.city(g, p);   // GC04: into the city
    XRules.worksTaken(g, p);   // X68: dug works taken
    XRules.hold(g, p);   // X64: the bridges held
    XRules.seize(g, p);   // X07: the hills at each end
    g.objective(p);   // JB11: the objectives of Olympia
    XRules.occupyWin(g, p);   // X72: five Romans in the stronghold
    g.control(p);   // JB03: the Othonian camp
    g.desertNear(p);   // MM02: the Ionians
    g.gateTrap(p);   // TT30: the open gate taken
    XRules.campTake(g, p); XRules.reach(g, p);   // X20: a Roman camp taken; the relief army at the walls
    if (g.phase == Game.Phase.OVER) return;
    for (Scenario.Capture c : g.scenario.captures) {
      if (c.side != p.side || (c.at != null && !c.at.contains(p.hex)) || (c.rampart ? !g.board.hasRamparts(p.hex) || XRules.rampartSide(g, p.hex) == p.side : g.board.terrain(p.hex) != c.terrain) || !g.scored.add("capture:" + p.hex)) continue;   // X26: never one's own rampart
      Hex h = p.hex;
      g.log("log.captures", Msg.p(p), h);
      g.scored.add("captured:" + p.side);   // BR05: VICTORY_CAPTURE
      if (c.clear && c.rampart) { g.board.removeRamparts(h); g.log("log.rampartRemoved", Msg.p(p), h); }   // X11: the rampart tile is removed
      else if (c.clear) { g.board.setTerrain(h, Terrain.CLEAR); g.log("log.campRemoved", Msg.p(p), h); }   // X03: the camp tile is removed
      if (c.hill) { g.board.setTerrain(h, Terrain.HILL); g.log("log.campHill", h); }   // X14: the camp tile flips to a hill
      int taken = 1; while (!g.scored.add("captured:" + g.scenario.captures.indexOf(c) + ":" + taken)) taken++;
      boolean pay = !(c.second && taken != 2) && !(c.nth > 0 && taken != c.nth);
      if (c.every > 0) { int m = 1; while (!g.scored.add("capFrom:" + c.side + ":" + c.terrain + ":" + c.rampart + ":" + m)) m++; if (m % c.every != 0) pay = false; }   // X73: a banner for every second rampart
      if (c.from > 0) { int m = 1; while (!g.scored.add("capFrom:" + c.side + ":" + c.terrain + ":" + c.rampart + ":" + m)) m++; if (m < c.from) pay = false; }   // X64: a banner for each rampart after the first   // X14: the banner comes with the second camp hex; X29: with the n-th
      if (!pay && !c.loot) continue;
      if (pay) for (int i = 0; i < c.banners && g.phase != Game.Phase.OVER; i++) g.gainBanner(p.side, Msg.of("banner.capture", h));
      if (pay && c.card && g.scored.add("capturecard:" + p.side)) { g.commandGained.merge(p.side, 1, Integer::sum); g.hands.get(p.side).add(g.drawCard(p.side)); g.log("log.bannerCards", p.side, 1); }   // X04: the first camp taken: a card and a bigger hand
      if (pay && c.discard && g.phase != Game.Phase.OVER) XRules.discard(g, p.side.other());   // X18: the Greek camp lost
      if (c.loot && g.phase != Game.Phase.OVER && !p.gone) { g.log("log.loot", Msg.p(p)); g.removeBlocks(p, 1, null); }   // X03: men split off to loot
      if (p.gone || g.phase == Game.Phase.OVER) return;
    }
  }

  private static void moveLeader(Game g, Piece l, Hex to, int n) {
    Hex from = l.hex;
    l.hex = to; l.moved += n;
    if (from == null) g.log("log.enters", Msg.p(l), to); else g.log("log.moves", Msg.p(l), from, to);
    g.reveal(l);
    Piece u = g.unitAt(to);
    if (u != null) {
      g.log("log.leaderAttaches", Msg.p(l), Msg.p(u));
      if (!u.moveDone) { u.moveDone = true; u.leaderJoined = true; }
      else u.leaderJoined = true;
    }
    if (g.wetHex(to) && u == null) Combat.marshCheck(g, l, Msg.of("roll.marsh"));
    if (g.entrenched(to) && u == null) { l.secondMoveDone = true; Combat.mantraps(g, l); }
    XRules.pairMove(g, l, from, to, n);   // X45: the Barca sons together
    if (u == null) XRules.drown(g, l);   // X45: into the swollen river
    if (!l.gone) g.defectNear(l);   // JD29
  }
}
