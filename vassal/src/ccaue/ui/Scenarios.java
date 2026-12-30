// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;

import ccaue.engine.Scenario;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.Function;

/**
 * The built-in scenarios: ccaue/scenarios/catalogue.tsv lists them; each has &lt;code&gt;.txt (the set-up) and
 * &lt;code&gt;.notes.txt (the historical background from the scenario page on commandsandcolors.net; tools/scen/ccanet_history.py). Read from the class path, or from the module archive (VASSAL).
 */
public final class Scenarios {
  private Scenarios() {}
  private static Function<String, InputStream> loader = n -> Scenarios.class.getResourceAsStream("/" + n);
  private static Map<String, String> texts;
  private static final Map<String, String> notes = new HashMap<>();

  public static synchronized void setLoader(Function<String, InputStream> l) { loader = l; texts = null; notes.clear(); }

  static String read(String name) {
    try (InputStream in = loader.apply(name)) { return in == null ? null : new String(in.readAllBytes(), StandardCharsets.UTF_8); }
    catch (Exception e) { return null; }
  }

  /** code -> scenario text, in catalogue order. */
  public static synchronized Map<String, String> all() {
    if (texts != null) return texts;
    texts = new LinkedHashMap<>();
    String cat = read(DIR + "catalogue.tsv");
    if (cat == null) return texts;
    for (String line : cat.split("\n")) {
      String[] f = line.split("\t", -1);
      if (f.length < 2 || f[0].equals("code") || (f.length > 10 && !f[10].isEmpty())) continue;   // header, skipped set-ups
      String t = read(DIR + f[0] + ".txt");
      if (t != null) texts.put(f[0], t);
    }
    for (String t : userTexts.get()) {   // the player's own (Save scenario; Full module only), after the module's
      java.util.regex.Matcher m = java.util.regex.Pattern.compile("(?m)^\\s*code:\\s*(\\S+)").matcher(t);
      if (m.find() && !texts.containsKey(m.group(1))) texts.put(m.group(1), t);
    }
    return texts;
  }
  /** The player's own scenario texts (the module sets it: none in the Guest Module). */
  private static java.util.function.Supplier<List<String>> userTexts = Collections::emptyList;
  public static synchronized void setUserTexts(java.util.function.Supplier<List<String>> s) { userTexts = s; texts = null; }
  /** Read the scenarios again (after Save scenario). */
  public static synchronized void reload() { texts = null; }
  /** Where the scenarios are read from: the library, or in the Guest Module its browse catalogue (#20). */
  static final String DIR = Edition.GUEST ? "ccaue/browse/" : "ccaue/scenarios/";
  /** The scenario's playable text by its code, or null (always null in the Guest Module: it has browse texts only). */
  public static String text(String code) { return Edition.GUEST ? null : all().get(code); }
  private static Map<String, String> pages;
  /** The scenario's page on commandsandcolors.net when its short address (maps/<code>.html) does not reach it: the
   *  numbered base game and expansion scenarios (ccaue/scenarios/pages.tsv, from the site's official scenario lists). */
  public static synchronized String page(String code) {
    if (pages == null) {
      pages = new HashMap<>();
      String t = read(DIR + "pages.tsv");
      if (t != null) for (String line : t.split("\n")) { String[] f = line.trim().split("\t"); if (f.length == 2 && !f[0].equals("code")) pages.put(f[0], f[1]); }
    }
    return pages.get(code);
  }
  /** Battle notes carried by a game (#20): they stand in for the library's while that game is open, so every client shows
   *  the notes the game was set out with. */
  public static synchronized void carryNotes(String code, String text) { if (code != null && text != null) notes.put(code, text.trim()); }
  /** The published battle notes of a scenario ("" if none). */
  public static synchronized String notes(String code) {
    if (code == null || code.isEmpty()) return "";
    return notes.computeIfAbsent(code, c -> { String n = read(DIR + c + ".notes.txt"); return n == null ? "" : n.trim(); });
  }
  /** The year of a date such as "406 BC" or "AD 9" (BC years negative), or 0. */
  public static int year(Scenario s) { return year(s.date); }
  /** The year in a date: the number next to its era ("406 BC", "AD 9", "9AD"), else the last number, so a date that
   *  starts with the day ("21 June 216 BC", "3 August 216") never gives the day as the year (review 30 Dec 2026, as
   *  Medieval). BC years negative; 0 when there is none. */
  public static int year(String date) {
    if (date == null) return 0;
    String d = date.toUpperCase(Locale.ROOT);
    boolean bc = d.matches(".*\\bBC\\b.*|.*\\dBC\\b.*|.*\\bBCE\\b.*");
    java.util.regex.Matcher m = java.util.regex.Pattern.compile("(\\d{1,4})\\s*(?:BCE?|AD|CE)\\b|\\bAD\\s*(\\d{1,4})").matcher(d);
    String num = null;
    if (m.find()) num = m.group(1) != null ? m.group(1) : m.group(2);
    else { java.util.regex.Matcher l = java.util.regex.Pattern.compile("(\\d{1,4})").matcher(d); while (l.find()) num = l.group(1); }
    if (num == null) return 0;
    int y = Integer.parseInt(num);
    return bc ? -y : y;
  }
  /** "406 BC" / "AD 9" for a year. */
  public static String yearText(int y) { return y < 0 ? (-y) + " BC" : "AD " + y; }
}
