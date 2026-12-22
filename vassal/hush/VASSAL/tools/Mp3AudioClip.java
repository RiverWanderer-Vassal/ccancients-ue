package VASSAL.tools;

/** Silent stand-in for Vassal's Mp3AudioClip in the hidden Vassal that makes a v4 log (see AudioSystemClip here). */
public class Mp3AudioClip implements AudioClip {
  public Mp3AudioClip(String name) { }
  public Mp3AudioClip(java.net.URL url) { }
  @Override public void play() { }
}
