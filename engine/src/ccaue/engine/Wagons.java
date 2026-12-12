// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.engine;
import ccue.engine.Msg;
import ccue.engine.Side;

import ccaue.engine.Board.*;
import ccaue.engine.Types.*;
import java.util.*;

/**
 * Baggage Wagons (Expansion 4, "New Unit Type", commandsandcolors.net; scenarios 401 Tigranocerta, 406 Anthony's Siege
 * Train). A wagon is neither a unit nor a leader: it is kept in Game.wagons, so every rule that looks at units and leaders
 * (targets, support, retreats, banners) leaves it alone, and only the rules here see it:
 * <ul>
 * <li>ordered as part of a Section card (one of the section's orders), an Order Mounted card or a Mounted Charge card (one
 *     of the Command orders); never by I Am Spartacus, nor as "1 unit of your choice"; no other card names it;</li>
 * <li>moves up to 2 hexes (3 on Mounted Charge) under the mounted units' terrain rules; never onto or through a hex with a
 *     unit or an unattached leader (or another wagon), and not at all while one is on its hex;</li>
 * <li>never battles; a unit on its hex rolls one die fewer whenever it battles; it blocks line of sight; it gives no support;</li>
 * <li>a unit or leader moving onto its hex stops there; no one may enter a Fortified Camp hex with a wagon on it;</li>
 * <li>at the start of a side's turn, before its card, a wagon of the other side on a hex that side's unit occupies, with no
 *     enemy unit next to that unit, is destroyed, for a Victory Banner that cannot be lost.</li>
 * </ul>
 * Not stated on the page and so ruled (22 Nov 2026): it does not pass through occupied hexes; units may retreat and advance
 * onto its hex; the destruction is automatic. 406: wagonexit: a banner for a wagon that moves off its side's flank edge.
 */
final class Wagons {
  private Wagons() {}

  /** May this card order wagons (the card as played: a Counter-Attack is the card it copies)? */
  static boolean cardOrders(Game g, Card c) { return cardOrders(g, c, null); }
  static boolean cardOrders(Game g, Card c, Piece w) {
    if (g.oneUnitChoice) return false;
    if (w != null && w.ship) return c.section();   // BR08: a ship only by a Section card
    return c.section() || c == Card.ORDER_MOUNTED || c == Card.MOUNTED_CHARGE;
  }
  static boolean blocked(Game g, Hex h) { return g.unitAt(h) != null || (g.leaderAt(h) != null && g.unitAt(h) == null) || g.wagonAt(h) != null; }
  static boolean canMove(Game g, Piece w) {
    if (w.gone || w.hex == null || !w.ordered || w.moveDone || w.side != g.active || g.phase != Game.Phase.MOVE) return false;
    return g.unitAt(w.hex) == null && g.leaderAt(w.hex) == null;   // not while a unit or an unattached leader is on its hex
  }
  static int allowance(Game g, Piece w) { return !w.ship && g.cardOf(w) == Card.MOUNTED_CHARGE ? 3 : 2; }
  /** Mounted terrain rules for the wagon's movement: what a mounted unit may not enter, and where it must stop. */
  static boolean enterable(Game g, Hex h) {
    if (!g.board.onBoard(h) || g.board.impassable(h) || g.scenario.noMounted.contains(h)) return false;
    if (g.wall(h) || g.building(h)) return false;   // no horse onto scalable walls or buildings
    return !blocked(g, h);
  }
  /** BR08: a ship sails only on sea hexes (never onto the seacoast), never onto another ship. */
  static boolean sea(Game g, Hex h) { return g.board.onBoard(h) && g.board.terrain(h) == Terrain.WATER && g.wagonAt(h) == null; }
  /** BR08: one of the side's ships next to hex h, or null. */
  static Piece shipBeside(Game g, Side s, Hex h) { for (Piece w : g.wagons) if (w.ship && !w.gone && w.side == s && w.hex != null && g.board.adjacent(w.hex, h)) return w; return null; }
  static boolean stops(Game g, Hex h) {
    Terrain t = g.board.terrain(h);
    return t == Terrain.FOREST || t == Terrain.MARSH || t == Terrain.FORDABLE_RIVER || t == Terrain.BROKEN || (t == Terrain.LAAGER && g.laagerSide() != null) || g.building(h);
  }
  static Map<Hex, Integer> destinations(Game g, Piece w) {
    Map<Hex, Integer> out = new LinkedHashMap<>();
    if (!canMove(g, w)) return out;
    int max = allowance(g, w);
    Map<Hex, Integer> dist = new HashMap<>(); Deque<Hex> q = new ArrayDeque<>(); dist.put(w.hex, 0); q.add(w.hex);
    while (!q.isEmpty()) {
      Hex h = q.poll(); int d = dist.get(h);
      if (d >= max || (d > 0 && !w.ship && stops(g, h))) continue;
      for (Hex n : g.board.neighbours(h)) {
        if (dist.containsKey(n) || !(w.ship ? sea(g, n) : enterable(g, n))) continue;
        dist.put(n, d + 1); out.put(n, d + 1); q.add(n);
      }
    }
    return out;
  }
  /** 406: the scenario's flank exit for this wagon, if any. */
  static Scenario.WagonExit exitRule(Game g, Piece w) { for (Scenario.WagonExit x : g.scenario.wagonExits) if (x.side == w.side) return x; return null; }
  /** A hex on the battlefield's edge on that side's flank (its right flank: the right-hand edge as that side looks at the enemy). */
  static boolean flankEdge(Game g, Hex h, Side s, Flank f) {
    boolean screenRight = (f == Flank.RIGHT) == (s == Side.BOTTOM);
    Hex out = Board.hex(h.c + (screenRight ? 1 : -1), h.r);
    return !g.board.onBoard(out);
  }
  static boolean canExit(Game g, Piece w) {
    Scenario.WagonExit x = exitRule(g, w);
    if (x == null || !canMove(g, w)) return false;
    int max = allowance(g, w);
    Map<Hex, Integer> d = new HashMap<>(destinations(g, w)); d.put(w.hex, 0);
    for (Map.Entry<Hex, Integer> e : d.entrySet()) {
      Hex h = e.getKey();
      if (e.getValue() >= max || (e.getValue() > 0 && stops(g, h))) continue;
      if (flankEdge(g, h, w.side, x.flank)) return true;
    }
    return false;
  }
  static void exit(Game g, Piece w) {
    g.need(w.side == g.active && canExit(g, w), "err.cannotExit", Msg.p(w));
    Scenario.WagonExit x = exitRule(g, w);
    w.moveDone = true;
    g.log("log.wagonExits", Msg.p(w), w.hex);
    w.gone = true; w.hex = null;
    for (int i = 0; i < x.banners && g.phase != Game.Phase.OVER; i++) g.gainBanner(w.side, Msg.of("banner.wagonExit"));
  }
  static void move(Game g, Piece w, Hex to) {
    g.need(w.side == g.active && canMove(g, w), "err.cannotMove", Msg.p(w));
    Integer n = destinations(g, w).get(to);
    g.need(n != null, "err.badDestination", Msg.p(w), to);
    Hex from = w.hex;
    w.hex = to; w.moved = n; w.moveDone = true;
    g.log("log.moves", Msg.p(w), from, to);
  }
  /** Start of a turn: the active side destroys the enemy wagons its units stand on, unless an enemy unit is next to them. */
  static void raids(Game g) {
    if (g.phase == Game.Phase.OVER) return;
    for (Piece w : g.wagons) {
      if (w.gone || w.hex == null || w.side == g.active || w.ship) continue;
      Piece u = g.unitAt(w.hex);
      if (u == null || u.side != g.active) continue;
      boolean enemyNear = false;
      for (Hex n : g.board.neighbours(w.hex)) { Piece e = g.unitAt(n); if (e != null && e.side != g.active) enemyNear = true; }
      if (enemyNear) continue;
      g.log("log.wagonDestroyed", Msg.p(u), w.hex);
      w.gone = true; w.hex = null;
      if (g.phase != Game.Phase.OVER) g.gainBanner(g.active, Msg.of("banner.wagon"));
      XRules.wagonWin(g);   // MM19: the Ten Thousand's baggage taken
    }
  }
}
