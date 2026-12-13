// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;

import java.awt.*;
import java.awt.image.BufferedImage;
import javax.swing.*;
import javax.swing.event.HyperlinkEvent;

/**
 * Clickable links in About's line (Mark, 12 Dec 2026: "Produced under GMT Games' Fan Creation Policy", the policy's name
 * an embedded link). Core's FrontDoor.about sets the line in a JLabel, whose links cannot be clicked; this swaps that
 * label for an HTML pane of the same look whose links open in the browser. Possibly core (cc-ue-core docs/seeding.md):
 * FrontDoor could take links in AboutSpec.line itself.
 */
public final class AboutLinks {
  private AboutLinks() {}
  /** GMT Games' Fan Creation Policy. */
  public static final String POLICY_URL = "https://www.gmtgames.com/t-licensing.aspx";
  /** The policy's name as a link, for About's line. */
  public static final String POLICY_LINK = "<a href='" + POLICY_URL + "'>Fan Creation Policy</a>";
  static final int WIDTH = 500;

  /** In the About dialog {@code d}, makes the links of the line that holds an {@code <a href} clickable. */
  public static void apply(JDialog d) {
    if (d == null) return;
    JLabel l = find(d.getContentPane());
    if (l == null) return;
    String html = l.getText();
    String body = html.replaceFirst("(?is)^<html><body[^>]*>", "").replaceFirst("(?is)</body></html>$", "");
    Color fg = l.getForeground(); Font f = l.getFont();
    JEditorPane p = new JEditorPane("text/html", "<html><body style='margin:0;text-align:center;color:" + hex(fg)
        + ";font-family:" + f.getFamily() + ";font-size:" + f.getSize() + "pt'>" + body.replace("<a href=", "<a style='color:#d9a520' href=") + "</body></html>");
    p.setEditable(false); p.setOpaque(false); p.setBorder(null); p.setFocusable(false);
    p.putClientProperty(JEditorPane.HONOR_DISPLAY_PROPERTIES, Boolean.TRUE);
    p.addHyperlinkListener(e -> {
      if (e.getEventType() == HyperlinkEvent.EventType.ACTIVATED && e.getURL() != null) VASSAL.tools.BrowserSupport.openURL(e.getURL().toString());
    });
    p.setSize(WIDTH, Short.MAX_VALUE);
    p.setPreferredSize(new Dimension(WIDTH, p.getPreferredSize().height));
    Container parent = l.getParent();
    int i = indexOf(parent, l);
    parent.remove(i); parent.add(p, i);
    Point at = d.getLocation(); Dimension was = d.getSize();
    d.pack();
    d.setLocation(at.x + (was.width - d.getWidth()) / 2, at.y);
  }
  static JLabel find(Container c) {
    for (Component k : c.getComponents()) {
      if (k instanceof JLabel && ((JLabel) k).getText() != null && ((JLabel) k).getText().contains("<a href")) return (JLabel) k;
      if (k instanceof Container) { JLabel l = find((Container) k); if (l != null) return l; }
    }
    return null;
  }
  static int indexOf(Container p, Component c) {
    for (int i = 0; i < p.getComponentCount(); i++) if (p.getComponent(i) == c) return i;
    return -1;
  }
  /** A box of About's picture as it is when lifted to the front (Mark, 13 Dec 2026: hovering a visible part brings that
   *  box to the fore, all of it shown and all of it opening its page): its cover drawn whole at (cx, cy), h high, turned
   *  by {@code deg} (+ clockwise), in the picture's own pixels. */
  public static final class Lift {
    final BufferedImage cover; final double cx, cy, w, h, deg; final Shape full;
    public Lift(BufferedImage cover, double cx, double cy, double h, double deg) {
      this.cover = cover; this.cx = cx; this.cy = cy; this.h = h; this.deg = deg;
      this.w = cover == null ? h * 0.74 : h * cover.getWidth() / cover.getHeight();
      this.full = ccue.ui.FrontDoor.rotatedBox(cx, cy, w, h, deg);
    }
  }

  /**
   * In the About dialog {@code d} (or a page, below), the box under the pointer comes to the front: its cover is drawn whole over the
   * picture, and while the pointer stays on any part of it, the whole box opens its page. {@code areas} is the list
   * given to the picture (core FrontDoor.link reads it at each move and click, front-most first), {@code lifts} the same
   * boxes in the same order, {@code pictureWidth} the picture's own width. Boxes without a cover (the Guest) are not
   * lifted. Possibly core (cc-ue-core docs/seeding.md): FrontDoor.Area could carry its lift.
   */
  public static void liftBoxes(JDialog d, java.util.List<ccue.ui.FrontDoor.Area> areas, java.util.List<Lift> lifts, int pictureWidth) {
    if (d != null) liftBoxes(d.getContentPane(), areas, lifts, pictureWidth);
  }
  /** The same in any page holding the picture, such as the Start Screen (Mark, 13 Dec 2026: "have it work in the startup
   *  screen too"). */
  public static void liftBoxes(Container page, java.util.List<ccue.ui.FrontDoor.Area> areas, java.util.List<Lift> lifts, int pictureWidth) {
    if (page == null || areas == null || lifts == null || areas.size() != lifts.size()) return;
    JLabel pic = picture(page);
    if (pic == null) return;
    java.util.List<ccue.ui.FrontDoor.Area> visible = new java.util.ArrayList<>(areas);
    Icon base = pic.getIcon();
    double scale = (double) base.getIconWidth() / pictureWidth;
    int[] up = { -1 };
    pic.setIcon(new Icon() {
      @Override public int getIconWidth() { return base.getIconWidth(); }
      @Override public int getIconHeight() { return base.getIconHeight(); }
      @Override public void paintIcon(Component c, Graphics g0, int x, int y) {
        base.paintIcon(c, g0, x, y);
        if (up[0] < 0) return;
        Lift l = lifts.get(up[0]);
        Graphics2D g = (Graphics2D) g0.create();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.translate(x, y); g.scale(scale, scale);
        g.rotate(Math.toRadians(l.deg), l.cx, l.cy);
        int bx = (int) Math.round(l.cx - l.w / 2), by = (int) Math.round(l.cy - l.h / 2), bw = (int) Math.round(l.w), bh = (int) Math.round(l.h);
        for (int s = 8; s > 0; s -= 2) { g.setColor(new Color(0, 0, 0, 22)); g.fillRoundRect(bx - s + 4, by - s + 6, bw + 2 * s, bh + 2 * s, 2 * s, 2 * s); }
        g.drawImage(l.cover, bx, by, bw, bh, null);
        g.setColor(new Color(0, 0, 0, 120)); g.drawRect(bx, by, bw - 1, bh - 1);
        g.dispose();
      }
    });
    java.util.function.Function<Point, Point.Double> at = p -> new Point.Double(
        (p.x - (pic.getWidth() - base.getIconWidth()) / 2.0) / scale, (p.y - (pic.getHeight() - base.getIconHeight()) / 2.0) / scale);
    java.awt.event.MouseAdapter m = new java.awt.event.MouseAdapter() {
      @Override public void mouseMoved(java.awt.event.MouseEvent e) { lift(at.apply(e.getPoint())); }
      @Override public void mouseExited(java.awt.event.MouseEvent e) { lift(null); }
      void lift(Point.Double p) {
        int now = -1;
        if (p != null && up[0] >= 0 && lifts.get(up[0]).full.contains(p)) now = up[0];   // stays up while the pointer is on any of it
        else if (p != null) for (int i = 0; i < visible.size(); i++) if (visible.get(i).shape.contains(p)) { now = i; break; }
        if (now >= 0 && lifts.get(now).cover == null) now = -1;
        if (now != up[0]) {
          up[0] = now;
          areas.clear();
          if (now >= 0) { ccue.ui.FrontDoor.Area v = visible.get(now); areas.add(new ccue.ui.FrontDoor.Area(lifts.get(now).full, v.url, v.tip)); }
          areas.addAll(visible);
          pic.repaint();
        }
        ccue.ui.FrontDoor.Area a = null;   // core's own hover ran before this one moved the box: set the hand and tip here
        if (p != null) for (ccue.ui.FrontDoor.Area x : areas) if (x.shape.contains(p)) { a = x; break; }
        pic.setCursor(Cursor.getPredefinedCursor(a != null ? Cursor.HAND_CURSOR : Cursor.DEFAULT_CURSOR));
        String t = a != null ? a.tip : null;
        if (!java.util.Objects.equals(t, pic.getToolTipText())) pic.setToolTipText(t);
      }
    };
    pic.addMouseListener(m); pic.addMouseMotionListener(m);
  }
  static JLabel picture(Container c) {
    for (Component k : c.getComponents()) {
      if (k instanceof JLabel && ((JLabel) k).getIcon() != null && ((JLabel) k).getIcon().getIconWidth() > 300) return (JLabel) k;
      if (k instanceof Container) { JLabel l = picture((Container) k); if (l != null) return l; }
    }
    return null;
  }

  static String hex(Color c) { return String.format("#%02x%02x%02x", c.getRed(), c.getGreen(), c.getBlue()); }
}
