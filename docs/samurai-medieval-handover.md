# C&C Samurai Battles UE and C&C Medieval UE — kick-off handover (4 Nov 2026)

Goal: two more rules-enforced VASSAL modules on the UE pattern, **CCSB UE** (Commands & Colors: Samurai Battles) and **CCM UE** (Commands & Colors: Medieval). Same architecture, UI spec and working conventions as CCN UE and CCA UE. Build each one the way CCA UE was built: first milestone is the Standard game with one scenario fully enforced, then every scenario converted from the latest v-module.

## 1. Where the code is
| What | Where | Restore |
|---|---|---|
| CCA UE source (the nearest model: blocks, CCA-style card system, 0.0.6) | Dropbox `CCN/_ccauesrc/ccaue-src.bundle` | `git clone ccaue-src.bundle ccaue` |
| CCA UE module | Dropbox `CCN/CCAncientsUltimate.vmod` | — |
| CCN UE source (the original; latest UI ideas land here first) | Dropbox `CCN/_v6src/ccn6-src.bundle` | `git clone ccn6-src.bundle ccn6` |
| CCA UE handover (rulings, audit, decisions) | project doc `claude/cca-ue-handover.md`; also `docs/handover.md` in the bundle | — |

VASSAL 3.8.0 for compiling and the headless harness: `https://github.com/vassalengine/vassal/releases/download/3.8.0/VASSAL-3.8.0-linux.tar.bz2`. This GitHub download works from the cloud workspace; the VASSAL library API does not.

### What carries over from CCA UE (about 6,900 lines)
- **Engine infrastructure, unchanged.** Rename the package (`ccaue` → `ccsbue` / `ccmue`) and keep:
  - `Action`: encoded actions with recorded dice or a per-action seed.
  - `Fair`: secure dice between the two clients, and the commandsandcolors dice service. Label the new modules "CCSBue" and "CCMue".
  - `Msg` / `Text`: language-free messages and the i18n bundles.
  - `Decision`, `GameError`, `Overrides`.
  - `Game`: replay, restore by reflection, the procedure stack, logging, banners and victory.
  - `Board`: hex geometry, sections and line of sight.
- **Engine rules: fork, then rewrite to the game's rule book.** `Types` (units, dice), `Card`, `Orders`, `Moves`, `Combat`, `Scenario`.
- **UI** (`ccaue.ui`, `ccaue.vassal`): the CCN UE layout adapted for blocks and stickers.
  - Status strip, prompt bar, hand column, card table, log, combat window (movable and closeable), animations, sounds.
  - Scenario browser, battle notes, tour, auto-log, VASSAL preferences tab.
- **Tools**:
  - `tools/scen/cca_to_ue.py`: v-module saves to scenario text. It is the template for the new converters.
  - `decode_vsav.py` and `V5Pieces.java` (in the CCN UE repo, `tools/scen`).
  - `tools/build_art.py` (copies art byte for byte).
  - `tools/package.sh` (vmod plus git bundle).
- **Tests and harness:**
  - `ScriptedRules`: forced-dice rule checks.
  - `Soak`: random games on every ready scenario, invariants after every action, replay must match.
  - `RandomPlayer`.
  - `UiSoak`, `ClickPlay` (plays only by board clicks and prompt buttons), `CombatWindowCheck`, `FlipCheck`.
  - `CCAHarness`: real VASSAL 3.8.0 under Xvfb at 1440 × 810. Save and reload must be identical.

## 2. Local sources found on Mark's iMac (Documents and Dropbox only; the home folder `~/Vassal Modules` was not granted)

### Samurai Battles — `Documents/C&C Samurai Battles/`
- **Rules:**
  - `CCSamuraiV2/CC_SamuraiBattles_Rule+Book_FINAL_lowres.pdf`: the rule book (low-res).
  - `CCSamuraiV2/CDG_Solo_System_Rules.pdf`, `CDGPlaysheetSB.pdf` and `CDGSoloSB.pdf`: the CDG solo system.
- **Modules:**
  - `Vassal CCSB WIP/`: `CCSamuraiV1.41.vmod`, `CCSamuraiV2.vmod`, `CCSamuraiV2a.vmod`, `CCSamuraiV2b.vmod`. Find out which is the latest release and check the VASSAL library page.
  - `CCSamuraiV2/`: the unpacked module, with scenario saves G01–G34…
- **Scenarios:**
  - `Standard Scenarios/`: some set-ups.
  - `MY Scenarios Volume 1/Yuki's_Commands_&_Colors_Samurai_Battles_Scenarios_Vol._1.pdf`: community scenarios.
  - `Uedahara.pdf`.
- **Art:** `CCSB Graphics/`, the module's own working art.
- **Logs:** `MT22/` (Sc25, Sc26, Sc40), `G34 RW & G.vlog`, test saves (dragon cards, Ninja Assassin).
- **Site:** commandsandcolors.net/samuraibattles (news: an alternative reskinned Dragon card deck, Nov 2025; a TTS tournament).

### Medieval
- **Modules:**
  - `Documents/Documents – old/Vassal Modules/CCMedievalV1_4.vmod` (plus an unpacked copy).
  - `~/Vassal Modules/CCMedievalV1_4` and `CCMedievalV1_7_ext`: newer, but not granted yet. Ask Mark to grant the folder, or get the latest from the VASSAL library.
  - commandsandcolors.net/medieval has a "VASSAL Module update" news post.
- **Rules:** no CCM rule book PDF found on this Mac. Ask Mark (laptop or iCloud), or use commandsandcolors.net/medieval (rules, FAQ, the Exp #1 Crusades Mid-Eastern Battles post, Dec 2024).
- **Logs:** `Documents/CCM MT20/` (Decimum, Tricamarum, Taginae), `Documents/CCM MT22 (Vikings)/` (VIK01–07, GI02/04/05/07, MT04) with `Scenarios/`.
- **Viking scenarios:** VIK01–09 saves sit in `Documents/C&C Samurai Battles/Standard Scenarios/`. Check which module they belong to (probably Medieval).
- **Not CCM:** the `CCM-*.jpg` files in `CCNapoleonics5_1_0DEV/images` are CCN's Generals, Marshals & Tacticians (GMT) Tactician cards.

## 3. Way of working that Mark expects (from CCN UE and CCA UE)
- **Releases:**
  - Development modules go in his Dropbox `CCN` folder, with the source bundle beside them (`_<x>src/`).
  - Versions are 0.0.x per build, 0.x.0 for a major feature and 1.0.0 for the first production release. Keep a CHANGELOG in the vmod.
- **Names:**
  - Module "Commands & Colors: <Game> - UE".
  - Description in the CCN pattern: "Ultimate Edition - taking <Game> fun to another level!"
  - Roster sides Top / Bottom / Solo, with the army shown beside each, unless the game has fixed sides.
- **In-game text:**
  - Use the game's own terms and spellings. Unit names are capitalised ("… Heavy Infantry unit").
  - Describe places in words (terrain plus section), never as hex coordinates.
  - Never call non-GMT scenarios "fan"; they are community scenarios published via commandsandcolors.net.
- **Art and files:**
  - Never compact or degrade any art or sound that reaches the player without Mark's OK.
  - Use the best art on his machine. Check commandsandcolors.net too; for CCA it had nothing sharper than the module's own art.
  - Delete scratch files you put on his machine.
- **Testing:** test like CCA UE (rule checks, soak, UI click-play, real VASSAL). Look at screenshots at 1440 × 810, the 13-inch laptop benchmark.

## 4. Lessons from CCA UE: get these right from the start
Each of these was a bug or a request found in Mark's first CCA UE play sessions.
1. **Section lines: read them off the board image.** CCA's dotted lines run through the long-row hexes 5 and 9, not the short-row hexes as on CCN's board. Hexes on a line count in both sections.
2. **Leadership-type cards:** a first click on a unit in or beside a leader's hex takes that leader's order. It must not fall silently into a "1 unit of your choice" alternative. Say in the prompt to pick the leader first.
3. **Clicks:** a click on a unit+leader hex orders the unit. Only the visible top of the leader's block orders him to detach, and a prompt note says so.
4. **Automatic ordering (CCN UE):** when all eligible units fit the card, they are ordered for the player.
   - If no leader could be detached, play moves straight on; otherwise the orders stay open to confirm or change.
   - Group cards (CCA's Line Command, Double Time) order the linked group on one click.
5. **Don't end phases automatically.** After a move or a battle the player ends the phase. A phase only passes on at once if nothing at all was possible.
6. **Orders can be taken back** until the first battle or any other roll. The orders re-open, and units that have moved keep theirs.
7. **Leader casualty checks pause:** a LEADER_CHECK decision with a ROLL action, rolled by the other side (or the solo player), by a button or a click on the leader.
8. **Combat window:** one per battle, movable by a drag, closed by a click until the next roll.
9. **Solo or hot-seat board turn:** only after every animation has finished, plus about 0.9 s.
10. **Audit early:** check the engine against the game's rules and FAQ pages on commandsandcolors.net. The site's newer FAQ settled several CCA rulings, and found a missing unit type (plain Light Chariot) and a camp/terrain-maximum ordering error. Record rulings and open questions in the handover. Mark confirms them.
11. **Converter pitfalls:**
    - Decode every save. Detect EPIC/large boards and skip them.
    - Mark every special rule as TODO until it is encoded. A scenario is "ready" only with no TODO left; the browser shows the rest greyed.
    - Unit types must follow the reference sheets, not the piece names. CCA's "Light Chariot" was not a Barbarian Chariot.
    - Reserves, exits, captures, hand growth and sudden-death leaders are scenario keys in the engine: reuse them.

## 5. Suggested first steps (per game)
1. Get the latest v-module (the VASSAL library, or the WIP folder for CCSB and the home folder for CCM). Unpack it, decode all saves, and survey the piece names and grid geometry (as `cca_to_ue.py` does).
2. Extract the rule book text and write the rule deltas against the CCA engine:
   - CCSB: Honor & Fortune, Dragon cards, Samurai/Ashigaru/Ronin units, Ninja and so on, according to the book.
   - CCM: its own unit and leader rules, from the rules Mark supplies.
   - Let the book decide; don't assume CCA rules carry over.
3. Fork the CCA UE engine and UI into the new package. Get the base scenario playable end to end with ScriptedRules and Soak, then the UI.
4. Convert all standard scenarios, encode the special rules, then audit against commandsandcolors.net.
5. Package to Dropbox `CCN/`, and write the game's own handover to the project.

## 6. Questions for Mark before or at the start
- **CCM rule book:** where is it (laptop, iCloud, GMT living rules)? And which CCM module version is current (V1.7?)? May the session read `~/Vassal Modules`?
- **CCSB:** which module is the latest (V2b?), and which Dragon card deck: original, or the reskinned alternative?
- **Order of work:** CCSB first, CCM first, or both in parallel?
- **Higher-resolution sticker or card art** for either game, if any exists.
