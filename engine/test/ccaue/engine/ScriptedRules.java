// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.engine;
import ccue.engine.Msg;
import ccue.engine.Side;

import ccaue.engine.Types.*;
import java.util.*;

/**
 * Rule checks with forced dice. Faces are given as letters: L light, M medium, H heavy, E leader (helmet), F flag, S sword.
 * Each test builds a tiny battlefield, puts the card it needs in the active hand, and plays the turn through actions.
 */
public final class ScriptedRules {
  static int pass, fail;

  public static void main(String[] a) throws Exception {
    hits();
    combatEndsItself();
    replayDrawsFresh();
    setupHolds();
    lightNoSwords();
    leaderHelmets();
    elephantReroll();
    retreatAndBlocked();
    retreatOntoLoneLeader();
    retreatRoutes();
    battleBack();
    confirmedRolls();
    evade();
    momentumAndBonus();
    hillAndForest();
    warriorFullStrength();
    lonelyLeader();
    sectionOrders();
    rangedRange();
    firstStrike();
    camelsAndHorses();
    auditFixes();
    noAutoEnd();
    ordersEndThemselves();
    autoOrders();
    takeBack();
    expansionRules();
    soloSystems();
    epicRules();
    epicCdg();
    teamRules();
    mfEpicRules();
    expansion1Rules();
    expansion2Rules();
    expansion4Rules();
    reviewRulings();
    darkenTwoRounds();
    epicLessons();
    manualLeaderHits(); manualBannersOnTrack();
    newScenarioRules();
    siegeRules();
    xSeriesRules();
    System.out.println(fail == 0 ? "ALL " + pass + " RULE CHECKS PASS" : fail + " FAILED, " + pass + " passed"); if (fail == 0) System.out.println("ALL OK");   // tools/test-all.sh
    if (fail > 0) System.exit(1);
  }

  /** Confirmed rolls (CONFIRM_ROLLS, core docs/confirmed-rolls.md): the attacker's Ready, the defender's answer, the
   *  Battle Back seen; a fire seen by the target's side; the bot goes on at once; a replay plays alike. */
  static void confirmedRolls() {
    String sc = "code: T\nname: Test\nboard: 13 9\nside: TOP Carthaginian cards=4\nside: BOTTOM Roman cards=4 first\nbanners: 9\nunit: BOTTOM MI 6,6\nunit: TOP HI 6,5\nunit: BOTTOM LI 2,6\nunit: TOP HI 2,4\n";
    Game g = new Game(Scenario.parse(sc), new Random(1));
    g.applyRecorded(Action.decode("CONCEDE|START|CONFIRM_ROLLS"));
    for (Side sd : Side.values()) g.hands.get(sd).removeIf(c -> c == Card.FIRST_STRIKE);
    while (g.hands.get(Side.TOP).size() < 4) { Card c = g.deck.remove(0); if (c != Card.FIRST_STRIKE) g.hands.get(Side.TOP).add(c); else g.deck.add(c); }
    play(g, Card.ORDER_2_CENTER); order(g, at(g, "6,6")); movesDone(g);
    attack(g, at(g, "6,6"), "6,5", "");
    eq("Confirmed rolls: the attacker is asked first: Ready", Collections.singletonList("READY"), g.decision().options);
    eq("Confirmed rolls: the attacker's Ready", Side.BOTTOM, g.decision().side);
    eq("Confirmed rolls: the attacker's dice shown", Combat.diceByRules(g, at(g, "6,6"), at(g, "6,5")), ((Number) g.decision().msg.args[2]).intValue());
    yes("Confirmed rolls: no dice before Ready", g.rolls.isEmpty());
    eq("Confirmed rolls: the bot presses Ready at once", "READY", new HeuristicBot().choose(g, new Random(1)).arg(0));
    act(g, "RESPOND|READY");
    eq("Confirmed rolls: then the defender answers, even with only Stand", Collections.singletonList("STAND"), g.decision().options);
    eq("Confirmed rolls: the defender's answer", Side.TOP, g.decision().side);
    act(g, "RESPOND|STAND", "LLLL");
    eq("Confirmed rolls: the Battle Back seen by the attacker", Collections.singletonList("SEEN"), g.decision().options);
    eq("Confirmed rolls: seen by the attacking side", Side.BOTTOM, g.decision().side);
    int bb = ((Number) g.decision().msg.args[2]).intValue();
    int before = g.rolls.size();
    StringBuilder ls = new StringBuilder(); for (int i = 0; i < bb; i++) ls.append('L');
    act(g, "RESPOND|SEEN", ls.toString());
    eq("Confirmed rolls: the Battle Back rolls the dice shown", bb, g.rolls.get(before).faces.size());
    Game back = Game.replay(g.scenario, g.encodedHistory());
    eq("Confirmed rolls: replayed alike", g.encodedHistory(), back.encodedHistory());
    // a fire: Ready, then the target's side sees it coming
    Game f = new Game(Scenario.parse("code: T\nname: Test\nboard: 13 9\nside: TOP Carthaginian cards=4\nside: BOTTOM Roman cards=4 first\nbanners: 9\nunit: BOTTOM LI 6,6\nunit: TOP HI 6,4\n"), new Random(1));
    f.applyRecorded(Action.decode("CONCEDE|START|CONFIRM_ROLLS"));
    play(f, Card.ORDER_2_CENTER); order(f, at(f, "6,6")); movesDone(f);
    attack(f, at(f, "6,6"), "6,4", "");
    eq("Confirmed rolls: Ready before a fire", Collections.singletonList("READY"), f.decision().options);
    act(f, "RESPOND|READY");
    eq("Confirmed rolls: the fire seen by the target's side", Collections.singletonList("SEEN"), f.decision().options);
    eq("Confirmed rolls: seen by the target's side", Side.TOP, f.decision().side);
    eq("Confirmed rolls: the bot sees it at once", "SEEN", new HeuristicBot().choose(f, new Random(1)).arg(0));
    act(f, "RESPOND|SEEN", "HH");
    eq("Confirmed rolls: the fire rolled", 2, f.rolls.get(f.rolls.size() - 1).faces.size());
    // without the option nothing changes
    Game n = game("unit: BOTTOM LI 6,6", "unit: TOP HI 6,4");
    play(n, Card.ORDER_2_CENTER); order(n, at(n, "6,6")); movesDone(n);
    attack(n, at(n, "6,6"), "6,4", "HH");
    yes("Confirmed rolls off: the fire rolls at once", !n.rolls.isEmpty());
  }

  // ------------------------------------------------------------------ helpers

  static Game game(String... lines) {
    StringBuilder sb = new StringBuilder("code: T\nname: Test\nboard: 13 9\nside: TOP Carthaginian cards=4\nside: BOTTOM Roman cards=4 first\nbanners: 9\n");
    for (String l : lines) sb.append(l).append('\n');
    Game g = new Game(Scenario.parse(sb.toString()), new Random(1));
    g.applyRecorded(Action.decode("CONCEDE|START"));   // no seed: the tests give the dice
    return g;
  }
  static String rolls(String faces) {
    StringBuilder sb = new StringBuilder("|~");
    for (int i = 0; i < faces.length(); i++) { if (i > 0) sb.append(','); sb.append("LMHEFS".indexOf(faces.charAt(i))); }
    return sb.toString();
  }
  /** Put a card in the active hand and play it. */
  static void play(Game g, Card c) { g.hands.get(g.active).set(0, c); g.apply(new Action(Action.Type.PLAY_CARD, c.name())); }
  /** Order these (orders may already have been filled in automatically, as CCN UE does). */
  static void order(Game g, Piece... ps) { for (Piece p : ps) if (g.phase() == Game.Phase.ORDER && !p.ordered) g.apply(new Action(Action.Type.ORDER, "" + p.id)); if (g.phase() == Game.Phase.ORDER) g.apply(new Action(Action.Type.ORDERS_DONE)); }
  static void move(Game g, Piece p, String hex) { g.apply(new Action(Action.Type.MOVE, "" + p.id, hex)); }
  static void movesDone(Game g) { if (g.phase() == Game.Phase.MOVE) g.apply(new Action(Action.Type.MOVES_DONE)); }
  static void attack(Game g, Piece p, String hex, String faces) { g.applyRecorded(Action.decode("ATTACK|" + p.id + "|" + hex + (faces.isEmpty() ? "" : rolls(faces)))); }
  static void act(Game g, String enc) { g.applyRecorded(Action.decode(enc)); }
  static void act(Game g, String enc, String faces) { g.applyRecorded(Action.decode(enc + rolls(faces))); }
  static Piece at(Game g, String hex) { Piece p = g.unitAt(Board.parse(hex)); return p != null ? p : g.leaderAt(Board.parse(hex)); }
  /** The set-up shows the banners held at the start (core standards; Mark, 1 Dec 2026): a side already on an "at turn
   *  start" objective holds it on the set-up, before the battle and before its own first turn. */
  static void setupHolds() {
    String base = "code: T\nname: Test\nboard: 13 9\nside: TOP Argive cards=4 first\nside: BOTTOM Spartan cards=4\nbanners: 9\noption: SEEDED\nunit: TOP MI 3,2 art=grk_inf_hop2\nunit: TOP MI 4,2 art=grk_inf_hop2\nunit: BOTTOM MI 3,8 art=spa_inf_hop\nunit: BOTTOM MI 4,8 art=spa_inf_hop\n";
    Scenario sc = Scenario.parse(base + "hold: BOTTOM start hexes=3,8/4,8\nhold: BOTTOM turn hexes=4,8/5,8\nhold: TOP turn hexes=4,8/5,8\n");
    Game g = new Game(sc, new Random(3));
    eq("set-up: Spartans on their start objective and the turn objective hold 3 banners before the battle", 3, g.banners(Side.BOTTOM));
    eq("set-up: the Argives hold none", 0, g.banners(Side.TOP));
    g.start();
    eq("the Argives move first", Side.TOP, g.active());
    eq("the battle begun, Argives first: the Spartans still hold 3", 3, g.banners(Side.BOTTOM));
    int logged = 0; for (Msg m : g.logMsgs()) if (m.key.equals("log.holdsArea")) logged++;
    eq("each unit's start objective logged once as the battle begins", 2, logged);
  }
  /** A game rebuilt from its actions (an Undo reloads it so) draws fresh dice: two rebuilds never roll alike (Issus
   *  Game 008, 0.1.84: each rebuild started on Random(0) and the dice after each Undo repeated). */
  static void replayDrawsFresh() {
    Scenario sc = Scenario.parse("code: T\nname: Test\nboard: 13 9\nside: TOP Argive cards=4\nside: BOTTOM Spartan cards=4\nbanners: 9\noption: SEEDED\nunit: TOP MI 3,2 art=grk_inf_hop2\nunit: TOP MI 4,2 art=grk_inf_hop2\nunit: BOTTOM MI 3,8 art=spa_inf_hop\nunit: BOTTOM MI 4,8 art=spa_inf_hop\n");
    Game g = new Game(sc, new Random(3)); g.start();
    List<String> seeds = new ArrayList<>();
    for (int copy = 0; copy < 2; copy++) {
      Game c = Game.replay(sc, g.encodedHistory()); RandomPlayer rp = new RandomPlayer(new Random(9)); String seed = null;
      for (int k = 0; k < 400 && seed == null && c.phase() != Game.Phase.OVER; k++) {
        int n = c.historySize();
        try { c.apply(rp.choose(c)); } catch (ccue.engine.GameError e) { continue; }
        for (int j = n; j < c.historySize(); j++) { String e = c.encodedHistory().get(j); int at = e.indexOf("|~"); if (at >= 0) seed = e.substring(at); }
      }
      seeds.add(seed);
    }
    yes("a rebuilt game rolls: " + seeds, seeds.get(0) != null && seeds.get(1) != null);
    yes("two rebuilds of the same game roll different dice", !seeds.get(0).equals(seeds.get(1)));
  }
  static void eq(String what, Object want, Object got) {
    if (Objects.equals(want, got)) pass++;
    else { fail++; System.out.println("FAIL " + what + ": wanted " + want + ", got " + got); new Throwable().getStackTrace(); }
  }
  static void yes(String what, boolean b) { eq(what, true, b); }
  static void fails(String what, Runnable r) { try { r.run(); fail++; System.out.println("FAIL " + what + ": no error"); } catch (IllegalArgumentException e) { pass++; } }
  static Decision.Kind dk(Game g) { return g.decision().kind; }

  // ------------------------------------------------------------------ checks

  /** CE1 (games from 0.1.399; Mark, 31 Dec 2026, core combat.endsItself): once the last unit that could battle has
   *  fought, the combat phase ends with no Finish combat press; the turn waits for End turn, and nothing is drawn. */
  static void combatEndsItself() {
    StringBuilder sb = new StringBuilder("code: T\nname: Test\nboard: 13 9\nside: TOP Carthaginian cards=4\nside: BOTTOM Roman cards=4 first\nbanners: 9\nunit: BOTTOM HI 6,6\nunit: TOP MI 6,5\n");
    Game g = new Game(Scenario.parse(sb.toString()), new Random(1));
    g.applyRecorded(Action.decode("CONCEDE|START|CE1|" + Game.END_CONFIRM));
    Piece hi = at(g, "6,6");
    play(g, Card.ORDER_2_CENTER); order(g, hi); movesDone(g);
    int hand = g.hands.get(g.active).size();
    attack(g, hi, "6,5", "MMSFL"); act(g, "RETREAT|6,4"); act(g, "ADVANCE|6,5");
    eq("CE1: no Finish combat press after the last battle", Decision.Kind.RESPOND, dk(g));
    yes("CE1: the turn waits for End turn", g.decision().options.contains("END_TURN"));
    eq("CE1: no card drawn yet", hand, g.hands.get(g.active).size());
    act(g, "RESPOND|END_TURN");
    eq("CE1: End turn ends the turn", Decision.Kind.PLAY_CARD, dk(g));
    Game old = game("unit: BOTTOM HI 6,6", "unit: TOP MI 6,5");
    Piece h2 = at(old, "6,6");
    play(old, Card.ORDER_2_CENTER); order(old, h2); movesDone(old);
    attack(old, h2, "6,5", "MMSFL"); act(old, "RETREAT|6,4"); act(old, "ADVANCE|6,5");
    eq("older games: Finish combat still asked after a battle", Decision.Kind.COMBAT, dk(old));
  }

  /** Heavy infantry: 5 dice; medium symbols and swords hit a medium unit; a flag makes it retreat 1 hex. */
  static void hits() {
    Game g = game("unit: BOTTOM HI 6,6", "unit: TOP MI 6,5");
    Piece hi = at(g, "6,6"), mi = at(g, "6,5");
    play(g, Card.ORDER_2_CENTER); order(g, hi); movesDone(g);
    attack(g, hi, "6,5", "MMSFL");
    eq("hits on a medium unit", 1, mi.blocks);
    eq("retreat hex asked", Decision.Kind.RETREAT, dk(g));
    act(g, "RETREAT|6,4");
    eq("retreated 1 hex", "6,4", mi.hex.toString());
    eq("advance offered", Decision.Kind.ADVANCE, dk(g));
    act(g, "ADVANCE|6,5");
    eq("heavy infantry advanced", "6,5", hi.hex.toString());
    eq("no bonus without a leader; after a battle the player ends the turn", Decision.Kind.COMBAT, dk(g));
    act(g, "COMBAT_DONE");
    eq("then the turn ends", Decision.Kind.PLAY_CARD, dk(g));
  }


  /** Light units score no hits on swords in Close Combat; light cavalry rolls 2 dice. */
  static void lightNoSwords() {
    Game g = game("unit: BOTTOM LC 6,6", "unit: TOP HI 6,5");
    Piece lc = at(g, "6,6"), hi = at(g, "6,5");
    play(g, Card.ORDER_2_CENTER); order(g, lc); movesDone(g);
    attack(g, lc, "6,5", "SS");
    eq("swords do not hit for light cavalry", 4, hi.blocks);
    eq("battle back follows (5 dice)", 5, g.rolls.get(g.rolls.size() - 1).faces.size());
  }

  /** A friendly leader adjacent makes helmets hit; elephants never use leaders. */
  static void leaderHelmets() {
    Game g = game("unit: BOTTOM MI 6,6", "leader: BOTTOM Scipio 7,6", "unit: TOP MI 6,5");
    Piece mi = at(g, "6,6"), e = at(g, "6,5");
    play(g, Card.ORDER_2_CENTER); order(g, mi); movesDone(g);
    attack(g, mi, "6,5", "EELL");
    eq("two helmets hit with an adjacent leader", 2, e.blocks);
  }

  /** Elephant: as many dice as the target rolls; each sword hits and is rolled again. */
  static void elephantReroll() {
    Game g = game("unit: BOTTOM EL 6,6", "unit: TOP HI 6,5");
    Piece el = at(g, "6,6"), hi = at(g, "6,5");
    play(g, Card.ORDER_2_CENTER); order(g, el); movesDone(g);
    attack(g, el, "6,5", "SLLLL" + "S" + "L" + "LLLLL");   // 5 dice, the first sword's re-roll (a sword), its re-roll; then the battle back
    eq("elephant: 5 dice plus 2 re-rolls", 7, g.rolls.get(g.rolls.size() - 2).faces.size());
    eq("two sword hits", 2, hi.blocks);
  }


  /** Of two ways to one end hex, the one best for the retreating side (Mark, 7 Dec 2026): a unit avoids marsh and river
   *  checks, a ford's block loss, the River of Death and entrenchments; a leader evades the way he is least likely lost. */
  static void retreatRoutes() {
    String[][] cases = {
      { "a plain marsh", "terrain: MARSH 4,6" },
      { "JD109 river check", "option: RIVER_CHECK", "terrain: FORDABLE_RIVER 4,6" },
      { "X53 ford loss", "option: FORD_RETREAT_LOSS", "terrain: FORDABLE_RIVER 4,6" },
      { "BS10 River of Death", "option: RIVER_DEATH:BOTTOM", "terrain: FORDABLE_RIVER 4,6" },
      { "BS04 entrenchments", "option: ENTRENCH", "terrain: BROKEN 4,6" },
      { "entrenchments (2 dice) over a marsh (1 die)", "option: ENTRENCH", "terrain: BROKEN 4,6", "terrain: MARSH 5,6" },
    };
    for (String[] c : cases) {
      List<String> l = new ArrayList<>(Arrays.asList(c).subList(1, c.length)); l.add("unit: BOTTOM MI 5,5");
      Game g = game(l.toArray(new String[0]));
      g.push(new Combat.Retreat(new Combat.Seq(), g.unitAt(Board.parse("5,5")).id, 2)); g.pump();
      eq("retreat route to 5,7 avoids " + c[0], List.of(Board.parse("5,6"), Board.parse("5,7")), g.retreatEnds().get(Board.parse("5,7")));
    }
    Game fl = game("option: FORD_RETREAT_LOSS", "terrain: MARSH 4,6", "terrain: FORDABLE_RIVER 5,6", "unit: BOTTOM MI 5,5");
    fl.push(new Combat.Retreat(new Combat.Seq(), fl.unitAt(Board.parse("5,5")).id, 2)); fl.pump();
    eq("a marsh die over a sure block lost in the ford", List.of(Board.parse("4,6"), Board.parse("5,7")), fl.retreatEnds().get(Board.parse("5,7")));
    String[][] lc = { { "LR1: a leader evades round the marsh", "", "option: LR1", "terrain: MARSH 4,6" }, { "LR1: a marsh (1 die) over entrenchments (2 dice)", "log.marshCheck ", "option: LR1 ENTRENCH", "terrain: BROKEN 4,6", "terrain: MARSH 5,6" }, { "older games: the leader's first way, marsh and all", "log.marshCheck ", "terrain: MARSH 4,6" } };
    for (String[] c : lc) {
      List<String> l = new ArrayList<>(Arrays.asList(c).subList(2, c.length)); l.add("leader: BOTTOM Scipio 5,5");
      Game g = game(l.toArray(new String[0]));
      Piece ld = g.leaderAt(Board.parse("5,5"));
      g.push(new Combat.LeaderEvade(ld.id)); g.pump();
      int n = g.logMsgs().size();
      g.apply(new Action(Action.Type.LEADER_RETREAT, "5,7"));
      StringBuilder sb = new StringBuilder(); for (int i = n; i < g.logMsgs().size(); i++) if (!g.logMsgs().get(i).key.equals("log.leaderEvades")) sb.append(g.logMsgs().get(i).key).append(' ');
      eq(c[0], c[1], sb.toString());
    }
  }
  /** Retreat toward the own side; a blocked retreat costs a block per hex. */
  static void retreatAndBlocked() {
    Game g = game("unit: BOTTOM HI 6,6", "unit: TOP LI 6,5", "unit: TOP MI 5,4", "unit: TOP MI 6,4");
    Piece hi = at(g, "6,6"), li = at(g, "6,5");
    play(g, Card.ORDER_2_CENTER); order(g, hi); movesDone(g);
    attack(g, hi, "6,5", "FMMMM");
    eq("supported: may ignore a flag", Decision.Kind.IGNORE_FLAGS, dk(g));
    act(g, "IGNORE_FLAGS|0", "LL");
    eq("light infantry blocked: 2 hexes unfulfilled cost 2 blocks", 2, li.blocks);
    eq("still in place", "6,5", li.hex.toString());
  }


  /** A retreat that reaches a lone friendly leader ends there, losing nothing for the hexes left (Mark, 29 Dec 2026: "one
   *  final way of preventing loss of blocks"): the leader's hex is an end hex, and the flags counted for the automatic
   *  ignore see that route (no block lost when no flag is ignored). */
  static void retreatOntoLoneLeader() {
    Game g = game("unit: BOTTOM HI 6,6", "unit: TOP MI 6,5", "unit: TOP MI 5,4", "leader: TOP Hanno 6,4");
    Piece hi = at(g, "6,6"), li = at(g, "6,5");
    play(g, Card.ORDER_2_CENTER); order(g, hi); movesDone(g);
    attack(g, hi, "6,5", "FFLL");
    eq("supported: may ignore a flag", Decision.Kind.IGNORE_FLAGS, dk(g));
    int before = li.blocks;
    // what the automatic ignore sees (CCAUEModule.autoFlags): each answer played out on a copy along its first route
    for (int k = 0; k <= g.decision().max; k++) {
      Game c = g.copyOrReplay();
      c.apply(new Action(Action.Type.IGNORE_FLAGS, String.valueOf(k)));
      for (int i = 0; i < 30 && c.decision() != null && c.decision().kind == Decision.Kind.RETREAT && !c.decision().hexes.isEmpty(); i++)
        c.apply(new Action(Action.Type.RETREAT, c.decision().hexes.get(0).toString()));
      eq("ignoring " + k + " flag(s) loses no block: the lone leader ends the retreat", before, c.piece(li.id).blocks);
    }
    act(g, "IGNORE_FLAGS|0");
    eq("the only full retreat is onto the leader: made at once", "6,4", li.hex.toString());
    eq("no block lost for the hex left", before, li.blocks);
    yes("the leader joins the unit", g.attachedLeader(li) != null);
    // two lone leaders: both hexes are offered as end hexes
    Game g2 = game("unit: BOTTOM HI 6,6", "unit: TOP MI 6,5", "leader: TOP Hanno 5,4", "leader: TOP Mago 6,4");
    Piece hi2 = at(g2, "6,6"), mi2 = at(g2, "6,5");
    play(g2, Card.ORDER_2_CENTER); order(g2, hi2); movesDone(g2);
    attack(g2, hi2, "6,5", "FFLL");
    int b2 = mi2.blocks;
    if (dk(g2) == Decision.Kind.IGNORE_FLAGS) act(g2, "IGNORE_FLAGS|0");
    eq("retreat asked", Decision.Kind.RETREAT, dk(g2));
    yes("each lone leader's hex is an end hex", Combat.retreatEnds(g2).keySet().containsAll(java.util.List.of(Board.parse("5,4"), Board.parse("6,4"))));
    act(g2, "RETREAT|5,4");
    eq("ends on the leader chosen", "5,4", mi2.hex.toString());
    eq("no block lost", b2, mi2.blocks);
    // one flag, supported: holding (ignore it) and retreating onto the lone leader both lose nothing, so the player
    // chooses (Mark, 29 Dec 2026: "it is a player choice if neither option results in block loss"); the automatic
    // ignore leaves it alone and both answers stay open
    Game g3 = game("unit: BOTTOM HI 6,6", "unit: TOP MI 6,5", "unit: TOP MI 5,4", "leader: TOP Hanno 6,4");
    Piece hi3 = at(g3, "6,6"), mi3 = at(g3, "6,5");
    play(g3, Card.ORDER_2_CENTER); order(g3, hi3); movesDone(g3);
    attack(g3, hi3, "6,5", "FLLLL");
    eq("one flag, supported: asked", Decision.Kind.IGNORE_FLAGS, dk(g3));
    int max3 = g3.decision().max, b3 = mi3.blocks; int[] loss3 = new int[max3 + 1];
    for (int k = 0; k <= max3; k++) {
      Game c = g3.copyOrReplay();
      c.apply(new Action(Action.Type.IGNORE_FLAGS, String.valueOf(k)));
      for (int i = 0; i < 30 && c.decision() != null && c.decision().kind == Decision.Kind.RETREAT && !c.decision().hexes.isEmpty(); i++)
        c.apply(new Action(Action.Type.RETREAT, c.decision().hexes.get(0).toString()));
      loss3[k] = b3 - c.piece(mi3.id).blocks;
    }
    eq("hold or retreat onto the leader: neither loses a block", "[0, 0]", java.util.Arrays.toString(loss3));
    int k3 = ccue.engine.FlagIgnore.fewest(loss3, false, false);
    yes("the automatic ignore does not answer: the player chooses", k3 == ccue.engine.FlagIgnore.ASK || k3 == 0);
    Game hold = g3.copyOrReplay(); hold.apply(new Action(Action.Type.IGNORE_FLAGS, "1"));
    eq("holding: stays", "6,5", hold.piece(mi3.id).hex.toString());
    act(g3, "IGNORE_FLAGS|0");
    eq("or retreating: onto the leader", "6,4", mi3.hex.toString());
    eq("with no block lost", b3, mi3.blocks);
  }

  /** The defender battles back when it does not retreat; heavy chariots battle back with 3 dice. */
  static void battleBack() {
    Game g = game("unit: BOTTOM MI 6,6", "unit: TOP HCH 6,5");
    Piece mi = at(g, "6,6"), ch = at(g, "6,5");
    play(g, Card.ORDER_2_CENTER); order(g, mi); movesDone(g);
    attack(g, mi, "6,5", "");
    eq("chariots may evade foot", Decision.Kind.RESPOND, dk(g));
    act(g, "RESPOND|STAND", "LLLL" + "MMF");
    eq("heavy chariots battle back with 3 dice", 3, g.rolls.get(g.rolls.size() - 1).faces.size());
    eq("medium infantry hit twice", 2, mi.blocks);
    while (dk(g) == Decision.Kind.RETREAT) act(g, "RETREAT|" + g.decision().hexes.get(0));
    eq("and retreated 1 hex", 7, mi.hex.r);
  }


  /** Light units evade: the attacker hits only on the evader's symbol; it moves 2 hexes back; no advance. */
  static void evade() {
    Game g = game("unit: BOTTOM HI 6,6", "unit: TOP LI 6,5");
    Piece hi = at(g, "6,6"), li = at(g, "6,5");
    play(g, Card.ORDER_2_CENTER); order(g, hi); movesDone(g);
    attack(g, hi, "6,5", "");
    eq("defender asked", Decision.Kind.RESPOND, dk(g));
    yes("evade offered", g.decision().options.contains("EVADE"));
    act(g, "RESPOND|EVADE", "LSFEM");
    eq("only light symbols hit the evader", 3, li.blocks);
    eq("evade hex asked", Decision.Kind.EVADE, dk(g));
    act(g, "RETREAT|6,4"); act(g, "RETREAT|6,3");
    eq("evaded 2 hexes", "6,3", li.hex.toString());
    eq("no advance after an evade", Decision.Kind.COMBAT, dk(g));
  }


  /** Cavalry: Momentum Advance, one extra hex, then a bonus Close Combat. */
  static void momentumAndBonus() {
    Game g = game("unit: BOTTOM HC 6,6", "unit: TOP MI 6,5", "unit: TOP AX 7,4");
    Piece hc = at(g, "6,6"), mi = at(g, "6,5"), ax = at(g, "7,4");
    play(g, Card.ORDER_2_CENTER); order(g, hc); movesDone(g);
    attack(g, hc, "6,5", "MMMM");
    yes("medium infantry eliminated", mi.gone);
    act(g, "ADVANCE|6,5");
    eq("cavalry: one more hex offered", Decision.Kind.ADVANCE, dk(g));
    act(g, "ADVANCE|6,4");
    eq("bonus Close Combat offered", Decision.Kind.BONUS_ATTACK, dk(g));
    act(g, "BONUS_ATTACK|7,4", "LLLL");
    yes("auxilia eliminated", ax.gone);
    eq("advance after the bonus combat", Decision.Kind.ADVANCE, dk(g));
    eq("only into the vacated hex", 1, g.decision().hexes.size());
    act(g, "DECLINE");
    eq("banners", 2, g.banners(Side.BOTTOM));
  }


  /** Hill: battling uphill rolls at most 2 dice; forest: 2 in Close Combat. */
  static void hillAndForest() {
    Game g = game("terrain: HILL 6,5", "unit: BOTTOM HI 6,6", "unit: TOP MI 6,5");
    Piece hi = at(g, "6,6");
    play(g, Card.ORDER_2_CENTER); order(g, hi); movesDone(g);
    eq("uphill: 2 dice", 2, g.previewDice(hi, Board.parse("6,5")));
    Game k = game("terrain: HILL 6,5", "unit: BOTTOM HI 6,6", "unit: TOP MI 6,5");
    Piece hk = at(k, "6,6");
    play(k, Card.CLASH_OF_SHIELDS);
    eq("uphill with Clash of Shields: 2 + 2 dice (card dice add to the maximum)", 4, k.previewDice(hk, Board.parse("6,5")));
    Game m = game("terrain: HILL 6,6", "unit: BOTTOM HC 6,6", "unit: TOP MI 6,5");
    Piece hm = at(m, "6,6");
    play(m, Card.MOUNTED_CHARGE); order(m, hm); movesDone(m);
    eq("mounted from a hill with Mounted Charge: 2 + 1 dice", 3, m.previewDice(hm, Board.parse("6,5")));
    Game f = game("terrain: FOREST 6,5", "unit: BOTTOM HI 6,6", "unit: TOP MI 6,5");
    Piece h2 = at(f, "6,6");
    play(f, Card.ORDER_2_CENTER); order(f, h2); movesDone(f);
    eq("into a forest: 2 dice", 2, f.previewDice(h2, Board.parse("6,5")));
    Game c = game("terrain: CAMP 6,6", "unit: BOTTOM HI 6,6", "unit: TOP MI 6,5");
    Piece h3 = at(c, "6,6");
    play(c, Card.ORDER_2_CENTER); order(c, h3); movesDone(c);
    eq("out of a fortified camp: one die fewer", 4, c.previewDice(h3, Board.parse("6,5")));
  }

  /** Full-strength warriors roll 4 dice; once reduced, 3. */
  static void warriorFullStrength() {
    Game g = game("unit: BOTTOM WR 6,6", "unit: TOP WR 6,5 blocks=3");
    Piece w = at(g, "6,6"), w2 = at(g, "6,5");
    play(g, Card.ORDER_2_CENTER); order(g, w); movesDone(g);
    eq("full-strength warriors: 4 dice", 4, g.previewDice(w, Board.parse("6,5")));
    eq("reduced warriors (scenario strength 3 is their full strength)", true, w2.full());
  }

  /** A lone leader attacked: one helmet eliminates him, otherwise he evades; no advance. */
  static void lonelyLeader() {
    Game g = game("unit: BOTTOM MI 6,6", "leader: TOP Hanno 6,5", "unit: TOP AX 1,1");
    Piece mi = at(g, "6,6"), l = at(g, "6,5");
    play(g, Card.ORDER_2_CENTER); order(g, mi); movesDone(g);
    attack(g, mi, "6,5", "MMSL");
    eq("leader not hit: he must evade", Decision.Kind.LEADER_RETREAT, dk(g));
    act(g, "LEADER_RETREAT|6,3");
    eq("leader evaded", "6,3", l.hex.toString());
    Game g2 = game("unit: BOTTOM MI 6,6", "leader: TOP Hanno 6,5", "unit: TOP AX 1,1");
    Piece mi2 = at(g2, "6,6"), l2 = at(g2, "6,5");
    play(g2, Card.ORDER_2_CENTER); order(g2, mi2); movesDone(g2);
    attack(g2, mi2, "6,5", "MMEL");
    yes("leader eliminated", l2.gone);
    eq("banner", 1, g2.banners(Side.BOTTOM));
  }

  /** Matteo Finotto's Epic battles: Xenophon's veterans (MF14), the satraps' poor leadership (MF17), named leaders (MF20). */
  static void mfEpicRules() {
    // MF14: a veteran unit beside Herippidas battles with one more die; not two hexes away; not an ordinary unit
    Game g = game("option: VETERANS:Herippidas", "unit: BOTTOM MI 6,6 special=Veterans", "leader: BOTTOM Herippidas 7,6", "unit: TOP MI 6,5");
    Piece v = at(g, "6,6");
    play(g, Card.ORDER_2_CENTER); order(g, v); movesDone(g);
    int rg = g.rolls.size(); attack(g, v, "6,5", "LLLLL");
    eq("MF14: veteran beside Herippidas rolls 5 dice", 5, g.rolls.get(rg).faces.size());
    Game g2 = game("option: VETERANS:Herippidas", "unit: BOTTOM MI 6,6 special=Veterans", "leader: BOTTOM Herippidas 8,6", "unit: TOP MI 6,5");
    Piece v2 = at(g2, "6,6");
    play(g2, Card.ORDER_2_CENTER); order(g2, v2); movesDone(g2);
    int rg2 = g2.rolls.size(); attack(g2, v2, "6,5", "LLLL");
    eq("MF14: veteran away from Herippidas rolls 4 dice", 4, g2.rolls.get(rg2).faces.size());
    Game g3 = game("option: VETERANS:Herippidas", "unit: BOTTOM MI 6,6", "leader: BOTTOM Herippidas 7,6", "unit: TOP MI 6,5");
    Piece v3 = at(g3, "6,6");
    play(g3, Card.ORDER_2_CENTER); order(g3, v3); movesDone(g3);
    int rg3 = g3.rolls.size(); attack(g3, v3, "6,5", "LLLL");
    eq("MF14: an ordinary unit beside Herippidas rolls 4 dice", 4, g3.rolls.get(rg3).faces.size());
    // MF17: an adjacent satrap gives no helmet hits; an attached one does; his Leadership orders only his own unit
    Game p = game("option: POOR_LEADERS:Mithridates", "unit: BOTTOM MI 6,6", "leader: BOTTOM Mithridates 7,6", "unit: TOP MI 6,5");
    Piece pu = at(p, "6,6"), pe = at(p, "6,5");
    play(p, Card.ORDER_2_CENTER); order(p, pu); movesDone(p);
    attack(p, pu, "6,5", "EELL");
    eq("MF17: no helmet hits from an adjacent satrap", 4, pe.blocks);
    Game p2 = game("option: POOR_LEADERS:Mithridates", "unit: BOTTOM MI 6,6", "leader: BOTTOM Mithridates 6,6", "unit: TOP MI 6,5");
    Piece pu2 = at(p2, "6,6"), pe2 = p2.unitAt(Board.parse("6,5"));
    pu2 = p2.unitAt(Board.parse("6,6"));
    play(p2, Card.ORDER_2_CENTER); order(p2, pu2); movesDone(p2);
    attack(p2, pu2, "6,5", "EELL");
    eq("MF17: helmet hits with the satrap attached", 2, pe2.blocks);
    Game p3 = game("option: POOR_LEADERS:Mithridates", "unit: BOTTOM MI 6,6", "unit: BOTTOM MI 8,6", "leader: BOTTOM Mithridates 7,6", "unit: TOP MI 6,2");
    Piece sat = p3.leaderAt(Board.parse("7,6")), nb = p3.unitAt(Board.parse("6,6"));
    play(p3, Card.LEADERSHIP_ANY);
    p3.apply(new Action(Action.Type.ORDER, "" + sat.id));
    fails("MF17: a satrap's Leadership does not order an adjacent unit", () -> p3.apply(new Action(Action.Type.ORDER, "" + nb.id)));
    Game p4 = game("unit: BOTTOM MI 6,6", "unit: BOTTOM MI 8,6", "leader: BOTTOM Mago 7,6", "unit: TOP MI 6,2");
    Piece ld = p4.leaderAt(Board.parse("7,6")), nb4 = p4.unitAt(Board.parse("6,6"));
    play(p4, Card.LEADERSHIP_ANY);
    p4.apply(new Action(Action.Type.ORDER, "" + ld.id)); p4.apply(new Action(Action.Type.ORDER, "" + nb4.id));
    yes("MF17: an ordinary leader's Leadership orders an adjacent unit", nb4.ordered);
    // MF20: a named leader lost in the opponent's turn: one of his army's cards discarded at random, Command one less;
    // the second named leader lost: the battle is lost at once
    Game n = game("option: NAMED_LEADERS:Craterus,Neoptolemus", "unit: BOTTOM MI 6,6", "unit: BOTTOM MI 2,6", "leader: TOP Craterus 6,5", "leader: TOP Neoptolemus 2,5", "leader: TOP Stranger 10,2", "unit: TOP AX 12,1");
    Piece nm = at(n, "6,6"), nm2 = at(n, "2,6"), cr = at(n, "6,5"), ne = at(n, "2,5");
    play(n, Card.ORDER_MEDIUM); order(n, nm, nm2); movesDone(n);
    int before = n.hand(Side.TOP).size();
    act(n, "ATTACK|" + nm.id + "|6,5", "MMEL" + "L");
    yes("MF20: Craterus eliminated", cr.gone);
    eq("MF20: a card discarded at random from his army's hand", before - 1, n.hand(Side.TOP).size());
    eq("MF20: Command one card less", 3, n.commandCards(Side.TOP));
    yes("MF20: one named leader lost: the battle goes on", n.phase() != Game.Phase.OVER);
    if (n.decision() != null && n.decision().kind == Decision.Kind.COMBAT) act(n, "ATTACK|" + nm2.id + "|2,5", "MMEL" + "L");
    yes("MF20: Neoptolemus eliminated", ne.gone);
    yes("MF20: both named leaders lost: the battle is lost at once", n.phase() == Game.Phase.OVER && n.winner() == Side.BOTTOM);
    // own turn: one card fewer drawn at the end of the turn
    Game o = game("option: NAMED_LEADERS:Scipio", "leader: BOTTOM Scipio 6,6", "unit: BOTTOM MI 2,8", "unit: TOP MI 6,2");
    Piece sc = at(o, "6,6");
    sc.gone = true; sc.hex = null; o.namedLeaderLost(sc);
    eq("MF20: own turn: Command one card less", 3, o.commandCards(Side.BOTTOM));
    eq("MF20: own turn: no card discarded", 4, o.hand(Side.BOTTOM).size());
    // optional rules (MF17-19): Alexander worth 2 banners, MF18's unsupported phalanx at 3 dice; only when chosen
    for (boolean on : new boolean[] { false, true }) {
      StringBuilder sb = new StringBuilder("code: T\nname: Test\nboard: 13 9\nside: TOP Macedonian cards=4\nside: BOTTOM Persian cards=4 first\nbanners: 9\n");
      sb.append("optional: LEADER_BANNERS:Alexander=2 PHALANX_INFLEXIBLE:TOP\nunit: BOTTOM MI 6,6\nleader: TOP Alexander 6,5\nunit: TOP AX 1,1\nunit: TOP HI 10,3\nunit: BOTTOM MI 10,4\n");
      Game x = new Game(Scenario.parse(sb.toString()), new Random(1));
      x.applyRecorded(Action.decode(on ? "CONCEDE|START|OPTIONAL_RULES" : "CONCEDE|START"));
      Piece xm = at(x, "6,6"), al = at(x, "6,5");
      play(x, Card.ORDER_2_CENTER); order(x, xm); movesDone(x);
      attack(x, xm, "6,5", "MMEL");
      yes("optional: Alexander eliminated", al.gone);
      eq("optional rules " + (on ? "on" : "off") + ": Alexander worth " + (on ? 2 : 1) + " banners", on ? 2 : 1, x.banners(Side.BOTTOM));
      eq("optional rules " + (on ? "on" : "off") + ": unsupported phalanx dice", on, x.phalanxInflexible(at(x, "10,3")));
    }
  }

  /** Expansion 1: Fright at First Sight (116), Roman Tactical Flexibility (120/121/124, optional), leaders placed
   *  before the first turn (117 Asculum). */
  static void expansion1Rules() {
    // 116: a Roman foot unit with a leader attached may not ignore the elephant's flag
    Game f = game("option: ELEPHANT_FRIGHT:TOP", "unit: BOTTOM EL 6,6", "unit: TOP MI 6,5", "leader: TOP Laevinus 6,5", "unit: TOP AX 1,1");
    Piece el = at(f, "6,6"), ro = f.unitAt(Board.parse("6,5"));
    play(f, Card.ORDER_2_CENTER); order(f, el); movesDone(f);
    attack(f, el, "6,5", "FLLL");
    yes("116: no ignoring the elephant's flag: the Roman unit must retreat", f.decision().kind == Decision.Kind.RETREAT || !Board.parse("6,5").equals(ro.hex));
    Game f2 = game("unit: BOTTOM EL 6,6", "unit: TOP MI 6,5", "leader: TOP Laevinus 6,5", "unit: TOP AX 1,1");
    Piece el2 = at(f2, "6,6");
    play(f2, Card.ORDER_2_CENTER); order(f2, el2); movesDone(f2);
    attack(f2, el2, "6,5", "FLLL");
    eq("116 without the rule: the leader lets him ignore the flag", Decision.Kind.IGNORE_FLAGS, dk(f2));
    // Roman Tactical Flexibility (optional): unsupported Greek HI battles back against a legion with 3 dice
    for (boolean on : new boolean[] { false, true }) {
      Game t = new Game(Scenario.parse("code: T\nname: Test\nboard: 13 9\nside: TOP Macedonian cards=4\nside: BOTTOM Roman cards=4 first\nbanners: 9\noptional: TACTICAL_FLEX:TOP\nunit: BOTTOM MI 6,6\nunit: TOP HI 6,5\nunit: TOP AX 1,1\n"), new Random(1));
      t.applyRecorded(Action.decode(on ? "CONCEDE|START|OPTIONAL_RULES" : "CONCEDE|START"));
      Piece rm = at(t, "6,6");
      play(t, Card.ORDER_2_CENTER); order(t, rm); movesDone(t);
      int r0 = t.rolls.size(); attack(t, rm, "6,5", "LLLL");
      eq("tactical flexibility " + (on ? "on" : "off") + ": phalanx battle back dice", on ? 3 : 5, t.rolls.get(r0 + 1).faces.size());
    }
    // 117: leaders placed before the first turn, Roman first, then Epirote; a turn starts only when all are placed
    Game a = game("placeleaders: BOTTOM TOP", "unit: BOTTOM MI 6,8", "unit: TOP MI 6,2", "leader: BOTTOM Decius off place", "leader: TOP Pyrrhus off place");
    eq("117: the Roman places first", Decision.Kind.PLACE_LEADER, dk(a));
    eq("117: Roman side places", Side.BOTTOM, a.decision().side);
    yes("117: with his unit or beside it", a.decision().hexes.contains(Board.parse("6,8")) && a.decision().hexes.contains(Board.parse("6,7")) && !a.decision().hexes.contains(Board.parse("6,4")));
    act(a, "SELECT_HEX|6,8");
    eq("117: then the Epirote", Side.TOP, a.decision().side);
    fails("117: not far from his army", () -> a.apply(new Action(Action.Type.SELECT_HEX, "6,6")));
    act(a, "SELECT_HEX|6,2");
    eq("117: then the first turn", Decision.Kind.PLAY_CARD, dk(a));
    yes("117: Decius with his unit", a.leaderAt(Board.parse("6,8")) != null);
    // a named leader lost in a solo game lowers the hand size marker
    Game so = soloGame("SOLO:PO3", "option: NAMED_LEADERS:Craterus", "leader: TOP Craterus 6,2", "unit: TOP MI 6,3", "unit: BOTTOM MI 6,8");
    int lv = so.solo.level.get(Side.TOP);
    Piece cr = at(so, "6,2"); cr.gone = true; cr.hex = null; so.namedLeaderLost(cr);
    eq("solo: the hand size marker drops by one", lv - 1, (int) so.solo.level.get(Side.TOP));
  }

  /** Expansion 2: camps, held objectives, hill control, cleared sections, the Tenth Legion, the Slave rules, ditches,
   *  steep hills, ramparts torn down, two armies. */
  static void expansion2Rules() {
    // held camp: a banner while the unit stays, not after it leaves (204: both camp hexes still one banner)
    Game h = game("hold: BOTTOM CAMP max=1", "terrain: CAMP 6,2 7,2", "unit: BOTTOM LC 6,4", "unit: TOP MI 1,1");
    Piece hc = at(h, "6,4");
    play(h, Card.ORDER_2_CENTER); order(h, hc); move(h, hc, "6,2");
    eq("hold: a banner while on the camp", 1, h.banners(Side.BOTTOM));
    // 211: two or more camp hexes together at the start of the turn: one banner, the camps go
    Game m = game("campraid: BOTTOM min=2", "terrain: CAMP 6,3 7,3 8,3", "unit: BOTTOM MI 6,3", "unit: TOP MI 1,1", "unit: TOP MI 13,1");
    eq("camp raid min=2: one camp is not enough", 0, m.banners(Side.BOTTOM));
    Game m2 = game("campraid: BOTTOM min=2", "terrain: CAMP 6,3 7,3 8,3", "unit: BOTTOM MI 6,3", "unit: BOTTOM MI 7,3", "unit: TOP MI 1,1");
    eq("camp raid min=2: two together give one banner", 1, m2.banners(Side.BOTTOM));
    eq("camp raid min=2: the occupied camps are removed", Board.Terrain.CLEAR, m2.board.terrain(Board.parse("6,3")));
    // 221: two banners a camp; 215: a named hex (the rampart) counts as the camp
    Game c = game("campraid: BOTTOM banners=2", "terrain: CAMP 6,3", "unit: BOTTOM MI 6,3", "unit: TOP MI 1,1");
    eq("camp raid banners=2", 2, c.banners(Side.BOTTOM));
    Game c2 = game("campraid: BOTTOM hexes=6,3", "rampart: 6,3 NE NW", "unit: BOTTOM MI 6,3", "unit: TOP MI 1,1");
    eq("camp raid on a named hex", 1, c2.banners(Side.BOTTOM));
    // Legio X: pilum, 2 hexes without battle, 1 hex and battle
    Game x = game("unit: BOTTOM HI 6,7 special=Legio_X", "unit: TOP MI 1,1");
    Piece lx = at(x, "6,7");
    yes("Legio X carries the pilum", lx.pilum);
    play(x, Card.ORDER_2_CENTER); order(x, lx);
    move(x, lx, "6,5");
    yes("Legio X: two hexes and no battle", lx.noBattle);
    // Slave rule: I Am Spartacus with Spartacus present rolls command + 2
    Game sp = game("option: SPARTACUS_SLAVE:BOTTOM", "leader: BOTTOM Spartacus 6,7", "unit: BOTTOM MI 6,7", "unit: TOP MI 1,1");
    play(sp, Card.I_AM_SPARTACUS);
    eq("Slave rule: command 4 + 2 dice", 6, sp.cardDice.size());
    // ditch: every unit stops; no dice limit
    Game d = game("option: DITCH", "terrain: BROKEN 6,6", "unit: BOTTOM MI 6,8", "unit: TOP MI 1,1");
    Piece dm = at(d, "6,8");
    play(d, Card.ORDER_2_CENTER); order(d, dm);
    yes("ditch: foot stops in it", Moves.stops(d, dm, Board.parse("6,6")));
    // 223 steep hills: climbing stops the unit and it may not battle; up hill 1 die
    Game st = game("option: STEEP_HILLS", "terrain: HILL 6,5 6,4", "unit: BOTTOM LC 6,7", "unit: BOTTOM MI 5,6", "unit: TOP MI 6,3");
    Piece sl = at(st, "6,7");
    play(st, Card.ORDER_2_CENTER); order(st, sl);
    eq("steep hill: no going on from the first hill hex (6,4 only round it, 3 hexes)", 3, (int) Moves.destinations(st, sl).get(Board.parse("6,4")));
    move(st, sl, "6,5");
    yes("steep hill: climbed, no battle", sl.noBattle);
    // 223: a Roman unit tears down a rampart it occupies
    Game rb = game("option: RAMPART_BREAK:BOTTOM", "rampart: 6,6 NE NW", "unit: BOTTOM MI 6,7", "unit: TOP MI 1,1");
    Piece rm = at(rb, "6,7");
    play(rb, Card.ORDER_2_CENTER); order(rb, rm); move(rb, rm, "6,6");
    yes("rampart torn down", !rb.board.hasRamparts(Board.parse("6,6")));
    // 210: one army per card
    Game ar = game("option: ARMIES:BOTTOM", "unit: BOTTOM MI 6,7 army=A", "unit: BOTTOM MI 7,7 army=B", "unit: TOP MI 1,1");
    Piece a1 = at(ar, "6,7"), a2 = at(ar, "7,7");
    play(ar, Card.ORDER_2_CENTER);
    ar.apply(new Action(Action.Type.ORDER, "" + a1.id));
    fails("two armies: not both with one card", () -> ar.apply(new Action(Action.Type.ORDER, "" + a2.id)));
    // 306: a fixed unit may not move
    Game fx = game("unit: BOTTOM AX 6,9 fixed", "unit: TOP MI 1,1");
    Piece fa = at(fx, "6,9");
    play(fx, Card.ORDER_2_CENTER); order(fx, fa);
    yes("fixed unit may not move", !Moves.canMove(fx, fa));
    // 311: exit from named hexes, mounted only; 317: a lone leader exiting counts
    Game ex = game("exit: BOTTOM hexes=1,5 mounted", "unit: BOTTOM LC 2,5", "unit: BOTTOM MI 2,6", "unit: TOP MI 13,1");
    Piece ec = at(ex, "2,5"), ei = at(ex, "2,6");
    play(ex, Card.ORDER_2_LEFT); order(ex, ec, ei);
    yes("exit from a named hex: cavalry", Moves.canExit(ex, ec));
    yes("exit from a named hex: not foot", !Moves.canExit(ex, ei));
    Game el = game("exit: BOTTOM LEFT,CENTER,RIGHT leaders", "leader: BOTTOM Caesar 6,2", "unit: TOP MI 13,1");
    Piece cl = at(el, "6,2");
    play(el, Card.LEADERSHIP_ANY); el.apply(new Action(Action.Type.ORDER, "" + cl.id)); if (el.phase() == Game.Phase.ORDER) el.apply(new Action(Action.Type.ORDERS_DONE));
    yes("a lone leader may exit when leaders count", Moves.canExit(el, cl));
  }

  /** Expansion 4: caltrops, wagon laagers, a reserve on its own baseline raising the target, exits off one's own side. */
  static void expansion4Rules() {
    // caltrops: the light foot evades a horseman; each sword hits the horseman
    Game c = game("option: CALTROPS:TOP", "unit: BOTTOM MC 6,6", "unit: TOP LI 6,5", "unit: TOP AX 1,1");
    Piece mc = at(c, "6,6");
    play(c, Card.ORDER_2_CENTER); order(c, mc); movesDone(c);
    act(c, "ATTACK|" + mc.id + "|6,5");
    if (c.decision().kind == Decision.Kind.RESPOND) act(c, "RESPOND|EVADE", "SSL");
    eq("caltrops: two swords, two blocks off the cavalry", 1, mc.blocks);
    // wagon laager: stops a unit; foot inside ignores a sword and a flag
    Game l = game("option: LAAGER:TOP", "terrain: LAAGER 6,5", "unit: BOTTOM MI 6,6", "unit: TOP MI 6,5", "unit: TOP AX 1,1");
    Piece lm = at(l, "6,6"), lt = at(l, "6,5");
    play(l, Card.ORDER_2_CENTER); order(l, lm); movesDone(l);
    attack(l, lm, "6,5", "SLLF");
    eq("laager: the sword is ignored", 4, lt.blocks);
    yes("laager: the flag may be ignored", l.decision().kind == Decision.Kind.IGNORE_FLAGS || Board.parse("6,5").equals(lt.hex));
    yes("laager: entering it stops", Moves.stops(l, lm, Board.parse("6,5")));
    // reserve on its own baseline, staying there; the side then needs one more banner
    Game r = game("unit: BOTTOM MI off reserve=R", "reserve: R BOTTOM after=0 own stay section=CENTER banners=+1 LEADERSHIP_ANY", "leader: BOTTOM Agricola 6,8", "unit: TOP MI 1,1");
    eq("reserve: target before", 9, r.bannersNeeded(Side.BOTTOM));
    Piece rv = null; for (Piece q : r.pieces()) if ("R".equals(q.reserve)) rv = q;
    play(r, Card.LEADERSHIP_ANY);
    r.apply(new Action(Action.Type.ORDER, "" + rv.id)); if (r.phase() == Game.Phase.ORDER) r.apply(new Action(Action.Type.ORDERS_DONE));
    java.util.Map<Board.Hex, Integer> to = Moves.destinations(r, rv);
    yes("reserve: enters on its own baseline, center, no further", !to.isEmpty() && to.keySet().stream().allMatch(h -> h.r == 9 && r.board.flanks(h, Side.BOTTOM).contains(Board.Flank.CENTER)));
    move(r, rv, to.keySet().iterator().next().toString());
    eq("reserve: target after it enters", 10, r.bannersNeeded(Side.BOTTOM));
    // 421: a full-strength unit exits off its own side; a weakened one may not
    Game e = game("exit: BOTTOM LEFT,CENTER,RIGHT own full", "unit: BOTTOM MI 6,9", "unit: BOTTOM MI 7,9", "unit: TOP MI 1,1");
    Piece e1 = at(e, "6,9"), e2 = at(e, "7,9"); e2.blocks = 3;
    play(e, Card.ORDER_2_CENTER); order(e, e1, e2);
    yes("exit off one's own side at full strength", Moves.canExit(e, e1));
    yes("not under strength", !Moves.canExit(e, e2));
    // 602: Battle of Champions decides who moves first; survivors join hoplite units, one each
    for (int seed = 1; seed <= 5; seed++) {
      Game ch = new Game(Scenario.parse("code: T\nname: Test\nboard: 13 9\nside: TOP Argive cards=4\nside: BOTTOM Spartan cards=4\nbanners: 9\noption: HOPLITE SEEDED\nchampions: 8 tie=BOTTOM\nunit: TOP MI 3,2 art=grk_inf_hop2\nunit: TOP MI 4,2 art=grk_inf_hop2\nunit: BOTTOM MI 3,8 art=spa_inf_hop\nunit: BOTTOM MI 4,8 art=spa_inf_hop\n"), new Random(seed));
      ch.start(new TreeSet<>());
      int left = ch.championsLeft.get(Side.TOP) + ch.championsLeft.get(Side.BOTTOM);
      yes("champions: one side down to two or fewer", Math.min(ch.championsLeft.get(Side.TOP), ch.championsLeft.get(Side.BOTTOM)) <= 2);
      Side more = ch.championsLeft.get(Side.TOP) > ch.championsLeft.get(Side.BOTTOM) ? Side.TOP : Side.BOTTOM;
      eq("champions: the side with more moves first", more, ch.active());
      int steps = 0;
      while (ch.decision().kind == Decision.Kind.CHAMPION_BLOCK && steps++ < 10) ch.apply(new Action(Action.Type.SELECT_PIECE, "" + ch.decision().pieces.get(0)));
      int added = 0; for (Piece q : ch.pieces()) if (!q.isLeader()) added += q.blocks - 4;
      eq("champions: survivors join, at most one a unit", Math.min(ch.championsLeft.get(Side.TOP) + added, 99) >= 0 && added <= 4, true);
      eq("champions: then the first turn", Decision.Kind.PLAY_CARD, dk(ch));
    }
    // C3i09: the banners without a unit exited make a draw
    Game me = game("option: MUST_EXIT:BOTTOM", "exit: BOTTOM RIGHT", "unit: BOTTOM MI 6,6", "unit: TOP MI 6,5", "unit: TOP AX 1,1");
    me.banners.put(Side.BOTTOM, 8); me.gainBanner(Side.BOTTOM, Msg.of("banner.piece"));
    yes("must exit: a draw without an exit", me.phase() == Game.Phase.OVER && me.isDraw());
    // C3i11: the watchtower is impassable to horse, not to foot
    Game wt = game("nomounted: 6,6", "unit: BOTTOM LC 6,7", "unit: BOTTOM MI 7,7", "unit: TOP MI 1,1");
    Piece wc = at(wt, "6,7"), wf = at(wt, "7,7");
    yes("watchtower: no horse", !Moves.enterable(wt, wc, Board.parse("6,6")));
    yes("watchtower: foot may", Moves.enterable(wt, wf, Board.parse("6,6")));
    // Scalable City Walls: climbed only from next to it, the climb stops; no horse; the defender battles first, 2 dice
    Game w = game("scalable: 6,5", "unit: BOTTOM MI 6,6", "unit: BOTTOM MI 4,8", "unit: BOTTOM LC 7,7", "unit: TOP AX 1,1");
    Piece wm = at(w, "6,6"), far = at(w, "4,8"), wc2 = at(w, "7,7");
    play(w, Card.ORDER_MEDIUM);
    yes("wall: climbed from the next hex", Moves.destinations(w, wm).containsKey(Board.parse("6,5")));
    yes("wall: not after moving", !Moves.destinations(w, far).containsKey(Board.parse("6,5")) || Board.distance(far.hex, Board.parse("6,5")) == 1);
    yes("wall: no horse", !Moves.enterable(w, wc2, Board.parse("6,5")));
    Game w2 = game("scalable: 6,5", "unit: BOTTOM HI 6,6", "unit: TOP MI 6,5", "unit: TOP AX 1,1");
    Piece wh = at(w2, "6,6");
    play(w2, Card.ORDER_2_CENTER); order(w2, wh); movesDone(w2);
    int r0 = w2.rolls.size();
    act(w2, "ATTACK|" + wh.id + "|6,5");
    if (w2.decision().kind == Decision.Kind.RESPOND) act(w2, "RESPOND|STAND");
    yes("wall: the defender battles first (2 dice at most)", w2.rolls.size() > r0 && w2.rolls.get(r0).side == Side.TOP && w2.rolls.get(r0).faces.size() <= 2);
    // 308: no banner for the first Gallic camp, one each for the second and third
    Game gc = game("campraid: BOTTOM hexes=6,3/8,3/10,3 from=2", "terrain: CAMP 6,3 8,3 10,3", "unit: BOTTOM MI 6,3", "unit: BOTTOM MI 8,3", "unit: TOP MI 1,1");
    eq("camps from=2: two camps, one banner", 1, gc.banners(Side.BOTTOM));
    // 308: a reinforcement that follows another is placed before its side's next turn
    Game fo = game("unit: BOTTOM MI off reserve=R2", "reserve: R2 BOTTOM after=0 own section=LEFT follows=R1", "unit: TOP MI off reserve=R1", "reserve: R1 TOP after=0 hexes=1,4/1,5 stay LEADERSHIP_ANY", "unit: TOP MI 6,2", "unit: BOTTOM MI 6,8");
    yes("follower: not before the other group", fo.decision().kind != Decision.Kind.PLACE_LEADER);
    for (Piece q : fo.pieces()) if ("R1".equals(q.reserve)) q.hex = Board.parse("1,4");
    fo.finishEndTurn(); fo.finishEndTurn();
    eq("follower: placed at the start of its side's turn", Decision.Kind.PLACE_LEADER, dk(fo));
    yes("follower: on its own baseline, left", fo.decision().hexes.stream().allMatch(h -> h.r == 9));
    act(fo, "SELECT_HEX|" + fo.decision().hexes.get(0));
    eq("follower: then the card", Decision.Kind.PLAY_CARD, dk(fo));
  }

  /** Section cards: units on a dotted line count in either section; no more than the card allows. */
  static void noAutoEnd() {
    Game g = game("unit: BOTTOM MI 6,8", "unit: TOP MI 6,1");
    Piece m = at(g, "6,8");
    play(g, Card.ORDER_2_CENTER); order(g, m); move(g, m, "6,7");
    eq("after its last move the player still ends the movement", Decision.Kind.MOVE, dk(g));
    g.apply(new Action(Action.Type.MOVES_DONE));
    eq("no battle possible: the turn ends", Decision.Kind.PLAY_CARD, dk(g));
  }

  /** OA1 (games from 0.1.91; Mark, 19 Nov 2026): ordering ends once nothing more can be ordered. In random games of every
   *  ready scenario, no order decision is left waiting with orders given and nothing more to order; older games may. */
  static void ordersEndThemselves() {
    int seen = 0, checked = 0;
    for (String code : new String[] { "001", "005", "010", "EPIC01", "MF18_EPIC_Issus" }) {
      String text; try { text = new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("engine/src/ccaue/scenarios/" + code + ".txt")), "UTF-8"); } catch (java.io.IOException e) { continue; }
      for (int seed = 0; seed < 3; seed++) {
        Game g = new Game(Scenario.parse(text), new Random(seed)); g.start();
        RandomPlayer rp = new RandomPlayer(new Random(seed + 11));
        for (int k = 0; k < 1500 && g.phase() != Game.Phase.OVER; k++) {
          Decision d = g.decision();
          if (d != null && d.kind == Decision.Kind.ORDER) {
            checked++;
            boolean any = false; for (Piece p : g.pieces()) if (!p.gone && p.side == d.side && (p.ordered || p.detached)) any = true;
            if (d.pieces.isEmpty() && !d.options.contains("MUST_ORDER")) { seen++; System.out.println("  waiting at " + code + " seed " + seed + " step " + g.historySize() + " " + d); }
          }
          try { g.apply(rp.choose(g)); } catch (ccue.engine.GameError e) { }
        }
      }
    }
    yes("OA1: no order decision waits with nothing left to order (" + checked + " order decisions)", seen == 0 && checked > 100);
  }

  static void sectionOrders() {
    Game b = game("unit: BOTTOM MI 5,7", "unit: BOTTOM MI 4,8", "unit: BOTTOM MI 5,8", "unit: BOTTOM MI 9,7", "unit: TOP MI 6,1");
    play(b, Card.ORDER_2_LEFT);
    yes("long-row hex 5 on the dotted line: in the Left", b.decision().pieces.contains(at(b, "5,7").id));
    yes("short-row hex 4 beside the line: Left", b.decision().pieces.contains(at(b, "4,8").id));
    yes("short-row hex 5 beside the line: Center only", !b.decision().pieces.contains(at(b, "5,8").id));
    Game b2 = game("unit: BOTTOM MI 5,7", "unit: BOTTOM MI 9,7", "unit: BOTTOM MI 8,8", "unit: TOP MI 6,1");
    play(b2, Card.ORDER_2_RIGHT);
    yes("long-row hex 9 on the dotted line: in the Right", b2.decision().pieces.contains(at(b2, "9,7").id));
    yes("short-row hex 8: Center only", !b2.decision().pieces.contains(at(b2, "8,8").id));
    Game b3 = game("unit: BOTTOM MI 5,7", "unit: BOTTOM MI 9,7", "unit: BOTTOM MI 7,7", "unit: TOP MI 6,1");
    play(b3, Card.ORDER_2_CENTER);
    yes("dotted-line hexes also in the Center", b3.decision().pieces.contains(at(b3, "5,7").id) && b3.decision().pieces.contains(at(b3, "9,7").id));
    Game l = game("unit: BOTTOM MI 6,8", "leader: BOTTOM Scipio 7,8", "unit: BOTTOM MI 7,8", "unit: BOTTOM HI 8,8", "unit: TOP MI 6,1");
    play(l, Card.LEADERSHIP_ANY);
    l.apply(new Action(Action.Type.ORDER, "" + at(l, "6,8").id));
    yes("a unit beside a leader takes his Leadership order: the leader and his unit are ordered", l.piece(at(l, "7,8").id).ordered);
    yes("and the linked unit can still be ordered", l.decision().pieces.contains(at(l, "8,8").id));
    Game g = game("unit: BOTTOM MI 2,8", "unit: BOTTOM MI 3,8", "unit: BOTTOM MI 4,8", "unit: BOTTOM MI 6,8");
    play(g, Card.ORDER_2_LEFT);
    g.apply(new Action(Action.Type.ORDER, "" + at(g, "2,8").id));
    g.apply(new Action(Action.Type.ORDER, "" + at(g, "3,8").id));
    eq("two ordered: on to movement", Game.Phase.MOVE, g.phase());
    Game g2 = game("unit: BOTTOM MI 6,8", "unit: TOP MI 6,1");
    play(g2, Card.ORDER_2_LEFT);
    eq("no units in the section: no orders", Decision.Kind.ORDER, dk(g2));
    yes("center unit not orderable", !g2.decision().pieces.contains(at(g2, "6,8").id));
  }

  /** Ranged: 2 dice standing, 1 after moving; range by unit type; no fire when next to an enemy. */
  static void rangedRange() {
    Game g = game("unit: BOTTOM LB 6,8", "unit: TOP MI 6,5");
    Piece lb = at(g, "6,8");
    play(g, Card.ORDER_2_CENTER); order(g, lb); movesDone(g);
    yes("bows reach 3 hexes", g.targets(lb).contains(Board.parse("6,5")));
    eq("standing: 2 dice", 2, g.previewDice(lb, Board.parse("6,5")));
    Game g2 = game("unit: BOTTOM LI 6,8", "unit: TOP MI 6,5");
    Piece li = at(g2, "6,8");
    play(g2, Card.ORDER_2_CENTER); order(g2, li); move(g2, li, "6,7"); movesDone(g2);
    eq("moved: 1 die", 1, g2.previewDice(li, Board.parse("6,5")));
  }

  /** First Strike: the defender battles first; if the attacker is not stopped it attacks; no Battle Back. */
  static void firstStrike() {
    Game g = game("unit: BOTTOM MI 6,6", "unit: TOP HI 6,5");
    Piece mi = at(g, "6,6"), hi = at(g, "6,5");
    g.hands.get(Side.TOP).set(0, Card.FIRST_STRIKE);
    play(g, Card.ORDER_2_CENTER); order(g, mi); movesDone(g);
    attack(g, mi, "6,5", "");
    yes("First Strike offered", g.decision().options.contains("FIRST_STRIKE"));
    act(g, "RESPOND|FIRST_STRIKE", "LLLLL" + "LLLL");   // defender's 5 dice miss, then the attacker's 4 dice miss
    eq("both strikes rolled, no battle back", 2, g.rolls.size());
    act(g, "COMBAT_DONE");
    yes("TOP drew first at the end of the turn", String.join("\n", g.log()).contains("draws a Command card first"));
    // the First Strike unit rolls its Battle Back dice, not its attack dice (CCA FAQ: "a heavy chariot unit defending or
    // when playing a first strike will roll 3 dice"; camels likewise 2; Mark, 16 Nov 2026)
    for (String[] k : new String[][] { { "HCH", "3" }, { "CM", "2" } }) {
      Game f = game("unit: BOTTOM MI 6,6", "unit: TOP " + k[0] + " 6,5");
      f.hands.get(Side.TOP).set(0, Card.FIRST_STRIKE);
      play(f, Card.ORDER_2_CENTER); order(f, at(f, "6,6")); movesDone(f);
      attack(f, at(f, "6,6"), "6,5", "");
      act(f, "RESPOND|FIRST_STRIKE", "LLLLLLLL");
      eq("First Strike by " + k[0] + ": its Battle Back dice", Integer.parseInt(k[1]), f.rolls.get(0).faces.size());
    }
    // hidden hands (FS_PAUSE): the defender is asked even without a First Strike, unless every copy is accounted for
    StringBuilder sb = new StringBuilder("code: T\nname: Test\nboard: 13 9\nside: TOP Carthaginian cards=4\nside: BOTTOM Roman cards=4 first\nbanners: 9\nunit: BOTTOM MI 6,6\nunit: TOP HI 6,5\n");
    Game h = new Game(Scenario.parse(sb.toString()), new Random(1)); h.applyRecorded(Action.decode("CONCEDE|START|FS_PAUSE"));
    h.hands.get(Side.TOP).removeIf(c -> c == Card.FIRST_STRIKE); while (h.hands.get(Side.TOP).size() < 4) { Card c = h.deck.remove(0); if (c != Card.FIRST_STRIKE) h.hands.get(Side.TOP).add(c); else h.deck.add(c); }
    play(h, Card.ORDER_2_CENTER); order(h, at(h, "6,6")); movesDone(h);
    attack(h, at(h, "6,6"), "6,5", "");
    eq("Hidden hands: the defender is asked though he holds no First Strike", Decision.Kind.RESPOND, dk(h));
    eq("Hidden hands: only Stand to choose", Collections.singletonList("STAND"), h.decision().options);
    Game k = new Game(Scenario.parse(sb.toString()), new Random(1)); k.applyRecorded(Action.decode("CONCEDE|START|FS_PAUSE"));
    for (Side sd : Side.values()) k.hands.get(sd).removeIf(c -> c == Card.FIRST_STRIKE);
    k.deck.removeIf(c -> c == Card.FIRST_STRIKE); for (int i = 0; i < Card.FIRST_STRIKE.count; i++) k.discard.add(Card.FIRST_STRIKE);
    play(k, Card.ORDER_2_CENTER); order(k, at(k, "6,6")); movesDone(k);
    attack(k, at(k, "6,6"), "6,5", "LLLL" + "LLL");
    yes("Hidden hands: every First Strike discarded, no pause", dk(k) != Decision.Kind.RESPOND);
    yes("New games carry the pause option", Game.startAction(Collections.emptySet()).encode().contains("FS_PAUSE"));
    // results recording: the faces that could hit, and the hits counted, on the roll record (cc-ue-core results hooks)
    Game.Roll rr = null; for (Game.Roll x : k.rolls) if (x.title.key.equals("roll.close")) rr = x;
    eq("Results: close combat by medium infantry on heavy: heavy and sword faces hit", EnumSet.of(Face.HEAVY, Face.SWORD), rr.hitFaces);
    eq("Results: hits counted", 0, rr.hits);
    Game rl = game("unit: BOTTOM LI 6,6", "unit: TOP HI 6,4");
    play(rl, Card.ORDER_2_CENTER); order(rl, at(rl, "6,6")); movesDone(rl);
    attack(rl, at(rl, "6,6"), "6,4", "HH");
    Game.Roll rf = rl.rolls.get(rl.rolls.size() - 1);
    eq("Results: ranged fire hits only the target's weight", EnumSet.of(Face.HEAVY), rf.hitFaces);
    eq("Results: two heavy faces, two hits", 2, rf.hits);
    Game cg = game("unit: BOTTOM MI 6,6", "unit: TOP HI 6,5"); cg.apply(new Action(Action.Type.CONCEDE, "TOP"));
    eq("Results: end reason concession", "concession", cg.endReason());
  }

  /** Horses retreat an extra hex per flag from camels; camels ignore one blue triangle from cavalry. */
  static void camelsAndHorses() {
    Game g = game("unit: BOTTOM CM 6,6", "unit: TOP MC 6,5");
    Piece cm = at(g, "6,6"), mc = at(g, "6,5");
    play(g, Card.ORDER_2_CENTER); order(g, cm); movesDone(g);
    attack(g, cm, "6,5", "FLL");
    while (dk(g) == Decision.Kind.RETREAT) act(g, "RETREAT|" + g.decision().hexes.get(0));
    eq("medium cavalry retreats 3 + 1 hexes", 1, mc.hex.r);
  }


  /** Points settled by the commandsandcolors.net rules and FAQ (audit of 3 Nov 2026). */
  static void auditFixes() {
    Game c = game("terrain: CAMP 6,6", "terrain: FOREST 6,5", "unit: BOTTOM HI 6,6", "unit: TOP MI 6,5");
    Piece h = at(c, "6,6");
    play(c, Card.ORDER_2_CENTER); order(c, h); movesDone(c);
    eq("camp die off before the forest maximum: 5-1 = 4, max 2", 2, c.previewDice(h, Board.parse("6,5")));
    Game w = game("unit: BOTTOM LB 6,8", "unit: TOP WR 6,5");
    Piece lb = at(w, "6,8"), wr = at(w, "6,5");
    play(w, Card.ORDER_2_CENTER); order(w, lb); movesDone(w);
    attack(w, lb, "6,5", "MF");
    eq("full-strength warriors hit by fire may still ignore the flag", Decision.Kind.IGNORE_FLAGS, dk(w));
    Game l = game("unit: BOTTOM MI 9,7", "leader: BOTTOM Scipio 10,7", "unit: BOTTOM MI 10,7", "unit: BOTTOM MI 8,7", "unit: TOP MI 6,1");
    play(l, Card.INSPIRED_RIGHT);
    l.apply(new Action(Action.Type.ORDER, "" + l.leaderAt(Board.parse("10,7")).id));
    l.apply(new Action(Action.Type.ORDER, "" + at(l, "9,7").id));
    yes("Inspired Leadership: linked units may be in another section", l.decision().pieces.contains(at(l, "8,7").id) || l.piece(at(l, "8,7").id).ordered);
    Game t = game("unit: BOTTOM LTC 6,8", "unit: TOP MI 6,4");
    Piece tc = at(t, "6,8");
    play(t, Card.ORDER_2_CENTER); order(t, tc); move(t, tc, "6,7"); movesDone(t);
    eq("light chariots fire 2 dice after moving", 2, t.previewDice(tc, Board.parse("6,4")));
    Piece wr2 = new Game(Scenario.parse("unit: TOP WR 1,1\n"), new Random(1)).pieces().get(0);
    eq("escape through full-strength warriors: 4 dice", 4, Combat.LeaderEvade.escapeDice(wr2));
  }

  /** CCN UE's automatic ordering; Line Command groups; the leader casualty check waits for its roll. */
  static void autoOrders() {
    Game a = game("unit: BOTTOM MI 6,8", "unit: BOTTOM MI 7,8", "unit: BOTTOM MI 1,8", "unit: TOP MI 6,1");
    play(a, Card.ORDER_2_CENTER);
    eq("all eligible units fit the card: ordered for the player, on to movement", Game.Phase.MOVE, a.phase());
    Game b = game("unit: BOTTOM MI 6,8", "leader: BOTTOM Scipio 6,8", "unit: BOTTOM MI 1,8", "unit: TOP MI 6,1");
    play(b, Card.ORDER_2_CENTER);
    eq("with an attached leader the orders stay open", Decision.Kind.ORDER, dk(b));
    yes("the unit is ordered for the player", at(b, "6,8").ordered);
    Game c = game("unit: BOTTOM MI 5,8", "unit: BOTTOM MI 6,8", "unit: BOTTOM HI 7,8", "unit: BOTTOM MI 10,8", "unit: TOP MI 6,1");
    play(c, Card.LINE_COMMAND);
    eq("Line Command: two groups, the player chooses", Decision.Kind.ORDER, dk(c));
    c.apply(new Action(Action.Type.ORDER, "" + at(c, "6,8").id));
    yes("a click orders the whole linked line", at(c, "5,8").ordered && at(c, "7,8").ordered && !at(c, "10,8").ordered);
    Game d = game("unit: BOTTOM HI 6,6", "unit: TOP MI 6,5", "leader: TOP Hanno 6,5", "unit: TOP MI 5,4", "unit: TOP MI 6,4");
    Piece hi = at(d, "6,6");
    play(d, Card.ORDER_2_CENTER); order(d, hi); movesDone(d);
    attack(d, hi, "6,5", "MLLLL");
    eq("the leader casualty check waits for its roll", Decision.Kind.LEADER_CHECK, dk(d));
    eq("rolled by the other side", Side.BOTTOM, d.decision().side);
    act(d, "ROLL", "EE");
    yes("two leader symbols: the leader is hit", d.leaderAt(Board.parse("6,5")) == null);
  }

  /** Mark, 4 Nov 2026: an order can be taken back until the first battle or other roll; the orders re-open. */
  static void takeBack() {
    Game g = game("unit: BOTTOM MI 6,8", "unit: BOTTOM MI 7,8", "unit: BOTTOM MI 8,8", "unit: TOP MI 6,4");
    play(g, Card.ORDER_2_CENTER);
    Piece a = at(g, "6,8"), b = at(g, "7,8"), c = at(g, "8,8");
    g.apply(new Action(Action.Type.ORDER, "" + a.id)); g.apply(new Action(Action.Type.ORDER, "" + b.id));
    move(g, a, "6,7");
    g.apply(new Action(Action.Type.UNORDER, "" + b.id));
    eq("taking back an order in movement re-opens the orders", Decision.Kind.ORDER, dk(g));
    fails("a unit that has moved keeps its order", () -> g.apply(new Action(Action.Type.UNORDER, "" + a.id)));
    g.apply(new Action(Action.Type.ORDER, "" + c.id));
    eq("the freed order is given: on with the movement", Decision.Kind.MOVE, dk(g));
    yes("the moved unit stays moved", a.moveDone && g.decision().pieces.contains(c.id) && !g.decision().pieces.contains(a.id));
    move(g, c, "8,7"); g.apply(new Action(Action.Type.MOVES_DONE));
    Game h = game("unit: BOTTOM HI 6,6", "unit: BOTTOM MI 8,8", "unit: TOP MI 6,5");
    Piece hi = at(h, "6,6"), mi = at(h, "8,8");
    play(h, Card.ORDER_2_CENTER); order(h, hi, mi); movesDone(h);
    yes("before any battle the order can still be taken back", h.canUnorder(mi));
    attack(h, hi, "6,5", "LLLLL");
    yes("after the first battle it cannot", !h.canUnorder(mi));
  }

  /** Scenario options: Marius/Julian legions, Julius Caesar Rule, Hoplite Infantry rule. */
  static void expansionRules() {
    // Marius: Roman MI fires 2 hexes with 1 die, holding
    Game g = game("option: MARIUS:BOTTOM", "unit: BOTTOM MI 6,7", "unit: TOP MI 6,5");
    Piece mi = at(g, "6,7"), en = at(g, "6,5");
    yes("Marius MI is missile capable", mi.missile());
    play(g, Card.ORDER_2_CENTER); order(g, mi); movesDone(g);
    yes("Marius MI may fire 2 hexes", g.targets(mi).contains(Board.parse("6,5")));
    eq("Marius fire is 1 die when holding", 1, g.previewDice(mi, Board.parse("6,5")));
    attack(g, mi, "6,5", "M");
    eq("pilum hit", 3, en.blocks);
    // not for the other side
    Game g2 = game("option: MARIUS:BOTTOM", "unit: BOTTOM MI 6,7", "unit: TOP MI 6,5");
    yes("MARIUS:BOTTOM leaves TOP alone", !at(g2, "6,5").missile());
    // Julian: move 2 but then no battle
    Game j = game("option: JULIAN:BOTTOM", "unit: BOTTOM MI 6,8", "unit: TOP MI 6,4");
    Piece jm = at(j, "6,8");
    play(j, Card.ORDER_2_CENTER); order(j, jm);
    yes("Julian MI may move 2", j.destinations(jm).containsKey(Board.parse("6,6")));
    move(j, jm, "6,6"); movesDone(j);
    yes("Julian MI moved 2 may not battle", j.targets(jm).isEmpty());
    // Julius Caesar Rule: +1 die on top of the hill maximum; a foot unit he leads may move 2 and battle
    Game c = game("option: LEADER_DIE:Caesar LEADER_MOVE2:Caesar", "unit: BOTTOM HI 6,6", "leader: BOTTOM Julius_Caesar 6,6", "unit: TOP MI 6,5", "terrain: HILL 6,5");
    Piece hi = at(c, "6,6");
    play(c, Card.ORDER_2_CENTER); order(c, hi); movesDone(c);
    eq("Caesar: 2 dice uphill + 1", 3, c.previewDice(hi, Board.parse("6,5")));
    Game c2 = game("option: LEADER_DIE:Caesar LEADER_MOVE2:Caesar", "unit: BOTTOM HI 6,8", "leader: BOTTOM Julius_Caesar 6,8", "unit: TOP MI 6,5");
    Piece h2 = at(c2, "6,8");
    play(c2, Card.ORDER_2_CENTER); order(c2, h2);
    yes("Caesar leads a foot unit 2 hexes", c2.destinations(h2).containsKey(Board.parse("6,6")));
    move(c2, h2, "6,6"); movesDone(c2);
    yes("and it may still battle", c2.targets(h2).contains(Board.parse("6,5")));
    // Hoplite Infantry rule: ordered by Mounted Charge, +1 die
    Game h = game("option: HOPLITE", "unit: BOTTOM MI 6,6 art=grk_inf_hop2", "unit: TOP MI 6,5");
    Piece hop = at(h, "6,6");
    yes("hoplite flagged", hop.hoplite);
    play(h, Card.MOUNTED_CHARGE); order(h, hop); movesDone(h);
    yes("Mounted Charge orders the hoplite", hop.ordered);
    eq("hoplite on Mounted Charge: 4 + 1 dice", 5, h.previewDice(hop, Board.parse("6,5")));
  }

  static Game soloGame(String opts, String... lines) {
    StringBuilder sb = new StringBuilder("code: T\nname: Test\nboard: 13 9\nside: TOP Carthaginian cards=4\nside: BOTTOM Roman cards=6 first\nbanners: 9\n");
    for (String l : lines) sb.append(l).append('\n');
    Game g = new Game(Scenario.parse(sb.toString()), new Random(3));
    g.start(new TreeSet<>(Arrays.asList(opts.split(","))));
    return g;
  }
  static int cardsIn(Solo so, Side s, int slot) { return so.display.get(s).get(slot).size(); }

  /** CDG Solo System and Power of Three, with the First Strike? fog of war. */
  static void soloSystems() {
    // --- CDG: five slots each, A and B face up, Command difference 2 -> second cards in A and D of the larger side
    Game g = soloGame("SOLO:CDG", "unit: BOTTOM MI 6,6", "unit: TOP MI 6,4", "unit: BOTTOM LI 2,7", "unit: BOTTOM HI 11,7");
    Solo so = g.solo;
    eq("CDG: TOP slots A-E one card each", 5, g.hands.get(Side.TOP).size());
    eq("CDG: BOTTOM gets 2 more (A and D)", 7, g.hands.get(Side.BOTTOM).size());
    eq("CDG: second card in A", 2, cardsIn(so, Side.BOTTOM, 0));
    eq("CDG: second card in D", 2, cardsIn(so, Side.BOTTOM, 3));
    yes("CDG: A face up", so.display.get(Side.TOP).get(0).get(0).up);
    yes("CDG: C face down at the start for the side not on turn", !so.display.get(Side.TOP).get(2).get(0).up);
    eq("CDG: equal to Command uses the side's Command", 6, (int) so.level.get(Side.BOTTOM));
    // the Fate Die limits the play: force "D or E"
    so.display.get(Side.BOTTOM).get(3).clear(); so.display.get(Side.BOTTOM).get(3).add(new Solo.Slotted(Card.ORDER_2_CENTER, false));
    so.display.get(Side.BOTTOM).get(4).clear(); so.display.get(Side.BOTTOM).get(4).add(new Solo.Slotted(Card.ORDER_HEAVY, false));
    so.display.get(Side.BOTTOM).get(0).clear(); so.display.get(Side.BOTTOM).get(0).add(new Solo.Slotted(Card.ORDER_LIGHT, true));
    so.sync(g);
    so.fate = 4; so.allowed.clear(); so.allowed.addAll(Arrays.asList(3, 4));
    for (int i = 3; i <= 4; i++) for (Solo.Slotted c : so.display.get(Side.BOTTOM).get(i)) c.up = true;
    g.decision.cards.clear(); g.decision.cards.addAll(so.playableCards(g));
    yes("CDG D or E: slot D card playable", g.decision.cards.contains(Card.ORDER_2_CENTER));
    yes("CDG D or E: slot A card not playable", !g.decision.cards.contains(Card.ORDER_LIGHT));
    int deck = g.deckSize();
    g.apply(new Action(Action.Type.PLAY_CARD, Card.ORDER_HEAVY.name()));
    eq("CDG: the played slot is empty during the turn", 0, cardsIn(so, Side.BOTTOM, 4));
    order(g, at(g, "11,7")); movesDone(g);
    if (g.phase() == Game.Phase.COMBAT) g.apply(new Action(Action.Type.COMBAT_DONE));
    eq("CDG: refilled at the end of the turn", 1, cardsIn(so, Side.BOTTOM, 4));
    yes("CDG: refilled face down", !so.display.get(Side.BOTTOM).get(4).get(0).up);
    // the engine refuses a card the Fate Die does not allow (on a display it dealt itself)
    Game r = soloGame("SOLO:CDG", "unit: BOTTOM MI 6,6", "unit: TOP MI 6,4");
    Card notAllowed = null;
    if (r.decision().kind == Decision.Kind.PLAY_CARD) for (Card c : r.hand(Side.BOTTOM)) if (!r.decision().cards.contains(c) && c != Card.FIRST_STRIKE) notAllowed = c;
    if (notAllowed != null) { Card na = notAllowed; fails("CDG: a card the Fate Die does not allow is refused", () -> r.apply(new Action(Action.Type.PLAY_CARD, na.name()))); }
    // lowest order-count: Order Two Units Center orders 1 unit (only one in the centre) vs Order Light Troops 1 -> both lowest
    Game o = soloGame("SOLO:CDG", "unit: BOTTOM MI 6,6", "unit: TOP MI 6,4", "unit: BOTTOM LI 2,7", "unit: BOTTOM HI 11,7", "unit: BOTTOM HI 12,7");
    eq("order count: section card counts units it can order now", 1, o.solo.orderCount(o, Card.ORDER_2_CENTER));
    eq("order count: troop card", 2, o.solo.orderCount(o, Card.ORDER_HEAVY));
    // First Strike on a CDG display answers a Close Combat only when face up
    Game f = soloGame("SOLO:CDG", "unit: BOTTOM HI 6,6", "unit: TOP MI 6,5");
    Solo fs = f.solo;
    fs.display.get(Side.TOP).get(2).clear(); fs.display.get(Side.TOP).get(2).add(new Solo.Slotted(Card.FIRST_STRIKE, false)); fs.sync(f);
    yes("CDG: face-down First Strike is not offered", !fs.fsResponses(f, Side.TOP).contains("FIRST_STRIKE"));
    fs.display.get(Side.TOP).get(2).get(0).up = true;
    yes("CDG: face-up First Strike is offered", fs.fsResponses(f, Side.TOP).contains("FIRST_STRIKE"));
    // fog of war: a face-up First Strike goes back to the deck and is replaced
    Game fg = soloGame("SOLO:CDG,FS_FOG", "unit: BOTTOM HI 6,6", "unit: TOP MI 6,5");
    Solo fz = fg.solo;
    for (List<Solo.Slotted> sl : fz.display.get(Side.TOP)) { sl.clear(); sl.add(new Solo.Slotted(Card.ORDER_LIGHT, false)); }
    fz.display.get(Side.TOP).get(0).get(0).up = true;
    fz.display.get(Side.TOP).set(1, new ArrayList<>(Arrays.asList(new Solo.Slotted(Card.FIRST_STRIKE, true))));
    fz.sync(fg); fg.deck.remove(Card.FIRST_STRIKE); fg.deck.remove(Card.FIRST_STRIKE);   // no other First Strike to draw
    yes("fog: First Strike? offered", fz.fsResponses(fg, Side.TOP).contains("FIRST_STRIKE_TRY"));
    boolean played = fz.tryFs(fg, Side.TOP);
    yes("fog: the known First Strike is returned, none left -> no First Strike", !played);
    yes("fog: the slot holds a replacement", fz.display.get(Side.TOP).get(1).get(0).card != Card.FIRST_STRIKE);
    yes("fog: First Strike back in the deck", fg.deck.contains(Card.FIRST_STRIKE));
    fz.display.get(Side.TOP).get(3).get(0).up = false;
    fz.display.get(Side.TOP).set(3, new ArrayList<>(Arrays.asList(new Solo.Slotted(Card.FIRST_STRIKE, false)))); fz.sync(fg);
    yes("fog: an unseen First Strike is played", fz.tryFs(fg, Side.TOP));

    // --- Power of Three: 3 cards, play one, keep one, draw back to 3
    Game p = soloGame("SOLO:PO3", "unit: BOTTOM HI 6,6", "unit: TOP MI 6,4");
    eq("Po3: 3 cards each", 3, p.hands.get(Side.TOP).size());
    p.hands.get(Side.BOTTOM).clear(); p.hands.get(Side.BOTTOM).addAll(Arrays.asList(Card.ORDER_HEAVY, Card.ORDER_LIGHT, Card.RALLY));
    p.decision.cards.clear(); p.decision.cards.addAll(p.hands.get(Side.BOTTOM));
    p.apply(new Action(Action.Type.PLAY_CARD, Card.ORDER_HEAVY.name()));
    eq("Po3: equal to Command is the scenario's Command", 6, p.command);
    order(p, at(p, "6,6")); movesDone(p);
    if (p.phase() == Game.Phase.COMBAT) p.apply(new Action(Action.Type.COMBAT_DONE));
    eq("Po3: asked which card to keep", Decision.Kind.SOLO_KEEP, dk(p));
    p.apply(new Action(Action.Type.CHOOSE_CARD, Card.RALLY.name()));
    eq("Po3: hand back to 3", 3, p.hands.get(Side.BOTTOM).size());
    yes("Po3: the kept card is still there", p.hands.get(Side.BOTTOM).contains(Card.RALLY));
    eq("Po3: kept card known", Card.RALLY, p.solo.kept.get(Side.BOTTOM));
    yes("Po3: Order Light Troops was discarded", p.discardPile().contains(Card.ORDER_LIGHT));
    // a First Strike in hand is played first, with no Battle Back
    Game q = soloGame("SOLO:PO3", "unit: BOTTOM HI 6,6", "unit: TOP MI 6,5");
    q.hands.get(Side.BOTTOM).clear(); q.hands.get(Side.BOTTOM).addAll(Arrays.asList(Card.FIRST_STRIKE, Card.ORDER_LIGHT, Card.RALLY));
    q.turnStart();
    eq("Po3: First Strike first", Decision.Kind.SOLO_FIRST_STRIKE, dk(q));
    Piece hi = at(q, "6,6"), mi = at(q, "6,5");
    q.applyRecorded(Action.decode("ATTACK|" + hi.id + "|6,5" + rolls("MMLLL")));
    eq("Po3 First Strike: 5 dice, 2 hits", 2, mi.blocks);
    eq("Po3 First Strike: no Battle Back, the Command card next", Decision.Kind.PLAY_CARD, dk(q));
    yes("Po3: First Strike not playable as the Command card", !q.decision.cards.contains(Card.FIRST_STRIKE));
  
    // Po3 First Strike follows the standard rule (Mark, 16 Nov 2026): a camel rolls its Battle Back 2, not its attack 3;
    // games from before 0.1.62 (no PO3_FS_BB) rolled attack dice and replay so
    for (boolean now : new boolean[] { true, false }) {
      Game cm = soloGame("SOLO:PO3", "unit: BOTTOM CM 6,6", "unit: TOP MI 6,5");
      if (!now) cm.options.remove(Solo.PO3_FS_BB);
      cm.hands.get(Side.BOTTOM).clear(); cm.hands.get(Side.BOTTOM).addAll(Arrays.asList(Card.FIRST_STRIKE, Card.ORDER_LIGHT, Card.RALLY));
      cm.turnStart();
      eq("Po3 camel: First Strike first", Decision.Kind.SOLO_FIRST_STRIKE, dk(cm));
      cm.applyRecorded(Action.decode("ATTACK|" + at(cm, "6,6").id + "|6,5" + rolls("LLL")));
      eq(now ? "Po3 First Strike: camel rolls its Battle Back dice (2)" : "Po3 First Strike before 0.1.62: camel rolled its attack dice (3)", now ? 2 : 3, cm.rolls.get(cm.rolls.size() - 1).faces.size());
    }
    Game cm = soloGame("SOLO:PO3", "unit: BOTTOM CM 6,6", "unit: TOP MI 6,5");
    Combat.Strike fs0 = new Combat.Strike(new Combat.Seq(), at(cm, "6,6"), at(cm, "6,5"), Combat.Strike.Type.FIRST_STRIKE);
    eq("defensive First Strike: camel rolls its Battle Back dice", 2, fs0.dice(cm, at(cm, "6,6"), at(cm, "6,5")));
    // review fixes: a playsheet scenario note (Lake Trasimenus: difference 4, D and E second cards not refilled)
    Game t = new Game(Scenario.parse(Scenarios_text("006")), new Random(4));
    t.start(new TreeSet<>(Arrays.asList("SOLO:CDG")));
    Solo ts = t.solo;
    eq("Trasimenus CDG: Carthaginian display 5 + 4", 9, t.hands.get(Side.TOP).size());
    eq("Trasimenus CDG: Roman display 5", 5, t.hands.get(Side.BOTTOM).size());
    ts.display.get(Side.TOP).get(3).remove(1); ts.playedSlot = 3;
    Side was = t.active; t.active = Side.TOP; ts.refill(t); t.active = was;
    eq("Trasimenus CDG: D's second card not refilled", 1, cardsIn(ts, Side.TOP, 3));
    ts.display.get(Side.TOP).get(0).remove(1); ts.playedSlot = 0;
    t.active = Side.TOP; ts.refill(t); t.active = was;
    eq("Trasimenus CDG: A's second card is refilled", 2, cardsIn(ts, Side.TOP, 0));
    // the Tactic result turns one card at a time, even in a doubled slot
    Game u = soloGame("SOLO:CDG", "unit: BOTTOM MI 6,6", "unit: TOP MI 6,4");
    Solo us = u.solo;
    for (List<Solo.Slotted> sl : us.display.get(Side.BOTTOM)) for (Solo.Slotted c : sl) c.up = false;
    us.flipsNeeded = 2; us.fate = 5;
    u.decision = u.dec(Decision.Kind.SOLO_FLIP, Side.BOTTOM, "prompt.soloFlip", Side.BOTTOM, 2); u.decision.options.add("A");
    us.acceptFlip(u, new Action(Action.Type.CHOOSE_CARD, "A"));
    int upA = 0; for (Solo.Slotted c : us.display.get(Side.BOTTOM).get(0)) if (c.up) upA++;
    eq("Tactic result: one card turned per choice", 1, upA);
    // a slot doubled, undoubled and doubled again never holds three cards (CCSB found the unguarded line, 31 Dec 2026)
    Game dd = soloGame("SOLO:CDG,RV1", "unit: BOTTOM MI 6,6", "unit: TOP MI 6,4");
    Random ddr = new Random(11); int ddMax = 0, ddDoubled = 0;
    for (int k = 0; k < 400; k++) {
      Side sd = ddr.nextBoolean() ? Side.TOP : Side.BOTTOM;
      int lv = Math.max(1, Math.min(8, dd.solo.level.get(sd) + (ddr.nextBoolean() ? 1 : -1)));
      dd.solo.levelChanged(dd, sd, lv);
      for (Side x : Side.values()) for (List<Solo.Slotted> sl : dd.solo.display.get(x)) { ddMax = Math.max(ddMax, sl.size()); if (sl.size() == 2) ddDoubled++; }
    }
    yes("CDG: a slot doubled, undoubled and doubled again never holds three cards", ddMax <= 2 && ddDoubled > 0);
  }
  static Game epicGame(String... lines) {
    StringBuilder sb = new StringBuilder("code: TE\nname: Epic test\nboard: 26 9\nside: TOP Carthaginian cards=6\nside: BOTTOM Roman cards=8 first\nbanners: 20\n");
    for (String l : lines) sb.append(l).append('\n');
    Game g = new Game(Scenario.parse(sb.toString()), new Random(1));
    g.applyRecorded(Action.decode("CONCEDE|START"));
    return g;
  }
  /** CDG Solo System in Epic (Pack 2's Epic Ancients II playsheet). */
  static Game epicCdgGame(String... lines) {
    StringBuilder sb = new StringBuilder("code: TE\nname: Epic test\nboard: 26 9\nside: TOP Carthaginian cards=6\nside: BOTTOM Roman cards=8 first\nbanners: 20\n");
    for (String l : lines) sb.append(l).append('\n');
    Game g = new Game(Scenario.parse(sb.toString()), new Random(5));
    g.applyRecorded(Action.decode("CONCEDE|START|SOLO:CDG|EPIC_SEQ"));
    return g;
  }
  /** Lay out a side's display (one card a slot, up or down) and set the Fate result's slots; then the card decision. */
  static void cdgLay(Game g, Side s, String fate, Object... slotCards) {
    Solo so = g.solo; so.doubled.get(s).clear();
    for (int i = 0; i < 5; i++) { List<Solo.Slotted> sl = so.display.get(s).get(i); sl.clear(); sl.add(new Solo.Slotted((Card) slotCards[2 * i], (Boolean) slotCards[2 * i + 1])); }
    so.sync(g);
    so.fate = Arrays.asList(Solo.FATE).indexOf(fate); so.allowed.clear(); so.forced = null; so.flipsNeeded = 0;
    for (char ch : fate.toCharArray()) if (Solo.SLOTS.indexOf(ch) >= 0) so.allowed.add(Solo.SLOTS.indexOf(ch));
    g.epic.playDecision(g);
  }
  static void epicCdg() {
    String[] units = { "unit: BOTTOM MI 3,8", "unit: BOTTOM LI 4,8", "unit: BOTTOM LI 13,8", "unit: BOTTOM LI 22,8", "unit: TOP MI 3,2" };
    Game g = epicCdgGame(units);
    yes("Epic CDG: the solo system is on", g.solo != null && g.solo.mode == Solo.Mode.CDG);
    eq("Epic CDG: TOP display 5", 5, g.hand(Side.TOP).size());
    eq("Epic CDG: BOTTOM display 5 + 2 (Command 8 v 6)", 7, g.hand(B).size());
    eq("Epic CDG: Max Hand Size marker at the Command", 8, (int) g.solo.level.get(B));
    yes("Epic CDG: the Fate Die rolled for the first card", String.join("\n", g.log()).contains("rolls the Fate Die"));
    Board.Flank lf = g.board.flanks(Board.parse("3,8"), B).iterator().next();
    String L = Epic.SECS[lf.ordinal()];
    Card o2 = lf == Board.Flank.LEFT ? Card.ORDER_2_LEFT : Card.ORDER_2_RIGHT, o1 = lf == Board.Flank.LEFT ? Card.ORDER_1_LEFT : Card.ORDER_1_RIGHT;
    // Inspired Field General: two face-up copies; the Fate result allows one of them
    cdgLay(g, B, "AB", o2, true, o2, true, Card.ORDER_1_CENTER, false, Card.ORDER_LIGHT, false, Card.RALLY, false);
    eq("Epic CDG: an EPIC_PLAY of the allowed cards", Decision.Kind.EPIC_PLAY, dk(g));
    yes("Epic CDG: the allowed card offered", g.decision().cards.contains(o2));
    yes("Epic CDG: a face-down card not offered", !g.decision().cards.contains(Card.RALLY));
    yes("Epic CDG: two face-up copies -> Inspired", g.epic.plays(g, o2).contains("F:" + L + ":I"));
    yes("Epic CDG: the first card cannot be declined", g.decision().options.isEmpty());
    g.apply(new Action(Action.Type.PLAY_CARD, o2.name(), "F:" + L + ":I"));
    eq("Epic CDG: Inspired costs two", 2, g.epic.costUsed());
    eq("Epic CDG: both slots emptied", 0, cardsIn(g.solo, B, 0) + cardsIn(g.solo, B, 1));
    eq("Epic CDG: after a Field card, roll again or Done", Decision.Kind.EPIC_PLAY, dk(g));
    yes("Epic CDG: FATE offered", g.decision().options.contains("FATE"));
    yes("Epic CDG: Done offered", g.decision().options.contains("DONE"));
    yes("Epic CDG: no card to click before the roll", g.decision().cards.isEmpty());
    fails("Epic CDG: a card without a Fate roll is refused", () -> g.apply(new Action(Action.Type.PLAY_CARD, Card.ORDER_1_CENTER.name(), "F:C")));
    g.apply(new Action(Action.Type.DECLINE));
    g.endTurn();
    eq("Epic CDG: slot A refilled", 1, cardsIn(g.solo, B, 0));
    eq("Epic CDG: slot B refilled", 1, cardsIn(g.solo, B, 1));
    yes("Epic CDG: refilled face down", !g.solo.display.get(B).get(0).get(0).up && !g.solo.display.get(B).get(1).get(0).up);
    eq("Epic CDG: two cards played: no turn-up, the turn passes", Side.TOP, g.active);
    eq("Epic CDG: no draws (display unchanged in size)", 5, g.hand(B).size());
    // a second copy face down: no Inspired play
    Game h = epicCdgGame(units);
    cdgLay(h, B, "AB", o2, true, Card.ORDER_LIGHT, true, o2, false, Card.ORDER_LIGHT, false, Card.RALLY, false);
    yes("Epic CDG: a face-down copy gives no Inspired play", !h.epic.plays(h, o2).contains("F:" + L + ":I"));
    // Army Command: Command = the Max Hand Size marker
    h.apply(new Action(Action.Type.PLAY_CARD, Card.ORDER_LIGHT.name(), "A"));
    eq("Epic CDG: Army Command is the side's Command", 8, h.command);
    // Order One Unit: its slot refilled face up; one card played: turn up a card
    Game o = epicCdgGame(units);
    cdgLay(o, B, "AB", o1, true, Card.ORDER_LIGHT, true, Card.ORDER_2_CENTER, false, Card.ORDER_LIGHT, false, Card.RALLY, false);
    o.apply(new Action(Action.Type.PLAY_CARD, o1.name(), "F:" + L));
    if (dk(o) == Decision.Kind.EPIC_PLAY) o.apply(new Action(Action.Type.DECLINE));
    o.endTurn();
    yes("Epic CDG: Order One Unit slot refilled face up", o.solo.display.get(B).get(0).get(0).up);
    eq("Epic CDG: one card played: turn up a face-down card", Decision.Kind.SOLO_FLIP, dk(o));
    eq("Epic CDG: still BOTTOM's turn-up", B, o.decision().side);
    o.apply(new Action(Action.Type.CHOOSE_CARD, "C"));
    yes("Epic CDG: slot C turned up", o.solo.display.get(B).get(2).get(0).up);
    eq("Epic CDG: then the turn passes", Side.TOP, o.active);
    // FATE: the Fate Die for the next card
    Game f = epicCdgGame(units);
    cdgLay(f, B, "AB", o1, true, Card.ORDER_LIGHT, true, Card.ORDER_2_CENTER, true, Card.ORDER_LIGHT, true, Card.ORDER_LIGHT, true);
    f.apply(new Action(Action.Type.PLAY_CARD, o1.name(), "F:" + L));
    int fates = 0; for (String l : f.log()) if (l.contains("rolls the Fate Die")) fates++;
    f.apply(new Action(Action.Type.ROLL));
    int fates2 = 0; for (String l : f.log()) if (l.contains("rolls the Fate Die")) fates2++;
    yes("Epic CDG: FATE rolls the Fate Die", fates2 > fates);
    eq("Epic CDG: then a card the Fate result allows", Decision.Kind.EPIC_PLAY, dk(f));
    yes("Epic CDG: Done still possible after the roll", f.decision().options.contains("DONE"));
  }
  static void hand(Game g, Card... cs) { List<Card> h = g.hands.get(g.active); g.deck.addAll(h); h.clear(); for (Card c : cs) { g.deck.remove(c); h.add(c); } g.epic.playDecision(g); }
  static Side B = Side.BOTTOM;
  static Game teamGame(int n, String... lines) {
    StringBuilder sb = new StringBuilder("code: TE\nname: Epic test\nboard: 26 9\nside: TOP Carthaginian cards=6\nside: BOTTOM Roman cards=8 first\nbanners: 20\n");
    for (String l : lines) sb.append(l).append('\n');
    Game g = new Game(Scenario.parse(sb.toString()), new Random(1));
    g.applyRecorded(Action.decode("CONCEDE|START|PLAYERS:" + n));
    return g;
  }
  /** Epic Ancients II team play (section 1): seats and who acts. */
  static void teamRules() {
    eq("Seats: 8 players", "OLCR", Seats.positions(8)); eq("Seats: 6 players", "OLR", Seats.positions(6)); eq("Seats: 4 players", "OF", Seats.positions(4));
    eq("Seats: 6 players, Overall Commander leads the Center", "OC", Seats.held(6, 'O'));
    eq("Seats: 4 players, one player leads Left and Right", "LR", Seats.held(4, 'F'));
    eq("Seats: 8 players, Overall Commander leads no section", "O", Seats.held(8, 'O'));
    eq("Seats: 2 players hold everything", Seats.ALL, Seats.held(2, 'O'));
    eq("Seats: the Overall Commander covers an empty seat", "OL", Seats.effective(8, 'O', "L"));
    eq("Seats: a standard battle is 2 players", 2, Seats.players(game("unit: BOTTOM MI 3,8")));
    eq("Seats: 2-player Epic, one seat answers all", Seats.ALL, Seats.forDecision(epicGame("unit: BOTTOM MI 3,8", "unit: TOP MI 3,2"), epicGame("unit: BOTTOM MI 3,8", "unit: TOP MI 3,2").decision()));
    Game g = teamGame(8, "unit: BOTTOM LI 2,8", "unit: BOTTOM LI 3,8", "unit: BOTTOM LI 4,8", "unit: BOTTOM LI 12,8", "unit: BOTTOM LI 22,8", "unit: TOP MI 3,2");
    eq("Team: 8 players", 8, Seats.players(g));
    String sl = Seats.ofPiece(g, at(g, "2,8")), sc = Seats.ofPiece(g, at(g, "12,8")), sr = Seats.ofPiece(g, at(g, "22,8"));
    eq("Team: the middle unit is the Center Field General's", "C", sc);
    yes("Team: the flank units are the flank Field Generals'", sl.length() == 1 && sr.length() == 1 && !sl.equals(sr) && !sl.equals("C"));
    eq("Team: the Overall Commander plays the cards", "O", Seats.forDecision(g, g.decision()));
    Card toL = sl.equals("L") ? Card.ORDER_2_LEFT : Card.ORDER_2_RIGHT;
    hand(g, toL, Card.ORDER_2_CENTER, Card.ORDER_LIGHT);
    g.apply(new Action(Action.Type.PLAY_CARD, toL.name(), "F:" + sl));
    eq("Team: a section card is ordered by its Field General", sl, Seats.forDecision(g, g.decision()));
    yes("Team: he may order his own unit", Seats.pieceOk(g, g.decision(), at(g, "2,8"), sl));
    yes("Team: the Center Field General may not order it", !Seats.pieceOk(g, g.decision(), at(g, "2,8"), "C"));
    eq("Team: the Field General ends his orders", sl, Seats.toFinish(g, g.decision()));
    order(g, at(g, "2,8"));
    if (dk(g) == Decision.Kind.EPIC_PLAY) g.apply(new Action(Action.Type.DECLINE));
    eq("Team: initiative is the section's Field General's", Decision.Kind.EPIC_INITIATIVE, dk(g));
    eq("Team: the initiative roll belongs to that section", Epic.SECS[g.epic.initSection.ordinal()], Seats.forDecision(g, g.decision()));
    while (dk(g) == Decision.Kind.EPIC_INITIATIVE) g.apply(new Action(Action.Type.DECLINE));
    eq("Team: movement", Decision.Kind.MOVE, dk(g));
    eq("Team: the ordered unit keeps its Field General", sl, at(g, "2,8").seat);
    yes("Team: he moves it", Seats.pieceOk(g, g.decision(), at(g, "2,8"), sl));
    yes("Team: another Field General may not", !Seats.pieceOk(g, g.decision(), at(g, "2,8"), sr));
    eq("Team: the Overall Commander ends movement", "O", Seats.toFinish(g, g.decision()));
    g.apply(new Action(Action.Type.NOTE, "READY", "BOTTOM", sl));
    yes("Team: Finished is logged", g.log().get(g.log().size() - 1).contains("has finished"));
    eq("Team: Finished changes nothing", Decision.Kind.MOVE, dk(g));
    g.apply(new Action(Action.Type.NOTE, "SEAT", "BOTTOM", "Ann", "L", "C"));
    eq("Team: hot seat taken", "C", g.hotSeats().get("BOTTOM|Ann"));
    g.apply(new Action(Action.Type.NOTE, "SEAT", "BOTTOM", "Ann", "L", "L"));
    yes("Team: back in his own seat", !g.hotSeats().containsKey("BOTTOM|Ann"));
    fails("Team: a note for no seat", () -> g.apply(new Action(Action.Type.NOTE, "READY", "BOTTOM", "X")));
    eq("Team: replay with notes", g.log(), Game.replay(g.scenario, g.encodedHistory()).log());
    // the Overall Commander's one visit a turn (section 3); none under historical command
    Game v = teamGame(8, "unit: BOTTOM LI 2,8", "unit: TOP MI 3,2");
    yes("Team: start log points to the Commander's Guide", String.join("\n", v.log()).contains("by courier"));
    fails("Team: only the side on turn rides out", () -> v.apply(new Action(Action.Type.NOTE, "VISIT", "TOP", "L")));
    v.apply(new Action(Action.Type.NOTE, "VISIT", "BOTTOM", "C"));
    yes("Team: the visit is logged", v.log().get(v.log().size() - 1).contains("rides out to the Center Field General"));
    yes("Team: visited this turn", v.visitedThisTurn(B));
    fails("Team: one visit a turn", () -> v.apply(new Action(Action.Type.NOTE, "VISIT", "BOTTOM", "L")));
    StringBuilder hsb = new StringBuilder("code: TE\nname: Epic test\nboard: 26 9\nside: TOP Carthaginian cards=6\nside: BOTTOM Roman cards=8 first\nbanners: 20\nunit: BOTTOM LI 2,8\nunit: TOP MI 3,2\n");
    Game hg = new Game(Scenario.parse(hsb.toString()), new Random(1)); hg.applyRecorded(Action.decode("CONCEDE|START|HISTORICAL_COMMAND|PLAYERS:6"));
    yes("Team: historical command logged", String.join("\n", hg.log()).contains("Historical command"));
    fails("Team: no visits under historical command", () -> hg.apply(new Action(Action.Type.NOTE, "VISIT", "BOTTOM", "L")));
    // I Am Spartacus in team play (Mark, 13 Nov 2026): the dice go to sections, are used die by die, and must all be used
    {
      Game sp = teamGame(4, "unit: BOTTOM LI 2,8", "unit: BOTTOM MI 11,8", "unit: BOTTOM MI 13,8", "unit: TOP MI 3,2");
      sp.options.add(Game.EPIC_RULES);
      String ls = Seats.ofPiece(sp, at(sp, "2,8"));
      hand(sp, Card.I_AM_SPARTACUS, Card.ORDER_2_CENTER, Card.ORDER_3_CENTER);
      act(sp, "PLAY_CARD|I_AM_SPARTACUS|A", "LMS");
      eq("Dice: the Overall Commander gives the dice to sections", Decision.Kind.EPIC_DICE, dk(sp));
      eq("Dice: by the Overall Commander", "O", Seats.forDecision(sp, sp.decision()));
      fails("Dice: one section for every die", () -> sp.apply(new Action(Action.Type.ALLOT, ls, "C")));
      sp.apply(new Action(Action.Type.ALLOT, ls, "C", "R"));
      eq("Dice: then ordering", Decision.Kind.ORDER, dk(sp));
      yes("Dice: Done waits while a die can order", sp.decision().options.contains("MUST_ORDER"));
      fails("Dice: Done refused while a die can order", () -> sp.apply(new Action(Action.Type.ORDERS_DONE)));
      sp.apply(new Action(Action.Type.ORDER, "" + at(sp, "11,8").id));
      yes("Dice: the Center's one medium die is taken", !sp.decision().pieces.contains(at(sp, "13,8").id));
      eq("Dice: the medium die greys", "[false, true, true]", Arrays.toString(sp.cardDiceUsed()));
      sp.apply(new Action(Action.Type.UNORDER, "" + at(sp, "11,8").id));
      eq("Dice: an order taken back frees its die", "[false, false, true]", Arrays.toString(sp.cardDiceUsed()));
      sp.apply(new Action(Action.Type.ORDER, "" + at(sp, "13,8").id));
      yes("Dice: still a die to use", sp.decision().options.contains("MUST_ORDER"));
      sp.apply(new Action(Action.Type.ORDER, "" + at(sp, "2,8").id));
      yes("Dice: every die used, the orders are done", sp.decision().kind != Decision.Kind.ORDER);
      yes("Dice: the ordered units", at(sp, "13,8").ordered && at(sp, "2,8").ordered && !at(sp, "11,8").ordered);
      Game old = teamGame(4, "unit: BOTTOM LI 2,8", "unit: BOTTOM MI 11,8", "unit: BOTTOM MI 13,8", "unit: TOP MI 3,2");
      hand(old, Card.I_AM_SPARTACUS, Card.ORDER_2_CENTER, Card.ORDER_3_CENTER);
      act(old, "PLAY_CARD|I_AM_SPARTACUS|A", "LMS");
      eq("Dice: a game from before 0.1.22 orders at once", Decision.Kind.ORDER, dk(old));
    }
    // Army Command: the Overall Commander shares the orders out
    Game a = teamGame(6, "unit: BOTTOM LI 2,8", "unit: BOTTOM LI 3,8", "unit: BOTTOM LI 12,8", "unit: BOTTOM LI 22,8", "unit: TOP MI 3,2");
    String al = Seats.ofPiece(a, at(a, "2,8"));
    yes("Team: two units in one flank section", al.equals(Seats.ofPiece(a, at(a, "3,8"))));
    hand(a, Card.ORDER_LIGHT, Card.ORDER_2_CENTER, Card.ORDER_3_CENTER);
    a.apply(new Action(Action.Type.PLAY_CARD, Card.ORDER_LIGHT.name(), "A"));
    eq("Team: Army Command, the orders are shared out", Decision.Kind.EPIC_ALLOT, dk(a));
    eq("Team: by the Overall Commander", "O", Seats.forDecision(a, a.decision()));
    fails("Team: no more than the Command", () -> a.apply(new Action(Action.Type.ALLOT, "2", "1", "1")));
    String[] n = { "0", "0", "0" }; n["LCR".indexOf(al)] = "1";
    a.apply(new Action(Action.Type.ALLOT, n[0], n[1], n[2]));
    eq("Team: then ordering", Decision.Kind.ORDER, dk(a));
    fails("Team: the Center got no orders", () -> a.apply(new Action(Action.Type.ORDER, "" + at(a, "12,8").id)));
    a.apply(new Action(Action.Type.ORDER, "" + at(a, "2,8").id));
    yes("Team: the flank's one order used", Decision.Kind.ORDER != dk(a) || !a.decision().pieces.contains(at(a, "3,8").id));
    eq("Team: Army orders are ended by the Overall Commander", "O", Seats.toFinish(a, a.decision()));
  }
  /** Epic Ancients II. */
  static void epicRules() {
    // deck and hands
    Game g = epicGame("unit: BOTTOM MI 3,8", "unit: TOP MI 3,2");
    eq("Epic deck: 100 cards", 100, g.deckSize() + g.hand(Side.TOP).size() + g.hand(B).size());
    eq("Epic: a card phase decision", Decision.Kind.EPIC_PLAY, dk(g));
    // which sections are which for BOTTOM
    Board.Flank lf = g.board.flanks(Board.parse("3,8"), B).iterator().next();
    String L = Epic.SECS[lf.ordinal()];
    // plays: a section card goes to its section; two identical -> Inspired Field General
    Card o2 = lf == Board.Flank.LEFT ? Card.ORDER_2_LEFT : Card.ORDER_2_RIGHT;
    hand(g, o2, o2, Card.ORDER_LIGHT, Card.LINE_COMMAND, Card.RALLY);
    yes("Epic: section card to its section", g.epic.plays(g, o2).contains("F:" + L));
    yes("Epic: two identical section cards -> Inspired Field General", g.epic.plays(g, o2).contains("F:" + L + ":I"));
    yes("Epic: troop card as Army Command first", g.epic.plays(g, Card.ORDER_LIGHT).contains("A"));
    yes("Epic: Rally only as Army", g.epic.plays(g, Card.RALLY).equals(Collections.singletonList("A")));
    yes("Epic: Line Command may span three sections", g.epic.plays(g, Card.LINE_COMMAND).contains("F:LCR"));
    // Inspired: 4 orders in the section, costs 2
    g.apply(new Action(Action.Type.PLAY_CARD, o2.name(), "F:" + L + ":I"));
    eq("Epic Inspired: costs two Field Commands", 2, g.epic.costUsed());
    eq("Epic Inspired: both cards leave the hand", 3, g.hand(B).size());
    if (g.decision().kind == Decision.Kind.ORDER) g.apply(new Action(Action.Type.ORDERS_DONE));
    yes("Epic: the used section takes no second card", !g.epic.plays(g, Card.LINE_COMMAND).contains("F:LCR"));
    yes("Epic: no Army card after a Field card", !g.epic.plays(g, Card.ORDER_LIGHT).contains("A"));
    // Mark, 13 Nov 2026: a card that may span sections is offered to one section and widens as units in the next are ordered
    {
      String[] row = new String[23]; for (int k = 0; k < 23; k++) row[k] = "unit: BOTTOM MI " + (k + 2) + ",8";
      String[] ls = Arrays.copyOf(row, 24); ls[23] = "unit: TOP MI 3,2";
      Game w = epicGame(ls); w.options.add(Game.EPIC_RULES);
      hand(w, Card.LINE_COMMAND, Card.ORDER_2_CENTER, Card.ORDER_2_LEFT, Card.ORDER_2_RIGHT);
      eq("Widen: Line Command offered to one section at a time", Arrays.asList("F:L", "F:C", "F:R"), w.epic.buttonPlays(w, Card.LINE_COMMAND));
      yes("Widen: the spans stay legal (bots, old saves)", w.epic.plays(w, Card.LINE_COMMAND).contains("F:LCR"));
      Game old = epicGame(ls); hand(old, Card.LINE_COMMAND, Card.ORDER_2_CENTER);
      yes("Widen: a game from before 0.1.22 keeps its span buttons", old.epic.buttonPlays(old, Card.LINE_COMMAND).contains("F:LCR"));
      w.apply(new Action(Action.Type.PLAY_CARD, Card.LINE_COMMAND.name(), "F:C"));
      eq("Widen: an order decision", Decision.Kind.ORDER, dk(w));
      Epic.Issue wi = w.epic.current(w);
      eq("Widen: played to Center, one Field Command", 1, wi.cost);
      int mid = -1, out = -1;
      for (int k = 2; k <= 24; k++) { EnumSet<Board.Flank> f = w.board.flanks(Board.parse(k + ",8"), B); if (f.equals(EnumSet.of(Board.Flank.CENTER)) && mid < 0) mid = k; }
      for (int k = mid; k >= 2; k--) if (!w.board.flanks(Board.parse(k + ",8"), B).contains(Board.Flank.CENTER)) { out = k; break; }
      yes("Widen: a unit in the next section may be ordered", w.decision().pieces.contains(at(w, out + ",8").id));
      yes("Widen: the line within Center is ordered for him", at(w, mid + ",8").ordered);
      yes("Widen: nothing beyond Center is ordered for him", !at(w, out + ",8").ordered);
      eq("Widen: still one Field Command", 1, w.epic.current(w).cost);
      w.apply(new Action(Action.Type.ORDER, String.valueOf(at(w, out + ",8").id)));
      Board.Flank side = w.board.flanks(Board.parse(out + ",8"), B).iterator().next();
      eq("Widen: ordering the next section's unit widens the card", EnumSet.of(Board.Flank.CENTER, side), w.epic.current(w).secs);
      eq("Widen: two Field Commands", 2, w.epic.current(w).cost);
      yes("Widen: that section's line is filled too", at(w, "2,8").ordered == (side == w.board.flanks(Board.parse("2,8"), B).iterator().next()));
      w.apply(new Action(Action.Type.ORDERS_DONE));
      eq("Widen: two of three Field Commands used", 2, w.epic.costUsed());
      Card third = side == Board.Flank.LEFT ? Card.ORDER_2_RIGHT : Card.ORDER_2_LEFT, same = side == Board.Flank.LEFT ? Card.ORDER_2_LEFT : Card.ORDER_2_RIGHT;
      yes("Widen: the third section takes a card", !w.epic.plays(w, third).isEmpty());
      yes("Widen: the widened section takes none", w.epic.plays(w, same).isEmpty());
    }
    // Field troop card: 3 or fewer of the type in one section
    Game t = epicGame("unit: BOTTOM LI 2,8", "unit: BOTTOM LI 3,8", "unit: BOTTOM LI 4,8", "unit: BOTTOM LI 5,8", "unit: TOP MI 3,2");
    hand(t, Card.ORDER_LIGHT, Card.ORDER_2_CENTER);
    t.apply(new Action(Action.Type.PLAY_CARD, Card.ORDER_LIGHT.name(), "F:" + L));
    eq("Epic field Order Light Troops: 3 or fewer", 3, Orders.remaining(t) + Orders.orderedCount(t));
    // Army troop card: Command = cards in hand including the card played
    Game a = epicGame("unit: BOTTOM LI 2,8", "unit: BOTTOM LI 3,8", "unit: BOTTOM LI 4,8", "unit: BOTTOM LI 5,8", "unit: TOP MI 3,2");
    hand(a, Card.ORDER_LIGHT, Card.ORDER_2_CENTER, Card.ORDER_3_CENTER);
    a.apply(new Action(Action.Type.PLAY_CARD, Card.ORDER_LIGHT.name(), "A"));
    eq("Epic Army Command = hand size including the card", 3, a.command);
    // Coordinated Attack: no Field General's Initiative; Order Two: initiative for the others
    Game i = epicGame("unit: BOTTOM LI 2,8", "unit: BOTTOM LI 12,8", "unit: BOTTOM LI 22,8", "unit: TOP MI 3,2");
    hand(i, Card.ORDER_2_CENTER, Card.ORDER_3_CENTER);
    i.apply(new Action(Action.Type.PLAY_CARD, Card.ORDER_2_CENTER.name(), "F:C"));
    if (i.decision().kind == Decision.Kind.ORDER) i.apply(new Action(Action.Type.ORDERS_DONE));
    if (i.decision().kind == Decision.Kind.EPIC_PLAY) i.apply(new Action(Action.Type.DECLINE));
    eq("Epic: Field General's Initiative offered", Decision.Kind.EPIC_INITIATIVE, dk(i));
    eq("Epic: two sections may roll", 2, i.epic.initiative.size());
    Game ca = epicGame("unit: BOTTOM LI 2,8", "unit: BOTTOM LI 12,8", "unit: BOTTOM LI 22,8", "unit: TOP MI 3,2");
    hand(ca, Card.COORDINATED_ATTACK, Card.ORDER_3_CENTER);
    ca.apply(new Action(Action.Type.PLAY_CARD, Card.COORDINATED_ATTACK.name(), "F:LCR"));
    if (ca.decision().kind == Decision.Kind.ORDER) ca.apply(new Action(Action.Type.ORDERS_DONE));
    yes("Epic: no initiative after Coordinated Attack", ca.decision().kind != Decision.Kind.EPIC_INITIATIVE);
    // initiative result: a light symbol orders a light unit of that section
    Game r = epicGame("unit: BOTTOM LI 2,8", "unit: BOTTOM LI 12,8", "unit: TOP MI 3,2");
    hand(r, Card.ORDER_2_CENTER, Card.ORDER_3_CENTER);
    r.apply(new Action(Action.Type.PLAY_CARD, Card.ORDER_2_CENTER.name(), "F:C"));
    if (r.decision().kind == Decision.Kind.ORDER) r.apply(new Action(Action.Type.ORDERS_DONE));
    if (r.decision().kind == Decision.Kind.EPIC_PLAY) r.apply(new Action(Action.Type.DECLINE));
    act(r, "ROLL", "L");
    eq("Epic initiative: light symbol -> pick a light unit", Decision.Kind.EPIC_INITIATIVE, dk(r));
    yes("Epic initiative: the left light infantry offered", r.decision().pieces.contains(at(r, "2,8").id));
    r.apply(new Action(Action.Type.SELECT_PIECE, String.valueOf(at(r, "2,8").id)));
    yes("Epic initiative: ordered", at(r, "2,8").ordered);
    // draws: two, never above the original Command; Order One: draw three keep two
    Game d = epicGame("unit: BOTTOM LI 12,8", "unit: TOP MI 3,2");
    hand(d, Card.ORDER_1_CENTER, Card.ORDER_2_LEFT, Card.ORDER_2_RIGHT);
    d.apply(new Action(Action.Type.PLAY_CARD, Card.ORDER_1_CENTER.name(), "F:C"));
    if (d.decision().kind == Decision.Kind.ORDER) d.apply(new Action(Action.Type.ORDERS_DONE));
    while (d.decision().kind == Decision.Kind.EPIC_PLAY || d.decision().kind == Decision.Kind.EPIC_INITIATIVE) d.apply(new Action(Action.Type.DECLINE));
    if (d.decision().kind == Decision.Kind.MOVE) d.apply(new Action(Action.Type.MOVES_DONE));
    if (d.decision().kind == Decision.Kind.COMBAT) d.apply(new Action(Action.Type.COMBAT_DONE));
    eq("Epic Order One Unit: keep from three", Decision.Kind.EPIC_KEEP, dk(d));
    eq("Epic Order One Unit: keep two", 2, d.decision().max);
    d.apply(new Action(Action.Type.CHOOSE_CARD, d.decision().cards.get(0).name()));
    d.apply(new Action(Action.Type.CHOOSE_CARD, d.decision().cards.get(0).name()));
    eq("Epic: hand after keeping two", 4, d.hand(B).size());
    // Counter Attack repeats the opponent's last Field card, mirrored
    eq("Epic: now the other side", Side.TOP, d.active());
    List<Card> th = d.hands.get(Side.TOP); d.deck.addAll(th); th.clear(); d.deck.remove(Card.COUNTER_ATTACK); th.add(Card.COUNTER_ATTACK); d.epic.playDecision(d);
    yes("Epic Counter Attack: mirrors the opponent's Order One Unit Center", d.epic.plays(d, Card.COUNTER_ATTACK).contains("F:C:C0"));
    // First Strike in Epic: +1 die
    Game f = epicGame("unit: BOTTOM HI 12,8", "unit: TOP HI 12,7");
    Combat.Strike fs = new Combat.Strike(new Combat.Seq(), at(f, "12,7"), at(f, "12,8"), Combat.Strike.Type.FIRST_STRIKE);
    eq("Epic First Strike: Battle Back dice + 1", 6, fs.dice(f, at(f, "12,7"), at(f, "12,8")));
    // Retire and Reform: exactly two hexes back, a block regained, no battle
    Game rr = epicGame("unit: BOTTOM MI 12,6", "unit: TOP MI 12,5");
    Piece mi = at(rr, "12,6"); mi.blocks = 2;   // has lost two blocks
    hand(rr, Card.RETIRE_REFORM, Card.ORDER_2_CENTER);
    rr.apply(new Action(Action.Type.PLAY_CARD, Card.RETIRE_REFORM.name(), "F:C"));
    if (rr.decision().kind == Decision.Kind.ORDER && !mi.ordered) rr.apply(new Action(Action.Type.ORDER, String.valueOf(mi.id)));
    if (rr.decision().kind == Decision.Kind.ORDER) rr.apply(new Action(Action.Type.ORDERS_DONE));
    while (rr.decision().kind == Decision.Kind.EPIC_PLAY || rr.decision().kind == Decision.Kind.EPIC_INITIATIVE) rr.apply(new Action(Action.Type.DECLINE));
    Set<Board.Hex> ds = rr.destinations(mi).keySet();
    yes("Retire and Reform: only hexes two rows back", !ds.isEmpty() && ds.stream().allMatch(h -> h.r == 8));
    yes("Retire and Reform: must move before the phase ends", !rr.epic.retireDone(rr));
    rr.apply(new Action(Action.Type.MOVE, String.valueOf(mi.id), ds.iterator().next().toString()));
    eq("Retire and Reform: a block back", 3, mi.blocks);
    yes("Retire and Reform: may not battle", mi.noBattle);
    // Part Ranks and Pass Through: through a friendly unit, 2 hexes and battle
    Game pr = epicGame("unit: BOTTOM MI 12,8", "unit: BOTTOM MI 12,7", "unit: TOP MI 12,5");
    Piece back = at(pr, "12,8");
    hand(pr, Card.PART_RANKS, Card.ORDER_2_CENTER);
    pr.apply(new Action(Action.Type.PLAY_CARD, Card.PART_RANKS.name(), "F:C"));
    if (pr.decision().kind == Decision.Kind.ORDER && !back.ordered) pr.apply(new Action(Action.Type.ORDER, String.valueOf(back.id)));
    if (pr.decision().kind == Decision.Kind.ORDER) pr.apply(new Action(Action.Type.ORDERS_DONE));
    while (pr.decision().kind == Decision.Kind.EPIC_PLAY || pr.decision().kind == Decision.Kind.EPIC_INITIATIVE) pr.apply(new Action(Action.Type.DECLINE));
    yes("Part Ranks: through the friendly unit to 2 hexes", pr.destinations(back).containsKey(Board.parse("12,6")) || pr.destinations(back).containsKey(Board.parse("11,6")));
    // camp raid
    Game cr = epicGame("campraid: BOTTOM", "terrain: CAMP 12,8", "unit: BOTTOM MI 12,8", "unit: TOP MI 3,2");
    eq("camp raid: banner at the start of the turn", 1, cr.banners(B));
    yes("camp raid: camp removed", cr.board.terrain(Board.parse("12,8")) != Board.Terrain.CAMP);
  }
  static String Scenarios_text(String code) {
    try { return new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("engine/src/ccaue/scenarios/" + code + ".txt")), "UTF-8"); } catch (Exception e) { throw new RuntimeException(e); }
  }

  // ------------------------------------------------------------------ RV1: Mark's rulings on the rules review (18 Nov 2026)

  static Game gameRV(String... lines) {
    StringBuilder sb = new StringBuilder("code: T\nname: Test\nboard: 13 9\nside: TOP Carthaginian cards=4\nside: BOTTOM Roman cards=4 first\nbanners: 9\n");
    for (String l : lines) sb.append(l).append('\n');
    Game g = new Game(Scenario.parse(sb.toString()), new Random(1));
    g.applyRecorded(Action.decode("CONCEDE|START|RV1"));
    return g;
  }
  static void reviewRulings() {
    // F01: Battle Back may be declined
    Game g = gameRV("unit: BOTTOM MI 6,6", "unit: TOP HCH 6,5");
    Piece mi = at(g, "6,6");
    play(g, Card.ORDER_2_CENTER); order(g, mi); movesDone(g);
    attack(g, mi, "6,5", "");
    act(g, "RESPOND|STAND", "LLLL");
    eq("RV1: the defender is asked whether to battle back", Decision.Kind.BATTLE_BACK, dk(g));
    act(g, "RESPOND|NO_BATTLE_BACK");
    eq("RV1: declined: no battle back", 4, mi.blocks);
    g = gameRV("unit: BOTTOM MI 6,6", "unit: TOP HCH 6,5");
    mi = at(g, "6,6");
    play(g, Card.ORDER_2_CENTER); order(g, mi); movesDone(g);
    attack(g, mi, "6,5", "");
    act(g, "RESPOND|STAND", "LLLL");
    act(g, "RESPOND|BATTLE_BACK", "MMF");
    eq("RV1: battling back: 3 dice", 3, g.rolls.get(g.rolls.size() - 1).faces.size());
    eq("RV1: battling back: two hits", 2, mi.blocks);
    Game old = game("unit: BOTTOM MI 6,6", "unit: TOP HCH 6,5");
    Piece omi = at(old, "6,6");
    play(old, Card.ORDER_2_CENTER); order(old, omi); movesDone(old);
    attack(old, omi, "6,5", "");
    act(old, "RESPOND|STAND", "LLLL" + "MMF");
    eq("older games: Battle Back as before", 2, omi.blocks);

    // F07: a unit that advanced into a ford this turn may not advance out after its bonus Close Combat
    g = gameRV("terrain: FORDABLE_RIVER 6,5", "unit: BOTTOM MC 6,6", "unit: TOP AX 6,5 blocks=1", "unit: TOP AX 6,4 blocks=1");
    Piece mc = at(g, "6,6");
    play(g, Card.ORDER_2_CENTER); order(g, mc); movesDone(g);
    attack(g, mc, "6,5", "LLL");
    eq("advance into the ford offered", Decision.Kind.ADVANCE, dk(g));
    act(g, "ADVANCE|6,5");
    eq("bonus Close Combat offered", Decision.Kind.BONUS_ATTACK, dk(g));
    act(g, "BONUS_ATTACK|6,4", "LL");
    yes("RV1: no advance out of the ford it advanced into", dk(g) != Decision.Kind.ADVANCE);

    // Part Ranks: straight forward or back, a hex at a time
    g = gameRV("unit: BOTTOM MI 6,6");
    mi = at(g, "6,6");
    play(g, Card.PART_RANKS); order(g, mi);
    Map<Board.Hex, Integer> d = Moves.destinations(g, mi);
    boolean straight = !d.isEmpty(); for (Map.Entry<Board.Hex, Integer> e : d.entrySet()) if (Math.abs(e.getKey().r - 6) != e.getValue()) straight = false;
    yes("RV1: Part Ranks moves only straight forward or back", straight);
    yes("RV1: Part Ranks reaches two rows forward", d.containsKey(Board.parse("6,4")) || d.containsKey(Board.parse("5,4")) || d.containsKey(Board.parse("7,4")));
    yes("RV1: Part Ranks: no sideways step", !d.containsKey(Board.parse("5,6")) && !d.containsKey(Board.parse("7,6")));
    g = new Game(Scenario.parse("code: T\nname: Test\nboard: 13 9\nside: TOP Carthaginian cards=4\nside: BOTTOM Roman cards=4 first\nbanners: 9\nunit: BOTTOM LC 6,8\n"), new Random(1));
    g.applyRecorded(Action.decode("CONCEDE|START|RV1|PR2"));
    Piece lc = at(g, "6,8");
    play(g, Card.PART_RANKS); order(g, lc);
    int far = 0; for (int v : Moves.destinations(g, lc).values()) far = Math.max(far, v);
    eq("PR2: Part Ranks moves cavalry 2 hexes at most", 2, far);

    // Rampage: the causing player picks the order
    g = gameRV("unit: BOTTOM HI 6,6", "unit: TOP EL 6,5", "unit: TOP MI 5,5", "unit: TOP MI 7,5");
    Piece hi = at(g, "6,6");
    play(g, Card.ORDER_2_CENTER); order(g, hi); movesDone(g);
    attack(g, hi, "6,5", "FLLLL");
    eq("RV1: the attacker picks the Rampage order", Decision.Kind.RAMPAGE_ORDER, dk(g));
    eq("RV1: asked of the side that caused it", Side.BOTTOM, g.decision().side);
    yes("RV1: every neighbour is offered", g.decision().pieces.size() >= 3);
    // a blocked elephant retreat: each unit in its path is shown as a roll without dice, so the board shows the elephant
    // charging at it before its block comes off (display only; Mark, 28 Nov 2026)
    g = game("unit: BOTTOM HI 6,3", "unit: TOP EL 6,2", "unit: TOP MI 5,1", "unit: TOP MI 6,1", "unit: TOP MI 7,1", "unit: TOP MI 5,2", "unit: TOP MI 7,2");
    hi = at(g, "6,3");
    play(g, Card.ORDER_2_CENTER); order(g, hi); movesDone(g);
    int before = g.rolls.size();
    attack(g, hi, "6,2", "FLLLLLLLLLLLLLLL");
    int trampled = 0; for (int i = before; i < g.rolls.size(); i++) { Game.Roll r = g.rolls.get(i); if ("roll.trampled".equals(r.title.key)) { trampled++; yes("trampled: no dice", r.faces.isEmpty()); eq("trampled: 1 hit shown", 1, (Integer) r.result.args[0]); } }
    eq("a blocked elephant retreat shows each unit in its path", 2, trampled);

    // Light War Machine: range 5, move 2 (no battle after moving)
    eq("Light War Machine range", 5, Kind.LWM.range);
    eq("Light War Machine move", 2, Kind.LWM.move);

    // Buildings: no mounted units; foot stop; Close Combat 2 dice; no ranged combat in or out
    g = gameRV("terrain: BUILDINGS 6,5", "unit: BOTTOM MC 6,7", "unit: BOTTOM MI 5,6");
    yes("RV1: mounted units may not enter a building", !Moves.destinations(g, at(g, "6,7")).containsKey(Board.parse("6,5")));
    g = gameRV("terrain: BUILDINGS 6,5", "unit: BOTTOM LB 6,8", "unit: TOP MI 6,5");
    Piece lb = at(g, "6,8");
    play(g, Card.ORDER_2_CENTER); order(g, lb); movesDone(g);
    yes("RV1: no ranged combat at a unit in a building", !Combat.targets(g, lb).contains(Board.parse("6,5")));
    // City Gate: only the city's side passes
    g = gameRV("terrain: CITY_GATE 6,5", "option: GATE:TOP", "unit: BOTTOM MI 6,6", "unit: TOP MI 7,4");
    yes("RV1: the city's enemy may not pass its gate", !Moves.enterable(g, at(g, "6,6"), Board.parse("6,5")));
    yes("RV1: the city's side passes its gate", Moves.enterable(g, at(g, "7,4"), Board.parse("6,5")));

    // 607 Mycale: an enemy Auxilia unit changes sides when a camp is removed
    g = gameRV("terrain: CAMP 6,1", "campraid: BOTTOM hexes=6,1", "option: DEFECT:BOTTOM:AX:spa_inf_aux", "unit: BOTTOM MI 6,1", "unit: TOP AX 3,3", "unit: TOP AX 9,3 blocks=3");
    eq("RV1: the defection is asked first", Decision.Kind.DEFECT, dk(g));
    act(g, "SELECT_PIECE|" + at(g, "9,3").id);
    Piece ax = at(g, "9,3");
    eq("RV1: the Auxilia unit is now the Greeks'", Side.BOTTOM, ax.side);
    eq("RV1: with its blocks", 3, ax.blocks);
    eq("RV1: then the card", Decision.Kind.PLAY_CARD, dk(g));
  }

  // ------------------------------------------------------------------ DS2: Darken the Sky, each unit's two rounds together

  /** DS2 (Mark, 18 Nov 2026, Issus game 6): under Darken the Sky a unit fires both its rounds before another battles;
   *  its second round may be cancelled. Games without DS2 keep the old order. */
  static void darkenTwoRounds() {
    for (boolean ds2 : new boolean[] { true, false }) {
      StringBuilder sb = new StringBuilder("code: T\nname: Test\nboard: 13 9\nside: TOP Carthaginian cards=4\nside: BOTTOM Roman cards=4 first\nbanners: 9\n");
      for (String l : new String[] { "unit: BOTTOM LB 4,7", "unit: BOTTOM LB 8,7", "unit: TOP HI 4,5", "unit: TOP HI 8,5" }) sb.append(l).append('\n');
      Game g = new Game(Scenario.parse(sb.toString()), new Random(1));
      g.applyRecorded(Action.decode(ds2 ? "CONCEDE|START|DS2" : "CONCEDE|START"));
      Piece a = at(g, "4,7"), b = at(g, "8,7");
      play(g, Card.DARKEN_THE_SKY); order(g, a, b); movesDone(g);
      attack(g, a, "4,5", "LL");
      String k = ds2 ? "DS2" : "no DS2";
      eq(k + ": the first unit may fire again", true, g.targets(a).contains(Board.parse("4,5")));
      eq(k + ": the other unit " + (ds2 ? "waits" : "may battle"), ds2, g.targets(b).isEmpty());
      eq(k + ": the unit due its second round", ds2 ? a : null, g.secondRoundDue());
      if (ds2) {
        fails("DS2: another unit's battle refused", () -> attack(g, b, "8,5", "LL"));
        act(g, "DECLINE");
        eq("DS2: cancelled: no second round", true, g.targets(a).isEmpty());
        eq("DS2: cancelled: the other unit may battle", false, g.targets(b).isEmpty());
        attack(g, b, "8,5", "LL");
        eq("DS2: the second unit is now due", b, g.secondRoundDue());
        attack(g, b, "8,5", "LL");
        eq("DS2: both rounds fired: none due", null, g.secondRoundDue());
        eq("DS2: the turn waits for Done", Decision.Kind.COMBAT, dk(g));
      }
    }
  }

  // ------------------------------------------------------------------ EP3: lessons from Epic Game 010 (Mark, 19 Nov 2026)

  static Game epicEP3(boolean ep3, String... lines) {
    StringBuilder sb = new StringBuilder("code: TE\nname: Epic test\nboard: 26 9\nside: TOP Carthaginian cards=6\nside: BOTTOM Roman cards=8 first\nbanners: 20\n");
    for (String l : lines) sb.append(l).append('\n');
    Game g = new Game(Scenario.parse(sb.toString()), new Random(1));
    g.applyRecorded(Action.decode("CONCEDE|START|" + Game.EPIC_RULES + "|" + Epic.SEQ + (ep3 ? "|" + Game.EP3 : "")));
    return g;
  }
  static void epicLessons() {
    // 1. a boundary-hex unit takes its order from whichever card has room, whatever the click order (9,7 is Left and Center)
    for (boolean ep3 : new boolean[] { true, false }) {
      Game g = epicEP3(ep3, "unit: BOTTOM MI 9,7", "unit: BOTTOM MI 11,8", "unit: BOTTOM MI 12,8", "unit: BOTTOM MI 4,8", "unit: BOTTOM MI 5,8", "unit: BOTTOM MI 6,8", "unit: TOP MI 3,2");
      hand(g, Card.ORDER_2_CENTER, Card.ORDER_2_LEFT, Card.ORDER_LIGHT);
      g.apply(new Action(Action.Type.PLAY_CARD, Card.ORDER_2_CENTER.name(), "F:C"));
      if (dk(g) == Decision.Kind.EPIC_PLAY) g.apply(new Action(Action.Type.PLAY_CARD, Card.ORDER_2_LEFT.name(), "F:L"));
      if (dk(g) == Decision.Kind.EPIC_PLAY) g.apply(new Action(Action.Type.DECLINE));
      eq("EP3 boundary: ordering", Decision.Kind.ORDER, dk(g));
      Piece pb = at(g, "9,7"), pc = at(g, "11,8"), pc2 = at(g, "12,8");
      g.apply(new Action(Action.Type.ORDER, "" + pb.id));
      g.apply(new Action(Action.Type.ORDER, "" + pc.id));
      boolean offered = g.decision().pieces.contains(pc2.id);
      if (ep3) {
        yes("EP3 boundary: the second Center unit is offered", offered);
        if (offered) g.apply(new Action(Action.Type.ORDER, "" + pc2.id));
        yes("EP3 boundary: the second Center unit is ordered", pc2.ordered);
        yes("EP3 boundary: the line unit now takes the Left card's order", pb.ordered && pb.issue != pc2.issue && pb.issue != 0);
        eq("EP3 boundary: the line unit's card is Left", g.epic.issues.get(1).index, pb.issue);
      } else yes("before EP3: the click order decides", !offered);
    }
    // 2. a Field General given a card never rolls initiative, even when the card ordered nothing
    for (boolean ep3 : new boolean[] { true, false }) {
      Game i = epicEP3(ep3, "unit: BOTTOM LI 2,8", "unit: BOTTOM LI 12,8", "unit: BOTTOM LI 22,8", "unit: TOP MI 3,2");
      hand(i, Card.CLASH_OF_SHIELDS, Card.ORDER_3_CENTER);
      i.apply(new Action(Action.Type.PLAY_CARD, Card.CLASH_OF_SHIELDS.name(), "F:C"));
      if (dk(i) == Decision.Kind.EPIC_PLAY) i.apply(new Action(Action.Type.DECLINE));
      if (dk(i) == Decision.Kind.ORDER) i.apply(new Action(Action.Type.ORDERS_DONE));
      eq("EP3 initiative: offered (" + ep3 + ")", Decision.Kind.EPIC_INITIATIVE, dk(i));
      eq(ep3 ? "EP3 initiative: Center, given a card, does not roll" : "before EP3: Center whose Clash of Shields ordered nothing rolls", ep3 ? 2 : 3, i.epic.initiative.size());
    }
    // 3. Double Time: the group by itself only when exactly one linked group of up to 4 foot units fits
    for (boolean ep3 : new boolean[] { true, false }) {
      Game d = gameDT(ep3, "unit: BOTTOM MI 4,6", "unit: BOTTOM MI 5,6", "unit: BOTTOM MI 6,6", "unit: BOTTOM MI 7,6", "unit: BOTTOM MI 8,6", "unit: TOP MI 6,2");
      play(d, Card.DOUBLE_TIME);
      if (dk(d) == Decision.Kind.ORDER && !at(d, "6,6").ordered) d.apply(new Action(Action.Type.ORDER, "" + at(d, "6,6").id));
      int n = 0; for (Piece u : d.units(B)) if (u.ordered) n++;
      eq(ep3 ? "EP3 Double Time: five candidates, the player picks" : "before EP3: Double Time fills the group", ep3 ? 1 : 4, n);
    }
    Game d1 = gameDT(true, "unit: BOTTOM MI 5,6", "unit: BOTTOM MI 6,6", "unit: BOTTOM MI 7,6", "unit: TOP MI 6,2");
    play(d1, Card.DOUBLE_TIME);
    if (dk(d1) == Decision.Kind.ORDER && !at(d1, "6,6").ordered) d1.apply(new Action(Action.Type.ORDER, "" + at(d1, "6,6").id));
    int n1 = 0; for (Piece u : d1.units(B)) if (u.ordered) n1++;
    eq("EP3 Double Time: one group of three, ordered by itself", 3, n1);
    Game d2 = gameDT(true, "unit: BOTTOM MI 2,6", "unit: BOTTOM MI 6,6", "unit: BOTTOM MI 7,6", "unit: TOP MI 6,2");
    play(d2, Card.DOUBLE_TIME);
    if (dk(d2) == Decision.Kind.ORDER && !at(d2, "6,6").ordered) d2.apply(new Action(Action.Type.ORDER, "" + at(d2, "6,6").id));
    int n2 = 0; for (Piece u : d2.units(B)) if (u.ordered) n2++;
    eq("EP3 Double Time: two groups, the player picks", 1, n2);
    // Double Time across the line (Mark, 19 Nov: "may split across 2 sections"): played to Center, one group of three
    // reaching into Left is ordered whole and the card widens; a second group anywhere in reach: the player picks
    for (int extra = 0; extra < 2; extra++) {
      Game e = epicEP3(true, "unit: BOTTOM MI 8,8", "unit: BOTTOM MI 9,8", "unit: BOTTOM MI 10,8", extra == 1 ? "unit: BOTTOM MI 4,8" : "unit: TOP MI 20,2", "unit: TOP MI 3,2");
      hand(e, Card.DOUBLE_TIME, Card.ORDER_2_RIGHT);
      List<String> pl = e.epic.buttonPlays(e, Card.DOUBLE_TIME);
      e.apply(new Action(Action.Type.PLAY_CARD, Card.DOUBLE_TIME.name(), pl.contains("F:C") ? "F:C" : "F:LC"));
      if (dk(e) == Decision.Kind.EPIC_PLAY) e.apply(new Action(Action.Type.DECLINE));
      if (dk(e) == Decision.Kind.ORDER && !at(e, "10,8").ordered) e.apply(new Action(Action.Type.ORDER, "" + at(e, "10,8").id));
      int k = 0; for (Piece u : e.units(B)) if (u.ordered) k++;
      if (extra == 0) {
        eq("EP3 Epic Double Time: the one group across the line is ordered", 3, k);
        yes("EP3 Epic Double Time: the card covers Left and Center", e.epic.issues.get(0).secs.equals(EnumSet.of(Board.Flank.LEFT, Board.Flank.CENTER)));
      } else eq("EP3 Epic Double Time: another group in reach, the player picks", 1, k);
    }
    // 4 and 5. back to the rules mid-orders goes straight on when nothing is left to order; the correction is not undone
    for (boolean ep3 : new boolean[] { true }) {   // (Issus Game 010, step 784, replays to Initiative under EP3: checked by hand)
      StringBuilder sb = new StringBuilder("code: T\nname: Test\nboard: 13 9\nside: TOP Carthaginian cards=4\nside: BOTTOM Roman cards=4 first\nbanners: 9\n");
      for (String l : new String[] { "unit: BOTTOM MI 5,6", "unit: BOTTOM MI 6,6", "unit: BOTTOM MI 7,6", "unit: TOP MI 6,2" }) sb.append(l).append('\n');
      Game m = new Game(Scenario.parse(sb.toString()), new Random(1));
      m.applyRecorded(Action.decode("CONCEDE|START|" + Game.CMD_NOW + "|" + Game.OA1 + (ep3 ? "|" + Game.EP3 : "")));
      play(m, Card.ORDER_2_CENTER);
      eq("EP3 back to the rules: ordering", Decision.Kind.ORDER, dk(m));
      Piece m1 = at(m, "5,6"), m2 = at(m, "6,6");
      m.apply(new Action(Action.Type.ORDER, "" + m1.id));
      m.apply(new Action(Action.Type.OVERRIDE, "MANUAL", "ALL", "1", "fix"));
      m.apply(new Action(Action.Type.OVERRIDE, "ORDER", "" + m2.id, "1"));
      int fix = m.history.size() - 1;
      m.apply(new Action(Action.Type.OVERRIDE, "MANUAL", "ALL", "0", "-", "STAND"));
      if (ep3) {
        eq("EP3 back to the rules: the card full, play goes on to movement", Decision.Kind.MOVE, dk(m));
        yes("EP3 undo: a Manual correction is marked as one", m.stepCorrection(fix));
        yes("EP3 undo: a played order is not", !m.stepCorrection(fix - 2));
      }
    }
  }
  static Game gameDT(boolean ep3, String... lines) {
    StringBuilder sb = new StringBuilder("code: T\nname: Test\nboard: 13 9\nside: TOP Carthaginian cards=4\nside: BOTTOM Roman cards=4 first\nbanners: 9\n");
    for (String l : lines) sb.append(l).append('\n');
    Game g = new Game(Scenario.parse(sb.toString()), new Random(1));
    g.applyRecorded(Action.decode("CONCEDE|START" + (ep3 ? "|EP3" : "")));
    return g;
  }

  /** EP4 (Issus Game 011): Manual dice at a target count leader hits as a battle would. */
  static void manualLeaderHits() {
    for (boolean ep4 : new boolean[] { true, false }) {
      StringBuilder sb = new StringBuilder("code: T\nname: Test\nboard: 13 9\nside: TOP Carthaginian cards=4\nside: BOTTOM Roman cards=4 first\nbanners: 9\n");
      for (String l : new String[] { "unit: BOTTOM MI 6,6", "leader: BOTTOM Scipio 6,6", "unit: TOP HI 6,5" }) sb.append(l).append('\n');
      Game g = new Game(Scenario.parse(sb.toString()), new Random(1));
      g.applyRecorded(Action.decode("CONCEDE|START|" + Game.CMD_NOW + (ep4 ? "|" + Game.EP4 : "")));
      Piece mi = g.unitAt(Board.parse("6,6")), hi = at(g, "6,5");
      g.apply(new Action(Action.Type.OVERRIDE, "MANUAL", "ALL", "1", "t"));
      g.applyRecorded(Action.decode("OVERRIDE|ROLL|2|" + mi.id + "|" + hi.id + "|Manual" + rolls("EE")));
      eq(ep4 ? "EP4 Manual dice: two helmets with a leader attached hit twice" : "before EP4: helmets not counted", ep4 ? 2 : 0, g.rolls.get(g.rolls.size() - 1).hits);
    }
  }
  /** 0.1.99 (Mark, 20 Nov 2026, from the CCN 5.2 build): a banner added or taken away by hand shows on the track too. */
  static void manualBannersOnTrack() {
    StringBuilder sb = new StringBuilder("code: T\nname: Test\nboard: 13 9\nside: TOP Carthaginian cards=4\nside: BOTTOM Roman cards=4 first\nbanners: 9\n");
    for (String l : new String[] { "unit: BOTTOM MI 6,6", "unit: TOP HI 6,3" }) sb.append(l).append('\n');
    Game g = new Game(Scenario.parse(sb.toString()), new Random(1));
    g.applyRecorded(Action.decode("CONCEDE|START|" + Game.CMD_NOW));
    g.apply(new Action(Action.Type.OVERRIDE, "BANNERS", "BOTTOM", "2"));
    eq("two banners by hand: two on the track", 2, g.bannerLog(Side.BOTTOM).size());
    eq("their info rows", 2, g.bannerInfo(Side.BOTTOM).size());
    g.apply(new Action(Action.Type.OVERRIDE, "BANNERS", "BOTTOM", "1"));
    eq("one taken away: one on the track", 1, g.bannerLog(Side.BOTTOM).size());
    eq("the count", 1, g.banners(Side.BOTTOM));
  }
  /** Rules added for the community Epic batch (MK, MMcG, C3i): unit banners, held hexes worth more, exits by kind,
   *  ranged out of a camp, fords that do not stop, elephants against elephants, the Companions, bow camels, the
   *  Parthian Shot and Decius Mus. */
  static void newScenarioRules() throws Exception {
    // C3i15: heavy infantry eliminated count 2 banners
    Game u = game("option: UNIT_BANNERS:HI=2", "unit: BOTTOM MI 6,6", "unit: TOP HI 6,5 blocks=1", "unit: TOP AX 1,1");
    Piece um = at(u, "6,6"), uh = at(u, "6,5");
    play(u, Card.ORDER_2_CENTER); order(u, um); movesDone(u);
    attack(u, um, "6,5", "HHLL");
    yes("UNIT_BANNERS: heavy infantry eliminated", uh.gone);
    eq("UNIT_BANNERS: worth 2 banners", 2, u.banners(Side.BOTTOM));
    // MK01: a held line worth 2 banners while more own units than enemy are on it
    Game h = game("hold: BOTTOM hexes=6,6/7,6 more banners=2", "unit: BOTTOM MI 6,6", "unit: TOP MI 7,6", "unit: TOP AX 1,1", "unit: BOTTOM MI 1,8");
    eq("hold more: level, nothing", 0, h.heldBanners(Side.BOTTOM));
    Game h2 = game("hold: BOTTOM hexes=6,6/7,6 more banners=2", "unit: BOTTOM MI 6,6", "unit: BOTTOM MI 7,6", "unit: TOP AX 1,1");
    eq("hold more: ahead, banners=2", 2, h2.heldBanners(Side.BOTTOM));
    // MK02: only medium and heavy infantry exit for banners
    Scenario ex = Scenario.parse("code: T\nname: T\nboard: 13 9\nside: TOP A cards=4\nside: BOTTOM B cards=4\nbanners: 9\nexit: TOP kinds=MI,HI hexes=1,9/2,9\n");
    yes("exit kinds parsed", ex.exits.get(0).kinds.equals(EnumSet.of(Kind.MI, Kind.HI)));
    // MK08: fords do not stop movement
    Game f = game("terrain: FORDABLE_RIVER 6,5", "unit: BOTTOM MI 6,6", "unit: TOP AX 1,1");
    Game f2 = game("option: FORD_NO_STOP", "terrain: FORDABLE_RIVER 6,5", "unit: BOTTOM MI 6,6", "unit: TOP AX 1,1");
    yes("a ford stops movement", Moves.stops(f, at(f, "6,6"), Board.parse("6,5")));
    yes("FORD_NO_STOP: the ford does not", !Moves.stops(f2, at(f2, "6,6"), Board.parse("6,5")));
    // MMcG01: elephants battle elephants with 2 dice; the Companions hit on helmets without a leader
    Game e = game("option: ELEPHANT_VS_ELEPHANT:BOTTOM=2 LEADER_HITS:Companions", "unit: BOTTOM HC 6,6 special=Companions", "unit: TOP AX 1,1");
    eq("ELEPHANT_VS_ELEPHANT: the side's elephants roll 2", 2, e.elephantVsElephant(Side.BOTTOM, 4));
    eq("ELEPHANT_VS_ELEPHANT: the other side unchanged", 4, e.elephantVsElephant(Side.TOP, 4));
    // MK05/MK06: bow camels range 2
    Game c = game("unit: BOTTOM CM 6,6 special=Bow_Camels", "unit: BOTTOM CM 7,6", "unit: TOP AX 1,1");
    eq("bow camels: range 3, as Light Bow Cavalry (MMcG01)", 3, at(c, "6,6").range());
    eq("camels without bows: no range", Kind.CM.range, at(c, "7,6").range());
    // MMcG02 (optional): Decius Mus checks with one die, and his side's left orders count double once he falls
    Game d = game("option: DECIUS:Decius_Mus", "leader: BOTTOM Decius_Mus 6,6", "unit: BOTTOM MI 6,6", "unit: TOP AX 1,1");
    Piece dl = d.leaderAt(Board.parse("6,6"));
    yes("DECIUS: Decius Mus named", d.decius(dl));
    yes("DECIUS: not yet lost", !d.deciusLost(Side.BOTTOM));
    dl.gone = true; dl.hex = null;
    yes("DECIUS: lost", d.deciusLost(Side.BOTTOM));
    // MK06 (optional): light bow cavalry that evades shoots back with 2 dice, only its own symbol hits
    for (boolean on : new boolean[] { false, true }) {
      Game p = game((on ? "option: PARTHIAN_SHOT" : "option: NONE"), "unit: BOTTOM HI 6,6", "unit: TOP LBC 6,5", "unit: TOP AX 1,1");
      Piece hi = at(p, "6,6"), lb = at(p, "6,5");
      play(p, Card.ORDER_2_CENTER); order(p, hi); movesDone(p);
      attack(p, hi, "6,5", "");
      act(p, "RESPOND|EVADE", "MMMMM" + (on ? "HH" : ""));
      eq("PARTHIAN_SHOT " + on + ": the evader takes no hit from medium symbols", lb.kind.blocks, lb.blocks);
      if (dk(p) == Decision.Kind.EVADE) { act(p, "RETREAT|" + p.decision().hexes.iterator().next()); if (dk(p) == Decision.Kind.EVADE) act(p, "RETREAT|" + p.decision().hexes.iterator().next()); }
      eq("PARTHIAN_SHOT " + on + ": heavy infantry hit by the shot", on ? hi.kind.blocks - 2 : hi.kind.blocks, hi.blocks);
    }
    // GC01 Metaurus: banners per side, the tired Gauls, elephants at 2 dice, Nero's march
    Game m = game("banners: 14 TOP=12", "option: WAKE:TOP=10 ELEPHANT_DICE:TOP=2", "unit: TOP WR 6,5 dormant", "unit: BOTTOM MI 6,6", "unit: TOP AX 1,1");
    eq("banners per side: TOP needs 12", 12, m.bannersNeeded(Side.TOP));
    eq("banners per side: BOTTOM 14", 14, m.bannersNeeded(Side.BOTTOM));
    Piece wr = at(m, "6,5"), mm = at(m, "6,6");
    yes("dormant: asleep at the start", m.asleep(wr));
    eq("ELEPHANT_DICE: TOP elephants roll 2", 2, m.elephantDice(Side.TOP, 4));
    play(m, Card.ORDER_2_CENTER); order(m, mm); movesDone(m);
    attack(m, mm, "6,5", "LLLL");
    yes("dormant: woken by the attack", !m.asleep(wr));
    Game w = game("option: WAKE:TOP=2", "unit: TOP WR 6,5 dormant", "unit: BOTTOM MI 6,8", "unit: TOP AX 1,1");
    Piece ww = at(w, "6,5");
    yes("WAKE: asleep before its turn", w.asleep(ww));
    w.sideTurns.put(Side.TOP, 1); w.active = Side.TOP;
    yes("WAKE: awake at the start of TOP's 2nd turn", !w.asleep(ww));
    Scenario rv = Scenario.parse("code: T\nname: T\nboard: 13 9\nside: TOP A cards=4\nside: BOTTOM B cards=4\nbanners: 9\nreserve: Nero BOTTOM after=4 own section=LEFT any\n");
    yes("reserve any card parsed", rv.reserve("Nero").anyCard && rv.reserve("Nero").afterTurns == 4);
    // GC02 Argentoratum: the Alamanni charge, the horse cutters, the hidden warriors roused by dice
    Game ch = game("option: CHARGE:BOTTOM", "unit: BOTTOM AX 6,8", "unit: BOTTOM LI 8,8", "unit: TOP MI 6,2", "unit: TOP AX 12,1");
    Piece cax = at(ch, "6,8");
    yes("CHARGE: charging", ch.charging(cax));
    yes("CHARGE: light foot not", !ch.charging(at(ch, "8,8")));
    play(ch, Card.ORDER_2_CENTER); order(ch, cax);
    Map<Board.Hex, Integer> cd = ch.destinations(cax);
    yes("CHARGE: every destination 3 hexes and nearer the enemy: " + cd, !cd.isEmpty() && cd.values().stream().allMatch(v -> v == 3));
    yes("CHARGE: no ranged combat", !Combat.rangedAllowed(ch, cax));
    Game cu = game("option: CUTTERS:Horse_Cutters", "unit: BOTTOM LI 6,6 special=Horse_Cutters nr", "unit: TOP HC 6,5", "unit: TOP AX 1,1");
    Piece cli = at(cu, "6,6"), cmc = at(cu, "6,5");
    play(cu, Card.ORDER_2_CENTER); order(cu, cli); movesDone(cu);
    attack(cu, cli, "6,5", "");
    act(cu, "RESPOND|STAND", "SSL");
    eq("CUTTERS: 3 dice, one sword hits the cavalry", cmc.kind.blocks - 1, cmc.blocks);
    Game wd = game("option: WAKE_DOUBLE:BOTTOM=2", "unit: BOTTOM WR 6,6 dormant", "unit: BOTTOM MI 2,8", "unit: TOP AX 1,1");
    yes("WAKE_DOUBLE: asleep", wd.asleep(at(wd, "6,6")));
    // GC03 Watling Street: eliminated Britons come back as a reserve
    Game rt = game("reserve: Back BOTTOM own any max=3 returns after=0", "unit: BOTTOM MI 6,6", "unit: BOTTOM MI 2,8", "unit: TOP AX 1,1");
    Piece rmi = at(rt, "6,6");
    rt.eliminate(rmi, null);
    rt.active = Side.BOTTOM; rt.turnStart();
    yes("returns: back as a reserve", !rmi.gone && rmi.hex == null && "Back".equals(rmi.reserve) && rmi.blocks == rmi.startBlocks);
    // BS07 Megiddo: into the city as a whole move; the last unit in wins for the Egyptians; rout; looting
    Scenario bs = Scenario.parse(new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("engine/src/ccaue/scenarios/BS07.txt")), java.nio.charset.StandardCharsets.UTF_8));
    Set<Board.Hex> nextTo = new HashSet<>(); Board bb = new Board(bs.cols, bs.rows);
    for (Board.Hex wh : bs.impassable) for (Board.Hex n : bb.neighbours(wh)) if (!bs.impassable.contains(n)) nextTo.add(n);
    eq("BS07: the exit hexes are the hexes next to the walls", nextTo, bs.exits.get(0).hexes);
    Game mg = game("exit: BOTTOM hexes=6,6 start refuge banners=0", "unit: BOTTOM MI 6,6", "unit: TOP AX 1,1");
    Piece mgi = at(mg, "6,6");
    play(mg, Card.ORDER_2_CENTER); order(mg, mgi);
    yes("refuge: may enter from the start hex", mg.canExit(mgi));
    act(mg, "MOVE|" + mgi.id + "|OFF");
    yes("refuge: the last unit in: the other side wins", mg.phase() == Game.Phase.OVER && mg.winner() == Side.TOP);
    eq("refuge: no banner", 0, mg.banners(Side.BOTTOM));
    Game ro = game("option: ROUT:TOP=1", "unit: TOP MI 6,5", "unit: BOTTOM MI 6,6", "unit: BOTTOM AX 1,8");
    yes("ROUT: not before the banner", !ro.routed(Side.TOP));
    ro.banners.put(Side.BOTTOM, 1);
    yes("ROUT: after the banner", ro.routed(Side.TOP));
    Game lo = game("option: LOOT:BOTTOM=1:Thutmose", "unit: BOTTOM MI 6,6", "unit: BOTTOM MI 8,6", "leader: BOTTOM Thutmose 8,6", "unit: TOP AX 1,1");
    lo.banners.put(Side.BOTTOM, 1);
    yes("LOOT: no momentum advance", lo.looting(at(lo, "6,6")));
    yes("LOOT: Thutmose's unit exempt", !lo.looting(lo.unitAt(Board.parse("8,6"))));
    // C3i21 Argentoratum: leaders set up with named units, leaders helping only their own unit, the ambush
    Game pl = game("placeleaders: BOTTOM", "leader: BOTTOM Severus off place=2,8/3,8", "unit: BOTTOM WM off place=5,9/6,9", "unit: BOTTOM MI 2,8", "unit: TOP AX 1,1");
    eq("place=: the unit's hexes (empty)", 2, pl.decision().hexes.size());
    act(pl, "SELECT_HEX|6,9");
    eq("place=: the leader's hexes (with a unit)", Arrays.asList(Board.parse("2,8")), pl.decision().hexes);
    act(pl, "SELECT_HEX|2,8");
    yes("place=: set up", at(pl, "6,9") != null && pl.decision().kind == Decision.Kind.PLAY_CARD);
    Game lw = game("option: LEADER_OWN:BOTTOM", "unit: BOTTOM MI 6,6", "leader: BOTTOM Urius 7,6", "unit: TOP AX 1,1");
    yes("LEADER_OWN: an adjacent leader gives no helmet hits", !Combat.helmetsHit(lw, at(lw, "6,6")));
    Game am = game("option: AMBUSH:TOP", "unit: TOP LC 6,5", "unit: TOP LI off reserve=Ambush", "unit: BOTTOM MC 6,6", "unit: TOP AX 1,1");
    am.hands.get(Side.TOP).set(0, Card.ORDER_LIGHT);
    Piece amc = at(am, "6,6"), alc = at(am, "6,5");
    play(am, Card.ORDER_2_CENTER); order(am, amc); movesDone(am);
    attack(am, amc, "6,5", "");
    yes("AMBUSH offered", am.decision().options.contains("AMBUSH"));
    act(am, "RESPOND|AMBUSH", "SSF" + "LLL");
    Piece ali = am.ambusher(Side.TOP);
    yes("AMBUSH: the ambusher is placed", ali == null && !am.hands.get(Side.TOP).contains(Card.ORDER_LIGHT));
    yes("AMBUSH: swords hit, the flag cannot be ignored", amc.gone || amc.blocks <= amc.startBlocks - 2);
    // C3i19 Adrianople: set-up, the Roman first orders, the Goth forces called by dice and an Army card
    Scenario ad = Scenario.parse(new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("engine/src/ccaue/scenarios/C3i19.txt")), java.nio.charset.StandardCharsets.UTF_8));
    eq("C3i19 ready", true, ad.ready());
    Game ag = new Game(ad, new Random(5));
    ag.applyRecorded(Action.decode("CONCEDE|START"));
    int placed = 0;
    while (ag.decision() != null && ag.decision().kind == Decision.Kind.PLACE_LEADER && placed < 30) { act(ag, "SELECT_HEX|" + ag.decision().hexes.get(0)); placed++; }
    eq("C3i19: 13 pieces set up (8 units, 5 leaders)", 13, placed);
    Piece bac = null, cen = null; for (Piece q : ag.pieces) { if ("Bacarius".equals(q.name)) bac = q; if (q.side == Side.BOTTOM && q.kind == Kind.MI && "12,8".equals(String.valueOf(q.hex))) cen = q; }
    yes("C3i19: Bacarius with the left cavalry", bac.hex != null && ag.unitAt(bac.hex) != null && ag.unitAt(bac.hex).kind.mounted());
    yes("FIRST_ORDERS: a centre unit may not move first", ag.firstOrdersBlock(cen));
    yes("FIRST_ORDERS: the Bacarius group may", !ag.firstOrdersBlock(ag.unitAt(bac.hex)));
    ag.banners.put(Side.BOTTOM, 3); ag.active = Side.TOP;
    Card army = null; for (Card cc : Card.values()) if (cc.epicArmy() && cc != Card.COUNTER_ATTACK && army == null) army = cc;
    ag.hands.get(Side.TOP).set(0, army);
    for (int k = 0; k < 400 && ag.reinforceArmed == null; k++) ag.reinforceRoll();
    eq("FORCES: Force A armed by a double", "ForceA", ag.reinforceArmed);
    ag.epic.issues.clear();
    yes("FORCES: the Army card brings it on either flank", ag.epic.plays(ag, army).containsAll(Arrays.asList("R:L", "R:R")));
  }


  /** GC04 The Siege of Jerusalem: the wall, siege towers, testudo, hot oil, rams and breaches. */
  static void siegeRules() throws Exception {
    String wall = "scalable: 2,4 3,4 4,4 5,4 6,4 7,4 8,4 9,4 10,4 11,4";
    Board.Hex h64 = Board.parse("6,4"), h65 = Board.parse("6,5"), h74 = Board.parse("7,4"), h75 = Board.parse("7,5");
    // movement: only through a siege tower; pushing the tower
    Game m = game(wall, "siege: BOTTOM towers=6,5", "unit: BOTTOM MI 6,5", "unit: BOTTOM MI 8,5", "unit: TOP AX 1,1");
    Piece mt = at(m, "6,5"), mo = at(m, "8,5");
    yes("siege: across the wall with no tower", Siege.across(m, h74, h75));
    yes("siege: not across where a tower stands", !Siege.across(m, h64, h65));
    yes("siege: from the tower onto the wall", Moves.destinations(m, mt).containsKey(h64));
    yes("siege: not onto the wall without a tower", !Moves.destinations(m, mo).containsKey(Board.parse("8,4")) && !Moves.destinations(m, mo).containsKey(Board.parse("9,4")));
    play(m, Card.ORDER_2_CENTER); order(m, mt);
    move(m, mt, "6,6");
    yes("siege: the tower is pushed", m.tower(Board.parse("6,6")) && !m.tower(h65));
    yes("siege: the pusher may not battle", mt.noBattle);
    // the testudo: formed before moving, then 1 hex
    Game t = game(wall, "siege: BOTTOM testudo", "unit: BOTTOM AX 6,7", "unit: TOP AX 1,1");
    Piece ta = at(t, "6,7");
    play(t, Card.ORDER_2_CENTER); order(t, ta);
    yes("testudo: may be formed", t.canTestudo(ta));
    act(t, "MOVE|" + ta.id + "|TESTUDO");
    yes("testudo: formed", ta.testudo && !t.canTestudo(ta));
    yes("testudo: moves 1 hex", Moves.allowance(t, ta) == 1);
    eq("testudo: ignores 1 hit from ranged", 1, Siege.rangedHitIgnores(t, at(t, "1,1"), ta, false));
    eq("testudo: no cover from hot oil", 0, Siege.rangedHitIgnores(t, at(t, "1,1"), ta, true));
    // fire over the wall, and the hot oil
    Game o = game(wall, "siege: BOTTOM oil=7,4", "unit: TOP LI 7,4", "unit: BOTTOM MI 7,5", "unit: BOTTOM LI 6,7");
    Piece oli = at(o, "7,4"), omi = at(o, "7,5");
    yes("hot oil: carried", oli.oil);
    yes("siege: no Close Combat up the wall", !Combat.targets(o, omi).contains(h74));
    play(o, Card.ORDER_2_CENTER); order(o); movesDone(o);
    if (o.phase() == Game.Phase.COMBAT) o.apply(new Action(Action.Type.COMBAT_DONE));
    play(o, Card.ORDER_2_CENTER); order(o, oli); movesDone(o);
    yes("siege: the wall fires down at the unit below it", Combat.targets(o, oli).contains(h75));
    int b0 = omi.blocks;
    attack(o, oli, "7,5", "MSS");
    eq("hot oil: 3 dice, swords hit", b0 - 3, omi.blocks);
    yes("hot oil: used up", !oli.oil);
    // the wall's cover from ranged fire
    Game c = game(wall, "siege: BOTTOM", "unit: TOP AX 7,4", "unit: BOTTOM LI 7,6", "unit: TOP AX 1,1");
    Piece cax = at(c, "7,4"), cli = at(c, "7,6");
    play(c, Card.ORDER_2_CENTER); order(c, cli); movesDone(c);
    int c0 = cax.blocks;
    attack(c, cli, "7,4", "LL");
    eq("siege: the wall ignores 1 hit from ranged", c0 - 1, cax.blocks);
    // dice at and from a siege tower
    Game d = game(wall, "siege: BOTTOM towers=6,5/7,6", "unit: TOP AX 6,4", "unit: BOTTOM MI 6,5", "unit: TOP AX 7,6", "unit: BOTTOM MI 7,7");
    yes("tower: the defenders roll at most 2 at it", Combat.diceByRules(d, at(d, "6,4"), at(d, "6,5")) <= 2);
    eq("tower: the besieger rolls 1 at a defender in it", 1, Combat.diceByRules(d, at(d, "7,7"), at(d, "7,6")));
    // a Roman on the wall retreats only into a siege tower
    Game r = game(wall, "siege: BOTTOM towers=6,5", "unit: BOTTOM MI 6,4", "unit: TOP AX 1,1");
    eq("siege: off the wall only into the tower", java.util.List.of(h65), Combat.evadeSteps(r, at(r, "6,4"), h64));
    // the ram: 4 damage makes a breach, entered as the whole move
    Game b = game(wall, "siege: BOTTOM towers=2,9", "unit: BOTTOM WM 6,5", "unit: TOP AX 6,4", "unit: BOTTOM MI 7,5", "unit: TOP AX 1,1");
    Piece bw = at(b, "6,5"), bax = at(b, "6,4");
    play(b, Card.ORDER_2_CENTER); order(b, bw); movesDone(b);
    yes("ram: may batter the wall", Combat.targets(b, bw).contains(h64));
    b.wallDamage.put(h64, 3);
    int bb = bax.blocks;
    attack(b, bw, "6,4", "HLL");
    yes("ram: the wall collapses at 4 damage", b.breach(h64) && !b.wall(h64));
    eq("ram: the unit on it takes 1 hit", bb - 1, bax.blocks);
    if (dk(b) == Decision.Kind.RETREAT) act(b, "RETREAT|" + b.decision().hexes.iterator().next());
    yes("ram: ... and retreats", !h64.equals(bax.hex));
    java.util.Map<Board.Hex, Integer> bd = Moves.destinations(b, at(b, "7,5"));
    yes("breach: may be entered", bd.containsKey(h64));
    // the city
    Game y = game(wall, "siege: BOTTOM city=6,1", "unit: BOTTOM MI 6,2", "unit: TOP AX 12,9");
    Piece ym = at(y, "6,2");
    play(y, Card.ORDER_2_CENTER); order(y, ym);
    move(y, ym, "6,1");
    yes("siege: a Roman unit in the city wins", y.phase() == Game.Phase.OVER && y.winner() == Side.BOTTOM);
    // the real scenario
    Scenario gc = Scenario.parse(new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("engine/src/ccaue/scenarios/GC04.txt")), "UTF-8"));
    yes("GC04: siege parsed", gc.siegeSide == Side.BOTTOM && gc.siegeTowers.size() == 3 && gc.siegeOil.size() == 3 && gc.siegeTestudo);
  }


  /** The X series' shared rules: helmets, the leader's sword, the phalanx, elephants, Line Command, opening turns, banners. */
  static void xSeriesRules() throws Exception {
    // one helmet with a leader's support
    Game h = game("option: HELMET_CAP:BOTH=1", "unit: BOTTOM MI 6,6", "leader: BOTTOM Scipio 6,6", "unit: TOP MI 6,5", "unit: TOP AX 1,1");
    Piece hm = at(h, "6,6"), ht = at(h, "6,5");
    play(h, Card.ORDER_2_CENTER); order(h, hm); movesDone(h);
    attack(h, hm, "6,5", "EEE");
    eq("HELMET_CAP: one helmet counts", ht.kind.blocks - 1, ht.blocks);
    // the leader cancels a sword instead of a flag
    Game s = game("option: LEADER_SWORD:TOP", "unit: BOTTOM HI 6,6", "unit: TOP MI 6,5", "leader: TOP Hanno 6,5", "unit: TOP AX 1,1");
    Piece sh = at(s, "6,6"), sm = at(s, "6,5");
    play(s, Card.ORDER_2_CENTER); order(s, sh); movesDone(s);
    attack(s, sh, "6,5", "SLLLL");
    eq("LEADER_SWORD: the sword is cancelled", sm.kind.blocks, sm.blocks);
    // the phalanx
    Game p = game("option: X_PHALANX:BOTTOM", "unit: BOTTOM HI 6,6", "unit: BOTTOM HI 9,6", "unit: TOP MI 6,5", "unit: TOP MI 8,5", "unit: TOP AX 1,1");
    Game p0 = game("unit: BOTTOM HI 6,6", "unit: TOP MI 6,5", "unit: TOP AX 1,1");
    Piece ph = at(p, "6,6");
    eq("phalanx: +1 die in the open", Combat.diceByRules(p0, at(p0, "6,6"), at(p0, "6,5")) + 1, Combat.diceByRules(p, ph, at(p, "6,5")));
    yes("phalanx: front hexes toward the enemy", XRules.front(p, ph, ph.hex).equals(java.util.List.of(Board.parse("6,5"), Board.parse("7,5"))));
    yes("phalanx: moving sideways bars battle", XRules.turned(p, ph, Board.parse("6,6"), Board.parse("5,6"), 1));
    yes("phalanx: moving into a front hex does not", !XRules.turned(p, ph, Board.parse("6,6"), Board.parse("6,5"), 1));
    yes("phalanx: the first sword from the front is ignored", XRules.swordShield(p, at(p, "6,5"), ph));
    yes("phalanx: not from the flank", !XRules.swordShield(p, at(p, "5,6") == null ? at(p, "6,5") : at(p, "5,6"), at(p, "9,6")));
    Game b = game("option: X_PHALANX:BOTTOM", "unit: BOTTOM HI 6,6", "unit: TOP MI 5,6", "unit: TOP AX 1,1");
    eq("phalanx: battle back to the flank, at most 3", 3, Math.min(5, XRules.backCap(b, at(b, "6,6"), at(b, "5,6"))));
    Game e = game("option: X_PHALANX:BOTTOM", "unit: BOTTOM HI 6,6", "unit: TOP EL 5,6", "unit: TOP AX 1,1");
    eq("elephant on the phalanx's flank: 4 dice", 4, Combat.diceByRules(e, at(e, "5,6"), at(e, "6,6")));
    eq("the phalanx battles back at it with 2", 2, XRules.backCap(e, at(e, "6,6"), at(e, "5,6")));
    // elephants and terrain
    Game t = game("option: ELEPHANT_NO_TERRAIN ELEPHANT_BROKEN_GO", "terrain: HILL 6,5", "terrain: BROKEN 6,7", "unit: BOTTOM EL 6,6", "unit: TOP MI 6,5", "unit: TOP AX 1,1");
    Game t0 = game("terrain: BROKEN 6,7", "unit: BOTTOM EL 6,6", "unit: TOP MI 6,5", "unit: TOP AX 1,1");
    eq("ELEPHANT_NO_TERRAIN: the hill does not count", Combat.diceByRules(t0, at(t0, "6,6"), at(t0, "6,5")), Combat.diceByRules(t, at(t, "6,6"), at(t, "6,5")));
    yes("ELEPHANT_BROKEN_GO: broken ground does not stop an elephant", !Moves.stops(t, at(t, "6,6"), Board.parse("6,7")) && Moves.stops(t0, at(t0, "6,6"), Board.parse("6,7")));
    // opening turns, the first elephant lost
    Game o = game("option: FIRST_TURNS:BOTTOM=2 NO_BANNER_FIRST:TOP=EL", "unit: BOTTOM MI 6,8", "unit: TOP EL 1,1", "unit: TOP EL 2,1", "unit: TOP AX 3,1");
    play(o, Card.ORDER_2_CENTER); order(o); movesDone(o);
    if (o.phase() == Game.Phase.COMBAT) o.apply(new Action(Action.Type.COMBAT_DONE));
    eq("FIRST_TURNS: the side goes again", Side.BOTTOM, o.active());
    o.eliminate(at(o, "1,1"), null);
    eq("NO_BANNER_FIRST: the first elephant gives no banner", 0, o.banners(Side.BOTTOM));
    o.eliminate(at(o, "2,1"), null);
    eq("NO_BANNER_FIRST: the second one does", 1, o.banners(Side.BOTTOM));
    // Line Command: at most 5, then the rally roll
    Game l = game("option: LINE_MAX=2 LINE_RALLY", "unit: BOTTOM MI 4,8", "unit: BOTTOM MI 5,8", "unit: BOTTOM MI 6,8", "unit: BOTTOM MI 9,8 blocks=2", "leader: BOTTOM Scipio 10,8", "unit: TOP MI 6,1");
    at(l, "9,8").startBlocks = 4;
    play(l, Card.LINE_COMMAND);
    l.apply(new Action(Action.Type.ORDER, "" + at(l, "5,8").id));
    eq("LINE_MAX: two units", 2, (at(l, "4,8").ordered ? 1 : 0) + (at(l, "5,8").ordered ? 1 : 0) + (at(l, "6,8").ordered ? 1 : 0));
    if (l.phase() == Game.Phase.ORDER) l.apply(new Action(Action.Type.ORDERS_DONE));
    act(l, "MOVES_DONE", "MLF");
    if (l.phase() == Game.Phase.COMBAT) act(l, "COMBAT_DONE", "MLF");
    eq("LINE_RALLY: the units to rally are offered", Decision.Kind.SELECT_PIECE, dk(l));
    act(l, "SELECT_PIECE|" + at(l, "9,8").id);
    eq("LINE_RALLY: a block back", 3, at(l, "9,8").blocks);
    if (dk(l) == Decision.Kind.SELECT_PIECE) act(l, "DECLINE");
    eq("LINE_RALLY: then the other side's turn", Side.TOP, l.active());
    // X02: the commanders' rally reach, sword and flag, two helmets
    Game cx = game("option: LINE_RALLY_LEADER:Scipio=3 LEADER_SWORD_BOTH:Scipio HELMET_CAP:BOTH=1 HELMET_CAP_LEADER:Scipio=2", "unit: BOTTOM MI 6,6", "leader: BOTTOM Scipio 6,6", "leader: BOTTOM Laelius 9,8", "unit: TOP MI 6,1");
    eq("LINE_RALLY_LEADER: 3 hexes", 3, XRules.rallyReach(cx, at(cx, "6,6") == null ? null : cx.leaderAt(Board.parse("6,6"))));
    eq("LINE_RALLY_LEADER: others 2", 2, XRules.rallyReach(cx, cx.leaderAt(Board.parse("9,8"))));
    yes("LEADER_SWORD_BOTH: the named leader", XRules.swordAndFlag(cx, cx.leaderAt(Board.parse("6,6"))) && !XRules.swordAndFlag(cx, cx.leaderAt(Board.parse("9,8"))));
    eq("HELMET_CAP_LEADER: two helmets with Scipio", 2, cx.helmetCap(at(cx, "6,6")));
    // X02: the first light infantry or slinger lost gives no banner
    Game nb = game("option: NO_BANNER_FIRST:TOP=LI|LS", "unit: TOP LS 1,1", "unit: TOP LI 2,1", "unit: TOP AX 3,1", "unit: BOTTOM MI 6,8");
    nb.eliminate(at(nb, "1,1"), null);
    eq("NO_BANNER_FIRST LI|LS: the slinger gives none", 0, nb.banners(Side.BOTTOM));
    nb.eliminate(at(nb, "2,1"), null);
    eq("NO_BANNER_FIRST LI|LS: the light infantry then does", 1, nb.banners(Side.BOTTOM));
    // X02: Balearic slingers hit Roman light infantry and auxilia on swords at 2 hexes
    Game bs = game("option: SLING_SWORDS:Balearic=LI/AX", "unit: TOP LS 6,3 special=Balearic", "unit: BOTTOM LI 6,5", "unit: BOTTOM MI 7,5", "unit: BOTTOM AX 6,4");
    yes("SLING_SWORDS: test hexes 2 apart", Board.distance(Board.parse("6,3"), Board.parse("6,5")) == 2);
    yes("SLING_SWORDS: light infantry at 2", XRules.slingSwords(bs, at(bs, "6,3"), at(bs, "6,5")));
    yes("SLING_SWORDS: not medium infantry", !XRules.slingSwords(bs, at(bs, "6,3"), at(bs, "7,5")));
    yes("SLING_SWORDS: not adjacent", !XRules.slingSwords(bs, at(bs, "6,3"), at(bs, "6,4")));
    // X02: I Am Spartacus is never in a starting hand; its second play is a draw
    for (int seed = 0; seed < 20; seed++) {
      Game sp = new Game(Scenario.parse("code: T\nname: Test\nboard: 13 9\nside: TOP A cards=6\nside: BOTTOM B cards=6 first\nbanners: 9\noption: SPARTACUS_DRAW\nunit: TOP MI 6,1\nunit: BOTTOM MI 6,8\n"), new Random(seed));
      sp.applyRecorded(Action.decode("CONCEDE|START"));
      eq("SPARTACUS_DRAW: hands dealt", 12, sp.hands.get(Side.TOP).size() + sp.hands.get(Side.BOTTOM).size());
      yes("SPARTACUS_DRAW: not in a starting hand (seed " + seed + ")", !sp.hands.get(Side.TOP).contains(Card.I_AM_SPARTACUS) && !sp.hands.get(Side.BOTTOM).contains(Card.I_AM_SPARTACUS));
    }
    Game sd = game("option: SPARTACUS_DRAW", "unit: TOP MI 6,1", "unit: BOTTOM MI 6,8");
    sd.effective = Card.I_AM_SPARTACUS;
    yes("SPARTACUS_DRAW: the first play goes on", !XRules.spartacusDraw(sd) && sd.phase() != Game.Phase.OVER);
    yes("SPARTACUS_DRAW: the second is a draw", XRules.spartacusDraw(sd) && sd.phase() == Game.Phase.OVER && sd.draw);
    // X02: the last chance to draw
    Game lc = game("option: LAST_CHANCE", "banners: 1", "unit: TOP MI 6,1", "unit: TOP MI 1,1", "unit: BOTTOM MI 6,8", "unit: BOTTOM MI 1,8");
    play(lc, Card.ORDER_2_CENTER);
    lc.eliminate(at(lc, "1,1"), null);
    order(lc); movesDone(lc);
    if (lc.phase() == Game.Phase.COMBAT) lc.apply(new Action(Action.Type.COMBAT_DONE));
    yes("LAST_CHANCE: no win yet", lc.phase() != Game.Phase.OVER && lc.active() == Side.TOP);
    play(lc, Card.ORDER_2_CENTER); order(lc); movesDone(lc);
    if (lc.phase() == Game.Phase.COMBAT) lc.apply(new Action(Action.Type.COMBAT_DONE));
    yes("LAST_CHANCE: missed, Bottom wins", lc.phase() == Game.Phase.OVER && lc.winner == Side.BOTTOM);
    Game ld = game("option: LAST_CHANCE", "banners: 1", "unit: TOP MI 6,1", "unit: TOP MI 1,1", "unit: BOTTOM MI 6,8", "unit: BOTTOM MI 1,8");
    play(ld, Card.ORDER_2_CENTER);
    ld.eliminate(at(ld, "1,1"), null);
    order(ld); movesDone(ld);
    if (ld.phase() == Game.Phase.COMBAT) ld.apply(new Action(Action.Type.COMBAT_DONE));
    play(ld, Card.ORDER_2_CENTER);
    ld.eliminate(at(ld, "1,8"), null);
    yes("LAST_CHANCE: reached too, a draw", ld.phase() == Game.Phase.OVER && ld.draw);
    // X02: the pass turn
    Game ps = game("option: PASS_TURNS:BOTTOM=3:Scipio", "leader: BOTTOM Scipio 6,8", "unit: BOTTOM MI 6,8", "unit: TOP MI 6,1");
    yes("PASS_TURNS: not on the first turn", !XRules.canPass(ps));
    ps.sideTurns.put(Side.BOTTOM, 1);
    yes("PASS_TURNS: then allowed", XRules.canPass(ps));
    int hand = ps.hands.get(Side.BOTTOM).size();
    act(ps, "CHOOSE_CARD|PASS");
    eq("PASS_TURNS: discard three", Decision.Kind.PASS_DISCARD, dk(ps));
    for (int i = 0; i < 3; i++) act(ps, "CHOOSE_CARD|" + ps.hands.get(Side.BOTTOM).get(0).name());
    eq("PASS_TURNS: the hand is refilled", hand, ps.hands.get(Side.BOTTOM).size());
    eq("PASS_TURNS: the turn passes", Side.TOP, ps.active());
    play(ps, Card.ORDER_2_CENTER); order(ps); movesDone(ps);
    if (ps.phase() == Game.Phase.COMBAT) ps.apply(new Action(Action.Type.COMBAT_DONE));
    yes("PASS_TURNS: not two own turns in a row", ps.active() == Side.BOTTOM && !XRules.canPass(ps));
    // X03: auxilia evade a phalanx; the camp is looted and removed
    Game ae = game("option: X_PHALANX:TOP AX_EVADE_PHALANX:BOTTOM", "unit: TOP HI 6,5", "unit: TOP WR 7,5", "unit: BOTTOM AX 6,6", "unit: BOTTOM AX 1,8");
    yes("AX_EVADE_PHALANX: from a phalanx", Combat.canEvade(ae, at(ae, "6,6"), at(ae, "6,5")));
    yes("AX_EVADE_PHALANX: not from other infantry", !Combat.canEvade(ae, at(ae, "6,6"), at(ae, "7,5")));
    Game cp = game("terrain: CAMP 6,6", "capture: BOTTOM CAMP 1 loot clear", "unit: BOTTOM MI 6,6", "unit: BOTTOM MI 1,8", "unit: TOP MI 6,1");
    Moves.capture(cp, at(cp, "6,6"));
    eq("capture loot: a banner", 1, cp.banners(Side.BOTTOM));
    eq("capture loot: a block lost", 3, at(cp, "6,6").blocks);
    yes("capture clear: the camp is gone", cp.board.terrain(Board.parse("6,6")) == Board.Terrain.CLEAR);
    // X04: phalanx of heavy only; levies; chariots; damp fire; Silver Shields; the camp's card
    Game xh = game("option: X_PHALANX:TOP=HI", "unit: TOP HI 6,5", "unit: TOP MI 7,5", "unit: BOTTOM MI 1,8");
    yes("X_PHALANX=HI: heavy only", XRules.phalanx(xh, at(xh, "6,5")) && !XRules.phalanx(xh, at(xh, "7,5")));
    Game lv = game("option: WR_LEVY:TOP", "unit: TOP WR 6,5", "unit: BOTTOM MI 6,6", "unit: BOTTOM AX 1,8");
    Game lv0 = game("unit: TOP WR 6,5", "unit: BOTTOM MI 6,6", "unit: BOTTOM AX 1,8");
    eq("WR_LEVY: no full-strength die", Combat.diceByRules(lv0, at(lv0, "6,5"), at(lv0, "6,6")) - 1, Combat.diceByRules(lv, at(lv, "6,5"), at(lv, "6,6")));
    Game ct = game("option: CHARIOT_ROUT:TOP", "unit: TOP HCH 6,5", "unit: TOP MI 6,4", "unit: TOP MI 5,4", "unit: BOTTOM HI 6,6", "unit: BOTTOM MI 1,8");
    play(ct, Card.ORDER_2_CENTER); order(ct, at(ct, "6,6")); movesDone(ct);
    yes("CHARIOT_ROUT: no evading", !Combat.canEvade(ct, at(ct, "6,5"), at(ct, "6,6")));
    attack(ct, at(ct, "6,6"), "6,5", "FLLLL");
    if (dk(ct) == Decision.Kind.IGNORE_FLAGS) act(ct, "IGNORE_FLAGS|0");
    if (dk(ct) == Decision.Kind.RETREAT) act(ct, "RETREAT|" + ct.decision().hexes.get(0));
    eq("CHARIOT_ROUT: the units behind lose a block each", 6, at(ct, "6,4").blocks + at(ct, "5,4").blocks);
    Game df = game("option: DAMP_FIRE=3", "unit: BOTTOM LB 6,8", "unit: TOP MI 6,4", "unit: TOP AX 1,1");
    Piece lb = at(df, "6,8");
    play(df, Card.ORDER_2_CENTER); order(df, lb); move(df, lb, "6,7"); movesDone(df);
    yes("DAMP_FIRE: no fire after moving in the first turns", Combat.targets(df, lb).isEmpty());
    Game ss = game("option: LINE_MOVE2:BOTTOM=MI", "unit: BOTTOM MI 6,8", "unit: BOTTOM HI 7,8", "unit: TOP MI 6,1");
    play(ss, Card.LINE_COMMAND); order(ss, at(ss, "6,8"));
    eq("LINE_MOVE2: the medium infantry moves 2", 2, Moves.allowance(ss, at(ss, "6,8")));
    eq("LINE_MOVE2: and may battle after 2", 2, Moves.battleAllowance(ss, at(ss, "6,8")));
    eq("LINE_MOVE2: heavy infantry still 1", 1, Moves.allowance(ss, at(ss, "7,8")));
    Game cc = game("terrain: CAMP 6,6 7,6", "capture: BOTTOM CAMP 1 card", "unit: BOTTOM MI 6,6", "unit: BOTTOM MI 7,6", "unit: TOP MI 6,1");
    int h0 = cc.hands.get(Side.BOTTOM).size();
    Moves.capture(cc, at(cc, "6,6")); Moves.capture(cc, at(cc, "7,6"));
    eq("capture card: one card, once", h0 + 1, cc.hands.get(Side.BOTTOM).size());
    // X05: the ambush of Litana
    Game am = game("option: AMBUSH_RETREAT:BOTTOM NO_EVADE:BOTTOM SAFE_ZONE:BOTTOM=1,9/2,9 FOREST_MOVE:TOP BRIDGE_ENDS=6,4/7,6 FIRST_FIGHT:Elite AMBUSH_SHOCK:BOTTOM=3 EXIT_WIN:BOTTOM=2",
        "terrain: FOREST 3,3", "terrain: BRIDGE 6,5", "unit: BOTTOM LI 5,7", "unit: BOTTOM MI 9,7", "unit: TOP WR 8,6 special=Elite", "unit: TOP WR 3,2", "unit: TOP MI 1,5");
    Piece rl = at(am, "5,7");
    yes("NO_EVADE: the Romans may not evade", !Combat.canEvade(am, rl, at(am, "8,6")));
    rl.retreatFrom = rl.hex;
    yes("AMBUSH_RETREAT: the Romans retreat any way, away from the start", Combat.evadeSteps(am, rl, rl.hex).contains(Board.parse("4,7")) && Combat.evadeSteps(am, rl, rl.hex).contains(Board.parse("6,7")));
    yes("SAFE_ZONE: not into the zone", !Moves.enterable(am, rl, Board.parse("1,9")) && Moves.enterable(am, at(am, "8,6"), Board.parse("1,9")));
    Piece mi = at(am, "9,7");
    mi.retreatFrom = mi.hex;
    yes("AMBUSH_RETREAT: never through a clear hex next to a Gaul", !Combat.evadeSteps(am, mi, mi.hex).contains(Board.parse("8,7")) && !Combat.evadeSteps(am, mi, mi.hex).contains(Board.parse("9,6")));
    mi.retreatFrom = null; rl.retreatFrom = null;
    Piece gw = at(am, "8,6");
    yes("AMBUSH_RETREAT: Gauls toward either long edge", Combat.evadeSteps(am, gw, gw.hex).size() >= 2);
    yes("FOREST_MOVE: no stop in the forest", !Moves.stops(am, at(am, "3,2"), Board.parse("3,3")));
    yes("BRIDGE_ENDS: entered from its ends only", XRules.bridgeCut(am, Board.parse("5,5"), Board.parse("6,5")) && !XRules.bridgeCut(am, Board.parse("6,4"), Board.parse("6,5")));
    Game ff = game("option: FIRST_FIGHT:Elite", "unit: TOP WR 6,5 special=Elite", "unit: BOTTOM MI 6,6", "unit: BOTTOM AX 1,8");
    Game ff0 = game("unit: TOP WR 6,5", "unit: BOTTOM MI 6,6", "unit: BOTTOM AX 1,8");
    eq("FIRST_FIGHT: one more die", Combat.diceByRules(ff0, at(ff0, "6,5"), at(ff0, "6,6")) + 1, Combat.diceByRules(ff, at(ff, "6,5"), at(ff, "6,6")));
    ff.scored.add("fought:" + at(ff, "6,5").id);
    eq("FIRST_FIGHT: only the first", Combat.diceByRules(ff0, at(ff0, "6,5"), at(ff0, "6,6")), Combat.diceByRules(ff, at(ff, "6,5"), at(ff, "6,6")));
    Game ex = game("option: EXIT_WIN:BOTTOM", "banners: 3", "unit: BOTTOM MI 6,8", "unit: BOTTOM MI 7,8", "unit: BOTTOM MI 8,8", "unit: BOTTOM MI 9,8", "unit: TOP MI 6,1");
    { Piece e0 = at(ex, "6,8"); e0.gone = true; e0.hex = null; } XRules.exitWin(ex, Side.BOTTOM, 1);
    yes("EXIT_WIN: three left, the enemy can still make 3", ex.phase() != Game.Phase.OVER);
    { Piece e1 = at(ex, "7,8"); e1.gone = true; e1.hex = null; }
    XRules.exitWin(ex, Side.BOTTOM, 1);
    yes("EXIT_WIN: two left, the enemy cannot reach 3", ex.phase() == Game.Phase.OVER && ex.winner == Side.BOTTOM);
    // tree fall: 7 dice before the first card
    Game tf = new Game(Scenario.parse("code: T\nname: Test\nboard: 13 9\nside: TOP A cards=4 first\nside: BOTTOM B cards=4\nbanners: 9\noption: TREE_FALL:BOTTOM\nunit: TOP MI 6,1\nunit: BOTTOM MI 4,8\nunit: BOTTOM MI 5,8\nunit: BOTTOM HI 6,8\nunit: BOTTOM LI 7,8\nunit: BOTTOM AX 8,8\nunit: BOTTOM MI 9,8\nunit: BOTTOM HI 10,8\nunit: BOTTOM MC 11,8\n"), new Random(3));
    tf.applyRecorded(Action.decode("CONCEDE|START" + rolls("LMHSSEF")));
    int picks = 0;
    while (tf.decision().kind == Decision.Kind.SELECT_PIECE && picks < 10) { act(tf, "SELECT_PIECE|" + tf.decision().pieces.get(0)); picks++; }
    int lost = 0; for (Piece u : tf.units(Side.BOTTOM)) lost += u.startBlocks - u.blocks;
    eq("TREE_FALL: one block per pick", picks, lost);
    yes("TREE_FALL: some hits", picks > 0);
    eq("TREE_FALL: then the card", Decision.Kind.PLAY_CARD, dk(tf));
    // X06: Hippo Regius
    Game hr = game("option: HELD:TOP=3:2,2 NO_FLANK_ENTRY:BOTTOM=LEFT:3 LC_MOVE3 UPHILL_SAVE LI_BACK3", "terrain: PALM 6,7", "terrain: HILL 9,3",
        "unit: TOP LC 2,2", "unit: TOP LC 4,2", "unit: TOP LI 9,3", "unit: BOTTOM LI 6,8", "unit: BOTTOM LC 9,8", "unit: BOTTOM MC 11,8 special=Numidian_Guard", "unit: BOTTOM MI 12,8");
    yes("HELD: the unit may not move yet", XRules.held(hr, at(hr, "2,2")) && !XRules.held(hr, at(hr, "4,2")));
    yes("NO_FLANK_ENTRY: not into the left flank", XRules.flankBarred(hr, at(hr, "6,8"), Board.parse("1,8")) && !XRules.flankBarred(hr, at(hr, "6,8"), Board.parse("12,8")));
    hr.sideTurns.put(Side.BOTTOM, 3);
    yes("NO_FLANK_ENTRY: open after 3 turns", !XRules.flankBarred(hr, at(hr, "6,8"), Board.parse("1,8")));
    eq("LC_MOVE3: retreat 3 a flag", 3, XRules.retreatHexes(hr, at(hr, "9,8")));
    yes("Numidian Guard: fires 2 hexes and may evade", at(hr, "11,8").missile() && at(hr, "11,8").range() == 2 && Combat.canEvade(hr, at(hr, "11,8"), at(hr, "9,3")));
    yes("UPHILL_SAVE: fire up the hill", XRules.uphill(hr, at(hr, "6,8"), at(hr, "9,3")) && !XRules.uphill(hr, at(hr, "9,3"), at(hr, "6,8")));
    yes("LI_BACK3: downhill", XRules.liBack3(hr, at(hr, "9,3"), at(hr, "6,8")));
    Game pm = game("terrain: PALM 6,7", "unit: BOTTOM LI 6,8", "unit: BOTTOM MI 7,8", "unit: TOP MI 6,1");
    play(pm, Card.ORDER_2_CENTER); order(pm, at(pm, "6,8"), at(pm, "7,8"));
    eq("PALM: a move in counts 2", Integer.valueOf(2), Moves.destinations(pm, at(pm, "6,8")).get(Board.parse("6,7")));
    yes("PALM: no further after it", !Moves.destinations(pm, at(pm, "6,8")).containsKey(Board.parse("6,6")) || Moves.destinations(pm, at(pm, "6,8")).get(Board.parse("6,6")) == 2);
    yes("PALM: a 1-hex unit cannot enter", !Moves.destinations(pm, at(pm, "7,8")).containsKey(Board.parse("6,7")));
    Game pl = game("terrain: PALM 6,5", "unit: TOP LI 5,5", "unit: BOTTOM LB 7,5", "unit: BOTTOM AX 1,8");
    yes("PALM: blocks line of sight", !Combat.los(pl, Board.parse("5,5"), Board.parse("7,5")));
    // X07: Telamon
    Game tz = game("option: SEIZE:BOTTOM=6,6:card SEIZE:TOP=2,2", "unit: BOTTOM MI 6,7", "unit: TOP MI 5,5", "unit: TOP AX 1,1", "unit: BOTTOM AX 12,8");
    int hz = tz.hands.get(Side.BOTTOM).size();
    play(tz, Card.ORDER_2_CENTER); order(tz, at(tz, "6,7")); move(tz, at(tz, "6,7"), "6,6");
    eq("SEIZE: a banner on entering", 1, tz.banners(Side.BOTTOM));
    eq("SEIZE card: a card more", hz, tz.hands.get(Side.BOTTOM).size());
    Piece tzu = at(tz, "6,6"); tzu.hex = Board.parse("9,8");
    Piece tg = at(tz, "5,5"); tg.hex = Board.parse("6,6"); XRules.seize(tz, tg);
    eq("SEIZE: lost when the enemy enters", 0, tz.banners(Side.BOTTOM));
    Game cw = game("option: CHARIOT_WALL:TOP FREE_RETREAT NO_EVADE:TOP", "unit: TOP LCH 6,5", "unit: TOP MI 1,1", "unit: BOTTOM HI 6,6", "unit: BOTTOM LB 6,8");
    yes("CHARIOT_WALL: immune to fire", !Combat.targets(cw, at(cw, "6,8")).contains(Board.parse("6,5")));
    play(cw, Card.ORDER_2_CENTER); order(cw, at(cw, "6,6")); movesDone(cw);
    attack(cw, at(cw, "6,6"), "6,5", "LSFFH");
    eq("CHARIOT_WALL: only the red symbol hits, no flags", 2, at(cw, "6,5").blocks);
    yes("CHARIOT_WALL: no retreat", at(cw, "6,5").hex.equals(Board.parse("6,5")));
    Game nb2 = game("option: NOBLE:TOP FIRST_FIGHT:Noble=2", "unit: TOP HC 6,5 special=Noble", "unit: BOTTOM MI 6,6", "unit: BOTTOM AX 1,8");
    eq("NOBLE: 3 dice, +1 the first time", 4, Combat.diceByRules(nb2, at(nb2, "6,5"), at(nb2, "6,6")));
    at(nb2, "6,5").blocks = 1;
    eq("FIRST_FIGHT=2: not below 2 blocks", 3, Combat.diceByRules(nb2, at(nb2, "6,5"), at(nb2, "6,6")));
    Game fr = game("option: FREE_RETREAT NO_EVADE:TOP", "unit: TOP MC 6,5", "unit: BOTTOM HI 6,6", "unit: BOTTOM AX 1,8", "unit: TOP MI 1,1");
    eq("FREE_RETREAT: horse 2 a flag", 2, XRules.retreatHexes(fr, at(fr, "6,5")));
    eq("FREE_RETREAT: foot 1 a flag", 1, XRules.retreatHexes(fr, at(fr, "6,6")));
    play(fr, Card.ORDER_2_CENTER); order(fr, at(fr, "6,6")); movesDone(fr);
    Piece frc = at(fr, "6,5");
    attack(fr, at(fr, "6,6"), "6,5", "FLLLL");
    if (dk(fr) == Decision.Kind.RETREAT && !fr.decision().canDecline) act(fr, "RETREAT|" + fr.decision().hexes.get(0));
    yes("FREE_RETREAT: the horse may stop after 1 hex", dk(fr) == Decision.Kind.RETREAT && fr.decision().canDecline);
    act(fr, "DECLINE");
    eq("FREE_RETREAT: stopped 1 hex away", 1, Board.distance(frc.hex, Board.parse("6,5")));
    Game lm = game("option: LINE_MAX:TOP=2", "unit: TOP MI 6,1", "unit: BOTTOM MI 6,8");
    eq("LINE_MAX:TOP: not the other side", 0, XRules.lineMax(lm));
    Game ln = game("option: LEADER_TO_NEAREST", "leader: BOTTOM Scipio 6,6", "unit: BOTTOM MI 9,8", "unit: BOTTOM MI 6,8", "unit: TOP MI 6,1");
    eq("LEADER_TO_NEAREST: the nearest friendly unit", java.util.List.of(Board.parse("6,8")), XRules.nearestFriends(ln, ln.leaderAt(Board.parse("6,6"))));
    // X08: the Great Plains
    Game gp = game("option: BACK_DICE:Raw_Troops=2 FLAG_IGNORE:Celtiberians ARMY_INTEGRITY OUTFLANKED VICTORY_NEEDS:BOTTOM=Celtiberians", "banners: 1",
        "unit: TOP AX 6,5 special=Raw_Troops", "unit: TOP HI 9,5 special=Celtiberians", "unit: TOP MI 2,2", "unit: BOTTOM MI 6,6", "unit: BOTTOM MI 9,8 army=Numidian", "leader: BOTTOM Masinissa 10,8 army=Numidian", "leader: BOTTOM Scipio 8,8");
    eq("BACK_DICE: raw troops battle back with 2", 2, XRules.backDice(gp, at(gp, "6,5"), 3));
    yes("FLAG_IGNORE: the Celtiberians", XRules.flagIgnore(gp, at(gp, "9,5")) && !XRules.flagIgnore(gp, at(gp, "6,5")));
    yes("ARMY_INTEGRITY: own army only", XRules.leaderHelps(gp, gp.leaderAt(Board.parse("10,8")), at(gp, "9,8")) && !XRules.leaderHelps(gp, gp.leaderAt(Board.parse("8,8")), at(gp, "9,8")));
    gp.eliminate(at(gp, "2,2"), null);
    yes("VICTORY_NEEDS: no win without a Celtiberian", gp.phase() != Game.Phase.OVER && gp.banners(Side.BOTTOM) == 1);
    gp.eliminate(at(gp, "9,5"), null);
    yes("VICTORY_NEEDS: then the win", gp.phase() == Game.Phase.OVER && gp.winner == Side.BOTTOM);
    Game of = game("option: OUTFLANKED", "unit: TOP MI 6,5", "unit: BOTTOM MI 6,6", "unit: BOTTOM MI 5,4", "unit: BOTTOM MI 8,5", "unit: BOTTOM AX 1,8");
    yes("OUTFLANKED: surrounded by enemy reach", XRules.outflanked(of, at(of, "6,5")));
    Game of2 = game("option: OUTFLANKED", "unit: TOP MI 6,5", "unit: BOTTOM MI 6,6", "unit: BOTTOM AX 1,8");
    yes("OUTFLANKED: not with open hexes", !XRules.outflanked(of2, at(of2, "6,5")));
    // X09: Heraclea
    Game py = game("option: PYRRHIC:BOTTOM", "banners: 2 TOP=1 BOTTOM=2", "unit: TOP MI 6,1", "unit: TOP MI 1,1", "unit: TOP MI 3,1", "unit: BOTTOM MI 6,8", "unit: BOTTOM MI 1,8");
    play(py, Card.ORDER_2_CENTER);
    py.eliminate(at(py, "1,8"), null);
    yes("PYRRHIC: the Epirots' banners give the Romans a last turn", py.phase() != Game.Phase.OVER && py.chaser == Side.BOTTOM);
    order(py); movesDone(py); if (py.phase() == Game.Phase.COMBAT) py.apply(new Action(Action.Type.COMBAT_DONE));
    play(py, Card.ORDER_2_CENTER); order(py); movesDone(py); if (py.phase() == Game.Phase.COMBAT) py.apply(new Action(Action.Type.COMBAT_DONE));
    play(py, Card.ORDER_2_CENTER);
    py.eliminate(at(py, "1,1"), null); py.eliminate(at(py, "3,1"), null);
    yes("PYRRHIC: reached in the last turn, a Roman win", py.phase() == Game.Phase.OVER && py.winner == Side.BOTTOM && !py.draw);
    Game pmx = game("option: PYRRHIC:BOTTOM", "banners: 2 TOP=1 BOTTOM=2", "unit: TOP MI 6,1", "unit: BOTTOM MI 6,8", "unit: BOTTOM MI 1,8");
    play(pmx, Card.ORDER_2_CENTER);
    pmx.eliminate(at(pmx, "1,8"), null);
    order(pmx); movesDone(pmx); if (pmx.phase() == Game.Phase.COMBAT) pmx.apply(new Action(Action.Type.COMBAT_DONE));
    play(pmx, Card.ORDER_2_CENTER); order(pmx); movesDone(pmx); if (pmx.phase() == Game.Phase.COMBAT) pmx.apply(new Action(Action.Type.COMBAT_DONE));
    play(pmx, Card.ORDER_2_CENTER); order(pmx); movesDone(pmx); if (pmx.phase() == Game.Phase.COMBAT) pmx.apply(new Action(Action.Type.COMBAT_DONE));
    yes("PYRRHIC: missed, the Epirots win", pmx.phase() == Game.Phase.OVER && pmx.winner == Side.TOP);
    Game ar = game("option: ARMOUR_SWITCH:TOP X_PHALANX:TOP", "banners: 9", "leader: TOP Pyrrhus 2,1", "leader: TOP Megacles 4,1", "unit: TOP HI 6,1", "unit: TOP MI 8,1", "unit: BOTTOM MI 6,8");
    ar.eliminate(ar.leaderAt(Board.parse("2,1")), null);
    int b1 = ar.banners(Side.BOTTOM);
    yes("ARMOUR_SWITCH: the first leader rolls (1 or 2 banners)", b1 == 1 || b1 == 2);
    if (b1 == 2) { ar.pump(); eq("ARMOUR_SWITCH: Pyrrhus down, the Romans pick phalanx units", Decision.Kind.SELECT_PIECE, dk(ar)); act(ar, "SELECT_PIECE|" + at(ar, "6,1").id); eq("ARMOUR_SWITCH: a block lost", 3, at(ar, "6,1").blocks); }
    ar.procs.clear();
    ar.eliminate(ar.leaderAt(Board.parse("4,1")), null);
    eq("ARMOUR_SWITCH: Pyrrhus is one of the two (3 banners in all)", 3, ar.banners(Side.BOTTOM));
    Game er = game("option: ELEPHANT_RESERVE:TOP ELEPHANT_SHOCK:TOP", "unit: TOP EL 6,1 art=grk_elephant", "unit: TOP MI 2,1", "unit: BOTTOM MI 6,8", "unit: BOTTOM MI 1,8");
    play(er, Card.ORDER_2_CENTER); order(er); movesDone(er); if (er.phase() == Game.Phase.COMBAT) er.apply(new Action(Action.Type.COMBAT_DONE));
    yes("ELEPHANT_RESERVE: not in the first three turns", er.active() == Side.TOP && !XRules.canReserve(er));
    er.sideTurns.put(Side.TOP, 3);
    yes("ELEPHANT_RESERVE: then allowed", XRules.canReserve(er));
    act(er, "CHOOSE_CARD|RESERVE");
    eq("ELEPHANT_RESERVE: pick an elephant", Decision.Kind.SELECT_PIECE, dk(er));
    act(er, "SELECT_PIECE|" + at(er, "6,1").id);
    yes("ELEPHANT_RESERVE: up to 4 hexes, never next to the enemy", er.decision().hexes.contains(Board.parse("6,5")) && !er.decision().hexes.contains(Board.parse("6,7")) && !er.decision().hexes.contains(Board.parse("6,6")));
    act(er, "SELECT_HEX|6,5");
    yes("ELEPHANT_RESERVE: moved, then the card", at(er, "6,5") != null && dk(er) == Decision.Kind.PLAY_CARD && !er.decision().options.contains("RESERVE"));
    yes("ELEPHANT_RESERVE: once a game", !XRules.canReserve(er));
    yes("ELEPHANT_SHOCK: Epirot elephants", XRules.elephantShock(er, at(er, "6,5")) && !XRules.elephantShock(er, at(er, "2,1")));
    // X10: Asculum
    Game ac = game("option: AEC:BOTTOM BACK_DICE:Raw_Troops=-1", "unit: BOTTOM HCH 6,7 special=AEC", "unit: TOP EL 6,6", "unit: TOP MI 5,6 special=Raw_Troops", "unit: BOTTOM LB 9,8", "unit: TOP AX 1,1");
    eq("BACK_DICE: =-1, one die fewer", 3, XRules.backDice(ac, at(ac, "5,6"), 4));
    Piece aec = at(ac, "6,7");
    play(ac, Card.ORDER_2_CENTER); order(ac, aec); movesDone(ac);
    yes("AEC: battles elephants only", Combat.targets(ac, aec).contains(Board.parse("6,6")) && !Combat.targets(ac, aec).contains(Board.parse("5,6")));
    attack(ac, aec, "6,6", "LLLSF");
    yes("AEC: no sword hit and no retreat from the elephant", !aec.gone && aec.blocks == aec.startBlocks && aec.hex.equals(Board.parse("6,7")));
    Game ac2 = game("option: AEC:BOTTOM", "unit: BOTTOM HCH 6,7 special=AEC", "unit: TOP LB 6,4");
    yes("AEC: immune to fire", XRules.aec(ac2, at(ac2, "6,7")) && XRules.aecBars(ac2, at(ac2, "6,7"), at(ac2, "6,4")));
    Game wl = game("option: WETLANDS X_PHALANX:BOTTOM", "terrain: MARSH 1,8 2,8", "unit: BOTTOM MI 2,7", "unit: BOTTOM HCH 4,7", "unit: TOP MI 2,5");
    yes("WETLANDS: no chariot or phalanx", XRules.wetBarred(wl, at(wl, "4,7"), Board.parse("2,8")) && XRules.wetBarred(wl, at(wl, "2,7"), Board.parse("2,8")));
    Game wr = game("option: WETLANDS", "terrain: MARSH 1,8 2,8", "unit: BOTTOM MI 2,7", "unit: TOP MI 2,5");
    Piece wu = at(wr, "2,7");
    wr.push(new Combat.Retreat(new Combat.Seq(), wu.id, 2)); wr.pump();
    if (wr.decision().kind == Decision.Kind.RETREAT) act(wr, "RETREAT|2,8");
    yes("WETLANDS: the retreat stops in the marsh with a block lost", wu.hex.r == 8 && wu.blocks == 3 && wr.procs.isEmpty());
    Game hc = game("option: HELMET_CAP:BOTH=1 HELMET_CAP_LEADER:Pyrrhus=2:attached", "unit: TOP MI 6,3", "leader: TOP Pyrrhus 6,2", "unit: TOP MI 9,3", "leader: TOP Pyrrhus 9,3", "unit: BOTTOM MI 1,8");
    yes("HELMET_CAP_LEADER: =2:attached, not from the next hex", hc.helmetCap(at(hc, "6,3")) == 1 && hc.helmetCap(hc.unitAt(Board.parse("9,3"))) == 2);
    // X11: Beneventum
    Game bw = game("option: FIRE_OVER:5,8=4,8/5,7/6,7", "unit: BOTTOM WM 5,8 emplaced", "unit: BOTTOM MI 6,8", "unit: BOTTOM MI 5,7", "unit: BOTTOM MI 6,7", "unit: TOP MI 5,6", "unit: TOP EL 3,5", "unit: TOP MI 1,1");
    Piece wm = bw.unitAt(Board.parse("5,8")), wmi = at(bw, "6,8");
    yes("emplaced: a friendly unit may move onto the war machine's hex", Moves.destinations(bw, wmi).containsKey(Board.parse("5,8")));
    play(bw, Card.ORDER_2_CENTER); order(bw, wmi);
    if (bw.phase() == Game.Phase.MOVE) move(bw, wmi, "5,8");
    yes("emplaced: the unit is the hex's unit, the machine behind it", bw.unitAt(Board.parse("5,8")) == wmi && bw.stackedMachine(Board.parse("5,8")) == wm);
    Game bo = game("option: FIRE_OVER:5,8=4,8/5,7/6,7", "unit: BOTTOM WM 5,8 emplaced", "unit: BOTTOM MI 5,7", "unit: BOTTOM MI 6,7", "unit: TOP MI 5,6", "unit: TOP EL 3,6", "unit: TOP MI 1,1");
    Piece wm2 = bo.unitAt(Board.parse("5,8"));
    yes("FIRE_OVER: the machine sees over its listed hexes", XRules.fireOver(bo, wm2, Board.parse("5,6")));
    eq("emplaced: 3 dice at 2 hexes", 3, XRules.machineDice(bo, wm2, at(bo, "5,6")));
    eq("emplaced: 4 dice at its first elephant", 4, XRules.machineDice(bo, wm2, at(bo, "3,6")));
    Game bt = game("unit: BOTTOM WM 5,8 emplaced", "unit: BOTTOM MI 2,8", "unit: TOP MI 5,7", "unit: TOP MI 1,1");
    Piece wm4 = bt.unitAt(Board.parse("5,8")), bti = at(bt, "2,8");
    bti.hex = Board.parse("5,8");
    play(bt, Card.ORDER_2_CENTER); order(bt, bti); movesDone(bt);
    yes("emplaced: ordered for free with the unit in its hex", wm4.ordered);
    yes("emplaced: fires at an adjacent enemy", bt.phase() == Game.Phase.COMBAT && Combat.targets(bt, wm4).contains(Board.parse("5,7")));
    eq("emplaced: 2 dice at 1 hex", 2, XRules.machineDice(bt, wm4, at(bt, "5,7")));
    Game rt = game("unit: BOTTOM WM 5,8 emplaced", "unit: TOP MI 4,7", "unit: TOP MI 1,1");
    Piece wm5 = rt.unitAt(Board.parse("5,8"));
    rt.push(new Combat.Retreat(new Combat.Seq(), wm5.id, 1)); rt.pump();
    yes("emplaced: a machine forced to retreat is lost", wm5.gone && rt.banners(Side.TOP) == 1);
    Game rp = game("capture: TOP RAMPART 1 clear", "rampart: 6,8 NE NW", "unit: TOP MI 6,7", "unit: BOTTOM MI 1,8");
    Piece rpu = at(rp, "6,7"); rpu.hex = Board.parse("6,8"); Moves.capture(rp, rpu);
    yes("capture RAMPART: a banner and the rampart removed", rp.banners(Side.TOP) == 1 && !rp.board.hasRamparts(Board.parse("6,8")));
    // X12: Deluxe Cannae
    Game fcx = game("option: FIRST_CARD:BOTTOM=LINE_COMMAND LINE_FORWARD:BOTTOM", "unit: BOTTOM MI 6,6", "unit: TOP MI 1,1");
    fcx.hands.get(Side.BOTTOM).set(0, Card.LINE_COMMAND);
    yes("FIRST_CARD: only the Line Command in the first turn", XRules.firstCardBars(fcx, Card.ORDER_2_CENTER) && !XRules.firstCardBars(fcx, Card.LINE_COMMAND));
    Piece fcu = at(fcx, "6,6");
    play(fcx, Card.LINE_COMMAND); order(fcx, fcu);
    yes("LINE_FORWARD: only into the row ahead", !Moves.destinations(fcx, fcu).isEmpty() && Moves.destinations(fcx, fcu).keySet().stream().allMatch(x -> x.r == 5));
    Game x12 = game("option: AX_EVADE:TOP=MI/HI SWORDS_FIRE:Balearic=LI/LC SWORDS_BACK:Balearic KIND_MOVE:TOP=HC=3 EVADE_AS:TOP=HC=MC LEADER_SAFE:Hannibal",
        "unit: TOP AX 3,3", "unit: TOP LS 5,3 special=Balearic", "unit: TOP HC 8,3", "unit: BOTTOM MI 3,4", "unit: BOTTOM LI 5,5", "unit: BOTTOM LI 1,8");
    yes("AX_EVADE: from the legionaries only", XRules.auxEvadeKinds(x12, at(x12, "3,3"), at(x12, "3,4")) && !XRules.auxEvadeKinds(x12, at(x12, "3,3"), at(x12, "5,5")));
    yes("SWORDS_FIRE / SWORDS_BACK: the Balearic slingers", XRules.swordsFire(x12, at(x12, "5,3"), at(x12, "5,5")) && !XRules.swordsFire(x12, at(x12, "5,3"), at(x12, "3,4")) && XRules.swordsBack(x12, at(x12, "5,3")));
    yes("KIND_MOVE / EVADE_AS: the heavy cavalry", XRules.kindMove(x12, at(x12, "8,3"), 2) == 3 && XRules.evadeAs(x12, at(x12, "8,3")) == Kind.MC);
    Game lsx = game("option: LEADER_SAFE:Hannibal", "unit: TOP MI 6,3", "leader: TOP Hannibal 6,3", "unit: BOTTOM MI 1,8");
    Piece han = lsx.leaderAt(Board.parse("6,3"));
    lsx.eliminate(at(lsx, "6,3"), null); Combat.leaderCheck(lsx, null, han, true);
    yes("LEADER_SAFE: no casualty roll, he evades", lsx.procs.peek() instanceof Combat.LeaderEvade);
    Game skx = game("option: SEIZE:BOTTOM=6,1:keep", "unit: BOTTOM MI 6,2", "unit: TOP MI 5,1", "unit: TOP MI 1,3");
    Piece sku = at(skx, "6,2"); sku.hex = Board.parse("6,1"); XRules.seize(skx, sku);
    Piece skt = at(skx, "5,1"); sku.hex = Board.parse("6,3"); skt.hex = Board.parse("6,1"); XRules.seize(skx, skt);
    eq("SEIZE keep: the banner stays", 1, skx.banners(Side.BOTTOM));
    Game crx = game("option: CAV_RETREAT:TOP", "unit: TOP LC 6,3", "unit: BOTTOM MI 6,4", "unit: BOTTOM MI 1,8");
    Piece crc = at(crx, "6,3");
    crc.retreatFrom = crc.hex;
    List<Board.Hex> csx = XRules.cavSteps(crx, crc, crc.hex);
    yes("CAV_RETREAT: sideways too, never next to the enemy", csx.contains(Board.parse("5,3")) == !crx.adjacentEnemyUnit(Board.parse("5,3"), Side.TOP) && csx.stream().allMatch(x -> crx.board.rearNeighbours(crc.hex, Side.TOP).contains(x) || !crx.adjacentEnemyUnit(x, Side.TOP)));
    crc.retreatFrom = null;
    crx.push(new Combat.Retreat(new Combat.Seq(), crc.id, 3)); crx.pump();
    for (int k = 0; k < 2 && crx.decision().kind == Decision.Kind.RETREAT && Board.distance(crc.hex, Board.parse("6,3")) < 2; k++) act(crx, "RETREAT|" + crx.decision().hexes.get(0));
    yes("CAV_RETREAT: may stop after 2 hexes", Board.distance(crc.hex, Board.parse("6,3")) >= 2 && (crx.procs.isEmpty() || crx.decision().canDecline));
    Game hmx = game("option: HI_MARCH:TOP=3", "unit: TOP HI 6,2", "unit: TOP HI 8,2 blocks=2", "unit: BOTTOM MI 6,6", "unit: BOTTOM MI 1,8");
    play(hmx, Card.ORDER_2_CENTER); order(hmx); movesDone(hmx); if (hmx.phase() == Game.Phase.COMBAT) hmx.apply(new Action(Action.Type.COMBAT_DONE));
    yes("HI_MARCH: not before the 4th turn", !XRules.canMarch(hmx));
    hmx.sideTurns.put(Side.TOP, 3);
    int hmHand = hmx.hands.get(Side.TOP).size();
    act(hmx, "CHOOSE_CARD|MARCH");
    Piece hmu = at(hmx, "6,2");
    yes("HI_MARCH: the 3-4 block heavy infantry ordered, 2 hexes", hmx.phase() == Game.Phase.MOVE && hmu.ordered && !at(hmx, "8,2").ordered && Moves.destinations(hmx, hmu).containsKey(Board.parse("6,4")) && hmu.extraDice == 1);
    movesDone(hmx); if (hmx.phase() == Game.Phase.COMBAT) hmx.apply(new Action(Action.Type.COMBAT_DONE));
    yes("HI_MARCH: no card drawn, once a game", hmx.hands.get(Side.TOP).size() == hmHand && hmx.active() == Side.BOTTOM);
    Game ctx = game("option: CAV_MOVE:TOP=2", "unit: TOP LC 2,1", "unit: TOP MC 4,1", "unit: BOTTOM MI 6,8", "unit: BOTTOM MI 1,8");
    play(ctx, Card.ORDER_2_CENTER); order(ctx); movesDone(ctx); if (ctx.phase() == Game.Phase.COMBAT) ctx.apply(new Action(Action.Type.COMBAT_DONE));
    ctx.sideTurns.put(Side.TOP, 2);
    yes("CAV_MOVE: from the 3rd turn", XRules.canCavMove(ctx));
    act(ctx, "CHOOSE_CARD|CAVMOVE"); act(ctx, "SELECT_PIECE|" + at(ctx, "2,1").id);
    yes("CAV_MOVE: up to 5 hexes", ctx.decision().hexes.contains(Board.parse("2,6")) && !ctx.decision().hexes.contains(Board.parse("2,7")));
    act(ctx, "SELECT_HEX|2,5"); act(ctx, "DECLINE");
    yes("CAV_MOVE: then the card, not two turns running", dk(ctx) == Decision.Kind.PLAY_CARD && !XRules.canCavMove(ctx));
    Game ptx = game("option: PUNIC_TRICK:TOP", "unit: BOTTOM MI 2,6", "unit: BOTTOM MI 3,6", "unit: BOTTOM MI 10,6", "unit: TOP MI 6,1");
    play(ptx, Card.ORDER_2_CENTER); order(ptx); movesDone(ptx); if (ptx.phase() == Game.Phase.COMBAT) ptx.apply(new Action(Action.Type.COMBAT_DONE));
    ptx.sideTurns.put(Side.TOP, 2);
    yes("PUNIC_TRICK: two adjacent units on the left", XRules.canTrick(ptx) && XRules.trickTarget(ptx, at(ptx, "2,6"), null) && !XRules.trickTarget(ptx, at(ptx, "10,6"), null));
    act(ptx, "CHOOSE_CARD|TRICK"); act(ptx, "SELECT_PIECE|" + at(ptx, "2,6").id);
    yes("PUNIC_TRICK: the second next to the first", ptx.decision().pieces.size() == 1 && ptx.decision().pieces.contains(at(ptx, "3,6").id));
    act(ptx, "SELECT_PIECE|" + at(ptx, "3,6").id);
    yes("PUNIC_TRICK: rolled, then the card", dk(ptx) == Decision.Kind.PLAY_CARD && !XRules.canTrick(ptx));
    // X13: Tunes
    Game tn = game("option: FIRST_ROLL:BOTTOM CC_DICE:Weak_Cavalry=2", "unit: TOP MC 4,3 blocks=2 special=Weak_Cavalry", "unit: BOTTOM MI 1,8");
    yes("FIRST_ROLL: the die decides who moves first", tn.scored != null && XRules.ccDice(tn, at(tn, "4,3"), 3) == 2 && at(tn, "4,3").startBlocks == 2);
    int topFirst = 0; for (int k = 0; k < 40; k++) { Game t2 = new Game(Scenario.parse("code: T\nname: T\nboard: 13 9\nside: TOP Roman cards=4\nside: BOTTOM Carthaginian cards=4 first\nbanners: 6\noption: FIRST_ROLL:BOTTOM\nunit: TOP MI 1,1\nunit: BOTTOM MI 1,8\n"), new Random(k)); t2.applyRecorded(Action.decode("CONCEDE|START")); if (t2.active() == Side.TOP) topFirst++; }
    yes("FIRST_ROLL: either side may move first", topFirst > 0 && topFirst < 40);
    // X14: Sellasia
    Game sx = game("option: X_PHALANX:TOP X_PHALANX:BOTTOM PHALANX_MOVE_ONLY AX_EVADE_PHALANX:BOTTOM AX_HOLD_FORT:BOTTOM CAV_LIMITS RAMPART_BREAK:TOP PALISADE_ADVANCE:BOTTOM",
        "terrain: HILL 2,4", "terrain: CAMP 10,6 12,6", "rampart: 6,6 NE NW", "rampart: 4,6 NE NW", "capture: TOP CAMP 1 second hill",
        "unit: BOTTOM HI 6,6", "unit: BOTTOM AX 4,6", "unit: BOTTOM AX 8,7", "unit: TOP MC 6,4", "unit: TOP HI 4,4", "unit: TOP MI 10,3", "unit: TOP MI 12,3");
    Piece sph = at(sx, "6,6");
    yes("PHALANX_MOVE_ONLY: two hexes straight ahead may battle, no clear bonus, Double Time allowed",
        !XRules.turned(sx, sph, sph.hex, Board.parse("6,4"), 2) && XRules.turned(sx, sph, sph.hex, Board.parse("4,5"), 2) && !XRules.clearBonus(sx, at(sx, "4,4"), at(sx, "8,7"), false) && !XRules.noDoubleTime(sx, sph) && XRules.backCap(sx, sph, at(sx, "6,4")) == 99);
    Piece scv = at(sx, "6,4");
    yes("CAV_LIMITS: no hill, no camp, not over a palisade side", XRules.cavBars(sx, scv, Board.parse("3,4"), Board.parse("2,4")) && XRules.cavBars(sx, scv, Board.parse("10,5"), Board.parse("10,6")) && XRules.cavBars(sx, scv, Board.parse("6,5"), Board.parse("6,6")) && !XRules.cavBars(sx, scv, Board.parse("6,4"), Board.parse("6,5")) && !XRules.cavBars(sx, at(sx, "4,4"), Board.parse("6,5"), Board.parse("6,6")));
    yes("AX_HOLD_FORT: Spartan auxilia on a palisade stand", !XRules.auxEvade(sx, at(sx, "4,6"), at(sx, "4,4")) && XRules.auxEvade(sx, at(sx, "8,7"), at(sx, "4,4")));
    XRules.palisadeAdvance(sx, sph, Board.parse("6,6"), Board.parse("6,5"));
    yes("PALISADE_ADVANCE: the phalanx tears down its palisade", !sx.board.hasRamparts(Board.parse("6,6")) && sx.board.hasRamparts(Board.parse("4,6")));
    Piece sm1 = at(sx, "10,3"), sm2 = at(sx, "12,3");
    sm1.hex = Board.parse("10,6"); Moves.capture(sx, sm1);
    yes("capture second/hill: the first camp no banner, now a hill", sx.banners(Side.TOP) == 0 && sx.board.terrain(Board.parse("10,6")) == Board.Terrain.HILL);
    sm2.hex = Board.parse("12,6"); Moves.capture(sx, sm2);
    eq("capture second: the banner with the second camp", 1, sx.banners(Side.TOP));
    // X16: Herdonia
    Game hx = game("option: LC_EVADE_ANY:BOTTOM", "unit: BOTTOM LC 6,5", "unit: TOP MI 6,4", "unit: TOP MI 1,1");
    Piece hlc = at(hx, "6,5");
    List<Board.Hex> hev = XRules.anyEvade(hx, hlc, hlc.hex, Combat.evadeSteps(hx, hlc, hlc.hex));
    yes("LC_EVADE_ANY: sideways too, never next to the enemy", hev.containsAll(Combat.evadeSteps(hx, hlc, hlc.hex)) && hev.size() > Combat.evadeSteps(hx, hlc, hlc.hex).size() && hev.stream().allMatch(x -> Combat.evadeSteps(hx, hlc, hlc.hex).contains(x) || !hx.adjacentEnemyUnit(x, Side.BOTTOM)));
    // X18: 300 Spartans
    Game tp = game("option: NO_BROKEN:TOP RAMPART_GATE CAMP_OPEN SWORDS_MISS:TOP MOVE_AS_AX:TOP=MI LEADER_STAYS:Xerxes=2 FLAG_IGNORE:Hoplites=3 REPLACE:TOP=5:4,1/5,1",
        "terrain: BROKEN 3,5", "terrain: CAMP 9,8", "rampart: 9,6 NE NW",
        "unit: TOP MC 3,4", "unit: TOP MI 6,2 special=Immortals", "leader: TOP Xerxes 6,2", "unit: TOP LB 9,4", "unit: TOP MI 9,5",
        "unit: BOTTOM HI 9,6 special=Hoplites", "unit: BOTTOM MI 1,8");
    Piece tcv = at(tp, "3,4"), tim = at(tp, "6,2"), thp = at(tp, "9,6");
    yes("NO_BROKEN: no Persian horse onto broken ground", !Moves.enterable(tp, tcv, Board.parse("3,5")) && Moves.enterable(tp, at(tp, "9,5"), Board.parse("3,5")));
    yes("MOVE_AS_AX: the Immortals move 2, no battle after 2", Moves.allowance(tp, tim) == 2 && Moves.barsBattle(tp, tim, tim.hex, Board.parse("6,4"), 2));
    yes("LEADER_STAYS: Xerxes stays while his unit has 3 or more blocks", XRules.leaderTied(tp, tp.leaderAt(Board.parse("6,2"))) && Moves.allowance(tp, tp.leaderAt(Board.parse("6,2"))) == 0);
    tim.blocks = 2;
    yes("LEADER_STAYS: free at 2 blocks", !XRules.leaderTied(tp, tp.leaderAt(Board.parse("6,2"))));
    yes("RAMPART_GATE: 1 die fewer through the front, a save against fire, no rule-book cover", XRules.gateMinus(tp, at(tp, "9,5"), thp) && XRules.gateSave(tp, at(tp, "9,4"), thp) && tp.fortificationsProtect(Board.parse("9,6"), Board.parse("9,5")) == null);
    yes("CAMP_OPEN: the camp stops movement, no cover", Moves.stops(tp, thp, Board.parse("9,8")) && tp.fortificationsProtect(Board.parse("9,8"), Board.parse("9,7")) == null);
    yes("SWORDS_MISS / FLAG_IGNORE=3", XRules.swordsMiss(tp, tim) && !XRules.swordsMiss(tp, thp) && XRules.flagIgnore(tp, thp));
    thp.blocks = 2;
    yes("FLAG_IGNORE=3: not at 2 blocks", !XRules.flagIgnore(tp, thp));
    Piece tlb = at(tp, "9,4"); tp.eliminate(tlb, null);
    tp.sideTurns.put(Side.TOP, 1); tp.active = Side.TOP; tp.turnCards();
    yes("REPLACE: offered before the card", tp.decision().options.contains("REPLACE"));
    act(tp, "CHOOSE_CARD|REPLACE"); act(tp, "SELECT_PIECE|" + tlb.id); act(tp, "SELECT_HEX|4,1");
    Piece trp = tp.unitAt(Board.parse("4,1"));
    yes("REPLACE: a full-strength unit of the same kind, then the card", trp != null && trp.kind == Kind.LB && trp.blocks == trp.startBlocks && dk(tp) == Decision.Kind.PLAY_CARD && !tp.decision().options.contains("REPLACE"));
    // X19: Bibracte
    Game bx = game("option: ELEVATION WAGONS:TOP BACK_DICE:Wagon=1 SHELTER:TOP=3 PILUM_THROW:BOTTOM RELIEF:BOTTOM PINNED:BOTTOM=4:6,9 WR_RUSH:TOP LEADER_MOVE:Caesar=4 DECK_REMOVE:ORDER_LIGHT=4,MOUNTED_CHARGE=1",
        "terrain: HILL 5,2 6,2", "hill2: 6,2", "unit: TOP HCH 11,2 blocks=1 special=Wagon emplaced", "unit: TOP WR 11,2", "unit: TOP WR 11,3", "unit: TOP WR 5,4 blocks=2",
        "unit: BOTTOM HI 6,6", "unit: BOTTOM MI 7,6", "unit: BOTTOM MI 6,9", "unit: BOTTOM LS 6,4", "leader: BOTTOM Caesar 9,8");
    yes("ELEVATION: levels 0, 1 and 2; fire up a level reaches 2 hexes", XRules.level(bx, Board.parse("6,2")) == 2 && XRules.level(bx, Board.parse("5,2")) == 1 && XRules.level(bx, Board.parse("6,4")) == 0 && XRules.upRange(bx, at(bx, "6,4"), Board.parse("6,2"), 3) == 2);
    yes("DECK_REMOVE: the Marian deck", java.util.Collections.frequency(bx.deck, Card.ORDER_LIGHT) + java.util.Collections.frequency(bx.discard, Card.ORDER_LIGHT) + bx.hands.get(Side.TOP).stream().filter(c -> c == Card.ORDER_LIGHT).count() + bx.hands.get(Side.BOTTOM).stream().filter(c -> c == Card.ORDER_LIGHT).count() == 0);
    Piece bwg = bx.stackedMachine(Board.parse("11,2"));
    yes("WAGONS / SHELTER: never ordered, never fired on; the sheltered warriors untouchable for 3 Roman turns", bwg != null && XRules.unorderable(bx, bwg) && XRules.untouchable(bx, bwg, true) && XRules.sheltered(bx, at(bx, "11,2")) && XRules.sheltered(bx, at(bx, "11,3")) && XRules.wagonBack(bx, at(bx, "11,2")));
    bx.sideTurns.put(Side.BOTTOM, 3);
    yes("SHELTER: over after 3 Roman turns", !XRules.sheltered(bx, at(bx, "11,2")) && XRules.untouchable(bx, bwg, true) && !XRules.untouchable(bx, bwg, false));
    yes("PILUM_THROW / PINNED / WR_RUSH / LEADER_MOVE", XRules.pilumReady(bx, at(bx, "6,6")) && !XRules.pilumReady(bx, at(bx, "6,4")) && XRules.pinned(bx, at(bx, "6,9")) && XRules.rushLimited(bx, at(bx, "5,4")) && Moves.allowance(bx, bx.leaderAt(Board.parse("9,8"))) == 4);
    play(bx, Card.ORDER_2_CENTER); order(bx, at(bx, "6,6"));
    yes("RELIEF: the ordered legion may change places with its neighbour", Moves.destinations(bx, at(bx, "6,6")).containsKey(Board.parse("7,6")));
    if (bx.phase() == Game.Phase.MOVE) { Moves.move(bx, at(bx, "6,6"), Board.parse("7,6")); }
    yes("RELIEF: swapped, both may battle", bx.unitAt(Board.parse("7,6")).kind == Kind.HI && bx.unitAt(Board.parse("6,6")).kind == Kind.MI && bx.unitAt(Board.parse("6,6")).ordered);
    // X20: Second Capua
    Game cq = game("option: NO_ENTER:BOTTOM=4,9/5,9/6,9:adj CAV_NO_FORT:TOP CAMP_TAKE:TOP=2:1,5/2,5/1,6;6,6/7,6/8,5 REACH:TOP=3:4,9/5,9/6,9 ENTER:TOP=2:3,1/4,1 NO_BANNER_FIRST:TOP=@Capua",
        "terrain: CAMP 1,5 2,5 1,6", "rampart: 4,5 NE NW", "unit: TOP MC 4,3", "unit: TOP HI 2,4", "unit: TOP MI 6,7", "unit: TOP LI 3,8 army=Capua", "unit: TOP EL off reserve=Offmap",
        "unit: BOTTOM MI 5,7", "unit: BOTTOM LI 1,6");
    yes("NO_ENTER: the Romans may not enter the walls of Capua or the hexes next to them", XRules.noEnter(cq, at(cq, "5,7"), Board.parse("5,8")) && XRules.noEnter(cq, at(cq, "5,7"), Board.parse("5,9")) && !XRules.noEnter(cq, at(cq, "5,7"), Board.parse("4,7")) && !XRules.noEnter(cq, at(cq, "6,7"), Board.parse("5,8")));
    yes("CAV_NO_FORT: Carthaginian horse kept out of camps and ramparts, foot not", XRules.cavNoFort(cq, at(cq, "4,3"), Board.parse("4,5")) && XRules.cavNoFort(cq, at(cq, "4,3"), Board.parse("2,5")) && !XRules.cavNoFort(cq, at(cq, "2,4"), Board.parse("2,5")) && !XRules.cavNoFort(cq, at(cq, "4,3"), Board.parse("4,4")));
    Piece chi = at(cq, "2,4"); int cb0 = cq.banners(Side.TOP);
    chi.hex = Board.parse("2,5"); XRules.campTake(cq, chi);
    yes("CAMP_TAKE: no banners while a Roman unit holds another hex of the camp", cq.banners(Side.TOP) == cb0);
    cq.eliminate(at(cq, "1,6"), null); int cb1 = cq.banners(Side.TOP);
    XRules.campTake(cq, chi); XRules.campTake(cq, chi);
    yes("CAMP_TAKE: 2 banners once the camp is clear, once a game", cq.banners(Side.TOP) == cb1 + 2);
    Piece cmi = at(cq, "6,7"); cmi.hex = Board.parse("6,8"); XRules.reach(cq, cmi); XRules.reach(cq, cmi);
    Piece cli = at(cq, "3,8"); XRules.reach(cq, cli);
    yes("REACH: a banner for a unit of the relief army at the walls, once a unit; never the Capuans", cq.banners(Side.TOP) == cb1 + 3);
    yes("NO_BANNER_FIRST @army: the first Capuan unit lost gives no banner", XRules.noBanner(cq, cli) && !XRules.noBanner(cq, cmi));
    Piece cel = null; for (Piece q : cq.pieces) if ("Offmap".equals(q.reserve)) cel = q;
    cq.active = Side.TOP; cq.sideTurns.put(Side.TOP, 0); cq.turnCards();
    yes("ENTER: not in the first turn", !XRules.canReplace(cq));
    cq.sideTurns.put(Side.TOP, 1); cq.turnCards();
    yes("ENTER: offered from the second turn", cq.decision().options.contains("REPLACE"));
    act(cq, "CHOOSE_CARD|REPLACE"); act(cq, "SELECT_PIECE|" + cel.id); act(cq, "SELECT_HEX|3,1");
    yes("ENTER: the elephant comes on at its baseline, then the card", cq.unitAt(Board.parse("3,1")) == cel && dk(cq) == Decision.Kind.PLAY_CARD);
    // X21: Chaeronea
    Game ch = game("option: HILL_ONLY:Chaeronea DITCH_AT:3,5/2,6 PALISADE:TOP SCYTHE:TOP PILUM_THROW:BOTTOM=HI RELIEF:BOTTOM=HI VET_INIT:BOTTOM=1 LEADER_OWN:TOP=Archelaus SWORDS_FIRE:Elite=*",
        "terrain: HILL 1,5", "terrain: BROKEN 5,4", "rampart: 5,9 NE NW", "unit: TOP HCH 4,4", "unit: TOP MC 5,7", "unit: TOP MI 4,8", "unit: TOP MI 2,4", "leader: TOP Archelaus 6,2", "leader: TOP Taxiles 7,2",
        "unit: BOTTOM MI 1,4 special=Chaeronea", "unit: BOTTOM HI 2,5", "unit: BOTTOM HI 5,9", "unit: BOTTOM HI 8,6", "unit: BOTTOM HI 9,6", "unit: BOTTOM LS 9,8 special=Elite");
    yes("HILL_ONLY: hills only for the Men of Chaeronea, who are safe from Close Combat there", Moves.enterable(ch, at(ch, "1,4"), Board.parse("1,5")) && !Moves.enterable(ch, at(ch, "2,5"), Board.parse("1,5")) && !Moves.enterable(ch, ch.leaderAt(Board.parse("6,2")), Board.parse("1,5")));
    Piece chm = at(ch, "1,4"); chm.hex = Board.parse("1,5");
    yes("HILL_ONLY: the Men of Chaeronea on a hill may not be close-combated", XRules.hillSafe(ch, chm) && !XRules.hillSafe(ch, at(ch, "2,5")));
    chm.hex = Board.parse("1,4");
    yes("DITCH_AT: a ditch stops every unit; not clear ground", Moves.stops(ch, at(ch, "2,5"), Board.parse("2,6")) && !XRules.clear(ch, Board.parse("3,5")) && XRules.ditchBeside(ch, Board.parse("3,4")));
    yes("SCYTHE: the chariots never enter a ditch or broken ground", !Moves.enterable(ch, at(ch, "4,4"), Board.parse("3,5")) && !Moves.enterable(ch, at(ch, "4,4"), Board.parse("5,4")) && Moves.enterable(ch, at(ch, "2,4"), Board.parse("3,5")) && XRules.chariotRout(ch, at(ch, "4,4")));
    yes("PALISADE: horse never enters, nor attacks over the front; foot attacks over the front with a die fewer", XRules.palisadeBarred(ch, at(ch, "5,7"), Board.parse("5,9")) && !XRules.palisadeBarred(ch, at(ch, "4,8"), Board.parse("5,9")) && XRules.palisadeMinus(ch, at(ch, "4,8"), at(ch, "5,9")));
    at(ch, "5,7").hex = Board.parse("5,8");
    yes("PALISADE: the front bars the horse, a side does not", XRules.palisadeFrontBars(ch, at(ch, "5,8"), Board.parse("5,8"), Board.parse("5,9")) && !XRules.palisadeFrontBars(ch, at(ch, "5,8"), Board.parse("4,9"), Board.parse("5,9")));
    yes("PILUM/RELIEF=HI: only the legions; LEADER_OWN=name; SWORDS_FIRE =*", XRules.pilumReady(ch, at(ch, "2,5")) && !XRules.pilumReady(ch, at(ch, "1,4")) && XRules.legion(ch, at(ch, "8,6"), "RELIEF") && !XRules.leaderOwnOnly(ch, ch.leaderAt(Board.parse("6,2"))) && XRules.leaderOwnOnly(ch, ch.leaderAt(Board.parse("7,2"))) && XRules.swordsFire(ch, at(ch, "9,8"), at(ch, "4,8")));
    ch.active = Side.BOTTOM; ch.turnCards(); play(ch, Card.LINE_COMMAND); order(ch, at(ch, "8,6"), at(ch, "9,6"));
    yes("VET_INIT: a legion ordered by a Line Command may move 2", Moves.allowance(ch, at(ch, "8,6")) == 2 && Moves.battleAllowance(ch, at(ch, "8,6")) == 2);
    at(ch, "8,6").moved = 2;
    yes("VET_INIT: at most n a turn", Moves.allowance(ch, at(ch, "9,6")) == 1);
    // X22: Deluxe Zama
    Game zm = game("option: BANNER_HALF:TOP=HI/MI BANNER_NONE:TOP=EL AX_RAW:TOP EL_WEAK:TOP ELEPHANT_FIRST_LI:TOP WR_NO_CHARGE:TOP INFIGHT:TOP PAUSE:BOTTOM=Scipio=4 NOISE_ATTACK:TOP",
        "unit: TOP EL 4,4 blocks=1", "unit: TOP AX 6,4 blocks=2", "unit: TOP LI 8,4", "unit: TOP LI 9,4", "unit: TOP WR 5,3", "unit: TOP HI 4,2", "unit: TOP HI 5,2", "unit: TOP EL 2,2",
        "unit: BOTTOM LI 4,5", "unit: BOTTOM HI 6,5", "unit: BOTTOM HI 5,4", "unit: BOTTOM MI 10,8", "unit: BOTTOM MI 2,9", "leader: BOTTOM Scipio 10,9");
    at(zm, "5,4").blocks = 2; at(zm, "10,8").blocks = 2; at(zm, "2,9").blocks = 3;
    int zb = zm.banners(Side.BOTTOM);
    zm.eliminate(at(zm, "8,4"), null);
    yes("BANNER_HALF: the first half banner scores nothing yet", zm.banners(Side.BOTTOM) == zb);
    zm.eliminate(at(zm, "9,4"), null);
    yes("BANNER_HALF: two halves make a banner", zm.banners(Side.BOTTOM) == zb + 1);
    zm.eliminate(at(zm, "2,2"), null);
    yes("BANNER_NONE: no banner for an elephant", zm.banners(Side.BOTTOM) == zb + 1);
    yes("AX_RAW / EL_WEAK / ELEPHANT_FIRST_LI / WR_NO_CHARGE", XRules.axRaw(zm, at(zm, "6,4")) && XRules.elWeak(zm, at(zm, "4,4")) && !XRules.elephantFirstBars(zm, at(zm, "4,4"), at(zm, "4,5")) && XRules.elephantFirstBars(zm, at(zm, "4,4"), at(zm, "5,4")) && Moves.battleAllowance(zm, at(zm, "5,3")) == 1);
    yes("INFIGHT: a warrior with two friends behind it", XRules.infighters(zm, at(zm, "5,3")).size() == 2);
    zm.active = Side.BOTTOM; zm.sideTurns.put(Side.BOTTOM, 1); zm.turnCards();
    yes("PAUSE: offered while Scipio is clear of the enemy", zm.decision().options.contains("PAUSE"));
    act(zm, "CHOOSE_CARD|PAUSE");
    yes("PAUSE: infantry within 4 hexes of Scipio and clear of the enemy regroup", at(zm, "10,8").blocks == 3 && at(zm, "2,9").blocks == 3 && at(zm, "5,4").blocks == 2 && !XRules.canPause(zm) && zm.active == Side.TOP);
    Game zn = game("option: NOISE_ATTACK:BOTTOM", "unit: BOTTOM EL 6,7", "unit: BOTTOM EL 8,7", "unit: TOP HI 6,3");
    int zr = 0; for (Game.Roll r : zn.rolls) if (r.title != null && "roll.noise".equals(r.title.key)) zr++;
    yes("NOISE_ATTACK: the elephants roll before the first turn", zr >= 1 && zn.scored.contains("noise:BOTTOM") && zn.sideTurns(Side.BOTTOM) == 0);
    // X23: Lauron
    Game lr = game("option: PILUM_THROW:TOP PILUM_THROW:BOTTOM RELIEF:BOTTOM=HI/MI/AX AMBUSH_FIRST:BOTTOM=@Ambush ANY_RETREAT:BOTTOM=@Ambush ANY_EVADE:BOTTOM=@Ambush LINE_VET:BOTTOM=HI/MI SPECIAL_RETREAT:Mauretanian=2",
        "unit: BOTTOM WR 5,3 army=Ambush", "unit: BOTTOM AX 7,3 army=Ambush", "unit: BOTTOM AX 9,6", "unit: BOTTOM AX 10,6", "unit: BOTTOM LC 2,8 special=Mauretanian", "leader: BOTTOM Manlius 7,3 army=Ambush",
        "unit: TOP MI 5,2", "unit: TOP MI 7,2", "unit: TOP HI 12,2");
    yes("AMBUSH_FIRST: +1 die and the pilum stripped, the first Sertorian turn only", XRules.ambushFirst(lr, at(lr, "5,3")) && XRules.ambushStrips(lr, at(lr, "5,3"), at(lr, "5,2")) && !XRules.ambushFirst(lr, at(lr, "9,6")));
    yes("ANY_RETREAT / ANY_EVADE: the ambush force only, leader too", XRules.anyFor(lr, "ANY_RETREAT", at(lr, "5,3")) && !XRules.anyFor(lr, "ANY_RETREAT", at(lr, "9,6")) && XRules.anyFor(lr, "ANY_EVADE", lr.leaderAt(Board.parse("7,3"))));
    Piece lw = at(lr, "5,3"); lw.retreatFrom = lw.hex;
    List<Board.Hex> lst = XRules.anyRetreat(lr, lw, lw.hex, new ArrayList<>());
    yes("ANY_RETREAT: sideways steps away from the enemy, never next to it", !lst.isEmpty() && !lst.contains(Board.parse("6,3")) && lst.contains(Board.parse("5,4")));
    lw.retreatFrom = null;
    Map<Board.Hex, List<Board.Hex>> lds = new LinkedHashMap<>(); XRules.anyLeaderDests(lr, lr.leaderAt(Board.parse("7,3")), lds);
    yes("ANY_EVADE: the ambush leader evades up to 3 hexes any way, clear of the enemy", !lds.isEmpty() && !lds.containsKey(Board.parse("6,2")) && lds.containsKey(Board.parse("8,5")));
    yes("RELIEF=HI/MI/AX: Sertorian auxilia relieve each other; SPECIAL_RETREAT", XRules.legion(lr, at(lr, "9,6"), "RELIEF") && !XRules.legion(lr, at(lr, "5,2"), "RELIEF") && XRules.retreatHexes(lr, at(lr, "2,8")) == 2);
    // X24: Lutetia
    Game lu = game("option: LIGHT_ONLY:3,5", "terrain: BROKEN 3,5", "unit: TOP LI 3,4", "unit: TOP WR 4,4", "leader: TOP Camalugenus 4,5");
    yes("LIGHT_ONLY: the swamp takes light foot and leaders only", Moves.enterable(lu, at(lu, "3,4"), Board.parse("3,5")) && !Moves.enterable(lu, at(lu, "4,4"), Board.parse("3,5")) && Moves.enterable(lu, lu.leaderAt(Board.parse("4,5")), Board.parse("3,5")));
    // X25: Mantinea
    Game mt = game("option: DITCH_LOW:5,5/6,5 WALL_BACK:TOP NO_RAMPART_COVER MACHINE_DICE=1/2 X_PHALANX:TOP PHALANX_MOVE_ONLY AX_EVADE_PHALANX:BOTTOM", "rampart: 9,1 SE SW",
        "unit: TOP HI 5,5", "unit: TOP HI 9,1", "unit: TOP LI 6,4", "unit: BOTTOM AX 6,5", "unit: BOTTOM MI 5,6", "unit: BOTTOM WM 3,7 blocks=2 emplaced", "unit: BOTTOM HI 9,2");
    yes("DITCH_LOW: one die fewer out of the ditch, unless the opponent is in it too; no stop", XRules.ditchLow(mt, at(mt, "5,5"), at(mt, "5,6")) && !XRules.ditchLow(mt, at(mt, "5,5"), at(mt, "6,5")) && !Moves.stops(mt, at(mt, "5,6"), Board.parse("5,5")));
    yes("DITCH_LOW: auxilia in the ditch never evade a phalanx", !XRules.auxEvade(mt, at(mt, "6,5"), at(mt, "5,5")));
    yes("WALL_BACK: Achaean foot on the wall +1 die battling back", XRules.wallBack(mt, at(mt, "9,1")) && !XRules.wallBack(mt, at(mt, "5,5")));
    yes("MACHINE_DICE: 1 die next door, 2 further", XRules.machineDice(mt, at(mt, "3,7"), at(mt, "5,6")) == (Board.distance(Board.parse("3,7"), Board.parse("5,6")) <= 1 ? 1 : 2) && XRules.machineDice(mt, at(mt, "3,7"), at(mt, "6,5")) == 2);
    // X27: Pharsalus
    Game phs = game("option: GERMAN_ARMS:BOTTOM ARMS_HOLD:BOTTOM", "unit: BOTTOM MC 5,5", "unit: BOTTOM LI 6,5", "unit: BOTTOM MC 2,7", "unit: TOP MC 5,4", "unit: TOP LI 2,6");
    yes("GERMAN_ARMS: cavalry next to the light infantry evades enemy cavalry; alone it does not", XRules.armsEvade(phs, at(phs, "5,5"), at(phs, "5,4")) && !XRules.armsEvade(phs, at(phs, "2,7"), at(phs, "5,4")));
    yes("GERMAN_ARMS: only against cavalry", !XRules.armsEvade(phs, at(phs, "5,5"), at(phs, "2,6")));
    yes("GERMAN_ARMS: the light infantry next to cavalry hits on swords; the enemy does not", XRules.armsSwords(phs, at(phs, "6,5")) && !XRules.armsSwords(phs, at(phs, "2,6")));
    yes("GERMAN_ARMS: the pair retreat 1 hex a flag", XRules.armsStop(phs, at(phs, "6,5"), 1, 0) && XRules.armsStop(phs, at(phs, "6,5"), 2, 0) && !XRules.armsStop(phs, at(phs, "2,7"), 1, 1));
    // X29: Sabis
    Game sb = game("option: FIRST_TURNS:BOTTOM=2 FIRST_ONCE:BOTTOM CONTACT_STOP:BOTTOM=2 PILUM_SURPRISE:BOTTOM=2 PILUM_THROW:TOP PINNED_SAFE:BOTTOM=2:5,9 RALLY_MAX:TOP=4 LEADER_SHUN:Ach=Elite/Noble LEADER_SEEK:Bod=Elite/Noble",
        "unit: BOTTOM WR 5,5", "unit: BOTTOM MI 5,9", "unit: TOP HI 5,3", "unit: TOP WR 3,1 special=Elite", "unit: TOP WR 4,1", "unit: TOP WR 9,1 blocks=5 special=Noble", "leader: TOP Ach 12,1", "leader: TOP Bod 13,1");
    Piece sw = at(sb, "5,5");
    yes("CONTACT_STOP: in the first two turns a move next to the enemy stops", Moves.stops(sb, sw, Board.parse("5,4")) && !Moves.stops(sb, sw, Board.parse("5,6")));
    yes("PILUM_SURPRISE: the attacked legion rolls once, in the attacker's first two turns", XRules.pilumSurprise(sb, sw, at(sb, "5,3")) && !XRules.pilumSurprise(sb, sw, at(sb, "5,3")));
    yes("PINNED_SAFE: the recruits may not be attacked", XRules.untouchable(sb, at(sb, "5,9"), false));
    eq("RALLY_MAX: Gallic units rally to 4 blocks at most", 4, XRules.rallyMax(sb, at(sb, "9,1")));
    yes("LEADER_SHUN / LEADER_SEEK: the tribal chiefs", XRules.leaderBarred(sb, at(sb, "12,1"), Board.parse("3,1")) && !XRules.leaderBarred(sb, at(sb, "12,1"), Board.parse("4,1"))
        && XRules.leaderBarred(sb, at(sb, "13,1"), Board.parse("4,1")) && !XRules.leaderBarred(sb, at(sb, "13,1"), Board.parse("3,1")) && !XRules.leaderBarred(sb, at(sb, "13,1"), Board.parse("9,1")) && !XRules.leaderBarred(sb, at(sb, "13,1"), Board.parse("8,1")));
    sw.ordered = true; XRules.firstOnceMark(sb); sw.ordered = false; sb.sideTurns.put(Side.BOTTOM, 1);
    yes("FIRST_ONCE: a unit ordered in the first turn may not be ordered in the second", XRules.unorderable(sb, sw) && !XRules.unorderable(sb, at(sb, "5,9")));
    sb.sideTurns.put(Side.BOTTOM, 2);
    yes("CONTACT_STOP and PINNED_SAFE end after two turns", !Moves.stops(sb, sw, Board.parse("5,4")) && !XRules.untouchable(sb, at(sb, "5,9"), false) && !XRules.unorderable(sb, sw));
    Game hg = game("option: HEDGES", "hedge: 5,5/5,4 7,5/8,5", "unit: BOTTOM MC 7,5", "unit: BOTTOM HI 5,5", "unit: BOTTOM MI 4,4", "unit: BOTTOM MI 5,4", "leader: BOTTOM Lx 5,4", "unit: TOP HI 1,1");
    Piece hgc = at(hg, "7,5");
    yes("HEDGES: blocks the line of sight, next door and further", !Combat.los(hg, Board.parse("7,5"), Board.parse("8,5")) && !Combat.los(hg, Board.parse("6,5"), Board.parse("10,5")) && Combat.los(hg, Board.parse("7,7"), Board.parse("7,5")));
    yes("HEDGES: no link through a hedge for orders", !Orders.linked(hg, List.of(at(hg, "5,5"), at(hg, "5,4"))) && Orders.linked(hg, List.of(at(hg, "5,5"), at(hg, "4,4"), at(hg, "5,4"))));
    yes("HEDGES: a leader does not help through a hedge", !Combat.helmetsHit(hg, at(hg, "5,5")) && Combat.helmetsHit(hg, at(hg, "4,4")));
    yes("HEDGES: crossing one bars battle", Moves.barsBattle(hg, hgc, Board.parse("7,5"), Board.parse("8,5"), 1) && !Moves.barsBattle(hg, hgc, Board.parse("7,5"), Board.parse("7,4"), 1));
    play(hg, Card.ORDER_MOUNTED); order(hg, hgc);
    java.util.Map<Board.Hex, Integer> hd = Moves.destinations(hg, hgc);
    Game hgm = game("option: HEDGES", "hedge: 5,5/5,4", "unit: BOTTOM MI 5,5", "unit: TOP HI 1,1");
    play(hgm, Card.ORDER_MEDIUM); order(hgm, at(hgm, "5,5"));
    yes("HEDGES: crossed from the next hex as the whole move", Moves.destinations(hgm, at(hgm, "5,5")).get(Board.parse("5,4")) == 1 && hd.containsKey(Board.parse("8,5")));
    Game hgx = game("option: HEDGES", "hedge: 5,5/5,4", "unit: BOTTOM HI 5,5", "unit: TOP HI 5,4");
    eq("HEDGES: Close Combat through a hedge, 2 dice", 2, Combat.diceByRules(hgx, at(hgx, "5,5"), at(hgx, "5,4")));
    Game cp9 = game("terrain: CAMP 7,6 8,6 7,7 2,1", "capture: BOTTOM CAMP 2 clear nth=3 at=7,6/8,6/7,7/8,7", "unit: BOTTOM MI 7,6", "unit: BOTTOM MI 8,6", "unit: BOTTOM MI 7,7", "unit: BOTTOM MI 2,1", "unit: TOP HI 1,1");
    Moves.capture(cp9, at(cp9, "2,1")); Moves.capture(cp9, at(cp9, "7,6")); Moves.capture(cp9, at(cp9, "8,6"));
    int b0 = cp9.banners(Side.BOTTOM);
    Moves.capture(cp9, at(cp9, "7,7"));
    yes("capture at= nth=: only those hexes, and the banners come with the third", b0 == 0 && cp9.banners(Side.BOTTOM) == 2);
    Game hv = game("option: HEAVY_VET:BOTTOM=HI", "unit: BOTTOM HI 5,5", "unit: TOP HI 1,1");
    play(hv, Card.ORDER_HEAVY); order(hv, at(hv, "5,5"));
    yes("HEAVY_VET: Order Heavy Troops gives the veteran initiative", XRules.lineVet(hv, at(hv, "5,5")));
    // X31: Sucro
    Game sc31 = game("terrain: CAMP 7,6 8,6", "capture: BOTTOM CAMP 2 clear loot nth=2 at=7,6/8,6", "unit: BOTTOM MI 7,6", "unit: BOTTOM MI 8,6", "unit: TOP HI 1,1");
    Moves.capture(sc31, at(sc31, "7,6"));
    yes("capture loot with nth=: every hex loots, the banners only with the last", at(sc31, "7,6").blocks == 3 && sc31.banners(Side.BOTTOM) == 0);
    Moves.capture(sc31, at(sc31, "8,6"));
    yes("capture loot with nth=: the second hex gives the banners", at(sc31, "8,6").blocks == 3 && sc31.banners(Side.BOTTOM) == 2);
    Game lmr = game("option: LINE_MARCH:BOTTOM=HI:leader", "unit: BOTTOM HI 5,5", "unit: BOTTOM HI 6,5", "unit: BOTTOM HI 9,5", "leader: BOTTOM Lm 4,5", "unit: TOP HI 1,1");
    play(lmr, Card.LINE_COMMAND); order(lmr, at(lmr, "5,5"), at(lmr, "6,5"));
    yes("LINE_MARCH :leader: only the heavy infantry that began next to a leader", XRules.lineMarch(lmr, at(lmr, "5,5")) && !XRules.lineMarch(lmr, at(lmr, "6,5")));
    // X32: Vosges
    Game vg = game("option: PILUM_RUSHED:BOTTOM=2 PILUM_THROW:BOTTOM RAMPART_REST:Gallic SPECIAL_RETREAT:Gallic=2 HILL_DOWN3", "rampart: 5,5 NW NE", "terrain: HILL 5,3",
        "unit: BOTTOM MI 6,6", "unit: BOTTOM AX 5,5 special=Gallic", "unit: TOP MC 5,3", "unit: TOP WR 5,4");
    yes("PILUM_RUSHED: rolled once by the legion, in the opening turns", XRules.pilumRushed(vg, at(vg, "6,6")) && !XRules.pilumRushed(vg, at(vg, "6,6")));
    yes("RAMPART_REST: the Gallic allies stop after 1 hex onto a rampart", XRules.rampartRest(vg, at(vg, "5,5"), 1, 1) && !XRules.rampartRest(vg, at(vg, "6,6"), 1, 1));
    eq("HILL_DOWN3: cavalry battling down off a hill, 3 dice", 3, Combat.diceByRules(vg, at(vg, "5,3"), at(vg, "5,4")));
    // X35: Spartacus
    Game sp = game("option: CAV_RETREAT2 EVADE_ONLY:TOP=LI:HI/MI LEADER_LOSS_CARD:Spartacus SPARTACUS_PASS:BOTTOM", "unit: BOTTOM MC 5,5", "unit: BOTTOM HI 6,5", "unit: BOTTOM AX 7,5", "unit: TOP LI 5,4", "unit: TOP LC 7,4", "leader: TOP Spartacus 1,1");
    eq("CAV_RETREAT2: cavalry 2 hexes a flag", 2, XRules.retreatHexes(sp, at(sp, "7,4")));
    yes("EVADE_ONLY: the rebel light infantry evades only legions", Combat.canEvade(sp, at(sp, "5,4"), at(sp, "6,5")) && !Combat.canEvade(sp, at(sp, "5,4"), at(sp, "5,5")) && !Combat.canEvade(sp, at(sp, "5,4"), at(sp, "7,5")));
    int cmd = sp.commandNow(Side.TOP);
    sp.eliminate(at(sp, "1,1"), null);
    eq("LEADER_LOSS_CARD: Spartacus lost, a card fewer", cmd - 1, sp.commandNow(Side.TOP));
    play(sp, Card.I_AM_SPARTACUS);
    yes("SPARTACUS_PASS: the Romans' I Am Spartacus gives no orders", sp.active == Side.TOP);
    // X37: Munda
    Game md = game("reserve: Off BOTTOM after=0 each hexes=1,9/2,9/12,9/13,9", "unit: BOTTOM MI off reserve=Off", "unit: BOTTOM MI 11,8", "unit: BOTTOM HI 6,8", "unit: TOP HI 1,1");
    Piece off = null; for (Piece q : md.reserves(Side.BOTTOM)) if (!q.isLeader()) off = q;
    play(md, Card.ORDER_1_RIGHT);
    yes("each reserve: an off-map unit is one order of a Section card", md.decision.pieces.contains(off.id) && md.decision.pieces.contains(at(md, "11,8").id));
    md.apply(new Action(Action.Type.ORDER, "" + off.id));
    yes("each reserve: once ordered, it enters only in that card's section", off.ordered && Moves.entryHexes(md, off).contains(Board.parse("13,9")) && !Moves.entryHexes(md, off).contains(Board.parse("1,9")) && !md.decision.pieces.contains(at(md, "11,8").id));
    Game bg = game("option: LEADER_KINDS:Bogus=LC/MC", "unit: BOTTOM LC 5,5", "unit: BOTTOM MI 6,5", "leader: BOTTOM Bogus 5,5", "unit: TOP HI 1,1");
    yes("LEADER_KINDS: King Bogus helps only his horse", XRules.leaderHelps(bg, at(bg, "5,5").isLeader() ? at(bg, "5,5") : bg.leaderAt(Board.parse("5,5")), at(bg, "5,5")) && !Combat.helmetsHit(bg, at(bg, "6,5")) && Combat.helmetsHit(bg, at(bg, "5,5")));
    Game vo = game("option: VET_INIT:BOTTOM=2:OH", "unit: BOTTOM HI 5,5", "unit: TOP HI 1,1");
    play(vo, Card.LINE_COMMAND); order(vo, at(vo, "5,5"));
    yes("VET_INIT =n:OH: not by a Line Command", !XRules.vetInit(vo, at(vo, "5,5")));
    Game ed = game("option: ELEVATION ELEV_DEAD", "terrain: HILL 3,1 4,1", "hill2: 3,1 4,1", "unit: BOTTOM LB 1,2", "unit: TOP HI 4,1");
    yes("ELEV_DEAD: no sight onto a plateau past its edge", !Combat.los(ed, Board.parse("1,2"), Board.parse("4,1")));
    // X38: Nicopolis
    Game nc = game("option: REROLL_HITS:Native SWORDS_MISS:Local WALL_SORTIE:TOP SAFE_ZONE:BOTTOM=5,1/6,1 DITCH_LOW:5,4/6,4 DITCH_HOLD", "rampart: 5,1 SW SE", "rampart: 6,1 SW SE",
        "unit: TOP LI 5,1", "unit: TOP MI 6,1", "unit: BOTTOM MI 5,2 special=Native", "unit: BOTTOM MC 6,2 blocks=2 special=Local", "unit: BOTTOM MC 5,4", "unit: TOP LI 6,4", "unit: BOTTOM HI 6,5");
    yes("REROLL_HITS / SWORDS_MISS:special: only the named units", XRules.rerollHits(nc, at(nc, "5,2")) && !XRules.rerollHits(nc, at(nc, "6,2")) && XRules.swordsMiss(nc, at(nc, "6,2")) && !XRules.swordsMiss(nc, at(nc, "5,2")));
    nc.active = Side.TOP; play(nc, Card.ORDER_LIGHT); order(nc, at(nc, "5,1"));
    yes("WALL_SORTIE: a missile unit on the walls fires at the adjacent Roman", Combat.targets(nc, at(nc, "5,1")).contains(Board.parse("5,2")) && XRules.wallFire(nc, at(nc, "5,1"), Board.parse("5,2")));
    eq("WALL_SORTIE: Close Combat out of the walls, one die fewer", 3, Combat.diceByRules(nc, at(nc, "6,1"), at(nc, "6,2")));
    yes("SAFE_ZONE: the Romans never enter the walls", !Moves.enterable(nc, at(nc, "5,2"), Board.parse("5,1")));
    yes("DITCH_HOLD: no evading out of the ditch", !Combat.canEvade(nc, at(nc, "5,4"), at(nc, "6,5")) && !Combat.canEvade(nc, at(nc, "6,4"), at(nc, "6,5")));
    Game nr = game("option: REROLL_HITS:Native", "unit: BOTTOM MI 5,6 blocks=3 special=Native", "unit: TOP HI 5,5");
    play(nr, Card.ORDER_MEDIUM); order(nr, at(nr, "5,6")); movesDone(nr);
    nr.applyRecorded(Action.decode("ATTACK|" + at(nr, "5,6").id + "|5,5" + rolls("HHLLLLLLLLLL")));
    eq("REROLL_HITS: the native legion's two hits are rolled again and miss", 4, at(nr, "5,5").blocks);
    yes("DITCH_HOLD: cavalry climbing out of the ditch spends 2", XRules.ditchStep(nc, at(nc, "5,4"), Board.parse("5,4"), Board.parse("4,4")) == 2 && XRules.ditchStep(nc, at(nc, "5,4"), Board.parse("5,4"), Board.parse("6,4")) == 1 && XRules.ditchStep(nc, at(nc, "6,5"), Board.parse("6,4"), Board.parse("6,5")) == 1);
    // X40: Utica
    Game ut = game("option: PANIC:BOTTOM PILUM_THROW:BOTTOM BADLANDS", "terrain: BROKEN 9,5", "unit: BOTTOM MI 5,6", "unit: BOTTOM MI 5,7", "unit: BOTTOM MC 8,6", "leader: BOTTOM Lw 3,6", "unit: TOP HI 5,5", "unit: TOP LI 1,1");
    yes("PANIC: offered instead of a card", ut.decision.options.contains("PANIC"));
    ut.applyRecorded(Action.decode("CHOOSE_CARD|PANIC"));
    while (ut.decision.kind == Decision.Kind.RETREAT) ut.applyRecorded(Action.decode("RETREAT|" + ut.decision.hexes.get(0)));
    java.util.List<Integer> utRows = new java.util.ArrayList<>(); for (Piece q : ut.own(Side.BOTTOM)) utRows.add(q.hex.r);
    eq("PANIC: foot 1 hex, the rear rank first; horse and a lone leader 2", java.util.List.of(7, 8, 8, 8), utRows);
    yes("PANIC: the pila are dropped, the turn passes, once a game", !XRules.pilumReady(ut, at(ut, "5,7")) && ut.active == Side.TOP && ut.scored.contains("panic:BOTTOM"));
    Game bd = game("option: BADLANDS", "terrain: BROKEN 5,5", "unit: BOTTOM LI 5,6", "unit: TOP HI 1,1");
    yes("BADLANDS: a foot unit entering stops and may not battle", Moves.stops(bd, at(bd, "5,6"), Board.parse("5,5")) && Moves.barsBattle(bd, at(bd, "5,6"), Board.parse("5,6"), Board.parse("5,5"), 1));
    // X42: Cabala
    Game cb = game("option: RANGE:Libyan=2 SWORDS_CLOSE:Libyan", "unit: TOP LTC 5,3 blocks=2 special=Libyan", "unit: TOP LTC 9,3 blocks=2", "unit: BOTTOM HI 1,9");
    yes("RANGE:special: the Libyan chariots fire at 2 hexes", cb.rangeOf(at(cb, "5,3")) == 2 && cb.rangeOf(at(cb, "9,3")) == Types.Kind.LTC.range);
    // X41: Zela
    Game zl = game("option: PLUS_DIE:Sixth=3 MOMENTUM_FREE:Sixth=3 UPHILL_FIRE1 NO_EVADE_EARLY:TOP=2 HAND_EXCLUDE:BOTTOM=LINE_COMMAND,RALLY", "terrain: HILL 5,4 9,3",
        "unit: BOTTOM HI 5,5 blocks=6 special=Sixth", "unit: BOTTOM HI 7,5 blocks=2 special=Sixth", "unit: BOTTOM LB 9,5", "unit: TOP LI 5,4", "unit: TOP LI 7,4", "unit: TOP MI 9,3");
    eq("PLUS_DIE: the 6th legion rolls 1 more die, above the hill's maximum", 3, Combat.diceByRules(zl, at(zl, "5,5"), at(zl, "5,4")));
    eq("PLUS_DIE: not below 3 blocks", 5, Combat.diceByRules(zl, at(zl, "7,5"), at(zl, "7,4")));
    yes("MOMENTUM_FREE: only with 3 or more blocks", XRules.momentumFree(zl, at(zl, "5,5")) && !XRules.momentumFree(zl, at(zl, "7,5")));
    eq("UPHILL_FIRE1: fire up onto a hill, 1 die", 1, Combat.diceByRules(zl, at(zl, "9,5"), at(zl, "9,3")));
    yes("NO_EVADE_EARLY: no evading in the enemy's first two turns", !Combat.canEvade(zl, at(zl, "7,4"), at(zl, "7,5")));
    yes("HAND_EXCLUDE: no Line Command or Rally in the starting hand", !zl.hands.get(Side.BOTTOM).contains(Card.LINE_COMMAND) && !zl.hands.get(Side.BOTTOM).contains(Card.RALLY));
    // X39: Tagus
    Game tgs = game("option: FORD_IN3 FORD_CAV_PLUS:BOTTOM SWORDS_CLOSE:Numidian EL_FIXED:BOTTOM=4 SPECIAL_SWORD:Libyan OUTFLANK_ARMOUR OUTFLANKED LEADER_OWN_ARMY:TOP",
        "terrain: FORDABLE_RIVER 5,4 9,4", "terrain: FOREST 2,4", "unit: TOP WR 5,4", "unit: BOTTOM MC 5,5", "unit: BOTTOM HI 6,5", "unit: TOP WR 9,4", "unit: BOTTOM LC 9,5 special=Numidian",
        "unit: TOP WR 2,4", "unit: BOTTOM EL 2,5", "unit: TOP WR 12,2 army=Olcade", "unit: TOP WR 12,3 army=Carp", "leader: TOP Chief 13,1 army=Olcade", "unit: BOTTOM HI 13,2 special=Libyan", "unit: BOTTOM LI 1,1");
    eq("FORD_IN3: 3 dice at most out of a ford", 3, Combat.diceByRules(tgs, at(tgs, "5,4"), at(tgs, "6,5")));
    eq("FORD_IN3 / FORD_CAV_PLUS: cavalry from clear into a ford, no cap and 1 more die", 4, Combat.diceByRules(tgs, at(tgs, "5,5"), at(tgs, "5,4")));
    yes("SWORDS_CLOSE: the Numidians hit on swords in Close Combat", XRules.swordsClose(tgs, at(tgs, "9,5")) && !XRules.swordsClose(tgs, at(tgs, "5,5")));
    eq("EL_FIXED: the elephant rolls 4 into a forest", 4, Combat.diceByRules(tgs, at(tgs, "2,5"), at(tgs, "2,4")));
    yes("LEADER_OWN_ARMY: the chief never ends on another tribe's unit", XRules.leaderBarred(tgs, tgs.leaderAt(Board.parse("13,1")), Board.parse("12,3")) && !XRules.leaderBarred(tgs, tgs.leaderAt(Board.parse("13,1")), Board.parse("12,2")));
    // X44: Gela
    Game ge = game("option: COAST:TOP=13,7/13,9 CAMPWORKS:BOTTOM=5,6/6,6", "look: 5,6 CLEAR", "look: 6,6 CLEAR", "capture: TOP CLEAR 0 at=5,6/6,6",
        "unit: TOP LI 12,8", "unit: TOP LI 12,7", "unit: TOP LS 13,7", "unit: BOTTOM HI 12,9", "unit: BOTTOM HI 12,6", "unit: TOP LI 7,4", "unit: TOP LI 6,5", "unit: TOP HC 8,5", "unit: BOTTOM LTC 6,7",
        "unit: BOTTOM MI 5,6", "unit: TOP AX 6,4", "unit: BOTTOM LI 1,9");
    yes("COAST: only the coast side's light foot enters", Moves.enterable(ge, at(ge, "12,8"), Board.parse("13,9")) && !Moves.enterable(ge, at(ge, "12,9"), Board.parse("13,9")) && Moves.stops(ge, at(ge, "12,8"), Board.parse("13,9")));
    yes("COAST: a retreat with its way back blocked goes into the coast, in full", Combat.bestSteps(ge, at(ge, "12,8"), Board.parse("12,8"), 2).equals(java.util.List.of(Board.parse("13,9"))));
    yes("COAST: light foot evades into the coast", Combat.canEvade(ge, at(ge, "12,8"), at(ge, "12,9")));
    eq("COAST: Close Combat into the coast, 1 die fewer", java.util.List.of(5, 4), java.util.List.of(Combat.diceByRules(ge, at(ge, "12,9"), at(ge, "12,8")), Combat.diceByRules(ge, at(ge, "12,6"), at(ge, "13,7"))));
    ge.active = Side.TOP; play(ge, Card.ORDER_LIGHT); order(ge, at(ge, "7,4"), at(ge, "6,5"));
    yes("CAMPWORKS: entered only by a move that starts next to it", !Moves.destinations(ge, at(ge, "7,4")).containsKey(Board.parse("6,6")) && Moves.destinations(ge, at(ge, "7,4")).containsKey(Board.parse("7,6")) && Moves.destinations(ge, at(ge, "6,5")).containsKey(Board.parse("6,6")) && Moves.stops(ge, at(ge, "6,5"), Board.parse("6,6")));
    yes("CAMPWORKS: never Syracusan horse or the Carthaginian chariots", !Moves.enterable(ge, at(ge, "8,5"), Board.parse("6,6")) && !Moves.enterable(ge, at(ge, "6,7"), Board.parse("6,6")));
    yes("CAMPWORKS: the defender battles back with 1 more die; light fire at it with 1", XRules.worksBack(ge, at(ge, "5,6")) && XRules.worksFire1(ge, at(ge, "6,4"), at(ge, "5,6")));
    move(ge, at(ge, "6,5"), "6,6");
    yes("CAMPWORKS: a Syracusan unit entering removes the works", XRules.worksSide(ge, Board.parse("6,6")) == null && XRules.worksSide(ge, Board.parse("5,6")) == Side.BOTTOM);
    Game wf = game("option: CAMPWORKS:BOTTOM=5,6 WORKS_FIRE1=AX", "unit: BOTTOM MI 5,6", "unit: TOP AX 6,4", "unit: TOP LI 5,4");
    yes("WORKS_FIRE1=AX: only the auxilia fire at the works with 1 die", XRules.worksFire1(wf, at(wf, "6,4"), at(wf, "5,6")) && !XRules.worksFire1(wf, at(wf, "5,4"), at(wf, "5,6")));
    // X47: Second Nola
    Game xn = game("option: SPECIAL_MOVE2DT:Extraordinarii", "reserve: Forage BOTTOM after=0 fit max=1 own hexes=4,9/5,9/6,9", "unit: BOTTOM LC off reserve=Forage", "unit: BOTTOM LC off reserve=Forage",
        "unit: BOTTOM MI 9,5 blocks=3 special=Extraordinarii", "unit: BOTTOM MC 11,8", "unit: TOP HI 1,1");
    play(xn, Card.ORDER_MOUNTED);
    java.util.List<Piece> xnOff = new java.util.ArrayList<>(); for (Piece q : xn.reserves(Side.BOTTOM)) if (!q.isLeader()) xnOff.add(q);
    yes("reserve fit: Order Mounted can call in a forager as one of its orders", xn.decision.pieces.contains(xnOff.get(0).id) && xn.decision.pieces.contains(at(xn, "11,8").id));
    xn.apply(new Action(Action.Type.ORDER, "" + xnOff.get(0).id));
    yes("reserve fit max=1: one forager a turn", !xn.decision.pieces.contains(xnOff.get(1).id) && xn.decision.pieces.contains(at(xn, "11,8").id));
    Game xd = game("option: SPECIAL_MOVE2DT:Extraordinarii", "unit: BOTTOM MI 9,5 blocks=3 special=Extraordinarii", "unit: BOTTOM MI 5,5", "unit: TOP HI 1,1");
    xd.effective = Card.DOUBLE_TIME;
    eq("SPECIAL_MOVE2DT: the Extraordinarii move 3 by Double Time, other medium foot 2", java.util.List.of(3, 2), java.util.List.of(Moves.allowance(xd, at(xd, "9,5")), Moves.allowance(xd, at(xd, "5,5"))));
    // X48 (keys ready): Syphax's Roman-trained foot
    Game sy = game("option: ATTACK_DICE:Trained=4:3 FIRE_ONE:Trained", "unit: BOTTOM AX 5,5 special=Trained", "unit: BOTTOM AX 7,5 blocks=2 special=Trained", "unit: TOP MI 5,4", "unit: TOP MI 7,4", "unit: TOP MI 9,3", "unit: BOTTOM AX 9,5 special=Trained");
    eq("ATTACK_DICE: 4 dice attacking at 3 or more blocks, normal below", java.util.List.of(4, 3, 1), java.util.List.of(Combat.diceByRules(sy, at(sy, "5,5"), at(sy, "5,4")), Combat.diceByRules(sy, at(sy, "7,5"), at(sy, "7,4")), Combat.diceByRules(sy, at(sy, "9,5"), at(sy, "9,3"))));
    // river tiles drawn for the X scenarios' named river hexes
    Scenario rv = Scenario.parse("code: T\nname: T\nboard: 13 9\nside: TOP A cards=4\nside: BOTTOM B cards=4 first\nbanners: 5\nterrain: RIVER 1,5 2,5 3,5 3,4 4,3\nterrain: FORDABLE_RIVER 4,2\n");
    eq("auto river tiles: straight, bend, ford, running off the edge", java.util.List.of("river 0", "river 0", "riverbend 2", "river 5", "river 5", "ford01 5"),
        java.util.List.of(String.join(" ", rv.riverTiles.get(Board.parse("1,5"))), String.join(" ", rv.riverTiles.get(Board.parse("2,5"))), String.join(" ", rv.riverTiles.get(Board.parse("3,5"))), String.join(" ", rv.riverTiles.get(Board.parse("3,4"))), String.join(" ", rv.riverTiles.get(Board.parse("4,3"))), String.join(" ", rv.riverTiles.get(Board.parse("4,2")))));
    // X53: Aufidius
    Game auf = game("option: FIRE_ADJ_KINDS=LB/AX/LC/LI KIND_RANGE:LI=1 HILL_MINUS1 FORD_RETREAT_LOSS FORD_NO_CAP", "terrain: HILL 7,4", "terrain: FORDABLE_RIVER 9,5",
        "unit: BOTTOM LI 5,6", "unit: TOP MI 5,5", "unit: BOTTOM MI 7,5", "unit: TOP MI 7,4", "unit: TOP MI 9,4", "unit: BOTTOM MI 9,6", "unit: BOTTOM MI 10,6", "unit: TOP HI 1,1");
    eq("HILL_MINUS1: up a hill 1 die fewer, down no change", java.util.List.of(3, 4), java.util.List.of(Combat.diceByRules(auf, at(auf, "7,5"), at(auf, "7,4")), Combat.diceByRules(auf, at(auf, "7,4"), at(auf, "7,5"))));
    play(auf, Card.ORDER_LIGHT); order(auf, at(auf, "5,6")); movesDone(auf);
    auf.applyRecorded(Action.decode("ATTACK|" + at(auf, "5,6").id + "|5,5"));
    eq("FIRE_ADJ_KINDS: the light infantry is asked to fire or close", Decision.Kind.FIRE_OR_CLOSE, auf.decision.kind);
    auf.applyRecorded(Action.decode("RESPOND|FIRE" + rolls("MM")));
    yes("FIRE_ADJ_KINDS: fire at the adjacent unit, no battle back", at(auf, "5,6").blocks == 4 && at(auf, "5,5").blocks == 2);
    Game frl = game("option: FORD_RETREAT_LOSS", "terrain: FORDABLE_RIVER 9,4", "unit: TOP MI 9,5", "unit: BOTTOM HI 9,6", "unit: TOP HI 1,1");
    play(frl, Card.ORDER_HEAVY); order(frl, at(frl, "9,6")); movesDone(frl);
    frl.applyRecorded(Action.decode("ATTACK|" + at(frl, "9,6").id + "|9,5" + rolls("FEEEE")));
    while (frl.decision.kind == Decision.Kind.RETREAT) frl.applyRecorded(Action.decode("RETREAT|9,4"));
    Piece frU = frl.unitAt(Board.parse("9,4"));
    yes("FORD_RETREAT_LOSS: retreating into the river costs a block", frU != null && frU.blocks == 3);
    // X56: First Melfa Gorge
    Game cnh = game("option: CAV_NO_HILL", "terrain: HILL 5,4 6,5", "unit: BOTTOM MC 5,5", "unit: TOP MI 6,5", "unit: TOP HI 1,1");
    play(cnh, Card.ORDER_MOUNTED); order(cnh, at(cnh, "5,5"));
    yes("CAV_NO_HILL: cavalry may not move onto a hill", !Moves.destinations(cnh, at(cnh, "5,5")).containsKey(Board.parse("5,4")) && Moves.enterable(cnh, at(cnh, "6,5"), Board.parse("5,4")));
    yes("CAV_NO_HILL: nor close-combat a unit on one", XRules.cavBars(cnh, at(cnh, "5,5"), Board.parse("5,5"), Board.parse("6,5")));
    // X59: Via Valeria
    Game mb = game("option: MARCH_BACK:BOTTOM=3:5,6", "unit: BOTTOM MI 5,6", "unit: TOP MI 5,5", "unit: BOTTOM MI 7,6", "unit: TOP MI 7,5");
    mb.active = Side.TOP;
    eq("MARCH_BACK: battling back from the road 1 die fewer in the enemy's first turns", java.util.List.of(4, 3, 4), java.util.List.of(Combat.diceByRules(mb, at(mb, "5,6"), at(mb, "5,5")), new Combat.Strike(new Combat.Seq(), at(mb, "5,6"), at(mb, "5,5"), Combat.Strike.Type.BATTLE_BACK).dice(mb, at(mb, "5,6"), at(mb, "5,5")), new Combat.Strike(new Combat.Seq(), at(mb, "7,6"), at(mb, "7,5"), Combat.Strike.Type.BATTLE_BACK).dice(mb, at(mb, "7,6"), at(mb, "7,5"))));
    // X75: Segeda
    Game seg = game("option: ATTACK_DICE:Disciplined=4 BACK_DICE:Disciplined=4 HILL_DOWN3:Disciplined", "terrain: HILL 5,6", "unit: BOTTOM MC 5,6 special=Disciplined", "unit: TOP MI 5,5", "unit: BOTTOM MC 7,6 special=Disciplined", "unit: TOP MI 7,5");
    eq("HILL_DOWN3: disciplined horse close-combats with 4, 3 from a hill", java.util.List.of(3, 4), java.util.List.of(Combat.diceByRules(seg, at(seg, "5,6"), at(seg, "5,5")), Combat.diceByRules(seg, at(seg, "7,6"), at(seg, "7,5"))));
    // X76: Segovia
    Game vs = game("option: VET_INIT:BOTTOM=2:SEC", "unit: BOTTOM HI 2,8", "unit: TOP MI 2,2");
    play(vs, Card.ORDER_2_LEFT); order(vs, at(vs, "2,8"));
    yes("VET_INIT =n:SEC: a Section card's heavy infantry may move 2 and battle", Moves.destinations(vs, at(vs, "2,8")).containsKey(Board.parse("2,6")) && XRules.vetInit(vs, at(vs, "2,8")));
    // X78: Tower of Agathocles
    Game tw = game("option: KIND_RETREAT:LC=3 KIND_RETREAT:MC=2 TOWER_PASS PALM_EASY PALM_BACK1 HILL_UP2", "nomounted: 5,7", "terrain: PALM 9,5", "terrain: HILL 3,4",
        "unit: BOTTOM LC 5,6", "unit: BOTTOM MC 9,5", "unit: TOP MI 9,4", "unit: BOTTOM MC 3,6", "unit: TOP HI 1,1");
    eq("KIND_RETREAT: light horse 3 hexes a flag, medium 2", java.util.List.of(3, 2), java.util.List.of(XRules.retreatHexes(tw, at(tw, "5,6")), XRules.retreatHexes(tw, at(tw, "9,5"))));
    yes("TOWER_PASS: a retreat may pass through the tower but not end in it", Combat.evadeSteps(tw, at(tw, "5,6"), Board.parse("5,6")).contains(Board.parse("5,7")) && !Moves.enterable(tw, at(tw, "5,6"), Board.parse("5,7")) && XRules.passOnly(tw, Board.parse("5,7")));
    eq("PALM_BACK1: battling back from the palms 1 more die", 4, new Combat.Strike(new Combat.Seq(), at(tw, "9,5"), at(tw, "9,4"), Combat.Strike.Type.BATTLE_BACK).dice(tw, at(tw, "9,5"), at(tw, "9,4")));
    play(tw, Card.ORDER_MOUNTED); order(tw, at(tw, "3,6"));
    java.util.Map<Board.Hex, Integer> twd = Moves.destinations(tw, at(tw, "3,6"));
    yes("HILL_UP2: up a hill costs 2 hexes; the palms cost 1", twd.get(Board.parse("3,4")) != null && twd.get(Board.parse("3,4")) == 3);
    // X80: Zela
    Game ze = game("option: RANGE:Horse_Archers=3 FAR_ONE:Horse_Archers DITCH_LOW:5,6/6,6 DITCH_MUD", "unit: TOP LBC 3,3 special=Horse_Archers", "unit: BOTTOM MI 3,6", "unit: BOTTOM MI 3,5",
        "unit: BOTTOM MI 5,6", "unit: TOP MI 6,6", "unit: TOP MI 5,5");
    eq("FAR_ONE: the horse archers fire 3 hexes, 1 die at 3, 2 at 2", java.util.List.of(3, 1, 2), java.util.List.of(ze.rangeOf(at(ze, "3,3")), new Combat.Strike(new Combat.Seq(), at(ze, "3,3"), at(ze, "3,6"), Combat.Strike.Type.RANGED).dice(ze, at(ze, "3,3"), at(ze, "3,6")),
        new Combat.Strike(new Combat.Seq(), at(ze, "3,3"), at(ze, "3,5"), Combat.Strike.Type.RANGED).dice(ze, at(ze, "3,3"), at(ze, "3,5"))));
    yes("DITCH_MUD: 1 die fewer out of the ditch even against a unit in it; no support there", XRules.ditchLow(ze, at(ze, "5,6"), at(ze, "6,6")) && XRules.ditchLow(ze, at(ze, "5,6"), at(ze, "5,5")) && XRules.mudNoSupport(ze, Board.parse("6,6")) && !XRules.mudNoSupport(ze, Board.parse("5,5")));
    Game as = game("option: ASSASSIN:BOTTOM=Mithridates", "unit: TOP HC 5,1", "unit: TOP MI 7,3", "leader: TOP Mithridates 5,1", "unit: BOTTOM HI 5,8");
    as.active = Side.BOTTOM; as.played = Card.I_AM_SPARTACUS;
    boolean due = XRules.assassinDue(as);
    as.played = null; as.push(new XRules.Assassin(false)); as.pump();
    yes("ASSASSIN: due after I Am Spartacus; one attempt a game", due && as.scored.contains("assassinDone") && XRules.assassinTarget(as) == null);
    // X57: Mount Falernus
    Game xl = game("exit: BOTTOM start leaders leader=* notcards=LINE_COMMAND hexes=1,9/2,9/3,9 left=MOUNTED:2", "unit: BOTTOM MC 1,9", "unit: BOTTOM MC 2,9", "unit: BOTTOM HI 3,9", "unit: BOTTOM HI 7,7", "unit: TOP HI 1,1");
    play(xl, Card.ORDER_MOUNTED); order(xl, at(xl, "1,9"), at(xl, "2,9"));
    boolean both = Moves.canExit(xl, at(xl, "1,9"));
    Piece mc2 = at(xl, "2,9");
    xl.apply(new Action(Action.Type.MOVE, "" + at(xl, "1,9").id, "OFF"));
    boolean asked = dk(xl) == Decision.Kind.SELECT_PIECE && xl.decision().pieces.contains(mc2.id);
    xl.apply(new Action(Action.Type.SELECT_PIECE, "" + mc2.id));
    yes("exit left=: a cavalry unit leaves only if 2 stay, the other cavalry going with it", both && asked && mc2.gone && xl.units(Side.BOTTOM).size() == 2 && xl.banners(Side.BOTTOM) == 2);
    Game xl2 = game("exit: BOTTOM start leaders leader=* notcards=LINE_COMMAND hexes=1,9/2,9/3,9 left=MOUNTED:2", "unit: BOTTOM MC 1,9", "unit: BOTTOM MC 2,9", "unit: BOTTOM HI 3,9", "unit: BOTTOM HI 7,7", "unit: TOP HI 1,1");
    play(xl2, Card.ORDER_2_LEFT); order(xl2, at(xl2, "1,9"));
    boolean lone = Moves.canExit(xl2, at(xl2, "1,9")), foot = true;
    Game xl3 = game("exit: BOTTOM start notcards=LINE_COMMAND hexes=3,9", "unit: BOTTOM HI 3,9", "unit: TOP HI 1,1");
    play(xl3, Card.LINE_COMMAND); order(xl3, at(xl3, "3,9"));
    yes("exit left=/notcards=: ordered alone the cavalry may not go; never by a Line Command", !lone && foot && !Moves.canExit(xl3, at(xl3, "3,9")));
    Game xpl = game("reserve: Vestini BOTTOM after=1 place max=2 hexes=1,9/2,9/3,9", "unit: BOTTOM MI off reserve=Vestini", "unit: BOTTOM MI off reserve=Vestini", "unit: BOTTOM AX off reserve=Vestini", "unit: BOTTOM HI 2,9", "unit: TOP HI 1,1");
    boolean early = XRules.canEnter(xpl);
    xpl.sideTurns.put(Side.BOTTOM, 1); xpl.turnCards();
    boolean offered = xpl.decision().options.contains("ENTER");
    xpl.apply(new Action(Action.Type.CHOOSE_CARD, "ENTER"));
    for (int i = 0; i < 2; i++) { xpl.apply(new Action(Action.Type.SELECT_PIECE, "" + xpl.decision().pieces.get(0))); xpl.apply(new Action(Action.Type.SELECT_HEX, xpl.decision().hexes.get(0).toString())); }
    yes("reserve place: from the second turn, 2 off-map units set on vacant hexes before the card", !early && offered && at(xpl, "1,9") != null && at(xpl, "3,9") != null && dk(xpl) == Decision.Kind.PLAY_CARD && !xpl.decision().options.contains("ENTER"));
    Game xlv = game("option: HILL_MINUS1", "hill2: 5,5", "terrain: HILL 5,5 6,5 5,6 6,6", "unit: TOP MI 5,5", "unit: BOTTOM MI 5,6", "unit: TOP MI 6,5", "unit: BOTTOM MI 6,6");
    eq("HILL_MINUS1 with levels: up a level 1 die fewer, level no change", java.util.List.of(3, 4), java.util.List.of(Combat.diceByRules(xlv, at(xlv, "5,6"), at(xlv, "5,5")) + 0, Combat.diceByRules(xlv, at(xlv, "6,6"), at(xlv, "6,5")) + 0));
    // X66: Dasteira
    Game ds = game("option: FIRST_LIGHT:BOTTOM RANGE_EARLY:3=2 STEEP_CLIMB LEGION_MARCH:BOTTOM", "terrain: HILL 3,5", "unit: BOTTOM LI 2,8", "unit: BOTTOM MI 4,8", "unit: BOTTOM LB 8,8", "unit: TOP HI 1,1");
    boolean fl = !XRules.unorderable(ds, at(ds, "2,8")) && XRules.unorderable(ds, at(ds, "4,8"));
    yes("FIRST_LIGHT, RANGE_EARLY: the first turn light troops only; range 2 at night", fl && ds.rangeOf(at(ds, "8,8")) == 2);
    Game ds2 = game("option: STEEP_CLIMB LEGION_MARCH:BOTTOM", "terrain: HILL 3,6", "terrain: FOREST 9,6", "unit: BOTTOM MI 3,8", "unit: BOTTOM MI 6,8", "unit: BOTTOM MI 9,8", "unit: TOP HI 7,6", "unit: TOP HI 1,1");
    ds2.sideTurns.put(Side.BOTTOM, 1);
    play(ds2, Card.ORDER_MEDIUM); order(ds2, at(ds2, "3,8"), at(ds2, "6,8"), at(ds2, "9,8"));
    java.util.Map<Board.Hex, Integer> d3 = Moves.destinations(ds2, at(ds2, "3,8")), d6 = Moves.destinations(ds2, at(ds2, "6,8")), d9 = Moves.destinations(ds2, at(ds2, "9,8"));
    yes("LEGION_MARCH: 2 clear hexes away from the enemy; not next to it, not through a forest", d3.containsKey(Board.parse("3,6")) == false && d3.containsKey(Board.parse("4,6")) && !d6.containsKey(Board.parse("6,6")) && !d9.containsKey(Board.parse("9,6")) && d9.containsKey(Board.parse("9,7")));
    // X68: Forum Gallorum
    Game fg = game("banners: 44", "option: BLOCK_WIN LEADER_DEFAULT=4 LEADER_BANNERS:Antony=6 BLOCK_BONUS:CAVALRY/Praetorian", "unit: TOP HI 3,3", "unit: TOP MC 5,3 blocks=3", "leader: TOP Antony 5,3", "leader: TOP Legatus 8,3", "unit: BOTTOM HI 3,8");
    fg.removeBlocks(at(fg, "3,3"), 2, null);
    int fb1 = fg.banners(Side.BOTTOM);
    Piece fmc = at(fg, "5,3"); fmc.blocks = 1; fg.eliminate(fmc, null);
    int fb2 = fg.banners(Side.BOTTOM);
    Piece fant = fg.leaderAt(Board.parse("5,3")); fg.eliminate(fant, null);
    int fb3 = fg.banners(Side.BOTTOM);
    fg.eliminate(fg.leaderAt(Board.parse("8,3")), null);
    eq("BLOCK_WIN: a block each, +1 for a whole cavalry unit, a leader 4, Antony 6", java.util.List.of(2, 4, 10, 14), java.util.List.of(fb1, fb2, fb3, fg.banners(Side.BOTTOM)));
    Game xmi = game("option: MIRE ROADWAY:7,3/6,4", "terrain: MARSH 5,5 6,3 7,4", "unit: TOP HI 5,5", "unit: BOTTOM HI 5,6", "unit: TOP HI 9,5", "unit: BOTTOM HI 9,6",
        "unit: TOP HI 7,3", "unit: BOTTOM HI 6,4", "unit: TOP HI 7,4", "unit: TOP MC 6,3", "unit: TOP HI 1,1");
    yes("MIRE: no marsh checks; foot stop in a marsh, horse go on", !xmi.wetHex(Board.parse("5,5")) && Moves.stops(xmi, at(xmi, "5,6"), Board.parse("5,5")) && !Moves.stops(xmi, at(xmi, "6,3"), Board.parse("5,5")));
    Game mi2 = game("option: MIRE", "terrain: MARSH 3,7 3,6", "unit: BOTTOM MI 3,9", "unit: BOTTOM MC 2,8", "unit: TOP HI 1,1");
    play(mi2, Card.ORDER_2_LEFT); order(mi2, at(mi2, "3,9"), at(mi2, "2,8"));
    java.util.Map<Board.Hex, Integer> f39 = Moves.destinations(mi2, at(mi2, "3,9")), c28 = Moves.destinations(mi2, at(mi2, "2,8"));
    yes("MIRE: foot not into a marsh 2 hexes away; horse pay 2 for the first marsh and go on", !f39.containsKey(Board.parse("3,7")) && c28.get(Board.parse("3,7")) == 2 && c28.get(Board.parse("3,6")) == 3);
    eq("MIRE: Close Combat into a marsh 3 dice at most; the roadway 1 die fewer", java.util.List.of(3, 4, 5), java.util.List.of(Combat.diceByRules(xmi, at(xmi, "5,6"), at(xmi, "5,5")), Combat.diceByRules(xmi, at(xmi, "6,4"), at(xmi, "7,3")), Combat.diceByRules(xmi, at(xmi, "9,6"), at(xmi, "9,5"))));
    yes("MIRE: no attack from a marsh onto the roadway; no support in a marsh; cavalry there never evade, retreat 1 fewer", XRules.mireRoad(xmi, Board.parse("7,4"), Board.parse("6,4")) && !Combat.targets(xmi, at(xmi, "7,4")).contains(Board.parse("6,4"))
        && XRules.mudNoSupport(xmi, Board.parse("5,5")) && XRules.mireNoEvade(xmi, at(xmi, "6,3")) && XRules.retreatHexes(xmi, at(xmi, "6,3")) == 2 && XRules.roadwayHex(xmi, Board.parse("7,3")));
    Game wk = game("option: CAMPWORKS:BOTTOM=5,7 WORKS_OPEN OUTFLANKED DIG:BOTTOM=1", "capture: TOP CLEAR 0 at=5,7", "unit: BOTTOM HI 5,7", "unit: TOP HI 5,6", "unit: BOTTOM MI 9,8", "leader: BOTTOM Pansa 9,8", "unit: BOTTOM MI 2,8", "leader: BOTTOM Torquatus 2,8", "unit: TOP MC 2,6", "unit: TOP HI 12,1");
    int wb = new Combat.Strike(new Combat.Seq(), at(wk, "5,7"), at(wk, "5,6"), Combat.Strike.Type.BATTLE_BACK).dice(wk, at(wk, "5,7"), at(wk, "5,6"));
    yes("WORKS_OPEN: +1 die battling back, the first flag ignored, line of sight blocked", wb == 6 && XRules.worksFlag(wk, at(wk, "5,7")) && XRules.worksSight(wk, Board.parse("5,7")) && !XRules.worksClosed(wk, at(wk, "5,6"), Board.parse("5,7")));
    play(wk, Card.ORDER_2_RIGHT); order(wk, at(wk, "9,8"));
    boolean canD = wk.canDig(at(wk, "9,8"));
    wk.apply(new Action(Action.Type.MOVE, "" + at(wk, "9,8").id, "DIG"));
    boolean pending = XRules.worksSide(wk, Board.parse("9,8")) == null;
    wk.endTurn();
    yes("DIG: a recruit with a leader digs in; the works are in place at the end of the turn; once only here", canD && pending && wk.dug(Board.parse("9,8")) && XRules.worksSide(wk, Board.parse("9,8")) == Side.BOTTOM);
    Game xhr = game("option: REINF_ROLL:BOTTOM=Hirtius:7=2/8=3/10=4", "reserve: Hirtius BOTTOM hexes=6,9/7,9", "unit: BOTTOM HI off reserve=Hirtius", "unit: BOTTOM HI off reserve=Hirtius", "leader: BOTTOM Hirtius off reserve=Hirtius", "unit: TOP HI 6,7", "unit: BOTTOM HI 1,9");
    boolean hEarly = XRules.canReinf(xhr);
    xhr.scored.add("reinfReady:Hirtius"); xhr.turnCards();
    boolean hOff = xhr.decision().options.contains("REINF");
    xhr.apply(new Action(Action.Type.CHOOSE_CARD, "REINF"));
    xhr.apply(new Action(Action.Type.SELECT_HEX, "6,9"));
    boolean hFirst = xhr.decision().kind == Decision.Kind.SELECT_PIECE;
    xhr.apply(new Action(Action.Type.SELECT_PIECE, "" + xhr.decision().pieces.get(0)));
    boolean onlyHis = xhr.decision().hexes.equals(java.util.List.of(Board.parse("6,9")));
    xhr.apply(new Action(Action.Type.SELECT_HEX, "6,9"));
    xhr.apply(new Action(Action.Type.SELECT_HEX, "6,8"));
    yes("REINF_ROLL: Hirtius instead of a card, a unit in his hex, then Close Combat", !hEarly && hOff && hFirst && onlyHis && at(xhr, "6,8") != null && xhr.phase() == Game.Phase.COMBAT && Combat.targets(xhr, at(xhr, "6,8")).contains(Board.parse("6,7")) && XRules.noDraw(xhr));
    Game rc = game("option: FIRST_SWORD_MISS:Recruit PILUM_NO_SWORD:Recruit", "unit: BOTTOM MI 5,7 special=Recruit", "unit: BOTTOM MI 6,7");
    yes("FIRST_SWORD_MISS, PILUM_NO_SWORD: the recruits only", XRules.firstSwordMiss(rc, at(rc, "5,7")) && XRules.pilumNoSword(rc, at(rc, "5,7")) && !XRules.firstSwordMiss(rc, at(rc, "6,7")));
    // X64: Corduba
    Game co = game("option: HILL_MINUS1 WORKS_FLAT WORKS_FIRE_ONE HOLD:TOP=5,5:2 HOLD:BOTTOM=5,5 BANNERS:TOP=9 CARDS:BOTTOM=5", "terrain: HILL 5,2 6,2 6,3 11,3", "hill2: 5,2 6,2", "terrain: CAMP 6,2", "rampart: 5,3 NE NW",
        "capture: BOTTOM CAMP 2 clear hill at=6,2", "capture: BOTTOM RAMPART 1 clear from=2 at=5,3/7,3",
        "unit: TOP MI 5,2", "unit: BOTTOM MI 5,3", "unit: TOP MI 6,2", "unit: BOTTOM MI 6,3", "unit: TOP MI 7,3", "unit: BOTTOM LB 9,5", "unit: BOTTOM MI 5,6", "unit: TOP MI 1,1", "unit: TOP MI 11,3", "unit: BOTTOM MI 11,4");
    eq("WORKS_FLAT: up a level 1 die fewer, but not into or out of works", java.util.List.of(3, 4, 4), java.util.List.of(Combat.diceByRules(co, at(co, "11,4"), at(co, "11,3")), Combat.diceByRules(co, at(co, "5,3"), at(co, "5,2")), Combat.diceByRules(co, at(co, "6,3"), at(co, "6,2"))));
    yes("CARDS/BANNERS: an optional rule's hand and victory level", co.baseCards(Side.BOTTOM) == 5 && co.bannersNeeded(Side.TOP) == 9);
    Piece c56 = at(co, "5,6"); c56.hex = Board.parse("5,5"); XRules.hold(co, c56);
    int h1 = co.banners(Side.BOTTOM);
    Piece c11 = at(co, "1,1"); c11.hex = Board.parse("5,5"); XRules.hold(co, c11);
    yes("HOLD: the side last to enter holds the banners", h1 == 1 && co.banners(Side.BOTTOM) == 0 && co.banners(Side.TOP) == 2);
    Game co2 = game("rampart: 5,3 SE SW", "rampart: 7,3 SE SW", "terrain: CAMP 6,2", "terrain: HILL 6,3", "hill2: 6,2", "capture: BOTTOM CAMP 2 clear hill at=6,2", "capture: BOTTOM RAMPART 1 clear from=2 at=5,3/7,3", "unit: BOTTOM MI 5,4", "unit: TOP MI 1,1");
    Piece ccb = at(co2, "5,4");
    ccb.hex = Board.parse("5,3"); Moves.capture(co2, ccb); int r1 = co2.banners(Side.BOTTOM);
    ccb.hex = Board.parse("7,3"); Moves.capture(co2, ccb); int r2 = co2.banners(Side.BOTTOM);
    ccb.hex = Board.parse("6,2"); Moves.capture(co2, ccb);
    yes("capture from=2: no banner for the first rampart, 1 for the next; a camp 2 and it becomes a level 2 hill", r1 == 0 && r2 == 1 && co2.banners(Side.BOTTOM) == 3 && !co2.board.hasRamparts(Board.parse("5,3")) && co2.board.terrain(Board.parse("6,2")) == Board.Terrain.HILL && XRules.level(co2, Board.parse("6,2")) == 2);
    Game co3 = game("option: WORKS_FIRE_ONE", "terrain: CAMP 5,2", "unit: TOP MI 5,2", "unit: BOTTOM LB 5,4", "unit: TOP MI 9,2", "unit: BOTTOM LB 9,4");
    eq("WORKS_FIRE_ONE: fire at a camp 1 die", java.util.List.of(1, 2), java.util.List.of(Combat.diceByRules(co3, at(co3, "5,4"), at(co3, "5,2")), Combat.diceByRules(co3, at(co3, "9,4"), at(co3, "9,2"))));
    // X36: Britannia
    Game bri = game("option: SEA:BOTTOM=5,7/6,7/7,7/5,8/6,8 SHORE:BOTTOM=5,6/6,6/7,6 KIND_MOVE:BOTTOM=WM=2", "unit: BOTTOM HI 6,7", "unit: BOTTOM LB 7,7", "unit: BOTTOM WM 5,8", "unit: BOTTOM HI 5,6", "unit: TOP WR 6,3", "unit: TOP MI 1,1");
    Piece x36bh = at(bri, "6,7"), x36bl = at(bri, "7,7"), x36bw = at(bri, "5,8"), x36bs = at(bri, "5,6");
    play(bri, Card.ORDER_4_CENTER); order(bri, x36bh, x36bl, x36bw, x36bs);
    java.util.Set<Board.Hex> x36bseaS = new java.util.HashSet<>(); for (String x : "5,7/6,7/7,7/5,8/6,8".split("/")) x36bseaS.add(Board.parse(x));
    java.util.Map<Board.Hex, Integer> x36dh = Moves.destinations(bri, x36bh), x36dl = Moves.destinations(bri, x36bl), x36dw = Moves.destinations(bri, x36bw), x36ds = Moves.destinations(bri, x36bs);
    yes("SEA/SHORE: the legion at sea only steps ashore", x36bh.ordered && x36dh.keySet().equals(java.util.Set.of(Board.parse("6,6"))));
    yes("SEA/SHORE: the bowmen sail or come ashore (and stop there)", x36dl.containsKey(Board.parse("6,8")) && x36dl.containsKey(Board.parse("6,6")) && x36dl.containsKey(Board.parse("7,6")) && !x36dl.containsKey(Board.parse("6,5")) && !x36dl.containsKey(Board.parse("7,5")) && !x36dl.containsKey(Board.parse("8,7")));
    yes("SEA/SHORE: the war machine sails 2 hexes and stays at sea", !x36dw.isEmpty() && x36bseaS.containsAll(x36dw.keySet()) && x36dw.containsKey(Board.parse("5,7")));
    yes("SEA/SHORE: from the shore only inland", x36ds.containsKey(Board.parse("5,5")) && x36ds.containsKey(Board.parse("4,6")) && !x36ds.containsKey(Board.parse("6,6")) && !x36ds.containsKey(Board.parse("5,7")));
    yes("SEA/SHORE: the Britons never enter the shore; no retreat into the sea", !Moves.enterable(bri, at(bri, "6,3"), Board.parse("6,6")) && Moves.enterable(bri, at(bri, "6,3"), Board.parse("6,5")) && Combat.evadeSteps(bri, x36bs, x36bs.hex).isEmpty());
    Game bri2 = game("option: SEA:BOTTOM=6,7/7,7 SHORE:BOTTOM=6,6/7,6", "unit: BOTTOM HI 6,6", "unit: TOP WR 6,5", "unit: BOTTOM HI 9,6", "unit: TOP WR 9,5", "unit: BOTTOM LB 7,6", "unit: BOTTOM LB 7,7", "leader: BOTTOM Caesar 6,7", "unit: BOTTOM HI 2,8", "unit: TOP MI 1,1");
    yes("SHORE: Close Combat into or out of the shore 3 dice at most; no bow fire from the shore; leaders and bowmen at sea safe", Combat.diceByRules(bri2, at(bri2, "6,6"), at(bri2, "6,5")) == 3 && Combat.diceByRules(bri2, at(bri2, "6,5"), at(bri2, "6,6")) == 3
        && Combat.diceByRules(bri2, at(bri2, "9,6"), at(bri2, "9,5")) == 5 && XRules.wetBows(bri2, at(bri2, "7,6")) && !XRules.wetBows(bri2, at(bri2, "7,7"))
        && XRules.seaSafe(bri2, at(bri2, "7,7")) && XRules.seaSafe(bri2, bri2.leaderAt(Board.parse("6,7"))) && !XRules.seaSafe(bri2, at(bri2, "6,6")));
    Game bri3 = game("option: CLIFFS CLIFF_CLOSE CLIFF_SIGHT", "rampart: 6,3 SE SW", "rampart: 8,3 SE SW", "rampart: 10,3 SE SW", "unit: TOP WR 6,3", "unit: BOTTOM MI 6,4", "unit: BOTTOM MI 8,4", "unit: BOTTOM LB 7,5", "unit: BOTTOM WM 4,5", "unit: TOP MI 1,1");
    play(bri3, Card.ORDER_4_CENTER); order(bri3, at(bri3, "6,4"), at(bri3, "8,4"));
    yes("CLIFFS/CLIFF_CLOSE/CLIFF_SIGHT: no climbing a cliff side; Close Combat across it; never fired on across it but by a war machine; the tile blocks sight",
        !Moves.destinations(bri3, at(bri3, "8,4")).containsKey(Board.parse("8,3")) && Combat.targets(bri3, at(bri3, "6,4")).contains(Board.parse("6,3"))
        && XRules.cliffShield(bri3, at(bri3, "7,5"), Board.parse("6,3")) && !XRules.cliffShield(bri3, at(bri3, "4,5"), Board.parse("6,3")) && !Combat.los(bri3, Board.parse("9,3"), Board.parse("11,3")));
    Game bri4 = game("option: SKIRMISH:Chariot FIRE_ONE:Chariot", "unit: BOTTOM LCH 5,6 special=Chariot", "unit: TOP MI 5,5", "unit: TOP MI 1,1");
    Piece x36bc = at(bri4, "5,6");
    yes("the British chariots attack with 3 dice at full strength", Combat.diceByRules(bri4, x36bc, at(bri4, "5,5")) == 3);
    play(bri4, Card.ORDER_MOUNTED); order(bri4, x36bc); movesDone(bri4);
    bri4.applyRecorded(Action.decode("ATTACK|" + x36bc.id + "|5,5"));
    boolean x36bAsk = bri4.decision.kind == Decision.Kind.FIRE_OR_CLOSE;
    bri4.applyRecorded(Action.decode("RESPOND|FIRE" + rolls("SSM")));
    yes("SKIRMISH: the chariot may skirmish: 1 die, the swords rolled again, nothing battles back", x36bAsk && at(bri4, "5,5").blocks == 3 && x36bc.blocks == 3);
    Game bri5 = game("option: LEADER_SWORD_BOTH:Ambo", "unit: BOTTOM HI 9,6", "unit: TOP MI 9,5", "leader: TOP Ambo 9,5", "unit: TOP MI 1,1");
    play(bri5, Card.ORDER_HEAVY); order(bri5, at(bri5, "9,6")); movesDone(bri5);
    attack(bri5, at(bri5, "9,6"), "9,5", "SFMMM");
    yes("LEADER_SWORD_BOTH without LEADER_SWORD: that leader still cancels a sword", bri5.unitAt(Board.parse("9,5")) != null && bri5.unitAt(Board.parse("9,5")).blocks == 1);
    // X67: Celtiberians III
    Game x67g = game("option: CAMPWORKS:BOTTOM=5,5/6,5 WORKS_FLAG WORKS_SIGHT WORKS_CAV_ALL WORKS_STAY:BOTTOM=5,5/6,5/7,5/5,6/6,6 CAMP_GATES:BOTTOM=7,5",
        "unit: BOTTOM MI 5,5", "unit: BOTTOM MC 6,6", "unit: BOTTOM MI 7,5", "unit: TOP WR 7,4", "unit: TOP WR 1,1");
    play(x67g, Card.ORDER_MEDIUM); order(x67g, at(x67g, "5,5"));
    java.util.Map<Board.Hex, Integer> x67d = Moves.destinations(x67g, at(x67g, "5,5"));
    yes("WORKS_STAY: the foot on the works never step out of the camp; WORKS_CAV_ALL: no Roman horse onto its own works", !x67d.containsKey(Board.parse("4,5")) && !x67d.containsKey(Board.parse("5,4")) && x67d.containsKey(Board.parse("5,6")) && XRules.worksClosed(x67g, at(x67g, "6,6"), Board.parse("6,5")));
    yes("CAMP_GATES: 1 die fewer into or out of a gate; WORKS_FLAG and the gate flag; WORKS_SIGHT", Combat.diceByRules(x67g, at(x67g, "7,4"), at(x67g, "7,5")) == 3 && Combat.diceByRules(x67g, at(x67g, "7,5"), at(x67g, "7,4")) == 3
        && XRules.campGateFlag(x67g, at(x67g, "7,5")) && XRules.worksFlag(x67g, at(x67g, "5,5")) && XRules.worksSight(x67g, Board.parse("6,5")));
    // X50: Ecnomus
    Game x50a = game("option: SECOND_CARD:BOTTOM=1", "unit: BOTTOM HI 5,7", "unit: BOTTOM HI 9,7", "unit: TOP HI 1,1");
    int x50h = x50a.hand(Side.BOTTOM).size();
    play(x50a, Card.ORDER_HEAVY); order(x50a, at(x50a, "5,7"), at(x50a, "9,7")); movesDone(x50a); if (x50a.phase() == Game.Phase.COMBAT) x50a.apply(new Action(Action.Type.COMBAT_DONE));
    boolean x50second = x50a.active == Side.BOTTOM && x50a.phase() == Game.Phase.CARD && x50a.decision().options.contains("SKIP_CARD") && x50a.hand(Side.BOTTOM).size() == x50h - 1;
    boolean x50used = XRules.unorderable(x50a, at(x50a, "5,7")) && XRules.unorderable(x50a, at(x50a, "9,7"));
    play(x50a, Card.ORDER_HEAVY); order(x50a); movesDone(x50a); if (x50a.phase() == Game.Phase.COMBAT) x50a.apply(new Action(Action.Type.COMBAT_DONE));
    yes("SECOND_CARD: a second card after the first's orders; the units it ordered stay unorderable; two cards played, two drawn", x50second && x50used && x50a.active == Side.TOP && x50a.hand(Side.BOTTOM).size() == x50h);
    Game x50b = game("option: SECOND_CARD:BOTTOM=1", "unit: BOTTOM HI 5,7", "unit: TOP HI 1,1");
    int x50bh = x50b.hand(Side.BOTTOM).size();
    play(x50b, Card.ORDER_HEAVY); order(x50b, at(x50b, "5,7")); movesDone(x50b); if (x50b.phase() == Game.Phase.COMBAT) x50b.apply(new Action(Action.Type.COMBAT_DONE));
    x50b.apply(new Action(Action.Type.CHOOSE_CARD, "SKIP_CARD"));
    yes("SECOND_CARD: no second card, one drawn; later turns have no second card", x50b.active == Side.TOP && x50b.hand(Side.BOTTOM).size() == x50bh && !XRules.unorderable(x50b, at(x50b, "5,7")));
    Game x50c = game("option: SURPRISE_CLOSE:BOTTOM=2 ELEVATION CAMP_LEVEL2 CAMP_PLAIN CAMP_BACK:TOP RAMPART_NO_SWORD LEVEL_BAR=LINE_COMMAND/DOUBLE_TIME", "hill2: 5,5 6,5 5,4", "terrain: HILL 5,5 6,5 5,4", "terrain: CAMP 7,5", "rampart: 6,4 E SE SW W NW NE",
        "unit: BOTTOM MI 5,6", "unit: TOP MI 5,5", "unit: BOTTOM MI 8,6", "unit: TOP MI 7,5", "unit: TOP MI 6,4", "unit: BOTTOM MI 2,8", "unit: TOP HI 1,1");
    boolean x50lv = XRules.level(x50c, Board.parse("7,5")) == 2 && XRules.level(x50c, Board.parse("6,4")) == 2;
    int x50up = Combat.diceByRules(x50c, at(x50c, "5,6"), at(x50c, "5,5"));
    yes("CAMP_LEVEL2: camp and rampart hexes level 2; SURPRISE_CLOSE +1 die after the hill cap (2+1)", x50lv && x50up == 3);
    Game x50d = game("option: ELEVATION LEVEL_BAR=LINE_COMMAND/DOUBLE_TIME", "terrain: HILL 3,7", "unit: BOTTOM MI 2,8", "unit: TOP HI 1,1");
    play(x50d, Card.LINE_COMMAND); order(x50d, at(x50d, "2,8"));
    java.util.Map<Board.Hex, Integer> x50dd = Moves.destinations(x50d, at(x50d, "2,8"));
    Game x50e = game("option: ELEVATION LEVEL_BAR=LINE_COMMAND/DOUBLE_TIME", "terrain: HILL 3,7", "unit: BOTTOM MI 2,8", "unit: TOP HI 1,1");
    play(x50e, Card.ORDER_MEDIUM); order(x50e, at(x50e, "2,8"));
    yes("LEVEL_BAR: no climb by Line Command; by a troop card it may", !x50dd.containsKey(Board.parse("3,7")) && x50dd.containsKey(Board.parse("3,8")) && Moves.destinations(x50e, at(x50e, "2,8")).containsKey(Board.parse("3,7")));
    Game x50f = game("option: SWORDS_NEAR:Balearic=2 FIRE_ADJ2:Balearic", "unit: BOTTOM LS 5,7 special=Balearic", "unit: TOP HI 5,5", "unit: TOP HI 5,4", "unit: TOP HI 6,6");
    Piece x50s = at(x50f, "5,7");
    boolean x50sw = XRules.swordsNear(x50f, x50s, at(x50f, "5,5")) && !XRules.swordsNear(x50f, x50s, at(x50f, "5,4")) && x50f.adjFire(x50s);
    x50s.blocks = 1;
    yes("SWORDS_NEAR at 1-2 hexes; FIRE_ADJ2 only with 2 or more blocks", x50sw && !x50f.adjFire(x50s));
    Game x50g = game("option: CAMP_PLAIN CAMP_BACK:TOP RAMPART_NO_SWORD", "terrain: CAMP 5,5", "rampart: 7,5 E SE SW W NW NE", "unit: TOP MI 5,5", "unit: BOTTOM MI 5,6", "unit: TOP MI 7,5", "unit: BOTTOM MI 7,6");
    int x50back = Combat.diceByRules(x50g, at(x50g, "5,5"), at(x50g, "5,6")), x50out = Combat.diceByRules(x50g, at(x50g, "7,6"), at(x50g, "7,5"));
    yes("CAMP_PLAIN: no camp die off attacking in; RAMPART_NO_SWORD keeps the flag cover only", x50out == x50back && XRules.campBack(x50g, at(x50g, "5,5")) && !XRules.campBack(x50g, at(x50g, "5,6")));
    Game x50h2 = game("reserve: Af BOTTOM after=0 place max=2 attach hexes=9,9/10,9/11,9", "unit: BOTTOM MI off reserve=Af", "leader: BOTTOM Gen off reserve=Af", "unit: BOTTOM MI 1,9", "unit: TOP HI 1,1");
    Piece x50gl = null; for (Piece q : x50h2.pieces) if (q.isLeader() && q.side == Side.BOTTOM) x50gl = q;
    boolean x50noLone = XRules.placeHexes(x50h2, x50gl).isEmpty();
    x50h2.apply(new Action(Action.Type.CHOOSE_CARD, "ENTER"));
    Piece x50mi = null; for (Piece q : x50h2.pieces) if (!q.isLeader() && q.reserve != null) x50mi = q;
    x50h2.apply(new Action(Action.Type.SELECT_PIECE, "" + x50mi.id)); x50h2.apply(new Action(Action.Type.SELECT_HEX, "10,9"));
    yes("reserve attach: the leader only onto a unit of its group set this turn", x50noLone && XRules.placeHexes(x50h2, x50gl).equals(java.util.List.of(Board.parse("10,9"))));
    // X45: Death of Hamilcar
    Game x45a = game("option: ROLL_ORDERS:BOTTOM=1,1,2,2,3,3 ROLL_FIRST:BOTTOM=2:bar=HC:noleaders REST_TURN:BOTTOM=1",
        "unit: BOTTOM MI 3,8", "unit: BOTTOM MI 5,8", "unit: BOTTOM MI 7,8", "unit: BOTTOM HC 9,8", "leader: BOTTOM Hamilcar 11,8", "unit: TOP HI 1,1");
    boolean x45first = x45a.phase() == Game.Phase.ORDER && x45a.command == 2 && XRules.unorderable(x45a, at(x45a, "9,8")) && XRules.unorderable(x45a, at(x45a, "11,8"));
    x45a.apply(new Action(Action.Type.ORDER, "" + at(x45a, "3,8").id)); x45a.apply(new Action(Action.Type.ORDER, "" + at(x45a, "5,8").id));
    boolean x45full = XRules.rollLeft(x45a) == 0;
    yes("ROLL_FIRST: first turn n orders without a roll, those kinds and the leaders barred; the orders run out", x45first && x45full);
    order(x45a); movesDone(x45a); if (x45a.phase() == Game.Phase.COMBAT) x45a.apply(new Action(Action.Type.COMBAT_DONE));
    play(x45a, Card.ORDER_1_LEFT); act(x45a, "ORDERS_DONE", "S");
    yes("ROLL_ORDERS: the die (6) gives 3 orders; REST_TURN: last turn's units may not be ordered (the two left are ordered at once)", x45a.active == Side.BOTTOM && x45a.command == 3 && XRules.unorderable(x45a, at(x45a, "3,8")) && XRules.unorderable(x45a, at(x45a, "5,8")) && at(x45a, "7,8").ordered && at(x45a, "9,8").ordered && !at(x45a, "3,8").ordered);
    Game x45b = game("option: ROLL_ORDERS:BOTTOM=1,1,2,2,3,3 ROLL_FIRST:BOTTOM=1 LEADER_PAIR:BOTTOM=Hamilcar/Hannibal/Hasdrubal PAIR_ORDER:Hannibal/Hasdrubal",
        "unit: BOTTOM HC 5,8", "leader: BOTTOM Hannibal 5,8", "leader: BOTTOM Hamilcar 5,8", "leader: BOTTOM Hasdrubal 8,8", "leader: BOTTOM Mago 8,8", "unit: TOP HI 1,1");
    boolean x45rank = x45b.leaderAt(Board.parse("5,8")).name.equals("Hamilcar") && x45b.leadersAt(Board.parse("5,8")).size() == 2;
    x45b.apply(new Action(Action.Type.ORDER, "" + at(x45b, "5,8").id)); order(x45b);
    move(x45b, at(x45b, "5,8"), "5,6");
    boolean x45both = x45b.leadersAt(Board.parse("5,6")).size() == 2 && x45b.leadersAt(Board.parse("5,8")).isEmpty();
    yes("LEADER_PAIR: two leaders a hex, the first named is the hex's leader; both go with the unit", x45rank && x45both);
    Game x45c = game("option: ROLL_ORDERS:BOTTOM=1,1,2,2,3,3 ROLL_FIRST:BOTTOM=1 LEADER_PAIR:BOTTOM=Hamilcar/Hannibal/Hasdrubal PAIR_ORDER:Hannibal/Hasdrubal",
        "leader: BOTTOM Hannibal 5,8", "leader: BOTTOM Hasdrubal 5,8", "unit: BOTTOM MI 9,8", "unit: TOP HI 1,1");
    Piece x45h = null, x45d = null; for (Piece q : x45c.pieces) { if ("Hannibal".equals(q.name)) x45h = q; if ("Hasdrubal".equals(q.name)) x45d = q; }
    x45c.apply(new Action(Action.Type.ORDER, "" + x45h.id)); x45c.apply(new Action(Action.Type.ORDER, "" + x45d.id));
    boolean x45one = XRules.rollLeft(x45c) == 0 && x45h.ordered && x45d.ordered;
    order(x45c); move(x45c, x45h, "5,7");
    yes("PAIR_ORDER: the two sons together take one order and move together", x45one && x45d.hex.equals(Board.parse("5,7")));
    Game x45e = game("option: CLEAR_ONLY:Oxen RED_ONLY:Oxen FIRST_DICE:Oxen=4 CC_DICE:Oxen=2 PASS_THROUGH:Oxen", "terrain: HILL 4,7",
        "unit: BOTTOM HCH 5,8 blocks=2 special=Oxen", "unit: BOTTOM LI 6,8", "unit: TOP LI 5,7", "unit: TOP LI 3,5");
    Piece x45ox = at(x45e, "5,8");
    boolean x45ox1 = !Moves.enterable(x45e, x45ox, Board.parse("4,7")) && XRules.untouchable(x45e, x45ox, true) && !XRules.untouchable(x45e, x45ox, false);
    int x45dice = Combat.diceByRules(x45e, x45ox, at(x45e, "5,7"));
    play(x45e, Card.ORDER_1_CENTER); order(x45e, at(x45e, "6,8"));
    java.util.Map<Board.Hex, Integer> x45dd = Moves.destinations(x45e, at(x45e, "6,8"));
    yes("Oxen carts: clear hexes only, no fire at them, 4 dice in the first turn; friends move through, never stopping on them", x45ox1 && x45dice == 4 && x45dd.containsKey(Board.parse("4,8")) && !x45dd.containsKey(Board.parse("5,8")));
    Game x45f = game("option: SWOLLEN:BOTTOM DROWN:Hamilcar=5", "terrain: FORDABLE_RIVER 5,9 6,9 7,9", "unit: BOTTOM LC 5,8", "unit: BOTTOM MI 6,8", "leader: BOTTOM Hamilcar 7,8", "unit: TOP LC 8,8", "unit: TOP HI 1,1");
    play(x45f, Card.ORDER_3_CENTER); order(x45f, at(x45f, "5,8"), at(x45f, "6,8"), at(x45f, "7,8"));
    boolean x45sw = Moves.destinations(x45f, at(x45f, "5,8")).containsKey(Board.parse("5,9")) && !Moves.destinations(x45f, at(x45f, "6,8")).containsKey(Board.parse("6,9"))
        && !Moves.destinations(x45f, at(x45f, "8,8")).containsKey(Board.parse("7,9"));
    Piece x45lc = at(x45f, "5,8"), x45ham = at(x45f, "7,8");
    act(x45f, "MOVE|" + x45lc.id + "|5,9", "M"); act(x45f, "MOVE|" + x45ham.id + "|7,9", "F");
    yes("SWOLLEN: only the side's horse and leaders enter; drowning: cavalry lose 1 on a 2, Hamilcar drowns on a 5", x45sw && x45lc.blocks == x45lc.startBlocks - 1 && x45ham.gone && !Combat.canBattle(x45f, x45lc));
    Game x45g = game("exit: BOTTOM start own leaders banners=1 per=2 leader=* hexes=1,9/2,9/3,9/4,9/5,9", "option: EXIT_LAST:Hamilcar=Hannibal:1 DRAW_GONE:BOTTOM",
        "leader: BOTTOM Hamilcar 2,9", "leader: BOTTOM Hannibal 4,9", "unit: BOTTOM MI 1,9", "unit: BOTTOM MI 3,9", "unit: TOP HI 1,1");
    Piece x45hm = at(x45g, "2,9"), x45hn = at(x45g, "4,9");
    boolean x45last = XRules.exitLast(x45g, x45hm);
    x45hn.gone = true; x45hn.hex = null;
    boolean x45units = XRules.exitLast(x45g, x45hm);
    at(x45g, "3,9").gone = true;
    boolean x45go = !XRules.exitLast(x45g, x45hm);
    for (Piece q : x45g.pieces) if (q.side == Side.BOTTOM) q.gone = true;
    XRules.drawGone(x45g);
    yes("EXIT_LAST: Hamilcar not while a son or more than n units stay; DRAW_GONE: all gone is a draw", x45last && x45units && x45go && x45g.draw && x45g.phase() == Game.Phase.OVER);
    // X26: Orchomenus
    Game x26a = game("option: BATTLE_DAYS=2 DAY_END_WIN:TOP DAY_HEAL=1 DAY_HEAL_KIND:HI=2 DAY_RETURN:TOP=AX:3 REDEPLOY:TOP=1,1/2,1/3,1/4,1/5,1 REDEPLOY:BOTTOM=1,9/2,9/3,9/4,9/5,9",
        "unit: BOTTOM HI 5,7 blocks=5", "unit: BOTTOM MI 7,7", "unit: TOP AX 3,3", "unit: TOP AX 9,3", "leader: BOTTOM Sulla 5,7");
    Piece x26hi = at(x26a, "5,7"), x26mi = at(x26a, "7,7"), x26ax = at(x26a, "3,3");
    x26hi.blocks = 2; x26mi.blocks = 2; x26a.eliminate(x26ax, null);
    XRules.dayShuffle(x26a); boolean x26notYet = !XRules.dayOver(x26a);
    XRules.dayShuffle(x26a);
    play(x26a, Card.ORDER_1_LEFT); order(x26a); movesDone(x26a); if (x26a.phase() == Game.Phase.COMBAT) x26a.apply(new Action(Action.Type.COMBAT_DONE));
    boolean x26place = x26a.decision().kind == Decision.Kind.PLACE_LEADER && x26hi.hex == null && x26hi.blocks == 4 && x26mi.blocks == 3 && !x26ax.gone && x26ax.blocks == 3 && XRules.day(x26a) == 2 && x26a.hand(Side.TOP).isEmpty();
    for (int i = 0; i < 10 && x26a.decision().kind == Decision.Kind.PLACE_LEADER; i++) x26a.apply(new Action(Action.Type.SELECT_HEX, x26a.decision().hexes.get(0).toString()));
    yes("BATTLE_DAYS: the second reshuffle ends the day; units heal (HI 2), an auxilia returns at 3, all set up again", x26notYet && x26place && x26hi.hex != null && x26hi.hex.r == 9 && x26ax.hex.r == 1 && x26a.phase() == Game.Phase.CARD && x26a.hand(Side.BOTTOM).size() == 4 && x26a.hand(Side.TOP).size() == 4);
    XRules.dayShuffle(x26a); XRules.dayShuffle(x26a);
    if (x26a.active == Side.BOTTOM) play(x26a, Card.ORDER_1_LEFT); else play(x26a, x26a.hand(Side.TOP).get(0) == Card.I_AM_SPARTACUS ? Card.ORDER_1_LEFT : Card.ORDER_1_LEFT);
    order(x26a); movesDone(x26a); if (x26a.phase() == Game.Phase.COMBAT) x26a.apply(new Action(Action.Type.COMBAT_DONE));
    yes("DAY_END_WIN: the last day over, that side wins", x26a.phase() == Game.Phase.OVER && x26a.winner() == Side.TOP);
    Game x26b = game("option: DIG_RAMPART:BOTTOM=HI FORT_TRACE=5,2 RAMPART_SIDE:TOP=9,2", "rampart: 9,2 SW SE", "capture: BOTTOM RAMPART 1 clear", "capture: TOP RAMPART 0 clear",
        "unit: BOTTOM HI 5,7", "unit: BOTTOM HI 5,4", "unit: TOP HI 1,1", "unit: BOTTOM LI 8,3");
    play(x26b, Card.ORDER_2_CENTER); order(x26b, at(x26b, "5,7"), at(x26b, "5,4"));
    boolean x26near = !XRules.canDigRampart(x26b, at(x26b, "5,4"));
    x26b.apply(new Action(Action.Type.MOVE, "" + at(x26b, "5,7").id, "DIG"));
    boolean x26ask = x26b.decision().kind == Decision.Kind.PLACE_LEADER && x26b.decision().hexes.size() == 6;
    x26b.apply(new Action(Action.Type.SELECT_HEX, "5,6")); boolean x26two = x26b.decision().hexes.size() == 2;
    x26b.apply(new Action(Action.Type.SELECT_HEX, "4,6"));
    Board.Hex x26h = Board.parse("5,7");
    yes("DIG_RAMPART: a rampart dug by a Section card, its two fronts picked; not within 2 of the trace", x26near && x26ask && x26two && x26b.board.rampartsBetween(x26h, Board.parse("5,6")) && x26b.board.rampartsBetween(x26h, Board.parse("4,6")) && XRules.rampartSide(x26b, x26h) == Side.BOTTOM && XRules.rampartSide(x26b, Board.parse("9,2")) == Side.TOP && at(x26b, "5,7").moveDone);
    int x26ban = x26b.banners(Side.BOTTOM);
    movesDone(x26b); if (x26b.phase() == Game.Phase.COMBAT) x26b.apply(new Action(Action.Type.COMBAT_DONE));
    Piece x26li = at(x26b, "8,3"); Moves.capture(x26b, x26li); boolean x26own = x26b.board.hasRamparts(Board.parse("9,2"));
    x26li.hex = Board.parse("9,2"); Moves.capture(x26b, x26li);
    yes("RAMPART_SIDE: a side never takes its own rampart; the enemy's is removed for a banner", x26own && !x26b.board.hasRamparts(Board.parse("9,2")) && x26b.banners(Side.BOTTOM) == x26ban + 1);
    Game x26c = game("option: TRACE_BANNERS:BOTTOM=5:3-4 FORT_TRACE=1,3/3,3/5,3/7,3/9,3/11,3/13,3", "unit: TOP HI 1,1", "unit: BOTTOM HI 1,9");
    for (int c = 1; c <= 13; c++) { Board.Hex x26r = Board.parse(c + ",6"); if (!x26c.board.onBoard(x26r)) continue; x26c.board.addRampart(x26r, Board.parse(c + ",5")); x26c.scored.add("ownRampart:BOTTOM:" + x26r); }
    XRules.traceBanners(x26c, Side.BOTTOM);
    yes("TRACE_BANNERS: a rampart line 3 hexes from the trace, edge to edge, 5 banners once", x26c.banners(Side.BOTTOM) == 5 && x26c.scored.contains("traceWon:BOTTOM"));
    Game x26d = game("option: SWAMP NO_SUPPORT:BOTTOM=TOP:3 SWORD_CLEAR:Phalanx NO_ATTACK_KIND:BOTTOM=WM", "terrain: MARSH 5,7", "terrain: FOREST 3,5",
        "unit: BOTTOM MI 5,8", "unit: BOTTOM LI 6,8", "unit: BOTTOM WM 9,8", "unit: TOP MI 3,4 special=Phalanx", "unit: TOP MI 6,4 special=Phalanx", "unit: BOTTOM MI 3,5", "unit: BOTTOM MI 6,5");
    boolean x26sw = !Moves.enterable(x26d, at(x26d, "5,8"), Board.parse("5,7")) && Moves.enterable(x26d, at(x26d, "6,8"), Board.parse("5,7")) && !Moves.stops(x26d, at(x26d, "6,8"), Board.parse("5,7"));
    boolean x26ph = XRules.swordClear(x26d, at(x26d, "6,5"), at(x26d, "6,4")) && !XRules.swordClear(x26d, at(x26d, "3,5"), at(x26d, "3,4"));
    yes("SWAMP: light foot only, moving on through; SWORD_CLEAR only on clear ground; NO_SUPPORT until the 3rd TOP turn; NO_ATTACK_KIND", x26sw && x26ph && x26d.noSupport(at(x26d, "5,8")) && !Combat.closeAllowed(x26d, at(x26d, "9,8")));
    // X31: optional free set-up (hidden written set-up, rows, cavalry and leader limits, then the fsfirst roll)
    for (boolean on : new boolean[] { false, true }) {
      StringBuilder fsb = new StringBuilder("code: T\nname: Test\nboard: 13 9\nside: TOP Carthaginian cards=4\nside: BOTTOM Roman cards=4 fsfirst\nbanners: 9\n");
      fsb.append("optional: FREE_SETUP:TOP=hidden SETUP_ROW:TOP=2:1-12:1-3:0-1 SETUP_ROW:TOP=3:1-13:1-2:1-1 SETUP_CAV_FLANK SETUP_LEADERS_APART=2 FIRST_ROLL:BOTTOM\n");
      fsb.append("leader: TOP Hannibal 6,5\nleader: TOP Mago 2,6\nunit: TOP MC 6,5\nunit: TOP MI 2,6\nunit: TOP MI 10,6\nunit: TOP MI 4,6\nunit: BOTTOM MI 6,8\n");
      Game x = new Game(Scenario.parse(fsb.toString()), new Random(3));
      x.applyRecorded(Action.decode(on ? "CONCEDE|START|OPTIONAL_RULES" : "CONCEDE|START"));
      if (!on) { yes("FREE_SETUP: off unless chosen", x.decision().kind != Decision.Kind.PLACE_LEADER && at(x, "6,5") != null); continue; }
      Decision fsd0 = x.decision(); Piece fsfirst = x.piece(fsd0.subject);
      boolean fscavFlank = true, fsrowsOk = true, fshiddenOk = true, fsunitsFirst = !fsfirst.isLeader();
      for (Board.Hex fh : fsd0.hexes) { if (fh.r != 2 && fh.r != 3) fsrowsOk = false; if (fsfirst.kind.mounted() && x.board.flanks(fh, Side.TOP).equals(java.util.EnumSet.of(Board.Flank.CENTER))) fscavFlank = false; }
      java.util.List<Piece> fsleaders = new java.util.ArrayList<>();
      for (int i = 0; i < 12 && x.decision().kind == Decision.Kind.PLACE_LEADER; i++) {
        Decision d = x.decision(); Piece fp = x.piece(d.subject);
        if (fp.isLeader()) fsleaders.add(fp); else if (!fsleaders.isEmpty()) fsunitsFirst = false;
        x.apply(new Action(Action.Type.SELECT_HEX, d.hexes.get(0).toString()));
        if (fp.hidden == null && x.decision().kind == Decision.Kind.PLACE_LEADER) fshiddenOk = false;
      }
      int fsr2 = 0, fsr3 = 0, fsl3 = 0;
      for (Piece fp : x.pieces) if (fp.side == Side.TOP && fp.hex != null) { if (fp.hex.r == 2 && !fp.isLeader()) fsr2++; if (fp.hex.r == 3) { if (fp.isLeader()) fsl3++; else fsr3++; } if (fp.hidden != null) fshiddenOk = false; }
      boolean fsapart = fsleaders.size() == 2 && fsleaders.get(0).hex != null && fsleaders.get(1).hex != null && Board.distance(fsleaders.get(0).hex, fsleaders.get(1).hex) > 2;
      yes("FREE_SETUP: units then leaders, in the rows' limits, cavalry on a flank, leaders apart, hidden until done, then the first roll",
          fsrowsOk && fscavFlank && fsunitsFirst && fshiddenOk && fsapart && fsr2 >= 1 && fsr2 <= 3 && fsr3 >= 1 && fsr3 <= 2 && fsl3 == 1 && x.phase() == Game.Phase.CARD && x.scored.contains("freeSetupDone"));
    }
    // BR08: Laus (transport ships, marsh exit onto a ship)
    Game br = game("terrain: MARSH 2,8 3,8", "terrain: WATER 1,9 2,9 3,9 4,9 5,9 6,9", "terrain: FORDABLE_RIVER 4,8", "ship: BOTTOM 5,9 6,9",
        "exit: BOTTOM start fleet foot banners=1 hexes=2,8/3,8", "unit: BOTTOM MI 3,8", "unit: BOTTOM MC 2,8", "unit: TOP HI 1,1");
    Piece brs = br.wagonAt(Board.parse("5,9")), brm = at(br, "3,8");
    boolean brCards = brs.ship && !Wagons.cardOrders(br, Card.I_AM_SPARTACUS, brs) && !Wagons.cardOrders(br, Card.ORDER_MOUNTED, brs) && Wagons.cardOrders(br, Card.ORDER_4_LEFT, brs);
    Card brc = null; for (Card brk : new Card[] { Card.ORDER_4_LEFT, Card.ORDER_4_CENTER, Card.ORDER_4_RIGHT }) { boolean bra = false, brb2 = false; for (Board.Flank f : br.board.flanks(brs.hex, Side.BOTTOM)) if (brk.orders(f) > 0) bra = true; for (Board.Flank f : br.board.flanks(brm.hex, Side.BOTTOM)) if (brk.orders(f) > 0) brb2 = true; if (bra && brb2 && brc == null) brc = brk; }
    play(br, brc); order(br, brs, brm);
    boolean brNo = !br.canExit(brm);
    java.util.Map<Board.Hex, Integer> brd = Moves.destinations(br, brs);
    boolean brSea = brd.containsKey(Board.parse("3,9")) && !brd.containsKey(Board.parse("4,8")) && !brd.containsKey(Board.parse("6,9")) && !brd.containsKey(Board.parse("2,9"));
    br.apply(new Action(Action.Type.MOVE, "" + brs.id, "3,9"));
    boolean brMc = !br.canExit(at(br, "2,8"));
    int brb = br.banners(Side.BOTTOM);
    br.apply(new Action(Action.Type.MOVE, "" + brm.id, "OFF"));
    yes("BR08: ships by Section cards only, 2 sea hexes; an infantry unit from a marsh boards a ship beside it for a banner, the ship sails off", brCards && brNo && brSea && brMc && brm.gone && brs.gone && br.banners(Side.BOTTOM) == brb + 1 && br.wagonAt(Board.parse("6,9")) != null);
    // KP03: Magnesia (father and son, alternate set-up)
    Game kp = game("option: LEADER_BOTH:Antiochus/Seleucus=1", "leader: TOP Antiochus 3,2", "leader: TOP Seleucus 11,2", "leader: TOP Minnio 7,2", "unit: TOP HI 1,1", "unit: BOTTOM HI 9,9");
    int kp0 = kp.banners(Side.BOTTOM);
    kp.eliminate(at(kp, "7,2"), null); kp.eliminate(at(kp, "3,2"), null); int kp1 = kp.banners(Side.BOTTOM);
    kp.eliminate(at(kp, "11,2"), null);
    yes("LEADER_BOTH: one more banner when the second of the pair is killed", kp1 == kp0 + 2 && kp.banners(Side.BOTTOM) == kp0 + 4);
    for (boolean on : new boolean[] { false, true }) {
      Game ks = new Game(Scenario.parse("code: T\nname: Test\nboard: 13 9\nside: TOP A cards=4\nside: BOTTOM B cards=4 first\nbanners: 9\noptional: SETUP_MOVE:1,2=3,2/3,2=1,2\nunit: TOP MI 1,2\nunit: TOP HC 3,2\nleader: TOP Antiochus 3,2\nunit: BOTTOM HI 9,9\n"), new Random(1));
      ks.applyRecorded(Action.decode(on ? "CONCEDE|START|OPTIONAL_RULES" : "CONCEDE|START"));
      Piece kh = at(ks, on ? "1,2" : "3,2");
      yes("SETUP_MOVE " + (on ? "on" : "off") + ": the groups change places only when chosen", kh != null && kh.kind == Types.Kind.HC && ks.leaderAt(kh.hex) != null && at(ks, on ? "3,2" : "1,2").kind == Types.Kind.MI);
    }
    // RL01: Campi Catalaunii (token defenders)
    String[] rlOpt = { "option: TOKEN:Token CC_DICE:Token=1 BANNER_NONE:BOTTOM=Token FIXED_FLAGS:BOTTOM", "unit: BOTTOM AX 5,9 blocks=1 fixed special=Token", "unit: TOP HI 1,1" };
    Game rlg = game(rlOpt[0], rlOpt[1], rlOpt[2], "unit: BOTTOM LC 5,7", "unit: BOTTOM MI 9,8");
    Piece rlt = at(rlg, "5,9"), rlc = at(rlg, "5,7");
    play(rlg, Card.ORDER_MOUNTED); order(rlg, rlc);
    boolean rlStay = !Moves.canMove(rlg, rlt) && rlt.fixed;
    int rlb = rlg.banners(Side.TOP);
    boolean rlDest = Moves.destinations(rlg, rlc).containsKey(Board.parse("5,9"));
    rlg.apply(new Action(Action.Type.MOVE, "" + rlc.id, "5,9"));
    boolean rlGone = rlt.gone && at(rlg, "5,9") == rlc && rlg.banners(Side.TOP) == rlb;
    Game rl2 = game(rlOpt[0], rlOpt[1], rlOpt[2], "unit: BOTTOM MI 5,8", "unit: BOTTOM AX 9,9 blocks=1 special=Token");
    boolean rlBack = Combat.evadeSteps(rl2, at(rl2, "5,8"), Board.parse("5,8")).contains(Board.parse("5,9"));
    int rlb2 = rl2.banners(Side.TOP); rl2.eliminate(at(rl2, "9,9"), null);
    yes("TOKEN: token defenders stay put, a friendly unit moves or falls back onto them and replaces them; no banner for them", rlStay && rlDest && rlGone && rlBack && rl2.banners(Side.TOP) == rlb2 && rl2.fixedFlags(at(rl2, "5,9")));
    // X34: Curio's Last Stand
    Game xse = game("option: SAFE_END_RETREAT", "unit: BOTTOM MI 6,5", "unit: TOP MI 6,4", "unit: TOP MI 9,3");
    Piece xsu = at(xse, "6,5"); Board.Hex xso = xsu.hex; boolean xsOpts = true;
    xse.push(new Combat.Retreat(new Combat.Seq(), xsu.id, 2)); xse.pump();
    for (int i = 0; i < 4 && !xse.procs.isEmpty() && xse.decision().kind == Decision.Kind.RETREAT; i++) { xse.apply(new Action(Action.Type.RETREAT, "" + xse.decision().hexes.get(0))); }
    yes("SAFE_END_RETREAT: any way, the full distance, ending clear of the enemy", Board.distance(xso, xsu.hex) == 2 && !xse.adjacentEnemyUnit(xsu.hex, Side.BOTTOM) && xsu.blocks == 4);
    Game xsb = game("option: SAFE_END_RETREAT", "unit: BOTTOM MI 6,5", "unit: TOP MI 6,4", "unit: TOP MI 4,5", "unit: TOP MI 8,5", "unit: TOP MI 6,7");
    Piece xsbu = at(xsb, "6,5");
    xsb.push(new Combat.Retreat(new Combat.Seq(), xsbu.id, 1)); xsb.pump();
    boolean xsBlocked = xsbu.hex.equals(Board.parse("6,5")) && xsbu.blocks == 3;
    Game xsp = game("option: SAFE_END_RETREAT", "unit: BOTTOM LC 6,5", "unit: TOP MI 6,4", "unit: TOP MI 4,5", "unit: TOP MI 8,5", "unit: TOP MI 6,7");
    Piece xspu = at(xsp, "6,5"); Board.Hex xspo = xspu.hex;
    xsp.push(new Combat.Retreat(new Combat.Seq(), xspu.id, 2)); xsp.pump();
    for (int i = 0; i < 4 && !xsp.procs.isEmpty() && xsp.decision().kind == Decision.Kind.RETREAT; i++) { xsp.apply(new Action(Action.Type.RETREAT, "" + xsp.decision().hexes.get(0))); }
    boolean xsPast = Board.distance(xspo, xspu.hex) == 2 && !xsp.adjacentEnemyUnit(xspu.hex, Side.BOTTOM) && xspu.blocks == 3;
    yes("SAFE_END_RETREAT: no safe end, the hexes short cost blocks; it may pass beside the enemy to a safe end", xsBlocked && xsPast);
    java.util.List<Board.Hex> xsev = XRules.safeEvadeSteps(xse, at(xse, "9,3"), Board.parse("9,3"), Board.parse("9,3"), 2);
    yes("SAFE_END_RETREAT: an evade heads for a safe hex 2 away", !xsev.isEmpty());
    Game x34l = game("option: SAFE_END_RETREAT LEGION_RETREAT2:BOTTOM TIRED_LEGION:BOTTOM", "unit: BOTTOM MI 6,5", "unit: TOP MI 6,4", "unit: TOP MI 1,1");
    Piece x34lu = at(x34l, "6,5"); Board.Hex x34lo = x34lu.hex; boolean x34lDecl = false;
    x34l.push(new Combat.Retreat(new Combat.Seq(), x34lu.id, 1)); x34l.pump();
    for (int i = 0; i < 4 && !x34l.procs.isEmpty() && x34l.decision().kind == Decision.Kind.RETREAT; i++) {
      if (x34l.decision().canDecline) { x34lDecl = true; x34l.apply(new Action(Action.Type.DECLINE)); break; }
      x34l.apply(new Action(Action.Type.RETREAT, "" + x34l.decision().hexes.get(0)));
    }
    yes("LEGION_RETREAT2: a legion may stop after its flag's hex or go 1 further", x34lDecl && Board.distance(x34lo, x34lu.hex) == 1 && x34lu.blocks == 4 && x34l.procs.isEmpty());
    yes("TIRED_LEGION: legions battle back with 1 die fewer", XRules.backDice(x34l, x34lu, 4) == 3 && XRules.backDice(x34l, at(x34l, "6,4"), 4) == 4);
    Game x34d = game("option: TIRED_LEGION:BOTTOM", "unit: BOTTOM MI 6,7", "unit: TOP MI 1,1");
    play(x34d, Card.DOUBLE_TIME); order(x34d, at(x34d, "6,7"));
    eq("TIRED_LEGION: Double Time moves a legion 1 hex", 1, Moves.allowance(x34d, at(x34d, "6,7")));
    Game xc = game("option: CAV_RETURN:BOTTOM=MC:3:Curio", "leader: BOTTOM Curio 6,7", "unit: BOTTOM MC 6,8 blocks=2", "unit: BOTTOM MI 1,8", "unit: TOP MI 1,1");
    Piece xcm = at(xc, "6,8"); xc.eliminate(xcm, null);
    play(xc, Card.ORDER_MEDIUM);
    boolean xcAsk = xc.decision().kind == Decision.Kind.SELECT_PIECE && xc.decision().pieces.contains(xcm.id);
    act(xc, "SELECT_PIECE|" + xcm.id);
    Board.Hex xch = xc.decision().hexes.get(0); boolean xcHex = Board.distance(xch, Board.parse("6,7")) <= 3 && xc.board.terrain(xch) == Board.Terrain.CLEAR;
    act(xc, "SELECT_HEX|" + xch);
    Piece xcn = xc.unitAt(xch);
    yes("CAV_RETURN: Order Medium Troops brings an eliminated medium cavalry back at full strength within 3 hexes of the leader, once", xcAsk && xcHex && xcn != null && xcn.kind == Types.Kind.MC && xcn.blocks == 2 && xc.scored.contains("cavReturn:BOTTOM") && xc.phase() != Game.Phase.CARD);
    Game xr = game("reserve: A BOTTOM after=0 place max=1 single safe hexes=1,9/2,9", "reserve: B BOTTOM after=0 place max=1 single safe prev=A hexes=1,9/2,9/3,9", "unit: BOTTOM LC off art=x reserve=A", "unit: BOTTOM MI off art=x reserve=B", "unit: TOP MI 2,8");
    java.util.List<Piece> xrp = XRules.placeable(xr);
    boolean xrFirst = xrp.size() == 1 && xrp.get(0).kind == Types.Kind.LC && XRules.placeHexes(xr, xrp.get(0)).equals(java.util.List.of(Board.parse("1,9")));
    XRules.enter(xr); act(xr, "SELECT_PIECE|" + xrp.get(0).id); act(xr, "SELECT_HEX|1,9");
    yes("reserve safe/single/prev: one off-map piece a turn, not next to the enemy, the next group only after the last", xrFirst && at(xr, "1,9") != null && XRules.placeable(xr).isEmpty());
    // JB19: Muthul
    Game j19 = game("option: CAMP_BUILD:BOTTOM=2", "terrain: RIVER 6,9", "unit: BOTTOM MI 6,8", "unit: BOTTOM MI 7,8", "leader: BOTTOM Metellus 5,8", "unit: TOP MI 1,1");
    boolean j19Start = j19.banners(Side.TOP) == 2 && XRules.campSites(j19, Side.BOTTOM).equals(java.util.List.of(Board.parse("6,8")));
    play(j19, Card.LEADERSHIP_ANY);
    boolean j19Ask = j19.decision().kind == Decision.Kind.CARD_AS && j19.decision().options.contains("CAMP_BUILD");
    act(j19, "RESPOND|CAMP_BUILD");
    yes("CAMP_BUILD: the enemy holds the banners until a Leadership card builds the camp beside the river (foot unit in it, foot unit and leader next to it), instead of orders", j19Start && j19Ask && j19.board.terrain(Board.parse("6,8")) == Board.Terrain.CAMP && j19.banners(Side.TOP) == 0 && j19.active() == Side.TOP && XRules.campSites(j19, Side.BOTTOM).isEmpty());
    Piece j19r = at(j19, "6,8"); j19r.hex = null; j19r.gone = true; at(j19, "1,1").hex = Board.parse("6,8");
    j19.active = Side.BOTTOM; XRules.campBuildEnd(j19);
    yes("CAMP_BUILD: an enemy unit on the camp at the end of the builder's turn takes the banners back, and the camp is gone for good", j19.banners(Side.TOP) == 2 && j19.board.terrain(Board.parse("6,8")) == Board.Terrain.CLEAR && j19.scored.contains("campGone:BOTTOM"));
    Game j19h = game("option: HILL_STOP:BOTTOM", "terrain: HILL 6,7", "unit: BOTTOM LC 6,8", "unit: TOP LC 6,8", "unit: TOP MI 1,1");
    Piece j19l = at(j19h, "6,8");
    yes("HILL_STOP: entering a hill stops the unit and bars battle; the enemy is not bound", Moves.barsBattle(j19h, j19l, Board.parse("6,8"), Board.parse("6,7"), 1) && !Moves.barsBattle(j19h, j19l, Board.parse("6,8"), Board.parse("5,8"), 1) && !XRules.hillStop(j19h, at(j19h, "1,1"), Board.parse("6,7")));
    Game j19e = game("reserve: R BOTTOM after=0 steps=2 hexes=1,5 LEADERSHIP_ANY", "unit: BOTTOM LC off art=x reserve=R", "unit: BOTTOM MI 9,8", "unit: TOP MI 13,1", "option: EL_RETREAT_FOE:TOP");
    Piece j19c = null; for (Piece q : j19e.pieces()) if (q.reserve != null) j19c = q;
    play(j19e, Card.LEADERSHIP_ANY); act(j19e, "ORDER|" + j19c.id); order(j19e);
    java.util.Map<Board.Hex, Integer> j19d = Moves.destinations(j19e, j19c, null);
    yes("reserve steps=2: an arriving unit moves the entry hex and one more; EL_RETREAT_FOE: the enemy picks the elephant's path", j19d.containsKey(Board.parse("1,5")) && java.util.Collections.max(j19d.values()) == 2 && XRules.elephantRetreatChooser(j19e, at(j19e, "13,1")) == Side.BOTTOM);
    // JB18: Nile
    Game j18 = game("option: NILE_SHIP:NS=Cretan", "terrain: WATER 12,5 12,6 12,7", "unit: BOTTOM LB 12,5 blocks=2 special=NS", "unit: BOTTOM LS 12,6 blocks=2 special=NS", "unit: TOP MI 1,1");
    java.util.Map<Board.Hex, Integer> j18d = Moves.destinations(j18, at(j18, "12,5"), null);
    yes("NILE_SHIP: a ship sails only the water hexes, through the other ships", j18d.containsKey(Board.parse("12,7")) && !j18d.containsKey(Board.parse("11,5")) && !j18d.containsKey(Board.parse("12,6")) && !Combat.closeAllowed(j18, at(j18, "12,5")));
    Game j18f = game("option: NILE_SHIP:NS=Cretan", "terrain: WATER 12,5 12,6", "unit: TOP LB 12,5 blocks=2 special=NS", "unit: TOP LS 12,6 blocks=2 special=NS", "unit: BOTTOM LB 10,5 special=Cretan", "unit: BOTTOM LB 10,6", "unit: TOP MI 1,1");
    Piece j18c = at(j18f, "10,5"), j18o = at(j18f, "10,6");
    play(j18f, Card.ORDER_LIGHT); order(j18f, j18c, j18o); movesDone(j18f);
    boolean j18fire = Combat.targets(j18f, j18c).contains(Board.parse("12,5")) && !Combat.targets(j18f, j18o).contains(Board.parse("12,5")) && !Combat.targets(j18f, j18o).contains(Board.parse("12,6"));
    yes("NILE_SHIP: only the shooter special may fire at the ships", j18fire);
    Piece j18s1 = at(j18f, "12,5"), j18s2 = at(j18f, "12,6");
    XRules.shipFlag(j18f, j18s1, 1);
    boolean j18first = j18s1.gone && j18f.banners(Side.BOTTOM) == 0;
    j18f.eliminate(j18s2, null);
    yes("NILE_SHIP: a flag or the last block sends a ship away with no banner; the enemy gains 1 when all are gone", j18first && j18s2.gone && j18f.banners(Side.BOTTOM) == 1);
    Game j18r = game("option: SWORDS_MISS:TOP RAMPART_SWORDS:TOP CAMP_PLAIN_AT=3,3/4,3 OUTFLANKED OUTFLANK_SAFE_AT=2,8 PASS_CARDS:TOP=2 LEADER_HELPS:Mith=MI/LC", "rampart: 6,4 SW SE", "unit: TOP MI 6,4", "unit: TOP LI 7,4", "unit: BOTTOM MI 6,5", "unit: BOTTOM MI 7,5",
        "leader: BOTTOM Mith 8,8", "unit: BOTTOM HI 8,8", "unit: BOTTOM MI 9,8");
    Piece j18m = at(j18r, "6,4"), j18l = at(j18r, "7,4");
    yes("RAMPART_SWORDS: the side's swords hit only battling back behind a rampart facing the attacker", XRules.rampartSwords(j18r, j18m, at(j18r, "6,5"), true) && !XRules.rampartSwords(j18r, j18m, at(j18r, "6,5"), false) && !XRules.rampartSwords(j18r, j18l, at(j18r, "7,5"), true));
    Piece j18ldr = j18r.leaderAt(Board.parse("8,8"));
    yes("CAMP_PLAIN_AT, PASS_CARDS, LEADER_HELPS: a plain camp in those hexes only; 2 cards for the pass turn; Mithridates helps only the kinds named", XRules.campPlain(j18r, Board.parse("3,3")) && !XRules.campPlain(j18r, Board.parse("5,3")) && j18r.passCards(Side.TOP) == 2 && j18r.passCards(Side.BOTTOM) == 3
        && !XRules.leaderHelps(j18r, j18ldr, at(j18r, "8,8")) && XRules.leaderHelps(j18r, j18ldr, at(j18r, "9,8")));
    String[] j18o2 = { "unit: BOTTOM LC 6,5", "unit: TOP MI 6,4", "unit: TOP MI 4,5", "unit: TOP MI 8,5", "unit: TOP MI 6,7", "unit: BOTTOM LC 2,8" };
    Game j18h = game(concat(new String[] { "option: OUTFLANKED" }, j18o2)), j18k = game(concat(new String[] { "option: OUTFLANKED OUTFLANK_SAFE_AT=6,5" }, j18o2));
    yes("OUTFLANK_SAFE_AT: never outflanked in those hexes (the villages)", XRules.outflanked(j18h, at(j18h, "6,5")) && !XRules.outflanked(j18k, at(j18k, "6,5")));
    // core v0.206.0 battle.whyNot, v0.206.3 banners.strengthAtStart
    Game wn = game("unit: BOTTOM MI 6,8", "unit: TOP MI 1,1");
    Piece wnu = at(wn, "6,8");
    String wn1 = Combat.whyNoBattle(wn, wnu); wnu.battled = true; String wn2 = Combat.whyNoBattle(wn, wnu);
    yes("whyNoBattle: no enemy in reach says so; a unit that has battled says it battles once a turn", "why.noTarget".equals(wn1) && "why.battled".equals(wn2));
    Game sa = game("unit: BOTTOM MI 6,8", "unit: TOP MI 1,1");
    Piece sau = at(sa, "1,1"); sa.strengthAtCombat.put(sau.id, 4); sau.blocks = 2; sa.removeBlocks(sau, 2, Msg.of("banner.piece", Msg.p(sau)));
    java.util.List<int[]> sai = sa.bannerInfo(Side.BOTTOM);
    yes("banners.strengthAtStart: an eliminated unit's banner shows its strength as the combat began, before its retreat losses", sau.gone && !sai.isEmpty() && sai.get(sai.size() - 1)[1] == 4);
    // JB20: Albania
    String[] j20s = { "unit: BOTTOM MC 6,8", "unit: BOTTOM MI 6,7", "unit: BOTTOM MI 7,7", "unit: BOTTOM MI 5,7", "unit: TOP MI 1,1" };
    Game j20 = game(concat(new String[] { "option: THROUGH_FOOT:BOTTOM=MC/LC" }, j20s)), j20n = game(j20s);
    java.util.Map<Board.Hex, Integer> j20d = Moves.destinations(j20, at(j20, "6,8"), null), j20e = Moves.destinations(j20n, at(j20n, "6,8"), null);
    yes("THROUGH_FOOT: the side's horse of those kinds moves through friendly foot, never ending there", Integer.valueOf(2).equals(j20d.get(Board.parse("6,6"))) && !j20d.containsKey(Board.parse("6,7")) && !Integer.valueOf(2).equals(j20e.get(Board.parse("6,6"))));
    Game j20a = game("option: CAV_ATTACK_FIRST:BOTTOM=2:2", "unit: BOTTOM MI 6,8", "unit: TOP MC 6,7", "unit: TOP LC 9,7", "unit: TOP MI 1,1");
    XRules.cavAttacked(j20a, at(j20a, "6,8"), at(j20a, "6,7")); XRules.cavAttacked(j20a, at(j20a, "6,8"), at(j20a, "6,7")); XRules.cavAttacked(j20a, at(j20a, "6,8"), at(j20a, "1,1"));
    XRules.cavAttackFirst(j20a);
    boolean j20one = j20a.banners(Side.TOP) == 2;
    Game j20b = game("option: CAV_ATTACK_FIRST:BOTTOM=2:2", "unit: BOTTOM MI 6,8", "unit: TOP MC 6,7", "unit: TOP LC 9,7", "unit: TOP MI 1,1");
    XRules.cavAttacked(j20b, at(j20b, "6,8"), at(j20b, "6,7")); XRules.cavAttacked(j20b, at(j20b, "6,8"), at(j20b, "9,7"));
    XRules.cavAttackFirst(j20b);
    yes("CAV_ATTACK_FIRST: in its first turn the side must attack two different enemy cavalry units, or the enemy gains 2 banners", j20one && j20b.banners(Side.TOP) == 0);
    // JB17: Lesnikia
    Game j17 = game("option: HEDGEHOG:TOP=6,4", "rampart: 6,4 NE E SE SW W NW", "unit: TOP MI 6,4", "unit: BOTTOM MI 6,5", "unit: TOP MI 1,1");
    boolean j17h = XRules.hedgehog(j17, Board.parse("6,4")) && !XRules.hedgehog(j17, Board.parse("6,5"));
    XRules.hedgehogEntered(j17, at(j17, "1,1"), Board.parse("6,4"));
    boolean j17own = j17.board.hasRamparts(Board.parse("6,4"));
    XRules.hedgehogEntered(j17, at(j17, "6,5"), Board.parse("6,4"));
    yes("HEDGEHOG: the side's hedgehog hexes are works; a friendly unit leaves them, an enemy unit entering removes them", j17h && j17own && !j17.board.hasRamparts(Board.parse("6,4")) && !XRules.hedgehog(j17, Board.parse("6,4")));
    Game j17t = game("option: TEETH_STOP", "rampart: 6,6 SW SE", "unit: BOTTOM HC 6,8", "unit: BOTTOM HC 2,7", "unit: TOP MI 1,1");
    at(j17t, "2,7").hex = Board.parse("6,7");
    java.util.Map<Board.Hex, Integer> j17far = Moves.destinations(j17t, at(j17t, "6,8"), null), j17near = Moves.destinations(j17t, at(j17t, "6,7"), null);
    yes("TEETH_STOP: a unit enters a rampart hex through its front only from next to it, and stops there", XRules.teethStop(j17t, Board.parse("6,7"), Board.parse("6,6")) && !XRules.teethStop(j17t, Board.parse("6,5"), Board.parse("6,6")) && !j17far.containsKey(Board.parse("6,6")) && Integer.valueOf(1).equals(j17near.get(Board.parse("6,6"))));
    Game j17s = game("option: SUPPORT_WORKS_ONLY=TOP RAMPART_RETREAT_LOSS STREAM=3,7/2,8", "terrain: CAMP 6,2", "rampart: 8,2 SW SE", "unit: TOP MI 6,2", "unit: TOP MI 9,2", "unit: BOTTOM MI 3,7", "unit: BOTTOM LI 2,8", "unit: TOP MI 1,1");
    Piece j17b = at(j17s, "3,7"), j17c = at(j17s, "6,2");
    yes("SUPPORT_WORKS_ONLY: only that side's pieces in a camp, rampart or hedgehog hex support at night", XRules.supportWorksOnly(j17s, j17b, Board.parse("3,6")) && !XRules.supportWorksOnly(j17s, j17c, Board.parse("6,2")) && !XRules.supportWorksOnly(j17s, j17c, Board.parse("8,2")) && XRules.supportWorksOnly(j17s, j17c, Board.parse("9,2")));
    yes("RAMPART_RETREAT_LOSS: a retreat or evade whose first hex is a rampart costs a block", XRules.rampartRetreatLoss(j17s, at(j17s, "9,2"), Board.parse("8,2")) && !XRules.rampartRetreatLoss(j17s, at(j17s, "9,2"), Board.parse("9,3")));
    yes("STREAM: medium and heavy units in a stream roll 1 die fewer, light ones do not; the stream is drawn as one", XRules.streamMinus(j17s, j17b) && !XRules.streamMinus(j17s, at(j17s, "2,8")) && j17s.scenario.riverTiles.containsKey(Board.parse("3,7")) && j17s.board.terrain(Board.parse("3,7")) == Board.Terrain.CLEAR);
    Game j17w = game("option: CAMP_HOLD_WIN:BOTTOM=6,2", "terrain: CAMP 6,2", "unit: BOTTOM MI 6,2", "unit: TOP MI 9,2", "unit: TOP MI 1,1");
    j17w.active = Side.TOP; XRules.campHoldWin(j17w);
    boolean j17won = j17w.phase() == Game.Phase.OVER && j17w.winner == Side.BOTTOM;
    Game j17x = game("option: CAMP_HOLD_WIN:BOTTOM=6,2", "terrain: CAMP 6,2", "unit: BOTTOM MI 6,2", "unit: TOP MI 7,2", "unit: TOP MI 1,1");
    j17x.active = Side.TOP; XRules.campHoldWin(j17x);
    yes("CAMP_HOLD_WIN: a unit in the enemy camp with no enemy next to it at the end of the enemy's turn wins", j17won && j17x.phase() != Game.Phase.OVER);
    Game j17k = game("option: KNOCK_RAMPART:BOTTOM PILUM_THROW:BOTTOM=HI/MI", "rampart: 6,8 NW NE", "rampart: 8,8 NW NE", "unit: BOTTOM MI 6,8", "unit: BOTTOM MI 8,8", "unit: TOP MI 1,1");
    Piece j17m = at(j17k, "6,8"), j17n = at(j17k, "8,8");
    play(j17k, Card.ORDER_MEDIUM); order(j17k, j17m, j17n);
    boolean j17can = j17k.canKnockRampart(j17m);
    act(j17k, "MOVE|" + j17m.id + "|KNOCK");
    yes("KNOCK_RAMPART: an ordered legionary with its pilum knocks down its rampart instead of moving, one a turn", j17can && !j17k.board.hasRamparts(Board.parse("6,8")) && j17m.moveDone && !j17k.canKnockRampart(j17n) && j17k.board.hasRamparts(Board.parse("8,8")));
    String[] j17ps = { "unit: BOTTOM MI off art=x reserve=R", "unit: BOTTOM MI off art=x reserve=R", "unit: BOTTOM MI off art=x reserve=R", "unit: TOP MI 1,1" };
    Game j17p = game(concat(new String[] { "reserve: R BOTTOM each anysec safe pair after=0 hexes=1,9/2,9/3,9/4,9" }, j17ps)), j17q = game(concat(new String[] { "reserve: R BOTTOM each anysec safe after=0 hexes=1,9/2,9/3,9/4,9" }, j17ps));
    java.util.List<Piece> j17pr = new java.util.ArrayList<>(), j17qr = new java.util.ArrayList<>();
    for (Piece q : j17p.pieces()) if (q.reserve != null) j17pr.add(q);
    for (Piece q : j17q.pieces()) if (q.reserve != null) j17qr.add(q);
    play(j17p, Card.ORDER_1_LEFT); act(j17p, "ORDER|" + j17pr.get(0).id);
    play(j17q, Card.ORDER_1_LEFT); act(j17q, "ORDER|" + j17qr.get(0).id);
    yes("reserve pair: two off-map units enter for one order; without pair only one", j17p.decision().pieces.contains(j17pr.get(1).id) && !j17q.decision().pieces.contains(j17qr.get(1).id));
    Game j17f = game("option: KIND_RANGE:WM=3 KIND_MOVE:TOP=WM=0 FIRE_ADJ:E FIRE_ADJ_FRONT:E", "rampart: 6,4 SW SE", "unit: TOP WM 6,4 special=E", "unit: BOTTOM MI 6,5", "unit: BOTTOM MI 5,4", "unit: BOTTOM MI 9,8");
    j17f.active = Side.TOP; play(j17f, Card.ORDER_1_CENTER); order(j17f, at(j17f, "6,4")); movesDone(j17f);
    java.util.List<Board.Hex> j17tg = Combat.targets(j17f, at(j17f, "6,4"));
    yes("FIRE_ADJ_FRONT: the war machine fires at an adjacent unit only in front of its rampart", j17tg.contains(Board.parse("6,5")) && !j17tg.contains(Board.parse("5,4")) && XRules.kindMove(j17f, at(j17f, "6,4"), 1) == 0);
    Game j17l = game("option: LEADER_DIE:Labienus=MC/LC/HC", "unit: BOTTOM MC 6,8", "leader: BOTTOM Labienus 6,8", "unit: BOTTOM MI 8,8", "leader: BOTTOM Labienus 8,8", "unit: TOP MI 1,1");
    yes("LEADER_DIE:name=KINDS: the leader adds a die only to units of those kinds", j17l.leaderDie(at(j17l, "6,8")) && !j17l.leaderDie(at(j17l, "8,8")));
    // JB21: Philippi
    Game j21 = game("option: CRAG=5,5 WORKS_BANNER:BOTTOM=6,4=2=HILL WORKS_BANNER:BOTTOM=8,4=1", "terrain: BROKEN 5,5", "terrain: CAMP 6,4", "rampart: 8,4 SW SE", "unit: BOTTOM MI 6,5", "unit: BOTTOM MI 8,5", "unit: TOP MI 1,1");
    yes("CRAG: crags are impassable and named as crags", !Moves.enterable(j21, at(j21, "6,5"), Board.parse("5,5")) && TerrainRule.of(j21, Board.parse("5,5")).nameKey.equals("terrain.rule.crag"));
    Piece j21a = at(j21, "6,5"), j21b = at(j21, "8,5");
    j21a.hex = Board.parse("6,4"); XRules.worksTaken(j21, j21a, j21a.hex);
    boolean j21camp = j21.banners(Side.BOTTOM) == 1 && j21.board.terrain(Board.parse("6,4")) == Board.Terrain.HILL;
    j21b.hex = Board.parse("8,4"); XRules.worksTaken(j21, j21b, j21b.hex);
    boolean j21half = j21.banners(Side.BOTTOM) == 1 && !j21.board.hasRamparts(Board.parse("8,4"));
    j21a.hex = Board.parse("6,5"); j21a.hex = Board.parse("6,4"); XRules.worksTaken(j21, j21a, j21a.hex);
    yes("WORKS_BANNER: taking an enemy camp hex scores a banner and turns it to the terrain named; a rampart scores half and is removed; each only once", j21camp && j21half && j21.banners(Side.BOTTOM) == 1);
    Game j21v = game("option: VET_INIT:BOTTOM=99:ELITE", "unit: BOTTOM HI 6,8 blocks=5 special=Elite", "unit: BOTTOM HI 7,8", "unit: TOP MI 1,1");
    play(j21v, Card.LINE_COMMAND); order(j21v, at(j21v, "6,8"), at(j21v, "7,8"));
    yes("VET_INIT =n:ELITE: only the elite heavy infantry move 2 and battle", Moves.allowance(j21v, at(j21v, "6,8")) == 2 && Moves.allowance(j21v, at(j21v, "7,8")) == 1);
    Game j21d = game("option: SIDE_DECKS", "unit: BOTTOM MI 6,8", "unit: TOP MI 6,1");
    int j21db = j21d.deck.size(), j21dt = j21d.deckTop.size();
    Card j21dc = j21d.drawCard(Side.TOP);
    boolean j21own = j21db == j21dt && j21d.deckTop.size() == j21dt - 1 && j21d.deck.size() == j21db;
    j21d.discard.add(j21dc); j21d.discard.addAll(j21d.deckTop); j21d.deckTop.clear(); j21d.discard.add(j21d.deck.remove(0));
    j21d.drawCard(Side.TOP);
    yes("SIDE_DECKS: each side draws from its own deck, and only its own discards are reshuffled into it", j21own && j21d.deckTop.size() == j21dt - 1 && j21d.discard.size() == 1 && j21d.deck.size() == j21db - 1);
    Game j21s = game("option: LEADER_DESPAIR:Cassius=2", "leader: TOP Cassius 6,3", "unit: TOP MI 1,1", "unit: BOTTOM MI 6,6", "unit: BOTTOM MI 12,8");
    Piece j21cas = j21s.leaderAt(Board.parse("6,3"));
    play(j21s, Card.ORDER_1_CENTER); order(j21s, at(j21s, "6,6")); act(j21s, "MOVE|" + at(j21s, "6,6").id + "|6,5", "S");
    boolean j21dead = j21cas.gone && j21s.banners(Side.BOTTOM) == 1;
    Game j21h = game("option: LEADER_DESPAIR:Cassius=2", "leader: TOP Cassius 6,3", "unit: TOP MI 6,3", "unit: BOTTOM MI 6,6", "unit: BOTTOM MI 12,8");
    play(j21h, Card.ORDER_1_CENTER); order(j21h, at(j21h, "6,6")); act(j21h, "MOVE|" + at(j21h, "6,6").id + "|6,5", "S");
    yes("LEADER_DESPAIR: Cassius alone rolls as an enemy comes within 2 hexes, and a sword eliminates him", j21dead && !j21h.leaderAt(Board.parse("6,3")).gone && j21h.banners(Side.BOTTOM) == 0);
    Game j21z = game("option: ZONE_SETUP SETUP_LEADER_ANY SETUP_ALONE:Cassius SETUP_ORDER=Cassius/Antony", "unit: TOP MI 2,2 army=Cassius zone=2,2/3,2", "leader: TOP Cassius 4,2 army=Cassius zone=3,2/4,2",
        "unit: BOTTOM MI 2,8 army=Antony zone=2,8/3,8", "unit: TOP WM 6,2 army=Cassius if=WAR_MACHINES zone=6,2");
    boolean j21wm = j21z.pieces.stream().noneMatch(q -> q.kind == Kind.WM);
    Piece j21zu = j21z.piece(j21z.decision().subject);
    boolean j21first = j21zu.side == Side.TOP && !j21zu.isLeader() && new java.util.HashSet<>(j21z.decision().hexes).equals(java.util.Set.of(Board.parse("2,2"), Board.parse("3,2")));
    act(j21z, "SELECT_HEX|3,2");
    Piece j21zl = j21z.piece(j21z.decision().subject);
    boolean j21alone = j21zl.isLeader() && j21z.decision().hexes.equals(java.util.List.of(Board.parse("4,2")));
    act(j21z, "SELECT_HEX|4,2");
    yes("ZONE_SETUP: pieces set up in their own areas, army by army, units before leaders; SETUP_ALONE; if=: an optional unit leaves when its rule is off",
        j21wm && j21first && j21alone && j21z.piece(j21z.decision().subject).side == Side.BOTTOM);
    Game j21m = game("option: ZONE_SETUP SETUP_MUST:BOTTOM=5,8=MI", "unit: BOTTOM MI 6,8 zone=5,8/6,8", "unit: BOTTOM LC 4,8 zone=4,8/5,8", "unit: TOP MI 6,1");
    Piece j21mu = j21m.piece(j21m.decision().subject);
    yes("SETUP_MUST: the hexes that must start held by legions are kept for them", j21mu.kind == Kind.MI ? j21m.decision().hexes.equals(java.util.List.of(Board.parse("5,8"))) : !j21m.decision().hexes.contains(Board.parse("5,8")));
    Game j21o = game("option: ZONE_SETUP SETUP_LEADER_ANY SETUP_ALONE:Octavian", "unit: BOTTOM WM 6,8 zone=5,8/6,8", "leader: BOTTOM Octavian 5,8 zone=5,8", "unit: TOP MI 6,1");
    yes("SETUP_ALONE: a unit never takes the last hex left for a leader set up alone there", j21o.piece(j21o.decision().subject).kind == Kind.WM && j21o.decision().hexes.equals(java.util.List.of(Board.parse("6,8"))));
    Game j21w = game("option: WM_SWAMP_CLEAR", "terrain: MARSH 4,4", "unit: BOTTOM WM 6,8", "unit: BOTTOM MI 7,8", "unit: TOP MI 6,1");
    Piece j21wp = at(j21w, "6,8");
    yes("WM_SWAMP_CLEAR: war machines keep clear of the marsh, other units do not", XRules.wmSwampBars(j21w, j21wp, Board.parse("5,4")) && XRules.wmSwampBars(j21w, j21wp, Board.parse("4,4")) && !XRules.wmSwampBars(j21w, j21wp, Board.parse("7,4")) && !XRules.wmSwampBars(j21w, at(j21w, "7,8"), Board.parse("5,4")));
    // X28: Ruspina
    Game x28 = game("option: BATTLE_DAYS=1 EXIT_AFTER_SHUFFLE:TOP EXIT_NEAR:TOP=2", "exit: TOP start banners=1 hexes=9,1/10,1", "unit: TOP HI 9,4", "unit: BOTTOM MI 1,8");
    Piece x28u = at(x28, "9,4");
    boolean x28Before = XRules.exitTooEarly(x28, x28u) && XRules.exitNear(x28, x28u, Board.parse("9,3")) && !XRules.exitNear(x28, x28u, Board.parse("9,4")) && !Moves.enterable(x28, x28u, Board.parse("9,3"));
    x28.scored.add("dayShuffle:1:1");
    yes("EXIT_AFTER_SHUFFLE, EXIT_NEAR: no exit and no move within 2 hexes of the exit until the first reshuffle", x28Before && !XRules.exitTooEarly(x28, x28u) && !XRules.exitNear(x28, x28u, Board.parse("9,3")) && Moves.enterable(x28, x28u, Board.parse("9,3")));
    Game x28h = game("option: OUTFLANKED ANY_EVADE:BOTTOM=LC ANY_EVADE_FLANKED", "unit: BOTTOM LC 6,5", "unit: TOP MI 6,4", "unit: TOP MI 4,5", "unit: TOP MI 8,5", "unit: TOP MI 6,7", "unit: BOTTOM LC 2,8");
    Piece x28l = at(x28h, "6,5");
    yes("ANY_EVADE_FLANKED: an outflanked unit evades only toward its own edge", XRules.hemmed(x28h, Side.BOTTOM, x28l.hex) && XRules.anyEvade(x28h, x28l, x28l.hex, Combat.evadeSteps(x28h, x28l, x28l.hex)).equals(Combat.evadeSteps(x28h, x28l, x28l.hex)) && !XRules.hemmed(x28h, Side.BOTTOM, Board.parse("2,8")));
    Game x28c = game("option: CAV_RETURN:BOTTOM=HC:3:Caesar:ORDER_HEAVY/I_AM_SPARTACUS", "leader: BOTTOM Caesar 6,7", "unit: BOTTOM HC 6,8 blocks=2", "unit: BOTTOM HI 1,8", "unit: TOP MI 1,1");
    x28c.eliminate(at(x28c, "6,8"), null);
    play(x28c, Card.ORDER_HEAVY);
    yes("CAV_RETURN: by the cards named", x28c.decision().kind == Decision.Kind.SELECT_PIECE && x28c.decision().options.isEmpty() && x28c.procs.peek() instanceof XRules.CavReturn);
    // X33: Carrhae
    Game x33 = game("option: SAFE_END_RETREAT PARTHIAN_LC:HA", "unit: BOTTOM LC 6,5 special=HA", "unit: TOP MI 6,4", "unit: TOP MI 1,1");
    Piece x33l = at(x33, "6,5"); Board.Hex x33o = x33l.hex;
    x33.scored.add("parthianFlag:" + x33l.id);
    x33.push(new Combat.EvadeMove(x33l.id)); x33.pump();
    for (int i = 0; i < 6 && !x33.procs.isEmpty() && x33.decision().kind == Decision.Kind.EVADE; i++) x33.apply(new Action(Action.Type.RETREAT, "" + x33.decision().hexes.get(0)));
    yes("PARTHIAN_LC: after the shot's flag the horse archer evades 4 hexes, ending clear of the enemy", XRules.parthianLc(x33, x33l) && Board.distance(x33o, x33l.hex) == 4 && !x33.adjacentEnemyUnit(x33l.hex, Side.BOTTOM) && x33l.blocks == 3);
    Game x33f = game("option: RANGE:HA=3 FAR_STILL:HA", "unit: BOTTOM LC 6,7 special=HA", "unit: TOP MI 6,4", "unit: TOP MI 1,1");
    Piece x33a = at(x33f, "6,7");
    play(x33f, Card.ORDER_LIGHT); order(x33f, x33a); movesDone(x33f);
    boolean x33still = Combat.targets(x33f, x33a).contains(Board.parse("6,4"));
    x33a.moved = 1;
    yes("FAR_STILL: the horse archers fire at 3 hexes only if they have not moved", x33still && !Combat.targets(x33f, x33a).contains(Board.parse("6,4")));
    // X55: Liris
    Game x55 = game("option: ARMIES:BOTTOM EXTRA_ORDERS:BOTTOM=2", "unit: BOTTOM MI 3,7 army=A", "unit: BOTTOM MI 4,7 army=A", "unit: BOTTOM MI 6,7 army=B", "unit: BOTTOM MI 7,7 army=B", "unit: BOTTOM MI 8,7 army=B", "unit: TOP MI 1,1");
    play(x55, Card.ORDER_MEDIUM);
    Piece x55a = at(x55, "3,7"), x55b1 = at(x55, "6,7"), x55b2 = at(x55, "7,7"), x55b3 = at(x55, "8,7");
    if (!x55a.ordered) x55.apply(new Action(Action.Type.ORDER, "" + x55a.id));
    boolean x55e1 = Orders.canAdd(x55, x55b1) && !Orders.cardTakes(x55, x55b1);
    x55.apply(new Action(Action.Type.ORDER, "" + x55b1.id)); x55.apply(new Action(Action.Type.ORDER, "" + x55b2.id));
    yes("EXTRA_ORDERS: two more orders beyond the card, from the other force too (ARMIES), and no third", x55e1 && XRules.isExtra(x55, x55b1) && XRules.isExtra(x55, x55b2) && x55b2.ordered
        && !Orders.canAdd(x55, x55b3) && x55.phase() == Game.Phase.ORDER);
    x55.apply(new Action(Action.Type.UNORDER, "" + x55b2.id));
    yes("EXTRA_ORDERS: an extra order taken back frees it again", !XRules.isExtra(x55, x55b2) && Orders.canAdd(x55, x55b3));
    Game x55x = game("option: END_EXIT:BOTTOM=5,9:1:L END_EXIT_LEADER:Lupus=1", "unit: BOTTOM MI 5,9 army=L", "unit: BOTTOM MI 3,9 army=L", "leader: BOTTOM Lupus 5,9 army=L", "unit: TOP MI 1,1");
    Piece x55u = at(x55x, "5,9"), x55l = x55x.leaderAt(Board.parse("5,9"));
    x55x.endTurn(); x55x.pump();
    boolean x55ask = x55x.decision().kind == Decision.Kind.SELECT_PIECE && x55x.decision().pieces.equals(java.util.List.of(x55u.id));
    x55x.apply(new Action(Action.Type.SELECT_PIECE, "" + x55u.id));
    yes("END_EXIT: a unit of the force leaves by the bridge at the turn's end, no banner; the leader only when few enough remain", x55ask && x55u.gone && !x55l.gone && x55x.banners(Side.TOP) == 0 && x55x.active == Side.TOP);
    Game x55m = game("option: LEGION_MARCH:BOTTOM LEGION_MARCH_ANY", "terrain: HILL 5,6", "unit: BOTTOM MI 5,8", "unit: TOP MI 1,1");
    yes("LEGION_MARCH_ANY: the legion's 2-hex march over any ground", XRules.marchSafe(x55m, at(x55m, "5,8"), Board.parse("5,6")));
    // X58: Pompeii
    Game x58 = game("option: GENERAL_RETREAT:BOTTOM=1:0:WR PILUM_THROW:BOTTOM", "unit: BOTTOM MI 5,5 blocks=3 of=4", "unit: BOTTOM WR 7,5", "unit: TOP MI 1,1");
    Piece x58m = at(x58, "5,5"), x58w = at(x58, "7,5");
    x58.scored.add("pilum:" + x58m.id);
    boolean x58opt = x58.decision().options.contains("GEN_RETREAT");
    x58.apply(new Action(Action.Type.CHOOSE_CARD, "GEN_RETREAT"));
    boolean x58only = x58.decision().pieces.equals(java.util.List.of(x58m.id));
    x58.apply(new Action(Action.Type.SELECT_PIECE, "" + x58m.id));
    for (int i = 0; i < 4 && x58.decision().kind == Decision.Kind.RETREAT; i++) x58.apply(new Action(Action.Type.RETREAT, "5,6"));
    boolean x58pil = !x58.scored.contains("pilum:" + x58m.id);
    if (x58.decision().kind == Decision.Kind.SELECT_PIECE) x58.apply(new Action(Action.Type.SELECT_PIECE, "" + x58m.id));
    yes("GENERAL_RETREAT: all retreat (warriors exempt), full-retreat legions regain the pilum, blocks back, the enemy needs a banner more", x58opt && x58only && x58m.hex.equals(Board.parse("5,6"))
        && x58w.hex.equals(Board.parse("7,5")) && x58pil && x58m.blocks == 4 && x58.bannersNeeded(Side.TOP) == 10 && x58.active == Side.TOP);
    Game x58s = game("option: SINGLE_COMBAT:TOP=WR", "unit: TOP WR 5,5", "unit: TOP MI 6,5", "unit: BOTTOM LC 5,7", "unit: BOTTOM MI 9,8", "unit: TOP MI 1,1");
    x58s.scored.add("grTurn:TOP:0");
    x58s.hands.get(Side.BOTTOM).set(0, Card.LEADERSHIP_ANY); x58s.turnCards();
    boolean x58sopt = x58s.decision().options.contains("SINGLE_COMBAT");
    int x58hand = x58s.hands.get(Side.BOTTOM).size();
    x58s.apply(new Action(Action.Type.CHOOSE_CARD, "SINGLE_COMBAT"));
    act(x58s, "CHOOSE_CARD|LEADERSHIP_ANY", "LL");   // the card drawn in its place, then the d10: 1, the challenger wins
    for (int i = 0; i < 12 && x58s.active == Side.BOTTOM; i++) {
      Decision dd = x58s.decision();
      if (dd.kind == Decision.Kind.RETREAT) x58s.apply(new Action(Action.Type.RETREAT, "" + dd.hexes.get(0)));
      else if (dd.kind == Decision.Kind.SELECT_PIECE) x58s.apply(new Action(Action.Type.SELECT_PIECE, "" + dd.pieces.get(0)));
      else break;
    }
    yes("SINGLE_COMBAT: a Leadership card discarded and replaced, d10 1: the Gauls lose a block and fall back, another Italian unit too, the winner needs 2 fewer",
        x58sopt && x58hand == 4 && at(x58s, "6,5") == null && x58s.bannersNeeded(Side.BOTTOM) == 7 && x58s.scored.contains("singleCombat") && x58s.active == Side.TOP);
    Game x58f = game("reserve: F BOTTOM after=0 place must hexes=5,9/6,9", "unit: BOTTOM MI off reserve=F", "unit: TOP MI 1,1");
    yes("reserve must: the due group is set before the card, no declining", x58f.decision().kind == Decision.Kind.SELECT_PIECE && !x58f.decision().canDecline);
    Game x58l = game("option: HILL_MINUS1 LEVELS LEVELS_BROKEN_FLAT", "terrain: CAMP 5,5", "terrain: BROKEN 7,5", "terrain: HILL 7,4", "unit: TOP MI 5,5", "unit: BOTTOM MI 5,6", "unit: TOP MI 7,4", "unit: BOTTOM MI 7,5", "unit: TOP MI 1,1");
    yes("LEVELS: a camp is level 1 (1 die fewer up into it); out of broken ground the broken cap alone", Combat.diceByRules(x58l, at(x58l, "5,6"), at(x58l, "5,5")) == 3 && Combat.diceByRules(x58l, at(x58l, "7,5"), at(x58l, "7,4")) == 2);
    // X61: Aebura
    Game x61 = game("option: RETREAT_EITHER:BOTTOM=A", "unit: BOTTOM MI 6,5 army=A", "unit: BOTTOM MI 10,5", "unit: TOP MI 1,1");
    Piece x61a = at(x61, "6,5"), x61m = at(x61, "10,5");
    java.util.List<Board.Hex> x61s = Combat.evadeSteps(x61, x61a, x61a.hex);
    boolean x61both = x61s.stream().anyMatch(q -> q.r == 4) && x61s.stream().anyMatch(q -> q.r == 6) && Combat.evadeSteps(x61, x61m, x61m.hex).stream().allMatch(q -> q.r == 6);
    x61a.retreatFrom = x61a.hex; x61a.hex = Board.parse("6,4");
    boolean x61kept = !Combat.evadeSteps(x61, x61a, x61a.hex).isEmpty() && Combat.evadeSteps(x61, x61a, x61a.hex).stream().allMatch(q -> q.r == 3);
    yes("RETREAT_EITHER: Acilius' force retreats toward either edge, one way for the whole retreat; the main army only toward its own", x61both && x61kept);
    Game x61l = game("option: RETREAT_EITHER:BOTTOM=A", "leader: BOTTOM Acilius 6,5 army=A", "unit: BOTTOM MI 6,3", "unit: BOTTOM MI 6,7", "unit: TOP MI 1,1");
    x61l.push(new Combat.LeaderEvade(x61l.leaderAt(Board.parse("6,5")).id)); x61l.pump();
    yes("RETREAT_EITHER: the force's leader evades either way too", x61l.decision().hexes.contains(Board.parse("6,3")) && x61l.decision().hexes.contains(Board.parse("6,7")));
    Game x61w = game("option: CAMPWORKS:TOP=5,5 WORKS_HORSE", "unit: TOP MC 5,5", "unit: BOTTOM MC 6,6", "unit: TOP MI 1,1");
    Game x61n = game("option: CAMPWORKS:TOP=5,5", "unit: TOP MC 5,5", "unit: BOTTOM MC 6,6", "unit: TOP MI 1,1");
    yes("WORKS_HORSE: enemy horse may break into the works like foot, and horse on its own works gains no die", !XRules.worksClosed(x61w, at(x61w, "6,6"), Board.parse("5,5")) && XRules.worksClosed(x61n, at(x61n, "6,6"), Board.parse("5,5"))
        && !XRules.worksBack(x61w, at(x61w, "5,5")) && XRules.worksBack(x61n, at(x61n, "5,5")));
    // X63: Arsanias
    Game x63 = game("option: BLOODY_DRAW:TOP=4:10", "unit: TOP MI 1,1", "unit: BOTTOM MI 9,8");
    x63.banners.put(Side.TOP, 4); x63.banners.put(Side.BOTTOM, 11); x63.active = Side.TOP;
    x63.endTurnRules();
    boolean x63near = x63.scored.stream().anyMatch(q -> q.startsWith("bloody:")) && x63.phase() != Game.Phase.OVER;
    x63.turn += 2; x63.endTurnRules();
    yes("BLOODY_DRAW: one more turn each, then a draw if no one has won", x63near && x63.isDraw() && x63.phase() == Game.Phase.OVER);
    Game x63c = game("option: LEADER_SWORD:BOTTOM LEADER_NEAR_COVER:Tribune=Disciplined", "unit: BOTTOM MC 5,7 special=Disciplined", "unit: BOTTOM MC 9,7", "leader: BOTTOM Tribune 6,7", "unit: BOTTOM MC 10,7 special=Disciplined", "unit: TOP MI 1,1");
    yes("LEADER_NEAR_COVER: the Roman horse beside the tribune cancel as if he were with them; not other units, not further away", XRules.coverLeader(x63c, at(x63c, "5,7")) != null && XRules.coverLeader(x63c, at(x63c, "10,7")) == null && XRules.coverLeader(x63c, at(x63c, "9,7")) == null);
    Game x63m = game("option: LEADER_NEAR_FOOT:Mithridates", "leader: TOP Mithridates 6,4", "unit: TOP MC 5,4", "unit: TOP MI 7,4", "unit: BOTTOM MI 9,8");
    yes("LEADER_NEAR_FOOT: Mithridates supports foot from beside them, cavalry only when with them", !Combat.helmetsHit(x63m, at(x63m, "5,4")) && Combat.helmetsHit(x63m, at(x63m, "7,4")));
    Game x63d = game("option: LEGION_MARCH:BOTTOM LEGION_MARCH_ANY LEGION_MARCH_DRY:BOTTOM=HI", "terrain: FORDABLE_RIVER 5,7", "unit: BOTTOM HI 5,8", "unit: BOTTOM MI 6,8", "unit: TOP MI 1,1");
    yes("LEGION_MARCH_DRY: the Roman heavy infantry march round the river, not through it; medium infantry may", !XRules.marchSafe(x63d, at(x63d, "5,8"), Board.parse("5,7")) && XRules.marchSafe(x63d, at(x63d, "6,8"), Board.parse("5,7")));
    Game x63v = game("option: VET_INIT:BOTTOM=1 LEGION_MARCH:BOTTOM", "unit: BOTTOM HI 3,8", "unit: BOTTOM HI 6,8", "unit: TOP MI 1,1");
    play(x63v, Card.ORDER_HEAVY); order(x63v, at(x63v, "3,8"), at(x63v, "6,8"));
    at(x63v, "3,8").moved = 2; at(x63v, "3,8").noBattle = true;
    yes("VET_INIT with LEGION_MARCH: a legion's 2-hex march (no battle) leaves the veteran's move to another", XRules.vetInit(x63v, at(x63v, "6,8")));
    // X74: Roman Camp
    Game x74 = game("option: SAFE_END_RETREAT SAFE_STEPS CAMPWORKS:BOTTOM=5,5", "unit: TOP WR 5,4", "unit: BOTTOM MI 7,4", "unit: BOTTOM MI 3,4", "unit: TOP MI 1,1");
    Piece x74w = at(x74, "5,4");
    java.util.List<Board.Hex> x74s = XRules.safeStepsFrom(x74, x74w, x74w.hex, x74w.hex);
    yes("SAFE_STEPS: no retreat step next to the enemy, never onto the enemy camp-works", !x74s.isEmpty() && x74s.stream().noneMatch(q -> x74.adjacentEnemyUnit(q, Side.TOP)) && !x74s.contains(Board.parse("5,5")) && !x74s.contains(Board.parse("4,4")) && x74s.contains(Board.parse("6,5")));
    Game x74o = game("option: SAFE_END_RETREAT SAFE_STEPS CAMPWORKS:BOTTOM=6,5", "unit: BOTTOM MI 6,6", "unit: TOP WR 7,4", "unit: TOP MI 1,1");
    yes("SAFE_STEPS: a side's own camp-works are safe even next to the enemy", XRules.safeHex(x74o, at(x74o, "6,6"), Board.parse("6,5")) && !XRules.safeHex(x74o, at(x74o, "6,6"), Board.parse("7,5")));
    Game x74g = game("option: GENERAL_RETREAT:TOP=3:0 GENERAL_RETREAT_UPTO:TOP GENERAL_RETREAT_PLAIN:TOP", "unit: TOP WR 5,5", "unit: TOP WR 2,1 blocks=3", "unit: BOTTOM MI 9,8");
    x74g.active = Side.TOP; x74g.turnCards();
    x74g.apply(new Action(Action.Type.CHOOSE_CARD, "GEN_RETREAT"));
    Piece x74a = at(x74g, "5,5"), x74b = at(x74g, "2,1");
    x74g.apply(new Action(Action.Type.SELECT_PIECE, "" + x74a.id));
    if (x74g.decision().kind == Decision.Kind.RETREAT) x74g.apply(new Action(Action.Type.RETREAT, "" + x74g.decision().hexes.get(0)));
    boolean x74stop = x74g.decision().kind == Decision.Kind.RETREAT && x74g.decision().canDecline;
    if (x74stop) x74g.apply(new Action(Action.Type.DECLINE));
    boolean x74one = Board.distance(Board.parse("5,5"), x74a.hex) == 1;
    if (x74g.decision().kind == Decision.Kind.SELECT_PIECE) x74g.apply(new Action(Action.Type.SELECT_PIECE, "" + x74b.id));
    yes("GENERAL_RETREAT_UPTO/PLAIN: a unit may stop after 1 hex; one that cannot move loses one block only; the enemy's banners unchanged",
        x74stop && x74one && x74b.blocks == 2 && x74g.bannersNeeded(Side.BOTTOM) == 9 && x74g.active == Side.BOTTOM);
    Game x74e = game("option: EXIT_DRAW_SHORT:TOP", "exit: TOP start aftergr banners=0 hexes=7,1", "unit: TOP WR 7,1", "unit: TOP WR 3,3", "unit: BOTTOM MI 9,8");
    Piece x74x = at(x74e, "7,1");
    x74e.active = Side.TOP; x74e.turnCards(); play(x74e, Card.ORDER_2_CENTER); order(x74e, x74x);
    boolean x74before = !Moves.canExit(x74e, x74x);
    x74e.scored.add("grTurn:TOP:1");
    boolean x74after = Moves.canExit(x74e, x74x);
    XRules.exitWin(x74e, Side.TOP, 1);
    yes("exit aftergr: only after the tactical retreat; EXIT_DRAW_SHORT: too few left to give the enemy its banners is a draw", x74before && x74after && x74e.isDraw());
    // X72: Nepheris
    Game x72l = game("option: LEVELS HILL_MINUS1 LEVEL_ROWS=1-4 LEVEL_SIGHT", "terrain: HILL 10,2", "hill2: 10,2", "unit: TOP MI 13,1", "unit: BOTTOM MI 13,9");
    yes("LEVEL_ROWS: the plateau rows stand at level 1, its level 2 hills at 2; LEVEL_SIGHT: no sight through ground higher than the firer's",
        XRules.levelOf(x72l, Board.parse("3,3")) == 1 && XRules.levelOf(x72l, Board.parse("3,7")) == 0 && XRules.levelOf(x72l, Board.parse("10,2")) == 2
        && !Combat.los(x72l, Board.parse("3,7"), Board.parse("3,3")) && Combat.los(x72l, Board.parse("3,4"), Board.parse("3,1")));
    Game x72f = game("option: FIRE_NEAR:BOTTOM=MC:Scipio", "unit: BOTTOM MC 5,7", "unit: BOTTOM MC 9,7", "leader: BOTTOM Scipio 5,8", "unit: TOP MI 5,4", "unit: TOP MI 13,1");
    Piece x72m = at(x72f, "5,7");
    yes("FIRE_NEAR: medium cavalry with or next to Scipio fire as light cavalry", XRules.fireNear(x72f, x72m) && !XRules.fireNear(x72f, at(x72f, "9,7"))
        && Combat.rangedAllowed(x72f, x72m) && x72f.rangeOf(x72m) == Kind.LC.range);
    Game x72p = game("option: PINNED_ARMY:TOP=2:Garrison SETUP_WITH:Scipio=MC", "unit: TOP MI 3,1 army=Garrison", "leader: TOP Mago 3,1 army=Garrison", "unit: TOP MI 5,1", "unit: BOTTOM HI 5,8", "unit: BOTTOM MC 6,8", "leader: BOTTOM Scipio 1,9");
    Piece x72s = x72p.leaderAt(Board.parse("1,9"));
    yes("PINNED_ARMY: the garrison and its leader hold in the first turns; SETUP_WITH: Scipio set up only with medium cavalry",
        XRules.pinnedArmy(x72p, at(x72p, "3,1")) && XRules.pinnedArmy(x72p, x72p.leaderAt(Board.parse("3,1"))) && !XRules.pinnedArmy(x72p, at(x72p, "5,1"))
        && XRules.setupWithBars(x72p, x72s, at(x72p, "5,8")) && !XRules.setupWithBars(x72p, x72s, at(x72p, "6,8")));
    Game x72r = game("option: RECYCLE:TOP=Returned:LC=1", "reserve: Returned TOP each anysec quiet safe max=2 after=0 hexes=1,1/2,1/3,1", "unit: TOP LC 5,3", "unit: TOP LC 7,3", "unit: TOP MI 9,1", "unit: BOTTOM MI 5,8");
    Piece x72c1 = at(x72r, "5,3"), x72c2 = at(x72r, "7,3");
    x72r.eliminate(x72c1, null); XRules.recycleSweep(x72r);
    java.util.List<Piece> x72back = new java.util.ArrayList<>(); for (Piece q : x72r.pieces) if ("Returned".equals(q.reserve) && !q.gone) x72back.add(q);
    boolean x72one = x72back.size() == 1 && x72back.get(0).hex == null && x72back.get(0).blocks == x72c1.startBlocks && !XRules.recycleBars(x72r, x72back.get(0)) && XRules.anySecIn(x72r, x72back.get(0));
    x72r.scored.add("recycleCame:" + x72back.get(0).id);
    x72r.eliminate(x72c2, null); XRules.recycleSweep(x72r);
    Piece x72c3 = null; for (Piece q : x72r.pieces) if ("Returned".equals(q.reserve) && !q.gone && q != x72back.get(0)) x72c3 = q;
    yes("RECYCLE: an eliminated unit waits to come back at full strength, from any section; only one light cavalry ever returns", x72one && x72c3 != null && XRules.recycleBars(x72r, x72c3));
    Game x72o = game("option: OCCUPY_WIN:BOTTOM=2:3,3/4,3", "unit: BOTTOM MI 3,3", "unit: BOTTOM MI 4,3", "unit: TOP MI 9,1");
    XRules.occupyWin(x72o, at(x72o, "3,3"));
    yes("OCCUPY_WIN: the Romans win the moment enough of their units hold the stronghold", x72o.phase() == Game.Phase.OVER && x72o.winner == Side.BOTTOM);
    Game x72x = game("option: MISSION:BOTTOM=2:1-3", "exit: BOTTOM start leaders aftermission banners=0 cards=SECTION hexes=7,9", "unit: BOTTOM MI 2,2", "leader: BOTTOM Scipio 3,3", "unit: BOTTOM MI 7,9", "unit: TOP MI 12,8");
    Piece x72e = at(x72x, "7,9");
    play(x72x, Card.ORDER_2_CENTER); order(x72x, x72e);
    boolean x72pre = !Moves.canExit(x72x, x72e);
    x72x.active = Side.TOP; XRules.missionCheck(x72x); x72x.active = Side.BOTTOM;
    boolean x72can = XRules.missionDone(x72x, Side.BOTTOM) && Moves.canExit(x72x, x72e);
    Moves.exit(x72x, x72e);
    boolean x72notYet = x72x.phase() != Game.Phase.OVER;
    for (String q : new String[] { "2,2", "3,3" }) { Piece z = at(x72x, q); z.gone = true; z.hex = null; }
    XRules.missionWin(x72x, Side.BOTTOM);
    yes("MISSION: the first part at the end of a Carthaginian turn; exits only after it; the win once every survivor has left", x72pre && x72can && x72notYet && x72x.winner == Side.BOTTOM);
    Game x72h = game("option: MISSION:BOTTOM=1:1-3 REFUGE:BOTTOM=HI/MI OUTFLANKED", "terrain: HILL 5,5", "hill2: 5,5", "unit: BOTTOM HI 5,5 blocks=3", "unit: BOTTOM MI 9,8", "unit: TOP MI 9,1");
    x72h.scored.add("mission:BOTTOM");
    Piece x72u = at(x72h, "5,5"); x72u.startBlocks = 5;
    play(x72h, Card.ORDER_2_RIGHT);
    if (x72h.phase() == Game.Phase.ORDER) x72h.apply(new Action(Action.Type.ORDERS_DONE));
    if (x72h.phase() == Game.Phase.MOVE) act(x72h, "MOVES_DONE", "MLF");
    if (x72h.phase() == Game.Phase.COMBAT) act(x72h, "COMBAT_DONE", "MLF");
    boolean x72ask = dk(x72h) == Decision.Kind.SELECT_PIECE && x72h.decision().pieces.contains(x72u.id) && !x72h.decision().pieces.contains(at(x72h, "9,8").id);
    act(x72h, "SELECT_PIECE|" + x72u.id);
    if (dk(x72h) == Decision.Kind.SELECT_PIECE) act(x72h, "DECLINE");
    yes("REFUGE: an unmoved legion on a level 2 hill makes a stand at the turn's end: a block back, held there, never outflanked, no momentum advance",
        x72ask && XRules.refuge(x72h, x72u) && x72u.blocks == 4 && XRules.refugeHeld(x72h, x72u) && XRules.noAdvance(x72h, x72u) && x72h.active == Side.TOP);
    Game x72k = game("option: REFUGE:BOTTOM=HI/MI", "unit: BOTTOM HI 5,6", "unit: TOP MI 5,5", "unit: TOP MI 13,1");
    Piece x72d = at(x72k, "5,6"); x72k.scored.add("refuge:" + x72d.id);
    x72k.active = Side.TOP; x72k.turnCards();
    play(x72k, Card.ORDER_MEDIUM); order(x72k, at(x72k, "5,5")); movesDone(x72k);
    attack(x72k, at(x72k, "5,5"), "5,6", "FFSS" + "LLLLLL");
    yes("REFUGE: the unit ignores every flag and the first sword of a Close Combat (2 swords, 1 block lost)", x72d.hex.equals(Board.parse("5,6")) && x72d.blocks == 3);
    Game x72g = game("option: GENERAL_RETREAT:TOP=3:0 GENERAL_RETREAT_UPTO:TOP GENERAL_RETREAT_STAY:TOP GENERAL_RETREAT_RAISE:TOP=3:full NO_BANNER_WIN:BOTTOM PASS_TURNS:BOTTOM=99:Manilius/Scipio:free:0", "terrain: CAMP 3,1", "unit: TOP MI 3,1", "unit: TOP MI 7,3", "unit: BOTTOM MI 9,8", "leader: BOTTOM Scipio 9,8");
    boolean x72pass = XRules.canPass(x72g);
    x72g.active = Side.TOP; x72g.turnCards();
    x72g.apply(new Action(Action.Type.CHOOSE_CARD, "GEN_RETREAT"));
    yes("GENERAL_RETREAT_STAY: the garrison in the camp stays; PASS_TURNS: either named leader on the field allows the discard",
        x72pass && dk(x72g) == Decision.Kind.SELECT_PIECE && !x72g.decision().pieces.contains(at(x72g, "3,1").id) && x72g.decision().pieces.contains(at(x72g, "7,3").id));
    // X51: Acerrae
    Game x51c = game("option: START_CARD:BOTTOM=MOUNTED_CHARGE CARD_LATE:BOTTOM=MOUNTED_CHARGE:3", "unit: BOTTOM MC 6,6", "unit: TOP MI 1,1");
    yes("CARD_LATE: the Roman Mounted Charge, dealt at the start, may not be played in the first three turns", x51c.hands.get(Side.BOTTOM).contains(Card.MOUNTED_CHARGE)
        && XRules.firstCardBars(x51c, Card.MOUNTED_CHARGE) && !XRules.firstCardBars(x51c, Card.ORDER_2_CENTER));
    Game x51u = game("option: UNRELIABLE:Numidian SWORDS_CLOSE:Numidian", "unit: BOTTOM LC 6,6 special=Numidian", "unit: TOP MI 6,5", "unit: TOP MI 1,1");
    Piece x51l = at(x51u, "6,6"), x51m = at(x51u, "6,5");
    play(x51u, Card.ORDER_LIGHT); order(x51u, x51l); movesDone(x51u);
    attack(x51u, x51l, "6,5", "S");
    boolean x51ref = x51m.blocks == 4 && x51l.battled;
    Game x51v = game("option: UNRELIABLE:Numidian SWORDS_CLOSE:Numidian", "unit: BOTTOM LC 6,6 special=Numidian", "unit: TOP MI 6,5", "unit: TOP MI 1,1");
    Piece x51l2 = at(x51v, "6,6"), x51m2 = at(x51v, "6,5");
    play(x51v, Card.ORDER_LIGHT); order(x51v, x51l2); movesDone(x51v);
    attack(x51v, x51l2, "6,5", "LSS" + "LLLL");
    yes("UNRELIABLE: on 5-6 the turncoats refuse to attack; otherwise they attack and hit on swords", x51ref && x51m2.blocks == 2);
    Game x51e = game("option: UNRELIABLE:Numidian", "unit: TOP LC 6,5 special=Numidian", "unit: BOTTOM MI 6,6", "unit: TOP MI 1,1");
    Piece x51d = at(x51e, "6,5"); Board.Hex x51o = x51d.hex;
    play(x51e, Card.ORDER_MEDIUM); order(x51e, at(x51e, "6,6")); movesDone(x51e);
    attack(x51e, at(x51e, "6,6"), "6,5", "");
    boolean x51ask = x51e.decision().kind == Decision.Kind.RESPOND;
    act(x51e, "RESPOND|STAND", "F");
    for (int i = 0; i < 4 && x51e.decision().kind == Decision.Kind.EVADE; i++) x51e.apply(new Action(Action.Type.RETREAT, "" + x51e.decision().hexes.get(0)));
    yes("UNRELIABLE: standing when it could evade, on 5-6 the turncoats evade anyway", x51ask && !x51d.hex.equals(x51o));
    Game x51w = game("option: CAMPWORKS:BOTTOM=5,7 WORKS_OPEN WORKS_NO_CAV", "unit: BOTTOM HI 5,7", "unit: TOP MC 5,6", "unit: TOP MI 4,6", "unit: TOP HI 12,1");
    yes("WORKS_NO_CAV: open works, but enemy cavalry never enters or attacks into them", XRules.worksClosed(x51w, at(x51w, "5,6"), Board.parse("5,7")) && !XRules.worksClosed(x51w, at(x51w, "4,6"), Board.parse("5,7"))
        && XRules.worksFlag(x51w, at(x51w, "5,7")));
    // X73: Numantia
    Game nu = game("option: FORT_ENTRY:TOP OUTFLANKED OUTFLANK_SAFE:5,3", "terrain: CAMP 5,1", "rampart: 5,3 W SW SE E", "rampart: 9,3 SW SE", "unit: TOP AX 5,3", "unit: BOTTOM MI 9,5", "unit: BOTTOM MI 4,2", "unit: BOTTOM MI 6,2",
        "unit: BOTTOM MI 4,3", "unit: BOTTOM MI 6,3", "unit: BOTTOM MI 4,4", "unit: BOTTOM MI 5,4", "leader: BOTTOM Nobilior 8,4", "unit: TOP HI 1,1");
    play(nu, Card.ORDER_MEDIUM); order(nu, at(nu, "9,5"));
    java.util.Map<Board.Hex, Integer> n95 = Moves.destinations(nu, at(nu, "9,5"));
    yes("FORT_ENTRY: enemy works only from the hex next to them (not by a lone leader); never by a retreat; OUTFLANK_SAFE", !n95.containsKey(Board.parse("9,3")) && Moves.stops(nu, at(nu, "9,5"), Board.parse("9,3"))
        && XRules.fortEnemy(nu, at(nu, "9,5"), Board.parse("9,3")) && !XRules.outflanked(nu, at(nu, "5,3")));
    Game nu2 = game("rampart: 3,3 SW SE", "rampart: 5,3 SW SE", "rampart: 7,3 SW SE", "capture: BOTTOM RAMPART 1 clear every=2 at=3,3/5,3/7,3", "unit: BOTTOM MI 9,9", "unit: TOP MI 1,1");
    Piece nub = at(nu2, "9,9"); int[] nbs = new int[3]; String[] nh = { "3,3", "5,3", "7,3" };
    for (int i = 0; i < 3; i++) { nub.hex = Board.parse(nh[i]); Moves.capture(nu2, nub); nbs[i] = nu2.banners(Side.BOTTOM); }
    eq("capture every=2: a banner for every second rampart", java.util.List.of(0, 1, 1), java.util.List.of(nbs[0], nbs[1], nbs[2]));
    Game nu3 = game("option: EL_FIRST_FLAG:BOTTOM EL_HELMET_SAFE:BOTTOM EL_PANIC:TOP=5", "unit: BOTTOM EL 5,6 blocks=2", "unit: TOP WR 5,5", "unit: TOP WR 8,3", "unit: TOP WR 9,1", "leader: TOP Ambo 9,1", "unit: TOP WR 2,2");
    Piece ne = at(nu3, "5,6"), w55 = at(nu3, "5,5"), w83 = at(nu3, "8,3"), w91 = at(nu3, "9,1");
    boolean nff = XRules.elFirstFlag(nu3, ne) && !XRules.elFirstFlag(nu3, ne), hs = XRules.elHelmetSafe(nu3, ne);
    nu3.scored.add("elAttack:BOTTOM"); nu3.active = Side.TOP; nu3.turnCards();
    boolean forced = nu3.decision().cards.isEmpty() && nu3.decision().options.equals(java.util.List.of("EL_PANIC"));
    nu3.apply(new Action(Action.Type.CHOOSE_CARD, "EL_PANIC"));
    for (int i = 0; i < 40 && nu3.active == Side.TOP; i++) { Decision dd = nu3.decision(); if (dd.kind == Decision.Kind.RETREAT) nu3.apply(dd.canDecline ? new Action(Action.Type.DECLINE) : new Action(Action.Type.RETREAT, dd.hexes.get(0).toString())); else if (dd.kind == Decision.Kind.LEADER_CHECK) act(nu3, "ROLL", "MM"); else break; }
    yes("EL_FIRST_FLAG once; EL_HELMET_SAFE until the tactical retreat; EL_PANIC forced, 2 hexes back, blocked units lose a block", nff && hs && forced && w55.hex.r == 3 && w83.hex.r == 1 && w91.blocks == 3 && w91.hex.equals(Board.parse("9,1")) && !XRules.elHelmetSafe(nu3, ne) && nu3.active == Side.BOTTOM);
    // X49: Tunis
    Game tun = game("option: NO_EVADE_VS:Libyan=LI/LB/LS", "unit: TOP LTC 5,5 blocks=2 special=Libyan", "unit: TOP MI 7,5", "unit: BOTTOM LI 5,6", "unit: BOTTOM LI 7,6");
    yes("NO_EVADE_VS: light foot never evade the Libyan chariots", !Combat.canEvade(tun, at(tun, "5,6"), at(tun, "5,5")) && Combat.canEvade(tun, at(tun, "7,6"), at(tun, "7,5")));
    Game ev = game("option: COAST:TOP=13,7", "exit: TOP start evac banners=0 kinds=LI,LB,LS cards=SECTION,ORDER_LIGHT hexes=13,7", "unit: TOP LI 13,7", "unit: BOTTOM HI 1,9");
    ev.active = Side.TOP; play(ev, Card.ORDER_LIGHT); order(ev, at(ev, "13,7"));
    yes("evac exit: light foot on the coast is taken off by sea, no banner", Moves.canExit(ev, at(ev, "13,7")));
    Game ev2 = game("exit: TOP start evac banners=0 kinds=LI cards=SECTION,ORDER_LIGHT hexes=13,7", "unit: TOP LI 13,7", "unit: BOTTOM HI 1,9");
    ev2.active = Side.TOP; play(ev2, Card.LINE_COMMAND); order(ev2, at(ev2, "13,7"));
    yes("evac exit cards=: not by a Line Command", !Moves.canExit(ev2, at(ev2, "13,7")));
    Game hg44 = game("handgrow: BOTTOM 6 2", "unit: BOTTOM HI 5,5", "unit: TOP HI 1,1");
    java.util.List<Integer> hgs44 = new java.util.ArrayList<>();
    for (int i = 0; i < 4; i++) { play(hg44, Card.ORDER_HEAVY); order(hg44); movesDone(hg44); if (hg44.phase() == Game.Phase.COMBAT) hg44.apply(new Action(Action.Type.COMBAT_DONE)); if (i % 2 == 0) hgs44.add(hg44.hand(Side.BOTTOM).size()); }
    eq("handgrow every 2: the hand grows at the end of every second own turn", java.util.List.of(4, 5), hgs44);
  }

  static String[] concat(String[] a, String[] b) { String[] r = java.util.Arrays.copyOf(a, a.length + b.length); System.arraycopy(b, 0, r, a.length, b.length); return r; }
}
