// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;
import ccue.show.Clock;
import ccue.ui.Magnifier;
import ccue.ui.Pointer;
import ccue.engine.Side;
import ccue.engine.Msg;

import ccaue.engine.*;
import ccaue.engine.Action;
import ccaue.engine.Decision.Kind;
import ccaue.engine.Types.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.util.*;
import java.util.List;
import javax.swing.*;
import javax.swing.border.*;
import javax.swing.text.*;

/**
 * Whole-screen layout (the CCN UE layout; a 13-inch laptop at 1440 × 810 is the benchmark): one strip for both sides
 * (army, commander, Victory Banners; the side deciding gets the larger part), a prompt bar with the current choice and
 * its buttons, the battlefield at a fixed position, the hand down the left, and a right column with the card table
 * (card in play, deck, discards, the I Am Spartacus / Rally dice), the battle log and the Undo / Player Aids /
 * Battle notes / More… buttons.
 */
public final class GamePanel extends JPanel {
  final Controller c;
  final BoardCanvas board;
  final StatusBar leftBar = new StatusBar(), rightBar = new StatusBar();
  { rightBar.mirror = true; }   // the right-hand bar mirrors the left: emblem at the outer edge
  final JPanel prompt = new JPanel(new BorderLayout(8, 0)) {
    // the gold edge while the game waits for this screen's answer (core v0.112.0 PromptAttention; Mark, 22 Dec 2026)
    @Override public void paint(Graphics g) { super.paint(g); if (attention != null) attention.paint(g); }
  };
  /** The prompt strip's gold edge while the game waits for this screen's answer (core standard "The game's question is hard
   *  to miss"; Mark, 22 Dec 2026, vassal-module-issues #158). Painted only: the strip never changes size. */
  final ccue.ui.PromptAttention attention = new ccue.ui.PromptAttention(prompt, "CCA");
  /** The questions the gold edge is for: the game stops for an answer the player was not already on with (an attack on his
   *  unit, battle back, flags and retreats, evading, a Leader check, Momentum Advance, a bonus attack, a rampage's next
   *  target, fire or close; and a card to play when the turn has come over from the other player). */
  static final java.util.EnumSet<Kind> ASK_KINDS = java.util.EnumSet.of(Kind.RESPOND, Kind.BATTLE_BACK, Kind.IGNORE_FLAGS,
      Kind.RETREAT, Kind.EVADE, Kind.LEADER_RETREAT, Kind.LEADER_CHECK, Kind.ADVANCE, Kind.BONUS_ATTACK, Kind.RAMPAGE_ORDER,
      Kind.FIRE_OR_CLOSE, Kind.CARD_AS);
  /** Stepping through the computer's turn (core BotStepBar), or null. */
  ccue.ui.BotStepBar botBar;
  /** The side bars with the hand band under them (band layouts), below the prompt strip. */
  final JPanel sidesBand = new JPanel(new BorderLayout());
  final JLabel promptText = new JLabel();
  final JPanel promptButtons = new JPanel(new FlowLayout(FlowLayout.LEFT, ccue.ui.PromptKit.GAP, 0));
  final JPanel promptRow = new JPanel(new BorderLayout(ccue.ui.PromptKit.GAP, 0));
  /** Answer buttons on the left (core standard "Answer buttons on the left or right", v0.140.0; CCN, Mark 22 Dec 2026: "a
   *  left hand mode that reverses the order to put the buttons from the left"): the answers first, the way on first, then
   *  the tag and the question. A module setting; right by default. */
  static volatile boolean answersLeft;
  static final java.util.Set<GamePanel> LIVE = java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());
  public static void setAnswersLeft(boolean left) {
    if (answersLeft == left) return;
    answersLeft = left;
    SwingUtilities.invokeLater(() -> { for (GamePanel p : new ArrayList<>(LIVE)) { p.placeAnswers(); if (p.c.game() != null) p.refresh(); } });
  }
  /** The strip's order for the side chosen: tag, card, question, answers; or answers, tag, card, question. */
  void placeAnswers() {
    promptRow.removeAll(); promptWords.removeAll();
    promptWords.add(promptTag); promptWords.add(promptCard); promptWords.add(promptText); promptWords.add(promptExtras);
    // the answers in fixed places at the strip's end (core standard "Fixed buttons"; Mark, 30 Dec 2026: "a button does not
    // alter it's position between presses"), the words beside them
    promptRow.add(promptWords, BorderLayout.CENTER);
    promptRow.add(fixed, answersLeft ? BorderLayout.WEST : BorderLayout.EAST); fixed.setBorder(null);
    fixed.begin("none", answersLeft).done(); fixedRun = null;
    promptRow.revalidate(); promptRow.repaint();
  }
  /** The strip's answers in their fixed places (core FixedButtons). */
  public final ccue.ui.FixedButtons fixed = new ccue.ui.FixedButtons();
  /** The tag, card, sentence and any tick box, ahead of the answers. */
  final JPanel promptWords = new JPanel(new FlowLayout(FlowLayout.LEFT, ccue.ui.PromptKit.GAP, 0));
  /** What is not an answer (the tours' "no tours" tick box), after the sentence. */
  final JPanel promptExtras = new JPanel(new FlowLayout(FlowLayout.LEFT, ccue.ui.PromptKit.GAP, 0));
  static final String PLACE = "ccaue.place";
  /** A tour's button with its place's name. */
  static JButton placed(JButton b, String id) { b.putClientProperty(PLACE, id); return b; }
  /** The run of questions the strip shows now, and each place's width when the run began. */
  private String fixedRun;
  /** The answers shown now, in the strip (tests, keys). */
  public List<JButton> answers() {
    List<JButton> out = new ArrayList<>();
    for (Component x : fixed.getComponents()) if (x instanceof JButton && !(x.getName() != null && x.getName().startsWith("fixed:"))) out.add((JButton) x);
    for (Component x : promptButtons.getComponents()) if (x instanceof JButton) out.add((JButton) x);
    if (bubbleHex != null) for (Component x : held.buttons.getComponents()) if (x instanceof JButton && x.isEnabled()) out.add((JButton) x);
    return out;
  }
  /** The run's name: a tour, or one kind of question for one side at this screen. */
  String runName() {
    Game g = c.game(); Decision d = g == null ? null : g.decision();
    if (tourStep >= 0) return "tour";
    if (g == null) return "none";
    if (g.historySize() == 0) return "setout";
    if (flashText != null) return "flash";
    return d == null ? "none" : "q:" + d.kind + ":" + d.side + ":" + c.canActOn(d);
  }
  /** Moves the answers from the staging row into their fixed places. Within a tour the places are Back, Next and the way
   *  out; within a run of one kind of question each answer keeps the place it had, an answer no longer offered stays
   *  greyed in its place; a new answer, or one wider than its place, lays the run out afresh. */
  void fixButtons() {
    List<JButton> bs = new ArrayList<>(); List<Component> rest = new ArrayList<>();
    for (Component x : promptButtons.getComponents()) if (x instanceof JButton) bs.add((JButton) x); else rest.add(x);
    promptButtons.removeAll(); promptExtras.removeAll();
    for (Component x : rest) promptExtras.add(x);
    String run = runName();
    // no answers: the run's places stay, greyed, while the same question lasts; the bubble beside the unit holds them, or
    // another question: the strip is cleared
    if (bs.isEmpty() && !"tour".equals(run)) {
      if (run.equals(fixedRun) && bubbleHex == null) fixed.begin(fixed.dialogue(), answersLeft).done();
      else { fixed.begin("none", answersLeft).done(); fixedRun = null; }
      return;
    }
    List<JButton> rightHanded = ccue.ui.ChoiceBubble.answerOrder(bs, answersLeft);   // stepTag ordered them for the hand chosen
    if ("tour".equals(run)) {
      fixed.begin("tour", answersLeft).place("back", I18n.t("ui.panel.tourBack")).place("next", I18n.t("ui.panel.tourNext"))
          .place("end", I18n.t("ui.panel.startGame"), I18n.t("ui.panel.tourEnd"));
      for (JButton b : bs) { Object id = b.getClientProperty(PLACE); if (id != null) fixed.put((String) id, b); }
      fixed.done(); fixedRun = run; return;
    }
    // a run of one question: each answer keyed by its words without counts (core FixedButtons.answers, v0.176.0, taken
    // from this module's 0.1.359): an answer no longer offered stays greyed in its place, a new one joins at the far side
    fixed.answers(run, answersLeft, rightHanded).done(); fixedRun = run;
  }
  /** YOUR MOVE / YOUR CHOICE / WAITING, or the side's name when one screen holds both sides (core standard "The step tag"). */
  final ccue.ui.PromptKit.Tag promptTag = new ccue.ui.PromptKit.Tag();
  /** The card activated, shown small ahead of the guidance (core standard "Card activation"). */
  final JLabel promptCard = new JLabel();
  public final HandBar hand = new HandBar();
  /** A side whose hand was asked for by clicking its army in the strip (until the turn changes), or null. */
  Side pinnedHand; int pinnedTurn;
  final CardTable table = new CardTable();
  /** The battle log always wraps to the column's width (a wide turn bar must not push out a sideways scroll bar). */
  final JTextPane log = new JTextPane() { @Override public boolean getScrollableTracksViewportWidth() { return true; } };
  int logShown = 0;
  int turnSeen = -1;
  Card selectedCard;
  /** Epic, cards first (Mark, 22 Nov 2026): the cards chosen to play, in order, each with its play, {hand place, Card,
   *  play}; "Play selected" plays them and the player carries on, "Play all and finish" plays them and ends the card phase. */
  final List<Object[]> staged = new ArrayList<>();
  /** Which copy in the hand is lifted (a hand may hold two of the same card). */
  int selectedAt = -1;
  /** Counter Attack in Epic (Mark, 21 Nov 2026): the opponent's card it copies, by its place in Epic.lastIssues (null: not
   *  chosen), and whether the player is choosing it now (the cards it may copy shown by their pictures, with Cancel). */
  Integer counterPick; boolean counterChoosing;
  int tourStep = -1; boolean tourShown, wasSetOut;
  final JButton sideButton = new ccue.ui.ReadableButton(I18n.t("ui.panel.changeSide"));
  /** Undo and Redo (core UndoRedo, CCN's buttons and keys; Mark, 19 Nov 2026). Made with the tool strip. */
  ccue.ui.UndoRedo undoRedo; JButton undo, redo;
  /** Reset, beside Undo (Back): this phase's steps, or the previous phase's when this one has just begun (core
   *  standards "Back and Reset"; Mark, 3 Dec 2026). */
  final JButton reset = new ccue.ui.ReadableButton(I18n.t("ui.reset.name"));
  java.awt.KeyEventDispatcher undoKeys;
  /** Turn the battlefield by hand: observers only; players always see their own side at the bottom (solo: the side to play). */
  final JButton flip = new ccue.ui.ReadableButton(I18n.t("ui.panel.flip"));
  /** More… items kept as buttons so that refresh() can show, hide and grey them by role (#30). */
  final JButton banner = new ccue.ui.ReadableButton(I18n.t("ui.panel.overrideBanners")), concede = new ccue.ui.ReadableButton(I18n.t("ui.panel.concede"));
  String flashText; long flashUntil;
  int fsRolledAt = -1; boolean fsPlay;

  static final Color PARCH = new Color(0xf3ecd6), DARK = new Color(0x2b2a33), GOLD = new Color(0xd9a520);
  /** Width of the card table and log column. */
  static final int EAST_W = 232;

  public GamePanel(Controller c) {
    super(new BorderLayout());
    this.c = c;
    board = new BoardCanvas(this, c);
    // the pointer goes by the battlefield (Pointer.java, from CCN UE)
    Pointer.board = new Pointer.Board() {
      public JComponent component() { return board; }
      public double[] toFraction(Point p) { return board.toBoardFraction(p); }
      public Point fromFraction(double fx, double fy) { return board.fromBoardFraction(fx, fy); }
    };
    ccue.engine.RulesNote.prefix = I18n.t("ui.rulesNote.prefix");   // core rules notes in the game's words (v0.65.0)
    Pointer.mainPanel = GamePanel.class; Pointer.ownPackages = new String[] { "ccaue.ui.", "ccue.ui." };
    Pointer.onToggle = on -> note(I18n.t(on ? "ui.pointer.on" : "ui.pointer.off"));
    // each player's pointer in their own colour (core v0.32.0; Mark, 21 Nov 2026): their side's colour varied by seat
    Pointer.colourOf = who -> {
      if (who == null) return null;
      for (java.util.Map.Entry<String, String> e : c.seatHolders().entrySet()) if (who.equals(e.getValue())) {
        String base = ScenarioBrowser.baseOf(e.getKey());
        return board.seatColour(ScenarioBrowser.TOP.equals(base) ? Side.TOP : Side.BOTTOM, ScenarioBrowser.seatOf(e.getKey()));
      }
      return null;
    };
    // the hand reaches in from the player's own edge (core v0.64.0): their side drawn at the top of this screen's view
    Pointer.fromTop = who -> {
      if (who == null) return false;
      for (java.util.Map.Entry<String, String> e : c.seatHolders().entrySet()) if (who.equals(e.getValue())) {
        boolean top = ScenarioBrowser.TOP.equals(ScenarioBrowser.baseOf(e.getKey()));
        return top != board.flipped;
      }
      return false;
    };
    Pointer.onPointing = (who, kind) -> SwingUtilities.invokeLater(() -> { if (c.game() != null) refreshPrompt(); });
    setBackground(DARK);

    promptText.setFont(new Font("SansSerif", Font.BOLD, 15)); promptText.setForeground(new Color(0x2a1d0a));
    prompt.setBackground(PARCH); promptButtons.setOpaque(false);
    prompt.setBorder(new CompoundBorder(new MatteBorder(0, 0, 2, 0, new Color(0x8c7a52)), new EmptyBorder(5, 12, 5, 8)));
    // the tag and sentence, then the answers in fixed places at the strip's end (core standards "Prompt buttons", "Fixed buttons")
    promptRow.setOpaque(false); promptWords.setOpaque(false); promptExtras.setOpaque(false);
    placeAnswers();
    prompt.add(promptRow, BorderLayout.CENTER);
    board.afterPaint = this::positionBubble;
    LIVE.add(this);
    if (c.botSteps() != null) { botBar = new ccue.ui.BotStepBar(ccue.seat.BotSteps.SHARED, c.botSteps()); prompt.add(botBar, BorderLayout.SOUTH); }   // Pause, Next move, Auto (core v0.82.0)
    prompt.addComponentListener(new ComponentAdapter() {   // re-wrap when the window width changes
      int w = -1;
      @Override public void componentResized(ComponentEvent e) { if (prompt.getWidth() != w) { w = prompt.getWidth(); if (c.game() != null) SwingUtilities.invokeLater(() -> refreshPrompt()); } }
    });

    // both sides share one strip above the battlefield, half each: the side deciding is outlined in gold, the other dims.
    // The strip's height never changes, so the battlefield does not move or rescale between turns.
    JPanel sides = new JPanel(null) {
      @Override public void doLayout() {
        int w = getWidth(), h = getHeight();
        double share = 0.5;   // half the strip each, whoever is deciding (Mark, 27 Nov 2026)
        int a = (int) Math.round(w * share);
        leftBar.setBounds(0, 0, a, h); rightBar.setBounds(a, 0, w - a, h);
      }
      @Override public Dimension getPreferredSize() { return new Dimension(800, StatusBar.H); }
    };
    sides.add(leftBar); sides.add(rightBar);
    sidesPanel = sides;
    // the prompt strip above the two side bars (core standard, Mark 30 Dec 2026: "5- above for sure")
    JPanel north = new JPanel(new BorderLayout()); north.add(prompt, BorderLayout.NORTH); north.add(sides, BorderLayout.CENTER);
    JPanel centre = new JPanel(new BorderLayout()); centre.add(north, BorderLayout.NORTH); centre.add(board, BorderLayout.CENTER);

    log.setEditable(false); log.setBackground(PARCH); log.setFont(new Font("Serif", Font.PLAIN, 13));
    JScrollPane ls = new JScrollPane(log); ls.setName("cca.battleLog");   /* Start here hints sit over its lower part */ ls.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER); ls.setBorder(new LineBorder(new Color(0x8c7a52)));
    logBox.add(logHeader(), BorderLayout.NORTH); logBox.add(ls, BorderLayout.CENTER); logBox.setBackground(PARCH);
    logBox.setPreferredSize(new Dimension(EAST_W - 10, 160));
    eastTop.setBackground(DARK);
    east.setBackground(DARK);
    logDock.setBackground(DARK); logDock.add(logBox, BorderLayout.CENTER);
    tools = toolStrip();
    east.setPreferredSize(new Dimension(EAST_W, 600));
    band.setBackground(DARK); band.setPreferredSize(new Dimension(800, BAND_H));
    bandRight.setBackground(DARK);
    this.north = north; this.centre = centre;
    centreSlot.setBackground(DARK); centreSlot.add(centre, BorderLayout.CENTER);

    // the hand column and the card table / log are on draggable dividers with collapse arrows
    hand.setMinimumSize(new Dimension(0, 0)); east.setMinimumSize(new Dimension(0, 0)); centre.setMinimumSize(new Dimension(200, 200)); centreSlot.setMinimumSize(new Dimension(200, 200));
    right = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT);
    right.setResizeWeight(1.0); right.setOneTouchExpandable(true); right.setContinuousLayout(true); right.setBorder(null); right.setDividerSize(9);
    left = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT);
    left.setResizeWeight(0.0); left.setOneTouchExpandable(true); left.setContinuousLayout(true); left.setBorder(null); left.setDividerSize(9);
    // the hand column's width as Napoleonics (core CardSizes, Mark 30 Dec 2026): the width last dragged to on this computer
    // (kept with the screen layouts), else 9% of the window's height, never under one sideways card
    left.addPropertyChangeListener(JSplitPane.DIVIDER_LOCATION_PROPERTY, e -> {
      if (placingHand || hand.getParent() != left) return;
      int w = left.getDividerLocation();
      if (w >= 40) handLayoutPrefs().putInt("colW", Math.max(HandBar.W, w));
    });
    left.addComponentListener(new java.awt.event.ComponentAdapter() {   // first layout: the starting width from the window's height
      boolean sized;
      @Override public void componentResized(java.awt.event.ComponentEvent e) { if (!sized && left.getHeight() >= 300 && hand.getParent() == left) { sized = true; placeColumn(); } }
    });
    right.addComponentListener(new ComponentAdapter() {   // the side panel at its natural width when it (re)appears
      @Override public void componentResized(ComponentEvent e) { if (!eastPlaced && right.getWidth() > 400) { eastPlaced = true; right.setDividerLocation(right.getWidth() - right.getDividerSize() - EAST_W); } }
    });
    placeHands();
    // Held weakly: the options' listener list and Swing's timer queue are static, so a strong hold kept every panel ever
    // made (and its board picture) for the session; a new game, or a soak of 648 scenarios, ran out of memory.
    java.lang.ref.WeakReference<GamePanel> me = new java.lang.ref.WeakReference<>(this);
    ViewOptions.addListener(() -> { GamePanel p = me.get(); if (p != null) SwingUtilities.invokeLater(p::refresh); });
    weakTimer(me, 1000, GamePanel::clockTick);   // the clocks tick
    weakTimer(me, 400, GamePanel::flashTick);
  }
  static void weakTimer(java.lang.ref.WeakReference<GamePanel> me, int ms, java.util.function.Consumer<GamePanel> tick) {
    javax.swing.Timer t = new javax.swing.Timer(ms, null);
    t.addActionListener(e -> { GamePanel p = me.get(); if (p == null) t.stop(); else tick.accept(p); });
    t.start();
  }
  void clockTick() { if (c.game() != null && c.clockText(Side.TOP) != null) { c.afterClockTick(); leftBar.repaint(); rightBar.repaint(); } }
  void flashTick() { if (flashText != null && System.currentTimeMillis() > flashUntil) { flashText = null; if (c.game() != null) refreshPrompt(); } }

  JPanel toolStrip() {
    // three rows of two, so each label has half the column (review 29 Dec 2026: Reset was cut to "R…" as the third of
    // a cell; "Zurücksetzen", "Réinitialiser" need the room too)
    JPanel p = new JPanel(new GridLayout(3, 2, 4, 4)); p.setBackground(DARK); p.setBorder(new EmptyBorder(6, 6, 6, 6));
    JButton tour = new ccue.ui.ReadableButton(I18n.t("ui.panel.tour")); tour.addActionListener(e -> startTour());
    JButton notes = new ccue.ui.ReadableButton(I18n.t("ui.panel.battleNotes")); notes.addActionListener(e -> BattleNotes.show(this, c.game()));
    JButton aids = new ccue.ui.ReadableButton(I18n.t("ui.panel.playerAids")); aids.addActionListener(e -> PlayerAids.show(this));
    sideButton.addActionListener(e -> { c.changeSide(); refresh(); });
    undoRedo = new ccue.ui.UndoRedo(new ccue.ui.UndoRedo.Host() {
      public boolean canUndo() { return c.canUndo(); }
      public String undoWhyNot() { return c.undoWhyNot(); }
      public void requestUndo() { c.requestUndo(); }
      public boolean canRedo() { return c.canRedo(); }
      public int redoSteps() { return c.redoSteps(); }
      public void requestRedo() { c.requestRedo(); }
    }, I18n::t);
    undo = undoRedo.undo; redo = undoRedo.redo;
    // Undo, Redo and F8 from any of the module's windows (core UndoRedo.keys)
    undoKeys = undoRedo.keys(this, () -> c.game() == null || c.game().historySize() == 0 || tourStep >= 0 || (handOver != null && handOver.covered()), w -> ccue.ui.BattlefieldWindow.isActive() || w instanceof JDialog && ((JDialog) w).getOwner() == SwingUtilities.getWindowAncestor(this) && !((JDialog) w).isModal(), () -> { if (comment != null) comment.run(); }, this::holdClocks);
    { // the keyboard standard (cc-ue-core v0.8.0, Mark 13 Nov 2026): Undo on Ctrl+Z (Cmd+Z on a Mac) and PgUp, Player
      // Aids on Esc; nothing else (PgDn is VASSAL's, stepping forward through a log)
      InputMap im = getInputMap(WHEN_IN_FOCUSED_WINDOW); ActionMap am = getActionMap();
      // the platform's menu key (Cmd on a Mac); Ctrl when headless (ClickPlay, UiSoak: the toolkit throws there, #128)
      int menuKey = GraphicsEnvironment.isHeadless() ? InputEvent.CTRL_DOWN_MASK : Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx();
    }
    // Function keys wherever the focus is (core KeyRouter, standards "Function keys work wherever the focus is"; Mark,
    // 20 Nov 2026): F1 the player aids (again: closed), F6 the battlefield in its own window (open: the other window to
    // the front), F12 the phase's finish button; Esc the player aids from the game's own windows (a picked card first).
    fnKeys = new ccue.ui.KeyRouter(this, () -> c.game() != null, GamePanel::gameWindow)
        .bind(KeyEvent.VK_F1, ccue.ui.KeyRouter.Scope.MODULE, () -> PlayerAids.toggle(this))
        .bind(KeyEvent.VK_F6, ccue.ui.KeyRouter.Scope.MODULE, () -> { Window w = SwingUtilities.getWindowAncestor(this); if (ccue.ui.BattlefieldWindow.isOpen()) ccue.ui.BattlefieldWindow.swap(w); else toggleBattleWindow(); })
        .bind(KeyEvent.VK_F12, ccue.ui.KeyRouter.Scope.MODULE, this::finishKey)
        .bind(KeyEvent.VK_F4, ccue.ui.KeyRouter.Scope.MODULE, ccue.ui.ChatPlace::focus)   // to the chat's typing line (core v0.46.0)
        .bind(KeyEvent.VK_ESCAPE, ccue.ui.KeyRouter.Scope.GAME, () -> { if (board.losMode) { board.setLosMode(false); return; } if (selectedCard != null) { selectedCard = null; refresh(); return; } if (!staged.isEmpty()) { staged.clear(); refresh(); return; } if (BattleNotes.close()) return; escapeHand(); });   // Esc: Battle Notes closed, else the hand's window opened or closed (core v0.230.0 HandWin.escape; Mark, 1 Jan 2027, 11:17: "escape should have nothing to do with player aids"; was the player aids, 22 Nov 2026)
    flip.addActionListener(e -> { if (c.isObserver()) { board.flipped = !board.flipped; refresh(); } });
    banner.addActionListener(e -> bannerOverride());
    concede.addActionListener(e -> concede());
    for (JButton b : new JButton[] { flip, banner, tour, sideButton, notes, aids, concede }) {   // long translations: smaller type, full text on hover
      b.setMargin(new Insets(2, 3, 2, 3));
      if (b.getFontMetrics(b.getFont()).stringWidth(b.getText()) > 100) b.setFont(b.getFont().deriveFont(10.5f));
      if (b.getToolTipText() == null) b.setToolTipText(b.getText());
    }
    // the four used most stay as buttons; the rest are under "More…"
    JButton more = new ccue.ui.ReadableButton(I18n.t("ui.panel.more"));
    moreButton = more;
    more.setMargin(new Insets(2, 3, 2, 3));
    more.addActionListener(e -> {
      JPopupMenu m = new JPopupMenu();
      { JMenuItem pa = new JMenuItem(aids.getText()); pa.setToolTipText(aids.getToolTipText()); pa.addActionListener(ev -> aids.doClick()); m.add(pa); }   // Player Aids here too (the 1 Jan 2027 gap list: as Napoleonics)
      if (comment != null && c.game() != null) { JMenuItem ci = new JMenuItem(I18n.t("ui.comment.menu")); ci.setToolTipText(I18n.t("ui.comment.menuTip")); ci.addActionListener(ev -> comment.run()); m.add(ci); }
      if (ccue.ui.ChatPlace.installed()) m.add(ccue.ui.ChatPlace.submenu());   // where the chat sits (core v0.46.0)
      if (c.onlineTable()) {
        JMenuItem ti = new JMenuItem(I18n.t("ui.more.table")); ti.addActionListener(ev -> c.seats()); m.add(ti);
        if (CommandersGuide.applies(c.game()) && !c.isObserver()) { JMenuItem ai = new JMenuItem(I18n.t("ui.more.askCic")); ai.addActionListener(ev -> c.askCic()); m.add(ai); }
      } else if (CommandersGuide.applies(c.game()) && !c.isObserver()) { JMenuItem si = new JMenuItem(I18n.t("ui.module.seats")); si.setToolTipText(I18n.t("ui.module.seatsTip")); si.addActionListener(ev -> c.seats()); m.add(si); }
      if (c.game() != null && c.game().historySize() > 0) { JMenuItem di = new JMenuItem(I18n.t("ui.dice.menu")); di.addActionListener(ev -> diceRecord()); m.add(di); }   // core standards "Dice record"
      if (!Edition.GUEST) { JMenuItem rv = new JMenuItem(I18n.t("ui.review.open")); rv.setToolTipText(ccue.ui.Tip.wrap(I18n.t("ui.review.openTip"))); rv.addActionListener(ev -> c.openReview()); m.add(rv); }   // review games (CCN #464)
      if (CommandersGuide.applies(c.game())) { JMenuItem gi = new JMenuItem(I18n.t("ui.panel.commandersGuide")); gi.addActionListener(ev -> CommandersGuide.show(this, c)); m.add(gi); }
      { // Flip battlefield: always listed (the 1 Jan 2027 gap list); a player sees why it is greyed (own side at the bottom)
        boolean obs = c.isObserver(); JMenuItem fi = new JMenuItem(flip.getText()); fi.setEnabled(obs);
        fi.setToolTipText(ccue.ui.Tip.wrap(I18n.t(obs ? "ui.panel.flipTip" : "ui.panel.flipPlayers"))); fi.addActionListener(ev -> flip.doClick()); m.add(fi);
      }
      { // the battlefield in a window of its own (F6), as a menu item too (the 1 Jan 2027 gap list: as Napoleonics)
        JCheckBoxMenuItem bw = new JCheckBoxMenuItem(I18n.t("ui.panel.battleWindow"), ccue.ui.BattlefieldWindow.isOpen());
        bw.setAccelerator(KeyStroke.getKeyStroke(KeyEvent.VK_F6, 0));
        bw.addActionListener(ev -> toggleBattleWindow()); m.add(bw);
      }
      for (JButton b : new JButton[] { tour, sideButton, concede }) { if (!b.isVisible()) continue; /* #32: no banner override (Manual has banners) */ JMenuItem it = new JMenuItem(b.getText()); it.setEnabled(b.isEnabled() && !ccue.ui.FrontDoor.suppressed(b)); it.setToolTipText(b.getToolTipText()); it.addActionListener(ev -> b.doClick()); m.add(it); }
      { Game rg = c.game(); boolean on = rg != null && rg.historySize() > 0 && c.canRestart();   // core standards, "Game over and what next"
        // Restart is on the game-over window only (Play again, Swap sides): Mark, Issus Game 011, "I don't really want them in the menu"
        if (rg != null && rg.phase() == Game.Phase.OVER) { JMenuItem sc = new JMenuItem(I18n.t("ui.flow.over.title") + "…"); sc.addActionListener(ev -> c.showGameOver()); m.add(sc); }
      }
      JMenu opts = displayMenu();
      m.add(opts);
      JMenu dbl = new JMenu(I18n.t("ui.dblclick")); dbl.setToolTipText(I18n.t("ui.dblclickTip"));
      ButtonGroup dg = new ButtonGroup();
      for (String mode : ViewOptions.DOUBLE_CLICK_MODES) {
        JRadioButtonMenuItem it = new JRadioButtonMenuItem(I18n.t("ui.dblclick." + mode), mode.equals(ViewOptions.doubleClick()));
        it.addActionListener(ev -> ViewOptions.setDoubleClick(mode, true)); dg.add(it); dbl.add(it);
      }
      m.add(dbl);
      JMenu dsm = new JMenu(I18n.t("ui.diceSize")); ButtonGroup dsg = new ButtonGroup();
      for (String mode : ViewOptions.DICE_SIZES) {
        JRadioButtonMenuItem it = new JRadioButtonMenuItem(I18n.t("ui.diceSize." + mode), mode.equals(ViewOptions.diceSize()));
        it.addActionListener(ev -> { ViewOptions.setDiceSize(mode); board.repaint(); }); dsg.add(it); dsm.add(it);
      }
      opts.add(dsm);
      JMenu hm = new JMenu(I18n.t("ui.hand.layout")); ButtonGroup hg = new ButtonGroup();
      // "In its own window" first, ticked while the hand is out (core HandWin.choices, v0.261.2; Mark found no choice for it
      // in Napoleonics 0.1.548): the docked layouts after it
      for (String mode : ccue.ui.HandWin.choices(ViewOptions.HAND_LAYOUTS)) {
        boolean win = ccue.ui.HandWin.WINDOW.equals(mode);
        JRadioButtonMenuItem it = new JRadioButtonMenuItem(I18n.t(win ? "ui.handLayout.WINDOW" : "ui.hand.layout." + mode), handCore().ticked(mode, ViewOptions.handLayout(), ccue.ui.HandWin.DEFAULT_OUT));
        it.addActionListener(ev -> {
          if (win) { Game gm0 = c.game(); handCore().choose(mode, gm0 != null && gm0.historySize() > 0); placed = null; placeHands(); }
          else if (handWin != null || handCore().out(ccue.ui.HandWin.DEFAULT_OUT)) handCore().choose(mode, false);
          else { ViewOptions.setHandLayout(mode); placed = null; placeHands(); }
        }); hg.add(it); hm.add(it);
        if (win) hm.addSeparator();
      }
      m.add(hm);
      Game gm = c.game();
      FilmRecorder fr = c.recorder();
      if (gm != null && fr != null) {   // Record video: on and off as the game goes; the film follows the game's steps
        int n = gm.historySize(); boolean can = c.canMakeVideo();
        JCheckBoxMenuItem rec = new JCheckBoxMenuItem(I18n.t("ui.film.record"), fr.recording());
        rec.setEnabled(can || fr.recording()); rec.setToolTipText(I18n.t(can ? "ui.film.recordTip" : "ui.film.noFfmpeg"));
        rec.addActionListener(ev -> {
          if (rec.isSelected()) { fr.start(gm.historySize()); flash(I18n.t("ui.film.started")); }
          else { fr.stop(gm.historySize()); flash(I18n.t("ui.film.stopped", fr.steps(gm.historySize()))); }
          board.repaint();
        });
        m.add(rec);
        JMenuItem mk = new JMenuItem(I18n.t("ui.film.make", fr.steps(n))); mk.setToolTipText(I18n.t(can ? "ui.film.makeTip" : "ui.film.noFfmpeg"));
        mk.setEnabled(can && fr.hasFilm(n)); mk.addActionListener(ev -> c.makeVideo()); m.add(mk);
        JMenuItem fl = new JMenuItem(I18n.t("ui.report.fromLog")); fl.setToolTipText(I18n.t("ui.report.fromLogTip"));
        fl.setEnabled(c.canReport()); fl.addActionListener(ev -> c.videoFromLog()); m.add(fl);
      }
      if (gm != null && gm.historySize() > 0) {   // #32: Manual; while it is on, simply Back to the rules (Mark, 16 Nov 2026)
        List<Side> mine = new ArrayList<>(); for (Side sd : Side.values()) if (c.canAct(sd) && c.canSeeHand(sd) && gm.manual(sd)) mine.add(sd);
        if (gm.allManual() && c.commandsAny()) {   // the whole table: one step back, by a commander-in-chief (0.1.92)
          JMenuItem back = item(I18n.t("ui.manual.backPlain"), this::backToRulesAll);
          back.setToolTipText(I18n.t("ui.manual.backPlainTip")); m.add(back);
        } else if (!mine.isEmpty()) {   // a game from before 0.1.92 with one army in Manual
          JMenuItem back = item(I18n.t("ui.manual.backPlain"), () -> { for (Side sd : mine) backToRules(sd); });
          back.setToolTipText(I18n.t("ui.manual.backPlainTip")); m.add(back);
        }
        m.add(manualMenu(gm));
      }
      else if (gm != null && c.canSaveScenario()) {   // set out, not started (no Manual yet): Save scenario on its own sub-menu
        JMenu man = new JMenu(I18n.t("ui.manual.menu")); man.add(saveScenarioItem(gm)); m.add(man);
      }
      // optional rules changed during the game (a logged override, agreed online) and catch-up: the side whose turn has
      // just ended finishes it, until the other side plays its card (core InGameRules, v0.225.0)
      if (gm != null && gm.historySize() > 0) ccue.ui.InGameRules.addTo(m, inGameRules(gm));
      if (gm != null && gm.historySize() > 0 && gm.phase() != Game.Phase.OVER && gm.epic == null && gm.solo == null && !gm.hiddenHands() && (c.canAct(Side.TOP) || c.canAct(Side.BOTTOM)) && !c.isObserver()) {
        // hand corrections (core standard "Hand corrections", PlayFlow.correction; CCN #167): a hand short or long by
        // mistake draws a card, or discards one at random; logged; in a competitive game online, once the opponent agrees
        JMenu fix = new JMenu(I18n.t("ui.panel.handFix")); fix.setToolTipText(ccue.ui.Tip.wrap(I18n.t("ui.panel.handFixTipCca")));
        for (Side s : Side.values()) {
          String name = I18n.side(gm, s), sn = s.name();
          fix.add(item(I18n.t("ui.panel.fixDraw", name), () -> handFix("DRAW", sn)));
          JMenuItem di = item(I18n.t("ui.panel.fixDiscard", name), () -> handFix("DISCARD", sn)); di.setEnabled(!gm.hand(s).isEmpty()); fix.add(di);
          if (s == Side.TOP) fix.addSeparator();
        }
        m.add(fix);
      }
      { // online (#50): Get the game from… (a pull, replacing only this copy) and Join a game…
        JMenuItem gg = new JMenuItem(I18n.t("ui.module.getGame")); gg.setToolTipText(I18n.t("ui.module.getGameTip")); gg.setEnabled(c.online()); gg.addActionListener(ev -> c.getGame()); m.add(gg);
        JMenuItem jg = new JMenuItem(I18n.t("ui.module.joinGame")); jg.setToolTipText(I18n.t("ui.module.joinGameTip")); jg.addActionListener(ev -> c.joinGame()); m.add(jg);
      }
      if (gm != null && gm.diceGame() != null) { JMenuItem au = new JMenuItem(I18n.t("ui.panel.diceAudit")); au.addActionListener(ev -> c.openDiceAudit(gm.diceGame())); m.add(au); }
      if (gm != null) {   // for bug reports (as CCN UE 0.1.69): the decision in hand, the last log lines and the whole record
        JMenuItem dbg = new JMenuItem(I18n.t("ui.panel.copyDebug")); dbg.setToolTipText(I18n.t("ui.panel.copyDebugTip"));
        dbg.addActionListener(ev -> { copyDebug(gm); flash(I18n.t("ui.panel.copiedDebug")); });
        m.add(dbg);
        if (reportIssue != null) { JMenuItem rep = new JMenuItem(I18n.t("ui.module.menuReportIssue")); rep.addActionListener(ev -> reportIssue.run()); m.add(rep); }   // as Help › Report an issue (the 1 Jan 2027 gap list)
      }
      if (moreAt != null) m.show(moreAt, 0, moreAt.getHeight()); else m.show(more, 0, -m.getPreferredSize().height);
    });
    reset.setMargin(new Insets(2, 4, 2, 4)); reset.setFocusable(false);
    reset.addActionListener(e -> resetPhase());
    p.add(undo); p.add(redo); p.add(reset); p.add(more); p.add(aids); p.add(notes);
    // Turn rules off… above them (core RulesOffButton, v0.225.0): asks the other player first, waits (pressed again takes
    // the request back), and while the rules are off turns them on again (the return check, then one OK)
    JPanel wrap = new JPanel(new BorderLayout(0, 4)); wrap.setBackground(DARK); wrap.setBorder(new EmptyBorder(6, 6, 0, 6));
    p.setBorder(new EmptyBorder(0, 0, 0, 0));
    rulesOff = makeRulesOff(); wrap.add(rulesOff.button, BorderLayout.NORTH);
    JPanel outer = new JPanel(new BorderLayout()); outer.setBackground(DARK); outer.setBorder(new EmptyBorder(0, 0, 6, 0));
    wrap.add(p, BorderLayout.CENTER); outer.add(wrap, BorderLayout.CENTER);
    return outer;
  }
  /** Help › Report an issue, offered in More… too (set by the module; null: not offered). */
  public static Runnable reportIssue;
  /** Optional rules ▸ and Catch-up in More… (core InGameRules): the engine decides what may change and what catching up allows. */
  ccue.ui.InGameRules.Host inGameRules(Game gm) { return new ccue.ui.InGameRules.Host() {
    @Override public String t(String key, Object... args) { return I18n.t(key, args); }
    @Override public List<String> changeable() { return c.atTable() && !c.isObserver() ? gm.changeableOptions() : java.util.Collections.emptyList(); }
    @Override public String label(String o) { return I18n.t(Game.optionKey(o)); }
    @Override public boolean on(String o) { return gm.options().contains(o); }
    @Override public void change(String o, boolean to) { overrideWithReason("OPTION", o, to ? "1" : "0"); }
    @Override public String catchUpSide() { Side cu = gm.catchUpSide(); return cu == null ? null : I18n.side(gm, cu); }
    @Override public boolean catchUpPossible() { Side cu = gm.catchUpSide(); return cu != null && c.canAct(cu) && c.canSeeHand(cu) && !c.isObserver() && gm.catchUpUseful(); }
    @Override public void catchUp() { overrideWithReason("CATCHUP"); }
  }; }
  ccue.ui.RulesOffButton rulesOff;
  ccue.ui.RulesOffButton makeRulesOff() { return new ccue.ui.RulesOffButton(new ccue.ui.RulesOffButton.Host() {
    @Override public String t(String key, Object... args) { return I18n.t(key, args); }
    @Override public ccue.ui.RulesOffButton.State state() {
      Game g = c.game();
      if (g != null && g.allManual()) return ccue.ui.RulesOffButton.State.OFF;
      return c.manualAsked() ? ccue.ui.RulesOffButton.State.ASKED : ccue.ui.RulesOffButton.State.ON;
    }
    @Override public boolean usable() {
      Game g = c.game(); if (g == null || g.phase() == Game.Phase.OVER || !c.atTable()) return false;
      return g.allManual() ? canTurnRulesOn(g) : c.commandsAny();
    }
    @Override public String other() { Game g = c.game(); Side me = g == null ? null : (c.canAct(Side.TOP) ? Side.TOP : Side.BOTTOM); return g == null ? "" : I18n.side(g, me.other()); }
    @Override public void press(ccue.ui.RulesOffButton.State from) {
      if (from == ccue.ui.RulesOffButton.State.ON) playInManual();
      else if (from == ccue.ui.RulesOffButton.State.ASKED) c.withdrawManual();
      else offerRulesBack();
    }
  }); }

  // ---------------------------------------------------------------- where the hand goes (as CCN UE: Auto, Band, Column, a window)
  static final int BAND_H = 132;
  final JPanel eastTop = new JPanel(new BorderLayout()), east = new JPanel(new BorderLayout());
  final JPanel band = new JPanel(new BorderLayout()), bandRight = new JPanel(new BorderLayout());
  /** Where the battlefield part (side bars, prompt, battlefield) sits in this window; it holds a note instead while the
   *  battlefield is in its own window (core BattlefieldWindow, as CCN UE; Mark, 19 Nov 2026). */
  final JPanel centreSlot = new JPanel(new BorderLayout());
  static { ccue.ui.BattlefieldWindow.prefsNode = "ccaue/battleWindow"; }
  /** The board's window button: the battlefield into a window of its own (filling the screen it was last on), or back. */
  public void toggleBattleWindow() {
    if (ccue.ui.BattlefieldWindow.isOpen()) { ccue.ui.BattlefieldWindow.close(true); return; }
    ccue.ui.BattlefieldWindow.setWanted(true);
    Window main = SwingUtilities.getWindowAncestor(this);
    centreSlot.removeAll();
    JPanel note = new JPanel(new GridBagLayout()); note.setBackground(DARK);
    JButton back = new ccue.ui.ReadableButton(I18n.t("ui.panel.battleWindowBack")); back.addActionListener(e -> ccue.ui.BattlefieldWindow.close(true));
    note.add(back); centreSlot.add(note, BorderLayout.CENTER);
    centreSlot.revalidate(); centreSlot.repaint();
    Game g = c.game();
    ccue.ui.BattlefieldWindow.show(main, centre, g == null ? "CCA UE" : g.scenario.name, this::battlefieldHome);
    if (getRootPane() != null) ccue.ui.BattlefieldWindow.swapKey(getRootPane(), main);
    board.repaint();
  }
  /** The battlefield back in this window (its own window closed). */
  void battlefieldHome() {
    centreSlot.removeAll(); centreSlot.add(centre, BorderLayout.CENTER);
    centreSlot.revalidate(); centreSlot.repaint(); board.repaint();
  }
  JPanel tools, north, centre, sidesPanel; JSplitPane left, right; boolean eastPlaced; String placed;
  public Window handWin;
  /** The hand across the bottom (layout ROW). */
  final JPanel row = new JPanel(new BorderLayout());
  /** The layout in use: the player's choice (More… › Hand), Auto choosing the band across the top for Epic battles
   *  (Mark, 12 Nov 2026) and the column down the left otherwise; the CDG Solo display always in the column; a hand
   *  window of its own when the player has taken it out. */
  String handMode() {
    Game g = c.game();
    if (handWin != null || handCore != null && handCore.away()) return "WINDOW";   // out, or closed by the player: not docked again (core v0.230.0)
    if (g != null && g.solo != null && g.solo.mode == Solo.Mode.CDG) return "COLUMN";
    if (handCore().out(ccue.ui.HandWin.DEFAULT_OUT)) return "WINDOW";   // the hand's own window is the default, the board laid out without the strip from the start (core v0.248.0; Mark, 2 Jan 2027)
    String m = ViewOptions.handLayout();
    if (m.equals("AUTO")) return g != null && g.epic != null ? "BAND" : "COLUMN";
    return m;
  }
  /** Lays the screen out for the hand's place. BAND: the hand across the top under the side bars, with the card table
   *  and the buttons at its right end; the battle log alone on the right, and when the log is in its own window the
   *  battlefield takes the whole width. COLUMN: the hand down the left (as before). WINDOW: no hand on the screen. */
  /** The hand's layout put back for this set of screens (ScreenLayoutsCca): placed afresh. */
  public void handLayoutRestored() { placed = null; placeHands(); }
  void placeHands() {
    String mode = handMode() + (logWin != null ? "+L" : "");
    if (mode.equals(placed)) return;
    placed = mode;
    Game gm = c.game();
    // the band holds the hand alone: with the hand in its window there is no band, and the card table and buttons stay in
    // the side column (the buttons under the battle log) in every layout
    boolean handOut = mode.startsWith("WINDOW"), bandMode = mode.startsWith("BAND"), logOut = logWin != null;
    boolean rowMode = !handOut && mode.startsWith("ROW");
    if (!handOut) hand.horizontal = bandMode || rowMode;
    // the card table at full size in every layout, at the top of the side column (core CardSizes, Mark 30 Dec 2026: "played
    // card size is too small in CCA"; the band drew it at 58%, the In Play card 65 px wide against Napoleonics' 112)
    table.k = 1;
    table.setPreferredSize(new Dimension(EAST_W, CardTable.H));
    // the parts out of wherever they were
    for (JComponent k : new JComponent[] { table, tools, logDock, band }) if (k.getParent() != null) k.getParent().remove(k);
    if (!handOut && hand.getParent() != null) hand.getParent().remove(hand);
    north.remove(band); north.remove(sidesBand); eastTop.removeAll(); east.removeAll(); bandRight.removeAll();
    remove(left); remove(right); remove(centreSlot); remove(row);
    band.setPreferredSize(new Dimension(800, BAND_H));
    if (bandMode) {
      if (!handOut) band.add(hand, BorderLayout.CENTER);
      // the buttons stay in the bottom right corner, under the battle log, in every layout (Mark, 30 Dec 2026: "It was
      // great in the bottom right corner below the combat log"): the band holds the hand alone
      north.remove(sidesPanel); sidesBand.removeAll(); sidesBand.add(sidesPanel, BorderLayout.NORTH); sidesBand.add(band, BorderLayout.CENTER); north.add(sidesBand, BorderLayout.CENTER);
      eastTop.add(table, BorderLayout.NORTH); east.add(eastTop, BorderLayout.NORTH);
      if (!logOut) east.add(logDock, BorderLayout.CENTER);
      east.add(tools, BorderLayout.SOUTH);
      right.setLeftComponent(centreSlot); right.setRightComponent(east); eastPlaced = false; add(right, BorderLayout.CENTER);
    } else {
      north.remove(sidesBand); sidesBand.removeAll(); north.add(sidesPanel, BorderLayout.CENTER);
      eastTop.add(table, BorderLayout.NORTH); east.add(eastTop, BorderLayout.NORTH);
      if (!logOut) east.add(logDock, BorderLayout.CENTER);
      east.add(tools, BorderLayout.SOUTH);
      right.setLeftComponent(centreSlot); right.setRightComponent(east); eastPlaced = false;
      if (mode.startsWith("COLUMN")) { left.setLeftComponent(hand); left.setRightComponent(right); placeColumn(); add(left, BorderLayout.CENTER); }
      else if (rowMode) {   // across the bottom, under the battlefield and the side column
        row.removeAll(); row.add(hand, BorderLayout.CENTER); row.setPreferredSize(new Dimension(800, BAND_H));
        add(right, BorderLayout.CENTER); add(row, BorderLayout.SOUTH);
      }
      else add(right, BorderLayout.CENTER);
    }
    revalidate(); repaint();
    if (right.getParent() != null) SwingUtilities.invokeLater(() -> {   // the side column back at its natural width
      if (right.getWidth() > 400) { eastPlaced = true; right.setDividerLocation(right.getWidth() - right.getDividerSize() - EAST_W); }
    });
    // the column at its width once laid out: set before the split pane had its size, the divider could stay at 0 and the
    // hand vanish (found by harness HandStripCheck switching layouts)
    if (mode.startsWith("COLUMN")) SwingUtilities.invokeLater(() -> { if (hand.getParent() == left && left.getHeight() >= 300 && left.getDividerLocation() < 40) placeColumn(); });
  }
  /**
   * The hand in a window of its own is core's (ccue.ui.HandWin, v0.220.0; Mark, 1 Jan 2027: "do make the hand window /
   * panel handling absolutely core for CCUE"): opened from the detach button on the strip, moved and sized as the player
   * likes (kept on this computer, same node as before), fitted to the cards as it opens until the player sizes it, docked
   * back by a Shift-drag to the top, left or bottom edge, minimisable, brought back by the button; closing it puts the
   * hand back where the layout has it. handWin mirrors its window (null while the hand lies in the main window).
   */
  ccue.ui.HandWin handCore;
  ccue.ui.HandWin handCore() {
    if (handCore != null) return handCore;
    java.util.prefs.Preferences p = handPrefs();
    // players' windows stay where they were: the keys before core (x, y, w, h, detached) read once as core's "hand.*"
    if (p.get("x", null) != null && p.get("hand.x", null) == null) {
      for (String k : new String[] { "x", "y", "w", "h" }) p.putInt("hand." + k, p.getInt(k, 0));
      p.putBoolean("hand.sized", true); p.putBoolean("hand.detached", p.getBoolean("detached", false));
    }
    handCore = new ccue.ui.HandWin(p, "hand", new ccue.ui.HandWin.Host() {
      @Override public Window owner() { return SwingUtilities.getWindowAncestor(GamePanel.this); }
      @Override public JComponent game() { return GamePanel.this; }
      @Override public JComponent content() { hand.horizontal = true; JPanel k = new JPanel(new BorderLayout()); k.add(hand, BorderLayout.CENTER); return k; }
      @Override public ccue.ui.Strings words() { return WORDS; }
      @Override public String army() { Game g = c.game(); return g == null ? null : I18n.side(g, hand.handSide()); }
      @Override public Color colour() { return c.game() == null ? null : board.sideColor(hand.handSide()); }
      @Override public String title() { return c.game() == null ? I18n.t("ui.hand.window") : null; }
      @Override public String layoutName(String layout) { return I18n.t("ui.hand.layout." + layout); }
      @Override public void docked(String layout) { ViewOptions.setHandLayout(layout); }
      @Override public void placed() {
        handWin = handCore != null && handCore.isOpen() ? handCore.window() : null;
        if (handWin == null) Magnifier.hide();
        placed = null; placeHands(); GamePanel.this.repaint();
      }
      @Override public Object[] need() {
        hand.paintImmediately(0, 0, hand.getWidth(), hand.getHeight());
        return hand.strip == null || hand.strip.need == null ? null : new Object[] { hand, hand.strip.need };
      }
      @Override public Dimension firstSize() { return new Dimension(620, 190); }
      // sized "just right" for the hand the player is entitled to, Command cards across the full width (core v0.248.0)
      @Override public int handSize() { return entitledHand(); }
      @Override public Dimension cardShape() { return new Dimension(HandBar.CW, HandBar.CH); }
      @Override public JComponent board() { return board; }
      @Override public java.util.List<Rectangle> ownPieces() { return ownPieceRects(); }
      @Override public void made(Window w) { ((RootPaneContainer) w).getRootPane().putClientProperty("ccaue.keep", true); }
    });
    return handCore;
  }
  /** The Command hand the player holds between turns (core HandWin.handSize): the scenario's hand (the army's, with four
   *  armies), or more once the hand has grown; so the window does not jump at each play and draw. */
  int entitledHand() {
    Game g = c.game(); Side s = hand.handSide();
    if (g == null || s == null) return 0;
    ccaue.engine.Allies al = g.allies(); String army = al == null ? null : armyShown(g, s);
    Integer sc = g.scenario.cards.get(s); int base = al != null && army != null ? al.handSize(army) : sc == null ? 0 : sc;
    int now = handOf(g, s).size(), k = g.hashCode() * 31 + s.ordinal();
    if (k != entitledKey) { entitledKey = k; entitledMax = 0; }
    entitledMax = Math.max(entitledMax, now);
    return Math.max(1, Math.max(base, entitledMax));
  }
  private int entitledKey, entitledMax;
  /** This player's own pieces on the screen (core HandWin.bestPlace: a window never placed opens where it hides fewest). */
  java.util.List<Rectangle> ownPieceRects() {
    java.util.List<Rectangle> l = new ArrayList<>(); Game g = c.game(); Side s = hand.handSide();
    if (g == null || s == null || !board.isShowing()) return l;
    Point o = board.getLocationOnScreen(); int r = (int) Math.round(BoardCanvas.R * board.scale * 0.8);
    boolean turn = c.isHotSeat() && board.flipped != (s == Side.TOP);   // hot seat turns the board just after the deal (core v0.249.0 follow-up)
    for (ccaue.engine.Piece p : g.pieces()) {
      if (p.gone || p.hex == null || p.side != s) continue;
      java.awt.geom.Point2D cc = board.centre(p.hex);
      if (turn) cc = new java.awt.geom.Point2D.Double(board.boardW() - cc.getX(), board.boardH() - cc.getY());   // as the board will be turned for this hand's side
      java.awt.geom.Point2D sc = board.toScreen(cc.getX(), cc.getY());
      l.add(new Rectangle(o.x + (int) sc.getX() - r, o.y + (int) sc.getY() - r, 2 * r, 2 * r));
    }
    return l;
  }
  /** Escape: the active hand's window opened or closed, never docked (core HandWin.escape). One window holds whichever
   *  hand this screen shows (solo: the side to play's), so there is no other hand's window to close. */
  void escapeHand() { Game g = c.game(); ccue.ui.HandWin.escape(g == null || hand.handSide() == null ? null : handCore()); }
  /** The detach button (or the menu): the hand into its window, or the window back to the front. */
  void detachHand() { handCore().open(); }
  /** Test harness: the hand into its window. */
  public void detachHandForTest() { detachHand(); }
  @Override protected void paintChildren(Graphics g0) {
    super.paintChildren(g0);
    if (handCore != null) handCore.paintHint(g0);   // where a Shift-dragged hand window would dock (core HandWin)
  }
  /** The hand layout's node (kept with the screen layouts, ScreenLayoutsCca). */
  static java.util.prefs.Preferences handLayoutPrefs() { return java.util.prefs.Preferences.userRoot().node("ccaue/hand"); }
  /** Set while the column's divider is placed by the layout, not dragged. */
  boolean placingHand;
  /** The hand column at its width: the last one dragged to, else core CardSizes.startHandWidth for the window's height. */
  void placeColumn() {
    int saved = handLayoutPrefs().getInt("colW", 0), h = left.getHeight() > 0 ? left.getHeight() : getHeight();
    int w = saved > 0 ? saved : h >= 300 ? ccue.ui.CardSizes.startHandWidth(h) : HandBar.W;
    placingHand = true; left.setDividerLocation(w); placingHand = false;
  }
  static java.util.prefs.Preferences handPrefs() { return java.util.prefs.Preferences.userRoot().node("ccaue/handWindow"); }

  // ---------------------------------------------------------------- the battle log: docked at the right, or a window of its own
  final JPanel logBox = new JPanel(new BorderLayout()), logDock = new JPanel(new BorderLayout());
  /** The battle log in a window of its own is core's (ccue.ui.LogWindow, v0.225.0, from Ancients' own ⧉): its place and
   *  size kept in the same node as before; closing the window, or the button again, puts it back on the right. logWin
   *  mirrors its window (null while the log is docked). */
  public JDialog logWin;
  final ccue.ui.LogWindow logWindow = new ccue.ui.LogWindow(new ccue.ui.LogWindow.Host() {
    @Override public String t(String key, Object... args) { return I18n.t(key, args); }
    @Override public Component owner() { return GamePanel.this; }
    @Override public void moved() { logWin = logWindow == null ? null : logWindow.window(); placeHands(); }
  }, logBox, logDock, BorderLayout.CENTER, "ccaue/logWindow");
  static java.util.prefs.Preferences logPrefs() { return java.util.prefs.Preferences.userRoot().node("ccaue/logWindow"); }
  /** The log's heading: its name, and the button that takes it out into a window (or, in the window, back to the right). */
  JComponent logHeader() { return logWindow.header(PARCH, new Color(0x5a4a2a)); }
  void detachLog() { logWindow.detach(); }
  /** Back to the right of the screen (closing the window does the same). */
  void dockLog() { logWindow.dock(); }
  private void putLogBack() { if (logWindow.out()) { JDialog w = logWindow.window(); w.dispose(); } }
  /** The dice tray in a window of its own (core DiceTrayWindow, v0.125.0, from CCN; issue 93 there: "a separate window
   *  that displays the current/last dice roll, as it would be displayed on the map"), opened by the battlefield's dice
   *  button: the newest roll, or the rolls of the last step that rolled several times, drawn as the combat window draws
   *  them, kept until the next roll. */
  final ccue.ui.DiceTrayWindow<Game.Roll> diceTray = new ccue.ui.DiceTrayWindow<>(new ccue.ui.DiceTrayWindow.Host<Game.Roll>() {
    public Component owner() { return c.game() == null ? null : GamePanel.this; }
    public Component board() { return board; }
    public List<Game.Roll> rolls() { Game g = c.game(); return g == null ? java.util.Collections.emptyList() : g.rolls; }
    public int chainFrom() { Game g = c.game(); int n = g == null ? 0 : g.rolls.size(); return board.stepRolled && board.rollsFrom >= 0 && board.rollsFrom < n && n - board.rollsFrom <= 4 ? board.rollsFrom : -1; }
    public int slots(Game.Roll r) { return Math.max(1, r.faces.size()); }
    public double boxH(Game.Roll r, double w, int dw) { return 124 + board.rollExtra(r, w); }
    public void paintRoll(Graphics2D g, Game.Roll r, double x, double y, double w, double h, int dw) { board.paintRollBox(g, r, x, y, w, h, dw); }
    public String title() { return I18n.t("ui.diceTray.title"); }
    public String none() { return I18n.t("ui.diceTray.none"); }
    public java.util.prefs.Preferences prefs() { return java.util.prefs.Preferences.userRoot().node("ccaue/diceTrayWindow"); }
  });
  /** The game closed: close its windows without changing where the player keeps them. */
  public void closeWindows() { BannerTrack.closeAll(); diceTray.close();
    if (logWin != null) { JDialog w = logWin; boolean out = logWindow.wasOut(); w.dispose(); logPrefs().putBoolean("detached", out); }   // the place is remembered, and whether it was out
    if (handWin != null) { handCore().close(); handWin = null; placed = null; placeHands(); }   // still wanted out next time (core HandWin)
  }
  /** On showing a game: the log as the player left it (docked, or in its window). Closing the game closes the window. */
  void syncLogWindow() {
    if (!isShowing()) return;
    if (logWin == null && logWindow.wasOut()) SwingUtilities.invokeLater(() -> { if (logWin == null && isShowing()) detachLog(); });
  }

  public BoardCanvas board() { return board; }
  /** A note on the board for a while (Ask CiC). */
  public void boardNote(String s) { board.addNote(s); }

  /** Solo and hot-seat: the battlefield turns for the side to play once every animation has finished, after a short pause. */
  static final int FLIP_PAUSE_MS = 900;
  private javax.swing.Timer flipTimer; private long idleSince;
  private void scheduleFlip() {
    if (flipTimer != null && flipTimer.isRunning()) return;
    idleSince = 0;
    flipTimer = new javax.swing.Timer(100, e -> {
      Game g = c.game();
      if (g == null || !c.isHotSeat()) { flipTimer.stop(); return; }
      if (board.busy()) { idleSince = 0; return; }
      long now = System.currentTimeMillis();
      if (idleSince == 0) { idleSince = now; return; }
      if (now - idleSince < FLIP_PAUSE_MS) return;
      flipTimer.stop();
      boolean want = g.active() == Side.TOP;
      if (board.flipped != want) { board.setFlipped(want); refresh(); }
    });
    flipTimer.start();
  }
  /** A turn of the battlefield is waiting for the animations to finish (the harness waits for it). */
  public boolean flipPending() { return flipTimer != null && flipTimer.isRunning(); }

  /** Rebuild everything from the engine state. */
  /** The game's step when a hand card's enlargement was last checked. */
  private int zoomStep = -1;
  public void refresh() {
    c.beforeRefresh();
    if (rulesOff != null) rulesOff.refresh();   // off / waiting / on (core RulesOffButton)
    Game g = c.game();
    if (g == null) return;
    if (SwingUtilities.isEventDispatchThread()) ccue.ui.CardManifest.refreshAll(); else SwingUtilities.invokeLater(ccue.ui.CardManifest::refreshAll);   // a change of side, seat or hand-over: an open card manifest follows at once
    board.offBoard.refresh();
    {   // a step taken: a hand card's enlargement goes, as the card may have left the hand under a pointer that has not
        // moved (core standard "A card's enlargement goes with the card"; CCN UE #310); moving the pointer brings it back
      int st = g.historySize();
      if (st != zoomStep) { zoomStep = st; Object k = Magnifier.key(); if (k instanceof String && ((String) k).startsWith("hand")) Magnifier.hide(); }
    }
    autoEndPhase(g);
    if (botBar != null) botBar.refresh();
    if (ccue.ui.RollPreview.up() && g.historySize() != board.previewAt) ccue.ui.RollPreview.close();   // the game moved on (an undo, the other side): the preview goes
    board.animateNewRolls(); noteLogHold(g); Sounds.update(g); board.animateMoves(); noteBanners(g); board.continueRetreat(); BannerTrack.refreshAll(); diceTray.update(); c.afterRefresh();
    if (!tourShown && g.historySize() == 0 && c.tourWanted()) { tourShown = true; tourStep = 0; }   // set out for its tour, not yet started
    if (g.historySize() > 0 && wasSetOut) tourStep = -1;   // started (from the tour or not): the tour has done its job
    wasSetOut = g.historySize() == 0;
    syncLogWindow();
    placeHands();
    { boolean dealt = hand.handSide() != null && !handOf(g, hand.handSide()).isEmpty();   // the window appears once the cards are dealt (core v0.248.0)
      handCore().sync(dealt, ccue.ui.HandWin.DEFAULT_OUT); }
    { Decision nd = g.decision();   // a prompt that needs a card from this hand: a window the player closed opens again once (core v0.230.0)
      handCore().cardNeeded(nd != null && (nd.kind == Kind.PLAY_CARD || nd.kind == Kind.EPIC_PLAY) && nd.side == hand.handSide() && c.canActOn(nd)); }
    FilmRecorder fr = c.recorder();
    if (fr != null && fr.recording() && g.phase() == Game.Phase.OVER) { fr.stop(g.historySize()); flash(I18n.t("ui.film.over")); }   // the film ends with the game
    if (g.turn() != turnSeen) { turnSeen = g.turn(); board.trackTurn(); selectedCard = null; staged.clear(); }
    // solo and hot-seat: the side to play always has its baseline at the bottom
    if (c.isHotSeat() && g.historySize() > 0 && board.flipped != (g.active() == Side.TOP)) scheduleFlip();
    if (g.historySize() < passPlaySeen) handOver().reset();   // pass and play: a new or loaded game is covered for the side to decide
    passPlaySeen = g.historySize();
    handOver().refresh();
    // buttons by role (#30): never relevant to this role → hidden; this role's but not now → greyed, the hover says why
    boolean obs = c.isObserver();
    flip.setVisible(obs); flip.setEnabled(obs); flip.setToolTipText(I18n.t("ui.panel.flipTip"));
    undo.getParent().setVisible(!obs); banner.setVisible(!obs); concede.setVisible(!obs);
    ccue.ui.FrontDoor.available(banner, g.historySize() > 0, null);
    Side cs = c.viewSide();
    boolean mayConcede = g.historySize() > 0 && g.phase() != Game.Phase.OVER && c.canAct(cs) && c.canSeeHand(cs);
    ccue.ui.FrontDoor.available(concede, mayConcede, null);
    concede.setToolTipText(mayConcede || g.historySize() == 0 || g.phase() == Game.Phase.OVER ? I18n.t("ui.panel.concede") : I18n.t("ui.panel.concedeOC"));
    // the left-hand bar is the side whose baseline is at the bottom of the screen
    Side near = board.flipped ? Side.TOP : Side.BOTTOM;
    leftBar.set(g, near); rightBar.set(g, near.other());
    Decision dd = g.decision();
    Side deciding = g.phase() == Game.Phase.OVER || g.historySize() == 0 ? null : dd != null && dd.side != null ? dd.side : g.active();
    boolean lc = deciding != null && deciding != near, rc = deciding != null && deciding == near;
    if (lc != leftBar.compact || rc != rightBar.compact) { leftBar.compact = lc; rightBar.compact = rc; leftBar.getParent().revalidate(); leftBar.getParent().doLayout(); }
    sideButton.setToolTipText(I18n.t("ui.panel.youArePlaying", c.sideLabel()));
    undoRedo.refresh(g.historySize(), lastStepText(g)); refreshReset(g);
    refreshPrompt();
    hand.repaint(); table.repaint(); board.repaint(); leftBar.repaint(); rightBar.repaint();
    appendLog(g);
  }

  /** The last step's first log line, in the player's language ("–" before the first): Undo's hover. */
  static String lastStepText(Game g) {
    int step = g.historySize() - 1; List<ccue.engine.Msg> ms = g.logMsgs();
    for (int i = 0; i < ms.size(); i++) if (g.logStep(i) == step) { try { return I18n.r(g, ms.get(i)).replaceAll("<[^>]+>", "").trim(); } catch (RuntimeException e) { break; } }
    return "–";
  }
  ccue.ui.KeyRouter fnKeys;
  /** The game's own windows: the main one, the battlefield's, and any window it owns that is not a modal dialog (the hand's, the log's). */
  static boolean gameWindow(Window active, Window main) { return ccue.ui.BattlefieldWindow.isActive() || ccue.ui.KeyRouter.ownedBy(active, main); }
  /** F12: the phase's finish button (Done ordering, Finish movement, Finish combat), as if clicked; nothing when there is none. */
  // ---------------------------------------------------------------- the least flags to ignore (core v0.153.0)
  /** The flags a unit must ignore at the least to keep its blocks, when it may ignore more (Mark, 29 Dec 2026: "beyond
   *  that, any ignoring is voluntary"; core FlagIgnore.askForMore): the module answers no lower; set by the module for the
   *  decision at one step of one game. */
  static String flagsLeastKey; static int flagsLeastN;
  public static void setFlagsLeast(Game g, Decision d, int k) { flagsLeastKey = g.encodedHistory().get(0) + "#" + g.historySize() + "#" + d.subject; flagsLeastN = k; }
  public static int flagsLeast(Game g, Decision d) {
    if (g == null || d == null || d.kind != Kind.IGNORE_FLAGS || flagsLeastKey == null || g.historySize() == 0) return 0;
    return flagsLeastKey.equals(g.encodedHistory().get(0) + "#" + g.historySize() + "#" + d.subject) ? Math.min(flagsLeastN, d.max) : 0;
  }

  // ---------------------------------------------------------------- Classic Vassal toolbar (ccaue.vassal.ClassicToolbar)
  /** The tool strip's More… button, and where its menu opens when a toolbar button asks for it (null: above More…). */
  JButton moreButton; Component moreAt;
  /** Classic Vassal's Game Options button: the More… menu, opened under the button. */
  public void openMoreMenu(Component at) { if (moreButton == null) return; moreAt = at; try { moreButton.doClick(); } finally { moreAt = null; } }
  /** Classic Vassal's P1 / P2 buttons: show (or stop showing) that side's hand, as a click on its army bar. */
  public void classicHand(Side s) {
    Game g = c.game(); if (g == null) return;
    if (pinnedHand == s) pinnedHand = null; else { pinnedHand = s; pinnedTurn = g.turn(); }
    hand.repaint();
  }
  /** Whether this player may roll dice by hand now: an army of theirs in Manual, or the whole table in Manual. */
  public boolean classicCanRoll() {
    Game g = c.game(); if (g == null || g.historySize() == 0 || g.phase() == Game.Phase.OVER) return false;
    if (g.allManual() && c.atTable()) return true;
    for (Side s : Side.values()) if (g.manual(s) && c.canAct(s) && c.canSeeHand(s)) return true;
    return false;
  }
  /** Classic Vassal's dice buttons (v4.3's x1 to x6 and x7+): a roll by hand in Manual; under the rules the module rolls
   *  each attack's dice when its target is picked, so the button says so. */
  public void classicRoll(int n) {
    if (classicCanRoll()) act(manualAction("ROLL", String.valueOf(n)));
    else flash(I18n.t("ui.v4tb.diceRules"));
  }
  /** Classic Vassal's Combat button: the Manual menu (hits, banners, combat by hand), opened under the button. */
  public void classicCombat(Component at) {
    Game g = c.game(); if (g == null) return;
    JPopupMenu m = new JPopupMenu();
    if (g.historySize() > 0) { JMenu mm = manualMenu(g); for (Component x : mm.getMenuComponents()) m.add(x); }
    else if (c.canSaveScenario()) m.add(saveScenarioItem(g));
    if (m.getComponentCount() == 0) { flash(I18n.t("ui.v4tb.combatNone")); return; }
    m.show(at, 0, at.getHeight());
  }
  /** Classic Vassal's Terrain &amp; Markers palette: the pieces off the battlefield (core OffBoardPalette), in Manual. */
  public void classicPalette() {
    Game g = c.game();
    if (g == null || !(g.anyManual() && c.atTable())) { flash(I18n.t("ui.v4tb.paletteManual")); return; }
    board.offBoard.toggle(this);
  }
  /** Classic Vassal's Draw 1 &amp; end turn (F12): the phase's finish button, as F12. */
  public void classicFinish() { finishKey(); }
  /** Classic Vassal's Card Manifest: the Command cards, where each copy is. */
  public void classicManifest() { CardManifest.toggle(this, c::game, this::faceUp, this::manifestViewer, this::handOf); }
  /** The hand this screen shows for side s: in a scenario's four-player game, the army this player commands there (one of
   *  his own army's, never his partner's; one person holding both: the army deciding now). */
  java.util.List<Card> handOf(Side s) { Game g = c.game(); return g == null ? java.util.Collections.<Card>emptyList() : handOf(g, s); }
  java.util.List<Card> handOf(Game g, Side s) {
    ccaue.engine.Allies al = g.allies();
    return al == null ? g.hand(s) : al.hand(armyShown(g, s));
  }
  /** Four players: the army whose hand this screen shows for side s. */
  String armyShown(Game g, Side s) { ccaue.engine.Allies al = g.allies(); return al == null ? null : al.armyForSeats(g, s, c.seats(s)); }
  /** Who is looking, for the card manifest (core v0.214.0): the sides this computer plays, observer, pass and play, and which
   *  hands show face up now. Any change rebuilds the list at once, so nothing of the last viewer's list stays on screen. */
  String manifestViewer() {
    if (c.game() == null) return "";
    return (c.isObserver() ? "observer" : (c.canAct(Side.TOP) ? "T" : "") + (c.canAct(Side.BOTTOM) ? "B" : ""))
        + "|pp=" + passPlay() + "|up=" + faceUp(Side.TOP, null) + "," + faceUp(Side.BOTTOM, null)
        + (c.game().allies() == null ? "" : "|army=" + armyShown(c.game(), Side.TOP) + "," + armyShown(c.game(), Side.BOTTOM));   // four players: another army's hand is another viewer
  }
  /** Classic Vassal's Charts: the player aids (F1). */
  public void classicCharts() { PlayerAids.toggle(this); }
  /** Classic Vassal's Lost Blocks button: the game's figures (blocks, units and Leaders lost), in the player aids. */
  public void classicLost() { PlayerAids.showStats(this); }
  /** Classic Vassal's game clocks button: hold both clocks or start them again (as F8 and a click on the army bar's
   *  time); only a game that keeps clocks has them. */
  public void classicClocks() { if (c.game() == null || c.clockText(Side.TOP) == null) { flash(I18n.t("ui.v4tb.clocksNone")); return; } c.toggleClocks(); leftBar.repaint(); rightBar.repaint(); }
  /** Classic Vassal's Notes: the battle's notes. */
  public void classicNotes() { BattleNotes.show(this, c.game()); }

  void finishKey() {
    String done = I18n.t("ui.panel.doneOrdering");
    for (Component x : answers()) {
      if (!(x instanceof JButton) || !x.isVisible() || !x.isEnabled()) continue;
      String t = ccue.ui.PromptKit.text((JButton) x);
      if (t.equals(I18n.t("ui.panel.finishMovement")) || t.equals(I18n.t("ui.panel.finishCombat")) || t.equals(I18n.t("ui.panel.respond.END_TURN")) || t.equals(done)) { ((JButton) x).doClick(); return; }
    }
  }
  @Override public void addNotify() { super.addNotify(); if (fnKeys != null) fnKeys.start(); if (undoKeys != null) KeyboardFocusManager.getCurrentKeyboardFocusManager().addKeyEventDispatcher(undoKeys); }
  @Override public void removeNotify() { if (ccue.ui.BattlefieldWindow.holds(centre)) ccue.ui.BattlefieldWindow.close(false); if (fnKeys != null) fnKeys.stop(); if (undoKeys != null) KeyboardFocusManager.getCurrentKeyboardFocusManager().removeKeyEventDispatcher(undoKeys); if (handOver != null) handOver.dispose(); ccue.ui.CardManifest.closeAll(); super.removeNotify(); }
  /** A message in the prompt bar for a few seconds, without the error beep. */
  /** F8 (core v0.206.0 "F8 holds the clocks"): pause or resume the player clocks, told to the table; a game without
   *  clocks says so. The comment is on Ctrl/Cmd+J and Shift+F8. */
  void holdClocks() {
    Game g = c.game(); if (g == null) return;
    Side any = g.active() == null ? Side.BOTTOM : g.active();
    if (c.clockText(any) != null) { c.toggleClocks(); repaint(); } else note(I18n.t("ui.clock.noneF8"));
  }
  public void note(String s) { flashText = s; flashUntil = System.currentTimeMillis() + 5000; if (c.game() != null) refreshPrompt(); }
  /** The host's header for the debug details (VASSAL: module, VASSAL, Java and OS versions). */
  public static java.util.function.Supplier<String> debugHeader = () -> "CCA UE (stand-alone)";
  static final int DEBUG_LINES = 25;
  /** Debug details: what the module and the game are, the decision in hand, the last log lines and every action. */
  /** The comment window (Ctrl/Cmd+J, More…): set by the module (test reports and comments; Mark, 16 Nov 2026). */
  public static Runnable comment;
  /** Opens What I've changed (set by the module). */
  public static Runnable changedSettings;
  public static String debugText(Game g) {
    Decision d = g.decision();
    String dec = d == null ? null : d.kind + " for " + d.side + (d.msg != null ? " (" + d.msg.key + ")" : "") + "\n  options: " + d.options;
    List<Msg> lm = g.logMsgs(); List<String> last = new ArrayList<>();
    for (Msg x : lm.subList(Math.max(0, lm.size() - DEBUG_LINES), lm.size())) {
      String t; try { t = I18n.r(g, x); } catch (RuntimeException e) { t = x.key; }
      last.add(t.replaceAll("<[^>]+>", ""));
    }
    StringBuilder sb = new StringBuilder(debugHeader.get()).append("\n\n");
    sb.append("Scenario: ").append(g.scenario.code).append(" ").append(g.scenario.name).append("\n");
    sb.append("Options: ").append(new TreeSet<>(g.options())).append("\n");
    sb.append("Turn ").append(g.turn()).append(", ").append(g.active()).append(", phase ").append(g.phase()).append("\n");
    if (dec != null) sb.append("Decision: ").append(dec).append("\n");
    sb.append(Magnifier.debugLine()).append("\n");   // core v0.206.0: what the hover box last showed and painted
    sb.append("\nLast ").append(last.size()).append(" log lines:\n");
    for (String l : last) sb.append("  ").append(l).append("\n");
    List<String> h = g.encodedHistory();
    sb.append("\nActions (").append(h.size()).append(", for replay):\n");
    for (String e : h) sb.append(e).append("\n");
    return sb.toString();
  }
  public static void copyDebug(Game g) { Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new java.awt.datatransfer.StringSelection(debugText(g)), null); }
  /** An action refused after a check in the background (the module's secure dice): flashed as one refused at once. */
  public void refused(Throwable ex) { flash(I18n.err(c.game(), ex)); }
  void flash(String s) { flashText = s; flashUntil = System.currentTimeMillis() + 4000; if (c.game() != null) refreshPrompt(); Toolkit.getDefaultToolkit().beep(); }

  /** The log shows which rolls and draws were secured once the game has any (online play, the dice service). */
  boolean logSecure;
  /** The last action's entries are highlighted; the tag of that highlight. */
  Object lastHighlight; int lastHistory = -1;
  /** Each log line's place in the pane: {offset, message index} (for the bands). */
  final List<int[]> logSpans = new ArrayList<>();
  static final SimpleAttributeSet ROLL_STYLE = new SimpleAttributeSet(), INDEX_STYLE = new SimpleAttributeSet();
  static {
    StyleConstants.setBold(ROLL_STYLE, true); StyleConstants.setForeground(ROLL_STYLE, new Color(0x1a4a1a)); StyleConstants.setFontSize(ROLL_STYLE, 11);
    StyleConstants.setForeground(INDEX_STYLE, new Color(0x8a8070)); StyleConstants.setFontSize(INDEX_STYLE, 10);
  }
  /** Shows battle log line i (the Dice record's rows): scrolled to and highlighted for a moment. */
  public void showLogLine(int i) {
    for (int k = 0; k < logSpans.size(); k++) {
      if (logSpans.get(k)[1] != i) continue;
      int from = logSpans.get(k)[0], to = k + 1 < logSpans.size() ? logSpans.get(k + 1)[0] : log.getDocument().getLength();
      if (logWin != null && !logWin.isVisible()) logWin.setVisible(true);
      try {
        java.awt.geom.Rectangle2D r = log.modelToView2D(from);
        if (r != null) log.scrollRectToVisible(r.getBounds());
        Object h = log.getHighlighter().addHighlight(from, Math.max(from, to - 1), new javax.swing.text.DefaultHighlighter.DefaultHighlightPainter(new Color(0xbfe0ff)));
        javax.swing.Timer t = new javax.swing.Timer(2500, e -> log.getHighlighter().removeHighlight(h)); t.setRepeats(false); t.start();
      } catch (BadLocationException ignored) { }
      return;
    }
  }
  /** The Dice record (core DiceRecord; standards "Dice record"): one row for every action that rolled or drew. */
  /** More… › Display options: every display option, a sub-option under its parent with the └ mark and greyed while the
   *  parent is off, ticks that contradicted each other as one choice of several (core standard of 14 Dec 2026, "Sub-options
   *  marked under their parent; no contradictory ticks"), and the heavy options greyed with the reason as their hover while
   *  light graphics is on (core v0.97.0, "Light graphics on slow computers"). */
  JMenu displayMenu() {
    JMenu opts = new JMenu(I18n.t("ui.panel.displayOptions"));
    if (ccue.ui.GraphicsPower.light()) {   // the top line says why some are greyed
      JMenuItem li = new JMenuItem(I18n.t("ui.light.menu")); li.setEnabled(false); li.setToolTipText(tipHtml(ViewOptions.lightTip())); opts.add(li); opts.addSeparator();
    }
    for (ViewOptions.Opt o : ViewOptions.Opt.values()) {
      if (ViewOptions.setupOnly(o) || ViewOptions.PARENT.containsKey(o)) continue;   // sub-options come under their parent
      if (o == ViewOptions.Opt.CARD_ZOOM) {   // Enlarge cards on hover: Automatic, Always, Never (core CardZoom; Mark, 31 Dec 2026)
        JMenu z = new JMenu(I18n.t("ui.cardZoom.label")); z.setToolTipText(tipHtml(I18n.t("ui.cardZoom.tip"))); ButtonGroup zg = new ButtonGroup();
        for (ccue.ui.CardZoom.Mode mode : ccue.ui.CardZoom.Mode.values()) {
          JRadioButtonMenuItem it = new JRadioButtonMenuItem(I18n.t("ui.cardZoom." + mode.name()), mode == ccue.ui.CardZoom.mode());
          it.addActionListener(ev -> { ccue.ui.CardZoom.set(mode); if (cardZoomSaver != null) cardZoomSaver.accept(mode); }); zg.add(it); z.add(it);
        }
        opts.add(z);
        continue;
      }
      if (o == ViewOptions.Opt.CARD_HINT) {   // Played card: how to put it away: On hover, Always, Off (core CardLanding.Hint; Mark, 31 Dec 2026)
        JMenu z = new JMenu(I18n.t("ui.cardHint.label")); z.setToolTipText(tipHtml(I18n.t("ui.cardHint.tip"))); ButtonGroup zg = new ButtonGroup();
        for (ccue.ui.CardLanding.Hint mode : ccue.ui.CardLanding.Hint.values()) {
          JRadioButtonMenuItem it = new JRadioButtonMenuItem(I18n.t("ui.cardHint." + mode.name()), mode == ccue.ui.CardLanding.hint);
          it.addActionListener(ev -> { ccue.ui.CardLanding.hint = mode; if (cardHintSaver != null) cardHintSaver.accept(mode); board.repaint(); }); zg.add(it); z.add(it);
        }
        opts.add(z);
        continue;
      }
      if (ViewOptions.RETIRED.contains(o)) continue;   // (the old Unit details ticks: not offered)
      if (o == ViewOptions.Opt.UNIT_SUMMARY_ON_HOVER) { JMenuItem it = optionItem(o, false); it.setToolTipText(tipHtml(I18n.t("ui.unitDetails.summaryTip"))); opts.add(it); continue; }
      ViewOptions.Several sv = ViewOptions.Several.of(o);
      if (sv != null) {
        if (!sv.listedAt(o) || sv.sub()) continue;
        opts.add(severalMenu(sv, false));
        if (sv == ViewOptions.Several.FIGHTS) opts.add(severalMenu(ViewOptions.Several.CLOSEUP_STYLE, true));   // the close-up's style under it
        continue;
      }
      opts.add(optionItem(o, false));
      for (java.util.Map.Entry<ViewOptions.Opt, ViewOptions.Opt> e : ViewOptions.PARENT.entrySet()) if (e.getValue() == o) opts.add(optionItem(e.getKey(), true));
    }
    if (changedSettings != null) {   // every saved setting away from its default, with Reset (core ChangedSettings, v0.128.0)
      opts.addSeparator();
      JMenuItem ch = new JMenuItem(I18n.t("ui.changed.menu")); ch.setToolTipText(I18n.t("ui.changed.menuTip"));
      ch.addActionListener(e -> changedSettings.run()); opts.add(ch);
    }
    return opts;
  }
  static final String SUB_MARK = "\u2514 ";
  /** Saves the Enlarge cards on hover choice made in the Display options menu (the module's preference). */
  public static java.util.function.Consumer<ccue.ui.CardZoom.Mode> cardZoomSaver;
  public static java.util.function.Consumer<ccue.ui.CardLanding.Hint> cardHintSaver;
  static String tipHtml(String t) { return "<html><body style='width:340px'>" + t + "</body></html>"; }
  /** One option: a tick, or a choice of two (standards, "The same option, the same words"); a sub-option marked. */
  JMenuItem optionItem(ViewOptions.Opt o, boolean sub) {
    boolean heavyOff = ViewOptions.heavyOff(o), flatView = o == ViewOptions.Opt.TILT && !ViewOptions.tiltView(), enabled = !heavyOff && !flatView && (!sub || ViewOptions.parentOn(o));
    Object[] ch = ViewOptions.choice(o);
    JMenuItem item;
    if (ch != null) {
      JMenu m = new JMenu((sub ? SUB_MARK : "") + I18n.t((String) ch[1])); ButtonGroup bg = new ButtonGroup();
      for (int k = 0; k < 2; k++) { boolean on = k == 0; JRadioButtonMenuItem it = new JRadioButtonMenuItem(I18n.t((String) ch[2 + k]), ViewOptions.raw(o) == on); it.addActionListener(ev -> ViewOptions.set(o, on)); bg.add(it); m.add(it); }
      if (I18n.has(ch[1] + "Tip")) m.setToolTipText(tipHtml(I18n.t(ch[1] + "Tip")));
      item = m;
    } else {
      JCheckBoxMenuItem it = new JCheckBoxMenuItem((sub ? SUB_MARK : "") + o.text(), ViewOptions.on(o)); it.addActionListener(ev -> ViewOptions.set(o, it.isSelected()));
      item = it;
    }
    item.setEnabled(enabled);
    if (heavyOff) item.setToolTipText(tipHtml(ViewOptions.lightTip()));
    else if (flatView) item.setToolTipText(tipHtml(I18n.t("ui.tilt.notLabels")));
    return item;
  }
  /** A choice of several, one radio item each; a heavy choice greyed under light graphics. */
  JMenu severalMenu(ViewOptions.Several sv, boolean sub) {
    JMenu m = new JMenu((sub ? SUB_MARK : "") + I18n.t(sv.label)); ButtonGroup bg = new ButtonGroup();
    String now = sv.mode();
    for (String mode : sv.modes) {
      JRadioButtonMenuItem it = new JRadioButtonMenuItem(sv.text(mode), mode.equals(now));
      if (sv.heavyOff(mode)) { it.setEnabled(false); it.setToolTipText(tipHtml(ViewOptions.lightTip())); }
      else if (sv == ViewOptions.Several.FIGHTS && "BALLOONS".equals(mode) && ViewOptions.on(ViewOptions.Opt.TILT)) { it.setEnabled(false); it.setToolTipText(tipHtml(I18n.t("ui.balloon.notTilted"))); }   // balloons are drawn on the flat board only (Mark, 2 Jan 2027: "they can be disabled for tilted for now"); the choice is kept for the flat board
      it.addActionListener(ev -> { sv.choose(mode, true); refresh(); }); bg.add(it); m.add(it);
    }
    if (I18n.has(sv.label + "Tip")) m.setToolTipText(tipHtml(I18n.t(sv.label + "Tip")));
    m.setEnabled(!sub || sv.parentOn());
    return m;
  }

  public void diceRecord() {
    Game g = c.game(); if (g == null) return;
    ccue.ui.DiceRecord.open(SwingUtilities.getWindowAncestor(this), DICE_KEY, I18n::t, () -> diceRows(c.game()), this::showLogLine, null);
  }
  static final String DICE_KEY = "cca.diceRecord";
  /** The Dice record's rows, from the history and the log, numbers used by undone actions as rows of their own. */
  static List<ccue.ui.DiceRecord.Row> diceRows(Game g) {
    List<ccue.ui.DiceRecord.Row> out = new ArrayList<>(); if (g == null) return out;
    List<Msg> lm = g.logMsgs();
    Map<Integer, List<Integer>> lines = new HashMap<>();
    for (int i = 0; i < lm.size(); i++) if (!lm.get(i).key.equals("log.turn")) lines.computeIfAbsent(g.logStep(i), k -> new ArrayList<>()).add(i);
    for (int step = 0; step < g.historySize(); step++) {
      char how = g.randomAt(step); if (how == ' ') continue;
      List<Integer> ls = lines.getOrDefault(step, Collections.emptyList());
      int line = ls.isEmpty() ? -1 : ls.get(0);
      StringBuilder what = new StringBuilder();
      for (int j : ls) if (g.logMark(j) != ' ' || hasDice(lm.get(j))) { if (what.length() > 0) what.append("  \u00b7  "); what.append(plainLine(g, lm.get(j))); }
      if (what.length() == 0 && step == 0) what.append(I18n.t("ui.dice.deal"));   // the start: the decks shuffled, the hands dealt
      if (what.length() == 0) for (int j : ls) { if (what.length() > 0) what.append("  \u00b7  "); what.append(plainLine(g, lm.get(j))); }
      if (what.length() == 0) { what.append(I18n.t("ui.dice.hiddenDraw")); for (int i = 0; i < lm.size() && g.logStep(i) <= step; i++) if (g.logStep(i) >= 0) line = i; }
      int n = g.serviceNAt(step);
      ccue.ui.DiceRecord.Status st = how == 'L' ? ccue.ui.DiceRecord.Status.LOCAL : n > 0 ? ccue.ui.DiceRecord.Status.SERVICE : ccue.ui.DiceRecord.Status.BOTH;
      Side s = g.stepActor(step);
      out.add(new ccue.ui.DiceRecord.Row(n, n, line, st, s == null ? "" : I18n.side(g, s), g.stepIndex(step), what.toString()));
    }
    return ccue.ui.DiceRecord.withGaps(out, I18n::t);
  }
  static String plainLine(Game g, Msg m) {
    ccaue.engine.Text.PLAIN.set(Boolean.TRUE);
    try { return I18n.r(g, m).replaceAll("[\u0001-\u0004]", ""); } finally { ccaue.engine.Text.PLAIN.set(Boolean.FALSE); }
  }
  final LogBands logBands = new LogBands(log);
  static final javax.swing.text.Highlighter.HighlightPainter LAST = new javax.swing.text.DefaultHighlighter.DefaultHighlightPainter(new Color(0xffe9a8));
  /** The battle log waits for the dice too (core standard "The board never runs ahead of the game"; Mark, 25 Nov 2026,
   *  "why wait?"): the lines of a step that rolled, and of the steps after it, appear once the battlefield has shown
   *  that step's dice, hits and falling blocks (at most COMBAT_HOLD_MAX later). */
  int logHoldFrom = -1; long logHoldSince, logHoldUntil; Game logHoldGame;
  final javax.swing.Timer logHoldTimer = new javax.swing.Timer(120, e -> logHoldTick());
  void logHoldTick() {
    Game g = c.game();
    if (g == null || logHeldTo(g) < 0) { ((javax.swing.Timer) logHoldTimer).stop(); if (g != null) { appendLog(g); refreshUndoText(g); } }
  }
  /** The first log line still held back, or -1 when nothing is. */
  int logHeldTo(Game g) {
    if (logHoldFrom < 0 || g != logHoldGame) return -1;
    if (g.historySize() <= logHoldFrom || !board.showingResults() || Clock.now() - logHoldSince > BoardCanvas.COMBAT_HOLD_MAX) { logHoldFrom = -1; return -1; }
    List<Msg> l = g.logMsgs();
    for (int i = 0; i < l.size(); i++) if (g.logStep(i) >= logHoldFrom) return i;
    return -1;
  }
  void noteLogHold(Game g) {
    if (board.stepRolled && board.showingResults()) {
      long now = Clock.now();   // an earlier hold whose battle has been shown (its timer not yet run) ends: this step's hold starts
      if (logHoldFrom >= 0 && (g != logHoldGame || now >= logHoldUntil || now - logHoldSince > BoardCanvas.COMBAT_HOLD_MAX)) logHoldFrom = -1;
      if (logHoldFrom < 0) { logHoldFrom = g.historySize() - 1; logHoldSince = now; logHoldGame = g; }
      logHoldUntil = Math.max(board.resultsAt, now + 1);
      logHoldTimer.start();
    }
  }
  void refreshUndoText(Game g) { undoRedo.refresh(g.historySize(), lastStepText(g)); refreshReset(g); }
  /** Each step's phase key for Reset: its turn and the phase it was taken in. */
  static Object stepKey(Game g, int i) { return g.stepTurn(i) + ":" + g.stepPhase(i); }
  /** The game as core's Back and Reset see it (the strip's buttons and the toolbar's Reset follow the same rule). */
  final ccue.ui.BackReset.Host backHost = new ccue.ui.BackReset.Host() {
    public int size() { Game g = c.game(); return g == null ? 0 : g.historySize(); }
    public Object stepKey(int i) { return GamePanel.stepKey(c.game(), i); }
    public Object nowKey() { Game g = c.game(); return g.turn() + ":" + g.phase(); }
    public boolean revealed(int i) { return c.game().stepRevealed(i); }
    public boolean fixed(int i) { return c.game().stepCorrection(i); }
    public boolean canUndo() { Game g = c.game(); return g != null && c.canUndo() && tourStep < 0 && g.phase() != Game.Phase.OVER; }
    public void undo() { c.requestUndo(); }
    public String undoWhyNot() { return c.undoWhyNot(); }
  };
  static final ccue.ui.Strings WORDS = (k, a) -> I18n.has(k) ? I18n.t(k, a) : null;
  /** Reset then ◀ Back in the prompt strip, before the way on (core v0.180.0 BackReset; Mark, 30 Dec 2026, "the unorder
   *  buttons are not helpful. Look for the Back / Reset button approach used by CCN", then "back-reset. approved."). */
  void backAndReset() {
    if (c.isObserver()) return;
    for (JButton b : ccue.ui.BackReset.add(backHost, WORDS, (label, r) -> button(label, r, ccue.ui.PromptKit.Role.DECLINE, null), () -> { board.selected = null; refresh(); }))
      b.putClientProperty(BEFORE_WAY_ON, Boolean.TRUE);
  }
  /** Reset and Back stand just before the way on, as in the approved picture (the other answers keep their order). */
  static final String BEFORE_WAY_ON = "ccaue.beforeWayOn";
  static List<JButton> wayOnLast(List<JButton> ordered) {
    List<JButton> out = new ArrayList<>(), rest = new ArrayList<>();
    for (JButton b : ordered) (Boolean.TRUE.equals(b.getClientProperty(BEFORE_WAY_ON)) ? out : rest).add(b);
    out.addAll(rest); return out;
  }
  void refreshReset(Game g) {
    int n = g.historySize(), t = ccue.ui.BackReset.resetTarget(backHost);
    boolean on = t < n && backHost.canUndo();
    String why = c.undoWhyNot(), now = g.turn() + ":" + g.phase();
    String tip = on ? I18n.t(ccue.ui.BackReset.previous(n, i -> stepKey(g, i), now) ? "ui.reset.prevTip" : t > ccue.ui.BackReset.phaseStart(n, i -> stepKey(g, i), now) ? "ui.reset.partTip" : "ui.reset.tip")
        : n <= 1 ? I18n.t("ui.reset.none") : why != null && !why.isEmpty() ? why : I18n.t("ui.reset.limit");
    reset.setEnabled(on);
    reset.setToolTipText(ccue.ui.UndoRedo.tip(I18n.t("ui.reset.name"), tip, I18n.t("ui.reset.rule")));
  }
  /** Reset: Undo, step by step, back to where this phase (or the one just finished) began. */
  void resetPhase() {
    if (c.game() == null) return;
    ccue.ui.BackReset.reset(backHost);
    refresh();
  }
  void appendLog(Game g) {
    List<Msg> l = g.logMsgs();
    boolean sec = g.secureGame();
    if (l.size() < logShown || sec != logSecure) { log.setText(""); logShown = 0; logSecure = sec; lastHighlight = null; logSpans.clear(); }
    int held = logHeldTo(g); if (held >= 0 && held < logShown) held = -1;
    final int upTo = held >= 0 ? held : l.size();
    StyledDocument doc = log.getStyledDocument();
    int start = doc.getLength();
    ccaue.engine.Text.LOG.set(Boolean.TRUE);   // coordinates always in the log pane (standards, "The battle log")
    try {
    for (int i = logShown; i < upTo; i++) {
      Msg m = l.get(i);
      String k = m.key;
      logSpans.add(new int[] { doc.getLength(), i });
      try {
        if (k.equals("log.turn")) {   // the turn divider: a bar in the side's colour
          Side sd = LogIcons.arg(m, Side.class);
          SimpleAttributeSet bar = new SimpleAttributeSet();
          StyleConstants.setIcon(bar, new LogIcons.TurnBar(log, sd == null ? new Color(0x5a3e10) : board.sideColor(sd), I18n.r(g, m)));
          if (doc.getLength() > 0) doc.insertString(doc.getLength(), "\n", new SimpleAttributeSet());
          doc.insertString(doc.getLength(), " ", bar);
          doc.insertString(doc.getLength(), "\n", new SimpleAttributeSet());
          continue;
        }
        char mark = sec ? g.logMark(i) : ' ';
        int st = g.logStep(i); boolean firstOfStep = st >= 0 && (i == 0 || g.logStep(i - 1) != st);
        int sn = sec && firstOfStep ? g.serviceNAt(st) : 0;   // the Fair Play roll's number after the padlock (core standards "Dice record")
        if (sn > 0 && mark == ' ') mark = 'S';
        if (mark != ' ') icon(doc, mark == 'S' ? SecureIcon.LOCK : SecureIcon.WARN);   // secured roll or draw (padlock) or not
        if (sn > 0) doc.insertString(doc.getLength(), sn + " ", ROLL_STYLE);
        Icon act = LogIcons.action(g, m), unit = LogIcons.piece(g, m);
        if (act != null) icon(doc, act);
        if (unit != null && !k.equals("log.plays")) icon(doc, unit);
        int lineAt = doc.getLength();
        SimpleAttributeSet a = new SimpleAttributeSet();
        if (k.startsWith("log.override")) { StyleConstants.setBold(a, true); StyleConstants.setForeground(a, new Color(0xb01010)); }
        else if (k.equals("log.banner") || k.equals("log.wins") || k.equals("log.draw")) { StyleConstants.setBold(a, true); StyleConstants.setForeground(a, new Color(0x1a5a1a)); }
        else if (k.equals("log.eliminated") || k.equals("log.leaderEliminated")) { StyleConstants.setBold(a, true); StyleConstants.setForeground(a, new Color(0x8a1a1a)); }
        else if (k.equals("log.plays") || k.equals("log.epicField") || k.equals("log.epicInspired") || k.equals("log.epicArmy")) StyleConstants.setBold(a, true);
        if (LogBands.significant(k)) StyleConstants.setBold(a, true);   // cards played, banners, losses: bold for good (CCN UE #183)
        if (hasDice(m)) {   // dice as die faces; the text between them as it is
          String[] parts = I18n.r(g, withDiceMarks(m)).split("\u0001", -1);
          for (int j2 = 0; j2 < parts.length; j2++) {
            if (j2 % 2 == 0) { doc.insertString(doc.getLength(), parts[j2], a); continue; }
            for (String f : parts[j2].split(",")) if (!f.isEmpty()) icon(doc, LogIcons.die(Face.valueOf(f)));
          }
        } else doc.insertString(doc.getLength(), I18n.r(g, m), a);
        sideColours(doc, g, m, lineAt);
        // the action's index at the end of the first line of an action that rolled or drew ([t4.57], small and grey), as the Dice record shows it
        if (firstOfStep && g.randomAt(st) != ' ') { String sx = g.stepIndex(st); if (sx != null) doc.insertString(doc.getLength(), "  [" + sx + "]", INDEX_STYLE); }
        doc.insertString(doc.getLength(), "\n", new SimpleAttributeSet());
      } catch (BadLocationException ignored) { }
    }
    } finally { ccaue.engine.Text.LOG.set(Boolean.FALSE); }
    boolean added = upTo > logShown;
    logShown = upTo;
    // what happened since your last action sits on a band that fades over your next action or two (CCN UE #183); before
    // you have acted, or watching, the last action's entries stand out instead (a new action moves the highlight)
    Side viewer = LogBands.viewer(c, g);
    boolean bands = LogBands.hasActed(g, viewer);
    logBands.apply(g, bands ? viewer : null, logSpans);
    if (bands) { if (lastHighlight != null) { log.getHighlighter().removeHighlight(lastHighlight); lastHighlight = null; } lastHistory = -1; }
    else if (added && g.historySize() != lastHistory) {
      if (lastHighlight != null) log.getHighlighter().removeHighlight(lastHighlight);
      try { lastHighlight = log.getHighlighter().addHighlight(start, doc.getLength(), LAST); } catch (BadLocationException e) { lastHighlight = null; }
      lastHistory = g.historySize();
    }
    log.setCaretPosition(doc.getLength());
    if (ccue.ui.OneWindow.get(DICE_KEY) != null) ccue.ui.DiceRecord.refresh(DICE_KEY, () -> diceRows(c.game()));
  }
  /** Names in each side's colour (standards, "The battle log"): every unit, leader and army the line names. */
  void sideColours(StyledDocument doc, Game g, Msg m, int from) throws BadLocationException {
    Map<String, Side> names = new LinkedHashMap<>(); collectNames(g, m, names);
    if (names.isEmpty()) return;
    String text = doc.getText(from, doc.getLength() - from);
    List<String> order = new ArrayList<>(names.keySet()); order.sort((x, y) -> y.length() - x.length());   // longest first ("Roman" inside "Roman Heavy Infantry unit")
    boolean[] done = new boolean[text.length()];
    for (String n : order) {
      if (n.isEmpty()) continue;
      Color c = logColour(names.get(n));
      SimpleAttributeSet a = new SimpleAttributeSet(); StyleConstants.setForeground(a, c);
      for (int at = text.indexOf(n); at >= 0; at = text.indexOf(n, at + n.length())) {
        boolean free = true; for (int q = at; q < at + n.length(); q++) if (done[q]) { free = false; break; }
        if (!free) continue;
        for (int q = at; q < at + n.length(); q++) done[q] = true;
        doc.setCharacterAttributes(from + at, n.length(), a, false);
      }
    }
  }
  void collectNames(Game g, Object o, Map<String, Side> out) {
    if (o instanceof Msg) { for (Object x : ((Msg) o).args) collectNames(g, x, out); return; }
    if (o instanceof Msg.Join) { for (Object x : ((Msg.Join) o).parts) collectNames(g, x, out); return; }
    Piece p = o instanceof Msg.P ? g.piece(((Msg.P) o).id) : o instanceof Piece ? (Piece) o : null;
    if (p != null) { out.put(I18n.piece(g, p), p.side); return; }
    if (o instanceof Side) out.put(I18n.side(g, (Side) o), (Side) o);
  }
  /** A side's colour, dark enough to read on the log's light paper. */
  Color logColour(Side s) {
    Color c = board.sideColor(s);
    for (int i = 0; i < 5 && (0.299 * c.getRed() + 0.587 * c.getGreen() + 0.114 * c.getBlue()) > 95; i++) c = c.darker();
    return c;
  }
  static void icon(StyledDocument doc, Icon ic) throws BadLocationException {
    SimpleAttributeSet a = new SimpleAttributeSet(); StyleConstants.setIcon(a, ic);
    doc.insertString(doc.getLength(), " ", a);
  }
  static boolean hasDice(Object o) {
    if (o instanceof Msg.Dice) return !((Msg.Dice) o).faces.isEmpty();
    if (o instanceof Msg) { for (Object x : ((Msg) o).args) if (hasDice(x)) return true; }
    if (o instanceof Msg.Join) { for (Object x : ((Msg.Join) o).parts) if (hasDice(x)) return true; }
    return false;
  }
  /** The message with each set of dice as \u0001FACE,FACE\u0001 (rendered as icons). */
  static Object withDiceMarks(Object o) {
    if (o instanceof Msg.Dice) { StringBuilder b = new StringBuilder("\u0001"); for (Face f : ((Msg.Dice) o).as(Face.class)) b.append(f.name()).append(','); return b.append('\u0001').toString(); }
    if (o instanceof Msg) { Msg m = (Msg) o; Object[] a = new Object[m.args.length]; for (int i = 0; i < a.length; i++) a[i] = withDiceMarks(m.args[i]); return new Msg(m.key, a); }
    if (o instanceof Msg.Join) { List<Object> l = new ArrayList<>(); for (Object x : ((Msg.Join) o).parts) l.add(withDiceMarks(x)); return Msg.join(l); }
    return o;
  }
  static Msg withDiceMarks(Msg m) { return (Msg) withDiceMarks((Object) m); }

  // ------------------------------------------------------------------ the scenario tour

  /** A new scenario set out: its tour may be shown again. */
  public void resetTour() { tourShown = false; tourStep = -1; }
  void startTour() { if (c.game() != null) { tourStep = 0; refresh(); } }

  /** The tour, made from the scenario itself: the battle and who moves first, each side's forces and hand, then each
   *  special rule. Each step: {hexes to highlight, text}. */
  List<String[]> tourSteps(Game g) {
    Scenario sc = g.scenario; List<String[]> l = new ArrayList<>();
    String date = I18n.text().scenarioPart(sc, "date");
    String name = I18n.text().scenarioPart(sc, "name") + (date == null || date.isEmpty() ? "" : " — " + date);
    l.add(new String[] { "", I18n.t("ui.tour.overview", name, I18n.side(g, sc.first), sc.banners) });
    for (Side s : new Side[] { sc.first, sc.first.other() }) {
      int units = 0, leaders = 0; for (Piece p : g.pieces()) if (p.side == s && !p.gone) { if (p.isLeader()) leaders++; else units++; }
      String t = I18n.t("ui.tour.side", I18n.side(g, s), units, leaders, sc.cards.getOrDefault(s, 0));
      if (sc.commander.containsKey(s) && !sc.commander.get(s).isEmpty()) t += " " + I18n.t("ui.tour.commander", sc.commander.get(s));
      l.add(new String[] { "UNITS:" + s.name(), t });
    }
    if (sc.specialRules.isEmpty()) l.add(new String[] { "", I18n.t("ui.tour.noRules") });
    for (int i = 0; i < sc.specialRules.size(); i++) {
      l.add(new String[] { "RULE:" + i, I18n.t("ui.tour.rule", i + 1, I18n.text().scenarioPart(sc, "rule." + (i + 1))) });
    }
    return l;
  }

  /** The terrain a rule names, lit as its words come up (TourBeats; Mark, 29 Dec 2026). */
  final TourBeats tourBeats = new TourBeats(() -> { if (GamePanel.this.board != null) GamePanel.this.board.repaint(); refreshTourText(); });
  /** The tour step's text with the word being lit in bold (English only: the words are matched in the English rule). */
  void refreshTourText() {
    Game g = c.game(); if (g == null || tourStep < 0) return;
    List<String[]> steps = tourSteps(g); if (tourStep >= steps.size()) return;
    String t = steps.get(tourStep)[1], w = tourBeats.word();
    if (w != null && "en".equals(I18n.language())) t = t.replaceFirst("(?i)\\b" + java.util.regex.Pattern.quote(w) + "\\b", "<b><u>" + w + "</u></b>");
    promptText.setText(I18n.t("ui.panel.tourStep", tourStep + 1, steps.size(), t)); wrapPrompt();
  }
  /** The terrain a special rule speaks of, as tour tokens (as CCN UE 0.1.60: the rule's step lights that terrain). */
  static String ruleTerrain(String en) {
    StringBuilder b = new StringBuilder();
    String[][] words = { { "RIVER", "rivers?|streams?|fords?" }, { "T:HILL", "hills?|hillocks?|ridges?|heights?" }, { "T:FOREST", "forests?|woods?" },
        { "T:MARSH", "marsh(es)?|swamps?" }, { "T:CAMP", "camps?" }, { "T:CITY", "city|cities|towns?|walls?|gates?" },
        { "RAMPART", "ramparts?|fortified|fortifications?|ditch(es)?" }, { "T:SEA", "sea|coast|beach(es)?|lakes?|ocean" }, { "T:BRIDGE", "bridges?" } };
    for (String[] w : words) if (en.matches(".*\\b(" + w[1] + ")\\b.*")) b.append(w[0]).append(' ');
    return b.toString().trim();
  }
  static boolean terrainToken(String tok, Board.Terrain t) {
    switch (tok) {
      case "T:HILL": return t == Board.Terrain.HILL;
      case "T:FOREST": return t == Board.Terrain.FOREST;
      case "T:MARSH": return t == Board.Terrain.MARSH;
      case "T:CAMP": return t == Board.Terrain.CAMP;
      case "T:CITY": return t == Board.Terrain.CITY_WALL || t == Board.Terrain.CITY_GATE || t == Board.Terrain.BUILDINGS;
      case "T:SEA": return t == Board.Terrain.SEACOAST || t == Board.Terrain.WATER;
      case "T:BRIDGE": return t == Board.Terrain.BRIDGE;
      default: return false;
    }
  }
  /** The lesson step's light (LessonWindow): hexes "x,y", "UNITS:side", "LEADERS", "KIND:LI,HI", "SECTION:LEFT" and the
   *  tour's terrain tokens (T:HILL, RIVER, RAMPART); drawn under the play's own highlights, which stay. */
  public String lessonSpec;
  public List<Board.Hex> lessonHexes() {
    List<Board.Hex> l = new ArrayList<>();
    Game g = c.game(); if (g == null || lessonSpec == null || lessonSpec.isEmpty()) return l;
    for (String tok : lessonSpec.trim().split("\\s+")) {
      if (tok.matches("\\d+,\\d+")) { Board.Hex h = Board.parse(tok); if (!l.contains(h)) l.add(h); }
      else if (tok.equals("LEADERS")) { for (Piece p : g.pieces()) if (p.isLeader() && !p.gone && p.hex != null && !l.contains(p.hex)) l.add(p.hex); }
      else if (tok.startsWith("KIND:")) { Set<String> k = new HashSet<>(Arrays.asList(tok.substring(5).split(","))); for (Piece p : g.pieces()) if (!p.isLeader() && !p.gone && p.hex != null && k.contains(p.kind.name()) && !l.contains(p.hex)) l.add(p.hex); }
      else if (tok.startsWith("SECTION:")) { Board.Flank f = Board.Flank.valueOf(tok.substring(8)); for (Board.Hex h : g.board.allHexes()) if (g.board.flanks(h, c.viewSide()).contains(f) && !l.contains(h)) l.add(h); }
      else if (tok.equals("RIVER")) { for (Board.Hex h : g.board.allHexes()) { Board.Terrain t = g.board.terrain(h); if ((t == Board.Terrain.RIVER || t == Board.Terrain.FORDABLE_RIVER || t == Board.Terrain.BRIDGE) && !l.contains(h)) l.add(h); } }
      else if (tok.startsWith("T:")) { for (Board.Hex h : g.board.allHexes()) if (terrainToken(tok, g.board.terrain(h)) && !l.contains(h)) l.add(h); }
      else if (tok.equals("RAMPART")) { for (Board.Hex h : g.board.allHexes()) if ((g.board.hasRamparts(h) || g.wall(h)) && !l.contains(h)) l.add(h); }
      else if (tok.startsWith("UNITS:")) { Side sd = Side.valueOf(tok.substring(6)); for (Piece p : g.pieces()) if (p.side == sd && !p.gone && p.hex != null && !p.isLeader() && !l.contains(p.hex)) l.add(p.hex); }
    }
    return l;
  }
  /** A river's exceptions flashing in the current tour step (TourBeats), and how strongly. */
  public List<Board.Hex> tourFlash() { return tourStep < 0 ? Collections.emptyList() : tourBeats.flash(); }
  public double tourFlashPulse() { return tourBeats.pulse(); }
  /** Hexes highlighted by the current tour step. */
  public List<Board.Hex> tourHexes() {
    List<Board.Hex> l = new ArrayList<>();
    Game g = c.game(); if (g == null || tourStep < 0) return l;
    List<String[]> steps = tourSteps(g); if (tourStep >= steps.size()) return l;
    for (String tok : steps.get(tourStep)[0].split("\\s+")) {
      if (tok.startsWith("RULE:")) l.addAll(tourBeats.hexes());   // the terrain the rule names, each in step with its words
      else if (tok.equals("RIVER")) { for (Board.Hex h : g.board.allHexes()) { Board.Terrain t = g.board.terrain(h); if (t == Board.Terrain.RIVER || t == Board.Terrain.FORDABLE_RIVER || t == Board.Terrain.BRIDGE) l.add(h); } }
      else if (tok.startsWith("T:")) { for (Board.Hex h : g.board.allHexes()) if (terrainToken(tok, g.board.terrain(h)) && !l.contains(h)) l.add(h); }
      else if (tok.equals("RAMPART")) { for (Board.Hex h : g.board.allHexes()) if ((g.board.hasRamparts(h) || g.wall(h)) && !l.contains(h)) l.add(h); }
      else if (tok.startsWith("UNITS:")) { Side sd = Side.valueOf(tok.substring(6)); for (Piece p : g.pieces()) if (p.side == sd && !p.gone && p.hex != null && !l.contains(p.hex)) l.add(p.hex); }
    }
    return l;
  }

  // ------------------------------------------------------------------ prompt bar

  /** Wrap the prompt's question to the room beside the answers, never under them; when it would take more than two lines
   *  there (or the answers leave less than 220 px) the answers go on a row of their own under it (core PromptWrap, standards
   *  row "The prompt's question never lies under its answers", v0.259.0; until then the width was floored at 220 px even
   *  when the answers left less, which could cut the question). */
  void wrapPrompt() {
    String t = promptText.getText(); if (t == null) return;
    String inner = t.startsWith("<html>") ? t.replaceFirst("^<html>(<div[^>]*>)?", "").replaceFirst("(</div>)?</html>$", "") : t;
    int gap = ccue.ui.PromptKit.GAP;
    int full = (prompt.getWidth() > 0 ? prompt.getWidth() : Math.max(600, getWidth() - 360))
        - (promptExtras.getComponentCount() > 0 ? promptExtras.getPreferredSize().width + gap : 0)
        - (promptTag.isVisible() ? promptTag.getPreferredSize().width + gap : 0)
        - (promptCard.getIcon() != null ? promptCard.getPreferredSize().width + gap : 0) - 3 * gap - 40;
    boolean answers = fixed.getComponentCount() > 0;
    int beside = full - (answers ? fixed.getPreferredSize().width + gap : 0);
    ccue.ui.PromptWrap.Fit f = ccue.ui.PromptWrap.fit(promptText, inner, beside, full, answers, 2);
    stackPrompt(f.stack);
  }
  /** The answers beside the question (false) or on a row of their own under it (true). */
  void stackPrompt(boolean under) {
    BorderLayout l = (BorderLayout) promptRow.getLayout();
    boolean now = l.getLayoutComponent(BorderLayout.SOUTH) == fixed;
    if (now == under) return;
    promptRow.remove(fixed);
    promptRow.add(fixed, under ? BorderLayout.SOUTH : (answersLeft ? BorderLayout.WEST : BorderLayout.EAST));
    fixed.setBorder(under ? new EmptyBorder(4, 0, 0, 0) : null);
    promptRow.revalidate();
  }
  void donePrompt() { stepTag(); manualBadge(); bubbleUpdate(); fixButtons(); wrapPrompt(); prompt.revalidate(); prompt.repaint(); }
  // ------------------------------------------------------------------ choices beside the unit (core ChoiceBubble)
  /** Decisions about one unit whose buttons go beside it on the battlefield (core standard "Choices beside the unit"); the
   *  bar keeps the line of text. */
  public static final java.util.EnumSet<Kind> BUBBLE_KINDS = java.util.EnumSet.of(Kind.RESPOND, Kind.BATTLE_BACK, Kind.IGNORE_FLAGS, Kind.BONUS_ATTACK, Kind.ADVANCE, Kind.LEADER_CHECK, Kind.FIRE_OR_CLOSE);
  final JPanel bubble = ccue.ui.ChoiceBubble.panel();
  /** The bubble's answers held in their places through a run of questions about one unit (core ChoiceBubble.Held). */
  final ccue.ui.ChoiceBubble.Held held = new ccue.ui.ChoiceBubble.Held();
  Board.Hex bubbleHex;
  /** Moves this decision's buttons from the bar into the bubble beside its unit, or puts the bubble away. */
  void bubbleUpdate() {
    ccue.ui.ChoiceBubble.hide(bubble); bubbleHex = null;
    Game g = c.game(); Decision d = g == null ? null : g.decision();
    if (!ViewOptions.on(ViewOptions.Opt.CHOICE_BUBBLE) || d == null || !BUBBLE_KINDS.contains(d.kind)) held.end();
    if (!ViewOptions.on(ViewOptions.Opt.CHOICE_BUBBLE) || d == null || d.side == null || !c.canAct(d.side) || c.isObserver() || !BUBBLE_KINDS.contains(d.kind) || tourStep >= 0 || flashText != null) return;
    Board.Hex h = null;
    Piece sp = d.subject != 0 ? g.piece(d.subject) : null;
    if (sp != null && !sp.gone && sp.hex != null) h = sp.hex;
    for (Integer id : d.pieces) { if (h != null) break; Piece p = g.piece(id); if (p != null && !p.gone && p.hex != null) h = p.hex; }
    List<JButton> bs = new ArrayList<>(); for (Component x : promptButtons.getComponents()) if (x instanceof JButton) bs.add((JButton) x);
    // the answers in fixed places beside the unit, the bubble's side and size kept while the run lasts (core ChoiceBubble.Held)
    if (h == null || !held.show(d.kind.name() + ":" + d.side, h, answersLeft, ccue.ui.ChoiceBubble.answerOrder(bs, answersLeft), bubble, board)) { held.end(); return; }
    promptButtons.removeAll();
    bubbleHex = h;
    positionBubble();
  }
  /** Beside the unit, clear of it and of the hexes the choice is about, inside the battlefield's window; after each paint,
   *  so it follows a zoom or a pan. */
  void positionBubble() {
    if (bubbleHex == null || bubble.getParent() != board) return;
    Dimension ps = bubble.getPreferredSize();
    java.awt.geom.Point2D cc = board.centre(bubbleHex);
    java.awt.geom.Point2D sc0 = board.toScreen(cc.getX(), cc.getY()); double sx = sc0.getX(), sy = sc0.getY(), rr = BoardCanvas.R * board.scaleAt(cc);
    List<java.awt.geom.Point2D> keep = new ArrayList<>(); keep.add(sc0);
    Game g = c.game(); Decision d = g == null ? null : g.decision();
    if (d != null) for (Board.Hex hx : d.hexes) { java.awt.geom.Point2D q = board.centre(hx); keep.add(board.toScreen(q.getX(), q.getY())); }
    Rectangle r = held.place(ps, sx, sy, rr, keep, board.getWidth(), board.getHeight());
    if (!r.equals(bubble.getBounds())) { bubble.setBounds(r); bubble.validate(); }
  }
  /** #32: the prompt starts with "[Army: Manual]" for each army playing in Manual. */
  void manualBadge() {
    Game g = c.game(); if (g == null || !g.anyManual() || flashText != null) return;
    StringBuilder b = new StringBuilder();
    if (g.allManual()) { boolean sup = false; for (Side s : Side.values()) sup |= g.supervised(s); b.append('[').append(I18n.t("ui.manual.badgeAll")).append(sup ? " · " + I18n.t("ui.manual.supervised") : "").append("] "); }
    else for (Side s : Side.values()) if (g.manual(s)) b.append('[').append(I18n.t("ui.manual.badge", I18n.side(g, s))).append(g.supervised(s) ? " · " + I18n.t("ui.manual.supervised") : "").append("] ");
    String t = promptText.getText(); boolean html = t.startsWith("<html>");
    if (!t.contains(b.toString().trim())) promptText.setText((html ? "<html>" : "") + BattleNotes.esc(b.toString()) + (html ? t.substring(6) : t));
  }

  // ---------------------------------------------------------------- banners counted once their battle has been shown
  /** Banners won in a step whose battle the board is still showing (dice in the air, blocks still to fall): the bars and the
   *  banner track count them once it has been (core standard "The board never runs ahead of the game", Mark 25 Nov 2026). */
  private final java.util.Map<Side, Integer> bannersSeen = new java.util.EnumMap<>(Side.class), bannersHeld = new java.util.EnumMap<>(Side.class);
  private int bannersHist = -1;
  private final javax.swing.Timer bannerHold = new javax.swing.Timer(150, e -> bannerHoldTick());
  private void bannerHoldTick() {
    if (board.showingResults()) return;
    bannerHold.stop(); bannersHeld.clear(); leftBar.repaint(); rightBar.repaint(); BannerTrack.refreshAll();
  }
  void noteBanners(Game g) {
    int hs = g.historySize(); boolean step = bannersHist >= 0 && hs > bannersHist && hs - bannersHist <= 3;
    for (Side s : Side.values()) {
      int now = g.banners(s), was = bannersSeen.getOrDefault(s, now);
      if (step && now > was && board.showingResults()) bannersHeld.merge(s, now - was, Integer::sum);
      bannersSeen.put(s, now);
    }
    if (!step) bannersHeld.clear();
    bannersHist = hs;
    if (!bannersHeld.isEmpty() && !bannerHold.isRunning()) bannerHold.start();
  }
  /** Banners of this side not yet counted on the bars (their battle still being shown). */
  int heldBanners(Side s) { return board.film || bannersHeld.isEmpty() || !board.showingResults() ? 0 : bannersHeld.getOrDefault(s, 0); }   // a film flies its banners instead (GameFilm.flights)
  /** Looks again while a choice waits for the dice (BoardCanvas.holdPrompt): its buttons once the board has caught up. */
  final javax.swing.Timer promptHold = new javax.swing.Timer(150, e -> promptHoldTick());
  private void promptHoldTick() {
    Game g = c.game(); Decision d = g == null ? null : g.decision();
    if (d != null && board.holdPrompt(d)) return;
    promptHold.stop(); refreshPrompt(); board.repaint();
  }
  void refreshPrompt() {
    Game g = c.game(); Decision d = g.decision();
    promptButtons.removeAll(); promptCard.setIcon(null);
    List<String[]> steps = tourSteps(g);
    if (tourStep >= 0 && tourStep < steps.size()) {
      int n = steps.size();
      String spec = steps.get(tourStep)[0];
      tourBeats.show(tourStep + ":" + spec, spec.startsWith("RULE:") ? TourBeats.beats(g, g.scenario.specialRules.get(Integer.parseInt(spec.substring(5)))) : Collections.emptyList());
      promptText.setText(I18n.t("ui.panel.tourStep", tourStep + 1, n, steps.get(tourStep)[1]));
      // fixed places (core FixedButtons; Mark, 30 Dec 2026): Back greyed on the first page, Next greyed on the last
      if (tourStep > 0) placed(button(I18n.t("ui.panel.tourBack"), () -> { tourStep--; refresh(); }, false), "back");
      if (tourStep < n - 1) placed(button(I18n.t("ui.panel.tourNext"), () -> { if (!tourBeats.nextBeat()) { tourStep++; refresh(); } }, true), "next");
      boolean notStarted = g.historySize() == 0;   // before the game: "Start game" on every page; during a game: back to it
      if (!notStarted) placed(button(I18n.t("ui.panel.tourEnd"), () -> { tourStep = -1; refresh(); }, tourStep == n - 1), "end");
      else if (!c.isObserver() && !c.isGuest()) placed(startButton(tourStep == n - 1, true), "end");
      promptButtons.add(toursOffTick(c::toursOff, c::setToursOff));
      donePrompt(); refreshTourText(); return;
    }
    tourBeats.stop();
    if (g.historySize() == 0) {   // set out, not started: every scenario waits for "Start game"
      int nr = g.scenario.specialRules.size();
      promptText.setText(I18n.t("ui.panel.ready", I18n.text().scenarioPart(g.scenario, "name"), nr > 0 ? I18n.t("ui.panel.readyRules", nr) : I18n.t("ui.panel.readyNoRules")));
      if (nr > 0) button(I18n.t("ui.panel.battleNotes"), () -> BattleNotes.show(this, g), false);
      if (!c.isGuest()) button(I18n.t("ui.panel.showTour"), () -> { tourStep = 0; refresh(); }, false);   // #20: no tours in the Guest Module
      if (!c.isObserver() && !c.isGuest()) startButton(true, false);   // #30: never shown to an observer; greyed, with who presses it, at other seats
      donePrompt(); return;
    }
    if (d == null) { promptText.setText(" "); donePrompt(); ccue.ui.CardChooser.close(); return; }
    guideOnce(g);
    boolean mine = c.canActOn(d);
    if (!(mine && (d.kind == Kind.EPIC_KEEP || d.kind == Kind.EPIC_PLAY && counterChoosing))) ccue.ui.CardChooser.close();
    if (!(mine && d.kind == Kind.EPIC_PLAY)) { counterChoosing = false; counterPick = null; staged.clear(); }   // the card chooser is for this player's choice only
    ccue.engine.Msg pm = d.msg;
    if (pm != null && "prompt.endTurnConfirm".equals(pm.key) && !c.canUndo()) pm = new ccue.engine.Msg("prompt.endTurnConfirmNoBack", pm.args);   // nothing to take back: no word of Back
    String dp = pm != null ? I18n.r(g, pm) : d.prompt;
    String text = dp;
    if (flashText != null) text = "⚠ " + flashText;
    else if (!mine && d.kind != Kind.GAME_OVER) {
      text = "<html>" + I18n.t("ui.panel.waitingFor", I18n.side(g, d.side), dp.replaceFirst("^[^:：]*[:：]\\s*", ""));
      if (d.side != g.active()) text += "<br>" + I18n.t("ui.panel.theirChoice");
      text += "</html>";
    }
    // a choice that follows the dice waits for them and their hits to be shown (core standard "The board never runs ahead
    // of the game"; as CCN UE): meanwhile the prompt says what is being fought, and the buttons come when the board has finished
    if (board.holdPrompt(d)) {
      Game.Roll last = g.rolls.isEmpty() ? null : g.rolls.get(g.rolls.size() - 1);
      String fought; try { fought = last != null && last.title != null ? I18n.r(g, last.title) : "…"; } catch (RuntimeException e) { fought = "…"; }
      promptText.setText(fought + "…");
      if (!promptHold.isRunning()) promptHold.start();
      donePrompt(); return;
    }
    promptText.setText(text);
    visitButton(g, d);
    // another player pointing: a note on the prompt bar whose click brings that window forward (core v0.31.0, "The pointer")
    for (java.util.Map.Entry<String, String> pe : Pointer.pointing().entrySet()) {
      String k = pe.getValue(), where = I18n.has("ui.pointer.at." + k) ? I18n.t("ui.pointer.at." + k) : I18n.t("ui.pointer.at.other");
      String who = pe.getKey();
      button("\u261B " + I18n.t("ui.pointer.pointing", who, where), () -> Pointer.bringForward(who), false);
    }
    // the end of the game: its window (score, video, save) again from the prompt bar, for every seat (Mark, 21 Nov 2026)
    if (d.kind == Kind.GAME_OVER) button(I18n.t("ui.flow.over.title") + "…", c::showGameOver, true);
    if (mine) switch (d.kind) {
      case PLAY_CARD:
        if (flashText == null) promptText.setText(I18n.t("ui.panel.clickCard", dp));
        if (selectedCard != null && g.epic == null) {   // activated: raised, its face ahead of the guidance, Cancel puts it back (core "Card activation")
          cardAhead(selectedCard);
          if (flashText == null) promptText.setText(I18n.t("ui.panel.cardLifted", I18n.card(selectedCard)));
          button(I18n.t("ui.panel.cardCancel"), () -> { selectedCard = null; refresh(); }, ccue.ui.PromptKit.Role.DECLINE, null);
          break;
        }
        if (g.epic == null) backAndReset();
        for (String o : d.options) if (o.startsWith("GOTELL:")) button(I18n.t("ui.panel.goTell", g.piece(Integer.parseInt(o.substring(7))).hex), () -> act(new Action(Action.Type.CHOOSE_CARD, o)), false);   // MM01
        for (String o : d.options) if (o.startsWith("GROUP:")) button(I18n.t("ui.panel.group", o.substring(6).replace('_', ' ')), () -> act(new Action(Action.Type.CHOOSE_CARD, o)), false);   // JD68
        for (String o : d.options) if (o.startsWith("ENTRY:")) button(I18n.t("ui.panel.entry", o.substring(6)), () -> act(new Action(Action.Type.CHOOSE_CARD, o)), false);   // JD22
        if (d.options.contains("FIRST_CHARGE")) button(I18n.t("ui.panel.firstCharge"), () -> act(new Action(Action.Type.CHOOSE_CARD, "FIRST_CHARGE")), false);   // JD31
        if (d.options.contains("FIRST_CONCEDE")) button(I18n.t("ui.panel.firstConcede"), () -> act(new Action(Action.Type.CHOOSE_CARD, "FIRST_CONCEDE")), false);
        if (d.options.contains("TURN_FIGHT")) button(I18n.t("ui.panel.turnFight"), () -> act(new Action(Action.Type.CHOOSE_CARD, "TURN_FIGHT")), false);   // JD149
        if (d.options.contains("ARRIVE")) button(I18n.t("ui.panel.arrive"), () -> act(new Action(Action.Type.CHOOSE_CARD, "ARRIVE")), false);   // JD110
        if (d.options.contains("DEVOTIO")) button(I18n.t("ui.panel.devotio"), () -> act(new Action(Action.Type.CHOOSE_CARD, "DEVOTIO")), false);   // JD19, JD23
        if (d.options.contains("PASS")) button(c.game() != null && c.game().passCards(d.side) != 3 ? I18n.t("ui.panel.passTurnN", c.game().passCards(d.side)) : I18n.t("ui.panel.passTurn"), () -> act(new Action(Action.Type.CHOOSE_CARD, "PASS")), false);   // X02
        if (d.options.contains("SKIP_CARD")) button(I18n.t("ui.panel.skipCard"), () -> act(new Action(Action.Type.CHOOSE_CARD, "SKIP_CARD")), d.cards.isEmpty());   // X50
        if (d.options.contains("ENTER")) button(I18n.t("ui.panel.enterOffMap"), () -> act(new Action(Action.Type.CHOOSE_CARD, "ENTER")), false);   // X57
        if (d.options.contains("REINF")) button(I18n.t("ui.panel.reinf"), () -> act(new Action(Action.Type.CHOOSE_CARD, "REINF")), false);   // X68
        if (d.options.contains("RESERVE")) button(I18n.t("ui.panel.elephantReserve"), () -> act(new Action(Action.Type.CHOOSE_CARD, "RESERVE")), false);   // X09
        if (d.options.contains("REPLACE")) button(I18n.t("ui.panel.replace"), () -> act(new Action(Action.Type.CHOOSE_CARD, "REPLACE")), false);   // X18
        if (d.options.contains("PAUSE")) button(I18n.t("ui.panel.pause"), () -> act(new Action(Action.Type.CHOOSE_CARD, "PAUSE")), false);   // X22
        if (d.options.contains("CAVMOVE")) button(I18n.t("ui.panel.cavMove"), () -> act(new Action(Action.Type.CHOOSE_CARD, "CAVMOVE")), false);   // X12
        if (d.options.contains("MARCH")) button(I18n.t("ui.panel.march"), () -> act(new Action(Action.Type.CHOOSE_CARD, "MARCH")), false);   // X12
        if (d.options.contains("EL_PANIC")) button(I18n.t("ui.panel.elPanic"), () -> act(new Action(Action.Type.CHOOSE_CARD, "EL_PANIC")), d.cards.isEmpty());   // X73
        if (d.options.contains("PANIC")) button(I18n.t("ui.panel.panic"), () -> act(new Action(Action.Type.CHOOSE_CARD, "PANIC")), false);   // X40
        if (d.options.contains("GEN_RETREAT")) button(I18n.t("ui.panel.genRetreat"), () -> act(new Action(Action.Type.CHOOSE_CARD, "GEN_RETREAT")), false);   // X58
        if (d.options.contains("SINGLE_COMBAT")) button(I18n.t("ui.panel.singleCombat"), () -> act(new Action(Action.Type.CHOOSE_CARD, "SINGLE_COMBAT")), false);   // X58
        if (d.options.contains("TRICK")) button(I18n.t("ui.panel.punicTrick"), () -> act(new Action(Action.Type.CHOOSE_CARD, "TRICK")), false);   // X12
        break;
      case PASS_DISCARD:
        for (ccaue.engine.Card cd : d.cards) button(I18n.t("ui.panel.passDiscard", I18n.card(cd)), () -> act(new Action(Action.Type.CHOOSE_CARD, cd.name())), false);
        break;
      case ALLY: {   // a scenario's four-player game: discard three, the trade, the loans (the units are clicked on the battlefield)
        ccaue.engine.Allies al = g.allies(); String held = c.seats(d.side);
        for (String o : d.options) if (o.startsWith("GIVE:") && al != null && held.indexOf(al.seat(o.substring(5))) >= 0)   // only the armies this player commands
          button(I18n.t("ui.panel.allyGives", o.substring(5)), () -> act(new Action(Action.Type.CHOOSE_CARD, o)), false);
        boolean discarding = !d.cards.isEmpty() && d.max > 0;
        java.util.LinkedHashSet<Card> once = new java.util.LinkedHashSet<>(d.cards);
        for (Card cd : once) button(I18n.t(discarding ? "ui.panel.passDiscard" : "ui.panel.allyGiveCard", I18n.card(cd)), () -> act(new Action(Action.Type.CHOOSE_CARD, cd.name())), false);
        if (d.canDecline) button(I18n.t(!d.pieces.isEmpty() ? "ui.panel.allyLendDone" : "ui.panel.allyNoTrade"), () -> act(new Action(Action.Type.DECLINE)), ccue.ui.PromptKit.Role.DECLINE, null);
        break;
      }
      case EPIC_PLAY: {   // the sections are chosen on the card itself (HandBar.playButtons)
        if (counterChoosing) {
          if (flashText == null) promptText.setText(I18n.t("ui.chooser.counterPrompt"));
          button(I18n.t("ui.chooser.cancel"), () -> { counterChoosing = false; counterPick = null; ccue.ui.CardChooser.close(); refresh(); }, true);
          counterChooser(g, d);
          if (counterChoosing) break;
        }
        if (staging(g)) {   // A) choose cards and their sections, B) play them and carry on, C) play them and finish
          if (flashText == null) promptText.setText(I18n.t(selectedCard != null ? "ui.panel.epicPickSection" : staged.isEmpty() ? "ui.panel.epicSelect" : "ui.panel.epicSelected", dp, staged.size()));
          if (!staged.isEmpty() && !stagedEnds()) button(I18n.t("ui.panel.epicPlaySelected", staged.size()), () -> playStaged(false), selectedCard == null);
          if (!staged.isEmpty() || d.options.contains("DONE")) button(I18n.t(staged.isEmpty() ? "ui.panel.epicDone" : "ui.panel.epicPlayAll"), () -> playStaged(true), selectedCard == null && staged.isEmpty());
          if (!staged.isEmpty()) button(I18n.t("ui.panel.epicClear"), () -> { staged.clear(); selectedCard = null; refresh(); }, false);
          if (d.options.contains("PASS")) button(I18n.t("ui.panel.epicPass"), () -> act(new Action(Action.Type.DECLINE)), true);
          break;
        }
        if (flashText == null) promptText.setText(g.solo != null && selectedCard == null ? dp : I18n.t(selectedCard != null ? "ui.panel.epicPickSection" : d.options.isEmpty() ? "ui.panel.clickCard" : "ui.panel.epicClickMore", dp));   // CDG solo: the Fate Die's result
        if (d.options.contains("FATE")) button(I18n.t("ui.panel.soloFate"), () -> { selectedCard = null; act(new Action(Action.Type.ROLL)); }, true).setToolTipText(I18n.t("ui.panel.soloFateTip"));
        if (d.options.contains("DISCARD3") && g.allies() != null) button(I18n.t("ui.panel.allyDiscard3"), () -> { selectedCard = null; act(new Action(Action.Type.CHOOSE_CARD, "DISCARD3")); }, false)
            .setToolTipText(I18n.t("ui.panel.allyDiscard3Tip", g.allies().discardsLeft(g.allies().acting())));   // four players: three cards for three
        if (d.options.contains("DONE")) button(I18n.t("ui.panel.epicDone"), () -> { selectedCard = null; act(new Action(Action.Type.DECLINE)); }, selectedCard == null);
        if (d.options.contains("PASS")) button(I18n.t("ui.panel.epicPass"), () -> act(new Action(Action.Type.DECLINE)), true);
        break;
      }
      case EPIC_INITIATIVE:
        if (Epic.sim(g) && d.options.contains("ROLL")) {   // EPIC_SIM: each Field General still to roll, his own die
          String held = c.seats(d.side);
          for (String o : d.options) if (o.startsWith("ROLL:") && held.contains(o.substring(5))) {
            String sec = o.substring(5), nm = I18n.t("epic.short." + sec);
            button(I18n.t("ui.panel.epicRollFor", nm), () -> act(new Action(Action.Type.ROLL, sec)), true);
            button(I18n.t("ui.panel.epicSkipFor", nm), () -> act(new Action(Action.Type.DECLINE, sec)), false);
          }
          break;
        }
        if (d.options.contains("ROLL")) { button(I18n.t("ui.panel.epicRoll"), () -> act(new Action(Action.Type.ROLL)), true); button(I18n.t("ui.panel.epicSkip"), () -> act(new Action(Action.Type.DECLINE)), false); }
        else if (d.canDecline) button(I18n.t("ui.panel.epicNoOrder"), () -> act(new Action(Action.Type.DECLINE)), false);
        break;
      case EPIC_ALLOT:
        button(I18n.t("ui.panel.epicAllot"), () -> allotDialog(g, d), true);
        break;
      case EPIC_DICE:
        button(I18n.t("ui.panel.epicDice"), () -> diceDialog(g, d), true);
        break;
      case EPIC_KEEP:
        keepChooser(g, d, dp);   // core standard "Choose a card by its picture" (Mark, 20 Nov 2026)
        button(I18n.t("ui.chooser.show"), () -> { ccue.ui.CardChooser.reopen(); keepChooser(g, d, dp); }, true);
        break;
      case ORDER: {
        int n = 0; for (Piece p : g.pieces()) if ((p.ordered || p.detached) && p.side == d.side && !p.gone) n++;
        { int back = takeBackPlay(g); Card pc = g.effectiveCard();
          if (back > 0 && pc != null) cardAhead(pc);   // the card just played stays ahead of its orders (core "Card activation")
          if (back > 0 && pc != null && n == 0) {   // before any order, Cancel takes the play back; once orders are given, Reset and Back
            final int k = back;
            button(I18n.t("ui.panel.cardCancel"), () -> { for (int j = 0; j < k && c.canUndo(); j++) c.requestUndo(); refresh(); }, ccue.ui.PromptKit.Role.DECLINE, null)
              .setToolTipText(I18n.t("ui.panel.cardCancelTip", I18n.card(pc)));
          } else if (!Epic.sim(g)) backAndReset(); }
        if (d.options.contains("FLANK")) button(I18n.t("ui.panel.flankMarch"), () -> act(new Action(Action.Type.CHOOSE_CARD, "FLANK")), false);   // DC03
        if (d.options.contains("ONE_UNIT")) button(I18n.t("ui.panel.oneUnit"), () -> act(new Action(Action.Type.CHOOSE_CARD, "ONE_UNIT")), false).setToolTipText(I18n.t("ui.panel.oneUnitTip"));   // the Leadership card's printed other choice
        if (Epic.sim(g)) {   // EPIC_SIM: each general's own Done, and the Initiative dice beside the ordering
          String held = c.seats(d.side); boolean any = false; Epic.Issue cur = g.epic.current(g);
          for (Epic.Issue is : g.epic.finishable(g)) {
            if (!Seats.finishOk(g, is, held)) continue;
            final int idx = is.index; any = true;
            JButton done = button(I18n.t("ui.panel.epicDoneCard", BoardCanvas.cardLabel(is)), () -> act(new Action(Action.Type.ORDERS_DONE, String.valueOf(idx))), is == cur);
            done.setToolTipText(I18n.t("ui.panel.epicDoneCardTip"));
            if (is == cur && d.options.contains("MUST_ORDER")) ccue.ui.FrontDoor.suppress(done, I18n.t("ui.panel.useDiceTip"));
          }
          for (String o : d.options) if (o.startsWith("INIT:") && held.contains(o.substring(5))) {
            String sec = o.substring(5), nm = I18n.t("epic.short." + sec);
            button(I18n.t("ui.panel.epicRollFor", nm), () -> act(new Action(Action.Type.ROLL, sec)), false);
            button(I18n.t("ui.panel.epicSkipFor", nm), () -> act(new Action(Action.Type.DECLINE, sec)), false);
          }
          if (!any) readyButton(g, d);
          break;
        }
        if (c.canFinish(d)) {
          final int nOrd = n;
          JButton done = button(I18n.t("ui.panel.doneOrdering"), () -> { if (nOrd == 0 && !d.pieces.isEmpty() && !askWaste(I18n.t("ui.waste.order", I18n.card(g.effectiveCard())))) return; act(new Action(Action.Type.ORDERS_DONE)); }, true);
          done.setToolTipText(I18n.t("ui.panel.doneOrderingTip"));
          int canOrder = 0; for (int id : d.pieces) { Piece op = g.piece(id); if (op != null && !op.isLeader()) canOrder++; }
          endCue("ui.panel.doneOrdering", d.max > 0 ? Math.min(d.max, canOrder) : 0, "ui.panel.doneOrderingLeftTip", "ui.panel.doneOrderingTip");
          if (d.options.contains("MUST_ORDER")) ccue.ui.FrontDoor.suppress(done, I18n.t("ui.panel.useDiceTip"));   // every die that can order must first
        }
        else readyButton(g, d);
        Set<String> called = new HashSet<>();
        for (int id : d.pieces) { Piece r = g.piece(id); if (r.hex == null && r.reserve != null && called.add(r.reserve)) button(I18n.t("ui.panel.callReserve", r.reserve), () -> act(new Action(Action.Type.ORDER, String.valueOf(id))), false); }
        break;
      }
      case MOVE:
        if (board.selected != null && flashText == null) promptText.setText(I18n.t("ui.panel.moveHint", dp, I18n.piece(g, g.piece(board.selected))));
        if (c.canFinish(d)) button(I18n.t("ui.panel.finishMovement"), () -> {
          int idle = idleAfterMoves(g); if (idle > 0 && !askWaste(I18n.t("ui.waste.move", idle))) return;
          board.selected = null; act(new Action(Action.Type.MOVES_DONE)); }, true).setToolTipText(I18n.t("ui.panel.finishMovementTip"));
        else readyButton(g, d);
        if (c.canFinish(d)) { int movable = 0; for (int id : d.pieces) { Piece mp = g.piece(id); if (mp != null && !mp.isLeader()) movable++; }
          endCue("ui.panel.finishMovement", movable, "ui.panel.finishMovementLeftTip", "ui.panel.finishMovementTip"); }
        backAndReset();   // Reset then Back in place of the Un-order button (core BackReset; a second click on the unit still takes its order back)
        if (board.selected != null && g.canExit(g.piece(board.selected))) { int id = board.selected; ccue.ui.UnitMenu.forUnit(button(I18n.t("ui.panel.exit"), () -> { board.selected = null; act(new Action(Action.Type.MOVE, String.valueOf(id), "OFF")); }, false)); }
        if (board.selected != null && g.canKnockRampart(g.piece(board.selected))) { int id = board.selected; ccue.ui.UnitMenu.forUnit(button(I18n.t("ui.panel.knockRampart"), () -> { board.selected = null; act(new Action(Action.Type.MOVE, String.valueOf(id), "KNOCK")); }, false)); }   // JB17
        if (board.selected != null && g.canDig(g.piece(board.selected))) { int id = board.selected; ccue.ui.UnitMenu.forUnit(button(I18n.t("ui.panel.dig"), () -> { board.selected = null; act(new Action(Action.Type.MOVE, String.valueOf(id), "DIG")); }, false)); }   // X68
        if (board.selected != null && g.canTestudo(g.piece(board.selected))) { int id = board.selected; ccue.ui.UnitMenu.forUnit(button(I18n.t(g.piece(id).testudo ? "ui.panel.testudoBreak" : "ui.panel.testudoForm"), () -> act(new Action(Action.Type.MOVE, String.valueOf(id), "TESTUDO")), false)); }   // GC04
        for (int id : d.pieces) { Piece r = g.piece(id); if (r.hex == null) button(I18n.t("ui.panel.enter", I18n.piece(g, r)), () -> { board.selected = id; board.repaint(); refresh(); }, false); }
        break;
      case COMBAT: {
        Piece due = g.secondRoundDue();   // DS2: Darken the Sky, this unit's second round first (Issus game 6)
        if (due != null && board.selected == null && c.canActPiece(d, due)) board.selected = due.id;
        if (board.selected != null && flashText == null && due == null) promptText.setText(I18n.t("ui.panel.combatHint", dp, I18n.piece(g, g.piece(board.selected))));
        if (c.canFinish(d)) button(I18n.t("ui.panel.finishCombat"), () -> {
          Piece dd = g.secondRoundDue();
          if (dd != null && JOptionPane.showConfirmDialog(this, I18n.t("ui.panel.dsEndWarn", I18n.piece(g, dd)), I18n.t("ui.panel.finishCombat"), JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE) != JOptionPane.OK_OPTION) return;
          else if (dd == null && !d.pieces.isEmpty() && !askWaste(I18n.t("ui.waste.combat", d.pieces.size()))) return;
          board.selected = null; act(new Action(Action.Type.COMBAT_DONE)); }, true);
        else readyButton(g, d);
        if (c.canFinish(d)) endTurnCue(d.pieces.size());
        backAndReset();   // Reset then Back in place of the Un-order button (core BackReset; a second click on the unit still takes its order back)
        if (due != null && c.canActPiece(d, due)) ccue.ui.UnitMenu.forUnit(button(I18n.t("ui.panel.dsCancel", I18n.piece(g, due)), () -> { board.selected = null; act(new Action(Action.Type.DECLINE)); }, false));
        if (board.selected != null && c.canActPiece(d, g.piece(board.selected)) && !g.rollingPaths(g.piece(board.selected)).isEmpty()) {   // 210 Rolling Fire: a button, then the path
          int id = board.selected;
          java.util.List<java.util.List<ccaue.engine.Board.Hex>> paths = g.rollingPaths(g.piece(id));
          JButton[] rb = new JButton[1];
          rb[0] = button(I18n.t("ui.panel.rollingFire"), () -> {
            JPopupMenu m = new JPopupMenu();
            for (java.util.List<ccaue.engine.Board.Hex> path : paths) {
              StringBuilder hs = new StringBuilder(); java.util.List<String> args = new java.util.ArrayList<>(java.util.Arrays.asList(String.valueOf(id), "ROLLING"));
              for (ccaue.engine.Board.Hex h : path) { if (hs.length() > 0) hs.append(" \u2192 "); Piece t = g.unitAt(h); hs.append(t != null ? I18n.piece(g, t) : h.toString()); args.add(h.toString()); }
              JMenuItem it = new JMenuItem(hs.toString());
              it.addActionListener(ev -> { board.selected = null; act(new Action(Action.Type.ATTACK, args.toArray(new String[0]))); });
              m.add(it);
            }
            if (paths.size() == 1) { board.selected = null; java.util.List<String> args = new java.util.ArrayList<>(java.util.Arrays.asList(String.valueOf(id), "ROLLING")); for (ccaue.engine.Board.Hex h : paths.get(0)) args.add(h.toString()); act(new Action(Action.Type.ATTACK, args.toArray(new String[0]))); return; }
            m.show(rb[0], 0, rb[0].getHeight());
          }, false);
          ccue.ui.UnitMenu.forUnit(rb[0]);   // also in the unit's right-click menu (core UnitMenu)
        }
        break;
      }
      case RESPOND: {
        if (d.options.contains("END_TURN")) {   // End turn before the draw (core PlayFlow): the turn's player ends it, then the card is drawn
          button(I18n.t("ui.panel.respond.END_TURN"), () -> act(new Action(Action.Type.RESPOND, "END_TURN")), ccue.ui.PromptKit.Role.GO, null);
          break;
        }
        // solo: the side not on turn plays a First Strike it holds by chance (one roll per decision), if chosen
        if (d.options.size() == 1 && (d.options.contains("READY") || d.options.contains("SEEN"))) {   // Confirmed rolls: Ready / Seen, always asked (hot seat too)
          String o = d.options.get(0); button(respondLabel(o), () -> act(new Action(Action.Type.RESPOND, o)), ccue.ui.PromptKit.Role.GO, null);
          break;
        }
        boolean solo = c.canAct(Side.TOP) && c.canAct(Side.BOTTOM);
        boolean hideFs = false;
        if (solo && g.solo == null && d.options.contains("FIRST_STRIKE") && ViewOptions.on(ViewOptions.Opt.SOLO_RANDOM_FIRST_STRIKE)) {
          int key = g.historySize();
          if (fsRolledAt != key) { fsRolledAt = key; fsPlay = new java.util.Random().nextInt(2) == 0; }
          if (fsPlay) { flash(I18n.t("ui.panel.soloFirstStrike")); SwingUtilities.invokeLater(() -> act(new Action(Action.Type.RESPOND, "FIRST_STRIKE"))); return; }
          hideFs = true;
        }
        // nothing to decide but what is hidden: solo answers at once; with "Only ask when I hold a reaction card" a player
        // without First Strike stands at once and one holding it is always asked (Memoir '44's pattern; Mark, 31 Dec 2026)
        boolean onlyHidden = true; for (String o : d.options) if (!o.equals("STAND") && !o.equals("FIRST_STRIKE")) onlyHidden = false;
        boolean holdsFs = !hideFs && d.options.contains("FIRST_STRIKE") && g.hand(d.side).contains(Card.FIRST_STRIKE);
        // against Varrobot there is nobody to hide a tell from either: never asked without the card, whatever the setting
        // (core standards row "Reactions: asked only when there is a real choice", point 4, 2 Jan 2027); the setting and its
        // tick are for human opponents only
        boolean vsBot = g.solo != null; for (String o : g.options()) if (o.startsWith("AI:")) vsBot = true;   // Varrobot, or a solo card system
        boolean skip = onlyHidden && !holdsFs && (solo || vsBot || ViewOptions.on(ViewOptions.Opt.ASK_ONLY_WITH_CARD));   // both hands on this screen: nothing to hide, so no question without the card
        if ((solo && d.options.size() == 1) || skip) {
          int key = g.historySize();
          if (autoStandAt != key) { autoStandAt = key; SwingUtilities.invokeLater(() -> { if (c.game().historySize() == key) act(new Action(Action.Type.RESPOND, "STAND")); }); }
          break;
        }
        for (String o : d.options) if (!(hideFs && o.equals("FIRST_STRIKE"))) button(respondLabel(o), () -> act(new Action(Action.Type.RESPOND, o)), o.equals("STAND"));
        if (!solo && !vsBot && d.options.contains("FIRST_STRIKE")) {   // the setting, as a tick on the prompt too (human opponents only)
          JCheckBox only = new JCheckBox(ViewOptions.Opt.ASK_ONLY_WITH_CARD.text(), ViewOptions.on(ViewOptions.Opt.ASK_ONLY_WITH_CARD));
          only.setOpaque(false); only.setToolTipText(I18n.t("ui.panel.askOnlyTip"));
          only.addActionListener(ev -> ViewOptions.set(ViewOptions.Opt.ASK_ONLY_WITH_CARD, only.isSelected()));
          promptButtons.add(only);
        }
        break;
      }
      case SOLO_FLIP:
        for (String o : d.options) button(I18n.t("ui.panel.soloFlip", o), () -> act(new Action(Action.Type.CHOOSE_CARD, o)), false);
        break;
      case SOLO_KEEP:
        for (Card cd : d.cards) button(I18n.t("ui.panel.po3Keep", I18n.card(cd)), () -> act(new Action(Action.Type.CHOOSE_CARD, cd.name())), false);
        break;
      case IGNORE_FLAGS:
        // the flags ignored with the reference cards' "May Ignore" mark (core v0.68.0 PromptKit.ignoreFlag; standard "Prompt buttons")
        for (int i = flagsLeast(g, d); i <= d.max; i++) { final int n = i; String w = i == 0 ? I18n.t("ui.panel.retreatInFull") : I18n.t("ui.panel.ignoreFlags", i);
          button(w, () -> act(new Action(Action.Type.IGNORE_FLAGS, String.valueOf(n))), i == d.max ? ccue.ui.PromptKit.Role.GO : ccue.ui.PromptKit.Role.OPTIONAL, i == 0 ? null : ccue.ui.PromptKit.ignoreFlag()); }
        break;
      case RETREAT:   // X07: horse may stop after 1 hex of a flag's 2
        if (d.canDecline) button(I18n.t("ui.panel.retreatStop"), () -> act(new Action(Action.Type.DECLINE)), false);
        break;
      case LEADER_RETREAT:
        if (d.options.contains("OFF")) button(I18n.t("ui.panel.retreatOff"), () -> act(new Action(Action.Type.LEADER_RETREAT, "OFF")), false);
        break;
      case ADVANCE:
        if (d.hexes.size() == 1) button(I18n.t("ui.panel.advance"), () -> act(new Action(Action.Type.ADVANCE, d.hexes.get(0).toString())), true);
        button(I18n.t("ui.panel.stay"), () -> act(new Action(Action.Type.DECLINE)), false);
        break;
      case BONUS_ATTACK:
        button(I18n.t("ui.panel.noBonusAttack"), () -> act(new Action(Action.Type.DECLINE)), false);
        break;
      case SELECT_PIECE:
        if (d.options.contains("PICK_LIST")) for (int id : d.pieces) button(I18n.piece(g, g.piece(id)), () -> act(new Action(Action.Type.SELECT_PIECE, String.valueOf(id))), false);   // 310: the enemy unit the dice hit
        if (d.canDecline) button(I18n.t("ui.panel.done"), () -> act(new Action(Action.Type.DECLINE)), false);
        break;
      case BATTLE_BACK:   // RV1: Battle Back may be declined (Battle FAQ); core v0.209.2 "Battle back or decline": declining is red
        for (String o : d.options) { if (o.equals("NO_BATTLE_BACK")) button(respondLabel(o), () -> act(new Action(Action.Type.RESPOND, o)), ccue.ui.PromptKit.Role.COSTLY, null); else button(respondLabel(o), () -> act(new Action(Action.Type.RESPOND, o)), o.equals("BATTLE_BACK")); }
        break;
      case CARD_AS:       // BS08: the card as played or as the other
      case FIRE_OR_CLOSE: // X53: fire at the adjacent enemy or close-combat it
        for (String o : d.options) button(respondLabel(o), () -> act(new Action(Action.Type.RESPOND, o)), o.equals("BATTLE_BACK") || o.equals("AS_PLAYED") || o.equals("CLOSE"));
        break;
      case DEFECT:
      case RAMPAGE_ORDER:   // RV1: the player who caused the Rampage picks the order (also by a click on the unit or leader)
        for (int id : d.pieces) button(I18n.piece(g, g.piece(id)), () -> act(new Action(Action.Type.SELECT_PIECE, String.valueOf(id))), false);
        break;
      case LEADER_CHECK:   // waits so both players see it; rolled by the other side (or the solo player), also by a click on the leader
        button(I18n.t("ui.panel.rollLeaderCheck"), () -> act(new Action(Action.Type.ROLL)), true);
        break;
      default:
    }
    donePrompt();
  }
  /** Team play: the Overall Commander logs his one visit this turn (not under historical command). */
  void visitButton(Game g, Decision d) {
    if (!CommandersGuide.applies(g) || CommandersGuide.historical(g) || g.phase() == Game.Phase.OVER) return;
    Side s = g.active();
    if (!c.canSeeHand(s) || g.visitedThisTurn(s) || d == null || d.side != s) return;
    if (d.kind != Kind.EPIC_PLAY && d.kind != Kind.ORDER && d.kind != Kind.EPIC_ALLOT && d.kind != Kind.EPIC_INITIATIVE) return;
    JButton b = button(I18n.t("ui.panel.visit"), () -> {
      int n = Seats.players(g); java.util.List<String> labels = new ArrayList<>(); java.util.List<Character> pos = new ArrayList<>();
      for (char p : Seats.positions(n).toCharArray()) if (p != 'O') { pos.add(p); labels.add(I18n.t("ui.seat." + p)); }
      Object pick = JOptionPane.showInputDialog(this, I18n.t("ui.panel.visitAsk"), I18n.t("ui.panel.visit"), JOptionPane.QUESTION_MESSAGE, null, labels.toArray(), labels.get(0));
      if (pick == null) return;
      act(new Action(Action.Type.NOTE, "VISIT", s.name(), String.valueOf(pos.get(labels.indexOf(pick.toString())))));
    }, false);
    b.setToolTipText(I18n.t("ui.panel.visitTip"));
  }
  /** Reactions skipped: for one turn ("turn:side"), or until further notice (More... turns it off again). */
  int autoStandAt = -1;
  /** Team play, once a game: the Commander's Guide opens by itself. */
  String guideShownFor;
  void guideOnce(Game g) {
    if (!CommandersGuide.applies(g) || g.historySize() == 0) return;
    String key = g.scenario.code + "|" + g.encodedHistory().get(0);
    if (key.equals(guideShownFor) || java.awt.GraphicsEnvironment.isHeadless()) return;
    guideShownFor = key;
    SwingUtilities.invokeLater(() -> CommandersGuide.show(this, c));
  }
  /** Team play: a Field General reports he has finished (logged for everyone; the Overall Commander ends the step). */
  void readyButton(Game g, Decision d) {
    char pos = c.position(d.side);
    if (pos == 0 || pos == 'O') return;
    button(I18n.t("ui.panel.seatReady"), () -> act(new Action(Action.Type.NOTE, "READY", d.side.name(), String.valueOf(pos))), true).setToolTipText(I18n.t("ui.panel.seatReadyTip"));
  }
  /** Team play: the Overall Commander shares an Army Command's orders among his Field Generals. */
  void allotDialog(Game g, Decision d) {
    JSpinner[] sp = new JSpinner[3]; int each = d.max / 3, extra = d.max % 3;
    JPanel p = new JPanel(new GridLayout(4, 2, 6, 4));
    p.add(new JLabel(I18n.t("ui.panel.epicAllotTotal", d.max))); p.add(new JLabel(""));
    String[] secs = { "L", "C", "R" };
    for (int i = 0; i < 3; i++) {
      sp[i] = new JSpinner(new SpinnerNumberModel(each + (i == 1 ? extra : 0), 0, d.max, 1));
      p.add(new JLabel(I18n.t("epic.short." + secs[i]))); p.add(sp[i]);
    }
    int ok = JOptionPane.showConfirmDialog(this, p, I18n.t("ui.panel.epicAllot"), JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
    if (ok != JOptionPane.OK_OPTION) return;
    act(new Action(Action.Type.ALLOT, String.valueOf(sp[0].getValue()), String.valueOf(sp[1].getValue()), String.valueOf(sp[2].getValue())));
  }
  /** Epic team play, I Am Spartacus and Rally (Mark, 13 Nov 2026): the Overall Commander gives each die to a section.
   *  Each die starts with the section holding most units it could order (a helmet: most units of any kind). */
  void diceDialog(Game g, Decision d) {
    List<Face> dice = g.cardDice(); String[] secs = { "L", "C", "R" };
    int[][] units = new int[3][4];
    for (Piece p : g.pieces()) {
      if (p.gone || p.hex == null || p.side != d.side) continue;
      for (ccaue.engine.Board.Flank f : g.board.flanks(p.hex, d.side)) { if (!p.isLeader()) { units[f.ordinal()][p.kind.weight.ordinal()]++; } units[f.ordinal()][3]++; }
    }
    JPanel p = new JPanel(new GridBagLayout()); GridBagConstraints gc = new GridBagConstraints(); gc.insets = new Insets(2, 4, 2, 4);
    List<ButtonGroup> groups = new ArrayList<>(); List<JRadioButton[]> radios = new ArrayList<>();
    gc.gridy = 0; gc.gridx = 1; for (String s : secs) { p.add(new JLabel(I18n.t("epic.short." + s), SwingConstants.CENTER), gc); gc.gridx++; }
    for (int i = 0; i < dice.size(); i++) {
      Face f = dice.get(i); gc.gridy = i + 1; gc.gridx = 0;
      BufferedImage im = BoardCanvas.face(f);
      p.add(im == null ? new JLabel(f.name()) : new JLabel(ccue.ui.SharpIcon.of(im, 28, 28)), gc);
      int k = f.weight() != null ? f.weight().ordinal() : f == Face.LEADER ? 3 : -1, best = 1;
      if (k >= 0) for (int s = 0; s < 3; s++) if (units[s][k] > units[best][k]) best = s;
      ButtonGroup bg = new ButtonGroup(); JRadioButton[] rs = new JRadioButton[3];
      for (int s = 0; s < 3; s++) { rs[s] = new JRadioButton(); rs[s].setSelected(s == best); bg.add(rs[s]); gc.gridx = s + 1; p.add(rs[s], gc); }
      groups.add(bg); radios.add(rs);
    }
    int ok = JOptionPane.showConfirmDialog(this, p, I18n.t("ui.panel.epicDice"), JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
    if (ok != JOptionPane.OK_OPTION) return;
    String[] out = new String[dice.size()];
    for (int i = 0; i < dice.size(); i++) for (int s = 0; s < 3; s++) if (radios.get(i)[s].isSelected()) out[i] = secs[s];
    act(new Action(Action.Type.ALLOT, out));
  }
  /** Epic: a prompt button's text for one way of playing a card ("F:LC", "F:L:I", "F:R:C0", "A", "A:C0"). */
  static String epicPlayLabel(Game g, Card c, String play) {
    String[] f = play.split(":");
    if (f[0].equals("A")) {
      if (f.length > 1) return I18n.t("ui.panel.epicCounterArmy", I18n.card(g.epic.lastIssues.get(g.active().other()).get(Integer.parseInt(f[1].substring(1))).eff.mirrored()));
      return I18n.t("ui.panel.epicArmy", I18n.card(c), g.hand(g.active()).size());
    }
    String secs = I18n.t("epic.short." + f[1]);
    if (f[0].equals("R")) return I18n.t("ui.panel.epicReinforce", secs);   // C3i19: a reinforcement brought in by an Army card
    if (f.length > 2 && f[2].equals("I")) return I18n.t("ui.panel.epicInspired", secs);
    if (f.length > 2 && f[2].startsWith("C")) return I18n.t("ui.panel.epicCounter", I18n.card(g.epic.lastIssues.get(g.active().other()).get(Integer.parseInt(f[2].substring(1))).eff.mirrored()), secs);
    return I18n.t("ui.panel.epicIssue", secs);
  }
  static String respondLabel(String o) {
    return I18n.has("ui.panel.respond." + o) ? I18n.t("ui.panel.respond." + o) : o;
  }
  /** More… › Manual (#32, as CCN UE #282): Play in Manual… (with the reason; online the other commander-in-chief agrees)
   *  puts the whole table in Manual (0.1.92, Mark, 19 Nov 2026: "all in"); only a commander-in-chief switches it on or
   *  off, and anyone seated makes the corrections while it is on. */
  JMenuItem saveScenarioItem(Game g) {
    JMenuItem ss = new JMenuItem(I18n.t("ui.scenario.save")); ss.setToolTipText(I18n.t(g.beforeFirstCard() ? "ui.scenario.saveTip" : "ui.scenario.saveLate"));
    ss.setEnabled(g.beforeFirstCard()); ss.addActionListener(ev -> c.saveScenario()); return ss;
  }
  JMenu manualMenu(Game g) {
    boolean anyOn = g.anyManual() && c.atTable();
    JMenu mm = new JMenu(I18n.t(anyOn ? "ui.manual.tools" : "ui.manual.menu"));   // while Manual is on: its tools (Back to the rules stands on its own)
    if (!g.allManual()) {
      if (c.commandsAny()) mm.add(item(I18n.t("ui.manual.playInAll"), this::playInManual));
      else { JMenuItem none = new JMenuItem(I18n.t("ui.manual.noSide")); none.setEnabled(false); mm.add(none); }
    }
    // Save scenario (core standards; Mark, 20 Nov 2026: "adjacent to manual before a game starts, saves without players";
    // Full module only): the battle as it stands, with any changes made in Manual, as a scenario of the player's own
    if (c.canSaveScenario()) mm.add(saveScenarioItem(g));
    // the settings (Preferences › CCA Ultimate Edition has the same) and correction mode
    mm.addSeparator();
    for (ViewOptions.Opt o : new ViewOptions.Opt[] { ViewOptions.Opt.MANUAL_CLICKOMATIC, ViewOptions.Opt.MANUAL_HINTS, ViewOptions.Opt.MANUAL_HOVER }) {
      JCheckBoxMenuItem it = new JCheckBoxMenuItem(o.text(), ViewOptions.on(o)); it.addActionListener(ev -> { ViewOptions.set(o, it.isSelected()); refresh(); }); mm.add(it);
    }
    JCheckBoxMenuItem corr = new JCheckBoxMenuItem(I18n.t("ui.manual.correction"), ViewOptions.correction); corr.setToolTipText(I18n.t("ui.manual.correctionTip"));
    corr.addActionListener(ev -> { ViewOptions.correction = corr.isSelected(); refresh(); });
    // the tools, for the armies in Manual (greyed while none of this player's is)
    Side ms = null; for (Side s : Side.values()) if (g.manual(s) && c.canAct(s) && c.canSeeHand(s)) { ms = s; break; }
    final Side tool = ms;
    mm.addSeparator();
    // the pieces off the battlefield, as a palette: dragged onto a hex to bring them back (core OffBoardPalette, v0.131.0)
    JCheckBoxMenuItem ob = new JCheckBoxMenuItem(I18n.t("ui.rulesOff.offBoard"), board.offBoard.isOpen());
    ob.setToolTipText(ccue.ui.Tip.wrap(I18n.t("ui.rulesOff.offBoardTip"))); ob.setEnabled(anyOn); ob.addActionListener(ev -> board.offBoard.toggle(this)); mm.add(ob);
    JMenuItem roll = item(I18n.t("ui.manual.rollDice"), () -> { Integer n = askDice(null, null); if (n != null) act(manualAction("ROLL", String.valueOf(n))); });
    JMenuItem draw = item(I18n.t("ui.manual.draw"), () -> act(manualAction("DRAWC", tool.name())));
    JMenuItem take = item(I18n.t("ui.manual.takeDiscard"), () -> {
      List<Card> d = new ArrayList<>(new LinkedHashSet<>(g.discardPile())); if (d.isEmpty()) { flash(I18n.t("ui.manual.noDiscards")); return; }
      Object[] names = d.stream().map(I18n::card).toArray();
      Object pick = JOptionPane.showInputDialog(this, I18n.t("ui.manual.takeDiscard"), I18n.t("ui.manual.menu"), JOptionPane.QUESTION_MESSAGE, null, names, names[0]);
      if (pick != null) act(manualAction("TAKEDISC", tool.name(), d.get(Arrays.asList(names).indexOf(pick)).name()));
    });
    JMenuItem disc = item(I18n.t("ui.manual.discardRandom"), () -> act(manualAction("DISCARDR", tool.name())));
    boolean table = g.allManual() && c.atTable();   // the whole table in Manual: dice, banners and corrections for anyone seated
    corr.setEnabled(tool != null || table); mm.add(corr); mm.addSeparator();
    roll.setEnabled(tool != null || table); mm.add(roll);
    for (JMenuItem it : new JMenuItem[] { draw, take, disc }) { it.setEnabled(tool != null); mm.add(it); }   // a hand stays its commander's
    for (Side s : Side.values()) {
      JMenuItem plus = item(I18n.t("ui.manual.bannerPlus", I18n.side(g, s)), () -> act(manualAction("BANNERS", s.name(), String.valueOf(g.banners(s) + 1))));
      JMenuItem minus = item(I18n.t("ui.manual.bannerMinus", I18n.side(g, s)), () -> act(manualAction("BANNERS", s.name(), String.valueOf(Math.max(0, g.banners(s) - 1)))));
      boolean ok = tool != null || table;
      plus.setEnabled(ok); minus.setEnabled(ok && g.banners(s) > 0); mm.add(plus); mm.add(minus);
    }
    return mm;
  }
  static Action manualAction(String op, String... args) { List<String> a = new ArrayList<>(); a.add(op); a.addAll(Arrays.asList(args)); a.add("Manual"); return new Action(Action.Type.OVERRIDE, a.toArray(new String[0])); }
  /** How many dice (1–16): the rules' count offered first when there is one. */
  Integer askDice(Integer byRules, String why) {
    SpinnerNumberModel sm = new SpinnerNumberModel(byRules == null || byRules < 1 ? 1 : Math.min(16, byRules), 1, 16, 1);
    JPanel p = new JPanel(new BorderLayout(6, 6));
    if (why != null) p.add(new JLabel("<html><body style='width:300px'>" + why + "</body></html>"), BorderLayout.NORTH);
    p.add(new JLabel(I18n.t("ui.manual.howMany")), BorderLayout.WEST); p.add(new JSpinner(sm), BorderLayout.CENTER);
    int k = JOptionPane.showConfirmDialog(this, p, I18n.t("ui.manual.rollDice"), JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
    return k == JOptionPane.OK_OPTION ? (Integer) sm.getValue() : null;
  }
  /** Combat by hand (#32): the dice the rules give, Roll N dice (through the module's dice), then the hits and flags
   *  counted against the target, with Apply hits and the Leader check; No Battle cancels with nothing rolled. */
  void manualCombat(Piece a, Piece t) {
    Game g = c.game(); int n = g.diceByRules(a, t);
    String why = I18n.t("ui.manual.combatHead", I18n.piece(g, a), I18n.piece(g, t), n);
    Integer k = askDice(n, why);
    if (k == null) { note(I18n.t("ui.manual.noBattle")); return; }
    int before = g.rolls.size();
    act(manualAction("ROLL", String.valueOf(k), String.valueOf(a.id), String.valueOf(t.id)));
    SwingUtilities.invokeLater(() -> manualResult(a.id, t.id, before));
  }
  void manualResult(int att, int tgt, int before) {
    Game g = c.game();
    if (g.rolls.size() <= before) { javax.swing.Timer w = new javax.swing.Timer(400, e -> manualResult(att, tgt, before)); w.setRepeats(false); w.start(); return; }   // secured online: the dice come back shortly
    Game.Roll r = g.rolls.get(g.rolls.size() - 1); Piece t = g.piece(tgt);
    List<Object> opts = new ArrayList<>(); List<Runnable> runs = new ArrayList<>();
    if (r.hits > 0 && !t.gone) { opts.add(I18n.t("ui.manual.applyHits", r.hits)); runs.add(() -> act(t.isLeader() || r.hits >= t.blocks ? manualAction("REMOVE", String.valueOf(t.id)) : manualAction("BLOCKS", String.valueOf(t.id), String.valueOf(t.blocks - r.hits)))); }
    Piece ld = t.isLeader() || t.hex == null ? null : g.leaderAt(t.hex);
    if (ld != null && r.hits > 0) { opts.add(I18n.t("ui.manual.leaderCheck")); runs.add(() -> act(manualAction("ROLL", "2", String.valueOf(att), String.valueOf(ld.id)))); }
    opts.add(I18n.t("ui.module.close")); runs.add(() -> { });
    String msg = I18n.t("ui.manual.result", r.hits, r.flags) + (r.flags > 0 ? " " + I18n.t("ui.manual.flagsDrag") : "");
    int k = JOptionPane.showOptionDialog(this, msg, I18n.t("ui.manual.combat"), JOptionPane.DEFAULT_OPTION, JOptionPane.PLAIN_MESSAGE, null, opts.toArray(), opts.get(0));
    if (k >= 0) runs.get(k).run();
  }
  static JMenuItem item(String t, Runnable r) { JMenuItem i = new JMenuItem(t); i.addActionListener(e -> r.run()); return i; }
  void playInManual() {
    JTextField why = new JTextField(30); JCheckBox sup = new JCheckBox(I18n.t("ui.manual.supervisedTick"));
    sup.setToolTipText(I18n.t("ui.manual.supervisedTip"));
    JPanel p = new JPanel(new BorderLayout(4, 6)); p.add(new JLabel("<html><body style='width:340px'>" + I18n.t("ui.manual.whyAll") + "</body></html>"), BorderLayout.NORTH); p.add(why, BorderLayout.CENTER); p.add(sup, BorderLayout.SOUTH);
    int k = JOptionPane.showConfirmDialog(this, p, I18n.t("ui.manual.menu"), JOptionPane.OK_CANCEL_OPTION, JOptionPane.QUESTION_MESSAGE);
    if (k != JOptionPane.OK_OPTION || why.getText().trim().isEmpty()) return;
    try { c.requestOverride(new Action(Action.Type.OVERRIDE, "MANUAL", "ALL", sup.isSelected() ? "2" : "1", why.getText().trim().replace('|', '/'))); } catch (IllegalArgumentException ex) { flash(I18n.err(c.game(), ex)); }
    refresh();
  }
  /** Back to the rules for the whole table (0.1.92): every army's return check first, then play goes on as it stands
   *  (Mark, Issus Game 010: "Back to the Rules, should mean just that - just cancel the correction mode there and then"). */
  /** A click on the Rules OFF strip (core standards; Mark, 20 Nov 2026: "clicking on the padlock should pull up the rules
   *  on prompt"): what Back to the rules does from More…, the return check and then the one OK / Cancel popup. Nothing
   *  for a player who may not turn the rules on. */
  void offerRulesBack() {
    Game g = c.game(); if (!canTurnRulesOn(g)) return;
    if (g.allManual() && c.commandsAny()) { backToRulesAll(); return; }
    for (Side sd : manualSides(g)) backToRules(sd);
  }
  List<Side> manualSides(Game g) { List<Side> l = new ArrayList<>(); for (Side sd : Side.values()) if (c.canAct(sd) && c.canSeeHand(sd) && g.manual(sd)) l.add(sd); return l; }
  /** May this player turn the rules back on now (as More… offers Back to the rules)? */
  boolean canTurnRulesOn(Game g) {
    return g != null && g.phase() != Game.Phase.OVER && g.anyManual() && (g.allManual() ? c.commandsAny() : !manualSides(g).isEmpty());
  }
  void backToRulesAll() {
    Game g = c.game();
    List<Msg> bad = new ArrayList<>(); for (Side s : Side.values()) if (g.manual(s)) bad.addAll(g.returnCheck(s));
    if (!bad.isEmpty()) {
      StringBuilder b = new StringBuilder("<html><body style='width:380px'>" + I18n.t("ui.manual.putRight") + "<ul>");
      for (Msg m : bad) b.append("<li>").append(BattleNotes.esc(I18n.r(g, m))).append("</li>");
      JOptionPane.showMessageDialog(this, b.append("</ul></body></html>").toString(), I18n.t("ui.manual.backTitle"), JOptionPane.WARNING_MESSAGE); return;
    }
    String at = rulesOnAt(g); if (at == null) return;
    try { act(new Action(Action.Type.OVERRIDE, "MANUAL", "ALL", "0", "-", at)); } catch (IllegalArgumentException ex) { flash(I18n.err(g, ex)); }   // as it stands (Mark, 19 Nov 2026)
  }
  /** Turning the rules on is immediate (core standards; Mark, 20 Nov 2026: "A Popup is ok - with Cancel or OK the only
   *  options"): one OK or Cancel, saying where play goes on: as it stands, or, with a battle left half-fought (which can't
   *  be resumed), from the start of the active side's turn. Null on Cancel. */
  String rulesOnAt(Game g) {
    boolean half = g.halfFought();
    String text = half ? I18n.t("ui.manual.rulesOnTurn", I18n.side(g, g.active())) : I18n.t("ui.manual.rulesOn");
    int k = JOptionPane.showConfirmDialog(this, "<html><body style='width:340px'>" + text + "</body></html>", I18n.t("ui.manual.backTitle"), JOptionPane.OK_CANCEL_OPTION, JOptionPane.QUESTION_MESSAGE);
    if (k != JOptionPane.OK_OPTION) return null;
    return half ? "TURN:" + g.active().name() : "STAND";
  }
  /** Back to the rules (#32): the return-to-rules check first (what to put right, and Manual stays on), then play goes on
   *  as it stands (19 Nov 2026; before, the player chose this army's turn, the other army's turn or as it stands). */
  void backToRules(Side s) {
    Game g = c.game();
    List<Msg> bad = g.returnCheck(s);
    if (!bad.isEmpty()) {
      StringBuilder b = new StringBuilder("<html><body style='width:380px'>" + I18n.t("ui.manual.putRight") + "<ul>");
      for (Msg m : bad) b.append("<li>").append(BattleNotes.esc(I18n.r(g, m))).append("</li>");
      JOptionPane.showMessageDialog(this, b.append("</ul></body></html>").toString(), I18n.t("ui.manual.backTitle"), JOptionPane.WARNING_MESSAGE); return;
    }
    String at = rulesOnAt(g); if (at == null) return;
    int inManual = 0; for (Side x : Side.values()) if (g.manual(x)) inManual++;
    if (at.startsWith("TURN:") && inManual > 1) at = "STAND";   // another army stays in Manual: the turn restarts when the last one leaves
    act(new Action(Action.Type.OVERRIDE, "MANUAL", s.name(), "0", "-", at));   // as it stands (Mark, 19 Nov 2026)
  }
  /** Start game (#30): pressed by the side that moves first; elsewhere greyed out, the hover saying who presses it. */
  JButton startButton(boolean primary, boolean fromTour) {
    JButton b = button(I18n.t("ui.panel.startGame"), () -> { if (fromTour) tourStep = -1; c.startGame(); refresh(); }, primary);
    if (!c.mayStart()) ccue.ui.FrontDoor.suppress(b, c.startHint());   // readable, the hover says who presses it (core standards "Unavailable buttons readable")
    return b;
  }
  /** The button that ends the turn says whether combats are left (Mark, 19 Nov 2026: "too easy to end the turn with pending
   *  combats"): red with "!" and the count while units can still battle, green with a tick when none can. Shape, symbol and
   *  words carry it as well as the colour (colour-blind players). The last button added is the Finish combat button. */
  /** Order One Unit's keep (Epic): every card drawn as its picture in a window of its own (a pair as two cards). */
  /** The play buttons for a card: Counter Attack with its copy chosen shows only that copy's plays. */
  /** Epic cards first: cards are chosen, then played together (games without EPIC_SEQ play each card at once). */
  static boolean staging(Game g) { return g.epic != null && g.option(Epic.SEQ) && g.solo == null && g.allies() == null; }   // four players: one card each, played at a click   // CDG solo: one card per Fate Die roll
  static int playCost(String p) { String[] f = p.split(":"); return f[0].equals("A") || f[0].equals("R") ? 3 : f.length > 2 && f[2].equals("I") ? 2 : f[1].length(); }
  /** The staged plays end the card phase (an Army play, or every Field General given a card). */
  boolean stagedEnds() {
    Game g = c.game(); int cost = g == null || g.epic == null ? 0 : g.epic.costUsed();
    for (Object[] s : staged) { if (((String) s[2]).startsWith("A") || ((String) s[2]).startsWith("R")) return true; cost += playCost((String) s[2]); }
    return cost >= 3;
  }
  /** The staged play of the card at this place in the hand, or null. */
  String stagedAt(int at) { for (Object[] s : staged) if ((Integer) s[0] == at) return (String) s[2]; return null; }
  /** Of the card's plays, those still open after the staged ones: no Army play after another card, no section twice,
   *  no more than three Field Generals, and a pair for Inspired Leadership. */
  List<String> openPlays(Game g, Card cd, List<String> ps) {
    if (staged.isEmpty()) return ps;
    int left = 3 - g.epic.costUsed(); StringBuilder used = new StringBuilder(); int copies = Collections.frequency(g.hand(g.active()), cd);
    for (Object[] s : staged) {
      String p = (String) s[2]; String[] f = p.split(":");
      if (f[0].equals("A") || f[0].equals("R")) return Collections.emptyList();
      left -= playCost(p); used.append(f[1]);
      if (s[1] == cd) copies -= f.length > 2 && f[2].equals("I") ? 2 : 1;
    }
    List<String> out = new ArrayList<>();
    for (String p : ps) {
      String[] f = p.split(":");
      if (f[0].equals("A") || f[0].equals("R") || playCost(p) > left || copies < 1) continue;
      boolean clash = false; for (char ch : f[1].toCharArray()) if (used.indexOf(String.valueOf(ch)) >= 0) clash = true;
      if (clash || f.length > 2 && f[2].equals("I") && copies < 2) continue;
      out.add(p);
    }
    return out;
  }
  /** The cards Counter Attack may copy, less those the cards already chosen leave no room for. */
  List<Integer> counterOpen(Game g, Side s) {
    List<Integer> ch = g.epic.counterChoices(g, s);
    if (!staging(g) || staged.isEmpty()) return ch;
    List<String> open = openPlays(g, Card.COUNTER_ATTACK, g.epic.buttonPlays(g, Card.COUNTER_ATTACK));
    List<Integer> out = new ArrayList<>();
    for (int i : ch) for (String p : open) if (p.endsWith(":C" + i) && !out.contains(i)) out.add(i);
    return out;
  }
  void stage(Card cd, int at, String play) {
    staged.add(new Object[] { at, cd, play }); selectedCard = null; counterPick = null; refresh();
  }
  /** Plays the staged cards in the order chosen; with finish, the card phase then ends (Done). A card the rules no longer
   *  allow, or a play still on its way, stops there and leaves the rest chosen. */
  void playStaged(boolean finish) {
    selectedCard = null; counterPick = null;
    Side me = hand.handSide();
    List<Object[]> todo = new ArrayList<>(staged); staged.clear();   // a refresh while playing must not lose or replay them
    for (int k = 0; k < todo.size(); k++) {
      Game g = c.game(); Decision d = g.decision();
      if (d == null || d.kind != Kind.EPIC_PLAY || d.side != me) break;
      Object[] s = todo.get(k); Card cd = (Card) s[1]; String p = (String) s[2];
      if (!g.epic.plays(g, cd).contains(p)) { flash(I18n.t("ui.panel.cannotPlay", I18n.card(cd))); refresh(); return; }
      act(new Action(Action.Type.PLAY_CARD, cd.name(), p));
      if (c.game().decision() == d) { staged.addAll(todo.subList(k, todo.size())); refresh(); return; }   // not taken yet (queued): the rest stay chosen
    }
    if (finish) {
      Decision d = c.game().decision();
      if (d != null && d.kind == Kind.EPIC_PLAY && d.side == me && d.options.contains("DONE")) act(new Action(Action.Type.DECLINE));
    }
    refresh();
  }
  List<String> playsShown(Game g, Card cd) {
    List<String> ps = g.epic.buttonPlays(g, cd);
    if (cd != Card.COUNTER_ATTACK || counterPick == null) return ps;
    List<String> out = new ArrayList<>(); for (String p : ps) if (p.endsWith(":C" + counterPick)) out.add(p);
    return out.isEmpty() ? ps : out;
  }
  /** Counter Attack (Epic) with more than one card to copy (Mark, 21 Nov 2026): the cards it may copy as their pictures;
   *  a click on one shows its section or Army plays on the card as usual; Cancel puts it back in the hand. */
  void counterChooser(Game g, Decision d) {
    Side s = hand.handSide();
    List<Integer> ch = counterOpen(g, s);
    if (ch.size() < 2) { counterChoosing = false; return; }
    List<java.awt.image.BufferedImage> faces = new ArrayList<>(); List<String> names = new ArrayList<>();
    for (int i : ch) { Card e = g.epic.counterCopy(s, i); faces.add(CardFaces.counterChoosing(e)); names.add(I18n.card(e)); }
    ccue.ui.CardChooser.show("counter", this, I18n.t("ui.chooser.counterTitle"), I18n.t("ui.chooser.counterPrompt"), faces, names, null, k -> {
      if (k < 0 || k >= ch.size()) return;
      ccue.ui.CardChooser.close(); counterChoosing = false; counterPick = ch.get(k);
      hand.playOrLift(g, Card.COUNTER_ATTACK, hand.shown(g, s).indexOf(Card.COUNTER_ATTACK));
    });
  }
  void keepChooser(Game g, Decision d, String prompt) {
    List<java.awt.image.BufferedImage> faces = new ArrayList<>(); List<String> names = new ArrayList<>();
    for (Card cd : d.cards) { faces.add(CardFaces.image(cd)); names.add(I18n.card(cd)); }
    List<Card> offer = new ArrayList<>(d.cards);
    ccue.ui.CardChooser.show("keep", this, I18n.t("ui.chooser.keepTitle"), prompt, faces, names, null, i -> {
      if (i >= 0 && i < offer.size()) act(new Action(Action.Type.CHOOSE_CARD, offer.get(i).name()));
    });
  }
  /** Epic: this screen's player orders (or ends ordering): his own landed cards go to the played row. */
  // ------------------------------------------------------------------ Full auto (Quick setup; core v0.40.0)

  /** History size before this player's last own step (-1: none pending). */
  int ownStepFrom = -1;
  /**
   * Full auto (Opt AUTO_END_PHASE; Mark, 22 Nov 2026): straight after this player's own step, a movement or battle phase
   * with nothing left to do ends by itself. Movement: no ordered unit can still move. Battle: no ordered unit has a
   * target, and no Darken the Sky second round is due. Only after a step of his own (never on an undo, a log being
   * stepped through or the other side's move), only where he could press the Done button, and never in Manual. Battle
   * back, evade and every other choice stay his: only the phase's Done is pressed.
   */
  void autoEndPhase(Game g) {
    int from = ownStepFrom; ownStepFrom = -1;
    if (from < 0 || g.historySize() <= from || !ViewOptions.on(ViewOptions.Opt.AUTO_END_PHASE) || g.phase() == Game.Phase.OVER) return;
    Decision d = g.decision();
    if (d == null || d.side == null || !c.canFinish(d) || c.canCorrect(d.side)) return;
    Action done = null;
    if (d.kind == Kind.MOVE && d.pieces.isEmpty()) done = new Action(Action.Type.MOVES_DONE);
    else if (d.kind == Kind.COMBAT && g.secondRoundDue() == null) {
      boolean any = false; for (int id : d.pieces) if (!g.targets(g.piece(id)).isEmpty()) { any = true; break; }
      if (!any) done = new Action(Action.Type.COMBAT_DONE);
    }
    if (done == null) return;
    final Action a = done; final int at = g.historySize();
    SwingUtilities.invokeLater(() -> {   // after this refresh, and only if nothing has happened since
      Game g2 = c.game(); if (g2 != g || g2.historySize() != at || g2.decision() != d) return;
      board.selected = null;
      try { c.act(a); } catch (IllegalArgumentException ex) { return; }
      refresh();
    });
  }

  void ordersBegun(Action a) {
    { Game g0 = c.game(); ownStepFrom = g0 == null ? -1 : g0.historySize(); }   // Full auto: a step of this player's own
    Game g = c.game(); Decision d = g == null ? null : g.decision();
    if (g == null || g.epic == null || d == null || d.kind != Kind.ORDER) return;
    if (a.type == Action.Type.ORDER || a.type == Action.Type.ORDERS_DONE || a.type == Action.Type.UNORDER) board.landing.ordersBegun(d.side);
  }
  /** Mark, Issus Game 011 (a second Done lost a combat, and a whole turn): a Done that would throw orders, a move or a
   *  battle away asks first, with "don't ask again" (Display option ASK_BEFORE_WASTE). True: go ahead. */
  private static final Map<String, BufferedImage> smoothCache = new HashMap<>();
  /** An image drawn small without jagged edges: reduced in halves, then bicubic, at the screen's own pixel density
   *  (a Retina screen draws at twice the size), and kept (Mark, 23 Nov 2026: "use good resolution for the card back icons"). */
  static void drawSmooth(Graphics2D gr, BufferedImage src, int x, int y, int w, int h) {
    double sc = Math.max(1, gr.getTransform().getScaleX());
    int tw = Math.max(1, (int) Math.round(w * sc)), th = Math.max(1, (int) Math.round(h * sc));
    BufferedImage im;
    synchronized (smoothCache) {
      im = smoothCache.computeIfAbsent(System.identityHashCode(src) + ":" + tw + "x" + th, k -> {
        BufferedImage cur = src;
        while (cur.getWidth() / 2 >= tw && cur.getHeight() / 2 >= th) cur = scaledTo(cur, cur.getWidth() / 2, cur.getHeight() / 2);
        return cur.getWidth() == tw && cur.getHeight() == th ? cur : scaledTo(cur, tw, th);
      });
    }
    Object ip = gr.getRenderingHint(RenderingHints.KEY_INTERPOLATION);
    gr.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    gr.drawImage(im, x, y, w, h, null);
    if (ip != null) gr.setRenderingHint(RenderingHints.KEY_INTERPOLATION, ip);
  }
  private static BufferedImage scaledTo(BufferedImage cur, int w, int h) {
    BufferedImage nx = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
    Graphics2D g2 = nx.createGraphics();
    g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
    g2.drawImage(cur, 0, 0, w, h, null); g2.dispose(); return nx;
  }
  boolean askWaste(String text) {
    if (!ViewOptions.on(ViewOptions.Opt.ASK_BEFORE_WASTE) || GraphicsEnvironment.isHeadless()) return true;
    JCheckBox stop = new JCheckBox(I18n.t("ui.waste.dontAsk"));
    JPanel p = new JPanel(new BorderLayout(4, 8)); p.add(new JLabel("<html><body style='width:340px'>" + text + "</body></html>"), BorderLayout.CENTER); p.add(stop, BorderLayout.SOUTH);
    Object[] opts = { I18n.t("ui.waste.go"), I18n.t("ui.waste.back") };
    int k = JOptionPane.showOptionDialog(this, p, I18n.t("ui.waste.title"), JOptionPane.DEFAULT_OPTION, JOptionPane.QUESTION_MESSAGE, null, opts, opts[1]);
    if (k == 0 && stop.isSelected()) ViewOptions.set(ViewOptions.Opt.ASK_BEFORE_WASTE, false);
    return k == 0;
  }
  /** Ordered units that have not moved and could not battle once movement ends (tried on a copy of the game). */
  int idleAfterMoves(Game g) {
    try {
      Game copy = g.copyOrReplay();
      copy.apply(new Action(Action.Type.MOVES_DONE));
      Decision nd = copy.decision();
      int n = 0;
      for (Piece p : g.pieces()) if (!p.gone && p.hex != null && p.side == g.active() && p.ordered && !p.isLeader() && p.moved == 0
          && (nd == null || nd.kind != Kind.COMBAT || !nd.pieces.contains(p.id))) n++;
      return n;
    } catch (RuntimeException | LinkageError e) { return 0; }   // a check that cannot be made never blocks the Done (Marathon, 0.1.143)
  }
  /** The way on says what is left (core standard "End turn says what is left"; Mark, 30 Dec 2026, on the combat strip:
   *  "retain the "!" for red (some units can still combat) but just put the details "x units can..." as a mouseover on
   *  the button", then "same for the Finish Movement buttons"): the label stays plain; Costly (red, "!") while units can
   *  still act, Go with a tick when none can (PromptKit draws core EndTurnCue's octagon and tick); the count is in the hover. */
  void endTurnCue(int left) { endCue("ui.panel.finishCombat", left, "ui.panel.finishCombatLeftTip", "ui.panel.finishCombatReadyTip"); }
  void endCue(String labelKey, int left, String leftTip, String readyTip) {
    if (promptButtons.getComponentCount() == 0) return;
    Component last = null;
    for (Component x : promptButtons.getComponents()) if (x instanceof JButton && I18n.t(labelKey).equals(ccue.ui.PromptKit.text((JButton) x))) last = x;
    if (last == null) return;
    JButton b = (JButton) last;
    if (left > 0) { ccue.ui.PromptKit.setRole(b, ccue.ui.PromptKit.Role.COSTLY, false); b.setToolTipText(I18n.t(leftTip, left)); }
    else { ccue.ui.PromptKit.setRole(b, ccue.ui.PromptKit.Role.GO, true); b.setToolTipText(I18n.t(readyTip)); }
  }
  /** Every tour card's "Don't show these in future games" (core standards "Tours on for everyone, off in one click"):
   *  ticked, tours are off from the next game; this one goes on as it is. */
  public static JCheckBox toursOffTick(java.util.function.BooleanSupplier off, java.util.function.Consumer<Boolean> set) {
    JCheckBox t = new JCheckBox(I18n.t("ui.tour.offTick"), off.getAsBoolean());
    t.setOpaque(false); t.setToolTipText(I18n.t("ui.tour.offTickTip"));
    t.addActionListener(e -> set.accept(t.isSelected()));
    return t;
  }
  /** A prompt button (core v0.67.0 PromptKit): the step's main way on is Go; Cancel, Back, Stay, Skip and Pass are Decline;
   *  the rest are Optional. The row is laid out Go, Decline/Costly, Optional once the prompt is built ({@link #donePrompt}). */
  /** The activated card's face, small, ahead of the guidance. */
  void cardAhead(Card cd) {
    BufferedImage im = cd == null ? null : CardFaces.image(cd); if (im == null) return;
    int hh = 40, ww = Math.max(1, im.getWidth() * hh / Math.max(1, im.getHeight()));
    promptCard.setIcon(ccue.ui.SharpIcon.of(im, ww, hh));
    promptCard.setToolTipText(I18n.card(cd));
  }
  /** How many steps back the card was played, while every one of them can still be undone here (nothing revealed: no
   *  dice, no card drawn: only orders given since), and the play is this seat's; 0 when the play can no longer be taken
   *  back. Not in Epic. Worked out from the recorded steps, once a step (nothing replayed on the Swing thread). */
  int takeBackPlay(Game g) {
    if (g.epic != null || !c.canUndo()) return 0;
    int hs = g.historySize();
    if (hs == takeBackAt && g == takeBackGame) return takeBackN;
    takeBackAt = hs; takeBackGame = g; takeBackN = 0;
    List<String> h = g.encodedHistory();
    for (int k = h.size() - 1, n = 1; k >= 1 && n <= 12; k--, n++) {
      Action a; try { a = Action.decode(h.get(k)); } catch (RuntimeException e) { return 0; }
      if (h.get(k).contains("|~")) return 0;   // dice rolled (or a draw seen) since: the play stands
      if (a.type == Action.Type.PLAY_CARD) { takeBackN = h.size() - k; return takeBackN; }
      if (a.type != Action.Type.ORDER && a.type != Action.Type.UNORDER) return 0;   // only orders given since
    }
    return 0;
  }
  private int takeBackAt = -1, takeBackN; private Game takeBackGame;
  JButton button(String s, Runnable r, boolean primary) {
    return button(s, r, primary ? ccue.ui.PromptKit.Role.GO : declines().contains(s) ? ccue.ui.PromptKit.Role.DECLINE : ccue.ui.PromptKit.Role.OPTIONAL, null);
  }
  JButton button(String s, Runnable r, ccue.ui.PromptKit.Role role, Icon icon) {
    JButton b = ccue.ui.PromptKit.button(s, role, icon, r);
    promptButtons.add(b);
    return b;
  }
  static final String[] DECLINE_KEYS = { "ui.chooser.cancel", "ui.panel.tourBack", "ui.panel.epicClear", "ui.panel.epicPass", "ui.panel.epicSkip",
      "ui.panel.epicNoOrder", "ui.panel.dsCancel", "ui.panel.passTurn", "ui.panel.passTurnN", "ui.panel.skipCard",
      "ui.panel.stay", "ui.panel.retreatStop", "ui.panel.noBonusAttack", "ui.panel.firstConcede", "ui.panel.retreatInFull" };
  private java.util.Set<String> declines;
  java.util.Set<String> declines() {
    if (declines == null) { declines = new java.util.HashSet<>(); for (String k : DECLINE_KEYS) if (I18n.has(k)) declines.add(I18n.t(k)); }
    return declines;
  }
  /** Go first, then Decline and Costly, Optional last; and the tag before the sentence (core standard "The step tag"). */
  void stepTag() {
    java.util.List<JButton> bs = new ArrayList<>(); java.util.List<Component> rest = new ArrayList<>();
    for (Component x : promptButtons.getComponents()) if (x instanceof JButton && ccue.ui.PromptKit.role((JButton) x) != null) bs.add((JButton) x); else rest.add(x);
    if (!bs.isEmpty()) { promptButtons.removeAll(); for (JButton b : ccue.ui.ChoiceBubble.answerOrder(wayOnLast(ccue.ui.PromptKit.ordered(bs)), answersLeft)) promptButtons.add(b); for (Component x : rest) promptButtons.add(x); }
    Game g = c.game(); Decision d = g == null ? null : g.decision();
    if (g == null || d == null || g.historySize() == 0 || tourStep >= 0 || d.kind == Kind.GAME_OVER || flashText != null || c.isObserver()) { promptTag.set(null, null, null); attention.waiting(null); return; }
    ccue.ui.PromptAttention.gameStarted("CCA", Integer.toHexString(g.firstAction().hashCode()));
    if (!c.canActOn(d)) { promptTag.set(ccue.ui.PromptKit.Step.WAITING, I18n.t("ui.tag.waiting"), null); attention.waiting(null); return; }
    boolean choice = d.side != g.active();
    for (JButton b : bs) choice |= ccue.ui.PromptKit.role(b) == ccue.ui.PromptKit.Role.DECLINE;
    ccue.ui.PromptKit.Step st = choice ? ccue.ui.PromptKit.Step.CHOICE : ccue.ui.PromptKit.Step.MOVE;
    boolean both = c.canAct(Side.TOP) && c.canAct(Side.BOTTOM);
    if (both) promptTag.set(st, I18n.t(choice ? "ui.tag.sideChoice" : "ui.tag.sideMove", I18n.side(g, d.side)), board.sideColor(d.side));
    else promptTag.set(st, I18n.t(choice ? "ui.tag.yourChoice" : "ui.tag.yourMove"), null);
    // the gold edge: a question for this screen, once the dice and moves before it have been shown (the prompt is held till
    // then: promptHold); a new turn passed over from the other player counts too, but not one's own next step
    Object ask = null;
    if (!board.holdPrompt(d) && (ASK_KINDS.contains(d.kind) || ((d.kind == Kind.PLAY_CARD || d.kind == Kind.EPIC_PLAY) && !both)))
      ask = g.historySize() + ":" + d.kind + ":" + d.side;
    attention.waiting(ask);
    // the tag names the step's owner, so the sentence no longer starts with the side's name
    String t = promptText.getText(), side = I18n.side(g, d.side);
    if (t != null && t.startsWith(side + ": ")) promptText.setText(t.substring(side.length() + 2));
  }
  void act(Action a) {
    ordersBegun(a);
    try { c.act(a); } catch (IllegalArgumentException ex) { flash(I18n.err(c.game(), ex)); }
    refresh();
  }

  // ------------------------------------------------------------------ overrides

  /** An umpire override with the player's reason (logged; a connected opponent is asked to agree). */
  void overrideWithReason(String op, String... args) {
    String reason = JOptionPane.showInputDialog(this, I18n.t("ui.panel.overrideReason"), I18n.t("ui.panel.overrideTitle"), JOptionPane.QUESTION_MESSAGE);
    if (reason == null || reason.trim().isEmpty()) return;
    List<String> a = new ArrayList<>(); a.add(op); a.addAll(Arrays.asList(args)); a.add(reason.trim());
    try { c.requestOverride(new Action(Action.Type.OVERRIDE, a.toArray(new String[0]))); } catch (IllegalArgumentException ex) { flash(I18n.err(c.game(), ex)); }
    refresh();
  }
  /** A hand correction: at once, or (a competitive game online against a person) put to the opponent first. */
  void handFix(String op, String side) {
    Game g = c.game(); if (g == null) return;
    boolean elsewhere = c.online() && !(c.canAct(Side.TOP) && c.canAct(Side.BOTTOM));
    ccue.engine.PlayFlow.Correction k = ccue.engine.PlayFlow.correction(g.option("SECURE_DICE"), elsewhere);
    if (k == ccue.engine.PlayFlow.Correction.OPPONENT_APPROVES) { overrideWithReason(op, side); return; }   // the connected opponent agrees first
    if (g.option("SECURE_DICE") && !elsewhere && !(c.canAct(Side.TOP) && c.canAct(Side.BOTTOM))) { flash(I18n.t("ui.module.competitiveHandFix")); return; }   // competitive, opponent away: not alone
    String reason = JOptionPane.showInputDialog(this, I18n.t("ui.panel.overrideReason"), I18n.t("ui.panel.overrideTitle"), JOptionPane.QUESTION_MESSAGE);
    if (reason == null || reason.trim().isEmpty()) return;
    act(new Action(Action.Type.OVERRIDE, op, side, reason.trim()));
  }
  void bannerOverride() {
    Game g = c.game(); if (g == null || g.historySize() == 0) return;
    Object[] opts = { I18n.t("ui.panel.bannerPlus", I18n.side(g, Side.TOP)), I18n.t("ui.panel.bannerMinus", I18n.side(g, Side.TOP)), I18n.t("ui.panel.bannerPlus", I18n.side(g, Side.BOTTOM)), I18n.t("ui.panel.bannerMinus", I18n.side(g, Side.BOTTOM)) };
    Object o = JOptionPane.showInputDialog(this, I18n.t("ui.panel.adjustBanners"), I18n.t("ui.panel.overrideTitle"), JOptionPane.QUESTION_MESSAGE, null, opts, opts[0]);
    if (o == null) return;
    int i = Arrays.asList(opts).indexOf(o);
    Side s = i < 2 ? Side.TOP : Side.BOTTOM;
    overrideWithReason("BANNERS", s.name(), String.valueOf(Math.max(0, g.banners(s) + (i % 2 == 0 ? 1 : -1))));
  }
  void concede() {
    Game g = c.game(); if (g == null || g.historySize() == 0 || g.phase() == Game.Phase.OVER) return;
    Side s = c.viewSide();
    if (!c.canAct(s) || !c.canSeeHand(s)) return;   // team play: the Overall Commander concedes
    int ok = JOptionPane.showConfirmDialog(this, I18n.t("ui.panel.concedeConfirm", I18n.side(g, s)), I18n.t("ui.panel.concede"), JOptionPane.YES_NO_OPTION);
    if (ok == JOptionPane.YES_OPTION) act(new Action(Action.Type.CONCEDE, s.name()));
  }

  // ------------------------------------------------------------------ status strip

  /** One side's part of the strip: its Victory Banner block, army and commander, player, phase and Victory Banners. */
  /**
   * Before the start: the same battle with its opening deal made on a copy, so the side bars show each side's Command as
   * it will begin (an Epic army's hand, a CDG solo army's level), not the empty hands of a battle set out and waiting for
   * Start (core OpeningCounts, standards row "Opening counts by icon before the start", v0.254.0; Napoleonics #223). The
   * numbers only; the copy's cards are its own and never the game's. A game under way: itself.
   */
  Game opening(Game g) {
    if (g.historySize() > 0) return g;
    Set<String> o = new TreeSet<>(c.setOutOptions() != null ? c.setOutOptions() : g.options());
    o.removeIf(x -> x.startsWith("AI:") || x.startsWith("DICE:") || x.equals("SECURE_DICE") || x.startsWith("HIDDEN_HANDS") || x.startsWith("HANDS_"));
    return openingCounts.of(g, false, o, () -> {
      try { Game t = new Game(g.scenario, new Random()); t.start(o); return t; }
      catch (RuntimeException e) { org.slf4j.LoggerFactory.getLogger(GamePanel.class).warn("CCAue: no opening counts for " + g.scenario.code, e); return null; }
    });
  }
  private final ccue.ui.OpeningCounts<Game> openingCounts = new ccue.ui.OpeningCounts<>();   // core v0.254.0

  final class StatusBar extends JComponent {
    static final int H = 50;
    Game g; Side s; boolean compact;
    /** Laid out right to left (emblem at the right edge); the banners still fill left to right. */
    boolean mirror;
    StatusBar() {
      setPreferredSize(new Dimension(400, H));
      addMouseListener(new MouseAdapter() {
        @Override public void mousePressed(MouseEvent e) {   // show (or stop showing) this side's hand
          if (g == null) return;
          if (vbArea != null && vbArea.contains(e.getPoint())) { BannerTrack.toggle(StatusBar.this, GamePanel.this, s); return; }   // the banner track
          if (clockArea != null && clockArea.contains(e.getPoint())) { c.toggleClocks(); leftBar.repaint(); rightBar.repaint(); return; }   // Pause / Resume
          // the hand icon with its card count: the hand's window again, if it is closed or minimised (core v0.230.0 HandWin.open;
          // Mark, 1 Jan 2027, 11:12), showing this side's hand
          if (cardArea != null && cardArea.contains(e.getPoint()) && handCore != null && handCore.away()) { pinnedHand = s; pinnedTurn = g.turn(); handCore.open(); hand.repaint(); return; }
          if (pinnedHand == s) pinnedHand = null; else { pinnedHand = s; pinnedTurn = g.turn(); }
          hand.repaint();
        }
      });
    }
    void set(Game g, Side s) { this.g = g; this.s = s; repaint(); }
    /** Where the hand icon with its card count was last drawn. */
    Rectangle cardArea;
    /** The banner count and slots as last painted: a click opens the Victory Banner track. */
    Rectangle vbArea;
    /** The clock as last painted: a click pauses or resumes both clocks. */
    Rectangle clockArea;
    /** A film's banners still flying to this bar (GameFilm): their slots stay empty until they land. */
    int pending;
    /** The banner count as last shown, and when it last went up (its number grows and flashes: Mark, 27 Nov 2026). */
    int shownHave = -1; long flashFrom = Long.MIN_VALUE / 2; Game lastGame;
    static final int FLASH_MS = 1400;
    final javax.swing.Timer flashTimer = new javax.swing.Timer(40, e -> { repaint(); if (Clock.now() - flashFrom > FLASH_MS) ((javax.swing.Timer) e.getSource()).stop(); });
    /** The banner slots as last painted (bar coordinates) and the army's banner block, for a film's flying banner. */
    final List<Rectangle> slotRects = new ArrayList<>(); BufferedImage slotEmblem;
    @Override protected void paintComponent(Graphics g0) {
      if (g == null || c.game() == null) return;
      Graphics2D gr = (Graphics2D) g0.create();
      gr.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      gr.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
      gr.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
      Color sc = board.sideColor(s);
      boolean active = g.active() == s && g.phase() != Game.Phase.OVER && g.historySize() > 0;
      // the side not deciding: only its army's label shrinks and its half dims; the rest (names, banner track, the
      // command card) keeps its full size (Mark, 27 Nov 2026: "the main game on turn feature is overburdened")
      final boolean dim = this.compact, compact = false;
      gr.setPaint(new GradientPaint(0, 0, dim ? sc.darker().darker() : sc.darker(), 0, getHeight(), dim ? sc.darker() : sc));
      gr.fillRect(0, 0, getWidth(), getHeight());
      if (!dim && active) { gr.setColor(GOLD); gr.setStroke(new BasicStroke(3f)); gr.drawRect(1, 1, getWidth() - 3, getHeight() - 3); }
      gr.setColor(new Color(0, 0, 0, 90)); gr.drawLine(getWidth() - 1, 0, getWidth() - 1, getHeight());
      BufferedImage emb = BoardCanvas.sideEmblem(g, s), label = BoardCanvas.armyLabel(g, s);
      int pw = dim ? 30 : 40;
      // the computer opponent's badge, beside the label at the bar's edge, never over it; left out on a narrow bar
      BufferedImage av = c.avatar(s);
      int avD = dim ? 24 : 32, avW = av != null && getWidth() >= 380 ? avD + 6 : 0;
      if (avW > 0) { int ax = mirror ? getWidth() - 8 - avD : 8; gr.drawImage(av, ax, (H - avD) / 2, avD, avD, null); }
      int x = mirror ? getWidth() - 8 - avW - pw : 8 + avW;
      if (label != null) { Object q = gr.getRenderingHint(RenderingHints.KEY_INTERPOLATION); gr.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        gr.drawImage(label, x, (H - pw) / 2, pw, pw, null); gr.setRenderingHint(RenderingHints.KEY_INTERPOLATION, q); }   // the army's label, not its block
      int textEdge = mirror ? x - 9 : x + pw + 9;
      Font nameF = new Font("Serif", Font.BOLD, compact ? 14 : 18), subF = new Font("SansSerif", Font.PLAIN, compact ? 10 : 12);
      String cmd = g.scenario.commander.get(s);
      String name = I18n.side(g, s) + (cmd != null && !cmd.trim().isEmpty() && !cmd.equalsIgnoreCase("unknown") ? " — " + cmd : "");
      String pl = c.playerName(s);
      String clock = c.clockText(s);   // the side's thinking time (online games): after the player, before the state
      String clockShown = clock == null ? null : c.clocksPaused() ? I18n.t("ui.clock.paused", clock) : clock;
      String sub = (pl != null ? pl + " · " : "") + (clockShown != null ? clockShown + " · " : "") + (active ? I18n.t("ui.panel.toPlay", phaseText(g)) : g.historySize() == 0 ? (g.scenario.first == s ? I18n.t("ui.panel.movesFirst") : "") : I18n.t("ui.panel.waiting"));
      int need = g.bannersNeeded(s), have = Math.max(0, g.banners(s) - heldBanners(s));   // a banner counts once its battle has been shown
      int iw = compact ? 18 : 24, ih = iw, step0 = iw + (compact ? 2 : 4);
      // #42 (core "Side bar counts as icons; no cut-off text"): the hand as a card-back icon with its count, at the bar's
      // outer end; the text never cut off: the commander, then the player's name, give way first (all in the hover)
      // One icon a side (Mark, 19 Nov 2026: "why the double card icons?"): the army's cards face down, counted as its
      // Command (Issus game 6, Mark: the cards it holds, the card being played included), so an Army Command card's reach
      // reads at a glance; Command only, in the hover too (Mark: "just the command is fine. it's all we need to know")
      // and in Epic its maximum, the Command the army has now (Mark: "the max command also"; "really for Epic"): "7 / 8"
      // also standard scenarios whose hand grows towards a size (handgrow:), with that size as the maximum (Mark: "except in
      // scenarios that start below or above a command and work up or down towards it")
      Integer grow = g.scenario.handGrow.get(s);
      boolean twoPart = g.board.isEpic() || grow != null;
      // as tall as the army's label, with a slight margin (Mark, 22 Nov 2026: "can be bigger too")
      Game og = opening(g);   // before the start: the counts the battle will begin with (core OpeningCounts)
      int command = og.armyCommand(s), maxCmd = g.board.isEpic() || grow == null ? og.commandNow(s) : Math.max(grow, og.commandNow(s)), ch = compact ? 32 : 40, cw = Math.round(ch / 1.4f);
      int cx = mirror ? 8 : getWidth() - 8 - cw, cy = (H - ch) / 2;
      // Epic (Mark, 23 Nov 2026): the card as close to the bar's lower edge as it is to its top, growing out towards the
      // bar's nearer end (the left army's to the right, the right army's to the left), its badge twice the size
      boolean epicCard = g.board.isEpic();
      if (epicCard && getHeight() > H) {
        int grown = getHeight() - 2 * cy, gw = Math.round(grown / 1.4f);
        if (mirror) { int right = cx + cw; cx = Math.max(3, right - gw); }
        else cx = Math.min(cx, getWidth() - 3 - gw);
        ch = grown; cw = gw;
      }
      BufferedImage back = CardFaces.back();
      cardArea = new Rectangle(cx, cy, cw, ch);
      if (back != null) drawSmooth(gr, back, cx, cy, cw, ch); else { gr.setColor(new Color(0x7a2a1a)); gr.fillRoundRect(cx, cy, cw, ch, 4, 4); }
      gr.setColor(new Color(255, 255, 255, 160)); gr.setStroke(new BasicStroke(1f)); gr.drawRoundRect(cx, cy, cw - 1, ch - 1, 4, 4);
      { // Mark, 19 Nov 2026: "(current command) / (max command)", the current Command bold and slightly larger
        // drawn into the card icon, wholly inside it with a margin, so it stays inside the army's band (Mark, 22 Nov 2026)
        // centred on the card's outer edge as seen from the middle of the bar: the left side's on its left edge, the right side's on its right (Mark, 22 Nov 2026)
        String a1 = String.valueOf(command), a2 = twoPart ? "/" + maxCmd : "";   // the maximum only where the hand can differ from it
        int bigPt = Math.round((compact ? 13 : 16) * (epicCard ? 2 : 1) * 0.9f); Font big, small; FontMetrics fb, fs;
        int fitW = epicCard ? cw * 3 / 2 : cw - 4;   // the Epic badge may stand out past the card (it sits on its edge)
        do {
          big = new Font("SansSerif", Font.BOLD, bigPt); small = new Font("SansSerif", Font.PLAIN, Math.max(7, bigPt * 3 / 4));
          fb = gr.getFontMetrics(big); fs = gr.getFontMetrics(small);
        } while ((fb.stringWidth(a1) + fs.stringWidth(a2) + 6 > fitW || epicCard && fb.getAscent() + 2 > ch * 7 / 10) && --bigPt > 7);
        int d = fb.getAscent() + 2, bw = fb.stringWidth(a1) + fs.stringWidth(a2) + 6, dx = (mirror ? cx + cw : cx) - bw / 2, dy = cy + ch - d - 3;
        gr.setColor(new Color(0x8A6A1E)); gr.fillRoundRect(dx, dy, bw, d, d, d);
        int base = dy + (d + fb.getAscent() - fb.getDescent()) / 2;
        gr.setColor(new Color(255, 255, 255, 200)); gr.drawRoundRect(dx, dy, bw - 1, d - 1, d, d);
        gr.setColor(Color.WHITE); gr.setFont(big); gr.drawString(a1, dx + 3, base);
        if (!a2.isEmpty()) {   // the "/" centred up and down in the badge (Mark, 23 Nov 2026), the maximum on the line
          gr.setFont(small); int sx = dx + 3 + fb.stringWidth(a1);
          java.awt.geom.Rectangle2D sl = small.createGlyphVector(gr.getFontRenderContext(), "/").getVisualBounds();
          gr.drawString("/", sx, (int) Math.round(dy + d / 2.0 - (sl.getY() + sl.getHeight() / 2)));
          gr.drawString(a2.substring(1), sx + fs.stringWidth("/"), base);
        } }
      int iconRoom = cw + 40;
      int markers = Math.min(need, 12) * step0 + 20;
      int nameMax = Math.max(60, (mirror ? textEdge - iconRoom : getWidth() - textEdge - iconRoom) - markers);
      String full = name;
      Font nf = fit(gr, nameF, name, nameMax, compact ? 11 : 13);
      if (gr.getFontMetrics(nf).stringWidth(name) > nameMax) { name = I18n.side(g, s); nf = fit(gr, nameF, name, nameMax, 9); }   // the commander gives way
      gr.setFont(nf); String shown = name;
      String subFull = sub;
      Font sf = fit(gr, subF, sub, nameMax, compact ? 9 : 10);
      if (gr.getFontMetrics(sf).stringWidth(sub) > nameMax && pl != null) { sub = sub.substring(pl.length() + 3); sf = fit(gr, subF, sub, nameMax, 8); }   // then the player's name
      subF = sf; gr.setFont(subF); String subShown = sub;
      int nw = gr.getFontMetrics(nf).stringWidth(shown), sw = gr.getFontMetrics(subF).stringWidth(subShown), textW = Math.max(nw, sw);
      gr.setFont(nf); gr.setColor(Color.WHITE); gr.drawString(shown, mirror ? textEdge - nw : textEdge, compact ? 22 : 24);
      gr.setFont(subF); gr.setColor(new Color(255, 255, 255, 215)); gr.drawString(subShown, mirror ? textEdge - sw : textEdge, compact ? 38 : 42);
      clockArea = null;
      if (clockShown != null) {   // the clock's own spot in the line, for Pause / Resume
        int at = subShown.indexOf(clockShown);
        if (at >= 0) {
          FontMetrics fm = gr.getFontMetrics(subF); int x0 = (mirror ? textEdge - sw : textEdge) + fm.stringWidth(subShown.substring(0, at));
          clockArea = new Rectangle(x0 - 3, (compact ? 38 : 42) - fm.getAscent() - 2, fm.stringWidth(clockShown) + 6, fm.getHeight() + 4);
          if (c.clocksPaused()) { gr.setColor(new Color(255, 255, 255, 120)); gr.drawRoundRect(clockArea.x, clockArea.y, clockArea.width, clockArea.height, 6, 6); }
        }
      }
      // Victory Banners: a slot for each banner needed, filled with the army's banner block as they are won
      int gap = compact ? 12 : 20;
      int avail = mirror ? textEdge - textW - gap - 8 - iconRoom : getWidth() - (textEdge + textW + gap) - 8 - iconRoom;
      int slots = need, step = need == 0 ? step0 : Math.min(step0, avail / Math.max(1, need));
      if (step < iw / 2 + 2) { slots = have; step = have == 0 ? step0 : Math.min(step0, avail / Math.max(1, have)); }
      if (!g.bannerWin(s)) slots = 0;   // JD42/JD43: no banner slots for a side that wins only by its objective
      int bx = mirror ? 8 + iconRoom : textEdge + textW + gap;
      if (mirror) bx = Math.max(8 + iconRoom, textEdge - textW - gap - Math.max(slots * step - (step - iw), 0));
      int by = compact ? 21 : 19;
      Font lab = new Font("SansSerif", Font.BOLD, compact ? 9 : 10);
      gr.setFont(lab); gr.setColor(Color.WHITE);
      // the count waits for the banner itself: a film's banner still flying to the bar is not counted until it lands (Mark,
      // 27 Nov 2026: "Don't update the summary until the event that changes it has been fully displayed"), then the number
      // grows to three times its size and flashes twice ("briefly enlarge (3x size) and flash the number twice")
      int vbShown = Math.max(0, have - pending);
      if (shownHave >= 0 && vbShown > shownHave && vbShown - shownHave <= 3 && g == lastGame) { flashFrom = Clock.now(); if (!Clock.filming()) flashTimer.restart(); }
      shownHave = vbShown; lastGame = g;
      String bl = !g.bannerWin(s) ? I18n.t("ui.panel.objectiveOnly") : compact ? vbShown + " / " + need : I18n.t("ui.panel.victoryBanners", vbShown, need);   // JD42/JD43: this side wins only by its objective
      if (gr.getFontMetrics().stringWidth(bl) > Math.max(40, avail)) bl = vbShown + " / " + need;   // never cut off: the short form
      long ft = Clock.now() - flashFrom; int ty = compact ? 15 : 13; Object[] bigNum = null;
      int at = !g.bannerWin(s) ? -1 : bl.lastIndexOf(String.valueOf(vbShown), Math.max(0, bl.indexOf('/')));
      if (ft >= 0 && ft < FLASH_MS && at >= 0) {
        FontMetrics lf = gr.getFontMetrics(); String num = String.valueOf(vbShown);
        gr.drawString(bl.substring(0, at), bx, ty); gr.drawString(bl.substring(at + num.length()), bx + lf.stringWidth(bl.substring(0, at + num.length())), ty);
        bigNum = new Object[] { num, bx + lf.stringWidth(bl.substring(0, at)) + lf.stringWidth(num) / 2.0, (double) ty, (double) lf.getAscent(), ft };
      } else gr.drawString(bl, bx, ty);
      vbArea = new Rectangle(bx - 4, 0, Math.max(gr.getFontMetrics().stringWidth(bl), slots * step) + 8, H);
      slotRects.clear(); slotEmblem = emb;
      for (int i = 0; i < slots; i++) {
        int px = bx + i * step;
        slotRects.add(new Rectangle(px, by, iw, ih));
        if (i < vbShown && emb != null) gr.drawImage(emb, px, by, iw, ih, null);
        else { gr.setColor(new Color(255, 255, 255, 80)); gr.setStroke(new BasicStroke(1.2f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 1, new float[] { 3, 3 }, 0)); gr.drawRect(px, by, Math.min(iw - 1, step - 3), ih - 1); }
      }
      // the side's objectives beside its banners (core ObjectiveIcons, v0.139.0, standard "Objective icons on the side bars",
      // from CCN): a hex in the army's tint with the objective's terrain, the hourglass for a banner held only while the
      // hexes are, the count of hexes on its tag; grey while it scores nothing now; a hover for each
      objRects.clear(); objTips.clear();
      {
        List<Object[]> objs = objectives(g, s);   // {tile, temporary, tag, now, tip}
        int os = ih, oStep = os + 5, used = Math.max(gr.getFontMetrics().stringWidth(bl), slots * step), room = avail - used - 8;
        List<Object[]> fitted = ccue.ui.ObjectiveIcons.fit(objs, o -> oStep, o -> (Integer) o[3] > 0, Math.max(0, room));
        int ox0 = mirror ? bx - 8 - fitted.size() * oStep : bx + used + 8;
        for (int i = 0; i < fitted.size(); i++) {
          Object[] o = fitted.get(i); int ox = ox0 + i * oStep;
          Color oBack = (Integer) o[3] > 0 || !(Boolean) o[1] ? ccue.ui.ObjectiveIcons.tint(board.sideColor(s)) : new Color(150, 150, 150);
          ccue.ui.ObjectiveIcons.paint(gr, ox, by, os, (BufferedImage) o[0], oBack, (Boolean) o[1], (String) o[2], 1f);
          objRects.add(new Rectangle(ox, by, os, os)); objTips.add((String) o[4]);
        }
      }
      if (bigNum != null) {   // the new count over everything else in the bar, the banners included (Mark, 27 Nov 2026)
        String num = (String) bigNum[0];
        double t = (Long) bigNum[4] / (double) FLASH_MS, vbGrow = t < 0.15 ? t / 0.15 : t > 0.8 ? (1 - t) / 0.2 : 1; vbGrow = vbGrow * vbGrow * (3 - 2 * vbGrow);
        double flash = 0.5 - 0.5 * Math.cos(4 * Math.PI * t);   // two flashes
        Font bf = lab.deriveFont((float) (lab.getSize2D() * (1 + 1.5 * vbGrow))); FontMetrics bm = gr.getFontMetrics(bf);
        double cxn = (Double) bigNum[1], cyn = Math.max((Double) bigNum[2] - (Double) bigNum[3] / 2.0, bm.getAscent() / 2.0 + 1);
        Color goldC = new Color(255, 214, 90), c0 = Color.WHITE;
        Color col = new Color((int) (c0.getRed() + (goldC.getRed() - c0.getRed()) * flash), (int) (c0.getGreen() + (goldC.getGreen() - c0.getGreen()) * flash), (int) (c0.getBlue() + (goldC.getBlue() - c0.getBlue()) * flash));
        gr.setFont(bf);
        int nx = (int) Math.round(cxn - bm.stringWidth(num) / 2.0), ny = (int) Math.round(cyn + bm.getAscent() / 2.0 - 1);
        gr.setColor(new Color(0, 0, 0, 170)); gr.drawString(num, nx + 1, ny + 1);
        if (flash > 0.05) { gr.setColor(new Color(255, 236, 170, (int) (110 * flash))); for (int[] o : new int[][] { { -1, 0 }, { 1, 0 }, { 0, -1 }, { 0, 1 } }) gr.drawString(num, nx + o[0], ny + o[1]); }
        gr.setColor(col); gr.drawString(num, nx, ny);
        gr.setFont(lab); gr.setColor(Color.WHITE);
        bigNum = null;
      }
      StringBuilder tip = new StringBuilder("<html><b>").append(BattleNotes.esc(full)).append("</b><br>").append(BattleNotes.esc(subFull)).append("<br>").append(I18n.t("ui.panel.victoryBanners", have, need))
          .append("<br>").append(g.board.isEpic() ? I18n.t("ui.panel.commandIcon", command, maxCmd) : grow != null ? I18n.t("ui.panel.commandIconGrow", command, maxCmd) : I18n.t("ui.panel.commandIconStd", command));
      for (Msg m : g.bannerLog(s)) tip.append("<br>• ").append(BattleNotes.esc(I18n.r(g, m)));
      if (clock != null) tip.append("<br>").append(c.clocksPaused() ? I18n.t("ui.clock.tipPaused", clock, c.clocksPausedBy() == null ? "" : c.clocksPausedBy()) : I18n.t("ui.clock.tip", clock));
      setToolTipText(tip.append("<br><i>").append(I18n.t("ui.panel.clickArmy")).append(" ").append(I18n.t("ui.track.click")).append("</i></html>").toString());
      gr.dispose();
    }
    /** The objectives' icons as painted, and their hovers. */
    final List<Rectangle> objRects = new ArrayList<>(); final List<String> objTips = new ArrayList<>();
    @Override public String getToolTipText(MouseEvent e) {
      for (int i = 0; i < objRects.size() && i < objTips.size(); i++) if (objRects.get(i).contains(e.getPoint())) return "<html>" + objTips.get(i) + "</html>";
      return super.getToolTipText(e);
    }
    Font fit(Graphics2D gr, Font f, String t, int w, float min) {
      while (gr.getFontMetrics(f).stringWidth(t) > w && f.getSize2D() > min) f = f.deriveFont(f.getSize2D() - 0.5f);
      return f;
    }
  }
  /** A side's objectives for the bar: {tile, temporary, tag, now, hover} each, in the scenario's order. Held hexes
   *  (hold:) give a banner only while held (temporary), camp raids and exits for good. */
  static List<Object[]> objectives(Game g, Side s) {
    List<Object[]> out = new ArrayList<>(); Scenario sc = g.scenario;
    java.util.function.Function<String, String> t = I18n::t;
    for (Scenario.Hold h : sc.holds) {
      Set<Board.Hex> hx = holdHexes(g, h);
      if (h.side != s || hx.isEmpty()) continue;
      int now = 0; for (Board.Hex x : hx) { Piece u = g.unitAt(x); if (u != null && (h.any || (h.foe ? u.side != s : u.side == s))) now++; }
      Board.Hex first = hx.iterator().next();
      String tag = ccue.ui.ObjectiveIcons.tag(false, hx.size() > 1 && h.min <= 1, h.min > 1 && h.min >= hx.size(), hx.size());
      String place = BattleNotes.esc(I18n.cap(I18n.describe(g, first)));
      out.add(new Object[] { objTile(g, first), true, tag, now, ccue.ui.ObjectiveIcons.tip(place, false, true, now, t, n -> I18n.t("ui.panel.objNow", n)) });
    }
    for (Scenario.CampRaid c : sc.campRaids) {
      if (c.side != s || c.hexes.isEmpty()) continue;
      int now = 0; for (Board.Hex x : c.hexes) { Piece u = g.unitAt(x); if (u != null && u.side == s) now++; }
      Board.Hex first = c.hexes.iterator().next();
      String place = BattleNotes.esc(I18n.cap(I18n.describe(g, first)));
      out.add(new Object[] { objTile(g, first), false, ccue.ui.ObjectiveIcons.tag(false, c.hexes.size() > 1 && c.min <= 1, c.min > 1, c.hexes.size()), now, "<b>" + place + "</b>: " + I18n.t("ui.panel.objTipPerm") });
    }
    for (Scenario.Exit e : sc.exits) {
      if (e.side != s || e.hexes.isEmpty()) continue;
      Board.Hex first = e.hexes.iterator().next();
      String place = BattleNotes.esc(I18n.cap(I18n.describe(g, first)));
      out.add(new Object[] { objTile(g, first), false, null, 1, "<b>" + place + "</b>: " + I18n.t("ui.panel.objTipPerm") });
    }
    return out;
  }
  /** A hold's hexes: its own, or every hex of its terrain (hold: SIDE CAMP). */
  static Set<Board.Hex> holdHexes(Game g, Scenario.Hold h) {
    if (!h.hexes.isEmpty() || h.terrain == null) return h.hexes;
    Set<Board.Hex> out = new LinkedHashSet<>(); for (Board.Hex x : g.board.allHexes()) if (g.board.terrain(x) == h.terrain) out.add(x); return out;
  }
  static BufferedImage objTile(Game g, Board.Hex h) { String f = BoardCanvas.tileFor(g.board.terrain(h)); return f == null ? null : Art.get(f); }
  static String phaseText(Game g) {
    switch (g.phase()) { case CARD: case ORDER: case MOVE: case COMBAT: case MOVE2: case END: return I18n.t("ui.panel.phase." + g.phase().name()); default: return ""; }
  }

  // ------------------------------------------------------------------ hand

  public final class HandBar extends JComponent {
    final List<Rectangle> rects = new ArrayList<>(); final List<Card> cards = new ArrayList<>();
    /** Each drawn card's place in the hand (the column draws from the bottom up). */
    final List<Integer> handIdx = new ArrayList<>();
    /** CDG display: the slot (0-4) and face of each drawn card; Power of Three: face only. */
    final List<Integer> slotOf = new ArrayList<>(); final List<Boolean> upOf = new ArrayList<>();
    static final int CW = 62, CH = 91, W = 84, ZOOM_W = 280, GAP = 4;
    /** Card size (as CCN UE and CCSB UE, Mark 4 Nov 2026): the cards grow as the column is widened by its divider, up to
     *  the zoomed size (then hovering no longer zooms them), or until the whole hand would no longer fit with a small gap
     *  between cards; never smaller than the standard size (a long hand then overlaps as before). Set at each paint. */
    int cw = CW, ch = CH;
    /** Lying across (the band at the top, or a wide hand window) instead of down a column. */
    boolean horizontal;
    int w() { return Math.max(W, getWidth()); }
    void size(int H, int n) {
      int byWidth = Math.min(ZOOM_W, w() - 22);
      int avail = H - 6 - 42 - 6 - Math.max(0, n - 1) * GAP;
      int byHeight = (int) (avail / (double) Math.max(1, n) * CW / CH);
      cw = Math.max(CW, Math.min(byWidth, byHeight)); ch = cw * CH / CW;
    }
    boolean zoomed() { return cw >= ZOOM_W; }
    HandBar() {
      setPreferredSize(new Dimension(W, 600));
      putClientProperty(Pointer.OFF, Boolean.TRUE);   // core v0.35.0: the pointer never shows over a hand
      MouseAdapter zoom = new MouseAdapter() {
        @Override public void mouseMoved(MouseEvent e) {
          if (!ccue.ui.CardZoom.enlarge(cw)) { Magnifier.hide(); return; }   // Enlarge cards on hover (core CardZoom): Automatic only when too small to read; never once as large as the zoom
          int i = hit(e.getPoint());
          if (i < 0) { Magnifier.hide(); return; }
          Card cd = cards.get(i);
          if (i < upOf.size() ? !upOf.get(i) : !faceUp(handSide(), cd)) { Magnifier.hide(); return; }
          BufferedImage im = cd == Card.COUNTER_ATTACK ? CardFaces.counterHover(c.game(), handSide()) : CardFaces.image(cd); if (im == null) return;   // the card it would copy now, laid over it
          Rectangle r = rects.get(i); Point p = new Point(r.x, r.y); SwingUtilities.convertPointToScreen(p, HandBar.this);
          Magnifier.show(HandBar.this, "hand" + i + cd, Magnifier.card(im, ZOOM_W), horizontal ? new Point(p.x, p.y + r.height + 8) : new Point(p.x + w(), Math.max(0, p.y - 120)));
        }
        @Override public void mouseExited(MouseEvent e) { if (Magnifier.dodge()) return; Magnifier.hide(); }
      };
      addMouseMotionListener(zoom); addMouseListener(zoom);
      addMouseListener(new MouseAdapter() {
        @Override public void mousePressed(MouseEvent e) {
          if (e.isConsumed()) return;   // a Shift-drag of the hand's window (core HandDock)
          if (SwingUtilities.isRightMouseButton(e) || e.isPopupTrigger()) { cardMenu(e); return; }
          press(e.getPoint(), e.getClickCount());
        }
      });
      setToolTipText("");   // the play buttons' hover text
    }
    /**
     * A click in the hand (core standard "Playing a card from the hand", Mark, 12 Nov 2026): a card that can be played only
     * one way is played at once; one with a choice shows small buttons along its bottom edge, one for each way (the
     * section or sections, Army, Inspired, Counter-Attack's copy), clear of the card's text. A button plays the card
     * that way; a click anywhere else, on the card or off it, puts the card back.
     */
    /** #32: in Manual, a card in the hand: Play it (when the rules let it be played now) or Discard it by name. */
    void cardMenu(MouseEvent e) {
      Game g = c.game(); if (g == null) return; int i = hit(e.getPoint()); Side s = handSide();
      if (i < 0 || s == null || !g.manual(s) || !c.canAct(s) || !c.canSeeHand(s)) return;
      Card cd = cards.get(i); Decision d = g.decision();
      JPopupMenu m = new JPopupMenu();
      JMenuItem play = item(I18n.t("ui.manual.playCard", I18n.card(cd)), () -> act(new Action(Action.Type.PLAY_CARD, cd.name())));
      play.setEnabled(d != null && d.kind == Kind.PLAY_CARD && d.side == s); m.add(play);
      m.add(item(I18n.t("ui.manual.discardCard", I18n.card(cd)), () -> act(manualAction("DISCARDC", s.name(), cd.name()))));
      m.show(this, e.getX(), e.getY());
    }
    long reactionAt;   // when one click last played a reaction card
    void press(Point pt, int clickCount) {
      Magnifier.hide();
      Game g = c.game(); if (g == null) return; Decision d = g.decision();
      if (winR != null && winR.contains(pt) && handWin == null) { detachHand(); return; }
      for (Object[] b : playButtons) if (((Rectangle) b[0]).contains(pt) && selectedCard != null) {
        Card cd = selectedCard; selectedCard = null;
        if (staging(g)) { stage(cd, selectedAt, (String) b[1]); return; }
        act(new Action(Action.Type.PLAY_CARD, cd.name(), (String) b[1])); return;
      }
      int i = hit(pt);
      if (i < 0) { if (selectedCard != null) { selectedCard = null; refresh(); } return; }
      if (d == null || !c.canActOn(d)) return;
      if (clickCount >= 2 && System.currentTimeMillis() - reactionAt < 800) return;   // a double click on the reaction card plays it once
      Card cd = cards.get(i);
      int at = i < handIdx.size() ? handIdx.get(i) : i;
      if (cd == selectedCard && at == selectedAt) { selectedCard = null; refresh(); return; }   // the card again (not a button): back in the hand
      if (d.kind == Kind.EPIC_PLAY && staging(g) && stagedAt(at) != null) { staged.removeIf(s -> (Integer) s[0] == at); refresh(); return; }   // a chosen card again: unchosen
      if (d.kind == Kind.SOLO_FLIP && d.side == handSide() && i < slotOf.size() && slotOf.get(i) >= 0) {
        String sl = String.valueOf(Solo.SLOTS.charAt(slotOf.get(i)));
        if (d.options.contains(sl) && !upOf.get(i)) act(new Action(Action.Type.CHOOSE_CARD, sl));
        return;
      }
      if (d.kind == Kind.SOLO_KEEP && d.side == handSide()) { if (d.cards.contains(cd)) act(new Action(Action.Type.CHOOSE_CARD, cd.name())); return; }
      if (g.solo != null && g.solo.mode == Solo.Mode.CDG && i < upOf.size() && !upOf.get(i)) return;   // a face-down card
      if (d.kind == Kind.EPIC_PLAY && d.side == handSide()) {
        if (!d.cards.contains(cd)) { flash(I18n.t("ui.panel.cannotPlay", I18n.card(cd))); return; }
        counterPick = null; counterChoosing = false;
        if (cd == Card.COUNTER_ATTACK) {
          List<Integer> ch = counterOpen(g, handSide());
          if (ch.isEmpty() && staging(g)) { flash(I18n.t("ui.panel.cannotPlay", I18n.card(cd))); return; }
          if (ch.size() > 1) { selectedCard = null; counterChoosing = true; refresh(); return; }   // first the card it copies
          if (ch.size() == 1) counterPick = ch.get(0);
        }
        playOrLift(g, cd, at);
        return;
      }
      if (d.kind == Kind.EPIC_KEEP && d.side == handSide()) return;
      if (d.kind == Kind.ORDER && g.epic != null && !g.option(Epic.SEQ) && d.side == handSide() && c.canFinish(d) && !d.options.contains("MUST_ORDER")) {
        // Epic (Mark, 16 Nov 2026): another card from the hand while a Field General orders: his ordering is finished and the
        // card is played, so a card goes to a second section without hunting for Done first
        if (d.max > 0) {
          int ok = JOptionPane.showConfirmDialog(this, I18n.t("ui.panel.epicNextCard", I18n.card(g.effectiveCard()), d.max, I18n.card(cd)), I18n.t("ui.panel.epicNextCardTitle"), JOptionPane.OK_CANCEL_OPTION, JOptionPane.QUESTION_MESSAGE);
          if (ok != JOptionPane.OK_OPTION) return;
        }
        act(new Action(Action.Type.ORDERS_DONE));
        Decision nd = c.game().decision();
        if (nd != null && nd.kind == Kind.EPIC_PLAY && nd.side == handSide()) press(pt, clickCount);
        else flash(I18n.t("ui.panel.cannotPlay", I18n.card(cd)));
        return;
      }
      if (d.kind == Kind.PLAY_CARD && d.side == handSide()) {
        if (!d.cards.contains(cd)) { flash(I18n.t("ui.panel.cannotPlay", I18n.card(cd))); return; }
        selectedCard = null; act(new Action(Action.Type.PLAY_CARD, cd.name()));
      } else if (d.kind == Kind.RESPOND && cd == Card.FIRST_STRIKE && d.options.contains("FIRST_STRIKE") && d.side == handSide()) { reactionAt = System.currentTimeMillis(); act(new Action(Action.Type.RESPOND, "FIRST_STRIKE")); }   // one click plays it (core v0.206.0 reactions.oneClick)
    }
    /** The card played at once when it has one way, else lifted with its play buttons (Counter Attack: those of its copy). */
    void playOrLift(Game g, Card cd, int at) {
      List<String> ps = playsShown(g, cd);
      if (staging(g)) {
        ps = openPlays(g, cd, ps);
        if (ps.isEmpty()) { flash(I18n.t("ui.panel.cannotPlay", I18n.card(cd))); return; }
        if (ps.size() == 1) { stage(cd, at, ps.get(0)); return; }
      }
      if (ps.size() == 1) { selectedCard = null; counterPick = null; act(new Action(Action.Type.PLAY_CARD, cd.name(), ps.get(0))); }
      else { selectedCard = cd; selectedAt = at; refresh(); }
    }
    /** The lifted card: the copy clicked (by its place in the hand), or the first copy when the place is not known. */
    /** Lifted (sections being chosen) or chosen to play: drawn raised. */
    boolean raised(Card cd, int k) { return lifted(cd, k) || stagedAt(k) != null; }
    /** A chosen card: its order of play and where it goes, on a tab across its foot. */
    void paintStaged(Graphics2D gr, Rectangle r, int k) {
      String p = stagedAt(k); Game g = c.game(); if (p == null || g == null || g.epic == null) return;
      int n = 0; for (Object[] s : staged) { n++; if ((Integer) s[0] == k) break; }
      String t = n + ". " + epicPlayLabel(g, (Card) staged.get(n - 1)[1], p);
      Font f0 = gr.getFont(); gr.setFont(f0.deriveFont(Font.BOLD, 10f));
      gr.setFont(TextFit.shrink(gr, gr.getFont(), t, r.width - 6, 8));
      FontMetrics fm = gr.getFontMetrics();   // too long: the tab grows up the card, never cut (core "Wrap, never truncate")
      int h = fm.getHeight() * TextFit.count(fm, t, r.width - 6) + 2, y = r.y + r.height - h - 2;
      gr.setColor(new Color(20, 20, 20, 210)); gr.fillRoundRect(r.x + 2, y, r.width - 4, h, 6, 6);
      gr.setColor(GOLD); TextFit.draw(gr, t, r.x + 3, y + fm.getAscent() + 1, r.width - 6, 0);
      gr.setFont(f0);
    }
    boolean lifted(Card cd, int k) {
      if (cd != selectedCard || selectedCard == null) return false;
      List<Card> h = shown(c.game(), handSide());
      if (selectedAt >= 0 && selectedAt < h.size() && h.get(selectedAt) == selectedCard) return k == selectedAt;
      return k == h.indexOf(selectedCard);
    }
    /** The play buttons on the selected card: {Rectangle, play}. */
    final List<Object[]> playButtons = new ArrayList<>();
    /** The play buttons for the selected card (Mark, 12-13 Nov 2026), placed so they cover no readable part of any card
     *  and line up with each other: the section buttons in a row just below the card (its foot carries the card's own
     *  section icons), and an Army play directly under that row, as wide as the row so their edges line up; an Army play
     *  on its own takes the row alone. A card that may span sections is played to one and widens as it is used
     *  (Epic.buttonPlays). In the column the block stands beside the card, on the battlefield side, its foot level with
     *  the card's. Below the hand the buttons are drawn on a layer above the window (ButtonLayer), so they may hang over
     *  the battlefield's edge. Rectangles are in the hand's own coordinates. */
    void paintPlayButtons(Graphics2D gr, Game g, Rectangle r) {
      playButtons.clear();
      Decision d = g.decision();
      if (selectedCard == null || d == null || d.kind != Kind.EPIC_PLAY || g.epic == null) return;
      List<String> ps = playsShown(g, selectedCard); if (staging(g)) ps = openPlays(g, selectedCard, ps); if (ps.size() < 2) return;
      List<String> field = new ArrayList<>(), army = new ArrayList<>();
      for (String p : ps) (p.startsWith("A") ? army : field).add(p);
      int bh = BTN_H, gap = 3, bw = 40;
      List<String> top = field.isEmpty() ? army : field, under = field.isEmpty() ? Collections.<String>emptyList() : army;
      int rowW = top.size() * bw + gap * (top.size() - 1);
      int blockH = bh + (under.isEmpty() ? 0 : gap + bh);
      int x, y;
      if (horizontal) { x = r.x + (r.width - rowW) / 2; x = Math.max(80, Math.min(x, getWidth() - rowW - 2)); y = r.y + r.height + 3; }
      else { x = r.x + r.width + 6; y = r.y + r.height - blockH; }
      if (top == army) { bw = ARMY_W; rowW = top.size() * bw + gap * (top.size() - 1); if (horizontal) { x = r.x + (r.width - rowW) / 2; x = Math.max(80, Math.min(x, getWidth() - rowW - 2)); } }
      for (int k = 0; k < top.size(); k++) addButton(g, new Rectangle(x + k * (bw + gap), y, bw, bh), top.get(k));
      int uw = under.isEmpty() ? 0 : Math.max(ARMY_W, (rowW - gap * (under.size() - 1)) / under.size());   // the Army play, wide enough to read (Issus game 9)
      for (int k = 0; k < under.size(); k++) addButton(g, new Rectangle(x + k * (uw + gap), y + bh + gap, uw, bh), under.get(k));
      if (!layer.install(this)) for (Object[] b : playButtons) paintButton(gr, g, b);   // no window to float over (a picture): drawn here
    }
    private void addButton(Game g, Rectangle b, String play) {
      String idle = idleSections(g, selectedCard, play);
      String tip = epicPlayLabel(g, selectedCard, play) + (g.epic.widensFrom(g, selectedCard, play) ? " \u2014 " + I18n.t("ui.hand.widens") : "") + (idle == null ? "" : " \u2014 " + I18n.t("ui.hand.idle", idle));
      playButtons.add(new Object[] { b, play, tip, idle != null });
    }
    void paintButton(Graphics2D gr, Game g, Object[] o) {
      paintPlay(gr, (Rectangle) o[0], (String) o[1], g.hand(g.active()).size(), (Boolean) o[3]);
    }
    /** The play buttons drawn above the window (its layered pane), so they can sit below the hand without covering a card. */
    final ButtonLayer layer = new ButtonLayer();
    final class ButtonLayer extends JComponent {
      ButtonLayer() { setOpaque(false); setToolTipText("");
        addMouseListener(new MouseAdapter() { @Override public void mousePressed(MouseEvent e) { if (e.isConsumed()) return; Point p = SwingUtilities.convertPoint(ButtonLayer.this, e.getPoint(), HandBar.this); press(p, e.getClickCount()); } }); }
      /** Places the layer over the buttons; false when the hand is in no window (then the hand draws them). */
      boolean install(HandBar h) {
        JRootPane rp = SwingUtilities.getRootPane(h);
        if (rp == null || !h.isShowing()) { remove(); return false; }
        JLayeredPane lp = rp.getLayeredPane();
        if (getParent() != lp) { remove(); lp.add(this, JLayeredPane.POPUP_LAYER); }
        Rectangle u = null; for (Object[] b : playButtons) { Rectangle r = (Rectangle) b[0]; u = u == null ? new Rectangle(r) : u.union(r); }
        if (u == null) { setVisible(false); return true; }
        u.grow(3, 3);
        Rectangle at = SwingUtilities.convertRectangle(h, u, lp);
        if (!at.equals(getBounds())) setBounds(at);
        if (!isVisible()) setVisible(true);
        repaint();
        return true;
      }
      void remove() { if (getParent() != null) { Container pa = getParent(); pa.remove(this); pa.repaint(); } }
      void clear() { if (isVisible()) { setVisible(false); if (getParent() != null) getParent().repaint(getBounds().x, getBounds().y, getWidth(), getHeight()); } }
      @Override protected void paintComponent(Graphics g0) {
        Game g = c.game(); if (g == null) return;
        Graphics2D gr = (Graphics2D) g0.create();
        gr.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        Point o = SwingUtilities.convertPoint(HandBar.this, 0, 0, this); gr.translate(o.x, o.y);
        for (Object[] b : playButtons) paintButton(gr, g, b);
        gr.dispose();
      }
      @Override public String getToolTipText(MouseEvent e) {
        Point p = SwingUtilities.convertPoint(this, e.getPoint(), HandBar.this);
        for (Object[] b : playButtons) if (((Rectangle) b[0]).contains(p)) return (String) b[2];
        return null;
      }
    }
    /**
     * A way to play shown as a picture, no words to translate (Mark, 12 Nov 2026): the Epic cards' own section icon, three
     * arrows standing on blocks for Left, Center and Right as the player sees them, the sections ordered dark and the
     * others pale. Army: all three under a bar; Inspired: a small 2; Counter-Attack's copy: a small turning arrow.
     */
    /**
     * Greyed play buttons (Mark, 12 Nov 2026: "grey out for now"): a way to play that would order nothing in one of its
     * sections, judged from the board as it stands: no unit of the side there of the kind the card orders (Line Command
     * foot, Mounted Charge mounted, troop cards their weight), and for Leadership no leader in the sections. Still
     * playable (a card may be played to order nothing); the hover says which sections are idle. Null: all useful.
     */
    String idleSections(Game g, Card c, String play) {
      String[] f = play.split(":");
      if (f[0].equals("A")) return null;
      Side side = g.active();
      Card eff = c;
      if (f.length > 2 && f[2].startsWith("C")) { try { eff = g.epic.lastIssues.get(side.other()).get(Integer.parseInt(f[2].substring(1))).eff.mirrored(); } catch (RuntimeException e) { return null; } }
      final Card ec = eff;
      java.util.function.Predicate<Piece> kind = u -> {
        if (ec == Card.LINE_COMMAND || ec == Card.CLASH_OF_SHIELDS) return u.kind != null && u.kind.foot;
        if (ec == Card.MOUNTED_CHARGE) return u.kind != null && !u.kind.foot;
        if (ec == Card.ORDER_LIGHT) return u.kind != null && u.kind.weight == Weight.LIGHT;
        if (ec == Card.ORDER_MEDIUM) return u.kind != null && u.kind.weight == Weight.MEDIUM;
        if (ec == Card.ORDER_HEAVY) return u.kind != null && u.kind.weight == Weight.HEAVY;
        if (ec == Card.ORDER_MOUNTED) return u.kind != null && !u.kind.foot;
        return true;
      };
      boolean leadership = ec.group == Card.Group.LEADERSHIP;
      StringBuilder idle = new StringBuilder(); boolean anyLeader = false;
      for (char sc : f[1].toCharArray()) {
        ccaue.engine.Board.Flank fl = sc == 'L' ? ccaue.engine.Board.Flank.LEFT : sc == 'C' ? ccaue.engine.Board.Flank.CENTER : ccaue.engine.Board.Flank.RIGHT;
        boolean unit = false;
        for (Piece p : g.pieces()) {
          if (p.gone || p.hex == null || p.side != side || !g.board.flanks(p.hex, side).contains(fl)) continue;
          if (p.isLeader()) anyLeader = true; else if (kind.test(p)) unit = true;
        }
        if (!unit) idle.append(idle.length() > 0 ? ", " : "").append(I18n.t("epic.short." + sc));
      }
      if (leadership && !anyLeader) return I18n.t("ui.hand.noLeader");
      return idle.length() == 0 ? null : idle.toString();
    }
    /** The play buttons' height; the hand keeps half of it free under the cards so they show in full. */
    static final int BTN_H = 20, ARMY_W = 76;
    @Override public String getToolTipText(MouseEvent e) {
      for (Object[] b : playButtons) if (((Rectangle) b[0]).contains(e.getPoint())) return (String) b[2];
      if (winR != null && winR.contains(e.getPoint())) return ccue.ui.HandDock.tip(WORDS);   // the detach button
      if (handWin != null && SwingUtilities.getWindowAncestor(this) == handWin && hit(e.getPoint()) < 0) return ccue.ui.HandDock.windowTip(WORDS);
      return null;
    }
    int hit(Point pt) { return ccue.ui.HandStrip.Layout.cardAt(pt, rects); }   // the card drawn last wins (core HandStrip)
    /** The hand shown: an army clicked this turn, else the side deciding now (if it plays here), else the player's own side, else the side to play. */
    /** The hand as shown (core HandOrder, Mark 22 Nov 2026): section cards left, centre, right, each by orders then name;
     *  then cards for more than one section by name; then tactic cards by name. Places in the hand (selectedAt, staged)
     *  count in this order. The solo modes whose cards lie in dealt places keep the hand's own order. */
    List<Card> shown(Game g, Side s) {
      List<Card> h = handOf(g, s);   // four players: this player's own army's hand
      if (g.solo != null && (g.solo.mode == Solo.Mode.PO3 || g.solo.mode == Solo.Mode.CDG)) return h;
      List<Card> l = new ArrayList<>(ccue.engine.HandOrder.sort(h, GamePanel::handCard));
      int fs = 0; while (l.remove(Card.FIRST_STRIKE)) fs++;   // First Strike, played in the other player's turn, last (Mark, 22 Nov 2026)
      for (int i = 0; i < fs; i++) l.add(Card.FIRST_STRIKE);
      // the column at the bottom edge is laid out from the bottom up: reversed there, so it reads in order from the top
      boolean window = handWin != null && SwingUtilities.getWindowAncestor(this) == handWin;
      if (!horizontal && !window && s == (board.flipped ? Side.TOP : Side.BOTTOM)) Collections.reverse(l);
      return l;
    }
    /** Another player's hand is never drawn, not even face down (core standard, Mark 22 Nov 2026), until the game is over.
     *  The solo modes whose own cards lie face down by their rules are drawn as they are. */
    boolean hidden(Game g, Side s) {
      if (g.phase() == Game.Phase.OVER) return false;
      if (g.solo != null && (g.solo.mode == Solo.Mode.PO3 || g.solo.mode == Solo.Mode.CDG)) return false;
      for (Card cd : handOf(g, s)) if (faceUp(s, cd)) return false;
      return !handOf(g, s).isEmpty();
    }
    Side handSide() {
      Game g = c.game(); if (g == null) return Side.BOTTOM;
      if (pinnedHand != null && pinnedTurn == g.turn()) return pinnedHand;
      pinnedHand = null;
      Decision d = g.decision();
      if (d != null && d.side != null && c.canActOn(d) && c.canSeeHand(d.side)) return d.side;
      if (c.canAct(Side.TOP) != c.canAct(Side.BOTTOM)) return c.canAct(Side.TOP) ? Side.TOP : Side.BOTTOM;
      return g.active();
    }
    @Override protected void paintComponent(Graphics g0) {
      Graphics2D gr = (Graphics2D) g0.create();
      gr.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
      gr.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      gr.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
      gr.setColor(new Color(0x23222a)); gr.fillRect(0, 0, getWidth(), getHeight());
      rects.clear(); cards.clear(); slotOf.clear(); upOf.clear(); handIdx.clear();
      strip = null; winR = null;   // set again by the layout drawn (the CDG display has no detach button)
      Game g = c.game(); if (g == null) { gr.dispose(); return; }
      Side s = handSide();
      if (g.solo != null && g.solo.mode == Solo.Mode.CDG && g.solo.display.get(s) != null) { paintDisplay(gr, g, s); gr.dispose(); return; }
      List<Card> h = hidden(g, s) ? Collections.<Card>emptyList() : shown(g, s);
      Decision d = g.decision();
      boolean playable = d != null && (d.kind == Kind.PLAY_CARD || d.kind == Kind.EPIC_PLAY) && d.side == s && c.canActOn(d);
      if (handWin != null && SwingUtilities.getWindowAncestor(this) == handWin) { paintWindow(gr, g, s, h, d, playable); gr.dispose(); return; }
      if (horizontal) { paintRow(gr, g, s, h, d, playable); gr.dispose(); return; }
      // the hand sits at that side's edge of the battlefield: the side at the top from the top down, the side at the
      // bottom from the bottom up, nearest card first
      boolean fromBottom = s == (board.flipped ? Side.TOP : Side.BOTTOM);
      int H = getHeight(), W = w();
      size(H, h.size());
      int n = h.size();
      boolean anyUp = false; for (Card cd : h) if (faceUp(s, cd)) anyUp = true;
      // the places from core HandStrip (v0.221.0): heading at the army's end with the detach button in its corner, the cards
      // stacked from there, overlapping when short of room, all on the strip
      ccue.ui.HandStrip.Spec sp = new ccue.ui.HandStrip.Spec(ccue.ui.HandStrip.Kind.COLUMN, W, H).groups(n);
      sp.cw0 = CW; sp.ch0 = CH; sp.colCW = cw; sp.fromBottom = fromBottom; sp.faceUp = anyUp; sp.reserved = 42; sp.button = handWin == null;
      strip = ccue.ui.HandStrip.layout(sp);
      Rectangle hd = strip.heading; int headY = hd.y;
      gr.setColor(board.sideColor(s)); gr.fillRoundRect(hd.x, hd.y, hd.width, hd.height, 8, 8);
      gr.setColor(Color.WHITE); gr.setFont(new Font("SansSerif", Font.BOLD, 11));
      winR = strip.button;
      int tw = winR == null ? W - 8 : W - 8 - 20;
      drawShrunk(gr, I18n.side(g, s), 4, tw, headY + 15, true);
      gr.setFont(new Font("SansSerif", Font.PLAIN, 10));
      drawShrunk(gr, I18n.t("ui.panel.handCount", g.handShown(s)), 4, tw, headY + 29, false);
      List<Rectangle> pos = new ArrayList<>();   // by place in the hand (the strip's list is in drawing order)
      for (int k = 0; k < n; k++) {
        Rectangle r = new Rectangle(strip.cards.get(fromBottom ? n - 1 - k : k));
        if (raised(h.get(k), k)) r.x += 6;
        pos.add(r);
      }
      for (int j = 0; j < n; j++) {
        int k = fromBottom ? n - 1 - j : j;
        Card cd = h.get(k); Rectangle r = pos.get(k);
        boolean hot = playable && d.cards.contains(cd);
        boolean up = faceUp(s, cd);
        if (g.solo != null && g.solo.mode == Solo.Mode.PO3 && c.canAct(Side.TOP) && c.canAct(Side.BOTTOM))   // Power of Three: unseen cards stay down
          up = Boolean.TRUE.equals(g.solo.seen.get(s)) || (k == 0 && g.solo.kept.get(s) == cd) || ViewOptions.on(ViewOptions.Opt.SOLO_SHOW_HANDS);
        drawCard(gr, r, up ? CardFaces.image(cd) : CardFaces.back(), hot || stagedAt(k) != null, raised(cd, k)); paintStaged(gr, r, k);
        slotOf.add(-1); upOf.add(up);
        if (playable && !d.cards.contains(cd)) { gr.setColor(new Color(0, 0, 0, 110)); gr.fillRoundRect(r.x, r.y, r.width, r.height, 7, 7); }
        rects.add(r); cards.add(cd); handIdx.add(k);
      }
      playButtons.clear();
      for (int j = 0; j < cards.size(); j++) if (lifted(cards.get(j), handIdx.get(j))) paintPlayButtons(gr, g, rects.get(j));
      if (playButtons.isEmpty()) layer.clear();
      paintWinButton(gr);
      gr.dispose();
    }
    /** The hand lying across: the side's name and card count at the left, the cards left to right at the height the band
     *  or window allows, spread out while they fit and overlapping when they don't. */
    void paintRow(Graphics2D gr, Game g, Side s, List<Card> h, Decision d, boolean playable) {
      // whose hand it is: the window's title and a band of the army's colour inside its edge (core HandWin.refresh)
      if (handCore != null) handCore.refresh();
      // the places from core HandStrip (v0.221.0): the detach button at the strip's top left, the cards after it in one
      // row, overlapping when short of room, the last one still on the strip (Mark, 31 Dec 2026: "where is the detach hand
      // button ???"); half a play button's height kept free under the cards, as before
      int H = getHeight(), Wd = getWidth(), n = h.size();
      ccue.ui.HandStrip.Spec sp = new ccue.ui.HandStrip.Spec(ccue.ui.HandStrip.Kind.BAND, Wd, Math.max(40 + 14, Math.min(ZOOM_W * this.CH / CW + 14, H - BTN_H / 2 + 2))).groups(n);
      sp.cw0 = CW; sp.ch0 = this.CH; sp.button = handWin == null; sp.heading = false;
      strip = ccue.ui.HandStrip.layout(sp);
      cw = strip.cw; ch = strip.ch;
      winR = strip.button;
      for (int k = 0; k < n; k++) {
        Card cd = h.get(k);
        Rectangle r = new Rectangle(strip.cards.get(k)); if (raised(cd, k)) r.y -= strip.lift;
        boolean hot = playable && d.cards.contains(cd);
        boolean up = faceUp(s, cd);
        if (g.solo != null && g.solo.mode == Solo.Mode.PO3 && c.canAct(Side.TOP) && c.canAct(Side.BOTTOM))
          up = Boolean.TRUE.equals(g.solo.seen.get(s)) || (k == 0 && g.solo.kept.get(s) == cd) || ViewOptions.on(ViewOptions.Opt.SOLO_SHOW_HANDS);
        drawCard(gr, r, up ? CardFaces.image(cd) : CardFaces.back(), hot || stagedAt(k) != null, raised(cd, k)); paintStaged(gr, r, k);
        slotOf.add(-1); upOf.add(up);
        if (playable && !d.cards.contains(cd)) { gr.setColor(new Color(0, 0, 0, 110)); gr.fillRoundRect(r.x, r.y, r.width, r.height, 7, 7); }
        rects.add(r); cards.add(cd); handIdx.add(k);
      }
      playButtons.clear();
      for (int j = 0; j < cards.size(); j++) if (lifted(cards.get(j), handIdx.get(j))) paintPlayButtons(gr, g, rects.get(j));
      if (playButtons.isEmpty()) layer.clear();
      paintWinButton(gr);
    }
    /** The hand in its own window (as CCN UE, Mark 10 Nov 2026: "the cards scale with the window"): the cards fitted to
     *  the window both ways (in as many rows as make them largest), as a block centred in it (core HandStrip). A lifted
     *  card rises into the room above its row; its play buttons hang under its foot. */
    void paintWindow(Graphics2D gr, Game g, Side s, List<Card> h, Decision d, boolean playable) {
      // whose hand it is: the window's title and a band of the army's colour inside its edge (core HandWin.refresh)
      if (handCore != null) handCore.refresh();
      // the places from core HandStrip (v0.221.0): the cards fitted to the window both ways, as a centred block; its need
      // fits the window to them as it opens (core HandWin)
      int n = h.size();
      ccue.ui.HandStrip.Spec sp = new ccue.ui.HandStrip.Spec(ccue.ui.HandStrip.Kind.WINDOW, getWidth(), getHeight()).groups(n);
      sp.cw0 = CW; sp.ch0 = CH; sp.button = false; sp.handSize = entitledHand();   // the Command cards across the full width (core v0.248.0)
      strip = ccue.ui.HandStrip.layout(sp);
      cw = strip.cw; ch = strip.ch;
      for (int k = 0; k < n; k++) {
        Card cd = h.get(k);
        Rectangle r = new Rectangle(strip.cards.get(k)); if (raised(cd, k)) r.y -= strip.lift;
        boolean hot = playable && d.cards.contains(cd);
        boolean up = faceUp(s, cd);
        if (g.solo != null && g.solo.mode == Solo.Mode.PO3 && c.canAct(Side.TOP) && c.canAct(Side.BOTTOM))
          up = Boolean.TRUE.equals(g.solo.seen.get(s)) || (k == 0 && g.solo.kept.get(s) == cd) || ViewOptions.on(ViewOptions.Opt.SOLO_SHOW_HANDS);
        drawCard(gr, r, up ? CardFaces.image(cd) : CardFaces.back(), hot || stagedAt(k) != null, raised(cd, k)); paintStaged(gr, r, k);
        slotOf.add(-1); upOf.add(up);
        if (playable && !d.cards.contains(cd)) { gr.setColor(new Color(0, 0, 0, 110)); gr.fillRoundRect(r.x, r.y, r.width, r.height, 7, 7); }
        rects.add(r); cards.add(cd); handIdx.add(k);
      }
      playButtons.clear();
      for (int j = 0; j < cards.size(); j++) if (lifted(cards.get(j), handIdx.get(j))) paintPlayButtons(gr, g, rects.get(j));
      if (playButtons.isEmpty()) layer.clear();
      winR = null;
    }
    void paintWinButton(Graphics2D gr) { if (strip != null && strip.button != null) ccue.ui.HandDock.paintButton(gr, strip.button); }   // where core HandStrip put it
    /** The detach button (null in the window), and the strip's places as last drawn (core HandStrip). */
    Rectangle winR; ccue.ui.HandStrip.Layout strip;
    /** Centred in x..x+w, the font made smaller (to 7 pt) until it fits. */
    void drawShrunk(Graphics2D gr, String t, int x, int w, int y, boolean up) {
      Font f = gr.getFont();
      while (gr.getFontMetrics().stringWidth(t) > w - 4 && gr.getFont().getSize2D() > 7) gr.setFont(gr.getFont().deriveFont(gr.getFont().getSize2D() - 0.5f));
      if (gr.getFontMetrics().stringWidth(t) > w - 4) drawFitIn(gr, t, x, w, y, up); else gr.drawString(t, x + (w - gr.getFontMetrics().stringWidth(t)) / 2, y);
      gr.setFont(f);
    }
    /** Centred in x..x+w at baseline y, the type made smaller (to 8 pt) and then wrapped, never cut (core "Wrap, never
     *  truncate"): the extra lines go up from y (up) or down from it. */
    void drawFitIn(Graphics2D gr, String t, int x, int w, int y, boolean up) {
      Font f = gr.getFont(); gr.setFont(TextFit.shrink(gr, f, t, w - 6, 8));
      FontMetrics fm = gr.getFontMetrics(); int n = TextFit.count(fm, t, w - 6);
      TextFit.draw(gr, t, x + 3, up ? y - (n - 1) * fm.getHeight() : y, w - 6, 0);
      gr.setFont(f);
    }
    /** CDG Solo System: the side's Card Display, slots A-E top to bottom (a second card offset), the slots the Fate Die
     *  allows marked in gold. */
    void paintDisplay(Graphics2D gr, Game g, Side s) {
      Solo so = g.solo; Decision d = g.decision();
      boolean playable = d != null && d.kind == Kind.PLAY_CARD && d.side == s && c.canAct(s);
      int H = getHeight();
      gr.setColor(board.sideColor(s)); gr.fillRoundRect(4, 6, W - 8, 34, 8, 8);
      gr.setColor(Color.WHITE); gr.setFont(new Font("SansSerif", Font.BOLD, 11)); drawFit(gr, I18n.side(g, s), 21);
      gr.setFont(new Font("SansSerif", Font.PLAIN, 10)); drawFit(gr, I18n.t("ui.panel.cdgCommand", so.level.get(s)), 35);
      int top = 46, rowH = Math.max(40, Math.min(CH + 22, (H - top - 6) / 5));
      double sc = Math.min(1.0, (rowH - 16) / (double) CH);
      int cw = (int) (CW * sc), ch = (int) (CH * sc);
      for (int i = 0; i < 5; i++) {
        int y = top + i * rowH;
        boolean allowed = s == g.active() && so.allowed.contains(i) && d != null && d.kind == Kind.PLAY_CARD;
        gr.setFont(new Font("SansSerif", Font.BOLD, 11));
        gr.setColor(allowed ? GOLD : new Color(0xb8b2a0)); gr.drawString(String.valueOf(Solo.SLOTS.charAt(i)), 4, y + 13);
        List<Solo.Slotted> sl = so.display.get(s).get(i);
        for (int j = 0; j < sl.size(); j++) {
          Solo.Slotted sc0 = sl.get(j);
          Rectangle r = new Rectangle(14 + j * 8, y + 2 + j * 10, cw, ch);
          boolean hot = playable && sc0.up && d.cards.contains(sc0.card) && (allowed || g.solo.forced != null || so.fate == 2 || so.fate == 5);
          gr.setColor(new Color(0, 0, 0, 90)); gr.fillRoundRect(r.x + 3, r.y + 3, cw, ch, 7, 7);
          BufferedImage im = sc0.up ? CardFaces.image(sc0.card) : CardFaces.back();
          if (im != null) gr.drawImage(im, r.x, r.y, cw, ch, null);
          if (hot) { gr.setColor(sc0.card == selectedCard ? GOLD : new Color(255, 255, 255, 150)); gr.setStroke(new BasicStroke(sc0.card == selectedCard ? 4f : 1.5f)); gr.drawRoundRect(r.x, r.y, cw, ch, 7, 7); }
          if (d != null && d.kind == Kind.SOLO_FLIP && d.side == s && !sc0.up) { gr.setColor(GOLD); gr.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1, new float[] { 5, 4 }, 0)); gr.drawRoundRect(r.x, r.y, cw, ch, 7, 7); }
          rects.add(r); cards.add(sc0.card); slotOf.add(i); upOf.add(sc0.up);
        }
      }
    }
    void drawCard(Graphics2D gr, Rectangle r, BufferedImage im, boolean hot, boolean sel) {
      gr.setColor(new Color(0, 0, 0, 90)); gr.fillRoundRect(r.x + 3, r.y + 3, r.width, r.height, 7, 7);
      if (im != null) gr.drawImage(im, r.x, r.y, r.width, r.height, null);
      if (hot) { gr.setColor(sel ? GOLD : new Color(255, 255, 255, 140)); gr.setStroke(new BasicStroke(sel ? 4f : 1.5f)); gr.drawRoundRect(r.x, r.y, r.width, r.height, 7, 7); }
    }
    void drawFit(Graphics2D gr, String t, int y) {
      Font f = gr.getFont();
      while (gr.getFontMetrics().stringWidth(t) > w() - 12 && gr.getFont().getSize2D() > 7) gr.setFont(gr.getFont().deriveFont(gr.getFont().getSize2D() - 0.5f));
      gr.drawString(t, (w() - gr.getFontMetrics().stringWidth(t)) / 2, y);
      gr.setFont(f);
    }
  }

  /**
   * Whether a card in a side's hand is shown face up here. A player sees only his own cards. In solo (both sides
   * played here) the side not deciding keeps its hand face down, except a First Strike it could play right now, unless
   * the "show both hands" option is on.
   */
  /** What a card is for the hand order (the deck's own kinds, Mark 22 Nov 2026): a Section card for one section (by its
   *  orders), a Section card for more than one (Coordinated Attack, Coordinated Advance, Out Flanked), or a Tactic card
   *  (the troop and leadership cards among them). */
  static ccue.engine.HandOrder.Card handCard(Card c) {
    String name = I18n.card(c);
    if (c.group != Card.Group.SECTION) return ccue.engine.HandOrder.Card.tactic(name);
    Board.Flank f = c.namedFlank();
    if (f == null) return ccue.engine.HandOrder.Card.multi(name);
    ccue.engine.HandOrder.Section sec = f == Board.Flank.LEFT ? ccue.engine.HandOrder.Section.LEFT : f == Board.Flank.CENTER ? ccue.engine.HandOrder.Section.CENTER : ccue.engine.HandOrder.Section.RIGHT;
    return ccue.engine.HandOrder.Card.section(sec, c.orders(f), name);
  }
  // ------------------------------------------------------------------ pass and play (core HandOver, v0.84.1)

  /** Pass and play (Mark, 6 Dec 2026: "is pass and play supported - ie without accidentally revealing the other player's
   *  hand?" ... "best have that then"): two people, both sides, this one screen. When the decision passes to the other
   *  side every window is covered until that side's player presses; no hand is drawn but the side's whose player pressed,
   *  not even face down ({@link #faceUp} false makes the hand {@code hidden}). Off by default: solo sees no change. */
  ccue.ui.HandOver handOver;
  private int passPlaySeen = Integer.MAX_VALUE;
  ccue.ui.HandOver handOver() {
    if (handOver == null) {
      handOver = new ccue.ui.HandOver(new ccue.ui.HandOver.Host() {
        public boolean on() {
          Game g = c.game();
          return g != null && ViewOptions.on(ViewOptions.Opt.PASS_AND_PLAY) && c.isHotSeat() && !c.isObserver() && !c.replayingLog()
              && c.canAct(Side.TOP) && c.canAct(Side.BOTTOM) && g.solo == null && g.phase() != Game.Phase.OVER && isShowing();   // never the card-driven solo systems
        }
        public String deciding() {
          Game g = c.game(); if (g == null) return null;
          Decision d = g.decision();
          if (d != null && d.side != null && g.allies() != null) { String a = g.allies().deciding(g, d); if (a != null) return a; }   // four players: the army's own player
          if (d != null && d.side != null) return d.side.name();
          return d == null && g.active() != null && g.historySize() == 0 ? g.active().name() : null;
        }
        public String sideName(String side) { Game g = c.game(); if (g != null && g.allies() != null && g.allies().side(side) != null) return side; return g == null ? side : I18n.side(g, Side.valueOf(side)); }
        public Color sideColour(String side) { Game g = c.game(); if (g != null && g.allies() != null && g.allies().side(side) != null) return board.sideColor(g.allies().side(side)); return board.sideColor(Side.valueOf(side)); }
        public boolean busy() { return board.busy(); }
        public void revealed(String side) { GamePanel.this.refresh(); repaintAll(); ccue.ui.CardManifest.refreshAll(); }
        public String text(String key, Object... args) { return I18n.has(key) ? I18n.t(key, args) : null; }
      });
      ViewOptions.addListener(() -> SwingUtilities.invokeLater(() -> { if (handOver != null) { handOver.refresh(); repaintAll(); } }));   // ticked or unticked mid-game
    }
    return handOver;
  }
  /** Is pass and play on now? */
  boolean passPlay() { return handOver().active(); }
  private void repaintAll() { repaint(); for (Window w : Window.getWindows()) if (w.isShowing()) w.repaint(); }

  boolean faceUp(Side s, Card cd) {
    Game g = c.game(); if (g != null && g.phase() == Game.Phase.OVER) return true;   // the game over: every hand shown
    if (g == null || !c.canAct(s) || !c.canSeeHand(s)) return false;   // team play: the Overall Commander's hand is his alone
    if (passPlay()) return handOver().mayShow(g.allies() != null ? armyShown(g, s) : s.name());   // four players: each army's player presses for his own hand   // pass and play: the side whose player pressed sees its whole hand, nobody else any
    if (!(c.canAct(Side.TOP) && c.canAct(Side.BOTTOM))) return true;   // not solo: your own hand
    if (ViewOptions.on(ViewOptions.Opt.SOLO_SHOW_HANDS)) return true;
    Decision d = g.decision();
    if (d != null && d.side == s && d.kind != Kind.RESPOND) return true;
    if (g.active() == s && (d == null || d.side == null || d.side == s)) return true;
    return cd == Card.FIRST_STRIKE && d != null && d.side == s && d.options.contains("FIRST_STRIKE");
  }

  // ------------------------------------------------------------------ card table

  /** The card table: the card in play, large, with the I Am Spartacus / Rally dice; the deck and the discards with counts. */
  final class CardTable extends JComponent {
    static final int H = 212;
    /** Drawn smaller in the hand band (its layout is in these units; the mouse is scaled back). */
    double k = 1;
    int lw() { return (int) Math.round(getWidth() / k); }
    int lh() { return (int) Math.round(getHeight() / k); }
    Point at(MouseEvent e) { return new Point((int) (e.getX() / k), (int) (e.getY() / k)); }
    /** The In Play card at Napoleonics' size (core CardSizes): 112 x 164 for Ancients' cards. */
    final Rectangle play = new Rectangle(12, 24, ccue.ui.CardSizes.IN_PLAY_W, ccue.ui.CardSizes.inPlayH(HandBar.CW, HandBar.CH));
    final int px = 140, mw = 36, mh = 53;
    Rectangle deckR() { return new Rectangle(px, 26, mw, mh); }
    Rectangle discR() { return new Rectangle(px + mw + 8, 26, mw, mh); }
    /** The card manifest's small button (core v0.214.0; Mark, 31 Dec 2026: "a small button within the played cards/decks
     *  area"): laid over the top right corner, beside the Command cards heading, so nothing moves or resizes. */
    static final int MB = 22;
    final ccue.ui.ReadableButton manifest = ccue.ui.CardManifest.button(CardManifest.host(() -> c.game(), GamePanel.this::faceUp, GamePanel.this::manifestViewer, GamePanel.this::handOf), MB, GamePanel.this::classicManifest);
    @Override public void doLayout() { int m = (int) Math.round(8 * k); manifest.setBounds(getWidth() - m - MB, (int) Math.round(3 * k), MB, MB); }   // above the discards (they start 26 down)
    CardTable() {
      setLayout(null); add(manifest);
      setPreferredSize(new Dimension(EAST_W, H));
      setToolTipText("");
      MouseAdapter zoom = new MouseAdapter() {
        @Override public void mouseMoved(MouseEvent e) {
          Game g = c.game(); if (g == null || !ccue.ui.CardZoom.enlarge(ccue.ui.CardSizes.IN_PLAY_W)) return;   // the card table's cards are In Play size or smaller
          Card cd = null;
          if (play.contains(at(e))) cd = g.played();
          else if (discR().contains(at(e)) && !g.discardPile().isEmpty()) cd = g.discardPile().get(g.discardPile().size() - 1);
          if (cd == null) { Magnifier.hide(); return; }
          BufferedImage im = cd == Card.COUNTER_ATTACK && cd == g.played() && play.contains(at(e)) ? CardFaces.counter(g.effectiveCard()) : CardFaces.image(cd); if (im == null) return;   // the card it copied, laid over it
          Point p = new Point(0, 0); SwingUtilities.convertPointToScreen(p, CardTable.this);
          Magnifier.show(CardTable.this, "table" + cd, Magnifier.card(im, 280), new Point(p.x - 310, p.y));
        }
        @Override public void mouseExited(MouseEvent e) { Magnifier.hide(); }
      };
      addMouseMotionListener(zoom); addMouseListener(zoom);
    }
    @Override public String getToolTipText(MouseEvent e) {
      Game g = c.game(); if (g == null) return null;
      if (deckR().contains(at(e))) return I18n.t("ui.panel.deck", g.deckSize());
      if (discR().contains(at(e))) return I18n.t("ui.panel.discards", g.discardSize());
      if (diceArea().contains(at(e)) && !g.cardDice().isEmpty()) return I18n.t("ui.panel.cardDiceTip");
      return null;
    }
    Rectangle diceArea() { return new Rectangle(px - 2, 92, lw() - px - 6, H - 100); }
    @Override protected void paintComponent(Graphics g0) {
      Graphics2D gr = (Graphics2D) g0.create();
      if (k != 1) { gr.setColor(DARK); gr.fillRect(0, 0, getWidth(), getHeight()); gr.scale(k, k); }
      gr.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
      gr.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      gr.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
      gr.setColor(new Color(0x5a2a22)); gr.fillRoundRect(4, 4, lw() - 8, lh() - 8, 14, 14);
      gr.setColor(new Color(0x8c7a52)); gr.setStroke(new BasicStroke(2f)); gr.drawRoundRect(4, 4, lw() - 8, lh() - 8, 14, 14);
      Game g = c.game(); if (g == null) { gr.dispose(); return; }
      gr.setColor(Color.WHITE);
      label(gr, I18n.t("ui.panel.inPlay"), play.x, 18, play.width);
      Card p = g.played();
      if (g.epic != null && !g.epic.issues.isEmpty()) {   // Epic: every card issued this turn, with its sections
        List<ccaue.engine.Epic.Issue> is = new ArrayList<>();   // not those still landed on the battlefield (clicked down first)
        { Map<String, Integer> hold = new HashMap<>();
          for (ccaue.engine.Epic.Issue x : g.epic.issues) { String k = x.card + "|" + g.active(); int left = hold.computeIfAbsent(k, z -> board.landing.pending(x.card, g.active())); if (left > 0) { hold.put(k, left - (x.inspired ? 2 : 1)); continue; } is.add(x); } }
        int n = Math.min(is.size(), 3);
        int w = n == 1 ? play.width : 80, h = w * play.height / play.width;
        for (int i = 0; i < n; i++) {
          int x = play.x + i * 16, y = play.y + i * 20;
          BufferedImage im = CardFaces.image(is.get(i).card);
          if (im != null) gr.drawImage(im, x, y, w, h, null);
          String tag = is.get(i).army ? I18n.t("epic.short.A") : I18n.t("epic.short." + ccaue.engine.Epic.SECS_CODE(is.get(i).secs)) + (is.get(i).inspired ? " ×2" : "");
          gr.setFont(new Font("SansSerif", Font.BOLD, 10)); FontMetrics fm = gr.getFontMetrics();
          gr.setColor(new Color(0, 0, 0, 170)); gr.fillRoundRect(x + 2, y + h - 16, fm.stringWidth(tag) + 8, 14, 6, 6);
          gr.setColor(GOLD); gr.drawString(tag, x + 6, y + h - 5);
        }
      } else if (p != null && board.landing.pending(p, g.active()) == 0) {   // shown once clicked down from the battlefield
        Card eff = g.effectiveCard();
        BufferedImage im = p == Card.COUNTER_ATTACK ? CardFaces.counter(eff) : CardFaces.image(p);   // Counter-Attack: the card it copied laid over it
        if (im != null && im == CardFaces.image(p)) gr.drawImage(im, play.x, play.y, play.width, play.height, null);
        else if (im != null) {   // fitted to the In Play area: two cards laid one over the other are wider and taller than one
          double f = Math.min(play.width / (double) im.getWidth(), play.height / (double) im.getHeight());
          gr.drawImage(im, play.x, play.y, (int) Math.round(im.getWidth() * f), (int) Math.round(im.getHeight() * f), null);
        }
        gr.setColor(board.sideColor(g.active())); gr.fillRect(play.x + play.width + 2, play.y, 5, play.height);
        if (eff != null && eff != p && p != Card.COUNTER_ATTACK) { gr.setColor(GOLD); label(gr, "= " + I18n.card(eff), play.x, play.y + play.height + 14, play.width + 8); }
      } else { gr.setColor(new Color(255, 255, 255, 60)); gr.drawRoundRect(play.x, play.y, play.width, play.height, 10, 10); }
      gr.setColor(Color.WHITE);
      label(gr, I18n.t("ui.panel.commandCards"), px, 18, lw() - px - 8 - (int) Math.ceil((MB + 4) / k));   // room for the manifest button
      List<Card> disc = g.discardPile();
      pile(gr, deckR(), CardFaces.back(), g.deckSize(), true);
      pile(gr, discR(), disc.isEmpty() ? null : CardFaces.image(disc.get(disc.size() - 1)), g.discardSize(), false);
      // I Am Spartacus and Rally: the dice rolled, those used dimmed
      List<Face> cd = g.cardDice();
      if (!cd.isEmpty()) {
        Rectangle a = diceArea();
        gr.setColor(Color.WHITE); label(gr, I18n.t("ui.panel.cardDice"), a.x, a.y + 10, a.width);
        boolean[] used = g.cardDiceUsed(); List<Integer> secs = g.cardDiceSections();   // used dice dimmed; allotted dice tagged with their section
        int dz = Math.min(26, (a.width - 4) / 3), col = 0, row = 0;
        for (int i = 0; i < cd.size(); i++) {
          Face f = cd.get(i);
          int x = a.x + col * (dz + 3), y = a.y + 16 + row * (dz + 3);
          BufferedImage im = BoardCanvas.face(f);
          if (im != null) gr.drawImage(im, x, y, dz, dz, null);
          if (i < used.length && used[i]) { gr.setColor(new Color(0, 0, 0, 140)); gr.fillRoundRect(x, y, dz, dz, 5, 5); }
          if (secs != null && i < secs.size()) {
            String t = I18n.t("epic.short." + "LCR".charAt(secs.get(i))).substring(0, 1);   // the section's initial
            gr.setFont(new Font("SansSerif", Font.BOLD, 9)); FontMetrics fm = gr.getFontMetrics();
            gr.setColor(new Color(0, 0, 0, 190)); gr.fillRoundRect(x + dz - fm.stringWidth(t) - 4, y + dz - 11, fm.stringWidth(t) + 4, 11, 4, 4);
            gr.setColor(GOLD); gr.drawString(t, x + dz - fm.stringWidth(t) - 2, y + dz - 2);
          }
          if (++col == 3) { col = 0; row++; }
        }
      }
      if (board.landing.overTable && board.landing.held != null) board.landing.paintDropHint(gr, this, play);   // a card dragged over the table: where it will go (core CardLanding)
      gr.dispose();
    }
    /** A small card (or an empty outline) with its count in a badge. */
    void pile(Graphics2D gr, Rectangle r, BufferedImage im, int n, boolean stack) {
      if (im != null) {
        if (stack) for (int i = Math.min(3, n / 15); i > 0; i--) gr.drawImage(im, r.x + i * 2, r.y - i * 2, r.width, r.height, null);
        gr.drawImage(im, r.x, r.y, r.width, r.height, null);
      } else { gr.setColor(new Color(255, 255, 255, 60)); gr.setStroke(new BasicStroke(1f)); gr.drawRoundRect(r.x, r.y, r.width, r.height, 6, 6); }
      String t = String.valueOf(n);
      gr.setFont(new Font("SansSerif", Font.BOLD, 11));
      int tw = gr.getFontMetrics().stringWidth(t) + 8;
      int bx = r.x + (r.width - tw) / 2, by = r.y + r.height - 6;
      gr.setColor(new Color(0, 0, 0, 200)); gr.fillRoundRect(bx, by, tw, 16, 8, 8);
      gr.setColor(Color.WHITE); gr.drawString(t, bx + 4, by + 12);
    }
    /** Text that fits its width: smaller type, then onto more lines (never cut: core "Wrap, never truncate"). */
    void label(Graphics2D gr, String t, int x, int y, int w) {
      Font f = new Font("SansSerif", Font.BOLD, 10); gr.setFont(f);
      gr.setFont(TextFit.shrink(gr, f, t, w, 8));
      TextFit.draw(gr, t, x, y, w, -1);
    }
  }
  /** The card's own label colours (Epic cards: "Army:" white on purple, "Field:" dark on orange; Mark, 19 Nov 2026). */
  static final Color ARMY_FILL = new Color(0x673f65), ARMY_EDGE = new Color(0x3f2440), FIELD_FILL = new Color(0xf5a848),
      FIELD_EDGE = new Color(0xb06e1c), FIELD_PALE = new Color(0xfcd9a6);
  /** An Epic play button: the Army play in the cards' Army purple with its words, a Field play in the Field orange with its sections. */
  static void paintPlay(Graphics2D gr, Rectangle b, String play, int command, boolean grey) {
    gr.setColor(new Color(0, 0, 0, 110)); gr.fillRoundRect(b.x + 1, b.y + 2, b.width, b.height, 8, 8);
    boolean army = play.startsWith("A");
    gr.setColor(army ? ARMY_FILL : FIELD_FILL); gr.fillRoundRect(b.x, b.y, b.width, b.height, 8, 8);
    gr.setColor(army ? ARMY_EDGE : FIELD_EDGE); gr.setStroke(new BasicStroke(1.2f)); gr.drawRoundRect(b.x, b.y, b.width, b.height, 8, 8); gr.setStroke(new BasicStroke(1f));
    if (army) {   // its own words, so it stands apart from the Field plays (Issus game 9)
      String t = I18n.t("ui.hand.armyButton", command);
      Object aa = gr.getRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING); gr.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
      Font f = new Font("Serif", Font.BOLD, 13); while (f.getSize() > 8 && gr.getFontMetrics(f).stringWidth(t) > b.width - 6) f = f.deriveFont((float) (f.getSize() - 1));
      gr.setFont(f); FontMetrics fm = gr.getFontMetrics(); gr.setColor(Color.WHITE);
      gr.drawString(t, b.x + (b.width - fm.stringWidth(t)) / 2, b.y + (b.height + fm.getAscent() - fm.getDescent()) / 2);
      gr.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, aa);
    } else paintPlayIcon(gr, b, play);
    if (grey) { gr.setColor(new Color(110, 110, 110, 150)); gr.fillRoundRect(b.x, b.y, b.width, b.height, 8, 8); }   // greyed: would order nothing somewhere
  }
  static void paintPlayIcon(Graphics2D gr, Rectangle b, String play) {
    String[] f = play.split(":");
    boolean army = f[0].equals("A"), inspired = f.length > 2 && f[2].equals("I"), copy = (army && f.length > 1) || (f.length > 2 && f[2].startsWith("C"));
    String secs = army ? "LCR" : f[1];
    Color on = new Color(0x2a1d0a), pale = FIELD_PALE;
    Object aa = gr.getRenderingHint(RenderingHints.KEY_ANTIALIASING); gr.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    ccue.ui.SectionIcon.paint(gr, b, secs, army, on, pale);   // core v0.67.0 "Playing a card from the hand" (lifted from here)
    if (inspired) {
      gr.setColor(new Color(0x8a2b0e)); gr.fillOval(b.x + b.width - 11, b.y + 1, 10, 10);
      gr.setColor(Color.WHITE); gr.setFont(new Font("SansSerif", Font.BOLD, 9)); gr.drawString("2", b.x + b.width - 9, b.y + 9);
    }
    if (copy) {
      gr.setColor(new Color(0x1f4e8c)); gr.setStroke(new BasicStroke(1.4f));
      gr.drawArc(b.x + 2, b.y + 2, 8, 8, 30, 270); gr.fillPolygon(new int[] { b.x + 9, b.x + 12, b.x + 8 }, new int[] { b.y + 2, b.y + 5, b.y + 6 }, 3);
      gr.setStroke(new BasicStroke(1f));
    }
    gr.setRenderingHint(RenderingHints.KEY_ANTIALIASING, aa);
  }
}

