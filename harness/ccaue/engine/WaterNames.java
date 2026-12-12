// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.engine;

import java.nio.file.*;
import java.util.*;

/** Water names (core standard, Mark, 19 Nov 2026): for every scenario, the rivers and seas that carry more than one name,
 *  and water names labelled on dry land; and how many hexes each name now reaches. Usage: WaterNames <scenario files…> */
public final class WaterNames {
  public static void main(String[] a) throws Exception {
    int named = 0, spread = 0, unclear = 0;
    for (String f : a) {
      Scenario sc = Scenario.parse(new String(Files.readAllBytes(Paths.get(f)), "UTF-8"));
      Board b = sc.buildBoard(); List<String> notes = b.spreadWaterNames();
      Map<String, Integer> reach = new TreeMap<>();
      for (Board.Hex h : b.allHexes()) { Board.Hex from = b.nameFrom(h); if (from != null && !from.equals(h)) { reach.merge(b.label(from).trim(), 1, Integer::sum); spread++; } }
      if (!reach.isEmpty()) named++;
      if (!notes.isEmpty()) { unclear++; System.out.println(sc.code + " " + sc.name + (sc.ready() ? "" : " (not yet ready)")); for (String n : notes) System.out.println("  " + n); }
      if (Boolean.getBoolean("all") && !reach.isEmpty()) System.out.println(sc.code + " " + reach);
    }
    System.out.println("WATER NAMES: " + named + " scenarios with named water, " + spread + " hexes named by their feature, " + unclear + " scenarios to look at");
  }
}
