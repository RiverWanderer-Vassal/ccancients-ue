// SPDX-License-Identifier: LGPL-2.1-only
package ccue.ui;

import java.awt.Shape;
import java.awt.geom.Area;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Which piece a click on the board means, taken from what was drawn (core standard "A click means the piece drawn
 * there"; Mark, 2 Jan 2027, all games, from Ancients' Akragas game bf98a6: "I could never get Daphaeus to be ordered, even
 * when ... pressing directly on the leader piece. Ability to order the unit with attached leader, the unit and leader
 * individually or the leader alone is fundamental"). Each game had its own Leader test, a strip at the Leader's old
 * place, so only a third of a drawn Leader counted as him in some views and the rest went to his unit.
 *
 * The game records every piece's outline as it paints it, in paint order, in the same coordinates it gets clicks in
 * (flat or tilted; block, standard, tall block, label, counter, figure; several outlines per piece are joined). A click
 * means the piece drawn on top at that point: the whole of a drawn Leader that shows is the Leader, the part his unit's
 * blocks cover is the unit. Within {@link #margin} of a Leader, where no piece is drawn, the click still means him.
 * {@link #middle} gives a point in the part of each piece that shows, for the game's check that clicks every drawn piece.
 */
public final class PieceHit {
  /** What a drawn piece is. Only a Leader gets the margin round him. */
  public enum Role { UNIT, LEADER, OTHER }

  private static final class Drawn {
    final int id; final Role role; final Area outline;
    Drawn(int id, Role role, Area outline) { this.id = id; this.role = role; this.outline = outline; }
  }

  private final List<Drawn> drawn = new ArrayList<>();
  /** How far outside a drawn Leader (where nothing else is drawn) a click still means him, in the click coordinates. */
  public double margin;

  /** @param margin see {@link #margin} (a game draws pieces some 40 to 80 px across: about 3 px is right). */
  public PieceHit(double margin) { this.margin = margin; }

  /** Forget the last paint's outlines (call at the start of each paint). */
  public void clear() { drawn.clear(); }

  /** A piece's outline, in paint order: later outlines lie over earlier ones. */
  public void add(int id, Role role, Shape outline) {
    if (outline == null) return;
    drawn.add(new Drawn(id, role, new Area(outline)));
  }

  /** As {@link #add(int, Role, Shape)}, for a rectangle. */
  public void add(int id, Role role, double x, double y, double w, double h) { add(id, role, new Rectangle2D.Double(x, y, w, h)); }

  /** True when nothing has been recorded (the game falls back on its own test until its first paint). */
  public boolean isEmpty() { return drawn.isEmpty(); }

  /** The pieces recorded, in the order first drawn. */
  public List<Integer> ids() {
    Set<Integer> s = new LinkedHashSet<>(); for (Drawn d : drawn) s.add(d.id); return new ArrayList<>(s);
  }

  /** The piece a click at (x, y) means, or -1 for none: the one drawn on top there, else the nearest Leader within the
   *  margin. */
  public int at(double x, double y) {
    for (int i = drawn.size() - 1; i >= 0; i--) if (drawn.get(i).outline.contains(x, y)) return drawn.get(i).id;
    int best = -1; double bd = margin;
    for (Drawn d : drawn) {
      if (d.role != Role.LEADER) continue;
      double dist = distance(d.outline, x, y);
      if (dist <= bd) { bd = dist; best = d.id; }
    }
    return best;
  }

  /** The part of a piece that shows (its outlines less everything drawn over them); empty when none shows. */
  public Area shown(int id) {
    Area a = new Area();
    for (int i = 0; i < drawn.size(); i++) {
      Drawn d = drawn.get(i);
      if (d.id == id) a.add(d.outline);
      else if (!a.isEmpty()) a.subtract(d.outline);
    }
    return a;
  }

  /** How much of a piece shows, 0 to 1 of the area of its outlines. */
  public double shownShare(int id) {
    Area all = new Area(); for (Drawn d : drawn) if (d.id == id) all.add(d.outline);
    double whole = area(all); return whole <= 0 ? 0 : area(shown(id)) / whole;
  }

  /** A point well inside the part of the piece that shows (the one furthest from its edge, on a fine grid), or null when
   *  none shows: where a player would press, for the game's check. */
  public Point2D middle(int id) {
    Area a = shown(id); if (a.isEmpty()) return null;
    Rectangle2D b = a.getBounds2D(); int n = 40; Point2D best = null; double bd = -1;
    for (int i = 0; i <= n; i++) for (int j = 0; j <= n; j++) {
      double x = b.getX() + b.getWidth() * (i + 0.5) / (n + 1), y = b.getY() + b.getHeight() * (j + 0.5) / (n + 1);
      if (!a.contains(x, y)) continue;
      double d = edge(a, x, y, Math.max(b.getWidth(), b.getHeight()));
      if (d > bd) { bd = d; best = new Point2D.Double(x, y); }
    }
    return best;
  }

  // the distance from (x, y) outside a shape to it (0 inside), to a tenth of the margin
  private double distance(Area a, double x, double y) {
    if (a.contains(x, y)) return 0;
    double step = Math.max(0.25, margin / 10);
    for (double r = step; r <= margin + 1e-9; r += step)
      if (a.intersects(x - r, y - r, 2 * r, 2 * r) && ring(a, x, y, r)) return r;
    return Double.MAX_VALUE;
  }
  private static boolean ring(Area a, double x, double y, double r) {
    for (int k = 0; k < 24; k++) { double t = Math.PI * 2 * k / 24; if (a.contains(x + r * Math.cos(t), y + r * Math.sin(t))) return true; }
    return a.contains(x, y);
  }
  // the distance from (x, y) inside a shape to its edge, roughly (8 directions)
  private static double edge(Area a, double x, double y, double max) {
    double best = max;
    for (int k = 0; k < 8; k++) {
      double t = Math.PI * 2 * k / 8, c = Math.cos(t), s = Math.sin(t), lo = 0, hi = max;
      if (a.contains(x + c * hi, y + s * hi)) continue;
      for (int it = 0; it < 14; it++) { double m = (lo + hi) / 2; if (a.contains(x + c * m, y + s * m)) lo = m; else hi = m; }
      best = Math.min(best, lo);
    }
    return best;
  }
  private static double area(Area a) {
    if (a.isEmpty()) return 0;
    Rectangle2D b = a.getBounds2D(); int n = 60, in = 0;
    for (int i = 0; i < n; i++) for (int j = 0; j < n; j++)
      if (a.contains(b.getX() + b.getWidth() * (i + 0.5) / n, b.getY() + b.getHeight() * (j + 0.5) / n)) in++;
    return b.getWidth() * b.getHeight() * in / (n * n);
  }
}
