// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.vassal;

import ccaue.engine.*;
import ccaue.legacy.V4Replay;
import ccue.engine.Side;
import java.io.*;
import java.nio.file.*;
import java.util.*;

/**
 * Import a v4.3 game log (V4Import, V4Replay): the v4 card names, steered draws and dice recorded so the game replays the
 * same, the SWAPC correction and its module version, a UE save written and read back as a game; then any v4.3 logs given
 * (other players' games, never committed): each imported, its save replayed with nothing dropped, and the winner and
 * banners printed. Prints ALL OK.
 *   java -cp "build/mod:<out>:$V/*" ccaue.vassal.V4ImportCheck [log.vlog ...]
 */
public final class V4ImportCheck {
  static int fails;
  static void check(boolean ok, String what) { if (!ok) { fails++; System.out.println("FAIL " + what); } }

  public static void main(String[] a) throws Exception {
    // the v4 module's card names (both league Raphia logs, 27 Nov 2026)
    String[][] names = { { "Order Two Units Center", "ORDER_2_CENTER" }, { "Order Three Units Left", "ORDER_3_LEFT" }, { "Order Four Units Center", "ORDER_4_CENTER" },
        { "Order Mounted Troops", "ORDER_MOUNTED" }, { "Order Light Troops", "ORDER_LIGHT" }, { "Order Heavy Troops", "ORDER_HEAVY" }, { "Order Medium Troops", "ORDER_MEDIUM" },
        { "Inspired Center Leadership", "INSPIRED_CENTER" }, { "Leadership Any Section", "LEADERSHIP_ANY" }, { "Line Command", "LINE_COMMAND" },
        { "Clash of Shields", "CLASH_OF_SHIELDS" }, { "Coordinated Attack", "COORDINATED_ATTACK" }, { "Counter Attack", "COUNTER_ATTACK" },
        { "Darken the Sky", "DARKEN_THE_SKY" }, { "I Am Spartacus", "I_AM_SPARTACUS" }, { "Mounted Charge", "MOUNTED_CHARGE" }, { "Move-Fire-Move", "MOVE_FIRE_MOVE" },
        { "Out Flanked", "OUT_FLANKED" } };
    for (String[] n : names) { Card c = V4Replay.card(n[0]); check(c != null && c.name().replace("_", "").equals(n[1].replace("_", "")), "card " + n[0] + " -> " + c); }

    // steered draws and dice: what the log had is drawn and rolled, recorded, and the game replays the same
    String text001 = new String(Files.readAllBytes(Paths.get("engine/src/ccaue/scenarios/001.txt")), "UTF-8");
    Scenario sc = Scenario.parse(text001);
    Game g = new Game(sc, new Random(0));
    Deque<Card> wish = new ArrayDeque<>(Arrays.asList(Card.LINE_COMMAND, Card.MOUNTED_CHARGE, Card.DARKEN_THE_SKY));
    g.steering = true; g.steerCard = () -> wish.pollFirst();
    g.start();
    Side s = g.active();
    Set<Card> dealt = new HashSet<>(g.hand(Side.TOP)); dealt.addAll(g.hand(Side.BOTTOM));
    check(wish.isEmpty() && dealt.containsAll(Arrays.asList(Card.LINE_COMMAND, Card.MOUNTED_CHARGE, Card.DARKEN_THE_SKY)), "steered deal: the log's cards dealt");
    Card give = g.hand(s).get(0), take = null;
    for (Card c : Card.values()) {   // the first card the deck holds (Epic cards are not in a standard deck: refused, nothing changed)
      if (g.hand(s).contains(c) || g.hand(s.other()).contains(c)) continue;
      List<Card> before = new ArrayList<>(g.hand(s));
      try { g.apply(new Action(Action.Type.OVERRIDE, "SWAPC", s.name(), give.name(), c.name(), "v4")); take = c; break; }
      catch (RuntimeException e) { check(g.hand(s).equals(before), "a refused SWAPC changes nothing"); }
    }
    check(g.hand(s).contains(take) && !g.hand(s).contains(give) && g.deckSize() > 0, "SWAPC: the log's card in hand, ours back in the deck");
    check(CCAUEModule.minVersion(Collections.singletonList("OVERRIDE|SWAPC|TOP|A|B|v4")).equals("0.1.203"), "SWAPC needs 0.1.203");
    List<String> h = g.encodedHistory();
    Game r = Game.replay(sc, h, new Random(9));
    check(r.hand(s).equals(g.hand(s)) && r.hand(s.other()).equals(g.hand(s.other())), "replayed on another seed: the same hands (draws recorded)");

    // a UE save written and read back
    File f = File.createTempFile("v4import", ".vsav"); f.deleteOnExit();
    Map<String, String> seats = new LinkedHashMap<>(); seats.put("Top", "Alice"); seats.put("Bottom", "Bob");
    try (OutputStream o = new FileOutputStream(f)) { V4Import.write(o, "001", text001, null, h, seats, null); }
    ccue.results.GameLog gl = ccaue.ui.GameFilm.read(f.toPath());
    check(gl != null && "001".equals(gl.scenarioRef) && gl.history.equals(h), "the save reads back: scenario and history");

    // the logs given
    for (String p : a) {
      File out = File.createTempFile("v4import", ".vsav"); out.deleteOnExit();
      V4Import.Made m = V4Import.convert(new File(p), out, null);
      ccue.results.GameLog l = ccaue.ui.GameFilm.read(out.toPath());
      String text = ccaue.ui.Scenarios.text(l.scenarioRef);
      int[] dropped = new int[1];
      List<String> played = ccaue.ui.GameFilm.asPlayed(l.history, Scenario.parse(text), dropped);
      Game rg = Game.replay(Scenario.parse(text), played);
      check(dropped[0] == 0 && rg.historySize() == m.result.history.size(), p + ": the save replays whole");
      System.out.println(new File(p).getName() + ": " + m.code + " " + m.result.summary() + "; winner " + rg.winner() + " " + m.result.topBanners + "-" + m.result.bottomBanners);
    }
    System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
    if (fails > 0) System.exit(1);
  }
}
