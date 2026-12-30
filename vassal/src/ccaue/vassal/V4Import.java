// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.vassal;

import ccaue.legacy.V4Log;
import ccaue.legacy.V4Replay;
import ccaue.ui.Scenarios;
import ccue.vlog.SavedGame;
import ccue.vlog.Seq;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;

/**
 * File › Import a v4.3 game log… (Mark, 27 Nov 2026: "CCA module needs to be able to import a CCA log file and send it
 * straight to video, as well as ability to save the end result as a native CCA-ue vsav"; "CCA v4.3 logfile"). The log
 * of the old Commands &amp; Colors: Ancients module is read (V4Log), played again as a UE game that follows its cards,
 * draws, dice, orders and moves (V4Replay, with corrections where the old game was not played by the rules), and saved
 * as a native UE .vsav beside the log: that game opens, replays and can be played on in UE, and goes to the Report and
 * video as any UE game does. Also run headless: {@code java ccaue.vassal.V4Import <log.vlog> [<out.vsav>]}.
 */
public final class V4Import {
  private V4Import() {}

  /** What an import made. */
  public static final class Made { public V4Replay.Result result; public File save; public String code; }

  /** Import the log into a .vsav (out; null: beside the log, "<log name> (UE).vsav"). moduledata: the module's own, or null. */
  public static Made convert(File log, File out, String moduledata) throws IOException {
    V4Log l = V4Log.read(Files.readAllBytes(log.toPath()));
    Map<String, String> all = Scenarios.all();
    String code = V4Replay.identify(l, all);
    if (code == null) throw new IOException(ccaue.ui.I18n.t("ui.v4.unknown", l.title.isEmpty() ? log.getName() : l.title));
    V4Replay.Result r = V4Replay.run(l, code, all.get(code));
    if (out == null) out = new File(log.getAbsoluteFile().getParentFile(), log.getName().replaceAll("\\.(vlog|vsav)$", "") + " (UE).vsav");
    File tmp = new File(out.getPath() + ".new");
    try (OutputStream o = new FileOutputStream(tmp)) { write(o, code, all.get(code), Scenarios.notes(code), r.history, r.seats, moduledata); }
    long played = ccaue.ui.GameFilm.savedAt(log); if (played > 0) dateAs(tmp, played);   // the old game's date, not the import's
    if (SavedGame.entries(SavedGame.text(Files.readAllBytes(tmp.toPath()))).size() < 3) { tmp.delete(); throw new IOException("the save did not read back"); }
    Files.move(tmp.toPath(), out.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
    Made m = new Made(); m.result = r; m.save = out; m.code = code; return m;
  }

  /** The classic log an imported save was made from, when that save was made by an older module: its rules notes are
   *  the old importer's, so it is imported again (Mark, 2 Dec 2026: the Raphia "a" film showed 15 rules notes from a save
   *  imported by 0.1.258; imported now it has none). The save is "<log> (UE).vsav" beside "<log>.vlog" (or .vsav); null
   *  when it is not an import, has no log beside it, or was made by this version or a later one. */
  public static File staleImport(File save) {
    String n = save.getName();
    if (!n.endsWith(" (UE).vsav")) return null;
    String base = n.substring(0, n.length() - " (UE).vsav".length());
    String made = savedBy(save);
    if (made == null || !CCAUEModule.newer(CCAUEModule.VERSION, made)) return null;
    for (String ext : new String[] { ".vlog", ".vsav" }) {
      File log = new File(save.getAbsoluteFile().getParentFile(), base + ext);
      if (!log.isFile()) continue;
      try { V4Log.read(Files.readAllBytes(log.toPath())); return log; } catch (Exception | Error e) { }
    }
    return null;
  }
  /** The module version a save's moduledata names, or null. */
  static String savedBy(File save) {
    try (java.util.zip.ZipFile z = new java.util.zip.ZipFile(save)) {
      java.util.zip.ZipEntry e = z.getEntry("moduledata"); if (e == null) return null;
      java.util.regex.Matcher m = java.util.regex.Pattern.compile("<version>([0-9.]+)</version>").matcher(new String(z.getInputStream(e).readAllBytes(), StandardCharsets.UTF_8));
      return m.find() ? m.group(1) : null;
    } catch (IOException e) { return null; }
  }

  /** Sets a save's savedata dateSaved (the zip rewritten in place, its other entries as they were). */
  static void dateAs(File save, long when) throws IOException {
    File t = new File(save.getPath() + ".d");
    try (java.util.zip.ZipFile in = new java.util.zip.ZipFile(save); java.util.zip.ZipOutputStream o = new java.util.zip.ZipOutputStream(new FileOutputStream(t))) {
      for (java.util.Enumeration<? extends java.util.zip.ZipEntry> en = in.entries(); en.hasMoreElements(); ) {
        java.util.zip.ZipEntry e = en.nextElement(); byte[] d = in.getInputStream(e).readAllBytes();
        if (e.getName().equals("savedata")) d = new String(d, StandardCharsets.UTF_8).replaceFirst("<dateSaved>\\d+</dateSaved>", "<dateSaved>" + when + "</dateSaved>").getBytes(StandardCharsets.UTF_8);
        o.putNextEntry(new java.util.zip.ZipEntry(e.getName())); o.write(d); o.closeEntry();
      }
    }
    Files.move(t.toPath(), save.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
  }

  /** A native UE save: begin_save, the module's state (versions, the scenario's text, the history, the seats), end_save:
   *  what the module's own save holds (getRestoreCommand), so Vassal and UE open it as one of theirs. */
  public static void write(OutputStream out, String code, String text, String notes, List<String> history, Map<String, String> seats, String moduledata) throws IOException {
    Base64.Encoder b = Base64.getEncoder();
    List<String> parts = new ArrayList<>();
    parts.add(CCAUEModule.P_VERSION + CCAUEModule.VERSION + "\t" + CCAUEModule.minVersion(history));
    parts.add(CCAUEModule.P_TEXT + code + "\t" + b.encodeToString(text.getBytes(StandardCharsets.UTF_8)) + (notes == null || notes.isEmpty() ? "" : "\t" + b.encodeToString(notes.getBytes(StandardCharsets.UTF_8))));
    parts.add(CCAUEModule.P_STATE + code + "\t" + String.join("\u0001", history));
    if (!seats.isEmpty()) { List<String> e = new ArrayList<>(); for (Map.Entry<String, String> x : seats.entrySet()) e.add(x.getKey() + "\u0001" + x.getValue()); parts.add(CCAUEModule.P_SEATS + String.join("\u0002", e)); }
    String state = Seq.join(SavedGame.ESC, parts.toArray(new String[0]));
    String game = Seq.join(SavedGame.ESC, "begin_save", state, "end_save");
    if (moduledata == null) moduledata = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"no\"?>\n<data version=\"1\">\n  <version>" + CCAUEModule.VERSION
        + "</version>\n  <extra1/>\n  <extra2/>\n  <VassalVersion>3.8.0</VassalVersion>\n  <dateSaved>" + System.currentTimeMillis()
        + "</dateSaved>\n  <description>Ultimate Edition - taking Ancients fun to another level!</description>\n  <name>Commands &amp; Colors: Ancients - Ultimate Edition for Vassal</name>\n</data>\n";
    SavedGame.write(out, game, moduledata, "3.8.0");
  }

  /** Headless: import a log, print what came of it. */
  public static void main(String[] a) throws Exception {
    Made m = convert(new File(a[0]), a.length > 1 ? new File(a[1]) : null, null);
    for (String n : m.result.notes) System.out.println("  " + n);
    System.out.println(m.code + ": " + m.result.summary() + "; winner " + m.result.winner + " " + m.result.topBanners + "-" + m.result.bottomBanners);
    System.out.println("SAVE " + m.save.getPath());
  }
}
