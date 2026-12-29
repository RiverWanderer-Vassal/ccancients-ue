// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.engine;

import ccue.ai.*;
import ccue.engine.Side;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/**
 * Games for Mark to review (from CCN UE's BotReview, the bot thread, 17 Nov 2026: play many games, flag a few for a
 * person to comment on). Varrobot plays itself in every chosen scenario; for each game it records, per side, the turns
 * it spent doing nothing with units ordered (passive turns), the ordered units that neither moved nor battled (wasted
 * orders), and the units it lost while they were weak and next to the enemy at the start of its own turn and stayed
 * (left exposed). Each game is scored for how badly its loser played by those counts; the worst are written out with
 * their battle logs, each own turn of the loser marked. The module opens them with More… › Open a review game….
 *
 *   java -cp <classes> ccaue.engine.BotReview [--scen all|<codes>] [--games N] [--seed S] [--pick K] [--out DIR]
 *        [--dir engine/src/ccaue/scenarios]
 *
 * Output in --out: games.csv (every game), picks.tsv (the worst K, one a scenario), and for each pick
 * &lt;code&gt;-&lt;seed&gt;.game (one encoded action a line, replayable with Game.replay) and &lt;code&gt;-&lt;seed&gt;.log.txt (the
 * battle log with action indexes, the loser's passive turns and exposed losses marked "&lt;&lt;").
 */
public final class BotReview {
  static final class Rec {
    String code, name; long seed; Side winner; int rounds, mbT, mbB; boolean ok; Scenario sc;
    int[] passive = new int[2], wasted = new int[2], exposed = new int[2], turns = new int[2];
    List<String> hist; double bad;
    Map<Integer, String> stepMarks = new HashMap<>();
  }

  public static void main(String[] a) throws Exception {
    String scen = "all", out = "review-out", dir = "engine/src/ccaue/scenarios"; int games = 1, pick = 12; long seed0 = 2026122900L;
    for (int i = 0; i < a.length; i++) switch (a[i]) {
      case "--scen": scen = a[++i]; break;
      case "--games": games = Integer.parseInt(a[++i]); break;
      case "--seed": seed0 = Long.parseLong(a[++i]); break;
      case "--out": out = a[++i]; break;
      case "--pick": pick = Integer.parseInt(a[++i]); break;
      case "--dir": dir = a[++i]; break;
      default: throw new IllegalArgumentException("unknown option " + a[i]);
    }
    Set<String> want = scen.equals("all") ? null : new HashSet<>(Arrays.asList(scen.split(",")));
    Path od = Paths.get(out); Files.createDirectories(od);
    List<Path> files = new ArrayList<>();
    try (DirectoryStream<Path> ds = Files.newDirectoryStream(Paths.get(dir), "*.txt")) { for (Path p : ds) if (!p.getFileName().toString().contains(".notes")) files.add(p); }
    Collections.sort(files);
    List<Rec> recs = new ArrayList<>();
    StringBuilder csv = new StringBuilder("scenario,seed,winner,rounds,bannersTop,bannersBottom,passiveTop,passiveBottom,wastedTop,wastedBottom,exposedTop,exposedBottom,turnsTop,turnsBottom,bad,status\n");
    for (Path f : files) {
      Scenario sc = Scenario.parse(new String(Files.readAllBytes(f), StandardCharsets.UTF_8));
      if (want != null && !want.contains(sc.code) || !sc.ready()) continue;
      for (int k = 0; k < games; k++) {
        Rec r; try { r = play(sc, seed0 + 1000L * k + Math.abs(sc.code.hashCode() % 1000)); } catch (RuntimeException e) { System.out.println("  " + sc.code + ": " + e); continue; }
        if (r == null) break;   // Epic: not reviewed
        recs.add(r);
        csv.append(String.join(",", r.code, String.valueOf(r.seed), String.valueOf(r.winner), String.valueOf(r.rounds), String.valueOf(r.mbT), String.valueOf(r.mbB),
          String.valueOf(r.passive[0]), String.valueOf(r.passive[1]), String.valueOf(r.wasted[0]), String.valueOf(r.wasted[1]), String.valueOf(r.exposed[0]), String.valueOf(r.exposed[1]),
          String.valueOf(r.turns[0]), String.valueOf(r.turns[1]), String.format(Locale.ROOT, "%.1f", r.bad), r.ok ? "ok" : "stuck")).append('\n');
      }
    }
    Files.write(od.resolve("games.csv"), csv.toString().getBytes(StandardCharsets.UTF_8));
    recs.sort((x, y) -> Double.compare(y.bad, x.bad));
    StringBuilder tsv = new StringBuilder("scenario\tname\tseed\tloser\tbad\tpassive\twasted\texposed\trounds\tbanners\n");
    Set<String> seen = new HashSet<>(); int n = 0;
    for (Rec r : recs) {
      if (n >= pick || !r.ok || r.winner == null || !seen.add(r.code)) continue;   // one game a scenario, so the picks range widely
      n++; int L = r.winner == Side.TOP ? 1 : 0;
      tsv.append(String.join("\t", r.code, r.name, String.valueOf(r.seed), r.winner.other().name(), String.format(Locale.ROOT, "%.1f", r.bad),
        String.valueOf(r.passive[L]), String.valueOf(r.wasted[L]), String.valueOf(r.exposed[L]), String.valueOf(r.rounds), r.mbT + "-" + r.mbB)).append('\n');
      Files.write(od.resolve(r.code + "-" + r.seed + ".game"), String.join("\n", r.hist).concat("\n").getBytes(StandardCharsets.UTF_8));
      Files.write(od.resolve(r.code + "-" + r.seed + ".log.txt"), logOf(r).getBytes(StandardCharsets.UTF_8));
    }
    Files.write(od.resolve("picks.tsv"), tsv.toString().getBytes(StandardCharsets.UTF_8));
    System.out.println("BotReview: " + recs.size() + " games, " + n + " picked, output in " + od);
  }

  static Rec play(Scenario sc, long seed) {
    Rec r = new Rec(); r.sc = sc; r.code = sc.code; r.name = sc.name; r.seed = seed;
    Game g = new Game(sc, new Random(seed)); g.start();
    if (g.board.isEpic() && !Boolean.getBoolean("epic")) return null;
    AiRules rules = new AiRules();
    Map<Side, Bot<Game, Action>> seats = new EnumMap<>(Side.class);
    seats.put(Side.TOP, new Guard<>(rules, new HeuristicBot())); seats.put(Side.BOTTOM, new Guard<>(rules, new HeuristicBot()));
    Map<Side, Random> rand = new EnumMap<>(Side.class); rand.put(Side.TOP, new Random(seed * 7919 + 13)); rand.put(Side.BOTTOM, new Random(seed * 104729 + 3));
    Match.Outcome o = Match.play(rules, g, seats, rand, 20000, EnumSet.allOf(Side.class), (gg, s, act, why) -> { });
    r.ok = o.over; r.winner = g.winner(); r.rounds = (g.turn() + 1) / 2;
    r.mbT = g.banners(Side.TOP); r.mbB = g.banners(Side.BOTTOM); r.hist = g.encodedHistory();
    measure(r);
    int L = r.winner == Side.TOP ? 1 : r.winner == Side.BOTTOM ? 0 : -1;
    r.bad = L < 0 ? 0 : r.passive[L] * 1.0 + r.wasted[L] * 0.3 + r.exposed[L] * 1.5 + Math.max(0, Math.abs(r.mbT - r.mbB) - 2) * 0.5;
    return r;
  }

  static int distEnemy(Game g, Board.Hex h, Side s) {
    int best = 99; for (Piece p : g.pieces()) if (p.side != s && !p.gone && p.hex != null && !p.isLeader()) best = Math.min(best, Board.distance(h, p.hex));
    return best;
  }
  static String label(Piece p) { return (p.kind == null ? "Leader" : p.kind.name()) + " " + p.side + (p.hex == null ? "" : " at " + p.hex); }

  /** Replays the game and counts, for each side's turns, passivity, wasted orders and units left exposed and lost. */
  static void measure(Rec r) {
    Game g = new Game(r.sc, new Random(0));
    Side turnSide = null; int turnStart = -1; Set<Integer> ordered = new HashSet<>(), acted = new HashSet<>();
    Map<Side, Set<Integer>> still = new EnumMap<>(Side.class);
    for (Side s : Side.values()) still.put(s, new HashSet<>());
    for (int i = 0; i < r.hist.size(); i++) {
      Action a = Action.decode(r.hist.get(i));
      Decision d = i == 0 ? null : g.decision();
      if (a.type == Action.Type.PLAY_CARD && d != null && d.side != null) {
        if (turnSide != null) { close(r, turnSide, turnStart, ordered, acted); still.get(turnSide).removeAll(acted); }
        turnSide = d.side; turnStart = i; ordered.clear(); acted.clear(); still.get(d.side).clear();
        for (Piece p : g.pieces()) if (p.side == d.side && !p.isLeader() && p.hex != null && !p.gone && p.blocks <= 1 && distEnemy(g, p.hex, d.side) <= 1) still.get(d.side).add(p.id);
        r.turns[d.side == Side.TOP ? 0 : 1]++;
      }
      try {
        if (a.type == Action.Type.ORDER && d != null && d.side == turnSide) { Piece p = g.piece(Integer.parseInt(a.arg(0))); if (!p.isLeader()) ordered.add(p.id); }
        if ((a.type == Action.Type.MOVE || a.type == Action.Type.ATTACK) && d != null && d.side == turnSide) acted.add(Integer.parseInt(a.arg(0)));
      } catch (RuntimeException ignored) { }
      g.applyRecorded(a);
      // a unit weak and next to the enemy at the start of its own turn, left where it was that turn, and lost before its next
      for (Side s : Side.values()) for (Iterator<Integer> it = still.get(s).iterator(); it.hasNext(); ) {
        int id = it.next(); Piece p = g.piece(id);
        if (p.gone && !(s == turnSide && acted.contains(id))) { r.exposed[s == Side.TOP ? 0 : 1]++; r.stepMarks.put(i, "exposed: " + label(p) + " left weak next to the enemy and lost"); it.remove(); }
      }
    }
    if (turnSide != null) close(r, turnSide, turnStart, ordered, acted);
  }
  static void close(Rec r, Side s, int start, Set<Integer> ordered, Set<Integer> acted) {
    int k = s == Side.TOP ? 0 : 1; int w = 0; for (int id : ordered) if (!acted.contains(id)) w++;
    r.wasted[k] += w;
    if (!ordered.isEmpty() && acted.isEmpty()) { r.passive[k]++; r.stepMarks.put(start, "passive: " + ordered.size() + " ordered, none moved or battled"); }
    else if (w >= 2) r.stepMarks.put(start, "wasted: " + w + " of " + ordered.size() + " ordered neither moved nor battled");
  }

  static String logOf(Rec r) {
    Game g = new Game(r.sc, new Random(0)); StringBuilder b = new StringBuilder(); int seen = 0;
    Side loser = r.winner == null ? null : r.winner.other();
    b.append(r.name).append(" (").append(r.code).append("), seed ").append(r.seed).append(": ").append(r.winner).append(" wins ").append(r.mbT).append("-").append(r.mbB)
      .append(" in ").append(r.rounds).append(" rounds; loser ").append(loser).append("\n\n");
    for (int i = 0; i < r.hist.size(); i++) {
      String mk = r.stepMarks.get(i);
      if (mk != null) b.append("  << [").append(i).append("] ").append(mk).append("\n");
      g.applyRecorded(Action.decode(r.hist.get(i)));
      List<String> l = g.log(); for (; seen < l.size(); seen++) b.append('[').append(i).append("] ").append(l.get(seen)).append('\n');
    }
    return b.toString();
  }
}
