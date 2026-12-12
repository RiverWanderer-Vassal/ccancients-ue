// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;

import java.awt.*;
import java.io.File;
import java.util.List;
import javax.swing.*;

/**
 * What was saved, and where (Mark, 21 Nov 2026: "advise the player what is happening - with an "open" option, which opens
 * in the OS default program"): a line saying what was done, the folder, then each file with an Open button that opens it
 * in the computer's own program for it, and Show in folder. Modeless, over the module's window.
 *
 * Possibly core: it holds no game types (the game supplies the words).
 */
public final class SavedFiles {
  private SavedFiles() {}
  /** A file named by its kind: "Web page" for Report.html, "Text" for .txt, "Video" for .mp4 (Mark, 25 Nov 2026: "Web Page;
   *  text; Video not just Report"), from ui.saved.kind.<extension>; with no such key "Report (ext)"; no extension, as it is. */
  static String typed(String name) {
    int d = name.lastIndexOf('.'); if (d <= 0) return name;
    String ext = name.substring(d + 1).toLowerCase(java.util.Locale.ROOT), key = "ui.saved.kind." + ext;
    return I18n.has(key) ? I18n.t(key) : name.substring(0, d) + " (" + ext + ")";
  }
  /** Show it; {@code then} runs when it is closed (null: nothing). */
  public static JDialog show(Component owner, String title, String message, List<File> files, Runnable then) { return show(owner, title, message, files, then, false); }
  /** As above; {@code byType}: each file named by its kind rather than its name, "Web page" for Report.html
   *  (Mark, 25 Nov 2026: the report's summary names them so; the files keep their own names). */
  public static JDialog show(Component owner, String title, String message, List<File> files, Runnable then, boolean byType) {
    if (GraphicsEnvironment.isHeadless()) { if (then != null) then.run(); return null; }
    Window w = owner == null ? null : (owner instanceof Window ? (Window) owner : SwingUtilities.getWindowAncestor(owner));
    JDialog d = new JDialog(w, title, Dialog.ModalityType.MODELESS);
    d.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
    if (then != null) d.addWindowListener(new java.awt.event.WindowAdapter() { @Override public void windowClosed(java.awt.event.WindowEvent e) { then.run(); } });
    JPanel p = new JPanel(new BorderLayout(0, 10)); p.setBorder(BorderFactory.createEmptyBorder(14, 16, 12, 16));
    JLabel m = new JLabel("<html><div style='width:420px'>" + esc(message).replace("\n", "<br>") + "</div></html>");
    m.setFont(m.getFont().deriveFont(Font.BOLD, 13.5f)); p.add(m, BorderLayout.NORTH);
    JPanel rows = new JPanel(new GridBagLayout());
    GridBagConstraints c = new GridBagConstraints(); c.insets = new Insets(2, 0, 2, 8); c.anchor = GridBagConstraints.WEST;
    File folder = null; int y = 0;
    for (File f : files) {
      if (f == null) continue;
      if (folder == null) folder = f.getAbsoluteFile().getParentFile();
      c.gridy = y++; c.gridx = 0; c.weightx = 1; c.fill = GridBagConstraints.HORIZONTAL;
      JLabel n = new JLabel(byType ? typed(f.getName()) : f.getName()); n.setToolTipText(f.getAbsolutePath()); rows.add(n, c);
      c.gridx = 1; c.weightx = 0; c.fill = GridBagConstraints.NONE;
      JButton open = new ccue.ui.ReadableButton(I18n.t("ui.saved.open")); open.setToolTipText(I18n.t("ui.saved.openTip"));
      ccue.ui.FrontDoor.available(open, f.exists(), null); open.addActionListener(e -> open(f)); rows.add(open, c);
    }
    JPanel mid = new JPanel(new BorderLayout(0, 6)); mid.add(rows, BorderLayout.NORTH);
    if (folder != null) {
      JLabel where = new JLabel("<html><div style='width:420px'>" + esc(I18n.t("ui.saved.where", folder.getPath())) + "</div></html>");
      where.setFont(where.getFont().deriveFont(Font.PLAIN, 11.5f)); mid.add(where, BorderLayout.CENTER);
    }
    p.add(mid, BorderLayout.CENTER);
    JPanel b = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
    final File dir = folder;
    if (dir != null) { JButton show = new ccue.ui.ReadableButton(I18n.t("ui.film.show")); show.addActionListener(e -> open(dir)); b.add(show); }
    JButton close = new ccue.ui.ReadableButton(I18n.t("ui.bug.close")); close.addActionListener(e -> d.dispose()); b.add(close);
    d.getRootPane().setDefaultButton(close);
    p.add(b, BorderLayout.SOUTH);
    d.setContentPane(p); d.pack(); d.setLocationRelativeTo(owner); d.setVisible(true);
    return d;
  }
  public static JDialog show(Component owner, String title, String message, List<File> files) { return show(owner, title, message, files, null); }
  /** Opens a file in the computer's own program for it (a folder in the file browser). */
  public static void open(File f) {
    try { Desktop.getDesktop().open(f); }
    catch (Exception e) { JOptionPane.showMessageDialog(null, I18n.t("ui.saved.cannotOpen", f.getAbsolutePath(), String.valueOf(e.getMessage()))); }
  }
  static String esc(String s) { return s.replace("&", "&amp;").replace("<", "&lt;"); }
}
