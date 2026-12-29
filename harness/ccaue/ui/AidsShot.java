package ccaue.ui;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.swing.*;

/**
 * Screenshots of the Player aids window, one per top tab (or the tabs named), on core's AidViewer:
 *   xvfb-run -a java -Dccaue.art=art -cp "build/mod:$V/*" ccaue.ui.AidsShot <outdir> [tab index ...]
 * Prints each tab's title and, for a viewer, the sheet's scale.
 */
public final class AidsShot {
  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccaue.art", "art"));
    String out = a[0]; new File(out).mkdirs();
    SwingUtilities.invokeAndWait(() -> PlayerAids.show(null));
    Thread.sleep(800);
    JTabbedPane[] tabs = new JTabbedPane[1];
    SwingUtilities.invokeAndWait(() -> { for (Window w : Window.getWindows()) if (w.isVisible() && w instanceof JFrame) tabs[0] = find(((JFrame) w).getContentPane()); });
    int n = tabs[0].getTabCount();
    for (int i = 0; i < n; i++) {
      if (a.length > 1 && !java.util.Arrays.asList(a).subList(1, a.length).contains("" + i)) continue;
      int k = i;
      SwingUtilities.invokeAndWait(() -> tabs[0].setSelectedIndex(k));
      Thread.sleep(1500);
      SwingUtilities.invokeAndWait(() -> {
        Window w = SwingUtilities.getWindowAncestor(tabs[0]);
        BufferedImage im = new BufferedImage(w.getWidth(), w.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = im.createGraphics(); w.printAll(g); g.dispose();
        File f = new File(out, "aids_" + k + ".png");
        try { javax.imageio.ImageIO.write(im, "png", f); } catch (Exception e) { throw new RuntimeException(e); }
        ccue.ui.AidViewer v = viewer(tabs[0].getSelectedComponent());
        System.out.println(k + " " + tabs[0].getTitleAt(k) + (v == null ? "" : " viewer scale " + String.format("%.3f", v.sheet.scale())) + " -> " + f);
      });
    }
    System.exit(0);
  }
  static JTabbedPane find(Container c) {
    for (Component k : c.getComponents()) { if (k instanceof JTabbedPane) return (JTabbedPane) k; if (k instanceof Container) { JTabbedPane t = find((Container) k); if (t != null) return t; } }
    return null;
  }
  static ccue.ui.AidViewer viewer(Component c) {
    if (c instanceof ccue.ui.AidViewer) return (ccue.ui.AidViewer) c;
    if (c instanceof JTabbedPane) return viewer(((JTabbedPane) c).getSelectedComponent());
    if (c instanceof Container) for (Component k : ((Container) c).getComponents()) { if (!k.isVisible()) continue; ccue.ui.AidViewer v = viewer(k); if (v != null) return v; }
    return null;
  }
}
