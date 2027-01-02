// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;

import ccaue.engine.*;
import java.awt.*;
import java.util.*;
import java.util.List;
import javax.swing.*;

/**
 * Core standards row "Scenario browser: nothing cut off in any play mode" (core v0.258.0, register browserFrame.check):
 * the real ScenarioBrowser in a window at each of core's BrowserFrame.CHECK_SIZES (1440x875, 1280x700), with a two-army
 * battle, an Epic battle and the four-army Philippi chosen, in English, German and French; core BrowserFrame.walkModes
 * presses every play choice and lists anything cut off. Run it twice: once as it is, once with -Dmac=true (core's
 * macFonts, the fonts about 12% larger as the Mac draws them), each in a fresh Java.
 *   bash tools/dev_build.sh; javac -cp "build/mod:$V/*" -d /tmp/h harness/ccaue/ui/BrowserFrameCheck.java
 *   xvfb-run -a -s "-screen 0 1600x1000x24" java -Dccaue.art=art -cp "/tmp/h:build/mod:$V/*" ccaue.ui.BrowserFrameCheck
 *   ... and again with -Dmac=true. Prints BROWSER FRAME OK, or each fault and BROWSER FRAME FAIL.
 */
public final class BrowserFrameCheck {
  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccaue.art", "art"));
    boolean mac = Boolean.getBoolean("mac");
    if (mac) SwingUtilities.invokeAndWait(ccue.ui.BrowserFrame::macFonts);
    ScenarioBrowser.onJoin = () -> { }; ScenarioBrowser.onOpen = () -> { }; ScenarioBrowser.onNewScenario = c -> { };
    String[] codes = System.getProperty("codes", "001,EPIC01,JB21").split(",");
    String[] langs = System.getProperty("langs", "en,de,fr").split(",");
    Map<String, String> found = new TreeMap<>();
    int walks = 0;
    for (String lang : langs) for (int[] size : ccue.ui.BrowserFrame.CHECK_SIZES) {
      I18n.setLanguage(lang);
      ScenarioBrowser[] bh = new ScenarioBrowser[1]; JFrame[] fr = new JFrame[1];
      SwingUtilities.invokeAndWait(() -> {
        bh[0] = new ScenarioBrowser(Scenarios.all().values(), null, Collections.emptySet(), "check", (x, y) -> { });
        JFrame f = new JFrame(); f.setUndecorated(true); f.setContentPane(bh[0]); f.setSize(size[0], size[1]); f.setVisible(true); f.validate(); fr[0] = f;
      });
      ScenarioBrowser b = bh[0];
      for (String code : codes) {
        Scenario s = null; for (Scenario x : b.all) if (x.code.equals(code)) s = x;
        if (s == null) { found.put("scenario " + code + " is not in the browser", lang); continue; }
        Scenario chosen = s;
        SwingUtilities.invokeAndWait(() -> { b.select(chosen); fr[0].validate(); });
        SwingUtilities.invokeAndWait(() -> fr[0].validate());   // the rows that wrap get their height at the new width (core Column)
        SwingUtilities.invokeAndWait(() -> fr[0].validate());
        String where = lang + " " + size[0] + "x" + size[1] + (mac ? " Mac fonts" : "") + " " + code;
        List<String> f = new ArrayList<>();
        SwingUtilities.invokeAndWait(() -> f.addAll(ccue.ui.BrowserFrame.walkModes(b, b.start)));
        // a mode's press may queue the second layout of a wrapping row: walk once more after it has run
        SwingUtilities.invokeAndWait(() -> fr[0].validate());
        SwingUtilities.invokeAndWait(() -> { f.clear(); f.addAll(ccue.ui.BrowserFrame.walkModes(b, b.start)); });
        walks++;
        for (String x : f) found.putIfAbsent(x, where);
      }
      SwingUtilities.invokeAndWait(() -> fr[0].dispose());
    }
    // Recently played (core recent.check, v0.262.0): with another filter set, the list shows exactly RecentlyPlayed.shown
    java.io.File rf = java.io.File.createTempFile("ccaue-recent", ".txt"); rf.delete();
    ccue.ui.RecentlyPlayed rp = new ccue.ui.RecentlyPlayed(rf); long t0 = System.currentTimeMillis() - 30L * 86400000L;
    List<String> allCodes = new ArrayList<>(Scenarios.all().keySet()); Collections.sort(allCodes);
    for (int i = 0; i < 30 && i < allCodes.size(); i++) rp.played(allCodes.get(i * 7 % allCodes.size()), t0 + i * 3600000L);
    for (String c : new String[] { "EPIC01", "001", "JB21", "MF18_EPIC_Issus" }) if (Scenarios.all().containsKey(c)) rp.played(c);
    ScenarioBrowser.recent = rp;
    int[] recents = { 0 };
    for (int fmt = 0; fmt < 3; fmt++) {
      int f0 = fmt;
      SwingUtilities.invokeAndWait(() -> {
        ScenarioBrowser b = new ScenarioBrowser(Scenarios.all().values(), null, Collections.emptySet(), "check", (x, y) -> { });
        b.groupBy.setSelectedIndex(b.recentIndex());
        if (f0 < b.formatFilter.getItemCount()) b.formatFilter.setSelectedIndex(f0);
        b.rebuild();
        Map<String, Scenario> byCode = new HashMap<>(); for (Scenario x : b.all) byCode.putIfAbsent(x.code, x);
        String q = b.search.getText().trim().toLowerCase(Locale.ROOT);
        for (String x : ccue.ui.RecentlyPlayed.check(new ArrayList<>(b.recentShown), rp, c -> byCode.containsKey(c) && b.passes(byCode.get(c), q)))
          found.putIfAbsent("Recently played: " + x, "format filter " + f0);
        if (!b.byRecent()) found.putIfAbsent("Recently played could not be chosen", "format filter " + f0);
        if (f0 == 0 && b.recentShown.size() != Math.min(ccue.ui.RecentlyPlayed.LIMIT, rp.list().size())) found.putIfAbsent("Recently played shows " + b.recentShown.size() + " with no filter", "");
        recents[0] += b.recentShown.size();
      });
    }
    ScenarioBrowser.recent = new ccue.ui.RecentlyPlayed(null);   // nothing played: the choice greyed and not taken
    SwingUtilities.invokeAndWait(() -> {
      ScenarioBrowser b = new ScenarioBrowser(Scenarios.all().values(), null, Collections.emptySet(), "check", (x, y) -> { });
      b.groupBy.setSelectedIndex(b.recentIndex());
      if (b.byRecent()) found.putIfAbsent("Recently played chosen with nothing played", "");
    });
    rf.delete();
    System.out.println("RECENTLY PLAYED: " + recents[0] + " rows checked under three format filters");
    System.out.println("BROWSER FRAME: " + walks + " browsers walked (" + String.join(",", langs) + "; " + String.join(",", codes) + (mac ? "; Mac fonts" : "") + "), " + found.size() + " faults");
    for (Map.Entry<String, String> e : found.entrySet()) System.out.println("FAULT " + e.getKey() + "   [first seen: " + e.getValue() + "]");
    System.out.println(found.isEmpty() ? "BROWSER FRAME OK" : "BROWSER FRAME FAIL");
    System.exit(found.isEmpty() ? 0 : 1);
  }
}
