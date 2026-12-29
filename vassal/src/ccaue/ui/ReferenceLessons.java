// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;

import ccaue.engine.Card;
import ccaue.engine.Types.Kind;
import ccaue.engine.Types.Weight;
import ccaue.lessons.Lesson;
import java.util.*;

/**
 * The tutorial's reference sections (Mark, 21 Nov 2026: "also include a Unit, leader, terrain and cards sections (both
 * decks)"), made by the module so they follow its own unit and terrain data: Units (every unit type, its card as the
 * hover shows it), Terrain (every kind of terrain, its effects), and the Command cards of the standard 60-card deck and of
 * the 100-card Epic Ancients II deck, one step per card with its face, its count and what it does (our own words).
 * the Leaders (attached, next to a unit, alone; their casualty checks). The rule-book course plays the Leaders' rules
 * too. Each is read only: Next and Back through the steps, then Finish.
 */
public final class ReferenceLessons {
  private ReferenceLessons() {}

  /** The reference sections, in the course list's order. */
  public static List<Lesson> all() {
    List<Lesson> l = new ArrayList<>();
    l.add(units()); l.add(leaders()); l.add(terrain()); l.add(cards(false)); l.add(cards(true));
    return l;
  }

  static String head(String id, String title, String rules) {
    return "lesson: " + id + "\ncourse: reference\ntitle: " + title + "\nrules: " + rules + "\nseed: 1\nplayer: BOTTOM\n";
  }
  static String step(String light, String say) { return "\nstep:\n" + (light.isEmpty() ? "" : "light: " + light + "\n") + "say: " + say.replace("\n", " ") + "\n"; }
  static String doneTry(String say) { return "\ntry:\nsay: " + say + "\ngoal: none\n"; }

  // ---------------------------------------------------------------- units

  static final Kind[] FOOT = { Kind.LI, Kind.LB, Kind.LS, Kind.AX, Kind.WR, Kind.MI, Kind.HI, Kind.LWM, Kind.WM };
  static final Kind[] MOUNTED = { Kind.LC, Kind.LBC, Kind.LTC, Kind.LCH, Kind.MC, Kind.CM, Kind.CCM, Kind.HC, Kind.HCC, Kind.HCH, Kind.EL };
  static String art(Kind k) {
    switch (k) {
      case LI: return "grk_inf_lt"; case LB: return "est_inf_lt_bow"; case LS: return "car_inf_lt_slings"; case AX: return "grk_inf_aux";
      case WR: return "bar_inf_war"; case MI: return "rom_inf_md"; case HI: return "grk_inf_hvy"; case WM: return "rom2_warmachine";
      case LWM: return "car_ltwarmachine"; case LC: return "car_cav_lt"; case LBC: return "est_cav_lt_bow"; case LCH: return "bar_char";
      case LTC: return "est_char_lt"; case MC: return "rom_cav_md"; case CM: return "est_cav_camel"; case CCM: return "est_cav_camel_cat";
      case HC: return "grk_cav_hvy"; case HCC: return "est_cav_hvy_cat"; case HCH: return "est_char_hvy"; default: return "est_elephants";
    }
  }
  /** The special units of particular scenarios and expansions: {side, kind, hex, art, flags, rule key}. The legions are the
   *  other side's (the Marian legion rule is an army's); the rest stand in the second row. */
  static final String[][] SPECIALS = {
    { "BOTTOM", "MI", "1,2", "grk_inf_hop2", "", "Hoplite" },
    { "BOTTOM", "HI", "2,2", "car_inf_hv", "special=Sacred_Band", "Sacred_Band" },
    { "BOTTOM", "HI", "3,2", "grk_inf_silver", "special=Silver_Shields", "Silver_Shields" },
    { "BOTTOM", "HI", "4,2", "rom3_inf_hvy", "special=Praetorian_Guard", "Praetorian_Guard" },
    { "BOTTOM", "AX", "5,2", "spa_inf_aux", "special=Skiritae", "Skiritae" },
    { "BOTTOM", "MC", "6,2", "grk_cav_med", "special=Companions", "Companions" },
    { "BOTTOM", "MI", "7,2", "est_inf_med", "special=Immortals", "Immortals" },
    { "BOTTOM", "MI", "8,2", "spa_inf_hop", "special=Veterans", "Veterans" },
    { "BOTTOM", "HI", "9,2", "rom2_inf_hvy", "special=Legio_X", "Legio_X" },
    { "BOTTOM", "AX", "10,2", "est_inf_aux", "bow", "Bow_auxilia" },
    { "BOTTOM", "CM", "11,2", "est_cav_camel", "special=Bow_Camels", "Bow_Camels" },
    { "TOP", "HI", "6,1", "rom2_inf_hvy", "", "Legion" },
    { "TOP", "MI", "8,1", "rom2_inf_med", "", "Legion" },
  };
  /** Where each unit type stands on the Units battlefield. */
  static Map<Kind, String> unitHexes() {
    Map<Kind, String> m = new LinkedHashMap<>();
    for (int i = 0; i < FOOT.length; i++) m.put(FOOT[i], (2 + i) + ",7");
    for (int i = 0; i < MOUNTED.length; i++) m.put(MOUNTED[i], (1 + i) + ",4");
    return m;
  }
  public static Lesson units() {
    Map<Kind, String> at = unitHexes();
    StringBuilder b = new StringBuilder(head("ref-units", I18n.t("lesson.ref.units"), I18n.t("lesson.ref.unitsRules")));
    b.append("scenario:\nname: ").append(I18n.t("lesson.ref.units")).append("\nboard: 13 9\nside: TOP Enemy cards=4\nside: BOTTOM Army cards=4 first\nbanners: 9\n");
    for (Map.Entry<Kind, String> e : at.entrySet()) b.append("unit: BOTTOM ").append(e.getKey().name()).append(' ').append(e.getValue()).append(" art=").append(art(e.getKey())).append('\n');
    for (String[] sp : SPECIALS) b.append("unit: ").append(sp[0]).append(' ').append(sp[1]).append(' ').append(sp[2]).append(" art=").append(sp[3]).append(sp[4].isEmpty() ? "" : " " + sp[4]).append('\n');
    b.append("option: HOPLITE MARIUS:TOP\nend\n");
    b.append(step("UNITS:BOTTOM", I18n.t("lesson.ref.unitsIntro")));
    b.append(step(hexesOf(at, FOOT), I18n.t("lesson.ref.foot")));
    for (Kind k : FOOT) b.append(step(at.get(k), unitSay(k, at.get(k))));
    b.append(step(hexesOf(at, MOUNTED), I18n.t("lesson.ref.mounted")));
    for (Kind k : MOUNTED) b.append(step(at.get(k), unitSay(k, at.get(k))));
    StringBuilder all = new StringBuilder(); for (String[] sp : SPECIALS) all.append(all.length() == 0 ? "" : " ").append(sp[2]);
    b.append(step(all.toString(), I18n.t("lesson.ref.specials")));
    for (String[] sp : SPECIALS) b.append(step(sp[2], I18n.t("lesson.ref.special." + sp[5]) + "<p>{unit " + sp[2] + "}</p>"));
    b.append(doneTry(I18n.t("lesson.ref.unitsTry")));
    return Lesson.parse(b.toString());
  }
  static String hexesOf(Map<Kind, String> at, Kind[] ks) { StringBuilder b = new StringBuilder(); for (Kind k : ks) b.append(b.length() == 0 ? "" : " ").append(at.get(k)); return b.toString(); }
  static String unitSay(Kind k, String hex) {
    String w = I18n.t("lesson.ref.weight." + k.weight.name());
    String note = I18n.has("lesson.ref.unit." + k.name()) ? " " + I18n.t("lesson.ref.unit." + k.name()) : "";
    return "<b>" + I18n.t("kind." + k.name()) + "</b> (" + I18n.t("lesson.ref.classed", w) + ", " + I18n.t("lesson.ref.blocks", k.blocks) + ")." + note + "<p>{unit " + hex + "}</p>";
  }

  // ---------------------------------------------------------------- Leaders

  public static Lesson leaders() {
    StringBuilder b = new StringBuilder(head("ref-leaders", I18n.t("lesson.ref.leaders"), I18n.t("lesson.ref.leadersRules")));
    b.append("scenario:\nname: ").append(I18n.t("lesson.ref.leaders")).append("\nboard: 13 9\nside: TOP Enemy cards=4\nside: BOTTOM Army cards=4 first\nbanners: 9\n");
    b.append("unit: BOTTOM MI 4,7 art=rom_inf_md\nunit: BOTTOM HI 8,7 art=rom_inf_hv\nunit: BOTTOM MC 11,8 art=rom_cav_md\n");
    b.append("leader: BOTTOM Scipio 4,7 art=rom_leader_grey\nleader: BOTTOM Laelius 9,8 art=rom_leader_grey\nleader: BOTTOM Marcius 6,9 art=rom_leader_grey\n");
    b.append("unit: TOP MI 4,5 art=car_inf_md\nunit: TOP HI 8,5 art=car_inf_hv\nleader: TOP Hanno 8,5 art=car_leader\nend\n");
    b.append(step("LEADERS", I18n.t("lesson.ref.leadersIntro")));
    b.append(step("4,7", I18n.t("lesson.ref.leaderAttached")));
    b.append(step("8,7 9,8", I18n.t("lesson.ref.leaderNext")));
    b.append(step("4,7", I18n.t("lesson.ref.leaderCheck")));
    b.append(step("6,9", I18n.t("lesson.ref.leaderAlone")));
    b.append(step("LEADERS", I18n.t("lesson.ref.leaderCards")));
    b.append(doneTry(I18n.t("lesson.ref.leadersTry")));
    return Lesson.parse(b.toString());
  }

  // ---------------------------------------------------------------- terrain

  /** The kinds of terrain shown, each on its own hex (with its tile), and the step's extra words. */
  static final String[][] TERRAIN = {
    { "HILL", "3,3", "" }, { "FOREST", "5,3", "" }, { "BROKEN", "7,3", "" }, { "MARSH", "9,3", "" }, { "CAMP", "11,3", "" },
    { "FORDABLE_RIVER", "6,6", "ford01 1" }, { "RIVER", "4,6", "river 1" }, { "BRIDGE", "8,6", "river 1" }, { "BUILDINGS", "11,7", "" },
  };
  public static Lesson terrain() {
    StringBuilder b = new StringBuilder(head("ref-terrain", I18n.t("lesson.ref.terrain"), I18n.t("lesson.ref.terrainRules")));
    b.append("scenario:\nname: ").append(I18n.t("lesson.ref.terrain")).append("\nboard: 13 9\nside: TOP Enemy cards=4\nside: BOTTOM Army cards=4 first\nbanners: 9\n");
    for (String[] t : TERRAIN) b.append("terrain: ").append(t[0]).append(' ').append(t[1]).append('\n');
    // the river runs across the battlefield: its other hexes, so it reads as one
    String river = "1,6 2,6 3,6 5,6 7,6 9,6 10,6 11,6 12,6 13,6";
    b.append("terrain: RIVER ").append(river).append('\n');
    for (String h : river.split(" ")) b.append("river: ").append(h).append(" river 1\n");
    for (String[] t : TERRAIN) if (!t[2].isEmpty()) b.append("river: ").append(t[1]).append(' ').append(t[2]).append('\n');
    b.append("rampart: 3,8 NE NW\ntile: 3,8 rampart 0\n");
    b.append("unit: BOTTOM MI 7,8 art=rom_inf_md\nunit: TOP MI 7,1 art=car_inf_md\nend\n");
    b.append(step("", I18n.t("lesson.ref.terrainIntro")));
    for (String[] t : TERRAIN) b.append(step(t[1], "{terrain " + t[1] + "}" + (I18n.has("lesson.ref.terrain." + t[0]) ? "<p>" + I18n.t("lesson.ref.terrain." + t[0]) + "</p>" : "")));
    b.append(step("3,8", "{terrain 3,8}<p>" + I18n.t("lesson.ref.terrain.RAMPART") + "</p>"));
    b.append(step("", I18n.t("lesson.ref.terrainMore")));
    b.append(doneTry(I18n.t("lesson.ref.terrainTry")));
    return Lesson.parse(b.toString());
  }

  // ---------------------------------------------------------------- Command cards

  /** The standard deck (60 cards) or the Epic Ancients II deck (100), one step per card, each with its face. */
  public static Lesson cards(boolean epic) {
    String id = epic ? "ref-cards-epic" : "ref-cards";
    StringBuilder b = new StringBuilder(head(id, I18n.t(epic ? "lesson.ref.cardsEpic" : "lesson.ref.cards"), I18n.t(epic ? "lesson.ref.cardsEpicRules" : "lesson.ref.cardsRules")));
    b.append("scenario:\nname: ").append(I18n.t(epic ? "lesson.ref.cardsEpic" : "lesson.ref.cards")).append("\nboard: 13 9\nside: TOP Enemy cards=4\nside: BOTTOM Army cards=4 first\nbanners: 9\n");
    b.append("unit: BOTTOM MI 7,8 art=rom_inf_md\nunit: TOP MI 7,1 art=car_inf_md\nend\n");
    b.append(step("", I18n.t(epic ? "lesson.ref.cardsEpicIntro" : "lesson.ref.cardsIntro")));
    Card.Group grp = null;
    for (Card c : Card.values()) {
      int n = epic ? c.epicCount : c.count; if (n == 0) continue;
      if (c.group != grp) { grp = c.group; b.append(step("", I18n.t("lesson.ref.group." + grp.name()))); }
      String say = "<b>" + I18n.t("card." + c.name()) + "</b> · " + I18n.t("lesson.ref.copies", n) + "<br>" + I18n.t("lesson.card." + c.name());
      if (epic) say += "<br><i>" + I18n.t(c.epicField() && c.epicArmy() ? "lesson.ref.epicBoth" : c.epicArmy() ? "lesson.ref.epicArmy" : c == Card.FIRST_STRIKE ? "lesson.ref.epicReaction" : "lesson.ref.epicField") + "</i>";
      if (epic && c.count == 0) say += "<br><i>" + I18n.t("lesson.ref.epicOnly") + "</i>";
      b.append("\nstep:\ncard: ").append(epic ? "EPIC:" : "").append(c.name()).append("\nsay: ").append(say).append('\n');
    }
    b.append(doneTry(I18n.t("lesson.ref.cardsTry")));
    return Lesson.parse(b.toString());
  }
  /** Every card's own-words summary key (the tests check each one is there). */
  public static List<String> cardKeys() { List<String> l = new ArrayList<>(); for (Card c : Card.values()) if (!c.isHidden()) l.add("lesson.card." + c.name()); return l; }
}
