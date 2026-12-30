// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;

import ccaue.engine.*;
import ccue.engine.Side;
import java.awt.*;
import java.util.*;
import java.util.List;
import java.util.function.*;
import javax.swing.*;

/**
 * Start here (core StartHere, v0.146.0/v0.150.0; from CCN UE's First battle path, Mark, 13 Dec 2026: "players need an
 * 'easy in'"): the Start Screen's Start here opens three steps to a first battle against Varrobot (the first rules
 * lessons, the module course, then a small battle from the base game; the course step since the 29 Dec 2026 review), and that
 * battle shows a hint for each step of the player's turn in a small window of its own beside the game. Both end once
 * the player has finished a battle against Varrobot.
 */
public final class FirstBattle {
  private FirstBattle() {}

  /** The starter battles: base game, five or six banners, no special rules but Ticinus's unfordable river. Akragas is
   *  the base game's first scenario. */
  public static final List<String> STARTERS = Collections.unmodifiableList(Arrays.asList("001", "004", "008", "014"));
  /** The rules lessons step 1 counts as done: the battlefield, Command cards and orders, movement, ranged combat and
   *  Close Combat. */
  public static final List<String> RULES_LESSONS = Arrays.asList("rules-01", "rules-02", "rules-03", "rules-04", "rules-05");
  /** The module course ("Using the module"): step 2. */
  public static final List<String> MODULE_LESSONS = Arrays.asList("module-01", "module-02", "module-03", "module-04", "module-05", "module-06", "module-07", "module-08");

  /** What the Start here window needs from the module. */
  public static final class Host {
    public boolean knowsBoardGame;
    public Set<String> lessonsDone = Collections.emptySet();
    public Collection<String> scenarios = Collections.emptyList();
    /** The rules lessons, started at the first one not done. */
    public Runnable openRules = () -> { };
    /** The module course, started at the first lesson not done. */
    public Runnable openModule = () -> { };
    public Consumer<String> play = c -> { };
    /** Start a starter's battle at once (core StartHere.Host.start); null: open it in the browser (play). */
    public Consumer<String> start;
    public BooleanSupplier hintsOn = () -> true;
    public Consumer<Boolean> setHints = v -> { };
    public Runnable never = () -> { };
  }

  static boolean rulesDone(Set<String> done) { return done.containsAll(RULES_LESSONS); }
  static boolean moduleDone(Set<String> done) { return done.containsAll(MODULE_LESSONS); }
  /** The step suggested (1 to 3), as the Start Screen's "Start here · step N of 3" says. */
  public static int suggested(Set<String> done, boolean knowsBoardGame) {
    ccue.ui.StartHere.Host c = new ccue.ui.StartHere.Host(); c.rulesDone = rulesDone(done); c.moduleDone = moduleDone(done); c.knowsBoardGame = knowsBoardGame;
    return ccue.ui.StartHere.suggested(c);
  }
  public static void goldFrame(Container page, String label) { ccue.ui.StartHere.goldFrame(page, label); }

  public static JDialog open;
  /** The Start here window (one at a time). */
  public static void show(Window owner, Host h) {
    ccue.ui.StartHere.Host c = new ccue.ui.StartHere.Host();
    c.words = I18n::t; c.knowsBoardGame = h.knowsBoardGame; c.rulesDone = rulesDone(h.lessonsDone); c.moduleDone = moduleDone(h.lessonsDone);
    // starters by core's rule (StartHere.starters, v0.167.0): vs the computer, never a tournament round, boxes owned;
    // CCA's four base-game starters named first (all base game, so always owned)
    List<ccue.ui.StartHere.Candidate> cand = new ArrayList<>();
    for (Scenario s : starters(h.scenarios)) {
      int units = 0; try { units = s.units.size(); } catch (RuntimeException ignored) { }
      cand.add(new ccue.ui.StartHere.Candidate(s.code, "<html><b>" + ScenarioBrowser.name(s) + "</b> &nbsp;·&nbsp; " + I18n.t("ui.first.scenario", s.banners) + "</html>", true, false, true, units, 0.5));
    }
    c.starters = ccue.ui.StartHere.starters(cand, STARTERS, STARTERS.size()); c.openCourse = x -> { if ("module".equals(x)) h.openModule.run(); else h.openRules.run(); }; c.play = h.play; c.start = h.start; c.hintsOn = h.hintsOn; c.setHints = h.setHints; c.never = h.never; c.windowKey = "cca.firstBattle";
    open = ccue.ui.StartHere.show(owner, c);
  }
  static final java.util.regex.Pattern STARTER_LINE = java.util.regex.Pattern.compile("(?m)^code:\\s*(" + String.join("|", STARTERS) + ")\\s*$");
  /** The starter scenarios the module has, in STARTERS' order. */
  public static List<Scenario> starters(Collection<String> texts) {
    Map<String, Scenario> by = new HashMap<>();
    for (String t : texts) { if (!STARTER_LINE.matcher(t).find()) continue; try { Scenario s = Scenario.parse(t); if (STARTERS.contains(s.code) && s.ready()) by.putIfAbsent(s.code, s); } catch (RuntimeException ignored) { } }
    List<Scenario> l = new ArrayList<>(); for (String c : STARTERS) if (by.containsKey(c)) l.add(by.get(c));
    return l;
  }

  // ------------------------------------------------------------------ the hints in the first battles (core StartHere.Hints)

  /** The hint for the step the game is at, as this screen's player sees it: the goal, then what to do now. */
  public static String text(Game g, Side me) {
    Decision d = g.decision();
    String now;
    if (g.phase() == Game.Phase.OVER) now = I18n.t("ui.first.hint.OVER");
    else if (d == null || me == null || d.side != me) now = I18n.t("ui.first.hint.WAIT");
    else if (d.kind == Decision.Kind.RESPOND && d.options.contains("END_TURN")) now = I18n.t("ui.first.hint.END_TURN");
    else if (d.kind == Decision.Kind.RESPOND && !d.options.contains("STAND")) now = I18n.t("ui.first.hint.OTHER");
    else {
      String k = "ui.first.hint." + d.kind.name();
      now = I18n.has(k) ? I18n.t(k) : I18n.t("ui.first.hint.OTHER");
    }
    return "<span style='color:#6b5a37'>" + I18n.t("ui.first.goal", g.scenario.banners) + "</span><br><br>" + now;
  }

  static ccue.ui.StartHere.Hints current;
  static Game lastGame;
  /** The module's game and side, for the hint window to follow. */
  public static Supplier<Game> currentGame; public static Supplier<Side> mySide;
  /**
   * Called five times a second by the module: opens the hint window when a battle against Varrobot is on screen, the
   * player has not finished one yet and hints are on; once a game, so Hide keeps it closed for that game.
   */
  public static void watch(Window owner, Game g, Side me, boolean againstComputer, Runnable onOver, Runnable stopAll) {
    if (g == null || !againstComputer || me == null || owner == null || !owner.isShowing()) return;
    if (current != null || lastGame != null && same(g, lastGame)) return;
    lastGame = g;
    Game[] forGame = { g };
    ccue.ui.StartHere.Hints[] h = new ccue.ui.StartHere.Hints[1];
    h[0] = new ccue.ui.StartHere.Hints(owner, I18n::t, () -> {
      Game now = currentGame == null ? null : currentGame.get();
      if (now == null || forGame[0] != null && !same(now, forGame[0])) return null;
      forGame[0] = now;
      return text(now, mySide == null ? null : mySide.get());
    }, () -> forGame[0] != null && forGame[0].phase() == Game.Phase.OVER, onOver, stopAll, "cca.battleLog", () -> { if (current == h[0]) current = null; });
    current = h[0];
    current.start();
  }
  /** The same game: the same object, or a rebuild of it (the same scenario and first action). */
  static boolean same(Game a, Game b) {
    if (a == b) return true;
    if (a == null || b == null || !a.scenario.code.equals(b.scenario.code)) return false;
    List<String> ha = a.encodedHistory(), hb = b.encodedHistory();
    return ha.isEmpty() || hb.isEmpty() || ha.get(0).equals(hb.get(0));
  }
  public static void closeHints() { if (current != null) current.close(); }
}
