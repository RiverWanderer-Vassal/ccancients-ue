package ccaue.ui;
import ccaue.engine.*;
import java.awt.*; import java.awt.image.BufferedImage; import java.io.File; import java.util.Random; import javax.swing.*;
/** Rendered check of the hand strip in every layout (core HandStrip v0.221.0 with HandWin v0.220.0; Mark, 1 Jan 2027: "do
 *  make the hand window / panel handling absolutely core for CCUE"): Above the battlefield, Below the battlefield and the
 *  Column at 1024x700, 1440x875 and 2560x1400, a standard battle and an Epic one, the battlefield both ways round (the
 *  column from the top and from the bottom); then the hand's window, opened from the detach button, at its smallest, as
 *  opened and large, and closed again. Fails when core's problems() is not empty, the button is missing or off the strip,
 *  a card is drawn off the strip, or the window does not open, fit or give the hand back.
 *  Usage: xvfb-run java -cp "build/mod:$V/*:out" ccaue.ui.HandStripCheck [outDir]. Prints ALL OK. */
public final class HandStripCheck {
  static int fails, checks;
  static void check(String what, boolean ok) { checks++; if (!ok) { fails++; System.out.println("FAIL " + what); } }
  public static void main(String[] a) throws Exception {
    String out = a.length > 0 ? a[0] : null; if (out != null) new File(out).mkdirs();
    Standalone.setArt(System.getProperty("ccaue.art", "art"));
    ViewOptions.setQuiet(ViewOptions.Opt.ANIMATION, false); ViewOptions.setQuiet(ViewOptions.Opt.MOVE_ANIM, false); ViewOptions.setQuiet(ViewOptions.Opt.SOUND, false);
    for (String code : System.getProperty("scens", "001,EPIC01").split(",")) {
      java.util.prefs.Preferences.userRoot().node("ccaue/handWindow").clear();   // a window the player never sized
      java.util.prefs.Preferences.userRoot().node("ccaue/handWindow").putBoolean("hand.detached", false); java.util.prefs.Preferences.userRoot().node("ccaue/handWindow").putBoolean("hand.outDefault", true);   // docked by the player (the window is the default from core v0.248.0: HandWindowShot)
      java.util.prefs.Preferences.userRoot().node("ccaue/hand").remove("colW");
      GamePanel[] pp = { null }; JFrame[] ff = { null };
      SwingUtilities.invokeAndWait(() -> {
        Game g = new Game(Scenario.parse(Scenarios.all().get(code)), new Random(7));
        Standalone s = new Standalone(g); s.panel = new GamePanel(s); JFrame f = new JFrame(); f.setContentPane(s.panel); f.setBounds(0, 0, 1440, 875); f.setVisible(true); Standalone.layout(s.panel);
        g.start(Standalone.startOptions()); s.panel.tourStep = -1; s.panel.refresh();
        pp[0] = s.panel; ff[0] = f;
      });
      GamePanel p = pp[0]; JFrame f = ff[0];
      for (Dimension size : new Dimension[] { new Dimension(1440, 875), new Dimension(1024, 700), new Dimension(2560, 1400) })
        for (String layout : new String[] { "BAND", "ROW", "COLUMN" })
          for (boolean flip : new boolean[] { false, true }) {
            SwingUtilities.invokeAndWait(() -> { f.setSize(size); ViewOptions.setHandLayout(layout); p.board().setFlipped(flip); p.placed = null; p.placeHands(); p.refresh(); p.revalidate(); });
            Thread.sleep(400);
            SwingUtilities.invokeAndWait(() -> {
              p.revalidate(); f.validate();
              GamePanel.HandBar h = p.hand; h.paintImmediately(0, 0, h.getWidth(), h.getHeight());
              String tag = code + " " + layout + (flip ? " flipped " : " ") + size.width + "x" + size.height + " (strip " + h.getWidth() + "x" + h.getHeight() + ", " + h.rects.size() + " cards)";
              check(tag + ": the hand is showing", h.isShowing());
              check(tag + ": no strip", h.strip != null);
              if (h.strip == null) return;
              check(tag + ": " + h.strip.problems(), h.strip.problems().isEmpty());
              Rectangle strip = new Rectangle(0, 0, h.getWidth(), h.getHeight());
              check(tag + ": the detach button", h.winR != null && strip.contains(h.winR));
              for (Rectangle r : h.rects) check(tag + ": card drawn off the strip " + r, r.x >= 0 && r.getMaxX() <= h.getWidth() + 8 && r.y >= 0 && r.getMaxY() <= h.getHeight());
              check(tag + ": a card under the button", h.winR == null || h.rects.stream().noneMatch(r -> r.intersects(h.winR)));
              if (out != null) try { javax.imageio.ImageIO.write(BackResetShot.paint(p), "png", new File(out, code + "-" + layout + (flip ? "-flipped-" : "-") + size.width + "x" + size.height + ".png")); } catch (Exception e) { throw new RuntimeException(e); }
            });
          }
      // the window, from the detach button on the band
      SwingUtilities.invokeAndWait(() -> { f.setSize(1440, 875); p.board().setFlipped(false); ViewOptions.setHandLayout("BAND"); p.placed = null; p.placeHands(); p.refresh(); p.revalidate(); f.validate(); });
      Thread.sleep(300);
      SwingUtilities.invokeAndWait(() -> { GamePanel.HandBar h = p.hand; h.paintImmediately(0, 0, h.getWidth(), h.getHeight()); if (h.winR != null) h.press(new Point(h.winR.x + 4, h.winR.y + 4), 1); });
      Thread.sleep(1200);
      for (Dimension ws : new Dimension[] { null, new Dimension(320, 140), new Dimension(1400, 520) }) {
        if (ws != null) { SwingUtilities.invokeAndWait(() -> { if (p.handWin != null) p.handWin.setSize(ws); }); Thread.sleep(500); }
        SwingUtilities.invokeAndWait(() -> {
          String tag = code + " window" + (ws == null ? " as opened" : " " + ws.width + "x" + ws.height);
          check(tag + ": opened from the button", p.handWin != null && p.handWin.isShowing());
          if (p.handWin == null) return;
          p.handWin.validate();
          GamePanel.HandBar h = p.hand; h.paintImmediately(0, 0, h.getWidth(), h.getHeight());
          check(tag + ": the hand is in the window", SwingUtilities.getWindowAncestor(h) == p.handWin);
          check(tag + ": " + (h.strip == null ? "no strip" : h.strip.kind + " " + h.strip.problems()), h.strip != null && h.strip.kind == ccue.ui.HandStrip.Kind.WINDOW && h.strip.problems().isEmpty());
          check(tag + ": no detach button in the window", h.winR == null);
          for (Rectangle r : h.rects) check(tag + ": card off the window " + r, new Rectangle(0, 0, h.getWidth(), h.getHeight()).contains(r));
          if (ws == null) { Dimension fit = ccue.ui.HandStrip.windowSize(p.entitledHand(), 0, GamePanel.HandBar.CW, GamePanel.HandBar.CH, null);   // sized just right for the hand (core v0.248.0)
            check(tag + ": sized for the hand " + p.handWin.getSize() + " (" + fit + ")", Math.abs(p.handWin.getWidth() - fit.width) <= 24 && Math.abs(p.handWin.getHeight() - fit.height) <= 40); }
          String t = p.handWin instanceof Frame ? ((Frame) p.handWin).getTitle() : ((Dialog) p.handWin).getTitle();
          check(tag + ": title names the army: " + t, t != null && !t.isEmpty());
          if (out != null) try { javax.imageio.ImageIO.write(BackResetShot.paint(h), "png", new File(out, code + "-WINDOW" + (ws == null ? "" : "-" + ws.width + "x" + ws.height) + ".png")); } catch (Exception e) { throw new RuntimeException(e); }
        });
      }
      SwingUtilities.invokeAndWait(() -> { if (p.handWin != null) p.handWin.dispatchEvent(new java.awt.event.WindowEvent(p.handWin, java.awt.event.WindowEvent.WINDOW_CLOSING)); });
      Thread.sleep(600);
      // core v0.230.0 (Mark, 1 Jan 2027, 11:12 and 11:17): closing only closes (the hand is not docked again); the hand icon
      // or Escape opens it again, Escape closes it again; only a Shift-drag (dock) puts it back in a layout
      SwingUtilities.invokeAndWait(() -> {
        check(code + " window closed: the hand not docked again", p.handWin == null && p.handCore.closedByPlayer() && "WINDOW".equals(p.handMode()) && SwingUtilities.getWindowAncestor(p.hand) != f);
        GamePanel.StatusBar bar = p.leftBar.cardArea != null ? p.leftBar : p.rightBar;   // the hand icon with its card count
        check(code + " the hand icon drawn", bar.cardArea != null);
        if (bar.cardArea != null) { java.awt.Point c = new java.awt.Point((int) bar.cardArea.getCenterX(), (int) bar.cardArea.getCenterY());
          for (java.awt.event.MouseListener ml : bar.getMouseListeners()) ml.mousePressed(new java.awt.event.MouseEvent(bar, java.awt.event.MouseEvent.MOUSE_PRESSED, System.currentTimeMillis(), 0, c.x, c.y, 1, false)); }
      });
      Thread.sleep(600);
      SwingUtilities.invokeAndWait(() -> { check(code + " hand icon: the window open again", p.handWin != null && p.handWin.isShowing()); p.escapeHand(); });
      Thread.sleep(600);
      SwingUtilities.invokeAndWait(() -> { check(code + " Escape: closed", p.handWin == null && "WINDOW".equals(p.handMode())); p.escapeHand(); });
      Thread.sleep(600);
      SwingUtilities.invokeAndWait(() -> { check(code + " Escape: the window open again", p.handWin != null && p.handWin.isShowing()); p.escapeHand(); });
      Thread.sleep(600);
      SwingUtilities.invokeAndWait(() -> { check(code + " Escape again: closed, still not docked", p.handWin == null && "WINDOW".equals(p.handMode())); p.handCore().dock("BAND"); });
      Thread.sleep(600);
      SwingUtilities.invokeAndWait(() -> {
        check(code + " docked: hand back on the band", p.handWin == null && SwingUtilities.getWindowAncestor(p.hand) == f && !p.handCore.away());
        check(code + " docked: not wanted out next time", !java.util.prefs.Preferences.userRoot().node("ccaue/handWindow").getBoolean("hand.detached", true));
        f.dispose();
      });
    }
    System.out.println(checks + " checks");
    System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
    System.exit(fails == 0 ? 0 : 1);
  }
}
