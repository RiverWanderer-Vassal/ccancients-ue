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
final class CardLanding extends ccue.ui.CardLanding<Side, CardLanding.Play> {
  final BoardCanvas bc;
  String seenKey; int seenLog = -1, seenHist = -1;
  /** One card landed: its card, side, the sections it orders (empty: the middle), the turn it was played in. */
  static final class Play extends ccue.ui.CardLanding.Play<Side> {
    final Card card; final java.util.EnumSet<Flank> secs; final int turn;
    /** Counter-Attack: the card it copied, laid over it (null: none, or another card). */
    Card copy;
    Play(Card c, Side s, java.util.EnumSet<Flank> f, int turn, long t0) { super(CardFaces.image(c), s, true); card = c; secs = f; this.turn = turn; this.t0 = t0; }
  }

  CardLanding(BoardCanvas bc) { this.bc = bc; ccue.ui.CardLanding.time = Clock::now; }
  boolean anim() { return ViewOptions.on(Opt.ANIMATION); }

  // ---------------------------------------------------------------- the board's answers (core CardLanding, v0.122.0)
  @Override protected double boardW() { return bc.boardW(); }
  @Override protected double boardH() { return bc.boardH(); }
  @Override protected double hexR() { return BoardCanvas.R; }
  @Override protected boolean down(Side s) { return (s == Side.BOTTOM) != bc.flipped; }
  @Override protected Color sideColor(Side s) { return bc.sideColor(s); }
  @Override protected boolean animate() { return anim(); }
  @Override protected boolean hints() { return ViewOptions.on(Opt.CARD_HINT); }
  @Override protected String acknowledgeText() { return I18n.t("ui.landing.hint"); }
  @Override protected boolean film() { return bc.film; }
  @Override protected void repaint() { bc.repaint(); }
  @Override protected void repaintTable() { if (bc.panel != null) bc.panel.table.repaint(); }
  @Override protected Graphics2D anchored(Graphics2D g, double x, double y) { return stand(g, x, y); }
  @Override protected boolean hits(Rectangle2D r, Point at) { return bc.hitsUpright(r, at.x, at.y); }
  @Override protected javax.swing.JComponent board() { return bc; }
  @Override protected Point2D toScreen(double x, double y) { return bc.toScreen(x, y); }
  @Override protected double scaleAt(Point2D b) { return bc.scaleAt(b); }
  /** Where a card put away flies: the In Play area of the card table, or in Epic the played row under the battlefield. */
  @Override protected javax.swing.JComponent cornerTarget() { return epicShelf() ? bc : bc.panel == null ? null : bc.panel.table; }
  @Override protected Rectangle cornerSlot(Play p) {
    Game g = bc.g(); if (g == null) return null;
    if (epicShelf()) return shelfSlot(g, p);
    if (bc.panel == null) return null;
    Rectangle r = bc.panel.table.play; double k = bc.panel.table.k;   // the table may be drawn smaller
    return new Rectangle((int) Math.round(r.x * k), (int) Math.round(r.y * k), (int) Math.round(r.width * k), (int) Math.round(r.height * k));
  }
  @Override protected boolean cornerReady() { return !bc.film && super.cornerReady(); }
  /** Over the sections it orders, from its player's point of view, or the middle. */
  @Override protected double placeX(Play p, java.util.Set<Long> used) {
    Game g = bc.g(); if (g == null || p.secs.isEmpty()) return bc.boardW() / 2;
    double x = 0; int k = 0;
    for (Hex h : g.board.allHexes()) { java.util.EnumSet<Flank> f = g.board.flanks(h, p.side); f.retainAll(p.secs); if (!f.isEmpty()) { x += bc.centre(h).getX(); k++; } }
    return k == 0 ? bc.boardW() / 2 : x / k;
  }
  @Override public boolean onTable(Point at) {
    if (epicShelf()) return at.y >= bc.getHeight() - bc.shelfH() && at.y <= bc.getHeight();   // Epic: the played area under the battlefield
    return super.onTable(at);
  }
  /** Released: in Epic one click sends every card played down to the shelf (Mark, 19 Nov 2026, Issus game 9); a card
   *  dragged aside stays. */
  @Override public void release(Point at) {
    Play p = held; boolean click = p != null && !moved;
    super.release(at);
    if (click && epicShelf()) for (Play q : new java.util.ArrayList<>(plays)) if (q.placed == null && q.offAt == 0) sendOff(q);
  }
  /** Without animation a card sent off goes at once (the end zone then shows it). */
  @Override public void sendOff(Play p) { super.sendOff(p); if (!anim()) { plays.remove(p); rects.remove(p); } }

  /** Called as the board is painted: the cards the log has named as played since the last call. Epic issues name their
   *  Field Generals' sections; an Inspired issue is two cards over the same section, side by side (Mark, 16 Nov 2026). */
  void update(Game g) {
    if (g == null) return;
    List<Msg> lm = g.logMsgs(); int n = lm.size(), h = g.historySize();
    String key = bc.gameKey;   // the same game rebuilt keeps its key
    boolean other = !java.util.Objects.equals(key, seenKey);
    boolean jump = seenLog < 0 || other || n < seenLog || h < seenHist || h - seenHist > 3;
    if (jump) { if (n < seenLog || h < seenHist || other) { plays.clear(); rects.clear(); } seenKey = key; seenLog = n; seenHist = h; return; }
    long now = Clock.now(); int k = 0;
    for (int i = seenLog; i < n; i++) {
      Msg m = lm.get(i); Object[] a = m.args;
      // the turn has ended: every card played goes from every screen (Mark, 31 Dec 2026, core v0.204.0 sendOffAll)
      if (m.key.equals("log.turn")) { if (!plays.isEmpty()) sendOffAll(); continue; }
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
      for (int j = 0; j < copies; j++) { Play np = new Play(c, s, secs, turn, now + (k++) * 150L); np.copy = copy; if (copy != null) np.shown = CardFaces.counter(copy); plays.add(np); }
    }
    // a log being read: the cards go on the step after the last of them is down, all the turn's cards seen together first
    // (Mark, 24 Nov 2026: "in log replay, cards need to leave the board on the step after they enter it (ideally, once
    // *all* cards are played)")
    if (h > seenHist && k == 0 && g.phase() != Game.Phase.CARD && bc.c != null && bc.c.replayingLog())
      for (Play p : new java.util.ArrayList<>(plays)) if (p.offAt == 0) { sendOff(p); k = -1; }
    if (k != 0) startTimer();
    seenLog = n; seenHist = h;
  }
  /** This screen's player played it from the hand in its own window: it is not landed on his battlefield. */
  boolean ownWindow(Side s) {
    GamePanel p = bc.panel;
    return p != null && p.handWin != null && bc.c.canAct(s) && !bc.c.canAct(s.other());
  }

  void paint(Graphics2D g, Game gm) { if (gm != null) paint(g); }
  /** Graphics for one thing drawn in several calls: in the tilted view's upright drawing, all of it stands at (x, y)
   *  (core ProjectingGraphics.anchored), so a card's frame stays on the card (Mark, 27 Nov 2026). */
  private static Graphics2D stand(Graphics2D g, double x, double y) {
    if (g instanceof ccue.ui.ProjectingGraphics && ((ccue.ui.ProjectingGraphics) g).mode() == ccue.ui.ProjectingGraphics.Mode.UPRIGHT)
      return ((ccue.ui.ProjectingGraphics) g).anchored(new Point2D.Double(x, y));
    return (Graphics2D) g.create();
  }
  boolean epicShelf() { Game g = bc.g(); return g != null && g.epic != null && bc.shelfH() > 0; }
  /** Epic (Mark, 16 Nov 2026): the played row under the battlefield, below the sections the card was issued to (this
   *  canvas's pixels); an Inspired pair stands side by side there. */
  Rectangle shelfSlot(Game gm, Play p) {
    int sh = bc.shelfH(), top = bc.getHeight() - sh, ch = sh - 14, cw = ch * 400 / 585;
    double lo = Double.MAX_VALUE, hi = -Double.MAX_VALUE;
    java.util.Set<Flank> secs = p.secs.isEmpty() ? java.util.EnumSet.of(Flank.CENTER) : p.secs;
    for (Flank f : secs) { double[] r = bc.sectionRange(BoardCanvas.sectionFor(f, p.side)); lo = Math.min(lo, Math.min(r[0], r[1])); hi = Math.max(hi, Math.max(r[0], r[1])); }
    int nth = 0; for (Play q : plays) { if (q == p) break; if (q.side == p.side && q.secs.equals(p.secs) && q.turn == p.turn) nth++; }
    double sx = (lo + hi) / 2 + nth * cw * 0.55;
    return new Rectangle((int) Math.round(sx - cw / 2.0), top + 7, cw, ch);
  }
  /** Epic (Mark, Issus Game 011: "I dismiss my cards - or press done ordering - do both, for me"): once this screen's
   *  player orders with them, his own cards still over the battlefield go to the played row; the other seats dismiss
   *  them in their own time. */
  void ordersBegun(Side mine) { boolean any = false; for (Play p : new java.util.ArrayList<>(plays)) if (p.side == mine && p.placed == null && p.offAt == 0) { sendOff(p); any = true; } if (any) bc.repaint(); }
  /** Copies of this card, played by this side, still landed on this screen's battlefield (or on their way off): the
   *  end zone (the In Play area, the Epic shelf) shows them only once this player has clicked them down (Mark, 18 Nov
   *  2026: "a local view feature"). Without animation a card sent off goes at once. */
  int pending(Card c, Side s) { int n = 0; for (Play p : plays) if (p.card == c && p.side == s) n++; return n; }
}
