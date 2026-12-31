// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;

import java.lang.reflect.Field;
import java.util.*;
import ccaue.engine.*;
import ccue.engine.Side;
import ccue.ui.ManifestPrivacy;

/**
 * The card manifest and hand privacy test for a scenario's own four-player game (JB21 Philippi, PLAYERS:4 + FOUR_ARMIES;
 * coordinator, 31 Dec 2026: "The hidden-hands and card manifest privacy checks need to cover four separate hands, allies
 * included"). At many points of random games, for each of the four armies' players (his partner's hand is as hidden as
 * the enemy's), an observer, one person playing all four with hands hidden, and pass and play (each army's player
 * pressing for his own hand): (1) the hand this screen shows is exactly the viewer's own army's, (2) no card is listed in
 * more places than the viewer knows of, and (3) dealing again every card he can't know (both decks, the three other
 * hands) changes not one character of the list.
 * Run: tools/dev_build.sh; javac -cp "build/mod:$V/*" -d /tmp/ap harness/ccaue/ui/AlliesPrivacyCheck.java;
 *      xvfb-run -a java -Dsteps=6000 -cp "/tmp/ap:build/mod:$V/*" ccaue.ui.AlliesPrivacyCheck   (expect ALL OK)
 */
public final class AlliesPrivacyCheck {
  static Field F_DECK, F_TOP, F_AHANDS;
  @SuppressWarnings("unchecked") static List<Card> list(Field f, Object o) throws Exception { return (List<Card>) f.get(o); }
  @SuppressWarnings("unchecked") static List<Card> hand(Game g, String army) throws Exception { return ((Map<String, List<Card>>) F_AHANDS.get(g.allies())).get(army); }

  /** A player of one army: acts for his side, holds his army's seat only. */
  static Controller player(Standalone s0, Side me, char seat) {
    return new Controller() {
      public Game game() { return s0.game; }
      public boolean canAct(Side x) { return x == me; }
      public Side viewSide() { return me; }
      public String seats(Side x) { return x == me ? String.valueOf(seat) : ""; }
      public void act(Action x) { } public void requestUndo() { } public void requestOverride(Action x) { }
    };
  }
  static Controller everyone(Standalone s0, boolean both) {
    return new Controller() {
      public Game game() { return s0.game; }
      public boolean canAct(Side x) { return both; }
      public Side viewSide() { return Side.BOTTOM; }
      public void act(Action x) { } public void requestUndo() { } public void requestOverride(Action x) { }
    };
  }
  static Map<String, Integer> known(Game g, Set<String> sees) throws Exception {
    Map<String, Integer> k = new HashMap<>();
    for (String a : sees) for (Card c : hand(g, a)) k.merge(I18n.card(c), 1, Integer::sum);
    if (g.played() != null) k.merge(I18n.card(g.played()), 1, Integer::sum);
    for (Card c : g.discardPile()) k.merge(I18n.card(c), 1, Integer::sum);
    return k;
  }
  /** Deal again both decks and the hands of the armies not in {@code sees}; undo puts them back. */
  static Runnable[] redeal(Game g, Set<String> sees, long seed) throws Exception {
    List<List<Card>> places = new ArrayList<>();
    places.add(list(F_DECK, g)); places.add(list(F_TOP, g));
    for (String a : g.allies().armies()) if (!sees.contains(a)) places.add(hand(g, a));
    List<List<Card>> old = new ArrayList<>(); for (List<Card> p : places) old.add(new ArrayList<>(p));
    Runnable deal = () -> {
      List<Card> pool = new ArrayList<>(); for (List<Card> p : places) pool.addAll(p);
      Collections.shuffle(pool, new Random(seed)); int i = 0;
      for (List<Card> p : places) for (int j = 0; j < p.size(); j++) p.set(j, pool.get(i++));
    };
    Runnable undo = () -> { for (int k = 0; k < places.size(); k++) { places.get(k).clear(); places.get(k).addAll(old.get(k)); } };
    return new Runnable[] { deal, undo };
  }
  /** The armies whose cards this screen shows face up, by the hand it shows for each side. */
  static Set<String> shown(Game g, GamePanel p) {
    Set<String> s = new HashSet<>();
    for (Side z : Side.values()) { String a = p.armyShown(g, z); List<Card> h = p.handOf(g, z); for (Card c : h) if (p.faceUp(z, c)) { s.add(a); break; } }
    return s;
  }

  public static void main(String[] a) throws Exception {
    String art = System.getProperty("ccaue.art"); if (art != null) Standalone.setArt(art);
    F_DECK = Game.class.getDeclaredField("deck"); F_TOP = Game.class.getDeclaredField("deckTop"); F_AHANDS = Allies.class.getDeclaredField("hands");
    F_DECK.setAccessible(true); F_TOP.setAccessible(true); F_AHANDS.setAccessible(true);
    ViewOptions.setQuiet(ViewOptions.Opt.SOLO_SHOW_HANDS, false);
    ViewOptions.setQuiet(ViewOptions.Opt.ANIMATION, false); ViewOptions.setQuiet(ViewOptions.Opt.MOVE_ANIM, false);
    int views = 0, soloViews = 0, pressViews = 0, coverViews = 0, trades = 0; List<String> problems = new ArrayList<>();
    String code = System.getProperty("code", "JB21");
    Scenario sc = Scenario.parse(Scenarios.text(code));
    for (boolean pass : Boolean.getBoolean("noPass") ? new boolean[] { false } : new boolean[] { false, true }) {
      ViewOptions.setQuiet(ViewOptions.Opt.PASS_AND_PLAY, pass);
      for (int run = 0; run < Integer.getInteger("runs", 1); run++) {
        Game g = new Game(sc, new Random(run * 31 + 5)); g.start(new TreeSet<>(Arrays.asList("PLAYERS:4", Allies.OPTION))); Random r = new Random(run * 17 + 3);
        if (g.allies() == null) { System.out.println("FAILED: no four-player game"); System.exit(1); }
        Allies al = g.allies();
        Standalone s = new Standalone(g); s.panel = new GamePanel(s);
        Map<String, GamePanel> armies = new LinkedHashMap<>();
        for (String army : al.armies()) armies.put(army, new GamePanel(player(s, al.side(army), al.seat(army))));
        GamePanel observer = new GamePanel(everyone(s, false)), solo = new GamePanel(everyone(s, true));
        javax.swing.JFrame frame = null; Object gate = null; java.lang.reflect.Method reveal = null;
        if (pass) {
          javax.swing.JFrame f = new javax.swing.JFrame(); frame = f;
          javax.swing.SwingUtilities.invokeAndWait(() -> { f.setContentPane(solo); f.setBounds(0, 0, 1440, 875); f.setVisible(true); });
          java.lang.reflect.Field gf = ccue.ui.HandOver.class.getDeclaredField("gate"); gf.setAccessible(true);
          gate = gf.get(solo.handOver()); reveal = gate.getClass().getDeclaredMethod("reveal", String.class); reveal.setAccessible(true);
        }
        int presses = 0;
        for (int i = 0; i < Integer.getInteger("steps", 6000) && g.phase() != Game.Phase.OVER && g.decision() != null; i++) {
          Action x = null;
          for (int t = 0; t < 20 && x == null; t++) { Action y = new RandomPlayer(new Random(r.nextLong())).choose(g); if (y != null && y.type != Action.Type.CONCEDE && y.type != Action.Type.OVERRIDE) x = y; }
          if (x == null) break;
          try { g.apply(x); } catch (RuntimeException e) { continue; }
          boolean ally = g.decision() != null && g.decision().kind == Decision.Kind.ALLY;
          if (ally) trades++;
          if (!ally && i % 11 != 0 || g.phase() == Game.Phase.OVER) continue;
          if (!pass) {
            for (Map.Entry<String, GamePanel> e : armies.entrySet()) {
              GamePanel gp = e.getValue(); String army = e.getKey(); Side side = al.side(army);
              if (gp.handOf(g, side) != al.hand(army)) {   // the same list object, not an equal one
                if (!gp.handOf(g, side).equals(al.hand(army))) problems.add(code + " step " + i + " " + army + ": his screen shows another hand");
              }
              if (!gp.handOf(g, side.other()).isEmpty() && gp.faceUp(side.other(), gp.handOf(g, side.other()).get(0))) problems.add(code + " step " + i + " " + army + ": an enemy card face up");
              Set<String> sees = Collections.singleton(army);
              Set<String> sh = shown(g, gp); if (!sees.containsAll(sh)) problems.add(code + " step " + i + " " + army + ": shows " + sh);
              Runnable[] rd = redeal(g, sees, i * 101L + run);
              problems.addAll(ManifestPrivacy.check(code + " step " + i + " " + army, () -> CardManifest.decks(g, gp::faceUp, z -> gp.handOf(g, z)), known(g, sees), rd[0], rd[1]));
              views++;
            }
            {
              Set<String> sees = Collections.emptySet();
              Set<String> sh = shown(g, observer); if (!sh.isEmpty()) problems.add(code + " step " + i + " observer: shows " + sh);
              Runnable[] rd = redeal(g, sees, i * 7L + run);
              problems.addAll(ManifestPrivacy.check(code + " step " + i + " observer", () -> CardManifest.decks(g, observer::faceUp, z -> observer.handOf(g, z)), known(g, sees), rd[0], rd[1]));
              views++;
            }
            Set<String> sh = shown(g, solo);   // one person, all four armies, hands hidden: one army's hand at most, the deciding one's
            if (sh.size() > 1) problems.add(code + " step " + i + " solo: shows " + sh);
            Runnable[] rd = redeal(g, sh, i * 13L + run);
            problems.addAll(ManifestPrivacy.check(code + " step " + i + " solo, hands hidden", () -> CardManifest.decks(g, solo::faceUp, z -> solo.handOf(g, z)), known(g, sh), rd[0], rd[1]));
            soloViews++;
          } else {
            solo.refresh();
            if (!solo.handOver().active()) continue;
            if (solo.handOver().covered() && (i / 11) % 2 == 0) {
              // covered: no hand, unless play came back to the army whose player pressed last before the cover came down
              // (core HandOver's rule for two sides as well: the cover lifts at the next refresh)
              Set<String> sh = shown(g, solo); String last = solo.handOver().shown();
              if (!sh.isEmpty() && !Collections.singleton(last).equals(sh)) problems.add(code + " step " + i + " covered: shows " + sh + " (last pressed " + last + ")");
              Runnable[] rd = redeal(g, sh, i * 7L + run);
              problems.addAll(ManifestPrivacy.check(code + " step " + i + " pass and play, covered", () -> CardManifest.decks(g, solo::faceUp, z -> solo.handOf(g, z)), known(g, sh), rd[0], rd[1]));
              coverViews++;
            } else {
              String pressed = al.armies().get(presses++ % 4);
              reveal.invoke(gate, pressed);
              Set<String> sh = shown(g, solo);
              if (!Collections.singleton(pressed).containsAll(sh)) problems.add(code + " step " + i + " pass and play: " + pressed + " pressed but " + sh + " shown");
              Runnable[] rd = redeal(g, sh, i * 11L + run);
              problems.addAll(ManifestPrivacy.check(code + " step " + i + " pass and play, " + pressed + " pressed", () -> CardManifest.decks(g, solo::faceUp, z -> solo.handOf(g, z)), known(g, sh), rd[0], rd[1]));
              pressViews++;
            }
          }
        }
        if (frame != null) { javax.swing.JFrame f = frame; javax.swing.SwingUtilities.invokeAndWait(f::dispose); }
      }
    }
    for (String p : problems.subList(0, Math.min(20, problems.size()))) System.out.println("BAD " + p);
    System.out.println("army views " + views + ", solo views " + soloViews + ", pass-and-play covered " + coverViews + ", pressed " + pressViews + ", trade steps " + trades);
    boolean pass = !Boolean.getBoolean("noPass");
    boolean ok = problems.isEmpty() && views > 0 && soloViews > 0 && trades > 0 && (!pass || pressViews > 0);
    System.out.println(ok ? "ALL OK (" + (views + soloViews + coverViews + pressViews) + " views)" : "FAILED " + problems.size());
    System.exit(ok ? 0 : 1);
  }
}
