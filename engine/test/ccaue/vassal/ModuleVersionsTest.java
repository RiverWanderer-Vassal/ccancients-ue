package ccaue.vassal;
import ccaue.engine.*;
import java.util.*;
/** The list of which module a game needs (core RuleVersions, v0.249.0): every option a new game can carry, started the way
 *  this module starts one (every option the browser offers switched on, set-up's own additions: Fair Play dice, hidden hands
 *  in each form, the four-army game, sign-in, who pressed Start, a tournament, Varrobot, the solo systems, the optional
 *  rules), must have its entry; a game needs no module newer than this one; the older entries keep their versions. Prints ALL OK. */
public final class ModuleVersionsTest {
  static int fails;
  static void check(String what, boolean ok) { System.out.println((ok ? "ok    " : "FAIL  ") + what); if (!ok) fails++; }
  public static void main(String[] a) {
    List<Set<String>> starts = new ArrayList<>();
    Set<String> browser = new TreeSet<>(Arrays.asList(Game.TOUCH_MOVE, Game.CONFIRM_ROLLS, Game.OPTIONAL_RULES, "HISTORICAL_COMMAND", "PLAYERS:4",
        Allies.OPTION, "TOURNAMENT:t1:r1:G1:P0:TOP", "AI:TOP:Standard:0.1.426:varrobot@1", Game.END_CONFIRM, Starter.BY + "BOTTOM:O:x", ccue.vassal.FairPlaySignIn.OPTION));
    Set<String> hidden = new TreeSet<>(Arrays.asList("DICE:g1", HiddenHands.OPTION, HiddenHands.PROOF, HiddenHands.DECK1, HiddenHands.RULES, HiddenHands.MORE,
        HiddenHands.DAYS, HiddenHands.COUNTS, HiddenHands.ROLLS, HiddenHands.EPIC, HiddenHands.ARMIES, HiddenHands.PILE2 + "g2"));
    for (String solo : new String[] { null, "SOLO:CDG", "SOLO:PO3" }) {
      Set<String> o = new TreeSet<>(browser); o.addAll(hidden);
      if (solo != null) { o.add(solo); o.add("FS_FOG"); }
      starts.add(o);
    }
    Set<String> all = new TreeSet<>();
    for (Set<String> o : starts) {
      Action s = Game.startAction(o);
      List<String> h = Collections.singletonList(s.encode());
      List<String> names = CCAUEModule.startOptions(h); all.addAll(names);
      List<String> un = CCAUEModule.RULES.unlisted(names);
      check("every option of a new game has its entry " + (un.isEmpty() ? "(" + names.size() + " options)" : "missing: " + un), un.isEmpty());
      String need = CCAUEModule.minVersion(h);
      check("needs " + need + ", never newer than this module " + CCAUEModule.VERSION, CCAUEModule.newer(CCAUEModule.VERSION, need) || need.equals(CCAUEModule.VERSION));
    }
    // the plain game, and entries as they were before the move
    check("the plain game needs 0.1.428 (a Leadership Leader's own unit keeps its order, LU1, on in every new game)", CCAUEModule.minVersion(Collections.singletonList(Game.startAction(Collections.emptySet()).encode())).equals("0.1.428"));
    String[][] kept = { { Game.RS1, "0.1.393" }, { Game.LR1, "0.1.298" }, { HiddenHands.DAYS, "0.1.419" }, { "DICE:x", "0.1.6" }, { Game.CE1, "0.1.399" }, { Allies.OPTION, "0.1.407" } };
    for (String[] k : kept) check(k[0] + " needs " + k[1], k[1].equals(CCAUEModule.RULES.option(k[0])));
    check("PLAYERS:4 needs 0.1.1, PLAYERS:2 nothing", "0.1.1".equals(CCAUEModule.RULES.option("PLAYERS:4")) && !CCAUEModule.startOptions(Collections.singletonList("CONCEDE|START|PLAYERS:2")).contains("PLAYERS:2"));
    check("a catch-up step needs 0.1.415", CCAUEModule.minVersion(Arrays.asList("CONCEDE|START|SEEDED", "OVERRIDE|CATCHUP|x")).equals("0.1.415"));
    check("no entry newer than this module: " + CCAUEModule.RULES.newerThan(CCAUEModule.VERSION), CCAUEModule.RULES.newerThan(CCAUEModule.VERSION).isEmpty());
    System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
    System.exit(fails == 0 ? 0 : 1);
  }
}
