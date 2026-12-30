// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;

import ccaue.engine.*;
import ccue.tournament.Schedule;
import java.awt.image.BufferedImage;
import java.util.*;
import javax.swing.*;
import javax.swing.tree.*;

/**
 * Tournaments in the battle browser (cc-ue-core docs/tournaments.md; adapted from Medieval's TournamentCheck): no
 * schedules, no Tournament choice; a test schedule (AT01, a Discord tournament registered through Berthier's list):
 * the cup in Group by, each tournament a heading opening at the player's round, This round, side and opponent locked,
 * the dice preset and locked, Start carrying the tournament option, a game played out and replayed with it; a fully
 * preset round. Needs a display (xvfb-run). java -cp "build/mod:harness-out:$V/*" ccaue.ui.TournamentCheck [shot.png]
 */
public final class TournamentCheck {
  static int fails;
  static void check(String what, boolean ok) { System.out.println((ok ? "ok    " : "FAIL  ") + what); if (!ok) fails++; }
  static byte[] sha(String t) { try { return java.security.MessageDigest.getInstance("SHA-256").digest(t.getBytes(java.nio.charset.StandardCharsets.UTF_8)); } catch (Exception e) { throw new RuntimeException(e); } }

  static final String AT01 = "{ \"format\": \"ccue-tournament/1\", \"game\": \"CCA\", \"id\": \"AT01\", \"name\": \"Ancients Test\", \"updated\": \"2026-12-29\","
    + " \"host\": { \"site\": \"discord\", \"signup\": \"https://discord.com/channels/1/2\" },"
    + " \"standard\": { \"options\": [], \"secureDice\": true },"
    + " \"structure\": [ { \"stage\": \"roundRobin\", \"legs\": 1, \"match\": \"single\", \"scoring\": \"wins\" } ],"
    + " \"players\": [ { \"name\": \"gonzo\" }, { \"name\": \"Gileforn\" } ],"
    + " \"rounds\": [ { \"round\": \"R1\", \"stage\": 0, \"scenario\": \"001\", \"opens\": \"2026-12-01\", \"due\": \"2027-01-31\", \"pairs\": [ { \"a\": \"Gileforn\", \"b\": \"gonzo\", \"game1\": { \"a\": \"TOP\" } } ] },"
    + " { \"round\": \"R2\", \"stage\": 0, \"scenario\": \"004\", \"opens\": \"2027-02-01\", \"due\": \"2027-02-28\", \"pairs\": [ { \"a\": \"gonzo\", \"b\": \"Gileforn\", \"game1\": { \"a\": \"TOP\" } } ] } ] }";

  static ScenarioBrowser browser(JFrame[] f) {
    ScenarioBrowser b = new ScenarioBrowser(Scenarios.all().values(), ScenarioBrowser.TOP, Collections.emptySet(), "0.1.358", (c, s) -> { });
    f[0] = new JFrame(); f[0].add(b); f[0].setSize(1440, 875); f[0].setVisible(true);
    b.setMode(ScenarioBrowser.Mode.TWO);
    return b;
  }
  static void pickRound(ScenarioBrowser b, String id) {
    TreeModel m = b.tree.getModel(); Object tn = m.getChild(m.getRoot(), 0);
    for (int i = 0; i < m.getChildCount(tn); i++) {
      DefaultMutableTreeNode n = (DefaultMutableTreeNode) m.getChild(tn, i);
      if (n.getUserObject() instanceof ScenarioBrowser.Item && ((ScenarioBrowser.Item) n.getUserObject()).r.id.equals(id)) b.tree.setSelectionPath(new TreePath(n.getPath()));
    }
  }

  public static void main(String[] a) throws Exception {
    java.nio.file.Path tmp = java.nio.file.Files.createTempDirectory("tourn");
    Tournaments.init("0.1.358", tmp);
    Tournaments.P.today = () -> "2026-12-29";
    Tournaments.P.fetch = u -> null;
    boolean[] none = new boolean[1];
    SwingUtilities.invokeAndWait(() -> { JFrame[] f = new JFrame[1]; ScenarioBrowser b = browser(f); none[0] = b.groupBy.getItemCount() == ccue.ui.ScenarioGroups.BY_TOURNAMENT; f[0].dispose(); });
    check("no schedules: no Tournament choice in Group by", Tournaments.schedules().isEmpty() && none[0]);

    Tournaments.P.feed = new ccue.tournament.Feed("CCA", null, new String[] { "AT01.tournament.json" }, n -> AT01);
    Schedule at = Tournaments.P.byId("AT01");
    check("test schedule reads with no problems", at != null && at.problems(Tournaments.RULES).isEmpty());
    if (at != null && !at.problems(Tournaments.RULES).isEmpty()) System.out.println(at.problems(Tournaments.RULES));
    check("side names from the scenario", !Tournaments.RULES.sideName("001", "TOP").equals("TOP"));
    // gonzo, signed in with Discord and registered through Berthier's list
    String[][] acct = { new String[] { "ue1:abc", "Gonzo D" } };
    Tournaments.P.account = () -> acct[0];
    Tournaments.P.secret = pu -> acct[0] == null || acct[0][0] == null ? null : sha(acct[0][0] + "/" + pu);
    Map<String, String> web = new HashMap<>();
    Tournaments.P.fetch = web::get;
    Tournaments.P.registry = "https://berthier.test/tournaments/";
    web.put("https://berthier.test/tournaments/AT01", "{\"tournament\":\"AT01\",\"players\":[{\"name\":\"gonzo\",\"code\":\"" + Tournaments.P.code(at) + "\",\"confirmed\":true}]}");
    Tournaments.P.check(at);
    check("gonzo plays in AT01", Tournaments.P.who(at) == ccue.tournament.Players.Who.PLAYER && "gonzo".equals(Tournaments.P.me(at)));

    BufferedImage[] shot = new BufferedImage[1];
    String[] opts = new String[1]; boolean[] ok = new boolean[5];
    SwingUtilities.invokeAndWait(() -> {
      JFrame[] f = new JFrame[1]; ScenarioBrowser b = browser(f);
      Object first0 = ((DefaultMutableTreeNode) b.tree.getModel().getChild(b.tree.getModel().getRoot(), 0)).getUserObject();
      ok[0] = !first0.toString().contains("AT01") && String.valueOf(b.groupBy.getItemAt(ccue.ui.ScenarioGroups.BY_TOURNAMENT)).startsWith(ccue.ui.TournamentBar.CUP);
      b.groupBy.setSelectedIndex(ccue.ui.ScenarioGroups.BY_TOURNAMENT);
      ok[0] &= b.tourItem != null && "R1".equals(b.tourItem.r.id);   // opens at the player's current round
      TreeModel m = b.tree.getModel(); Object root = m.getRoot(), tn = m.getChild(root, 0);
      ok[0] &= tn.toString().contains("Ancients Test") && m.getChildCount(root) == 1 && m.getChildCount(tn) == 2;
      pickRound(b, "R1");
      ok[1] = b.sideButtons.get(ScenarioBrowser.BOTTOM).isSelected() && !b.sideButtons.get(ScenarioBrowser.TOP).isEnabled();
      ok[2] = b.secureDice.isSelected() && !b.secureDice.isEnabled() && b.lockNote.isVisible() && b.tournBar.isVisible() && b.touchMove.isEnabled();
      b.touchMove.setSelected(true); ok[2] &= b.chosenOptions().contains("TOUCH_MOVE"); b.touchMove.setSelected(false);
      ok[3] = b.details.getText().contains("Gileforn");
      opts[0] = String.join(",", b.chosenOptions());
      f[0].validate();
      shot[0] = new BufferedImage(f[0].getContentPane().getWidth(), f[0].getContentPane().getHeight(), BufferedImage.TYPE_INT_RGB);
      f[0].getContentPane().paint(shot[0].getGraphics());
      b.groupBy.setSelectedIndex(0); m = b.tree.getModel(); root = m.getRoot();
      DefaultMutableTreeNode other = (DefaultMutableTreeNode) m.getChild(root, 0);
      b.tree.setSelectionPath(new TreePath(((DefaultMutableTreeNode) other.getFirstLeaf()).getPath()));
      ok[4] = b.sideButtons.get(ScenarioBrowser.TOP).isEnabled() && !b.lockNote.isVisible() && !b.chosenOptions().toString().contains("TOURNAMENT") && b.tourItem == null;
      f[0].dispose();
    });
    check("By tournament: AT01 its own heading, not under Game box; the cup in Group by; opens at the player's round", ok[0]);
    check("round 1: side locked to the bottom side", ok[1]);
    check("round 1: dice preset and locked, touch move left free, padlock note, tournament bar shown", ok[2]);
    check("This round names the opponent", ok[3]);
    check("another scenario frees the settings", ok[4]);
    check("Start carries the tournament option", opts[0].contains("TOURNAMENT:AT01:R1:G1:P0:TOP") && opts[0].contains("SECURE_DICE"));
    System.out.println("options " + opts[0]);
    if (a.length > 0) javax.imageio.ImageIO.write(shot[0], "png", new java.io.File(a[0]));

    // a round that presets everything (core Schedule.Locks, lockAll)
    Tournaments.P.feed = new ccue.tournament.Feed("CCA", null, new String[] { "AT01.tournament.json" },
      n -> AT01.replace("\"standard\": { \"options\": [], \"secureDice\": true }", "\"standard\": { \"options\": [\"CONFIRM_ROLLS\"], \"secureDice\": true, \"lockAll\": true }")
        .replace("{ \"round\": \"R1\",", "{ \"round\": \"R1\", \"page\": \"https://example.org/at01-r1\","));
    boolean[] la = new boolean[1];
    SwingUtilities.invokeAndWait(() -> {
      JFrame[] f = new JFrame[1]; ScenarioBrowser b = browser(f);
      b.groupBy.setSelectedIndex(ccue.ui.ScenarioGroups.BY_TOURNAMENT);
      pickRound(b, "R1");
      Set<String> o = b.chosenOptions();
      la[0] = !b.touchMove.isEnabled() && !b.touchMove.isSelected() && !b.confirmRolls.isEnabled() && b.confirmRolls.isSelected()
        && "https://example.org/at01-r1".equals(b.pageUrl()) && o.contains(Game.CONFIRM_ROLLS) && o.contains("SECURE_DICE") && !o.contains("TOUCH_MOVE");
      pickRound(b, "R2");
      la[0] &= !"https://example.org/at01-r1".equals(b.pageUrl());
      f[0].dispose();
    });
    check("all preset: touch move locked off, confirmed rolls locked on, round 1's own page", la[0]);

    // a tournament game played out and replayed
    Set<String> o = new TreeSet<>(Arrays.asList(opts[0].split(","))); o.remove("SECURE_DICE");
    Scenario sc = Scenario.parse(Scenarios.text("001"));
    Random rnd = new Random(8); Game g = new Game(sc, rnd); RandomPlayer pl = new RandomPlayer(rnd);
    g.start(o);
    int steps = 0;
    while (g.phase() != Game.Phase.OVER && steps < 20000) { try { g.apply(pl.choose(g)); } catch (RuntimeException e) { } steps++; }
    check("tournament game finished", g.phase() == Game.Phase.OVER);
    Game rep = Game.replay(sc, g.encodedHistory());
    check("replays with the tournament option", rep.log().equals(g.log()) && rep.options().toString().contains("TOURNAMENT:AT01"));
    System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
    System.exit(fails == 0 ? 0 : 1);
  }
}
