// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.vassal;

import ccaue.engine.Action;
import ccaue.engine.Game;
import ccaue.engine.HiddenHands;
import ccaue.engine.Scenario;
import ccue.engine.Fair;
import ccue.engine.Hands;
import ccue.engine.Side;
import ccue.table.Identity;
import ccue.vassal.AccountIdentity;
import ccue.vassal.HandService;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import javax.swing.SwingUtilities;

/**
 * This computer's part in hidden hands (engine: ccaue.engine.HiddenHands; cc-ue-core docs/fair-play.md rule 13; ported
 * from Neptune UE's HiddenPlay 0.0.14, itself from CCN UE's, ccnapoleonics-ue PR 262). The
 * fair play service deals each Command card locked to its seat; this class holds the seat's key, opens this player's
 * own cards (kept in memory only, never in a save or log), asks the service for what an action needs (a deal, a card a
 * rule shows, cards back for a reshuffle), and at the end of the game asks for every card to be published so replays,
 * films and reports show them.
 *
 * <p>The seat's key comes from the player's table identity ({@link AccountIdentity}: the account's when signed in with
 * Discord, so the same on every computer; else this computer's own), never from Vassal's password. Every network call is
 * made off the event thread.
 */
final class HiddenPlay {
  private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(HiddenPlay.class);
  /** What this class needs of the module (a harness plays two of these against the real service: HiddenServiceCheck). */
  interface Host {
    Game game();
    /** The identities this player may hold a seat with, the current one first. */
    List<Identity> identities();
    void busy(boolean on);
    void flash(String s);
    /** Something the player must see (a window of its own). */
    void warn(String s);
    /** The same, with a line for both players in the chat and the log. */
    default void warn(String s, String line) { warn(s); }
    /** This player's name, for such a line. */
    default String me() { return ""; }
    /** The service gives this seat only to a signed-in player: offers to sign in, then runs once this player has. */
    default void signIn(Runnable then) { }
    void refresh();
    /** This computer's side now (the roster), or null. */
    default Side mySide() { return null; }
    /** Applies an action here and sends it to everyone. */
    void act(Action a);
    /** Four armies (HiddenHands.ARMIES): the armies whose seats this computer holds, and the one whose hand it shows now. */
    default List<String> myArmies() { return Collections.emptyList(); }
    default String armyShown() { return null; }
  }
  private final Host m;
  HiddenPlay(Host m) { this.m = m; }
  /** The module as the host. */
  static Host of(CCAUEModule m) {
    return new Host() {
      @Override public Game game() { return m.game; }
      @Override public List<Identity> identities() {
        AccountIdentity ai = AccountIdentity.get(); List<Identity> ids = new ArrayList<>(); ids.add(ai.current());
        if (ai.current() != ai.local()) ids.add(ai.local()); else if (ai.account() != null) ids.add(ai.account());
        return ids;
      }
      @Override public void busy(boolean on) { m.serviceBusy = on; }
      @Override public void flash(String s) { m.panelFlash(s); }
      @Override public void warn(String s) {
        m.panelFlash(s);
        ccue.vassal.HandWarning.window(m.holder, ccaue.ui.I18n.t("ui.browser.hiddenHands"), s);
      }
      @Override public void warn(String s, String line) { ccue.vassal.HandWarning.line(line); warn(s); }
      @Override public String me() { return CCAUEModule.localName(); }
      @Override public void signIn(Runnable then) { ccue.vassal.FairPlaySignIn.offer(m.holder, ccaue.ui.I18n::t, then, null); }
      @Override public void refresh() { if (m.panel != null) m.panel.refresh(); }
      @Override public Side mySide() { return m.handSide(); }
      @Override public void act(Action a) { m.actLocal(a); }
      @Override public List<String> myArmies() { return m.handArmies(); }
      @Override public String armyShown() { return m.armyShown(); }
    };
  }

  /** The game, seat and key this computer holds now. */
  private String gid; private Side side; private volatile Hands.SeatKey key;
  /** Four armies (HiddenHands.ARMIES): the army seats this computer holds, and each one's key in each service game
   *  ("game|seat": every army claims its seat in both decks' games, so it may ask either; its cards come from its own side's). */
  private List<String> armies = Collections.emptyList(); private final Map<String, Hands.SeatKey> armyKeys = new ConcurrentHashMap<>();
  private volatile boolean armyClaiming;
  /** This player's cards opened so far (and every card once published): k to {card, salt}. Memory only. */
  private final Map<Integer, String[]> open = new ConcurrentHashMap<>();
  private volatile boolean published, claiming, leaving, fetching, finishing, reseating;
  /** Why the seat could not be claimed (another computer has it), or null. */
  volatile String claimRefused;
  /** When the seat may be claimed again after the dice site was busy or out of reach (core ClaimRetry, v0.247.0): a busy
   *  answer is not a refusal, so the hand shows a few seconds later without the player doing anything. One per game. */
  volatile ccue.vassal.ClaimRetry retry = new ccue.vassal.ClaimRetry();
  /** The one refresh waiting for the end of a busy wait, or null. */
  private javax.swing.Timer retryTimer;
  /** Ask again after a busy answer (event thread): one refresh when the wait ends. */
  private void retryLater(String game) {
    long ms = retry.tryAgainLater();
    LOG.info("CCAUE: hidden hands: dice site busy, claim asked again in " + ms + " ms");
    if (retryTimer != null) retryTimer.stop();
    retryTimer = new javax.swing.Timer((int) ms + 50, e -> { retryTimer = null; if (game.equals(gid)) refresh(); });
    retryTimer.setRepeats(false); retryTimer.start();
  }
  /** The seat is refused until this player signs in with Discord (docs/fair-play.md rule 14). */
  private static final String SIGN_IN = "sign in";
  /** Whether this computer was signed in when the seat was refused: a sign-in since then claims it again. */
  private volatile boolean refusedSignedIn;
  /** Refused for want of a sign-in: offered (once), and the seat claimed again when it is done. */
  private void signInFirst(String game) {
    m.flash(ccaue.ui.I18n.t("ui.hidden.signIn"));
    m.signIn(() -> { if (game.equals(gid)) { claimRefused = null; refresh(); } });
  }
  /** The deals this game never used, as last seen (-1: the game has just come up), and whether the deck was found wrong. */
  private int unusedSeen = -1; private boolean deckTold;
  /** A card was asked for and never dealt since this was last looked at: both players see it (Mark, 31 Dec 2026; the
   *  battle log has the line). */
  private void unusedLook(Game g) {
    int n = g.hiddenUnused(); boolean more = unusedSeen >= 0 && n > unusedSeen; unusedSeen = n;
    if (more && !seatless()) SwingUtilities.invokeLater(() -> m.warn(ccaue.ui.I18n.t("ui.hidden.early")));
  }

  // ---------------------------------------------------------------- start

  /** Whether a new game with these options would use hidden hands: two sides, the service, not against the computer,
   *  not switched off for a casual game, and a format the engine supports. */
  static boolean wanted(Scenario sc, Set<String> options, boolean sides) {
    if (!OFFERED) return false;
    if (!sides || options.contains(NO_OPTION)) return false;
    for (String o : options) if (o.startsWith("AI:") || o.equals("SOLO")) return false;
    try {
      Set<String> o = new TreeSet<>(options); o.removeIf(x -> x.startsWith("DICE:") || x.equals(HiddenHands.OPTION)); o.add(HiddenHands.RULES); o.add(HiddenHands.MORE); o.add(HiddenHands.DAYS); if (o.contains(ccaue.engine.Allies.OPTION)) o.add(HiddenHands.ARMIES);   // card rules registered with the game; the four-army game as its own seats
      Game probe = new Game(sc); probe.start(o);
      return HiddenHands.supported(probe);
    } catch (RuntimeException e) { return false; }
  }
  /** Whether hidden hands are offered (the browser's tick box, ticked) and used: on for new games between two players
   *  (Mark, 31 Dec 2026: "hidden hands - implement it please, can we use the bot to test it ?"; on after the bot test, as
   *  CCN UE 0.1.538). {@code -Dccaue.hiddenHands=false} turns them off. */
  static final boolean OFFERED = !"false".equals(System.getProperty("ccaue.hiddenHands"));
  /** The start option a player ticks off for a casual game (Mark, 22 Nov 2026: on by default with the service's dice). */
  static final String NO_OPTION = "NO_HIDDEN_HANDS";

  /** Registers a new game for hidden hands (blocks: call off the event thread): its deck and the two seats. A four-army
   *  game (HiddenHands.ARMIES; pile2: the second service game, made with DiceService.newGame) registers each side's deck
   *  as a game of its own, the second tied to the first, with the four army seats in each (army: the side), so any army
   *  may ask either game; each side's cards are dealt only to its own armies. */
  static void register(String gid, Scenario sc, Set<String> options, String pile2) throws Exception {
    if (pile2 == null) { register(gid, sc, options); return; }
    List<HandService.Seat> seats = new ArrayList<>();
    for (Side s : Side.values()) for (String army : ccaue.engine.Allies.armies(sc, s)) seats.add(new HandService.Seat(army, s.name(), false));
    List<String> deck = HiddenHands.deckOf(sc, options);
    String st1 = HandService.newStarter(), st2 = HandService.newStarter();
    HandService.Registered r1 = HandService.register(gid, deck, seats, st1, null, true, null);
    HandService.Registered r2 = HandService.register(pile2, deck, seats, st2, gid, r1.rolls, null);
    if (r1.rolls && r2.rolls) TIED.add(gid);
    STARTERS.put(gid, st1); STARTERS.put(pile2, st2);
  }
  /** Registers a new game for hidden hands (blocks: call off the event thread): its deck and the two seats. */
  static void register(String gid, Scenario sc, Set<String> options) throws Exception {
    String starter = HandService.newStarter();
    List<HandService.Seat> seats = new ArrayList<>();
    for (Side s : Side.values()) seats.add(new HandService.Seat(Game.hiddenSeat(s), s.name(), false));
    Hands.Rules rules = options.contains(HiddenHands.RULES) ? HiddenHands.cardRules(sc, options) : null;
    HandService.Registered r = HandService.register(gid, HiddenHands.deckOf(sc, options), seats, starter, null, true, rules);   // throws when the card rules do not check out: no hidden hands then
    if (r.rolls) TIED.add(gid);
    if (rules != null) START_CARDS.put(gid, HiddenHands.rulesText(r.faceUp, r.sig) + "\n" + faceUpText(r.faceUp));
    STARTERS.put(gid, starter);
  }
  private static String faceUpText(List<Hands.FaceUp> up) { StringBuilder b = new StringBuilder(); for (Hands.FaceUp f : up) { if (b.length() > 0) b.append('\n'); b.append(HiddenHands.revealText(f.k, f.card, f.salt)); } return b.toString(); }
  /** A game just registered here with card rules: its START action's record of them (the rules, then each start card). */
  private static final Map<String, String> START_CARDS = new ConcurrentHashMap<>();
  /** The START action of a game just registered here, with its card rules and start cards (HiddenHands.RULES). */
  static Action withStartCards(String gid, Action start) {
    String t = START_CARDS.get(gid); if (t == null) return start;
    String[] l = t.split("\n"); start.withDeal(l[0]); for (int i = 1; i < l.length; i++) if (!l[i].isEmpty()) start.withReveal(l[i]);
    return start;
  }
  private static final Set<String> TIED = ConcurrentHashMap.newKeySet();
  /** Whether the service ties the cards of a game just registered here to the dice: the start option to add then. */
  static boolean tied(String gid) { return TIED.contains(gid); }
  /** The token of the computer that starts a game, until it is dealt (memory only). */
  private static final Map<String, String> STARTERS = new ConcurrentHashMap<>();
  /** This player's seat of a game just registered, claimed before it is dealt (blocks: off the event thread), so nobody
   *  gets to their hand first. Throws when the service refuses. */
  Hands.SeatKey claimNew(String gid, Side me) throws Exception {
    Hands.SeatKey sk = keyOf(m.identities().get(0), Fair.SERVICE_MODULE, gid); HandService.Claim c = HandService.claim(gid, Game.hiddenSeat(me), sk);
    if (!Hands.claimSigned(Fair.SERVICE_MODULE, gid, c.seat, c.pub, c.sig)) throw new IllegalStateException("the service's answer does not check out");
    return sk;
  }
  /** The new game's key taken over before its opening is dealt (event thread). */
  void starting(String game, Side me, Hands.SeatKey got) { switchTo(game, me); key = got; }
  /** Another game on this computer: nothing of the last one is kept. */
  private void switchTo(String game, Side me) {
    gid = game; side = me; key = null; open.clear(); armies = Collections.emptyList(); armyKeys.clear(); unusedSeen = -1; deckTold = false; published = false; claimRefused = null; retry = new ccue.vassal.ClaimRetry(); if (retryTimer != null) { retryTimer.stop(); retryTimer = null; } lastDeal = 0; watcher = new ccue.vassal.HandWatch(); lastWatch = 0; watchedAt = -1;
  }

  // ---------------------------------------------------------------- the game shown

  /** Called whenever the game shown changes or this player's side does: installs this computer's view, and claims
   *  the seat (once) and fetches its cards in the background. */
  private boolean seatless() { return side == null; }
  void attach(Game g, Side me) {
    if (g == null || !g.hiddenHands()) return;
    String id = g.hiddenGame();
    if (id.equals(gid) && me != side && side != null && key != null && !published && g.phase() != Game.Phase.OVER) {   // this computer no longer holds that hand (the Table's CiC handed the cards over, or the seat changed): the seat is given up for the new holder (0.1.416)
      final String game0 = gid; final Side was = side; final Hands.SeatKey sk = key;
      new Thread(() -> { try { HandService.release(game0, Game.hiddenSeat(was), sk); } catch (Exception e) { LOG.info("CCAUE: hidden hands: seat not given up (" + e + ")"); } }, "ccaue-hands-release").start();
    }
    if (!id.equals(gid) || me != side) switchTo(id, me);
    if (g.hiddenArmies()) { attachArmies(g); return; }
    g.hiddenView(this::opener, me, published);
    if (SIGN_IN.equals(claimRefused) && !refusedSignedIn && ccue.vassal.AccountIdentity.get().signedIn()) claimRefused = null;
    if (me != null && key == null && !claiming && !leaving && claimRefused == null && retry.due()) claim(g.hiddenModule(), id, me);
    unusedLook(g); watch(g);
    if (!published && g.hiddenPublished()) {   // the other computer recorded every card: they are in the game itself
      for (Map.Entry<Integer, String[]> e : g.hiddenShown().entrySet()) open.put(e.getKey(), e.getValue());
      published = true; g.hiddenView(this::opener, me, true);
    }
    if (!published && g.phase() == Game.Phase.OVER && !finishing && System.currentTimeMillis() - finishTried >= FINISH_MS) finish(id, me);
  }
  /** The four-army game: this computer's army seats claimed in both decks' games, its cards opened, and at the end every
   *  card published (as attach). The service's record is not watched here (HandWatch follows one seat of one game). */
  private void attachArmies(Game g) {
    List<String> mine = new ArrayList<>(m.myArmies());
    if (!mine.equals(armies)) { armies = mine; open.clear(); }
    g.hiddenViewSeat(this::opener, m.armyShown(), published);
    if (!armies.isEmpty() && !armyClaiming && claimRefused == null && retry.due()) {
      List<String[]> need = new ArrayList<>();
      for (String game : g.hiddenGames()) for (String seat : armies) if (!armyKeys.containsKey(game + "|" + seat)) need.add(new String[] { game, seat });
      if (!need.isEmpty()) claimArmies(g.hiddenModule(), need);
    }
    unusedLook(g);
    if (!published && g.hiddenPublished()) {
      for (Map.Entry<Integer, String[]> e : g.hiddenShown().entrySet()) open.put(e.getKey(), e.getValue());
      published = true; g.hiddenViewSeat(this::opener, m.armyShown(), true);
    }
    if (!published && g.phase() == Game.Phase.OVER && !finishing && System.currentTimeMillis() - finishTried >= FINISH_MS) finishArmies(g);
  }
  private void claimArmies(String module, List<String[]> need) {
    armyClaiming = true; final String game0 = gid;
    new Thread(() -> {
      String refused = null; boolean busy = false; Map<String, Hands.SeatKey> got = new HashMap<>(); Map<String, List<Hands.Slot>> held = new HashMap<>();
      outer:
      for (String[] gs : need) {
        for (Identity id : m.identities()) {
          Hands.SeatKey sk = keyOf(id, module, gs[0]);
          try {
            HandService.Claim c = HandService.claim(gs[0], gs[1], sk);
            if (!Hands.claimSigned(module, gs[0], c.seat, c.pub, c.sig)) { refused = "the service's answer does not check out"; continue; }
            got.put(gs[0] + "|" + gs[1], sk); held.put(gs[0] + "|" + gs[1], c.held); refused = null; break;
          } catch (Exception e) {   // busy or out of reach (429, 5xx, no answer): stop the whole claim, no other identity, no refusal
            ccue.vassal.ClaimRetry.Kind kd = ccue.vassal.ClaimRetry.of(e);
            if (kd == ccue.vassal.ClaimRetry.Kind.TRY_AGAIN) { refused = null; busy = true; LOG.info("CCAUE: hidden hands: claim not made now (" + e + ")"); break outer; }
            refused = kd == ccue.vassal.ClaimRetry.Kind.SIGN_IN ? SIGN_IN : kd == ccue.vassal.ClaimRetry.Kind.TAKEN ? "taken" : e.getMessage();
          }
        }
        if (refused != null) break;
      }
      final String why = refused; final boolean wait = busy;
      SwingUtilities.invokeLater(() -> {
        armyClaiming = false;
        if (!game0.equals(gid)) return;
        armyKeys.putAll(got);
        if (wait) retryLater(game0); else retry.answered();
        Game g = m.game();
        for (Map.Entry<String, List<Hands.Slot>> e : held.entrySet()) { String[] gs = e.getKey().split("\\|", 2); openHeldArmy(g, gs[0], gs[1], e.getValue()); }
        if (why != null) { claimRefused = why; if (SIGN_IN.equals(why)) { refusedSignedIn = ccue.vassal.AccountIdentity.get().signedIn(); signInFirst(game0); } else m.flash(ccaue.ui.I18n.t("ui.hidden.claimRefused")); }
        refresh();
      });
    }, "ccaue-hands-claim").start();
  }
  /** The pile (0: the game's own deck, 1: the top side's) of a service game of this four-army game. */
  private static int pileOf(Game g, String game) { List<String> l = g == null ? Collections.<String>emptyList() : g.hiddenGames(); int i = l.indexOf(game); return Math.max(0, i); }
  private void openHeldArmy(Game g, String game, String seat, List<Hands.Slot> held) {
    Hands.SeatKey sk = armyKeys.get(game + "|" + seat); if (sk == null || g == null) return;
    int p = pileOf(g, game);
    for (Hands.Slot s : held) { int k = p * HiddenHands.PILE_SIZE + s.k; if (s.locked != null && !open.containsKey(k)) {
      try { Hands.Card c = Hands.unlock(sk, s, Hands.context(Fair.SERVICE_MODULE, game, s.k, seat)); open.put(k, new String[] { c.card, c.salt }); }
      catch (java.security.GeneralSecurityException e) { LOG.warn("CCAUE: hidden hands: held card " + s.k + " does not open"); }
    } }
  }
  private void fetchHeldArmy(String game, String seat) {
    if (fetching) return;
    fetching = true; final String game0 = gid;
    new Thread(() -> {
      List<Hands.Slot> h = null; try { h = HandService.held(game, seat); } catch (Exception e) { LOG.info("CCAUE: hidden hands: cards not fetched (" + e + ")"); }
      final List<Hands.Slot> got = h;
      SwingUtilities.invokeLater(() -> { fetching = false; if (got != null && game0.equals(gid)) { openHeldArmy(m.game(), game, seat, got); refresh(); } });
    }, "ccaue-hands-held").start();
  }
  /** The four-army game over: each of this computer's seats votes in both games; once every card is published, it is
   *  recorded in the game (numbers as the game has them: pile * PILE_SIZE + the service's). */
  private void finishArmies(Game g) {
    finishing = true; finishTried = System.currentTimeMillis();
    final List<String> games = g.hiddenGames(); final List<String> mine = new ArrayList<>(armies); final Map<String, Hands.SeatKey> ks = new HashMap<>(armyKeys); final String game0 = gid;
    new Thread(() -> {
      Map<Integer, String[]> all = new TreeMap<>(); boolean every = true;
      try {
        for (int p = 0; p < games.size(); p++) {
          String game = games.get(p); boolean done = false;
          for (String seat : mine) { Hands.SeatKey sk = ks.get(game + "|" + seat); if (sk != null) done |= HandService.finish(game, seat, sk); }
          if (!done && mine.isEmpty()) done = HandService.record(game).matches("(?s).*\"finished\":\"[^\"]+\".*");
          if (!done) { every = false; continue; }
          for (Hands.Card c : HandService.published(game)) all.put(p * HiddenHands.PILE_SIZE + c.k, new String[] { c.card, c.salt });
        }
      } catch (Exception e) { every = false; LOG.info("CCAUE: hidden hands: not published yet (" + e + ")"); }
      final boolean ok = every && !all.isEmpty();
      SwingUtilities.invokeLater(() -> {
        finishing = false;
        if (!ok || !game0.equals(gid)) return;
        open.putAll(all); published = true;
        Game gg = m.game(); if (gg == null) return;
        gg.hiddenViewSeat(this::opener, m.armyShown(), true);
        if (gg.hiddenHands() && !gg.hiddenPublished()) {
          try { m.act(new Action(Action.Type.NOTE, HiddenHands.PUBLISH, (side != null ? side : Side.values()[0]).name(), HiddenHands.publishText(all))); }
          catch (RuntimeException ex) { LOG.info("CCAUE: hidden hands: published cards not recorded (" + ex + ")"); }
        }
        refresh();
      });
    }, "ccaue-hands-finish").start();
  }
  /** Who this computer is to a four-army game's service game: one of its seats with its key there. */
  private HandService.Caller armyCaller(String game, String seat) {
    Hands.SeatKey sk = seat == null ? null : armyKeys.get(game + "|" + seat);
    if (sk != null) return HandService.Caller.seat(seat, sk);
    for (String a : armies) { sk = armyKeys.get(game + "|" + a); if (sk != null) return HandService.Caller.seat(a, sk); }
    throw new IllegalStateException(claimRefused != null ? "this computer holds no hand in this game" : "this computer's hand is not claimed yet");
  }

  /** Before this player changes seat by their own choice (another side, or to watch): run what it returns afterwards, and
   *  the seat they left is given up, for the next signed-in player who takes it (Mark, 31 Dec 2026: "that's ok"). */
  Runnable leaving() {
    final String game = gid; final Side was = side; final Hands.SeatKey sk = key;
    if (game == null || was == null || sk == null || published) return () -> { };
    return () -> {
      Game g = m.game();
      if (m.mySide() == was || g == null || !g.hiddenHands() || !game.equals(g.hiddenGame()) || g.phase() == Game.Phase.OVER) return;
      leaving = true;
      new Thread(() -> {
        try { HandService.release(game, Game.hiddenSeat(was), sk); } catch (Exception e) { LOG.info("CCAUE: hidden hands: seat not given up (" + e + ")"); }
        SwingUtilities.invokeLater(() -> { leaving = false; refresh(); });
      }, "ccaue-hands-leave").start();
    };
  }
  /** This computer's card k, opened with the seat's key (or published), or null. */
  String[] opener(int k) {
    String[] o = open.get(k);
    if (o != null) return o;
    Game g = m.game(); Hands.SeatKey sk = key;
    if (g != null && g.hiddenArmies()) {   // four armies: a card of one of this computer's army seats
      String seat = g.hiddenOwner(k), game = g.hiddenGameOf(k);
      if (seat == null || !armies.contains(seat)) return null;
      Hands.SeatKey ak = armyKeys.get(game + "|" + seat); Hands.Slot s = g.hiddenSlot(k);
      if (ak == null || s == null) return null;
      if (s.locked == null) { fetchHeldArmy(game, seat); return null; }   // dealt before the seat was claimed, or handed on by the partner: the service sends it now
      try {
        Hands.Card c = Hands.unlock(ak, new Hands.Slot(HiddenHands.serviceNumber(k), s.fp, s.locked), Hands.context(g.hiddenModule(), game, HiddenHands.serviceNumber(k), seat));
        o = new String[] { c.card, c.salt }; open.put(k, o); return o;
      } catch (java.security.GeneralSecurityException e) { LOG.warn("CCAUE: hidden hands: card " + k + " does not open: " + e.getMessage()); return null; }
    }
    Side now = m.mySide();
    if (now != null && now != side && g != null && !reseating) {   // the seat was taken since the last refresh (Vassal's own Choose side when joining a room, or a seat changed): take it up, claim and refresh (Medieval's two-copy test, 31 Dec 2026)
      reseating = true; SwingUtilities.invokeLater(() -> { reseating = false; Game gg = m.game(); if (gg != null) { attach(gg, m.mySide()); m.refresh(); } });
      return null;
    }
    if (g == null || sk == null || !g.hiddenHands() || side == null || !Game.hiddenSeat(side).equals(g.hiddenOwner(k))) return null;
    Hands.Slot s = g.hiddenSlot(k);
    if (s == null) return null;
    if (s.locked == null) { fetchHeld(); return null; }   // dealt before this seat was claimed: the service sends it now
    try {
      Hands.Card c = Hands.unlock(sk, s, Hands.context(g.hiddenModule(), gid, k, Game.hiddenSeat(side)));
      o = new String[] { c.card, c.salt }; open.put(k, o); return o;
    } catch (java.security.GeneralSecurityException e) { LOG.warn("CCAUE: hidden hands: card " + k + " does not open: " + e.getMessage()); return null; }
  }

  private static Hands.SeatKey keyOf(Identity id, String module, String game) { return Hands.seatKey(id.secret(Hands.VERSION), module, game); }

  private void claim(String module, String game, Side me) {
    claiming = true;
    new Thread(() -> {
      String refused = null; boolean busy = false; Hands.SeatKey got = null; List<Hands.Slot> held = Collections.emptyList();
      List<Identity> ids = m.identities();
      outer:
      for (Identity id : ids) {   // the identity the seat was claimed with (signing in mid-game changes the current one)
        Hands.SeatKey sk = keyOf(id, module, game);
        try {
          HandService.Claim c = HandService.claim(game, Game.hiddenSeat(me), sk);
          if (!Hands.claimSigned(module, game, c.seat, c.pub, c.sig)) { refused = "the service's answer does not check out"; continue; }
          got = sk; held = c.held; refused = null; break;
        } catch (Exception e) {   // busy or out of reach (429, 5xx, no answer): stop, no other identity, no refusal
          ccue.vassal.ClaimRetry.Kind kd = ccue.vassal.ClaimRetry.of(e);
          if (kd == ccue.vassal.ClaimRetry.Kind.TRY_AGAIN) { refused = null; busy = true; LOG.info("CCAUE: hidden hands: claim not made now (" + e + ")"); break outer; }
          refused = kd == ccue.vassal.ClaimRetry.Kind.SIGN_IN ? SIGN_IN : kd == ccue.vassal.ClaimRetry.Kind.TAKEN ? "taken" : e.getMessage();
        }
      }
      final Hands.SeatKey k = got; final List<Hands.Slot> h = held; final String why = refused; final boolean wait = busy;
      SwingUtilities.invokeLater(() -> {
        claiming = false;
        if (!game.equals(gid) || me != side) return;
        if (wait) { retryLater(game); return; }
        retry.answered();
        if (k == null) { if (why != null) { claimRefused = why; if (SIGN_IN.equals(why)) { refusedSignedIn = ccue.vassal.AccountIdentity.get().signedIn(); signInFirst(game); } else m.flash(ccaue.ui.I18n.t("ui.hidden.claimRefused")); } return; }
        key = k; openHeld(h); refresh();
      });
    }, "ccaue-hands-claim").start();
  }
  private void openHeld(List<Hands.Slot> held) {
    Hands.SeatKey sk = key; if (sk == null) return;
    for (Hands.Slot s : held) if (s.locked != null && !open.containsKey(s.k)) {
      try { Hands.Card c = Hands.unlock(sk, s, Hands.context(Fair.SERVICE_MODULE, gid, s.k, Game.hiddenSeat(side))); open.put(s.k, new String[] { c.card, c.salt }); }
      catch (java.security.GeneralSecurityException e) { LOG.warn("CCAUE: hidden hands: held card " + s.k + " does not open"); }
    }
  }
  private void fetchHeld() {
    if (fetching || key == null) return;
    fetching = true; final String game = gid; final Side me = side;
    new Thread(() -> {
      List<Hands.Slot> h = null; try { h = HandService.held(game, Game.hiddenSeat(me)); } catch (Exception e) { LOG.info("CCAUE: hidden hands: cards not fetched (" + e + ")"); }
      final List<Hands.Slot> got = h;
      SwingUtilities.invokeLater(() -> { fetching = false; if (got != null && game.equals(gid) && me == side) { openHeld(got); refresh(); } });
    }, "ccaue-hands-held").start();
  }
  /** The game is over: this seat votes to publish every card; once both have, every card is shown here too. */
  /** The last time this computer asked for the game's cards to be published, and how often it asks again until they are
   *  (the other computer may not have ended the game yet, or both votes came at once and the service kept one). */
  private volatile long finishTried; static long FINISH_MS = 15_000;
  private void finish(String game, Side me) {
    finishing = true; finishTried = System.currentTimeMillis(); final Hands.SeatKey sk = key;
    new Thread(() -> {
      List<Hands.Card> all = null;
      try {
        // every card only once the service says the game is over: its record shows the cards already shown during the game
        // too, so a list fetched before then is not the whole game (CCA 0.1.321; core HandService.published says otherwise)
        boolean done = me != null && sk != null ? HandService.finish(game, Game.hiddenSeat(me), sk) : HandService.record(game).matches("(?s).*\"finished\":\"[^\"]+\".*");
        if (done) all = HandService.published(game);
      } catch (Exception e) { LOG.info("CCAUE: hidden hands: not published yet (" + e + ")"); }
      final List<Hands.Card> got = all;
      SwingUtilities.invokeLater(() -> {
        finishing = false;
        if (got == null || got.isEmpty() || !game.equals(gid)) return;
        Map<Integer, String[]> pubd = new TreeMap<>();
        for (Hands.Card c : got) { open.put(c.k, new String[] { c.card, c.salt }); pubd.put(c.k, new String[] { c.card, c.salt }); }
        published = true; if (m.game() != null) m.game().hiddenView(this::opener, side, true);
        // every card recorded in the game itself (checked against the deal on both computers): saves, logs, films and
        // reports of the finished game then show them without asking the service (as CCN UE)
        Game g = m.game();
        if (g != null && g.hiddenHands() && !g.hiddenPublished()) {
          Side by = me != null ? me : Side.values()[0];
          try { m.act(new Action(Action.Type.NOTE, HiddenHands.PUBLISH, by.name(), HiddenHands.publishText(pubd))); }
          catch (RuntimeException ex) { LOG.info("CCAUE: hidden hands: published cards not recorded (" + ex + ")"); }
        }
        refresh();
      });
    }, "ccaue-hands-finish").start();
  }
  /** Every card of a game, once published (blocks: off the event thread): for replays, films and reports of other games. */
  static Map<Integer, String[]> publishedCards(String game) {
    Map<Integer, String[]> out = new HashMap<>();
    try { for (Hands.Card c : HandService.published(game)) out.put(c.k, new String[] { c.card, c.salt }); } catch (Exception e) { }
    return out;
  }
  private void refresh() { m.refresh(); }

  // ---------------------------------------------------------------- an action that needs the service

  /** True when this computer's own action needs the service: it is asked in the background, the action is completed,
   *  and then retried. fail gets anything the service refused. */
  boolean resolve(Game g, String game, Action a, HiddenHands.Need n, Runnable retry, Consumer<Exception> fail) {
    if (n instanceof HiddenHands.NeedReveal && HiddenHands.revealOwn(g, a, (HiddenHands.NeedReveal) n)) { SwingUtilities.invokeLater(retry); return true; }
    if (game == null) { fail.accept(new IllegalStateException("no game id")); return false; }
    if (!game.equals(gid)) { fail.accept(new IllegalStateException("another game is on this computer")); return false; }   // (a new game's was taken over before its start: starting)
    final boolean proof = g.hiddenHands() ? g.hiddenProof() : a.args.contains(HiddenHands.PROOF);
    final int next = g.hiddenLastDeal() + 1; final String hash = Fair.actionHash(a.core());
    m.busy(true); m.flash(ccaue.ui.I18n.t("ui.module.serviceWaiting"));
    new Thread(() -> {
      Exception err = null;
      try {
        final boolean four = g.hiddenArmies() || a.args.contains(HiddenHands.ARMIES);
        if (n instanceof HiddenHands.NeedDeal && four) {   // four armies: dealt to the army's seat from its side's deck's game
          HiddenHands.NeedDeal nd = (HiddenHands.NeedDeal) n;
          String st = nd.place.equals(Hands.OPENING) ? STARTERS.get(nd.game) : null;
          HandService.Deal d = HandService.deal(nd.game, nd.place, hash, nd.seat, nd.count, nd.used, nd.back, nd.rolls, -1, st != null ? HandService.Caller.starter(st) : armyCaller(nd.game, null));
          a.withDeal(HiddenHands.dealText(d.d, d.seat, d.cards, d.sig));
          if (armies.contains(nd.seat)) SwingUtilities.invokeLater(() -> openHeldArmy(m.game(), nd.game, nd.seat, d.cards));
        } else if (n instanceof HiddenHands.NeedPass) {   // four armies, the trade: the card handed on to the partner by the service
          HiddenHands.NeedPass np = (HiddenHands.NeedPass) n;
          HandService.Pass pp = HandService.pass(np.game, HiddenHands.serviceNumber(np.k), np.to, hash, armyCaller(np.game, np.from));
          a.withDeal(HiddenHands.passText(pp.to, new Hands.Slot(pp.k, pp.fp, null), pp.sig));
        } else if (n instanceof HiddenHands.NeedPutBack) {   // JD31 (DAYS): this player's random card back into the deck unseen
          HiddenHands.NeedPutBack np = (HiddenHands.NeedPutBack) n;
          String sig = HandService.putBack(game, HiddenHands.serviceNumber(np.k), hash, me(true));
          a.withDeal(HiddenHands.putBackText(np.seat, HiddenHands.serviceNumber(np.k), sig));
        } else if (n instanceof HiddenHands.NeedDeal && ((HiddenHands.NeedDeal) n).choice >= 0) {   // JD31 (DAYS): the rule's card from the deck, shown at once
          HiddenHands.NeedDeal nd = (HiddenHands.NeedDeal) n; final ccue.vassal.HandWatch w = watcher;
          HandService.Deal d = HandService.choice(game, nd.choice, nd.place, hash, nd.used, nd.back, nd.rolls, w.since(), me(true));
          lastDeal = Math.max(lastDeal, d.d);
          if (d.news != null) SwingUtilities.invokeLater(() -> heard(w, d.news));
          a.withDeal(HiddenHands.dealText(d.d, d.seat, d.cards, d.sig));
          for (Hands.Card c : d.shown) a.withReveal(HiddenHands.revealText(c.k, c.card, c.salt));
        } else if (n instanceof HiddenHands.NeedDeal) {
          HiddenHands.NeedDeal nd = (HiddenHands.NeedDeal) n; final ccue.vassal.HandWatch w = watcher;
          String st = nd.place.equals(Hands.OPENING) ? STARTERS.get(game) : null;
          boolean fresh = Hands.FRESH.equals(nd.kind);   // DAYS: a later day's new hand, without the cards its side keeps out
          HandService.Deal d = proof ? HandService.deal(game, nd.place, hash, Game.hiddenSeat(nd.side), nd.count, nd.used, nd.back, nd.rolls, w.since(), fresh, st != null ? HandService.Caller.starter(st) : me(true))
              : HandService.deal(game, Math.max(next, lastDeal + 1), hash, Game.hiddenSeat(nd.side), nd.count);   // (a game started before 0.0.14)
          lastDeal = Math.max(lastDeal, d.d);
          if (d.news != null) SwingUtilities.invokeLater(() -> heard(w, d.news));
          a.withDeal(HiddenHands.dealText(d.d, d.seat, d.cards, d.sig));
          if (nd.side == side && key != null) openHeld(d.cards);
        } else if (n instanceof HiddenHands.NeedReveal) {
          HiddenHands.NeedReveal nr = (HiddenHands.NeedReveal) n;
          for (int i = 0; i < nr.ks.size(); i++) {
            int k = nr.ks.get(i);
            boolean mine = four ? armies.contains(nr.owners.get(i)) : side != null && Game.hiddenSeat(side).equals(nr.owners.get(i));
            String[] own = mine ? opener(k) : null;
            if (own != null) { a.withReveal(HiddenHands.revealText(k, own[0], own[1])); continue; }   // (also one this very action deals)
            String in = nr.games.get(i);
            Hands.Card c = HandService.reveal(in, HiddenHands.serviceNumber(k), hash, nr.reason, four ? armyCaller(in, null) : me(proof));
            a.withReveal(HiddenHands.revealText(k - HiddenHands.serviceNumber(k) + c.k, c.card, c.salt));
          }
        } else if (n instanceof HiddenHands.NeedBack) {
          List<Hands.Card> back = new ArrayList<>(); StringBuilder ks = new StringBuilder();
          HiddenHands.NeedBack nb = (HiddenHands.NeedBack) n;
          for (String[] c : nb.cards) { back.add(new Hands.Card(HiddenHands.serviceNumber(Integer.parseInt(c[0])), c[1], c[2])); if (ks.length() > 0) ks.append(','); ks.append(c[0]); }
          HandService.giveBack(nb.game, hash, back, four ? armyCaller(nb.game, null) : me(proof));
          a.withBack(ks.toString());
        }
      } catch (Exception e) { err = e; }
      final Exception fault = err;
      SwingUtilities.invokeLater(() -> {
        m.busy(false);
        if (fault != null) { LOG.warn("CCAUE: hidden hands: " + n.getMessage() + " not done (" + fault + ")"); fail.accept(fault); return; }
        retry.run();
      });
    }, "ccaue-hands").start();
    return true;
  }
  /** Who this computer is to the service: its seat with its token (null in a game started before 0.0.14, which asks none). */
  private HandService.Caller me(boolean proof) {
    if (!proof) return null; Hands.SeatKey sk = key;
    if (sk == null || side == null) throw new IllegalStateException(claimRefused != null ? "this computer holds no hand in this game" : "this computer's hand is not claimed yet");
    return HandService.Caller.seat(Game.hiddenSeat(side), sk);
  }

  // ---------------------------------------------------------------- the service's record, watched for this player (as CCN UE)

  private ccue.vassal.HandWatch watcher = new ccue.vassal.HandWatch(); private long lastWatch; private int watchedAt = -1; private volatile boolean watching;
  /** Asked again no sooner than this (after a failure; HandWatch.due says when it is needed at all). */
  static long WATCH_MS = 60_000;
  /** The deck the service deals from against the one this battle should have, worked out here from the scenario and the
   *  start options (Mark, 31 Dec 2026): a computer that starts a game with another deck is found out by the other one. */
  private void deckLook(String record) {
    if (deckTold) return;
    Game g = m.game(); Set<String> o = new TreeSet<>(startOptions(g));
    if (ccue.vassal.HandWatch.deckMatches(record, HiddenHands.deckOf(g.scenario, o))) return;
    deckTold = true; LOG.warn("hidden hands: the registered deck is not this battle's");
    m.warn(ccaue.ui.I18n.t("ui.hidden.deck"), ccaue.ui.I18n.t("ui.hidden.deckLine"));
  }
  /** The options the game was started with, as recorded. */
  private static List<String> startOptions(Game g) {
    for (String h : g.encodedHistory()) { Action a = Action.decode(h); if (a.args.contains("START")) { List<String> l = new ArrayList<>(a.args); l.remove("START"); return l; } }
    return new ArrayList<>(g.options());
  }
  /** Follows the service's record for this player and warns of a card of theirs shown at the other computer's asking that
   *  the game does not show, of their hand held by another computer, and of an opponent who held this seat before. What is
   *  new comes with each deal's reply; it is asked for only when the game comes up, or has gone on long without a deal
   *  (Mark, 31 Dec 2026: "I do want it"; before, the whole record was read every minute). */
  private void watch(Game g) {
    Hands.SeatKey sk = key;
    if (published || sk == null || side == null || !g.hiddenProof()) return;
    final int at = g.historySize(); final ccue.vassal.HandWatch w = watcher;
    if (at != watchedAt) {
      watchedAt = at; List<ccue.vassal.HandWatch.Finding> f = w.look(mine(sk), k -> g.hiddenWasShown(k), at);
      if (!f.isEmpty()) SwingUtilities.invokeLater(() -> tell(f));
    }
    long now = System.currentTimeMillis();
    if (watching || now - lastWatch < WATCH_MS && lastWatch > 0 || !w.due(now, at)) return;
    watching = true; lastWatch = now; final String game = gid;
    new Thread(() -> {
      String got = null; try { got = HandService.news(game, w.since()); } catch (Exception e) { LOG.info("CCAUE: hidden hands: record not read (" + e + ")"); }
      final String r = got;
      SwingUtilities.invokeLater(() -> { watching = false; heard(w, r); });
    }, "ccaue-hands-watch").start();
  }
  private Map<String, String> mine(Hands.SeatKey sk) { return Collections.singletonMap(Game.hiddenSeat(side), sk.pub); }
  /** News of the record, asked for or with a deal's reply (event thread; w: the watcher it was asked for). */
  private void heard(ccue.vassal.HandWatch w, String news) {
    Game g = m.game(); Hands.SeatKey sk = key;
    if (news == null || w != watcher || g == null || !g.hiddenHands() || sk == null || side == null) return;
    deckLook(news); tell(w.hear(news, mine(sk), k -> g.hiddenWasShown(k), g.historySize(), System.currentTimeMillis()));
  }
  private void tell(List<ccue.vassal.HandWatch.Finding> found) {
    for (ccue.vassal.HandWatch.Finding f : found) {
      LOG.warn("CCAUE: hidden hands: " + f + " in game " + gid);
      if (f.kind == ccue.vassal.HandWatch.Kind.SEAT_TAKEN) m.warn(ccaue.ui.I18n.t("ui.hidden.seatTaken"), ccaue.ui.I18n.t("ui.hidden.seatLine", m.me()));
      else if (f.kind == ccue.vassal.HandWatch.Kind.SEEN) m.warn(ccaue.ui.I18n.t("ui.hidden.seen"), ccaue.ui.I18n.t("ui.hidden.seenLine", m.me()));
      else { String[] c = open.get(f.k); String card = c == null ? "?" : ccaue.ui.I18n.card(ccaue.engine.Card.valueOf(c[0])); m.warn(ccaue.ui.I18n.t("ui.hidden.shownEarly", card), ccaue.ui.I18n.t("ui.hidden.shownLine", m.me(), card)); }
    }
  }
  /** The highest deal number the service gave this computer (numbers used by undone actions stay used). */
  private volatile int lastDeal;
}
