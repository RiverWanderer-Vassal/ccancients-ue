Commands & Colors: Ancients - Ultimate Edition for Vassal (CCA UE), the rules-enforced Vassal module. This file is a source for the "using the module" notebook: questions about the module itself (menus, buttons, options, online play, the computer player, films and reports). Questions about the game's rules belong to the rules notebook.

# Commands & Colors: Ancients Ultimate Edition 0.1.335: module description and reuse guide

Generated from the source at packaging (29 Dec 2026, cc-ue-core v0.150.0 (0bb5448)). It travels with the release: `CCAncientsUltimate.vmod`, its Guest/public builds, the version stub and the private source bundle. Part 1 says what the module is; Part 2 says how to reuse what it is made of.

## Part 1. The module

- **Name:** Commands & Colors: Ancients Ultimate Edition (in the Vassal library; outside Vassal, "Commands & Colors: Ancients Ultimate Edition for Vassal")
- **Version:** 0.1.335; **library description:** Ultimate Edition - taking Ancients fun to another level!
- **Vassal:** written for 3.8.0 and later; package `ccaue` (game) on `ccue` (shared core, cc-ue-core v0.150.0 (0bb5448))

A fully rules-enforced VASSAL module for Richard Borg's Commands & Colors: Ancients (GMT Games), "CCA UE". The module plays the rules for the players: it offers only legal orders, moves and battles, rolls and resolves combat, retreats, evasion, battle back, leader casualty checks and banners, and keeps the game record. It was built on the architecture of Commands & Colors: Napoleonics Ultimate Edition and shares its core (`ccue`) with the other UE modules.

**For players:** standard and Epic games, two to eight players on the VASSAL server, by email, hot seat or against the computer player (Varrobot); the solo systems (Power of Three, the GMT CDG Solo System, First Strike fog of war); the scenarios of the base game and the expansions with Community scenarios from commandsandcolors.net, in a scenario browser with the GMT set-up sheet view; a tutorial; rule books under Help; signed Fair Play dice; game reports, and videos of a finished game made inside the module. A Guest build joins and opens games for players without the full module.

**For developers:** the whole game is a scenario plus a log of actions that carry their own dice, so saves, logs, online play, undo, the computer player and video are all replay. The rules engine is plain Java with no VASSAL dependency and is tested by forced-dice rule checks and random-game soaks. Unofficial: not a GMT product and not endorsed by GMT Games or Richard Borg.

### Editions built from this source
- `tools/package.sh [version]`: (commit first: the bundle holds the committed history)
- `tools/package.sh [version] --guest`: the Guest Module (#20), build/CCAncientsUltimate-Guest.vmod: the same code, name and version WITHOUT the set-up code (ccaue/vassal/Setup, the stand-alone runner) and without the playable scenario library; it carries a browse catalogue instead (headers, notes, preview pictures; tools/java BrowseCatalogue) (Mark, 14 Nov 2026).

### What is new in 0.1.335

```
0.1.335 (29 Dec 2026) - Pieces your way, a tour in step (from Medieval)
- Units shown as: two new choices, one block for each unit with its strength as a number, or with a small block up its
  side for each block of strength (Settings, and More › Display options). Blocks, Figures and v4 counters as before.
- Leaders on full-size blocks (new option, on): a Leader block as large as a unit's block.
- The tour lights each terrain feature a special rule names as its words come up, one after another, instead of all at
  once; the word being shown is marked in the text. A river named on the battlefield lights that whole river.
- Hovers name the terrain only when it changes something: plain open ground is no longer listed.
- After a roll, the log says why a symbol did not count: a leader symbol with no leader with the unit or next to it, or a
  sword the unit disregards. In all 11 languages.
```

### Materials in the module

Counted from `art/` (no built module found). Families are the file-name prefix before the first `_`.

**Data resources:** `ccaue/i18n (.properties)` 11; `ccaue/lessons (.txt)` 18

**Translations (keys per language):** da 3818, de 3818, en 3521, es 3818, fr 3818, it 3818, ja 3818, ko 3818, nl 3818, pl 3818, zh 3818

<details><summary>CREDITS.txt</summary>

```
Commands & Colors: Ancients Ultimate Edition (CCA UE) - credits (licence terms: LICENSE.txt)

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
