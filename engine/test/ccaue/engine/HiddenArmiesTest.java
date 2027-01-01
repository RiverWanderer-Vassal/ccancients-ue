// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.engine;

import ccue.engine.Fair;
import ccue.engine.Hands;
import ccue.engine.Side;
import java.nio.file.*;
import java.util.*;

/**
 * Hidden hands in the four-army game (JB21 Philippi, HiddenHands.ARMIES; 0.1.418): four computers, one an army, and two
 * stand-in dealers, one for each side's own deck (a service game each). Random games are played with each action made
 * by the computer of the army that answers, asking the dealers for what it needs (deals to an army's seat, cards shown,
 * cards given back, a card handed on to the partner in the trade); after every step all four computers must agree, each
 * must see its own army's hand as it is and no other army's card that has not been shown, and the stand-ins must match
 * the cards the dealers hold. The game replays, and replays with every card published.
 *
 * <p>Usage: HiddenArmiesTest games steps JB21.txt
 */
public final class HiddenArmiesTest {
  static int pass, fail;
  static void check(boolean ok, String what) { if (ok) pass++; else { fail++; if (fail < 40) System.out.println("FAIL: " + what); } }

  /** One side's deck at the service: its cards dealt to army seats, and handed on between them. */
  static final class Pile {
    final String gid; final int p; final List<String> pool; final Random r; int k, d;
    final Map<Integer, String[]> dealt = new HashMap<>();   // the service's k -> {card, salt, seat}
    final Set<Integer> held = new TreeSet<>();
    Pile(String gid, int p, List<String> deck, long seed) { this.gid = gid; this.p = p; pool = new ArrayList<>(deck); r = new Random(seed); }
    String deal(HiddenHands.NeedDeal n, Action a) {
      List<Hands.Slot> sl = new ArrayList<>(); String hash = Fair.actionHash(a.core());
      for (int i = 0; i < n.count; i++) {
        String c = pool.remove(r.nextInt(pool.size())); k++;
        String salt = Base64.getEncoder().encodeToString(Fair.sha((gid + "|" + k).getBytes())).substring(0, 22);
        dealt.put(k, new String[] { c, salt, n.seat }); held.add(k);
        sl.add(new Hands.Slot(k, Hands.fingerprint(Hands.context(Fair.SERVICE_MODULE, gid, k, n.seat), c, salt), null));
      }
      d++;
      return HiddenHands.dealText(d, n.seat, sl, HiddenHandsTest.sign(Hands.dealMessage(Fair.SERVICE_MODULE, gid, d, n.place, hash, n.seat, sl, n.used, n.back, n.rolls)));
    }
    String pass(HiddenHands.NeedPass n, Action a) {
      int kk = HiddenHands.serviceNumber(n.k); String[] x = dealt.get(kk);
      if (!x[2].equals(n.from)) throw new IllegalStateException("card " + kk + " is not " + n.from + "'s");
      x[2] = n.to;
      String fp = Hands.fingerprint(Hands.context(Fair.SERVICE_MODULE, gid, kk, n.to), x[0], x[1]), hash = Fair.actionHash(a.core());
      passes++;
      return HiddenHands.passText(n.to, new Hands.Slot(kk, fp, null), HiddenHandsTest.sign(Hands.passMessage(Fair.SERVICE_MODULE, gid, hash, n.from, n.to, kk, fp)));
    }
    String[] open(int kk, String seat) { String[] x = dealt.get(kk); return x != null && (seat == null || x[2].equals(seat)) ? new String[] { x[0], x[1] } : null; }
  }
  static int passes;
  static Pile[] piles;
  static Pile pileOf(String game) { return piles[0].gid.equals(game) ? piles[0] : piles[1]; }
  static String[] open(int k, String seat) { return piles[HiddenHands.pileOf(k)].open(HiddenHands.serviceNumber(k), seat); }

  static Action play(Game actor, List<Game> others, Action a) {
    HiddenHands.prepare(actor, a);
    for (int tries = 0; ; tries++) {
      if (tries > 60) throw new IllegalStateException("too many tries: " + a);
      try { actor.applyRecorded(a); break; }
      catch (HiddenHands.NeedDeal n) { a.withDeal(pileOf(n.game).deal(n, a)); }
      catch (HiddenHands.NeedPass n) { a.withDeal(pileOf(n.game).pass(n, a)); }
      catch (HiddenHands.NeedReveal n) {
        if (!HiddenHands.revealOwn(actor, a, n)) for (int i = 0; i < n.ks.size(); i++) { int k = n.ks.get(i); if (actor.hh.opener.apply(k) == null) { String[] o = open(k, null); pileOf(n.games.get(i)).held.remove(HiddenHands.serviceNumber(k)); a.withReveal(HiddenHands.revealText(k, o[0], o[1])); } }
      }
      catch (HiddenHands.NeedBack n) {
        Pile pl = pileOf(n.game); StringBuilder b = new StringBuilder();
        for (String[] c : n.cards) { int kk = HiddenHands.serviceNumber(Integer.parseInt(c[0])); String[] x = pl.dealt.get(kk); if (!x[0].equals(c[1]) || !x[1].equals(c[2])) throw new IllegalStateException("give back mismatch"); pl.pool.add(c[1]); if (b.length() > 0) b.append(','); b.append(c[0]); }
        a.withBack(b.toString());
      }
      catch (IllegalArgumentException e) { if (a.hiddenParts()) System.out.println("REFUSED with hidden parts: " + a + " : " + e.getMessage() + " at " + actor.decision); throw e; }
    }
    for (String r : a.hiddenReveals()) { int k = Integer.parseInt(r.split("!")[0]); piles[HiddenHands.pileOf(k)].held.remove(HiddenHands.serviceNumber(k)); }
    for (Game o : others) o.applyRecorded(Action.decode(a.encode()));
    return a;
  }

  static String state(Game g) {
    StringBuilder b = new StringBuilder(HiddenHandsTest.state(g));
    if (g.allies != null) for (String a : g.allies.armies()) b.append(a).append(':').append(g.allies.hands.get(a)).append('\n');
    b.append(g.deckTop.size()).append('/').append(g.deck.size());
    return b.toString();
  }

  public static void main(String[] args) throws Exception {
    Fair.SERVICE_MODULE = "CCAue";
    int games = Integer.parseInt(args[0]), steps = Integer.parseInt(args[1]);
    String t = new String(Files.readAllBytes(Paths.get(args[2])), "UTF-8");
    int played = 0, actions = 0, trades = 0, published = 0;
    for (int gi = 0; gi < games; gi++) {
      long seed = 7919L * gi + 21;
      String gid = String.format("%016x", seed & 0xffffffffffffL), gid2 = String.format("%016x", (seed * 31 + 5) & 0xffffffffffffL);
      Set<String> opts = new TreeSet<>(Arrays.asList("DICE:" + gid, HiddenHands.OPTION, HiddenHands.DECK1, HiddenHands.RULES, HiddenHands.MORE, HiddenHands.EPIC, Game.EPIC_RULES, "PLAYERS:4", Allies.OPTION, HiddenHands.ARMIES, HiddenHands.COUNTS, HiddenHands.PILE2 + gid2));
      { Set<String> po = new TreeSet<>(opts); po.remove(HiddenHands.OPTION); Game probe = new Game(Scenario.parse(t)); probe.start(po); check(HiddenHands.supported(probe), "four-army game supported"); check(!HiddenHands.supported(probeWithout(t, po)), "not supported without " + HiddenHands.ARMIES);
        Map<String, Integer> reg = new TreeMap<>(), mk = new TreeMap<>();
        for (String c : HiddenHands.deckOf(Scenario.parse(t), opts)) reg.merge(c, 1, Integer::sum);
        for (Map.Entry<Card, Integer> e : probe.makeup().entrySet()) mk.put(e.getKey().name(), e.getValue());
        check(reg.equals(mk), "each pile is a side's deck " + mk + " (registered " + reg + ")");
        check(HiddenHands.cardRules(Scenario.parse(t), opts) == null, "no card rules registered (the four-army game gives no start card)"); }
      List<String> deck = HiddenHands.deckOf(Scenario.parse(t), opts);
      piles = new Pile[] { new Pile(gid, 0, deck, seed), new Pile(gid2, 1, deck, seed + 7) };
      opts.add(HiddenHands.PROOF);
      Map<String, Game> by = new LinkedHashMap<>();
      Game first = new Game(Scenario.parse(t), new Random(seed));
      String w = "JB21 game " + gi;
      Random r = new Random(seed);
      try {
        Action start = Game.startAction(opts);
        // the start is made by the host, who holds an army; the others apply it as recorded
        first.hiddenViewSeat(k -> open(k, "Brutus"), "Brutus", false);
        by.put("Brutus", first);
        for (String army : new String[] { "Cassius", "Antony", "Octavian" }) { final String a = army; Game g = new Game(Scenario.parse(t), new Random(seed + army.hashCode())); g.hiddenViewSeat(k -> open(k, a), a, false); by.put(army, g); }
        play(first, others(by, first), start);
        check(first.hiddenHands() && first.hiddenArmies(), w + ": hidden hands on, one seat an army");
        check(first.allies != null && first.allies.armies().size() == 4, w + ": four armies");
        int n = 0, refused = 0;
        for (; n < steps && first.phase() != Game.Phase.OVER; n++) {
          Decision d = first.decision;
          if (d == null || d.side == null) break;
          String army = first.allies.deciding(first, d); if (army == null) army = first.allies.pointed.get(d.side); if (army == null) army = first.allies.seatArmy(d.side, 0);
          Game me = by.get(army);
          Action a = HiddenHandsTest.choose(me, me.decision(), r);
          if (a == null) break;
          boolean trade = d.kind == Decision.Kind.ALLY && (first.allies.stage == 1 || first.allies.stage == 2) && a.type == Action.Type.CHOOSE_CARD;
          Action sent;
          try { sent = play(me, others(by, me), a); }
          catch (IllegalArgumentException e) { if (e instanceof HiddenHands.Need) throw e; n--; if (++refused > 3000) throw new IllegalStateException("stuck at " + d + ": " + e.getMessage()); continue; }
          actions++; if (trade) trades++;
          String s0 = state(first);
          for (Game g : by.values()) if (g != first) { String s1 = state(g); check(s0.equals(s1), w + " step " + n + ": all four computers agree" + (s0.equals(s1) ? "" : "\n A " + s0 + "\n B " + s1 + "\n last " + sent)); }
          for (Map.Entry<String, Game> e : by.entrySet()) {
            Game g = e.getValue();
            for (String other : g.allies.armies()) for (Card c : g.allies.hands.get(other)) {
              Card seen = g.seen(c);
              if (other.equals(e.getKey())) check(!seen.isHidden(), w + " step " + n + ": " + e.getKey() + " sees its own hand as it is");
              else check(seen.isHidden() == c.isHidden(), w + " step " + n + ": " + e.getKey() + " does not see " + other + "'s cards");
            }
          }
          int held = 0; for (String x : first.allies.armies()) for (Card c : first.allies.hands.get(x)) if (c.isHidden()) held++;
          if (first.epic != null) for (Card c : first.epic.drawn) if (c.isHidden()) held++;
          for (Card c : first.discard) check(!c.isHidden(), w + " step " + n + ": no face-down card in the discard pile after " + sent);
          check(held == piles[0].held.size() + piles[1].held.size(), w + " step " + n + ": stand-ins " + held + " = cards held at the two piles " + piles[0].held.size() + "+" + piles[1].held.size() + " after " + sent);
          for (String x : first.allies.armies()) for (Card c : first.allies.hands.get(x)) if (c.isHidden()) { int k = first.hh.live.get(c); check(x.equals(first.hh.owner.get(k)) && HiddenHands.pileOf(k) == (first.allies.side(x) == Side.TOP ? 1 : 0), w + " step " + n + ": " + x + "'s card from its side's pile"); }
        }
        Game re = Game.replay(Scenario.parse(t), first.encodedHistory());
        check(state(re).equals(state(first)), w + ": replays to the same game");
        Game pub = Game.replayHiddenSeat(Scenario.parse(t), first.encodedHistory(), k -> open(k, null), null, true);
        int left = 0; for (String x : pub.allies.armies()) for (Card c : pub.allies.hand(x)) if (pub.seen(c).isHidden()) left++;
        check(left == 0, w + ": published, no stand-in left (" + left + ")");
        if (first.phase() == Game.Phase.OVER) {
        Map<Integer, String[]> all = new TreeMap<>();
        for (Pile pl : piles) for (Map.Entry<Integer, String[]> e : pl.dealt.entrySet()) all.put(pl.p * HiddenHands.PILE + e.getKey(), new String[] { e.getValue()[0], e.getValue()[1] });
        Action pa = new Action(Action.Type.NOTE, HiddenHands.PUBLISH, "TOP", HiddenHands.publishText(all));
        first.apply(pa); for (Game g : others(by, first)) g.applyRecorded(Action.decode(pa.encode()));
        boolean allShown = true; for (Game g : by.values()) for (String x : g.allies.armies()) for (Card c : g.allies.hands.get(x)) allShown &= !c.isHidden();
        check(first.hiddenPublished() && allShown, w + ": published on every computer, every card shown");
        Game rp = Game.replay(Scenario.parse(t), first.encodedHistory());
        check(rp.hiddenPublished() && state(rp).equals(state(first)), w + ": the published game replays from its own history");
        published++; }
        played++;
        System.out.println(w + ": " + n + " steps" + (first.phase() == Game.Phase.OVER ? ", game over" : "") + ", turn " + first.turn);
      } catch (RuntimeException e) { check(false, w + ": " + e); e.printStackTrace(System.out); }
    }
    System.out.println(played + " games (" + published + " to the end, published), " + actions + " actions, " + trades + " trade steps, " + passes + " cards handed on");
    check(passes > 0 || steps < 400, "cards were handed on in the trade");
    System.out.println(fail == 0 ? "HiddenArmiesTest ALL OK (" + pass + ")" : "HiddenArmiesTest FAILURES: " + fail);
    if (fail > 0) System.exit(1);
  }
  static List<Game> others(Map<String, Game> by, Game me) { List<Game> l = new ArrayList<>(by.values()); l.remove(me); return l; }
  static Game probeWithout(String t, Set<String> opts) { Set<String> o = new TreeSet<>(opts); o.remove(HiddenHands.ARMIES); Game g = new Game(Scenario.parse(t)); g.start(o); return g; }
}
