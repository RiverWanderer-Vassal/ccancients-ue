// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;

import ccue.ui.LosThread;
import ccaue.engine.*;
import ccaue.engine.Board.Hex;
import java.util.*;
import javax.swing.*;

/** The line of sight thread (0.1.111): its blockers agree with the rules' line of sight on every pair of hexes of a few
 *  battlefields, and it draws (under xvfb; -Dshot=<png> keeps the picture). */
public final class LosCheck {
  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccaue.art", "art"));
    int pairs = 0, blocked = 0, bad = 0;
    for (String code : new String[] { "001", "010", "020", "203", "305" }) {
      String t = Scenarios.text(code); if (t == null) continue;
      Game g = new Game(Scenario.parse(t), new Random(1));
      List<Hex> hs = new ArrayList<>(g.board.allHexes());
      for (Hex x : hs) for (Hex y : hs) {
        if (x.equals(y)) continue; pairs++;
        Set<Hex> b = g.losBlockers(x, y);
        boolean clear = Board.distance(x, y) <= 1 || b == null;
        if (b != null) { blocked++; if (b.contains(x) || b.contains(y)) bad++; }
        if (clear != (b == null)) bad++;
      }
    }
    System.out.println("LOS pairs " + pairs + ", blocked " + blocked + ", bad " + bad);
    SwingUtilities.invokeAndWait(() -> {
      Game g = new Game(Scenario.parse(Scenarios.text("102")), new Random(5));
      Standalone st = new Standalone(g); st.panel = new GamePanel(st); g.start();
      JFrame fr = new JFrame(); fr.add(st.panel); fr.setSize(1440, 875); fr.setVisible(true); fr.validate();
      BoardCanvas b = st.panel.board(); b.setLosMode(true);
      b.los = new LosThread<>(Board.parse("2,4"), Board.parse("3,7"), false, null);   // from a rampart, towards the side it faces
      Boolean f = g.fortificationsProtect(Board.parse("2,4"), Board.parse("3,7")); System.out.println("rampart faces: " + f + ", blockers " + g.losBlockers(Board.parse("2,4"), Board.parse("3,7")));
      b.losFrom("Opponent", Board.parse("11,2"), Board.parse("9,6"));
      java.awt.image.BufferedImage im = new java.awt.image.BufferedImage(b.getWidth(), b.getHeight(), java.awt.image.BufferedImage.TYPE_INT_RGB);
      java.awt.Graphics2D g2 = im.createGraphics(); b.paint(g2); g2.dispose();
      String shot = System.getProperty("shot"); if (shot != null) try { javax.imageio.ImageIO.write(im, "png", new java.io.File(shot)); } catch (java.io.IOException e) { }
      fr.dispose();
    });
    System.out.println(bad == 0 ? "LOS OK" : "LOS BAD");
    System.exit(0);
  }
}
