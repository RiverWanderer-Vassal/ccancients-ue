// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;

import ccaue.engine.*;
import ccaue.engine.Board.Hex;
import ccaue.engine.Types.Kind;
import ccue.engine.Side;
import java.awt.*;
import java.awt.event.MouseEvent;
import java.util.*;
import javax.swing.*;

/** New scenario (0.1.109): the editor places terrain, units and Leaders by clicks on its battlefield and saves text that
 *  plays; a copy of a scenario saves with the same pieces. Run under xvfb; -Dshot=<png> keeps a picture of the editor. */
public final class EditorCheck {
  static int checks;
  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccaue.art", "art"));
    Map<String, String> saved = new LinkedHashMap<>();
    SwingUtilities.invokeAndWait(() -> {
      ScenarioEditor e = ScenarioEditor.open(null, null, "Tester", (code, t) -> { saved.put(code, t); return "memory"; });
      e.validate(); e.render();
      e.tool.setSelectedItem(ScenarioEditor.T_TERRAIN); e.terrainBox.setSelectedItem(Board.Terrain.HILL); click(e, Board.parse("6,4"));
      e.tool.setSelectedItem(ScenarioEditor.T_UNIT); e.sideBox.setSelectedItem(Side.TOP); e.kindBox.setSelectedItem(Kind.HI); click(e, Board.parse("4,2"));
      e.sideBox.setSelectedItem(Side.BOTTOM); e.kindBox.setSelectedItem(Kind.LC); click(e, Board.parse("5,8"));
      e.tool.setSelectedItem(ScenarioEditor.T_LEADER); e.leaderName.setText("Hanno the Great"); e.sideBox.setSelectedItem(Side.TOP); click(e, Board.parse("4,2"));
      e.nameF.setText("Test battle");
      e.save();
      check(saved.size() == 1, "saved once");
      Scenario sc = Scenario.parse(saved.values().iterator().next());
      check(sc.units.size() == 2 && sc.leaders.size() == 1 && sc.terrain.get(Board.parse("6,4")) == Board.Terrain.HILL, "two units, a Leader and a hill: " + sc.units.size() + "/" + sc.leaders.size() + "/" + sc.terrain);
      check(sc.units.get(0).art.startsWith("car_") && sc.units.get(1).art.startsWith("rom_") && sc.leaders.get(0).art.startsWith("car_"), "art from each side's army: " + sc.units.get(0).art + " " + sc.units.get(1).art + " " + sc.leaders.get(0).art);
      check(ScenarioWriter.saved(sc) && sc.name.equals("Test battle") && sc.designer.equals("Tester") && sc.problems.isEmpty(), "My scenarios, named, no problems");
      new Game(sc, new Random(1)).start();
      checks++;
      String shot = System.getProperty("shot");
      if (shot != null) { e.setSize(1300, 820); e.validate(); e.render(); java.awt.image.BufferedImage im = new java.awt.image.BufferedImage(e.getWidth(), e.getHeight(), java.awt.image.BufferedImage.TYPE_INT_RGB); Graphics2D g = im.createGraphics(); e.getRootPane().paint(g); g.dispose(); try { javax.imageio.ImageIO.write(im, "png", new java.io.File(shot)); } catch (Exception x) { } }
      e.dispose();
      // a copy of a scenario: the same pieces
      saved.clear();
      String src = Scenarios.text("001");
      ScenarioEditor c = ScenarioEditor.open(null, src, "Tester", (code, t) -> { saved.put(code, t); return "memory"; });
      c.save();
      Scenario a1 = Scenario.parse(src), b1 = Scenario.parse(saved.values().iterator().next());
      check(a1.units.size() == b1.units.size() && a1.leaders.size() == b1.leaders.size() && a1.terrain.equals(b1.terrain) && a1.specialRules.equals(b1.specialRules) && ScenarioWriter.saved(b1), "a copy keeps the battle");
      c.dispose();
    });
    System.out.println("EDITOR OK: " + checks + " checks");
    System.exit(0);
  }
  static void click(ScenarioEditor e, Hex h) {
    Rectangle r = e.probe.hexOutline(h).getBounds();
    int ox = Math.max(0, (e.board.getWidth() - e.board.getIcon().getIconWidth()) / 2);
    e.click(new MouseEvent(e.board, MouseEvent.MOUSE_PRESSED, 0, 0, (int) r.getCenterX() + ox, (int) r.getCenterY(), 1, false, MouseEvent.BUTTON1));
  }
  static void check(boolean ok, String what) { if (!ok) { System.out.println("FAIL: " + what); System.exit(1); } checks++; }
}
