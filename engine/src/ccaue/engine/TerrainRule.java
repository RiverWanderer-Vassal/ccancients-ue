// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.engine;

import ccaue.engine.Board.Hex;
import ccaue.engine.Board.Terrain;
import java.util.*;

/**
 * Terrain a scenario's special rule changes, for the words a hover gives (core standard "Terrain a special rule changes
 * is described by that rule", v0.210.1; Mark, 31 Dec 2026; the lists in project file terrain-by-rule/ancients.md).
 * Plain swaps (rivers made fordable, seacoast drawn as a ford, impassable lakes) are drawn as the tile they play as, so
 * they need nothing here. This class names the rest: the rule's own name for a hex (212 Bruttium's ditch, the X-series
 * muddy ditches), whether the rule changes the tile's effect in this battle, and a line saying how when it is one of the
 * common ones. The words themselves are looked up by the caller (keys {@code terrain.rule.*}, {@code ui.aid.terrainRule.*}).
 */
public final class TerrainRule {
  private TerrainRule() { }

  /** What a rule makes of one hex: its own name's key (or null), whether the effect changes, and the key of the line
   *  that says how (or null: the Battle notes give it). */
  public static final class Of {
    public final String nameKey, lineKey; public final boolean changed;
    Of(String nameKey, boolean changed, String lineKey) { this.nameKey = nameKey; this.changed = changed; this.lineKey = lineKey; }
  }
  static final Of NONE = new Of(null, false, null);

  /** Switches that change one tile's effect across the battle; their effect is in the Battle notes. */
  private static final Map<String, Terrain[]> CHANGES = new LinkedHashMap<>();
  static {
    put(Terrain.BROKEN, "NO_BROKEN:", "ROUGH");
    put(Terrain.MARSH, "SWAMP");
    put(Terrain.HILL, "STEEP_HILLS", "HILL_MINUS1", "HILL_DOWN3", "CAV_NO_HILL", "HILL_PASSAGE:");
    put(Terrain.BUILDINGS, "VILLAGE", "TOWN_DICE");
    put(Terrain.FORDABLE_RIVER, "FORD_NO_CAP", "FORD_NO_STOP", "FORD_MINUS", "FORD_IN3", "FORD_CAV_PLUS:", "RIVER_STUCK", "RIVER_DEATH:");
    put(Terrain.RIVER, "RIVER_DEATH:");
    put(Terrain.BRIDGE, "BRIDGE_MINUS");
    put(Terrain.SEACOAST, "COAST_OPEN");
  }
  private static void put(Terrain t, String... keys) {
    for (String k : keys) { Terrain[] was = CHANGES.get(k); Terrain[] now = was == null ? new Terrain[] { t } : Arrays.copyOf(was, was.length + 1); now[now.length - 1] = t; CHANGES.put(k, now); }
  }

  /** The rule's words for hex h, or {@link #NONE}. */
  public static Of of(Game g, Hex h) {
    if (g == null || h == null) return NONE;
    Terrain t = g.board.terrain(h);
    if (t == null) return NONE;
    List<String> rules = g.rules();
    if (XRules.crag(g, h)) return new Of("terrain.rule.crag", true, "ui.aid.terrainRule.crag");   // JB21
    if (XRules.hedgehog(g, h)) return new Of("terrain.rule.hedgehog", true, "ui.aid.terrainRule.hedgehog");   // JB17
    if (t == Terrain.CLEAR && XRules.stream(g, h)) return new Of("terrain.rule.stream", true, "ui.aid.terrainRule.stream");   // JB17
    if (t == Terrain.BROKEN && g.option("DITCH")) return new Of("terrain.rule.ditch", true, "ui.aid.terrainRule.ditch");   // 212, BR07: "Ditch (use Broken Ground tiles)"
    for (String o : rules) if (o.startsWith("DITCH_LOW:") && listed(o.substring(10), h)) return new Of("terrain.rule.ditch", true, null);   // X25, X38, X40, X80
    if (t == Terrain.CAMP && XRules.campPlain(g, h)) return new Of(null, true, "ui.aid.terrainRule.campPlain");
    if (t == Terrain.HILL && g.option("IMPASSABLE_HILLS")) return new Of(null, true, "ui.aid.terrainRule.impassable");
    if (t == Terrain.FORDABLE_RIVER && g.scenario.terrain.get(h) == Terrain.RIVER) {
      if (g.option("LIGHT_FORD")) return new Of(null, true, "ui.aid.terrainRule.lightFord");   // 407 Medway
      if (g.option("LIGHT_FORD_MOUNTED")) return new Of(null, true, "ui.aid.terrainRule.lightFordMounted");   // KR02
    }
    for (String o : rules) {
      if ((o.startsWith("ROADWAY:") && listed(o.substring(8), h)) || (o.startsWith("CAMPWORKS:") && o.indexOf('=') > 0 && listed(o.substring(o.indexOf('=') + 1), h))) return new Of(null, true, null);
      for (Map.Entry<String, Terrain[]> e : CHANGES.entrySet()) {
        String k = e.getKey();
        if (!(k.endsWith(":") ? o.startsWith(k) : o.equals(k))) continue;
        for (Terrain x : e.getValue()) if (x == t) return new Of(null, true, null);
      }
    }
    return NONE;
  }
  private static boolean listed(String list, Hex h) {
    for (String x : list.split("/")) { try { if (Board.parse(x.trim()).equals(h)) return true; } catch (RuntimeException e) { /* not a hex */ } }
    return false;
  }
}
