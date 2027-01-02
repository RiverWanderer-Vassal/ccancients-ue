// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;
import ccue.show.Clock;
import ccue.engine.GameError;
import ccue.engine.Side;

import ccaue.engine.*;
import ccaue.engine.Action;
import java.awt.image.BufferedImage;
import java.util.*;
import javax.swing.*;

/**
 * The board never runs ahead of the game (core standard, Mark 25 Nov 2026: "a unit highlight going grey before the combat has
 * completely finished - including animations"; "hits applied before dice rolling"). Random games on the film clock (so the
 * timings are exact), dice thrown on the battlefield, animation on; after every step that rolled:
 * - a block lost to a roll is still drawn in its unit until that roll's dice have settled and its volley has struck, and
 *   no lost block starts to fall before then;
 * - an eliminated unit still stands on its hex until then;
 * - the attack keeps its outlines (attacker, target) while the battle is being shown;
 * - a move made in the step (a retreat, an evade), or by the next step at once, starts only once the results are shown;
 * - a choice that follows the dice (flags, a retreat, a leader check, battle back) offers nothing until then;
 * - a banner won is counted on the bars only then;
 * - the battle log shows none of the step's lines until then, and all of them after;
 * - a unit's hover card tells the strength the board draws (an eliminated unit standing still has its card).
 * Then the clock runs on until the board has shown everything, and the board must match the game exactly.
 * Run: tools/dev_build.sh; javac -cp "build/mod:$V/*" -d /tmp/h harness/ccaue/ui/VisualSyncCheck.java;
 *      xvfb-run java -Dccaue.art=art -cp "/tmp/h:build/mod:$V/*" ccaue.ui.VisualSyncCheck   (-Dcodes=001,002 -Dsteps=600)
 */
public final class VisualSyncCheck {
  static int rolled, held, eliminated, outlines, moves, prompts, banners, settled, painted, logHeld, cards;
  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccaue.art", "art"));
    ViewOptions.setQuiet(ViewOptions.Opt.SOUND, false);
    ViewOptions.setQuiet(ViewOptions.Opt.ANIMATION, true);
    ViewOptions.setQuiet(ViewOptions.Opt.MOVE_ANIM, true);
    ViewOptions.setQuiet(ViewOptions.Opt.DICE_ON_BOARD, true);
    int steps = Integer.getInteger("steps", 500);
    String[] codes = System.getProperty("codes", "001,002,003,004,005,006").split(",");
    for (int cu = 0; cu < 2; cu++) {   // with and without the battle close-up
      ViewOptions.setQuiet(ViewOptions.Opt.BATTLE_CLOSEUP, cu == 1);
      for (String code : codes) run(code.trim(), cu * 101 + 7, steps);
    }
    System.out.println("SYNC: " + rolled + " steps that rolled, " + held + " hits held until their dice landed, " + eliminated + " eliminated units left standing until then, "
        + outlines + " attacks kept their outlines, " + moves + " moves waited, " + prompts + " choices waited, " + banners + " banners waited, " + logHeld + " battle log steps waited, " + cards + " hover cards told the strength drawn, " + settled + " steps caught up exactly, " + painted + " frames painted");
    if (rolled == 0 || held == 0 || logHeld == 0 || cards == 0 || outlines == 0 || settled == 0) { System.out.println("FAIL too few cases"); System.exit(1); }
    System.out.println("SYNC OK");
    System.exit(0);
  }

  static void run(String code, int seed, int steps) throws Exception {
    Object[] h = new Object[3];
    SwingUtilities.invokeAndWait(() -> {
      Clock.startFilm(1_000_000L);
      Game g = new Game(Scenario.parse(Scenarios.text(code)), new Random(seed * 31L + code.hashCode()));
      Standalone s = new Standalone(g); GamePanel p = s.panel = new GamePanel(s);
      p.setSize(1440, 810); Standalone.layout(p); g.start(); p.refresh();
      h[0] = g; h[1] = p; h[2] = new RandomPlayer(new Random(seed + 7));
    });
    Game g = (Game) h[0]; GamePanel p = (GamePanel) h[1]; RandomPlayer rp = (RandomPlayer) h[2]; BoardCanvas b = p.board();
    BufferedImage img = new BufferedImage(Math.max(1, b.getWidth()), Math.max(1, b.getHeight()), BufferedImage.TYPE_INT_RGB);
    for (int step = 0; step < steps && g.phase() != Game.Phase.OVER; step++) {
      boolean[] stop = new boolean[1];
      SwingUtilities.invokeAndWait(() -> {
        for (int ms = 0; ms < 20000 && (b.filmTick() || b.showingResults() || Clock.pending()); ms += 33) Clock.advance(33);   // the last step shown in full
        Action ra = rp.choose(g); if (ra == null) { stop[0] = true; return; }
        // before: the blocks and hexes as the board shows them
        Map<Integer, Integer> before = new HashMap<>(); Map<Integer, Board.Hex> at = new HashMap<>();
        for (Piece q : g.pieces()) if (!q.isLeader()) { before.put(q.id, q.gone ? 0 : b.shownBlocks(q)); if (q.hex != null) at.put(q.id, q.hex); }
        int[] bannersBefore = { g.banners(Side.TOP), g.banners(Side.BOTTOM) };
        int r0 = g.rolls.size(), hs0 = g.historySize();
        try { g.apply(ra); } catch (GameError e) { return; }
        long now = Clock.now();
        p.refresh();
        if (g.rolls.size() == r0 || g.historySize() - hs0 > 1) return;
        rolled++;
        // each lost block: still drawn until its roll has been shown, and none falls before that roll's dice have landed
        long firstShown = Long.MAX_VALUE;
        for (int i = r0; i < g.rolls.size(); i++) { Long t = b.rollShownAt.get(i); if (t != null) firstShown = Math.min(firstShown, t); }
        for (Piece q : g.pieces()) {
          if (q.isLeader() || !before.containsKey(q.id)) continue;
          int was = before.get(q.id), nowB = q.gone ? 0 : q.blocks;
          if (nowB >= was) continue;
          Long rollAt = null;
          for (int i = r0; i < g.rolls.size(); i++) if (g.rolls.get(i).targetId == q.id && b.rollShownAt.containsKey(i)) rollAt = rollAt == null ? b.rollShownAt.get(i) : Math.min(rollAt, b.rollShownAt.get(i));
          if (rollAt == null || rollAt <= now) continue;   // not lost to a roll that is being shown
          check(b.shownBlocks(q) == Math.min(was, Math.max(nowB, Math.max(q.kind.blocks, q.startBlocks))), code + " step " + g.historySize() + ": " + q + " drawn with " + b.shownBlocks(q) + " blocks while its dice are still landing (had " + was + ", now " + nowB + ")");
          long[] falls = b.held.get(q.id);
          check(falls != null, code + " step " + g.historySize() + ": no falls noted for " + q);
          for (long f : falls) check(f >= rollAt, code + " step " + g.historySize() + ": a block of " + q + " falls " + (rollAt - f) + " ms before its dice have landed");
          for (int i = r0; i < g.rolls.size(); i++) if (g.rolls.get(i).targetId == q.id) {   // the dice themselves: settled before the hit comes off
            Long t0 = b.thrownAt.get(i);
            if (t0 != null && t0 > 0) check(rollAt >= t0 + Math.round(BoardCanvas.diceEnd(g.rolls.get(i), i) * 1000), code + ": hits shown before the dice of roll " + i + " settled");
          }
          held++;
          Board.Hex hx0 = q.gone ? at.get(q.id) : q.hex;
          if (hx0 != null && !g.hidden(q)) {
            Piece su = b.shownUnitAt(g, hx0); String card = b.hoverHtml(hx0);
            check(su != null && su.id == q.id && su.blocks == b.shownBlocks(q) || q.gone && su != null && su.id == q.id, code + " step " + g.historySize() + ": the hover card of " + q + " is not the unit the board draws (" + su + ")");
            check(card.contains(MiniAid.unit(g, su)), code + " step " + g.historySize() + ": the hover card of " + q + " does not tell the strength drawn");
            check(b.hoverSig(g, hx0).startsWith(q.id + ":"), code + " step " + g.historySize() + ": the hover card's signature lost " + q);
            cards++;
          }
          if (q.gone) {
            eliminated++;
            Board.Hex hx = at.get(q.id);
            check(hx != null && b.heldGoneAt(g, hx) != null, code + " step " + g.historySize() + ": eliminated " + q + " vanished before its dice landed");
          }
        }
        // the battle log waits for the dice too
        if (b.showingResults()) {
          int first = -1; java.util.List<ccue.engine.Msg> l = g.logMsgs();
          for (int i = 0; i < l.size(); i++) if (g.logStep(i) >= hs0) { first = i; break; }
          if (first >= 0) { check(p.logShown <= first, code + " step " + g.historySize() + ": the battle log tells the step's result before its dice have landed (" + p.logShown + " lines shown, the step's start at " + first + "; rolled " + b.stepRolled + ", rolls " + r0 + "->" + g.rolls.size() + ", held from " + p.logHoldFrom + ", resultsAt in " + (b.resultsAt - Clock.now()) + ", anims " + b.anims.size() + "/" + b.pendingAnims + ", losses " + b.losses.size() + ", moving " + b.moving.size() + ", dice " + b.diceFlying() + ", " + ra + ", hs " + hs0 + "->" + g.historySize() + ", steps " + java.util.stream.IntStream.range(Math.max(0, first - 3), l.size()).mapToObj(g::logStep).collect(java.util.stream.Collectors.toList()) + ", same game " + (p.logHoldGame == g) + ")"); logHeld++; }
        }
        // the attack's outlines are held while it is shown
        if (b.rollShownAt.values().stream().anyMatch(t -> t > now) && CombatAnim.of(g, g.rolls.get(r0), b::centre) != null) { check(b.combatHeld(g) != null, code + " step " + g.historySize() + ": the attack's outlines were dropped at once"); outlines++; }
        // moves of the step wait for its results
        for (Map.Entry<Integer, Object[]> me : b.moving.entrySet()) { Object[] m = me.getValue(); if ((Long) m[1] < b.resultsAt) System.out.println("mover " + g.piece(me.getKey()) + " was " + at.get(me.getKey()) + " path " + m[0]); check((Long) m[1] >= b.resultsAt, code + " step " + g.historySize() + ": a move started " + (b.resultsAt - (Long) m[1]) + " ms before the battle's results were shown (now " + (now - 1_000_000L) + ", start " + ((Long) m[1] - 1_000_000L) + ", results " + (b.resultsAt - 1_000_000L) + ", " + ra + ", rolls " + g.rolls.subList(r0, g.rolls.size()) + ")"); moves++; }
        // a choice that follows the dice waits for them
        Decision d = g.decision();
        if (d != null && BoardCanvas.HOLD_KINDS.contains(d.kind) && Clock.now() < b.resultsAt) { check(b.holdPrompt(d), code + ": " + d.kind + " offered before the dice landed"); prompts++; }
        // banners counted once shown
        for (Side sd : Side.values()) if (g.banners(sd) > bannersBefore[sd == Side.TOP ? 0 : 1] && b.showingResults()) { check(p.heldBanners(sd) > 0, code + ": a banner counted before its battle was shown"); banners++; }
        // then the clock runs on: once everything has been shown the board is the game exactly
        for (int ms = 0; ms < 20000 && (b.filmTick() || b.showingResults() || Clock.pending()); ms += 33) {
          Clock.advance(33);
          if (ms % 330 == 0) { java.awt.Graphics2D gr = img.createGraphics(); try { b.paint(gr); painted++; } finally { gr.dispose(); } }
        }
        check(!b.showingResults(), code + ": still showing results 20 s on");
        for (Piece q : g.pieces()) if (!q.isLeader() && !q.gone) check(b.shownBlocks(q) == q.blocks, code + ": " + q + " drawn with " + b.shownBlocks(q) + " blocks after the results were shown, has " + q.blocks);
        check(b.combatHeld(g) == null, code + ": the attack's outlines still held after it was shown");
        for (Side sd : Side.values()) check(p.heldBanners(sd) == 0, code + ": a banner still uncounted after its battle was shown");
        Decision d2 = g.decision(); check(d2 == null || !b.holdPrompt(d2), code + ": a choice still held after the dice were shown");
        p.logHoldTick();   // its timer, which cannot run while this holds the event thread
        check(p.logShown == g.logMsgs().size(), code + ": the battle log still holds " + (g.logMsgs().size() - p.logShown) + " lines after the results were shown");
        settled++;
      });
      if (stop[0]) break;
    }
    SwingUtilities.invokeAndWait(Clock::stopFilm);
  }
  static void check(boolean ok, String what) { if (!ok) { System.out.println("FAIL " + what); System.exit(1); } }
}
