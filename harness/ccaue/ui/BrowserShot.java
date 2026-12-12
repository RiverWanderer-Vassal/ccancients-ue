// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;

import ccaue.engine.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.*;
import javax.swing.*;

/**
 * Pictures of the scenario browser (core standard "The scenario browser"): each spec CODE[:gmt|vassal|pieces][:terrain]
 * [:swap][:tilt][:tour=n][:step=k][:filter=KEY] saves &lt;outdir&gt;/browser_CODE_view.png at the benchmark size (-Dccaue.w, -Dccaue.h;
 * 1440 x 875).
 *   bash tools/dev_build.sh; javac -cp "build/mod:$V/*" -d build/mod harness/ccaue/ui/BrowserShot.java
 *   xvfb-run -a java -Dccaue.art=art -cp "build/mod:$V/*" ccaue.ui.BrowserShot <outdir> 001 X05:pieces MF18_EPIC_Issus
 */
public final class BrowserShot {
  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccaue.art", "art"));
    String out = a[0]; new File(out).mkdirs();
    for (int i = 1; i < a.length; i++) { String spec = a[i]; SwingUtilities.invokeAndWait(() -> { try { shot(out, spec); } catch (Exception e) { throw new RuntimeException(e); } }); }
    System.exit(0);
  }
  static void shot(String out, String spec) throws Exception {
    String[] f = spec.split(":");
    ScenarioBrowser b = new ScenarioBrowser(Scenarios.all().values(), null, Collections.emptySet(), "shot", (x, y) -> {});
    int bw = Integer.getInteger("ccaue.w", 1440), bh = Integer.getInteger("ccaue.h", 875);
    b.setSize(bw, bh); lay(b);
    Scenario s = null; for (Scenario x : b.all) if (x.code.equals(f[0])) s = x;
    if (s == null) { System.out.println("no scenario " + f[0]); return; }
    b.select(s); lay(b);
    String tag = "";
    for (int k = 1; k < f.length; k++) {
      String o = f[k]; tag += "_" + o.replace('=', '-');
      Shots.apply(b, o);
      lay(b);
    }
    BufferedImage im = new BufferedImage(bw, bh, BufferedImage.TYPE_INT_RGB);
    Graphics2D gr = im.createGraphics(); b.printAll(gr); gr.dispose();
    File file = new File(out, "browser_" + f[0] + tag + ".png");
    javax.imageio.ImageIO.write(im, "png", file);
    System.out.println(file);
  }
  static void lay(Component c) { c.doLayout(); if (c instanceof Container) for (Component k : ((Container) c).getComponents()) lay(k); c.validate(); }
  /** The view switches a spec names. */
  static final class Shots {
    static void apply(ScenarioBrowser b, String o) { b.shotOption(o); }
  }
}
