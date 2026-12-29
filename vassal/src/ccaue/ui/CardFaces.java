// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;

import ccaue.engine.Card;
import java.awt.image.BufferedImage;

/** Command card faces: the GMT card scans of the v4 module (400 × 585), by file name. */
public final class CardFaces {
  private CardFaces() {}

  /** The scan's file name for a card. */
  public static String file(Card c) {
    switch (c) {
      case ORDER_2_LEFT: return "Order 2 Left.gif"; case ORDER_2_CENTER: return "Order 2 Center.gif"; case ORDER_2_RIGHT: return "Order 2 Right.gif";
      case ORDER_3_LEFT: return "Order 3 Left.gif"; case ORDER_3_CENTER: return "Order 3 Center.gif"; case ORDER_3_RIGHT: return "Order 3 Right.gif";
      case ORDER_4_LEFT: return "Order 4 Left.gif"; case ORDER_4_CENTER: return "Order 4 Center.gif"; case ORDER_4_RIGHT: return "Order 4 Right.gif";
      case ORDER_MOUNTED: return "Order Mounted.gif";
      default: return c.title + ".gif";   // "Coordinated Attack.gif", "Order Light Troops.gif", "I Am Spartacus.gif" …
    }
  }
  /** Epic Ancients II battles show the Epic deck's own cards (epic_card_*.gif). */
  public static boolean epic;
  public static String epicFile(Card c) {
    String n = c.name();
    if (n.matches("ORDER_[1-4]_(LEFT|CENTER|RIGHT)")) return "epic_card_" + n.toLowerCase(java.util.Locale.ROOT) + ".gif";
    if (c == Card.ORDER_MOUNTED) return "epic_card_order_mounted.gif";
    return "epic_card_" + c.title.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9]+", "_") + ".gif";
  }
  public static BufferedImage image(Card c) {
    if (c == null) return null;
    if (c.isHidden()) return back();   // hidden hands: a card this computer may not see
    if (epic) { BufferedImage e = Art.get(epicFile(c)); if (e != null) return e; }
    return Art.get(file(c));
  }
  public static BufferedImage back() { if (epic) { BufferedImage e = Art.get("epic_card_epic_backside.gif"); if (e != null) return e; } return Art.get("Card Back.gif"); }

  // ---------------------------------------------------------------- Counter-Attack shows the card it copies (core standard)
  private static final java.util.Map<String, BufferedImage> LAYERED = new java.util.HashMap<>();
  /** Counter-Attack with the card it copies laid over it (core ccue.ui.CardStack), the copied card in greyscale (Mark, 22 Nov
   *  2026: "let's show that counterattacked card in greyscale ... whenever we use that hint - except for the choosing of
   *  counterattack itself"), or plain Counter-Attack when copy is null. */
  public static BufferedImage counter(Card copy) { return counter(copy, true); }
  /** The same in colour: only while the player chooses Counter-Attack (its hover in the hand, the choice of card to copy). */
  public static BufferedImage counterChoosing(Card copy) { return counter(copy, false); }
  static synchronized BufferedImage counter(Card copy, boolean grey) {
    BufferedImage ca = image(Card.COUNTER_ATTACK);
    if (ca == null || copy == null || copy == Card.COUNTER_ATTACK) return ca;
    String k = epic + "|" + copy.name() + "|" + I18n.language() + "|" + grey;
    BufferedImage im = LAYERED.get(k); if (im != null) return im;
    BufferedImage f = image(copy); if (f == null) return ca;
    if (grey) f = grey(f);
    im = ccue.ui.CardStack.layered(ca, java.util.Collections.singletonList(f), null, null, 0.37f);   // its title sits under the picture
    LAYERED.put(k, im); return im;
  }
  /** Counter-Attack's top, down to its name, with the card it copied (its top, greyscale) laid over it: the film's card. */
  public static synchronized BufferedImage counterTitle(Card copy) {
    BufferedImage ca = title(Card.COUNTER_ATTACK);
    if (ca == null || copy == null || copy == Card.COUNTER_ATTACK) return ca;
    String k = "T|" + epic + "|" + copy.name();
    BufferedImage im = LAYERED.get(k); if (im != null) return im;
    BufferedImage f = title(copy); if (f == null) return ca;
    im = ccue.ui.CardStack.layered(ca, java.util.Collections.singletonList(grey(f)), null, null, 0.92f);
    LAYERED.put(k, im); return im;
  }
  /** A card face in greyscale, its transparency kept. */
  public static BufferedImage grey(BufferedImage src) {
    BufferedImage out = new BufferedImage(src.getWidth(), src.getHeight(), BufferedImage.TYPE_INT_ARGB);
    for (int y = 0; y < src.getHeight(); y++) for (int x = 0; x < src.getWidth(); x++) {
      int p = src.getRGB(x, y), a = p >>> 24, r = (p >> 16) & 255, gg = (p >> 8) & 255, b = p & 255;
      int l = (r * 299 + gg * 587 + b * 114) / 1000;
      out.setRGB(x, y, (a << 24) | (l << 16) | (l << 8) | l);
    }
    return out;
  }
  /** Counter-Attack in its holder's hand, hovered: the card it would play now laid over it, or "No card to copy" across it. */
  public static BufferedImage counterHover(ccaue.engine.Game g, ccue.engine.Side s) {
    if (g != null && !g.counterAttackLive(s)) return image(Card.COUNTER_ATTACK);   // void between s's card play and the other side's next: nothing out of date (Mark, 3 Dec 2026)
    if (g != null && g.epic != null) {   // Epic: every card of the opponent's last turn it may copy, laid over it (Mark, 21 Nov 2026)
      java.util.List<Integer> ch = g.epic.counterChoices(g, s);
      if (ch.size() == 1) return counterChoosing(g.epic.counterCopy(s, ch.get(0)));
      if (ch.size() > 1) {
        BufferedImage ca = image(Card.COUNTER_ATTACK); if (ca == null) return null;
        java.util.List<BufferedImage> fs = new java.util.ArrayList<>();
        for (int i : ch) { BufferedImage f = image(g.epic.counterCopy(s, i)); if (f != null) fs.add(f); }
        if (fs.isEmpty()) return ca;
        // side by side, each readable: Counter Attack, then every card it may copy, a little lower and overlapping its edge
        int W = ca.getWidth(), H = ca.getHeight(), step = W * 9 / 10, drop = H / 8;
        BufferedImage out = new BufferedImage(W + fs.size() * step + 4, H + drop + 4, BufferedImage.TYPE_INT_ARGB);
        java.awt.Graphics2D gr = out.createGraphics();
        gr.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        gr.drawImage(ca, 0, 0, null);
        for (int k = 0; k < fs.size(); k++) {
          int x = (k + 1) * step, y = drop;
          gr.setColor(new java.awt.Color(0, 0, 0, 70)); gr.fillRoundRect(x + 3, y + 3, W, H, 18, 18);
          gr.drawImage(fs.get(k), x, y, W, H, null);
        }
        gr.dispose(); return out;
      }
    }
    Card copy = g == null || g.epic != null ? null : g.counterAttackPreview(s);
    if (copy != null) return counterChoosing(copy);
    BufferedImage ca = image(Card.COUNTER_ATTACK); if (ca == null) return null;
    int W = ca.getWidth(), H = ca.getHeight();
    BufferedImage out = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB);
    java.awt.Graphics2D gr = out.createGraphics();
    gr.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
    gr.drawImage(ca, 0, 0, null);
    String t = I18n.t("ui.cardplay.counterNone");
    java.awt.Font f = new java.awt.Font("Serif", java.awt.Font.BOLD | java.awt.Font.ITALIC, Math.max(10, H / 12));
    java.awt.FontMetrics fm = gr.getFontMetrics(f);
    while (fm.stringWidth(t) > W * 0.86 && f.getSize() > 8) { f = f.deriveFont(f.getSize2D() - 1f); fm = gr.getFontMetrics(f); }
    float x = (W - fm.stringWidth(t)) / 2f, y = H * 0.55f;
    gr.setColor(new java.awt.Color(255, 255, 255, 170)); gr.fillRoundRect(Math.round(x) - 8, Math.round(y - fm.getAscent()) - 3, fm.stringWidth(t) + 16, fm.getHeight() + 4, 10, 10);
    ccue.ui.CardStack.outline(gr, t, f, x, y, Math.max(1.5f, f.getSize2D() / 9f));
    gr.dispose(); return out;
  }
  /** Where each card picture's name ends (pixels down its 585), measured from the art (tools: text lines found, then checked
   *  by eye): the film shows the card down to there (Mark, 22 Nov 2026: "the top part of the card ... down to the end of
   *  the card name"). */
  static final java.util.Map<String, Integer> TITLE_END = new java.util.HashMap<>();
  static {
    TITLE_END.put("Clash of Shields.gif", 235);
    TITLE_END.put("Coordinated Attack.gif", 236);
    TITLE_END.put("Counter Attack.gif", 209);
    TITLE_END.put("Darken the Sky.gif", 238);
    TITLE_END.put("Double Time.gif", 99);
    TITLE_END.put("First Strike.gif", 236);
    TITLE_END.put("I Am Spartacus.gif", 245);
    TITLE_END.put("Inspired Center Leadership.gif", 225);
    TITLE_END.put("Inspired Left Leadership.gif", 245);
    TITLE_END.put("Inspired Right Leadership.gif", 244);
    TITLE_END.put("Leadership Any Section.gif", 236);
    TITLE_END.put("Line Command.gif", 92);
    TITLE_END.put("Mounted Charge.gif", 229);
    TITLE_END.put("Move-Fire-Move.gif", 101);
    TITLE_END.put("Order 2 Center.gif", 276);
    TITLE_END.put("Order 2 Left.gif", 277);
    TITLE_END.put("Order 2 Right.gif", 285);
    TITLE_END.put("Order 3 Center.gif", 276);
    TITLE_END.put("Order 3 Left.gif", 276);
    TITLE_END.put("Order 3 Right.gif", 287);
    TITLE_END.put("Order 4 Center.gif", 277);
    TITLE_END.put("Order 4 Left.gif", 276);
    TITLE_END.put("Order 4 Right.gif", 285);
    TITLE_END.put("Order Heavy Troops.gif", 229);
    TITLE_END.put("Order Light Troops.gif", 186);
    TITLE_END.put("Order Medium Troops.gif", 232);
    TITLE_END.put("Order Mounted.gif", 213);
    TITLE_END.put("Out Flanked.gif", 237);
    TITLE_END.put("Rally.gif", 171);
    TITLE_END.put("epic_card_clash_of_shields.gif", 207);
    TITLE_END.put("epic_card_coordinated_advance.gif", 248);
    TITLE_END.put("epic_card_coordinated_attack.gif", 249);
    TITLE_END.put("epic_card_counter_attack.gif", 217);
    TITLE_END.put("epic_card_darken_the_sky.gif", 246);
    TITLE_END.put("epic_card_double_time.gif", 117);
    TITLE_END.put("epic_card_first_strike.gif", 200);
    TITLE_END.put("epic_card_i_am_spartacus.gif", 246);
    TITLE_END.put("epic_card_inspired_center_leadership.gif", 236);
    TITLE_END.put("epic_card_inspired_left_leadership.gif", 234);
    TITLE_END.put("epic_card_inspired_right_leadership.gif", 235);
    TITLE_END.put("epic_card_leadership_any_section.gif", 227);
    TITLE_END.put("epic_card_line_command.gif", 128);
    TITLE_END.put("epic_card_mounted_charge.gif", 222);
    TITLE_END.put("epic_card_move_fire_move.gif", 122);
    TITLE_END.put("epic_card_order_1_center.gif", 147);
    TITLE_END.put("epic_card_order_1_left.gif", 152);
    TITLE_END.put("epic_card_order_1_right.gif", 155);
    TITLE_END.put("epic_card_order_2_center.gif", 285);
    TITLE_END.put("epic_card_order_2_left.gif", 283);
    TITLE_END.put("epic_card_order_2_right.gif", 293);
    TITLE_END.put("epic_card_order_3_center.gif", 284);
    TITLE_END.put("epic_card_order_3_left.gif", 286);
    TITLE_END.put("epic_card_order_3_right.gif", 293);
    TITLE_END.put("epic_card_order_4_center.gif", 287);
    TITLE_END.put("epic_card_order_4_left.gif", 285);
    TITLE_END.put("epic_card_order_4_right.gif", 292);
    TITLE_END.put("epic_card_order_heavy_troops.gif", 247);
    TITLE_END.put("epic_card_order_light_troops.gif", 235);
    TITLE_END.put("epic_card_order_medium_troops.gif", 236);
    TITLE_END.put("epic_card_order_mounted.gif", 214);
    TITLE_END.put("epic_card_out_flanked.gif", 248);
    TITLE_END.put("epic_card_part_ranks_and_pass_through.gif", 159);
    TITLE_END.put("epic_card_rally.gif", 167);
    TITLE_END.put("epic_card_retire_and_reform.gif", 110);
  }
  /** A card's picture cut below its name: the top of the card, its kind (Field, Army...) and its name. */
  /** Made once a card (and edition): the film caches its scaled and greyed copies by the image, so a new one each frame
   *  filled the memory and stopped a long video (Mark, 22 Nov 2026, 0.1.143: "InvocationTargetException", an
   *  OutOfMemoryError). */
  public static synchronized BufferedImage title(Card c) {
    String key = "T0|" + epic + "|" + c.name();
    BufferedImage done = LAYERED.get(key); if (done != null) return done;
    BufferedImage im = image(c); if (im == null) return null;
    String f = epic && Art.get(epicFile(c)) != null ? epicFile(c) : file(c);
    Integer y = TITLE_END.get(f); int h = y == null ? im.getHeight() / 2 : Math.min(im.getHeight(), y * im.getHeight() / 585);
    BufferedImage t = im.getSubimage(0, 0, im.getWidth(), h);
    LAYERED.put(key, t); return t;
  }
}
