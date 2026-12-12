// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;

import ccue.engine.Fair;
import ccaue.vassal.CCAUEModule;
import java.util.*;

/** The check every computer makes of a roll secured between two computers (0.1.129): an honest chain passes, and each
 *  way of bending a roll is caught. Prints ALL OK. */
public final class DiceVerdictCheck {
  static int bad;
  static void is(String want, String got, String what) { if (!Objects.equals(want, got)) { bad++; System.out.println("FAIL " + what + ": " + got + " (want " + want + ")"); } }
  static String proof(String v, String link, String commit) { return v + ":" + link + ":" + commit; }
  public static void main(String[] a) {
    String secret = Fair.secret(), commit = Fair.link(secret, 0);
    Map<String, String> heads = new HashMap<>(), used = new HashMap<>();
    heads.put(commit, commit);
    String c1 = "ATTACK 3 5,6", v1 = Fair.nonce(), l1 = Fair.link(secret, 1);
    is(null, CCAUEModule.verdict(proof(v1, l1, commit), c1, Fair.seed(v1, l1, c1), "BOTTOM", "TOP", heads, used, v1, commit), "honest, roller");
    is("redo", CCAUEModule.verdict(proof(v1, l1, commit), c1, Fair.seed(v1, l1, c1), "BOTTOM", "TOP", heads, used, null, null), "redo of the same step");
    String c2 = "ATTACK 4 7,8", v2 = Fair.nonce(), l3 = Fair.link(secret, 3);
    is("skipped", CCAUEModule.verdict(proof(v2, l3, commit), c2, Fair.seed(v2, l3, c2), "BOTTOM", "TOP", heads, used, null, null), "skipped a number");
    String c3 = "ATTACK 5 9,9", v3 = Fair.nonce(), l4 = Fair.link(secret, 4);
    is(null, CCAUEModule.verdict(proof(v3, l4, commit), c3, Fair.seed(v3, l4, c3), "BOTTOM", "TOP", heads, used, null, null), "next after the skip");
    is("reused", CCAUEModule.verdict(proof(v3, l1, commit), "ATTACK 6 1,1", Fair.seed(v3, l1, "ATTACK 6 1,1"), "BOTTOM", "TOP", heads, used, null, null), "reused number");
    String l5 = Fair.link(secret, 5), c4 = "ATTACK 7 2,2";
    is("result", CCAUEModule.verdict(proof(v3, l5, commit), c4, Fair.nonce(), "BOTTOM", "TOP", heads, used, null, null), "result not from proof");
    String l6 = Fair.link(secret, 6), c5 = "ATTACK 8 3,3", v5 = Fair.nonce();
    is("value", CCAUEModule.verdict(proof(v5, l6, commit), c5, Fair.seed(v5, l6, c5), "BOTTOM", "TOP", heads, used, Fair.nonce(), commit), "not the roller's value");
    String l7 = Fair.link(secret, 7), c6 = "ATTACK 9 4,4";
    is("ownSide", CCAUEModule.verdict(proof(v5, l7, commit), c6, Fair.seed(v5, l7, c6), "TOP", "TOP", heads, used, null, null), "own side secured it");
    String other = Fair.link(Fair.secret(), 0), l8 = Fair.link(secret, 8), c7 = "ATTACK 10 5,5";
    is("newChain", CCAUEModule.verdict(proof(v5, l8, commit), c7, Fair.seed(v5, l8, c7), "BOTTOM", "TOP", heads, used, v5, other), "a new chain while waiting");
    String stranger = Fair.secret(), sc = Fair.link(stranger, 0);   // a chain this computer never saw announced
    is(null, CCAUEModule.verdict(proof(v5, Fair.link(stranger, 9), sc), "ATTACK 11 6,6", Fair.seed(v5, Fair.link(stranger, 9), "ATTACK 11 6,6"), "BOTTOM", "TOP", heads, used, null, null), "unknown chain, further on");
    String junk = Fair.nonce();
    is("chain", CCAUEModule.verdict(proof(v5, junk, commit), "ATTACK 12 7,7", Fair.seed(v5, junk, "ATTACK 12 7,7"), "BOTTOM", "TOP", heads, used, null, null), "not from the chain");
    is("form", CCAUEModule.verdict("junk", "ATTACK 1 1,1", "x", "BOTTOM", "TOP", heads, used, null, null), "incomplete proof");
    System.out.println(bad == 0 ? "ALL OK" : bad + " FAILED");
  }
}
