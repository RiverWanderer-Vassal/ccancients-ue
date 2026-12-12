// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;

import ccaue.engine.Board.Hex;
import ccaue.engine.Decision;
import ccaue.engine.Game;
import ccaue.engine.Piece;
import ccue.engine.RulesNote;

/**
 * CCA's reasons for core's rules notes (v0.65.0; Mark, 30 Nov 2026: "will the module be able to provide such a detailed
 * rules commentary as a general service?" - "please"): why the rules refuse a picked unit the hex the player points at
 * or drops it on, in the same words as the films' notes ("Rules note: <the rule>"). Moves: Moves.whyNot; attacks:
 * Combat.whyNoAttack; retreats: the retreat rule. Null where the rules allow it or give no reason (the plain refusal
 * stays). Each answer comes from the game's own searches, quick enough for the hover.
 */
final class RuleNotes implements RulesNote.Source<Game, Piece, Hex> {
  static final RuleNotes SOURCE = new RuleNotes();
  private RuleNotes() {}

  @Override public String why(Game g, Piece p, RulesNote.Kind kind, Hex h) {
    if (g == null || p == null || h == null || h.equals(p.hex)) return null;
    Decision d = g.decision(); if (d == null) return null;
    switch (kind) {
      case MOVE:
        if (d.kind != Decision.Kind.MOVE || !d.pieces.contains(p.id) || g.destinations(p).containsKey(h)) return null;
        return StoryReader.rule(g.whyNot(p, h));
      case ATTACK:
        if (d.kind != Decision.Kind.COMBAT || g.targets(p).contains(h)) return null;
        return StoryReader.rule(g.whyNoAttack(p, h));
      case RETREAT:
        if ((d.kind != Decision.Kind.RETREAT && d.kind != Decision.Kind.EVADE) || d.subject != p.id || d.hexes.contains(h)) return null;
        return StoryReader.rule("why.retreatPath");
      default: return null;
    }
  }

  /** The kind of step a point on the board means for the picked piece now. */
  static RulesNote.Kind kindNow(Game g) {
    Decision d = g == null ? null : g.decision(); if (d == null) return RulesNote.Kind.OTHER;
    switch (d.kind) {
      case MOVE: return RulesNote.Kind.MOVE;
      case COMBAT: return RulesNote.Kind.ATTACK;
      case RETREAT: case EVADE: return RulesNote.Kind.RETREAT;
      default: return RulesNote.Kind.OTHER;
    }
  }
}
