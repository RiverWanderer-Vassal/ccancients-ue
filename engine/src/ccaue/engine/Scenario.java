// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.engine;
import ccue.engine.Side;

import ccaue.engine.Board.*;
import ccaue.engine.Types.*;
import java.util.*;

/**
 * A scenario in a small line-based text format (converted from the v4.3.34 module's set-ups), e.g.
 * <pre>
 * code: 001
 * collection: Core Game
 * name: Akragas
 * date: 406 BC
 * board: 13 9
 * side: TOP Carthaginian cards=5 commander=Himilco colour=brown art=car
 * side: BOTTOM Syracusan cards=6 first commander=Daphnaeus colour=gray art=rom
 * banners: 5
 * terrain: HILL 3,4 5,4
 * river: 4,5 river 2
 * rampart: 6,8 NE NW
 * unit: TOP HI 4,2 art=car_inf_hv blocks=3 special=Sacred_Band
 * leader: TOP Himilco 5,2 art=car_leader
 * rule: The rivers are impassable.
 * </pre>
 * Rules that change play are separate keys (option:, objective:) so the text of the published rule stays as printed.
 */
public final class Scenario {
  public String name = "", date = "", code = "", collection = "Other", campaign = "", designer = "";
  public boolean official = true;
  public int cols = 13, rows = 9, banners = 5;
  /** banners: N TOP=n: a side that needs another number of banners to win (GC01 Metaurus: Roman 14, Carthaginian 12). */
  public final Map<Side, Integer> sideBanners = new EnumMap<>(Side.class);
  public final EnumMap<Side, String> sideName = new EnumMap<>(Side.class);
  public final EnumMap<Side, Integer> cards = new EnumMap<>(Side.class);
  public final EnumMap<Side, String> commander = new EnumMap<>(Side.class);
  /** Block colour per side (gray, brown, blue, tan, purple, green, red, orange) and the army's art prefix. */
  public final EnumMap<Side, String> colour = new EnumMap<>(Side.class), art = new EnumMap<>(Side.class);
  public Side first = Side.TOP;
  public final Map<Hex, Terrain> terrain = new LinkedHashMap<>();
  public final Map<Hex, String> labels = new LinkedHashMap<>();
  /** River and coast tiles as drawn: hex -> {image, rotation}. */
  public final Map<Hex, String[]> riverTiles = new LinkedHashMap<>();
  /** Other tiles as drawn (city walls and gates, ramparts): hex -> {image, rotation k = k x 60 degrees clockwise}. */
  public final Map<Hex, String[]> tiles = new LinkedHashMap<>();
  /** Ramparts: hex -> forward-facing hexsides (screen directions E, NE, NW, W, SW, SE). */
  public final Map<Hex, List<String>> ramparts = new LinkedHashMap<>();
  public static final class UnitDef { public Side side; public Kind kind; public Hex hex; public String art = "", special, reserve, army, defect, hidden; public Side retreat; public int blocks, of; public boolean noRanged, bow, javelin, fixed, dormant, emplaced; public Set<Hex> confine, placeAt, zone; public String ifOpt; }
  public static final class LeaderDef { public Side side; public String name, art = "", reserve, army, special, hidden; public Side retreat; public Hex hex; public boolean dormant; public Set<Hex> confine, placeAt, zone; }
  /** Scenario rules: impassable hexes; hand growth (draw 2 a turn up to N cards); extra cards at a banner count;
   *  the leader whose loss loses the battle; exits for banners; captures for banners; reserves entering by a card. */
  public final Set<Hex> impassable = new LinkedHashSet<>();
  public final EnumMap<Side, Integer> handGrow = new EnumMap<>(Side.class);
  /** handgrow: SIDE size n: the hand grows by a card only at the end of every n-th turn of the side (X44). */
  public final EnumMap<Side, Integer> handGrowEvery = new EnumMap<>(Side.class);
  public final EnumMap<Side, int[]> bannerCards = new EnumMap<>(Side.class);
  public final EnumMap<Side, String> loseWith = new EnumMap<>(Side.class);
  /** Exit for banners over the enemy baseline in the sections named, or from the hexes named (hexes=a/b: 311's valley);
   *  "foot" or "mounted" limits it to those units; "leaders": a lone leader exiting counts too (317). */
  public static final class Exit { public Side side; public Set<Flank> flanks = EnumSet.noneOf(Flank.class); public final Set<Hex> hexes = new LinkedHashSet<>(); public int banners = 1, max = 99, per = 1; public boolean footOnly, mountedOnly, leaders, leadersOnly, own, fullOnly, start, refuge, evac, fleet, afterGr, afterMission;   /* X74 aftergr: only after the side's General Retreat; X72 aftermission: only once the first part of its MISSION is done */   /* BR08 fleet: onto one of the side's ships (moving pieces) next to the hex, which then sails off */ public final Set<String> cards = new HashSet<>(), notCards = new HashSet<>(); public final Map<String, Integer> left = new LinkedHashMap<>();   /* X57/X66: notcards=LINE_COMMAND, left=Leader:n/MOUNTED:n (units left on the battlefield after the turn's exits) */ /* X44: evac (taken off by sea), cards=SECTION,ORDER_LIGHT (only units ordered by those) */ public final Set<Kind> kinds = EnumSet.noneOf(Kind.class);
    /** TT06: ships= the hexes of ships a unit boards from a hex next to one (each ship takes one, then is gone); leader= the one leader who may board alone, and who counts a banner of his own. */
    public final Set<Hex> ships = new LinkedHashSet<>(); public String leader; }
  public final List<Exit> exits = new ArrayList<>();
  public static final class Capture { public Side side; public Terrain terrain; public int banners = 1; public boolean loot, clear, card, rampart, second, hill, discard; public int nth, from, every; public Set<Hex> at; }   /* X29: nth=n (the banners only with the n-th hex taken), at=hexes (only those hexes) */   /* X14: second (the banners only for the second hex taken), hill (the tile becomes a hill) */   // X03: loot (the unit loses a block), clear (the tile is removed)
  public final List<Capture> captures = new ArrayList<>();
  /** A reserve called in by one of its cards: on the enemy baseline (default), or "own" baseline, or "forest": on or next
   *  to a vacant forest hex (609); "section=": only in those sections (an Inspired card still names its own); "stay": set on the
   *  baseline and moves no further that turn (it may battle); "banners=+n": its side then needs n more banners (410). */
  /* "with=Group" (VV03): calling this reserve calls that group in the same order, each onto its own hexes. */
  /* "at=N" (JD07): placed by its side, unit by unit on connected hexes of "hexes=" (its leaders with its foot), before
   *  that side's turn after its N-th; "bar": until then the enemy may not enter those hexes. */
  public static final class Reserve {   /* X57: place, set on its hexes before the card (max= a turn); X58 place must: all of it set when due */ public int at; public boolean bar, choose, loose, oneSide, whenFort, place, attach, waitRoom, secret, rally, whenWoken, apart; public int deadline, nearHill, gain; public String pool; public boolean skip, must, room, barAll; public int foeCards;   /* MM16 bar=all: neither side enters its hexes before it comes; foecards=n: the enemy loses n cards when it comes */   /* MM06 skip: landing takes the whole turn (a card drawn); must: while the side has no unit on the board; room: only with enough linked vacant hexes */   /* JD68 pool=P: the groups of a pool roll together; on the face the player picks one, and the count starts again */   /* JD22 gain=n: banners won when it arrives */   /* JD88 when=woken (WAKE_REACH), deadline=n turns after, nearhill=n: vacant hexes within n of a hill but not on one, apart: units not adjacent */ public int rollFrom, rollAuto;   /* JD22 at=rolls:FACE:from:auto, secret: one hex of the list picked before play */   /* JD21 wait: with too few vacant hexes it comes a later turn */ public int chooseFrom; public String rollFace;   /* JD147 at=roll:FACE; JD151 when=fort */   /* JD119 at=choose:n from the side's n-th turn; loose: any hexes of the list, all on one half of the board */   /* JD110 at=choose: at the start of any one turn the player picks */ public String group; public Side side; public int afterTurns = 1, extraBanners; public boolean together, own, stay, forest, anyCard, armyCard, returns, rolled, legal, each, fit, queue; public String prev;   /* ML02 stream: like each, in file order, moving on, the group's leader with its first unit; prev=G after group G */   /* X47: fit, like each but by any card that can order it, and it moves on */ public int max, command, deep; public final Set<Flank> sections = EnumSet.noneOf(Flank.class); public final Set<Hex> hexes = new LinkedHashSet<>(); public String follows, with, needs; public boolean safe, single, anySec, quiet, pair; public int steps;   /* JB17 pair: with each, two units enter for one order */   /* JB19 steps=n: arriving units move at most n hexes, the entry hex the first */   /* X34 safe: not next to an enemy unit; single: one off-map piece a turn over all the side's place groups */ public Set<Card> cards = EnumSet.noneOf(Card.class); }
  public final List<Reserve> reserves = new ArrayList<>();
  /** Camp raids: a unit of the side on a camp hex at the start of its turn removes the camp; every "per" camps removed
   *  gain a Victory Banner (that cannot be lost). */
  /** Camp raid: a unit of the side on a camp hex at the start of its turn removes it; a banner for every "per" camps
   *  removed ("banners" each time); "min": only when at least that many are occupied together (then all of them);
   *  "hexes": the enemy camp hexes (default every camp hex; a rampart hex may count as a camp, 215). */
  public static final class CampRaid { public Side side; public int per = 1, banners = 1, min = 1, from = 1; public final Set<Hex> hexes = new LinkedHashSet<>(); }
  /** Held objectives (hold: side terrain|hexes=… [max=n] [min=n]): a banner for each such hex a unit of the side occupies, for as
   *  long as it stays (moved off or eliminated, it no longer counts); at most max together. "start" (610): a unit
   *  counts only once it is there at the start of its side's turn, and keeps counting while it stays in the hexes. */
  public static final class Hold { public Side side; public Terrain terrain; public final Set<Hex> hexes = new LinkedHashSet<>(); public int max = 99, banners = 1, min = 1; public boolean more, start, turn, empty, foe, any; }   /* MM20 "any": a banner for each hex held by a unit of either side */   /* MM11 "foe": a banner for each ENEMY unit on the hexes */   /* "empty" (JD10): the banner while the hexes are there (a camp not yet removed) and no enemy unit is on them */
  public final List<Hold> holds = new ArrayList<>();
  public final List<CampRaid> campRaids = new ArrayList<>();
  public Reserve reserve(String group) { for (Reserve r : reserves) if (r.group.equals(group)) return r; return null; }
  public final List<UnitDef> units = new ArrayList<>();
  public final List<LeaderDef> leaders = new ArrayList<>();
  /** Baggage Wagons (Expansion 4; "wagon: SIDE hex ..."): pieces that are not units, ordered like a leader by a Section,
   *  Order Mounted or Mounted Charge card. */
  public static final class WagonDef { public Side side; public Hex hex; public boolean ship; }   /* BR08: "ship: SIDE hex ...", transport ships */
  public final List<WagonDef> wagons = new ArrayList<>();
  /** 406: a banner for each wagon of the side that moves off the battlefield over its own right (or left) flank edge
   *  ("wagonexit: BOTTOM RIGHT [banners=n]"). */
  public static final class WagonExit { public Side side; public Flank flank; public int banners = 1; }
  public final List<WagonExit> wagonExits = new ArrayList<>();
  /** Scenario rule switches, e.g. MARIAN_LEGIONS:BOTTOM, SACRED_BAND, FORDABLE_RIVERS. */
  public final Set<String> options = new TreeSet<>();
  public final List<String> specialRules = new ArrayList<>();
  /** What still needs encoding by hand before the scenario plays as published (TODO lines, odd set-ups). */
  public final List<String> problems = new ArrayList<>();
  /** The scenario plays as published: no TODO left in its conversion, a set-up the rules engine accepts. */
  public boolean ready() { return problems.isEmpty(); }
  public final String source;

  private Scenario(String src) { source = src; }

  public static Scenario parse(String text) {
    Scenario s = new Scenario(text);
    for (String raw : text.split("\n")) {
      String line = raw.trim();
      if (line.startsWith("# TODO")) { s.problems.add(line.substring(7).trim()); continue; }
      if (line.isEmpty() || line.startsWith("#")) continue;
      int k = line.indexOf(':');
      if (k < 0) throw new IllegalArgumentException("Bad scenario line: " + line);
      String key = line.substring(0, k).trim().toLowerCase(Locale.ROOT), val = line.substring(k + 1).trim();
      String[] w = val.split("\\s+");
      switch (key) {
        case "name": s.name = val; break;
        case "date": s.date = val; break;
        case "code": s.code = val; break;
        case "collection": s.collection = val; break;
        case "campaign": s.campaign = val; break;
        case "designer": s.designer = val; break;
        case "official": s.official = !val.equalsIgnoreCase("no"); break;
        case "board": s.cols = Integer.parseInt(w[0]); s.rows = Integer.parseInt(w[1]); break;
        case "banners": { java.util.regex.Matcher m = java.util.regex.Pattern.compile("^(\\d+)").matcher(w[0]); if (m.find()) s.banners = Integer.parseInt(m.group(1)); else { s.banners = 6; s.problems.add("banners: " + val); } for (int i = 1; i < w.length; i++) if (w[i].matches("(TOP|BOTTOM)=\\d+")) s.sideBanners.put(Side.valueOf(w[i].substring(0, w[i].indexOf('='))), Integer.parseInt(w[i].substring(w[i].indexOf('=') + 1))); break; }
        case "side": {
          Side sd = Side.valueOf(w[0]);
          s.sideName.put(sd, w[1].replace('_', ' '));
          for (int i = 2; i < w.length; i++) {
            if (w[i].startsWith("cards=")) s.cards.put(sd, Integer.parseInt(w[i].substring(6)));
            else if (w[i].equals("first")) s.first = sd;
            else if (w[i].startsWith("commander=")) s.commander.put(sd, w[i].substring(10).replace('_', ' '));
            else if (w[i].startsWith("colour=")) s.colour.put(sd, w[i].substring(7));
            else if (w[i].startsWith("art=")) s.art.put(sd, w[i].substring(4));
          }
          break;
        }
        case "terrain": {
          Terrain t = Terrain.valueOf(w[0]);
          for (int i = 1; i < w.length; i++) s.terrain.put(Board.parse(w[i]), t);
          break;
        }
        case "river": s.riverTiles.put(Board.parse(w[0]), new String[] { w[1], w.length > 2 ? w[2] : "0" }); break;
        case "tile": s.tiles.put(Board.parse(w[0]), new String[] { w[1], w.length > 2 ? w[2] : "0" }); break;
        case "rampart": s.ramparts.put(Board.parse(w[0]), new ArrayList<>(Arrays.asList(w).subList(1, w.length))); break;
        case "label": { int sp = val.indexOf(' '); s.labels.put(Board.parse(val.substring(0, sp)), val.substring(sp + 1).trim()); break; }
        case "unit": {
          UnitDef u = new UnitDef(); u.side = Side.valueOf(w[0]); u.kind = Kind.valueOf(w[1]); u.hex = w[2].equals("off") ? null : Board.parse(w[2]); u.blocks = u.kind.blocks;
          for (int i = 3; i < w.length; i++) {
            if (w[i].startsWith("art=")) u.art = w[i].substring(4);
            else if (w[i].startsWith("blocks=")) u.blocks = Integer.parseInt(w[i].substring(7));
            else if (w[i].startsWith("of=")) u.of = Integer.parseInt(w[i].substring(3));   // JR01: blocks=3 of=4, below strength, rallied back to 4
            else if (w[i].startsWith("special=")) u.special = w[i].substring(8).replace('_', ' ');
            else if (w[i].equals("nr")) u.noRanged = true;
            else if (w[i].equals("bow")) u.bow = true;
            else if (w[i].equals("javelin")) u.javelin = true;   // JB01: mounted units with light cavalry missiles
            else if (w[i].startsWith("reserve=")) u.reserve = w[i].substring(8);
            else if (w[i].startsWith("army=")) u.army = w[i].substring(5);
            else if (w[i].equals("fixed")) u.fixed = true;
            else if (w[i].equals("emplaced")) { u.emplaced = true; u.fixed = true; }   // X11: a war machine that shares its hex
            else if (w[i].startsWith("retreat=")) u.retreat = Side.valueOf(w[i].substring(8));   // 618: retreats and evades toward that edge
            else if (w[i].startsWith("defect=")) u.defect = w[i].substring(7);   // 608: side/CARD/art — changes side when that side plays the card
            else if (w[i].equals("dormant")) u.dormant = true;
            else if (w[i].equals("hidden") || w[i].startsWith("hidden=")) u.hidden = w[i].length() > 7 ? w[i].substring(7) : "#";   // AC01, BR01, TT01: unseen until it moves or battles (or is discovered); a group is revealed together
            else if (w[i].startsWith("place=")) { u.reserve = PLACE; u.placeAt = new LinkedHashSet<>(); for (String x : w[i].substring(6).split("/")) u.placeAt.add(Board.parse(x)); }   // C3i21: set up before the first turn on one of these hexes   // GC01: may not be ordered until attacked or option WAKE:side=N
            else if (w[i].startsWith("confine=")) { u.confine = new HashSet<>(); for (String x : w[i].substring(8).split("/")) u.confine.add(Board.parse(x)); }
            else if (w[i].startsWith("zone=")) { u.zone = new LinkedHashSet<>(); for (String x : w[i].substring(5).split("/")) u.zone.add(Board.parse(x)); }   // JB21: its set-up zone (ZONE_SETUP)
            else if (w[i].startsWith("if=")) u.ifOpt = w[i].substring(3);   // JB21: on the battlefield only with that rule (the optional war machines)
          }
          s.units.add(u);
          break;
        }
        case "leader": {
          LeaderDef l = new LeaderDef(); l.side = Side.valueOf(w[0]); l.name = w[1].replace('_', ' '); l.hex = w[2].equals("off") ? null : Board.parse(w[2]);
          for (int i = 3; i < w.length; i++) { if (w[i].startsWith("art=")) l.art = w[i].substring(4); else if (w[i].startsWith("reserve=")) l.reserve = w[i].substring(8); else if (w[i].equals("place")) l.reserve = PLACE; else if (w[i].startsWith("place=")) { l.reserve = PLACE; l.placeAt = new LinkedHashSet<>(); for (String x : w[i].substring(6).split("/")) l.placeAt.add(Board.parse(x)); } else if (w[i].startsWith("army=")) l.army = w[i].substring(5); else if (w[i].startsWith("retreat=")) l.retreat = Side.valueOf(w[i].substring(8)); else if (w[i].startsWith("special=")) l.special = w[i].substring(8); else if (w[i].equals("dormant")) l.dormant = true; else if (w[i].equals("hidden") || w[i].startsWith("hidden=")) l.hidden = w[i].length() > 7 ? w[i].substring(7) : "#"; else if (w[i].startsWith("confine=")) { l.confine = new HashSet<>(); for (String x : w[i].substring(8).split("/")) l.confine.add(Board.parse(x)); } else if (w[i].startsWith("zone=")) { l.zone = new LinkedHashSet<>(); for (String x : w[i].substring(5).split("/")) l.zone.add(Board.parse(x)); } }
          s.leaders.add(l);
          break;
        }
        case "ship": for (int i = 1; i < w.length; i++) { WagonDef d = new WagonDef(); d.side = Side.valueOf(w[0]); d.hex = Board.parse(w[i]); d.ship = true; s.wagons.add(d); } break;
        case "wagon": for (int i = 1; i < w.length; i++) { WagonDef d = new WagonDef(); d.side = Side.valueOf(w[0]); d.hex = Board.parse(w[i]); s.wagons.add(d); } break;
        case "wagonexit": { WagonExit x = new WagonExit(); x.side = Side.valueOf(w[0]); x.flank = Flank.valueOf(w[1]); for (int i = 2; i < w.length; i++) if (w[i].startsWith("banners=")) x.banners = Integer.parseInt(w[i].substring(8)); s.wagonExits.add(x); break; }
        case "option": s.options.addAll(Arrays.asList(w)); break;
        case "optional": s.optionals.addAll(Arrays.asList(w)); break;
        case "placeleaders": for (String x : w) s.placeLeaders.add(Side.valueOf(x)); break;
        case "champions": s.champions = Integer.parseInt(w[0]); for (int i = 1; i < w.length; i++) if (w[i].startsWith("tie=")) s.championsTie = Side.valueOf(w[i].substring(4)); break;
        case "impassable": for (String x : w) s.impassable.add(Board.parse(x)); break;
        case "zone": { Set<Hex> z = new LinkedHashSet<>(); for (int i = 1; i < w.length; i++) z.add(Board.parse(w[i])); s.zones.put(w[0], z); break; }   // AT02: named hexes for the rules below
        case "seethrough": for (String x : w) s.seeThrough.add(Board.parse(x)); break;
        case "blocksight": for (String x : w) s.blockSight.add(Board.parse(x)); break;   // JD42: these hexes (the ramparts) block line of sight   // DC05: these hexes do not block line of sight by their terrain
        case "look": s.lookAs.put(Board.parse(w[0]), Terrain.valueOf(w[1])); break;   // DC05: drawn as this terrain (the marsh that plays as forest)
        case "nomounted": for (String x : w) s.noMounted.add(Board.parse(x)); break;
        case "scalable": for (String x : w) s.scalable.add(Board.parse(x)); break;
        case "siege": {   // GC04: the besieger, its siege towers, the defenders' hot oil, the city hexes it must reach, testudo
          s.siegeSide = Side.valueOf(w[0]);
          for (int i = 1; i < w.length; i++) {
            if (w[i].equals("testudo")) { s.siegeTestudo = true; continue; }
            int eq = w[i].indexOf('='); String sk = w[i].substring(0, eq);
            List<Hex> l = sk.equals("towers") ? s.siegeTowers : sk.equals("oil") ? s.siegeOil : sk.equals("city") ? s.siegeCity : null;
            if (l == null) throw new IllegalArgumentException("siege: " + w[i]);
            for (String h : w[i].substring(eq + 1).split("/")) l.add(Board.parse(h));
          }
          break;
        }
        case "hedge": for (String x : w) { String[] ab = x.split("/"); Hex a = Board.parse(ab[0]), b = Board.parse(ab[1]); if (Board.distance(a, b) != 1) s.problems.add("hedge: " + x); else { s.hedges.add(side(a, b)); s.hedgeList.add(List.of(a, b)); } } break;
        case "edge": s.edges.put(Side.valueOf(w[0]), w[1].charAt(0)); break;   // ML03: the side's baseline on the W or E edge
        case "hillalso": for (String x : w) s.hillAlso.add(Board.parse(x)); break;
        case "hill2": for (String x : w) s.hill2.add(Board.parse(x)); break;   // X19: level 2 hills
        case "handgrow": s.handGrow.put(Side.valueOf(w[0]), Integer.parseInt(w[1])); if (w.length > 2) s.handGrowEvery.put(Side.valueOf(w[0]), Integer.parseInt(w[2])); break;   // X44: every n-th own turn
        case "bannercards": s.bannerCards.put(Side.valueOf(w[0]), new int[] { Integer.parseInt(w[1]), Integer.parseInt(w[2]) }); break;
        case "losewith": s.loseWith.put(Side.valueOf(w[0]), val.substring(val.indexOf(' ') + 1).replace('_', ' ')); break;
        case "exit": { Exit x = new Exit(); x.side = Side.valueOf(w[0]); for (int i = 1; i < w.length; i++) { if (w[i].startsWith("banners=")) x.banners = Integer.parseInt(w[i].substring(8)); else if (w[i].startsWith("per=")) x.per = Integer.parseInt(w[i].substring(4)); /* X45: a banner for every n units */ else if (w[i].startsWith("max=")) x.max = Integer.parseInt(w[i].substring(4)); else if (w[i].equals("foot")) x.footOnly = true; else if (w[i].equals("mounted")) x.mountedOnly = true; else if (w[i].equals("leaders")) x.leaders = true; else if (w[i].equals("leadersonly")) { x.leaders = true; x.leadersOnly = true; } else if (w[i].equals("own")) x.own = true; else if (w[i].equals("full")) x.fullOnly = true; else if (w[i].equals("start")) x.start = true; else if (w[i].equals("refuge")) x.refuge = true; else if (w[i].equals("evac")) x.evac = true; else if (w[i].equals("fleet")) x.fleet = true; else if (w[i].equals("aftergr")) x.afterGr = true; else if (w[i].equals("aftermission")) x.afterMission = true; else if (w[i].startsWith("cards=")) { for (String cc : w[i].substring(6).split(",")) x.cards.add(cc); } else if (w[i].startsWith("notcards=")) { for (String cc : w[i].substring(9).split(",")) x.notCards.add(cc); } else if (w[i].startsWith("left=")) { for (String cc : w[i].substring(5).split("/")) x.left.put(cc.substring(0, cc.lastIndexOf(':')).replace('_', ' '), Integer.parseInt(cc.substring(cc.lastIndexOf(':') + 1))); } else if (w[i].startsWith("kinds=")) { for (String kk : w[i].substring(6).split(",")) x.kinds.add(Kind.valueOf(kk)); } else if (w[i].startsWith("hexes=")) { for (String h : w[i].substring(6).split("/")) x.hexes.add(Board.parse(h)); } else if (w[i].startsWith("ships=")) { for (String h : w[i].substring(6).split("/")) x.ships.add(Board.parse(h)); } else if (w[i].startsWith("leader=")) { x.leader = w[i].substring(7); x.leaders = true; } else for (String f : w[i].split(",")) x.flanks.add(Flank.valueOf(f)); } s.exits.add(x); break; }
        case "hold": {
          Hold h = new Hold(); h.side = Side.valueOf(w[0]);
          for (int i = 1; i < w.length; i++) {
            if (w[i].startsWith("max=")) h.max = Integer.parseInt(w[i].substring(4));
            else if (w[i].equals("more")) h.more = true;
            else if (w[i].equals("empty")) h.empty = true;
            else if (w[i].equals("foe")) h.foe = true;
            else if (w[i].equals("any")) h.any = true;
            else if (w[i].equals("start")) h.start = true;
            else if (w[i].equals("turn")) { h.turn = true; h.more = true; }   // BR07: the majority taken at the start of the side's turn, kept until then
            else if (w[i].startsWith("min=")) h.min = Integer.parseInt(w[i].substring(4));   // TW1: only when at least that many are held
            else if (w[i].startsWith("banners=")) h.banners = Integer.parseInt(w[i].substring(8));   // MK01: the hillock majority is worth 2   // one banner while the side has more units there than the enemy (309's hillock)
            else if (w[i].startsWith("hexes=")) for (String x : w[i].substring(6).split("/")) h.hexes.add(Board.parse(x));
            else h.terrain = Terrain.valueOf(w[i]);
          }
          s.holds.add(h); break;
        }
        case "capture": { Capture c = new Capture(); c.side = Side.valueOf(w[0]); if (w[1].equals("RAMPART")) c.rampart = true; else c.terrain = Terrain.valueOf(w[1]); /* X11: RAMPART, a hex with rampart sides */ if (w.length > 2) c.banners = Integer.parseInt(w[2]); for (int i = 3; i < w.length; i++) { if (w[i].equals("loot")) c.loot = true; else if (w[i].equals("clear")) c.clear = true; else if (w[i].equals("card")) c.card = true; else if (w[i].equals("second")) c.second = true; else if (w[i].equals("hill")) c.hill = true; else if (w[i].equals("discard")) c.discard = true; else if (w[i].startsWith("nth=")) c.nth = Integer.parseInt(w[i].substring(4)); else if (w[i].startsWith("every=")) c.every = Integer.parseInt(w[i].substring(6)); /* X73: a banner for every n taken */ else if (w[i].startsWith("from=")) c.from = Integer.parseInt(w[i].substring(5)); /* X64: banners from the n-th of these taken (any line of that side and kind) */ else if (w[i].startsWith("at=")) { c.at = new HashSet<>(); for (String x : w[i].substring(3).split("/")) c.at.add(Board.parse(x)); } /* X18: the enemy discards a card, its hand 1 smaller */ else s.problems.add("capture: " + val); } s.captures.add(c); break; }
        case "reserve": { Reserve r = new Reserve(); r.group = w[0]; r.side = Side.valueOf(w[1]); for (int i = 2; i < w.length; i++) { if (w[i].startsWith("after=")) r.afterTurns = Integer.parseInt(w[i].substring(6)); else if (w[i].equals("own")) r.own = true; else if (w[i].equals("together")) r.together = true; else if (w[i].equals("stay")) r.stay = true; else if (w[i].startsWith("section=")) { for (String f : w[i].substring(8).split(",")) r.sections.add(Flank.valueOf(f)); } else if (w[i].equals("forest")) r.forest = true; else if (w[i].equals("any")) r.anyCard = true; else if (w[i].equals("army")) { r.anyCard = true; r.armyCard = true; } else if (w[i].equals("returns")) r.returns = true; else if (w[i].equals("attach")) r.attach = true; /* X50: its leader is placed only with a unit set this turn */ else if (w[i].equals("rolled")) r.rolled = true; else if (w[i].equals("legal")) { r.legal = true; r.anyCard = true; } else if (w[i].equals("each")) { r.each = true; r.stay = true; } else if (w[i].equals("fit")) { r.each = true; r.fit = true; } else if (w[i].equals("stream")) { r.each = true; r.queue = true; } else if (w[i].startsWith("prev=")) r.prev = w[i].substring(5);   /* X36/X37: each unit is one order of a Section card, onto its hexes in that section */ else if (w[i].startsWith("command=+")) r.command = Integer.parseInt(w[i].substring(9)); else if (w[i].startsWith("max=")) r.max = Integer.parseInt(w[i].substring(4)); else if (w[i].startsWith("hexes=")) { for (String x : w[i].substring(6).split("/")) r.hexes.add(Board.parse(x)); } else if (w[i].startsWith("follows=")) r.follows = w[i].substring(8); else if (w[i].startsWith("at=choose")) { r.choose = true; if (w[i].startsWith("at=choose:")) r.chooseFrom = Integer.parseInt(w[i].substring(10)); } else if (w[i].equals("loose")) r.loose = true; else if (w[i].equals("oneside")) { r.loose = true; r.oneSide = true; } else if (w[i].startsWith("at=rolls:")) { String[] q = w[i].substring(9).split(":"); r.rollFace = q[0]; r.rollFrom = Integer.parseInt(q[1]); r.rollAuto = Integer.parseInt(q[2]); } else if (w[i].startsWith("at=roll:")) r.rollFace = w[i].substring(8); else if (w[i].equals("secret")) r.secret = true; else if (w[i].equals("rally")) r.rally = true; else if (w[i].equals("when=woken")) r.whenWoken = true; else if (w[i].equals("apart")) r.apart = true; else if (w[i].equals("bar=all")) { r.bar = true; r.barAll = true; } else if (w[i].startsWith("foecards=")) r.foeCards = Integer.parseInt(w[i].substring(9)); else if (w[i].equals("skip")) r.skip = true; else if (w[i].equals("must")) r.must = true; else if (w[i].equals("room")) r.room = true; else if (w[i].startsWith("pool=")) r.pool = w[i].substring(5); else if (w[i].startsWith("gain=")) r.gain = Integer.parseInt(w[i].substring(5)); else if (w[i].startsWith("deadline=")) r.deadline = Integer.parseInt(w[i].substring(9)); else if (w[i].startsWith("nearhill=")) r.nearHill = Integer.parseInt(w[i].substring(9)); else if (w[i].equals("when=fort")) r.whenFort = true; else if (w[i].equals("wait")) r.waitRoom = true; else if (w[i].startsWith("at=")) r.at = Integer.parseInt(w[i].substring(3)); else if (w[i].equals("bar")) r.bar = true; else if (w[i].equals("place")) r.place = true; else if (w[i].equals("safe")) r.safe = true; else if (w[i].equals("anysec")) r.anySec = true; else if (w[i].equals("pair")) r.pair = true; /* X72: one order of a Section card, in any section */ else if (w[i].equals("quiet")) r.quiet = true; /* X72: no battle the turn it comes */ else if (w[i].equals("single")) r.single = true; else if (w[i].startsWith("with=")) r.with = w[i].substring(5); else if (w[i].startsWith("needs=")) r.needs = w[i].substring(6); else if (w[i].startsWith("steps=")) r.steps = Integer.parseInt(w[i].substring(6)); else if (w[i].startsWith("deep=")) r.deep = Integer.parseInt(w[i].substring(5)); else if (w[i].startsWith("banners=+")) r.extraBanners = Integer.parseInt(w[i].substring(9)); else for (String c : w[i].split(",")) r.cards.add(Card.valueOf(c)); } s.reserves.add(r); break; }
        case "campraid": {
          CampRaid c = new CampRaid(); c.side = Side.valueOf(w[0]);
          for (int i = 1; i < w.length; i++) {
            if (w[i].startsWith("per=")) c.per = Integer.parseInt(w[i].substring(4));
            else if (w[i].startsWith("banners=")) c.banners = Integer.parseInt(w[i].substring(8));
            else if (w[i].startsWith("min=")) c.min = Integer.parseInt(w[i].substring(4));
            else if (w[i].startsWith("from=")) c.from = Integer.parseInt(w[i].substring(5));   // 308: no banner for the first camp
            else if (w[i].startsWith("hexes=")) for (String x : w[i].substring(6).split("/")) c.hexes.add(Board.parse(x));
          }
          s.campRaids.add(c); break;
        }
        case "rule": s.specialRules.add(val); break;
        default: break;   // unknown keys are kept in the source only (forward compatible)
      }
    }
    for (Side sd : Side.values()) { s.cards.putIfAbsent(sd, 5); s.sideName.putIfAbsent(sd, sd.name()); }
    Set<Hex> seen = new HashSet<>();
    for (UnitDef u : s.units) {
      if (u.hex == null) { if (u.reserve == null || (s.reserve(u.reserve) == null && !(PLACE.equals(u.reserve) && u.placeAt != null) && !"Ambush".equals(u.reserve) && !"Offmap".equals(u.reserve))) s.problems.add("unit off the battlefield without a reserve rule"); continue; }
      Terrain t = s.terrain.get(u.hex);
      if (t != null && t.impassable() && !(t == Terrain.CITY_WALL && s.scalable.contains(u.hex)) && !(t == Terrain.WATER && ("Ship".equals(u.special) || s.options.stream().anyMatch(o -> o.startsWith("NILE_SHIP:" + u.special.replace(' ', '_') + "=")))) && !(t == Terrain.SEACOAST && (s.options.contains("COAST_OPEN") || u.fixed))) s.problems.add("unit on " + t + " at " + u.hex);   // a scalable wall may be held
      if (!u.emplaced && !seen.add(u.hex)) s.problems.add("two units at " + u.hex);   // (an emplaced war machine or X19 wagon shares its hex)
    }
    s.autoRiverTiles();
    return s;
  }

  private static final String[] DIRS = { "E", "NE", "NW", "W", "SW", "SE" };
  /** River, ford and bridge hexes given no river: tile are drawn with one chosen from their river neighbours (the X
   *  scenarios, read from the catalogue maps, name only the terrain): straight across, or a bend; a river end runs on
   *  off the battlefield, or straight on. The rotations are the ones the GMT scenarios use for the same shapes. */
  void autoRiverTiles() {
    Set<Hex> water = new HashSet<>();
    for (Map.Entry<Hex, Terrain> e : terrain.entrySet()) if (e.getValue() == Terrain.RIVER || e.getValue() == Terrain.FORDABLE_RIVER || e.getValue() == Terrain.BRIDGE) water.add(e.getKey());
    if (options.contains("DITCH_MUD")) for (String o : options) if (o.startsWith("DITCH_LOW:")) for (String x : o.substring(10).split("/")) water.add(Board.parse(x));   // X80: the muddy ditch drawn as a stream
    for (String o : options) if (o.startsWith("STREAM=")) for (String x : o.substring(7).split("/")) water.add(Board.parse(x));   // JB17: the streams drawn as streams (they play as clear ground)
    for (Hex h : water) {
      if (riverTiles.containsKey(h) || tiles.containsKey(h)) continue;   // JD147: a wall tile kept as drawn, played as a ford
      List<Integer> to = new ArrayList<>(), off = new ArrayList<>();
      for (int i = 0; i < 6; i++) {
        Hex n = Board.step(h, DIRS[i]);
        if (n != null && water.contains(n)) to.add(i);
        else if (n == null || n.r < 1 || n.r > rows || n.c < 1 || n.c > (n.r % 2 == 1 ? cols : cols - 1)) off.add(i);
      }
      while (to.size() < 2) {
        int a = to.isEmpty() ? (off.isEmpty() ? 0 : off.get(0)) : to.get(0);
        if (to.isEmpty()) { to.add(a); continue; }
        int b = (a + 3) % 6;
        for (int o : off) if (o != a && Math.abs(o - a) != 1 && Math.abs(o - a) != 5) { b = o; if (o == (a + 3) % 6) break; }
        to.add(b);
      }
      int a = to.get(0), b = to.get(1), d = Math.min(Math.abs(a - b), 6 - Math.abs(a - b));
      if (d == 1) b = (b + 3) % 6;   // a sharp turn: drawn straight on
      boolean ford = terrain.get(h) == Terrain.FORDABLE_RIVER || (terrain.get(h) == Terrain.RIVER && options.contains("FORDABLE_RIVERS"));
      String pair = DIRS[Math.min(a, b)] + DIRS[Math.max(a, b)];
      String tile; int rot;
      switch (pair) {
        case "EW": tile = "s"; rot = 0; break;
        case "NESW": tile = "s"; rot = 5; break;
        case "NWSE": tile = "s"; rot = 1; break;
        case "ENW": tile = "b"; rot = 3; break;
        case "ESW": tile = "b"; rot = 5; break;
        case "NESE": tile = "b"; rot = 4; break;
        case "NEW": tile = "b"; rot = 2; break;
        case "NWSW": tile = "b"; rot = 1; break;
        case "WSE": tile = "b"; rot = 0; break;
        default: tile = "s"; rot = 0;
      }
      String img = tile.equals("s") ? (ford ? "ford01" : "river") : (ford ? "ford02" : "riverbend");
      riverTiles.put(h, new String[] { img, "" + rot });
    }
  }

  public Board buildBoard() {
    Board b = new Board(cols, rows);
    for (Map.Entry<Side, Character> e : edges.entrySet()) b.setEdge(e.getKey(), e.getValue());
    boolean ford = option("FORDABLE_RIVERS");   // "The river is fordable": every river hex is a fordable river hex
    for (Map.Entry<Hex, Terrain> e : terrain.entrySet()) b.setTerrain(e.getKey(), ford && e.getValue() == Terrain.RIVER ? Terrain.FORDABLE_RIVER : e.getValue());
    if (option("LIGHT_FORD") || option("LIGHT_FORD_MOUNTED")) for (Map.Entry<Hex, Terrain> e : terrain.entrySet()) if (e.getValue() == Terrain.RIVER) b.setTerrain(e.getKey(), Terrain.FORDABLE_RIVER);   // 407: fordable, by light foot only (Game.fordBars)
    if (option("IMPASSABLE_HILLS")) for (Map.Entry<Hex, Terrain> e : terrain.entrySet()) if (e.getValue() == Terrain.HILL) b.block(e.getKey());   // "The hill hexes are impassable"
    for (Map.Entry<Hex, String> e : labels.entrySet()) b.setLabel(e.getKey(), e.getValue());
    for (Hex h : impassable) b.block(h);
    for (String o : options) if (o.startsWith("CRAG=")) for (String x : o.substring(5).split("/")) b.block(Board.parse(x));   // JB21: the crags (drawn as broken ground)
    if (option("COAST_OPEN")) for (Map.Entry<Hex, Terrain> e : terrain.entrySet()) if (e.getValue() == Terrain.SEACOAST) b.open(e.getKey());   // JB02: the seacoast may be entered
    for (Hex h : scalable) if (terrain.get(h) == Terrain.CITY_WALL) b.open(h);   // a scalable city wall tile
    for (Map.Entry<Hex, List<String>> e : ramparts.entrySet()) for (String d : e.getValue()) { Hex n = Board.step(e.getKey(), d); if (n != null) b.addRampart(e.getKey(), n); }
    b.spreadWaterNames();   // a river's or sea's name on every hex of it (core standard, Mark, 19 Nov 2026)
    return b;
  }
  public boolean option(String o) { return options.contains(o); }
  /** Reserve group of leaders placed by their side before the first turn. */
  public static final String PLACE = "PLACE";
  /** Rule keys of the scenario's optional rules ("optional:" lines), in force only when the players choose them. */
  public final List<String> optionals = new ArrayList<>();
  /** edge: SIDE N|S|W|E (ML03-ML05): the board edge the side plays from. */
  public final Map<Side, Character> edges = new EnumMap<>(Side.class);
  /** Sides that place their off-board leaders ("leader: ... off ... place") before the first turn, in this order, after
   *  seeing their Command cards (117 Asculum). */
  public final List<Side> placeLeaders = new ArrayList<>();
  /** Hexes impassable to mounted units only (C3i11's watchtower). */
  public final Set<Hex> noMounted = new HashSet<>();
  /** Scalable City Wall hexes (terrain rules, commandsandcolors.net; 308, 309, 603): the wall rules replace rampart sides. */
  public final Set<Hex> scalable = new HashSet<>();
  public final Set<Hex> seeThrough = new HashSet<>();
  public final Set<Hex> blockSight = new HashSet<>();
  public final Map<String, Set<Hex>> zones = new HashMap<>();
  public final Map<Hex, Terrain> lookAs = new HashMap<>();
  /** Siege rules (GC04 The Siege of Jerusalem): the besieging side (null: none), its siege towers' starting hexes, the
   *  hexes of the defenders' units with hot oil, the city hexes a besieging unit wins by entering, and the testudo. */
  public Side siegeSide; public boolean siegeTestudo;
  public final List<Hex> siegeTowers = new ArrayList<>(), siegeOil = new ArrayList<>(), siegeCity = new ArrayList<>();
  /** Hexes that count as hills for battle besides their own terrain (308: the Gallic camps). */
  public final Set<Hex> hillAlso = new HashSet<>();
  /** X29: hedge hexsides ("hedge: a/b ..."), in force with the HEDGES rule. */
  public final Set<String> hedges = new HashSet<>();
  public final List<List<Hex>> hedgeList = new ArrayList<>();
  public static String side(Hex a, Hex b) { return a.compareTo(b) < 0 ? a.c + "," + a.r + "|" + b.c + "," + b.r : b.c + "," + b.r + "|" + a.c + "," + a.r; }
  /** X19 (ELEVATION): the level 2 hill hexes. */
  public final Set<Hex> hill2 = new HashSet<>();
  /** Battle of Champions (602 Thyreatis): champion blocks a side, and who moves first on a tie; 0 when none. */
  public int champions; public Side championsTie = Side.BOTTOM;
}
