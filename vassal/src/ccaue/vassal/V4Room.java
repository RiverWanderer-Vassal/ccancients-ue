// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.vassal;

import java.nio.file.*;
import java.util.*;
import java.util.regex.Pattern;

import VASSAL.chat.ChatServerConnection;
import ccaue.engine.*;
import ccue.engine.Side;
import ccue.legacy.*;
import ccaue.legacy.V4Log;
import ccaue.legacy.V4Replay;

/**
 * The hidden v4.3 player in a room (CCA UE against a player of the classic CCA v4.3 module; Mark, 21 Dec 2026: "kick it
 * off for CCAUE / CCA v4.3 integration"). Run in its own Java (core's V4Child): opens the certified v4.3 module out of
 * sight, connects to the Vassal server under v4.3's module name, opens the room and sets the battle up from v4.3's own New
 * Game menu with the UE player's seat (-Dv4room.host=&lt;scenario&gt;), or joins a room a v4.3 player opened
 * (-Dv4room.join) and takes the seat -Dv4room.side; then keeps the room's log and runs the bridge ({@link V4Bridge}) until
 * the stop file appears.
 * <pre>V4Room &lt;v4.3 .vmod&gt; &lt;player name&gt; &lt;room&gt; &lt;out .vlog&gt; &lt;stop file&gt;
 *   -Dv4room.side=TOP|BOTTOM  -Dv4room.host=&lt;code&gt; | -Dv4room.join=true  [-Dv4room.server=host:port] [-Dv4room.secretFile=f]</pre>
 */
public final class V4Room {
  public static void main(String[] a) throws Exception {
    if (a.length < 5) { System.out.println("usage: V4Room <v4.3 .vmod> <player name> <room> <out .vlog> <stop file>"); System.exit(64); }
    int code = 0;
    try { run(Paths.get(a[0]), a[1], a[2], Paths.get(a[3]), Paths.get(a[4])); }
    catch (Throwable t) { V4Rooms.say("FAILED " + t); t.printStackTrace(System.out); code = 1; }
    System.out.flush();
    Runtime.getRuntime().halt(code);
  }

  /** What a v4.3 command reveals, for core's Restore: dice, or a card drawn (an Undo never takes those back). */
  static final V4Restore.Reveals REVEALS = V4Restore.patterns(Pattern.compile("rolls \\d+ dic?e?:"),
      Pattern.compile(" draws a Command Card| reshuffles | deals starting hands"), Pattern.compile(" draws a Command Card| deals starting hands"), null);

  /** Watching a room (-Dv4room.watch, as CCN's V4Watch): in as an observer, no seat taken; the room's log kept, and
   *  "log n" said each time it moves on, for UE's turn reader. Nothing is done in the room. */
  static void watch(Path v4mod, String name, String roomName, Path out, Path stop) throws Exception {
    V4Play p = new V4Play(v4mod, out, System.out);
    String pw = V4Rooms.readSecret("v4room.secretFile");
    if (pw != null) p.secret(pw);
    p.wizardWatch();
    p.start();
    ChatServerConnection server = V4Rooms.connect(p, name, System.getProperty("v4room.server"));
    V4Rooms.join(p, server, roomName, p::boardCount);
    V4Rooms.say("synched");
    V4Live live = new V4Live(p.module(), out);
    live.begin(); live.snapshot(); V4Rooms.say("log 0");
    V4RoomLoop.run(p, server, live, stop, null);
  }

  static void run(Path v4mod, String name, String roomName, Path out, Path stop) throws Exception {
    if (Boolean.getBoolean("v4room.watch")) { watch(v4mod, name, roomName, out, stop); return; }
    Side ue = Side.valueOf(System.getProperty("v4room.side", "BOTTOM"));
    String host = System.getProperty("v4room.host");
    V4Play p = new V4Play(v4mod, out, System.out);
    p.bridge = ue;
    String pw = V4Rooms.readSecret("v4room.secretFile");
    if (pw != null) p.secret(pw);
    String code = host;
    if (code != null) {   // the battle UE opens the room with
      String text = ccaue.ui.Scenarios.text(code);
      if (text == null) throw new java.io.IOException("no scenario " + code);
      Game g0 = new Game(Scenario.parse(text), new Random());
      g0.start();
      p.use(code, text, Collections.singletonList(g0.encodedHistory().get(0)));
    }
    p.playerName.put(ue, name); p.playerId.put(ue, p.secret());
    p.start();
    ChatServerConnection server = V4Rooms.connect(p, name, System.getProperty("v4room.server"));
    V4Live live = new V4Live(p.module(), out);
    if (host != null) {
      // (a connection just made may still be on its way into the Main Room, which then takes it out of the new room
      // again: tried once more; seen on a private test server, 22 Dec 2026; possibly core)
      try { V4Rooms.open(p, server, roomName); }
      catch (java.io.IOException e) { if (!String.valueOf(e.getMessage()).startsWith("could not open")) throw e; Thread.sleep(3000); V4Rooms.open(p, server, roomName); }
      p.loadSetup();
      p.seats();
      p.matchPieces();
      V4Rooms.say("hosting " + code);
    } else {   // a room a v4.3 player opened: their battle, this player's seat taken as the game arrives
      p.seatWanted(ue);
      V4Rooms.join(p, server, roomName, p::boardCount);
      String mine = V4Rooms.mySide(p);
      if (mine == null || !mine.equals(V4Play.seat(ue))) throw new java.io.IOException("SEAT_TAKEN " + V4Play.seat(ue) + " (" + mine + ")");
      live.begin(); live.snapshot();
      code = V4Replay.identify(V4Log.read(Files.readAllBytes(out)), ccaue.ui.Scenarios.all());
      if (code == null) throw new java.io.IOException("NOT_A_BATTLE");
      String text = ccaue.ui.Scenarios.text(code);
      Game g0 = new Game(Scenario.parse(text), new Random());
      g0.start();
      p.use(code, text, Collections.singletonList(g0.encodedHistory().get(0)));
      p.playerName.put(ue, name); p.playerId.put(ue, p.secret());
      p.seats();
      p.matchPieces();
      V4Rooms.say("seated " + ue + " " + code);
    }
    if (host != null) live.begin();
    OwnLogger.install(p.module(), live);   // what this player does goes into the room's log too
    if (host != null) V4Rooms.lock(p, server, false);   // ready: the v4.3 player may come in
    if (!Boolean.getBoolean("v4room.noRestore")) new V4Restore(p.module(), live, REVEALS, s -> V4Rooms.say(s)).begin();   // an undone draw or roll is put back
    live.snapshot(); V4Rooms.say("log 0");
    V4Bridge bridge = new V4Bridge(p, live, out, ue, code);
    bridge.state(p.g.encodedHistory(), "preview");   // the battle on UE's board at once, before the hands are dealt (as CCN)
    Thread t = new Thread(() -> { while (true) { try { bridge.others = V4Rooms.others(server); Thread.sleep(1000); } catch (Exception e) { return; } } }, "v4room-others");
    t.setDaemon(true); t.start();
    V4RoomLoop.run(p, server, live, stop, bridge);
  }
}
