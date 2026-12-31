// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;

import ccaue.engine.*;
import ccaue.engine.Board.*;
import ccaue.engine.Types.*;
import java.util.*;

/**
 * The unit and terrain aid shown on hover, on a unit's pinned aid, in the tours and the tutorial: laid out like GMT's
 * unit charts — a name band in the unit's weight colour (green light, blue medium, red heavy) with its blocks and class,
 * then one row of chart columns, followed by short notes. Terrain gets a matching short summary.
 */
public final class MiniAid {
  private MiniAid() {}

  static String weightColour(Weight w) { return w == Weight.LIGHT ? "#4f9a3a" : w == Weight.MEDIUM ? "#3a64b8" : "#c0302a"; }
  static String th(String s) { return "<td bgcolor='#d9d9d9' align=center><font size=2><i>" + s + "</i></font></td>"; }
  static String td(String s) { return "<td align=center valign=middle>" + s + "</td>"; }
  static String big(Object v) { return "<b>" + v + "</b>"; }
  static String small(String s) { return "<font size=2>" + s + "</font>"; }
  /** The card's table width: every unit card the same, the notes wrapping inside it (Mark, 22 Nov 2026). */
  static final int WIDTH = 470;

  /** Name band, blocks, and the unit's values (before terrain, cards and leaders). */
  public static String unit(Game gm, Piece u) { return unit(gm, u, null); }
  /**
   * As above, titled {@code title} instead (null: the piece's own name), and with the special unit's rule left to the
   * caller (the tutorial's UnitStudy card sets it out in full). Laid out like GMT's unit charts (Mark, 22 Nov 2026):
   * one row of Move, Fire dice, CC dice, Ignores, Evade CC, Momentum and Retreat, then short notes.
   */
  public static String unit(Game gm, Piece u, String title) {
    Kind k = u.kind;
    String col = weightColour(k.weight);
    StringBuilder sb = new StringBuilder();
    sb.append("<table cellspacing=0 cellpadding=2 border=0><tr><td bgcolor='").append(col).append("' nowrap><b><font color='white'>&nbsp;")
      .append(title != null ? title : I18n.piece(gm, u)).append("&nbsp;</font></b></td><td nowrap>&nbsp;<font size=4>");
    int full = Math.max(u.startBlocks, u.blocks);
    for (int i = 0; i < full; i++) sb.append(i < u.blocks ? "&#x25A0;" : "<font color='#aaaaaa'>&#x25A1;</font>");
    sb.append("</font></td><td nowrap><font size=2 color='").append(col).append("'>&nbsp;<b>")
      .append(I18n.t("ui.aid.class." + k.weight.name() + (k.weight == Weight.LIGHT && k.swordHits() && !k.warMachine() ? ".border" : "")))
      .append("</b></font></td></tr></table>");
    String[] v = { move(k), fire(u), close(k), ignores(gm, u), evade(k), momentum(k), big(k.retreat) };
    sb.append("<table width=").append(WIDTH).append(" cellspacing=1 cellpadding=3 border=0><tr>");
    for (String c : new String[] { "Move", "Fire", "Close", "Ignores", "Evade", "Momentum", "Retreat" }) sb.append(th(I18n.t("ui.aid.col" + c)));
    sb.append("</tr><tr>");
    for (String x : v) sb.append(td(x));
    sb.append("</tr>");
    List<String> notes = new ArrayList<>();
    if (k.fullStrengthBonus()) notes.add(I18n.t("ui.aid.fullStrength"));
    if (!k.swordHits()) notes.add(I18n.t("ui.aid.noSwords"));
    if (k == Kind.AX) { notes.add(I18n.t("ui.aid.auxSwords")); notes.add(I18n.t("ui.aid.lightOrders")); }
    else if (k.lightFoot()) notes.add(I18n.t("ui.aid.lightOrders"));
    if (k.elephant()) notes.add(I18n.t("ui.aid.elephant"));
    if (k.camel()) notes.add(I18n.t("ui.aid.camel"));
    if (k.horse()) notes.add(I18n.t("ui.aid.horseRetreat"));
    if (k.warMachine()) notes.add(I18n.t("ui.aid.warMachine"));
    if (k.forestFighter()) notes.add(I18n.t("ui.aid.forest"));
    if (u.noRanged) notes.add(I18n.t("ui.aid.noRanged"));
    if (u.bowArmed()) notes.add(I18n.t("ui.aid.bow", u.range()));
    if (u.special != null && title == null) notes.add(I18n.t("ui.aid.special", u.special));
    Piece l = gm.attachedLeader(u);
    if (l != null) notes.add(I18n.t("ui.aid.leader", I18n.piece(gm, l)));
    if (!notes.isEmpty()) sb.append("<tr><td colspan=7>").append(small(bullets(notes))).append("</td></tr>");
    return sb.append("</table>").toString();
  }

  /** One note a line; a footnote to a starred value ("* At full strength…") keeps its star instead of a bullet. */
  static String bullets(List<String> notes) {
    StringBuilder b = new StringBuilder();
    for (String n : notes) b.append(b.length() == 0 ? "" : "<br>").append(n.startsWith("*") ? "" : "• ").append(n);
    return b.toString();
  }

  static String move(Kind k) {
    if (k == Kind.WR) return I18n.t("ui.aid.move.warrior", big(1), big(2));   // the warrior's 2-hex charge
    if (k.warMachine()) return big(k.move) + "<br>" + small(I18n.t("ui.aid.move.noBattle"));
    if (k.moveBattle < k.move) return I18n.t("ui.aid.move.split", big(k.moveBattle), big(k.move));
    return big(k.move);
  }
  /** As the engine rolls them (Combat.Strike.dice): pilum 1 die; light chariots 2 also after moving; war machines none after moving. */
  static String fire(Piece u) {
    Kind k = u.kind;
    if (!u.missile()) return "–";
    String dice = u.pilum ? I18n.t("ui.aid.fire.pilum") : I18n.t("ui.aid.fire.dice", big(2), big(k == Kind.LTC ? 2 : k.warMachine() ? 0 : 1));
    return I18n.t("ui.aid.fire.range", big(u.range())) + "<br>" + small(dice);
  }
  static String close(Kind k) {
    if (k.elephant()) return small(I18n.t("ui.aid.asTarget"));
    String a = k.fullStrengthBonus() ? big((k.cc + 1) + "*") + "/" + big(k.cc) : big(k.cc);
    if (k.warMachine()) return a + "<br>" + small(I18n.t("ui.aid.cc.holdOnly"));
    if (k.battleBack != k.cc) return I18n.t("ui.aid.cc.split", a, big(k.battleBack));
    return a;
  }
  /** The unit type's own (warriors' and barbarian chariots' flag at full strength; chariots', cataphracts' and elephants'
   *  swords) and a special unit's (elite units' flag; Companions' sword). */
  static String ignores(Game gm, Piece u) {
    Kind k = u.kind;
    List<String> r = new ArrayList<>();
    if (k.fullStrengthBonus()) r.add(I18n.t("ui.aid.ign.flag"));
    else if (u.specialFlag()) r.add(I18n.t("ui.aid.ign.flagSpecial"));
    if (k.ignoresSwords() == 1 || (k.ignoresSwords() == 0 && u.specialSword(gm))) r.add(I18n.t("ui.aid.ign.sword"));
    if (k.ignoresSwords() > 1) r.add(I18n.t("ui.aid.ign.allSwords"));
    return r.isEmpty() ? "–" : small(String.join("<br>", r));
  }
  /** Mirrors Combat.canEvade (without the scenario rules, which the notes and Battle Notes give). */
  static String evade(Kind k) {
    if (k.warMachine()) return small(I18n.t("ui.aid.evade.machine"));
    if (k.weight == Weight.LIGHT && k != Kind.AX) return small(I18n.t("ui.aid.evade.may"));
    if (k == Kind.MC || k.camel()) return small(I18n.t("ui.aid.evade.medium"));
    if (k == Kind.HC || k == Kind.HCC || k == Kind.HCH) return small(I18n.t("ui.aid.evade.heavy"));
    return small(I18n.t("ui.aid.no"));
  }
  /** Mirrors Combat.canAdvance, cavExtraAllowed and bonusAllowed. */
  static String momentum(Kind k) {
    if (k.warMachine()) return small(I18n.t("ui.aid.no"));
    String adv = I18n.t(k.cavalry() ? "ui.aid.mom.cavalry" : "ui.aid.mom.advance");
    return small(adv + "<br>" + I18n.t(k.bonusWithoutLeader() ? "ui.aid.mom.battle" : "ui.aid.mom.battleLeader"));
  }

  /** Terrain: its name and how it affects movement and battle. */
  /** Each sentence on a line of its own, so the card stays narrow (Mark, 21 Nov 2026: "wrap at the second sentence for a
   *  narrower popup"). */
  static String lines(String text) { return text.replaceAll("([.!?])\\s+(?=\\p{Lu})", "$1<br>"); }
  public static String terrain(Game gm, Hex h) {
    Terrain t = gm.board.terrain(h);
    ccue.ui.TerrainByRule.Shown sh = TerrainNames.of(gm, h);   // as a special rule names it (core TerrainByRule)
    StringBuilder sb = new StringBuilder("<b>").append(sh.title).append("</b>");
    if (sh.note != null) sb.append(" <font size=2><i>").append(sh.note).append("</i></font>");
    String rule = TerrainNames.line(gm, h);
    if (rule != null) sb.append("<br><font size=2><b>").append(lines(rule)).append("</b></font>");
    if (I18n.has("ui.aid.terrain." + t.name())) sb.append("<br><font size=2>").append(lines(I18n.t("ui.aid.terrain." + t.name()))).append("</font>");
    if (gm.board.hasRamparts(h)) sb.append("<br><font size=2>").append(lines(I18n.t("ui.aid.ramparts"))).append("</font>");
    return sb.toString();
  }
}
