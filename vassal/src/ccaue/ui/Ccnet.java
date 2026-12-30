// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;

import java.util.*;

/**
 * commandsandcolors.net's figures for each Ancients scenario (ccaue/scenarios/ccnet.tsv, from the site's statistics and
 * scenario pages; art-gmt cc-ancients/scenarios): games played and each side's win %, for the browser's Balance filter
 * (as CCN). The site's Ancients tags name armies, authors and boxes, not special rules, so no rule tags are shown.
 * Columns: code, title, url, games, top %, bottom %, author, box, armies, tags.
 */
public final class Ccnet {
  private Ccnet() {}
  /** The fewest games for a band (CCN's Balance, Mark 13 Dec 2026). */
  public static final int MIN_GAMES = 30;
  public enum Band { HIGH, MEDIUM, LOW, INDETERMINATE }
  private static Map<String, String[]> rows;
  static synchronized Map<String, String[]> rows() {
    if (rows == null) {
      rows = new HashMap<>();
      String t = Scenarios.read("ccaue/scenarios/ccnet.tsv");
      if (t != null) for (String l : t.split("\n")) {
        if (l.isEmpty() || l.startsWith("#") || l.startsWith("code\t")) continue;
        String[] f = l.split("\t", -1); if (f.length >= 6) rows.put(f[0].trim(), f);
      }
    }
    return rows;
  }
  /** The row for a code; an Epic copy named "MF11_EPIC_Delium" takes the site's "MF11". */
  public static String[] row(String code) {
    if (code == null) return null;
    String[] r = rows().get(code); int u = code.indexOf('_');
    return r == null && u > 0 ? rows().get(code.substring(0, u)) : r;
  }
  static int num(String[] r, int i) { try { return r != null && r.length > i ? (int) Math.round(Double.parseDouble(r[i].replace("%", "").trim())) : -1; } catch (RuntimeException e) { return -1; } }
  /** A percentage column of the site's row (4: Top Army wins, 5: Bottom Army wins), or -1. */
  public static int pct(String[] r, int i) { return num(r, i); }
  public static int games(String code) { return num(row(code), 3); }
  /** The band from the games and the top side's win %. */
  public static Band band(String code) {
    String[] r = row(code); int g = num(r, 3), top = num(r, 4);
    if (g < MIN_GAMES || top < 0 || top > 100) return Band.INDETERMINATE;
    int off = Math.abs(top - 50);
    return off <= 10 ? Band.HIGH : off <= 30 ? Band.MEDIUM : Band.LOW;
  }
  /** Whether the figures are in this build. */
  public static boolean present() { return !rows().isEmpty(); }
}
