// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;

import ccaue.engine.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.*;
import javax.swing.*;

/**
 * Core standard "Wrap, never truncate" (Mark, 25 Nov 2026): no on-screen message, status line, label or caption is cut
 * short. At the benchmark size (1440 x 875, -Dccaue.w/-Dccaue.h) this shows the scenario browser on every scenario, then
 * plays random games through the interface, drawing the whole screen after every step; it fails on any Swing label or
 * button whose text Swing would cut ("...") and on any painted text TextFit.cut records (a place with no room to grow).
 *   bash tools/dev_build.sh; javac -cp "build/mod:$V/*" -d /tmp/h harness/ccaue/ui/WrapCheck.java
 *   xvfb-run -a java -Dccaue.art=art -cp "/tmp/h:build/mod:$V/*" ccaue.ui.WrapCheck [steps per game, default 80] [games, default 40]
 */
public final class WrapCheck {
  static final Map<String, String> found = new TreeMap<>();
  static int screens;
  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccaue.art", "art"));
    ViewOptions.setQuiet(ViewOptions.Opt.ANIMATION, false); ViewOptions.setQuiet(ViewOptions.Opt.MOVE_ANIM, false); ViewOptions.setQuiet(ViewOptions.Opt.SOUND, false);
    int steps = a.length > 0 ? Integer.parseInt(a[0]) : 80, games = a.length > 1 ? Integer.parseInt(a[1]) : 40;
    int W = Integer.getInteger("ccaue.w", 1440), H = Integer.getInteger("ccaue.h", 875);
    BufferedImage im = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
    { // TextFit.lines keeps every word: the lines joined give the text back, none wider than asked unless one letter is
      FontMetrics fm = im.createGraphics().getFontMetrics(new Font("SansSerif", Font.BOLD, 13)); Random r = new Random(1);
      String words = "Roman Army Commander: Publius Decius Mus/Titus Manlius Imperiosus 1 Hit, 2 flags: retreat Ἀλέξανδρος Hasdrubal-Barca Antiochus III supercalifragilisticexpialidocious";
      String[] ws = words.split(" ");
      for (int i = 0; i < 3000; i++) {
        StringBuilder b = new StringBuilder(); int n = 1 + r.nextInt(14); for (int k = 0; k < n; k++) b.append(k > 0 ? " " : "").append(ws[r.nextInt(ws.length)]);
        String t = b.toString(); int w = 20 + r.nextInt(400);
        java.util.List<String> ls = TextFit.lines(fm, t, w);
        String back = String.join(" ", ls).replace("/ ", "/").replace("- ", "-");
        boolean same = back.replace(" ", "").equals(t.replace(" ", ""));
        for (String l : ls) if (fm.stringWidth(l) > w && l.length() > 1) same = false;
        if (!same) { found.put("TextFit.lines lost or overran text at width " + w, t + " -> " + ls); break; }
      }
    }
    // the browser, each scenario chosen in turn
    ScenarioBrowser[] bh = new ScenarioBrowser[1]; JFrame[] fr = new JFrame[1];
    SwingUtilities.invokeAndWait(() -> { bh[0] = new ScenarioBrowser(Scenarios.all().values(), null, Collections.emptySet(), "wrap", (x, y) -> {}); fr[0] = shown(bh[0], W, H); lay(bh[0]); });
    ScenarioBrowser b = bh[0];
    for (Scenario s : new ArrayList<>(b.all)) {   // the events a choice queues (a label's new height) run before it is looked at, as live
      SwingUtilities.invokeAndWait(() -> { b.select(s); lay(b); });
      SwingUtilities.invokeAndWait(() -> lay(b));
      SwingUtilities.invokeAndWait(() -> { lay(b); look(b, im, "browser " + s.code); });
    }
    SwingUtilities.invokeAndWait(() -> fr[0].dispose());
    // games
    java.util.List<String> codes = new ArrayList<>();
    for (Map.Entry<String, String> e : Scenarios.all().entrySet()) if (Scenario.parse(e.getValue()).ready()) codes.add(e.getKey());
    Collections.shuffle(codes, new Random(5));
    for (String code : codes.subList(0, Math.min(games, codes.size()))) {
      SwingUtilities.invokeAndWait(() -> {
        Game g = new Game(Scenario.parse(Scenarios.all().get(code)), new Random(code.hashCode()));
        Standalone s = new Standalone(g); s.panel = new GamePanel(s); JFrame f = shown(s.panel, W, H); Standalone.layout(s.panel);
        RandomPlayer rp = new RandomPlayer(new Random(code.hashCode() + 1));
        try {
          g.start(Standalone.startOptions()); lay(s.panel); s.panel.refresh(); lay(s.panel); look(s.panel, im, code + " start");
          for (int i = 0; i < steps && g.phase() != Game.Phase.OVER; i++) {
            Decision d = g.decision();
            if ((d.kind == Decision.Kind.MOVE || d.kind == Decision.Kind.COMBAT) && !d.pieces.isEmpty()) s.panel.board.selected = d.pieces.get(0);
            s.panel.refreshPrompt(); lay(s.panel); look(s.panel, im, code + " step " + g.historySize() + " " + d.kind);
            s.panel.board.selected = null;
            g.apply(rp.choose(g)); s.panel.refresh(); lay(s.panel);
            look(s.panel, im, code + " step " + g.historySize());
          }
        } catch (RuntimeException ex) { System.out.println("UI FAIL " + code + ": " + ex); ex.printStackTrace(System.out); found.put("UI FAIL " + code, ex.toString()); }
        f.dispose();
      });
    }
    System.out.println("WRAP CHECK: " + screens + " screens drawn at " + W + "x" + H + ", " + found.size() + " texts cut");
    for (Map.Entry<String, String> e : found.entrySet()) System.out.println("CUT " + e.getKey() + "   [first seen: " + e.getValue() + "]");
    System.out.println(found.isEmpty() ? "WRAP OK" : "WRAP FAIL");
    System.exit(found.isEmpty() ? 0 : 1);
  }
  static void look(JComponent c, BufferedImage im, String where) {
    TextFit.CUTS.clear();
    Graphics2D gr = im.createGraphics(); c.printAll(gr); gr.dispose(); screens++;
    for (String s : TextFit.scan(c)) found.putIfAbsent(s, where);
    synchronized (TextFit.CUTS) { for (String s : TextFit.CUTS) found.putIfAbsent("painted " + s, where); }
  }
  /** In a real window (xvfb), as live: Swing lays out only what can be shown, so a label that grows to its wrapped
   *  height is honoured only there. */
  static JFrame shown(JComponent c, int w, int h) {
    JFrame f = new JFrame(); f.setUndecorated(true); f.setContentPane(c); f.setSize(w, h); f.setVisible(true); f.validate(); return f;
  }
  static void lay(Component c) { lay1(c); lay1(c); }   // twice: a label that wraps asks for its height once it knows its width
  static void lay1(Component c) { c.doLayout(); if (c instanceof Container) for (Component k : ((Container) c).getComponents()) lay1(k); c.validate(); }
}
