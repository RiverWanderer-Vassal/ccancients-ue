// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;

import ccaue.engine.*;
import ccaue.engine.Board.Hex;
import java.util.*;

/**
 * Movement trails are traced hex by hex (from CCN vassal-module-issues #206, Mark 29 Dec 2026: "You are not tracing the
 * movement trail hex by hex"; core standard "Moves along a legal route"). Plays random games and, after every step, for
 * every piece that has moved this turn, checks the "came from" trail the board draws (BoardCanvas.trailHexes) runs from
 * where the piece started the turn to where it is through adjacent hexes only, and follows the recorded route of a move
 * that ends where the piece is. Before the fix every trail was one straight line from start to end.
 *   java -cp "build/mod:$V/*:out" ccaue.ui.TrailRouteCheck [codes, default 001,002,003,005,010] [seeds, default 3]
 */
public final class TrailRouteCheck {
  public static void main(String[] a) throws Exception {
    String[] codes = (a.length > 0 ? a[0] : "001,002,003,005,010").split(",");
    int seeds = a.length > 1 ? Integer.parseInt(a[1]) : 3, checked = 0, longer = 0, bad = 0;
    for (String code : codes) for (int seed = 0; seed < seeds && Scenarios.text(code) != null; seed++) {
      Game g = new Game(Scenario.parse(Scenarios.text(code)), new Random(seed)); g.start();
      RandomPlayer rp = new RandomPlayer(new Random(seed + 11));
      Map<Integer, Hex> start = new HashMap<>(); int turn = -1;
      for (int k = 0; k < 1500 && g.phase() != Game.Phase.OVER; k++) {
        if (g.turn() != turn) { turn = g.turn(); start.clear(); for (Piece p : g.pieces()) if (!p.gone && p.hex != null) start.put(p.id, p.hex); }
        try { g.apply(rp.choose(g)); } catch (ccue.engine.GameError e) { continue; }
        if (g.turn() != turn) continue;   // the turn ended with this step: the next one starts afresh
        for (Piece p : g.pieces()) {
          Hex from = start.get(p.id);
          if (p.gone || p.hex == null || from == null || from.equals(p.hex)) continue;
          List<Hex> way = BoardCanvas.trailHexes(g, p, from, p.hex);
          String why = null;
          if (!way.get(0).equals(from) || !way.get(way.size() - 1).equals(p.hex)) why = "does not run from its start to where it is";
          for (int i = 1; why == null && i < way.size(); i++) if (!way.get(i).equals(way.get(i - 1)) && !g.board.adjacent(way.get(i - 1), way.get(i))) why = "jumps " + way.get(i - 1) + " to " + way.get(i);
          List<Hex> took = g.routes.get(p.id);
          if (why == null && took != null && took.size() > 1 && took.get(0).equals(from) && took.get(took.size() - 1).equals(p.hex) && !way.equals(took)) why = "leaves the route it took " + took;
          checked++;
          if (way.size() - 1 > Board.distance(from, p.hex)) longer++;
          if (why != null) { bad++; System.out.println("BAD " + code + " seed " + seed + " step " + g.historySize() + ": " + p + " trail " + way + " " + why); }
        }
      }
    }
    System.out.println("trails checked: " + checked + ", longer than the straight line: " + longer + ", bad: " + bad);
    System.out.println(bad == 0 && longer > 0 ? "ALL OK" : "FAILED");
    if (bad > 0 || longer == 0) System.exit(1);
  }
}
