// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.vassal;
import ccue.vassal.RoomLink;
import ccue.vassal.ServerPlay;
import java.util.ArrayList;
import java.util.List;

/** The harnesses' look into core's ServerPlay (v0.240.0): the room's actions as this seat reads them, and the moves the
 *  room holds (a finished hidden-hands game's card record stays on each computer). */
final class ServerLook {
  static Object field(ServerPlay s, String name) throws Exception { java.lang.reflect.Field f = ServerPlay.class.getDeclaredField(name); f.setAccessible(true); return f.get(s); }
  static List<RoomLink.Action> actions(ServerPlay s) throws Exception {
    return s.link().actions(0, (String) field(s, "seat"), (RoomLink.SeatToken) field(s, "token"));
  }
  static List<String> held(List<String> h) {
    int n = h.size(); while (n > 0 && h.get(n - 1).startsWith("NOTE|" + ccaue.engine.HiddenHands.PUBLISH + "|")) n--;
    return n == h.size() ? h : new ArrayList<>(h.subList(0, n));
  }
}
