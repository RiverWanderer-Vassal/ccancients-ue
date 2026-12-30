// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;

import java.awt.AWTEvent;
import java.awt.Toolkit;
import java.awt.event.MouseEvent;
import javax.swing.JComponent;
import javax.swing.SwingUtilities;
import javax.swing.ToolTipManager;

/**
 * Hover text stays up while the pointer is on the control (core standard "Hover text stays", register tooltip.stays;
 * as CCN UE's status bar): on entering any of this module's controls that has hover text, Swing's dismiss delay is
 * raised to at least 20 seconds, and put back as it was on leaving. Vassal's own windows are not touched.
 */
public final class TooltipStay {
  private TooltipStay() { }
  static final int STAY_MS = 20000;
  static int was = -1;
  static boolean installed;
  public static void install() {
    if (installed) return; installed = true;
    Toolkit.getDefaultToolkit().addAWTEventListener(e -> {
      if (!(e instanceof MouseEvent) || !(e.getSource() instanceof JComponent)) return;
      JComponent c = (JComponent) e.getSource();
      ToolTipManager tm = ToolTipManager.sharedInstance();
      if (e.getID() == MouseEvent.MOUSE_ENTERED && c.getToolTipText() != null && ours(c)) {
        if (was < 0) was = tm.getDismissDelay();
        tm.setDismissDelay(Math.max(was, STAY_MS));   // ToolTipManager's own call: setDismissDelay
      } else if (e.getID() == MouseEvent.MOUSE_EXITED && was >= 0) { tm.setDismissDelay(was); was = -1; }
    }, AWTEvent.MOUSE_EVENT_MASK);
  }
  /** A control of this module (its classes, or a core one inside the module's panels). */
  static boolean ours(JComponent c) {
    for (java.awt.Component p = c; p != null; p = p.getParent()) {
      String n = p.getClass().getName();
      if (n.startsWith("ccaue.") || n.startsWith("ccue.")) return true;
    }
    return SwingUtilities.getWindowAncestor(c) instanceof javax.swing.JDialog && SwingUtilities.getWindowAncestor(c).getClass().getName().startsWith("cc");
  }
}
