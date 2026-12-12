// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.engine;
import ccue.engine.Side;

import java.util.*;

/** Core enums and unit data, from the Commands & Colors: Ancients rule book (5th edition, 2018), sections 8 to 13. */
public final class Types {
  private Types() {}

  /** Unit weight class: the colour of the unit's symbol (green circle, blue triangle, red square). */
  public enum Weight { LIGHT, MEDIUM, HEAVY }

  /** Battle die faces: one of each (rule book section 1, Battle Dice). */
  public enum Face {
    LIGHT, MEDIUM, HEAVY, LEADER, FLAG, SWORD;
    public static final Face[] DIE = { LIGHT, MEDIUM, HEAVY, LEADER, FLAG, SWORD };
    public static Face of(Weight w) { return w == Weight.LIGHT ? LIGHT : w == Weight.MEDIUM ? MEDIUM : HEAVY; }
    public Weight weight() { return this == LIGHT ? Weight.LIGHT : this == MEDIUM ? Weight.MEDIUM : this == HEAVY ? Weight.HEAVY : null; }
  }

  /**
   * A unit type. Values from the rule book: blocks (section 1), movement (8), Close Combat dice (11), Battle Back dice
   * (11), ranged range (10), retreat hexes per flag (12), Evade eligibility (13), bonus Close Combat (13).
   */
  public enum Kind {
    //                          name                      foot   weight        blk mv mvB  cc  bb  rng retreat
    LI("Light Infantry",          true,  Weight.LIGHT,  4, 2, 2,   2,  2,  2,  2),
    LB("Light Bow Infantry",      true,  Weight.LIGHT,  4, 2, 2,   2,  2,  3,  2),
    LS("Light Sling Infantry",    true,  Weight.LIGHT,  4, 2, 2,   2,  2,  3,  2),
    AX("Auxilia",                 true,  Weight.LIGHT,  4, 2, 1,   3,  3,  2,  1),
    WR("Warrior Infantry",        true,  Weight.MEDIUM, 4, 1, 2,   3,  3,  0,  2),
    MI("Medium Infantry",         true,  Weight.MEDIUM, 4, 1, 1,   4,  4,  0,  1),
    HI("Heavy Infantry",          true,  Weight.HEAVY,  4, 1, 1,   5,  5,  0,  1),
    WM("Heavy War Machine",       true,  Weight.HEAVY,  2, 1, 0,   2,  2,  6,  1),
    LWM("Light War Machine",      true,  Weight.LIGHT,  2, 2, 0,   2,  2,  5,  1),   // Exp 1 and 2 sheets, the Units sheet: move 1 or 2 (no battle after moving), range 5 (Mark, 18 Nov 2026)
    LC("Light Cavalry",           false, Weight.LIGHT,  3, 4, 4,   2,  2,  2,  4),
    LBC("Light Bow Cavalry",      false, Weight.LIGHT,  3, 4, 4,   2,  2,  3,  4),
    LCH("Light Barbarian Chariot",false, Weight.LIGHT,  3, 3, 3,   2,  2,  0,  3),
    // Light Chariot (Exp 1/2 reference sheets): fires 3 hexes with 2 dice even after moving; ignores 1 sword; 2 blocks as in v4
    LTC("Light Chariot",          false, Weight.LIGHT,  2, 3, 3,   2,  2,  3,  3),
    MC("Medium Cavalry",          false, Weight.MEDIUM, 3, 3, 3,   3,  3,  0,  3),
    CM("Camel",                   false, Weight.MEDIUM, 3, 3, 3,   3,  2,  0,  3),
    CCM("Cataphracted Camel",     false, Weight.MEDIUM, 3, 3, 3,   3,  2,  0,  3),
    HC("Heavy Cavalry",           false, Weight.HEAVY,  3, 2, 2,   4,  4,  0,  2),
    HCC("Heavy Cataphracted Cavalry", false, Weight.HEAVY, 3, 2, 2, 4, 4, 0,  2),
    HCH("Heavy Chariot",          false, Weight.HEAVY,  2, 2, 2,   4,  3,  0,  2),
    EL("Elephant",                false, Weight.HEAVY,  2, 2, 2,   0,  0,  0,  1);

    public final String name; public final boolean foot; public final Weight weight;
    public final int blocks, move, moveBattle, cc, battleBack, range, retreat;
    Kind(String n, boolean foot, Weight w, int blocks, int move, int moveBattle, int cc, int bb, int range, int retreat) {
      name = n; this.foot = foot; this.weight = w; this.blocks = blocks; this.move = move; this.moveBattle = moveBattle;
      this.cc = cc; battleBack = bb; this.range = range; this.retreat = retreat;
    }
    public boolean mounted() { return !foot; }
    /** Light infantry, light sling and light bow infantry (green circle, no white border). */
    public boolean lightFoot() { return this == LI || this == LB || this == LS; }
    /** Light foot for orders and movement through friends: also auxilia. */
    public boolean lightFootOrAux() { return lightFoot() || this == AX; }
    public boolean warMachine() { return this == WM || this == LWM; }
    public boolean cavalry() { return this == LC || this == LBC || this == MC || this == HC || this == HCC; }
    public boolean chariot() { return this == LCH || this == LTC || this == HCH; }
    public boolean camel() { return this == CM || this == CCM; }
    public boolean elephant() { return this == EL; }
    /** Cavalry and chariots: the units horses carry (affected by camels and elephants). */
    public boolean horse() { return cavalry() || chariot(); }
    /** Full strength: +1 Close Combat die and may ignore one flag (warriors, light barbarian chariots). */
    public boolean fullStrengthBonus() { return this == WR || this == LCH; }
    /** Missile weapons (rule book 10): most green units, war machines. Light barbarian chariots never. */
    public boolean missile() { return range > 0; }
    /** Hits on swords in Close Combat (not light units without a white border, not war machines). */
    public boolean swordHits() { return !(this == LI || this == LB || this == LS || this == LC || this == LBC || this == LTC || warMachine()); }
    /** Sword hits this unit ignores in Close Combat (chariots, cataphracts 1; elephants all). */
    public int ignoresSwords() { return this == EL ? 99 : (this == HCH || this == LCH || this == LTC || this == HCC || this == CCM) ? 1 : 0; }
    /** Bonus Close Combat after a Momentum Advance without a leader: warriors and all mounted units. */
    public boolean bonusWithoutLeader() { return this == WR || mounted(); }
    /** Units that may move onto a forest hex and battle, and bonus Close Combat after advancing into one. */
    public boolean forestFighter() { return this == LI || this == LB || this == LS || this == AX || this == WR; }
  }

  /** Battle dice an elephant rolls against this target in Close Combat (it mirrors the target, with exceptions). */
  public static int elephantDice(Kind target) {
    if (target == Kind.EL || target == Kind.WR || target == Kind.HCH || target.camel()) return 3;
    return target.cc;
  }
}
