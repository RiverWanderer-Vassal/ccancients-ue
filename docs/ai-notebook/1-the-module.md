Commands & Colors: Ancients - Ultimate Edition for Vassal (CCA UE), the rules-enforced Vassal module. This file is a source for the "using the module" notebook: questions about the module itself (menus, buttons, options, online play, the computer player, films and reports). Questions about the game's rules belong to the rules notebook.

# Commands & Colors: Ancients - Ultimate Edition for Vassal 0.1.426: module description and reuse guide

Generated from the source at packaging (2 Jan 2027, cc-ue-core v0.249.0 (d107865)). It travels with the release: `CCAncientsUltimate.vmod`, its Guest/public builds, the version stub and the private source bundle. Part 1 says what the module is; Part 2 says how to reuse what it is made of.

## Part 1. The module

- **Name:** Commands & Colors: Ancients - Ultimate Edition for Vassal (in the Vassal library; outside Vassal, "Commands & Colors: Ancients - Ultimate Edition for Vassal for Vassal")
- **Version:** 0.1.426; **library description:** Taking Ancients fun to another level!
- **Vassal:** written for 3.8.0 and later; package `ccaue` (game) on `ccue` (shared core, cc-ue-core v0.249.0 (d107865))

A fully rules-enforced VASSAL module for Richard Borg's Commands & Colors: Ancients (GMT Games), "CCA UE". The module plays the rules for the players: it offers only legal orders, moves and battles, rolls and resolves combat, retreats, evasion, battle back, leader casualty checks and banners, and keeps the game record. It was built on the architecture of Commands & Colors: Napoleonics Ultimate Edition and shares its core (`ccue`) with the other UE modules.

**For players:** standard and Epic games, two to eight players on the VASSAL server, by email, hot seat or against the computer player (Varrobot); the solo systems (Power of Three, the GMT CDG Solo System, First Strike fog of war); the scenarios of the base game and the expansions with Community scenarios from commandsandcolors.net, in a scenario browser with the GMT set-up sheet view; a tutorial; rule books under Help; signed Fair Play dice; game reports, and videos of a finished game made inside the module. A Guest build joins and opens games for players without the full module.

**For developers:** the whole game is a scenario plus a log of actions that carry their own dice, so saves, logs, online play, undo, the computer player and video are all replay. The rules engine is plain Java with no VASSAL dependency and is tested by forced-dice rule checks and random-game soaks. Unofficial: not a GMT product and not endorsed by GMT Games or Richard Borg.

### Editions built from this source
- `tools/package.sh [version]`: (commit first: the bundle holds the committed history)
- `tools/package.sh [version] --guest`: the Guest Module (#20), build/CCAncientsUltimate-Guest.vmod: the same code, name and version WITHOUT the set-up code (ccaue/vassal/Setup, the stand-alone runner) and without the playable scenario library; it carries a browse catalogue instead (headers, notes, preview pictures; tools/java BrowseCatalogue) (Mark, 14 Nov 2026).

### What is new in 0.1.426

```
0.1.426 (2 Jan 2027) - Your hand in its own window; Varrobot takes ground more carefully
- Opening a game with hidden hands while the dice site was busy could leave your own hand face down until the game was
  opened again, with a wrong message that another computer held your side's cards. The hand now just shows a few
  seconds later. (Also in four-army games.)
- The check of whether this computer needs light graphics now counts only the module's own drawing, so a computer that
  was busy with other work when first checked is no longer judged slow. It is checked once more at the next opening;
  a Full or Light choice of your own stays.
- Your hand now opens in a window of its own by default, once the cards are dealt, sized to show your whole hand with
  the cards side by side, and the battlefield uses the room the hand used to take. A size or place you give the window is
  kept. You can still put the hand back on the screen with a Shift-drag to an edge, or from More... > Hand. The solo
  Card Driven Game display keeps the hand in its column, as before.
- Games started with this version ask a player on an older version of the module to update first, where the game uses a
  rule the older module would play differently. Two such rules had been missed before (how a Leader evades, and which
  cards count for the First Strike pause), so two computers could have drifted apart; now every rule is checked.
- Varrobot plays Double Time and Line Command for a group of linked foot units it can really order together, and
  starts with the unit whose linked group is strongest. Before, it could play Double Time for one lone unit (Akragas,
  issue 220).
- Varrobot weighs the enemy's whole turn before taking ground with a unit that gets no bonus Close Combat, so a weak
  unit no longer steps forward alone among several enemy units (Akragas, issue 220). In 3,636 paired games the blocks
  lost by units just after taking ground fell from 456 to 207, with as many attacks as before.
- Quit the module before replacing the file.
```

### Materials in the module

Counted from the built module `CCAncientsUltimate.vmod`. Families are the file-name prefix before the first `_`.

**Images:** 403 files, 49.5 MB

| Family | Files | MB | Examples |
|---|---:|---:|---|
| `fig` | 109 | 2.52 | `fig_bar_cav_hvy.png`, `fig_bar_cav_lt.png`, `fig_bar_cav_med.png` |
| `epic` | 37 | 8.05 | `epic_card_clash_of_shields.gif`, `epic_card_coordinated_advance.gif`, `epic_card_coordinated_attack.gif` |
| `grk` | 20 | 0.35 | `grk_banner.png`, `grk_camels.png`, `grk_cav_hvy.png` |
| `est` | 19 | 0.36 | `est_banner.png`, `est_cav_camel.png`, `est_cav_camel_cat.png` |
| `aid` | 18 | 24.33 | `aid_exp3_cc.jpg`, `aid_exp3_mounted.jpg`, `aid_exp4_mounted.jpg` |
| `v43tb` | 18 | 0.05 | `v43tb_charts.png`, `v43tb_clocks.png`, `v43tb_combat.png` |
| `rom2` | 15 | 0.25 | `rom2_banner.png`, `rom2_cav_hvy.png`, `rom2_cav_lt.png` |
| `rom` | 15 | 0.25 | `rom_aux.png`, `rom_cav_hv.png`, `rom_cav_lt.png` |
| `car` | 14 | 0.24 | `car_aux.png`, `car_cav_hv.png`, `car_cav_lt.png` |
| `rom3` | 14 | 0.25 | `rom3_banner.png`, `rom3_cav_hvy.png`, `rom3_cav_hvy_cat.png` |
| `order` | 13 | 1.33 | `Order 2 Center.gif`, `Order 2 Left.gif`, `Order 2 Right.gif` |
| `cca` | 12 | 5.10 | `CCA Exp2 ref1.jpg`, `CCA Exp2 ref2.jpg`, `CCA Exp4 ref1.jpg` |
| `bar` | 12 | 0.21 | `bar_banner.png`, `bar_cav_hvy.png`, `bar_cav_lt.png` |
| `spa` | 12 | 0.18 | `spa_banner.png`, `spa_cav_lt.png`, `spa_cav_med.png` |
| `box` | 7 | 1.51 | `box cover.JPG`, `box_base.jpg`, `box_exp1.jpg` |
| `wall` | 4 | 0.14 | `wall_corner1.png`, `wall_gate1.png`, `wall_gate2.png` |
| `inspired` | 3 | 0.35 | `Inspired Center Leadership.gif`, `Inspired Left Leadership.gif`, `Inspired Right Leadership.gif` |
| `rampart` | 3 | 0.07 | `Rampart Inner.png`, `rampart.png`, `rampart_corner.png` |
| `marker` | 3 | 0.02 | `marker-NoRanged-circle.png`, `marker-bow-circle.png`, `marker_special.png` |
| `river` | 2 | 0.05 | `river.png`, `river_end.png` |
| (single files) | 53 | 3.87 | `Card Back.gif`, `Clash of Shields.gif`, `Coordinated Attack.gif` |

**Sounds:** 28 files, 28.7 MB

| Family | Files | MB | Examples |
|---|---:|---:|---|
| `film` | 18 | 27.43 | `film_end.wav`, `film_intro_carthage_pipes.wav`, `film_intro_carthage_war.wav` |
| `snd` | 10 | 1.22 | `snd_banner_chime.wav`, `snd_collapse.wav`, `snd_elim_horn.wav` |

**Data resources:** `ccaue/i18n (.properties)` 32; `ccaue/lessons (.txt)` 276; `ccaue/scenarios (.tsv)` 3; `ccaue/scenarios (.txt)` 1312

**Translations (keys per language):** da 4249, de 4249, en 4249, es 4249, fr 4249, it 4249, ja 4249, ko 4249, nl 4249, pl 4249, scen_da 3949, scen_de 3949, scen_es 3949, scen_fr 3949, scen_it 3949, scen_ja 3949, scen_ko 3949, scen_nl 3949, scen_pl 3949, scen_zh 3949, zh 4249

**Scenario catalogue** (`scenarios/catalogue.tsv`): 659 scenarios; columns: `code`, `collection`, `name`, `date`, `top`, `bottom`, `banners`, `units_top`, `units_bottom`, `todo`, `skipped`, `warnings`

<details><summary>CREDITS.txt</summary>

```
Commands & Colors: Ancients - Ultimate Edition for Vassal (CCA UE) - credits (licence terms: LICENSE.txt)

Game
- Commands & Colors: Ancients is designed by Richard Borg and published by GMT Games (c) GMT Games.
- The board, terrain tiles, unit and leader stickers, Command cards, dice faces, reference sheets and Terrain Chart
  are GMT Games' art, used with GMT's permission for VASSAL modules. They are taken unchanged from the v4 VASSAL module.

VASSAL modules
- CCA UE: module by Mark Benson (rules engine and interface, after his Commands & Colors: Napoleonics Ultimate Edition).
- The v4 CCA VASSAL module, whose art, scenario set-ups and sounds this module uses: created by Bill Bennett;
  v4 by Alessandro Crespi; v4.2 onwards by Mark Benson.
- Community scenarios: by their designers, as published on commandsandcolors.net (each scenario names its collection).

Sounds
- Card flip, dice, shuffle and marching sounds from the v4 CCA VASSAL module.

Play testers
- The eight-player Epic Issus game on VASSAL (Saturday 21 November 2026): Darryl Sims, Leslie King, Richard Levell,
  Nicholas Markevich, Robin Reeve, Marc Gliddon and Ian Schofield.
```
</details>
