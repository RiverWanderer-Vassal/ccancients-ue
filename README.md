# Commands & Colors: Ancients - Ultimate Edition

A fully rules-enforced CCA module for VASSAL 3.8 ("CCA UE"), built on the CCN UE architecture. Current build: see `module/CHANGELOG.txt`. Design notes, rulings and status: `docs/handover.md`.

## Layout
- `engine/` — `ccaue.engine`: pure-Java 11 rules engine (no VASSAL dependency). A game = scenario + encoded actions carrying their own dice and draws, so saves, logs, online play and undo are all replay.
  - `Solo.java` — solo card systems: CDG Solo System, Power of Three, First Strike? fog of war.
- `engine/src/ccaue/scenarios/` — the 524 standard-board scenarios converted from the v4.3.34 module, with `catalogue.tsv`. A scenario is playable when no `# TODO` line is left (138 now).
- `engine/test/` — `ScriptedRules` (forced-dice rule checks) and `Soak` (random games on every ready scenario, invariants after every action, replay must match; `-Dopts=SOLO:CDG,FS_FOG` etc.).
- `vassal/` — `ccaue.ui` (Swing view, also runnable stand-alone) and `ccaue.vassal` (VASSAL GameComponent / CommandEncoder, auto-log, dice service client).
- `harness/` — `CCAHarness` (real VASSAL 3.8.1 under Xvfb (`tools/vassal-lib.sh`): browser, start, play, save, reload, screenshots); `ccaue/ui/ClickPlay` (a game played only through clicks and buttons), `UiSoak`, `Shot`, `CombatWindowCheck`, `FlipCheck`.
- `tools/`
  - `scen/cca_to_ue.py` — v-module saves to scenario text; `scen/encode_rules.py` — recurring expansion rules to scenario options.
  - `build_art.py` — `art/` from the v4 module (files copied unchanged).
  - `make_film_music.py` — the films' intro music and ending sound (`art/film_intro_*.wav`, `art/film_end.wav`), made from nothing: `python3 -I tools/make_film_music.py art` (copies in iCloud `CCUE/CCA/src/film-music`).
  - `make_martial_music.py` — the films' intro pieces for each culture (Rome, Sparta and Greece, Macedon, the Successors, Carthage, Persia, the steppe, India, Numidia, the Gauls and the Germans: `art/film_intro_<style>.wav`), made from nothing: `python3 -I tools/make_martial_music.py art`. `GameFilm.MUSIC_CULTURES` says which armies each suits.
  - Rule books: none in the module (GMT's Fan Creation Policy, 12 Dec 2026). Help › Rules opens GMT's published copies (`ccaue.ui.RuleBooks`).
  - `fig/` — figure cut-outs for the figures view (`cutout.py`; 4x Real-ESRGAN anime model via `esrgan.py`, weights loaded tensors-only).
  - `dev_build.sh`, `package.sh` (vmod + git bundle).
- `results/` — results recording hooks for the cc-ue-core summariser (`CCAResults`, `ResultsSoak`); run with `tools/results.sh summarise|soak` (core from `core/`).
- `core/` — cc-ue-core at the pinned release (`core/SYNCED_FROM.txt`), copied by `tools/sync-core.sh <tag>`; never edited here. Built into the module and the tests.
- `module/` — buildFile, moduledata, CHANGELOG, CREDITS, DESCRIPTION.md (what the module is; Part 1 of the release guide `build/CCAncientsUltimate-Guide.md`, written by `tools/package.sh` via `tools/release_guide.py`).

## Build
```
python3 -I tools/build_art.py <unpacked v4.3.34 module> art      # GMT art, not in git
python3 -I tools/fig/cutout.py art art $(ls art | ...)            # fig_*.png for the figures view (needs torch, scipy, scikit-image)
tools/package.sh 0.0.x                                            # build/CCAncientsUltimate.vmod + build/ccaue-src.bundle
```
Tests: `tools/dev_build.sh`, then compile `engine/test` against `build/mod` and run `ccaue.engine.ScriptedRules` / `ccaue.engine.Soak`.

## Rights
Rules source: CCA rule book 5th edition (2018), the commandsandcolors.net/ancients rules and FAQ pages, the GMT CDG Solo System rules and playsheet. Art and sounds are GMT Games' and are never stored in this repository; they are built into the module from local sources under GMT's VASSAL permission. Keep this repository private.

## Copyright and licence
Vassal module produced under GMT Games' Fan Creation Policy (gmtgames.com/t-licensing.aspx).  
All original game content for Commands & Colors: Ancients is copyright and TM GMT Games, LLC, and may be used only under that policy.  
An unofficial community project; not an official GMT Games release.

### Reusing this module
Anyone considering reusing material from this module, its source or its files must know that the GMT Games content in it (the art, card text, scenario set-ups, rules wording, names and anything else that comes from Commands & Colors: Ancients or its expansions) may be reused only under GMT Games' Fan Creation Policy (https://www.gmtgames.com/t-licensing.aspx), whatever licence covers the module's code. Neither code licence grants any right in GMT Games' content. Questions about it go to GMT Games (licensing@gmtgames.com).

The code is under two licences ([LICENSE](LICENSE) says which files each covers):
- **The game's own code and data** (rules engine, computer opponents, Vassal interface, tests, build and tools; package `ccaue`): the [Fan Module Source Licence 1.0](LICENSE-FAN-MODULE.md). Source-available, not open source: use, study and modify it only to play Commands & Colors: Ancients in Vassal or CyberBoard, within GMT Games' Fan Creation Policy, free of charge; no ports to other platforms (by AI or otherwise), no reuse for other games, no commercial use. These files carry `SPDX-License-Identifier: LicenseRef-Fan-Module-1.0`.
- **The shared UE core** (`core/`, packages `ccue.*`, and the other files in [core-files.txt](core-files.txt)): the GNU Lesser General Public License 2.1 ([LICENSE-LGPL-2.1.txt](LICENSE-LGPL-2.1.txt)), as Vassal itself.

Copies taken before 12 December 2026, when the whole repository was LGPL 2.1, keep that licence. Neither licence covers GMT Games' art, rules, scenarios or card text, or other people's material (see `module/LICENSE.txt`). That material is not in this repository: `tools/get-scenarios.sh` fetches it from the owner's private art repository (the build and the tests do it when it is missing), so only the owner's account can build the module. GMT's rule books are not in the module either: Help › Rules opens GMT's own published copies. The built module file is published only on its page in the Vassal Game Library at vassalengine.org. The licences are a plain-English draft, not legal advice.

<!-- >>> cc-ue-core workflow (synced by cc-ue-core tools/align-repo.sh) -->
## Workflow
This repo follows the UE git workflow in `RiverWanderer-Vassal/cc-ue-core` `docs/workflow.md` (a branch and pull request per build or fix, squash-merged; tag `vX.Y.Z` and a GitHub Release per build) and the repo standard in `docs/repo-standard.md` there. Shared services: Fair Play (`docs/fair-play.md`), issue reporting (`docs/reporting.md`).
<!-- <<< cc-ue-core workflow -->
