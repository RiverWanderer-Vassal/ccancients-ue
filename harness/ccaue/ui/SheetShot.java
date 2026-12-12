// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;

import ccaue.engine.*;
import java.io.File;
import javax.imageio.ImageIO;

/** The browser's GMT view of scenarios, and a check that every scenario can be drawn so (core standard "The scenario
 *  browser"): SheetShot <outdir> CODE... saves sheet_CODE.png; SheetShot --sweep lists what any scenario's sheet lacks. */
public final class SheetShot {
  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccaue.art", "art"));
    if (a[0].equals("--sweep")) {
      int bad = 0, n = 0;
      for (String t : Scenarios.all().values()) {
        Scenario s; try { s = Scenario.parse(t); } catch (RuntimeException e) { continue; }
        n++; java.util.List<String> p = SetupSheet.check(new Game(s));
        if (!p.isEmpty()) { bad++; System.out.println(s.code + ": " + p); }
      }
      System.out.println("SHEET SWEEP " + n + " scenarios, " + bad + " with gaps"); System.exit(0);
    }
    new File(a[0]).mkdirs();
    for (int i = 1; i < a.length; i++) {
      String t = Scenarios.all().get(a[i]); if (t == null) { System.out.println("no " + a[i]); continue; }
      ImageIO.write(SetupSheet.render(new Game(Scenario.parse(t)), Integer.getInteger("w", 1800)), "png", new File(a[0], "sheet_" + a[i] + ".png"));
    }
    System.exit(0);
  }
}
