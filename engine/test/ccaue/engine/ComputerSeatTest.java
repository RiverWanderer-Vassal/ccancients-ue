// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.engine;

import ccue.ai.Bot;
import ccue.engine.Side;
import ccue.seat.ComputerSeat;
import ccue.seat.SeatPlayer;
import ccue.seat.SeatPlayers;
import java.nio.file.*;
import java.util.*;

/**
 * CCA against the computer through core's computer seat (cc-ue-core v0.7.0, {@code ccue.seat.ComputerSeat}), as
 * the module runs it but without VASSAL: the computer takes the side named in the game's start option and answers
 * only its own decisions; the other side is played at random. Every game must end, the computer's answers must all
 * be accepted, the game must replay identically, and the same game played again must give the same record (the
 * computer's Random comes from the record). Runs every ready scenario in the folder whose file name starts with the
 * prefix given (all of them by default), the computer on each side.
 *
 *   java [-Dseat.planner=true] [-Dopts=PLAYERS:4] -cp <classes> ccaue.engine.ComputerSeatTest [games per scenario and side, default 3] [scenario folder] [file name prefix]
 */
public final class ComputerSeatTest {
  static int bad;
  static void check(boolean ok, String what) { if (!ok) { bad++; System.out.println("FAIL: " + what); } }

  public static void main(String[] a) throws Exception {
    int n = a.length > 0 ? Integer.parseInt(a[0]) : 3; Path dir = Paths.get(a.length > 1 ? a[1] : "engine/src/ccaue/scenarios");
    String prefix = a.length > 2 ? a[2] : "";
    List<Path> files = new ArrayList<>();
    try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir, prefix + "*.txt")) {
      for (Path p : ds) if (!p.getFileName().toString().endsWith(".notes.txt") && Scenario.parse(new String(Files.readAllBytes(p), java.nio.charset.StandardCharsets.UTF_8)).ready()) files.add(p);
    }
    Collections.sort(files);
    SeatPlayers.clearForTests();
    LinkedHashMap<String, java.util.function.Supplier<Bot<Game, Action>>> levels = new LinkedHashMap<>();
    levels.put("STANDARD", Boolean.getBoolean("seat.planner") ? TurnPlanner::new : HeuristicBot::new);   // -Dseat.planner=true: the module's Standard level
    SeatPlayer<Game, Action> player = SeatPlayer.of("ccaue-bots", "1", "test", levels, l -> l);
    check(SeatPlayers.register(player, null) == null, "registered");
    SeatPlayers.paceMs = 1000;
    int games = 0; long computerSteps = 0;
    for (Path f : files) {
      String text = new String(Files.readAllBytes(f), java.nio.charset.StandardCharsets.UTF_8);
      for (Side ai : Side.values()) for (int i = 0; i < n; i++) {
        long seed = 1000L * i + ai.ordinal() + f.getFileName().toString().hashCode();
        List<String> first = play(text, ai, seed, f.getFileName() + " computer " + ai + " seed " + seed);
        if (first == null) continue;
        List<String> again = play(text, ai, seed, "again");
        check(first.equals(again), f.getFileName() + " computer " + ai + " seed " + seed + ": the same game gives the same record");
        games++; computerSteps += lastComputerSteps;
      }
    }
    System.out.printf("ComputerSeatTest: %d scenarios, %d games, %d computer steps%n", files.size(), games, computerSteps);
    SeatPlayers.clearForTests();
    if (bad == 0) System.out.println("ALL OK"); else { System.out.println(bad + " FAILED"); System.exit(1); }
  }

  static long lastComputerSteps;

  /** One game: the computer on side {@code ai} through the loop, the other side at random. The record, or null if it cannot start. */
  static List<String> play(String text, Side ai, long seed, String what) {
    Game[] live = new Game[1];
    try { live[0] = new Game(Scenario.parse(text), new Random(seed)); Set<String> o = new LinkedHashSet<>(Collections.singleton(SeatPlayers.option(ai.name(), "STANDARD", "test", SeatPlayers.find("STANDARD")))); String extra = System.getProperty("opts", ""); if (!extra.isEmpty()) o.addAll(Arrays.asList(extra.split(","))); live[0].start(o); }   // -Dopts=PLAYERS:4: a scenario's four-player game
    catch (RuntimeException e) { System.out.println("  cannot start " + what + ": " + e); return null; }
    SeatPlayers.Choice c = SeatPlayers.choice(live[0].options());
    check(c != null && c.side.equals(ai.name()), what + ": start option read back");
    SeatPlayer.Seat<Game, Action> seat = c.<Game, Action>player().seat(c.level);
    int[] applied = { 0 }, refused = { 0 }, wrongSide = { 0 };
    long[] now = { 0 };
    ComputerSeat.Host<Game, Action> host = new ComputerSeat.Host<Game, Action>() {
      public Game game() { return live[0]; }
      public SeatPlayer.Seat<Game, Action> seatFor(Game g) { Decision d = g.decision(); return d != null && d.side == ai && g.phase() != Game.Phase.OVER && d.kind != Decision.Kind.GAME_OVER ? seat : null; }
      public List<String> history(Game g) { return g.encodedHistory(); }
      public Game copy(Game g, List<String> h) { Game c = g.historySize() == h.size() ? g.copy() : null; return c != null ? c : Game.replay(g.scenario, h); }   // as the module: a copy of the live game, not a replay (JB21 four players: replays each step took hours)
      public void apply(Action x) {
        Decision d = live[0].decision(); if (d == null || d.side != ai) wrongSide[0]++;
        try { live[0].apply(x); applied[0]++; } catch (RuntimeException e) { refused[0]++; throw e; }
      }
    };
    ComputerSeat<Game, Action> loop = new ComputerSeat<>(host, Runnable::run, Runnable::run, () -> now[0]);
    AiRules rules = new AiRules(); Random other = new Random(seed * 31 + 7);
    int steps = 0, stalls = 0;
    while (!rules.over(live[0]) && steps < Integer.getInteger("steps", 30000) && stalls < 50) {
      Side s = rules.toAct(live[0]); if (s == null) break;
      int before = live[0].historySize();
      if (s == ai) { loop.tick(); now[0] += 2500; }
      else { try { rules.apply(live[0], rules.random(live[0], other)); } catch (RuntimeException e) { } }
      if (live[0].historySize() == before) stalls++; else { stalls = 0; steps++; }
    }
    check(rules.over(live[0]), what + ": the game ended (steps " + steps + ", stalls " + stalls + ")");
    check(refused[0] == 0, what + ": computer answers refused: " + refused[0]);
    check(wrongSide[0] == 0, what + ": computer answered the other side's decision " + wrongSide[0] + " times");
    check(applied[0] > 0, what + ": the computer played");
    check(rules.replaysIdentically(live[0]), what + ": replays identically");
    lastComputerSteps = applied[0];
    return live[0].encodedHistory();
  }
}
