// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;

import ccaue.engine.Scenario;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import javax.swing.*;

/**
 * The GMT boxes of Commands &amp; Colors: Ancients (Mark, 15 Nov 2026): the Base Game and Expansions 1, 2 &amp; 3, 4, 5 (Epic
 * Ancients II) and 6, each with its box cover (art/box_*.jpg, GMT art: never committed) and its page at GMT. The scenario
 * browser shows the box a GMT scenario comes from and the boxes it also needs; Find a copy (once "Buy the game": Help ›
 * About, the Guest screen) shows all six in core's {@link ccue.ui.Boxes} (core v0.20.0+, standards "Find a copy"), each
 * opening its GMT page, with BoardGamePrices, GeekMarket (by its BoardGameGeek id) and eBay under it (Mark, 20 Nov 2026:
 * "the game is often out of stock"). BoardGameGeek ids from BoardGameGeek's own pages (20 Nov 2026); Expansions 2 &amp; 3
 * are one GMT box, found on GeekMarket under Expansion 2's id.
 */
public final class Boxes {
  private Boxes() { }
  public static final class Box {
    public final String id, art, url, search; public final int bgg; final String[] needs;
    Box(String id, String art, String url, int bgg, String search, String... needs) { this.id = id; this.art = art; this.url = url; this.bgg = bgg; this.search = search; this.needs = needs; }
    public String title() { return I18n.t("ui.box." + id); }
    public BufferedImage cover() { return Art.get(art); }
    /** The other boxes GMT says this one needs. */
    public List<Box> needs() { List<Box> l = new ArrayList<>(); for (String n : needs) l.add(byId(n)); return l; }
    /** This box as core's. */
    public ccue.ui.Boxes.Box core() { return new ccue.ui.Boxes.Box(title(), cover(), url, search, bgg); }
  }
  public static final Box[] ALL = {
    new Box("base", "box_base.jpg", "https://www.gmtgames.com/p-1250-commands-colors-ancients.aspx", 14105, "Commands & Colors Ancients"),
    new Box("exp1", "box_exp1.jpg", "https://www.gmtgames.com/p-1265-commands-colors-ancients-expansion-1-greece-eastern-kingdoms.aspx", 22605, "Commands & Colors Ancients Expansion 1 Greece Eastern Kingdoms", "base"),
    new Box("exp23", "box_exp23.jpg", "https://www.gmtgames.com/p-730-commands-colors-ancients-expansion-2-3-combo-pack.aspx", 24089, "Commands & Colors Ancients Expansion 2 3", "base"),
    new Box("exp4", "box_exp4.jpg", "https://www.gmtgames.com/p-482-c-c-ancients-exp-4-imperial-rome.aspx", 38928, "Commands & Colors Ancients Expansion 4 Imperial Rome", "base", "exp1", "exp23"),
    new Box("exp5", "box_exp5.jpg", "https://www.gmtgames.com/p-629-commands-colors-ancients-expansion-5-epic-ancients-ii.aspx", 38927, "Commands & Colors Ancients Expansion 5 Epic Ancients", "base", "exp1", "exp23"),
    new Box("exp6", "box_exp6.jpg", "https://www.gmtgames.com/p-851-commands-colors-ancients-expansion-6-the-spartan-army.aspx", 88853, "Commands & Colors Ancients Expansion 6 Spartan Army", "base", "exp1"),
  };
  static Box byId(String id) { for (Box b : ALL) if (b.id.equals(id)) return b; return null; }
  /** The Base Game's page at GMT (the About picture opens it). */
  public static String baseUrl() { return ALL[0].url; }

  /**
   * The About picture's boxes, each opening its own page at GMT (Mark, 20 Nov 2026: "individual box segments should link
   * to the gmt game page for that box"; core FrontDoor.Area), front-most first, as tools/build_about.py lays them out on
   * its 900 x 600 picture: the Base Game in front (232 high at 450,210), then the fan behind it (206 high, pivot 450,440,
   * radius 318) from the middle out: Expansion 4 upright, 2 &amp; 3 and 5 at 24 degrees, 1 and 6 at 48, cut off where the
   * fan fades out above the title.
   */
  public static List<ccue.ui.FrontDoor.Area> aboutAreas() {
    List<ccue.ui.FrontDoor.Area> l = new ArrayList<>();
    l.add(area(ALL[0], ccue.ui.FrontDoor.rotatedBox(450, 210, 232 * aspect(ALL[0]), 232, 0)));
    String[] fan = { "exp1", "exp23", "exp4", "exp5", "exp6" }; int[] angles = { -48, -24, 0, 24, 48 };
    java.awt.geom.Area fade = new java.awt.geom.Area(new java.awt.Rectangle(0, 0, 900, 324));
    for (int i : new int[] { 2, 1, 3, 0, 4 }) {
      Box b = byId(fan[i]); double a = Math.toRadians(angles[i]), cx = 450 + 318 * Math.sin(a), cy = 440 - 318 * Math.cos(a);
      java.awt.geom.Area sh = new java.awt.geom.Area(ccue.ui.FrontDoor.rotatedBox(cx, cy, 206 * aspect(b), 206, angles[i])); sh.intersect(fade);
      l.add(area(b, sh));
    }
    return l;
  }
  /** The same boxes as {@link #aboutAreas}, in the same order, drawn whole when the pointer lifts one to the front. */
  public static List<AboutLinks.Lift> aboutLifts() {
    List<AboutLinks.Lift> l = new ArrayList<>();
    l.add(new AboutLinks.Lift(ALL[0].cover(), 450, 210, 232, 0));
    String[] fan = { "exp1", "exp23", "exp4", "exp5", "exp6" }; int[] angles = { -48, -24, 0, 24, 48 };
    for (int i : new int[] { 2, 1, 3, 0, 4 }) {
      double a = Math.toRadians(angles[i]);
      l.add(new AboutLinks.Lift(byId(fan[i]).cover(), 450 + 318 * Math.sin(a), 440 - 318 * Math.cos(a), 206, angles[i]));
    }
    return l;
  }
  static double aspect(Box b) { BufferedImage im = b.cover(); return im == null ? 0.74 : (double) im.getWidth() / im.getHeight(); }
  static ccue.ui.FrontDoor.Area area(Box b, java.awt.Shape s) { return new ccue.ui.FrontDoor.Area(s, b.url, I18n.t("ui.box.open", b.title())); }

  /** The GMT box a scenario comes from, or null (community scenarios, magazines). */
  public static Box of(Scenario s) {
    String c = s == null ? "" : s.collection;
    if (c.equals("Base Game")) return byId("base");
    if (c.equals("Expansion 1")) return byId("exp1");
    if (c.equals("Expansion 2") || c.equals("Expansion 3")) return byId("exp23");
    if (c.equals("Expansion 4")) return byId("exp4");
    if (c.startsWith("Epic battles (GMT")) return byId("exp5");
    if (c.equals("Expansion 6")) return byId("exp6");
    return null;
  }

  /** The box a battle's Discord status shows (Mark, 27 Nov 2026: "display a different box depending on what box the
   *  official scenario is - or for unofficial - the box for the main army, or epic or grand battles if it is one of those
   *  formats, or the standard box as a fallback"): a GMT scenario its own box; any other an Epic battle the Epic box
   *  (Expansion 5), else the box its armies' blocks come from (the later of the two sides': base grey and brown,
   *  Expansion 1 blue and tan, Expansions 2 &amp; 3 green and red, Expansion 4 purple, Expansion 6 orange); else the base. */
  public static Box forBattle(Scenario s, boolean epic) {
    Box own = of(s); if (own != null) return own;
    if (epic) return byId("exp5");
    Box best = byId("base"); int rank = 0;
    if (s != null) for (String c : s.colour.values()) {
      String id = colourBox(c);
      int r = java.util.Arrays.asList("base", "exp1", "exp23", "exp4", "exp6").indexOf(id);
      if (r > rank) { rank = r; best = byId(id); }
    }
    return best;
  }
  /** The boxes in the Quick setup's boxes question (core QuickSetupGame.boxes): their names, the base game first; each
   *  one's number in Profile.owned is its place in {@link #ALL}. */
  public static List<String> names() { List<String> l = new ArrayList<>(); for (Box b : ALL) l.add(b.title()); return l; }
  /** A box by its number in the boxes question. */
  public static Box byNumber(int i) { return i >= 0 && i < ALL.length ? ALL[i] : null; }
  /** A block colour's box: base grey and brown, Expansion 1 blue and tan, Expansions 2 &amp; 3 green and red,
   *  Expansion 4 purple, Expansion 6 orange (as {@link #forBattle}). */
  static String colourBox(String c) {
    return c == null ? "base" : c.equals("blue") || c.equals("tan") ? "exp1" : c.equals("green") || c.equals("red") ? "exp23" : c.equals("purple") ? "exp4" : c.equals("orange") ? "exp6" : "base";
  }
  /**
   * The boxes a battle needs, by number (GMT asks that at least one player in each game owns the boxes the battle uses;
   * Mark, 24 Dec 2026, for CCN: "boxes by blocks, not by book"): the Base Game always (its Command cards, battlefield
   * and terrain), the box of each army's block colour, and Expansion 5 for an Epic battle (its Epic board and deck).
   */
  public static java.util.SortedSet<Integer> needed(Scenario s) {
    java.util.SortedSet<Integer> out = new java.util.TreeSet<>(); out.add(0);
    if (s == null) return out;
    for (String c : s.colour.values()) out.add(java.util.Arrays.asList(ALL).indexOf(byId(colourBox(c))));
    if (s.cols >= 20) out.add(java.util.Arrays.asList(ALL).indexOf(byId("exp5")));
    return out;
  }
  /** The needed boxes not in {@code owned} (null: not answered, so none counts as owned). */
  public static java.util.SortedSet<Integer> missing(Scenario s, java.util.Set<Integer> owned) {
    java.util.SortedSet<Integer> m = needed(s); if (owned != null) m.removeAll(owned); return m;
  }
  /** The box's picture key in the shared "Vassal" Discord application: cca for the base game, cca1, cca2 (Expansions 2
   *  &amp; 3, one box), cca4, cca5, cca6 (core v0.51.0, standards "Discord status"). */
  public static String discordKey(Box b) { return b == null || b.id.equals("base") ? "cca" : "cca" + b.id.substring(3, 4); }

  /** A cover at the given height, opening the box's GMT page when clicked (core's coverLabel). */
  public static JLabel coverLabel(Box b, int h) { return ccue.ui.Boxes.coverLabel(b.core(), h, I18n.t("ui.box.open", b.title())); }

  /** Find a copy: the six boxes in core's window (one at a time: core OneWindow), each opening its GMT page, the shops under it. */
  public static void show(Component near) {
    List<ccue.ui.Boxes.Box> l = new ArrayList<>(); for (Box b : ALL) l.add(b.core());
    ccue.ui.Boxes.show(near, I18n.t("ui.box.title"), I18n.t("ui.box.head"), I18n.t("ui.module.close"),
        b -> I18n.t("ui.box.open", b.title), site -> I18n.t("ui.box.linkTip", site), l);
  }
}
