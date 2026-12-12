// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;

import ccaue.engine.Types.Face;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.*;
import java.util.List;

/**
 * Battle dice thrown onto the battlefield (#189, Mark, 10 Nov 2026: a dice-rolling effect like Memoir '44's, as a display
 * option instead of the dice tray). Each die is a cube with rounded corners; its faces carry the module's own die art
 * (BoardCanvas.face) as square labels inset at 74%, one of each CCA face: light, medium, heavy, leader, flag, swords. Seen orthographically, tilted 22° and turned 20°, so the top and two sides show, lit from the upper left.
 * <p>
 * The face that lands up is the face already rolled (the secure roll in {@code Game.rolls}): this is only a picture of a
 * roll that has been made. Ported from CCN UE 0.1.137 (itself from the training video's renderer, dice3d.py); only the
 * faces, their art and the body colour differ (possibly core: the face list and art as a parameter).
 */
final class Dice3D {
  private Dice3D() {}
  /** The faces, in opposite pairs (+Z, -Z, +X, -X, +Y, -Y): leader opposite the swords, as on GMT's dice (Mark, 30 Nov
   *  2026, a photo of two: "Leader is opposite face to swords"; the swords' neighbours light, medium and heavy). */
  static final Face[] ORDER = { Face.LIGHT, Face.HEAVY, Face.MEDIUM, Face.FLAG, Face.LEADER, Face.SWORD };
  static final double[][] NORMALS = { { 0, 0, 1 }, { 0, 0, -1 }, { 1, 0, 0 }, { -1, 0, 0 }, { 0, 1, 0 }, { 0, -1, 0 } };
  static final double[][][] AXES = { { { 1, 0, 0 }, { 0, -1, 0 } }, { { -1, 0, 0 }, { 0, -1, 0 } }, { { 0, 0, -1 }, { 0, -1, 0 } },
      { { 0, 0, 1 }, { 0, -1, 0 } }, { { 1, 0, 0 }, { 0, 0, 1 } }, { { 1, 0, 0 }, { 0, 0, -1 } } };
  // the -Z face (medium, the blue triangle) turned up about Y, not X: about X it landed upside down, the triangle
  // pointing up (Mark, 23 Nov 2026: "isn't the die face normally depicted as an upside down triangle?")
  static final int TEX = 128;
  static final double[] VIEW = qmul(quat(new double[] { 1, 0, 0 }, Math.toRadians(-22)), quat(new double[] { 0, 0, 1 }, Math.toRadians(20)));
  static final double[][] ALIGN = { quat(new double[] { 1, 0, 0 }, 0), quat(new double[] { 0, 1, 0 }, Math.PI), quat(new double[] { 0, 1, 0 }, -Math.PI / 2),
      quat(new double[] { 0, 1, 0 }, Math.PI / 2), quat(new double[] { 1, 0, 0 }, Math.PI / 2), quat(new double[] { 1, 0, 0 }, -Math.PI / 2) };
  /** The die's body colour (0..1): GMT's CCA dice are glossy black, the symbols printed on (Mark, 30 Nov 2026, a photo:
   *  17 mm cubes, corners and edges well rounded, each face's symbol about 16 mm across). */
  static final double[] BODY = { 0.065, 0.065, 0.08 };
  /** The real die's edge and its face's printed area (mm): the art is drawn over FACE_MM / EDGE_MM of a face. */
  static final double EDGE_MM = 17, FACE_MM = 16;
  static final double[] LIGHT = norm(new double[] { -0.35, -0.55, 0.76 });
  /** Half way between the light and the eye: where the glossy black shines. */
  static final double[] HALF = norm(new double[] { LIGHT[0], LIGHT[1], LIGHT[2] + 1 });

  // ---------------------------------------------------------------- quaternions
  static double[] quat(double[] axis, double ang) { double[] a = norm(axis.clone()); double s = Math.sin(ang / 2); return new double[] { Math.cos(ang / 2), a[0] * s, a[1] * s, a[2] * s }; }
  static double[] qmul(double[] a, double[] b) {
    return new double[] { a[0] * b[0] - a[1] * b[1] - a[2] * b[2] - a[3] * b[3], a[0] * b[1] + a[1] * b[0] + a[2] * b[3] - a[3] * b[2],
        a[0] * b[2] - a[1] * b[3] + a[2] * b[0] + a[3] * b[1], a[0] * b[3] + a[1] * b[2] - a[2] * b[1] + a[3] * b[0] };
  }
  static double[][] qmat(double[] q) {
    double w = q[0], x = q[1], y = q[2], z = q[3];
    return new double[][] { { 1 - 2 * (y * y + z * z), 2 * (x * y - z * w), 2 * (x * z + y * w) }, { 2 * (x * y + z * w), 1 - 2 * (x * x + z * z), 2 * (y * z - x * w) },
        { 2 * (x * z - y * w), 2 * (y * z + x * w), 1 - 2 * (x * x + y * y) } };
  }
  static double[] norm(double[] v) { double l = Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]); if (l > 0) for (int i = 0; i < v.length; i++) v[i] /= l; return v; }
  static double[] mul(double[][] m, double[] v) { return new double[] { m[0][0] * v[0] + m[0][1] * v[1] + m[0][2] * v[2], m[1][0] * v[0] + m[1][1] * v[1] + m[1][2] * v[2], m[2][0] * v[0] + m[2][1] * v[1] + m[2][2] * v[2] }; }
  static double dot(double[] a, double[] b) { return a[0] * b[0] + a[1] * b[1] + a[2] * b[2]; }

  // ---------------------------------------------------------------- face art
  private static final Map<Face, int[]> TEXTURES = new EnumMap<>(Face.class);
  /** A face's label: the die art, square, with slightly rounded corners (ARGB, TEX × TEX). */
  static int[] texture(Face f) {
    return TEXTURES.computeIfAbsent(f, k -> {
      BufferedImage src = BoardCanvas.face(k);
      BufferedImage t = new BufferedImage(TEX, TEX, BufferedImage.TYPE_INT_ARGB);
      Graphics2D g = t.createGraphics();
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
      g.setClip(new java.awt.geom.RoundRectangle2D.Double(0, 0, TEX, TEX, TEX * 0.14, TEX * 0.14));
      if (src != null) g.drawImage(src, 0, 0, TEX, TEX, null);
      else { g.setColor(new Color(0xeeeadf)); g.fillRect(0, 0, TEX, TEX); g.setColor(Color.DARK_GRAY); g.setFont(new Font("SansSerif", Font.BOLD, 40)); g.drawString(k.name().substring(0, 1), 8, TEX / 2 + 14); }
      g.dispose();
      return t.getRGB(0, 0, TEX, TEX, null, 0, TEX);
    });
  }

  // ---------------------------------------------------------------- one throw
  /** One die thrown: its rolled face, where it comes from and lands (board units), and its own spin and timing. */
  static final class Throw {
    final Face face; final double[] qf, axis; final double spin, dur, delay, sx, sy, lx, ly;
    final int yawStep;
    Throw(Face face, double sx, double sy, double lx, double ly, long seed, double extraDelay) {
      this.face = face; this.sx = sx; this.sy = sy; this.lx = lx; this.ly = ly;
      Random r = new Random(seed);
      yawStep = r.nextInt(15) - 7;   // a small turn, in steps of 2° (so a die at rest is drawn from a cache)
      int idx = Arrays.asList(ORDER).indexOf(face); if (idx < 0) idx = 0;
      qf = qmul(VIEW, qmul(quat(new double[] { 0, 0, 1 }, Math.toRadians(yawStep * 2)), ALIGN[idx]));
      axis = norm(new double[] { r.nextDouble() * 2 - 1, r.nextDouble() * 2 - 1, r.nextDouble() * 2 - 1 });
      spin = (5 + r.nextDouble() * 2) * 2 * Math.PI;
      dur = 1.35 + r.nextDouble() * 0.25; delay = r.nextDouble() * 0.15 + extraDelay;
    }
    /** Progress 0..1 at t seconds after the throw (negative: not yet thrown). */
    double k(double t) { return (t - delay) / dur; }
    boolean landed(double t) { return k(t) >= 1; }
    /** The total time until this die has settled (seconds). */
    double end() { return delay + dur; }
  }

  private static final Map<String, BufferedImage> REST = new LinkedHashMap<String, BufferedImage>(64, 0.75f, true) {
    @Override protected boolean removeEldestEntry(Map.Entry<String, BufferedImage> e) { return size() > 96; }
  };

  /**
   * Draw a thrown die at t seconds after the throw, centred on its path, size board units along an edge (18 mm is
   * 43.3 board units). The picture is rendered at the screen's own resolution; a die at rest is drawn from a cache.
   */
  static void paint(Graphics2D g, Throw d, double t, double size) {
    double k = d.k(t); if (k < 0) return;
    k = Math.min(1, k);
    double e = 1 - Math.pow(1 - k, 3);
    double bounce = Math.abs(Math.sin(k * Math.PI * 3.2)) * Math.pow(1 - k, 1.5) * 0.35;
    double px = d.sx + (d.lx - d.sx) * e, py = d.sy + (d.ly - d.sy) * e;
    // the shadow on the board, smaller and fainter as the die rises
    double sw = size * 0.62 * (1 - bounce * 0.4);
    Paint p0 = g.getPaint();
    float[] fr = { 0f, 1f }; Color[] cs = { new Color(15, 20, 10, (int) (120 * (1 - bounce))), new Color(15, 20, 10, 0) };
    g.setPaint(new RadialGradientPaint(new java.awt.geom.Point2D.Double(px + size * 0.08, py + size * 0.2), (float) Math.max(1, sw),
        new java.awt.geom.Point2D.Double(px + size * 0.08, py + size * 0.2), fr, cs, MultipleGradientPaint.CycleMethod.NO_CYCLE,
        MultipleGradientPaint.ColorSpaceType.SRGB, new java.awt.geom.AffineTransform(1, 0, 0, 0.6, 0, (py + size * 0.2) * 0.4)));
    g.fill(new java.awt.geom.Ellipse2D.Double(px + size * 0.08 - sw, py + size * 0.2 - sw * 0.6, sw * 2, sw * 1.2));
    g.setPaint(p0);
    double s = size * (1 + bounce * 0.5);
    double cy = py - bounce * size * 0.6;
    double dev = Math.abs(g.getTransform().getScaleX()); if (dev <= 0) dev = 1;
    int half = Math.max(4, (int) Math.ceil(s * 0.9 * dev));   // the cube's outline reaches √3/2 of an edge from its centre
    BufferedImage im;
    if (k >= 1) {
      String key = d.face + "|" + d.yawStep + "|" + half;
      im = REST.get(key);
      if (im == null) { im = render(d.qf, half, s * dev / 2); REST.put(key, im); }
    } else im = render(qmul(d.qf, quat(d.axis, d.spin * (1 - e))), half, s * dev / 2);
    java.awt.geom.AffineTransform at = g.getTransform();
    g.translate(px, cy); g.scale(1 / dev, 1 / dev);
    g.drawImage(im, -half, -half, null);
    g.setTransform(at);
  }

  /** How round the die is: the radius of its edges and corners, as a share of the half-edge (Mark, 30 Nov 2026: "try
   *  rounding the edges a bit more", then "dice corners - should be transparent"). */
  static final double ROUND = 0.32;
  /**
   * The die in orientation q, half-edge h pixels, on a transparent square of 2·half pixels: a true rounded cube, each
   * pixel's ray (straight on, as the view is orthographic) traced to the cube's surface in the die's own space, so the
   * outline is round at every corner and edge whichever way the die lies and everything outside it is transparent (the
   * first version rounded each face in its own plane, and a face seen edge-on left square corners). The surface is lit by
   * its own normal, glossy where it catches the light; the face art is printed on the flat of each face and fades out
   * over the rounded edge.
   */
  static BufferedImage render(double[] q, int half, double h) {
    int n = half * 2;
    BufferedImage out = new BufferedImage(n, n, BufferedImage.TYPE_INT_ARGB);
    int[] px = new int[n * n];
    double[][] R = qmat(q);
    final double rad = ROUND, in = 1 - ROUND, inset = FACE_MM / EDGE_MM * 0.97, far = Math.sqrt(3) + 0.01;
    double[] d = { -R[2][0], -R[2][1], -R[2][2] };   // the ray (0, 0, -1) in the die's space: Rᵀ·(0, 0, -1)
    int[][] tex = new int[6][]; for (int i = 0; i < 6; i++) tex[i] = texture(ORDER[i]);
    for (int y = 0; y < n; y++) for (int x = 0; x < n; x++) {
      int cnt = 0; double ar = 0, ag = 0, ab = 0;
      for (int sy = 0; sy < 2; sy++) for (int sx = 0; sx < 2; sx++) {
        double vx = (x + 0.25 + sx * 0.5 - half) / h, vy = -((y + 0.25 + sy * 0.5 - half) / h);
        if (vx * vx + vy * vy > far * far) continue;
        // the ray's start, in front of the die, in the die's space: Rᵀ·(vx, vy, far)
        double ox = R[0][0] * vx + R[1][0] * vy + R[2][0] * far, oy = R[0][1] * vx + R[1][1] * vy + R[2][1] * far, oz = R[0][2] * vx + R[1][2] * vy + R[2][2] * far;
        double t = 0, px0 = 0, py0 = 0, pz0 = 0; boolean hit = false;
        for (int k = 0; k < 40 && t < 2 * far; k++) {
          px0 = ox + d[0] * t; py0 = oy + d[1] * t; pz0 = oz + d[2] * t;
          double qx = Math.abs(px0) - in, qy = Math.abs(py0) - in, qz = Math.abs(pz0) - in;
          double mx = Math.max(qx, 0), my = Math.max(qy, 0), mz = Math.max(qz, 0);
          double sd = Math.sqrt(mx * mx + my * my + mz * mz) + Math.min(Math.max(qx, Math.max(qy, qz)), 0) - rad;
          if (sd < 2e-4) { hit = true; break; }
          t += sd;
        }
        if (!hit) continue;
        cnt++;
        // the normal: out from the nearest point of the inner box
        double qx = Math.abs(px0) - in, qy = Math.abs(py0) - in, qz = Math.abs(pz0) - in;
        double[] nl;
        if (qx <= 0 && qy <= 0 && qz <= 0) nl = qx >= qy && qx >= qz ? new double[] { Math.signum(px0), 0, 0 } : qy >= qz ? new double[] { 0, Math.signum(py0), 0 } : new double[] { 0, 0, Math.signum(pz0) };
        else nl = norm(new double[] { Math.signum(px0) * Math.max(qx, 0), Math.signum(py0) * Math.max(qy, 0), Math.signum(pz0) * Math.max(qz, 0) });
        double[] nv = mul(R, nl);
        double lit = Math.max(0, dot(nv, LIGHT)), shade = 0.45 + 0.55 * lit, sheen = Math.pow(lit, 3);
        double cr = 255 * (BODY[0] * shade + 0.10 * sheen), cg = 255 * (BODY[1] * shade + 0.10 * sheen), cb = 255 * (BODY[2] * shade + 0.11 * sheen);
        // the face it belongs to: the axis the point lies furthest along
        double ax = Math.abs(px0), ay = Math.abs(py0), az = Math.abs(pz0);
        int f = az >= ax && az >= ay ? (pz0 > 0 ? 0 : 1) : ax >= ay ? (px0 > 0 ? 2 : 3) : (py0 > 0 ? 4 : 5);
        double[] fa = AXES[f][0], fb = AXES[f][1], fn = NORMALS[f];
        double u = px0 * fa[0] + py0 * fa[1] + pz0 * fa[2], v = px0 * fb[0] + py0 * fb[1] + pz0 * fb[2];
        double flat = dot(nl, fn), w = flat >= 0.97 ? 1 : flat <= 0.8 ? 0 : (flat - 0.8) / 0.17;   // the art on the flat, fading over the edge
        double tu = (u / inset + 1) / 2 * (TEX - 1), tv = (v / inset + 1) / 2 * (TEX - 1);
        if (w > 0 && tu >= 0 && tu <= TEX - 1 && tv >= 0 && tv <= TEX - 1) {
          int c = tex[f][(int) tv * TEX + (int) tu]; double al = (c >>> 24) / 255.0 * w, art = 0.62 + 0.38 * shade;
          if (al > 0) { cr = cr * (1 - al) + ((c >> 16) & 255) * art * al; cg = cg * (1 - al) + ((c >> 8) & 255) * art * al; cb = cb * (1 - al) + (c & 255) * art * al; }
        }
        double gl = Math.pow(Math.max(0, dot(nv, HALF)), 24) * 0.55;   // the gloss
        cr += (255 - cr) * gl; cg += (255 - cg) * gl; cb += (255 - cb) * gl;
        ar += cr; ag += cg; ab += cb;
      }
      if (cnt == 0) continue;
      double cov = cnt / 4.0;
      px[y * n + x] = ((int) Math.round(cov * 255) << 24) | (clamp(ar / cnt) << 16) | (clamp(ag / cnt) << 8) | clamp(ab / cnt);
    }
    out.setRGB(0, 0, n, n, px, 0, n);
    return out;
  }
  static int clamp(double v) { return v < 0 ? 0 : v > 255 ? 255 : (int) v; }
}
