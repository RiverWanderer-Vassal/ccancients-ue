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
    LEADER_NAMES(true),
    AUTO_LOG(true),
    PLACE_LABELS(true),
    HEX_COORDS(false),
    TOOLTIPS(true),
    CARD_ZOOM(true),
    /** The "Click or drag to the In Play area, or drag it aside" note under a card landed on the battlefield (Mark, 20 Nov 2026). */
    CARD_HINT(true),
    /** A Done that would throw orders, a move or a battle away asks first (Mark, Issus Game 011, 20 Nov 2026). */
    ASK_BEFORE_WASTE(true),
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
    MATCH_TB_LUCK(true),
    MATCH_TB_LEADERS(true),
    MATCH_TB_BLOCKS(true);
    public final boolean def;
    Opt(boolean d) { def = d; }
    /** The label in the UI language. */
    public String text() { return I18n.t("ui.opt." + name()); }
  }
  private static final EnumMap<Opt, Boolean> vals = new EnumMap<>(Opt.class);
  private static BiConsumer<Opt, Boolean> saver;
  private static final List<Runnable> listeners = new ArrayList<>();
  private ViewOptions() {}

  public static boolean on(Opt o) { return vals.getOrDefault(o, o.def); }
  public static void set(Opt o, boolean v) { setQuiet(o, v); if (saver != null) saver.accept(o, v); }
  /** Set without saving (used when the host's own preference changes). */
  public static void setQuiet(Opt o, boolean v) { if (on(o) == v && vals.containsKey(o)) return; vals.put(o, v); for (Runnable r : listeners) r.run(); }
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
  public static boolean setupOnly(Opt o) { return o.name().startsWith("MATCH_TB_"); }
  /** Options offered as a choice of two, not a tick (standards, "The same option, the same words"): the option, its
   *  label key, and the keys of its on and off choices. */
  public static final Object[][] CHOICES = {
    { Opt.DICE_ON_BOARD, "ui.diceAnim", "ui.diceAnim.TABLE", "ui.diceAnim.TRAY" },
    { Opt.PLACE_LABELS, "ui.placeNames", "ui.placeNames.SHOW", "ui.placeNames.HIDE" },
  };
  /** The choice row for an option, or null when it is a tick. */
  public static Object[] choice(Opt o) { for (Object[] c : CHOICES) if (c[0] == o) return c; return null; }
  static { listeners.add(() -> ccaue.engine.Text.showCoords = on(Opt.HEX_COORDS)); }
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
