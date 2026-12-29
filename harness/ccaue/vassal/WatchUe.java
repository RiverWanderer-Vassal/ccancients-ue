// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.vassal;

import java.awt.*;
import java.io.*;
import javax.swing.*;

import VASSAL.build.GameModule;

/**
 * Watching a v4.3 room from the real module (Join › Legacy (v4.3) › Watch): this Vassal loads the CCA UE .vmod and
 * watches the named room on a private server through {@link V4Watch.Run}; two hidden V4Rooms play in it (started by the
 * test script). Saves the watch window as a picture now and then, and reports its text.
 * <pre>xvfb-run java -Duser.home=&lt;home&gt; -Dccaue.v4room.server=localhost:&lt;port&gt; -cp &lt;h&gt;:&lt;Vassal lib&gt;/*:&lt;vmod&gt;
 *   ccaue.vassal.WatchUe &lt;UE vmod&gt; &lt;v4.3 vmod&gt; &lt;room&gt; &lt;seconds&gt; &lt;out dir&gt;</pre>
 */
public final class WatchUe {
  public static void main(String[] a) throws Exception {
    System.setProperty("ccaue.testReports", "off");
    String vmod = a[0], v4 = a[1], room = a[2]; long secs = Long.parseLong(a[3]); File outDir = new File(a[4]); outDir.mkdirs();
    new Thread(() -> { try { VASSAL.launch.Player.main(new String[] { "--load", vmod }); } catch (Throwable t) { t.printStackTrace(System.out); } }).start();
    long t0 = System.currentTimeMillis();
    while (GameModule.getGameModule() == null || GameModule.getGameModule().getPlayerWindow() == null || !GameModule.getGameModule().getPlayerWindow().isVisible()) {
      Thread.sleep(300); if (System.currentTimeMillis() - t0 > 120000) { System.out.println("TIMEOUT loading"); Runtime.getRuntime().halt(2); }
    }
    Thread.sleep(3000);
    V4Watch.Run[] run = new V4Watch.Run[1];
    V4Watch.Run.tap = l -> { if (l.startsWith("V4ROOM ") && !l.startsWith("V4ROOM log ") && !l.startsWith("V4ROOM rooms ")) System.out.println("child: " + l); };
    SwingUtilities.invokeAndWait(() -> { run[0] = new V4Watch.Run(GameModule.getGameModule().getPlayerWindow(), new File(v4), room); run[0].start(); });
    t0 = System.currentTimeMillis(); int shot = 0;
    while (System.currentTimeMillis() - t0 < secs * 1000 && !run[0].done) {
      Thread.sleep(30000);
      shot++; snap(run[0].win, new File(outDir, "watch_" + shot + ".png"));
      System.out.println("WATCH " + run[0].status.getText().replace('\n', ' ') + " | " + run[0].notes.getText().replace("\n", " / "));
    }
    SwingUtilities.invokeAndWait(() -> run[0].stop());
    for (int i = 0; i < 60 && !run[0].done; i++) Thread.sleep(500);
    Thread.sleep(2000);
    System.out.println("WATCH END done " + run[0].done + " | " + run[0].status.getText());
    File dir = V4Watch.Run.folder(); String[] kept = dir.list();
    System.out.println("WATCH SAVED " + (kept == null ? "none" : String.join(", ", kept)));
    Runtime.getRuntime().halt(0);
  }
  static void snap(Window w, File f) {
    try {
      final java.awt.image.BufferedImage[] im = new java.awt.image.BufferedImage[1];
      SwingUtilities.invokeAndWait(() -> { if (!w.isShowing()) return; im[0] = new java.awt.image.BufferedImage(w.getWidth(), w.getHeight(), java.awt.image.BufferedImage.TYPE_INT_RGB); w.paint(im[0].getGraphics()); });
      if (im[0] != null) javax.imageio.ImageIO.write(im[0], "png", f);
    } catch (Exception e) { System.out.println("snap " + e); }
  }
}
