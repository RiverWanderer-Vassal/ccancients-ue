// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;

import java.awt.*;
import java.awt.image.BufferedImage;

/**
 * The module's version beside its title in the About picture, in type 2 pt smaller (Mark, 22 Nov 2026, core standard):
 * the picture's gold line "Ultimate Edition for VASSAL" is drawn again with the version after it, so the line under the
 * picture goes and What's new is the first line below it. tools/build_about.py draws the picture; its background (the
 * navy gradient and the glow behind the boxes) is drawn again here under the line, so the old line leaves no trace.
 * Possibly core (cc-ue-core docs/seeding.md): the title and version drawn over a picture's own background.
 */
public final class AboutTitle {
  private AboutTitle() {}
  /** As tools/build_about.py: the picture's size, its colours and where the gold line is. */
  static final int W = 900, H = 600, TOP = 398, BOTTOM = 439, SIZE = 24;
  /** The picture's height once cut under the gold line. */
  static final int CUT = 456;
  static final int[] NAVY = { 16, 28, 64 }, NAVY2 = { 38, 58, 112 };
  static final Color GOLD = new Color(217, 165, 32);

  /** The picture's background at (x, y), in its own pixels (build_about.py: a top-to-bottom gradient and a glow). */
  public static int background(int x, int y) {
    double glow = Math.exp(-(Math.pow((x - W / 2.0) / 360.0, 2) + Math.pow((y - 190) / 220.0, 2))) * 38;
    int rgb = 0;
    for (int c = 0; c < 3; c++) {
      double v = NAVY2[c] + (NAVY[c] - NAVY2[c]) * (y / (double) (H - 1)) + glow;
      rgb = rgb << 8 | (int) Math.max(0, Math.min(255, v));
    }
    return rgb;
  }

  /**
   * A copy of {@code pic} with its gold line reading {@code title} and, after it, {@code version} 2 pt smaller. The
   * picture as it was when it is not build_about.py's (another size).
   */
  public static BufferedImage withVersion(BufferedImage pic, String title, String version) {
    if (pic == null || pic.getWidth() != W || pic.getHeight() != H) return pic;
    // the picture ends under the gold line (Mark, 12 Dec 2026: "the top text is unreadable - too small. rationalise why
    // text is in the top box"): the credit lines build_about.py set below it are now readable text under the picture
    BufferedImage im = new BufferedImage(W, CUT, BufferedImage.TYPE_INT_RGB);
    Graphics2D g = im.createGraphics(); g.drawImage(pic, 0, 0, null);
    for (int y = TOP; y < CUT; y++) for (int x = 6; x < W - 6; x++) im.setRGB(x, y, background(x, y));
    g.setColor(GOLD); g.setStroke(new BasicStroke(2f)); g.drawRect(7, 7, W - 15, CUT - 15);
    g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
    Font big = new Font(Font.SERIF, Font.ITALIC, SIZE), small = big.deriveFont(SIZE - 2f);
    String gap = version == null || version.isEmpty() ? "" : "  ";
    FontMetrics fb = g.getFontMetrics(big), fs = g.getFontMetrics(small);
    int w = fb.stringWidth(title + gap) + (gap.isEmpty() ? 0 : fs.stringWidth(version));
    int x = (W - w) / 2, base = 426;
    g.setColor(GOLD);
    g.setFont(big); g.drawString(title + gap, x, base);
    if (!gap.isEmpty()) { g.setFont(small); g.drawString(version, x + fb.stringWidth(title + gap), base); }
    g.dispose();
    return im;
  }
}
