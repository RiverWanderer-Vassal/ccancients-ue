// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.engine;
import ccue.engine.Side;

import ccaue.engine.Board.Hex;
import ccaue.engine.Types.*;

/** A unit (group of blocks) or a leader block. */
public final class Piece implements ccue.engine.Msg.Ref, java.io.Serializable {
  @Override public int id() { return id; }
  public final int id;
  public final Side side;
  public final Kind kind;       // null for a leader
  public final String name;     // leader name (or null for a unit)
  /** Image name (without .png) from the scenario: the army's sticker art. */
  public final String art;
  public Hex hex;               // null when off the battlefield
  public int blocks;
  /** Blocks the unit started the battle with (Rally restores up to this). */
  public int startBlocks;
  public boolean gone;          // eliminated, evaded off, or a war machine crew that escaped
  /** Scenario flags: no ranged weapons ("NR"), auxilia with bows (range 3), special unit name (e.g. Sacred Band). */
  public boolean noRanged, bow;
  /** JB01: a unit that throws javelins as light cavalry do (Lusitanian medium cavalry). */
  public boolean javelin;
  /** X11: a war machine set in its position: never moves, and a friendly unit (and leader) may share its hex. */
  public boolean emplaced;
  public String special;
  /** The army a piece belongs to when a side has two (option ARMIES:side, 210 Picenum: Lentulus' and Gellius'). */
  public String army;
  /** May not move or advance (306 Bibracte: the recruits left in the camp); may battle. */
  public boolean fixed;
  /** Not yet active (GC01: the tired Gauls): may not be ordered until attacked, or until Game.asleep says its turn has come. */
  public boolean dormant;
  /** Has been in contact with the enemy (CHARGE:side, GC02: the Alamanni charge ends at the first contact). */
  public boolean contact;
  /** Hexes the piece may not leave (603: the women and children and their leader stay in Argos), or null. */
  public java.util.Set<Board.Hex> confine;
  /** Set up before the first turn on one of these hexes (C3i21: a leader with one of the units named), or null. */
  public java.util.Set<Board.Hex> placeAt;
  /** ZONE_SETUP (JB21): the hexes this piece may be set up on before play; IF (optional units): the start option it needs. */
  public java.util.Set<Board.Hex> zone; public String ifOpt;
  /** Roman legion rules (Marius, Imperial, Julian Legions): heavy and medium infantry armed with pilum and sword
   *  (missile capable, range 2, 1 die whether holding or moving); Julian legions may also move 2 hexes without battling. */
  public boolean pilum, julian;
  /** Hoplite Infantry rule: a Medium Infantry hoplite may also be ordered by Order Mounted and Mounted Charge. */
  public boolean hoplite;
  /** The reserve group a piece waits off the battlefield in (null: on the battlefield from the start). */
  public String reserve;
  /** Siege (GC04): in testudo formation; carries the hot oil (one use). */
  public boolean testudo, oil;
  /** 608: "side/CARD/art": the unit goes over to that side, with that art, the first time that side plays that card. */
  public String defect;
  /** Hidden (AC01, BR01, TT01): null when seen; "#" alone, or the name of the group revealed together. */
  public String hidden;
  /** The map edge it retreats and evades toward when not its own (618: the Carducians, below the river). */
  public Side retreatTo;
  /** X05 (AMBUSH_RETREAT): where the retreat or evade now under way began; null between them. */
  public Board.Hex retreatFrom;

  // ---- per-turn state (reset at the start of each turn) ----
  public boolean ordered;
  public int moved;             // hexes moved this turn
  public boolean moveDone;      // may not move (again) this turn
  public boolean battled;       // has had its battle this turn (ranged or close)
  public boolean climbed;       // advanced from lower ground onto a very steep hill this turn (223): no bonus combat
  public boolean ditchOnly;     // X21: a phalanx that moved sideways next to a ditch battles only into the ditch
  public boolean noBattle;      // may not battle this turn (terrain, auxilia moved 2, war machine moved, joined by a leader...)
  public boolean mustBattle;    // warriors (or Double Time warriors) that charged 2+ hexes
  public boolean detached;      // a leader ordered to detach and move alone
  public boolean leaderJoined;  // a moving leader attached to this unit: it may move no further this turn
  public int fires;             // Darken the Sky: ranged combats made (2 allowed)
  public int extraDice;         // I Am Spartacus (+1) this turn
  public boolean secondMoveDone;// Move-Fire-Move: the second move has been made
  public boolean testudoSet;    // Siege: the testudo was formed or broken this turn
  public int firstMove;         // Move-Fire-Move: hexes moved before firing
  public boolean enteredMarshThisMove;
  /** The hex the piece started the turn in (RV1: only a unit that started the turn on a ford or marsh advances out). */
  public Hex turnHex;
  /** Epic: the card that ordered this piece this turn (null in the standard game: the turn's one card), the issue (card
   *  played) it belongs to, and whether that card was used as "1 unit of your choice". */
  public Card orderCard; public int issue; public boolean oneUnit;
  /** Epic team play: the Field General seat(s) commanding this piece this turn ("L", "LC"...), or "". */
  public String seat = "";

  Piece(int id, Side side, Kind kind, String name, String art, Hex hex) {
    this.id = id; this.side = side; this.kind = kind; this.name = name; this.art = art; this.hex = hex;
    this.blocks = kind == null ? 1 : kind.blocks; this.startBlocks = blocks;
  }
  /** A Baggage Wagon (Expansion 4): neither unit nor leader (kind null). Wagons are kept in Game.wagons, not pieces. */
  public boolean wagon;
  /** BR08: a wagon that is a transport ship: sails the sea hexes only, ordered by a Section card only. */
  public boolean ship;
  public boolean isLeader() { return kind == null && !wagon; }
  /** A leader with a name of his own, not the default name a leader piece carries ("Eastern_Leader", "Roman_Leader",
   *  "Greek_Leader"…): only a named leader gets a label on the battlefield (Mark, 27 Nov 2026: "I meant specifically ones
   *  that take the default Vassal name … Use the name in logs & other narrative of course but as labels on the board
   *  pieces it means nothing"). Titles such as "Legatus" or "Pontic General" keep their label. */
  public boolean named() {
    return isLeader() && name != null && !name.isEmpty() && !name.matches("(?i)([a-z]+[_ ])*leader");
  }
  /** Special units (expansions 1, 2, 4, 6; commandsandcolors.net unit pages): hits on leader symbols in Close Combat
   *  (Sacred Band, Silver Shields, Praetorian Guard, Skiritae); may ignore one flag (those and the Companions); ignore one
   *  sword in Close Combat (Companions); move two hexes and battle (Skiritae); bows, range 3 (Immortals). */
  public boolean specialIs(String... names) { if (special == null) return false; String s = special.replace('_', ' '); for (String n : names) if (s.equalsIgnoreCase(n)) return true; return false; }
  public boolean leaderHitsAlways() { return specialIs("Sacred Band", "Silver Shields", "Praetorian Guard", "Skiritae"); }
  public boolean specialFlag() { return specialIs("Sacred Band", "Silver Shields", "Praetorian Guard", "Skiritae", "Companions"); }
  public boolean specialSword() { return specialIs("Companions"); }
  /** Scenario option SPECIAL_SWORD:name — that special unit also ignores one sword in Close Combat. */
  /** SPECIAL_NEEDS:special=Leader (MM04 Cyrus' table companions): the unit's own sword and flag gifts only while that leader is with it. */
  public boolean specialLed(Game g) {
    if (special == null) return true;
    for (String o : g.rules()) if (o.startsWith("SPECIAL_ADJ:") && specialIs(o.substring(12).replace('_', ' '))) {   // MM12: only next to another of them
      if (hex == null) return false;
      for (Board.Hex h : g.board.neighbours(hex)) { Piece u = g.unitAt(h); if (u != null && u != this && u.side == side && u.specialIs(special.replace('_', ' '))) return true; }
      return false;
    }
    for (String o : g.rules()) if (o.startsWith("SPECIAL_NEEDS:") && o.indexOf('=') > 0 && specialIs(o.substring(14, o.indexOf('=')).replace('_', ' '))) { Piece l = g.attachedLeader(this); return l != null && l.name != null && l.name.contains(o.substring(o.indexOf('=') + 1).replace('_', ' ')); }
    return true;
  }
  public boolean specialSword(Game g) { if (!specialLed(g)) return false; if (specialSword()) return true; for (String o : g.rules()) if (o.startsWith("SPECIAL_SWORD:") && specialIs(o.substring(14).replace('_', ' '))) return true; return false; }
  /** Scenario options naming a special unit: KEY:name (SPECIAL_MOVE2, MUST_FLAG; JD scenarios; one flag ignored is XRules FLAG_IGNORE). */
  public boolean specialOpt(Game g, String key) { if (special == null) return false; for (String o : g.rules()) if (o.startsWith(key + ":") && specialIs(o.substring(key.length() + 1).replace('_', ' '))) return true; return false; }
  public boolean full() { return kind != null && (blocks >= startBlocks || specialIs("Regales")); }   // TT01: the regales fight at full strength until eliminated
  /** Ranged weapons (scenario flags may take them away, or add them to auxilia bows). */
  public boolean missile() { return kind != null && (kind.missile() || pilum || javelin || specialIs("Immortals", "Numidian Guard", "Ship") || bowCamel()) && !noRanged; }
  public int range() { return kind == null ? 0 : emplaced && kind.warMachine() ? 3 : specialIs("Tower") ? 4 : specialIs("Siege Engine") ? 2 : specialIs("Immortals", "Ship") ? 3 : specialIs("Numidian Guard") ? 2 : pilum ? 2 : bow && kind == Kind.AX ? 3 : bowCamel() ? Kind.LBC.range : javelin ? Kind.LC.range : kind.range; }
  /** Bow-armed though not a bow kind (LB, LBC): auxilia with the scenario's "bow", bow camels, the Immortals, and the
   *  archers on a tower (TT28; JD125). Marked with the bow icon on the board and in the Units reference (Mark, 22 Nov 2026). */
  public boolean bowArmed() { return kind != null && !noRanged && (bow || bowCamel() || specialIs("Immortals", "Tower", "Archery Tower")); }
  /** Bow-armed camels fire as Light Bow Cavalry (MMcG01: "Treat as LBC for ranged attacks"). */
  boolean bowCamel() { return kind != null && kind.camel() && (bow || specialIs("Bow Camels")); }
  public void resetTurn() {
    ordered = false; moved = 0; moveDone = battled = noBattle = ditchOnly = mustBattle = detached = leaderJoined = climbed = false;
    fires = 0; extraDice = 0; secondMoveDone = false; testudoSet = false; firstMove = 0; enteredMarshThisMove = false;
    orderCard = null; issue = 0; oneUnit = false; seat = ""; turnHex = hex;
  }
  /** Catch-up (Game.startCatchUp): this piece's per-turn state as q had it when its side's turn ended. */
  void copyTurn(Piece q) {
    ordered = q.ordered; moved = q.moved; moveDone = q.moveDone; battled = q.battled; noBattle = q.noBattle; ditchOnly = q.ditchOnly; mustBattle = q.mustBattle;
    detached = q.detached; leaderJoined = q.leaderJoined; climbed = q.climbed; fires = q.fires; extraDice = q.extraDice; secondMoveDone = q.secondMoveDone;
    testudoSet = q.testudoSet; firstMove = q.firstMove; enteredMarshThisMove = q.enteredMarshThisMove;
    orderCard = q.orderCard; issue = q.issue; oneUnit = q.oneUnit; seat = q.seat; turnHex = q.turnHex;
  }
  /** A copy for drawing only: the unit with the blocks the board still shows (hits whose dice are still landing), standing on
   *  at (an eliminated unit shown where it stood until its blocks fall). Never part of a game. */
  public Piece drawnAs(int shownBlocks, Board.Hex at) { Piece p = copy(); p.blocks = shownBlocks; p.gone = false; if (at != null) p.hex = at; return p; }
  Piece copy() {
    Piece p = new Piece(id, side, kind, name, art, hex);
    p.blocks = blocks; p.startBlocks = startBlocks; p.gone = gone; p.reserve = reserve; p.noRanged = noRanged; p.bow = bow; p.javelin = javelin; p.emplaced = emplaced; p.special = special; p.army = army; p.fixed = fixed; p.dormant = dormant; p.contact = contact; p.placeAt = placeAt; p.confine = confine; p.zone = zone; p.ifOpt = ifOpt;
    p.pilum = pilum; p.julian = julian; p.hoplite = hoplite; p.testudo = testudo; p.oil = oil; p.testudoSet = testudoSet;
    p.ordered = ordered; p.moved = moved; p.moveDone = moveDone; p.battled = battled; p.noBattle = noBattle; p.ditchOnly = ditchOnly; p.mustBattle = mustBattle;
    p.detached = detached; p.leaderJoined = leaderJoined; p.fires = fires; p.extraDice = extraDice; p.secondMoveDone = secondMoveDone;
    p.firstMove = firstMove; p.enteredMarshThisMove = enteredMarshThisMove; p.climbed = climbed;
    p.retreatFrom = retreatFrom; p.orderCard = orderCard; p.issue = issue; p.oneUnit = oneUnit; p.seat = seat; p.turnHex = turnHex; p.retreatTo = retreatTo; p.defect = defect; p.hidden = hidden;
    return p;
  }
  @Override public String toString() { return "#" + id + " " + (isLeader() ? name : side + " " + kind) + (hex == null ? "" : " @" + hex); }
}
