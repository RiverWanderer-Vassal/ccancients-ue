// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
package ccaue.ui;
import ccue.show.Clock;
import ccue.engine.Msg;

import ccaue.engine.*;
import ccaue.engine.Types.Kind;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.*;
import javax.sound.sampled.*;

/**
 * Sound effects, driven by the new log entries and dice rolls since the last screen refresh, so loading or rebuilding a
 * game is silent. From the v4 module: card flip, dice, shuffle and marching feet. Battle sounds (Mark, 17 Nov 2026), by
 * unit type, from real CC0 recordings mixed in tools/sounds_real_ancients.py and CCN UE's gallop and collapse:
 * <ul>
 *   <li>moving: foot marching; cavalry and camels the gallop; chariots their own (heavy, or light and barbarian);
 *       elephants a herd's slow tread;</li>
 *   <li>missile fire: bow units arrows, slingers stones, war machines the machine, every other unit javelins;</li>
 *   <li>close combat (and battle back, First Strike): foot the clash of shields and blades (with or without yells, at
 *       random); cavalry and camels charging into it; chariots crashing into it; elephants charging (two mixes, at random);</li>
 *   <li>a unit eliminated: the collapse.</li>
 * </ul>
 */
public final class Sounds {
  private Sounds() {}
  private static final Map<String, byte[]> DATA = new HashMap<>();
  private static int heard = -1;
  private static Game heardGame;

  /** Everything the game has done so far counts as heard: a film's stretch left out is heard as its interlude's own
   *  music and march only, never as its steps' sounds all at once as the board jumps (core film standard "A film is heard
   *  as it is seen", core v0.78.0; Mark, 5 Dec 2026: "are you not cutting out sound when you summarise a sequence?"). */
  public static void heardAll(Game g) { heardGame = g; heard = g.logMsgs().size(); rollsGame = g; rollsHeard = g.rolls.size(); }
  /** Called on every refresh: plays the sounds for log entries added since last time (at most one of each per batch). */
  public static void update(Game g) {
    List<Msg> log = g.logMsgs();
    if (g != heardGame && heardGame != null && heard >= 0 && log.size() >= heard && log.size() - heard <= 30) heardGame = g;   // same game rebuilt by an action
    if (g != heardGame || heard < 0 || log.size() < heard || log.size() - heard > 30) { heardGame = g; heard = log.size(); return; }
    if (!ViewOptions.on(ViewOptions.Opt.SOUND)) { heard = log.size(); return; }
    Set<String> done = new HashSet<>();
    int delay = 0, fought = foughtMs(g), cards = 0;
    // units moving together are heard as one body, a little fuller as it grows (Mark, 22 Nov 2026: "just slightly louder
    // and slightly more sustained"), never one sound for each; a leader moving on his own, a softer gallop
    Map<String, Integer> movers = new HashMap<>(); boolean unitMoved = false;
    for (int i = heard; i < log.size(); i++) if (log.get(i).key.equals("log.moves")) {
      String s = moveSound(g, log.get(i)); movers.merge(s, 1, Integer::sum); if (!isLeader(g, log.get(i))) unitMoved = true;
    }
    boolean keyOnly = ViewOptions.on(ViewOptions.Opt.SOUND_KEY_ONLY);   // Key moments: the dice, the hits, the losses
    for (int i = heard; i < log.size(); i++) {
      String k = log.get(i).key;
      if (keyOnly && !(k.equals("log.firstStrike") || k.equals("log.eliminated") || k.equals("log.leaderEliminated") || k.equals("log.roll") || k.equals("log.rollLeader") || k.equals("log.cardRoll")
          || k.equals("log.leaderCheck") || k.equals("log.marshCheck") || k.equals("log.rampageRoll") || k.equals("log.escape"))) continue;
      // a loss is heard once the battle's volleys have struck, as its figures fall (Mark, 22 Nov 2026)
      // the film's elimination at the table too: the low horn over the thud of each block (BoardCanvas), not the crash
      // (Mark, 24 Nov 2026, option B for films; 25 Nov 2026: what the films decide, the game does)
      if (k.equals("log.eliminated")) { delay = once(done, "snd_elim_horn.wav", Math.max(delay, fought), 0); continue; }
      if (k.equals("log.leaderEliminated")) { delay = once(done, leaderLost(log, i), Math.max(delay, fought), leaderGap()); continue; }
      // a card played is heard as one soft flip for each card, about half as loud as a die roll (trimDb), a little
      // apart when several land together (Mark, 26 Nov 2026: "one sound per card - not too loud about half the volume
      // of a single die roll"); a draw, one flip for the lot
      // First Strike: its card lands and its call sounds the moment the card shows on the battlefield (after the melee's
      // balloon opens), not before it (Mark, 26 Nov 2026: "It should sound immediately FS displays")
      if (k.equals("log.firstStrike")) { int at = Math.max(0, firstStrikeLead.getAsInt()); play(FLIP, at); cards++; if (done.add("snd_first_strike.wav")) play("snd_first_strike.wav", at); delay = Math.max(delay, at); continue; }   // Mark, 23 Nov 2026
      if (CARD_KEYS.contains(k)) { delay += cards++ > 0 ? CARD_GAP : 0; play(FLIP, delay); }
      else if (k.equals("log.draws")) { if (cards == 0) delay = once(done, FLIP, delay, 0); }
      else if (k.equals("log.deckExhausted") || k.equals("log.spartacusReshuffle")) delay = once(done, "Shuffle.wav", delay, 0);
      else if (k.equals("log.moves") && isLeader(g, log.get(i))) { if (!unitMoved) delay = once(done, LEADER_ALONE, delay, 0); }
      else if (k.equals("log.moves")) { String s = moveSound(g, log.get(i)); delay = once(done, body(s, movers.getOrDefault(s, 1)), delay, 0); }
      else if (STEP_KEYS.contains(k)) {
        // a retreat or evade of several hexes is one movement, heard as one sound lasting as long as it does (Mark,
        // 24 Nov 2026: "in one movement with sound effects to match the entire movement, not step by step")
        int who = pid(log.get(i));
        if (!done.add("step:" + who)) continue;
        int steps = 0; for (int j = i; j < log.size(); j++) if (STEP_KEYS.contains(log.get(j).key) && pid(log.get(j)) == who) steps++;
        String snd = isLeader(g, log.get(i)) ? LEADER_ALONE : moveSound(g, log.get(i));
        delay = once(done, steps > 2 ? snd + (snd.contains("|") ? "" : "|g=1") + "|s=" + Math.min(3, steps - 2) : snd, delay, 0);
      }
      else if (k.equals("log.escape")) delay = once(done, "Roll_Dice.wav", delay, (int) (BoardCanvas.ESC_PAUSE + BoardCanvas.HEX_MS));   // as his dice are thrown, after the legend
      else if (k.equals("log.roll") || k.equals("log.rollLeader") || k.equals("log.cardRoll") || k.equals("log.leaderCheck") || k.equals("log.marshCheck") || k.equals("log.rampageRoll"))
        delay = once(done, "Roll_Dice.wav", delay, 0);
    }
    heard = log.size();
    battle(g);
  }

  /** A leader lost (Mark, 19 Nov 2026: "short sad sound for a leader loss on LCC1 or in melee, very sad for a leader loss
   *  on 2 dice"; core standards "A leader lost is mourned"): the lament when the two-dice casualty check took him (two
   *  helmets, the unlikely loss), else the short sad call (a one-die check, a melee or a marsh). Made by
   *  tools/make_leader_sounds.py. */
  static String leaderLost(List<Msg> log, int at) {
    for (int j = at - 1; j >= Math.max(0, at - 4); j--) {
      Msg m = log.get(j);
      if (m.key.equals("log.leaderCheck")) {
        for (Object o : m.args) if (o instanceof Msg.Dice) return ((Msg.Dice) o).faces.size() >= 2 ? "snd_leader_lost_grave.wav" : "snd_leader_lost.wav";
        break;
      }
    }
    return "snd_leader_lost.wav";
  }
  /** After the deciding dice have landed (the roll's own sound and the dice on the table first). */
  static int leaderGap() { return ViewOptions.on(ViewOptions.Opt.ANIMATION) || ViewOptions.on(ViewOptions.Opt.DICE_ON_BOARD) ? 1100 : 300; }

  /** The card sound, and the log lines that are a card played (one flip each), CARD_GAP ms apart. */
  static final String FLIP = "Flip.wav";
  static final int CARD_GAP = 220;
  static final Set<String> CARD_KEYS = new HashSet<>(Arrays.asList("log.plays", "log.epicField", "log.epicInspired", "log.epicArmy"));
  /** A leader riding on his own: the gallop, softer. */
  static final String LEADER_ALONE = "snd_move_gallop.wav|g=0.45";
  /** A move sound for n units moving together: from 2 a little louder and longer (an echo of itself just behind), at most
   *  as for 6, however many there are. "name|g=gain|s=sustain copies". */
  static String body(String s, int n) {
    if (n < 2) return s;
    int m = Math.min(n, 6);
    return s + "|g=" + String.format(Locale.ROOT, "%.2f", 1 + 0.06 * (m - 1)) + "|s=" + (m >= 4 ? 2 : 1);
  }
  /** The log lines of a movement made a hex at a time: a retreat, an evade, a breakthrough's advance and extra hex. */
  public static final Set<String> STEP_KEYS = new HashSet<>(Arrays.asList("log.retreats", "log.evadeStep", "log.leaderEvades", "log.momentum", "log.cavExtra"));
  static int pid(Msg m) { return m != null && m.args.length > 0 && m.args[0] instanceof Msg.P ? ((Msg.P) m.args[0]).id : -1; }
  static boolean isLeader(Game g, Msg m) {
    if (m == null || m.args.length == 0 || !(m.args[0] instanceof Msg.P)) return false;
    try { return g.piece(((Msg.P) m.args[0]).id).isLeader(); } catch (RuntimeException e) { return false; }
  }
  /** A sound's file and its shaping ("file.wav|g=0.5|s=1"): {file, gain, sustain copies}. */
  static Object[] shaped(String name) {
    String[] p = name.split("\\|"); double gain = 1; int sus = 0;
    for (int i = 1; i < p.length; i++) { if (p[i].startsWith("g=")) gain = Double.parseDouble(p[i].substring(2)); else if (p[i].startsWith("s=")) sus = Integer.parseInt(p[i].substring(2)); }
    return new Object[] { p[0], gain, sus };
  }
  /** The movement sound for the unit a log line names: by its kind. */
  static String moveSound(Game g, Msg m) {
    Kind k = kindOf(g, m);
    if (k == null) return "move_foot.wav";
    if (k.elephant()) return "snd_move_elephants.wav";
    if (k == Kind.HCH) return "snd_move_chariot_heavy.wav";
    if (k.chariot()) return "snd_move_chariot_light.wav";
    if (!k.foot) return "snd_move_gallop.wav";   // cavalry and camels
    return "move_foot.wav";
  }
  static Kind kindOf(Game g, Msg m) {
    if (m == null || m.args.length == 0 || !(m.args[0] instanceof Msg.P)) return null;
    try { Piece p = g.piece(((Msg.P) m.args[0]).id); return p.isLeader() ? null : p.kind; } catch (RuntimeException e) { return null; }
  }

  // ---- battle: one sound for each attack's roll, in step with the combat animation (and the battle close-up)
  private static int rollsHeard = -1;
  private static Game rollsGame;
  private static final Random pickRandom = new Random();
  static void battle(Game g) {
    int n = g.rolls.size();
    boolean same = g == rollsGame || (rollsGame != null && rollsHeard >= 0 && n >= rollsHeard && n - rollsHeard <= 6);
    if (!same || rollsHeard < 0 || n < rollsHeard || n - rollsHeard > 6 || !ViewOptions.on(ViewOptions.Opt.SOUND)) { rollsGame = g; rollsHeard = n; return; }
    rollsGame = g;
    int delay = ViewOptions.on(ViewOptions.Opt.BATTLE_CLOSEUP) && !BoardCanvas.balloons && !ViewOptions.on(ViewOptions.Opt.COMBAT_BALLOONS) ? 450 : 0;   // the close-up zooms in first (a film's balloon does not hold the volley back)
    for (int i = rollsHeard; i < n; i++) {
      String s = battleSound(g, g.rolls.get(i));
      if (s == null) continue;
      Long at = strikeAt.get(i);   // a roll the board charges at a time of its own (an elephant's Rampage, one target after another)
      if (at != null) { play(s, (int) Math.max(0, at - Clock.now())); continue; }
      play(s, delay); delay += 900;
    }
    rollsHeard = n;
  }
  /** How long this step's battle volleys take to strike (0 with none): as {@link #battle} times them, and the board's
   *  close-up (BoardCanvas.resultsAt). */
  static int foughtMs(Game g) {
    int n = g.rolls.size(), from = g == rollsGame || rollsGame != null ? rollsHeard : -1;
    if (from < 0 || n < from || n - from > 6) return 0;
    int m = 0; for (int i = from; i < n; i++) if (battleSound(g, g.rolls.get(i)) != null) m++;
    if (m == 0) return 0;
    int volleys = (ViewOptions.on(ViewOptions.Opt.BATTLE_CLOSEUP) ? ccue.ui.CloseUpCamera.IN_MS : 0) + (m - 1) * 900 + CombatAnim.DUR * 9 / 10;
    return (int) Math.max(volleys, resultsAt - Clock.now());   // and the dice landed and read (BoardCanvas.animateNewRolls, called first)
  }
  /** When the board shows the latest step's battle results (its dice landed and read, its volleys struck): set by
   *  BoardCanvas.animateNewRolls before {@link #update} is called (core standard "The board never runs ahead of the game"). */
  static long resultsAt;
  /** Roll index -> when the board's charge for it starts, for rolls it times itself (BoardCanvas.rampagePhase, Mark
   *  29 Nov 2026: the elephant's trumpet with each charge, not all four at once); refilled with each step's rolls. */
  static final Map<Integer, Long> strikeAt = new HashMap<>();
  /** The sound for one roll, or null if it is not an attack (a Leader check, a Rally, a card's dice). */
  static String battleSound(Game g, Game.Roll r) {
    if (r.title == null || r.title.args.length == 0 || !(r.title.args[0] instanceof Msg.P)) return null;
    String key = r.title.key;
    if ((key.equals("roll.rampage") || key.equals("roll.trampled")) && r.title.args.length > 1) return pickRandom.nextBoolean() ? "snd_elephant_melee_a.wav" : "snd_elephant_melee_b.wav";   // the elephant charging
    boolean ranged = key.equals("roll.ranged");
    boolean melee = key.equals("roll.close") || key.equals("roll.bonus") || key.equals("roll.battleBack") || key.equals("roll.firstStrike");
    if (!ranged && !melee) return null;
    Piece a; try { a = g.piece(((Msg.P) r.title.args[0]).id); } catch (RuntimeException e) { return null; }
    Kind k = a.kind;
    if (k == null) return melee ? clash() : "snd_javelins.wav";
    if (ranged) {
      String base = k.warMachine() ? "snd_machine" : k == Kind.LB || k == Kind.LBC ? "snd_arrows" : k == Kind.LS ? "snd_sling" : "snd_javelins";   // javelins: light foot and horse, light chariots, the pilum
      return base + rangedLevel(g, r) + ".wav";
    }
    if (k.elephant()) return pickRandom.nextBoolean() ? "snd_elephant_melee_a.wav" : "snd_elephant_melee_b.wav";
    if (k == Kind.HCH) return "snd_chariot_melee_heavy.wav";
    if (k.chariot()) return "snd_chariot_melee_light.wav";
    if (!k.foot) return "snd_cav_melee.wav";
    return clash();
  }
  /** Ranged fire by its effect (Mark, 18 Nov 2026): no strike home ("_miss") when nothing hit and nothing made the target
   *  retreat; a softer one ("_soft") for a retreat only, or a single hit on a unit of 4 blocks or more; the full sound
   *  (strikes and cracks) for real damage. From the roll's own record (hits and flags counted). */
  static String rangedLevel(Game g, Game.Roll r) {
    int hits = Math.max(0, r.hits), flags = Math.max(0, r.flags);
    if (hits == 0) return flags == 0 ? "_miss" : "_soft";
    if (hits == 1) {
      try {
        Piece t = r.targetId > 0 ? g.piece(r.targetId) : null;
        if (t != null && !t.isLeader()) {
          int before = t.gone ? g.strengthBeforeLoss(t.id) : Math.min(Math.max(t.startBlocks, t.blocks), t.blocks + 1);
          if (before >= 4) return "_soft";
        }
      } catch (RuntimeException e) { }
    }
    return "";
  }
  static String clash() { return pickRandom.nextBoolean() ? "snd_clash_a.wav" : "snd_clash_b.wav"; }
  private static int once(Set<String> done, String name, int delay, int gap) {
    if (!done.add(name)) return delay;
    int at = delay + gap; play(name, at); return at;
  }

  /** How long after a step the First Strike card shows on the battlefield (BoardCanvas: after the melee's balloon opens). */
  /** When the last sound already scheduled starts (ms clock): moves from a turn-based game's room wait for it, so a
   *  turn's bell never rings before the hits of the fight before it (as CCN, Turn-based play back). */
  static volatile long pendingUntil;
  public static boolean pending() { return System.currentTimeMillis() < pendingUntil; }
  public static volatile java.util.function.IntSupplier firstStrikeLead = () -> 0;
  public static void play(String name, int delayMs) {
    if (heardInFilm == null) pendingUntil = Math.max(pendingUntil, System.currentTimeMillis() + Math.max(0, delayMs) + 150);
    if (delayMs <= 0) { start(name); return; }
    Clock.later(delayMs, () -> start(name));
  }
  /** A film being made: each sound as it would be heard, {time on the film clock, file name}, for the video's own sound
   *  track (Mark, 22 Nov 2026: "The sound needs to be on the recording itself!"). Null at the table. */
  public static volatile List<Object[]> heardInFilm;
  /** A sound on a film's track at {@code at} (the film clock), when a film is being made. A film's elimination is the
   *  quieter collapse with a low horn (Mark, 24 Nov 2026, option B: with a thud for each block lost and a chime as the
   *  banner lands, GameFilm and BoardCanvas). */
  public static void filmSound(String name, long at) {
    List<Object[]> f = heardInFilm; if (f == null) return;
    if (!filmEffects && !name.startsWith("film_")) return;   // Make video's "Sound effects" off: the music only
    if (name.equals("snd_collapse.wav")) name = "snd_elim_horn.wav";
    synchronized (f) { f.add(new Object[] { at, name }); }
  }
  /** A sound at {@code at} on the clock: on a film's track when one is being made, else heard at the table then (Mark,
   *  25 Nov 2026: the film's look and sound are the game's: "it translates directly back into the spec for the game"). */
  public static void at(String name, long at) {
    if (heardInFilm != null) { filmSound(name, at); return; }
    if (muted || !ViewOptions.on(ViewOptions.Opt.SOUND) || ViewOptions.on(ViewOptions.Opt.SOUND_KEY_ONLY) && !name.startsWith("snd_hit_thud")) return;
    play(name, (int) Math.max(0, at - Clock.now()));
  }
  /** No sound at all: a video being made (Mark, 21 Nov 2026: "when making a video - don't play its sounds on the local
   *  computer during transcription"). GameFilm sets it, and -Dccaue.mute=true. */
  public static volatile boolean muted = Boolean.getBoolean("ccaue.mute");
  /** A film's sound effects (Make video's "Sound effects"); off, its track carries the music alone. */
  public static volatile boolean filmEffects = true;
  private static void start(String name) {
    List<Object[]> f = heardInFilm;
    if (f != null) { filmSound(name, Clock.now()); return; }
    if (muted) return;
    Object[] sh = shaped(name); double gain = (Double) sh[1] * Math.pow(10, trimDb((String) sh[0]) / 20); int sus = (Integer) sh[2];
    byte[] b = bytes((String) sh[0]); if (b == null) return;
    if (varied((String) sh[0]) && sus == 0) {   // a fresh take each time (Mark, 27 Nov 2026), made off the caller's thread
      final String nm = (String) sh[0]; final long seed = pickRandom.nextLong(); final double gn = gain;
      new Thread(() -> { float[] m = GameFilm.decode(nm); if (m == null) return; play0(wav(vary(nm, m, new Random(seed))), gn, 0); }, "ccaue-sound-vary").start();
      return;
    }
    for (int k = 1; k <= sus; k++) play0(b, gain * (k == 1 ? 0.55 : 0.35), 240 * k);
    play0(b, gain, 0);
  }
  /**
   * The sounds heard over and over, each played a little differently every time (Mark, 27 Nov 2026: "can you randomise /
   * vary some of the repetitive sounds abit - especially the meleeing sounds?"): the battle sounds (melee clashes and
   * impacts, volleys, hits) and the marching and galloping. Each take is pitched and paced up to about 8% up or down, a
   * couple of dB louder or softer, and starts a moment in; a melee is now and then doubled by a second take of itself a
   * fraction of a second behind, softer and at another pitch, so two clashes are rarely alike. Same at the table and in
   * films (GameFilm.soundTrack, seeded by its moment so a film is the same each time it is made).
   */
  static boolean varied(String file) {
    return file.startsWith("snd_clash") || file.startsWith("snd_cav_melee") || file.startsWith("snd_chariot_melee") || file.startsWith("snd_elephant_melee")
        || file.startsWith("snd_hit_thud") || file.startsWith("snd_arrows") || file.startsWith("snd_javelins") || file.startsWith("snd_sling") || file.startsWith("snd_machine")
        || file.startsWith("snd_move_") || file.equals("move_foot.wav");
  }
  static boolean melee(String file) { return file.startsWith("snd_clash") || file.startsWith("snd_cav_melee") || file.startsWith("snd_chariot_melee") || file.startsWith("snd_elephant_melee"); }
  /** One take of a sound (mono at GameFilm.RATE): see {@link #varied}. */
  static float[] vary(String file, float[] c, Random r) {
    if (c == null || c.length < 64 || !varied(file)) return c;
    boolean m = melee(file);
    double rate = Math.pow(2, (r.nextDouble() * 2 - 1) * (m ? 0.12 : 0.08)), gain = Math.pow(10, (r.nextDouble() * 2 - 1) * 2.5 / 20);
    int skip = m ? (int) (r.nextDouble() * 0.06 * GameFilm.RATE) : 0;
    float[] o = resample(c, rate, skip, gain);
    if (m && r.nextDouble() < 0.45) {   // doubled: a second take of itself, a little behind
      double rate2 = rate * Math.pow(2, (r.nextBoolean() ? 1 : -1) * (0.05 + r.nextDouble() * 0.08));
      float[] o2 = resample(c, rate2, (int) (r.nextDouble() * 0.1 * GameFilm.RATE), gain * (0.35 + r.nextDouble() * 0.2));
      int lag = (int) ((0.08 + r.nextDouble() * 0.18) * GameFilm.RATE);
      float[] mx = new float[Math.max(o.length, o2.length + lag)];
      for (int j = 0; j < o.length; j++) mx[j] += o[j];
      for (int j = 0; j < o2.length; j++) mx[j + lag] += o2[j];
      float peak = 0, peak0 = 0; for (float v : mx) peak = Math.max(peak, Math.abs(v)); for (float v : o) peak0 = Math.max(peak0, Math.abs(v));
      if (peak > peak0 * 1.1f && peak > 0) for (int j = 0; j < mx.length; j++) mx[j] *= peak0 * 1.1f / peak;   // no louder than one take
      o = mx;
    }
    int fade = Math.min(o.length / 4, GameFilm.RATE / 200); for (int j = 0; j < fade; j++) o[j] *= j / (float) fade;   // no click where it starts
    return o;
  }
  static float[] resample(float[] c, double rate, int skip, double gain) {
    int n = (int) ((c.length - skip) / rate); if (n <= 0) return new float[0];
    float[] o = new float[n];
    for (int j = 0; j < n; j++) { double x = skip + j * rate; int i = (int) x; double f = x - i; float a = c[i], b = i + 1 < c.length ? c[i + 1] : 0f; o[j] = (float) ((a + (b - a) * f) * gain); }
    return o;
  }
  /** Mono samples as a 16-bit WAV file. */
  static byte[] wav(float[] m) {
    java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream(44 + m.length * 2);
    try {
      GameFilm.le(o, 0x46464952L, 4); GameFilm.le(o, 36 + m.length * 2L, 4); GameFilm.le(o, 0x45564157L, 4); GameFilm.le(o, 0x20746d66L, 4);
      GameFilm.le(o, 16, 4); GameFilm.le(o, 1, 2); GameFilm.le(o, 1, 2); GameFilm.le(o, GameFilm.RATE, 4); GameFilm.le(o, GameFilm.RATE * 2L, 4); GameFilm.le(o, 2, 2); GameFilm.le(o, 16, 2);
      GameFilm.le(o, 0x61746164L, 4); GameFilm.le(o, m.length * 2L, 4);
      for (float v : m) { int x = Math.round(Math.max(-1f, Math.min(1f, v)) * 32767); o.write(x & 0xff); o.write((x >> 8) & 0xff); }
    } catch (java.io.IOException e) { throw new IllegalStateException(e); }
    return o.toByteArray();
  }
  /**
   * The bangs and crashes of close combat brought down against the rest, at the table and in films alike (Mark, 24 Nov
   * 2026: "The bang crash sounds are just a bit too much"; 25 Nov 2026: "tone down the crashes and bangs in the melees"):
   * the clashes, chariot and cavalry impacts by 8 dB, the elephants (the loudest) by 10 dB; the collapse by 2 dB.
   */
  public static double trimDb(String file) {
    return file.startsWith("snd_elephant_melee") || file.equals("snd_move_elephants.wav") ? -10
        : file.startsWith("snd_clash") || file.startsWith("snd_chariot_melee") || file.equals("snd_cav_melee.wav") ? -8
        : file.equals("snd_collapse.wav") ? -2
        : file.equals(FLIP) ? -6 : 0;   // half a die roll's level (the two files are recorded alike)
  }
  private static void play0(byte[] b, double gain, int after) {
    new Thread(() -> {
      try (AudioInputStream in = AudioSystem.getAudioInputStream(new ByteArrayInputStream(b))) {
        if (after > 0) Thread.sleep(after);
        Clip c = AudioSystem.getClip(); c.open(in);
        if (gain != 1 && c.isControlSupported(FloatControl.Type.MASTER_GAIN)) {
          FloatControl fc = (FloatControl) c.getControl(FloatControl.Type.MASTER_GAIN);
          fc.setValue((float) Math.max(fc.getMinimum(), Math.min(fc.getMaximum(), 20 * Math.log10(gain))));
        }
        c.addLineListener(ev -> { if (ev.getType() == LineEvent.Type.STOP) c.close(); });
        c.start();
      } catch (Exception | LinkageError ignored) { }   // no audio device: stay silent
    }, "ccaue-sound").start();
  }
  static synchronized byte[] bytes(String name) {
    return DATA.computeIfAbsent(name, n -> {
      try (InputStream in = Art.stream(n)) { return in == null ? null : in.readAllBytes(); } catch (Exception e) { return null; }
    });
  }
}
