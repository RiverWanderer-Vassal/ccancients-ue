// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.results;

import ccue.results.MatchScore;
import ccue.engine.Msg;
import ccue.engine.Side;
import ccaue.engine.*;
import java.util.*;

/**
 * A CCA game's figures for the game-over score and the Match (core standards, "Game over and what next"; CCA's
 * tie-breaks Mark 16 Nov 2026): banners, leaders lost, blocks lost, and the dice's luck (hits rolled against hits
 * expected: each die's six faces equally likely, a roll's hit faces as the rules counted them). Side 0 is TOP, side 1
 * BOTTOM. Reads the game only.
 */
public final class GameFigures {
  private GameFigures() {}
  static final Side[] SIDES = { Side.TOP, Side.BOTTOM };

  public static MatchScore.Figures of(Game g) {
    MatchScore.Figures f = new MatchScore.Figures();
    for (int i = 0; i < 2; i++) {
      Side s = SIDES[i];
      f.banners[i] = g.banners(s);
      f.leaders[i] = leadersLost(g, s);
      f.blocksLost[i] = blocksLost(g, s);
      f.objective[i] = objectiveBanners(g, s);
    }
    double[][] luck = luck(g);
    for (int i = 0; i < 2; i++) { f.hits[i] = luck[i][0]; f.expected[i] = luck[i][1]; }
    f.winner = g.phase() == Game.Phase.OVER && g.winner() != null && !g.isDraw() ? (g.winner() == Side.TOP ? 0 : 1) : -1;
    f.reason = g.phase() == Game.Phase.OVER ? (g.endReason() != null ? g.endReason() : "banners") : null;
    return f;
  }
  /** Banners side s won other than for enemy units and Leaders lost (objectives held or seized, camps, exits, a
   *  flanking force's arrival...): core's "Objective banners" row and Match tie-break. */
  public static int objectiveBanners(Game g, Side s) {
    int n = 0;
    for (ccue.engine.Msg m : g.bannerLog(s)) if (m != null && !LOSSES.contains(m.key)) n++;
    return n;
  }
  static final java.util.Set<String> LOSSES = new java.util.HashSet<>(java.util.Arrays.asList("banner.piece", "banner.block", "banner.blockBonus",
      "banner.leaderBoth", "banner.leaderOff", "banner.epicInitiative", "banner.waver", "banner.devotio", "banner.wagon", "banner.manual"));
  /** Leaders of side s lost to the enemy (each gave the enemy a banner; one evading off the battlefield is not lost). */
  public static int leadersLost(Game g, Side s) {
    int n = 0; Set<Integer> seen = new HashSet<>();
    for (Msg m : g.bannerLog(s.other())) if ("banner.piece".equals(m.key) && m.args.length > 0 && m.args[0] instanceof Msg.P) {
      Piece p = g.piece(((Msg.P) m.args[0]).id);
      if (p.isLeader() && p.side == s && seen.add(p.id)) n++;
    }
    return n;
  }
  /** Blocks lost: each unit's blocks at the start less its blocks now (none once eliminated). */
  public static int blocksLost(Game g, Side s) {
    int lost = 0;
    for (Piece p : g.pieces()) {
      if (p.side != s || p.isLeader()) continue;
      int was = p.startBlocks > 0 ? p.startBlocks : p.blocks, now = p.gone ? 0 : p.blocks;
      lost += Math.max(0, was - now);
    }
    return lost;
  }
  /** Per side {hits rolled, hits expected} over the rolls made for hits. */
  public static double[][] luck(Game g) {
    double[][] r = new double[2][2];
    for (Game.Roll x : g.rolls) {
      if (initiative(x)) { int o = x.side == Side.TOP ? 1 : 0; r[o][0] += initiativeHits(x); r[o][1] += x.faces.size() * INITIATIVE_HIT_FACES / 6.0; continue; }
      if (x.hits < 0 || x.hitFaces == null || x.hitFaces.isEmpty() || x.faces.isEmpty()) continue;
      int s = x.side == Side.TOP ? 0 : 1;
      r[s][0] += x.hits; r[s][1] += x.faces.size() * x.hitFaces.size() / 6.0;
    }
    return r;
  }

  /** Epic Field General's Initiative die: a sword (a block lost) or a flag (a retreat) on it is the other side's hit and
   *  luck, so it counts in the other side's hits scored and against its expected (Mark, 26 Nov 2026: "count the other
   *  sides initiative rolls in a sides Hits scored and luck assessments (hit from a sword or flag result is luck)"). */
  public static boolean initiative(Game.Roll x) { return x.title != null && "roll.epicInitiative".equals(x.title.key) && !x.faces.isEmpty(); }
  /** The faces of an Initiative die that count as the other side's hits: sword and flag. */
  public static final int INITIATIVE_HIT_FACES = 2;
  public static int initiativeHits(Game.Roll x) { int n = 0; for (Types.Face f : x.faces) if (f == Types.Face.SWORD || f == Types.Face.FLAG) n++; return n; }
}
