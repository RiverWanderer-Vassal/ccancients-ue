// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;

import ccaue.engine.*;
import ccue.engine.Side;
import java.util.*;
import javax.swing.*;

/**
 * Core standards row "Opening counts by icon before the start" (core OpeningCounts v0.254.0): for every scenario, a battle
 * set out but not started shows on its side bars the Command each army will begin with (GamePanel.opening), the same as
 * the battle started shows; the game itself is never started or changed by it.
 *   bash tools/dev_build.sh; javac -cp "build/mod:$V/*" -d /tmp/h harness/ccaue/ui/OpeningCountsCheck.java
 *   xvfb-run -a java -Dccaue.art=art -cp "/tmp/h:build/mod:$V/*" ccaue.ui.OpeningCountsCheck
 */
public final class OpeningCountsCheck {
  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccaue.art", "art"));
    List<String> bad = new ArrayList<>(); int[] n = { 0 };
    SwingUtilities.invokeAndWait(() -> {
      for (Map.Entry<String, String> e : Scenarios.all().entrySet()) {
        Scenario sc = Scenario.parse(e.getValue()); if (!sc.ready()) continue;
        Game g = new Game(sc, new Random(1));
        Standalone s = new Standalone(g); GamePanel p = new GamePanel(s);
        Game og = p.opening(g);
        Game started = new Game(sc, new Random(2)); started.start();
        if (g.historySize() != 0) bad.add(e.getKey() + ": the battle was started");
        for (Side sd : Side.values()) {
          if (og.armyCommand(sd) != started.armyCommand(sd)) bad.add(e.getKey() + " " + sd + ": shows " + og.armyCommand(sd) + " before the start, begins with " + started.armyCommand(sd));
          n[0]++;
        }
        if (p.opening(g) != og) bad.add(e.getKey() + ": the copy was made again for the same set-up");
        started.apply(new RandomPlayer(new Random(3)).choose(started));
        if (p.opening(started) != started) bad.add(e.getKey() + ": a game under way does not show itself");
      }
    });
    System.out.println("OPENING COUNTS: " + n[0] + " armies checked, " + bad.size() + " faults");
    for (String b : bad) System.out.println("FAULT " + b);
    System.out.println(bad.isEmpty() ? "OPENING COUNTS OK" : "OPENING COUNTS FAIL");
    System.exit(bad.isEmpty() ? 0 : 1);
  }
}
