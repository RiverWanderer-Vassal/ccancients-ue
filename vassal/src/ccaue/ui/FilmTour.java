// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;

import ccaue.engine.*;
import ccaue.engine.Board.*;
import java.awt.*;
import java.awt.geom.Area;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.*;
import java.util.List;

/** The battlefield tour at the start of a film (Mark, 27 Nov 2026: "key features mentioned in the battle notes should be
 *  highlighted just before the game starts - whilst the intro music still plays. In overview mode, the tour should be
 *  succinct. This is show that key features can be recognised (name) and understood (rule differences). including this
 *  intro can be an option"). After the title card, under the same music: a "Before the battle" headline; one stop for
 *  each special rule that names something on the battlefield (a place, a special unit, a leader), its hexes lit in gold
 *  with the rest of the board dimmed, and a box with its name and the rule; the strip below lists every stop with the one
 *  shown marked, and what it takes to win. An Overview shows at most five stops, three seconds each, and never the
 *  optional rules; the longer films show every rule in force, four seconds each. Off with -Dtour=0 (the Make video and
 *  Report tick box "Battlefield tour"). */
final class FilmTour {
  private FilmTour() {}

  /** One stop: what is shown, the rule it comes from, and its hexes as shapes in the frame. */
  static final class Stop {
    final String name, rule; final List<Shape> hexes = new ArrayList<>(); final Set<Hex> at = new LinkedHashSet<>();
    /** The leaders it names: lit themselves, not their hexes (Mark, 27 Nov 2026). */
    final Set<Piece> leaders = new LinkedHashSet<>();
    Stop(String name, String rule) { this.name = name; this.rule = rule; }
  }
  static final int MAX_OVERVIEW = 5;   // Ilerda: walls, river, Caesar, camps and the hillock (Mark, 30 Nov 2026)
  static final double STOP_S = 4, STOP_S_OVERVIEW = 3, IN_S = 0.8, OUT_S = 1.0, CROSS_S = 0.4;

  static boolean wanted() { return !"0".equals(System.getProperty("tour")); }
  static boolean overview() { return "overview".equals(System.getProperty("level")); }

  /** Words that open a sentence and so are capitalised without being part of a name. */
  private static final Set<String> NOT_NAME = new HashSet<>(Arrays.asList("The", "A", "An", "If", "When", "Each", "All", "Any", "Optional", "This", "These", "Its", "His", "Their", "Both", "One"));

  /** The tour's stops for this scenario, in the order of its rules. */
  static List<Stop> stops(Game g, Scenario sc, BoardCanvas b, int bar, boolean overview) {
    List<Stop> out = new ArrayList<>();
    boolean optionalOn = g.options().contains(Game.OPTIONAL_RULES) && !sc.optionals.isEmpty();
    Board bd = g.board;
    // what a rule may name: each place, each special unit kind and each named leader, with the hexes it covers
    Map<String, Set<Hex>> places = new LinkedHashMap<>();
    for (Map.Entry<Hex, String> e : sc.labels.entrySet()) {
      String l = e.getValue().trim(); if (l.length() < 3 || !Character.isLetter(l.charAt(0)) || l.toLowerCase(Locale.ROOT).startsWith("exit")) continue;
      Set<Hex> hs = places.computeIfAbsent(l, k -> new LinkedHashSet<>());
      for (Hex h : bd.allHexes()) if (l.equals(bd.placeName(h))) hs.add(h);
      hs.add(e.getKey());
      Terrain t = bd.terrain(e.getKey());   // a named hill or wood: the hexes of the same ground joined to it
      if (!EnumSet.of(Terrain.CLEAR, Terrain.RIVER, Terrain.FORDABLE_RIVER, Terrain.BRIDGE, Terrain.WATER, Terrain.SEACOAST).contains(t)) {
        Deque<Hex> q = new ArrayDeque<>(); q.add(e.getKey());
        while (!q.isEmpty() && hs.size() < 12) for (Hex n : bd.neighbours(q.poll())) if (bd.terrain(n) == t && hs.add(n)) q.add(n);
      }
    }
    Map<String, Set<Hex>> specials = new LinkedHashMap<>(), leaders = new LinkedHashMap<>();
    Map<String, List<Piece>> leaderPieces = new LinkedHashMap<>();
    for (Piece p : g.pieces()) {
      if (p.gone || p.hex == null) continue;
      if (p.isLeader()) { if (p.named()) { leaders.computeIfAbsent(p.name.replace('_', ' '), k -> new LinkedHashSet<>()).add(p.hex); leaderPieces.computeIfAbsent(p.name.replace('_', ' '), k -> new ArrayList<>()).add(p); } }
      else if (p.special != null && !p.special.isEmpty()) specials.computeIfAbsent(p.special.replace('_', ' '), k -> new LinkedHashSet<>()).add(p.hex);
    }
    for (String rule : sc.specialRules) {
      String r = rule.trim();
      boolean optional = r.matches("(?i)optional\\b.*");
      if (optional && (overview || !optionalOn)) continue;   // an optional rule only when it is in force, never in an Overview
      int best = Integer.MAX_VALUE; String name = null; Set<Hex> hs = new LinkedHashSet<>(); Set<Piece> ls = new LinkedHashSet<>();
      for (int kind = 0; kind < 3; kind++) {
        Map<String, Set<Hex>> m = kind == 0 ? places : kind == 1 ? specials : leaders;
        for (Map.Entry<String, Set<Hex>> e : m.entrySet()) {
          int at = find(r, e.getKey(), kind == 1);
          if (at < 0) continue;
          if (kind == 2) ls.addAll(leaderPieces.get(e.getKey())); else hs.addAll(e.getValue());
          if (at < best) { best = at; name = phrase(r, at, e.getKey()); }
        }
      }
      // a rule about a kind of ground lights that ground, not a leader it names in passing (Mark, 30 Nov 2026: Ilerda's
      // "When more of Caesar's units occupy the hillock ..." lit Caesar: "the hills should be highlighted not caesar");
      // the objective's own hexes when it has some (the hillock's 3), else all of that ground
      if (hs.isEmpty()) {
        String spec = GamePanel.ruleTerrain(r.toLowerCase(Locale.ROOT)).replace("RAMPART", "").trim();
        Set<Hex> ground = new LinkedHashSet<>(Tour.hexes(g, spec));
        Set<Hex> obj = new LinkedHashSet<>(ground); obj.retainAll(Tour.objectiveHexes(sc));
        if (!obj.isEmpty()) ground = obj;
        if (!ground.isEmpty()) {
          hs = ground; ls.clear();
          java.util.regex.Matcher gm = java.util.regex.Pattern.compile("(?i)\\b(hillocks?|hills?|ridges?|heights?|rivers?|streams?|fords?|forests?|woods?|marsh(es)?|swamps?|camps?|sea|coast|bridges?)\\b").matcher(r);
          if (gm.find()) { String w = gm.group(1); name = Character.toUpperCase(w.charAt(0)) + w.substring(1).toLowerCase(Locale.ROOT); }
        }
      }
      // a named rule the scenario only names ("The Julius Caesar Rule is in effect"): what it does, in the box
      if (r.matches("(?i).*julius caesar rule.*") && I18n.has("ui.tour.ruleCaesar")) r = r + " " + I18n.t("ui.tour.ruleCaesar");
      // a rule about walls or ramparts lights the wall pieces themselves, not the town's name (Mark, 30 Nov 2026: "WALLS
      // OF ILERDA!! 3 OF THEM", for the tour: "The city walls of Ilerda (rampart hexes) are scalable" lit only the label)
      String low = r.toLowerCase(Locale.ROOT);
      if (low.matches(".*\\b(walls?|ramparts?|fortifications?)\\b.*")) {
        Set<Hex> walls = new LinkedHashSet<>(Tour.hexes(g, "RAMPART"));
        for (Hex h : bd.allHexes()) if (bd.terrain(h) == Terrain.CITY_WALL || bd.terrain(h) == Terrain.CITY_GATE) walls.add(h);
        if (!walls.isEmpty()) { hs = walls; if (name == null) name = firstWords(r); else if (!name.toLowerCase(Locale.ROOT).contains("wall")) name = I18n.t("ui.tour.wallsOf", name); }
      }
      if (name == null) { if (!overview) out.add(new Stop(firstWords(r), r.replaceFirst("(?i)^optional\\s*[–—:-]\\s*", ""))); continue; }
      Stop s = new Stop(name, r.replaceFirst("(?i)^optional\\s*[–—:-]\\s*", "")); s.at.addAll(hs); s.leaders.addAll(ls);
      Stop same = null; for (Stop o : out) if (o.at.equals(s.at) && o.leaders.equals(s.leaders) && !(o.at.isEmpty() && o.leaders.isEmpty())) same = o;
      if (same != null) { Stop m = new Stop(same.name, same.rule + " " + s.rule); m.at.addAll(same.at); m.leaders.addAll(same.leaders); out.set(out.indexOf(same), m); continue; }
      out.add(s);
    }
    // an Overview: the stops on the battlefield first, at most four
    if (overview) {
      List<Stop> on = new ArrayList<>(); for (Stop s : out) if (!s.at.isEmpty() || !s.leaders.isEmpty()) on.add(s);
      out = on.size() > MAX_OVERVIEW ? new ArrayList<>(on.subList(0, MAX_OVERVIEW)) : on;
    }
    double rr = BoardCanvas.R * b.scale;
    for (Stop s : out) for (Hex h : s.at) {
      Point2D c = b.centre(h), q = b.toScreen(c.getX(), c.getY());
      s.hexes.add(BoardCanvas.hexPath(new Point2D.Double(q.getX(), q.getY() + bar), rr * (b.scaleAt(c) / b.scale)));
    }
    for (Stop s : out) for (Piece l : s.leaders) {   // the leader himself, a circle round where he stands
      java.awt.geom.Ellipse2D e = b.leaderMark(g, l); Point2D c = new Point2D.Double(e.getCenterX(), e.getCenterY()), q = b.toScreen(c.getX(), c.getY());
      double r = e.getWidth() / 2 * b.scaleAt(c);
      s.hexes.add(new java.awt.geom.Ellipse2D.Double(q.getX() - r, q.getY() + bar - r, 2 * r, 2 * r));
    }
    return out;
  }
  /** Where a rule names this thing, or -1: the whole name, or for a special unit its stem ("Companions": "Companion"). */
  static int find(String rule, String what, boolean stem) {
    String lr = rule.toLowerCase(Locale.ROOT), w = what.toLowerCase(Locale.ROOT);
    List<String> tries = new ArrayList<>(); tries.add(w);
    if (stem) { String f = w.split(" ")[0]; if (f.endsWith("s") && f.length() > 4) f = f.substring(0, f.length() - 1); if (f.length() >= 4) tries.add(f); }
    else if (w.contains(" ")) { String f = w.split(" ")[0]; if (f.length() >= 5) tries.add(f); }   // "Pinarus River": "Pinarus"
    for (String t : tries) {
      int i = -1;
      while ((i = lr.indexOf(t, i + 1)) >= 0) if ((i == 0 || !Character.isLetter(lr.charAt(i - 1)))) return i;
    }
    return -1;
  }
  /** The capitalised name in the rule around a match ("The Greek Companion Cavalry is…": "Greek Companion Cavalry"). */
  static String phrase(String rule, int at, String fallback) {
    String[] w = rule.split(" "); int pos = 0, k = -1;
    for (int i = 0; i < w.length; i++) { if (at >= pos && at < pos + w[i].length() + 1) { k = i; break; } pos += w[i].length() + 1; }
    if (k < 0 || !cap(w[k])) return fallback;
    int a = k, z = k;
    while (a > 0 && cap(w[a - 1]) && !NOT_NAME.contains(w[a - 1]) && !w[a - 1].matches(".*[.,;:]$")) a--;
    while (z + 1 < w.length && cap(w[z + 1]) && !w[z].matches(".*[.,;:]$")) z++;
    while (a <= z && NOT_NAME.contains(w[a])) a++;
    if (a > z) return fallback;
    String s = String.join(" ", Arrays.copyOfRange(w, a, z + 1)).replaceAll("[.,;:]+$", "").replaceAll("[’']s$", "");
    return s.isEmpty() ? fallback : s;
  }
  static boolean cap(String w) { return !w.isEmpty() && Character.isUpperCase(w.charAt(0)); }
  /** A stop's short name from its rule: the words before its first colon, bracket or stop when they are short, else its
   *  first words without the small words a phrase cannot end on. Never cut with "…" (core rule "wrap, never truncate";
   *  Mark, 25 Nov 2026). */
  static String firstWords(String r) {
    String s = r.replaceFirst("(?i)^optional\\s*[–—:-]\\s*", "").trim(); int d = -1;
    for (char c : new char[] { ':', '(', '.', ';', ',' }) { int i = s.indexOf(c); if (i > 0 && (d < 0 || i < d)) d = i; }
    if (d > 0 && d < 48) return s.substring(0, d).trim();
    List<String> w = new ArrayList<>(Arrays.asList(s.split("\\s+"))); while (w.size() > 5) w.remove(w.size() - 1);
    while (w.size() > 1 && SMALL.contains(w.get(w.size() - 1).toLowerCase(Locale.ROOT))) w.remove(w.size() - 1);
    return String.join(" ", w).replaceAll("[,;:]+$", "");
  }
  static final Set<String> SMALL = new HashSet<>(Arrays.asList("a", "an", "the", "of", "on", "in", "at", "to", "by", "for", "from",
      "with", "and", "or", "may", "must", "can", "is", "are", "its", "their", "his", "only", "once", "whose", "that", "which", "who", "when", "if"));

  /** How long a stop stays up: in proportion to its rule's length, at about 3.5 words a second, never under the stop's
   *  least (Mark, 27 Nov 2026: "make time delay for special rules proportional to the amount of text in the special rule
   *  that is displayed. Pinarus River was ok to read - some of the others, a bit too quick"). */
  static double stopSeconds(Stop s) {
    int words = s.rule.trim().isEmpty() ? 0 : s.rule.trim().split("\\s+").length;
    return Math.max(overview() ? STOP_S_OVERVIEW : STOP_S, 0.5 + words / WORDS_S);
  }
  static final double WORDS_S = 3.5;
  /** How long the tour lasts. */
  static double seconds(List<Stop> stops) {
    if (stops.isEmpty()) return 0;
    double t = IN_S + OUT_S; for (Stop s : stops) t += Math.round(stopSeconds(s) * GameFilm.FPS) / (double) GameFilm.FPS;
    return t;
  }

  /** The tour's frames after the titles, from the opening position and back to it; returns how many. */
  static int play(ccue.film.Frames out, BufferedImage back, List<Stop> stops, String target, int w, int h, int capH, int bar) throws IOException { return play(out, back, back, stops, target, w, h, capH, bar); }
  /** {@code endBack}: the picture the last stop fades into (the battle's first, its left column up). */
  static int play(ccue.film.Frames out, BufferedImage back, BufferedImage endBack, List<Stop> stops, String target, int w, int h, int capH, int bar) throws IOException {
    double u = h / 1080.0;
    int in = (int) Math.round(IN_S * GameFilm.FPS), outF = (int) Math.round(OUT_S * GameFilm.FPS), cross = (int) Math.round(CROSS_S * GameFilm.FPS);
    BufferedImage[] card = new BufferedImage[stops.size()];
    for (int k = 0; k < stops.size(); k++) card[k] = card(back, stops, k, target, w, h, capH, bar, u);
    BufferedImage mix = new BufferedImage(w, h, BufferedImage.TYPE_3BYTE_BGR);
    int n = 0;
    for (int i = 0; i < in; i++, n++) out.put(blend(mix, back, card[0], (i + 1) / (double) in), 1);
    for (int k = 0; k < card.length; k++) for (int i = 0, per = (int) Math.round(stopSeconds(stops.get(k)) * GameFilm.FPS); i < per; i++, n++) {
      if (k > 0 && i < cross) out.put(blend(mix, card[k - 1], card[k], (i + 1) / (double) cross), 1);
      else out.put(card[k], 1);
    }
    for (int i = 0; i < outF; i++, n++) { out.markAlpha = 1 - (i + 1) / (double) outF; out.put(blend(mix, card[card.length - 1], endBack, (i + 1) / (double) outF), 1); }   // the version fades as play begins
    return n;
  }
  static BufferedImage blend(BufferedImage mix, BufferedImage a, BufferedImage b, double t) {
    Graphics2D g = mix.createGraphics(); g.drawImage(a, 0, 0, null);
    g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) Math.max(0, Math.min(1, t)))); g.drawImage(b, 0, 0, null); g.dispose();
    return mix;
  }

  /** One stop's picture: the board dimmed but for its hexes, the headline, its box and the strip of stops. */
  /** The battle's panel in the left column, left undimmed (GameFilm.battleRect), or null. */
  static Rectangle keep;
  static BufferedImage card(BufferedImage back, List<Stop> stops, int k, String target, int w, int h, int capH, int bar, double u) {
    Stop s = stops.get(k);
    BufferedImage im = new BufferedImage(w, h, BufferedImage.TYPE_3BYTE_BGR);
    Graphics2D g = im.createGraphics();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    g.drawImage(back, 0, 0, null);
    int boardBot = h - capH;
    Area lit = new Area(); for (Shape sh : s.hexes) lit.add(new Area(sh));
    Area dim = new Area(new Rectangle(0, 0, w, h)); dim.subtract(lit);
    if (keep != null) dim.subtract(new Area(keep));   // the battle's panel stays as it is (core "the game and scenario details at once")
    g.setColor(new Color(10, 9, 14, 165)); g.fill(dim);
    Color gold = new Color(232, 196, 92);
    g.setStroke(new BasicStroke((float) (5 * u), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); g.setColor(gold); g.draw(lit);
    // no headline over the board (Mark, 1 Dec 2026: "Before the battle ... this heading is not required"): the box may
    // use the board from its top
    int hy = bar;
    // the box: the name and the rule, wrapped, beside the lit hexes and kept on the board
    Font nf = new Font(Font.SERIF, Font.BOLD, (int) (38 * u)), rf = new Font(Font.SERIF, Font.PLAIN, (int) (28 * u));
    int bw = (int) Math.min(w * 0.42, 820 * u), pad = (int) (22 * u);
    int top = hy + (int) (24 * u), gap = (int) (28 * u), room = boardBot - gap - top;
    FontMetrics nm = g.getFontMetrics(nf), rm = g.getFontMetrics(rf);
    List<String> nl = GameFilm.wrap(s.name, nm, bw - 2 * pad), rl = GameFilm.wrap(s.rule, rm, bw - 2 * pad);
    int bh = pad * 2 + nl.size() * nm.getHeight() + (int) (8 * u) + rl.size() * rm.getHeight();
    // a long rule is never cut off (core rule "wrap, never truncate"): the box widens, then its text gets smaller, until
    // all of it fits on the board (Nepheris's Level 2, 28 Nov 2026)
    for (int step = 0; bh > room && step < 12; step++) {
      if (bw < (int) Math.min(w * 0.62, 1200 * u)) bw = (int) Math.min(Math.min(w * 0.62, 1200 * u), bw * 1.12);
      else rf = rf.deriveFont(Math.max(14f * (float) u, rf.getSize2D() * 0.92f));
      rm = g.getFontMetrics(rf); nl = GameFilm.wrap(s.name, nm, bw - 2 * pad); rl = GameFilm.wrap(s.rule, rm, bw - 2 * pad);
      bh = pad * 2 + nl.size() * nm.getHeight() + (int) (8 * u) + rl.size() * rm.getHeight();
    }
    Rectangle2D lb = lit.isEmpty() ? new Rectangle2D.Double(w / 2.0, (bar + boardBot) / 2.0, 0, 0) : lit.getBounds2D();
    double bx = lb.getCenterX() - bw / 2.0, by;
    if (lit.isEmpty()) by = (top + boardBot - bh) / 2.0;
    else if (lb.getMaxY() + gap + bh <= boardBot - gap) by = lb.getMaxY() + gap;   // below the hexes
    else if (lb.getMinY() - gap - bh >= top) by = lb.getMinY() - gap - bh;   // above them
    else {   // beside them, on the wider side
      by = Math.max(top, Math.min(boardBot - gap - bh, lb.getCenterY() - bh / 2.0));
      bx = lb.getCenterX() < w / 2.0 ? lb.getMaxX() + gap : lb.getMinX() - gap - bw;
    }
    bx = Math.max(gap, Math.min(w - gap - bw, bx)); by = Math.max(top, Math.min(boardBot - gap - bh, by));
    Shape box = new java.awt.geom.RoundRectangle2D.Double(bx, by, bw, bh, 18 * u, 18 * u);
    g.setColor(new Color(22, 19, 26, 232)); g.fill(box);
    g.setStroke(new BasicStroke((float) (2.5 * u))); g.setColor(gold); g.draw(box);
    int y = (int) by + pad + nm.getAscent();
    g.setFont(nf); for (String l : nl) { g.drawString(l, (int) bx + pad, y); y += nm.getHeight(); }
    y += (int) (8 * u) - nm.getHeight() + rm.getAscent() + nm.getDescent();
    g.setFont(rf); g.setColor(new Color(238, 232, 220)); for (String l : rl) { g.drawString(l, (int) bx + pad, y); y += rm.getHeight(); }
    // the strip: every stop, the one shown in gold, and what it takes to win
    g.setColor(new Color(16, 14, 20)); g.fillRect(0, boardBot, w, capH);
    Font sf = new Font(Font.SERIF, Font.PLAIN, (int) (30 * u)), sb = sf.deriveFont(Font.BOLD); FontMetrics sm = g.getFontMetrics(sb);
    List<String[]> items = new ArrayList<>();
    for (int i = 0; i < stops.size(); i++) items.add(new String[] { (i + 1) + "  " + stops.get(i).name, i == k ? "1" : "0" });
    String sep = "     ";
    List<List<String[]>> rows = new ArrayList<>(); List<String[]> row = new ArrayList<>(); int rw = 0, maxW = w - (int) (80 * u);
    for (String[] it : items) {
      int iw = sm.stringWidth(it[0] + sep);
      if (!row.isEmpty() && rw + iw > maxW) { rows.add(row); row = new ArrayList<>(); rw = 0; }
      row.add(it); rw += iw;
    }
    if (!row.isEmpty()) rows.add(row);
    Font tf = new Font(Font.SERIF, Font.BOLD | Font.ITALIC, (int) (30 * u)); FontMetrics tm = g.getFontMetrics(tf);
    List<String> tl = target == null ? Collections.emptyList() : GameFilm.wrap(target, tm, maxW);
    int lines = rows.size() * sm.getHeight() + (tl.isEmpty() ? 0 : (int) (14 * u) + tl.size() * tm.getHeight());
    y = boardBot + Math.max((int) (20 * u), (capH - lines) / 2) + sm.getAscent();
    for (List<String[]> r : rows) {
      FontMetrics pm = g.getFontMetrics(sf); int sw = pm.stringWidth(sep);
      int tw = 0; for (String[] it : r) tw += (it[1].equals("1") ? sm : pm).stringWidth(it[0]); tw += sw * (r.size() - 1);
      int x = (w - tw) / 2;
      for (String[] it : r) {
        boolean on = it[1].equals("1"); g.setFont(on ? sb : sf); g.setColor(on ? gold : new Color(150, 144, 136));
        g.drawString(it[0], x, y); x += (on ? sm : pm).stringWidth(it[0]) + sw;
      }
      y += sm.getHeight();
    }
    if (!tl.isEmpty()) { y += (int) (14 * u); g.setFont(tf); g.setColor(gold); for (String l : tl) { g.drawString(l, (w - tm.stringWidth(l)) / 2, y); y += tm.getHeight(); } }
    g.dispose();
    return im;
  }
}
