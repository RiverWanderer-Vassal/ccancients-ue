// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;

import java.awt.AlphaComposite;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * The parts of the battlefield that do not move between steps (the map art, the terrain tiles, rivers, the section
 * lines), drawn once into a picture at the screen's own resolution and reused for every frame until one of them changes
 * (Mark, 24 Nov 2026, "go for the biggest win": every animation frame used to redraw the whole board from the art,
 * hex by hex, on the event thread). The picture is redrawn when the caller's key changes (the game, its changing
 * terrain, the view options it shows), when the zoom or the screen's scale changes, or when the board is drawn turned
 * or sheared (then it is drawn directly, as before). Core candidate (cc-ue-core docs/seeding.md, "Board layer cache").
 */
final class BoardLayer {
  /** Never more than this many pixels kept (about 160 MB at 4 bytes each): beyond it the board is drawn directly. */
  static final long MAX_PIXELS = 40_000_000L;
  /** Off with -Dccue.boardLayer=false (to compare, or if a screen shows a difference). */
  static boolean ON = !"false".equals(System.getProperty("ccue.boardLayer"));

  private BufferedImage im;
  private Object key;
  private int redraws;
  /** Times the board was drawn directly, without the picture (too big, sheared or off): such a frame costs a full board
   *  drawing, so it says nothing about the computer's speed for animation (light graphics, Mark 18 Dec 2026). */
  private int direct;

  /**
   * Draws the layer into {@code g}, which is in board coordinates, covering x0..x1 by y0..y1 of them; {@code painter}
   * draws the layer in the same coordinates, and is called only when {@code key} (with the zoom) has changed.
   */
  void paint(Graphics2D g, double x0, double y0, double x1, double y1, Object key, Consumer<Graphics2D> painter) {
    AffineTransform t = g.getTransform();
    double sx = t.getScaleX(), sy = t.getScaleY();
    if (!ON || t.getShearX() != 0 || t.getShearY() != 0 || sx <= 0 || sy <= 0) { direct++; painter.accept(g); return; }
    // the board's corner on the screen, split into whole pixels and the fraction left over: the picture is drawn with
    // that fraction inside it, so every pixel comes out exactly as when the board was drawn directly
    Point2D o = t.transform(new Point2D.Double(x0, y0), null);
    o.setLocation(snap(o.getX()), snap(o.getY()));   // the corner to 1/4096 of a pixel: rounding noise (1e-14 after a drag at 150%) never redraws the board
    double fx = Math.floor(o.getX()), fy = Math.floor(o.getY()), dx = o.getX() - fx, dy = o.getY() - fy;
    int w = (int) Math.ceil((x1 - x0) * sx + 1), h = (int) Math.ceil((y1 - y0) * sy + 1);
    if (w <= 0 || h <= 0 || (long) w * h > MAX_PIXELS) { direct++; painter.accept(g); return; }
    Object k = Arrays.asList(key, x0, y0, x1, y1, sx, sy, dx, dy);
    if (im == null || !Objects.equals(k, this.key)) {
      if (im == null || im.getWidth() != w || im.getHeight() != h) { im = null; im = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB_PRE); }
      Graphics2D ig = im.createGraphics();
      try {
        ig.setComposite(AlphaComposite.Clear); ig.fillRect(0, 0, w, h); ig.setComposite(AlphaComposite.SrcOver);
        ig.setRenderingHints(g.getRenderingHints());
        ig.translate(dx, dy); ig.scale(sx, sy); ig.translate(-x0, -y0);
        painter.accept(ig);
      } finally { ig.dispose(); }
      this.key = k; redraws++;
    }
    // drawn one picture pixel to one screen pixel
    Graphics2D d = (Graphics2D) g.create();
    try {
      d.setTransform(AffineTransform.getTranslateInstance(fx, fy));
      d.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
      d.drawImage(im, 0, 0, null);
    } finally { d.dispose(); }
  }
  /** Drop the picture (a new game, the art reloaded). */
  /** A screen coordinate to the nearest 1/4096 of a pixel (far below anything seen). */
  static double snap(double v) { return Math.rint(v * 4096) / 4096; }
  void forget() { key = null; }
  /** How many times the picture has been drawn (for tests and the benchmark). */
  int redraws() { return redraws; }
  /** Redraws plus direct drawings: a frame that changed this did more than redraw the moving pieces. */
  int fullDrawings() { return redraws + direct; }
}
