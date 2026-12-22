// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.vassal;

import ccaue.engine.*;
import ccaue.legacy.V4Log;
import ccaue.legacy.V4Replay;
import ccue.engine.Side;
import java.nio.file.*;
import java.util.*;

/**
 * The live reader (the CCA v4.3 bridge) on a v4.3 log V4PlayCheck made: the log cut after every n-th step and read with
 * the UE player's steps queued, as the bridge reads the room's log while the game goes on. Each reading must agree with
 * the game as UE played it, as far as it goes, and the whole log must read to the end.
 *   java -cp "build/mod:build/h:$V/*" ccaue.vassal.LiveReadCheck out.vlog 001 400 1 BOTTOM [stride 25]
 */
public final class LiveReadCheck {
  /** An action without what it recorded (dice, draws, seeds): what was done, not how it fell. */
  static String core(String enc) { StringBuilder b = new StringBuilder(); for (String x : enc.split("\\|")) if (!x.startsWith("~")) b.append(x).append('|'); return b.toString(); }
  public static void main(String[] a) throws Exception {
    Path vlog = Paths.get(a[0]); String code = a[1]; int max = Integer.parseInt(a[2]); long seed = Long.parseLong(a[3]);
    Side ue = Side.valueOf(a[4]); int stride = a.length > 5 ? Integer.parseInt(a[5]) : 25;
    String text = new String(Files.readAllBytes(Paths.get("engine/src/ccaue/scenarios/" + code + ".txt")), "UTF-8");
    Random r = new Random(seed);
    Game g = new Game(Scenario.parse(text), r);
    g.start();
    RandomPlayer pl = new RandomPlayer(r);
    for (int i = 0; i < max && g.decision() != null && g.phase() != Game.Phase.OVER; i++) {
      try { g.apply(pl.choose(g)); } catch (RuntimeException e) { i--; }
    }
    List<String> h = g.encodedHistory();
    // the UE player's steps, and the answers that let something go by for the v4 player (the bridge makes those itself
    // after a pause: no reaction, no battle back)
    List<String> q = new ArrayList<>();
    Game w = new Game(g.scenario, new Random(0)); w.applyRecorded(Action.decode(h.get(0)));
    for (int i = 1; i < h.size(); i++) {
      Action x = Action.decode(h.get(i));
      Map<Side, List<Card>> before = new EnumMap<>(Side.class); for (Side s : Side.values()) before.put(s, new ArrayList<>(w.hand(s)));
      w.applyRecorded(Action.decode(h.get(i)));
      StringBuilder drew = new StringBuilder();
      for (Side s : new Side[] { ue == Side.TOP ? Side.BOTTOM : Side.TOP, ue }) { List<Card> got = new ArrayList<>(w.hand(s)); for (Card c : before.get(s)) got.remove(c); for (Card c : got) drew.append(drew.length() == 0 ? "#" : ",").append(c.name()); }
      if (g.stepActor(i) == ue) q.add(h.get(i) + drew);
      else if (x.type == Action.Type.RESPOND && x.arg(0) != null && (x.arg(0).equals("NONE") || x.arg(0).equals("STAND") || x.arg(0).startsWith("NO_"))) q.add("*" + h.get(i));
    }
    byte[] bytes = Files.readAllBytes(vlog);
    int steps = V4Log.read(bytes).events.size(), bad = 0, restated = 0; List<String> prev = new ArrayList<>();
    for (int cut = stride; ; cut += stride) {
      boolean last = cut >= steps; if (last) cut = steps;
      V4Log log = V4Log.read(bytes);
      log.events.subList(Math.min(cut, log.events.size()), log.events.size()).clear();
      V4Replay.Result res = V4Replay.live(log, code, text, ue, q);
      List<String> rh = res.history;
      int same = 1; while (same < rh.size() && same < h.size() && core(rh.get(same)).equals(core(h.get(same)))) same++;
      // a reading that takes back steps an earlier one sent (UE is then sent the whole game again)
      int keep = 0; while (keep < prev.size() && keep < rh.size() && core(prev.get(keep)).equals(core(rh.get(keep)))) keep++;
      if (keep < prev.size()) { restated++; System.out.println("  ~ cut " + cut + ": restated from " + keep + " (" + core(prev.get(keep)) + " -> " + (keep < rh.size() ? core(rh.get(keep)) : "-") + ")"); }
      prev = rh;
      // the UE player's own steps must all be as UE played them; the v4 player's may be read another way
      boolean ok = res.waiting == null || !res.waiting.equals("refused");
      if (!ok) bad++;
      if (!ok || last || Boolean.getBoolean("live.all"))
        System.out.println((ok ? "  " : "! ") + "cut " + cut + "/" + steps + ": read " + rh.size() + " of " + h.size() + ", queue " + res.queueUsed + "/" + q.size()
            + ", waiting " + res.waiting + (same < rh.size() ? ", differs from the UE game at " + same : ""));
      if (!ok || "refused".equals(res.waiting)) for (String n : res.notes) if (n.contains("bridge:")) System.out.println("     " + n);
      if (Integer.getInteger("live.dump", -1) == cut) {
        for (int i = 0; i < Math.max(rh.size(), Math.min(h.size(), rh.size() + 5)); i++) System.out.println("     " + i + " " + (i < rh.size() ? core(rh.get(i)) : "-") + "   UE[" + (i < h.size() ? g.stepActor(i) : null) + "] " + (i < h.size() ? core(h.get(i)) : "-"));
        for (String n : res.notes) System.out.println("     N " + n);
      }
      if (last) break;
    }
    System.out.println("LIVEREAD " + (bad == 0 ? "OK" : bad + " readings refused UE steps") + ", " + restated + " restated");
  }
}
