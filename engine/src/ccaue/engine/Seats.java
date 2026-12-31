// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.engine;

import ccaue.engine.Types.*;
import java.util.*;

/**
 * Epic Ancients II team play (rules section 1, Number of Players): each army has an Overall Commander (O) and three Field
 * Generals, one for each section: Left (L), Center (C), Right (R). Eight players: four a side. Six: the Center Field
 * General is also the Overall Commander. Four: one player is the Left and Right Field General (position F), the other the
 * Overall Commander and Center Field General. Two (and every standard battle): one player holds every seat.
 *
 * <p>The engine stays one sequential game; this class says which seats may answer a decision and which seat commands a
 * piece. The interface lets a player act only through the seats he holds (Mark, 4 Nov 2026, as CCN UE): the Overall
 * Commander plays and keeps the cards and ends each phase; a Field General orders, moves and battles the units of his
 * section (a unit on a section line belongs to both), and answers for them when they are attacked. Seats with no player
 * are covered by the Overall Commander. The game option is {@code PLAYERS:n}.
 */
public final class Seats {
  private Seats() {}
  public static final String ALL = "OLCR";

  /** Players in this game (2, 4, 6 or 8); always 2 for a standard battle. */
  public static int players(Game g) {
    if (!g.board.isEpic()) return 2;
    for (String o : g.options()) if (o.startsWith("PLAYERS:")) {
      try { int n = Integer.parseInt(o.substring(8)); if (n == 4 || n == 6 || n == 8) return n; } catch (NumberFormatException e) { }
    }
    return 2;
  }
  /** The positions at each army's table for a player count: O, F (4 players), L, C, R. */
  public static String positions(int n) {
    switch (n) { case 4: return "OF"; case 6: return "OLR"; case 8: return "OLCR"; default: return "O"; }
  }
  /** The seats a position holds. */
  public static String held(int n, char pos) {
    if (n != 4 && n != 6 && n != 8) return ALL;
    switch (pos) {
      case 'O': return n == 8 ? "O" : "OC";
      case 'F': return n == 4 ? "LR" : "";
      case 'L': case 'R': return n >= 6 ? String.valueOf(pos) : "";
      case 'C': return n == 8 ? "C" : "";
      default: return "";
    }
  }
  /** The position that holds a seat. */
  public static char positionOf(int n, char seat) {
    for (char p : positions(n).toCharArray()) if (held(n, p).indexOf(seat) >= 0) return p;
    return 'O';
  }
  public static boolean meets(String a, String b) { for (char ch : a.toCharArray()) if (b.indexOf(ch) >= 0) return true; return false; }
  static String letters(EnumSet<Board.Flank> s) { return Epic.code(s); }
  static String letter(Board.Flank f) { return Epic.SECS[f.ordinal()]; }

  /** The Field General seats commanding a piece: the section(s) it was ordered in this turn, else the section(s) it
   *  stands in (seen from its own army); a piece off the battlefield: any seat. */
  public static String ofPiece(Game g, Piece p) {
    if (g.allies != null) return String.valueOf(g.allies.seat(g.allies.armyOf(p)));   // four players: its army's player
    if (p.hex == null) return ALL;
    String here = letters(g.board.flanks(p.hex, p.side));
    if (p.seat != null && !p.seat.isEmpty() && (p.ordered || p.detached)) {
      // its move, and an attacker's whole combat (momentum advance and bonus combat included), stay with the general who
      // ordered it; one that moved wholly into another section fights under that section's general (Mark, 22 Nov 2026;
      // core standards "Who controls a unit in team play")
      if (g.phase != Game.Phase.COMBAT || p.battled) return p.seat;
      return meets(here, p.seat) ? p.seat : here;
    }
    return here;
  }
  /** The sections that take in the piece's hex or a hex next to it: their generals may also act for it (Mark, 22 Nov 2026:
   *  "either player may order or unorder the unit in ambiguous situations ... where the adjacent general might consider
   *  they should have control ... allow it"). */
  public static String near(Game g, Piece p) {
    if (p == null || p.hex == null) return "";
    EnumSet<Board.Flank> f = EnumSet.copyOf(g.board.flanks(p.hex, p.side));
    for (Board.Hex n : g.board.neighbours(p.hex)) { try { f.addAll(g.board.flanks(n, p.side)); } catch (RuntimeException e) { /* off the map */ } }
    return letters(f);
  }
  /** The general's section(s) that ordered the piece this turn, for the hover ("" for none). */
  public static String orderedBy(Game g, Piece p) {
    if (p == null || !(p.ordered || p.detached) || players(g) <= 2) return "";
    if (g.allies != null) return String.valueOf(g.allies.seat(g.allies.armyOf(p)));
    if (p.seat != null && !p.seat.isEmpty()) return p.seat;
    if (g.epic == null || g.phase != Game.Phase.ORDER) return "";
    Epic.Issue is = p.issue != 0 && g.epic.issue(p.issue) != null ? g.epic.issue(p.issue) : g.epic.current(g);   // EPIC_SIM: the card it was ordered under
    return is == null || is.army ? "" : Epic.seatFor(g, p, is);
  }

  /** The seats that may answer a decision ("" for nobody). */
  public static String forDecision(Game g, Decision d) {
    if (d == null || d.side == null) return "";
    if (players(g) <= 2) return ALL;
    if (g.allies != null) { String a = g.allies.deciding(g, d); return a == null ? "OL" : String.valueOf(g.allies.seat(a)); }   // four players: each army's own player (O: the side's first, L: its second)
    switch (d.kind) {
      case EPIC_PLAY: case EPIC_KEEP: case EPIC_ALLOT: case EPIC_DICE: case PLAY_CARD: case PASS_DISCARD: case PLACE_LEADER: case CHAMPION_BLOCK: return "O";
      case EPIC_INITIATIVE: {
        if (g.epic != null && g.epic.initFace == null && Epic.sim(g)) { StringBuilder b = new StringBuilder(); for (Board.Flank f : g.epic.initiative) b.append(letter(f)); if (b.length() > 0) return dedupe(b.toString()); }   // EPIC_SIM: each still to roll
        return g.epic != null && g.epic.initSection != null ? letter(g.epic.initSection) : ALL;
      }
      case ORDER: {
        Epic.Issue is = g.epic == null ? null : g.epic.current(g);
        if (is == null || is.army) return ALL;
        StringBuilder b = new StringBuilder(letters(is.widens() ? g.epic.reach(g) : is.secs));   // a widening card: the next section's General may join
        for (int id : d.pieces) b.append(near(g, g.piece(id)));   // the general next to a unit may order it (pieceOk)
        for (Piece p : g.pieces) if (p.ordered && p.side == d.side && !p.gone) b.append(near(g, p));   // ... or take its order back
        if (Epic.sim(g)) { for (Epic.Issue i : g.epic.issues) if (!i.done && !i.army) b.append(letters(i.secs)); b.append(g.epic.earlyDice(g)); }   // EPIC_SIM: every general with a card, or a die to roll
        StringBuilder u = new StringBuilder(); for (char ch : ALL.toCharArray()) if (b.indexOf(String.valueOf(ch)) >= 0) u.append(ch);
        return u.toString();
      }
      case SELECT_PIECE: return g.effective == Card.RALLY && g.diceSec == null ? "O" : ALL;   // Epic Rally: the Overall Commander spreads the blocks (his dice once given to sections: each Field General)
      case RESPOND: return "O" + subjectSeats(g, d);                       // First Strike comes from the Overall Commander's hand
      case RETREAT: case EVADE: case BATTLE_BACK: case FIRE_OR_CLOSE: case IGNORE_FLAGS: case ADVANCE: case BONUS_ATTACK: case LEADER_RETREAT: return subjectSeats(g, d);
      default: return ALL;
    }
  }
  private static String subjectSeats(Game g, Decision d) {
    if (d.subject <= 0) return ALL;
    Piece p = g.piece(d.subject);
    String o = ofPiece(g, p) + near(g, p); StringBuilder u = new StringBuilder(); for (char ch : ALL.toCharArray()) if (o.indexOf(ch) >= 0) u.append(ch);
    return u.toString();
  }
  /** The seats that may end the decision's step (Done ordering, end movement, end battles). */
  public static String toFinish(Game g, Decision d) {
    if (d == null || d.side == null) return "";
    if (players(g) <= 2) return ALL;
    if (g.allies != null) return forDecision(g, d);
    switch (d.kind) {
      case MOVE: case COMBAT: return "O";   // every seat reports Finished; the Overall Commander moves the game on
      case ORDER: {
        Epic.Issue is = g.epic == null ? null : g.epic.current(g);
        if (Epic.sim(g)) { StringBuilder b = new StringBuilder("O"); for (Epic.Issue i : g.epic.finishable(g)) b.append(i.army ? "" : letters(i.secs)); return dedupe(b.toString()); }   // EPIC_SIM: each general his own Done (and the Overall Commander for an absent one)
        return is == null || is.army ? "O" : letters(is.secs);
      }
      default: return forDecision(g, d);
    }
  }
  static String dedupe(String s) { StringBuilder u = new StringBuilder(); for (char ch : ALL.toCharArray()) if (s.indexOf(ch) >= 0) u.append(ch); return u.toString(); }
  /** EPIC_SIM: may a holder of these seats press Done for this card (its own general's, or the Overall Commander)? */
  public static boolean finishOk(Game g, Epic.Issue i, String seats) {
    if (players(g) <= 2 || i == null) return true;
    if (g.allies != null) return meets(seats, forDecision(g, g.decision()));
    return seats.indexOf('O') >= 0 || (!i.army && meets(seats, letters(i.secs)));
  }
  /** May a holder of these seats act on this piece for this decision? */
  public static boolean pieceOk(Game g, Decision d, Piece p, String seats) {
    if (players(g) <= 2) return true;
    if (g.allies != null) {   // four players: a player acts for his own army's pieces (lending: the lender)
      if (!meets(seats, forDecision(g, d))) return false;
      return p == null || p.side != d.side || meets(seats, String.valueOf(g.allies.seat(g.allies.armyOf(p))));
    }
    String fd = forDecision(g, d);
    if (!meets(seats, fd)) return false;
    switch (d.kind) {
      case MOVE: case COMBAT: return meets(seats, ofPiece(g, p) + near(g, p));
      case ORDER: {
        String mine = ofPiece(g, p);
        Epic.Issue is = g.epic == null ? null : g.epic.current(g);
        if (is != null && !is.army) { String in = letters(is.widens() ? g.epic.reach(g) : is.secs); StringBuilder b = new StringBuilder(); for (char ch : mine.toCharArray()) if (in.indexOf(ch) >= 0) b.append(ch); mine = b.length() == 0 ? mine : b.toString(); }
        return meets(seats, mine) || meets(seats, near(g, p));   // a shared hex, or one next to his section
      }
      case SELECT_PIECE: return (g.effective == Card.RALLY && g.diceSec == null) || meets(seats, ofPiece(g, p) + near(g, p));
      default: return true;
    }
  }

  /** The seats a player holds: his position's seats, and (as Overall Commander) every seat nobody holds. */
  public static String effective(int n, char pos, String emptyPositions) {
    StringBuilder b = new StringBuilder(held(n, pos));
    if (pos == 'O') for (char e : emptyPositions.toCharArray()) b.append(held(n, e));
    return b.toString();
  }
}
