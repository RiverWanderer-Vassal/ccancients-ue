// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;

import ccaue.engine.*;
import ccue.engine.Side;
import ccue.tournament.*;
import java.nio.file.*;
import java.util.*;

/**
 * The tournaments this module knows (core {@code ccue.tournament}, docs/tournaments.md; as Medieval UE): the approved
 * schedules fetched at most once a day, else those the module was built with (ccaue/scenarios/tournaments.txt lists
 * them, if the scenarios carry any). Where the player stands is core's (Players); this class keeps Ancients' side of
 * the seam: scenario codes and names, side names, the settings a schedule may preset. No Vassal here.
 */
public final class Tournaments {
  private Tournaments() {}
  static String version = "0";
  public static final TournamentRules RULES = new TournamentRules() {
    public String game() { return "CCA"; }
    public String version() { return version; }
    public boolean hasScenario(String code) { return Scenarios.text(code) != null; }
    public String scenarioName(String code) { Scenario s = scenario(code); return s == null ? code : ScenarioBrowser.name(s); }
    public String sideName(String code, String side) { Scenario s = scenario(code); return s == null ? side : ScenarioBrowser.army(s, Side.valueOf(side)); }
    /** The settings a schedule may preset (the browser's tick boxes; Ancients' battle rules come with each scenario). */
    public boolean knowsOption(String key) { return KEYS.contains(key); }
  };
  static final Set<String> KEYS = new HashSet<>(Arrays.asList(Schedule.SECURE_DICE, Game.TOUCH_MOVE, Game.CONFIRM_ROLLS, ScenarioBrowser.PLAY_MANUAL, ScenarioBrowser.HIDDEN_HANDS));
  static Scenario scenario(String code) { String t = Scenarios.text(code); try { return t == null ? null : Scenario.parse(t); } catch (RuntimeException e) { return null; } }

  /** The tournaments and this player's place in them (core ccue.tournament.Players). */
  public static final Players P = new Players("CCA", RULES, "tournaments.txt", n -> Scenarios.read("ccaue/scenarios/" + n));
  static { P.userAgent = "CCAncientsUltimate"; }

  /** Called once at start with the module's version and a folder of its own for fetched schedules. */
  public static void init(String moduleVersion, Path folder) { version = moduleVersion; P.init(folder); }
  /** Fetches the approved schedules if a day has passed (call off the event thread). */
  public static void refresh() { P.refresh(); }
  public static List<Schedule> schedules() { return P.schedules(); }

  /** A round's name in the player's language: Training, Round 1, Semi-finals, Final. */
  public static String roundLabel(String id) {
    if (id == null) return "";
    if (id.matches("R\\d+")) return I18n.t("ui.browser.round.n", id.substring(1));
    switch (id.toLowerCase(Locale.ROOT)) {
      case "training": return I18n.t("ui.browser.round.training");
      case "sf": return I18n.has("ui.tourn.round.sf") ? I18n.t("ui.tourn.round.sf") : "Semi-finals";
      case "final": case "f": return I18n.t("ui.browser.round.final");
      default: return id;
    }
  }
}
