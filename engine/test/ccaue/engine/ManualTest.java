// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.engine;
import ccue.engine.Side;
import ccue.engine.GameError;

import java.nio.file.*;
import java.util.*;

/** Manual (#32): switching on and off, the Manual changes, replays identical, and play goes on. Prints ALL OK. */
public final class ManualTest {
  static int fails;
  static void check(boolean ok, String what) { if (!ok) { fails++; System.out.println("FAIL " + what); } }
  public static void main(String[] a) throws Exception {
    Scenario sc = Scenario.parse(new String(Files.readAllBytes(Paths.get(a.length > 0 ? a[0] : "engine/src/ccaue/scenarios/001.txt")), "UTF-8"));
    Game g = new Game(sc, new Random(3)); g.start();
    Side s = g.active();
    g.apply(new Action(Action.Type.OVERRIDE, "MANUAL", s.name(), "1", "testing"));
    check(g.manual(s) && g.anyManual() && !g.manual(s.other()), "Manual on");
    boolean refused = false; try { g.apply(new Action(Action.Type.OVERRIDE, "MANUAL", s.name(), "1", "again")); } catch (IllegalArgumentException e) { refused = true; }
    check(refused, "a second Manual on is refused");
    Piece u = null; for (Piece p : g.pieces()) if (p.side == s && !p.isLeader() && p.hex != null && p.blocks > 1) { u = p; break; }
    int b = u.blocks;
    g.apply(new Action(Action.Type.OVERRIDE, "BLOCKS", String.valueOf(u.id), String.valueOf(b - 1), "Manual"));
    check(u.blocks == b - 1, "a hit taken");
    g.apply(new Action(Action.Type.OVERRIDE, "ORDER", String.valueOf(u.id), "1", "Manual"));
    check(u.ordered, "ordered by hand");
    g.apply(new Action(Action.Type.OVERRIDE, "ORDER", String.valueOf(u.id), "0", "Manual"));
    check(!u.ordered, "order cancelled by hand");
    // stage 2: dice by hand, cards, bring back, banners
    Piece foe = null; for (Piece p : g.pieces()) if (p.side == s.other() && !p.isLeader() && p.hex != null) { foe = p; break; }
    check(g.diceByRules(u, foe) >= 0, "dice by the rules");
    int rolls = g.rolls.size();
    g.apply(new Action(Action.Type.OVERRIDE, "ROLL", "4", String.valueOf(u.id), String.valueOf(foe.id), "Manual"));
    check(g.rolls.size() == rolls + 1 && g.rolls.get(g.rolls.size() - 1).faces.size() == 4 && g.rolls.get(g.rolls.size() - 1).hits >= 0, "4 dice at a target, counted");
    check(g.lastStepRevealed(), "a roll by hand is a reveal (secured online)");
    g.apply(new Action(Action.Type.OVERRIDE, "ROLL", "16", "Manual"));
    check(g.rolls.get(g.rolls.size() - 1).faces.size() == 16, "16 dice alone");
    boolean big = false; try { g.apply(new Action(Action.Type.OVERRIDE, "ROLL", "17", "Manual")); } catch (IllegalArgumentException e) { big = true; }
    check(big, "17 dice refused");
    int hand = g.hand(s).size();
    Card first = g.hand(s).get(0);
    g.apply(new Action(Action.Type.OVERRIDE, "DISCARDC", s.name(), first.name(), "Manual"));
    check(g.hand(s).size() == hand - 1 && g.discardPile().contains(first), "a card discarded by name");
    g.apply(new Action(Action.Type.OVERRIDE, "TAKEDISC", s.name(), first.name(), "Manual"));
    check(g.hand(s).contains(first), "taken back from the discards");
    g.apply(new Action(Action.Type.OVERRIDE, "DRAWC", s.name(), "Manual"));
    check(g.hand(s).size() == hand + 1, "a card drawn");
    g.apply(new Action(Action.Type.OVERRIDE, "DISCARDR", s.name(), "Manual"));
    check(g.hand(s).size() == hand, "a card discarded at random");
    u = g.piece(u.id);   // the game's pieces are rebuilt after a reveal
    Board.Hex was = u.hex; g.apply(new Action(Action.Type.OVERRIDE, "REMOVE", String.valueOf(u.id), "Manual"));
    check(g.piece(u.id).gone, "eliminated by hand");
    g.apply(new Action(Action.Type.OVERRIDE, "BACK", String.valueOf(u.id), was.toString(), "Manual"));
    u = g.piece(u.id);
    check(!u.gone && u.blocks == Math.max(u.kind.blocks, u.startBlocks) && was.equals(u.hex), "brought back at full strength");
    g.apply(new Action(Action.Type.OVERRIDE, "BANNERS", s.name(), "1", "Manual"));
    check(g.banners(s) >= 1, "a banner added");
    Game r = Game.replay(sc, g.encodedHistory());
    check(r.log().equals(g.log()) && r.manual(s), "replay identical, still in Manual");
    g.apply(new Action(Action.Type.OVERRIDE, "MANUAL", s.name(), "0", "-"));
    check(!g.anyManual(), "back to the rules");
    check(String.join("\n", g.log()).contains("Manual"), "logged");
    RandomPlayer rp = new RandomPlayer(new Random(5)); int steps = 0;
    for (int i = 0; i < 300 && g.phase() != Game.Phase.OVER; i++) try { g.apply(rp.choose(g)); steps++; } catch (GameError e) { }
    check(steps > 50, "play goes on (" + steps + " steps)");
    check(Game.replay(sc, g.encodedHistory()).log().equals(g.log()), "whole game replays identically");
    stage3(sc);
    wholeTable(sc);
    commandNow();
    System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
  }
  /** Stage 3: Supervised reports, the return-to-rules check, where play resumes, Manual marked; old-form ends replay. */
  static void stage3(Scenario sc) {
    Game g = new Game(sc, new Random(7)); g.start(); Side s = g.active();
    g.apply(new Action(Action.Type.OVERRIDE, "MANUAL", s.name(), "2", "supervised test"));
    check(g.supervised(s), "Supervised on");
    Piece u = null; for (Piece p : g.pieces()) if (p.side == s && !p.isLeader() && p.hex != null) { u = p; break; }
    Board.Hex far = null; for (Board.Hex h : g.board.allHexes()) if (!g.occupied(h) && Board.distance(h, u.hex) > 5) { far = h; break; }
    g.apply(new Action(Action.Type.OVERRIDE, "PLACE", String.valueOf(u.id), far.toString(), "Manual"));
    check(g.log().get(g.log().size() - 1).contains("not a move the rules allow"), "the monitor reports a breach");
    g.apply(new Action(Action.Type.OVERRIDE, "DISCARDC", s.name(), g.hand(s).get(0).name(), "Manual"));
    check(!g.returnCheck(s).isEmpty(), "the return check catches a missing card");
    boolean held = false; try { g.apply(new Action(Action.Type.OVERRIDE, "MANUAL", s.name(), "0", "-", "TURN:" + s.name())); } catch (IllegalArgumentException e) { held = true; }
    check(held && g.manual(s), "Manual stays on until put right");
    g.apply(new Action(Action.Type.OVERRIDE, "DRAWC", s.name(), "Manual"));
    check(g.returnCheck(s).isEmpty(), "the return check passes on a sound position");
    g.apply(new Action(Action.Type.OVERRIDE, "MANUAL", s.name(), "0", "-", "TURN:" + s.name()));
    check(!g.anyManual() && g.decision() != null && g.decision().kind == Decision.Kind.PLAY_CARD && g.decision().side == s, "resumes at the start of the side's turn");
    check(!g.manualSpans().isEmpty() && String.join("\n", g.log()).contains("played in Manual at actions"), "Manual marked");
    check(Game.replay(sc, g.encodedHistory()).log().equals(g.log()), "stage 3 replays identically");
    // an end in the 0.1.35 form (no resume point, no check) still replays
    Game o = new Game(sc, new Random(9)); o.start(); Side t = o.active();
    o.apply(new Action(Action.Type.OVERRIDE, "MANUAL", t.name(), "1", "old"));
    o.apply(new Action(Action.Type.OVERRIDE, "DISCARDC", t.name(), o.hand(t).get(0).name(), "Manual"));
    o.apply(new Action(Action.Type.OVERRIDE, "MANUAL", t.name(), "0", "-"));
    check(!o.anyManual() && Game.replay(sc, o.encodedHistory()).log().equals(o.log()), "an old-form end replays as played");
  }

  /** 0.1.92 (Mark, 19 Nov 2026): the whole table in Manual, on and back in one step each; each army's check still holds. */
  static void wholeTable(Scenario sc) {
    Game g = new Game(sc, new Random(11)); g.start(); Side s = g.active();
    g.apply(new Action(Action.Type.OVERRIDE, "MANUAL", "ALL", "2", "table test"));
    check(g.allManual() && g.manual(s) && g.manual(s.other()) && g.supervised(s) && g.supervised(s.other()), "the whole table in Manual, Supervised");
    boolean again = false; try { g.apply(new Action(Action.Type.OVERRIDE, "MANUAL", "ALL", "1", "again")); } catch (IllegalArgumentException e) { again = true; }
    check(again, "a second table Manual on is refused");
    g.apply(new Action(Action.Type.OVERRIDE, "DISCARDC", s.other().name(), g.hand(s.other()).get(0).name(), "Manual"));
    boolean held = false; try { g.apply(new Action(Action.Type.OVERRIDE, "MANUAL", "ALL", "0", "-", "STAND")); } catch (IllegalArgumentException e) { held = true; }
    check(held && g.allManual(), "the table stays in Manual until every army is put right");
    g.apply(new Action(Action.Type.OVERRIDE, "DRAWC", s.other().name(), "Manual"));
    g.apply(new Action(Action.Type.OVERRIDE, "MANUAL", "ALL", "0", "-", "TURN:" + s.name()));
    check(!g.anyManual() && g.decision().kind == Decision.Kind.PLAY_CARD && g.decision().side == s, "the table back to the rules at the start of a turn");
    check(g.manualSpans().size() == 2, "each army's Manual span is marked");
    check(Game.replay(sc, g.encodedHistory()).log().equals(g.log()), "the table in Manual replays identically");
    // one army switched alone by an older module, then the table: the rest join it
    Game o = new Game(sc, new Random(12)); o.start(); Side t = o.active();
    o.apply(new Action(Action.Type.OVERRIDE, "MANUAL", t.name(), "1", "old"));
    o.apply(new Action(Action.Type.OVERRIDE, "MANUAL", "ALL", "1", "join"));
    check(o.allManual(), "the table joins an army already in Manual");
    boolean bad = false; try { o.apply(new Action(Action.Type.OVERRIDE, "MANUAL", "ALL", "0", "-")); } catch (IllegalArgumentException e) { bad = true; }
    check(bad, "a table end names where play goes on");
  }

  /** #127: Back to the rules checks the hand against what the rules say it holds now: hand growth (006, 313, 615, C3i02,
   *  C3i10), extra cards at a banner count (009), the CDG display, Power of Three's three cards, Epic. In games played by
   *  the rules the check never finds anything to put right; games from before 0.1.69 keep the old check. */
  static void commandNow() throws Exception {
    String[][] cases = { { "006", "" }, { "009", "" }, { "313", "" }, { "615", "" }, { "C3i02", "" }, { "C3i10", "" },
        { "001", "SOLO:CDG" }, { "006", "SOLO:CDG" }, { "009", "SOLO:CDG" }, { "104", "SOLO:CDG,FS_FOG" },
        { "001", "SOLO:PO3" }, { "006", "SOLO:PO3,FS_FOG" }, { "009", "SOLO:PO3" },
        { "001", "" }, { "104", "" }, { "MF18_EPIC_Issus", "" }, { "MF20_EPIC_Hellespont", "" } };
    int positions = 0;
    for (String[] c : cases) {
      Scenario sc = Scenario.parse(new String(Files.readAllBytes(Paths.get("engine/src/ccaue/scenarios/" + c[0] + ".txt")), "UTF-8"));
      for (int seed = 0; seed < 4; seed++) {
        Random r = new Random(seed * 31 + c[0].hashCode()); Game g = new Game(sc, r); RandomPlayer rp = new RandomPlayer(r);
        g.start(c[1].isEmpty() ? Collections.<String>emptySet() : new TreeSet<>(Arrays.asList(c[1].split(","))));
        check(g.options().contains(Game.CMD_NOW), "new games carry " + Game.CMD_NOW);
        String bad = null;
        for (int i = 0; i < 4000 && g.phase() != Game.Phase.OVER; i++) {
          for (Side s : Side.values()) { List<ccue.engine.Msg> l = g.returnCheck(s); positions++; if (!l.isEmpty() && bad == null) bad = c[0] + " " + c[1] + " seed " + seed + " step " + i + " " + g.decision().kind + ": " + g.en(l.get(0)); }
          try { g.apply(rp.choose(g)); } catch (IllegalArgumentException e) { }
        }
        check(bad == null, "a hand played by the rules passes Back to the rules: " + bad);
      }
    }
    // Lake Trasimenus: after the Roman hand has grown, Manual on and straight back to the rules is accepted
    Scenario tr = Scenario.parse(new String(Files.readAllBytes(Paths.get("engine/src/ccaue/scenarios/006.txt")), "UTF-8"));
    Game g = new Game(tr, new Random(4)); g.start(); RandomPlayer rp = new RandomPlayer(new Random(4));
    while (!(g.decision().kind == Decision.Kind.PLAY_CARD && g.decision().side == Side.BOTTOM && g.commandNow(Side.BOTTOM) > 2)) try { g.apply(rp.choose(g)); } catch (IllegalArgumentException e) { }
    check(g.hand(Side.BOTTOM).size() == g.commandNow(Side.BOTTOM) && g.commandNow(Side.BOTTOM) > g.commandCards(Side.BOTTOM), "the Roman hand and Command have grown together");
    g.apply(new Action(Action.Type.OVERRIDE, "MANUAL", "BOTTOM", "1", "test"));
    boolean back = true; try { g.apply(new Action(Action.Type.OVERRIDE, "MANUAL", "BOTTOM", "0", "-", "STAND")); } catch (IllegalArgumentException e) { back = false; }
    check(back && !g.anyManual(), "Lake Trasimenus: back to the rules with the grown hand (#127)");
    // a game from before 0.1.69 (no CMD_NOW) keeps the old check, so it replays as played
    Game old = new Game(tr, new Random(4)); old.apply(new Action(Action.Type.CONCEDE, "START", "FS_PAUSE", Game.EPIC_RULES, "SEEDED"));
    RandomPlayer rq = new RandomPlayer(new Random(4));
    while (!(old.decision().kind == Decision.Kind.PLAY_CARD && old.decision().side == Side.BOTTOM && old.hand(Side.BOTTOM).size() > 2)) try { old.apply(rq.choose(old)); } catch (IllegalArgumentException e) { }
    check(!old.options().contains(Game.CMD_NOW) && !old.returnCheck(Side.BOTTOM).isEmpty(), "a game from before 0.1.69 keeps the old check");
    System.out.println("command now: " + positions + " positions checked");
  }
}
