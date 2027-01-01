package ccaue.ui;
import ccaue.engine.*;
import ccaue.engine.Action;
import java.awt.*; import java.awt.image.BufferedImage; import java.io.File; import java.util.*; import java.util.List; import javax.swing.*;
/** Pictures of Reset and Back in the prompt strip (ordering, moving, battling, after a roll) and of the hand in its own
 *  window ("<army> hand" with the army's band), both hands of a hot-seat game: core v0.180.0 BackReset and HandWindow.
 *  Also checks that pressing Back takes back one step and Reset the phase. Usage: BackResetShot <out prefix> [code] */
public final class BackResetShot {
  static List<BufferedImage> shots = new ArrayList<>();
  static BufferedImage paint(Component c) {
    BufferedImage im = new BufferedImage(c.getWidth() * 2, c.getHeight() * 2, BufferedImage.TYPE_INT_RGB);
    Graphics2D g = im.createGraphics(); g.scale(2, 2); g.setColor(Color.WHITE); g.fillRect(0, 0, c.getWidth(), c.getHeight()); c.printAll(g); g.dispose(); return im;
  }
  static void lay(Component c) { c.doLayout(); if (c instanceof Container) for (Component k : ((Container) c).getComponents()) lay(k); c.validate(); }
  static void strip(GamePanel p, String what) {
    p.refresh(); p.refreshPrompt(); p.revalidate(); lay(SwingUtilities.getWindowAncestor(p));
    StringBuilder b = new StringBuilder();
    collect(p.prompt, b);
    System.out.println("STRIP " + what + ":" + b);
    shots.add(paint(p.prompt));
  }
  static void collect(Component c, StringBuilder b) {
    if (c instanceof JButton && c.isShowing()) b.append(" [").append(((JButton) c).getText()).append(c.isEnabled() ? "" : " (grey)").append(((JButton) c).getToolTipText() == null ? "" : " tip=" + ((JButton) c).getToolTipText().replaceAll("<[^>]+>", "")).append("]");
    if (c instanceof Container) for (Component k : ((Container) c).getComponents()) collect(k, b);
  }
  static JButton find(Component c, String text) {
    if (c instanceof JButton && text.equals(((JButton) c).getText()) && c.isShowing()) return (JButton) c;
    if (c instanceof Container) for (Component k : ((Container) c).getComponents()) { JButton r = find(k, text); if (r != null) return r; }
    return null;
  }
  static void save(String path) throws Exception {
    int w = 0, h = 0; for (BufferedImage b : shots) { w = Math.max(w, b.getWidth()); h += b.getHeight() + 12; }
    BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB); Graphics2D g = out.createGraphics(); g.setColor(new Color(0x888888)); g.fillRect(0, 0, w, h);
    int y = 0; for (BufferedImage b : shots) { g.drawImage(b, 0, y, null); y += b.getHeight() + 12; } g.dispose();
    javax.imageio.ImageIO.write(out, "png", new File(path)); shots.clear();
  }
  static int fails;
  static void check(boolean ok, String what) { System.out.println((ok ? "ok   " : "FAIL ") + what); if (!ok) fails++; }
  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccaue.art", "art"));
    ViewOptions.setQuiet(ViewOptions.Opt.ANIMATION, false); ViewOptions.setQuiet(ViewOptions.Opt.MOVE_ANIM, false); ViewOptions.setQuiet(ViewOptions.Opt.SOUND, false);
    String out = a[0], code = a.length > 1 ? a[1] : "001";
    SwingUtilities.invokeAndWait(() -> { try {
      Game g = new Game(Scenario.parse(Scenarios.all().get(code)), new Random(7));
      Standalone s = new Standalone(g); s.panel = new GamePanel(s); JFrame f = new JFrame(); f.setContentPane(s.panel); f.setSize(1440, 875); f.setVisible(true); Standalone.layout(s.panel);
      GamePanel p = s.panel; g.start(Standalone.startOptions()); p.tourStep = -1;
      RandomPlayer rp = new RandomPlayer(new Random(3));
      Set<String> got = new HashSet<>(); boolean pressed = false; Action lastA = null;
      for (int i = 0; i < 3000 && got.size() < 5 && g.phase() != Game.Phase.OVER; i++) {
        g = s.game(); Decision d = g.decision(); if (d == null) break;
        Action last = lastA;
        String k = null;
        if (d.kind == Decision.Kind.ORDER && last != null && last.type == Action.Type.ORDER) k = "ordering";
        else if (d.kind == Decision.Kind.MOVE && last != null && last.type == Action.Type.MOVE) k = "moving";
        else if (d.kind == Decision.Kind.COMBAT && last != null && g.stepRevealed(g.historySize() - 1)) k = "after a roll";
        else if (d.kind == Decision.Kind.PLAY_CARD) k = "choosing a card";
        if (k != null && got.add(k)) strip(p, k);
        if ("moving".equals(k) && !pressed) {   // Back takes back one step; Reset the rest of the phase
          pressed = true; int n0 = g.historySize();
          JButton back = find(p.prompt, ccue.ui.BackReset.EN.get("ui.panel.backPhase"));
          check(back != null && back.isEnabled(), "Back offered after a move");
          if (back != null) { back.doClick(); check(s.game().historySize() == n0 - 1, "Back took back one step (" + n0 + " -> " + s.game().historySize() + ")"); }
          p.refresh(); p.refreshPrompt();
          JButton reset = find(p.prompt, "Reset");
          if (reset != null && reset.isEnabled()) { reset.doClick(); Game h = s.game(); check(h.phase() != Game.Phase.MOVE || h.historySize() < n0 - 1, "Reset took back the phase (" + h.historySize() + ", " + h.phase() + ")"); }
          lastA = null; g = s.game(); p.refresh(); p.refreshPrompt(); continue;
        }
        lastA = rp.choose(g); g.apply(lastA);
      }
      save(out + "-strip.png");
      check(find(p, "Un-order") == null, "no Un-order button");
      // the hand in its own window, each side in turn
      p.detachHandForTest();
      for (int side = 0; side < 2; side++) {
        p.pinnedHand = side == 0 ? ccue.engine.Side.BOTTOM : ccue.engine.Side.TOP; p.pinnedTurn = s.game().turn();
        p.handWin.setSize(760, 230); lay(p.handWin); p.hand.paintImmediately(0, 0, p.hand.getWidth(), p.hand.getHeight()); lay(p.handWin);
        System.out.println("HANDWIN title=" + ((JDialog) p.handWin).getTitle() + " border=" + ((JComponent) ((JDialog) p.handWin).getContentPane()).getBorder());
        BufferedImage im = new BufferedImage(((JDialog) p.handWin).getContentPane().getWidth() * 2, ((JDialog) p.handWin).getContentPane().getHeight() * 2 + 60, BufferedImage.TYPE_INT_RGB);
        Graphics2D gr = im.createGraphics(); gr.setColor(new Color(0xe8e8e8)); gr.fillRect(0, 0, im.getWidth(), 60);
        gr.setColor(Color.DARK_GRAY); gr.setFont(new Font("SansSerif", Font.PLAIN, 26)); gr.drawString(((JDialog) p.handWin).getTitle(), (im.getWidth() - gr.getFontMetrics().stringWidth(((JDialog) p.handWin).getTitle())) / 2, 40);
        gr.translate(0, 60); gr.scale(2, 2); ((JDialog) p.handWin).getContentPane().printAll(gr); gr.dispose();
        shots.add(im);
      }
      save(out + "-hand.png");
      f.dispose();
    } catch (Exception e) { throw new RuntimeException(e); } });
    System.out.println(fails == 0 ? "BACKRESET OK" : "BACKRESET FAILED " + fails);
    System.exit(fails == 0 ? 0 : 1);
  }
}
