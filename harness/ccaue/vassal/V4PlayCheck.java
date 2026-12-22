// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.vassal;

import ccaue.engine.*;
import java.nio.file.*;
import java.util.*;

/**
 * CCA's V4Play on a game made here: a scenario played by RandomPlayer (seeded) for up to N actions, then played again in
 * the classic CCA v4.3 module through its own controls; expects "V4PLAY OK".
 *   xvfb-run -a java -Duser.home=/tmp/v4home -Dv4play.hidden=true -cp "build/mod:build/h:$V/*" ccaue.vassal.V4PlayCheck \
 *     CCAncientsV4-3-34.vmod out.vlog [scenario 001] [actions 400] [seed 1]
 */
public final class V4PlayCheck {
  public static void main(String[] a) throws Exception {
    String code = a.length > 2 ? a[2] : "001"; int max = a.length > 3 ? Integer.parseInt(a[3]) : 400; long seed = a.length > 4 ? Long.parseLong(a[4]) : 1;
    String text = new String(Files.readAllBytes(Paths.get("engine/src/ccaue/scenarios/" + code + ".txt")), "UTF-8");
    Random r = new Random(seed);
    Game g = new Game(Scenario.parse(text), r);
    g.start();
    RandomPlayer pl = new RandomPlayer(r);
    for (int i = 0; i < max && g.decision() != null && g.phase() != Game.Phase.OVER; i++) {
      try { g.apply(pl.choose(g)); } catch (RuntimeException e) { i--; }
    }
    V4Play p = new V4Play(Paths.get(a[0]), Paths.get(a[1]), System.out);
    p.use(code, text, g.encodedHistory());
    int rc = 1;
    try { p.run(); rc = p.report(a[1]); } catch (Throwable t) { System.out.println("V4PLAY FAILED " + t); t.printStackTrace(System.out); }
    System.out.flush(); Runtime.getRuntime().halt(rc);
  }
}
