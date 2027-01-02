// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.engine;

import ccue.engine.Side;
import java.util.*;
import java.util.concurrent.*;

/**
 * Varrobot's turn planner (0.1.302; the Fable review of 9 Dec 2026, "Find why Varrobot loses to Yukibot"): the card to
 * play, and the style of the turn, are chosen by playing the turn out. For each card in hand and each of the
 * {@link HeuristicBot#stance stances}, the planner plays the rest of the game out on private copies ({@link GameCopy})
 * for three turns: its own turn with that card in that stance, the enemy's reply, and its own next turn. It plays every
 * pair several times with different dice, with the enemy's hand and the deck dealt again each time from the cards the
 * bot has not seen (it never peeks), scores where each ends (banners, blocks, and how close the heavy units are to the
 * enemy) and plays the card and stance with the best average. The rest of the turn (orders, moves, battles) is then the
 * first-level bot's ({@link HeuristicBot}) in the stance chosen.
 *
 * <ul>
 * <li>Standard two-player games only: in Epic and the solo card systems, and for a card choice with options, it is the
 *     first-level bot as before.</li>
 * <li>Replays: every random number comes from the Random it is given (the computer seat makes it from the game
 *     record), and each rollout has its own seed, so the same position and Random give the same choice on one thread or
 *     several.</li>
 * <li>The stance chosen is kept until its next card (through the enemy's reply). A game reloaded mid-turn carries on in the plain stance.</li>
 * <li>Core's {@code ccue.ai.Lookahead} was not used: its rollout policy is per side, not per candidate, and the stance is
 *     part of the candidate here (a seeding.md candidate for core: a rollout policy chosen by the candidate).</li>
 * </ul>
 * Settings (system properties, for tests): {@code ai.plan.samples} (6), {@code ai.plan.plies} (3), {@code ai.plan.threads}
 * (cores - 1, at most 4), {@code ai.plan.off} (true: the plain bot).
 */
public final class TurnPlanner implements ccue.ai.Bot<Game, Action> {
  static int prop(String k, int d) { String v = System.getProperty("ai.plan." + k); return v == null ? d : Integer.parseInt(v); }
  static final int SAMPLES = prop("samples", 6), PLIES = prop("plies", 3), OPP = prop("opp", 1),
    THREADS = prop("threads", Math.max(1, Math.min(4, Runtime.getRuntime().availableProcessors() - 1)));
  static final boolean OFF = Boolean.getBoolean("ai.plan.off");
  static final double E_BANNER = 4.0, E_ADV = 0.08;

  private final HeuristicBot[] bots = new HeuristicBot[HeuristicBot.STANCES];
  /** Tests only: adjusts every first-level bot this planner makes (paired matches of a bot change, planner against planner). */
  public java.util.function.Consumer<HeuristicBot> tweak = b -> { };
  { for (int i = 0; i < bots.length; i++) bots[i] = HeuristicBot.stance(i); }
  private HeuristicBot stance(int i) { HeuristicBot b = HeuristicBot.stance(i); tweak.accept(b); return b; }
  /** The stance of the last card choice (kept through the enemy's reply, for its defensive answers). */
  private int stance;
  private String reason = "";
  /** For tests: card choices searched, rollouts played, time spent. */
  public long searched, rollouts, nanos;

  public String reason() { return reason; }
  /** The stance of the turn in hand (for {@link TreeSearch}'s play-outs). */
  int stanceNow() { return stance; }

  public Action choose(Game g, Random r) {
    Decision d = g.decision();
    if (!OFF && d != null && d.kind == Decision.Kind.PLAY_CARD && g.solo == null && g.epic == null && d.options.isEmpty() && !d.cards.isEmpty()) {
      stance = 0;
      try { Action a = search(g, d, r); if (a != null) return a; } catch (RuntimeException e) { /* the plain bot below */ }
    }
    HeuristicBot b = bots[stance]; tweak.accept(b);
    Action a = b.choose(g, r); reason = b.reason(); return a;
  }
  private static final String[] STANCE_NAMES = { "steady", "assault", "advance together" };

  Action search(Game g, Decision d, Random r) {
    long t0 = System.nanoTime();
    Side me = d.side;
    List<Card> cards = new ArrayList<>(new LinkedHashSet<>(d.cards));
    int ns = HeuristicBot.STANCES, n = cards.size() * ns;
    long base = r.nextLong();
    // the copies are made here, one thread; the rollouts may run on several (each has its own copy and seed)
    Game[][] copies = new Game[n][SAMPLES];
    for (int k = 0; k < SAMPLES; k++) for (int i = 0; i < n; i++) {
      Game c = GameCopy.of(g, new Random(base + 7919L * k));
      if (c == null) return null;
      redeal(c, me, new Random(base * 31 + k));
      copies[i][k] = c;
    }
    double[][] v = new double[n][SAMPLES];
    if (THREADS > 1) {
      List<Future<?>> fs = new ArrayList<>();
      for (int i = 0; i < n; i++) for (int k = 0; k < SAMPLES; k++) {
        final int ii = i, kk = k;
        fs.add(pool().submit(() -> { v[ii][kk] = rollout(copies[ii][kk], me, cards.get(ii / ns), ii % ns, new Random(base + 13L * kk)); }));
      }
      for (Future<?> f : fs) try { f.get(); } catch (Exception e) { throw new RuntimeException(e); }
    } else {
      for (int i = 0; i < n; i++) for (int k = 0; k < SAMPLES; k++) v[i][k] = rollout(copies[i][k], me, cards.get(i / ns), i % ns, new Random(base + 13L * k));
    }
    int best = -1; double bv = -1e18;
    for (int i = 0; i < n; i++) {
      double t = 0; int m = 0; for (double x : v[i]) if (!Double.isNaN(x)) { t += x; m++; }
      if (m == 0) continue;
      if (t / m > bv) { bv = t / m; best = i; }
    }
    searched++; rollouts += (long) n * SAMPLES; nanos += System.nanoTime() - t0;
    if (best < 0) return null;
    Card card = cards.get(best / ns); int st = best % ns;
    stance = st;
    reason = String.format(Locale.ROOT, "plays %s for a turn of %s: it played each card out for this turn, the reply and the next (look-ahead %.1f)", card.title, STANCE_NAMES[st], bv);
    return new Action(Action.Type.PLAY_CARD, card.name());
  }

  /** One rollout: the card, then each side's bot to the horizon; NaN if the engine refused the card. */
  double rollout(Game c, Side me, Card card, int st, Random r) {
    try { c.apply(new Action(Action.Type.PLAY_CARD, card.name())); } catch (RuntimeException e) { return Double.NaN; }
    HeuristicBot mine = stance(st), opp = stance(OPP);
    RandomPlayer rp = new RandomPlayer(r);
    Side act = me; int changes = 0, steps = 0; String lastKey = null; int lastH = -1;
    while (c.phase() != Game.Phase.OVER && steps++ < 900) {
      Decision d = c.decision(); if (d == null) break;
      if (c.active() != act) { act = c.active(); if (++changes >= PLIES) break; }
      String k = String.valueOf(d); int h = c.historySize();
      boolean again = k.equals(lastKey) && h == lastH; lastKey = k; lastH = h;   // refused: answer at random
      Action a = again ? rp.choose(c) : (d.side == me ? mine : opp).choose(c, r);
      try { c.apply(a); } catch (RuntimeException e) { /* asked again below */ }
    }
    return eval(c, me);
  }

  /** The position for {@code me}: a won or lost game, else banners x4 and blocks, less a little for heavy units far from the enemy. */
  static double eval(Game g, Side me) {
    if (g.phase() == Game.Phase.OVER) return g.winner() == me ? 1000 : g.winner() == null ? 0 : -1000;
    double v = E_BANNER * (g.banners(me) - g.banners(me.other())), adv = 0; int nn = 0;
    for (Piece p : g.units(me)) {
      v += p.blocks;
      if (p.kind != null && p.kind.weight != Types.Weight.LIGHT) { int de = 99; for (Piece e : g.units(me.other())) de = Math.min(de, Board.distance(e.hex, p.hex)); adv += Math.min(8, de); nn++; }
    }
    for (Piece p : g.units(me.other())) v -= p.blocks;
    return nn > 0 ? v - E_ADV * adv : v;
  }

  /** No peeking: the other hand and the deck are dealt again from the cards {@code me} has not seen. */
  static void redeal(Game c, Side me, Random r) {
    List<Card> oh = c.hands.get(me.other()); int k = oh.size();
    List<Card> od = c.deckFor(me.other());   // SIDE_DECKS: the other side's own deck
    List<Card> pool = new ArrayList<>(oh); pool.addAll(od); Collections.shuffle(pool, r);
    oh.clear(); od.clear(); oh.addAll(pool.subList(0, k)); od.addAll(pool.subList(k, pool.size()));
  }

  private static ExecutorService POOL;
  static synchronized ExecutorService pool() {
    if (POOL == null) POOL = Executors.newFixedThreadPool(THREADS, rr -> { Thread t = new Thread(rr, "turn-planner"); t.setDaemon(true); t.setPriority(Thread.MIN_PRIORITY); return t; });
    return POOL;
  }
}
