// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;
import ccue.show.Clock;
import ccue.engine.GameError;
import ccaue.engine.*;
import ccaue.engine.Action;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.*;
import javax.swing.*;

/**
 * Dice in the air stop holding the game once they stop being painted (Mark's slow games, 1 Jan 2027: light graphics
 * switched on in mid-throw left "dice in the air" set for good, so every prompt and battle log line waited
 * COMBAT_HOLD_MAX, 9 s). Random games on the film clock, dice thrown on the battlefield; at each step that rolled the
 * board is painted in mid-throw, then the dice stop being painted in one of three ways (the dice on the battlefield
 * turned off, as light graphics does; the dice clicked away; light graphics itself): the dice must be down by their own
 * landing time (at once when clicked away) and the results, so the next choice, never held to the 9 s.
 * Run: tools/dev_build.sh; javac -cp "build/mod:$V/*" -d /tmp/h harness/ccaue/ui/DiceLapseCheck.java;
 *      xvfb-run java -Dccaue.art=art -cp "/tmp/h:build/mod:$V/*" ccaue.ui.DiceLapseCheck   (-Dcodes=001 -Dsteps=300)
 */
public final class DiceLapseCheck {
  static int cases, fails, flying; static long worst;
  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccaue.art", "art"));
    ViewOptions.setQuiet(ViewOptions.Opt.SOUND, false);
    ViewOptions.setQuiet(ViewOptions.Opt.ANIMATION, true);
    ViewOptions.setQuiet(ViewOptions.Opt.DICE_ON_BOARD, true);
    ViewOptions.setQuiet(ViewOptions.Opt.COMBAT_WINDOW, true);
    int steps = Integer.getInteger("steps", 300);
    for (String code : System.getProperty("codes", "001,002").split(",")) run(code.trim(), 11, steps);
    System.out.println("DICE LAPSE: " + cases + " throws interrupted (" + flying + " seen in the air first), worst hold after " + worst + " ms, " + fails + " held too long");
    if (cases < 6 || flying < 6) { System.out.println("FAIL too few cases"); System.exit(1); }
    System.out.println(fails == 0 ? "ALL OK" : "FAIL"); System.exit(fails == 0 ? 0 : 1);
  }

  static void run(String code, int seed, int steps) throws Exception {
    Object[] h = new Object[3];
    SwingUtilities.invokeAndWait(() -> {
      Clock.startFilm(1_000_000L);
      Game g = new Game(Scenario.parse(Scenarios.text(code)), new Random(seed * 31L + code.hashCode()));
      Standalone s = new Standalone(g); GamePanel p = s.panel = new GamePanel(s);
      p.setSize(1440, 810); Standalone.layout(p); g.start(); p.refresh();
      h[0] = g; h[1] = p; h[2] = new RandomPlayer(new Random(seed + 7));
    });
    Game g = (Game) h[0]; GamePanel p = (GamePanel) h[1]; RandomPlayer rp = (RandomPlayer) h[2]; BoardCanvas b = p.board();
    BufferedImage img = new BufferedImage(Math.max(1, b.getWidth()), Math.max(1, b.getHeight()), BufferedImage.TYPE_INT_RGB);
    for (int step = 0; step < steps && g.phase() != Game.Phase.OVER; step++) {
      boolean[] stop = new boolean[1]; int way = cases % 3;
      SwingUtilities.invokeAndWait(() -> {
        ViewOptions.setQuiet(ViewOptions.Opt.DICE_ON_BOARD, true); ccue.ui.GraphicsPower.setMode(ccue.ui.GraphicsPower.Mode.AUTO); b.cwClosedAt = null;
        for (int ms = 0; ms < 20000 && (b.filmTick() || b.showingResults() || Clock.pending()); ms += 33) { Clock.advance(33); paint(b, img); }
        Action ra = rp.choose(g); if (ra == null) { stop[0] = true; return; }
        int r0 = g.rolls.size(), hs0 = g.historySize();
        try { g.apply(ra); } catch (GameError e) { return; }
        p.refresh();
        if (g.rolls.size() == r0 || g.historySize() - hs0 > 1) return;
        // in mid-throw: painted while the dice fly
        boolean seen = false;
        for (int ms = 0; ms < 3000 && !seen; ms += 33) { Clock.advance(33); paint(b, img); seen = b.diceFlying(); }
        if (!seen) return;
        flying++; cases++;
        long t0 = Clock.now();
        if (way == 0) ViewOptions.setQuiet(ViewOptions.Opt.DICE_ON_BOARD, false);   // as light graphics turns them off
        else if (way == 1) { b.cwClosedAt = b.rollsKey(); b.diceDown(); }   // clicked away (as the board's click does)
        else ccue.ui.GraphicsPower.setMode(ccue.ui.GraphicsPower.Mode.LIGHT);   // light graphics itself (the film clock keeps the heavy views: the flag must still settle)
        long end = -1, lapsed = -1;
        for (int ms = 0; ms < 12000; ms += 33) { Clock.advance(33); paint(b, img); b.filmTick(); if (lapsed < 0 && !b.diceFlying()) lapsed = Clock.now() - t0; if (!b.diceFlying() && !b.showingResults()) { end = Clock.now() - t0; break; } }
        // clicked away: down at once; turned off or light graphics: down at the throw's own landing time (core DiceFlight),
        // painted or not. Either way the results, and so the next choice, are never held to COMBAT_HOLD_MAX.
        boolean ok = end >= 0 && end < BoardCanvas.COMBAT_HOLD_MAX - 500 && lapsed >= 0 && lapsed <= (way == 1 ? 100 : 6000);
        if (!ok) { fails++; System.out.println("HELD " + code + " step " + g.historySize() + " way " + way + ": dice in the air for " + lapsed + " ms, results held " + (end < 0 ? "for good" : end + " ms")); }
        worst = Math.max(worst, end < 0 ? 12000 : end);
      });
      if (stop[0]) break;
    }
    SwingUtilities.invokeAndWait(() -> { ViewOptions.setQuiet(ViewOptions.Opt.DICE_ON_BOARD, true); ccue.ui.GraphicsPower.setMode(ccue.ui.GraphicsPower.Mode.AUTO); Clock.stopFilm(); });
  }
  static void paint(BoardCanvas b, BufferedImage img) { Graphics2D gr = img.createGraphics(); try { b.paintComponent(gr); } finally { gr.dispose(); } }
}
