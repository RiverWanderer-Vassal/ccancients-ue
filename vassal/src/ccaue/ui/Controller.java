// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;
import ccue.engine.Side;

import ccaue.engine.Action;
import ccaue.engine.Decision;
import ccaue.engine.Piece;
import ccaue.engine.Seats;
import ccaue.engine.Game;

/** What the view needs from its host (VASSAL, or the stand-alone window). */
public interface Controller {
  Game game();
  /** Before the panel draws the game: hidden hands' view of this computer's own cards brought up to date. */
  default void beforeRefresh() { }
  /** A battle set out but not started: the options its start will have (for the side bars' opening counts), else null. */
  default java.util.Set<String> setOutOptions() { return null; }
  /** May the local user act for this side? (Solo/hot-seat: both; observers: neither.) */
  boolean canAct(Side s);
  /** The side drawn at the bottom of the screen, whose hand is shown. */
  Side viewSide();
  /** Apply a local action and send it to the other players. Throws IllegalArgumentException if illegal. */
  void act(Action a);
  /** Ask to undo the last step (the host decides whether the opponent must agree). */
  void requestUndo();
  /** Propose an umpire override (the host gets the opponent's agreement when one is present). */
  void requestOverride(Action overrideAction);
  /** Whether this player's request to turn the rules off (Manual) waits for the other player's answer. */
  default boolean manualAsked() { return false; }
  /** Takes that request back (a later yes from the other player is then ignored). */
  default void withdrawManual() { }
  /** Display name of the player on a side, if known. */
  default String playerName(Side s) { return null; }
  /** Offer a change of side (VASSAL: player roster). */
  default void changeSide() { }
  /** The avatar of the player of this side, or null (the computer opponent's badge, beside the army's label on its bar;
   *  from CCN, Mark 17 Nov 2026). */
  default java.awt.image.BufferedImage avatar(Side s) { return null; }
  /** Label for the local player's current side. */
  default String sideLabel() { return I18n.t("ui.browser.side.solo"); }
  /** The game was set out but not started (the scenario tour runs first): deal, set up and start it now. */
  default void startGame() { }
  /** Why Undo is greyed here (the last step was another seat's), or null when this seat may undo it. */
  default String undoHint() { return null; }
  /** Undo and Redo (core UndoRedo, the CCN rules; Mark, 19 Nov 2026): may the last step be undone here now? */
  default boolean canUndo() { Game g = game(); return g != null && g.historySize() > 1 && !g.lastStepRevealed() && !g.stepCorrection(g.historySize() - 1) && undoHint() == null; }
  /** Why not (translated), or null / empty. */
  default String undoWhyNot() { Game g = game(); return g != null && g.lastStepRevealed() ? I18n.t("ui.undo.revealed") : g != null && g.stepCorrection(g.historySize() - 1) ? I18n.t("ui.undo.correction") : undoHint(); }
  default boolean canRedo() { return false; }
  /** Review games: open one (More… › Open a review game…), and whether one is open (nothing can be played). */
  default void openReview() { }
  default boolean reviewing() { return false; }
  /** A log being read (VASSAL's step through a log): the screen only shows it. */
  default boolean replayingLog() { return false; }
  default int redoSteps() { return 0; }
  default void requestRedo() { }
  /** Another player is at this online table (Get the game from… can be used). */
  default boolean online() { return false; }
  /** Get the game from… (#50): replace this copy with another player's (the host's by default). */
  default void getGame() { }
  /** Join a game… (#50): the open games on the server, during a game too (rejoining after a dropped connection). */
  default void joinGame() { }
  /** The Guest Module (#20): it never sets up or starts a game, and never shows Start. */
  default boolean isGuest() { return false; }
  /** Start game may be pressed here (#30: the side that moves first presses it). */
  default boolean mayStart() { return true; }
  /** Who presses Start, for the hover where it is greyed out; null when it may be pressed here. */
  default String startHint() { return null; }
  /** Whether the scenario tour should be shown before this game starts (the tour setting). */
  default boolean tourWanted() { return true; }
  /** Tours before a game are turned off (core standards "Tours on for everyone, off in one click"). */
  default boolean toursOff() { return false; }
  /** "Don't show these in future games" on a tour card: tours off (or back on) from the next game. */
  default void setToursOff(boolean off) { }
  /** The tutorial's Units and Leaders sections: hover cards about the piece alone (UnitStudy), no terrain. */
  default boolean studyPieces() { return false; }
  /** Whether a played card flies to the board (core CardLanding); a lesson keeps its own window still. */
  default boolean landCards() { return true; }
  /** True when the local player controls both sides. */
  default boolean isHotSeat() { return true; }
  /** Watching, not playing (the only case where the battlefield may be turned by hand). */
  default boolean isObserver() { return false; }
  /** Record video (FilmRecorder): this player's recorder for the game in hand, or null where films can't be made. */
  default FilmRecorder recorder() { return null; }
  /** Make the video of what has been recorded (GameFilm, in the background). */
  default void makeVideo() { }
  /** Videos can be made here (ffmpeg is installed). */
  default boolean canMakeVideo() { return false; }
  /** A report on a game can be made here (the Report button; a video in it needs ffmpeg as well). */
  default boolean canReport() { return false; }
  /** Save scenario (core standards; Full module only): may this copy save the battle as a scenario of the player's own? */
  default boolean canSaveScenario() { return false; }
  /** A line of sight thread shared with the other players (Cmd / Ctrl held, LosThread): live only, never logged. */
  default void shareLos(ccaue.engine.Board.Hex from, ccaue.engine.Board.Hex to) { }
  default void saveScenario() { }
  /** Make a video of a whole game from a log or save the player picks. */
  default void videoFromLog() { }
  /** Open the dice service's record of a game in the browser. */
  default void openDiceAudit(String game) { }

  // ---------------------------------------------------------------- Epic team play (see Seats)
  /** The seats the local player holds on a side now ("OLCR": all; "" none). */
  default String seats(Side s) { return canAct(s) ? Seats.ALL : ""; }
  /** The local player's position at a side's table (O, F, L, C, R), or 0 if he has none there. */
  default char position(Side s) { return canAct(s) ? 'O' : 0; }
  /** May the local player answer this decision (through one of his seats)? */
  default boolean canActOn(Decision d) { return d != null && d.side != null && game() != null && Seats.meets(seats(d.side), Seats.forDecision(game(), d)); }
  /** May he end this step (Done ordering, end movement, end battles)? */
  default boolean canFinish(Decision d) { return d != null && d.side != null && game() != null && Seats.meets(seats(d.side), Seats.toFinish(game(), d)); }
  /** May he act on this piece for this decision? */
  default boolean canActPiece(Decision d, Piece p) { return p != null && canActOn(d) && Seats.pieceOk(game(), d, p, seats(d.side)); }
  /** More... > Seats: take an empty seat at one's army's table, or go back to one's own (VASSAL only). */
  default void seats() { }
  /** Online at the Table (core v0.37.0): More... offers the Table window and Ask the CiC instead of Seats. */
  default boolean onlineTable() { return false; }
  default void askCic() { }
  /** May he see this side's hand (the Overall Commander's)? */
  default boolean canSeeHand(Side s) {
    String st = seats(s);
    Game g = game(); if (g != null && g.allies() != null) return st.indexOf('O') >= 0 || st.indexOf('L') >= 0;   // four players: each army's player holds his own hand
    return st.indexOf('O') >= 0;
  }
  /** Manual, the whole table (0.1.92, Mark, 19 Nov 2026): only a commander-in-chief (whoever sees the army's hand)
   *  switches it on or off; while every army is in Manual, anyone seated at the table makes the corrections. */
  default boolean commandsAny() { for (Side s : Side.values()) if (canAct(s) && canSeeHand(s)) return true; return false; }
  default boolean atTable() { for (Side s : Side.values()) if (canAct(s)) return true; return false; }
  /** May he correct this army's pieces by hand? Its own players while it is in Manual; anyone seated while the table is. */
  default boolean canCorrect(Side s) { Game g = game(); return g != null && g.manual(s) && (canAct(s) || g.allManual() && atTable()); }
  /** Game over and what next (core standards): restart this battle, the same sides or swapped (asking any other player
   *  first); whether it can be done here; the game-over window again; and a hook after each refresh. */
  default void restartGame(boolean swap) { }
  default boolean canRestart() { return false; }
  default void showGameOver() { }
  /** The players in their seats at the table, this one included: seat choice ("Top", "Top Left"…) to player name. */
  default java.util.Map<String, String> seatHolders() { return java.util.Collections.emptyMap(); }
  /** The map's photo button: the file a photo now would be (null: none to take), and taking it. */
  default java.io.File photoFile() { return null; }
  default void takePhoto() { }
  /** The map's video button, at the end of the game: the whole game into the game's folder. */
  default void videoOfGame() { }
  default void afterRefresh() { }
  /** Player clocks (core v0.17.0 PlayerClocks, standards "Player clocks"; online games from their start): this side's
   *  time as h:mm:ss, or null when the game has no clocks; whether they are paused; Pause / Resume for the table. */
  default String clockText(Side s) { return null; }
  default boolean clocksPaused() { return false; }
  default String clocksPausedBy() { return null; }
  default void toggleClocks() { }
  /** Each second while the clocks show: hold them while the battlefield shows dice or moves. */
  default void afterClockTick() { }
  /** The computer player's step bar (core BotStepBar: Pause, Next move, Auto, speed), or null with no computer player. */
  default ccue.ui.BotStepBar.Host botSteps() { return null; }
}
