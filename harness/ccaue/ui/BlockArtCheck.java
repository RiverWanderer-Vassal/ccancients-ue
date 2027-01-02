// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;

import java.awt.image.BufferedImage;
import java.util.*;

/**
 * Core standards row "Every sticker in every army colour keeps a lit top and shaded side; Leaders shaded as their units"
 * (core BlockArt.check, register blockArt.check, v0.260.0/v0.261.1): every army's unit stickers (grouped by army, as
 * BoardCanvas.armyFrame takes its colour) and its Leaders through core's check; fails on any fault.
 *   bash tools/dev_build.sh; javac -cp "build/mod:$V/*" -d /tmp/h harness/ccaue/ui/BlockArtCheck.java
 *   java -Dccaue.art=art -cp "/tmp/h:build/mod:$V/*" ccaue.ui.BlockArtCheck
 */
public final class BlockArtCheck {
  public static void main(String[] a) {
    Standalone.setArt(System.getProperty("ccaue.art", "art"));
    Map<String, Map<String, BufferedImage>> units = new TreeMap<>(), leaders = new TreeMap<>();
    int nu = 0, nl = 0;
    for (String army : new String[] { "car", "grk", "est", "rom", "rom2", "rom3", "spa", "bar" }) {
      Map<String, BufferedImage> us = new TreeMap<>(), ls = new TreeMap<>();
      for (String k : BoardCanvas.UNIT_ART) { BufferedImage im = Art.get(army + "_" + k + ".png"); if (im != null) { us.put(k, im); nu++; } }
      for (String k : new String[] { "leader", "leader_grey" }) { BufferedImage im = Art.get(army + "_" + k + ".png"); if (im != null) { ls.put(k, im); nl++; } }
      if (!us.isEmpty()) units.put(army, us);
      if (!ls.isEmpty()) leaders.put(army, ls);
    }
    List<String> f = ccue.ui.BlockArt.check(units, leaders, ccue.ui.PieceSizes.Kind.FOOT);
    // the Leader's tall block in the Blocks views (BoardCanvas.tallBlockArt) shaded by core's rule from his frame colour, as
    // his units' blocks: until the fix after PR 256 it kept his art's own paler top and side (coordinator, 2 Jan 2027)
    int W = 68, D = (int) Math.round(W * BoardCanvas.ART_DEPTH_SHARE);
    for (Map.Entry<String, Map<String, BufferedImage>> e : leaders.entrySet()) for (Map.Entry<String, BufferedImage> l : e.getValue().entrySet()) {
      BufferedImage im = l.getValue(), tb = BoardCanvas.tallBlockArt(e.getKey() + "_" + l.getKey(), im);
      java.awt.Color fr = ccue.ui.BlockArt.frame(im), top = ccue.ui.BlockArt.top(fr), side = ccue.ui.BlockArt.side(fr);
      int tp = tb.getRGB(W / 2, D / 2), sp = tb.getRGB(W - D / 2, tb.getHeight() / 2);
      if (ccue.ui.BlockArt.dist(tp, top.getRGB()) >= 12) f.add(e.getKey() + " " + l.getKey() + ": tall block top " + Integer.toHexString(tp) + ", should be " + Integer.toHexString(top.getRGB()));
      if (ccue.ui.BlockArt.dist(sp, side.getRGB()) >= 12) f.add(e.getKey() + " " + l.getKey() + ": tall block side " + Integer.toHexString(sp) + ", should be " + Integer.toHexString(side.getRGB()));
    }
    if (nu < 60) f.add("only " + nu + " unit stickers found: is the art folder there? (-Dccaue.art)");
    System.out.println("BLOCK ART: " + nu + " unit stickers and " + nl + " Leaders in " + units.size() + " armies, " + f.size() + " faults");
    for (String x : f) System.out.println("FAULT " + x);
    System.out.println(f.isEmpty() ? "BLOCK ART OK" : "BLOCK ART FAIL");
    System.exit(f.isEmpty() ? 0 : 1);
  }
}
