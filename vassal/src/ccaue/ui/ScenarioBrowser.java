// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;
import ccue.engine.Side;
import ccue.engine.Fair;
import ccue.tournament.Schedule;
import ccue.ui.Magnifier;

import ccaue.engine.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.*;
import java.util.List;
import java.util.function.BiConsumer;
import javax.swing.*;
import javax.swing.border.*;
import javax.swing.tree.*;

/**
 * The scenario browser, to the UE standard (cc-ue-core docs/standards.md, "The scenario browser"; as CCN UE's, Mark
 * 23 Nov 2026: "CCA scenario browser needs to pick up on features from CCN UE"). A header; down the left the search,
 * the filters (format, grouping, length, special rule type, community scenarios) and the scenarios as a list grouped by
 * box or designer, armies or year; in the middle the battle's heading, its map (GMT's setup-sheet view or the VASSAL
 * view, Terrain only, the side swap, the Game pieces list and inventory, the battlefield in its own window: buttons under
 * the map's zoom buttons), hover cards on the map, the tours, and the armies' cards and the details with the history;
 * down the right "your game" (how to play, players, options) with Start at its foot. Scenarios whose special rules are
 * not all enforced yet are listed on request and marked, and cannot be started.
 */
public final class ScenarioBrowser extends JPanel {
  /** Side choices. The values are protocol strings (compared and saved by the host): display them with {@link #sideText}. */
  public static final String TOP = "Top", BOTTOM = "Bottom", SOLO = "Solo", OBSERVER = "Observer";
  /** Random side (core standard "Random side", PlayFlow.randomSide, v0.143.0; Mark, 12 Nov 2026: "taking a random side
   *  should be an option"): drawn when Start is pressed, from the armies still free. */
  public static final String RANDOM = "Random side";
  /** A side choice in the UI language, with the army of the scenario if one is given. */
  public static String sideText(String sd, Scenario s) {
    if (sd != null && (sd.startsWith(TOP + " ") || sd.startsWith(BOTTOM + " "))) {   // a Field General's seat (Epic team play)
      String base = sd.substring(0, sd.indexOf(' '));
      return sideText(base, s) + " — " + seatName(s, TOP.equals(base) ? Side.TOP : Side.BOTTOM, seatOf(sd), seatOf(sd) == 'F' ? 4 : 0);
    }
    // just the army's name (Mark, 16 Nov 2026); "Top:" / "Bottom:" only when both armies have the same name
    boolean same = s != null && army(s, Side.TOP).equals(army(s, Side.BOTTOM));
    if (RANDOM.equals(sd)) return I18n.t("ui.browser.side.random");
    if (TOP.equals(sd)) return s == null ? I18n.t("ui.browser.side.top") : same ? I18n.t("ui.browser.side.topArmy", army(s, Side.TOP)) : army(s, Side.TOP);
    if (BOTTOM.equals(sd)) return s == null ? I18n.t("ui.browser.side.bottom") : same ? I18n.t("ui.browser.side.bottomArmy", army(s, Side.BOTTOM)) : army(s, Side.BOTTOM);
    if (SOLO.equals(sd)) return I18n.t("ui.browser.side.solo");
    if (OBSERVER.equals(sd)) return I18n.t("ui.browser.side.observer");
    return sd;
  }
  /** Team play: the seat suffixes of the roster sides ("Top Left"...) and the position letters (Seats). */
  public static final String[] SEAT_SUFFIX = { "", " Left", " Center", " Right", " Left+Right" };
  public static final String SEAT_POS = "OLCRF";
  /** The position letter of a side choice ("Top" -> O, "Top Left" -> L, "Bottom Left+Right" -> F). */
  /** A seat's name: a scenario's own four-player game names its seats after its commanders (position O or seat O: the side's
   *  first army, position F or seat L: its second); else the team-play seat. */
  public static String seatName(Scenario s, Side side, char pos, int players) {
    if (s != null && side != null && players == 4 && ccaue.engine.Allies.spec(s) != null) {
      java.util.List<String> a = ccaue.engine.Allies.armies(s, side); int i = pos == 'F' || pos == 'L' ? 1 : 0;
      if (i < a.size()) return I18n.t("ui.seat.army", a.get(i));
    }
    return I18n.t("ui.seat." + pos);
  }
  public static String seatName(Game g, Side side, char pos) { return g == null ? I18n.t("ui.seat." + pos) : seatName(g.scenario, side, pos, Seats.players(g)); }
  public static char seatOf(String choice) {
    if (choice == null) return 'O';
    for (int i = SEAT_SUFFIX.length - 1; i > 0; i--) if (choice.endsWith(SEAT_SUFFIX[i])) return SEAT_POS.charAt(i);
    return 'O';
  }
  /** The side choice for a side and a position. */
  public static String seatChoice(String base, char pos) { int i = SEAT_POS.indexOf(pos); return base + SEAT_SUFFIX[Math.max(0, i)]; }
  /** The base side of a choice ("Top Left" -> "Top"). */
  public static String baseOf(String choice) { return choice == null ? null : choice.startsWith(TOP) ? TOP : choice.startsWith(BOTTOM) ? BOTTOM : choice; }
  public static String army(Scenario s, Side sd) { String raw = s.sideName.get(sd); return raw == null ? "" : I18n.text().rawOr("army." + raw, raw); }
  static String name(Scenario s) { return I18n.text().scenarioPart(s, "name"); }
  static String date(Scenario s) { return I18n.text().scenarioPart(s, "date"); }
  final List<Scenario> all = new ArrayList<>();
  final JTree tree = new JTree() {
    @Override public void updateUI() { super.updateUI(); ccue.ui.Twisty.on(this, BROWN); }   // the triangles survive a look-and-feel change
  };
  final JTextField search = new JTextField();
  /** Group the list by game box / designer (GMT's scenarios under their box, the community's under their designer), armies or year. */
  final JComboBox<String> groupBy = new JComboBox<>(new String[] { I18n.t("ui.browser.by.collection"), I18n.t("ui.browser.by.army"), I18n.t("ui.browser.by.year") });
  /** "🏆 Tournament" as Group by's 4th choice (core TournamentBar.groupChoice, v0.164.0), only while there are schedules. */
  void tournamentChoice() {
    boolean want = !Tournaments.schedules().isEmpty(), has = hasTournament();
    if (want && !has) { int sel = groupBy.getSelectedIndex(); groupBy.insertItemAt(ccue.ui.TournamentBar.groupChoice(I18n.t("ui.browser.by.tournament")), ccue.ui.ScenarioGroups.BY_TOURNAMENT); if (sel >= ccue.ui.ScenarioGroups.BY_TOURNAMENT) groupBy.setSelectedIndex(sel + 1); }
    else if (!want && has) { int sel = groupBy.getSelectedIndex(); if (sel == ccue.ui.ScenarioGroups.BY_TOURNAMENT) groupBy.setSelectedIndex(0); groupBy.removeItemAt(ccue.ui.ScenarioGroups.BY_TOURNAMENT); }
  }
  /** Whether Group by has the tournament choice (before Recently played, the last). */
  boolean hasTournament() { return groupBy.getItemCount() > ccue.ui.ScenarioGroups.BY_TOURNAMENT + 1; }
  /** Recently played (core RecentlyPlayed, v0.262.0): the last 20 different scenarios started, set by the module; null in
   *  a picture or a check that sets none (the choice then greyed). */
  public static volatile ccue.ui.RecentlyPlayed recent;
  /** Group by's last choice, Recently played. */
  int recentIndex() { return groupBy.getItemCount() - 1; }
  boolean byRecent() { return groupBy.getSelectedIndex() == recentIndex(); }
  static boolean anyRecent() { ccue.ui.RecentlyPlayed r = recent; return r != null && r.any(); }
  /** What the list shows under Recently played, top to bottom (for the check). */
  final List<String> recentShown = new ArrayList<>();
  /** Tournaments (core ccue.tournament and ccue.ui.TournamentBar, as Medieval): who this player is in the selected
   *  tournament, the step they need, and which of a match's games; shown above the battlefield. */
  final ccue.ui.TournamentBar tournBar = new ccue.ui.TournamentBar(Tournaments.P, new ccue.ui.TournamentBar.Host() {
    public void changed() { tournamentsChanged(); }
    public String text(String key, Object... args) { return I18n.has(key) ? I18n.t(key, args) : null; }
  });
  final JLabel lockNote = new JLabel();
  /** The tournament round selected in the list, or null. */
  Item tourItem;
  /** Shows the tournament part again (after a sign-in, or a name entered). */
  public void tournamentsChanged() { if (tourItem != null) select(tourItem.s); }
  /** The game this player plays in the selected tournament round, or null (not a tournament round, not playing, no pairing). */
  Schedule.Slot slot() { return tourItem == null ? null : tournBar.slot(); }
  /** What the selected round presets for this player's game (core Schedule.locks), or null outside a tournament game. */
  Schedule.Locks locks() { return tourItem == null ? null : tournBar.locks(); }
  /** TRUE / FALSE when the tournament presets this setting for the player's game, null when it is theirs to choose. */
  Boolean preset(String key) { Schedule.Locks l = locks(); return l == null ? null : l.value(key); }
  /** Schedule key for hidden hands (the game option is NO_HIDDEN_HANDS when they are off). */
  public static final String HIDDEN_HANDS = "HIDDEN_HANDS";
  /** The settings a schedule may preset (core Schedule.Locks keys), as this browser's tick boxes. */
  Map<String, JCheckBox> presettable() {
    Map<String, JCheckBox> m = new LinkedHashMap<>();
    m.put(Schedule.SECURE_DICE, secureDice); m.put(Game.TOUCH_MOVE, touchMove); m.put(Game.CONFIRM_ROLLS, confirmRolls);
    m.put(PLAY_MANUAL, playManual); if (hiddenHandsOffered) m.put(HIDDEN_HANDS, hiddenHands);
    return m;
  }
  final Set<JComponent> tourLocked = new HashSet<>();
  /** The tournament's settings: the player's side and opponent fixed, exactly what the round presets ticked and locked
   *  (padlock note); the rest stays the player's. Outside a tournament game, everything is free again. */
  void applyLock() {
    for (JComponent b : tourLocked) { b.setEnabled(true); b.setToolTipText(null); }
    tourLocked.clear();
    Schedule.Slot sl = slot();
    if (sl == null) { if (lockNote.isVisible()) { lockNote.setVisible(false); revalidate(); } opponentEnable(); return; }
    if (mode != Mode.TWO) setMode(Mode.TWO);
    String want = sl.side == null ? null : Schedule.TOP.equals(sl.side) ? TOP : BOTTOM;
    for (Map.Entry<String, JRadioButton> e : sideButtons.entrySet()) {
      boolean ok = want == null ? TOP.equals(e.getKey()) || BOTTOM.equals(e.getKey()) : want.equals(e.getKey());
      if (!ok && e.getValue().isEnabled()) { e.getValue().setEnabled(false); e.getValue().setToolTipText(tournBar.t("ui.tourn.lockedSide")); tourLocked.add(e.getValue()); }
    }
    JRadioButton w = want == null ? null : sideButtons.get(want);
    if (w != null) w.setSelected(true);
    if (opponent.getItemCount() > 0) { opponent.setSelectedIndex(0); if (opponent.isEnabled()) { opponent.setEnabled(false); tourLocked.add(opponent); } }
    for (Map.Entry<String, JCheckBox> e : presettable().entrySet()) {
      Boolean v = preset(e.getKey()); if (v == null) continue;
      JCheckBox b = e.getValue(); b.setSelected(v);
      if (b.isEnabled()) { b.setEnabled(false); b.setToolTipText(tournBar.t("ui.tourn.lockedSetting")); tourLocked.add(b); }
    }
    lockNote.setText("\uD83D\uDD12 " + tournBar.t(locks().all() ? "ui.tourn.lockedAll" : "ui.tourn.locked", tourItem.t.id, tourItem.round));
    if (!lockNote.isVisible()) { lockNote.setVisible(true); revalidate(); }
    if (Boolean.TRUE.equals(preset(Schedule.SECURE_DICE)) && !Fair.serviceAvailable()) ccue.ui.FrontDoor.available(start, false, tournBar.t("ui.tourn.needsDice"));
  }
  /** Filters (as CCN UE): battlefield format (as segments) and game length by the banners needed to win. */
  final JComboBox<String> formatFilter = new JComboBox<>(new String[] { I18n.t("ui.browser.fmt.all"), I18n.t("ui.browser.fmt.standard"), I18n.t("ui.browser.fmt.epic") });
  /** How even a battle plays, by commandsandcolors.net's games (Ccnet; as CCN, Mark 13 Dec 2026). */
  final JComboBox<String> balanceFilter = new JComboBox<>(new String[] { I18n.t("ui.browser.bal.all"), I18n.t("ui.browser.bal.high"), I18n.t("ui.browser.bal.medium"), I18n.t("ui.browser.bal.low"), I18n.t("ui.browser.bal.unknown", Ccnet.MIN_GAMES) });
  final JComboBox<String> lengthFilter = new JComboBox<>(new String[] { I18n.t("ui.browser.len.all"), I18n.t("ui.browser.len.45"), I18n.t("ui.browser.len.90"), I18n.t("ui.browser.len.120"), I18n.t("ui.browser.len.180") });
  final List<Segment> formatSegments = new ArrayList<>();
  static int format(Scenario s) { return s.cols >= 20 ? 2 : 1; }
  /** Length band: 1 under 6 banners (about 45 min), 2 six to eight (90), 3 nine to twelve (2 hours), 4 thirteen or more (3 hours). */
  static int length(Scenario s) { return s.banners < 6 ? 1 : s.banners <= 8 ? 2 : s.banners <= 12 ? 3 : 4; }
  final JCheckBox notReadyToo = new JCheckBox(I18n.t("ui.browser.notReadyToo"), false);
  /** Community scenarios too (core standard; as CCN UE's): on to begin with. */
  final JCheckBox communityToo = new JCheckBox(I18n.t("ui.browser.communityToo"), true);
  /** The special rule type filter (Mark, 23 Nov 2026): "" any, "cat:..." any of a category, else a rule key (RuleTypes). */
  String ruleFilter = "";
  final Flat ruleButton = new Flat("");
  /** The scenario's page on commandsandcolors.net: a small button with the site's logo (as CCN UE), named on hover. */
  final JButton online = new LogoButton();
  final FitImage preview = new FitImage();
  /** The battle's details (the victory, the special rules, the history): HTML that wraps to its pane's width. */
  final JEditorPane details = new JEditorPane("text/html", "");
  final JPanel boxPanel = new JPanel(new BorderLayout(0, 4));
  final JLabel count = new JLabel();
  /** The battle's heading above the battlefield, and its two armies as cards under it. */
  final JLabel heading = new JLabel();
  final JPanel sideCards = new JPanel(new GridLayout(1, 2, 10, 0));
  /** The Game pieces list, in the map's place (CardLayout "map" / "pieces"). */
  final ScenarioPieces pieces = new ScenarioPieces();
  final JPanel previewCards = new JPanel(new CardLayout());
  final ccue.ui.MapButtons mapButtons = mapButtons(false);
  final ListZoom listZoom = new ListZoom();
  final TourCardLayer cardLayer = new TourCardLayer();

  // ---------------------------------------------------------------- the map's views, kept for the VASSAL session
  /** 1 GMT's setup sheet (the default, as CCN UE), 0 the VASSAL view. */
  static int view = 1;
  /** The Game pieces list in the map's place; Terrain only (the pieces taken off). */
  static boolean listOn, terrainOnly;
  /** The other army's view (VASSAL view only: the sheet stays as printed); back to the chosen army's view on each scenario. */
  boolean swapView;
  /** The filters and the scenario last chosen, for the rest of the VASSAL session (as CCN UE: whatever was changed here comes back). */
  static String sessionSearch = "", sessionRule = "", sessionCode;
  static int sessionFormat, sessionGroup, sessionLength, sessionBalance;
  static boolean sessionCommunity = true, sessionNotReady, sessionKept;

  // ---------------------------------------------------------------- the screen's palette and parts (as CCN UE's)
  static final Color INK = new Color(0x2b2418), CREAM = new Color(0xf6f0dc), PAPER = new Color(0xf8f3e4), LINE = new Color(0xc9b88f),
      BROWN = new Color(0x6b5a37), FIELD = new Color(0xfffdf6), PICK = new Color(0x2c4a8a);
  static String tip(String t) { return t == null ? null : "<html><body style='width:340px'>" + t + "</body></html>"; }
  static JPanel row(JComponent... cs) { JPanel p = new Tight(new WrapLayout(FlowLayout.LEFT, 6, 2)); p.setOpaque(false); for (JComponent c : cs) p.add(c); return p; }
  /** A flat, rounded button in the screen's colours (the same on every platform's look). */
  static class Flat extends JButton {
    final Color bg, fg;
    Flat(String t) { this(t, FIELD, INK); }
    Flat(String t, Color bg, Color fg) {
      super(t); this.bg = bg; this.fg = fg;
      setContentAreaFilled(false); setFocusPainted(false); setBorderPainted(false); setOpaque(false); setForeground(fg);
      setBorder(new EmptyBorder(6, 12, 6, 12)); setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
    }
    @Override protected void paintComponent(Graphics g0) {
      Graphics2D g = (Graphics2D) g0.create(); g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      Color b = !isEnabled() ? new Color(0xe6dcc4) : getModel().isPressed() ? bg.darker() : getModel().isRollover() ? blend(bg, INK, 0.08) : bg;
      g.setColor(b); g.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 10, 10);
      if (bg == FIELD) { g.setColor(new Color(0xb9a77c)); g.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 10, 10); }
      g.dispose();
      setForeground(isEnabled() ? fg : new Color(0x9a8c6c));
      super.paintComponent(g0);
    }
  }
  static Color blend(Color a, Color b, double k) { return new Color((int) (a.getRed() * (1 - k) + b.getRed() * k), (int) (a.getGreen() * (1 - k) + b.getGreen() * k), (int) (a.getBlue() * (1 - k) + b.getBlue() * k)); }
  /** One segment of a choice (a radio button drawn as a pill or part of a bar): filled when chosen. */
  static class Segment extends JRadioButton {
    final boolean leftEnd, rightEnd; Color on;
    Segment(String t, boolean leftEnd, boolean rightEnd, Color on) {
      super(t); this.leftEnd = leftEnd; this.rightEnd = rightEnd; this.on = on;
      setOpaque(false); setFocusPainted(false); setHorizontalAlignment(SwingConstants.CENTER); setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
      putClientProperty(TextFit.PAINTS_OWN, true);   // its text is painted below, wrapped
    }
    @Override public Dimension getPreferredSize() { FontMetrics m = getFontMetrics(getFont().deriveFont(Font.BOLD)); return new Dimension(m.stringWidth(getText()) + 22, 30); }   // room for the bold of the chosen one
    @Override protected void paintComponent(Graphics g0) {
      Graphics2D g = (Graphics2D) g0.create(); g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
      int w = getWidth(), h = getHeight(), r = 10;
      java.awt.geom.Area a = new java.awt.geom.Area(new java.awt.geom.RoundRectangle2D.Double(0, 0, w - 1, h - 1, r, r));
      if (!leftEnd) a.add(new java.awt.geom.Area(new Rectangle(0, 0, r, h - 1)));
      if (!rightEnd) a.add(new java.awt.geom.Area(new Rectangle(w - 1 - r, 0, r, h - 1)));
      boolean sel = isSelected();
      g.setColor(!isEnabled() ? new Color(0xebe3cd) : sel ? on : getModel().isRollover() ? blend(FIELD, INK, 0.06) : FIELD); g.fill(a);
      g.setColor(new Color(0xb9a77c)); g.draw(a);
      g.setFont(getFont().deriveFont(sel ? Font.BOLD : Font.PLAIN));
      String t = getText();   // squeezed: smaller type, then two lines; never cut (core "Wrap, never truncate")
      g.setFont(TextFit.shrink(g, g.getFont(), t, w - 8, 9));
      FontMetrics m = g.getFontMetrics(); int n = TextFit.count(m, t, w - 8);
      if (n > 1) { g.setFont(TextFit.fitLines(g, g.getFont(), t, w - 8, Math.max(1, (h - 2) / m.getHeight()), 7)); m = g.getFontMetrics(); n = TextFit.count(m, t, w - 8); }
      if (n * m.getHeight() > h) TextFit.cut("browser segment", t);
      g.setColor(!isEnabled() ? new Color(0x9a8c6c) : sel ? Color.WHITE : INK);
      TextFit.draw(g, t, 4, (h - n * m.getHeight()) / 2.0 + m.getAscent(), w - 8, 0);
      g.dispose();
    }
  }
  /** A panel painted as a rounded block of colour, with an optional outline. */
  static class Rounded extends JPanel {
    final Color fill, edge; final int r;
    Rounded(LayoutManager l, Color fill, Color edge, int r) { super(l); this.fill = fill; this.edge = edge; this.r = r; setOpaque(false); }
    @Override protected void paintComponent(Graphics g0) {
      Graphics2D g = (Graphics2D) g0.create(); g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      g.setColor(fill); g.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, r, r);
      if (edge != null) { g.setColor(edge); g.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, r, r); }
      g.dispose();
    }
  }
  /** A panel that takes any width but only the height it needs (in a vertical box). */
  static class Tight extends JPanel { Tight(LayoutManager l) { super(l); } @Override public Dimension getMaximumSize() { return new Dimension(Integer.MAX_VALUE, getPreferredSize().height); } }
  /** The width of the "your game" column on the right (as CCN UE). */
  static final int EAST_W = 390;
  /** A FlowLayout whose preferred height counts the lines it wraps onto (FlowLayout's own assumes one line). */
  static final class WrapLayout extends FlowLayout {
    WrapLayout(int align, int h, int v) { super(align, h, v); }
    @Override public Dimension preferredLayoutSize(Container t) { return size(t, true); }
    @Override public Dimension minimumLayoutSize(Container t) { Dimension d = size(t, false); d.width -= getHgap() + 1; return d; }
    /** Laid out at a new width, the rows may need another height than the one asked for at the old width: ask again
     *  (Mark's screenshot, 30 Dec 2026: the tour buttons' row kept its two-row height on a wide window, an empty band under it). */
    @Override public void layoutContainer(Container t) {
      super.layoutContainer(t);
      int want = size(t, true).height;
      if (!(t instanceof JComponent)) return;
      JComponent j = (JComponent) t;
      if (want != t.getHeight() && t.getWidth() > 0 && j.getClientProperty(ASKED) == null) {
        j.putClientProperty(ASKED, Boolean.TRUE);
        SwingUtilities.invokeLater(() -> { j.revalidate(); SwingUtilities.invokeLater(() -> j.putClientProperty(ASKED, null)); });
      }
    }
    private static final String ASKED = "ccaue.wrapAsked";
    Dimension size(Container t, boolean pref) {
      synchronized (t.getTreeLock()) {
        int tw = t.getSize().width; Container c = t;
        while (tw == 0 && c.getParent() != null) { c = c.getParent(); tw = c.getSize().width; }
        if (tw == 0) tw = Integer.MAX_VALUE;
        Insets in = t.getInsets(); int max = tw - (in.left + in.right + getHgap() * 2);
        Dimension d = new Dimension(0, 0); int rw = 0, rh = 0;
        for (Component m : t.getComponents()) {
          if (!m.isVisible()) continue;
          Dimension md = pref ? m.getPreferredSize() : m.getMinimumSize();
          if (rw + md.width > max && rw > 0) { d.width = Math.max(d.width, rw); d.height += rh + getVgap(); rw = 0; rh = 0; }
          if (rw != 0) rw += getHgap();
          rw += md.width; rh = Math.max(rh, md.height);
        }
        d.width = Math.max(d.width, rw); d.height += rh;
        d.width += in.left + in.right + getHgap() * 2; d.height += in.top + in.bottom + getVgap() * 2;
        return d;
      }
    }
  }
  /** A titled group of rows (the right column). */
  static JPanel group(String title, JComponent... rows) {
    JPanel p = new Tight(null); p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS)); p.setOpaque(true); p.setBackground(PAPER);
    p.setBorder(new CompoundBorder(new LineBorder(LINE, 1, true), new EmptyBorder(8, 8, 8, 8)));
    JLabel h = new JLabel(title.toUpperCase(Locale.ROOT)); h.setFont(h.getFont().deriveFont(Font.BOLD, 11f)); h.setForeground(BROWN); h.setBorder(new EmptyBorder(0, 6, 6, 0));
    h.setAlignmentX(0f); p.add(h);
    for (JComponent r : rows) { r.setAlignmentX(0f); p.add(r); p.add(Box.createVerticalStrut(2)); }
    return p;
  }
  // ---------------------------------------------------------------- the map
  /** The battlefield preview: the whole map fitted to the pane; the mouse wheel zooms about the pointer, dragging pans,
   *  + / − / ⤢ (or a double click) zoom and fit; pointing at a hex shows its hover card as on the battlefield (a click
   *  shows it at once), and pointing at an objective lights all its hexes. A tour's card keeps its room beside the map
   *  for the whole tour, so the map stays put (core standard "Scenario browser: the map stays put"). */
  static final class FitImage extends JComponent {
    BufferedImage im; double zoom = 1, cx = 0.5, cy = 0.5;
    /** The tours (as CCN UE): where the hexes lie on the picture, the hexes the step lights, and its card. */
    BoardCanvas probe; Game game; List<Board.Hex> lit = Collections.emptyList(); TourBeats beats; String litSpec; boolean litOutlined; int litKind; BufferedImage card;
    /** The picture is GMT's setup sheet (its own counters: a tour outlines their hexes). */
    boolean sheet;
    /** Team play: the hexes outside the chosen seat's sections, shaded. */
    List<Board.Hex> shade = Collections.emptyList();
    final javax.swing.Timer litFlash = new javax.swing.Timer(80, e -> repaint());   // a lone outline's pulse
    Point drag;
    Board.Hex hoverHex; Point lastMouse;
    final javax.swing.Timer hoverTimer = new javax.swing.Timer(450, e -> showCard());
    static final int CARD_GAP = 12, BUTTONS = 40;
    /** The room kept beside the battlefield for the whole of a tour that shows cards, so the map stays where it is. */
    int reserveW;
    /** The tour's card is drawn by the layer over the map and its buttons ({@link TourCardLayer}). */
    boolean cardOnTop;
    /** Where the player dragged the tour's card, from its own place; kept for the rest of the tour. */
    Point cardMove;
    FitImage() {
      setToolTipText(I18n.t("ui.browser.previewTip"));
      hoverTimer.setRepeats(false);
      addMouseWheelListener(e -> {
        if (im == null) return;
        double[] m = toMap(e.getX(), e.getY());
        double nz = Math.max(1, Math.min(6, zoom * Math.pow(1.15, -e.getPreciseWheelRotation())));
        double s1 = scale() * nz / zoom;
        cx = m[0] - (e.getX() - viewW() / 2.0) / (s1 * im.getWidth());
        cy = m[1] - (e.getY() - getHeight() / 2.0) / (s1 * im.getHeight());
        zoom = nz; clamp(); repaint();
      });
      java.awt.event.MouseAdapter ma = new java.awt.event.MouseAdapter() {
        @Override public void mousePressed(java.awt.event.MouseEvent e) { drag = e.getPoint(); hoverTimer.stop(); Magnifier.hide(); }
        @Override public void mouseMoved(java.awt.event.MouseEvent e) { lastMouse = e.getPoint(); probeAt(e.getPoint()); }
        @Override public void mouseExited(java.awt.event.MouseEvent e) { if (Magnifier.dodge()) return; if (hoverHex != null) repaint(); hoverHex = null; hoverTimer.stop(); Magnifier.hide(); }
        @Override public void mouseDragged(java.awt.event.MouseEvent e) {
          if (im == null || drag == null) return;
          double s = scale();
          cx -= (e.getX() - drag.x) / (s * im.getWidth()); cy -= (e.getY() - drag.y) / (s * im.getHeight());
          drag = e.getPoint(); clamp(); repaint();
        }
        @Override public void mouseClicked(java.awt.event.MouseEvent e) {
          if (onButtons(e.getPoint())) return;
          if (e.getClickCount() == 2) { fit(); return; }   // a double click anywhere on the map
          lastMouse = e.getPoint(); hoverHex = null; probeAt(e.getPoint()); hoverTimer.stop(); showCard();   // a click shows the card at once
        }
      };
      addMouseListener(ma); addMouseMotionListener(ma);
      // the map's buttons act on press and release, even if the pointer moved a little (core v0.30.3 Clicks)
      ccue.ui.Clicks.on(this, (java.awt.event.MouseEvent e) -> {
        if (fitButton().contains(e.getPoint())) fit();
        else if (zoomButton(true).contains(e.getPoint())) step(1.4);
        else if (zoomButton(false).contains(e.getPoint())) step(1 / 1.4);
      });
    }
    boolean onButtons(Point p) { return zoomButton(true).contains(p) || zoomButton(false).contains(p) || fitButton().contains(p) || p.x >= getWidth() - BUTTONS; }
    /** The hex under the pointer, as on the battlefield. */
    void probeAt(Point p) {
      Board.Hex h = null;
      if (im != null && probe != null && game != null && !onButtons(p) && p.x < viewW()) {
        double[] q = toMap(p.x, p.y);
        if (q[0] >= 0 && q[0] <= 1 && q[1] >= 0 && q[1] <= 1) h = probe.hexAt(new Point((int) Math.round(q[0] * im.getWidth()), (int) Math.round(q[1] * im.getHeight())));
      }
      if (!Objects.equals(h, hoverHex)) { hoverHex = h; Magnifier.hide(); hoverTimer.setInitialDelay(ViewOptions.hoverDelay()); hoverTimer.restart(); repaint(); }
    }
    /** The hover card of the hex under the pointer, as on the battlefield (unit, Leader, terrain). */
    void showCard() {
      if (hoverHex == null || game == null || lastMouse == null || !isShowing()) return;   // the browser's map keeps its full card on hover (core v0.223.0)
      JComponent c = hoverCard(game, hoverHex, null);
      if (c == null) return;
      Point sp = new Point(lastMouse); SwingUtilities.convertPointToScreen(sp, this);
      Point bp = new Point(zoomButton(true).x - 6, 0); SwingUtilities.convertPointToScreen(bp, this);   // clear of the map's buttons
      Magnifier.show(this, "preview" + hoverHex, c, new Point(sp.x + 22, sp.y + 22), bp.x);
    }
    @Override public String getToolTipText(java.awt.event.MouseEvent e) { return hoverHex == null ? I18n.t("ui.browser.previewTip") : null; }
    /** The card's place as shown: its own place moved as the player dragged it, kept inside the pane. */
    Rectangle cardAt() {
      Rectangle r = cardBounds(); if (r == null || cardMove == null) return r;
      r = new Rectangle(r); r.translate(cardMove.x, cardMove.y);
      r.x = Math.max(0, Math.min(r.x, getWidth() - r.width)); r.y = Math.max(0, Math.min(r.y, getHeight() - r.height));
      return r;
    }
    /** The width the battlefield is fitted to: the pane less the card's room, when the map can still be read beside it. */
    int viewW() {
      int full = getWidth() - keepRight;
      int cw = reserveW > 0 ? reserveW : card == null ? 0 : card.getWidth() / 2;
      if (cw == 0 || im == null) return full;
      int natural = (int) Math.min(getWidth(), (getHeight() - 2.0) * im.getWidth() / im.getHeight()) + 2;
      int v = Math.max((int) (natural * 0.85), getWidth() - (cw + CARD_GAP + BUTTONS));
      return getWidth() - v >= 160 + CARD_GAP + BUTTONS ? v : full;
    }
    /** The strip kept clear at the right for the map buttons over the pane (core BrowserMapFit: the map is fitted to the
     *  column less the buttons, so the buttons stand beside it, not over it). */
    int keepRight;
    boolean cardBeside() { return viewW() < getWidth() - keepRight; }
    /** Where the card is drawn: centred in the gap between the battlefield and the pane's edge, scaled down only to fit. */
    Rectangle cardBounds() {
      if (card == null) return null;
      boolean beside = cardBeside();
      int left = 6, right = getWidth() - 6;
      if (beside) {
        double fs = im == null ? 1 : Math.min((viewW() - 2.0) / im.getWidth(), (getHeight() - 2.0) / im.getHeight());
        int mapRight = im == null ? viewW() : (int) Math.round(viewW() / 2.0 + im.getWidth() * fs / 2.0);
        left = mapRight + CARD_GAP / 2; right = getWidth() - BUTTONS;
      }
      int room = Math.max(40, right - left);
      double k = Math.min(1, Math.min((getHeight() - 8.0) / (card.getHeight() / 2.0), room / (card.getWidth() / 2.0)));   // the picture is drawn at twice the size
      int w = (int) (card.getWidth() / 2.0 * k), h = (int) (card.getHeight() / 2.0 * k);
      return new Rectangle(left + (room - w) / 2, Math.max(4, (getHeight() - h) / 2), w, h);
    }
    void setImage(BufferedImage i) { im = i; Magnifier.hide(); hoverHex = null; fit(); if (mirror != null) mirror.follow(this, true); }
    void replaceImage(BufferedImage i) { im = i; Magnifier.hide(); hoverHex = null; repaint(); if (mirror != null) mirror.follow(this, false); }
    /** The same map in the battlefield's own window (Mark, 6 Dec 2026: "When a map is detached still allow all the
     *  relevant buttons"): every change of view, side, pieces or tilt made here or there is shown in both. */
    FitImage mirror;
    /** Told when this preview follows another (the detached window's buttons repaint). */
    Runnable onFollow;
    /** This preview shows what p shows: its picture, its hover cards' battlefield, its kind and shading; fitted for a new
     *  scenario, else kept at the zoom and place the player left it. */
    void follow(FitImage p, boolean fresh) {
      boolean size = im == null || p.im == null || im.getWidth() != p.im.getWidth() || im.getHeight() != p.im.getHeight();
      im = p.im; probe = p.probe; game = p.game; sheet = p.sheet; shade = p.shade;
      Magnifier.hide(); hoverHex = null;
      if (fresh || size) fit(); else repaint();
      if (onFollow != null) onFollow.run();
    }
    void fit() { zoom = 1; cx = 0.5; cy = 0.5; repaint(); }
    void step(double f) { zoom = Math.max(1, Math.min(6, zoom * f)); clamp(); repaint(); }
    double scale() { return Math.min((viewW() - 2.0) / im.getWidth(), (getHeight() - 2.0) / im.getHeight()) * zoom; }
    double[] toMap(int x, int y) { double s = scale(); return new double[] { cx + (x - viewW() / 2.0) / (s * im.getWidth()), cy + (y - getHeight() / 2.0) / (s * im.getHeight()) }; }
    void clamp() {
      if (im == null) return;
      double s = scale(), hw = viewW() / 2.0 / (s * im.getWidth()), hh = getHeight() / 2.0 / (s * im.getHeight());
      cx = hw >= 0.5 ? 0.5 : Math.max(hw, Math.min(1 - hw, cx));
      cy = hh >= 0.5 ? 0.5 : Math.max(hh, Math.min(1 - hh, cy));
    }
    Rectangle zoomButton(boolean in) { return new Rectangle(getWidth() - 34, in ? 6 : 36, 28, 26); }
    Rectangle fitButton() { return new Rectangle(getWidth() - 34, 66, 28, 26); }
    @Override public Dimension getMinimumSize() { return new Dimension(200, 120); }
    @Override public Dimension getPreferredSize() { return new Dimension(640, 440); }
    @Override protected void paintComponent(Graphics g0) {
      if (im == null) return;
      Graphics2D g = (Graphics2D) g0.create();
      g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
      g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      clamp();
      double s = scale();
      int w = (int) (im.getWidth() * s), h = (int) (im.getHeight() * s);
      int x = (int) Math.round(viewW() / 2.0 - cx * w), y = (int) Math.round(getHeight() / 2.0 - cy * h);
      g.setClip(0, 0, cardBeside() ? viewW() : getWidth(), getHeight());
      g.drawImage(im, x, y, w, h, null);
      java.awt.geom.AffineTransform tf = new java.awt.geom.AffineTransform(); tf.translate(x, y); tf.scale((double) w / im.getWidth(), (double) h / im.getHeight());
      if (probe != null && !shade.isEmpty()) {   // team play: the hexes outside the chosen seat's sections
        g.setColor(new Color(0, 0, 0, 105));
        for (Board.Hex hx : shade) g.fill(tf.createTransformedShape(probe.hexOutline(hx)));
      }
      if (probe != null && game != null && hoverHex != null && SetupSheet.objective(game, hoverHex)) {   // an objective pointed at: all its hexes lit
        g.setStroke(new BasicStroke(3f));
        for (Board.Hex hx : objectiveGroup(game, hoverHex)) {
          Shape o = tf.createTransformedShape(probe.hexOutline(hx));
          g.setColor(new Color(255, 215, 60, 95)); g.fill(o); g.setColor(new Color(255, 200, 30)); g.draw(o);
        }
      }
      boolean flash = false;
      if (probe != null && game != null && !lit.isEmpty() && litOutlined) {   // units, Leaders or terrain: outlined (core standards)
        int kind = sheet ? 0 : litKind;   // the setup sheet has its own counters: their hexes
        if (kind != 0) probe.layoutPieces();
        Graphics2D g2 = (Graphics2D) g.create(); g2.transform(tf);   // the picture's pixels: the probe places the outlines, tilted or not
        flash = probe.outlineTour(g2, lit, kind, BoardCanvas.tourPulse()) && ViewOptions.on(ViewOptions.Opt.ANIMATION) && isShowing();
        g2.dispose();
      } else if (probe != null && game != null && !lit.isEmpty()) {   // sections and objectives: their hexes lit
        Graphics2D g2 = (Graphics2D) g.create(); g2.transform(tf);
        boolean allLit = "SECTIONS".equals(litSpec);
        for (Board.Hex hx : lit) {
          Shape o = probe.hexOutline(hx);
          Color k = Tour.colour(game, litSpec, hx, probe.flipped ? Side.TOP : Side.BOTTOM); if (k == null) k = ccue.ui.TourHighlight.BLUE;   // objectives: medium blue, no gold (core v0.39.5)
          g2.setColor(new Color(k.getRed(), k.getGreen(), k.getBlue(), allLit ? 70 : 60)); g2.fill(o);
          if (!allLit) { g2.setColor(k); g2.setStroke(new BasicStroke(5f)); g2.draw(o); }
        }
        g2.dispose();
      }
      if (probe != null && game != null && beats != null && !lit.isEmpty() && !beats.flash().isEmpty()) {   // a river's exceptions: gold over it
        Graphics2D g2 = (Graphics2D) g.create(); g2.transform(tf);
        double pl = beats.pulse(); for (Board.Hex hx : beats.flash()) TourBeats.paintFlash(g2, probe.hexOutline(hx), pl);
        g2.dispose();
      }
      if (flash) litFlash.start(); else litFlash.stop();
      g.setColor(new Color(0x8c7a52)); g.drawRect(x, y, w - 1, h - 1);
      g.setClip(0, 0, getWidth(), getHeight());
      Rectangle cb = cardOnTop ? null : cardAt();
      if (cb != null) { g.drawImage(card, cb.x, cb.y, cb.width, cb.height, null); g.setColor(new Color(0x8c7a52)); g.drawRect(cb.x - 1, cb.y - 1, cb.width + 1, cb.height + 1); }
      String[] t = { "+", "−", "⤢" }; Rectangle[] r = { zoomButton(true), zoomButton(false), fitButton() };
      g.setFont(new Font("SansSerif", Font.BOLD, 15));
      for (int k = 0; k < 3; k++) {
        g.setColor(new Color(0xfbf8f0)); g.fillRoundRect(r[k].x, r[k].y, r[k].width, r[k].height, 7, 7);
        g.setColor(new Color(0x8c7a52)); g.drawRoundRect(r[k].x, r[k].y, r[k].width, r[k].height, 7, 7);
        g.setColor(new Color(0x2b2b2b)); FontMetrics fm = g.getFontMetrics();
        g.drawString(t[k], r[k].x + (r[k].width - fm.stringWidth(t[k])) / 2, r[k].y + 19);
      }
      g.dispose();
    }
  }
  /** The hexes of the objective (hold or exit) that a hex belongs to. */
  static Set<Board.Hex> objectiveGroup(Game gm, Board.Hex h) {
    Set<Board.Hex> out = new LinkedHashSet<>();
    for (Scenario.Hold o : gm.scenario.holds) if (o.hexes.contains(h)) out.addAll(o.hexes);
    for (Scenario.Exit o : gm.scenario.exits) if (o.hexes.contains(h)) out.addAll(o.hexes);
    return out;
  }
  /** A hex's hover card in the browser, as on the battlefield: its place name, the unit and its Leader (or the Leader
   *  alone) with the unit's mini player aid, then the terrain's ("T": the terrain alone); null on open, empty ground. */
  static JComponent hoverCard(Game gm, Board.Hex h, String kind) {
    if (gm == null || h == null) return null;
    Piece u = "T".equals(kind) ? null : gm.unitAt(h), l = "T".equals(kind) ? null : gm.leaderAt(h);
    String lbl = gm.board.placeName(h);
    boolean obj = SetupSheet.objective(gm, h);
    if (u == null && l == null && gm.board.terrain(h) == Board.Terrain.CLEAR && (lbl == null || lbl.isEmpty()) && !gm.board.hasRamparts(h) && !obj) return null;
    StringBuilder sb = new StringBuilder("<html>");
    if (lbl != null && !lbl.isEmpty()) sb.append("<b>").append(I18n.cap(I18n.place(gm, h))).append("</b><br>");
    if (u != null) sb.append(MiniAid.unit(gm, u));
    else if (l != null) sb.append(I18n.t("ui.board.hover.leaderAlone", I18n.piece(gm, l)));
    if (gm.board.terrain(h) != Board.Terrain.CLEAR || gm.board.hasRamparts(h)) {   // open ground only when something there changes it (Mark, 29 Dec 2026)
      if (u != null || l != null) sb.append("<hr>");
      sb.append(MiniAid.terrain(gm, h));
    }
    if (obj) sb.append("<br><i>").append(I18n.t("ui.browser.objectiveHex")).append("</i>");
    return Magnifier.piece(u == null ? null : BoardCanvas.art(u), l == null ? null : BoardCanvas.art(l), sb.append("</html>").toString());
  }

  final ButtonGroup sideGroup = new ButtonGroup();
  final Map<String, JRadioButton> sideButtons = new LinkedHashMap<>();
  final JButton start = new Flat(I18n.t("ui.browser.start"), INK, CREAM);
  /** Start pressed again (after the GMT boxes question allowed the battle). */
  public void pressStart() { if (start.isEnabled()) start.doClick(); }
  /** Secure dice from the UE dice service (email and offline play; needs internet). */
  final JCheckBox secureDice = new JCheckBox(I18n.t("ui.browser.secureDice"), false);
  /** Touch move (core standard, PlayFlow.undoAllowed): nothing can be taken back; for a game against a person. */
  final JCheckBox touchMove = new JCheckBox(I18n.t("ui.browser.touchMove"), false);
  /** Confirmed rolls (Game.CONFIRM_ROLLS; core docs/confirmed-rolls.md): for a game between people; on by default for a
   *  new game online (until the player sets it himself). */
  final JCheckBox confirmRolls = new JCheckBox(I18n.t("ui.browser.confirmRolls"), false);
  boolean confirmRollsSet;
  /** Offered since core v0.2.0: the module uses core's Fair Play client (ccue.vassal.DiceService), which matches the
   *  live service (hidden from 0.1.4 until then; Mark, 4 and 6 Nov 2026). */
  static final boolean SERVICE_DICE_OFFERED = true;
  /** Hidden hands (Mark, 22 Nov 2026; cc-ue-core docs/fair-play.md rule 13; as CCN UE and Neptune UE): with the service's
   *  dice, the service deals the Command cards, so neither computer holds the other's hand. On by default when offered;
   *  untick for a casual game. Offered once the module can use it (the host sets this: HiddenPlay.OFFERED). */
  public static boolean hiddenHandsOffered;
  final JCheckBox hiddenHands = new JCheckBox(I18n.t("ui.browser.hiddenHands"), true);
  /** Solo card system: open hands (hot-seat), the CDG Solo System, or Power of Three; with First Strike? fog of war. */
  final JComboBox<String> soloSystem = new JComboBox<>(new String[] { I18n.t("ui.browser.solo.open"), I18n.t("ui.browser.solo.cdg"), I18n.t("ui.browser.solo.po3") });
  final JCheckBox fsFog = new JCheckBox(I18n.t("ui.browser.solo.fog"), false);
  final JLabel soloLabel = new JLabel("   " + I18n.t("ui.browser.solo.label"));
  /** Epic team play: players (2, 4, 6, 8) and the seat taken at the chosen army's table. */
  final JComboBox<String> players = new JComboBox<>(new String[] { "2", "4", "6", "8" });
  final JComboBox<String> seat = new JComboBox<>();
  final JCheckBox historical = new JCheckBox(I18n.t("ui.browser.historical"), false);
  /** Historical command (Epic Ancients II, section 3) is hidden until Mark decides whether the module implements it
   *  (19 Nov 2026); the code and the engine's HISTORICAL_COMMAND option stay. Set true to offer it again. */
  static final boolean OFFER_HISTORICAL = false;
  /** The scenario's optional rules (its "optional:" keys), offered when it has any. */
  final JCheckBox optionalRules = new JCheckBox(I18n.t("ui.browser.optionalRules"), false);
  /** #32: Play in Manual (not with secure dice: a competitive game). */
  final JCheckBox playManual = new JCheckBox(I18n.t("ui.browser.playManual"), false);
  /** Opponent: a person, or a computer player at one of its levels (shown only when a computer player is here: core
   *  v0.7.0 computer seat). For a two-player game in which you play one side. */
  final JComboBox<String> opponent = new JComboBox<>();
  final List<String> opponentLevels = new ArrayList<>();
  String moduleVersion = "";
  /** Where (ccnapoleonics-ue #352, Mark 14 Nov 2026): Here (solo, hot-seat or against the computer), Online (hosted in
   *  one step: connected, a room made, and waiting for players) or By email (set up and the first turn saved to send). */
  /** Not an engine option: the module takes it out of the start and switches this player's armies to Manual (#32). */
  public static final String PLAY_MANUAL = "PLAY_MANUAL";
  public static final String HERE = "HERE", ONLINE = "ONLINE", EMAIL = "EMAIL", OFFER = "OFFER";
  /** Find an opponent (core OfferScreen, standard "Offer and Join"): a battle some place can play (set by the module). */
  public static volatile java.util.function.Predicate<Scenario> offerable;
  final ButtonGroup whereGroup = new ButtonGroup();
  final Map<String, JRadioButton> whereButtons = new LinkedHashMap<>();
  public String where() { for (Map.Entry<String, JRadioButton> e : whereButtons.entrySet()) if (e.getValue().isSelected() && e.getValue().isEnabled()) return e.getKey(); return HERE; }
  private boolean sideChosen() {
    JRadioButton top = sideButtons.get(TOP), bottom = sideButtons.get(BOTTOM), rnd = sideButtons.get(RANDOM);
    return (top != null && top.isSelected()) || (bottom != null && bottom.isSelected()) || (rnd != null && rnd.isSelected());
  }
  /** The army drawn for Random side when Start was pressed (null: chosen by hand). */
  String drawnSide;
  private boolean wasSide;
  /** Where follows the players (standards, "The same option, the same words"; "Starting a game online"): solo and
   *  computer games are played Here only; against a person, Here is named Pass and play, and Online is the default as
   *  soon as a side is chosen. */
  private void whereEnable() {
    boolean side = sideChosen(), person = side && (opponent.getSelectedIndex() <= 0 || opponentLevels.isEmpty());
    for (String w : new String[] { ONLINE, EMAIL }) { JRadioButton b = whereButtons.get(w); if (b != null) b.setEnabled(person); }
    { JRadioButton b = whereButtons.get(OFFER); java.util.function.Predicate<Scenario> o = offerable;
      if (b != null) b.setEnabled(person && o != null && selected != null && playerCount() == 2 && o.test(selected)); }
    JRadioButton here = whereButtons.get(HERE);
    here.setText(I18n.t(person ? "ui.browser.where.PASS" : "ui.browser.where.HERE"));
    here.setToolTipText("<html><body style='width:380px'>" + I18n.t(person ? "ui.browser.where.PASS.tip" : "ui.browser.where.HERE.tip") + "</body></html>");
    if (side && !wasSide && person && whereButtons.get(ONLINE).isEnabled()) whereButtons.get(ONLINE).setSelected(true);   // a side chosen: online by default
    wasSide = side;
    if (!whereButtons.get(where()).isSelected()) here.setSelected(true);
    opponentEnable();
    start.setText(I18n.t(HERE.equals(where()) ? "ui.browser.start" : "ui.browser.start." + where()));
  }
  private void opponentEnable() {
    opponent.setEnabled(!opponentLevels.isEmpty() && sideChosen() && (playerCount() == 2 || fourArmies()) && HERE.equals(where()));
  }
  private void optionalEnable() {
    boolean any = selected != null && !selected.optionals.isEmpty();
    optionalRules.setEnabled(any);
    StringBuilder t = new StringBuilder();
    if (any) for (String r : selected.specialRules) if (r.toLowerCase(java.util.Locale.ROOT).startsWith("optional")) t.append("<li>").append(BattleNotes.esc(r)).append("</li>");
    optionalRules.setToolTipText("<html><body style='width:380px'>" + I18n.t(any ? "ui.browser.optionalRulesTip" : "ui.browser.optionalRulesNone") + (t.length() > 0 ? "<ul>" + t + "</ul>" : "") + "</body></html>");
  }
  /** A scenario's own four-player game chosen: Varrobot may take the other side (both its armies), the player both of his. */
  boolean fourArmies() { return selected != null && playerCount() == 4 && ccaue.engine.Allies.spec(selected) != null; }
  int playerCount() { return players.isEnabled() ? Integer.parseInt((String) players.getSelectedItem()) : 2; }
  private void seatsEnable() {
    boolean epic = selected != null && selected.cols >= 20;
    players.setEnabled(epic);
    String keep = seat.getSelectedItem() == null ? null : seat.getSelectedItem().toString();
    seat.removeAllItems();
    int n = playerCount();
    Side chosen = sideButtons.get(TOP) != null && sideButtons.get(TOP).isSelected() ? Side.TOP : sideButtons.get(BOTTOM) != null && sideButtons.get(BOTTOM).isSelected() ? Side.BOTTOM : null;
    for (char p : Seats.positions(n).toCharArray()) seat.addItem(seatName(selected, chosen, p, n));   // four players: the commanders' names
    if (keep != null) seat.setSelectedItem(keep);
    JRadioButton top = sideButtons.get(TOP), bottom = sideButtons.get(BOTTOM);
    historical.setEnabled(epic && n > 2 && !fourArmies());
    seat.setEnabled(epic && n > 2 && sideChosen());
    opponentEnable();
  }
  /** Options ticked when Start was pressed. */
  public Set<String> chosenOptions() {
    Set<String> o = new TreeSet<>();
    if (SERVICE_DICE_OFFERED && secureDice.isSelected() && (secureDice.isEnabled() || tourLocked.contains(secureDice))) o.add("SECURE_DICE");
    if (touchMove.isVisible() && touchMove.isSelected() && mode == Mode.TWO) o.add(Game.TOUCH_MOVE);
    if (confirmRolls.isVisible() && confirmRolls.isSelected() && mode == Mode.TWO) o.add(Game.CONFIRM_ROLLS);
    if (hiddenHandsOffered && !hiddenHands.isSelected()) o.add("NO_HIDDEN_HANDS");
    if (soloSystem.isEnabled()) {
      int i = soloSystem.getSelectedIndex();
      boolean po3 = i == 2 && !epicSelected();   // Power of Three is for the standard game: an Epic battle plays open hands with it
      if (i == 1) o.add("SOLO:CDG"); else if (po3) o.add("SOLO:PO3");
      if ((i == 1 || po3) && fsFog.isSelected()) o.add("FS_FOG");
    }
    if (playerCount() > 2) o.add("PLAYERS:" + playerCount());
    if (fourArmies()) o.add(ccaue.engine.Allies.OPTION);   // the scenario's own four-player game
    if (playManual.isSelected() && (playManual.isEnabled() || tourLocked.contains(playManual))) o.add(PLAY_MANUAL);
    Schedule.Slot sl = slot();
    if (sl != null) {   // a tournament game: which tournament, round, game and players (core ccue.tournament)
      JRadioButton top = sideButtons.get(TOP);
      o.add(tourItem.t.gameOption(sl, top != null && top.isSelected() ? Schedule.TOP : Schedule.BOTTOM));
      return o;
    }
    if (OFFER_HISTORICAL && playerCount() > 2 && !fourArmies() && historical.isSelected()) o.add("HISTORICAL_COMMAND");
    if (optionalRules.isEnabled() && optionalRules.isSelected()) o.add(Game.OPTIONAL_RULES);
    int oi = opponent.getSelectedIndex();
    if (opponent.isEnabled() && oi > 0 && oi <= opponentLevels.size()) {
      JRadioButton top = sideButtons.get(TOP);
      Side mine = drawnSide != null ? (TOP.equals(drawnSide) ? Side.TOP : Side.BOTTOM) : top != null && top.isSelected() ? Side.TOP : Side.BOTTOM;
      String level = opponentLevels.get(oi - 1);
      o.add(ccue.seat.SeatPlayers.option(mine.other().name(), level, moduleVersion, ccue.seat.SeatPlayers.find(level)));
    }
    return o;
  }
  private void soloEnable() {
    JRadioButton solo = sideButtons.get(SOLO);
    boolean on = solo != null && solo.isSelected();   // Epic battles too: the CDG Solo System's Epic Ancients II playsheet
    int i = soloSystem.getSelectedIndex();
    soloSystem.setEnabled(on); fsFog.setEnabled(on && (i == 1 || (i == 2 && !epicSelected())));
    soloSystem.repaint();
  }
  /** An Epic battle is selected (its board is the Epic width). */
  boolean epicSelected() { return selected != null && selected.cols >= 20; }
  Scenario selected;
  final Map<String, BufferedImage> previews = new LinkedHashMap<String, BufferedImage>(8, 0.75f, true) {
    @Override protected boolean removeEldestEntry(Map.Entry<String, BufferedImage> e) { return size() > 8; }
  };
  /** The footer's Join a game… and Open a file… (as CCN UE; set by the module, else not shown). */
  public static Runnable onJoin, onOpen;
  /** The Fair Play note under Start (privacy notice, cc-ue-core docs/privacy.md): shown for a game against a person until
   *  one Fair Play game has been started on this computer. Set by the module. */
  public static java.util.function.BooleanSupplier fairPlayNote = () -> false;
  /** Tours off before games, and turning them off or on (the tour card's tick; set by the module). */
  public static java.util.function.BooleanSupplier toursOff = () -> false;
  public static java.util.function.Consumer<Boolean> setToursOff = b -> { };
  final JCheckBox toursOffTick = GamePanel.toursOffTick(() -> toursOff.getAsBoolean(), b -> setToursOff.accept(b));
  final JPanel fairNote = new JPanel(new BorderLayout());
  JPanel foot, playColumn;
  final JPanel tourBar = new JPanel(new BorderLayout());

  /** onStart receives the chosen scenario's code and the side choice. */
  public ScenarioBrowser(Collection<String> scenarioTexts, String currentSide, Set<String> takenSides, String version, BiConsumer<String, String> onStart) {
    super(new BorderLayout(10, 10));
    for (String t : scenarioTexts) { try { all.add(Scenario.parse(t)); } catch (RuntimeException e) { System.err.println("CCAUE: bad scenario: " + e); } }
    setBackground(new Color(0xf3ecd6));
    setBorder(new CompoundBorder(new LineBorder(new Color(0x8c7a52), 3), new EmptyBorder(12, 14, 12, 14)));

    // the layout (core standard, as CCN UE): a header; the scenario list down the left, full height; the battlefield, its
    // details and tours in the middle; "your game" down the right with Start at its foot
    JLabel title = new JLabel("<html><span style='font-size:18pt'><b>Commands &amp; Colors: Ancients</b></span> &nbsp; " + I18n.t(Edition.GUEST ? "ui.guest.title" : "ui.browser.version", version) + "</html>");
    JPanel header = new Rounded(new BorderLayout(10, 0), INK, null, 10); header.setBorder(new EmptyBorder(8, 14, 8, 10));
    title.setForeground(CREAM); header.add(title, BorderLayout.CENTER);

    // ---- the left: search, filters, the list
    JPanel left = new JPanel(new BorderLayout(4, 6)); left.setOpaque(false);
    search.setToolTipText(tip(I18n.t("ui.browser.searchTip")));
    search.setBackground(FIELD); search.setBorder(new CompoundBorder(new LineBorder(new Color(0xb9a77c), 1, true), new EmptyBorder(3, 8, 3, 8)));
    search.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
      public void insertUpdate(javax.swing.event.DocumentEvent e) { rebuild(); searchSignal(); }
      public void removeUpdate(javax.swing.event.DocumentEvent e) { rebuild(); searchSignal(); }
      public void changedUpdate(javax.swing.event.DocumentEvent e) { rebuild(); }
    });
    JLabel[] lbl = { new JLabel(I18n.t("ui.browser.search")), new JLabel(I18n.t("ui.browser.groupBy")), new JLabel(I18n.t("ui.browser.len")), new JLabel(I18n.t("ui.browser.rules")), new JLabel(I18n.t("ui.browser.bal")) };
    int lw = 0; for (JLabel l : lbl) lw = Math.max(lw, l.getPreferredSize().width);
    for (JLabel l : lbl) l.setPreferredSize(new Dimension(lw, l.getPreferredSize().height));   // the boxes line up
    JPanel sp = new JPanel(new BorderLayout(6, 0)); sp.setOpaque(false); sp.add(lbl[0], BorderLayout.WEST); sp.add(search);
    JPanel gp = new JPanel(new BorderLayout(6, 0)); gp.setOpaque(false); gp.add(lbl[1], BorderLayout.WEST); gp.add(groupBy);
    JPanel lp = new JPanel(new BorderLayout(6, 0)); lp.setOpaque(false); lp.add(lbl[2], BorderLayout.WEST); lp.add(lengthFilter);
    JPanel rp = new JPanel(new BorderLayout(6, 0)); rp.setOpaque(false); rp.add(lbl[3], BorderLayout.WEST); rp.add(ruleButton);
    JPanel bp = new JPanel(new BorderLayout(6, 0)); bp.setOpaque(false); bp.add(lbl[4], BorderLayout.WEST); bp.add(balanceFilter);
    balanceFilter.setToolTipText(tip(I18n.t("ui.browser.balTip", Ccnet.MIN_GAMES))); balanceFilter.addActionListener(e -> rebuild());
    bp.setVisible(Ccnet.present());   // only with the site's figures in the build
    formatFilter.setToolTipText(tip(I18n.t("ui.browser.fmtTip"))); lengthFilter.setToolTipText(tip(I18n.t("ui.browser.lenTip")));
    // Recently played, Group by's last choice (core RecentlyPlayed, v0.262.0): greyed, with its reason, while nothing has been played
    groupBy.addItem(I18n.t("ui.recent.group"));
    groupBy.setRenderer(new DefaultListCellRenderer() {
      @Override public Component getListCellRendererComponent(JList<?> l, Object v, int index, boolean sel, boolean focus) {
        Component c = super.getListCellRendererComponent(l, v, index, sel, focus);
        boolean off = !anyRecent() && (index == recentIndex() || index < 0 && byRecent());
        if (off) c.setForeground(Color.GRAY);
        if (c instanceof JComponent) ((JComponent) c).setToolTipText(off ? I18n.t("ui.recent.none") : null);
        return c;
      }
    });
    groupBy.addActionListener(e -> { if (byRecent() && !anyRecent()) groupBy.setSelectedIndex(0); });
    tournamentChoice();
    groupBy.addActionListener(e -> rebuild()); formatFilter.addActionListener(e -> rebuild());
    lengthFilter.addActionListener(e -> { rebuild(); ccue.ui.Coach.signal(lengthFilter.getSelectedIndex() == 0 ? "browser.lengthAny" : "browser.length"); });
    // the module tutorial's anchors (core Coach), as CCN UE's
    tree.setName("coach.browser.list"); search.setName("coach.browser.search"); lengthFilter.setName("coach.browser.length");
    notReadyToo.setOpaque(false); notReadyToo.setToolTipText(tip(I18n.t("ui.browser.notReadyTip"))); notReadyToo.addActionListener(e -> rebuild());
    communityToo.setOpaque(false); communityToo.setToolTipText(tip(I18n.t("ui.browser.communityTooTip"))); communityToo.addActionListener(e -> rebuild());
    // the format as segments (All / Standard / Epic), kept in step with the list's filter
    JPanel fseg = new JPanel(new GridLayout(1, 0, 0, 0)); fseg.setOpaque(false); ButtonGroup fg = new ButtonGroup();
    for (int i = 0; i < formatFilter.getItemCount(); i++) {
      final int k = i; Segment b = new Segment(String.valueOf(formatFilter.getItemAt(i)), i == 0, i == formatFilter.getItemCount() - 1, INK);
      b.setToolTipText(formatFilter.getToolTipText()); fg.add(b); fseg.add(b); formatSegments.add(b); if (i == 0) b.setSelected(true);
      b.addActionListener(e -> formatFilter.setSelectedIndex(k));
    }
    // the special rule types (Mark, 23 Nov 2026): a button opening a menu by category, each a submenu of its types
    ruleButton.setHorizontalAlignment(SwingConstants.LEFT); ruleButton.setBorder(new EmptyBorder(4, 10, 4, 10));
    ruleButton.setToolTipText(tip(I18n.t("ui.browser.rulesTip")));
    ruleButton.addActionListener(e -> {
      Map<String, SortedMap<String, Integer>> idx = RuleTypes.index(all);
      JPopupMenu m = NestedFilterMenu.build(idx, RuleTypes::categoryLabel, RuleTypes::label, I18n.t("ui.browser.rules.any"), c -> I18n.t("ui.browser.rules.anyOf", c), ruleFilter, this::setRuleFilter);
      m.show(ruleButton, 0, ruleButton.getHeight());
    });
    setRuleFilter(ruleFilter);
    // the tick boxes' words wrap inside the 330 px column (200 CSS px is about 270 screen px), never cut (core standard "Wrap, never truncate"; German
    // "Szenarien zeigen, die noch nicht regelvollständig sind" was cut off, 0.1.324 on Mark's iMac)
    for (JCheckBox cb : new JCheckBox[] { communityToo, notReadyToo }) {
      String t = cb.getText();
      if (t != null && !t.startsWith("<html>")) cb.setText("<html><body style='width:200px'>" + t.replace("&", "&amp;").replace("<", "&lt;") + "</body></html>");
    }
    JPanel tops = new JPanel(); tops.setLayout(new BoxLayout(tops, BoxLayout.Y_AXIS)); tops.setOpaque(false);
    for (JComponent c : new JComponent[] { sp, fseg, gp, lp, bp, rp, communityToo, notReadyToo }) { c.setAlignmentX(0f); c.setMaximumSize(new Dimension(Integer.MAX_VALUE, c.getPreferredSize().height)); tops.add(c); tops.add(Box.createVerticalStrut(5)); }
    left.add(tops, BorderLayout.NORTH);
    tree.setRootVisible(false); tree.setShowsRootHandles(true); tree.putClientProperty("JTree.lineStyle", "None");
    tree.setBackground(PAPER); tree.setCellRenderer(new ccue.ui.BrowserLook.RowRenderer(u -> {
      if (!(u instanceof Item)) return null;
      Scenario sc = ((Item) u).s; int yr = Scenarios.year(sc);
      return new ccue.ui.BrowserLook.Row() {
        public String code() { return shortCode(sc.code); }
        public String name() { return ((Item) u).shown(); }
        public String year() { return yr == 0 ? "" : Scenarios.yearText(yr); }
        public boolean community() { return designer(sc) != null; }
        public boolean ready() { return sc.ready(); }
      };
    }));   // core's rows (v0.62.0): a long name wraps onto more lines and the row grows ("Wrap, never truncate")
    tree.addTreeExpansionListener(new javax.swing.event.TreeExpansionListener() {
      String key(javax.swing.event.TreeExpansionEvent e) { return groupBy.getSelectedIndex() + "|" + ((DefaultMutableTreeNode) e.getPath().getLastPathComponent()).getUserObject(); }
      @Override public void treeExpanded(javax.swing.event.TreeExpansionEvent e) { if (!rebuilding && search.getText().trim().isEmpty()) openSections.add(key(e)); }
      @Override public void treeCollapsed(javax.swing.event.TreeExpansionEvent e) { if (!rebuilding && search.getText().trim().isEmpty()) openSections.remove(key(e)); }
    });
    tree.addTreeSelectionListener(e -> {
      Object o = e.getPath().getLastPathComponent();
      Object u = o instanceof DefaultMutableTreeNode ? ((DefaultMutableTreeNode) o).getUserObject() : null;
      if (u instanceof Item) { Item it = (Item) u; tourItem = it.t == null ? null : it; select(it.s); ccue.ui.Coach.signal("browser.select"); }
    });
    tree.addMouseListener(new java.awt.event.MouseAdapter() {
      @Override public void mouseClicked(java.awt.event.MouseEvent e) { if (e.getClickCount() == 2 && selected != null && !ccue.ui.FrontDoor.suppressed(start)) start.doClick(); }
    });
    JScrollPane ts = new JScrollPane(tree); ts.setPreferredSize(new Dimension(330, 420));
    ts.getViewport().addComponentListener(new java.awt.event.ComponentAdapter() { @Override public void componentResized(java.awt.event.ComponentEvent e) { TreeCellRenderer cr = tree.getCellRenderer(); tree.setCellRenderer(null); tree.setCellRenderer(cr); } });
    ts.setVerticalScrollBarPolicy(ScrollPaneConstants.VERTICAL_SCROLLBAR_ALWAYS);
    left.add(ts);
    count.setFont(count.getFont().deriveFont(11f)); count.setForeground(BROWN); left.add(count, BorderLayout.SOUTH);
    left.setPreferredSize(new Dimension(330, 400));

    // ---- the middle: heading, map (or pieces list) with its buttons, the armies and details, the tours
    // laid out by core BrowserColumn, Napoleonics' middle column (core v0.186.0; Mark, 30 Dec 2026: "I mean CCN does this,
    // can't you make that core and use the same ?"): every height worked out at the column's real width
    JPanel right = new JPanel(new ccue.ui.BrowserColumn()); right.setOpaque(false);
    JScrollPane piecesScroll = new JScrollPane(pieces);
    pieces.onChange = listZoom::repaint; piecesScroll.getViewport().addChangeListener(ev -> listZoom.repaint());
    piecesScroll.setBorder(new CompoundBorder(new EmptyBorder(0, 0, 0, ccue.ui.MapButtons.W + 10), new LineBorder(new Color(0x8c7a52), 1))); piecesScroll.getVerticalScrollBar().setUnitIncrement(20);
    piecesScroll.setOpaque(false); piecesScroll.getViewport().setOpaque(true); piecesScroll.getViewport().setBackground(ScenarioPieces.PAPER);
    previewCards.setOpaque(false); previewCards.add(preview, "map"); previewCards.add(piecesScroll, "pieces");
    JPanel ps = new JPanel(null) {   // the map (or the list) with its buttons over it at the right, under the zoom buttons
      @Override public void doLayout() { cardLayer.setBounds(0, 0, getWidth(), getHeight()); previewCards.setBounds(0, 0, getWidth(), getHeight()); mapButtons.setBounds(getWidth() - ccue.ui.MapButtons.W - 6, ccue.ui.MapButtons.TOP, ccue.ui.MapButtons.W, mapButtons.height()); listZoom.setBounds(getWidth() - 34, 6, 29, 87); }
      @Override public boolean isOptimizedDrawingEnabled() { return false; }
      @Override public Dimension getPreferredSize() { return previewCards.getPreferredSize(); }
      @Override public Dimension getMinimumSize() { return previewCards.getMinimumSize(); }
    };
    preview.cardOnTop = true; if (!Edition.GUEST) preview.keepRight = ccue.ui.MapButtons.W + 12;
    ps.setOpaque(false); ps.add(cardLayer); ps.add(mapButtons); ps.add(listZoom); ps.add(previewCards);
    if (Edition.GUEST) { mapButtons.setVisible(false); listOn = false; }   // the Guest's maps are pictures from the site
    listZoom.setVisible(listOn);
    ((CardLayout) previewCards.getLayout()).show(previewCards, listOn ? "pieces" : "map");
    details.setEditable(false); details.setOpaque(false); details.setBorder(null); details.putClientProperty(JEditorPane.HONOR_DISPLAY_PROPERTIES, Boolean.TRUE);
    details.setFont(new JLabel().getFont()); details.setForeground(INK);
    details.addHyperlinkListener(e -> { if (e.getEventType() == javax.swing.event.HyperlinkEvent.EventType.ACTIVATED && e.getURL() != null) try { Desktop.getDesktop().browse(e.getURL().toURI()); } catch (Exception ignored) { } });
    JScrollPane ds = new JScrollPane(details); ds.setBorder(null); ds.getViewport().setOpaque(false); ds.setOpaque(false);
    ds.getVerticalScrollBar().setUnitIncrement(16); ds.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
    JPanel lower = new JPanel(new BorderLayout(10, 8)); lower.setOpaque(false);
    sideCards.setOpaque(false);
    lower.add(sideCards, BorderLayout.NORTH); lower.add(ds, BorderLayout.CENTER);
    lower.setMinimumSize(new Dimension(200, 90));
    boxPanel.setOpaque(false); lower.add(boxPanel, BorderLayout.EAST);   // the GMT box the scenario comes from (Mark, 15 Nov 2026)
    JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, ps, lower);
    // the map as large as the column allows, the armies and three lines of details kept (core BrowserMapFit, v0.178.0;
    // Mark, 30 Dec 2026: "CCA poor use of space to display the map as large a possible. CCN bang on.")
    mapSplit = split;
    ccue.ui.BrowserMapFit.install(split, ps, () -> preview.im, () -> sideCards.getPreferredSize().height,
        () -> details.getFontMetrics(details.getFont()).getHeight(), () -> factLines);
    right.add(split, ccue.ui.BrowserColumn.SPLIT);
    heading.setVerticalAlignment(SwingConstants.TOP);
    { JPanel north = new JPanel(new BorderLayout(0, 4)); north.setOpaque(false);   // the tournament bar above the battlefield (core TournamentBar), then the heading
      JPanel tb = new JPanel(new BorderLayout()); tb.setOpaque(false); tb.add(tournBar, BorderLayout.NORTH); lockNote.setVisible(false); lockNote.setForeground(new Color(0x6b5a37)); tb.add(lockNote, BorderLayout.SOUTH);
      north.add(tb, BorderLayout.NORTH); north.add(heading, BorderLayout.CENTER); right.add(north, ccue.ui.BrowserColumn.HEAD); }
    online.addActionListener(e -> { String u = pageUrl(); if (u != null) try { Desktop.getDesktop().browse(new java.net.URI(u)); } catch (Exception ex) { } });
    // under the battlefield: the tours (Back / Next / End take their place while one runs), the battle notes, feedback and the page online
    JButton notes = new Flat(I18n.t("ui.panel.battleNotes"));
    notes.setToolTipText(tip(I18n.t("ui.browser.notesTip")));
    notes.addActionListener(e -> { if (!BattleNotes.close() && previewGame != null) BattleNotes.show(this, previewGame); });   // a toggle, as CCN UE
    tutorialButton.addActionListener(e -> startTour(Tour.TUTORIAL)); objectivesTour.addActionListener(e -> startTour(Tour.OBJECTIVES));
    unitsTour.addActionListener(e -> startTour(Tour.UNITS)); leadersTour.addActionListener(e -> startTour(Tour.LEADERS)); terrainTour.addActionListener(e -> startTour(Tour.TERRAIN));
    tutorialButton.setToolTipText(tip(I18n.t("ui.tour.modeTutorialTip"))); objectivesTour.setToolTipText(tip(I18n.t("ui.browser.tours.objectivesTip")));
    unitsTour.setToolTipText(tip(I18n.t("ui.browser.tours.unitsTip"))); leadersTour.setToolTipText(tip(I18n.t("ui.browser.tours.leadersTip"))); terrainTour.setToolTipText(tip(I18n.t("ui.browser.tours.terrainTip")));
    tourBack.addActionListener(e -> tour(tourStep - 1)); tourNext.addActionListener(e -> tour(tourStep + 1)); tourClose.addActionListener(e -> tour(-1));
    String keys = I18n.t("ui.tour.keysTip"); for (JButton x : new JButton[] { tourBack, tourNext, tourClose }) x.setToolTipText(tip(keys));
    JPanel ob = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 4)); ob.setOpaque(false);   // BrowserColumn gives it the height its lines need
    for (JButton x : new JButton[] { tutorialButton, objectivesTour, unitsTour, leadersTour, terrainTour, notes, tourBack, tourNext, tourClose }) x.setBorder(new EmptyBorder(6, 9, 6, 9));
    for (JButton x : new JButton[] { tutorialButton, objectivesTour, unitsTour, leadersTour, terrainTour, tourBack, tourNext, tourClose, notes }) ob.add(x);
    tourBack.setVisible(false); tourNext.setVisible(false); tourClose.setVisible(false);
    if (Edition.GUEST) for (JButton x : new JButton[] { tutorialButton, objectivesTour, unitsTour, leadersTour, terrainTour }) x.setVisible(false);   // nothing to light on a picture
    tourText.setVerticalAlignment(SwingConstants.TOP);
    tourBar.setBackground(new Color(0xfff4c8)); tourBar.setBorder(new CompoundBorder(new LineBorder(new Color(0xc9a640), 2), new EmptyBorder(6, 8, 6, 8)));
    tourBar.add(tourText); tourBar.add(toursOffTick, BorderLayout.SOUTH); tourBar.setVisible(false);
    JPanel onlineAt = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 4)); onlineAt.setOpaque(false); onlineAt.setBorder(new EmptyBorder(0, 0, 0, 19));
    // Feedback… on the scenario, its map or the browser (cc-ue-core Feedback; Mark, 23 Nov 2026: "also on the maps catalogue")
    JButton feedback = new Flat(ccue.vassal.Feedback.t("ui.feedback.button")); feedback.setBorder(new EmptyBorder(6, 9, 6, 9));
    feedback.setToolTipText(tip(ccue.vassal.Feedback.t("ui.feedback.buttonTip")));
    feedback.addActionListener(e -> ccue.vassal.Feedback.open(SwingUtilities.getWindowAncestor(feedback), ccue.vassal.Feedback.CATALOGUE, feedbackWhere()));
    ccue.ui.LessonCoach.feedbackKey(feedback);   // Ctrl/Cmd+J (core v0.206.0)
    onlineAt.add(feedback); onlineAt.add(Box.createHorizontalStrut(10)); onlineAt.add(online);
    right.add(tourBar, ccue.ui.BrowserColumn.BAR); right.add(ob, ccue.ui.BrowserColumn.TOURS); right.add(onlineAt, ccue.ui.BrowserColumn.ENDS);

    // ---- the right: your game (how to play, players, options), Start at the foot
    for (String sd : new String[] { TOP, BOTTOM, RANDOM, SOLO, OBSERVER }) {
      JRadioButton rb = new Segment(sideText(sd, null), true, true, INK);
      if (takenSides.contains(sd)) { rb.setEnabled(false); rb.setToolTipText(tip(I18n.t("ui.browser.taken"))); }
      if (RANDOM.equals(sd)) { boolean free = !takenSides.contains(TOP) || !takenSides.contains(BOTTOM); rb.setEnabled(free); rb.setToolTipText(tip(I18n.t(free ? "ui.browser.side.randomTip" : "ui.browser.taken"))); }
      sideGroup.add(rb); sideButtons.put(sd, rb);
    }
    JRadioButton cur = sideButtons.get(currentSide == null ? SOLO : currentSide);
    (cur != null && cur.isEnabled() ? cur : sideButtons.get(SOLO)).setSelected(true);
    JPanel sides = row(playAsLabel); for (JRadioButton rb : sideButtons.values()) { sides.add(rb); rb.addActionListener(e -> ccue.ui.Coach.signal("browser.players")); }
    sides.setName("coach.browser.players");
    secureDice.setOpaque(false); secureDice.setEnabled(Fair.serviceAvailable());
    secureDice.setToolTipText(tip(I18n.t(Fair.serviceAvailable() ? "ui.fairplay.onlineTip" : "ui.browser.secureDiceOff")));   // what the choice does; what is kept is in the privacy notice alone (core v0.159.1)
    soloSystem.setToolTipText(tip(I18n.t("ui.browser.solo.tip")));
    soloSystem.setRenderer(new DefaultListCellRenderer() {   // Power of Three greyed for an Epic battle (no Epic rules for it)
      @Override public Component getListCellRendererComponent(JList<?> l, Object v, int index, boolean sel, boolean focus) {
        Component c = super.getListCellRendererComponent(l, v, index, sel, focus);
        if ((index == 2 || (index < 0 && soloSystem.getSelectedIndex() == 2)) && epicSelected()) c.setForeground(Color.GRAY);
        return c;
      }
    });
    fsFog.setOpaque(false); fsFog.setToolTipText(tip(I18n.t("ui.browser.solo.fogTip")));
    optionalRules.setOpaque(false);
    playManual.setOpaque(false); playManual.setToolTipText(tip(I18n.t("ui.browser.playManualTip")));
    secureDice.addActionListener(e -> { playManual.setEnabled(!secureDice.isSelected()); if (secureDice.isSelected()) playManual.setSelected(false); fairNoteView(); });
    hiddenHands.setOpaque(false); hiddenHands.setToolTipText(tip(I18n.t("ui.browser.hiddenHandsTip")));
    hiddenHands.setEnabled(secureDice.isSelected() && secureDice.isEnabled());
    secureDice.addActionListener(e -> hiddenHands.setEnabled(secureDice.isSelected() && secureDice.isEnabled()));
    JPanel opts = new Tight(null); opts.setLayout(new BoxLayout(opts, BoxLayout.Y_AXIS)); opts.setOpaque(false);
    JPanel soloRow = row(soloLabel, soloSystem), fogRow = row(new JLabel("  "), fsFog);
    for (JComponent r : new JComponent[] { SERVICE_DICE_OFFERED ? (hiddenHandsOffered ? row(secureDice, hiddenHands) : row(secureDice)) : row(), soloRow, fogRow, row(touchMove, confirmRolls), row(optionalRules), row(playManual) }) { r.setAlignmentX(0f); opts.add(r); }
    touchMove.setOpaque(false); touchMove.setToolTipText(tip(I18n.t("ui.browser.touchMoveTip")));
    confirmRolls.setOpaque(false); confirmRolls.setToolTipText(tip(I18n.t("ui.browser.confirmRollsTip")));
    confirmRolls.addActionListener(e -> confirmRollsSet = true);
    JPanel teamRow = row(new JLabel(I18n.t("ui.browser.players")), players, new JLabel(I18n.t("ui.browser.seat")), seat);
    players.setToolTipText(tip(I18n.t("ui.browser.playersTip")));
    historical.setOpaque(false); historical.setToolTipText(tip(I18n.t("ui.browser.historicalTip")));
    if (OFFER_HISTORICAL) teamRow.add(historical);
    JLabel teamNote = new JLabel("<html><i>" + I18n.t("ui.browser.teamNote") + "</i></html>"); teamNote.setFont(teamNote.getFont().deriveFont(11f));
    teamRow.add(teamNote);
    moduleVersion = version;
    if (ccue.seat.SeatPlayers.available()) {   // Opponent: a person, or the computer
      opponent.addItem(I18n.t("ui.browser.opponent.person"));
      for (String l : ccue.seat.SeatPlayers.levels()) { opponentLevels.add(l); opponent.addItem(I18n.t("ui.ai.level." + l)); }
      opponent.setToolTipText(tip(I18n.t("ui.browser.opponentTip")));
      sides.add(opponentLabel); sides.add(opponent);
    }
    JPanel whereRow = row(new JLabel(I18n.t("ui.browser.where")));
    boolean firstW = true;
    for (String w : offerable != null ? new String[] { HERE, ONLINE, EMAIL, OFFER } : new String[] { HERE, ONLINE, EMAIL }) {
      JRadioButton rb = new Segment(I18n.t("ui.browser.where." + w), firstW, (offerable != null ? OFFER : EMAIL).equals(w), INK); firstW = false;
      rb.setToolTipText(tip(I18n.t("ui.browser.where." + w + ".tip")));
      whereGroup.add(rb); whereButtons.put(w, rb); whereRow.add(rb);
      rb.addActionListener(e -> { if (!confirmRollsSet) confirmRolls.setSelected(ONLINE.equals(where())); opponentEnable(); start.setText(I18n.t(HERE.equals(where()) ? "ui.browser.start" : "ui.browser.start." + where())); updateStart(); });
    }
    whereButtons.get(HERE).setSelected(true);
    for (JRadioButton rb : sideButtons.values()) rb.addActionListener(e -> { whereEnable(); start.setText(I18n.t(HERE.equals(where()) ? "ui.browser.start" : "ui.browser.start." + where())); });
    for (JRadioButton rb : sideButtons.values()) rb.addActionListener(e -> { soloEnable(); seatsEnable(); opponentEnable(); swapView = false; refreshPreview(); fairNoteView(); });
    seat.addActionListener(e -> refreshPreview());
    soloSystem.addActionListener(e -> soloEnable());
    players.addActionListener(e -> { seatsEnable(); opponentEnable(); refreshPreview(); });
    opponent.addActionListener(e -> { whereEnable(); updateStart(); });
    soloEnable(); seatsEnable(); whereEnable(); opponentEnable();
    this.sidesRow = sides; this.whereRow = whereRow; this.optsRow = opts; this.teamRow = teamRow;
    JPanel modeRow = buildModes();
    JPanel playGroup = group(I18n.t("ui.browser.mode"), modeRow);
    JPanel playersGroup = group(I18n.t("ui.browser.grp.players"), sides, botRow, whereRow, teamRow);
    JPanel optsGroup = group(I18n.t("ui.browser.grp.options"), opts);
    this.optsGroup = optsGroup;
    // the groups in core's column (BrowserFrame.groups: rows that wrap get their height at a new width)
    JScrollPane ms = ccue.ui.BrowserFrame.groups(java.util.Arrays.asList(playGroup, playersGroup, optsGroup));
    playColumn = (JPanel) ms.getViewport().getView();
    restoreChoice();
    start.addActionListener(e -> {
      if (selected == null || !selected.ready() || browseOnly) return;
      String side = SOLO;
      for (Map.Entry<String, JRadioButton> en : sideButtons.entrySet()) if (en.getValue().isSelected()) side = en.getKey();
      drawnSide = null;
      if (RANDOM.equals(side)) {   // drawn now, from the armies still free (core PlayFlow.randomSide)
        List<String> free = new ArrayList<>(); for (String sd : new String[] { TOP, BOTTOM }) if (!takenSides.contains(sd)) free.add(sd);
        side = drawnSide = ccue.engine.PlayFlow.randomSide(free, OBSERVER, new java.security.SecureRandom());
      }
      if (seat.isEnabled() && seat.getSelectedIndex() >= 0) side = seatChoice(side, Seats.positions(playerCount()).charAt(seat.getSelectedIndex()));
      saveChoice(); saveSession();
      onStart.accept(selected.code, side);
    });
    // beside Start, stacked: Join a game, Open a file, New scenario (as CCN UE), so the options above keep their room
    List<JButton> alts = new ArrayList<>();
    if (onJoin != null) { JButton jg = new Flat(I18n.t("ui.browser.joinGame")); jg.setToolTipText(tip(I18n.t("ui.front.joinTip"))); jg.addActionListener(e -> onJoin.run()); alts.add(jg); }
    if (onOpen != null) { JButton of = new Flat(I18n.t("ui.browser.openFile")); of.setToolTipText(tip(I18n.t("ui.front.openTip"))); of.addActionListener(e -> onOpen.run()); alts.add(of); }
    if (onNewScenario != null) {   // New scenario… (Full module only; core standards, as CCN UE): an empty battlefield or a copy of the one chosen
      JButton ns = new Flat(I18n.t("ui.browser.newScenario")); ns.setToolTipText(tip(I18n.t("ui.browser.newScenarioTip")));
      ns.addActionListener(e -> newScenario()); alts.add(ns);
    }
    { // the Main Room line (as CCN's): why Start is greyed, and Disconnect to play on this computer
      JLabel why = new JLabel("<html>" + I18n.t("ui.browser.mainRoomShort") + "</html>"); why.setForeground(INK); why.setFont(why.getFont().deriveFont(12f));
      JButton off = new Flat(I18n.t("ui.browser.disconnect")); off.setFont(off.getFont().deriveFont(12f));
      off.addActionListener(e -> { if (onDisconnect != null) onDisconnect.run(); updateStart(); });
      off.setVisible(onDisconnect != null);
      lobbyNote.setOpaque(false); lobbyNote.setBorder(new EmptyBorder(0, 2, 6, 2));
      lobbyNote.add(why, BorderLayout.CENTER); lobbyNote.add(off, BorderLayout.EAST); lobbyNote.setVisible(false);
    }
    { // the Fair Play note, with its Privacy link (core's PrivacyNotice)
      JButton link = ccue.ui.PrivacyNotice.link(I18n::t, INK);
      JLabel fn = new JLabel("<html>" + I18n.t("ui.privacy.fairNote") + "</html>"); fn.setFont(fn.getFont().deriveFont(11f)); fn.setForeground(INK);
      fairNote.setOpaque(false); fairNote.setBorder(new EmptyBorder(4, 2, 0, 2));
      fairNote.add(fn, BorderLayout.CENTER); fairNote.add(link, BorderLayout.EAST); fairNote.setVisible(false);
    }
    // the frame: header, the list down the left, the middle, the set-up column with Start at its foot (core BrowserFrame,
    // standards row "Scenario browser: one frame for every game", v0.256.0; Ancients' own layout until then)
    JPanel bottom = ccue.ui.BrowserFrame.setUpColumn(ms, start, alts, lobbyNote, fairNote);
    for (Component k : bottom.getComponents()) if (ccue.ui.BrowserFrame.FOOT.equals(k.getName())) foot = (JPanel) k;
    ccue.ui.BrowserFrame.lay(this, header, left, right, bottom);
    this.bottomBar = bottom;
    // the filters and the scenario as last left in this VASSAL session
    restoreSession();
    rebuild();
    applyFirstBattle();
    addHierarchyListener(e -> { if ((e.getChangeFlags() & java.awt.event.HierarchyEvent.SHOWING_CHANGED) != 0 && !isShowing()) { saveSession(); Magnifier.hide(); } });
  }
  JPanel optsGroup;
  void fairNoteView() {
    boolean on = !browseOnly && mode == Mode.TWO && (secureDice.isSelected() || fairPlayNote.getAsBoolean() && sideChosen());   // Fair Play (secure dice) ticked: what it keeps
    if (fairNote.isVisible() != on) { fairNote.setVisible(on); revalidate(); repaint(); }
  }
  void saveSession() {
    sessionSearch = search.getText(); sessionRule = ruleFilter; sessionCode = selected == null ? null : selected.code;
    sessionFormat = formatFilter.getSelectedIndex(); sessionGroup = groupBy.getSelectedIndex(); sessionLength = lengthFilter.getSelectedIndex(); sessionBalance = balanceFilter.getSelectedIndex();
    sessionCommunity = communityToo.isSelected(); sessionNotReady = notReadyToo.isSelected(); sessionKept = true;
  }
  void restoreSession() {
    if (!sessionKept) return;
    rebuilding = true;
    try {
      search.setText(sessionSearch); groupBy.setSelectedIndex(sessionGroup); lengthFilter.setSelectedIndex(sessionLength); balanceFilter.setSelectedIndex(sessionBalance);
      formatFilter.setSelectedIndex(sessionFormat); if (sessionFormat < formatSegments.size()) formatSegments.get(sessionFormat).setSelected(true);
      communityToo.setSelected(sessionCommunity); notReadyToo.setSelected(sessionNotReady); setRuleFilter(sessionRule);
      if (sessionCode != null) for (Scenario s : all) if (s.code.equals(sessionCode)) selected = s;
    } finally { rebuilding = false; }
  }
  void setRuleFilter(String f) {
    ruleFilter = f == null ? "" : f;
    ruleButton.setText(RuleTypes.filterText(ruleFilter) + "  ▾");
    ruleButton.setFont(ruleButton.getFont().deriveFont(ruleFilter.isEmpty() ? Font.PLAIN : Font.BOLD));
    if (!rebuilding && bottomBar != null) rebuild();   // not while the screen is being built
  }

  // ---------------------------------------------------------------- the map's views and buttons
  void setView(int v) { if (v == view && !listOn) return; view = v; listOn = false; Magnifier.hide(); showPreview(); }
  /** The view switched from the detached window: the chooser keeps its Game pieces list if it shows it. */
  void setViewDetached(int v) { if (v == view) return; view = v; Magnifier.hide(); showPreview(); }
  void setList(boolean on) { listOn = on; Magnifier.hide(); showPreview(); }
  void swap() { swapView = !swapView; Magnifier.hide(); if (selected != null) preview.replaceImage(previewImage(selected)); buttonsRepaint(); }
  void setTerrainOnly(boolean t) { terrainOnly = t; Magnifier.hide(); showPreview(); }
  /** The chosen view of the chosen scenario: its map (zoom and position kept) or its pieces. */
  void showPreview() {
    ((CardLayout) previewCards.getLayout()).show(previewCards, listOn ? "pieces" : "map");
    listZoom.setVisible(listOn);
    buttonsRepaint();
    if (selected == null) { preview.repaint(); return; }
    BufferedImage im = previewImage(selected);
    if (listOn) pieces.show(previewGame);
    if (!listOn || bigPreview != null && ccue.ui.BattlefieldWindow.holds(bigPane)) preview.replaceImage(im);   // the detached map follows (preview.mirror)
  }
  /** The battle being chosen in the battlefield's own window (core BattlefieldWindow, as CCN UE), the chooser staying here. */
  FitImage bigPreview;
  /** The detached map's own buttons (the map's, less the Game pieces list and saving it; Mark, 6 Dec 2026) and the pane
   *  holding both. */
  ccue.ui.MapButtons winButtons;
  JPanel bigPane;
  void battleWindow() {
    if (!isShowing()) return;
    if (bigPreview == null) {
      bigPreview = new FitImage(); bigPreview.keepRight = ccue.ui.MapButtons.W + 12;
      winButtons = mapButtons(true); bigPreview.onFollow = winButtons::repaint;
      bigPane = new JPanel(null) {   // as the chooser's map: the buttons over it at the right, under the zoom buttons
        @Override public void doLayout() { bigPreview.setBounds(0, 0, getWidth(), getHeight()); winButtons.setBounds(getWidth() - ccue.ui.MapButtons.W - 6, ccue.ui.MapButtons.TOP, ccue.ui.MapButtons.W, winButtons.height()); }
        @Override public boolean isOptimizedDrawingEnabled() { return false; }
      };
      bigPane.add(winButtons); bigPane.add(bigPreview);
      preview.mirror = bigPreview;
    }
    bigPreview.follow(preview, true);
    String n = selected == null ? "" : name(selected);
    ccue.ui.BattlefieldWindow.show(SwingUtilities.getWindowAncestor(this), bigPane, n, this::buttonsRepaint);
    buttonsRepaint();
  }
  void toggleBattlefield() {
    if (ccue.ui.BattlefieldWindow.isOpen()) ccue.ui.BattlefieldWindow.close(true);
    else { ccue.ui.BattlefieldWindow.setWanted(true); battleWindow(); }
    buttonsRepaint();
  }
  /** Both sets of map buttons: the chooser's and the detached window's. */
  void buttonsRepaint() { mapButtons.repaint(); if (winButtons != null) winButtons.repaint(); }
  /** The harness's pictures (BrowserShot): gmt, vassal, pieces, terrain, swap, tour=n, filter=KEY. */
  void shotOption(String o) {
    if (o.equals("gmt")) setView(1);
    else if (o.equals("vassal")) setView(0);
    else if (o.equals("pieces")) setList(true);
    else if (o.equals("terrain")) setTerrainOnly(true);
    else if (o.equals("swap")) swap();
    else if (o.equals("tilt")) { if (!previewTilt) toggleTilt(); }
    else if (o.startsWith("tour=")) startTour(Integer.parseInt(o.substring(5)));
    else if (o.startsWith("step=")) tour(Integer.parseInt(o.substring(5)));
    else if (o.startsWith("filter=")) setRuleFilter(o.substring(7).replace("cat.", "cat:"));   // ":" splits a spec
    else if (o.equals("menu")) ruleButton.doClick();
  }
  /**
   * The map's switches under its zoom buttons (core MapButtons, v0.157.0, from CCN UE; Mark, 11 Nov 2026), each showing
   * what it changes to: the side swap, the GMT view or the Vassal view, tilted or flat, Terrain only, the Game pieces
   * list on or off, the list saved as a text file, and the battlefield in its own window. The detached window's set
   * (Mark, 6 Dec 2026) has the same buttons less the list and saving it, and acts on the map whatever the chooser shows.
   */
  ccue.ui.MapButtons mapButtons(boolean detached) {
    ccue.ui.MapButtons.Kind SWAP = ccue.ui.MapButtons.Kind.SWAP, VIEW = ccue.ui.MapButtons.Kind.VIEW, TILT = ccue.ui.MapButtons.Kind.TILT,
        TERRAIN = ccue.ui.MapButtons.Kind.TERRAIN_ONLY, LIST = ccue.ui.MapButtons.Kind.LIST, SAVE = ccue.ui.MapButtons.Kind.SAVE_LIST, WIN = ccue.ui.MapButtons.Kind.WINDOW;
    ccue.ui.MapButtons.Host host = new ccue.ui.MapButtons.Host() {
      boolean listShown() { return listOn && !detached; }   // the detached window always shows the map
      @Override public void press(ccue.ui.MapButtons.Kind k) {
        switch (k) {
          case VIEW: if (detached) setViewDetached(view == 1 ? 0 : 1); else setView(view == 1 ? 0 : 1); break;
          case TERRAIN_ONLY: setTerrainOnly(!terrainOnly); break;
          case LIST: setList(!listOn); break;
          case SWAP: swap(); break;
          case SAVE_LIST: ScenarioPieces.save(ScenarioBrowser.this, previewGame); break;
          case WINDOW: toggleBattlefield(); break;
          case TILT: toggleTilt(); break;
          default:
        }
        buttonsRepaint();
      }
      @Override public boolean enabled(ccue.ui.MapButtons.Kind k) {
        switch (k) {
          case TERRAIN_ONLY: return !listShown();
          case SWAP: return !listShown() && view != 1;   // the GMT sheet stays as printed
          case TILT: return !listShown() && view != 1 && ViewOptions.tiltView();   // (not with Labels, core v0.237.0)
          case SAVE_LIST: return listOn && selected != null;
          default: return true;
        }
      }
      @Override public boolean on(ccue.ui.MapButtons.Kind k) { return k == LIST && listShown() || k == TILT && previewTilt && view != 1 && !listShown(); }
      @Override public String tip(ccue.ui.MapButtons.Kind k) {
        switch (k) {
          case VIEW: return I18n.t(view == 1 ? "ui.browser.btn.toVassal" : "ui.browser.btn.toGmt");
          case TERRAIN_ONLY: return I18n.t(terrainOnly ? "ui.browser.btn.showPieces" : "ui.browser.btn.terrainOnly");
          case LIST: return I18n.t(listOn ? "ui.browser.btn.listOff" : "ui.browser.btn.listOn");
          case SWAP: return I18n.t(view == 1 && !listShown() ? "ui.browser.btn.swapGmt" : "ui.browser.btn.swap");
          case SAVE_LIST: return I18n.t(listOn ? "ui.browser.btn.savePieces" : "ui.browser.btn.savePiecesOff");
          case WINDOW: return I18n.t(ccue.ui.BattlefieldWindow.isOpen() ? "ui.mapTip.windowBack" : "ui.mapTip.window");
          case TILT: return I18n.t(view == 1 || listShown() ? "ui.browser.btn.tiltOff" : previewTilt ? "ui.browser.btn.flat" : "ui.browser.btn.tilt");
          default: return null;
        }
      }
      @Override public boolean sheetShown() { return view == 1; }
      @Override public boolean terrainOnly() { return terrainOnly; }
      @Override public boolean tilted() { return previewTilt; }
      @Override public boolean windowOpen() { return ccue.ui.BattlefieldWindow.isOpen(); }
      @Override public BufferedImage vassalLogo() { return ScenarioBrowser.vassalLogo(); }
    };
    return detached ? new ccue.ui.MapButtons(host, SWAP, VIEW, TILT, TERRAIN, WIN) : new ccue.ui.MapButtons(host, SWAP, VIEW, TILT, TERRAIN, LIST, SAVE, WIN);
  }
  static BufferedImage vassalLogo;
  static boolean vassalLogoTried;
  /** VASSAL's own logo, from its engine (null in a build without it). */
  static BufferedImage vassalLogo() {
    if (!vassalLogoTried) { vassalLogoTried = true; try { java.net.URL u = ScenarioBrowser.class.getClassLoader().getResource("images/VASSAL-256x256.png"); if (u != null) vassalLogo = javax.imageio.ImageIO.read(u); } catch (Exception e) { vassalLogo = null; } }
    return vassalLogo;
  }
  /** The pieces list's own zoom buttons (+, −, fit), where the map's are; the zoom is kept for the session. */
  final class ListZoom extends JComponent {
    ListZoom() {
      setOpaque(false); setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
      addMouseListener(new java.awt.event.MouseAdapter() {
        @Override public void mousePressed(java.awt.event.MouseEvent e) {
          int i = e.getY() / 30;
          if (i == 0 && pieces.canZoomIn()) pieces.zoomBy(1.25); else if (i == 1 && pieces.canZoomOut()) pieces.zoomBy(0.8); else if (i == 2 && pieces.canFit()) pieces.fitZoom();
          repaint();
        }
      });
    }
    @Override protected void paintComponent(Graphics g0) {
      Graphics2D g = (Graphics2D) g0.create(); g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      String[] t = { "+", "−", "⤢" }; boolean[] on = { pieces.canZoomIn(), pieces.canZoomOut(), pieces.canFit() };
      g.setFont(new Font("SansSerif", Font.BOLD, 15));
      for (int k = 0; k < 3; k++) {
        int y = k * 30;
        g.setColor(new Color(0xfbf8f0)); g.fillRoundRect(0, y, 28, 26, 7, 7);
        g.setColor(new Color(0x8c7a52)); g.drawRoundRect(0, y, 28, 26, 7, 7);
        g.setColor(on[k] ? new Color(0x2b2b2b) : new Color(0xb8ad94)); FontMetrics fm = g.getFontMetrics();
        g.drawString(t[k], (28 - fm.stringWidth(t[k])) / 2, y + 19);
      }
      g.dispose();
    }
  }
  /**
   * A tour's card over everything in the pane, the map's buttons included (core standard "A tour's card lies over
   * everything"); the player can drag it aside, and the next card of the tour comes up where they left it. Only the card
   * itself takes the mouse: the rest goes to the map below.
   */
  final class TourCardLayer extends JComponent {
    Point grab, from;
    TourCardLayer() {
      setOpaque(false);
      java.awt.event.MouseAdapter m = new java.awt.event.MouseAdapter() {
        @Override public void mousePressed(java.awt.event.MouseEvent e) { grab = e.getPoint(); from = preview.cardMove == null ? new Point() : new Point(preview.cardMove); }
        @Override public void mouseDragged(java.awt.event.MouseEvent e) {
          if (grab == null) return;
          preview.cardMove = new Point(from.x + e.getX() - grab.x, from.y + e.getY() - grab.y); repaint();
        }
        @Override public void mouseReleased(java.awt.event.MouseEvent e) {
          grab = null; Rectangle a = preview.cardAt(), b = preview.cardBounds();
          if (a != null && b != null) preview.cardMove = new Point(a.x - b.x, a.y - b.y);
        }
      };
      addMouseListener(m); addMouseMotionListener(m);
      setCursor(Cursor.getPredefinedCursor(Cursor.MOVE_CURSOR));
    }
    Rectangle shown() {
      if (preview.card == null || !preview.isShowing() || listOn) return null;
      Rectangle r = preview.cardAt(); return r == null ? null : SwingUtilities.convertRectangle(preview, r, this);
    }
    @Override public boolean contains(int x, int y) { Rectangle r = shown(); return r != null && r.contains(x, y); }
    @Override protected void paintComponent(Graphics g0) {
      Rectangle cb = shown(); if (cb == null) return;
      Graphics2D g = (Graphics2D) g0.create();
      g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
      g.setColor(new Color(0, 0, 0, 60)); g.fillRect(cb.x + 3, cb.y + 3, cb.width, cb.height);   // a shadow: it lies over the map
      g.drawImage(preview.card, cb.x, cb.y, cb.width, cb.height, null); g.setColor(new Color(0x8c7a52)); g.drawRect(cb.x - 1, cb.y - 1, cb.width + 1, cb.height + 1);
      g.dispose();
    }
  }

  // ---------------------------------------------------------------- How do you want to play? (Mark, 20 Nov 2026)
  /** The start panel asks one question first and then shows only what that answer needs (Mark, 20 Nov 2026: "a more
   *  straightforward way to start a bot game"; possibly core, cc-ue-core docs/seeding.md): Against the computer (your
   *  army and Varrobot's level), Two players (Where, Secure dice, and Players and Seat for an Epic battle), Solo (the
   *  Solo card system) or Watch. The controls underneath are the same as before; the mode sets and hides them. */
  public enum Mode { COMPUTER, TWO, SOLO, WATCH }
  public Mode mode = Mode.TWO;
  final Map<Mode, JToggleButton> modeButtons = new EnumMap<>(Mode.class);
  ccue.ui.PlayModes playModes;
  final JLabel playAsLabel = new JLabel(I18n.t("ui.browser.playAs"));
  final JLabel opponentLabel = new JLabel("   " + I18n.t("ui.browser.opponent"));
  /** Varrobot's level, against the computer (one entry per computer level). */
  final JComboBox<String> botLevel = new JComboBox<>();
  final JPanel botRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
  private JPanel sidesRow, whereRow, optsRow, teamRow;
  /** The last choice (mode|side|level), kept by the module in a hidden preference; null when there is none. */
  public static java.util.function.Supplier<String> loadChoice = () -> null;
  public static java.util.function.Consumer<String> storeChoice = c -> { };
  /** New scenario (Full module only): opens the editor on a scenario text, or on a blank battlefield (null). */
  public static java.util.function.Consumer<String> onNewScenario;
  void newScenario() {
    if (onNewScenario == null) return;
    if (selected == null || browseOnly) { onNewScenario.accept(null); return; }
    Object[] opts = { I18n.t("ui.browser.newBlank"), I18n.t("ui.browser.newCopy", name(selected)) };
    int k = JOptionPane.showOptionDialog(this, I18n.t("ui.browser.newFrom"), I18n.t("ui.browser.newScenario"), JOptionPane.DEFAULT_OPTION, JOptionPane.QUESTION_MESSAGE, null, opts, opts[1]);
    if (k < 0) return;
    onNewScenario.accept(k == 0 ? null : selected.source);
  }

  JPanel buildModes() {
    JPanel outer = new JPanel(new BorderLayout(0, 4)); outer.setOpaque(false);
    JLabel q = new JLabel(I18n.t("ui.browser.mode")); q.setFont(q.getFont().deriveFont(Font.BOLD, 14f));
    // the four tiles are core PlayModes (core v0.188.0, made from these: Mark, 30 Dec 2026, "I do prefer Ancients approach")
    java.util.Set<ccue.ui.PlayModes.Mode> shown = EnumSet.allOf(ccue.ui.PlayModes.Mode.class);
    if (opponentLevels.isEmpty()) shown.remove(ccue.ui.PlayModes.Mode.COMPUTER);   // no computer player here (the Guest)
    playModes = new ccue.ui.PlayModes(k -> I18n.t("ui." + k), shown, pm -> setMode(Mode.valueOf(pm.name())));
    for (Mode m : Mode.values()) { JToggleButton b = playModes.tile(ccue.ui.PlayModes.Mode.valueOf(m.name())); if (b != null) modeButtons.put(m, b); }
    outer.add(playModes, BorderLayout.CENTER);
    botRow.setOpaque(false);
    botRow.add(new JLabel(I18n.t("ui.browser.botLevel")));
    for (String l : opponentLevels) botLevel.addItem(l.isEmpty() ? l : l.charAt(0) + l.substring(1).toLowerCase(java.util.Locale.ROOT));
    botLevel.setToolTipText(opponent.getToolTipText());
    botLevel.addActionListener(e -> { if (mode == Mode.COMPUTER) syncOpponent(); });
    botRow.add(botLevel);
    return outer;
  }
  private void syncOpponent() {
    int want = mode == Mode.COMPUTER ? 1 + Math.max(0, botLevel.getSelectedIndex()) : 0;
    if (opponent.getItemCount() > want && opponent.getSelectedIndex() != want) opponent.setSelectedIndex(want);
  }
  private void click(String side) { JRadioButton b = sideButtons.get(side); if (b != null && b.isEnabled() && !b.isSelected()) b.doClick(); }
  /** Shows what the mode needs and sets the controls under it. */
  public void setMode(Mode m) {
    if (m == Mode.COMPUTER && opponentLevels.isEmpty()) m = Mode.TWO;
    mode = m;
    if (playModes != null) playModes.select(ccue.ui.PlayModes.Mode.valueOf(m.name()));
    boolean army = m == Mode.COMPUTER || m == Mode.TWO;
    syncOpponent();
    if (army) { if (!sideChosen()) { JRadioButton t = sideButtons.get(TOP); click(t != null && t.isEnabled() ? TOP : BOTTOM); } }
    else click(m == Mode.SOLO ? SOLO : OBSERVER);
    if (m != Mode.TWO) { whereButtons.get(HERE).setSelected(true); players.setSelectedItem("2"); secureDice.setSelected(false); }
    for (String sd : new String[] { SOLO, OBSERVER }) { JRadioButton b = sideButtons.get(sd); if (b != null) b.setVisible(false); }
    sidesRow.setVisible(army);
    playAsLabel.setText(I18n.t("ui.browser.yourArmy"));
    opponent.setVisible(false); opponentLabel.setVisible(false);
    botRow.setVisible(m == Mode.COMPUTER);
    whereRow.setVisible(m == Mode.TWO);
    secureDice.setVisible(m == Mode.TWO); hiddenHands.setVisible(m == Mode.TWO && hiddenHandsOffered);
    touchMove.setVisible(m == Mode.TWO); confirmRolls.setVisible(m == Mode.TWO); if (touchMove.getParent() != null) touchMove.getParent().setVisible(m == Mode.TWO);
    boolean soloShown = m == Mode.SOLO;
    soloSystem.setVisible(soloShown); fsFog.setVisible(soloShown); soloLabel.setVisible(soloShown);
    // their rows too, so no empty line is left in Options
    for (JComponent c : new JComponent[] { secureDice, soloSystem, fsFog }) if (c.getParent() != null) c.getParent().setVisible(c == secureDice ? m == Mode.TWO && SERVICE_DICE_OFFERED : soloShown);
    optsRow.setVisible(m != Mode.WATCH); if (optsGroup != null) optsGroup.setVisible(m != Mode.WATCH);
    teamRow.setVisible(m == Mode.TWO && selected != null && selected.cols >= 20);
    whereEnable(); soloEnable(); seatsEnable(); opponentEnable(); updateStart(); refreshPreview();
    revalidate(); repaint(); settle();
  }
  /** The set-up column laid out at once, and again at its new width: a scroll bar that comes or goes with a mode changes
   *  the rows' width and so how they wrap, and no row is drawn cut meanwhile (core BrowserFrame.walkModes found the
   *  German "Your army" row cut for a moment on choosing Two players). */
  void settle() {
    Window w = SwingUtilities.getWindowAncestor(this);
    if (w == null || playColumn == null || !w.isShowing()) return;
    w.validate(); invalidateAll(playColumn); w.validate();
  }
  private static void invalidateAll(Container c) { for (Component k : c.getComponents()) { k.invalidate(); if (k instanceof Container) invalidateAll((Container) k); } c.invalidate(); }
  /** Start here (FirstBattle): the next browser opens on this starter with no filter, a side at random and the computer as
   *  the opponent; the player presses Start. Taken once. */
  static String firstBattle;
  public static void presetFirstBattle(String code) { firstBattle = code; }
  void applyFirstBattle() {
    String code = firstBattle; firstBattle = null;
    if (code == null) return;
    rebuilding = true;
    try {
      search.setText(""); lengthFilter.setSelectedIndex(0); balanceFilter.setSelectedIndex(0); formatFilter.setSelectedIndex(0);
      if (!formatSegments.isEmpty()) formatSegments.get(0).setSelected(true);
      setRuleFilter("");
      for (Scenario s : all) if (s.code.equals(code)) selected = s;
    } finally { rebuilding = false; }
    rebuild();
    javax.swing.tree.TreePath p = tree.getSelectionPath(); if (p != null) { tree.expandPath(p.getParentPath()); tree.scrollPathToVisible(p); }
    if (!opponentLevels.isEmpty()) setMode(Mode.COMPUTER);
    click(RANDOM);
    JRadioButton here = whereButtons.get(HERE); if (here != null) here.setSelected(true);
    updateStart();
  }
  void saveChoice() {
    String side = sideButtons.entrySet().stream().filter(e -> e.getValue().isSelected()).map(Map.Entry::getKey).findFirst().orElse("");
    String solo = new String[] { "OPEN", "CDG", "PO3" }[Math.max(0, Math.min(2, soloSystem.getSelectedIndex()))];
    try { storeChoice.accept(mode + "|" + side + "|" + botLevel.getSelectedIndex() + "|" + where() + "|" + solo); } catch (RuntimeException ignored) { }
  }
  void restoreChoice() {
    Mode m = opponentLevels.isEmpty() ? Mode.TWO : Mode.COMPUTER;
    String c = null; try { c = loadChoice.get(); } catch (RuntimeException ignored) { }
    if (c != null) {
      String[] p = c.split("\\|", -1);
      try { m = Mode.valueOf(p[0]); } catch (RuntimeException ignored) { }
      if (p.length > 2) try { int i = Integer.parseInt(p[2]); if (i >= 0 && i < botLevel.getItemCount()) botLevel.setSelectedIndex(i); } catch (NumberFormatException ignored) { }
      if (p.length > 1 && (TOP.equals(p[1]) || BOTTOM.equals(p[1])) && (m == Mode.COMPUTER || m == Mode.TWO)) click(p[1]);
    }
    setMode(m);
    if (c != null) {   // Where, as last chosen or as the Quick setup's usual opponent set it (4th field; core v0.40.0)
      String[] p = c.split("\\|", -1);
      JRadioButton w = p.length > 3 ? whereButtons.get(p[3]) : null;
      if (w != null && w.isEnabled()) { w.setSelected(true); whereEnable(); }
      int si = p.length > 4 ? Arrays.asList("OPEN", "CDG", "PO3").indexOf(p[4]) : -1;   // the solo system, as last chosen or as the Quick setup set it (5th field)
      if (si >= 0) { soloSystem.setSelectedIndex(si); soloEnable(); }
    }
  }

  // ---------------------------------------------------------------- the tours (as CCN UE; Mark, 20 Nov 2026)
  final JButton tutorialButton = new Flat(I18n.t("ui.tour.modeTutorial")), objectivesTour = new Flat(I18n.t("ui.browser.tours.objectives")),
      unitsTour = new Flat(I18n.t("ui.browser.tours.units")), leadersTour = new Flat(I18n.t("ui.browser.tours.leaders")),
      terrainTour = new Flat(I18n.t("ui.browser.tours.terrain")),
      tourBack = new Flat(I18n.t("ui.panel.tourBack")), tourNext = new Flat(I18n.t("ui.panel.tourNext"), INK, CREAM), tourClose = new Flat(I18n.t("ui.browser.tours.end"));
  final JLabel tourText = new JLabel();
  /** The opening position on show (the tours light its hexes). */
  Game previewGame;
  int tourMode = Tour.OBJECTIVES, tourStep = -1;
  /** Where the player is, for feedback: the scenario chosen (and the tour step, if one is running). */
  String feedbackWhere() {
    if (selected == null) return null;
    return selected.name + (selected.code.isEmpty() ? "" : " (" + selected.code + ")") + (tourStep >= 0 ? ", tour step " + (tourStep + 1) : "");
  }
  String tourName() {
    switch (tourMode) {
      case Tour.TUTORIAL: return I18n.t("ui.tour.modeTutorial");
      case Tour.UNITS: return I18n.t("ui.browser.tours.units");
      case Tour.LEADERS: return I18n.t("ui.browser.tours.leaders");
      case Tour.TERRAIN: return I18n.t("ui.browser.tours.terrain");
      default: return I18n.t("ui.browser.tours.objectives");
    }
  }
  /** A tour started from its button: Next takes the keyboard focus. The tour runs on the map, not the pieces list. */
  void startTour(int mode) {
    if (previewGame == null) return;
    if (listOn) setList(false);
    tourMode = mode; tourStep = -1;
    // the room for the widest card of the whole tour, kept from step to step so the map stays put
    int rw = 0; for (String[] st : tourSteps()) { BufferedImage c = Tour.card(previewGame, st); if (c != null) rw = Math.max(rw, c.getWidth() / 2); }
    preview.reserveW = rw; preview.cardMove = null;
    tour(0);
    SwingUtilities.invokeLater(() -> { if (tourNext.isShowing()) tourNext.requestFocusInWindow(); });
  }
  List<String[]> tourSteps() { return previewGame == null ? Collections.emptyList() : Tour.steps(previewGame, tourMode); }
  /** The rule step's features in turn (as the game's tour): the lit hexes follow the beat on show. */
  final TourBeats tourBeats = new TourBeats(() -> {
    TourBeats tb = ScenarioBrowser.this.tourBeats;
    if (tourStep < 0 || previewGame == null || tb == null || !tb.active()) return;
    preview.lit = tb.hexes(); preview.repaint();
  });
  /** Show tour step i (-1, or past the last step: the tour ends): its text under the battlefield, its hexes lit on it. */
  void tour(int i) {
    List<String[]> steps = tourSteps();
    tourStep = i < 0 || i >= steps.size() ? -1 : i;
    boolean on = tourStep >= 0;
    for (JButton b : new JButton[] { tutorialButton, objectivesTour, unitsTour, terrainTour }) b.setVisible(!on && !Edition.GUEST);
    leadersTour.setVisible(!on && !Edition.GUEST && hasLeaders());
    tourBack.setVisible(on); tourNext.setVisible(on); tourClose.setVisible(on); tourBar.setVisible(on); toursOffTick.setSelected(toursOff.getAsBoolean());
    if (!on) { tourBeats.stop(); preview.beats = null; preview.lit = Collections.emptyList(); preview.litSpec = null; preview.litOutlined = false; preview.card = null; preview.reserveW = 0; preview.cardMove = null; preview.repaint(); cardLayer.repaint(); revalidate(); return; }
    String[] st = steps.get(tourStep);
    preview.card = Tour.card(previewGame, st);
    String body = preview.card != null ? st[3] : st[1];
    int w = Math.max(300, (int) ((preview.getWidth() - 40) * 0.8));   // Swing's CSS width runs wider than the pixels it names
    tourText.setText("<html><div style='width:" + w + "px'>" + I18n.t("ui.browser.tours.step", tourName(), tourStep + 1, steps.size(), body) + "</div></html>");
    ccue.ui.FrontDoor.available(tourBack, tourStep > 0, null);   // on the last step, Next ends the tour
    preview.lit = Tour.hexes(previewGame, st[0]); preview.litSpec = st[0]; preview.litOutlined = !Tour.litStep(st); preview.litKind = Tour.pieceStep(st, tourMode);
    // a special rule's terrain lit in step with its words, a river's exceptions after it, as in the game (TourBeats)
    java.util.regex.Matcher rm = java.util.regex.Pattern.compile("\\bRULE:(\\d+)").matcher(st[0]);
    if (rm.find()) {
      int ri = Integer.parseInt(rm.group(1));
      List<TourBeats.Beat> b = ri < previewGame.scenario.specialRules.size() ? TourBeats.beats(previewGame, previewGame.scenario.specialRules.get(ri)) : Collections.<TourBeats.Beat>emptyList();
      tourBeats.show(System.identityHashCode(previewGame) + ":" + tourMode + ":" + tourStep, b);
      if (tourBeats.active()) preview.lit = tourBeats.hexes();
      preview.beats = tourBeats;
    } else { tourBeats.stop(); preview.beats = null; }
    preview.repaint(); cardLayer.repaint(); revalidate(); repaint();
  }
  /** A scenario with no Leaders has no Leaders tour (as CCN UE). */
  boolean hasLeaders() { return previewGame == null || previewGame.pieces().stream().anyMatch(Piece::isLeader); }
  /** The tour's keys while it shows: Right / Page Down next, Left / Page Up back, Escape ends it (not while typing). */
  private final KeyEventDispatcher tourKeys = e -> {
    if (tourStep < 0 || e.getID() != java.awt.event.KeyEvent.KEY_PRESSED || !isShowing()) return false;
    Window w = SwingUtilities.getWindowAncestor(this);
    if (w == null || !w.isFocused()) return false;
    if (KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner() instanceof javax.swing.text.JTextComponent) return false;
    switch (e.getKeyCode()) {
      case java.awt.event.KeyEvent.VK_RIGHT: case java.awt.event.KeyEvent.VK_PAGE_DOWN: tour(tourStep + 1); return true;
      case java.awt.event.KeyEvent.VK_LEFT: case java.awt.event.KeyEvent.VK_PAGE_UP: if (tourStep > 0) tour(tourStep - 1); return true;
      case java.awt.event.KeyEvent.VK_ESCAPE: tour(-1); return true;
      default: return false;
    }
  };
  @Override public void addNotify() { super.addNotify(); KeyboardFocusManager.getCurrentKeyboardFocusManager().addKeyEventDispatcher(tourKeys); }
  @Override public void removeNotify() { KeyboardFocusManager.getCurrentKeyboardFocusManager().removeKeyEventDispatcher(tourKeys); super.removeNotify(); }

  /** A small button with commandsandcolors.net's own logo (as CCN UE: the site's logo, white on dark ink), named on hover. */
  static final class LogoButton extends JButton {
    static BufferedImage logo; static boolean tried;
    static BufferedImage logo() {
      if (!tried) { tried = true; try { java.net.URL u = ScenarioBrowser.class.getResource("ccnet_logo.png"); if (u != null) logo = javax.imageio.ImageIO.read(u); } catch (Exception e) { logo = null; } }
      return logo;
    }
    LogoButton() {
      setContentAreaFilled(false); setFocusPainted(false); setBorderPainted(false); setOpaque(false);
      setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)); setToolTipText(I18n.t("ui.notes.online"));
      getAccessibleContext().setAccessibleName(I18n.t("ui.notes.online"));
    }
    @Override public Dimension getPreferredSize() { return new Dimension(64, 30); }
    @Override protected void paintComponent(Graphics g0) {
      Graphics2D g = (Graphics2D) g0.create(); g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC); g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
      Color ink = new Color(0x2b2a33);
      Color b = !isEnabled() ? new Color(0xb8ad94) : getModel().isPressed() ? ink.brighter() : getModel().isRollover() ? new Color(0x45444f) : ink;
      g.setColor(b); g.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 10, 10);
      BufferedImage im = logo();
      if (im != null) {
        double k = Math.min((getWidth() - 12.0) / im.getWidth(), (getHeight() - 6.0) / im.getHeight());
        int w = (int) Math.round(im.getWidth() * k), h = (int) Math.round(im.getHeight() * k);
        g.drawImage(im, (getWidth() - w) / 2, (getHeight() - h) / 2, w, h, null);
      } else { g.setColor(new Color(0xf3ecd6)); g.setFont(getFont().deriveFont(Font.BOLD)); FontMetrics fm = g.getFontMetrics(); g.drawString("C&C.net", (getWidth() - fm.stringWidth("C&C.net")) / 2f, (getHeight() + fm.getAscent() - fm.getDescent()) / 2f); }
      g.dispose();
    }
  }

  private JPanel bottomBar;
  /** Connected and in the server's Main Room (#43, Mark 14 Nov 2026; core standards "Not in the Main Room"): a game
   *  started there is sent to no one, so Start is greyed for every kind of game, except Where: Online, which makes the
   *  game's own room. Set by the module. */
  public static java.util.function.BooleanSupplier inMainRoom = () -> false;
  /** Leaves the server (set by the module); the Main Room line's Disconnect. */
  public static Runnable onDisconnect;
  /** In the Main Room with Where not Online: said under the options, with Disconnect (Mark, 20 Nov 2026: he could not start a
   *  game against the computer, whose Where is Here only, and the reason was only in Start's hover). */
  final JPanel lobbyNote = new JPanel(new BorderLayout(6, 0));
  /** Start: a ready scenario, not browse-only, and not in the Main Room (greyed with the reason). */
  void updateStart() {
    if (browseOnly) { ccue.ui.FrontDoor.available(start, false, null); return; }
    boolean lobby = inMainRoom.getAsBoolean() && !ONLINE.equals(where());
    boolean ready = selected != null && selected.ready();
    ccue.ui.FrontDoor.available(start, ready && !lobby, null);
    start.setToolTipText(lobby ? I18n.t("ui.browser.mainRoom") : selected != null && !ready ? I18n.t("ui.browser.notReadyStart") : null);
    if (lobbyNote.isVisible() != lobby) { lobbyNote.setVisible(lobby); revalidate(); repaint(); }
  }
  { new javax.swing.Timer(700, e -> { if (isShowing()) { updateStart(); tournamentChoice(); if (slot() != null) applyLock(); } }).start(); }   // the schedules fetched once a day may arrive while the browser is open   // joining or leaving a room, or the server

  /** Browse only (the Guest Module, #20, Mark 14 Nov 2026; core standard "The Guest Module"): every scenario, its notes
   *  and map can be read, with no Start at all; Back returns to the start page. */
  boolean browseOnly;
  public void browseOnly(Runnable back) {
    browseOnly = true;
    ccue.ui.FrontDoor.available(start, false, null);
    for (JRadioButton r : whereButtons.values()) r.setEnabled(false);
    JButton b = new Flat(I18n.t("ui.guest.back"), INK, CREAM); b.setFont(b.getFont().deriveFont(Font.BOLD, 15f)); b.setPreferredSize(new Dimension(160, 48));
    b.addActionListener(e -> back.run());
    foot.remove(start); foot.add(b, BorderLayout.CENTER);   // core standard "The Guest Module": no Start at all
    if (playColumn != null) playColumn.setVisible(false);
    fairNote.setVisible(false);
    bottomBar.revalidate();
  }

  /** The picture of a scenario in the view chosen (GMT's sheet, never turned; or the VASSAL view, turned so the army
   *  being chosen is at the bottom, or the other way with the swap), with Terrain only if chosen; sets the probe the
   *  map's hover cards and tours read. The Guest: the map from commandsandcolors.net. */
  BufferedImage previewImage(Scenario s) {
    if (Edition.GUEST) {   // #20: the map from commandsandcolors.net, cached in the logs folder (Mark, 15 Nov 2026)
      preview.probe = null; preview.game = null; preview.shade = Collections.emptyList();
      BufferedImage c = previews.get("guest|" + s.code); if (c != null) return c;
      BufferedImage im = MapCache.get(s.code, BattleNotes.scenarioUrl(s), got -> { previews.put("guest|" + s.code, got); if (selected == s) preview.setImage(got); });
      if (im != null) previews.put("guest|" + s.code, im);
      return im;
    }
    JRadioButton top = sideButtons.get(TOP), bottom = sideButtons.get(BOTTOM);
    Side side = top != null && top.isSelected() ? Side.TOP : bottom != null && bottom.isSelected() ? Side.BOTTOM : null;
    boolean sheet = view == 1, flip = !sheet && ((side == Side.TOP) ^ swapView);
    Game pg = new Game(Scenario.parse(s.source)); previewGame = pg;
    Game shown = terrainOnly ? SetupSheet.bare(new Game(Scenario.parse(s.source))) : pg;
    preview.sheet = sheet; preview.game = shown;
    boolean tilt = !sheet && previewTilt;
    preview.probe = sheet ? SetupSheet.probe(pg, 1600) : BoardCanvas.probe(pg, 1600, flip, tilt);
    // team play: the hexes outside the chosen seat's sections shaded, on either view
    List<Board.Hex> shade = new ArrayList<>();
    if (side != null && s.cols >= 20 && playerCount() > 2 && seat.getSelectedIndex() >= 0 && !(playerCount() == 4 && ccaue.engine.Allies.spec(s) != null)) {   // four players: armies, not sections
      int n = playerCount(); char pos = Seats.positions(n).charAt(Math.min(seat.getSelectedIndex(), Seats.positions(n).length() - 1));
      String secs = Seats.held(n, pos).replace("O", "");
      if (!secs.isEmpty()) for (Board.Hex hx : pg.board.allHexes()) {
        boolean mine = false;
        for (Board.Flank f : pg.board.flanks(hx, side)) if (secs.indexOf("LCR".charAt(f.ordinal())) >= 0) mine = true;
        if (!mine) shade.add(hx);
      }
    }
    preview.shade = shade;
    String key = s.code + "|" + s.name + "|" + (sheet ? "sheet" : "vassal|" + flip + "|" + tilt) + "|" + terrainOnly;
    return previews.computeIfAbsent(key, k -> sheet ? SetupSheet.render(shown, 1600) : BoardCanvas.preview(shown, 1600, flip, null, null, tilt));
  }
  /** The preview tilted, as from the player's chair with the blocks standing up (Mark, 25 Nov 2026: "Can this be a board
   *  view option for the scenario viewer as well"; CCN UE's): the battlefield's own setting to begin with; the map's tilt
   *  button switches it. Not on GMT's setup sheet, which stays as printed. */
  boolean previewTilt = ViewOptions.on(ViewOptions.Opt.TILT);
  void toggleTilt() { previewTilt = !previewTilt; Magnifier.hide(); refreshPreview(); buttonsRepaint(); }
  void refreshPreview() { if (selected != null) { preview.replaceImage(previewImage(selected)); if (listOn) pieces.show(previewGame); } }

  static final class Item {
    final Scenario s; final String round; final Schedule t; final Schedule.Round r;
    /** Under Recently played: when it was last played ("today", "3 days ago"), at the row's end; else null. */
    final String when;
    Item(Scenario s) { this(s, null, null, null); }
    /** A scenario listed under a tournament, with its round ("Round 1", "Final"…). */
    Item(Scenario s, String round, Schedule t, Schedule.Round r) { this(s, round, t, r, null); }
    Item(Scenario s, String round, Schedule t, Schedule.Round r, String when) { this.s = s; this.round = round; this.t = t; this.r = r; this.when = when; }
    String shown() { return round == null ? name(s) : round + " · " + name(s); }
    @Override public String toString() { return (s.code.isEmpty() ? "" : shortCode(s.code) + " – ") + shown() + (s.date.isEmpty() ? "" : " (" + date(s) + ")") + (s.ready() ? "" : "  ⚠") + (when == null ? "" : " · " + when); }
  }

  /** The sections open in this session ("grouping|label"): none at its start (Mark, 18 Nov 2026). */
  static final Set<String> openSections = new HashSet<>();
  boolean rebuilding;
  void rebuild() {
    if (rebuilding) return;
    String q = search.getText().trim().toLowerCase(Locale.ROOT);
    DefaultMutableTreeNode root = new DefaultMutableTreeNode(I18n.t("ui.browser.scenarios"));
    Map<String, DefaultMutableTreeNode> groups = new LinkedHashMap<>();
    DefaultMutableTreeNode first = null, keep = null;
    List<Scenario> sorted = new ArrayList<>(all);
    int by = groupBy.getSelectedIndex();
    sorted.sort(Comparator.comparing((Scenario s) -> groupKey(s, by)).thenComparing(s -> by == 2 ? String.format("%06d", Scenarios.year(s) + 10000) : s.code));
    int shown = 0, ready = 0;
    for (Scenario s : all) if (s.ready()) ready++;
    // By tournament (core standard, Mark 30 Dec 2026: "not to mix the categories. Have twisties."): each tournament a
    // heading with a twisty, its rounds' battles in round order; opening at the player's current round
    boolean byTour = hasTournament() && by == ccue.ui.ScenarioGroups.BY_TOURNAMENT;
    boolean recentOn = byRecent() && anyRecent();
    DefaultMutableTreeNode opening = null;
    if (byTour) for (Schedule t : Tournaments.schedules()) {
      DefaultMutableTreeNode tn = null;
      Schedule.Round cr = tournBar.currentRound(t); String cur = cr == null ? null : cr.id;
      for (Schedule.Round r : t.rounds) {
        Scenario s = null; for (Scenario x : all) if (x.code.equals(r.scenario)) s = x;
        if (s == null || (!s.ready() && !notReadyToo.isSelected())) continue;
        String round = Tournaments.roundLabel(r.id);
        String hay = (round + " " + s.code + " " + s.name + " " + name(s) + " " + t.name + " " + t.id + " " + s.collection).toLowerCase(Locale.ROOT);
        if (!q.isEmpty() && !hay.contains(q)) continue;
        if (tn == null) { tn = new DefaultMutableTreeNode(tournBar.heading(t)); root.add(tn); }
        DefaultMutableTreeNode leaf = new DefaultMutableTreeNode(new Item(s, round, t, r));
        tn.add(leaf); shown++;
        if (first == null) first = leaf;
        if (tourItem != null && keep == null && tourItem.t.id.equals(t.id) && tourItem.r.id.equals(r.id)) keep = leaf;
        if (tourItem == null && opening == null && r.id.equals(cur)) opening = leaf;   // nothing chosen yet: open at the player's current round
      }
    }
    if (!byTour) tourItem = null;
    recentShown.clear();
    if (recentOn) {   // Recently played: the last 20 started, newest first, narrowed by the other filters, under one heading
      ccue.ui.RecentlyPlayed rp = recent; long now = System.currentTimeMillis();
      Map<String, Scenario> byCode = new HashMap<>(); for (Scenario s : all) byCode.putIfAbsent(s.code, s);
      DefaultMutableTreeNode rn = null;
      for (String code : rp.shown(c -> byCode.containsKey(c) && passes(byCode.get(c), q))) {
        Scenario s = byCode.get(code);
        if (rn == null) { rn = new DefaultMutableTreeNode(I18n.t("ui.recent.group")); root.add(rn); }
        DefaultMutableTreeNode leaf = new DefaultMutableTreeNode(new Item(s, null, null, null, ccue.ui.RecentlyPlayed.when(rp.lastPlayed(code), now, java.util.Locale.forLanguageTag(I18n.language()), java.time.ZoneId.systemDefault(), I18n::t)));
        rn.add(leaf); shown++; recentShown.add(code);
        if (first == null) first = leaf;
        if (selected != null && s.source.equals(selected.source)) keep = leaf;
      }
    }
    for (Scenario s : sorted) {
      if (byTour || recentOn) break;
      if (!passes(s, q)) continue;
      DefaultMutableTreeNode g = groups.computeIfAbsent(groupKey(s, by), k -> { DefaultMutableTreeNode n = new DefaultMutableTreeNode(groupLabel(k, by)); root.add(n); return n; });
      DefaultMutableTreeNode leaf = new DefaultMutableTreeNode(new Item(s));
      g.add(leaf); shown++;
      if (first == null) first = leaf;
      if (selected != null && s.source.equals(selected.source)) keep = leaf;
    }
    count.setText(I18n.t("ui.browser.count", shown, ready, all.size()));
    tree.setModel(new DefaultTreeModel(root));
    // every section closed at the start of a session; those the player opens stay open while it lasts; a search or a
    // rule filter opens them all
    boolean openAll = !q.isEmpty() || !ruleFilter.isEmpty();
    rebuilding = true;
    try {
      for (int i = 0; i < root.getChildCount(); i++) { DefaultMutableTreeNode gn = (DefaultMutableTreeNode) root.getChildAt(i); if (openAll || openSections.contains(by + "|" + gn.getUserObject())) tree.expandPath(new TreePath(gn.getPath())); }
      DefaultMutableTreeNode pick = keep != null ? keep : opening != null ? opening : first;
      if (pick != null) { tree.setExpandsSelectedPaths(keep != null || opening != null); tree.setSelectionPath(new TreePath(pick.getPath())); tree.setExpandsSelectedPaths(true); if (pick == first) tree.scrollRowToVisible(0); else tree.scrollPathToVisible(new TreePath(pick.getPath())); }
    } finally { rebuilding = false; }
    DefaultMutableTreeNode pick = keep != null ? keep : opening != null ? opening : first;
    if (pick != null) { Item pi = (Item) pick.getUserObject(); Scenario s = pi.s; boolean tc = (pi.t == null ? null : pi) != tourItem; tourItem = pi.t == null ? null : pi; if (s != selected || previewGame == null || tc) select(s); }
    else { selected = null; previewGame = null; preview.setImage(null); heading.setText(""); sideCards.removeAll(); details.setText("<html><body>" + I18n.t("ui.browser.noMatch") + "</body></html>"); showBox(null); start.setEnabled(false); }
  }

  /** Whether a scenario passes the browser's filters other than Group by (shown, community, format, length, balance,
   *  rules, search q in lower case). */
  boolean passes(Scenario s, String q) {
    if (!s.ready() && !notReadyToo.isSelected()) return false;
    if (!communityToo.isSelected() && designer(s) != null) return false;
    if (formatFilter.getSelectedIndex() > 0 && format(s) != formatFilter.getSelectedIndex()) return false;
    if (lengthFilter.getSelectedIndex() > 0 && length(s) != lengthFilter.getSelectedIndex()) return false;
    if (balanceFilter.getSelectedIndex() > 0 && Ccnet.band(s.code).ordinal() != balanceFilter.getSelectedIndex() - 1) return false;
    if (!RuleTypes.matches(s, ruleFilter)) return false;
    String hay = (s.code + " " + s.name + " " + name(s) + " " + s.date + " " + s.commander.values() + " " + s.collection + " " + s.sideName.values() + " " + String.join(" ", s.specialRules)).toLowerCase(Locale.ROOT);
    return q.isEmpty() || hay.contains(q);
  }
  /** The code as the list shows it, CCN UE's style "MF16 – Chaeronea (338 BC)" (Mark, 18 Nov 2026): the file code's
   *  first part ("MF16_EPIC_Chaeronea" is MF16). */
  static String shortCode(String code) { int u = code.indexOf('_'); return u > 0 ? code.substring(0, u) : code; }
  /** A community scenario's designer, "Matteo Finotto (MF)", from its collection ("Community scenarios
   *  (commandsandcolors.net): Matteo Finotto (MF)", or the Epic collection "..., Matteo Finotto (MF)"); null for a GMT
   *  box or magazine. */
  static String designer(Scenario s) {
    String c = s.collection;
    if (!c.toLowerCase(Locale.ROOT).contains("community")) return null;
    if (!s.designer.isEmpty()) return s.designer;
    int i = Math.max(c.lastIndexOf("): "), c.lastIndexOf("), "));
    return i >= 0 ? c.substring(i + 3).trim() : c;
  }
  /** Sort/group key for a scenario under the chosen grouping. */
  static String groupKey(Scenario s, int by) {
    switch (by) {
      case 1: { List<String> a = new ArrayList<>(); for (Side sd : Side.values()) a.add(army(s, sd)); Collections.sort(a); return String.join(I18n.t("ui.browser.versus"), a); }
      case 2: { int y = Scenarios.year(s); return y == 0 ? "~" : String.format("%06d", (y + 10000) / 100 * 100) ; }
      default: { if (ccaue.engine.ScenarioWriter.saved(s)) return "4" + I18n.t("ui.browser.myScenarios");   // the player's own (Save scenario), last
        String d = designer(s); return d != null ? "3" + d : collectionOrder(s.collection) + s.collection; }   // community scenarios by designer (Mark, 18 Nov 2026), as CCN UE
    }
  }
  /** GMT boxes first (base game, expansions in order, magazines), then the community collections by designer. */
  static String collectionOrder(String c) {
    if (c.startsWith("Base")) return "0";
    if (c.startsWith("Expansion")) return "1";
    if (c.startsWith("Community")) return "3";
    return "2";
  }
  /** A GMT collection's name in the chosen language (ui.collection.<name as a slug>); community collections, named
   *  for their designers, and any collection without a key stay as written. */
  static String collectionName(String c) {
    if (c == null) return "";
    String key = "ui.collection." + c.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_").replaceAll("^_|_$", "");
    return I18n.has(key) ? I18n.t(key) : c;
  }

  static String groupLabel(String k, int by) {
    if (by == 0) return k.startsWith("3") ? "✎ " + k.substring(1) : collectionName(k.substring(1));   // a designer's section, marked as CCN UE marks them
    if (by == 2) { if (k.equals("~")) return I18n.t("ui.browser.other"); int c0 = Integer.parseInt(k) - 10000; return I18n.t("ui.browser.century", c0 < 0 ? Scenarios.yearText(c0) + " – " + Scenarios.yearText(c0 + 99) : Scenarios.yearText(Math.max(1, c0)) + " – " + Scenarios.yearText(c0 + 99)); }
    return k;
  }


  /** The scenario page button's address: a tournament round's own page, else the battle's page (core Round.page). */
  String pageUrl() {
    if (tourItem != null && tourItem.r.page != null) return tourItem.r.page;
    return selected == null ? null : BattleNotes.scenarioUrl(selected);
  }
  /** The middle column's split (map above, armies and details below) and how many lines the details' first facts take. */
  JSplitPane mapSplit; int factLines = 3;
  void fitMapSplit() { if (mapSplit != null) ccue.ui.BrowserMapFit.fit(mapSplit); }

  void select(Scenario s) {
    if (tourStep >= 0 && s != selected) tour(-1);
    boolean changed = s != selected;
    selected = s; soloEnable(); seatsEnable(); optionalEnable(); if (!whereButtons.isEmpty()) whereEnable();
    if (teamRow != null) { boolean t = mode == Mode.TWO && s.cols >= 20; if (teamRow.isVisible() != t) { teamRow.setVisible(t); revalidate(); } }
    updateStart(); fairNoteView();
    ccue.ui.FrontDoor.available(online, pageUrl() != null, null);
    tournBar.show(tourItem == null ? null : tourItem.t, tourItem == null ? null : tourItem.r, s.code, tourItem == null ? null : tourItem.round);
    applyLock();
    for (Map.Entry<String, JRadioButton> e : sideButtons.entrySet()) e.getValue().setText(sideText(e.getKey(), s));
    if (changed) swapView = false;   // each scenario opens on the chosen army's view
    preview.setImage(previewImage(s)); SwingUtilities.invokeLater(this::fitMapSplit);
    if (listOn) pieces.show(previewGame);
    if (ccue.ui.BattlefieldWindow.isOpen()) battleWindow();
    tour(-1);   // the tour buttons as the scenario has them (no Leaders tour without Leaders)
    // the heading: name, date; then the box or designer, the code, Official or Community
    String d = designer(s);
    heading.setText("<html><span style='font-size:16pt'><b>" + BattleNotes.esc(name(s)) + "</b></span>" + (s.date.isEmpty() ? "" : " &nbsp;<span style='font-size:12pt'>" + BattleNotes.esc(date(s)) + "</span>")
        + "<br><span style='color:#6b5a37'>" + BattleNotes.esc(d != null ? d : collectionName(s.collection)) + " · " + BattleNotes.esc(shortCode(s.code)) + " · " + I18n.t(d != null ? "ui.browser.community" : "ui.browser.official") + "</span></html>");
    showSides(s);
    StringBuilder sb = new StringBuilder();
    if (tourItem != null && tourItem.s == s) sb.append(tournBar.panelHtml());   // This round: the player's step, game and opponent
    if (!s.ready()) {
      sb.append("<p style='color:#a01010'><b>").append(I18n.t("ui.notes.notReady")).append("</b></p><ul>");
      for (String p : s.problems) sb.append("<li>").append(BattleNotes.esc(p)).append("</li>");
      sb.append("</ul>");
    }
    sb.append("<b>").append(I18n.t("ui.notes.victory")).append(":</b> ").append(I18n.t("ui.notes.banners", s.banners));
    factLines = 1 + (Ccnet.present() ? 1 + (Ccnet.games(s.code) > 0 ? 2 : 0) : 0);   // the figures' line often takes two
    if (Ccnet.present()) {   // how even it plays, by the site's games (as CCN)
      Ccnet.Band band = Ccnet.band(s.code); String bn = I18n.t("ui.browser.bal." + (band == Ccnet.Band.INDETERMINATE ? "unknown" : band.name().toLowerCase(Locale.ROOT)), Ccnet.MIN_GAMES);
      int games = Ccnet.games(s.code); String[] r = Ccnet.row(s.code);   // games played there and each side's wins (as Medieval)
      if (games > 0) sb.append("<br><font color='#5a4a2a'>").append(BattleNotes.esc(I18n.t("ui.browser.ccnStats", games, army(s, Side.TOP), Ccnet.num(r, 4), army(s, Side.BOTTOM), Ccnet.num(r, 5)))).append("</font>");
      sb.append("<br>").append(BattleNotes.esc(I18n.t("ui.browser.balLine", bn)));
    }
    if (!s.specialRules.isEmpty()) {
      sb.append("<p><b>").append(I18n.t("ui.notes.specialRules")).append("</b></p><ul style='margin-left:16px'>");
      for (int i = 0; i < s.specialRules.size(); i++) sb.append("<li>").append(BattleNotes.esc(I18n.text().scenarioPart(s, "rule." + (i + 1)))).append("</li>");
      sb.append("</ul>");
      Set<String> types = RuleTypes.of(s);
      if (!types.isEmpty()) {   // the scenario's special rule types, as the filter names them
        List<String> names = new ArrayList<>(); for (String k : types) names.add(RuleTypes.label(k));
        sb.append("<p style='color:#6b5a37'><i>").append(I18n.t("ui.browser.ruleTypes", BattleNotes.esc(String.join(" · ", names)))).append("</i></p>");
      }
    }
    String hist = Edition.GUEST ? "" : Scenarios.notes(s.code).trim();   // the historical background (as CCN UE)
    if (!hist.isEmpty()) {
      sb.append("<p><b>").append(I18n.t("ui.notes.history")).append("</b></p>");
      for (String p : hist.split("\n\\s*\n")) sb.append("<p>").append(BattleNotes.esc(p.trim()).replace("\n", "<br>")).append("</p>");
    }
    details.setText("<html><body style='font-family:sans-serif'>" + sb + "</body></html>"); details.setCaretPosition(0);
    showBox(s);
    revalidate(); repaint();
  }
  /** The two armies as cards under the battlefield (as CCN UE): army, commander, Command cards, who moves first, units. */
  void showSides(Scenario s) {
    sideCards.removeAll();
    for (Side sd : new Side[] { Side.TOP, Side.BOTTOM }) {
      Color c0 = BoardCanvas.colour(s.colour.get(sd));
      JPanel card = new Rounded(new BorderLayout(), PAPER, LINE, 10);
      card.setBorder(new CompoundBorder(new MatteBorder(4, 0, 0, 0, c0 == null ? BROWN : c0), new EmptyBorder(6, 10, 7, 10)));
      StringBuilder b = new StringBuilder("<html><b>").append(I18n.t("ui.notes.army", BattleNotes.esc(army(s, sd)))).append("</b><span style='color:#3a3124'>");
      String cmd = s.commander.get(sd);
      if (cmd != null && !cmd.isEmpty() && !cmd.equalsIgnoreCase("unknown")) b.append("<br>• ").append(I18n.t("ui.notes.commander", BattleNotes.esc(cmd.replace('_', ' '))));
      b.append("<br>• ").append(I18n.t("ui.notes.cards", s.cards.getOrDefault(sd, 0)));
      int units = 0; for (Scenario.UnitDef u : s.units) if (u.side == sd) units++;
      if (Edition.GUEST) { java.util.regex.Matcher um = java.util.regex.Pattern.compile("(?m)^#units " + sd.name() + " (\\d+)").matcher(s.source); if (um.find()) units = Integer.parseInt(um.group(1)); }   // #20: the browse catalogue's count
      if (units > 0) b.append("<br>• ").append(I18n.t("ui.browser.unitsCount", units));
      if (s.first == sd) b.append("<br>• <b>").append(I18n.t("ui.notes.moveFirst")).append("</b>");
      card.add(TextFit.wrapLabel(b.append("</span></html>").toString())); sideCards.add(card);   // every line shown, the card as tall as it needs (core "Wrap, never truncate")
    }
    sideCards.revalidate(); sideCards.repaint();
  }
  /** The GMT box a scenario comes from (its cover opens its GMT page) and the other boxes it needs; nothing for
   *  community scenarios and magazines. */
  void showBox(Scenario s) {
    boxPanel.removeAll();
    Boxes.Box b = s == null ? null : Boxes.of(s);
    if (b != null) {
      JPanel in = new JPanel(new BorderLayout(0, 4)); in.setOpaque(false);
      in.add(Boxes.coverLabel(b, 110), BorderLayout.NORTH);
      StringBuilder t = new StringBuilder("<html><div style='width:100px'><font size=2>").append(I18n.t("ui.box.from", b.title()));
      List<Boxes.Box> need = b.needs();
      if (!need.isEmpty()) { t.append("<br>").append(I18n.t("ui.box.needs")); for (Boxes.Box x : need) t.append("<br>• ").append(x.title()); }
      if (b.id.equals("exp5")) t.append("<br>• ").append(I18n.t("ui.box.secondMap"));   // GMT: Epic needs a second mounted map
      in.add(new JLabel(t.append("</font></div></html>").toString()), BorderLayout.CENTER);
      boxPanel.add(in, BorderLayout.NORTH);
    }
    boxPanel.revalidate(); boxPanel.repaint();
  }
  /** The module tutorial: the search box typed in, or cleared. */
  void searchSignal() { ccue.ui.Coach.signal(search.getText().trim().isEmpty() ? "browser.searchClear" : "browser.search"); }
}
