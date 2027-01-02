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
 * <li>every unit and Leader on the board was recorded as drawn, and the middle of what shows of it means that piece;</li>
 * <li>Order Two Units Right, the Medium Cavalry with its Leader: the unit's click orders the unit (its Leader goes with it,
 *     one order), the Leader's click orders him alone, both clicks order both;</li>
 * <li>Inspired Center Leadership, Daphaeus with his Heavy Infantry: either click orders both.</li>
 * <li>A Leader alone in his hex (Daphaeus, once the Heavy Infantry has gone): his click orders him.</li>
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
    System.out.println(fails == 0 ? "ALL OK (" + oks + " checks)" : fails + " FAILED of " + (oks + fails)); System.exit(fails == 0 ? 0 : 1);
  }
  static boolean leaderGoes(Set<Integer> r) { return false; }
  static boolean lone;

  /** A new game at his opening, the card played, then a click on the middle of each piece named, as drawn; the pieces ordered. */
  static Set<Integer> clicks(Object[] v, double zoom, String tag, String card, List<String> more, int... ids) throws Exception {
    Object[] h = new Object[2];
    SwingUtilities.invokeAndWait(() -> {
      ViewOptions.setQuiet(ViewOptions.Opt.FIGURES, (Boolean) v[1]); ViewOptions.setQuiet(ViewOptions.Opt.V4_COUNTERS, (Boolean) v[2]);
      ViewOptions.setQuiet(ViewOptions.Opt.SINGLE_NUMBER, (Boolean) v[3]); ViewOptions.setQuiet(ViewOptions.Opt.SINGLE_ICONS, false);
      ViewOptions.setQuiet(ViewOptions.Opt.TILT, (Boolean) v[4]); ViewOptions.setQuiet(ViewOptions.Opt.LEADER_STANDARD, (Boolean) v[5]);
      List<String> rec = new ArrayList<>(List.of(START, "PLAY_CARD|" + card)); rec.addAll(more);
      String text = Scenarios.text("001"); if (lone) text = text.replace("unit: BOTTOM HI 8,8 ", "unit: BOTTOM HI 8,7 ");
      Game g = Game.replay(Scenario.parse(text), rec);
      Standalone s = new Standalone(g); GamePanel p = s.panel = new GamePanel(s);
      p.setSize(1440, 875); Standalone.layout(p); p.refresh();
      BoardCanvas b = p.board(); b.userZoom = zoom; b.panX = b.panY = 0; b.layoutView();
      if (zoom > 1) { Hex hx = g.piece(ids[0]).hex; for (int it = 0; it < 6; it++) { Point2D cc = b.centre(hx); Point2D s0 = b.toScreen(cc.getX(), cc.getY()); b.panX += b.getWidth() / 2.0 - s0.getX(); b.panY += b.getHeight() / 2.0 - s0.getY(); b.layoutView(); } }
      h[0] = g; h[1] = p;
    });
    Game g = (Game) h[0]; BoardCanvas b = ((GamePanel) h[1]).board();
    long t = System.currentTimeMillis();
    for (int id : ids) {
      paint(b, (Boolean) v[4]);
      Point2D[] m = new Point2D[1]; boolean[] all = { true };
      SwingUtilities.invokeAndWait(() -> {
        for (Piece q : g.pieces()) if (!q.gone && q.hex != null && !b.hit.ids().contains(q.id)) all[0] = false;
        m[0] = b.hit.middle(id);
      });
      check(tag + "every unit and Leader recorded as drawn", all[0]);
      check(tag + "piece " + id + " shows", m[0] != null);
      if (m[0] == null) continue;
      Point pt = new Point((int) Math.round(m[0].getX()), (int) Math.round(m[0].getY()));
      int at = b.hit.at(pt.x, pt.y);
      check(tag + "the middle of piece " + id + " means it (got " + at + ")", at == id);
      final long when = t += 5000;
      SwingUtilities.invokeAndWait(() -> { Hex hx = b.hexAt(pt); b.click(hx, new MouseEvent(b, MouseEvent.MOUSE_CLICKED, when, 0, pt.x, pt.y, 1, false, MouseEvent.BUTTON1)); });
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
