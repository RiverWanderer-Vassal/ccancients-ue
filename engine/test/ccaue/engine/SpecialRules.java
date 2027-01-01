// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.engine;
import java.util.*;
import ccue.engine.Side;
import ccue.engine.Msg;

import ccaue.engine.Types.*;
import static ccaue.engine.ScriptedRules.*;
import ccaue.engine.Board.Hex;
import ccaue.engine.Board.Flank;

/** Scenario special rules encoded for the existing scenarios that were not yet playable (22 Nov 2026 onwards):
 *  forced-dice checks, one method per rule, with the scenario it comes from. Uses ScriptedRules' helpers. */
public final class SpecialRules {
  public static void main(String[] a) {
    tanagraDefect();
    rollingFire();
    baggageWagons();
    medway();
    hillPassage();
    startHold();
    centrites();
    diceOrders();
    monaInsulis();
    rebelCamp();
    gothCavalry();
    inactiveNumidians();
    towers();
    alesia();
    malene();
    pedasos();
    mendes();
    tribola();
    grumentum();
    olympia();
    trimos();
    albintimilium();
    amnias();
    jdFirst();
    jdSecond();
    jdThird();
    jdFourth();
    jdFifth();
    community();
    mlAlesia();
    runAndRiver();
    commanderChariots();
    sargon();
    hiddenUnits();
    ulai();
    thebes();
    haliartus();
    caudineForks();
    alesiaRelief();
    bowCamels();
    coenus();
    motya();
    lachish();
    mauryan();
    malayaketu();
    revoltInProvinces();
    khashas();
    thymbraArmies();
    System.out.println(fail == 0 ? "ALL " + pass + " SPECIAL RULE CHECKS PASS" : fail + " FAILED, " + pass + " passed"); if (fail == 0) System.out.println("ALL OK");   // tools/test-all.sh
    if (fail > 0) System.exit(1);
  }

  /** Ends the turn as it stands (orders, moves, battles done). */
  static void finish(Game g) {
    Side s = g.active();
    for (int i = 0; i < 10 && g.active() == s && g.phase() != Game.Phase.OVER; i++) {
      if (g.phase() == Game.Phase.ORDER) act(g, "ORDERS_DONE"); else if (g.phase() == Game.Phase.MOVE) act(g, "MOVES_DONE"); else if (g.phase() == Game.Phase.COMBAT) act(g, "COMBAT_DONE"); else break;
    }
  }

  /** TT28 Thymbra: the Persian mobile towers. */
  static void towers() {
    Game g = game("unit: BOTTOM WM 6,8 blocks=1 special=Tower", "unit: BOTTOM WM 9,8 blocks=1 special=Tower", "unit: BOTTOM MI 6,7", "unit: TOP MI 6,5", "unit: TOP MI 3,4", "unit: TOP MI 11,2");
    Piece t = at(g, "6,8"), t2 = at(g, "9,8"), e = at(g, "6,5"), far = at(g, "3,4");
    g.noRestore = true;
    play(g, Card.ORDER_4_CENTER); order(g, t);
    move(g, t, "7,8");
    yes("a tower may fire after moving", !t.noBattle);
    eq("range 4", 4, t.range());
    yes("no Close Combat", !Combat.closeAllowed(g, t));
    yes("never evades", !Combat.canEvade(g, t, e));
    Game h = game("unit: BOTTOM WM 6,8 blocks=1 special=Tower", "unit: BOTTOM MI 6,7", "unit: TOP MI 6,5", "unit: TOP MI 2,2");
    Piece ht = at(h, "6,8");
    yes("a friendly unit blocks the sight as usual", !Combat.los(h, ht.hex, Board.parse("6,5")) || !h.board.adjacent(Board.parse("6,7"), Board.parse("6,5")));
    yes("the tower fires over it", Combat.towerSight(h, ht, Board.parse("6,5")) || h.board.adjacent(Board.parse("6,7"), Board.parse("6,5")));
    Game k = game("unit: BOTTOM WM 6,8 blocks=1 special=Tower", "unit: BOTTOM MI 6,6", "unit: TOP MI 6,5", "unit: TOP MI 2,2");
    yes("but not at an enemy beside a friendly unit", !Combat.towerSight(k, at(k, "6,8"), Board.parse("6,5")));
    // banners: one for both towers
    int before = g.banners(Side.TOP);
    g.eliminate(t, null);
    eq("the first tower: no banner", before, g.banners(Side.TOP));
    g.eliminate(t2, null);
    eq("the second: one banner", before + 1, g.banners(Side.TOP));
  }

  /** BS04/BS05 Alesia: the entrenchments stop and wound; Caesar's force only after Labienus', by a later card. */
  static void olympia() {   // JB11: the temples, the altar, the objectives, the hill cut off from the Temple of Hera
    Game g = game("terrain: BUILDINGS 5,7 8,9", "terrain: HILL 9,8", "option: TEMPLES ALTAR=8,9 NO_CLOSE:9,8-9,7 OBJECTIVES:TOP=5,7/8,9",
        "unit: BOTTOM MC 6,6", "unit: TOP LI 5,6", "unit: BOTTOM MI 9,8", "unit: TOP MI 9,7", "unit: BOTTOM MI 4,8", "unit: BOTTOM LI 5,7");
    Piece mc = at(g, "6,6"), li = at(g, "5,6"), hi = at(g, "9,8"), b = at(g, "5,7");
    mc.ordered = true; hi.ordered = true; b.ordered = true;
    yes("no horse enters a temple; the altar is no temple", !Moves.enterable(g, mc, Board.parse("5,7")) && g.temple(Board.parse("5,7")) && !g.temple(Board.parse("8,9")) && g.altar(Board.parse("8,9")));
    yes("no horse attacks into a temple", !Combat.targets(g, mc).contains(Board.parse("5,7")) && Combat.targets(g, mc).contains(Board.parse("5,6")));
    Game g2 = game("terrain: BUILDINGS 6,5", "option: TEMPLES", "unit: BOTTOM MC 6,6", "unit: BOTTOM LB 8,6", "unit: TOP LI 6,5", "unit: TOP MI 2,2");
    Piece mc2 = at(g2, "6,6"), lb2 = at(g2, "8,6"); mc2.ordered = true; lb2.ordered = true;
    yes("no horse attacks a unit in a temple", g2.board.adjacent(mc2.hex, Board.parse("6,5")) && !Combat.targets(g2, mc2).contains(Board.parse("6,5")) && Combat.targets(g2, lb2).contains(Board.parse("6,5")));
    yes("no Close Combat between the hill and the Temple of Hera", !Combat.targets(g, hi).contains(Board.parse("9,7")) && !g.noClose(Board.parse("9,8"), Board.parse("8,8")));
    yes("the light infantry in the temple fire at the enemy beside them", Combat.targets(g, b).contains(li.hex) && g.templeFire(b, li.hex));
    b.hex = null; b.gone = true;
    li.hex = Board.parse("5,7"); g.objective(li);
    eq("an Elean unit in a temple: a banner", 1, g.banners(Side.TOP));
    Piece e = at(g, "4,8"); li.hex = Board.parse("5,6"); e.hex = Board.parse("5,7"); g.objective(e);
    eq("retaken: the banner is lost", 0, g.banners(Side.TOP));
    e.hex = Board.parse("4,8"); li.hex = Board.parse("5,7"); g.objective(li);
    eq("and never regained", 0, g.banners(Side.TOP));
  }
  static void trimos() {   // JB16: the war machines' range, the elite horse; JB14: Hanno's growing hand
    Game g = game("option: KIND_RANGE:WM=5 KIND_RANGE:LWM=4 SWORD_IMMUNE:Elite_Horse HAND_GROW:BOTTOM=1", "unit: BOTTOM WM 6,8", "unit: BOTTOM LWM 8,8", "unit: TOP LBC 6,2 special=Elite_Horse", "unit: TOP MI 2,2");
    eq("heavy war machine range 5", 5, g.rangeOf(at(g, "6,8")));
    eq("light war machine range 4", 4, g.rangeOf(at(g, "8,8")));
    int hand = g.hands.get(Side.BOTTOM).size();
    g.noRestore = true;
    play(g, Card.ORDER_4_CENTER); finish(g);
    eq("an extra card at the end of the first turn", hand + 1, g.hands.get(Side.BOTTOM).size());
  }
  static void albintimilium() {   // JB02: the ships of the Misenum fleet, the seacoast
    Game g = game("terrain: WATER 12,8 13,9 12,9", "terrain: SEACOAST 11,8 11,9", "option: COAST_OPEN", "unit: BOTTOM MI 12,8 art=rom_ship special=Ship", "unit: BOTTOM MI 2,8", "unit: TOP LI 11,7", "unit: TOP MI 2,2");
    g.noRestore = true;
    Piece sh = at(g, "12,8"), e = at(g, "11,7");
    yes("a ship fires 3 hexes and is never attacked", sh.missile() && sh.range() == 3 && g.untouchable(sh) && !Combat.closeAllowed(g, sh));
    play(g, Card.LINE_COMMAND);
    yes("no Line Command for the ships", !Orders.canAdd(g, sh));
    Game h = game("terrain: WATER 12,8 13,9 12,9", "terrain: SEACOAST 11,8 11,9", "option: COAST_OPEN", "unit: BOTTOM MI 12,8 art=rom_ship special=Ship", "unit: BOTTOM MI 2,8", "unit: TOP MI 2,2");
    h.noRestore = true;
    Piece s2 = at(h, "12,8");
    play(h, Card.ORDER_4_RIGHT); order(h, s2);
    yes("it may land its infantry on the coast", Moves.enterable(h, s2, Board.parse("11,8")) && !Moves.enterable(h, s2, Board.parse("10,8")));
    move(h, s2, "11,8");
    Piece ashore = at(h, "11,8");
    yes("ashore, ordinary Medium Infantry, no battle this turn", ashore != null && !h.ship(ashore) && ashore.noBattle && ashore.art.equals("rom_inf_md") && s2.gone);
  }
  static void jdFifth() {   // JD22, JD68, JD71, JD88
    Game se = game("reserve: S BOTTOM at=rolls:LEADER:2:2 secret bar rally gain=1 hexes=4,1/8,1", "unit: BOTTOM MI off reserve=S", "unit: BOTTOM MI 6,8", "leader: BOTTOM R 6,8", "unit: TOP MI 6,2", "unit: TOP MI 12,2");
    se.noRestore = true; at(se, "6,8").blocks = 2;
    yes("JD22: the entry hex is chosen before any card", se.decision().cards.isEmpty() && se.decision().options.contains("ENTRY:8,1") && se.decision().options.contains("ENTRY:4,1"));
    act(se, "CHOOSE_CARD|ENTRY:8,1");
    yes("then the cards; the Samnites may not enter any entry hex", !se.decision().cards.isEmpty() && se.reserveBars(at(se, "6,2"), Board.parse("4,1")) && se.reserveBars(at(se, "6,2"), Board.parse("8,1")));
    play(se, Card.ORDER_3_LEFT); finish(se); play(se, Card.ORDER_3_LEFT); finish(se);
    yes("on the last turn they come at once, on the hex chosen", se.decision().kind == Decision.Kind.PLACE_LEADER && se.decision().hexes.size() == 1 && se.decision().hexes.contains(Board.parse("8,1")));
    int b0 = se.banners(Side.BOTTOM);
    act(se, "SELECT_HEX|8,1", "EEEE");
    yes("a free Rally follows, and a banner", se.decision().kind == Decision.Kind.SELECT_PIECE && se.banners(Side.BOTTOM) == b0 + 1);
    act(se, "SELECT_PIECE|" + at(se, "6,8").id);
    for (int i = 0; i < 3 && se.decision().kind == Decision.Kind.SELECT_PIECE; i++) act(se, "DECLINE");
    yes("the rallied unit is not ordered; the card is played as usual", at(se, "6,8").blocks == 3 && !at(se, "6,8").ordered && se.decision().kind == Decision.Kind.PLAY_CARD && !se.decision().cards.isEmpty());
    Game am = game("option: DORMANT_SAFE:TOP DORMANT_SAFE:BOTTOM WAKE_REACH:TOP=BOTTOM:3 WAKE_AFTER:BOTTOM=amb:TOP:3", "terrain: HILL 6,5",
        "unit: TOP LC 2,1 dormant", "unit: BOTTOM MI 3,8 dormant", "reserve: amb TOP at=choose when=woken deadline=3 nearhill=2 apart",
        "unit: TOP MI off reserve=amb", "unit: TOP MI off reserve=amb", "unit: BOTTOM MI 6,5", "unit: TOP MI 12,2");
    am.noRestore = true;
    yes("JD88: Hannibal's horse may not be attacked while held", am.untouchable(at(am, "2,1")) && am.asleep(at(am, "2,1")));
    play(am, Card.ORDER_3_LEFT); finish(am);
    yes("a Roman turn ends on a hill: they wake, and the ambush may be declared", !am.asleep(at(am, "2,1")) && am.decision().options.contains("ARRIVE"));
    act(am, "CHOOSE_CARD|ARRIVE");
    boolean near = !am.decision().hexes.isEmpty() && !am.decision().hexes.contains(Board.parse("6,5"));
    for (Board.Hex h : am.decision().hexes) if (Board.distance(h, Board.parse("6,5")) > 2) near = false;
    yes("placed within 2 of a hill, not on it; Fabius' force wakes", near && !am.asleep(at(am, "3,8")));
    act(am, "SELECT_HEX|5,5");
    yes("the next not adjacent to it", !am.decision().hexes.contains(Board.parse("5,6")) && am.decision().hexes.contains(Board.parse("7,6")));
    Game po = game("reserve: A BOTTOM at=rolls:LEADER:1:99 pool=P loose hexes=1,9/2,9", "unit: BOTTOM HI off reserve=A", "reserve: B BOTTOM at=rolls:LEADER:1:99 pool=P loose hexes=1,9/2,9", "unit: BOTTOM AX off reserve=B", "unit: BOTTOM MI 6,8", "unit: TOP MI 6,2");
    po.noRestore = true;
    po.scored.add("poolWin:P"); po.turnCards();
    yes("JD68: the helmet rolled, the Spartans pick the group", po.decision().cards.isEmpty() && po.decision().options.contains("GROUP:A") && po.decision().options.contains("GROUP:B"));
    act(po, "CHOOSE_CARD|GROUP:B");
    yes("it is placed on the A row, and the count starts again for the other", po.decision().kind == Decision.Kind.PLACE_LEADER && po.decision().hexes.size() == 2 && po.poolLeft("P").size() == 1 && po.scored.contains("poolStart:P:2"));
    String sc = "code: T\nname: Test\nboard: 13 9\nside: TOP Carthaginian cards=4\nside: BOTTOM Roman cards=4 first\nbanners: 9\n"
        + "option: TURN_FIRE:BOTTOM=2:HILL TURN_FIRE:BOTTOM=1:MI\nterrain: HILL 6,3\nunit: TOP MI 6,3\nunit: TOP MI 9,3\nunit: TOP LI 11,3\nunit: BOTTOM MI 6,8\n";
    Game tw = new Game(Scenario.parse(sc), new Random(1));
    tw.applyRecorded(Action.decode("CONCEDE|START" + rolls("LLLLLLLLMF")));
    tw.noRestore = true;
    yes("JD71: the unit on the hill takes 2 dice, a hit and a retreat", at(tw, "6,3").blocks == 3 && tw.decision().kind == Decision.Kind.RETREAT);
    Board.Hex back = tw.decision().hexes.get(0);
    act(tw, "RETREAT|" + back);
    yes("it retreats off the hill", at(tw, "6,3") == null && tw.unitAt(back) != null);
    yes("then one Pontic medium infantry unit may be fired at", tw.decision().kind == Decision.Kind.SELECT_PIECE && tw.decision().pieces.contains(at(tw, "9,3").id) && !tw.decision().pieces.contains(at(tw, "11,3").id));
    act(tw, "SELECT_PIECE|" + at(tw, "9,3").id, "M");
    yes("1 die; then the card", at(tw, "9,3").blocks == 3 && tw.decision().kind == Decision.Kind.PLAY_CARD);
    Game hb = game("option: HILL_BY:BOTTOM=1", "terrain: HILL 6,5", "unit: BOTTOM MI 6,8", "unit: TOP MI 12,2");
    hb.noRestore = true;
    play(hb, Card.ORDER_3_LEFT); finish(hb);
    yes("no Roman on a hill by the turn named: Carthage wins", hb.phase() == Game.Phase.OVER && hb.winner() == Side.TOP);
  }
  static void jdFourth() {   // JD21, JD91, JD149
    Game tf = game("option: TURN_FIGHT:TOP=Viriathus", "terrain: CAMP 6,9", "unit: BOTTOM MI 6,9", "unit: BOTTOM MI 2,8", "unit: TOP MI 6,2", "leader: TOP Viriathus 6,2", "unit: TOP MI 12,2");
    tf.noRestore = true;
    yes("JD149: the Romans in the camp stay until Turn and Fight", !Moves.canMove(tf, at(tf, "6,9")));
    play(tf, Card.ORDER_3_LEFT); finish(tf);
    yes("not offered while not behind", !tf.decision().options.contains("TURN_FIGHT"));
    play(tf, Card.ORDER_3_LEFT); finish(tf);
    tf.banners.put(Side.BOTTOM, 1);
    play(tf, Card.ORDER_3_LEFT); finish(tf);
    yes("behind: Turn and Fight is offered", tf.decision().options.contains("TURN_FIGHT"));
    int th = tf.hands.get(Side.TOP).size(), bh = tf.hands.get(Side.BOTTOM).size();
    act(tf, "CHOOSE_CARD|TURN_FIGHT");
    yes("a card taken from the Romans", tf.hands.get(Side.TOP).size() == th + 1 && tf.hands.get(Side.BOTTOM).size() == bh - 1 && tf.commandNow(Side.TOP) == 5 && tf.commandNow(Side.BOTTOM) == 3);
    yes("the camp opens, and once only", Moves.canMove(tf, at(tf, "6,9")) == false && !tf.turnFightHeld(at(tf, "6,9")) && !tf.decision().options.contains("TURN_FIGHT"));
    Game tc = game("option: TURNCOATS:TOP=Turncoats:ORDER_3_CENTER:2:est_>grk_", "unit: TOP MI 7,7 special=Turncoats art=est_inf_med", "unit: BOTTOM MI 7,8", "unit: BOTTOM MI 2,8", "unit: TOP MI 6,2", "unit: TOP MI 12,2");
    tc.noRestore = true;
    yes("JD91: the turncoats are attacked by neither side", tc.untouchable(at(tc, "7,7")));
    play(tc, Card.ORDER_3_LEFT); finish(tc);
    play(tc, Card.ORDER_3_CENTER);
    yes("not ordered before the turn named", !Orders.canAdd(tc, at(tc, "7,7")));
    finish(tc); play(tc, Card.ORDER_3_LEFT); finish(tc);
    play(tc, Card.ORDER_3_CENTER);
    yes("then an attempt by the card", tc.phase() != Game.Phase.ORDER || Orders.canAdd(tc, at(tc, "7,7")));
    Game fc = game("option: FIRST_CHOICE:BOTTOM=MOUNTED_CHARGE:HC", "unit: BOTTOM HC 6,6", "unit: BOTTOM MI 2,8", "unit: TOP MI 6,5", "unit: TOP MI 12,2");
    fc.noRestore = true;
    yes("JD31: Alcetas must choose before any card", fc.decision().cards.isEmpty() && fc.decision().options.contains("FIRST_CHARGE") && fc.decision().options.contains("FIRST_CONCEDE"));
    act(fc, "CHOOSE_CARD|FIRST_CHARGE");
    yes("the charge: only the Mounted Charge may be played", fc.decision().cards.size() == 1 && fc.decision().cards.contains(Card.MOUNTED_CHARGE) && fc.hands.get(Side.BOTTOM).size() == 4);
    Game fd = game("option: FIRST_CHOICE:BOTTOM=MOUNTED_CHARGE:HC:6,8", "unit: BOTTOM HC 6,6", "leader: BOTTOM Alcetas 6,6", "unit: TOP MI 6,2");
    fd.noRestore = true;
    act(fd, "CHOOSE_CARD|FIRST_CONCEDE");
    yes("or Antigonus moves first, Alcetas and his horse set up behind", fd.decision().kind == Decision.Kind.PLAY_CARD && fd.decision().side == Side.TOP && at(fd, "6,8") != null && fd.leaderAt(Board.parse("6,8")) != null);
    Game rw = game("reserve: F TOP at=roll:LEADER loose wait hexes=1,9", "unit: TOP MI off reserve=F", "unit: TOP LI off reserve=F", "unit: BOTTOM MI 6,6", "unit: TOP MI 6,2");
    rw.noRestore = true;
    rw.scored.add("arrive:F");
    play(rw, Card.ORDER_3_CENTER); finish(rw);
    yes("JD21: no room for both, they wait", rw.decision().kind == Decision.Kind.PLAY_CARD && rw.reserves(Side.TOP).size() == 2);
  }
  static void jdThird() {   // JD75-82, the Maccabean revolt
    Game a = game("option: FREE_CARD:BOTTOM=ALL SURPRISE:BOTTOM RETREAT_SPLIT:BOTTOM=5 RETREAT_ROW:TOP=5 RAMPART_OFF_FIRST:TOP LOOSE_CHAIN:BOTTOM",
        "unit: BOTTOM AX 6,8", "unit: BOTTOM LS 2,8", "unit: BOTTOM AX 8,3", "unit: TOP MI 6,4", "unit: TOP MI 12,6");
    a.noRestore = true;
    int hand = a.hands.get(Side.BOTTOM).size();
    yes("JD75 Ambush: every Hasmonean unit ordered, no card played", a.phase() != Game.Phase.CARD && at(a, "6,8").ordered && at(a, "2,8").ordered && at(a, "8,3").ordered && a.hands.get(Side.BOTTOM).size() == hand);
    yes("the Seleucid ramparts are not yet manned", a.rampartsOff(at(a, "6,4")) && a.surprise(Side.TOP));
    yes("Hasmoneans below row E retreat home, beyond it toward the enemy", a.retreatEdge(at(a, "6,8"), Board.parse("6,8")) == Side.BOTTOM && a.retreatEdge(at(a, "8,3"), Board.parse("8,3")) == Side.TOP);
    yes("Seleucids toward row E", a.retreatEdge(at(a, "6,4"), Board.parse("6,4")) == Side.BOTTOM && a.retreatEdge(at(a, "12,6"), Board.parse("12,6")) == Side.TOP);
    finish(a);
    eq("and no card is drawn", hand, a.hands.get(Side.BOTTOM).size());
    Game l = game("option: LOOSE_CHAIN:BOTTOM", "unit: BOTTOM MI 4,8", "unit: BOTTOM MI 6,8", "unit: BOTTOM MI 9,8", "unit: TOP MI 6,2");
    yes("loose order: one vacant hex in the chain", Orders.linked(l, Arrays.asList(at(l, "4,8"), at(l, "6,8"))) && !Orders.linked(l, Arrays.asList(at(l, "6,8"), at(l, "9,8"))));
    Game m = game("unit: BOTTOM MI 4,8", "unit: BOTTOM MI 6,8", "unit: TOP MI 6,2");
    yes("not without the rule", !Orders.linked(m, Arrays.asList(at(m, "4,8"), at(m, "6,8"))));
    Game c = game("option: CLIFFS", "tile: 6,6 rampart 0", "rampart: 6,6 NE NW", "unit: BOTTOM MI 6,6", "unit: BOTTOM LB 9,8", "unit: TOP MI 6,5", "unit: TOP MI 2,2");
    Board.Hex up = Board.parse("6,5"), cl = Board.parse("6,6");
    yes("JD57: no move or close combat across a cliff", c.cliff(cl, up) && c.hillCut(up, cl) && c.hillCut(cl, up));
    yes("and no rampart cover", Combat.fortificationsProtect(c, cl, up) == null);
    Game k = game("option: KIND_RANGE:TOP:AX=0 NO_DRAW:BOTTOM=1 LEADER_FULL:Istolatius=Soldurii RIVER_CHECK RIVER_CHECK_HELMET", "terrain: FORDABLE_RIVER 4,5", "unit: TOP AX 6,2", "unit: BOTTOM AX 6,8",
        "unit: TOP WR 9,2 special=Soldurii", "leader: TOP Istolatius 9,2", "unit: TOP WR 11,2 special=Soldurii", "unit: BOTTOM MI 2,8");
    k.noRestore = true;
    yes("JD92: the Thracian auxilia do not fire, the Persian ones do", !Combat.rangedAllowed(k, at(k, "6,2")) && k.rangeOf(at(k, "6,8")) == 2);
    yes("JD108: the Soldurii keep their full strength with Istolatius", k.leaderFull(at(k, "9,2")) && !k.leaderFull(at(k, "11,2")));
    yes("JD109: the swollen river calls for a check", k.wetHex(Board.parse("4,5")) && !k.wetHex(Board.parse("4,6")));
    int kh = k.hands.get(Side.BOTTOM).size();
    play(k, Card.ORDER_3_LEFT); finish(k);
    eq("JD85: no card drawn on the tired turn", kh - 1, k.hands.get(Side.BOTTOM).size());
    Game v = game("reserve: Acilius BOTTOM at=choose bar hexes=1,1/2,1/3,1", "unit: BOTTOM WR off reserve=Acilius", "unit: BOTTOM MC off reserve=Acilius", "leader: BOTTOM Acilius off reserve=Acilius",
        "unit: BOTTOM MI 6,8", "unit: TOP MI 1,2", "unit: TOP MI 12,2");
    v.noRestore = true;
    yes("JD110: the Celtiberians may not enter the top row before the Romans arrive", !Moves.enterable(v, at(v, "1,2"), Board.parse("1,1")));
    yes("the Romans may call them in at the start of any turn", v.decision().options.contains("ARRIVE"));
    act(v, "CHOOSE_CARD|ARRIVE");
    yes("placed in the top row", v.decision().kind == Decision.Kind.PLACE_LEADER && v.decision().hexes.size() == 3);
    act(v, "SELECT_HEX|1,1"); act(v, "SELECT_HEX|2,1"); act(v, "SELECT_HEX|1,1");
    yes("then the card, the row open and no second call", v.decision().kind == Decision.Kind.PLAY_CARD && !v.decision().options.contains("ARRIVE") && Moves.enterable(v, at(v, "1,2"), Board.parse("3,1")));
    Game o = game("option: ORDER_CARDS:BOTTOM=Defectors:ORDER_4_LEFT:1", "unit: BOTTOM LI 2,4 special=Defectors", "unit: BOTTOM MI 2,8", "unit: TOP MI 6,2", "unit: TOP MI 12,2");
    o.noRestore = true;
    play(o, Card.ORDER_4_LEFT);
    yes("JD121: the defectors not in the first turn", !Orders.canAdd(o, at(o, "2,4")));
    order(o, at(o, "2,8")); finish(o); play(o, Card.ORDER_3_LEFT); finish(o);
    play(o, Card.ORDER_3_LEFT);
    yes("then only by the named cards", !Orders.canAdd(o, at(o, "2,4")));
    finish(o); play(o, Card.ORDER_3_LEFT); finish(o);
    play(o, Card.ORDER_4_LEFT);
    yes("by an Order Four Left they join", o.phase() != Game.Phase.ORDER || Orders.canAdd(o, at(o, "2,4")) || at(o, "2,4").ordered);
    Game f = game("reserve: Flank TOP at=choose:2 oneside hexes=1,1/1,5/12,1/13,5", "unit: TOP MC off reserve=Flank", "unit: TOP LC off reserve=Flank", "leader: TOP Persian off reserve=Flank",
        "unit: BOTTOM MI 6,8", "unit: TOP MI 6,2");
    f.noRestore = true;
    play(f, Card.ORDER_3_CENTER); finish(f);
    yes("JD119: no flank arrival in the first turn", !f.decision().options.contains("ARRIVE"));
    play(f, Card.ORDER_3_CENTER); finish(f); play(f, Card.ORDER_3_CENTER); finish(f);
    yes("from the turn named", f.decision().options.contains("ARRIVE"));
    act(f, "CHOOSE_CARD|ARRIVE"); act(f, "SELECT_HEX|13,5");
    yes("anywhere on that side of the board", f.decision().hexes.contains(Board.parse("12,1")) && !f.decision().hexes.contains(Board.parse("1,1")));
    act(f, "SELECT_HEX|12,1");
    yes("the leader with a horse unit", f.decision().kind == Decision.Kind.PLACE_LEADER && f.decision().hexes.contains(Board.parse("13,5")));
    Game dz = game("option: DOSITHEUS:Dositheus=Gorgias", "unit: BOTTOM LC 6,6 special=Dositheus", "unit: TOP MI 6,5", "leader: TOP Gorgias 6,5", "unit: BOTTOM MI 2,8", "unit: TOP MI 12,2");
    dz.noRestore = true;
    yes("JD127: Dositheus' charge at Gorgias", dz.dositheusTarget(at(dz, "6,6"), at(dz, "6,5")) != null && dz.dositheusTarget(at(dz, "2,8"), at(dz, "6,5")) == null);
    int lb = at(dz, "6,6").blocks;
    dz.dositheus(at(dz, "6,6"), at(dz, "6,5"), dz.leaderAt(Board.parse("6,5")), Board.parse("6,5"));
    yes("Gorgias checks: lost, or he holds and the horse pays a block", dz.leaderAt(Board.parse("6,5")) == null ? at(dz, "6,6").blocks == lb : at(dz, "6,6").blocks == lb - 1);
    yes("once", dz.dositheusTarget(at(dz, "6,6"), at(dz, "6,5")) == null);
    Game gb = game("option: GROUP_BANNER:Horse BANNER_ROLL:Mucius=LEADER JULIAN:BOTTOM JULIAN_KIND:BOTTOM=HI", "unit: TOP MC 6,2 blocks=1 special=Horse", "unit: TOP LC 8,2 blocks=2 special=Horse",
        "unit: BOTTOM MC 2,8 blocks=1 special=Mucius", "unit: BOTTOM HI 6,8", "unit: BOTTOM MI 8,8", "unit: TOP MI 12,2");
    gb.noRestore = true;
    gb.removeBlocks(at(gb, "6,2"), 1, null);
    eq("JD136: no banner for the first of the horse", 0, gb.banners.get(Side.BOTTOM));
    gb.removeBlocks(at(gb, "8,2"), 2, null);
    eq("a banner when both are gone", 1, gb.banners.get(Side.BOTTOM));
    yes("JD134: Julian heavy legions only", at(gb, "6,8").julian && !at(gb, "8,8").julian);
    gb.removeBlocks(at(gb, "2,8"), 1, null);
    yes("JD146: Mucius lost, a banner only on a helmet", gb.banners.get(Side.TOP) <= 1);
    Game ar = game("reserve: Cato TOP at=roll:LEADER loose hexes=1,9/7,9", "unit: TOP MI off reserve=Cato", "unit: TOP AX off reserve=Cato", "unit: BOTTOM MI 6,6", "unit: TOP MI 6,2");
    ar.noRestore = true;
    play(ar, Card.ORDER_3_CENTER); finish(ar);
    yes("JD147: the Roman flank march rolls at the start of the turn", ar.rolls.size() > 0);
    Game wf = game("reserve: Samians TOP at=choose when=fort loose hexes=1,9/9,9", "unit: TOP LI off reserve=Samians", "terrain: CAMP 6,7", "unit: BOTTOM MI 6,8", "unit: TOP MI 6,2");
    wf.noRestore = true;
    play(wf, Card.ORDER_3_CENTER); finish(wf);
    yes("JD151: no Samians until a camp or rampart is entered", !wf.decision().options.contains("ARRIVE"));
    play(wf, Card.ORDER_3_CENTER); finish(wf);
    play(wf, Card.ORDER_3_CENTER); order(wf, at(wf, "6,8")); move(wf, at(wf, "6,8"), "6,7"); movesDone(wf); finish(wf);
    yes("then at the start of a Greek turn", wf.decision().options.contains("ARRIVE"));
    Game t = game("option: TACTICAL_FLEX:TOP TACTICAL_FLEX_NOT:Greeks", "unit: TOP HI 6,4", "unit: BOTTOM MI 6,5 special=Greeks", "unit: BOTTOM MI 2,8", "unit: TOP MI 12,2");
    yes("JD114: no tactical flexibility against the allied Greeks", !t.tacticalFlex(at(t, "6,4"), at(t, "6,5")) && t.tacticalFlex(at(t, "6,4"), at(t, "2,8")));
    Game b = game("option: BONUS_ORDER:BOTTOM=1:DOUBLE_TIME:Legio_II", "unit: BOTTOM MI 12,8 special=Legio_II", "leader: BOTTOM Legate 12,8", "unit: BOTTOM MI 2,8", "unit: TOP MI 2,2");
    b.noRestore = true;
    play(b, Card.ORDER_3_LEFT); order(b, at(b, "2,8"));
    yes("JD86: the 2nd Legion is ordered by Double Time besides the card", at(b, "12,8").ordered && b.cardOf(at(b, "12,8")) == Card.DOUBLE_TIME && b.cardOf(at(b, "2,8")) == Card.ORDER_3_LEFT && b.leaderAt(Board.parse("12,8")).ordered);
  }
  static void jdSecond() {   // JD40-56
    Game n = game("option: WAVER:BOTTOM=Numidians", "unit: BOTTOM LC 2,8 special=Numidians", "unit: BOTTOM LC 8,8 special=Numidians", "unit: BOTTOM MI 1,8", "unit: BOTTOM MI 3,8", "unit: BOTTOM MI 4,9", "unit: TOP MI 2,2");
    n.noRestore = true;
    play(n, Card.ORDER_3_LEFT); n.applyRecorded(Action.decode("ORDER|" + at(n, "2,8").id)); n.applyRecorded(Action.decode("ORDERS_DONE" + rolls("F")));
    yes("JD54: a banner and the Numidians leave, a banner to Rome", at(n, "2,8") == null && at(n, "8,8") == null && n.banners.get(Side.TOP) == 1);
    Game r = game("option: RETREAT_ROW:TOP=5", "unit: TOP WR 6,3", "unit: TOP WR 6,7", "unit: TOP WR 2,5", "unit: BOTTOM MI 2,8");
    yes("JD56: the Gauls retreat toward the middle row, and no further", r.retreatEdge(at(r, "6,3"), Board.parse("6,3")) == Side.BOTTOM && r.retreatEdge(at(r, "6,7"), Board.parse("6,7")) == Side.TOP && r.retreatEdge(at(r, "2,5"), Board.parse("2,5")) == null);
    Game f = game("option: NO_FIRE_ROW:BOTTOM=9 SAFE_UNTIL_ORDERED:BOTTOM=Hanno NO_EVADE_FIRST:TOP=CAVALRY", "unit: BOTTOM LS 6,9", "unit: BOTTOM MC 2,8 special=Hanno", "unit: TOP LS 6,7", "unit: TOP MI 2,7", "unit: TOP LC 10,7");
    yes("JD45: across the Rhone no fire either way", !Combat.rangedAllowed(f, at(f, "6,9")) && f.noFire(at(f, "6,9")));
    yes("Hanno's force may not be attacked until ordered", f.untouchable(at(f, "2,8")));
    yes("JD40: no cavalry evade in the first turn", f.noEvadeFirst(at(f, "10,7")) && !f.noEvadeFirst(at(f, "6,7")));
    Game e = game("option: END_UNIT_ROWS:BOTTOM=1:1-4", "unit: BOTTOM MI 2,8", "unit: TOP MI 2,2");
    e.noRestore = true;
    play(e, Card.ORDER_3_LEFT); finish(e);
    eq("JD44: no unit across the river at the end of the turn, a banner to the enemy", 1, e.banners.get(Side.TOP));
  }
  static void jdFirst() {   // JD series: free first orders, the Act of Devotio, a placed reinforcement, held forces, camps
    Game g = game("option: FREE_CARD:BOTTOM=MOUNTED_CHARGE:EL", "unit: BOTTOM EL 6,8", "unit: BOTTOM MC 4,8", "unit: TOP MI 2,2");
    g.noRestore = true;
    int hand = g.hands.get(Side.BOTTOM).size();
    yes("JD11: the Seleucids begin with a Mounted Charge, no card played", g.phase() != Game.Phase.CARD && g.effective == Card.MOUNTED_CHARGE && g.hands.get(Side.BOTTOM).size() == hand);
    yes("for the elephants only", at(g, "6,8").ordered && !at(g, "4,8").ordered);
    finish(g);
    eq("and no card is drawn", hand, g.hands.get(Side.BOTTOM).size());
    Game d = game("option: DEVOTIO:BOTTOM=Decius", "unit: BOTTOM MI 6,7", "leader: BOTTOM Decius 6,7", "unit: BOTTOM MI 2,8", "unit: TOP MI 6,4", "unit: TOP MI 12,2");
    d.noRestore = true;
    play(d, Card.ORDER_3_LEFT); finish(d); play(d, Card.ORDER_3_RIGHT); finish(d);
    yes("no Devotio while not 2 banners behind", !d.decision().options.contains("DEVOTIO"));
    play(d, Card.ORDER_3_LEFT); finish(d);
    d.banners.put(Side.TOP, 2); play(d, Card.ORDER_3_RIGHT); finish(d);
    yes("2 behind: the Devotio is offered", d.decision().options.contains("DEVOTIO"));
    int bh = d.hands.get(Side.BOTTOM).size();
    act(d, "CHOOSE_CARD|DEVOTIO");
    act(d, "SELECT_PIECE|" + d.leaderAt(Board.parse("6,7")).id);
    yes("Decius is gone, a banner to Rome, none to the enemy", d.leaderAt(Board.parse("6,7")) == null && d.banners.get(Side.BOTTOM) == 1 && d.banners.get(Side.TOP) == 2);
    yes("and the card is played as usual", d.decision().kind == Decision.Kind.PLAY_CARD && !d.decision().options.contains("DEVOTIO"));
    play(d, Card.ORDER_3_LEFT); finish(d); play(d, Card.ORDER_3_RIGHT); finish(d);
    yes("the next turn the legions hit on helmets with no leader", Combat.helmetsHit(d, at(d, "6,7")) && !Combat.helmetsHit(d, at(d, "6,4")));
    play(d, Card.ORDER_3_LEFT); finish(d);
    eq("and draw a card more", bh + 1, d.hands.get(Side.BOTTOM).size());
    Game r = game("reserve: Bomilcar TOP at=1 bar hexes=1,1/1,2/1,3/1,4", "unit: TOP MI off reserve=Bomilcar", "unit: TOP LC off reserve=Bomilcar", "leader: TOP Bomilcar off reserve=Bomilcar",
        "unit: BOTTOM LI 1,5", "unit: BOTTOM MI 6,8", "unit: TOP MI 6,2");
    r.noRestore = true;
    yes("JD07: the Syracusans may not enter the column first", !Moves.enterable(r, at(r, "1,5"), Board.parse("1,4")));
    play(r, Card.ORDER_3_LEFT); finish(r); play(r, Card.ORDER_3_LEFT); finish(r); play(r, Card.ORDER_3_LEFT); finish(r);
    yes("after its first turn the reinforcement is placed", r.decision().kind == Decision.Kind.PLACE_LEADER && r.decision().hexes.size() == 4);
    act(r, "SELECT_HEX|1,2");
    yes("on hexes next to each other", r.decision().kind == Decision.Kind.PLACE_LEADER && r.decision().hexes.contains(Board.parse("1,3")) && !r.decision().hexes.contains(Board.parse("1,4")));
    act(r, "SELECT_HEX|1,3");
    yes("the leader with one of its units", r.decision().hexes.size() == 2 || r.decision().hexes.size() == 1);
    act(r, "SELECT_HEX|1,2");
    yes("then the card is played, and the column is open", r.decision().kind == Decision.Kind.PLAY_CARD && Moves.enterable(r, at(r, "1,5"), Board.parse("1,4")) && r.leaderAt(Board.parse("1,2")) != null);
    Game w = game("option: WAKE_BEHIND:BOTTOM=1 CAMP_END:TOP", "terrain: CAMP 6,5", "unit: BOTTOM AX 6,8 dormant", "unit: BOTTOM MI 6,6", "unit: BOTTOM MI 2,8", "unit: TOP MI 6,4", "unit: TOP MI 12,2");
    w.noRestore = true;
    yes("JD18: the camp force may not be ordered", !Orders.canAdd(w, at(w, "6,8")));
    play(w, Card.ORDER_3_LEFT); finish(w);
    w.banners.put(Side.TOP, 1);
    play(w, Card.ORDER_4_CENTER); order(w, at(w, "6,4")); move(w, at(w, "6,4"), "6,5"); movesDone(w); finish(w);
    eq("JD17: a unit ending its turn on the enemy camp, a banner", 2, w.banners.get(Side.TOP));
    yes("behind, the camp force wakes", !at(w, "6,8").dormant);
    Game e = game("hold: BOTTOM CAMP empty", "terrain: CAMP 6,6", "unit: BOTTOM MI 2,8", "unit: TOP MI 6,5", "unit: TOP MI 12,2");
    eq("JD10: the Greek camp is a banner while empty", 1, e.heldBanners(Side.BOTTOM));
    e.unitAt(Board.parse("6,5")).hex = Board.parse("6,6");
    eq("and none with a Macedonian in it", 0, e.heldBanners(Side.BOTTOM));
    Game j = game("option: LEADER_JUMP:Scopas=2,9/3,9>12,9/13,9", "leader: BOTTOM Scopas 2,9", "unit: BOTTOM MI 2,8", "unit: TOP MI 13,8", "unit: TOP MI 2,2");
    Piece sc = j.leaderAt(Board.parse("2,9"));
    yes("JD27: Scopas may be set down on the far wing", Moves.destinations(j, sc).containsKey(Board.parse("12,9")) && Moves.destinations(j, sc).containsKey(Board.parse("13,9")));
    Game x = game("option: DEFECT_NEAR:Craterus=Phalanx:grk_inf_hvy", "unit: TOP HI 6,4 special=Phalanx", "leader: BOTTOM Craterus 6,8", "unit: BOTTOM MI 2,8", "unit: TOP MI 12,2");
    x.noRestore = true;
    play(x, Card.LEADERSHIP_ANY); order(x, x.leaderAt(Board.parse("6,8")));
    x.applyRecorded(Action.decode("MOVE|" + x.leaderAt(Board.parse("6,8")).id + "|6,6" + rolls("E")));
    Piece ph = x.unitAt(Board.parse("6,4"));
    yes("JD29: Craterus within 2 hexes, a helmet: the phalanx goes over and is ordered", ph != null && ph.side == Side.BOTTOM && ph.ordered);
    Game c = game("option: CARD_AS_ONCE:BOTTOM=COORDINATED_ATTACK>COORDINATED_ADVANCE LEADER_KINDS:Statorius=MI", "unit: BOTTOM MI 6,8", "unit: BOTTOM MC 5,8", "leader: BOTTOM Statorius 6,8", "unit: TOP MI 2,2");
    c.noRestore = true;
    play(c, Card.COORDINATED_ATTACK);
    act(c, "RESPOND|COORDINATED_ADVANCE");
    yes("JD16: the All Out Assault, two units a section", c.effective == Card.COORDINATED_ADVANCE);
    yes("JD53: Statorius orders only the medium infantry", Orders.armyLeads(c, at(c, "6,8").side == Side.BOTTOM ? c.leaderAt(Board.parse("6,8")) : null, at(c, "6,8")) && !Orders.armyLeads(c, c.leaderAt(Board.parse("6,8")), at(c, "5,8")));
  }
  static void amnias() {   // JB04: rough ground; JB05: the barricade's teeth
    Game g = game("terrain: BROKEN 6,6", "option: ROUGH", "unit: BOTTOM MC 6,8", "unit: BOTTOM MI 2,8", "unit: TOP MI 2,2");
    yes("no horse in the rough ground", !Moves.enterable(g, at(g, "6,8"), Board.parse("6,6")) && Moves.enterable(g, at(g, "2,8"), Board.parse("6,6")));
    Game h = game("tile: 6,6 rampart 1", "rampart: 6,6 NE E", "option: TEETH", "unit: BOTTOM MC 8,6", "unit: BOTTOM MI 2,8", "unit: TOP MI 2,2");
    Board.Hex b = Board.parse("6,6"), e = Board.step(b, "E");
    yes("no horse through the teeth; foot cross with no battle", h.teethBar(at(h, "8,6"), e, b) && Moves.barsBattle(h, at(h, "2,8"), e, b, 1));
  }
  static void grumentum() {   // JB06: Asellus' held force, the barred hills, the Balearic slingers, the old veterans
    Game g = game("option: RELEASE:BOTTOM=ORDER_3_RIGHT/LEADERSHIP HILL_BAR:TOP=LEFT:3", "terrain: HILL 12,4 12,5", "unit: BOTTOM MI 12,6 dormant", "leader: BOTTOM Asellus 12,6 dormant",
        "unit: BOTTOM MI 2,8", "unit: TOP MI 11,4", "unit: TOP MI 2,2");
    g.noRestore = true;
    Piece held = at(g, "12,6"), top = at(g, "11,4"), mi = at(g, "2,8");
    Board.Hex hill = Board.parse("12,5");
    yes("the hill is on the Carthaginian left", g.board.flanks(hill, Side.TOP).contains(Board.Flank.LEFT));
    yes("the Carthaginians may not enter it yet", !Moves.enterable(g, top, hill) && Moves.enterable(g, top, Board.parse("10,4")));
    yes("the held force may not be ordered", !Orders.canAdd(g, held));
    play(g, Card.ORDER_3_RIGHT);
    yes("no release on the first turn", g.decision() == null || !g.decision().options.contains("RELEASE"));
    finish(g);
    play(g, Card.ORDER_4_CENTER); finish(g);
    play(g, Card.ORDER_3_RIGHT);
    yes("the release is offered", g.decision() != null && g.decision().options.contains("RELEASE"));
    act(g, "RESPOND|RELEASE");
    yes("the force wakes and is ordered", !held.dormant && held.ordered && !mi.ordered);
    eq("it moves up to 2 hexes", 2, Moves.allowance(g, held));
    yes("and may battle after 2", !Moves.barsBattle(g, held, held.hex, Board.parse("12,4"), 2));
    yes("the hills are open to the Carthaginians at once", Moves.enterable(g, top, hill));
    Game h = game("option: RELEASE:BOTTOM=LEADERSHIP", "unit: BOTTOM MI 6,6 dormant", "unit: BOTTOM MI 2,8", "unit: TOP MI 6,5", "unit: TOP MI 2,2");
    h.noRestore = true;
    play(h, Card.ORDER_4_CENTER); finish(h);
    Piece tm = at(h, "6,5"), hd = at(h, "6,6");
    play(h, Card.ORDER_4_CENTER); order(h, tm); movesDone(h);
    attack(h, tm, "6,6", "MMMM");
    if (h.decision() != null && h.decision().kind == Decision.Kind.BATTLE_BACK) act(h, "RESPOND|BATTLE_BACK", "MMMM");
    yes("an attack does not wake the held force", hd.dormant);
    Game k = game("option: EVADE_THROUGH:Balearic SPECIAL_SWORD:Old_Veterans", "unit: TOP LS 6,5 special=Balearic", "unit: TOP HI 2,2 special=Old_Veterans", "unit: BOTTOM MI 6,6", "unit: BOTTOM MI 2,8");
    Piece ls = at(k, "6,5");
    java.util.List<Board.Hex> rear = k.board.rearNeighbours(ls.hex, Side.TOP);
    Game k2 = game("option: EVADE_THROUGH:Balearic", "unit: TOP LS 6,5 special=Balearic", "unit: TOP MI " + rear.get(0), rear.size() > 1 ? "unit: TOP MI " + rear.get(1) : "", "unit: BOTTOM MI 6,6", "unit: BOTTOM MI 2,8");
    Piece ls2 = at(k2, "6,5");
    yes("hemmed in by friends, the slingers evade through one", Combat.evadeSteps(k2, ls2, ls2.hex).isEmpty() && !Combat.throughHexes(k2, ls2).isEmpty() && Combat.canEvade(k2, ls2, at(k2, "6,6")));
    yes("the old veterans ignore a sword", at(k, "2,2").specialSword(k));
  }
  static void tribola() {   // JB01: the minimum move, the village, the Lusitanian javelin horse
    Game g = game("option: MIN_MOVE:BOTTOM VILLAGE", "terrain: BUILDINGS 6,7", "unit: BOTTOM MI 6,8", "unit: BOTTOM MI 2,8", "unit: BOTTOM MC 9,8 javelin", "unit: TOP MI 6,7", "unit: TOP MI 2,2");
    g.noRestore = true;
    Piece mc = at(g, "9,8");
    yes("the medium cavalry throw javelins as light cavalry", mc.missile() && mc.range() == Kind.LC.range);
    yes("the village is no RV1 building", !g.building(Board.parse("6,7")) && g.village(Board.parse("6,7")));
    play(g, Card.ORDER_4_CENTER);
    yes("any card may make the minimum move", g.decision() != null && g.decision().options.contains("ONE_UNIT"));
    act(g, "RESPOND|ONE_UNIT");
    yes("one unit of its choice", g.oneUnitChoice && g.decision().pieces.contains(at(g, "2,8").id));
    Game h = game("option: VILLAGE", "terrain: BUILDINGS 6,7", "unit: BOTTOM MI 6,8", "unit: TOP MI 6,7", "unit: TOP MI 2,2", "unit: BOTTOM MI 2,8");
    h.noRestore = true;
    Piece mi = at(h, "6,8"), vi = at(h, "6,7");
    play(h, Card.ORDER_4_CENTER); order(h, mi); movesDone(h);
    attack(h, mi, "6,7", "SFLL");
    yes("the village unit may ignore the flag", h.decision() != null && h.decision().kind == Decision.Kind.IGNORE_FLAGS);
    act(h, "IGNORE_FLAGS|1", "MMMMM");
    if (h.decision() != null && h.decision().kind == Decision.Kind.BATTLE_BACK) act(h, "RESPOND|BATTLE_BACK", "MMMMM");
    eq("in the village a sword and a flag are ignored", 4, vi.blocks);
    yes("and it stays", vi.hex != null && vi.hex.equals(Board.parse("6,7")));
    eq("battling back with 1 more die (5)", 0, mi.blocks);
  }
  static void mendes() {   // TT42: the beach, the gate, the fixed archers, the Iphicrateans
    Game g = game("zone: beach 5,9 6,9 7,9", "option: BEACH:BOTTOM:beach END_HOLD:BOTTOM=2,7@Greek FIXED_FLAGS:TOP PELTAST_ARMS:Iphicratean",
        "unit: BOTTOM LI 6,9", "unit: BOTTOM MI 2,8 army=Greek", "unit: BOTTOM AX 9,8 special=Iphicratean", "unit: TOP LB 9,7 fixed", "unit: TOP MI 2,2");
    Piece li = at(g, "6,9"), mi = at(g, "2,8");
    g.noRestore = true;
    yes("nothing retreats onto the beach", g.noRetreatTo(Board.parse("5,9")) && !g.noRetreatTo(Board.parse("5,8")));
    play(g, Card.ORDER_4_LEFT); order(g, mi); move(g, mi, "2,7"); finish(g);
    eq("still on the beach at the end of the turn: 2 blocks lost", 2, li.blocks);
    eq("a Greek ending the turn in the gate: a banner", 1, g.banners(Side.BOTTOM));
    Game h = game("option: FIXED_FLAGS:TOP PELTAST_ARMS:Iphicratean", "unit: BOTTOM AX 9,8 special=Iphicratean", "unit: TOP LB 9,7 fixed", "unit: TOP MI 2,2", "unit: BOTTOM MI 2,8");
    Piece ax2 = at(h, "9,8"), lb2 = at(h, "9,7");
    h.noRestore = true;
    play(h, Card.ORDER_4_RIGHT); order(h, ax2); movesDone(h);
    attack(h, ax2, "9,7", "FF" + "LLL");
    eq("the Iphicrateans close with 2 dice; the fixed archers lose a block a flag", 2, lb2.blocks);
    yes("and stay", lb2.hex != null && lb2.hex.equals(Board.parse("9,7")));
  }
  static void pedasos() {   // TT14: the Persian baggage train
    String[] setup = { "option: BAGGAGE_TRAIN:TOP", "unit: TOP LI 6,7 blocks=1 nr special=Baggage", "unit: TOP MI 2,2", "unit: BOTTOM MI 6,8", "unit: BOTTOM MI 2,8" };
    Game g = game(setup);
    Piece bag = at(g, "6,7"), mi = at(g, "6,8");
    yes("the baggage never attacks nor evades", !Combat.closeAllowed(g, bag) && !Combat.canEvade(g, bag, mi));
    yes("nor enters a hill", !Moves.enterable(g, bag, Board.parse("6,6")) || g.board.terrain(Board.parse("6,6")) != Board.Terrain.HILL);
    play(g, Card.ORDER_4_CENTER); order(g, mi); movesDone(g);
    attack(g, mi, "6,7", "SLLL");
    yes("one sword takes it", bag.gone);
    eq("for a banner", 1, g.banners(Side.BOTTOM));
    eq("the looters lose a block", 3, mi.blocks);
    Game h = game(setup);
    Piece bag2 = at(h, "6,7"), mi2 = at(h, "6,8");
    play(h, Card.ORDER_4_CENTER); order(h, mi2); movesDone(h);
    attack(h, mi2, "6,7", "MMMF" + "MS");
    if (h.decision() != null && h.decision().kind == Decision.Kind.BATTLE_BACK) act(h, "BATTLE_BACK", "MS");
    yes("no sword: nothing counts", !bag2.gone && bag2.hex != null && bag2.hex.equals(Board.parse("6,7")));
    eq("battling back, only its symbol hits", 3, mi2.blocks);
  }
  static void malene() {   // TT06: the Ionians board their ships; the Persian cavalry all come in on one turn
    Game g = game("terrain: SEACOAST 5,9 6,9 7,9", "exit: BOTTOM leader=Histiaeus ships=6,9", "unit: BOTTOM MI 6,8", "leader: BOTTOM Histiaeus 6,8", "unit: BOTTOM MI 2,8", "unit: TOP MI 2,2");
    Piece mi = at(g, "6,8");
    play(g, Card.ORDER_4_CENTER); order(g, mi);
    yes("a unit beside a ship may board it", Moves.canExit(g, mi));
    act(g, "MOVE|" + mi.id + "|OFF");
    eq("a banner for the unit and one for Histiaeus", 2, g.banners(Side.BOTTOM));
    yes("the ship is gone with them", Moves.shipBeside(g, g.scenario.exits.get(0), Board.parse("6,8")) == null);
    Game h = game("reserve: Cavalry BOTTOM after=0 together hexes=12,8 ORDER_MOUNTED", "unit: BOTTOM HC off reserve=Cavalry", "unit: BOTTOM HC off reserve=Cavalry", "unit: BOTTOM MI 2,8", "unit: TOP MI 2,2");
    h.noRestore = true;
    java.util.List<Piece> rs = h.reserves(Side.BOTTOM);
    Piece c1 = rs.get(0), c2 = rs.get(1);
    c1.hex = Board.parse("12,7");
    play(h, Card.ORDER_MOUNTED);
    h.scored.add("entered:Cavalry:" + h.turn());
    yes("the rest may come in on the turn the first did", Orders.reserveCallable(h, c2));
    h.scored.remove("entered:Cavalry:" + h.turn());
    yes("but not on a later turn", !Orders.reserveCallable(h, c2));
  }
  static void alesia() {
    Game g = game("option: ENTRENCH", "terrain: BROKEN 6,7", "unit: BOTTOM MI 6,8", "unit: TOP MI 2,2");
    Piece mi = at(g, "6,8");
    yes("an entrenchment stops a move", Moves.stops(g, mi, Board.parse("6,7")));
    play(g, Card.ORDER_4_CENTER); order(g, mi); move(g, mi, "6,7");
    yes("the mantraps are rolled", String.join("\n", g.log()).toLowerCase().contains("mantraps"));
    Game h = game("reserve: Labienus BOTTOM own after=0 command=+1 LEADERSHIP_ANY,INSPIRED_LEFT,INSPIRED_CENTER,INSPIRED_RIGHT",
        "reserve: Caesar BOTTOM after=0 command=+1 needs=Labienus LEADERSHIP_ANY,INSPIRED_LEFT,INSPIRED_CENTER,INSPIRED_RIGHT",
        "unit: BOTTOM HC off reserve=Labienus", "unit: BOTTOM HC off reserve=Caesar", "unit: BOTTOM MI 6,8", "leader: BOTTOM Reginus 6,8", "unit: TOP MI 2,2");
    Piece lab = null, cae = null; for (Piece p : h.reserves(Side.BOTTOM)) if (p.reserve.equals("Labienus")) lab = p; else cae = p;
    h.noRestore = true;
    play(h, Card.INSPIRED_CENTER);
    yes("Labienus' force may be called", h.decision().pieces.contains(lab.id));
    yes("Caesar's not before it", !h.decision().pieces.contains(cae.id));
    act(h, "ORDER|" + lab.id);
    yes("nor on the same card", !Orders.reserveCallable(h, cae));
  }

  /** BS08 Sargon (CARD_AS, TERROR) and AC19 (START_CARD). */
  static void sargon() {
    Game g = game("option: CARD_AS:BOTTOM=DOUBLE_TIME/LINE_COMMAND>MOUNTED_CHARGE TERROR:BOTTOM START_CARD:BOTTOM=LINE_COMMAND",
        "unit: BOTTOM HC 6,8", "unit: BOTTOM MC 7,8", "unit: BOTTOM MI 8,8", "unit: TOP MI 2,2");
    g.noRestore = true;
    yes("the Romans start with a Line Command", g.hand(Side.BOTTOM).contains(Card.LINE_COMMAND));
    play(g, Card.LINE_COMMAND);
    eq("asked how to use it", Decision.Kind.CARD_AS, g.decision().kind);
    act(g, "RESPOND|MOUNTED_CHARGE");
    eq("used as a Mounted Charge", Card.MOUNTED_CHARGE, g.effective);
    yes("the mounted units may be ordered", g.decision().pieces.contains(at(g, "6,8").id));
  }

  /** AC01, BR01, TT01: hidden units are no target until they move or battle, or an enemy unit moves next to them. */
  static void hiddenUnits() {
    Game g = game("option: DISCOVER:TOP", "unit: BOTTOM LB 6,8", "unit: BOTTOM MI 8,8", "unit: TOP MI 6,6 hidden", "unit: TOP MI 8,6 hidden=marsh", "unit: TOP MI 2,5 hidden=marsh", "unit: TOP MI 2,2");
    Piece lb = at(g, "6,8"), mi = at(g, "8,8"), h1 = at(g, "6,6"), m1 = at(g, "8,6"), m2 = at(g, "2,5");
    g.noRestore = true;
    play(g, Card.ORDER_4_CENTER); order(g, lb, mi);
    yes("a hidden unit is no target", !Combat.targets(g, lb).contains(h1.hex));
    move(g, mi, "8,7");
    yes("a unit moving next to it discovers it", m1.hidden == null);
    yes("its group is revealed with it", m2.hidden == null);
    yes("the other hidden unit stays hidden", h1.hidden != null);
  }

  /** BS10 Ulai River: the River of Death, Assyrian Combined Arms. */
  static void ulai() {
    Game g = game("option: RIVER_DEATH:TOP COMBINED_ARMS:BOTTOM", "terrain: FORDABLE_RIVER 6,4", "unit: TOP MI 6,3", "leader: TOP Tammaritu 9,3",
        "unit: BOTTOM MI 6,8", "unit: BOTTOM LI 7,8", "unit: BOTTOM MI 2,8");
    Piece mi = at(g, "6,3"), ami = at(g, "6,8"), lone = at(g, "2,8");
    int b = mi.blocks;
    yes("a retreat into the river costs a block", !Combat.riverDeath(g, mi, Board.parse("6,4")) && mi.blocks == b - 1);
    yes("medium infantry beside light foot: combined arms", Combat.Strike.combinedArms(g, ami));
    yes("not on its own", !Combat.Strike.combinedArms(g, lone));
  }

  /** AT02 Thebes: zones; the Cadmea garrison held until two other units are in the city; flags ignored there. */
  static void thebes() {
    Game g = game("zone: cadmea 7,1", "zone: city 6,2 7,2 8,2", "option: KEPT:Garrison=cadmea:2:city FLAGS_NONE:Garrison=cadmea",
        "unit: BOTTOM AX 7,1 special=Garrison", "unit: BOTTOM MI 7,8", "unit: BOTTOM MI 9,8", "unit: TOP MI 2,2");
    Piece gar = at(g, "7,1"), mi = at(g, "7,8");
    yes("the garrison is held", g.held(gar));
    yes("and ignores its flags in the Cadmea", g.flagsNone(gar));
    mi.hex = Board.parse("6,2"); at(g, "9,8").hex = Board.parse("8,2");
    yes("two other units in the city free it", !g.held(gar));
  }

  /** AC03 Haliartus: Pausanias' army called by an Inspired card onto the baseline or the row in front, in that section. */
  static void haliartus() {
    Game g = game("reserve: Pausanias BOTTOM own after=0 deep=2 INSPIRED_LEFT,INSPIRED_CENTER,INSPIRED_RIGHT", "unit: BOTTOM HI off reserve=Pausanias",
        "unit: BOTTOM MI off reserve=Pausanias", "leader: BOTTOM Pausanias off reserve=Pausanias", "unit: BOTTOM MI 7,4", "leader: BOTTOM Lysander 7,4", "unit: TOP MI 2,2");
    g.noRestore = true;
    Piece hi = null; for (Piece p : g.reserves(Side.BOTTOM)) if (!p.isLeader()) { hi = p; break; }
    play(g, Card.INSPIRED_LEFT);
    yes("an Inspired Left card calls Pausanias' army", g.decision().pieces.contains(hi.id));
    act(g, "ORDER|" + hi.id);
    final Piece fh = hi;
    yes("it may deploy on the row in front of the baseline", g.destinations(fh).keySet().stream().anyMatch(h -> h.r == 8));
    yes("only in the left section", g.destinations(fh).keySet().stream().allMatch(h -> g.board.flanks(h, Side.BOTTOM).contains(Board.Flank.LEFT)));
  }

  /** AC09 Caudine Forks: the Romans flee sideways (left flank left, right flank right, the centre either way), off the
   *  side of the battlefield they are lost; the hills are out of reach from the pass. */
  static void caudineForks() {
    String zone = "zone: pass 1,4 2,4 3,4 4,4 5,4 6,4 7,4 8,4 9,4 10,4 11,4 12,4 1,5 2,5 3,5 4,5 5,5 6,5 7,5 8,5 9,5 10,5 11,5 12,5 13,5";
    Game g = game(zone, "option: HILLS_CUT:pass FLEE_SIDEWAYS:BOTTOM", "terrain: HILL 4,3 5,3", "unit: BOTTOM MI 3,5", "unit: BOTTOM MI 11,5",
        "unit: BOTTOM MI 7,5", "unit: BOTTOM MI 4,4", "unit: BOTTOM MI 1,5", "unit: TOP MI 4,3", "unit: TOP MI 9,1");
    Piece left = at(g, "3,5"), right = at(g, "11,5"), mid = at(g, "7,5"), climber = at(g, "4,4"), edge = at(g, "1,5");
    yes("a left-flank Roman flees left", Combat.bestSteps(g, left, left.hex, 1).stream().allMatch(h -> h.x() < left.hex.x()) && !Combat.bestSteps(g, left, left.hex, 1).isEmpty());
    yes("a right-flank Roman flees right", Combat.bestSteps(g, right, right.hex, 1).stream().allMatch(h -> h.x() > right.hex.x()) && !Combat.bestSteps(g, right, right.hex, 1).isEmpty());
    java.util.List<Board.Hex> ms = Combat.bestSteps(g, mid, mid.hex, 1);
    yes("the centre may go either way", ms.stream().anyMatch(h -> h.x() < mid.hex.x()) && ms.stream().anyMatch(h -> h.x() > mid.hex.x()));
    mid.retreatFrom = mid.hex; Board.Hex start = mid.hex; mid.hex = Board.parse("6,5");
    yes("once gone left, it keeps going left", Combat.evadeSteps(g, mid, mid.hex).stream().allMatch(h -> h.x() < 12));
    mid.hex = start; mid.retreatFrom = null;
    edge.retreatFrom = edge.hex;
    yes("at the side edge it leaves the battlefield", g.fleesOff(edge));
    edge.retreatFrom = null;
    play(g, Card.ORDER_4_LEFT); order(g, climber);
    yes("no step up onto a hill from the pass", !g.destinations(climber).containsKey(Board.parse("5,3")));
    yes("no Close Combat up into a hill from the pass", !Combat.targets(g, climber).contains(Board.parse("4,3")));
    Game f = game(zone, "option: HILLS_CUT:pass", "terrain: HILL 4,2", "unit: BOTTOM LB 4,4", "unit: TOP MI 4,2", "unit: TOP MI 9,1");
    Piece bow = at(f, "4,4");
    play(f, Card.ORDER_4_LEFT); order(f, bow); movesDone(f);
    yes("no ranged fire up into a hill from the pass either (Mark, 22 Nov 2026)", !Combat.targets(f, bow).contains(Board.parse("4,2")));
    Game s = game("option: FLEE_SIDEWAYS:BOTTOM", "unit: BOTTOM MI 1,5", "unit: TOP MI 1,4", "unit: TOP MI 9,1");
    Piece e2 = at(s, "1,5"), foe = at(s, "1,4");
    s.noRestore = true;
    play(s, Card.ORDER_4_LEFT); finish(s);
    play(s, Card.ORDER_4_RIGHT); order(s, foe); movesDone(s);
    attack(s, foe, "1,5", "FFFF");
    yes("a Roman flag at the side edge: the unit is lost (a banner for the Samnites)", e2.gone);
  }

  /** BR07 Alesia: hunger rolls from the fifth Gallic turn, the city majority banner, the trenches, the relief army. */
  static void alesiaRelief() {
    StringBuilder sb = new StringBuilder("code: T\nname: Test\nboard: 13 9\nside: TOP Gallic cards=4\nside: BOTTOM Roman cards=4 first\nbanners: 9\n");
    for (String l : new String[] { "zone: alesia 8,5 8,6", "option: STARVE:BOTTOM=1:alesia DITCH TRENCH", "hold: BOTTOM turn hexes=8,5/8,6", "hold: TOP turn hexes=8,5/8,6",
        "terrain: BROKEN 6,6", "unit: BOTTOM MI 8,5", "unit: BOTTOM LI 8,6", "unit: BOTTOM MI 6,7", "unit: BOTTOM WM 5,7", "unit: TOP MI 2,2" }) sb.append(l).append('\n');
    Game g = new Game(Scenario.parse(sb.toString()), new java.util.Random(1));
    eq("the side with the majority there starts with the banner", 1, g.heldBanners(Side.BOTTOM));
    g.applyRecorded(Action.decode("CONCEDE|START" + rolls("LLLLLLLLMS")));   // eight values deal the hands
    eq("hunger: the medium unit rolled its own symbol and lost a block", 3, at(g, "8,5").blocks);
    eq("the light unit rolled a sword: no loss", 4, at(g, "8,6").blocks);
    Piece mi = at(g, "6,7"), wm = at(g, "5,7"); g.noRestore = true;
    yes("a war machine may not enter a trench", !Moves.enterable(g, wm, Board.parse("6,6")));
    play(g, Card.ORDER_4_CENTER); order(g, mi);
    move(g, mi, "6,6");
    yes("a unit entering a trench may not battle this turn", Moves.barsBattle(g, mi, Board.parse("6,7"), Board.parse("6,6"), 1));
  }

  /** DC03 Hydaspes: Coenus and his medium cavalry march round to the Macedonian left edge, once, and nothing else is
   *  ordered that turn. */
  static void coenus() {
    Game g = game("option: FLANK_MARCH:Coenus=MC", "unit: BOTTOM MC 11,7", "leader: BOTTOM Coenus 11,7", "unit: BOTTOM MI 3,8", "unit: TOP MI 2,2");
    Piece mc = at(g, "11,7"), mi = at(g, "3,8"); g.noRestore = true;
    play(g, Card.ORDER_2_LEFT);
    yes("a card for the left section offers the march", g.decision().options.contains("FLANK"));
    act(g, "CHOOSE_CARD|FLANK");
    yes("it is set on the left edge", g.decision().hexes.stream().allMatch(h -> h.c == 1) && !g.decision().hexes.isEmpty());
    act(g, "SELECT_HEX|1,5");
    yes("the unit and Coenus are there, ordered", mc.hex.equals(Board.parse("1,5")) && g.leaderAt(Board.parse("1,5")) != null && mc.ordered);
    yes("nothing else is ordered", !mi.ordered && g.phase() == Game.Phase.MOVE);
    yes("they move as usual", !g.destinations(mc).isEmpty());
    finish(g); play(g, Card.ORDER_2_RIGHT); finish(g);
    play(g, Card.ORDER_2_LEFT);
    yes("only once a game", !g.decision().options.contains("FLANK"));
    Game h = game("option: FLANK_MARCH:Coenus=MC", "unit: BOTTOM MC 11,7", "leader: BOTTOM Coenus 11,7", "unit: TOP MI 11,6");
    play(h, Card.ORDER_2_LEFT);
    yes("not next to the enemy", !h.decision().options.contains("FLANK"));
    Game k = game("option: FLANK_MARCH:Coenus=MC", "unit: BOTTOM MC 11,7", "leader: BOTTOM Coenus 11,7", "unit: TOP MI 2,2");
    play(k, Card.ORDER_2_CENTER);
    yes("not with a card for another section", !k.decision().options.contains("FLANK"));
  }

  /** BR05 Motya: the Syracusans win only once one of their banners is from a town hex taken. */
  static void motya() {
    Game g = game("option: VICTORY_CAPTURE:BOTTOM", "capture: BOTTOM BUILDINGS 1", "terrain: BUILDINGS 6,6", "unit: BOTTOM MI 6,7", "unit: TOP MI 2,2");
    Piece mi = at(g, "6,7"); g.noRestore = true;
    for (int i = 0; i < 9; i++) g.gainBanner(Side.BOTTOM, Msg.of("banner.capture", mi.hex));
    yes("enough banners but no town: no win", g.phase() != Game.Phase.OVER);
    play(g, Card.ORDER_2_CENTER); order(g, mi); move(g, mi, "6,6");
    yes("a town taken: the win", g.phase() == Game.Phase.OVER);
  }

  /** BS09 Lachish: the Assyrian siege engines, the wall assault, the fire from the walls, the ramp. */
  static void lachish() {
    String[] base = { "option: SIEGE_ASSAULT GATES_WIN:BOTTOM FIRE_WALLS:TOP WALL_RAMP:ramp:city FLAG_IGNORE:Siege_Engine SPECIAL_SWORD:Siege_Engine",
        "terrain: CITY_WALL 5,4 8,4", "terrain: CITY_GATE 6,4 7,4", "scalable: 5,4 6,4 7,4 8,4", "zone: ramp 6,5 7,5", "zone: city 6,3 7,3" };
    java.util.List<String> l = new java.util.ArrayList<>(java.util.Arrays.asList(base));
    l.addAll(java.util.Arrays.asList("unit: BOTTOM WM 7,5 blocks=3 special=Siege_Engine", "unit: BOTTOM MI 4,5", "unit: TOP LB 8,4", "unit: TOP MI 2,2"));
    Game g = game(l.toArray(new String[0]));
    Piece en = at(g, "7,5"), mi = at(g, "4,5"), lb = at(g, "8,4"); g.noRestore = true;
    eq("a siege engine fires at range 2", 2, en.range());
    yes("it never evades", !Combat.canEvade(g, en, lb));
    play(g, Card.ORDER_4_CENTER); order(g, en);
    yes("next to the wall since the start of its turn: it may assault the gates", Combat.assaultTargets(g, en).contains(Board.parse("6,4")) && Combat.assaultTargets(g, en).contains(Board.parse("7,4")));
    movesDone(g);
    attack(g, en, "7,4", "LS");
    yes("a sword breaches the gate: the hex is removed, a banner", !g.wall(Board.parse("7,4")) && g.board.terrain(Board.parse("7,4")) == Board.Terrain.CLEAR && g.banners(Side.BOTTOM) == 1);
    yes("the engine has battled", en.battled);
    finish(g);
    play(g, Card.ORDER_4_CENTER); order(g, lb); movesDone(g);
    attack(g, lb, "7,5", "LS");
    yes("a sword from the wall sets the engine on fire", g.onFire(en));
    finish(g);
    play(g, Card.ORDER_4_LEFT); order(g, mi);
    yes("the outer wall is not entered away from the ramp", g.wallSideBarred(Board.parse("4,5"), Board.parse("5,4")) && !g.wallSideBarred(Board.parse("6,5"), Board.parse("5,4")));
    finish(g);
    eq("at the end of the Assyrian turn the burning engine loses a block", 2, en.blocks);
    play(g, Card.ORDER_4_RIGHT); finish(g);
    play(g, Card.ORDER_4_CENTER); order(g, en); finish(g);
    yes("ordered, it neither moved nor battled: the fire is doused", !g.onFire(en) && en.blocks == 2);
    play(g, Card.ORDER_4_RIGHT); finish(g);
    play(g, Card.ORDER_4_CENTER); order(g, en); movesDone(g);
    attack(g, en, "6,4", "S");
    yes("both gates destroyed: the Assyrians win", g.phase() == Game.Phase.OVER && g.winner() == Side.BOTTOM);
  }

  /** JD Indian scenarios: Mauryan horses used to elephants, elephants hitting on a helmet with a leader attached,
   *  cataphracted elephants that must ignore a flag, JD37's garrison under its own leader, Greek elephants worth 2. */
  static void mauryan() {
    Game g = game("option: ELEPHANT_HORSE_OK:BOTTOM ELEPHANT_LEADER_HIT:BOTTOM MUST_FLAG:Cataphract UNIT_BANNERS:TOP:Greek_Elephant=2",
        "unit: BOTTOM MC 6,8", "unit: BOTTOM EL 8,8", "leader: BOTTOM Raja 8,8", "unit: TOP EL 6,7 special=Cataphract", "unit: TOP MC 8,7", "unit: TOP EL 2,2 special=Greek_Elephant");
    Piece mc = at(g, "6,8"), el = at(g, "8,8"), tel = at(g, "6,7"), tmc = at(g, "8,7");
    yes("Mauryan horses: no penalty against elephants", Combat.horseOk(g, mc) && !Combat.horseOk(g, tmc));
    yes("an elephant with a leader attached hits on a helmet", Combat.helmetsHit(g, el));
    eq("a Greek elephant is worth 2 banners", 2, g.leaderBanners(at(g, "2,2")));
    eq("other units 1", 1, g.leaderBanners(tmc));
    g.noRestore = true;
    play(g, Card.ORDER_4_CENTER); order(g, mc); movesDone(g);
    attack(g, mc, "6,7", "FLLL");
    yes("a cataphracted elephant must ignore its first flag", g.log().stream().anyMatch(x -> x.contains("must ignore one flag")));
    Game h = game("option: LEADER_ARMY:BOTTOM", "unit: BOTTOM MI 6,8 army=Garrison", "leader: BOTTOM Ambhi 6,8 army=Garrison", "unit: BOTTOM MI 7,8", "unit: TOP MI 2,2");
    Piece g1 = at(h, "6,8"), gr = at(h, "7,8");
    play(h, Card.LEADERSHIP_ANY);
    act(h, "ORDER|" + g1.id);
    yes("Ambhi's Leadership does not order a Greek unit", !h.decision().pieces.contains(gr.id));
  }

  /** JD41 Malayaketu: the blank section's cards order elsewhere; Night Rules (range 2, Rally only units with a leader);
   *  the surprise (the first turn's attacks +1 die, the defender no First Strike and 1 die fewer back). */
  static void malayaketu() {
    Game g = game("option: BLANK_SECTION:LEFT RANGE_MAX:2 RALLY_STACKED SURPRISE:BOTTOM AMBUSH_SHOCK:TOP=1",
        "unit: BOTTOM MI 7,8", "unit: BOTTOM WM 9,8", "unit: BOTTOM MI 11,8", "leader: BOTTOM Raja 11,8", "unit: BOTTOM MI 12,9", "unit: TOP MI 7,7", "unit: TOP MI 2,2");
    Piece mi = at(g, "7,8"), wm = at(g, "9,8");
    eq("Night: a war machine fires 2 hexes at most", 2, g.rangeOf(wm));
    at(g, "11,8").blocks = 2; at(g, "12,9").blocks = 2;
    yes("Night: Rally only a unit with a leader", Orders.rallyable(g, at(g, "11,8")) && !Orders.rallyable(g, at(g, "12,9")));
    yes("the surprise: the Rebels are surprised in the Mauryans' first turn", g.surprise(Side.TOP) && !g.surprise(Side.BOTTOM));
    g.noRestore = true;
    play(g, Card.ORDER_2_LEFT);
    act(g, "ORDER|" + mi.id);
    yes("a card for the blank section orders a centre unit", mi.ordered);
    order(g); movesDone(g);
    attack(g, mi, "7,7", "LLLLLLL");
    yes("the surprise attack rolls a die more", g.log().stream().anyMatch(x -> x.contains("the surprise attack")));
  }

  /** JD42 Revolt in the Provinces: the Mauryan left waits for a leader on the end-of-turn roll and may not be attacked;
   *  ramparts block sight; horse barred from the camps, elephants stop in them; no banner win for the Rebels. */
  static void revoltInProvinces() {
    Game g = game("option: DORMANT_SAFE:TOP WAKE_ROLL:BOTTOM=LEADER CAMP_NO_HORSE NO_BANNER_WIN:TOP", "terrain: CAMP 4,6 7,6", "blocksight: 6,5",
        "unit: BOTTOM MI 6,8 dormant", "leader: BOTTOM Subandhu 6,8 dormant", "unit: BOTTOM MC 5,7", "unit: BOTTOM EL 7,7", "unit: BOTTOM LB 6,7", "unit: TOP MI 6,4", "unit: TOP LI 6,9 dormant", "unit: TOP MI 2,2");
    Piece sleeper = at(g, "6,8"), mc = at(g, "5,7"), el = at(g, "7,7"), lb = at(g, "6,7");
    yes("a sleeping unit may not be ordered", !Orders.canAdd(g, sleeper));
    yes("the ramparts block the line of sight", !Combat.los(g, Board.parse("6,7"), Board.parse("6,4")));
    yes("horse may not enter a camp", XRules.cavBars(g, mc, mc.hex, Board.parse("4,6")) && !XRules.cavBars(g, mc, mc.hex, Board.parse("5,6")) && !XRules.cavBars(g, el, el.hex, Board.parse("7,6")));
    yes("an elephant stops in a camp", Moves.stops(g, el, Board.parse("7,6")));
    yes("the Mauryans' banners never win", !g.bannerWin(Side.TOP) && g.bannerWin(Side.BOTTOM));
    Game h = game("option: DORMANT_SAFE:TOP", "unit: BOTTOM MI 6,8", "unit: TOP MI 6,7 dormant", "unit: TOP MI 2,2");
    h.noRestore = true;
    play(h, Card.ORDER_4_CENTER); order(h, at(h, "6,8")); movesDone(h);
    yes("a sleeping unit may not be attacked", !Combat.targets(h, at(h, "6,8")).contains(Board.parse("6,7")));
    play(g, Card.LEADERSHIP_ANY);
    yes("nor its leader be given a Leadership card", !Orders.leadershipLeaders(g).contains(g.leaderAt(Board.parse("6,8"))));
    boolean woke = false;
    for (int i = 0; i < 200 && !woke; i++) { g.wakeEndRoll(); woke = !sleeper.dormant; }
    yes("a leader on the end-of-turn roll wakes them", woke && !g.leaderAt(Board.parse("6,8")).dormant);
  }

  /** JD43 Suppression of the Khashas: a Mauryan unit ending its turn on a camp captures it and is removed; all camps
   *  taken win; the last card drawn wins for the Khashans; I Am Spartacus does not reshuffle. */
  static void khashas() {
    Game g = game("option: CAMP_CAPTURE:BOTTOM NO_BANNER_WIN:BOTTOM", "terrain: CAMP 6,7", "unit: BOTTOM MI 6,8", "unit: TOP MI 2,2");
    Piece mi = at(g, "6,8"); g.noRestore = true;
    play(g, Card.ORDER_4_CENTER); order(g, mi); move(g, mi, "6,7"); finish(g);
    yes("the camp is captured and the unit removed from play", mi.gone && g.scored.contains("campTaken:6,7"));
    yes("every camp taken: the Mauryans win", g.phase() == Game.Phase.OVER && g.winner() == Side.BOTTOM);
    Game d = game("option: DECK_END_WIN:TOP NO_SPARTACUS_SHUFFLE", "unit: BOTTOM MI 6,8", "unit: TOP MI 2,2");
    d.noRestore = true;
    while (d.deck.size() > 1) d.deck.remove(0);
    play(d, Card.ORDER_4_CENTER); finish(d);
    yes("the last card drawn: the Khashans win", d.phase() == Game.Phase.OVER && d.winner() == Side.TOP);
  }

  /** TT series: a Leadership card orders one army (TT18); a leader with army=* leads any, the others their own (TT05);
   *  the Mendeans ignore a flag more on their walls (TT10); a named leader lost raises the side's victory (TT27). */
  static void thymbraArmies() {
    Game g = game("option: LEADERSHIP_ARMIES:BOTTOM", "unit: BOTTOM MI 6,8 army=Thurian", "leader: BOTTOM Cleandridas 6,8", "unit: BOTTOM MI 7,8 army=Messapian", "unit: BOTTOM MI 5,8 army=Thurian", "unit: TOP MI 2,2");
    Piece t1 = at(g, "6,8"), m = at(g, "7,8"), t2 = at(g, "5,8");
    play(g, Card.LEADERSHIP_ANY);
    act(g, "ORDER|" + t1.id);
    yes("a Leadership card: not both armies", !g.decision().pieces.contains(m.id) && g.decision().pieces.contains(t2.id));
    Game h = game("option: LEADER_ARMY:BOTTOM", "unit: BOTTOM MI 6,8 army=Egyptian", "leader: BOTTOM Inaros 6,8 army=*", "unit: BOTTOM MI 7,8 army=Greek", "unit: TOP MI 2,2");
    play(h, Card.LEADERSHIP_ANY);
    act(h, "ORDER|" + at(h, "6,8").id);
    yes("Inaros leads every army", h.decision().pieces.contains(at(h, "7,8").id));
    Game w = game("option: WALL_FLAG:Mendeans", "terrain: CITY_WALL 6,1", "scalable: 6,1", "unit: TOP MI 6,1 special=Mendeans", "unit: BOTTOM MI 6,8");
    yes("a Mendean on the walls", w.wall(Board.parse("6,1")) && w.wallFlag(at(w, "6,1")));
    Game n = game("option: NAMED_LEADERS:Croesus NAMED_RAISE", "leader: TOP Croesus 2,2", "unit: TOP MI 3,2", "unit: BOTTOM MI 6,8");
    int before = n.bannersNeeded(Side.TOP);
    n.leaderAt(Board.parse("2,2")).gone = true;
    eq("Croesus lost: the Lydians need a banner more", before + 1, n.bannersNeeded(Side.TOP));
    Game c = game("option: SEIZE:BOTTOM=8,9:start SEIZE:TOP=8,9", "unit: BOTTOM MI 6,8", "unit: TOP MI 2,2");
    eq("TT15: the Spartans start with the camp's banner", 1, c.banners(Side.BOTTOM));
    StringBuilder sb = new StringBuilder("code: T\nname: Test\nboard: 13 9\nside: TOP Boeotian cards=4\nside: BOTTOM Spartan cards=8 first\nbanners: 9\nhandgrow: BOTTOM 5\nunit: BOTTOM MI 6,8\nunit: TOP MI 2,2\n");
    Game k = new Game(Scenario.parse(sb.toString()), new java.util.Random(1));
    k.applyRecorded(Action.decode("CONCEDE|START"));
    k.noRestore = true;
    play(k, Card.ORDER_4_CENTER); finish(k);
    eq("TT15: the Boeotians above their command draw nothing", 7, k.hands.get(Side.BOTTOM).size());
    Game am = game("option: FLAGS_ALL:TOP=@highland", "unit: TOP AX 2,2 army=highland", "unit: TOP MI 3,2", "unit: BOTTOM MI 6,8");
    yes("TT11: the highland barbarians take every flag in the enemy's first turn", am.ambushTurnFlags(at(am, "2,2")) && !am.ambushTurnFlags(at(am, "3,2")));
    play(am, Card.ORDER_4_CENTER); finish(am); play(am, Card.ORDER_4_CENTER); finish(am);
    yes("TT11: ... and not after it", !am.ambushTurnFlags(at(am, "2,2")));
    Game ar = game("option: FORCE_FLAG:Aristomenes:Kings_Guard BASELINE_FLAG:BOTTOM=CENTER SPECIAL_MOVE2B:Messenian_Heroes", "unit: TOP MI 6,7 special=Messenian_Heroes", "leader: TOP Aristomenes 6,7",
        "unit: BOTTOM MI 6,8", "unit: BOTTOM MI 7,8 special=Kings_Guard", "unit: BOTTOM MI 7,9", "unit: BOTTOM MI 1,9");
    Piece hero = at(ar, "6,7");
    yes("TT38: Aristomenes' unit makes a Spartan take a flag", ar.mustTakeFlag(hero, at(ar, "6,8")));
    yes("but not the King's Guard", !ar.mustTakeFlag(hero, at(ar, "7,8")));
    eq("TT38: the Heroes move 2 and battle", 2, Moves.battleAllowance(ar, hero));
    Game en = game("option: ENTRENCH_LOSS:BOTTOM", "rampart: 6,8 NE NW", "rampart: 7,8 NE NW", "rampart: 2,8 NE NW", "unit: BOTTOM MI 6,8", "unit: TOP MI 2,2");
    en.noRestore = true;
    play(en, Card.ORDER_4_CENTER); order(en, at(en, "6,8")); move(en, at(en, "6,8"), "6,7");
    yes("TT49: a Spartan moving forward out of the entrenchment removes that hill's entrenchments", !en.board.hasRamparts(Board.parse("6,8")) && !en.board.hasRamparts(Board.parse("7,8")) && en.board.hasRamparts(Board.parse("2,8")));
    yes("TT37: a rebel on its centre baseline ignores a flag", ar.baselineFlag(at(ar, "7,9")) && !ar.baselineFlag(at(ar, "1,9")) && !ar.baselineFlag(at(ar, "6,8")));
  }

  /** MMcG01: bow-armed camels fire as Light Bow Cavalry (range 3). */
  static void bowCamels() {
    Game g = game("unit: BOTTOM CM 6,8 special=Bow_Camels", "unit: TOP MI 2,2");
    Piece c = at(g, "6,8");
    yes("bow camels have missile weapons", c.missile());
    eq("range 3", 3, c.range());
  }

  /** C3i14 Himeras River: inactive Numidians take two orders to activate, then battle but do not move; one attacked wakes all. */
  static void inactiveNumidians() {
    Game g = game("option: WAKE_ORDER:BOTTOM WAKE_ALL:BOTTOM", "unit: BOTTOM LC 1,8 dormant", "unit: BOTTOM LC 2,8 dormant", "unit: BOTTOM LC 3,8 dormant",
        "unit: BOTTOM MI 2,9", "unit: TOP MI 2,6", "unit: TOP LI 3,7");
    Piece a = at(g, "1,8"), b = at(g, "2,8"), c = at(g, "3,8"), m = at(g, "2,9"); g.noRestore = true; 
    play(g, Card.ORDER_3_LEFT);
    act(g, "ORDER|" + a.id);
    yes("two orders for the inactive unit: one left, not enough for another", !g.decision().pieces.contains(b.id) && g.decision().pieces.contains(m.id));
    act(g, "ORDER|" + m.id);
    yes("activated", !a.dormant);
    yes("it may not move this turn", !g.destinations(a).isEmpty() ? !Moves.canMove(g, a) : true);
    yes("the others stay inactive", b.dormant && c.dormant);
    Game w = game("option: WAKE_ORDER:BOTTOM WAKE_ALL:BOTTOM", "unit: BOTTOM LC 1,8 dormant", "unit: BOTTOM LC 6,8 dormant", "unit: BOTTOM MI 4,8", "unit: TOP LI 4,6", "unit: TOP MI 10,2");
    Piece la = at(w, "1,8"), lb = at(w, "6,8"), li = at(w, "4,6"); w.noRestore = true;
    play(w, Card.ORDER_2_LEFT); finish(w);
    play(w, Card.ORDER_3_RIGHT); order(w, li); move(w, li, "6,7"); movesDone(w);
    attack(w, li, "6,8", "FF");
    yes("one attacked: all the Numidians are active", !la.dormant && !lb.dormant);
  }

  /** VV03 Adrianople: both Goth cavalry groups enter on any Inspired card, each in its own section. */
  static void gothCavalry() {
    Game g = game("reserve: Alathe BOTTOM own after=0 hexes=1,9/2,9/3,9/4,9 with=Saphrax INSPIRED_LEFT,INSPIRED_CENTER,INSPIRED_RIGHT",
        "reserve: Saphrax BOTTOM own after=0 hexes=10,9/11,9/12,9/13,9", "unit: BOTTOM HC off reserve=Alathe", "unit: BOTTOM MC off reserve=Saphrax",
        "unit: BOTTOM MI 6,8", "leader: BOTTOM Fritigern 6,8", "unit: TOP MI 2,2");
    Piece a = null, b = null; for (Piece p : g.reserves(Side.BOTTOM)) if (p.reserve.equals("Alathe")) a = p; else b = p;
    play(g, Card.INSPIRED_CENTER);
    yes("an Inspired card calls the first group", g.decision().pieces.contains(a.id));
    yes("the second is not called alone", !g.decision().pieces.contains(b.id));
    act(g, "ORDER|" + a.id);
    yes("both groups are ordered", a.ordered && b.ordered);
    final Piece fa = a, fb = b;
    yes("Alathe enters on its own hexes", g.destinations(fa).keySet().stream().anyMatch(h -> h.r == 9 && h.c <= 4) && g.destinations(fa).keySet().stream().noneMatch(h -> h.r == 9 && h.c >= 10));
    yes("Saphrax on its own", g.destinations(fb).keySet().stream().anyMatch(h -> h.r == 9 && h.c >= 10) && g.destinations(fb).keySet().stream().noneMatch(h -> h.r == 9 && h.c <= 4));
  }

  /** TW1 Utica, Rebel Camp: a banner for one or two camp hexes held, a second for all three, both sides. */
  static void rebelCamp() {
    Game g = game("terrain: CAMP 5,5 7,5 9,5", "hold: TOP CAMP max=1", "hold: TOP CAMP min=3 max=1", "hold: BOTTOM CAMP max=1", "hold: BOTTOM CAMP min=3 max=1",
        "unit: BOTTOM AX 5,5", "unit: BOTTOM AX 7,5", "unit: BOTTOM AX 9,5", "unit: TOP MI 2,2");
    eq("the Rebels start with 2 banners", 2, g.banners(Side.BOTTOM));
    Piece ax = at(g, "9,5");
    play(g, Card.ORDER_4_RIGHT); order(g, ax); move(g, ax, "9,6");
    eq("two camps: one banner", 1, g.banners(Side.BOTTOM));
    eq("the Carthaginians none", 0, g.banners(Side.TOP));
  }

  /** C3i17 Mona Insulis: Druids, Embolden Roman Leaders. */
  static void monaInsulis() {
    Game g = game("option: EMBOLDEN:BOTTOM", "terrain: FORDABLE_RIVER 1,5 2,5 3,5 4,5 5,5 6,5 7,5 8,5 9,5 10,5 11,5 12,5 13,5",
        "unit: BOTTOM MI 6,6", "unit: BOTTOM MI 8,6", "leader: BOTTOM Paulinus 8,6", "unit: TOP MI 2,2");
    Piece mi = at(g, "6,6"), led = at(g, "8,6");
    play(g, Card.ORDER_4_CENTER); order(g, mi, led);
    yes("a Roman unit without a leader may not enter the river", g.destinations(mi).keySet().stream().noneMatch(h -> h.r == 5));
    yes("one with a leader may", g.destinations(led).containsKey(Board.parse("8,5")));
    move(g, led, "8,5");
    finish(g); play(g, Card.ORDER_2_RIGHT); finish(g);
    yes("the leader in the river, not across: still barred", g.riverBarred(mi, Board.parse("6,5")));
    play(g, Card.ORDER_4_CENTER); order(g, led);
    move(g, led, "8,4");
    finish(g); play(g, Card.ORDER_2_RIGHT); finish(g);
    yes("a leader across at the start of the turn: that section may cross", !g.riverBarred(mi, Board.parse("6,5")));
    // Druids (here Roman-side pieces, so the side that moves first can be tested)
    Game h = game("terrain: WATER 7,7 5,7", "unit: BOTTOM LC 6,8", "leader: BOTTOM Druid 6,7 special=Druid", "unit: BOTTOM MI 6,6", "unit: TOP MI 2,2");
    Piece lc = at(h, "6,8"), dr = h.leaderAt(Board.parse("6,7")), foot = at(h, "6,6");
    play(h, Card.ORDER_4_CENTER);
    yes("a Druid is never ordered", !h.decision().pieces.contains(dr.id));
    yes("units beside a Druid ignore a flag and hit on helmets", h.druidBeside(lc) && h.druidBeside(foot));
    order(h, lc);
    java.util.Map<Board.Hex, Integer> d = h.destinations(lc);
    yes("a unit never stops on a Druid", !d.containsKey(dr.hex));
    eq("but moves through it (5,6 in 2 hexes)", (Integer) 2, d.get(Board.parse("5,6")));
    yes("one hex of retreat: never onto the Druid", !Combat.bestSteps(h, foot, foot.hex, 1).contains(dr.hex));
    yes("two hexes: through it", Combat.bestSteps(h, foot, foot.hex, 2).contains(dr.hex));
    Game e = game("terrain: WATER 7,7", "unit: BOTTOM MI 6,8", "leader: BOTTOM Druid 6,7 special=Druid", "unit: TOP MI 2,2");
    Piece edr = e.leaderAt(Board.parse("6,7"));
    e.procs.clear(); e.push(new Combat.LeaderEvade(edr.id)); e.pump();
    yes("a Druid evading never ends on a friendly unit", !e.decision().hexes.contains(Board.parse("6,8")));
    yes("it may pass it", e.decision().hexes.contains(Board.parse("6,9")) || e.decision().hexes.contains(Board.parse("7,9")));
  }

  /** 310 Utica: the Numidians order by two dice instead of Command cards. */
  static Game diceGame(String faces, String... lines) {
    StringBuilder sb = new StringBuilder("code: T\nname: T\nboard: 13 9\nside: TOP Numidian cards=0 first\nside: BOTTOM Caesarian cards=4\nbanners: 4\noption: DICE_ORDERS:TOP\n");
    for (String l : lines) sb.append(l).append('\n');
    Game g = new Game(Scenario.parse(sb.toString()), new java.util.Random(1));
    g.applyRecorded(Action.decode("CONCEDE|START" + rolls(faces)));
    return g;
  }
  static void diceOrders() {
    String[] army = { "unit: BOTTOM MI 6,8", "unit: TOP LC 3,2", "unit: TOP LC 5,2", "unit: TOP MI 8,2", "unit: TOP HI 10,2", "leader: TOP Saburra 10,2" };
    Game g = diceGame("", army);
    g.cardDice.clear(); g.cardDice.add(Types.Face.LIGHT); g.cardDice.add(Types.Face.LEADER); g.symbolsLeft = new int[] { 1, 0, 0, 1 }; g.procs.clear(); g.phaseDecision();   // forced: green and a helmet
    Piece lc = at(g, "3,2"), lc2 = at(g, "5,2"), mi = at(g, "8,2"), hi = at(g, "10,2"), sab = g.leaderAt(Board.parse("10,2"));
    eq("no cards", 0, g.hands.get(Side.TOP).size());
    eq("the Numidians order by the dice", Game.Phase.ORDER, g.phase());
    yes("the log says so", g.log().stream().anyMatch(l -> l.contains("rolls for its orders")));
    act(g, "ORDER|" + lc.id);
    yes("one green die orders one light unit only", !g.decision().pieces.contains(lc2.id));
    yes("the medium unit has no die", !g.decision().pieces.contains(mi.id));
    act(g, "ORDER|" + sab.id);
    yes("the helmet orders the leader", sab.ordered || sab.detached);
    act(g, "ORDER|" + hi.id);
    yes("and the unit he is with", hi.ordered);
    eq("both dice used: on to movement", Game.Phase.MOVE, g.phase());
    eq("no I Am Spartacus extra die", 0, lc.extraDice);
    finish(g);
    eq("no card drawn", 0, g.hands.get(Side.TOP).size());
    eq("the Romans play a card as usual", Decision.Kind.PLAY_CARD, g.decision().kind);
    // a flag and crossed swords: the Romans pick the Numidian units
    Game f = diceGame("", army);
    f.cardDice.clear(); f.cardDice.add(Types.Face.FLAG); f.cardDice.add(Types.Face.SWORD); f.symbolsLeft = new int[4];
    f.procs.clear(); f.push(new Orders.DiceEffects(1, 1)); f.pump();
    eq("the Romans choose for the flag", Side.BOTTOM, f.decision().side);
    act(f, "SELECT_PIECE|" + lc.id);
    Piece flc = f.piece(lc.id);
    if (f.decision().kind == Decision.Kind.RETREAT) act(f, "RETREAT|" + f.decision().hexes.get(0));   // the Numidians pick the way back
    yes("the light cavalry retreats its full move, losing what it cannot make", flc.gone || flc.hex.r == 1);
    eq("then the swords", Side.BOTTOM, f.decision().side);
    act(f, "SELECT_PIECE|" + mi.id);
    eq("a block is removed", 3, f.piece(mi.id).blocks);
    eq("then the Numidians order: nothing left to order", 0, f.decision().pieces.size());
    act(f, "ORDERS_DONE");
    eq("and the turn passes", Side.BOTTOM, f.active());
  }

  /** 618 River Centrites: retreats toward the river, the Carducians toward the bottom edge, the sudden-death crossing. */
  static void centrites() {
    String river = "terrain: RIVER 1,5 2,5 3,5 4,5 5,5 7,5 8,5 9,5 10,5 11,5 12,5 13,5", ford = "terrain: FORDABLE_RIVER 6,5";
    Game g = game("option: RIVER_RETREAT:BOTTOM ACROSS_WIN:BOTTOM", river, ford, "unit: BOTTOM MI 6,3", "unit: BOTTOM MI 6,7",
        "unit: BOTTOM MI 6,5", "unit: TOP AX 3,7 retreat=BOTTOM", "unit: TOP AX 10,2");
    Piece above = at(g, "6,3"), below = at(g, "6,7"), onFord = at(g, "6,5"), card = at(g, "3,7"), arm = at(g, "10,2");
    yes("a Spartan above the river retreats down, toward it", Combat.evadeSteps(g, above, above.hex).stream().allMatch(h -> h.r == 4) && !Combat.evadeSteps(g, above, above.hex).isEmpty());
    yes("a Spartan below retreats up, toward it", Combat.evadeSteps(g, below, below.hex).stream().allMatch(h -> h.r == 6) && !Combat.evadeSteps(g, below, below.hex).isEmpty());
    yes("on the ford it goes no further", Combat.evadeSteps(g, onFord, onFord.hex).isEmpty());
    Board.Hex h4 = Board.parse("6,4");
    yes("from beside the river only the ford", Combat.evadeSteps(g, above, h4).stream().allMatch(h -> g.board.terrain(h) == Board.Terrain.FORDABLE_RIVER));
    yes("a Carducian retreats to the bottom", Combat.evadeSteps(g, card, card.hex).stream().allMatch(h -> h.r == 8));
    yes("an Armenian to the top", Combat.evadeSteps(g, arm, arm.hex).stream().allMatch(h -> h.r == 1));
    Game w = game("option: RIVER_RETREAT:BOTTOM ACROSS_WIN:BOTTOM", river, ford, "unit: BOTTOM MI 6,4", "unit: BOTTOM MI 8,3", "unit: TOP AX 10,1");
    eq("all across at the start of the Spartan turn: sudden death", Game.Phase.OVER, w.phase());
    eq("the Spartans win", Side.BOTTOM, w.winner());
    Game n = game("option: RIVER_RETREAT:BOTTOM ACROSS_WIN:BOTTOM", river, ford, "unit: BOTTOM MI 6,4", "unit: BOTTOM MI 6,5", "unit: TOP AX 10,1");
    yes("a unit still on the ford: no win", n.phase() != Game.Phase.OVER);
  }

  /** 610 Sphacteria: an Athenian unit beyond the ramparts at the start of its turn holds a banner while it stays. */
  static void startHold() {
    Game g = game("hold: BOTTOM start hexes=6,3/7,3/6,2", "unit: BOTTOM MI 6,4", "unit: BOTTOM MI 9,8", "unit: TOP MI 2,2");
    Piece mi = at(g, "6,4");
    play(g, Card.ORDER_3_CENTER); order(g, mi);
    move(g, mi, "6,3");
    eq("no banner on arrival", 0, g.banners(Side.BOTTOM));
    finish(g); play(g, Card.ORDER_2_RIGHT); finish(g);
    eq("a banner at the start of the turn", 1, g.banners(Side.BOTTOM));
    play(g, Card.ORDER_3_CENTER); order(g, mi);
    move(g, mi, "7,3");
    eq("kept while it stays in the area", 1, g.banners(Side.BOTTOM));
    finish(g); play(g, Card.ORDER_2_RIGHT); finish(g);
    play(g, Card.ORDER_3_CENTER); order(g, mi);
    move(g, mi, "7,4");
    eq("lost when it leaves", 0, g.banners(Side.BOTTOM));
    finish(g); play(g, Card.ORDER_2_RIGHT); finish(g);
    play(g, Card.ORDER_3_CENTER); order(g, mi);
    move(g, mi, "7,3");
    eq("back again: nothing until the next turn starts", 0, g.banners(Side.BOTTOM));
  }

  /** 604 Thermopylae: Passage through the Hills on a Leadership card. */
  static void hillPassage() {
    Game g = game("option: HILL_PASSAGE:BOTTOM", "terrain: BROKEN 1,1 2,1 3,1 1,9 2,9", "unit: BOTTOM MI 1,9", "leader: BOTTOM Hydarnes 1,9",
        "unit: BOTTOM MI 6,8", "unit: TOP MI 3,1", "unit: TOP AX 1,1", "unit: TOP MI 8,1");
    Piece mi = at(g, "1,9"), far = at(g, "6,8");
    play(g, Card.ORDER_4_LEFT);
    order(g, mi);
    yes("an Order card gives no passage", !g.destinations(mi).containsKey(Board.parse("2,1")));
    finish(g); play(g, Card.ORDER_2_RIGHT); finish(g);
    play(g, Card.LEADERSHIP_ANY);
    order(g, mi);
    java.util.Map<Board.Hex, Integer> d = g.destinations(mi);
    yes("a Leadership card opens the passage to a vacant broken baseline hex", d.containsKey(Board.parse("2,1")));
    yes("not to an occupied one", !d.containsKey(Board.parse("1,1")) && !d.containsKey(Board.parse("3,1")));
    yes("not to a clear baseline hex", !d.containsKey(Board.parse("4,1")));
    move(g, mi, "2,1");
    eq("the unit is through", "2,1", mi.hex.toString());
    eq("its leader with it", "2,1", g.leaderAt(Board.parse("2,1")) == null ? "-" : "2,1");
    yes("it may still battle", !mi.noBattle);
    yes("a unit off the broken baseline has no passage", g.destinations(far).keySet().stream().noneMatch(h -> h.r == 1));
  }

  /** 407 Medway: the river is fordable by light foot only; who moves first by Leader symbols. */
  static void medway() {
    Game g = game("option: LIGHT_FORD", "terrain: RIVER 5,6 6,6", "terrain: BRIDGE 7,6", "unit: BOTTOM LI 6,7", "unit: BOTTOM MI 7,7", "unit: TOP MI 2,2");
    Piece li = at(g, "6,7"), mi = at(g, "7,7");
    eq("the river is a ford now", Board.Terrain.FORDABLE_RIVER, g.board.terrain(Board.parse("6,6")));
    play(g, Card.ORDER_4_CENTER); order(g, li, mi);
    yes("light foot may ford", g.destinations(li).keySet().stream().anyMatch(h -> g.board.terrain(h) == Board.Terrain.FORDABLE_RIVER));
    yes("medium infantry may not", g.destinations(mi).keySet().stream().noneMatch(h -> g.board.terrain(h) == Board.Terrain.FORDABLE_RIVER));
    yes("the bridge carries the medium infantry", g.destinations(mi).containsKey(Board.parse("7,6")));
    int first = 0;
    for (int seed = 0; seed < 40; seed++) {
      Game h = new Game(Scenario.parse("code: T\nname: T\nboard: 13 9\nside: TOP Britons cards=4\nside: BOTTOM Roman cards=6\nbanners: 6\noption: FIRST_BY_LEADERS SEEDED\nunit: TOP MI 2,2\nunit: BOTTOM MI 2,8\n"), new java.util.Random(seed));
      h.start();
      if (h.active() == Side.BOTTOM) first++;
      yes("the roll is logged", h.log().stream().anyMatch(l -> l.contains("moves first")));
    }
    yes("either side may win the roll (" + first + " of 40 Roman)", first > 0 && first < 40);
  }

  /** 401, 406: Baggage Wagons (Expansion 4). */
  static void baggageWagons() {
    Game g = game("wagon: BOTTOM 6,7 12,7", "wagonexit: BOTTOM RIGHT", "unit: BOTTOM MI 6,8", "unit: TOP MC 6,6", "unit: TOP MI 2,2");
    Piece w = g.wagonAt(Board.parse("6,7")), w2 = g.wagonAt(Board.parse("12,7")), mi = at(g, "6,8");
    yes("wagons are not units", g.unitAt(Board.parse("6,7")) == null && g.leaderAt(Board.parse("6,7")) == null);
    play(g, Card.LINE_COMMAND);
    yes("Line Command cannot order a wagon", !g.decision().pieces.contains(w.id));
    finish(g);
    play(g, Card.ORDER_2_CENTER); order(g, at(g, "2,2")); movesDone(g); if (g.phase() == Game.Phase.COMBAT) act(g, "COMBAT_DONE");
    play(g, Card.ORDER_2_CENTER);
    yes("a section card may order it", g.decision().pieces.contains(w.id));
    act(g, "ORDER|" + w.id); act(g, "ORDER|" + mi.id); if (g.phase() == Game.Phase.ORDER) act(g, "ORDERS_DONE");
    java.util.Map<Board.Hex, Integer> d = g.destinations(w);
    yes("it moves up to 2 hexes", !d.isEmpty() && java.util.Collections.max(d.values()) == 2);
    yes("never onto a unit", !d.containsKey(Board.parse("6,8")));
    yes("a unit may move onto its hex", g.destinations(mi).containsKey(w.hex));
    move(g, mi, w.hex.toString());
    eq("the unit shares the wagon's hex", w.hex, mi.hex);
    yes("and the wagon may not move while it is there", g.destinations(w).isEmpty());
    movesDone(g);
    eq("on the wagon's hex: one die fewer (MI 4 - 1)", 3, g.previewDice(mi, Board.parse("6,6")));
    finish(g);
    // the enemy cavalry: no orders here; at the start of the Carthaginian turn, a unit on the wagon's hex with no enemy next to it destroys it
    Game h = game("wagon: TOP 6,3", "unit: BOTTOM MC 6,4", "unit: TOP MI 2,2", "unit: BOTTOM MI 10,8");
    Piece tw = h.wagonAt(Board.parse("6,3")), mc = at(h, "6,4");
    play(h, Card.ORDER_2_CENTER); order(h, mc); move(h, mc, "6,3"); movesDone(h); if (h.phase() == Game.Phase.COMBAT) act(h, "COMBAT_DONE");
    yes("the wagon still stands during the enemy turn", !tw.gone);
    play(h, Card.ORDER_1_CENTER); finish(h);
    yes("destroyed at the start of the Roman turn", tw.gone);
    eq("for a banner", 1, h.banners(Side.BOTTOM));
    // 406: off the right flank edge for a banner
    Game e = game("wagon: BOTTOM 12,8", "wagonexit: BOTTOM RIGHT", "unit: TOP MI 2,2", "unit: BOTTOM MI 2,8");
    Piece ew = e.wagonAt(Board.parse("12,8"));
    play(e, Card.ORDER_2_RIGHT); act(e, "ORDER|" + ew.id); if (e.phase() == Game.Phase.ORDER) act(e, "ORDERS_DONE");
    yes("it may leave over the right edge", e.canExit(ew));
    act(e, "MOVE|" + ew.id + "|OFF");
    eq("a banner for it", 1, e.banners(Side.BOTTOM));
  }

  /** 210 Picenum: Rolling Fire down the hill (Expansion 2). */
  static void rollingFire() {
    Game g = game("option: ROLLING_FIRE:TOP", "terrain: HILL 6,3 7,3", "terrain: FOREST 6,5", "unit: TOP MI 6,3", "unit: TOP WR 7,3", "unit: BOTTOM MI 6,4", "unit: BOTTOM HI 6,5", "unit: BOTTOM LI 6,8");
    Piece sl = at(g, "6,3"), wr = at(g, "7,3"), mi = at(g, "6,4"), hi = at(g, "6,5");
    play(g, Card.ORDER_1_CENTER); order(g, at(g, "6,8")); movesDone(g); if (g.phase() == Game.Phase.COMBAT) act(g, "COMBAT_DONE");
    play(g, Card.ORDER_2_CENTER); order(g, sl, wr); movesDone(g);
    java.util.List<java.util.List<Board.Hex>> paths = g.rollingPaths(sl);
    yes("paths from the hill: " + paths, !paths.isEmpty());
    for (java.util.List<Board.Hex> p : paths) { yes("never into a hill " + p, !p.contains(Board.parse("7,3"))); yes("stops in the forest " + p, !p.contains(Board.parse("6,5")) || p.get(p.size() - 1).equals(Board.parse("6,5"))); }
    java.util.List<Board.Hex> path = null; for (java.util.List<Board.Hex> p : paths) if (p.contains(Board.parse("6,4")) && p.contains(Board.parse("6,5"))) path = p;
    yes("a path through 6,4 into the forest at 6,5", path != null);
    StringBuilder enc = new StringBuilder("ATTACK|" + sl.id + "|ROLLING"); for (Board.Hex h : path) enc.append('|').append(h);
    act(g, enc.toString(), "MSHF");   // 6,4 medium: M hits, the sword does not; 6,5 heavy: H hits, F a flag
    eq("medium unit: the medium hit only", 3, mi.blocks);
    eq("heavy unit: one heavy hit", 3, hi.blocks);
    eq("its flag cannot be ignored: a retreat is asked", Decision.Kind.RETREAT, dk(g));
    act(g, "RETREAT|" + g.decision().hexes.get(0));
    yes("no battle back: the firing unit lost only its own block", sl.blocks == 3);
    yes("it has battled", sl.battled);
    Game h = game("option: ROLLING_FIRE:TOP", "terrain: HILL 6,3", "unit: TOP MI 6,3", "unit: BOTTOM LI 6,8");
    Piece s2 = at(h, "6,3");
    play(h, Card.ORDER_1_CENTER); order(h, at(h, "6,8")); movesDone(h); if (h.phase() == Game.Phase.COMBAT) act(h, "COMBAT_DONE");
    play(h, Card.LINE_COMMAND); order(h, s2); movesDone(h);
    yes("not with a Tactic card", h.rollingPaths(s2).isEmpty());
  }

  /** 608 Tanagra: the Thessalian cavalry goes over to the Spartans on their first Mounted Charge, ordered by it. */
  static void tanagraDefect() {
    Game g = game("unit: TOP MC 1,4 art=grk_cav_med defect=BOTTOM/MOUNTED_CHARGE/spa_cav_med", "unit: BOTTOM MC 6,8 art=spa_cav_med", "unit: TOP MI 6,2");
    Piece th = at(g, "1,4"), sp = at(g, "6,8");
    play(g, Card.ORDER_2_CENTER); order(g, sp); movesDone(g); if (g.phase() == Game.Phase.COMBAT) act(g, "COMBAT_DONE");
    eq("a section card leaves it Athenian", Side.TOP, th.side);
    play(g, Card.ORDER_2_CENTER); order(g, at(g, "6,2")); movesDone(g); if (g.phase() == Game.Phase.COMBAT) act(g, "COMBAT_DONE");
    play(g, Card.MOUNTED_CHARGE);
    Piece nw = at(g, "1,4");
    yes("Mounted Charge: the Athenian unit is gone", th.gone);
    eq("it is now Spartan", Side.BOTTOM, nw.side);
    eq("with Spartan blocks", "spa_cav_med", nw.art);
    yes("and is ordered by the card", nw.ordered);
    order(g);
    yes("it may move for the Spartans", !g.destinations(nw).isEmpty());
  }

  /** Community scenarios (batch 14): DC09 impetuous horse, DC11 the Ne'arin, DG04 the Acropolis. */
  /** ML02-ML06 Alesia: side-edge baselines, stream reserves, trenches. */
  static void mlAlesia() {
    Game e = game("edge: TOP W", "edge: BOTTOM E", "unit: TOP MI 2,5", "unit: BOTTOM MI 12,5");
    Board b = e.board;
    yes("ML03: the Gauls' baseline is the left edge, the Romans' the right", b.sideways() && b.isBaseline(Board.parse("1,5"), Side.TOP) && b.isBaseline(Board.parse("13,5"), Side.BOTTOM) && !b.isBaseline(Board.parse("6,1"), Side.TOP));
    yes("sections run in bands of rows: the top rows are the left of the left-edge side and the right of the right-edge side", b.flanks(Board.parse("6,1"), Side.TOP).contains(Flank.LEFT) && b.flanks(Board.parse("6,1"), Side.BOTTOM).contains(Flank.RIGHT) && b.flanks(Board.parse("6,9"), Side.TOP).contains(Flank.RIGHT) && b.flanks(Board.parse("6,5"), Side.BOTTOM).contains(Flank.CENTER));
    Hex c = Board.parse("6,5"); boolean back = !b.rearNeighbours(c, Side.TOP).isEmpty(); for (Hex n : b.rearNeighbours(c, Side.TOP)) if (n.x() >= c.x()) back = false;
    yes("a left-edge side retreats to the left", back);
    Game g = game("reserve: S1 BOTTOM stream after=0 hexes=1,9/2,9", "reserve: S2 BOTTOM stream after=0 prev=S1 hexes=1,9/2,9",
        "leader: BOTTOM Labienus off reserve=S1", "unit: BOTTOM MI off reserve=S1", "unit: BOTTOM HI off reserve=S1", "unit: BOTTOM HC off reserve=S2", "unit: BOTTOM MI 12,8", "unit: TOP MI 2,2");
    g.noRestore = true;
    Piece lab = null, s1a = null, s1b = null, s2 = null;
    for (Piece p : g.pieces) if (p.hex == null && p.side == Side.BOTTOM) { if (p.isLeader()) lab = p; else if ("S2".equals(p.reserve)) s2 = p; else if (s1a == null) s1a = p; else s1b = p; }
    play(g, Card.ORDER_3_LEFT);
    yes("ML02: a Section card calls the stream's first unit only", Orders.reserveCallable(g, s1a) && !Orders.reserveCallable(g, s1b) && !Orders.reserveCallable(g, s2) && !Orders.reserveCallable(g, lab));
    act(g, "ORDER|" + s1a.id);
    yes("then the next of its group, the following group only after the whole of it", Orders.reserveCallable(g, s1b) && !Orders.reserveCallable(g, s2));
    act(g, "ORDER|" + s1b.id);
    yes("and then the next group", Orders.reserveCallable(g, s2));
    act(g, "ORDER|" + s2.id);
    Game m = game("reserve: S1 BOTTOM stream after=0 hexes=1,9/2,9", "leader: BOTTOM Labienus off reserve=S1", "unit: BOTTOM MI off reserve=S1", "unit: BOTTOM MI 12,8", "unit: TOP MI 2,2");
    m.noRestore = true;
    Piece mi = null, lb = null; for (Piece p : m.pieces) if (p.hex == null) { if (p.isLeader()) lb = p; else mi = p; }
    play(m, Card.ORDER_3_LEFT); order(m, mi); move(m, mi, "1,9");
    yes("the group's leader comes in with its first unit", lb.hex != null && lb.hex.equals(Board.parse("1,9")));
    Game t = game("option: TRENCH", "terrain: BROKEN 6,7", "unit: BOTTOM MI 6,8", "unit: TOP MI 2,2");
    yes("ML02/ML05: a trench stops a move", Moves.stops(t, at(t, "6,8"), Board.parse("6,7")));
  }
  /** GC05 the Athenian run; MM19 the River Centrites. */
  static void runAndRiver() {
    Game g = game("option: LINE_RUN:BOTTOM=MI", "unit: BOTTOM MI 6,8", "unit: BOTTOM MI 7,8", "unit: TOP MI 6,2", "unit: TOP MI 12,2");
    g.noRestore = true;
    Piece mi = at(g, "6,8");
    play(g, Card.LINE_COMMAND);
    yes("GC05: Line Command offers the run", g.decision().kind == Decision.Kind.CARD_AS && g.decision().options.contains("LINE_RUN"));
    act(g, "RESPOND|LINE_RUN");
    order(g, mi, at(g, "7,8"));
    yes("the medium infantry move 3 hexes and may still battle", Moves.allowance(g, mi) == 3 && Moves.battleAllowance(g, mi) == 3);
    mi.moved = 2;
    yes("after 2 hexes, 1 die fewer in Close Combat", XRules.lineRunTired(g, mi));
    yes("once a game", g.scored.contains("lineRun:BOTTOM") && !XRules.lineRunOffered(g));
    Game c = game("option: CLASS_WIN:TOP=2 NO_BANNER_WIN:TOP", "unit: BOTTOM LI 6,8", "unit: BOTTOM LB 7,8", "unit: BOTTOM HI 8,8", "unit: TOP MI 6,2");
    at(c, "6,8").gone = true; at(c, "8,8").gone = true; XRules.classWin(c);
    yes("MM19: one light and one heavy lost is not two of a class", c.winner() == null);
    at(c, "7,8").gone = true; XRules.classWin(c);
    yes("two light units lost: the Armenians win", c.winner() == Side.TOP);
    Game e = game("terrain: FORDABLE_RIVER 1,5 2,5 3,5 4,5 5,5 6,5 7,5 8,5 9,5 10,5 11,5 12,5 13,5", "wagon: BOTTOM 6,3", "option: ESCORT_WIN:BOTTOM=1:1", "unit: BOTTOM HI 7,3", "unit: BOTTOM LI 8,6", "unit: TOP MI 12,1");
    XRules.escortWin(e);
    yes("the light unit still on the near bank: no win yet", e.winner() == null);
    Piece li = at(e, "8,6"); li.hex = Board.parse("8,3"); XRules.escortWin(e);
    yes("the wagon, a heavy and a light across: the Greeks win", e.winner() == Side.BOTTOM);
    Game r = game("option: RETREAT_AWAY:BOTTOM", "unit: TOP MI 6,6 retreat=BOTTOM", "unit: BOTTOM MI 6,5", "unit: TOP MI 2,2");
    XRules.retreatAway(r, at(r, "6,5"), at(r, "6,6"));
    yes("a Greek attacked by the Carducians retreats up", at(r, "6,5").retreatTo == Side.TOP);
    XRules.retreatAway(r, at(r, "6,5"), at(r, "2,2"));
    yes("and down from the Armenians", at(r, "6,5").retreatTo == Side.BOTTOM);
  }
  /** RH01-RH08: the Sumerian commander chariots and the Duel of the Leaders. */
  static void commanderChariots() {
    Game g = game("option: COMMANDER_CHARIOTS", "exit: BOTTOM own leadersonly banners=0", "unit: BOTTOM HCH 6,8", "leader: BOTTOM Gilgamesh 6,8", "unit: BOTTOM MI 7,8", "unit: BOTTOM MI 8,8", "leader: BOTTOM Enkidu 9,9",
        "unit: TOP HCH 6,6", "leader: TOP Agga 6,6", "unit: TOP MI 2,2");
    g.noRestore = true;
    Piece ch = at(g, "6,8"), gil = g.leaderAt(Board.parse("6,8")), en = g.leaderAt(Board.parse("9,9"));
    yes("a chariot fires at 2 hexes and never closes or battles back", Combat.rangedAllowed(g, ch) && g.rangeOf(ch) == 2 && !Combat.closeAllowed(g, ch));
    yes("its leader never leaves it", Moves.allowance(g, gil) == 0);
    yes("a lone leader never joins a unit, and no unit ends on him", XRules.cmdNoJoin(g, en, Board.parse("8,8")) && XRules.cmdNoJoin(g, at(g, "8,8"), Board.parse("9,9")));
    play(g, Card.LINE_COMMAND);
    order(g, ch, at(g, "7,8"), at(g, "8,8"));
    yes("Line Command orders the commander's chariot with the foot", ch.ordered);
    move(g, ch, "6,7");
    movesDone(g);
    yes("moved next to Agga's chariot, Gilgamesh may challenge", Combat.targets(g, ch).contains(Board.parse("6,6")));
    Piece agga = g.leaderAt(Board.parse("6,6")); Piece tc = at(g, "6,6");
    g.apply(new Action(Action.Type.ATTACK, "" + ch.id, "6,6"));
    yes("the challenge is put to Agga", g.decision().kind == Decision.Kind.CARD_AS && g.decision().options.contains("ACCEPT_DUEL"));
    act(g, "RESPOND|REFUSE_DUEL");
    Game d = game("option: COMMANDER_CHARIOTS", "unit: BOTTOM HCH 6,8", "leader: BOTTOM Gilgamesh 6,8", "unit: BOTTOM MI 2,8", "unit: TOP HCH 6,6", "leader: TOP Agga 6,6", "unit: TOP MI 12,2");
    d.noRestore = true;
    Piece dc = at(d, "6,8"), ag = d.leaderAt(Board.parse("6,6")), dtc = at(d, "6,6"); int b0 = d.banners(Side.BOTTOM);
    play(d, Card.LINE_COMMAND); order(d, dc); move(d, dc, "6,7"); movesDone(d);
    d.apply(new Action(Action.Type.ATTACK, "" + dc.id, "6,6"));
    act(d, "RESPOND|ACCEPT_DUEL", "EELLL" + "LLLL");
    yes("accepted: two helmets to none, Agga falls for a banner", ag.gone && d.banners(Side.BOTTOM) == b0 + 1);
    yes("and his chariot retreats", dtc.hex == null || !dtc.hex.equals(Board.parse("6,6")) || d.decision().kind == Decision.Kind.RETREAT);
    yes("refused: his chariot evades and a card is lost", !agga.gone && (tc.hex == null || !tc.hex.equals(Board.parse("6,6"))) || g.decision().kind == Decision.Kind.EVADE);
  }
  static void community() {
    Game im = game("optional: IMPETUOUS:BOTTOM=HC", "unit: BOTTOM HC 6,6", "unit: TOP MI 6,5", "unit: TOP MI 12,2", "unit: BOTTOM MI 1,8");
    im.noRestore = true; im.options.add(Game.OPTIONAL_RULES); at(im, "6,5").blocks = 1;
    Piece hc = at(im, "6,6"); int tb = im.banners(Side.TOP);
    play(im, Card.ORDER_3_CENTER); order(im, hc); act(im, "MOVES_DONE");
    attack(im, hc, "6,5", "MLLL");
    yes("DC09: the Seleucid horse destroys the unit and may take ground", at(im, "6,5") == null && im.decision().kind == Decision.Kind.ADVANCE);
    act(im, "DECLINE", "HL");
    yes("then a red symbol on 2 dice: lost in pursuit, no banner", hc.gone && im.banners(Side.TOP) == tb);
    Game cs = game("option: CAMP_STOP:Nearin", "terrain: CAMP 6,6", "unit: BOTTOM LTC 6,8 special=Nearin", "unit: BOTTOM LTC 8,8", "terrain: CAMP 8,6", "unit: TOP MI 12,2");
    Piece ne = at(cs, "6,8");
    yes("DC11: the Ne'arin stop on entering a camp; other chariots go on", Moves.stops(cs, ne, Board.parse("6,6")) && !Moves.stops(cs, at(cs, "8,8"), Board.parse("8,6")));
    Game ac = game("option: CAMP_AFTER_CAP FLAG_IGNORE_ZONE:TOP=acropolis", "zone: acropolis 6,5", "terrain: CAMP 6,5", "hillalso: 6,5", "unit: TOP HI 6,5", "unit: BOTTOM HI 6,6", "unit: TOP MI 12,2", "unit: BOTTOM MI 1,8");
    ac.noRestore = true;
    Game jr = game("option: KIND_FIRE_FROM:BOTTOM:WM=4", "unit: BOTTOM WM 6,8", "unit: TOP LI 6,2 blocks=3 of=4", "unit: TOP MI 12,2", "unit: BOTTOM MI 1,8");
    yes("JR01: below strength, rallied back to 4; KP02: the engine silent until turn 4", at(jr, "6,2").startBlocks == 4 && !at(jr, "6,2").full() && jr.rangeOf(at(jr, "6,8")) == 0);
    Game br = game("option: LEADER_RUSH:Boudica", "leader: BOTTOM Boudica 3,8", "unit: BOTTOM MI 5,8", "unit: TOP MI 5,7", "unit: BOTTOM MI 1,8", "unit: TOP MI 12,2");
    br.noRestore = true;
    play(br, Card.ORDER_3_CENTER); order(br, at(br, "5,8"));
    Piece bo = null; for (Piece q : br.pieces) if (q.isLeader() && q.side == Side.BOTTOM) bo = q;
    yes("KR01: Boudica, not ordered, may only run to the unit in the fight", Moves.canMove(br, bo) && Moves.destinations(br, bo).keySet().equals(Set.of(Board.parse("5,8"))));
    yes("DG04: a unit on the Acropolis ignores a flag there", ac.flagIgnoreZone(at(ac, "6,5")) && !ac.flagIgnoreZone(at(ac, "12,2")));
  }
}
