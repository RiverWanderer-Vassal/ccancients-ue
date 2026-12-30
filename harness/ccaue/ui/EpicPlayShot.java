// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;

import ccaue.engine.*;
import ccaue.engine.Decision.Kind;
import java.awt.*;
import java.util.*;
import java.util.List;
import javax.swing.*;

/** The Epic play panel (0.1.131): the hand in core order, two cards chosen with their sections, the prompt bar's buttons.
 *    java -Djava.awt.headless=true -Dccaue.art=art -Dccaue.opts=EPIC_SEQ -cp build/mod:<out> ccaue.ui.EpicPlayShot out.png [code] [seed] */
public final class EpicPlayShot {
  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccaue.art", "art"));
    SwingUtilities.invokeAndWait(() -> {
      Game g0 = new Game(Scenario.parse(Scenarios.text(a.length > 1 ? a[1] : "EPIC01")), new Random(a.length > 2 ? Long.parseLong(a[2]) : 3));
      Standalone s = new Standalone(g0); GamePanel p = s.panel = new GamePanel(s);
      p.setSize(1440, 875); Standalone.layout(p);
      ClickPlay.button(p, I18n.t("ui.panel.startGame"));
      Game g = s.game; Decision d = g.decision();
      if (d.kind != Kind.EPIC_PLAY) throw new IllegalStateException("not the card phase: " + d);
      List<Card> shown = p.hand.shown(g, d.side);
      p.hand.horizontal = !Boolean.getBoolean("column"); System.out.println("hand " + g.hand(d.side) + "\nshown " + p.hand.shown(g, d.side));
      int chosen = 0;
      for (Card c : new ArrayList<>(d.cards)) {
        if (chosen == 2) break;
        List<String> ps = p.openPlays(g, c, p.playsShown(g, c));
        if (ps.isEmpty() || ps.get(0).startsWith("A")) continue;
        ClickPlay.clickCard(p, c);
        if (p.selectedCard != null) { ClickPlay.paintHand(p); Object[] b = p.hand.playButtons.get(0); Rectangle r = (Rectangle) b[0]; p.hand.press(new Point(r.x + r.width / 2, r.y + r.height / 2), 1); }
        chosen = p.staged.size();
      }
      p.refresh(); p.refreshPrompt();
      System.out.println("staged " + p.staged.size() + " history " + g.historySize());
      java.awt.image.BufferedImage im = new java.awt.image.BufferedImage(p.getWidth(), p.getHeight(), java.awt.image.BufferedImage.TYPE_INT_RGB);
      Graphics2D gr = im.createGraphics(); p.printAll(gr); gr.dispose();
      try { javax.imageio.ImageIO.write(im, "png", new java.io.File(a[0])); } catch (java.io.IOException x) { throw new RuntimeException(x); }
      { p.hand.horizontal = !Boolean.getBoolean("column"); int w = p.hand.horizontal ? 1150 : 170, h = p.hand.horizontal ? 240 : 860; p.hand.setSize(w, h);
        java.awt.image.BufferedImage hi = new java.awt.image.BufferedImage(w, h, java.awt.image.BufferedImage.TYPE_INT_RGB);
        Graphics2D hg = hi.createGraphics(); p.hand.paint(hg); hg.dispose();
        StringBuilder sb = new StringBuilder(); for (Component c : p.answers().toArray(new Component[0])) if (c instanceof JButton) sb.append('[').append(((JButton) c).getText()).append(c.isEnabled() ? "" : " (off)").append(']');
        System.out.println("prompt: " + p.promptText.getText() + "\nbuttons: " + sb);
        try { javax.imageio.ImageIO.write(hi, "png", new java.io.File(a[0].replace(".png", "-hand.png"))); } catch (java.io.IOException x) { throw new RuntimeException(x); } }
      int h0 = g.historySize();
      ClickPlay.button(p, I18n.t("ui.panel.epicPlaySelected", p.staged.size()));
      System.out.println("after Play selected: history +" + (s.game.historySize() - h0) + " staged " + p.staged.size() + " decision " + s.game.decision().kind);
    });
    System.exit(0);
  }
}
