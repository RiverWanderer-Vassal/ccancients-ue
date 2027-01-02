// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.engine;

import ccue.engine.Side;
import java.util.*;
import java.util.concurrent.*;

/**
 * Varrobot's tree search (stage 1 of the route to Bernabotte's level; Mark, 1 Jan 2027: "start working on getting Varrobot
 * up to the level of Bernabotte"): Information-Set Monte Carlo Tree Search over the orders, moves and battles of its own
 * turn, on the pattern of Napoleonics' search (ccnue.engine.Ismcts). The Command card, and every decision outside those
 * kinds, are {@link TurnPlanner}'s, whose chosen stance also plays the rest of each iteration.
 *
 * <p>Each iteration copies the game ({@link GameCopy}), deals the cards this side cannot see afresh ({@link TurnPlanner#redeal}),
 * walks a tree of its own decisions from the one in hand (the candidates are {@link HeuristicBot#candidates}), adds one new
 * node, plays on with the stance bot to the horizon (by default the end of its own turn), and scores the position with {@link TurnPlanner#eval}, squashed to (0, 1) around the root's score.
 * Dice are chance: the tree is keyed by the choices, not the positions (open loop). Choices are made by UCB over how often
 * each was available; a choice's value mixes its mean with its best follow-up's; the answer is the best-valued root choice.
 *
 * <p>The budget is a number of iterations, so the same Random gives the same answer on any number of threads (trees are
 * root-parallel, their iterations split by number). Settings (system properties, for tests): {@code ai.ts.iters} (600),
 * {@code ai.ts.horizon} (1: active-side changes before scoring; 2, through the enemy's reply, was passive: half the attacks), {@code ai.ts.c} (0.1), {@code ai.ts.scale} (4 blocks),
 * {@code ai.ts.n} (4 candidates a decision, with "done"), {@code ai.ts.pick} (visits), {@code ai.ts.bias} (0.5), {@code ai.ts.trees} (1), {@code ai.ts.threads} (1), {@code ai.ts.kinds}
 * (ORDER,MOVE,COMBAT). Standard two-player games only for now (Epic is stage 2).
 */
public final class TreeSearch implements ccue.ai.Bot<Game, Action> {
  static String sp(String k, String d) { return System.getProperty("ai.ts." + k, d); }
  public int iters = Integer.parseInt(sp("iters", "600")), horizon = Integer.parseInt(sp("horizon", "1")), candN = Integer.parseInt(sp("n", "4")),
    trees = Integer.parseInt(sp("trees", "1")), threads = Integer.parseInt(sp("threads", "1"));
  public double cx = Double.parseDouble(sp("c", "0.1")), scale = Double.parseDouble(sp("scale", "4")),
    /** Closing with the enemy ({@code ai.ts.hunt}): blocks per hex beyond 2 between each unit and the nearest enemy, up to 6 (Napoleonics' search uses 0.22). */
    hunt = Double.parseDouble(sp("hunt", "0.2"));
  public final EnumSet<Decision.Kind> kinds = EnumSet.noneOf(Decision.Kind.class);
  { for (String k : sp("kinds", "ORDER,MOVE,COMBAT").split(",")) if (!k.isEmpty()) kinds.add(Decision.Kind.valueOf(k.trim())); }
  /** The answer: the most visited root choice ({@code ai.ts.pick=visits}) or the best valued of those tried often enough (value). */
  public boolean byVisits = !"value".equals(sp("pick", "visits"));
  /** Progressive bias ({@code ai.ts.bias}): the first-level bot's value of a choice, in blocks, added to its UCB score as bias/(n+1), so noise must beat the bot's own judgement. */
  public double bias = Double.parseDouble(sp("bias", "0.5"));
  static final int MIN_N = 4; static final double MIX = Double.parseDouble(sp("mix", "0.5"));

  public final TurnPlanner planner = new TurnPlanner();
  private String reason = "", last; private int lastHist = -1;
  public long searched, iterationsRun, abandoned, nanos;
  public String reason() { return reason; }

  static final class Edge { final Action a; final String why; final double prior; int n, avail; double w; Node next;
    Edge(Action a, String why, double prior) { this.a = a; this.why = why; this.prior = prior; } }
  static final class Node { final Map<String, Edge> edges = new LinkedHashMap<>(); boolean mine = true; }
  static String key(Action a) { return a.type + "|" + String.join("|", a.args); }
  static Action fresh(Action a) { return new Action(a.type, a.args.toArray(new String[0])); }

  boolean searchable(Game g, Decision d) {
    return d != null && kinds.contains(d.kind) && g.epic == null && g.solo == null && g.allies == null && d.side != null;
  }

  public Action choose(Game g, Random r) {
    Decision d = g.decision();
    String k = String.valueOf(d); int h = g.historySize();
    boolean again = k.equals(last) && h == lastHist; last = k; lastHist = h;
    if (again || !searchable(g, d)) { Action a = planner.choose(g, r); reason = planner.reason(); return a; }
    long t0 = System.nanoTime(), seed = r.nextLong();
    try {
      HeuristicBot lb = HeuristicBot.stance(planner.stanceNow());
      List<HeuristicBot.Cand> root = lb.candidates(g, d, candN);
      if (root.size() < 2) { Action a = planner.choose(g, r); reason = planner.reason(); return a; }
      searched++;
      Side me = d.side; double v0 = value(g, me);
      Node tree;
      if (trees <= 1) { tree = new Node(); for (int i = 0; i < iters; i++) iterate(tree, g, me, v0, seed + 7919L * i); }
      else tree = parallel(g, me, v0, seed);
      Edge best = null; int most = 0;
      for (Edge e : tree.edges.values()) most = Math.max(most, e.n);
      if (byVisits) { for (Edge e : tree.edges.values()) if (best == null || e.n > best.n || (e.n == best.n && q(e) > q(best))) best = e; }
      else for (Edge e : tree.edges.values()) if (e.n >= Math.max(MIN_N, most / 4) && (best == null || q(e) > q(best))) best = e;
      if (best == null) { Action a = planner.choose(g, r); reason = planner.reason(); return a; }
      reason = best.why + String.format(Locale.ROOT, " [tree search: %d of %d visits, outlook %.0f%%]", best.n, iters, 100 * q(best));
      return fresh(best.a);
    } catch (RuntimeException e) {
      Action a = planner.choose(g, r); reason = planner.reason(); return a;
    } finally { nanos += System.nanoTime() - t0; }
  }

  private Node parallel(Game g, Side me, double v0, long seed) {
    List<Callable<Node>> jobs = new ArrayList<>();
    for (int t = 0; t < trees; t++) { final int tt = t;
      jobs.add(() -> { Node n = new Node(); for (int i = tt; i < iters; i += trees) iterate(n, g, me, v0, seed + 7919L * i); return n; }); }
    List<Node> done = new ArrayList<>();
    try {
      if (threads <= 1) for (Callable<Node> j : jobs) done.add(j.call());
      else for (Future<Node> f : pool(Math.min(threads, trees)).invokeAll(jobs)) done.add(f.get());
    } catch (Exception e) { throw new RuntimeException(e); }
    Node sum = new Node();
    Map<String, List<Node>> below = new HashMap<>();
    for (Node n : done) for (Map.Entry<String, Edge> e : n.edges.entrySet()) { Edge x = e.getValue();
      Edge s = sum.edges.computeIfAbsent(e.getKey(), kk -> new Edge(x.a, x.why, x.prior)); s.n += x.n; s.w += q(x) * x.n; s.avail += x.avail; }
    return sum;
  }

  double q(Edge e) {
    double m = e.w / Math.max(1, e.n);
    if (e.next == null || e.next.edges.isEmpty()) return m;
    double best = Double.NaN; boolean mineBelow = e.next.mine;
    for (Edge c : e.next.edges.values()) if (c.n >= MIN_N) { double v = q(c); if (Double.isNaN(best) || (mineBelow ? v > best : v < best)) best = v; }
    return Double.isNaN(best) ? m : (1 - MIX) * m + MIX * best;
  }

  /** One iteration: a fresh deal, down the tree, one new node, the stance bots to the horizon, the score back up the path. */
  private void iterate(Node root, Game g, Side me, double v0, long seed) {
    Random rr = new Random(seed);
    Game c = GameCopy.of(g, rr); if (c == null) return;
    TurnPlanner.redeal(c, me, rr);
    HeuristicBot[] pol = new HeuristicBot[2];
    pol[me.ordinal()] = HeuristicBot.stance(planner.stanceNow()); pol[me.other().ordinal()] = HeuristicBot.stance(TurnPlanner.OPP);
    HeuristicBot lb = pol[me.ordinal()];
    RandomPlayer rp = new RandomPlayer(rr);
    List<Edge> path = new ArrayList<>();
    Node node = root; boolean inTree = true;
    Side act = c.active(); int changes = 0, steps = 0, fails = 0;
    synchronized (this) { iterationsRun++; }
    while (c.phase() != Game.Phase.OVER && steps++ < 1500) {
      Decision d = c.decision(); if (d == null) break;
      if (c.active() != act) { act = c.active(); if (++changes >= horizon) break; }
      Action a = null;
      if (inTree && node != null && changes == 0 && d.side == me && searchable(c, d)) {
        List<HeuristicBot.Cand> cs = lb.candidates(c, d, candN);
        if (cs.size() >= 2) {
          List<Edge> av = new ArrayList<>();
          for (HeuristicBot.Cand k : cs) av.add(node.edges.computeIfAbsent(key(k.action), x -> new Edge(k.action, k.why, k.value)));
          Edge pick = null;
          for (Edge e : av) if (e.n == 0 && (pick == null || e.prior > pick.prior)) pick = e;
          if (pick != null) inTree = false;   // expansion: the one new node of this iteration
          else { double bv = -1e18;
            for (Edge e : av) { double u = q(e) + cx * Math.sqrt(Math.log(Math.max(1, e.avail)) / e.n) + bias * Math.max(-3, Math.min(3, e.prior)) / (e.n + 1); if (u > bv) { bv = u; pick = e; } } }
          for (Edge e : av) e.avail++;
          path.add(pick);
          if (inTree) { if (pick.next == null) pick.next = new Node(); node = pick.next; }
          a = fresh(pick.a);
        }
      }
      if (a == null) a = fails > 0 ? rp.choose(c) : pol[d.side.ordinal()].choose(c, rr);
      try { c.apply(a); fails = 0; }
      catch (RuntimeException e) {
        if (!path.isEmpty() && key(path.get(path.size() - 1).a).equals(key(a))) { synchronized (this) { abandoned++; } return; }
        if (++fails > 30) break;
      }
    }
    double v = value(c, me), q = 1 / (1 + Math.exp(-(v - v0) / scale));
    for (Edge e : path) { e.n++; e.w += q; }
  }

  /** The position for {@code me}: the planner's score, less a little for each unit far from the enemy. */
  double value(Game c, Side me) {
    double v = TurnPlanner.eval(c, me);
    if (hunt > 0 && c.phase() != Game.Phase.OVER) for (Piece p : c.units(me)) if (!p.isLeader() && p.hex != null) v -= hunt * Math.min(6, Math.max(0, HeuristicBot.distEnemy(c, p.hex, me) - 2));
    return v;
  }

  private static final Map<Integer, ExecutorService> POOLS = new HashMap<>();
  static synchronized ExecutorService pool(int n) {
    return POOLS.computeIfAbsent(n, k -> Executors.newFixedThreadPool(k, rr -> { Thread t = new Thread(rr, "tree-search"); t.setDaemon(true); t.setPriority(Thread.MIN_PRIORITY); return t; }));
  }
}
