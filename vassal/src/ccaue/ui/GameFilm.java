// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;

import ccue.show.Clock;
import ccaue.engine.*;
import ccue.results.GameLog;

import java.awt.*;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.List;
import javax.swing.JComponent;
import javax.swing.SwingUtilities;
import ccue.film.Frames;

/**
 * A finished game as a film (Mark, 11 Nov 2026: "output the game as a video"). Reads a CCA UE log or save, replays it
 * one action at a time through the engine, and films the game screen as each one plays out (Mark, 22 Nov 2026): its
 * moves, battle close-up, volleys, dice and lost blocks at their true speed, 25 frames a second on a film clock of its
 * own ({@link Clock}), then its result held a moment to be read; the waits between actions are cut. The game's sounds go
 * onto the video's own sound track at the moments they are made (never out of this computer's speakers), and the battle
 * log is a subtitle track. Needs ffmpeg.
 *   java -Djava.awt.headless=true -Dccaue.art=art -cp build/mod:<VASSAL lib>/* ccaue.ui.GameFilm <log.vlog|.vsav> <out dir>
 *   (default 2560x1440, -Dw=1920 -Dh=1080 for HD; -Dsegments=a-b,c-d for part of a game; -Dfast=1 halves the holds)
 * Possibly core (cc-ue-core docs/seeding.md): the frame list, holds, subtitles and ffmpeg step know no CCA rules; only
 * {@link #frame} (the screen) and {@link #hold} (what a step is) are the game's, and the film clock is the board's.
 */
public final class GameFilm {
  final int w, h; final double speed;
  final Standalone s; final GamePanel p;

  GameFilm(Game g, int w, int h, double speed) {
    this.w = w; this.h = h; this.speed = speed;
    s = new Standalone(g); p = s.panel = new GamePanel(new Watcher(g)); p.board.film = !SCREEN; p.board.balloonsLater = !SCREEN;
    p.setSize(w, h); Standalone.layout(p);
    BoardCanvas.filmRoller = sd -> { if (filmPlayers == null) filmPlayers = players(g); String n = filmPlayers.get(sd); return n == null || n.isEmpty() ? p.c.playerName(sd) : n; };   // the combat panel's "<player> rolls"
    if (!SCREEN) {   // the close-up pictures larger on the film than on a player's screen (Mark, 23 Nov 2026: "The vignettes
      ccue.ui.CloseUpCamera c = p.board.camera;   // are too small")
      c.spanSize = 0.62; c.pairSize = 0.5; c.duelSize = 0.62; c.vignetteSize = 0.6;
    }
  }

  /** The film's host: it only watches. It never acts (a real player's screen may start a game or move on by itself),
   *  holds no seat, and keeps the battlefield the right way up (the bottom side at the bottom). */
  static final class Watcher implements Controller {
    final Game g; Watcher(Game g) { this.g = g; }
    @Override public Game game() { return g; }
    @Override public boolean canAct(ccue.engine.Side s) { return false; }
    @Override public ccue.engine.Side viewSide() { return ccue.engine.Side.BOTTOM; }
    @Override public void act(Action a) { }
    @Override public void requestUndo() { }
    @Override public void requestOverride(Action a) { }
    @Override public boolean tourWanted() { return false; }
    @Override public boolean isHotSeat() { return false; }
    @Override public boolean isObserver() { return true; }
    @Override public String seats(ccue.engine.Side s) { return ""; }
  }

  /** -Dscreen=1: the whole game screen as a player sees it, instead of the film layout. */
  static final boolean SCREEN = "1".equals(System.getProperty("screen"));
  static final int BAR = 56, CAPTION = 290, CARDS = 300;
  /** The strip below the battlefield: the battlefield as tall as the width allows, with only a few pixels above and below
   *  it, and the rest to the strip (Mark, 23 Nov 2026: "only a minimal gap between the top and bottom areas and the board";
   *  the text one line taller), never less than CAPTION. */
  int cap = CAPTION;
  /** The end of the film: the strip below the battlefield empty (no log, no cards) for the credits to roll up. */
  boolean endStrip;
  /** The cards' height on the film: a little larger than before (230), with the text beside them about six letters wider. */
  static final int CARD_H = 266;
  /** A standard (not Epic) battlefield in a 16:9 film: the armies' bars down the left, the top army's at the top and the
   *  bottom army's at the bottom, the card in play on the right beside the army whose turn it is, and the battlefield as
   *  tall as the frame less the commentary strip (Mark, 29 Nov 2026: "just for the video of NORMAL size boards - the HUD
   *  could split down the left; top and bottom by army? the battle map can then increase in size. card in play could be
   *  displayed on the right, on the side of the side that played it (the "on turn" side)"). */
  boolean side;
  /** Where the battlefield starts down the frame (below the bars, or near the top with the bars at the side). */
  int top = BAR;
  /** Where the board canvas is drawn (y) and how tall: in the side layout its baseline bands lie just outside the frame's
   *  battlefield area, clipped (Mark, 29 Nov 2026: "you can remove the name row from each edge of the battlefield and that
   *  can get a little bigger"); otherwise the battlefield area itself. */
  int boardY = BAR, boardHpx;
  /** The bars' places at the side: {x, y, scale} for the top army's bar and the bottom army's. */
  final double[][] sideBars = new double[2][];
  static final int SIDE_STRIP = 180;
  /** The side layout's columns stay put while the battlefield zooms in on a fight (Mark, 29 Nov 2026: "if in use, use the
   *  card area not the left area (to avoid changing its size incessantly). It's ok to overlay the card area and then let it
   *  show again"): the battlefield's left and right edges when not zoomed, and how far the zoomed battlefield is moved
   *  right, so the fight is centred in the frame right of the left column and the card in play is hidden until it ends. */
  double homeOx, homeRight; int shift;
  /** How far the battlefield is zoomed in on a fight now: 0 not at all, 1 fully. */
  double zoomedIn() {
    BoardCanvas b = p.board;
    if (!b.camera.active() || b.camera.mode != ccue.ui.CloseUpCamera.Mode.ZOOM) return 0;
    double z0 = b.cuSaved != null ? b.cuSaved[0] : 1, z1 = b.cuZ;
    if (z1 - z0 < 1e-3) return b.userZoom > z0 + 1e-3 ? 1 : 0;
    return Math.max(0, Math.min(1, (b.userZoom - z0) / (z1 - z0)));
  }
  /** Works out the layout for this frame's size and battlefield. */
  void layout() {
    double u = h / 1080.0, bw = p.board.boardW(), bh = p.board.boardH();
    Game gm = p.board.g(); boolean epic = gm != null && (gm.epic != null || gm.board.isEpic());
    int strip = (int) Math.round(SIDE_STRIP * u), m = (int) Math.round(6 * u);
    side = false;
    if (!epic && bw > 0 && bh > 0 && !"0".equals(System.getProperty("film.side"))) {
      double hb = h - strip - 2 * m, wb = hb * bw / (bh - 2 * BoardCanvas.BAND), col = (w - wb) / 2;
      side = col >= 230 * u;
    }
    if (side) { top = m; cap = strip; } else { top = BAR; cap = captionH(); }
    int area = h - top - cap; boardY = top; boardHpx = area;
    if (side) {   // the bands outside: the art alone fills the height (unless the width runs out first)
      double band = BoardCanvas.BAND, sc = Math.min(area / (bh - 2 * band), w / bw);
      int bandPx = (int) Math.round(band * sc); boardY = top - bandPx; boardHpx = (int) Math.round(bh * sc);
      if (boardHpx < area + 2 * bandPx) boardHpx = area + 2 * bandPx;
    }
  }
  int captionH() {
    double bw = p.board.boardW(), bh = p.board.boardH();
    if (bw <= 0 || bh <= 0) return CAPTION;
    int board = (int) Math.ceil(bh * w / bw) + 6;
    return Math.max(CAPTION, h - BAR - board);
  }

  /** The frame: the two sides' bars along the top, the battlefield across the full width, and below it this step's
   *  lines of the battle log with the cards in play beside them (no buttons, hands or prompts: a film, not a screen). */
  BufferedImage frame(List<String> caption) { return frame(caption, true); }
  /** {@code refresh}: the action's first frame (the screen takes in the new position and starts its animations and
   *  sounds); the frames after it only draw the animation on. */
  BufferedImage frame(List<String> caption, boolean refresh) {
    if (refresh) { p.refresh(); noteBanners(); }
    p.setSize(w, h); Standalone.layout(p); p.doLayout(); p.validate();
    BufferedImage im = new BufferedImage(w, h, BufferedImage.TYPE_3BYTE_BGR);
    Graphics2D gr = im.createGraphics();
    if (SCREEN) { p.printAll(gr); gr.dispose(); return im; }
    gr.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    gr.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    gr.setColor(GamePanel.DARK); gr.fillRect(0, 0, w, h);
    long nowF = Clock.now();
    for (GamePanel.StatusBar sb : new GamePanel.StatusBar[] { p.leftBar, p.rightBar }) {
      int n = 0; for (Object[] f : flights) if (f[0] == sb.s && nowF < (Long) f[2] + FLY_MS) n++;
      sb.pending = n;
    }
    layout();
    if (!side) {
      paint(gr, p.leftBar, 0, 0, w / 2, BAR);
      paint(gr, p.rightBar, w / 2, 0, w - w / 2, BAR);
      p.board.fsCardH = Math.min(cap - 20, CARD_H);   // the First Strike card as large as the cards in play (paintCards)
    }
    double zoomed = side ? zoomedIn() : 0; shift = (int) Math.round(homeOx / 2 * zoomed);
    { Graphics2D bg = (Graphics2D) gr.create(0, top, w, h - top - cap); bg.translate(shift, boardY - top);
      p.board.setSize(w, boardHpx); p.board.doLayout(); Standalone.layout(p.board); p.board.printAll(bg); bg.dispose(); }
    if (zoomed == 0) { homeOx = p.board.ox; homeRight = p.board.ox + p.board.boardW() * p.board.scale; p.board.filmSideInset = side ? homeOx / 2 : 0; }   // the battlefield's own place: the columns beside it keep it
    int[] card = side ? sideCardBox() : null;
    if (side && zoomed > 0) { gr.setColor(GamePanel.DARK); gr.fillRect(0, 0, (int) Math.floor(homeOx), h - cap); }   // the zoomed battlefield goes under the left column
    if (side) {
      p.board.fsCardH = card[3];
      if (!hideSide) {
        paintSideBars(gr);
        if (fadeSideIn) {   // the battle's first moments: the left column comes up out of the dark
          if (sideFadeFrom < 0) sideFadeFrom = nowF;
          double a = Math.min(1, (nowF - sideFadeFrom) / (double) SIDE_FADE_MS);
          if (a < 1) { gr.setColor(new Color(GamePanel.DARK.getRed(), GamePanel.DARK.getGreen(), GamePanel.DARK.getBlue(), (int) Math.round(255 * (1 - a)))); gr.fillRect(0, 0, (int) Math.floor(homeOx), h - cap); }
          else fadeSideIn = false;
        }
      }
      if (!endStrip && zoomed == 0) paintSideCard(gr, card);
      {   // the battlefield's popups back on top of the columns drawn over it, left and right (core film standard: popups on top)
        java.awt.geom.Area over = new java.awt.geom.Area();   // only where a column was drawn (never twice over the open battlefield)
        if (!hideSide || zoomed > 0) over.add(new java.awt.geom.Area(new Rectangle(0, top, (int) Math.floor(homeOx), h - top - cap)));
        if (!endStrip && zoomed == 0) over.add(new java.awt.geom.Area(new Rectangle(card[0], card[1], card[2], card[3])));
        Graphics2D pg = (Graphics2D) gr.create(); pg.clip(over); pg.translate(0, top); pg.translate(shift, boardY - top);
        p.board.paintFilmPopups(pg); pg.dispose();
      }
    }
    paintHeadline(gr, top);
    paintNote(gr, caption, nowF);
    paintPow(gr, nowF);
    paintFlights(gr, nowF);
    { Graphics2D bg = (Graphics2D) gr.create(0, top, w, h - top - cap); bg.translate(shift, boardY - top); p.board.paintBalloonLayer(bg); p.board.paintCombatPanel(bg, h / 1080.0); bg.dispose(); }   // the balloons (or the combat panel) on top of everything
    int cy = h - cap;
    if (endStrip) { gr.setColor(GamePanel.DARK); gr.fillRect(0, cy, w, cap); gr.dispose(); return im; }   // the end: log and cards gone, for the credits
    if (taleShowing()) { paintTale(gr, cy); gr.dispose(); return im; }   // an interval: its story across the strip, in place of the log and cards
    int cardsW = side ? 0 : paintCards(gr, cy);
    gr.setColor(GamePanel.PARCH); gr.fillRect(0, cy, w - cardsW, cap);
    paintLog(gr, caption, cy, w - cardsW);
    gr.dispose();
    return im;
  }

  // ---------------------------------------------------------------- the story of a stretch left out, on a card

  /** The story of a stretch the film leaves out (StoryReader.interlude), across the strip below the battlefield in
   *  place of the log and the cards, rolling up through it at reading pace; once its last line has gone out of the top,
   *  the strip is the log and cards again, the log starting afresh (Mark, 28 Nov 2026: "the interval commentary - same
   *  style but put it across the bottom - it can extend up to the base of the battlefield but not obscure anything
   *  there... cards played previously can be cleared, along with the normal commentary and its background ... don't
   *  duplicate the interval commentary in the normal commentary area. restore the normal lower display background when
   *  the interval text has been scrolled up fully"). */
  List<String> tale = Collections.emptyList(); long taleFrom, taleUntil;
  /** Marks a tale's paragraph as its heading (drawn in gold). */
  static final String TALE_HEAD = "\u0001";
  void showTale(List<String> l, int ms) {
    if (l == null || ms <= 0) { tale = Collections.emptyList(); return; }
    tale = l; taleFrom = Clock.now(); taleUntil = taleFrom + ms;
    logLines.clear(); newFrom = 0; logPos = 0; logAt = 0; scrolled = null;   // the log before the interval goes with it
  }
  boolean taleShowing() { return !tale.isEmpty() && Clock.now() < taleUntil; }
  Font taleFont() { return new Font(Font.SERIF, Font.PLAIN, (int) Math.round(31 * (h / 1080.0))); }
  int talePad() { return (int) Math.round(30 * (h / 1080.0)); }
  /** The tale wrapped to the strip's width: its paragraphs' lines. */
  List<List<String>> taleLines(List<String> l) {
    FontMetrics fm = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB).createGraphics().getFontMetrics(taleFont());
    int tw = Math.min(w - 2 * talePad(), (int) (w * 0.78)) - 2 * talePad();
    List<List<String>> paras = new ArrayList<>(); for (String para : l) paras.add(wrap(para.startsWith(TALE_HEAD) ? para.substring(1) : para, fm, tw));   // wrapped, never cut short
    return paras;
  }
  /** How long a tale takes to roll up through the strip and out of its top: the slower of reading it (about 3.5 words a
   *  second) and a line's height every 0.55 s, at least 5 s: the overview is quicker than the turns would be on film. */
  int taleMs(List<String> l) {
    FontMetrics fm = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB).createGraphics().getFontMetrics(taleFont());
    int lines = 0; for (List<String> p : taleLines(l)) lines += p.size();
    int words = 0; for (String x : l) words += x.trim().split("\\s+").length;
    layout(); double travel = taleTextH(l, fm) + cap - talePad();
    double readMs = words * 280 + 1500, lineMs = travel / fm.getHeight() * 1000;
    return (int) Math.max(5000, Math.min(20000, Math.max(readMs, lineMs * 0.55)));
  }
  int taleTextH(List<String> l, FontMetrics fm) { int n = 0; List<List<String>> ps = taleLines(l); for (List<String> p : ps) n += p.size(); return n * fm.getHeight() + (ps.size() - 1) * (int) Math.round(12 * (h / 1080.0)); }
  void paintTale(Graphics2D g0, int cy) {
    long now = Clock.now();
    double u = h / 1080.0;
    Graphics2D g = (Graphics2D) g0.create();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    g.setColor(GamePanel.DARK); g.fillRect(0, cy, w, h - cy);
    Font f = taleFont(); g.setFont(f); FontMetrics fm = g.getFontMetrics();
    int pad = talePad(), gapP = (int) Math.round(12 * u);
    int pw = Math.min(w - 2 * pad, (int) (w * 0.78)), x = (w - pw) / 2, y = cy + (int) Math.round(6 * u), ph = h - y - (int) Math.round(8 * u);
    g.setColor(new Color(16, 12, 8, 235)); g.fill(new java.awt.geom.RoundRectangle2D.Double(x, y, pw, ph, 28 * u, 28 * u));
    g.setColor(new Color(0xc9a24a)); g.setStroke(new BasicStroke((float) (2 * u))); g.draw(new java.awt.geom.RoundRectangle2D.Double(x, y, pw, ph, 28 * u, 28 * u));
    // the text rolls up from the foot of the panel and out of its top at an even pace, a hint to read it (Mark, 25 Nov
    // 2026: "the interval period - scroll it - as a hint to folks to read"); the first line starts in view
    List<List<String>> paras = taleLines(tale);
    int textH = taleTextH(tale, fm), inside = ph - pad;
    double travel = textH + inside - fm.getHeight(), pr = Math.max(0, Math.min(1, (now - taleFrom) / (double) Math.max(1, taleUntil - taleFrom)));
    double a = Math.min(1, (now - taleFrom) / 450.0);
    g.setComposite(AlphaComposite.SrcOver.derive((float) a));
    g.clip(new java.awt.geom.RoundRectangle2D.Double(x + 2 * u, y + pad * 0.5, pw - 4 * u, ph - pad, 20 * u, 20 * u));
    double ty = y + pad * 0.5 + inside - fm.getHeight() + fm.getAscent() - pr * travel;
    for (int k = 0; k < paras.size(); k++) {
      boolean head = tale.get(k).startsWith(TALE_HEAD);
      for (String ln : paras.get(k)) { g.setColor(head ? new Color(0xe8c45c) : k == (tale.get(0).startsWith(TALE_HEAD) ? 1 : 0) ? new Color(0xffe9b0) : new Color(0xf3ead6)); g.drawString(ln, x + pad, (float) ty); ty += fm.getHeight(); }
      ty += gapP;
    }
    // the panel's top and foot fade, so a line comes into view and passes out of it rather than being cut
    g.setComposite(AlphaComposite.SrcOver);
    int fh = (int) Math.round(fm.getHeight() * 1.1), y0 = (int) Math.round(y + pad * 0.5), y1 = (int) Math.round(y + ph - pad * 0.5);
    Color in = new Color(16, 12, 8, 255), out = new Color(16, 12, 8, 0);
    g.setPaint(new GradientPaint(0, y0, in, 0, y0 + fh, out)); g.fillRect(x, y0, pw, fh);
    g.setPaint(new GradientPaint(0, y1 - fh / 2f, out, 0, y1, in)); g.fillRect(x, y1 - fh / 2, pw, fh / 2);
    g.dispose();
  }
  // ---------------------------------------------------------------- a won banner flies to its army's bar

  /** Mark, 24 Nov 2026 (the hit effects): "elimination, banner floats to the winning side". Each banner won flies from the
   *  unit or leader it was won for, once that has fallen, up to its slot in the winning side's bar; the slot fills as it
   *  lands. {side, board point, start, slot}. */
  final List<Object[]> flights = new ArrayList<>();
  static final int FLY_MS = 1300;
  final Map<Integer, Board.Hex> seenAt = new HashMap<>();
  final Map<ccue.engine.Side, Integer> seenBanners = new HashMap<>();
  int seenHistory = -1;
  void noteBanners() {
    BoardCanvas b = p.board; Game g = b.g(); if (g == null) return;
    int hs = g.historySize(); boolean step = seenHistory >= 0 && hs > seenHistory && hs - seenHistory <= Math.max(3, b.moveWindow);
    long start = Math.max(Clock.now(), Math.max(b.resultsAt, b.fallsUntil)) + BoardCanvas.LOSS_MS * 2 / 3;   // once the unit has gone over (its last block)
    for (ccue.engine.Side sd : ccue.engine.Side.values()) {
      int have = g.banners(sd); Integer was = seenBanners.get(sd);
      if (step && was != null && have > was) {
        List<Point2D> from = new ArrayList<>();
        for (Piece pc : g.pieces()) if (pc.side == sd.other() && pc.gone && seenAt.containsKey(pc.id)) from.add(b.centre(seenAt.get(pc.id)));
        // a banner won with no unit fallen (an objective, a card): it flies from the middle of the battlefield, so the bar
        // never counts it before it is seen
        Point2D mid = new Point2D.Double(b.boardW() / 2, b.boardH() / 2);
        for (int k = 0; k < have - was; k++) {
          flights.add(new Object[] { sd, k < from.size() ? from.get(k) : mid, start + k * 300L, was + k });
          Sounds.filmSound("snd_banner_chime.wav", start + k * 300L + FLY_MS - 60);   // as it lands
        }
      }
      seenBanners.put(sd, have);
    }
    seenHistory = hs;
    seenAt.clear(); for (Piece pc : g.pieces()) if (!pc.gone && pc.hex != null) seenAt.put(pc.id, pc.hex);
  }
  /** The banners won in a stretch left out fly to their bars in the segue, from the crosses where the enemy fell (Mark,
   *  25 Nov 2026: "illustrate the change in banner counts during the skipping periods"); the slots fill as they land. */
  void segueBanners(Map<ccue.engine.Side, Integer> before, List<double[]> marks, long at) {
    Game g = p.board.g(); if (g == null) return;
    long start = at + 2600;   // once the arrows are drawn and the crosses are up
    for (ccue.engine.Side sd : ccue.engine.Side.values()) {
      int was = before.getOrDefault(sd, 0), have = g.banners(sd); if (have <= was) continue;
      long every = Math.min(300, 2000 / (have - was));
      List<Point2D> from = new ArrayList<>(); List<Long> when = new ArrayList<>();
      int nMoves = BoardCanvas.firstMoves(marks); long last = start;
      for (double[] m : marks) if (m[5] == 1 && (m[4] == 0 ? ccue.engine.Side.TOP : ccue.engine.Side.BOTTOM) == sd.other()) {
        from.add(new Point2D.Double(m[0], m[1]));
        long w = m.length > 7 ? at + BoardCanvas.crossAt(m, nMoves) + 500 : start;   // a quiet run's: once its cross is up, never before the attack shows
        when.add(Math.max(start, w)); last = Math.max(last, Math.max(start, w));
      }
      double mx = 0, my = 0; for (double[] m : marks) { mx += m[0] / marks.size(); my += m[1] / marks.size(); } Point2D mid = new Point2D.Double(mx, my);   // no cross: from the middle of the moves
      for (int k = 0; k < have - was; k++) {
        long t = (from.isEmpty() ? last : k < from.size() ? when.get(k) : last) + (k >= from.size() ? k * every : 0);
        if (k < from.size()) for (int j = 0; j < k; j++) if (when.get(j).equals(when.get(k))) t += every;   // two at once: one after the other
        flights.add(new Object[] { sd, from.isEmpty() ? mid : from.get(k % from.size()), t, was + k });
        Sounds.filmSound("snd_banner_chime.wav", t + FLY_MS - 60);
      }
      seenBanners.put(sd, have);
    }
  }
  void paintFlights(Graphics2D g0, long now) {
    flights.removeIf(f -> now > (Long) f[2] + FLY_MS + 200);
    BoardCanvas b = p.board;
    for (Object[] f : flights) {
      double t = (now - (Long) f[2]) / (double) FLY_MS; if (t < 0 || t > 1) continue;
      GamePanel.StatusBar sb = f[0] == p.leftBar.s ? p.leftBar : p.rightBar; int bx0 = sb == p.leftBar ? 0 : w / 2;
      int slot = (Integer) f[3]; BufferedImage em = side ? sideEmblems.get(sb.s) : sb.slotEmblem;
      if (em == null || (!side && sb.slotRects.isEmpty())) continue;
      Rectangle r = side ? null : sb.slotRects.get(Math.min(slot, sb.slotRects.size() - 1));
      double bxo = bx0, byo = 0;
      if (side) {   // the panel at the side: its own slots, in frame coordinates
        List<Rectangle> ss = sideSlots.get(sb.s); if (ss == null || ss.isEmpty()) continue;
        r = ss.get(Math.min(slot, ss.size() - 1)); bxo = 0; byo = 0;
      }
      Point2D pt = (Point2D) f[1];
      double x0 = shift + b.ox + pt.getX() * b.scale, y0 = boardY + b.oy + pt.getY() * b.scale, x1 = bxo + r.getCenterX(), y1 = byo + r.getCenterY();
      double e = t * t * (3 - 2 * t), rise = Math.min(1, t / 0.18);   // it rises off the hex, then sweeps up to the bar
      double x = x0 + (x1 - x0) * e, y = y0 + (y1 - y0) * e - Math.sin(Math.PI * e) * h * 0.06 - (1 - e) * rise * r.height * 1.2;
      double sz = 1 + 2.2 * (1 - e) * rise;   // large over the battlefield, the slot's size as it lands
      double bw = r.width * sz, bh = r.height * sz;
      Graphics2D g = (Graphics2D) g0.create();
      g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      g.setComposite(AlphaComposite.SrcOver.derive((float) Math.min(1, t / 0.1)));
      g.setColor(new Color(255, 236, 170, (int) (120 * (1 - e)))); double gl = Math.max(bw, bh) * 0.85;
      g.fill(new java.awt.geom.Ellipse2D.Double(x - gl, y - gl, gl * 2, gl * 2));   // a glow while it flies
      g.drawImage(em, (int) Math.round(x - bw / 2), (int) Math.round(y - bh / 2), (int) Math.round(bw), (int) Math.round(bh), null);
      g.dispose();
    }
  }

  /** The action's headlines (StoryReader.headlines), over the top of the battlefield; when they came up and when their
   *  action had played out (they fade from a moment after that). */
  List<String> head = Collections.emptyList(); long headFrom, headDone = Long.MAX_VALUE;
  static final int HEAD_IN = 250, HEAD_STAY = 1100, HEAD_FADE = 900;
  /** How long a segue over a stretch left out plays: its arrows drawn one after another, the banners won meanwhile flying
   *  to the bars, its headline (how far, to what turn, the banners) over the battlefield. */
  static int segueMs(List<double[]> marks, Game g, Map<ccue.engine.Side, Integer> before) {
    int moves = 0, lost = 0; for (double[] m : marks) if (m[5] == 1) lost++; else moves++;
    int won = 0; for (ccue.engine.Side sd : ccue.engine.Side.values()) won = Math.max(won, g.banners(sd) - before.getOrDefault(sd, 0));
    int ms = BoardCanvas.SEGUE_LEAD + (moves > 0 ? BoardCanvas.SEGUE_MOVE : 0) + 400 + (lost > 0 ? 900 : 0);   // all moved in one, then the crosses
    if (won > 0) ms = Math.max(ms, 2600 + (int) Math.min(2000, (won - 1) * Math.min(300, 2000 / won)) + FLY_MS);   // the banners landed
    int nMoves = BoardCanvas.firstMoves(marks);
    for (double[] m : marks) if (m[5] == 1 && m.length > 7) ms = Math.max(ms, (int) BoardCanvas.crossAt(m, nMoves) + 500 + (won > 0 ? 2000 / won + FLY_MS : 0));   // a quiet run's late crosses and their banners
    return Math.max(3000, ms + 1200);   // and a moment to take it in
  }
  void showHeadline(List<String> l) { if (l == null || l.isEmpty()) return; head = l; headFrom = Clock.now(); headDone = Long.MAX_VALUE; headGate = true; }
  /** A new action's headline waits for its dice to be read: "Nabarzane falls" never before his escape roll (core standard
   *  "The board never runs ahead of the game"; Mark, 25 Nov 2026). Set by showHeadline, settled at the first paint after. */
  boolean headGate;
  void headlineDone() { if (headDone == Long.MAX_VALUE) headDone = Clock.now(); }
  boolean headlineShowing() { return !head.isEmpty() && (headDone == Long.MAX_VALUE || Clock.now() < headDone + HEAD_STAY + HEAD_FADE); }
  /**
   * The headlines of the action, over the battlefield's top (Mark, 24 Nov 2026: "Main headlines of the action should appear
   * over the board, fading as the action completes"): the main one large, a second (the score) under it, on a dark band.
   */
  /** Words in lines no wider than max (a single word wider than max stands on its own line). */
  static List<String> wrapLines(String s, FontMetrics fm, int max) {
    List<String> out = new ArrayList<>(); StringBuilder line = new StringBuilder();
    for (String word : s.split(" ")) {
      String t = line.length() == 0 ? word : line + " " + word;
      if (fm.stringWidth(t) <= max || line.length() == 0) { line.setLength(0); line.append(t); }
      else { out.add(line.toString()); line.setLength(0); line.append(word); }
    }
    if (line.length() > 0) out.add(line.toString());
    return out;
  }
  void paintHeadline(Graphics2D g0, int top) {
    if (!headlineShowing()) return;
    long now = Clock.now();
    if (headGate) { headGate = false; if (p.board.resultsAt > headFrom) headFrom = p.board.resultsAt; }
    if (now < headFrom) return;
    if (headDone != Long.MAX_VALUE && headDone < headFrom + 1500) headDone = headFrom + 1500;   // seen a moment, however quick the step
    double a = Math.min(1, (now - headFrom) / (double) HEAD_IN);
    if (headDone != Long.MAX_VALUE) a *= 1 - Math.max(0, Math.min(1, (now - headDone - HEAD_STAY) / (double) HEAD_FADE));
    if (a <= 0.01) return;
    double u = h / 1080.0;
    Graphics2D g = (Graphics2D) g0.create();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    g.setComposite(AlphaComposite.SrcOver.derive((float) a));
    Font big = new Font(Font.SERIF, Font.BOLD, (int) Math.round(42 * u)), small = new Font(Font.SERIF, Font.BOLD, (int) Math.round(29 * u));
    int y = top + (int) Math.round(12 * u);
    int padX = (int) (22 * u), maxW = w - 2 * padX - (int) (80 * u);   // a margin each side: a headline never runs off the frame
    for (int i = 0; i < head.size(); i++) {
      Font f = i == 0 ? big : small; g.setFont(f); FontMetrics fm = g.getFontMetrics();
      // too long for the frame: a little smaller, then wrapped (Mark, 28 Nov 2026: "Watch out for truncation ... be
      // concise without losing meaning/comprehension, or wrap to another line"; core standard "wrap, never truncate")
      if (fm.stringWidth(head.get(i)) > maxW) { g.setFont(f = f.deriveFont((float) Math.max(f.getSize2D() * 0.8, maxW * f.getSize2D() / fm.stringWidth(head.get(i))))); fm = g.getFontMetrics(); }
      for (String s : wrapLines(head.get(i), fm, maxW)) {
        int tw = fm.stringWidth(s), bh = fm.getHeight() + (int) (8 * u);
        int x = (w - tw) / 2;
        g.setColor(new Color(18, 14, 8, 185)); g.fill(new java.awt.geom.RoundRectangle2D.Double(x - padX, y, tw + 2 * padX, bh, bh * 0.6, bh * 0.6));
        int by = y + (bh - fm.getHeight()) / 2 + fm.getAscent();
        g.setColor(new Color(0, 0, 0, 200)); g.drawString(s, x + 2, by + 2);
        g.setColor(i == 0 ? new Color(0xffe9b0) : Color.WHITE); g.drawString(s, x, by);
        y += bh + (int) (6 * u);
      }
    }
    g.dispose();
  }

  /**
   * The text panel as a running battle log (Mark, 23 Nov 2026: "Scroll all text displayed in the text window so that
   * readers always have time to read it"): each step's lines come in at the bottom and the earlier ones move up and fade,
   * so a line stays on screen for several steps rather than being replaced. A step longer than the panel is read from its
   * top, then moves up a line at a time at reading pace (as before). Lucky and unlucky rolls are picked out in colour.
   */
  void paintLog(Graphics2D gr, List<String> caption, int cy, int pw) {
    if (caption != scrolled) {   // a new step: its lines join the log
      scrolled = caption; scrollFrom = Clock.now();
      String last = logLines.isEmpty() ? null : logLines.get(logLines.size() - 1);
      boolean lastPlain = last != null && !last.startsWith(LUCKY) && !last.startsWith(UNLUCKY) && !last.startsWith(SLIP);
      if (!caption.isEmpty() && caption.get(0) != null && caption.get(0).startsWith(RUNS_ON) && lastPlain) {   // the same fight: its paragraph runs on
        newFrom = logLines.size() - 1; logLines.set(newFrom, last + " " + caption.get(0).substring(1)); logLines.addAll(caption.subList(1, caption.size()));
      }
      else if (!caption.isEmpty()) { if (!logLines.isEmpty()) logLines.add(null); newFrom = logLines.size(); for (String c : caption) logLines.add(c != null && c.startsWith(RUNS_ON) ? c.substring(1) : c); }
      else newFrom = logLines.size();
      while (logLines.size() > 60) { logLines.remove(0); newFrom--; }
      newFrom = Math.max(0, newFrom);
    }
    double u = h / 1080.0;
    Font plain = new Font(Font.SERIF, Font.PLAIN, (int) Math.round(28 * u)), bold = plain.deriveFont(Font.BOLD);
    FontMetrics fm = gr.getFontMetrics(plain); int lh = fm.getHeight(), gapH = lh / 3;
    // a wide strip reads in two columns, as a newspaper's: the lines that leave the top of the right-hand column (the newest)
    // carry on at the foot of the left-hand one, so the earlier lines stay on screen twice as long (Mark, 1 Dec 2026: "take
    // advantage of the available width - so that the viewer gets more chance to read previous lines")
    boolean two = false;   // one column across the full width (Mark, 2 Dec 2026: "the two column summary thing was a misunderstanding. It is too confusing to read. just use the width to have longer lines of texts")
    int gutter = (int) Math.round(50 * u), colW = two ? (pw - 60 - gutter) / 2 : pw - 60, colX = two ? 30 + colW + gutter : 30;
    // the lines wrapped, each with its style and whether it is new: {text, style, new}
    List<Object[]> rows = new ArrayList<>(); int newRow = -1;
    for (int i = 0; i < logLines.size(); i++) {
      String l = logLines.get(i);
      if (l == null) { rows.add(new Object[] { null, ' ', false }); continue; }
      char st = l.startsWith(LUCKY) ? 'L' : l.startsWith(UNLUCKY) ? 'U' : l.startsWith(SLIP) ? 'S' : ' ';
      String t = st == ' ' ? l : l.substring(1);
      if (i == newFrom) newRow = rows.size();
      for (String wl : wrap(t, gr.getFontMetrics(st == ' ' ? plain : bold), colW)) rows.add(new Object[] { wl, st, i >= newFrom });
    }
    if (newRow < 0) newRow = rows.size();
    double[] top = new double[rows.size() + 1]; double yy = 0;
    for (int r = 0; r < rows.size(); r++) { top[r] = yy; yy += rows.get(r)[0] == null ? gapH : lh; }
    top[rows.size()] = yy;
    double room = cap - 22, end = Math.max(0, yy - room);
    double target;
    overflow = yy - top[newRow] > room;
    if (!overflow) target = end;   // the new lines fit: the log's foot at the panel's foot
    else target = Math.min(end, top[newRow] + Math.max(0, Clock.now() - scrollFrom - SCROLL_WAIT_MS) * lh / (double) SCROLL_LINE_MS);
    long now = Clock.now(); double dt = logAt == 0 ? 1e9 : now - logAt; logAt = now;
    logPos = target + (logPos - target) * Math.exp(-Math.max(0, dt) / LOG_GLIDE_MS);   // eased: the lines glide up, slowly enough to follow (Mark, 1 Dec 2026: "scroll gracefully not immediately displace all the existing text")
    if (Math.abs(logPos - target) < 0.5) logPos = target;
    scrolling = target < end - 0.5 || logPos != target || Clock.now() - scrollFrom < LOG_FADE_MS;
    Shape clip = gr.getClip();
    double y0 = cy + 10 + fm.getAscent() - logPos;
    for (int col = two ? 0 : 1; col < 2; col++) {   // col 0: the left-hand column (the earlier lines), 1: the newest
    gr.setClip(clip); if (two) gr.clipRect(col == 0 ? 0 : colX - gutter / 2, cy + 4, col == 0 ? colX - gutter / 2 : pw - colX + gutter / 2, cap - 8); else gr.clipRect(0, cy + 4, pw, cap - 8);
    int x = col == 0 ? 30 : colX; double off = col == 0 ? room : 0;
    for (int r = 0; r < rows.size(); r++) {
      Object[] row = rows.get(r); if (row[0] == null) continue;
      double y = y0 + top[r] + off; if (y < cy - lh || y > cy + cap + lh) continue;
      char st = (Character) row[1]; boolean fresh = (Boolean) row[2];
      Color c = st == 'L' ? new Color(0x1d6b2a) : st == 'U' ? new Color(0x9a1f16) : st == 'S' ? SLIP_RED : new Color(0x2b2a33);
      if (!fresh) c = new Color(c.getRed(), c.getGreen(), c.getBlue(), 120);
      else { double fa = Math.min(1, Math.max(0, (Clock.now() - scrollFrom) / (double) LOG_FADE_MS)); c = new Color(c.getRed(), c.getGreen(), c.getBlue(), (int) Math.round(c.getAlpha() * (0.15 + 0.85 * fa))); }   // new lines fade in as they rise
      gr.setFont(st == ' ' ? plain : bold); gr.setColor(c); gr.drawString((String) row[0], x, (float) y);
    }
    }
    gr.setClip(clip);
    if (two) { gr.setColor(new Color(0x2b2a33 & 0xffffff | 0x30000000, true)); gr.fillRect(colX - gutter / 2, cy + 14, Math.max(1, (int) Math.round(u * 2)), cap - 28); }   // a fine rule between the columns
    // the panel's top edge fades, so a line passes out of view rather than being cut
    gr.setPaint(new GradientPaint(0, cy, GamePanel.PARCH, 0, cy + 22, new Color(GamePanel.PARCH.getRGB() & 0xffffff, true)));
    gr.fillRect(0, cy, pw, 22);
  }
  // ---------------------------------------------------------------- a rules note over the battlefield
  /** A step whose lines carry a rules note shows it over the battlefield as well, as a blocked elephant retreat's legend
   *  does, and is held a second longer (Mark, 1 Dec 2026: "rules notes - they need an extra 1 second pause plus a note
   *  onscreen (like elephant retreats does)"). */
  static final long NOTE_MS = 5000, NOTE_FADE_MS = 350, NOTE_EXTRA_MS = 1000;
  private List<String> noteFor; private String noteText; private long noteFrom = -1, noteEnd = Long.MAX_VALUE;
  /** The note's step ends at {@code t} (film clock): it has faded by then, before anything else (an interlude) comes in. */
  void noteEndsAt(long t) { if (noteText != null) noteEnd = Math.min(noteEnd, t); }
  static String slipIn(List<String> caption) { if (caption != null) for (String l : caption) if (l != null && l.startsWith(SLIP)) return l.substring(1); return null; }
  boolean noteShowing() { return noteText != null && Clock.now() < Math.min(noteFrom + NOTE_MS, noteEnd); }
  void paintNote(Graphics2D gr, List<String> caption, long now) {
    if (caption != noteFor) { noteFor = caption; String n = slipIn(caption); if (n != null) { noteText = n; noteFrom = now; noteEnd = Long.MAX_VALUE; } }
    long until = Math.min(noteFrom + NOTE_MS, noteEnd);
    if (noteText == null || now >= until) return;
    double a = Math.min(1, Math.min((now - noteFrom) / (double) NOTE_FADE_MS, (until - now) / (double) NOTE_FADE_MS));
    double u = h / 1080.0;
    String pre = I18n.t("ui.rulesNote.prefix").trim(), head = pre.endsWith(":") ? pre.substring(0, pre.length() - 1) : pre;
    String body = noteText.startsWith(pre) ? noteText.substring(pre.length()).trim() : noteText;
    Font hf = new Font(Font.SERIF, Font.BOLD, (int) Math.round(30 * u)), bf = new Font(Font.SERIF, Font.PLAIN, (int) Math.round(28 * u));
    FontMetrics hm = gr.getFontMetrics(hf), bm = gr.getFontMetrics(bf);
    int pad = (int) Math.round(20 * u), bw = (int) Math.min(w * 0.5, 900 * u);
    List<String> lines = wrap(body, bm, bw - 2 * pad);   // wrapped, never cut
    int bh = pad * 2 + hm.getHeight() + (int) (6 * u) + lines.size() * bm.getHeight();
    double cx = side ? (homeRight + homeOx) / 2.0 + shift : w / 2.0;
    int x = (int) Math.round(cx - bw / 2.0), y = Math.max(top + (int) Math.round(90 * u), powBottom + (int) Math.round(16 * u));
    Composite was = gr.getComposite(); gr.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) a));
    gr.setColor(new Color(0, 0, 0, 110)); gr.fillRoundRect(x + 4, y + 6, bw, bh, 18, 18);
    gr.setColor(new Color(0xfbf5e3)); gr.fillRoundRect(x, y, bw, bh, 18, 18);
    gr.setColor(SLIP_RED); gr.setStroke(new BasicStroke((float) (3 * u))); gr.drawRoundRect(x, y, bw, bh, 18, 18);
    gr.setFont(hf); gr.drawString(head, x + (bw - hm.stringWidth(head)) / 2, y + pad + hm.getAscent());
    gr.setFont(bf); gr.setColor(new Color(0x2b2a33));
    int ly = y + pad + hm.getHeight() + (int) (6 * u) + bm.getAscent();
    for (String l : lines) { gr.drawString(l, x + (bw - bm.stringWidth(l)) / 2, ly); ly += bm.getHeight(); }
    gr.setComposite(was);
  }
  // ---------------------------------------------------------------- a "Pow!" box
  /** A rampage, or a blocked retreat that costs blocks, is called out in a comic burst over the battlefield: before it
   *  happens, or with its dice when it rolls them (Mark, 1 Dec 2026: "call out the rampage beforehand - in a Pow! type
   *  box. similar for any blocked retreats that cause block losses"). */
  static final long POW_MS = 3400, POW_POP_MS = 220, POW_FADE_MS = 350, POW_LEAD_MS = 1300;
  private String[] powText; private long powFrom = -1, powEnd = Long.MAX_VALUE;
  void showPow(String[] p) { powText = p; powFrom = Clock.now(); powEnd = Long.MAX_VALUE; }
  void powEndsAt(long t) { if (powText != null) powEnd = Math.min(powEnd, t); }
  boolean powShowing() { return powText != null && Clock.now() < Math.min(powFrom + POW_MS, powEnd); }
  private int powBottom = -1;
  /** Where the burst goes: on the battlefield where it covers fewest pieces and least of the fight (a top, middle or
   *  bottom band, left, centre or right), kept where it first went while it shows. */
  private double[] powAt; private String[] powAtFor;
  double[] powPlace(double hw, double hh, double u) {
    if (powAt != null && powAtFor == powText) return powAt;
    BoardCanvas b = p.board; Game gm = b.g();
    double x0 = side ? homeOx : 0, x1 = w, y0 = top, y1 = h - cap;
    List<Point2D> pcs = new ArrayList<>(), fight = new ArrayList<>(b.keys);
    if (b.fightA != null) fight.add(b.fightA); if (b.fightB != null) fight.add(b.fightB);
    if (gm != null) for (int k = Math.max(0, gm.rolls.size() - 4); k < gm.rolls.size(); k++) { Point2D[] la = b.landedAt.get(gm.rolls.get(k)); if (la != null) fight.add(la[0]); }   // nor the dice of the step
    if (gm != null) for (Piece q : gm.pieces()) if (!q.gone && q.hex != null) pcs.add(b.centre(q.hex));
    double best = Double.MAX_VALUE; double[] at = null;
    double[] xs = { (x0 + x1) / 2, x0 + (x1 - x0) * 0.27, x0 + (x1 - x0) * 0.73 };
    double[] ys = { y0 + 95 * u + hh, (y0 + y1) / 2, y1 - 30 * u - hh };   // under the headline
    for (int j = 0; j < ys.length; j++) for (int i = 0; i < xs.length; i++) {
      double cx = Math.max(x0 + hw + 10 * u, Math.min(x1 - hw - 10 * u, xs[i])), cy = ys[j];
      java.awt.geom.Ellipse2D box = new java.awt.geom.Ellipse2D.Double(cx - hw, cy - hh, hw * 2, hh * 2);
      double score = i * 3 + j * 4;   // the top centre when all else is equal
      double rr = BoardCanvas.R * b.scale;
      for (Point2D q : pcs) { Point2D sp = b.toScreen(q.getX(), q.getY()); if (box.intersects(sp.getX() + shift - rr * 0.7, sp.getY() + boardY - rr * 0.7, rr * 1.4, rr * 1.4)) score += 20; }
      for (Point2D q : fight) { Point2D sp = b.toScreen(q.getX(), q.getY()); if (box.intersects(sp.getX() + shift - rr * 1.6, sp.getY() + boardY - rr * 1.6, rr * 3.2, rr * 3.2)) score += 200; }
      if (score < best) { best = score; at = new double[] { cx, cy }; }
    }
    powAt = at; powAtFor = powText; return at;
  }
  void paintPow(Graphics2D gr, long now) {
    powBottom = -1;
    if (powText == null) return;
    long until = Math.min(powFrom + POW_MS, powEnd);
    if (now >= until) return;
    double a = Math.min(1, (until - now) / (double) POW_FADE_MS), pop = Math.min(1, (now - powFrom) / (double) POW_POP_MS);
    double sc = 0.55 + 0.45 * (1 - Math.pow(1 - pop, 3));
    double u = h / 1080.0;
    Font hf = new Font(Font.SANS_SERIF, Font.BOLD | Font.ITALIC, (int) Math.round(54 * u)), bf = new Font(Font.SERIF, Font.BOLD, (int) Math.round(28 * u));
    FontMetrics hm = gr.getFontMetrics(hf), bm = gr.getFontMetrics(bf);
    int maxW = (int) Math.min(w * 0.42, 760 * u);
    List<String> lines = powText[1] == null || powText[1].isEmpty() ? Collections.emptyList() : wrap(powText[1], bm, maxW);   // wrapped, never cut
    List<String> heads = wrap(powText[0], hm, maxW);   // a long title (a unit's whole name) wraps too
    int tw = 0; for (String l : heads) tw = Math.max(tw, hm.stringWidth(l)); for (String l : lines) tw = Math.max(tw, bm.stringWidth(l));
    int th = heads.size() * hm.getHeight() + lines.size() * bm.getHeight();
    double rx = tw * 0.5 + 70 * u, ry = th * 0.5 + 56 * u;
    double[] at = powPlace(rx * 1.15, ry * 1.2, u); double cx = at[0], cy = at[1];
    java.awt.geom.Path2D burst = new java.awt.geom.Path2D.Double();
    int pts = 26;
    for (int k = 0; k < pts * 2; k++) {
      double ang = Math.PI * k / pts - Math.PI / 2, r = k % 2 == 0 ? 1.0 : 0.80 + 0.05 * ((k * 7) % 3);
      double x = cx + Math.cos(ang) * rx * r * 1.12, y = cy + Math.sin(ang) * ry * r * 1.18;
      if (k == 0) burst.moveTo(x, y); else burst.lineTo(x, y);
    }
    burst.closePath();
    Graphics2D g2 = (Graphics2D) gr.create();
    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) a));
    g2.translate(cx, cy); g2.scale(sc, sc); g2.rotate(Math.toRadians(-3)); g2.translate(-cx, -cy);
    g2.setColor(new Color(0, 0, 0, 120)); g2.translate(5 * u, 7 * u); g2.fill(burst); g2.translate(-5 * u, -7 * u);
    g2.setColor(new Color(0xffd23a)); g2.fill(burst);
    g2.setColor(new Color(0x8e0e12)); g2.setStroke(new BasicStroke((float) (4 * u), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); g2.draw(burst);
    int y = (int) Math.round(cy - th / 2.0) + hm.getAscent();
    g2.setFont(hf);
    for (int k = 0; k < heads.size(); k++) {
      String hl = heads.get(k); int hx = (int) Math.round(cx - hm.stringWidth(hl) / 2.0);
      g2.setColor(new Color(0x5a0a0c)); g2.drawString(hl, hx + (int) (3 * u), y + (int) (3 * u));
      g2.setColor(new Color(0xd01818)); g2.drawString(hl, hx, y);
      if (k < heads.size() - 1) y += hm.getHeight();
    }
    y += hm.getDescent() + bm.getAscent() + (int) (2 * u);
    g2.setFont(bf); g2.setColor(new Color(0x2b1a08));
    for (String l : lines) { g2.drawString(l, (int) Math.round(cx - bm.stringWidth(l) / 2.0), y); y += bm.getHeight(); }
    g2.dispose();
    if (cy < top + (h - cap - top) / 3.0) powBottom = (int) Math.round(cy + ry * 1.2);   // the rules note goes under it
  }
  /** The running log's lines (null: the gap between two steps), where this step's lines start, and its scroll. */
  private final List<String> logLines = new ArrayList<>(); private int newFrom; private double logPos; private long logAt;
  /** A caption line marked as a lucky or an unlucky roll. */
  static final String LUCKY = "\u0001", UNLUCKY = "\u0002";
  /** A log slip (a correction made to follow an imported log): in red (Mark, 29 Nov 2026: "log slip should highlight in
   *  red text"; core). */
  static final String SLIP = "\u0003";
  static final Color SLIP_RED = new Color(0xc0141a);
  /** A line without its style marker. */
  static String unmarked(String l) { return l.replace(LUCKY, "").replace(UNLUCKY, "").replace(SLIP, "").replace(RUNS_ON, ""); }
  /** Marks a step's first line as running on from the line before it in the strip: the same fight's later steps (a
   *  battle back, a flag ignored, a retreat, an advance) carry on its paragraph (Mark, 2 Dec 2026: "use the full line
   *  where actions are part of a group"). */
  static final String RUNS_ON = "\u0004";
  static final Set<Action.Type> CARRIES_ON = EnumSet.of(Action.Type.RESPOND, Action.Type.IGNORE_FLAGS, Action.Type.RETREAT, Action.Type.LEADER_RETREAT,
      Action.Type.ADVANCE, Action.Type.DECLINE, Action.Type.ROLL, Action.Type.ALLOT);
  /** The step being shown, when it came on the film clock, and whether its lines are still on their way up. */
  private List<String> scrolled; private long scrollFrom; boolean scrolling, overflow;
  /** A step longer than the panel is read from its top for this long, then moves up a line every SCROLL_LINE_MS. */
  static final int SCROLL_WAIT_MS = 2000, SCROLL_LINE_MS = 1600;
  /** How quickly the log glides to its new place (time constant), and how long new lines take to fade in. */
  static final double LOG_GLIDE_MS = 380, LOG_FADE_MS = 600;

  /**
   * The cards in play, whole, in fixed slots along the right of the strip below the battlefield (Mark, 23 Nov 2026: "the
   * full card should be displayed - fitting below the board from the right hand side. Size everything to fit when 3 cards
   * are played, use fixed slots - that allow for 2 cards played together in a section (or the C/attack + card
   * representation which will take the same space). The remaining space to the left is for the commentary"). An Epic
   * game has three slots, a standard game one; each slot is two cards wide. A Counter-Attack shows itself and, beside it,
   * the card it copied in greyscale. A standard game with no card in play shows the last card played, greyed. Returns
   * the width the slots take, which is the same all game, so the log beside them keeps its width.
   */
  /** The left column (Mark, 29 Nov 2026: "the entire thing needs to go to the left section. Also - the side info needs to
   *  be 4x bigger and probably over two lines"): each army's panel, the top army's at the top and the bottom army's at
   *  the foot, large and on two lines (the army and its commander; the player and whose turn it is), its Victory Banners
   *  in two rows; between them the battle, its year and its armies, and the GMT box it comes from. */
  /** The left column waits until the opening titles have cleared (Mark, 29 Nov 2026: "do not display all the left most
   *  details until the intro screen clears - display the left side just after that"): hidden under the titles and the
   *  battlefield tour, then faded in over the battle's first second. */
  boolean hideSide, fadeSideIn; long sideFadeFrom = -1;
  /** The opening and the tour: the column holds the battle's panel alone, the game and scenario details up from the
   *  film's first frame (core "Battle film opening: the game and scenario details at once"; Mark, 6 Dec 2026: "in videos,
   *  the game and scenario details (e.g. as shown) should fade in immediately"); the armies' panels come as the titles go. */
  boolean battleOnly;
  /** The battle's panel, where the armies' panels leave it (set as the column is drawn): the titles and the tour leave
   *  it as it is. */
  Rectangle battleRect;
  static final long SIDE_FADE_MS = 1000;
  void paintSideBars(Graphics2D g0) {
    BoardCanvas b = p.board; Game g = b.g(); if (g == null) return;
    double u = h / 1080.0; int m = (int) Math.round(10 * u);
    int colW = (int) Math.floor(homeOx) - 2 * m; if (colW < 120) return;
    Graphics2D gr = (Graphics2D) g0.create();
    gr.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    gr.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    gr.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    ccue.engine.Side near = b.flipped ? ccue.engine.Side.TOP : ccue.engine.Side.BOTTOM;   // the side at the foot of the screen
    int bottomOfCol = h - cap - m;
    int topH = armyPanel(gr, g, near.other(), m, top + m / 2, colW, battleOnly, false);
    int botH = armyPanel(gr, g, near, m, 0, colW, true, true);
    int y1 = bottomOfCol - botH;
    if (!battleOnly) armyPanel(gr, g, near, m, y1, colW, false, true);
    // the battle between them
    int midTop = top + m / 2 + topH + 2 * m, midBot = y1 - 2 * m;
    battleRect = new Rectangle(0, midTop - m, (int) Math.floor(homeOx), Math.max(0, midBot - midTop + 2 * m));
    battlePanel(gr, g, m, midTop, colW, midBot - midTop);
    gr.dispose();
  }
  /** Banner slots at the side, in frame coordinates, for a film's flying banners: side -> slots; and each side's emblem. */
  final Map<ccue.engine.Side, List<Rectangle>> sideSlots = new EnumMap<>(ccue.engine.Side.class);
  Map<ccue.engine.Side, String> filmPlayers;
  final Map<ccue.engine.Side, BufferedImage> sideEmblems = new EnumMap<>(ccue.engine.Side.class);
  /** One army's panel at (x, y), colW wide; returns its height ({@code measure}: only that). */
  int armyPanel(Graphics2D gr, Game g, ccue.engine.Side s, int x, int y, int colW, boolean measure, boolean mirror) {
    double u = h / 1080.0; int pad = (int) Math.round(14 * u);
    Color sc = p.board.sideColor(s);
    boolean active = g.active() == s && g.phase() != Game.Phase.OVER && g.historySize() > 0;
    Font nameF = new Font(Font.SERIF, Font.BOLD, (int) Math.round(40 * u)), subF = new Font(Font.SANS_SERIF, Font.PLAIN, (int) Math.round(24 * u)), labF = new Font(Font.SANS_SERIF, Font.BOLD, (int) Math.round(17 * u));
    int icon = (int) Math.round(66 * u);
    String cmd = g.scenario.commander.get(s);
    String army = I18n.side(g, s), who = cmd != null && !cmd.trim().isEmpty() && !cmd.equalsIgnoreCase("unknown") ? cmd : null;
    if (filmPlayers == null) filmPlayers = players(g);
    String pl = filmPlayers.get(s); if (pl == null || pl.isEmpty()) pl = p.c.playerName(s);
    String status = active ? I18n.t("ui.panel.toPlay", GamePanel.phaseText(g)) : I18n.t("ui.panel.waiting");
    // the army and, under its name, its historical leader beside the badge; who played it across the panel below (Mark,
    // 29 Nov 2026: "put the leader under the army name"); each line keeps the side panels' rule: the type shrinks to a
    // stated size, then the text ends in an ellipsis, never wraps ("i do not want wrapping")
    String line1 = army;
    // the army's Command cards as on the side bar: a card back and its number, at the panel's top right (core CountIcons.film,
    // v0.133.0, standard "Side bar counts as icons": the same in films); Epic and growing hands with their maximum
    Integer grow = g.scenario.handGrow.get(s);
    String cnt = g.armyCommand(s) + (g.board.isEpic() || grow != null ? "/" + (g.board.isEpic() || grow == null ? g.commandNow(s) : Math.max(grow, g.commandNow(s))) : "");
    int cih = (int) Math.round(44 * u), ciw = (int) Math.round(cih / 1.4);
    Font cntF = new Font(Font.SANS_SERIF, Font.BOLD, (int) Math.round(24 * u)); FontMetrics cfm = gr.getFontMetrics(cntF);
    int cntW = ccue.ui.CountIcons.film(gr, null, cnt, 0, 0, cih, ciw, cih, (int) Math.round(5 * u), Color.WHITE, null, cfm, true);
    int textW = colW - 2 * pad - icon - pad - cntW - pad, fullW = colW - 2 * pad;
    if (who != null) who = who.replaceAll("\\s*/\\s*", " / ").trim();
    Font fw = who == null ? null : fitFont(gr, new Font(Font.SANS_SERIF, Font.BOLD, subF.getSize()), who, textW, (int) Math.round(17 * u));
    FontMetrics mw = fw == null ? null : gr.getFontMetrics(fw);
    // the army's name a little smaller with a leader under it, so the two lines stand beside the badge
    Font f1 = fitFont(gr, who == null ? nameF : nameF.deriveFont((float) Math.round(32 * u)), line1, textW, subF.getSize());
    line1 = ellipsize(line1, gr.getFontMetrics(f1), textW);
    if (who != null) who = ellipsize(who, mw, textW);
    String plLine = pl == null || pl.trim().isEmpty() ? null : I18n.t("ui.film.playedBy", pl.trim());
    Font f2 = plLine == null ? null : fitFont(gr, subF, plLine, fullW, (int) Math.round(18 * u));
    FontMetrics mp = f2 == null ? null : gr.getFontMetrics(f2);
    if (plLine != null) plLine = ellipsize(plLine, mp, fullW);
    int whoH = who == null ? 0 : mw.getHeight(), plH = plLine == null ? 0 : mp.getHeight();
    int lg = (int) Math.round(6 * u);
    int need = g.bannersNeeded(s), per = Math.max(1, (Math.min(need, 16) + 1) / 2), gap = (int) Math.round(6 * u);
    int slot = Math.min((int) Math.round(52 * u), (colW - 2 * pad - (per - 1) * gap) / per), rows = need <= 0 ? 0 : (Math.min(need, 16) + per - 1) / per;
    FontMetrics m1 = gr.getFontMetrics(f1), ml = gr.getFontMetrics(labF);
    int head = Math.max(icon, m1.getHeight() + whoH) + (plH > 0 ? lg + plH : 0);
    int rowsH = rows * slot + Math.max(0, rows - 1) * gap, ph = pad + head + pad + ml.getHeight() + rowsH + pad;
    // the bottom army's panel mirrors the top one's (Mark, 29 Nov 2026): its banners first, filling from the bottom row,
    // then their count, then the army and its people at the foot, next to the army's own edge of the battlefield
    int headY = mirror ? y + pad + rowsH + ml.getHeight() + pad : y + pad, ly = mirror ? y + pad + rowsH : y + pad + head + pad, sy = mirror ? y + pad : ly + ml.getHeight();
    if (measure) return ph;
    java.awt.geom.RoundRectangle2D box = new java.awt.geom.RoundRectangle2D.Double(x, y, colW, ph, 16 * u, 16 * u);
    gr.setPaint(new GradientPaint(0, y, sc.darker(), 0, y + ph, sc)); gr.fill(box);
    gr.setStroke(new BasicStroke((float) (active ? 4 * u : 1.5 * u))); gr.setColor(active ? AboutTitle.GOLD : new Color(0, 0, 0, 120)); gr.draw(box);
    BufferedImage label = BoardCanvas.armyLabel(g, s);
    int top1 = Math.max(icon, m1.getHeight() + whoH);
    if (label != null) gr.drawImage(label, x + pad, headY + (top1 - icon) / 2, icon, icon, null);
    int tx = x + pad + icon + pad, ty = headY + (top1 - m1.getHeight() - whoH) / 2;
    gr.setFont(f1); gr.setColor(Color.WHITE); gr.drawString(line1, tx, ty + m1.getAscent());
    if (who != null) { gr.setFont(fw); gr.setColor(new Color(255, 226, 140)); gr.drawString(who, tx, ty + m1.getHeight() + mw.getAscent()); }
    { BufferedImage back = CardFaces.back(), sc2 = null;
      if (back != null) { sc2 = new BufferedImage(ciw, cih, BufferedImage.TYPE_INT_ARGB); Graphics2D bg = sc2.createGraphics(); bg.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC); bg.drawImage(back, 0, 0, ciw, cih, null); bg.dispose(); }
      ccue.ui.CountIcons.film(gr, sc2, cnt, x + colW - pad - cntW, headY + (top1 - cih) / 2, cih, ciw, cih, (int) Math.round(5 * u), Color.WHITE, new Color(0x7a2a1a), cfm, false); }
    int wy = headY + top1 + lg;
    if (plLine != null) { gr.setFont(f2); gr.setColor(new Color(255, 255, 255, 220)); gr.drawString(plLine, x + pad, wy + mp.getAscent()); }
    // the Victory Banners: the count, then the slots in two rows, a banner in each one won (one still flying is not counted)
    int flying = 0; long nowF = Clock.now(); for (Object[] f : flights) if (f[0] == s && nowF < (Long) f[2] + FLY_MS) flying++;
    int have = Math.max(0, g.banners(s) - flying);
    gr.setFont(labF); gr.setColor(Color.WHITE);
    String bl = !g.bannerWin(s) ? I18n.t("ui.panel.objectiveOnly") : I18n.t("ui.panel.victoryBanners", have, need);
    gr.drawString(bl, x + pad, ly + ml.getAscent());
    Font sf = labF.deriveFont(Font.ITALIC); gr.setFont(sf); FontMetrics ms = gr.getFontMetrics(sf);
    if (ms.stringWidth(status) + ml.stringWidth(bl) + 3 * pad < colW) { gr.setColor(active ? new Color(255, 226, 140) : new Color(255, 255, 255, 190)); gr.drawString(status, x + colW - pad - ms.stringWidth(status), ly + ml.getAscent()); }
    BufferedImage emb = BoardCanvas.sideEmblem(g, s); sideEmblems.put(s, emb);
    List<Rectangle> slots = new ArrayList<>();
    for (int i = 0; i < Math.min(need, 16); i++) {
      int r = mirror ? rows - 1 - i / per : i / per, c = i % per;
      Rectangle rc = new Rectangle(x + pad + c * (slot + gap), sy + r * (slot + gap), slot, slot); slots.add(rc);
      if (i < have && emb != null) gr.drawImage(emb, rc.x, rc.y, rc.width, rc.height, null);
      else { gr.setColor(new Color(255, 255, 255, 90)); gr.setStroke(new BasicStroke((float) (1.5 * u), BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 1, new float[] { (float) (5 * u), (float) (4 * u) }, 0)); gr.drawRect(rc.x, rc.y, rc.width - 1, rc.height - 1); }
    }
    sideSlots.put(s, slots);
    return ph;
  }
  /** A battle's name for the side column and its shorter forms, longest first: always without "Battle of", then without a bracketed note,
   *  before a colon or dash ("Thermopylae - Middle Gate": "Thermopylae"), without a part number. */
  static List<String> battleNames(String n) {
    LinkedHashSet<String> out = new LinkedHashSet<>(); String c = n.trim();   // the filler always goes (Mark, 29 Nov 2026: "always drop the filler")
    c = c.replaceFirst("(?i)^(the\\s+)?(battle|battles)\\s+(of|at|on|for)\\s+(the\\s+)?", "").replaceFirst("(?i)^the\\s+", "").trim(); out.add(cap1(c));
    c = c.replaceAll("\\s*\\([^)]*\\)", "").trim(); out.add(cap1(c));
    c = c.split("\\s*(:|\\s[-–—]\\s)")[0].trim(); out.add(cap1(c));
    c = c.replaceFirst("(?i)^(.*?\\s(pt|p|part)\\s*\\d+)\\s.*$", "$1").trim(); out.add(cap1(c));
    c = c.replaceFirst("(?i)\\s+(pt|p|part)\\s*\\d+$", "").trim(); out.add(cap1(c));
    c = c.replaceFirst("(?i)^deluxe\\s+", "").trim(); out.add(cap1(c));
    out.remove(""); return new ArrayList<>(out);
  }
  static String cap1(String t) { return t.isEmpty() ? t : Character.toUpperCase(t.charAt(0)) + t.substring(1); }
  /** {@code t} cut to {@code w} pixels with an ellipsis (whole when it fits). */
  static String ellipsize(String t, FontMetrics fm, int w) {
    if (fm.stringWidth(t) <= w) return t;
    String e = "…"; int n = t.length();
    while (n > 0 && fm.stringWidth(t.substring(0, n).trim() + e) > w) n--;
    return n == 0 ? e : t.substring(0, n).trim() + e;
  }
  /** Pieces sharing one line, joined by {@code sep}: a piece shorter than its fair share keeps its whole text and
   *  leaves the rest to the others; a longer one is cut to its share with an ellipsis. */
  static String fairShare(String[] parts, String sep, FontMetrics fm, int w) {
    String all = String.join(sep, parts);
    if (parts.length < 2 || fm.stringWidth(all) <= w) return parts.length == 1 ? ellipsize(parts[0], fm, w) : all;
    int room = w - fm.stringWidth(sep) * (parts.length - 1);
    int[] want = new int[parts.length]; for (int i = 0; i < parts.length; i++) want[i] = fm.stringWidth(parts[i]);
    int[] give = new int[parts.length]; boolean[] done = new boolean[parts.length]; int left = room, open = parts.length;
    for (boolean changed = true; changed && open > 0; ) {   // the short ones first take what they need
      changed = false; int share = left / open;
      for (int i = 0; i < parts.length; i++) if (!done[i] && want[i] <= share) { give[i] = want[i]; done[i] = true; left -= want[i]; open--; changed = true; }
    }
    for (int i = 0; i < parts.length; i++) if (!done[i]) give[i] = left / Math.max(1, open);
    StringBuilder b = new StringBuilder();
    for (int i = 0; i < parts.length; i++) { if (i > 0) b.append(sep); b.append(ellipsize(parts[i], fm, give[i])); }
    return b.toString();
  }
  static Font fitFont(Graphics2D gr, Font f, String t, int w, int min) {
    Font c = f; while (c.getSize() > min && gr.getFontMetrics(c).stringWidth(t) > w) c = c.deriveFont((float) (c.getSize() - 1)); return c;
  }
  /** The battle in the left column: its name and its year (wrapped, never cut; the armies are in their panels: Mark, 29 Nov 2026), and the GMT box below. */
  void battlePanel(Graphics2D gr, Game g, int x, int y, int colW, int room) {
    if (room < 60) return;
    double u = h / 1080.0; Scenario sc = g.scenario;
    Font nf = new Font(Font.SERIF, Font.BOLD, (int) Math.round(46 * u)), df = new Font(Font.SERIF, Font.BOLD, (int) Math.round(30 * u));
    List<Object[]> lines = new ArrayList<>();   // {text, font, colour}
    String name = sc.name == null || sc.name.isEmpty() ? sc.code : sc.name;
    // the name shrinks to fit, no smaller than the year below it; still too long, the most telling part of it on one line,
    // never wrapped (Mark, 29 Nov 2026: "no wrap. just use the most sensible part of the name and obviously exclude any
    // non-information like 'Battle of...'"); "…" only when no part of it fits
    Font nfit = null; String shown = null;
    for (String cand : battleNames(name)) { Font fc = fitFont(gr, nf, cand, colW, df.getSize()); if (gr.getFontMetrics(fc).stringWidth(cand) <= colW) { nfit = fc; shown = cand; break; } }
    if (shown == null) { List<String> c = battleNames(name); nfit = nf.deriveFont((float) df.getSize()); shown = ellipsize(c.get(c.size() - 1), gr.getFontMetrics(nfit), colW); }
    List<String> nl2 = Collections.singletonList(shown);
    for (String l : nl2) lines.add(new Object[] { l, nfit, new Color(232, 196, 92) });
    if (sc.date != null && !sc.date.isEmpty()) for (String l : wrap(sc.date, gr.getFontMetrics(df), colW)) lines.add(new Object[] { l, df, new Color(238, 232, 220) });
    int textH = 0; for (Object[] l : lines) textH += gr.getFontMetrics((Font) l[1]).getHeight();
    Boxes.Box bx = Boxes.of(sc); BufferedImage cover = bx == null ? null : bx.cover();
    int gapB = (int) Math.round(18 * u), bw = 0, bh = 0;
    if (cover != null) {
      bh = room - textH - gapB; bw = (int) Math.round(bh * cover.getWidth() / (double) cover.getHeight());
      if (bw > colW * 0.78) { bw = (int) Math.round(colW * 0.78); bh = (int) Math.round(bw * cover.getHeight() / (double) cover.getWidth()); }
      if (bh < 80 * u) { bw = 0; bh = 0; }
    }
    int total = textH + (bh > 0 ? gapB + bh : 0), yy = y + Math.max(0, (room - total) / 2), cx = x + colW / 2;
    for (Object[] l : lines) {
      Font f = (Font) l[1]; FontMetrics fm = gr.getFontMetrics(f); String t = (String) l[0]; int tw = fm.stringWidth(t);
      gr.setFont(f); gr.setColor(new Color(0, 0, 0, 170)); gr.drawString(t, cx - tw / 2 + 2, yy + fm.getAscent() + 2);
      gr.setColor((Color) l[2]); gr.drawString(t, cx - tw / 2, yy + fm.getAscent()); yy += fm.getHeight();
    }
    if (bh > 0) {
      yy += gapB; int bx0 = cx - bw / 2;
      gr.setColor(new Color(0, 0, 0, 120)); gr.fillRect(bx0 + 6, yy + 8, bw, bh);
      gr.drawImage(sharp(cover, bw, bh), bx0, yy, null);
    }
  }
  // ---------------------------------------------------------------- the card in play over an interlude
  // As an interlude (a stretch left out, told by its scrolling story) starts, the last card played fades away and no card
  // shows while it runs. When the film picks up part way through a turn, the card in play fades in as the story names it;
  // when it picks up on a new turn, the card comes in as it is played, as the interlude fades (Mark, 29 Nov 2026).
  static final int CARD_FADE_MS = 700;
  boolean cardHold; long cardOutAt, cardInAt = Long.MAX_VALUE;
  List<List<BufferedImage>> cardOut = Collections.emptyList(), lastSlots = Collections.emptyList(); boolean cardOutGrey, lastGrey;
  /** An interlude begins: the cards last shown fade out; the card in play comes back at {@code inAt} (film clock), or
   *  when the film picks up again (Long.MAX_VALUE: interludeEnds). */
  void interludeStarts(long inAt) { noteText = null; powText = null; cardHold = true; cardOutAt = Clock.now(); cardOut = lastSlots; cardOutGrey = lastGrey; cardInAt = inAt; }
  /** The film picks up again: a card not yet back comes in now, or as soon as it is played. */
  void interludeEnds() { if (cardHold && cardInAt > Clock.now()) cardInAt = Clock.now(); }
  /** What the card area shows now: {slots, grey?, alpha}, or null for nothing. {@code inPlay}: a card is in play. */
  Object[] cardsNow(List<List<BufferedImage>> slots, boolean grey, boolean inPlay) {
    if (!cardHold) { lastSlots = slots; lastGrey = grey; return new Object[] { slots, grey, 1f }; }
    long now = Clock.now();
    if (now < cardOutAt + CARD_FADE_MS) return cardOutGrey ? null : new Object[] { cardOut, cardOutGrey, 1f - (now - cardOutAt) / (float) CARD_FADE_MS };   // the faded last card goes at once: never shown in an interlude (Mark, 1 Dec 2026: "it IS confusing")
    if (now < cardInAt) return null;
    if (!inPlay) { cardInAt = now; return null; }   // a new turn: nothing until its card is played, then it fades in
    float a = Math.min(1f, (now - cardInAt) / (float) CARD_FADE_MS);
    if (a >= 1f) { cardHold = false; lastSlots = slots; lastGrey = grey; }
    return new Object[] { slots, grey, a };
  }
  /** When paragraph {@code k} of the story now showing comes into view in the strip (film clock), as paintTale rolls it. */
  long taleParaAt(int k) {
    FontMetrics fm = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB).createGraphics().getFontMetrics(taleFont());
    double u = h / 1080.0; int pad = talePad(), gapP = (int) Math.round(12 * u);
    layout(); int cy = h - cap, y = cy + (int) Math.round(6 * u), ph = h - y - (int) Math.round(8 * u), inside = ph - pad;
    List<List<String>> paras = taleLines(tale); int off = 0;
    for (int i = 0; i < k && i < paras.size(); i++) off += paras.get(i).size() * fm.getHeight() + gapP;
    double travel = taleTextH(tale, fm) + inside - fm.getHeight();
    return taleFrom + (long) (Math.max(0, Math.min(1, off / travel)) * (taleUntil - taleFrom));
  }
  /** Where the card in play stands at the side: {x, y, width, height} of one card, right of the battlefield, at the top
   *  when the top army is on turn, at the foot when the bottom army is. */
  int[] sideCardBox() {
    BoardCanvas b = p.board; double u = h / 1080.0; int m = (int) Math.round(12 * u);
    int x0 = (int) Math.ceil(homeRight) + m, colW = w - x0 - m;
    BufferedImage ref = CardFaces.back(); double aspect = ref == null ? 400 / 585.0 : ref.getWidth() / (double) ref.getHeight();
    boolean two = g0() != null && g0().played() == Card.COUNTER_ATTACK && g0().effectiveCard() != null && g0().effectiveCard() != Card.COUNTER_ATTACK;   // a Counter-Attack and the card it copies
    int cw = (int) Math.round(Math.max(40, two ? colW / 1.4 : colW)), ch = (int) Math.round(cw / aspect);
    int maxH = (int) Math.round((h - cap - top) * 0.46); if (ch > maxH) { ch = maxH; cw = (int) Math.round(ch * aspect); }
    Game g = b.g(); ccue.engine.Side on = g == null ? ccue.engine.Side.BOTTOM : g.active();
    boolean upper = (on == ccue.engine.Side.TOP) != b.flipped;
    int y = upper ? top + m : h - cap - m - ch;
    return new int[] { x0, y, cw, ch };
  }
  Game g0() { return p.board.g(); }
  void paintSideCard(Graphics2D gr, int[] box) {
    Game g = p.board.g(); if (g == null) return;
    List<BufferedImage> cards = new ArrayList<>(); boolean faded = false;
    Card pl = g.played(), shown = pl;
    if (pl == null && !g.discardPile().isEmpty() && !inSummary && !cardHold) { shown = g.discardPile().get(g.discardPile().size() - 1); faded = true; }   // never in an interlude or summary (Mark, 1 Dec 2026)
    if (shown != null) {
      BufferedImage f0 = CardFaces.image(shown); if (f0 != null) cards.add(f0);
      if (pl == Card.COUNTER_ATTACK && g.effectiveCard() != null && g.effectiveCard() != Card.COUNTER_ATTACK) { BufferedImage c = CardFaces.image(g.effectiveCard()); if (c != null) cards.add(CardFaces.grey(c)); }
    }
    Object[] now = cardsNow(cards.isEmpty() ? Collections.emptyList() : Collections.singletonList(cards), faded, pl != null);
    if (now == null) return;
    @SuppressWarnings("unchecked") List<List<BufferedImage>> sl = (List<List<BufferedImage>>) now[0];
    if (sl.isEmpty()) return;
    cards = sl.get(0); faded = (Boolean) now[1]; float alpha = (Float) now[2];
    int cw = box[2], chh = box[3], step = (int) Math.round(cw * 0.4), x = box[0];
    Composite was = gr.getComposite();
    if (faded || alpha < 1f) gr.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (faded ? 0.55f : 1f) * alpha));
    for (BufferedImage f : cards) {
      int fh = (int) Math.round(cw * f.getHeight() / (double) f.getWidth()); if (fh > chh) fh = chh;
      int fy = box[1] + (chh - fh) / 2 + (x > box[0] ? (int) Math.round(chh * 0.08) * (box[1] > top + 20 ? -1 : 1) : 0);
      if (x > box[0]) { gr.setColor(new Color(0, 0, 0, 110)); gr.fillRoundRect(x - 5, fy + 3, cw, fh, 10, 10); }
      gr.drawImage(sharp(faded ? greyOf(f) : f, cw, fh), x, fy, null);
      x += step;
    }
    gr.setComposite(was);
  }
  private float cardsAlpha = 1f;
  /** A quiet run is showing (turns told in summary): no faded last card, which would be the summarised turn's (Mark, 1 Dec 2026). */
  boolean inSummary;
  int paintCards(Graphics2D gr, int cy) {
    Game g = p.board.g(); boolean epic = g != null && g.epic != null;
    List<List<BufferedImage>> slots = new ArrayList<>(); List<Boolean> greyed = new ArrayList<>(); boolean faded = false;
    if (epic) {
      List<Epic.Issue> order = new ArrayList<>(g.epic.issues);   // in the order of their headings across the battlefield
      order.sort(Comparator.comparingDouble(is -> issueX(g, is)));
      for (Epic.Issue is : order) {
        List<BufferedImage> cards = new ArrayList<>(); List<Boolean> gs = new ArrayList<>();
        BufferedImage f = CardFaces.image(is.card); if (f != null) cards.add(f);
        if (is.card == Card.COUNTER_ATTACK && is.eff != null && is.eff != Card.COUNTER_ATTACK) { BufferedImage c = CardFaces.image(is.eff); if (c != null) cards.add(CardFaces.grey(c)); }
        if (!cards.isEmpty()) slots.add(cards);
      }
    } else if (g != null) {
      Card pl = g.played(); Card shown = pl;
      if (pl == null && !g.discardPile().isEmpty() && !inSummary && !cardHold) { shown = g.discardPile().get(g.discardPile().size() - 1); faded = true; }
      if (shown != null) {
        List<BufferedImage> cards = new ArrayList<>(); BufferedImage f = CardFaces.image(shown); if (f != null) cards.add(f);
        if (pl == Card.COUNTER_ATTACK && g.effectiveCard() != null && g.effectiveCard() != Card.COUNTER_ATTACK) { BufferedImage c = CardFaces.image(g.effectiveCard()); if (c != null) cards.add(CardFaces.grey(c)); }
        if (!cards.isEmpty()) slots.add(cards);
      }
    }
    { Object[] now = cardsNow(slots, faded, epic ? !g.epic.issues.isEmpty() : g != null && g.played() != null);
      @SuppressWarnings("unchecked") List<List<BufferedImage>> sl = now == null ? Collections.emptyList() : (List<List<BufferedImage>>) now[0];
      slots = sl; faded = now != null && (Boolean) now[1]; cardsAlpha = now == null ? 1f : (Float) now[2]; }
    int nSlots = epic ? 3 : 1, pad = 10, inner = 6, gap = 14;
    BufferedImage ref = CardFaces.back(); double aspect = ref == null ? 400 / 585.0 : ref.getWidth() / (double) ref.getHeight();
    // each slot a card and a half wide: a second card (two in a section, or the card a Counter-Attack copied) lies over
    // the first's right side, so the cards can be larger and the text beside them wider (Mark, 23 Nov 2026)
    int chh = Math.min(cap - 2 * pad, CARD_H), cw = (int) Math.round(chh * aspect), step = (int) Math.round(cw * 0.6), slotW = cw + step;
    int right = (int) Math.round(h * 0.03);   // a margin at the frame's right edge (Mark, 28 Nov 2026: "the card played is a bit close to the right, leave a margin"); the slot keeps room for a Counter-Attack's copy
    int areaW = nSlots * slotW + (nSlots - 1) * gap + 2 * pad + right;
    gr.setColor(GamePanel.DARK); gr.fillRect(w - areaW, cy, areaW, cap);
    Composite was = gr.getComposite();
    if (faded || cardsAlpha < 1f) gr.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (faded ? 0.55f : 1f) * cardsAlpha));
    for (int i = 0; i < slots.size() && i < nSlots; i++) {
      List<BufferedImage> cards = slots.get(i);
      int sx = w - areaW + pad + i * (slotW + gap);
      int used = cw + (cards.size() - 1) * step, x = sx + slotW - used;   // the slot fills from its right
      for (BufferedImage f : cards) {
        int fh = (int) Math.round(cw * f.getHeight() / (double) f.getWidth()); if (fh > chh) fh = chh;
        int fy = cy + (cap - fh) / 2;
        if (x > sx + slotW - used) { gr.setColor(new Color(0, 0, 0, 110)); gr.fillRoundRect(x - 5, fy + 3, cw, fh, 10, 10); }   // its shadow on the card below
        gr.drawImage(sharp(faded ? greyOf(f) : f, cw, fh), x, fy, null);
        x += step;
      }
    }
    gr.setComposite(was);
    return areaW;
  }
  /** How far left on screen a card's sections begin (an Army card: the whole width). */
  double issueX(Game g, Epic.Issue is) {
    if (is.army || is.secs.isEmpty()) return -1;
    double lo = Double.MAX_VALUE;
    for (Board.Flank f : is.secs) { double[] r = p.board.sectionRange(BoardCanvas.sectionFor(f, g.active())); lo = Math.min(lo, Math.min(r[0], r[1])); }
    return lo;
  }
  private final Map<String, BufferedImage> sharpCache = new HashMap<>();
  private final Map<BufferedImage, BufferedImage> greyCache = new IdentityHashMap<>();
  BufferedImage greyOf(BufferedImage f) { return greyCache.computeIfAbsent(f, CardFaces::grey); }
  /** The art scaled down in halves and then bicubic to its size: crisp, not the blocky one-step reduction. */
  static BufferedImage scaled(BufferedImage cur, int cw, int ch) {
    BufferedImage nx = new BufferedImage(cw, ch, BufferedImage.TYPE_INT_ARGB);
    Graphics2D g2 = nx.createGraphics();
    g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
    g2.drawImage(cur, 0, 0, cw, ch, null); g2.dispose(); return nx;
  }
  BufferedImage sharp(BufferedImage src, int tw, int th) {
    return sharpCache.computeIfAbsent(System.identityHashCode(src) + ":" + tw + "x" + th, k -> {
      BufferedImage cur = src;
      while (cur.getWidth() / 2 >= tw && cur.getHeight() / 2 >= th) cur = scaled(cur, cur.getWidth() / 2, cur.getHeight() / 2);
      if (cur.getWidth() != tw || cur.getHeight() != th) cur = scaled(cur, tw, th);
      return cur;
    });
  }
  static void paint(Graphics2D g, JComponent c, int x, int y, int cw, int ch) {
    c.setSize(cw, ch); c.doLayout(); Standalone.layout(c);
    Graphics2D sub = (Graphics2D) g.create(x, y, cw, ch); c.printAll(sub); sub.dispose();
  }
  static List<String> wrap(String text, FontMetrics fm, int width) {
    List<String> out = new ArrayList<>(); StringBuilder line = new StringBuilder();
    for (String word : text.split(" ")) {
      if (line.length() > 0 && fm.stringWidth(line + " " + word) > width) { out.add(line.toString()); line.setLength(0); }
      if (line.length() > 0) line.append(' ');
      line.append(word);
    }
    if (line.length() > 0) out.add(line.toString());
    return out;
  }

  /** Seconds a step's result stays on screen once its animation has played: long enough to read, short for a plain
   *  move (Mark, 22 Nov 2026: "good to miss out the delays, but the action sequences need to be shown in full"). */
  double hold(Action a, int newRolls, int newLines, double played) { return hold(a, newRolls, newLines, played, 0); }
  /** As above, with the number of words the step adds to the text panel: time to read them (Mark, 23 Nov 2026: "so that
   *  readers always have time to read it"), about four words a second, less for a move (the board shows it). */
  double hold(Action a, int newRolls, int newLines, double played, int words) {
    double t;
    if (newRolls > 0) t = 0.8;
    else if (a.type == Action.Type.MOVE || a.type == Action.Type.ORDER) t = 0.25;
    else t = 0.5;
    // the words stay on screen while the next step plays, so the picture is held only part of their reading time (Mark,
    // 25 Nov 2026: "lots of stoppages"; the holds were up to 5 s of a still picture)
    double read = a.type == Action.Type.MOVE ? Math.min(1.0, words * 0.06) : Math.min(newRolls > 0 ? 2.6 : 1.6, words * 0.15);
    return Math.max(t, Math.max(Math.min(1.8, 0.3 * newLines), read) - played) * speed;
  }
  /**
   * A step's lines of the battle log, for the text panel: the units ordered summed up by kind ("Persian orders 5 Medium
   * Infantry units and 1 Immortals unit."), and after a roll that went unusually well or badly a line saying so (Mark,
   * 23 Nov 2026: "Highlight lucky/unlucky rolls during the game, in the text log").
   */
  static List<String> captionLines(Game g, int lines0, int rolls0) {
    List<String> out = new ArrayList<>(); List<String> ordered = new ArrayList<>(); int at = -1;
    for (int k = lines0; k < g.logMsgs().size(); k++) {
      ccue.engine.Msg m = g.logMsgs().get(k);
      String line = Text.EN.render(g, m).replaceAll("\\s+", " ").trim();
      if (line.isEmpty()) continue;
      if ("log.ordered".equals(m.key) && m.args.length > 0) {
        if (at < 0) at = out.size();
        ordered.add(Text.EN.render(g, ccue.engine.Msg.of("log.ordered", m.args)).replaceAll("\\s+", " ").trim().replaceAll("\\s+is ordered\\.?$", ""));
        continue;
      }
      if ("log.orderedWith".equals(m.key) && m.args.length > 1) {   // a leader ordered with his unit
        if (at < 0) at = out.size();
        ordered.add(line.replaceAll("\\s+is ordered with\\s+", " with ").replaceAll("\\.$", ""));
        continue;
      }
      out.add(line);
    }
    if (!ordered.isEmpty()) out.add(at, ordered.size() < 3 ? String.join(" ", ordersEach(ordered)) : orderSummary(g, ordered));
    for (int r = rolls0; r < g.rolls.size(); r++) { String l = luck(g, g.rolls.get(r)); if (l != null) out.add(l); }
    return out;
  }
  static List<String> ordersEach(List<String> units) { List<String> l = new ArrayList<>(); for (String u : units) l.add(u + " is ordered."); return l; }
  /** "Persian: Darius, 5 Medium Infantry units and 1 Immortals unit ordered." from the units' names ("Persian Medium Infantry unit"). */
  static String orderSummary(Game g, List<String> units) {
    String army = null; int best = 0;
    for (ccue.engine.Side s : ccue.engine.Side.values()) {
      String n = I18n.side(g, s); int c = 0;
      for (String u : units) if (u.startsWith(n + " ") || u.contains("(" + n + " ")) c++;
      if (c > best) { best = c; army = n; }
    }
    List<String> named = new ArrayList<>(); Map<String, Integer> kinds = new LinkedHashMap<>();
    for (String u : units) {
      int br = u.indexOf(" (");
      if (br > 0) { kinds.merge(u.substring(0, br), 1, Integer::sum); continue; }   // "Companions (Macedonian Medium Cavalry unit)"
      String k = u.replaceAll("\\s+unit$", "");
      if (army != null && k.startsWith(army + " ")) kinds.merge(k.substring(army.length() + 1), 1, Integer::sum);
      else if (army != null) named.add(k);                                          // a leader: "Alexander unit"
      else kinds.merge(k, 1, Integer::sum);
    }
    List<String> parts = new ArrayList<>(named);
    for (Map.Entry<String, Integer> e : kinds.entrySet()) parts.add(e.getValue() + " " + e.getKey() + (e.getValue() == 1 ? " unit" : " units"));
    String list = parts.size() == 1 ? parts.get(0) : String.join(", ", parts.subList(0, parts.size() - 1)) + " and " + parts.get(parts.size() - 1);
    return army == null ? I18n.t("ui.film.ordered", list) : I18n.t("ui.film.armyOrders", army, list);
  }
  /** A line for a roll that went unusually well (a 1 in 12 chance or less of doing as well) or badly (as poor a result
   *  only that often, with at least three dice), marked for the text panel; null for an ordinary roll. */
  static String luck(Game g, Game.Roll r) {
    if (r.hitFaces == null || r.hits < 0 || r.faces.isEmpty()) return null;
    int n = r.faces.size(), hits = r.hits; double p = r.hitFaces.size() / 6.0;
    if (p <= 0 || p >= 1) return null;
    double atLeast = 0, atMost = 0;
    for (int k = 0; k <= n; k++) { double pk = binom(n, k) * Math.pow(p, k) * Math.pow(1 - p, n - k); if (k >= hits) atLeast += pk; if (k <= hits) atMost += pk; }
    String who = I18n.side(g, r.side);
    if (hits >= 2 && atLeast <= 1 / 12.0) return LUCKY + (hits == n ? I18n.t(n == 2 ? "ui.film.luckyBoth" : "ui.film.luckyAll", who, hits, n, Math.round(1 / atLeast)) : I18n.t("ui.film.lucky", who, hits, n, Math.round(1 / atLeast)));   // never the same number twice (Mark, 30 Nov 2026)
    if (n >= 3 && atMost <= 1 / 12.0) return UNLUCKY + I18n.t("ui.film.unlucky", who, hits, n, String.format(Locale.ROOT, "%.1f", n * p));
    return null;
  }
  /**
   * A call on the sound track for a battle roll far out of the ordinary, a 1 in 20 chance or rarer, good or bad (not the
   * leader checks and other rolls, which score no hits); and for I Am Spartacus and Rally dice of which most are flags
   * and crossed swords, which order or rally nothing (Mark, 23 Nov 2026). Heard as the dice settle.
   */
  static void luckSounds(Game g, int rolls0, int cardDice0) {
    int delay = 1300;
    for (int r = rolls0; r < g.rolls.size(); r++, delay += 900) {
      int k = superLuck(g.rolls.get(r));
      if (k != 0) Sounds.play(k > 0 ? "snd_luck_good.wav" : "snd_luck_bad.wav", delay);
    }
    List<Types.Face> cd = g.cardDice();
    if (cardDice0 == 0 && cd.size() >= 2) {
      int useless = 0; for (Types.Face f : cd) if (f == Types.Face.FLAG || f == Types.Face.SWORD) useless++;
      if (useless * 2 > cd.size()) Sounds.play("snd_luck_bad.wav", 1000);
    }
  }
  /** 1: a battle roll at least as good as this comes up 1 time in 20 or less; -1: one as poor (with three dice or more);
   *  0: neither, or not a roll for hits. */
  static int superLuck(Game.Roll r) {
    if (r.hitFaces == null || r.hits < 0 || r.faces.isEmpty()) return 0;
    int n = r.faces.size(); double p = r.hitFaces.size() / 6.0; if (p <= 0 || p >= 1) return 0;
    double atLeast = 0, atMost = 0;
    for (int k = 0; k <= n; k++) { double pk = binom(n, k) * Math.pow(p, k) * Math.pow(1 - p, n - k); if (k >= r.hits) atLeast += pk; if (k <= r.hits) atMost += pk; }
    if (r.hits >= 2 && atLeast <= 0.05) return 1;
    if (n >= 3 && atMost <= 0.05) return -1;
    return 0;
  }
  static double binom(int n, int k) { return ccue.film.Luck.binom(n, k); }
  /** A step's sentences as the strip shows them: one action's plain sentences run on in one paragraph, so the lines are
   *  long, not one short line each (Mark, 2 Dec 2026: "a single panel, but avoiding unnecessarily short lines of text. use
   *  the full line where actions are part of a group"). A lucky, unlucky or slip line keeps a line of its own (its colour). */
  static List<String> runOn(List<String> step) {
    List<String> out = new ArrayList<>(); boolean join = false;
    for (String l : step) {
      boolean plain = l != null && !l.isEmpty() && !l.startsWith(LUCKY) && !l.startsWith(UNLUCKY) && !l.startsWith(SLIP);
      if (plain && join) out.set(out.size() - 1, out.get(out.size() - 1) + " " + l.trim());
      else out.add(l);
      join = plain;
    }
    return out;
  }
  static int words(List<String> caption) { int n = 0; for (String c : caption) n += c.trim().isEmpty() ? 0 : c.trim().split("\\s+").length; return n; }

  /** Frames a second, and the film clock's step. */
  static final int FPS = 25, STEP_MS = 1000 / FPS;
  /** Where the film clock starts. */
  static final long FILM_T0 = 1_000_000_000L;
  /** The longest an action's animation is filmed for (a guard: nothing plays this long). */
  static final int MAX_ANIM_MS = 30_000;

  static String srtTime(double t) { return ccue.film.FilmText.srtTime(t); }

  /** The film's style: CCA's (core ccue.film.FilmStyle.cca(): its own look kept), any part changed with -D. */
  static final ccue.film.FilmStyle STYLE = ccue.film.FilmStyle.cca().withProperties();
  /** ffmpeg on this computer (core ccue.film.Ffmpeg): the one the player pointed to, -Dccaue.ffmpeg, the PATH, the usual places. */
  static final ccue.film.Ffmpeg FFMPEG = new ccue.film.Ffmpeg("ccaue/report", "ccaue.ffmpeg");
  /** ffmpeg is installed (checked once per session). */
  public static boolean available() { return FFMPEG.available(); }
  /** The ffmpeg the player pointed to (kept for every later session); false if it cannot be run. */
  public static boolean use(File f) { return FFMPEG.use(f); }
  /** The ffmpeg found, or null. */
  public static String ffmpegPath() { return ffmpeg(); }
  static String ffmpeg() { return FFMPEG.path(); }

  /** Art and scenarios read from the module file (when filming for a module's own Record video). */
  static void useModule(File vmod) throws IOException {
    java.util.zip.ZipFile z = new java.util.zip.ZipFile(vmod);
    Art.setLoader(n -> { try { java.util.zip.ZipEntry e = z.getEntry("sounds/" + n); if (e == null) e = z.getEntry("art/" + n); if (e == null) e = z.getEntry("images/" + n); return e == null ? null : z.getInputStream(e); } catch (IOException ex) { return null; } });
    Scenarios.setLoader(n -> { try { java.util.zip.ZipEntry e = z.getEntry(n); return e == null ? null : z.getInputStream(e); } catch (IOException ex) { return null; } });
  }

  /** "a-b,c-d": the recorded stretches of the game, by action number (from inclusive, to exclusive); none: all of it. */
  static List<int[]> segments(String spec, int size) {
    List<int[]> l = new ArrayList<>();
    if (spec == null || spec.trim().isEmpty()) { l.add(new int[] { 0, size }); return l; }
    for (String part : spec.split(",")) {
      String[] ab = part.trim().split("-");
      int from = Math.max(0, Math.min(size, Integer.parseInt(ab[0]))), to = ab.length > 1 && !ab[1].isEmpty() ? Math.min(size, Integer.parseInt(ab[1])) : size;
      if (to > from) l.add(new int[] { from, to });
    }
    return l;
  }

  /**
   * java ... ccaue.ui.GameFilm <log or save> <video file, without extension>
   *   -Dccaue.vmod=<module> (art and scenarios from it) or -Dccaue.art=<folder>; -Dsegments=a-b,c-d; -Dw -Dh; -Dfast=1;
   *   -Dscreen=1; -Dkeep=1 keeps the working files; -Dccaue.opts=NAME=1,... the player's display options. Prints "PROGRESS done total" as it goes and "VIDEO <file>" at the end.
   * An .mp4 (H.264 and AAC sound, made by ffmpeg) with the battle log as a subtitle track that is off until turned on. Needs ffmpeg
   * (the module greys out its video items without it, and says how to get it).
   */
  public static void main(String[] a) {
    try { run(a); }
    catch (Throwable t) {   // the cause, not its wrapper (Mark, 22 Nov 2026: "InvocationTargetException" said nothing)
      Throwable c = t; while ((c instanceof java.lang.reflect.InvocationTargetException || c.getClass() == RuntimeException.class) && c.getCause() != null) c = c.getCause();
      StackTraceElement[] st = c.getStackTrace(); String at = "";
      for (StackTraceElement e : st) if (e.getClassName().startsWith("ccaue.") || e.getClassName().startsWith("ccue.")) { at = " at " + e.getClassName().replaceAll(".*\\.", "") + "." + e.getMethodName() + ":" + e.getLineNumber(); break; }
      System.out.println("ERROR " + c + at); t.printStackTrace(System.out); System.exit(1);
    }   // never left hanging (Swing threads)
  }
  /** The game in a log or save, its entries opened as VASSAL nests them (core SavedGame.flat, as CCN reads its logs):
   *  GameLog.read alone leaves the escape on the saved state's entries, so the game's start options ended in a stray
   *  backslash, the deal differed and the replay stopped (Mark, 20 Nov 2026, Issus Game 012: "That card is not in your hand"). */
  public static GameLog read(Path f) throws java.io.IOException {
    List<String> flat = ccue.vlog.SavedGame.flat(GameLog.decode(f));
    seats(flat);
    return GameLog.parse(String.join("\u001b", flat), "CCAUES", "CCAUEA");
  }
  /** Who held each seat ("Top", "Top Left", "Bottom Center"...), filled by read: the game's last seat record and,
   *  for a seat it leaves out, Vassal's player lines (only their name and seat are read). Mark, 25 Nov 2026: the Persian
   *  lead (Riclev) and the six field generals of the 8-player Issus were missing from the credits. */
  static final Map<String, String> SEATS = new LinkedHashMap<>();
  static void seats(List<String> entries) {
    Map<String, String> rec = new LinkedHashMap<>(), roster = new LinkedHashMap<>();
    for (String e : entries) {
      int i = e.indexOf("CCAUEP\t");
      if (i >= 0) {
        rec.clear();
        for (String x : e.substring(i + 7).split("\u0002")) { int k = x.indexOf('\u0001'); if (k > 0 && !x.substring(k + 1).trim().isEmpty()) rec.put(x.substring(0, k).trim(), x.substring(k + 1).trim()); }
      }
      int j = e.indexOf("PLAYER\t");
      if (j >= 0) {
        String[] f = e.substring(j).split("\t"); if (f.length < 4) continue;
        String seat = f[3].trim(); int end = seat.indexOf('\u001b'); if (end >= 0) seat = seat.substring(0, end).trim();
        if (!seat.isEmpty() && !seat.startsWith("<") && !f[2].trim().isEmpty()) roster.put(seat, f[2].trim());
      }
    }
    SEATS.clear(); SEATS.putAll(roster); SEATS.putAll(rec);
  }
  /** A side's seat name as the table names it ("Top", "Bottom"), with a part ("Left", "Center", "Right") or none. */
  static String seat(ccue.engine.Side s, String part) {
    String n = s == ccue.engine.Side.TOP ? "Top" : "Bottom";
    return part == null ? n : n + " " + part;
  }
  /** A side's field generals (its Left, Center and Right seats in a team game), in that order. */
  static List<String> team(ccue.engine.Side s) {
    List<String> out = new ArrayList<>();
    for (String part : new String[] { "Left", "Center", "Right" }) { String n = SEATS.get(seat(s, part)); if (n != null && !out.contains(n)) out.add(n); }
    return out;
  }
  /**
   * A log's actions as the table played them: an action the game refuses that repeats one of the last few it took is
   * dropped, as every copy at the table dropped it when it arrived (Mark's 8-player Issus game, 21 Nov 2026: five actions
   * were sent twice, a second RETREAT among them, and the video stopped at "Choose a battle, or Done."). Any other
   * refusal is left for the caller to report.
   */
  public static List<String> asPlayed(List<String> history, Scenario sc, int[] dropped) {
    Game g = new Game(sc, new Random(0)); List<String> out = new ArrayList<>(); int n = 0;
    for (String h : history) {
      try { g.applyRecorded(Action.decode(h)); out.add(h); }
      catch (RuntimeException e) {
        if (!repeatsRecent(out, h)) throw e;
        n++;
      }
    }
    if (dropped != null && dropped.length > 0) dropped[0] = n;
    return holdRetreats(out, sc);
  }

  /** A v4 PLACE that puts a unit back on the hex its retreat began from: the log's unit never retreated. */
  static boolean placesBack(Action a) {
    if (a == null || a.type != Action.Type.OVERRIDE || a.args.size() < 4 || !"PLACE".equals(a.arg(0)) || !"v4".equals(a.args.get(a.args.size() - 1))) return false;
    String w = a.args.size() > 4 ? a.arg(3) : null;
    return w == null || w.startsWith("why.retreat");
  }
  /**
   * A retreat the classic log's players did not make (the rules have the unit retreat; the log keeps it where it was, and
   * the import puts it back with a rules note): the note is moved to straight after the retreat, so that a film shows the
   * unit staying where it is, as the log does, with the note, never retreating and coming back (Mark, 1 Dec 2026, Raphia,
   * Tony v Mike: "that the unit did not retreat in the logged game? Then don't show the unit having retreated"). Only
   * where the steps between are the end of combat or other corrections, and the game ends the same.
   */
  static List<String> holdRetreats(List<String> hist, Scenario sc) {
    List<String> cur = hist;
    for (int j = 0; j < cur.size(); j++) {
      Action pl; try { pl = Action.decode(cur.get(j)); } catch (RuntimeException e) { continue; }
      if (!placesBack(pl)) continue;
      int id; Board.Hex back; try { id = pl.intArg(1); back = pl.hex(2); } catch (RuntimeException e) { continue; }
      // the unit's retreat: its last log.retreats before j, and where that retreat began
      Game g = new Game(sc, new Random(0)); int last = -1; Board.Hex began = null;
      try {
        for (int k = 0; k < j; k++) {
          int m0 = g.logMsgs().size(); g.applyRecorded(Action.decode(cur.get(k)));
          for (int q = m0; q < g.logMsgs().size(); q++) {
            ccue.engine.Msg m = g.logMsgs().get(q);
            if (m.args.length < 1 || !(m.args[0] instanceof ccue.engine.Msg.P) || ((ccue.engine.Msg.P) m.args[0]).id != id) continue;
            if (m.key.equals("log.mustRetreat")) { began = null; last = -1; }
            else if (m.key.equals("log.retreats") && m.args.length > 1 && m.args[1] instanceof Board.Hex) { if (began == null) began = (Board.Hex) m.args[1]; last = k; }
            else if (m.key.equals("log.moves") || m.key.equals("log.momentum")) { began = null; last = -1; }
          }
        }
      } catch (RuntimeException e) { continue; }
      if (last < 0 || last + 1 >= j || !back.equals(began)) continue;
      boolean between = true;
      for (int k = last + 1; k < j && between; k++) { Action b = Action.decode(cur.get(k)); between = b.type == Action.Type.COMBAT_DONE || b.type == Action.Type.OVERRIDE; }
      if (!between) continue;
      List<String> cand = new ArrayList<>(cur); String moved = cand.remove(j); cand.add(last + 1, moved);
      if (sameEnd(sc, cur, cand)) cur = cand;
    }
    return cur;
  }
  static boolean sameEnd(Scenario sc, List<String> a, List<String> b) {
    try {
      Game ga = new Game(sc, new Random(0)), gb = new Game(sc, new Random(0));
      for (String h : a) ga.applyRecorded(Action.decode(h));
      for (String h : b) gb.applyRecorded(Action.decode(h));
      for (Piece p : ga.pieces()) { Piece q = gb.piece(p.id); if (q == null || q.gone != p.gone || q.blocks != p.blocks || !java.util.Objects.equals(q.hex, p.hex)) return false; }
      for (ccue.engine.Side s : ccue.engine.Side.values()) if (ga.banners(s) != gb.banners(s)) return false;
      return ga.historySize() == gb.historySize();
    } catch (RuntimeException e) { return false; }
  }
  /** Whether {@code h} is one of the last three steps taken (an action sent twice). */
  public static boolean repeatsRecent(List<String> taken, String h) {
    for (int k = taken.size() - 1; k >= Math.max(0, taken.size() - 3); k--) if (taken.get(k).equals(h)) return true;
    return false;
  }
  /** -Dccaue.opts=NAME=1,NAME=0,...: the player's own display options (figures or blocks, dice on the battlefield...). */
  static void useOptions(String spec) {
    if (spec != null) for (String kv : spec.split(",")) {
      String[] p = kv.split("="); if (p.length != 2) continue;
      try { ViewOptions.setQuiet(ViewOptions.Opt.valueOf(p[0].trim()), "1".equals(p[1].trim())); } catch (IllegalArgumentException e) { }
    }
    // the action is filmed as it plays (the film's own clock makes it smooth); the sounds go onto its sound track
    for (ViewOptions.Opt o : new ViewOptions.Opt[] { ViewOptions.Opt.ANIMATION, ViewOptions.Opt.MOVE_ANIM, ViewOptions.Opt.SOUND }) ViewOptions.setQuiet(o, true);
    // Make video's Animation and sound choices (-DfxMoves, -DfxArrows, -DfxSound, -DfxCuFigures; 1 unless 0)
    if ("0".equals(System.getProperty("fxMoves"))) ViewOptions.setQuiet(ViewOptions.Opt.MOVE_ANIM, false);
    if (System.getProperty("fxArrows") != null) ViewOptions.setQuiet(ViewOptions.Opt.ARROWS, !"0".equals(System.getProperty("fxArrows")));
    Sounds.filmEffects = !"0".equals(System.getProperty("fxSound"));
    BoardCanvas.closeUpFigures = !"0".equals(System.getProperty("fxCuFigures"));
    // -Dfigures=1|0: the video's own choice of figures or blocks; -Dballoons=1|0: each attack in a combat balloon, as
    // figures twice the size (Mark, 24 Nov 2026: always on for figures, a choice for blocks; on unless turned off)
    if (System.getProperty("figures") != null) ViewOptions.setQuiet(ViewOptions.Opt.FIGURES, "1".equals(System.getProperty("figures")));
    BoardCanvas.filmZoom = !"0".equals(System.getProperty("zoom"));   // -Dzoom=1|0: the battlefield zooms in on each fight (no balloons), an animation option (Mark, 29 Nov 2026)
    BoardCanvas.balloons = !"0".equals(System.getProperty("balloons")); // the dialog's Balloons tick box, for figures and blocks alike (Mark, 29 Nov 2026)
    // -Dpanel=1: each fight told whole in a combat panel beside it, in place of the balloons and the zoom (core FilmStyle
    // Combat.PANEL; Mark, 3 Dec 2026: "a style option for the popups that the video uses where the combat is fully contained")
    if ("1".equals(System.getProperty("panel"))) STYLE.combat = ccue.film.FilmStyle.Combat.PANEL;
    BoardCanvas.filmPanel = STYLE.combat == ccue.film.FilmStyle.Combat.PANEL;
    if (BoardCanvas.filmPanel) { BoardCanvas.balloons = false; BoardCanvas.filmZoom = false; }
  }

  /** The video's frames (core ccue.film.Frames), the watermark at markAlpha (all over the opening, none during the battle
   *  or on the end screens: Mark, 27 Nov 2026) and markScale. */
  static Frames frames(OutputStream o) { Frames f = new Frames(o, FPS, GameFilm::mark); f.markAlpha = 1; return f; }
  /** The watermark on a frame, faded to {@code alpha}. */
  static void mark(BufferedImage im, double alpha, double scale) {
    if (alpha >= 1) { watermark(im, scale); return; }
    BufferedImage m = new BufferedImage(im.getWidth(), im.getHeight(), BufferedImage.TYPE_3BYTE_BGR);
    Graphics2D g2 = m.createGraphics(); g2.drawImage(im, 0, 0, null); g2.dispose(); watermark(m, scale);
    Graphics2D g = im.createGraphics(); g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) alpha)); g.drawImage(m, 0, 0, null); g.dispose();
  }
  /** The film's watermark: the module's short code and version, small, in the bottom right corner, below the cards and
   *  clear of the closing scroll (Mark, 26 Nov 2026: "small text water mark with module shortcode & version in the
   *  bottom right corner"; core standard "A film carries its module and version"). Opaque, so a frame put twice is the
   *  same. */
  static final String WATERMARK = "cca-ue for Vassal " + ccaue.vassal.CCAUEModule.VERSION;   // Mark, 27 Nov 2026: "it's cca-ue for Vassal x.y.z"
  static void watermark(BufferedImage im, double scale) {
    Graphics2D g = im.createGraphics();
    g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    // half as large again as it was, still right-aligned (Mark, 27 Nov 2026: "+50% the size of this font please, keeping it
    // right-justified")
    int fs = (int) Math.round(Math.max(9, im.getHeight() / 115) * 1.5 * scale); g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, fs));
    java.awt.FontMetrics fm = g.getFontMetrics();
    g.setColor(new Color(92, 88, 82));   // greyer and dimmer than the text it sits beside (Mark, 27 Nov 2026)
    g.drawString(WATERMARK, im.getWidth() - fm.stringWidth(WATERMARK) - (int) Math.round(12 * im.getHeight() / 1080.0), im.getHeight() - Math.max(3, fm.getDescent() + 1));
    g.dispose();
  }

  /** A stretch of the film, as filmed: its video (no sound), its length in frames, the sounds made in it ({ms from its
   *  start, file name}) and its subtitles ({from s, to s, text}). */
  static final class Part {
    File video; int frames; final List<Object[]> heard = new ArrayList<>(); final List<Object[]> subs = new ArrayList<>();
    double seconds() { return frames / (double) FPS; }
  }

  /**
   * How many stretches are filmed side by side (Mark, 22 Nov 2026: "are you making good use of multi-threading... this
   * is core standard stuff"; "if the workers are running at lower priority - it CAN go across all cores"): each in a JVM
   * of its own at low priority, so the game and the computer get a core back the moment they want one; one a core, as
   * many as the memory holds beside VASSAL (1.4 GB each, 3 GB kept), and none for a short game.
   * -Dparts=N sets it.
   */
  static int parts(int actions) {
    Integer set = Integer.getInteger("parts"); if (set != null) return Math.max(1, Math.min(set, Math.max(1, actions / 10)));
    return Math.max(1, Math.min(ccue.engine.Workers.processes(1400L << 20, 3L << 30), actions / 40));
  }
  /** {@code cmd} at low priority (core Workers.niced: nice 10 on macOS and Linux). */
  public static List<String> niced(List<String> cmd) { return ccue.engine.Workers.niced(cmd); }

  static void run(String[] a) throws Exception {
    Sounds.muted = true;   // never heard on this computer while the video is made (Mark, 21 Nov 2026)
    useOptions(System.getProperty("ccaue.opts"));
    if (System.getProperty("ccaue.vmod") != null) useModule(new File(System.getProperty("ccaue.vmod")));
    else Standalone.setArt(System.getProperty("ccaue.art", "art"));
    GameLog log = read(Paths.get(a[0]));
    if (System.getProperty("played") == null) { long t = playedAt(new File(a[0])); if (t > 0) System.setProperty("played", Long.toString(t)); }
    if (log == null) { System.out.println("ERROR no CCA UE game in " + a[0]); System.exit(2); }
    String text = Scenarios.text(log.scenarioRef);
    if (text == null) { System.out.println("ERROR unknown scenario " + log.scenarioRef); System.exit(2); }
    String ff = ffmpeg();
    if (ff == null) { System.out.println("ERROR ffmpeg is not installed"); System.exit(1); }
    List<String> hist = asPlayed(log.history, Scenario.parse(text), null);
    Scenario sc = Scenario.parse(text);
    boolean highlights = "highlights".equals(System.getProperty("mode"));
    List<int[]> segs = segments(System.getProperty("segments"), hist.size());
    if (highlights && System.getProperty("segments") == null) {   // the game's key moments (Mark, 23 Nov 2026: "two modes ... highlights report and full")
      segs = new ArrayList<>();
      for (int[] h : new StoryReader(sc, hist).story.filmStretches(4, 2, 24, true)) segs.add(new int[] { h[0], Math.min(h[1], hist.size()) });
    }
    // a stretch begins at the start of its attack; not again for a part of the film made side by side: the whole film's
    // stretches were begun so already, and a part's cut may fall just after an attack began, which the part before it
    // films (Mark, 28 Nov 2026: the Elephant's bonus attack on the Medium Infantry was shown twice, at the join of two parts)
    if (System.getProperty("part.out") == null) segs = fromTheAttack(segs, hist);
    if (System.getProperty("film.segs") == null) System.setProperty("film.segs", spec(segs));   // the whole film's stretches, for its parts
    String partOut = System.getProperty("part.out");
    if (partOut != null) {   // one stretch, for the film being made side by side: its parts, then home
      Part p = filmPart(sc, hist, segs, new File(partOut).toPath(), ff, Boolean.getBoolean("part.continued"));
      writePart(p, new File(partOut));
      System.out.println("PART " + p.frames);
      System.exit(0);
    }
    File base = new File(a[1]); File parent = base.getAbsoluteFile().getParentFile(); parent.mkdirs();
    writeReport(sc, hist, new File(base.getPath() + ".txt"));
    Path work = Files.createTempDirectory(parent.toPath(), "." + base.getName() + "-film");
    // Stop (or the computer shutting the program) leaves nothing behind: the working files go with it (Mark, 22 Nov
    // 2026: two stopped videos had left their frames in the game's Videos folder)
    Runtime.getRuntime().addShutdownHook(new Thread(() -> {
      if (keepWork || "1".equals(System.getProperty("keep"))) return;
      for (int i = 0; i < 3 && Files.exists(work); i++) {
        try { Thread.sleep(400); deleteTree(work); } catch (IOException | InterruptedException e) { /* a part still writing: once more */ }
      }
    }));
    int total = 0; for (int[] sg : segs) total += sg[1] - sg[0];
    int k = parts(total);
    List<Part> parts = new ArrayList<>();
    if (k <= 1) parts.add(filmPart(sc, hist, segs, work, ff, false));
    else parts.addAll(filmSideBySide(a[0], split(segs, k), work, total));
    if (!"0".equals(System.getProperty("titles"))) {   // opening titles and end credits (Mark, 23 Nov 2026)
      // a match is one film (core film standard; Mark, 4 Dec 2026: "MAKE IT one video though! not two spliced together - so
      // heading Game 1 / Game 2 / end credits just once - at the end! battle summaries for each but then finally a match
      // summary"): the first game's film has the titles, its "Game 1" heading, its battle and its summary; the return
      // game's its "Game 2" heading, its battle and summary, the match summary, and the credits; joined as one
      int match = Integer.getInteger("match", 0);
      if (match > 0) parts.add(0, titles(sc, hist, segs, work, ff, 3));
      if (match != 2) parts.add(0, titles(sc, hist, segs, work, ff, 0));
      parts.add(titles(sc, hist, segs, work, ff, 1));
      if (match == 2) parts.add(titles(sc, hist, segs, work, ff, 4));
      if (match != 1) parts.add(titles(sc, hist, segs, work, ff, 2));
    }
    // the stretches joined: the pictures as they are, the sounds and subtitles moved to where each stretch begins
    File video;
    if (parts.size() == 1) video = parts.get(0).video;
    else {
      StringBuilder cat = new StringBuilder("ffconcat version 1.0\n");
      for (Part p : parts) cat.append("file '").append(p.video.getAbsolutePath().replace("'", "'\\''")).append("'\n");
      Files.write(work.resolve("parts.ffconcat"), cat.toString().getBytes(StandardCharsets.UTF_8));
      video = work.resolve("joined.mp4").toFile();   // not video.mp4: a single stretch films into that, and is one of the inputs
      File clog = work.resolve("ffmpeg-concat.log").toFile();
      Process pc = new ProcessBuilder(ff, "-y", "-loglevel", "error", "-f", "concat", "-safe", "0", "-i", "parts.ffconcat", "-c", "copy", video.getName())
          .directory(work.toFile()).redirectOutput(ProcessBuilder.Redirect.DISCARD).redirectError(clog).start();
      if (pc.waitFor() != 0) { System.out.println("ERROR ffmpeg failed: " + tail(clog)); System.exit(1); }
    }
    List<Object[]> heard = new ArrayList<>(); StringBuilder srt = new StringBuilder(); int subs = 0; double at = 0;
    for (Part p : parts) {
      for (Object[] h : p.heard) heard.add(new Object[] { FILM_T0 + Math.round(at * 1000) + (Long) h[0], h[1] });
      for (Object[] sb : p.subs) srt.append(++subs).append('\n').append(srtTime(at + (Double) sb[0])).append(" --> ").append(srtTime(at + (Double) sb[1])).append('\n').append(sb[2]).append("\n\n");
      at += p.seconds();
    }
    double length = at;
    Files.write(work.resolve("game.srt"), srt.toString().getBytes(StandardCharsets.UTF_8));
    boolean sound = soundTrack(heard, length, work.resolve("sound.wav").toFile());
    String title = sc.name.isEmpty() ? log.scenarioRef : sc.name + (sc.date.isEmpty() ? "" : " - " + sc.date);
    File mp4 = new File(base.getPath() + ".mp4");
    List<String> mux = new ArrayList<>(Arrays.asList(ff, "-y", "-loglevel", "error", "-i", video.getAbsolutePath()));
    if (sound) mux.addAll(Arrays.asList("-i", "sound.wav"));
    mux.addAll(Arrays.asList("-i", "game.srt", "-map", "0:v"));
    if (sound) mux.addAll(Arrays.asList("-map", "1:a", "-c:a", "aac", "-b:a", "160k"));
    mux.addAll(Arrays.asList("-map", (sound ? 2 : 1) + ":s", "-c:v", "copy", "-c:s", "mov_text", "-disposition:s:0", "0", "-metadata:s:s:0", "language=eng",
        "-metadata", "title=" + title, "-movflags", "+faststart", mp4.getAbsolutePath()));
    File mlog = work.resolve("ffmpeg-mux.log").toFile();
    Process pr = new ProcessBuilder(mux).directory(work.toFile()).redirectOutput(ProcessBuilder.Redirect.DISCARD).redirectError(mlog).start();
    if (pr.waitFor() != 0) { keepWork = true; System.out.println("ERROR ffmpeg failed: " + tail(mlog) + " (the film's parts are in " + work + ")"); System.exit(1); }
    if (!"1".equals(System.getProperty("keep"))) deleteTree(work);   // the working files are ours: remove them
    System.out.println("SOUNDS " + heard.size() + " PARTS " + parts.size());
    System.out.println("VIDEO " + mp4.getAbsolutePath() + " " + Math.round(length) + " s");
    System.exit(0);
  }
  /** Where the film's stretch before the one starting at {@code from} ended (0: none). */
  static int before(int from) {
    int end = 0;
    for (int[] s : segments(System.getProperty("film.segs"), Integer.MAX_VALUE)) if (s[1] <= from) end = Math.max(end, s[1]);
    return end;
  }
  /** The game report beside the film (Mark, 23 Nov 2026: "a couple of paras in the C&C.net game reporting format"). */
  static void writeReport(Scenario sc, List<String> hist, File to) {
    try {
      Game g = new Game(sc, new Random(0)); for (String h : hist) g.applyRecorded(Action.decode(h));
      Map<ccue.engine.Side, String> who = players(g);
      String text = new StoryReader(sc, hist).report(sc.name.isEmpty() ? sc.code : sc.name, sc.date, who.get(ccue.engine.Side.TOP), who.get(ccue.engine.Side.BOTTOM));
      Files.write(to.toPath(), text.getBytes(StandardCharsets.UTF_8));
      System.out.println("REPORT " + to.getAbsolutePath());
    } catch (IOException | RuntimeException e) { System.out.println("NOTE no game report: " + e); }
  }
  /** The working files are kept for a look (the last step failed with everything made). */
  static volatile boolean keepWork;
  static void deleteTree(Path p) throws IOException {
    if (Files.isDirectory(p)) try (DirectoryStream<Path> ds = Files.newDirectoryStream(p)) { for (Path q : ds) deleteTree(q); }
    Files.deleteIfExists(p);
  }

  /** The recorded stretches cut into {@code k} runs of about as many actions each, in order. */
  static List<List<int[]>> split(List<int[]> segs, int k) {
    int total = 0; for (int[] sg : segs) total += sg[1] - sg[0];
    List<List<int[]>> out = new ArrayList<>(); int each = (total + k - 1) / k, room = each; List<int[]> cur = new ArrayList<>();
    for (int[] sg : segs) {
      int from = sg[0];
      while (from < sg[1]) {
        int to = Math.min(sg[1], from + room); cur.add(new int[] { from, to }); room -= to - from; from = to;
        if (room == 0) { out.add(cur); cur = new ArrayList<>(); room = each; }
      }
    }
    if (!cur.isEmpty()) out.add(cur);
    return out;
  }
  static String spec(List<int[]> segs) { StringBuilder b = new StringBuilder(); for (int[] s : segs) b.append(b.length() == 0 ? "" : ",").append(s[0]).append('-').append(s[1]); return b.toString(); }

  /** The runs filmed side by side, each in a JVM of its own (this one's settings); their progress added up. */
  static List<Part> filmSideBySide(String game, List<List<int[]>> runs, Path work, int total) throws Exception {
    String java = new File(new File(System.getProperty("java.home"), "bin"), "java").getPath();
    List<Process> procs = new ArrayList<>(); List<File> dirs = new ArrayList<>();
    int[] done = new int[runs.size()], tot = new int[runs.size()]; String[] err = new String[1]; int[] frames = new int[runs.size()];
    for (int i = 0; i < runs.size(); i++) for (int[] sg : runs.get(i)) tot[i] += sg[1] - sg[0];   // each part's own count, which grows if it starts at a turn's card
    List<Thread> readers = new ArrayList<>();
    for (int i = 0; i < runs.size(); i++) {
      File d = work.resolve("part" + i).toFile(); d.mkdirs(); dirs.add(d);
      List<String> cmd = new ArrayList<>(Arrays.asList(java, "-Xmx2000m", "-Djava.awt.headless=true"));
      for (String key : new String[] { "ccaue.vmod", "ccaue.art", "ccaue.opts", "w", "h", "fast", "screen", "ccaue.ffmpeg", "captions", "players", "film.segs", "figures", "balloons", "zoom", "panel", "played", "titles", "pace", "film.debug" })
        if (System.getProperty(key) != null) cmd.add("-D" + key + "=" + System.getProperty(key));
      cmd.addAll(Arrays.asList("-Dsegments=" + spec(runs.get(i)), "-Dpart.out=" + d.getAbsolutePath(), "-Dpart.continued=" + (i > 0),
          "-cp", System.getProperty("java.class.path"), GameFilm.class.getName(), game, d.getAbsolutePath()));
      Process pr = new ProcessBuilder(niced(cmd)).redirectErrorStream(true).start(); procs.add(pr);
      final int n = i;
      Thread t = new Thread(() -> {
        try (BufferedReader r = new BufferedReader(new InputStreamReader(pr.getInputStream(), StandardCharsets.UTF_8))) {
          String l;
          while ((l = r.readLine()) != null) {
            if (l.startsWith("PROGRESS ")) {
              int sum, all;
              synchronized (done) { String[] q = l.split(" "); done[n] = Integer.parseInt(q[1]); if (q.length > 2) tot[n] = Math.max(tot[n], Integer.parseInt(q[2])); sum = 0; all = 0; for (int x : done) sum += x; for (int x : tot) all += x; }
              System.out.println("PROGRESS " + sum + " " + Math.max(all, total));
            } else if (l.startsWith("PART ")) frames[n] = Integer.parseInt(l.substring(5).trim());
            else if (l.startsWith("ERROR ")) synchronized (err) { if (err[0] == null) err[0] = l.substring(6); }
            else if (l.startsWith("SEGUE-CHECK")) System.out.println(l);   // -Dfilm.debug: the whole-film check reaches the caller
          }
        } catch (IOException e) { synchronized (err) { if (err[0] == null) err[0] = e.toString(); } }
      }, "ccaue-film-part-" + i);
      t.setDaemon(true); t.start(); readers.add(t);
    }
    Runtime.getRuntime().addShutdownHook(new Thread(() -> { for (Process p : procs) p.destroy(); }));   // stopped: the parts stop too
    for (int i = 0; i < procs.size(); i++) {
      if (procs.get(i).waitFor() != 0 && err[0] == null) err[0] = "a part of the film failed";
      readers.get(i).join();
    }
    if (err[0] != null) { System.out.println("ERROR " + err[0]); System.exit(1); }
    List<Part> out = new ArrayList<>();
    for (File d : dirs) out.add(readPart(d));
    return out;
  }

  /** A stretch's parts written for the film that joins them: video.mp4, sounds.tsv (ms, file) and subs.tsv. */
  static void writePart(Part p, File d) throws IOException {
    StringBuilder s = new StringBuilder(); for (Object[] h : p.heard) s.append(h[0]).append('\t').append(h[1]).append('\n');
    Files.write(new File(d, "sounds.tsv").toPath(), s.toString().getBytes(StandardCharsets.UTF_8));
    StringBuilder t = new StringBuilder();
    for (Object[] sb : p.subs) t.append(String.format(Locale.ROOT, "%.3f\t%.3f\t", sb[0], sb[1])).append(((String) sb[2]).replace("\\", "\\\\").replace("\n", "\\n")).append('\n');
    Files.write(new File(d, "subs.tsv").toPath(), t.toString().getBytes(StandardCharsets.UTF_8));
    Files.write(new File(d, "frames.txt").toPath(), String.valueOf(p.frames).getBytes(StandardCharsets.UTF_8));
  }
  static Part readPart(File d) throws IOException {
    Part p = new Part(); p.video = new File(d, "video.mp4");
    p.frames = Integer.parseInt(new String(Files.readAllBytes(new File(d, "frames.txt").toPath()), StandardCharsets.UTF_8).trim());
    for (String l : Files.readAllLines(new File(d, "sounds.tsv").toPath(), StandardCharsets.UTF_8)) {
      String[] x = l.split("\t", 2); if (x.length == 2) p.heard.add(new Object[] { Long.parseLong(x[0]), x[1] });
    }
    for (String l : Files.readAllLines(new File(d, "subs.tsv").toPath(), StandardCharsets.UTF_8)) {
      String[] x = l.split("\t", 3); if (x.length < 3) continue;
      StringBuilder txt = new StringBuilder();
      for (int i = 0; i < x[2].length(); i++) { char c = x[2].charAt(i); if (c == '\\' && i + 1 < x[2].length()) { char n = x[2].charAt(++i); txt.append(n == 'n' ? '\n' : n); } else txt.append(c); }
      p.subs.add(new Object[] { Double.parseDouble(x[0]), Double.parseDouble(x[1]), txt.toString() });
    }
    return p;
  }

  // ---------------------------------------------------------------- opening titles and end credits
  /** The game's name and its designer and publisher, for the titles and credits. */
  static final String GAME = "Commands & Colors: Ancients", GAME_DESIGNER = "Richard Borg", PUBLISHER = "GMT Games";
  /** The game's name inside a sentence: no colon (Mark, 27 Nov 2026: "drop the colon in C&C: Ancients in straight prose -
   *  e.g. the intro. only use it in one line titles / product names"). */
  static final String GAME_PROSE = "Commands & Colors Ancients";
  /** The films' music a little quieter than as made (Mark, 1 Dec 2026: "reduce volume of the music slightly"): about 2 dB. */
  static final double MUSIC_G = 0.2;   // 12 dB under 0.1.265 (Mark, 1 Dec 2026: "how about -12db ?")
  /** Seconds the opening titles and the end credits are on screen. */
  static final double TITLE_S = 13.5, END_S = 9;   // the titles 2.5 s shorter (Mark, 29 Nov 2026: "the intro is a little too long"), then 2 s more (1 Dec 2026: "cut intro by 2 second")
  /** How much the intro music (made 18 s long, tools/make_film_music.py) is shortened to end with the titles. */
  static final int INTRO_CUT_MS = (int) Math.round((18 - TITLE_S) * 1000);
  /** The result and the battle in figures, alone, before the credits begin to roll under them; the credits' speed (px/s at 1080). */
  static final double RESULT_S = 6;
  /** A match's game heading ("Game 1"), over the battlefield as the game begins. */
  static final double HEADING_S = 5;
  /** The credits' pace (pixels a second at 1080 lines): STYLE.creditsPx, 60 for CCA. */
  static final double ROLL_PX_S = STYLE.creditsPx;
  /** The end's summary (the result and the battle in figures), kept on screen while the credits roll (set by the result). */
  static List<String[]> endSummary;
  /** The height of title lines as drawn by drawLines. */
  static int linesHeight(Graphics2D gr, List<String[]> lines, double u) {
    int total = 0; for (String[] l : lines) total += (int) Math.round(gr.getFontMetrics(lineFont(l[0], u)).getHeight() * (l[0].equals("E") ? (l.length > 3 ? 1 + l[1].split("\n").length : ICON_K) : 1)) + (int) (8 * u); return total;
  }
  static Font lineFont(String style, double u) {
    switch (style) {
      case "T": return new Font(Font.SERIF, Font.BOLD, (int) (96 * u));
      case "D": return new Font(Font.SERIF, Font.PLAIN, (int) (54 * u));
      case "R": return new Font(Font.SERIF, Font.BOLD, (int) (52 * u));
      case "V": return new Font(Font.SERIF, Font.BOLD, (int) (40 * u));
      case "H": return new Font(Font.SANS_SERIF, Font.BOLD, (int) (26 * u));
      case "S": return new Font(Font.SERIF, Font.ITALIC, (int) (28 * u));
      case "G": return new Font(Font.SERIF, Font.PLAIN, (int) (22 * u));
      default: return new Font(Font.SERIF, Font.PLAIN, (int) (36 * u));
    }
  }
  /** Title lines centred across w: from y down when areaH < 0, else centred in the area from y, smaller if they must be. */
  /** A title-card line that comes up halfway through the titles (the date and the players). */
  static final String LATE = "late";
  static boolean late(String[] l) { return l.length > 2 && LATE.equals(l[2]) && !l[0].equals("E"); }
  /** While set, drawLines leaves the late lines' room empty (the opening before they fade in). */
  static boolean hideLate;
  /** The title card's shade: the frame down to {@code bottom}, but for the battle's panel ({@code keep}, or null). */
  static Shape shade(int w, int bottom, Rectangle keep) {
    java.awt.geom.Area a = new java.awt.geom.Area(new Rectangle(0, 0, w, bottom));
    if (keep != null) a.subtract(new java.awt.geom.Area(keep));
    return a;
  }
  /** The lines centred on the frame, clear of a left column {@code col} wide (0: none): core FilmRun.textBand. */
  static void drawLinesIn(Graphics2D gr, List<String[]> lines, double u, int y, int areaH, int w, int col) {
    int[] band = ccue.film.FilmRun.textBand(w, col > 0 ? new Rectangle(0, 0, col, 1) : null);
    Graphics2D t = (Graphics2D) gr.create(); t.translate(band[0], 0);
    try { drawLines(t, lines, u, y, areaH, band[1]); } finally { t.dispose(); }
  }
  static void drawLines(Graphics2D gr, List<String[]> lines, double u, int y, int areaH, int w) {
    gr.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    gr.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    double k = u; int total = linesHeight(gr, lines, k);
    if (areaH > 0) { while (total > areaH - 20 * u && k > u * 0.5) { k *= 0.95; total = linesHeight(gr, lines, k); } y += (areaH - total) / 2; }
    for (int li = 0; li < lines.size(); li++) {
      String[] l = lines.get(li);
      if (l[0].equals("P")) {   // two halves, each lined up on its colon with the pairs around it (Mark, 26 Nov 2026: "align lines 1 and 2 on the colons")
        int lj = li; while (lj < lines.size() && lines.get(lj)[0].equals("P")) lj++;
        y = drawPairs(gr, lines.subList(li, lj), k, y, w); li = lj - 1; continue;
      }
      Font f = lineFont(l[0], k); gr.setFont(f); FontMetrics fm = gr.getFontMetrics();
      String t = l[1];
      if (l[0].equals("E")) { y = drawIconLine(gr, l, f, k, y, w); continue; }
      while (fm.stringWidth(t) > w - 120 && f.getSize() > 12) { f = f.deriveFont(f.getSize2D() - 1); gr.setFont(f); fm = gr.getFontMetrics(); }
      y += fm.getAscent();
      boolean gold = l[0].equals("T") || l[0].equals("H") || l[0].equals("R") || l[0].equals("V");
      if (l[0].equals("H")) t = t.toUpperCase(Locale.ROOT);
      if (hideLate && late(l)) { y += fm.getDescent() + (int) (8 * k); continue; }
      gr.setColor(new Color(0, 0, 0, 160)); gr.drawString(t, (w - fm.stringWidth(t)) / 2 + 2, y + 2);
      gr.setColor(gold ? AboutTitle.GOLD : l[0].equals("S") ? new Color(0xd8d0bc) : GamePanel.PARCH); gr.drawString(t, (w - fm.stringWidth(t)) / 2, y);
      y += fm.getDescent() + (int) (8 * k);
    }
  }
  /** A line with a unit's figure to its left (an army's elephants): {"E", text, art}; centred together; returns the new y. */
  static int drawIconLine(Graphics2D gr, String[] l, Font f, double k, int y, int w) {
    FontMetrics fm = gr.getFontMetrics(f); String[] ts = l[1].split("\n"); String t = ts[0], t2 = l.length > 3 ? l[3] : null;
    String tx = ts.length > 1 ? ts[1] : null;   // the elephants' swords rolled again, under their hits
    BufferedImage fig = l.length > 2 ? Art.get("fig_" + l[2] + ".png") : null; if (fig == null && l.length > 2) fig = Art.get(l[2] + ".png");
    int ih = (int) Math.round(fm.getHeight() * (t2 != null ? 1.8 : ICON_K)), iw = fig == null ? 0 : (int) Math.round(fig.getWidth() * ih / (double) fig.getHeight()), gap = fig == null ? 0 : (int) (14 * k);
    int room = (int) Math.min(w - 120, w * 0.66);   // within the battlefield under the summary, the figure too (Mark, 29 Nov 2026: Raphia, Mike v Tony, the line ran past it)
    while (Math.max(Math.max(fm.stringWidth(t), tx == null ? 0 : fm.stringWidth(tx)), t2 == null ? 0 : fm.stringWidth(t2)) + iw + gap > room && f.getSize() > 12) { f = f.deriveFont(f.getSize2D() - 1); fm = gr.getFontMetrics(f); }
    int tw = Math.max(Math.max(fm.stringWidth(t), tx == null ? 0 : fm.stringWidth(tx)), t2 == null ? 0 : fm.stringWidth(t2)), x = (w - (iw + gap + tw)) / 2, textH = fm.getHeight() * (1 + (tx == null ? 0 : 1) + (t2 == null ? 0 : 1)), lineH = Math.max(ih, textH);
    if (fig != null) gr.drawImage(fig, x, y + (lineH - ih) / 2, iw, ih, null);
    int by = y + (lineH - textH) / 2 + fm.getAscent();
    gr.setFont(f);
    // the elephants' two lines (Mark, 29 Nov 2026): what they did to the enemy in green, what they cost their own army in red
    Color c1 = t2 == null ? GamePanel.PARCH : EL_GREEN, c2 = l.length > 4 && "red".equals(l[4]) ? EL_RED : new Color(0xb8b2a4);
    gr.setColor(new Color(0, 0, 0, 160)); gr.drawString(t, x + iw + gap + 2, by + 2);
    gr.setColor(c1); gr.drawString(t, x + iw + gap, by);
    if (tx != null) {
      by += fm.getHeight();
      gr.setColor(new Color(0, 0, 0, 160)); gr.drawString(tx, x + iw + gap + 2, by + 2);
      gr.setColor(c1); gr.drawString(tx, x + iw + gap, by);
    }
    if (t2 != null) {
      int by2 = by + fm.getHeight();
      gr.setColor(new Color(0, 0, 0, 160)); gr.drawString(t2, x + iw + gap + 2, by2 + 2);
      gr.setColor(c2); gr.drawString(t2, x + iw + gap, by2);
    }
    return y + lineH + (int) (8 * k);
  }
  static final Color EL_GREEN = new Color(0xa8dc96), EL_RED = new Color(0xf09682);
  /** An icon line's figure, against its text's line height. */
  static final double ICON_K = 1.5;
  /** Lines of two halves ("left\tright"), each half lined up on its first colon down the group; returns the new y. */
  static int drawPairs(Graphics2D gr, List<String[]> pairs, double k, int y, int w) {
    Font f = lineFont("B", k); gr.setFont(f); FontMetrics fm = gr.getFontMetrics();
    int gap = (int) (70 * k);
    for (int pass = 0; pass < 40; pass++) {
      int[] m = pairWidths(fm, pairs);
      if (m[0] + m[1] + gap + m[2] + m[3] <= w - 120 || f.getSize() <= 12) break;
      f = f.deriveFont(f.getSize2D() - 1); gr.setFont(f); fm = gr.getFontMetrics();
    }
    int[] m = pairWidths(fm, pairs);
    boolean right = false; for (String[] p : pairs) if (half(p[1], 1).length() > 0) right = true;
    int total = m[0] + m[1] + (right ? gap + m[2] + m[3] : 0), x0 = (w - total) / 2, cA = x0 + m[0], cB = cA + m[1] + gap + m[2];
    for (String[] p : pairs) {
      y += fm.getAscent();
      String a = half(p[1], 0), b = half(p[1], 1);
      int xa = cA - fm.stringWidth(pre(a)), xb = cB - fm.stringWidth(pre(b));
      gr.setColor(new Color(0, 0, 0, 160)); gr.drawString(a, xa + 2, y + 2); if (!b.isEmpty()) gr.drawString(b, xb + 2, y + 2);
      gr.setColor(GamePanel.PARCH); gr.drawString(a, xa, y); if (!b.isEmpty()) gr.drawString(b, xb, y);
      y += fm.getDescent() + (int) (8 * k);
    }
    return y;
  }
  static String half(String t, int i) { int tab = t.indexOf('\t'); return tab < 0 ? (i == 0 ? t : "") : i == 0 ? t.substring(0, tab) : t.substring(tab + 1); }
  /** Up to and including the first colon (all of it when there is none). */
  static String pre(String t) { int c = t.indexOf(':'); return c < 0 ? t : t.substring(0, c + 1); }
  /** {widest left before colon, widest left after, widest right before, widest right after}. */
  static int[] pairWidths(FontMetrics fm, List<String[]> pairs) {
    int[] m = new int[4];
    for (String[] p : pairs) for (int i = 0; i < 2; i++) { String h = half(p[1], i); int pw = fm.stringWidth(pre(h)); m[2 * i] = Math.max(m[2 * i], pw); m[2 * i + 1] = Math.max(m[2 * i + 1], fm.stringWidth(h) - pw); }
    return m;
  }
  /** The opening titles' fade from the battlefield, with the intro music fading to silence under it, so the first card is
   *  dealt as they go (Mark, 25 Nov 2026: about 15 s to read the titles, then "fade the part that sits over the main board
   *  along with the music - which fades to silence as the intro fades and the first card is dealt"). The music lasts as
   *  long as the titles (tools/make_film_music.py, INTRO_S and INTRO_FADE). */
  static final double TITLE_FADE_S = 3;

  /** The scenario's designer: its own designer: line; a community scenario's designer, named in its collection
   *  ("Community scenarios (commandsandcolors.net): Jim Duncan (JD)"); else the game's designer (GMT's scenarios). */
  /** The scenario's collection for the title card, without a trailing designer ("…, Matteo Finotto (MF)"). */
  static String collectionLine(Scenario sc) {
    String c = sc.collection == null ? "" : sc.collection.trim();
    c = c.replaceAll("[:,]\\s*[^:,()]+?\\s*\\([A-Za-z]+\\)\\s*$", "").trim();
    String title = EXPANSIONS.get(c);   // an expansion by its name too (Mark, 29 Nov 2026: "include the expansion name after 'expansion 1'")
    return title == null ? c : c + ": " + title;
  }
  /** The GMT expansions' titles, as their boxes give them. */
  static final Map<String, String> EXPANSIONS = new HashMap<>();
  static {
    EXPANSIONS.put("Expansion 1", "Greece & the Eastern Kingdoms"); EXPANSIONS.put("Expansion 2", "Rome & the Barbarians");
    EXPANSIONS.put("Expansion 3", "The Roman Civil Wars"); EXPANSIONS.put("Expansion 4", "Imperial Rome");
    EXPANSIONS.put("Expansion 5", "Epic Ancients II"); EXPANSIONS.put("Expansion 6", "The Spartan Army");
  }
  static String designer(Scenario sc) {
    if (sc.designer != null && !sc.designer.trim().isEmpty()) return sc.designer.trim();
    java.util.regex.Matcher m = java.util.regex.Pattern.compile("[:,]\\s*([^:,()]+?)\\s*\\([A-Za-z]+\\)\\s*$").matcher(sc.collection == null ? "" : sc.collection);
    return m.find() ? m.group(1).trim() : GAME_DESIGNER;
  }
  /** The players, side by side: -Dplayers=TOP=name|BOTTOM=name from the module, else the game's own record (who took
   *  each side, the computer player); a side with no name is left out. */
  public static Map<ccue.engine.Side, String> players(Game g) {
    Map<ccue.engine.Side, String> out = new EnumMap<>(ccue.engine.Side.class);
    String given = System.getProperty("players");
    if (given != null) for (String kv : given.split("\\|")) {
      int eq = kv.indexOf('='); if (eq <= 0) continue;
      try { String v = kv.substring(eq + 1).trim(); if (!v.isEmpty() && !v.equals("Open")) out.put(ccue.engine.Side.valueOf(kv.substring(0, eq).trim()), v); } catch (IllegalArgumentException e) { }
    }
    ccue.seat.SeatPlayers.Choice c = ccue.seat.SeatPlayers.choice(g.options());
    for (ccue.engine.Side s : ccue.engine.Side.values()) {
      if (out.containsKey(s)) continue;
      if (c != null && s.name().equals(c.side)) { out.put(s, BOT_NAME); continue; }
      for (String o : g.options()) if (o.startsWith("BY:" + s.name() + ":")) { String[] f = o.split(":", 4); if (f.length == 4 && !f[3].trim().isEmpty()) out.put(s, f[3].trim()); }
      if (!out.containsKey(s) && SEATS.containsKey(seat(s, null))) out.put(s, SEATS.get(seat(s, null)));
    }
    return out;
  }
  /** Names in a sentence: "A", "A and B", "A, B and C". */
  static String names(List<String> n) {
    if (n.size() <= 1) return n.isEmpty() ? "" : n.get(0);
    return String.join(", ", n.subList(0, n.size() - 1)) + " " + I18n.t("ui.film.and") + " " + n.get(n.size() - 1);
  }
  /** The computer player's name in CCA (Mark, 22 Nov 2026: "Varrobot"). */
  static final String BOT_NAME = "Varrobot";

  /**
   * The opening titles (the battle, its date, "A Commands & Colors Ancients scenario by ...", the armies) over the
   * opening position, or the end credits (the result, the players, the game's, the scenario's and the software's credits)
   * over the final one; each fades in, and the titles fade into the game.
   */
  /** When a game was played: the first time in its timeline ("Game NNN.times" beside its log), else 0. */
  public static long playedAt(File game) {
    String n = game.getName(); int dot = n.lastIndexOf('.');
    File t = new File(game.getAbsoluteFile().getParentFile(), (dot > 0 ? n.substring(0, dot) : n) + ".times");
    try (BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(t), StandardCharsets.UTF_8))) {
      String l = r.readLine(); if (l == null) return 0;
      String[] f = l.split("\t"); return f.length > 1 ? Long.parseLong(f[1].trim()) : 0;
    } catch (IOException | RuntimeException e) { return savedAt(game); }
  }
  /** When a save or log was saved (its savedata's dateSaved), or 0: the date a game without a timeline was played. An
   *  imported v4.3 game carries its old log's date (V4Import), so its film's title card says when it was played (Mark,
   *  29 Nov 2026: "why is the date of the game not on the front screen like it was with Epic?"). */
  public static long savedAt(File game) {
    try (java.util.zip.ZipFile z = new java.util.zip.ZipFile(game)) {
      java.util.zip.ZipEntry e = z.getEntry("savedata"); if (e == null) return 0;
      String d = new String(z.getInputStream(e).readAllBytes(), StandardCharsets.UTF_8);
      java.util.regex.Matcher m = java.util.regex.Pattern.compile("<dateSaved>(\\d+)</dateSaved>").matcher(d);
      return m.find() ? Long.parseLong(m.group(1)) : 0;
    } catch (IOException | RuntimeException e) { return 0; }
  }
  static Part titles(Scenario sc, List<String> hist, List<int[]> segs, Path work, String ff, int mode) throws Exception {
    boolean opening = mode == 0;
    int w = Integer.getInteger("w", 2560) & ~1, h = Integer.getInteger("h", 1440) & ~1;   // 1440p: the fine detail stays sharp, and YouTube streams 1440p uploads at a higher bitrate (Mark, 27 Nov 2026)
    Game g = new Game(sc, new Random(0));
    int match = Integer.getInteger("match", 0);
    int upTo = opening || mode == 3 ? segs.get(0)[0] : segs.get(segs.size() - 1)[1];
    for (int i = 0; i < upTo && i < hist.size(); i++) g.applyRecorded(Action.decode(hist.get(i)));
    final BufferedImage[] back = new BufferedImage[2];
    final int[] capH = { 0 }, top0 = { BAR }, colRight = { 0 }; final Rectangle[] keep = new Rectangle[1];
    final List<FilmTour.Stop> stops = new ArrayList<>();
    SwingUtilities.invokeAndWait(() -> { GameFilm f = new GameFilm(g, w, h, 1); f.endStrip = mode >= 1 && mode != 3; f.battleOnly = opening; f.p.board.filmJump(); back[0] = f.frame(Collections.<String>emptyList()); capH[0] = f.cap;
      if (opening && f.side) { keep[0] = f.battleRect; colRight[0] = (int) Math.floor(f.homeOx); }   // the battle's panel, up from the first frame
      if (opening) { f.battleOnly = false; back[1] = f.frame(Collections.<String>emptyList()); }   // the armies' panels as the battle opens, faded in as the titles fade out
      if (opening && FilmTour.wanted()) stops.addAll(FilmTour.stops(g, sc, f.p.board, f.boardY, FilmTour.overview())); top0[0] = f.top; });
    List<String[]> lines = new ArrayList<>();   // {style, text}: T title, D date, B body, H heading, S small
    Map<ccue.engine.Side, String> who = players(g);
    ccue.engine.Side first = ccue.engine.Side.TOP, second = ccue.engine.Side.BOTTOM;
    if (opening) {
      // the scenario and its date as the title, the designer on the line under it (Mark, 24 Nov 2026)
      lines.add(new String[] { "T", (sc.name.isEmpty() ? sc.code : sc.name) + (sc.date.isEmpty() ? "" : ", " + sc.date) });
      // the sides on the second line, without the players (Mark, 25 Nov 2026: "move sides X v Y to the second line")
      lines.add(new String[] { "B", I18n.t("ui.film.armies", I18n.side(g, first), I18n.side(g, second)) });
      if (match > 0) lines.add(new String[] { "R", I18n.t("ui.film.matchLine") });   // a match: two games, the players changing sides
      // what it takes to win, under the armies (Mark, 27 Nov 2026: "The victory banner target needs to be on the intro
      // screen itself"; the words only, no row of banners)
      String target = victoryLine(g, first, second);
      if (target != null) lines.add(new String[] { "V", target });
      lines.add(new String[] { "B", I18n.t("ui.film.scenarioBy", GAME_PROSE, designer(sc)) });
      // then the collection, without the designer already named above, and when the game was played (Mark, 24 Nov 2026:
      // "drop designer name from line 4 then swap lines 3 and 4")
      String coll = collectionLine(sc);
      if (!coll.isEmpty()) lines.add(new String[] { "S", coll });
      // when the game was played, and how many played only in a multiplayer format (Epic or Grand Battle), appended to the
      // date (Mark, 28 Nov 2026: "the front page number of players should only display for Epic & Grand Battle formats (ie
      // multiplayer) and may be appended to the date": "Played on <date> (8 players)"); the names stay in the end credits
      long played = Long.getLong("played", 0L);
      int seated = multiplayer(g, who) ? playerCount(who) : 0;
      String date = played > 0 ? new java.text.SimpleDateFormat("d MMMM yyyy", Locale.UK).format(new Date(played)) : null;
      // the date and the players fade in together halfway through the titles ("late"; Mark, 29 Nov 2026: "Fade in the date
      // of play and player names together - about half way through the intro")
      if (date != null) lines.add(new String[] { "B", seated > 0 ? I18n.t("ui.film.playedPlayers", date, seated) : I18n.t("ui.film.played", date), LATE });
      // a two-player game: who played whom, after the date, in the armies' order (Mark, 29 Nov 2026)
      if (seated == 0 && who.containsKey(first) && who.containsKey(second)) lines.add(new String[] { "B", I18n.t("ui.film.whoPlayed", who.get(first), who.get(second)), LATE });
      else if (seated > 0) lines.add(new String[] { "S", I18n.t("ui.film.playersOnly", seated), LATE });
    } else if (mode == 3) {   // a match's game heading: "Game 1", its armies, who led which, when it was played
      lines.add(new String[] { "T", I18n.t("ui.film.gameN", Math.max(1, match)) });
      if (who.containsKey(first) && who.containsKey(second))
        lines.add(new String[] { "B", I18n.t("ui.film.whoPlayed", I18n.t("ui.film.playerArmy", who.get(first), I18n.side(g, first)), I18n.t("ui.film.playerArmy", who.get(second), I18n.side(g, second))) });
      else lines.add(new String[] { "B", I18n.t("ui.film.armies", I18n.side(g, first), I18n.side(g, second)) });
      long played = Long.getLong("played", 0L);
      if (played > 0) lines.add(new String[] { "B", I18n.t("ui.film.played", new java.text.SimpleDateFormat("d MMMM yyyy", Locale.UK).format(new Date(played))) });
    } else if (mode == 4) {   // the match summary, after the return game's: each game's result and the match's
      lines.add(new String[] { "T", I18n.t("ui.film.matchHead") });
      String[] g1 = System.getProperty("match.first", "").split("\t", -1);   // the first game: TOP army, player, banners, BOTTOM army, player, banners
      Map<String, Integer> total = new LinkedHashMap<>();
      if (g1.length == 6) {
        lines.add(new String[] { "B", I18n.t("ui.film.matchGame", 1, I18n.t("ui.film.matchSide", g1[1], g1[0], g1[2]), I18n.t("ui.film.matchSide", g1[4], g1[3], g1[5])) });
        total.merge(g1[1], Integer.parseInt(g1[2]), Integer::sum); total.merge(g1[4], Integer.parseInt(g1[5]), Integer::sum);
      }
      String p1 = who.getOrDefault(first, I18n.side(g, first)), p2 = who.getOrDefault(second, I18n.side(g, second));
      lines.add(new String[] { "B", I18n.t("ui.film.matchGame", 2, I18n.t("ui.film.matchSide", p1, I18n.side(g, first), g.banners(first)), I18n.t("ui.film.matchSide", p2, I18n.side(g, second), g.banners(second))) });
      total.merge(p1, g.banners(first), Integer::sum); total.merge(p2, g.banners(second), Integer::sum);
      lines.add(new String[] { "G", "" });
      List<Map.Entry<String, Integer>> t = new ArrayList<>(total.entrySet()); t.sort((x, y) -> y.getValue() - x.getValue());
      if (t.size() == 2) lines.add(new String[] { "R", t.get(0).getValue().equals(t.get(1).getValue()) ? I18n.t("ui.film.matchLevel", t.get(0).getValue())
          : I18n.t("ui.film.matchWon", t.get(0).getKey(), t.get(0).getValue(), t.get(1).getValue()) });
    } else {
      String result;
      if (g.phase() == Game.Phase.OVER && g.isDraw()) result = I18n.t("ui.film.draw", g.banners(first), g.banners(second));
      else if (g.phase() == Game.Phase.OVER && g.winner() != null) result = I18n.t("ui.film.won", I18n.side(g, g.winner()), g.banners(g.winner()), g.banners(g.winner().other()));
      else result = I18n.t("ui.film.stands", tn(g, g.turn()), I18n.side(g, first), g.banners(first), I18n.side(g, second), g.banners(second));
      if (mode == 1) {   // the result and the battle in figures (Mark, 23 Nov 2026: "show key stats at the end")
        lines.add(new String[] { "T", sc.name.isEmpty() ? sc.code : sc.name });
        lines.add(new String[] { "R", result });
        lines.add(new String[] { "G", "" });
        lines.addAll(stats(g, first, second));
        lines.addAll(FilmRules.lines(g));   // the special rules, as they played out (core film standard)
      } else {
      String[] g1 = match == 2 ? System.getProperty("match.first", "").split("\t", -1) : new String[0];
      if (g1.length == 6 && who.containsKey(first) && who.containsKey(second)) {   // a match's players, with the army each led in each game
        lines.add(new String[] { "H", I18n.t("ui.film.players") });
        for (ccue.engine.Side s : new ccue.engine.Side[] { first, second }) {
          String pl = who.get(s), was = pl.equals(g1[1]) ? g1[0] : pl.equals(g1[4]) ? g1[3] : null;
          lines.add(new String[] { "B", was == null ? I18n.side(g, s) + ": " + pl : I18n.t("ui.film.matchPlayer", pl, was, I18n.side(g, s)) });
        }
        lines.add(new String[] { "G", "" });
      } else if (!who.isEmpty()) {
        lines.add(new String[] { "H", I18n.t("ui.film.players") });
        for (ccue.engine.Side s : new ccue.engine.Side[] { first, second }) if (who.containsKey(s)) {
          List<String> t = team(s); t.remove(who.get(s));
          lines.add(new String[] { "B", t.isEmpty() ? I18n.side(g, s) + ": " + who.get(s) : I18n.t("ui.film.playerTeam", I18n.side(g, s), who.get(s), names(t)) });
        }
        lines.add(new String[] { "G", "" });
      }
      lines.add(new String[] { "H", I18n.t("ui.film.creditsGame") });
      lines.add(new String[] { "B", I18n.t("ui.film.gameBy", GAME, GAME_DESIGNER, PUBLISHER) });
      lines.add(new String[] { "B", I18n.t("ui.film.scenarioCredit", sc.name.isEmpty() ? sc.code : sc.name, designer(sc)) });
      lines.add(new String[] { "G", "" });
      lines.add(new String[] { "H", I18n.t("ui.film.creditsSoftware") });
      lines.add(new String[] { "B", I18n.t("ui.film.softwareUe") });
      lines.add(new String[] { "S", I18n.t("ui.film.softwareTools") });
      }
    }
    BufferedImage card = new BufferedImage(w, h, BufferedImage.TYPE_3BYTE_BGR);
    double u = h / 1080.0;
    // the end (Mark, 26 Nov 2026: "can the game summary stay on screen and then the credits roll up the bottom off-board
    // area (the text log and cards disappearing at that point; the card name labels can stay on the border of the board)"):
    // the summary over the battlefield, the strip below it empty, and the credits rolling up through the strip
    int stripTop = opening || mode == 3 ? h : h - capH[0];
    List<String[]> summary = opening || mode == 1 || mode >= 3 ? lines : endSummary;
    { Graphics2D gr = card.createGraphics();
      gr.drawImage(back[0], 0, 0, null);
      gr.setColor(new Color(20, 18, 24, opening ? 175 : 195)); gr.fill(shade(w, stripTop, keep[0]));
      if (mode == 1 || mode == 4) endSummary = lines;   // stays up while the credits roll
      if (summary != null) drawLinesIn(gr, summary, u, 0, opening ? stripTop : stripTop - (int) (36 * u), w, colRight[0]);   // clear of the credits rolling up the strip (Mark, 28 Nov 2026)
      gr.dispose(); }
    BufferedImage early = null;   // the opening without its late lines (the date and the players), in the same layout
    if (opening && summary != null && summary.stream().anyMatch(GameFilm::late)) {
      early = new BufferedImage(w, h, BufferedImage.TYPE_3BYTE_BGR);
      Graphics2D gr = early.createGraphics(); gr.drawImage(back[0], 0, 0, null);
      gr.setColor(new Color(20, 18, 24, 175)); gr.fill(shade(w, stripTop, keep[0]));
      hideLate = true; try { drawLinesIn(gr, summary, u, 0, stripTop, w, colRight[0]); } finally { hideLate = false; }
      gr.dispose();
    }
    BufferedImage roll = null;   // the credits, as one tall picture, rolled up through the strip
    if (mode == 2) {
      Graphics2D mg = card.createGraphics(); int tall = linesHeight(mg, lines, u); mg.dispose();
      roll = new BufferedImage(w, Math.max(1, tall + (int) (20 * u)), BufferedImage.TYPE_INT_ARGB);
      Graphics2D rg = roll.createGraphics(); drawLines(rg, lines, u, (int) (10 * u), -1, w); rg.dispose();
    }
    Path dir = work.resolve(new String[] { "titles", "result", "credits", "heading", "match" }[mode]); Files.createDirectories(dir);
    File vlog = dir.resolve("ffmpeg-video.log").toFile();
    Process enc = new ProcessBuilder(ff, "-y", "-loglevel", "error", "-f", "rawvideo", "-pix_fmt", "bgr24", "-s", w + "x" + h, "-r", "" + FPS,
        "-i", "-", "-vf", "format=yuv420p", "-c:v", "libx264", "-preset", "fast", "-crf", "21", "-threads", "0", "video.mp4")
        .directory(dir.toFile()).redirectOutput(ProcessBuilder.Redirect.DISCARD).redirectError(vlog).start();
    OutputStream frameOut = new BufferedOutputStream(enc.getOutputStream(), 1 << 22); Frames out = frames(frameOut);
    // the version mark only over the opening: none on the end screens, where the credits name the version (Mark, 27 Nov
    // 2026: "not as the corner id in the end screens. i want that gone. It's in the main credits and should stay there")
    if (mode >= 1) out.markAlpha = 0;
    int capPx = h - stripTop; double rollPx = roll == null ? 0 : capPx + roll.getHeight();
    double endS = mode == 2 ? Math.max(END_S, rollPx / (ROLL_PX_S * u) + 1.0) : mode == 1 || mode == 4 ? RESULT_S : mode == 3 ? HEADING_S : END_S;
    // the result fades in over the board a second longer, the time to read it kept (Mark, 26 Nov 2026: "fade the results in
    // over 1 addtional second of display board")
    int n = (int) Math.round((opening ? TITLE_S : endS) * FPS) + (mode == 1 || mode == 4 ? FPS : 0), fadeIn = mode == 2 ? 1 : mode == 1 || mode == 4 ? FPS * 17 / 10 : FPS * 7 / 10, fadeOut = opening ? (int) Math.round(TITLE_FADE_S * FPS) : mode == 3 ? FPS : 0;
    BufferedImage mix = new BufferedImage(w, h, BufferedImage.TYPE_3BYTE_BGR);
    BufferedImage from = opening || mode == 3 && match == 2 ? null : back[0];   // the return game's heading from black, after the first game's end   // the end credits come in over the last position; the titles from black
    final BufferedImage full = card; BufferedImage lateMix = early == null ? null : new BufferedImage(w, h, BufferedImage.TYPE_3BYTE_BGR);
    int lateAt = n / 2, lateFade = FPS;   // halfway through the titles, over a second
    for (int i = 0; i < n; i++) {
      if (early != null) {   // the date and the players come up together halfway
        if (i < lateAt) card = early;
        else if (i < lateAt + lateFade) {
          Graphics2D lg = lateMix.createGraphics(); lg.drawImage(early, 0, 0, null);
          lg.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) ((i - lateAt + 1) / (double) lateFade))); lg.drawImage(full, 0, 0, null); lg.dispose();
          card = lateMix;
        } else card = full;
      }
      double a = i < fadeIn ? (i + 1) / (double) fadeIn : i >= n - fadeOut ? (n - i) / (double) fadeOut : 1;
      if (opening && stops.isEmpty()) out.markAlpha = i >= n - fadeOut ? (n - i - 1) / (double) fadeOut : 1;   // the version fades with the titles
      if (roll != null) {   // the credits rise from below the strip and go off its top
        Graphics2D gr = mix.createGraphics(); gr.drawImage(card, 0, 0, null);
        int y = (int) Math.round(h - i / (double) FPS * ROLL_PX_S * u);
        gr.setClip(0, stripTop, w, capPx); gr.drawImage(roll, 0, y, null); gr.dispose();
        out.put(mix, 1); continue;
      }
      if (a >= 1) { out.put(card, 1); continue; }
      Graphics2D gr = mix.createGraphics();
      if (i >= n - fadeOut) gr.drawImage(stops.isEmpty() && back[1] != null ? back[1] : back[0], 0, 0, null);   // the titles dissolve into the opening position, the left column coming up as they go (Mark, 29 Nov 2026: "fading out and fading in the leader info area (left) at the same time")
      else if (from != null) gr.drawImage(from, 0, 0, null);
      else { gr.setColor(Color.BLACK); gr.fillRect(0, 0, w, h); }
      gr.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) a)); gr.drawImage(card, 0, 0, null); gr.dispose();
      out.put(mix, 1);
    }
    FilmTour.keep = keep[0];
    if (!stops.isEmpty()) n += FilmTour.play(out, back[0], back[1] != null ? back[1] : back[0], stops, victoryLine(g, first, second), w, h, capH[0], top0[0]);
    frameOut.close();
    if (enc.waitFor() != 0) throw new IOException("ffmpeg failed: " + tail(vlog));
    Part p = new Part(); p.video = dir.resolve("video.mp4").toFile(); p.frames = n;
    // the intro music under the titles and the tour, on into the battle: with a tour, held on until it ends ("|ext=")
    if (opening) { String m = music(sc); if (m != null) p.heard.add(new Object[] { 0L, m + "|g=" + MUSIC_G + "|cut=" + INTRO_CUT_MS + (stops.isEmpty() ? "" : "|ext=" + Math.round(FilmTour.seconds(stops) * 1000)) }); }
    if (mode == 1 && !"0".equals(System.getProperty("endsound"))) p.heard.add(new Object[] { 250L, END_SOUND });   // as the result comes up
    return p;
  }
  /** The title card's line saying what it takes to win: "First to 13 Victory Banners wins", or each army's own target. */
  static String victoryLine(Game g, ccue.engine.Side a, ccue.engine.Side b) {
    boolean wa = g.bannerWin(a), wb = g.bannerWin(b);
    int na = g.bannersNeeded(a), nb = g.bannersNeeded(b);
    if (wa && wb && na == nb && na > 0) return I18n.t("ui.film.target", na);
    List<String> parts = new ArrayList<>();
    for (ccue.engine.Side s : new ccue.engine.Side[] { a, b }) if (g.bannerWin(s) && g.bannersNeeded(s) > 0) parts.add(I18n.t("ui.film.targetSide", I18n.side(g, s), g.bannersNeeded(s)));
    return parts.isEmpty() ? null : parts.size() == 1 ? parts.get(0) : I18n.t("ui.film.targetPair", parts.get(0), parts.get(1));
  }
  // ---------------------------------------------------------------- music (Mark, 25 Nov 2026: "Music for the intro suitable
  // for the period and theme ... and an ending sound effect"). Made by tools/make_film_music.py from nothing (no samples,
  // nobody's rights), so a film can go on YouTube.
  /** The intro styles. The cultures' pieces (tools/make_martial_music.py; Mark, 30 Nov 2026: of 22 sampled he kept 01, 05,
   *  07-14, 20 and 22, and the Gauls' and Germans' were made again without voices), then the first three (hoplite, legion,
   *  east; tools/make_film_music.py), kept so a film can still ask for them by name. */
  static final String[] MUSIC = { "rome", "sparta", "macedon", "successors", "carthage_pipes", "carthage_war", "persia_horns",
      "persia_reed", "steppe_riders", "steppe_drone", "india", "numidia", "gaul", "german", "hoplite", "legion", "east" };
  static final String END_SOUND = "film_end.wav|g=0.2";   // MUSIC_G
  /** Which pieces suit which armies: a culture's pieces, the words in an army's name that make it that culture, and the
   *  art sets that do when its name says nothing (Mark, 30 Nov 2026: Romans of every era 01; Spartans and the Greeks 05;
   *  Macedon 07; the Successors 08; Carthage 09 and 10; Persia 11 and 12; Parthia, Scythia and Armenia 13 and 14;
   *  India 20; Numidia 22); the Gauls, Britons and Iberians and the Germanic tribes one new piece each. Persia and its neighbours of the old East share Persia's pieces. */
  static final String[][] MUSIC_CULTURES = {
    { "rome", "roman|romans|rome|republican|imperial|caesarian|pompeian|sertorian|triumvirate|vitellian|othonian|antonian|senate|populars|latin|italian|samnite|samnites|etruscan|volscian|lucanian|leucanian|messapian|iapygian|sicels|paleoveneti|aristocrats|catilinian|constantine|constantine's|licinius|licinius'|maxentius'|severus'|niger's|albinus'|gordianus|capelianus|legion", "rom|caesar" },
    { "macedon", "macedonian|macedonians|macedonia|lyncestian|alexander", "alex" },
    { "successors", "seleucid|seleucus|ptolemaic|ptolemy|antigonus|antigonid|eumenes|eumenes'|successor|craterus|lysimachus|alcetas|pergamon|pergamene|bithynian", "" },
    { "sparta", "greek|greeks|spartan|spartans|athenian|athenians|theban|thebans|syracusan|syracusans|argive|achaean|epirote|epirot|boeotian|corinthian|thessalian|phocian|messenian|elean|arcadian|acarnanian|ambraciot|tarantine|thurian|italiote|acragantine|leontinian|potidaean|olynthian|ionian|mamertine|cyrenian|cyrenaican|trojan", "grk|greek" },
    { "carthage_pipes|carthage_war", "carthaginian|carthaginians|carthage|punic|phoenician", "car|cath" },
    { "persia_horns|persia_reed", "persian|persians|median|lydian|carian|assyrian|babylonian|elamite|egyptian|egyptians|hittite|sumerian|sumerians|akkadian|amorites|canaan|canaanite|urartu|uruk|kish|lagash|umma|gutians|simurrum|khashan|nabataean|judean|hasmonean|maccabean|cypriot|cyprian", "est" },
    { "steppe_riders|steppe_drone", "parthian|parthians|scythian|scythians|armenian|pontic|mithridatic|tigranian|palmyrene|massagetai|hyrkanian|sarmatian", "" },
    { "india", "indian|indians|mauryan|nandan|kalingan", "" },
    { "numidia", "numidian|numidians|masaesylian|maesulian|mauretanian|moorish", "" },
    { "gaul", "gallic|gaul|gauls|samnite-gaul|celtic|britons|briton|galatian|helvetii|nervii|belgic|aduatuci|iberian|celtiberian|lusitanian|spanish|illyrian|thracian|triballian|slave|slaves|hyperborean", "bar|spa" },
    { "german", "germanic|german|goths|goth|alemanni|alamanni|cimbrian|hunnic", "" },
  };
  /** The intro's sound file: -Dmusic=<a style> for that piece, none (0) for none, else (auto, random) one picked at random
   *  among the pieces that suit the battle's armies (Mark, 30 Nov 2026: "give an option to choose randomly based on
   *  suitable options for the battle itself"): Raphia's Successors 08, Carthage against Rome 09, 10 or 01. */
  /** The most moves one wave of a highlights film walks out together. */
  static final int WAVE_MAX = 12;
  static String music(Scenario sc) {
    String m = System.getProperty("music", "auto").trim().toLowerCase(Locale.ROOT);
    if (m.equals("none") || m.equals("0") || m.equals("off")) return null;
    if (!Arrays.asList(MUSIC).contains(m)) { List<String> c = musicFor(sc); m = c.get(MUSIC_DICE.nextInt(c.size())); }
    return "film_intro_" + m + ".wav";
  }
  static final java.util.Random MUSIC_DICE = new java.util.Random();
  /** The pieces that suit the battle: each army's culture's pieces, by its name, else by its art set; Rome's when none. */
  static List<String> musicFor(Scenario sc) {
    LinkedHashSet<String> out = new LinkedHashSet<>();
    for (ccue.engine.Side sd : ccue.engine.Side.values()) { String c = culture(sc.sideName.get(sd), sc.art.get(sd)); if (c != null) out.addAll(Arrays.asList(c.split("\\|"))); }
    if (out.isEmpty()) out.add("rome");
    return new ArrayList<>(out);
  }
  /** One army's culture's pieces ("a|b"), from the words of its name, else the first art set of its art; null if neither. */
  static String culture(String name, String art) {
    if (name != null) for (String w : name.toLowerCase(Locale.ROOT).split("[^a-z'\\-]+")) for (String[] c : MUSIC_CULTURES) if (!w.isEmpty() && w.matches(c[1])) return c[0];
    if (art != null && !art.isEmpty()) { String a = art.split("\\+")[0]; for (String[] c : MUSIC_CULTURES) if (!c[2].isEmpty() && a.matches("(" + c[2] + ")\\d*")) return c[0]; }
    return null;
  }
  /** The key figures of the battle, side by side: turns, dice rolled, hits scored (and the hits the dice would give on
   *  average), units and leaders lost, and the lucky and unlucky rolls picked out during the game. */
  static List<String[]> stats(Game g, ccue.engine.Side a, ccue.engine.Side b) {
    ccue.engine.Side[] sides = { a, b }; int[] dice = new int[2], hits = new int[2], units = new int[2], leaders = new int[2], lucky = new int[2], unlucky = new int[2];
    double[] expect = new double[2];
    for (Game.Roll r : g.rolls) {
      int i = r.side == a ? 0 : r.side == b ? 1 : -1; if (i < 0) continue;
      if (ccaue.results.GameFigures.initiative(r)) {   // the other side's hit and luck, not its dice (GameFigures.initiative)
        hits[1 - i] += ccaue.results.GameFigures.initiativeHits(r); expect[1 - i] += r.faces.size() * ccaue.results.GameFigures.INITIATIVE_HIT_FACES / 6.0; continue;
      }
      if (r.hitFaces == null || r.hits < 0) continue;
      if (r.title != null && "roll.leaderCheck".equals(r.title.key)) continue;   // battle dice only: a leader casualty check is not one (Mark, 26 Nov 2026)
      dice[i] += r.faces.size(); hits[i] += r.hits; expect[i] += r.faces.size() * r.hitFaces.size() / 6.0;
      String l = luck(g, r); if (l != null) { if (l.startsWith(LUCKY)) lucky[i]++; else unlucky[i]++; }
    }
    for (ccue.engine.Msg m : g.logMsgs()) {
      boolean leader = "log.leaderEliminated".equals(m.key);
      if (!leader && !"log.eliminated".equals(m.key) || m.args.length == 0 || !(m.args[0] instanceof ccue.engine.Msg.P)) continue;
      Piece p = g.piece(((ccue.engine.Msg.P) m.args[0]).id); if (p == null) continue;
      int i = p.side == a ? 0 : p.side == b ? 1 : -1; if (i < 0) continue;
      if (leader) leaders[i]++; else units[i]++;
    }
    // useful orders: units ordered that then moved or fought (Mark, 26 Nov 2026: "useful orders (unit moved and / or
    // combat)"), out of all the units ordered: the record of the turns finished and the turn standing
    int[][] now = g.ordersNow(); int ia = a == ccue.engine.Side.TOP ? 0 : 1, ib = 1 - ia;
    int[] ordered = { g.ordersGiven[ia] + now[ia][0], g.ordersGiven[ib] + now[ib][0] }, useful = { g.ordersUsed[ia] + now[ia][1], g.ordersUsed[ib] + now[ib][1] };
    List<String[]> out = new ArrayList<>();
    // The order (Mark, 28 Nov 2026, the paired lines kept): turns; orders used; bonus dice from cards; First Strike;
    // elephants; battle dice | luckiest; hits scored; (objectives); blocks lost | leaders lost.
    out.add(new String[] { "H", I18n.t("ui.film.stats") });
    // turns each side played: "10 turns each" when equal, else "Turns: Macedonian 10, Persian 9" (Mark, 27 Nov 2026).
    // g.turn() counts both sides' turns, and the side moving when the game ended has not finished its turn
    int ta = g.sideTurns(a) + (g.active() == a ? 1 : 0), tb = g.sideTurns(b) + (g.active() == b ? 1 : 0);
    out.add(new String[] { "B", ta == tb ? I18n.t("ui.film.statTurnsEach", ta) : I18n.t("ui.film.statTurnsSides", I18n.side(g, a), ta, I18n.side(g, b), tb) });
    out.add(new String[] { "B", I18n.t("ui.film.statOrders", I18n.side(g, a), useful[0], ordered[0], I18n.side(g, b), useful[1], ordered[1]) });
    int[] bonus = cardBonusDice(g, a, b);
    if (bonus[0] + bonus[1] > 0) out.add(new String[] { "B", I18n.t("ui.film.statCardDice", I18n.side(g, a), bonus[0], I18n.side(g, b), bonus[1]) });
    // a First Strike line for each army that played one, the army at the top of the screen first (Mark: "whoever gets one
    // or more FS, in order of army top of screen to army bottom of screen"); one line: "Macedonian First Strikes Effective:
    // 1 of 2 (1 banner), 2 blocks taken" (Mark, 27 Nov 2026)
    int[][] fs = firstStrikes(g, a, b);
    for (ccue.engine.Side s : new ccue.engine.Side[] { ccue.engine.Side.TOP, ccue.engine.Side.BOTTOM }) {
      int i = s == a ? 0 : s == b ? 1 : -1;
      if (i < 0 || fs[i][0] == 0) continue;
      List<String> parts = new ArrayList<>();   // the parts that are not zero (Mark, 27 Nov 2026: "Macedonian First Strikes (3): 2 attacks averted, a banner won, 3 blocks taken")
      int averted = fs[i][4] + fs[i][5];
      if (averted > 0) parts.add(fs[i][0] == 1 ? I18n.t("ui.film.fs.avertedOne") : I18n.t("ui.film.fs.averted", averted));   // one played: "Macedonian First Strike: attack averted, ..." (Mark, 27 Nov 2026)
      if (fs[i][1] > 0) parts.add(I18n.t("ui.film.fs.blocks", fs[i][1]));   // blocks before banners (Mark, 27 Nov 2026: "switch banners and blocks")
      if (fs[i][2] > 0) parts.add(I18n.t("ui.film.fs.banners", fs[i][2]));
      String line = fs[i][0] == 1 ? I18n.t("ui.film.statFirstStrikeOne", I18n.side(g, s), String.join(", ", parts))
          : I18n.t("ui.film.statFirstStrike", I18n.side(g, s), fs[i][0], String.join(", ", parts));
      if (parts.isEmpty()) line = line.replaceAll(":\\s*$", "");
      out.add(new String[] { "B", line });
    }
    // the elephants, a line for each army that had any, its elephant figure on the left (Mark, 28 Nov 2026: "Summary lines
    // for elephant at the end (use elephant figures: Rerolls, Retreat Hits ... / totals hits"; "show the side's elephant
    // (1 figure icon) to the left of the line"); after First Strike (Mark, 28 Nov 2026: "Turns, Orders used, Bonus dice,
    // First Strike, Elephants, Battle dice and Luckiest, Hits, Objectives, Blocks and Leaders lost")
    for (ccue.engine.Side s : new ccue.engine.Side[] { ccue.engine.Side.TOP, ccue.engine.Side.BOTTOM }) {
      if (s != a && s != b) continue;
      String[] el = elephantLine(g, s); if (el != null) out.add(el);
    }
    // battle dice and the luckiest side, two halves of one line: hits against those expected, the two sides' margins apart
    String luckiest = "";
    if (expect[0] > 0 && expect[1] > 0) {
      double la = (hits[0] - expect[0]) / expect[0] * 100, lb = (hits[1] - expect[1]) / expect[1] * 100;
      long diff = Math.round(Math.abs(la - lb));
      if (diff > 0) luckiest = I18n.t("ui.film.statLuckiest", I18n.side(g, la > lb ? a : b), diff);
    }
    out.add(new String[] { "P", I18n.t("ui.film.statDice", I18n.side(g, a), dice[0], I18n.side(g, b), dice[1]) + "\t" + luckiest });
    out.add(new String[] { "B", I18n.t("ui.film.statHits", I18n.side(g, a), hits[0], expected(hits[0], expect[0]), I18n.side(g, b), hits[1], expected(hits[1], expect[1])) });
    // objectives: the banners not won by eliminating units or leaders, only when a side has any
    int[] obj = { objectiveBanners(g, a), objectiveBanners(g, b) };
    if (obj[0] + obj[1] > 0) out.add(new String[] { "B", I18n.t("ui.film.statObjectives", I18n.side(g, a), obj[0], I18n.side(g, b), obj[1]) });
    // blocks lost and leaders lost, two halves of one line, last (banners are in the title above)
    out.add(new String[] { "P", I18n.t("ui.film.statBlocks", I18n.side(g, a), ccaue.results.GameFigures.blocksLost(g, a), I18n.side(g, b), ccaue.results.GameFigures.blocksLost(g, b))
        + "\t" + I18n.t("ui.film.statLeaders", I18n.side(g, a), leaders[0], I18n.side(g, b), leaders[1]) });
    // no lucky and unlucky rolls line, no units lost line (Mark, 26 Nov 2026)
    return out;
  }
  /** An army's elephants in figures: {"E", the line, the elephant's art}, or null if it had none. Re-rolls: the swords
   *  rolled again (and the hits they gave); Rampage hits and retreat hits: the enemy's blocks and leaders its Rampages and its
   *  blocked retreats took (apart, Rampage first: Mark, 29 Nov 2026); total hits: every hit its elephants scored, those included. */
  static String[] elephantLine(Game g, ccue.engine.Side s) {
    Piece first = null; for (Piece p : g.pieces()) if (p.side == s && p.kind != null && p.kind.elephant()) { first = p; break; }
    if (first == null) return null;
    int again = 0, againHits = 0, rampage = 0, retreat = 0, total = 0, ownRampage = 0, ownRetreat = 0;
    for (int ri = 0; ri < g.rolls.size(); ri++) {
      Game.Roll r = g.rolls.get(ri);
      if (r.title == null || r.title.args.length == 0) continue;
      boolean ramp = ("roll.rampage".equals(r.title.key) || "roll.trampled".equals(r.title.key)) && r.title.args.length > 1;
      Object who = ramp ? r.title.args[1] : r.title.args[0];
      if (!(who instanceof ccue.engine.Msg.P)) continue;
      Piece e = g.piece(((ccue.engine.Msg.P) who).id); if (e == null || e.side != s || e.kind == null || !e.kind.elephant()) continue;
      if ("roll.leaderCheck".equals(r.title.key)) continue;
      if (ramp) {
        Piece t = r.targetId > 0 ? g.piece(r.targetId) : null; if (t == null) continue;
        int h = r.result != null && r.result.args.length > 0 && r.result.args[0] instanceof Integer ? (Integer) r.result.args[0] : r.result != null && "result.leaderHit".equals(r.result.key) ? 1 : 0;
        // a blocked retreat tramples what stands behind the elephant, its own army's units as a rule: every block it cost
        // counts (Mark, 29 Nov 2026: "No sign of Retreat hits in the end game summary"); a Rampage's, the enemy's only
        boolean trampled = "roll.trampled".equals(r.title.key);
        if (t.side == s) { if (trampled) ownRetreat += h; else ownRampage += h; continue; }
        if (trampled) retreat += h; else rampage += h;
        total += h; continue;
      }
      if (r.hits < 0) continue;
      // only the hits that took effect: no overkill past the blocks the target had (Mark, 29 Nov 2026); the engine rolls a
      // sword again only while the target can still take hits, so every re-roll counted was needed
      int took = DiceEffect.of(g, ri)[0];
      total += took;
      if (r.again > 0 && r.again < r.faces.size()) {
        again += r.faces.size() - r.again;
        int h = 0; if (r.hitFaces != null) for (int i = r.again; i < r.faces.size(); i++) if (r.hitFaces.contains(r.faces.get(i)) || r.faces.get(i) == Types.Face.SWORD) h++;
        // the re-rolls' hits that took effect: those beyond what the first throw already delivered
        againHits += Math.max(0, Math.min(h, took - Math.min(took, r.hits - Math.min(h, r.hits))));
      }
    }
    // two lines (Mark, 29 Nov 2026: chose "B: two coloured lines"): in green what they did to the enemy, then in red what
    // they cost their own army (a block its own Rampage or blocked retreat took is a block lost: a unit destroyed so gives
    // the enemy its banner), or "none" in grey
    List<String> how = new ArrayList<>();
    int battle = total - rampage - retreat;
    // one source only: named without its count again (Mark, 29 Nov 2026: "1 (Rampage) ... it doesn't need 1 repeating")
    int srcs = (battle > 0 ? 1 : 0) + (rampage > 0 ? 1 : 0) + (retreat > 0 ? 1 : 0); String sfx = srcs == 1 ? "Only" : "";
    if (total > 0 && battle > 0) how.add(I18n.t("ui.film.elInBattle" + sfx, battle));
    if (rampage > 0) how.add(I18n.t("ui.film.elRampage" + sfx, rampage));
    if (retreat > 0) how.add(I18n.t("ui.film.elRetreat" + sfx, retreat));
    String br = how.isEmpty() || (how.size() == 1 && battle == total) ? "" : String.join(", ", how);
    String l1 = (total == 0 ? I18n.t("ui.film.elHitNone", I18n.side(g, s)) : I18n.t("ui.film.elHit", I18n.side(g, s), total)) + (br.isEmpty() ? "" : " (" + br + ")");
    // the swords rolled again on a line of their own, so no line runs past the battlefield (Mark, 29 Nov 2026)
    String l0 = again > 0 ? I18n.t("ui.film.elAgainLine", again, againHits) : null;
    int own = ownRampage + ownRetreat; List<String> ownHow = new ArrayList<>();
    String osfx = ownRampage > 0 && ownRetreat > 0 ? "" : "Only";
    if (ownRampage > 0) ownHow.add(I18n.t("ui.film.elRampage" + osfx, ownRampage));
    if (ownRetreat > 0) ownHow.add(I18n.t("ui.film.elRetreat" + osfx, ownRetreat));
    String l2 = own == 0 ? I18n.t("ui.film.elOwnNone") : I18n.t("ui.film.elOwn", own) + " (" + String.join(", ", ownHow) + ")";
    return l0 == null ? new String[] { "E", l1, first.art, l2, own == 0 ? "dim" : "red" }
        : new String[] { "E", l1 + "\n" + l0, first.art, l2, own == 0 ? "dim" : "red" };
  }
  /** Battle dice a side's cards added (Clash of Shields, Mounted Charge, I Am Spartacus...; Mark, 26 Nov 2026: "bonus
   *  dice from cards also"): the "+n <card>" reasons of each roll, read from the game log. */
  static int[] cardBonusDice(Game g, ccue.engine.Side a, ccue.engine.Side b) {
    int[] n = new int[2]; int who = -1;
    for (ccue.engine.Msg m : g.logMsgs()) {
      if ("log.roll".equals(m.key)) {
        who = -1;
        if (m.args.length > 0 && m.args[0] instanceof ccue.engine.Msg.P) { Piece p = g.piece(((ccue.engine.Msg.P) m.args[0]).id); if (p != null) who = p.side == a ? 0 : p.side == b ? 1 : -1; }
        continue;
      }
      if (!"log.diceWhy".equals(m.key) || who < 0 || m.args.length < 2 || !(m.args[1] instanceof ccue.engine.Msg.Join)) continue;
      for (Object o : ((ccue.engine.Msg.Join) m.args[1]).parts)
        if (o instanceof ccue.engine.Msg && "dice.plus".equals(((ccue.engine.Msg) o).key)) {
          Object[] w = ((ccue.engine.Msg) o).args;
          boolean card = w.length > 1 && (w[1] instanceof Card || w[1] instanceof ccue.engine.Msg.K && "dice.epicFirstStrike".equals(((ccue.engine.Msg.K) w[1]).key));   // Epic First Strike's +1 (Mark: "e.g. FS +1")
          if (card && w[0] instanceof Integer) n[who] += (Integer) w[0];
        }
      who = -1;
    }
    return n;
  }
  /** Each side's First Strikes: {played, hits, banners, attacks stopped}, read from the game log: from "plays First
   *  Strike" to the attacker's own roll (or the next turn), the side's first roll's hits, its banners, and "stops". */
  /** Per side {played, blocks taken, banners, effective, of which destroyed, pushed back} (the rest of the effective
   *  ones weakened the attacker with no battle back). A First Strike is effective when it stops the attack
   *  (log.firstStrikeStops), or when it takes blocks and its unit then gets no battle back in that combat (Mark, 27 Nov
   *  2026: "effective might also include weakening a unit with the FS, when the FS unit would have received no battle
   *  back"). The combat runs from the attacker's roll to the attacker side's next roll, the next First Strike or the next
   *  turn; a roll by the striker's side's unit in it is its battle back. */
  static int[][] firstStrikes(Game g, ccue.engine.Side a, ccue.engine.Side b) {
    int[][] n = new int[2][6]; int open = -1, after = -1, took = 0; boolean rolled = false, backed = false; ccue.engine.Side fsSide = null;
    Set<Integer> gone = new HashSet<>();   // pieces eliminated since the First Strike began
    // blocks each piece has, followed through the log, so a strike's blocks taken are the blocks it really took, not its
    // hits (Mark, 27 Nov 2026: Issus' First Strike rolled 2 hits on a unit of 1 block: "1 block taken")
    Map<Integer, Integer> have = new HashMap<>();
    for (Piece p : g.pieces()) have.put(p.id, p.startBlocks > 0 ? p.startBlocks : p.blocks);
    for (ccue.engine.Msg m : g.logMsgs()) {
      boolean fs = "log.firstStrike".equals(m.key) && m.args.length > 0 && m.args[0] instanceof ccue.engine.Side;
      Piece rp = "log.roll".equals(m.key) && m.args.length > 2 && m.args[0] instanceof ccue.engine.Msg.P ? g.piece(((ccue.engine.Msg.P) m.args[0]).id) : null;
      int lost = 0;   // blocks an enemy of the striker lost at this message
      if ("log.loses".equals(m.key) && m.args.length > 2 && m.args[0] instanceof ccue.engine.Msg.P && m.args[2] instanceof Integer) {
        int id = ((ccue.engine.Msg.P) m.args[0]).id; Piece p = g.piece(id);
        if (p != null && p.side != fsSide && m.args[1] instanceof Integer) lost = (Integer) m.args[1];
        have.put(id, (Integer) m.args[2]);
      } else if ("log.rallied".equals(m.key) && m.args.length > 1 && m.args[0] instanceof ccue.engine.Msg.P && m.args[1] instanceof Integer) {
        have.put(((ccue.engine.Msg.P) m.args[0]).id, (Integer) m.args[1]);
      } else if ("log.eliminated".equals(m.key) && m.args.length > 0 && m.args[0] instanceof ccue.engine.Msg.P) {
        int id = ((ccue.engine.Msg.P) m.args[0]).id; Piece p = g.piece(id);
        if (p != null && p.side != fsSide && !p.isLeader()) lost = have.getOrDefault(id, 0);
        have.put(id, 0);
      }
      if (after >= 0) {   // the attack went on after the First Strike: did the striker battle back?
        boolean end = fs || "log.turn".equals(m.key) || (rp != null && rp.side != fsSide && !rp.isLeader());
        if (rp != null && rp.side == fsSide && !rp.isLeader()) backed = true;
        if (end) { if (!backed && took > 0) n[after][3]++; after = -1; }
      }
      if (fs) {
        fsSide = (ccue.engine.Side) m.args[0]; open = fsSide == a ? 0 : fsSide == b ? 1 : -1; rolled = false; took = 0; gone.clear();
        if (open >= 0) n[open][0]++; continue;
      }
      if (open < 0) continue;
      if ("log.turn".equals(m.key)) { open = -1; continue; }
      if (lost > 0) { took += lost; n[open][1] += lost; }
      if ("log.eliminated".equals(m.key) && m.args.length > 0 && m.args[0] instanceof ccue.engine.Msg.P) { gone.add(((ccue.engine.Msg.P) m.args[0]).id); continue; }
      if ("log.firstStrikeStops".equals(m.key)) {   // the attacker destroyed, or pushed back
        n[open][3]++;
        boolean d = m.args.length > 0 && m.args[0] instanceof ccue.engine.Msg.P && gone.contains(((ccue.engine.Msg.P) m.args[0]).id);
        n[open][d ? 4 : 5]++; open = -1; continue;
      }
      if ("log.banner".equals(m.key) && m.args.length > 0 && m.args[0] == fsSide) { n[open][2]++; continue; }
      if (rp != null) {
        if (rp.side != fsSide) { after = open; backed = false; open = -1; continue; }   // the attacker strikes: the First Strike is over
        rolled = true;
      }
    }
    if (after >= 0 && !backed && took > 0) n[after][3]++;
    return n;
  }
  /** Banners a side won or holds for objectives: all of them less those for units, blocks and leaders eliminated (and any
   *  added by hand). */
  static int objectiveBanners(Game g, ccue.engine.Side s) {
    int elim = 0;
    for (ccue.engine.Msg m : g.bannerLog(s)) if (m != null && ELIM_BANNERS.contains(m.key)) elim++;
    return Math.max(0, g.banners(s) - elim);
  }
  static final Set<String> ELIM_BANNERS = new HashSet<>(Arrays.asList("banner.piece", "banner.block", "banner.blockBonus", "banner.leaderBoth", "banner.epicInitiative", "banner.manual", "banner.wagon", "banner.waver"));
  /** How many people played: every name seated (the side players and their field generals), the computer player counted
   *  as one; at least 2 once any side is named. */
  static int playerCount(Map<ccue.engine.Side, String> who) {
    Set<String> n = new LinkedHashSet<>(who.values());
    for (ccue.engine.Side s : ccue.engine.Side.values()) n.addAll(team(s));
    return n.isEmpty() ? 0 : Math.max(2, n.size());
  }
  /** A multiplayer format, whose title card gives how many played: the Epic battlefield (and any Grand Battle), or a
   *  game with more than two seated. */
  static boolean multiplayer(Game g, Map<ccue.engine.Side, String> who) { return g.board.isEpic() || playerCount(who) > 2; }
  /** English "an" before 8, 11, 18 and 80-89 ("An 8-Player Game"); other languages give one form. */
  static boolean startsWithVowelSound(int n) { return n == 8 || n == 11 || n == 18 || (n >= 80 && n < 90); }
  static String side(Game g, ccue.engine.Side s, Map<ccue.engine.Side, String> who) {
    return who.containsKey(s) ? I18n.side(g, s) + " (" + who.get(s) + ")" : I18n.side(g, s);
  }

  /**
   * Films the recorded stretches {@code segs} of the game into {@code work}/video.mp4 (no sound: the sounds made are
   * kept, on this stretch's own clock). {@code continued}: this stretch follows on from another's, so it opens on its
   * first action, not on a held picture of the position.
   */
  /** The film's pace (Mark, 28 Nov 2026: "do we need a video pace ? slow medium fast ? that last Raphia seemed fast"):
   *  how long each step is held to be read, against the 0.1.207 films (Fast). Medium, the default, holds a fifth longer,
   *  Slow half as long again. The moves, dice and fights themselves always run at their true speed. Possibly core. */
  static double pace() {
    if ("1".equals(System.getProperty("fast"))) return 0.5;   // the old test switch
    String p = System.getProperty("pace", "medium");
    return "slow".equals(p) ? 1.5 : "fast".equals(p) ? 1.0 : 1.2;
  }
  public static final String[] PACES = { "slow", "medium", "fast" };
  static Part filmPart(Scenario sc, List<String> hist, List<int[]> segs, Path work, String ff, boolean continued) throws Exception {
    Part part = new Part();
    List<Object[]> heard = new ArrayList<>(); Sounds.heardInFilm = heard;   // ... onto the video's own sound track (22 Nov 2026)
    Clock.startFilm(FILM_T0); ccue.ui.CloseUpCamera.clock = Clock::now;   // the battle close-up on the film clock too
    int w = Integer.getInteger("w", 2560) & ~1, h = Integer.getInteger("h", 1440) & ~1;   // 1440p: the fine detail stays sharp, and YouTube streams 1440p uploads at a higher bitrate (Mark, 27 Nov 2026)
    double speed = pace();
    int total = 0; for (int[] sg : segs) total += sg[1] - sg[0];
    Game g = new Game(sc, new Random(0));
    final GameFilm[] f = new GameFilm[1];
    SwingUtilities.invokeAndWait(() -> { f[0] = new GameFilm(g, w, h, speed); f[0].fadeSideIn = !continued && ff != null && "0".equals(System.getProperty("titles")); });   // after the titles (and tour) the left column is up already: it came in as they faded
    File vlog = work.resolve("ffmpeg-video.log").toFile();
    // a report's stills only (GameReport, no ffmpeg needed): the frames are drawn and the wanted ones kept, nothing encoded
    Process enc = ff == null ? null : new ProcessBuilder(ff, "-y", "-loglevel", "error", "-f", "rawvideo", "-pix_fmt", "bgr24", "-s", w + "x" + h, "-r", "" + FPS,
        "-i", "-", "-vf", "format=yuv420p", "-c:v", "libx264", "-preset", "fast", "-crf", "21", "-threads", System.getProperty("part.out") != null ? "1" : "0", "video.mp4")
        .directory(work.toFile()).redirectOutput(ProcessBuilder.Redirect.DISCARD).redirectError(vlog).start();
    OutputStream frameOut = enc == null ? java.io.OutputStream.nullOutputStream() : new BufferedOutputStream(enc.getOutputStream(), 1 << 22); Frames out = frames(frameOut);
    out.markAlpha = 0;   // no watermark during the battle: only over the opening and the end
    int done = 0, applied = 0; boolean first = true; List<String> shown = Collections.emptyList();
    boolean fightTold = false;   // the strip's last paragraph tells the fight now going on: its later steps run on after it
    Set<Integer> silent = silent(hist);
    // the commentary (Mark, 23 Nov 2026: "script it as a commentary on how the game was played"); -Dcaptions=log keeps the battle log
    StoryReader story = "log".equals(System.getProperty("captions")) ? null : new StoryReader(sc, hist);
    filmStory = story;
    try {
      List<int[]> whole = segments(System.getProperty("film.segs"), hist.size());
      for (int[] sg : segs) {
        fightTold = false;   // a new stretch: its first lines never run on from the last one's
        // a stretch left out before this one: where the film's previous stretch ended. A part of the film made side by
        // side starts from the beginning, so it plays up to there first (Mark, 25 Nov 2026: the segue at the join of two
        // parts was missing: "the segues aren't really there at all")
        int prevEnd = applied > 0 ? applied : -1;
        if (applied == 0) for (int k = 1; k < whole.size(); k++) if (whole.get(k)[0] == sg[0]) prevEnd = whole.get(k - 1)[1];
        boolean gap = prevEnd > 0 && sg[0] > prevEnd;
        if (gap && applied == 0) { while (applied < prevEnd) g.applyRecorded(Action.decode(hist.get(applied++))); first = false; }   // the segue opens it, not "already on screen"
        // a stretch left out that ends part way through a turn picks up at that turn's card instead: the card is played to
        // the screen and what it ordered follows it, never summarised in the segue before the card is seen (Mark, 29 Nov 2026:
        // "if you are segueing into a card play ... don't show those summarising actions until the card is displayed")
        if (gap && Boolean.getBoolean("film.debug")) { int k = cardPlayBefore(hist, prevEnd, sg[0]); StringBuilder tb = new StringBuilder(); if (story != null) for (ccue.film.Story.Event e : story.story.events) if (e.kind == ccue.film.Story.Kind.TURN && e.step > prevEnd - 3 && e.step <= sg[0] + 3) tb.append(e.step).append(' '); System.out.println("GAP " + prevEnd + ".." + sg[0] + " at=" + hist.get(sg[0]).split("\\|")[0] + " card=" + k + (k >= 0 ? ":" + hist.get(k) : "") + " turns=" + tb); }
        if (gap && g.epic == null && story != null && !hist.get(sg[0]).startsWith(Action.Type.PLAY_CARD.name())) {
          int k = cardPlayBefore(hist, prevEnd, sg[0]);
          boolean sameTurn = k >= 0; for (ccue.film.Story.Event e : story.story.events) if (e.kind == ccue.film.Story.Kind.TURN && e.step > k + 1 && e.step <= sg[0]) sameTurn = false;
          if (sameTurn && k > prevEnd && k < sg[0]) { if (Boolean.getBoolean("film.debug")) System.out.println("SEGUE-TO-CARD " + sg[0] + " -> " + k); total += sg[0] - k; sg[0] = k; }   // the card's steps count too (Mark, 2 Dec 2026: "step 140 of 135")
        }
        // a short quiet run (two turns or fewer) is not left out with a story card longer than the turns themselves: it
        // plays through, a turn at a time, as arrows for the moves and the attacks with their results at the targets,
        // into the action that follows (Mark, 26 Nov 2026: "consolidate short runs of quiet turns ... this needs to run
        // as one sequence - movement or attack arrows perhaps - with local legends where little happens and one
        // animation showing the main action? Where ... the scrolling summary takes longer than the turn sequence, it is
        // not worth it")
        if (gap && story != null && turnsIn(story, prevEnd, sg[0]) <= QUIET_RUN_TURNS) {
          quietRun(f[0], g, hist, prevEnd, sg[0], story, out, silent);
          applied = sg[0]; gap = false;
        }
        Map<Integer, Board.Hex> was = new HashMap<>();   // the positions before a stretch left out, for the segue's arrows
        if (gap) for (Piece pc : g.pieces()) if (!pc.gone && pc.hex != null) was.put(pc.id, pc.hex);
        Map<Integer, Integer> blocks0 = blocksNow(g);   // and the blocks, so losses meanwhile fall during the segue, not before it
        int turn0 = g.turn(); Map<ccue.engine.Side, Integer> banners0 = new EnumMap<>(ccue.engine.Side.class);
        for (ccue.engine.Side sd : ccue.engine.Side.values()) banners0.put(sd, g.banners(sd));
        int interRolls0 = g.rolls.size();
        while (applied < sg[0]) g.applyRecorded(Action.decode(hist.get(applied++)));
        Sounds.heardAll(g);   // the steps left out are not heard as the board jumps (core "A film is heard as it is seen")
        List<String> opening = new ArrayList<>();
        // the story of the stretch left out, told from the game (Mark, 25 Nov 2026: "summarise what has been skipped and
        // give the viewer a chance to read it. Make the story more interesting"): on a card over the battlefield, then the
        // arrows and the banners; the log keeps it
        List<String> tale0 = story != null && !was.isEmpty() ? story.interlude(prevEnd, sg[0], g, was, turn0) : null;
        // how the blocks that fall over the interlude were lost, told before they come off (Mark, 30 Nov 2026: "If hits
        // occur during an interlude - please summaries how - just before you remove those blocks")
        final String hitsLine = tale0 != null ? interludeHits(g, interRolls0, blocks0) : null;
        if (hitsLine != null) tale0.add(Math.min(1, tale0.size()), hitsLine);
        String what = story != null && prevEnd > 0 ? story.fighting(prevEnd, sg[0]) : I18n.t("ui.story.what.manoeuvre");   // manoeuvre, skirmishing, inconclusive melee...
        // one turn left out: one heading for it and the turn the film picks up ("Turns 5–6"), and the scroll opens with
        // that headline and the summary, two lines at most (Mark, 26 Nov 2026: "if the video scene being skipped and it's
        // just 1 turn, the heading for that turn should be combined e.g. turn 5 - 6 ... - include the headline and summary
        // in opening part of the scroll (max two lines)"); the card over the battlefield still tells it all
        boolean oneTurn = tale0 != null && g.turn() == turn0 + 1;
        // a part of the film made side by side that starts inside a stretch carries straight on from the part before: no
        // bridge (it would tell again what was just shown), the stretch's last lines in the scroll as they were, and the
        // board settled as it stands, so the last action is not played a second time (Mark, 28 Nov 2026: "elephants vs
        // mediums ... shown twice for the same event")
        int midFrom = -1; if (continued && first) for (int[] ws : whole) if (ws[0] < sg[0] && sg[0] <= ws[1]) midFrom = ws[0];
        if (midFrom >= 0) {
          if (story != null) { List<String> back = new ArrayList<>(); for (int k = midFrom; k < sg[0]; k++) { List<String> l = story.lines.get(k); if (l != null) back.addAll(l); } opening.addAll(back.subList(Math.max(0, back.size() - 8), back.size())); }
        }
        else if (oneTurn) { }   // the heading over the battlefield and the story across the strip: not again in the log
        else if (tale0 != null) { }   // told across the strip, not again in the log
        else if (prevEnd > 0 && !gap) { }   // played through as a quiet run: the scroll has it already
        else {
          opening.add(story != null && sg[0] > 0 ? story.bridge(before(sg[0]), sg[0]) : I18n.cap(I18n.t("ui.film.resume", tn(g, g.turn()))));
          if (!was.isEmpty()) opening.addAll(skipped(g, turn0, banners0, what));
        }
        List<String> skipHead = was.isEmpty() ? Collections.<String>emptyList() : headOver(g, turn0, banners0, what);
        final List<String> tale;   // the story opens with the stretch's heading (Mark, 29 Nov 2026: "you can include the turn heading in the scrolling report as well")
        if (tale0 != null && !skipHead.isEmpty()) { List<String> t2 = new ArrayList<>(); t2.add(TALE_HEAD + skipHead.get(0)); t2.addAll(tale0); tale = t2; } else tale = tale0;
        // picking up part way through a turn: the story ends naming the card in play, which fades in as it does
        final String inPlay = tale != null && !was.isEmpty() ? cardsInPlay(g) : null;
        if (inPlay != null) tale.add(inPlay);
        List<double[]> arrows = segue(f[0], g, was, tale != null ? new ArrayList<>() : opening);
        final int readMs = tale == null || arrows == null ? 0 : f[0].taleMs(tale);
        for (int i = sg[0]; i <= sg[1]; i++) {   // the first frame of a stretch is the position it starts from
          Action act = null; int step0 = applied, rolls0 = g.rolls.size(), lines0 = g.logMsgs().size(), cardDice0 = g.cardDice().size();
          int group = 0;
          if (i == sg[0] + 1 && arrows != null) SwingUtilities.invokeAndWait(() -> { f[0].p.board.segue = null; f[0].interludeEnds(); });   // the battle goes on: the arrows go, the card comes back
          if (i == sg[0] && !was.isEmpty() && arrows == null) SwingUtilities.invokeAndWait(() -> { f[0].noteText = null; f[0].p.board.filmJump(); });   // a jump with nothing to show moved
          if (i == sg[0] && midFrom >= 0) SwingUtilities.invokeAndWait(() -> f[0].p.board.filmJump());   // carried on from the part before: already played there
          if (i == sg[0] && arrows != null) {
            // the intermission: the battle's music fades in under it and out again, and an army marches as the arrows
            // are drawn (Mark, 25 Nov 2026: "whilst you are intermissioning, fade in the music and then fade it out. if
            // there are manoeuvre arrows - a marching sound as the arrows display")
            long at0 = Clock.now(), dur = Math.max(readMs, segueMs(arrows, g, banners0));
            String mu = music(sc); if (mu != null) Sounds.filmSound(mu + "|g=" + (0.45 * MUSIC_G) + "|len=" + dur + "|fade=" + Math.min(2500, dur / 3), at0);
            int moved = 0; for (double[] m : arrows) if (m[5] == 0) moved++;
            if (moved > 0) Sounds.filmSound("snd_march.wav|g=0.8|len=" + (BoardCanvas.SEGUE_LEAD + BoardCanvas.SEGUE_MOVE + 1400) + "|fade=500", at0 + (readMs > 0 ? 600 : 0));
          }
          if (i == sg[0] && arrows != null) { final List<String> sh = skipHead; SwingUtilities.invokeAndWait(() -> { f[0].p.board.keepZoom = false; if (f[0].p.board.camera.active()) f[0].p.board.camera.cancel(); f[0].p.board.filmJump(); f[0].p.board.segue = arrows; for (double[] ar : arrows) if (ar.length > 6 && ar[5] == 0) { Piece gp = g.piece((int) ar[6]); if (gp.gone || gp.hex == null) f[0].p.board.escapeGhosts.put(gp.id, gp); } f[0].p.board.segueAt = Clock.now() + (readMs > 0 ? 600 : 0); f[0].showTale(tale, readMs); long fallAt = f[0].p.board.segueAt + BoardCanvas.crossAt(new double[0], BoardCanvas.firstMoves(arrows)); int hk = hitsLine == null || tale == null ? -1 : tale.indexOf(hitsLine); if (hk >= 0 && readMs > 0) fallAt = Math.max(fallAt, f[0].taleParaAt(hk) + HITS_READ_MS); f[0].p.board.jumpFalls = falls(g, blocks0, null, fallAt); f[0].segueBanners(banners0, arrows, Clock.now() + (readMs > 0 ? 600 : 0)); f[0].showHeadline(sh); f[0].headDone = Clock.now() + Math.max(readMs, segueMs(arrows, g, banners0)) - HEAD_STAY - HEAD_FADE; f[0].interludeStarts(inPlay != null && readMs > 0 ? Math.max(Clock.now() + CARD_FADE_MS, f[0].taleParaAt(tale.size() - 1) + 400) : Long.MAX_VALUE); }); }
          if (i > sg[0]) {
            boolean quiet = silent.contains(applied);
            act = Action.decode(hist.get(applied++));
            if (quiet) { g.applyRecorded(act); done++; System.out.println("PROGRESS " + done + " " + total); continue; }   // taken back, or a table note: not filmed
            { final boolean slipNow = slipPlace(g, act) != null; SwingUtilities.invokeAndWait(() -> { if (!slipNow) f[0].p.board.slipHexes = null; }); }
            if (act.type == Action.Type.ATTACK || act.type == Action.Type.BONUS_ATTACK) preZoom(f[0], g, act, shown, out);   // the attacker is chosen: the close-up begins
            if (slipPlace(g, act) != null) slipZoom(f[0], g, act, shown, out);   // a log slip: the film goes straight to it
            if (story != null && story.pow.containsKey(applied - 1) && "B".equals(story.pow.get(applied - 1)[2])) powLead(f[0], story.pow.get(applied - 1), shown, out);   // called out before it happens
            if (story != null && story.pow.containsKey(applied - 1) && "R".equals(story.pow.get(applied - 1)[2])) {   // called out as the Rampage begins, after the attack's dice
              final String[] pw = story.pow.get(applied - 1); final GameFilm fr = f[0];
              SwingUtilities.invokeAndWait(() -> { BoardCanvas.rampLeadMs = POW_LEAD_MS; BoardCanvas.rampLead = () -> fr.showPow(pw); });
            }
            Point2D[] step = act.type == Action.Type.MOVE ? moveStep(f[0], g, act) : null; List<Board.Hex> starts = new ArrayList<>();
            if (step != null) starts.add(g.piece(act.intArg(0)).hex);
            // a retreat or an advance out of a hex in the combat balloon: the balloon closes first, so its hex is never seen
            // emptying in it (Mark, 29 Nov 2026: "i still saw that same empty hex in a combat balloon ... ranged combat")
            // within the balloon's view the balloon stays and the unit is seen moving in it; out of it, the balloon closes
            // first and opens no more for that unit (Mark, 29 Nov 2026: "If a retreat (and any take ground) is within the
            // combat balloon, keep the balloon on screen until it completes, if it is not, then remove it")
            // any step that takes a unit of the fight out of the balloon's view (a retreat chosen, or a retreat's first hex
            // taken with the flags, an evade, ground taken) is tried on a copy first: the balloon closes before it moves
            boolean[] open = new boolean[1];
            if (enc != null) {
              final Action ra = act; Integer[] ids = new Integer[2]; boolean[] live = new boolean[1];
              SwingUtilities.invokeAndWait(() -> { BoardCanvas b = f[0].p.board; live[0] = b.balloonOn() && b.bClose < 0; ids[0] = b.bIdA; ids[1] = b.bIdB; });
              Integer out0 = null; boolean leaves = false;
              if (live[0] && (ids[0] != null || ids[1] != null)) {
                Game cp = g.copyOrReplay();
                if (cp != null) {
                  cp.applyRecorded(ra);
                  for (Integer id : ids) {
                    Piece now = id == null ? null : g.piece(id), then = id == null ? null : cp.piece(id);
                    if (now == null || then == null || then.gone || then.hex == null || then.hex.equals(now.hex)) continue;
                    final Board.Hex to = then.hex; boolean[] in = new boolean[1];
                    SwingUtilities.invokeAndWait(() -> in[0] = f[0].p.board.inBalloonView(to));
                    if (!in[0]) { leaves = true; out0 = id; }
                  }
                }
              }
              if (leaves) {
                final Integer who = out0;
                SwingUtilities.invokeAndWait(() -> { BoardCanvas b = f[0].p.board; b.leavingBalloon(who); open[0] = b.balloonOn();
                  if (Boolean.getBoolean("film.debug")) System.out.println("PRECLOSE step=" + g.historySize() + " unit=" + who + " t=" + (Clock.now() - b.bStart));
                  if (open[0] && b.bClose < 0) b.bClose = Clock.now(); });
              for (int k = 0; open[0] && k < (BoardCanvas.B_OUT + STEP_MS) / STEP_MS; k++) {
                final BufferedImage[] fr = new BufferedImage[1];
                SwingUtilities.invokeAndWait(() -> { Clock.advance(STEP_MS); f[0].p.board.filmTick(); fr[0] = f[0].frame(f[0].scrolled != null ? f[0].scrolled : Collections.<String>emptyList(), false); });
                out.put(fr[0], 1);
              }
              }
            }
            g.applyRecorded(act); done++;
            // units moving together, the same step side by side (Double Time, a Line Advance...), move as one (Mark,
            // 22 Nov 2026: "if a group of units moves together ... select them as one and move them as one")
            while (step != null && i < sg[1] && applied < hist.size()) {
              Action nx = Action.decode(hist.get(applied));
              if (silent.contains(applied)) { g.applyRecorded(nx); applied++; i++; done++; continue; }
              if (nx.type != Action.Type.MOVE) break;
              Point2D[] st = moveStep(f[0], g, nx); Board.Hex from = g.piece(nx.intArg(0)).hex;
              // highlights films: a run of moves is one wave, walked out together in one hold, up to WAVE_MAX (as CCN, Mark
              // 17 Dec 2026: "the overview needs to be more aggressive in summarising the longer movement sequences")
              if (st == null || group + 1 >= WAVE_MAX || !"highlights".equals(System.getProperty("mode")) && (st[0].distance(step[0]) > 2 || !nextTo(g, from, starts))) break;
              starts.add(from); g.applyRecorded(nx); applied++; i++; done++; group++;
            }
            // a retreat or evade of several hexes, one movement through each hex (Mark, 24 Nov 2026: "do retreat & evade
            // steps in one movement ... animate along the line of retreat / evade, so that each hex is seen to be moved
            // through by the unit/leader")
            // and a breakthrough's advance with the cavalry's extra hex, the same ("same for breakthrough when an extra hex
            // is moved and for any other multi-hex movements")
            while (isRetreat(act) && i < sg[1] && applied < hist.size()) {
              Action nx = Action.decode(hist.get(applied));
              if (silent.contains(applied)) { g.applyRecorded(nx); applied++; i++; done++; continue; }
              if (!isRetreat(nx) || (nx.type == Action.Type.ADVANCE) != (act.type == Action.Type.ADVANCE)) break;
              g.applyRecorded(nx); applied++; i++; done++; group++;
            }
            // a retreat the log's players did not make (holdRetreats): its note is applied with it, so the unit is seen to
            // stay where it is, ringed, with the note, and no retreat line is drawn (Mark, 1 Dec 2026)
            Integer heldId = null;
            if (i < sg[1] && applied < hist.size()) {
              Action nx = Action.decode(hist.get(applied));
              if (placesBack(nx)) {
                int pid = nx.intArg(1); Board.Hex back = nx.hex(2); boolean retreated = false;
                for (int k = lines0; k < g.logMsgs().size(); k++) { ccue.engine.Msg m = g.logMsgs().get(k);
                  if (m.key.equals("log.retreats") && m.args.length > 1 && m.args[0] instanceof ccue.engine.Msg.P && ((ccue.engine.Msg.P) m.args[0]).id == pid && back.equals(m.args[1])) retreated = true; }
                if (retreated) {
                  g.applyRecorded(nx); applied++; i++; done++; heldId = pid;
                  final Board.Hex at = back; final int sel = pid;
                  SwingUtilities.invokeAndWait(() -> { BoardCanvas b = f[0].p.board; b.keepZoom = false; b.selected = sel; b.slipFocus(at, at); b.slipHexes = new Board.Hex[] { at, null }; });
                }
              }
            }
            if (isRetreat(act)) {
              Map<Integer, List<Board.Hex>> paths = new HashMap<>();
              for (int k = lines0; k < g.logMsgs().size(); k++) {
                ccue.engine.Msg m = g.logMsgs().get(k);
                if (!Sounds.STEP_KEYS.contains(m.key) || m.args.length < 3 || !(m.args[0] instanceof ccue.engine.Msg.P)) continue;
                if (!(m.args[1] instanceof Board.Hex) || !(m.args[2] instanceof Board.Hex)) continue;
                List<Board.Hex> pth = paths.computeIfAbsent(((ccue.engine.Msg.P) m.args[0]).id, x -> new ArrayList<>());
                if (pth.isEmpty()) pth.add((Board.Hex) m.args[1]);
                if (!pth.get(pth.size() - 1).equals(m.args[2])) pth.add((Board.Hex) m.args[2]);
              }
              if (heldId != null) paths.remove(heldId);
              SwingUtilities.invokeAndWait(() -> f[0].p.board.filmPaths.putAll(paths));
            }
            // the units ordered one after another, one step with one line (Mark, 23 Nov 2026: "Summarise large numbers of
            // units eg 5 Medium infantry units and 1 Immortals unit ordered")
            while (act.type == Action.Type.ORDER && i < sg[1] && applied < hist.size()) {
              Action nx = Action.decode(hist.get(applied));
              if (silent.contains(applied)) { g.applyRecorded(nx); applied++; i++; done++; continue; }
              if (nx.type != Action.Type.ORDER) break;
              g.applyRecorded(nx); applied++; i++; done++;
            }
          }
          final int moving = group;
          int newRolls = g.rolls.size() - rolls0; int newLines = g.logMsgs().size() - lines0;
          List<String> caption = new ArrayList<>();
          if (act == null) caption.addAll(sg[0] == 0 ? Collections.singletonList(sc.name + (sc.date.isEmpty() ? "" : " (" + sc.date + ")")) : opening);
          boolean toldBefore = fightTold;
          if (act == null) fightTold = false;
          if (story != null) for (int k = step0; k < applied; k++) {   // each action its own paragraph (a card, each attack); a fight's later steps carry its paragraph on
            Action ak = Action.decode(hist.get(k));
            boolean fight = ak.type == Action.Type.ATTACK || ak.type == Action.Type.BONUS_ATTACK, later = CARRIES_ON.contains(ak.type);
            if (fight || !later) fightTold = false;   // a new fight, or something else: nothing to run on from
            List<String> l = story.lines.get(k); if (l == null || l.isEmpty()) continue;
            List<String> r = runOn(l);
            String c0 = r.get(0), prev = caption.isEmpty() ? null : caption.get(caption.size() - 1);
            boolean plain0 = c0 != null && !c0.isEmpty() && !c0.startsWith(LUCKY) && !c0.startsWith(UNLUCKY) && !c0.startsWith(SLIP);
            if (later && fightTold && plain0 && prev != null && !prev.isEmpty() && !prev.startsWith(LUCKY) && !prev.startsWith(UNLUCKY) && !prev.startsWith(SLIP)) {
              caption.set(caption.size() - 1, prev + " " + c0); caption.addAll(r.subList(1, r.size()));
            } else caption.addAll(r);
            if (fight || later) fightTold = true;
          }
          else caption.addAll(captionLines(g, lines0, rolls0));
          if (story != null) newLines = caption.size();
          if (story != null && act != null && toldBefore && CARRIES_ON.contains(Action.decode(hist.get(step0)).type) && !caption.isEmpty()) { String c0 = caption.get(0);
            if (c0 != null && !c0.isEmpty() && !c0.startsWith(LUCKY) && !c0.startsWith(UNLUCKY) && !c0.startsWith(SLIP)) caption.set(0, RUNS_ON + c0); }
          double from = out.seconds();
          { // the film clock kept to the pictures (Mark, 22 Nov 2026: the sound ran ahead of the units): each step's first
            // frame is on screen for a frame's time, so the clock is set to where the film is, or it gains a frame a step
            long want = FILM_T0 + Math.round(from * 1000), now = Clock.now();
            if (want > now) SwingUtilities.invokeAndWait(() -> Clock.advance(want - now));
            if (Boolean.getBoolean("film.debug")) System.out.println("STEP " + i + " t=" + from + " clock=" + (Clock.now() - FILM_T0) + " " + (act == null ? "-" : act.type) + " +" + (applied - step0) + " cap=" + caption.size() + " rolls=" + newRolls);
          }
          // the action as it plays: its first frame takes it in (and starts its moves, close-up, volleys and sounds),
          // then a frame every STEP_MS of the film clock until all of it has played out
          final BufferedImage[] im = new BufferedImage[1]; final boolean[] busy = new boolean[1];
          boolean want = false; if (stillSteps != null) for (int k = step0; k < applied; k++) if (stillSteps.contains(k)) want = true;
          BufferedImage still = null; final long stepClock = Clock.now();
          if (story != null && act != null) { List<String> hl = new ArrayList<>(); for (int k = step0; k < applied && hl.size() < 2; k++) { List<String> l = story.headlines.get(k); if (l != null) for (String x : l) if (hl.size() < 2) hl.add(x); } final List<String> hf = hl; SwingUtilities.invokeAndWait(() -> f[0].showHeadline(hf)); }
          SwingUtilities.invokeAndWait(() -> { f[0].p.board.moveWindow = 3 + moving; im[0] = f[0].frame(caption, true); f[0].p.board.moveWindow = 3; busy[0] = f[0].p.board.filmTick(); });
          if (act != null) { final int r0 = rolls0, d0 = cardDice0; SwingUtilities.invokeAndWait(() -> luckSounds(g, r0, d0)); }
          if (act == null && first && continued) { first = false; continue; }   // this stretch follows on: the position is already on screen
          first = false;
          out.put(im[0], 1);
          if (act == null && arrows != null && Boolean.getBoolean("film.debug")) segueCheck(f[0], g, blocks0, "segue to " + tn(g, g.turn()));
          final int segMs = act == null && arrows != null ? Math.max(readMs, segueMs(arrows, g, banners0)) : 0;
          if (act == null && arrows != null && enc != null) for (int k = 0; k < segMs / STEP_MS; k++) {   // the segue plays out: arrows drawn, banners fly, the headline holds
            SwingUtilities.invokeAndWait(() -> { Clock.advance(STEP_MS); f[0].p.board.filmTick(); im[0] = f[0].frame(caption, false); });
            out.put(im[0], 1);
          }
          final boolean quiet = act != null && story != null && caption.isEmpty() && newRolls == 0 && act.type != Action.Type.MOVE && act.type != Action.Type.ATTACK;
          if (act != null) { final Board.Hex[] nx = nextFight(g, hist, applied, sg[1]); SwingUtilities.invokeAndWait(() -> { BoardCanvas b = f[0].p.board; if (nx != null) b.keepZoomFor(Clock.now() + 4000); else b.keepZoom = false; if (b.slipHexes != null && b.camera.active()) b.keepZoomFor(Clock.now() + 4000); busy[0] = busy[0] && b.busy(); }); }   // a log slip's close-up stays while it is read
          for (int ms = 0; busy[0] && ms < (quiet ? 300 : MAX_ANIM_MS); ms += STEP_MS) {
            SwingUtilities.invokeAndWait(() -> {
              Clock.advance(STEP_MS);
              busy[0] = f[0].p.board.filmTick() || Clock.pending();
              im[0] = f[0].frame(caption, false);
            });
            out.put(im[0], 1);
            // a report's still: the result in view, the balloon still open, the dice down and the blocks going over
            if (want && still == null) { BoardCanvas b = f[0].p.board; if (b.resultsAt >= stepClock && Clock.now() >= b.resultsAt + 700) still = im[0]; }
          }
          if (Boolean.getBoolean("film.debug")) { BoardCanvas b = f[0].p.board; System.out.println("ANIM " + (out.seconds() - from) + " busy=" + b.busy() + " moving=" + b.moving.size() + " anims=" + b.anims.size() + " losses=" + b.losses.size() + " pend=" + Clock.pending() + " results=" + (Clock.now() < b.resultsAt) + " closeUp=" + b.closeUp()); }
          if (want) keepStill(still != null ? still : im[0], step0, applied, caption, g.turn(), f[0]);
          SwingUtilities.invokeAndWait(() -> f[0].headlineDone());
          // then its result, held to be read: the film clock runs on with it (a sound still to come is heard in time)
          double played = out.seconds() - from;
          // a step that adds nothing to read and rolls nothing (a Field General picked, moves done, a choice declined) is
          // passed over quickly: held, they were the film's dead pauses (Mark, 24 Nov 2026: "extended pauses in 2 or 3 areas")
          double t = act == null ? (arrows != null ? 0.3 : sg[0] == 0 && !"0".equals(System.getProperty("titles")) ? 0.5 : 2.5) * speed : quiet ? 0.2 * speed : f[0].hold(act, newRolls, newLines, played, words(caption));
          if (slipIn(caption) != null) t += NOTE_EXTRA_MS / 1000.0;   // a rules note: a second longer (Mark, 1 Dec 2026)
          if (i == sg[1] && g.phase() == Game.Phase.OVER) t += 1.0;   // the last action held a second longer before the result fades in (Mark, 1 Dec 2026)
          int n = Math.max(1, (int) Math.round(t * FPS));
          if (story != null && act != null) for (int k = step0; k < applied; k++) { String[] pw = story.pow.get(k); if (pw != null && !"R".equals(pw[2]) && (k > step0 || !"B".equals(pw[2]))) { SwingUtilities.invokeAndWait(() -> f[0].showPow(pw)); break; } }   // with its dice
          SwingUtilities.invokeAndWait(() -> { BoardCanvas.rampLead = null; f[0].noteEndsAt(Clock.now() + (long) n * STEP_MS); f[0].powEndsAt(Clock.now() + (long) n * STEP_MS); });   // a rules note goes with its step, never into the next (an interlude)
          // a battle still to be decided keeps its close-up into the next step (it is not closed and opened again)
          SwingUtilities.invokeAndWait(() -> { BoardCanvas b = f[0].p.board; if (b.battleOpen()) { b.camera.holdUntil(Clock.now() + (long) n * STEP_MS + 2500); b.bHold = Math.max(b.bHold, Clock.now() + (long) n * STEP_MS + 2500); } if (b.keepZoom) b.camera.holdUntil(Clock.now() + (long) n * STEP_MS + 1500); });
          if (enc == null) {   // a report's stills only: nothing is encoded, so the hold is just time passing
            SwingUtilities.invokeAndWait(() -> { Clock.advance((long) n * STEP_MS); f[0].p.board.filmTick(); });
          }
          else if (!f[0].scrolling) {   // a headline fading is drawn frame by frame, then the picture held
            int live = 0;
            while (live < n && (f[0].headlineShowing() || f[0].noteShowing() || f[0].powShowing() || !f[0].flights.isEmpty() || f[0].p.board.dustLeft())) {
              SwingUtilities.invokeAndWait(() -> { Clock.advance(STEP_MS); f[0].p.board.filmTick(); im[0] = f[0].frame(caption, false); });
              out.put(im[0], 1); live++;
            }
            final int rest = n - live;
            if (rest > 0) { SwingUtilities.invokeAndWait(() -> Clock.advance((long) rest * STEP_MS)); out.put(im[0], rest); }
          }
          else {   // a long caption scrolls up during the hold, and the hold lasts until its last line has been read
            int left = n, extra = 0;
            while ((left > 0 || f[0].scrolling) && extra < 30 * FPS) {
              SwingUtilities.invokeAndWait(() -> { Clock.advance(STEP_MS); f[0].p.board.filmTick(); im[0] = f[0].frame(caption, false); });
              out.put(im[0], 1); if (left > 0) left--; else extra++;
              if (!f[0].scrolling && left == 0) break;
            }
            if (f[0].overflow) {   // the last lines of a long step stay a moment
              int tail = (int) Math.round(1.5 * FPS * speed);
              SwingUtilities.invokeAndWait(() -> Clock.advance((long) tail * STEP_MS)); out.put(im[0], tail);
            }
          }
          if (!caption.isEmpty()) part.subs.add(new Object[] { from, out.seconds(), unmarked(String.join("\n", caption)) });
          shown = caption;
          System.out.println("PROGRESS " + done + " " + total);
        }
      }
      frameOut.close();
    } catch (IOException e) {
      if (enc == null) throw e;
      System.out.println("ERROR the video could not be written: " + e + " " + tail(vlog)); System.exit(1);
    }
    if (enc != null && enc.waitFor() != 0) { System.out.println("ERROR ffmpeg failed: " + tail(vlog)); System.exit(1); }
    part.video = work.resolve("video.mp4").toFile(); part.frames = out.count();
    if (Boolean.getBoolean("film.debug")) synchronized (heard) { for (Object[] e : heard) System.out.println("HEARD " + ((Long) e[0] - FILM_T0) + " " + e[1]); }
    synchronized (heard) { for (Object[] e : heard) part.heard.add(new Object[] { (Long) e[0] - FILM_T0, e[1] }); }
    Sounds.heardInFilm = null;
    return part;
  }
  /** A stretch never starts in the middle of a fight: one that would begin after an attack was declared but before its
   *  dice begins at the attack instead, so its balloon opens as the attack is made, not late with the dice (Mark, 26 Nov
   *  2026: "I'm sure I saw a late balloon too in one of the cavalry melees"). */
  static List<int[]> fromTheAttack(List<int[]> segs, List<String> hist) {
    List<int[]> out = new ArrayList<>(); int prevEnd = 0;
    for (int[] sg : segs) {
      int from = sg[0];
      for (int k = sg[0] - 1; k >= Math.max(prevEnd, sg[0] - 4) && k >= 0; k--) {
        Action.Type t; try { t = Action.decode(hist.get(k)).type; } catch (RuntimeException e) { break; }
        if (t == Action.Type.ATTACK || t == Action.Type.BONUS_ATTACK) { from = k; break; }
        if (t != Action.Type.RESPOND && t != Action.Type.IGNORE_FLAGS && t != Action.Type.ROLL) break;   // only the fight's own steps between
      }
      // and ends at the end of its fight: a stretch never stops between an attack and its outcome (Mark, 1 Dec 2026, Ilerda:
      // the film stopped at Caesar's Momentum Advance and came back with his Heavy Infantry a hex back, the bonus battle,
      // the Auxilia's battle back and the retreat left out: "that battle sequence needs to be shown in full")
      int to = throughTheFight(sg[1], hist);
      if (!out.isEmpty() && from <= out.get(out.size() - 1)[1]) out.get(out.size() - 1)[1] = Math.max(out.get(out.size() - 1)[1], to);
      else out.add(new int[] { from, to });
      prevEnd = to;
    }
    return out;
  }
  /** The end (exclusive) of a stretch that would end at {@code to}, moved on past the rest of a fight under way there: its
   *  dice, flags, retreats, Momentum Advance, bonus attack and battle back. A new attack, the end of combat or a new turn
   *  ends it. */
  static int throughTheFight(int to, List<String> hist) {
    if (to <= 0 || to >= hist.size()) return to;
    int k = to;
    for (; k < hist.size() && k < to + 40; k++) {
      Action.Type t; try { t = Action.decode(hist.get(k)).type; } catch (RuntimeException e) { break; }
      if (t != Action.Type.RESPOND && t != Action.Type.IGNORE_FLAGS && t != Action.Type.RETREAT && t != Action.Type.LEADER_RETREAT
          && t != Action.Type.ADVANCE && t != Action.Type.DECLINE && t != Action.Type.BONUS_ATTACK && t != Action.Type.ROLL
          && t != Action.Type.ALLOT && t != Action.Type.SELECT_HEX && t != Action.Type.SELECT_PIECE) break;
    }
    return k;
  }
  /** The film's story, for naming its turns as players do (TurnRef); null for a film with the battle log for captions. */
  static StoryReader filmStory;
  /** Turn {@code t} (the running count) as players name it: "Persian turn 3", "the Macedonian opening turn". */
  static Object tn(Game g, int t) {
    if (filmStory != null) return filmStory.turn(t);
    ccue.engine.Side now = g.active(); if (now == null) now = ccue.engine.Side.TOP;
    return TurnRef.of(I18n.side(g, (g.turn() - t) % 2 == 0 ? now : now.other()), t);
  }
  /** The longest quiet stretch, in turns begun within it, played through as a quiet run rather than left out. */
  static final int QUIET_RUN_TURNS = 2;
  /** The turns that begin within history steps [from, to). */
  static int turnsIn(StoryReader story, int from, int to) {
    int n = 0; for (ccue.film.Story.Event e : story.story.events) if (e.kind == ccue.film.Story.Kind.TURN && e.step > from && e.step <= to) n++;
    return n;
  }
  /**
   * A short quiet stretch played through a turn at a time (Mark, 26 Nov 2026): for each turn, its moves as arrows and its
   * attacks as dashed arrows with what each did at the target ("miss", "1 hit, retreats", "eliminated"), the losses as
   * crosses and the banners flying to the bars, under the headline "Turn 5: skirmishing"; the scroll has the headline and
   * the turn's most telling line. Then the film goes on into the action it was kept for.
   */
  static void quietRun(GameFilm f, Game g, List<String> hist, int from, int to, StoryReader story, Frames out, Set<Integer> silent) throws Exception {
    int a = from;
    while (a < to) {
      int turnA = g.turn(), b = a;
      Map<Integer, Board.Hex> was = new HashMap<>();
      for (Piece pc : g.pieces()) if (!pc.gone && pc.hex != null) was.put(pc.id, pc.hex);
      Map<Integer, Integer> blocks0 = blocksNow(g), atkBlocks = null;   // the blocks before the run, and before its attack now being read
      Map<Integer, List<Integer>> lostIn = new HashMap<>();   // each block lost in the run: the attack (mark index) that took it
      Map<ccue.engine.Side, Integer> banners0 = new EnumMap<>(ccue.engine.Side.class);
      for (ccue.engine.Side sd : ccue.engine.Side.values()) banners0.put(sd, g.banners(sd));
      List<double[]> atk = new ArrayList<>(); List<String> legends = new ArrayList<>(); int[] pend = null;   // {target id, its blocks, mark index}
      Map<Integer, Integer> pushedBy = new HashMap<>();   // a target forced back, or an attacker taking ground: the attack (mark index)
      int lastAtk = -1, lastMark = -1;
      while (b < to) {
        Action act = Action.decode(hist.get(b));
        boolean bonus = act.type == Action.Type.BONUS_ATTACK;
        if ((act.type == Action.Type.ATTACK || bonus) && !silent.contains(b)) {
          if (pend != null) { legends.set(pend[2], attackResult(g, pend, was)); pushed(g, pend, pushedBy); }
          if (atkBlocks != null && lastMark >= 0) lostTo(g, atkBlocks, lastMark, lostIn);
          atkBlocks = blocksNow(g);
          try {
            // a bonus Close Combat is made by the unit that just took ground (Issus, Macedonian turn 2: its target's evade
            // slid before any attack showed)
            Piece at = bonus ? (lastAtk < 0 ? null : g.piece(lastAtk)) : g.piece(act.intArg(0)); Board.Hex th = act.hex(bonus ? 0 : 1); Piece tg = g.unitAt(th);
            if (at != null && at.hex != null && th != null) {
              Point2D p0 = f.p.board.centre(at.hex), p1 = f.p.board.centre(th);
              atk.add(new double[] { p0.getX(), p0.getY(), p1.getX(), p1.getY(), at.side == ccue.engine.Side.TOP ? 0 : 1, 2 }); legends.add(null);
              pend = tg == null ? null : new int[] { tg.id, tg.blocks, legends.size() - 1, th.hashCode(), g.board.distance(at.hex, th) <= 1 ? 1 : 0 };
              if (tg != null) was.putIfAbsent(tg.id, th);
              lastAtk = at.id; lastMark = legends.size() - 1;
            }
          } catch (RuntimeException e) { pend = null; }
        }
        // taking ground: the attacker moves in only once its attack is on the board
        if (act.type == Action.Type.ADVANCE && lastAtk >= 0 && lastMark >= 0) pushedBy.putIfAbsent(lastAtk, lastMark);
        g.applyRecorded(act); b++;
        if (g.turn() != turnA) break;
      }
      if (pend != null) { legends.set(pend[2], attackResult(g, pend, was)); pushed(g, pend, pushedBy); }
      if (atkBlocks != null && lastMark >= 0) lostTo(g, atkBlocks, lastMark, lostIn);
      List<double[]> marks = segue(f, g, was, new ArrayList<>());
      if (marks == null) marks = new ArrayList<>();
      // a unit forced back slides only once the attack that did it is on the board, never before (Mark, 27 Nov 2026: Persian
      // units "falling back (retreating) BEFORE the ranged attack that caused it was indicating on screen"; core "The board
      // never runs ahead of the game"): its mark carries that attack's index (s[7])
      for (int k = 0; k < marks.size(); k++) {
        double[] m = marks.get(k);
        if ((m[5] == 0 || m[5] == 3) && m.length > 6 && pushedBy.containsKey((int) m[6])) { double[] w = Arrays.copyOf(m, 8); w[7] = pushedBy.get((int) m[6]); marks.set(k, w); }
      }
      // a unit lost in an attack shows its cross once that attack's result is up, never before
      for (int k = 0; k < marks.size(); k++) {
        double[] m = marks.get(k); List<Integer> by = m[5] == 1 && m.length == 7 ? lostIn.get((int) m[6]) : null;
        if (by != null && !by.isEmpty()) { double[] w = Arrays.copyOf(m, 8); w[7] = by.get(by.size() - 1); marks.set(k, w); }
      }
      // a leader going with a unit forced back goes with it
      for (int k = 0; k < marks.size(); k++) {
        double[] m = marks.get(k);
        if (m[5] != 3 || m.length > 7) continue;
        for (double[] u : marks) if (u.length > 7 && u[5] == 0 && u[2] == m[2] && u[3] == m[3]) { double[] w = Arrays.copyOf(m, 8); w[7] = u[7]; marks.set(k, w); break; }
      }
      List<String> texts = new ArrayList<>(Collections.nCopies(marks.size(), (String) null));
      marks.addAll(atk); texts.addAll(legends);
      String what = story.fighting(a, b);
      List<String> head = Arrays.asList(I18n.cap(I18n.t("ui.film.quietTurn", tn(g, turnA), what)),
          I18n.t("ui.film.segueHeadScore", I18n.side(g, ccue.engine.Side.TOP), g.banners(ccue.engine.Side.TOP), I18n.side(g, ccue.engine.Side.BOTTOM), g.banners(ccue.engine.Side.BOTTOM)));
      List<String> caption = new ArrayList<>(); caption.add(head.get(0) + ". " + head.get(1) + ".");
      story.interlude(a, b, g, was, turnA); if (story.brief != null) caption.add(story.brief);
      a = b;
      if (marks.isEmpty()) continue;   // nothing on the battlefield to show for it
      int nMoves = BoardCanvas.firstMoves(marks), lastPush = -1;
      for (double[] m : marks) if (m.length > 7 && (m[5] == 0 || m[5] == 3)) lastPush = Math.max(lastPush, (int) m[7]);
      final List<double[]> mk = marks;
      final int ms = Math.max(Math.max(segueMs(marks, g, banners0), (int) BoardCanvas.attackAt(nMoves, atk.size()) + 1600),
          lastPush < 0 ? 0 : (int) (BoardCanvas.pushAt(nMoves, lastPush) + BoardCanvas.SEGUE_MOVE + 1000));
      long want = FILM_T0 + Math.round(out.seconds() * 1000), now0 = Clock.now();
      if (want > now0) SwingUtilities.invokeAndWait(() -> Clock.advance(want - now0));
      if (nMoves > 0) Sounds.filmSound("snd_march.wav|g=0.7|len=" + (BoardCanvas.SEGUE_LEAD + BoardCanvas.SEGUE_MOVE + 1200) + "|fade=500", Clock.now());
      final BufferedImage[] im = new BufferedImage[1];
      SwingUtilities.invokeAndWait(() -> { BoardCanvas bd = f.p.board; f.inSummary = true; f.noteText = null; bd.keepZoom = false; if (bd.camera.active()) bd.camera.cancel(); bd.filmJump(); bd.segue = mk; bd.segueText = texts; bd.segueAt = Clock.now(); bd.jumpFalls = falls(g, blocks0, lostIn, bd.segueAt, nMoves); f.segueBanners(banners0, mk, Clock.now()); f.showHeadline(head); f.headDone = Clock.now() + ms - HEAD_STAY - HEAD_FADE; im[0] = f.frame(caption, true); });
      out.put(im[0], 1);
      if (Boolean.getBoolean("film.debug")) segueCheck(f, g, blocks0, "quiet run " + tn(g, turnA));
      for (int k = 0; k < ms / STEP_MS; k++) { SwingUtilities.invokeAndWait(() -> { Clock.advance(STEP_MS); f.p.board.filmTick(); im[0] = f.frame(caption, false); }); out.put(im[0], 1); }
      SwingUtilities.invokeAndWait(() -> { f.p.board.segue = null; f.p.board.segueText = null; f.inSummary = false; });
    }
  }
  /** A quiet run's attack done: its target forced out of its hex is noted with the attack (pushedBy). */
  static void pushed(Game g, int[] pend, Map<Integer, Integer> pushedBy) {
    Piece t; try { t = g.piece(pend[0]); } catch (RuntimeException e) { return; }
    if (!t.gone && t.hex != null && t.hex.hashCode() != pend[3]) pushedBy.putIfAbsent(t.id, pend[2]);
  }
  /** What an attack of a quiet run did, as its legend: {target id, its blocks before, mark}. */
  static String attackResult(Game g, int[] pend, Map<Integer, Board.Hex> was) {
    Piece t; try { t = g.piece(pend[0]); } catch (RuntimeException e) { return null; }
    if (t.gone || t.hex == null) return I18n.t("ui.film.qElim");
    int hits = Math.max(0, pend[1] - t.blocks); boolean moved = t.hex.hashCode() != pend[3];
    boolean melee = pend.length > 4 && pend[4] == 1;
    if (hits == 0 && melee && !moved) return null;   // a melee that did nothing is not called "ineffective" (Mark, 1 Dec 2026: "don't bother saying an attack is ineffective")
    String h = hits == 0 ? I18n.t("ui.film.qMiss") : I18n.t("ui.film.qHits", hits);   // "miss" is for ranged fire only (Mark, 29 Nov 2026)
    return moved ? I18n.t(hits == 0 ? "ui.film.qMovedOnly" : "ui.film.qHitsMoved", h) : h;
  }
  /** The lines saying how much a segue left out: the turns, the turn it goes on from, and each army's banners before and
   *  after. */
  /** The headline over a segue: the turns left out and the banners now. */
  static List<String> headOver(Game g, int turn0, Map<ccue.engine.Side, Integer> banners0, String what) {
    List<String> out = new ArrayList<>();
    // what the card tells, by the turns it covers (Mark, 25 Nov 2026: "'Meanwhile; turn 15 onto turn 16' makes no sense")
    // and what kind of stretch it was (Mark, 25 Nov 2026: "inconclusive melee or skirmishing ... where no units lost")
    Object t0 = tn(g, turn0), t1 = tn(g, g.turn() - 1), t2 = tn(g, g.turn());
    out.add(I18n.cap(g.turn() == turn0 + 2 ? I18n.t("ui.film.segueHeadTwo", TurnRef.pair(t0, t1), what) : g.turn() > turn0 + 1 ? I18n.t("ui.film.segueHeadTurns", t0, t1, t2, what) : g.turn() > turn0 ? I18n.t("ui.film.segueHeadPair", TurnRef.pair(t0, t2), what) : I18n.t("ui.film.segueHeadSame", t2, what)));
    out.add(I18n.t("ui.film.segueHeadScore", I18n.side(g, ccue.engine.Side.TOP), g.banners(ccue.engine.Side.TOP), I18n.side(g, ccue.engine.Side.BOTTOM), g.banners(ccue.engine.Side.BOTTOM)));
    return out;
  }
  static List<String> skipped(Game g, int turn0, Map<ccue.engine.Side, Integer> banners0, String what) {
    List<String> out = new ArrayList<>();
    int n = g.turn() - turn0;
    out.add(n > 0 ? I18n.t("ui.film.segueTurns", n, tn(g, turn0), tn(g, g.turn()), what) : I18n.t("ui.film.segueSameTurn", tn(g, g.turn()), what));
    ccue.engine.Side t = ccue.engine.Side.TOP, b = ccue.engine.Side.BOTTOM;
    int t0 = banners0.getOrDefault(t, 0), b0 = banners0.getOrDefault(b, 0);
    out.add(t0 == g.banners(t) && b0 == g.banners(b) ? I18n.t("ui.film.segueNoBanners", I18n.side(g, t), t0, I18n.side(g, b), b0)
        : I18n.t("ui.film.segueBanners", I18n.side(g, t), t0, g.banners(t), I18n.side(g, b), b0, g.banners(b)));
    return out;
  }
  /** -Dfilm.debug: at a segue's first frame every unit must still show the blocks it had before the stretch (core "The
   *  board never runs ahead of the game"); prints SEGUE-CHECK ok, or each unit shown short. */
  static void segueCheck(GameFilm f, Game g, Map<Integer, Integer> before, String what) throws Exception {
    List<String> bad = new ArrayList<>();
    SwingUtilities.invokeAndWait(() -> { for (Map.Entry<Integer, Integer> e : before.entrySet()) { Piece u = g.piece(e.getKey()); int shown = f.p.board.shownBlocks(u); if (e.getValue() > 0 && shown != e.getValue()) bad.add(u.id + " shows " + shown + " had " + e.getValue()); } });
    System.out.println("SEGUE-CHECK " + what + ": " + (bad.isEmpty() ? "ok" : String.join("; ", bad)));
  }
  /** Each unit's blocks now (0 if gone), by id. */
  /** Time to read the interlude's hits line before its blocks come off. */
  static final int HITS_READ_MS = 1800;
  /** The interlude's hits, by army and how they were taken (close combat, missile fire, elephants, blocked retreats):
   *  "The Seleucid army lost 5 blocks: 3 in close combat, 1 to missile fire, 1 that could not retreat." Null if none. */
  static String interludeHits(Game g, int rolls0, Map<Integer, Integer> before) {
    Map<ccue.engine.Side, int[]> by = new EnumMap<>(ccue.engine.Side.class);   // {close, missile, elephants, total}
    for (int ri = rolls0; ri < g.rolls.size(); ri++) {
      Game.Roll r = g.rolls.get(ri); if (r.targetId <= 0 || r.title == null) continue;
      Piece t; try { t = g.piece(r.targetId); } catch (RuntimeException e) { continue; }
      if (t.isLeader()) continue;
      int hits = DiceEffect.of(g, ri)[0]; if (hits <= 0) continue;
      String k = r.title.key; int c = k.equals("roll.ranged") || k.equals("roll.rolling") || k.equals("roll.parthian") ? 1 : k.equals("roll.rampage") || k.equals("roll.trampled") ? 2 : 0;
      by.computeIfAbsent(t.side, x -> new int[4])[c] += hits;
    }
    Map<Integer, Integer> now = blocksNow(g);
    for (Piece pc : g.pieces()) if (!pc.isLeader()) { int lost = before.getOrDefault(pc.id, 0) - now.getOrDefault(pc.id, 0); if (lost > 0) by.computeIfAbsent(pc.side, x -> new int[4])[3] += lost; }
    List<String> parts = new ArrayList<>();
    for (ccue.engine.Side sd : new ccue.engine.Side[] { ccue.engine.Side.TOP, ccue.engine.Side.BOTTOM }) {
      int[] v = by.get(sd); if (v == null || v[3] <= 0) continue;
      int rolled = v[0] + v[1] + v[2], other = Math.max(0, v[3] - rolled);
      List<String> how = new ArrayList<>(), by1 = new ArrayList<>();
      String[] kind = { "close", "missile", "elephants", "retreat" }; int[] n = { v[0], v[1], v[2], other };
      for (int k = 0; k < 4; k++) if (n[k] > 0) { how.add(I18n.t("ui.film.hits." + kind[k], n[k])); if (n[k] == v[3]) by1.add(I18n.t("ui.film.hitsBy." + kind[k])); }
      // one cause for all of them: the number once ("lost 2 blocks to missile fire", not "lost 2 blocks: 2 to missile
      // fire": Mark, 30 Nov 2026, a standard for every game's commentary)
      if (how.size() == 1 && by1.size() == 1) parts.add(I18n.cap(I18n.t("ui.film.hits.sideBy", I18n.side(g, sd), v[3], by1.get(0))));
      else parts.add(I18n.cap(I18n.t("ui.film.hits.side", I18n.side(g, sd), v[3], String.join(", ", how))));
    }
    return parts.isEmpty() ? null : String.join(" ", parts);
  }
  /** "21 expected", or "as expected" when that is the number scored (not "26 (26 expected)": Mark, 30 Nov 2026). */
  static String expected(int hits, double expect) { long e = Math.round(expect); return e == hits ? I18n.t("ui.film.statAsExpected") : I18n.t("ui.film.statExpected", e); }
  static Map<Integer, Integer> blocksNow(Game g) {
    Map<Integer, Integer> m = new HashMap<>();
    for (Piece pc : g.pieces()) if (!pc.isLeader()) m.put(pc.id, pc.gone ? 0 : pc.blocks);
    return m;
  }
  /** The blocks lost since {@code before}, each put down to the attack (mark index) {@code mark}. */
  static void lostTo(Game g, Map<Integer, Integer> before, int mark, Map<Integer, List<Integer>> lostIn) {
    for (Map.Entry<Integer, Integer> e : blocksNow(g).entrySet()) {
      int was = before.getOrDefault(e.getKey(), 0);
      for (int k = e.getValue(); k < was; k++) lostIn.computeIfAbsent(e.getKey(), x -> new ArrayList<>()).add(mark);
    }
  }
  /** When each unit's blocks lost in a stretch left out fall in its segue (film clock): all at {@code at}, after the moves. */
  static Map<Integer, long[]> falls(Game g, Map<Integer, Integer> before, Map<Integer, List<Integer>> lostIn, long at) {
    Map<Integer, long[]> m = new HashMap<>();
    for (Map.Entry<Integer, Integer> e : blocksNow(g).entrySet()) {
      int lost = before.getOrDefault(e.getKey(), 0) - e.getValue(); if (lost <= 0) continue;
      long[] t = new long[lost]; Arrays.fill(t, at); m.put(e.getKey(), t);
    }
    return m;
  }
  /** The same for a quiet run: each block falls as the attack that took it shows its result (BoardCanvas.pushAt), the
   *  rest after the moves. */
  static Map<Integer, long[]> falls(Game g, Map<Integer, Integer> before, Map<Integer, List<Integer>> lostIn, long segueAt, int nMoves) {
    Map<Integer, long[]> m = falls(g, before, null, segueAt + BoardCanvas.crossAt(new double[0], nMoves));
    for (Map.Entry<Integer, long[]> e : m.entrySet()) {
      List<Integer> by = lostIn.get(e.getKey()); if (by == null) continue;
      long[] t = e.getValue();
      for (int k = 0; k < t.length && k < by.size(); k++) t[k] = segueAt + BoardCanvas.pushAt(nMoves, by.get(k));
    }
    return m;
  }
  /** The story's last line when the film picks up part way through a turn: the card (or an Epic turn's cards) in play;
   *  null on a new turn, when no card is in play yet. */
  /** The last card played in hist[from, to) (-1: none). */
  static int cardPlayBefore(List<String> hist, int from, int to) {
    for (int k = to - 1; k >= Math.max(0, from); k--) if (hist.get(k).startsWith(Action.Type.PLAY_CARD.name())) return k;
    return -1;
  }
  static String cardsInPlay(Game g) {
    List<String> names = new ArrayList<>();
    if (g.epic != null) { for (Epic.Issue is : g.epic.issues) if (is.card != null) names.add(I18n.card(is.card)); }
    else if (g.played() != null) names.add(I18n.card(g.played()));
    if (names.isEmpty()) return null;
    return I18n.t("ui.film.taleCard", I18n.side(g, g.active()), String.join(I18n.t("ui.film.taleCardAnd"), names));
  }
  /** The segue over a stretch left out: arrows from where each piece stood to where it stands now, a cross where one was
   *  lost, and a line saying how many moved and were lost (null: nothing moved or was lost, or no stretch was left out). */
  static List<double[]> segue(GameFilm f, Game g, Map<Integer, Board.Hex> was, List<String> lines) {
    if (was.isEmpty()) return null;
    List<double[]> out = new ArrayList<>(); int[] moved = new int[2], lost = new int[2];
    for (Map.Entry<Integer, Board.Hex> e : was.entrySet()) {
      Piece p = g.piece(e.getKey()); int sd = p.side == ccue.engine.Side.TOP ? 0 : 1;
      Point2D a = f.p.board.centre(e.getValue());
      ccue.engine.Msg off = p.gone || p.hex == null ? BoardCanvas.leftBy(g, p.id, Integer.MAX_VALUE) : null;
      if (off != null) {   // gone off the battlefield, not lost: an arrow off its nearest edge (its own, for an evade), and why (Mark, 1 Dec 2026)
        double bw = f.p.board.boardW(), bh = f.p.board.boardH(), m = BoardCanvas.R * 0.15;
        boolean evade = !"log.exits".equals(off.key) && !"log.wagonExits".equals(off.key);
        double[] d = { a.getY(), bh - a.getY(), a.getX(), bw - a.getX() }; int k = evade ? (a.getY() > bh / 2 ? 1 : 0) : 0;
        if (!evade) for (int j = 1; j < 4; j++) if (d[j] < d[k]) k = j;
        Point2D b = k == 0 ? new Point2D.Double(a.getX(), m) : k == 1 ? new Point2D.Double(a.getX(), bh - m) : k == 2 ? new Point2D.Double(m, a.getY()) : new Point2D.Double(bw - m, a.getY());
        out.add(new double[] { a.getX(), a.getY(), b.getX(), b.getY(), sd, 0, p.id });
        try { lines.add(I18n.r(g, off)); } catch (RuntimeException ex) { }
        continue;
      }
      if (p.gone || p.hex == null) { out.add(new double[] { a.getX(), a.getY(), a.getX(), a.getY(), sd, 1, p.id }); if (!p.isLeader()) lost[sd]++; continue; }
      if (p.hex.equals(e.getValue())) continue;
      Point2D b = f.p.board.centre(p.hex);
      if (p.isLeader() && g.unitAt(p.hex) != null && was.containsKey(g.unitAt(p.hex).id) && !g.unitAt(p.hex).hex.equals(was.get(g.unitAt(p.hex).id))) {   // with its unit: one arrow, but it slides too
        out.add(new double[] { a.getX(), a.getY(), b.getX(), b.getY(), sd, 3, p.id }); continue;
      }
      out.add(new double[] { a.getX(), a.getY(), b.getX(), b.getY(), sd, 0, p.id }); if (!p.isLeader()) moved[sd]++;
    }
    if (out.isEmpty()) return null;
    String t = I18n.side(g, ccue.engine.Side.TOP), b = I18n.side(g, ccue.engine.Side.BOTTOM);
    if (moved[0] + moved[1] > 0) lines.add(I18n.t("ui.film.segueMoved", moved[0], t, moved[1], b));
    if (lost[0] + lost[1] > 0) lines.add(I18n.t("ui.film.segueLost", lost[0], t, lost[1], b));
    return out;
  }
  // ---------------------------------------------------------------- a report's stills (GameReport)

  /** The history steps a report wants a still of (null: a film, none), where they go, and those taken:
   *  {first wanted step, file name, the step's commentary lines, turn}. */
  static Set<Integer> stillSteps; static File stillDir; static final List<Object[]> stills = new ArrayList<>();
  /** The battlefield and the bars of a frame (the caption strip below is the report's own text), 1280 wide, as a JPEG. */
  static void keepStill(BufferedImage im, int from, int to, List<String> caption, int turn, GameFilm f) throws IOException {
    int k = from; while (k < to && !stillSteps.contains(k)) k++;
    int hh = Math.max(BAR + 10, f.h - f.cap);
    BufferedImage crop = im.getSubimage(0, 0, im.getWidth(), Math.min(im.getHeight(), hh));
    String name = String.format("step-%04d.jpg", k);
    writeJpeg(crop, 1280, new File(stillDir, name));
    List<String> lines = new ArrayList<>(); for (String c : caption) lines.add(unmarked(c));
    stills.add(new Object[] { k, name, lines, turn });
  }
  static void writeJpeg(BufferedImage im, int width, File to) throws IOException {
    int w = Math.min(width, im.getWidth()), h = (int) Math.round(im.getHeight() * (w / (double) im.getWidth()));
    BufferedImage sm = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
    Graphics2D g = sm.createGraphics();
    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
    g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
    g.drawImage(im, 0, 0, w, h, null); g.dispose();
    to.getParentFile().mkdirs();
    javax.imageio.ImageWriter wr = javax.imageio.ImageIO.getImageWritersByFormatName("jpg").next();
    javax.imageio.ImageWriteParam pr = wr.getDefaultWriteParam(); pr.setCompressionMode(javax.imageio.ImageWriteParam.MODE_EXPLICIT); pr.setCompressionQuality(0.86f);
    try (javax.imageio.stream.ImageOutputStream o = javax.imageio.ImageIO.createImageOutputStream(to)) { wr.setOutput(o); wr.write(null, new javax.imageio.IIOImage(sm, null, null), pr); }
    finally { wr.dispose(); }
  }
  /** The position at the end of the game: the bars and the battlefield, as the film draws them (the report's end picture). */
  static void endPicture(Scenario sc, List<String> hist, File to) throws Exception {
    Game g = new Game(sc, new Random(0)); for (String h : hist) g.applyRecorded(Action.decode(h));
    g.turnRollStart = g.battleRollStart = g.rolls.size();   // the end picture is the battlefield: the last dice are off it
    int w = Integer.getInteger("w", 2560) & ~1, h = Integer.getInteger("h", 1440) & ~1;   // 1440p: the fine detail stays sharp, and YouTube streams 1440p uploads at a higher bitrate (Mark, 27 Nov 2026)
    final BufferedImage[] im = new BufferedImage[1]; final int[] keep = new int[1];
    SwingUtilities.invokeAndWait(() -> { GameFilm f = new GameFilm(g, w, h, 1); im[0] = f.frame(Collections.emptyList(), true); keep[0] = f.h - f.cap; });
    writeJpeg(im[0].getSubimage(0, 0, im[0].getWidth(), Math.min(im[0].getHeight(), Math.max(BAR + 10, keep[0]))), 1600, to);
  }

  /**
   * The steps not filmed (Mark, 22 Nov 2026: "cancelled / reversed actions should not be included in the video"): a unit
   * ordered and then un-ordered (both), and the table's notes (a Field General has finished). They are still played.
   */
  static Set<Integer> silent(List<String> hist) {
    Set<Integer> out = new HashSet<>(); Map<String, Deque<Integer>> ordered = new HashMap<>();
    for (int i = 0; i < hist.size(); i++) {
      String h = hist.get(i);
      if (h.startsWith("NOTE|")) out.add(i);
      else if (h.startsWith("ORDER|")) ordered.computeIfAbsent(h.substring(6), k -> new ArrayDeque<>()).push(i);
      else if (h.startsWith("UNORDER|")) {
        Deque<Integer> d = ordered.get(h.substring(8));
        if (d != null && !d.isEmpty()) { out.add(d.pop()); out.add(i); }
      } else if (h.startsWith("PLAY_CARD|") || h.startsWith("MOVES_DONE") || h.startsWith("COMBAT_DONE")) ordered.clear();
    }
    return out;
  }
  /** A move's step on the screen (from its hex to its destination), or null. */
  static Point2D[] moveStep(GameFilm f, Game g, Action a) {
    try {
      Piece p = g.piece(a.intArg(0)); Board.Hex to = a.hex(1);
      if (p == null || p.hex == null || to == null) return null;
      Point2D c0 = f.p.board.centre(p.hex), c1 = f.p.board.centre(to);
      return new Point2D[] { new Point2D.Double(c1.getX() - c0.getX(), c1.getY() - c0.getY()) };
    } catch (RuntimeException e) { return null; }
  }
  /** A step of a movement made a hex at a time (a retreat, an evade, a breakthrough's advance and extra hex). */
  static boolean isRetreat(Action a) { return a != null && (a.type == Action.Type.RETREAT || a.type == Action.Type.LEADER_RETREAT || a.type == Action.Type.ADVANCE); }
  static boolean nextTo(Game g, Board.Hex h, List<Board.Hex> group) {
    if (h == null) return false;
    for (Board.Hex o : group) if (g.board.neighbours(h).contains(o)) return true;
    return false;
  }
  /**
   * A battle's close-up starts as its attacker is chosen (Mark, 22 Nov 2026: "the sequence should start zooming when the
   * attacker is selected"): the attacker is marked and the battlefield zooms in on it and its target before the step is
   * played, so the dice, the volleys and the losses all come in the close-up's full view. Nothing without the close-up.
   */
  /** The next fight in hist[from, to) when the film gets there before anything else is moved or played: its attacker's and
   *  target's hexes as they stand now (null: a move, a card or the stretch's end comes first). Within the combat phase the
   *  close-up pans from one fight to the next, wherever it is, and goes back to the whole map only for movement, the end
   *  of the turn, the next card or an interlude (Mark, 29 Nov 2026). */
  static Board.Hex[] nextFight(Game g, List<String> hist, int from, int to) {
    for (int k = from; k < to; k++) {
      Action a;
      try { a = Action.decode(hist.get(k)); } catch (RuntimeException e) { return null; }
      if (a.type == Action.Type.ATTACK) {
        Piece at = g.piece(a.intArg(0)); return at == null || at.hex == null ? null : new Board.Hex[] { at.hex, a.hex(1) };
      }
      if (a.type == Action.Type.BONUS_ATTACK) return new Board.Hex[] { a.hex(0), a.hex(0) };
      if (a.type == Action.Type.MOVE || a.type == Action.Type.PLAY_CARD || a.type == Action.Type.ORDER || a.type == Action.Type.ORDER_SECTION) return null;
    }
    return null;
  }
  /** A log slip that moves a unit (OVERRIDE PLACE|v4) with the unit's hex now: {where the rules have it, where the log has
   *  it}; null for any other step. */
  static Board.Hex[] slipPlace(Game g, Action a) {
    if (a == null || a.type != Action.Type.OVERRIDE || a.args.size() < 4 || !"PLACE".equals(a.arg(0)) || !"v4".equals(a.args.get(a.args.size() - 1))) return null;
    if (g.beforeFirstCard()) return null;   // the log's opening position, set before the battle starts: not a slip
    try {
      Piece p = g.piece(a.intArg(1)); if (p == null || p.gone || p.hex == null) return null;
      Board.Hex from = p.hex; String w = a.args.size() > 4 ? a.arg(3) : "";
      if (w.indexOf('@') > 0) try { from = Board.parse(w.substring(w.indexOf('@') + 1)); } catch (RuntimeException e) { /* the unit's hex */ }
      return new Board.Hex[] { from, a.hex(2) };   // where its move began, not where the rules stopped it (Mark, 30 Nov 2026)
    }
    catch (RuntimeException e) { return null; }
  }
  /** A log slip is shown where it happens before it is put right (Mark, 30 Nov 2026: "pan to the event and highlight it
   *  immediately"): the map zooms in on the unit's hex and the log's, both ringed in red, and the unit is marked. */
  static void slipZoom(GameFilm f, Game g, Action act, List<String> caption, Frames out) throws Exception {
    Board.Hex[] hx = slipPlace(g, act); if (hx == null) return;
    final boolean[] on = new boolean[1];
    SwingUtilities.invokeAndWait(() -> { BoardCanvas b = f.p.board; b.keepZoom = false; b.selected = g.piece(act.intArg(1)).id; b.slipFocus(hx[0], hx[1]); on[0] = b.camera.active(); });
    final BufferedImage[] im = new BufferedImage[1];
    for (int ms = 0; ms < (on[0] ? ccue.ui.CloseUpCamera.IN_MS : 0) + 900; ms += STEP_MS) {
      SwingUtilities.invokeAndWait(() -> { Clock.advance(STEP_MS); f.p.board.filmTick(); im[0] = f.frame(caption, false); });
      out.put(im[0], 1);
    }
    SwingUtilities.invokeAndWait(() -> f.p.board.selected = null);
  }
  /** A "Pow!" called out before its step: the burst comes up and is read, then the step plays under it. */
  static void powLead(GameFilm f, String[] pw, List<String> caption, Frames out) throws Exception {
    SwingUtilities.invokeAndWait(() -> f.showPow(pw));
    final BufferedImage[] im = new BufferedImage[1];
    for (int ms = 0; ms < POW_LEAD_MS; ms += STEP_MS) {
      SwingUtilities.invokeAndWait(() -> { Clock.advance(STEP_MS); f.p.board.filmTick(); im[0] = f.frame(caption, false); });
      out.put(im[0], 1);
    }
  }
  static void preZoom(GameFilm f, Game g, Action act, List<String> caption, Frames out) throws Exception {
    final boolean[] on = new boolean[1];
    SwingUtilities.invokeAndWait(() -> {
      BoardCanvas b = f.p.board;
      try {
        Piece at; Board.Hex to;
        if (act.type == Action.Type.BONUS_ATTACK) { Decision d = g.decision(); at = d == null || d.subject <= 0 ? null : g.piece(d.subject); to = act.hex(0); }   // the unit that advanced, at its bonus target
        else { at = g.piece(act.intArg(0)); to = act.hex(1); }
        if (at == null || at.hex == null || to == null) return;
        b.keepZoom = false; b.selected = at.id; b.closeUpStart(b.centre(at.hex), b.centre(to)); on[0] = b.closeUp();
        if (!on[0]) b.selected = null;
      } catch (RuntimeException e) { b.selected = null; }
    });
    if (!on[0]) return;
    final BufferedImage[] im = new BufferedImage[1];
    for (int ms = 0; ms < ccue.ui.CloseUpCamera.IN_MS + 240; ms += STEP_MS) {
      SwingUtilities.invokeAndWait(() -> { Clock.advance(STEP_MS); f.p.board.filmTick(); im[0] = f.frame(caption, false); });
      out.put(im[0], 1);
    }
    SwingUtilities.invokeAndWait(() -> f.p.board.selected = null);
  }
  static String tail(File f) {
    try { String s = new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8).trim(); return s.length() > 400 ? s.substring(s.length() - 400) : s; }
    catch (IOException e) { return ""; }
  }

  static final int RATE = 44100;
  /**
   * The video's sound track: each sound the game made, mixed in at the moment it was made on the film clock (as the table
   * hears it, only into the file: Mark, 22 Nov 2026). Mono, 16-bit, {@link #RATE}; {@code seconds} long. Returns whether
   * there is any sound to add.
   */
  static boolean soundTrack(List<Object[]> heard, double seconds, File wav) throws IOException {
    Map<String, float[]> pcm = new HashMap<>(); ccue.film.SoundMix mix = new ccue.film.SoundMix(RATE, MASTER);
    for (Object[] e : heard) {
      String name = (String) e[1];
      float[] c = pcm.computeIfAbsent(name, nm -> trimmed(nm, decode(nm))); if (c == null || c.length == 0) continue;
      long start = Math.round(((Long) e[0] - FILM_T0) / 1000.0 * RATE); if (start < 0) start = 0;
      c = Sounds.vary(name, c, new Random(start * 31 + name.hashCode()));   // each take a little different (Sounds.varied)
      mix.add(start / (double) RATE, c, 0f);
    }
    if (mix.isEmpty()) return false;
    mix.write(seconds, wav);   // core: mixed a second at a time
    return true;
  }
  /** The film's level overall (Mark, 24 Nov 2026: "the general volume level may need to lower a fraction, 'low' should
   *  probably be 'mid' on the volume scale"): about 4 dB under the 0.8 it was. */
  static final float MASTER = 0.5f;
  /** The bangs and crashes of close combat brought down against the rest: Sounds.trimDb. */
  static float[] trimmed(String name, float[] c) {
    if (c == null) return null;
    String base = name.indexOf('|') >= 0 ? name.substring(0, name.indexOf('|')) : name;
    double db = Sounds.trimDb(base);   // the same at the table (Mark, 25 Nov 2026: "tone down the crashes and bangs in the melees")
    if (db == 0) return c;
    float k = (float) Math.pow(10, db / 20); float[] o = new float[c.length];
    for (int j = 0; j < c.length; j++) o[j] = c[j] * k;
    return o;
  }
  static void le(OutputStream o, long v, int n) throws IOException { for (int k = 0; k < n; k++) o.write((int) (v >> (8 * k)) & 0xff); }
  /** A sound file as mono samples at {@link #RATE} (null: unreadable). */
  static float[] decode(String name) {
    if (name.indexOf('|') >= 0) {   // shaped (Sounds.shaped): louder, and echoed just behind for a fuller, longer sound
      Object[] sh = Sounds.shaped(name); float[] c = decode((String) sh[0]); if (c == null) return null;
      double gain = (Double) sh[1]; int sus = (Integer) sh[2], step = RATE * 240 / 1000;
      float[] o = new float[c.length + sus * step];
      for (int j = 0; j < c.length; j++) o[j] += (float) (c[j] * gain);
      for (int k = 1; k <= sus; k++) { double gk = gain * (k == 1 ? 0.55 : 0.35); for (int j = 0; j < c.length; j++) o[j + k * step] += (float) (c[j] * gk); }
      float peak = 0, peak0 = 0; for (float v : o) peak = Math.max(peak, Math.abs(v)); for (float v : c) peak0 = Math.max(peak0, Math.abs(v));
      float cap = (float) (peak0 * Math.min(gain * 1.15, 1.4));   // fuller, never much louder
      if (peak > cap && peak > 0) for (int j = 0; j < o.length; j++) o[j] *= cap / peak;
      // "|len=ms|fade=ms": looped or cut to len, faded in and out over fade (an intermission's music, the march)
      int len = -1, fade = 0;
      for (String q : name.split("\\|")) { if (q.startsWith("len=")) len = Integer.parseInt(q.substring(4)); else if (q.startsWith("fade=")) fade = Integer.parseInt(q.substring(5)); }
      // "|ext=ms": held on for ms longer before its closing fade, its body looped with a short cross-fade at each turn
      // (the intro music under a battlefield tour, Mark 27 Nov 2026: "whilst the intro music still plays")
      int ext = 0, cut = 0; for (String q : name.split("\\|")) { if (q.startsWith("ext=")) ext = Integer.parseInt(q.substring(4)); else if (q.startsWith("cut=")) cut = Integer.parseInt(q.substring(4)); }
      // "|cut=ms": ms of its body taken out before its closing fade (the intro music, made longer than the titles now are)
      if (cut > 0 && o.length > RATE * 6) {
        int T = Math.min(RATE * 3, o.length / 3), BE = o.length - T, C = RATE / 2, K = Math.min((int) ((long) cut * RATE / 1000), BE - C - RATE);
        if (K > 0) {
          float[] x = new float[o.length - K];
          System.arraycopy(o, 0, x, 0, BE - K);
          for (int t = 0; t < T; t++) { float v = o[BE + t]; if (t < C) { float k = t / (float) C; v = v * k + o[BE - K + t] * (1 - k); } x[BE - K + t] = v; }
          o = x;
        }
      }
      if (ext > 0 && o.length > RATE * 4) {
        int T = Math.min(RATE * 3, o.length / 3), S0 = Math.min(RATE * 2, o.length / 4), C = RATE / 2, BE = o.length - T, B = BE - S0, E = (int) ((long) ext * RATE / 1000);
        float[] x = new float[o.length + E];
        System.arraycopy(o, 0, x, 0, BE);
        for (int j = 0; j < E; j++) { int q = j % B; float v = o[S0 + q]; if (q < C) { float k = q / (float) C; v = v * k + o[BE + q] * (1 - k); } x[BE + j] = v; }
        int q0 = E % B;
        for (int t = 0; t < T; t++) { float v = o[BE + t]; if (t < C) { float k = t / (float) C; v = v * k + o[S0 + (q0 + t) % B] * (1 - k); } x[BE + E + t] = v; }
        o = x;
      }
      if (len > 0 && o.length > 0) {
        int nl = (int) ((long) len * RATE / 1000); float[] lp = new float[nl];
        for (int j = 0; j < nl; j++) lp[j] = o[j % o.length];
        int fl = Math.min(nl / 2, (int) ((long) fade * RATE / 1000));
        for (int j = 0; j < fl; j++) { float k = (float) j / fl; lp[j] *= k * k; lp[nl - 1 - j] *= k * k; }
        o = lp;
      }
      return o;
    }
    return ccue.film.SoundMix.decode(Sounds.bytes(name), RATE);
  }
}
