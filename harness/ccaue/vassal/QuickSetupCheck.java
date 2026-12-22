// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.vassal;

import ccue.setup.Profile;
import java.util.*;

/**
 * CCA's Quick setup answers (core v0.40.0): every combination of levels, applied and read back, gives the same levels;
 * the defaults leave every setting as it is; the Guest has no opponent page and CCA no Labels.
 *   java -cp "build/mod:<out>:$V/*" ccaue.vassal.QuickSetupCheck   (expects ALL OK)
 */
public final class QuickSetupCheck {
  static int fails = 0;
  static void check(boolean ok, String what) { if (!ok) { fails++; System.out.println("FAIL " + what); } }
  public static void main(String[] a) {
    String[] choice = { "TWO|BOTTOM|2|ONLINE|OPEN" };   // mode|side|level|where|solo system (5th field since core v0.42.0)
    Profile[] stored = { new Profile() };
    CcaQuickSetup q = new CcaQuickSetup(() -> stored[0], () -> choice[0], v -> choice[0] = v, false, true);
    // the defaults: what the module ships with reads as the starred answers, and applying them changes nothing
    Profile now = q.current();
    for (String f : Arrays.asList("automation", "help", "show", "sound", "units", "opponent")) check(now.get(f).equals(Profile.DEFAULTS.get(f)), "default " + f + " reads " + now.get(f));
    Map<ccaue.ui.ViewOptions.Opt, Boolean> before = new EnumMap<>(ccaue.ui.ViewOptions.Opt.class);
    for (ccaue.ui.ViewOptions.Opt o : ccaue.ui.ViewOptions.Opt.values()) before.put(o, ccaue.ui.ViewOptions.on(o));
    String dc = ccaue.ui.ViewOptions.doubleClick();
    q.apply(Profile.DEFAULTS.copy());
    for (ccaue.ui.ViewOptions.Opt o : ccaue.ui.ViewOptions.Opt.values()) check(before.get(o) == ccaue.ui.ViewOptions.on(o), "defaults changed " + o);
    check(dc.equals(ccaue.ui.ViewOptions.doubleClick()), "defaults changed double-click");
    check(choice[0].equals("TWO|BOTTOM|2|ONLINE|OPEN"), "defaults changed the start choice: " + choice[0]);
    // every combination round-trips
    int n = 0;
    for (Profile.Automation au : Profile.Automation.values()) for (Profile.BoardHelp h : Profile.BoardHelp.values()) for (Profile.Show s : Profile.Show.values())
      for (Profile.Sound so : Profile.Sound.values()) for (Profile.Units u : Profile.Units.values())
        for (Profile.Opponent op : Profile.Opponent.values()) {
          Profile p = new Profile(); p.automation = au; p.help = h; p.show = s; p.sound = so; p.units = u; p.opponent = op; p.testReports = (n % 2) == 0;
          q.apply(p); stored[0] = p;
          Profile r = q.current(); n++;
          for (String f : Arrays.asList("automation", "help", "show", "sound", "units", "opponent", "testReports")) check(r.get(f).equals(p.get(f)), au + "/" + h + "/" + s + "/" + so + "/" + u + "/" + op + ": " + f + " reads " + r.get(f));
          check(choice[0].split("\\|", -1)[1].equals("BOTTOM") && choice[0].split("\\|", -1)[2].equals("2"), "side and Varrobot level kept: " + choice[0]);
        }
    check(q.offers(Profile.Units.LABELS) && q.offers(Profile.Units.FIGURES), "CCA offers blocks, figures and its v4 counters (0.1.166)");
    check(q.offersOpponent() && q.offersComputer() && q.offersKeyMoments(), "full module offers");
    CcaQuickSetup guest = new CcaQuickSetup(() -> stored[0], () -> choice[0], v -> choice[0] = v, true, false);
    check(!guest.offersOpponent() && !guest.offersComputer(), "the Guest has no opponent page");
    q.apply(Profile.DEFAULTS.copy());
    System.out.println(fails == 0 ? "ALL OK (" + n + " combinations)" : fails + " FAILURES");
    System.exit(fails == 0 ? 0 : 1);
  }
}
