// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.engine;
import ccue.engine.Msg;
import ccue.engine.Side;

import ccaue.engine.Board.*;
import ccaue.engine.Game.Phase;
import ccaue.engine.Types.*;
import java.util.*;

/**
 * Siege rules (scenario line {@code siege:}, GC04 The Siege of Jerusalem, Giancarlo Ceccoli): a city wall of scalable
 * hexes, the besieger's siege towers and rams, the defenders' hot oil, breaches and the testudo. Game-only. Every method
 * does nothing without a siege. Rulings where the translated rules are unclear are written in the scenario ("UE:").
 */
final class Siege {
  private Siege() {}

  static Side side(Game g) { return g.scenario.siegeSide; }
  static boolean on(Game g) { return g.scenario.siegeSide != null; }

  /** The wall's row (the scalable hexes, breached or not, make one row). */
  private static int wallRow(Game g) { for (Hex h : g.scenario.scalable) return h.r; return -1; }
  /** On the besieger's side of the wall (not on the wall line itself). */
  static boolean outside(Game g, Hex h) {
    if (!on(g) || h == null || g.scenario.scalable.contains(h)) return false;
    return (h.r - wallRow(g)) * side(g).homeStep() > 0;
  }
  /** An intact wall between two adjacent hexes, with no siege tower against it (6.3, 6.4): no moving, retreating,
   *  advancing or Close Combat across. A tower lets units on and off the wall (5.1, 3.8). */
  static boolean across(Game g, Hex a, Hex b) {
    if (!on(g) || a == null || b == null) return false;
    return (g.wall(a) && outside(g, b) && !g.tower(b)) || (g.wall(b) && outside(g, a) && !g.tower(a));
  }
  /** Moving between a wall hex and a siege tower ends the move (UE: the tower's bridge is the whole step). */
  static boolean towerStep(Game g, Hex a, Hex b) {
    return on(g) && a != null && b != null && ((g.wall(a) && g.tower(b)) || (g.wall(b) && g.tower(a)));
  }
  /** A ram: the besieger's war machine. */
  static boolean ram(Game g, Piece p) { return on(g) && !p.isLeader() && p.side == side(g) && p.kind.warMachine(); }

  // ------------------------------------------------------------------ movement

  /** 1.1: the testudo is formed or broken by an ordered heavy, medium or auxilia unit before it moves. */
  static boolean canTestudo(Game g, Piece p) {
    if (!on(g) || !g.scenario.siegeTestudo || p.isLeader() || p.side != side(g) || p.gone || p.hex == null) return false;
    if (p.kind != Kind.HI && p.kind != Kind.MI && p.kind != Kind.AX) return false;
    return g.phase == Phase.MOVE && p.side == g.active && p.ordered && !p.moveDone && p.moved == 0 && !p.testudoSet && !p.leaderJoined;
  }
  static void testudo(Game g, Piece p) {
    g.need(canTestudo(g, p), "err.cannotMove", Msg.p(p));
    p.testudo = !p.testudo; p.testudoSet = true;
    g.log(p.testudo ? "log.testudoFormed" : "log.testudoBroken", Msg.p(p));
  }

  /** After a move of n hexes: a unit that leaves a siege tower's hex by one hex pushes the tower with it (3.3) and may
   *  not battle (3.9); not in testudo (3.5), and only onto clear ground with no tower. */
  static boolean pushes(Game g, Piece p, Hex from, Hex to, int n) {
    if (!on(g) || from == null || p.isLeader() || p.side != side(g) || n != 1 || p.testudo || g.phase == Phase.MOVE2) return false;
    return g.tower(from) && !g.wall(to) && !g.tower(to) && !g.breach(to) && g.board.terrain(to) == Terrain.CLEAR;
  }
  static void moved(Game g, Piece p, Hex from, Hex to, int n) {
    if (!pushes(g, p, from, to, n)) return;
    g.towers.set(g.towers.indexOf(from), to); p.noBattle = true;
    g.log("log.towerPushed", Msg.p(p), from, to);
  }

  /** The besieger's unit in the city wins at once (victory conditions: "at least one unit in the city"). */
  static void city(Game g, Piece p) {
    if (!on(g) || p.gone || p.isLeader() || p.hex == null || p.side != side(g) || g.phase == Phase.OVER) return;
    if (!g.scenario.siegeCity.contains(p.hex)) return;
    g.winner = p.side; g.phase = Phase.OVER; g.endReason = "objective";
    g.log("log.cityTaken", Msg.p(p), g.winner);
  }

  // ------------------------------------------------------------------ battle

  /** May this unit fire at an adjacent enemy across the wall (6.4: only ranged attacks over an intact wall)? */
  static boolean rangedAcross(Game g, Piece p, Piece e) { return across(g, p.hex, e.hex); }
  /** An enemy unit next to h that is not across the wall (a unit next to one only across it may still fire, 6.4). */
  static boolean adjacentFoe(Game g, Hex h, Side s) {
    if (!on(g)) return g.adjacentEnemyUnit(h, s);
    for (Hex n : g.board.neighbours(h)) { Piece u = g.unitAt(n); if (u != null && u.side != s && !across(g, h, n)) return true; }
    return false;
  }
  /** 6.10: the rams always see the wall. */
  static boolean freeSight(Game g, Piece p, Hex t) { return ram(g, p) && g.wall(t); }
  /** 6.4: defenders on the wall firing down at a unit below it hit on swords. */
  static boolean swordsDown(Game g, Piece a, Piece d) { return on(g) && a.side != side(g) && g.wall(a.hex) && Board.distance(a.hex, d.hex) == 1 && outside(g, d.hex); }
  /** 2.3: a unit with hot oil pours it on an adjacent unit below the wall (not one with a siege tower). */
  static boolean pourOil(Game g, Piece a, Piece d) { return on(g) && a.oil && !d.isLeader() && g.wall(a.hex) && Board.distance(a.hex, d.hex) == 1 && outside(g, d.hex) && !g.tower(d.hex); }
  /** Hits a target ignores in ranged combat: on the wall, unless fired on from a siege tower (6.1, 5.5); in testudo (1.3). */
  static int rangedHitIgnores(Game g, Piece a, Piece d, boolean oil) {
    if (!on(g) || d.isLeader()) return 0;
    int n = 0;
    if (g.wall(d.hex) && !g.tower(a.hex)) n++;
    if (d.testudo && !oil) n++;   // 2.5: not against hot oil
    return n;
  }
  /** Flags a target ignores in ranged combat besides Bolster Morale: in testudo (1.3); a unit pushing a tower, or a ram
   *  (3.4). The wall's own flag is in Bolster Morale. */
  static int rangedFlagIgnores(Game g, Piece d, boolean oil) {
    if (!on(g) || d.isLeader()) return 0;
    int n = 0;
    if (d.testudo && !oil) n++;
    if (d.side == side(g) && (g.tower(d.hex) || d.kind.warMachine())) n++;
    return n;
  }
  /** 5.5: firing from a siege tower, the wall gives its defenders nothing. */
  static boolean wallIgnored(Game g, Piece a, boolean close) { return on(g) && !close && g.tower(a.hex); }
  /** 5.2: the besieger attacking a defender in a siege tower rolls 1 die; a defender attacking a tower's unit at most 2. */
  static int towerCap(Game g, Piece a, Piece d) {
    if (!on(g) || d.isLeader() || !g.tower(d.hex)) return 99;
    return a.side == side(g) && d.side != side(g) ? 1 : a.side != side(g) && d.side == side(g) ? 2 : 99;
  }

  /** The wall hexes a ram may batter (4.1): next to it, intact. */
  static List<Hex> batterTargets(Game g, Piece p) {
    List<Hex> l = new ArrayList<>();
    if (!ram(g, p) || p.hex == null) return l;
    for (Hex n : g.board.neighbours(p.hex)) if (g.wall(n)) l.add(n);
    return l;
  }
  static boolean batters(Game g, Piece a, Hex t) { return ram(g, a) && g.wall(t) && g.board.adjacent(a.hex, t); }

  /** A ram batters the wall: 3 dice, each red square and helmet a damage (4.1, 6.7); at 4 the hex collapses (6.8). */
  static final class Batter implements Game.Proc {
    final int ram; final Hex wall; boolean done;
    Batter(Piece r, Hex w) { ram = r.id; wall = w; }
    @Override public Decision run(Game g) {
      if (done) return null;
      done = true;
      Piece r = g.piece(ram);
      r.battled = true;
      g.log("log.batters", Msg.p(r), wall);
      List<Face> f = g.rollDice(3);
      int dmg = 0; for (Face x : f) if (x == Face.HEAVY || x == Face.LEADER) dmg++;
      Piece u = g.unitAt(wall);
      Game.Roll roll = g.showRoll(r.side, Msg.of("roll.batter", Msg.p(r), wall), f, u == null ? -1 : u.id);
      roll.hitFaces = EnumSet.of(Face.HEAVY, Face.LEADER); roll.hits = dmg; roll.flags = -1;
      int total = g.wallDamage(wall) + dmg;
      roll.result = Msg.of("result.wallDamage", dmg, Math.min(total, 4));
      if (total < 4) { if (dmg > 0) g.wallDamage.put(wall, total); g.log("log.wallDamage", wall, dmg, total); return null; }
      g.wallDamage.remove(wall); g.breaches.add(wall);
      g.log("log.wallCollapses", wall);
      if (u != null && !u.gone) {   // 6.8: the unit on it takes 1 hit and 1 flag
        Piece led = g.attachedLeader(u);
        Combat.Seq seq = new Combat.Seq();
        int lost = g.removeBlocks(u, 1, null);
        if (g.phase == Phase.OVER) return null;
        if (!u.gone) g.push(new Combat.Retreat(seq, u.id, u.kind.retreat));
        if (led != null && lost > 0) Combat.leaderCheck(g, seq, led, u.gone);
      }
      return null;
    }
    @Override public boolean accept(Game g, Action a) { return false; }
  }
}
