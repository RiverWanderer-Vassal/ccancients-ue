// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.vassal;

import java.awt.Component;
import java.awt.Container;
import java.awt.Window;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.swing.JDialog;
import javax.swing.JSplitPane;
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
  /** The chat parts hidden here, shown again on the battlefield. */
  static final List<Component> hiddenHere = new ArrayList<>();
  static final Map<JSplitPane, Integer> dividers = new HashMap<>();

  /** The card now showing: "game" is the battlefield, anything else is off it. */
  static void card(JToolBar tb, String name) {
    toolbar = tb; on = !"game".equals(name);
    ccue.ui.ChatPlace.offBoard = on;   // Window › Chat greyed and F4 idle off the battlefield (core v0.158.0)
    if (SwingUtilities.isEventDispatchThread()) apply(); else SwingUtilities.invokeLater(PreGameBar::apply);
  }
  static void apply() {
    if (toolbar != null && toolbar.isVisible() == on) {
      toolbar.setVisible(!on);
      Container tp = toolbar.getParent(); if (tp != null) { tp.revalidate(); tp.repaint(); }
    }
    if (on) {
      for (Window w : Window.getWindows()) {
        if (!w.isShowing()) continue;
        Component box = named(w, "ccue.chatBox");
        if (box == null) continue;
        if (w instanceof JDialog) { w.setVisible(false); hiddenHere.add(w); }   // the chat in its own window
        else if (box.isVisible()) {
          box.setVisible(false); hiddenHere.add(box);
          Container p = box.getParent();
          if (p instanceof JSplitPane) { JSplitPane sp = (JSplitPane) p; dividers.put(sp, sp.getDividerSize()); sp.setDividerSize(0); }   // no bare divider
          if (p != null) { p.revalidate(); p.repaint(); }
        }
      }
    } else if (!hiddenHere.isEmpty()) {
      for (Component c : hiddenHere) { c.setVisible(true); Container p = c.getParent(); if (p != null) { p.revalidate(); p.repaint(); } }
      hiddenHere.clear();
      for (Map.Entry<JSplitPane, Integer> e : dividers.entrySet()) e.getKey().setDividerSize(e.getValue());
      dividers.clear();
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
