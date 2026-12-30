// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;
import ccue.engine.Side;

import ccaue.engine.*;
import ccaue.engine.Action;
import ccaue.engine.Board.Hex;
import ccaue.engine.Decision.Kind;
import java.awt.*;
import java.awt.event.MouseEvent;
import java.awt.geom.Point2D;
import java.util.*;
import java.util.List;
import javax.swing.*;

/**
 * Plays a scenario through the interface's own input handlers only: clicks on the battlefield (pieces, hexes, the
 * leader's block) and on the prompt bar's buttons, choosing at random among what the decision offers. Every rejected
 * click (a flash in the prompt bar) is counted; the game must keep moving.
 *   java -Djava.awt.headless=true -Dccaue.art=art -cp build/mod:build/harness ccaue.ui.ClickPlay [code] [steps] [seed]
 */
public final class ClickPlay {
  static int flashes, clicks, readies, refusals;
  /** Team mode (-Dteam=4|6|8): every click is made from a seat allowed to make it (Seats), Field Generals now and then
   *  report Finished, and now and then a click is tried from a wrong seat (it must change nothing). */
  static int team = Integer.getInteger("team", 0);
  static boolean fixedSeat; static Piece lastPiece;
  static void sit(Game g, Decision d, java.util.function.Predicate<String> ok) {
    if (team == 0 || d == null || fixedSeat) return;
    List<Character> c = new ArrayList<>();
    for (char p : Seats.positions(Seats.players(g)).toCharArray()) if (ok.test(Seats.held(Seats.players(g), p))) c.add(p);
    Standalone.teamSide = d.side == null ? g.active() : d.side;
    Standalone.teamPos = c.isEmpty() ? 'O' : c.get(new Random(clicks).nextInt(c.size()));
  }
  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccaue.art", "art"));
    if (Boolean.getBoolean("figures")) ViewOptions.setQuiet(ViewOptions.Opt.FIGURES, true);
    String view = System.getProperty("view", "");   // -Dview=LABELS / BLOCK_NUMBER / BLOCK_ICONS: the shared-size views (core PieceSizes)
    if (view.equals("LABELS")) ViewOptions.setQuiet(ViewOptions.Opt.V4_COUNTERS, true);
    if (view.equals("BLOCK_NUMBER")) ViewOptions.setQuiet(ViewOptions.Opt.SINGLE_NUMBER, true);
    if (view.equals("BLOCK_ICONS")) ViewOptions.setQuiet(ViewOptions.Opt.SINGLE_ICONS, true);
    ViewOptions.setQuiet(ViewOptions.Opt.ANIMATION, false); ViewOptions.setQuiet(ViewOptions.Opt.MOVE_ANIM, false); ViewOptions.setQuiet(ViewOptions.Opt.SOUND, false);
    ViewOptions.setQuiet(ViewOptions.Opt.ASK_BEFORE_WASTE, false);   // its question is a modal dialog: with a display (xvfb) it would wait for an answer for ever
    String code = a.length > 0 ? a[0] : "001"; int steps = a.length > 1 ? Integer.parseInt(a[1]) : 400; long seed = a.length > 2 ? Long.parseLong(a[2]) : 5;
    Exception[] err = new Exception[1];
    SwingUtilities.invokeAndWait(() -> { try { run(code, steps, seed); } catch (Exception e) { err[0] = e; } });
    if (err[0] != null) { err[0].printStackTrace(); System.exit(1); }
    System.exit(0);
  }
  static void run(String code, int steps, long seed) {
    Game g0 = new Game(Scenario.parse(Scenarios.text(code)), new Random(seed));
    Standalone s = new Standalone(g0); GamePanel p = s.panel = new GamePanel(s);
    if (team > 0) System.setProperty("ccaue.opts", (System.getProperty("ccaue.opts", "").isEmpty() ? "" : System.getProperty("ccaue.opts") + ",") + "PLAYERS:" + team);
    p.setSize(1440, 810); Standalone.layout(p);
    Random r = new Random(seed);
    button(p, I18n.t("ui.panel.startGame"));
    Map<Kind, Integer> kinds = new EnumMap<>(Kind.class);
    int stuck = 0, lastHist = -1;
    for (int i = 0; i < steps && s.game.phase() != Game.Phase.OVER; i++) {
      Game g = s.game; Decision d = g.decision();
      kinds.merge(d.kind, 1, Integer::sum);
      p.flashText = null;
      if (team > 0 && (d.kind == Kind.MOVE || d.kind == Kind.COMBAT) && r.nextInt(12) == 0) {   // a Field General reports Finished
        char fg = Seats.positions(team).charAt(1 + r.nextInt(Seats.positions(team).length() - 1));
        Standalone.teamSide = d.side; Standalone.teamPos = fg;
        int h0 = g.historySize(); button(p, I18n.t("ui.panel.seatReady")); if (s.game.historySize() == h0 + 1) readies++;
        continue;
      }
      if (team > 0 && (d.kind == Kind.ORDER || d.kind == Kind.MOVE) && !d.pieces.isEmpty() && r.nextInt(10) == 0) {   // a click from the wrong seat
        Piece pc = g.piece(d.pieces.get(r.nextInt(d.pieces.size())));
        if (pc.hex != null) {
          List<Character> wrong = new ArrayList<>();
          for (char q : Seats.positions(team).toCharArray()) if (!Seats.pieceOk(g, d, pc, Seats.held(team, q))) wrong.add(q);
          if (!wrong.isEmpty()) {
            Standalone.teamSide = d.side; Standalone.teamPos = wrong.get(r.nextInt(wrong.size()));
            int h0 = g.historySize(); BoardCanvas b = p.board; b.selected = null; fixedSeat = true; try { clickPiece(b, g, pc); } finally { fixedSeat = false; }
            if (s.game.historySize() != h0 || b.selected != null) throw new IllegalStateException("a wrong seat acted: " + Standalone.teamPos + " on " + pc + " at " + d);
            refusals++; continue;
          }
        }
      }
      step(p, g, d, r);
      if (p.flashText != null && team > 0 && p.flashText.equals(I18n.t("ui.panel.notYourSection"))) throw new IllegalStateException("seat refused a right click: " + Standalone.teamPos + " sel " + p.board.selected + " last " + lastPiece + " seat " + (lastPiece == null ? "" : lastPiece.seat + " ofPiece " + Seats.ofPiece(g, lastPiece) + " ordered " + lastPiece.ordered + " detached " + lastPiece.detached + " unit there " + g.unitAt(lastPiece.hex) + " seat " + (g.unitAt(lastPiece.hex) == null ? "" : g.unitAt(lastPiece.hex).seat + "/" + Seats.ofPiece(g, g.unitAt(lastPiece.hex)))) + " " + d);
      if (p.flashText != null) { flashes++; System.out.println("FLASH " + d.kind + ": " + p.flashText + (Boolean.getBoolean("flash.debug") ? " last " + lastPiece + " hist " + g.encodedHistory().get(g.historySize() - 1) + " at " + d : "")); }
      if (s.game.historySize() == lastHist) { if (++stuck > 40) { System.out.println("STUCK at " + s.game.decision()); break; } } else { stuck = 0; lastHist = s.game.historySize(); }
    }
    Game g = s.game;
    // the history replays to the same game
    boolean same = Game.replay(g.scenario, g.encodedHistory()).encodedHistory().equals(g.encodedHistory());
    System.out.println("CLICKS " + clicks + " actions " + g.historySize() + " turn " + g.turnLabel() + " banners " + g.banners(Side.TOP) + "-" + g.banners(Side.BOTTOM)
      + " phase " + g.phase() + " rejected " + flashes + " replay " + same + " decisions " + kinds + (Epic.sim(g) ? " sim dice " + simDice + " dones " + simDone + " menus " + simMenus + " spare " + simSpare : "") + (team > 0 ? " team " + team + " finished-reports " + readies + " wrong-seat clicks refused " + refusals : ""));
  }

  static void step(GamePanel p, Game g, Decision d, Random r) {
    BoardCanvas b = p.board;
    switch (d.kind) {
      case PLAY_CARD: { Card c = d.cards.get(r.nextInt(d.cards.size())); clickCard(p, c); return; }
      case ORDER: {
        if (Epic.sim(g)) { simOrder(p, g, d, r); return; }
        if (d.pieces.isEmpty() || (r.nextInt(5) == 0 && !d.options.contains("MUST_ORDER"))) { button(p, I18n.t("ui.panel.doneOrdering", "").replaceAll("\\(.*", "")); return; }
        clickPiece(b, g, g.piece(d.pieces.get(r.nextInt(d.pieces.size())))); return;
      }
      case MOVE: {
        if (Epic.sim(g) && r.nextInt(6) == 0) {   // EPIC_SIM: a spare order (the menu answered at random)
          List<Piece> sp = new ArrayList<>(); for (Piece q : g.pieces()) if (!q.gone && q.side == d.side && q.hex != null && !g.spareTargets(q).isEmpty()) sp.add(q);
          if (!sp.isEmpty()) {
            Piece q = sp.get(r.nextInt(sp.size())); int h0 = g.historySize();
            ClickChoices.Hook.chooser = m -> { simMenus++; m.choose(r.nextInt(m.size())); };
            b.selected = null; try { clickPiece(b, g, q); } finally { ClickChoices.Hook.chooser = null; }
            if (p.c.game().historySize() > h0) simSpare++;
            return;
          }
        }
        if (d.pieces.isEmpty() || r.nextInt(5) == 0) { button(p, I18n.t("ui.panel.finishMovement")); return; }
        Piece pc = g.piece(d.pieces.get(r.nextInt(d.pieces.size())));
        List<Hex> ds = new ArrayList<>(g.destinations(pc).keySet());
        if (ds.isEmpty()) { button(p, I18n.t("ui.panel.finishMovement")); return; }
        b.selected = null; clickPiece(b, g, pc);
        if (b.selected == null) return;
        clickHex(b, ds.get(r.nextInt(ds.size()))); return;
      }
      case COMBAT: {
        List<Piece> must = new ArrayList<>(); for (int id : d.pieces) if (g.piece(id).mustBattle && !g.piece(id).battled) must.add(g.piece(id));
        if (must.isEmpty() && g.secondRoundDue() == null && (d.pieces.isEmpty() || r.nextInt(8) == 0)) { button(p, I18n.t("ui.panel.finishCombat")); return; }
        Piece pc = must.isEmpty() ? g.piece(d.pieces.get(r.nextInt(d.pieces.size()))) : must.get(0);
        List<Hex> ts = g.targets(pc);
        b.selected = null; clickPiece(b, g, pc);
        clickHex(b, ts.get(r.nextInt(ts.size()))); return;
      }
      case RESPOND: { if (d.options.size() == 1 && p.c.canAct(Side.TOP) && p.c.canAct(Side.BOTTOM)) { p.refreshPrompt(); p.act(new Action(Action.Type.RESPOND, "STAND")); clicks++; return; }   // solo answers Stand by itself
        String o = d.options.get(r.nextInt(d.options.size())); button(p, GamePanel.respondLabel(o)); return; }
      case IGNORE_FLAGS: { int n = r.nextInt(d.max + 1); button(p, n == 0 ? I18n.t("ui.panel.retreatInFull") : I18n.t("ui.panel.ignoreFlags", n)); return; }
      case RETREAT: case EVADE: clickHex(b, d.hexes.get(r.nextInt(d.hexes.size()))); return;
      case CHAMPION_BLOCK: case RAMPAGE_ORDER: case DEFECT: clickPiece(b, g, g.piece(d.pieces.get(r.nextInt(d.pieces.size())))); return;
      case BATTLE_BACK: button(p, GamePanel.respondLabel(d.options.get(r.nextInt(4) == 0 ? 1 : 0))); return;
      case FIRE_OR_CLOSE: button(p, GamePanel.respondLabel(d.options.get(r.nextInt(2)))); return;
      case PLACE_LEADER: clickHex(b, d.hexes.get(r.nextInt(d.hexes.size()))); return;
      case LEADER_RETREAT: if (d.options.contains("OFF") && (d.hexes.isEmpty() || r.nextInt(4) == 0)) button(p, I18n.t("ui.panel.retreatOff")); else clickHex(b, d.hexes.get(r.nextInt(d.hexes.size()))); return;
      case ADVANCE: if (r.nextInt(4) == 0) button(p, I18n.t("ui.panel.stay")); else clickHex(b, d.hexes.get(r.nextInt(d.hexes.size()))); return;
      case BONUS_ATTACK: if (r.nextInt(4) == 0) button(p, I18n.t("ui.panel.noBonusAttack")); else clickHex(b, d.hexes.get(r.nextInt(d.hexes.size()))); return;
      case LEADER_CHECK: if (r.nextBoolean()) button(p, I18n.t("ui.panel.rollLeaderCheck")); else clickHex(b, g.piece(d.subject).hex); return;
      case SELECT_PIECE: if (d.pieces.isEmpty() || (d.canDecline && r.nextInt(5) == 0)) button(p, I18n.t("ui.panel.done")); else clickPiece(b, g, g.piece(d.pieces.get(r.nextInt(d.pieces.size())))); return;
      case EPIC_PLAY: {
        if (GamePanel.staging(g) && p.counterChoosing) throw new IllegalStateException("counter chooser left open; staged " + p.staged.size() + " sel " + p.selectedCard + " pick " + p.counterPick);
        if (GamePanel.staging(g)) {   // choose cards, then Play selected (carry on) or Play all and finish
          if (!p.staged.isEmpty() && (r.nextInt(2) == 0 || p.stagedEnds())) {
            boolean all = p.stagedEnds() || r.nextBoolean();
            button(p, all ? I18n.t("ui.panel.epicPlayAll") : I18n.t("ui.panel.epicPlaySelected", p.staged.size()));
            if (!p.staged.isEmpty()) throw new IllegalStateException("cards left chosen after playing them");
            return;
          }
          List<Card> open = new ArrayList<>();
          for (Card x : d.cards) if (!p.openPlays(g, x, p.playsShown(g, x)).isEmpty()) open.add(x);
          if (p.staged.isEmpty() && !d.options.isEmpty() && (d.cards.isEmpty() || r.nextInt(3) == 0)) { button(p, I18n.t(d.options.contains("DONE") ? "ui.panel.epicDone" : "ui.panel.epicPass")); return; }
          if (open.isEmpty()) { button(p, I18n.t(p.staged.isEmpty() ? "ui.panel.epicDone" : "ui.panel.epicPlayAll")); return; }
          Card c0 = open.get(r.nextInt(open.size()));
          int before = p.staged.size(), h0 = g.historySize();
          clickCard(p, c0);
          if (p.counterChoosing) {   // Counter Attack with more than one card to copy: a picture in the chooser
            List<Integer> ch = g.epic.counterChoices(g, d.side);
            p.counterChoosing = false; p.counterPick = ch.get(r.nextInt(ch.size())); ccue.ui.CardChooser.close();
            p.hand.playOrLift(g, Card.COUNTER_ATTACK, g.hand(d.side).indexOf(Card.COUNTER_ATTACK));
          }
          if (p.selectedCard != null) {
            List<String> ps = p.openPlays(g, p.selectedCard, p.playsShown(g, p.selectedCard));
            paintHand(p);
            if (p.hand.playButtons.size() != ps.size()) throw new IllegalStateException("play buttons " + p.hand.playButtons.size() + " for " + ps.size() + " open plays");
            Object[] pb = p.hand.playButtons.get(r.nextInt(p.hand.playButtons.size()));
            Rectangle br = (Rectangle) pb[0]; clicks++; p.hand.press(new Point(br.x + br.width / 2, br.y + br.height / 2), 1);
            if (p.staged.size() != before + 1) throw new IllegalStateException("a section button did not choose the card");
          }
          if (g.historySize() != h0) throw new IllegalStateException("choosing a card played it");
          return;
        }
        if (!d.options.isEmpty() && (d.cards.isEmpty() || r.nextInt(3) == 0)) { button(p, I18n.t(d.options.contains("DONE") ? "ui.panel.epicDone" : "ui.panel.epicPass")); return; }
        Card c = d.cards.get(r.nextInt(d.cards.size()));
        clickCard(p, c);
        if (p.counterChoosing) {   // Counter Attack with more than one card to copy: a picture in the chooser
          List<Integer> ch = g.epic.counterChoices(g, d.side);
          p.counterChoosing = false; p.counterPick = ch.get(r.nextInt(ch.size())); ccue.ui.CardChooser.close();
          p.hand.playOrLift(g, Card.COUNTER_ATTACK, g.hand(d.side).indexOf(Card.COUNTER_ATTACK));
        }
        if (p.selectedCard != null) {   // a card with a choice (the click may land on a neighbour where cards overlap)
          List<String> ps = p.playsShown(g, p.selectedCard);   // the buttons on the card: one of them (now and then a click elsewhere first, which puts the card back)
          if (r.nextInt(10) == 0) { paintHand(p); p.hand.press(new Point(-50, -50), 1); if (p.selectedCard != null) throw new IllegalStateException("a click off the card left it selected"); return; }
          paintHand(p);
          if (System.getProperty("shot") != null && ps.contains("A") && ps.size() > 2) {   // -Dshot=file.png: the panel with a dual-use card lifted (Army and Field buttons)
            java.awt.image.BufferedImage im = new java.awt.image.BufferedImage(p.getWidth(), p.getHeight(), java.awt.image.BufferedImage.TYPE_INT_RGB);
            Graphics2D gr = im.createGraphics(); p.printAll(gr); for (Object[] o : p.hand.playButtons) { Rectangle q = SwingUtilities.convertRectangle(p.hand, (Rectangle) o[0], p); GamePanel.paintPlay(gr, q, (String) o[1], g.hand(g.active()).size(), (Boolean) o[3]); } gr.dispose();
            try { javax.imageio.ImageIO.write(im, "png", new java.io.File(System.getProperty("shot"))); } catch (java.io.IOException x) { throw new RuntimeException(x); }
            System.clearProperty("shot");
          }
          if (p.hand.playButtons.size() != ps.size()) throw new IllegalStateException("play buttons " + p.hand.playButtons.size() + " for " + ps.size() + " plays");
          Object[] pb = p.hand.playButtons.get(r.nextInt(p.hand.playButtons.size()));
          Rectangle br = (Rectangle) pb[0]; clicks++; p.hand.press(new Point(br.x + br.width / 2, br.y + br.height / 2), 1);
        }
        return;
      }
      case EPIC_INITIATIVE:
        if (Epic.sim(g) && d.options.contains("ROLL")) {   // EPIC_SIM: each general his own die
          List<String> secs = new ArrayList<>(); for (String o : d.options) if (o.startsWith("ROLL:")) secs.add(o.substring(5));
          String sec = secs.get(r.nextInt(secs.size())); String nm = I18n.t("epic.short." + sec);
          seatFor(g, d, sec); fixedSeat = true;
          try { button(p, I18n.t(r.nextInt(5) == 0 ? "ui.panel.epicSkipFor" : "ui.panel.epicRollFor", nm)); } finally { fixedSeat = false; }
          simDice++; return;
        }
        if (!d.options.isEmpty()) { button(p, I18n.t(r.nextInt(5) == 0 ? "ui.panel.epicSkip" : "ui.panel.epicRoll")); return; }
        if (d.canDecline && r.nextInt(6) == 0) { button(p, I18n.t("ui.panel.epicNoOrder")); return; }
        clickPiece(b, g, g.piece(d.pieces.get(r.nextInt(d.pieces.size())))); return;
      case EPIC_ALLOT: {
        int[] n = new int[3]; for (int i = 0; i < d.max; i++) n[r.nextInt(3)]++;
        sit(g, d, h -> Seats.meets(h, Seats.forDecision(g, d)));
        p.refreshPrompt(); boolean shown = false;
        for (Component c : p.answers().toArray(new Component[0])) if (c instanceof JButton && ((JButton) c).getText().equals(I18n.t("ui.panel.epicAllot"))) shown = true;
        if (!shown) throw new IllegalStateException("no share-out button");
        p.act(new Action(Action.Type.ALLOT, "" + n[0], "" + n[1], "" + n[2])); clicks++; return;   // (the dialog's OK)
      }
      case EPIC_DICE: {   // the dialog's choices, as its OK sends them
        sit(g, d, h -> Seats.meets(h, Seats.forDecision(g, d)));
        p.refreshPrompt(); boolean shown = false;
        for (Component c : p.answers().toArray(new Component[0])) if (c instanceof JButton && ((JButton) c).getText().equals(I18n.t("ui.panel.epicDice"))) shown = true;
        if (!shown) throw new IllegalStateException("no dice button");
        String[] l = new String[d.max]; for (int i = 0; i < d.max; i++) l[i] = String.valueOf("LCR".charAt(r.nextInt(3)));
        p.act(new Action(Action.Type.ALLOT, l)); clicks++; return;
      }
      case EPIC_KEEP: p.act(new Action(Action.Type.CHOOSE_CARD, d.cards.get(r.nextInt(d.cards.size())).name())); clicks++; return;   // the card chooser (its pictures) sends this
      case SOLO_FLIP: button(p, I18n.t("ui.panel.soloFlip", d.options.get(r.nextInt(d.options.size())))); return;
      case SOLO_KEEP: button(p, I18n.t("ui.panel.po3Keep", I18n.card(d.cards.get(r.nextInt(d.cards.size()))))); return;
      case SOLO_FIRST_STRIKE: {
        Piece pc = g.piece(d.pieces.get(r.nextInt(d.pieces.size())));
        b.selected = null; clickPiece(b, g, pc);
        List<Hex> ts = BoardCanvas.soloFsTargets(g, pc);
        clickHex(b, ts.get(r.nextInt(ts.size()))); return;
      }
      default:
    }
  }
  static int simDice, simDone, simMenus, simSpare;
  /** Team mode: sit in a seat that holds this section (or the Overall Commander, for a seat nobody holds). */
  static void seatFor(Game g, Decision d, String sec) {
    if (team == 0) return;
    Standalone.teamSide = d.side == null ? g.active() : d.side;
    List<Character> c = new ArrayList<>();
    for (char q : Seats.positions(team).toCharArray()) if (Seats.held(team, q).contains(sec)) c.add(q);
    Standalone.teamPos = c.isEmpty() ? 'O' : c.get(new Random(clicks).nextInt(c.size()));
  }
  /** EPIC_SIM ordering through the interface: a click on a piece (a menu answered at random), a general's own Done,
   *  or an Initiative die beside the ordering. */
  static void simOrder(GamePanel p, Game g, Decision d, Random r) {
    BoardCanvas b = p.board;
    List<String> init = new ArrayList<>(); for (String o : d.options) if (o.startsWith("INIT:")) init.add(o.substring(5));
    int k = r.nextInt(6);
    if (k == 0 && !init.isEmpty()) {
      String sec = init.get(r.nextInt(init.size())), nm = I18n.t("epic.short." + sec);
      seatFor(g, d, sec); fixedSeat = true;
      try { button(p, I18n.t(r.nextInt(4) == 0 ? "ui.panel.epicSkipFor" : "ui.panel.epicRollFor", nm)); } finally { fixedSeat = false; }
      simDice++; return;
    }
    List<Epic.Issue> fin = g.epic.finishable(g);
    if ((k == 1 || d.pieces.isEmpty()) && !fin.isEmpty()) {
      Epic.Issue is = fin.get(r.nextInt(fin.size()));
      if (team > 0) { if (is.army) { Standalone.teamSide = d.side; Standalone.teamPos = 'O'; } else seatFor(g, d, Epic.SECS_CODE(is.secs).substring(0, 1)); }
      fixedSeat = true;
      try { button(p, I18n.t("ui.panel.epicDoneCard", BoardCanvas.cardLabel(is))); } finally { fixedSeat = false; }
      simDone++; return;
    }
    List<Piece> ordered = new ArrayList<>(); for (Piece q : g.pieces()) if (!q.gone && q.side == d.side && q.hex != null && (q.ordered || q.detached)) ordered.add(q);
    Piece pc = k == 2 && !ordered.isEmpty() ? ordered.get(r.nextInt(ordered.size())) : d.pieces.isEmpty() ? null : g.piece(d.pieces.get(r.nextInt(d.pieces.size())));
    if (pc == null) { if (!init.isEmpty()) { String sec = init.get(0); seatFor(g, d, sec); fixedSeat = true; try { button(p, I18n.t("ui.panel.epicSkipFor", I18n.t("epic.short." + sec))); } finally { fixedSeat = false; } } return; }
    ClickChoices.Hook.chooser = m -> { simMenus++; m.choose(r.nextInt(m.size())); };
    try { clickPiece(b, g, pc); } finally { ClickChoices.Hook.chooser = null; }
  }
  /** A click on a piece: an attached leader on its own block, otherwise the hex centre. */
  static void clickPiece(BoardCanvas b, Game g, Piece pc) {
    lastPiece = pc; Decision d0 = g.decision(); if (b.selected == null || team == 0) sit(g, d0, h -> Seats.pieceOk(g, d0, pc, h));
    if (pc.hex == null) { GamePanel p = (GamePanel) javax.swing.SwingUtilities.getAncestorOfClass(GamePanel.class, b); button(p, g.decision().kind == Decision.Kind.ORDER ? I18n.t("ui.panel.callReserve", pc.reserve) : I18n.t("ui.panel.enter", I18n.piece(g, pc))); return; }
    Point2D at = b.centre(pc.hex);
    if (pc.isLeader() && g.unitAt(pc.hex) != null) { at = b.leaderSpot(at, g.unitAt(pc.hex)); at = new Point2D.Double(at.getX(), at.getY() - 8); }   // on the leader's block (its upper part)
    click(b, at, pc.hex);
  }
  static void clickHex(BoardCanvas b, Hex h) {
    Game g = b.g(); Decision d = g.decision();
    if (team > 0 && b.selected == null) sit(g, d, x -> Seats.meets(x, Seats.forDecision(g, d)));
    click(b, b.centre(h), h);
  }
  static void click(BoardCanvas b, Point2D boardPt, Hex expect) {
    b.layoutView();
    int x = (int) Math.round(b.ox + boardPt.getX() * b.scale), y = (int) Math.round(b.oy + boardPt.getY() * b.scale);
    Hex h = b.hexAt(new Point(x, y));
    if (!expect.equals(h)) throw new IllegalStateException("click at " + x + "," + y + " lands on " + h + ", not " + expect);
    clicks++;
    b.click(h, new MouseEvent(b, MouseEvent.MOUSE_RELEASED, System.currentTimeMillis(), 0, x, y, 1, false, MouseEvent.BUTTON1));
  }
  /** Click the prompt bar's button whose text starts with this. */
  /** Paint the hand off screen (its card and button places are set while painting). */
  static void paintHand(GamePanel p) {
    int w = Math.max(80, p.hand.getWidth()), h = Math.max(200, p.hand.getHeight());
    if (p.hand.getWidth() == 0) p.hand.setSize(w, h);
    java.awt.image.BufferedImage im = new java.awt.image.BufferedImage(w, h, java.awt.image.BufferedImage.TYPE_INT_ARGB);
    Graphics2D gr = im.createGraphics(); p.hand.paint(gr); gr.dispose();
  }
  /** A click on a card in the hand, at its middle. */
  static void clickCard(GamePanel p, Card c) {
    Game g = p.c.game(); Decision d = g.decision();
    if (team > 0) sit(g, d, h -> Seats.meets(h, Seats.forDecision(g, d)));
    p.selectedCard = null; p.refresh(); paintHand(p);
    int i = p.hand.cards.indexOf(c);
    if (i < 0) throw new IllegalStateException("card not in the hand: " + c);
    Rectangle r = p.hand.rects.get(i); clicks++;
    // a point of this card that no later card covers (cards overlap when the hand is long)
    Point at = null;
    for (int y = r.y + 4; y < r.y + r.height && at == null; y += 6) for (int x = r.x + 4; x < r.x + r.width && at == null; x += 6) if (p.hand.hit(new Point(x, y)) == i) at = new Point(x, y);
    if (at == null) throw new IllegalStateException("card covered: " + c);
    p.hand.press(at, 1);
  }
  static void button(GamePanel p, String text) {
    if (team > 0 && !text.equals(I18n.t("ui.panel.seatReady"))) {
      Game g = p.c.game(); Decision d = g.decision();
      boolean fin = text.startsWith(I18n.t("ui.panel.finishMovement")) || text.startsWith(I18n.t("ui.panel.finishCombat")) || text.startsWith(I18n.t("ui.panel.doneOrdering", "").replaceAll("\\(.*", "").trim());
      sit(g, d, h -> Seats.meets(h, fin ? Seats.toFinish(g, d) : Seats.forDecision(g, d)));
    }
    p.refreshPrompt();
    for (Component c : p.answers().toArray(new Component[0])) if (c instanceof JButton && ((JButton) c).getText().startsWith(text.trim())) { clicks++; ((JButton) c).doClick(); return; }
    StringBuilder sb = new StringBuilder(); for (Component c : p.answers().toArray(new Component[0])) if (c instanceof JButton) sb.append('[').append(((JButton) c).getText()).append(']');
    throw new IllegalStateException("no button '" + text + "' in " + sb);
  }
}
