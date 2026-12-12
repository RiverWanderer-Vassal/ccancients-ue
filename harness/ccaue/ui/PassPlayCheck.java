// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;

import ccue.engine.Side;
import ccaue.engine.*;
import ccaue.engine.Action;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.*;
import javax.swing.*;

/**
 * Pass and play (core HandOver, v0.84.1; Mark, 6 Dec 2026): two people, both sides, one screen. A real GamePanel in a
 * window, both sides held here (Standalone), the option on: covered at the start and whenever the decision passes to the
 * other side; under the cover no card face up; after the press only that side's, its whole hand; the other side's hand
 * not drawn (hidden); the option off is solo as before.
 * Run: tools/dev_build.sh; javac -cp "build/mod:$V/*" -d /tmp/h harness/ccaue/ui/PassPlayCheck.java;
 *      xvfb-run -a java [-Dshots=dir] -cp "/tmp/h:build/mod:$V/*" ccaue.ui.PassPlayCheck   (expect ALL OK)
 */
public final class PassPlayCheck {
  static int fails, checks;
  static void check(boolean ok, String what) { checks++; if (!ok) fails++; System.out.println((ok ? "ok   " : "FAIL ") + what); }
  static Standalone s; static JFrame f;

  public static void main(String[] a) throws Exception {
    String art = System.getProperty("ccaue.art"); if (art != null) Standalone.setArt(art);
    ViewOptions.setQuiet(ViewOptions.Opt.ANIMATION, false); ViewOptions.setQuiet(ViewOptions.Opt.MOVE_ANIM, false);
    ViewOptions.setQuiet(ViewOptions.Opt.PASS_AND_PLAY, true);
    on(() -> {
      Game g = new Game(Scenario.parse(Scenarios.text("001")), new Random(7)); g.start(Collections.emptySet());
      s = new Standalone(g);
      f = new JFrame("pass and play"); s.panel = new GamePanel(s); f.add(s.panel); f.setSize(1440, 875); f.setVisible(true);
      s.panel.refresh();
    });
    settle();
    Side first = s.game.decision().side;
    on(() -> {
      check(s.panel.handOver().active(), "on: both sides here, option ticked");
      check(s.panel.handOver().covered(), "the start: covered for the side to play first");
      for (Side sd : Side.values()) for (Card cd : s.game.hand(sd)) if (s.panel.faceUp(sd, cd)) { check(false, "under the cover: a " + sd + " card face up"); break; }
      check(true, "under the cover: no card face up");
    });
    shot("cca-pass-start.png");
    on(PassPlayCheck::press); settle();
    on(() -> {
      check(!s.panel.handOver().covered(), "pressed: uncovered");
      boolean all = true; for (Card cd : s.game.hand(first)) all &= s.panel.faceUp(first, cd);
      check(all, "pressed: " + first + "'s whole hand face up");
      boolean none = true; for (Card cd : s.game.hand(first.other())) none &= !s.panel.faceUp(first.other(), cd);
      check(none, "the waiting side: no card face up (so its hand is not drawn at all)");
    });
    shot("cca-pass-shown.png");
    int steps = 0; boolean passed = false;
    while (steps++ < 400 && !passed) {
      on(() -> {
        Decision d = s.game.decision(); if (d == null || s.game.phase() == Game.Phase.OVER) return;
        Action x = null;
        for (int i = 0; i < 20 && x == null; i++) { Action y = new RandomPlayer(new Random(100 + i)).choose(s.game); if (y != null && y.type != Action.Type.CONCEDE && y.type != Action.Type.OVERRIDE) x = y; }
        s.game.apply(x); s.panel.refresh();
      });
      settle();
      Decision d = s.game.decision();
      passed = d != null && d.side != null && d.side != first;
    }
    check(passed, "the decision passed to the other side (" + steps + " steps)");
    on(() -> {
      Side now = s.game.decision().side;
      check(s.panel.handOver().covered(), "passed: covered for " + now);
      boolean none = true; for (Side sd : Side.values()) for (Card cd : s.game.hand(sd)) none &= !s.panel.faceUp(sd, cd);
      check(none, "passed: no card of either side face up under the cover");
    });
    shot("cca-pass-passed.png");
    on(PassPlayCheck::press); settle();
    on(() -> {
      Side now = s.game.decision().side;
      boolean all = true; for (Card cd : s.game.hand(now)) all &= s.panel.faceUp(now, cd);
      check(all, "the other player pressed: " + now + "'s whole hand face up");
      boolean none = true; for (Card cd : s.game.hand(first)) none &= !s.panel.faceUp(first, cd);
      check(none, "and " + first + "'s not at all");
    });
    on(() -> { ViewOptions.setQuiet(ViewOptions.Opt.PASS_AND_PLAY, false); s.panel.refresh(); }); settle();
    on(() -> check(!s.panel.handOver().active() && !s.panel.handOver().covered(), "off: no cover, solo as before"));
    on(() -> f.dispose());
    System.out.println(fails == 0 ? "ALL OK (" + checks + " checks)" : fails + " FAILED of " + checks);
    System.exit(fails == 0 ? 0 : 1);
  }

  static void press() {
    for (Component c : f.getLayeredPane().getComponents())
      if (c.getClass().getName().startsWith("ccue.ui.HandOver")) { JButton b = find((Container) c); if (b != null) { b.doClick(); return; } }
    check(false, "no cover button to press");
  }
  static JButton find(Container c) { for (Component k : c.getComponents()) { if (k instanceof JButton) return (JButton) k; if (k instanceof Container) { JButton b = find((Container) k); if (b != null) return b; } } return null; }
  static void on(Runnable r) throws Exception { SwingUtilities.invokeAndWait(r); }
  static void settle() throws Exception { for (int i = 0; i < 60; i++) { Thread.sleep(100); boolean[] busy = { false }; on(() -> busy[0] = s.panel.board.busy()); if (!busy[0]) break; } Thread.sleep(400); }
  static void shot(String name) throws Exception {
    String dir = System.getProperty("shots"); if (dir == null) return;
    on(() -> {
      JRootPane rp = f.getRootPane(); BufferedImage im = new BufferedImage(rp.getWidth(), rp.getHeight(), BufferedImage.TYPE_INT_RGB);
      Graphics2D g = im.createGraphics(); rp.paint(g); g.dispose();
      try { javax.imageio.ImageIO.write(im, "png", new File(dir, name)); } catch (Exception e) { check(false, "shot " + e); }
    });
  }
}
