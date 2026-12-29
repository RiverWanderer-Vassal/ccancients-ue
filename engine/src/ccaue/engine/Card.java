// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.engine;

import ccaue.engine.Board.Flank;

/** The 60 Command cards (rule book section 18), and the 100-card Epic Ancients II deck (epic counts; five cards are Epic
 *  only). Section orders are {left, center, right}. */
public enum Card {
  //                                           n  epic  L  C  R
  ORDER_1_LEFT("Order One Unit Left", 0, 2, 1, 0, 0, Group.SECTION),
  ORDER_1_CENTER("Order One Unit Center", 0, 2, 0, 1, 0, Group.SECTION),
  ORDER_1_RIGHT("Order One Unit Right", 0, 2, 0, 0, 1, Group.SECTION),
  ORDER_2_LEFT("Order Two Units Left", 3, 5, 2, 0, 0, Group.SECTION),
  ORDER_2_CENTER("Order Two Units Center", 4, 7, 0, 2, 0, Group.SECTION),
  ORDER_2_RIGHT("Order Two Units Right", 3, 5, 0, 0, 2, Group.SECTION),
  ORDER_3_LEFT("Order Three Units Left", 3, 4, 3, 0, 0, Group.SECTION),
  ORDER_3_CENTER("Order Three Units Center", 4, 6, 0, 3, 0, Group.SECTION),
  ORDER_3_RIGHT("Order Three Units Right", 3, 4, 0, 0, 3, Group.SECTION),
  ORDER_4_LEFT("Order Four Units Left", 1, 2, 4, 0, 0, Group.SECTION),
  ORDER_4_CENTER("Order Four Units Center", 1, 3, 0, 4, 0, Group.SECTION),
  ORDER_4_RIGHT("Order Four Units Right", 1, 2, 0, 0, 4, Group.SECTION),
  COORDINATED_ATTACK("Coordinated Attack", 2, 2, 1, 1, 1, Group.SECTION),
  COORDINATED_ADVANCE("Coordinated Advance", 0, 2, 2, 2, 2, Group.SECTION),
  OUT_FLANKED("Out Flanked", 2, 2, 2, 0, 2, Group.SECTION),
  // Troop cards: orders equal to Command (Epic: also as a Field Command, 3 or fewer in one section)
  ORDER_LIGHT("Order Light Troops", 4, 4, Group.TROOP),
  ORDER_MEDIUM("Order Medium Troops", 3, 3, Group.TROOP),
  ORDER_HEAVY("Order Heavy Troops", 2, 2, Group.TROOP),
  ORDER_MOUNTED("Order Mounted Troops", 1, 2, Group.TROOP),
  // Leadership cards: a leader's hex plus 3 (Any Section) or 4 (Inspired) adjacent linked hexes
  LEADERSHIP_ANY("Leadership Any Section", 3, 5, Group.LEADERSHIP),
  INSPIRED_LEFT("Inspired Left Leadership", 1, 1, Group.LEADERSHIP),
  INSPIRED_CENTER("Inspired Center Leadership", 1, 1, Group.LEADERSHIP),
  INSPIRED_RIGHT("Inspired Right Leadership", 1, 1, Group.LEADERSHIP),
  // Tactic cards
  CLASH_OF_SHIELDS("Clash of Shields", 1, 2, Group.TACTIC),
  DOUBLE_TIME("Double Time", 2, 4, Group.TACTIC),
  FIRST_STRIKE("First Strike", 1, 2, Group.TACTIC),
  COUNTER_ATTACK("Counter Attack", 2, 3, Group.TACTIC),
  DARKEN_THE_SKY("Darken the Sky", 1, 2, Group.TACTIC),
  I_AM_SPARTACUS("I Am Spartacus", 1, 2, Group.TACTIC),
  LINE_COMMAND("Line Command", 4, 6, Group.TACTIC),
  MOVE_FIRE_MOVE("Move-Fire-Move", 2, 3, Group.TACTIC),
  MOUNTED_CHARGE("Mounted Charge", 2, 4, Group.TACTIC),
  RALLY("Rally", 1, 1, Group.TACTIC),
  PART_RANKS("Part Ranks and Pass Through", 0, 1, Group.TACTIC),
  RETIRE_REFORM("Retire and Reform", 0, 1, Group.TACTIC),
  // Hidden hands (cc-ue-core docs/fair-play.md rule 13; as CCN UE and Neptune UE): a card the fair play service dealt
  // locked to its seat, as every computer's game holds it until it is played or revealed. Never in a deck (counts 0);
  // HiddenHands binds each to a dealt card. 60: as many as the deck (hidden hands are never used in Epic).
  H01("Hidden card", 0, 0, Group.HIDDEN), H02("Hidden card", 0, 0, Group.HIDDEN), H03("Hidden card", 0, 0, Group.HIDDEN), H04("Hidden card", 0, 0, Group.HIDDEN), H05("Hidden card", 0, 0, Group.HIDDEN), H06("Hidden card", 0, 0, Group.HIDDEN), H07("Hidden card", 0, 0, Group.HIDDEN), H08("Hidden card", 0, 0, Group.HIDDEN), H09("Hidden card", 0, 0, Group.HIDDEN), H10("Hidden card", 0, 0, Group.HIDDEN), H11("Hidden card", 0, 0, Group.HIDDEN), H12("Hidden card", 0, 0, Group.HIDDEN), H13("Hidden card", 0, 0, Group.HIDDEN), H14("Hidden card", 0, 0, Group.HIDDEN), H15("Hidden card", 0, 0, Group.HIDDEN), H16("Hidden card", 0, 0, Group.HIDDEN), H17("Hidden card", 0, 0, Group.HIDDEN), H18("Hidden card", 0, 0, Group.HIDDEN), H19("Hidden card", 0, 0, Group.HIDDEN), H20("Hidden card", 0, 0, Group.HIDDEN), H21("Hidden card", 0, 0, Group.HIDDEN), H22("Hidden card", 0, 0, Group.HIDDEN), H23("Hidden card", 0, 0, Group.HIDDEN), H24("Hidden card", 0, 0, Group.HIDDEN), H25("Hidden card", 0, 0, Group.HIDDEN), H26("Hidden card", 0, 0, Group.HIDDEN), H27("Hidden card", 0, 0, Group.HIDDEN), H28("Hidden card", 0, 0, Group.HIDDEN), H29("Hidden card", 0, 0, Group.HIDDEN), H30("Hidden card", 0, 0, Group.HIDDEN), H31("Hidden card", 0, 0, Group.HIDDEN), H32("Hidden card", 0, 0, Group.HIDDEN), H33("Hidden card", 0, 0, Group.HIDDEN), H34("Hidden card", 0, 0, Group.HIDDEN), H35("Hidden card", 0, 0, Group.HIDDEN), H36("Hidden card", 0, 0, Group.HIDDEN), H37("Hidden card", 0, 0, Group.HIDDEN), H38("Hidden card", 0, 0, Group.HIDDEN), H39("Hidden card", 0, 0, Group.HIDDEN), H40("Hidden card", 0, 0, Group.HIDDEN), H41("Hidden card", 0, 0, Group.HIDDEN), H42("Hidden card", 0, 0, Group.HIDDEN), H43("Hidden card", 0, 0, Group.HIDDEN), H44("Hidden card", 0, 0, Group.HIDDEN), H45("Hidden card", 0, 0, Group.HIDDEN), H46("Hidden card", 0, 0, Group.HIDDEN), H47("Hidden card", 0, 0, Group.HIDDEN), H48("Hidden card", 0, 0, Group.HIDDEN), H49("Hidden card", 0, 0, Group.HIDDEN), H50("Hidden card", 0, 0, Group.HIDDEN), H51("Hidden card", 0, 0, Group.HIDDEN), H52("Hidden card", 0, 0, Group.HIDDEN), H53("Hidden card", 0, 0, Group.HIDDEN), H54("Hidden card", 0, 0, Group.HIDDEN), H55("Hidden card", 0, 0, Group.HIDDEN), H56("Hidden card", 0, 0, Group.HIDDEN), H57("Hidden card", 0, 0, Group.HIDDEN), H58("Hidden card", 0, 0, Group.HIDDEN), H59("Hidden card", 0, 0, Group.HIDDEN), H60("Hidden card", 0, 0, Group.HIDDEN);

  public enum Group { SECTION, TROOP, LEADERSHIP, TACTIC, HIDDEN }
  /** A hidden card's stand-in (hidden hands): its identity is known only to its owner's computer. */
  public boolean isHidden() { return group == Group.HIDDEN; }

  /** Copies in the standard deck (60) and in the Epic Ancients II deck (100). */
  public final String title; public final int count, epicCount; public final Group group;
  private final int left, center, right;
  Card(String t, int n, int e, int l, int c, int r, Group g) { title = t; count = n; epicCount = e; left = l; center = c; right = r; group = g; }
  Card(String t, int n, int e, Group g) { this(t, n, e, 0, 0, 0, g); }

  public boolean section() { return group == Group.SECTION; }
  public int orders(Flank f) { return f == Flank.LEFT ? left : f == Flank.CENTER ? center : right; }
  /** Helmet symbol: attached leaders may be ordered to detach (section cards, Order Mounted Troops, I Am Spartacus). */
  public boolean allowsDetach() { return section() || this == ORDER_MOUNTED || this == I_AM_SPARTACUS; }
  /** Inspired Leadership: the section its leader and units must be in (null: Leadership Any Section). */
  public Flank inspiredFlank() { return this == INSPIRED_LEFT ? Flank.LEFT : this == INSPIRED_CENTER ? Flank.CENTER : this == INSPIRED_RIGHT ? Flank.RIGHT : null; }
  /** Linked hexes a Leadership card orders besides the leader's own hex. */
  public int linkedHexes() { return this == LEADERSHIP_ANY ? 3 : 4; }

  /** The mirror card used by Counter Attack: left and right swap. */
  public Card mirrored() {
    switch (this) {
      case ORDER_1_LEFT: return ORDER_1_RIGHT; case ORDER_1_RIGHT: return ORDER_1_LEFT;
      case ORDER_2_LEFT: return ORDER_2_RIGHT; case ORDER_2_RIGHT: return ORDER_2_LEFT;
      case ORDER_3_LEFT: return ORDER_3_RIGHT; case ORDER_3_RIGHT: return ORDER_3_LEFT;
      case ORDER_4_LEFT: return ORDER_4_RIGHT; case ORDER_4_RIGHT: return ORDER_4_LEFT;
      case INSPIRED_LEFT: return INSPIRED_RIGHT; case INSPIRED_RIGHT: return INSPIRED_LEFT;
      default: return this;
    }
  }
  /** Epic Ancients II: how a card may be played — FIELD (issued to Field Generals), ARMY, or both (troop cards,
   *  Counter Attack); First Strike is a reaction card. */
  public boolean epicField() { return this != I_AM_SPARTACUS && this != RALLY && this != FIRST_STRIKE; }
  public boolean epicArmy() { return group == Group.TROOP || this == I_AM_SPARTACUS || this == RALLY || this == COUNTER_ATTACK; }
  /** The section a section card names (null for cards that name none or several). */
  public Flank namedFlank() {
    if (!section() || this == COORDINATED_ATTACK || this == COORDINATED_ADVANCE || this == OUT_FLANKED) return null;
    return left > 0 ? Flank.LEFT : center > 0 ? Flank.CENTER : Flank.RIGHT;
  }
  public boolean orderOne() { return this == ORDER_1_LEFT || this == ORDER_1_CENTER || this == ORDER_1_RIGHT; }
  @Override public String toString() { return title; }
}
