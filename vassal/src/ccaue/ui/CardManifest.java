// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;

import ccue.engine.Side;
import ccaue.engine.Card;
import ccaue.engine.Game;

import java.awt.*;
import java.util.Map;
import javax.swing.*;

/**
 * Classic Vassal's Card Manifest (the v4.3 module's "Player aid: card manifest"), on core's CardManifest (core v0.209.0;
 * Mark, 31 Dec 2026: "not a spreadsheet but a twisty list in the hierachy"): the Command cards (count) › each card
 * (copies) › where its copies are, in colour: in this player's own hand, in play, discarded; core counts the rest as
 * Hidden (the deck and hands this player can't see), so an unseen card never says where it is. Follows the game.
 */
public final class CardManifest {
  private CardManifest() {}

  /** Opens the manifest, or closes it when it is open. */
  public static void toggle(Component near, java.util.function.Supplier<Game> game, java.util.function.BiPredicate<Side, Card> seen, java.util.function.Supplier<String> viewer) { toggle(near, game, seen, viewer, null); }
  /** {@code hands}: the hand this screen shows for a side (a four-player game: the viewer's own army's), null for the side's. */
  public static void toggle(Component near, java.util.function.Supplier<Game> game, java.util.function.BiPredicate<Side, Card> seen, java.util.function.Supplier<String> viewer, java.util.function.Function<Side, java.util.List<Card>> hands) {
    ccue.ui.CardManifest.toggle(near, I18n.t("ui.manifest.title"), host(game, seen, viewer, hands), NODE);
  }
  /** The one place the window keeps its size and place, for the Classic toolbar's button and the card table's alike. */
  static final String NODE = "ccaue/manifest";
  /** The list as the game supplies it; {@code viewer} names who is looking (core v0.214.0: a new viewer rebuilds the list at
   *  once with every twisty shut). */
  static ccue.ui.CardManifest.Host host(java.util.function.Supplier<Game> game, java.util.function.BiPredicate<Side, Card> seen, java.util.function.Supplier<String> viewer) { return host(game, seen, viewer, null); }
  static ccue.ui.CardManifest.Host host(java.util.function.Supplier<Game> game, java.util.function.BiPredicate<Side, Card> seen, java.util.function.Supplier<String> viewer, java.util.function.Function<Side, java.util.List<Card>> hands) {
    return new ccue.ui.CardManifest.Host() {
      @Override public java.util.List<ccue.ui.CardManifest.Deck> decks() { Game g = game.get(); return g == null ? java.util.Collections.emptyList() : java.util.Collections.singletonList(deck(g, seen, hands)); }
      @Override public String text(String key, Object... args) { String t = I18n.t(key, args); return t == null || t.equals(key) ? null : t; }
      @Override public String viewer() { return viewer == null ? "" : viewer.get(); }
    };
  }

  /** The list for a viewer whose screen shows the faces {@code seen} shows (the privacy harness reads it). */
  static java.util.List<ccue.ui.CardManifest.Deck> decks(Game g, java.util.function.BiPredicate<Side, Card> seen) { return decks(g, seen, null); }
  static java.util.List<ccue.ui.CardManifest.Deck> decks(Game g, java.util.function.BiPredicate<Side, Card> seen, java.util.function.Function<Side, java.util.List<Card>> hands) { return java.util.Collections.singletonList(deck(g, seen, hands)); }

  /** The deck as this player may see it: a card in a hand only when the screen shows its face ({@code seen}, the hand
   *  window's own rule: GamePanel.faceUp), so one person playing both sides with hands hidden sees only the deciding hand
   *  (core v0.212.1, Mark 31 Dec 2026: the manifest never tells a player or observer more than they know; checked on
   *  core ManifestPrivacy by harness/ccaue/ui/ManifestPrivacyCheck for every viewer). */
  static ccue.ui.CardManifest.Deck deck(Game g, java.util.function.BiPredicate<Side, Card> seen, java.util.function.Function<Side, java.util.List<Card>> hands) {
    java.util.function.Function<Side, java.util.List<Card>> hand = hands != null ? hands : g::hand;   // a four-player game: the viewer's own army's hand, never his partner's
    java.util.List<ccue.ui.CardManifest.Row> rows = new java.util.ArrayList<>();
    for (Map.Entry<Card, Integer> e : g.makeupAll().entrySet()) {
      Card c = e.getKey(); int copies = e.getValue();
      int disc = 0; for (Card x : g.discardPile()) if (x == c) disc++;
      int play = g.played() == c ? 1 : 0;
      int mine = 0; for (Side s : Side.values()) for (Card x : hand.apply(s)) if (x == c && seen.test(s, x)) mine++;
      if (play == 1) for (Side s : Side.values()) if (hand.apply(s).contains(c) && seen.test(s, c)) { play = 0; break; }   // still shown in the hand it came from
      java.util.List<ccue.ui.CardManifest.Place> places = new java.util.ArrayList<>();
      if (mine > 0) places.add(new ccue.ui.CardManifest.Place(ccue.ui.CardManifest.Role.IN_HAND, null, mine));
      if (play > 0) places.add(new ccue.ui.CardManifest.Place(ccue.ui.CardManifest.Role.IN_PLAY, null, play));
      if (disc > 0) places.add(new ccue.ui.CardManifest.Place(ccue.ui.CardManifest.Role.DISCARDED, null, disc));
      rows.add(new ccue.ui.CardManifest.Row(I18n.card(c), copies, places));
    }
    return new ccue.ui.CardManifest.Deck(I18n.t("ui.panel.commandCards"), rows);
  }
}
