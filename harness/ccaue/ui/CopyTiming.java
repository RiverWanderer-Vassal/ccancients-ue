// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;
import ccaue.engine.*; import ccue.results.GameLog; import java.nio.file.*; import java.util.*;
/** Times what a click's check costs on a long saved game: the whole-game replay used up to 0.1.136 against the copy
 *  of 0.1.137, at the end of the log and at four points before it (0.1.137, Mark: "every click still replays the whole game").
 *    java -Djava.awt.headless=true -cp build/mod:<harness>:<VASSAL lib>/* ccaue.ui.CopyTiming <log> */
public class CopyTiming { public static void main(String[] a) throws Exception {
  GameLog log = GameFilm.read(Paths.get(a[0]));
  Scenario sc = Scenario.parse(Scenarios.text(log.scenarioRef));
  List<String> h = GameFilm.asPlayed(log.history, sc, new int[1]);
  for (int q = 1; q <= 5; q++) {
    List<String> part = h.subList(0, h.size() * q / 5);
    Game g = Game.replay(sc, part);
    for (int w = 0; w < 5; w++) { Game.replay(sc, part); g.copy(); }   // warm up
    long t0 = System.nanoTime(); int n = 10; for (int i = 0; i < n; i++) Game.replay(sc, part);
    long t1 = System.nanoTime(); int nulls = 0; for (int i = 0; i < n * 10; i++) if (g.copy() == null) nulls++;
    long t2 = System.nanoTime();
    System.out.printf(Locale.ROOT, "step %d of %d: replay %.1f ms, copy %.2f ms%s%n", part.size(), h.size(), (t1 - t0) / 1e6 / n, (t2 - t1) / 1e6 / (n * 10), nulls > 0 ? " (no copy: half-done step)" : "");
  }
}}
