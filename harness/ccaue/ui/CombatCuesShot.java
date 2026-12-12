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

/** Screenshots of 0.1.91's combat cues in a random game: a target's battle die, the leader check's die, the lit flag hexes,
 *  and the Finish combat button waiting and ready. java ccaue.ui.CombatCuesShot outdir [code] [seed] */
public final class CombatCuesShot {
  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccaue.art", "art"));
    ViewOptions.setQuiet(ViewOptions.Opt.ANIMATION, false); ViewOptions.setQuiet(ViewOptions.Opt.MOVE_ANIM, false); ViewOptions.setQuiet(ViewOptions.Opt.SOUND, false); ViewOptions.setQuiet(ViewOptions.Opt.BATTLE_CLOSEUP, false);
    String out = a[0], code = a.length > 1 ? a[1] : "001"; long seed = a.length > 2 ? Long.parseLong(a[2]) : 3;
    Object[] h = new Object[3];
    SwingUtilities.invokeAndWait(() -> {
      Game g = new Game(Scenario.parse(Scenarios.text(code)), new Random(seed));
      Standalone s = new Standalone(g); GamePanel p = s.panel = new GamePanel(s);
      p.setSize(1440, 875); Standalone.layout(p); g.start(); p.refresh();
      h[0] = g; h[1] = p; h[2] = new RandomPlayer(new Random(seed));
    });
    Game g = (Game) h[0]; GamePanel p = (GamePanel) h[1]; RandomPlayer rp = (RandomPlayer) h[2]; BoardCanvas b = p.board();
    Set<String> got = new HashSet<>();
    for (int step = 0; step < 4000 && got.size() < 5 && g.phase() != Game.Phase.OVER; step++) {
      String[] shot = new String[1];
      SwingUtilities.invokeAndWait(() -> {
        Decision d = g.decision();
        if (d.kind == Decision.Kind.COMBAT && !d.pieces.isEmpty() && !got.contains("target")) { b.selected = d.pieces.get(0); p.refresh(); shot[0] = "target"; return; }
        if (d.kind == Decision.Kind.COMBAT && !d.pieces.isEmpty() && !got.contains("finishWait") && g.pieces().stream().anyMatch(x -> x.side == g.active() && x.battled)) { b.selected = null; p.refresh(); shot[0] = "finishWait"; return; }
        if (d.kind == Decision.Kind.COMBAT && d.pieces.isEmpty() && !got.contains("finishReady")) { p.refresh(); shot[0] = "finishReady"; return; }
        if (d.kind == Decision.Kind.LEADER_CHECK && !got.contains("leader")) { p.refresh(); BufferedImage im0 = new BufferedImage(p.getWidth(), p.getHeight(), BufferedImage.TYPE_INT_RGB); Graphics2D g0 = im0.createGraphics(); p.printAll(g0); g0.dispose(); shot[0] = "leader"; return; }
        if (d.kind == Decision.Kind.IGNORE_FLAGS && !got.contains("flags")) { b.flagEnds(); shot[0] = "flags"; return; }
        b.selected = null;
        Action ra = rp.choose(g); if (ra == null) return;
        try { g.apply(ra); } catch (GameError e) { }
        p.refresh();
      });
      if (shot[0] == null) continue;
      Thread.sleep(shot[0].equals("leader") ? 2600 : shot[0].equals("flags") ? 1500 : 300);
      SwingUtilities.invokeAndWait(() -> {
        p.refresh(); Standalone.layout(p); p.doLayout(); p.validate();
        BufferedImage im = new BufferedImage(p.getWidth(), p.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D gr = im.createGraphics(); p.printAll(gr); gr.dispose();
        try { javax.imageio.ImageIO.write(im, "png", new File(out, shot[0] + ".png")); } catch (Exception e) { throw new RuntimeException(e); }
        got.add(shot[0]); System.out.println("SHOT " + shot[0] + " at " + g.historySize());
        // move on from this decision
        b.selected = null;
        Action ra = rp.choose(g); if (ra != null) try { g.apply(ra); } catch (GameError e) { }
        p.refresh();
      });
    }
    System.exit(0);
  }
}
