// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;
import ccue.show.Clock;
import ccue.ui.LosThread;
import ccue.ui.Magnifier;
import ccue.ui.Pointer;
import ccue.ui.ProjectingGraphics;
import ccue.ui.TiltView;
import ccue.engine.Side;

import ccaue.engine.*;
import ccaue.engine.Action;
import ccaue.engine.Board.*;
import ccaue.engine.Decision.Kind;
import ccaue.engine.Types.*;
import ccaue.ui.ViewOptions.Opt;
import java.awt.*;
import java.awt.event.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.util.*;
import java.util.List;
import javax.swing.*;

/** The battlefield: the GMT board, terrain tiles, the blocks, highlights, arrows, dice and combat animation. */
public final class BoardCanvas extends JComponent {
  static final double R = 75, SQ3 = Math.sqrt(3);
  /** The v4 module's board (1800 × 1200): hex centres x = 109 + 132.5 (c−1) on odd rows, 175 + 132.5 (c−1) on even rows,
   *  y = 141 + 116 (r−1). In doubled x: x0 + x·xstep. */
  static final String BOARD_ART = "cca_map_hq.jpg", EPIC_ART = "cca_epicmap_hq.jpg";
  static final double XSTEP = 66.25, S = R / (116 / 1.5);
  /** The battlefield art: the standard map (1800 x 1200), or the v4 module's EPIC map cropped to the battlefield
   *  (y 150..1372 of 3533 x 2120; hex centres x = 111 + 132.5 (c-1) on odd rows, 177 + 132.5 (c-1) on even rows,
   *  y = 299 + 116.5 (r-1)). */
  boolean epicBoard() { Game gm = g(); boolean e = gm != null && gm.board.isEpic() && !customBoard(); CardFaces.epic = gm != null && gm.board.isEpic(); return e; }
  /** A board of another size than the standard 13 x 9 or the Epic 26 x 9 (the X square boards, JB17-21): its art is
   *  built from the standard map's plain hexes, one per hex, with the section lines drawn in. */
  boolean customBoard() { Game gm = g(); if (gm == null) return false; int c = gm.board.cols, r = gm.board.rows; return r != 9 || (c != 13 && c != 26); }
  double artW() { Game gm = g(); return customBoard() ? 1800 + (gm.board.cols - 13) * 2 * XSTEP : epicBoard() ? 3533 : 1800; }
  double artH() { Game gm = g(); return customBoard() ? 1200 + (gm.board.rows - 9) * 116 : epicBoard() ? 1222 : 1200; }
  double x0() { return epicBoard() ? 44.75 : 42.75; }
  double y1() { return epicBoard() ? 149 : 141; }
  double ystep() { return epicBoard() ? 116.5 : 116; }
  private static BufferedImage epicCrop;
  private static BufferedImage customArt; private static String customKey;
  private static Color mapColour; private static BufferedImage mapColourOf;
  /** The battlefield map's main colour (the most common colour of its middle, by coarse bins). */
  Color mapColour() {
    BufferedImage im = boardArt();
    if (im == null) return new Color(0xe8d49a);
    if (mapColour != null && mapColourOf == im) return mapColour;
    Map<Integer, int[]> bins = new HashMap<>();
    int x0 = im.getWidth() / 6, x1 = im.getWidth() * 5 / 6, y0 = im.getHeight() / 6, y1 = im.getHeight() * 5 / 6;
    for (int y = y0; y < y1; y += 4) for (int x = x0; x < x1; x += 4) {
      int c = im.getRGB(x, y), r = (c >> 16) & 255, gg = (c >> 8) & 255, b = c & 255, k = (r >> 4) << 8 | (gg >> 4) << 4 | (b >> 4);
      int[] a = bins.computeIfAbsent(k, z -> new int[4]); a[0] += r; a[1] += gg; a[2] += b; a[3]++;
    }
    int[] best = null; for (int[] a : bins.values()) if (best == null || a[3] > best[3]) best = a;
    mapColourOf = im; return mapColour = best == null ? new Color(0xe8d49a) : new Color(best[0] / best[3], best[1] / best[3], best[2] / best[3]);
  }
  BufferedImage boardArt() {
    if (customBoard()) {
      Game gm = g(); String key = gm.board.cols + "x" + gm.board.rows;
      if (customArt == null || !key.equals(customKey)) { BufferedImage std = stdArt(); customArt = std == null ? null : customArt(std, gm.board, (int) Math.round(artW()), (int) Math.round(artH())); customKey = key; }
      return customArt;
    }
    if (!epicBoard()) return stdArt();
    if (epicCrop == null) { BufferedImage full = noLetters(Art.get(EPIC_ART), EPIC_LETTERS, 3533); if (full != null) epicCrop = full.getSubimage(0, 150, Math.min(3533, full.getWidth()), Math.min(1222, full.getHeight() - 150)); }
    return epicCrop;
  }
  /** The standard board's painted art without its printed flank letters (Mark, 31 Dec 2026, yes to "taking the L and R
   *  flank letters off", as Medieval 0.0.141). */
  static BufferedImage stdArt() { BufferedImage src = Art.get(BOARD_ART); if (src != stdSrc) { stdSrc = src; stdClean = noLetters(src, STD_LETTERS, 1800); } return stdClean; }
  private static BufferedImage stdSrc, stdClean;
  /** The big grey L and R in each side border (art pixels of the full picture: x0, y0, x1, y1). */
  static final int[][] STD_LETTERS = { { 32, 222, 93, 289 }, { 34, 914, 102, 981 }, { 1720, 225, 1769, 291 }, { 1714, 920, 1776, 987 } },
    EPIC_LETTERS = { { 32, 379, 94, 448 }, { 35, 1070, 100, 1140 }, { 3449, 381, 3498, 450 }, { 3432, 1074, 3514, 1144 } };
  /** A copy of the picture with each letter's grey strokes filled in from the border round them (smoothed in from the
   *  edges, with a faint grain): the CCA border is drawn, not a repeating pattern, so no patch from elsewhere fits. */
  static BufferedImage noLetters(BufferedImage src, int[][] boxes, double artW) {
    if (src == null) return null;
    double k = src.getWidth() / artW;
    BufferedImage im = new BufferedImage(src.getWidth(), src.getHeight(), BufferedImage.TYPE_INT_RGB);
    Graphics2D g = im.createGraphics(); g.drawImage(src, 0, 0, null); g.dispose();
    Random grain = new Random(1);
    for (int[] b : boxes) {
      int pad = (int) Math.max(3, Math.round(6 * k));
      int x0 = Math.max(0, (int) Math.round(b[0] * k) - pad), y0 = Math.max(0, (int) Math.round(b[1] * k) - pad);
      int x1 = Math.min(im.getWidth(), (int) Math.round(b[2] * k) + pad), y1 = Math.min(im.getHeight(), (int) Math.round(b[3] * k) + pad);
      int w = x1 - x0, h = y1 - y0; if (w < 3 || h < 3) continue;
      double[][] c = new double[3][w * h]; boolean[] m = new boolean[w * h];
      for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
        int rgb = im.getRGB(x0 + x, y0 + y), r = rgb >> 16 & 255, gg = rgb >> 8 & 255, bb = rgb & 255, i = y * w + x;
        c[0][i] = r; c[1][i] = gg; c[2][i] = bb;
        m[i] = Math.abs(r - gg) < 14 && Math.abs(gg - bb) < 14 && r > 140;   // the letters' light grey
      }
      for (int d = 0; d < 3; d++) { boolean[] n = m.clone(); for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) if (m[y * w + x]) { if (x > 0) n[y * w + x - 1] = true; if (x < w - 1) n[y * w + x + 1] = true; if (y > 0) n[(y - 1) * w + x] = true; if (y < h - 1) n[(y + 1) * w + x] = true; } m = n; }
      for (int x = 0; x < w; x++) { m[x] = false; m[(h - 1) * w + x] = false; }
      for (int y = 0; y < h; y++) { m[y * w] = false; m[y * w + w - 1] = false; }
      double[] mean = new double[3]; int nOut = 0;
      for (int i = 0; i < w * h; i++) if (!m[i]) { for (int ch = 0; ch < 3; ch++) mean[ch] += c[ch][i]; nOut++; }
      for (int i = 0; i < w * h; i++) if (m[i]) for (int ch = 0; ch < 3; ch++) c[ch][i] = nOut == 0 ? 128 : mean[ch] / nOut;
      for (int it = 0; it < 400; it++) for (int ch = 0; ch < 3; ch++) {
        double[] v = c[ch], nv = v.clone();
        for (int y = 1; y < h - 1; y++) for (int x = 1; x < w - 1; x++) { int i = y * w + x; if (m[i]) nv[i] = (v[i - 1] + v[i + 1] + v[i - w] + v[i + w]) / 4; }
        c[ch] = nv;
      }
      for (int i = 0; i < w * h; i++) if (m[i]) {
        double n = grain.nextGaussian() * 4; int[] o = new int[3];
        for (int ch = 0; ch < 3; ch++) o[ch] = (int) Math.max(0, Math.min(255, Math.round(c[ch][i] + n)));
        im.setRGB(x0 + i % w, y0 + i / w, o[0] << 16 | o[1] << 8 | o[2]);
      }
    }
    return im;
  }
  /** Plain hexes of the standard map (art pixels) that a custom board's hexes are cut from, away from the section lines,
   *  the logo and the flank letters. */
  static final double[][] PLAIN = { { 175 + 132.5 * 1, 141 + 116 * 3 }, { 175 + 132.5 * 10, 141 + 116 * 3 } };
  static BufferedImage customArt(BufferedImage std, Board b, int w, int h) {
    double sx = std.getWidth() / 1800.0, sy = std.getHeight() / 1200.0;
    BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
    Graphics2D g = out.createGraphics();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
    // the frame: the standard map's corners and edges, stretched round the larger battlefield
    int fx = (int) (60 * sx), fy = (int) (60 * sy), W = std.getWidth(), H = std.getHeight();
    g.drawImage(std, 0, 0, w, h, 0, 0, W, H, null);
    g.drawImage(std, 0, 0, 120, 120, 0, 0, (int) (120 * sx), (int) (120 * sy), null);
    double rr = 116 / 1.5 + 0.6;
    for (Hex hx : b.allHexes()) {
      double cx = 42.75 + hx.x() * XSTEP, cy = 141 + (hx.r - 1) * 116;
      double[] src = PLAIN[Math.floorMod(hx.c + hx.r, 2)];
      Shape clip = hexPath(new Point2D.Double(cx, cy), rr);
      Graphics2D gg = (Graphics2D) g.create(); gg.clip(clip);
      AffineTransform at = new AffineTransform(); at.translate(cx - src[0], cy - src[1]); at.scale(1 / sx, 1 / sy);
      gg.drawImage(std, at, null); gg.dispose();
      g.setColor(new Color(0xb29a62)); g.setStroke(new BasicStroke(1.6f)); g.draw(clip);
    }
    // the dotted section lines, through the long-row hexes as on the GMT map
    g.setColor(new Color(0x7d6a42)); g.setStroke(new BasicStroke(2.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1, new float[] { 2, 7 }, 0));
    for (int x : b.sectionLines()) { double lx = 42.75 + x * XSTEP; g.draw(new java.awt.geom.Line2D.Double(lx, 141 - 116 / 1.5, lx, 141 + (b.rows - 1) * 116 + 116 / 1.5)); }
    g.dispose();
    return out;
  }
  /** Side-colour bands above and below the board art, with the army names. */
  static final double BAND = 28;
  /** Board units per art pixel for the blocks: foot 90 px, cavalry 100, elephants and chariots 110, leaders 57. */
  static final double BLOCK = 0.70;
  static final Color FRAME = new Color(0x2b2a33);

  /** A side's block colour (the scenario's colour=), toned for bands and text. */
  public static Color colour(String name) {
    if (name == null) return new Color(0x6f6f6f);
    switch (name) {
      case "gray": return new Color(0x77777a); case "brown": return new Color(0x7a4f33); case "blue": return new Color(0x3d64c4);
      case "tan": return new Color(0xa0804f); case "purple": return new Color(0x6a3f8f); case "green": return new Color(0x3f7a38);
      case "red": return new Color(0xa3282a); case "orange": return new Color(0xc0661a); default: return new Color(0x6f6f6f);
    }
  }
  /** The Victory Banner block of a side's army (its art prefix). */
  /**
   * The side's emblem in the status strip (Mark, 4 Nov 2026): the CCA label portrait of Caesar when he leads the side,
   * otherwise the side's Victory Banner block. Alexander's portrait is for his leader icon only (Mark, 18 Nov 2026: his
   * forces show the Greek banner block, blue).
   */
  /** The army's emblem on its bar and its Victory Banners: the army's banner block. A named leader's portrait is only his
   *  leader icon (Mark, 18 Nov 2026: Alexander's side the Greek banner; Caesar's side the Roman red banner). */
  public static BufferedImage sideEmblem(Game gm, Side s) { return bannerImage(gm, s); }
  /**
   * The army's label: the face of its banner block without the block's sides, or Alexander's or Caesar's own label when he
   * leads the army (Mark, 22 Nov 2026: "just the label would be better ... if the army is lead by Alexander (or Caesar)
   * use their specific label"); from 0.1.217 the leader block of commanderImage). Shown at the start of the army's bar.
   */
  public static BufferedImage armyLabel(Game gm, Side s) {
    return blockFace(commanderImage(gm, s));
  }
  /**
   * The army's commander icon, in the game's bar and the film's panel (CCUE standard, Mark, 29 Nov 2026: "use the leader
   * image as the commander icon in the left column (or HUD) (Alexander or Caesar if present, otherwise the generic one for
   * the lead army)"): Alexander's or Caesar's own leader block when he leads the army or stands in it, otherwise the army's
   * own leader block (its first leader's art), and the banner block only for an army with no leader.
   */
  static BufferedImage commanderImage(Game gm, Side s) {
    String cmd = gm == null ? null : gm.scenario.commander.get(s); cmd = cmd == null ? "" : cmd.toLowerCase(Locale.ROOT);
    BufferedImage own = cmd.contains("alexander") ? Art.get("alex.png") : cmd.contains("caesar") ? Art.get("caesar.png") : null;
    if (own != null) return own;
    BufferedImage generic = null;
    if (gm != null) for (Piece p : gm.pieces()) {
      if (p.side != s || !p.isLeader() || p.art == null) continue;
      String a = p.art.toLowerCase(Locale.ROOT);
      if (a.equals("alex") || a.equals("caesar")) { BufferedImage im = Art.get(a + ".png"); if (im != null) return im; }
      if (generic == null) generic = Art.get(p.art + ".png");
    }
    return generic != null ? generic : bannerImage(gm, s);
  }
  private static final Map<BufferedImage, BufferedImage> FACES = new IdentityHashMap<>();
  /** A block image's front face: the opaque square at its lower left (the block's top and right sides cut away). An image
   *  that is not a block (no sides) is returned as it is. */
  static synchronized BufferedImage blockFace(BufferedImage im) {
    if (im == null) return null;
    return FACES.computeIfAbsent(im, b -> {
      int w = b.getWidth(), h = b.getHeight(), top = 0, right = w - 1;
      while (top < h - 1 && (b.getRGB(2, top) >>> 24) < 128) top++;
      while (right > 0 && (b.getRGB(right, h - 3) >>> 24) < 128) right--;
      if (top < 4 || w - 1 - right < 4) return b;
      return b.getSubimage(0, top, right + 1, h - top);
    });
  }
  /** CCA's colours for marker edges and shadows (core "Markers stand off highlights", Mark, 1 Dec 2026: "For CCA, with
   *  its yellowy border, this core standard needs adapting"): the hex edges and sand tiles are pale yellow-ochre, so the
   *  edge is a near-black umber (a brown edge would sink into the ochre) and the shadow deeper and warmer than CCN's. */
  static { ccue.ui.MarkerContrast.palette = new ccue.ui.MarkerContrast.Palette(new Color(0x1c1004), new Color(40, 22, 0, 130)); }
  public static BufferedImage bannerImage(Game gm, Side s) {
    String a = gm == null ? null : gm.scenario.art.get(s);
    if (a != null && a.indexOf('+') > 0) a = a.substring(0, a.indexOf('+'));   // an army of two art sets carries the first's banner (Mark, 28 Nov 2026: "always use an official Victory Banner": Raphia's Ptolemaic army, est+spa, the Eastern banner)
    String f = a == null ? "banner.png" : a.equals("car") ? "carth banner.png" : a.equals("rom") ? "roman banner.png" : a.equals("greek") ? "grk_banner.png" : a + "_banner.png";
    BufferedImage im = Art.get(f);
    if (im != null && "est".equals(a)) im = shadedSides(im);
    return im != null ? im : Art.get("banner.png");
  }
  private static final Map<BufferedImage, BufferedImage> SHADED = new IdentityHashMap<>();
  /** A block whose sides barely differ from its face, with its sides darkened for the 3D look (Mark, 29 Nov 2026: "the
   *  eastern banner block needs more contrast between face and edges for 3d effect. Greek one is good"): the top side a
   *  little darker, the right side more, the face as it is. The art file is not changed. */
  static synchronized BufferedImage shadedSides(BufferedImage im) {
    return SHADED.computeIfAbsent(im, b -> {
      int w = b.getWidth(), h = b.getHeight(), top = 0, right = w - 1;
      while (top < h - 1 && (b.getRGB(2, top) >>> 24) < 128) top++;
      while (right > 0 && (b.getRGB(right, h - 3) >>> 24) < 128) right--;
      if (top < 4 || w - 1 - right < 4) return b;
      BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
      for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
        int c = b.getRGB(x, y), al = c >>> 24;
        double f = 1;
        if (x > right && y < top) f = (x - right) > (top - y) ? 0.56 : 0.78;   // the corner: split along its diagonal
        else if (x > right) f = 0.56; else if (y < top) f = 0.78;
        int r = (int) (((c >> 16) & 255) * f), gg = (int) (((c >> 8) & 255) * f), bl = (int) ((c & 255) * f);
        out.setRGB(x, y, al << 24 | r << 16 | gg << 8 | bl);
      }
      return out;
    });
  }

  final GamePanel panel;
  final Controller c;
  boolean flipped;
  public void setFlipped(boolean f) { flipped = f; repaint(); }
  Integer selected;            // piece selected to move or battle
  Hex hover;
  /** A Command card played, landed over its section (standards, "A card played lands where it acts"). */
  final CardLanding landing = new CardLanding(this);
  /** Test harness: point at a hex. */
  public void hoverForTest(Hex h) { hover = h; }
  /** Test harness: put every landed card away, as a click does. */
  /** A press on a landed card picks it up (core CardLanding: board units for the card, the canvas point for the hit). */
  boolean landingGrab(Point at) { Point2D b = toBoard(at.x, at.y); return landing.grab(b.getX(), b.getY(), at); }
  /** A Command card of this side still landed on this battlefield (core v0.204.0 CardLanding.showing): the computer waits for it before it ends its turn. */
  public boolean cardShown(Side s) { return landing.showing(x -> x == s); }
  public void sendOffAllForTest() { for (CardLanding.Play p : new ArrayList<>(landing.plays)) landing.sendOff(p); }
  double scale = 1, ox, oy;
  final Map<Integer, Hex> turnStart = new HashMap<>();
  int turnSeen = -1;
  /** The game the turn-start positions belong to (its scenario and first step): another game starts them afresh, while
   *  the same game rebuilt by an undo, a resync or a reload keeps them. */
  Game gameSeen; String gameKey; boolean keyBeforeStart;
  String overrideMovePiece;    // piece id awaiting an override destination click
  String manualMovePiece;      // #32: piece id awaiting its Manual destination click
  Integer manualDrag; Point manualDragAt;   // #32: a piece dragged in Manual (a unit; with Shift, its Leader)
  /** A unit dragged with the rules on (Opt.DRAG_MOVES): dropped on a hex it may move to or a unit it may attack, that is
   *  the move or the attack, exactly as the two clicks; a press that does not travel is a click. */
  Integer ruleDrag; Point ruleDragFrom; boolean ruleDragMoved;
  Piece ruleDragPiece(Hex h, MouseEvent e) {
    Game gm = g(); if (gm == null || h == null || !ViewOptions.on(Opt.DRAG_MOVES) || gm.anyManual()) return null;
    Decision d = gm.decision(); if (d == null || !c.canActOn(d) || (d.kind != Kind.MOVE && d.kind != Kind.COMBAT)) return null;
    Piece u = gm.unitAt(h), l = gm.leaderAt(h);
    Piece p = l != null && onLeader(h, e) && d.pieces.contains(l.id) ? l : u != null && d.pieces.contains(u.id) ? u : l != null && d.pieces.contains(l.id) ? l : null;
    if (p == null || !c.canActPiece(d, p)) return null;
    return d.kind == Kind.MOVE ? (gm.destinations(p).isEmpty() ? null : p) : (gm.targets(p).isEmpty() ? null : p);
  }
  Integer manualAttacker;      // #32: Attack… in Manual, waiting for the target's click
  /** The piece at h that this player may drag in Manual (Shift: the Leader), or null. */
  Piece manualPiece(Hex h, MouseEvent e) {
    Game gm = g(); if (gm == null || h == null || panel == null || gm.historySize() == 0) return null;
    Piece u = gm.unitAt(h), l = gm.leaderAt(h), p = e.isShiftDown() && l != null ? l : u != null ? u : l;
    return p != null && c.canCorrect(p.side) ? p : null;
  }
  final Set<Integer> aids = new LinkedHashSet<>();   // units with a pinned aid
  Point lastMouse = new Point();
  final List<CombatAnim> anims = new ArrayList<>();
  final javax.swing.Timer animTimer = new javax.swing.Timer(33, e -> { anims.removeIf(CombatAnim::done); if (anims.isEmpty()) ((javax.swing.Timer) e.getSource()).stop(); repaint(); });
  private int rollsSeen = -1; private Game rollsGame; private String rollsFirst;

  // ---------------------------------------------------------------- move animation (hex by hex)

  final Map<Integer, Hex> lastPos = new HashMap<>();
  /** Where each piece was last seen, kept after it is lost (lastPos forgets it): a lost leader's casualty dice are thrown
   *  where he fell, never at the board's centre (Mark, 26 Nov 2026: "I still saw LCCs ... rolled on the centre of the board
   *  far away from combat areas"). */
  final Map<Integer, Hex> lastSeen = new HashMap<>(); private Game seenGame;
  int lastPosHistory = -1;
  /** pieceId -> {path of hex centres, start time} */
  final Map<Integer, Object[]> moving = new HashMap<>();
  static final int HEX_MS = 230;
  /** A film in the figures view gives each hex longer, so the figures' stride is seen (core standard "Figures walk"; CCN
   *  0.1.317 the same). */
  static final int FILM_WALK_MS = 420;
  int hexMs() { return film && ViewOptions.on(Opt.FIGURES) ? FILM_WALK_MS : HEX_MS; }
  final javax.swing.Timer moveTimer = new javax.swing.Timer(30, e -> {
    long now = Clock.now();
    follow();
    moving.values().removeIf(m -> now - (Long) m[1] > (long) hexMs() * (((List<?>) m[0]).size() - 1));
    if (moving.isEmpty()) { ((javax.swing.Timer) e.getSource()).stop(); followId = null; }
    repaint();
  });
  // ---------------------------------------------------------------- lost blocks lift away and fade

  final Map<Integer, Integer> lastBlocks = new HashMap<>();
  /** {image, x, y, start ms, scale} */
  final List<Object[]> losses = new ArrayList<>();
  static final int LOSS_MS = 1100;
  final javax.swing.Timer lossTimer = new javax.swing.Timer(30, e -> {
    long now = Clock.now();
    losses.removeIf(o -> now - (Long) o[3] > LOSS_MS + 400);
    if (losses.isEmpty()) ((javax.swing.Timer) e.getSource()).stop();
    repaint();
  });
  void noteLosses(Game gm, boolean animate) {
    lastFall = 0;
    for (Piece p : gm.pieces()) {
      if (p.isLeader()) {   // a leader lost on his check stands where he was until its die has been read (Mark, 25 Nov 2026)
        Hex at = lastPos.get(p.id);
        if (animate && p.gone && at != null && ViewOptions.on(Opt.ANIMATION)) leaderGhosts.put(p.id, new Object[] { p, at, Clock.now() });
        continue;
      }
      int now = p.gone ? 0 : p.blocks; Integer was = lastBlocks.get(p.id);
      Hex at = p.hex != null ? p.hex : lastPos.get(p.id);
      if (animate && was != null && now < was && at != null && (ViewOptions.on(Opt.ANIMATION) || closeUp())) {
        BufferedImage fig = figArt(p);
        BufferedImage im = fig != null ? fig : Art.get(p.art + ".png");
        if (im != null) {
          Point2D c = centre(at);
          double sc = fig != null ? figHeight(p) / fig.getHeight() : trueScale(im);   // figures: the lost group, at its board size
          // after the battle's dice and volleys, while the figures are in clear view (Mark, 22 Nov 2026: "the final result
          // effect ... occurs after the dice roll and when the figures are clearer visible"); until then they stand, in the
          // unit as it was (core standard "The board never runs ahead of the game", Mark 25 Nov 2026): each block falls
          // once the dice that took it have landed and its volley has struck
          long[] when = lossTimes(gm, p.id, was - now);
          for (int k = 0; k < was - now; k++) {
            double ox = (k - (was - now - 1) / 2.0) * R * 0.35;
            when[k] += k * 180L;
            // the figure too, for the close-up pictures, which show figures while the map shows blocks (Mark, 22 Nov 2026,
            // on the film: "in the vignettes, a figure should fall and fade, not a block")
            BufferedImage f2 = p.isLeader() ? null : Art.get("fig_" + p.art + ".png");
            losses.add(new Object[] { im, c.getX() + ox, c.getY() + R * 0.1, when[k], sc, k % 2 == 0 ? 1.0 : -1.0, f2, f2 == null ? 0.0 : figHeight(p) / f2.getHeight() });
            Sounds.at("snd_hit_thud.wav", when[k] + LOSS_MS * 45 / 100);   // a thud as it hits the ground (films and the table)
            lastFall = Math.max(lastFall, when[k]); fallsUntil = Math.max(fallsUntil, when[k]);
          }
          held.put(p.id, when);   // the blocks stand in the unit until they fall
          if (p.gone) heldAt.put(p.id, at); else heldAt.remove(p.id);   // eliminated: it stands where it stood until then
          lossTimer.start();
        }
      }
      lastBlocks.put(p.id, now);
    }
  }
  /** Leaders lost this step, still drawn where they stood until the roll that took them has been read: id -> {leader,
   *  hex, when noted} (core standard "The board never runs ahead of the game"; Mark, 25 Nov 2026: "a leader who was killed
   *  on LCC1 ... disappeared from the hex before the LCC1 die roll display has concluded"). */
  final Map<Integer, Object[]> leaderGhosts = new HashMap<>();
  /** When a lost leader may go: once every roll of the step that names him has been read, and the step's results shown. */
  long leaderGoneAt(int id) {
    Game gm = g(); long until = resultsAt;
    if (gm != null) for (Map.Entry<Integer, Long> e : rollShownAt.entrySet()) {
      if (e.getKey() < gm.rolls.size() && gm.rolls.get(e.getKey()).targetId == id) until = Math.max(until, e.getValue());
    }
    return until;
  }
  void paintLeaderGhosts(Graphics2D g0, Decision d) {
    long now = Clock.now(); Game gm = g();
    for (Iterator<Map.Entry<Integer, Object[]>> it = leaderGhosts.entrySet().iterator(); it.hasNext(); ) {
      Map.Entry<Integer, Object[]> e = it.next(); Object[] v = e.getValue();
      if (escapeGhosts.containsKey(e.getKey()) || now > leaderGoneAt(e.getKey()) || now - (Long) v[2] > COMBAT_HOLD_MAX) { it.remove(); continue; }
      Piece l = (Piece) v[0]; Hex h = (Hex) v[1]; Piece u = gm == null ? null : gm.unitAt(h);
      if (u != null && u.side != l.side) u = null;
      Point2D c = centre(h), at = u != null ? leaderSpot(c, u) : c;
      Graphics2D gl = (Graphics2D) g0.create(); if (tilting()) gl.transform(tilt.upright(at));
      try { paintLeader(gl, l, at, u != null, d); } finally { gl.dispose(); }
    }
    if (!leaderGhosts.isEmpty()) animTimer.start();
  }
  /** Lost blocks still standing in their unit until their dice have landed and their volley struck: unit id -> when each
   *  falls (CCN UE's shownBlocks, Rolica and Eylau playtests, Nov 2026). */
  final Map<Integer, long[]> held = new HashMap<>();
  /** Units eliminated whose blocks still stand (until they fall): id -> the hex where they stood. */
  final Map<Integer, Hex> heldAt = new HashMap<>();
  /** The last block of this refresh to fall (0: none), and the last of any still to fall. */
  long lastFall, fallsUntil;
  /** Lost blocks of a unit not yet fallen. */
  int heldBlocks(Piece u) {
    long[] t = held.get(u.id); if (t == null) return 0;
    long now = Clock.now(); int k = 0; for (long x : t) if (x > now) k++;
    if (k == 0) { held.remove(u.id); heldAt.remove(u.id); }
    return k;
  }
  /** The blocks drawn for a unit: its blocks, and any whose dice are still being shown. */
  int shownBlocks(Piece u) {
    int now = u.gone ? 0 : u.blocks, k = heldBlocks(u);
    return k == 0 ? now : Math.min(Math.max(now, Math.max(u.kind == null ? 0 : u.kind.blocks, u.startBlocks)), now + k);
  }
  /** The unit as it is to be drawn now: itself, or (hits still to fall) a copy with the blocks it is shown with. */
  Piece drawn(Piece u) {
    if (u == null || u.isLeader()) return u;
    int s = shownBlocks(u);
    return s == u.blocks && !u.gone ? u : u.drawnAs(s, u.gone ? heldAt.get(u.id) : u.hex);
  }
  /** The unit the board shows on h, as it shows it: its blocks not yet fallen kept, an eliminated unit still standing
   *  (hover cards follow the board, not the game; core standard "The board never runs ahead of the game"). */
  Piece shownUnitAt(Game gm, Hex h) {
    Piece u = gm.unitAt(h);
    if (u != null) return drawn(u);
    return heldGoneAt(gm, h);
  }
  /** An eliminated unit still standing on h (its blocks to fall), or null. */
  Piece heldGoneAt(Game gm, Hex h) {
    if (heldAt.isEmpty()) return null;
    for (Map.Entry<Integer, Hex> e : new ArrayList<>(heldAt.entrySet())) {
      if (!e.getValue().equals(h)) continue;
      Piece p; try { p = gm.piece(e.getKey()); } catch (RuntimeException x) { heldAt.remove(e.getKey()); continue; }
      if (p.gone && heldBlocks(p) > 0) return drawn(p);
    }
    return null;
  }
  /**
   * When each of a unit's lost blocks falls: a block lost to a roll of this step once that roll has been shown (its dice
   * landed and read, its volley struck: {@link #rollShownAt}); a block lost otherwise after the step's last roll. Without
   * anything shown (no animation, a load), at once.
   */
  long[] lossTimes(Game gm, int id, int lost) {
    long now = Clock.now(); long[] t = new long[Math.max(0, lost)]; Arrays.fill(t, Math.max(now, resultsAt));
    long[] jf = jumpFalls == null ? null : jumpFalls.get(id);
    if (jf != null && jf.length > 0) { for (int k = 0; k < t.length; k++) t[k] = Math.max(now, jf[Math.min(k, jf.length - 1)]); return t; }
    if (lost <= 0 || rollShownAt.isEmpty()) return t;
    int k = 0;
    for (int i = rollsFrom; i < gm.rolls.size() && k < lost; i++) {
      Long at = rollShownAt.get(i); if (at == null) continue;
      Game.Roll r = gm.rolls.get(i); if (r.targetId != id) continue;
      int hits = DiceEffect.of(gm, i)[0];
      // a Rampage's and a blocked retreat's losses: as their result says (a Rampage's hits come off right after its own
      // dice, not with the trampling after it: Mark, 30 Nov 2026)
      if (r.title != null && ("roll.trampled".equals(r.title.key) || "roll.rampage".equals(r.title.key)) && r.result != null && r.result.args.length > 0 && r.result.args[0] instanceof Integer) hits = (Integer) r.result.args[0];   // a blocked retreat's losses: no dice
      for (int j = 0; j < hits && k < lost; j++) t[k++] = Math.max(now, at);
    }
    return t;
  }
  /** A lost figure or block falls over and fades away (Mark, 22 Nov 2026: "losses as a figure or figures falling down and
   *  fading away"): it stands until its time, topples about its foot (each next one the other way), then fades. */
  void paintLosses(Graphics2D g0) {
    long now = Clock.now();
    for (Object[] o : losses) {
      if (now < (Long) o[3]) continue;   // still standing in its unit (drawn())
      double t = Math.max(0, Math.min(1, (now - (Long) o[3]) / (double) LOSS_MS));
      BufferedImage im = (BufferedImage) o[0]; double sc = (Double) o[4], dir = o.length > 5 ? (Double) o[5] : 1;
      if (o.length > 7 && o[6] != null && figures() && im != o[6]) { im = (BufferedImage) o[6]; sc = (Double) o[7]; }   // figures shown now (the close-up's pictures): the figure falls
      double w = im.getWidth() * sc, h = im.getHeight() * sc, x = (Double) o[1], y = (Double) o[2];
      double fall = Math.min(1, t / 0.55); fall = fall * fall;   // gathers speed as it goes over
      Graphics2D g = (Graphics2D) g0.create();
      g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
      g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) Math.max(0, 1 - Math.max(0, t - 0.45) / 0.55)));
      g.translate(x, y + h / 2 + 4 * t);   // its foot
      g.rotate(dir * fall * Math.PI * 0.47);
      g.drawImage(im, (int) (-w / 2), (int) -h, (int) w, (int) h, null);
      g.dispose();
    }
  }
  /** When this step's battle results show (losses fall then): after the last volley, or now when there is no battle. */
  long resultsAt;

  /** How many steps at once still animate as moves (a group moving together, played as one: GameFilm widens it). */
  public int moveWindow = 3;
  /** Called on refresh: pieces that changed hex since the last refresh slide there hex by hex. */
  void animateMoves() {
    Game gm = g(); if (gm == null) return;
    int hs = gm.historySize();
    boolean small = lastPosHistory >= 0 && hs > lastPosHistory && hs - lastPosHistory <= moveWindow;
    if (!small && hs != lastPosHistory) {   // a load, an undo or a jump: the game as it is, nothing waiting to be shown
      held.clear(); heldAt.clear(); fallsUntil = 0; combatHold = null; resultsAt = Math.min(resultsAt, Clock.now());
    }
    noteLosses(gm, small || jumpFalls != null);   // a film's segue: the blocks lost meanwhile fall when the segue shows what took them
    jumpFalls = null;
    if (small && ViewOptions.on(Opt.MOVE_ANIM)) {
      // a move made in the same step as dice (a retreat, an evade, a unit pushed back): it starts once the dice have landed
      // and the hits have come off (as CCN UE, Rolica, Mark 16 Nov 2026; core standard "The board never runs ahead of the game")
      Integer mover = null; long moveStart = Clock.now();
      // (also a move in the next step, made at once by the computer player or the table: it waits as well)
      moveStart = Math.max(moveStart, Math.max(resultsAt, fallsUntil > moveStart ? fallsUntil + LOSS_MS / 2 : 0));
      for (Map.Entry<Integer, List<Object[]>> e : escapes.entrySet()) {   // an escape: into each enemy unit's hex, held there for its dice
        Piece p = gm.piece(e.getKey()); Hex was = lastPos.get(p.id); if (was == null) continue;
        List<Point2D> pts = new ArrayList<>(); Hex cur = was; pts.add(centre(was));
        for (Object[] st : e.getValue()) {
          Hex at = (Hex) st[0]; List<Hex> leg = hexPath(gm, cur, at, p);
          for (int k = 1; k < leg.size(); k++) pts.add(k == leg.size() - 1 ? leaderSpot(centre(at), gm.unitAt(at)) : centre(leg.get(k)));
          Point2D stop = pts.get(pts.size() - 1);
          long arrive = escapeFrom.getOrDefault(p.id, moveStart) + (long) hexMs() * (pts.size() - 1);
          for (long w = Math.max(0, (Long) st[2] - arrive); w > 0; w -= hexMs()) pts.add(stop);   // waits there for the dice
          cur = at;
        }
        if (!p.gone && p.hex != null) { List<Hex> leg = hexPath(gm, cur, p.hex, p); for (int k = 1; k < leg.size(); k++) pts.add(centre(leg.get(k))); }
        else escapeGhosts.put(p.id, p);   // lost there: he stands in that hex until the dice are read
        moving.put(p.id, new Object[] { pts, escapeFrom.getOrDefault(p.id, moveStart) });
        if (mover == null) mover = p.id;
      }
      // a retreat the game makes without asking (one way open): announced before it moves (core v0.67.0 "A forced retreat
      // is announced"; Mark, 1 Dec 2026: never "done without the players knowledge"): ring, way and end hex for FORCED_MS
      Action.Type lastType = null; try { List<String> eh = gm.encodedHistory(); if (!eh.isEmpty()) lastType = Action.decode(eh.get(eh.size() - 1)).type; } catch (RuntimeException ex) { lastType = null; }
      boolean pushStep = !film && hs == lastPosHistory + 1 && (lastType == Action.Type.ROLL || lastType == Action.Type.ATTACK || lastType == Action.Type.BONUS_ATTACK || lastType == Action.Type.IGNORE_FLAGS || lastType == Action.Type.RESPOND);
      forced = null;
      for (Piece p : gm.pieces()) {
        Hex was = lastPos.get(p.id);
        if (p.gone || p.hex == null || was == null || was.equals(p.hex) || escapes.containsKey(p.id) || p.isLeader() || !pushStep || p.id == retreatUnit && retreatQueue != null) continue;
        if (p.side == gm.active() && lastType != Action.Type.IGNORE_FLAGS && lastType != Action.Type.ROLL) continue;
        forced = new Object[] { p.id, hexPath(gm, was, p.hex, p), moveStart, moveStart + FORCED_MS };
        moveStart += FORCED_MS; break;
      }
      for (Piece p : gm.pieces()) {
        Hex was = lastPos.get(p.id);
        if (p.gone || p.hex == null || was == null || was.equals(p.hex) || escapes.containsKey(p.id)) continue;
        List<Hex> fp = filmPaths.get(p.id);   // a film's retreat or evade: along the hexes it went through
        List<Hex> mv = gm.routes.get(p.id);   // a move: along the legal route it took (Mark, 3 Dec 2026: never through illegal hexes)
        List<Hex> route = fp != null && fp.size() > 1 && fp.get(0).equals(was) && fp.get(fp.size() - 1).equals(p.hex) ? fp
            : mv != null && mv.size() > 1 && mv.get(0).equals(was) && mv.get(mv.size() - 1).equals(p.hex) ? mv : hexPath(gm, was, p.hex, p);
        List<Point2D> pts = new ArrayList<>(); for (Hex h : route) pts.add(centre(h));
        moving.put(p.id, new Object[] { pts, moveStart, p.side == gm.active() });   // the side moving (not retreating) faces its way
        if (mover == null || !p.isLeader()) mover = p.id;
      }
      // a unit or leader leaving the battlefield (an evade off it, an exit): seen going off the nearest edge, with a legend
      // saying why (Mark, 1 Dec 2026: "when a leader leaves the board show the movement and put up a text explanation";
      // "retreats or evades off the board")
      for (Piece p : gm.pieces()) {
        Hex was = lastPos.get(p.id);
        if (was == null || !(p.gone || p.hex == null) || escapes.containsKey(p.id)) continue;
        ccue.engine.Msg why = leftBy(gm, p.id); if (why == null) continue;
        Point2D a = centre(was); double bw = boardW(), bh = boardH();
        double[] dist = { a.getY(), bh - a.getY(), a.getX(), bw - a.getX() };
        int e = 0; if (!"log.exits".equals(why.key) && !"log.wagonExits".equals(why.key)) e = a.getY() > bh / 2 ? 1 : 0;   // an evade: back towards its own edge
        else for (int k = 1; k < 4; k++) if (dist[k] < dist[e]) e = k;
        double off = R * 2.2;
        Point2D b = e == 0 ? new Point2D.Double(a.getX(), -off) : e == 1 ? new Point2D.Double(a.getX(), bh + off) : e == 2 ? new Point2D.Double(-off, a.getY()) : new Point2D.Double(bw + off, a.getY());
        int steps = Math.max(1, (int) Math.round(a.distance(b) / (R * SQ3)));
        List<Point2D> pts = new ArrayList<>(); for (int k = 0; k <= steps; k++) pts.add(new Point2D.Double(a.getX() + (b.getX() - a.getX()) * k / steps, a.getY() + (b.getY() - a.getY()) * k / steps));
        long t0 = moveStart + OFF_READ / 2;
        moving.put(p.id, new Object[] { pts, t0, false });
        escapeGhosts.put(p.id, p);
        escLegends.add(new Object[] { was, moveStart, t0 + (long) hexMs() * steps + OFF_READ / 2, p, null, 0, offTitle(gm, p, why) });
        if (mover == null) mover = p.id;
      }
      if (mover != null && balloonOn() && bClose < 0) bClose = moveStart;   // a retreat or evade: the balloon goes back into the unit as it moves off
      if (mover != null && camera.active() && film && camera.mode == ccue.ui.CloseUpCamera.Mode.ZOOM) widenFor(moveStart);   // a film: out only as far as the retreat needs
      else if (mover != null && camera.active()) closeUpRetreat(mover, moveStart);   // a retreat out of the close-up: back to the player's view, following it
      if (!moving.isEmpty()) moveTimer.start();
    }
    filmPaths.clear(); escapes.clear(); escapeFrom.clear();
    lastPos.clear(); for (Piece p : gm.pieces()) if (!p.gone && p.hex != null) lastPos.put(p.id, p.hex);
    if (gm != seenGame) { seenGame = gm; lastSeen.clear(); }
    lastSeen.putAll(lastPos);
    lastPosHistory = hs;
  }
  /** How long the legend over a unit leaving the battlefield is read, before and after it goes. */
  static final long OFF_READ = 1800;
  /** The legend over a piece leaving the battlefield, headed by what it does (Mark, 1 Dec 2026: "title by the game action
   *  e.g. Leader escapes... or Leader evades..."): {head, body}. */
  static String[] offTitle(Game gm, Piece p, ccue.engine.Msg why) {
    String k = "log.leaderOff".equals(why.key) ? "evade" : "log.leaderOffLost".equals(why.key) ? "lost" : "exit";
    String n; try { n = I18n.piece(gm, p).replaceAll("\\s+unit$", ""); } catch (RuntimeException e) { n = ""; }
    return new String[] { I18n.t("ui.board.off." + k, n), I18n.t("ui.board.off." + k + "Body") };
  }
  /** The log line that took a piece off the battlefield (an evade off it, an exit), among the latest; null if none (it
   *  was eliminated). */
  static ccue.engine.Msg leftBy(Game gm, int id) { return leftBy(gm, id, 12); }
  static ccue.engine.Msg leftBy(Game gm, int id, int back) {
    List<ccue.engine.Msg> l = gm.logMsgs();
    for (int k = l.size() - 1; k >= Math.max(0, l.size() - back); k--) {
      ccue.engine.Msg m = l.get(k);
      if (!("log.leaderOff".equals(m.key) || "log.leaderOffLost".equals(m.key) || "log.exits".equals(m.key) || "log.wagonExits".equals(m.key)) || m.args.length == 0) continue;
      Object a = m.args[0]; int mid = a instanceof ccue.engine.Msg.Ref ? ((ccue.engine.Msg.Ref) a).id() : a instanceof ccue.engine.Msg.P ? ((ccue.engine.Msg.P) a).id : -1;
      if (mid == id) return m;
    }
    return null;
  }
  /** A forced retreat being announced: {unit id, its way (hexes), from, until (clock)}; null when none. */
  Object[] forced;
  static final int FORCED_MS = 1500;
  /** The forced-retreat notice: the unit ringed, its one way drawn, its end hex lit, and the words over it. */
  /** How far above a hex's centre its retreat label stands in the tilted view (hex radii), clear of the blocks. */
  static final double LABEL_LIFT = 1.2;
  void paintForced(Graphics2D g) { paintForced(g, g); }
  /** g: what lies on the board (the tilted view's PLANE graphics); up: the labels held up to the player (UPRIGHT). */
  void paintForced(Graphics2D g, Graphics2D up) {
    // core "Point-and-click retreats": each lit hex labelled, over the pieces, at the top of the hex in the dice labels'
    // look (core v0.69.0 HexLabel), the flags ignored as the "May Ignore" mark and its count (core v0.68.0)
    for (Map.Entry<Hex, String> e : retreatLabels.entrySet()) {
      Point2D ct = centre(e.getKey());
      // tilted: held up over the standing blocks, above the hex's centre, not on the block's face
      boolean standing = up instanceof ccue.ui.ProjectingGraphics;
      Graphics2D lu = standing ? ((ccue.ui.ProjectingGraphics) up).anchored(ct) : up;
      ccue.ui.HexLabel.paint(lu, ct.getX(), ct.getY() - R * (standing ? LABEL_LIFT : 0.80), R * 0.40, retreatFlags.contains(e.getKey()) ? ignoreFlagImage() : null, e.getValue(), null);
      if (standing) lu.dispose();
    }
    Object[] f = forced; if (f == null) return;
    long now = Clock.now(); if (now > (Long) f[3]) { forced = null; return; }
    if (now < (Long) f[2]) { repaint(); return; }
    @SuppressWarnings("unchecked") List<Hex> way = (List<Hex>) f[1]; if (way == null || way.size() < 2) return;
    Piece p = g().piece((Integer) f[0]);
    Hex end = way.get(way.size() - 1), from = way.get(0);
    Path2D hp = hexPath(centre(end), R - 3);
    g.setColor(new Color(255, 160, 40, 150)); g.fill(hp); g.setColor(new Color(255, 160, 40).darker()); g.setStroke(new BasicStroke(3f)); g.draw(hp);
    Path2D line = new Path2D.Double(); Point2D p0 = centre(from); line.moveTo(p0.getX(), p0.getY());
    for (int k = 1; k < way.size(); k++) { Point2D q = centre(way.get(k)); line.lineTo(q.getX(), q.getY()); }
    g.setColor(new Color(120, 60, 0, 220)); g.setStroke(new BasicStroke(5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1, new float[] { 2, 10 }, 0)); g.draw(line);
    g.setColor(new Color(255, 230, 90, 230)); g.setStroke(new BasicStroke(4f)); g.draw(hexPath(p0, R - 5));
    siegeTag(up, from, I18n.t("ui.board.forcedRetreat", I18n.piece(g(), p), way.size() - 1), new Color(0x5e5e5e), -0.62);
    repaint();
  }
  /** The hexes a piece went through in a film's step (a retreat or evade of several hexes played as one movement):
   *  GameFilm sets them, the next refresh follows them. */
  public final Map<Integer, List<Hex>> filmPaths = new HashMap<>();
  /** A film's segue over a stretch left out (Mark, 25 Nov 2026: "if we are going to skip parts for manoeuvre - give a
   *  summary in the segue - show how the positions have altered by movement arrows"): where each piece was and is now
   *  {from x, y, to x, y, side (0 top, 1 bottom), 0 moved / 1 lost / 3 a leader with its unit, the piece}, in board units, and when they were put up (film clock). */
  public List<double[]> segue; public long segueAt;
  /** A film's segue over a stretch left out: when each unit's blocks lost meanwhile fall (film clock), set before the
   *  segue's first refresh and used by it, so no unit shows its losses before the segue shows the attack that took them
   *  (Mark, 29 Nov 2026: "still not fixed this premature hit"; core "The board never runs ahead of the game"). */
  public Map<Integer, long[]> jumpFalls;
  /** When a segue's lost marks (kind 1) show their cross, ms after segueAt: after the moves, or (s[7], a quiet run) once
   *  the attack that took the unit has its result up. */
  public static long crossAt(double[] s, int nMoves) { return s.length > 7 ? pushAt(nMoves, (int) s[7]) : SEGUE_LEAD + (nMoves > 0 ? SEGUE_MOVE : 0) + 200; }
  /** A quiet run played through (GameFilm.quietRun): its attacks are marks of kind 2 {attacker x, y, target x, y, side,
   *  2}, drawn after the moves, each with its result as a small legend at the target (Mark, 26 Nov 2026: "movement or
   *  attack arrows perhaps - with local legends where little happens"); the legends by mark, null for none. */
  public List<String> segueText;
  /** When the k-th attack of a quiet run is drawn (ms after segueAt), the moves having been drawn first. */
  public static long attackAt(int nMoves, int k) { return SEGUE_LEAD + (nMoves > 0 ? SEGUE_MOVE : 0) + 300 + k * 450L; }
  /** A segue's moves: after SEGUE_LEAD every unit that moved starts from where it stood and slides to where it stands,
   *  all together in one move over SEGUE_MOVE, its arrow following it (Mark, 26 Nov 2026: "show it silently in one move
   *  for all units, with the direction arrows following - don't start from their final positions!"). */
  public static final int SEGUE_LEAD = 300, SEGUE_MOVE = 1100;
  /** The moves of a segue that slide together at the start: all but those forced back by a quiet run's attack (s[7]). */
  public static int firstMoves(List<double[]> marks) { int n = 0; for (double[] m : marks) if (m[5] == 0 && m.length <= 7) n++; return n; }
  /** When a unit forced back by the k-th attack starts to slide (ms after segueAt): once that attack's arrow and result are
   *  up. */
  public static long pushAt(int nMoves, int k) { return attackAt(nMoves, k) + 450; }
  /** How far a mark's slide has got, 0 to 1 eased: the first moves together, a unit forced back after its attack. */
  double slide(double[] s, int nMoves) {
    long start = s.length > 7 && (s[5] == 0 || s[5] == 3) ? pushAt(nMoves, (int) s[7]) : SEGUE_LEAD;
    double t = Math.max(0, Math.min(1, (Clock.now() - segueAt - start) / (double) SEGUE_MOVE));
    return t * t * (3 - 2 * t);
  }
  /** How far a segue's one move has got, 0 to 1 eased (-1: no segue). */
  double segueMove() {
    if (segue == null || segue.isEmpty()) return -1;
    double t = Math.max(0, Math.min(1, (Clock.now() - segueAt - SEGUE_LEAD) / (double) SEGUE_MOVE));
    return t * t * (3 - 2 * t);
  }
  /** Where a piece sliding in a segue is drawn now (null: it is not one of them). */
  Point2D segueAtNow(int id) {
    if (segue == null || segue.isEmpty()) return null;
    int nMoves = firstMoves(segue);
    for (double[] s : segue) if (s.length > 6 && (int) s[6] == id && (s[5] == 0 || s[5] == 3)) {
      double e = slide(s, nMoves); if (e >= 1) return null;
      return new Point2D.Double(s[0] + (s[2] - s[0]) * e, s[1] + (s[3] - s[1]) * e);
    }
    return null;
  }
  void paintSegue(Graphics2D g0) {
    if (segue == null || segue.isEmpty()) return;
    long el = Clock.now() - segueAt;
    Graphics2D g = (Graphics2D) g0.create();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    // each arrow is drawn out from where the unit stood to where it stands, one after another (Mark, 25 Nov 2026: the
    // segue should be seen), then the crosses come up where units fell
    int nMoves = firstMoves(segue);
    int ka = 0;
    for (int si = 0; si < segue.size(); si++) {
      double[] s = segue.get(si);
      Color c = sideColor(s[4] == 0 ? Side.TOP : Side.BOTTOM);
      if (s[5] == 3) continue;   // a leader going with its unit: it slides, its unit's arrow is enough
      if (s[5] == 2) { paintAttackMark(g, s, c, el - attackAt(nMoves, ka++), null); continue; }   // its legend later, on top of everything (paintSegueLegends)
      boolean lost = s[5] == 1;
      double e = slide(s, nMoves);
      double a = lost ? Math.max(0, Math.min(1, (el - crossAt(s, nMoves)) / 500.0)) : Math.min(1, e * 3);
      if (a <= 0) continue;
      if (lost) {   // lost meanwhile: a red cross where it stood
        double r = R * 0.28; g.setStroke(new BasicStroke(9f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); g.setColor(new Color(255, 255, 255, (int) (200 * a)));
        g.draw(new Line2D.Double(s[0] - r, s[1] - r, s[0] + r, s[1] + r)); g.draw(new Line2D.Double(s[0] - r, s[1] + r, s[0] + r, s[1] - r));
        g.setStroke(new BasicStroke(5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); g.setColor(new Color(200, 30, 25, (int) (230 * a)));
        g.draw(new Line2D.Double(s[0] - r, s[1] - r, s[0] + r, s[1] + r)); g.draw(new Line2D.Double(s[0] - r, s[1] + r, s[0] + r, s[1] - r));
        continue;
      }
      double dx = (s[2] - s[0]) * e, dy = (s[3] - s[1]) * e, len = Math.hypot(dx, dy); if (len < 1) continue;
      double ux = dx / len, uy = dy / len, head = Math.min(R * 0.42, len * 0.45), x1 = s[0] + dx - ux * R * 0.35 * e, y1 = s[1] + dy - uy * R * 0.35 * e;   // the head short of the piece, so it shows
      double x0 = s[0] + ux * R * 0.15, y0 = s[1] + uy * R * 0.15;
      Path2D hd = new Path2D.Double(); hd.moveTo(x1, y1); hd.lineTo(x1 - ux * head - uy * head * 0.55, y1 - uy * head + ux * head * 0.55); hd.lineTo(x1 - ux * head + uy * head * 0.55, y1 - uy * head - ux * head * 0.55); hd.closePath();
      Line2D shaft = new Line2D.Double(x0, y0, x1 - ux * head * 0.8, y1 - uy * head * 0.8);
      g.setColor(new Color(255, 255, 255, (int) (210 * a))); g.setStroke(new BasicStroke(13f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); g.draw(shaft); g.draw(hd);
      g.setColor(new Color(c.getRed(), c.getGreen(), c.getBlue(), (int) (235 * a))); g.setStroke(new BasicStroke(7f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); g.draw(shaft); g.fill(hd);
      g.setColor(new Color(c.getRed(), c.getGreen(), c.getBlue(), (int) (90 * a))); g.fill(new Ellipse2D.Double(s[0] - R * 0.2, s[1] - R * 0.2, R * 0.4, R * 0.4));   // where it started
    }
    g.dispose();
  }
  /** An attack of a quiet run: a dashed arrow from the attacker to its target, drawn out over 400 ms, then its result at
   *  the target on a small dark label. */
  void paintAttackMark(Graphics2D g, double[] s, Color c, long t, String legend) {
    if (t <= 0) return;
    double grow = Math.min(1, t / 400.0), e = grow * grow * (3 - 2 * grow);
    double dx = (s[2] - s[0]) * e, dy = (s[3] - s[1]) * e, len = Math.hypot(dx, dy);
    if (len >= 1) {
      double ux = dx / len, uy = dy / len, head = Math.min(R * 0.32, len * 0.4);
      double x0 = s[0] + ux * R * 0.3, y0 = s[1] + uy * R * 0.3, x1 = s[0] + dx - ux * R * 0.45 * e, y1 = s[1] + dy - uy * R * 0.45 * e;
      Path2D hd = new Path2D.Double(); hd.moveTo(x1, y1); hd.lineTo(x1 - ux * head - uy * head * 0.6, y1 - uy * head + ux * head * 0.6); hd.lineTo(x1 - ux * head + uy * head * 0.6, y1 - uy * head - ux * head * 0.6); hd.closePath();
      Line2D shaft = new Line2D.Double(x0, y0, x1 - ux * head * 0.8, y1 - uy * head * 0.8);
      g.setColor(new Color(255, 255, 255, 200)); g.setStroke(new BasicStroke(9f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); g.draw(shaft); g.draw(hd);
      g.setColor(BoardColours.TARGET); g.setStroke(new BasicStroke(4.5f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND, 1f, new float[] { 10f, 7f }, 0f)); g.draw(shaft); g.fill(hd);
    }
    paintLegend(g, s, t, legend);
  }
  /** A quiet run's legends, last of all on the battlefield: a popup lies over everything already there (Mark, 1 Dec 2026:
   *  "popup labels - like any popup should overlay anything already on screen"). */
  void paintSegueLegends(Graphics2D g0) {
    if (segue == null || segue.isEmpty() || segueText == null) return;
    long el = Clock.now() - segueAt; int nMoves = firstMoves(segue), ka = 0;
    Graphics2D g = (Graphics2D) g0.create(); g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    for (int si = 0; si < segue.size(); si++) {
      double[] s = segue.get(si); if (s[5] != 2) continue;
      long t = el - attackAt(nMoves, ka++);
      paintLegend(g, s, t, si < segueText.size() ? segueText.get(si) : null);
    }
    g.dispose();
  }
  void paintLegend(Graphics2D g, double[] s, long t, String legend) {
    if (legend == null || t < 450) return;
    float a = (float) Math.min(1, (t - 450) / 300.0);
    Font fo = new Font(Font.SANS_SERIF, Font.BOLD, (int) Math.round(R * 0.3)); g.setFont(fo);
    java.awt.FontMetrics fm = g.getFontMetrics(); int tw = fm.stringWidth(legend), th = fm.getAscent() + fm.getDescent();
    double lx = s[2] - tw / 2.0 - 6, ly = s[3] + R * 0.45;
    g.setColor(new Color(20, 18, 24, (int) (205 * a))); g.fill(new RoundRectangle2D.Double(lx, ly, tw + 12, th + 6, 8, 8));
    g.setColor(new Color(255, 246, 225, (int) (255 * a))); g.drawString(legend, (float) (lx + 6), (float) (ly + 3 + fm.getAscent()));
  }
  /** The hexes a piece went through from {@code from} (where it started the turn) to {@code to} (where it is): the legal
   *  route the engine found as it moved (Game.routes), then, when it has been displaced since (a retreat), on from that
   *  move's end the way it was displaced. Hex by hex, never a straight line across (CCN #206; core "Moves along a legal route"). */
  static List<Hex> trailHexes(Game gm, Piece p, Hex from, Hex to) {
    List<Hex> took = gm.routes.get(p.id);
    if (took != null && took.size() > 1 && took.get(0).equals(from)) {
      Hex end = took.get(took.size() - 1);
      if (end.equals(to)) return took;
      List<Hex> way = new ArrayList<>(took), on = hexPath(gm, end, to, p);
      way.addAll(on.subList(1, on.size()));
      return way;
    }
    return hexPath(gm, from, to, p);
  }
  /** A plausible route for the animation: shortest path over passable hexes not held by other units. */
  static List<Hex> hexPath(Game gm, Hex from, Hex to, Piece p) {
    List<Hex> free = hexPath(gm, from, to, p, true);
    return free.size() == 2 && !free.get(0).equals(free.get(1)) && !gm.board.adjacent(free.get(0), free.get(1)) ? hexPath(gm, from, to, p, false) : free;
  }
  /** As above; {@code clear} false lets the route pass through other units' hexes (an elephant's retreat or a push
   *  through a crowd), so it still goes hex by hex instead of jumping straight across. */
  static List<Hex> hexPath(Game gm, Hex from, Hex to, Piece p, boolean clear) {
    Map<Hex, Hex> prev = new HashMap<>(); Deque<Hex> q = new ArrayDeque<>(); prev.put(from, from); q.add(from);
    while (!q.isEmpty()) {
      Hex h = q.poll(); if (h.equals(to)) break;
      for (Hex n : gm.board.neighbours(h)) {
        if (prev.containsKey(n)) continue;
        if (!n.equals(to) && (gm.board.terrain(n).impassable() || (clear && gm.unitAt(n) != null && gm.unitAt(n) != p))) continue;
        prev.put(n, h); q.add(n);
      }
    }
    LinkedList<Hex> path = new LinkedList<>();
    if (!prev.containsKey(to)) { path.add(from); path.add(to); return path; }
    for (Hex h = to; ; h = prev.get(h)) { path.addFirst(h); if (h.equals(from)) break; }
    return path;
  }
  /** Where a moving piece is drawn now (null when it is not animating). */
  Point2D movingAt(int id) {
    if (film && segue != null) { Point2D sg = segueAtNow(id); if (sg != null) return sg; }
    Object[] m = moving.get(id); if (m == null) return null;
    @SuppressWarnings("unchecked") List<Point2D> pts = (List<Point2D>) m[0];
    if (pts.size() < 2) return null;
    double t = (Clock.now() - (Long) m[1]) / (double) hexMs();
    if (t <= 0) return pts.get(0);   // waiting for the dice and hits of its step: where it was
    int i = Math.min(pts.size() - 2, (int) t); if (i < 0) return pts.get(0);
    double f = Math.min(1, t - i);
    f = f * f * (3 - 2 * f);
    Point2D a = pts.get(i), b = pts.get(i + 1);
    return new Point2D.Double(a.getX() + (b.getX() - a.getX()) * f, a.getY() + (b.getY() - a.getY()) * f);
  }

  /** A moving piece's stride now: {hexes covered (eased, as drawn), the route's hexes}, or null when it stands (core
   *  standard "Figures walk", ccue.ui.Stride). A wait in a hex for its dice stands still. */
  double[] strideAt(int id) {
    if (film && segue != null && segueAtNow(id) != null) return null;
    Object[] m = moving.get(id); if (m == null) return null;
    @SuppressWarnings("unchecked") List<Point2D> pts = (List<Point2D>) m[0];
    int n = pts.size() - 1; if (n < 1) return null;
    double t = (Clock.now() - (Long) m[1]) / (double) hexMs();
    if (t <= 0 || t >= n) return null;
    int i = (int) t; if (pts.get(i).distance(pts.get(i + 1)) < 1) return null;
    while (n > 1 && pts.get(n).distance(pts.get(n - 1)) < 1) n--;   // the waits at the end are not ground covered
    return new double[] { ccue.ui.Stride.travelled(t, n), n };
  }
  /** How a unit's figures go: foot on foot, horse and elephants with a rocking gait, war machines on wheels. */
  static ccue.ui.Stride.Gait gait(Piece u) {
    if (u.kind.warMachine()) return ccue.ui.Stride.Gait.WHEELS;
    return u.kind.foot ? ccue.ui.Stride.Gait.FOOT : ccue.ui.Stride.Gait.HORSE;
  }
  /** Delayed combat animations still to start. */
  int pendingAnims;
  /** Something is still being animated (moves, combat volleys, lost blocks): the battlefield must not be turned yet. */
  public boolean busy() { return stepsWaiting.getAsBoolean() || animating(); }
  /** Steps received and waiting their turn (the module's ShowSteps queue): the board counts as busy meanwhile. */
  public static volatile java.util.function.BooleanSupplier stepsWaiting = () -> false;
  /** The board itself is still showing a step: {@link #busy()} without the steps waiting to be applied. */
  public boolean animating() { return !anims.isEmpty() || !moving.isEmpty() || !losses.isEmpty() || pendingAnims > 0 || Clock.now() < resultsAt || closeUp() && !battleOpen() && !(keepZoom && camera.closing()); }
  /** The board has taken in every step of the game (its last refresh saw the game's history as it stands). */
  public boolean caughtUp() { Game gm = g(); return gm == null || lastPosHistory == gm.historySize(); }
  /** A film's close-up kept for the next fight, which is in view: the map pans to it instead of zooming out and in again
   *  (Mark, 29 Nov 2026: "don't zoom out again if the next combat action fits within - even partially - the current frame -
   *  centre on the action instead") */
  boolean keepZoom;
  /** Keeps the close-up on (for this step and its hold; each step looks again) until the next fight's own close-up takes over. */
  void keepZoomFor(long until) { keepZoom = true; camera.holdUntil(until); }
  /** Whether the hexes' centres, with half a hex round them, are in the close-up's view now. */
  boolean inZoomView(Hex... hs) {
    if (!camera.active() || camera.mode != ccue.ui.CloseUpCamera.Mode.ZOOM || camera.returning()) return false;
    Rectangle2D v = liveView();
    for (Hex h : hs) { if (h == null) return false; Point2D c = centre(h); if (c.getX() < v.getMinX() - R * 0.5 || c.getX() > v.getMaxX() + R * 0.5 || c.getY() < v.getMinY() - R * 0.5 || c.getY() > v.getMaxY() + R * 0.5) return false; }
    return true;
  }   // a close-up held open for a battle still to be decided is not busy
  /** Dice still moving as last painted (only to draw once more when they land). "In the air" for the game is
   *  {@link #diceFlying()}, from the throws' own times: a flag set only where the dice were painted stuck when light
   *  graphics came on in mid-throw or the dice were clicked away, holding every prompt and log line for COMBAT_HOLD_MAX
   *  (Mark's slow games, 1 Jan 2027; fixed in 0.1.425). */
  boolean diceMoving;
  /** The throws' own landing times (core v0.245.0 DiceFlight, as Napoleonics' diceUntil()): a throw noted when it starts
   *  runs out by itself at its landing time, whether or not its dice are painted. diceUntil keeps the same time on the
   *  film clock, which DiceFlight does not read. */
  final ccue.ui.DiceFlight diceFlight = new ccue.ui.DiceFlight(); long diceUntil;
  boolean diceFlying() { return Clock.filming() ? Clock.now() < diceUntil : diceFlight.inAir(); }
  /** A roll's throw starts at t0 (Clock; 0 = already down): noted for DiceFlight with its flight to landing. */
  void noteThrow(int i, long t0) {
    thrownAt.put(i, t0);
    if (t0 <= 0) return;
    Game gm = g(); if (gm == null || i < 0 || i >= gm.rolls.size() || gm.rolls.get(i).faces.isEmpty()) return;
    long land = t0 + Math.round(diceEnd(gm.rolls.get(i), i) * 1000);
    if (land > diceUntil || Clock.now() >= diceUntil) { diceUntil = land; diceFlight.thrown(Math.max(0, land - Clock.now())); }
  }
  /** The dice are down or no longer shown (cleared, clicked away): not in the air from now. */
  void diceDown() { diceFlight.landed(); diceUntil = 0; diceMoving = false; }

  /**
   * A frame of a film (GameFilm, on the film clock: {@link Clock}): what the animation timers do at the table, done now,
   * so the moves, volleys, lost blocks and the battle close-up go on at the film's time. Returns whether anything is still
   * playing (the dice too).
   */
  public boolean filmTick() {
    long now = Clock.now();
    widen(now);
    follow();
    moving.values().removeIf(m -> now - (Long) m[1] > (long) hexMs() * (((List<?>) m[0]).size() - 1));
    if (moving.isEmpty()) followId = null;
    losses.removeIf(o -> now - (Long) o[3] > LOSS_MS + 400);
    anims.removeIf(CombatAnim::done);
    filmCamera(now); balloonTick(now);
    dust.removeIf(d -> now - (long) d[2] > DUST_MS);
    return busy() || diceFlying() || firstStrikeFading(now);
  }
  /** Dust still settling (a film): drawn on into the next step rather than holding the film up (Mark, 25 Nov 2026: "lots
   *  of stoppages"; each cavalry move waited a second for its dust to clear). */
  public boolean dustLeft() { return !dust.isEmpty(); }
  /** A film jumping over a stretch left out (the segue): the last fight's balloon, close-up and effects go at once, so
   *  nothing of the earlier stretch is left on the battlefield. */
  /** A film's segue: the first roll to show again (the dice before the jump stay off the battlefield). */
  int filmDiceFrom;
  public void filmJump() {
    bStart = -1; bClose = -1; bHold = 0; camera.cancel(); anims.clear(); moving.clear(); escapeGhosts.clear(); leaderGhosts.clear(); escLegends.clear(); losses.clear(); dust.clear();
    resultsAt = Math.min(resultsAt, Clock.now()); fallsUntil = 0;
    Game gm = g(); if (gm != null) { thrownGame = gm; rollsGame = gm; rollsSeen = gm.rolls.size(); filmDiceFrom = gm.rolls.size(); for (int i = 0; i < gm.rolls.size(); i++) thrownAt.put(i, 0L); }   // its dice already down
  }

  // ---------------------------------------------------------------- dust (Mark, 22 Nov 2026: "Dusty effects for cavalry
  // moves and any unit melees"): mounted units (cavalry, camels, chariots, elephants) raise it as they go, and every
  // Close Combat where the two units meet. Puffs of the sand colour that grow and fade. Possibly core (the puffs and when).
  /** {x, y, born, size, seed, drift x, drift y} in board units (drift: where it floats to over its life, a unit vector). */
  final List<double[]> dust = new ArrayList<>();
  private final Map<Object, Long> dustLast = new HashMap<>();
  static final int DUST_MS = 1350;   // long enough to float out over the next hexes (Mark, 26 Nov 2026)
  void emitDust() {
    if (inVignette || !ViewOptions.on(Opt.ANIMATION) && !closeUp()) return;
    long now = Clock.now(); Game gm = g(); if (gm == null) return;
    boolean charge = charging(gm);
    for (Integer id : moving.keySet()) {
      Piece p; try { p = gm.piece(id); } catch (RuntimeException e) { continue; }
      if (p.kind == null || p.kind.foot) continue;   // mounted units only
      Point2D at = movingAt(id); if (at == null) continue;
      Long last = dustLast.get(id); if (last != null && now - last < 55) continue;
      dustLast.put(id, now);
      // elephants raise more than horses and chariots; everyone more on a Mounted Charge (Mark, 24 Nov 2026)
      boolean ele = p.kind.elephant(); double more = charge ? 1.6 : 1;
      int puffs = (int) Math.round((ele ? 4 : 2) * more); double size = ele ? 0.27 : 0.18;
      for (int k = 0; k < puffs; k++) { double an = Math.random() * Math.PI * 2; dust.add(new double[] { at.getX() + (Math.random() - 0.5) * R * (ele ? 0.8 : 0.5), at.getY() + R * 0.3 + Math.random() * R * 0.15, now, R * (size + Math.random() * 0.1) * (charge ? 1.15 : 1), Math.random(), Math.cos(an), Math.sin(an) }); }
    }
    for (CombatAnim a : anims) {
      if (a.kind != CombatAnim.Kind.MELEE) continue;
      double t = a.t(); if (t < 0.28 || t > 0.85) continue;
      Long last = dustLast.get(a); if (last != null && now - last < (balloonOn() ? 50 : 70)) continue;
      dustLast.put(a, now);
      double mx = a.from.getX() + (a.to.getX() - a.from.getX()) * 0.62, my = a.from.getY() + (a.to.getY() - a.from.getY()) * 0.62;
      // mounted units raise more; foot less, but plainly (Mark, 22 Nov 2026: "dust is needed for infantry melees too, though
      // maybe not as much")
      boolean mounted, ele; try { Piece p = gm.piece(a.shooterId); mounted = p.kind != null && !p.kind.foot; ele = p.kind != null && p.kind.elephant(); } catch (RuntimeException e) { mounted = ele = false; }
      // more again in a film's balloon, where the fight is shown large (Mark, 25 Nov 2026: "DON'T drop dust from melees -
      // or more of it")
      double inB = balloonOn() ? 1.75 : 1;
      if (a.light) inB *= 0.4;   // a Rampage or a trampling: a little dust, not as much as a melee's (Mark, 28 Nov 2026)
      int puffs = (int) Math.max(1, Math.round((ele ? 6 : mounted ? 4 : 3) * (charge ? 1.5 : 1) * inB)); double size = (ele ? 0.32 : mounted ? 0.26 : 0.22) * (charge ? 1.15 : 1);
      for (int k = 0; k < puffs; k++) { double an = Math.random() * Math.PI * 2; dust.add(new double[] { mx + (Math.random() - 0.5) * R * 0.9, my + (Math.random() - 0.3) * R * 0.5, now, R * (size + Math.random() * 0.14), Math.random(), Math.cos(an), Math.sin(an) }); }
    }
    if (dustLast.size() > 200) dustLast.clear();
  }
  /** A Mounted Charge is in play (its moves and battles raise more dust). */
  static boolean charging(Game gm) {
    if (gm.played() == Card.MOUNTED_CHARGE) return true;
    if (gm.epic != null) for (Epic.Issue is : gm.epic.issues) if (is.card == Card.MOUNTED_CHARGE) return true;
    return false;
  }
  void paintDust(Graphics2D g0) {
    if (dust.isEmpty()) return;
    long now = Clock.now();
    Graphics2D g = (Graphics2D) g0.create();
    // 15% fainter than it was, feathered softly to its edge, and floating out over the hexes around as it fades (Mark,
    // 26 Nov 2026: "15% less opacity for dust and feather it towards the perimeter and fade / float it out across the
    // adjacent area")
    for (double[] d : dust) {
      double t = (now - (long) d[2]) / (double) DUST_MS; if (t < 0 || t > 1) continue;
      double r = d[3] * (1 + 2.0 * t); int a = (int) (128 * (1 - t) * (1 - t * 0.3) * (t < 0.12 ? t / 0.12 : 1));
      if (a <= 0) continue;
      double drift = R * 1.1 * (1 - (1 - t) * (1 - t)), dx = d.length > 6 ? d[5] * drift : 0, dy = d.length > 6 ? d[6] * drift * 0.7 : 0;
      double cx = d[0] + dx, cy = d[1] + dy - r * 0.4 * t;
      float[] fr = { 0f, 0.35f, 0.7f, 1f };
      Color[] cs = { new Color(196, 172, 128, a), new Color(196, 172, 128, a * 3 / 4), new Color(196, 172, 128, a / 4), new Color(196, 172, 128, 0) };
      Graphics2D gp = (Graphics2D) g.create(); gp.translate(cx, cy); gp.scale(1, 0.75);   // an elliptical puff, feathered all round
      gp.setPaint(new RadialGradientPaint(new Point2D.Double(0, 0), (float) r, fr, cs));
      gp.fill(new java.awt.geom.Ellipse2D.Double(-r, -r, r * 2, r * 2)); gp.dispose();
    }
    g.dispose();
  }
  /** Core's close-up camera on the film clock (core v0.32.1: CloseUpCamera.clock, which GameFilm sets): its own timer is
   *  stopped and each film frame moves it on. */
  private void filmCamera(long now) {
    if (!camera.active()) return;
    camera.timer().stop(); camera.tick();
  }

  void animateNewRolls() {
    Game gm = g(); if (gm == null) return;
    int n = gm.rolls.size();
    rollShownAt.clear(); rollsFrom = n; stepRolled = false; Sounds.strikeAt.clear();
    // dice already seen are not thrown again (core DiceSeen, v0.142.0): a game rebuilt with the same first action and the
    // same rolls (the table's copy, a resync) is the same table, and the tray goes on as it was
    String first = gm.firstAction();
    boolean sameGame = gm == rollsGame || ccue.ui.DiceSeen.sameTable(rollsFirst, first, rollsSeen, n);
    if (sameGame && gm != rollsGame) { if (thrownGame == rollsGame) thrownGame = gm; rollsGame = gm; }
    rollsFirst = first;
    if (gm != rollsGame || gm.historySize() < combatHoldStep) combatHold = null;   // taken back, or another game
    int seenNow = ccue.ui.DiceSeen.decide(sameGame, rollsSeen, n, false);
    if (seenNow == ccue.ui.DiceSeen.RESET || !(ViewOptions.on(Opt.ANIMATION) || ViewOptions.on(Opt.BATTLE_CLOSEUP) || balloonsHere())) { rollsGame = gm; rollsSeen = n; return; }
    // the step's key area: every unit that fires or is struck in it, a Rampage's and a trampling's too (Mark, 30 Nov 2026:
    // "put the key area well into the displayed board ... and DON'T put dice over that area")
    keys.clear();
    for (int i = rollsSeen; i < n; i++) { CombatAnim ka = CombatAnim.of(gm, gm.rolls.get(i), this::centre, p -> p.hex != null ? p.hex : lastPos.containsKey(p.id) ? lastPos.get(p.id) : lastSeen.get(p.id)); if (ka != null) { keys.add(ka.from); keys.add(ka.to); } }
    long now = Clock.now(), delay = firstStrikePlayed(gm) ? FS_CARD_MS + fsAfterBalloon() : 0, delay0 = -1; boolean cuAsked = false;   // the First Strike card is seen before its dice
    Map<Integer, Long> struck = new HashMap<>();
    // a Rampage or a blocked elephant retreat after the attack: a phase of its own, played after the attack's (below)
    int ramp = -1; for (int i = rollsSeen; i < n; i++) if (rampageRoll(gm.rolls.get(i))) { ramp = i; break; }
    int mainEnd = ramp >= 0 ? ramp : n;
    // a battle back is the other side's reply: it starts once the attack's dice have gone and its hits come off (Mark, 29
    // Nov 2026: "let the last set of dice clear before starting the opponents reply")
    int reply = -1; for (int i = rollsSeen + 1; i < mainEnd; i++) if (battleBackRoll(gm.rolls.get(i))) { reply = i; break; }
    if (reply >= 0) mainEnd = reply;
    if (rollsSeen < n && rollsSeen > 0 && battleBackRoll(gm.rolls.get(rollsSeen))) delay += REPLY_GAP;   // its own step: the attack's dice have just gone
    // a close-up held from the step before (a trampling decided after the dice): it moves to take in the whole key area
    if (film && !filmPanel && !keys.isEmpty() && camera.active() && camera.mode == ccue.ui.CloseUpCamera.Mode.ZOOM && !framed(liveView())) { Point2D fa = fightA, fb = fightB; closeUpStart(keys.get(0), keys.get(1)); fightA = fa; fightB = fb; }
    for (int i = rollsSeen; i < mainEnd; i++) {
      CombatAnim a = CombatAnim.of(gm, gm.rolls.get(i), this::centre, p -> p.hex != null ? p.hex : lastPos.containsKey(p.id) ? lastPos.get(p.id) : lastSeen.get(p.id));
      if (a == null) continue;
      fightA = a.from; fightB = a.to;
      if (!cuAsked) {   // the battle close-up (as CCN UE 0.1.154): the board zooms in on the two units, then the fire begins
        cuAsked = true; boolean was = !closeUp(); if (!(film && filmPanel)) closeUpStart(a.from, a.to);   // a film's combat panel: no close-up
        Game.Roll rl = gm.rolls.get(i); if (duelSide != null && rl.side == duelSide && !rl.faces.isEmpty()) duelDice = rl.faces.size();   // the roll itself
        if (was && camera.zoomingIn()) delay += CU_IN;   // a balloon does not hold the volley back: it flies with the dice (Mark, 24 Nov 2026)
        holdCombat(gm, gm.rolls.get(i), now);
      }
      if (delay0 < 0) delay0 = delay;
      if (delay == 0) anims.add(a);
      else { pendingAnims++; Clock.later((int) delay, () -> { pendingAnims--; anims.add(a.again()); animTimer.start(); }); }
      struck.put(i, now + delay + CombatAnim.DUR * 9 / 10);
      delay += 900;
    }
    // the dice of the step's rolls fly with the first volley (after the close-up has zoomed in) and land one roll after
    // another, as paintBoardDice throws them; each roll is shown in full once its dice have settled and been read and its
    // volley has struck: only then do its hits come off (core standard "The board never runs ahead of the game")
    boolean diceAnim = ViewOptions.on(Opt.ANIMATION) && ViewOptions.on(Opt.DICE_ON_BOARD) && (!film || Clock.filming());
    if (film && Boolean.getBoolean("film.debug")) System.out.println("ROLLS step=" + gm.historySize() + " now=" + (now % 1000000) + " bStart=" + (bStart % 1000000) + " bClose=" + bClose + " first=" + (delay0 >= 0 ? delay0 : delay) + " A=" + fightA + " B=" + fightB);
    long t = now + Math.max(0, delay0 >= 0 ? delay0 : delay), last = 0;   // (no volley: still after the First Strike card)
    if (diceAnim && gm != thrownGame) { thrownGame = gm; landedAt.clear(); thrownAt.clear(); for (int i = 0; i < rollsSeen; i++) thrownAt.put(i, 0L); }
    escapes.clear(); escapeFrom.clear(); escLegends.removeIf(x -> (Long) x[2] < now);
    Map<Integer, Object[]> escCur = new HashMap<>();   // leader id -> {hex he is at, when he can leave it}
    for (int i = rollsSeen; i < mainEnd; i++) {
      long shown = struck.getOrDefault(i, now);
      Game.Roll ri = gm.rolls.get(i); Piece esc = escaper(gm, ri);
      if (diceAnim) {
        Long t0 = thrownAt.get(i);
        if (t0 == null && esc != null && lastPos.get(esc.id) != null && ViewOptions.on(Opt.MOVE_ANIM)) {
          // an escape: the leader goes into the enemy unit's hex first, and the dice are thrown as he gets there
          final long tNow = t; Object[] cur = escCur.computeIfAbsent(esc.id, k -> { escapeFrom.put(k, tNow); return new Object[] { lastPos.get(k), tNow }; });
          long arrive = (Long) cur[1] + (long) hexMs() * (hexPath(gm, (Hex) cur[0], ri.at, esc).size() - 1);
          // a rare event: he stands in the enemy unit's hex a moment, under a legend saying what the dice are for, before
          // they are thrown (Mark, 25 Nov 2026: "might need a pause and legend here as it is a rare event")
          t0 = Math.max(t, arrive + ESC_PAUSE); noteThrow(i, t0);
          Piece foe = gm.unitAt(ri.at);
          escLegends.add(new Object[] { ri.at, arrive, t0 + Math.round((diceEnd(ri, i) + 0.15) * 1000) + READ_MS, esc, foe, ri.faces.size() });
        }
        if (t0 == null) { t0 = t; noteThrow(i, t0); }
        double end = diceEnd(ri, i);
        if (t0 > 0) { shown = Math.max(shown, t0 + Math.round((end + 0.15) * 1000) + READ_MS); t = Math.max(t, t0 + Math.round((end + 0.4) * 1000)); }
        Object[] cur = esc == null ? null : escCur.get(esc.id);
        if (cur != null && t0 > 0) {
          escapes.computeIfAbsent(esc.id, k -> new ArrayList<>()).add(new Object[] { ri.at, t0, shown });
          cur[0] = ri.at; cur[1] = shown;   // he goes on once the dice have been read
        }
      }
      // after a First Strike the attacker's own attack: the marks go back to it as its dice are thrown (the striker was
      // marked as the attacker for its strike; Mark, 28 Nov 2026)
      if (i > rollsSeen && "roll.firstStrike".equals(gm.rolls.get(i - 1).title.key) && !"roll.firstStrike".equals(ri.title.key)) {
        Long ti = thrownAt.get(i); long at = ti != null && ti > 0 ? ti : struck.getOrDefault(i, now) - CombatAnim.DUR * 9 / 10;
        final Game.Roll rr = ri; Clock.later((int) Math.max(0, at - now), () -> { holdCombat(gm, rr, Clock.now()); repaint(); });
      }
      rollShownAt.put(i, shown); last = Math.max(last, shown);
      if (film && Boolean.getBoolean("film.debug")) System.out.println("ROLL " + i + " thrown=" + (thrownAt.get(i) == null ? "-" : thrownAt.get(i) - now) + " shown=" + (shown - now) + " " + ri.title.key + " fsDelay=" + delay0);
    }
    if (reply >= 0) last = Math.max(last, replyPhase(gm, reply, ramp >= 0 ? ramp : n, Math.max(now, last) + LOSS_MS + REPLY_GAP, diceAnim));
    if (ramp >= 0) {
      long rs = ramp > rollsSeen ? Math.max(now, last) + RAMP_AFTER : now + Math.max(0, delay0 >= 0 ? delay0 : delay);
      Runnable lead = rampLead; rampLead = null;
      if (lead != null && ramp > rollsSeen) { Clock.later((int) Math.max(0, rs - now), lead); rs += rampLeadMs; }   // a film's Rampage call, then the Rampage
      last = Math.max(last, rampagePhase(gm, ramp, n, rs, diceAnim));
    }
    if (film && filmPanel) for (int i = rollsSeen; i < n; i++) {   // when each roll's panel shows its dice, and until when
      Long t0 = thrownAt.get(i); long th = t0 != null && t0 > 0 ? t0 : now;
      panelTimes.put(i, new long[] { th, Math.max(th + 1500, rollShownAt.getOrDefault(i, th + 1500)) });
    }
    rollsFrom = rollsSeen; stepRolled = n > rollsSeen;
    rollsSeen = n;
    if (last > 0) resultsAt = last;   // the step's battle results: the last roll has been shown
    Sounds.resultsAt = resultsAt;     // the collapse sound waits for them too
    camera.holdUntil(Math.max(now + delay + CombatAnim.DUR, resultsAt) + CU_HOLD + LOSS_MS / 2);
    if (balloonOn()) bHold = Math.max(bHold, Math.max(now + delay + CombatAnim.DUR, resultsAt) + LOSS_MS / 2 + 500);
    if (!anims.isEmpty()) animTimer.start();
    if (battleOpen()) camera.holdUntil(Clock.now() + (Clock.filming() ? 1500 : 8000));
  }
  // ---------------------------------------------------------------- the contained combat panel (a film style)
  /** A film's fights told whole in a panel beside them (core ccue.film.CombatPanel, FilmStyle.Combat.PANEL; Mark, 3 Dec
   *  2026: "a style option for the popups that the video uses where the combat is fully contained"), in place of the
   *  balloons and the zoom: the battlefield stays as it is, its own dice and combat window stand aside. As CCN 0.1.317. */
  public static boolean filmPanel;
  /** Who rolls (a film's players by side), for the panel's heading; null: the side's name. */
  public static java.util.function.Function<Side, String> filmRoller;
  /** Each roll of the film: {when its dice are thrown, when it has been shown}. */
  final Map<Integer, long[]> panelTimes = new HashMap<>();
  /** The panel up now: its roll, the two pieces and their hexes, when it opened, when it closes, where it stands. */
  static final class CPanel { int roll, attacker, target; Hex ha, hb; long open, close; String kind; Point2D place; }
  CPanel cpanel;
  /** How long a panel stays once its roll has been shown: time to read it. */
  static final long PANEL_READ_MS = 1600;
  /** A roll's panel heading, or null for a roll told without a panel (a leader's check, an evade, a Rampage...). */
  static String panelKind(Game.Roll r) {
    if (r.title == null || r.title.args.length < 2 || !(r.title.args[0] instanceof ccue.engine.Msg.P) || r.targetId <= 0) return null;
    switch (r.title.key) {
      case "roll.close": return "close";
      case "roll.ranged": case "roll.rolling": case "roll.parthian": return "ranged";
      case "roll.battleBack": return "back";
      case "roll.firstStrike": return "first";
      case "roll.bonus": return "bonus";
      default: return null;
    }
  }
  /** The panel for now (null: none): the latest roll whose dice are thrown and still to be read; a battle back or the
   *  next roll between the same two units keeps the panel open and in its place. */
  CPanel panelNow(Game gm) {
    if (!film || !filmPanel || gm == null) return null;
    long now = Clock.now(); int cur = -1; long best = Long.MIN_VALUE;
    for (Map.Entry<Integer, long[]> e : panelTimes.entrySet()) {
      int i = e.getKey(); long[] t = e.getValue();
      if (i >= gm.rolls.size() || panelKind(gm.rolls.get(i)) == null) continue;
      if (t[0] - (long) ccue.film.CombatPanel.OPEN_MS <= now && now < t[1] + PANEL_READ_MS && t[0] > best) { best = t[0]; cur = i; }
    }
    if (cur >= 0 && (cpanel == null || cpanel.roll != cur)) {
      Game.Roll r = gm.rolls.get(cur); Piece at = gm.piece(((ccue.engine.Msg.P) r.title.args[0]).id), tg = gm.piece(r.targetId);
      if (at != null && tg != null) {
        CPanel c = new CPanel(); c.roll = cur; c.attacker = at.id; c.target = tg.id; c.kind = panelKind(r);
        c.ha = at.hex != null ? at.hex : lastSeen.get(at.id); c.hb = r.at != null ? r.at : tg.hex != null ? tg.hex : lastSeen.get(tg.id);
        boolean same = cpanel != null && now < cpanel.close && (cpanel.attacker == c.target && cpanel.target == c.attacker || cpanel.attacker == c.attacker && cpanel.target == c.target);
        c.open = same ? cpanel.open : Math.min(now, panelTimes.get(cur)[0] - (long) ccue.film.CombatPanel.OPEN_MS);
        if (same) c.place = cpanel.place;
        c.close = panelTimes.get(cur)[1] + PANEL_READ_MS;
        if (c.ha != null && c.hb != null) cpanel = c;
      }
    }
    return cpanel != null && now < cpanel.close + (long) ccue.film.CombatPanel.CLOSE_MS ? cpanel : null;
  }
  /** The latest roll was told in a panel (its dice are not thrown on the battlefield after it). */
  boolean gm0PanelRoll() { Game gm = g(); if (gm == null || gm.rolls.isEmpty()) return false; int i = gm.rolls.size() - 1; return panelTimes.containsKey(i) && panelKind(gm.rolls.get(i)) != null; }
  /** The panel is up (its dice tell the roll). */
  boolean panelUp() { return film && filmPanel && cpanel != null && Clock.now() < cpanel.close + (long) ccue.film.CombatPanel.CLOSE_MS; }
  /** Drawing the panel's units: blocks, whatever the film shows. */
  boolean panelPaint;
  static final long PANEL_DIE_GAP = 110, PANEL_TUMBLE = 650;
  /** Draws the panel over the film's frame, in the battlefield's own screen coordinates ({@code u}: the film's scale).
   *  Placed beside the fight, clear of its units; its units are the game's blocks, as they stand on the battlefield. */
  public void paintCombatPanel(Graphics2D g, double u) {
    Game gm = g(); CPanel c = panelNow(gm); if (c == null || c.roll >= gm.rolls.size()) return;
    Game.Roll r = gm.rolls.get(c.roll); long now = Clock.now();
    double open = ccue.film.CombatPanel.openness(now, c.open, c.close);
    if (open <= 0) return;
    Piece at = gm.piece(c.attacker), tg = gm.piece(c.target);
    if (at == null || tg == null) return;
    long t0 = panelTimes.get(c.roll)[0];
    ccue.film.CombatPanel.Content ct = new ccue.film.CombatPanel.Content();
    ct.title = I18n.t("ui.film.panel." + c.kind);
    String who = filmRoller != null ? filmRoller.apply(r.side) : null;
    ct.roller = I18n.t("ui.film.panel.rolls", who == null || who.isEmpty() ? I18n.side(gm, r.side) : who);
    Piece da = drawn(at), db = drawn(tg);
    ct.nameA = shortName(I18n.piece(gm, at)) + (at.isLeader() ? "" : " [" + Math.max(0, da.blocks) + "]");
    ct.nameB = shortName(I18n.piece(gm, tg)) + (tg.isLeader() ? "" : " [" + Math.max(0, db.blocks) + "]");
    ct.colA = forDark(sideColor(at.side)); ct.colB = forDark(sideColor(tg.side)); ct.back = "back".equals(c.kind);
    List<Face> faces = r.faces == null ? new ArrayList<>() : r.faces;
    long settled = t0 + faces.size() * PANEL_DIE_GAP + PANEL_TUMBLE;
    if (now >= settled && r.result != null) { String res; try { res = I18n.r(gm, r.result); } catch (RuntimeException e) { res = ""; } if (!res.isEmpty()) ct.lines.add(res); }
    boolean gone = (tg.gone || tg.hex == null) && !tg.isLeader();
    long shown = panelTimes.get(c.roll)[1];
    if (gone && now >= shown) { ct.stamp = I18n.t("ui.film.panel.eliminated"); ct.stampColour = ccue.film.CombatPanel.RED; }
    Point2D pa = toScreen(centre(c.ha).getX(), centre(c.ha).getY()), pb = toScreen(centre(c.hb).getX(), centre(c.hb).getY());
    Point2D mid = new Point2D.Double((pa.getX() + pb.getX()) / 2, (pa.getY() + pb.getY()) / 2);
    ccue.film.CombatPanel.Layout l0 = ccue.film.CombatPanel.layout(0, 0, u, faces.size(), Math.max(1, ct.lines.size()));
    List<Rectangle2D> keep = new ArrayList<>();
    double hr = R * scaleAt(centre(c.ha)) * 1.1;
    keep.add(new Rectangle2D.Double(pa.getX() - hr, pa.getY() - hr, 2 * hr, 2 * hr));
    keep.add(new Rectangle2D.Double(pb.getX() - hr, pb.getY() - hr, 2 * hr, 2 * hr));
    keep.add(new Rectangle2D.Double(0, 0, getWidth(), 64 * u));   // the film's headline across the battlefield's top
    if (c.place == null) c.place = ccue.film.CombatPanel.place(l0.box.getWidth(), l0.box.getHeight(), new Rectangle2D.Double(0, 0, getWidth(), getHeight()), keep, mid);
    ccue.film.CombatPanel.Layout l = ccue.film.CombatPanel.layout(c.place.getX(), c.place.getY(), u, faces.size(), Math.max(1, ct.lines.size()));
    Graphics2D q = ccue.film.CombatPanel.open(g, l, open);
    try {
      ccue.film.CombatPanel.frame(q, l, ct);
      // the two hexes side by side as they face each other on the battlefield (a ranged target a little further off)
      Point2D ca0 = centre(c.ha), cb0 = centre(c.hb);
      double ddx = cb0.getX() - ca0.getX(), ddy = cb0.getY() - ca0.getY(), dl = Math.max(1e-6, Math.hypot(ddx, ddy));
      if (dl < 1) { ddx = 1; ddy = 0; dl = 1; }
      double span = 2 * R * Math.cos(Math.PI / 6) * (gm.board.distance(c.ha, c.hb) <= 1 ? 1.0 : 1.4);
      Point2D ca = new Point2D.Double(-ddx / dl * span / 2, -ddy / dl * span / 2), cb = new Point2D.Double(ddx / dl * span / 2, ddy / dl * span / 2);
      java.awt.geom.AffineTransform tv = ccue.film.CombatPanel.bodyView(l, ca, cb, R * 0.95, 4.0);
      Graphics2D b = (Graphics2D) q.create();
      b.clip(l.body); b.transform(tv);
      double ux = tv.getScaleX();
      ccue.film.CombatPanel.hex(b, hexPath(ca, R * 0.94), ccue.film.CombatPanel.GOLD, u / ux);
      ccue.film.CombatPanel.hex(b, hexPath(cb, R * 0.94), ccue.film.CombatPanel.RED, u / ux);
      panelPaint = true;
      try {
        if (!at.gone && at.hex != null) { if (at.isLeader()) paintLeader(b, at, ca, false, null); else paintUnit(b, da, ca, null); }
        if (!gone || now < shown) { if (tg.isLeader()) { if (!tg.gone) paintLeader(b, tg, cb, false, null); } else paintUnit(b, db.blocks > 0 ? db : tg, cb, null); }
      } catch (RuntimeException e) { /* a piece the panel cannot draw: its hex stays empty */ }
      finally { panelPaint = false; }
      double dx = cb.getX() - ca.getX(), dy = cb.getY() - ca.getY(), len = Math.hypot(dx, dy);
      if (len > 1) {
        boolean back = ct.back; Point2D from = back ? cb : ca, to = back ? ca : cb; double ux2 = (to.getX() - from.getX()) / len, uy2 = (to.getY() - from.getY()) / len;
        double s0 = len / 2 - R * 0.42, s1 = len / 2 + R * 0.42;
        double grow = Math.min(1, (now - t0) / 380.0);
        if (grow > 0) ccue.film.CombatPanel.arrow(b, new Point2D.Double(from.getX() + ux2 * s0, from.getY() + uy2 * s0), new Point2D.Double(from.getX() + ux2 * s1, from.getY() + uy2 * s1), R * 0.2, back ? ccue.film.CombatPanel.RED : ccue.film.CombatPanel.GOLD, grow);
      }
      b.dispose();
      // the dice, thrown in turn, tumbling, then the real faces
      Face[] all = Face.values();
      for (int i = 0; i < faces.size() && i < l.diceAt.size(); i++) {
        Point2D d = l.diceAt.get(i); double t = (now - (t0 + i * PANEL_DIE_GAP)) / (double) PANEL_TUMBLE;
        if (t <= 0) continue;
        Face shownF = t < 0.8 ? all[(int) (t * 14 + i * 3) % all.length] : faces.get(i);
        BufferedImage im = face(shownF); if (im == null) continue;
        double e = Math.min(1, t), sz = l.die * (1.15 - 0.15 * e), ang = t >= 1 ? 0 : (1 - e) * Math.PI * 2 * (i % 2 == 0 ? 1 : -1);
        Graphics2D dg = (Graphics2D) q.create();
        dg.rotate(ang, d.getX() + l.die / 2, d.getY() + l.die / 2);
        dg.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        dg.drawImage(im, (int) Math.round(d.getX() - (sz - l.die) / 2), (int) Math.round(d.getY() - (sz - l.die) / 2), (int) Math.round(sz), (int) Math.round(sz), null);
        dg.dispose();
      }
      ccue.film.CombatPanel.lines(q, l, ct);
      if (ct.stamp != null) { Point2D sb = tv.transform(cb, null); ccue.film.CombatPanel.stamp(q, ct.stamp, ct.stampColour, sb.getX(), sb.getY(), u, (now - shown) / 1000.0); }
    } finally { q.dispose(); }
  }
  /** A side's colour lightened to read on the panel's dark ground. */
  static Color forDark(Color c) {
    float[] hsb = Color.RGBtoHSB(c.getRed(), c.getGreen(), c.getBlue(), null);
    return Color.getHSBColor(hsb[0], Math.min(hsb[1], 0.75f), Math.max(hsb[2], 0.85f));
  }
  /** After an attack's dice are shown (settled and read), how long they stay on their own before a Rampage begins: with
   *  the read, a second at least from their settling (Mark, 3 Dec 2026: "neither should happen until the dice roll has
   *  been displayed and settled on the screen for 1 second at least"). */
  static final long RAMP_AFTER = 1000;
  /** A film's call for the Rampage this step (shown as the Rampage begins, which then waits rampLeadMs for it), or null. */
  static Runnable rampLead; static long rampLeadMs;
  /** A Rampage roll, or one for a unit or leader trampled by an elephant whose retreat is blocked. */
  static boolean rampageRoll(Game.Roll r) { return r.title != null && ("roll.rampage".equals(r.title.key) || "roll.trampled".equals(r.title.key)) && r.title.args.length > 1 && r.title.args[1] instanceof ccue.engine.Msg.P; }
  /** The dice before a Rampage leave the board when its own phase begins: from this roll on, from this time (this game). */
  int rampDiceFrom = -1; long rampDiceAt; Game rampGame;
  /**
   * An elephant's Rampage and a blocked retreat, a phase of their own after the attack (Mark, 28 Nov 2026): the attack's
   * dice, balloon and marks are cleared; a new balloon opens on the elephant and the hexes round it (the blocked retreat's
   * too, so one balloon shows both); the elephant is marked as the attacker and each unit or leader it rolls against is
   * marked as the target in turn, the elephant charging at it with a little dust, then the dice, then its lost blocks;
   * the mark goes back once its roll has been shown. Rolls from..n-1, the phase starting at t0. Returns when the last
   * roll has been shown.
   */
  long rampagePhase(Game gm, int from, int n, long t0, boolean diceAnim) {
    long now = Clock.now();
    java.util.function.Function<Piece, Hex> where = p -> p.hex != null ? p.hex : lastPos.containsKey(p.id) ? lastPos.get(p.id) : lastSeen.get(p.id);
    Piece el; try { el = gm.piece(((ccue.engine.Msg.P) gm.rolls.get(from).title.args[1]).id); } catch (RuntimeException e) { return now; }
    Hex eh = where.apply(el); if (eh == null) return now;
    boolean ball = balloonsHere(), same = ball && balloonOn() && bClose < 0 && bA.distance(centre(eh)) < 1 && bB.distance(bA) < 1;   // the Rampage's balloon is up already (the next target, a step later)
    boolean reopen = ball && !same && (balloonOn() || from > rollsSeen);
    long t1 = t0 + (reopen ? B_OUT + 150 : 0), t = t1 + (ball && !same ? B_IN + 300 : 0), last = t;
    String name = shortName(I18n.piece(gm, el)), title = I18n.t("roll.trampled".equals(gm.rolls.get(from).title.key) ? "ui.balloon.trampling" : "ui.balloon.rampage", name);
    List<Point2D> ring = new ArrayList<>(); ring.add(centre(eh)); for (Hex h : gm.board.neighbours(eh)) if (gm.board.onBoard(h)) ring.add(centre(h));
    final Game g0 = gm; final int f0 = from;
    Clock.later((int) (t0 - now), () -> { if (!same && balloonOn() && bClose < 0) bClose = Clock.now(); combatHold = null; rampGame = g0; rampDiceFrom = f0; rampDiceAt = Clock.now(); repaint(); });
    long[] ends = new long[1];
    if (ball) Clock.later((int) (t1 - now), () -> { if (!same) balloonRing(ring.toArray(new Point2D[0]), title, el.side); bHold = Math.max(bHold, ends[0] + LOSS_MS / 2 + 500); repaint(); });
    Object[] blockedLegend = null;
    for (int i = from; i < n; i++) {
      Game.Roll r = gm.rolls.get(i);
      CombatAnim a = CombatAnim.of(gm, r, this::centre, where);
      Piece tg; try { tg = gm.piece(r.targetId); } catch (RuntimeException e) { tg = null; }
      Hex th = tg == null ? null : where.apply(tg);
      if (blockedLegend == null && "roll.trampled".equals(r.title.key)) {
        // the blocked retreat (Mark, 29 Nov 2026: "announce a blocked elephant retreat whilst animating it and then apply
        // the hits"): the Rampage's dice go, a legend over the elephant says it cannot retreat and what that costs, and a
        // moment later it charges into each unit in its path, whose blocks come off once it has struck
        int each = 1; for (int j = i; j < n; j++) { ccue.engine.Msg rs = gm.rolls.get(j).result; if (rs != null && rs.args.length > 0 && rs.args[0] instanceof Integer) each = Math.max(each, (Integer) rs.args[0]); }
        String body; try { body = I18n.t("log.elephantBlocked", I18n.piece(gm, el).replaceAll("\\s+unit$", ""), each); } catch (RuntimeException e) { body = ""; }
        blockedLegend = new Object[] { eh, t, t, el, null, 0, new String[] { I18n.t("ui.balloon.blockedHead", I18n.piece(gm, el).replaceAll("\\s+unit$", "")), body } };
        escLegends.add(blockedLegend);
        final long tb = t; final String bt = I18n.t("ui.balloon.trampling", name); final int fi = i;
        Clock.later((int) Math.max(0, tb - now), () -> { rampGame = g0; rampDiceFrom = fi; rampDiceAt = Clock.now(); combatHold = null; if (ball && balloonOn()) bNameA = bt; repaint(); });
        t += BLOCKED_READ;
      }
      final long tj = t; final Object[] mark = th == null ? null : new Object[] { el.id, eh, tg.id, th }; final int ri = i;
      if (a != null) Sounds.strikeAt.put(i, tj);
      // each roll's dice go as the elephant charges at the next one (Mark, 29 Nov 2026: "2nd one should be cleared before
      // the 3rd rampage in any case!!!")
      Clock.later((int) (tj - now), () -> { rampGame = g0; rampDiceFrom = ri; rampDiceAt = Clock.now(); if (mark != null) { combatHold = mark; combatHoldStep = g0.historySize(); combatHoldSince = Clock.now(); if (!film && !holdTimer.isRunning()) holdTimer.start(); } repaint(); });
      if (a != null) { pendingAnims++; Clock.later((int) (tj - now), () -> { pendingAnims--; anims.add(a.again()); animTimer.start(); }); }
      long thr = tj + (a != null ? CombatAnim.DUR * 6 / 10 : 0), shown = tj + CombatAnim.DUR;
      if (diceAnim) { noteThrow(i, thr); if (!r.faces.isEmpty()) shown = Math.max(shown, thr + Math.round((diceEnd(r, i) + 0.15) * 1000) + READ_MS); else shown = Math.max(shown, thr + READ_MS * 3); }
      rollShownAt.put(i, shown); last = Math.max(last, shown);
      t = shown + LOSS_MS + 400;   // its blocks fall before the next one is charged
    }
    ends[0] = last;
    if (blockedLegend != null) blockedLegend[2] = last + LOSS_MS;   // up until the trampled blocks have fallen
    final long done = t;
    Clock.later((int) (done - now), () -> { if (combatHold != null && combatHoldStep == g0.historySize()) combatHold = null; repaint(); });
    return last;
  }
  static boolean battleBackRoll(Game.Roll r) { return r.title != null && "roll.battleBack".equals(r.title.key); }
  /** The clear board between an attack's dice going and the reply's volley. */
  static final long REPLY_GAP = 700;
  /**
   * The battle back and what follows it in the same step (rolls from..n-1), a phase of its own: at t0 - REPLY_GAP the
   * attack's dice go (its hits have come off), then the defender strikes back, its dice are thrown and read, and so on
   * roll by roll. Returns when the last roll has been shown.
   */
  long replyPhase(Game gm, int from, int n, long t0, boolean diceAnim) {
    long now = Clock.now(), t = t0, last = t0;
    java.util.function.Function<Piece, Hex> where = p -> p.hex != null ? p.hex : lastPos.containsKey(p.id) ? lastPos.get(p.id) : lastSeen.get(p.id);
    final Game g0 = gm; final int f0 = from;
    Clock.later((int) Math.max(0, t0 - REPLY_GAP - now), () -> { rampGame = g0; rampDiceFrom = f0; rampDiceAt = Clock.now(); combatHold = null; repaint(); });
    for (int i = from; i < n; i++) {
      Game.Roll r = gm.rolls.get(i);
      CombatAnim a = CombatAnim.of(gm, r, this::centre, where);
      final long tj = t; final Game.Roll rr = r;
      Clock.later((int) Math.max(0, tj - now), () -> { if (rr.targetId > 0) holdCombat(g0, rr, Clock.now()); repaint(); });
      if (a != null) { Sounds.strikeAt.put(i, tj); pendingAnims++; Clock.later((int) Math.max(0, tj - now), () -> { pendingAnims--; anims.add(a.again()); animTimer.start(); }); }
      long thr = tj + (a != null ? CombatAnim.DUR * 6 / 10 : 0), shown = tj + (a != null ? CombatAnim.DUR : 0);
      if (diceAnim) { noteThrow(i, thr); shown = Math.max(shown, r.faces.isEmpty() ? thr + READ_MS : thr + Math.round((diceEnd(r, i) + 0.15) * 1000) + READ_MS); }
      rollShownAt.put(i, shown); last = Math.max(last, shown);
      t = shown + 400;
    }
    return last;
  }
  /** How long the blocked-retreat legend is read before the elephant tramples the units in its path. */
  static final long BLOCKED_READ = 1800;
  /** A balloon round one hex and its neighbours (an elephant's Rampage): the points to show, the first its centre. */
  void balloonRing(Point2D[] pts, String name, Side side) {
    long now = Clock.now();
    duelAtt = duelDef = duelCap = null; duelDice = -1; duelSide = null; duelKeepOff.clear();
    Point2D c = pts[0];
    bA = c; bB = c; bStart = now; bClose = -1; bHold = now + B_IN + 900; bRanged = false;
    if (!film) { balloonTimer.start(); Magnifier.hide(); }
    bNameA = name; bNameB = null; bSideA = side; bSideB = null;
    double vw = getWidth(), vh = getHeight() - shelfH(), wb = R * 6.0, hb = R * 5.6;
    bFocA = new Point2D.Double(c.getX(), c.getY() - R * 0.1);
    bMagA = Math.min(B_MAG, Math.min(vw * 0.62 / (wb * scale), vh * 0.66 / (hb * scale)));
    bPanA = balloonPlace(wb * scale * bMagA, hb * scale * bMagA, pts, null, null);
    bPanB = null;
  }
  /** A leader's escape through an enemy unit's hex (Mark, 25 Nov 2026: "Escape dice, like LCC should be shown near the
   *  leader who is escaping, the leader should be shown in the same hex as the unit ... through which he is escaping"):
   *  leader id -> each hex he escapes through, {hex, when its dice are thrown, when they have been read}; and when he
   *  sets off. Filled with the step's rolls, played by animateMoves. */
  final Map<Integer, List<Object[]>> escapes = new HashMap<>();
  final Map<Integer, Long> escapeFrom = new HashMap<>();
  /** How long a leader stands in the enemy unit's hex, under the escape legend, before its dice are thrown. */
  static final long ESC_PAUSE = 2000;
  /** The escape legends: {hex, from, until, the leader, the enemy unit (or null), how many dice}. */
  final List<Object[]> escLegends = new ArrayList<>();
  /** The legend over an escape, above the enemy unit's hex while the leader stands there and the dice are read. Never
   *  inside a combat balloon, and while a balloon is up it is drawn over the balloons, which are placed clear of it
   *  (Mark, 26 Nov 2026: "Don't include captions in the balloons - however, make sure the caption on the map isn't
   *  overlaid and can still be read!"). */
  void paintEscLegends(Graphics2D g0) {
    if (inBalloon || balloonOn() && !vignette() && !legendsOverBalloons) return;
    long now = Clock.now();
    for (Object[] x : new ArrayList<>(escLegends)) {
      if (now < (Long) x[1] || now > (Long) x[2]) continue;
      Piece l = (Piece) x[3];
      Graphics2D g = (Graphics2D) g0.create();
      try {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        EscLegend t = escLegend(x, g);
        Font fb = t.fb, fr = t.fr; FontMetrics mb = g.getFontMetrics(fb), mr = g.getFontMetrics(fr);
        String head = t.head, body = t.body; int tw = t.tw, nb = t.nb;
        double x0 = t.box.getX(), y0 = t.box.getY(), w = t.box.getWidth(), h = t.box.getHeight();
        g.setColor(new Color(0, 0, 0, 80)); g.fill(new RoundRectangle2D.Double(x0 + 3, y0 + 4, w, h, 12, 12));
        g.setColor(new Color(250, 240, 210, 240)); g.fill(new RoundRectangle2D.Double(x0, y0, w, h, 12, 12));
        g.setColor(sideColor(l.side)); g.setStroke(new BasicStroke(2.5f)); g.draw(new RoundRectangle2D.Double(x0, y0, w, h, 12, 12));
        g.setColor(new Color(0x2a1d0a)); g.setFont(fb); TextFit.draw(g, head, x0 + 11, y0 + 6 + mb.getAscent(), tw, 0);
        g.setFont(fr); TextFit.draw(g, body, x0 + 11, y0 + 6 + nb * mb.getHeight() + mr.getAscent(), tw, -1);
      } finally { g.dispose(); }
    }
    if (!escLegends.isEmpty()) animTimer.start();
  }
  /** paintBalloonLayer is drawing the escape legends over the balloons. */
  boolean legendsOverBalloons;
  /** An escape legend's words, fonts and box (board coordinates). */
  static final class EscLegend { String head, body; Font fb, fr; int tw, nb; Rectangle2D box; }
  EscLegend escLegend(Object[] x, Graphics g) {
    Game gm = g(); Piece l = (Piece) x[3], e = (Piece) x[4];
    EscLegend t = new EscLegend();
    if (x.length > 6 && x[6] instanceof String[]) { t.head = ((String[]) x[6])[0]; t.body = ((String[]) x[6])[1]; }   // another legend (an elephant's blocked retreat)
    else { try { t.head = I18n.t("ui.escape.legendHead", shortName(I18n.piece(gm, l))); } catch (RuntimeException ex) { t.head = ""; }   // named by the action (Mark, 1 Dec 2026: "Leader escapes...")
    try { t.body = I18n.t("ui.escape.legend", I18n.piece(gm, l), e == null ? "" : I18n.piece(gm, e), (Integer) x[5]); } catch (RuntimeException ex) { t.body = ""; } }
    Point2D c = centre((Hex) x[0]); double fz = film ? FILM_DICE : ViewOptions.diceScale();
    t.fb = new Font("Serif", Font.BOLD | Font.ITALIC, (int) Math.max(12, Math.round(15 / Math.max(scale, 0.35) * 0.9 * fz)));
    t.fr = new Font("SansSerif", Font.PLAIN, (int) Math.max(11, Math.round(13 / Math.max(scale, 0.35) * 0.9 * fz)));
    FontMetrics mb = g != null ? g.getFontMetrics(t.fb) : getFontMetrics(t.fb), mr = g != null ? g.getFontMetrics(t.fr) : getFontMetrics(t.fr);
    int lw = (int) (R * 3.6 * fz); t.tw = Math.max(TextFit.widest(mb, t.head, lw), TextFit.widest(mr, t.body, lw));   // wrapped, never cut
    t.nb = TextFit.count(mb, t.head, lw); int nr = TextFit.count(mr, t.body, lw);
    double w = t.tw + 22, h = t.nb * mb.getHeight() + nr * mr.getHeight() + 14;
    double x0 = Math.max(4, Math.min(boardW() - w - 4, c.getX() - w / 2)), y0 = c.getY() - R * 1.05 - h;
    if (y0 < 4) y0 = c.getY() + R * 1.05;
    t.box = new Rectangle2D.Double(x0, y0, w, h);
    return t;
  }
  /** Leaders lost in an escape, drawn on their way until their dice have been read: id -> the leader. */
  final Map<Integer, Piece> escapeGhosts = new HashMap<>();
  /** The leader a roll is his escape through an enemy unit (a roll made away from where its target ends), or null. */
  static Piece escaper(Game gm, Game.Roll r) {
    if (r.at == null || r.targetId <= 0) return null;
    try { Piece p = gm.piece(r.targetId); return p.isLeader() ? p : null; } catch (RuntimeException e) { return null; }
  }
  /** A moment to read a roll's dice once they have settled, before its hits come off (CCN UE: 0.35 s). */
  static final long READ_MS = 300;
  /** When each roll of the latest step that rolled has been shown in full: roll index -> ms (empty: nothing to wait for). */
  final Map<Integer, Long> rollShownAt = new HashMap<>();
  /** The first roll of that step, and whether the latest refresh brought new rolls. */
  int rollsFrom; boolean stepRolled;
  /** How long a roll's dice take to settle (seconds), exactly as paintBoardDice throws them (the same seeds). */
  static double diceEnd(Game.Roll r, int idx) {
    double end = 0, first = firstEnd(r, idx);
    for (int i = 0; i < r.faces.size(); i++) end = Math.max(end, new Dice3D.Throw(r.faces.get(i), 0, 0, 0, 0, idx * 104729L + i, throwDelay(r, i, first)).end());
    return end;
  }
  /** When the first throw has landed (seconds): an elephant's swords are rolled again only then, as a throw of their own. */
  static double firstEnd(Game.Roll r, int idx) {
    int n = r.again > 0 ? Math.min(r.again, r.faces.size()) : r.faces.size(); double end = 0;
    for (int i = 0; i < n; i++) end = Math.max(end, new Dice3D.Throw(r.faces.get(i), 0, 0, 0, 0, idx * 104729L + i, i * 0.06).end());
    return end;
  }
  /** Die i's delay: the first throw's dice one after another; the dice rolled again after the first throw has settled. */
  static double throwDelay(Game.Roll r, int i, double firstEnd) { return r.again > 0 && i >= r.again ? firstEnd + AGAIN_GAP + (i - r.again) * 0.06 : i * 0.06; }
  /** The pause between an elephant's throw and its swords rolled again (seconds). */
  static final double AGAIN_GAP = 0.7;

  // ---------------------------------------------------------------- the attack's outlines stay until it has been shown
  /** The step's attack as it was being fought, held on the board while its dice, volleys, falling blocks and moves are
   *  shown (Mark, 25 Nov 2026: "a unit highlight going grey before the combat has completely finished - including
   *  animations"): {attacker id, its hex, target id, its hex}, or null. */
  private Object[] combatHold; private int combatHoldStep = -1; private long combatHoldSince;
  /** Looks again while the attack is held, and draws the board once more when it is let go. */
  final javax.swing.Timer holdTimer = new javax.swing.Timer(200, e -> { Game gm = g(); if (gm == null || combatHeld(gm) == null) { ((javax.swing.Timer) e.getSource()).stop(); repaint(); } });
  /** Never held longer than this (a safety net, as CCN UE's HOLD_MAX_MS). */
  static final long COMBAT_HOLD_MAX = 9000;
  void holdCombat(Game gm, Game.Roll r, long now) {
    try {
      Piece a = gm.piece(((ccue.engine.Msg.P) r.title.args[0]).id), t = gm.piece(r.targetId);
      Hex ah = lastPos.containsKey(a.id) ? lastPos.get(a.id) : a.hex, th = lastPos.containsKey(t.id) ? lastPos.get(t.id) : t.hex;
      if (ah == null) ah = lastSeen.get(a.id); if (th == null) th = lastSeen.get(t.id);   // gone by the step's end
      if (ah == null || th == null) return;
      combatHold = new Object[] { a.id, ah, t.id, th }; combatHoldStep = gm.historySize(); combatHoldSince = now;
      if (!film && !holdTimer.isRunning()) holdTimer.start();
    } catch (RuntimeException e) { combatHold = null; }
  }
  /** Decisions that follow a battle's dice (flags, a retreat, a leader check, battle back, taking ground, a bonus attack): they
   *  wait until the dice and their hits have been shown (as CCN UE, Eylau playtest 11 Nov 2026): the prompt says what is being
   *  fought meanwhile, and its buttons, its marks on the battlefield and its clicks come once the board has caught up. */
  static final EnumSet<Kind> HOLD_KINDS = EnumSet.of(Kind.LEADER_CHECK, Kind.BATTLE_BACK, Kind.IGNORE_FLAGS, Kind.RETREAT, Kind.LEADER_RETREAT, Kind.ADVANCE, Kind.BONUS_ATTACK, Kind.RAMPAGE_ORDER);
  private int promptStep = -1; private long promptSince;
  public boolean holdPrompt(Decision d) {
    Game gm = g();
    if (d == null || gm == null || !HOLD_KINDS.contains(d.kind)) return false;
    if (gm.historySize() != promptStep) { promptStep = gm.historySize(); promptSince = Clock.now(); }
    return showingResults() && Clock.now() - promptSince < COMBAT_HOLD_MAX;
  }
  /** Whether the step's battle is still being shown: dice in the air or not yet read, volleys, falling blocks, moves. */
  public boolean showingResults() {
    return Clock.now() < resultsAt || !anims.isEmpty() || pendingAnims > 0 || !losses.isEmpty() || !moving.isEmpty() || diceFlying();
  }
  /** The held attack, while it is still being shown (null otherwise). */
  Object[] combatHeld(Game gm) {
    if (combatHold == null) return null;
    // and while its balloons are up, until they have closed (Mark, 26 Nov 2026: the target's red and the attacker's yellow
    // "should have happened only once the balloons clear")
    boolean shown = showingResults() || balloonOn();
    if (gm.historySize() < combatHoldStep || !shown || Clock.now() - combatHoldSince > (balloonOn() ? 2 * COMBAT_HOLD_MAX : COMBAT_HOLD_MAX)) { combatHold = null; return null; }
    return combatHold;
  }
  /** A battle not yet decided (the defender still to answer a Close Combat, flags to ignore, a retreat to choose): a
   *  close-up showing it stays on screen until it is (Mark, 22 Nov 2026: "once a combat is on screen, leave it in place
   *  and let it update"). */
  boolean battleOpen() {
    // a balloon too: it stays open while the defender answers, so it is not closed and grown again late as the dice come
    // (Mark, 26 Nov 2026: "I'm sure I saw a late balloon too in one of the cavalry melees")
    Game gm = g(); if (gm == null || !(closeUp() || balloonOn())) return false;
    Decision d = gm.decision(); if (d == null) return false;
    return d.kind == Kind.RESPOND || d.kind == Kind.IGNORE_FLAGS || d.kind == Kind.RETREAT || d.kind == Kind.EVADE
        || d.kind == Kind.BATTLE_BACK || d.kind == Kind.LEADER_CHECK || d.kind == Kind.LEADER_RETREAT;   // the battle back still to come, a leader's fate
  }

  /**
   * The battle close-up (Mark, 17 Nov 2026: CCN UE's combat animation ideas; CCN UE 0.1.154): for each attack (missile
   * fire, close combat, battle back, First Strike) the battlefield zooms in on the two units, shows them as figures with
   * the fire and the lost blocks, holds a moment and goes back to the view the player had. Leader checks and retreats
   * keep the player's own display. A wheel zoom, a drag or a zoom button meanwhile ends the close-up at once, back on
   * the player's own view, and then acts on it (Mark, 18 Nov 2026: the sequence returns to the player's zoom).
   */
  /** The close-up's camera (core CloseUpCamera, v0.30.0; standards "Combat zoom"): zoom in, hold, back to the player's
   *  own view, and follow a unit retreating out of it. The board's view is given as core sees it: above the Epic card shelf,
   *  its pan measured from the board centred there (layoutView sits the board on the shelf instead: {@link #shelfShift}). */
  final ccue.ui.CloseUpCamera camera = new ccue.ui.CloseUpCamera(new ccue.ui.CloseUpCamera.View() {
    @Override public double zoom() { return userZoom; }
    @Override public double panX() { return panX; }
    @Override public double panY() { return panY + shelfShift(userZoom); }
    @Override public void set(double z, double px, double py) { userZoom = z; panX = px; panY = py - shelfShift(z); layoutView(); if (!camera.active()) { cuView = null; cuSaved = null; } }
    @Override public int width() { return getWidth(); }
    @Override public int height() { return getHeight() - shelfH(); }
    @Override public double boardW() { return BoardCanvas.this.boardW(); }
    @Override public double boardH() { return BoardCanvas.this.boardH(); }
    @Override public double hexR() { return R; }
    @Override public void repaint() { BoardCanvas.this.repaint(); }
  }, () -> !anims.isEmpty() || pendingAnims > 0 || lossTimer.isRunning());
  /** How far layoutView's board sits below core's centred one at zoom z (the Epic card shelf: the board sits on it). */
  double shelfShift(double z) {
    int sh = shelfH(); if (sh <= 0) return 0;
    double vh = getHeight() - sh, fit = Math.min(getWidth() / boardW(), vh / boardH());
    return (vh - boardH() * fit * z) / 2;
  }
  /** The close-up's phase: 0 none, 1 zooming in, 2 holding, 3 zooming out. */
  int cuPhase() { return camera.zoomingIn() ? 1 : camera.closing() ? 2 : camera.returning() ? 3 : 0; }
  /** The player's view before the close-up, and the close-up's own view (board units) and zoom: the narrowest view of the
   *  sequence, where its dice are shown. */
  double[] cuSaved; Rectangle2D cuView; double cuZ;
  static final int CU_IN = ccue.ui.CloseUpCamera.IN_MS, CU_HOLD = ccue.ui.CloseUpCamera.HOLD_MS;
  boolean closeUp() { return camera.active() || balloonOn(); }
  // ---------------------------------------------------------------- combat balloons (Mark, 24 Nov 2026: "a balloon of
  // the attacking unit emerges from the unit on the board to present a figures version at 2x size doing its attack. If it
  // is adjacent, the target is also seen, and the figures jostle with some dust thrown up. If the target is at distance
  // (ranged) the target also balloons up as the dice roll completes, whilst the attacker shrinks. Hits are applied and the
  // balloon shrinks"). A film's close-up: the map stays as it is (figures or blocks) and the fight is shown as figures, twice
  // the battlefield's size, in a speech balloon whose tail points at the unit. Possibly core (the balloon's timeline and
  // placing; the scene it shows is the game's): seeding.md.
  /** Combat balloons instead of the close-up camera (a film's choice: GameFilm sets it). */
  public static boolean balloons;
  /** A film without balloons zooms the battlefield in on each fight (the dialog's "Zoom in on each fight" tick box). */
  public static boolean filmZoom = true;
  /** A film's side layout: how far its zoomed battlefield is moved right (half the left column), so that much of each side
   *  of the canvas is hidden while zoomed and the dice keep clear of it (GameFilm sets it). */
  double filmSideInset;
  /** Whether this board shows the fight in balloons: a film by its own choice, the table by Display options. */
  boolean balloonsHere() { return film ? balloons : ViewOptions.on(Opt.COMBAT_BALLOONS) && panel != null && !tilting(); }
  /** At the table: the balloon's clock (a film moves it on frame by frame). */
  final javax.swing.Timer balloonTimer = new javax.swing.Timer(33, e -> { balloonTick(Clock.now()); if (!balloonOn()) ((javax.swing.Timer) e.getSource()).stop(); repaint(); });
  static final int B_IN = 450, B_OUT = 550, B_TGT = 300;
  static final double B_MAG = 2.0;
  /** The balloon's start, its closing (-1 open), the time it is held to at least, the ranged swap (attacker to target). */
  long bStart = -1, bClose = -1, bHold;
  /** The fight's two units (their ids: the balloon follows them inside its view), the units that left a balloon's view
   *  lately and when. */
  Integer bIdA, bIdB; final Set<Integer> leftBalloon = new HashSet<>(); long leftAt;
  /** The unit (not a leader) standing at a board point, or null. */
  Integer unitAt(Point2D pt) {
    Game gm = g(); if (gm == null || pt == null) return null;
    for (Piece p : gm.pieces()) if (p.hex != null && !p.gone && !p.isLeader() && centre(p.hex).distance(pt) < 1) return p.id;
    return null;
  }
  /** Whether a hex lies wholly inside the open balloon's view of the battlefield (a unit moving there is seen arriving). */
  boolean inBalloonView(Hex h) {
    if (!balloonOn() || bClose >= 0 || h == null || scale <= 0) return false;
    Point2D c = centre(h); double m = R * 0.9;
    Rectangle2D[] pans = { bPanA, bPanB }; Point2D[] foc = { bFocA, bFocB }; double[] mag = { bMagA, bMagB };
    for (int i = 0; i < 2; i++) {
      if (pans[i] == null || foc[i] == null) continue;
      double vw = pans[i].getWidth() / (scale * mag[i]), vh = pans[i].getHeight() / (scale * mag[i]);
      if (Math.abs(c.getX() - foc[i].getX()) + m <= vw / 2 && Math.abs(c.getY() - foc[i].getY()) + m <= vh / 2) return true;
    }
    return false;
  }
  /** A fight's unit is leaving the balloon's view (outside it): the balloon closes before it goes, and is not opened
   *  again for that unit where it went. */
  void leavingBalloon(Integer id) { if (id != null) { leftBalloon.add(id); leftAt = Clock.now(); } }
  Point2D bA, bB; boolean bRanged;
  /** Each balloon's panel on screen, the board point at its centre and its magnification over the battlefield. */
  Rectangle2D bPanA, bPanB; Point2D bFocA, bFocB; double bMagA = B_MAG, bMagB = B_MAG;
  String bNameA, bNameB; Side bSideA, bSideB;
  boolean balloonOn() { return bStart >= 0; }
  boolean balloonGrowing() { return balloonOn() && Clock.now() - bStart < B_IN; }
  void balloonStart(Point2D a, Point2D b) {
    long now = Clock.now();
    if (balloonOn() && bClose < 0 && (bA.distance(a) < 1 && bB.distance(b) < 1 || !bRanged && bA.distance(b) < 1 && bB.distance(a) < 1)) return;   // the same fight goes on (a battle back, First Strike)
    // the same fight goes on after a unit of it moved inside the balloon (an evade, a retreat, ground taken): the balloon
    // stays as it is and follows the unit to its new hex (Mark, 29 Nov 2026: "If a retreat (and any take ground) is within
    // the combat balloon, keep the balloon on screen until it completes")
    Integer ia = unitAt(a), ib = unitAt(b);
    if (balloonOn() && bClose < 0 && ia != null && ib != null && (ia.equals(bIdA) && ib.equals(bIdB) || ia.equals(bIdB) && ib.equals(bIdA))) { bA = a; bB = b; return; }
    // a unit that left a balloon's view (an evade, a retreat) and is fought again where it went: no new balloon for it,
    // its dice are shown on the battlefield ("if it is not, then remove it ... no balloon should have appeared")
    if (ia != null && ib != null && (leftBalloon.contains(ia) || leftBalloon.contains(ib)) && now - leftAt < 8000) return;
    leftBalloon.clear();
    duelNames(a, b);
    bA = a; bB = b; bStart = now; bClose = -1; bHold = now + B_IN + 900; bIdA = ia; bIdB = ib;
    if (!film) { balloonTimer.start(); Magnifier.hide(); }
    bRanged = a.distance(b) > R * Math.sqrt(3) * 1.3;
    Game gm = g();
    bNameA = shortName(duelAtt); bNameB = shortName(duelDef); bSideA = duelSide; bSideB = duelSide == null ? null : duelSide.other();
    if (gm != null) for (Piece p : gm.pieces()) if (p.hex != null && !p.gone && !p.isLeader() && centre(p.hex).distance(b) < 1) bSideB = p.side;
    double vw = getWidth(), vh = getHeight() - shelfH();
    if (!bRanged) {
      double wb = Math.abs(a.getX() - b.getX()) + R * 3.2, hb = Math.abs(a.getY() - b.getY()) + R * 2.9;
      bFocA = new Point2D.Double((a.getX() + b.getX()) / 2, (a.getY() + b.getY()) / 2 - R * 0.1);
      bMagA = Math.min(B_MAG, Math.min(vw * 0.62 / (wb * scale), vh * 0.66 / (hb * scale)));
      bPanA = balloonPlace(wb * scale * bMagA, hb * scale * bMagA, new Point2D[] { a, b }, null, null);
      bPanB = null;
    } else {
      double wb = R * 3.0, hb = R * 2.8;
      bMagA = bMagB = Math.min(B_MAG, Math.min(vw * 0.45 / (wb * scale), vh * 0.6 / (hb * scale)));
      bFocA = new Point2D.Double(a.getX(), a.getY() - R * 0.1); bFocB = new Point2D.Double(b.getX(), b.getY() - R * 0.1);
      // the two balloons lie as their units do: the unit higher on the board has the higher balloon, the one further left
      // the balloon further left (Mark, 28 Nov 2026: "so a unit above the other on screen has its combat balloon also
      // above the other unit's balloon. Likewise, left and right")
      double wA = wb * scale * bMagA, hA = hb * scale * bMagA, wB = wb * scale * bMagB, hB = hb * scale * bMagB;
      Rectangle2D a1, b1, a2, b2;
      try {
        orderUnits = new Point2D[] { a, b }; orderOther = null;
        a1 = balloonPlace(wA, hA, new Point2D[] { a }, b, null);
        orderOther = a1; orderFirst = false; b1 = balloonPlace(wB, hB, new Point2D[] { b }, a, a1);
        orderOther = null; b2 = balloonPlace(wB, hB, new Point2D[] { b }, a, null);
        orderOther = b2; orderFirst = true; a2 = balloonPlace(wA, hA, new Point2D[] { a }, b, b2);
      } finally { orderUnits = null; orderOther = null; }
      int v1 = outOfOrder(a, b, a1, b1), v2 = outOfOrder(a, b, a2, b2);
      if (v1 <= v2) { bPanA = a1; bPanB = b1; } else { bPanA = a2; bPanB = b2; }   // the attacker's placed first when both will do
    }
    if (Boolean.getBoolean("film.debug")) System.err.println("BALLOON size=" + getWidth() + "x" + getHeight() + " sh=" + shelfH() + " ox=" + ox + " oy=" + oy + " sc=" + scale + " bh=" + boardH() + " A=" + bPanA + " B=" + bPanB + (bRanged ? " ORDER=" + outOfOrder(a, b, bPanA, bPanB) + " ua=" + (int) (ox + a.getX() * scale) + "," + (int) (oy + a.getY() * scale) + " ub=" + (int) (ox + b.getX() * scale) + "," + (int) (oy + b.getY() * scale) : ""));
  }
  /** Where a balloon of w x h (screen) goes: beside its units (clear of them, of the other unit and of the dice), inside the
   *  view, over as few other units as can be. */
  /** Ranged balloons in their units' order: the two units (board) and the other balloon already placed (screen), and
   *  whether the one being placed is the attacker's (the first of the units). */
  private Point2D[] orderUnits; private Rectangle2D orderOther; private boolean orderFirst;
  /** Whether balloons ra (unit a) and rb (unit b) lie as their units do: up and down, then left and right, where the units
   *  differ by half a hex or more. */
  boolean inOrder(Point2D a, Point2D b, Rectangle2D ra, Rectangle2D rb) { return outOfOrder(a, b, ra, rb) == 0; }
  /** How far out of their units' order two balloons are: 2 if up and down are the wrong way round, 1 if left and right
   *  are (up and down count first: a diagonal pair cannot always have both). */
  int outOfOrder(Point2D a, Point2D b, Rectangle2D ra, Rectangle2D rb) {
    double dy = b.getY() - a.getY(), dx = b.getX() - a.getX(), gap = R * 0.5; int v = 0;
    if (Math.abs(dy) >= gap && Math.signum(rb.getCenterY() - ra.getCenterY()) != Math.signum(dy)) v += 2;
    if (Math.abs(dx) >= gap && Math.signum(rb.getCenterX() - ra.getCenterX()) != Math.signum(dx)) v += 1;
    return v;
  }
  Rectangle2D balloonPlace(double w, double h, Point2D[] units, Point2D other, Rectangle2D besides) {
    double vw = getWidth(), vh = getHeight() - shelfH(), rs = R * scale;
    double ax = 0, ay = 0; for (Point2D u : units) { ax += ox + u.getX() * scale; ay += oy + u.getY() * scale; } ax /= units.length; ay /= units.length;
    List<Shape> avoid = new ArrayList<>();
    for (Point2D u : units) avoid.add(new Ellipse2D.Double(ox + u.getX() * scale - rs * 1.05, oy + u.getY() * scale - rs * 1.05, rs * 2.1, rs * 2.1));
    if (other != null) avoid.add(new Ellipse2D.Double(ox + other.getX() * scale - rs * 1.05, oy + other.getY() * scale - rs * 1.05, rs * 2.1, rs * 2.1));
    AffineTransform toScreen = new AffineTransform(scale, 0, 0, scale, ox, oy);
    for (Shape k : duelKeepOff) avoid.add(toScreen.createTransformedShape(k));   // the dice and the volley between the units
    long nowL = Clock.now();
    for (Object[] x : new ArrayList<>(escLegends)) if ((Long) x[2] >= nowL) {   // an escape legend, up or to come: left readable (Mark, 26 Nov 2026)
      Rectangle2D lb = escLegend(x, null).box; avoid.add(toScreen.createTransformedShape(new Rectangle2D.Double(lb.getX() - 6, lb.getY() - 6, lb.getWidth() + 16, lb.getHeight() + 16)));
    }
    if (besides != null) avoid.add(new Rectangle2D.Double(besides.getX() - 8, besides.getY() - 8, besides.getWidth() + 16, besides.getHeight() + 16));
    avoid.addAll(placeAvoid);
    double band = film ? Math.min(130, vh * 0.15) : 0;   // a film's headlines, along the top
    // inside the battlefield as drawn (a film's board can be taller than the part of it on screen)
    double x0 = Math.max(6, ox + 6), y0 = Math.max(6, oy + 6), x1 = Math.min(vw - 6, ox + boardW() * scale - 6), y1 = Math.min(vh - 6, oy + boardH() * scale - 6);
    Rectangle2D best = null; double bestScore = Double.MAX_VALUE;
    for (int k = 0; k < 16; k++) {
      double ang = -Math.PI / 2 + k * Math.PI / 8, dx = Math.cos(ang), dy = Math.sin(ang);
      for (double d = rs * 0.9; d < Math.max(vw, vh); d += rs * 0.35) {
        double cx = ax + dx * (d + w / 2 * Math.abs(dx)), cy = ay + dy * (d + h / 2 * Math.abs(dy));
        // judged where it will be drawn: kept inside the view first (a clamped spot can land on the dice)
        Rectangle2D r = new Rectangle2D.Double(Math.max(x0, Math.min(x1 - w, cx - w / 2)), Math.max(y0, Math.min(y1 - h, cy - h / 2)), w, h);
        int hits = 0; for (Shape s : avoid) if (s.intersects(r)) hits++;
        double score = hits * 400 + (r.getY() < band && r.getMaxX() > vw * 0.22 && r.getX() < vw * 0.78 ? 40 : 0) + (placeStrict ? touched(r) * 12 : crowdIn(r) * 3) + Math.hypot(r.getCenterX() - ax, r.getCenterY() - ay) / rs * 0.8 + (dy > 0.3 ? 1.5 : 0);
        if (orderUnits != null && orderOther != null) score += 160 * (orderFirst ? outOfOrder(orderUnits[0], orderUnits[1], r, orderOther) : outOfOrder(orderUnits[0], orderUnits[1], orderOther, r));
        if (score < bestScore) { bestScore = score; best = r; }
        if (hits == 0) break;   // the nearest clear spot this way
      }
    }
    if (best == null) best = new Rectangle2D.Double(Math.max(x0, Math.min(x1 - w, ax - w / 2)), Math.max(y0, Math.min(y1 - h, ay - rs - h)), w, h);
    return best;
  }
  /** A unit's name for its balloon: without "unit" and without the bracketed detail. */
  static String shortName(String n) {
    if (n == null) return null;
    n = n.replaceAll("\\s+", " ").trim(); int br = n.indexOf(" ("); if (br > 0) n = n.substring(0, br);
    return n.replaceAll("\\s+unit$", "");
  }
  /** A film frame: the balloon closes once its fight has played out and its hold has passed, then is gone. */
  void balloonTick(long now) {
    if (!balloonOn()) return;
    // a unit of the fight gone from its hex (destroyed, retreated or evaded, its fall or move shown): the balloon closes
    // then, never left showing an empty hex (Mark, 28 Nov 2026: "i hope i am not seeing empty target or attacker positions
    // before a combat has ended")
    // it starts to fade as the fallen unit's last figures are still going over, so it has gone by the time they have: the
    // hex is never seen empty in it (Mark, 29 Nov 2026: "i still saw that same empty hex in a combat balloon ... ranged
    // combat")
    if (bClose < 0 && now - bStart > B_IN && now >= Math.max(resultsAt, fallsUntil) - B_OUT * 9 / 10 && !diceFlying() && !battleOpen() && balloonHexLeaving()) { bClose = now; if (film && Boolean.getBoolean("film.debug")) { Game gm = g(); System.out.println("BCLOSE leaving step=" + (gm == null ? -1 : gm.historySize()) + " t=" + (now - bStart) + " results=" + (resultsAt - now) + " falls=" + (fallsUntil - now)); } }
    if (film && Boolean.getBoolean("film.debug") && bStart >= 0 && balloonHexEmpty()) { Game gm = g(); System.out.println("EMPTYBALLOON step=" + (gm == null ? -1 : gm.historySize()) + " t=" + (now - bStart) + " closing=" + (bClose >= 0) + " ranged=" + bRanged + " A=" + hexNear(bA) + " B=" + hexNear(bB) + " results=" + (resultsAt - now) + " falls=" + (fallsUntil - now) + " moving=" + moving.size() + " open=" + battleOpen() + " ids=" + bIdA + "@" + (bIdA == null || gm.piece(bIdA) == null ? null : gm.piece(bIdA).hex) + "," + bIdB + "@" + (bIdB == null || gm.piece(bIdB) == null ? null : gm.piece(bIdB).hex)); }
    if (bClose < 0) {
      boolean played = anims.isEmpty() && pendingAnims == 0 && losses.isEmpty() && moving.isEmpty() && !diceFlying();
      if (now >= bHold && played && now >= bStart + B_TGT + B_IN && !battleOpen()) bClose = now;
    } else if (now >= bClose + B_OUT) { bStart = -1; bClose = -1; }
  }
  /** Whether the attacker's or the target's hex in the balloon has no unit in it now (an eliminated unit whose blocks
   *  still stand counts as there). */
  /** Whether the attacker's or the target's hex in the balloon is losing its unit: none left standing there (one
   *  destroyed may still be falling, one retreating or evading may still be on its way out). */
  boolean balloonHexLeaving() {
    Game gm = g(); if (gm == null) return false;
    for (Integer id : new Integer[] { bIdA, bIdB }) {   // a unit of the fight moved, but within the balloon's view: it stays
      Piece p = id == null ? null : gm.piece(id); if (p == null || p.gone || p.hex == null) continue;
      Point2D was = id.equals(bIdA) ? bA : bB; Hex h0 = hexNear(was);
      if (h0 == null || h0.equals(p.hex)) continue;
      if (inBalloonView(p.hex)) { if (id.equals(bIdA)) bA = centre(p.hex); else bB = centre(p.hex); }
      else leavingBalloon(id);
    }
    for (Point2D pt : new Point2D[] { bA, bB }) {
      Hex h = hexNear(pt); if (h == null) continue;
      boolean someone = false;
      for (Piece p : gm.pieces()) if (!p.gone && h.equals(p.hex)) { someone = true; break; }
      if (!someone) return true;
    }
    return false;
  }
  boolean balloonHexEmpty() {
    Game gm = g(); if (gm == null) return false;
    for (Point2D pt : new Point2D[] { bA, bB }) {
      Hex h = hexNear(pt); if (h == null) continue;
      boolean someone = false;
      for (Piece p : gm.pieces()) if (!p.gone && h.equals(p.hex)) { someone = true; break; }
      for (Map.Entry<Integer, Hex> e : heldAt.entrySet()) if (h.equals(e.getValue()) && held.containsKey(e.getKey())) someone = true;
      if (!someone) return true;
    }
    return false;
  }
  static double ease(double f) { f = Math.max(0, Math.min(1, f)); return f * f * (3 - 2 * f); }
  void paintBalloons(Graphics2D g0) {
    long now = Clock.now(), t = now - bStart;
    double grow = ease(t / (double) B_IN), close = bClose < 0 ? 1 : 1 - ease((now - bClose) / (double) B_OUT);
    // ranged: the target's balloon follows the attacker's shortly after, and both stay until the fight is done (Mark,
    // 24 Nov 2026: "display the balloon for a target of ranged fire shortly after the attacker's balloon appears")
    double sw = bRanged ? ease((t - B_TGT) / (double) B_IN) : 0;
    Point2D sa = new Point2D.Double(ox + bA.getX() * scale, oy + bA.getY() * scale), sb = new Point2D.Double(ox + bB.getX() * scale, oy + bB.getY() * scale);
    double kA = grow * close;
    // both stems first, then both bodies: a balloon's body always covers the other balloon's stem (Mark, 26 Nov 2026:
    // "the main balloon body should overlay the stem of the other")
    for (int pass : new int[] { B_TAIL, B_BODY })
      if (bRanged && kA < sw * close) {   // the growing one on top
        paintBalloon(g0, bPanA, bFocA, bMagA, sa, kA, bSideA, bNameA, BoardColours.ATTACKING, pass);
        paintBalloon(g0, bPanB, bFocB, bMagB, sb, sw * close, bSideB, bNameB, BoardColours.TARGET, pass);
      } else {
        if (bRanged) paintBalloon(g0, bPanB, bFocB, bMagB, sb, sw * close, bSideB, bNameB, BoardColours.TARGET, pass);
        paintBalloon(g0, bPanA, bFocA, bMagA, sa, kA, bSideA, bRanged ? bNameA : bNameA != null && bNameB != null ? bNameA + "  ⚔  " + bNameB : bNameA, bRanged ? BoardColours.ATTACKING : null, pass);
      }
  }
  /** paintBalloon's passes: the stem (tail) only, the body only (its panel, fight, outline and name), or both. */
  static final int B_TAIL = 1, B_BODY = 2;
  void paintBalloon(Graphics2D g0, Rectangle2D pan, Point2D focus, double mag, Point2D from, double k, Side side, String name, Color ring) {
    paintBalloon(g0, pan, focus, mag, from, k, side, name, ring, B_TAIL | B_BODY);
  }
  /** One balloon at size k (0 to 1): it grows out of the unit at {@code from} to its panel, its tail on the unit. */
  /** {@code ring}: the outline's colour, when the two sides have balloons of their own (Mark, 25 Nov 2026: "outline
   *  attacker balloon in attacker yellow and target one in target red", the board's own attacking and target colours);
   *  null: the side's colour (a Close Combat's one balloon). */
  void paintBalloon(Graphics2D g0, Rectangle2D pan, Point2D focus, double mag, Point2D from, double k, Side side, String name, Color ring, int pass) {
    if (pan == null || k <= 0.02) return;
    double w = pan.getWidth(), h = pan.getHeight();
    double cx = from.getX() + (pan.getCenterX() - from.getX()) * k, cy = from.getY() + (pan.getCenterY() - from.getY()) * k;
    double x0 = cx - w * k / 2, y0 = cy - h * k / 2, arc = Math.min(w, h) * 0.16 * k;
    RoundRectangle2D rr = new RoundRectangle2D.Double(x0, y0, w * k, h * k, arc, arc);
    Graphics2D g = (Graphics2D) g0.create();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
    Color col = side == null ? new Color(0xe8dcc0) : sideColor(side);
    // the tail: from the panel's edge to the unit
    double dx = from.getX() - cx, dy = from.getY() - cy, len = Math.max(1, Math.hypot(dx, dy)), nx = -dy / len, ny = dx / len;
    double base = Math.min(w, h) * k * 0.16;
    Path2D tail = new Path2D.Double();
    tail.moveTo(cx + nx * base, cy + ny * base); tail.lineTo(from.getX() + dx / len * -R * scale * 0.35, from.getY() + dy / len * -R * scale * 0.35); tail.lineTo(cx - nx * base, cy - ny * base); tail.closePath();
    Area shape = new Area(rr); shape.add(new Area(tail));
    Area tailOnly = new Area(tail); tailOnly.subtract(new Area(rr));
    float st = (float) Math.max(2, 5 * k);
    if ((pass & B_TAIL) != 0) {   // the stem: its infill, and its outline outside the body
      // the tail lets the battlefield show through: its main colour at 40% (Mark, 25 Nov 2026: "the infill for the balloon
      // connecting part can be the main colour of the battlefield map at 40% opacity")
      Color mc = mapColour(); g.setColor(new Color(mc.getRed(), mc.getGreen(), mc.getBlue(), 102)); g.fill(tailOnly);
      Graphics2D tg = (Graphics2D) g.create();
      Area out = new Area(new Rectangle2D.Double(-1e5, -1e5, 2e5, 2e5)); out.subtract(new Area(rr)); tg.clip(out);
      balloonOutline(tg, shape, st, ring, col);
      tg.dispose();
    }
    if ((pass & B_BODY) == 0) { g.dispose(); return; }
    // the body: drawn over every stem, its outline only around itself (where the stem joins, the outline stays open)
    Area band = new Area(rr); band.add(new Area(new BasicStroke(st * 2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND).createStrokedShape(rr)));
    g.setColor(new Color(0, 0, 0, 90)); g.fill(AffineTransform.getTranslateInstance(5, 7).createTransformedShape(new Area(rr)));
    g.setColor(new Color(0xf4ecd8)); g.fill(rr);
    // the fight, as figures at twice the battlefield's size
    Graphics2D sg = (Graphics2D) g.create();
    sg.clip(new RoundRectangle2D.Double(x0 + 4 * k, y0 + 4 * k, w * k - 8 * k, h * k - 8 * k, arc * 0.85, arc * 0.85));
    sg.translate(x0, y0); sg.scale(k, k);
    int iw = (int) Math.round(w), ih = (int) Math.round(h);
    double fit = Math.min(iw / boardW(), ih / boardH()), sc = scale * mag, z = sc / fit;
    double px = (boardW() / 2 - focus.getX()) * sc, py = (boardH() / 2 - focus.getY()) * sc;
    inBalloon = true;
    try { paintSceneNow(sg, z, px, py, iw, ih); } finally { inBalloon = false; }
    sg.dispose();
    Graphics2D bg = (Graphics2D) g.create(); bg.clip(band); balloonOutline(bg, shape, st, ring, col); bg.dispose();
    g.setStroke(new BasicStroke(st * 0.45f)); g.setColor(new Color(255, 255, 255, 170)); g.draw(new RoundRectangle2D.Double(x0 + st, y0 + st, w * k - 2 * st, h * k - 2 * st, arc * 0.8, arc * 0.8));
    if (name != null && k > 0.7) {   // who it is, along the foot of the balloon
      int fs = (int) Math.max(14, Math.min(26, h * 0.075)); g.setFont(new Font("Serif", Font.BOLD, fs));
      g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
      while (fs > 11 && g.getFontMetrics().stringWidth(name) > w * k - 30) g.setFont(new Font("Serif", Font.BOLD, --fs));   // the whole name, smaller if need be
      FontMetrics fm = g.getFontMetrics(); int lw = (int) (w * k - 30);   // still too wide: onto more lines, never cut (core "Wrap, never truncate")
      java.util.List<String> ls = TextFit.lines(fm, name, lw);
      int tw = TextFit.widest(fm, name, lw), tx = (int) (cx - tw / 2.0), ty = (int) (y0 + h * k - fs * 0.55) - (ls.size() - 1) * fm.getHeight();
      float a = (float) Math.min(1, (k - 0.7) / 0.3);
      g.setComposite(AlphaComposite.SrcOver.derive(a));
      g.setColor(new Color(20, 16, 10, 175)); g.fill(new RoundRectangle2D.Double(tx - 10, ty - fm.getAscent() - 2, tw + 20, fm.getHeight() * ls.size() + 4, 12, 12));
      g.setColor(Color.WHITE); TextFit.draw(g, name, tx, ty, tw, 0);
    }
    g.dispose();
  }
  /** A balloon's outline (body and stem as one shape): the fight's ring colour over a dark edge, or the side's colour. */
  static void balloonOutline(Graphics2D g, Shape shape, float st, Color ring, Color col) {
    if (ring != null) {   // a dark edge under the colour so yellow reads on the sand
      g.setStroke(new BasicStroke(st * 1.9f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); g.setColor(new Color(40, 25, 10, 190)); g.draw(shape);
      g.setStroke(new BasicStroke(st * 1.3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); g.setColor(ring); g.draw(shape);
    } else { g.setStroke(new BasicStroke(st, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); g.setColor(col.darker()); g.draw(shape); }
  }
  /** The scene is being painted in a balloon (the figures jostle in a Close Combat). */
  boolean inBalloon;
  /** A Close Combat's shove in a balloon: the two units' figures push and give back (board units). */
  Point2D jostle(Point2D at) {
    // and on the board itself in a figures film without balloons (Mark, 29 Nov 2026: "i want to include dust/animation on
    // the board though, when figures are used")
    if (!inBalloon && !(film && !balloons && ViewOptions.on(Opt.FIGURES))) return null;
    for (CombatAnim a : anims) {
      if (a.kind != CombatAnim.Kind.MELEE) continue;
      boolean att = at.distance(a.from) < 1, def = at.distance(a.to) < 1; if (!att && !def) continue;
      double t = a.t(); if (t < 0.3 || t > 0.8) return null;
      double f = Math.sin((t - 0.3) / 0.5 * Math.PI * 5) * Math.sin((t - 0.3) / 0.5 * Math.PI);
      double dx = a.to.getX() - a.from.getX(), dy = a.to.getY() - a.from.getY(), len = Math.max(1, Math.hypot(dx, dy));
      double amt = R * 0.07 * f, side = R * 0.04 * Math.sin((t - 0.3) * 37);
      double sgn = def ? 1 : -1;   // the defender is shoved back, the attacker rocks back from the blow
      return new Point2D.Double(dx / len * amt * sgn - dy / len * side, dy / len * amt * sgn + dx / len * side);
    }
    return null;
  }
  void closeUpStart(Point2D a, Point2D b) {
    // two pictures for fire at range 3 or more; for Close Combat and range 2 one picture of the ground between them, as it
    // lies on the map (core v0.39.4 SPAN; Mark, 22 Nov 2026: "a contiguous whole ... Make them a single image!!!")
    boolean near = a != null && b != null && a.distance(b) <= R * Math.sqrt(3) * 2.2;
    // the battlefield drawn as figures: no inset pictures, the map itself zooms in on the fight and the effects play on it
    // (Mark, 22 Nov 2026: "the animations can occur directly on the map in figures mode, with no vignettes, just the zoom
    // into the action"); the pictures are for the blocks view
    boolean onMap = ViewOptions.on(Opt.FIGURES);
    boolean pair = !onMap && ViewOptions.on(Opt.CLOSEUP_PAIR) && !near, duel = !onMap && !pair && (ViewOptions.on(Opt.CLOSEUP_DUEL) || ViewOptions.on(Opt.CLOSEUP_PAIR)), vig = !onMap && !pair && !duel && ViewOptions.on(Opt.CLOSEUP_VIGNETTE);
    fightA = a; fightB = b;
    if (balloonsHere()) { if (a != null && b != null && getWidth() > 0 && getHeight() > 0) balloonStart(a, b); return; }
    if (film && !filmZoom && !(pair || duel || vig)) return;   // the film's choice: no zoom into the action, the fight plays on the whole battlefield
    if (tilting()) return;   // tilted: no close-up (its pictures and zoom are laid out on the flat board); the fight plays on the battlefield
    if (!ViewOptions.on(Opt.BATTLE_CLOSEUP) || !(pair || duel || vig || onMap || ViewOptions.on(Opt.WHEEL_ZOOM)) || getWidth() <= 0 || getHeight() <= 0 || a == null || b == null) return;
    if (!camera.active()) {
      camera.mode = pair ? ccue.ui.CloseUpCamera.Mode.PAIR : duel && near && ViewOptions.on(Opt.CLOSEUP_PAIR) ? ccue.ui.CloseUpCamera.Mode.SPAN : duel ? ccue.ui.CloseUpCamera.Mode.DUEL : vig ? ccue.ui.CloseUpCamera.Mode.VIGNETTE : ccue.ui.CloseUpCamera.Mode.ZOOM; camera.crowd = this::crowdIn;
      duelNames(a, b);
    }
    if (camera.mode != ccue.ui.CloseUpCamera.Mode.ZOOM) {   // the map stays: no view of its own to keep or go back to
      cuSaved = null; cuView = null;
      camera.start(a, b, CombatAnim.DUR);
      if (Clock.filming()) camera.timer().stop();
      Magnifier.hide();
      return;
    }
    zoomOn(a, b);
  }
  /** The map zoomed in on a and b (the ZOOM close-up's own view). */
  void zoomOn(Point2D a, Point2D b) {
    if (!camera.active()) cuSaved = new double[] { userZoom, panX, panY };
    if (film) { Point2D[] ab = frame(a, b); a = ab[0]; b = ab[1]; }   // the key area well inside the frame
    int sh = shelfH();   // the close-up's own view, for the dice (the camera's target, as layoutView places it)
    double vh = getHeight() - sh, fit = Math.min(getWidth() / boardW(), vh / boardH());
    double span = Math.max(Math.abs(a.getX() - b.getX()), Math.abs(a.getY() - b.getY())) + R * 4;
    double z = Math.max(1, Math.min(4, Math.min(ccue.ui.CloseUpCamera.ZOOM, Math.min(getWidth(), vh) / (fit * span))));
    double sc = fit * z, mx = (a.getX() + b.getX()) / 2, my = (a.getY() + b.getY()) / 2;
    double cx = (getWidth() - boardW() * sc) / 2, cy = sh > 0 ? getHeight() - sh - boardH() * sc : (getHeight() - boardH() * sc) / 2;
    cuZ = z; cuView = viewAt(z, getWidth() / 2.0 - mx * sc - cx, vh / 2.0 - my * sc - cy);
    camera.start(a, b, CombatAnim.DUR);
    if (Clock.filming()) camera.timer().stop();   // the film moves it on, frame by frame
    Magnifier.hide();
  }
  /** The step's key area (board units): the units firing and struck, Rampage and trampling included. */
  final List<Point2D> keys = new ArrayList<>();
  /** How far inside the frame the key area is kept (Mark, 30 Nov 2026: "put the key area well into the displayed board"). */
  double keyMargin() { return R * 1.6; }
  /** Whether every key point is inside the view by the margin, or as far in as the board's own edge allows. */
  boolean framed(Rectangle2D v) {
    double m = keyMargin();
    for (Point2D k : keys) {
      if (k.getX() - m < v.getMinX() && v.getMinX() > 0.5) return false;
      if (k.getX() + m > v.getMaxX() && v.getMaxX() < boardW() - 0.5) return false;
      if (k.getY() - m < v.getMinY() && v.getMinY() > 0.5) return false;
      if (k.getY() + m > v.getMaxY() && v.getMaxY() < boardH() - 0.5) return false;
    }
    return true;
  }
  /** The view a close-up on a and b would end on (as closeUpStart and the camera place it, the film's fill included). */
  Rectangle2D closeUpView(Point2D a, Point2D b) {
    int sh = shelfH();
    double vh = getHeight() - sh, fit = Math.min(getWidth() / boardW(), vh / boardH());
    double span = Math.max(Math.abs(a.getX() - b.getX()), Math.abs(a.getY() - b.getY())) + R * 4;
    double z = Math.max(1, Math.min(4, Math.min(ccue.ui.CloseUpCamera.ZOOM, Math.min(getWidth(), vh) / (fit * span))));
    double sc = fit * z, mx = (a.getX() + b.getX()) / 2, my = (a.getY() + b.getY()) / 2;
    double cx = (getWidth() - boardW() * sc) / 2, cy = sh > 0 ? getHeight() - sh - boardH() * sc : (getHeight() - boardH() * sc) / 2;
    return viewAt(z, getWidth() / 2.0 - mx * sc - cx, vh / 2.0 - my * sc - cy);
  }
  /** The two corners a film's close-up is aimed at: the fight and the step's key area, widened until all of it is well
   *  inside the frame. */
  Point2D[] frame(Point2D a, Point2D b) {
    List<Point2D> ks = new ArrayList<>(keys); ks.add(a); ks.add(b);
    List<Point2D> was = new ArrayList<>(keys); keys.clear(); keys.addAll(ks);
    double x0 = Double.MAX_VALUE, y0 = Double.MAX_VALUE, x1 = -Double.MAX_VALUE, y1 = -Double.MAX_VALUE;
    for (Point2D p : ks) { x0 = Math.min(x0, p.getX()); y0 = Math.min(y0, p.getY()); x1 = Math.max(x1, p.getX()); y1 = Math.max(y1, p.getY()); }
    Point2D pa = new Point2D.Double(x0, y0), pb = new Point2D.Double(x1, y1);
    try {
      for (double e = 0; e <= R * 16; e += R * 0.5) {
        pa = new Point2D.Double(x0 - e, y0 - e); pb = new Point2D.Double(x1 + e, y1 + e);
        Rectangle2D v = closeUpView(pa, pb);
        if (framed(v) || (v.getWidth() >= boardW() - 1 && v.getHeight() >= boardH() - 1)) break;
      }
    } finally { keys.clear(); keys.addAll(was); keys.addAll(java.util.Arrays.asList(a, b)); }
    return new Point2D[] { pa, pb };
  }
  /** A unit retreats out of the close-up (Mark, 20 Nov 2026, in CCN: "if a unit retreats... zoom back to the player's
   *  previous zoom and follow the retreating unit"): the zoom back starts as it moves, and the map keeps it in sight. */
  /** A film's retreat or evade in a close-up (Mark, 29 Nov 2026: "zoom out to show retreats if and only as far as needed"):
   *  the zoom widens, as the move starts, just enough to keep the fight and every path in sight; nothing when they are. */
  void widenFor(long moveStart) {
    double x0 = Double.MAX_VALUE, y0 = Double.MAX_VALUE, x1 = -Double.MAX_VALUE, y1 = -Double.MAX_VALUE;
    List<Point2D> all = new ArrayList<>(); if (fightA != null) all.add(fightA); if (fightB != null) all.add(fightB);
    for (Map.Entry<Integer, Object[]> e : moving.entrySet()) { List<?> pts = (List<?>) e.getValue()[0]; if (escapeGhosts.containsKey(e.getKey())) { if (!pts.isEmpty()) all.add((Point2D) pts.get(0)); continue; } for (Object o : pts) all.add((Point2D) o); }   // a piece going off the edge: only where it starts (the close-up does not open out to the edge)
    if (all.isEmpty()) return;
    for (Point2D p : all) { x0 = Math.min(x0, p.getX()); y0 = Math.min(y0, p.getY()); x1 = Math.max(x1, p.getX()); y1 = Math.max(y1, p.getY()); }
    Rectangle2D v = liveView();
    if (x0 >= v.getMinX() + R * 0.5 && x1 <= v.getMaxX() - R * 0.5 && y0 >= v.getMinY() + R * 0.5 && y1 <= v.getMaxY() - R * 0.5) return;
    wideAt = moveStart - ccue.ui.CloseUpCamera.IN_MS / 2; wideA = new Point2D.Double(x0, y0); wideB = new Point2D.Double(x1, y1);
  }
  long wideAt; Point2D wideA, wideB;
  /** Widens the close-up when its time comes (filmTick), keeping the fight's own points for the dice. */
  void widen(long now) {
    if (wideA == null || now < wideAt) return;
    Point2D a = fightA, b = fightB, wa = wideA, wb = wideB; wideA = wideB = null;
    if (!camera.active()) return;
    closeUpStart(wa, wb); fightA = a; fightB = b;
  }
  void closeUpRetreat(int id, long moveStart) { followId = id; camera.retreat(moveStart); }
  /** The unit the map follows while it moves (a retreat out of a close-up), or null. */
  Integer followId;
  void follow() {
    if (followId == null) return;
    Point2D b = movingAt(followId); if (b == null) return;
    camera.follow(new Point2D.Double(ox + b.getX() * scale, oy + b.getY() * scale), R * scale);
  }
  /** The player zoomed or moved the map during the close-up: it ends at once, back on the view the player had before it
   *  (Mark, 18 Nov 2026), and the zoom or move then applies to that view. */
  void closeUpCancel() { camera.cancel(); cuView = null; cuSaved = null; }
  final javax.swing.Timer hoverTimer = new javax.swing.Timer(450, e -> showHover());

  /** Render a scenario's opening position as a picture (scenario browser preview). */
  public static BufferedImage preview(Game g, int width) { return preview(g, width, false, null, null); }
  /** The chooser's preview (as CCN UE 0.1.59): turned so the army being chosen is at the bottom, and with team play the
   *  sections the chosen seat commands lit, the rest shaded. */
  /** A canvas laid out as {@link #preview} draws, not painted: where each hex lies on the preview picture (the chooser's
   *  tours light hexes on it, as CCN UE's). */
  public static BoardCanvas probe(Game g, int width, boolean flip) { return probe(g, width, flip, false); }
  /** The same, tilted (the battlefield seen from the player's chair, the blocks standing up) when tilt. */
  public static BoardCanvas probe(Game g, int width, boolean flip, boolean tilt) {
    Controller stub = new Controller() {
      public Game game() { return g; }
      public boolean canAct(Side s) { return false; }
      public Side viewSide() { return Side.BOTTOM; }
      public void act(Action a) { }
      public void requestUndo() { }
      public void requestOverride(Action a) { }
    };
    BoardCanvas bc = new BoardCanvas(null, stub);
    bc.flipped = flip; bc.tiltPreview = tilt;
    bc.setSize(width, (int) Math.round(width * bc.viewH() / bc.viewW()));
    bc.layoutView();
    return bc;
  }
  /** A hex's outline on the preview picture (probe coordinates). */
  public java.awt.Shape hexOutline(Hex h) {
    return onScreen(hexPath(centre(h), R - 3));
  }
  /** A unit state's outline on a hex of the preview picture (probe coordinates), as the battlefield draws it: a tour step
   *  that lights units outlines them in the ordered mid-blue (Mark, 21 Nov 2026; CCN UE 0.1.216). */
  public void paintState(Graphics2D g, Hex h, Color c) {
    Graphics2D g2 = boardGraphics(g);
    BoardColours.outline(g2, in -> hexPath(centre(h), R - in), c, false); g2.dispose();
  }
  public static BufferedImage preview(Game g, int width, boolean flip, Side seatSide, String seatSecs) { return preview(g, width, flip, seatSide, seatSecs, false); }
  public static BufferedImage preview(Game g, int width, boolean flip, Side seatSide, String seatSecs, boolean tilt) {
    BoardCanvas bc = probe(g, width, flip, tilt);
    BufferedImage im = new BufferedImage(bc.getWidth(), bc.getHeight(), BufferedImage.TYPE_INT_RGB);
    Graphics2D gr = im.createGraphics(); bc.paintComponent(gr);
    if (seatSide != null && seatSecs != null && !seatSecs.isEmpty()) {
      Graphics2D g0 = gr; gr = bc.boardGraphics(g0); g0.dispose();
      gr.setColor(new Color(0, 0, 0, 115));
      for (Hex hx : g.board.allHexes()) {
        boolean mine = false;
        for (Board.Flank f : g.board.flanks(hx, seatSide)) if (seatSecs.indexOf("LCR".charAt(f.ordinal())) >= 0) mine = true;
        if (!mine) gr.fill(hexPath(bc.centre(hx), R));
      }
    }
    gr.dispose();
    return im;
  }

  BoardCanvas(GamePanel panel, Controller c) {
    this.panel = panel; this.c = c;
    if (panel != null) { synchronized (SHOWN) { SHOWN.put(this, Boolean.TRUE); } }
    setOpaque(true); setName("battlefield");   // its clicks named in the click timings (core ClickLatency)
    setTransferHandler(new TransferHandler() {   // a piece from the Off the battlefield palette
      @Override public boolean canImport(TransferSupport ts) { return ts.isDataFlavorSupported(java.awt.datatransfer.DataFlavor.stringFlavor); }
      @Override public boolean importData(TransferSupport ts) {
        try { return offBoardDrop((String) ts.getTransferable().getTransferData(java.awt.datatransfer.DataFlavor.stringFlavor), ts.getDropLocation().getDropPoint()); }
        catch (Exception e) { return false; }
      }
    });
    ccue.ui.UnitDetails.install();   // Unit details: Shift on its own shows the full details (core v0.208.0)
    ccue.ui.UnitDetails.listen(detailsChanged);   // every board (the game's, a lesson's, a detached one): Shift down or up re-shows the card at once
    MouseAdapter m = new MouseAdapter() {
      @Override public void mouseMoved(MouseEvent e) {
        shiftFromMouse(e);
        lastMouse = e.getPoint();
        landing.pointer(e.getPoint());   // a played card pointed at: its put-away hint, enlarged when too small to read (core v0.207.0)
        boolean strip = onRulesStrip(e.getPoint());   // the Rules OFF strip: a hand, and its hover
        setCursor(strip ? Cursor.getPredefinedCursor(Cursor.HAND_CURSOR) : losMode ? Cursor.getPredefinedCursor(Cursor.CROSSHAIR_CURSOR) : Cursor.getDefaultCursor());
        String bt = strip ? null : buttonTip(e.getPoint());   // the map's buttons, + and - too (Mark, 22 Nov 2026)
        setToolTipText(strip ? I18n.t("ui.rulesOff.stripTip") : bt);
        if (bt != null) { if (hover != null) { hover = null; hoverTimer.stop(); Magnifier.hide(); repaint(); } return; }
        if (strip) { if (hover != null) { hover = null; hoverTimer.stop(); Magnifier.hide(); repaint(); } return; }
        if (shelfHover(e.getPoint())) return;
        { String et = edgeTipAt(e.getPoint()); if (et != null) { setToolTipText(et); if (hover != null) { hover = null; hoverTimer.stop(); Magnifier.hide(); repaint(); } return; } }   // a Victory Banner along the edge
        Hex h = hexAt(e.getPoint());
        { String rn = ruleNoteAt(h); if (rn == null) rn = takeBackHint(h, e); setToolTipText(rn != null ? rn : objectiveTipAt(h)); }   // a picked unit over a hex the rules refuse it: why not (core RulesNote); else an objective's hover
        if (!Objects.equals(h, hover)) { hover = h; Magnifier.hide(); hoverTimer.setInitialDelay(ViewOptions.hoverDelay()); hoverTimer.restart(); repaint(); }
      }
      @Override public void mouseExited(MouseEvent e) { landing.pointer(null); if (Magnifier.dodge()) return; hover = null; hoverTimer.stop(); Magnifier.hide(); repaint(); }
      @Override public void mousePressed(MouseEvent e) {
        if (e.isShiftDown()) ccue.ui.UnitDetails.used();   // Shift-click picks the Leader: not the details
        hoverTimer.stop(); Magnifier.hide();
        if (panel != null && panel.selectedCard != null) { panel.selectedCard = null; panel.refresh(); return; }   // a card waiting for its section: a click elsewhere puts it back
        cwPress = null;
        if (SwingUtilities.isLeftMouseButton(e) && onRulesStrip(e.getPoint())) { pressAt = null; panel.offerRulesBack(); return; }   // the Rules OFF strip: the rules back on?
        if (SwingUtilities.isLeftMouseButton(e) && !e.isAltDown() && landingGrab(e.getPoint())) { pressAt = null; return; }   // the landed card
        if (SwingUtilities.isLeftMouseButton(e) && !e.isAltDown() && cwHit(e.getPoint())) { cwPress = e.getPoint(); cwMoved = false; pressAt = null; return; }   // the combat window: drag it, or click to close
        Hex h = hexAt(e.getPoint());
        if (SwingUtilities.isMiddleMouseButton(e) || (e.isAltDown() && SwingUtilities.isLeftMouseButton(e))) return;   // pan
        if (SwingUtilities.isRightMouseButton(e) || e.isPopupTrigger()) { contextMenu(e, h); return; }
        if (SwingUtilities.isLeftMouseButton(e) && zoomClick(e.getPoint())) { pressAt = null; return; }
        if (SwingUtilities.isLeftMouseButton(e) && edgeBannerClick(e.getPoint())) { pressAt = null; return; }
        if (losMode && SwingUtilities.isLeftMouseButton(e) && e.getClickCount() >= 2) { pressAt = null; losDragging = false; setLosMode(false); repaint(); return; }   // a double-click on the board ends Line of Sight mode (Mark, 3 Dec 2026)
        if (losMode && SwingUtilities.isLeftMouseButton(e)) {   // the line of sight thread: from the hex pressed to the hex released on
          pressAt = null; losDragging = true; los = h == null ? null : new LosThread<>(h); losModifiers(e); repaint(); return;
        }
        if (SwingUtilities.isLeftMouseButton(e) && manualAttacker == null) { Piece mp = manualPiece(h, e); if (mp != null) { manualDrag = mp.id; manualDragAt = e.getPoint(); pressAt = null; return; } }   // #32: drag it
        if (SwingUtilities.isLeftMouseButton(e) && !e.isAltDown()) { Piece rp = ruleDragPiece(h, e); if (rp != null) { ruleDrag = rp.id; ruleDragFrom = e.getPoint(); ruleDragMoved = false; pressAt = null; return; } }
        pressAt = e.getPoint(); dragged = false;   // a left press acts on release, unless the map was dragged meanwhile
      }
      @Override public void mouseReleased(MouseEvent e) {
        if (losDragging) { losDragging = false; losReleased(e); return; }
        if (landing.holding()) { landing.release(e.getPoint()); setCursor(Cursor.getDefaultCursor()); return; }
        if (manualDrag != null) {   // #32: dropped: to that hex, as one logged move; on its own hex, nothing
          Piece p = g().piece(manualDrag); Hex to = hexAt(e.getPoint()); manualDrag = null; manualDragAt = null; setCursor(Cursor.getDefaultCursor());
          if (to != null && !to.equals(p.hex)) manual("PLACE", String.valueOf(p.id), to.toString()); else repaint();
          return;
        }
        if (ruleDrag != null) {   // a unit dragged with the rules on: the move or the attack it was dropped on, else a click
          int id = ruleDrag; boolean moved = ruleDragMoved; ruleDrag = null; ruleDragFrom = null; manualDragAt = null; setCursor(Cursor.getDefaultCursor());
          Hex to = hexAt(e.getPoint()); Game gm = g(); Piece p = gm.piece(id); Decision d = gm.decision();
          if (!moved || to == null || p == null || d == null) { Hex at = moved ? null : hexAt(e.getPoint()); if (at != null) click(at, e); else repaint(); return; }
          if (d.kind == Kind.MOVE && gm.destinations(p).containsKey(to)) {
            selected = null; act(new Action(Action.Type.MOVE, String.valueOf(id), to.toString()));
            Decision nd = g().decision();   // the unit can move on (Move-Fire-Move, a leader joining…): keep it picked
            if (nd != null && nd.kind == Kind.MOVE && nd.pieces.contains(id) && !g().destinations(g().piece(id)).isEmpty()) selected = id;
          }
          else if (d.kind == Kind.COMBAT && gm.targets(p).contains(to)) { selected = id; attack(id, to); }
          else if (!to.equals(p.hex)) { String rn = ccue.engine.RulesNote.note(RuleNotes.SOURCE, gm, p, RuleNotes.kindNow(gm), to); panel.flash(rn != null ? rn : I18n.t("ui.drag.notThere", I18n.piece(gm, p))); }   // why not, when the rules say (core RulesNote)
          repaint(); panel.refresh(); return;
        }
        if (cwPress != null) { if (!cwMoved) { cwClosedAt = rollsKey(); diceDown(); } cwPress = null; setCursor(Cursor.getDefaultCursor()); repaint(); return; }
        if (pressAt == null || !SwingUtilities.isLeftMouseButton(e) || e.isAltDown()) { pressAt = null; return; }
        boolean was = dragged; pressAt = null; dragged = false;
        if (was) return;
        Hex h = hexAt(e.getPoint());
        if (h != null) click(h, e);
      }
    };
    addMouseListener(m); addMouseMotionListener(m);
    MouseAdapter zoom = new MouseAdapter() {
      Point drag;
      boolean panButton(MouseEvent e) { return SwingUtilities.isMiddleMouseButton(e) || (e.isAltDown() && SwingUtilities.isLeftMouseButton(e)); }
      @Override public void mouseWheelMoved(MouseWheelEvent e) {
        if (e.isShiftDown()) ccue.ui.UnitDetails.used();   // Shift + wheel slides the map: not the details
        if (!ViewOptions.on(Opt.WHEEL_ZOOM) || g() == null) return;
        closeUpCancel();
        if (tilting() && e.isAltDown()) {   // the tilted battlefield: Alt / Option + wheel turns the camera (3 degrees a step)
          tiltSetup();
          if (tilt.setElevation(tilt.elevation() - e.getPreciseWheelRotation() * 3)) { tiltSetup(); layoutView(); Magnifier.hide(); repaint(); }
          return;
        }
        // wheel / two-finger scroll moves the map (Shift: sideways); Ctrl or Cmd + wheel zooms about the pointer
        if (!(e.isControlDown() || e.isMetaDown())) {
          double d = e.getPreciseWheelRotation() * 36;
          if (e.isShiftDown()) panX -= d; else panY -= d;
          layoutView(); Magnifier.hide(); repaint(); return;
        }
        double z = Math.max(1, Math.min(4, userZoom * Math.pow(1.12, -e.getPreciseWheelRotation())));
        if (z == userZoom) return;
        Point2D b = toBoard(e.getX(), e.getY());
        userZoom = z; layoutView();
        Point2D s2 = toScreen(b.getX(), b.getY()); panX += e.getX() - s2.getX(); panY += e.getY() - s2.getY();
        layoutView(); Magnifier.hide(); repaint();
      }
      @Override public void mousePressed(MouseEvent e) {
        if (cwPress != null || manualDrag != null || ruleDrag != null || landing.holding()) return;
        if (losMode && SwingUtilities.isLeftMouseButton(e) && !e.isAltDown()) { drag = null; return; }   // the line of sight thread, not a pan
        if (panButton(e) || SwingUtilities.isLeftMouseButton(e)) drag = e.getPoint();
        if (SwingUtilities.isMiddleMouseButton(e) && e.getClickCount() == 2) { userZoom = 1; panX = panY = 0; repaint(); }
      }
      @Override public void mouseDragged(MouseEvent e) {
        if (losDragging) { if (los != null) { Hex h = hexAt(e.getPoint()); if (h != null) los.to = h.equals(los.from) ? null : h; losModifiers(e); } repaint(); return; }
        if (landing.holding()) { Point2D b = toBoard(e.getX(), e.getY()); landing.drag(b.getX(), b.getY(), e.getPoint()); return; }
        if (manualDrag != null) { manualDragAt = e.getPoint(); setCursor(Cursor.getPredefinedCursor(Cursor.MOVE_CURSOR)); repaint(); return; }
        if (ruleDrag != null) {   // the unit follows the pointer once it has travelled; its reachable hexes show as when picked
          if (!ruleDragMoved && ruleDragFrom.distance(e.getPoint()) < 6) return;
          if (!ruleDragMoved) { ruleDragMoved = true; selected = ruleDrag; Magnifier.hide(); panel.refresh(); }
          manualDragAt = e.getPoint(); setCursor(Cursor.getPredefinedCursor(Cursor.MOVE_CURSOR)); repaint(); return;
        }
        if (cwPress != null && cwBounds != null) {   // move the combat window (it stays where it is put)
          if (!cwMoved && cwPress.distance(e.getPoint()) < 4) return;
          cwMoved = true; setCursor(Cursor.getPredefinedCursor(Cursor.MOVE_CURSOR));
          double k = scaleAt(new Point2D.Double(cwBounds.getCenterX(), cwBounds.getCenterY()));   // screen pixels per board unit where it stands
          cwPos = new Point2D.Double(cwBounds.getX() + (e.getX() - cwPress.x) / k, cwBounds.getY() + (e.getY() - cwPress.y) / k);
          String rk = rollsKey(); if (!rk.equals(initDragKey)) { initDragKey = rk; initDrag = new Point2D.Double(); }
          initDrag = new Point2D.Double(initDrag.getX() + (e.getX() - cwPress.x) / k, initDrag.getY() + (e.getY() - cwPress.y) / k);
          cwPress = e.getPoint(); repaint(); return;
        }
        if (drag == null) return;
        if (SwingUtilities.isLeftMouseButton(e) && !e.isAltDown() && !dragged) {
          if (pressAt == null || pressAt.distance(e.getPoint()) < 6) return;
          dragged = true; Magnifier.hide(); setCursor(Cursor.getPredefinedCursor(Cursor.MOVE_CURSOR));
        }
        closeUpCancel();
        panX += e.getX() - drag.x; panY += e.getY() - drag.y; drag = e.getPoint(); layoutView(); repaint();
      }
      @Override public void mouseReleased(MouseEvent e) { drag = null; if (!losDragging) setCursor(losMode ? Cursor.getPredefinedCursor(Cursor.CROSSHAIR_CURSOR) : Cursor.getDefaultCursor()); }
    };
    addMouseWheelListener(zoom); addMouseListener(zoom); addMouseMotionListener(zoom);
    // no Ctrl+0: the keyboard standard (cc-ue-core v0.8.0) keeps only Undo and Esc; the zoom buttons fit the board
    hoverTimer.setRepeats(false);
  }

  Game g() { return c.game(); }

  /** Wheel zoom (1 = fit the window) and pan offsets in screen pixels. */
  double userZoom = 1, panX, panY;
  Point pressAt; boolean dragged;
  /** Fit the board to the window, apply the wheel zoom and keep the board in view when zoomed. */
  void layoutView() {
    if (!ViewOptions.on(Opt.WHEEL_ZOOM)) { userZoom = 1; panX = panY = 0; }
    int sh = shelfH();
    double fit = Math.min(getWidth() / viewW(), (getHeight() - sh) / viewH());
    scale = fit * userZoom;
    double w = viewW() * scale, h = viewH() * scale;
    double cx = (getWidth() - w) / 2, cy = sh > 0 ? getHeight() - sh - h : (getHeight() - h) / 2;   // Epic: the board sits on its card shelf
    if (filmFill(userZoom)) { panX = fillPan(panX, cx, w, filmSideInset, getWidth() - filmSideInset); panY = fillPan(panY, cy, h, 0, getHeight() - sh); }
    else { panX = clampPan(panX, cx, w, getWidth()); panY = clampPan(panY, cy, h, getHeight()); }
    ox = cx + panX; oy = cy + panY;
    // the board's corner on a whole screen pixel (125%, 150%, 175% display scaling; Napoleonics PR 462, 2 Jan 2027): a drag
    // then moves the kept board picture (BoardLayer) instead of redrawing the whole board at nearly every step; board,
    // pieces and clicks all go by ox/oy, so they move together. The pan itself stays unrounded, so a slow drag loses no
    // movement. Not in films or the close-up camera (their own smooth moves).
    if (!film && !camera.active() && paintScale > 0) { ox = Math.round(ox * paintScale) / paintScale; oy = Math.round(oy * paintScale) / paintScale; }
  }
  /** The screen's scale at the last paint (1.25 at 125% display scaling), for {@link #layoutView}. */
  double paintScale = 1;
  /** A film's zoom into a fight fills the whole picture beside the left column and above the strip: the map is never
   *  pulled in from its edge to keep the fight centred, which showed the dark beyond it (Mark, 29 Nov 2026: "you are not
   *  consistently using all the available screen area ... when you zoom in") */
  boolean filmFill(double z) { return film && z > 1.001 && !tilting(); }
  /** The pan that keeps [lo, hi] of the view covered by a board of this size (centred in it when the board is smaller). */
  static double fillPan(double pan, double centred, double size, double lo, double hi) {
    if (size <= hi - lo) return (lo + hi - size) / 2 - centred;
    return Math.max(hi - size - centred, Math.min(lo - centred, pan));
  }
  static double clampPan(double pan, double centred, double size, double view) {
    double keep = Math.min(size, view) / 3;
    double lo = keep - size - centred, hi = view - keep - centred;
    return Math.max(lo, Math.min(hi, pan));
  }
  /** The part of the battlefield on screen (board units) at a zoom and pan, as layoutView places it: above the card
   *  shelf, a margin inside the edges and clear of the zoom buttons. */
  Rectangle2D viewAt(double z, double px, double py) {
    Rectangle2D all = new Rectangle2D.Double(0, 0, boardW(), boardH());
    if (getWidth() <= 0 || getHeight() <= 0) return all;
    if (tilting()) {   // tilted (there is no close-up zoom then): what is seen of the board now, inside the same margins
      double m = 8, right = 48; Rectangle2D v = visibleBoard(m, m, getWidth() - right, getHeight() - shelfH() - m).createIntersection(all);
      return v.getWidth() > 0 && v.getHeight() > 0 ? v : all;
    }
    int sh = shelfH();
    double vh = getHeight() - sh, fit = Math.min(getWidth() / boardW(), vh / boardH()), sc = fit * z;
    double w = boardW() * sc, h = boardH() * sc;
    double cx = (getWidth() - w) / 2, cy = sh > 0 ? getHeight() - sh - h : (getHeight() - h) / 2;
    double x0 = cx + (filmFill(z) ? fillPan(px, cx, w, filmSideInset, getWidth() - filmSideInset) : clampPan(px, cx, w, getWidth())),
        y0 = cy + (filmFill(z) ? fillPan(py, cy, h, 0, vh) : clampPan(py, cy, h, getHeight()));
    double m = 8, right = panel != null && !film ? 48 : m;
    double il = film && z > 1.001 ? filmSideInset : 0;   // a film's zoom, moved right of its left column: that much of each side is off the frame or under the column
    Rectangle2D v = new Rectangle2D.Double((m + il - x0) / sc, (m - y0) / sc, (getWidth() - m - right - 2 * il) / sc, (vh - 2 * m) / sc);
    Rectangle2D in = v.createIntersection(all);
    return in.getWidth() > 0 && in.getHeight() > 0 ? in : all;
  }
  /** The battlefield on screen now. */
  Rectangle2D liveView() { return viewAt(userZoom, panX, panY); }
  /** Where rolls are shown (Mark, 18 Nov 2026: near the combat, never off screen, even during the zoom sequence): the
   *  view on screen, or during the battle close-up the close-up's own view, the narrowest of the sequence. */
  Rectangle2D diceView() {
    Rectangle2D live = liveView();
    if (!camera.active() || cuView == null) return live;
    if (!camera.returning()) return cuView;
    Rectangle2D both = cuView.createIntersection(live);   // zooming out: the part of the close-up still on screen
    return both.getWidth() > R * 2 && both.getHeight() > R * 2 ? both : live;
  }
  /** Keep a box of w x h (board units) at (x, y) inside a view, its top left first when it cannot fit. */
  static Point2D keepIn(Rectangle2D v, double x, double y, double w, double h) {
    x = Math.max(v.getX(), Math.min(x, v.getMaxX() - w)); y = Math.max(v.getY(), Math.min(y, v.getMaxY() - h));
    return new Point2D.Double(x, y);
  }

  // ---------------------------------------------------------------- geometry

  double boardW() { return artW() * S; }
  double boardH() { return artH() * S + 2 * BAND; }
  /** The fraction of the battlefield under a point on this canvas, as the other players' screens can find it whatever
   *  their zoom, pan or view side (the pointer, Pointer.java); null when no game is shown. */
  double[] toBoardFraction(Point c) {
    if (g() == null || scale <= 0) return null;
    Point2D b = toBoard(c.x, c.y); double bx = b.getX(), by = b.getY(), w = boardW(), h = boardH();
    if (flipped) { bx = w - bx; by = h - by; }
    return new double[] { bx / w, by / h };
  }
  /** The point on this canvas for a fraction of the battlefield (the other players' pointers). */
  Point fromBoardFraction(double fx, double fy) {
    if (g() == null || scale <= 0) return null;
    double w = boardW(), h = boardH(), bx = fx * w, by = fy * h;
    if (flipped) { bx = w - bx; by = h - by; }
    Point2D sp = toScreen(bx, by);
    return new Point((int) Math.round(sp.getX()), (int) Math.round(sp.getY()));
  }

  Point2D centre(Hex h) {
    double x = (x0() + h.x() * XSTEP) * S, y = BAND + (y1() + (h.r - 1) * ystep()) * S;
    if (flipped) { x = boardW() - x; y = boardH() - y; }
    return new Point2D.Double(x, y);
  }
  static Path2D hexPath(Point2D p, double rr) {
    Path2D path = new Path2D.Double();
    for (int i = 0; i < 6; i++) {
      double a = Math.toRadians(60 * i - 30);
      double x = p.getX() + rr * Math.cos(a), y = p.getY() + rr * Math.sin(a);
      if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
    }
    path.closePath();
    return path;
  }
  /** The hex whose centre is at (or nearest) a board point, or null. */
  Hex hexNear(Point2D b) {
    Game gm = g(); if (gm == null || b == null) return null;
    Hex best = null; double bd = R * 1.2;
    for (Hex h : gm.board.allHexes()) { double d = centre(h).distance(b); if (d < bd) { bd = d; best = h; } }
    return best;
  }
  /** The rules note for the hex under the pointer: the picked unit's move or attack, or the retreating unit's step,
   *  that the rules refuse there (core RulesNote, cached while the pointer stays on the hex); null otherwise. */
  final ccue.engine.RulesNote.Hover<Game, Piece, Hex> ruleHover = new ccue.engine.RulesNote.Hover<>(RuleNotes.SOURCE);
  String ruleNoteAt(Hex h) {
    Game gm = g(); if (gm == null || h == null || film || gm.anyManual()) return null;   // not with the rules off, nor in a film
    Decision d = gm.decision(); if (d == null) return null;
    Piece p = null;
    if (d.kind == Kind.RETREAT || d.kind == Kind.EVADE) { if (d.subject > 0 && !(d.kind == Kind.RETREAT && retreatEnds().containsKey(h))) p = gm.piece(d.subject); }
    else if (selected != null) { p = gm.piece(selected); Piece there = gm.unitAt(h); if (d.kind == Kind.MOVE && (there != null || gm.leaderAt(h) != null)) p = null; if (d.kind == Kind.COMBAT && (there == null || there.side == p.side)) p = null; }
    return p == null ? null : ruleHover.at(gm, p, RuleNotes.kindNow(gm), h, gm.historySize());
  }
  /** Which hex a press means (core v0.252.0 PressCheck.hexAt, every game): the hex of the piece drawn on top there (core
   *  PieceHit, filled by the last paint; a Leader or block reaching over the next hex still means its own), else the
   *  ground's hex. The fixed box round an occupied hex (tilted, to 0.1.427) is gone: it sent 5.7% of presses on a drawn
   *  piece, and 2 to 4% of open ground behind a unit, to another hex (tilted-board review, 2 Jan 2027). */
  Hex hexAt(Point pt) {
    if (g() == null) return null;
    return ccue.ui.PressCheck.hexAt(hit, id -> { Piece p = shownPiece(id); return p == null ? null : p.hex; }, this::groundHexAt, pt.x + 0.5, pt.y + 0.5);   // the pressed pixel's centre, where it was drawn
  }
  /** The ground's hex under this screen point, pieces ignored (tilted: the tilt undone onto the board), or null off it. */
  Hex groundHexAt(double sx, double sy) {
    if (g() == null) return null;
    Point2D bp = toBoard(sx, sy); double x = bp.getX(), y = bp.getY();
    Hex best = null; double bd = R * R * 0.85;
    for (Hex h : g().board.allHexes()) { Point2D p = centre(h); double d = p.distanceSq(x, y); if (d < bd) { bd = d; best = h; } }
    return best;
  }

  // ---------------------------------------------------------------- zoom buttons (top right of the battlefield)

  /** Drawn for a film (GameFilm): no controls on the battlefield. */
  boolean film;
  // ---------------------------------------------------------------- Epic card shelf (Mark, 11 Nov 2026)
  /**
   * Under the battlefield, the Command cards issued this turn, each below the section it was issued to (a card for two
   * sections between them, an Army card in the middle). At the end of the turn they move aside in their section and are
   * greyed: a picture of the opponent's last cards, for Counter-Attack. In game terms they are discarded; this is only
   * a reminder. Hover a card for it full size.
   */
  int shelfH() {
    Game gm = g();
    if (gm == null || gm.epic == null || panel == null || film) return 0;   // the film names the cards and marks their sections itself
    return (int) Math.max(80, Math.min(170, getHeight() * 0.2));
  }
  private final List<Object[]> shelfHits = new ArrayList<>();   // {Rectangle, Card}
  private final Map<Object, BufferedImage> greyCards = new HashMap<>();
  private Object shelfKey;
  /** The screen x range of a section (the board as drawn, turned or not), along the board's near edge (where the card
   *  shelf is). */
  double[] sectionRange(Section sec) { return sectionRange(sec, boardH()); }
  /** The same along board row {@code by} (tilted, the board is narrower towards the far edge). */
  double[] sectionRange(Section sec, double by) {
    double lo = Double.MAX_VALUE, hi = -Double.MAX_VALUE;
    for (Hex h : g().board.allHexes()) {
      EnumSet<Section> ss = g().board.screenSections(h);
      if (!ss.contains(sec)) continue;
      double x = centre(h).getX(); double half = ss.size() > 1 ? 0 : R;
      lo = Math.min(lo, x - half); hi = Math.max(hi, x + half);
    }
    if (lo > hi) { lo = 0; hi = boardW(); }
    return new double[] { toScreen(lo, by).getX(), toScreen(hi, by).getX() };
  }
  static Section sectionFor(Flank f, Side side) {
    if (f == Flank.CENTER) return Section.CENTRE;
    return (f == Flank.LEFT) == (side == Side.BOTTOM) ? Section.SCREEN_LEFT : Section.SCREEN_RIGHT;
  }
  /**
   * The film: where this turn's cards act, across the map (Mark, 22 Nov 2026: "a clear indication of the scope of the card
   * across the map"): a band along the army's own edge of the battlefield naming the card; an Army card (or a troop card) spans the whole width.
   */
  /** The card's scope band across the board (screen), kept clear by the battle close-up. */
  Rectangle2D scopeBand;
  void paintScope(Graphics2D g0) {
    scopeBand = null;
    Game gm = g(); if (gm == null || gm.phase() == Game.Phase.OVER) return;
    Side act = gm.active();
    List<Object[]> spans = new ArrayList<>();   // {Card, EnumSet<Flank>}
    if (gm.epic != null) for (Epic.Issue is : gm.epic.issues) spans.add(new Object[] { is.card, is.army || is.secs.isEmpty() ? EnumSet.allOf(Flank.class) : is.secs });
    else if (gm.played() != null) {
      Card c = gm.played(); EnumSet<Flank> s = EnumSet.noneOf(Flank.class);
      for (Flank f : Flank.values()) if (c.orders(f) > 0) s.add(f);
      spans.add(new Object[] { c, s.isEmpty() ? EnumSet.allOf(Flank.class) : s });
    }
    if (spans.isEmpty()) return;
    Graphics2D g = (Graphics2D) g0.create();
    g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    Color sc = sideColor(act);
    double top = oy, bot = oy + boardH() * scale; boolean atBottom = (act == Side.BOTTOM) != flipped;
    Font f = new Font("Serif", Font.BOLD, (int) Math.max(13, Math.min(20, getHeight() / 34.0))); g.setFont(f);
    int bh = g.getFontMetrics().getHeight() + 6;
    for (Object[] o : spans) {
      @SuppressWarnings("unchecked") EnumSet<Flank> secs = (EnumSet<Flank>) o[1];
      double lo = Double.MAX_VALUE, hi = -Double.MAX_VALUE;
      if (gm.board.sideways()) {   // ML03-ML05: the sections are bands of rows across the board
        double ylo = Double.MAX_VALUE, yhi = -Double.MAX_VALUE;
        for (Hex h : gm.board.allHexes()) if (!java.util.Collections.disjoint(gm.board.flanks(h, act), secs)) { double y = centre(h).getY(); ylo = Math.min(ylo, y - R); yhi = Math.max(yhi, y + R); }
        if (ylo > yhi) continue;
        double y0 = oy + Math.min(ylo, yhi) * scale, y1 = oy + Math.max(ylo, yhi) * scale;
        // no tint over the sections (Mark, 28 Nov 2026: "do not highlight / low light sections of the board ... given that
        // ordered are shown anyway"): the band names the card along its span
        lo = ox; hi = ox + boardW() * scale;
      } else {
      for (Flank fl : secs) { double[] r = sectionRange(sectionFor(fl, act)); lo = Math.min(lo, Math.min(r[0], r[1])); hi = Math.max(hi, Math.max(r[0], r[1])); }
      if (lo > hi) continue;
      // (no tint over the sections: Mark, 28 Nov 2026)
      }
      // below the players' names on the army's band, never over them (Mark, 27 Nov 2026: who is who must read)
      double nb = seatsOf(act).isEmpty() ? 0 : Math.max(BAND * scale, 24);
      double by = atBottom ? bot - nb - bh - 4 : top + nb + 4;
      scopeBand = new Rectangle2D.Double(0, by - 2, getWidth(), bh + 4);
      Rectangle2D band = new Rectangle2D.Double(lo + 6, by, hi - lo - 12, bh);
      g.setColor(new Color(sc.getRed(), sc.getGreen(), sc.getBlue(), 240)); g.fill(new RoundRectangle2D.Double(band.getX(), band.getY(), band.getWidth(), band.getHeight(), 10, 10));
      g.setColor(new Color(255, 255, 255, 120)); g.draw(new RoundRectangle2D.Double(band.getX(), band.getY(), band.getWidth(), band.getHeight(), 10, 10));
      String name = I18n.card((Card) o[0]);
      g.setColor(Color.WHITE); FontMetrics fm = g.getFontMetrics();
      g.drawString(name, (float) (band.getCenterX() - fm.stringWidth(name) / 2.0), (float) (by + (bh + fm.getAscent() - fm.getDescent()) / 2.0));
    }
    g.dispose();
  }
  // ---------------------------------------------------------------- First Strike (Mark, 23 Nov 2026: "show first strike
  // on the board ... as a red banner in the section played (passive side of board) fade it when the battle moves on to
  // applying dice results"); since 25 Nov 2026 the card itself beside the unit, fading as its dice are thrown
  /** The First Strike on show: {defending side, its unit's hex, its battle's rolls when played, when it starts to fade
   *  (0: not yet)}; null for none. */
  private Object[] fsShow; private int fsSeen = -1; private Game fsGame;
  static final int FS_FADE_MS = 700, FS_FLASH_MS = 900;
  /** With balloons, the First Strike card waits for the melee's balloon to open (Mark, 26 Nov 2026: "display the bubble
   *  for the melee first"), and is then placed beside it, clear of it. */
  long fsAfterBalloon() { return balloonsHere() && ViewOptions.on(Opt.ANIMATION) ? 2 * (B_IN + 150) : 0; }
  /** With balloons, the struck hex flashes this long after First Strike is played, before its card shows (Mark, 26 Nov
   *  2026: "have both wait double that and flash the red hex after 0.6s"); without, just after the card. */
  long fsFlashAt(long played) { long lead = fsAfterBalloon(); return lead > 0 ? played + FS_FLASH_LEAD : played + 150; }
  static final int FS_FLASH_LEAD = 600;
  { Sounds.firstStrikeLead = () -> (int) fsAfterBalloon(); }   // its call sounds as the card shows (Mark, 26 Nov 2026)
  boolean firstStrikeFading(long now) { return fsShow != null && (Long) fsShow[3] > 0 && now < (Long) fsShow[3] + FS_FADE_MS; }
  /** How long the First Strike card is shown before its dice are thrown. */
  static final int FS_CARD_MS = 1400;
  private int fsLogSeen = -1; private Game fsLogGame;
  /** Whether the step just made played First Strike (its card is to be seen before the dice of its battle). */
  boolean firstStrikePlayed(Game gm) {
    List<ccue.engine.Msg> log = gm.logMsgs(); boolean fresh = gm == fsLogGame && fsLogSeen >= 0 && fsLogSeen <= log.size();
    int from = fresh ? fsLogSeen : log.size(); fsLogGame = gm; fsLogSeen = log.size();
    for (int i = from; i < log.size(); i++) if ("log.firstStrike".equals(log.get(i).key)) return true;
    return false;
  }
  void paintFirstStrike(Graphics2D g0) {
    Game gm = g(); if (gm == null) { fsShow = null; return; }
    List<ccue.engine.Msg> log = gm.logMsgs();
    if (gm != fsGame && (fsGame == null || log.size() < fsSeen || log.size() - fsSeen > 30)) fsSeen = log.size();
    fsGame = gm;
    if (fsSeen < 0 || log.size() < fsSeen || log.size() - fsSeen > 30) { fsSeen = log.size(); fsShow = null; }
    for (int i = fsSeen; i < log.size(); i++) {
      ccue.engine.Msg m = log.get(i);
      if ("log.firstStrike".equals(m.key) && m.args.length > 1 && m.args[1] instanceof ccue.engine.Msg.P) {
        try { Piece d = gm.piece(((ccue.engine.Msg.P) m.args[1]).id); Hex dh = d.hex != null ? d.hex : lastPos.containsKey(d.id) ? lastPos.get(d.id) : lastSeen.get(d.id); if (dh != null) fsShow = new Object[] { d.side, dh, stepRolled && rollsFrom < gm.rolls.size() ? rollsFrom : gm.rolls.size(), 0L, -1, -1, 0L, gm.historySize(), Clock.now() + fsAfterBalloon(), fsFlashAt(Clock.now()), null }; } catch (RuntimeException e) { }
      }
    }
    fsSeen = log.size();
    if (fsShow == null) return;
    long now = Clock.now();
    // it fades once the attacker it struck first starts to act (Mark, 24 Nov 2026: "once the original attacker starts
    // acting (eliminated blocks lost, retreat starts or starts its own combat)")
    // fsShow: [4] the attacker, [5] its blocks when struck, [6] when the First Strike's dice were seen, [7] history at play,
    // [8] when the card shows, [9] when the struck hex flashes, [10] the card's place
    int r0 = (Integer) fsShow[2];
    if ((Integer) fsShow[4] < 0 && gm.rolls.size() > r0) {
      Game.Roll fr = gm.rolls.get(r0); fsShow[4] = fr.targetId; fsShow[6] = now;
      fsShow[5] = fr.result != null && fr.result.args.length > 0 && fr.result.args[0] instanceof Integer ? (Integer) fr.result.args[0] : 0;   // its hits
    }
    if ((Long) fsShow[3] == 0 && gm.rolls.size() > r0) {   // it fades as its dice are thrown (Mark, 25 Nov 2026: "once the part of the battle the dice roll, fade the card")
      Long thrown = thrownAt.get(r0); if (thrown != null) fsShow[3] = thrown == 0 ? now : thrown;
    }
    if ((Long) fsShow[3] == 0 && (Integer) fsShow[4] >= 0) {
      int att = (Integer) fsShow[4];
      if (moving.containsKey(att)) fsShow[3] = now;   // its retreat starts
      else if ((Integer) fsShow[5] > 0) fsShow[3] = Math.max(now, resultsAt);   // its blocks fall (after the volley)
      else if (gm.rolls.size() > r0 + 1) fsShow[3] = Math.max(now, (Long) fsShow[6] + 900 + CU_IN);   // its own combat begins
      else if (gm.historySize() > (Integer) fsShow[7] + 8) fsShow[3] = now;   // the battle long over
    }
    double a = (Long) fsShow[3] == 0 || now < (Long) fsShow[3] ? 1 : 1 - (now - (Long) fsShow[3]) / (double) FS_FADE_MS;
    if (a <= 0) { fsShow = null; return; }
    // the hex it strikes at flashes just after it is played (Mark, 26 Nov 2026: "flash the target hex outline just after the
    // FS is played"; with balloons 0.6 s after, while the card still waits): the attacker's, its red outline flashing twice
    long fl = now - (Long) fsShow[9];
    if (fl >= 0 && fl < FS_FLASH_MS) {
      Hex ah = null;
      if ((Integer) fsShow[4] > 0) { try { Piece ap = gm.piece((Integer) fsShow[4]); ah = ap.hex != null ? ap.hex : lastSeen.get(ap.id); } catch (RuntimeException e) { } }
      if (ah == null && combatHold != null && combatHold[1] instanceof Hex) ah = (Hex) combatHold[1];
      if (ah != null) {
        final Hex fh = ah; float pulse = (float) Math.abs(Math.sin(fl / (double) FS_FLASH_MS * Math.PI * 2));   // twice (Mark, 26 Nov 2026)
        Graphics2D gf = (Graphics2D) g0.create(); gf.translate(ox, oy); gf.scale(scale, scale);
        gf.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, pulse));
        BoardColours.outline(gf, in -> hexPath(centre(fh), R - in), BoardColours.TARGET, true);
        gf.setColor(new Color(255, 255, 255, (int) (200 * pulse))); gf.setStroke(new BasicStroke(3f)); gf.draw(hexPath(centre(fh), R - 2)); gf.dispose();
      }
      animTimer.start();
    }
    if (now < (Long) fsShow[8]) { animTimer.start(); return; }   // the melee's balloon first, then the card beside it
    // the card itself, beside the unit that strikes first (Mark, 25 Nov 2026: "First Strike - show the card ... don't do
    // a banner for it on the edge of the board")
    Hex hex = (Hex) fsShow[1];
    BufferedImage card = CardFaces.image(Card.FIRST_STRIKE); if (card == null) return;
    // a film: the size of the cards in play below the battlefield, scaled down in halves so it is as sharp (Mark, 25 Nov
    // 2026: "resolution and size to match the normal command cards display at the bottom of the screen")
    double ch = fsCardH > 0 ? fsCardH : Math.max(110, Math.min(260, getHeight() * 0.26)), cw = Math.round(ch * card.getWidth() / card.getHeight());
    // near the action, clear of both units, the balloons and the dice (Mark, 25 Nov 2026: "place it near the action, without
    // obscuring any of the other components relating to the combat"): placed as a balloon is, again if a balloon opens over it
    Rectangle2D spot = (Rectangle2D) fsShow[10];
    Rectangle2D near = bPanA == null || !balloonOn() ? null : bPanB == null ? bPanA : bPanA.createUnion(bPanB);
    if (spot == null || spot.getWidth() != cw || near != null && near.intersects(spot)) {
      Point2D dc = centre(hex); Point2D other = null;
      if (combatHold != null && combatHold[1] instanceof Hex) { Point2D ac = centre((Hex) combatHold[1]); if (ac.distance(dc) > 1) other = ac; }
      // clear of the whole fight (Mark, 26 Nov 2026: "as near to the action as possible WITHOUT overlapping any other part
      // of the action - including the melee bubble"): the balloons, their tails, the units fighting, and any other unit
      if (near != null) for (Object[] tl : new Object[][] { { bPanA, bA }, { bPanB, bB } }) {
        Rectangle2D pn = (Rectangle2D) tl[0]; Point2D u = (Point2D) tl[1]; if (pn == null || u == null) continue;
        placeAvoid.add(new BasicStroke((float) (R * scale * 0.35)).createStrokedShape(new java.awt.geom.Line2D.Double(pn.getCenterX(), pn.getCenterY(), ox + u.getX() * scale, oy + u.getY() * scale)));
      }
      placeStrict = true;
      try { spot = balloonPlace(cw, ch, new Point2D[] { dc }, other, near); } finally { placeStrict = false; placeAvoid.clear(); }
      fsShow[10] = spot;
    }
    double x = spot.getX(), y = spot.getY();
    card = fsSharp(card, (int) cw, (int) Math.round(ch));
    double grow = Math.min(1, (now - (Long) fsShow[8]) / 300.0);   // dealt down: comes in a little larger
    double sc = 1 + 0.12 * (1 - grow), dw = cw * sc, dh = ch * sc;
    Graphics2D g = (Graphics2D) g0.create();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
    g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) (a * Math.min(1, grow * 1.6))));
    double dx = x - (dw - cw) / 2, dy = y - (dh - ch) / 2;
    g.setColor(new Color(0, 0, 0, 90)); g.fill(new RoundRectangle2D.Double(dx + 4, dy + 6, dw, dh, 10, 10));
    g.setClip(new RoundRectangle2D.Double(dx, dy, dw, dh, 10, 10));
    g.drawImage(card, (int) Math.round(dx), (int) Math.round(dy), (int) Math.round(dw), (int) Math.round(dh), null);
    g.setClip(null);
    g.setColor(new Color(0xb3, 0x1b, 0x12)); g.setStroke(new BasicStroke(3f)); g.draw(new RoundRectangle2D.Double(dx, dy, dw, dh, 10, 10));
    g.dispose();
  }
  /** The First Strike card's height on screen when set (a film: its cards' height, GameFilm), else 0. */
  public int fsCardH;
  private BufferedImage fsSharpImg; private BufferedImage fsSharpSrc;
  /** The card scaled down in halves, then smoothly to its size: as sharp as the film's cards (GameFilm.sharp). */
  BufferedImage fsSharp(BufferedImage src, int w, int h) {
    if (fsSharpImg != null && fsSharpSrc == src && fsSharpImg.getWidth() == w && fsSharpImg.getHeight() == h) return fsSharpImg;
    BufferedImage cur = src;
    while (cur.getWidth() / 2 >= w && cur.getHeight() / 2 >= h) cur = scaledTo(cur, cur.getWidth() / 2, cur.getHeight() / 2);
    if (cur.getWidth() != w || cur.getHeight() != h) cur = scaledTo(cur, w, h);
    fsSharpSrc = src; fsSharpImg = cur; return cur;
  }
  static BufferedImage scaledTo(BufferedImage cur, int w, int h) {
    BufferedImage nx = new BufferedImage(Math.max(1, w), Math.max(1, h), BufferedImage.TYPE_INT_ARGB);
    Graphics2D g2 = nx.createGraphics();
    g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
    g2.drawImage(cur, 0, 0, w, h, null); g2.dispose(); return nx;
  }
  void paintShelf(Graphics2D g) {
    shelfHits.clear();
    int sh = shelfH(); Game gm = g();
    if (sh == 0) return;
    int top = getHeight() - sh, ch = sh - 14, cw = ch * 400 / 585;
    g.setColor(new Color(255, 255, 255, 14)); g.fillRect(0, top, getWidth(), sh);
    EnumMap<Section, double[]> cols = new EnumMap<>(Section.class);
    for (Section sec : Section.values()) cols.put(sec, sectionRange(sec));
    g.setColor(new Color(255, 255, 255, 60)); g.setStroke(new BasicStroke(1.2f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 1f, new float[] { 5, 5 }, 0));
    for (Section sec : new Section[] { Section.SCREEN_LEFT, Section.SCREEN_RIGHT }) {   // the board's section lines carried down
      double[] r = cols.get(Section.CENTRE); double x = sec == Section.SCREEN_LEFT ? Math.min(r[0], r[1]) : Math.max(r[0], r[1]);
      g.draw(new Line2D.Double(x, top + 4, x, getHeight() - 4));
    }
    g.setStroke(new BasicStroke(1f));
    Side act = gm.active(), opp = act.other();
    // last turn's (the opponent's): greyed, moved to the outer side of their section; a flank card (Left and Right) on
    // the mid line between them (Mark, 18 Nov 2026)
    // they go once this turn's cards are all played: a Counter-Attack can no longer copy them (core standards "Last
    // turn's cards and Counter-Attack"; Mark, 22 Nov 2026: "do not show the old cards once all the new ones have been played")
    boolean played = !gm.epic.issues.isEmpty() && gm.phase() != Game.Phase.CARD;
    List<Epic.Issue> last = played ? Collections.<Epic.Issue>emptyList() : gm.epic.lastIssues.getOrDefault(opp, Collections.emptyList());
    Map<String, Integer> stack = new HashMap<>();
    for (Epic.Issue is : last) {
      double[] r = place(is, opp, cols); double x = flankCard(is) ? (r[0] + r[1]) / 2 - cw / 2.0 : Math.max(r[0], r[1]) - cw - 6;
      String k = "L" + Math.round(x);
      for (int c = 0; c < (is.inspired ? 2 : 1); c++) { int n = stack.merge(k, 1, Integer::sum) - 1; drawShelfCard(g, is, opp, (int) Math.round(x - n * cw * 0.45), top + 7, cw, ch, true); }   // Inspired: two cards
    }
    // this turn's: below the middle of their section(s)
    stack.clear();
    Map<Card, Integer> held = new HashMap<>();   // still landed on the battlefield: shown here once clicked down (a local view)
    for (Epic.Issue is : gm.epic.issues) {
      double[] r = place(is, act, cols); double x = (r[0] + r[1]) / 2 - cw / 2.0;
      String k = "C" + Math.round(x);
      for (int c = 0; c < (is.inspired ? 2 : 1); c++) {
        int hold = held.computeIfAbsent(is.card, z -> landing.pending(z, act)); if (hold > 0) { held.put(is.card, hold - 1); continue; } int n = stack.merge(k, 1, Integer::sum) - 1; drawShelfCard(g, is, act, (int) Math.round(x + n * cw * 0.55), top + 7, cw, ch, false); }   // Inspired: two cards side by side (Mark, 16 Nov 2026)
    }
  }
  /** A card issued to the Left and the Right Field Generals together (Out Flanked). */
  static boolean flankCard(Epic.Issue is) { return !is.army && is.secs.contains(Flank.LEFT) && is.secs.contains(Flank.RIGHT) && !is.secs.contains(Flank.CENTER); }
  /** Where a card goes: the span of the sections it was issued to (an Army card: the centre section). */
  double[] place(Epic.Issue is, Side side, EnumMap<Section, double[]> cols) {
    if (is.army || is.secs.isEmpty()) return cols.get(Section.CENTRE);
    double lo = Double.MAX_VALUE, hi = -Double.MAX_VALUE;
    for (Flank f : is.secs) { double[] r = cols.get(sectionFor(f, side)); lo = Math.min(lo, Math.min(r[0], r[1])); hi = Math.max(hi, Math.max(r[0], r[1])); }
    return new double[] { lo, hi };
  }
  void drawShelfCard(Graphics2D g, Epic.Issue is, Side side, int x, int y, int w, int h, boolean grey) {
    Card shown = is.card;
    // Counter-Attack shows the card it copied laid over it, that card in greyscale (core standards; Mark, 22 Nov 2026)
    BufferedImage im = shown == Card.COUNTER_ATTACK && is.eff != null && is.eff != Card.COUNTER_ATTACK ? CardFaces.counter(is.eff) : CardFaces.image(shown); if (im == null) return;
    final BufferedImage face = im;
    if (grey) im = greyCards.computeIfAbsent(face == CardFaces.image(shown) ? shown : "CA|" + is.eff, k -> {
      BufferedImage src = face;
      BufferedImage out = new BufferedImage(src.getWidth(), src.getHeight(), BufferedImage.TYPE_INT_ARGB);
      new java.awt.image.ColorConvertOp(java.awt.color.ColorSpace.getInstance(java.awt.color.ColorSpace.CS_GRAY), null).filter(src, out);
      return out;
    });
    Composite was = g.getComposite();
    if (grey) g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.55f));
    g.drawImage(im, x, y, w, h, null);
    g.setComposite(was);
    g.setColor(sideColor(side)); g.fillRect(x, y + h - 4, w, 4);   // whose card
    g.setColor(new Color(0, 0, 0, 120)); g.drawRect(x, y, w - 1, h - 1);
    shelfHits.add(new Object[] { new Rectangle(x, y, w, h), face == CardFaces.image(shown) ? shown : "CA|" + is.eff, grey, face });
  }
  boolean shelfHover(Point p) {
    for (int i = shelfHits.size() - 1; i >= 0; i--) {
      Object[] o = shelfHits.get(i);
      if (((Rectangle) o[0]).contains(p)) {
        if (!Objects.equals(o[1], shelfKey)) {
          shelfKey = o[1]; hover = null; Magnifier.hide();
          BufferedImage im = (BufferedImage) o[3];   // a Counter-Attack's enlargement shows its copied card too
          Point sp = new Point(p); SwingUtilities.convertPointToScreen(sp, this);
          if (im != null) Magnifier.show(this, o[1], Magnifier.card(im, 300), new Point(sp.x + 20, sp.y - 460));
        }
        return true;
      }
    }
    if (shelfKey != null) { shelfKey = null; Magnifier.hide(); }
    return false;
  }

  /** Record video is on: a red dot and REC at the top left of the battlefield (never in the film itself). */
  /** The Rules OFF strip as last drawn (screen), or null: Manual is shown as a red edge round the battlefield and a
   *  strip at its top, in words as well as colour (as CCN UE); a click on the strip offers the rules back (core
   *  standards, "The Rules OFF strip turns the rules back on"; Mark, 20 Nov 2026). */
  Rectangle rulesStrip;
  void paintRulesOff(Graphics2D sg) { rulesStrip = ccue.ui.RulesOff.paint(sg, getWidth(), getHeight(), I18n.t("ui.rulesOff.strip"), null); }   // core RulesOff (v0.131.0)
  boolean onRulesStrip(Point pt) { return rulesStrip != null && panel != null && rulesStrip.contains(pt) && panel.canTurnRulesOn(g()); }
  // ---------------------------------------------------------------- the line of sight thread (LosThread; as CCN UE 0.1.214)

  /** The tool is on (the eye under the zoom buttons); Esc or the button again turns it off. */
  public boolean losMode;
  /** This player's thread, and while it is being drawn. */
  LosThread<Hex> los; boolean losDragging;
  /** Other players' shared threads, by who drew them; each fades after LosThread.SHOWN_MS. */
  final Map<String, LosThread<Hex>> losShared = new LinkedHashMap<>();
  final javax.swing.Timer losTimer = new javax.swing.Timer(250, e -> {
    long now = System.currentTimeMillis(); losShared.values().removeIf(t -> now - t.at > LosThread.SHOWN_MS);
    if (losShared.isEmpty()) ((javax.swing.Timer) e.getSource()).stop();
    repaint();
  });
  public void setLosMode(boolean on) {
    losMode = on; losDragging = false; if (!on) los = null;
    setCursor(on ? Cursor.getPredefinedCursor(Cursor.CROSSHAIR_CURSOR) : Cursor.getDefaultCursor());
    if (panel != null) panel.note(I18n.t(on ? "ui.los.on" : "ui.los.off", LosThread.shareKeyName()));
    repaint();
  }
  void losModifiers(MouseEvent e) { if (los != null) los.shared = LosThread.shareDown(e); }
  /** The drag ends: a thread from hex to hex stays shown (and goes to the other players when shared); a click clears it. */
  void losReleased(MouseEvent e) {
    if (los == null) { repaint(); return; }
    Hex h = hexAt(e.getPoint()); if (h != null) los.to = h.equals(los.from) ? null : h;
    losModifiers(e);
    if (los.to == null) los = null;
    else if (los.shared) c.shareLos(los.from, los.to);
    repaint();
  }
  /** Another player's shared thread. */
  public void losFrom(String who, Hex from, Hex to) {
    String k = who == null ? "" : who;
    losShared.remove(k);
    if (from != null && to != null) { losShared.put(k, new LosThread<>(from, to, true, k)); losTimer.start(); }
    repaint();
  }
  void paintLosThreads(Graphics2D g) {
    long now = System.currentTimeMillis();
    for (LosThread<Hex> t : losShared.values()) paintLosThread(g, t, Math.min(1f, (LosThread.SHOWN_MS - (now - t.at)) / 1500f));
    if (los != null) paintLosThread(g, los, 1f);
  }
  void paintLosThread(Graphics2D g, LosThread<Hex> t, float alpha) {
    Game gm = g(); if (gm == null || t.from == null) return;
    Point2D a = centre(t.from), b = t.to == null ? null : centre(t.to);
    Set<Hex> bl = t.to == null ? null : gm.losBlockers(t.from, t.to);
    List<Shape> shapes = new ArrayList<>(); List<Point2D> crosses = new ArrayList<>();
    if (bl != null) for (Hex h : bl) {
      Point2D c0 = centre(h); shapes.add(hexPath(c0, R - 3));
      double dx = b.getX() - a.getX(), dy = b.getY() - a.getY(), u = ((c0.getX() - a.getX()) * dx + (c0.getY() - a.getY()) * dy) / (dx * dx + dy * dy);
      crosses.add(new Point2D.Double(a.getX() + u * dx, a.getY() + u * dy));   // an x where the line crosses that hex, nearest its centre
    }
    // fortifications on the first hex (a camp, a rampart side, a wall) that face the far one (core standards; Mark, 20 Nov
    // 2026): the line dashed red, no key needed
    Boolean protect = t.to == null ? null : gm.fortificationsProtect(t.from, t.to);
    String label = null;
    if (t.to != null) {
      label = I18n.t(bl == null ? "ui.los.clear" : "ui.los.blocked", ccaue.engine.Board.distance(t.from, t.to));
      if (protect != null) label += "\n" + I18n.t(protect ? "ui.los.worksProtect" : "ui.los.worksNot");
      if (t.who != null) label = I18n.t("ui.los.from", t.who) + "\n" + label;
      else if (t.shared) label += "\n" + I18n.t("ui.los.shared");
    }
    LosThread.paint(g, a, b, bl != null, shapes, crosses, hexPath(a, R - 4), b == null ? null : hexPath(b, R - 4), Boolean.TRUE.equals(protect), label, R, alpha);
  }

  void paintRec(Graphics2D g) {
    g.setFont(new Font("SansSerif", Font.BOLD, 13)); FontMetrics fm = g.getFontMetrics();
    String t = I18n.t("ui.film.rec"); int w = fm.stringWidth(t) + 30;
    g.setColor(new Color(0, 0, 0, 150)); g.fillRoundRect(10, 10, w, 24, 12, 12);
    g.setColor(new Color(0xe53935)); g.fillOval(18, 16, 12, 12);
    g.setColor(Color.WHITE); g.drawString(t, 36, 10 + (24 + fm.getAscent() - fm.getDescent()) / 2);
  }
  /** The zoom buttons' left edge on screen: hover cards keep clear of them (as CCN UE). */
  int buttonsLeft() { Point p = new Point(zoomButton(0).x - 6, 0); SwingUtilities.convertPointToScreen(p, this); return p.x; }
  Rectangle zoomButton(int i) { return new Rectangle(getWidth() - 40, 10 + i * 36, 30, 30); }
  /** The battlefields made (the module tutorial points at the one showing, the front one first; as CCN UE). */
  static final Map<BoardCanvas, Boolean> SHOWN = new WeakHashMap<>();
  static {
    // the module tutorial's anchors (core Coach): the map buttons down the battlefield's right edge, and the battlefield
    String[] names = { "zoomIn", "zoomOut", "fit", "window", "los" };
    for (int k = 0; k < names.length; k++) { final int i = k; ccue.ui.Coach.region("map." + names[k], () -> onScreenPart(b -> b.zoomButton(i))); }
    ccue.ui.Coach.region("map.board", () -> onScreenPart(b -> new Rectangle(0, 0, b.getWidth(), b.getHeight())));
  }
  static Rectangle onScreenPart(java.util.function.Function<BoardCanvas, Rectangle> part) {
    List<BoardCanvas> l; synchronized (SHOWN) { l = new ArrayList<>(SHOWN.keySet()); }
    BoardCanvas best = null;
    for (BoardCanvas b : l) if (b.isShowing() && (best == null || SwingUtilities.getWindowAncestor(b) != null && SwingUtilities.getWindowAncestor(b).isFocused())) best = b;
    if (best == null) return null;
    Rectangle r = part.apply(best); Point p = best.getLocationOnScreen(); r.translate(p.x, p.y); return r;
  }
  /** The board's buttons (core BoardButtons, as CCN UE): zoom in, out, whole battlefield, the battlefield's own window
   *  (or back), and a comment on the last action once there is one. */
  static final int LOS_BUTTON = 4, DICE_BUTTON = 5, COMMENT_BUTTON = 6, PHOTO_BUTTON = 7, VIDEO_BUTTON = 8;
  /** The photo button (Mark, 21 Nov 2026): below the map's buttons once the game has begun; greyed once this action's
   *  photo is taken. The video button under it once the game is over. */
  java.io.File photoFile() { return panel == null || c == null ? null : c.photoFile(); }
  boolean videoButton() { Game gm = g(); return panel != null && gm != null && gm.phase() == Game.Phase.OVER && photoFile() != null; }
  /** Zoom in, out, whole battlefield and the window (core BoardButtons); then the line of sight thread's eye (as CCN UE
   *  0.1.214), lit while it is on; then the comment button, below it. */
  void paintZoomButtons(Graphics2D g) {
    ccue.ui.BoardButtons.paint(g, getWidth(), ccue.ui.BattlefieldWindow.isOpen(), false);
    if (panel != null) {
      Rectangle r = zoomButton(LOS_BUTTON);
      g.setColor(losMode ? new Color(255, 214, 120, 235) : new Color(255, 250, 235, 215)); g.fillRoundRect(r.x, r.y, r.width, r.height, 8, 8);
      g.setColor(losMode ? new Color(0xb0402a) : new Color(0x8c7a52)); g.setStroke(new BasicStroke(losMode ? 2.2f : 1.5f)); g.drawRoundRect(r.x, r.y, r.width, r.height, 8, 8);
      LosThread.icon(g, r, losMode);
    }
    if (diceTrayButton()) {   // the dice tray in a window of its own, lit while it is open (core DiceTrayWindow, v0.125.0, from CCN)
      Rectangle r = zoomButton(DICE_BUTTON);   // core BoardButtons' face and dice (v0.138.0); CCA keeps the button in its own place
      ccue.ui.BoardButtons.lit(g, r, panel.diceTray.isOpen()); ccue.ui.BoardButtons.diceIcon(g, r);
    }
    if (commentButton()) {
      Rectangle r = zoomButton(COMMENT_BUTTON);
      g.setColor(new Color(255, 250, 235, 215)); g.fillRoundRect(r.x, r.y, r.width, r.height, 8, 8);
      g.setColor(new Color(0x8c7a52)); g.setStroke(new BasicStroke(1.5f)); g.drawRoundRect(r.x, r.y, r.width, r.height, 8, 8);
      ccue.ui.BoardButtons.commentIcon(g, r);
    }
    java.io.File pf = photoFile();
    if (pf != null) {
      boolean taken = pf.exists();
      Rectangle r = zoomButton(PHOTO_BUTTON);
      g.setColor(new Color(255, 250, 235, taken ? 120 : 215)); g.fillRoundRect(r.x, r.y, r.width, r.height, 8, 8);
      Color ink = taken ? new Color(170, 160, 140) : new Color(0x4a3a1a);
      g.setColor(taken ? new Color(190, 180, 160) : new Color(0x8c7a52)); g.setStroke(new BasicStroke(1.5f)); g.drawRoundRect(r.x, r.y, r.width, r.height, 8, 8);
      g.setColor(ink);   // a camera
      g.fillRoundRect(r.x + 5, r.y + 10, 20, 13, 4, 4); g.fillRect(r.x + 11, r.y + 7, 8, 4);
      g.setColor(taken ? new Color(235, 230, 220) : new Color(255, 250, 235)); g.fillOval(r.x + 10, r.y + 12, 10, 10);
      g.setColor(ink); g.fillOval(r.x + 12, r.y + 14, 6, 6);
      if (pf.getName().endsWith(" end.jpg")) { g.setFont(new Font("SansSerif", Font.BOLD, 8)); g.setColor(new Color(0xb0402a)); g.drawString("END", r.x + 8, r.y + 30); }
    }
    if (videoButton()) {
      Rectangle r = zoomButton(VIDEO_BUTTON);
      g.setColor(new Color(255, 250, 235, 215)); g.fillRoundRect(r.x, r.y, r.width, r.height, 8, 8);
      g.setColor(new Color(0x8c7a52)); g.setStroke(new BasicStroke(1.5f)); g.drawRoundRect(r.x, r.y, r.width, r.height, 8, 8);
      g.setColor(new Color(0x4a3a1a)); g.fillRoundRect(r.x + 4, r.y + 9, 15, 12, 3, 3);   // a film camera
      g.fillPolygon(new int[] { r.x + 19, r.x + 26, r.x + 26 }, new int[] { r.y + 15, r.y + 10, r.y + 20 }, 3);
    }
  }
  /** A brief explanation of the map button under the point, null for none (Mark, 22 Nov 2026: "brief explanatory tooltips
   *  on the map buttons", then "may as well put a brief tooltip on the +/-"). */
  String buttonTip(Point pt) {
    if (zoomButton(0).contains(pt)) return I18n.t("ui.mapTip.zoomIn");
    if (zoomButton(1).contains(pt)) return I18n.t("ui.mapTip.zoomOut");
    if (zoomButton(2).contains(pt)) return I18n.t("ui.mapTip.fit");
    if (zoomButton(3).contains(pt)) return I18n.t(ccue.ui.BattlefieldWindow.isOpen() ? "ui.mapTip.windowBack" : "ui.mapTip.window");
    if (panel != null && zoomButton(LOS_BUTTON).contains(pt)) return I18n.t(losMode ? "ui.mapTip.losOff" : "ui.mapTip.los");
    if (commentButton() && zoomButton(COMMENT_BUTTON).contains(pt)) return I18n.t("ui.mapTip.comment");
    java.io.File pf = photoFile();
    if (pf != null && zoomButton(PHOTO_BUTTON).contains(pt)) return I18n.t(pf.exists() ? "ui.mapTip.photoTaken" : "ui.mapTip.photo");
    if (videoButton() && zoomButton(VIDEO_BUTTON).contains(pt)) return I18n.t("ui.mapTip.video");
    if (diceTrayButton() && zoomButton(DICE_BUTTON).contains(pt)) return I18n.t(panel.diceTray.isOpen() ? "ui.mapTip.diceTrayClose" : "ui.mapTip.diceTray");
    return null;
  }
  /** The dice tray window's button: in a game on its battlefield (not in a film). */
  boolean diceTrayButton() { return panel != null && !film && g() != null; }
  /** The comment button shows once the game has an action to comment on. */
  public boolean commentButton() { return GamePanel.comment != null && g() != null && g().historySize() > 0; }
  boolean zoomClick(Point pt) {
    int hit = ccue.ui.BoardButtons.hit(getWidth(), pt, false);
    if (hit == ccue.ui.BoardButtons.WINDOW && panel != null) { Magnifier.hide(); panel.toggleBattleWindow(); return true; }
    if (panel != null && zoomButton(LOS_BUTTON).contains(pt)) { Magnifier.hide(); setLosMode(!losMode); if (losMode) ccue.ui.Coach.signal("map.los"); return true; }
    if (zoomButton(PHOTO_BUTTON).contains(pt) && photoFile() != null) { Magnifier.hide(); java.io.File f = photoFile(); if (f.exists()) panel.note(I18n.t("ui.photo.taken", f.getName())); else c.takePhoto(); return true; }
    if (videoButton() && zoomButton(VIDEO_BUTTON).contains(pt)) { Magnifier.hide(); SwingUtilities.invokeLater(c::videoOfGame); return true; }
    if (commentButton() && zoomButton(COMMENT_BUTTON).contains(pt)) { Magnifier.hide(); SwingUtilities.invokeLater(GamePanel.comment); return true; }
    if (diceTrayButton() && zoomButton(DICE_BUTTON).contains(pt)) { Magnifier.hide(); panel.diceTray.toggle(); repaint(); return true; }
    for (int i = 0; i < 3; i++) if (zoomButton(i).contains(pt)) closeUpCancel();
    for (int i = 0; i < 3; i++) if (zoomButton(i).contains(pt)) {
      if (i == 2) { userZoom = 1; panX = panY = 0; }
      else {
        double old = scale, z = Math.max(1, Math.min(4, userZoom * (i == 0 ? 1.25 : 0.8)));
        double cx = getWidth() / 2.0, cy = getHeight() / 2.0; Point2D b0 = toBoard(cx, cy);
        userZoom = z; layoutView(); Point2D s0 = toScreen(b0.getX(), b0.getY()); panX += cx - s0.getX(); panY += cy - s0.getY();
      }
      layoutView(); Magnifier.hide(); repaint();
      ccue.ui.Coach.signal(i == 0 ? "map.zoomIn" : i == 1 ? "map.zoomOut" : "map.fit");   // the module tutorial
      return true;
    }
    return false;
  }

  // ---------------------------------------------------------------- painting

  /** What the open hover card shows (the unit as the board shows it); a card open while the blocks come off is redrawn in
   *  place (Mark, 25 Nov 2026: "So the card will update in place, once the dice roll? great!"). */
  String hoverShown;
  String hoverSig(Game gm, Hex h) {
    if (gm == null || h == null) return "";
    Piece u = shownUnitAt(gm, h), l = gm.leaderAt(h);
    return (u == null ? "-" : u.id + ":" + u.blocks) + "/" + (l == null ? "-" : l.id + (l.gone ? "x" : ""));
  }
  void refreshHoverCard() {
    if (hover == null || hoverShown == null || !Objects.equals(Magnifier.key(), hover)) return;
    if (!hoverSig(g(), hover).equals(hoverShown)) { hoverShown = null; SwingUtilities.invokeLater(this::showHover); }
  }
  /** The film paints the balloons itself, over its own headlines and cards (paintBalloonLayer). */
  boolean balloonsLater;
  /** The balloons on the top layer, over everything else on the battlefield (Mark, 25 Nov 2026: "the balloon picture and
   *  caption needs to be on the top layer - over anything else"): after the board, its cards, aids and child windows. */
  @Override public void paint(Graphics g0) {
    super.paint(g0);
    if (!balloonsLater && g() != null) paintBalloonLayer(g0);
  }
  /** The combat balloons with their captions, then the dice on top of them; g0 in this component's own coordinates. */
  /** A film's popups again, over whatever the film has drawn on the battlefield since (its left column over a zoomed
   *  battlefield): the close-up vignette, the action's dice and their label, the combat window, forced-retreat and segue legends, the notes and
   *  the First Strike card. A popup is always on top of what is there already (Mark, 3 Dec 2026: "a popup is placed
   *  underneath another board element (the commander/side status on the left) - which is strictly not allowed. popups on
   *  top!!! of what is there already"; core film standard). g0: as the canvas was printed; the caller clips it to what
   *  it covered. Painting is idempotent at one film time (the dice's landing places and times are kept once set). */
  public void paintFilmPopups(Graphics g0) {
    if (g() == null || tilting()) return;
    if (vignette()) {   // the close-up over the map is a popup too
      Graphics2D vg = (Graphics2D) g0.create();
      vg.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
      camera.paintVignette(vg, this::paintScene); vg.dispose();
    }
    Graphics2D g = (Graphics2D) g0.create();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
    g.translate(ox, oy); g.scale(scale, scale);
    paintForced(g);
    if (film && !inBalloon) paintSegueLegends(g);
    if (!balloonOn()) paintCombatWindow(g);
    g.dispose();
    Graphics2D sg = (Graphics2D) g0.create();
    sg.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    sg.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    paintFirstStrike(sg);
    paintNotes(sg);
    sg.dispose();
  }
  public void paintBalloonLayer(Graphics g0) {
    if (!balloonOn() || vignette()) return;
    Graphics2D bg = (Graphics2D) g0.create(); paintBalloons(bg); bg.dispose();
    Graphics2D lg = (Graphics2D) g0.create();   // the escape legends over the balloons, so they can always be read
    lg.translate(ox, oy); lg.scale(scale, scale); legendsOverBalloons = true;
    try { paintEscLegends(lg); } finally { legendsOverBalloons = false; lg.dispose(); }
    Graphics2D dg = (Graphics2D) g0.create();
    dg.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    dg.translate(ox, oy); dg.scale(scale, scale); paintCombatWindow(dg); dg.dispose();
  }
  /** A log slip's hexes, marked in the film (Mark, 30 Nov 2026: "the rule seems to have been broken 'off screen' - so make
   *  sure to pan to the event and highlight it immediately"): [0] where its move began, [1] where the players'
   *  log has it. Null: none. */
  Hex[] slipHexes; long slipAt;
  /** The film goes straight to a log slip: the map zooms in on both its hexes (whatever the close-up option) and marks them. */
  void slipFocus(Hex from, Hex to) {
    slipHexes = new Hex[] { from, to }; slipAt = Clock.now();
    if (tilting() || getWidth() <= 0 || getHeight() <= 0 || from == null || to == null) return;
    if (balloonOn()) return;
    if (!camera.active()) { camera.mode = ccue.ui.CloseUpCamera.Mode.ZOOM; camera.crowd = this::crowdIn; }
    if (camera.mode != ccue.ui.CloseUpCamera.Mode.ZOOM) return;
    zoomOn(centre(from), centre(to));
  }
  /** The slip's marks: a red ring on each hex, pulsing as it comes in, and a dashed red arrow from the rules' hex to the log's. */
  void paintSlip(Graphics2D g) {
    if (slipHexes == null) return;
    double t = Math.max(0, (Clock.now() - slipAt) / 1000.0), a = Math.min(1, t / 0.4);
    double pulse = 1 + 0.12 * Math.max(0, 1 - t / 2.4) * Math.sin(t * 9);
    Graphics2D sg = (Graphics2D) g.create();
    sg.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    Color red = new Color(0xc0, 0x14, 0x1a, (int) (235 * a));
    for (int k = 0; k < 2; k++) {
      if (slipHexes[k] == null) continue;
      Point2D c = centre(slipHexes[k]);
      sg.setColor(new Color(255, 255, 255, (int) (150 * a))); sg.setStroke(new BasicStroke((float) (R * 0.16)));
      sg.draw(hexPath(c, R * 0.93 * pulse));
      sg.setColor(red); sg.setStroke(new BasicStroke((float) (R * 0.09)));
      sg.draw(hexPath(c, R * 0.93 * pulse));
    }
    if (slipHexes[0] != null && slipHexes[1] != null) {
      Point2D p = centre(slipHexes[0]), q = centre(slipHexes[1]);
      double dx = q.getX() - p.getX(), dy = q.getY() - p.getY(), len = Math.hypot(dx, dy);
      if (len > 1) {
        double ux = dx / len, uy = dy / len, s0 = R * 0.55, s1 = len - R * 0.6;
        sg.setColor(red); sg.setStroke(new BasicStroke((float) (R * 0.07), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 10f, new float[] { (float) (R * 0.2), (float) (R * 0.14) }, 0f));
        sg.draw(new java.awt.geom.Line2D.Double(p.getX() + ux * s0, p.getY() + uy * s0, p.getX() + ux * s1, p.getY() + uy * s1));
        double hx = p.getX() + ux * (s1 + R * 0.05), hy = p.getY() + uy * (s1 + R * 0.05), w = R * 0.22;
        Path2D head = new Path2D.Double(); head.moveTo(hx + ux * w, hy + uy * w); head.lineTo(hx - uy * w * 0.8, hy + ux * w * 0.8); head.lineTo(hx + uy * w * 0.8, hy - ux * w * 0.8); head.closePath();
        sg.setStroke(new BasicStroke(1f)); sg.fill(head);
      }
    }
    sg.dispose();
  }
  /** Run after each paint (the choice bubble follows a zoom or a pan). */
  Runnable afterPaint;
  @Override protected void paintComponent(Graphics g0) {
    { double ps = ((Graphics2D) g0).getTransform().getScaleX(); if (ps > 0 && Math.abs(ps - paintScale) > 1e-9) { paintScale = ps; layoutView(); } }
    // light graphics (core v0.97.0 GraphicsPower): real frames while something moves, never in the 3D view, and only frames
    // that reused the board picture: a frame that drew the whole board again (a zoom step of the close-up, a board too big
    // for the picture) is not a sign of a slow computer (Mark, 18 Dec 2026: his 8-core iMac had been judged slow in CCN)
    boolean timed = !film && panel != null && busy() && !tilting();
    long t0 = timed ? System.nanoTime() : 0; int full0 = boardLayer.fullDrawings();
    try { paintComponent0(g0); if (afterPaint != null) afterPaint.run(); } finally { if (timed && boardLayer.fullDrawings() == full0) ccue.ui.GraphicsPower.frame(System.nanoTime() - t0); }
  }
  void paintComponent0(Graphics g0) {
    refreshHoverCard();
    Graphics2D g = (Graphics2D) g0.create();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
    g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
    g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    g.setColor(FRAME); g.fillRect(0, 0, getWidth(), getHeight());
    if (g() == null) { g.dispose(); return; }
    trackTurn();
    layoutView();
    g.translate(ox, oy); g.scale(scale, scale);
    hit.clear();
    try { hitBase = ((Graphics2D) g0).getTransform().createInverse(); } catch (java.awt.geom.NoninvertibleTransformException ex) { hitBase = null; }
    try { if (tilting()) paintTilted(g); else paintFlat(g); } finally { hitBase = null; }
    g.dispose();
    if (vignette()) {   // the close-up as a vignette over the map, the dice on top of it (core v0.34.0)
      Graphics2D vg = (Graphics2D) g0.create();
      vg.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
      camera.paintVignette(vg, this::paintScene); vg.dispose();
      Graphics2D dg = (Graphics2D) g0.create();
      dg.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      dg.translate(ox, oy); dg.scale(scale, scale); paintCombatWindow(dg); dg.dispose();
    }
    Graphics2D sg = (Graphics2D) g0.create();   // pinned aids at screen scale, always readable
    sg.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    paintShelf(sg);
    if (film) paintScope(sg);
    paintFirstStrike(sg);
    if (g() != null) for (Side sd : Side.values()) { Map<Character, String> seats = seatsOf(sd); if (!seats.isEmpty()) paintSeatScrolls(sg, sd, seats); }
    paintAids(sg);
    paintNotes(sg);
    if ((manualDrag != null || ruleDrag != null && ruleDragMoved) && manualDragAt != null && g() != null) {   // #32: the piece being dragged, under the pointer
      Piece p = g().piece(manualDrag != null ? manualDrag : ruleDrag); int r = (int) Math.max(14, 26 * scale);
      sg.setColor(new Color(255, 215, 90, 150)); sg.fillOval(manualDragAt.x - r, manualDragAt.y - r, 2 * r, 2 * r);
      sg.setColor(Color.BLACK); sg.setStroke(new BasicStroke(2f)); sg.drawOval(manualDragAt.x - r, manualDragAt.y - r, 2 * r, 2 * r);
      sg.setFont(new Font("SansSerif", Font.BOLD, 11)); String t = I18n.piece(g(), p); sg.drawString(t, manualDragAt.x - sg.getFontMetrics().stringWidth(t) / 2, manualDragAt.y + r + 13);
    }
    rulesStrip = null; if (panel != null && !film && g().anyManual()) paintRulesOff(sg);   // the mode shown: Manual (Rules OFF)
    if (panel != null && !film && !isPaintingForPrint()) paintZoomButtons(sg);   // not in a photo either   // not on the scenario browser's preview
    if (panel != null && !film && c.recorder() != null && c.recorder().recording()) paintRec(sg);
    sg.dispose();
  }

  /** The battlefield seen from above (g in board units). */
  void paintFlat(Graphics2D g) {
    boardLayer.paint(g, -R, -R, boardW() + R, boardH() + R, layerKey(), this::paintBoard);   // drawn once, reused each frame
    paintHighlights(g);
    paintCoords(g);
    paintStates(g);
    if (ViewOptions.on(Opt.ARROWS)) paintCameFrom(g);
    paintPieces(g);
    if (ViewOptions.on(Opt.MOVE_SIGNS)) paintMoveSigns(g);
    if (film && !inBalloon) paintSegue(g);
    if (film && !inBalloon) paintSlip(g);
    emitDust(); if (figures()) paintDust(g);   // on the map in the figures view; in the blocks view only in the close-up's pictures
    paintLosses(g);
    paintLabels(g);
    paintSiege(g);
    if (ViewOptions.on(Opt.EDGE_BANNERS)) paintEdgeBanners(g);
    paintStillToMove(g);
    paintForced(g);
    paintHoldMark(g);
    if (ViewOptions.on(Opt.DICE_PREVIEW)) paintTargetsInfo(g);
    for (CombatAnim a : anims) a.paint(g, R);
    if (film && !inBalloon) paintSegueLegends(g);
    if (!vignette() && !balloonOn()) paintCombatWindow(g);
    if (panel != null && !film && panel.c.landCards()) { landing.update(g()); landing.paint(g, g()); }
    if (panel != null && !film) paintLosThreads(g);   // last: the line of sight on top (core standard, Mark 17 Dec 2026)
  }

  // ---------------------------------------------------------------- the tilted battlefield (core v0.47.0 TiltView)

  /** The tilted view's camera and board pictures. */
  final TiltView tilt = new TiltView();
  /** Drawing tilted now: the option is on, in a game window (never the scenario browser's preview, a setup sheet, a film
   *  or a close-up's picture). */
  boolean tilting() { return g() != null && ViewOptions.tiltView() && (tiltPreview || panel != null && !film && !inVignette && !inBalloon && ViewOptions.on(Opt.TILT)); }
  /** A scenario browser preview drawn tilted (its own choice, whatever the battlefield's setting; Mark, 25 Nov 2026, as CCN UE). */
  boolean tiltPreview;
  /** A shape in board units as it lies on this canvas (projected onto the tilted board when tilted). */
  java.awt.Shape onScreen(java.awt.Shape s) {
    if (!tilting()) { java.awt.geom.AffineTransform t = new java.awt.geom.AffineTransform(); t.translate(ox, oy); t.scale(scale, scale); return t.createTransformedShape(s); }
    java.awt.geom.Path2D.Double p = new java.awt.geom.Path2D.Double(); double[] c = new double[6];
    for (java.awt.geom.PathIterator it = s.getPathIterator(null, 0.4); !it.isDone(); it.next()) {
      int k = it.currentSegment(c);
      if (k == java.awt.geom.PathIterator.SEG_CLOSE) { p.closePath(); continue; }
      Point2D q = toScreen(c[0], c[1]);
      if (k == java.awt.geom.PathIterator.SEG_MOVETO) p.moveTo(q.getX(), q.getY()); else p.lineTo(q.getX(), q.getY());
    }
    return p;
  }
  /** Graphics in board units over this canvas's picture (g in its pixels): lying on the tilted board when tilted. */
  public Graphics2D boardGraphics(Graphics2D g) {
    Graphics2D g2 = (Graphics2D) g.create(); g2.translate(ox, oy); g2.scale(scale, scale);
    if (!tilting()) return g2;
    tiltSetup(); return new ccue.ui.ProjectingGraphics(g2, tilt, ccue.ui.ProjectingGraphics.Mode.PLANE);
  }
  /** The width and height that the view fits to the window: the board's, or the tilted board's. */
  double viewW() { if (!tilting()) return boardW(); tiltSetup(); return tilt.width(); }
  double viewH() { if (!tilting()) return boardH(); tiltSetup(); return tilt.height(); }
  void tiltSetup() { tilt.setup(boardW(), boardH(), R * 1.3, R); }
  /** A point on this canvas, in board units (on the board's plane when tilted). */
  Point2D toBoard(double sx, double sy) {
    double x = (sx - ox) / scale, y = (sy - oy) / scale;
    if (!tilting()) return new Point2D.Double(x, y);
    tiltSetup(); return tilt.toBoard(x, y);
  }
  /** A point in board units, on this canvas. */
  Point2D toScreen(double bx, double by) {
    if (tilting()) { tiltSetup(); Point2D t = tilt.toTilt(bx, by); bx = t.getX(); by = t.getY(); }
    return new Point2D.Double(ox + bx * scale, oy + by * scale);
  }
  /** How many screen pixels one board unit is at this board point (R * this is a hex's radius there). */
  double scaleAt(Point2D b) { if (!tilting()) return scale; tiltSetup(); return scale * tilt.scaleAt(b.getX(), b.getY()); }
  /** A click, in board units, on the upright pieces drawn at board point a (the inverse of what paintPieces draws). */
  Point2D toBoardUpright(double sx, double sy, Point2D a) {
    if (!tilting()) return toBoard(sx, sy);
    tiltSetup(); return tilt.toBoardUpright((sx - ox) / scale, (sy - oy) / scale, a);
  }
  /** A screen point is on this box (board units), as drawn: lying on the board when flat, standing up at its centre when
   *  tilted (the combat window, the cards landed on the battlefield, the leader's die: ProjectingGraphics.Mode.UPRIGHT). */
  boolean hitsUpright(Rectangle2D r, double sx, double sy) {
    if (r == null) return false;
    return r.contains(toBoardUpright(sx, sy, new Point2D.Double(r.getCenterX(), r.getCenterY())));
  }
  /** The part of the battlefield seen in this screen box, in board units (tilted: the box round it). */
  Rectangle2D visibleBoard(double sx0, double sy0, double sx1, double sy1) {
    double x0 = Double.MAX_VALUE, y0 = Double.MAX_VALUE, x1 = -Double.MAX_VALUE, y1 = -Double.MAX_VALUE;
    for (double[] c : new double[][] { { sx0, sy0 }, { sx1, sy0 }, { sx1, sy1 }, { sx0, sy1 } }) {
      Point2D b = toBoard(c[0], c[1]);
      x0 = Math.min(x0, b.getX()); y0 = Math.min(y0, b.getY()); x1 = Math.max(x1, b.getX()); y1 = Math.max(y1, b.getY());
    }
    if (tilting() && toScreen(boardW() / 2, 0).getY() >= sy0) y0 = Math.min(y0, 0);   // the far edge in view: the screen's top lies beyond it
    x0 = Math.max(x0, -R); y0 = Math.max(y0, -R); x1 = Math.min(x1, boardW() + R); y1 = Math.min(y1, boardH() + R);
    return new Rectangle2D.Double(x0, y0, Math.max(0, x1 - x0), Math.max(0, y1 - y0));
  }
  /**
   * The battlefield tilted (Mark, 25 Nov 2026, as CCN UE 0.1.250): g is in tilt units. The board picture comes warped
   * from TiltView; what lies on the board is drawn through a PLANE ProjectingGraphics; the pieces stand up (paintPieces,
   * each hex upright at its own place and size); what is held up to the player (signs, dice, the combat window, the cards
   * landed, animations) is drawn UPRIGHT.
   */
  void paintTilted(Graphics2D g) {
    tiltSetup();
    Rectangle2D view = new Rectangle2D.Double(-ox / scale, -oy / scale, getWidth() / scale, getHeight() / scale);
    tilt.paintBoard(g, layerKey(), this::paintBoard, -R, -R, boardW() + R, boardH() + R, view, this::repaint);
    ProjectingGraphics pg = new ProjectingGraphics((Graphics2D) g.create(), tilt, ProjectingGraphics.Mode.PLANE);
    try {
      paintHighlights(pg);
      paintCoords(pg);
      paintStates(pg);
      if (ViewOptions.on(Opt.ARROWS)) paintCameFrom(pg);
      paintLabels(pg);
      paintSiege(pg);
      if (ViewOptions.on(Opt.EDGE_BANNERS)) paintEdgeBanners(pg);
      paintStillToMove(pg);
    } finally { pg.dispose(); }
    paintPieces(g);   // each hex upright (see paintPieces)
    ProjectingGraphics ug = new ProjectingGraphics((Graphics2D) g.create(), tilt, ProjectingGraphics.Mode.UPRIGHT);
    ProjectingGraphics fg = new ProjectingGraphics((Graphics2D) g.create(), tilt, ProjectingGraphics.Mode.PLANE);
    try {   // over the pieces, lying on the board: the hold outline and a forced retreat; their labels upright (before 0.1.419
            // the tilted view drew neither the retreat labels nor the forced retreat, and the hold outline upright)
      paintHoldMark(fg);
      paintForced(fg, ug);
    } finally { fg.dispose(); }
    try {
      if (ViewOptions.on(Opt.MOVE_SIGNS)) paintMoveSigns(ug);
      emitDust(); if (figures()) paintDust(ug);
      paintLosses(ug);
      if (ViewOptions.on(Opt.DICE_PREVIEW)) paintTargetsInfo(ug);
      for (CombatAnim a : anims) a.paint(ug, R);
      paintCombatWindow(ug);
      if (panel == null || panel.c.landCards()) { landing.update(g()); landing.paint(ug, g()); }
    } finally { ug.dispose(); }
    if (panel != null && !film) {   // uppermost, lying on the board: the blocks standing in front never hide it (core standard "The line of sight on top", Mark 17 Dec 2026)
      ProjectingGraphics lg = new ProjectingGraphics((Graphics2D) g.create(), tilt, ProjectingGraphics.Mode.PLANE);
      try { paintLosThreads(lg); } finally { lg.dispose(); }
    }
  }

  void trackTurn() {
    Game gm = g();
    boolean other = gm != gameSeen, started = keyBeforeStart && gm.historySize() > 0;
    if (other || started) {
      List<String> h = gm.historySize() > 0 ? gm.encodedHistory() : Collections.emptyList();
      String k = gm.scenario.code + "|" + gm.scenario.name + "|" + (h.isEmpty() ? "" : h.get(0));
      if (other && !k.equals(gameKey)) turnSeen = Integer.MIN_VALUE;   // another game: afresh (the same game rebuilt keeps them)
      gameSeen = gm; gameKey = k; keyBeforeStart = h.isEmpty();
    }
    if (gm.turn() != turnSeen) {
      turnSeen = gm.turn(); turnStart.clear();
      for (Piece p : gm.pieces()) if (!p.gone && p.hex != null) turnStart.put(p.id, p.hex);
      selected = null;
    }
  }

  Color sideColor(Side s) {
    Game gm = g();
    if (gm == null) return s == Side.BOTTOM ? new Color(0x77777a) : new Color(0x7a4f33);
    return colour(gm.scenario.colour.get(s));
  }

  /** The players in this side's seats at the table, by seat letter (O the army or its Overall Commander, L C R F). */
  Map<Character, String> seatsOf(Side sd) {
    Map<Character, String> m = new LinkedHashMap<>();
    // a film names the players too, from the log's seat record (Mark, 27 Nov 2026: "players can't tell who is who")
    Map<String, String> holders = film ? GameFilm.SEATS : c == null ? Collections.<String, String>emptyMap() : c.seatHolders();
    String base = sd == Side.TOP ? ScenarioBrowser.TOP : ScenarioBrowser.BOTTOM;
    for (Map.Entry<String, String> e : holders.entrySet()) if (base.equals(ScenarioBrowser.baseOf(e.getKey()))) m.put(ScenarioBrowser.seatOf(e.getKey()), e.getValue());
    return m;
  }
  /** A player's own colour: their side's, varied by seat (PlayerColours; Mark, 21 Nov 2026). */
  Color seatColour(Side sd, char pos) { return PlayerColours.of(sideColor(sd), Math.max(0, ScenarioBrowser.SEAT_POS.indexOf(pos))); }
  /** The side's band with its players' names in scrolls (Mark, 21 Nov 2026), at screen size so they read at any zoom: a
   *  Field General's over the middle of their section, the army's or Overall Commander's at the band's far end (the army's
   *  name at the near end). Screen coordinates. */
  void paintSeatScrolls(Graphics2D sg, Side sd, Map<Character, String> seats) {
    boolean top = (sd == Side.TOP) != flipped;
    double by = top ? 0 : boardH() - BAND, cy = toScreen(0, by + BAND / 2).getY(), h = 20;
    if (top && cy - h / 2 < 2) cy = h / 2 + 2;
    double left = toScreen(0, by + BAND / 2).getX(), right = Math.min(toScreen(boardW(), by + BAND / 2).getX(), zoomButton(0).x - 6);
    // no army name: the top bar already names each army and its commander (Mark, 23 Nov 2026); the army's or Overall
    // Commander's scroll first, at the band's near end
    double armyEnd = Math.max(left, 0) + 8;
    String cic = seats.get('O');
    if (cic != null) { double w = NameScroll.width(sg, cic, h, 160); NameScroll.paint(sg, cic, seatColour(sd, 'O'), armyEnd + w / 2, cy, h, 160); armyEnd += w + 10; }
    for (Map.Entry<Character, String> e : seats.entrySet()) {
      char p = e.getKey(); Color col = seatColour(sd, p);
      if (p == 'O') continue;
      for (Flank f : p == 'F' ? new Flank[] { Flank.LEFT, Flank.RIGHT } : new Flank[] { Flank.values()["LCR".indexOf(p)] }) {
        double[] r = sectionRange(sectionFor(f, sd), by + BAND / 2);
        double cx = (r[0] + r[1]) / 2, w = Math.min(220, Math.max(70, (r[1] - r[0]) * 0.8));
        if (cx - w / 2 < armyEnd) cx = armyEnd + w / 2;
        if (cx + w / 2 > right) cx = right - w / 2;
        NameScroll.paint(sg, e.getValue(), col, cx, cy, h, w);
      }
    }
  }

  /** The board as {@link #paintBoard} draws it, kept as a picture between frames (Mark, 24 Nov 2026: the biggest win). */
  final BoardLayer boardLayer = new BoardLayer();
  /** Everything {@link #paintBoard} reads that can change: the picture is redrawn when this does. */
  Object layerKey() {
    Game gm = g(); Board b = gm.board;
    long sig = 1;
    for (Hex h : b.allHexes())
      sig = sig * 31 + (b.terrain(h).ordinal() << 4 | (gm.captured(h) ? 1 : 0) | (gm.dug(h) ? 2 : 0) | (gm.wall(h) ? 4 : 0) | (b.hasRamparts(h) ? 8 : 0));
    return Arrays.asList(gm, b, gm.scenario, sig, flipped, boardArt(), gm.option("HEDGES"), boardW(), boardH(),
        sideColor(Side.TOP).getRGB(), sideColor(Side.BOTTOM).getRGB(), I18n.side(gm, Side.TOP), I18n.side(gm, Side.BOTTOM), ViewOptions.on(Opt.EDGE_BANNERS));
  }
  void paintBoard(Graphics2D g) {
    Game gm = g(); Board b = gm.board;
    if (b.sideways()) {   // ML03-ML05: the baselines are the side edges; each band names both armies at their own ends
      for (int i = 0; i < 2; i++) {
        double y = i == 0 ? 0 : boardH() - BAND;
        g.setColor(new Color(0x3a3a3a)); g.fill(new Rectangle2D.Double(0, y, boardW(), BAND));
        g.setFont(new Font("Serif", Font.BOLD, 19)); FontMetrics fm = g.getFontMetrics();
        for (Side sd : Side.values()) {
          boolean left = (b.edge(sd) == 'W') != flipped;
          String name = left ? "\u25C0 " + I18n.side(gm, sd).toUpperCase(Locale.ROOT) : I18n.side(gm, sd).toUpperCase(Locale.ROOT) + " \u25B6";
          double w = fm.stringWidth(name) + 20, x = left ? 8 : boardW() - 8 - w;
          g.setColor(sideColor(sd)); g.fill(new RoundRectangle2D.Double(x, y + 4, w, BAND - 8, 10, 10));
          g.setColor(new Color(255, 255, 255, 235)); g.drawString(name, (float) (x + 10), (float) (y + BAND / 2 + 7));
        }
      }
    } else
    for (Side sd : Side.values()) {   // side bands, named for the army whose baseline they border
      boolean top = (sd == Side.TOP) != flipped;
      double y = top ? 0 : boardH() - BAND;
      // the army's name on its baseline's band in its colour (core EdgeBands, v0.127.0: "Army names on the board's edges",
      // from Medieval, for every module; it replaces "No side-name bands"); the commander stays on the top bar only (Mark,
      // 23 Nov 2026); the players' scrolls are drawn along it at screen size (paintSeatScrolls)
      if (!ViewOptions.on(Opt.EDGE_BANNERS)) ccue.ui.EdgeBands.band(g, new Rectangle2D.Double(0, y, boardW(), BAND), I18n.side(gm, sd), sideColor(sd));
      else {   // the banners lie along this edge: the band in the army's colour, its name on a plate at the left end (core EdgeBands.plate)
        Color c = sideColor(sd); g.setColor(c); g.fill(new Rectangle2D.Double(0, y, boardW(), BAND));
        ccue.ui.EdgeBands.plate(g, 8, y + BAND / 2, BAND * 0.8, I18n.side(gm, sd), c, false);
      }
    }
    BufferedImage art = boardArt();
    if (art != null) {
      AffineTransform at = new AffineTransform();
      if (flipped) { at.translate(boardW(), boardH() - BAND); at.rotate(Math.PI); } else at.translate(0, BAND);
      at.scale(artW() * S / art.getWidth(), artH() * S / art.getHeight());
      g.drawImage(art, at, null);
    } else {
      g.setColor(new Color(0xd8c48a)); g.fill(new Rectangle2D.Double(0, BAND, boardW(), artH() * S));
      g.setColor(new Color(0x8a7a50)); g.setStroke(new BasicStroke(1.5f));
      for (Hex h : b.allHexes()) g.draw(hexPath(centre(h), R));
    }
    paintTerrainTiles(g);
  }
  /** The battlefield's terrain tiles, rivers, bridges, ramparts and hedges, over the board art (the GMT sheet draws them
   *  on white hexes, core SheetMap). */
  void paintTerrainTiles(Graphics2D g) {
    Game gm = g(); Board b = gm.board;
    Scenario sc = gm.scenario;
    for (Hex h : b.allHexes()) {
      Terrain t = b.terrain(h);
      String[] rt = sc.riverTiles.get(h);
      if (rt != null) tile(g, h, rt[0] + ".png", Integer.parseInt(rt[1]));
      else if (t == Terrain.WATER) tile(g, h, "water.png", 0);
      boolean taken = gm.captured(h);   // X41: a captured hex loses its drawn look (the camp flips to a hill)
      String base = tileFor(gm.dug(h) ? Terrain.CAMP : taken ? t : sc.lookAs.getOrDefault(h, t));   // X68: works dug in
      if (base != null && !(t == Terrain.LAAGER && base.equals("laager.png") && gm.laagerSide() != null && (flatBlocks() || oneView() || labelsView() || tiltBlocks()))) tile(g, h, base, 0);   // flat Blocks: the Wagon Laager is the base block, drawn with the hex's pieces
      if (t == Terrain.BRIDGE) tile(g, h, "bridge01-trasp.png", rt == null ? 0 : Integer.parseInt(rt[1]));
      String[] ot = sc.tiles.get(h);
      if (ot != null && !(taken && sc.lookAs.containsKey(h) && !ot[0].startsWith("rampart")) && (!ot[0].startsWith("rampart") || b.hasRamparts(h) || gm.wall(h) || (sc.lookAs.containsKey(h) && !taken))) tile(g, h, ot[0] + ".png", Integer.parseInt(ot[1]));   // a torn-down rampart is gone (223)
      else if (b.hasRamparts(h)) paintRampartSides(g, h);
    }
    if (gm.option("HEDGES")) for (List<Hex> e : sc.hedgeList) paintHedge(g, e.get(0), e.get(1));   // X29: the hedges (optional rule)
  }
  /** The Victory Banners won, along each army's own edge (option EDGE_BANNERS; core EdgeBanners, v0.134.0, from CCN): in
   *  the margin between its home row of hexes and the table's edge, one in each notch after a hex; a unit or Leader won as
   *  its own block (its strength on it, with the sub-option), a banner without a piece as the army's banner. Each has a
   *  hover (edgeTips). */
  final List<Rectangle2D> edgeRects = new ArrayList<>(); final List<String> edgeTips = new ArrayList<>();
  void paintEdgeBanners(Graphics2D g) {
    edgeRects.clear(); edgeTips.clear(); edgeSides.clear();
    Game gm = g(); if (gm == null || gm.board.sideways()) return;
    double minY = Double.MAX_VALUE, maxY = -Double.MAX_VALUE;
    for (Hex h : gm.board.allHexes()) { double y = centre(h).getY(); minY = Math.min(minY, y); maxY = Math.max(maxY, y); }
    List<Double> topX = new ArrayList<>(), botX = new ArrayList<>();
    for (Hex h : gm.board.allHexes()) { Point2D c = centre(h); if (Math.abs(c.getY() - minY) < 1) topX.add(c.getX()); if (Math.abs(c.getY() - maxY) < 1) botX.add(c.getX()); }
    Collections.sort(topX); Collections.sort(botX);
    for (Side sd : Side.values()) {
      List<ccue.engine.Msg> log = gm.bannerLog(sd); List<int[]> info = gm.bannerInfo(sd);
      int held = panel == null ? 0 : panel.heldBanners(sd); if (held > 0) log = log.subList(0, Math.max(0, log.size() - held));   // still being won on the battlefield
      int have = Math.max(0, gm.banners(sd) - held), n = Math.max(have, log.size());
      if (n == 0) continue;
      boolean bottom = (sd == Side.BOTTOM) != flipped;
      List<Double> ax = bottom ? botX : topX; if (ax.size() < 2) continue;
      double apex = bottom ? maxY + R : minY - R, edge = bottom ? boardH() : 0;   // the hexes' outer tips (pointy-topped) and the table's edge
      ccue.ui.EdgeBanners.Layout lay = ccue.ui.EdgeBanners.layout(ax, apex, edge, Math.max(gm.bannersNeeded(sd), n), R); if (lay == null) continue;
      BufferedImage vb = bannerImage(gm, sd); Font bf = lay.badgeFont();
      for (int i = 0; i < n; i++) {
        ccue.engine.Msg m = i < log.size() ? log.get(i) : null; int[] in = i < info.size() ? info.get(i) : null;
        Piece p = m != null && "banner.piece".equals(m.key) && m.args.length > 0 && m.args[0] instanceof ccue.engine.Msg.P ? gm.piece(((ccue.engine.Msg.P) m.args[0]).id) : null;
        Rectangle2D r = lay.cell(i);
        BufferedImage im = p != null ? art(p) : vb;
        if (im != null) {
          double sc = Math.min(r.getWidth() / im.getWidth(), r.getHeight() / im.getHeight()) * (p == null ? 0.62 : 0.92);
          double w = im.getWidth() * sc, h = im.getHeight() * sc;
          Graphics2D gi = (Graphics2D) g.create(); gi.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
          gi.drawImage(im, (int) Math.round(r.getCenterX() - w / 2), (int) Math.round(r.getCenterY() - h / 2), (int) Math.round(w), (int) Math.round(h), null);
          if (p != null && !p.isLeader() && in != null && in[1] > 0 && ViewOptions.on(Opt.EDGE_BANNER_STRENGTH))   // the strength it had, as the view in use shows it (core v0.197.0)
            ccue.ui.BannerTrack.badge(gi, String.valueOf(in[1]), new Rectangle((int) Math.round(r.getCenterX() - w / 2), (int) Math.round(r.getCenterY() - h / 2), (int) Math.round(w), (int) Math.round(h)), bf, !ViewOptions.on(Opt.FIGURES));
          gi.dispose();
        }
        String under = in != null && in[0] > 0 ? " (" + I18n.t("ui.track.turn", (in[0] + 1) / 2) + ")" : "";
        edgeRects.add(r); edgeSides.add(sd);
        edgeTips.add((p == null ? (m != null ? I18n.r(gm, m) : I18n.t("ui.track.banner")) : p.isLeader() ? I18n.t("ui.track.leader", I18n.piece(gm, p)) : I18n.t("ui.track.unit", I18n.piece(gm, p), in == null ? 0 : in[1])) + under);
      }
    }
  }
  /** The sides of the banners along the edge, as painted (edgeRects' order). */
  final List<Side> edgeSides = new ArrayList<>();
  /** A click on a banner along the edge opens that side's Victory Banner track (core EdgeBanners.at, v0.138.0). */
  boolean edgeBannerClick(Point pt) {
    if (panel == null || !ViewOptions.on(Opt.EDGE_BANNERS) || edgeRects.isEmpty()) return false;
    Point2D b = toBoard(pt.getX(), pt.getY());
    int i = ccue.ui.EdgeBanners.at(edgeRects, b.getX(), b.getY());
    if (i < 0 || i >= edgeSides.size()) return false;
    Magnifier.hide(); BannerTrack.toggle(this, panel, edgeSides.get(i)); return true;
  }
  /** An objective hex's hover (option OBJECTIVE_HOVER; core standard "Hover: Full, Summary or None, and objective
   *  hovers"): for each side it scores for, what it gives and how many of its hexes count now; null for none. */
  String objectiveTipAt(Hex h) {
    Game gm = g(); if (h == null || gm == null || panel == null || !ViewOptions.on(Opt.HOVER_OBJ)) return null;
    StringBuilder b = new StringBuilder();
    for (Side sd : Side.values()) {
      Set<Hex> mine = new HashSet<>();
      for (Scenario.Hold x : gm.scenario.holds) if (x.side == sd) mine.addAll(GamePanel.holdHexes(gm, x));
      for (Scenario.CampRaid x : gm.scenario.campRaids) if (x.side == sd) mine.addAll(x.hexes);
      for (Scenario.Exit x : gm.scenario.exits) if (x.side == sd) mine.addAll(x.hexes);
      if (!mine.contains(h)) continue;
      for (Object[] o : GamePanel.objectives(gm, sd)) {
        String tip = (String) o[4];
        if (b.indexOf(tip) >= 0) continue;
        boolean here = false;
        for (Scenario.Hold x : gm.scenario.holds) { Set<Hex> hx = GamePanel.holdHexes(gm, x); if (x.side == sd && hx.contains(h) && tip.startsWith("<b>" + BattleNotes.esc(I18n.cap(I18n.describe(gm, hx.iterator().next()))))) here = true; }
        for (Scenario.CampRaid x : gm.scenario.campRaids) if (x.side == sd && x.hexes.contains(h) && tip.startsWith("<b>" + BattleNotes.esc(I18n.cap(I18n.describe(gm, x.hexes.iterator().next()))))) here = true;
        for (Scenario.Exit x : gm.scenario.exits) if (x.side == sd && x.hexes.contains(h) && tip.startsWith("<b>" + BattleNotes.esc(I18n.cap(I18n.describe(gm, x.hexes.iterator().next()))))) here = true;
        if (here) b.append(b.length() == 0 ? "" : "<br>").append(BattleNotes.esc(I18n.side(gm, sd))).append(" \u2014 ").append(tip);
      }
    }
    return b.length() == 0 ? null : "<html>" + b + "</html>";
  }
  /** The hover of a banner along the edge under the pointer, or null. */
  String edgeTipAt(Point pt) {
    if (!ViewOptions.on(Opt.EDGE_BANNERS) || edgeRects.isEmpty()) return null;
    Point2D b = toBoard(pt.getX(), pt.getY());
    for (int i = 0; i < edgeRects.size() && i < edgeTips.size(); i++) if (edgeRects.get(i).contains(b)) return edgeTips.get(i);
    return null;
  }
  /** Siege markers (GC04): the siege towers, damage to the wall, units in testudo and with hot oil, as small tags. */
  void paintSiege(Graphics2D g) {
    Game gm = g();
    for (Piece p : gm.pieces()) if (!p.gone && p.hex != null && gm.onFire(p)) siegeTag(g, p.hex, I18n.t("ui.board.onFire"), new Color(0xc0461a), 0.42);   // BS09: an engine set on fire
    if (gm.scenario.siegeSide == null) return;
    for (Hex h : gm.board.allHexes()) {
      if (gm.tower(h)) siegeTag(g, h, I18n.t("ui.board.tower"), new Color(0x6b4a24), -0.78);
      int dmg = gm.wallDamage(h);
      if (dmg > 0) siegeTag(g, h, I18n.t("ui.board.wallDamage", dmg), new Color(0xa02818), 0.62);
    }
    for (Piece p : gm.pieces()) {
      if (p.gone || p.hex == null || p.isLeader()) continue;
      if (p.testudo) siegeTag(g, p.hex, I18n.t("ui.board.testudo"), new Color(0x8a1c1c), 0.42);
      if (p.oil) siegeTag(g, p.hex, I18n.t("ui.board.oil"), new Color(0x2f6b2a), 0.42);
    }
  }
  private void siegeTag(Graphics2D g, Hex h, String t, Color c, double dy) {
    Point2D p = centre(h);
    g.setFont(new Font("SansSerif", Font.BOLD, 13)); FontMetrics fm = g.getFontMetrics();
    int w = fm.stringWidth(t) + 10, hh = fm.getHeight() + 2;
    int x = (int) Math.round(p.getX() - w / 2.0), y = (int) Math.round(p.getY() + R * dy - hh / 2.0);
    g.setColor(new Color(c.getRed(), c.getGreen(), c.getBlue(), 225)); g.fillRoundRect(x, y, w, hh, 8, 8);
    g.setColor(new Color(255, 255, 255, 240)); g.drawString(t, x + 5, y + 1 + fm.getAscent());
  }
  /** A terrain tile (130 × 150, pointy-topped) on a hex, turned k × 60° clockwise (half a turn more on a turned board). */
  void tile(Graphics2D g, Hex h, String file, int k) {
    BufferedImage im = Art.get(file);
    if (im == null) im = Art.get(file.replace('_', ' '));   // scenario names carry '_' for spaces ("Rampart_Inner")
    if (im == null) return;
    Point2D p = centre(h);
    Graphics2D g2 = (Graphics2D) g.create();
    int rot = Math.floorMod(k + (flipped ? 3 : 0), 6);
    if (rot != 0) g2.rotate(rot * Math.PI / 3, p.getX(), p.getY());
    double w = SQ3 * R * 1.005, hh = 2 * R * 1.005;   // the art's hex is a hair smaller than the board's
    if (im.getWidth() != 130) { w = im.getWidth() * S; hh = im.getHeight() * S; }   // laager, baggage: a block on the hex
    g2.drawImage(im, (int) Math.round(p.getX() - w / 2), (int) Math.round(p.getY() - hh / 2), (int) Math.round(w), (int) Math.round(hh), null);
    g2.dispose();
  }
  static String tileFor(Terrain t) {
    switch (t) {
      case HILL: return "hill.png"; case FOREST: case PALM: return "woods.png"; case BROKEN: return "broken ground.png"; case MARSH: return "marsh.png";   // X06: palms drawn as trees (no palm art)
      case CAMP: return "camp.png"; case BUILDINGS: return "buildings.png"; case LAAGER: return "laager.png"; case BAGGAGE: return "baggage.png";
      default: return null;
    }
  }
  /** Ramparts without a tile of their own: an earth bank along each fortified hexside. */
  void paintRampartSides(Graphics2D g, Hex h) {
    Board b = g().board; Point2D p = centre(h);
    for (Hex n : b.ramparts(h)) {
      Point2D q = centre(n);
      double a = Math.atan2(q.getY() - p.getY(), q.getX() - p.getX()), rr = R - 8;
      Point2D c1 = new Point2D.Double(p.getX() + rr * Math.cos(a - Math.PI / 6), p.getY() + rr * Math.sin(a - Math.PI / 6));
      Point2D c2 = new Point2D.Double(p.getX() + rr * Math.cos(a + Math.PI / 6), p.getY() + rr * Math.sin(a + Math.PI / 6));
      g.setStroke(new BasicStroke(10f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); g.setColor(new Color(110, 60, 30, 230)); g.draw(new Line2D.Double(c1, c2));
      g.setStroke(new BasicStroke(4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); g.setColor(new Color(176, 120, 70)); g.draw(new Line2D.Double(c1, c2));
    }
  }

  /** X29: a hedge along the hexside between two hexes, a row of dark green bushes. */
  void paintHedge(Graphics2D g, Hex a, Hex b) {
    Point2D p = centre(a), q = centre(b);
    double ang = Math.atan2(q.getY() - p.getY(), q.getX() - p.getX()), rr = Math.hypot(q.getX() - p.getX(), q.getY() - p.getY()) / 2;
    double mx = (p.getX() + q.getX()) / 2, my = (p.getY() + q.getY()) / 2, half = rr / Math.sqrt(3) * 0.95;
    double ux = -Math.sin(ang) * half, uy = Math.cos(ang) * half;
    g.setStroke(new BasicStroke(12f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); g.setColor(new Color(30, 70, 25, 235)); g.draw(new Line2D.Double(mx - ux, my - uy, mx + ux, my + uy));
    g.setColor(new Color(70, 125, 50));
    for (int i = 0; i <= 4; i++) { double t = -1 + i * 0.5; double cx = mx + ux * t, cy = my + uy * t; g.fill(new java.awt.geom.Ellipse2D.Double(cx - 5, cy - 5, 10, 10)); }
  }
  /** Place names, drawn above the pieces along the hex's lower edge. */
  /** Hex coordinates (Display option; A1 the bottom left hex): small, at the top of each hex, under the pieces. The log
   *  always shows them. */
  void paintCoords(Graphics2D g) {
    if (!ViewOptions.on(Opt.HEX_COORDS)) return;
    Game gm = g();
    g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 17)); FontMetrics fm = g.getFontMetrics();
    for (Hex h : gm.board.allHexes()) {
      String t = gm.board.coord(h); Point2D c = centre(h);
      float x = (float) (c.getX() - fm.stringWidth(t) / 2.0), y = (float) (c.getY() - R * 0.62);
      g.setColor(new Color(255, 255, 255, 170)); g.drawString(t, x + 1, y + 1);
      g.setColor(new Color(40, 30, 10, 200)); g.drawString(t, x, y);
    }
  }
  void paintLabels(Graphics2D g) {
    if (!ViewOptions.on(Opt.PLACE_LABELS) && g().historySize() > 0) return;   // every place name before the start; Hide: none once it has begun
    Game gm = g(); Board b = gm.board;
    // place names scale with the hexes, so they read in a film frame and on a small table (Mark, 27 Nov 2026: "the
    // locations in this video - can you read them"; 14 px on a 150 px hex was too small once the board is scaled down)
    g.setFont(new Font("Serif", Font.BOLD | Font.ITALIC, (int) Math.round(R * PLACE_FONT))); g.setColor(new Color(0x2a1d0a));
    FontMetrics fm = g.getFontMetrics();
    List<Shape> rivers = new ArrayList<>();   // the river names' boxes, so the other names keep clear of them
    for (Hex h : b.allHexes()) {
      String l = b.label(h); if (l == null || l.isEmpty()) continue;
      double[] along = riverLine(b, h); if (along == null) continue;
      String t = I18n.text().scenarioText(gm, "label." + h, l);
      double half = fm.stringWidth(t) / 2.0 + 4, base = (fm.getAscent() - fm.getDescent()) / 2.0;
      rivers.add(labelBox(along[0], along[1], along[2], half + R * 0.5, base - fm.getAscent() - R * 0.7, base + fm.getDescent() + R * 0.7));
    }
    for (Hex h : b.allHexes()) {
      String l = b.label(h); if (l == null || l.isEmpty()) continue;
      String t = I18n.text().scenarioText(gm, "label." + h, l);
      double[] along = riverLine(b, h);
      double half = fm.stringWidth(t) / 2.0 + 4, x, y, ang, base;
      if (along != null) {   // a river's name runs along the river (Mark, 27 Nov 2026: "the river name should ideally be along the river too. not on the land beside it")
        x = along[0]; y = along[1]; ang = along[2]; base = (fm.getAscent() - fm.getDescent()) / 2.0;
      } else {
        Point2D p = centre(h); x = p.getX(); y = p.getY() + R * 0.92; ang = 0; base = 0;   // kept on the board: never cut at its edge (core: wrap, never truncate)
        double lo = Double.MAX_VALUE, hi = -Double.MAX_VALUE;
        for (Hex e : b.allHexes()) { double ex = centre(e).getX(); lo = Math.min(lo, ex - R * SQ3 / 2); hi = Math.max(hi, ex + R * SQ3 / 2); }
        if (hi - lo > 2 * half) x = Math.max(lo + half, Math.min(hi - half, x));
        Shape mine = labelBox(x, y, 0, half, -fm.getAscent(), fm.getDescent());
        for (Shape r : rivers) if (r.intersects(mine.getBounds2D())) { y = p.getY() - R * 0.92 + fm.getAscent(); break; }   // clear of a river's name: above the hex instead (Mark, 27 Nov 2026: "the river and sea names are too close")
      }
      java.awt.geom.AffineTransform was = g.getTransform(); java.awt.Composite c0 = g.getComposite();
      g.translate(x, y); g.rotate(ang);
      // a name under figures fades, so the figures read through it (Mark, 27 Nov 2026: "fade these legends when overlaid with figures")
      if (underFigures(gm, x, y, ang, half, base - fm.getAscent(), base + fm.getDescent())) g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, LABEL_UNDER));
      if (along != null && RIVER_WHITE) { Color c = g.getColor(); g.setColor(Color.WHITE); drawCentred(g, t, 0, base, RIVER_HALO); g.setColor(c); }
      else drawCentred(g, t, 0, base, 3);
      g.setComposite(c0); g.setTransform(was);
    }
  }
  /** A river's name is plain white on the water (Mark, 27 Nov 2026, of dark ink, white, and white with a dark edge: "B for sure"). */
  static final boolean RIVER_WHITE = true;
  static final int RIVER_HALO = 0;
  static Shape labelBox(double x, double y, double ang, double half, double top, double bottom) {
    java.awt.geom.AffineTransform t = new java.awt.geom.AffineTransform(); t.translate(x, y); t.rotate(ang);
    return t.createTransformedShape(new java.awt.geom.Rectangle2D.Double(-half, top, 2 * half, bottom - top));
  }
  /** How strongly a place name shows where figures stand on it. */
  static final float LABEL_UNDER = 0.3f;
  /** Whether a place name's box (centred on x, y, turned by ang, from top to bottom about its baseline) overlaps a unit or
   *  leader's figures (a square of 1.2 R about the hex centre). */
  boolean underFigures(Game gm, double x, double y, double ang, double half, double top, double bottom) {
    java.awt.geom.AffineTransform t = new java.awt.geom.AffineTransform(); t.translate(x, y); t.rotate(ang);
    Shape box = t.createTransformedShape(new java.awt.geom.Rectangle2D.Double(-half, top, 2 * half, bottom - top));
    for (Hex h : gm.board.allHexes()) {
      if (gm.unitAt(h) == null && gm.leaderAt(h) == null) continue;
      Point2D c = centre(h);
      if (box.intersects(c.getX() - R * 0.6, c.getY() - R * 0.6, R * 1.2, R * 1.2)) return true;
    }
    return false;
  }
  /** Place names' size, a share of the hex radius (27 px at R 75). */
  static final double PLACE_FONT = 0.36;
  /** A label on a river hex: {x, y, angle} to write it along the river through that hex (the line through the river
   *  hexes within two steps of it, along the river), else null. Upright: the angle stays within a quarter turn. */
  double[] riverLine(Board b, Hex h) {
    if (!river(b.terrain(h))) return null;
    List<Hex> run = new ArrayList<>(); run.add(h);
    List<Hex> edge = new ArrayList<>(run);
    for (int step = 0; step < 2; step++) {
      List<Hex> next = new ArrayList<>();
      for (Hex e : edge) for (Hex n : b.neighbours(e)) if (river(b.terrain(n)) && !run.contains(n)) { run.add(n); next.add(n); }
      edge = next;
    }
    Point2D c = centre(h); double ang = 0;
    if (run.size() > 1) {   // the run's main axis (principal component of the hex centres)
      double mx = 0, my = 0; for (Hex x : run) { Point2D p = centre(x); mx += p.getX(); my += p.getY(); }
      mx /= run.size(); my /= run.size();
      double sxx = 0, syy = 0, sxy = 0;
      for (Hex x : run) { Point2D p = centre(x); double dx = p.getX() - mx, dy = p.getY() - my; sxx += dx * dx; syy += dy * dy; sxy += dx * dy; }
      ang = 0.5 * Math.atan2(2 * sxy, sxx - syy);
      if (ang > Math.PI / 2) ang -= Math.PI; else if (ang <= -Math.PI / 2) ang += Math.PI;
    }
    return new double[] { c.getX(), c.getY(), ang };
  }
  static boolean river(Board.Terrain t) { return t == Board.Terrain.RIVER || t == Board.Terrain.FORDABLE_RIVER; }

  void paintHighlights(Graphics2D g) {
    List<Hex> tour = panel == null ? Collections.emptyList() : panel.tourHexes();
    if (!tour.isEmpty()) {
      for (Hex h : tour) {
        Path2D hp = hexPath(centre(h), R - 3);
        ccue.ui.TourHighlight.light(g, hp);   // medium blue (core v0.39.5: tour and tutorial highlights; Mark, 22 Nov 2026)
      }
      double pl = panel.tourFlashPulse();
      for (Hex h : panel.tourFlash()) TourBeats.paintFlash(g, hexPath(centre(h), R - 3), pl);   // a river's exceptions, in gold over it
      return;
    }
    if (panel != null) for (Hex h : panel.lessonHexes()) {   // a lesson step's light, under the play's own highlights
      Path2D hp = hexPath(centre(h), R - 3);
      ccue.ui.TourHighlight.light(g, hp);
    }
    Decision d = g().decision(); if (d == null) return;
    boolean mine = c.canActOn(d) && !holdPrompt(d);   // nothing offered before the dice it follows have been shown
    retreatLabels.clear(); retreatFlags.clear();
    Color col = null;
    List<Hex> hs = new ArrayList<>();
    if ((d.kind == Kind.MOVE) && selected != null && mine) { hs.addAll(g().destinations(g().piece(selected)).keySet()); col = new Color(80, 200, 90, 110); }
    else if (d.kind == Kind.COMBAT && selected != null && mine) { hs.addAll(g().targets(g().piece(selected))); col = new Color(230, 60, 40, 120); }
    else if (d.kind == Kind.SOLO_FIRST_STRIKE && selected != null && mine) { hs.addAll(soloFsTargets(g(), g().piece(selected))); col = new Color(230, 60, 40, 120); }
    else if (d.kind == Kind.RETREAT && mine && !retreatEnds().isEmpty()) {   // retreats in one go: every hex the retreat can end on
      Map<Hex, List<Hex>> ends = retreatEnds();
      hs.addAll(ends.keySet()); col = new Color(255, 160, 40, 150);
      Piece rp = g().piece(d.subject);
      if (rp != null && rp.hex != null) for (Hex h : ends.keySet()) retreatLabels.put(h, I18n.t("ui.board.retreatHexes", Board.distance(rp.hex, h)));
      Color step = new Color(255, 160, 40, 200);
      for (Hex h : d.hexes) if (!ends.containsKey(h)) { g.setColor(step); g.setStroke(new BasicStroke(2.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1, new float[] { 8, 6 }, 0)); g.draw(hexPath(centre(h), R - 6)); }
      List<Hex> way = hover == null ? null : ends.get(hover);
      Piece ru = g().piece(d.subject);
      if (way != null && ru.hex != null) {   // pointing at an end hex: the way there
        Path2D line = new Path2D.Double(); Point2D p0 = centre(ru.hex); line.moveTo(p0.getX(), p0.getY());
        for (Hex w : way) { Point2D q = centre(w); line.lineTo(q.getX(), q.getY()); }
        if (!way.get(way.size() - 1).equals(hover)) { Point2D q = centre(hover); line.lineTo(q.getX(), q.getY()); }
        g.setColor(new Color(120, 60, 0, 200)); g.setStroke(new BasicStroke(5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1, new float[] { 2, 10 }, 0)); g.draw(line);
      }
    }
    else if (d.kind == Kind.IGNORE_FLAGS && mine) {   // flags on the board: where each answer would retreat to, and the unit to hold
      Map<Hex, Object[]> ends = flagEnds();
      Piece fu = g().piece(d.subject);
      for (Map.Entry<Hex, Object[]> e : ends.entrySet()) if (fu == null || !e.getKey().equals(fu.hex)) hs.add(e.getKey());
      col = new Color(255, 160, 40, 150);
      // Stay (the unit's own hex): its dashed green outline is drawn once, above the pieces (paintHoldMark)
      for (Map.Entry<Hex, Object[]> e : ends.entrySet()) {   // each lit hex says what it is: Stay, or how far
        boolean st = fu != null && e.getKey().equals(fu.hex);
        int k = e.getValue()[0] instanceof Integer ? (Integer) e.getValue()[0] : 0;
        // the flags ignored to end there: the "May Ignore" mark and its count (Stay too); a retreat in full says how far
        retreatLabels.put(e.getKey(), k > 0 ? "\u00d7" + k : st ? I18n.t("ui.board.stay") : I18n.t("ui.board.retreatHexes", fu == null || fu.hex == null ? 0 : Board.distance(fu.hex, e.getKey())));
        if (k > 0) retreatFlags.add(e.getKey());
      }
      Object[] end = hover == null ? null : ends.get(hover);
      if (end != null && fu != null && fu.hex != null) {
        @SuppressWarnings("unchecked") List<Hex> way = (List<Hex>) end[1];
        Path2D line = new Path2D.Double(); Point2D p0 = centre(fu.hex); line.moveTo(p0.getX(), p0.getY());
        for (Hex w : way) { Point2D q = centre(w); line.lineTo(q.getX(), q.getY()); }
        if (way.isEmpty() || !way.get(way.size() - 1).equals(hover)) { Point2D q = centre(hover); line.lineTo(q.getX(), q.getY()); }
        g.setColor(new Color(120, 60, 0, 200)); g.setStroke(new BasicStroke(5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1, new float[] { 2, 10 }, 0)); g.draw(line);
      }
    }
    else if (!d.hexes.isEmpty() && mine) {
      hs.addAll(d.hexes);
      col = d.kind == Kind.RETREAT || d.kind == Kind.EVADE || d.kind == Kind.LEADER_RETREAT ? new Color(255, 160, 40, 130) : d.kind == Kind.BONUS_ATTACK ? new Color(230, 60, 40, 120) : new Color(80, 200, 90, 110);
    }
    Set<Hex> marked = Tour.objectiveHexes(g().scenario);
    if (col != null) for (Hex h : hs) {
      Path2D hp = hexPath(centre(h), R - 3);
      if (marked.contains(h)) { ccue.ui.MarkerContrast.ring(g, hp, col, 5f); continue; }   // core "Markers stand off highlights": the objective's middle keeps the board's own colour
      g.setColor(col); g.fill(hp);
      g.setColor(col.darker()); g.setStroke(new BasicStroke(3f)); g.draw(hp);
    }
    if (d.subject > 0) {   // the unit the decision is about (the retreating unit, the defender…)
      Piece s = g().piece(d.subject);
      if (s.hex != null) { g.setColor(new Color(255, 230, 90, 220)); g.setStroke(new BasicStroke(4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1, new float[] { 10, 6 }, 0)); g.draw(hexPath(centre(s.hex), R - 5)); }
    }
    if (hover != null) { g.setColor(new Color(255, 255, 255, 120)); g.setStroke(new BasicStroke(3f)); g.draw(hexPath(centre(hover), R - 2)); }
  }

  /** Movement signs (core standards, MoveSigns; Mark, 20 Nov 2026): while a picked unit's reachable hexes show, each
   *  carries at its upper right a Stop sign where the terrain stops its movement and a No Battle sign where it could not
   *  battle after moving there, as its move would work it out (nothing changed). */
  void paintMoveSigns(Graphics2D g) {
    Decision d = g().decision();
    if (d == null || d.kind != Kind.MOVE || selected == null || !c.canActOn(d) || (panel != null && !panel.tourHexes().isEmpty())) return;
    Piece p = g().piece(selected);
    for (Map.Entry<Hex, Integer> e : g().destinations(p).entrySet()) {
      if (e.getValue() == 0) continue;
      boolean[] s = g().moveSigns(p, e.getKey(), e.getValue());
      if (!s[0] && !s[1]) continue;
      Point2D ct = centre(e.getKey());
      ccue.ui.MoveSigns.paint(g, ct.getX(), ct.getY(), R, s[0], s[1]);
    }
  }

  /** Where a unit came from (standards, Mark 9 Nov 2026): pointing at a unit or Leader that has moved this turn shows,
   *  in the movement and combat phases, the hex it started the turn on (a faint dotted blue outline) and a faint
   *  dotted line from there to where it is, hex by hex along the way it went. */
  void paintCameFrom(Graphics2D g) {
    Game gm = g();
    if (gm.historySize() == 0 || hover == null) return;
    Game.Phase ph = gm.phase();
    if (ph != Game.Phase.MOVE && ph != Game.Phase.MOVE2 && ph != Game.Phase.COMBAT) return;
    for (Piece p : new Piece[] { gm.unitAt(hover), gm.leaderAt(hover) }) {
      if (p == null || p.gone || moving.containsKey(p.id)) continue;
      Hex s = turnStart.get(p.id);
      if (s == null || s.equals(p.hex)) continue;
      Color c = BoardColours.CAME_FROM;
      Point2D a = centre(s), b = centre(p.hex);
      BoardColours.outline(g, in -> hexPath(a, R - in), new Color(c.getRed(), c.getGreen(), c.getBlue(), 170), true);
      // hex by hex along the way it went, never straight across (CCN #206, Mark 29 Dec 2026: "You are not tracing the
      // movement trail hex by hex"; core standard "Moves along a legal route")
      List<Point2D> pts = new ArrayList<>(); Hex last = null;
      for (Hex h : trailHexes(gm, p, s, p.hex)) { if (!h.equals(last)) pts.add(centre(h)); last = h; }
      if (pts.size() < 2) return;
      Point2D a1 = pts.get(1), y = pts.get(pts.size() - 2);
      double sx = a1.getX() - a.getX(), sy = a1.getY() - a.getY(), sl = Math.hypot(sx, sy);
      double dx = b.getX() - y.getX(), dy = b.getY() - y.getY(), len = Math.hypot(dx, dy);
      if (sl < 1 || len < 1) return;
      Path2D line = new Path2D.Double();
      line.moveTo(a.getX() + sx / sl * R * 0.4, a.getY() + sy / sl * R * 0.4);
      for (int i = 1; i < pts.size() - 1; i++) line.lineTo(pts.get(i).getX(), pts.get(i).getY());
      line.lineTo(b.getX() - dx / len * R * 0.4, b.getY() - dy / len * R * 0.4);
      g.setColor(new Color(c.getRed(), c.getGreen(), c.getBlue(), 150));
      g.setStroke(new BasicStroke(3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1, new float[] { 3, 9 }, 0));
      g.draw(line);
      return;
    }
  }

  /** Unit states as outlines (standards, Mark 11 Nov 2026): ordered mid-blue, moved light blue (a unit that may
   *  still battle keeps its blue: core v0.30.4, Mark 20 Nov 2026), attacking yellow, the target dotted red, finished grey; each fading into its hex. */
  void paintStates(Graphics2D g) {
    Game gm = g();
    if (gm.historySize() == 0 || gm.phase() == Game.Phase.OVER) return;
    Decision d = gm.decision();
    Game.Phase ph = gm.phase();
    Object[] bt = gm.battleNow();
    int att = bt == null ? 0 : (Integer) bt[0], def = bt == null ? 0 : (Integer) bt[1];
    Hex tgt = bt == null ? null : (Hex) bt[2];
    Integer aim = selected != null && d != null && d.kind == Kind.COMBAT ? selected : null;
    Set<Hex> drawn = new HashSet<>();
    // the attack just made keeps its yellow and its target its red until its dice, volleys, falling blocks and moves have
    // all been shown (Mark, 25 Nov 2026: never grey "before the combat has completely finished - including animations")
    Object[] hold = combatHeld(gm);
    if (hold != null) {
      long now = Clock.now();
      Object[] m0 = moving.get((Integer) hold[0]), m1 = moving.get((Integer) hold[2]);
      Hex ah = (Hex) hold[1], th = (Hex) hold[3];
      if (m1 == null || now < (Long) m1[1]) { unitState(g, th, ccue.ui.UnitStates.State.TARGET); drawn.add(th); }   // until it moves off
      if ((m0 == null || now < (Long) m0[1]) && !drawn.contains(ah)) {
        g.setColor(new Color(255, 226, 60, 120)); g.fill(hexPath(centre(ah), R - 1));
        unitState(g, ah, ccue.ui.UnitStates.State.ATTACKING); drawn.add(ah);
      }
      if (gm.piece((Integer) hold[0]).hex != null) drawn.add(gm.piece((Integer) hold[0]).hex);
      if (gm.piece((Integer) hold[2]).hex != null) drawn.add(gm.piece((Integer) hold[2]).hex);
    }
    if (hold == null && tgt != null) { unitState(g, tgt, ccue.ui.UnitStates.State.TARGET); drawn.add(tgt); }
    else if (hold == null && def > 0 && gm.piece(def).hex != null) { Hex h = gm.piece(def).hex; unitState(g, h, ccue.ui.UnitStates.State.TARGET); drawn.add(h); }
    for (Piece p : gm.pieces()) {
      if (p.gone || p.hex == null || p.side != gm.active() || drawn.contains(p.hex)) continue;
      if (p.isLeader() && gm.unitAt(p.hex) != null) continue;   // the unit's outline stands for both
      Color c = stateColour(gm, p, d, ph, att, aim);
      if (c == null) continue;
      Hex h = p.hex; drawn.add(h);
      if (c == BoardColours.ATTACKING) {   // the attacker's whole hex shaded yellow, a deeper orange-yellow at its edge (Mark, Issus Game 011)
        g.setColor(new Color(255, 226, 60, 120)); g.fill(hexPath(centre(h), R - 1));
        unitState(g, h, ccue.ui.UnitStates.State.ATTACKING);
        continue;
      }
      unitState(g, h, c == BoardColours.FINISHED ? ccue.ui.UnitStates.State.DONE : c == BoardColours.MOVED ? ccue.ui.UnitStates.State.MOVED : ccue.ui.UnitStates.State.ORDERED);
    }
  }
  /** One hex's state outline and inner glow, as core draws them (UnitStates, v0.129.0). A unit ordered this turn with no
   *  move or battle left goes grey at once (stateColour), not at the turn's end. */
  void unitState(Graphics2D g, Hex h, ccue.ui.UnitStates.State st) { ccue.ui.UnitStates.paint(g, hexPath(centre(h), R), st, false, false, R); }
  /** The outline colour of one of the active side's pieces, or null for none. */
  Color stateColour(Game gm, Piece p, Decision d, Game.Phase ph, int att, Integer aim) {
    if (p.id == att || (aim != null && aim == p.id)) return BoardColours.ATTACKING;
    if (!p.ordered && !p.detached) return null;
    boolean cand = d != null && d.pieces.contains(p.id);
    switch (ph) {
      case ORDER: if (orderWait.waiting() && orderWait.piece() == p.id) { Color o = BoardColours.ORDERED; return new Color(o.getRed(), o.getGreen(), o.getBlue(), 80); }   // its take-back waits the double-click time: shown at once, dimmed (core v0.251.1)
        return BoardColours.ORDERED;
      case MOVE: case MOVE2: {
        boolean canMove = cand && d.kind == Kind.MOVE, canBattle = ph == Game.Phase.MOVE && !p.isLeader() && !p.battled && !p.noBattle;
        if (!canMove && !canBattle) return BoardColours.FINISHED;
        return p.moved > 0 ? BoardColours.MOVED : BoardColours.ORDERED;
      }
      case COMBAT: {
        boolean can = d != null && d.kind == Kind.COMBAT ? cand : !p.isLeader() && !p.battled && !p.noBattle;
        if (!can) return BoardColours.FINISHED;
        return p.moved > 0 ? BoardColours.MOVED : BoardColours.ORDERED;   // may still battle: its blue (core v0.30.4)
      }
      default: return BoardColours.ORDERED;   // ordered and waiting (Epic: the Field General's Initiative comes after the orders; Mark's Issus game, 0.1.72: the outlines went and the orders looked cancelled)
    }
  }
  // ---------------------------------------------------------------- blocks

  /** The block picture of a piece (its sticker on a block of its army's colour). */
  /** A piece's picture. A unit's classic block sticker is drawn by core's rule (BlockArt.relabelled: the face in its frame
   *  colour with the picture refitted, the top lit and the side shaded from that colour; a dotted frame kept as drawn and
   *  shaded from its army's colour), the same in every game (standards row "A block's picture from its sticker", core
   *  v0.260.0/v0.261.1). */
  static BufferedImage art(Piece p) {
    BufferedImage im = Art.get(p.art + ".png");
    if (im == null || p.isLeader() || p.art == null || !ccue.ui.BlockArt.hasBlock(im)) return im;
    return ccue.ui.BlockArt.relabelled(im, sharedKind(im), armyFrame(p.art));
  }
  /** The unit stickers' names after an army's prefix ("car" + "_" + one of these), for its frame colour. */
  static final String[] UNIT_ART = { "inf_lt", "inf_lt_bow", "inf_lt_sling", "inf_lt_slings", "inf_md", "inf_med", "inf_hv", "inf_hvy", "inf_aux", "aux",
      "inf_war", "inf_wa", "inf_hop", "inf_hop2", "inf_silver", "cav_lt", "cav_lt_bow", "cav_md", "cav_med", "cav_hv", "cav_hvy", "cav_hvy_cat",
      "cav_camel", "cav_camel_cat", "camels", "elephant", "elephants", "char", "char_lt", "char_hvy", "warmachine", "ltwarmachine" };
  private static final Map<String, Color> ARMY_FRAMES = new HashMap<>();
  /** The army's frame colour from all its unit stickers (core BlockArt.armyFrame), worked out once per army. */
  static synchronized Color armyFrame(String art) {
    int u = art.indexOf('_'); String army = u > 0 ? art.substring(0, u) : art;
    if (ARMY_FRAMES.containsKey(army)) return ARMY_FRAMES.get(army);
    List<BufferedImage> st = new ArrayList<>();
    for (String k : UNIT_ART) { BufferedImage im = Art.get(army + "_" + k + ".png"); if (im != null && im.getWidth() >= 40) st.add(im); }
    Color c = st.isEmpty() ? null : ccue.ui.BlockArt.armyFrame(st);
    ARMY_FRAMES.put(army, c);
    return c;
  }
  /** The unit's art with its marks on, for the reference cards: the bow icon at the top left of a bow-armed unit. */
  static BufferedImage markedArt(Piece p) {
    BufferedImage im = art(p);
    if (im == null || !p.bowArmed()) return im;
    BufferedImage out = new BufferedImage(im.getWidth(), im.getHeight(), BufferedImage.TYPE_INT_ARGB);
    Graphics2D g = out.createGraphics(); g.drawImage(im, 0, 0, null);
    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    int s = Math.max(14, im.getWidth() * 30 / 100);
    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR); g.drawImage(bowIcon(s * 3), 2, 2, s, s, null); g.dispose();
    return out;
  }
  private static final Map<Integer, BufferedImage> bowIcons = new HashMap<>();
  /**
   * The bow icon of bow-armed units: C&C Medieval's bow marker in a white disc, at any size (the v4 module's copy is
   * 14 pixels square, too small for the reference cards; Mark, 22 Nov 2026).
   */
  static synchronized BufferedImage bowIcon(int px) {
    return bowIcons.computeIfAbsent(px, n -> {
      BufferedImage b = new BufferedImage(n, n, BufferedImage.TYPE_INT_ARGB);
      Graphics2D g = b.createGraphics();
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
      g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
      g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
      g.scale(n / 14.0, n / 14.0);
      g.setColor(Color.WHITE); g.fill(new Ellipse2D.Double(0.4, 0.4, 13.2, 13.2));
      g.setColor(new Color(0x7a7a7a)); g.setStroke(new BasicStroke(0.7f)); g.draw(new Ellipse2D.Double(0.4, 0.4, 13.2, 13.2));
      // C&C Medieval's own bow marker, enlarged (tools/build_bow_icon.py; Mark, 22 Nov 2026: "should be" the original)
      BufferedImage orig = Art.get("bow_icon.png");
      if (orig != null) {
        int th = Math.max(4, (int) Math.round(10.2 * n / 14)), tw = Math.max(3, th * orig.getWidth() / orig.getHeight());
        BufferedImage fit = new BufferedImage(tw, th, BufferedImage.TYPE_INT_ARGB);   // area-averaged, so thin strokes keep their weight
        Graphics2D f = fit.createGraphics(); f.drawImage(orig.getScaledInstance(tw, th, java.awt.Image.SCALE_AREA_AVERAGING), 0, 0, null); f.dispose();
        g.setTransform(new java.awt.geom.AffineTransform());
        g.drawImage(fit, (n - tw) / 2 + Math.max(1, n / 70), (n - th) / 2, null);
        g.dispose();
        return b;
      }
      // without it, a bow drawn to match
      g.setColor(new Color(0x1a1a1a));
      // the bow: its string from top left to bottom right, its limbs curving out towards the top right
      g.setStroke(new BasicStroke(1.25f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
      Path2D bow = new Path2D.Double(); bow.moveTo(3.2, 3.6); bow.curveTo(6.2, 1.4, 12.4, 7.6, 10.4, 10.8); g.draw(bow);
      g.setStroke(new BasicStroke(0.55f)); g.draw(new Line2D.Double(3.2, 3.6, 10.4, 10.8));
      // the arrow, nocked on the string, its head beyond the bow at the top right, fletched at the bottom left
      g.setStroke(new BasicStroke(0.9f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
      g.draw(new Line2D.Double(3.0, 11.0, 10.6, 3.4));
      Path2D head = new Path2D.Double(); head.moveTo(11.6, 2.4); head.lineTo(8.9, 3.3); head.lineTo(10.7, 5.1); head.closePath(); g.fill(head);
      g.setStroke(new BasicStroke(0.7f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
      g.draw(new Line2D.Double(3.0, 11.0, 2.2, 9.4)); g.draw(new Line2D.Double(3.0, 11.0, 4.6, 11.8));
      g.draw(new Line2D.Double(4.0, 10.0, 3.2, 8.4)); g.draw(new Line2D.Double(4.0, 10.0, 5.6, 10.8));
      g.dispose();
      return b;
    });
  }
  /** Figures view: the unit's figures cut out of its sticker (made 2x the sticker's size, see tools/fig), or null. */
  BufferedImage figArt(Piece p) {
    return p.isLeader() || !figures() ? null : Art.get("fig_" + p.art + ".png");
  }
  /** The battlefield drawn as figures: the display's choice, or a battle close-up under way. */
  boolean figures() { return !panelPaint && (ViewOptions.on(Opt.FIGURES) || inBalloon || closeUpFigures && camera.active() && (camera.mode == ccue.ui.CloseUpCamera.Mode.ZOOM || inVignette)); }
  /** A close-up draws the battle as figures (Make video's "Close-ups show figures"); off, it keeps the pieces shown. */
  static volatile boolean closeUpFigures = true;
  /** The board is being painted inside the vignette (its figures, the battle at the close-up's view). */
  boolean inVignette;
  /** " by the Left Field General": the general who ordered the piece, in team play (Mark, 22 Nov 2026: "The mouseover ...
   *  should clearly indicate which section ordered the unit or leader"), and the general it is with now when that is
   *  another (it moved into his section); "" otherwise. */
  static String orderedBy(Game gm, Piece p) {
    String by = Seats.orderedBy(gm, p); if (by.isEmpty()) return "";
    String s = I18n.t("ui.board.hover.orderedBy", generals(gm, p.side, by));
    String now = Seats.ofPiece(gm, p);
    if (now.length() < 4 && !Seats.meets(now, by)) s += I18n.t("ui.board.hover.nowWith", generals(gm, p.side, now));
    return s;
  }
  static String generals(Game gm, Side side, String secs) {
    StringBuilder b = new StringBuilder();
    for (char ch : secs.toCharArray()) { if (b.length() > 0) b.append(" / "); b.append(ScenarioBrowser.seatName(gm, side, ch)); }
    return b.toString();
  }
  boolean vignette() { return camera.active() && camera.mode != ccue.ui.CloseUpCamera.Mode.ZOOM; }
  /** The duel panel's names and caption, fixed as the close-up starts (a unit may be gone before it ends). */
  String duelAtt, duelDef, duelCap;
  /** The attacker's dice (the preview as it starts, then the roll itself) and side, for the caption; -1 not known. */
  int duelDice = -1, duelRange; Side duelSide;
  /** Where the battle's dice will land (board units), fixed as the close-up starts, so the two pictures keep clear of
   *  them from the start instead of moving when the dice come down (core v0.39.0 CloseUpCamera.avoid). */
  final List<Shape> duelKeepOff = new ArrayList<>();
  void duelNames(Point2D a, Point2D b) {
    duelAtt = duelDef = duelCap = null; duelDice = -1; duelSide = null; duelKeepOff.clear();
    Game gm = g(); if (gm == null) return;
    Hex ha = null, hb = null; Piece pa = null;
    for (Piece p : gm.pieces()) {
      if (p.hex == null || p.gone || p.isLeader()) continue;
      Point2D c = centre(p.hex);
      if (c.distance(a) < 1) { ha = p.hex; pa = p; duelAtt = I18n.piece(gm, p); }
      if (c.distance(b) < 1) { hb = p.hex; duelDef = I18n.piece(gm, p); }
    }
    if (ha != null && hb != null) {
      int r = Board.distance(ha, hb); duelRange = r; duelCap = r <= 1 ? I18n.t("ui.duel.close") : I18n.t("ui.duel.ranged", r);
      try { duelDice = gm.previewDice(pa, hb); duelSide = pa.side; } catch (RuntimeException e) { duelDice = -1; }
      // the attacker's dice land beside the defender, the battle back's beside the attacker (as paintCombatWindow places them)
      for (Hex[] th : new Hex[][] { { hb, ha }, { ha, hb } }) {
        Point2D land = diceSpot(gm, th[0], centre(th[1]), Math.max(3, duelDice));
        double[] ex = diceExtent(Math.max(3, duelDice));   // the room the dice and their result take (larger on a film)
        duelKeepOff.add(new Rectangle2D.Double(land.getX() - ex[0], land.getY() - ex[1], ex[0] * 2, ex[1] + ex[2]));
      }
      // the volley between the two hexes
      duelKeepOff.add(new BasicStroke((float) (R * 1.4), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND).createStrokedShape(new java.awt.geom.Line2D.Double(centre(ha), centre(hb))));
    }
  }
  // ---------------------------------------------------------------- notes on the board (Ask CiC, the Table spec)
  /** Notes shown along the top of the battlefield for a while (a Field General asking his Overall Commander). */
  final List<Object[]> notes = new ArrayList<>();
  static final int NOTE_MS = 30000;
  public void addNote(String text) {
    notes.add(new Object[] { text, System.currentTimeMillis() + NOTE_MS });
    while (notes.size() > 3) notes.remove(0);
    repaint();
    javax.swing.Timer t = new javax.swing.Timer(NOTE_MS + 50, e -> repaint()); t.setRepeats(false); t.start();
  }
  void paintNotes(Graphics2D g) {
    long now = System.currentTimeMillis(); notes.removeIf(n -> (Long) n[1] < now);
    if (notes.isEmpty()) return;
    g.setFont(getFont().deriveFont(Font.BOLD, 14f)); FontMetrics fm = g.getFontMetrics();
    int y = 12;
    for (Object[] n : notes) {
      String t = (String) n[0]; int max = Math.max(200, getWidth() - 80);   // a long note wraps (core "Wrap, never truncate")
      int tw = TextFit.widest(fm, t, max), w = tw + 24, h = fm.getHeight() * TextFit.count(fm, t, max) + 10, x = (getWidth() - w) / 2;
      g.setColor(new Color(40, 30, 20, 220)); g.fillRoundRect(x, y, w, h, 12, 12);
      g.setColor(new Color(250, 236, 200)); g.drawRoundRect(x, y, w, h, 12, 12);
      TextFit.draw(g, t, x + 12, y + 5 + fm.getAscent(), tw, 0);
      y += h + 6;
    }
  }
  /** Where a roll at a unit in th lands: beside it, the neighbouring hex with fewest pieces, away from the unit that rolled (at src). */
  Point2D diceSpot(Game gm, Hex th, Point2D src) { return diceSpot(gm, th, src, 3); }
  /** The room n dice and their result take round where they land (board units): {half width, above, below}, as
   *  paintBoardDice lays them out. */
  double[] diceExtent(int n) {
    boolean rings = ViewOptions.on(Opt.RING_DICE);
    double unitsPerMm = R * SQ3 / 54, fz = film ? FILM_DICE : ViewOptions.diceScale();
    double dieU = dieEdge(unitsPerMm), gap = dieU * (rings ? 0.62 : 0.32);
    int per = Math.min(3, Math.max(1, n)), rows = (n + per - 1) / per;
    double rowW = per * dieU + (per - 1) * gap, rowH = dieU * (rings ? 1.6 : 1.15);
    double capH = Math.max(11, Math.round(13 / Math.max(scale, 0.35) * 0.9 * fz)) * 1.25 + 8;
    return new double[] { Math.max(rowW / 2 + dieU * 0.9, R * 2 + 7), (rows - 1) * rowH / 2 + dieU * 0.9, (rows - 1) * rowH / 2 + dieU * 0.9 + 4 + capH };
  }
  /**
   * Where a battle's dice land: beside the target, clear of it (Mark, 24 Nov 2026: "dice are overlaying the target too
   * much - should be clear of target, better to overlay the attacker or a unit that is not involved at all"), on open
   * ground if there is some near, else over the attacker or a unit not in the fight rather than the target; inside the
   * view, as near the target as that allows.
   */
  Point2D diceSpot(Game gm, Hex th, Point2D src, int n) {
    double[] ex = diceExtent(n); double hw = ex[0], up = ex[1], dn = ex[2];
    Point2D tc = centre(th); Point2D best = null; double bestScore = Double.MAX_VALUE;
    Rectangle2D view = diceView();
    for (int k = 0; k < 24; k++) {
      double ang = k * Math.PI / 12, dx = Math.cos(ang), dy = Math.sin(ang);
      for (double d = R * 1.2; d <= R * 9; d += R * 0.3) {
        Point2D c = new Point2D.Double(tc.getX() + dx * d, tc.getY() + dy * d);
        Rectangle2D box = new Rectangle2D.Double(c.getX() - hw, c.getY() - up, hw * 2, up + dn);
        double score = d / R * 4;
        if (box.intersects(tc.getX() - R, tc.getY() - R, R * 2, R * 2)) score += 10000;   // the target, figures and all: never
        if (view != null && !view.contains(box)) score += 3000;
        for (Piece p : gm.pieces()) {
          if (p.gone || p.hex == null || p.hex.equals(th)) continue;
          Point2D pc = centre(p.hex);
          boolean attacker = src != null && pc.distance(src) < 1;
          double kk = attacker ? R : R * 0.75;   // the attacker's whole hex, its figures and all
          if (!box.intersects(pc.getX() - kk, pc.getY() - kk, kk * 2, kk * 2)) continue;
          // never over a unit in the fight (Mark, 26 Nov 2026: "take care not to roll dice over involved units in a combat
          // or otherwise obscure the key part of the combat animation"); over another, only if it must
          score += attacker ? 5000 : p.isLeader() ? 300 : 400;   // open ground first, a long way if it must (Mark, 1 Dec 2026: "take advantage of available unused board space ... no need to cover a unit")
        }
        for (Point2D kp : keys) if (box.intersects(kp.getX() - R * 1.6, kp.getY() - R * 1.6, R * 3.2, R * 3.2)) { score += 2000; break; }   // nor over the key area (kept in view first: a spot off the view is pushed back onto it) (Mark, 30 Nov 2026)
        Rectangle2D fsc = fsShow != null ? (Rectangle2D) fsShow[10] : null;   // nor over the First Strike card
        for (Rectangle2D bp : new Rectangle2D[] { balloonOn() ? bPanA : null, balloonOn() ? bPanB : null, fsc }) {   // nor under a balloon
          if (bp != null && box.intersects((bp.getX() - ox) / scale, (bp.getY() - oy) / scale, bp.getWidth() / scale, bp.getHeight() / scale)) score += 3000;
        }
        if (spotLog != null) spotLog.add(new double[] { c.getX(), c.getY(), score });
        if (score < bestScore) { bestScore = score; best = c; }
        if (score < 250) break;   // the nearest clear of the fight and of every unit in this direction (Mark, 29 Nov 2026: "dice are rolling directly over the battling units ... we need to see the units that are battling")
      }
    }
    return best != null ? best : tc;
  }

  /** While set, diceSpot records every place it weighs ({x, y, score}). */
  List<double[]> spotLog;
  /** The places for a battle's dice, best first by {@link #diceSpot}'s weighing (none closer than half a hex to a better
   *  one): the candidates for core DiceLanding.place. */
  List<Point2D> diceCands(Game gm, Hex th, Point2D src, int n) {
    spotLog = new ArrayList<>();
    try { diceSpot(gm, th, src, n); } finally { }
    List<double[]> l = spotLog; spotLog = null;
    l.sort(Comparator.comparingDouble(a -> a[2]));
    List<Point2D> out = new ArrayList<>();
    for (double[] a : l) {
      boolean near = false; for (Point2D o : out) if (o.distance(a[0], a[1]) < R * 0.5) { near = true; break; }
      if (!near) out.add(new Point2D.Double(a[0], a[1]));
      if (out.size() >= 40) break;
    }
    if (out.isEmpty()) out.add(centre(th));
    return out;
  }
  /** Each roll's landing by core DiceLanding.place, worked out once: {Landing, Size}. */
  final Map<Game.Roll, Object[]> coreLanded = new IdentityHashMap<>();
  /** The hexes of the fight now on show (the attacker's and the target's, red and yellow, and the step's key area). */
  List<Point2D> fightHexes(Hex th, Point2D src) {
    List<Point2D> l = new ArrayList<>(keys);
    if (th != null) l.add(centre(th));
    if (src != null) l.add(src);
    if (fightA != null) l.add(fightA);
    if (fightB != null) l.add(fightB);
    return l;
  }
  /** How badly dice laid out round {@code land} cover the fight: 1000 for each die whose middle is on a hex of the fight
   *  (its middle nearer the hex's centre than 0.55 R and half a die) and 1000 more for each hex holding two or more; a die's edge on one is allowed. */
  int fightCover(Point2D land, List<Point2D> fight, int n, int per, int again, double rowW, double rowH, double dieU, double gap, double shift, int rows) {
    double x0 = land.getX() - rowW / 2 + dieU / 2, y0 = land.getY() - (rows - 1) * rowH / 2;
    int firstRows = (again + per - 1) / per, bad = 0; int[] in = new int[fight.size()];
    for (int i = 0; i < n; i++) {
      int slot = i < again ? i : i - again, row = i < again ? slot / per : firstRows + slot / per;
      double lx = x0 + (slot % per) * (dieU + gap), ly = y0 + row * rowH + (i >= again ? shift : 0);
      for (int k = 0; k < fight.size(); k++) {
        double d = fight.get(k).distance(lx, ly);
        if (d < R * 0.55 + dieU * 0.5) bad += 1000;   // the die's middle well clear of the hex's: only its edge may lie on it
        if (d < R * 0.95) in[k]++;
      }
    }
    for (int c : in) if (c >= 2) bad += 1000;
    return bad;
  }
  /** Dice that would sit on the fight are moved: tried round each of its hexes in turn, nearest first, inside the view
   *  and clear of the step's other dice (so two throws fall as two groups round the hexes). Null: where they are is fine. */
  final Map<Game.Roll, Point2D[]> clearAt = new HashMap<>();
  Point2D clearOfFight(Game.Roll r, Point2D land, Hex th, Point2D src, int n, int per, int again, double rowW, double rowH, double dieU, double gap, double shift, double halfW, double up, double down, Rectangle2D all) {
    Point2D[] was = clearAt.get(r);
    if (was != null && was[0].distance(land) < 0.5) return was[1];
    List<Point2D> fight = fightHexes(th, src);
    int rows = (again + per - 1) / per + (n - again + per - 1) / per;
    Point2D best = null;
    if (fightCover(land, fight, n, per, again, rowW, rowH, dieU, gap, shift, rows) > 0) {
      Rectangle2D view = diceView(); double bestScore = Double.MAX_VALUE;
      List<Point2D> round = new ArrayList<>(fight);
      for (Point2D c0 : round) for (int k = 0; k < 24; k++) {
        double ang = k * Math.PI / 12;
        for (double d = R * 1.4; d <= R * 7; d += R * 0.35) {
          Point2D c = new Point2D.Double(c0.getX() + Math.cos(ang) * d, c0.getY() + Math.sin(ang) * d);
          Rectangle2D box = new Rectangle2D.Double(c.getX() - halfW, c.getY() - up, halfW * 2, up + down);
          double score = fightCover(c, fight, n, per, again, rowW, rowH, dieU, gap, shift, rows) + c.distance(land) / R * 3;
          if (view != null && !view.contains(box)) score += 5000;
          if (all != null && all.intersects(box)) score += 3000;
          for (Point2D f : fight) if (box.contains(f)) score += 40;   // the caption over a hex's middle: better not
          score += unitsUnder(box, th) * 300;   // and over no other unit, while there is open ground (Mark, 1 Dec 2026)
          if (score < bestScore) { bestScore = score; best = c; }
        }
      }
    }
    if (clearAt.size() > 64) clearAt.clear();
    clearAt.put(r, new Point2D[] { land, best });
    return best;
  }
  /** How many units (not the target) lie under a box of dice. */
  int unitsUnder(Rectangle2D box, Hex th) {
    Game gm = gameSeen; if (gm == null) return 0; int c = 0;
    for (Piece p : gm.pieces()) {
      if (p.gone || p.hex == null || p.hex.equals(th)) continue;
      Point2D pc = centre(p.hex); double kk = R * 0.75;
      if (box.intersects(pc.getX() - kk, pc.getY() - kk, kk * 2, kk * 2)) c++;
    }
    return c;
  }
  /** Whether dice laid out round {@code land} would cover the target's hex or the attacker's. */
  boolean overFight(Point2D land, double halfW, double up, double down, Hex th, Point2D src) {
    Rectangle2D box = new Rectangle2D.Double(land.getX() - halfW, land.getY() - up, halfW * 2, up + down);
    Point2D tc = centre(th);
    if (box.intersects(tc.getX() - R * 0.85, tc.getY() - R * 0.85, R * 1.7, R * 1.7)) return true;
    for (Point2D kp : keys) if (box.intersects(kp.getX() - R * 1.4, kp.getY() - R * 1.4, R * 2.8, R * 2.8)) return true;
    return src != null && box.intersects(src.getX() - R * 0.85, src.getY() - R * 0.85, R * 1.7, R * 1.7);
  }
  /** The caption: the kind of combat, and with the two pictures (narrower) the attacker's dice, short ("Range 2 · 2 dice"). */
  String duelCaption() {
    if (duelCap == null || camera.mode != ccue.ui.CloseUpCamera.Mode.PAIR || duelDice <= 0) return duelCap;
    String kind = duelRange <= 1 ? I18n.t("ui.duel.close") : I18n.t("ui.duel.range", duelRange);
    return duelDice == 1 ? I18n.t("ui.duel.die", kind) : I18n.t("ui.duel.dice", kind, duelDice);
  }
  /** The places to keep the pictures off, on screen: the dice as they will land and as they lie, the volley. */
  List<Shape> duelAvoid() {
    List<Shape> l = new ArrayList<>();
    java.awt.geom.AffineTransform t = new java.awt.geom.AffineTransform(); t.translate(ox, oy); t.scale(scale, scale);
    for (Shape s : duelKeepOff) l.add(t.createTransformedShape(s));
    if (cwBounds != null) l.add(t.createTransformedShape(cwBounds));
    if (film && scopeBand != null) l.add(scopeBand);
    return l;
  }
  { camera.duelName = att -> att ? duelAtt : duelDef; camera.duelCaption = this::duelCaption; camera.avoid = this::duelAvoid; }
  /**
   * The vignette's inside (core CloseUpCamera.Scene): the battlefield painted as it is at the close-up's view, into a w x
   * h area, with the figures, the volleys and the losses falling; the dice stay on the map, drawn over the vignette.
   */
  /**
   * The close-up's picture of the board. While nothing on the board is moving it is drawn once and reused, since it paints
   * the whole battlefield at the close-up's size on every repaint (the responsiveness benchmark's profile, 22 Nov 2026:
   * the close-ups took about a sixth of the screen's time late in an 8-player game). Keyed by its view and by what it
   * shows (the game's step, the decision, the selection, the view of pieces).
   */
  void paintScene(Graphics2D g, double z, double px, double py, int w, int h) {
    Game gm = g();
    boolean still = !film && gm != null && anims.isEmpty() && moving.isEmpty() && losses.isEmpty() && dust.isEmpty() && pendingAnims == 0;
    if (!still || w <= 0 || h <= 0 || NO_SCENE_CACHE) { sceneCache.clear(); paintSceneNow(g, z, px, py, w, h); return; }
    double ds = Math.max(1, Math.min(3, Math.abs(g.getTransform().getScaleX())));
    String key = z + "|" + px + "|" + py + "|" + w + "|" + h + "|" + ds + "|" + gm.historySize() + "|" + System.identityHashCode(gm.decision())
        + "|" + selected + "|" + figures() + "|" + flipped + "|" + gm.phase();
    BufferedImage im = sceneCache.get(key);
    if (im == null) {
      im = new BufferedImage((int) Math.ceil(w * ds), (int) Math.ceil(h * ds), BufferedImage.TYPE_INT_RGB);
      Graphics2D ig = im.createGraphics();
      ig.setRenderingHints(g.getRenderingHints());
      ig.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      ig.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
      ig.scale(ds, ds);
      steadyPulse = true;
      try { paintSceneNow(ig, z, px, py, w, h); } finally { steadyPulse = false; ig.dispose(); }
      sceneCache.put(key, im);
    }
    g.drawImage(im, 0, 0, w, h, null);
  }
  /** The close-up pictures kept (a few: a duel draws two halves, and the panel settles over a few frames). */
  private final Map<String, BufferedImage> sceneCache = new LinkedHashMap<String, BufferedImage>(8, 0.75f, true) {
    @Override protected boolean removeEldestEntry(Map.Entry<String, BufferedImage> e) { return size() > 4; }
  };
  /** While a close-up's picture is kept, a flashing outline is drawn steady (it would otherwise freeze at any brightness). */
  static boolean steadyPulse;
  static final boolean NO_SCENE_CACHE = "0".equals(System.getProperty("ccaue.sceneCache"));
  void paintSceneNow(Graphics2D g, double z, double px, double py, int w, int h) {
    double fit = Math.min(w / boardW(), h / boardH()), sc = fit * z;   // core v0.34.1 sizes it by the circle (vignetteHexes)
    double s0 = scale, x0 = ox, y0 = oy;
    scale = sc; ox = (w - boardW() * sc) / 2 + px; oy = (h - boardH() * sc) / 2 + py; inVignette = true;
    try {
      g.setColor(FRAME); g.fillRect(0, 0, w, h);
      g.translate(ox, oy); g.scale(sc, sc);
      paintBoard(g); paintStates(g); paintPieces(g); paintDust(g); paintLosses(g);
      for (CombatAnim a : anims) a.paint(g, R);
    } finally { scale = s0; ox = x0; oy = y0; inVignette = false; }
  }
  /** How many pieces are drawn in a part of the screen (for placing the vignette on the clearest side). */
  /** balloonPlace for the First Strike card: also clear of these (screen) shapes, and of every unit it would touch. */
  final List<Shape> placeAvoid = new ArrayList<>(); boolean placeStrict;
  /** The units a (screen) shape would cover any part of. */
  int touched(Shape s) {
    Game gm = g(); if (gm == null) return 0;
    int n = 0; double rs = R * scale * 0.8;
    for (Piece p : gm.pieces()) if (!p.gone && p.hex != null) { Point2D c = centre(p.hex); if (s.intersects(ox + c.getX() * scale - rs, oy + c.getY() * scale - rs, rs * 2, rs * 2)) n++; }
    return n;
  }
  double crowdIn(java.awt.Shape s) {
    Game gm = g(); if (gm == null) return 0;
    int n = 0;
    for (Piece p : gm.pieces()) if (!p.gone && p.hex != null) { Point2D c = centre(p.hex); if (s.contains(ox + c.getX() * scale, oy + c.getY() * scale)) n++; }
    return n;
  }
  /** Figures stand a little larger than the picture on the block, and spread wider than blocks. */
  static final double FIG_SIZE = 1.18, FIG_SPREAD_X = 1.30, FIG_SPREAD_Y = 1.20;
  private static final Map<String, Color> frameColours = new HashMap<>();
  /** The colour of an army's blocks, read off the sticker's frame (left edge, half way down). */
  Color armyColour(Piece p) {
    return frameColours.computeIfAbsent(p.art, k -> {
      BufferedImage im = Art.get(k + ".png");
      if (im == null) return sideColor(p.side);
      int y = im.getHeight() / 2; long r = 0, gg = 0, b = 0; int n = 0;
      for (int x = 1; x < Math.max(2, im.getWidth() / 30); x++) { int c = im.getRGB(x, y); if ((c >>> 24) < 128) continue; r += (c >> 16) & 255; gg += (c >> 8) & 255; b += c & 255; n++; }
      return n == 0 ? sideColor(p.side) : new Color((int) (r / n), (int) (gg / n), (int) (b / n));
    });
  }
  // ---------------------------------------------------------------- blocks standing on the tilted ground (core v0.159.0
  // StandingBlocks, the GMT-box look of CCN UE: Mark, 30 Dec 2026, "CCM etc: have we got this look yet?")
  /** Board units a millimetre: the GMT board's 54 mm hex (core TrueSize, standard "Pieces at true size"). */
  static final double UNITS_PER_MM = ccue.ui.TrueSize.unitsPerMm(R, ccue.ui.TrueSize.GMT_HEX_MM);
  /** The blocks' printed faces (rule book page 2, Mark 30 Dec 2026: small 16x16x8, medium 21x21x8, large 26x26x8,
   *  rectangular 21x26x8 mm), told by the sticker art's size: foot 90 px, mounted 100, elephants 110 square, chariots
   *  110 x 100 (a rectangular block on its long side), Leaders 57 (a rectangular block, 21 mm across). */
  static double blockMm(BufferedImage im) {
    if (single()) return sharedKind(im).oneW();   // the One block view: 85% of the Labels view's sizes, its thickness in proportion (core v0.238.0 Kind.oneW/oneD; the art's depth is 11/79 of its face, as oneD)
    int w = im.getWidth();
    return w <= 70 ? LEADER_MM : w <= 95 ? 16 : w <= 105 ? 21 : 26;
  }
  /** The piece type of a sticker for the Labels and One block views, whose sizes are the same in every game (core
   *  PieceSizes, standard "Labels and one block at shared sizes"; Mark, 30 Dec 2026, "go with medium"): Leaders 57 px,
   *  foot 90, mounted 100, elephants and chariots 110. */
  static ccue.ui.PieceSizes.Kind sharedKind(BufferedImage im) {
    int w = im.getWidth();
    return w <= 70 ? ccue.ui.PieceSizes.Kind.LEADER : w <= 95 ? ccue.ui.PieceSizes.Kind.FOOT : w <= 105 ? ccue.ui.PieceSizes.Kind.MOUNTED : ccue.ui.PieceSizes.Kind.LARGE;
  }
  /** The shared views: one block for each unit, or the v4 counter (the label view). */
  static boolean sharedView() { return (single() || v4()) && !ViewOptions.on(Opt.FIGURES); }
  /** Where the unit, his Leader and a marker stand in the shared views: the Labels view at its own sizes with the Leader
   *  closer in (core v0.215.0, PieceSizes.labelPlaces; Mark, 31 Dec 2026, 22:29), One block as Napoleonics (core v0.238.0
   *  onePlaces: 85% of the Labels sizes with the block's sides, the unit's foot level with or below its Leader's). */
  static ccue.ui.PieceSizes.Places sharedPlaces(BufferedImage im) {
    return v4() ? ccue.ui.PieceSizes.labelPlaces(sharedKind(im), ccue.ui.PieceSizes.Kind.LEADER) : single() ? ccue.ui.PieceSizes.onePlaces(sharedKind(im), ccue.ui.PieceSizes.Kind.LEADER) : ccue.ui.PieceSizes.places(sharedKind(im), ccue.ui.PieceSizes.Kind.LEADER, false);
  }
  /** A shared view's width and height of a piece type (mm): the Labels view's own sizes, or the One block's. */
  static double sharedW(ccue.ui.PieceSizes.Kind k) { return v4() ? k.labelW() : single() ? k.oneW() : k.wMm; }
  static double sharedH(ccue.ui.PieceSizes.Kind k) { return v4() ? k.labelH() : single() ? k.oneH() : k.hMm; }
  static final double LEADER_MM = 21;
  /** The scale that draws a block's sticker art at its printed size against the hex (Mark, 30 Dec 2026: true size in
   *  every UE module, "Yes, all three games"); the same in every unit and every view of blocks. */
  static double trueScale(BufferedImage im) { return ccue.ui.TrueSize.scale(blockMm(im), im.getWidth() * (1 - ART_DEPTH_SHARE), UNITS_PER_MM, BLOCK); }
  /** The block art's depth (its top and right faces, drawn at 45 degrees): this share of the picture's width. */
  static final double ART_DEPTH_SHARE = 0.122;
  private static final Map<Long, ccue.ui.StandingBlocks> STANDING = new java.util.concurrent.ConcurrentHashMap<>();
  /** The StandingBlocks for a picture of this size (CCA's stickers come in several sizes, each with its own depth in px). */
  static ccue.ui.StandingBlocks standing(BufferedImage im) {
    return STANDING.computeIfAbsent((single() ? 1L << 40 : 0) + im.getWidth() * 100000L + im.getHeight(), k -> {
      ccue.ui.StandingBlocks.Spec s = new ccue.ui.StandingBlocks.Spec();
      int dpx = (int) Math.round(im.getWidth() * ART_DEPTH_SHARE);
      s.hexR = R; s.unitsPerMm = UNITS_PER_MM; s.pxPerMm = im.getWidth() * (1 - ART_DEPTH_SHARE) / blockMm(im);
      s.depthX = dpx; s.depthY = dpx; s.padW = dpx; s.padH = dpx; s.clear = 0;
      s.depthMm = 2 * dpx * Math.sqrt(2) / s.pxPerMm;   // the side face drawn half its depth, at 45 degrees
      s.leaderMm = LEADER_MM;   // his tall block, 21 mm across (core v0.199.3)
      return new ccue.ui.StandingBlocks(s);
    });
  }
  /** While paintPieces draws a hex tilted: the board point its upright graphics stands at; else null. */
  Point2D uprightAt;
  /** The unit being drawn has an attached leader drawn as a block behind it (tilted: his place on its ground). */
  boolean unitWithLeader;
  /** Blocks stand each on its own ground: the tilted battlefield, not the side panel's pictures. */
  boolean groundStanding() { return tilting() && uprightAt != null && !panelPaint && !figures(); }
  /** The unit's blocks' feet on the ground of its hex (mm from its centre, back first); with a leader, his place last. */
  static double[][] groundOf(Piece u, BufferedImage im, boolean leader) {
    ccue.ui.StandingBlocks sb = standing(im);
    double faceMm = blockMm(im);
    // a mounted single file at the core spacing (core v0.181.0 StandingBlocks.mountedFile, Napoleonics' cavalry; Mark,
    // 30 Dec 2026: "the spacing of the blocks is too mean. See CCN for an established standard"; "should be core")
    if (mountedFile(u)) return sb.mountedFile(shown(u), faceMm, leader, LEADER_MM);   // with his block: Napoleonics' echelon (core v0.199.3)
    return sb.ground(shown(u), twoUpStanding(u), faceMm, leader, 0, 1, LEADER_MM);
  }
  /** The foot (mm from the hex centre, as StandingBlocks.standOn takes it) of a block picture whose centre the flat view
   *  puts at (cx, cy) mm, drawn at sc board units a pixel: One block stands tilted where it lies flat, its bottom edge on
   *  the board (core v0.237.0). */
  static double[] footOf(double cx, double cy, BufferedImage im, double sc) {
    ccue.ui.StandingBlocks sb = standing(im); double mm = sc / UNITS_PER_MM;
    double w = im.getWidth() * mm, h = im.getHeight() * mm, fw = sb.spec.faceWidth(im) * mm, clear = sb.spec.clear * mm;
    return new double[] { cx - w / 2 + clear + fw / 2, cy + h / 2 - clear };
  }
  /** Mounted units (cavalry, chariots, elephants) in their single file of blocks. */
  static boolean mountedFile(Piece u) { return !u.kind.foot && !twoUp(u) && !single() && !v4() && shown(u) >= 2; }
  /** Foot units stand two up (two files side by side); mounted units, chariots and elephants in one file. */
  /** The tilted view keeps its own rule: foot with 2 or more blocks in two files (coordinator, 1 Jan 2027 19:25: the tilted
   *  multi-block view stays as it is). */
  static boolean twoUpStanding(Piece u) { return u.kind.foot && u.blocks >= 2 && !v4() && !single(); }
  static boolean twoUp(Piece u) { return u.kind.foot && u.blocks >= 2 && !(u.blocks == 2 && !u.kind.warMachine()) && !v4() && !single(); }   // 2-block foot in one column, war machines 1 + 1 (Mark, 1 Jan 2027, 17:37; core v0.241.0)
  /** The v4 counters (Mark, 24 Nov 2026: "the block icon option known from Vassal module v4.2"): one block for each unit,
   *  as the v4 module drew it, its strength as small block icons (v4.2's "Show unit blocks as: Icons") and its unit code
   *  above (v4's "Show unit code"). Figures, when on, are drawn instead. */
  static boolean v4() { return ViewOptions.on(Opt.V4_COUNTERS) && !ViewOptions.on(Opt.FIGURES); }
  /** The blocks drawn in a unit's formation: one for a v4 counter. */
  static int shown(Piece u) { return v4() || single() ? 1 : Math.max(1, Math.min(u.blocks, 6)); }
  /** One block for each unit, its strength as a number or as block icons up its side (ViewOptions SINGLE_NUMBER/ICONS;
   *  from Medieval, Mark 29 Dec 2026). Figures, when on, are drawn instead. */
  static boolean single() { return !ViewOptions.on(Opt.FIGURES) && !v4() && (ViewOptions.on(Opt.SINGLE_NUMBER) || ViewOptions.on(Opt.SINGLE_ICONS)); }
  static final double V4_SIZE = 1.22;
  static final double FILE_DX = 0.27, FILE_DY = 0.21, TWO_UP_GAP = 0.98;
  /** The scale a unit's blocks are drawn at: their printed size, never smaller for a bigger unit (core standard "Pieces
   *  at true size"; the single block too). The v4 counter keeps its own size. */
  static double blockScale(Piece u, BufferedImage im) {
    if (v4()) return ccue.ui.TrueSize.scale(sharedKind(im).labelW(), im.getWidth() * (1 - ART_DEPTH_SHARE), UNITS_PER_MM, BLOCK);   // the Labels view: its own sizes (core v0.215.0: foot 24 mm, mounted 29.3, the rest in proportion)
    return trueScale(im);   // (the One block view's shared size comes through blockMm)
  }
  /** Block centres (board units, from the hex centre), back block first. */
  static double[][] formation(Piece u, double bw, double bh) {
    int n = shown(u);
    if (flatNow != null && flatFor == u && flatNow.blocks.length == n) {   // the flat Blocks view: core FlatBlocks' places (mm)
      double[][] f = new double[n][];
      for (int i = 0; i < n; i++) f[i] = new double[] { flatNow.blocks[i][0] * UNITS_PER_MM, flatNow.blocks[i][1] * UNITS_PER_MM };
      return f;
    }
    double dx = bw * FILE_DX, dy = bh * FILE_DY;
    if (twoUp(u)) {
      int deep = (n + 1) / 2; double gap = bw * TWO_UP_GAP;
      double cx = (gap + (deep - 1) * dx) / 2, cy = -(deep - 1) * dy / 2;
      List<double[]> l = new ArrayList<>();
      for (int k = deep - 1; k >= 0; k--) for (int col = 0; col < 2; col++) { int idx = k * 2 + col; if (idx >= n) continue; l.add(new double[] { col * gap + k * dx - cx, -k * dy - cy }); }
      return l.toArray(new double[0][]);
    }
    double[][] f = new double[n][];
    for (int i = 0; i < n; i++) { int j = n - 1 - i; f[i] = new double[] { (j - (n - 1) / 2.0) * dx, -(j - (n - 1) / 2.0) * dy }; }
    return f;
  }
  // ---------------------------------------------------------------- the flat Blocks view's layout (core v0.241.0)
  /** Ancients' spacing for core FlatBlocks: the approved v12 sheet (Mark, 1 Jan 2027, 17:30-18:40; core FlatBlocksTest.ancients()). */
  static ccue.ui.FlatBlocks.Spec flatSpec() {
    ccue.ui.FlatBlocks.Spec s = new ccue.ui.FlatBlocks.Spec();
    s.stepXmm = 0; s.stepYmm = 0; s.stepXshare = FILE_DX; s.stepYshare = FILE_DY; s.fit = false; s.kMax = 1; s.kMaxMounted = 1;
    s.kFileByN = new double[] { 1, 2.1, 2.1, 1.65, 1.35, 1.35, 1.35 }; s.twoUpKx = 2.0; s.twoUpKy = 1.7; s.twoUpGapFace = 0; s.twoUpGapShare = 1.18;
    s.leaderFollowsSpread = false; s.leaderGapShare = 0.98; s.leaderTwoUpX = 0.35; s.leaderTwoUpY = 0.30; s.leaderFileX = 0.30; s.leaderFileY = 0.46;
    s.markerMm = 16; s.centreGroup = true;
    return s;
  }
  static final ccue.ui.FlatBlocks FLAT = new ccue.ui.FlatBlocks(flatSpec());
  /** The hex being drawn in the flat Blocks view: its layout and the unit it is for (null: none). */
  static ccue.ui.FlatBlocks.Layout flatNow; static Piece flatFor;
  /** The flat Blocks view: blocks, not tilted, figures, v4 counters or one block a unit. */
  boolean flatBlocks() { return !tilting() && !figures() && !v4() && !single(); }
  /** A unit drawn with the special unit marker behind it (the v4.3 module's red star): a special unit, not one whose
   *  badge is its bow. */
  static boolean specialMarked(Piece u) { return u != null && !u.isLeader() && u.special != null && !u.bowArmed() && Art.get("marker_special.png") != null; }
  /** A base block in the hex (Expansion rules: a Baggage Wagon, or a Wagon Laager while its rule is in effect), or null. */
  BufferedImage baseArt(Game gm, Hex h) {
    Piece w = gm.wagonAt(h);
    if (w != null && !w.ship && !w.gone) return Art.get("baggage.png");
    if (gm.board.terrain(h) == Board.Terrain.LAAGER && gm.laagerSide() != null) return Art.get("laager.png");
    return null;
  }
  /** The hex's pieces as core FlatBlocks asks for them: sizes in mm as they are drawn. */
  ccue.ui.FlatBlocks.Ask flatAsk(Piece u, Piece l, boolean base) {
    ccue.ui.FlatBlocks.Ask a = new ccue.ui.FlatBlocks.Ask();
    BufferedImage ui = u == null ? null : art(u);
    if (u != null && ui != null) {
      double sc = blockScale(u, ui), w = ui.getWidth() * sc / UNITS_PER_MM, hh = ui.getHeight() * sc / UNITS_PER_MM;
      a.n = shown(u); a.picW = w; a.picH = hh; a.faceW = w * (1 - ART_DEPTH_SHARE); a.sideX = w * ART_DEPTH_SHARE; a.clear = 0;
      a.twoUp = twoUp(u); a.mounted = !u.kind.foot; a.warMachine = u.kind.warMachine();
      a.marker = specialMarked(u);
    }
    if (l != null) {
      BufferedImage li = art(l);
      if (li != null) { if (leaderTallBlock()) li = tallBlockArt(l, li); double sc = leaderScale(l, li, u != null); a.leaderW = li.getWidth() * sc / UNITS_PER_MM; a.leaderH = li.getHeight() * sc / UNITS_PER_MM; }
    }
    a.base = base;
    return a;
  }
  /** The base block (the wagon block, Baggage Wagon or Wagon Laager side up) at face (left, top, width, height; mm from
   *  the hex centre p): its sticker face-on, its edges to the bottom and right, as the v4.3 module's flat wagon (core
   *  FlatBlocks Layout.base; Mark, 1 Jan 2027, 18:01). Returns the outline's box in board units. */
  java.awt.geom.Rectangle2D paintBaseBlock(Graphics2D g0, BufferedImage im, Point2D p, double[] face) {
    double u = UNITS_PER_MM, x0 = p.getX() + face[0] * u, fy = p.getY() + face[1] * u, W = face[2] * u, fb = fy + face[3] * u, e = FLAT.spec.baseEdgeMm * u;
    Graphics2D g = (Graphics2D) g0.create();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    java.awt.geom.Rectangle2D fc = new java.awt.geom.Rectangle2D.Double(x0, fy, W, fb - fy);
    java.awt.geom.Path2D bt = new java.awt.geom.Path2D.Double(); bt.moveTo(x0, fb); bt.lineTo(x0 + W, fb); bt.lineTo(x0 + W + e, fb + e); bt.lineTo(x0 + e, fb + e); bt.closePath();
    java.awt.geom.Path2D rt = new java.awt.geom.Path2D.Double(); rt.moveTo(x0 + W, fy); rt.lineTo(x0 + W + e, fy + e); rt.lineTo(x0 + W + e, fb + e); rt.lineTo(x0 + W, fb); rt.closePath();
    g.setColor(new Color(12, 12, 12)); g.fill(bt); g.setColor(new Color(30, 30, 30)); g.fill(rt);
    g.setPaint(new GradientPaint((float) x0, (float) fy, new Color(60, 60, 60), (float) (x0 + W), (float) fb, new Color(22, 22, 22))); g.fill(fc);
    if (im != null) {   // the sticker's picture inside its black frame (the art's face less its drawn side and margin)
      double m2 = 2.2 * 21 / 24.9 * u; BufferedImage st = im.getWidth() >= 95 && im.getHeight() >= 96 ? im.getSubimage(4, 15, 91, 81) : im;
      g.drawImage(st, (int) Math.round(x0 + m2), (int) Math.round(fy + m2), (int) Math.round(W - 2 * m2), (int) Math.round(fb - fy - 2 * m2), null);
    }
    g.setColor(new Color(0, 0, 0, 160)); g.setStroke(new BasicStroke(0.8f)); g.draw(bt); g.draw(rt); g.draw(fc);
    g.dispose();
    return new java.awt.geom.Rectangle2D.Double(x0, fy, W + e, fb - fy + e);
  }
  /** The flat Blocks layout of the hex this unit stands in, outside painting (a Leader's marks and moves go to where the
   *  painted Leader stands). */
  ccue.ui.FlatBlocks.Layout flatLayoutAt(Piece u) {
    Game gm = g(); if (gm == null || u == null || u.hex == null) return null;
    Piece l = gm.leaderAt(u.hex); if (l != null && gm.hidden(l) && !c.canAct(l.side)) l = null;
    if (l == null) l = anyLeaderFor(u);
    return FLAT.solve(flatAsk(u, l, baseArt(gm, u.hex) != null));
  }
  /** Some Leader of the unit's side, to size a Leader who is coming to join it (the Leader art is one size a side). */
  Piece anyLeaderFor(Piece u) { for (Piece p : g().pieces()) if (p.isLeader() && p.side == u.side && art(p) != null) return p; return null; }
  // ---------------------------------------------------------------- the One block view's layout (core v0.243.0)
  /** The hex being drawn in the One block view: its places (core OneBlockLayout) and the unit they are for. */
  static ccue.ui.OneBlockLayout.Places oneNow; static Piece oneFor; static boolean oneTilted;
  /** The board's foreshortening on the tilted board (45 degrees, as core OneBlockTilt). */
  static final double ONE_COS = Math.sqrt(0.5);
  /** The One block view, not figures. */
  static boolean oneView() { return single() && !ViewOptions.on(Opt.FIGURES); }
  /** The Labels view, not figures: its pieces placed by core LabelLayout (v0.244.0; Mark approved the labels sheet for
   *  all five games, 1 Jan 2027, 21:48), the same model as One block at the Labels sizes, never tilted. */
  static boolean labelsView() { return v4() && !ViewOptions.on(Opt.FIGURES); }
  /** The hex's pieces as core OneBlockLayout asks for them (Mark approved the layouts 1 Jan 2027, 15:51 and 17:15). */
  ccue.ui.OneBlockLayout.Places onePlaces(Piece u, Piece l, boolean base, boolean tilted) {
    BufferedImage ui = u == null ? null : art(u);
    ccue.ui.PieceSizes.Kind k = ui == null ? null : sharedKind(ui);
    if (k == ccue.ui.PieceSizes.Kind.LEADER) k = ccue.ui.PieceSizes.Kind.FOOT;
    ccue.ui.OneBlockLayout.Mix m = new ccue.ui.OneBlockLayout.Mix(k, l != null, specialMarked(u) ? ccue.ui.OneBlockLayout.Marker.SQUARE : ccue.ui.OneBlockLayout.Marker.NONE, false, base, tilted);
    return labelsView() ? ccue.ui.LabelLayout.get(m) : ccue.ui.OneBlockLayout.get(m);   // Labels: core LabelLayout, the same mix
  }
  /** A base block alone, tilted: its near edge's centre (mm from the hex centre), from core's table (v0.243.2). */
  static double[] baseAloneTilted() { return ccue.ui.OneBlockLayout.get(new ccue.ui.OneBlockLayout.Mix(null, false, ccue.ui.OneBlockLayout.Marker.NONE, false, true, true)).base; }
  /** The One block Leader's face centre (board units from p, the hex centre; tilted, in the hex's upright frame: his
   *  foot on the ground, his face half his height above it, carried right when he stands on the base block). */
  Point2D oneLeaderAt(Point2D p) {
    double[] lp = oneNow.leader;
    if (!oneTilted || uprightAt == null) return new Point2D.Double(p.getX() + lp[0] * UNITS_PER_MM, p.getY() + lp[1] * UNITS_PER_MM);
    Point2D hc = uprightAt;   // the hex centre on the board (p may be 0,0 when an offset is asked)
    Point2D tf = tilt.toTilt(hc.getX() + lp[0] * UNITS_PER_MM, hc.getY() + lp[1] * UNITS_PER_MM);
    Point2D foot = tilt.toBoardUpright(tf.getX(), tf.getY(), uprightAt);
    double x = foot.getX() + ccue.ui.OneBlockLayout.onBase(oneNow, lp[1], ONE_COS) * UNITS_PER_MM, y = foot.getY() - ccue.ui.PieceSizes.Kind.LEADER.oneH() * UNITS_PER_MM / 2;
    return new Point2D.Double(x - hc.getX() + p.getX(), y - hc.getY() + p.getY());
  }
  /** Tilted One block: a ground place (mm from the hex centre) as a point in the hex's upright frame (board units). */
  static Point2D oneGround(double x, double y) { return new Point2D.Double(x * UNITS_PER_MM, y * ONE_COS * UNITS_PER_MM); }
  /** The One block base block (a Leader block laid flat: Baggage Wagon or Wagon Laager side up). Flat: at its top's
   *  centre c (mm from the hex centre p), its top in the blocks' drawn depth, its thickness below the near edge and the
   *  right side. Tilted (g0 the board): lying on the board, its near edge's centre at c, its front face standing. */
  void paintOneBase(Graphics2D g00, BufferedImage im, Point2D p, double[] c, boolean tilted) {
    if (c == null) return;
    if (labelsView()) { paintLabelBase(g00, im, p, c); return; }
    if (tilted) { paintTiltBase(g00, im, p, c); return; }
    Graphics2D g0 = tilted ? new ProjectingGraphics((Graphics2D) g00.create(), tilt, ProjectingGraphics.Mode.PLANE) : g00;
    double u = UNITS_PER_MM, W = ccue.ui.OneBlockLayout.baseW(), H = ccue.ui.OneBlockLayout.baseH(), T = ccue.ui.OneBlockLayout.baseT();
    BufferedImage st = im == null ? null : im.getWidth() >= 95 && im.getHeight() >= 96 ? im.getSubimage(4, 15, 91, 81) : im;
    Graphics2D g = (Graphics2D) g0.create();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    g.translate(p.getX(), p.getY()); g.scale(u, u);
    double[] q = new double[8]; int i = 0;
    java.awt.geom.Path2D top;
    if (!tilted) {
      for (java.awt.geom.PathIterator it = ccue.ui.OneBlockLayout.baseTop(c[0], c[1]).getPathIterator(null); !it.isDone() && i < 8; it.next()) { double[] a = new double[6]; if (it.currentSegment(a) != java.awt.geom.PathIterator.SEG_CLOSE) { q[i++] = a[0]; q[i++] = a[1]; } }
    } else {   // on the board: its top a rectangle, the near edge at c
      double x0 = c[0] - W / 2, y1 = c[1], y0 = c[1] - H;
      q = new double[] { x0, y0, x0 + W, y0, x0 + W, y1, x0, y1 };
    }
    // corners: 0 far left, 1 far right, 2 near right, 3 near left
    top = new java.awt.geom.Path2D.Double(); top.moveTo(q[0], q[1]); top.lineTo(q[2], q[3]); top.lineTo(q[4], q[5]); top.lineTo(q[6], q[7]); top.closePath();
    double t = tilted ? T / ONE_COS : T;   // its thickness (tilted: standing up, drawn on the board's foreshortened plane)
    java.awt.geom.Path2D front = new java.awt.geom.Path2D.Double(); front.moveTo(q[6], q[7]); front.lineTo(q[4], q[5]); front.lineTo(q[4], q[5] + t); front.lineTo(q[6], q[7] + t); front.closePath();
    java.awt.geom.Path2D side = new java.awt.geom.Path2D.Double(); side.moveTo(q[2], q[3]); side.lineTo(q[4], q[5]); side.lineTo(q[4], q[5] + t); side.lineTo(q[2], q[3] + t); side.closePath();
    double sx = tilted ? 0.6 * T : 0;   // tilted: its thickness drawn up and to the right, so its right side shows as the Leader block's does (Mark, 1 Jan 2027, 21:21: "more right edge")
    if (tilted) {
      java.awt.geom.AffineTransform up = java.awt.geom.AffineTransform.getTranslateInstance(sx, -t); top = new java.awt.geom.Path2D.Double(up.createTransformedShape(top));
      front = new java.awt.geom.Path2D.Double(); front.moveTo(q[6], q[7]); front.lineTo(q[4], q[5]); front.lineTo(q[4] + sx, q[5] - t); front.lineTo(q[6] + sx, q[7] - t); front.closePath();
      side = new java.awt.geom.Path2D.Double(); side.moveTo(q[4], q[5]); side.lineTo(q[2], q[3]); side.lineTo(q[2] + sx, q[3] - t); side.lineTo(q[4] + sx, q[5] - t); side.closePath();
    }
    g.setColor(new Color(30, 30, 30)); g.fill(side); g.setColor(new Color(14, 14, 14)); g.fill(front);
    g.setColor(new Color(40, 40, 40)); g.fill(top);
    if (st != null) {   // the sticker on its top, inside a black frame
      java.awt.geom.Rectangle2D tb = top.getBounds2D(); double m = 0.9;
      double ox = q[6] + sx, oy = q[7] - (tilted ? t : 0), exx = (q[4] - q[6]) / W, exy = (q[5] - q[7]) / W, eyx = (q[0] - q[6]) / H, eyy = (q[1] - q[7]) / H;
      // image (0,0) at the far-left corner: x along the far edge, y towards the near edge
      java.awt.geom.AffineTransform at = new java.awt.geom.AffineTransform(exx, exy, -eyx, -eyy, ox + eyx * H, oy + eyy * H);
      at.translate(m, m); at.scale((W - 2 * m) / st.getWidth(), (H - 2 * m) / st.getHeight());
      Graphics2D gi = (Graphics2D) g.create(); gi.clip(top); gi.drawImage(st, at, null); gi.dispose();
    }
    g.setColor(new Color(0, 0, 0, 170)); g.setStroke(new BasicStroke(0.15f)); g.draw(top); g.draw(front); g.draw(side);
    g.dispose(); if (g0 != g00) g0.dispose();
  }
  /** Tilted views: the base block as the approved picture (Mark, 1 Jan 2027, 17:15, base-block-black-half-lean.png; 21:21
   *  "more right edge", 21:22 left and right edges at the same angle): standing where its near edge's centre c (mm from
   *  the hex centre p) lies on the board, sized as the board is there; its front face an upright rectangle the block's
   *  full thickness, its top a parallelogram leaning right by half its drawn depth (the same lean at every hex, as the
   *  standing blocks' side faces), its right side a dark face along that lean; the sticker inside an even black border. */
  void paintTiltBase(Graphics2D g00, BufferedImage im, Point2D p, double[] c) {
    double u = UNITS_PER_MM, W = ccue.ui.OneBlockLayout.baseW(), H = ccue.ui.OneBlockLayout.baseH(), T = ccue.ui.OneBlockLayout.baseT();
    double Hd = H * ONE_COS, L = ccue.ui.OneBlockLayout.LEAN * Hd;
    BufferedImage st = im == null ? null : im.getWidth() >= 95 && im.getHeight() >= 96 ? im.getSubimage(4, 15, 91, 81) : im;
    Point2D at = new Point2D.Double(p.getX() + c[0] * u, p.getY() + c[1] * u);
    Graphics2D g = (Graphics2D) g00.create();
    g.transform(tilt.upright(at)); g.translate(at.getX(), at.getY()); g.scale(u, u);
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    double x0 = -W / 2, x1 = W / 2;
    java.awt.geom.Path2D top = new java.awt.geom.Path2D.Double(); top.moveTo(x0, -T); top.lineTo(x1, -T); top.lineTo(x1 + L, -T - Hd); top.lineTo(x0 + L, -T - Hd); top.closePath();
    java.awt.geom.Path2D front = new java.awt.geom.Path2D.Double(); front.moveTo(x0, -T); front.lineTo(x1, -T); front.lineTo(x1, 0); front.lineTo(x0, 0); front.closePath();
    java.awt.geom.Path2D side = new java.awt.geom.Path2D.Double(); side.moveTo(x1, -T); side.lineTo(x1 + L, -T - Hd); side.lineTo(x1 + L, -Hd); side.lineTo(x1, 0); side.closePath();
    g.setColor(new Color(44, 44, 44)); g.fill(side); g.setColor(new Color(16, 16, 16)); g.fill(front);
    g.setColor(new Color(34, 34, 34)); g.fill(top);
    if (st != null) {   // the sticker on its top, inside an even black border
      double m = 1.0, ky = (Hd - 2 * m * ONE_COS) / Hd;
      double ox = x0 + L + m - L * (m * ONE_COS / Hd), oy = -T - Hd + m * ONE_COS;   // its far-left corner, inset
      java.awt.geom.AffineTransform tr = new java.awt.geom.AffineTransform((W - 2 * m) / st.getWidth(), 0, -L * ky / st.getHeight(), Hd * ky / st.getHeight(), ox, oy);
      Graphics2D gi = (Graphics2D) g.create(); gi.clip(top); gi.drawImage(st, tr, null); gi.dispose();
    }
    g.setColor(new Color(0, 0, 0, 170)); g.setStroke(new BasicStroke(0.15f)); g.draw(top); g.draw(front); g.draw(side);
    g.dispose();
  }
  /** Labels: the base block face-on, centred at c (mm from p), core LabelLayout's size: the One block flat view's black
   *  block with the sticker inset inside a clear black border, bevelled (core Bevel), as on the approved labels sheet. */
  void paintLabelBase(Graphics2D g0, BufferedImage im, Point2D p, double[] c) {
    double W = ccue.ui.LabelLayout.baseW(), H = ccue.ui.LabelLayout.baseH(), x = p.getX() + (c[0] - W / 2) * UNITS_PER_MM, y = p.getY() + (c[1] - H / 2) * UNITS_PER_MM;
    BufferedImage face = LABEL_BASES.computeIfAbsent(im, st0 -> {
      int k = 12, pw = (int) Math.round(W * k), ph = (int) Math.round(H * k);
      BufferedImage f = new BufferedImage(pw, ph, BufferedImage.TYPE_INT_ARGB); Graphics2D fg = f.createGraphics();
      fg.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC); fg.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      fg.setColor(new Color(34, 34, 34)); fg.fillRect(0, 0, pw, ph);
      BufferedImage st = st0 == null ? null : st0.getWidth() >= 95 && st0.getHeight() >= 96 ? st0.getSubimage(4, 15, 91, 81) : st0;
      int m = (int) Math.round(0.064 * pw);   // a clear black border all round, as the approved labels sheet (12 of its 188 px)
      if (st != null) fg.drawImage(st, m, m, pw - 2 * m, ph - 2 * m, null);
      fg.dispose(); return ccue.ui.Bevel.of(f);
    });
    drawSmooth(g0, face, x, y, W * UNITS_PER_MM, H * UNITS_PER_MM);
  }
  static final java.util.Map<BufferedImage, BufferedImage> LABEL_BASES = java.util.Collections.synchronizedMap(new java.util.IdentityHashMap<>());
  /** Labels: a label face-on with core's bevel (PieceLook.labelCounterBevelled, standards "Labels layout"): the sticker's
   *  front face (as drawLabelFace) filling it. */
  void paintLabelBevelled(Graphics2D g, BufferedImage face, Color frame, double x, double y, double w, double h) {
    ccue.ui.PieceLook.labelCounterBevelled(g, face, frame, x, y, w, h, 0, 0, (gg, im, ax, ay, aw, ah) -> drawSmooth(gg, im, ax, ay, aw, ah));
  }
  /** The sticker's front face (its left and lower 1 - ART_DEPTH_SHARE), kept per picture. */
  static BufferedImage labelFacePicture(BufferedImage im) {
    return LABEL_FACES.computeIfAbsent(im, a -> { int W = a.getWidth(), H = a.getHeight(), sw = (int) Math.round(W * (1 - ART_DEPTH_SHARE)), sh = (int) Math.round(H * (1 - ART_DEPTH_SHARE));
      BufferedImage f = new BufferedImage(Math.max(1, sw), Math.max(1, sh), BufferedImage.TYPE_INT_ARGB); Graphics2D fg = f.createGraphics(); fg.drawImage(a, 0, 0, sw, sh, 0, H - sh, sw, H, null); fg.dispose(); return f; });
  }
  static final java.util.Map<BufferedImage, BufferedImage> LABEL_FACES = java.util.Collections.synchronizedMap(new java.util.IdentityHashMap<>());
  /** The One block special unit marker (the v4.3 module's red star, core Bevel), square, at c (mm; tilted: on the board). */
  void paintOneMarker(Graphics2D g0, Point2D p, double[] c, boolean tilted) {
    BufferedImage im = Art.get("marker_special.png"); if (im == null || c == null) return;
    double s = ccue.ui.PieceSizes.Kind.MARKER.wMm * UNITS_PER_MM, x = p.getX() + c[0] * UNITS_PER_MM, y = p.getY() + c[1] * UNITS_PER_MM;
    Graphics2D g = tilted ? new ProjectingGraphics((Graphics2D) g0.create(), tilt, ProjectingGraphics.Mode.PLANE) : (Graphics2D) g0.create();   // tilted: lying on the board
    drawSmooth(g, ccue.ui.Bevel.of(im), x - s / 2, y - s / 2, s, s);
    g.dispose();
  }
  /** Tilted Blocks view (not One block, figures or Labels). */
  boolean tiltBlocks() { return g() != null && tilting() && !single() && !figures() && !v4(); }
  /** Tilted Blocks, this hex: the base block's near edge's centre (mm from the hex centre), or null. */
  static double[] tiltBase; static Piece tiltMarkFor;
  /** How far right a foot on the base block is carried along its lean (core OneBlockLayout's rule). */
  static double onTiltBase(double[] foot) {
    if (tiltBase == null || foot[1] > tiltBase[1] + 0.01 || foot[1] < tiltBase[1] - ccue.ui.OneBlockLayout.baseH() || Math.abs(foot[0] - tiltBase[0]) > ccue.ui.OneBlockLayout.baseW() / 2 + 6) return 0;
    return ccue.ui.OneBlockLayout.LEAN * (tiltBase[1] - foot[1]) * ONE_COS;
  }
  /**
   * Tilted Blocks (trial, 1 Jan 2027): the base block (Baggage Wagon, Wagon Laager) lies on the board under the unit and
   * its Leader, 3.5 mm thick, the front blocks' feet across it, as the approved tilted One block view; the special unit
   * marker (the v4.3 red star, core Bevel) lies on the board beside or behind the blocks where it shows whole, 1.5 mm
   * clear of them, in front only if nothing else fits (Mark's rule for the tilted One block view).
   */
  double[] tiltPieces(Graphics2D g0, Game gm, Piece u, Piece l, Point2D p, BufferedImage baseIm, Piece bw, Decision d) {
    double[] pair = null;
    BufferedImage im = u != null ? art(u) : null;
    boolean withL = u != null && l != null && leaderAsBlock();
    List<double[]> feet = new ArrayList<>(); List<Double> widths = new ArrayList<>();
    if (im != null) {
      double[][] gr = groundOf(u, im, withL && !(TILT_LEADER_STANDARD && leaderPennant() && !twoUp(u)));
      double fw = blockMm(im);
      for (int k = 0; k < gr.length; k++) { feet.add(gr[k]); widths.add(k < shown(u) ? fw : LEADER_MM); }
    } else if (l != null) {
      BufferedImage li = art(l); double w = li == null ? LEADER_MM : LEADER_MM;
      double[] f0 = li == null ? new double[] { 0, 6 } : standing(li).ground(1, false, w, false, 0, 1)[0];
      feet.add(f0); widths.add(LEADER_MM);
    }
    double W = ccue.ui.OneBlockLayout.baseW(), H = ccue.ui.OneBlockLayout.baseH();
    if (baseIm != null && !feet.isEmpty()) {
      double front = -1e9, sx = 0; int nf = 0;
      for (double[] f : feet) front = Math.max(front, f[1]);
      for (int k = 0; k < feet.size(); k++) if (feet.get(k)[1] >= front - 1) { sx += feet.get(k)[0]; nf++; }
      double minX = 1e9, maxX = -1e9; for (int k = 0; k < feet.size(); k++) { minX = Math.min(minX, feet.get(k)[0] - widths.get(k) / 2); maxX = Math.max(maxX, feet.get(k)[0] + widths.get(k) / 2); }
      double cx = Math.max(-27 + W / 2, Math.min(27 - W / 2 - 3, (minX + maxX) / 2)), near = Math.min(27 + 1, front + 0.55 * H);   // the front blocks stand across its middle, so most of it shows
      tiltBase = new double[] { cx, near };
      paintOneBase(g0, baseIm, p, tiltBase, true);
      if (bw != null) wagonOutline(g0, bw, d, p, tiltBase, true);
    }
    if (u != null && specialMarked(u) && im != null) {
      double s = ccue.ui.PieceSizes.Kind.MARKER.wMm, half = s / 2, gap = 1.5, c30 = Math.cos(Math.PI / 6), rr = 31.18 - 1 / c30, hx = rr * c30, over = 3;
      double ih = im.getHeight() * trueScale(im) / UNITS_PER_MM;
      List<double[]> hide = new ArrayList<>();
      double minX = 1e9, maxX = -1e9, front = -1e9, back = 1e9;
      for (int k = 0; k < feet.size(); k++) {
        double[] f0 = feet.get(k), f = { f0[0] + onTiltBase(f0), f0[1] }; double w = widths.get(k), hh = k < shown(u) ? ih : ih * 1.3, side = w * 0.12;
        hide.add(new double[] { f[0] - w / 2, f[1] - w * 0.12 - hh, f[0] + w / 2 + side, f[1] });   // footprint and the ground it hides (a 45 degree board)
        minX = Math.min(minX, f[0] - w / 2); maxX = Math.max(maxX, f[0] + w / 2 + side); front = Math.max(front, f[1]); back = Math.min(back, f[1] - w * 0.12 - hh);
      }
      double best = 1e18; double[] spot = null;
      for (double cy = -31; cy <= 31; cy += 0.5) for (double cx = -31; cx <= 31; cx += 0.5) {
        boolean ok = true;
        for (double x : new double[] { cx - half, cx + half }) for (double y : new double[] { cy - half, cy + half })
          if (Math.abs(x) > hx + over || Math.abs(x) / Math.sqrt(3) + Math.abs(y) > rr + over / c30) ok = false;
        if (!ok) continue;
        boolean onB = tiltBase != null && cx + half > tiltBase[0] - W / 2 && cx - half < tiltBase[0] + W / 2 && cy + half > tiltBase[1] - H && cy - half < tiltBase[1] + 1;
        boolean wholeOnB = onB && cx - half >= tiltBase[0] - W / 2 + 0.5 && cx + half <= tiltBase[0] + W / 2 - 0.5 && cy - half >= tiltBase[1] - H + 0.5 && cy + half <= tiltBase[1] - 0.5;
        if (onB && !wholeOnB) continue;   // on the base block wholly, or off it
        int all = 0, shownN = 0, near = 0, out = 0; double lift = onB ? ccue.ui.OneBlockLayout.baseT() / ONE_COS : 0;
        for (int a = 0; a < 9; a++) for (int b = 0; b < 9; b++) {
          double x = cx - half + s * (a + 0.5) / 9, y = cy - half + s * (b + 0.5) / 9 - lift; all++;
          boolean hid = false, close = false;
          for (double[] hr : hide) { if (x > hr[0] && x < hr[2] && y > hr[1] && y < hr[3]) hid = true; if (x > hr[0] - gap && x < hr[2] + gap && y > hr[1] - gap && y < hr[3] + gap) close = true; }
          if (!hid) shownN++; if (close) near++;
          if (Math.abs(x) > hx || Math.abs(x) / Math.sqrt(3) + Math.abs(y) > rr) out++;
        }
        double dx = Math.max(0, Math.max(minX - (cx + half), (cx - half) - maxX)), dy = Math.max(0, Math.max(back - (cy + half), (cy - half) - front));
        double cost = (near == 0 ? 0 : 5000 + (all - shownN) * 100000.0 / all) + out * 3000.0 / all + (cy > front ? 2000 : 0) + (onB ? 1000 : 0) + Math.hypot(dx, dy) + (cx > (minX + maxX) / 2 ? 0.5 : 0);
        if (cost < best) { best = cost; spot = new double[] { cx, cy }; }
      }
      if (spot != null) {
        boolean onB = tiltBase != null && Math.abs(spot[0] - tiltBase[0]) < W / 2 && spot[1] < tiltBase[1] && spot[1] > tiltBase[1] - H;
        if (onB) spot = new double[] { spot[0], spot[1] - ccue.ui.OneBlockLayout.baseT() / ONE_COS };   // lying on the base block's top
        if (l == null && tiltBase == null) {   // no Leader: the unit and its marker centred in the hex together, as seen (core CentredPair)
          List<double[]> seen = new ArrayList<>(hide), foot = new ArrayList<>();
          for (int k = 0; k < feet.size(); k++) { double[] f = feet.get(k); double w = widths.get(k); foot.add(new double[] { f[0] - w / 2, f[1] - w * 0.12, f[0] + w / 2 + w * 0.12, f[1] }); }
          double[] mk = { spot[0] - half, spot[1] - half, spot[0] + half, spot[1] + half }; seen.add(mk); foot.add(mk);
          double[] sh = ccue.ui.CentredPair.shift(seen, foot, 31.18);
          if (Math.abs(sh[0]) + Math.abs(sh[1]) >= 0.05) { pair = sh; spot = new double[] { spot[0] + sh[0], spot[1] + sh[1] }; }
        }
        paintOneMarker(g0, p, spot, true); tiltMarkFor = u;
      }
    }
    return pair;
  }
  /** The special unit marker (the v4.3 module's red star, core Bevel) at c (mm from p), behind the Leader and the blocks. */
  void paintSpecialMarker(Graphics2D g, Point2D p, double[] c) {
    BufferedImage im = Art.get("marker_special.png"); if (im == null || c == null) return;
    double s = FLAT.spec.markerMm * UNITS_PER_MM, x = p.getX() + c[0] * UNITS_PER_MM - s / 2, y = p.getY() + c[1] * UNITS_PER_MM - s / 2;
    drawSmooth(g, ccue.ui.Bevel.of(im), x, y, s, s);
  }
  /** Where an attached leader stands (offset from the hex centre): tucked in behind the unit, its top showing. */
  Point2D leaderOffset(Piece u) {
    BufferedImage im = art(u);
    if (oneNow != null && oneFor == u && oneNow.leader != null) { Point2D a = oneLeaderAt(new Point2D.Double(0, 0)); return a; }   // One block: core OneBlockLayout
    if (sharedView() && im != null) return sharedPlaces(im).leader(UNITS_PER_MM);   // behind, at the upper right (core v0.195.0)
    ccue.ui.FlatBlocks.Layout fl = flatNow != null && flatFor == u ? flatNow : flatBlocks() && im != null ? flatLayoutAt(u) : null;
    if (fl != null && fl.leader != null) return new Point2D.Double(fl.leader[0] * UNITS_PER_MM, fl.leader[1] * UNITS_PER_MM);   // flat Blocks: core FlatBlocks
    if (im == null) return new Point2D.Double(-R * 0.45, -R * 0.42);
    double sc = blockScale(u, im), iw = im.getWidth() * sc, ih = im.getHeight() * sc;
    int n = shown(u);
    double dx = iw * FILE_DX, dy = ih * FILE_DY;
    if (twoUp(u)) {
      int deep = (n + 1) / 2; double gap = iw * TWO_UP_GAP, cx = (gap + (deep - 1) * dx) / 2, cy = -(deep - 1) * dy / 2;
      return new Point2D.Double(deep * dx - cx - iw * 0.35, -deep * dy - cy - ih * 0.30);
    }
    return new Point2D.Double(-(n - 1) / 2.0 * dx - iw * 0.30, -(n - 1) / 2.0 * dy - ih * 0.46);
  }
  Point2D leaderSpot(Point2D p, Piece u) {
    if (u == null) return p;
    if (figures()) return new Point2D.Double(p.getX(), p.getY() - R * 0.58);   // figures: the leader in the centre, at the hex's apex above his unit (Mark, 30 Dec 2026: "centre for figures (in the apex)")
    Point2D o = leaderOffset(u);
    return new Point2D.Double(p.getX() + o.getX(), p.getY() + o.getY());
  }
  static final double LEADER_ATTACHED = 0.85, LEADER_ALONE = 1.05, LEADER_ATTACHED_SHARE = 0.92;
  /** A Leader block's scale: as wide as a unit's block (Opt.LEADER_BLOCKS; Mark, 29 Dec 2026: "leaders on full blocks is
   *  more immersive too") or the smaller Leader block. Figures and v4 counters keep their own. */
  static double leaderScale(Piece l, BufferedImage im, boolean attached) {
    if (sharedView() && im != null) return sharedW(ccue.ui.PieceSizes.Kind.LEADER) * UNITS_PER_MM / im.getWidth();   // his tall block's width (the Labels view's own size there)
    if (!ViewOptions.on(Opt.LEADER_BLOCKS) || v4() || ViewOptions.on(Opt.FIGURES)) return attached ? LEADER_ATTACHED : LEADER_ALONE;
    // his rectangular block at its printed 21 mm, a little smaller when tucked in behind his unit
    if (im != null && leaderTallBlock()) return ccue.ui.TrueSize.scale(LEADER_MM, tallBlockArt(l, im).getWidth() * (1 - ART_DEPTH_SHARE), UNITS_PER_MM, LEADER_ALONE);   // his tall block, 21 mm across
    return ccue.ui.TrueSize.scale(LEADER_MM * (attached ? LEADER_ATTACHED_SHARE : 1.0), (im == null ? 57 : im.getWidth()) * (1 - ART_DEPTH_SHARE), UNITS_PER_MM, LEADER_ALONE);
  }
  /** The leader himself on the battlefield (board units): a circle round his badge or block where it stands, for a
   *  highlight that picks him out rather than his hex (Mark, 27 Nov 2026: the tour's stop for Alexander). */
  Ellipse2D leaderMark(Game gm, Piece l) {
    Point2D c = centre(l.hex); Piece u = gm.unitAt(l.hex);
    Point2D p = u != null ? leaderSpot(c, u) : c;
    BufferedImage im = art(l);
    double sc = leaderScale(l, im, u != null), iw = (im == null ? 57 : im.getWidth()) * sc, ih = (im == null ? 57 : im.getHeight()) * sc;
    double r = figures() && im != null ? iw * (u != null ? 1.22 : 1.35) / 2 + 6 : Math.hypot(iw, ih) / 2 + 4;
    if (figures() && im != null && u == null) p = new Point2D.Double(p.getX(), p.getY() - iw * 0.7);
    return new Ellipse2D.Double(p.getX() - r, p.getY() - r, 2 * r, 2 * r);
  }
  /** The piece drawn at a point at the last live paint (core PieceHit), or null for none or before the first paint. */
  Piece pieceHit(Point pt) {
    if (hit.isEmpty() || g() == null) return null;
    return shownPiece(hit.at(pt.x + 0.5, pt.y + 0.5));   // the pixel's centre: drawing samples there
  }
  /** The piece with this id if it is still on the board and this player may see it, else null. */
  Piece shownPiece(int id) {
    if (id < 0 || g() == null) return null;
    Piece p; try { p = g().piece(id); } catch (RuntimeException ex) { return null; }   // gone since the paint
    return p == null || p.gone || (g().hidden(p) && !c.canAct(p.side)) ? null : p;
  }
  /** True when a click lands on the attached leader rather than the unit: the Leader drawn on top there (core PieceHit,
   *  v0.251.0); a Leader alone in his hex whatever part of it is pressed. */
  boolean onLeader(Hex h, MouseEvent e) {
    Piece u = g().unitAt(h), l = g().leaderAt(h);
    if (l == null) return false;
    if (u == null) return true;
    if (!hit.isEmpty()) { Piece hp = pieceHit(e.getPoint()); return hp != null && hp.id == l.id; }
    Point2D c0 = leaderSpot(centre(h), u);
    BufferedImage im = art(l); double half = (im == null ? 57 : im.getWidth()) * leaderScale(l, im, true) / 2 + 3;
    Point2D q = toBoardUpright(e.getX(), e.getY(), centre(h)); double x = q.getX(), y = q.getY();
    return Math.abs(x - c0.getX()) < half && y > c0.getY() - half && y < c0.getY() + (figures() ? half : -half * 0.1);
  }

  /** Power of Three First Strike: the enemy units next to the chosen unit. */
  static List<Hex> soloFsTargets(Game gm, Piece p) {
    List<Hex> l = new ArrayList<>();
    if (p == null || p.hex == null) return l;
    for (Hex n : gm.board.neighbours(p.hex)) { Piece e = gm.unitAt(n); if (e != null && e.side != p.side) l.add(n); }
    return l;
  }

  /** Where each piece's blocks (or figures) were drawn at the last paint (board units), for a tour's outlines. */
  final Map<Integer, Rectangle2D> pieceBoxes = new HashMap<>();
  void noteBox(Graphics2D g, int id, double x, double y, double w, double h) { noteBox(g, id, x, y, w, h, new Rectangle2D.Double(x, y, w, h)); }
  /** A piece drawn as a shape (a standard, a label): its box for the tour, the shape itself for clicks. */
  void noteBox(Graphics2D g, int id, double x, double y, double w, double h, Shape drawnShape) {
    box(id, x, y, w, h);
    if (hitBase != null && g != null) hit.add(id, hitRole(id), clickTransform(g).createTransformedShape(drawnShape));
  }
  /** A piece drawn as a picture at (ix, iy), iw by ih (as drawImage; mirrored when flip): the tour gets (x, y, w, h), a
   *  click only the picture's drawn pixels (core PieceHit.addImage, v0.251.1: figures are never padded). */
  void noteArt(Graphics2D g, int id, BufferedImage im, double ix, double iy, double iw, double ih, boolean flip, double x, double y, double w, double h) {
    box(id, x, y, w, h);
    if (hitBase == null || g == null) return;
    if (im == null) { hit.add(id, hitRole(id), clickTransform(g).createTransformedShape(new Rectangle2D.Double(ix, iy, iw, ih))); return; }
    AffineTransform t = clickTransform(g);
    if (flip) { t.translate(ix + iw, iy); t.scale(-iw / im.getWidth(), ih / im.getHeight()); }
    else { t.translate(ix, iy); t.scale(iw / im.getWidth(), ih / im.getHeight()); }
    hitDrawn(id, im, t);
  }
  /**
   * A picture recorded for presses as the pixels it makes on the screen: drawn small and slanted, it is smoothed, so a
   * thin spear or an edge covers screen pixels whose own point in the picture is clear (Samurai Battles' way, core thread
   * 2 Jan 2027: a pixel counts at 70/255 cover). Cached by picture and by its size, slant and sub-pixel place, so a board
   * that has not changed costs nothing.
   */
  void hitDrawn(int id, BufferedImage im, AffineTransform t) {
    java.awt.geom.Rectangle2D bb = t.createTransformedShape(new Rectangle2D.Double(0, 0, im.getWidth(), im.getHeight())).getBounds2D();
    int x0 = (int) Math.floor(bb.getMinX()) - 1, y0 = (int) Math.floor(bb.getMinY()) - 1, w = (int) Math.ceil(bb.getMaxX()) + 1 - x0, h = (int) Math.ceil(bb.getMaxY()) + 1 - y0;
    if (w <= 0 || h <= 0 || (long) w * h > 360_000) { hit.addImage(id, hitRole(id), im, t); return; }
    String key = System.identityHashCode(im) + ":" + im.getWidth() + "x" + im.getHeight() + ":" + Math.round(t.getScaleX() * 1e4) + "," + Math.round(t.getShearY() * 1e4) + "," + Math.round(t.getShearX() * 1e4) + "," + Math.round(t.getScaleY() * 1e4)
        + ":" + Math.round((t.getTranslateX() - x0) * 20) + "," + Math.round((t.getTranslateY() - y0) * 20) + ":" + w + "x" + h;
    BufferedImage m = HIT_DRAWN.get(key);
    if (m == null) {
      BufferedImage d = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
      Graphics2D dg = d.createGraphics();
      dg.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
      AffineTransform tt = AffineTransform.getTranslateInstance(-x0, -y0); tt.concatenate(t);
      dg.drawImage(im, tt, null); dg.dispose();
      m = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
      int[] px = d.getRGB(0, 0, w, h, null, 0, w);
      for (int i = 0; i < px.length; i++) px[i] = (px[i] >>> 24) >= 70 ? 0xff000000 : 0;
      m.setRGB(0, 0, w, h, px, 0, w);
      HIT_DRAWN.put(key, m);
    }
    hit.addImage(id, hitRole(id), m, AffineTransform.getTranslateInstance(x0, y0));
  }
  private static final Map<String, BufferedImage> HIT_DRAWN = java.util.Collections.synchronizedMap(new LinkedHashMap<String, BufferedImage>(256, 0.75f, true) {
    @Override protected boolean removeEldestEntry(Map.Entry<String, BufferedImage> e) { return size() > 1500; }
  });
  void noteArt(Graphics2D g, int id, BufferedImage im, double x, double y, double w, double h) { noteArt(g, id, im, x, y, w, h, false, x, y, w, h); }
  /** Something drawn for a piece that a press on it should still mean (its state arc, count disc, badges): for clicks
   *  only, not the tour's box (core v0.252.0 PressCheck: every drawn pixel means its hex). */
  void noteHitArt(Graphics2D g, int id, BufferedImage im, double x, double y, double w, double h) {
    if (hitBase == null || g == null || im == null) return;
    AffineTransform t = clickTransform(g); t.translate(x, y); t.scale(w / im.getWidth(), h / im.getHeight()); hitDrawn(id, im, t);
  }
  void noteHit(Graphics2D g, int id, Shape drawn) { if (hitBase != null && g != null && drawn != null) hit.add(id, hitRole(id), clickTransform(g).createTransformedShape(drawn)); }
  private void box(int id, double x, double y, double w, double h) {
    Rectangle2D r = new Rectangle2D.Double(x, y, w, h), o = pieceBoxes.get(id);
    pieceBoxes.put(id, o == null ? r : o.createUnion(r));
  }
  private AffineTransform clickTransform(Graphics2D g) { AffineTransform t = new AffineTransform(hitBase); t.concatenate(g.getTransform()); return t; }
  private ccue.ui.PieceHit.Role hitRole(int id) {
    Piece pc; try { pc = g().piece(id); } catch (RuntimeException ex) { return ccue.ui.PieceHit.Role.OTHER; }
    return pc.isLeader() ? ccue.ui.PieceHit.Role.LEADER : pc.wagon ? ccue.ui.PieceHit.Role.OTHER : ccue.ui.PieceHit.Role.UNIT;
  }
  /** A Leader's standard as core LeaderMark.standard draws it (medal, staff, crossbar and ribbons; not its shadows). */
  static Shape standardShape(double x, double y, double dia, double staff) {
    double r = dia / 2, sw = Math.max(1.6, dia * 0.07), bar = dia * 0.62, by = y + r + dia * 0.12;
    Area a = new Area(new Ellipse2D.Double(x - r, y - r, dia, dia));
    a.add(new Area(new Rectangle2D.Double(x - sw * 0.9, y, sw * 1.8, r + staff + sw * 0.6)));
    a.add(new Area(new Rectangle2D.Double(x - bar / 2, by - sw * 0.7, bar, dia * 0.55 + sw * 0.7)));
    return a;
  }
  /** What a click on the board means, from the outlines drawn at the last live paint (core PieceHit, v0.251.0; Mark, 2 Jan
   *  2027: the whole of a drawn Leader that shows is the Leader, the part his unit's blocks cover is the unit). */
  final ccue.ui.PieceHit hit = new ccue.ui.PieceHit(3);
  /** Set only while the live board is painted: the inverse of the component's own transform (HiDPI), so outlines are kept
   *  in the coordinates clicks come in. Null for previews, the close-up and layout-only paints. */
  private AffineTransform hitBase;
  /** A probe's blocks laid out as its preview draws them (nothing drawn), once, so a tour step can outline them. */
  public void layoutPieces() {
    if (!pieceBoxes.isEmpty()) return;
    BufferedImage b = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB); Graphics2D g = b.createGraphics();
    try { paintPieces(g); } finally { g.dispose(); }
  }
  /**
   * A tour step's units, Leaders or terrain hexes outlined in the ordered units' mid-blue with a dark keyline, no fill
   * (core standards "Tours outline what a step is about"; Mark, 21 Nov 2026: "outline the units or leader blocks or
   * terrain hexes ... flash them if there's less than 2 adjacent to each other"): round the blocks for a step about
   * units (kind 1) or Leaders (kind 2; a Leader alone in his hex counts as a unit), round the hex for terrain (kind 0).
   * Drawn on g0 in this canvas's pixels (a preview picture's); a hex lies on the board, a piece's outline stands round
   * the standing piece when tilted. True if any has no lit neighbour (it pulses with {@code pulse}).
   */
  public boolean outlineTour(Graphics2D g0, List<Hex> tour, int kind, double pulse) {
    Game gm = g(); if (gm == null) return false;
    Set<Hex> lit = new HashSet<>(tour);
    boolean any = false, tilted = tilting();
    Graphics2D g = boardGraphics(g0);
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    for (Hex h : tour) {
      boolean alone = true;
      for (Hex n : gm.board.neighbours(h)) if (lit.contains(n)) { alone = false; break; }
      any |= alone;
      float a = alone ? (float) (0.25 + 0.75 * pulse) : 1f;
      List<Shape> shapes = new ArrayList<>();
      if (kind != 0) {
        Piece u = gm.unitAt(h), l = gm.leaderAt(h);
        Rectangle2D bu = u != null ? pieceBoxes.get(u.id) : null, bl = l != null ? pieceBoxes.get(l.id) : null;
        if ((kind & 1) != 0 && (bu != null || bl != null)) shapes.add(round(bu != null ? bu : bl));   // its unit (or a Leader on his own)
        if ((kind & 2) != 0 && bl != null && (shapes.isEmpty() || bu != null)) shapes.add(round(bl));
        if (shapes.size() == 2 && bu.intersects(bl)) { shapes.clear(); shapes.add(round(bu.createUnion(bl))); }
      }
      if (shapes.isEmpty()) { ccue.ui.TourHighlight.outline(g, hexPath(centre(h), R - 3), (float) a); continue; }
      Graphics2D gp = g;
      if (tilted) {   // round the piece as it stands: board units through the hex's upright transform, as the pieces are drawn
        gp = (Graphics2D) g0.create(); gp.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        gp.translate(ox, oy); gp.scale(scale, scale); gp.transform(tilt.upright(centre(h)));
      }
      for (Shape sh : shapes) ccue.ui.TourHighlight.outline(gp, sh, (float) a);   // core v0.39.5
      if (gp != g) gp.dispose();
    }
    g.dispose();
    return any;
  }
  static Shape round(Rectangle2D r) { double m = 4; return new RoundRectangle2D.Double(r.getX() - m, r.getY() - m, r.getWidth() + 2 * m, r.getHeight() + 2 * m, 9, 9); }
  /** A lone outline's flash, 0 to 1: a slow pulse, or a steady 1 with animation off. */
  public static double tourPulse() {
    if (!ViewOptions.on(Opt.ANIMATION) || steadyPulse) return 1;
    return 0.5 + 0.5 * Math.cos(2 * Math.PI * (Clock.now() % 1100) / 1100.0);
  }
  void paintPieces(Graphics2D g0) {
    pieceBoxes.clear();
    Game gm = g(); Decision d = gm.decision();
    List<Hex> hexes = new ArrayList<>(gm.board.allHexes());
    hexes.sort(Comparator.comparingDouble(h -> centre(h).getY()));
    boolean tilted = tilting();
    boolean flat = flatBlocks();
    for (Piece w : gm.wagons()) if (!w.gone && w.hex != null) {   // Expansion 4: under any unit that shares its hex
      if ((oneView() || labelsView()) && !w.ship) { Point2D mw = movingAt(w.id); if (mw == null) continue; paintOneBase(g0, Art.get("baggage.png"), mw, onePlaces(null, null, true, false).base, false); continue; }   // One block: drawn in its hex as the base block
      if (flat && !w.ship) { Point2D mw = movingAt(w.id); if (mw == null) continue; paintWagonBase(g0, w, d, mw, FLAT.solve(flatAsk(null, null, true))); continue; }   // flat Blocks: drawn in its hex as the base block (below); on its way, alone
      if (tiltBlocks() && !w.ship) { Point2D mw = movingAt(w.id); if (mw == null) continue; paintOneBase(g0, Art.get("baggage.png"), mw, baseAloneTilted(), true); continue; }   // tilted Blocks: lying on the board as the base block, drawn in its hex
      if (!tilted) { paintWagon(g0, w, d); continue; }
      Point2D mw = movingAt(w.id); Graphics2D gw = (Graphics2D) g0.create(); gw.transform(tilt.upright(mw != null ? mw : centre(w.hex)));
      try { paintWagon(gw, w, d); } finally { gw.dispose(); }
    }
    Graphics2D g = g0;
    try {
    for (Hex h : hexes) {
      Piece u = gm.unitAt(h), l = gm.leaderAt(h);
      if (u != null && gm.hidden(u) && !c.canAct(u.side)) u = null;   // AC01, BR01, TT01: the enemy does not see hidden units
      if (l != null && gm.hidden(l) && !c.canAct(l.side)) l = null;
      // the units as the board has shown the game so far: hits whose dice are still landing stand in their unit, and a unit
      // eliminated stands where it was until its blocks fall (core standard "The board never runs ahead of the game")
      Piece gone = heldGoneAt(gm, h);
      if (u != null) u = drawn(u);
      if (u == null && gone != null) { u = gone; gone = null; }
      boolean one = oneView() || labelsView();   // Labels: the same path, placed by core LabelLayout
      boolean tb = tiltBlocks();
      BufferedImage baseIm = flat || one || tb ? baseArt(gm, h) : null; Piece bw = baseIm != null ? gm.wagonAt(h) : null;
      if (bw != null && movingAt(bw.id) != null) { bw = null; if (gm.board.terrain(h) != Board.Terrain.LAAGER || gm.laagerSide() == null) baseIm = null; }   // the wagon on its way is drawn there
      if (u == null && l == null && baseIm == null) continue;
      Point2D p = centre(h);
      Point2D mv = u != null ? movingAt(u.id) : l != null ? movingAt(l.id) : null;
      if (mv != null) p = mv;
      if (u == null && l == null && one) { ccue.ui.OneBlockLayout.Places b0 = onePlaces(null, null, true, tilted); Point2D hc = centre(h); paintOneBase(g0, baseIm, hc, b0.base, tilted); if (bw != null) wagonOutline(g0, bw, d, hc, b0.base, tilted); continue; }   // One block: a base block alone
      tiltBase = null; tiltMarkFor = null;
      if (u == null && l == null && tb) { Point2D hc = centre(h); double[] c0 = baseAloneTilted(); paintOneBase(g0, baseIm, hc, c0, true); if (bw != null) wagonOutline(g0, bw, d, hc, c0, true); continue; }   // tilted Blocks: a base block alone, in the hex's middle
      if (tb && (u != null ? art(u) != null : l != null)) {   // tilted Blocks: the base block lying on the board under the pieces, the special marker on the board
        if (baseIm != null && mv != null) { Point2D hc = centre(h); paintOneBase(g0, baseIm, hc, baseAloneTilted(), true); }
        double[] pair = tiltPieces(g0, gm, u, l, p, baseIm != null && mv == null ? baseIm : null, bw, d);
        // a unit with no Leader and its marker stand centred in the hex together (core CentredPair, standards row, v0.254.0;
        // Napoleonics #227): the unit's blocks move with the marker
        if (pair != null) p = new Point2D.Double(p.getX() + pair[0] * UNITS_PER_MM, p.getY() + pair[1] * UNITS_PER_MM);
      }
      if (u == null && l == null) { flatNow = FLAT.solve(flatAsk(null, null, true)); if (bw != null) paintWagonBase(g, bw, d, p, flatNow); else paintBaseBlock(g, baseIm, p, flatNow.base); flatNow = null; continue; }   // a base block alone
      ccue.ui.FlatBlocks.Layout flay = null;
      if (flat && (u != null ? art(u) != null : l != null)) {   // flat Blocks: every piece of the hex placed by core FlatBlocks (v0.241.0)
        flay = FLAT.solve(flatAsk(u, l, baseIm != null && mv == null)); flatNow = flay; flatFor = u;
        if (baseIm != null && mv != null) { ccue.ui.FlatBlocks.Layout b0 = FLAT.solve(flatAsk(null, null, true)); Point2D hc = centre(h); if (bw != null) paintWagonBase(g, bw, d, hc, b0); else paintBaseBlock(g, baseIm, hc, b0.base); }   // the pieces on their way leave the base block in its hex
        if (flay.base != null) { if (bw != null) paintWagonBase(g, bw, d, p, flay); else paintBaseBlock(g, baseIm, p, flay.base); }
        if (flay.marker != null) paintSpecialMarker(g, p, flay.marker);   // behind the Leader and the blocks (Mark, 1 Jan 2027, 17:32)
      }
      if (one && (u != null ? art(u) != null : l != null)) {   // One block: every piece of the hex placed by core OneBlockLayout (v0.243.0)
        Point2D hc = centre(h);
        if (baseIm != null && mv != null) { ccue.ui.OneBlockLayout.Places b0 = onePlaces(null, null, true, tilted); paintOneBase(g0, baseIm, hc, b0.base, tilted); }
        oneNow = onePlaces(u, l, baseIm != null && mv == null, tilted); oneFor = u; oneTilted = tilted;
        if (oneNow.base != null) { paintOneBase(g0, baseIm, p, oneNow.base, tilted); if (bw != null) wagonOutline(g0, bw, d, p, oneNow.base, tilted); }
        if (oneNow.marker != null) paintOneMarker(g0, p, oneNow.marker, tilted);   // behind the blocks, laid flat
      }
      try {
      if (tilted) {   // tilted: this hex's pieces stand up, placed and sized as the board is where they stand
        if (g != g0) g.dispose();
        g = (Graphics2D) g0.create(); g.transform(tilt.upright(p)); uprightAt = p;
      }
      unitWithLeader = u != null && l != null && !figures() && leaderAsBlock();
      leaderUnit = u; leaderHex = p; groundLeader = l;
      Piece wm = gm.stackedMachine(h);   // X11: a war machine sharing the hex, drawn behind the unit, up and to the left
      if (wm != null) paintUnit(g, wm, new Point2D.Double(p.getX() - R * 0.45, p.getY() - R * 0.45), d);
      if (gone != null) paintUnit(g, gone, centre(h), d);   // under a unit moving in once it has fallen
      boolean standardAfter = tilted && standardOnGround(u);   // tilted, his standard stands on open ground in front of the rear blocks: drawn after them
      boolean leaderFront = sharedView();   // the Labels and One block views: the Leader's tall block behind his unit, at its upper right (core v0.195.0)
      if (u != null && l != null && !standardAfter) { leaderOf = u; paintLeader(g, l, leaderSpot(p, u), true, d); leaderOf = null; }   // behind the unit's blocks (figures: his standard at the apex, behind them)
      if (u != null) {
        Point2D pu = p;
        if (oneNow != null && oneFor == u) { if (!tilted && oneNow.unit != null) pu = new Point2D.Double(p.getX() + oneNow.unit[0] * UNITS_PER_MM, p.getY() + oneNow.unit[1] * UNITS_PER_MM); }
        // (the old shared place below only where core's table placed nothing: from 0.1.424 to 0.1.427 it followed the
        // Labels line as its "else", so the tilted One block unit beside a Leader took both places and stood at the
        // hex's bottom edge; Mark, 2 Jan 2027)
        if (oneNow != null && oneFor == u && labelsView() && oneNow.unit != null && art(u) != null) { double sc = blockScale(u, art(u)), dx = art(u).getWidth() * sc * ART_DEPTH_SHARE / 2, dy = art(u).getHeight() * sc * ART_DEPTH_SHARE / 2; pu = new Point2D.Double(pu.getX() + dx, pu.getY() - dy); }   // Labels: the label (the sticker's front face, lower left of its picture) centred on core LabelLayout's place   // One block: core places (tilted: its foot, in paintUnit)
        if ((oneNow == null || oneFor != u) && l != null && leaderFront && art(u) != null) { Point2D o = sharedPlaces(art(u)).unit(UNITS_PER_MM); pu = new Point2D.Double(p.getX() + o.getX(), p.getY() + o.getY()); }
        for (CombatAnim a : anims) if (a.shooterId == u.id) { Point2D o = a.lunge(); pu = new Point2D.Double(p.getX() + o.getX(), p.getY() + o.getY()); }
        Point2D jo = jostle(p); if (jo != null) pu = new Point2D.Double(pu.getX() + jo.getX(), pu.getY() + jo.getY());
        if (l != null && standardAfter) { final Graphics2D gl = g; final Point2D ls = leaderSpot(p, u); final Piece fl = l; standardFootY = standardFootOf(u); standardHook = () -> paintLeader(gl, fl, ls, true, d); }
        try { paintUnit(g, u, pu, d); } finally { if (standardHook != null) { Runnable r = standardHook; standardHook = null; r.run(); } }
      } else if (oneNow != null && oneNow.leader != null) paintLeader(g, l, oneLeaderAt(p), false, d);   // One block: a Leader alone, or on a base block, at his core place
      else paintLeader(g, l, flay != null && flay.base != null && flay.leader != null ? new Point2D.Double(p.getX() + flay.leader[0] * UNITS_PER_MM, p.getY() + flay.leader[1] * UNITS_PER_MM) : p, false, d);   // a Leader alone on a base block: at its back (core Layout.leader)
      if (l != null) for (Piece l2 : gm.leadersAt(h)) if (l2 != l && !(gm.hidden(l2) && !c.canAct(l2.side))) { Point2D q = u != null ? leaderSpot(p, u) : p; paintLeader(g, l2, new Point2D.Double(q.getX() + R * 0.42, q.getY() + R * 0.14), u != null, d); }   // X45: a second leader on the hex
      } finally { flatNow = null; flatFor = null; oneNow = null; oneFor = null; }
    }
    } finally { if (g != g0) g.dispose(); uprightAt = null; unitWithLeader = false; leaderUnit = null; leaderHex = null; groundLeader = null; }
    // a leader lost escaping: on his way and in the enemy unit's hex until its dice have been read
    for (Iterator<Map.Entry<Integer, Piece>> it = escapeGhosts.entrySet().iterator(); it.hasNext(); ) {
      Piece l = it.next().getValue(); Point2D at = movingAt(l.id);
      if (at == null) { it.remove(); continue; }
      Graphics2D gl = (Graphics2D) g0.create(); if (tilted) gl.transform(tilt.upright(at));
      double out = Math.max(Math.max(-at.getY(), at.getY() - boardH()), Math.max(-at.getX(), at.getX() - boardW()));   // off the edge: fading as it goes
      if (out > 0) gl.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) Math.max(0, 1 - out / (R * 1.6))));
      try { if (l.isLeader()) paintLeader(gl, l, at, false, d); else paintUnit(gl, l, at, d); } finally { gl.dispose(); }
    }
    paintLeaderGhosts(g0, d);
    paintEscLegends(g0);
  }

  /** A Baggage Wagon (Expansion 4): its block on the hex, outlined when it may take an order or move (dashed), when
   *  ordered (white) or picked (yellow). */
  void paintWagon(Graphics2D g, Piece w, Decision d) {
    Point2D mv = movingAt(w.id); Point2D p = mv != null ? mv : centre(w.hex);
    BufferedImage im = Art.get(w.ship ? "ship.png" : "baggage.png");
    double bw = im != null && im.getWidth() != 130 ? im.getWidth() * S : R * 1.3, bh = im != null && im.getWidth() != 130 ? im.getHeight() * S : R * 0.8;
    java.awt.geom.RoundRectangle2D box = new java.awt.geom.RoundRectangle2D.Double(p.getX() - bw / 2 - 3, p.getY() - bh / 2 - 3, bw + 6, bh + 6, 10, 10);
    if (im != null) g.drawImage(im, (int) Math.round(p.getX() - bw / 2), (int) Math.round(p.getY() - bh / 2), (int) Math.round(bw), (int) Math.round(bh), null);
    else if (w.ship) paintShip(g, p, bw, bh);   // BR08: a drawn galley when there is no ship art
    else { g.setColor(new Color(150, 110, 60)); g.fill(box); }
    boolean cand = d != null && d.pieces.contains(w.id) && c.canActPiece(d, w) && ViewOptions.on(Opt.ORDER_HINTS);
    boolean sel = selected != null && selected == w.id;
    if (sel) { g.setColor(new Color(255, 250, 120)); g.setStroke(new BasicStroke(5f)); g.draw(box); }
    else if (w.ordered) { g.setColor(Color.WHITE); g.setStroke(new BasicStroke(3.5f)); g.draw(box); }
    else if (cand) { g.setColor(new Color(255, 255, 255, 230)); g.setStroke(new BasicStroke(3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1, new float[] { 8, 5 }, 0)); g.draw(box); }
  }

  /** The wagon's outlines round the One block base block (may take an order, ordered, picked). */
  void wagonOutline(Graphics2D g0, Piece w, Decision d, Point2D p, double[] bc, boolean tilted) {
    boolean cand = d != null && d.pieces.contains(w.id) && c.canActPiece(d, w) && ViewOptions.on(Opt.ORDER_HINTS);
    boolean sel = selected != null && selected == w.id;
    if (!sel && !w.ordered && !cand) return;
    double u = UNITS_PER_MM, W = ccue.ui.OneBlockLayout.baseW(), H = ccue.ui.OneBlockLayout.baseH(), T = ccue.ui.OneBlockLayout.baseT();
    java.awt.geom.Rectangle2D r = tilted ? new java.awt.geom.Rectangle2D.Double(bc[0] - W / 2, bc[1] - H - T / ONE_COS, W, H + T / ONE_COS)
        : ccue.ui.OneBlockLayout.baseTop(bc[0], bc[1]).getBounds2D();
    if (!tilted) r = new java.awt.geom.Rectangle2D.Double(r.getX(), r.getY(), r.getWidth(), r.getHeight() + T);
    java.awt.geom.RoundRectangle2D box = new java.awt.geom.RoundRectangle2D.Double(p.getX() + r.getX() * u - 3, p.getY() + r.getY() * u - 3, r.getWidth() * u + 6, r.getHeight() * u + 6, 10, 10);
    Graphics2D g = (Graphics2D) g0.create(); g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    if (sel) { g.setColor(new Color(255, 250, 120)); g.setStroke(new BasicStroke(5f)); }
    else if (w.ordered) { g.setColor(Color.WHITE); g.setStroke(new BasicStroke(3.5f)); }
    else { g.setColor(new Color(255, 255, 255, 230)); g.setStroke(new BasicStroke(3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1, new float[] { 8, 5 }, 0)); }
    g.draw(box); g.dispose();
  }
  /** A Baggage Wagon as the base block (flat Blocks view), with the wagon's outlines (may take an order, ordered, picked). */
  void paintWagonBase(Graphics2D g, Piece w, Decision d, Point2D p, ccue.ui.FlatBlocks.Layout l) {
    if (l == null || l.base == null) return;
    java.awt.geom.Rectangle2D r = paintBaseBlock(g, Art.get("baggage.png"), p, l.base);
    java.awt.geom.RoundRectangle2D box = new java.awt.geom.RoundRectangle2D.Double(r.getX() - 3, r.getY() - 3, r.getWidth() + 6, r.getHeight() + 6, 10, 10);
    boolean cand = d != null && d.pieces.contains(w.id) && c.canActPiece(d, w) && ViewOptions.on(Opt.ORDER_HINTS);
    boolean sel = selected != null && selected == w.id;
    if (sel) { g.setColor(new Color(255, 250, 120)); g.setStroke(new BasicStroke(5f)); g.draw(box); }
    else if (w.ordered) { g.setColor(Color.WHITE); g.setStroke(new BasicStroke(3.5f)); g.draw(box); }
    else if (cand) { g.setColor(new Color(255, 255, 255, 230)); g.setStroke(new BasicStroke(3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1, new float[] { 8, 5 }, 0)); g.draw(box); }
  }
  /** BR08: a simple galley: dark hull with oars, a mast and a square sail in the side's colour. */
  void paintShip(Graphics2D g, Point2D p, double bw, double bh) {
    double x = p.getX(), y = p.getY();
    java.awt.geom.Path2D hull = new java.awt.geom.Path2D.Double();
    hull.moveTo(x - bw / 2, y + bh * 0.05); hull.lineTo(x + bw / 2, y + bh * 0.05); hull.lineTo(x + bw * 0.38, y + bh * 0.38); hull.lineTo(x - bw * 0.42, y + bh * 0.38); hull.closePath();
    g.setStroke(new BasicStroke(1.5f));
    g.setColor(new Color(60, 40, 20, 200));
    for (int i = -3; i <= 3; i++) g.draw(new java.awt.geom.Line2D.Double(x + i * bw / 9, y + bh * 0.3, x + i * bw / 9 - bw / 14, y + bh * 0.5));
    g.setColor(new Color(110, 70, 35)); g.fill(hull); g.setColor(new Color(50, 30, 15)); g.draw(hull);
    g.draw(new java.awt.geom.Line2D.Double(x, y + bh * 0.05, x, y - bh * 0.5));
    java.awt.geom.Rectangle2D sail = new java.awt.geom.Rectangle2D.Double(x - bw * 0.22, y - bh * 0.45, bw * 0.44, bh * 0.4);
    g.setColor(new Color(235, 225, 200)); g.fill(sail); g.setColor(new Color(90, 70, 50)); g.draw(sail);
  }

  /** The base cue: the front half of an elliptical base, outlined by state (ordered, can act, selected). */
  void base(Graphics2D g, Piece p, Point2D c0, double w, double hgt, Decision d) {
    Arc2D front = new Arc2D.Double(c0.getX() - w / 2, c0.getY() - hgt / 2, w, hgt, 180, 180, Arc2D.OPEN);
    boolean cand = d != null && d.pieces.contains(p.id) && c.canActPiece(d, p) && ViewOptions.on(Opt.ORDER_HINTS) && (!manualMine(p) || ViewOptions.on(Opt.MANUAL_HINTS) && !ViewOptions.correction);
    boolean sel = selected != null && selected == p.id;
    if (cand && !p.ordered) { g.setColor(new Color(255, 255, 255, 230)); g.setStroke(new BasicStroke(3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1, new float[] { 8, 5 }, 0)); g.draw(front); }
    if (sel) { g.setColor(new Color(255, 250, 120)); g.setStroke(new BasicStroke(6.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); g.draw(front); }
    if (cand && !p.ordered || sel) noteHit(g, p.id, new BasicStroke(sel ? 8f : 5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND).createStrokedShape(front));   // a press on the arc means the unit
  }

  void paintUnit(Graphics2D g, Piece u, Point2D p, Decision d) {
    BufferedImage im = art(u);
    int n = u.blocks;
    double sc = im == null ? BLOCK : blockScale(u, im);
    double iw = im == null ? 50 : im.getWidth() * sc, ih = im == null ? 50 : im.getHeight() * sc;
    double[][] f = formation(u, iw, ih);
    double minY = 0, maxY = 0; for (double[] o : f) { minY = Math.min(minY, o[1]); maxY = Math.max(maxY, o[1]); }
    BufferedImage fig = figArt(u);
    if (fig != null) {   // figures: spread the formation out; each block is one group of figures
      for (double[] o : f) { o[0] *= FIG_SPREAD_X; o[1] *= FIG_SPREAD_Y; }
      minY = 0; maxY = 0; for (double[] o : f) { minY = Math.min(minY, o[1]); maxY = Math.max(maxY, o[1]); }
      paintFigures(g, u, p, d, im, fig, sc, iw, ih, f, maxY);
      return;
    }
    base(g, u, new Point2D.Double(p.getX(), p.getY() + maxY + ih * 0.42), Math.min(R * 1.65, iw * (twoUp(u) ? 2.3 : 1.6)), R * 0.5, d);
    Composite old = g.getComposite();
    double frontX = Double.NaN, frontY = 0;
    boolean one = single(); double dep = iw * 0.12;
    double[][] gr = im != null && !v4() && groundStanding() ? groundOf(u, im, unitWithLeader && !standardOnGround(u)) : null;
    if (gr != null && single() && oneNow != null && oneFor == u && oneNow.unit != null) gr = new double[][] { { oneNow.unit[0] + ccue.ui.OneBlockLayout.onBase(oneNow, oneNow.unit[1], ONE_COS), oneNow.unit[1] } };   // One block tilted: core OneBlockLayout's foot (p is the hex centre)
    else if (gr != null && single()) gr = new double[][] { footOf(0, 0, im, trueScale(im)) };   // One block tilted: where the flat view has it (p is already its place beside the Leader, core onePlaces)
    if (gr != null) {   // tilted: each block stands on its own place on the ground of its hex, with its shadow (core StandingBlocks, as CCN UE)
      ccue.ui.StandingBlocks sb = standing(im); double sc0 = trueScale(im), fiw = iw, fih = ih;
      if (tiltBase != null && !single()) { double[][] g2 = new double[gr.length][]; for (int k = 0; k < gr.length; k++) g2[k] = new double[] { gr[k][0] + onTiltBase(gr[k]), gr[k][1] }; gr = g2; }   // standing on the base block, along its lean
      for (int k = 0; k < shown(u) && k < gr.length; k++) {   // (with a leader, his place is the last entry: not a block of the unit)
        if (standardHook != null && gr[k][1] > standardFootY) { Runnable r = standardHook; standardHook = null; r.run(); }   // his standard, in its depth among the blocks
        double[] st = sb.standOn(tilt, uprightAt, p, gr[k], im, sc0);
        double w = im.getWidth() * st[2], h = im.getHeight() * st[2], x = st[0] - w / 2, y = st[1] - h / 2;
        sb.shadow(g, im, x, y, st[2]);
        ccue.ui.StandingBlocks.drawArt(g, im, x, y, w, h);
        if (!v4()) oneBlockFace(g, im, x, y, w, h);
        noteArt(g, u.id, im, x, y, w, h);
        if (Double.isNaN(frontX) || st[1] > frontY + 1 || (Math.abs(st[1] - frontY) <= 1 && st[0] > frontX)) { frontX = st[0]; frontY = st[1]; fiw = w; fih = h; }
      }
      if (standardHook != null) { Runnable r = standardHook; standardHook = null; r.run(); }
      iw = fiw; ih = fih; dep = iw * 0.12;
      double frontLX = frontX;
      if (one) {
        if (ViewOptions.on(Opt.SINGLE_ICONS)) ccue.ui.PieceLook.strengthIcons(g, n, frontX - iw / 2 + iw * 0.88, frontY - ih / 2 + ih * 0.12, ih * 0.88, ih * 0.88, dep);
        else numeral(g, n, im, frontX, frontY, iw, ih);
      }
      paintUnitMarks(g, u, iw, ih, frontX, frontY, frontLX, n);
      paintSpecialOnBlock(g, u, iw, ih, frontLX, frontY);
      return;
    }
    for (double[] o : f) {
      double bx = p.getX() + o[0], by = p.getY() + o[1];
      // no shadow in flat views (core standard; Mark, 30 Dec 2026: "No shadows for flat (ie not 3d) views")
      if (im != null && v4()) { double lw = iw * (1 - ART_DEPTH_SHARE), lh = ih * (1 - ART_DEPTH_SHARE); paintLabelBevelled(g, labelFacePicture(im), sideColor(u.side), bx - iw / 2, by + ih / 2 - lh, lw, lh); }   // the label: the sticker's front face, where drawLabelFace put it, bevelled   // Labels: a flat sticker, as Napoleonics (core labelPlaces has no depth)
      else if (im != null) { g.drawImage(im, (int) (bx - iw / 2), (int) (by - ih / 2), (int) iw, (int) ih, null); if (!v4()) oneBlockFace(g, im, (int) (bx - iw / 2), (int) (by - ih / 2), (int) iw, (int) ih); }
      else { g.setColor(sideColor(u.side)); g.fill(new Rectangle2D.Double(bx - iw / 2, by - ih / 2, iw, ih)); }
      if (im != null && !v4()) noteArt(g, u.id, im, bx - iw / 2, by - ih / 2, iw, ih);
      else if (im != null) { double lw = iw * (1 - ART_DEPTH_SHARE), lh = ih * (1 - ART_DEPTH_SHARE); noteBox(g, u.id, bx - iw / 2, by - ih / 2, iw, ih, new Rectangle2D.Double(bx - iw / 2, by + ih / 2 - lh, lw, lh)); }   // Labels: clicks on the label as drawn, its front face only
      else noteBox(g, u.id, bx - iw / 2, by - ih / 2, iw, ih);
      if (Double.isNaN(frontX) || by > frontY + 1 || (Math.abs(by - frontY) <= 1 && bx > frontX)) { frontX = bx; frontY = by; }
    }
    g.setComposite(old);
    double frontLX = frontX; for (double[] o : f) if (Math.abs(p.getY() + o[1] - frontY) <= 1) frontLX = Math.min(frontLX, p.getX() + o[0]);
    if (v4()) paintV4(g, u, p, iw, ih, n);
    if (one && !Double.isNaN(frontX)) {   // the one block's strength, always shown (it is the only way to read it)
      // the block art's front face is its left 88% and lower 88%, its right side face the rest (as Medieval's stickers)
      if (ViewOptions.on(Opt.SINGLE_ICONS)) ccue.ui.PieceLook.strengthIcons(g, n, frontX - iw / 2 + iw * 0.88, frontY - ih / 2 + ih * 0.12, ih * 0.88, ih * 0.88, dep);
      else numeral(g, n, im, frontX, frontY, iw, ih);
    }
    paintUnitMarks(g, u, iw, ih, frontX, frontY, frontLX, n);
    paintSpecialOnBlock(g, u, iw, ih, frontLX, frontY);
  }
  /**
   * The blocks view's special unit shield, centred on the top left corner of the unit's front block, on top of the
   * blocks like the bow badge (Mark, 25 Nov 2026: "when it's blocks, a special unit badge - eg for companion cav should
   * appear top left of the front block of the unit"). The figures view keeps it at the top right of the group.
   */
  void paintSpecialOnBlock(Graphics2D g, Piece u, double iw, double ih, double frontLX, double frontY) {
    if (u.special == null || u.bowArmed() || u.isLeader() || Double.isNaN(frontLX)) return;
    if (flatNow != null && flatFor == u && flatNow.marker != null) return;
    if (tiltMarkFor == u) return;   // tilted Blocks: the red star lies on the board instead
    if (oneNow != null && oneFor == u && oneNow.marker != null) return;   // One block: the red star marker behind it instead   // flat Blocks: the red star marker behind the unit instead (core v0.241.0)
    double sz = Math.max(14, Math.min(22, ih * 0.40));
    double x = frontLX - iw / 2 - sz * 0.30, y = frontY - ih / 2 - sz * 0.30;   // most of it on the block, a little standing out
    if (u.noRanged && Art.get("marker-NoRanged-circle.png") != null) x += 19;   // beside the no-ranged marker, never over it
    specialShield(g, u, x, y, sz);
  }
  /** A v4 counter's strength as block icons, one small block for each block the unit has, in a row along the counter's
   *  foot (as v4.2's "Icons"), and its unit code above the counter. */
  void paintV4(Graphics2D g0, Piece u, Point2D p, double iw, double ih, int n) {
    Graphics2D g = (Graphics2D) g0.create();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    Color ac = armyColour(u);
    int k = Math.max(0, Math.min(n, 6));
    if (ViewOptions.on(Opt.V4_NUMBER)) {   // the strength as a number on the counter's face (core PieceLook.faceNumber; CCA has no numeral art: the disc)
      numeral(g, n, art(u), p.getX(), p.getY(), iw, ih);
      k = 0;
    }
    double s = Math.min(iw * 0.17, R * 0.20), gap = s * 0.22, d = s * 0.22;   // face size, gap, the block's depth
    double row = k * s + (k - 1) * gap, x0 = p.getX() - row / 2, y0 = p.getY() + ih / 2 - s - d - ih * 0.06;
    for (int i = 0; i < k; i++) {
      double x = x0 + i * (s + gap);
      Path2D side = new Path2D.Double(); side.moveTo(x + s, y0); side.lineTo(x + s + d, y0 - d); side.lineTo(x + s + d, y0 + s - d); side.lineTo(x + s, y0 + s); side.closePath();
      Path2D top = new Path2D.Double(); top.moveTo(x, y0); top.lineTo(x + d, y0 - d); top.lineTo(x + s + d, y0 - d); top.lineTo(x + s, y0); top.closePath();
      g.setColor(new Color(0, 0, 0, 90)); g.fill(new Rectangle2D.Double(x + 1.5, y0 + 1.5, s + d, s));
      g.setColor(ac.darker()); g.fill(side);
      g.setColor(ac.brighter()); g.fill(top);
      g.setColor(ac); g.fill(new Rectangle2D.Double(x, y0, s, s));
      g.setColor(Color.WHITE); g.setStroke(new BasicStroke(1.1f)); g.draw(new Rectangle2D.Double(x, y0, s, s));
      g.setColor(ac.darker().darker()); g.setStroke(new BasicStroke(0.8f)); g.draw(side); g.draw(top);
    }
    // the unit's code on the label's top band, in the strength numeral's form, one size on every label (core v0.215.0,
    // PieceSizes.codeMm; Mark, 31 Dec 2026, 22:29), in place of the boxed tag above the counter
    double top = p.getY() - ih / 2 + iw * ART_FRAME_SHARE;
    ccue.ui.PieceSizes.codeMm(g, u.kind.name(), p.getX(), top + (ccue.ui.PieceSizes.CODE_MM / 2 + 0.8) * UNITS_PER_MM, UNITS_PER_MM);
    g.dispose();
  }

  /** Figures view: where each block's figure group stands (board units from the hex centre), back first: a back row
   *  and a front row, inside the hex. */
  static double[][] figLayout(Piece u, double figW) {
    int n = Math.max(1, Math.min(u.blocks, 6));
    int back = n / 2, front = n - back;
    double step = Math.min(figW * 0.80, R * (front >= 3 ? 0.50 : 0.66));
    List<double[]> l = new ArrayList<>();
    double by = n == 1 ? -R * 0.05 : -R * 0.26, fy = n == 1 ? -R * 0.05 : R * 0.12;
    for (int i = 0; i < back; i++) l.add(new double[] { (i - (back - 1) / 2.0) * step + (back == front ? step * 0.30 : 0), by });
    for (int i = 0; i < front; i++) l.add(new double[] { (i - (front - 1) / 2.0) * step - (back == front ? step * 0.30 : 0), fy });
    return l.toArray(new double[0][]);
  }
  // ---------------------------------------------------------------- figures face their fight (Mark, 22 Nov 2026: "units
  // facing the direction that they are firing or meleeing in ... at least when it's directly achievable by mirroring the
  // unit left to right. horses reversing into melee is not a good effect"). Each picture's own facing, looked at by eye:
  // L faces left, R right; any other (head-on, or both ways) is never mirrored.
  static final Set<String> FACES_LEFT = new HashSet<>(Arrays.asList(
      "bar_cav_hvy", "bar_cav_med", "bar_char", "est_cav_camel", "est_cav_camel_cat", "est_cav_hvy", "est_cav_lt", "est_cav_lt_bow",
      "est_cav_med", "est_char_hvy", "est_elephants", "rom2_cav_lt", "rom3_cav_hvy_cat", "rom_cav_hv", "rom_cav_lt", "rom_cav_md",
      "rom_char", "rom_elephant", "est_inf_lt_bow", "greek_hop_med", "grk_inf_aux", "grk_inf_med", "grk_inf_silver", "rom2_inf_lt",
      "rom2_inf_war", "rom3_inf_lt", "rom_inf_lt", "rom_inf_lt_bow", "spa_inf_hop", "spa_inf_hvy", "spa_inf_lt_sling", "spa_inf_med"));
  static final Set<String> FACES_RIGHT = new HashSet<>(Arrays.asList(
      "car_cav_hv", "car_cav_lt", "car_cav_md", "car_char", "car_elephant", "cath_char_lt", "est_cav_hvy_cat", "est_char_lt",
      "grk_camels", "grk_cav_hvy", "grk_cav_lt", "grk_cav_lt_bow", "grk_cav_med", "grk_char_hvy", "grk_char_lt", "grk_elephant",
      "rom2_elephant", "rom3_cav_lt", "rom3_cav_med", "spa_cav_lt", "spa_cav_med", "bar_inf_aux", "bar_inf_lt_bow",
      "bar_inf_lt_sling", "car_inf_lt", "car_inf_lt_bow", "car_inf_lt_slings", "car_inf_wa", "est_inf_lt", "grk_inf_hvy",
      "grk_inf_lt", "grk_inf_lt_bow", "spa_inf_lt", "spa_inf_war"));
  /** The two units of the battle being shown (board units), set as its close-up or volleys begin. */
  Point2D fightA, fightB;
  /** Whether a unit's figures are mirrored to face the unit it fights (only a picture with a side it faces). */
  boolean faceFlip(Piece u, Point2D at) {
    Boolean way = travelFacing(u); if (way != null) return way;
    if (fightA == null || fightB == null || !(closeUp() || !anims.isEmpty())) return false;
    boolean left = FACES_LEFT.contains(u.art), right = FACES_RIGHT.contains(u.art);
    if (!left && !right) return false;
    Point2D other = at.distance(fightA) < R * 0.6 ? fightB : at.distance(fightB) < R * 0.6 ? fightA : null;
    if (other == null) return false;
    double dx = other.getX() - at.getX();
    if (Math.abs(dx) < R * 0.2) return false;   // straight up or down: as drawn
    return dx < 0 ? right : left;
  }
  /** A unit moving, taking ground or breaking through faces its way while it goes (Mark, 25 Nov 2026: "just like in melee
   *  - show units facing the direction of travel when it is just a left-right mirror that is needed to show this in
   *  movement or take ground/ breakthrough"): whether to mirror it, or null when it is not on such a move. A retreat or
   *  an evade keeps its facing (it backs away from the enemy), as does a move straight up or down the board. */
  Boolean travelFacing(Piece u) {
    Object[] m = moving.get(u.id); if (m == null || m.length < 3 || !Boolean.TRUE.equals(m[2])) return null;
    boolean left = FACES_LEFT.contains(u.art), right = FACES_RIGHT.contains(u.art);
    if (!left && !right) return null;
    @SuppressWarnings("unchecked") List<Point2D> pts = (List<Point2D>) m[0]; if (pts.size() < 2) return null;
    int i = (int) Math.max(0, Math.min(pts.size() - 2, (Clock.now() - (Long) m[1]) / (double) hexMs()));
    double dx = pts.get(i + 1).getX() - pts.get(i).getX();
    if (Math.abs(dx) < R * 0.2) dx = pts.get(pts.size() - 1).getX() - pts.get(0).getX();   // this hex straight up or down: the move's way
    if (Math.abs(dx) < R * 0.2) return null;
    return dx < 0 ? right : left;
  }
  /** Figures view: the height a unit's figures are drawn at (board units). */
  static double figHeight(Piece u) {
    if (u.kind.elephant()) return R * FIG_ELEPHANT;
    if (u.kind.chariot()) return R * FIG_CHARIOT;
    return u.kind.foot ? R * FIG_FOOT : R * FIG_CAVALRY;
  }
  /** Figure heights (of the hex radius), in the proportions of the game's blocks: elephants the largest, cavalry the
   *  middle, foot the smallest (Mark, 28 Nov 2026: "elephants should be larger than cavalry - as they are in the art").
   *  Chariots are wide (horizontal blocks) and fit by width ({@link #FIG_WIDE}). */
  /** Under the figures: "rim", a ground shadow and a slim arc of the army colour at the front (Mark, 29 Nov 2026: chose
   *  "Shadows + army-colour edge" over the army-coloured bases: "i'm not sure what good bases do full stop"); "base" (the
   *  old bases) and "shadow" (no edge) remain for comparison (-Dfigbase=). */
  static String FIG_BASE = System.getProperty("figbase", "rim");
  static double FIG_FOOT = 0.82, FIG_CAVALRY = 0.96, FIG_ELEPHANT = 1.36, FIG_CHARIOT = 0.86, FIG_WIDE = 1.45;   // C (Mark, 28 Nov 2026: "C it is then")

  /** Figures view: a base in the army's block colour, then the figures (back first) with a soft shadow at their feet. */
  void paintFigures(Graphics2D g, Piece u, Point2D p, Decision d, BufferedImage im, BufferedImage fig, double sc, double iw, double ih, double[][] unused, double unusedY) {
    double fh = figHeight(u), fw = fig.getWidth() * fh / fig.getHeight();
    if (fw > R * FIG_WIDE) { fw = R * FIG_WIDE; fh = fig.getHeight() * fw / fig.getWidth(); }   // wide chariots and elephants
    double[][] f = figLayout(u, fw);
    double minX = 0, maxX = 0; for (double[] o : f) { minX = Math.min(minX, o[0]); maxX = Math.max(maxX, o[0]); }
    double bw = Math.min(R * 1.62, (maxX - minX) + fw * 0.90), bh = R * 0.66;
    Color ac = armyColour(u);
    Ellipse2D baseE = new Ellipse2D.Double(p.getX() - bw / 2, p.getY() + R * 0.22 - bh / 2, bw, bh);
    String look = FIG_BASE;
    if ("base".equals(look)) {
      g.setColor(new Color(ac.getRed(), ac.getGreen(), ac.getBlue(), 105)); g.fill(baseE);
      g.setColor(ac.darker()); g.setStroke(new BasicStroke(2.4f)); g.draw(baseE);
    } else {   // a soft ground shadow under the group instead of a base (Mark, 29 Nov 2026: "Shadow rather than bases might be an improvement, no?")
      // one shadow for the group, from the figures' feet (core GroupShadow, standard "Figures cast one shadow for the group")
      java.util.List<Shape> feet = new ArrayList<>();
      for (double[] o : f) feet.add(ccue.ui.GroupShadow.foot(p.getX() + o[0], p.getY() + o[1] + fh * 0.47, fw * 0.87));
      ccue.ui.GroupShadow.paint(g, feet);
      if ("rim".equals(look)) { g.setColor(new Color(ac.getRed(), ac.getGreen(), ac.getBlue(), 220)); g.setStroke(new BasicStroke(3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); g.draw(new java.awt.geom.Arc2D.Double(baseE.getX(), baseE.getY(), baseE.getWidth(), baseE.getHeight(), 200, 140, java.awt.geom.Arc2D.OPEN)); }
    }
    base(g, u, new Point2D.Double(p.getX(), baseE.getCenterY()), bw + 8, bh + 8, d);
    paintSpecialBlock(g, u, p, f, fw * 0.8, fh * 0.8);
    Composite old = g.getComposite();
    double frontX = Double.NaN, frontY = 0;
    boolean flip = faceFlip(u, p);
    double[] st = strideAt(u.id); ccue.ui.Stride.Gait gt = gait(u); int k = 0;
    ccue.ui.GroupShadow.Edges edges = new ccue.ui.GroupShadow.Edges();   // each figure's faint edge on those behind it (core v0.149.0)
    BufferedImage shown = flip ? mirrored(fig) : fig;
    for (double[] o : f) {
      double bx = p.getX() + o[0], by = p.getY() + o[1];
      edges.before(g, shown, bx - fw / 2, by - fh / 2, fw, fh);
      if (st != null) {   // on the move: the figures stride (core standard "Figures walk"); foot in step, riders a little apart
        Graphics2D q = (Graphics2D) g.create();
        try {
          if (flip) { q.translate(bx, 0); q.scale(-1, 1); q.translate(-bx, 0); }
          ccue.ui.Stride.draw(q, fig, bx - fw / 2, by - fh / 2, fw, fh, gt, st[0], st[1], gt == ccue.ui.Stride.Gait.FOOT ? 0 : k * 0.23);
        } finally { q.dispose(); }
      } else if (flip) g.drawImage(fig, (int) (bx + fw / 2), (int) (by - fh / 2), -(int) fw, (int) fh, null);
      else g.drawImage(fig, (int) (bx - fw / 2), (int) (by - fh / 2), (int) fw, (int) fh, null);
      edges.after(shown, bx - fw / 2, by - fh / 2, fw, fh);
      k++;
      if (st != null) noteArt(g, u.id, fig, bx - fw / 2, by - fh / 2, fw, fh, flip, bx - fw * 0.38, by - fh * 0.45, fw * 0.76, fh * 0.9);
      else if (flip) noteArt(g, u.id, fig, (int) (bx + fw / 2) - (int) fw, (int) (by - fh / 2), (int) fw, (int) fh, true, bx - fw * 0.38, by - fh * 0.45, fw * 0.76, fh * 0.9);   // at the whole pixels drawn
      else noteArt(g, u.id, fig, (int) (bx - fw / 2), (int) (by - fh / 2), (int) fw, (int) fh, false, bx - fw * 0.38, by - fh * 0.45, fw * 0.76, fh * 0.9);   // tour: the figures, not the picture's clear margins; clicks: only the soldiers drawn
      if (Double.isNaN(frontX) || by > frontY + 1 || (Math.abs(by - frontY) <= 1 && bx > frontX)) { frontX = bx; frontY = by; }
    }
    g.setComposite(old);
    double frontLX = frontX; for (double[] o : f) if (Math.abs(p.getY() + o[1] - frontY) <= 1) frontLX = Math.min(frontLX, p.getX() + o[0]);
    // the bow badge at the top right of the group, where a special unit's shield goes, still inside the hex: the top left
    // is the leader's (Mark, 25 Nov 2026: "the leader standard / badge must not obscure key information about the unit")
    double gx = -1e9, gy = 1e9; for (double[] o : f) { gx = Math.max(gx, o[0]); gy = Math.min(gy, o[1]); }
    bowSpot = new Point2D.Double(Math.min(p.getX() + gx + fw * 0.30, p.getX() + R * 0.72 - 13), Math.max(p.getY() + gy - fh * 0.30, p.getY() - R * 0.80 + 13));
    try { paintUnitMarks(g, u, fw, fh, frontX, frontY, frontLX, u.blocks); } finally { bowSpot = null; }
  }
  /** A figure facing the other way (kept: the edges read its silhouette). */
  private static final Map<BufferedImage, BufferedImage> MIRRORED = Collections.synchronizedMap(new WeakHashMap<>());
  static BufferedImage mirrored(BufferedImage fig) {
    return MIRRORED.computeIfAbsent(fig, f0 -> {
      BufferedImage m = new BufferedImage(f0.getWidth(), f0.getHeight(), BufferedImage.TYPE_INT_ARGB);
      Graphics2D mg = m.createGraphics(); mg.drawImage(f0, f0.getWidth(), 0, -f0.getWidth(), f0.getHeight(), null); mg.dispose();
      return m;
    });
  }
  /** Where the bow badge goes when not on the front block (the figures view), or null. */
  private Point2D bowSpot;

  /**
   * Markers on the front block (special unit gold star, no ranged weapons) and the block count. A bow-armed unit
   * (Immortals, bow auxilia and camels, towers) has the bow badge instead of the star, larger, centred on the top left
   * corner of the front left block so half of it stands out (Mark, 23 Nov 2026).
   */
  void paintUnitMarks(Graphics2D g, Piece u, double iw, double ih, double frontX, double frontY, double frontLX, int n) {
    double mx = frontX - iw / 2 + 2, my = frontY - ih / 2 + 2;
    boolean bow = u.bowArmed();
    BufferedImage nr = u.noRanged ? Art.get("marker-NoRanged-circle.png") : null;
    if (nr != null) { g.drawImage(nr, (int) mx, (int) my, 18, 18, null); noteHit(g, u.id, new Ellipse2D.Double((int) mx, (int) my, 18, 18)); mx += 19; }
    if (bow && !Double.isNaN(frontLX)) {   // drawn down smoothly, so the bow's thin string stays
      Object ip = g.getRenderingHint(RenderingHints.KEY_INTERPOLATION); g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
      int s = 26; double cx = frontLX - iw / 2 + 0.2 * s, cy = frontY - ih / 2;   // a fifth of the badge right of the corner, clear of the next hex (Mark, 23 Nov 2026)
      if (bowSpot != null) { cx = bowSpot.getX(); cy = bowSpot.getY(); }
      g.drawImage(bowIcon(78), (int) Math.round(cx - s / 2.0), (int) Math.round(cy - s / 2.0), s, s, null);
      noteHitArt(g, u.id, bowIcon(78), (int) Math.round(cx - s / 2.0), (int) Math.round(cy - s / 2.0), s, s);
      if (ip != null) g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, ip);
    }
    if (ViewOptions.on(Opt.STRENGTH) && !v4() && !(single() && !figures()) && !Double.isNaN(frontX)) {   // the block count, at the front block's bottom right (a v4 counter has its block icons)
      if (figures() || art(u) == null) {   // figures: the small black disc (core v0.196.0)
        ccue.ui.PieceSizes.strengthBadge(g, n, frontX + iw / 2, frontY + ih / 2, UNITS_PER_MM);
        double dd = ccue.ui.PieceSizes.STRENGTH_MM * UNITS_PER_MM, cx = frontX + iw / 2 - 0.33 * dd, cy = frontY + ih / 2 - 0.5 * dd;
        noteHit(g, u.id, new Ellipse2D.Double(cx - dd / 2, cy - dd / 2, dd, dd));
      }
      else numeral(g, n, art(u), frontX, frontY, iw, ih);   // multi-block: the numeral on the front block (the front-right one two-up), core v0.199.0
    }
  }
  /**
   * The game's special unit marker as a square shield at the top right of the group (Mark, 25 Nov 2026), drawn under the
   * unit's blocks, so an attached leader is not covered and the marker shows more as blocks are lost (Mark, 23 Nov 2026).
   * Not for bow-armed units, which have the bow badge instead.
   */
  void paintSpecialBlock(Graphics2D g, Piece u, Point2D p, double[][] f, double iw, double ih) {
    if (u.special == null || u.bowArmed() || u.isLeader()) return;
    double maxX = -1e9, minY = 1e9; for (double[] o : f) { maxX = Math.max(maxX, o[0]); minY = Math.min(minY, o[1]); }
    // a square shield in the army's colour with the gold star, standing by the figures (Mark, 25 Nov 2026: "that companion
    // cav marker should be a square not a rectangle - maybe craft it as some kind of shield for the figures")
    double sz = Math.max(12, ih * 0.46);
    double x = p.getX() + maxX + iw * 0.5 - sz * 0.45, y = p.getY() + minY - ih * 0.5 - sz * 0.05;   // clear of an attached leader, who sits above the middle
    specialShield(g, u, x, y, sz);
  }
  /** The special unit shield (square, bronze rim, army colour, gold star) with its top left corner at (x, y). */
  void specialShield(Graphics2D g, Piece u, double x, double y, double sz) {
    double rim = Math.max(1.5, sz * 0.09), arc = sz * 0.28;
    Color ac = armyColour(u);
    Graphics2D g2 = (Graphics2D) g.create();
    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    if (tilting()) { g2.setColor(new Color(0, 0, 0, 70)); g2.fill(new RoundRectangle2D.Double(x + 2.5, y + 3.5, sz, sz, arc, arc)); }   // a shadow only in the tilted view (Mark, 30 Dec 2026)
    g2.setColor(new Color(150, 110, 40)); g2.fill(new RoundRectangle2D.Double(x, y, sz, sz, arc, arc));               // the bronze rim
    g2.setPaint(new GradientPaint((float) x, (float) y, ac.brighter(), (float) (x + sz), (float) (y + sz), ac.darker()));
    g2.fill(new RoundRectangle2D.Double(x + rim, y + rim, sz - 2 * rim, sz - 2 * rim, arc * 0.7, arc * 0.7));           // its face
    g2.setColor(new Color(70, 45, 10)); g2.setStroke(new BasicStroke(1f)); g2.draw(new RoundRectangle2D.Double(x, y, sz, sz, arc, arc));
    g2.setColor(new Color(255, 235, 170, 90)); g2.setStroke(new BasicStroke((float) Math.max(1, rim * 0.5)));
    g2.draw(new Arc2D.Double(x + rim * 1.6, y + rim * 1.6, sz - rim * 3.2, sz - rim * 3.2, 100, 70, Arc2D.OPEN));     // a glint
    double bw = sz, bh = sz;
    star(g2, x + bw / 2, y + bh / 2, (sz - 2 * rim) * 0.36);   // the emblem
    g2.dispose();
  }
  static void star(Graphics2D g, double x, double y, double r) {
    Path2D s = new Path2D.Double();
    for (int i = 0; i < 10; i++) { double a = -Math.PI / 2 + i * Math.PI / 5, rr = i % 2 == 0 ? r : r * 0.45; if (i == 0) s.moveTo(x + rr * Math.cos(a), y + rr * Math.sin(a)); else s.lineTo(x + rr * Math.cos(a), y + rr * Math.sin(a)); }
    s.closePath();
    g.setColor(new Color(255, 205, 50)); g.fill(s); g.setColor(new Color(90, 60, 0)); g.setStroke(new BasicStroke(1.2f)); g.draw(s);
  }

  /** While paintPieces draws a hex: its unit, the point it stands at and its (first) leader, for his place on the tilted ground. */
  Piece leaderUnit, groundLeader; Point2D leaderHex;
  /** Leaders shown as blocks (core LeaderMark.Look.BLOCK; the standard in the figures view, LeaderMark.Look.STANDARD). */
  /** Tilted, an attached leader is shown as his standard (core LeaderMark) rising behind his unit, not his block hidden behind its blocks. */
  static boolean TILT_LEADER_STANDARD = !"block".equals(System.getProperty("ccaue.tiltLeader"));
  /** Tilted, an attached leader's standard takes no block's place on the ground: the unit's blocks use the whole hex
   *  and the standard stands in the open ground at their left (Mark, 30 Dec 2026). */
  /** While a unit is drawn: its leader's standard, drawn just before the first block in front of its foot (mm). */
  Runnable standardHook; double standardFootY;
  boolean standardOnGround(Piece u) { return TILT_LEADER_STANDARD && leaderPennant() && leaderAsBlock() && groundStanding() && u != null && !twoUp(u); }   // a single file only: two files keep his place behind them
  /** Where an attached leader's standard stands on the ground (mm from the hex's centre): its staff just left of the
   *  unit's leftmost block, half a block deep behind the front row, moved right and then forward only as the hex needs
   *  (its medal kept inside the hex's width). */
  /** The foot's depth (mm) of the standard of the leader attached to u. */
  static double standardFootOf(Piece u) {
    BufferedImage ui = art(u); if (ui == null) return 1e9;
    ccue.ui.StandingBlocks ub = standing(ui); double faceMm = blockMm(ui);
    double[][] gr = groundOf(u, ui, false);
    return ub.standardFoot(gr, Math.min(shown(u), gr.length), faceMm, ccue.ui.LeaderMark.medal(faceMm, true))[1];
  }
  static boolean leaderAsBlock() { return ViewOptions.on(Opt.LEADER_BLOCKS) && !v4() && !ViewOptions.on(Opt.FIGURES); }
  /** Leaders shown as their standard (core LeaderMark) in the GMT (multi-block) and figures views, flat or tilted: CCA
   *  has no full-length Leader portrait (Mark, 30 Dec 2026: "the block or label alone is ok in a legacy view (v3 or v4
   *  for ancients). but in "GMT" ("multiblock") & figure views, I want pennant when the leader isn't a full length
   *  block"). The v4 counters and the one-block view keep his block. */
  static boolean leaderPennant() { return !v4() && !single() && (ViewOptions.on(Opt.FIGURES) || ViewOptions.on(Opt.LEADER_STANDARD)); }
  /** Multi-block: the Leader on his own tall block, 21 x 26 mm, his sticker filling it less 1 mm (core v0.199.0; Mark, 30
   *  Dec 2026, 19:39: "leaders with blocks approved. The pennants are an optional leader display method through out"). */
  static boolean leaderTallBlock() { return !v4() && !single() && !ViewOptions.on(Opt.FIGURES) && !leaderPennant(); }
  private static final Map<String, BufferedImage> TALL_BLOCK = new java.util.concurrent.ConcurrentHashMap<>();
  /** His tall block as block art (face at the lower left, top and right side ART_DEPTH_SHARE of the width deep, as the
   *  units' stickers), so it stands and scales as theirs do: the colours sampled from his sticker, the picture through
   *  core PieceSizes.onBlock at 21 x 26 mm with the 1 mm margin, no outline. */
  static BufferedImage tallBlockArt(Piece l, BufferedImage im) { return tallBlockArt(l.art, im); }
  static BufferedImage tallBlockArt(String art, BufferedImage im) {
    return TALL_BLOCK.computeIfAbsent(art, k -> {
      ccue.ui.PieceSizes.Kind lk = ccue.ui.PieceSizes.Kind.LEADER;
      int w = 68, d = (int) Math.round(w * ART_DEPTH_SHARE), fw = w - d, fh = (int) Math.round(fw * lk.hMm / lk.wMm), h = fh + d;
      // his sticker's frame colour, the top lit and the side shaded from it by core's rule, as his units' blocks (BlockArt;
      // until the next build after 0.1.429's core sync the art's own paler top and side were kept here, so in the Blocks
      // view he stood lighter than his unit: coordinator, 2 Jan 2027)
      Color face = ccue.ui.BlockArt.frame(im), top = ccue.ui.BlockArt.top(face), side = ccue.ui.BlockArt.side(face);
      BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
      Graphics2D g = out.createGraphics();
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      java.awt.geom.Path2D t = new java.awt.geom.Path2D.Double(); t.moveTo(0, d); t.lineTo(d, 0); t.lineTo(w, 0); t.lineTo(fw, d); t.closePath();
      java.awt.geom.Path2D sp = new java.awt.geom.Path2D.Double(); sp.moveTo(fw, d); sp.lineTo(w, 0); sp.lineTo(w, h - d); sp.lineTo(fw, h); sp.closePath();
      g.setColor(top); g.fill(t); g.setColor(side); g.fill(sp);
      g.setColor(face); g.fillRect(0, d, fw, fh);
      double[] r = ccue.ui.PieceSizes.labelOnBlock(0, d, fw, fh, fw / lk.wMm);
      drawSmooth(g, ccue.ui.PieceSizes.onBlock(facePicture(im), lk.wMm, lk.hMm), r[0], r[1], r[2], r[3]);
      g.dispose();
      return out;
    });
  }
  /** The strength on a block's front face in Labels, One block and multi-block: Medieval's numeral at one size (core
   *  PieceSizes.numeralMm, v0.199.0); Figures keep the small black disc. The art's front face is its left and lower
   *  (1 - ART_DEPTH_SHARE); im is the unit's sticker (its size tells the block's). */
  static void numeral(Graphics2D g, int n, BufferedImage im, double cx, double cy, double iw, double ih) {
    double fw = iw * (1 - ART_DEPTH_SHARE), fh = ih * (1 - ART_DEPTH_SHARE), fx = cx - iw / 2, fy = cy + ih / 2 - fh;
    double wMm = v4() || single() ? sharedW(sharedKind(im)) : blockMm(im), upm = fw / wMm;   // board units a mm on this block, as drawn (tilted blocks shrink with distance)
    double[] r = v4() ? new double[] { fx + fw * ART_FRAME_SHARE, fy + fw * ART_FRAME_SHARE, fw * (1 - 2 * ART_FRAME_SHARE), fh - 2 * fw * ART_FRAME_SHARE }   // a v4 counter: inside the frame drawn into the sticker
        : ccue.ui.PieceSizes.labelOnBlock(fx, fy, fw, fh, upm);   // a block: the picture inside the 1 mm margin
    ccue.ui.PieceSizes.numeralMm(g, n, r[0], r[1], r[2], r[3], upm);   // one size, 6.3 mm, in Labels, One block and multi-block (core v0.199.0; Mark, 30 Dec 2026, 19:06/19:25)
  }
  /** The frame drawn round a unit sticker's picture: 5 of its 88 px face. */
  static final double ART_FRAME_SHARE = 5 / 88.0;
  /** While the Leader of this unit is drawn (behind it): his frame is drawn as wide as its sticker's. */
  Piece leaderOf;
  private static final Map<String, BufferedImage> TALL = new java.util.concurrent.ConcurrentHashMap<>();
  /** A Leader's sticker on his tall block: the portrait fills the face, its frame kept (core PieceSizes.tallFace). */
  static BufferedImage tallArt(Piece l, BufferedImage im, double frameMm) {
    return TALL.computeIfAbsent(l.art + "/" + Math.round(frameMm * 100), k -> {
      int d = (int) Math.round(im.getWidth() * ART_DEPTH_SHARE);
      BufferedImage face = im.getSubimage(0, d, im.getWidth() - d, im.getHeight() - d);
      return ccue.ui.PieceSizes.tallFace(face, ccue.ui.PieceSizes.Kind.LEADER, true, null, frameMm);   // his frame as wide as his unit's (Mark, 30 Dec 2026)
    });
  }
  private static final Map<String, BufferedImage> ONBLOCK = new java.util.concurrent.ConcurrentHashMap<>();
  /** The picture on a block art's front face, without the block's colour round it or the frame drawn into it. */
  static BufferedImage facePicture(BufferedImage im) {
    int d = (int) Math.round(im.getWidth() * ART_DEPTH_SHARE);
    BufferedImage face = im.getSubimage(0, d, im.getWidth() - d, im.getHeight() - d);
    int fr = ccue.ui.PieceSizes.frameWidth(face);
    if (fr <= 0 || fr > Math.min(face.getWidth(), face.getHeight()) / 8) fr = (int) Math.round(face.getWidth() * ART_FRAME_SHARE);
    fr += 1;   // and the dark line round the picture
    return face.getSubimage(fr, fr, face.getWidth() - 2 * fr, face.getHeight() - 2 * fr);
  }
  /** One block and multi-block (core v0.198.1): the block art's face repainted as Mark asked (30 Dec 2026, 18:30: "labels should fill the block with a
   *  standard margin - there is no required for the label outline in this case, the margin should be real-scale 1mm
   *  around"): the block's own colour, then the picture filling it less PieceSizes.BLOCK_MARGIN_MM all round (core
   *  v0.198.0). x, y, w, h: where the whole art was drawn. */
  void oneBlockFace(Graphics2D g, BufferedImage im, double x, double y, double w, double h) {
    ccue.ui.PieceSizes.Kind k = sharedKind(im);
    double fw = w * (1 - ART_DEPTH_SHARE), fh = h * (1 - ART_DEPTH_SHARE), fx = x, fy = y + h - fh;
    int d = (int) Math.round(im.getWidth() * ART_DEPTH_SHARE);
    // the face's real size: One block's shared size, or (multi-block, core v0.198.1) the printed block's 16/21/26 mm
    double wMm = single() ? k.oneW() : blockMm(im), hMm = single() ? k.oneH() : wMm * (im.getHeight() - d) / (double) (im.getWidth() - d);
    Color c = new Color(im.getRGB(1, d + (im.getHeight() - d) / 2), true);
    Graphics2D g2 = (Graphics2D) g.create(); g2.setColor(new Color(c.getRed(), c.getGreen(), c.getBlue()));
    g2.fill(new Rectangle2D.Double(fx, fy, fw, fh)); g2.dispose();
    double[] r = ccue.ui.PieceSizes.labelOnBlock(fx, fy, fw, fh, fw / wMm);
    drawSmooth(g, ONBLOCK.computeIfAbsent(im.hashCode() + "/" + wMm + "x" + hMm, kk -> ccue.ui.PieceSizes.onBlock(facePicture(im), wMm, hMm)), r[0], r[1], r[2], r[3]);
  }
  /** Labels: only the sticker's front face (its left and lower 1 - ART_DEPTH_SHARE), where the whole picture (x, y, w, h)
   *  would put it, so the label lies flat on the board with no side or top (as Napoleonics; core labelPlaces). */
  static void drawLabelFace(Graphics2D g, BufferedImage im, double x, double y, double w, double h) {
    int W = im.getWidth(), H = im.getHeight(), sw = (int) Math.round(W * (1 - ART_DEPTH_SHARE)), sy = H - (int) Math.round(H * (1 - ART_DEPTH_SHARE));
    double fw = w * (1 - ART_DEPTH_SHARE), fh = h * (1 - ART_DEPTH_SHARE), fy = y + h - fh;
    g.drawImage(im, (int) Math.round(x), (int) Math.round(fy), (int) Math.round(x + fw), (int) Math.round(fy + fh), 0, sy, sw, H, null);
  }
  static void drawSmooth(Graphics2D g0, BufferedImage im, double x, double y, double w, double h) {
    Graphics2D g = (Graphics2D) g0.create();
    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    g.drawImage(im, (int) Math.round(x), (int) Math.round(y), (int) Math.round(w), (int) Math.round(h), null);
    g.dispose();
  }
  /** The Labels and One block views' Leader: a tall block (One block) or label (v4 counters), at the shared Leader size,
   *  behind his unit at the upper right (core v0.195.0), never a pennant (Mark, 30 Dec 2026: "leaders are on the rectangular blocks
   *  in \"tall\" orientation"; "In those two representations, leader labels/ blocks should use the same format (ie not
   *  pennants)"). */
  void paintTallLeader(Graphics2D g, Piece l, BufferedImage im, Point2D p, boolean attached, Decision d) {
    ccue.ui.PieceSizes.Kind k = ccue.ui.PieceSizes.Kind.LEADER; boolean block = single();
    double f = UNITS_PER_MM, fw = sharedW(k) * f, fh = sharedH(k) * f;   // the Labels view at its own size (core v0.215.0)
    double x = p.getX() - fw / 2, y = p.getY() - fh / 2, dep = block ? fw * 0.14 : 0;   // One block: a block (core oneD); Labels: a flat label, as Napoleonics
    if (!attached) base(g, l, new Point2D.Double(p.getX(), p.getY() + fh * 0.42), fw * 1.6, R * 0.4, d);
    else if (l.detached || (selected != null && selected == l.id) || (d != null && d.pieces.contains(l.id) && c.canActPiece(d, l) && d.kind != Kind.ORDER && ViewOptions.on(Opt.ORDER_HINTS)))
      base(g, l, new Point2D.Double(p.getX(), p.getY() + fh * 0.42), fw * 1.4, 16, d);
    if (spotlit(l)) paintSpotlight(g, p.getX(), p.getY(), Math.max(fw, fh) * 0.62);
    if (block) ccue.ui.BlockArt.leaderBlock(g, im, x, y, fw, fh, dep);   // core BlockArt: his sticker's colour, shaded as his units   // Labels: his label alone, flat and with no shadow
    BufferedImage ua = leaderOf != null ? art(leaderOf) : null;
    double frameMm = ART_FRAME_SHARE * sharedW(ua != null ? sharedKind(ua) : ccue.ui.PieceSizes.Kind.MOUNTED);
    if (block) {   // One block: his portrait fills the face less 1 mm of the block's colour, no outline (core v0.198.0)
      double[] r = ccue.ui.PieceSizes.labelOnBlock(x, y, fw, fh, f);
      drawSmooth(g, ONBLOCK.computeIfAbsent("L/" + l.art, kk -> ccue.ui.PieceSizes.onBlock(facePicture(im), k.wMm, k.hMm)), r[0], r[1], r[2], r[3]);
    } else paintLabelBevelled(g, tallArt(l, im, frameMm), armyColour(l), x, y, fw, fh);   // Labels: bevelled, as the approved labels sheet
    noteBox(g, l.id, x, y - dep, fw + dep, fh + dep);
    if (showLeaderName(l)) namePlate(g, l, p.getX() + dep / 2, y - dep);
  }
  /** A pre-game picture (browser, chooser): no game panel and not a film. */
  boolean preGame() { return panel == null && !film; }
  /** Leader names (core v0.199.0; Mark, 30 Dec 2026, 19:24: "Leader name labels in game are off by default, with an
   *  option to have them on"): pre-game pictures always name him, in game only with the option. */
  boolean showLeaderName(Piece l) { return l.named() && (preGame() || ViewOptions.on(Opt.LEADER_NAME_PLATES)); }
  /** His name on a plate just above his piece (core LeaderName): the cream plate in game, his army's colour pre-game. */
  void namePlate(Graphics2D g, Piece l, double cx, double pieceTop) {
    ccue.ui.LeaderName.plate(g, I18n.piece(g(), l), cx, pieceTop, UNITS_PER_MM, preGame() ? armyColour(l) : null,
        l.hex == null ? null : hexPath(centre(l.hex), R));   // kept inside his own hex, never over another's pieces (core v0.199.2; Mark, 30 Dec 2026, 19:56)
  }
  void paintLeader(Graphics2D g, Piece l, Point2D p, boolean attached, Decision d) {
    BufferedImage im = art(l);
    if (sharedView() && im != null) { paintTallLeader(g, l, im, p, attached, d); return; }
    if (im != null && leaderTallBlock()) im = tallBlockArt(l, im);   // multi-block: his own tall block (core v0.199.0)
    double sc = leaderScale(l, im, attached);
    double[] st = null;
    if (im != null && l == groundLeader && leaderHex != null && leaderAsBlock() && groundStanding() && (attached || !leaderPennant())) {   // tilted: his block on the ground, behind his unit at its left (core StandingBlocks)
      BufferedImage ui = attached && leaderUnit != null ? art(leaderUnit) : null;
      double[] foot;
      if (ui != null && single()) { Point2D lc = sharedPlaces(ui).leader; foot = footOf(lc.getX(), lc.getY(), im, sc); }   // One block tilted: his place as flat (core onePlaces)
      else if (ui != null) { double[][] gr = groundOf(leaderUnit, ui, true); foot = gr[gr.length - 1]; }
      else foot = standing(im).ground(1, false, standing(im).spec.faceWidth(im) * sc / UNITS_PER_MM, false, 0, 1)[0];
      if (tiltBase != null && !single()) foot = new double[] { foot[0] + onTiltBase(foot), foot[1] };   // on the base block too
      st = standing(im).standOn(tilt, uprightAt, leaderHex, foot, im, sc);
      p = new Point2D.Double(st[0], st[1]); sc = st[2];
      if (attached && ui != null && TILT_LEADER_STANDARD && leaderPennant()) {   // his standard (core LeaderMark), taking no place on the ground: tucked
        // in just in front of the second block, a little of its medal over it, drawn among the blocks (core v0.181.0
        // StandingBlocks.standardAt; Mark, 30 Dec 2026: "leader pennant could be lower into the hex ... make use of space
        // available within the hex"; "tuck the pennant in closer to the unit blocks it can overlap the second block a
        // little"; "go with a little")
        ccue.ui.StandingBlocks ub = standing(ui); double usc = trueScale(ui);
        double faceMm = blockMm(ui);
        double fx, fy, dia, top = Double.NaN;
        if (!twoUpStanding(leaderUnit)) {
          double[][] gr = groundOf(leaderUnit, ui, false); int n = Math.min(shown(leaderUnit), gr.length);
          double[] sa = ub.standardAt(tilt, uprightAt, leaderHex, gr, n, faceMm, ui, usc);   // core v0.181.0
          fx = sa[0]; fy = sa[1]; dia = sa[2]; top = sa[3];
        } else {   // two files (foot): his place behind them, the medal whole above their tops unless he stands beside them
          double[][] gr = groundOf(leaderUnit, ui, true); int n = Math.min(shown(leaderUnit), gr.length - 1);
          if (!ub.leaderBeside(gr, n, faceMm, LEADER_MM))
            for (int k = 0; k < n; k++) { double[] bs = ub.standOn(tilt, uprightAt, leaderHex, gr[k], ui, usc); double t = bs[1] - ui.getHeight() * bs[2] / 2; if (Double.isNaN(top) || t < top) top = t; }
          dia = ccue.ui.LeaderMark.medal(ub.spec.faceWidth(ui) * usc * st[2] / sc, true);
          fx = st[0]; fy = st[1] + im.getHeight() * st[2] / 2;
        }
        double[] at = ccue.ui.LeaderMark.stand(fx, fy, dia, top);
        if (spotlit(l)) paintSpotlight(g, at[0], at[1], dia / 2);
        ccue.ui.LeaderMark.standard(g, ccue.ui.LeaderMark.face(l.art, im, 0.11), armyColour(l), at[0], at[1], dia, at[2]);
        noteBox(g, l.id, at[0] - dia / 2, at[1] - dia / 2, dia, dia + at[2], standardShape(at[0], at[1], dia, at[2]));
        if (showLeaderName(l)) ccue.ui.LeaderMark.name(g, I18n.piece(g(), l), new Font("Serif", Font.BOLD | Font.ITALIC, 13), new Color(0x2a1d0a), at[0], at[1], dia);
        return;
      }
    }
    if (attached && st == null && leaderPennant() && !figures() && im != null && leaderUnit != null && leaderHex != null && art(leaderUnit) != null) {
      // flat GMT view: his standard behind his unit, its staff hidden by the blocks, the medal just above their tops
      // (core LeaderMark.stand, as the tilted view)
      BufferedImage ui = art(leaderUnit); double usc = blockScale(leaderUnit, ui), uw = ui.getWidth() * usc, uh = ui.getHeight() * usc;
      double minY = 0; for (double[] o : formation(leaderUnit, uw, uh)) minY = Math.min(minY, o[1]);
      double dia = ccue.ui.LeaderMark.medal(uw * (1 - ART_DEPTH_SHARE), true);
      double[] at = ccue.ui.LeaderMark.stand(p.getX(), leaderHex.getY(), dia, leaderHex.getY() + minY - uh / 2);
      if (spotlit(l)) paintSpotlight(g, at[0], at[1], dia / 2);
      ccue.ui.LeaderMark.standard(g, ccue.ui.LeaderMark.face(l.art, im, 0.11), armyColour(l), at[0], at[1], dia, at[2]);
      noteBox(g, l.id, at[0] - dia / 2, at[1] - dia / 2, dia, dia + at[2], standardShape(at[0], at[1], dia, at[2]));
      if (showLeaderName(l)) ccue.ui.LeaderMark.name(g, I18n.piece(g(), l), new Font("Serif", Font.BOLD | Font.ITALIC, 13), new Color(0x2a1d0a), at[0], at[1], dia);
      return;
    }
    double iw = (im == null ? 57 : im.getWidth()) * sc, ih = (im == null ? 57 : im.getHeight()) * sc;
    if (!attached) base(g, l, new Point2D.Double(p.getX(), p.getY() + ih * 0.42), iw * 1.6, R * 0.4, d);
    else if (l.detached || (selected != null && selected == l.id) || (d != null && d.pieces.contains(l.id) && c.canActPiece(d, l) && d.kind != Kind.ORDER && ViewOptions.on(Opt.ORDER_HINTS)))
      base(g, l, new Point2D.Double(p.getX(), p.getY() + ih * 0.42), iw * 1.4, 16, d);
    if ((figures() || leaderPennant()) && im != null) paintLeaderBadge(g, l, im, attached ? p : new Point2D.Double(p.getX(), p.getY() - iw * 0.7), iw * (attached ? 1.22 : 1.35));   // figures: a badge, not a block
    else {
    if (spotlit(l)) paintSpotlight(g, p.getX(), p.getY(), Math.max(iw, ih) * 0.62);
    if (st != null) { standing(im).shadow(g, im, p.getX() - iw / 2, p.getY() - ih / 2, sc); ccue.ui.StandingBlocks.drawArt(g, im, p.getX() - iw / 2, p.getY() - ih / 2, iw, ih); }
    else {
    // flat: no shadow (Mark, 30 Dec 2026)
    if (im != null) g.drawImage(im, (int) (p.getX() - iw / 2), (int) (p.getY() - ih / 2), (int) iw, (int) ih, null);
    else { g.setColor(sideColor(l.side)); g.fill(new Rectangle2D.Double(p.getX() - iw / 2, p.getY() - ih / 2, iw, ih)); }
    }
    }
    if ((figures() || leaderPennant()) && im != null) {   // the badge as drawn
      Point2D bc = attached ? p : new Point2D.Double(p.getX(), p.getY() - iw * 0.7); double bd = iw * (attached ? 1.22 : 1.35);
      noteBox(g, l.id, p.getX() - iw / 2, p.getY() - ih / 2, iw, ih, standardShape(bc.getX(), bc.getY(), bd, bd * ccue.ui.LeaderMark.STAFF));
    } else if (im != null) noteArt(g, l.id, im, p.getX() - iw / 2, p.getY() - ih / 2, iw, ih);
    else noteBox(g, l.id, p.getX() - iw / 2, p.getY() - ih / 2, iw, ih);
    if (showLeaderName(l)) namePlate(g, l, p.getX(), p.getY() - ih / 2);   // no plate on a leader without a name of his own
  }

  /** The figures view's leader (Mark, 25 Nov 2026: "leader blocks as now when displayed with blocks but as a badge when
   *  with figures"): core LeaderMark's standard (Look.STANDARD, drawn from this module's badge), his portrait in a round
   *  medal of his army's colour on a staff with ribbons, so he is never taken for a unit. */
  void paintLeaderBadge(Graphics2D g, Piece l, BufferedImage im, Point2D p, double dia) {
    if (spotlit(l)) paintSpotlight(g, p.getX(), p.getY(), dia / 2);   // his own dice on show: the leader lit, more than his hex
    ccue.ui.LeaderMark.standard(g, ccue.ui.LeaderMark.face(l.art, im, 0.11), armyColour(l), p.getX(), p.getY(), dia);
  }

  /** The unit to click to hold on a flag question: one dashed green outline, above the pieces, lying on the board (g: flat,
   *  or the tilted view's PLANE graphics; before 0.1.419 it was drawn twice, once upright over the tilted board). */
  void paintHoldMark(Graphics2D g) {
    Decision d = g().decision();
    if (d == null || d.kind != Kind.IGNORE_FLAGS || d.subject <= 0 || !c.canActOn(d) || holdPrompt(d)) return;
    Piece fu = g().piece(d.subject);
    if (fu != null && fu.hex != null) { g.setColor(new Color(40, 150, 60, 235)); g.setStroke(new BasicStroke(4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1, new float[] { 9, 6 }, 0)); g.draw(hexPath(centre(fu.hex), R - 2)); }
  }

  void paintTargetsInfo(Graphics2D g) {
    Decision d = g().decision();
    if (d != null && holdPrompt(d)) return;   // after the dice it follows (GamePanel.promptHold draws it then)
    if (d != null && d.kind == Kind.LEADER_CHECK && d.subject > 0 && c.canActOn(d)) { paintLeaderDie(g, g().piece(d.subject)); return; }
    if (d != null && d.kind == Kind.IGNORE_FLAGS && d.subject > 0 && c.canActOn(d)) return;   // (its outline: paintHoldMark)
    if (d == null || d.kind != Kind.COMBAT || selected == null || !c.canActOn(d)) return;
    Piece a = g().piece(selected);
    for (Hex h : g().targets(a)) {
      Point2D p = centre(h);
      paintDieCount(g, p.getX() + R * 0.42, p.getY() - R * 0.74, g().previewDice(a, h));   // the hex's top right, clear of the block and its strength
    }
  }
  /** The battle's dice on a target (Mark, Issus Game 011: "a smaller icon, CCA version of the CCN isomorphic icon with
   *  number of dice ... in the apex / right gap of the hex, not obscuring the unit nor the strength label"): a small
   *  parchment cell at the hex's top right, an isometric CCA die (black, white swords on top, a green circle and a red square on
   *  its sides) and the count. */
  void paintDieCount(Graphics2D g, double x, double y, int n) {
    double d0 = 24;
    String t = String.valueOf(n); g.setFont(new Font("SansSerif", Font.BOLD, (int) Math.round(d0 * 0.66))); FontMetrics fm = g.getFontMetrics();
    double w = d0 * 0.95 + fm.stringWidth(t) + 8, h = d0 * 0.95, x0 = x - w / 2, y0 = y - h / 2;
    RoundRectangle2D cell = new RoundRectangle2D.Double(x0, y0, w, h, 8, 8);
    g.setColor(new Color(0, 0, 0, 100)); g.fill(new RoundRectangle2D.Double(x0 + 1.5, y0 + 2.5, w, h, 8, 8));
    g.setColor(new Color(0xf6, 0xea, 0xc8)); g.fill(cell);
    g.setColor(new Color(0x8c, 0x5a, 0x2a)); g.setStroke(new BasicStroke(1.4f)); g.draw(cell);
    isoDie(g, x0 + d0 * 0.5, y0 + h / 2, d0 * 0.86);
    g.setColor(new Color(0x2a, 0x1d, 0x0a)); g.drawString(t, (float) (x0 + d0 * 0.95), (float) (y0 + h / 2 + (fm.getAscent() - fm.getDescent()) / 2.0));
  }
  /** A small isometric CCA battle die centred on (cx, cy0), about size high. */
  static void isoDie(Graphics2D g, double cx, double cy0, double size) {
    double k = size / 28.0, top = cy0 - 14 * k + 1 * k, w = 11 * k, h = 6.5 * k, side = 13 * k;
    Path2D topF = new Path2D.Double(); topF.moveTo(cx, top); topF.lineTo(cx + w, top + h); topF.lineTo(cx, top + 2 * h); topF.lineTo(cx - w, top + h); topF.closePath();
    Path2D left = new Path2D.Double(); left.moveTo(cx - w, top + h); left.lineTo(cx, top + 2 * h); left.lineTo(cx, top + 2 * h + side); left.lineTo(cx - w, top + h + side); left.closePath();
    Path2D right = new Path2D.Double(); right.moveTo(cx + w, top + h); right.lineTo(cx, top + 2 * h); right.lineTo(cx, top + 2 * h + side); right.lineTo(cx + w, top + h + side); right.closePath();
    Color edge = new Color(0x6a, 0x6a, 0x6a);   // a black die (Mark, 20 Nov 2026: "main colour should be black, white swords, green and red")
    g.setColor(new Color(0x2b, 0x2b, 0x2b)); g.fill(topF); g.setColor(new Color(0x16, 0x16, 0x16)); g.fill(left); g.setColor(new Color(0x0a, 0x0a, 0x0a)); g.fill(right);
    g.setColor(Color.WHITE); g.setStroke(new BasicStroke((float) (1.5 * k), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));   // white crossed swords on top
    g.draw(new Line2D.Double(cx - 5 * k, top + h - 2 * k, cx + 5 * k, top + h + 2 * k)); g.draw(new Line2D.Double(cx + 5 * k, top + h - 2 * k, cx - 5 * k, top + h + 2 * k));
    double lx = cx - w / 2, ly = top + 1.5 * h + side / 2;   // green circle on the left side
    g.setColor(new Color(0x2e, 0xb8, 0x4a)); g.fill(new java.awt.geom.Ellipse2D.Double(lx - 3.2 * k, ly - 3.6 * k, 6.4 * k, 7.2 * k));
    double rx = cx + w / 2, ry = top + 1.5 * h + side / 2;   // red square on the right side
    Path2D sq = new Path2D.Double(); sq.moveTo(rx - 3 * k, ry - 1.2 * k); sq.lineTo(rx + 3 * k, ry - 3.4 * k); sq.lineTo(rx + 3 * k, ry + 2.6 * k); sq.lineTo(rx - 3 * k, ry + 4.8 * k); sq.closePath();
    g.setColor(new Color(0xe0, 0x26, 0x26)); g.fill(sq);
    g.setColor(edge); g.setStroke(new BasicStroke((float) (1.2 * k), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
    g.draw(topF); g.draw(left); g.draw(right);
  }
  /** The leader check waiting (as CCN UE): CCA's leader die on the leader, where to click to roll. */
  void paintLeaderDie(Graphics2D g, Piece l) {
    if (l == null || l.gone || l.hex == null) return;
    Piece u = g().unitAt(l.hex); Point2D p = u == null ? centre(l.hex) : leaderSpot(centre(l.hex), u);
    BufferedImage im = face(Face.LEADER); double s = 46, x = p.getX() + R * 0.30, y = p.getY() - R * 0.30;
    double pulse = 1 + 0.06 * Math.sin(Clock.now() / 180.0);
    double ss = s * pulse;
    g.setColor(new Color(0, 0, 0, 120)); g.fill(new RoundRectangle2D.Double(x - ss / 2 + 2, y - ss / 2 + 2, ss, ss, 8, 8));
    if (im != null) g.drawImage(im, (int) (x - ss / 2), (int) (y - ss / 2), (int) ss, (int) ss, null);
    g.setColor(new Color(212, 175, 55)); g.setStroke(new BasicStroke(2.4f)); g.draw(new RoundRectangle2D.Double(x - ss / 2, y - ss / 2, ss, ss, 8, 8));
    leaderDieAt = new Rectangle2D.Double(x - ss / 2, y - ss / 2, ss, ss);
    if (!pulseTimer.isRunning()) pulseTimer.start();
  }
  /** The leader die's place while a check waits (board units), so a click on it rolls. */
  Rectangle2D leaderDieAt;
  final javax.swing.Timer pulseTimer = new javax.swing.Timer(60, e -> { Decision dd = g() == null ? null : g().decision(); if (dd == null || dd.kind != Kind.LEADER_CHECK) { ((javax.swing.Timer) e.getSource()).stop(); leaderDieAt = null; } repaint(); });

  // ---------------------------------------------------------------- dice

  /** The die face pictures of the v4 module. */
  public static BufferedImage face(Face f) {
    switch (f) {
      case LIGHT: return Art.get("light.png"); case MEDIUM: return Art.get("medium.png"); case HEAVY: return Art.get("heavy.png");
      case LEADER: return Art.get("leader.png"); case FLAG: return Art.get("banner.png"); default: return Art.get("sword.png");
    }
  }
  // ---------------------------------------------------------------- dice thrown onto the battlefield (as CCN UE #189)
  /** When each roll was first shown (roll index -> ms), for the throw; a roll already on show when the game was drawn
   *  (a load, a replay) lies at rest. */
  final Map<Integer, Long> thrownAt = new HashMap<>(); private Game thrownGame;
  private final javax.swing.Timer diceTimer = new javax.swing.Timer(33, e -> { if (!diceFlight.stopWhenDown(diceTimerRef())) repaint(); });   // stops itself once the dice are down, painted or not (core v0.245.0)
  javax.swing.Timer diceTimerRef() { return diceTimer; }
  /**
   * The battle's dice thrown onto the battlefield instead of the combat window (Mark, 12 Nov 2026; CCN UE #189): each
   * roll flies from the unit that rolled it, tumbles and settles beside its target with the rolled faces up, true to
   * size (17 mm on the 54 mm hex, as GMT's, never under about 30 px); a battle back's dice land beside the attacker. The scoring dice
   * can be ringed (an option, off by default): a hit red, a flag yellow. The caption says who rolls while they fly and
   * the result once they have settled. They stay until the next roll; a click clears them, a drag moves them.
   */
  /** Where each roll's dice landed (and were thrown from): kept while they are on show. */
  final Map<Game.Roll, Point2D[]> landedAt = new IdentityHashMap<>();
  /** How much larger the dice and their result are on a film than on a player's screen. */
  static final double FILM_DICE = 1.7;
  /** A die's edge on the board (board units): GMT's 17 mm against the 54 mm hex, so it grows and shrinks with the board
   *  (Mark, 30 Nov 2026: "dice need to scale as the board scale. Dice seem too big at the moment"; there was a 30 px
   *  floor, and films drew them 1.7 times); a player may still choose them larger (View › Dice size). The writing beside
   *  them keeps its own size (FILM_DICE, diceScale). */
  double dieEdge(double unitsPerMm) { return Dice3D.EDGE_MM * unitsPerMm * (film ? 1 : ViewOptions.diceScale()); }
  /** Leaders whose own dice are on show (a leader casualty check, an escape): lit more than the hex they stand in (Mark,
   *  27 Nov 2026: "leader highlighting - for commentary, lcc etc needs to highlight the leader more than the hex hex is
   *  in - for figures at least"). Refreshed as the dice are drawn. */
  final Set<Integer> spotLeaders = new HashSet<>();
  boolean spotlit(Piece l) {
    if (spotLeaders.contains(l.id)) return true;
    Game gm = g(); Decision d = gm == null ? null : gm.decision();
    return d != null && d.kind == Kind.LEADER_CHECK && (d.subject == l.id || d.pieces.contains(l.id));
  }
  /** A leader in the spotlight: a soft gold glow and a bright pulsing ring round him, drawn under his badge or block. */
  static void paintSpotlight(Graphics2D g0, double x, double y, double rad) {
    Graphics2D g = (Graphics2D) g0.create();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    double pulse = 0.5 + 0.5 * Math.sin(Clock.now() / 1000.0 * Math.PI * 2 / 0.9);
    double gr = rad * (1.85 + 0.15 * pulse);
    g.setPaint(new RadialGradientPaint(new Point2D.Double(x, y), (float) gr, new float[] { 0f, 0.5f, 0.75f, 1f },
        new Color[] { new Color(255, 210, 40, 255), new Color(255, 190, 20, 235), new Color(255, 150, 0, 120), new Color(255, 150, 0, 0) }));
    g.fill(new Ellipse2D.Double(x - gr, y - gr, 2 * gr, 2 * gr));
    double rr = rad * (1.12 + 0.06 * pulse);
    g.setStroke(new BasicStroke((float) Math.max(3, rad * 0.22)));
    g.setColor(new Color(255, 250, 215, (int) (200 + 55 * pulse))); g.draw(new Ellipse2D.Double(x - rr, y - rr, 2 * rr, 2 * rr));
    g.setStroke(new BasicStroke((float) Math.max(1.2, rad * 0.06)));
    g.setColor(new Color(120, 70, 0, 230)); g.draw(new Ellipse2D.Double(x - rr - rad * 0.1, y - rr - rad * 0.1, 2 * (rr + rad * 0.1), 2 * (rr + rad * 0.1)));
    g.dispose();
  }
  void paintBoardDice(Graphics2D g, Game gm, List<Game.Roll> show, int from) {
    spotLeaders.clear();
    for (Game.Roll r : show) if (r.targetId > 0) try { if (gm.piece(r.targetId).isLeader()) spotLeaders.add(r.targetId); } catch (RuntimeException e) { }
    if (show.isEmpty()) return;
    if (gm != thrownGame) { thrownGame = gm; landedAt.clear(); clearAt.clear(); coreLanded.clear(); thrownAt.clear(); for (int i = 0; i < gm.rolls.size(); i++) thrownAt.put(i, 0L); }
    long now = Clock.now();
    boolean rings = ViewOptions.on(Opt.RING_DICE), anim = ViewOptions.on(Opt.ANIMATION) && (!film || Clock.filming());
    double hexMm = 54, unitsPerMm = R * SQ3 / hexMm;
    double fz = film ? FILM_DICE : ViewOptions.diceScale();   // the film's dice and their result larger, to be read on a video (Mark, 23 Nov 2026)
    double dieU0 = dieEdge(unitsPerMm), gap0 = dieU0 * (rings ? 0.62 : 0.32), jit = rings ? 0.12 : 0.6;
    Rectangle2D all = null; boolean moving = false; long prevEnd = 0; List<Rectangle2D> parts = new ArrayList<>();
    for (int b = 0; b < show.size(); b++) {
      Game.Roll r = show.get(b); int idx = from + b;
      Long t0 = thrownAt.get(idx);
      if (t0 == null) { t0 = anim ? Math.max(now, prevEnd) : 0L; noteThrow(idx, t0); }   // rolls of one step land one after another
      double t = t0 == 0 ? 99 : (now - t0) / 1000.0;
      if (t < 0) { moving = true; continue; }
      List<Face> dice = r.faces;
      // the film: an Epic Initiative die large, its result named beside it (Mark, 22 Nov 2026: "Initiative dice rolls and
      // result should be shown also")
      boolean bigInit = film && initiativeRoll(r); double dieU = bigInit ? dieU0 * 2.2 : dieU0, gap = bigInit ? gap0 * 2.2 : gap0;
      Hex th = null;
      if (r.targetId > 0) { Piece tp = gm.piece(r.targetId); th = tp.hex != null ? tp.hex : lastPos.containsKey(tp.id) ? lastPos.get(tp.id) : lastSeen.get(tp.id); }
      if (r.at != null) th = r.at;   // an escape: beside the enemy unit's hex the leader is escaping through
      Point2D src = null;
      if (r.at != null) src = centre(r.at);
      else if (r.title != null && r.title.args.length > 0 && r.title.args[0] instanceof ccue.engine.Msg.Ref) {
        try { Piece pc = gm.piece(((ccue.engine.Msg.Ref) r.title.args[0]).id()); Hex sh = pc.hex != null ? pc.hex : lastPos.containsKey(pc.id) ? lastPos.get(pc.id) : lastSeen.get(pc.id); if (sh != null) { src = centre(sh); if (th == null) th = sh; } } catch (RuntimeException ignored) { }
      }
      Point2D land;
      { Long tt = thrownAt.get(idx); if (film && (tt != null && tt > now || camera.zoomingIn())) landedAt.remove(r); }   // a film's dice not yet thrown: placed for the view they will land in (the close-up may move first)
      Point2D sec = initiativeSpot(gm, r);   // Epic: the Field General's Initiative die lands in the section it was rolled for (Mark, 18 Nov 2026)
      if (sec != null) land = sec;
      else if (th == null) {   // nothing to name a hex: beside the fight on the board, never in the middle of nowhere
        Hex near = fightB != null ? hexNear(fightB) : null;
        land = near != null ? diceSpot(gm, near, fightA, Math.max(3, r.faces.size())) : src != null ? src : new Point2D.Double(boardW() / 2, boardH() / 2);
      }
      else { Point2D[] was0 = landedAt.get(r); land = was0 != null ? was0[0] : diceSpot(gm, th, src, Math.max(3, r.faces.size())); }   // worked out once a roll
      // the dice stay where they landed (Mark, 19 Nov 2026): a unit that then retreats or advances does not take them along
      { Point2D[] was = landedAt.get(r); if (was == null) { if (landedAt.size() > 64) landedAt.clear(); landedAt.put(r, new Point2D[] { land, src }); if (film && Boolean.getBoolean("film.debug")) System.out.println("DICE " + r.title.key + " land=" + land + " th=" + th + " keys=" + keys + " view=" + diceView()); } else { land = was[0]; src = was[1]; } }
      Rectangle2D secBox = sec == null ? null : initiativeBox(gm, r);
      if (secBox != null) {   // an Initiative die dragged stays in its own section (Mark, 19 Nov 2026)
        if (rollsKey().equals(initDragKey)) land = new Point2D.Double(land.getX() + initDrag.getX(), land.getY() + initDrag.getY());
        land = new Point2D.Double(Math.max(secBox.getMinX(), Math.min(secBox.getMaxX(), land.getX())), Math.max(secBox.getMinY(), Math.min(secBox.getMaxY(), land.getY())));
      } else if (cwPos != null) land = new Point2D.Double(cwPos.getX() + (cwLandOff != null ? cwLandOff.getX() : R), cwPos.getY() + (cwLandOff != null ? cwLandOff.getY() : R));   // the dice box's corner where it was put
      int n = dice.size(), per = Math.min(3, Math.max(1, n)), again = r.again > 0 && r.again < n ? r.again : n;
      int rows = (again + per - 1) / per + (n - again + per - 1) / per;   // the swords rolled again: a row (or two) of their own under the first throw
      double rowW = per * dieU + (per - 1) * gap, rowH = dieU * (rings ? 1.6 : 1.15);
      double capH = Math.max(11, Math.round(13 / Math.max(scale, 0.35) * 0.9 * fz)) * 1.25 + 8;
      {   // room for the caption as it wraps (a long title is two or three lines: Raphia's First Strike went off the board)
        Font cf = new Font("SansSerif", Font.BOLD, (int) Math.max(11, Math.round(13 / Math.max(scale, 0.35) * 0.9 * fz * (bigInit ? 1.6 : 1))));
        FontMetrics cfm = g.getFontMetrics(cf); int cw0 = (int) (R * (bigInit ? 7 : 4) * fz), lines = 1;
        for (ccue.engine.Msg cm : new ccue.engine.Msg[] { r.title, r.result }) if (cm != null) try { lines = Math.max(lines, TextFit.count(cfm, I18n.r(gm, cm), cw0)); } catch (RuntimeException e) { }
        capH = Math.max(capH, cfm.getHeight() * lines + 4 + 8);
      }
      double shift = again < n ? rowH * 1.1 : 0;   // room between the two throws for the label
      double halfW = Math.max(rowW / 2 + dieU * 0.9, R * 2 + 7), up = (rows - 1) * rowH / 2 + dieU * 0.9, down = (rows - 1) * rowH / 2 + dieU * 0.9 + 4 + capH + shift;
      // on screen (Mark, 18 Nov 2026): inside the view, the close-up's own during the zoom sequence, and the one on screen now
      for (int pass = 0; pass < 2; pass++) {
        for (Rectangle2D v : new Rectangle2D[] { diceView(), liveView() }) {
          Point2D in = keepIn(v, land.getX() - halfW, land.getY() - up, halfW * 2, up + down);
          land = new Point2D.Double(in.getX() + halfW, in.getY() + up);
        }
        // kept in a view smaller than the one they were placed for (the close-up zoomed in after the roll was placed),
        // they could come down on the fight: placed again for the view on screen, once
        Point2D[] was = landedAt.get(r);
        if (pass > 0 || th == null || secBox != null || cwPos != null || was == null || was.length > 2 || !overFight(land, halfW, up, down, th, src)) break;
        land = diceSpot(gm, th, src, Math.max(3, r.faces.size()));
        landedAt.put(r, new Point2D[] { land, was[1], land });
      }
      if (secBox == null && all != null && all.intersects(land.getX() - halfW, land.getY() - up, halfW * 2, up + down)) {   // beside the roll before when they would overlap, else under it
        Rectangle2D v = diceView();
        if (all.getMaxY() + up + 6 + down <= v.getMaxY()) land = new Point2D.Double(land.getX(), all.getMaxY() + up + 6);
        else if (all.getMaxX() + halfW * 2 + 6 <= v.getMaxX()) land = new Point2D.Double(all.getMaxX() + halfW + 6, land.getY());
        else if (all.getX() - halfW * 2 - 6 >= v.getX()) land = new Point2D.Double(all.getX() - halfW - 6, land.getY());
        else if (all.getY() - up - down - 6 >= v.getY()) land = new Point2D.Double(land.getX(), all.getY() - down - 6);
      }
      if (secBox == null && cwPos == null) {   // the last word: no die on the middle of a hex in the fight, never two in one (Mark, 30 Nov 2026; in play too since core DiceLanding, v0.132.0: a unit's strength is never covered)
        Point2D ok = clearOfFight(r, land, th, src, n, per, again, rowW, rowH, dieU, gap, shift, halfW, up, down, all);
        if (ok != null) { if (Boolean.getBoolean("film.debug")) System.out.println("DICE-MOVED " + r.title.key + " to " + ok); land = ok; }
      }
      // in play, a battle's dice placed by core DiceLanding.place (v0.136.0, standard "Dice on the battlefield"; Mark, 29 Dec
      // 2026: "adopt the CCN approach as standard"): the candidates are CCA's own places best first, kept off the fight's
      // hexes, in view, and off the places CCA keeps clear (the roll before, the key area, the balloons, the First Strike
      // card). Films, an Initiative die, a dragged box and a sword rolled again keep CCA's own layout.
      double[][] corePos = null;
      if (!film && secBox == null && cwPos == null && !bigInit && again >= n && th != null && n > 0) {
        Object[] cl = coreLanded.get(r);
        if (cl == null) {
          ccue.ui.DiceLanding.Size ds = ccue.ui.DiceLanding.size(dieU, scale, rings);
          final Rectangle2D prev = all == null ? null : (Rectangle2D) all.clone(), dv = diceView(), lv = liveView();
          final double du = ds.dieU; final List<Point2D> keys0 = new ArrayList<>(keys);
          final Rectangle2D fsc = fsShow != null ? (Rectangle2D) fsShow[10] : null;
          final List<Rectangle2D> avoid = new ArrayList<>();
          for (Rectangle2D bp : new Rectangle2D[] { balloonOn() ? bPanA : null, balloonOn() ? bPanB : null, fsc })
            if (bp != null) avoid.add(new Rectangle2D.Double((bp.getX() - ox) / scale, (bp.getY() - oy) / scale, bp.getWidth() / scale, bp.getHeight() / scale));
          for (Rectangle2D cr : landing.rects.values()) if (cr != null) avoid.add(new Rectangle2D.Double(cr.getX(), cr.getY(), cr.getWidth(), cr.getHeight() + R * 0.6));   // nor under a card landed on the battlefield (and its note)
          final int nn = n;
          java.util.function.Predicate<double[][]> inView = q -> {
            for (int i = 0; i < nn; i++) for (Rectangle2D v : new Rectangle2D[] { dv, lv })
              if (v != null && !v.contains(q[i][0] - du * 0.6, q[i][1] - du * 0.6, du * 1.2, du * 1.2)) return false;
            return true;
          };
          java.util.function.Predicate<double[][]> allowed = q -> {
            Rectangle2D bx = null; for (int i = 0; i < Math.min(nn, q.length - 1); i++) { Rectangle2D d = new Rectangle2D.Double(q[i][0] - du * 0.9, q[i][1] - du * 0.9, du * 1.8, du * 1.8); if (bx == null) bx = d; else bx.add(d); }
            if (bx == null) return true;
            if (prev != null && prev.intersects(bx)) return false;
            for (Point2D kp : keys0) if (bx.intersects(kp.getX() - R * 0.62, kp.getY() - R * 0.62, R * 1.24, R * 1.24)) return false;
            for (Rectangle2D a : avoid) if (a.intersects(bx)) return false;
            return true;
          };
          List<Point2D> cands = diceCands(gm, th, src, Math.max(3, n)); cands.add(0, land);
          ccue.ui.DiceLanding.Landing L = ccue.ui.DiceLanding.place(cands, n, 0, idx, ds, R, boardW(), boardH(), dv, 0, 0, fightHexes(th, src), inView, allowed);
          if (coreLanded.size() > 64) coreLanded.clear();
          cl = new Object[] { L, ds }; coreLanded.put(r, cl);
        }
        ccue.ui.DiceLanding.Landing L = (ccue.ui.DiceLanding.Landing) cl[0]; ccue.ui.DiceLanding.Size ds = (ccue.ui.DiceLanding.Size) cl[1];
        corePos = L.pos; land = L.land; dieU = ds.dieU; gap = ds.gap; rowH = ds.rowH; rowW = per * dieU + (per - 1) * gap;
      }
      double x0 = land.getX() - rowW / 2 + dieU / 2, y0 = land.getY() - (rows - 1) * rowH / 2;
      if (src == null) src = new Point2D.Double(land.getX() + R * 2, land.getY() - R);
      src = new Point2D.Double(Math.max(dieU, Math.min(boardW() - dieU, src.getX())), Math.max(dieU * 1.3, Math.min(boardH() - dieU, src.getY())));
      List<Dice3D.Throw> throwsL = new ArrayList<>(); double end = 0, fEnd = firstEnd(r, idx);
      int firstRows = (again + per - 1) / per;
      for (int i = 0; i < n; i++) {
        Random jr = new Random(idx * 7919L + i);
        int slot = i < again ? i : i - again, row = i < again ? slot / per : firstRows + slot / per;
        double lx = x0 + (slot % per) * (dieU + gap) + (jr.nextDouble() - 0.5) * gap * jit, ly = y0 + row * rowH + (i >= again ? shift : 0) + (jr.nextDouble() - 0.5) * gap * jit;
        if (corePos != null) { lx = corePos[i][0]; ly = corePos[i][1]; }
        Dice3D.Throw d = new Dice3D.Throw(dice.get(i), src.getX(), src.getY(), lx, ly, idx * 104729L + i, throwDelay(r, i, fEnd));
        throwsL.add(d); end = Math.max(end, d.end());
      }
      if (t0 > 0) prevEnd = t0 + (long) ((end + 0.4) * 1000);
      List<Dice3D.Throw> order = new ArrayList<>(throwsL); final double tt = t; order.sort(Comparator.comparingDouble(d -> d.landed(tt) ? 0 : 1));
      Graphics2D gd = (Graphics2D) g.create();
      gd.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      boolean settled = t >= end + 0.15;
      if (!settled) moving = true;
      if (settled && rings && r.hitFaces != null) {   // the dice that counted, ringed on the table round their base
        int[] eff = DiceEffect.of(gm, idx); int hitsLeft = eff[0], flagsLeft = eff[1];   // only the dice that took effect (no overkill, no flags on the eliminated or ignored)
        for (Dice3D.Throw d : throwsL) {
          boolean hit = r.hitFaces.contains(d.face), flag = !hit && d.face == Face.FLAG;
          if (hit) { if (hitsLeft <= 0) continue; hitsLeft--; } else if (flag) { if (flagsLeft <= 0) continue; flagsLeft--; } else continue;
          ccue.ui.DiceLanding.ring(gd, d.lx, d.ly, dieU, hit);   // core DiceLanding (v0.132.0)
        }
      }
      for (Dice3D.Throw d : order) Dice3D.paint(gd, d, t, dieU);
      for (Dice3D.Throw d : throwsL) parts.add(new Rectangle2D.Double(d.lx - dieU * 0.9, d.ly - dieU * 0.9, dieU * 1.8, dieU * 1.8));   // each die where it lands: a press there takes the dice
      if (again < n && t >= fEnd) {   // the swords rolled again: a thin line between the two throws and its label
        double ly = y0 + (firstRows - 0.5) * rowH + shift / 2;
        Graphics2D gl = (Graphics2D) g.create(); gl.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        gl.setColor(new Color(255, 255, 255, 150)); gl.setStroke(new BasicStroke((float) Math.max(1, dieU * 0.04), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1, new float[] { (float) (dieU * 0.12), (float) (dieU * 0.12) }, 0));
        gl.draw(new java.awt.geom.Line2D.Double(x0 - dieU * 0.6, ly, x0 + rowW - dieU * 0.4, ly));
        String lab = n - again == 1 ? I18n.t("ui.board.swordAgain") : I18n.t("ui.board.swordsAgain", n - again);
        gl.setFont(new Font("SansSerif", Font.BOLD, (int) Math.max(9, Math.round(11 / Math.max(scale, 0.35) * 0.9 * fz)))); FontMetrics lm = gl.getFontMetrics();
        double lw = lm.stringWidth(lab) + 10, lh = lm.getHeight() + 2, lxx = x0 + rowW / 2 - dieU / 2 - lw / 2;
        gl.setColor(new Color(20, 22, 18, 200)); gl.fill(new RoundRectangle2D.Double(lxx, ly - lh / 2, lw, lh, 8, 8)); parts.add(new Rectangle2D.Double(lxx, ly - lh / 2, lw, lh));
        gl.setColor(new Color(255, 225, 150)); gl.drawString(lab, (float) (lxx + 5), (float) (ly - lh / 2 + lm.getAscent() + 1));
        gl.dispose();
      }
      String cap; try { cap = settled && r.result != null ? I18n.r(gm, r.result) : r.title != null ? I18n.r(gm, r.title) : ""; } catch (RuntimeException e) { cap = ""; }
      if (bigInit && settled && r.title != null && !dice.isEmpty()) {
        try { cap = I18n.r(gm, r.title) + ": " + I18n.t("face." + dice.get(0).name()) + (r.result != null ? " (" + I18n.r(gm, r.result) + ")" : ""); } catch (RuntimeException e) { }
      }
      Rectangle2D box = new Rectangle2D.Double(x0 - dieU * 0.9, y0 - dieU * 0.9, rowW + dieU * 0.8, (rows - 1) * rowH + shift + dieU * 1.8);
      if (corePos != null) { box = null; for (int i = 0; i < n; i++) { Rectangle2D d = new Rectangle2D.Double(corePos[i][0] - dieU * 0.9, corePos[i][1] - dieU * 0.9, dieU * 1.8, dieU * 1.8); if (box == null) box = d; else box.add(d); } }
      if (cap != null && !cap.isEmpty() && !bigInit && !film && th != null) {   // core DiceLanding's caption: under the dice, else wherever it covers none of the fight
        List<Shape> fightO = new ArrayList<>(); for (Point2D fc : fightHexes(th, src)) fightO.add(hexPath(fc, R));
        Rectangle2D cr = ccue.ui.DiceLanding.caption(gd, cap, land.getX(), box, fightO, boardH(), sideColor(r.side), R, scale); box.add(cr); parts.add(cr);
      } else if (cap != null && !cap.isEmpty()) {   // the film's larger dice, an Initiative die: sized to them
        Font f = new Font("SansSerif", Font.BOLD, (int) Math.max(11, Math.round(13 / Math.max(scale, 0.35) * 0.9 * fz * (bigInit ? 1.6 : 1)))); gd.setFont(f);
        FontMetrics fm = gd.getFontMetrics(); double maxW = R * (bigInit ? 7 : 4) * fz;
        int lw = (int) maxW, tw = TextFit.widest(fm, cap, lw), nl = TextFit.count(fm, cap, lw);   // wrapped, never cut (core "Wrap, never truncate")
        double cw = tw + 14, chh = fm.getHeight() * nl + 4, cx = land.getX() - cw / 2, cy = box.getMaxY() + 4;
        gd.setColor(new Color(20, 22, 18, 200)); gd.fill(new RoundRectangle2D.Double(cx, cy, cw, chh, 10, 10));
        gd.setColor(sideColor(r.side)); gd.fill(new Rectangle2D.Double(cx + 3, cy + 3, 4, chh - 6));
        gd.setColor(Color.WHITE); TextFit.draw(gd, cap, cx + 10, cy + fm.getAscent() + 2, tw, -1);
        box.add(new Rectangle2D.Double(cx, cy, cw, chh)); parts.add(new Rectangle2D.Double(cx, cy, cw, chh));
      }
      gd.dispose();
      if (all == null) { all = box; if (secBox == null) cwLandOff = new Point2D.Double(land.getX() - box.getX(), land.getY() - box.getY()); } else all.add(box);
    }
    cwBounds = all;   // a click clears them (until the next roll), a drag moves them, as the combat window
    cwParts = parts;   // but only on a die or a caption, never the board between them (core DiceLanding.pressed, v0.202.0; Neptune found it)
    if (diceMoving && !moving) SwingUtilities.invokeLater(this::repaint);   // landed: what waited for them (the attack's outlines) is drawn once more
    diceMoving = moving;
    if (moving) { if (!diceTimer.isRunning()) diceTimer.start(); } else diceTimer.stop();
  }
  /** The rolls on show: those of the latest step that rolled ({@link #rollBatch} on), until a card is drawn after them. */
  private int shownSeen = -1, rollBatch, logAtBatch; private String shownGame;
  private static final java.util.Set<String> DRAWS = new java.util.HashSet<>(java.util.Arrays.asList(
      "log.draws", "log.firstStrikeDraw", "log.handGrows", "log.bannerCards", "log.cdgDiscardDrawn", "log.epicDrawThree", "log.epicDraws", "log.manualDraw", "log.cdgForced"));
  boolean latestRolls(Game gm) {
    int n = gm.rolls.size(), logN = gm.logMsgs().size();
    if (!java.util.Objects.equals(shownGame, gameKey) || n < shownSeen || shownSeen < 0) {   // another game, an undo, a load: the last roll alone
      // (with the battle's earlier rolls when they are of the same battle: a First Strike's dice, then the attack's, Raphia
      // 28 Nov 2026, where a film segment opening on the strike showed the attack's dice alone)
      shownGame = gameKey; shownSeen = n; rollBatch = Math.max(0, gm.battleRollStart < n ? Math.min(n - 1, gm.battleRollStart) : n - 1); logAtBatch = logN;
      for (int i = logN - 1; i >= 0 && i >= logN - 60; i--) { String k = gm.logMsgs().get(i).key; if (k.equals("log.roll") || k.startsWith("log.epicInit")) break; if (DRAWS.contains(k)) { logAtBatch = -1; break; } }
    } else if (n > shownSeen) { rollBatch = shownSeen; shownSeen = n; logAtBatch = logN; }
    if (logAtBatch < 0) return false;
    java.util.List<ccue.engine.Msg> lm = gm.logMsgs();
    for (int i = logAtBatch; i < lm.size(); i++) if (DRAWS.contains(lm.get(i).key)) { logAtBatch = -1; return false; }
    logAtBatch = lm.size();
    return true;
  }
  /** Where an Epic Initiative die lands: the middle of its section, on the rolling side's half of the battlefield (board
   *  units), or null for any other roll. */
  /** The step count when each roll was first drawn (the Initiative die shows for that step only). */
  final Map<Game.Roll, Integer> rollSeenAt = new IdentityHashMap<>();
  /** When each roll was first drawn (ms), and how long a battle's dice stay once a leader check waits on them. */
  final Map<Game.Roll, Long> shownMs = new IdentityHashMap<>();
  static final long CHECK_CLEAR_MS = Long.getLong("ccaue.checkClearMs", 2200);
  static boolean initiativeRoll(Game.Roll r) { return r.title != null && "roll.epicInitiative".equals(r.title.key); }
  /** An Initiative die's drag since its roll (board units), for the rolls it was made on. */
  Point2D initDrag = new Point2D.Double(); String initDragKey;
  /** Where the dice land in their box (from its top left): a dragged box then stays exactly where it was put. */
  Point2D cwLandOff;
  /** The hex centres of an Initiative die's section on the rolling side's half (where the die may be put), or null. */
  Rectangle2D initiativeBox(Game gm, Game.Roll r) {
    if (r.title == null || !"roll.epicInitiative".equals(r.title.key) || r.title.args.length == 0 || !(r.title.args[0] instanceof ccue.engine.Msg.K)) return null;
    String code = ((ccue.engine.Msg.K) r.title.args[0]).key.replace("epic.secs.", "").replace("epic.short.", "");
    int fi = "LCR".indexOf(code.isEmpty() ? '?' : code.charAt(0)); if (fi < 0) return null;
    Flank f = Flank.values()[fi]; Rectangle2D box = null;
    for (Hex h : gm.board.allHexes()) {
      EnumSet<Flank> fs = gm.board.flanks(h, r.side);
      if (fs.size() != 1 || !fs.contains(f)) continue;
      Point2D c = centre(h); if ((c.getY() > boardH() / 2) != ((r.side == Side.BOTTOM) != flipped)) continue;
      if (box == null) box = new Rectangle2D.Double(c.getX(), c.getY(), 0, 0); else box.add(c);
    }
    return box;
  }
  Point2D initiativeSpot(Game gm, Game.Roll r) {
    if (r.title == null || !"roll.epicInitiative".equals(r.title.key) || r.title.args.length == 0 || !(r.title.args[0] instanceof ccue.engine.Msg.K)) return null;
    String code = ((ccue.engine.Msg.K) r.title.args[0]).key.replace("epic.secs.", "").replace("epic.short.", "");
    int fi = "LCR".indexOf(code.isEmpty() ? '?' : code.charAt(0)); if (fi < 0) return null;
    Flank f = Flank.values()[fi];
    double x = 0, y = 0; int k = 0;
    for (Hex h : gm.board.allHexes()) {
      EnumSet<Flank> fs = gm.board.flanks(h, r.side);
      if (fs.size() != 1 || !fs.contains(f)) continue;
      Point2D c = centre(h); boolean ownHalf = (c.getY() > boardH() / 2) == ((r.side == Side.BOTTOM) != flipped);
      if (!ownHalf) continue;
      x += c.getX(); y += c.getY(); k++;
    }
    return k == 0 ? null : new Point2D.Double(x / k, y / k);
  }
  /** The combat window: every roll of the current battle (attack, battle back, leader checks…), stacked beside the target. */
  /** The combat window's place (board units) while painted, a position the player dragged it to, and the rolls it was closed at. */
  Rectangle2D cwBounds; List<Rectangle2D> cwParts; Point2D cwPos; String cwClosedAt; Point cwPress; boolean cwMoved;
  /** Identifies what the window shows: closing hides it until another roll is made. */
  String rollsKey() { Game gm = g(); return gm == null ? "" : gm.historySize() > 0 ? gm.rolls.size() + "@" + gm.turnRollStart : ""; }
  boolean cwHit(Point p) { return cwParts == null ? hitsUpright(cwBounds, p.x, p.y) : cwBounds != null && ccue.ui.DiceLanding.pressed(cwParts, r -> hitsUpright(r, p.x, p.y)); }
  void paintCombatWindow(Graphics2D g) {
    cwParts = null;   // the combat window (a box of its own): all of it takes the press
    if (panelUp() || film && filmPanel && gm0PanelRoll()) { cwBounds = null; return; }   // a film's combat panel holds the dice (and they are not shown again after it)
    spotLeaders.clear();   // set again below while a leader's own dice are on show
    Game gm = g();
    cwBounds = null;
    if (!ViewOptions.on(Opt.COMBAT_WINDOW)) return;
    if (rollsKey().equals(cwClosedAt)) return;   // closed by the player until the next roll
    int from = Math.max(gm.battleRollStart, gm.turnRollStart);
    // a step whose dice end the turn (a battle back that ends the last fight, the card drawn in the same step) keeps them
    // on show until they have landed and been read (Mark, 29 Nov 2026, Raphia: "his elephant is killed in battle back but
    // I see no dice roll"): the card drawn cleared them before they were thrown
    long seenBy = resultsAt; for (Long v : rollShownAt.values()) seenBy = Math.max(seenBy, v);
    boolean ending = stepRolled && rollsFrom < gm.rolls.size() && gm.rolls.size() <= gm.turnRollStart && Clock.now() < seenBy + READ_MS;
    if (ending) {
      from = rollsFrom;
      if (!film) { javax.swing.Timer t = new javax.swing.Timer((int) Math.max(20, seenBy + READ_MS - Clock.now() + 20), e -> repaint()); t.setRepeats(false); t.start(); }
    } else {
    if (from >= gm.rolls.size()) {               // nothing rolled yet in this battle: keep the previous roll of this turn on show
      if (gm.rolls.size() <= gm.turnRollStart) return;
      if (film) return;   // not in a film: dice already read are not shown again by the next fight (Mark, 30 Nov 2026: "do not re-dispaly used dice either- it is confusing to the viewer")
      from = gm.rolls.size() - 1;
    }
    // each new roll replaces the last set, and a card drawn clears it (Mark, 18 Nov 2026): only the rolls of the latest
    // step that rolled, until a card is drawn
    if (!latestRolls(gm)) return;
    }
    if (camera.zoomingIn()) return;   // the close-up's rolls show once the board has zoomed in, beside the battle (Mark, 18 Nov 2026)
    { Decision dn = gm.decision();   // the dice leave once a leader check waits, after they have been seen, so the check stands alone (Mark, 19 Nov 2026, as CCN UE)
      if (dn != null && dn.kind == Kind.LEADER_CHECK && gm.rolls.size() > 0) {
        Game.Roll last = gm.rolls.get(gm.rolls.size() - 1);
        long seen = shownMs.computeIfAbsent(last, r -> Clock.now()), left = Math.max(seen + CHECK_CLEAR_MS, resultsAt + READ_MS * 2) - Clock.now();   // never before they have landed and their hits come off
        if (left <= 0) return;
        javax.swing.Timer t = new javax.swing.Timer((int) left + 20, e -> repaint()); t.setRepeats(false); t.start();
      } }
    if (!ending) from = Math.max(from, rollBatch);
    if (gm == rampGame && rampDiceFrom > from && rampDiceFrom < gm.rolls.size() && Clock.now() >= rampDiceAt) from = rampDiceFrom;   // a Rampage's phase: the attack's dice have gone
    if (film && from < filmDiceFrom) { from = filmDiceFrom; if (from >= gm.rolls.size()) return; }   // a film's segue: the dice of before the jump are not shown
    List<Game.Roll> show = gm.rolls.subList(Math.max(from, gm.rolls.size() - 4), gm.rolls.size());
    // an Initiative die goes once its order is taken or play moves on (Mark, 19 Nov 2026): it shows for the step it was rolled in only
    for (Game.Roll r : show) rollSeenAt.putIfAbsent(r, gm.historySize());
    if (show.stream().anyMatch(r -> initiativeRoll(r) && rollSeenAt.get(r) < gm.historySize())) {
      List<Game.Roll> keep = new ArrayList<>(); for (Game.Roll r : show) if (!(initiativeRoll(r) && rollSeenAt.get(r) < gm.historySize())) keep.add(r);
      if (keep.isEmpty()) return;
      if (keep.size() < show.size()) { if (ViewOptions.on(Opt.DICE_ON_BOARD)) { paintBoardDice(g, gm, keep, gm.rolls.indexOf(keep.get(0))); return; } show = keep; }
    }
    if (ViewOptions.on(Opt.DICE_ON_BOARD)) { paintBoardDice(g, gm, show, gm.rolls.size() - show.size()); return; }
    Game.Roll first = show.get(0);
    for (Game.Roll r : show) if (r.targetId > 0) try { if (gm.piece(r.targetId).isLeader()) spotLeaders.add(r.targetId); } catch (RuntimeException e) { }
    Point2D at = new Point2D.Double(boardW() / 2, boardH() / 2);
    if (first.targetId > 0) { Piece t = gm.piece(first.targetId); Hex th = first.at != null ? first.at : t.hex != null ? t.hex : lastPos.get(t.id); if (th != null) at = centre(th); }
    { int fi = gm.rolls.size() - show.size(); if (gm == cwAnchorGame && fi == cwAnchorRoll && cwAnchor != null) at = cwAnchor; else { cwAnchorGame = gm; cwAnchorRoll = fi; cwAnchor = at; } }   // where the battle was: the window does not follow a retreat or an advance (Mark, 19 Nov 2026)
    { Point2D sec = initiativeSpot(gm, show.get(show.size() - 1)); if (sec != null) at = sec; }   // Epic: the Initiative die in the section it was rolled for (Mark, 18 Nov 2026)
    int dw = 46, maxN = 1; for (Game.Roll r : show) maxN = Math.max(maxN, r.faces.size());
    double w = Math.max(440, maxN * (dw + 6) + 30), h = 124;
    double[] hs = new double[show.size()]; double total = 6 * (show.size() - 1);   // a box grows for a title or result that wraps
    { int i = 0; for (Game.Roll r : show) { hs[i] = h + rollExtra(r, w); total += hs[i++]; } }
    // the window keeps the size it has in the player's own view through the close-up (at least 360 pixels wide), and never takes more than half
    // the width or two thirds of the height of the view it is shown in (Mark, 18 Nov 2026)
    Rectangle2D view = diceView();
    double k = 1;
    if (camera.active() && cuView != null && cuSaved != null && cuZ > 0 && userZoom > 0) {
      double fit = scale / userZoom;   // at least 360 pixels wide on screen in the close-up, so it reads at a glance
      k = Math.max(cuSaved[0] / cuZ, Math.min(1, 360 / (w * fit * cuZ)));
    }
    k = Math.min(k, Math.min(view.getWidth() * 0.5 / w, view.getHeight() * 0.67 / total));
    double kw = w * k, kt = total * k;
    Point2D best = clearSpot(gm, show, at, kw, kt, view);
    double x = best.getX(), y = best.getY();
    if (cwPos != null) { x = cwPos.getX(); y = cwPos.getY(); }
    Point2D in = keepIn(liveView(), x, y, kw, kt);   // on screen at every step of the zoom
    x = in.getX(); y = in.getY();
    cwBounds = new Rectangle2D.Double(x, y, kw, kt);
    Graphics2D gk = (Graphics2D) g.create();
    gk.translate(x, y); gk.scale(k, k);
    double yy = 0;
    { int i = 0; for (Game.Roll r : show) { paintRollBox(gk, r, 0, yy, w, hs[i], dw); yy += hs[i++] + 6; } }
    // close mark (the whole window closes on a click; drag it by any part to move it)
    gk.setColor(Color.WHITE); gk.setStroke(new BasicStroke(2.4f));
    double cx = w - 20, cy = 15;
    gk.draw(new Line2D.Double(cx - 6, cy - 6, cx + 6, cy + 6)); gk.draw(new Line2D.Double(cx - 6, cy + 6, cx + 6, cy - 6));
    gk.dispose();
  }
  /** Where the combat window goes: clear of every unit and leader in or near the battle (the targets and their
   *  neighbours, the ordered pieces, the hexes and pieces the current decision offers), as near the target as possible. */
  private String cwSpotKey; private Point2D cwSpot;
  private Game cwAnchorGame; private int cwAnchorRoll = -1; private Point2D cwAnchor;
  Point2D clearSpot(Game gm, List<Game.Roll> show, Point2D at, double w, double h, Rectangle2D view) {
    Decision d = gm.decision();
    // chosen once for a set of rolls and a view: later steps (a retreat, an advance, the next decision) do not move it (Mark, 19 Nov 2026)
    String key = System.identityHashCode(gm) + "|" + gm.rolls.size() + "|" + flipped + "|" + (int) w + "x" + (int) h
        + "|" + Math.round(view.getX() / 8) + "," + Math.round(view.getY() / 8) + "," + Math.round(view.getWidth() / 8) + "," + Math.round(view.getHeight() / 8);
    if (key.equals(cwSpotKey)) return cwSpot;
    Set<Hex> busy = new HashSet<>();
    for (Game.Roll r : show) if (r.targetId > 0) {
      Piece t = gm.piece(r.targetId); Hex th = r.at != null ? r.at : t.hex != null ? t.hex : lastPos.get(t.id);
      if (th != null) { busy.add(th); busy.addAll(gm.board.neighbours(th)); }
    }
    for (Piece p : gm.pieces()) if (!p.gone && p.hex != null && (p.ordered || p.detached || (selected != null && p.id == selected))) {
      busy.add(p.hex);
      if (!p.isLeader() && p.side == gm.active()) try { busy.addAll(gm.targets(p)); } catch (RuntimeException e) { /* not in a battle phase */ }
    }
    if (d != null) {
      busy.addAll(d.hexes);
      for (int id : d.pieces) { Piece p = gm.piece(id); if (p.hex != null) busy.add(p.hex); }
      if (d.subject > 0) { Piece p = gm.piece(d.subject); if (p.hex != null) { busy.add(p.hex); busy.addAll(gm.board.neighbours(p.hex)); } }
    }
    List<Point2D> discs = new ArrayList<>(); for (Hex hx : busy) discs.add(centre(hx));
    List<Point2D> others = new ArrayList<>();   // other pieces: avoided too where the board allows
    for (Piece p : gm.pieces()) if (!p.gone && p.hex != null && !busy.contains(p.hex)) others.add(centre(p.hex));
    // only where it is on screen (the view), off the side bands where the view allows
    double minX = view.getX(), maxX = Math.max(minX, view.getMaxX() - w);
    double minY = Math.max(view.getY(), Math.min(BAND, view.getMaxY() - h)), maxY = Math.max(minY, Math.min(view.getMaxY(), boardH() - BAND) - h);
    double step = Math.max(4, Math.min(16, Math.min(view.getWidth(), view.getHeight()) / 40));
    double rr = R * 0.9, bestScore = Double.MAX_VALUE; Point2D best = new Point2D.Double(minX, minY);
    for (double y = minY; y <= maxY + 0.1; y += step) for (double x = minX; x <= maxX + 0.1; x += step) {
      int hits = 0;
      for (Point2D c : discs) {
        double nx = Math.max(x, Math.min(c.getX(), x + w)), ny = Math.max(y, Math.min(c.getY(), y + h));
        if ((c.getX() - nx) * (c.getX() - nx) + (c.getY() - ny) * (c.getY() - ny) < rr * rr) hits++;
      }
      int near = 0;
      for (Point2D c : others) {
        double nx = Math.max(x, Math.min(c.getX(), x + w)), ny = Math.max(y, Math.min(c.getY(), y + h));
        if ((c.getX() - nx) * (c.getX() - nx) + (c.getY() - ny) * (c.getY() - ny) < rr * rr * 0.6) near++;
      }
      double cx = x + w / 2, cy = y + h / 2;
      double score = hits * 1e7 + near * 1e4 + at.distance(cx, cy);
      if (score < bestScore) { bestScore = score; best = new Point2D.Double(x, y); }
    }
    cwSpotKey = key; cwSpot = best;
    return best;
  }
  static final Font ROLL_FONT = new Font("SansSerif", Font.BOLD, 13);
  /** The lines a roll box's title and result take beyond one each, wrapped (core "Wrap, never truncate"). */
  int[] rollLines(Game.Roll r, double w) {
    FontMetrics fm = getFontMetrics(ROLL_FONT);
    return new int[] { TextFit.count(fm, I18n.r(g(), r.title), (int) (w - 44)), TextFit.count(fm, I18n.r(g(), r.result), (int) (w - 30)) };
  }
  double rollExtra(Game.Roll r, double w) { int[] n = rollLines(r, w); return (n[0] - 1 + n[1] - 1) * getFontMetrics(ROLL_FONT).getHeight(); }
  void paintRollBox(Graphics2D g, Game.Roll r, double x, double y, double w, double h, int dw) {
    int[] nl = rollLines(r, w); int lh = getFontMetrics(ROLL_FONT).getHeight(), top = (nl[0] - 1) * lh;
    RoundRectangle2D box = new RoundRectangle2D.Double(x, y, w, h, 16, 16);
    g.setColor(new Color(0, 0, 0, 90)); g.fill(new RoundRectangle2D.Double(x + 5, y + 6, w, h, 16, 16));
    g.setColor(new Color(0xf6f0dc)); g.fill(box);
    Color sc = r.side == null ? Color.DARK_GRAY : sideColor(r.side);
    g.setColor(sc); g.fill(new RoundRectangle2D.Double(x, y, w, 30 + top, 16, 16)); g.fill(new Rectangle2D.Double(x, y + 15, w, 15 + top));
    g.setColor(new Color(0x8c7a52)); g.setStroke(new BasicStroke(2f)); g.draw(box);
    g.setColor(Color.WHITE); g.setFont(ROLL_FONT);
    TextFit.draw(g, I18n.r(g(), r.title), x + 12, y + 20, w - 44, -1);
    double dx = x + 15, dy = y + 38 + top;
    for (Face f : r.faces) {
      BufferedImage im = face(f);
      if (im != null) g.drawImage(im, (int) dx, (int) dy, dw, dw, null);
      else { g.setColor(Color.GRAY); g.fillRect((int) dx, (int) dy, dw, dw); }
      dx += dw + 6;
    }
    if (r.faces.isEmpty()) { g.setColor(Color.DARK_GRAY); g.setFont(new Font("SansSerif", Font.ITALIC, 13)); g.drawString(I18n.t("ui.board.noDice"), (float) x + 15, (float) (dy + 28)); }
    g.setColor(new Color(0x3a2a10)); g.setFont(ROLL_FONT);
    TextFit.draw(g, I18n.r(g(), r.result), x + 15, y + h - 13 - (nl[1] - 1) * lh, w - 30, -1);
  }
  static void drawCentred(Graphics2D g, String s, double x, double y, int halo) {
    FontMetrics fm = g.getFontMetrics(); float sx = (float) (x - fm.stringWidth(s) / 2.0);
    Color c0 = g.getColor();
    if (halo < 0) {   // a dark halo (white text on water)
      g.setColor(new Color(10, 30, 50, 170));
      for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) g.drawString(s, sx + dx * 1.6f, (float) y + dy * 1.6f);
    }
    if (halo > 0) {
      g.setColor(new Color(255, 255, 240, 210));
      for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) g.drawString(s, sx + dx * 1.6f, (float) y + dy * 1.6f);
    }
    g.setColor(c0);
    g.drawString(s, sx, (float) y);
  }

  // ---------------------------------------------------------------- pinned aids (right-click › Show the unit's aid)

  void paintAids(Graphics2D g) {
    Game gm = g();
    for (Iterator<Integer> it = aids.iterator(); it.hasNext();) {
      Piece u = gm.piece(it.next());
      if (u.gone || u.hex == null) { it.remove(); continue; }
      JLabel lab = new JLabel("<html>" + MiniAid.unit(gm, u) + "<br><font size=2>" + I18n.t("ui.board.aidCloseHint") + "</font></html>");
      lab.setOpaque(true); lab.setBackground(new Color(0xf6f0dc));
      lab.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(sideColor(u.side), 3), BorderFactory.createEmptyBorder(2, 4, 2, 4)));
      BufferedImage sticker = art(u);
      Dimension d = lab.getPreferredSize();
      int iw = sticker == null ? 0 : 58;
      Point2D bp = centre(u.hex);
      Point2D p = toScreen(bp.getX(), bp.getY());
      double rr = R * scaleAt(bp);
      double w = d.width + iw, h = Math.max(d.height, iw);
      double x = p.getX() + rr * 0.9, y = p.getY() - h / 2;
      if (x + w > getWidth() - 4) x = p.getX() - rr * 0.9 - w;
      y = Math.max(4, Math.min(y, getHeight() - h - 4));
      g.setColor(new Color(0, 0, 0, 80)); g.fill(new Rectangle2D.Double(x + 4, y + 5, w, h));
      g.setColor(new Color(0xf6f0dc)); g.fill(new Rectangle2D.Double(x, y, w, h));
      if (sticker != null) g.drawImage(sticker, (int) x + 3, (int) (y + (h - 52) / 2), 52, 52 * sticker.getHeight() / sticker.getWidth(), null);
      lab.setSize(d);
      Graphics2D lg = (Graphics2D) g.create((int) (x + iw), (int) y, d.width, d.height);
      lab.paint(lg); lg.dispose();
    }
  }

  // ---------------------------------------------------------------- hover

  String hoverHtml(Hex at) {
    Game gm = g();
    StringBuilder sb = new StringBuilder("<html>");
    boolean full = ViewOptions.on(Opt.ACCESSIBLE_TEXT);
    // the heading only when it adds something: a place name (a city, a river), or the full description; the terrain itself
    // is named once, in the terrain aid below (Mark, 19 Nov 2026: the terrain name was shown twice)
    String lbl = gm.board.placeName(at);
    if (full || (lbl != null && !lbl.isEmpty())) sb.append("<b>").append(I18n.cap(full ? I18n.describe(gm, at) : I18n.place(gm, at))).append("</b><br>");
    Piece u = shownUnitAt(gm, at), l = gm.leaderAt(at);
    if (u != null && gm.hidden(u) && !c.canAct(u.side)) u = null;   // hidden units: nothing to see
    if (l != null && gm.hidden(l) && !c.canAct(l.side)) l = null;
    if (u != null) {
      sb.append(MiniAid.unit(gm, u));
      if (u.ordered) sb.append("<br><font size=2>").append(I18n.t("ui.board.hover.ordered")).append(orderedBy(gm, u)).append(u.moved > 0 ? I18n.t("ui.board.stateMoved", u.moved) : "")
        .append(u.battled ? I18n.t("ui.board.stateBattled") : u.noBattle ? I18n.t("ui.board.stateMayNotBattle") : "").append("</font>");
    } else if (l != null) sb.append(I18n.t("ui.board.hover.leaderAlone", I18n.piece(gm, l))).append(l.ordered || l.detached ? I18n.t("ui.board.hover.leaderOrdered") + orderedBy(gm, l) : "");
    // open ground says nothing unless something there changes it (Mark, 29 Dec 2026, standard "Hover leaves out open ground")
    if (gm.board.terrain(at) != Terrain.CLEAR || gm.board.hasRamparts(at) || sb.length() == "<html>".length()) {
      if (sb.length() > "<html>".length()) sb.append("<hr>");
      sb.append(MiniAid.terrain(gm, at));
    }
    Decision d = gm.decision();
    if (d != null && d.kind == Kind.COMBAT && selected != null) {
      Piece a = gm.piece(selected);
      if (gm.targets(a).contains(at)) sb.append("<br><font color='#aa1111'><b>").append(I18n.t("ui.dice", gm.previewDice(a, at))).append("</b></font>");
    }
    return sb.append("</html>").toString();
  }

  /** A missed Shift release (Mark, 31 Dec 2026, MacBook: the full unit card showed without Shift, after Mac screenshots,
   *  whose shortcut uses Shift and can take the key's release away from the module): every mouse move carries the Shift
   *  key's real state, so "Shift held" that the pointer says is not held is let go. */
  /** Shift pressed or let go (core UnitDetails, v0.219.0: from every input event and, on a Mac, the key itself): the card
   *  on show is put back as it should be now, pointer still or not. Only boards on screen listen. */
  private final Runnable detailsChanged = () -> { if (hover != null && isShowing()) { Magnifier.hide(); hoverTimer.stop(); showHover(); } };
  @Override public void addNotify() { super.addNotify(); ccue.ui.UnitDetails.listen(detailsChanged); }
  @Override public void removeNotify() { ccue.ui.UnitDetails.unlisten(detailsChanged); super.removeNotify(); }
  static void shiftFromMouse(MouseEvent e) { if (ccue.ui.UnitDetails.shiftHeld() && !e.isShiftDown()) ccue.ui.UnitDetails.used(); }

  void showHover() {
    if (hover == null || g() == null || !isShowing()) return;
    { Piece hp = g().unitAt(hover) != null ? g().unitAt(hover) : g().leaderAt(hover); if (manualMine(hp) && (!ViewOptions.on(Opt.MANUAL_HOVER) || ViewOptions.correction)) return; }   // #32
    Game gm = g();
    Piece u = shownUnitAt(gm, hover), l = gm.leaderAt(hover);
    // nothing to tell on open clear ground (Mark, 19 Nov 2026): no unit, no leader, no place name, no ramparts
    String lbl = gm.board.placeName(hover);
    if (u == null && l == null && gm.board.terrain(hover) == Terrain.CLEAR && (lbl == null || lbl.isEmpty()) && !gm.board.hasRamparts(hover)) { Magnifier.hide(); return; }
    if (u != null || l != null) ccue.ui.Coach.signal("hover");   // the module tutorial
    Point sp = new Point(lastMouse); SwingUtilities.convertPointToScreen(sp, this);
    boolean shiftFull = ccue.ui.UnitDetails.full();   // Unit details (core v0.224.0): Shift held, the full details, whatever the setting
    if (!shiftFull && !c.studyPieces()) {   // the Unit summary (when on): the unit's name and blocks only
      if (u == null && l == null || !ccue.ui.UnitDetails.summary()) { Magnifier.hide(); return; }
      if (u != null && gm.hidden(u) && !c.canAct(u.side)) u = null;
      if (l != null && gm.hidden(l) && !c.canAct(l.side)) l = null;
      if (u == null && l == null) { Magnifier.hide(); return; }
      StringBuilder sb = new StringBuilder("<html>");
      if (u != null) sb.append("<b>").append(BattleNotes.esc(I18n.piece(gm, u))).append("</b> &nbsp;").append(I18n.t("ui.board.hover.minBlocks", u.blocks));
      if (l != null) sb.append(u != null ? "<br>" : "<b>").append(BattleNotes.esc(I18n.piece(gm, l))).append(u != null ? "" : "</b>");
      if (ccue.ui.UnitDetails.hint()) sb.append("<br><span style='color:#7a7060; font-size:smaller'>").append(BattleNotes.esc(I18n.t("ui.unitDetails.hint"))).append("</span>");   // until Shift has been used a few times
      JLabel lab = new JLabel(sb.append("</html>").toString());
      lab.setOpaque(true); lab.setBackground(new Color(0xf6f0dc));
      lab.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(sideColor((u != null ? u : l).side), 2), BorderFactory.createEmptyBorder(3, 6, 3, 6)));
      Magnifier.show(this, "min" + hover, lab, new Point(sp.x + 18, sp.y + 18), buttonsLeft());
      hoverShown = hoverSig(gm, hover);
      return;
    }
    JComponent card = c.studyPieces() && (u != null || l != null) ? UnitStudy.card(gm, u, u == null ? l : null)
        : Magnifier.piece(u == null ? null : art(u), l == null ? null : art(l), hoverHtml(hover));
    // the card stays inside the module's window (Mark, 21 Nov 2026): placed so that it fits, else beside the pointer
    Point at = new Point(sp.x + 22, sp.y + 22); int right = buttonsLeft();
    Window w = SwingUtilities.getWindowAncestor(this);
    if ((u != null || l != null) && w != null && w.isShowing()) {   // a unit's details: beside its hex and its neighbours, never over them (core UnitDetails)
      Point2D cc = centre(hover), ts = toScreen(cc.getX(), cc.getY()); Point us = new Point((int) Math.round(ts.getX()), (int) Math.round(ts.getY()));
      SwingUtilities.convertPointToScreen(us, this);
      Point place = ccue.ui.UnitDetails.place(card.getPreferredSize(), us, R * scaleAt(cc), new Rectangle(w.getLocationOnScreen(), w.getSize()));
      Magnifier.show(this, (shiftFull ? "shift" : "") + hover, card, place);
      if (shiftFull) ccue.ui.UnitDetails.shownFull();   // counts towards the hint going
      hoverShown = hoverSig(gm, hover);
      return;
    }
    if (w != null && w.isShowing()) {
      Rectangle wb = new Rectangle(w.getLocationOnScreen(), w.getSize()); Dimension d = card.getPreferredSize();
      right = Math.min(right, wb.x + wb.width - 6);
      if (at.x + d.width > right) at.x = Math.max(wb.x + 6, sp.x - 22 - d.width);
      if (at.y + d.height > wb.y + wb.height - 6) at.y = Math.max(wb.y + 6, sp.y - 22 - d.height);
    }
    Magnifier.show(this, hover, card, at, right);
    hoverShown = hoverSig(gm, hover);
  }

  // ---------------------------------------------------------------- input

  /** Is this player playing that piece's army in Manual (its hints, hover and clicks follow the Manual settings)? */
  boolean manualMine(Piece p) { return p != null && g() != null && c.canCorrect(p.side); }
  /** A single click that would take back an order waits out the double-click time: a double-click on an ordered unit
   *  (on to its move) no longer takes the order back and gives it again (Mark's Akragas games, 23 Nov 2026). */
  final ccue.ui.OrderedClick.Pending orderWait = new ccue.ui.OrderedClick.Pending(); private Runnable pendingRun;
  /** A click while a take-back waits: a second click of a double-click cancels it (the order stays); any other click lets
   *  it happen at once, first. */
  private void flushUnorder(boolean run) {
    if (!orderWait.waiting()) return;
    orderWait.cancel(); Runnable r = pendingRun; pendingRun = null;
    if (run && r != null) r.run();
    repaint();
  }
  /** The full-orders click would apply to this piece (every order given, ending them reveals nothing, it can then move). */
  boolean fullOrdersWorks(Game gm, Decision d, Piece p) {
    if (!clickThrough() || p == null || !p.ordered || p.side != d.side || !d.pieces.isEmpty() || !c.canFinish(d) || Epic.sim(gm)) return false;
    try { Game t = gm.copyOrReplay(); t.apply(new Action(Action.Type.ORDERS_DONE)); Decision td = t.decision(); return !t.lastStepRevealed() && td != null && td.kind == Kind.MOVE && td.pieces.contains(p.id); }
    catch (RuntimeException ex) { return false; }
  }
  private String hintKey; private boolean hintTakes;
  /** Over an ordered piece while orders remain: "Take back this order" (core OrderedClick, v0.251.0); null otherwise. */
  String takeBackHint(Hex h, MouseEvent e) {
    Game gm = g(); Decision d = gm == null ? null : gm.decision();
    if (h == null || d == null || d.kind != Kind.ORDER || d.pieces.isEmpty() || !c.canActOn(d) || Epic.sim(gm)) return null;
    Piece u = gm.unitAt(h), l = gm.leaderAt(h), p = l != null && onLeader(h, e) ? l : u != null ? u : l;
    if (p == null || !(p.ordered || p.detached) || !c.canActPiece(d, p)) return null;
    String key = System.identityHashCode(gm) + "|" + gm.historySize() + "|" + p.id;   // tried on a copy once per step and piece, not at every mouse move
    if (!key.equals(hintKey)) { hintKey = key; hintTakes = takeBackWorks(gm, p); }
    switch (ccue.ui.OrderedClick.judge(false, hintTakes)) {   // the hint says what the click would do (core v0.251.1)
      case TAKE_BACK: return I18n.t("ui.order.takeBackHint");
      case REFUSE: return keptWhy(gm, p);
      default: return null;
    }
  }
  /** The rules let this piece's order be taken back now: tried on a copy of the game. */
  boolean takeBackWorks(Game gm, Piece p) {
    if (!gm.canUnorder(p)) return false;
    try { Game t = gm.copyOrReplay(); t.apply(new Action(Action.Type.UNORDER, String.valueOf(p.id))); return true; } catch (RuntimeException ex) { return false; }
  }
  /** Why the rules keep a piece's order (never a silent click). */
  String keptWhy(Game gm, Piece p) {
    String n = I18n.piece(gm, p);
    if (p.isLeader()) return I18n.t("ui.order.keptLeader", n);
    Piece l = gm.leaderAt(p.hex);
    if (l != null && l.ordered) return I18n.t("ui.order.keptLeaderUnit", n, I18n.piece(gm, l));
    return I18n.t("ui.order.fixed", n);
  }
  int noBattleWarned = -1;   // the ordered unit whose "can't battle" reason was just shown (a second click picks it)
  void click(Hex h, MouseEvent e) {
    flushUnorder(e.getClickCount() < 2);   // a second click of a double-click: the order stays
    Game gm = g(); Decision d = gm.decision();
    if (d == null) return;
    if (manualAttacker == null && manualMovePiece == null) {   // #32: correction mode selects; Click-o-Matic orders, marks the attacker
      Piece mp = gm.unitAt(h) != null ? gm.unitAt(h) : gm.leaderAt(h);
      if (manualMine(mp)) {
        if (ViewOptions.correction) { selected = Objects.equals(selected, mp.id) ? null : mp.id; repaint(); panel.refresh(); return; }
        if (ViewOptions.on(Opt.MANUAL_CLICKOMATIC)) {
          if (!mp.ordered) manual("ORDER", String.valueOf(mp.id), "1");
          else if (!mp.isLeader()) { manualAttacker = mp.id; panel.flash(I18n.t("ui.manual.clickTarget", I18n.piece(gm, mp))); }
          else manual("ORDER", String.valueOf(mp.id), "0");
          return;
        }
      }
    }
    if (manualAttacker != null) {   // #32: the target of a combat by hand
      int at = manualAttacker; manualAttacker = null;
      Piece t = g().unitAt(h) != null ? g().unitAt(h) : g().leaderAt(h);
      if (t != null && t.id == at) { manual("ORDER", String.valueOf(at), "0"); return; }   // Click-o-Matic: a third click cancels its order
      if (t != null && t.side != g().piece(at).side) panel.manualCombat(g().piece(at), t); else panel.flash(I18n.t("ui.manual.noTarget"));
      return;
    }
    if (manualMovePiece != null) { String id = manualMovePiece; manualMovePiece = null; manual("PLACE", id, h.toString()); return; }
    if (overrideMovePiece != null) { String id = overrideMovePiece; overrideMovePiece = null; panel.overrideWithReason("PLACE", id, h.toString()); return; }
    if (!c.canActOn(d)) return;
    if (holdPrompt(d)) return;   // the dice it follows are still being shown
    long sinceFirst = e.getClickCount() >= 2 ? e.getWhen() - firstClickAt : 0;
    if (e.getClickCount() < 2) firstClickAt = e.getWhen();
    if (ccue.ui.DoubleClick.isDouble(e.getClickCount(), sinceFirst) && skipToNextPhase(gm, d, h, e)) return;   // double-click: on to the next phase (core DoubleClick)
    Piece u = gm.unitAt(h), l = gm.leaderAt(h);
    boolean leaderClick = l != null && onLeader(h, e);
    List<Piece> pairL = gm.leadersAt(h);   // X45: two leaders on the hex: a click takes the one not yet ordered, or the other one
    if (pairL.size() > 1 && d.kind == Kind.ORDER) for (Piece q : pairL) if (!q.ordered && !q.detached && d.pieces.contains(q.id)) { l = q; break; }
    if (pairL.size() > 1 && d.kind == Kind.MOVE && l != null && Objects.equals(selected, l.id)) for (Piece q : pairL) if (q != l && d.pieces.contains(q.id)) { l = q; break; }
    switch (d.kind) {
      case ORDER: {
        if (Epic.sim(gm)) { simOrderClick(gm, d, u, l, leaderClick, e); return; }
        // the hex orders its unit (an attached leader goes with it); a click on the leader's own block orders the leader
        // separately (to detach)
        Piece p = leaderClick ? l : u != null ? u : l;
        if (p == null) p = gm.wagonAt(h);   // Expansion 4: a Baggage Wagon on its own hex
        if (p == null) return;
        if (!p.ordered && !p.detached && !d.pieces.contains(p.id)) {
          if (p == u && l != null && d.pieces.contains(l.id)) p = l;   // only the leader can take an order
          else { panel.flash(I18n.t("ui.order.nothing", I18n.piece(gm, p))); return; }   // never a silent click (core v0.251.0)
        }
        if (!c.canActPiece(d, p)) { panel.flash(I18n.t("ui.panel.notYourSection")); return; }
        if (p.ordered || p.detached) {   // a click on an ordered piece (core OrderedClick, v0.251.0; Mark, 2 Jan 2027: take the order back, visibly)
          ccue.ui.OrderedClick.Verdict v = ccue.ui.OrderedClick.judge(d.pieces.isEmpty() && fullOrdersWorks(gm, d, p), takeBackWorks(gm, p));
          if (v == ccue.ui.OrderedClick.Verdict.MOVE_ON) { fullOrdersClick(gm, d, p); return; }   // every order given: on to movement, this unit picked up
          if (v == ccue.ui.OrderedClick.Verdict.REFUSE) { panel.flash(keptWhy(gm, p)); return; }
          final int id = p.id, step = gm.historySize(); final Hex at = p.hex;
          Runnable back = () -> { Game now = g(); Piece q; try { q = now.piece(id); } catch (RuntimeException ex) { return; }
            if (now.historySize() == step && Objects.equals(q.hex, at) && (q.ordered || q.detached)) { toggleOrder(q); if (!q.detached) panel.note(I18n.t("ui.order.takenBack", I18n.piece(now, q))); } };
          if (e.getClickCount() == 1 && !"NONE".equals(ViewOptions.doubleClick()) && c.canFinish(d)) { pendingRun = back; orderWait.start(id, () -> { Runnable r = pendingRun; pendingRun = null; if (r != null) r.run(); repaint(); }); repaint(); }   // a second click within the wait is the double-click
          else back.run();
          return;
        }
        toggleOrder(p); return;
      }
      case MOVE: {
        if (selected != null && gm.destinations(gm.piece(selected)).containsKey(h)) {
          int id = selected; selected = null;
          act(new Action(Action.Type.MOVE, String.valueOf(id), h.toString()));
          Decision nd = g().decision();   // the unit can move on (Move-Fire-Move, a leader joining…): keep it picked
          if (nd != null && nd.kind == Kind.MOVE && nd.pieces.contains(id) && !g().destinations(g().piece(id)).isEmpty()) selected = id;
          repaint(); return;
        }
        if (Epic.sim(gm) && spareClick(gm, d, u, l, leaderClick, e)) return;   // EPIC_SIM: a spare order
        if (enemyClick(gm, d, h, e)) return;   // an enemy an ordered unit can battle: on to combat (CLICK_THROUGH)
        if (selected != null && u == null && l == null) {   // a picked unit, an empty hex it may not reach: why not (core RulesNote)
          String rn = ccue.engine.RulesNote.note(RuleNotes.SOURCE, gm, gm.piece(selected), ccue.engine.RulesNote.Kind.MOVE, h);
          if (rn != null) { panel.flash(rn); repaint(); return; }
        }
        Integer pick = null;
        if (leaderClick && (d.pieces.contains(l.id) || gm.canUnorder(l))) pick = l.id;
        else if (u != null && (d.pieces.contains(u.id) || gm.canUnorder(u))) pick = u.id;
        else if (l != null && (d.pieces.contains(l.id) || gm.canUnorder(l))) pick = l.id;
        else if (gm.wagonAt(h) != null && (d.pieces.contains(gm.wagonAt(h).id) || gm.canUnorder(gm.wagonAt(h)))) pick = gm.wagonAt(h).id;   // Expansion 4
        if (pick != null && !c.canActPiece(d, gm.piece(pick))) { panel.flash(I18n.t("ui.panel.notYourSection")); pick = null; }
        selected = Objects.equals(pick, selected) ? null : pick; repaint(); panel.refresh(); return;
      }
      case COMBAT: {
        if (selected != null && gm.targets(gm.piece(selected)).contains(h)) { attack(selected, h); return; }
        if (selected != null && u != null && u.side != gm.piece(selected).side) {   // an enemy it may not attack: why not (core RulesNote)
          String rn = ccue.engine.RulesNote.note(RuleNotes.SOURCE, gm, gm.piece(selected), ccue.engine.RulesNote.Kind.ATTACK, h);
          if (rn != null) { panel.flash(rn); repaint(); return; }
        }
        Piece due = gm.secondRoundDue();   // DS2: another unit refuses until this one has fired its second round or cancelled it
        if (due != null && u != null && u != due && u.side == due.side && u.ordered && !gm.canUnorder(u)) { panel.flash(I18n.t("ui.panel.dsFirst", I18n.piece(gm, due))); return; }
        Piece wmc = gm.stackedMachine(h);   // X11: the war machine under the unit fires when the unit cannot, or on a second click
        if (wmc != null && d.pieces.contains(wmc.id) && (!d.pieces.contains(u.id) || Objects.equals(selected, u.id))) { selected = Objects.equals(selected, wmc.id) ? null : wmc.id; repaint(); panel.refresh(); return; }
        if (u != null && u.side == d.side && u.ordered && !d.pieces.contains(u.id) && c.canActPiece(d, u) && noBattleWarned != u.id) {   // core v0.206.0: an ordered unit that can't battle says why first
          String why = StoryReader.rule(gm.whyNoBattle(u));
          if (why != null) { noBattleWarned = u.id; selected = null; panel.flash(why + "." + (gm.canUnorder(u) ? " " + I18n.t("ui.board.noBattleUnorder") : "")); repaint(); panel.refresh(); return; }
        }
        if (u == null || u.id != noBattleWarned) noBattleWarned = -1;
        selected = (u != null && (d.pieces.contains(u.id) || gm.canUnorder(u)) && !Objects.equals(selected, u.id)) ? u.id : null;   // an ordered unit may be picked to take its order back
        if (selected != null && !c.canActPiece(d, u)) { panel.flash(I18n.t("ui.panel.notYourSection")); selected = null; }
        repaint(); panel.refresh(); return;
      }
      case EPIC_INITIATIVE: {   // Field General's Initiative: the unit (or leader) the result applies to
        Piece p = u != null && d.pieces.contains(u.id) ? u : l != null && d.pieces.contains(l.id) ? l : null;
        if (p != null) act(new Action(Action.Type.SELECT_PIECE, String.valueOf(p.id)));
        return;
      }
      case SOLO_FIRST_STRIKE: {   // Power of Three: the First Strike unit, then its adjacent target
        if (selected != null && soloFsTargets(gm, gm.piece(selected)).contains(h)) { attack(selected, h); return; }
        selected = (u != null && d.pieces.contains(u.id) && !Objects.equals(selected, u.id)) ? u.id : null;
        repaint(); panel.refresh(); return;
      }
      case RESPOND: {
        if (u == null || u.id != d.subject) return;
        JPopupMenu m = new JPopupMenu();
        for (String o : d.options) m.add(item(GamePanel.respondLabel(o), () -> act(new Action(Action.Type.RESPOND, o))));
        m.show(this, e.getX(), e.getY()); return;
      }
      case IGNORE_FLAGS: {   // flags on the board (Mark, 19 Nov 2026): a lit hex retreats there in one go; the unit holds (one flag) or offers the choices
        Object[] end = flagEnds().get(h);
        if (end != null && (u == null || u.id != d.subject)) {
          @SuppressWarnings("unchecked") List<Hex> way = (List<Hex>) end[1];
          retreatUnit = d.subject; retreatQueue = new ArrayList<>(way);
          act(new Action(Action.Type.IGNORE_FLAGS, String.valueOf(end[0]))); return;
        }
        Object[] stay = flagEnds().get(gm.piece(d.subject).hex);
        if (u != null && u.id == d.subject) { if (stay != null) act(new Action(Action.Type.IGNORE_FLAGS, String.valueOf(stay[0]))); else if (d.max == 1) act(new Action(Action.Type.IGNORE_FLAGS, "1")); else ignoreMenu(d, e); }
        return;
      }
      case RETREAT: {   // retreats in one go (Mark, 19 Nov 2026): a click on an end hex makes every step of the way
        List<Hex> way = retreatEnds().get(h);
        if (way != null) { retreatUnit = d.subject; retreatQueue = new ArrayList<>(way.subList(1, way.size())); act(new Action(Action.Type.RETREAT, way.get(0).toString())); return; }
        if (d.hexes.contains(h)) act(new Action(Action.Type.RETREAT, h.toString()));
        else { String rn = ccue.engine.RulesNote.note(RuleNotes.SOURCE, gm, gm.piece(d.subject), ccue.engine.RulesNote.Kind.RETREAT, h); if (rn != null) panel.flash(rn); }   // why not (core RulesNote)
        return;
      }
      case EVADE: if (d.hexes.contains(h)) act(new Action(Action.Type.RETREAT, h.toString())); return;
      case LEADER_RETREAT: if (d.hexes.contains(h)) act(new Action(Action.Type.LEADER_RETREAT, h.toString())); return;
      case PLACE_LEADER: if (d.hexes.contains(h)) act(new Action(Action.Type.SELECT_HEX, h.toString())); return;
      case ADVANCE: if (d.hexes.contains(h)) { act(new Action(Action.Type.ADVANCE, h.toString())); return; } stayByClick(d, u); return;
      case BONUS_ATTACK: if (d.hexes.contains(h)) { act(new Action(Action.Type.BONUS_ATTACK, h.toString())); return; } stayByClick(d, u); return;
      case LEADER_CHECK: {
        boolean onDie = hitsUpright(leaderDieAt, e.getX(), e.getY());
        if (onDie || (l != null && l.id == d.subject)) act(new Action(Action.Type.ROLL));
        return;
      }
      case BATTLE_BACK: {
        if (u == null || u.id != d.subject) return;
        JPopupMenu m = new JPopupMenu();
        for (String o : d.options) m.add(item(GamePanel.respondLabel(o), () -> act(new Action(Action.Type.RESPOND, o))));
        m.show(this, e.getX(), e.getY()); return;
      }
      case DEFECT:
      case RAMPAGE_ORDER:
      case CHAMPION_BLOCK:
      case ALLY:   // four players: the unit lent to the partner
      case SELECT_PIECE: {
        Piece p = u != null && d.pieces.contains(u.id) ? u : l != null && d.pieces.contains(l.id) ? l : null;
        if (p != null && c.canActPiece(d, p)) act(new Action(Action.Type.SELECT_PIECE, String.valueOf(p.id)));
        return;
      }
      default:
    }
  }

  /** The unit's menu when it must decide on flags: retreat in full, or ignore 1 or more (as the prompt's buttons). */
  void ignoreMenu(Decision d, MouseEvent e) {
    JPopupMenu m = new JPopupMenu();
    for (int i = GamePanel.flagsLeast(g(), d); i <= d.max; i++) { final int n = i; m.add(item(i == 0 ? I18n.t("ui.panel.retreatInFull") : I18n.t("ui.panel.ignoreFlags", i), () -> act(new Action(Action.Type.IGNORE_FLAGS, String.valueOf(n))))); }
    m.show(this, e.getX(), e.getY());
  }

  /**
   * Double-click on a piece (setting "Double-click"): end the current phase where that is legitimate (orders are done,
   * movement ends), when the side can act in the next phase at all (core v0.183.0; ending the orders always goes ahead);
   * then the piece gets its single click there. The skip is tried on a copy of the game first: if the side could not act, or (setting "only if it can be undone") the
   * skip would roll dice or draw cards, nothing happens; at Full auto ("always") such a skip asks first (core v0.101.0;
   * Mark, 19 Dec 2026: "wherever double click ends a phase but with a confirmation prompt").
   */
  /** When the first click of a possible double-click came (core DoubleClick.isDouble: 0.4 s). */
  long firstClickAt;
  boolean skipToNextPhase(Game gm, Decision d, Hex h, MouseEvent e) {
    String mode = ViewOptions.doubleClick();
    if ("NONE".equals(mode) || !c.canFinish(d)) return false;
    Piece u = gm.unitAt(h), l = gm.leaderAt(h);
    Piece p = u != null && !(l != null && onLeader(h, e)) ? u : l;
    if (p == null || p.side != d.side) return false;
    List<Action> skip = new ArrayList<>();
    switch (d.kind) {
      case ORDER: if (!p.ordered && d.pieces.contains(p.id)) skip.add(new Action(Action.Type.ORDER, String.valueOf(p.id))); skip.add(new Action(Action.Type.ORDERS_DONE)); break;
      case MOVE: skip.add(new Action(Action.Type.MOVES_DONE)); break;
      default: return false;
    }
    final Game[] tried = new Game[1];
    ccue.ui.DoubleClick.Verdict v = ccue.ui.DoubleClick.judge(mode, skip, d.kind == Kind.ORDER, () -> {
      Game cp = gm.copyOrReplay(); tried[0] = cp;
      return new ccue.ui.DoubleClick.Trial<Action>() {
        public void apply(Action a) { cp.apply(a); }
        public boolean lastRevealed() { return cp.lastStepRevealed(); }
      };
    }, t -> {   // core v0.183.0 (Mark, 30 Dec 2026: "End movement anyway"): the side can act next at all, not only this piece
      Decision nd = tried[0].decision();
      return nd != null && (nd.kind == Kind.MOVE || nd.kind == Kind.COMBAT) && !nd.pieces.isEmpty();
    });
    if (v == ccue.ui.DoubleClick.Verdict.PASS) return false;
    if (v == ccue.ui.DoubleClick.Verdict.NOTHING) return true;
    if (v == ccue.ui.DoubleClick.Verdict.ASK && !confirmIrrevocable()) return true;
    for (Action a : skip) act(a);
    Decision now = g().decision();
    if (now != null && c.canActOn(now)) { selected = null; click(h, new MouseEvent(this, MouseEvent.MOUSE_CLICKED, e.getWhen(), e.getModifiersEx(), e.getX(), e.getY(), 1, false, e.getButton())); }
    return true;
  }

  /** Full auto's double-click before a skip that reveals dice or cards: OK ends the phase, Cancel leaves the game as it is
   *  (core v0.101.0). A test may answer for the player. */
  static java.util.function.BooleanSupplier irrevocableAnswer;
  boolean confirmIrrevocable() {
    if (irrevocableAnswer != null) return irrevocableAnswer.getAsBoolean();
    if (GraphicsEnvironment.isHeadless()) return true;
    return JOptionPane.showConfirmDialog(this, I18n.t("ui.dblclick.confirm"), I18n.t("ui.dblclick.confirmTitle"), JOptionPane.OK_CANCEL_OPTION, JOptionPane.QUESTION_MESSAGE) == JOptionPane.OK_OPTION;
  }

  /** EPIC_SIM: a card's name and its section(s), for the click menu and the Done buttons. */
  static String cardLabel(Epic.Issue t) {
    return I18n.t("ui.order.card", I18n.card(t.card), I18n.t("epic.secs." + (t.army ? "LCR" : Epic.SECS_CODE(t.secs))));
  }
  /** The cards the player's own seats were given come first (a general orders under his own card first). */
  List<Epic.Issue> ownFirst(Game gm, Decision d, List<Epic.Issue> l) {
    String mine = c.seats(d.side); List<Epic.Issue> a = new ArrayList<>(), b = new ArrayList<>();
    for (Epic.Issue t : l) (t.army || Seats.meets(mine, Epic.SECS_CODE(t.secs)) ? a : b).add(t);
    a.addAll(b); return a;
  }
  boolean own(Game gm, Decision d, Epic.Issue t) { return t.army || Seats.meets(c.seats(d.side), Epic.SECS_CODE(t.secs)); }
  /** Last menu built (for the test harness). */
  ClickChoices lastChoices;
  /**
   * EPIC_SIM (Mark, 22 Nov 2026): a click while the generals order. An unordered unit is ordered under the clicker's own
   * card (a menu when only other cards, or several, could take it). An ordered one offers "Take back the order" and
   * "Move the order to <card>" for each card with room. A unit with an attached leader offers the unit (the leader goes
   * with it), the leader alone (he detaches), or both, as the cards allow. With one choice it is made at once.
   */
  void simOrderClick(Game gm, Decision d, Piece u, Piece l, boolean leaderClick, MouseEvent e) {
    Piece p = leaderClick ? l : u != null ? u : l;
    if (p == null) return;
    if (!c.canActPiece(d, p)) { panel.flash(I18n.t("ui.panel.notYourSection")); return; }
    Epic ep = gm.epic;
    ClickChoices m = new ClickChoices(I18n.piece(gm, p));
    Piece other = p == u ? (l != null && u != null ? l : null) : (u != null ? u : null);   // the unit's attached leader, or the leader's unit
    if (p.ordered || p.detached) {
      final int id = p.id;
      if (gm.canUnorderAny(p)) m.add(I18n.t("ui.order.takeBack"), () -> act(new Action(Action.Type.UNORDER, String.valueOf(id))));
      for (Epic.Issue t : ownFirst(gm, d, ep.switchTargets(gm, p))) { final int ti = t.index; m.add(I18n.t("ui.order.moveTo", cardLabel(t)), () -> act(new Action(Action.Type.ORDER, String.valueOf(id), String.valueOf(ti)))); }
      if (other != null && !other.ordered && !other.detached && c.canActPiece(d, other)) {
        final int oid = other.id;
        for (Epic.Issue t : ownFirst(gm, d, ep.orderTargets(gm, other))) { final int ti = t.index; m.add(I18n.t(other.isLeader() ? "ui.order.alsoLeader" : "ui.order.alsoUnit", I18n.piece(gm, other), cardLabel(t)), () -> act(new Action(Action.Type.ORDER, String.valueOf(oid), String.valueOf(ti)))); }
      }
    } else if (u != null && l != null && !u.ordered && !l.detached && !l.ordered) {   // a unit and its attached leader
      List<Epic.Issue> tu = ownFirst(gm, d, ep.orderTargets(gm, u)), tl = ownFirst(gm, d, ep.orderTargets(gm, l));
      boolean many = tu.size() + tl.size() > 1;
      for (Epic.Issue t : tu) { final int ti = t.index; m.add(I18n.t("ui.order.unitWith", I18n.piece(gm, u), many ? " · " + cardLabel(t) : ""), () -> act(new Action(Action.Type.ORDER, String.valueOf(u.id), String.valueOf(ti)))); }
      for (Epic.Issue t : tl) { final int ti = t.index; m.add(I18n.t("ui.order.leaderAlone", I18n.piece(gm, l), many ? " · " + cardLabel(t) : ""), () -> act(new Action(Action.Type.ORDER, String.valueOf(l.id), String.valueOf(ti)))); }
      for (Epic.Issue t : tu) {
        List<Epic.Issue> t2 = ownFirst(gm, d, ep.leaderAfter(gm, u, t, l));
        if (t2.isEmpty()) continue;
        final int ti = t.index, t2i = t2.get(0).index;
        m.add(I18n.t("ui.order.both", I18n.piece(gm, u), I18n.piece(gm, l)), () -> { act(new Action(Action.Type.ORDER, String.valueOf(u.id), String.valueOf(ti))); act(new Action(Action.Type.ORDER, String.valueOf(l.id), String.valueOf(t2i))); });
        break;
      }
    } else {
      List<Epic.Issue> t = ownFirst(gm, d, ep.orderTargets(gm, p));
      final int id = p.id;
      if (!t.isEmpty() && own(gm, d, t.get(0)) && (t.size() == 1 || !own(gm, d, t.get(1)))) { act(new Action(Action.Type.ORDER, String.valueOf(id), String.valueOf(t.get(0).index))); return; }   // his own card: at once
      for (Epic.Issue x : t) { final int ti = x.index; m.add(I18n.t("ui.order.under", cardLabel(x)), () -> act(new Action(Action.Type.ORDER, String.valueOf(id), String.valueOf(ti)))); }
    }
    if (m.size() == 0 && d.pieces.contains(p.id)) { act(new Action(Action.Type.ORDER, String.valueOf(p.id))); return; }   // the engine makes room (EP3: a line unit takes its order from another card)
    lastChoices = m;
    if (!m.show(this, e.getX(), e.getY())) panel.flash(I18n.t(p.ordered || p.detached ? "ui.order.fixed" : "ui.order.nothing", I18n.piece(gm, p)));
  }

  /** EPIC_SIM spare orders (docs/spare-orders.md): a click in movement on a piece with no order that a card's unused
   *  order could take gives it that order and picks it up to move; a unit with an attached leader offers the unit, the
   *  leader alone, or both. False: not a spare order (the click goes on as usual). */
  boolean spareClick(Game gm, Decision d, Piece u, Piece l, boolean leaderClick, MouseEvent e) {
    Piece p = leaderClick ? l : u != null ? u : l;
    if (p == null || p.ordered || p.detached) return false;
    if (u != null && l != null && !leaderClick && u.ordered) return false;
    List<Epic.Issue> tp = ownFirst(gm, d, gm.spareTargets(p));
    Piece ld = u != null && l != null && p == u ? l : null;
    List<Epic.Issue> tl = ld == null || ld.ordered || ld.detached ? Collections.emptyList() : ownFirst(gm, d, gm.spareTargets(ld));
    if (tp.isEmpty() && tl.isEmpty()) return false;
    if (!c.canActPiece(d, p)) { panel.flash(I18n.t("ui.panel.notYourSection")); return true; }
    ClickChoices m = new ClickChoices(I18n.piece(gm, p));
    if (!tp.isEmpty()) { final int ti = tp.get(0).index, id = p.id; m.add(I18n.t(ld == null ? "ui.order.spare" : "ui.order.spareUnit", I18n.piece(gm, p), cardLabel(tp.get(0))), () -> { act(new Action(Action.Type.ORDER, String.valueOf(id), String.valueOf(ti))); pickUp(id); }); }
    if (!tl.isEmpty()) { final int ti = tl.get(0).index, id = ld.id; m.add(I18n.t("ui.order.spareLeader", I18n.piece(gm, ld), cardLabel(tl.get(0))), () -> { act(new Action(Action.Type.ORDER, String.valueOf(id), String.valueOf(ti))); pickUp(id); }); }
    if (!tp.isEmpty() && !tl.isEmpty() && gm.spareTargets(p).size() + gm.spareTargets(ld).size() >= 2) {
      final int ti = tp.get(0).index, t2 = tl.get(0).index, uid = p.id, lid = ld.id;
      m.add(I18n.t("ui.order.spareBoth", I18n.piece(gm, p), I18n.piece(gm, ld)), () -> {
        act(new Action(Action.Type.ORDER, String.valueOf(uid), String.valueOf(ti)));
        act(new Action(Action.Type.ORDER, String.valueOf(lid), String.valueOf(t2)));
        pickUp(uid);
      });
    }
    lastChoices = m;
    m.show(this, e.getX(), e.getY());
    return true;
  }
  private void pickUp(int id) { Game gm = g(); Decision nd = gm.decision(); if (nd != null && nd.kind == Kind.MOVE && nd.pieces.contains(id)) { selected = id; repaint(); panel.refresh(); } }

  void toggleOrder(Piece p) {
    act(new Action(p.ordered || p.detached ? Action.Type.UNORDER : Action.Type.ORDER, String.valueOf(p.id)));
    if (p.detached) panel.note(I18n.t("ui.panel.detached", I18n.piece(g(), p)));   // make a detach order unmistakable
  }
  // ------------------------------------------------------------------ clicks move on to the next step (core PlayFlow)
  /** The ordered units that have not moved and could not battle from where they stand, outlined after an enemy was
   *  clicked in movement (a second click on that enemy battles anyway); when, and the enemy's hex. */
  List<Integer> stillToMove = new ArrayList<>(); long stillAt; Hex stillEnemy;
  static final long STILL_MS = 6000;
  final javax.swing.Timer stillTimer = new javax.swing.Timer(120, ev -> { if (System.currentTimeMillis() - stillAt > STILL_MS) { stillToMove.clear(); ((javax.swing.Timer) ev.getSource()).stop(); } repaint(); });
  boolean clickThrough() { return ViewOptions.on(Opt.CLICK_THROUGH) && !film; }
  /** Every order given: a click on an ordered unit ends the ordering and picks it up to move, when ending the orders
   *  reveals nothing (no dice, no card) and the unit can then move. */
  boolean fullOrdersClick(Game gm, Decision d, Piece p) {
    if (!clickThrough() || p == null || !p.ordered || p.side != d.side || !d.pieces.isEmpty() || !c.canFinish(d) || Epic.sim(gm)) return false;
    Game t;
    try { t = gm.copyOrReplay(); t.apply(new Action(Action.Type.ORDERS_DONE)); } catch (RuntimeException ex) { return false; }
    Decision td = t.decision();
    if (t.lastStepRevealed() || td == null || td.kind != Kind.MOVE || !td.pieces.contains(p.id)) return false;
    act(new Action(Action.Type.ORDERS_DONE));
    Game ng = g(); Decision nd = ng == null ? null : ng.decision();
    if (nd != null && nd.kind == Kind.MOVE && nd.pieces.contains(p.id)) selected = p.id;
    repaint(); if (panel != null) panel.refresh(); return true;
  }
  /** Movement, an enemy clicked: when an ordered unit could battle it once movement ends, movement ends and that attack
   *  is made as the same click would in the combat phase. The units that have not moved and could not battle from where
   *  they stand are outlined first; a second click on the enemy goes on anyway (core PlayFlow.enemyClick). */
  boolean enemyClick(Game gm, Decision d, Hex h, MouseEvent e) {
    if (!clickThrough() || e == null || !c.canAct(d.side) || !c.canFinish(d)) return false;
    Piece en = gm.unitAt(h); if (en == null) en = gm.leaderAt(h);
    if (en == null || en.side == d.side) return false;
    Game t;
    try { t = gm.copyOrReplay(); t.apply(new Action(Action.Type.MOVES_DONE)); } catch (RuntimeException ex) { return false; }
    Decision td = t.decision();
    if (td == null || td.kind != Kind.COMBAT || !c.canAct(td.side)) return false;
    List<Integer> att = new ArrayList<>();
    for (int id : td.pieces) { Piece a = t.piece(id); if (a != null && !a.isLeader() && t.targets(a).contains(h)) att.add(id); }
    if (att.isEmpty()) { if (panel != null) panel.flash(I18n.t("ui.board.noneCanBattle", I18n.piece(gm, en))); return true; }
    List<Integer> still = new ArrayList<>();
    for (int id : d.pieces) {
      Piece q = gm.piece(id), tq = t.piece(id);
      if (q == null || q.isLeader() || q.moved > 0 || tq == null || !t.targets(tq).isEmpty()) continue;
      still.add(id);
    }
    boolean again = h.equals(stillEnemy) && System.currentTimeMillis() - stillAt < STILL_MS;
    if (ccue.engine.PlayFlow.enemyClick(still.size(), again) == ccue.engine.PlayFlow.OUTLINE) {
      stillToMove = still; stillAt = System.currentTimeMillis(); stillEnemy = h; stillTimer.restart();
      List<String> names = new ArrayList<>(); for (int id : still) names.add(I18n.piece(gm, gm.piece(id)));
      if (panel != null) panel.flash(I18n.t("ui.board.stillToMove", String.join(", ", names), I18n.t(still.size() == 1 ? "ui.board.stillHas" : "ui.board.stillHave"), I18n.piece(gm, en)));
      repaint(); return true;
    }
    stillToMove = new ArrayList<>(); stillEnemy = null; stillTimer.stop();
    selected = null;
    act(new Action(Action.Type.MOVES_DONE));
    Game ng = g(); Decision nd = ng == null ? null : ng.decision();
    if (nd == null || nd.kind != Kind.COMBAT) { repaint(); return true; }
    if (att.size() == 1 && nd.pieces.contains(att.get(0)) && ng.targets(ng.piece(att.get(0))).contains(h)) { attack(att.get(0), h); return true; }
    stillToMove = new ArrayList<>(att); stillAt = System.currentTimeMillis(); stillEnemy = null; stillTimer.restart();   // the units that could: outlined
    Piece en2 = ng.unitAt(h) != null ? ng.unitAt(h) : ng.leaderAt(h);
    if (panel != null) panel.flash(I18n.t("ui.board.pickWhich", I18n.piece(ng, en2 != null ? en2 : en)));
    repaint(); return true;
  }
  /** The units outlined by a click-through (still to move, or able to battle the enemy clicked). */
  void paintStillToMove(Graphics2D g) {
    if (stillToMove.isEmpty()) return;
    Game gm = g(); if (gm == null) return;
    Stroke s0 = g.getStroke(); Color c0 = g.getColor();
    g.setStroke(new BasicStroke(3.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1f, new float[] { 9f, 6f }, 0f));
    g.setColor(new Color(0xff9a1f));
    for (int id : stillToMove) { Piece q = gm.piece(id); if (q != null && !q.gone && q.hex != null) g.draw(hexPath(centre(q.hex), R * 0.92)); }
    g.setStroke(s0); g.setColor(c0);
  }
  void attack(int att, Hex h) {
    selected = null;
    Action a = new Action(Action.Type.ATTACK, String.valueOf(att), h.toString());
    if (clickToRoll(att, h, () -> act(a))) return;
    act(a);
  }
  /** The history size when a Click to Roll preview went up (the preview goes if the game moves on). */
  int previewAt = -1;
  /** Click to Roll (core RollPreview, v0.82.0): the dice and the symbols that hit, by the target, before the attack is
   *  sent; Cancel sends nothing and leaves the unit picked. False: not wanted here (the attack goes at once). */
  boolean clickToRoll(int att, Hex h, Runnable go) {
    Game gm = g();
    if (panel == null || film || gm == null || !ViewOptions.on(ViewOptions.Opt.CLICK_TO_ROLL) || gm.anyManual() || GraphicsEnvironment.isHeadless()) return false;
    Piece a = gm.piece(att), d = gm.unitAt(h); if (d == null) d = gm.leaderAt(h);
    if (a == null || d == null || a.hex == null) return false;
    int n = gm.diceByRules(a, d), dist = Board.distance(a.hex, h);
    boolean close = dist <= 1;
    ccue.ui.RollPreview.Spec s = new ccue.ui.RollPreview.Spec(close ? I18n.t("ui.roll.preview.close", I18n.piece(gm, a), I18n.piece(gm, d)) : I18n.t("ui.roll.preview.ranged", I18n.piece(gm, a), I18n.piece(gm, d), dist), n);
    for (Face f : gm.hitFaces(a, d)) s.hit(ccue.ui.SharpIcon.of(face(f), 22, 22), I18n.t("face." + f.name()));
    if (d.isLeader()) s.why(I18n.t("ui.roll.preview.leader"));
    else if (d.kind != null) s.flags(I18n.t("ui.roll.preview.flags", I18n.piece(gm, d), d.kind.retreat));
    previewAt = gm.historySize();
    final int stepAt = previewAt, id = att;
    Point2D c0 = centre(h), sp = toScreen(c0.getX(), c0.getY());   // a point on this component, by the target
    Point at = new Point((int) Math.round(sp.getX()), (int) Math.round(sp.getY()));
    ccue.ui.RollPreview.show(this, at, s, I18n::t, go, () -> { Game now = g(); if (now != null && now.historySize() == stepAt) { selected = id; repaint(); if (panel != null) panel.refresh(); } });
    return true;
  }
  /** Stay without the button (Mark, 19 Nov 2026): after Take Ground or a Breakthrough (and for the bonus Close Combat),
   *  a click on the unit itself stays, and a click on the next unit to act stays and picks that unit. */
  void stayByClick(Decision d, Piece u) {
    if (u == null || !d.canDecline) return;
    boolean self = u.id == d.subject;
    Game before = g();
    if (!self) {   // only a unit of the same side that still has its combat to make
      Piece s = before.piece(d.subject); if (s == null || u.side != s.side || !u.ordered) return;
    }
    act(new Action(Action.Type.DECLINE));
    Game gm = g(); Decision next = gm == null ? null : gm.decision();
    if (!self && next != null && next.kind == Kind.COMBAT && next.pieces.contains(u.id) && c.canActPiece(next, u)) { selected = u.id; repaint(); panel.refresh(); }
  }
  void act(Action a) {
    if (panel != null) panel.ordersBegun(a);
    try { c.act(a); } catch (IllegalArgumentException ex) { retreatQueue = null; panel.flash(I18n.err(g(), ex)); }
    panel.refresh();
  }

  // ---------------------------------------------------------------- retreats in one go (Mark, 19 Nov 2026)
  private String retreatKey; private Map<Hex, List<Hex>> retreatMap = Collections.emptyMap();
  /** The steps still to make of a retreat the player chose in one click, and its unit. */
  List<Hex> retreatQueue; int retreatUnit;
  /** For the player's own retreat decision: each hex the retreat can end on, and the choices that take it there. */
  Map<Hex, List<Hex>> retreatEnds() {
    Game gm = g(); Decision d = gm == null ? null : gm.decision();
    if (d == null || d.kind != Kind.RETREAT || !c.canActOn(d) || panel == null || film) return Collections.emptyMap();
    String key = gameKey + "#" + gm.historySize() + "#" + d.subject;
    if (!key.equals(retreatKey)) { retreatKey = key; retreatMap = RetreatPaths.of(gm); }
    return retreatMap;
  }
  private String flagKey; private Map<Hex, Object[]> flagMap = Collections.emptyMap();
  /**
   * For the player's own flags decision: each hex a retreat could end on, with the number of flags ignored to get there
   * and the steps of the way (tried on a copy of the game). Where two answers end on the same hex, the one ignoring more
   * flags (it can lose no more blocks). Elephant retreats and anything unexpected: no hexes, the buttons stay.
   */
  Map<Hex, Object[]> flagEnds() {
    Game gm = g(); Decision d = gm == null ? null : gm.decision();
    if (d == null || d.kind != Kind.IGNORE_FLAGS || !c.canActOn(d) || panel == null || film) return Collections.emptyMap();
    final int least = GamePanel.flagsLeast(gm, d);   // the least the unit must ignore (core v0.153.0): no end hex below it
    String key = gameKey + "#" + gm.historySize() + "#" + d.subject + "#" + least;
    if (key.equals(flagKey)) return flagMap;
    flagKey = key; flagMap = Collections.emptyMap();
    // tried on copies off the event thread (a long game's copy takes a moment); the hexes light up when they are known
    final List<String> h = gm.encodedHistory(); final Scenario sc = gm.scenario; final int max = d.max, unit = d.subject; final Hex at = gm.piece(unit).hex;
    final Game snap = gm.copy();   // copied here; each try copies the copy (0.1.137)
    Thread t = new Thread(() -> {
      Map<Hex, Object[]> m = new LinkedHashMap<>();
      try {
        for (int k = least; k <= max; k++) {
          Game cp = snap == null ? null : snap.copy(); if (cp == null) cp = gm.againFrom(h, new Random(0));   // hidden hands: with this computer's view
          cp.apply(new Action(Action.Type.IGNORE_FLAGS, String.valueOf(k)));
          Decision x = cp.decision();
          if (x != null && x.kind == Kind.RETREAT && x.subject == unit) {   // a retreat with choices: each end, and the choices that take it there
            for (Map.Entry<Hex, List<Hex>> e : cp.retreatEnds().entrySet()) {
              List<Hex> w = e.getValue();
              if (!w.isEmpty() && !x.hexes.contains(w.get(0))) continue;   // not as the engine asks
              if (!e.getKey().equals(at)) m.put(e.getKey(), new Object[] { k, w });   // its own hex (a retreat blocked at once) is the unit's click
            }
          } else {   // no choice to make: the retreat has been made (the unit's hex now), if it moved and survived
            Piece pu = cp.piece(unit);
            if (!pu.gone && pu.hex != null && !pu.hex.equals(at)) m.put(pu.hex, new Object[] { k, new ArrayList<Hex>() });
            else if (k == max && !pu.gone && at.equals(pu.hex)) m.put(at, new Object[] { k, new ArrayList<Hex>(), "STAY" });   // every flag ignored: Stay (core "Point-and-click retreats")
          }
        }
      } catch (RuntimeException ex) { m.clear(); }
      SwingUtilities.invokeLater(() -> { if (key.equals(flagKey)) { flagMap = m; flagReady = key; repaint(); } });
    }, "flag-ends");
    t.setDaemon(true); t.start();
    return flagMap;
  }
  /** The labels on lit retreat hexes this paint ("Stay", "2 hexes"). */
  final Map<Hex, String> retreatLabels = new LinkedHashMap<>();
  /** The lit hexes reached by ignoring flags (their label leads with the "May Ignore" mark). */
  final Set<Hex> retreatFlags = new HashSet<>();
  private static BufferedImage ignoreFlagImage;
  /** The "May Ignore" mark as a picture: the official art when the game has it, else core's drawn stand-in. */
  static java.awt.Image ignoreFlagImage() {
    if (ccue.ui.PromptKit.ignoreFlagArt() != null) return ccue.ui.PromptKit.ignoreFlagArt();
    if (ignoreFlagImage == null) {
      Icon ic = ccue.ui.PromptKit.ignoreFlag(); int sc = 3;
      BufferedImage im = new BufferedImage(Math.max(1, ic.getIconWidth() * sc), Math.max(1, ic.getIconHeight() * sc), BufferedImage.TYPE_INT_ARGB);
      Graphics2D g = im.createGraphics(); g.scale(sc, sc); ic.paintIcon(null, g, 0, 0); g.dispose();
      ignoreFlagImage = im;
    }
    return ignoreFlagImage;
  }
  /** The key of the flags decision whose hexes are known (tests wait for it). */
  volatile String flagReady;
  String flagKeyForTest() { return flagKey; }
  /** After each step of a retreat chosen in one go: the next step, once the last one has been seen to move. */
  void continueRetreat() {
    if (retreatQueue == null) return;
    Game gm = g(); Decision d = gm == null ? null : gm.decision();
    if (retreatQueue.isEmpty() || d == null || d.kind != Kind.RETREAT || d.subject != retreatUnit || !c.canActOn(d) || !d.hexes.contains(retreatQueue.get(0))) { retreatQueue = null; return; }
    final int at = gm.historySize();
    javax.swing.Timer t = new javax.swing.Timer(60, null);
    t.addActionListener(e -> {
      if (!moving.isEmpty()) return;   // let the step before be seen
      t.stop();
      Game now = g(); Decision x = now == null ? null : now.decision();
      if (retreatQueue == null || retreatQueue.isEmpty() || now != gm || now.historySize() != at || x == null || x.kind != Kind.RETREAT || !x.hexes.contains(retreatQueue.get(0))) return;
      Hex next = retreatQueue.remove(0);
      act(new Action(Action.Type.RETREAT, next.toString()));
    });
    t.start();
  }
  /** Rules OFF: the pieces off the battlefield, dragged onto a hex to bring them back (core OffBoardPalette, v0.131.0;
   *  the hex menu's "Bring back here" stays). Only an army in Manual that this player may correct. */
  static final String OFF_FLAVOR = "ccaue-offboard:";
  final ccue.ui.OffBoardPalette offBoard = new ccue.ui.OffBoardPalette(new ccue.ui.OffBoardPalette.Host() {
    @Override public String title() { return I18n.t("ui.rulesOff.offBoard"); }
    @Override public String how() { return I18n.t("ui.rulesOff.offBoardHow"); }
    @Override public String none() { return I18n.t("ui.rulesOff.offBoardNone"); }
    @Override public String flavor() { return OFF_FLAVOR; }
    @Override public List<ccue.ui.OffBoardPalette.Group> groups() {
      List<ccue.ui.OffBoardPalette.Group> out = new ArrayList<>(); Game gm = g(); if (gm == null) return out;
      for (Side s : Side.values()) {
        if (!c.canCorrect(s)) continue;
        List<ccue.ui.OffBoardPalette.Entry> es = new ArrayList<>();
        for (Piece p : gm.pieces()) if (p.side == s && p.gone) es.add(new ccue.ui.OffBoardPalette.Entry(p.id, art(p), p.isLeader() ? "L" : p.kind.name(), I18n.piece(gm, p), false));
        if (!es.isEmpty()) out.add(new ccue.ui.OffBoardPalette.Group(I18n.side(gm, s), sideColor(s), es));
      }
      return out;
    }
  });
  /** A piece dropped from the palette: brought back to that hex, if it may stand there. */
  boolean offBoardDrop(String text, Point pt) {
    if (text == null || !text.startsWith(OFF_FLAVOR)) return false;
    Game gm = g(); Hex h = hexAt(pt); if (gm == null || h == null || !gm.board.onBoard(h)) return false;
    try {
      Piece p = gm.piece(Integer.parseInt(text.substring(OFF_FLAVOR.length()).trim()));
      if (!p.gone || !c.canCorrect(p.side)) return false;
      if (p.isLeader() ? gm.leaderAt(h) != null : gm.unitAt(h) != null) { panel.flash(I18n.t("ui.rulesOff.offBoardTaken")); return false; }
      manual("BACK", String.valueOf(p.id), h.toString()); return true;
    } catch (RuntimeException e) { return false; }
  }
  /** A change made in Manual: at once, logged, with "Manual" as its reason. */
  void manual(String op, String... args) {
    List<String> a = new ArrayList<>(); a.add(op); a.addAll(Arrays.asList(args)); a.add("Manual");
    act(new Action(Action.Type.OVERRIDE, a.toArray(new String[0])));
  }
  static JMenuItem item(String s, Runnable r) { JMenuItem i = new JMenuItem(s); i.addActionListener(ev -> r.run()); return i; }

  /** Right-click: the unit's aid and umpire overrides. */
  void contextMenu(MouseEvent e, Hex h) {
    if (h == null || g() == null) return;
    Game gm = g();
    JPopupMenu m = new JPopupMenu();
    JMenuItem title = new JMenuItem(I18n.cap(I18n.describe(gm, h))); title.setEnabled(false); m.add(title);
    Piece au = gm.unitAt(h);
    if (au != null) m.add(item(I18n.t(aids.contains(au.id) ? "ui.board.hideAid" : "ui.board.showAid"), () -> { if (!aids.remove(au.id)) aids.add(au.id); repaint(); }));
    // the unit's actions in its right-click menu (core UnitMenu, v0.183.0; Mark, 30 Dec 2026: "right-click, choose option,
    // release"): one of the player's own units that can act now is selected as by a left-click, and the strip's buttons
    // for it are added here
    Decision dd = gm.decision();
    Piece own = au != null ? au : gm.leaderAt(h);
    if (panel != null && own != null && dd != null && c.canActOn(dd) && own.side == dd.side && dd.pieces.contains(own.id)
        && (dd.kind == Kind.MOVE || dd.kind == Kind.COMBAT)) {
      if (!Objects.equals(selected, own.id)) { selected = own.id; panel.refresh(); repaint(); }
      ccue.ui.UnitMenu.mirror(m, panel.promptButtons);
    }
    // Manual (#32): this side's pieces are changed at once, each a logged override, no reason asked and no agreement
    if (panel != null && gm.historySize() > 0) for (Piece p : new Piece[] { gm.unitAt(h), gm.leaderAt(h) }) {
      if (p == null || !c.canCorrect(p.side)) continue;
      String id = String.valueOf(p.id), who = I18n.piece(gm, p);
      m.addSeparator();
      if (!p.isLeader()) {
        m.add(item(I18n.t("ui.manual.takeHit", who), () -> { if (p.blocks <= 1) manual("REMOVE", id); else manual("BLOCKS", id, String.valueOf(p.blocks - 1)); }));
        JMenuItem rec = item(I18n.t("ui.manual.recoverHit", who), () -> manual("BLOCKS", id, String.valueOf(p.blocks + 1)));
        rec.setEnabled(p.blocks < Math.max(p.kind.blocks, p.startBlocks)); m.add(rec);
      }
      m.add(item(I18n.t(p.ordered ? "ui.manual.unorder" : "ui.manual.order", who), () -> manual("ORDER", id, p.ordered ? "0" : "1")));
      m.add(item(I18n.t("ui.manual.moveTo", who), () -> { manualMovePiece = id; panel.flash(I18n.t("ui.board.clickToPlace", who)); }));
      m.add(item(I18n.t("ui.manual.eliminate", who), () -> manual("REMOVE", id)));
      if (!p.isLeader()) m.add(item(I18n.t("ui.manual.attack", who), () -> { manualAttacker = p.id; panel.flash(I18n.t("ui.manual.clickTarget", who)); }));
    }
    if (panel != null && gm.historySize() > 0 && gm.unitAt(h) == null) {   // #32: a lost piece of an army in Manual brought back here
      JMenu back = new JMenu(I18n.t("ui.manual.bringBack"));
      for (Piece p : gm.pieces()) if (p.gone && c.canCorrect(p.side) && (!p.isLeader() || gm.leaderAt(h) == null)) back.add(item(I18n.piece(gm, p), () -> manual("BACK", String.valueOf(p.id), h.toString())));
      if (back.getItemCount() > 0) { m.addSeparator(); m.add(back); }
    }
    // #32: the old Override submenu is gone; its changes are made in Manual (old saves keep their override actions)
    m.show(this, e.getX(), e.getY());
  }
}
