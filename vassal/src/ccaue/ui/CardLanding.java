// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;

import ccue.show.Clock;
import ccue.engine.Msg;
import ccue.engine.Side;
import ccaue.engine.Board.Flank;
import ccaue.engine.Board.Hex;
import ccaue.engine.Card;
import ccaue.engine.Game;
import ccaue.ui.ViewOptions.Opt;
import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.util.List;

/**
 * A Command card played lands where it acts (cc-ue-core standards; Mark, 10 Nov 2026, from CCN UE #157 and #177): it comes
 * in from its player's edge and lands, large, over the section it orders (the middle of the battlefield for a card that
 * orders several sections or none), and waits there until its viewer acknowledges it: a click, or a drag onto the card
 * table, puts it on the played pile; a drag anywhere else moves it aside, and it stays where it is dropped. Another card
 * played sends it off. A card this screen's player plays from the hand in its own window is not landed. Only the cards
 * the log names as played are shown; nothing lands for lines already there when a game is opened, stepped through or
 * jumped (an undo, a catch-up). With Animation off it is simply shown there.
 */
final class CardLanding {
  static final int FLY_MS = 480, OFF_MS = 520;
  final BoardCanvas bc;
  final javax.swing.Timer timer;
  String seenKey; int seenLog = -1, seenHist = -1;
  /** One card landed: its card, side, the sections it orders (empty: the middle), the turn it was played in, when it set
   *  off, when it was sent off (0: not yet), where it was dragged to, and its rectangle as last painted. */
  static final class Play {
    final Card card; final Side side; final java.util.EnumSet<Flank> secs; final int turn; final long t0;
    long offAt; Point2D placed; Rectangle2D rect;
    /** Counter-Attack: the card it copied, laid over it (null: none, or another card). */
    Card copy;
    Play(Card c, Side s, java.util.EnumSet<Flank> f, int turn, long t0) { card = c; side = s; secs = f; this.turn = turn; this.t0 = t0; }
  }
  final List<Play> plays = new java.util.ArrayList<>();
  /** The card being pressed: the pointer's place and whether it has moved. */
  Play pressed; Point press; boolean moved;

  CardLanding(BoardCanvas bc) { this.bc = bc; timer = new javax.swing.Timer(25, e -> tick()); }
  void tick() {
    long now = Clock.now();
    boolean gone = plays.removeIf(p -> p.offAt > 0 && now - p.offAt > OFF_MS);
    if (gone && bc.panel != null) bc.panel.table.repaint();   // it arrives in its end zone
    boolean moving = false; for (Play p : plays) if (p.offAt > 0 || now < p.t0 + FLY_MS) moving = true;
    if (!moving) timer.stop();
    bc.repaint();
  }
  boolean anim() { return ViewOptions.on(Opt.ANIMATION); }

  /** Called as the board is painted: the cards the log has named as played since the last call. Epic issues name their
   *  Field Generals' sections; an Inspired issue is two cards over the same section, side by side (Mark, 16 Nov 2026). */
  void update(Game g) {
    if (g == null) return;
    List<Msg> lm = g.logMsgs(); int n = lm.size(), h = g.historySize();
    String key = bc.gameKey;   // the same game rebuilt keeps its key
    boolean other = !java.util.Objects.equals(key, seenKey);
    boolean jump = seenLog < 0 || other || n < seenLog || h < seenHist || h - seenHist > 3;
    if (jump) { if (n < seenLog || h < seenHist || other) plays.clear(); seenKey = key; seenLog = n; seenHist = h; return; }
    long now = Clock.now(); int k = 0;
    for (int i = seenLog; i < n; i++) {
      Msg m = lm.get(i); Object[] a = m.args;
      if (a.length < 2 || !(a[0] instanceof Side) || !(a[1] instanceof Card)) continue;
      Side s = (Side) a[0]; Card c = (Card) a[1];
      java.util.EnumSet<Flank> secs = java.util.EnumSet.noneOf(Flank.class); int copies = 1;
      switch (m.key) {
        case "log.plays": { Flank f = c.namedFlank() != null ? c.namedFlank() : c.inspiredFlank(); if (f != null) secs.add(f); break; }
        case "log.epicField": case "log.epicInspired":
          if (a.length > 2 && a[2] instanceof Msg.K) { String code = ((Msg.K) a[2]).key.replace("epic.secs.", ""); for (char ch : code.toCharArray()) if ("LCR".indexOf(ch) >= 0) secs.add(Flank.values()["LCR".indexOf(ch)]); }
          if (m.key.equals("log.epicInspired")) copies = 2;
          break;
        case "log.epicArmy": break;
        default: continue;
      }
      // a new turn's card sends the last turn's cards off: no Counter-Attack can copy them any more (core standard "Last
      // turn's cards and Counter-Attack"); a card played from this player's own hand window too, though it is not landed
      int turn = g.turn();
      for (Play p : new java.util.ArrayList<>(plays)) if (p.turn != turn && p.offAt == 0) sendOff(p);
      if (ownWindow(s)) continue;
      Card copy = null;
      if (c == Card.COUNTER_ATTACK) for (int j = i + 1; j < n && j <= i + 3; j++) if (lm.get(j).key.equals("log.counterBecomes") && lm.get(j).args.length > 0 && lm.get(j).args[0] instanceof Card) { copy = (Card) lm.get(j).args[0]; break; }
      for (int j = 0; j < copies; j++) { Play np = new Play(c, s, secs, turn, now + (k++) * 150L); np.copy = copy; plays.add(np); }
    }
    // a log being read: the cards go on the step after the last of them is down, all the turn's cards seen together first
    // (Mark, 24 Nov 2026: "in log replay, cards need to leave the board on the step after they enter it (ideally, once
    // *all* cards are played)")
    if (h > seenHist && k == 0 && g.phase() != Game.Phase.CARD && bc.c != null && bc.c.replayingLog())
      for (Play p : new java.util.ArrayList<>(plays)) if (p.offAt == 0) { sendOff(p); k = -1; }
    if (k != 0 && anim()) timer.start();
    seenLog = n; seenHist = h;
  }
  /** This screen's player played it from the hand in its own window: it is not landed on his battlefield. */
  boolean ownWindow(Side s) {
    GamePanel p = bc.panel;
    return p != null && p.handWin != null && bc.c.canAct(s) && !bc.c.canAct(s.other());
  }

  /** Where a card lands (board units): over the sections it orders, from its player's point of view, or the middle. */
  Point2D landing(Game g, Play p) {
    if (p.secs.isEmpty()) return new Point2D.Double(bc.boardW() / 2, bc.boardH() / 2);
    double x = 0, y = 0; int k = 0;
    for (Hex h : g.board.allHexes()) { java.util.EnumSet<Flank> f = g.board.flanks(h, p.side); f.retainAll(p.secs); if (!f.isEmpty()) { Point2D c = bc.centre(h); x += c.getX(); y += c.getY(); k++; } }
    return k == 0 ? new Point2D.Double(bc.boardW() / 2, bc.boardH() / 2) : new Point2D.Double(x / k, y / k);
  }
  /** Its player's edge (where it comes from) in board units, as this screen shows the battlefield. */
  Point2D edge(Side side) {
    boolean bottom = (side == Side.BOTTOM) != bc.flipped;
    return new Point2D.Double(bc.boardW() / 2, bottom ? bc.boardH() + 200 : -200);
  }

  void paint(Graphics2D g, Game gm) {
    if (gm == null) return;
    long now = Clock.now();
    double w = BoardCanvas.R * 4;
    // cards over the same place stand side by side
    java.util.Map<String, List<Play>> groups = new java.util.LinkedHashMap<>();
    for (Play p : plays) { p.rect = null; if (p.placed == null) groups.computeIfAbsent(p.side + "" + p.secs, x -> new java.util.ArrayList<>()).add(p); }
    for (Play p : plays) {
      BufferedImage im = p.copy != null ? CardFaces.counter(p.copy) : CardFaces.image(p.card); if (im == null) continue;
      BufferedImage one = CardFaces.image(p.card);   // the card's own width sets the scale, so the copy laid over it adds to it
      double iw = p.copy != null && one != null ? w * im.getWidth() / one.getWidth() : w, hgt = iw * im.getHeight() / im.getWidth();
      Point2D at;
      if (p.placed != null) at = p.placed;
      else {
        List<Play> grp = groups.get(p.side + "" + p.secs); int i = grp.indexOf(p), n = grp.size();
        Point2D c = landing(gm, p); at = new Point2D.Double(c.getX() + (i - (n - 1) / 2.0) * (w + 14), c.getY());
      }
      Point2D from = edge(p.side), off = new Point2D.Double(bc.boardW() + w, at.getY()); double offScale = 0.4;
      double[] epicOff = epicPlayed(gm, p, w);
      if (epicOff != null) { off = new Point2D.Double(epicOff[0], epicOff[1]); offScale = epicOff[2]; }
      double k = !anim() ? 1 : Math.max(0, Math.min(1, (now - p.t0) / (double) FLY_MS)), x, y, sc = 1;
      k = 1 - Math.pow(1 - k, 3);
      x = from.getX() + (at.getX() - from.getX()) * k; y = from.getY() + (at.getY() - from.getY()) * k;
      if (p.offAt > 0) {   // leaving for the card table at the right
        double o = Math.min(1, (now - p.offAt) / (double) OFF_MS); o = o * o;
        x = at.getX() + (off.getX() - at.getX()) * o; y = at.getY() + (off.getY() - at.getY()) * o; sc = 1 - (1 - offScale) * o;
      }
      double cw = iw * sc, ch = hgt * sc;
      Rectangle2D r = new Rectangle2D.Double(x - cw / 2, y - ch / 2, cw, ch);
      Graphics2D cg = stand(g, r.getCenterX(), r.getCenterY());   // tilted: the card, its strip and frame stand as one
      if (p.copy != null) {   // Counter Attack with the card it copied: shadow and colour follow the two cards, the gaps stay clear (Mark, 20 Nov 2026)
        cg.drawImage(shadow(im), (int) (r.getX() + 6), (int) (r.getY() + 8), (int) cw, (int) ch, null);
        cg.drawImage(marked(im, bc.sideColor(p.side), 6 * im.getHeight() / hgt), (int) r.getX(), (int) r.getY(), (int) cw, (int) ch, null);
      } else {
        cg.setColor(new Color(0, 0, 0, 90)); cg.fill(new RoundRectangle2D.Double(r.getX() + 6, r.getY() + 8, cw, ch, 14, 14));
        cg.drawImage(im, (int) r.getX(), (int) r.getY(), (int) cw, (int) ch, null);
        cg.setColor(bc.sideColor(p.side)); cg.fill(new Rectangle2D.Double(r.getX(), r.getMaxY() - 6, cw, 6));   // whose card
        cg.setColor(new Color(0, 0, 0, 140)); cg.setStroke(new BasicStroke(1.5f)); cg.draw(r);
      }
      cg.dispose();
      if (p.offAt == 0 && k >= 1) p.rect = r;
    }
    // how to put them away: once, under the last card landed (a Display option: Mark, 20 Nov 2026)
    Play last = null; for (Play p : plays) if (p.rect != null) last = p;
    if (last != null && ViewOptions.on(Opt.CARD_HINT)) {
      String t = I18n.t("ui.landing.hint");
      float u = (float) (1 / Math.max(bc.scale, 0.2));   // screen pixels, whatever the zoom
      g.setFont(new Font("SansSerif", Font.BOLD, Math.round(12 * u))); FontMetrics fm = g.getFontMetrics();
      double cx = last.rect.getCenterX(), tw = fm.stringWidth(t) + 16 * u, th = 21 * u, ty = last.rect.getMaxY() + 5 * u;
      Graphics2D hg = stand(g, cx, last.rect.getCenterY()); hg.setFont(g.getFont());   // tilted: stands with its card
      hg.setColor(new Color(0, 0, 0, 160)); hg.fill(new RoundRectangle2D.Double(cx - tw / 2, ty, tw, th, th / 2, th / 2));
      hg.setColor(Color.WHITE); hg.drawString(t, (float) (cx - tw / 2 + 8 * u), (float) (ty + th / 2 + (fm.getAscent() - fm.getDescent()) / 2.0));
      hg.dispose();
    }
  }
  /** Graphics for one thing drawn in several calls: in the tilted view's upright drawing, all of it stands at (x, y)
   *  (core ProjectingGraphics.anchored), so a card's strip and frame stay on the card (Mark, 27 Nov 2026: a grey line
   *  across the played cards). */
  private static Graphics2D stand(Graphics2D g, double x, double y) {
    if (g instanceof ccue.ui.ProjectingGraphics && ((ccue.ui.ProjectingGraphics) g).mode() == ccue.ui.ProjectingGraphics.Mode.UPRIGHT)
      return ((ccue.ui.ProjectingGraphics) g).anchored(new Point2D.Double(x, y));
    return (Graphics2D) g.create();
  }

  private static final java.util.Map<BufferedImage, BufferedImage> shadows = new java.util.WeakHashMap<>();
  private static final java.util.Map<String, BufferedImage> marks = new java.util.HashMap<>();
  /** The image's own outline in soft black (a shadow that follows its shape). */
  static synchronized BufferedImage shadow(BufferedImage im) {
    return shadows.computeIfAbsent(im, x -> {
      BufferedImage o = new BufferedImage(x.getWidth(), x.getHeight(), BufferedImage.TYPE_INT_ARGB);
      for (int yy = 0; yy < x.getHeight(); yy++) for (int xx = 0; xx < x.getWidth(); xx++) { int a = x.getRGB(xx, yy) >>> 24; o.setRGB(xx, yy, (a * 90 / 255) << 24); }
      return o;
    });
  }
  /** The image with its side's colour along its bottom edge, only where a card is (image pixels, strip h high). */
  static synchronized BufferedImage marked(BufferedImage im, Color c, double h) {
    String k = System.identityHashCode(im) + "|" + c.getRGB() + "|" + Math.round(h);
    if (marks.size() > 24) marks.clear();
    return marks.computeIfAbsent(k, z -> {
      BufferedImage o = new BufferedImage(im.getWidth(), im.getHeight(), BufferedImage.TYPE_INT_ARGB);
      Graphics2D gr = o.createGraphics(); gr.drawImage(im, 0, 0, null);
      int top = im.getHeight() - (int) Math.max(1, Math.round(h));
      gr.setComposite(AlphaComposite.SrcAtop); gr.setColor(c);
      for (int xx = 0; xx < im.getWidth(); xx++) {   // the bottom of each column that is card
        int yy = im.getHeight() - 1; while (yy > 0 && (im.getRGB(xx, yy) >>> 24) < 128) yy--;
        if (yy > 0) gr.fillRect(xx, yy - (im.getHeight() - top) + 1, 1, im.getHeight() - top);
      }
      gr.dispose(); return o;
    });
  }

  /** Epic (Mark, 16 Nov 2026): the played area is the row under the battlefield, below the sections the card was issued
   *  to; a card put away flies there and shrinks to its size. { x, y (board units), final scale }, or null. */
  double[] epicPlayed(Game gm, Play p, double w) {
    int sh = bc.shelfH();
    if (gm.epic == null || sh == 0) return null;
    int top = bc.getHeight() - sh, ch = sh - 14, cw = ch * 400 / 585;
    double lo = Double.MAX_VALUE, hi = -Double.MAX_VALUE;
    java.util.Set<Flank> secs = p.secs.isEmpty() ? java.util.EnumSet.of(Flank.CENTER) : p.secs;
    for (Flank f : secs) { double[] r = bc.sectionRange(BoardCanvas.sectionFor(f, p.side)); lo = Math.min(lo, Math.min(r[0], r[1])); hi = Math.max(hi, Math.max(r[0], r[1])); }
    int nth = 0; for (Play q : plays) { if (q == p) break; if (q.side == p.side && q.secs.equals(p.secs) && q.turn == p.turn) nth++; }   // an Inspired pair stands side by side there
    double sx = (lo + hi) / 2 + nth * cw * 0.55, sy = top + 7 + ch / 2.0;   // screen
    Point2D b = bc.toBoard(sx, sy);
    return new double[] { b.getX(), b.getY(), cw / (w * bc.scaleAt(b)) };
  }

  // ---------------------------------------------------------------- the pointer
  /** A press at this point of the battlefield (its own coordinates) picks up the landed card under it, as drawn (the one
   *  on top; standing up where it lies when the battlefield is tilted). */
  boolean press(Point at, Point screen) {
    for (int i = plays.size() - 1; i >= 0; i--) { Play p = plays.get(i); if (p.rect != null && bc.hitsUpright(p.rect, at.x, at.y)) { pressed = p; press = screen; moved = false; return true; } }
    return false;
  }
  void drag(Point screen) {
    if (pressed == null) return;
    if (!moved && press.distance(screen) < 5) return;
    moved = true;
    Point2D at = pressed.placed != null ? pressed.placed : new Point2D.Double(pressed.rect.getCenterX(), pressed.rect.getCenterY());
    double k = bc.scaleAt(at);   // screen pixels per board unit where the card stands
    pressed.placed = new Point2D.Double(at.getX() + (screen.x - press.x) / k, at.getY() + (screen.y - press.y) / k);
    press = screen; bc.repaint();
  }
  /** Released: a click, or a drop on the card table, puts it on the played pile; elsewhere it stays where it is. */
  void release(Point onScreen) {
    if (pressed == null) return;
    Play p = pressed; pressed = null;
    if (!moved && bc.shelfH() > 0) { for (Play q : new java.util.ArrayList<>(plays)) if (q.placed == null || q == p) sendOff(q); }   // Epic: one click sends every card played down to the shelf (Mark, 19 Nov 2026, Issus game 9); a card dragged aside stays
    else if (!moved || overTable(onScreen)) sendOff(p);
    bc.repaint();
  }
  boolean overTable(Point onScreen) {
    if (bc.shelfH() > 0 && bc.isShowing()) {   // Epic: the played area under the battlefield
      Point q = new Point(onScreen); javax.swing.SwingUtilities.convertPointFromScreen(q, bc);
      if (q.y >= bc.getHeight() - bc.shelfH() && q.y <= bc.getHeight()) return true;
    }
    GamePanel p = bc.panel; if (p == null || !p.table.isShowing()) return false;
    Point q = new Point(onScreen); javax.swing.SwingUtilities.convertPointFromScreen(q, p.table);
    return p.table.contains(q);
  }
  void sendOff(Play p) {
    if (p.offAt > 0) return;
    if (!anim()) { plays.remove(p); return; }
    p.offAt = Clock.now(); timer.start();
  }
  /** Epic (Mark, Issus Game 011: "I dismiss my cards - or press done ordering - do both, for me"): once this screen's
   *  player orders with them, his own cards still over the battlefield go to the played row; the other seats dismiss
   *  them in their own time. */
  void ordersBegun(Side mine) { boolean any = false; for (Play p : new java.util.ArrayList<>(plays)) if (p.side == mine && p.placed == null && p.offAt == 0) { sendOff(p); any = true; } if (any) bc.repaint(); }
  boolean pressed() { return pressed != null; }
  /** Copies of this card, played by this side, still landed on this screen's battlefield (or on their way off): the
   *  end zone (the In Play area, the Epic shelf) shows them only once this player has clicked them down (Mark, 18 Nov
   *  2026: "a local view feature"). Without animation a card sent off goes at once. */
  int pending(Card c, Side s) { int n = 0; for (Play p : plays) if (p.card == c && p.side == s) n++; return n; }
  boolean moved() { return moved; }
}
