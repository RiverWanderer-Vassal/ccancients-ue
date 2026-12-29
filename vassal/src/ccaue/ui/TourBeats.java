// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;

import ccaue.engine.Board;
import ccaue.engine.Board.Hex;
import ccaue.engine.Board.Terrain;
import ccaue.engine.Game;
import java.util.*;
import java.util.regex.*;

/**
 * A tour step's terrain lit in step with its words (Mark, 29 Dec 2026, on Medieval: "the tour should be highlighting
 * terrain features in sync with the tour text - not all at once"; from CCM's TourBeats): the features a special rule
 * names, in the order it names them, each lit on its own for {@link #BEAT_MS}, then the next; after the last a short
 * pause and round again while the step is shown. With animation off, each feature in turn as Next is pressed. A place
 * the rule names by the battlefield's own label ("the Ticinus River", "Akragas") lights that place alone, and a named
 * river the whole river it labels. Possibly core (seeding.md "Tour in step with its words").
 */
final class TourBeats {
  static final int BEAT_MS = 1800, PAUSE_MS = 900;
  /** A feature the rule names: where its word starts in the English text, the word, and its hexes. A river's exceptions
   *  (its fordable bends, its bridges) are a beat of their own after the river's: the river stays lit and the exceptions,
   *  {@link #flash}, flash in gold (CCN UE's two-phase watercourse step, core TourPhases v0.154.0; Mark, 10 Nov 2026). */
  static final class Beat { final int at; final String word; final List<Hex> hexes; List<Hex> flash = Collections.emptyList();
    Beat(int at, String word, List<Hex> hexes) { this.at = at; this.word = word; this.hexes = hexes; } }

  /** Words for each kind of terrain (English rule text). */
  static final Object[][] WORDS = {
    { "fordable rivers?|fords?|bends?(?: in the river)?|crossings?", EnumSet.of(Terrain.FORDABLE_RIVER) },
    { "bridges?", EnumSet.of(Terrain.BRIDGE) },
    { "rivers?|streams?", EnumSet.of(Terrain.RIVER, Terrain.FORDABLE_RIVER, Terrain.BRIDGE) },
    { "city walls?|walls?|gates?|cit(?:y|ies)|towns?", EnumSet.of(Terrain.CITY_WALL, Terrain.CITY_GATE, Terrain.BUILDINGS) },
    { "camps?", EnumSet.of(Terrain.CAMP) },
    { "hills?|hillocks?|ridges?|heights?", EnumSet.of(Terrain.HILL) },
    { "forests?|woods?", EnumSet.of(Terrain.FOREST) },
    { "marsh(?:es)?|swamps?", EnumSet.of(Terrain.MARSH) },
    { "sea|coast|beach(?:es)?|lakes?|ocean", EnumSet.of(Terrain.SEACOAST, Terrain.WATER) },
    { "broken ground|rough ground", EnumSet.of(Terrain.BROKEN) },
    { "ramparts?|fortified|fortifications?|ditch(?:es)?", null } };

  /** The features named in the text, in order; a word for terrain the battlefield lacks is left out. */
  @SuppressWarnings("unchecked")
  static List<Beat> beats(Game g, String english) {
    List<Beat> l = new ArrayList<>(); if (english == null) return l;
    // the battlefield's own place names first (a named river lights that river, not every river)
    Map<String, List<Hex>> places = new LinkedHashMap<>();
    for (Hex h : g.board.allHexes()) { String n = g.board.placeName(h); if (n != null && !n.isEmpty()) places.computeIfAbsent(n, k -> new ArrayList<>()).add(h); }
    List<int[]> taken = new ArrayList<>();
    List<Beat> named = new ArrayList<>();
    for (Map.Entry<String, List<Hex>> e : places.entrySet()) {
      String n = e.getKey(); String core = n.replaceAll("(?i)\\s+(river|stream)$", "");
      Matcher m = Pattern.compile("\\b" + Pattern.quote(core) + "(\\s+(river|stream))?\\b", Pattern.CASE_INSENSITIVE).matcher(english);
      if (!m.find()) continue;
      List<Hex> hs = new ArrayList<>(e.getValue());
      boolean river = false; for (Hex h : hs) river |= isRiver(g.board.terrain(h));
      if (river) hs = riverFrom(g.board, hs);
      named.add(new Beat(m.start(), m.group(), hs)); taken.add(new int[] { m.start(), m.end() });
    }
    StringBuilder alt = new StringBuilder(); for (Object[] w : WORDS) { if (alt.length() > 0) alt.append('|'); alt.append('(').append(w[0]).append(')'); }
    Matcher m = Pattern.compile("\\b(?:" + alt + ")\\b", Pattern.CASE_INSENSITIVE).matcher(english);
    while (m.find()) {
      boolean inName = false; for (int[] t : taken) if (m.start() < t[1] && m.end() > t[0]) inName = true;
      if (inName) continue;   // "the Ticinus River": the named river, already a beat
      int k = 0; for (int i = 1; i <= WORDS.length; i++) if (m.group(i) != null) { k = i - 1; break; }
      Set<Terrain> ts = (Set<Terrain>) WORDS[k][1];
      List<Hex> hs = new ArrayList<>();
      for (Hex h : g.board.allHexes()) if (ts == null ? g.board.hasRamparts(h) || g.wall(h) : ts.contains(g.board.terrain(h))) hs.add(h);
      if (hs.isEmpty()) continue;
      l.add(new Beat(m.start(), m.group(), hs));
    }
    l.addAll(named);
    l.sort(Comparator.comparingInt(b -> b.at));
    List<Beat> out = new ArrayList<>();
    for (Beat b : l) if (out.isEmpty() || !out.get(out.size() - 1).hexes.equals(b.hexes)) out.add(b);   // the same feature named again straight after
    return exceptions(g, english, out);
  }
  /**
   * A river's exceptions as the river's second phase: a beat for its fordable hexes or bridges after a beat for the
   * river keeps the river lit and flashes the exceptions. A rule that names the river and says it is passable only
   * somewhere, or impassable except somewhere, without naming the place ("fordable only at ..."), gets that beat too.
   */
  static List<Beat> exceptions(Game g, String english, List<Beat> in) {
    List<Beat> out = new ArrayList<>(); Beat river = null;
    for (Beat b : in) {
      boolean riverBeat = !b.hexes.isEmpty(); for (Hex h : b.hexes) riverBeat &= isRiver(g.board.terrain(h));
      boolean exc = !b.hexes.isEmpty(); for (Hex h : b.hexes) { Terrain t = g.board.terrain(h); exc &= t == Terrain.FORDABLE_RIVER || t == Terrain.BRIDGE; }
      if (exc && river != null && river.hexes.containsAll(b.hexes) && !river.hexes.equals(b.hexes)) {
        Beat x = new Beat(b.at, b.word, river.hexes); x.flash = b.hexes; out.add(x); continue;
      }
      out.add(b);
      if (riverBeat && b.flash.isEmpty()) river = b;
    }
    boolean hasExc = false; for (Beat b : out) hasExc |= !b.flash.isEmpty();
    if (!hasExc && river != null && english.matches("(?is).*\\b(only|except|but)\\b.*")) {
      List<Hex> f = new ArrayList<>(); boolean plain = false;
      for (Hex h : river.hexes) { Terrain t = g.board.terrain(h); if (t == Terrain.FORDABLE_RIVER || t == Terrain.BRIDGE) f.add(h); else if (t == Terrain.RIVER) plain = true; }
      if (plain && !f.isEmpty()) { Beat x = new Beat(river.at + 1, null, river.hexes); x.flash = f; out.add(out.indexOf(river) + 1, x); }
    }
    return out;
  }
  static boolean isRiver(Terrain t) { return t == Terrain.RIVER || t == Terrain.FORDABLE_RIVER || t == Terrain.BRIDGE; }
  /** The river hexes joined to these. */
  static List<Hex> riverFrom(Board b, List<Hex> start) {
    LinkedHashSet<Hex> seen = new LinkedHashSet<>(); Deque<Hex> q = new ArrayDeque<>();
    for (Hex h : start) if (isRiver(b.terrain(h)) && seen.add(h)) q.add(h);
    while (!q.isEmpty()) { Hex h = q.poll(); for (Hex n : b.neighbours(h)) if (isRiver(b.terrain(n)) && seen.add(n)) q.add(n); }
    for (Hex h : start) seen.add(h);
    return new ArrayList<>(seen);
  }

  private List<Beat> beats = Collections.emptyList(); private String key; private long at; private int manual;
  private final Runnable repaint; private final javax.swing.Timer timer;
  TourBeats(Runnable repaint) { this.repaint = repaint; timer = new javax.swing.Timer(60, e -> tick()); }
  static boolean animated() { return ViewOptions.on(ViewOptions.Opt.ANIMATION); }

  /** The step on show (each refresh): a new one starts at its first feature. */
  void show(String stepKey, List<Beat> b) {
    if (stepKey.equals(key)) return;
    key = stepKey; beats = b; at = ccue.show.Clock.now(); manual = 0; last = -2;
    if (b.size() > 1 && animated()) timer.start(); else timer.stop();
  }
  void stop() { key = null; beats = Collections.emptyList(); timer.stop(); }
  boolean active() { return !beats.isEmpty(); }
  /** The feature lit now (-1: none, in the pause between rounds). */
  int current() {
    if (beats.isEmpty()) return -1;
    if (beats.size() == 1) return 0;
    if (!animated()) return Math.min(manual, beats.size() - 1);
    long t = (ccue.show.Clock.now() - at) % ((long) BEAT_MS * beats.size() + PAUSE_MS);
    return t >= (long) BEAT_MS * beats.size() ? -1 : (int) (t / BEAT_MS);
  }
  /** Without animation: Next shows the step's next feature first; false when there is none left. */
  boolean nextBeat() { if (animated() || manual >= beats.size() - 1) return false; manual++; repaint.run(); return true; }
  List<Hex> hexes() { int i = current(); return i < 0 ? Collections.emptyList() : beats.get(i).hexes; }
  /** The exceptions flashing now (a river's fordable bends or bridges), lit in gold over the river. */
  List<Hex> flash() { int i = current(); return i < 0 ? Collections.emptyList() : beats.get(i).flash; }
  /** How strongly they flash, 0 to 1: three pulses as their beat begins (core TourPhases' timing), then steady. */
  double pulse() {
    int i = current(); if (i < 0 || beats.get(i).flash.isEmpty() || !animated() || beats.size() < 2) return 0;
    long t = (ccue.show.Clock.now() - at) % ((long) BEAT_MS * beats.size() + PAUSE_MS) - (long) BEAT_MS * i;
    return t < 0 || t >= ccue.ui.TourPhases.FLASH_MS ? 0 : Math.pow(Math.sin(Math.PI * t * 3.0 / ccue.ui.TourPhases.FLASH_MS), 2);
  }
  /** Gold rings round the exceptions (and a halo while they pulse), over the river's blue. */
  static void paintFlash(java.awt.Graphics2D g, java.awt.Shape hex, double pulse) {
    java.awt.Graphics2D g2 = (java.awt.Graphics2D) g.create();
    g2.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
    if (pulse > 0) { g2.setColor(new java.awt.Color(255, 215, 60, (int) (140 * pulse))); g2.setStroke(new java.awt.BasicStroke(12f)); g2.draw(hex); }
    g2.setColor(new java.awt.Color(255, 215, 60, 70 + (int) (60 * pulse))); g2.fill(hex);
    g2.setColor(new java.awt.Color(240, 185, 20)); g2.setStroke(new java.awt.BasicStroke(4f)); g2.draw(hex);
    g2.dispose();
  }
  /** The word being lit, for the text's emphasis (null: none). */
  String word() { int i = current(); return i < 0 || beats.size() < 2 ? null : beats.get(i).word; }
  private int last = -2;
  private void tick() { int c = current(); if (c != last || pulse() > 0) { last = c; repaint.run(); } }
}
