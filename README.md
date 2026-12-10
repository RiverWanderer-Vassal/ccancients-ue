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
  - Rule books (Help › Rules): copy `CCA BaseGame Rules-2018 HiRes.pdf` to `art/rules_base.pdf` and `CCA Epic Ancients II Rules.pdf` to `art/rules_epic.pdf`, unchanged, from iCloud `CCUE/CCA/src/rules`.
  - Solo Rules (Help › Rules, full builds only): `python3 tools/make_cdg_rules.py <cdg-solo-pack1> <cdg-solo-pack2> art` (GMT's CDG Rules Summaries and playsheets, in iCloud `CCUE/videos/art/cdg-solo-pack1|2` and the project's `ccn-howto/cdg-solo-pack1|2`).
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

## Licence
The code is licensed under the GNU Lesser General Public License, version 2.1 ([LICENSE](LICENSE)), as Vassal itself. The licence does not cover GMT Games' art, rules, scenarios or text, or other people's material: they belong to their owners (see `module/LICENSE.txt`). The art is not in this repository, and the scenarios and the commandsandcolors.net logo are not either: `tools/get-scenarios.sh` fetches them from the owner's private art repository (into the git-ignored `engine/src/ccaue/scenarios/` and `vassal/src/ccaue/ui/`; the build and the tests do it when they are missing), so only the owner's account can build the module.

<!-- >>> cc-ue-core workflow (synced by cc-ue-core tools/align-repo.sh) -->
## Workflow
This repo follows the UE git workflow in `RiverWanderer-Vassal/cc-ue-core` `docs/workflow.md` (a branch and pull request per build or fix, squash-merged; tag `vX.Y.Z` and a GitHub Release per build) and the repo standard in `docs/repo-standard.md` there. Shared services: Fair Play (`docs/fair-play.md`), issue reporting (`docs/reporting.md`).
<!-- <<< cc-ue-core workflow -->
