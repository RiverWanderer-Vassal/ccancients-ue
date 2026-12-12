// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;

import java.awt.Component;
import java.io.File;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import javax.swing.JOptionPane;

/**
 * Help › Rules: GMT's own published rule books, opened in the browser (Mark, 12 Dec 2026: GMT's Fan Creation Policy
 * allows box and component art with attribution, not "lengthy passages from our rules, charts or playbooks", so the
 * module carries no GMT rule book, playbook or CDG Solo System PDF and links to GMT's published copies instead: the
 * Living Rules and the CDG Solo System packs' pages on gmtgames.com, read 12 Dec 2026). Until 0.1.302 the full builds
 * carried the 5th edition rule book, the Epic rules and the CDG PDFs.
 */
public final class RuleBooks {
  private RuleBooks() {}

  /** The books: {menu label key, GMT's published copy}. */
  public static final String[][] BOOKS = {
    { "ui.rules.base", "https://www.gmtgames.com/living_rules/CC_Rules_2009.pdf" },
    { "ui.rules.epic", "https://www.gmtgames.com/living_rules/CC-EPIC_Rules.pdf" } };

  /**
   * Help › Rules › Solo Rules (Mark, 29 Nov 2026: "include a link to the solo rules and relevant player sheet"): GMT's
   * CDG Solo System Rules Summary and playsheets, Pack 1 (C&amp;C Ancients) and Pack 2 (EPIC Ancients II). {menu label
   * key, (unused), epic, GMT's published Rules Summary and playsheets, space-separated}.
   */
  public static final String[][] SOLO = {
    { "ui.rules.cdgSolo", "", "false", "https://gmtwebsiteassets.s3.us-west-2.amazonaws.com/CDG_SoloSystem/CDG_Solo_System_Rules.pdf https://gmtwebsiteassets.s3.us-west-2.amazonaws.com/CDG_SoloSystem/Playsheets_Pack_1.pdf" },
    { "ui.rules.cdgSoloEpic", "", "true", "https://gmtwebsiteassets.s3.us-west-2.amazonaws.com/CDG_Solo_Pack2/CDG_Solo_Pack2_Final_Rules.pdf https://gmtwebsiteassets.s3.us-west-2.amazonaws.com/CDG_Solo_Pack2/CDG_Solo_System_Pack2_Playsheets.pdf" } };
  /** A Solo Rules entry: GMT's published PDFs in the browser. */
  public static void showSolo(Component near, String[] e) { for (String u : e[3].split(" ")) VASSAL.tools.BrowserSupport.openURL(u); }
  /** A rule book: GMT's published copy in the browser. */
  public static void showBook(String[] b) { VASSAL.tools.BrowserSupport.openURL(b[1]); }

  /** Whether the module carries this book. */
  public static boolean has(String file) {
    try (InputStream in = open(file)) { return in != null; } catch (Exception e) { return false; }
  }
  static InputStream open(String file) throws java.io.IOException {   // art/ (core standards, "Art outside images/"), or an older module's images/
    VASSAL.tools.DataArchive a = VASSAL.build.GameModule.getGameModule().getDataArchive();
    try { return a.getInputStream("art/" + file); } catch (java.io.IOException e) { return a.getInputStream("images/" + file); }
  }

  /** Copies the book to a temporary file (once a session) and opens it in the system's viewer. */
  public static void show(Component near, String file) {
    new Thread(() -> {   // never on the UI thread (core standards): the copy can take a moment
      try {
        File f = new File(System.getProperty("java.io.tmpdir"), "ccaue-" + file);
        if (!f.isFile() || f.length() == 0) {
          File tmp = new File(f.getPath() + ".part");
          try (InputStream in = open(file)) { Files.copy(in, tmp.toPath(), StandardCopyOption.REPLACE_EXISTING); }
          Files.move(tmp.toPath(), f.toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
        if (java.awt.Desktop.isDesktopSupported() && java.awt.Desktop.getDesktop().isSupported(java.awt.Desktop.Action.OPEN)) java.awt.Desktop.getDesktop().open(f);
        else VASSAL.tools.BrowserSupport.openURL(f.toURI().toString());
      } catch (Exception e) {
        javax.swing.SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(near, I18n.t("ui.rules.failed", String.valueOf(e.getMessage())), I18n.t("ui.rules.menu"), JOptionPane.WARNING_MESSAGE));
      }
    }, "ccaue-rulebook").start();
  }
}
