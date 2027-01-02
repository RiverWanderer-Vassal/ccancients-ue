// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;

import ccue.engine.GameError;
import ccaue.engine.*;
import ccaue.engine.Board.*;
import java.awt.*;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Random;
import javax.imageio.ImageIO;
import javax.swing.SwingUtilities;

/**
 * The flag question on the board (Mark, 1 Jan 2027: a big upright green hexagon over the tilted one): a game of CODE played
 * at random to its first flag question with a unit that may hold, pictured flat and tilted, whole and zoomed on the unit,
 * as &lt;out&gt;/flaghold_&lt;code&gt;_{flat,tilt,tiltzoom}.png. One dashed green outline must follow the board.
 *   xvfb-run -a java -Dccaue.art=art -cp "build/cuo:build/mod:$V/*" ccaue.ui.FlagHoldShot out 001
 */
public final class FlagHoldShot {
  /** -Dkind=RETREAT: the first retreat with a choice of hexes instead (issue 220: the retreat choice's highlight, tilted). */
  static final boolean RETREAT = "RETREAT".equals(System.getProperty("kind"));
  public static void main(String[] a) throws Exception {
    String out = a[0]; new File(out).mkdirs();
    Standalone.setArt(System.getProperty("ccaue.art", "art"));
    ViewOptions.setQuiet(ViewOptions.Opt.ANIMATION, false); ViewOptions.setQuiet(ViewOptions.Opt.MOVE_ANIM, false); ViewOptions.setQuiet(ViewOptions.Opt.SOUND, false);
    ViewOptions.setQuiet(ViewOptions.Opt.BATTLE_CLOSEUP, false);
    for (int i = 1; i < a.length; i++) {
      String code = a[i]; Object[] hold = new Object[2];
      SwingUtilities.invokeAndWait(() -> {
        for (int seed = 1; seed < 40 && hold[0] == null; seed++) {
          Game g = new Game(Scenario.parse(Scenarios.text(code)), new Random(seed));
          Standalone s = new Standalone(g); GamePanel p = s.panel = new GamePanel(s);
          p.setSize(1440, 875); Standalone.layout(p); g.start();
          RandomPlayer rp = new RandomPlayer(new Random(seed + 7));
          for (int step = 0; step < 4000 && g.phase() != Game.Phase.OVER; step++) {
            Decision d = g.decision(); if (d == null) break;
            boolean want = RETREAT ? d.kind == Decision.Kind.RETREAT && d.hexes.size() >= 2 : d.kind == Decision.Kind.IGNORE_FLAGS && d.max >= 1;
            if (want && g.piece(d.subject).hex != null) { p.refresh(); hold[0] = g; hold[1] = p; break; }
            try { g.apply(rp.choose(g)); } catch (GameError e) { }
          }
        }
      });
      if (hold[0] == null) { System.out.println(code + ": no flag question"); continue; }
      Game g = (Game) hold[0]; GamePanel p = (GamePanel) hold[1]; BoardCanvas b = p.board();
      Hex at = g.piece(g.decision().subject).hex;
      if (!RETREAT) SwingUtilities.invokeAndWait(() -> b.flagEnds());
      for (int k = 0; k < 200 && !RETREAT; k++) { boolean[] ok = new boolean[1]; SwingUtilities.invokeAndWait(() -> ok[0] = b.flagReady != null && b.flagReady.equals(b.flagKeyForTest())); if (ok[0]) break; Thread.sleep(25); }
      Thread.sleep(3000);   // past the hold while the dice are shown
      for (String mode : new String[] { "flat", "tilt", "tiltzoom" }) {
        SwingUtilities.invokeAndWait(() -> {
          ViewOptions.setQuiet(ViewOptions.Opt.TILT, !mode.equals("flat"));
          b.userZoom = mode.equals("tiltzoom") ? 2.6 : 1; b.panX = b.panY = 0; b.layoutView();
          if (mode.equals("tiltzoom")) { Point2D c = b.toScreen(b.centre(at).getX(), b.centre(at).getY()); b.panX += b.getWidth() / 2.0 - c.getX(); b.panY += b.getHeight() / 2.0 - c.getY(); b.layoutView(); }
          p.refresh();
        });
        for (int k = 0; k < 60; k++) { Thread.sleep(20); SwingUtilities.invokeAndWait(() -> { }); }
        BufferedImage im = new BufferedImage(b.getWidth(), b.getHeight(), BufferedImage.TYPE_INT_RGB);
        SwingUtilities.invokeAndWait(() -> { Graphics2D gr = im.createGraphics(); b.paintComponent(gr); gr.dispose(); });
        ImageIO.write(im, "png", new File(out, (RETREAT ? "retreat_" : "flaghold_") + code + "_" + mode + ".png"));
      }
      System.out.println(code + ": flag question on " + at + " pictured");
    }
    System.exit(0);
  }
}
