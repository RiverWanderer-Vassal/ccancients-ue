// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.engine;
import java.nio.file.*;
import java.util.*;
/** LU1 (games from 0.1.427; core v0.250.0, from Mark's Akragas game bf98a6): with a Leadership card, the unit in the
 *  card's Leader's own hex keeps its order while units linked through him are ordered. Mark's opening turn is played
 *  again: Inspired Center Leadership, the Heavy Infantry unit with Daphaeus, then the two Auxilia and the Medium Cavalry.
 *  Without LU1 (his game, and every older one) Daphaeus' unit could lose its order alone, and his record still replays;
 *  with LU1 that is refused, the end of the chain can still be taken back, and the unit's order can be taken back once
 *  it is ordered alone. Prints ALL OK.
 *   java -cp <classes> ccaue.engine.LeaderUnitOrderTest [scenario folder] */
public final class LeaderUnitOrderTest {
  static int fails;
  static void check(String what, boolean ok) { System.out.println((ok ? "ok    " : "FAIL  ") + what); if (!ok) fails++; }
  // Mark's game bf98a6 (0.1.422): its start (options and the seed that dealt his hand), then his first steps
  static final String START = "CONCEDE|START|AI:TOP:STANDARD:0.1.422:ccaue-bots@1|BY:BOTTOM:O:Mark B|CE1|CMD_NOW|DS2|END_CONFIRM|EP3|EP4|EPIC_R2|FS_PAUSE|LR1|OA1|OB1|PR2|RS1|RV1|SEEDED|~SL:a7b99753dc9687a3c5e70d873bbc7d7114db31290fabae6e58672cecda2a13d7";
  static final String[] STEPS = { "PLAY_CARD|INSPIRED_CENTER", "ORDER|21", "ORDER|22", "ORDER|23", "ORDER|24" };
  public static void main(String[] a) throws Exception {
    Path dir = Paths.get(a.length > 0 ? a[0] : "engine/src/ccaue/scenarios");
    Scenario sc = Scenario.parse(new String(Files.readAllBytes(dir.resolve("001.txt")), java.nio.charset.StandardCharsets.UTF_8));
    check("new games carry LU1", Game.startAction(Collections.emptySet()).args.contains(Game.LU1));
    List<String> h = new ArrayList<>(); h.add(START); h.addAll(Arrays.asList(STEPS));
    // his game: no LU1, the take-back is allowed and his whole turn replays as he played it
    Game old = Game.replay(sc, h);
    check("his game: Daphaeus' unit (21) could be unordered alone", old.canUnorder(old.piece(21)));
    List<String> his = new ArrayList<>(h); his.addAll(Arrays.asList("UNORDER|21", "ORDERS_DONE", "MOVE|22|9,7", "MOVE|23|10,7", "MOVE|24|12,7", "MOVES_DONE"));
    boolean replays; try { Game.replay(sc, his); replays = true; } catch (RuntimeException e) { replays = false; }
    check("his record replays as played", replays);
    // a new game: the same deal with LU1
    List<String> nh = new ArrayList<>(h); nh.set(0, START.replace("|LR1|", "|LR1|LU1|"));
    Game g = Game.replay(sc, nh);
    check("with LU1: Daphaeus' unit keeps its order while linked units rely on it", !g.canUnorder(g.piece(21)));
    boolean refused; try { g.apply(new Action(Action.Type.UNORDER, "21")); refused = false; } catch (RuntimeException e) { refused = true; }
    check("with LU1: UNORDER|21 is refused", refused && g.piece(21).ordered);
    check("with LU1: the end of the chain (24) can still be taken back", g.canUnorder(g.piece(24)));
    g.apply(new Action(Action.Type.UNORDER, "24")); g.apply(new Action(Action.Type.UNORDER, "23")); g.apply(new Action(Action.Type.UNORDER, "22"));
    check("with LU1: ordered alone, Daphaeus' unit's order can be taken back", g.canUnorder(g.piece(21)));
    g.apply(new Action(Action.Type.UNORDER, "21"));
    check("with LU1: and it is", !g.piece(21).ordered);
    System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
    System.exit(fails == 0 ? 0 : 1);
  }
}
