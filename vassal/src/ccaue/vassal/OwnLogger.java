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

  @Override public void log(Command c) {
    boolean forwarded = false;
    for (StackTraceElement e : new Throwable().getStackTrace()) if (e.getClassName().startsWith("VASSAL.chat.CommandDecoder")) { forwarded = true; break; }
    if (!forwarded) live.own(c);
    super.log(c);
  }

  static void install(GameModule gm, V4Live live) throws Exception {
    BasicLogger was = gm.getBasicLogger();
    OwnLogger mine = new OwnLogger(live);
    for (Class<?> k = BasicLogger.class; k != null && k != Object.class; k = k.getSuperclass())
      for (Field f : k.getDeclaredFields()) {
        if (Modifier.isStatic(f.getModifiers())) continue;
        f.setAccessible(true); f.set(mine, f.get(was));
      }
    Field lf = GameModule.class.getDeclaredField("logger"); lf.setAccessible(true); lf.set(gm, mine);
  }
}
