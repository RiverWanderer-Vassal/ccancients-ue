// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;

import ccaue.engine.*;
import ccaue.engine.Action;
import ccue.engine.Side;
import java.util.*;
import javax.swing.*;

/**
 * Counter Attack in Epic (Mark, 21 Nov 2026, Issus: "Counter Attack didn't show as playable when it could be played"):
 * its hover lays the opponent's cards it may copy over it (not "No card to copy"); a click with more than one to copy
 * first offers those cards by their pictures, with Cancel, and the chosen one's plays then show on the card.
 *   xvfb-run java -Dccaue.art=art -cp build/mod:<harness>:<VASSAL lib>/* ccaue.ui.CounterCheck <Issus Game 012.vlog>
 */
public final class CounterCheck {
  static int checks;
  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccaue.art", "art"));
    ccue.results.GameLog log = GameFilm.read(java.nio.file.Paths.get(a[0]));
    String text = Scenarios.text(log.scenarioRef);
    List<String> hist = GameFilm.asPlayed(log.history, Scenario.parse(text), null);
    SwingUtilities.invokeAndWait(() -> {
      Game g = new Game(Scenario.parse(text), new Random(0));
      for (int i = 0; i < 71; i++) g.applyRecorded(Action.decode(hist.get(i)));   // Game 012, step 71: Top may copy two cards
      Standalone st = new Standalone(g);
      ManualTableCheck.Seat seat = new ManualTableCheck.Seat(st, Side.TOP, true);
      GamePanel p = new GamePanel(seat); st.panel = p;
      JFrame fr = new JFrame(); fr.add(p); fr.setSize(1440, 875); fr.setVisible(true); fr.validate(); p.refresh();
      p.board().epicBoard();   // the Epic faces, as the board sets them when drawn
      java.awt.image.BufferedImage plain = CardFaces.image(Card.COUNTER_ATTACK), hov = CardFaces.counterHover(g, Side.TOP);
      if (System.getProperty("shot") != null) try { javax.imageio.ImageIO.write(hov, "png", new java.io.File(System.getProperty("shot"))); } catch (java.io.IOException e) { }
      check(g.epic.counterChoices(g, Side.TOP).size() == 2, "two cards to copy");
      check(hov != null && hov != plain && hov.getWidth() > plain.getWidth(), "the hover lays both copies over the card");
      java.awt.image.BufferedImage im = new java.awt.image.BufferedImage(p.hand.getWidth(), p.hand.getHeight(), java.awt.image.BufferedImage.TYPE_INT_RGB);
      java.awt.Graphics2D g2 = im.createGraphics(); p.hand.paint(g2); g2.dispose();
      int k = p.hand.cards.indexOf(Card.COUNTER_ATTACK);
      check(k >= 0, "Counter Attack in the hand");
      java.awt.Rectangle r = p.hand.rects.get(k);
      p.hand.press(new java.awt.Point(r.x + r.width / 2, r.y + r.height / 2), 1);
      check(p.counterChoosing && p.selectedCard == null, "a click first asks which card to copy");
      check(GraphicsEnvironment_headless() || ccue.ui.CardChooser.showing("counter"), "the cards to copy are shown by their pictures");
      p.counterChoosing = false; p.counterPick = 1; ccue.ui.CardChooser.close();
      List<String> shown = p.playsShown(g, Card.COUNTER_ATTACK);
      check(shown.equals(Arrays.asList("F:C:C1")), "only the chosen copy's plays: " + shown);
      p.hand.playOrLift(g, Card.COUNTER_ATTACK, p.hand.shown(g, Side.TOP).indexOf(Card.COUNTER_ATTACK));
      if (GamePanel.staging(g)) {   // 0.1.131: chosen first (its one play), then played with Play selected
        check(p.staged.size() == 1 && "F:C:C1".equals(p.staged.get(0)[2]), "one way: chosen as the copy chosen");
        p.playStaged(false);
      }
      check(g.encodedHistory().get(g.encodedHistory().size() - 1).equals("PLAY_CARD|COUNTER_ATTACK|F:C:C1"), "one way: played as the copy chosen");
      fr.dispose();
    });
    System.out.println("COUNTER ATTACK OK: " + checks + " checks"); System.exit(0);
  }
  static boolean GraphicsEnvironment_headless() { return java.awt.GraphicsEnvironment.isHeadless(); }
  static void check(boolean ok, String what) { if (!ok) { System.out.println("FAIL " + what); System.exit(1); } checks++; }
}
