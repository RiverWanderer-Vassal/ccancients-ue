// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.engine;
import ccue.engine.Side;
import ccue.engine.GameError;

import java.nio.file.*;
import java.util.*;

/** Random-game soak: every scenario given, N games each; invariants checked after every action; replays must match. */
public final class Soak {
  public static void main(String[] a) throws Exception {
    int games = Integer.parseInt(a[0]); int fails = 0, total = 0, skipped = 0;
    Map<String, int[]> results = new TreeMap<>();
    Map<String, Integer> hits = new TreeMap<>();
    for (int i = 1; i < a.length; i++) {
      Scenario sc = Scenario.parse(new String(Files.readAllBytes(Paths.get(a[i])), "UTF-8"));
      if (!sc.ready() && !"1".equals(System.getProperty("all"))) { skipped++; continue; }
      if (System.getProperty("only") != null && !System.getProperty("only").equals(sc.code)) continue;
      for (int k = 0; k < games; k++) {
        total++;
        Random r = new Random(k * 7919L + i);
        Game g = new Game(sc, r);
        RandomPlayer pl = new RandomPlayer(r);
        try {
          { String op = System.getProperty("opts", ""); g.start(op.isEmpty() ? Collections.<String>emptySet() : new TreeSet<>(Arrays.asList(op.split(",")))); }
          int steps = 0, rejects = 0;
          while (g.phase() != Game.Phase.OVER && steps < Integer.getInteger("steps", 20000)) {
            Action x = pl.choose(g);
            Piece mp = null; Boolean bar = null;   // the Movement signs say what the move does (core MoveSigns): No Battle as the move sets it
            try {
              if (x.type == Action.Type.MOVE && g.phase() == Game.Phase.MOVE && !"OFF".equals(x.arg(1))) {
                mp = g.piece(x.intArg(0)); Integer n = g.destinations(mp).get(x.hex(1));
                if (n != null && !mp.isLeader()) bar = g.moveSigns(mp, x.hex(1), n)[1];
              }
            } catch (RuntimeException e) { bar = null; }
            Board.Hex lf = mp == null ? null : mp.hex;
            try { g.apply(x); rejects = 0; }
            catch (GameError e) {   // a random choice the engine rejects: try another (as CCSB: stuck after 200 in a row)
              if (++rejects > 200 && System.getProperty("trace") != null) { e.printStackTrace(System.out); System.out.println("procs " + g.procs); }
              if (rejects > 200) throw new IllegalStateException("stuck at " + g.decision() + " last " + x + ": " + e.getMessage());
              continue;
            }
            steps++;
            if (lf != null && mp.hex != null && Board.distance(lf, mp.hex) > 4) hits.merge(sc.code + " long move (passage, entry)", 1, Integer::sum);   // 604's Passage through the Hills and the like
            if (bar != null && mp.noBattle != bar) throw new IllegalStateException("No Battle sign " + bar + " but the move set noBattle " + mp.noBattle + " for " + mp + " at " + x);
            check(g);
          }
          if (g.phase() != Game.Phase.OVER && System.getProperty("trace") != null) for (Piece q : g.pieces()) if (q.hex != null) System.out.println("  at stall: " + q.side + " " + q.kind + " " + q.hex + " blocks=" + q.blocks + (q.isLeader() ? " leader" : ""));
          if (g.phase() != Game.Phase.OVER) throw new IllegalStateException("did not finish in " + steps + " steps (turn " + g.turn() + ", " + g.decision() + ")");
          String gp = System.getProperty("grep");
          if (gp != null) for (String l : g.log()) for (String kw : gp.split(gp.contains("|") ? "\\|" : ",")) if (l.contains(kw)) hits.merge(sc.code + " '" + kw + "'", 1, Integer::sum);
          Game rep = Game.replay(sc, g.encodedHistory());
          if (!rep.log().equals(g.log())) throw new IllegalStateException("replay differs");
          int[] res = results.computeIfAbsent(sc.code, x -> new int[3]);
          res[g.isDraw() ? 2 : g.winner() == Side.TOP ? 0 : 1]++;
        } catch (Throwable e) {
          fails++;
          System.out.println("FAIL " + sc.code + " game " + k + ": " + e);
          if (fails <= 3) { e.printStackTrace(System.out); List<String> l = g.log(); for (int j = Math.max(0, l.size() - 25); j < l.size(); j++) System.out.println("   " + l.get(j)); System.out.println("   decision: " + g.decision()); }
        }
      }
    }
    for (Map.Entry<String, int[]> e : results.entrySet()) System.out.println(e.getKey() + ": top " + e.getValue()[0] + ", bottom " + e.getValue()[1] + ", draw " + e.getValue()[2]);
    for (Map.Entry<String, Integer> e : hits.entrySet()) System.out.println("  log " + e.getKey() + ": " + e.getValue());
    System.out.println("Scenarios not yet ready (TODOs): " + skipped);
    System.out.println(fails == 0 ? "ALL " + total + " GAMES OK" : fails + " of " + total + " FAILED"); if (fails == 0) System.out.println("ALL OK");   // tools/test-all.sh
    if (fails > 0) System.exit(1);
  }
  static void check(Game g) {   // X45: two units may share a hex only mid-retreat or evade through the oxen carts
    if (g.allies != null) allies(g);
    Set<Board.Hex> units = new HashSet<>(), leaders = new HashSet<>();
    for (Piece p : g.pieces()) {
      if (p.gone || (p.hex == null && p.reserve != null)) continue;
      if (p.hex == null || !g.board.onBoard(p.hex)) throw new IllegalStateException("off board " + p);
      if (g.board.impassable(p.hex) && !g.ship(p) && !g.nileShip(p) && !p.fixed) throw new IllegalStateException("on impassable " + p);
      if (p.isLeader()) { if (!leaders.add(p.hex) && !(XRules.pairOn(g) && g.leadersAt(p.hex).size() == 2)) throw new IllegalStateException("two leaders " + p.hex); }   // X45: LEADER_PAIR allows two
      else { if (!p.emplaced && !units.add(p.hex) && !(XRules.passHex(g, p.hex) && g.phase == Game.Phase.COMBAT)) throw new IllegalStateException("two units " + p.hex); if (p.blocks < 1 || p.blocks > p.startBlocks) throw new IllegalStateException("blocks " + p); }
    }
  }
  /** A scenario's four-player game: no hand above its size, every card somewhere once, only the card player's army
   *  ordered, and the players' banners add up to their side's. */
  static void allies(Game g) {
    Allies al = g.allies;
    int n = g.deck.size() + g.deckTop.size() + g.discard.size() + (g.epic == null ? 0 : g.epic.playedCards.size()) + g.epic.drawn.size();
    for (String a : al.armies()) { int h = al.hand(a).size(); n += h; if (h > al.handSize(a) + (al.stage == 2 ? 1 : 0)) throw new IllegalStateException(a + " holds " + h + " cards"); }
    int all = 0; for (int c : g.makeupAll().values()) all += c;
    if (n != all) throw new IllegalStateException("cards " + n + " of " + all);
    for (Side s : Side.values()) if (g.hands.get(s) != al.hands.get(al.pointed.get(s))) throw new IllegalStateException("hand pointer " + s);
    if (al.acting() != null && al.side(al.acting()) != g.active && g.phase() != Game.Phase.OVER && g.turn() > 0) throw new IllegalStateException("acting " + al.acting() + " on the wrong side");
    if (g.phase() == Game.Phase.ORDER || g.phase() == Game.Phase.MOVE || g.phase() == Game.Phase.COMBAT)
      for (Piece p : g.pieces()) if (!p.gone && p.side == g.active && (p.ordered || p.detached) && !al.acting().equals(al.armyOf(p))) throw new IllegalStateException(p + " of " + al.armyOf(p) + " ordered in " + al.acting() + "'s card");
    for (Side s : Side.values()) { int w = 0; for (String a : al.armies(s)) w += al.won(a); if (w != g.banners(s)) throw new IllegalStateException(s + " players' banners " + w + " vs " + g.banners(s)); }
  }
}
