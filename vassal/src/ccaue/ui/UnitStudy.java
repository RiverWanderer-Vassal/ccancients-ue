// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;

import ccaue.engine.*;
import ccaue.engine.Types.Kind;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.*;
import java.util.List;
import javax.swing.*;
import javax.swing.border.*;

/**
 * The hover card of the tutorial's Units and Leaders sections (Mark, 22 Nov 2026: "focus on the unit and all its rules.
 * Control the popup width - per core standards. no need to note the terrain type in this mode for units or leaders ...
 * in the popup show the unit in its other iterations (e.g. Greek Light Infantry etc. In the title just include the unit
 * name"): the unit's name alone, its values, every rule it follows, a special unit's own rule, and the same unit in the
 * other armies' colours. As wide as it needs up to half the screen (core "Messages fit the screen").
 */
public final class UnitStudy {
  private UnitStudy() {}

  /** Each unit type's label in every army's block colours (as the scenarios use them; missing art is left out). */
  static final Map<Kind, String[]> VERSIONS = new EnumMap<>(Kind.class);
  static {
    VERSIONS.put(Kind.LI, new String[] { "rom_inf_lt", "car_inf_lt", "grk_inf_lt", "est_inf_lt", "bar_inf_lt", "spa_inf_lt", "rom2_inf_lt", "rom3_inf_lt" });
    VERSIONS.put(Kind.LB, new String[] { "rom_inf_lt_bow", "car_inf_lt_bow", "grk_inf_lt_bow", "est_inf_lt_bow", "bar_inf_lt_bow", "spa_inf_lt_bow", "rom2_inf_lt_bow", "rom3_inf_lt_bow" });
    VERSIONS.put(Kind.LS, new String[] { "rom_inf_lt_sling", "car_inf_lt_slings", "grk_inf_lt_sling", "est_inf_lt_sling", "bar_inf_lt_sling", "spa_inf_lt_sling", "rom2_inf_lt_sling", "rom3_inf_lt_sling" });
    VERSIONS.put(Kind.AX, new String[] { "rom_aux", "car_aux", "grk_inf_aux", "est_inf_aux", "bar_inf_aux", "spa_inf_aux", "rom2_inf_aux", "rom3_inf_aux" });
    VERSIONS.put(Kind.WR, new String[] { "rom_inf_war", "car_inf_wa", "grk_inf_war", "est_inf_war", "bar_inf_war", "spa_inf_war", "rom2_inf_war" });
    VERSIONS.put(Kind.MI, new String[] { "rom_inf_md", "car_inf_md", "grk_inf_med", "est_inf_med", "bar_inf_med", "spa_inf_med", "rom2_inf_med", "rom3_inf_med" });
    VERSIONS.put(Kind.HI, new String[] { "rom_inf_hv", "car_inf_hv", "grk_inf_hvy", "est_inf_hvy", "spa_inf_hvy", "rom2_inf_hvy", "rom3_inf_hvy" });
    VERSIONS.put(Kind.WM, new String[] { "rom_warmachine", "grk_warmachine", "rom2_warmachine", "rom3_warmachine" });
    VERSIONS.put(Kind.LWM, new String[] { "car_ltwarmachine" });
    VERSIONS.put(Kind.LC, new String[] { "rom_cav_lt", "car_cav_lt", "grk_cav_lt", "est_cav_lt", "bar_cav_lt", "spa_cav_lt", "rom2_cav_lt", "rom3_cav_lt" });
    VERSIONS.put(Kind.LBC, new String[] { "grk_cav_lt_bow", "est_cav_lt_bow", "rom3_cav_lt_bow" });
    VERSIONS.put(Kind.LTC, new String[] { "cath_char_lt", "grk_char_lt", "est_char_lt" });
    VERSIONS.put(Kind.LCH, new String[] { "bar_char" });
    VERSIONS.put(Kind.MC, new String[] { "rom_cav_md", "car_cav_md", "grk_cav_med", "est_cav_med", "bar_cav_med", "spa_cav_med", "rom2_cav_med", "rom3_cav_med" });
    VERSIONS.put(Kind.CM, new String[] { "est_cav_camel", "grk_camels" });
    VERSIONS.put(Kind.CCM, new String[] { "est_cav_camel_cat" });
    VERSIONS.put(Kind.HC, new String[] { "rom_cav_hv", "car_cav_hv", "grk_cav_hvy", "est_cav_hvy", "bar_cav_hvy", "rom2_cav_hvy", "rom3_cav_hvy" });
    VERSIONS.put(Kind.HCC, new String[] { "est_cav_hvy_cat", "rom3_cav_hvy_cat" });
    VERSIONS.put(Kind.HCH, new String[] { "rom_char", "car_char", "grk_char_hvy", "est_char_hvy" });
    VERSIONS.put(Kind.EL, new String[] { "rom_elephant", "car_elephant", "grk_elephant", "est_elephants", "rom2_elephant" });
  }
  /** Hoplites' own labels (the Hoplite rule's medium infantry). */
  static final String[] HOPLITES = { "grk_inf_hop2", "spa_inf_hop", "greek_hop_med" };

  /** The other armies' versions of this unit: {art, caption}, its own art left out. */
  static List<String[]> versions(Piece u) {
    List<String[]> out = new ArrayList<>();
    String[] arts = u.hoplite || (u.art != null && u.art.contains("hop")) ? HOPLITES : VERSIONS.getOrDefault(u.kind, new String[0]);
    for (String a : arts) {
      if (a.equals(u.art) || Art.get(a + ".png") == null) continue;
      String pre = a.substring(0, a.indexOf('_'));
      out.add(new String[] { a, I18n.has("lesson.ref.army." + pre) ? I18n.t("lesson.ref.army." + pre) : pre });
    }
    return out;
  }

  /** The unit's name alone: "Light Infantry", "Sacred Band Heavy Infantry". */
  static String name(Piece u) { String k = I18n.kind(u.kind); return u.special != null ? u.special.replace('_', ' ') + " " + k : u.hoplite ? I18n.t("ui.refpage.hoplite", k) : k; }

  /** The special rule this unit carries in its scenario, or null. */
  static String specialRule(Piece u) {
    if (u.specialIs("Legio X")) return I18n.t("lesson.ref.special.Legio_X");
    if (u.special != null && I18n.has("lesson.ref.special." + u.special.replace(' ', '_'))) return I18n.t("lesson.ref.special." + u.special.replace(' ', '_'));
    if (u.pilum) return I18n.t("lesson.ref.special.Legion");
    if (u.hoplite) return I18n.t("lesson.ref.special.Hoplite");
    if (u.bow && u.kind == Kind.AX) return I18n.t("lesson.ref.special.Bow_auxilia");
    return null;
  }

  /** The card's width: the chart's own fixed width (MiniAid.WIDTH), so its notes wrap inside it. */
  static int width() { return MiniAid.WIDTH + 6; }

  /** The card for a unit (or a lone Leader) in the tutorial's Units and Leaders sections. */
  public static JComponent card(Game g, Piece u, Piece leader) {
    int w = width();
    StringBuilder h = new StringBuilder("<html><body>");
    if (u != null) {
      h.append(MiniAid.unit(g, u, name(u)));   // its values and notes, under its own name only
      String sp = specialRule(u);
      if (sp != null) h.append("<p style='margin-top:5px'><font size=3>").append(sp).append("</font></p>");
      if (I18n.has("lesson.ref.rules." + u.kind.name())) {
        h.append("<p style='margin-top:5px'><b>").append(I18n.t("lesson.ref.rulesHead")).append("</b><br><font size=2>");
        for (String r : I18n.t("lesson.ref.rules." + u.kind.name()).split("\\s*\\|\\s*")) h.append("• ").append(r).append("<br>");
        h.append("</font></p>");
      }
    } else if (leader != null) {
      h.append("<b>").append(I18n.piece(g, leader)).append("</b><br><font size=2>").append(I18n.t("lesson.ref.leaderCardNote")).append("</font>");
    }
    h.append("</body></html>");
    JPanel p = new JPanel(new BorderLayout(10, 6)); p.setOpaque(false);
    BufferedImage art = u != null ? BoardCanvas.markedArt(u) : leader != null ? BoardCanvas.art(leader) : null;
    if (art != null) {
      int s = u != null ? 2 : 3;
      JLabel il = new JLabel(new ImageIcon(art.getScaledInstance(art.getWidth() * s / (u != null ? 1 : 2), art.getHeight() * s / (u != null ? 1 : 2), Image.SCALE_SMOOTH)));
      il.setVerticalAlignment(SwingConstants.TOP); p.add(il, BorderLayout.WEST);
    }
    JLabel t = new JLabel(h.toString()); t.setFont(new Font("SansSerif", Font.PLAIN, 13)); t.setVerticalAlignment(SwingConstants.TOP);
    Object view = t.getClientProperty(javax.swing.plaf.basic.BasicHTML.propertyKey);   // wrapped at w, as tall as that makes it
    if (view instanceof javax.swing.text.View) {
      javax.swing.text.View v = (javax.swing.text.View) view; v.setSize(w, 0);
      t.setPreferredSize(new Dimension(w, (int) Math.ceil(v.getPreferredSpan(javax.swing.text.View.Y_AXIS)) + 2));
    }
    p.add(t, BorderLayout.CENTER);
    if (u != null) {
      List<String[]> vs = versions(u);
      if (!vs.isEmpty()) {
        JPanel row = new JPanel(new BorderLayout()); row.setOpaque(false);
        JLabel head = new JLabel("<html><b>" + I18n.t("lesson.ref.versions") + "</b></html>"); head.setFont(new Font("SansSerif", Font.PLAIN, 12));
        row.add(head, BorderLayout.NORTH);
        int max = Math.max(1, (w + 170) / 100), cols = vs.size() <= max ? vs.size() : (vs.size() + 1) / 2;
        JPanel grid = new JPanel(new GridLayout(0, cols, 6, 4)); grid.setOpaque(false);
        for (String[] v : vs) {
          BufferedImage im = Art.get(v[0] + ".png"); int ih = 56, iw = Math.max(1, im.getWidth() * ih / Math.max(1, im.getHeight()));
          JLabel c = new JLabel(v[1], new ImageIcon(im.getScaledInstance(iw, ih, Image.SCALE_SMOOTH)), SwingConstants.CENTER);
          c.setFont(new Font("SansSerif", Font.PLAIN, 10));
          c.setHorizontalTextPosition(SwingConstants.CENTER); c.setVerticalTextPosition(SwingConstants.BOTTOM);
          grid.add(c);
        }
        row.add(grid, BorderLayout.CENTER);
        p.add(row, BorderLayout.SOUTH);
      }
    }
    JPanel f = new JPanel(new BorderLayout());   // as core Magnifier's card frame
    f.setBackground(new Color(0xf6f0dc));
    f.setBorder(new CompoundBorder(new LineBorder(new Color(0x8c7a52), 3), new EmptyBorder(6, 6, 6, 6)));
    f.add(p);
    return f;
  }
}
