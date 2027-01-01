// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.vassal;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;

import VASSAL.build.GameModule;
import VASSAL.build.module.BasicLogger;
import VASSAL.command.Command;
import ccue.legacy.V4Live;

/**
 * The hidden player's own commands kept in the room's log (core's V4Rooms.ownCommands does it with a plain Logger in
 * Vassal's place, but Vassal's decks ask GameModule.getBasicLogger(), which is then null: a card discarded to v4.3's
 * Discard Pile failed, local bridge test 22 Dec 2026). Here Vassal's logger is a BasicLogger still: a copy of its own,
 * which notes each command this player makes first. A command the room forwarded is left to V4Live's listener.
 * Possibly core: V4Rooms.ownCommands should do the same.
 */
final class OwnLogger extends BasicLogger {
  final V4Live live;
  OwnLogger(V4Live live) { this.live = live; }
  /** The one installed (the hidden player's). */
  static volatile OwnLogger current;
  /** This player's own commands, in order: a step of the UE player's is taken back by undoing its own (the Back button). */
  final java.util.List<Command> mine = new java.util.ArrayList<>();
  boolean undoing;

  @Override public void log(Command c) {
    boolean forwarded = false;
    for (StackTraceElement e : new Throwable().getStackTrace()) if (e.getClassName().startsWith("VASSAL.chat.CommandDecoder")) { forwarded = true; break; }
    if (!forwarded) { live.own(c); if (!undoing) synchronized (mine) { mine.add(c); } }
    super.log(c);
  }
  int mark() { synchronized (mine) { return mine.size(); } }
  /** Takes back this player's own commands from mark on, last first, as Vassal's Undo does (on the EDT): each undo is
   *  done here, sent to the room and kept in the room's log. Never another player's: Vassal's own Undo takes back the
   *  last command logged, which may be the other player's. Returns how many were taken back. */
  int undoTo(int mark) {
    java.util.List<Command> back;
    synchronized (mine) { back = new java.util.ArrayList<>(mine.subList(Math.min(mark, mine.size()), mine.size())); mine.subList(Math.min(mark, mine.size()), mine.size()).clear(); }
    int n = 0;
    undoing = true;
    try {
      for (int i = back.size() - 1; i >= 0; i--) {
        Command u = back.get(i).getUndoCommand();
        if (u == null || u.isNull()) continue;
        Command c = new UndoCommand(true).append(u).append(new UndoCommand(false));
        c.execute();
        GameModule.getGameModule().getServer().sendToOthers(c);
        log(c);
        n++;
      }
    } finally { undoing = false; }
    return n;
  }

  static void install(GameModule gm, V4Live live) throws Exception {
    BasicLogger was = gm.getBasicLogger();
    OwnLogger mine = new OwnLogger(live);
    // through core's one door to Vassal (VassalHooks, core v0.226.0 register vassal.oneDoor): every field of Vassal's logger
    // copied into ours, then ours put in its place
    for (Class<?> k = BasicLogger.class; k != null && k != Object.class; k = k.getSuperclass())
      for (Field f : k.getDeclaredFields()) {
        if (Modifier.isStatic(f.getModifiers())) continue;
        ccue.vassal.VassalHooks.set(mine, k.getName(), f.getName(), ccue.vassal.VassalHooks.get(was, k.getName(), f.getName()));
      }
    if (!ccue.vassal.VassalHooks.set(gm, "VASSAL.build.GameModule", "logger", mine)) throw new IllegalStateException("GameModule.logger");
    current = mine;
  }
}
