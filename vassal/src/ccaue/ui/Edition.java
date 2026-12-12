// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;

/**
 * Which build this is (ccancients-ue #20): the full module, or the Guest Module. The Guest Module is the same code, name
 * and version, packaged by `tools/package.sh <ver> --guest` WITHOUT the set-up code (ccaue.vassal.Setup, the stand-alone
 * runner) and without the playable scenario library: it carries a browse catalogue (headers, notes, preview pictures)
 * instead (Mark, 14 Nov 2026). So it is the Guest because it cannot set up a game, not because a file says so.
 * Possibly core (cc-ue-core docs/seeding.md): the build switch and its check.
 */
public final class Edition {
  private Edition() { }
  /** The Guest Module: the set-up code is not in the package. Found by loading the class (as the module does to start a
   *  game), not as a resource: VASSAL's module class loader does not serve class files as resources (0.1.38 bug: the
   *  full module took itself for the Guest and showed no scenarios). */
  public static final boolean GUEST = !setupPresent();
  static boolean setupPresent() {
    try { Class.forName("ccaue.vassal.Setup", false, Edition.class.getClassLoader()); return true; }
    catch (ClassNotFoundException | LinkageError e) { return false; }
  }
  /** The Guest Module since 0.1.115, once "Guest Lite" (Mark, 21 Nov 2026: the only Guest; first 20 Nov 2026: "the absolute minimum needed to join a game, and the basic Help and
   *  About"): the Guest built by `tools/package.sh <ver> --guest`, also without the scenario browser's map cache
   *  and catalogue, the box covers and Learn. It joins and opens games, and has Help (Player Aids, Report an issue,
   *  Privacy, About); nothing else before a game. Found, like the Guest, by a class that is not in the package. */
  public static final boolean LITE = GUEST && !present("ccaue.ui.MapCache");
  static boolean present(String cls) {
    try { Class.forName(cls, false, Edition.class.getClassLoader()); return true; }
    catch (ClassNotFoundException | LinkageError e) { return false; }
  }
}
