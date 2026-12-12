// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;
import ccaue.engine.*; import ccue.results.GameLog; import java.nio.file.*; import java.util.*;
/** Replays every CCA UE log or save given (each step through the engine as recorded) and reports any refused: old games
 *  must keep replaying after a rules change (put a new rule behind a start marker, as Game.EPIC_RULES).
 *    java -Djava.awt.headless=true -cp build/mod:build/harness:<VASSAL lib>/* ccaue.ui.ReplayAll <logs…> */
public class ReplayAll { public static void main(String[] a) throws Exception {
  int ok = 0, bad = 0, skip = 0;
  for (String f : a) {
    GameLog log; try { log = GameFilm.read(Paths.get(f)); } catch (Exception e) { skip++; continue; }
    if (log == null) { skip++; continue; }
    String text = Scenarios.text(log.scenarioRef); if (text == null) { skip++; continue; }
    int[] dropped = new int[1];
    try { GameFilm.asPlayed(log.history, Scenario.parse(text), dropped); ok++; if (dropped[0] > 0) System.out.println("dropped " + dropped[0] + " actions sent twice in " + f); }   // as GameFilm reads it: no stray "\\" (Game 010, Game 012); repeats dropped as the table did
    catch (RuntimeException e) { bad++; System.out.println("REJECTED " + f + ": " + e.getMessage()); }
  }
  System.out.println("replayed " + ok + ", rejected " + bad + ", skipped " + skip);
}}
