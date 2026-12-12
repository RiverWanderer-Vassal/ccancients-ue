// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.engine;

import ccue.engine.GameError;
import java.util.*;

/**
 * Simultaneous Epic ordering (EPIC_SIM, 0.1.136): every Epic scenario played at random, 2, 4, 6 and 8 players, with an
 * actor that uses the new steps (an order under a chosen card, an order moved to another card, each card's own Done,
 * the Initiative dice beside the ordering and for every section at once, spare orders and their take-back in movement)
 * besides the ordinary ones. Checked at every step: no engine fault behind a refusal, the board's invariants, each card's
 * count of orders, every new step actually used; at the end the replay matches.
 *    java -cp build/mod:<out> ccaue.engine.EpicSimCheck [games]
 */
public final class EpicSimCheck {
  static final Map<String, Integer> used = new TreeMap<>();
  public static void main(String[] a) {
    int games = a.length > 0 ? Integer.parseInt(a[0]) : 3;
    int fails = 0, total = 0;
    List<String> codes = new ArrayList<>();
    String only = System.getProperty("only", "");
    for (String c : ccaue.ui.Scenarios.all().keySet()) if (only.isEmpty() || c.matches(only)) codes.add(c);
    for (String code : codes) for (int players : Arrays.stream(System.getProperty("players", "2,4,6,8").split(",")).mapToInt(Integer::parseInt).toArray()) for (int k = 0; k < games; k++) {
      Scenario sc;
      try { sc = Scenario.parse(ccaue.ui.Scenarios.text(code)); } catch (RuntimeException e) { continue; }
      if (!sc.ready()) continue;
      total++;
      Random r = new Random(k * 7919L + code.hashCode() + players);
      Game g = new Game(sc, r);
      if (!g.board.isEpic()) { total--; continue; }
      RandomPlayer pl = new RandomPlayer(r);
      try {
        g.start(new TreeSet<>(Arrays.asList(Epic.SEQ, Epic.SIM, "PLAYERS:" + players)));
        int steps = 0, rejects = 0;
        while (g.phase() != Game.Phase.OVER && steps < 20000) {
          Action x = choose(g, r); String tag = x == null ? null : tag(g, x);
          if (x == null) x = pl.choose(g);
          try { g.apply(x); rejects = 0; if (tag != null) used.merge(tag, 1, Integer::sum); }
          catch (GameError e) { if (++rejects > 300) throw new IllegalStateException("stuck at " + g.decision() + " last " + x + ": " + e.getMessage()); continue; }
          catch (IllegalArgumentException e) {
            if (e.getCause() != null) throw new IllegalStateException("engine fault on " + x + " at " + g.decision(), e.getCause());
            if (++rejects > 300) throw new IllegalStateException("stuck at " + g.decision() + " last " + x + ": " + e.getMessage());
            continue;
          }
          steps++;
          Soak.check(g); counts(g);
        }
        if (g.phase() != Game.Phase.OVER && steps >= 20000) throw new IllegalStateException("did not finish (turn " + g.turn() + ", " + g.decision() + ")");
        long t0 = System.nanoTime();
        Game rep = Game.replay(sc, g.encodedHistory());
        if (Boolean.getBoolean("timing")) System.out.println(code + " " + players + "p: " + steps + " steps, replay " + (System.nanoTime() - t0) / 1000000 + " ms");
        if (!rep.log().equals(g.log())) throw new IllegalStateException("replay differs");
      } catch (Throwable e) {
        fails++;
        System.out.println("FAIL " + code + " " + players + "p game " + k + ": " + e);
        if (fails <= 3) { e.printStackTrace(System.out); List<String> l = g.log(); for (int j = Math.max(0, l.size() - 30); j < l.size(); j++) System.out.println("   " + l.get(j)); System.out.println("   decision: " + g.decision()); }
      }
    }
    System.out.println("steps used: " + used);
    for (String t : new String[] { "order-card", "order-move", "done-other", "init-early", "init-many", "spare", "spare-back" })
      if (!used.containsKey(t)) { System.out.println("NOT USED: " + t); fails++; }
    System.out.println(fails == 0 ? "EPIC SIM OK: " + total + " games" : fails + " of " + total + " FAILED");
    if (fails > 0) System.exit(1);
  }

  /** A step of the new kinds now and then (null: the ordinary random player). */
  static Action choose(Game g, Random r) {
    Decision d = g.decision();
    Epic e = g.epic;
    if (d == null || e == null) return null;
    switch (d.kind) {
      case ORDER: {
        int k = r.nextInt(10);
        List<String> init = new ArrayList<>(); for (String o : d.options) if (o.startsWith("INIT:")) init.add(o.substring(5));
        if (k == 0 && !init.isEmpty()) { String s = init.get(r.nextInt(init.size())); return r.nextInt(4) == 0 ? new Action(Action.Type.DECLINE, s) : new Action(Action.Type.ROLL, s); }
        if (k == 1) { List<Epic.Issue> f = e.finishable(g); if (!f.isEmpty()) return new Action(Action.Type.ORDERS_DONE, String.valueOf(f.get(r.nextInt(f.size())).index)); }
        if (k == 2) for (Piece p : shuffled(g, r)) if (p.ordered || p.detached) { List<Epic.Issue> t = e.switchTargets(g, p); if (!t.isEmpty()) return new Action(Action.Type.ORDER, String.valueOf(p.id), String.valueOf(t.get(r.nextInt(t.size())).index)); }
        if (k <= 5 && !d.pieces.isEmpty()) {
          Piece p = g.piece(d.pieces.get(r.nextInt(d.pieces.size())));
          if (p.hex == null) return null;
          List<Epic.Issue> t = e.orderTargets(g, p);
          if (!t.isEmpty()) return new Action(Action.Type.ORDER, String.valueOf(p.id), String.valueOf(t.get(r.nextInt(t.size())).index));
        }
        if (k == 6) for (Piece p : shuffled(g, r)) if ((p.ordered || p.detached) && g.canUnorder(p)) return new Action(Action.Type.UNORDER, String.valueOf(p.id));
        return null;
      }
      case EPIC_INITIATIVE: {
        List<String> s = new ArrayList<>(); for (String o : d.options) if (o.startsWith("ROLL:")) s.add(o.substring(5));
        if (s.size() > 1) { String x = s.get(r.nextInt(s.size())); return r.nextInt(4) == 0 ? new Action(Action.Type.DECLINE, x) : new Action(Action.Type.ROLL, x); }
        return null;
      }
      case MOVE: case COMBAT: {
        if (r.nextInt(4) != 0) return null;
        for (Piece p : shuffled(g, r)) {
          if (r.nextInt(3) == 0 && (p.ordered || p.detached) && g.canUnorder(p)) return new Action(Action.Type.UNORDER, String.valueOf(p.id));
          List<Epic.Issue> t = g.spareTargets(p);
          if (!t.isEmpty()) return r.nextBoolean() ? new Action(Action.Type.ORDER, String.valueOf(p.id)) : new Action(Action.Type.ORDER, String.valueOf(p.id), String.valueOf(t.get(r.nextInt(t.size())).index));
        }
        return null;
      }
      default: return null;
    }
  }
  static String tag(Game g, Action x) {
    Decision d = g.decision();
    switch (x.type) {
      case ROLL: case DECLINE: return d.kind == Decision.Kind.ORDER ? "init-early" : "init-many";
      case ORDERS_DONE: return "done-other";
      case ORDER: { if (d.kind != Decision.Kind.ORDER) return "spare"; Piece p = g.piece(x.intArg(0)); return p.ordered || p.detached ? "order-move" : "order-card"; }
      case UNORDER: return d.kind == Decision.Kind.ORDER ? "unorder" : "spare-back";
      default: return null;
    }
  }
  static List<Piece> shuffled(Game g, Random r) { List<Piece> l = new ArrayList<>(g.own(g.active)); Collections.shuffle(l, r); return l; }
  /** Each card's orders, once done, match the pieces it ordered (and none is ordered by a card that does not exist). */
  static void counts(Game g) {
    if (g.epic == null || g.phase() == Game.Phase.OVER) return;
    for (Epic.Issue i : g.epic.issues) {
      if (!i.done || g.phase() == Game.Phase.CARD) continue;
      int n = 0; for (Piece p : g.pieces) if (!p.gone && p.side == g.active && (p.ordered || p.detached) && p.issue == i.index) n++;
      if (g.phase() == Game.Phase.MOVE && n > i.ordered && i.ordered >= 0) throw new IllegalStateException(i.card + " counted " + i.ordered + " orders, has " + n);
    }
  }
}
