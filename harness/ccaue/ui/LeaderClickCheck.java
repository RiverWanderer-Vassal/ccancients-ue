// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;
import ccaue.engine.*;
import ccaue.engine.Board.Hex;
import java.awt.*;
import java.awt.event.MouseEvent;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.util.*;
import java.util.List;
import javax.swing.*;

/**
 * A click means the piece drawn on top there (core v0.251.0 PieceHit; Mark, 2 Jan 2027, from his Akragas game bf98a6: "I
 * could never get Daphaeus to be ordered ... Ability to order the unit with attached leader, the unit and leader
 * individually or the leader alone is fundamental"). In every view (Blocks flat and tilted, with and without the Leader's
 * standard; One block flat and tilted; Labels; Figures flat and tilted), at two zooms, on his opening position:
 * <ul>
 * <li>every unit and Leader on the board was recorded as drawn, shows at least 15% of itself and 9 mm2 (normal zoom),
 *     and the middle of what shows of it means that piece (core v0.251.1);</li>
 * <li>where the Leader shows between his unit's blocks, a press there orders him alone (printed: how many views have such
 *     a gap);</li>
 * <li>Order Two Units Right, the Medium Cavalry with its Leader: the unit's click orders the unit (its Leader goes with it,
 *     one order), the Leader's click orders him alone, both clicks order both;</li>
 * <li>Inspired Center Leadership, Daphaeus with his Heavy Infantry: either click orders both.</li>
 * <li>A Leader alone in his hex (Daphaeus, his Heavy Infantry set up a hex forward): his click orders him.</li>
 * <li>His game's turn 9 (Order Mounted Troops; record in LeaderClickCheck-bf98a6.txt): a press on each Leader orders him alone.</li>
 * </ul>
 * Prints ALL OK.
 * Run: tools/dev_build.sh; javac -cp "build/mod:$V/*" -d /tmp/h harness/ccaue/ui/LeaderClickCheck.java;
 *      xvfb-run java -Dccaue.art=art -cp "/tmp/h:build/mod:$V/*" ccaue.ui.LeaderClickCheck
 */
public final class LeaderClickCheck {
  static int fails, oks;
  static void check(String what, boolean ok) { if (!ok || Boolean.getBoolean("verbose")) System.out.println((ok ? "ok    " : "FAIL  ") + what); if (ok) oks++; else fails++; }
  static final String START = "CONCEDE|START|AI:TOP:STANDARD:0.1.428:ccaue-bots@1|BY:BOTTOM:O:Mark B|CE1|CMD_NOW|DS2|END_CONFIRM|EP3|EP4|EPIC_R2|FS_PAUSE|LR1|LU1|OA1|OB1|PR2|RS1|RV1|SEEDED|~SL:a7b99753dc9687a3c5e70d873bbc7d7114db31290fabae6e58672cecda2a13d7";
  static final int CAV = 24, CAV_L = 28, HI = 21, DAPH = 27;
  /** name, figures, labels, one block, tilted, standard */
  static final Object[][] VIEWS = {
    { "Blocks flat", false, false, false, false, false }, { "Blocks flat, standard", false, false, false, false, true },
    { "Blocks tilted", false, false, false, true, false }, { "Blocks tilted, standard", false, false, false, true, true },
    { "One block flat", false, false, true, false, false }, { "One block tilted", false, false, true, true, false },
    { "Labels", false, true, false, false, false },
    { "Figures flat", true, false, false, false, false }, { "Figures tilted", true, false, false, true, false } };

  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccaue.art", "art"));
    ViewOptions.setQuiet(ViewOptions.Opt.SOUND, false);
    ViewOptions.setQuiet(ViewOptions.Opt.ANIMATION, false);
    ViewOptions.setQuiet(ViewOptions.Opt.MOVE_ANIM, false);
    for (Object[] v : VIEWS) for (double zoom : new double[] { 1, 2.5 }) {
      String tag = v[0] + " x" + zoom + ": ";
      // the Medium Cavalry and its Leader, Order Two Units Right
      Set<Integer> r;
      r = clicks(v, zoom, tag, "ORDER_2_RIGHT", List.of(), CAV);
      check(tag + "the unit's click orders the unit alone, its Leader going with it (" + r + ")", r.contains(CAV) && !r.contains(CAV_L));
      r = clicks(v, zoom, tag, "ORDER_2_RIGHT", List.of(), CAV_L);
      check(tag + "the Leader's click orders him alone (" + r + ")", r.contains(CAV_L) && !r.contains(CAV));
      int g0 = gaps;
      r = clicks(v, zoom, tag, "ORDER_2_RIGHT", List.of(), -CAV_L);
      if (gaps > g0) check(tag + "a press where the Leader shows between the blocks orders him alone (" + r + ")", r.contains(CAV_L) && !r.contains(CAV));
      r = clicks(v, zoom, tag, "ORDER_2_RIGHT", List.of(), CAV, CAV_L);
      check(tag + "both clicks order both (" + r + ")", r.contains(CAV) && r.contains(CAV_L));
      r = clicks(v, zoom, tag, "ORDER_2_RIGHT", List.of(), CAV_L, CAV);
      check(tag + "the Leader, then the unit, order both (" + r + ")", r.contains(CAV) && r.contains(CAV_L));
      // Daphaeus and his Heavy Infantry, Inspired Center Leadership
      r = clicks(v, zoom, tag, "INSPIRED_CENTER", List.of(), HI);
      check(tag + "Leadership card, the unit's click orders both (" + r + ")", r.contains(HI) && (r.contains(DAPH) || leaderGoes(r)));
      r = clicks(v, zoom, tag, "INSPIRED_CENTER", List.of(), DAPH);
      check(tag + "Leadership card, the Leader's click orders both (" + r + ")", r.contains(HI) && r.contains(DAPH));
      // Daphaeus alone in his hex (his Heavy Infantry set up a hex forward instead)
      lone = true;
      r = clicks(v, zoom, tag + "alone: ", "INSPIRED_CENTER", List.of(), DAPH);
      lone = false;
      check(tag + "a Leader alone is ordered by his click (" + r + ")", r.contains(DAPH) && !r.contains(HI));
    }
    turn9();
    System.out.println("gaps between blocks where a Leader shows, pressed: " + gaps + "; views with none: " + gapless);
    System.out.println(fails == 0 ? "ALL OK (" + oks + " checks)" : fails + " FAILED of " + (oks + fails)); System.exit(fails == 0 ? 0 : 1);
  }
  static boolean leaderGoes(Set<Integer> r) { return false; }
  /** His game's turn 9 (Order Mounted Troops ordered both mounted units by itself; his clicks there took the Medium
   *  Cavalry's order back and gave it again): a press on the middle of each Leader now orders him alone. */
  static void turn9() throws Exception {
    List<String> rec = java.nio.file.Files.readAllLines(java.nio.file.Paths.get(System.getProperty("bf98a6", "harness/ccaue/ui/LeaderClickCheck-bf98a6.txt")));
    for (Object[] v : VIEWS) for (int leader : new int[] { DAPH, CAV_L }) {
      Set<Integer> before = clicks(v, 1, v[0] + " turn 9: ", null, rec);
      Set<Integer> r = clicks(v, 1, v[0] + " turn 9: ", null, rec, leader);
      Set<Integer> added = new TreeSet<>(r); added.removeAll(before);
      check(v[0] + " turn 9: a press on Leader " + leader + " orders him alone (" + added + ", kept " + before + ")", added.equals(Set.of(leader)) && r.containsAll(before));
    }
  }
  static boolean lone;
  static int gaps; static Set<String> gapless = new TreeSet<>();
  /** Core v0.251.1: every unit and Leader drawn shows at least 15% of itself and 9 mm2 (at normal zoom) to press. */
  static void sizes(String tag, Game g, BoardCanvas b, double zoom) throws Exception {
    SwingUtilities.invokeAndWait(() -> {
      double pxPerMm = BoardCanvas.UNITS_PER_MM * b.scale;
      for (Piece q : g.pieces()) if (!q.gone && q.hex != null) {
        double share = b.hit.shownShare(q.id), mm2 = b.hit.shownArea(q.id) / (pxPerMm * pxPerMm);
        check(tag + "piece " + q.id + " shows " + Math.round(share * 100) + "% (" + Math.round(mm2) + " mm2)", share >= 0.15 && (zoom > 1 || mm2 >= 9));
      }
    });
  }
  /** A point inside the unit's joined block box where the Leader is the piece drawn on top, or null. */
  static Point gap(Game g, BoardCanvas b, int leader) {
    Piece l = g.piece(leader), u = g.unitAt(l.hex); if (u == null) return null;
    java.awt.geom.Rectangle2D ub = b.pieceBoxes.get(u.id); if (ub == null) return null;
    Point[] out = new Point[1];
    try { SwingUtilities.invokeAndWait(() -> {
      // the joined box is in the units the pieces are painted in: sample the screen round the Leader instead, and keep a
      // point the Leader owns that has the unit drawn on two sides of it (left and right, or above and below)
      Point2D m = b.hit.middle(leader); if (m == null) return;
      int span = (int) (BoardCanvas.R * b.scale * 1.2);
      for (int dy = -span; dy <= span && out[0] == null; dy += 2) for (int dx = -span; dx <= span && out[0] == null; dx += 2) {
        int x = (int) m.getX() + dx, y = (int) m.getY() + dy;
        if (b.hit.at(x, y) != leader) continue;
        boolean lr = run(b, x, y, -1, 0, u.id) && run(b, x, y, 1, 0, u.id), ud = run(b, x, y, 0, -1, u.id) && run(b, x, y, 0, 1, u.id);
        if (lr || ud) out[0] = new Point(x, y);
      }
    }); } catch (Exception e) { throw new RuntimeException(e); }
    return out[0];
  }
  static boolean run(BoardCanvas b, int x, int y, int sx, int sy, int unit) { for (int k = 1; k <= 12; k++) { int at = b.hit.at(x + sx * k, y + sy * k); if (at == unit) return true; } return false; }

  /** A new game at his opening, the card played, then a click on the middle of each piece named, as drawn; the pieces ordered. */
  static Set<Integer> clicks(Object[] v, double zoom, String tag, String card, List<String> more, int... ids) throws Exception {
    Object[] h = new Object[2];
    SwingUtilities.invokeAndWait(() -> {
      ViewOptions.setQuiet(ViewOptions.Opt.FIGURES, (Boolean) v[1]); ViewOptions.setQuiet(ViewOptions.Opt.V4_COUNTERS, (Boolean) v[2]);
      ViewOptions.setQuiet(ViewOptions.Opt.SINGLE_NUMBER, (Boolean) v[3]); ViewOptions.setQuiet(ViewOptions.Opt.SINGLE_ICONS, false);
      ViewOptions.setQuiet(ViewOptions.Opt.TILT, (Boolean) v[4]); ViewOptions.setQuiet(ViewOptions.Opt.LEADER_STANDARD, (Boolean) v[5]);
      List<String> rec = card == null ? new ArrayList<>(more) : new ArrayList<>(List.of(START, "PLAY_CARD|" + card)); if (card != null) rec.addAll(more);
      String text = Scenarios.text("001"); if (lone) text = text.replace("unit: BOTTOM HI 8,8 ", "unit: BOTTOM HI 8,7 ");
      Game g = Game.replay(Scenario.parse(text), rec);
      Standalone s = new Standalone(g); GamePanel p = s.panel = new GamePanel(s);
      p.setSize(1440, 875); Standalone.layout(p); p.refresh();
      BoardCanvas b = p.board(); b.userZoom = zoom; b.panX = b.panY = 0; b.layoutView();
      if (zoom > 1 && ids.length > 0) { Hex hx = g.piece(Math.abs(ids[0])).hex; for (int it = 0; it < 6; it++) { Point2D cc = b.centre(hx); Point2D s0 = b.toScreen(cc.getX(), cc.getY()); b.panX += b.getWidth() / 2.0 - s0.getX(); b.panY += b.getHeight() / 2.0 - s0.getY(); b.layoutView(); } }
      h[0] = g; h[1] = p;
    });
    Game g = (Game) h[0]; BoardCanvas b = ((GamePanel) h[1]).board();
    long t = System.currentTimeMillis();
    for (int id : ids) {
      paint(b, (Boolean) v[4]);
      Point2D[] m = new Point2D[1]; boolean[] all = { true };
      SwingUtilities.invokeAndWait(() -> {
        for (Piece q : g.pieces()) if (!q.gone && q.hex != null && !b.hit.ids().contains(q.id)) all[0] = false;
        m[0] = b.hit.middle(Math.abs(id));
      });
      check(tag + "every unit and Leader recorded as drawn", all[0]);
      int pid = Math.abs(id);
      if (ids.length == 1 || id == ids[0]) sizes(tag, g, b, zoom);
      Point pt;
      if (id < 0) {   // a gap between the unit's blocks where the Leader shows through
        pt = gap(g, b, pid);
        if (pt == null) { gapless.add(tag.replace("alone: ", "")); continue; }
        gaps++;
      } else {
        check(tag + "piece " + id + " shows", m[0] != null);
        if (m[0] == null) continue;
        pt = new Point((int) Math.round(m[0].getX()), (int) Math.round(m[0].getY()));
      }
      int at = b.hit.at(pt.x, pt.y);
      check(tag + "the " + (id < 0 ? "gap where Leader " + pid + " shows" : "middle of piece " + id) + " means it (got " + at + ")", at == pid);
      final Point fpt = pt;
      final long when = t += 5000;
      SwingUtilities.invokeAndWait(() -> { Hex hx = b.hexAt(fpt); b.click(hx, new MouseEvent(b, MouseEvent.MOUSE_CLICKED, when, 0, fpt.x, fpt.y, 1, false, MouseEvent.BUTTON1)); });
    }
    Set<Integer> out = new TreeSet<>();
    for (Piece q : g.pieces()) if (q.ordered || q.detached) out.add(q.id);
    return out;
  }
  static void paint(BoardCanvas b, boolean tilt) throws Exception {
    BufferedImage im = new BufferedImage(b.getWidth(), b.getHeight(), BufferedImage.TYPE_INT_RGB);
    SwingUtilities.invokeAndWait(() -> { Graphics2D gr = im.createGraphics(); b.paintComponent(gr); gr.dispose(); });
    if (tilt) for (int q = 0; q < 60; q++) { Thread.sleep(20); SwingUtilities.invokeAndWait(() -> { }); }
    SwingUtilities.invokeAndWait(() -> { Graphics2D gr = im.createGraphics(); b.paintComponent(gr); gr.dispose(); });
  }
}
