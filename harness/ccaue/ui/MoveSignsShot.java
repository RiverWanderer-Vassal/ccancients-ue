// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;
import ccue.engine.GameError;

import ccaue.engine.*;
import ccaue.engine.Board.*;
import ccaue.engine.Action;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.*;
import javax.swing.*;

/** Screenshots of 0.1.98's Movement signs (a picked unit with a Stop or No Battle sign among its reachable hexes) and the
 *  Find a copy window. java ccaue.ui.MoveSignsShot outdir [code] [seed] */
public final class MoveSignsShot {
  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccaue.art", "art"));
    ViewOptions.setQuiet(ViewOptions.Opt.ANIMATION, false); ViewOptions.setQuiet(ViewOptions.Opt.MOVE_ANIM, false); ViewOptions.setQuiet(ViewOptions.Opt.SOUND, false);
    String out = a[0], code = a.length > 1 ? a[1] : "001"; long seed = a.length > 2 ? Long.parseLong(a[2]) : 3;
    Object[] h = new Object[3];
    SwingUtilities.invokeAndWait(() -> {
      Game g = new Game(Scenario.parse(Scenarios.text(code)), new Random(seed));
      Standalone s = new Standalone(g); GamePanel p = s.panel = new GamePanel(s);
      p.setSize(1440, 875); Standalone.layout(p); g.start(); p.refresh();
      h[0] = g; h[1] = p; h[2] = new RandomPlayer(new Random(seed));
    });
    Game g = (Game) h[0]; GamePanel p = (GamePanel) h[1]; RandomPlayer rp = (RandomPlayer) h[2]; BoardCanvas b = p.board();
    int shots = 0;
    for (int step = 0; step < 4000 && shots < 2 && g.phase() != Game.Phase.OVER; step++) {
      boolean[] shoot = { false };
      SwingUtilities.invokeAndWait(() -> {
        Decision d = g.decision();
        if (d.kind == Decision.Kind.MOVE && g.phase() == Game.Phase.MOVE) {
          for (Piece u : g.pieces()) {
            if (u.isLeader() || u.gone || u.side != g.active() || !u.ordered) continue;
            int stop = 0, bar = 0;
            for (Map.Entry<Hex, Integer> e : g.destinations(u).entrySet()) { if (e.getValue() == 0) continue; boolean[] s = g.moveSigns(u, e.getKey(), e.getValue()); if (s[0]) stop++; if (s[1]) bar++; }
            if (stop > 0 && bar > 0) { b.selected = u.id; p.refresh(); shoot[0] = true; System.out.println("unit " + u + " stop " + stop + " noBattle " + bar); return; }
          }
        }
        b.selected = null;
        Action ra = rp.choose(g); if (ra == null) return;
        try { g.apply(ra); } catch (GameError e) { }
        p.refresh();
      });
      if (!shoot[0]) continue;
      Thread.sleep(300);
      final int k = shots++;
      SwingUtilities.invokeAndWait(() -> {
        BufferedImage im = new BufferedImage(p.getWidth(), p.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D gr = im.createGraphics(); p.printAll(gr); gr.dispose();
        try { javax.imageio.ImageIO.write(im, "png", new File(out, "signs" + k + ".png")); } catch (Exception e) { throw new RuntimeException(e); }
        b.selected = null; Action ra = rp.choose(g); if (ra != null) try { g.apply(ra); } catch (GameError e) { } p.refresh();
      });
    }
    SwingUtilities.invokeAndWait(() -> Boxes.show(p));
    Thread.sleep(800);
    SwingUtilities.invokeAndWait(() -> {
      for (Window w : Window.getWindows()) if (w instanceof JDialog && w.isShowing()) {
        BufferedImage im = new BufferedImage(w.getWidth(), w.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D gr = im.createGraphics(); ((JDialog) w).getContentPane().printAll(gr); gr.dispose();
        try { javax.imageio.ImageIO.write(im, "png", new File(out, "findcopy.png")); } catch (Exception e) { throw new RuntimeException(e); }
      }
    });
    System.exit(0);
  }
}
