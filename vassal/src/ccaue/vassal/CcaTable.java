// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.vassal;

import ccaue.engine.*;
import ccaue.ui.I18n;
import ccaue.ui.ScenarioBrowser;
import ccue.engine.Side;
import ccue.table.TableGame;
import java.util.*;
import java.util.function.Supplier;

/**
 * CCA's armies and commands at the Table (core v0.37.0 docs/table.md; the spec "Multiplayer table setup for the UE
 * modules" and its mock, approved by Mark, 22 Nov 2026). Each army has the Overall Commander's command cards (CARDS, the
 * CiC seat, named after the scenario's commander, or "Overall Commander" when it has none) and, in an Epic game, its
 * three sections L, C, R ("Macedonian Left"). A player holding several commands is "Macedonian Left & Macedonian Right".
 * The VASSAL side he rides on is one of today's roster sides, so old saves keep loading: the army ("Top") with the cards,
 * else the Field General seat ("Top Left", "Top Left+Right").
 */
final class CcaTable implements TableGame {
  static final String CARDS = "CARDS";
  /** The four-army game's second army of a side (seat L in CCA's seats; Allies.seatArmy(side, 1)). */
  static final String ARMY2 = "L";
  private final Supplier<Game> game;
  CcaTable(Supplier<Game> game) { this.game = game; }

  @Override public List<Army> armies() {
    Game g = game.get(); List<Army> l = new ArrayList<>(); if (g == null) return l;
    boolean epic = g.board.isEpic();
    for (Side s : new Side[] { Side.TOP, Side.BOTTOM }) {
      String army = ScenarioBrowser.army(g.scenario, s);
      List<Command> cs = new ArrayList<>();
      List<String> four = Allies.wanted(g) ? Allies.armies(g.scenario, s) : Collections.emptyList();
      if (four.size() == 2) {   // four armies (Philippi, 0.1.418): each army is a seat of its own, O and L, with its own hand
        cs.add(new Command(CARDS, four.get(0), true)); cs.add(new Command(ARMY2, four.get(1), false));
        l.add(new Army(s.name(), army, cs)); continue;
      }
      cs.add(new Command(CARDS, cicName(g.scenario, s, army, epic), true));
      if (epic) for (String sec : new String[] { "L", "C", "R" }) cs.add(new Command(sec, army + " " + I18n.t("epic.short." + sec), false));
      l.add(new Army(s.name(), army, cs));
    }
    return l;
  }
  /** The CiC's seat: the scenario commander's first name; in a standard game the army's own name. */
  static String cicName(Scenario sc, Side s, String army, boolean epic) {
    String c = sc.commander.get(s);
    if (c != null && !c.trim().isEmpty()) return c.trim().split("\\s+")[0];
    return epic ? I18n.t("ui.seat.O") : army;
  }

  @Override public String vassalSide(String army, Set<String> commands) {
    String base = Side.valueOf(army) == Side.TOP ? CCAUEModule.ROSTER_TOP : CCAUEModule.ROSTER_BOTTOM;
    if (commands.isEmpty() || commands.contains(CARDS)) return base;
    if (commands.size() == 1) return ScenarioBrowser.seatChoice(base, commands.iterator().next().charAt(0));
    if (commands.size() == 2 && commands.contains("L") && commands.contains("R")) return ScenarioBrowser.seatChoice(base, 'F');
    return ScenarioBrowser.seatChoice(base, commands.contains("C") ? 'C' : commands.iterator().next().charAt(0));
  }

  /** A command's position letter in CCA's seats (O, L, C, R). */
  static char position(String command) { return CARDS.equals(command) ? 'O' : command.charAt(0); }
}
