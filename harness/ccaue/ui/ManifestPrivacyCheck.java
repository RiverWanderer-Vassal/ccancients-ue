// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;

import java.lang.reflect.Field;
import java.util.*;
import ccaue.engine.*;
import ccue.engine.Side;
import ccue.ui.ManifestPrivacy;

/**
 * Core's card manifest privacy test (core v0.212.1; Mark, 31 Dec 2026: "it is absolutely essential that manifest feature
 * does not reveal any information to a player or observer that is not known to them") on Ancients' manifest. At many
 * points of many games (standard and Epic), for each player of a two-player game (also by email: the same seat between
 * moves), an observer, one person playing both sides with hands hidden, and pass and play under the cover: (1) no card is
 * shown in more places than the viewer knows of (own hand, the card in play, the discard pile), and (2) dealing the cards
 * the viewer can't know differently (the deck, the other hand) changes not one character of the list.
 * Run: tools/dev_build.sh; javac -cp "build/mod:$V/*" -d /tmp/mp harness/ccaue/ui/ManifestPrivacyCheck.java;
 *      xvfb-run -a java -cp "/tmp/mp:build/mod:$V/*" ccaue.ui.ManifestPrivacyCheck   (expect ALL OK)
 */
public final class ManifestPrivacyCheck {
  static Field F_DECK, F_HANDS;
  @SuppressWarnings("unchecked") static List<Card> deck(Game g) throws Exception { return (List<Card>) F_DECK.get(g); }
  @SuppressWarnings("unchecked") static List<Card> hand(Game g, Side s) throws Exception { return ((EnumMap<Side, List<Card>>) F_HANDS.get(g)).get(s); }

  static Controller seat(Standalone s0, Side me, boolean both) {
    return new Controller() {
      public Game game() { return s0.game; }
      public boolean canAct(Side x) { return both || x == me; }
      public Side viewSide() { return me == null ? Side.BOTTOM : me; }
      public void act(Action x) { }
      public void requestUndo() { }
      public void requestOverride(Action x) { }
    };
  }
  /** What this viewer knows by the rule on known cards, worked out here from the game, not by the manifest's code. */
  static Map<String, Integer> known(Game g, Set<Side> sees) throws Exception {
    Map<String, Integer> k = new HashMap<>();
    for (Side s : sees) for (Card c : hand(g, s)) k.merge(I18n.card(c), 1, Integer::sum);
    if (g.played() != null) k.merge(I18n.card(g.played()), 1, Integer::sum);
    for (Card c : g.discardPile()) k.merge(I18n.card(c), 1, Integer::sum);
    return k;
  }
  /** Deal again the cards in the deck and in the hands of the sides not in {@code sees}; undo puts them back. */
  static Runnable[] redeal(Game g, Set<Side> sees, long seed) throws Exception {
    List<Card> d = deck(g); List<Card> dOld = new ArrayList<>(d);
    Map<Side, List<Card>> hOld = new EnumMap<>(Side.class);
    for (Side s : Side.values()) hOld.put(s, new ArrayList<>(hand(g, s)));
    Runnable deal = () -> { try {
      List<Card> pool = new ArrayList<>(d);
      for (Side s : Side.values()) if (!sees.contains(s)) pool.addAll(hand(g, s));
      Collections.shuffle(pool, new Random(seed)); int i = 0;
      for (Side s : Side.values()) if (!sees.contains(s)) { List<Card> h = hand(g, s); for (int j = 0; j < h.size(); j++) h.set(j, pool.get(i++)); }
      for (int j = 0; j < d.size(); j++) d.set(j, pool.get(i++));
    } catch (Exception e) { throw new RuntimeException(e); } };
    Runnable undo = () -> { try {
      d.clear(); d.addAll(dOld);
      for (Side s : Side.values()) { List<Card> h = hand(g, s); h.clear(); h.addAll(hOld.get(s)); }
    } catch (Exception e) { throw new RuntimeException(e); } };
    return new Runnable[] { deal, undo };
  }
  /** The side whose hand one person playing both sides sees now (GamePanel.faceUp's rule, written out again here). */
  static Side deciding(Game g) {
    Decision d = g.decision(); if (d == null) return null;
    return d.side != null ? d.side : g.active();
  }

  static boolean refreshed(GamePanel p) { p.refresh(); return true; }

  public static void main(String[] a) throws Exception {
    String art = System.getProperty("ccaue.art"); if (art != null) Standalone.setArt(art);
    F_DECK = Game.class.getDeclaredField("deck"); F_HANDS = Game.class.getDeclaredField("hands");
    F_DECK.setAccessible(true); F_HANDS.setAccessible(true);
    ViewOptions.setQuiet(ViewOptions.Opt.SOLO_SHOW_HANDS, false);
    ViewOptions.setQuiet(ViewOptions.Opt.ANIMATION, false); ViewOptions.setQuiet(ViewOptions.Opt.MOVE_ANIM, false);
    int views = 0, soloViews = 0, coverViews = 0, reshuffles = 0; List<String> problems = new ArrayList<>();
    String[] codes = System.getProperty("codes", "001,002,003,004,005,EPIC01,EPIC02,JB21").split(",");
    for (boolean pass : Boolean.getBoolean("noPass") ? new boolean[] { false } : new boolean[] { false, true }) {
      ViewOptions.setQuiet(ViewOptions.Opt.PASS_AND_PLAY, pass);
      for (String code : codes) {
        String text; try { text = Scenarios.text(code); } catch (Exception e) { text = null; }
        if (text == null) { System.out.println("no scenario " + code); continue; }
        Scenario sc = Scenario.parse(text);
        for (int run = 0; run < 2; run++) {
          Game g = new Game(sc, new Random(run * 31 + 5)); g.start(Collections.emptySet()); Random r = new Random(run * 17 + 3);
          Standalone s = new Standalone(g); s.panel = new GamePanel(s);
          GamePanel top = new GamePanel(seat(s, Side.TOP, false)), bottom = new GamePanel(seat(s, Side.BOTTOM, false)),
              observer = new GamePanel(new Controller() {
                public Game game() { return s.game; } public boolean canAct(Side x) { return false; } public Side viewSide() { return Side.BOTTOM; }
                public void act(Action x) { } public void requestUndo() { } public void requestOverride(Action x) { } }),
              solo = new GamePanel(seat(s, null, true));
          int lastDiscard = 0;
          for (int i = 0; i < Integer.getInteger("steps", 1500) && g.phase() != Game.Phase.OVER && g.decision() != null; i++) {
            Action x = null;
            for (int t = 0; t < 20 && x == null; t++) { Action y = new RandomPlayer(new Random(r.nextLong())).choose(g); if (y != null && y.type != Action.Type.CONCEDE && y.type != Action.Type.OVERRIDE) x = y; }
            if (x == null) break;
            try { g.apply(x); } catch (RuntimeException e) { continue; }
            if (g.discardPile().size() < lastDiscard) reshuffles++;
            lastDiscard = g.discardPile().size();
            if (i % 7 != 0 || g.phase() == Game.Phase.OVER) continue;
            if (!pass) {
              Object[][] viewers = { { "TOP", top, EnumSet.of(Side.TOP) }, { "BOTTOM", bottom, EnumSet.of(Side.BOTTOM) }, { "observer", observer, EnumSet.noneOf(Side.class) } };
              for (Object[] v : viewers) {
                GamePanel gp = (GamePanel) v[1]; @SuppressWarnings("unchecked") Set<Side> sees = (Set<Side>) v[2];
                Runnable[] rd = redeal(g, sees, i * 101L + run);
                problems.addAll(ManifestPrivacy.check(code + " step " + i + " " + v[0], () -> CardManifest.decks(g, gp::faceUp), known(g, sees), rd[0], rd[1]));
                views++;
              }
              Side dd = deciding(g);   // one person, both sides, hands hidden: the side not deciding may not be seen
              if (dd != null) {
                Set<Side> sees = EnumSet.of(dd);
                Runnable[] rd = redeal(g, sees, i * 13L + run);
                problems.addAll(ManifestPrivacy.check(code + " step " + i + " solo, hands hidden", () -> CardManifest.decks(g, solo::faceUp), known(g, sees), rd[0], rd[1]));
                soloViews++;
              }
            } else if (refreshed(solo) && solo.handOver().active() && solo.handOver().covered()) {   // pass and play under the cover: no hand at all
              Set<Side> sees = EnumSet.noneOf(Side.class);
              Runnable[] rd = redeal(g, sees, i * 7L + run);
              problems.addAll(ManifestPrivacy.check(code + " step " + i + " pass and play, covered", () -> CardManifest.decks(g, solo::faceUp), known(g, sees), rd[0], rd[1]));
              coverViews++;
            }
          }
        }
      }
    }
    for (String p : problems.subList(0, Math.min(20, problems.size()))) System.out.println("BAD " + p);
    System.out.println("views " + views + ", solo views " + soloViews + ", pass-and-play covered views " + coverViews + ", reshuffles " + reshuffles);
    boolean ok = problems.isEmpty() && views > 0 && soloViews > 0 && reshuffles > 0;
    System.out.println(ok ? "ALL OK (" + (views + soloViews + coverViews) + " views)" : "FAILED " + problems.size());
    System.exit(ok ? 0 : 1);
  }
}
