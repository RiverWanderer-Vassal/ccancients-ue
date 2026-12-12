// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;

import java.awt.Component;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;

/**
 * Choices at a click (Mark, 22 Nov 2026: "if a general clicks on an ordered unit or leader in a boundary hex, a prompt
 * could ask remove order or switch to XXXX section"; for a unit with an attached leader "order leader, order unit or
 * both"): a small menu at the pointer, its lines and their actions supplied by the game. With one line the action is
 * taken at once, without a menu. No game types here: a candidate for cc-ue-core (docs/seeding.md).
 */
public final class ClickChoices {
  private final List<String> labels = new ArrayList<>();
  private final List<Runnable> acts = new ArrayList<>();
  private final String title;
  public ClickChoices(String title) { this.title = title; }
  public ClickChoices add(String label, Runnable act) { labels.add(label); acts.add(act); return this; }
  public int size() { return labels.size(); }
  public List<String> labels() { return new ArrayList<>(labels); }
  /** The test harness takes a line by its place, as a click on it would. */
  public void choose(int i) { acts.get(i).run(); }
  /** Show the menu at (x, y) on c, or take the only line at once; false if there is nothing to choose. */
  public boolean show(Component c, int x, int y) {
    if (labels.isEmpty()) return false;
    if (labels.size() == 1) { acts.get(0).run(); return true; }
    if (Hook.chooser != null) { Hook.chooser.accept(this); return true; }
    JPopupMenu m = new JPopupMenu(title);
    if (title != null && !title.isEmpty()) { JMenuItem t = new JMenuItem(title); t.setEnabled(false); m.add(t); m.addSeparator(); }
    for (int i = 0; i < labels.size(); i++) { final int k = i; JMenuItem it = new JMenuItem(labels.get(i)); it.addActionListener(e -> acts.get(k).run()); m.add(it); }
    m.show(c, x, y);
    return true;
  }
  /** Headless tests: where a menu would be shown. */
  public static final class Hook { public static java.util.function.Consumer<ClickChoices> chooser; }
}
