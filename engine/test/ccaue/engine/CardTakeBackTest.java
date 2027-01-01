// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.engine;

import ccue.engine.Fair;
import ccue.engine.Hands;
import ccue.engine.Side;
import java.nio.file.*;
import java.util.*;

/**
 * Back and Reset take back a Command card play (core v0.234.0 and v0.237.0; Mark, 1 Jan 2027, 11:35: "when in non-touch
 * play mode, it should be possible to reset/back to undo a card play"; 12:01: "a played card is revealed. However, that
 * should not stop the card from being taken back to hand and hidden again!").
 * <ul>
 * <li>Open hands: every card of the opening hand of each battle given is played in turn; a play that drew or rolled
 * stays, every other one can be taken back, and the game taken back is the one before the play with the card in the
 * hand.</li>
 * <li>Hidden hands, two computers and the stand-in dealer (HiddenHandsTest.Dealer): a card play is taken back (each
 * computer replays with its own view), it is a stand-in again on the other computer, another card is played, then the
 * first later, with no refusal and the same game on both.</li>
 * </ul>
 * Run: java ... ccaue.engine.CardTakeBackTest games scenario files... (games: hidden-hands games a battle)
 */
public class CardTakeBackTest {
  static int pass, fail;
  static void check(boolean ok, String what) { if (ok) pass++; else { fail++; if (fail < 40) System.out.println("FAIL: " + what); } }

  public static void main(String[] args) throws Exception {
    Fair.SERVICE_MODULE = "CCAue";
    int games = Integer.parseInt(args[0]);
    int plays = 0, back = 0, stays = 0, hiddenGames = 0;
    for (int ai = 1; ai < args.length; ai++) {
      String t = new String(Files.readAllBytes(Paths.get(args[ai])), "UTF-8");
      String code = Scenario.parse(t).code;
      // ---- open hands
      Game g = new Game(Scenario.parse(t), new Random(1)); g.start();
      Decision d = g.decision();
      if (d != null && d.kind == Decision.Kind.PLAY_CARD && d.side != null) {
        Side s = d.side; List<String> h0 = g.encodedHistory(); int n0 = h0.size();
        for (Card c : new LinkedHashSet<>(d.cards)) {
          Game p = Game.replay(Scenario.parse(t), h0, new Random(2));
          try { p.apply(new Action(Action.Type.PLAY_CARD, c.name())); } catch (IllegalArgumentException e) { continue; }   // (a card that needs more: Epic ways)
          plays++;
          boolean can = p.undoLimit(s) <= n0, revealed = p.stepRevealed(n0);
          check(can == !revealed, code + " " + c + ": Back allowed exactly when nothing was drawn or rolled");
          if (can) {
            back++;
            Game r = Game.replay(Scenario.parse(t), p.encodedHistory().subList(0, n0), new Random(3));
            check(r.hand(s).contains(c) && r.hand(s).equals(g.hand(s)), code + " " + c + ": taken back, the card is in the hand again");
            check(r.decision() != null && r.decision().kind == Decision.Kind.PLAY_CARD && r.decision().side == s, code + " " + c + ": taken back, back to the card play");
          } else stays++;
        }
      }
      // ---- hidden hands, two computers
      for (int gi = 0; gi < games; gi++) if (hidden(t, code, gi)) hiddenGames++;
    }
    System.out.println(plays + " opening card plays (open hands): " + back + " can be taken back, " + stays + " drew or rolled and stay; " + hiddenGames + " hidden-hands games with a play taken back");
    check(back > 0, "some card play could be taken back");
    System.out.println(fail == 0 ? "CardTakeBackTest ALL OK (" + pass + ")" : "CardTakeBackTest FAILURES: " + fail);
    if (fail > 0) System.exit(1);
  }

  /** One hidden-hands game: the first side to play a card plays one, takes it back, plays another, then the first later. */
  static boolean hidden(String t, String code, int gi) {
    long seed = 7000L * gi + code.hashCode();
    String gid = String.format("%016x", seed & 0xffffffffffffL);
    Set<String> opts = new TreeSet<>(Arrays.asList("DICE:" + gid, HiddenHands.OPTION, HiddenHands.DECK1, HiddenHands.RULES, HiddenHands.MORE, HiddenHands.DAYS));
    { Game probe = new Game(Scenario.parse(t)); probe.start(new TreeSet<>(Arrays.asList(HiddenHands.RULES, HiddenHands.MORE, HiddenHands.DAYS))); if (!HiddenHands.supported(probe) || probe.board.isEpic()) return false; }
    Hands.Rules rules = HiddenHands.cardRules(Scenario.parse(t), opts);
    HiddenHandsTest.Dealer dl = new HiddenHandsTest.Dealer(gid, HiddenHands.deckOf(Scenario.parse(t), opts), seed, rules);
    opts.add(HiddenHands.PROOF);
    Game A = new Game(Scenario.parse(t), new Random(seed)), B = new Game(Scenario.parse(t), new Random(seed + 1));
    A.hiddenView(k -> dl.open(k, Side.TOP), Side.TOP, false); B.hiddenView(k -> dl.open(k, Side.BOTTOM), Side.BOTTOM, false);
    String w = code + " hidden game " + gi;
    Random r = new Random(seed);
    try {
      HiddenHandsTest.play(A, B, dl, dl.start(opts));
      // to the first card play
      for (int i = 0; i < 400 && A.phase() != Game.Phase.OVER; i++) {
        Decision d = A.decision(); if (d == null || d.side == null) return false;
        if (d.kind == Decision.Kind.PLAY_CARD) break;
        Game me = d.side == Side.TOP ? A : B; Action a = HiddenHandsTest.choose(me, d, r); if (a == null) return false;
        try { HiddenHandsTest.play(me, me == A ? B : A, dl, a); } catch (IllegalArgumentException e) { if (e instanceof HiddenHands.Need) throw e; }
      }
      Decision d = A.decision(); if (d == null || d.kind != Decision.Kind.PLAY_CARD) return false;
      Side s = d.side; Game me = s == Side.TOP ? A : B, them = me == A ? B : A;
      List<Card> mine = new ArrayList<>(me.hand(s)); int hiddenBefore = HiddenHandsTest.standIns(them, s), n0 = me.encodedHistory().size();
      Card first = null, second = null;
      for (Card c : mine) { if (first == null) first = c; else if (second == null && c != first) second = c; }
      if (first == null || second == null) return false;
      Action sent = HiddenHandsTest.play(me, them, dl, new Action(Action.Type.PLAY_CARD, first.name()));
      boolean dealt = !sent.hiddenDeals().isEmpty() || sent.hiddenBack() != null;
      if (dealt) return false;   // (a play that drew at once: it stays, as with open hands)
      check(sent.onlyPlayedCardShown(), w + ": the play shows only its own card (" + sent + ")");
      boolean rolled = me.stepRevealed(n0);
      if (rolled) return false;
      check(me.undoLimit(s) <= n0 && them.undoLimit(s) <= n0, w + ": Back allowed after the play, on both computers");
      // take it back: each computer replays without the step, with its own view; the dealer was never told of the play
      int k = Integer.parseInt(sent.hiddenReveals().get(0).split("!")[0]); dl.held.add(k);
      List<String> h = me.encodedHistory().subList(0, n0);
      Side ts = s.other();
      Game me2 = Game.replayHidden(Scenario.parse(t), h, kk -> dl.open(kk, s), s, false);
      Game them2 = Game.replayHidden(Scenario.parse(t), h, kk -> dl.open(kk, ts), ts, false);
      check(me2.hand(s).contains(first) && me2.hand(s).size() == mine.size(), w + ": taken back, " + first + " is in the player's hand again");
      check(HiddenHandsTest.standIns(them2, s) == hiddenBefore && !them2.hand(s).contains(first) || Collections.frequency(mine, first) > 1, w + ": taken back, a stand-in again on the other computer");
      check(HiddenHandsTest.state(me2).equals(HiddenHandsTest.state(them2)), w + ": taken back, both computers agree");
      // another card now, the first later
      Game ma = s == Side.TOP ? me2 : them2, mb = ma == me2 ? them2 : me2;   // A and B again: TOP and BOTTOM
      Game mm = s == Side.TOP ? ma : mb, mt = mm == ma ? mb : ma;
      HiddenHandsTest.play(mm, mt, dl, new Action(Action.Type.PLAY_CARD, second.name()));
      boolean playedFirst = false;
      for (int i = 0; i < 600 && ma.phase() != Game.Phase.OVER && !playedFirst; i++) {
        Decision e = ma.decision(); if (e == null || e.side == null) break;
        Game who = e.side == Side.TOP ? ma : mb, other = who == ma ? mb : ma;
        Action a;
        if (e.kind == Decision.Kind.PLAY_CARD && e.side == s && who.hand(s).contains(first)) { a = new Action(Action.Type.PLAY_CARD, first.name()); playedFirst = true; }
        else a = HiddenHandsTest.choose(who, e, r);
        if (a == null) break;
        try { HiddenHandsTest.play(who, other, dl, a); }
        catch (IllegalArgumentException x) { if (x instanceof HiddenHands.Need) throw x; check(!playedFirst, w + ": the card taken back is played later with no refusal: " + x.getMessage()); playedFirst = false; }
        check(HiddenHandsTest.state(ma).equals(HiddenHandsTest.state(mb)), w + " step " + i + ": both computers agree");
      }
      check(playedFirst, w + ": " + first + " played later");
      Game re = Game.replay(Scenario.parse(t), ma.encodedHistory());
      check(HiddenHandsTest.state(re).equals(HiddenHandsTest.state(ma)), w + ": replays to the same game");
      System.out.println(w + ": " + first + " taken back, " + second + " played, " + first + " played later");
      return true;
    } catch (RuntimeException e) { check(false, w + ": " + e); e.printStackTrace(System.out); return false; }
  }
}
