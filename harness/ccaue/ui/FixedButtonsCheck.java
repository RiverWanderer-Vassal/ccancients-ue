// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;

import ccaue.engine.*;
import java.awt.*;
import java.util.*;
import java.util.List;
import javax.swing.*;

/**
 * Core standard "Fixed buttons" (Mark, 30 Dec 2026: "in dialogues within the strip, a button does not alter it's position
 * between presses ... An example is the objectives tour"): every scenario's battlefield tour is stepped page by page,
 * right- and left-handed, before the battle and during it, with core FixedButtons.moved; any button that moves fails.
 * Then random games are played through the interface: within one run of the same question no answer may move (a new
 * answer or a wider one lays the run out afresh, counted and listed, not failed).
 *   bash tools/dev_build.sh; javac -cp "build/mod:$V/*" -d /tmp/fb harness/ccaue/ui/FixedButtonsCheck.java
 *   xvfb-run -a java -Dccaue.art=art -cp "/tmp/fb:build/mod:$V/*" ccaue.ui.FixedButtonsCheck [games, default 30] [steps, default 120]
 */
public final class FixedButtonsCheck {
  static final List<String> moved = new ArrayList<>();
  static final Map<String, Integer> fresh = new TreeMap<>();
  static int tours, pages, runs, presses;
  static String widths(Map<String, Rectangle> m) { StringBuilder b = new StringBuilder(); for (Map.Entry<String, Rectangle> e : m.entrySet()) b.append(e.getValue().width).append(' '); return b.toString(); }
  static String labels(Object fb) { try { java.lang.reflect.Field f = fb.getClass().getDeclaredField("places"); f.setAccessible(true); StringBuilder b = new StringBuilder(); for (Object pl : ((Map<?, ?>) f.get(fb)).values()) { java.lang.reflect.Field l = pl.getClass().getDeclaredField("labels"); l.setAccessible(true); b.append(l.get(pl)); } return b.toString(); } catch (Exception e) { return e.toString(); } }
  static String texts(java.awt.Container c) { StringBuilder b = new StringBuilder(); for (java.awt.Component x : c.getComponents()) if (x instanceof javax.swing.JButton) { javax.swing.JButton j = (javax.swing.JButton) x; b.append("[").append(j.getText()).append(" icon=").append(j.getIcon() != null).append(" pref=").append(j.getPreferredSize().width).append("]"); } return b.toString(); }
  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccaue.art", "art"));
    ViewOptions.setQuiet(ViewOptions.Opt.ANIMATION, false); ViewOptions.setQuiet(ViewOptions.Opt.MOVE_ANIM, false); ViewOptions.setQuiet(ViewOptions.Opt.SOUND, false);
    ViewOptions.setQuiet(ViewOptions.Opt.CHOICE_BUBBLE, Boolean.getBoolean("bubble"));   // -Dbubble=true: the unit's answers beside it (core ChoiceBubble.Held)
    int games = a.length > 0 ? Integer.parseInt(a[0]) : 30, steps = a.length > 1 ? Integer.parseInt(a[1]) : 120;
    int W = 1440, H = 875;
    List<String> codes = new ArrayList<>();
    for (Map.Entry<String, String> e : Scenarios.all().entrySet()) if (Scenario.parse(e.getValue()).ready()) codes.add(e.getKey());
    Collections.sort(codes);
    // every tour, both hands, set out and after the first action
    if (Boolean.getBoolean("noTours")) codes.clear(); else codes.addAll(Collections.emptyList());
    List<String> all = new ArrayList<>(codes); if (all.isEmpty()) for (Map.Entry<String, String> e : Scenarios.all().entrySet()) if (Scenario.parse(e.getValue()).ready()) all.add(e.getKey());
    for (String code : codes) for (boolean left : new boolean[] { false, true }) for (boolean started : new boolean[] { false, true }) {
      SwingUtilities.invokeAndWait(() -> {
        try {
          GamePanel.answersLeft = left;
          Game g = new Game(Scenario.parse(Scenarios.all().get(code)), new Random(code.hashCode()));
          Standalone s = new Standalone(g); s.panel = new GamePanel(s); JFrame f = WrapCheck.shown(s.panel, W, H); Standalone.layout(s.panel);
          GamePanel p = s.panel; p.placeAnswers();
          g.start(Standalone.startOptions());
          if (started) g.apply(new RandomPlayer(new Random(1)).choose(g));
          int n = p.tourSteps(g).size();
          List<Runnable> st = new ArrayList<>();
          for (int k = 0; k < n; k++) { final int kk = k; st.add(() -> { p.tourStep = kk; p.refreshPrompt(); }); }
          // and back again, page by page
          for (int k = n - 2; k >= 0; k--) { final int kk = k; st.add(() -> { p.tourStep = kk; p.refreshPrompt(); }); }
          tours++; pages += st.size();
          for (String m : ccue.ui.FixedButtons.moved(p.fixed, 600, st)) moved.add(code + (left ? " left" : "") + (started ? " in battle" : " set out") + ": " + m);
          f.dispose();
        } catch (RuntimeException ex) { moved.add("FAIL " + code + ": " + ex); ex.printStackTrace(System.out); }
      });
    }
    GamePanel.answersLeft = false;
    // the game's own questions
    Collections.sort(all); codes.clear(); codes.addAll(all);
    Collections.shuffle(codes, new Random(7));
    for (String code : codes.subList(0, Math.min(games, codes.size()))) {
      SwingUtilities.invokeAndWait(() -> {
        Game g = new Game(Scenario.parse(Scenarios.all().get(code)), new Random(code.hashCode()));
        Standalone s = new Standalone(g); s.panel = new GamePanel(s); JFrame f = WrapCheck.shown(s.panel, W, H); Standalone.layout(s.panel);
        RandomPlayer rp = new RandomPlayer(new Random(code.hashCode() + 1));
        GamePanel p = s.panel;
        try {
          g.start(Standalone.startOptions()); p.refresh();
          String lastRun = null, lastDialogue = null; Map<String, Rectangle> at = new HashMap<>();
          for (int i = 0; i < steps && g.phase() != Game.Phase.OVER; i++) {
            p.refreshPrompt(); p.fixed.setSize(900, Math.max(ccue.ui.PromptKit.HEIGHT + 4, p.fixed.getPreferredSize().height)); p.fixed.doLayout();
            String run = p.runName(), dia = p.fixed.dialogue(); Map<String, Rectangle> now = p.fixed.places(); presses++;
            if (!run.equals(lastRun)) { runs++; at = new HashMap<>(now); }
            else if (!Objects.equals(dia, lastDialogue) && !at.isEmpty()) { String k = run.replaceAll(":(TOP|BOTTOM):", ":").replaceAll(":(true|false)$", ""); fresh.merge(k, 1, Integer::sum); if (fresh.get(k) <= 3) System.out.println("RELAY " + k + " " + at.keySet() + " -> " + now.keySet() + " widths " + widths(at) + " -> " + widths(now));
              for (Map.Entry<String, Rectangle> e : now.entrySet()) { Rectangle was = at.get(e.getKey()); if (was != null && was.x != e.getValue().x) moved.add(code + " step " + g.historySize() + " " + run + " (new answer): " + e.getKey() + " moved " + was.x + " -> " + e.getValue().x); }
              at = new HashMap<>(now); }
            else for (Map.Entry<String, Rectangle> e : now.entrySet()) {
              Rectangle was = at.get(e.getKey());
              if (was != null && (was.x != e.getValue().x || was.width != e.getValue().width)) moved.add(code + " step " + g.historySize() + " " + run + ": " + e.getKey() + " moved " + was.x + " -> " + e.getValue().x + " texts " + texts(p.fixed) + " labels " + labels(p.fixed));
            }
            lastRun = run; lastDialogue = dia;
            g.apply(rp.choose(g)); p.refresh();
          }
        } catch (RuntimeException ex) { moved.add("FAIL " + code + ": " + ex); ex.printStackTrace(System.out); }
        f.dispose();
      });
    }
    System.out.println("FIXED BUTTONS: " + tours + " tours, " + pages + " pages; " + presses + " questions in " + runs + " runs");
    for (Map.Entry<String, Integer> e : fresh.entrySet()) System.out.println("RELAID " + e.getKey() + " x" + e.getValue() + " (a new or wider answer)");
    for (String m : moved) System.out.println("MOVED " + m);
    for (String m : ccue.ui.FixedButtons.drift()) { System.out.println("DRIFT " + m); moved.add(m); }   // core's own watch (v0.174.0)
    System.out.println(moved.isEmpty() ? "FIXED OK" : "FIXED FAIL");
    System.exit(moved.isEmpty() ? 0 : 1);
  }
}
