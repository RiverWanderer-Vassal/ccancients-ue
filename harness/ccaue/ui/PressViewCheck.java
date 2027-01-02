// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;
import ccaue.engine.*;
import ccaue.engine.Board.Hex;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.*;
import java.util.List;
import javax.swing.*;

/**
 * Which hex a press means, from what is drawn (core v0.252.0 PressCheck; tilted-board review, Mark 2 Jan 2027: "a
 * pervasive issue with associated mappings not aligning to the geometry of the tilted board"). Every pixel of the
 * battlefield is pressed: on a piece it must mean that piece's hex, on open ground the ground's hex; at most 1% wrong of
 * each (PressCheck.Result.ok). Views: Blocks, One block and Figures flat and tilted at 28, 45 and 70 degrees, Labels flat
 * (Labels never tilts); boards: Akragas (standard), Epic 1 (Epic) and Philippi JB21 (the largest, 26 x 19). A picture of
 * each view's wrong presses goes to -Dout (default /tmp/press-view). Prints ALL OK.
 * Run: tools/dev_build.sh; javac -cp "build/mod:$V/*" -d /tmp/h harness/ccaue/ui/PressViewCheck.java;
 *      xvfb-run -a -s "-screen 0 1440x900x24" java -Dccaue.art=art -cp "/tmp/h:build/mod:$V/*" ccaue.ui.PressViewCheck [codes]
 */
public final class PressViewCheck {
  /** name, figures, labels, one block, tilt elevation (0 = flat) */
  static final List<Object[]> VIEWS = new ArrayList<>();
  static {
    for (Object[] kind : new Object[][] { { "Blocks", false, false, false }, { "One block", false, false, true }, { "Figures", true, false, false } })
      for (int e : new int[] { 0, 28, 45, 70 }) VIEWS.add(new Object[] { kind[0] + (e == 0 ? " flat" : " tilted " + e), kind[1], kind[2], kind[3], e });
    VIEWS.add(new Object[] { "Labels flat", false, true, false, 0 });
  }

  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccaue.art", "art"));
    for (ViewOptions.Opt o : new ViewOptions.Opt[] { ViewOptions.Opt.SOUND, ViewOptions.Opt.ANIMATION, ViewOptions.Opt.MOVE_ANIM }) ViewOptions.setQuiet(o, false);
    java.io.File out = new java.io.File(System.getProperty("out", "/tmp/press-view")); out.mkdirs();
    String[] codes = a.length > 0 ? a : new String[] { "001", "EPIC01", "JB21" };
    int fails = 0, oks = 0;
    for (String code : codes) {
      Object[] hold = new Object[2];
      SwingUtilities.invokeAndWait(() -> {
        Game g = new Game(Scenario.parse(Scenarios.text(code)), new Random(3));
        Standalone s = new Standalone(g); GamePanel p = s.panel = new GamePanel(s);
        p.setSize(1440, 875); Standalone.layout(p); g.start();
        RandomPlayer rp = new RandomPlayer(new Random(5));   // set-up steps first (JB21: the Leaders placed), to the first card
        for (int step = 0; step < 2000 && g.decision() != null && g.decision().kind != Decision.Kind.PLAY_CARD && g.phase() != Game.Phase.OVER; step++) { try { g.apply(rp.choose(g)); } catch (RuntimeException e) { } }
        p.refresh(); hold[0] = g; hold[1] = p;
      });
      Game g = (Game) hold[0]; BoardCanvas b = ((GamePanel) hold[1]).board();
      for (Object[] v : VIEWS) { if (System.getProperty("views") != null && !((String) v[0]).matches(System.getProperty("views"))) continue;
        int elev = (Integer) v[4];
        SwingUtilities.invokeAndWait(() -> {
          ViewOptions.setQuiet(ViewOptions.Opt.FIGURES, (Boolean) v[1]); ViewOptions.setQuiet(ViewOptions.Opt.V4_COUNTERS, (Boolean) v[2]);
          ViewOptions.setQuiet(ViewOptions.Opt.SINGLE_NUMBER, (Boolean) v[3]); ViewOptions.setQuiet(ViewOptions.Opt.SINGLE_ICONS, false);
          ViewOptions.setQuiet(ViewOptions.Opt.TILT, elev > 0); if (elev > 0) b.tilt.setElevation(elev);
          b.userZoom = 1; b.panX = b.panY = 0; b.tiltSetup(); b.layoutView();
        });
        { paint(b); for (int q = 0; q < 60; q++) { Thread.sleep(20); SwingUtilities.invokeAndWait(() -> { }); } }   // the sharp board (and the first art) from the workers
        if (Boolean.getBoolean("diag")) {   // the board still changing between paints?
          BufferedImage i1 = paint(b); Thread.sleep(3000); SwingUtilities.invokeAndWait(() -> { }); BufferedImage i2 = paint(b); int diff = 0;
          for (int y = 0; y < i1.getHeight(); y++) for (int x = 0; x < i1.getWidth(); x++) if (i1.getRGB(x, y) != i2.getRGB(x, y)) diff++;
          System.out.println("      pixels changed between two paints 3 s apart: " + diff + "; scale " + b.scale);
        }
        Map<Integer, Hex> away = new HashMap<>();
        ccue.ui.PressCheck.Board<Hex> board = new ccue.ui.PressCheck.Board<Hex>() {
          public BufferedImage paint() { try { return PressViewCheck.paint(b); } catch (Exception e) { throw new RuntimeException(e); } }
          public List<Hex> occupied() {
            Set<Hex> hs = new LinkedHashSet<>();
            for (Piece q : g.pieces()) if (!q.gone && q.hex != null) hs.add(q.hex);
            List<Hex> l = new ArrayList<>(hs); l.sort(Comparator.comparingDouble(h -> -b.centre(h).getY())); return l;   // nearest the player first
          }
          public void hide(Hex hex, boolean hidden) {
            if (hidden) { for (Piece q : g.pieces()) if (!q.gone && hex.equals(q.hex)) { away.put(q.id, q.hex); q.hex = null; } }
            else { for (Map.Entry<Integer, Hex> e : away.entrySet()) g.piece(e.getKey()).hex = e.getValue(); away.clear(); }
          }
          public Hex ground(int x, int y) { return b.groundHexAt(x + 0.5, y + 0.5); }   // the pixel's centre, as hexAt
          public Hex press(int x, int y) { return b.hexAt(new Point(x, y)); }
        };
        ccue.ui.PressCheck.Result r = ccue.ui.PressCheck.measure(board);
        String tag = code + " " + v[0];
        boolean ok = r.ok() && r.hexes > 0;
        System.out.println((ok ? "ok    " : "FAIL  ") + tag + ": " + r);
        if (Boolean.getBoolean("diag")) {   // the wrong presses on pieces: nothing recorded there, or another piece on top
          int none = 0, other = 0, noneHalf = 0;
          for (int i = 0; i < r.wrong.length; i++) if (r.wrong[i] == 1) { int x = i % r.width, y = i / r.width; int at = b.hit.at(x, y); if (at < 0) { none++; if (b.hit.at(x + 0.5, y + 0.5) < 0) noneHalf++; } else other++; }
          Map<String, Integer> off = new TreeMap<>();
          for (int i = 0; i < r.wrong.length; i++) if (r.wrong[i] == 1 && b.hit.at(i % r.width + 0.5, i / r.width + 0.5) < 0) {
            int x = i % r.width, y = i / r.width; String best = "far";
            search: for (int rr = 1; rr <= 6; rr++) for (int dy = -rr; dy <= rr; dy++) for (int dx = -rr; dx <= rr; dx++) if (b.hit.at(x + dx + 0.5, y + dy + 0.5) >= 0) { best = dx + "," + dy; break search; }
            off.merge(best, 1, Integer::sum);
          }
          List<Map.Entry<String, Integer>> es = new ArrayList<>(off.entrySet()); es.sort((p1, p2) -> p2.getValue() - p1.getValue());
          System.out.println("      nearest recorded pixel: " + es.subList(0, Math.min(8, es.size())));
          System.out.println("      wrong on pieces: nothing recorded " + none + " (still nothing at the pixel centre " + noneHalf + "), another piece " + other);
        }
        if (ok) oks++; else fails++;
        if (!ok || Boolean.getBoolean("pictures"))
          javax.imageio.ImageIO.write(ccue.ui.PressCheck.picture(paint(b), r), "png", new java.io.File(out, tag.replace(' ', '_') + ".png"));
      }
    }
    System.out.println(fails == 0 ? "ALL OK (" + oks + " views)" : fails + " FAILED of " + (oks + fails));
    System.exit(fails == 0 ? 0 : 1);
  }

  static BufferedImage paint(BoardCanvas b) throws Exception {
    BufferedImage im = new BufferedImage(b.getWidth(), b.getHeight(), BufferedImage.TYPE_INT_RGB);
    SwingUtilities.invokeAndWait(() -> { Graphics2D gr = im.createGraphics(); b.paintComponent(gr); gr.dispose(); });
    return im;
  }
}
