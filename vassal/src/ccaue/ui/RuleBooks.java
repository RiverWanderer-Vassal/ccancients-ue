package ccaue.ui;

import java.awt.Component;
import java.io.File;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import javax.swing.JOptionPane;

/**
 * Help › Rules (Mark, 22 Nov 2026: "All C&C modules should have rule books."): GMT's own rule books, carried in the
 * module as they are (images/rules_base.pdf, the 5th edition rule book of 2018; images/rules_epic.pdf, the Epic
 * Ancients II rules), opened in the computer's PDF viewer so they can be searched, zoomed and printed. Copied into art/
 * from iCloud CCUE/CCA/src/rules (README, "Art"). Possibly core: a game names its books, core opens them.
 */
public final class RuleBooks {
  private RuleBooks() {}

  /** The books: {menu label key, file in images/}. */
  public static final String[][] BOOKS = { { "ui.rules.base", "rules_base.pdf" }, { "ui.rules.epic", "rules_epic.pdf" } };

  /**
   * Help › Rules › Solo Rules (Mark, 29 Nov 2026: "include a link to the solo rules and relevant player sheet
   * (combined)"): GMT's CDG Solo System Rules Summary with the C&C Ancients playsheet (Pack 1) and with the EPIC Ancients
   * II playsheet (Pack 2), one PDF each (art/cdg_rules_cca*.pdf, tools/make_cdg_rules.py). {menu label key, file, epic,
   * GMT's own published Rules Summary and playsheets, opened instead in a build without the file (the Guest: Mark,
   * 29 Nov 2026, "just provide links to the GMT published rules then")}.
   */
  public static final String[][] SOLO = {
    { "ui.rules.cdgSolo", "cdg_rules_cca.pdf", "false", "https://gmtwebsiteassets.s3.us-west-2.amazonaws.com/CDG_SoloSystem/CDG_Solo_System_Rules.pdf https://gmtwebsiteassets.s3.us-west-2.amazonaws.com/CDG_SoloSystem/Playsheets_Pack_1.pdf" },
    { "ui.rules.cdgSoloEpic", "cdg_rules_cca_epic.pdf", "true", "https://gmtwebsiteassets.s3.us-west-2.amazonaws.com/CDG_Solo_Pack2/CDG_Solo_Pack2_Final_Rules.pdf https://gmtwebsiteassets.s3.us-west-2.amazonaws.com/CDG_Solo_Pack2/CDG_Solo_System_Pack2_Playsheets.pdf" } };
  /** A Solo Rules entry: the module's PDF, or GMT's published ones in the browser. */
  public static void showSolo(Component near, String[] e) {
    if (has(e[1])) show(near, e[1]); else for (String u : e[3].split(" ")) VASSAL.tools.BrowserSupport.openURL(u);
  }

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
