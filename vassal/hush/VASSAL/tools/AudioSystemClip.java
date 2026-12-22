package VASSAL.tools;

/**
 * Silent stand-in for Vassal's own AudioSystemClip, used only by the hidden Vassal that makes a v4 log
 * (ccnue.vassal.V4Launch puts it ahead of Vengine.jar on that process's class path; Mark, 2 Dec 2026: "the solution
 * has to be non-intrusive!"). It never touches Java's sound system, so no audio device is opened on any platform.
 * Never loaded by the player's own Vassal: it is shipped as ccnue/vassal/hush/*.bin, not as a class.
 */
public class AudioSystemClip implements AudioClip {
  public AudioSystemClip(java.net.URL url) { }
  public AudioSystemClip(java.io.InputStream in) { }
  @Override public void play() { }
}
