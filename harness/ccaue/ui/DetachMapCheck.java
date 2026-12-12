// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;
import ccaue.engine.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.*;
import javax.swing.*;
/**
 * The scenario browser's map in its own window keeps its buttons (Mark, 6 Dec 2026: "When a map is detached still allow
 * all the relevant buttons. Like flipping the map, no blocks, map type etc. inventory stuff excluded"): opens the window,
 * presses its swap, view, tilt and Terrain only buttons, shows the Game pieces list in the browser, and puts it back;
 * each step prints a CHECK line (the detached map shows the browser's picture) and saves both windows.
 *   bash tools/dev_build.sh; javac -cp "build/mod:$V/*" -d /tmp/h harness/ccaue/ui/DetachMapCheck.java
 *   xvfb-run -a -s "-screen 0 1600x1000x24" java -cp "/tmp/h:build/mod:$V/*" ccaue.ui.DetachMapCheck <outdir> art 001
 */
public final class DetachMapCheck {
  static ScenarioBrowser b; static JFrame f;
  public static void main(String[] a) throws Exception {
    Standalone.setArt(a[1]); String out = a[0]; new File(out).mkdirs();
    SwingUtilities.invokeAndWait(() -> {
      b = new ScenarioBrowser(Scenarios.all().values(), null, Collections.emptySet(), "shot", (x, y) -> {});
      f = new JFrame("main"); f.setContentPane(b); f.setBounds(0, 0, 1440, 875); f.setVisible(true);
      Scenario s = null; for (Scenario x : b.all) if (x.code.equals(a[2])) s = x; b.select(s);
    });
    Thread.sleep(1500);
    SwingUtilities.invokeAndWait(b::toggleBattlefield); Thread.sleep(1200);
    String[] steps = { "open", "gmt->vassal", "swap", "tilt", "terrain", "list-in-main", "vassal->gmt", "back" };
    for (String st : steps) {
      SwingUtilities.invokeAndWait(() -> {
        switch (st) {
          case "gmt->vassal": case "vassal->gmt": press(0); break;
          case "swap": press(3); break;
          case "tilt": press(6); break;
          case "terrain": press(1); break;
          case "list-in-main": b.setList(true); break;
          case "back": press(5); break;
          default:
        }
      });
      Thread.sleep(900);
      SwingUtilities.invokeAndWait(() -> {
        System.out.println("CHECK " + st + ": open " + ccue.ui.BattlefieldWindow.isOpen() + " holds " + ccue.ui.BattlefieldWindow.holds(b.bigPane)
          + " view " + b.view + " swap " + b.swapView + " terrain " + b.terrainOnly + " list " + b.listOn
          + " same picture " + (b.bigPreview.im == b.preview.im) + " sheet " + b.bigPreview.sheet + " buttons " + b.winButtons.N);
        try {
          if (ccue.ui.BattlefieldWindow.isOpen()) { JFrame w = ccue.ui.BattlefieldWindow.frame(); shot(w.getContentPane(), out + "/win_" + st.replace(">", "") + ".png"); }
          shot(f.getContentPane(), out + "/main_" + st.replace(">", "") + ".png");
        } catch (Exception e) { e.printStackTrace(); }
      });
    }
    System.exit(0);
  }
  static void press(int fn) {
    ScenarioBrowser.MapButtons m = b.winButtons; int i = 0; while (m.FN[i] != fn) i++;
    java.awt.event.MouseEvent e = new java.awt.event.MouseEvent(m, java.awt.event.MouseEvent.MOUSE_PRESSED, System.currentTimeMillis(), java.awt.event.InputEvent.BUTTON1_DOWN_MASK, 10, i * ScenarioBrowser.MapButtons.STEP + 10, 1, false, java.awt.event.MouseEvent.BUTTON1);
    for (java.awt.event.MouseListener l : m.getMouseListeners()) l.mousePressed(e);
  }
  static void shot(Container c, String file) throws Exception {
    BufferedImage im = new BufferedImage(c.getWidth(), c.getHeight(), BufferedImage.TYPE_INT_RGB);
    Graphics2D g = im.createGraphics(); c.printAll(g); g.dispose(); javax.imageio.ImageIO.write(im, "png", new File(file));
  }
}
