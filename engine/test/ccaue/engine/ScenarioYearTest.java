package ccaue.engine;

/** The browser's year from a scenario's date (ccaue.ui.Scenarios.year): the number next to its era, never a day that
 *  starts the date (review 30 Dec 2026). Prints ALL OK. */
public class ScenarioYearTest {
  public static void main(String[] a) {
    String[][] t = { { "406 BC", "-406" }, { "AD 9", "9" }, { "9AD", "9" }, { "265BC", "-265" }, { "21 June 216 BC", "-216" },
        { "3 August 216", "216" }, { "Summer 217 BC?", "-217" }, { "", "0" }, { "216 BC (spring)", "-216" }, { "October 451 AD", "451" } };
    int bad = 0;
    for (String[] x : t) { int y = ccaue.ui.Scenarios.year(x[0]); if (!String.valueOf(y).equals(x[1])) { bad++; System.out.println("BAD " + x[0] + " -> " + y); } }
    System.out.println(bad == 0 ? "ALL OK" : bad + " FAILED");
    if (bad > 0) System.exit(1);
  }
}
