// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.engine;
import ccue.engine.Side;
import ccue.engine.Msg;

import ccaue.engine.Board.Hex;
import java.util.*;

/** What the engine is waiting for: who must act, what kind of input, and the legal choices. */
public final class Decision implements java.io.Serializable {
  public enum Kind {
    PLAY_CARD,        // active player plays a Command card (cards = hand)
    ORDER,            // select units/leaders to order (pieces = orderable), ORDERS_DONE to finish
    MOVE,             // move ordered pieces, MOVES_DONE to finish
    COMBAT,           // pick an ordered unit and a target, COMBAT_DONE to finish
    RESPOND,          // defender's response to a declared Close Combat (options: STAND, EVADE, FIRST_STRIKE)
    IGNORE_FLAGS,     // owner chooses how many flags to ignore (0..max)
    RETREAT,          // owner chooses the next retreat hex (hexes)
    EVADE,            // owner chooses the evading unit's next hex (hexes)
    LEADER_RETREAT,   // owner chooses where a leader evades to (hexes; "OFF" in options for off the battlefield)
    ADVANCE,          // Momentum Advance or the cavalry's extra hex (hexes), or DECLINE
    BONUS_ATTACK,     // bonus Close Combat target (hexes), or DECLINE
    SELECT_PIECE,     // generic piece pick (Rally: the unit to rally with a die), DECLINE to stop
    LEADER_CHECK,     // a leader casualty check waits for its roll (ROLL), made by the other side (subject = the leader)
    SOLO_FLIP,        // CDG Solo System: turn a face-down card (options = slot letters), CHOOSE_CARD|slot
    SOLO_KEEP,        // Power of Three: the card to keep (cards), CHOOSE_CARD|card
    EPIC_PLAY,        // Epic: play a card (cards; Epic.plays gives the ways), PLAY_CARD|card|play; DECLINE when done (options DONE / PASS)
    EPIC_INITIATIVE,  // Epic Field General's Initiative: ROLL or DECLINE; then SELECT_PIECE (pieces) for the result
    EPIC_KEEP,        // Epic Order One Unit draw: keep cards (cards, max), CHOOSE_CARD|card
    EPIC_ALLOT,       // Epic team play: the Overall Commander shares an Army Command's orders (max), ALLOT|left|center|right
    EPIC_DICE,        // Epic team play: the Overall Commander gives each I Am Spartacus / Rally die to a section (max = dice), ALLOT|L|C|R... one letter per die
    CHAMPION_BLOCK,   // after the Battle of Champions, a side adds a surviving champion block to a hoplite unit (pieces), SELECT_PIECE|id
    PLACE_LEADER,     // before the first turn, a side places a leader (subject) on the battlefield (hexes), SELECT_HEX|hex
    DEFECT,           // RV1, 607 Mycale: the side that removed a camp picks the enemy unit that changes sides (pieces), SELECT_PIECE|id
    BATTLE_BACK,      // RV1: the defender may Battle Back or not (options BATTLE_BACK, NO_BATTLE_BACK), RESPOND|option (Battle FAQ: "MAY")
    RAMPAGE_ORDER,    // RV1: the player who caused a Rampage picks the next unit or leader it rolls against (pieces), SELECT_PIECE|id
    CARD_AS,          // BS08: the card played may be used as another (options: AS_PLAYED and the card names), RESPOND|option
    SOLO_FIRST_STRIKE,// Power of Three: a First Strike in hand is played first (pieces = units next to an enemy), ATTACK|unit|hex
    PASS_DISCARD,     // X02 pass turn: a card to discard (cards; max = still to discard), CHOOSE_CARD|card
    ALLY,             // a scenario's four-player game (Allies): discard three (cards), trade (options GIVE:army, then cards), lend (pieces); CHOOSE_CARD / SELECT_PIECE, DECLINE
    FIRE_OR_CLOSE,    // X53: the attacker fires at the adjacent enemy or close-combats it (options CLOSE, FIRE), RESPOND|option
    GAME_OVER
  }

  public final Kind kind;
  public final Side side;
  /** English prompt (logs, tests); the UI renders {@link #msg} in the reader's language. */
  public final String prompt;
  public final Msg msg;
  public final List<Hex> hexes = new ArrayList<>();
  public final List<Integer> pieces = new ArrayList<>();
  public final List<Card> cards = new ArrayList<>();
  public final List<String> options = new ArrayList<>();
  public int max;             // IGNORE_FLAGS maximum, or remaining selections
  public boolean canDecline;  // DECLINE allowed
  /** The piece this decision is about (the retreating unit, the advancing unit, the defender...), or 0. */
  public int subject;

  public Decision(Kind k, Side s, Msg msg, String english) { kind = k; side = s; this.msg = msg; this.prompt = english; }
  /** A copy with these cards instead (hidden hands: this computer's view of its own cards). */
  public Decision copyWithCards(List<Card> cs) {
    Decision d = new Decision(kind, side, msg, prompt);
    d.hexes.addAll(hexes); d.pieces.addAll(pieces); d.options.addAll(options); d.cards.addAll(cs); d.max = max; d.canDecline = canDecline; d.subject = subject;
    return d;
  }
  @Override public String toString() {
    return kind + " (" + side + "): " + prompt + (hexes.isEmpty() ? "" : " hexes=" + hexes) + (pieces.isEmpty() ? "" : " pieces=" + pieces)
        + (options.isEmpty() ? "" : " options=" + options) + (cards.isEmpty() ? "" : " cards=" + cards) + (max > 0 ? " max=" + max : "");
  }
}
