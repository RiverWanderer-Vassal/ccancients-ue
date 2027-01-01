// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.vassal;

import VASSAL.build.GameModule;
import VASSAL.chat.ChatServerConnection;
import VASSAL.chat.Room;
import ccaue.engine.*;
import ccaue.engine.Action;
import ccue.vassal.RoomLink;
import ccue.engine.Hands;
import ccue.engine.Side;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.List;
import javax.swing.*;

/**
 * Hidden hands between two real copies of the module (Mark, 31 Dec 2026: "can we use the bot to test it ?"; ported from
 * CCN UE's harness of the same name): two Vassal players, each with its own home (so its own identity and hand keys), on
 * a local Vassal server, the cards dealt by the fair play service's local dev server. Varrobot plays each side on its own
 * computer through the module's own act(), from that computer's copy of the game only.
 *   java -cp "$V/*" VASSAL.chat.node.Server -port 5070 -URL null
 *   xvfb-run -a java -Duser.home=H1 -Dccue.diceUrl=.. -Dccaue.diceUrl=.. -Dccue.diceKey=.. -cp "out:build/mod:$V/*" ccaue.vassal.HiddenOnlineCheck host <vmod> <out> 5070 <code> <stop>
 *   xvfb-run -a java -Duser.home=H2 ... join <vmod> <out> 5070 <code> <stop>
 * Live: both take seats at the Table, the game starts, and each side plays to the end. At action {@code stop} each writes
 * what its whole memory holds (a heap dump) and the cards it could not see; at the end, when every card is shown, each
 * card that was hidden from that player at the stop is looked for by its salt (random text known only with the card) in
 * that memory: none may be there, while the player's own cards must be (so the search is known to work).
 * -Dmail=true: by email, one visit of one player at a time, the other's copy shut (run host and join in turn, same out).
 */
public final class HiddenOnlineCheck {
  static PrintStream log; static String out, role; static int fails;
  static void check(boolean ok, String what) { log.println((ok ? "ok    " : "FAIL  ") + what); if (!ok) fails++; }
  static boolean on(String f) { return new File(out, f).exists(); }
  static void mark(String f) throws IOException { new File(out, f).createNewFile(); }
  /** The computers taking part: host and join, and join2 with -Dthree=true (Epic team play: a Field General's computer). */
  static String[] roles() { return FOUR ? new String[] { "host", "join", "join2", "join3" } : Boolean.getBoolean("three") ? new String[] { "host", "join", "join2" } : new String[] { "host", "join" }; }
  /** -Dfour=true: the four-army game (JB21 Philippi, 0.1.418), four computers, one an army; played to {@code stop} actions
   *  (a whole battle is far longer), then every computer must hold the same game, and none must ever have seen another
   *  army's card that the game had not shown. */
  static final boolean FOUR = Boolean.getBoolean("four");
  /** -DtakeBack=N: this computer takes back up to N of its own card plays with Back (core v0.237.0), checking the card
   *  is in its hand again; the other computer's checks (no card of this side seen as it is) run as ever. */
  static final int TAKE_BACK = Integer.getInteger("takeBack", 0);
  static Card backCard, backCheck; static int backAt = -1, takenBack, backWait;
  static boolean allOn(String f) { for (String r : roles()) if (!on(f + "-" + r)) return false; return true; }
  static void both(String f, int secs) throws Exception { mark(f + "-" + role); for (int i = 0; i < secs * 4 && !allOn(f); i++) Thread.sleep(250); }

  public static void main(String[] a) throws Exception {
    if (System.getProperty("ccaue.testReports") == null) System.setProperty("ccaue.testReports", "off");
    role = a[0]; String vmod = a[1]; out = a[2]; int port = Integer.parseInt(a[3]); String code = a[4]; int stop = Integer.parseInt(a[5]);
    boolean host = role.equals("host"), mail = Boolean.getBoolean("mail");
    new File(out).mkdirs(); log = new PrintStream(new FileOutputStream(out + "/" + role + (mail ? "-mail" : "") + ".log", mail), true, "UTF-8");
    try { run(vmod, port, code, stop, host, mail); } catch (Throwable t) { t.printStackTrace(log); fails++; }
    if (TAKE_BACK > 0) { log.println("card plays taken back: " + takenBack); check(takenBack > 0, "some card play taken back"); }
    log.println(fails == 0 ? "ALL OK" : "FAILURES " + fails); Thread.sleep(500); Runtime.getRuntime().halt(fails == 0 ? 0 : 1);
  }

  static void run(String vmod, int port, String code, int stop, boolean host, boolean mail) throws Exception {
    CCAHarnessDialogs.start(log);
    new Thread(() -> { try { VASSAL.launch.Player.main(new String[] { "--load", vmod }); } catch (Throwable t) { t.printStackTrace(log); } }).start();
    long t0 = System.currentTimeMillis();
    while (GameModule.getGameModule() == null || GameModule.getGameModule().getPlayerWindow() == null || !GameModule.getGameModule().getPlayerWindow().isVisible()) { Thread.sleep(300); if (System.currentTimeMillis() - t0 > 120000) throw new IllegalStateException("the module did not open"); }
    GameModule gm = GameModule.getGameModule(); CCAUEModule m = CCAUEModule.getInstance();
    String who = host ? "Mark" : role.equals("join2") ? "Anna" : role.equals("join3") ? "Leo" : "Nick";
    SwingUtilities.invokeAndWait(() -> { gm.getPrefs().setValue(GameModule.REAL_NAME, who); gm.getPrefs().setValue(GameModule.SECRET_NAME, who + "-pw"); GameModule.setUserId(who + "-pw");
      gm.getPlayerWindow().setSize(1440, 875);
      Properties p = new Properties(); p.setProperty(VASSAL.chat.ChatServerFactory.TYPE_KEY, VASSAL.chat.node.PrivateNodeClientFactory.PRIVATE_TYPE);
      p.setProperty(VASSAL.chat.node.NodeClientFactory.NODE_HOST, "localhost"); p.setProperty(VASSAL.chat.node.NodeClientFactory.NODE_PORT, String.valueOf(port));
      VASSAL.chat.ServerAddressBook.getInstance().setCurrentServer(p); });
    Thread.sleep(2500); idle();
    CatchUpOnlineCheck.log = log; CatchUpOnlineCheck.signIn(who);   // two-player games need a Discord sign-in (0.1.402): stood in locally
    { Thread keep = new Thread(() -> { while (true) { try { Thread.sleep(400); if (!ccue.vassal.AccountIdentity.get().signedIn()) CatchUpOnlineCheck.signIn(who); } catch (Exception e) { } } });   // the local service knows no Discord account: kept signed in
      keep.setDaemon(true); keep.start(); }
    Set<String> opts = new TreeSet<>(Collections.singleton("SECURE_DICE"));
    if (Boolean.getBoolean("epic")) { opts.add(Game.EPIC_RULES); String pl = System.getProperty("players"); if (pl != null) opts.add("PLAYERS:" + pl); }   // Epic (0.1.416)
    if (FOUR) { opts.add(Game.EPIC_RULES); opts.add("PLAYERS:4"); opts.add(ccaue.engine.Allies.OPTION); }
    if (mail) { mail(gm, m, code, opts, host); return; }
    Side me;
    if (host) {
      SwingUtilities.invokeAndWait(() -> gm.getGameState().setup(true)); idle();
      SwingUtilities.invokeAndWait(() -> { m.claimSide("Bottom"); m.startNew(code, opts); m.setup.whereNext(ccaue.ui.ScenarioBrowser.ONLINE); });
      long tw = System.currentTimeMillis();
      while (System.currentTimeMillis() - tw < 30000) { Room r = room(gm); if (r != null && r.getName().startsWith("CCAUE ")) break; Thread.sleep(300); }
      log.println("hosted in room " + (room(gm) == null ? null : room(gm).getName()));
      tw = System.currentTimeMillis();
      while (th(m) == null && System.currentTimeMillis() - tw < 20000) Thread.sleep(300);
      if (th(m) != null) {
        final int people = roles().length;
        while (System.currentTimeMillis() - tw < 180000 && th(m).record().rows.size() < people) Thread.sleep(500);
        { StringBuilder rs = new StringBuilder(); for (ccue.table.SeatRecord.Row x : th(m).record().rows) rs.append(x.name).append('/').append(x.tag.substring(0, Math.min(8, x.tag.length()))).append(' '); log.println("table rows before the layout: " + rs); }
        SwingUtilities.invokeAndWait(() -> { th(m).request(ccue.table.TableMsg.Kind.LAYOUT, people > 2 ? "2" : "1", "1"); th(m).request(ccue.table.TableMsg.Kind.READY, "1"); });
        while (System.currentTimeMillis() - tw < 120000 && !th(m).canStart()) Thread.sleep(500);
        SwingUtilities.invokeAndWait(() -> th(m).request(ccue.table.TableMsg.Kind.START)); Thread.sleep(2500);
        log.println("table started " + th(m).record().started);
      }
      for (int i = 0; i < 40 && !m.mayStart(); i++) Thread.sleep(500);
      if (m.mayStart() && m.game().historySize() == 0) SwingUtilities.invokeAndWait(() -> m.startGame());
    } else {
      List<Room> rooms = new ArrayList<>(); long tw = System.currentTimeMillis();
      SwingUtilities.invokeAndWait(() -> Lobby.connect(() -> { }));
      while (System.currentTimeMillis() - tw < 90000) {
        @SuppressWarnings("unchecked") final List<Room>[] got = new List[1];
        SwingUtilities.invokeAndWait(() -> got[0] = Lobby.rooms());
        rooms = got[0]; if (rooms != null && !rooms.isEmpty()) break; Thread.sleep(500);
      }
      if (rooms == null || rooms.isEmpty()) { check(false, "a room to join"); return; }
      Room r0 = rooms.get(0);
      SwingUtilities.invokeAndWait(() -> { m.skipVassalSidePrompt(); m.seatOffer = true; ((ChatServerConnection) gm.getServer()).setRoom(r0); });
      tw = System.currentTimeMillis();
      while (System.currentTimeMillis() - tw < 30000 && m.game() == null) Thread.sleep(300);
      for (int i = 0; i < 50 && th(m) == null; i++) Thread.sleep(300);
      if (th(m) != null) {
        long tt = System.currentTimeMillis();
        while (System.currentTimeMillis() - tt < 60000 && (th(m).record().row(th(m).myTag()) == null || !th(m).record().row(th(m).myTag()).seated())) Thread.sleep(300);
        SwingUtilities.invokeAndWait(() -> th(m).request(ccue.table.TableMsg.Kind.READY, "1"));
        while (System.currentTimeMillis() - tt < 60000 && !th(m).record().started) Thread.sleep(300);
      } else SwingUtilities.invokeAndWait(() -> m.claimSide("Top"));
      Thread.sleep(3000);
      if (m.mayStart() && m.game().historySize() == 0) SwingUtilities.invokeAndWait(() -> m.startGame());
    }
    for (int i = 0; i < 360 && (m.game() == null || m.game().historySize() == 0); i++) Thread.sleep(250);
    me = m.mySide();
    check(m.game() != null && m.game().hiddenHands(), "the game uses hidden hands (" + (m.game() == null ? null : m.game().historySize() + " actions, my side " + me) + ")");
    if (m.game() == null || !m.game().hiddenHands() || me == null) return;
    final Side hs = m.handSide();
    log.println("seats " + m.seats(me) + ", holds the hand: " + hs + (th(m) == null ? "" : ", my tag " + th(m).myTag()) + (FOUR ? ", armies " + m.handArmies() : ""));
    if (FOUR) {
      check(m.game().hiddenArmies() && m.handArmies().size() == 1, "four armies: hidden, and this computer holds one army (" + m.handArmies() + ")");
      int[] n = play(m, me, stop, 1500, host ? 1 : role.equals("join") ? 2 : role.equals("join2") ? 3 : 4, true);
      log.println("PLAYED " + n[0] + " actions here, " + n[1] + " refused, " + m.game().historySize() + " in the game, " + m.game().phase());
      check(n[1] == 0, "no step refused"); check(n[2] == 0, "no other army's card seen here (" + n[3] + " looks)");
      check(m.game().historySize() >= stop, "the game reached " + stop + " actions");
      both("paused", 120); Thread.sleep(5000);
      write("end-" + role, new StringBuilder(digest(m.game()))); both("ended", 60);
      for (String r : roles()) check(read("end-host").equals(read("end-" + r)), "the computers hold the same game (" + r + ")");
      return;
    }
    if (hs == null) for (Card c : m.game().hand(me)) check(c.isHidden(), "a Field General's computer sees none of its army's cards");
    int[] n = play(m, me, stop, 1200, host ? 1 : role.equals("join") ? 2 : 3, true);
    log.println("PLAYED " + n[0] + " actions here, " + n[1] + " refused, " + m.game().historySize() + " in the game, " + m.game().phase());
    check(n[1] == 0, "no step refused"); check(n[2] == 0, "the other side's hand never seen here (" + n[3] + " looks)");
    check(m.game().phase() == Game.Phase.OVER, "the game was played to its end");
    for (int i = 0; i < 160 && !m.game().hiddenPublished(); i++) { SwingUtilities.invokeAndWait(() -> { if (m.panel != null) m.panel.refresh(); }); Thread.sleep(250); }
    check(m.game().hiddenPublished(), "at the end every card is shown"); both("over", 90); Thread.sleep(2500);
    write("end-" + role, new StringBuilder(digest(m.game()))); both("ended", 60);
    for (String r : roles()) check(read("end-host").equals(read("end-" + r)), "the computers end with the same game (" + r + ")");
    if (on(role + ".hprof")) leaks(m.game().hiddenGame());
  }

  /** Plays this side until the game is over (or quiet for long): {played, refused, other hand seen, looks}. At action
   *  {@code stop} (once) the unseen and own cards are noted and the heap dumped. */
  static int[] play(CCAUEModule m, Side me, int stop, int secs, long seed, boolean live) throws Exception {
    HeuristicBot bot = new HeuristicBot(); Random r = new Random(seed); RandomPlayer rp = new RandomPlayer(r);
    int[] n = new int[4]; long quiet = System.currentTimeMillis(); int seen = -1; boolean dumped = !live || stop <= 0 || FOUR;
    long end = System.currentTimeMillis() + secs * 1000L;
    while (System.currentTimeMillis() < end && m.game().phase() != Game.Phase.OVER) {
      int[] st = { 0 };
      if (FOUR && m.game().historySize() >= stop) break;
      if (!dumped && m.game().historySize() >= stop) { dump(m, me); dumped = true; }
      SwingUtilities.invokeAndWait(() -> {
        Game g = m.game();
        if (FOUR) { for (String a : g.allies().armies()) if (!m.handArmies().contains(a)) for (Card c : g.allies().hand(a)) if (c.isHidden() && !g.seen(c).isHidden()) n[2]++; }   // four armies: another army's card as it is
        else for (Side sd : m.handSide() == null ? Side.values() : new Side[] { me.other() })   // (a Field General: his own army's hand too)
          for (Card c : g.hand(sd)) if (!c.isHidden() && g.hiddenShown().values().stream().noneMatch(x -> x[0].equals(c.name()))) n[2]++;
        n[3]++;
        Decision d = g.decision(); if (d == null || !m.canAct(d.side) || !m.canActOn(d) || m.serviceBusy || !m.rollPending.isEmpty() || !m.awaitingCommit.isEmpty() || m.server.playingBack()) return;
        if (FOUR) { for (String a : m.handArmies()) for (Card c : g.allies().hand(a)) if (g.seen(c).isHidden()) return; }   // still being opened
        else for (Card c : g.hand(me)) if (c.isHidden()) return;   // still being opened
        final int h0 = g.historySize(); Action x = null;
        if (backCheck != null) {   // Back asked for: wait until the game is back before the play, then look at the hand
          if (h0 == backAt) { check(g.hand(me).contains(backCheck) && g.hand(me).stream().noneMatch(Card::isHidden), "card play " + backCheck + " taken back with Back, the card in the hand again, face up (" + h0 + " actions)"); backCheck = null; takenBack++; }
          else if (++backWait > 300) { check(false, "card play " + backCheck + " not taken back (" + h0 + " actions, wanted " + backAt + ")"); backCheck = null; }
          return;
        }
        if (backCard != null && h0 == backAt + 1 && m.canUndo()) {   // the card play is in: take it back
          backCheck = backCard; backCard = null; backWait = 0; m.requestUndo(); st[0] = 1; return;
        }
        if (backCard != null && h0 != backAt) { log.println("take-back skipped (" + backCard + ": " + (h0 == backAt + 1 ? m.undoWhyNot() : "the play went on") + ")"); backCard = null; }
        for (int i = 0; i < 20 && x == null; i++) { Action y; try { y = i < 3 ? bot.choose(g, r) : rp.choose(g); } catch (RuntimeException e) { continue; } if (y != null && y.type != Action.Type.CONCEDE && y.type != Action.Type.OVERRIDE) x = y; }
        if (x == null) return;
        if (n[0] < 100000) { Game c = g.copy(); Action t = Action.decode(x.core());   // what the module's own check will find (it refuses on a worker, out of sight)
          if (c != null) try { c.noRestore = true; HiddenHands.prepare(c, t); c.applyRecorded(t); } catch (HiddenHands.NeedDeal | HiddenHands.NeedBack | HiddenHands.NeedReveal | HiddenHands.NeedPass | HiddenHands.NeedPutBack e) { } catch (RuntimeException e) { if (n[1]++ < 20) log.println("REFUSED (check) " + x + " at " + g.historySize() + " " + d + ": " + e); } }
        if (TAKE_BACK > takenBack && backCard == null && x.type == Action.Type.PLAY_CARD && d.kind == Decision.Kind.PLAY_CARD && r.nextInt(2) == 0) { try { backCard = Card.valueOf(x.arg(0)); backAt = h0; } catch (IllegalArgumentException e) { backCard = null; } }
        try { m.act(x); n[0]++; st[0] = 1; } catch (IllegalArgumentException e) {
          if (m.game().decision() != d || m.game().historySize() != h0) log.println("LATE " + x + " (a step received first changed the position): " + e.getMessage());   // as a player clicking as the partner answers
          else { n[1]++; log.println("REFUSED " + x + " at " + d + ": " + e.getMessage()); } }
      });
      int h = m.game().historySize(); if (h != seen) { if (h / 50 != seen / 50) log.println("at " + h + " actions, " + m.game().phase() + " " + new Date()); seen = h; quiet = System.currentTimeMillis(); }
      if (System.currentTimeMillis() - quiet > (live ? 45000 : 8000)) {
        Decision d = m.game().decision();
        if (live || d != null && d.side == me) { check(false, "stuck at " + h + " actions: " + d + ", busy " + m.serviceBusy + ", claim " + m.hidden.claimRefused); diag(m, me); }
        break;
      }
      Thread.sleep(st[0] == 1 ? 40 : 80);
    }
    Thread.sleep(3000);
    return n;
  }

  /** Stuck: what the module holds, and each step of act() for this side's first option, made here and logged. */
  static void diag(CCAUEModule m, Side me) throws Exception {
    if (m.checking) for (Map.Entry<Thread, StackTraceElement[]> e : Thread.getAllStackTraces().entrySet()) {   // a check that never came back: where each busy thread is
      StringBuilder b = new StringBuilder(); for (StackTraceElement x : e.getValue()) if (x.getClassName().startsWith("cc")) b.append("\n    ").append(x);
      if (b.length() > 0) log.println("THREAD " + e.getKey().getName() + " " + e.getKey().getState() + b);
    }
    SwingUtilities.invokeAndWait(() -> {
      Game g = m.game(); Decision d = g.decision();
      log.println("DIAG checking " + m.checking + ", queued " + m.queued + ", rollPending " + m.rollPending + ", awaiting " + m.awaitingCommit + ", busy " + m.serviceBusy + ", playingBack " + m.server.playingBack() + ", canAct " + (d == null ? null : m.canAct(d.side) + "/" + m.canActOn(d)) + ", hand " + g.hand(me));
      if (d == null || d.options.isEmpty()) return;
      Action x = new Action(Action.Type.RESPOND, d.options.get(0));
      if (d.kind != Decision.Kind.RESPOND || !m.canAct(d.side)) return;
      Game c = g.copy(); Action t = Action.decode(x.core());
      try { HiddenHands.prepare(c, t); c.applyRecorded(t); log.println("DIAG copy: applied, random " + t.random() + ", now " + c.decision()); }
      catch (Throwable e) { log.println("DIAG copy: " + e); }
      m.queued.clear();
      try { m.actLocal(x); log.println("DIAG actLocal: history " + g.historySize() + " " + g.decision()); } catch (Throwable e) { log.println("DIAG actLocal: " + e); e.printStackTrace(log); }
    });
    Thread.sleep(8000); log.println("DIAG after 8 s: history " + m.game().historySize() + " " + m.game().decision() + ", busy " + m.serviceBusy);
  }

  static void dump(CCAUEModule m, Side me) throws Exception {
    StringBuilder un = new StringBuilder(), own = new StringBuilder();
    SwingUtilities.invokeAndWait(() -> { for (Side s : Side.values()) for (Hands.Slot x : m.game().hiddenHeld(s.name())) (s == me && m.handSide() == me ? own : un).append(x.k).append('\n'); });   // (a Field General holds none of his army's cards)
    write("unseen-" + role, un); write("own-" + role, own);
    File hp = new File(out, role + ".hprof"); hp.delete();
    java.lang.management.ManagementFactory.getPlatformMXBean(com.sun.management.HotSpotDiagnosticMXBean.class).dumpHeap(hp.getPath(), false);
    File save = new File(out, role + ".vsav");
    SwingUtilities.invokeAndWait(() -> { try { GameModule.getGameModule().getGameState().saveGame(save); } catch (Exception e) { e.printStackTrace(log); } });
    log.println("STOP at " + m.game().historySize() + ": heap " + hp.length() + " bytes, save " + save.length() + ", unseen " + un.toString().split("\n").length + ", own " + own.toString().split("\n").length);
  }

  static void leaks(String gid) throws Exception {
    Map<String, String> salt = new HashMap<>(); for (Hands.Card c : ccue.vassal.HandService.published(gid)) salt.put(String.valueOf(c.k), c.salt);
    Set<String> unseen = words(read("unseen-" + role)), mine = words(read("own-" + role));
    Set<String> want = new HashSet<>(); for (String k : unseen) if (salt.get(k) != null) want.add(salt.get(k)); for (String k : mine) if (salt.get(k) != null) want.add(salt.get(k));
    check(!want.isEmpty(), "the shown cards carry their salts (" + salt.size() + ")"); if (want.isEmpty()) return;
    Set<String> held = scan(new File(out, role + ".hprof"), want); int leaks = 0, own = 0;
    for (String k : unseen) if (held.contains(salt.get(k))) { leaks++; log.println("LEAK card " + k); }
    for (String k : mine) if (held.contains(salt.get(k))) own++;
    check(leaks == 0, "none of the " + unseen.size() + " cards hidden from this player at the stop was in this computer's memory");
    check(own == mine.size(), "its own " + own + " of " + mine.size() + " were (the search works)");
    File save = new File(out, role + ".vsav");
    if (save.exists()) {   // each part of the saved game, unzipped (Vassal's save is a zip of xz-packed parts; an older save's obfuscated text is decoded too)
      File plain = new File(out, role + ".vsav.txt");
      try (java.util.zip.ZipFile z = new java.util.zip.ZipFile(save); OutputStream o = new FileOutputStream(plain)) {
        for (java.util.zip.ZipEntry e : Collections.list(z.entries())) { byte[] b = z.getInputStream(e).readAllBytes();
          if (b.length > 6 && (b[0] & 255) == 0xFD && b[1] == '7' && b[2] == 'z') b = new org.tukaani.xz.XZInputStream(new ByteArrayInputStream(b)).readAllBytes();   // Vassal 3.8 saves its parts xz-packed
          o.write(b);
          String t = new String(b, StandardCharsets.UTF_8); if (t.startsWith("!VCSK")) o.write(deob(t).getBytes(StandardCharsets.UTF_8)); }
      }
      Set<String> inSave = scan(plain, want); int bad = 0, ownIn = 0; for (String k : unseen) if (inSave.contains(salt.get(k))) bad++; for (String k : mine) if (inSave.contains(salt.get(k))) ownIn++;
      check(bad == 0, "no hidden card's salt in the saved game (" + plain.length() + " bytes unzipped; own cards' salts there: " + ownIn + ")");
    }
  }

  /**
   * By email (-Dmail=true): one visit of one player, on their own. The host's first visit sets the game out; each visit
   * opens it, plays while it is this side's move, and quits. "over" is written once a visit finds the game over.
   */
  static void mail(GameModule gm, CCAUEModule m, String code, Set<String> opts, boolean host) throws Exception {
    boolean first = !on("room");
    if (first) {
      SwingUtilities.invokeAndWait(() -> gm.getGameState().setup(true)); idle();
      SwingUtilities.invokeAndWait(() -> { m.claimSide("Bottom"); m.startNew(code, opts); m.server.wanted = true; });
      idle(); SwingUtilities.invokeLater(() -> m.startGame());
    } else { String id = read("room").trim(); SwingUtilities.invokeLater(() -> m.server.open(id, gm.getPlayerWindow(), host ? "BOTTOM" : "TOP", false)); }
    for (int i = 0; i < 300 && (m.game() == null || m.game().historySize() == 0 || m.server.link == null); i++) Thread.sleep(200);
    check(m.game() != null && m.server.link != null && m.game().hiddenHands(), "the by-email game is open, with hidden hands (" + (m.game() == null ? "no game" : m.game().historySize() + " actions") + ")");
    if (m.game() == null || m.server.link == null) return;
    if (first) write("room", new StringBuilder(m.server.link.game));
    for (int i = 0; i < 600 && m.server.playingBack(); i++) Thread.sleep(200);
    Thread.sleep(2500);
    Side me = m.mySide(); int from = m.game().historySize();
    String before = read0("at-" + from);
    if (!first) check(before == null || before.equals(digest(m.game())), "opened where the other player left it (" + from + " actions" + (before == null ? ", no note" : "") + ")");
    int[] n = play(m, me, 0, 300, m.game().historySize() + (host ? 1 : 2), false);
    Thread.sleep(2000); int size = m.game().historySize();
    log.println("VISIT " + role + " side " + me + ": from " + from + " to " + size + ", " + n[0] + " played here, now " + m.game().decision() + ", " + m.game().phase());
    check(n[1] == 0 && n[2] == 0, "nothing refused, the other hand never seen (" + n[3] + " looks)");
    @SuppressWarnings("unchecked") List<String> room = new ArrayList<>(); for (RoomLink.Action x : m.server.link.actions(0, m.server.seat, m.server.token)) room.add(x.action);
    check(room.equals(ServerPlay.held(m.game().encodedHistory())), "the room holds every action, in order (" + room.size() + " of " + m.game().historySize() + ")");
    if (m.game().phase() == Game.Phase.OVER) {
      for (int i = 0; i < 80 && !m.game().hiddenPublished(); i++) { SwingUtilities.invokeAndWait(() -> { if (m.panel != null) m.panel.refresh(); }); Thread.sleep(250); }
      if (on("over")) check(m.game().hiddenPublished(), "both have seen the end: every card is shown");
      mark("over");
    } else {
      Decision d = m.game().decision(); check(d == null || d.side != me, "waiting for the other player, not stuck (" + d + ")");
      write("at-" + size, new StringBuilder(digest(m.game())));
    }
  }

  /** Vassal's "!VCSK" obfuscation: a key byte, then each byte xor'd with it, as hex pairs. */
  static String deob(String t) {
    String h = t.substring(5).replaceAll("\\s", ""); int key = Integer.parseInt(h.substring(0, 2), 16); byte[] b = new byte[(h.length() - 2) / 2];
    for (int i = 0; i < b.length; i++) b[i] = (byte) (Integer.parseInt(h.substring(2 + 2 * i, 4 + 2 * i), 16) ^ key);
    return new String(b, StandardCharsets.UTF_8);
  }
  static String digest(Game g) { return String.join("\n", ServerPlay.held(g.encodedHistory())); }
  static Set<String> words(String s) { Set<String> w = new TreeSet<>(); for (String x : s.split("\n")) if (!x.trim().isEmpty()) w.add(x.trim()); return w; }
  static void idle() throws Exception { for (int i = 0; i < 6; i++) { SwingUtilities.invokeAndWait(() -> { }); Thread.sleep(150); } }
  static Room room(GameModule gm) { return gm.getServer() instanceof ChatServerConnection ? ((ChatServerConnection) gm.getServer()).getRoom() : null; }
  static ccue.table.TableHost th(CCAUEModule m) { return m.table == null ? null : m.table.host(); }
  static void write(String f, StringBuilder s) throws IOException { Files.write(Paths.get(out, f), s.toString().getBytes(StandardCharsets.UTF_8)); }
  static String read(String f) throws IOException { return new String(Files.readAllBytes(Paths.get(out, f)), StandardCharsets.UTF_8); }
  static String read0(String f) throws IOException { return on(f) ? read(f) : null; }
  /** Which of the words (all of one length, plain ASCII) the file holds, as one-byte or two-byte text. */
  static Set<String> scan(File f, Set<String> words) throws IOException {
    Set<String> got = new HashSet<>(); int len = words.iterator().next().length(); Map<Integer, List<String>> first = new HashMap<>();
    for (String w : words) first.computeIfAbsent(w.charAt(0) << 16 | w.charAt(1) << 8 | w.charAt(2), k -> new ArrayList<>()).add(w);
    byte[] b = new byte[1 << 24]; int keep = 0, r; int over = len * 2;
    try (InputStream in = new FileInputStream(f)) {
      while ((r = in.read(b, keep, b.length - keep)) > 0) {
        int n = keep + r;
        for (int i = 0; i + over <= n; i++) for (int step = 1; step <= 2; step++) {
          List<String> l = first.get((b[i] & 255) << 16 | (b[i + step] & 255) << 8 | (b[i + 2 * step] & 255)); if (l == null) continue;
          for (String w : l) { boolean ok = true; for (int j = 3; j < len && ok; j++) ok = b[i + j * step] == w.charAt(j); if (ok) got.add(w); }
        }
        keep = Math.min(over, n); System.arraycopy(b, n - keep, b, 0, keep);
      }
    }
    return got;
  }

  /** Answers Vassal's and the module's dialogs so the run never waits. */
  static final class CCAHarnessDialogs {
    static void start(PrintStream log) {
      Thread t = new Thread(() -> {
        while (true) {
          try {
            Thread.sleep(300);
            for (java.awt.Window w : java.awt.Window.getWindows()) if (w instanceof JDialog && w.isVisible()) {
              JDialog d = (JDialog) w;
              if (Boolean.TRUE.equals(d.getRootPane().getClientProperty("ccaue.keep")) || Boolean.TRUE.equals(d.getRootPane().getClientProperty("ccue.keep"))) continue;
              List<JButton> bs = new ArrayList<>(); buttons(d.getContentPane(), bs);
              StringBuilder sb = new StringBuilder(); for (JButton b : bs) sb.append("[").append(b.getText()).append("] ");
              StringBuilder tx = new StringBuilder(); texts(d.getContentPane(), tx); log.println("DIALOG: '" + d.getTitle() + "' " + sb + tx);
              JButton pick = null;
              for (JButton b : bs) { String bt = String.valueOf(b.getText()); if (bt.matches("(?i)ok|finish|yes|close|continue|no")) { pick = b; break; } }
              final JButton p = pick;
              SwingUtilities.invokeLater(() -> { if (p != null) p.doClick(); else d.dispose(); });
              Thread.sleep(500);
            }
          } catch (Throwable e) { }
        }
      });
      t.setDaemon(true); t.start();
    }
    static void texts(java.awt.Container c, StringBuilder sb) { for (java.awt.Component k : c.getComponents()) { if (k instanceof JLabel) sb.append(" | ").append(((JLabel) k).getText()); if (k instanceof javax.swing.text.JTextComponent) sb.append(" | ").append(((javax.swing.text.JTextComponent) k).getText()); if (k instanceof java.awt.Container) texts((java.awt.Container) k, sb); } }
    static void buttons(java.awt.Container c, List<JButton> out) { for (java.awt.Component k : c.getComponents()) { if (k instanceof JButton) out.add((JButton) k); if (k instanceof java.awt.Container) buttons((java.awt.Container) k, out); } }
  }
}
