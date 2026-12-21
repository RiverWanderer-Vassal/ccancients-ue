// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.vassal;

import java.awt.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.List;
import javax.swing.*;
import VASSAL.build.GameModule;
import VASSAL.build.module.PlayerRoster;
import VASSAL.build.module.PredefinedSetup;
import VASSAL.counters.*;

/**
 * Probes the classic CCA v4.3 module through V4Driver, for writing CCA's V4Play: opens it, starts a scenario's set-up as
 * Player 1, deals with the hand window's own button, rolls steered dice, and dumps the pieces, their menus, the hands
 * and the chat.
 *   xvfb-run -a java -Duser.home=/tmp/v4home -cp "build/mod:build/h:$V/*" ccaue.vassal.V4Probe CCAncientsV4-3-34.vmod 001 out.txt
 */
public class V4Probe extends ccue.legacy.V4Driver {
  V4Probe(Path mod) { super(mod, System.out); }
  @Override protected String playerName() { return "Probe One"; }

  public static void main(String[] a) throws Exception {
    V4Probe p = new V4Probe(Paths.get(a[0]));
    try { p.run(a.length > 1 ? a[1] : "001", a.length > 2 ? a[2] : "/tmp/v4probe.txt"); }
    catch (Throwable t) { t.printStackTrace(System.out); }
    System.out.flush(); Runtime.getRuntime().halt(0);
  }

  void run(String code, String out) throws Exception {
    startVassal();
    PredefinedSetup ps = null;
    for (PredefinedSetup x : gm.getAllDescendantComponentsOf(PredefinedSetup.class)) if (!x.isMenu() && (code + ".vsav").equals(x.getFileName())) ps = x;
    if (ps == null) throw new IOException("no set-up " + code);
    wizardSide = System.getProperty("seat", "Player 2");
    final PredefinedSetup s = ps; SwingUtilities.invokeLater(s::launch);
    for (int i = 0; i < 600 && !(gm.getGameState().isGameStarted() && wizardDone); i++) Thread.sleep(200);
    int last = -1, same = 0;
    for (int i = 0; i < 300 && same < 10; i++) { Thread.sleep(300); int n = (Integer) onEdt(() -> pieces(map("Main Map")).size()); same = n == last ? same + 1 : 0; last = n; }
    note("loaded " + ps.getAttributeValueString(PredefinedSetup.NAME) + " as " + PlayerRoster.getMySide());
    StringBuilder sb = new StringBuilder();
    dumpButtons(sb, "after load");
    pressTool(wizardSide + " (" + ("Player 1".equals(wizardSide) ? "top" : "bottom") + " edge)");   // the side's card icon shows its hand window
    waitQuiet(1500);
    props(sb, "before deal");
    AbstractButton deal = findTip(map(wizardSide + "'s Hand").getToolBar(), "Deal hands");
    sb.append("deal button: ").append(deal == null ? "none" : "enabled=" + deal.isEnabled() + " showing=" + deal.isShowing()).append('\n');
    pressTip(map(wizardSide + "'s Hand"), "Deal hands");
    waitQuiet(3000);
    chat(sb, "after deal");
    props(sb, "after deal");
    dumpMaps(sb, "after deal");
    // dice: one roll of six dice steered 0..5, to read v4.3's faces by number
    for (int i = 0; i < 6; i++) rng.queue.add(i);
    pressTool("6 dice");
    waitQuiet(2000);
    chat(sb, "after 6 dice steered 0..5");
    try (Writer w = new OutputStreamWriter(new FileOutputStream(out), "UTF-8")) { w.write(sb.toString()); }
    note("wrote " + out);
  }

  void props(StringBuilder sb, String when) throws Exception {
    onEdt(() -> {
      sb.append("== props ").append(when).append(':');
      for (String k : new String[] { "gDrawDeck", "gStartCmdP1", "gStartCmdP2", "autoDrawOFF", "activeSide", "gActiveSide", "PlayerSide", "gGameStarted", "gL" }) sb.append(' ').append(k).append('=').append(gm.getProperty(k));
      for (String d : new String[] { "Draw Deck", "Discard Pile" }) { Deck x = deck(d); sb.append(" [").append(d).append(' ').append(x == null ? -1 : x.getPieceCount()).append(']'); }
      sb.append('\n');
      return null;
    });
  }
  int chatAt;
  void chat(StringBuilder sb, String when) throws Exception {
    String t = (String) onEdt(() -> { javax.swing.text.JTextComponent c = chatPane(); return c == null ? "" : c.getText(); });
    String[] ls = t.replaceAll("(?s)<head>.*?</head>", "").replaceAll("<[^>]*>", "").replace("&#160;", " ").replace("&lt;", "<").replace("&gt;", ">").split("\n");
    List<String> lines = new ArrayList<>(); for (String l : ls) if (!l.trim().isEmpty()) lines.add(l.trim());
    sb.append("== chat ").append(when).append('\n');
    for (int i = Math.min(chatAt, lines.size()); i < lines.size(); i++) sb.append("  ").append(lines.get(i)).append('\n');
    chatAt = lines.size();
  }
  void dumpMaps(StringBuilder sb, String when) throws Exception {
    onEdt(() -> {
      sb.append("== maps ").append(when).append('\n');
      for (VASSAL.build.module.Map m : VASSAL.build.module.Map.getMapList()) {
        List<GamePiece> ps = pieces(m);
        sb.append("MAP ").append(m.getMapName()).append(' ').append(ps.size()).append('\n');
        if (m.getMapName().equals("Main Map")) continue;
        for (GamePiece q : ps) sb.append("  ").append(name(q)).append(" @").append(q.getPosition().x).append(',').append(q.getPosition().y).append(" | ").append(describeKeys(q)).append('\n');
      }
      return null;
    });
  }
  void dumpButtons(StringBuilder sb, String when) throws Exception {
    onEdt(() -> {
      sb.append("== map toolbars ").append(when).append('\n');
      for (VASSAL.build.module.Map m : VASSAL.build.module.Map.getMapList()) {
        sb.append("MAP ").append(m.getMapName()).append('\n');
        tb(m.getToolBar(), sb);
      }
      return null;
    });
  }
  static void tb(Container c, StringBuilder sb) {
    if (c == null) return;
    for (Component x : c.getComponents()) {
      if (x instanceof AbstractButton) { AbstractButton b = (AbstractButton) x; String tip = b.getToolTipText(); sb.append("  [").append(b.getText()).append("] tip=").append(tip == null ? "" : tip.replaceAll("<[^>]*>", "")).append(b.isEnabled() ? "" : " (off)").append('\n'); }
      if (x instanceof Container) tb((Container) x, sb);
    }
  }
}
