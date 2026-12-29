// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.vassal;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * Whether this computer has the classic CCA Vassal module (v4.x), so the Quick setup starts on "Like the v4 module" and
 * the Classic Vassal look (as Napoleonics' EarlierModules; Mark, 19 Dec 2026: "let this be the default if a vassal module
 * for v4 ... is detected on the user's machine", "keep the recommendation on UE").
 *
 * <p>Two looks, cheapest first, both off the event thread: Vassal's preferences folder (a module opened even once leaves
 * a preferences file named after it), then Vassal's module library (the Module Manager's list), each .vmod's moduledata
 * name read from its zip. Never reads, writes or changes anything else of Vassal's. Game-only (CCA's module names).
 */
final class EarlierModules {
  private EarlierModules() { }

  /** The classic module's names, as its buildFiles give them (v4.3.34: "Commands & Colors Ancients"). */
  static final String[] NAMES = { "Commands & Colors Ancients", "Commands & Colors: Ancients", "Commands and Colors Ancients" };

  private static volatile CompletableFuture<Boolean> search;

  /** Starts the search in the background (once); call early, so the answer is there when the Quick setup opens. */
  static void start() {
    if (search != null) return;
    synchronized (EarlierModules.class) { if (search == null) search = CompletableFuture.supplyAsync(EarlierModules::find); }
  }
  /** Whether the classic module was found (false: none, or the search not done within {@code waitMs}). */
  static boolean found(long waitMs) {
    start();
    try { return Boolean.TRUE.equals(search.get(waitMs, TimeUnit.MILLISECONDS)); } catch (Exception e) { return false; }
  }

  static boolean find() {
    try { return fromPrefsFiles(VASSAL.Info.getPrefsDir()) || fromLibrary(libraryModules()); }
    catch (Exception | LinkageError e) { return false; }
  }
  static boolean fromPrefsFiles(File dir) {
    if (dir == null) return false;
    for (String n : NAMES) if (new File(dir, VASSAL.preferences.Prefs.sanitize(n)).isFile()) return true;
    return false;
  }
  static boolean fromLibrary(List<File> files) {
    List<File> likely = new ArrayList<>(), rest = new ArrayList<>();
    for (File f : files) {
      String n = f.getName().toLowerCase(Locale.ROOT);
      if (!n.endsWith(".vmod")) continue;
      (n.contains("ancient") || n.startsWith("cca") ? likely : rest).add(f);
    }
    likely.addAll(rest);
    for (File f : likely) {
      if (!f.isFile()) continue;
      try (java.util.zip.ZipFile z = new java.util.zip.ZipFile(f)) {
        if (z.getEntry("ccaue/vassal/CCAUEModule.class") != null) continue;   // this module itself, any build
        java.util.zip.ZipEntry md = z.getEntry("moduledata"); if (md == null) continue;
        String text = new String(z.getInputStream(md).readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("<name>([^<]*)</name>").matcher(text);
        if (m.find()) { String name = m.group(1).trim(); for (String n : NAMES) if (n.equalsIgnoreCase(name)) return true; }
      } catch (Exception e) { /* not a readable module: the next */ }
    }
    return false;
  }
  /** The .vmod files in Vassal's module library (the Module Manager's list), read only. */
  static List<File> libraryModules() {
    Set<String> paths = new LinkedHashSet<>();
    try {
      VASSAL.preferences.Prefs g = VASSAL.preferences.Prefs.getGlobalPrefs();
      for (String key : new String[] { "Modules", "modules" }) {
        String list = g.getStoredValue(key);
        if (list != null && !list.isEmpty()) for (String p : VASSAL.configure.StringArrayConfigurer.stringToArray(list)) if (p != null && !p.isEmpty()) paths.add(p);
      }
    } catch (Exception | LinkageError e) { /* no library known */ }
    List<File> out = new ArrayList<>();
    for (String p : paths) out.add(new File(p));
    return out;
  }
}
