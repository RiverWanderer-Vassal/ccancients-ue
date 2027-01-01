// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.engine;
import ccue.engine.Side;
import ccue.engine.Msg;

import ccaue.engine.Board.Hex;

/**
 * Umpire overrides: anything the rules engine would not allow, logged as an override (with a connected opponent's
 * agreement, handled by the client). OVERRIDE|BLOCKS|id|n, OVERRIDE|PLACE|id|c,r, OVERRIDE|REMOVE|id, OVERRIDE|BANNERS|SIDE|n.
 * Manual (#32, as CCN UE #282): OVERRIDE|MANUAL|SIDE|1 (on), 2 (on, Supervised) or 0 (back to the rules)|reason; in Manual
 * a side's changes are made at once as overrides, without the opponent's agreement: OVERRIDE|ORDER|id|1/0 among them.
 */
final class Overrides {
  private Overrides() {}
  /** The whole table in Manual (0.1.92, Mark, 19 Nov 2026: "a manual mode that's all in"): OVERRIDE|MANUAL|ALL|1 or 2|reason
   *  puts every army in Manual at once; OVERRIDE|MANUAL|ALL|0|-|STAND or TURN:<side> brings them all back to the rules,
   *  after the return check of each. Each army keeps its own record (its span), as when one army was switched alone. */
  static void manualAll(Game g, Action a) {
    String mode = a.arg(2); boolean on = !"0".equals(mode);
    if (mode == null || !(mode.equals("0") || mode.equals("1") || mode.equals("2"))) throw Action.bad();
    String why = a.args.size() > 3 ? a.arg(3) : "";
    if (on) {
      g.need(g.manual.size() < Side.values().length, "err.notLegalNow");
      for (Side s : Side.values()) {
        if (g.manual.contains(s)) continue;
        g.manual.add(s); g.manualFrom.put(s, g.historySize() + 1); g.manualHand.put(s, g.hands.get(s).size());
      }
      if ("2".equals(mode)) for (Side s : Side.values()) g.supervised.add(s);
    } else {
      g.need(!g.manual.isEmpty(), "err.notLegalNow");
      for (Side s : Side.values()) if (g.manual.contains(s)) { java.util.List<Msg> bad = g.returnCheck(s); g.need(bad.isEmpty(), "err.returnCheck"); }
      String at = a.args.size() > 4 ? a.arg(4) : null;
      if (at == null || !(at.equals("STAND") || at.equals("TURN:TOP") || at.equals("TURN:BOTTOM"))) throw Action.bad();
      for (Side s : Side.values()) {
        if (!g.manual.contains(s)) continue;
        Integer from = g.manualFrom.remove(s); g.manualHand.remove(s); g.manual.remove(s); g.supervised.remove(s);
        if (from != null) { g.manualSpans.add(new int[] { from, g.historySize() + 1 }); g.log("log.manualSpan", s, from, g.historySize() + 1); }
      }
      if (at.startsWith("TURN:")) g.resumeTurn(Side.valueOf(at.substring(5)));
      else { g.need(g.procs.isEmpty(), "err.halfBattle"); ordersGoOn(g); }   // as it stands: not with a battle half-fought
    }
    g.overrides--;   // switching is not itself a change to the game
    g.log(on ? ("2".equals(mode) ? "log.manualAllOnSupervised" : "log.manualAllOn") : "log.manualAllOff", why);
  }
  /** EP3 (Mark, Issus Game 010: "Back to the Rules, should mean just that - just cancel the correction mode there and
   *  then"): back to the rules in the middle of the orders, the orders are worked out afresh from the board as it now
   *  stands; with no unit left to order, ordering ends by itself (OA1) rather than waiting on a step nobody can take. */
  static void ordersGoOn(Game g) {
    if (!g.option(Game.EP3) || g.phase != Game.Phase.ORDER || g.decision == null || g.decision.kind != Decision.Kind.ORDER || !g.procs.isEmpty()) return;
    Orders.orderDecisionOrEnd(g);
  }
  static void apply(Game g, Action a) {
    String k = a.arg(0);
    if (k == null) throw Action.bad();   // #129
    g.overrides++;
    switch (k) {
      case "BLOCKS": { Piece p = g.piece(a.intArg(1)); int n = a.intArg(2); g.need(!p.isLeader() && n >= 1 && n <= Math.max(p.kind.blocks, p.startBlocks), "err.override"); p.blocks = n; g.log("log.overrideBlocks", Msg.p(p), n); break; }
      case "PLACE": { Piece p = g.piece(a.intArg(1)); Hex h = a.hex(2); g.need(g.board.onBoard(h), "err.override"); Hex from = p.hex; p.hex = h; p.gone = false; g.log("log.overridePlace", Msg.p(p), h);
        if (g.supervised(p.side)) {   // the rules monitor (Supervised Manual): could the piece have got there?
          int reach = p.isLeader() ? 3 : p.kind.move;
          g.log(from != null && Board.distance(from, h) <= reach ? "log.monitorMoveOk" : "log.monitorMoveNo", Msg.p(p), h);
        }
        break; }
      case "REMOVE": { Piece p = g.piece(a.intArg(1)); g.removeNoBanner(p, "log.overrideRemove"); break; }
      case "UNUSED": {   // a v4.3 log's roll no attack by the rules could have made (ccaue.legacy.V4Replay): only said, nothing changes
        Side s = a.side(1); int n = a.intArg(2); Piece t = a.args.size() > 4 && a.intArg(3) > 0 ? g.piece(a.intArg(3)) : null;
        g.need(n >= 1 && n <= 12, "err.override");
        if (t != null) g.log("log.overrideUnusedAt", s, n, Msg.p(t)); else g.log("log.overrideUnused", s, n);
        break;
      }
      case "BANNERS": { Side s = a.side(1); int n = a.intArg(2);
        // the banner track too (Mark, 20 Nov 2026, from the CCN 5.2 build): a banner added by hand takes a slot of its own, one taken away leaves the track
        int had = g.banners.get(s); java.util.List<Msg> bl = g.bannerLog.get(s); java.util.List<int[]> bi = g.bannerInfo.get(s);
        for (int j = had; j < n; j++) { Msg why = Msg.of("banner.manual"); bl.add(why); g.noteBanner(s, why); }
        for (int j = n; j < had && !bl.isEmpty(); j++) { bl.remove(bl.size() - 1); if (!bi.isEmpty()) bi.remove(bi.size() - 1); }
        g.banners.put(s, n); g.log("log.overrideBanners", s, n); g.checkVictory(); break; }
      case "MANUAL": {   // a side plays in Manual (#32): its moves are its own, each a logged override
        if ("ALL".equals(a.arg(1))) { manualAll(g, a); break; }
        Side s = a.side(1); String mode = a.arg(2); boolean on = !"0".equals(mode);
        g.need(on != g.manual.contains(s), "err.notLegalNow");
        if (on) { g.manual.add(s); if ("2".equals(mode)) g.supervised.add(s); g.manualFrom.put(s, g.historySize() + 1); g.manualHand.put(s, g.hands.get(s).size()); }
        else {
          boolean checked = a.args.size() > 4;   // games from 0.1.37 name where play goes on; earlier ones replay as played
          if (checked) { java.util.List<Msg> bad = g.returnCheck(s); g.need(bad.isEmpty(), "err.returnCheck"); }   // put right first
          Integer from = g.manualFrom.remove(s); g.manualHand.remove(s); g.manual.remove(s); g.supervised.remove(s);
          if (from != null) { g.manualSpans.add(new int[] { from, g.historySize() + 1 }); g.log("log.manualSpan", s, from, g.historySize() + 1); }
          String at = checked ? a.arg(4) : "STAND";   // where play goes on: TURN:<side> or STAND (as it stands)
          if (at == null || !(at.equals("STAND") || at.equals("TURN:TOP") || at.equals("TURN:BOTTOM"))) throw Action.bad();   // #129
          if (at.startsWith("TURN:")) { g.need(g.manual.isEmpty(), "err.notLegalNow"); g.resumeTurn(Side.valueOf(at.substring(5))); }
          else if (checked) { g.need(g.procs.isEmpty() || g.manual.size() > 0, "err.halfBattle"); if (g.manual.isEmpty()) ordersGoOn(g); }   // as it stands: not with a battle half-fought
        }
        g.overrides--;   // switching is not itself a change to the game
        String why = a.args.size() > 3 ? a.arg(3) : "";
        g.log(on ? ("2".equals(mode) ? "log.manualOnSupervised" : "log.manualOn") : "log.manualOff", s, why);
        break;
      }
      case "ORDER": { Piece p = g.piece(a.intArg(1)); boolean on = "1".equals(a.arg(2)); p.ordered = on; g.log(on ? "log.manualOrder" : "log.manualUnorder", Msg.p(p)); break; }
      case "BACK": {   // a lost piece brought back to a hex, a unit at full strength (#32)
        Piece p = g.piece(a.intArg(1)); Hex h = a.hex(2); g.need(p.gone && g.board.onBoard(h) && !g.occupied(h) || p.isLeader() && p.gone && g.board.onBoard(h) && g.leaderAt(h) == null, "err.override");
        p.gone = false; p.hex = h; if (!p.isLeader()) p.blocks = Math.max(p.kind.blocks, p.startBlocks); g.log("log.manualBack", Msg.p(p), h); break;
      }
      case "ROLL": {   // n dice by hand, through the module's dice (secured as any roll); at a target: its hits and flags counted (#32)
        int n = a.intArg(1); g.need(n >= 1 && n <= 16, "err.override");
        Piece at = a.args.size() > 3 && !a.arg(2).equals("-") ? g.piece(a.intArg(2)) : null, d = at != null ? g.piece(a.intArg(3)) : null;
        java.util.List<Types.Face> faces = g.rollDice(n);
        Game.Roll r = g.showRoll(at != null ? at.side : g.active(), Msg.of("ov.manualRoll"), faces, d == null ? -1 : d.id);
        if (d != null) {
          boolean close = at.hex != null && d.hex != null && Board.distance(at.hex, d.hex) <= 1;
          boolean helmets = g.option(Game.EP4) && close && !at.isLeader() && !d.isLeader() && Combat.helmetsHit(g, at);   // EP4 (Mark, Issus Game 011): leader hits counted as in battle
          int hits = 0, flags = 0;
          for (Types.Face f : faces) {
            if (f == Types.Face.FLAG) flags++;
            else if (d.isLeader() ? f == Types.Face.LEADER : (f.weight() != null && f.weight() == d.kind.weight) || (close && f == Types.Face.SWORD) || (helmets && f == Types.Face.LEADER)) hits++;
          }
          r.hits = hits; r.flags = flags;
          if (g.supervised(at.side)) { int rules = Combat.diceByRules(g, at, d); g.log(rules == n ? "log.monitorDiceOk" : "log.monitorDiceNo", n, rules); }
          g.log("log.manualRollAt", Msg.p(at), Msg.dice(faces), Msg.p(d), hits, flags);
        } else g.log("log.manualRoll", n, Msg.dice(faces));
        break;
      }
      case "DRAW": {   // a hand correction (core standard "Hand corrections", PlayFlow.correction): a hand short by mistake draws a card
        Side s = a.side(1); g.need(!g.hiddenHands() && g.solo == null && g.epic == null, "err.override");
        g.hands.get(s).add(g.drawCard(s)); g.log("log.handFixDraw", s); break;
      }
      case "DISCARD": {   // ... or a hand long by mistake discards one at random, face up and named
        Side s = a.side(1); java.util.List<Card> h = g.hands.get(s);
        g.need(!g.hiddenHands() && g.solo == null && g.epic == null && !h.isEmpty(), "err.override");
        Card c = h.remove(g.rand(h.size())); g.discard.add(c); g.log("log.handFixDiscard", s, c); break;
      }
      case "DRAWC": { Side s = a.side(1); g.hands.get(s).add(g.drawCard(s)); g.log("log.manualDraw", s); break; }
      case "TAKEDISC": { Side s = a.side(1); Card c = a.card(2); g.need(g.discard.remove(c), "err.override"); g.hands.get(s).add(c); g.log("log.manualTake", s, c); break; }
      case "DISCARDC": { Side s = a.side(1); Card c = a.card(2); g.need(g.hands.get(s).remove(c), "err.override"); g.discard.add(c); g.log("log.manualDiscard", s, c); break; }
      case "SWAPC": {   // a card a v4.3 log played that the hand does not hold (ccaue.legacy.V4Replay): a hand card goes back to the deck for it
        Side s = a.side(1); Card give = a.card(2), take = a.card(3);
        g.need(!g.hiddenHands(), "err.override");   // hidden hands: the deck here only counts its cards
        g.need(g.hands.get(s).contains(give) && (g.deck.contains(take) || g.discard.contains(take)), "err.override");   // checked first: a refused swap changes nothing
        g.hands.get(s).remove(give); if (!g.deck.remove(take)) g.discard.remove(take);
        g.deck.add(give); g.hands.get(s).add(take); g.log("log.manualSwap", s, give, take); break;
      }
      case "DISCARDR": { Side s = a.side(1); java.util.List<Card> h = g.hands.get(s); g.need(!h.isEmpty() && !g.hiddenHands(), "err.override");   /* hidden hands: a correction never has a hidden card shown */ Card c = h.remove(g.rand(h.size())); g.discard.add(c); g.log("log.manualDiscardRandom", s, c); break; }
      case "CATCHUP": {   // the side whose turn has just ended finishes it (core InGameRules, v0.225.0; as CCN UE): OVERRIDE|CATCHUP|reason
        g.need(g.catchUpAvailable(), "err.notLegalNow");
        String why = a.args.size() > 1 ? a.arg(a.args.size() - 1) : "";
        g.log("log.catchUp", g.lastTurn.side, g.lastTurn.played, why);
        g.startCatchUp();
        break;
      }
      case "OPTION": {   // an optional rule changed during the game (core InGameRules): OVERRIDE|OPTION|name|1 or 0|reason
        String o = a.arg(1); boolean on = "1".equals(a.arg(2));
        g.need(o != null && changeableOptions(g).contains(o) && on != g.options.contains(o), "err.notLegalNow");
        if (on) g.options.add(o); else g.options.remove(o);
        String why = a.args.size() > 3 ? a.arg(a.args.size() - 1) : "";
        g.log(on ? "log.optionOn" : "log.optionOff", Msg.k(optKey(o)), why);
        g.refreshAfterOption();
        break;
      }
      default: throw g.err("err.override");
    }
  }
  /** The scenario option words of rules that act only during play, so may be changed in the middle of a game. Any other
   *  word (cards dealt, set-up, war machines on the board, banners needed) was settled as the battle was set out. */
  static final java.util.List<String> IN_PLAY = java.util.Arrays.asList("ARMY_INTEGRITY", "CAV_ATTACK_FIRST:", "DECIUS:", "HEDGES",
      "IMPETUOUS:", "JULIAN:", "LEADER_BANNERS:", "LEADER_DIE:", "LEADER_MOVE2:", "LEGION_MOVE2:", "OUTFLANKED", "PARTHIAN_SHOT",
      "PHALANX_INFLEXIBLE:", "PUNIC_TRICK:", "SUNSET", "TACTICAL_FLEX:", "SWORDS_BACK:", "SPECIAL_RETREAT:", "SWORDS_FIRE:");
  static boolean inPlay(String word) {
    for (String k : IN_PLAY) if (k.endsWith(":") ? word.startsWith(k) : word.equals(k)) return true;
    return false;
  }
  /** The options that may change in this game (core InGameRules): the scenario's optional rules, as one, when every one
   *  of them acts only during play (Ancients' optional rules are the scenario's own, taken or left together). */
  static java.util.List<String> changeableOptions(Game g) {
    java.util.List<String> l = new java.util.ArrayList<>();
    if (g.phase == Game.Phase.OVER || g.scenario.optionals.isEmpty()) return l;
    for (String w : g.scenario.optionals) if (!inPlay(w)) return l;
    l.add(Game.OPTIONAL_RULES);
    return l;
  }
  /** The text key naming an option in the menu and the log. */
  static String optKey(String o) { return Game.OPTIONAL_RULES.equals(o) ? "ui.panel.scenarioOptionals" : "opt." + o; }
}
