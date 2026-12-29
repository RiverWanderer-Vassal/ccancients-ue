// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.vassal;

import ccaue.engine.*;
import ccaue.ui.I18n;
import ccue.engine.Side;
import ccue.vassal.OfferChannel;
import VASSAL.build.GameModule;
import VASSAL.chat.ChatServerConnection;
import VASSAL.chat.Player;
import VASSAL.chat.Room;
import java.awt.Component;
import java.io.File;
import java.util.*;
import java.util.List;
import javax.swing.*;

/**
 * Find an opponent (core OfferScreen, v0.145.0, standard "Offer and Join"; from CCN UE, Mark, 28 Dec 2026): the battle on
 * the board goes up in every place ticked that can play it, UE players (a room of its own on the Vassal server, as Where ›
 * Online) and v4.3 players (a v4.3 room through the live bridge, {@link LegacyRooms}); the first opponent to arrive takes
 * it and the other places stop looking. Each place's tick is remembered between sessions.
 */
final class OfferWindow extends ccue.vassal.OfferScreen<Scenario> {
  /** Every place this player can look in. */
  static List<OfferChannel<Scenario>> channels() {
    List<OfferChannel<Scenario>> l = new ArrayList<>();
    if (GameModule.getGameModule() != null && GameModule.getGameModule().getServer() != null && !Lobby.direct()) l.add(new UeChannel());
    if (!ccaue.ui.Edition.LITE && v43() != null) l.add(new V43Channel());
    return l;
  }
  /** The v4.3 module (LegacyRooms.v43Module reads the module library: looked for at most once a minute). */
  private static File v43; private static long v43At;
  static synchronized File v43() {
    long now = System.currentTimeMillis();
    if (now - v43At > 60000) { v43 = LegacyRooms.v43Module(); v43At = now; }
    return v43;
  }
  /** Can any place play this battle with the player at this side (BOTTOM 0, TOP 1)? */
  static boolean any(Scenario sc, int side) {
    for (OfferChannel<Scenario> c : channels()) if (c.canPlay(sc, side)) return true;
    return false;
  }
  // the unticked places, by id, in the module's own settings (hidden)
  static VASSAL.configure.StringConfigurer offPref() {
    GameModule gm = GameModule.getGameModule(); if (gm == null) return null;
    VASSAL.configure.Configurer c = gm.getPrefs().getOption("ccaue.OFFER_OFF");
    if (c instanceof VASSAL.configure.StringConfigurer) return (VASSAL.configure.StringConfigurer) c;
    VASSAL.configure.StringConfigurer s = new VASSAL.configure.StringConfigurer("ccaue.OFFER_OFF", null, "");
    gm.getPrefs().addOption(null, s);
    return s;
  }
  static final Host<Scenario> HOST = new Host<Scenario>() {
    @Override public String t(String key, Object... args) { return I18n.t(key, args); }
    @Override public String name(Scenario sc) { return I18n.text().scenarioPart(sc, "name"); }
    @Override public Set<String> off() {
      VASSAL.configure.StringConfigurer s = offPref(); Set<String> o = new HashSet<>();
      if (s != null && s.getValueString() != null) for (String x : s.getValueString().split(",")) if (!x.trim().isEmpty()) o.add(x.trim());
      return o;
    }
    @Override public void setOff(Set<String> o) {
      VASSAL.configure.StringConfigurer s = offPref(); if (s == null) return;
      s.setValue(String.join(",", new TreeSet<>(o)));
      try { GameModule.getGameModule().getPrefs().save(); } catch (java.io.IOException | RuntimeException ignored) { }
    }
  };
  OfferWindow(Component owner, Scenario sc, int side) { super(owner, sc, side, channels(), HOST); }

  /** Opens the screen and puts the offer up in every place ticked. */
  static OfferWindow open(Component owner, Scenario sc, int side) {
    OfferWindow o = new OfferWindow(owner, sc, side);
    if (!o.start()) { JOptionPane.showMessageDialog(owner, I18n.t("ui.offer.none"), I18n.t("ui.offer.title"), JOptionPane.INFORMATION_MESSAGE); return null; }
    return o;
  }

  /** UE players: a room of its own on the Vassal server, as Where › Online (Lobby.host); the first player to come in is
   *  the opponent, and takes a seat at the Table as in any online game. */
  static final class UeChannel implements OfferChannel<Scenario> {
    private javax.swing.Timer watch; private String room; private boolean seated, withdrawn, wasConnected, lost, hosted;
    @Override public String id() { return "ue"; }
    @Override public String name() { return I18n.t("ui.offer.chanUE"); }
    @Override public boolean canPlay(Scenario sc, int side) { return sc != null; }
    @Override public void offer(Scenario sc, int side, Listener l) {
      CCAUEModule m = CCAUEModule.getInstance(); if (m == null) { l.failed(null); return; }
      wasConnected = Lobby.connected();
      m.hostId = GameModule.getUserId();
      javax.swing.Timer give = new javax.swing.Timer(30000, e -> { if (!hosted && !withdrawn) { withdrawn = true; l.failed(I18n.t("ui.online.notConnected")); } });   // never connected (no name given, no internet)
      give.setRepeats(false); give.start();
      Lobby.host(m.holder, m.battleName(), () -> {
        give.stop();
        if (withdrawn) { hosted = true; leave(); return; }   // stopped while still connecting: the room just made is left at once
        hosted = true;
        m.announceHost();
        if (m.table != null) m.table.newGame();   // the Table window: the opponent takes a seat, then Start
        final long since = System.currentTimeMillis();
        watch = new javax.swing.Timer(500, e -> {
          ChatServerConnection c = Lobby.chat();
          Room now = c == null || !Lobby.connected() ? null : c.getRoom();
          if (room == null) {
            if (now != null && !Lobby.lobby(now)) { room = now.getName(); l.opened(new Invitation(this, room)); ((javax.swing.Timer) e.getSource()).setDelay(1500); }
            else if (System.currentTimeMillis() - since > 15000) { stopWatch(); l.failed(I18n.t("ui.online.notConnected")); }
            return;
          }
          if (now == null || !room.equals(now.getName())) { stopWatch(); if (!seated) l.failed(I18n.t("ui.offer.leftRoom")); return; }
          List<Player> others = Lobby.others();
          if (!others.isEmpty() && !seated) { seated = true; l.seated(others.get(0).getName()); l.begun(); stopWatch(); }
        });
        watch.start();
      });
    }
    @Override public void join(Invitation inv, int side, Listener l) { l.failed(I18n.t("ui.offer.joinHere")); }
    @Override public void withdraw() { withdrawn = true; stopWatch(); if (hosted) leave(); }
    @Override public void lost() { lost = true; withdraw(); }
    /** Out of the room: off the server if this offer connected to it, or the battle is played elsewhere; else back to the
     *  Main Room. */
    private void leave() {
      ChatServerConnection s = Lobby.chat();
      if (s == null || !Lobby.connected()) return;
      if (!wasConnected || lost) { Lobby.disconnect(); return; }
      Room now = s.getRoom();
      if (now != null && Lobby.lobby(now)) return;
      try { for (Room r : s.getAvailableRooms()) if (r != null && Lobby.lobby(r)) { s.setRoom(r); return; } } catch (RuntimeException ignored) { }
    }
    private void stopWatch() { if (watch != null) { watch.stop(); watch = null; } }
  }

  /** v4.3 players: the battle hosted in a v4.3 room by UE's hidden v4.3 player ({@link LegacyRooms.Run}); the first
   *  v4.3 player to come in is the opponent. The battle comes to UE's board only once this place is chosen. */
  static final class V43Channel implements OfferChannel<Scenario> {
    private LegacyRooms.Run run; private boolean seated;
    @Override public String id() { return "v43"; }
    @Override public String name() { return I18n.t("ui.offer.chanV43"); }
    @Override public boolean canPlay(Scenario sc, int side) {
      File v4 = v43(); if (sc == null || v4 == null) return false;
      return codes(v4).contains(sc.code);
    }
    /** The battles the v4.3 module can host, worked out once for each module file (LegacyRooms.battles reads them all). */
    private static String codesKey; private static Set<String> codes = Collections.emptySet();
    static synchronized Set<String> codes(File v4) {
      String k = v4.getAbsolutePath() + ":" + v4.lastModified();
      if (!k.equals(codesKey)) { Set<String> c = new HashSet<>(); for (LegacyRooms.Battle b : LegacyRooms.battles(v4)) c.add(b.code); codes = c; codesKey = k; }
      return codes;
    }
    @Override public void offer(Scenario sc, int side, Listener l) {
      File v4 = v43(); if (v4 == null) { l.failed(null); return; }
      CCAUEModule m = CCAUEModule.getInstance();
      String room = I18n.text().scenarioPart(sc, "name");
      run = new LegacyRooms.Run(m == null ? null : m.holder, v4, room, side == 1 ? Side.TOP : Side.BOTTOM, sc.code);
      run.offer = true;
      run.onOpen = () -> l.opened(new Invitation(this, room));
      run.onPlayers = who -> { if (!seated && who != null && !who.isEmpty()) { seated = true; l.seated(who); } };
      run.onEnd = why -> { if (!seated) l.failed(why); };
      run.start();
    }
    @Override public void join(Invitation inv, int side, Listener l) { l.failed(I18n.t("ui.offer.joinHere")); }
    @Override public void withdraw() { if (run != null) run.stop(); }
    @Override public void chosen() { if (run != null) run.chosen(); }
    @Override public void lost() { if (run != null) { run.offer = true; run.stop(); } }
  }
}
