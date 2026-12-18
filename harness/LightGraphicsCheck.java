// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;

import ccaue.ui.ViewOptions.Opt;
import ccaue.ui.ViewOptions.Several;
import ccue.ui.GraphicsPower;

/**
 * Light graphics on slow computers (core v0.97.0 GraphicsPower; Mark, 17 Dec 2026: "not just allow - actually turn off
 * and grey out the option to switch it on") and the display options marked under their parent, contradictory ticks as
 * one choice (core standard of 14 Dec 2026). No Vassal needed:
 *   java -cp "build/mod:<out>" ccaue.ui.LightGraphicsCheck
 */
public final class LightGraphicsCheck {
  static int fails;
  public static void main(String[] a) {
    I18n.setLanguage("en");
    // heavy options read as off while light, the player's choice kept
    ViewOptions.setQuiet(Opt.TILT, true); ViewOptions.setQuiet(Opt.ANIMATION, true); ViewOptions.setQuiet(Opt.DICE_ON_BOARD, true);
    GraphicsPower.setMode(GraphicsPower.Mode.FULL);
    check("full: tilt on", ViewOptions.on(Opt.TILT));
    GraphicsPower.setMode(GraphicsPower.Mode.LIGHT);
    for (Opt o : ViewOptions.HEAVY) check("light: " + o + " off", !ViewOptions.on(o) && ViewOptions.heavyOff(o));
    check("light: tilt still chosen", ViewOptions.raw(Opt.TILT));
    check("light: a light option untouched (arrows)", ViewOptions.on(Opt.ARROWS) == ViewOptions.raw(Opt.ARROWS) && !ViewOptions.heavyOff(Opt.ARROWS));
    ViewOptions.setQuiet(Opt.ANIMATION, false); check("light: unticking a greyed option is still saved", !ViewOptions.raw(Opt.ANIMATION));
    ViewOptions.setQuiet(Opt.ANIMATION, true);
    check("light: tip says Light", ViewOptions.lightTip().contains("Light"));
    ccue.show.Clock.startFilm(0); check("light: a film keeps its figures", ViewOptions.on(Opt.TILT)); ccue.show.Clock.stopFilm();
    GraphicsPower.setMode(GraphicsPower.Mode.AUTO);
    check("auto, not judged slow: tilt back", ViewOptions.on(Opt.TILT));
    GraphicsPower.restore(true);
    check("auto, slow in an earlier session: light", !ViewOptions.on(Opt.TILT) && ViewOptions.lightTip().contains("too slowly"));
    GraphicsPower.restore(false);
    // choices of several: each mode round-trips and sets its options without contradiction
    for (Several s : Several.values()) for (String m : s.modes) {
      s.choose(m, false);
      check(s + " " + m + " reads back (" + s.chosen() + ")", m.equals(s.chosen()));
      check(s + " " + m + " has words", !s.text(m).startsWith("!") && !s.text(m).equals(s.label + "." + m));
    }
    Several.FIGHTS.choose("CLOSEUP", false); check("close-up chosen: its style may be changed", Several.CLOSEUP_STYLE.parentOn());
    Several.FIGHTS.choose("MAP", false); check("on the battlefield: the close-up style greyed", !Several.CLOSEUP_STYLE.parentOn());
    check("on the battlefield: no balloons, no close-up", !ViewOptions.raw(Opt.BATTLE_CLOSEUP) && !ViewOptions.raw(Opt.COMBAT_BALLOONS));
    Several.PIECES.choose("FIGURES", false); check("figures: not v4 counters too", !ViewOptions.raw(Opt.V4_COUNTERS));
    GraphicsPower.setMode(GraphicsPower.Mode.LIGHT);
    check("light: Figures greyed in Units shown as", Several.PIECES.heavyOff("FIGURES") && !Several.PIECES.heavyOff("BLOCKS"));
    check("light: Figures chosen reads as Blocks now", "BLOCKS".equals(Several.PIECES.mode()) && "FIGURES".equals(Several.PIECES.chosen()));
    check("light: close-up and balloons greyed", Several.FIGHTS.heavyOff("CLOSEUP") && Several.FIGHTS.heavyOff("BALLOONS") && !Several.FIGHTS.heavyOff("MAP"));
    GraphicsPower.setMode(GraphicsPower.Mode.AUTO);
    Several.PIECES.choose("BLOCKS", false);
    Several.SOUND_MODE.choose("KEY", false); check("sound key moments: sound on, key only", ViewOptions.raw(Opt.SOUND) && ViewOptions.raw(Opt.SOUND_KEY_ONLY));
    Several.SOUND_MODE.choose("OFF", false); check("sound off: no key-moments tick left on", !ViewOptions.raw(Opt.SOUND) && !ViewOptions.raw(Opt.SOUND_KEY_ONLY));
    // sub-options
    ViewOptions.setQuiet(Opt.COMBAT_WINDOW, false); check("dice not shown: where they go greyed", !ViewOptions.parentOn(Opt.DICE_ON_BOARD) && !ViewOptions.parentOn(Opt.RING_DICE));
    ViewOptions.setQuiet(Opt.COMBAT_WINDOW, true); check("dice shown: where they go open", ViewOptions.parentOn(Opt.DICE_ON_BOARD));
    for (Opt o : ViewOptions.PARENT.keySet()) check(o + ": a sub-option is no choice of several", Several.of(o) == null);
    for (Opt o : Opt.values()) if (Several.of(o) != null) check(o + ": its label key has words", !I18n.t(Several.of(o).label).startsWith("!"));
    for (String k : new String[] { "ui.light.pref", "ui.light.AUTO", "ui.light.FULL", "ui.light.LIGHT", "ui.light.menu", "ui.light.now", "ui.light.figures" })
      check(k + " has words", I18n.has(k));
    System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED"); System.exit(fails == 0 ? 0 : 1);
  }
  static void check(String what, boolean ok) { if (!ok) fails++; System.out.println((ok ? "ok   " : "FAIL ") + what); }
}
