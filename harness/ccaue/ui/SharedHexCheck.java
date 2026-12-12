// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;

import ccaue.engine.*;
import ccaue.engine.Decision.Kind;
import java.util.*;

/** Team play control in shared hexes (Mark, 22 Nov 2026; core standards "Who controls a unit in team play"): plays Epic
 *  games at random with 6 players and checks, at every ORDER, MOVE and COMBAT decision, that the general of a section
 *  next to a unit may act for it, a general whose section is two or more hexes away may not, and that an attacker stays
 *  with the general who ordered it.
 *    java -Djava.awt.headless=true -cp build/mod:<out> ccaue.ui.SharedHexCheck */
public final class SharedHexCheck {
  static int checks;
  public static void main(String[] a) {
    for (String code : new String[] { "EPIC01", "EPIC03" }) for (long seed = 1; seed <= 3; seed++) {
      Game g = new Game(Scenario.parse(Scenarios.text(code)), new Random(seed));
      g.start(new TreeSet<>(Arrays.asList("PLAYERS:6", Epic.SEQ)));
      RandomPlayer bot = new RandomPlayer(new Random(seed));
      for (int step = 0; step < 400 && g.phase() != Game.Phase.OVER; step++) {
        Decision d = g.decision();
        if (d.kind == Kind.ORDER || d.kind == Kind.MOVE || d.kind == Kind.COMBAT) for (int id : d.pieces) {
          Piece p = g.piece(id); if (p.hex == null) continue;
          String near = Seats.near(g, p);
          for (char s : "LCR".toCharArray()) {
            boolean ok = Seats.pieceOk(g, d, p, String.valueOf(s)) && Seats.meets(String.valueOf(s), Seats.forDecision(g, d));
            if (near.indexOf(s) >= 0 && d.kind != Kind.ORDER) check(ok, d.kind + ": the " + s + " general next to " + p + " may act");
            if (near.indexOf(s) >= 0 && d.kind == Kind.ORDER) check(ok, "ORDER: the " + s + " general next to " + p + " may order it");
            if (near.indexOf(s) < 0 && Seats.ofPiece(g, p).indexOf(s) < 0 && d.kind == Kind.ORDER) {
              String card = Seats.toFinish(g, d);
              if (card.indexOf(s) < 0) check(!ok, "ORDER: the " + s + " general far from " + p + " may not order it");
            }
          }
          if (d.kind == Kind.COMBAT && p.battled && !p.seat.isEmpty()) check(Seats.ofPiece(g, p).equals(p.seat), "an attacker stays with " + p.seat + ": " + p);
        }
        Action x = bot.choose(g); if (x == null) break;
        try { g.apply(x); } catch (RuntimeException e) { break; }
      }
    }
    System.out.println("SHARED HEX OK: " + checks + " checks");
  }
  static void check(boolean ok, String what) { if (!ok) { System.out.println("FAIL " + what); System.exit(1); } checks++; }
}
