// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.vassal;

/**
 * Whether this computer has the classic CCA Vassal module (v4.x), so the Quick setup starts on "Like the v4 module" and
 * the Classic Vassal look (Mark, 19 Dec 2026: "let this be the default if a vassal module for v4 ... is detected on the
 * user's machine", "keep the recommendation on UE"). The search is core's EarlierModules (core v0.209.0); only the
 * classic module's names and file-name hints are CCA's.
 */
final class EarlierModules {
  private EarlierModules() { }

  /** The classic module's names, as its buildFiles give them (v4.3.34: "Commands & Colors Ancients"). */
  static final String[] NAMES = { "Commands & Colors Ancients", "Commands & Colors: Ancients", "Commands and Colors Ancients" };
  static final ccue.vassal.EarlierModules CORE = new ccue.vassal.EarlierModules(NAMES, new String[] { "ancient", "cca" }, "ccaue/vassal/CCAUEModule.class");

  /** Starts the search in the background (once); call early, so the answer is there when the Quick setup opens. */
  static void start() { CORE.start(); }
  /** Whether the classic module was found, waiting at most so long for the search. */
  static boolean found(long waitMs) { return CORE.found(waitMs); }
}
