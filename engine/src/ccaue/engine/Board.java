// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.engine;
import ccue.engine.Side;

import java.util.*;

/**
 * Hex battlefield. Coordinates are (col,row), 1-based, row 1 at the top. Odd rows hold {@code cols} hexes,
 * even rows {@code cols-1}, offset half a hex right (the standard board: 13 x 9).
 * Internally a "doubled" x is used: x = 2c-1 on odd rows, 2c on even rows.
 */
public final class Board {

  /** Terrain tiles (rule book section 16 and the expansions). */
  public enum Terrain {
    CLEAR, HILL, FOREST, BROKEN, MARSH, SEACOAST, WATER, RIVER, FORDABLE_RIVER, BRIDGE, CAMP,
    CITY_WALL, CITY_GATE, BUILDINGS, LAAGER, BAGGAGE,
    /** X06: palm trees: a move into one counts 2 hexes; they block line of sight; no other effect. */
    PALM;
    /** Impassable for moving, retreating, evading and escaping (City Walls: unless siege rules make them scalable). */
    public boolean impassable() { return this == SEACOAST || this == WATER || this == RIVER || this == CITY_WALL; }
  }

  public static final class Hex implements Comparable<Hex> {
    public final int c, r;
    private Hex(int c, int r) { this.c = c; this.r = r; }
    public int x() { return (r % 2 == 1) ? 2 * c - 1 : 2 * c; }
    @Override public boolean equals(Object o) { return o instanceof Hex && ((Hex) o).c == c && ((Hex) o).r == r; }
    @Override public int hashCode() { return c * 131 + r; }
    @Override public String toString() { return c + "," + r; }
    @Override public int compareTo(Hex o) { return r != o.r ? Integer.compare(r, o.r) : Integer.compare(c, o.c); }
  }

  /** Every hex, one instance each, by column and row: two array reads and safe from any thread (core HexTable, v0.33.0;
   *  the Issus slowness, 22 Nov 2026: a Long-keyed HashMap filled by computeIfAbsent). Epic is 26 by 17; the margin
   *  covers probes off the battlefield, and anything further out still gets its one instance. */
  private static final ccue.engine.HexTable<Hex> HEXES = new ccue.engine.HexTable<>(-4, 40, -4, 30, Hex::new);
  public static Hex hex(int c, int r) { return HEXES.get(c, r); }
  public static Hex parse(String s) { String[] p = s.trim().split(","); return hex(Integer.parseInt(p[0].trim()), Integer.parseInt(p[1].trim())); }

  public final int cols, rows;
  /** Section boundaries in doubled-x: left section x <= leftMax, centre leftMin..rightMax ... see sectionsOf. */
  private final int leftEdgeX, rightEdgeX;
  private final Map<Hex, Terrain> terrain = new HashMap<>();
  private final Map<Hex, String> labels = new HashMap<>();
  /** Hexes a scenario makes impassable whatever their tile (e.g. steep hills). */
  private final Set<Hex> blocked = new HashSet<>();
  public void block(Hex h) { blocked.add(h); }
  /** Impassable for moving, retreating, evading and escaping. */
  public boolean impassable(Hex h) { return (terrain(h).impassable() && !open.contains(h)) || blocked.contains(h); }
  /** City wall hexes a scenario makes scalable (BR02, BR05): held and entered under the scalable-wall rules. */
  private final Set<Hex> open = new HashSet<>();
  public void open(Hex h) { open.add(h); }
  public boolean blocked(Hex h) { return blocked.contains(h); }
  /** Ramparts: hex -> set of neighbour hexes whose shared hexside is a forward-facing rampart side. */
  private final Map<Hex, Set<Hex>> ramparts = new HashMap<>();

  public Board(int cols, int rows) {
    this.cols = cols; this.rows = rows;
    // The CCA board (13 x 9): the dotted lines run through the long-row hexes 5 and 9 (doubled x 9 and 17), as printed
    // on the GMT map; those hexes are in two sections, the short-row hexes either side of a line in one.
    // The Epic board (26 x 9) follows the same formula: lines through the long-row hexes 9 and 18.
    int third = (cols - 1) / 3;       // 4 for 13
    leftEdgeX = 2 * third + 1;        // 9
    rightEdgeX = 2 * (cols - third) - 1;  // 17
  }
  /** Doubled x of the two dotted section lines. */
  public int[] sectionLines() { return new int[] { leftEdgeX, rightEdgeX }; }
  public boolean isEpic() { return cols >= 20; }

  public boolean onBoard(Hex h) {
    if (h.r < 1 || h.r > rows || h.c < 1) return false;
    return h.c <= ((h.r % 2 == 1) ? cols : cols - 1);
  }
  /** The hex's coordinate (Memoir '44's scheme, A1 the bottom left hex; a lower-case letter on the short rows), as the
   *  log and the board's Hex coordinates option show it (cc-ue-core standards, "The battle log"). */
  public String coord(Hex h) {
    int i = h.c - 1; String col = "";
    do { col = (char) ('A' + i % 26) + col; i = i / 26 - 1; } while (i >= 0);
    return (h.r % 2 == 1 ? col : col.toLowerCase(java.util.Locale.ROOT)) + (rows - h.r + 1);
  }
  public List<Hex> allHexes() {
    List<Hex> l = new ArrayList<>();
    for (int r = 1; r <= rows; r++) for (int c = 1; c <= ((r % 2 == 1) ? cols : cols - 1); c++) l.add(hex(c, r));
    return l;
  }

  public Terrain terrain(Hex h) { return terrain.getOrDefault(h, Terrain.CLEAR); }
  /** Take another board's terrain (restore after a rejected action: camps removed during play). */
  void copyTerrain(Board o) { terrain.clear(); terrain.putAll(o.terrain); copyRamparts(o); }
  /** A rampart torn down (223: by a Roman unit occupying or passing through it). */
  public void removeRamparts(Hex h) { ramparts.remove(h); }
  public void setTerrain(Hex h, Terrain t) { if (t == Terrain.CLEAR) terrain.remove(h); else terrain.put(h, t); }
  public String label(Hex h) { return labels.get(h); }
  public void setLabel(Hex h, String s) { labels.put(h, s); }
  /** Water names (Mark, 19 Nov 2026, a core standard: "water course / sea names should propagate to the full extent of
   *  the water feature"): every hex of a river (with its fords; bridges carry it on but keep their own name) or of a sea or
   *  lake takes the name labelled on it. Where one feature has two names, each hex takes the nearest; hexes as near to
   *  both are left unnamed. The labelled hex a hex's name comes from, or null. */
  private final Map<Hex, Hex> nameFrom = new HashMap<>();
  public Hex nameFrom(Hex h) { String l = labels.get(h); return l != null && !l.isEmpty() ? h : nameFrom.get(h); }
  /** The hex's place name: its own label, else the name of the water it is part of; null when it has none. */
  public String placeName(Hex h) { Hex f = nameFrom(h); return f == null ? null : labels.get(f); }
  static int waterKind(Terrain t) {
    switch (t) { case RIVER: case FORDABLE_RIVER: case BRIDGE: return 1; case WATER: case SEACOAST: return 2; default: return 0; }
  }
  /** Labels that mark a hex rather than name the water (an exit, a victory hex, an impassable note). */
  static boolean waterLabel(String l) {
    String x = l.trim().toLowerCase(java.util.Locale.ROOT);
    return !(x.isEmpty() || x.length() <= 2 || x.contains("impassable") || x.startsWith("exit") || x.contains("exit edge") || x.startsWith("victory") || x.equals("road") || x.contains("bridge") || x.contains("ford") || x.matches(".*\\d$"));   // "Trireme 1": a piece's place
  }
  /** Spread the water names (once, as the board is built). A name labelled on dry land beside the water (as many maps
   *  print it) names the one feature it touches. Returns notes on what could not be settled: features with more than one
   *  name (and how many hexes were as near to two), and water names on dry land touching no water or more than one. */
  public List<String> spreadWaterNames() {
    List<String> notes = new ArrayList<>(); nameFrom.clear();
    List<List<Hex>> comps = new ArrayList<>(); Map<Hex, Integer> compOf = new HashMap<>();
    for (Hex h0 : allHexes()) {
      int k = waterKind(terrain(h0)); if (k == 0 || compOf.containsKey(h0)) continue;
      List<Hex> comp = new ArrayList<>(); Deque<Hex> q = new ArrayDeque<>(); q.add(h0); compOf.put(h0, comps.size());
      while (!q.isEmpty()) { Hex h = q.poll(); comp.add(h); for (Hex n : neighbours(h)) if (waterKind(terrain(n)) == k && !compOf.containsKey(n)) { compOf.put(n, comps.size()); q.add(n); } }
      comps.add(comp);
    }
    // the names each feature carries: labelled on it, or on dry land touching it alone
    Map<Integer, List<Hex>> seeds = new HashMap<>();
    for (int i = 0; i < comps.size(); i++) for (Hex h : comps.get(i)) { String l = labels.get(h); if (l != null && terrain(h) != Terrain.BRIDGE && waterLabel(l)) seeds.computeIfAbsent(i, x -> new ArrayList<>()).add(h); }
    for (Map.Entry<Hex, String> e : labels.entrySet()) {
      Hex h = e.getKey(); String l = e.getValue();
      if (waterKind(terrain(h)) != 0 || !waterLabel(l) || !l.matches("(?i).*\\b(river|sea|gulf|lake|stream|creek|bay|lagoon|brook|nala|strait|channel|ocean)\\b.*")) continue;
      Set<Integer> near = new TreeSet<>(); for (Hex n : neighbours(h)) if (compOf.containsKey(n)) near.add(compOf.get(n));
      if (near.size() == 1) { int i = near.iterator().next(); seeds.computeIfAbsent(i, x -> new ArrayList<>()).add(h); }
      else notes.add("\"" + l.trim() + "\" is labelled on dry land at " + h + (near.isEmpty() ? ", touching no water" : ", touching " + near.size() + " separate waters") + ": not spread");
    }
    for (Map.Entry<Integer, List<Hex>> e : seeds.entrySet()) {
      List<Hex> comp = comps.get(e.getKey()); Set<Hex> in = new HashSet<>(comp);
      Map<Hex, Hex> src = new HashMap<>(); Map<Hex, Integer> dist = new HashMap<>(); Set<Hex> tied = new HashSet<>(); Set<String> names = new TreeSet<>();
      Deque<Hex> b = new ArrayDeque<>();
      for (Hex h : e.getValue()) { names.add(labels.get(h).trim()); if (in.contains(h)) { src.put(h, h); dist.put(h, 0); b.add(h); } }
      for (Hex h : e.getValue()) if (!in.contains(h)) for (Hex n : neighbours(h)) if (in.contains(n) && !dist.containsKey(n)) { src.put(n, h); dist.put(n, 1); b.add(n); }   // from the shore
      while (!b.isEmpty()) {
        Hex h = b.poll(); int d = dist.get(h);
        for (Hex n : neighbours(h)) {
          if (!in.contains(n)) continue;
          Integer dn = dist.get(n);
          if (dn == null) { dist.put(n, d + 1); src.put(n, src.get(h)); if (tied.contains(h)) tied.add(n); b.add(n); }
          else if (dn == d + 1 && !labels.get(src.get(n)).trim().equals(labels.get(src.get(h)).trim())) tied.add(n);
        }
      }
      int ties = 0;
      for (Hex h : comp) {
        if (tied.contains(h)) { ties++; continue; }
        if (terrain(h) == Terrain.BRIDGE || src.get(h) == null || nameFrom(h) != null) continue;
        nameFrom.put(h, src.get(h));
      }
      if (names.size() > 1) notes.add((waterKind(terrain(comp.get(0))) == 1 ? "river" : "sea") + " of " + comp.size() + " hexes named " + String.join(" and ", names) + ": each hex takes the nearest name" + (ties > 0 ? ", " + ties + " as near to two left unnamed" : ""));
    }
    return notes;
  }
  public void addRampart(Hex h, Hex facing) { ramparts.computeIfAbsent(h, k -> new HashSet<>()).add(facing); }
  public boolean rampartsBetween(Hex h, Hex from) { Set<Hex> s = ramparts.get(h); return s != null && s.contains(from); }
  public boolean hasRamparts(Hex h) { return ramparts.containsKey(h); }

  /** The neighbour across a hexside named by screen direction (E, NE, NW, W, SW, SE); rows may run off the board. */
  public static Hex step(Hex h, String dir) {
    int x = h.x(), r = h.r;
    switch (dir) {
      case "E": x += 2; break; case "W": x -= 2; break;
      case "NE": x += 1; r -= 1; break; case "NW": x -= 1; r -= 1; break;
      case "SE": x += 1; r += 1; break; case "SW": x -= 1; r += 1; break;
      default: throw new IllegalArgumentException("Bad direction " + dir);
    }
    if (x < 1 && r % 2 == 1) return null;
    return fromX(x, r);
  }
  void copyRamparts(Board o) { ramparts.clear(); for (Map.Entry<Hex, Set<Hex>> e : o.ramparts.entrySet()) ramparts.put(e.getKey(), new HashSet<>(e.getValue())); }
  /** Fortified hexsides of a hex (the neighbours across them). */
  public Set<Hex> ramparts(Hex h) { return ramparts.getOrDefault(h, Collections.emptySet()); }
  public static Hex fromX(int x, int r) { return hex((r % 2 == 1) ? (x + 1) / 2 : x / 2, r); }

  public List<Hex> neighbours(Hex h) {
    int x = h.x(); List<Hex> l = new ArrayList<>(6);
    int[][] d = { {-2, 0}, {2, 0}, {-1, -1}, {1, -1}, {-1, 1}, {1, 1} };
    for (int[] dd : d) {
      int nx = x + dd[0], nr = h.r + dd[1];
      if (nr < 1 || nr > rows || nx < 1) continue;
      if (((nr % 2 == 1) && nx % 2 == 0) || ((nr % 2 == 0) && nx % 2 == 1)) continue;
      Hex n = fromX(nx, nr);
      if (onBoard(n)) l.add(n);
    }
    return l;
  }
  public boolean adjacent(Hex a, Hex b) { return distance(a, b) == 1; }
  public static int distance(Hex a, Hex b) {
    int dy = Math.abs(a.r - b.r), dx = Math.abs(a.x() - b.x());
    return dy + Math.max(0, (dx - dy) / 2);
  }
  /** The board edge each side plays from (ML03-ML05 Alesia: W or E, the baselines turned 90 degrees); null: TOP the top
   *  edge, BOTTOM the bottom one, as usual. */
  private final java.util.EnumMap<Side, Character> edges = new java.util.EnumMap<>(Side.class);
  public void setEdge(Side s, char e) { edges.put(s, e); }
  /** N, S, W or E: the edge the side's baseline is on. */
  public char edge(Side s) { Character e = edges.get(s); return e != null ? e : s == Side.TOP ? 'N' : 'S'; }
  /** Some side plays from a side edge: the sections run across the board in bands of rows. */
  public boolean sideways() { return edge(Side.TOP) == 'W' || edge(Side.TOP) == 'E' || edge(Side.BOTTOM) == 'W' || edge(Side.BOTTOM) == 'E'; }
  private int maxX(int r) { return hex((r % 2 == 1) ? cols : cols - 1, r).x(); }
  /** Neighbours nearer the given side's baseline (one row nearer; from a side edge, any neighbour nearer that edge). */
  public List<Hex> rearNeighbours(Hex h, Side side) {
    List<Hex> l = new ArrayList<>();
    char e = edge(side);
    for (Hex n : neighbours(h)) if (e == 'N' ? n.r == h.r - 1 : e == 'S' ? n.r == h.r + 1 : e == 'W' ? n.x() < h.x() : n.x() > h.x()) l.add(n);
    return l;
  }
  public boolean isBaseline(Hex h, Side side) { char e = edge(side); return e == 'N' ? h.r == 1 : e == 'S' ? h.r == rows : e == 'W' ? h.c == 1 : h.x() == maxX(h.r); }
  public int baselineRow(Side side) { return side == Side.TOP ? 1 : rows; }

  /** Screen sections: 0 = screen-left, 1 = centre, 2 = screen-right. A hex cut by a dotted line is in two. */
  public EnumSet<Section> screenSections(Hex h) {
    if (sideways()) {   // ML03: bands of rows, the top band "screen left"
      int third = rows / 3;
      return EnumSet.of(h.r <= third ? Section.SCREEN_LEFT : h.r > rows - third ? Section.SCREEN_RIGHT : Section.CENTRE);
    }
    int x = h.x(); EnumSet<Section> s = EnumSet.noneOf(Section.class);
    if (x <= leftEdgeX) s.add(Section.SCREEN_LEFT);
    if (x >= leftEdgeX && x <= rightEdgeX) s.add(Section.CENTRE);
    if (x >= rightEdgeX) s.add(Section.SCREEN_RIGHT);
    return s;
  }
  public enum Section { SCREEN_LEFT, CENTRE, SCREEN_RIGHT }
  public enum Flank { LEFT, CENTER, RIGHT }

  /** Sections of a hex from a player's point of view (TOP player faces down, so his left is screen right). */
  public EnumSet<Flank> flanks(Hex h, Side side) {
    EnumSet<Flank> f = EnumSet.noneOf(Flank.class);
    char e = edge(side);
    for (Section s : screenSections(h)) {
      if (s == Section.CENTRE) f.add(Flank.CENTER);
      else if (sideways()) f.add((s == Section.SCREEN_LEFT) == (e == 'W' || e == 'S') ? Flank.LEFT : Flank.RIGHT);   // facing east, the top band is on the left
      else if ((s == Section.SCREEN_LEFT) == (e == 'S')) f.add(Flank.LEFT);
      else f.add(Flank.RIGHT);
    }
    return f;
  }

  // ---- geometry for line of sight (pointy-top hexes, unit size) ----
  public static double[] centre(Hex h) { return new double[] { h.x() * Math.sqrt(3) / 2.0, h.r * 1.5 }; }
  /** Hex containing a point, or null if off board. */
  public Hex hexAt(double px, double py) {
    // brute force over nearby candidates (boards are small)
    int r0 = (int) Math.round(py / 1.5);
    Hex best = null; double bd = 1e9;
    for (int r = r0 - 1; r <= r0 + 1; r++) {
      if (r < 1 || r > rows) continue;
      int maxc = (r % 2 == 1) ? cols : cols - 1;
      for (int c = 1; c <= maxc; c++) {
        double[] ce = centre(hex(c, r));
        double d = (ce[0] - px) * (ce[0] - px) + (ce[1] - py) * (ce[1] - py);
        if (d < bd) { bd = d; best = hex(c, r); }
      }
    }
    if (best == null) return null;
    // outside the board's outer hex boundary?  Nearest-centre test: if nearest centre is farther than hex radius, off-board.
    return bd <= 1.0 + 1e-9 ? best : null;
  }
}
