// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.vassal;

import java.awt.Component;
import java.awt.Container;
import javax.swing.JToolBar;
import javax.swing.SwingUtilities;

/**
 * No toolbar and no chat off the battlefield (the pre-game bar standard, from CCN UE's PreGameBar; Mark 9, 12 and 13 Dec
 * 2026: "I don't think we want the buttons, or the chat window on the start screen, do we ?", "nor on the browser",
 * the Display… bar "pointless. drop it"). While the Start Screen or the scenario browser shows, the module's toolbar
 * (Vassal's own buttons with it) is hidden, and the chat too, docked or in its own window; the battlefield brings both
 * back as they were. Plain Swing, no game types: the same as CCN's, which core may take (docs/seeding.md).
 */
final class PreGameBar {
  private PreGameBar() { }
  static JToolBar toolbar;
  static boolean on;
  /** The card now showing: "game" is the battlefield, anything else is off it. */
  static void card(JToolBar tb, String name) {
    toolbar = tb; on = !"game".equals(name);
    if (SwingUtilities.isEventDispatchThread()) apply(); else SwingUtilities.invokeLater(PreGameBar::apply);
  }
  static void apply() {
    ccue.ui.ChatPlace.offBoard(on);   // no chat off the battlefield: core takes it out and puts it back as it was (v0.191.0)
    if (toolbar != null && toolbar.isVisible() == on) {
      toolbar.setVisible(!on);
      Container tp = toolbar.getParent(); if (tp != null) { tp.revalidate(); tp.repaint(); }
    }
  }
  static Component named(Container c, String name) {
    if (name.equals(c.getName())) return c;
    for (Component k : c.getComponents()) {
      if (name.equals(k.getName())) return k;
      if (k instanceof Container) { Component f = named((Container) k, name); if (f != null) return f; }
    }
    return null;
  }
}
