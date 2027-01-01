// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.engine;
import ccue.engine.Side;

import java.nio.file.*;
import java.util.*;

/**
 * Catch-up and optional rules changed in the game (core InGameRules, v0.225.0): random games in the given scenarios; at
 * every card decision where a catch-up is offered, a copy catches up, plays out the catch-up at random and hands the
 * turn back. Checked: only the side whose turn ended acts, nothing moves or battles twice, no card is drawn or
 * discarded, the turn comes back to the same side at its card, replays and copies agree, and a catch-up is refused once
 * dice have been rolled. Optional rules: switched off and on where the scenario's optional rules all act in play.
 * Prints ALL OK.
 */
public final class CatchUpTest {
  static int fails, tried, useful;
  static void check(boolean ok, String what) { if (!ok) { fails++; if (fails < 30) System.out.println("FAIL " + what); } }
  public static void main(String[] a) throws Exception {
    int games = a.length > 0 ? Integer.parseInt(a[0]) : 4;
    String[] scens = a.length > 1 ? Arrays.copyOfRange(a, 1, a.length) : new String[] { "001", "002", "010", "015" };
    for (String code : scens) {
      Scenario sc = Scenario.parse(new String(Files.readAllBytes(Paths.get("engine/src/ccaue/scenarios/" + code + ".txt")), "UTF-8"));
      for (int n = 0; n < games; n++) play(sc, code, n);
    }
    optional();
    System.out.println("catch-ups tried " + tried + ", with something to do " + useful);
    System.out.println(fails == 0 && tried > 0 ? "ALL OK" : "FAILED " + fails);
  }

  static void play(Scenario sc, String code, int seed) {
    Game g = new Game(sc, new Random(seed)); g.start();
    RandomPlayer rp = new RandomPlayer(new Random(seed * 31 + 7));
    int steps = 0;
    while (g.phase() != Game.Phase.OVER && steps++ < 3000) {
      if (g.catchUpAvailable()) tryCatchUp(g, code, seed);
      Action x = rp.choose(g); if (x == null) break;
      try { g.apply(x); } catch (IllegalArgumentException e) { break; }
    }
  }

  static void tryCatchUp(Game g, String code, int seed) {
    tried++;
    String at = code + "/" + seed + " turn " + g.turn();
    Game c = g.copyOrReplay();
    Side back = c.active(), cu = c.catchUpSide();
    check(cu == back.other(), at + ": the side that catches up is the one whose turn ended");
    boolean use = c.catchUpUseful();
    int[] hands = { c.hand(Side.TOP).size(), c.hand(Side.BOTTOM).size() }; int disc = c.discardPile().size(), deck = c.deckSize();
    Map<Integer, Integer> moved = new HashMap<>(); Set<Integer> battled = new HashSet<>();
    Game.TurnRecord r = c.lastTurn;
    for (Piece p : r.pieces.values()) { if (p.moved > 0 || p.moveDone) moved.put(p.id, p.moved); if (p.battled) battled.add(p.id); }
    c.apply(new Action(Action.Type.OVERRIDE, "CATCHUP", "testing"));
    if (use) check(c.catchingUp() && c.active() == cu, at + ": catching up");
    if (use) { useful++; check(c.decision() != null && c.decision().side == cu, at + ": the catching-up side decides"); }
    RandomPlayer rp = new RandomPlayer(new Random(seed + g.turn()));
    int steps = 0; boolean rolled = false;
    while (c.catchingUp() && c.phase() != Game.Phase.OVER && steps++ < 400) {
      Decision d = c.decision(); if (d == null) break;
      if (d.kind == Decision.Kind.MOVE && c.phase() == Game.Phase.MOVE) for (int id : d.pieces) check(!moved.containsKey(id), at + ": piece " + id + " offered a second move (" + c.effective + ", " + c.phase() + ")");
      if (d.kind == Decision.Kind.COMBAT && d.side == cu) for (int id : d.pieces) check(!battled.contains(id) || c.option(Game.DS2) || c.piece(id).fires < 2, at + ": piece " + id + " offered a second battle");
      int rs = c.rolls.size();
      Action x = rp.choose(c); if (x == null) break;
      try { c.apply(x); } catch (IllegalArgumentException e) { check(false, at + ": catch-up step refused " + x.encode() + ": " + e.getMessage()); break; }
      if (c.rolls.size() > rs) rolled = true;
    }
    if (c.phase() == Game.Phase.OVER) return;
    check(!c.catchingUp(), at + ": the catch-up ended (" + steps + " steps)");
    check(c.active() == back && c.turn() == g.turn(), at + ": the turn back with " + back);
    check(c.decision() != null && c.decision().kind == Decision.Kind.PLAY_CARD && c.decision().side == back, at + ": the card to play");
    if (!rolled) check(c.hand(Side.TOP).size() == hands[0] && c.hand(Side.BOTTOM).size() == hands[1] && c.discardPile().size() == disc && c.deckSize() == deck, at + ": no card drawn or discarded");
    Game rp2 = Game.replay(c.scenario, c.encodedHistory());
    check(rp2.log().equals(c.log()), at + ": replay identical");
    Game cp = c.copy();
    check(cp != null && cp.log().equals(c.log()) && cp.catchUpAvailable() == c.catchUpAvailable(), at + ": copy identical");
    // dice at the start of the other side's turn: no catch-up (a further catch-up after this one starts from its end)
    if (c.catchUpAvailable()) check(c.rolls.size() == c.lastTurn.rolls, at + ": catch-up offered after dice");
  }

  /** The optional rules of a scenario whose optional words all act in play: switched off and on, logged, replayed. */
  static void optional() throws Exception {
    int found = 0;
    for (Path p : Files.newDirectoryStream(Paths.get("engine/src/ccaue/scenarios"), "*.txt")) {
      if (p.getFileName().toString().contains(".notes") || p.getFileName().toString().equals("catalogue.tsv")) continue;
      Scenario sc; try { sc = Scenario.parse(new String(Files.readAllBytes(p), "UTF-8")); } catch (RuntimeException e) { continue; }
      if (sc.optionals.isEmpty()) continue;
      Game g = new Game(sc, new Random(1));
      try { g.start(Collections.singleton(Game.OPTIONAL_RULES)); } catch (RuntimeException e) { continue; }
      boolean allInPlay = true; for (String w : sc.optionals) if (!Overrides.inPlay(w)) allInPlay = false;
      check(g.changeableOptions().isEmpty() != allInPlay, p.getFileName() + ": changeable only when every optional word acts in play");
      if (!allInPlay) { boolean ref = false; try { g.copyOrReplay().apply(new Action(Action.Type.OVERRIDE, "OPTION", Game.OPTIONAL_RULES, "0", "t")); } catch (IllegalArgumentException e) { ref = true; } check(ref, p.getFileName() + ": a set-up optional rule cannot change"); continue; }
      found++;
      String w = sc.optionals.get(0);
      g.apply(new Action(Action.Type.OVERRIDE, "OPTION", Game.OPTIONAL_RULES, "0", "testing"));
      check(!g.options().contains(Game.OPTIONAL_RULES) && !g.rules().contains(w), p.getFileName() + ": optional rules off");
      boolean twice = false; try { g.copyOrReplay().apply(new Action(Action.Type.OVERRIDE, "OPTION", Game.OPTIONAL_RULES, "0", "again")); } catch (IllegalArgumentException e) { twice = true; }
      check(twice, p.getFileName() + ": off twice refused");
      g.apply(new Action(Action.Type.OVERRIDE, "OPTION", Game.OPTIONAL_RULES, "1", "testing"));
      check(g.options().contains(Game.OPTIONAL_RULES) && g.rules().contains(w), p.getFileName() + ": optional rules on again");
      Game r = Game.replay(sc, g.encodedHistory());
      check(r.log().equals(g.log()) && r.options().contains(Game.OPTIONAL_RULES), p.getFileName() + ": replay identical");
    }
    System.out.println("scenarios with optional rules changeable in play: " + found);
    check(found > 0, "some scenario has changeable optional rules");
  }
}
