// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.vassal;
import ccaue.engine.*;
import java.nio.file.*;
import java.util.*;
/** The computer's "does this step end its turn?" trial (CCAUEModule.trialEndsTurn, the 5-second card wait) must leave
 *  nothing on the step the real game then makes: no seed, no dice, no hidden-hand parts (Napoleonics 0.1.545's bot games
 *  all rolled the same dice from such a trial, 2 Jan 2027). Games played with the trial before every step give the same
 *  record as the same games without it, and their dice vary. The old trial (the step itself on the copy) is shown to
 *  carry the copy's seed over, so the test would have caught it. A game rebuilt from its record rolls afresh. Prints ALL OK.
 *   java -cp <classes> ccaue.vassal.TrialDiceTest [scenario folder] [games] */
public final class TrialDiceTest {
  static int fails;
  static void check(String what, boolean ok) { System.out.println((ok ? "ok    " : "FAIL  ") + what); if (!ok) fails++; }
  public static void main(String[] args) throws Exception {
    Path dir = Paths.get(args.length > 0 ? args[0] : "engine/src/ccaue/scenarios");
    int games = args.length > 1 ? Integer.parseInt(args[1]) : 4;
    String[] codes = { "001", "002", "003", "EPIC01" };
    AiRules rules = new AiRules();
    int oldCarried = 0, rolling = 0; Set<String> diceSeqs = new HashSet<>();
    for (int i = 0; i < games; i++) {
      String code = codes[i % codes.length];
      Path f = dir.resolve(code + ".txt"); if (!Files.exists(f)) { System.out.println("skip " + code); continue; }
      Scenario sc = Scenario.parse(new String(Files.readAllBytes(f), java.nio.charset.StandardCharsets.UTF_8));
      long seed = 4242L + i;
      Game with = new Game(sc, new Random(seed)), without = new Game(sc, new Random(seed));
      with.start(); without.start();
      Random pick = new Random(seed * 7 + 1);
      int steps = 0, left = 0;
      while (!rules.over(with) && steps < 2500) {
        Action a;
        try { a = rules.random(with, pick); } catch (RuntimeException e) { break; }
        if (a == null) break;
        String before = a.encode();
        Action old = Action.decode(before);
        Game oc = with.copy();
        if (oc != null) try { oc.apply(old); } catch (RuntimeException e) { }   // the old trial: the step itself on the copy
        if (old.seed() != null) oldCarried++;
        CCAUEModule.trialEndsTurn(with, a);
        if (!a.encode().equals(before) || a.seed() != null) left++;
        Action b = Action.decode(a.encode());
        try { with.apply(a); } catch (RuntimeException e) { check(code + " step " + steps + " refused after the trial: " + e, false); break; }
        without.apply(b);
        if (a.seed() != null) { rolling++; }
        steps++;
      }
      check(code + " seed " + seed + ": " + steps + " steps, the trial left nothing on any step (" + left + ")", left == 0);
      check(code + " seed " + seed + ": the same record as the game without trials", with.encodedHistory().equals(without.encodedHistory()));
      diceSeqs.add(with.encodedHistory().toString());
      // a game rebuilt from its record (a save or log opened, Back, Reset, a state arriving: CCAUEModule uses Game.replay)
      // must roll its next dice afresh, never from a fixed generator (Medieval's Game.replay used Random(0), 2 Jan 2027)
      List<String> h = with.encodedHistory(); int cut = -1;
      for (int k = h.size() - 1; k > 0 && cut < 0; k--) if (Action.decode(h.get(k)).seed() != null) cut = k;
      if (cut > 0) {
        Set<String> seen = new HashSet<>(); byte[] z = new byte[32]; Random r0 = new Random(0); for (int q = 0; q < 32; q++) z[q] = (byte) r0.nextInt(256);
        String zero = ccue.engine.Fair.hex(z); boolean fixed = false;
        for (int rep = 0; rep < 3; rep++) {
          Game g = Game.replay(sc, h.subList(0, cut)); Action x = Action.decode(h.get(cut)).fresh(); g.apply(x);
          seen.add(String.valueOf(x.seed())); fixed |= zero.equals(x.seed());
        }
        check(code + ": rebuilt three times, the next roll differs each time (" + seen.size() + " of 3) and is not Random(0)'s", seen.size() == 3 && !fixed);
      }
    }
    check("steps that rolled: " + rolling + " (the real game drew their dice itself)", rolling > 0);
    check("the games' records all differ (" + diceSeqs.size() + " of " + games + ")", diceSeqs.size() == games);
    check("the old trial carried its seed over on " + oldCarried + " steps (what this test guards against)", oldCarried > 0);
    System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
    System.exit(fails == 0 ? 0 : 1);
  }
}
