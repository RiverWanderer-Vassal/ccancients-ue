// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.perf;

import ccaue.engine.*;
import ccue.engine.Side;
import ccue.results.GameLog;
import java.nio.file.*;
import java.util.*;

/**
 * The script of the responsiveness benchmark: a played game's steps, who took each (army and position), and the pause
 * before it as played (.times). Written as one line per step: index TAB seat TAB pause-ms TAB encoded action.
 * Replays the history headless to find each step's seat (Seats.forDecision / toFinish) and checks the replay.
 *   java -cp build/mod:<VASSAL lib>/*:bench ccaue.perf.BenchPlan <log.vlog> <log.times or -> <out plan.tsv>
 */
public final class BenchPlan {
  public static void main(String[] a) throws Exception {
    GameLog log = ccaue.ui.GameFilm.read(Paths.get(a[0]));
    Scenario sc = Scenario.parse(ccaue.ui.Scenarios.text(log.scenarioRef));
    int[] dropped = new int[1];
    List<String> hist = ccaue.ui.GameFilm.asPlayed(log.history, sc, dropped);
    long[] at = new long[hist.size() + 1];
    if (!a[1].equals("-")) for (String l : Files.readAllLines(Paths.get(a[1]))) {
      String[] f = l.split("\t"); if (f.length < 2) continue;
      try { int i = Integer.parseInt(f[0]); if (i < at.length) at[i] = Long.parseLong(f[1]); } catch (NumberFormatException e) { }
    }
    Game g = new Game(sc, new Random(0));
    StringBuilder out = new StringBuilder("# " + log.scenarioRef + "\t" + hist.size() + " steps\tdropped " + dropped[0] + "\n");
    Map<String, Integer> per = new TreeMap<>();
    for (int i = 0; i < hist.size(); i++) {
      Action x = Action.decode(hist.get(i));
      String seat = seatOf(g, x);
      long pause = i == 0 || at[i] == 0 || at[i - 1] == 0 ? 0 : Math.max(0, at[i] - at[i - 1]);
      out.append(i).append('\t').append(seat).append('\t').append(pause).append('\t').append(hist.get(i)).append('\n');
      per.merge(seat, 1, Integer::sum);
      g.applyRecorded(x);
    }
    Files.write(Paths.get(a[2]), out.toString().getBytes("UTF-8"));
    System.out.println("steps " + hist.size() + " (dropped repeats " + dropped[0] + "), players " + Seats.players(g) + ", by seat " + per);
  }

  /** The army and position that took this step: "-" for steps before the battle starts (the host's). */
  static String seatOf(Game g, Action x) {
    Decision d = g.decision();
    if (x.type == Action.Type.NOTE && x.args.size() > 2) {   // NOTE|kind|SIDE|seat
      try { Side s = Side.valueOf(x.arg(1)); char p = x.arg(2).isEmpty() ? 'O' : x.arg(2).charAt(0); return s.name() + ":" + Seats.positionOf(Seats.players(g), p); } catch (RuntimeException e) { }
    }
    if (d == null || d.side == null) return "-";
    int n = Seats.players(g);
    if (n <= 2) return d.side.name() + ":O";
    String fd = Seats.forDecision(g, d);
    if (finishing(x)) fd = Seats.toFinish(g, d);
    Piece pc = null;
    if (!x.args.isEmpty()) try { pc = g.piece(Integer.parseInt(x.arg(0))); } catch (RuntimeException e) { }
    if (pc == null && d.subject > 0) pc = g.piece(d.subject);
    if (pc != null && !finishing(x)) { String of = Seats.ofPiece(g, pc); StringBuilder b = new StringBuilder(); for (char ch : of.toCharArray()) if (fd.indexOf(ch) >= 0 || fd.equals(Seats.ALL)) b.append(ch); if (b.length() > 0) fd = b.toString(); }
    char pick = 'O';
    if (fd.indexOf('O') < 0 && !fd.isEmpty()) pick = fd.charAt(0);
    return d.side.name() + ":" + Seats.positionOf(n, pick);
  }
  static boolean finishing(Action x) { String t = x.type.name(); return t.endsWith("_DONE") || t.startsWith("FINISH") || t.equals("DONE"); }
}
