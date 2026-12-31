// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.engine;

import ccaue.engine.Board.Hex;
import java.util.*;

/** Plays random legal actions (soak tests; a stand-in opponent until the AI exists). */
public final class RandomPlayer {
  private final Random r;
  public RandomPlayer(Random r) { this.r = r; }

  public Action choose(Game g) {
    Decision d = g.decision();
    switch (d.kind) {
      case PLAY_CARD:
        if (d.options.contains("PASS") && r.nextInt(6) == 0) return new Action(Action.Type.CHOOSE_CARD, "PASS");   // X02
        if (d.options.contains("SKIP_CARD") && (d.cards.isEmpty() || r.nextInt(4) == 0)) return new Action(Action.Type.CHOOSE_CARD, "SKIP_CARD");   // X50
        if (d.options.contains("EL_PANIC") && (d.cards.isEmpty() || r.nextInt(6) == 0)) return new Action(Action.Type.CHOOSE_CARD, "EL_PANIC");   // X73
        if (d.options.contains("REINF") && r.nextInt(2) == 0) return new Action(Action.Type.CHOOSE_CARD, "REINF");   // X68
        if (d.options.contains("ENTER") && r.nextInt(2) == 0) return new Action(Action.Type.CHOOSE_CARD, "ENTER");   // X57
        if (d.options.contains("RESERVE") && r.nextInt(3) == 0) return new Action(Action.Type.CHOOSE_CARD, "RESERVE");   // X09
        for (String o : new String[] { "CAVMOVE", "MARCH", "TRICK", "REPLACE", "PAUSE", "PANIC", "GEN_RETREAT", "SINGLE_COMBAT" }) if (d.options.contains(o) && r.nextInt(4) == 0) return new Action(Action.Type.CHOOSE_CARD, o);   // X12
        for (String o : new String[] { "ARRIVE", "TURN_FIGHT", "DEVOTIO" }) if (d.options.contains(o) && r.nextInt(3) == 0) return new Action(Action.Type.CHOOSE_CARD, o);   // JD110, JD149, JD19
        if (d.cards.isEmpty() && !d.options.isEmpty()) return new Action(Action.Type.CHOOSE_CARD, d.options.get(r.nextInt(d.options.size())));   // JD31: a choice before any card
        return new Action(Action.Type.PLAY_CARD, d.cards.get(r.nextInt(d.cards.size())).name());
      case PASS_DISCARD: return new Action(Action.Type.CHOOSE_CARD, d.cards.get(r.nextInt(d.cards.size())).name());
      case EPIC_ALLOT: {
        int[] n = new int[3]; for (int i = 0; i < d.max; i++) if (r.nextInt(6) > 0) n[r.nextInt(3)]++;
        return new Action(Action.Type.ALLOT, String.valueOf(n[0]), String.valueOf(n[1]), String.valueOf(n[2]));
      }
      case EPIC_DICE: { String[] l = new String[d.max]; for (int i = 0; i < d.max; i++) l[i] = String.valueOf("LCR".charAt(r.nextInt(3))); return new Action(Action.Type.ALLOT, l); }
      case ORDER:
        if (d.options.contains("ONE_UNIT") && r.nextInt(4) == 0) return new Action(Action.Type.CHOOSE_CARD, "ONE_UNIT");   // OB1: a Leadership card's other choice
        if (d.options.contains("FLANK") && r.nextInt(3) == 0) return new Action(Action.Type.CHOOSE_CARD, "FLANK");   // DC03
        if (d.pieces.isEmpty() || (r.nextInt(6) == 0 && !d.options.contains("MUST_ORDER"))) return new Action(Action.Type.ORDERS_DONE);
        return new Action(Action.Type.ORDER, String.valueOf(d.pieces.get(r.nextInt(d.pieces.size()))));
      case MOVE: {
        if (r.nextInt(12) == 0) for (Piece q : g.pieces()) if (g.canUnorder(q)) return new Action(Action.Type.UNORDER, String.valueOf(q.id));   // take an order back now and then
        boolean retire = g.epic != null && !g.epic.retireDone(g);
        if (!retire && (d.pieces.isEmpty() || r.nextInt(5) == 0)) return new Action(Action.Type.MOVES_DONE);
        Piece p = g.piece(d.pieces.get(r.nextInt(d.pieces.size())));
        if (retire) for (int id : d.pieces) { Piece q = g.piece(id); if (q.orderCard == Card.RETIRE_REFORM && !q.moveDone && !g.destinations(q).isEmpty()) p = q; }
        if (g.canExit(p) && r.nextInt(2) == 0) return new Action(Action.Type.MOVE, String.valueOf(p.id), "OFF");
        if (g.canKnockRampart(p) && r.nextInt(3) == 0) return new Action(Action.Type.MOVE, String.valueOf(p.id), "KNOCK");   // JB17
        if (g.canDig(p) && r.nextInt(3) == 0) return new Action(Action.Type.MOVE, String.valueOf(p.id), "DIG");   // X68
        if (g.canTestudo(p) && r.nextInt(3) == 0) return new Action(Action.Type.MOVE, String.valueOf(p.id), "TESTUDO");   // GC04
        List<Hex> hs = new ArrayList<>(g.destinations(p).keySet());
        if (hs.isEmpty()) return new Action(Action.Type.MOVES_DONE);
        return new Action(Action.Type.MOVE, String.valueOf(p.id), hs.get(r.nextInt(hs.size())).toString());
      }
      case COMBAT: {
        List<Piece> must = new ArrayList<>();
        for (int id : d.pieces) { Piece p = g.piece(id); if (p.mustBattle && !p.battled) must.add(p); }
        if (must.isEmpty() && (d.pieces.isEmpty() || r.nextInt(8) == 0)) return new Action(Action.Type.COMBAT_DONE);
        Piece p = must.isEmpty() ? g.piece(d.pieces.get(r.nextInt(d.pieces.size()))) : must.get(0);
        List<Hex> ts = g.targets(p);
        List<List<Hex>> rf = g.rollingPaths(p);   // 210 Rolling Fire
        if (!rf.isEmpty() && (ts.isEmpty() || r.nextInt(2) == 0)) {
          List<String> args = new ArrayList<>(Arrays.asList(String.valueOf(p.id), "ROLLING"));
          for (Hex h : rf.get(r.nextInt(rf.size()))) args.add(h.toString());
          return new Action(Action.Type.ATTACK, args.toArray(new String[0]));
        }
        return new Action(Action.Type.ATTACK, String.valueOf(p.id), ts.get(r.nextInt(ts.size())).toString());
      }
      case EPIC_PLAY: {
        if (d.options.contains("FATE") && r.nextInt(3) != 0) return new Action(Action.Type.ROLL);   // CDG solo: the Fate Die for another card
        if (d.options.contains("DISCARD3") && r.nextInt(8) == 0) return new Action(Action.Type.CHOOSE_CARD, "DISCARD3");   // four players
        if (d.canDecline && (d.cards.isEmpty() || r.nextInt(3) == 0)) return new Action(Action.Type.DECLINE);
        Card c = d.cards.get(r.nextInt(d.cards.size()));
        List<String> ps = g.epic.plays(g, c);
        return new Action(Action.Type.PLAY_CARD, c.name(), ps.get(r.nextInt(ps.size())));
      }
      case EPIC_INITIATIVE: {
        if (!d.options.isEmpty()) return r.nextInt(5) == 0 ? new Action(Action.Type.DECLINE) : new Action(Action.Type.ROLL);
        if (d.canDecline && r.nextInt(6) == 0) return new Action(Action.Type.DECLINE);
        return new Action(Action.Type.SELECT_PIECE, String.valueOf(d.pieces.get(r.nextInt(d.pieces.size()))));
      }
      case EPIC_KEEP: return new Action(Action.Type.CHOOSE_CARD, d.cards.get(r.nextInt(d.cards.size())).name());
      case ALLY: {   // four players: discard, trade, lend
        if (d.canDecline && r.nextInt(3) == 0) return new Action(Action.Type.DECLINE);
        if (!d.options.isEmpty()) return new Action(Action.Type.CHOOSE_CARD, d.options.get(r.nextInt(d.options.size())));
        if (!d.cards.isEmpty()) return new Action(Action.Type.CHOOSE_CARD, d.cards.get(r.nextInt(d.cards.size())).name());
        if (!d.pieces.isEmpty()) return new Action(Action.Type.SELECT_PIECE, String.valueOf(d.pieces.get(r.nextInt(d.pieces.size()))));
        return new Action(Action.Type.DECLINE);
      }
      case SOLO_FLIP: return new Action(Action.Type.CHOOSE_CARD, d.options.get(r.nextInt(d.options.size())));
      case SOLO_KEEP: return new Action(Action.Type.CHOOSE_CARD, d.cards.get(r.nextInt(d.cards.size())).name());
      case SOLO_FIRST_STRIKE: {
        Piece p = g.piece(d.pieces.get(r.nextInt(d.pieces.size())));
        List<Board.Hex> t = new ArrayList<>();
        for (Board.Hex n : g.board.neighbours(p.hex)) { Piece e = g.unitAt(n); if (e != null && e.side != p.side) t.add(n); }
        return new Action(Action.Type.ATTACK, String.valueOf(p.id), t.get(r.nextInt(t.size())).toString());
      }
      case RESPOND: return new Action(Action.Type.RESPOND, d.options.get(r.nextInt(d.options.size())));
      case CARD_AS: return new Action(Action.Type.RESPOND, d.options.get(r.nextInt(d.options.size())));
      case FIRE_OR_CLOSE: return new Action(Action.Type.RESPOND, d.options.get(r.nextInt(d.options.size())));
      case BATTLE_BACK: return new Action(Action.Type.RESPOND, d.options.get(r.nextInt(4) == 0 ? 1 : 0));
      case DEFECT:
      case RAMPAGE_ORDER: return new Action(Action.Type.SELECT_PIECE, String.valueOf(d.pieces.get(r.nextInt(d.pieces.size()))));
      case IGNORE_FLAGS: return new Action(Action.Type.IGNORE_FLAGS, String.valueOf(r.nextInt(d.max + 1)));
      case RETREAT: case EVADE: return new Action(Action.Type.RETREAT, d.hexes.get(r.nextInt(d.hexes.size())).toString());
      case CHAMPION_BLOCK: return new Action(Action.Type.SELECT_PIECE, String.valueOf(d.pieces.get(r.nextInt(d.pieces.size()))));
      case PLACE_LEADER: return new Action(Action.Type.SELECT_HEX, d.hexes.get(r.nextInt(d.hexes.size())).toString());
      case LEADER_RETREAT: {
        int n = d.hexes.size() + d.options.size(); int i = r.nextInt(n);
        return new Action(Action.Type.LEADER_RETREAT, i < d.hexes.size() ? d.hexes.get(i).toString() : d.options.get(i - d.hexes.size()));
      }
      case ADVANCE:
        if (r.nextInt(4) == 0) return new Action(Action.Type.DECLINE);
        return new Action(Action.Type.ADVANCE, d.hexes.get(r.nextInt(d.hexes.size())).toString());
      case BONUS_ATTACK:
        if (r.nextInt(4) == 0) return new Action(Action.Type.DECLINE);
        return new Action(Action.Type.BONUS_ATTACK, d.hexes.get(r.nextInt(d.hexes.size())).toString());
      case LEADER_CHECK: return new Action(Action.Type.ROLL);
      case SELECT_PIECE:
        if (d.pieces.isEmpty() || (d.canDecline && r.nextInt(5) == 0)) return new Action(Action.Type.DECLINE);
        return new Action(Action.Type.SELECT_PIECE, String.valueOf(d.pieces.get(r.nextInt(d.pieces.size()))));
      default: return null;
    }
  }
}
