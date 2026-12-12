// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;

import ccaue.engine.*;
import ccaue.engine.Action;
import ccue.engine.Side;
import ccue.engine.PlayerClocks;
import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.util.*;
import javax.swing.*;

/** Player clocks on the side bars (0.1.93): each side's h:mm:ss after the player's name, a click on it pauses and resumes,
 *  the clock flips with the decision; a game without clocks shows none. Writes the bars to <outdir>/clocks-*.png. */
public final class ClocksBarCheck {
  static final class Host implements Controller {
    final Standalone s; final PlayerClocks k = new PlayerClocks("TOP", "BOTTOM"); long now = 0;
    Host(Standalone s) { this.s = s; }
    public Game game() { return s.game(); }
    public boolean canAct(Side x) { return true; }
    public Side viewSide() { return Side.BOTTOM; }
    public void act(Action a) { s.act(a); }
    public void requestUndo() { }
    public void requestOverride(Action a) { s.act(a); }
    public String playerName(Side x) { return x == Side.TOP ? "Alice" : "Bob"; }
    public String clockText(Side x) { return PlayerClocks.format(k.ms(x.name(), now)); }
    public boolean clocksPaused() { return k.paused(); }
    public String clocksPausedBy() { return k.pausedBy(); }
    public void toggleClocks() { if (k.paused()) k.resume(now); else k.pause("Bob", now); }
  }
  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccaue.art", "art"));
    String out = a.length > 0 ? a[0] : null;
    SwingUtilities.invokeAndWait(() -> {
      Game g = new Game(Scenario.parse(Scenarios.text("001")), new Random(2));
      Standalone st = new Standalone(g); st.panel = new GamePanel(st); g.start();
      Host h = new Host(st); GamePanel p = new GamePanel(h); p.setSize(1440, 875); Standalone.layout(p); p.refresh();
      Side first = g.decision().side;
      h.k.waitOn(first.name(), 0); h.now = 2527000;
      GamePanel.StatusBar bar = p.leftBar.s == first ? p.leftBar : p.rightBar, other = bar == p.leftBar ? p.rightBar : p.leftBar;
      paint(bar, out, "running"); paint(other, out, "waiting");
      check(bar.clockArea != null && other.clockArea != null, "both bars show a clock");
      check(h.clockText(first).equals("0:42:07") && h.clockText(first.other()).equals("0:00:00"), "the side waited on runs");
      Point c = new Point(bar.clockArea.x + 4, bar.clockArea.y + 4);
      for (MouseListener ml : bar.getMouseListeners()) ml.mousePressed(new MouseEvent(bar, MouseEvent.MOUSE_PRESSED, 0, 0, c.x, c.y, 1, false));
      check(h.k.paused(), "a click on the clock pauses");
      h.now += 600000; paint(bar, out, "paused");
      check(h.clockText(first).equals("0:42:07"), "paused: the clock stands");
      check(bar.getToolTipText().contains("Bob"), "the hover says who paused");
      for (MouseListener ml : bar.getMouseListeners()) ml.mousePressed(new MouseEvent(bar, MouseEvent.MOUSE_PRESSED, 0, 0, c.x, c.y, 1, false));
      check(!h.k.paused(), "a second click resumes");
      GamePanel q = st.panel; q.setSize(1440, 875); Standalone.layout(q); q.refresh(); paint(q.leftBar, null, null);
      check(q.leftBar.clockArea == null, "no clocks without them");
    });
    System.out.println("CLOCKS BAR OK");
    System.exit(0);
  }
  static void paint(JComponent c, String out, String name) {
    if (c.getWidth() <= 0) c.setSize(560, GamePanel.StatusBar.H);
    BufferedImage im = new BufferedImage(c.getWidth() * 2, c.getHeight() * 2, BufferedImage.TYPE_INT_RGB);
    Graphics2D g = im.createGraphics(); g.scale(2, 2); c.paint(g); g.dispose();
    if (out != null) try { javax.imageio.ImageIO.write(im, "png", new java.io.File(out, "clocks-" + name + ".png")); } catch (Exception e) { throw new RuntimeException(e); }
  }
  static void check(boolean ok, String what) { if (!ok) { System.out.println("FAIL " + what); System.exit(1); } }
}
