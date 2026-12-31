// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;

import ccaue.engine.*;
import ccaue.engine.Board.Hex;
import ccaue.engine.Board.Terrain;

/**
 * Terrain a scenario's special rule changes, named as the rule does (core standard "Terrain a special rule changes is
 * described by that rule", v0.210.1; Mark, 31 Dec 2026), through core {@link ccue.ui.TerrainByRule}. The engine's
 * {@link TerrainRule} says what a rule makes of a hex; plain swaps are drawn as the tile they play as. 212 Bruttium's
 * ditch: "Ditch", "Plays as Broken Ground, changed in this battle"; impassable hills: "Hill", "In this battle", then the
 * line saying how. The pieces list keeps the tiles' own names (the standard).
 */
public final class TerrainNames {
  private TerrainNames() { }

  /** The words for one hex. */
  public static ccue.ui.TerrainByRule.Shown of(Game g, Hex h) {
    Terrain t = g.board.terrain(h);
    String tile = I18n.t("terrain." + t.name());
    TerrainRule.Of r = TerrainRule.of(g, h);
    return ccue.ui.TerrainByRule.of(tile, r.nameKey == null ? null : I18n.t(r.nameKey), r.changed, (k, a) -> I18n.has(k) ? I18n.t(k, a) : null);
  }
  /** The line that says how the rule changes the hex in this battle, or null. */
  public static String line(Game g, Hex h) {
    TerrainRule.Of r = TerrainRule.of(g, h);
    if (!r.changed) return null;
    return I18n.t(r.lineKey != null ? r.lineKey : "ui.aid.terrainRule.seeNotes");
  }
  /** The title alone (a tour's or a list's heading). */
  public static String title(Game g, Hex h) { return of(g, h).title; }
}
