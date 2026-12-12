// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;
import ccue.engine.GameError;

import ccaue.engine.*;
import java.util.*;
import javax.swing.SwingUtilities;
import ccaue.engine.Action;

/** 0.1.99: the Dice record's rows for a random game (one row per action that rolled or drew, its log line, the index the
 *  log shows), and F12 finding the phase's finish button. java ccaue.ui.DiceRecordCheck [code] [seed] */
public final class DiceRecordCheck {
  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccaue.art", "art"));
    ViewOptions.setQuiet(ViewOptions.Opt.ANIMATION, false); ViewOptions.setQuiet(ViewOptions.Opt.MOVE_ANIM, false); ViewOptions.setQuiet(ViewOptions.Opt.SOUND, false);
    String code = a.length > 0 ? a[0] : "001"; long seed = a.length > 1 ? Long.parseLong(a[1]) : 3;
    int[] fails = { 0 }, f12 = { 0 };
    SwingUtilities.invokeAndWait(() -> {
      Game g = new Game(Scenario.parse(Scenarios.text(code)), new Random(seed));
      Standalone s = new Standalone(g); GamePanel p = s.panel = new GamePanel(s);
      p.setSize(1440, 875); Standalone.layout(p); g.start(); p.refresh();
      RandomPlayer rp = new RandomPlayer(new Random(seed));
      for (int i = 0; i < 300 && g.phase() != Game.Phase.OVER; i++) {
        Decision d = g.decision();
        if (d.kind == Decision.Kind.MOVE && i % 7 == 0) {   // F12 presses Finish movement
          int before = g.historySize(); p.finishKey();
          if (g.historySize() == before + 1) { f12[0]++; p.refresh(); continue; }
        }
        Action x = rp.choose(g); if (x == null) break;
        try { g.apply(x); } catch (GameError e) { }
        p.refresh();
      }
      List<ccue.ui.DiceRecord.Row> rows = GamePanel.diceRows(g);
      int revealed = 0; for (int st = 0; st < g.historySize(); st++) if (g.randomAt(st) != ' ') revealed++;
      if (rows.size() != revealed) { fails[0]++; System.out.println("BUG rows " + rows.size() + " revealed steps " + revealed); }
      for (ccue.ui.DiceRecord.Row r : rows) {
        if (r.line < 0 || r.line >= g.logMsgs().size()) { fails[0]++; System.out.println("BUG no line: " + r.index + " " + r.what); }
        if (r.index.isEmpty() || r.what.isEmpty()) { fails[0]++; System.out.println("BUG empty: " + r.index + " " + r.what); }
      }
      for (int k = 0; k < Math.min(6, rows.size()); k++) { ccue.ui.DiceRecord.Row r = rows.get(k); System.out.println("  [" + r.index + "] " + r.side + " | " + r.what + " | " + r.status); }
      System.out.println("rows " + rows.size() + ", F12 finished " + f12[0] + " movements");
      String text = p.log.getText(); if (!text.contains("[" + rows.get(rows.size() - 1).index + "]")) { fails[0]++; System.out.println("BUG the log does not show " + rows.get(rows.size() - 1).index); }
    });
    System.out.println(fails[0] == 0 ? "DICE RECORD OK" : fails[0] + " FAILED");
    System.exit(fails[0] == 0 ? 0 : 1);
  }
}
