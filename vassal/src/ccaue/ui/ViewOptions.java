// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;

import ccue.ui.Pointer;
import java.util.*;
import java.util.function.BiConsumer;

/** Optional display aids. The host may persist them (VASSAL: File > Preferences > CCA Ultimate Edition). */
public final class ViewOptions {
  public enum Opt {
    QUICK_START(true),
    FIGURES(false),
    /** One counter for each unit, its strength as block icons, as in the v4 module (Mark, 24 Nov 2026). */
    V4_COUNTERS(false),
    /** Blocks: one block for each unit, its strength as a number on it (core PieceLook.faceNumber; from Medieval, Mark,
     *  29 Dec 2026: "your strength count on the single block is excellent"). */
    SINGLE_NUMBER(false),
    /** Blocks: one block for each unit, a small block up its side for each block of strength (core PieceLook.strengthIcons;
     *  Mark, 29 Dec 2026: "Block icons up the side of a single block should also be an option"). */
    SINGLE_ICONS(false),
    /** Labels: the strength on the one counter as a number on its face, not the row of block icons (core PieceLook.faceNumber,
     *  v0.137.0, standard "Strength on a single block"; Mark, 29 Dec 2026). */
    V4_NUMBER(false),
    /** Battle close-up: each attack zoomed in on, with figures and animation (Mark, 17 Nov 2026, as CCN UE). Off by default
     *  and never switched on by the Quick setup: by hand only (Mark, 16 Dec 2026: "these settings should only be enabled manually in a kind of expert mode"; core standard "Zoom and figures are switched on by hand"). */
    BATTLE_CLOSEUP(false),
    /** The films' combat balloons at the table instead of the close-up camera (Mark chose it, 25 Nov 2026: "Yes, as an
     *  option, off by default"): each attack grows a balloon out of the attacker showing the fight as figures. */
    COMBAT_BALLOONS(false),
    /** The close-up as a round vignette over the battlefield beside the battle, the map left as it is (Mark, 22 Nov 2026:
     *  "rather than zooming the map ... a vignette of the combat should appear in a circle over the battlefield - located
     *  in context on the map"; core v0.34.0 CloseUpCamera.Mode.VIGNETTE). Off: the map zooms in, as before. */
    CLOSEUP_VIGNETTE(true),
    /** The close-up as a duel panel beside the battle, attacker and defender each in their own half, large (Mark chose it,
     *  22 Nov 2026: "it will need to show figures at large scale ... ranged fire too - at ranges up to 5 hexes"; core
     *  v0.36.0 CloseUpCamera.Mode.DUEL). Off: the vignette or the map zoom, as set above. */
    CLOSEUP_DUEL(true),
    /** The close-up as two separate pictures, attacker and defender, each beside its own hex (at the window's edge when
     *  the hex is off screen), never over the dice or the combat on the map; the kind of combat and the dice with the
     *  attacker's (Mark, 22 Nov 2026, on the film: "the two pictures have to be separate"; core v0.39.0
     *  CloseUpCamera.Mode.PAIR). Off: the duel panel, the circle or the zoom, as set above. */
    CLOSEUP_PAIR(true),
    STRENGTH(true),
    ORDER_HINTS(true),
    /** Choices beside the unit (core ChoiceBubble, v0.140.0, from CCN): a reaction, battle back, flags to ignore, a bonus
     *  attack, taking ground or a Leader check puts its buttons in a bubble beside the unit; off by default, as CCN. */
    CHOICE_BUBBLE(false),
    /** Clicks move on to the next step (core PlayFlow.enemyClick, standard "Clicks move on to the next step"; CCN, Mark,
     *  26 Nov 2026): with every order given, a click on an ordered unit ends ordering and picks it up; in movement a click
     *  on an enemy ends movement and battles it, once the units still to move are shown. On by default. */
    CLICK_THROUGH(true),
    DICE_PREVIEW(true),
    COMBAT_WINDOW(true),
    /** Dice to the table by default (Mark, 19 Nov 2026: "the CCN style of combat … is a little smoother"; core standards). */
    DICE_ON_BOARD(true),
    RING_DICE(false),
    ARROWS(true),
    MOVE_ANIM(true),
    SOLO_SHOW_HANDS(false),
    /** Pass and play (core HandOver; Mark, 6 Dec 2026): two people, both sides, one computer. Off: solo as before. */
    PASS_AND_PLAY(false),
    SOLO_RANDOM_FIRST_STRIKE(false),
    /** Leader names on a cream plate above his piece, in game (core LeaderName; Mark, 30 Dec 2026, 19:24: "Leader name
     *  labels in game are off by default, with an option to have them on"; a new name, as the old LEADER_NAMES was on). */
    LEADER_NAME_PLATES(false),
    /** Leaders shown as their standard (core LeaderMark) in the multi-block view, in place of his own tall block (Mark,
     *  30 Dec 2026, 19:39: "The pennants are an optional leader display method through out"). */
    LEADER_STANDARD(false),
    /** Leaders on blocks the size of a unit's block (Mark, 29 Dec 2026: "leaders on full blocks is more immersive too",
     *  as CCN and Medieval); off: the smaller Leader blocks. */
    LEADER_BLOCKS(true),
    AUTO_LOG(true),
    PLACE_LABELS(true),
    /** The Victory Banners won along each army's own edge of the battlefield, a block for each unit or Leader won (core
     *  EdgeBanners, v0.134.0, standard "Victory Banners along the board's edge", from CCN); with its strength sub-option. */
    EDGE_BANNERS(false),
    /** A hover over an objective's marker on the battlefield names it and what it scores (core standard "Hover: Full, Summary
     *  or None, and objective hovers"). */
    HOVER_OBJ(true),
    EDGE_BANNER_STRENGTH(true),
    HEX_COORDS(false),
    TOOLTIPS(true),
    /** Hover over pieces, Summary: the unit's name and blocks only (core PieceLook.Hover, v0.130.0, from CCN). */
    HOVER_MINIMAL(true),   // no longer read (RETIRED): Unit details is Unit summary on hover + Shift (core v0.224.0)
    /** Unit summary on hover (core UnitDetails v0.224.0; Mark, 1 Jan 2027: "leave on/off for the simple summary (on by
     *  default), Shift for the full popup is always on"): the small label on a unit; Shift gives its full details whatever
     *  this says. A new saved key, so no older Unit details choice is read. */
    UNIT_SUMMARY_ON_HOVER(true),
    CARD_ZOOM(true),
    /** The "Click or drag to the In Play area, or drag it aside" note under a card landed on the battlefield (Mark, 20 Nov 2026). */
    CARD_HINT(true),
    /** A Done that would throw orders, a move or a battle away asks first (Mark, Issus Game 011, 20 Nov 2026). */
    ASK_BEFORE_WASTE(true),
    /** Reactions follow Memoir '44 (Mark, 31 Dec 2026: "just follow the memoir 44 pattern"; core v0.202.2): on, a player
     *  without First Strike is never asked whether to play one, and one holding it is always asked. Off (default): asked
     *  whenever one could be held, so the pause tells the attacker nothing. Also a tick on the reaction prompt. */
    ASK_ONLY_WITH_CARD(false),
    /** Click to Roll (Mark, 7 Dec 2026; core RollPreview v0.82.0): before an attack is sent, the dice and the symbols that
     *  hit are shown by the target, with Roll and Cancel. The player's own: nothing changes in the game. On at Hands on. */
    CLICK_TO_ROLL(false),
    /** Stop and No Battle signs on the hexes a picked unit may reach (core standards "Movement signs", 20 Nov 2026). */
    MOVE_SIGNS(true),
    SOUND(true),
    /** Sound at key moments only: the dice, the battle's hits, a unit and a Leader lost; no card, shuffle or move sounds
     *  (Quick setup's "Key moments", core v0.40.0; Mark, 22 Nov 2026). */
    SOUND_KEY_ONLY(false),
    ANIMATION(true),
    WHEEL_ZOOM(true),
    /** The battlefield tilted, as seen from the player's chair at the table, the pieces standing up (core v0.47.0 TiltView;
     *  Mark, 25 Nov 2026: "How about a 3d perspective ala. TTS?", from CCN UE 0.1.250). Alt/Option + wheel turns the camera. */
    TILT(false),
    /** Units dragged to where they move or whom they attack, the rules still checked (the Quick setup's "At the board
     *  game's pace", core v0.45.0; Mark, 24 Nov 2026: "drag and drop and commands etc, as long as rules are not broken"). */
    DRAG_MOVES(false),
    ACCESSIBLE_TEXT(HighContrast.on()),
    /** Manual (#32): Click-o-Matic, the order hints and the hover card while playing in Manual. */
    MANUAL_CLICKOMATIC(true),
    MANUAL_HINTS(true),
    MANUAL_HOVER(false),
    /** Flags that may be ignored but would cost blocks if taken are ignored by themselves (Mark, 16 Nov 2026). */
    /** Full auto: a movement or battle phase with nothing left to do ends by itself after the player's own step (Quick
     *  setup's Full auto, core v0.40.0; Mark, 22 Nov 2026). Battle back is never automatic. */
    AUTO_END_PHASE(false),
    /** The alpha's test reports: at each game's end, one report to the issue tracker (Mark, 16 Nov 2026, as CCN UE). */
    TEST_REPORTS(true),
    /** The other players' pointer flashes shown while a log is stepped through (Pointer.java; from CCN UE, Mark 17 Nov 2026). */
    LOG_POINTERS(false),   // live games' flashes: off unless chosen (Mark, 22 Nov 2026: "a means to not have pointers show in log files")
    LOG_POINTERS_EMAIL(true),   // email games' flashes: on (Mark, 22 Nov 2026: "on by default for PBEM logs")
    /** The Match tie-breaks used (Game set-up; core standards, "Game over and what next"), in the Match's order. */
    // Mark, 30 Dec 2026: total banners over both games, then blocks lost, are the accepted defaults; the others offered, off, under review
    // named MATCH_BY_ since 30 Dec 2026 (MATCH_TB_ before): Vassal saves every setting at its first save, so new defaults need a new name
    MATCH_BY_BLOCKS(ccue.results.MatchScore.Tie.BLOCKS.standard()),
    MATCH_BY_LUCK(ccue.results.MatchScore.Tie.LUCK.standard()),
    MATCH_BY_OBJECTIVES(ccue.results.MatchScore.Tie.OBJECTIVES.standard()),
    MATCH_BY_LEADERS(ccue.results.MatchScore.Tie.LEADERS.standard());
    public final boolean def;
    Opt(boolean d) { def = d; }
    /** The label in the UI language. */
    public String text() {   // a tie-break says that it is one: "Match tie-break 1. Blocks lost: fewer wins" (core)
      if (this == UNIT_SUMMARY_ON_HOVER) return I18n.t("ui.unitDetails.summary");
      return setupOnly(this) ? ccue.ui.GameOver.tieLabel(I18n::t, ccue.results.MatchScore.Tie.valueOf(name().substring("MATCH_BY_".length())), false) : I18n.t("ui.opt." + name());
    }
  }
  private static final EnumMap<Opt, Boolean> vals = new EnumMap<>(Opt.class);
  private static BiConsumer<Opt, Boolean> saver;
  private static final List<Runnable> listeners = new ArrayList<>();
  private ViewOptions() {}

  /** Is the option in effect now: the player's choice, unless light graphics has it off ({@link #heavyOff}). */
  public static boolean on(Opt o) { return !heavyOff(o) && !(o == Opt.TILT && !tiltView()) && raw(o); }
  /** The tilted board in every view but Labels (core v0.237.0 PieceSizes.tiltFor; Mark, 1 Jan 2027, 12:06: One block may
   *  tilt, "just not for labels"). The saved choice is kept for the other views. */
  public static boolean tiltView() { return ccue.ui.PieceSizes.tiltFor(Several.PIECES.mode()); }
  /** The player's own choice (saved, or the default), whatever light graphics says. */
  public static boolean raw(Opt o) { return vals.getOrDefault(o, o.def); }
  public static void set(Opt o, boolean v) { setQuiet(o, v); if (saver != null) saver.accept(o, v); }
  /** Set without saving (used when the host's own preference changes). */
  public static void setQuiet(Opt o, boolean v) { if (raw(o) == v && vals.containsKey(o)) return; vals.put(o, v); for (Runnable r : listeners) r.run(); }

  // ---- light graphics on slow computers (core v0.97.0 GraphicsPower; standard "Light graphics on slow computers")

  /** The heavy options (Mark, 17 Dec 2026: "can we disable some options, like the more intensive graphics on computers
   *  that don't have the horsepower"; "not just allow - actually turn off and grey out the option to switch it on"): off
   *  and greyed while this computer is judged too slow, or Preferences › Graphics is Light. The lighter way takes their
   *  place: blocks, the flat battlefield, dice in the tray, moves straight there. The player's saved choice is kept.
   *  Never in a film, which is drawn off the screen at its own pace. As CCN's (0.1.396), with the combat balloons, CCA's
   *  other way of showing a fight in figures. */
  public static final Set<Opt> HEAVY = EnumSet.of(Opt.TILT, Opt.FIGURES, Opt.BATTLE_CLOSEUP, Opt.COMBAT_BALLOONS, Opt.DICE_ON_BOARD, Opt.MOVE_ANIM, Opt.ANIMATION);
  /** Is this heavy option off for light graphics just now (greyed, with {@link #lightTip()} as its hover)? */
  public static boolean heavyOff(Opt o) { return HEAVY.contains(o) && ccue.ui.GraphicsPower.light() && !ccue.show.Clock.filming(); }
  /** The hover of an option greyed for light graphics. */
  public static String lightTip() { return I18n.t(ccue.ui.GraphicsPower.mode() == ccue.ui.GraphicsPower.Mode.LIGHT ? "ui.light.tipSet" : "ui.light.tipSlow"); }
  /** Tell the listeners (menus, the battlefield) that light graphics came or went. */
  public static void lightChanged() { for (Runnable r : new ArrayList<>(listeners)) r.run(); }

  // ---- sub-options under their parent; contradictory ticks as one choice (core standard of 14 Dec 2026, "Sub-options
  // marked under their parent; no contradictory ticks"; Mark: "make it core"). No preference key changes.

  /** Sub-options and the option they hang under: shown under it with the └ mark, greyed while it is off. Where the dice
   *  go and their rings need the dice shown at all (the combat window). */
  public static final Map<Opt, Opt> PARENT = new EnumMap<>(Opt.class);
  static { PARENT.put(Opt.DICE_ON_BOARD, Opt.COMBAT_WINDOW); PARENT.put(Opt.RING_DICE, Opt.COMBAT_WINDOW); PARENT.put(Opt.EDGE_BANNER_STRENGTH, Opt.EDGE_BANNERS); }
  /** Ticks that contradicted each other, now one choice of several each (their options keep their own saved keys):
   *  how the units are drawn (blocks / figures / v4 counters: figures overrode the v4 counters' tick), how each fight is shown (on the battlefield / a close-up / a balloon: the balloons were "instead of the close-up"),
   *  the close-up's style (two pictures / duel panel / circle / map zoom: three ticks that overrode each other), and
   *  sound (on / key moments only / off). */
  public enum Several {
    PIECES("ui.piecesShown", new Opt[] { Opt.FIGURES, Opt.V4_COUNTERS, Opt.SINGLE_NUMBER, Opt.SINGLE_ICONS }, "BLOCKS", "FIGURES", "BLOCK_NUMBER", "BLOCK_ICONS", "LABELS"),
    FIGHTS("ui.fights", new Opt[] { Opt.BATTLE_CLOSEUP, Opt.COMBAT_BALLOONS }, "MAP", "CLOSEUP", "BALLOONS"),
    CLOSEUP_STYLE("ui.closeUpStyle", new Opt[] { Opt.CLOSEUP_PAIR, Opt.CLOSEUP_DUEL, Opt.CLOSEUP_VIGNETTE }, "PAIR", "DUEL", "VIGNETTE", "ZOOM"),
    SOUND_MODE("ui.sound", new Opt[] { Opt.SOUND, Opt.SOUND_KEY_ONLY }, "ON", "KEY", "OFF");
    public final String label; public final Opt[] members; public final String[] modes;
    Several(String label, Opt[] members, String... modes) { this.label = label; this.members = members; this.modes = modes; }
    /** The label of one of its choices in the UI language. */
    public String text(String mode) {
      return I18n.t(label + "." + mode);
    }
    /** The choice in effect now (light graphics may have a heavy one off). */
    public String mode() { return mode(true); }
    /** The player's own choice. */
    public String chosen() { return mode(false); }
    private String mode(boolean now) {
      java.util.function.Predicate<Opt> v = now ? ViewOptions::on : ViewOptions::raw;
      switch (this) {
        case PIECES: return v.test(Opt.FIGURES) ? "FIGURES" : v.test(Opt.V4_COUNTERS) ? "LABELS" : v.test(Opt.SINGLE_NUMBER) ? "BLOCK_NUMBER" : v.test(Opt.SINGLE_ICONS) ? "BLOCK_ICONS" : "BLOCKS";
        case FIGHTS: return v.test(Opt.COMBAT_BALLOONS) ? "BALLOONS" : v.test(Opt.BATTLE_CLOSEUP) ? "CLOSEUP" : "MAP";
        case CLOSEUP_STYLE: return v.test(Opt.CLOSEUP_PAIR) ? "PAIR" : v.test(Opt.CLOSEUP_DUEL) ? "DUEL" : v.test(Opt.CLOSEUP_VIGNETTE) ? "VIGNETTE" : "ZOOM";
        default: return !v.test(Opt.SOUND) ? "OFF" : v.test(Opt.SOUND_KEY_ONLY) ? "KEY" : "ON";
      }
    }
    /** Choose: sets its options (saved when {@code save}). */
    public void choose(String m, boolean save) {
      java.util.function.BiConsumer<Opt, Boolean> put = save ? ViewOptions::set : ViewOptions::setQuiet;
      switch (this) {
        case PIECES: put.accept(Opt.FIGURES, "FIGURES".equals(m)); put.accept(Opt.V4_COUNTERS, "LABELS".equals(m)); put.accept(Opt.SINGLE_NUMBER, "BLOCK_NUMBER".equals(m)); put.accept(Opt.SINGLE_ICONS, "BLOCK_ICONS".equals(m)); break;
        case FIGHTS: put.accept(Opt.BATTLE_CLOSEUP, "CLOSEUP".equals(m)); put.accept(Opt.COMBAT_BALLOONS, "BALLOONS".equals(m)); break;
        case CLOSEUP_STYLE: put.accept(Opt.CLOSEUP_PAIR, "PAIR".equals(m)); put.accept(Opt.CLOSEUP_DUEL, "DUEL".equals(m)); put.accept(Opt.CLOSEUP_VIGNETTE, "VIGNETTE".equals(m)); break;
        default: put.accept(Opt.SOUND, !"OFF".equals(m)); put.accept(Opt.SOUND_KEY_ONLY, "KEY".equals(m)); break;
      }
    }
    /** Is this choice off for light graphics just now (greyed)? */
    public boolean heavyOff(String m) {
      if (this == PIECES) return "FIGURES".equals(m) && ViewOptions.heavyOff(Opt.FIGURES);
      if (this == FIGHTS) return "CLOSEUP".equals(m) ? ViewOptions.heavyOff(Opt.BATTLE_CLOSEUP) : "BALLOONS".equals(m) && ViewOptions.heavyOff(Opt.COMBAT_BALLOONS);
      return false;
    }
    /** Its parent's choice that it hangs under, or null (the close-up's style: only with the close-up chosen). */
    public boolean sub() { return this == CLOSEUP_STYLE; }
    /** May it be changed now: its parent is on (the close-up's style: the close-up is how fights are shown). */
    public boolean parentOn() { return this != CLOSEUP_STYLE || "CLOSEUP".equals(FIGHTS.mode()); }
    /** Is o the member it is listed at (the first of them in the options' order)? */
    public boolean listedAt(Opt o) { Opt f = null; for (Opt m : members) if (f == null || m.ordinal() < f.ordinal()) f = m; return f == o; }
    /** The choice of several that holds this option, or null. */
    public static Several of(Opt o) { for (Several s : values()) for (Opt m : s.members) if (m == o) return s; return null; }
  }
  /** Is this sub-option's parent on (so it may be changed)? True for an option with no parent. */
  public static boolean parentOn(Opt o) { Opt p = PARENT.get(o); return p == null || on(p); }
  public static void setSaver(BiConsumer<Opt, Boolean> s) { saver = s; }
  /** Hover delay before the enlarged piece and details appear (ms); the host may set it (VASSAL: its stack-viewer delay setting). */
  private static int hoverDelay = 450;
  public static int hoverDelay() { return hoverDelay; }
  public static void setHoverDelay(int ms) { hoverDelay = Math.max(0, Math.min(5000, ms)); }
  /** Double-click on a piece: NONE (no effect), ALWAYS (skip to the next phase) or UNDOABLE (skip only when the skip can
   *  be undone, i.e. nothing hidden is revealed: no dice, no cards drawn). */
  public static final String[] DOUBLE_CLICK_MODES = { "NONE", "ALWAYS", "UNDOABLE" };
  private static String doubleClick = "UNDOABLE";
  private static java.util.function.Consumer<String> dcSaver;
  public static String doubleClick() { return doubleClick; }
  public static void setDoubleClick(String m, boolean save) { doubleClick = m; if (save && dcSaver != null) dcSaver.accept(m); }
  public static void setDoubleClickSaver(java.util.function.Consumer<String> s) { dcSaver = s; }
  public static void addListener(Runnable r) { listeners.add(r); }
  /** Game set-up settings: in Preferences and the windows that use them, not in the in-game Display menu. */
  public static boolean setupOnly(Opt o) { return o.name().startsWith("MATCH_BY_"); }
  /** Options offered as a choice of two, not a tick (standards, "The same option, the same words"): the option, its
   *  label key, and the keys of its on and off choices. */
  public static final Object[][] CHOICES = {
    { Opt.DICE_ON_BOARD, "ui.diceAnim", "ui.diceAnim.TABLE", "ui.diceAnim.TRAY" },
    { Opt.PLACE_LABELS, "ui.placeNames", "ui.placeNames.SHOW", "ui.placeNames.HIDE" },
    { Opt.V4_NUMBER, "ui.singleStrength", "ui.singleStrength.NUMBER", "ui.singleStrength.ICONS" },
  };
  /** The choice row for an option, or null when it is a tick. */
  public static Object[] choice(Opt o) { for (Object[] c : CHOICES) if (c[0] == o) return c; return null; }
  static { listeners.add(() -> ccaue.engine.Text.showCoords = on(Opt.HEX_COORDS)); listeners.add(() -> ccue.ui.UnitDetails.setSummary(on(Opt.UNIT_SUMMARY_ON_HOVER))); }
  /** Options no longer offered or read: the two ticks behind the old three-way Unit details choice (core v0.223.0). Their
   *  saved values stay in the settings file for older copies of the module; nothing here reads them. */
  public static final java.util.Set<Opt> RETIRED = java.util.Collections.unmodifiableSet(java.util.EnumSet.of(Opt.TOOLTIPS, Opt.HOVER_MINIMAL));
  /** Where the hand goes (a display choice, kept on this computer): AUTO (Epic: a band across the top; otherwise the
   *  column down the left), BAND or COLUMN. A hand window is opened from the same menu. */
  /** The size of the dice thrown onto the battlefield (Mark, 24 Nov 2026: the live game's dice larger too, like the film's,
   *  with a Display option): STANDARD as before, LARGE (the default) and LARGEST (the film's). */
  public static final String[] DICE_SIZES = { "STANDARD", "LARGE", "LARGEST" };
  private static String diceSize;
  public static String diceSize() { if (diceSize == null) try { diceSize = java.util.prefs.Preferences.userRoot().node("ccaue/dice").get("size", "STANDARD"); } catch (RuntimeException e) { diceSize = "STANDARD"; } return diceSize; }
  public static double diceScale() { switch (diceSize()) { case "STANDARD": return 1; case "LARGEST": return 1.7; default: return 1.35; } }
  public static void setDiceSize(String m) { diceSize = m; try { java.util.prefs.Preferences.userRoot().node("ccaue/dice").put("size", m); } catch (RuntimeException e) { } for (Runnable r : listeners) r.run(); }
  public static final String[] HAND_LAYOUTS = { "AUTO", "BAND", "COLUMN", "ROW" };
  public static String handLayout() { try { return java.util.prefs.Preferences.userRoot().node("ccaue/hand").get("layout", "AUTO"); } catch (RuntimeException e) { return "AUTO"; } }
  public static void setHandLayout(String m) { try { java.util.prefs.Preferences.userRoot().node("ccaue/hand").put("layout", m); } catch (RuntimeException e) { } }

  /** Accessibility defaults follow the operating system's high-contrast setting. */
  static final class HighContrast {
    static boolean on() {
      try { return Boolean.TRUE.equals(java.awt.Toolkit.getDefaultToolkit().getDesktopProperty("win.highContrast.on")); } catch (Throwable t) { return false; }
    }
  }
  /** Manual's correction mode (this session only): a click selects only; no hints, hover card or Click-o-Matic. */
  public static boolean correction;
}
