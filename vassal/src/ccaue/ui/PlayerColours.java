// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;

import java.awt.Color;

/**
 * Each player's own colour (Mark, 21 Nov 2026): a variation of their side's colour, one per seat, so the players of one
 * army are told apart and still read as that army; and text colours that contrast with a background.
 *
 * Possibly core: no game types (the game gives the side's colour and the seat's place).
 */
public final class PlayerColours {
  private PlayerColours() {}
  /** Lightness steps, one per seat in order (the army or its Overall Commander, then the Field Generals). */
  private static final float[] STEP = { 0f, 0.16f, -0.14f, 0.30f, -0.26f };
  private static final float[] HUE = { 0f, 0.025f, -0.025f, 0.05f, -0.05f };
  /** The colour of the seat at place k (0: the army or its Overall Commander) of a side shown in {@code side}. */
  public static Color of(Color side, int k) {
    float[] hsb = Color.RGBtoHSB(side.getRed(), side.getGreen(), side.getBlue(), null);
    int i = Math.floorMod(k, STEP.length);
    float h = hsb[0] + HUE[i], s = Math.max(0.25f, Math.min(1f, hsb[1] + (hsb[1] < 0.15f ? 0.12f * (i == 0 ? 0 : 1) : 0))), b = Math.max(0.18f, Math.min(0.95f, hsb[2] + STEP[i]));
    return Color.getHSBColor(h - (float) Math.floor(h), s, b);
  }
  /** Relative luminance (WCAG), 0 to 1. */
  public static double luminance(Color c) {
    double r = lin(c.getRed()), g = lin(c.getGreen()), b = lin(c.getBlue());
    return 0.2126 * r + 0.7152 * g + 0.0722 * b;
  }
  private static double lin(int v) { double x = v / 255.0; return x <= 0.03928 ? x / 12.92 : Math.pow((x + 0.055) / 1.055, 2.4); }
  public static double contrast(Color a, Color b) { double x = luminance(a), y = luminance(b); return (Math.max(x, y) + 0.05) / (Math.min(x, y) + 0.05); }
  /** Text on a background of colour bg: near-black or near-white, whichever reads better. */
  public static Color textOn(Color bg) {
    Color dark = new Color(0x1e1608), light = new Color(0xfffbef);
    return contrast(dark, bg) >= contrast(light, bg) ? dark : light;
  }
  /** The colour c, darkened or lightened until it stands out from a background (at least 3:1), for text or a pointer. */
  public static Color against(Color c, Color bg) {
    Color x = c;
    boolean darken = luminance(bg) > 0.35;
    for (int i = 0; i < 12 && contrast(x, bg) < 3.0; i++) {
      float[] hsb = Color.RGBtoHSB(x.getRed(), x.getGreen(), x.getBlue(), null);
      x = Color.getHSBColor(hsb[0], hsb[1], Math.max(0f, Math.min(1f, hsb[2] + (darken ? -0.08f : 0.08f))));
    }
    return x;
  }
}
