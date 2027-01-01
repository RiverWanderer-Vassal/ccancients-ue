package ccaue.ui;
import ccaue.engine.*;
import java.awt.*; import java.awt.image.BufferedImage; import java.io.File; import java.util.Random; import javax.swing.*;
/** A picture of the hand across the top (Above the battlefield) with its detach button at the top left (core v0.218.0
 *  HandDock; Mark, 31 Dec 2026: "where is the detach hand button ???"), and a check that the button lies on the strip,
 *  before the first card. Usage: HandStripShot <out.png> [code] [BAND|ROW]. Prints HAND STRIP OK. */
public final class HandStripShot {
  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccaue.art", "art"));
    ViewOptions.setQuiet(ViewOptions.Opt.ANIMATION, false); ViewOptions.setQuiet(ViewOptions.Opt.MOVE_ANIM, false); ViewOptions.setQuiet(ViewOptions.Opt.SOUND, false);
    String out = a[0], code = a.length > 1 ? a[1] : "001", mode = a.length > 2 ? a[2] : "BAND";
    ViewOptions.setHandLayout(mode);
    final boolean[] ok = { false };
    SwingUtilities.invokeAndWait(() -> { try {
      Game g = new Game(Scenario.parse(Scenarios.all().get(code)), new Random(7));
      Standalone s = new Standalone(g); s.panel = new GamePanel(s); JFrame f = new JFrame(); f.setContentPane(s.panel); f.setSize(1440, 875); f.setVisible(true); Standalone.layout(s.panel);
      GamePanel p = s.panel; g.start(Standalone.startOptions()); p.tourStep = -1;
      p.refresh(); p.revalidate(); BackResetShot.lay(f);
      GamePanel.HandBar h = p.hand; h.paintImmediately(0, 0, h.getWidth(), h.getHeight());
      Rectangle w = h.winR, first = h.rects.isEmpty() ? null : h.rects.get(0);
      ok[0] = w != null && new Rectangle(0, 0, h.getWidth(), h.getHeight()).contains(w) && (first == null || w.x + w.width <= first.x);
      System.out.println("HAND STRIP " + mode + " " + h.getWidth() + "x" + h.getHeight() + " button " + w + " first card " + first + " tip=" + (w == null ? null : h.getToolTipText(new java.awt.event.MouseEvent(h, 0, 0, 0, w.x + 5, w.y + 5, 0, false))));
      BufferedImage im = BackResetShot.paint(h);
      javax.imageio.ImageIO.write(im, "png", new File(out));
    } catch (Exception e) { e.printStackTrace(); } });
    System.out.println(ok[0] ? "HAND STRIP OK" : "HAND STRIP FAILED");
    System.exit(ok[0] ? 0 : 1);
  }
}
