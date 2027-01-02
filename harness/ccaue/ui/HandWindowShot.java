package ccaue.ui;
import ccaue.engine.*;
import java.awt.*; import java.awt.image.BufferedImage; import java.io.File; import java.util.Random; import javax.swing.*;
/** Rendered check of the hand in its own window by default (core v0.248.0; Mark, 2 Jan 2027: "a separate hand window should
 *  be the default ... sized just right for the hand size, command cards taking the full width of the window"): a player
 *  who never placed the window opens 002 (five cards) and 001 (six) at 1440x875; the board must take the strip's room, the
 *  window must open once the cards are dealt, hold the Command cards side by side across its width, and the six-card window
 *  must be one card and a gap wider than the five. Then a size the player set must win. Whole-screen pictures in outDir.
 *  Usage: xvfb-run -s "-screen 0 1440x900x24" java -Dccaue.art=art -cp "build/mod:$V/*:out" ccaue.ui.HandWindowShot [outDir]. Prints ALL OK. */
public final class HandWindowShot {
  static int fails, checks;
  static void check(String what, boolean ok) { checks++; System.out.println((ok ? "ok    " : "FAIL  ") + what); if (!ok) fails++; }
  public static void main(String[] a) throws Exception {
    String out = a.length > 0 ? a[0] : null; if (out != null) new File(out).mkdirs();
    Standalone.setArt(System.getProperty("ccaue.art", "art"));
    ViewOptions.setQuiet(ViewOptions.Opt.ANIMATION, false); ViewOptions.setQuiet(ViewOptions.Opt.MOVE_ANIM, false); ViewOptions.setQuiet(ViewOptions.Opt.SOUND, false);
    java.util.prefs.Preferences.userRoot().node("ccaue/handWindow").clear();   // never placed, never sized
    java.util.prefs.Preferences.userRoot().node("ccaue/hand").clear();
    // -Dolddocked=true: a player who docked before the window became the default (core v0.261.2 HandWin.adoptDefault): a
    // saved "docked" and no outDefault marker; the hand must still come out in its window
    if (Boolean.getBoolean("olddocked")) java.util.prefs.Preferences.userRoot().node("ccaue/handWindow").putBoolean("hand.detached", false);
    java.util.prefs.Preferences.userRoot().node("ccaue/logWindow").putBoolean("detached", false);   // the battle log docked, as a new player has it
    int[] widths = new int[2];
    String[] codes = { "002", "001" };
    for (int i = 0; i < codes.length; i++) {
      String code = codes[i];
      GamePanel[] pp = { null }; JFrame[] ff = { null };
      SwingUtilities.invokeAndWait(() -> {
        Game g = new Game(Scenario.parse(Scenarios.all().get(code)), new Random(7));
        Standalone s = new Standalone(g); s.panel = new GamePanel(s); JFrame f = new JFrame(); f.setUndecorated(true); f.setContentPane(s.panel); f.setBounds(0, 0, 1440, 875); f.setVisible(true); Standalone.layout(s.panel);
        g.start(Standalone.startOptions()); s.panel.tourStep = -1; s.panel.refresh();
        pp[0] = s.panel; ff[0] = f;
      });
      GamePanel p = pp[0]; JFrame f = ff[0];
      Thread.sleep(2500);
      final int ii = i;
      SwingUtilities.invokeAndWait(() -> {
        int n = p.handOf(p.hand.handSide()).size();
        String tag = code + " (" + n + " cards)";
        check(tag + ": the hand's layout is its own window", "WINDOW".equals(p.handMode()));
        check(tag + ": the window opened once dealt", p.handWin != null && p.handWin.isShowing());
        if (p.handWin == null) return;
        GamePanel.HandBar h = p.hand; h.paintImmediately(0, 0, h.getWidth(), h.getHeight());
        check(tag + ": the hand is in the window", SwingUtilities.getWindowAncestor(h) == p.handWin);
        check(tag + ": entitled hand " + p.entitledHand(), p.entitledHand() == n);
        int top = h.rects.isEmpty() ? -1 : h.rects.get(0).y; boolean oneRow = h.rects.stream().allMatch(r -> Math.abs(r.y - top) <= 30);
        check(tag + ": the Command cards side by side " + h.rects, h.rects.size() == n && oneRow);
        int used = h.rects.isEmpty() ? 0 : h.rects.get(h.rects.size() - 1).x + h.rects.get(h.rects.size() - 1).width - h.rects.get(0).x;
        check(tag + ": across the full width (cards " + used + " of " + h.getWidth() + " px, card " + (h.rects.isEmpty() ? 0 : h.rects.get(0).width) + "x" + (h.rects.isEmpty() ? 0 : h.rects.get(0).height) + ")", used >= h.getWidth() - 40);
        check(tag + ": the board fills the screen's width (" + p.board().getWidth() + ")", p.board().getWidth() > 900 && p.hand.getParent() != null);
        widths[ii] = p.handWin.getWidth();
        System.out.println(tag + ": window " + p.handWin.getBounds());
      });
      if (out != null) { BufferedImage img = new Robot().createScreenCapture(new Rectangle(0, 0, 1440, 875)); javax.imageio.ImageIO.write(img, "png", new File(out, "ancients-hand-window-" + code + ".png")); }
      SwingUtilities.invokeAndWait(() -> { p.closeWindows(); f.dispose(); });
      Thread.sleep(500);
    }
    // the six-card window one card and a gap wider than the five (core HandStrip.windowSize)
    Dimension d5 = ccue.ui.HandStrip.windowSize(5, 0, GamePanel.HandBar.CW, GamePanel.HandBar.CH, null), d6 = ccue.ui.HandStrip.windowSize(6, 0, GamePanel.HandBar.CW, GamePanel.HandBar.CH, null);
    check("six cards " + widths[1] + " px, five " + widths[0] + " px: one card and a gap wider (" + (d6.width - d5.width) + ")", Math.abs((widths[1] - widths[0]) - (d6.width - d5.width)) <= 2 && widths[1] > widths[0]);
    // a size and place the player set win
    java.util.prefs.Preferences hp = java.util.prefs.Preferences.userRoot().node("ccaue/handWindow");
    hp.putInt("hand.w", 700); hp.putInt("hand.h", 260); hp.putBoolean("hand.sized", true); hp.putInt("hand.x", 200); hp.putInt("hand.y", 500);
    GamePanel[] pp = { null }; JFrame[] ff = { null };
    SwingUtilities.invokeAndWait(() -> {
      Game g = new Game(Scenario.parse(Scenarios.all().get("001")), new Random(7));
      Standalone s = new Standalone(g); s.panel = new GamePanel(s); JFrame f = new JFrame(); f.setUndecorated(true); f.setContentPane(s.panel); f.setBounds(0, 0, 1440, 875); f.setVisible(true); Standalone.layout(s.panel);
      g.start(Standalone.startOptions()); s.panel.tourStep = -1; s.panel.refresh(); pp[0] = s.panel; ff[0] = f;
    });
    Thread.sleep(2500);
    SwingUtilities.invokeAndWait(() -> {
      Window w = pp[0].handWin;
      check("the player's size and place win " + (w == null ? null : w.getBounds()), w != null && w.getWidth() == 700 && w.getHeight() == 260 && w.getX() == 200 && w.getY() == 500);
      pp[0].closeWindows(); ff[0].dispose();
    });
    hp.clear();
    System.out.println(checks + " checks");
    System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
    System.exit(fails == 0 ? 0 : 1);
  }
}
