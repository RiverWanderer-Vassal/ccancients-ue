// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.engine;

import ccue.engine.Side;
import ccaue.engine.Board.Flank;
import ccaue.engine.Board.Hex;
import ccaue.engine.Types.*;
import java.util.*;

/**
 * The AI opponent, first level, for CCA (cc-ue-core {@code docs/ai-opponent.md}; built on core's {@code ccue.ai.Bot}
 * seam, like CCN's HeuristicBot). A heuristic player for the standard two-player game that answers every decision:
 * <ul>
 * <li>cards by what they could order (units in the named sections, troop types, a leader's group, the tactic's
 *     effect), each unit judged by the expected hits it could make this turn;</li>
 * <li>orders to the units with the most potential; moves weighing the best attack from a hex against what the
 *     enemy could put on it, support from friends, and ground gained;</li>
 * <li>battles by expected hits and the chance of a banner, less the battle back; Close Combat against a unit that may
 *     evade is worth less;</li>
 * <li>the defender's choices: First Strike when its battle back would hurt, evasion when the attack would cost more
 *     than evading; flags ignored, retreats and evasions toward safety and friends, leaders onto friendly units,
 *     Momentum Advances and bonus Close Combats when they gain.</li>
 * </ul>
 * Expected hits come from the engine's own dice count ({@code Combat.Strike.dice}) and the die's faces (rule book:
 * the target's colour, swords in Close Combat for units that hit on them, leader helmets with a leader beside),
 * never re-derived. It sees only its own hand. Epic (two-player, one side's Overall Commander and Field Generals
 * together) plays with the same judgement plus a first Epic level ({@link #epicPlay}: written by the CCA thread at
 * Mark's request, 13 Nov 2026, for the bot thread to improve). The solo card systems and anything else it has no rule
 * for get a random legal answer, with an empty {@link #reason()} (the harness counts those).
 */
public final class HeuristicBot implements ccue.ai.Bot<Game, Action> {
  static double w(String k, double d) { String v = System.getProperty("ai." + k); return v == null ? d : Double.parseDouble(v); }
  boolean GROUP_FIRST = w("group", 1) > 0, ADV_RISK = w("advrisk", 1) > 0;   // issue 220 fixes, switchable for paired tests
  double W_DANGER = w("danger", 0.6), W_SUPPORT = w("support", 0.15), W_CLOSER = w("closer", 0.08), W_BANNER = w("banner", 2.5),
    W_BACK = w("back", 0.9), MIN_ATTACK = w("minAttack", -0.3),
    W_URGE = w("urge", 0.03), URGE_FROM = w("urgeFrom", 8),
    // Epic: a card played is a card less in hand, and Command is the hand size (Mark, Issus Game 011: "Why waste Clash
    // of Shields - a lower Command (hand size) is a hindrance in itself"); and a section given a card loses its Field
    // General's Initiative roll (EP3, 0.1.94)
    W_CARD = w("card", 0.5), W_HOLD = w("hold", 1.0), W_INIT = w("init", 1.0), INIT_SKIP = w("initSkip", 0), W_LEADER_TARGET = w("leaderTarget", 0.05), W_ARMY = w("army", 1.5),
    W_BLOCKED = w("blocked", 1.0);   // flags against a unit with no retreat (strategies FAQ tip 22; 1.0 measured 22 Nov 2026)

  /** Turn planner stances (0.1.302): W_FOCUS values a close combat by the chance friends still to fight finish the
   *  target (ganging up); PILA_STAND false stops heavy units with pila standing off at range 2 instead of closing in.
   *  The weights above are per bot so {@link #stance} can vary them; the defaults are the plain bot's, unchanged. */
  double W_FOCUS = 0; boolean PILA_STAND = true;
  /** Number of stances {@link TurnPlanner} weighs for each card. */
  static final int STANCES = 3;
  /** What coming onto the battlefield from off it is worth, before the hex it comes to (ai.enter; 0 keeps the old bot, which never entered). */
  double W_ENTER = Double.parseDouble(System.getProperty("ai.enter", "3"));
  /** What calling in a reserve is worth for each unit it brings (ai.call; a reserve that comes as a whole takes the card's
   *  whole order, so it is weighed against the units on the battlefield by its size; 0 keeps the old flat 0.4). */
  double W_CALL = Double.parseDouble(System.getProperty("ai.call", "0.5"));
  /** The bot in one of the turn's stances: 0 as the plain bot, 1 assault (close in, gang up, accept risk), 2 advance
   *  together (closer, supported). Found by the planner review of 9 Dec 2026 (bot-review/planner-prototype). */
  static HeuristicBot stance(int i) {
    HeuristicBot b = new HeuristicBot();
    if (i == 1) { b.W_DANGER = 0.25; b.W_BACK = 0.6; b.W_CLOSER = 0.25; b.MIN_ATTACK = -1.0; b.PILA_STAND = false; b.W_FOCUS = 0.6; }
    if (i == 2) { b.W_DANGER = 0.35; b.W_CLOSER = 0.3; b.W_SUPPORT = 0.3; b.PILA_STAND = false; }
    return b;
  }
  private String reason = "";
  public String reason() { return reason; }

  public Action choose(Game g, Random r) {
    reason = "";
    try {
      Action a = decide(g, r);
      if (a != null) return a;
    } catch (RuntimeException e) { /* a rule it does not know: random below */ }
    reason = "";
    return new RandomPlayer(r).choose(g);
  }

  private Action decide(Game g, Random r) {
    Decision d = g.decision(); if (d == null) return null;
    if (g.solo != null) return null;   // the solo card systems: random
    switch (d.kind) {
      case EPIC_PLAY: return epicPlay(g, d);
      case EPIC_INITIATIVE: return epicInitiative(g, d);
      case EPIC_KEEP: return epicKeep(g, d);
      case PLAY_CARD: if (d.options.contains("RESERVE")) { reason = "makes the Elephant Reserve Move"; return new Action(Action.Type.CHOOSE_CARD, "RESERVE"); }   // X09
        for (String o : d.options) if (o.startsWith("GROUP:")) { reason = "picks the reinforcements"; return new Action(Action.Type.CHOOSE_CARD, o); }   // JD68
        for (String o : d.options) if (o.startsWith("ENTRY:")) { reason = "picks its entry hex"; return new Action(Action.Type.CHOOSE_CARD, d.options.get(r.nextInt(d.options.size()))); }   // JD22
        if (d.options.contains("FIRST_CHARGE")) { reason = "charges at once"; return new Action(Action.Type.CHOOSE_CARD, "FIRST_CHARGE"); }   // JD31
        if (d.options.contains("TURN_FIGHT")) { reason = "turns and fights"; return new Action(Action.Type.CHOOSE_CARD, "TURN_FIGHT"); }   // JD149
        if (d.options.contains("ARRIVE")) { reason = "calls in its reserve"; return new Action(Action.Type.CHOOSE_CARD, "ARRIVE"); }   // JD110
        if (d.options.contains("DEVOTIO")) { reason = "makes the Act of Devotio"; return new Action(Action.Type.CHOOSE_CARD, "DEVOTIO"); }   // JD19, JD23: a banner and a turn of leader hits
        if (d.options.contains("REPLACE")) { reason = "brings on replacements"; return new Action(Action.Type.CHOOSE_CARD, "REPLACE"); }   // X18
        if (d.options.contains("EL_PANIC") && d.cards.isEmpty()) { reason = "must make its tactical retreat"; return new Action(Action.Type.CHOOSE_CARD, "EL_PANIC"); }   // X73
        if (d.options.contains("REINF")) { reason = "brings on its reinforcements"; return new Action(Action.Type.CHOOSE_CARD, "REINF"); }   // X68
        if (d.options.contains("ENTER")) { reason = "brings its off-map units on"; return new Action(Action.Type.CHOOSE_CARD, "ENTER"); }   // X57
        if (d.options.contains("SKIP_CARD") && d.cards.isEmpty()) { reason = "has no second card to play"; return new Action(Action.Type.CHOOSE_CARD, "SKIP_CARD"); }   // X50
        if (d.options.contains("PAUSE") && XRules.pauseGain(g) >= 3) { reason = "pauses to regroup"; return new Action(Action.Type.CHOOSE_CARD, "PAUSE"); }   // X22
        if (d.options.contains("TRICK")) { reason = "plays the Punic trick"; return new Action(Action.Type.CHOOSE_CARD, "TRICK"); }   // X12
        if (d.options.contains("MARCH")) { int near = 0; for (Piece u : g.units(d.side)) if (u.kind == Kind.HI && u.blocks >= 3 && g.nearestEnemy(u.hex, d.side) <= 3) near++; if (near >= 2) { reason = "marches the African infantry"; return new Action(Action.Type.CHOOSE_CARD, "MARCH"); } }   // X12
        return playCard(g, d);
      case ORDER: return order(g, d);
      case MOVE: return move(g, d);
      case COMBAT: return combat(g, d);
      case RESPOND: if (d.options.size() == 1 && (d.options.contains("READY") || d.options.contains("SEEN"))) return new Action(Action.Type.RESPOND, d.options.get(0)); return respond(g, d);   // Confirmed rolls: the bot goes on at once
      case BATTLE_BACK: reason = "battles back"; return new Action(Action.Type.RESPOND, "BATTLE_BACK");
      case FIRE_OR_CLOSE: { Piece fa = g.piece(d.subject); boolean fire = fa != null && (fa.kind == Kind.LI || fa.kind == Kind.LB || fa.kind == Kind.LS || fa.kind == Kind.LC); reason = fire ? "fires at close range" : "closes"; return new Action(Action.Type.RESPOND, fire ? "FIRE" : "CLOSE"); }   // X53: light troops fire, auxilia close   // RV1 (game thread, 18 Nov 2026): always, for now
      case CARD_AS: {   // BS08: a Mounted Charge when most of the units it could order are mounted
        if (d.options.contains("ACCEPT_DUEL")) { boolean ok = g.commandNow(d.side) > g.commandNow(d.side.other()); reason = ok ? "accepts the duel" : "refuses the duel"; return new Action(Action.Type.RESPOND, ok ? "ACCEPT_DUEL" : "REFUSE_DUEL"); }   // RH: the challenger rolls one die more
        if (d.options.contains("LINE_RUN")) { reason = "makes the run"; return new Action(Action.Type.RESPOND, "LINE_RUN"); }   // GC05
        if (d.options.contains("RELEASE")) { reason = "releases the held force"; return new Action(Action.Type.RESPOND, "RELEASE"); }   // JB06: Asellus' outflanking force
        if (d.options.contains("ONE_UNIT")) { reason = "plays the card as it is"; return new Action(Action.Type.RESPOND, "AS_PLAYED"); }   // JB01: the minimum move only when nothing else serves (not judged yet)
        int m = 0, n = 0; for (Piece u : g.units(d.side)) { n++; if (u.kind.mounted()) m++; }
        String o = 2 * m >= n && d.options.size() > 1 ? d.options.get(1) : "AS_PLAYED";
        reason = "plays the card " + (o.equals("AS_PLAYED") ? "as it is" : "as " + o); return new Action(Action.Type.RESPOND, o);
      }
      case DEFECT: {   // RV1, 607: the strongest enemy unit changes sides
        int pick = d.pieces.get(0); for (int id : d.pieces) if (g.piece(id).blocks > g.piece(pick).blocks) pick = id;
        reason = "takes over " + label(g.piece(pick)); return new Action(Action.Type.SELECT_PIECE, String.valueOf(pick));
      }
      case RAMPAGE_ORDER: {   // RV1: the enemy's units first, so a banner it wins comes before its own losses
        int pick = d.pieces.get(0); for (int id : d.pieces) if (g.piece(id).side != d.side) { pick = id; break; }
        reason = "rampage rolls against " + label(g.piece(pick)) + " first"; return new Action(Action.Type.SELECT_PIECE, String.valueOf(pick));
      }
      case IGNORE_FLAGS: reason = "ignores " + d.max + " flag(s)"; return new Action(Action.Type.IGNORE_FLAGS, String.valueOf(d.max));
      case RETREAT: case EVADE: return retreat(g, d);
      case LEADER_RETREAT: return leaderRetreat(g, d);
      case ADVANCE: return advance(g, d);
      case BONUS_ATTACK: return bonus(g, d);
      case LEADER_CHECK: reason = "rolls the leader check"; return new Action(Action.Type.ROLL);
      case SELECT_PIECE: return selectPiece(g, d);
      case PLACE_LEADER: return placeLeader(g, d);
      case CHAMPION_BLOCK: return champion(g, d);
      default: return null;
    }
  }

  // ================================================================ dice and hits

  /** The engine's dice for a strike by {@code a} standing on {@code from} (moved there if it is not its hex) at {@code d}. */
  int dice(Game g, Piece a, Hex from, Piece d, Combat.Strike.Type type) {
    Hex ah = a.hex; int am = a.moved;
    try {
      if (!from.equals(ah)) { a.hex = from; a.moved = Math.max(1, am + Board.distance(ah, from)); }
      return Math.max(0, new Combat.Strike(new Combat.Seq(), a, d, type).dice(g, a, d));
    } finally { a.hex = ah; a.moved = am; }
  }
  /** Chance one die hits {@code d}: its colour; swords in Close Combat (less what it ignores); helmets with a leader by. */
  double hitP(Game g, Piece a, Piece d, boolean close) {
    if (d.isLeader()) return 1 / 6.0;
    double p = 1 / 6.0;
    if (close && a.kind.swordHits()) { int ig = d.kind.ignoresSwords(); p += ig >= 99 ? 0 : ig > 0 ? 1 / 12.0 : 1 / 6.0; }
    if (close && helmets(g, a)) p += 1 / 6.0;
    return p;
  }
  boolean helmets(Game g, Piece a) {
    if (a.leaderHitsAlways()) return true;
    if (a.kind.elephant() || a.hex == null) return false;
    if (g.attachedLeader(a) != null) return true;
    for (Hex n : g.board.neighbours(a.hex)) { Piece l = g.leaderAt(n); if (l != null && l.side == a.side) return true; }
    return false;
  }
  /** Chance of at least k hits from n dice of probability p each. */
  static double atLeast(int n, double p, int k) {
    if (k <= 0) return 1; if (k > n) return 0;
    double t = 0;
    for (int i = k; i <= n; i++) t += choose(n, i) * Math.pow(p, i) * Math.pow(1 - p, n - i);
    return t;
  }
  static double choose(int n, int k) { double c = 1; for (int i = 1; i <= k; i++) c = c * (n - k + i) / i; return c; }

  /** A strike's worth to the attacker: hits (capped at the blocks), a banner's chance, less the battle back and its banner. */
  double attackValue(Game g, Piece a, Hex from, Piece d) {
    Hex ah = a.hex; int am = a.moved;
    try {
      if (!from.equals(ah)) { a.hex = from; a.moved = Math.max(1, am + Board.distance(ah, from)); }
      boolean close = Board.distance(from, d.hex) == 1 && !Siege.across(g, from, d.hex);   // GC04: over the wall only fire
      int n = Math.max(0, new Combat.Strike(new Combat.Seq(), a, d, close ? Combat.Strike.Type.CLOSE : Combat.Strike.Type.RANGED).dice(g, a, d));
      if (n == 0) return -0.5;
      double p = hitP(g, a, d, close);
      int blocks = d.isLeader() ? 1 : d.blocks;
      double kill = atLeast(n, p, blocks), hits = Math.min(n * p, blocks);
      double v = (d.isLeader() ? 0 : hits) + W_BANNER * kill + 0.15 * n / 6.0;   // flags push it back
      // a unit that cannot retreat takes its flags as hits (CCA strategies FAQ tip 22): each flag costs the hexes it cannot go back
      if (W_BLOCKED > 0 && !d.isLeader() && kill < 0.99) {
        int need = d.kind.retreat, got = reach(g, d, d.hex, need);
        if (got < need) v += W_BLOCKED * Math.min(d.blocks - hits, n / 6.0 * (need - got)) * (1 + W_BANNER * 0.3 / Math.max(1, d.blocks));
      }
      if (W_FOCUS > 0 && !d.isLeader() && close) {
        double extra = 0;
        for (Piece f : g.units(a.side)) { if (f == a || !f.ordered || f.battled || f.kind == null) continue; int df = Board.distance(f.hex, d.hex);
          if (df == 1) extra += f.kind.cc; else if (!f.moveDone && df <= Math.max(1, f.kind.moveBattle) + 1) extra += 0.5 * f.kind.cc; }
        if (extra > 0) v += W_FOCUS * W_BANNER * (atLeast(n + (int) Math.round(extra), p, blocks) - kill);
        if (d.blocks < d.startBlocks) v += W_FOCUS * 0.3 * (d.startBlocks - d.blocks);
      }
      Piece lead = d.isLeader() ? null : g.attachedLeader(d);
      // its leader may fall: a leader check on each hit (two helmets on two dice) and one die when the unit is
      // eliminated; a leader lost is a Victory Banner. Mark (Issus Game 011, cc-ue-issues #38): "If it's all the same -
      // targetting a unit with attached leader is better ... Also, helps discourage leaders staying near the action".
      // Mark, 20 Nov 2026: that is for ranged fire, and for Close Combat only when the unit is likely to be eliminated;
      // otherwise a unit with or beside a leader is the worse target for its battle back (its helmets hit: hitP below).
      if (lead != null && (!close || kill >= 0.5)) { double any = 1 - Math.pow(1 - p, n); v += (W_BANNER + 0.5) * (kill / 6 + Math.max(0, any - kill) / 36) + W_LEADER_TARGET; }
      if (close && !d.isLeader()) {
        if (Combat.canEvade(g, d, a)) v *= 0.55;   // it may evade (fewer hits; the attacker may still advance)
        else {
          int bb = Math.max(0, new Combat.Strike(new Combat.Seq(), d, a, Combat.Strike.Type.BATTLE_BACK).dice(g, d, a));
          double bp = hitP(g, d, a, true), survive = 1 - kill;
          // after the hits it may have fewer blocks, and flags may push it back: battle back about two times in three
          double back = survive * 0.65 * (Math.min(bb * bp, a.blocks) + W_BANNER * atLeast(bb, bp, a.blocks));
          v -= W_BACK * back;
        }
      }
      return v;
    } finally { a.hex = ah; a.moved = am; }
  }

  /** The best strike a unit could make from a hex (Close Combat if an enemy is next to it, else ranged), and at whom. */
  double bestShot(Game g, Piece p, Hex h, boolean mayBattle, Piece[] at) {
    if (!mayBattle || p.isLeader() || p.kind == null) return 0;
    double best = 0; boolean adj = false;
    for (Hex n : g.board.neighbours(h)) {
      Piece e = Combat.enemyAt(g, n, p.side); if (e == null) continue;
      if (!e.isLeader()) adj = true;
      if (!Combat.closeAllowed(g, p) && p.ordered) continue;
      double v = attackValue(g, p, h, e); if (v > best) { best = v; if (at != null) at[0] = e; }
    }
    if (adj || !p.missile()) return best;
    if (p.ordered && !Combat.rangedAllowed(g, p)) return best;
    Hex ph = p.hex;
    try {
      p.hex = h;
      for (Piece e : g.pieces) {
        if (e.gone || e.hex == null || e.side == p.side || (e.isLeader() && !g.isLoneLeader(e))) continue;
        int dist = Board.distance(h, e.hex);
        if (dist < 2 || dist > p.range() || !Combat.los(g, h, e.hex)) continue;
        p.hex = ph; double v = attackValue(g, p, h, e); p.hex = h;
        if (v > best) { best = v; if (at != null) at[0] = e; }
      }
    } finally { p.hex = ph; }
    return best;
  }

  /** What the enemy could put on this unit standing on {@code h} next turn (hits, and banner risk), roughly. */
  double danger(Game g, Piece p, Hex h) {
    if (p.isLeader()) return 0;
    Hex ph = p.hex; double t = 0;
    try {
      p.hex = h;
      for (Piece e : g.units(p.side.other())) {
        int dist = Board.distance(e.hex, h); double hits;
        if (dist == 1) { int n = dice(g, e, e.hex, p, Combat.Strike.Type.CLOSE); hits = n * hitP(g, e, p, true); t += Math.min(hits, p.blocks) + W_BANNER * atLeast(n, hitP(g, e, p, true), p.blocks); continue; }
        if (e.missile() && dist <= e.range() && Combat.los(g, e.hex, h)) { hits = 2 / 6.0; t += 0.8 * hits; continue; }
        int reach = e.kind.moveBattle + 1;
        if (dist <= reach && !e.kind.warMachine() && e.kind.cc > 0) { hits = e.kind.cc * hitP(g, e, p, true); t += 0.45 * (Math.min(hits, p.blocks) + W_BANNER * atLeast(e.kind.cc, hitP(g, e, p, true), p.blocks)); }
      }
    } finally { p.hex = ph; }
    return 0.5 * t;   // the enemy orders only some of its units
  }
  static int distEnemy(Game g, Hex h, Side s) { int d = 99; for (Piece e : g.units(s.other())) d = Math.min(d, Board.distance(e.hex, h)); return d; }
  int friends(Game g, Hex h, Side s, Piece self) { int n = 0; for (Hex x : g.board.neighbours(h)) { Piece u = g.unitAt(x); if (u != null && u.side == s && u != self) n++; } return n; }

  /**
   * The pull toward the enemy grows after the opening: tournament players finish in about 9 turns a side, and two
   * cautious bots can otherwise face each other for ever (a 3,000-turn stand-off in 002 Crimissos River).
   */
  double closer(Game g, Side s) { return W_CLOSER + W_URGE * Math.max(0, g.sideTurns(s) - URGE_FROM); }
  /** A hex's worth to a unit: its best strike less the danger, with support and ground gained. */
  double hexValue(Game g, Piece p, Hex h, boolean mayBattle) {
    double v = bestShot(g, p, h, mayBattle, null) - W_DANGER * danger(g, p, h) + W_SUPPORT * Math.min(2, friends(g, h, p.side, p));
    int de = distEnemy(g, h, p.side);
    if (!(p.missile() && de >= 2 && de <= p.range() && (PILA_STAND || p.kind.weight == Weight.LIGHT))) v -= closer(g, p.side) * Math.min(8, de);
    if (p.blocks <= 1) v -= 0.3 * Math.max(0, 4 - de);   // a unit near its end keeps away
    if (W_HOLD > 0) v += W_HOLD * objective(g, p, h);   // Yukibot games (Ilerda, 9 Dec 2026): it takes the banner hillock on turn 2
    if (g.onBeach(p, h)) v -= 5;   // TT42: off the beach, or lose 2 blocks
    if (g.hillByPending(p.side)) {   // JD88: a unit must reach a hill in time
      int d = 99; for (int c = 1; c <= g.board.cols; c++) for (int r = 1; r <= g.board.rows; r++) { Hex x = Board.hex(c, r); if (x != null && g.board.onBoard(x) && g.board.terrain(x) == Board.Terrain.HILL) d = Math.min(d, Board.distance(x, h)); }
      if (d < 99) v += d == 0 ? 4 : -0.5 * d;
    }
    return v;
  }

  /** What standing on h is worth for the scenario's objectives: a hex that wins banners while held (hold:), or one that
   *  denies them to the enemy, and the enemy camp hexes a camp raid needs (campraid:). In banners, roughly. */
  double objective(Game g, Piece p, Hex h) {
    if (h == null || p.isLeader()) return 0;
    double v = 0;
    for (Scenario.Hold hd : g.scenario.holds) {
      boolean in = hd.hexes.isEmpty() ? hd.terrain != null && g.board.terrain(h) == hd.terrain : hd.hexes.contains(h);
      if (!in) continue;
      v += hd.side == p.side ? hd.banners : 0.8 * hd.banners;   // own objective, or keeping the enemy from it
    }
    for (Scenario.CampRaid c : g.scenario.campRaids) if (c.side == p.side && c.hexes.contains(h)) v += 0.6 * c.banners;
    return v;
  }

  // ================================================================ cards and orders

  /** A unit's worth to order this turn: the best strike it could reach, or getting a weak unit out of danger. */
  double unitPotential(Game g, Piece p) {
    if (p.isLeader() || p.hex == null || p.kind == null) return 0;
    double here = bestShot(g, p, p.hex, true, null), best = here;
    int move = Math.max(1, p.kind.moveBattle);
    for (Piece e : g.units(p.side.other())) {
      int dist = Board.distance(p.hex, e.hex);
      if (dist >= 2 && dist <= move + 1) {
        double v = 0.75 * p.kind.cc * hitP(g, p, e, true) + W_BANNER * 0.5 * atLeast(p.kind.cc, hitP(g, p, e, true), e.blocks);
        best = Math.max(best, v);
      }
      if (p.missile() && dist > p.range() && dist <= p.range() + p.kind.move) best = Math.max(best, 0.6 * 1 / 6.0 * 1);
    }
    double esc = p.blocks <= 2 ? 0.4 * danger(g, p, p.hex) : 0;
    return Math.max(best, esc) + 0.1;
  }

  /** The best n of these units' potentials, added. */
  /** Double Time and Line Command order linked foot units: the best linked group's top n potentials (issue 220: the
   *  sum of the army's best foot units counted units that could never be ordered together). */
  double linkedBest(Game g, Collection<Piece> us, Map<Piece, Double> pot, double mult, int n, boolean dt) {
    double best = 0; Set<Piece> seen = new HashSet<>();
    for (Piece p : us) {
      if (!linkFoot(g, p, dt) || !seen.add(p)) continue;
      List<Double> v = new ArrayList<>(); Deque<Piece> q = new ArrayDeque<>(); q.add(p);
      while (!q.isEmpty()) { Piece x = q.poll(); v.add(pot.getOrDefault(x, 0.0) * mult);
        for (Hex h : g.board.neighbours(x.hex)) { Piece u = g.unitAt(h); if (u != null && us.contains(u) && linkFoot(g, u, dt) && seen.add(u)) q.add(u); } }
      best = Math.max(best, topSum(v, n));
    }
    return best;
  }
  static boolean linkFoot(Game g, Piece p, boolean dt) { return p.hex != null && !p.isLeader() && p.kind != null && p.kind.foot && !(dt && XRules.noDoubleTime(g, p)); }
  /** The first order of a Double Time or Line Command play: a unit is worth its linked group's best units. */
  double groupWorth(Game g, Piece first) {
    boolean dt = g.effective == Card.DOUBLE_TIME;
    List<Piece> us = new ArrayList<>(); Map<Piece, Double> pot = new HashMap<>();
    Deque<Piece> q = new ArrayDeque<>(); q.add(first); us.add(first);
    while (!q.isEmpty()) { Piece x = q.poll(); for (Hex h : g.board.neighbours(x.hex)) { Piece u = g.unitAt(h); if (u != null && u.side == first.side && !u.ordered && linkFoot(g, u, dt) && !us.contains(u)) { us.add(u); q.add(u); } } }
    for (Piece u : us) pot.put(u, u == first ? 0 : unitPotential(g, u));
    List<Double> v = new ArrayList<>(pot.values()); return unitPotential(g, first) + topSum(v, (dt ? 4 : 5) - 1);
  }
  static double topSum(List<Double> vals, int n) { vals.sort(Collections.reverseOrder()); double t = 0; for (int i = 0; i < Math.min(n, vals.size()); i++) t += vals.get(i); return t; }

  double cardScore(Game g, Side s, Card c, Map<Piece, Double> pot) {
    List<Piece> us = g.units(s);
    int cmd = g.commandCards(s);
    switch (c.group) {
      case SECTION: {
        double t = 0; Set<Piece> used = new HashSet<>();
        for (Flank f : Flank.values()) {
          int n = c.orders(f); if (n == 0) continue;
          List<Piece> in = new ArrayList<>(); for (Piece p : us) if (!used.contains(p) && g.board.flanks(p.hex, s).contains(f)) in.add(p);
          in.sort((a, b) -> Double.compare(pot.get(b), pot.get(a)));
          for (int i = 0; i < Math.min(n, in.size()); i++) { t += pot.get(in.get(i)); used.add(in.get(i)); }
          if (in.isEmpty()) t += 0;
        }
        return t;
      }
      case TROOP: {
        List<Double> v = new ArrayList<>(); for (Piece p : us) if (Orders.troopFits(c, p.kind)) v.add(pot.get(p));
        return topSum(v, cmd);
      }
      case LEADERSHIP: {
        double best = 0;
        for (Piece l : g.own(s)) {
          if (!l.isLeader()) continue;
          Flank need = c.inspiredFlank(); if (!g.inFlank(need, l.hex, s)) continue;
          List<Double> v = new ArrayList<>(); for (Piece p : us) if (Board.distance(p.hex, l.hex) <= 2) v.add(pot.get(p) * (Board.distance(p.hex, l.hex) <= 1 ? 1 : 0.8));
          best = Math.max(best, topSum(v, c.linkedHexes() + 1));
        }
        return best;
      }
      default:
    }
    switch (c) {
      case CLASH_OF_SHIELDS: { double t = 0; for (Piece p : us) if (g.adjacentEnemyUnit(p.hex, s)) t += pot.get(p) * 1.6 + 0.2; return t; }
      case DARKEN_THE_SKY: { double t = 0; for (Piece p : us) if (p.missile()) { Piece[] at = new Piece[1]; t += 1.6 * bestShot(g, p, p.hex, true, at); } return t; }
      case MOUNTED_CHARGE: { List<Double> v = new ArrayList<>(); for (Piece p : us) if (p.kind.mounted() || p.hoplite) v.add(pot.get(p) * 1.3); return topSum(v, cmd); }
      case MOVE_FIRE_MOVE: { List<Double> v = new ArrayList<>(); for (Piece p : us) if (p.missile()) v.add(pot.get(p) * 0.9 + 0.2); return topSum(v, cmd); }
      case DOUBLE_TIME: return linkedBest(g, us, pot, 1.1, 4, true);   // linked foot units only (issue 220)
      case LINE_COMMAND: return linkedBest(g, us, pot, 0.6, 5, false);
      case I_AM_SPARTACUS: { List<Double> v = new ArrayList<>(); for (Piece p : us) v.add(pot.get(p) * 1.2); return topSum(v, 2); }
      case RALLY: { double t = 0; for (Piece p : us) t += 0.35 * Math.max(0, p.startBlocks - p.blocks); return Math.min(t, 0.8 * cmd); }
      case COUNTER_ATTACK: { Card last = g.played(); return last == null || last == Card.COUNTER_ATTACK ? 0.5 : 0.9 * cardScore(g, s, last.mirrored(), pot); }
      case PART_RANKS: case RETIRE_REFORM: { List<Double> v = new ArrayList<>(); for (Piece p : us) v.add(pot.get(p) * 0.5); return topSum(v, 3); }
      case FIRST_STRIKE: return 0.05;   // kept for the reaction it is made for
      default: return 0.3;
    }
  }

  Action playCard(Game g, Decision d) {
    Side s = d.side; Map<Piece, Double> pot = new HashMap<>();
    for (Piece p : g.units(s)) pot.put(p, unitPotential(g, p));
    Card best = null; double bv = -1e9;
    for (Card c : d.cards) { double v = cardScore(g, s, c, pot); if (v > bv) { bv = v; best = c; } }
    if (best == null) return null;
    reason = String.format(Locale.ROOT, "plays %s (worth %.1f)", best.title, bv);
    return new Action(Action.Type.PLAY_CARD, best.name());
  }

  /** A reserve called in: one unit's worth if it comes unit by unit, else its units' worth (it is the whole order). */
  double reserveWorth(Game g, Piece p) {
    if (W_CALL <= 0) return 0.4;
    if (Orders.eachReserve(g, p)) return Math.max(0.4, W_CALL);
    int n = 0; for (Piece q : g.reserves(p.side)) if (!q.isLeader() && p.reserve != null && p.reserve.equals(q.reserve)) n++;
    return Math.max(0.4, W_CALL * n);
  }

  Action order(Game g, Decision d) {
    boolean leadership = d.msg != null && "prompt.orderLeadership".equals(d.msg.key);
    boolean must = d.options.contains("MUST_ORDER");   // Epic dice: every die that can order must
    Piece best = null; double bv = -1e9;
    for (int id : d.pieces) {
      Piece p = g.piece(id); double v;
      if (g.epic != null && p.hex != null && !g.epic.inSecs(g, p) && !must) continue;   // Epic: never widen a card by accident (the spans are chosen when it is played)
      if (p.ship) v = fleetExit(g, p.side) != null && shipGoal(g, p) > 0 ? 0.3 : -1;   // BR08: a ship sails to the marshes' shore
      else if (p.wagon) v = Wagons.exitRule(g, p) != null ? 0.3 : -1;   // Expansion 4: a wagon is worth an order only on its way off (406)
      else if (p.hex == null) v = reserveWorth(g, p);   // a reserve called in
      else if (leadership && p.isLeader()) { v = 0; for (Piece u : g.units(p.side)) if (Board.distance(u.hex, p.hex) <= 2) v += unitPotential(g, u); }
      else if (p.isLeader()) v = g.isLoneLeader(p) && distEnemy(g, p.hex, p.side) > 1 ? 0.15 : -1;
      else if (GROUP_FIRST && !g.oneUnitChoice && (g.effective == Card.DOUBLE_TIME || g.effective == Card.LINE_COMMAND) && Orders.orderedCount(g) == 0 && linkFoot(g, p, g.effective == Card.DOUBLE_TIME)) v = groupWorth(g, p);   // issue 220
      else v = unitPotential(g, p);
      if (v > bv) { bv = v; best = p; }
    }
    if (best == null || (bv < 0.05 && !must)) { reason = "orders done"; return new Action(Action.Type.ORDERS_DONE); }
    reason = String.format(Locale.ROOT, "orders %s (potential %.1f)", label(best), bv);
    return new Action(Action.Type.ORDER, String.valueOf(best.id));
  }

  /** BR08: the side's exit onto its ships, if any. */
  Scenario.Exit fleetExit(Game g, ccue.engine.Side s) { for (Scenario.Exit x : g.scenario.exits) if (x.fleet && x.side == s) return x; return null; }
  /** BR08: sea hexes from the ship to the nearest sea hex beside a fleet exit hex that no other ship serves (0: there). */
  int shipGoal(Game g, Piece w) {
    Scenario.Exit x = fleetExit(g, w.side); if (x == null || w.hex == null) return 0;
    int best = 99;
    for (Hex e : x.hexes) for (Hex s : g.board.neighbours(e)) {
      if (g.board.terrain(s) != Board.Terrain.WATER) continue;
      boolean other = false; for (Piece o : g.wagons) if (o != w && o.ship && !o.gone && o.hex != null && g.board.adjacent(o.hex, e)) other = true;
      if (other && !s.equals(w.hex)) continue;
      best = Math.min(best, Board.distance(w.hex, s));
    }
    return best == 99 ? 0 : best;
  }
  /** Hexes from h to its side's flank edge (406's wagons). */
  int edgeDist(Game g, Hex h, ccue.engine.Side s, Board.Flank f) { int n = 0; Hex x = h; while (g.board.onBoard(x) && !Wagons.flankEdge(g, x, s, f) && n < 40) { x = Board.hex(x.c + (((f == Board.Flank.RIGHT) == (s == ccue.engine.Side.BOTTOM)) ? 1 : -1), x.r); n++; } return n; }

  Action move(Game g, Decision d) {
    if (g.epic != null && !g.epic.retireDone(g)) for (int id : d.pieces) {   // Epic Retire and Reform: its units must make their move first
      Piece p = g.piece(id);
      if (p.hex == null || p.orderCard != Card.RETIRE_REFORM || p.moveDone || p.oneUnit) continue;
      Hex best = null; double bv = -1e9;
      for (Hex h : g.destinations(p).keySet()) { if (h.equals(p.hex)) continue; double v = -danger(g, p, h) + 0.1 * distEnemy(g, h, p.side); if (v > bv) { bv = v; best = h; } }
      if (best != null) { reason = "retires " + label(p) + " to " + best; return new Action(Action.Type.MOVE, String.valueOf(p.id), best.toString()); }
    }
    Piece bp = null; Hex bh = null; double gain = 0.05;
    for (int id : d.pieces) {
      Piece p = g.piece(id);
      if (p.hex == null) {   // ordered to enter from off the battlefield (a reserve): coming on beats staying off
        for (Hex h : g.destinations(p).keySet()) {
          double v = W_ENTER + (p.isLeader() ? (g.unitAt(h) != null && g.unitAt(h).side == p.side ? 0.5 : 0) : hexValue(g, p, h, false));
          if (v > gain) { gain = v; bp = p; bh = h; }
        }
        continue;
      }
      Map<Hex, Integer> dests = g.destinations(p);
      if (p.ship) {   // BR08: nearer a free sea hex beside the fleet's exit hexes
        int now = shipGoal(g, p);
        for (Hex h : dests.keySet()) { Hex was = p.hex; p.hex = h; int then = shipGoal(g, p); p.hex = was; double v = 0.5 * (now - then); if (v > gain) { gain = v; bp = p; bh = h; } }
        continue;
      }
      if (!p.wagon && !p.isLeader() && g.canExit(p) && Moves.exitRule(g, p) != null && Moves.exitRule(g, p).banners > 0) { reason = "takes " + label(p) + " off the battlefield"; return new Action(Action.Type.MOVE, String.valueOf(p.id), "OFF"); }   // an exit for a banner
      if (p.wagon) {   // 406: off the flank edge, or nearer it
        Scenario.WagonExit x = Wagons.exitRule(g, p); if (x == null) continue;
        if (g.canExit(p)) { reason = "takes " + label(p) + " off the battlefield"; return new Action(Action.Type.MOVE, String.valueOf(p.id), "OFF"); }
        int now = edgeDist(g, p.hex, p.side, x.flank);
        for (Hex h : dests.keySet()) { double v = 0.6 * (now - edgeDist(g, h, p.side, x.flank)); if (v > gain) { gain = v; bp = p; bh = h; } }
        continue;
      }
      if (p.isLeader()) {   // a lone leader joins a unit nearer the fight
        Hex best = null; int bd = 99;
        for (Hex h : dests.keySet()) { Piece u = g.unitAt(h); if (u == null || u.side != p.side) continue; int v = distEnemy(g, h, p.side); if (v < bd) { bd = v; best = h; } }
        if (best != null && 1.0 > gain) { gain = 1.0; bp = p; bh = best; }
        continue;
      }
      int battle = Moves.battleAllowance(g, p);
      double here = hexValue(g, p, p.hex, true);
      for (Map.Entry<Hex, Integer> e : dests.entrySet()) {
        if (e.getKey().equals(p.hex)) continue;
        double v = hexValue(g, p, e.getKey(), e.getValue() <= battle) - here;
        if (v > gain) { gain = v; bp = p; bh = e.getKey(); }
      }
    }
    if (bp == null) { reason = "moves done"; return new Action(Action.Type.MOVES_DONE); }
    reason = String.format(Locale.ROOT, "moves %s to %s (gain %.1f)", label(bp), bh, gain);
    return new Action(Action.Type.MOVE, String.valueOf(bp.id), bh.toString());
  }

  Action combat(Game g, Decision d) {
    Piece ba = null; Hex bt = null; double bv = -1e9;
    for (int id : d.pieces) {
      Piece p = g.piece(id);
      boolean must = p.mustBattle && !p.battled;
      for (Hex t : g.targets(p)) {
        Piece e = Combat.enemyAt(g, t, p.side); if (e == null) continue;
        double v = attackValue(g, p, p.hex, e) + (must ? 100 : 0);
        if (v > bv) { bv = v; ba = p; bt = t; }
      }
    }
    if (ba == null || bv < MIN_ATTACK) { reason = "combat done"; return new Action(Action.Type.COMBAT_DONE); }
    Piece e = Combat.enemyAt(g, bt, ba.side);
    reason = String.format(Locale.ROOT, "%s battles %s (worth %.1f)", label(ba), label(e), bv >= 50 ? bv - 100 : bv);
    return new Action(Action.Type.ATTACK, String.valueOf(ba.id), bt.toString());
  }

  /** For {@link TreeSearch}: a choice this bot would consider, its value by this bot's own measure, and why. */
  static final class Cand { final Action action; final String why; final double value;
    Cand(Action a, String why, double v) { action = a; this.why = why; value = v; } }

  /**
   * The choices {@link TreeSearch} weighs at an order, move or battle decision: this bot's best {@code n} by its own values,
   * best first, with "done" (no more orders, moves or battles) always among them. Empty for a decision it does not list
   * (the caller plays this bot's own choice). Epic ordering rules (sections, Retire and Reform) and ships, wagons and
   * reserves are left to this bot: the list is empty when any of them is in play at this decision.
   */
  List<Cand> candidates(Game g, Decision d, int n) {
    List<Cand> out = new ArrayList<>();
    if (d == null || g.solo != null || g.epic != null) return out;
    switch (d.kind) {
      case ORDER: {
        if (d.options.contains("MUST_ORDER") || (d.msg != null && "prompt.orderLeadership".equals(d.msg.key))) return out;
        for (int id : d.pieces) {
          Piece p = g.piece(id);
          if (p.ship || p.wagon || p.hex == null) return new ArrayList<>();
          double v;
          if (p.isLeader()) v = g.isLoneLeader(p) && distEnemy(g, p.hex, p.side) > 1 ? 0.15 : -1;
          else if (GROUP_FIRST && !g.oneUnitChoice && (g.effective == Card.DOUBLE_TIME || g.effective == Card.LINE_COMMAND) && Orders.orderedCount(g) == 0 && linkFoot(g, p, g.effective == Card.DOUBLE_TIME)) v = groupWorth(g, p);
          else v = unitPotential(g, p);
          if (v > -0.5) out.add(new Cand(new Action(Action.Type.ORDER, String.valueOf(p.id)), "orders " + label(p), v));
        }
        top(out, n);
        out.add(new Cand(new Action(Action.Type.ORDERS_DONE), "orders done", 0.05));
        return out;
      }
      case MOVE: {
        for (int id : d.pieces) {
          Piece p = g.piece(id);
          if (p.hex == null || p.ship || p.wagon) return new ArrayList<>();
          if (g.canExit(p) && Moves.exitRule(g, p) != null) return new ArrayList<>();   // exits: this bot's rule
          Map<Hex, Integer> dests = g.destinations(p);
          if (p.isLeader()) {
            for (Hex h : dests.keySet()) { if (h.equals(p.hex)) continue; Piece u = g.unitAt(h); if (u == null || u.side != p.side) continue;
              out.add(new Cand(new Action(Action.Type.MOVE, String.valueOf(p.id), h.toString()), "moves " + label(p) + " to " + h, 1.0 - 0.1 * distEnemy(g, h, p.side))); }
            continue;
          }
          int battle = Moves.battleAllowance(g, p);
          double here = hexValue(g, p, p.hex, true);
          for (Map.Entry<Hex, Integer> e : dests.entrySet()) {
            if (e.getKey().equals(p.hex)) continue;
            double v = hexValue(g, p, e.getKey(), e.getValue() <= battle) - here;
            out.add(new Cand(new Action(Action.Type.MOVE, String.valueOf(p.id), e.getKey().toString()), "moves " + label(p) + " to " + e.getKey(), v));
          }
        }
        top(out, n);
        out.add(new Cand(new Action(Action.Type.MOVES_DONE), "moves done", 0.05));
        return out;
      }
      case COMBAT: {
        for (int id : d.pieces) {
          Piece p = g.piece(id);
          boolean must = p.mustBattle && !p.battled;
          for (Hex t : g.targets(p)) {
            Piece e = Combat.enemyAt(g, t, p.side); if (e == null) continue;
            out.add(new Cand(new Action(Action.Type.ATTACK, String.valueOf(p.id), t.toString()), label(p) + " battles " + label(e), attackValue(g, p, p.hex, e) + (must ? 100 : 0)));
          }
        }
        boolean must = false; for (Cand c : out) must |= c.value >= 50;
        top(out, n);
        if (!must) out.add(new Cand(new Action(Action.Type.COMBAT_DONE), "combat done", MIN_ATTACK));
        return out;
      }
      default: return out;
    }
  }
  private static void top(List<Cand> l, int n) { l.sort((a, b) -> Double.compare(b.value, a.value)); while (l.size() > n) l.remove(l.size() - 1); }

  // ================================================================ the defender

  Action respond(Game g, Decision d) {
    Piece me = d.subject > 0 ? g.piece(d.subject) : null;
    Piece att = null;
    if (me != null) for (Hex n : g.board.neighbours(me.hex)) { Piece u = g.unitAt(n); if (u != null && u.side != me.side && u.ordered) { att = u; break; } }
    if (me == null || att == null) { reason = "stands"; return new Action(Action.Type.RESPOND, d.options.contains("STAND") ? "STAND" : d.options.get(0)); }
    int in = dice(g, att, att.hex, me, Combat.Strike.Type.CLOSE); double ip = hitP(g, att, me, true);
    double cost = Math.min(in * ip, me.blocks) + W_BANNER * atLeast(in, ip, me.blocks);
    for (String o : d.options) if (o.startsWith("FIRST_STRIKE")) {
      int bb = dice(g, me, me.hex, att, Combat.Strike.Type.BATTLE_BACK); double bp = hitP(g, me, att, true);
      double gainFs = Math.min(bb * bp, att.blocks) + W_BANNER * atLeast(bb, bp, att.blocks);
      if (gainFs >= 1.0 || atLeast(bb, bp, att.blocks) >= 0.25) { reason = String.format(Locale.ROOT, "plays First Strike (%.1f hits first)", gainFs); return new Action(Action.Type.RESPOND, o); }
    }
    if (d.options.contains("EVADE")) {
      double evadeCost = Math.min(in / 6.0, me.blocks) + W_BANNER * atLeast(in, 1 / 6.0, me.blocks);
      if (cost - evadeCost >= 0.5 || me.kind.weight == Weight.LIGHT) { reason = String.format(Locale.ROOT, "evades (%.1f expected if it stands, %.1f evading)", cost, evadeCost); return new Action(Action.Type.RESPOND, "EVADE"); }
    }
    reason = String.format(Locale.ROOT, "stands (%.1f expected)", cost);
    return new Action(Action.Type.RESPOND, d.options.contains("STAND") ? "STAND" : d.options.get(0));
  }

  Action retreat(Game g, Decision d) {
    Piece u = d.subject > 0 ? g.piece(d.subject) : null;
    Hex best = null; double bv = -1e9;
    for (Hex h : d.hexes) {
      double v = u == null ? 0 : -danger(g, u, h) + 0.3 * friends(g, h, u.side, u) + 0.05 * distEnemy(g, h, u.side);
      if (v > bv) { bv = v; best = h; }
    }
    if (best == null) return null;
    reason = (d.kind == Decision.Kind.EVADE ? "evades" : "retreats") + " to " + best + " (the safest step)";
    return new Action(Action.Type.RETREAT, best.toString());
  }

  Action leaderRetreat(Game g, Decision d) {
    Piece l = d.subject > 0 ? g.piece(d.subject) : null; Side s = l != null ? l.side : d.side;
    Hex best = null; double bv = -1e9;
    for (Hex h : d.hexes) {
      Piece u = g.unitAt(h);
      double v = (u != null && u.side == s ? 3 : 0) + 0.2 * Math.min(6, distEnemy(g, h, s));
      if (v > bv) { bv = v; best = h; }
    }
    if (best == null) { reason = "leader leaves the battlefield"; return new Action(Action.Type.LEADER_RETREAT, d.options.get(0)); }
    reason = "leader goes to " + best + (g.unitAt(best) != null ? " (joins a unit)" : "");
    return new Action(Action.Type.LEADER_RETREAT, best.toString());
  }

  /** Ground taken with no bonus Close Combat to follow: the enemy's whole turn comes before the unit's next attack
   *  (issue 220, Akragas: a 2-block unit advanced alone among four enemy units and was destroyed). So the danger counts
   *  in full, and the attack from there only as far as the unit is likely to live to make it. */
  double advValue(Game g, Piece u, Hex h, boolean bonus) {
    double v = hexValue(g, u, h, true);
    if (bonus || !ADV_RISK) return v;
    double dg = danger(g, u, h);
    return v - W_DANGER * dg - 0.5 * bestShot(g, u, h, true, null) * Math.min(1, 2 * dg / Math.max(1, u.blocks));
  }

  Action advance(Game g, Decision d) {
    Piece u = d.subject > 0 ? g.piece(d.subject) : null;
    if (u == null || u.isLeader()) { reason = "declines the advance"; return new Action(Action.Type.DECLINE); }
    boolean bonus = u.kind.bonusWithoutLeader() || g.attachedLeader(u) != null;
    double here = advValue(g, u, u.hex, bonus);
    Hex best = null; double bv = -1e9;
    for (Hex h : d.hexes) { double v = advValue(g, u, h, bonus) + (bonus ? 0.6 : 0.1); if (v > bv) { bv = v; best = h; } }
    if (best == null || bv < here) { reason = "declines the advance (better where it stands)"; return new Action(Action.Type.DECLINE); }
    reason = String.format(Locale.ROOT, "advances to %s (%.1f against %.1f)", best, bv, here);
    return new Action(Action.Type.ADVANCE, best.toString());
  }

  Action bonus(Game g, Decision d) {
    Piece u = d.subject > 0 ? g.piece(d.subject) : null;
    Hex best = null; double bv = -1e9;
    for (Hex h : d.hexes) { Piece e = Combat.enemyAt(g, h, u == null ? d.side : u.side); if (e == null || u == null) continue; double v = attackValue(g, u, u.hex, e); if (v > bv) { bv = v; best = h; } }
    if (best == null || bv < MIN_ATTACK) { reason = "declines the bonus Close Combat"; return new Action(Action.Type.DECLINE); }
    reason = String.format(Locale.ROOT, "bonus Close Combat at %s (worth %.1f)", best, bv);
    return new Action(Action.Type.BONUS_ATTACK, best.toString());
  }

  Action selectPiece(Game g, Decision d) {
    Piece best = null; double bv = 0;
    for (int id : d.pieces) { Piece p = g.piece(id); if (p.isLeader() || p.kind == null) continue; double v = (p.startBlocks - p.blocks) + 0.1 * unitPotential(g, p); if (v > bv) { bv = v; best = p; } }
    String key = d.msg != null ? d.msg.key : d.prompt;
    boolean chosen = "prompt.enterWhich".equals(key) || "prompt.replace".equals(key);   // X57 off-map units, X18/X21 replacements: chosen already
    if (best == null && chosen && !d.pieces.isEmpty()) { reason = "brings on " + label(g.piece(d.pieces.get(0))); return new Action(Action.Type.SELECT_PIECE, String.valueOf(d.pieces.get(0))); }   // having chosen to bring them on, it does
    if (best == null && "prompt.devotio".equals(d.prompt) && !d.pieces.isEmpty()) { reason = "sends the leader to his Devotio"; return new Action(Action.Type.SELECT_PIECE, String.valueOf(d.pieces.get(0))); }
    if (best == null) { if (d.canDecline || d.pieces.isEmpty()) { reason = "declines"; return new Action(Action.Type.DECLINE); } return null; }
    reason = "picks " + label(best) + " (" + (best.startBlocks - best.blocks) + " blocks lost)";
    return new Action(Action.Type.SELECT_PIECE, String.valueOf(best.id));
  }

  Action placeLeader(Game g, Decision d) {
    Hex best = null; double bv = -1e9;
    Piece mover = d.subject > 0 ? g.piece(d.subject) : null;
    if (mover != null && !mover.isLeader()) {   // X09: the Elephant Reserve Move: as near the enemy as it may go
      for (Hex h : d.hexes) { double v = -g.nearestEnemy(h, d.side); if (v > bv) { bv = v; best = h; } }
      reason = "moves " + label(mover) + " to " + best;
      return best == null ? null : new Action(Action.Type.SELECT_HEX, best.toString());
    }
    for (Hex h : d.hexes) { Piece u = g.unitAt(h); double v = u != null && u.side == d.side ? 1 + unitPotential(g, u) : 0; if (v > bv) { bv = v; best = h; } }
    if (best == null) return null;
    reason = "places the leader at " + best;
    return new Action(Action.Type.SELECT_HEX, best.toString());
  }

  Action champion(Game g, Decision d) {
    Piece best = null; int bv = -1;
    for (int id : d.pieces) { Piece p = g.piece(id); int v = p.startBlocks - p.blocks; if (v > bv) { bv = v; best = p; } }
    if (best == null) return null;
    reason = "adds the champion block to " + label(best);
    return new Action(Action.Type.SELECT_PIECE, String.valueOf(best.id));
  }

  // ================================================================ Epic: a first level (Mark, 13 Nov 2026)

  /** A card play's worth: what the card could order in the sections it is played to (Army: anywhere). */
  double playScore(Game g, Side s, Card c, String play, Map<Piece, Double> pot) {
    String[] f = play.split(":");
    boolean army = f[0].equals("A"), inspired = f.length > 2 && f[2].equals("I");
    Card e = c;
    for (int i = army ? 1 : 2; i < f.length; i++) if (f[i].length() > 1 && f[i].startsWith("C")) {   // Counter Attack's copy "C<n>" (not the Center section "C")
      List<Epic.Issue> opp = g.epic.lastIssues.getOrDefault(s.other(), Collections.emptyList());
      int k = Integer.parseInt(f[i].substring(1)); if (k < opp.size()) e = opp.get(k).eff.mirrored();
    }
    EnumSet<Flank> secs = army ? EnumSet.allOf(Flank.class) : EnumSet.noneOf(Flank.class);
    if (!army) for (char ch : f[1].toCharArray()) secs.add(Flank.values()["LCR".indexOf(ch)]);
    List<Piece> us = new ArrayList<>();
    for (Piece p : g.units(s)) { EnumSet<Flank> fl = g.board.flanks(p.hex, s); fl.retainAll(secs); if (!fl.isEmpty()) us.add(p); }
    int hand = g.hand(s).size(), n;
    List<Double> v = new ArrayList<>();
    switch (e.group) {
      case SECTION: {
        double t = 0; Set<Piece> used = new HashSet<>();
        for (Flank fl : secs) {
          int k = e.orders(fl) * (inspired ? 2 : 1); if (k == 0) continue;
          List<Piece> in = new ArrayList<>(); for (Piece p : us) if (!used.contains(p) && g.board.flanks(p.hex, s).contains(fl)) in.add(p);
          in.sort((a, b) -> Double.compare(pot.get(b), pot.get(a)));
          for (int i = 0; i < Math.min(k, in.size()); i++) { t += pot.get(in.get(i)); used.add(in.get(i)); }
        }
        return t + (e.orders(Flank.LEFT) + e.orders(Flank.CENTER) + e.orders(Flank.RIGHT) == 1 ? 0.3 : 0);   // Order One Unit: the better draw
      }
      case TROOP: for (Piece p : us) if (Orders.troopFits(e, p.kind) || (e == Card.ORDER_MOUNTED && p.hoplite)) v.add(pot.get(p)); return topSum(v, army ? hand : 3);
      case LEADERSHIP: {
        double best = 0;
        for (Piece l : g.own(s)) {
          if (!l.isLeader() || l.hex == null) continue;
          EnumSet<Flank> lf = g.board.flanks(l.hex, s); lf.retainAll(secs); if (lf.isEmpty()) continue;
          Flank need = e.inspiredFlank(); if (!g.inFlank(need, l.hex, s)) continue;
          List<Double> w = new ArrayList<>(); for (Piece p : us) if (Board.distance(p.hex, l.hex) <= 2) w.add(pot.get(p) * (Board.distance(p.hex, l.hex) <= 1 ? 1 : 0.8));
          best = Math.max(best, topSum(w, e.linkedHexes() + 1));
        }
        return best;
      }
      default:
    }
    switch (e) {
      case COORDINATED_ATTACK: case COORDINATED_ADVANCE: case OUT_FLANKED: {
        n = e == Card.COORDINATED_ATTACK ? 1 : 2; double t = 0;
        for (Flank fl : secs) { List<Double> w = new ArrayList<>(); for (Piece p : us) if (g.board.flanks(p.hex, s).contains(fl)) w.add(pot.get(p)); t += topSum(w, n); }
        return t;
      }
      case CLASH_OF_SHIELDS: { double t = 0; for (Piece p : us) if (g.adjacentEnemyUnit(p.hex, s)) t += pot.get(p) * 1.6 + 0.2; return t; }
      case DARKEN_THE_SKY: { double t = 0; for (Piece p : us) if (p.missile()) t += 1.6 * bestShot(g, p, p.hex, true, new Piece[1]); return t; }
      case MOUNTED_CHARGE: for (Piece p : us) if (p.kind.mounted() || p.hoplite) v.add(pot.get(p) * 1.3); return topSum(v, 4);
      case MOVE_FIRE_MOVE: for (Piece p : us) if (p.missile()) v.add(pot.get(p) * 0.9 + 0.2); return topSum(v, 4);
      case DOUBLE_TIME: return linkedBest(g, us, pot, 1.1, 4, true);
      case LINE_COMMAND: return linkedBest(g, us, pot, 0.6, 4 * secs.size(), false);
      case I_AM_SPARTACUS: for (Piece p : us) v.add(pot.get(p) * 0.9); return topSum(v, Math.max(1, hand * 2 / 3));
      case RALLY: { double t = 0; for (Piece p : us) if (!p.kind.elephant() && !p.kind.chariot()) t += 0.35 * Math.max(0, p.startBlocks - p.blocks); return Math.min(t, 0.6 * hand); }
      case PART_RANKS: case RETIRE_REFORM: for (Piece p : us) v.add(pot.get(p) * 0.5); return topSum(v, 3);
      default: return 0.3;
    }
  }
  /** One card play this turn: the plays a card in hand may make now, the best first. Army against Field on the first
   *  card: the Army play if it is worth more than the best set of Field plays in separate sections (up to three Field
   *  Commands). Later cards: another Field play while one is worth playing (a hand kept for later turns has value too). */
  Action epicPlay(Game g, Decision d) {
    Side s = d.side; Map<Piece, Double> pot = new HashMap<>();
    for (Piece p : g.units(s)) pot.put(p, unitPotential(g, p));
    List<Object[]> field = new ArrayList<>(), army = new ArrayList<>();   // {card, play, value, sections, cost}
    for (Card c : new LinkedHashSet<>(d.cards)) for (String p : g.epic.plays(g, c)) {
      String[] f = p.split(":");
      double v = playScore(g, s, c, p, pot) - W_CARD - (f[0].equals("A") ? 0 : initiativeLost(g, s, f[1], pot));
      // Army plays weighted up (W_ARMY, Mark: the bot hardly uses Army cards, Issus Games 008-012): 1.5 makes a third more
      // Army plays than 1.0 with no loss of strength in paired Epic games (20 Nov 2026)
      if (f[0].equals("A")) army.add(new Object[] { c, p, v + (W_ARMY - 1) * (v + W_CARD), "LCR", 3 });
      if (!f[0].equals("A")) field.add(new Object[] { c, p, v, f[1], f.length > 2 && f[2].equals("I") ? 2 : f[1].length() });
    }
    field.sort((a, b) -> Double.compare((double) b[2] / (int) b[4], (double) a[2] / (int) a[4]));
    // the best set of Field plays in separate sections within the Field Commands left
    List<Object[]> plan = new ArrayList<>(); Set<Character> used = new HashSet<>(); Set<Card> cards = new HashSet<>(); int left = 3 - g.epic.costUsed();
    for (Object[] o : field) {
      String sc = (String) o[3]; int cost = (int) o[4]; boolean clash = false;
      for (char ch : sc.toCharArray()) if (used.contains(ch)) clash = true;
      if (clash || cost > left || cards.contains(o[0]) || (double) o[2] <= 0) continue;   // a play that orders less than the card is worth: kept in hand
      plan.add(o); left -= cost; cards.add((Card) o[0]); for (char ch : sc.toCharArray()) used.add(ch);
    }
    double planV = 0; for (Object[] o : plan) planV += (double) o[2];
    Object[] bestArmy = null; for (Object[] o : army) if (bestArmy == null || (double) o[2] > (double) bestArmy[2]) bestArmy = o;
    Object[] pick = null;
    if (bestArmy != null && (plan.isEmpty() || (double) bestArmy[2] > planV)) pick = bestArmy;
    else if (!plan.isEmpty()) pick = plan.get(0);
    if (pick == null || (double) pick[2] <= 0) {
      if (d.options.contains("DONE") || d.options.contains("PASS")) { reason = "plays no more cards (none would order enough)"; return new Action(Action.Type.DECLINE); }
      // the first card must be played: the one that wastes least
      for (Object[] o : field) if (pick == null || (double) o[2] > (double) pick[2]) pick = o;
      for (Object[] o : army) if (pick == null || (double) o[2] > (double) pick[2]) pick = o;
      if (pick == null) return null;
    }
    reason = String.format(Locale.ROOT, "plays %s %s (worth %.1f%s)", ((Card) pick[0]).title, playText((String) pick[1]), (double) pick[2],
      pick == bestArmy ? "" : plan.size() > 1 ? String.format(Locale.ROOT, "; %d Field plays worth %.1f in all", plan.size(), planV) : "");
    return new Action(Action.Type.PLAY_CARD, ((Card) pick[0]).name(), (String) pick[1]);
  }
  /** What a Field play to these sections gives up: each Field General there loses his Initiative roll (EP3), worth
   *  what {@link #initiativeValue} makes it when it is worth rolling. */
  double initiativeLost(Game g, Side s, String secs, Map<Piece, Double> pot) {
    if (!g.option(Game.EP3)) return 0;
    double t = 0;
    for (char ch : secs.toCharArray()) {
      int i = "LCR".indexOf(ch); if (i < 0) continue;
      t += W_INIT * Math.max(0, initiativeValue(g, s, Flank.values()[i]));
    }
    return t;
  }
  static String playText(String play) {
    String[] f = play.split(":");
    if (f[0].equals("A")) return "as Army Command";
    String t = "to " + f[1];
    if (f.length > 2 && f[2].equals("I")) t += " (Inspired)";
    if (f.length > 2 && f[2].startsWith("C")) t += " (copying the opponent's card)";
    return t;
  }
  /** Field General's Initiative: always worth the roll (four faces of six order a unit); then the unit to order (the
   *  most potential), to retreat (the least to lose by it) or to lose a block (the strongest unit doing least). */
  Action epicInitiative(Game g, Decision d) {
    if (d.options.contains("ROLL")) {
      // Mark (Issus feedback): it always rolled, even when a sword or flag would hurt. One die: a unit of the face's
      // weight is ordered (any unit on a helmet); a flag retreats one unit and a sword costs one a block, the bot's
      // choice of unit each time. Roll only when the orders outweigh the risk.
      double ev = initiativeValue(g, d.side, g.epic.initSection);
      if (ev <= INIT_SKIP && d.canDecline) { reason = String.format(Locale.ROOT, "skips Field General's Initiative (worth %.2f)", ev); return new Action(Action.Type.DECLINE); }
      reason = String.format(Locale.ROOT, "tries Field General's Initiative (worth %.2f)", ev); return new Action(Action.Type.ROLL);
    }
    String key = d.msg == null ? "" : d.msg.key;
    Piece best = null; double bv = -1e9;
    for (int id : d.pieces) {
      Piece p = g.piece(id); double v;
      if (key.equals("prompt.epicInitOrder")) v = p.isLeader() ? (g.isLoneLeader(p) ? 0.1 : -1) : unitPotential(g, p);
      else if (key.equals("prompt.epicInitRetreat")) v = p.isLeader() ? -99 : -initRetreatCost(g, p);
      else v = p.isLeader() ? -9 : p.blocks - unitPotential(g, p);
      if (v > bv) { bv = v; best = p; }
    }
    if (best == null) { if (d.canDecline) { reason = "orders no unit"; return new Action(Action.Type.DECLINE); } return null; }
    if (key.equals("prompt.epicInitOrder") && bv < 0.05 && d.canDecline) { reason = "orders no unit (none would gain)"; return new Action(Action.Type.DECLINE); }
    reason = (key.equals("prompt.epicInitOrder") ? "orders " : key.equals("prompt.epicInitRetreat") ? "retreats " : "loses a block from ") + label(best);
    return new Action(Action.Type.SELECT_PIECE, String.valueOf(best.id));
  }
  /** The Initiative die's worth in a section: a sixth for each face, the best unit it would order less the cheapest
   *  retreat (flag) and block (sword) the bot could choose. */
  double initiativeValue(Game g, Side s, Flank f) {
    if (f == null) return 1;
    double ev = 0, retreat = 9, loss = 9;
    for (Face face : Face.DIE) {
      List<Piece> c = g.epic.candidates(g, f, face);
      if (face != Face.LEADER) c.removeIf(Piece::isLeader);
      if (c.isEmpty()) continue;
      for (Piece p : c) {
        if (p.isLeader()) continue;
        if (face == Face.FLAG) retreat = Math.min(retreat, initRetreatCost(g, p));
        else if (face == Face.SWORD) loss = Math.min(loss, p.blocks <= 1 ? W_BANNER : 1.0 - 0.15 * unitPotential(g, p));
      }
      if (face == Face.FLAG) { if (retreat < 9) ev -= retreat / 6; continue; }
      if (face == Face.SWORD) { if (loss < 9) ev -= Math.max(0.3, loss) / 6; continue; }
      double best = 0; for (Piece p : c) best = Math.max(best, p.isLeader() ? 0.1 : unitPotential(g, p));
      ev += best / 6;
    }
    return ev;
  }
  /** What an Initiative flag costs if this unit takes it: the retreat it cannot make is blocks lost (a banner if it is
   *  eliminated, and its leader's check), otherwise the ground it gives up. Mark (Issus Game 012, turn 19): the bot
   *  retreated a Light Cavalry unit with no room behind it, losing the unit, a banner and Parmenio. */
  double initRetreatCost(Game g, Piece p) {
    int need = p.kind.retreat, got = Combat.bestSteps(g, p, p.hex, need).isEmpty() ? 0 : reach(g, p, p.hex, need);
    int lost = Math.min(p.blocks, Math.max(0, need - got));
    if (lost > 0 && (g.option("REAR_CUT:" + p.side) || g.option("RIVER_CUT:" + p.side))) lost = p.blocks;   // 214, 423: cut off
    boolean dies = lost >= p.blocks;
    double c = lost + (dies ? W_BANNER : 0.5 * unitPotential(g, p));
    Piece l = g.attachedLeader(p);
    if (l != null && lost > 0) c += (dies ? 1 / 6.0 : 1 / 36.0) * (W_BANNER + 0.5) + (dies ? 0.5 : 0);   // its leader's check, and a leader left alone
    return c;
  }
  /** Hexes of retreat the unit can make from h (as the engine's Combat.reach: a lone friendly leader ends it in full). */
  int reach(Game g, Piece u, Hex h, int left) {
    if (left <= 0) return 0;
    Piece l = g.leaderAt(h); if (l != null && l.side == u.side && l != g.attachedLeader(u)) return left;
    int best = 0;
    for (Hex n : Combat.evadeSteps(g, u, h)) { best = Math.max(best, 1 + reach(g, u, n, left - 1)); if (best >= left) break; }
    return best;
  }
  /** Order One Unit draw: keep the card worth most now. */
  Action epicKeep(Game g, Decision d) {
    Side s = d.side; Map<Piece, Double> pot = new HashMap<>();
    for (Piece p : g.units(s)) pot.put(p, unitPotential(g, p));
    Card best = null; double bv = -1e9;
    for (Card c : d.cards) { double v = cardScore(g, s, c, pot); if (v > bv) { bv = v; best = c; } }
    if (best == null) return null;
    reason = "keeps " + best.title;
    return new Action(Action.Type.CHOOSE_CARD, best.name());
  }

  static String label(Piece p) { return p == null ? "?" : p.isLeader() || p.wagon ? p.name : p.kind.name + " [" + p.blocks + "] at " + p.hex; }
}
