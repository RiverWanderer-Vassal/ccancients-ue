// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;

import ccaue.engine.*;
import ccue.engine.Msg;
import java.util.*;

/** Leader lost (Mark, 19 Nov 2026): random games; each leader lost gets the lament after a two-dice casualty check and the
 *  short sad call otherwise (a one-die check, a melee, a marsh). Both sound files must be in the art. */
public final class LeaderSoundCheck {
  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccaue.art", "art"));
    Map<String, Integer> seen = new TreeMap<>();
    for (String code : new String[] { "001", "002", "003", "004", "005", "006", "007", "008", "009", "010", "EPIC01" })
      for (int s = 0; s < 6; s++) {
        Game g = new Game(Scenario.parse(Scenarios.text(code)), new Random(s * 17 + code.hashCode())); g.start(); RandomPlayer rp = new RandomPlayer(new Random(s));
        for (int i = 0; i < 4000 && g.phase() != Game.Phase.OVER; i++) { Action x = rp.choose(g); if (x == null) break; try { g.apply(x); } catch (RuntimeException e) { } }
        List<Msg> log = g.logMsgs();
        for (int i = 0; i < log.size(); i++) if (log.get(i).key.equals("log.leaderEliminated")) {
          String snd = Sounds.leaderLost(log, i);
          Msg prev = null; for (int j = i - 1; j >= Math.max(0, i - 4); j--) if (log.get(j).key.equals("log.leaderCheck")) { prev = log.get(j); break; }
          int dice = 0; if (prev != null) for (Object o : prev.args) if (o instanceof Msg.Dice) dice = ((Msg.Dice) o).faces.size();
          String why = dice == 2 ? "two-dice check" : dice == 1 ? "one-die check" : "other (" + (i > 0 ? log.get(i - 1).key : "") + ")";
          boolean ok = dice == 2 ? snd.equals("snd_leader_lost_grave.wav") : snd.equals("snd_leader_lost.wav");
          if (!ok) { System.out.println("FAIL " + code + " " + why + " -> " + snd); System.exit(1); }
          seen.merge(why + " -> " + snd, 1, Integer::sum);
        }
      }
    for (String f : new String[] { "snd_leader_lost.wav", "snd_leader_lost_grave.wav" }) if (!new java.io.File(System.getProperty("ccaue.art", "art"), f).isFile()) { System.out.println("FAIL missing " + f); System.exit(1); }
    System.out.println("LEADER SOUNDS OK: " + seen);
    System.exit(0);
  }
}
