// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;

import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;
import javax.imageio.ImageIO;

/** Image cache. The loader maps a file name (e.g. "car_inf_hv.png") to a stream: VASSAL's archive, or a folder. */
public final class Art {
  private static Function<String, InputStream> loader = n -> {   // art/ (core standards, "Art outside images/"), then images/
    InputStream in = Art.class.getResourceAsStream("/art/" + n);
    return in != null ? in : Art.class.getResourceAsStream("/images/" + n);
  };
  private static final Map<String, BufferedImage> cache = new HashMap<>();
  private static final BufferedImage MISSING = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);

  private Art() {}
  public static void setLoader(Function<String, InputStream> l) { loader = l; cache.clear(); }

  /** A raw resource stream (caller closes), or null. */
  public static InputStream stream(String name) { try { return loader.apply(name); } catch (Exception e) { return null; } }

  /** A text resource (e.g. card_layout.json), or null. */
  public static String text(String name) {
    try (InputStream in = loader.apply(name)) {
      return in == null ? null : new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
    } catch (Exception e) { return null; }
  }

  /** A big picture read afresh, never cached (player aid sheets: a 300 dpi page is about 25 MB decoded; core
   *  AidViewer holds it softly), or null. */
  public static BufferedImage fresh(String name) {
    try (InputStream in = loader.apply(name)) { return in == null ? null : ImageIO.read(in); } catch (Exception e) { return null; }
  }
  /** A picture's size without decoding it, or null when it is not there. */
  public static java.awt.Dimension size(String name) {
    try (InputStream in = loader.apply(name); javax.imageio.stream.ImageInputStream ii = in == null ? null : ImageIO.createImageInputStream(in)) {
      if (ii == null) return null;
      java.util.Iterator<javax.imageio.ImageReader> rs = ImageIO.getImageReaders(ii);
      if (!rs.hasNext()) return null;
      javax.imageio.ImageReader r = rs.next();
      try { r.setInput(ii); return new java.awt.Dimension(r.getWidth(0), r.getHeight(0)); } finally { r.dispose(); }
    } catch (Exception e) { return null; }
  }

  public static BufferedImage get(String name) {
    BufferedImage b = cache.get(name);
    if (b != null) return b == MISSING ? null : b;
    try (InputStream in = loader.apply(name)) {
      b = in == null ? null : ImageIO.read(in);
    } catch (Exception e) { b = null; }
    if (b != null && SILVER_BLOCKS.contains(name)) b = silverBlock(b);
    cache.put(name, b == null ? MISSING : b);
    return b;
  }

  /** Stickers whose block is silver, not the army's colour: the Greek Silver Shields (Mark, 22 Nov 2026: "literally a
   *  silver coloured block (not to be confused with Grey however!!!)"). The v4 art draws them on a blue block. */
  static final java.util.Set<String> SILVER_BLOCKS = new java.util.HashSet<>(java.util.Arrays.asList("grk_inf_silver.png"));
  /** The block around the sticker (top and side faces, the frame) repainted in polished silver: bright, cool and with a
   *  sheen from the top left, so it never reads as the flat mid grey of the Roman blocks. The picture is left alone. */
  static BufferedImage silverBlock(BufferedImage src) {
    int w = src.getWidth(), h = src.getHeight();
    BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
    // the sticker's picture: inside the frame on the front face (v4 art, 90 x 90: x 3..72, y 18..82)
    int x0 = Math.round(w * 3f / 90), x1 = Math.round(w * 72f / 90), y0 = Math.round(h * 18f / 90), y1 = Math.round(h * 82f / 90);
    for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
      int c = src.getRGB(x, y), a = c >>> 24;
      if (a == 0 || (x >= x0 && x <= x1 && y >= y0 && y <= y1)) { out.setRGB(x, y, c); continue; }
      int r = (c >> 16) & 255, g = (c >> 8) & 255, b = c & 255;
      double lum = (0.30 * r + 0.59 * g + 0.11 * b) / 255.0;
      double sheen = 1.0 - 0.18 * ((double) x / w + (double) y / h);   // lighter towards the top left
      double v = Math.min(1.0, (0.62 + 0.42 * lum) * sheen + 0.06);
      int gr = (int) Math.round(v * 236), rr = Math.max(0, gr - 6), bb = Math.min(255, gr + 8);   // a cool, slightly blue silver
      out.setRGB(x, y, (a << 24) | (rr << 16) | (gr << 8) | bb);
    }
    return out;
  }
}
