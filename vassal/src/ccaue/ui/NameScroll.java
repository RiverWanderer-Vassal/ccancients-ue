// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;

import java.awt.*;
import java.awt.geom.*;

/**
 * A player's name in a scroll banner (Mark, 21 Nov 2026: "just the name - but in a scroll banner ... with their side's
 * color. name text colour to be a good contrast with that scroll colour"): a ribbon in the player's colour with its
 * ends rolled under, the name on it in black or white, whichever reads better. Only on the table itself; elsewhere a
 * player's name is plain text in their colour.
 *
 * Possibly core: no game types.
 */
public final class NameScroll {
  private NameScroll() {}
  /** The width the scroll for this name takes (maxW unless the name needs more). */
  public static double width(Graphics2D g, String name, double h, double maxW) {
    return g.getFontMetrics(font(g, name, h, maxW)).stringWidth(name) + 2 * (h * 0.45 + h * 0.42);
  }
  /** The type for the name: smaller (to about two thirds) until it fits maxW; a name that still does not fit makes the
   *  scroll longer, it is never cut (core "Wrap, never truncate"). */
  static Font font(Graphics2D g, String name, double h, double maxW) {
    Font f = new Font("Serif", Font.BOLD | Font.ITALIC, (int) Math.max(8, Math.round(h * 0.62)));
    double ends = 2 * (h * 0.45 + h * 0.42);
    for (float pt = f.getSize2D(); g.getFontMetrics(f).stringWidth(name) + ends > maxW && pt > Math.max(8, h * 0.42); ) f = f.deriveFont(pt -= 0.5f);
    return f;
  }
  /** Draws the scroll centred on (cx, cy), h high, as wide as the name needs (maxW unless the name, in smaller type, needs more); returns its bounds. */
  public static Rectangle2D paint(Graphics2D g0, String name, Color colour, double cx, double cy, double h, double maxW) {
    Graphics2D g = (Graphics2D) g0.create();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    Font f = font(g, name, h, maxW);
    FontMetrics fm = g.getFontMetrics(f);
    double roll = h * 0.42, pad = h * 0.45;
    String s = name;
    double w = fm.stringWidth(s) + 2 * (pad + roll);
    double x = cx - w / 2, y = cy - h / 2;
    Color dark = shade(colour, 0.62f), mid = shade(colour, 0.82f), light = shade(colour, 1.18f);
    // the rolled ends behind the ribbon, set a little lower
    for (int side = 0; side < 2; side++) {
      double ex = side == 0 ? x : x + w - roll * 1.6;
      g.setColor(dark); g.fill(new Rectangle2D.Double(ex, y + h * 0.22, roll * 1.6, h * 0.86));
      g.setColor(mid); g.fill(new Ellipse2D.Double(side == 0 ? ex - roll * 0.35 : ex + roll * 1.6 - roll * 0.65, y + h * 0.22, roll, h * 0.86));
      g.setColor(new Color(0, 0, 0, 90)); g.draw(new Ellipse2D.Double(side == 0 ? ex - roll * 0.35 : ex + roll * 1.6 - roll * 0.65, y + h * 0.22, roll, h * 0.86));
    }
    // the ribbon, its long edges gently curved
    Path2D r = new Path2D.Double();
    double ix = x + roll, iw = w - 2 * roll, sag = h * 0.10;
    r.moveTo(ix, y); r.quadTo(ix + iw / 2, y + sag, ix + iw, y);
    r.lineTo(ix + iw, y + h); r.quadTo(ix + iw / 2, y + h + sag, ix, y + h); r.closePath();
    g.setPaint(new GradientPaint((float) ix, (float) y, light, (float) ix, (float) (y + h), mid));
    g.fill(r);
    g.setColor(dark); g.setStroke(new BasicStroke((float) Math.max(1, h / 16))); g.draw(r);
    g.setFont(f); g.setColor(PlayerColours.textOn(colour));
    g.drawString(s, (float) (cx - fm.stringWidth(s) / 2.0), (float) (cy + fm.getAscent() / 2.0 - fm.getDescent() / 3.0 + sag / 2));
    g.dispose();
    return new Rectangle2D.Double(x, y, w, h);
  }
  static Color shade(Color c, float k) {
    return new Color(Math.min(255, Math.round(c.getRed() * k)), Math.min(255, Math.round(c.getGreen() * k)), Math.min(255, Math.round(c.getBlue() * k)));
  }
}
