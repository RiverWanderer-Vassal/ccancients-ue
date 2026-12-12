// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;

import ccaue.engine.Scenario;
import java.util.*;
import java.util.regex.Pattern;

/**
 * The scenario browser's filter by special rule type (Mark, 23 Nov 2026: "a filter for scenarios by special rule type
 * (might be a long list, so nested menu may be needed)"; core standard "The scenario browser"). A scenario's types are
 * the rule keys it plays under: each "option:" key, and the rules its other lines make (hold, exit, capture, camp
 * raid, reserves, a growing hand, optional rules). Each type falls in one category (Victory, Command and cards,
 * Leaders, Combat, Movement, Terrain and works, Unit types and armies, Set-up and arrivals, Other), by its key in that
 * order or by the property ruletype.cat.KEY; its name is ruletype.KEY, or its key in words.
 *
 * Game-specific (the keys are this game's); the nested menu it fills is the possibly-core part ({@link RuleFilter}).
 */
final class RuleTypes {
  private RuleTypes() { }
  static final String[] CATS = { "victory", "command", "leaders", "combat", "movement", "terrain", "units", "setup", "other" };
  /** Each category's key pattern, tried in {@link #CATS} order (victory first: "LEADER_BANNERS" is about banners). */
  static final Map<String, Pattern> MATCH = new LinkedHashMap<>();
  static {
    MATCH.put("victory", Pattern.compile("WIN|BANNER|VICTORY|^HOLD$|^EXIT$|^CAPTURE|OBJECTIVE|SEIZE|OCCUPY|DRAW_TIE|BLOODY_DRAW|DECK_END|LOOT|ESCORT|END_HOLD|END_EXIT|SECTION_HOLD|MUST_EXIT|EXIT_|MISSION|GO_TELL"));
    MATCH.put("command", Pattern.compile("CARD|DECK|HAND|ORDER|FIRST_TURNS|PASS_TURNS|COMMAND|TACTICAL|^LINE_|DRAW|INSPIRED|SURPRISE|WAKE|DORMANT|MOMENTUM|PAUSE|REST_TURN|BATTLE_DAYS|^DAY_|PINNED|RALLY|FIRST_CHOICE|FIRST_ONCE|FIRST_ROLL|RELEASE|LEADERSHIP|DOUBLE_TIME|SHUFFLE|CDG"));
    MATCH.put("leaders", Pattern.compile("LEADER|NAMED|COMMANDER|SPARTACUS|HERO|ASSASSIN|SINGLE_COMBAT|DEVOTIO|DOSITHEUS"));
    MATCH.put("terrain", Pattern.compile("RIVER|FORD|HILL|FOREST|CAMP|WORKS|RAMPART|WALL|DITCH|TRENCH|BRIDGE|COAST|^SEA$|SHORE|BEACH|SWAMP|MIRE|WET|GROVE|PALM|VILLAGE|TOWN|GATE|FORT|PALISADE|LAAGER|CALTROPS|CLIFF|STEEP|ELEV|LEVEL|ROUGH|BADLANDS|DESERT|TEMPLE|ALTAR|TOWER|ROAD|SIGHT|IMPASSABLE|ENTRENCH|^DIG|SWOLLEN|DROWN|TREE|SEE_OVER|SHELTER|REFUGE|SIEGE|MARSH"));
    MATCH.put("combat", Pattern.compile("SWORD|HELMET|DICE|DIE$|_DIE_|FIRE|RANGE|FLAG|OUTFLANK|FLANK_ANY|PILUM|BATTLE|CHARGE|ARMOUR|HIT|SUPPORT|SHOCK|FIGHT|CLOSE|REROLL|MISS|COMBINED|ATTACK|TERROR|PANIC|FRIGHT|ROUT|FIRST_STRIKE|FIRST_DICE|FIRST_SWORD|PLUS|MINUS|SCYTHE|IMMUNE|SLING|NOISE"));
    MATCH.put("movement", Pattern.compile("MOVE|RETREAT|EVADE|MARCH|RUSH|FLEE|ADVANCE|PASS|BALK|STEP|CONTACT|REDEPLOY|REACH|NO_ENTER|SIDEWAYS"));
    MATCH.put("units", Pattern.compile("ELEPHANT|^EL_|CHARIOT|PHALANX|HOPLITE|LEGION|MARIUS|JULIAN|IMPERIAL|^AX_|^LC_|^LI_|^WR_|CAV|HORSE|MOUNTED|PELTAST|MACHINE|WAR_CARTS|SHIP|KIND|SPECIAL|VET|IMMORTAL|ARMIES|ARMY|NOBLE|GERMAN|PARTHIAN|LIGHT|HEAVY|TURNCOAT|DEFECT|UNRELIABLE|WAGON|BAGGAGE|PYRRHIC|INTEGRITY|TIRED|WAVER|LEVY|CUTTERS"));
    MATCH.put("setup", Pattern.compile("SETUP|RESERVE|REINF|ENTER|ARRIV|RELIEF|REPLACE|AMBUSH|ZONE|DISCOVER|PLACE|SAFE|FORCES|START"));
  }
  /** A rule key: capitals, digits and underscores, from a capital (an option's leader names and values are not). */
  static final Pattern KEY = Pattern.compile("[A-Z][A-Z0-9_]+");

  /** The rule types of a scenario (its keys), in its own order. */
  static Set<String> of(Scenario s) {
    Set<String> t = new LinkedHashSet<>();
    if (!s.holds.isEmpty()) t.add("HOLD");
    if (!s.exits.isEmpty()) t.add("EXIT");
    if (!s.captures.isEmpty()) t.add("CAPTURE");
    if (!s.campRaids.isEmpty()) t.add("CAMP_RAID");
    if (!s.reserves.isEmpty()) t.add("RESERVE");
    if (!s.handGrow.isEmpty()) t.add("HAND_GROW");
    for (String o : s.options) {
      int i = 0; while (i < o.length() && o.charAt(i) != ':' && o.charAt(i) != '=') i++;
      String k = o.substring(0, i);
      if (KEY.matcher(k).matches() && !Game_OPTIONAL.equals(k)) t.add(k);
    }
    if (!s.optionals.isEmpty()) t.add("OPTIONAL");
    return t;
  }
  static final String Game_OPTIONAL = ccaue.engine.Game.OPTIONAL_RULES;
  /** A type's category ({@link #CATS}). */
  static String category(String key) {
    String c = I18n.text().rawOr("ruletype.cat." + key, null);
    if (c != null) return c;
    if (key.equals("OPTIONAL")) return "other";
    for (Map.Entry<String, Pattern> e : MATCH.entrySet()) if (e.getValue().matcher(key).find()) return e.getKey();
    return "other";
  }
  /** A type's name: ruletype.KEY, or the key in words ("LEADER_MOVE2" -> "Leader move 2"). */
  static String label(String key) {
    String l = I18n.text().rawOr("ruletype." + key, null);
    if (l != null) return l;
    String w = key.toLowerCase(Locale.ROOT).replace('_', ' ').replaceAll("([a-z])([0-9])", "$1 $2").trim();
    return I18n.cap(w);
  }
  static String categoryLabel(String cat) { return I18n.t("ui.browser.rules.cat." + cat); }

  /** Every type the scenarios play under, by category (in {@link #CATS} order), each with how many scenarios have it. */
  static Map<String, SortedMap<String, Integer>> index(Collection<Scenario> all) {
    Map<String, SortedMap<String, Integer>> m = new LinkedHashMap<>();
    for (String c : CATS) m.put(c, new TreeMap<>());
    for (Scenario s : all) for (String k : of(s)) m.computeIfAbsent(category(k), x -> new TreeMap<>()).merge(k, 1, Integer::sum);
    m.values().removeIf(Map::isEmpty);
    return m;
  }
  /** Does a scenario match the filter: "" any; "cat:victory" any rule of that category; else the type key itself. */
  static boolean matches(Scenario s, String filter) {
    if (filter == null || filter.isEmpty()) return true;
    if (filter.startsWith("cat:")) { String c = filter.substring(4); for (String k : of(s)) if (category(k).equals(c)) return true; return false; }
    return of(s).contains(filter);
  }
  /** What the filter's button says. */
  static String filterText(String filter) {
    if (filter == null || filter.isEmpty()) return I18n.t("ui.browser.rules.any");
    if (filter.startsWith("cat:")) return I18n.t("ui.browser.rules.anyOf", categoryLabel(filter.substring(4)));
    return label(filter);
  }
}
