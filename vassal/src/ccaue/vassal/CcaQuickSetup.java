// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.vassal;

import ccaue.ui.ViewOptions;
import ccaue.ui.ViewOptions.Opt;
import ccue.setup.Profile;
import ccue.setup.QuickSetupGame;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * CCA's answers to core's Quick setup (core v0.40.0, docs/quick-setup.md; Mark, 22 Nov 2026): each level turned into this
 * module's own preferences, and its preferences read back into levels. Module preferences only: never VASSAL's global
 * settings, the log pointer flashes, the logs folder or the match tie-breaks (core's rules for the setup).
 */
final class CcaQuickSetup implements QuickSetupGame {
  final Supplier<Profile> stored;
  final Supplier<String> startChoice; final Consumer<String> setStartChoice;
  final boolean guest, computer;

  CcaQuickSetup(Supplier<Profile> stored, Supplier<String> startChoice, Consumer<String> setStartChoice, boolean guest, boolean computer) {
    this.stored = stored; this.startChoice = startChoice; this.setStartChoice = setStartChoice; this.guest = guest; this.computer = computer;
  }

  static boolean on(Opt o) { return ViewOptions.raw(o); }   // the player's own choices, whatever light graphics has off

  @Override public Profile current() {
    Profile p = stored.get().copy();   // Experience and the sharing answers have no setting of their own beyond these
    String dc = ViewOptions.doubleClick();
    p.automation = "NONE".equals(dc) ? Profile.Automation.HANDS_ON
        : "ALWAYS".equals(dc) ? Profile.Automation.FULL   // core v0.101.0: Assisted is gone, double-click always reads as Full auto
        : Profile.Automation.STANDARD;
    p.help = !on(Opt.ORDER_HINTS) && !on(Opt.TOOLTIPS) ? Profile.BoardHelp.CLEAN : !on(Opt.ARROWS) ? Profile.BoardHelp.LIGHT : Profile.BoardHelp.FULL;
    // the battle close-up plays no part: switched on by hand only (Mark, 16 Dec 2026)
    p.show = on(Opt.DICE_ON_BOARD) && on(Opt.MOVE_ANIM) ? (on(Opt.RING_DICE) ? Profile.Show.CINEMATIC : Profile.Show.STANDARD)
        : Profile.Show.BRISK;   // core v0.101.0: None is gone, Brisk is the light one
    p.sound = !on(Opt.SOUND) ? Profile.Sound.OFF : on(Opt.SOUND_KEY_ONLY) ? Profile.Sound.KEY_MOMENTS : Profile.Sound.ON;
    p.units = on(Opt.FIGURES) ? Profile.Units.FIGURES : on(Opt.V4_COUNTERS) ? Profile.Units.LABELS : Profile.Units.BLOCKS;
    String[] c = (startChoice.get() == null ? "" : startChoice.get()).split("\\|", -1);
    String mode = c[0], where = c.length > 3 ? c[3] : "";
    p.opponent = "COMPUTER".equals(mode) ? Profile.Opponent.COMPUTER : "SOLO".equals(mode) ? Profile.Opponent.SOLO
        : "EMAIL".equals(where) ? Profile.Opponent.EMAIL : Profile.Opponent.ONLINE;
    // the solo system (5th field: OPEN, CDG or PO3, as the scenario chooser's Solo system; core v0.42.0)
    String solo = c.length > 4 ? c[4] : "";
    p.soloMode = "CDG".equals(solo) ? Profile.SoloMode.CDG : "PO3".equals(solo) ? Profile.SoloMode.POWER_OF_THREE : Profile.SoloMode.NORMAL;
    p.testReports = on(Opt.TEST_REPORTS);
    // where the player usually plays (core v0.49.0): the screens' look until it has been answered
    Object raw = VASSAL.build.GameModule.getGameModule() == null ? null : VASSAL.build.GameModule.getGameModule().getPrefs().getValue("ccaue.QUICK_SETUP");
    if (raw == null || !String.valueOf(raw).contains("screen=")) p.screen = ccue.ui.ScreenLayouts.looksLikeLaptop() ? Profile.Screen.LAPTOP : Profile.Screen.DESKTOP;
    // play style (core v0.45.0): at the board game's pace only while play is still hands on with no dice worked out ahead
    if (p.style == Profile.Style.TABLE && (p.automation != Profile.Automation.HANDS_ON || on(Opt.DICE_PREVIEW) || !on(Opt.DRAG_MOVES))) p.style = Profile.Style.ADMIN;
    return p;
  }

  @Override public void apply(Profile p) {
    // Play style (core v0.45.0; Mark, 24 Nov 2026: "Not pure manual no. but drag and drop and commands etc, as long as
    // rules are not broken"): at the board game's pace is Hands on, units dragged to move and attack, and no dice counts
    // worked out on the board; the rules are always checked.
    boolean table = p.style == Profile.Style.TABLE;
    if (table) p.automation = Profile.Automation.HANDS_ON;
    if (table) ccue.ui.ChatPlace.suggest(ccue.ui.ChatPlace.Place.RIGHT);   // played through the chat: a column beside the battlefield, unless the player chose a place (core v0.46.0)
    // Automation (CCA has no auto discard or Tactician cards)
    boolean hands = p.automation == Profile.Automation.HANDS_ON, assisted = p.automation == Profile.Automation.FULL;
    // (flags whose retreat would cost blocks are ignored by the rules at every level: Mark, 24 Nov 2026)
    // every level asks before a step wastes orders (core standards "Play levels are core": Assisted is "as Standard")
    ViewOptions.set(Opt.ASK_BEFORE_WASTE, true);
    ViewOptions.setDoubleClick(hands ? "NONE" : assisted ? "ALWAYS" : "UNDOABLE", true);
    ViewOptions.set(Opt.AUTO_END_PHASE, p.automation == Profile.Automation.FULL);
    ViewOptions.set(Opt.CLICK_TO_ROLL, hands && !table);   // Click to Roll at Hands on (core v0.82.0); at the board game's pace the player does the sums
    // Board help
    boolean full = p.help == Profile.BoardHelp.FULL, clean = p.help == Profile.BoardHelp.CLEAN;
    ViewOptions.set(Opt.ORDER_HINTS, !clean);
    ViewOptions.set(Opt.DICE_PREVIEW, !clean && !table);   // at the board game's pace the player does the sums
    ViewOptions.set(Opt.DRAG_MOVES, table);   // and drags the pieces
    ViewOptions.set(Opt.MOVE_SIGNS, full);
    ViewOptions.set(Opt.ARROWS, full);
    { ccue.ui.CardLanding.Hint hm = clean ? ccue.ui.CardLanding.Hint.OFF : ccue.ui.CardLanding.Hint.HOVER;   // the put-away hint: on hover, none on a clean board
      ccue.ui.CardLanding.hint = hm; if (ccaue.ui.GamePanel.cardHintSaver != null) ccaue.ui.GamePanel.cardHintSaver.accept(hm); }
    ViewOptions.set(Opt.TOOLTIPS, !clean);
    ViewOptions.set(Opt.HOVER_MINIMAL, true);   // Unit details: With Shift key (core UnitDetails; Mark, 31 Dec 2026)
    ccue.ui.CardZoom.set(ccue.ui.CardZoom.Mode.AUTO); if (ccaue.ui.GamePanel.cardZoomSaver != null) ccaue.ui.GamePanel.cardZoomSaver.accept(ccue.ui.CardZoom.Mode.AUTO);   // Enlarge cards on hover: Automatic, clean or not (core CardZoom: a card too small to read is still shown large)
    // Show (the close-up's own parts, vignette, duel and pair, stay as they are: they pick the kind, not how much)
    Profile.Show s = p.show;
    // never the battle close-up or the figures: those are switched on by hand only (Mark, 16 Dec 2026: "these settings should only be enabled manually in a kind of expert mode"; core standard "Zoom and figures are switched on by hand")
    // Brisk is light (core v0.101.0): dice in the tray, no combat animation, no march along the route; the results window stays
    boolean shown = s == Profile.Show.CINEMATIC || s == Profile.Show.STANDARD;
    ViewOptions.set(Opt.DICE_ON_BOARD, shown);
    ViewOptions.set(Opt.RING_DICE, s == Profile.Show.CINEMATIC);
    ViewOptions.set(Opt.ANIMATION, shown);
    ViewOptions.set(Opt.COMBAT_WINDOW, true);
    ViewOptions.set(Opt.MOVE_ANIM, shown);
    // Sound: On, Key moments (the dice, the hits, the losses) or Off
    ViewOptions.set(Opt.SOUND, p.sound != Profile.Sound.OFF);
    ViewOptions.set(Opt.SOUND_KEY_ONLY, p.sound == Profile.Sound.KEY_MOMENTS);
    // Units
    ViewOptions.set(Opt.FIGURES, p.units == Profile.Units.FIGURES);
    ViewOptions.set(Opt.V4_COUNTERS, p.units == Profile.Units.LABELS);   // core's third look: CCA's v4 counters
    if (p.units != Profile.Units.BLOCKS) { ViewOptions.set(Opt.SINGLE_NUMBER, false); ViewOptions.set(Opt.SINGLE_ICONS, false); }   // Blocks keeps a one-block choice
    // Usual opponent: the scenario chooser's opening choice (mode | side | Varrobot level | where), side and level kept
    if (!guest) {
      String[] c = (startChoice.get() == null ? "" : startChoice.get()).split("\\|", -1);
      String side = c.length > 1 ? c[1] : "", level = c.length > 2 ? c[2] : "";
      String mode = p.opponent == Profile.Opponent.COMPUTER ? "COMPUTER" : p.opponent == Profile.Opponent.SOLO ? "SOLO" : "TWO";
      String where = p.opponent == Profile.Opponent.EMAIL ? "EMAIL" : p.opponent == Profile.Opponent.ONLINE ? "ONLINE" : "HERE";
      String solo = p.soloMode == Profile.SoloMode.CDG ? "CDG" : p.soloMode == Profile.SoloMode.POWER_OF_THREE ? "PO3" : "OPEN";
      setStartChoice.accept(mode + "|" + side + "|" + level + "|" + where + "|" + solo);
    }
    // What may be sent
    ViewOptions.set(Opt.TEST_REPORTS, p.testReports);
    // where the player usually plays (core v0.49.0): the starting layout when the answer changes; kept per set of screens after
    Profile was = stored.get();
    if (CCAUEModule.getInstance() != null && (was == null || p.screen != was.screen)) ScreenLayoutsCca.start(CCAUEModule.getInstance(), p.screen);
    // the look chosen (core Quick setup, "Like the v4 module"): the Classic Vassal look (v4.3's toolbar and Game Options), as
    // Napoleonics' v4 style; a change of look moves it, Custom leaves it as it is
    if (!guest && CCAUEModule.getInstance() != null && p.look != Profile.Look.CUSTOM) {
      Profile.Look wasLook = was == null ? null : was.lookOf(ccue.ui.GraphicsPower.light(), this::offers);
      if (p.look != wasLook) CCAUEModule.getInstance().lookFromQuickSetup(p.look == Profile.Look.V4);
    }
  }
  @Override public boolean offersScreen() { return true; }
  /** The boxes question (core v0.114.0; GMT asks that at least one player in each game owns its boxes): CCA's six boxes.
   *  Not in the Guest, which starts no battle. */
  @Override public java.util.List<String> boxes() { return guest ? java.util.Collections.emptyList() : ccaue.ui.Boxes.names(); }

  @Override public boolean offersKeyMoments() { return true; }
  @Override public boolean offersOpponent() { return !guest; }
  @Override public boolean offersComputer() { return computer; }
  /** The earlier VASSAL module (core v0.44.0; Mark, 24 Nov 2026): CCA's v4 module, which plays without rules checks. CCA
   *  has no module that works results out before this one, so ASSISTED is not named. */
  @Override public String earlierModule(Profile.Earlier e) { return e == Profile.Earlier.RULES_FREE ? "the v4 module" : null; }
  @Override public boolean offers(Profile.SoloMode m) { return true; }
  /** "Like the v4 module" preselected when the classic CCA v4 module is on this computer and the Quick setup has never been
   *  answered here (as Napoleonics; Mark, 19 Dec 2026: "keep the recommendation on UE"). */
  @Override public boolean prefersV4Look() {
    CCAUEModule m = CCAUEModule.getInstance();
    return !guest && m != null && (m.quickSetup == null || !m.quickSetup.answered()) && EarlierModules.found(1500);
  }   // open hands, Power of Three and the CDG Solo System
}
