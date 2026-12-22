// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.vassal;

import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

import ccaue.engine.*;
import ccaue.legacy.V4Log;
import ccaue.legacy.V4Replay;
import ccue.engine.Side;
import ccue.legacy.V4Live;
import ccue.legacy.V4RoomLoop;
import ccue.legacy.V4Rooms;

/**
 * The live bridge, the hidden v4.3 player's half: the UE player's game against a v4.3 player in a v4.3 room, at boardgame
 * pace (Mark, 21 Dec 2026: each player moves their own pieces, takes their own hits, rolls their own dice; each presses
 * their own End Turn).
 *
 * <p>The room's v4.3 game is the truth. The UE player's steps come in as "ACT &lt;action&gt;" and are done in v4.3 with
 * its own controls ({@link V4Play#mirror}); each is queued, with the cards it drew, for the reader. The room's log is read
 * again whenever it moves ({@link V4Replay#live}): the v4.3 player's steps go to UE as "V4ROOM act &lt;action&gt;" while
 * they carry on the game UE holds, else the whole game as "V4ROOM state &lt;file&gt;" (the scenario's code and the history).
 * An attack of the UE player's that the v4.3 player lets pass (no First Strike, no evade) goes on without a reaction after
 * a moment, and so does a battle back they do not roll, said in v4.3's chat.
 */
final class V4Bridge implements V4RoomLoop.Bridge {
  final V4Play p; final V4Live live; final Path out, work; final Side ue; String code;
  final List<String> queue = new ArrayList<>();
  /** The game UE holds (as sent). */
  List<String> ueHist = new ArrayList<>();
  boolean started;
  /** Who else is in the room (V4Room keeps it). */
  volatile String others = "";
  int reads;

  V4Bridge(V4Play p, V4Live live, Path out, Side ue, String code) throws java.io.IOException {
    this.p = p; this.live = live; this.out = out; this.ue = ue; this.code = code;
    work = Files.createTempDirectory("ccaue-v4bridge");
  }

  @Override public boolean started() { return started; }

  /** The UE player's Draw: v4.3 deals both hands with its first player's "Deal hands & start game"; the UE player
   *  presses it when the battle is theirs to begin, else the v4.3 player does. */
  @Override public void draw() throws Exception {
    if (p.g.active() != ue) { V4Rooms.say("note the v4.3 player deals the hands"); return; }
    p.dealHands(ue);
  }

  @Override public void input(String line) throws Exception {
    if (!line.startsWith("ACT ")) return;
    String enc = line.substring(4).trim();
    if (!started) { V4Rooms.say("bridge refused (not started) " + enc); return; }
    boolean forThem = enc.startsWith("*");
    Action a = Action.decode(forThem ? enc.substring(1) : enc);
    Map<Side, List<Card>> before = new EnumMap<>(Side.class); for (Side s : Side.values()) before.put(s, new ArrayList<>(p.g.hand(s)));
    if (!forThem && standsAgainst(p.g, a)) {   // the v4.3 player's attack let go by: its dice are theirs, read from the room
      if (standAt == p.g.historySize()) return;
      standAt = p.g.historySize();
      if ("EVADE".equals(a.arg(0))) p.respond(a, p.g.decision());   // the UE player's unit evades: pressed on it in v4.3
      queue.add(a.encode()); V4Rooms.say("done " + ueHist.size()); return;
    }
    try {
      // (an answer for the v4.3 player that lets the UE player's attack go by: nothing of theirs is done in v4.3, but the
      // attack's dice are this player's, rolled in v4.3 now, as a v4.3 attacker rolls once the target is not reacting)
      p.step = p.g.historySize(); p.mirror(a); p.waitQuiet(300);
    } catch (RuntimeException e) { V4Rooms.say("bridge refused " + enc + ": " + e.getMessage()); e.printStackTrace(System.out); return; }
    StringBuilder drew = new StringBuilder();   // the cards it drew in UE's game: the reader steers the room's game to them
    for (Side s : new Side[] { ue.other(), ue }) {
      List<Card> got = new ArrayList<>(p.g.hand(s)); for (Card c : before.get(s)) got.remove(c);
      if (s == ue && !forThem && !got.isEmpty()) {
        // v4.3 could not be steered to the card (its deck held it elsewhere, as after a reshuffle): the room's draw stands,
        // and UE is given the whole game again
        List<Card> v = p.v4Hand(ue), want = new ArrayList<>(p.g.hand(ue));
        List<Card> a1 = new ArrayList<>(v), a2 = new ArrayList<>(want); a1.sort(null); a2.sort(null);
        if (!a1.equals(a2) && v.size() == want.size()) { got = new ArrayList<>(v); for (Card c : before.get(s)) got.remove(c); resync = true; V4Rooms.say("note bridge: v4.3 drew " + got + " for the UE player, not " + want); }
      }
      for (Card c : got) drew.append(drew.length() == 0 ? "#" : ",").append(c.name());
    }
    queue.add((forThem ? "*" : "") + a.encode() + drew);
    ueHist.add(a.encode());
    V4Rooms.say("done " + ueHist.size());
  }

  /** The UE player stands against the v4.3 player's attack (in the v4.3 player's turn): nothing is done in v4.3, and the
   *  attack's dice are the v4.3 player's, so the step comes back from the reading with them. */
  boolean standsAgainst(Game g, Action a) {
    Decision d = g.decision();
    return d != null && d.kind == Decision.Kind.RESPOND && d.side == ue && g.active() != ue
        && a.type == Action.Type.RESPOND && ("STAND".equals(a.arg(0)) || "NONE".equals(a.arg(0)) || "EVADE".equals(a.arg(0)));
  }
  int standAt = -1;
  /** UE's game drew otherwise than the room's: send the whole game at the next reading. */
  boolean resync;

  @Override public void tick() throws Exception {
    logMoved = System.currentTimeMillis();
    V4Replay.Result r = read();
    if (r == null) return;
    List<String> h = r.history;
    if (!started) {
      Game g = game(h); if (g == null) return;
      if (!r.dealt) { if (p.g == null || p.g.historySize() <= 1) p.g = g; autoStep(); return; }
      started = true; p.adopt(g); ueHist = new ArrayList<>(h); state(h, "state");
      V4Rooms.say("bridge started " + h.size());
      return;
    }
    if (started && "refused".equals(r.waiting) && r.queueUsed < queue.size()) {
      // the room's game does not take a step of the UE player's (the board read otherwise, a correction before it): the
      // step is dropped, and UE is given the game as the room has it, to go on from there
      String gone = queue.remove(r.queueUsed);
      V4Rooms.say("note bridge: the v4.3 room's game did not take " + gone + "; the UE game is set to the room's");
      resync = true; saidWaiting = null;
      return;   // read again at the next tick, without it
    }
    if (resync && !prefix(h, ueHist) || resync && prefix(ueHist, h)) {   // UE's own draw went another way in v4.3: the whole game again
      Game g = game(h); if (g == null) return;
      resync = false; ueHist = new ArrayList<>(h); p.adopt(g); p.followUp(); state(h, "state");
    } else if (prefix(ueHist, h)) {   // the v4.3 player's steps carry on UE's game
      Game g = game(h); if (g == null) return;
      for (String x : h.subList(ueHist.size(), h.size())) V4Rooms.say("act " + x);
      ueHist = new ArrayList<>(h); p.adopt(g); p.followUp();
    } else if (!prefix(h, ueHist)) {   // read another way: the whole game again
      Game g = game(h); if (g == null) return;
      ueHist = new ArrayList<>(h); p.adopt(g); p.followUp(); state(h, "state");
    }
    if (r.waiting != null && !r.waiting.equals(saidWaiting)) { saidWaiting = r.waiting; V4Rooms.say("waiting " + r.waiting); }
    for (String n : r.notes) if (n.contains("bridge:") && saidNotes.add(n)) V4Rooms.say("note " + n);
  }
  String saidWaiting; final Set<String> saidNotes = new HashSet<>();

  /** How long the v4.3 player has to react to the UE player's attack (First Strike, evade) before it goes on without (ms). */
  static final long REACT_MS = Long.getLong("v4room.reactMs", 8000);
  /** How long v4.3's board must be quiet, with no battle back rolled, before the UE player's turn goes on (ms). */
  static final long BB_MS = Long.getLong("v4room.bbMs", 15000);
  long logMoved, waitSince; int waitAt = -1;
  /** Tests (-Dv4room.auto=seed): this side's steps chosen by RandomPlayer, as a player would make them. */
  final Random auto = System.getProperty("v4room.auto") == null ? null : new Random(Long.getLong("v4room.auto"));
  int autoSteps; boolean autoDrew; long othersSince;
  void autoStep() throws Exception {
    if (auto == null) return;
    if (!started) {   // (the other player's game is given a while to arrive before the deal)
      if (others.isEmpty()) othersSince = 0; else if (othersSince == 0) othersSince = System.currentTimeMillis();
      if (!autoDrew && p.g != null && othersSince > 0 && System.currentTimeMillis() - othersSince > 40_000) { autoDrew = true; draw(); }
      return;
    }
    Decision d = p.g.decision();
    if (d == null || d.side != ue || standAt == p.g.historySize() && d.kind == Decision.Kind.RESPOND || p.g.phase() == Game.Phase.OVER || autoSteps >= Integer.getInteger("v4room.autoMax", 300)) return;
    Game c = p.g.copy(); if (c == null) return;
    Action x = new RandomPlayer(auto).choose(c);
    if (x == null) return;
    if (x.type == Action.Type.RESPOND && x.arg(0) != null && x.arg(0).startsWith("FIRST_STRIKE") && c.active() != ue)   // (not yet against a v4.3 attacker)
      x = new Action(Action.Type.RESPOND, d.options.contains("STAND") ? "STAND" : d.options.contains("NONE") ? "NONE" : d.options.get(0));
    try { c.apply(x); } catch (RuntimeException e) { return; }
    List<String> h = c.encodedHistory();
    autoSteps++;
    input("ACT " + h.get(h.size() - 1));
  }

  @Override public void idle() throws Exception {
    if (resync && started) { tick(); return; }   // a step the room did not take was dropped: read again now
    autoStep();
    if (!started) return;
    Game g = p.g; Decision d = g.decision();
    boolean react = d != null && d.kind == Decision.Kind.RESPOND, bb = d != null && d.kind == Decision.Kind.BATTLE_BACK;
    if (d == null || d.side == ue || g.active() != ue || !react && !bb) { waitAt = -1; return; }
    if (waitAt != g.historySize()) { waitAt = g.historySize(); waitSince = System.currentTimeMillis(); return; }
    long now = System.currentTimeMillis();
    if (now - waitSince < (bb ? BB_MS : REACT_MS) || bb && now - logMoved < BB_MS) return;
    Action x = bb ? new Action(Action.Type.RESPOND, "NO_BATTLE_BACK") : new Action(Action.Type.RESPOND, d.options.contains("STAND") ? "STAND" : d.options.contains("NONE") ? "NONE" : d.options.get(0));
    Game c = g.copy(); if (c == null) return;
    try { c.apply(x); } catch (RuntimeException e) { waitAt = -1; return; }
    List<String> h = c.encodedHistory(); String enc = h.get(h.size() - 1);
    if (bb) { p.as(ue); p.onEdt(() -> { p.chat("* no battle back from the " + g.sideName(ue.other()) + " player: play goes on"); return null; }); }
    waitAt = -1;
    V4Rooms.say("act " + enc);   // UE takes it too
    input("ACT *" + enc);
  }

  static String core(String enc) { StringBuilder b = new StringBuilder(); for (String x : enc.split("\\|")) if (!x.startsWith("~")) b.append(x).append('|'); return b.toString(); }
  /** a is the start of b, step by step (what was done, not how it was recorded). */
  static boolean prefix(List<String> a, List<String> b) {
    if (a.size() > b.size()) return false;
    for (int i = 0; i < a.size(); i++) if (!core(a.get(i)).equals(core(b.get(i)))) return false;
    return true;
  }

  Game game(List<String> h) {
    try { return Game.replay(Scenario.parse(text()), h); } catch (RuntimeException e) { V4Rooms.say("note bridge: the reading does not replay: " + e.getMessage()); return null; }
  }
  String text() { return ccaue.ui.Scenarios.text(code); }

  V4Replay.Result read() throws Exception {
    live.snapshot();
    if (!Files.isRegularFile(out)) return null;
    V4Log log = V4Log.read(Files.readAllBytes(out));
    if (code == null) code = V4Replay.identify(log, ccaue.ui.Scenarios.all());   // a room a v4.3 player opened: its battle, from its board
    if (code == null) return null;
    return V4Replay.live(log, code, text(), ue, queue);
  }

  /** The whole game for UE: the scenario's code, then the history, one step a line. */
  void state(List<String> h, String kind) throws java.io.IOException {
    Path f = work.resolve("state-" + (++reads) + ".txt");
    StringBuilder b = new StringBuilder("SCENARIO ").append(code).append('\n');
    for (String x : h) b.append("H ").append(x).append('\n');
    Files.write(f, b.toString().getBytes(StandardCharsets.UTF_8));
    V4Rooms.say(kind + " " + f);
  }
}
