// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;

import ccaue.engine.*;
import java.util.*;
import java.util.List;
import javax.swing.*;

/**
 * Core standards row "The prompt's question never lies under its answers" (core v0.259.0, register promptWrap.check): the
 * real game screen in a window at each of core's BrowserFrame.CHECK_SIZES (1440x875, 1280x700), in German and French
 * (the longest) and English, plays random games through the interface and, at every question, lays the prompt strip out
 * and fails on core PromptWrap.overlaps (the question under an answer, or cut). Run it twice: as it is, and with
 * -Dmac=true (core's macFonts), each in a fresh Java.
 *   bash tools/dev_build.sh; javac -cp "build/mod:$V/*" -d /tmp/h harness/ccaue/ui/PromptWrapCheck.java
 *   xvfb-run -a -s "-screen 0 1600x1000x24" java -Dccaue.art=art -cp "/tmp/h:build/mod:$V/*" ccaue.ui.PromptWrapCheck [steps, default 120]
 *   ... and again with -Dmac=true. Prints PROMPT WRAP OK, or each fault and PROMPT WRAP FAIL.
 */
public final class PromptWrapCheck {
  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccaue.art", "art"));
    ViewOptions.setQuiet(ViewOptions.Opt.ANIMATION, false); ViewOptions.setQuiet(ViewOptions.Opt.MOVE_ANIM, false); ViewOptions.setQuiet(ViewOptions.Opt.SOUND, false);
    boolean mac = Boolean.getBoolean("mac");
    if (mac) SwingUtilities.invokeAndWait(ccue.ui.BrowserFrame::macFonts);
    int steps = a.length > 0 ? Integer.parseInt(a[0]) : 120;
    String[] codes = System.getProperty("codes", "001,EPIC01,JB21").split(",");
    String[] langs = System.getProperty("langs", "de,fr,en").split(",");
    Map<String, String> found = new TreeMap<>();
    int[] looks = { 0 };
    for (String lang : langs) for (int[] size : ccue.ui.BrowserFrame.CHECK_SIZES) for (String code : codes) {
      I18n.setLanguage(lang);
      String at = lang + " " + size[0] + "x" + size[1] + (mac ? " Mac fonts" : "") + " " + code;
      SwingUtilities.invokeAndWait(() -> {
        Game g = new Game(Scenario.parse(Scenarios.all().get(code)), new Random(code.hashCode() + lang.hashCode()));
        Standalone s = new Standalone(g); s.panel = new GamePanel(s);
        JFrame f = new JFrame(); f.setUndecorated(true); f.setContentPane(s.panel); f.setSize(size[0], size[1]); f.setVisible(true); f.validate();
        Standalone.layout(s.panel);
        RandomPlayer rp = new RandomPlayer(new Random(code.hashCode() + 7));
        try {
          g.start(Standalone.startOptions()); s.panel.refresh(); look(s.panel, f, at + " start", found); looks[0]++;
          for (int i = 0; i < steps && g.phase() != Game.Phase.OVER; i++) {
            Decision d = g.decision();
            if ((d.kind == Decision.Kind.MOVE || d.kind == Decision.Kind.COMBAT) && !d.pieces.isEmpty()) s.panel.board.selected = d.pieces.get(0);
            s.panel.refreshPrompt(); look(s.panel, f, at + " step " + g.historySize() + " " + d.kind, found); looks[0]++;
            s.panel.board.selected = null;
            g.apply(rp.choose(g)); s.panel.refresh();
          }
        } catch (RuntimeException ex) { found.put("UI FAIL " + at + ": " + ex, at); ex.printStackTrace(System.out); }
        f.dispose();
      });
    }
    System.out.println("PROMPT WRAP: " + looks[0] + " prompts laid out (" + String.join(",", langs) + "; " + String.join(",", codes) + (mac ? "; Mac fonts" : "") + "), " + found.size() + " faults");
    for (Map.Entry<String, String> e : found.entrySet()) System.out.println("FAULT " + e.getKey() + "   [first seen: " + e.getValue() + "]");
    System.out.println(found.isEmpty() ? "PROMPT WRAP OK" : "PROMPT WRAP FAIL");
    System.exit(found.isEmpty() ? 0 : 1);
  }
  /** The strip laid out as live (the window validated twice: a question that wraps asks for its height once it knows its
   *  width), then core's check. */
  static void look(GamePanel p, JFrame f, String where, Map<String, String> found) {
    f.validate(); p.wrapPrompt(); f.validate(); f.validate();
    List<String> faults = ccue.ui.PromptWrap.overlaps(p.prompt, p.promptText);
    String q = p.promptText.getText() == null ? "" : p.promptText.getText().replaceAll("<[^>]*>", " ").replaceAll("\\s+", " ").trim();
    if (q.length() > 60) q = q.substring(0, 60) + "…";
    for (String x : faults) found.putIfAbsent(x + " (\"" + q + "\")", where);
  }
}
