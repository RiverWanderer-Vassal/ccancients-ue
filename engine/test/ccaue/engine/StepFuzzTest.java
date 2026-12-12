// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.engine;
import ccue.engine.GameError;

import java.nio.file.*;
import java.util.*;

/**
 * #129: incomplete or damaged steps (a corrupted save, log or message) are refused with a GameError, as an illegal step
 * is, never with a Java exception, and leave the game exactly as it was. Random games on a sample of battles (standard,
 * both solo systems, Epic, Epic team play); at random points a fuzzed step is tried on a copy. Prints ALL OK.
 *   java -cp … ccaue.engine.StepFuzzTest [games per case] [battle codes…]   (all six cases: about 6 minutes)
 */
public final class StepFuzzTest {
  static int tried, refused, accepted, fails;
  static final Map<String, String> firstFail = new TreeMap<>();

  public static void main(String[] a) throws Exception {
    int games = a.length > 0 ? Integer.parseInt(a[0]) : 1;
    Set<String> only = new HashSet<>(Arrays.asList(a).subList(Math.min(1, a.length), a.length));   // optional: battle codes to run
    String[][] cases = { { "001", "" }, { "006", "SOLO:CDG,FS_FOG" }, { "009", "SOLO:PO3" }, { "104", "" },
        { "MF18_EPIC_Issus", "" }, { "EPIC01", "PLAYERS:8" } };
    for (String[] c : cases) {
      if (!only.isEmpty() && !only.contains(c[0])) continue;
      Scenario sc = Scenario.parse(new String(Files.readAllBytes(Paths.get("engine/src/ccaue/scenarios/" + c[0] + ".txt")), "UTF-8"));
      for (int k = 0; k < games; k++) {
        Random r = new Random(k * 7919L + c[0].hashCode());
        Game g = new Game(sc, r); RandomPlayer pl = new RandomPlayer(r);
        g.start(c[1].isEmpty() ? Collections.<String>emptySet() : new TreeSet<>(Arrays.asList(c[1].split(","))));
        for (int step = 0; step < 1500 && g.phase() != Game.Phase.OVER; step++) {
          if (r.nextInt(25) == 0) { Game[] copy = { null }; for (int f = 0; f < 6; f++) fuzz(g, sc, r, c[0], copy); }
          try { g.apply(pl.choose(g)); } catch (IllegalArgumentException e) { }
        }
      }
    }
    System.out.println("fuzzed steps " + tried + ": refused " + refused + ", accepted " + accepted);
    for (Map.Entry<String, String> e : firstFail.entrySet()) System.out.println("FAIL " + e.getKey() + "\n    " + e.getValue());
    System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
    if (fails > 0) System.exit(1);
  }

  /** One fuzzed step on a copy of the game (a refused step leaves the copy as it was, so it is used again). */
  static void fuzz(Game g, Scenario sc, Random r, String code, Game[] copy) {
    Action x = junk(g, r);
    if (copy[0] == null) copy[0] = Game.replay(sc, g.encodedHistory());
    Game c = copy[0];
    String before = fingerprint(c);
    tried++;
    try { c.apply(x); accepted++; copy[0] = null; }
    catch (GameError e) {
      refused++;
      if (!fingerprint(c).equals(before)) fail("refused step changed the game", code + " " + x);
    }
    catch (IllegalArgumentException e) { fail("refused without a GameError (" + (e.getCause() != null ? e.getCause().getClass().getSimpleName() : e.getClass().getSimpleName()) + ")", code + " " + x + " at " + g.decision().kind + ": " + e.getMessage()); }
    catch (Throwable t) { fail("escaped apply (" + t.getClass().getSimpleName() + ")", code + " " + x + ": " + t); }
  }
  static void fail(String what, String detail) { fails++; if (!firstFail.containsKey(what)) firstFail.put(what, detail); }
  static String fingerprint(Game g) {
    StringBuilder b = new StringBuilder(String.join("\n", g.encodedHistory())).append('|').append(g.log().size()).append('|').append(g.decision());
    for (Piece p : g.pieces()) b.append('|').append(p.id).append(p.hex).append(p.blocks).append(p.gone).append(p.ordered);
    for (ccue.engine.Side s : ccue.engine.Side.values()) b.append('|').append(g.hand(s)).append(g.banners(s));
    return b.toString();
  }

  static final String[] ARGS = { "", " ", "x", "-1", "0", "99999", "1,1", "0,0", "99,99", "1,", ",1", "a,b", "3.5", "OFF",
      "STAND", "EVADE", "FIRST_STRIKE", "LCR", "A", "F:1", "F:9:I", "F:L:C7", "TOP", "BOTTOM", "MIDDLE", "null", "TURN:X",
      "TURN:TOP", "BY:Q:O:x", "ORDER_LIGHT", "SCOUTS", "MANUAL", "BLOCKS", "PLACE", "DRAWC", "-" };
  static Action junk(Game g, Random r) {
    List<Piece> ps = g.pieces(); Piece p = ps.get(r.nextInt(ps.size()));
    String hex = r.nextInt(8) == 0 ? arg(r) : r.nextInt(g.scenario.cols + 2) + "," + r.nextInt(g.scenario.rows + 2);
    Action.Type[] types = Action.Type.values();
    switch (r.nextInt(14)) {
      case 0: return new Action(types[r.nextInt(types.length)]);
      case 1: return new Action(Action.Type.MOVE, r.nextBoolean() ? String.valueOf(p.id) : arg(r), hex);
      case 2: return new Action(Action.Type.ATTACK, r.nextBoolean() ? String.valueOf(p.id) : arg(r), hex);
      case 3: return new Action(Action.Type.ORDER, r.nextBoolean() ? String.valueOf(p.id) : arg(r));
      case 4: return new Action(Action.Type.PLAY_CARD, r.nextBoolean() ? Card.values()[r.nextInt(Card.values().length)].name() : arg(r), arg(r));
      case 5: return new Action(Action.Type.RETREAT, hex);
      case 6: return new Action(Action.Type.SELECT_PIECE, r.nextBoolean() ? "9999" : arg(r));
      case 7: return new Action(Action.Type.IGNORE_FLAGS, arg(r));
      case 8: return new Action(Action.Type.CONCEDE, r.nextBoolean() ? arg(r) : "MIDDLE");
      case 9: return new Action(Action.Type.NOTE, arg(r), arg(r), arg(r), arg(r), arg(r));
      case 10: { String[] k = { "BLOCKS", "PLACE", "REMOVE", "BANNERS", "MANUAL", "ORDER", "BACK", "ROLL", "DRAWC", "TAKEDISC", "DISCARDC", "DISCARDR" };
        return new Action(Action.Type.OVERRIDE, k[r.nextInt(k.length)], arg(r), arg(r), arg(r), arg(r)); }
      case 11: return new Action(Action.Type.OVERRIDE);
      case 12: return new Action(Action.Type.ALLOT, arg(r), arg(r), arg(r));
      default: return new Action(types[r.nextInt(types.length)], arg(r), arg(r), arg(r));
    }
  }
  static String arg(Random r) { return ARGS[r.nextInt(ARGS.length)]; }
}
