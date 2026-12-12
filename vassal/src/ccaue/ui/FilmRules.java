// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;

import ccaue.engine.*;
import ccue.engine.Msg;
import ccue.engine.Side;
import java.util.*;

/**
 * The film's end screen: how the scenario's special rules played out, after the battle in figures (core film standard
 * "The special rules, as they played out"; Mark, 3 Dec 2026: "end of game special rules idea - say something meaningful
 * - in this case, what turn did the Prussians arrive - and what are the chances of that?", made a standard for every
 * game, as CCN 0.1.318's FilmFigures.rules). Each reserve called in or arriving, with its side's turn; for a reserve the
 * dice bring on (at=roll / at=rolls), the chance of its coming that early or that late, or of its never coming. Nothing
 * when the scenario has no such rule.
 */
final class FilmRules {
  private FilmRules() {}
  /** A chance under this reads as early or late; otherwise "about when expected". */
  static final double NOTABLE = 0.4;

  static List<String[]> lines(Game g) {
    List<String[]> out = new ArrayList<>();
    Scenario sc = g.scenario;
    Map<Side, Integer> turn = new EnumMap<>(Side.class); Set<String> came = new HashSet<>();
    for (Msg m : g.logMsgs()) {
      Object o = m.args.length > 0 ? m.args[0] : null;
      if ("log.turn".equals(m.key)) { if (o instanceof Side) turn.merge((Side) o, 1, Integer::sum); continue; }
      boolean arrive = "log.arrive".equals(m.key), called = "log.reserveCalled".equals(m.key);
      if (!arrive && !called || !(o instanceof Side) || m.args.length < 2) continue;
      Side s = (Side) o; String group = String.valueOf(m.args[1]); int t = Math.max(1, turn.getOrDefault(s, 1));
      Scenario.Reserve r = reserve(sc, group);
      if (!came.add(r == null ? group : r.group)) continue;   // one line a group
      String who = group.replace('_', ' '), side = I18n.side(g, s);
      double[] p = r == null ? null : chances(r, t);
      String line;
      if (p == null) line = I18n.t("ui.film.ruleArrived", who, side, t);
      else {
        double soon = p[0], late = 1 - p[1];
        line = soon < late && soon < NOTABLE ? I18n.t("ui.film.ruleEarly", who, side, t, pct(soon))
            : late < soon && late < NOTABLE ? I18n.t("ui.film.ruleLate", who, side, t, pct(late))
            : I18n.t("ui.film.ruleExpected", who, side, t);
      }
      out.add(new String[] { "B", line });
    }
    for (Scenario.Reserve r : sc.reserves) {   // rolled for and never came
      if (r.rollFace == null || r.pool != null || came.contains(r.group)) continue;
      int t = turn.getOrDefault(r.side, 0); double[] p = chances(r, t);
      if (t <= 0 || p == null) continue;
      out.add(new String[] { "B", I18n.t("ui.film.ruleNever", r.group.replace('_', ' '), I18n.side(g, r.side), t, pct(1 - p[0])) });
    }
    if (!out.isEmpty()) out.add(0, new String[] { "H", I18n.t("ui.film.rulesHead") });
    return out;
  }

  static Scenario.Reserve reserve(Scenario sc, String group) {
    for (Scenario.Reserve r : sc.reserves) if (r.group.equals(group) || r.group.replace('_', ' ').equals(group)) return r;
    return null;
  }

  /** For a reserve the dice bring on: {chance it has come by its side's turn t, chance by turn t-1}; null for any other
   *  (called in by a card or by the player's choice, or a pool of groups, whose chance is not its own). */
  static double[] chances(Scenario.Reserve r, int t) {
    if (r.rollFace == null || r.pool != null) return null;
    return new double[] { by(r, t), by(r, t - 1) };
  }
  /** The chance a rolled reserve has come by its side's turn t: one die each turn (at=roll), or from turn rollFrom a die
   *  more each turn, sure from turn rollAuto (at=rolls); each die shows the face one time in six (Game.arriveRoll). */
  static double by(Scenario.Reserve r, int t) {
    double none = 1;
    for (int k = 1; k <= t; k++) {
      int n = 1;
      if (r.rollFrom > 0) { if (k >= r.rollAuto) return 1; n = k - r.rollFrom + 1; if (n <= 0) continue; }
      none *= Math.pow(5 / 6.0, n);
    }
    return 1 - none;
  }
  static int pct(double p) { return (int) Math.max(1, Math.min(99, Math.round(p * 100))); }
}
