// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.engine;
import ccue.engine.Side;

import java.nio.file.*;
import java.util.*;

/**
 * A scenario's own four-player game (Allies; JB21 Philippi with PLAYERS:4 and FOUR_ARMIES): the four hands, the joint turn,
 * the trade, the loans, the discard, the scores, the seats, game copies, and the old four-player games left as they were.
 *
 *   java -cp <classes> ccaue.engine.AlliesTest [path to JB21.txt]
 */
public final class AlliesTest {
  static int bad, ok;
  static void yes(String what, boolean b) { if (b) ok++; else { bad++; System.out.println("FAIL: " + what); } }

  public static void main(String[] a) throws Exception {
    String text = new String(Files.readAllBytes(Paths.get(a.length > 0 ? a[0] : "engine/src/ccaue/scenarios/JB21.txt")), "UTF-8");
    Scenario sc = Scenario.parse(text);
    Random r = new Random(7);

    Game old = new Game(sc, new Random(1)); old.start(new TreeSet<>(Arrays.asList("PLAYERS:4")));
    yes("a four-player game without FOUR_ARMIES (started before 0.1.407) keeps Epic team play", old.allies == null);

    Game g = new Game(sc, r); g.start(new TreeSet<>(Arrays.asList("PLAYERS:4", Allies.OPTION)));
    Allies al = g.allies;
    yes("FOUR_ARMIES with four players plays the scenario's four-player game", al != null);
    yes("four armies, each side's in seat order", al.armies(Side.TOP).equals(Arrays.asList("Brutus", "Cassius")) && al.armies(Side.BOTTOM).equals(Arrays.asList("Antony", "Octavian")));
    yes("hands of 5, 5, 6 and 4 cards", al.hand("Brutus").size() == 5 && al.hand("Cassius").size() == 5 && al.hand("Antony").size() == 6 && al.hand("Octavian").size() == 4);
    int all = 0; for (int n : g.makeupAll().values()) all += n;
    Map<Card, Integer> m = g.makeup();
    yes("each side's deck loses the Out Flanked and Coordinated Attack cards", !m.containsKey(Card.OUT_FLANKED) && !m.containsKey(Card.COORDINATED_ATTACK));
    yes("each side's hands come from its own deck", g.deckTop.size() + 10 == all / 2 && g.deck.size() + 10 == all / 2);
    yes("no hidden hands (Epic, side decks, four hands)", !HiddenHands.supported(g));

    // through the set-up to the first card
    RandomPlayer rp = new RandomPlayer(r);
    for (int i = 0; i < 5000 && g.decision() != null && g.decision().kind != Decision.Kind.EPIC_PLAY; i++) g.apply(rp.choose(g));
    Decision d = g.decision();
    yes("the first card: the Triumvirs, one of their two players after the die roll", d.kind == Decision.Kind.EPIC_PLAY && d.side == Side.BOTTOM && al.armies(Side.BOTTOM).contains(al.acting()) && g.log().stream().anyMatch(l -> l.contains("plays first")));
    String first = al.acting(), second = al.partner(first);
    yes("the card player's seat answers (O: the side's first army, L: its second)", Seats.forDecision(g, d).equals(String.valueOf(al.seat(first))) && al.seat("Antony") == 'O' && al.seat("Octavian") == 'L');
    yes("his own hand is the side's for the card rules", g.hands.get(Side.BOTTOM) == al.hands.get(first) && d.cards.stream().allMatch(c -> al.hand(first).contains(c)));
    yes("no discard of three in the side's first three joint turns", !d.options.contains("DISCARD3"));
    GameCopy.of(g);
    Game cp = GameCopy.of(g);
    yes("a game copy keeps each side's hand the army's own", cp != null && cp.allies != null && cp.hands.get(Side.BOTTOM) == cp.allies.hands.get(first) && cp.allies.hand(first).equals(al.hand(first)));

    // a section card: only his own army's units are offered
    Card c = null; String play = null;
    for (Card x : d.cards) for (String p : g.epic.plays(g, x)) if (p.startsWith("F:") && x.section() && c == null) { c = x; play = p; }
    if (c == null) { c = d.cards.get(0); play = g.epic.plays(g, c).get(0); }
    g.apply(new Action(Action.Type.PLAY_CARD, c.name(), play));
    boolean own = true, offered = false;
    if (g.decision().kind == Decision.Kind.ORDER) for (int id : g.decision().pieces) { offered = true; own &= first.equals(al.armyOf(g.piece(id))); }
    for (Piece p : g.pieces()) if (!p.gone && p.hex != null && p.side == Side.BOTTOM && second.equals(al.armyOf(p))) own &= !Orders.cardTakes(g, p) && !Orders.canAdd(g, p);
    yes("a card orders units of the card player's army only", own);
    yes("one card each: no second card for the same player", g.epic.issues.size() == 1);
    yes("the card is out of his hand until the joint turn's end", al.hand(first).size() == al.handSize(first) - 1);
    // on to the partner's card
    for (int i = 0; i < 5000 && first.equals(al.acting()) && g.phase() != Game.Phase.OVER; i++) g.apply(rp.choose(g));
    yes("then the partner plays his card", second.equals(al.acting()) && g.decision().kind == Decision.Kind.EPIC_PLAY && g.decision().side == Side.BOTTOM && Seats.forDecision(g, g.decision()).equals(String.valueOf(al.seat(second))));
    yes("the first player's hand is not filled again yet", al.hand(first).size() <= al.handSize(first) - 1);
    for (int i = 0; i < 5000 && g.decision().kind != Decision.Kind.ALLY && g.phase() != Game.Phase.OVER; i++) g.apply(rp.choose(g));
    d = g.decision();
    yes("the joint turn's end: both draw back up to their hands, then the trade is offered to either", d.kind == Decision.Kind.ALLY && d.options.contains("GIVE:Antony") && d.options.contains("GIVE:Octavian") && d.canDecline
        && al.hand("Antony").size() == 6 && al.hand("Octavian").size() == 4 && Seats.forDecision(g, d).equals("OL"));
    yes("the side's cards issued in the joint turn are what Counter Attack copies next", g.epic.lastIssues.get(Side.BOTTOM).size() >= 1);
    g.apply(new Action(Action.Type.CHOOSE_CARD, "GIVE:Octavian"));
    yes("the giver chooses from his own hand, at his own seat", g.decision().cards.equals(al.hand("Octavian")) && Seats.forDecision(g, g.decision()).equals("L"));
    Card give = al.hand("Octavian").get(0);
    List<Card> antBefore = new ArrayList<>(al.hand("Antony"));
    g.apply(new Action(Action.Type.CHOOSE_CARD, give.name()));
    yes("the partner gives one back, at his own seat", al.hand("Antony").size() == 7 && Seats.forDecision(g, g.decision()).equals("O") && !g.decision().canDecline);
    Card back = g.decision().cards.get(0);
    g.apply(new Action(Action.Type.CHOOSE_CARD, back.name()));
    yes("one card for one: the hands keep their sizes", al.hand("Antony").size() == 6 && al.hand("Octavian").size() == 4 && al.hand("Octavian").contains(back) && al.hand("Antony").contains(give));
    yes("the log names no card of the trade", g.log().stream().noneMatch(l -> (l.contains("gives") && (l.contains(Text.EN.card(give)) || l.contains(Text.EN.card(back))))));
    boolean noLog = antBefore.size() == 6;
    for (int i = 0; i < 200 && g.decision().kind == Decision.Kind.ALLY; i++) g.apply(new Action(Action.Type.DECLINE));
    yes("then the other side's joint turn", noLog && g.active == Side.TOP && g.decision().kind == Decision.Kind.EPIC_PLAY && al.armies(Side.TOP).contains(al.acting()));

    // lending: a unit in the Center next to the partner's unit, with no leader
    Piece lend = null;
    outer:
    for (Piece v : g.pieces()) {
      if (v.gone || v.hex == null || v.isLeader() || v.side != Side.TOP || !"Cassius".equals(al.armyOf(v))) continue;
      for (Board.Hex h : g.board.neighbours(v.hex)) {
        if (g.occupied(h) || g.leaderAt(h) != null || !g.board.flanks(h, Side.TOP).contains(Board.Flank.CENTER) || g.board.impassable(h)) continue;
        for (Piece u : g.pieces()) if (!u.gone && u.hex != null && !u.isLeader() && u.side == Side.TOP && "Brutus".equals(al.armyOf(u)) && g.leaderAt(u.hex) == null) { u.hex = h; lend = u; break outer; }
      }
    }
    yes("a unit to lend was found", lend != null && al.lendable(g).contains(lend));
    al.stage = 3; al.lent = 0;
    g.decision = g.dec(Decision.Kind.ALLY, Side.TOP, "prompt.allyLend", Side.TOP, 2); g.decision.pieces.add(lend.id); g.decision.canDecline = true;
    yes("the lender's seat may lend it, not his partner's", Seats.pieceOk(g, g.decision, lend, "O") && !Seats.pieceOk(g, g.decision, lend, "L"));
    al.accept(g, new Action(Action.Type.SELECT_PIECE, "" + lend.id));
    yes("a lent unit joins the partner's army for the rest of the game", "Cassius".equals(al.armyOf(lend)) && "Brutus".equals(al.scorer(lend)));
    yes("and the partner's player now acts for it", Seats.ofPiece(g, lend).equals("L"));
    al.striker = lend.id; int bw = al.won("Brutus"), cw = al.won("Cassius");
    al.credit(g, Side.TOP);
    yes("a lent unit's banners are scored for the player who lent it", al.won("Brutus") == bw + 1 && al.won("Cassius") == cw);
    g.active = Side.TOP; al.acting = "Cassius"; al.striker = 0; al.credit(g, Side.TOP);
    yes("a banner won with no unit striking: the army whose card it is", al.won("Cassius") == cw + 1 && al.won("Brutus") == bw + 1);

    // the discard of three
    g.active = Side.TOP; al.stage = -1; al.acting = "Brutus"; g.sideTurns.put(Side.TOP, 3); al.lastDiscard.remove("Brutus"); al.point(g, Side.TOP, "Brutus");
    g.decision = null; g.epic.issues.clear(); g.epic.playDecision(g);
    yes("from the side's fourth joint turn a player may discard three instead of a card", g.decision().options.contains("DISCARD3"));
    String dis = al.acting(); List<Card> h0 = new ArrayList<>(al.hand(dis));
    g.apply(new Action(Action.Type.CHOOSE_CARD, "DISCARD3"));
    for (int i = 0; i < 3; i++) g.apply(new Action(Action.Type.CHOOSE_CARD, g.decision().cards.get(0).name()));
    yes("three discarded, three drawn, and his turn is over", al.hand(dis).size() == h0.size() && al.discardsLeft(dis) == 2 && (!dis.equals(al.acting()) || g.decision().kind == Decision.Kind.ALLY));
    g.sideTurns.put(Side.TOP, 4);
    String was = al.acting; al.acting = dis;
    yes("never two joint turns running", !al.canDiscard(g));
    g.sideTurns.put(Side.TOP, 5);
    yes("again the joint turn after", al.canDiscard(g));
    for (Piece p : g.pieces()) if (p.isLeader() && dis.equals(p.name)) p.gone = true;
    yes("never while his own leader is off the battlefield", !al.canDiscard(g));
    al.acting = was;

    // the result
    g.winner = Side.BOTTOM;
    yes("the winning side's players score 2 more; a player whose leader was lost 2 fewer", al.total(g, "Antony") == al.won("Antony") + 2 && al.total(g, dis) == al.won(dis) - 2 && al.leaderLost(g, dis));
    List<String> w = al.winners(g); int best = Integer.MIN_VALUE; for (String x : al.armies()) best = Math.max(best, al.total(g, x));
    yes("the highest total wins", !w.isEmpty() && al.total(g, w.get(0)) == best);

    System.out.println("AlliesTest: " + ok + " passed");
    if (bad == 0) System.out.println("ALL OK"); else { System.out.println(bad + " FAILED"); System.exit(1); }
  }
}
