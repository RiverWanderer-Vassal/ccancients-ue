// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;

import ccaue.engine.*;
import ccue.engine.GameError;
import java.util.*;
import javax.swing.*;

/** Reactions follow Memoir '44 (core v0.202.2; Mark, 31 Dec 2026): with both hands on this screen, a defender without First
 *  Strike is not asked (Stand at once) and one holding it is asked; no skip buttons anywhere.
 *  xvfb-run java -cp "build/mod:<out>:$V/*" ccaue.ui.ReactionAskCheck  (prints REACTIONS OK) */
public final class ReactionAskCheck {
  static int fails, checks, asked, stood;
  static void check(boolean ok, String what) { checks++; if (!ok) { fails++; System.out.println("FAIL " + what); } }
  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccaue.art", "art"));
    for (String code : new String[] { "001", "005", "012" }) for (int seed = 1; seed <= 4; seed++) run(code, seed);
    System.out.println("pauses asked " + asked + ", stood at once " + stood);
    check(asked > 0 && stood > 0, "both kinds of pause seen");
    System.out.println(fails == 0 ? "REACTIONS OK (" + checks + " checks)" : fails + " FAILED of " + checks);
    System.exit(fails == 0 ? 0 : 1);
  }
  static void run(String code, int seed) throws Exception {
    SwingUtilities.invokeAndWait(() -> {
      ViewOptions.setQuiet(ViewOptions.Opt.SOLO_RANDOM_FIRST_STRIKE, false);
      Game g = new Game(Scenario.parse(Scenarios.text(code)), new Random(seed));
      Standalone s = new Standalone(g); GamePanel p = s.panel = new GamePanel(s);
      p.setSize(1440, 810); Standalone.layout(p); g.start(); p.refresh();
      RandomPlayer rp = new RandomPlayer(new Random(seed * 17));
      for (int i = 0; i < 4000 && g.phase() != Game.Phase.OVER; i++) {
        Decision d = g.decision();
        if (d != null && d.kind == Decision.Kind.RESPOND && (d.options.equals(Arrays.asList("STAND")) || d.options.equals(Arrays.asList("STAND", "FIRST_STRIKE")))) {
          p.autoStandAt = -1; p.refresh();
          boolean holds = g.hand(d.side).contains(Card.FIRST_STRIKE);
          List<String> labels = new ArrayList<>(); for (JButton x : p.answers()) if (x.isEnabled() && x.isVisible()) labels.add(ccue.ui.PromptKit.text(x));
          for (String l : labels) check(!l.toLowerCase().contains("skip"), code + " a skip button: " + l);
          if (holds) { asked++; check(labels.size() >= 2 && p.autoStandAt != g.historySize(), code + " holds First Strike but not asked: " + labels); }
          else { stood++; check(p.autoStandAt == g.historySize() && labels.isEmpty(), code + " no First Strike but asked: " + labels); }
        }
        try { g.apply(rp.choose(g)); } catch (GameError e) { }
      }
    });
  }
}
