// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;

import ccaue.engine.*;
import ccaue.engine.Board.*;
import ccaue.engine.Types.*;
import java.util.*;

/**
 * Retreats in one go (Mark, 19 Nov 2026: "highlight the hexes to which a valid retreat is allowed. do it in one go"):
 * for a unit that must choose its retreat, every hex it can end the retreat on, with the choices that take it there.
 * Worked out by the engine from its own retreat procedures (Game.retreatEnds), without changing the game. The steps are
 * still played one by one as ordinary actions, so saves, logs and replays are unchanged.
 */
final class RetreatPaths {
  private RetreatPaths() { }

  /** End hex -> the hexes to choose, in order (the first is one of the decision's hexes). Empty when not a retreat. */
  static Map<Hex, List<Hex>> of(Game g) {
    Decision d = g.decision();
    if (d == null || d.kind != Decision.Kind.RETREAT || d.subject <= 0 || d.hexes.isEmpty()) return new LinkedHashMap<>();
    try {
      Map<Hex, List<Hex>> m = g.retreatEnds();
      for (List<Hex> w : m.values()) if (w.isEmpty() || !d.hexes.contains(w.get(0))) return new LinkedHashMap<>();   // not as the engine asks: step by step
      return m;
    } catch (RuntimeException e) { return new LinkedHashMap<>(); }
  }
}
