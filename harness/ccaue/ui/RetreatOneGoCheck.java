// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;
import ccue.engine.GameError;

import ccaue.engine.*;
import ccaue.engine.Board.*;
import ccaue.engine.Action;
import java.awt.event.*;
import java.util.*;
import javax.swing.*;

/**
 * Retreats in one go (Mark, 19 Nov 2026): at every retreat with a choice in random games, every highlighted end hex is
 * one the unit can really end on, and one click on it makes the whole retreat (the steps as ordinary actions).
 */
public final class RetreatOneGoCheck {
  static long maxMs; static int gonePaths; static int decisions, multiStep, clicks, ends;
  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccaue.art", "art"));
    ViewOptions.setQuiet(ViewOptions.Opt.ANIMATION, false); ViewOptions.setQuiet(ViewOptions.Opt.MOVE_ANIM, false); ViewOptions.setQuiet(ViewOptions.Opt.SOUND, false);
    ViewOptions.setQuiet(ViewOptions.Opt.BATTLE_CLOSEUP, false);
    String[] codes = System.getProperty("codes", "001,002,003,004,005,006,007,008,009,010,EPIC01,MF20_Issus").split(",");
    int games = Integer.getInteger("games", 6);
    for (String code : codes) for (int s = 0; s < games; s++) run(code, s);
    System.out.println("RETREAT ONE GO OK: " + decisions + " retreat choices, " + ends + " end hexes checked, " + clicks + " one-click retreats (" + multiStep + " of several choices), slowest " + maxMs + " ms");
    if (decisions == 0 || multiStep == 0) { System.out.println("FAIL too few cases"); System.exit(1); }
    System.exit(0);
  }
  static void run(String code, int seed) throws Exception {
    Object[] h = new Object[3];
    SwingUtilities.invokeAndWait(() -> {
      String text; try { text = Scenarios.text(code); } catch (RuntimeException e) { text = null; }
      if (text == null) return;
      Game g = new Game(Scenario.parse(text), new Random(seed * 31 + code.hashCode()));
      Standalone s = new Standalone(g); GamePanel p = s.panel = new GamePanel(s);
      p.setSize(1440, 810); Standalone.layout(p); g.start(); p.refresh();
      h[0] = g; h[1] = p; h[2] = new RandomPlayer(new Random(seed + 7));
    });
    if (h[0] == null) { System.out.println(code + ": no such scenario"); return; }
    System.out.println(code + " game " + seed + " (" + decisions + " so far)");
    Game g = (Game) h[0]; GamePanel p = (GamePanel) h[1]; RandomPlayer rp = (RandomPlayer) h[2];
    BoardCanvas b = p.board();
    Random pick = new Random(seed); int[] subj = new int[1];
    for (int step = 0; step < 3000 && g.phase() != Game.Phase.OVER; step++) {
      Object[] r = new Object[2];
      SwingUtilities.invokeAndWait(() -> {
        Decision d = g.decision();
        if (d != null && d.kind == Decision.Kind.RETREAT && d.subject > 0) {
          long tq = System.nanoTime(); Map<Hex, List<Hex>> m = b.retreatEnds(); long ms = (System.nanoTime() - tq) / 1000000; maxMs = Math.max(maxMs, ms); if (ms > 300) System.out.println(code + " slow: " + ms + " ms at " + g.historySize() + " actions");
          if (d.hexes.size() > 1 || m.values().stream().anyMatch(w -> w.size() > 1)) {
            decisions++;
                        check(!m.isEmpty(), code + ": no end hexes for a retreat with a choice: hexes " + d.hexes + " canActOn " + b.c.canActOn(d) + " direct " + RetreatPaths.of(g) + " unit " + g.piece(d.subject) + " at " + g.piece(d.subject).hex);
            // early in a game (replays are cheap there): the ends match a brute-force search played on copies of the game
            if (g.historySize() < 500) { Map<Hex, List<Hex>> bf = new HashMap<>(); int gone0 = gonePaths; brute(g, g.encodedHistory(), d.subject, new ArrayList<>(), bf); boolean same = m.keySet().containsAll(bf.keySet()) && (gonePaths > gone0 || bf.keySet().equals(m.keySet()));
              if (!same) { System.setProperty("dbg", "true"); System.out.println("unit " + g.piece(d.subject) + " decision " + d.hexes + " prompt " + d); brute(g, g.encodedHistory(), d.subject, new ArrayList<>(), new HashMap<>()); }
              check(same, code + ": ends " + m.keySet() + " but by trying them " + bf.keySet()); ends += m.size(); }
            List<Hex> keys = new ArrayList<>(m.keySet());
            Hex end = keys.get(pick.nextInt(keys.size()));
            r[0] = end; r[1] = m.get(end).size();
            java.awt.geom.Point2D cp = b.centre(end); int sx = (int) (b.ox + cp.getX() * b.scale), sy = (int) (b.oy + cp.getY() * b.scale);
            MouseEvent ev = new MouseEvent(b, MouseEvent.MOUSE_CLICKED, System.currentTimeMillis(), 0, sx, sy, 1, false, MouseEvent.BUTTON1);
            subj[0] = d.subject;
            b.click(end, ev);
            return;
          }
        }
        Action ra = rp.choose(g); if (ra == null) { r[1] = -1; return; }
        try { g.apply(ra); } catch (GameError e) { }
        p.refresh();
      });
      if (r[1] != null && (Integer) r[1] < 0) break;   // the random player has nothing to do
      if (r[0] == null) continue;
      Hex end = (Hex) r[0]; int n = (Integer) r[1];
      clicks++; if (n > 1) multiStep++;
      long t0 = System.currentTimeMillis();
      while (true) {   // the queued steps run on timers
        Thread.sleep(40);
        boolean[] done = new boolean[1];
        SwingUtilities.invokeAndWait(() -> done[0] = b.retreatQueue == null || b.retreatQueue.isEmpty());
        if (done[0]) break;
        check(System.currentTimeMillis() - t0 < 10000, code + ": retreat steps never finished");
      }
      Thread.sleep(150);
      SwingUtilities.invokeAndWait(() -> {
        Piece u = g.piece(subj[0]); Decision d = g.decision();
        check(u.gone || end.equals(u.hex), code + ": the unit is on " + u.hex + ", not the chosen end hex " + end);   // gone: a marsh check on the way
        check(d == null || d.kind != Decision.Kind.RETREAT || d.subject != subj[0], code + ": still retreating after a one-click retreat to " + end);
      });
    }
  }
  /** Every end the retreat can reach, by trying each choice on a copy (marsh checks may eliminate the unit: then its last hex). */
  static void brute(Game g, List<String> base, int unit, List<Hex> path, Map<Hex, List<Hex>> out) {
    Game c = Game.replay(g.scenario, base);
    Hex last = c.piece(unit).hex;
    for (Hex h : path) { c.apply(new Action(Action.Type.RETREAT, h.toString())); if (!c.piece(unit).gone) last = c.piece(unit).hex; }
    Decision x = c.decision();
    if (x != null && x.kind == Decision.Kind.RETREAT && x.subject == unit && !x.hexes.isEmpty()) {
      for (Hex h : x.hexes) { List<Hex> p = new ArrayList<>(path); p.add(h); brute(g, base, unit, p, out); }
      return;
    }
    Piece u = c.piece(unit);
    if (Boolean.getBoolean("dbg")) { List<String> lg = c.log(); System.out.println("  path " + path + " -> " + u.hex + " gone " + u.gone + " blocks " + u.blocks + " | " + String.join(" / ", lg.subList(Math.max(0, lg.size() - 6), lg.size()))); }
    if (!u.gone) out.put(u.hex, path);
    else { gonePaths++; }   // eliminated where its retreat was blocked (or by a marsh check): where is not recorded
  }
  static void check(boolean ok, String what) { if (!ok) { System.out.println("FAIL " + what); System.exit(1); } }
}
