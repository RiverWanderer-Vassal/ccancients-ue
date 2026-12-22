# Commands & Colors: Ancients - Ultimate Edition — handover (4 Nov 2026, build 0.1.5)

## What exists
- **Engine** (`engine/src/ccaue/engine`, pure Java 11): same architecture as CCN UE. A game is the scenario text plus a list of actions with their dice and draws recorded (or a per-action seed: secure dice and the dice service work as in CCN UE, module label "CCAue"). Saves, logs, network play and undo all replay that record. Messages are language-free `Msg(key, args)` rendered per client (`ccaue_en.properties`; translations to follow with the CCN UE i18n tools).
- **Rules** (CCA rule book, 5th edition 2018), all hard-enforced:
  - Units: all 19 types (light, light bow, light sling, auxilia, warrior, medium, heavy infantry; heavy and light war machines; light, light bow, medium, heavy and heavy cataphracted cavalry; camels, cataphracted camels; light barbarian and heavy chariots; elephants), with movement, battle dice, Battle Back dice, ranges, retreat hexes, Evade eligibility, sword hits and sword immunity, full-strength bonuses.
  - All 60 Command cards: section cards (dotted-line hexes count in either section), troop cards, Leadership / Inspired Leadership (linked chains), Clash of Shields, Double Time, First Strike, Counter Attack, Darken the Sky, I Am Spartacus (dice, +1 die, reshuffle), Line Command, Move-Fire-Move (move, fire, second move), Mounted Charge, Rally; "1 unit of your choice" when a side has none of the card's kind; leaders detaching on helmet cards.
  - Movement and terrain: hill, forest, broken ground, marsh (block-loss rolls), seacoast/water, river, fordable river, bridge, fortified camp, ramparts (forward sides), line of sight with plateaus.
  - Battle: Ranged and Close Combat, terrain maximum dice then card bonus dice, leader helmets (attached or adjacent; never for elephants), elephants (mirror dice, sword re-rolls, Rampage, blocked retreat), camels and elephants against horses, Evade (incl. war machine crews), First Strike, bolstered morale (cumulative), retreats with the no-loss path enforced, Momentum Advance, cavalry's extra hex, bonus Close Combat, Battle Back, leader casualty checks (once per combat), leader evade and escape.
  - Scenario rules: impassable hexes, hand growth, extra cards at a banner count, a leader whose loss loses the battle, exits for banners, captures for banners, reserves entering by a card (Mago's ambush), the Sacred Band.
- **Scenarios**: 524 standard-board scenarios converted from v4.3.34 (`tools/scen/cca_to_ue.py`; EPIC skipped). 107 are ready (no TODO left), including all 15 of the base game with their special rules encoded. 417 still carry TODO lines (special rules to encode: Marian/Julian/Imperial Legions, Hoplite rule, special units, ships, off-board reserves, conditional banners...). The browser shows them, marked as not yet rules-complete.
- **Tests**: `ScriptedRules` (forced dice, 50 checks), `Soak` (random games on every ready scenario, invariants after every action, replay must match). 900 base-game games and 300 on all 100 ready converted scenarios pass.

## Rulings taken where the rule book leaves room (please confirm or correct)
1. **Hill** (2018 text, confirmed by Mark 3 Nov): a unit battling uphill rolls at most 2 dice; from a hill, foot at most 3, mounted at most 2. Any Command card bonus dice (Clash of Shields, Mounted Charge, I Am Spartacus) add to the maximum.
2. **First Strike** cannot be played as the turn's card unless it is the only card in hand (then it orders nothing).
3. **Light barbarian chariots** ignore one sword hit like other chariots.
4. **Light war machine** (expansion unit): 2 blocks; range should be 5 (official Exp 1 reference sheet; 4 is only JB16's scenario rule) — to fix with the expansion rules.
5. **Counter Attack on Leadership Any Section**: the leader must be in a section (on the board) where the opponent's leader was.
6. **Move-Fire-Move**: each move is up to the unit's normal allowance; a unit that moved first fires 1 die.
7. **Leader evade**: the player picks the destination; the engine takes the path with the fewest (and weakest) escape rolls.
8. **Elephant blocked retreat**: every unit in the hexes behind the elephant loses the unfulfilled hexes; a lone enemy leader there is removed for a banner.
9. **Ramparts**: protection only across the forward sides (crenellated face) as the converter reads the tiles; foot units only.
10. **Trebbia**: Inspired Leadership brings Mago in on the section named on the card as seen by the Carthaginian player (the team's FAQ note); units not entered stay in reserve for a later Leadership card.

## Audit against commandsandcolors.net (3 Nov 2026)
Rules, FAQ and expansion pages checked against the code (`/home/claude/work/cca/audit/`: discrepancies.md, expansion-rules.md, images.md). Fixed in 0.0.3:
- Section lines through the long-row hexes 5 and 9 (as printed on the map; Mark's report).
- Leadership: a unit beside an eligible leader takes that leader's order (no accidental 1-unit alternative); Inspired Leadership linked units may be in other sections (only the leader is in the card's section).
- Fortified camp −1 die before the terrain maximum (Units FAQ, Warrior).
- Full-strength warriors/barbarian chariots keep their free flag against fire that costs them a block.
- One leader casualty check per combat sequence: a leader already checked just evades when his unit is eliminated (Leader FAQ 7).
- Cavalry's extra hex into a ford or marsh keeps the bonus Close Combat.
- Plain Light Chariots (Exp 1/2 sheets) are their own unit (LTC: fire 3 hexes, 2 dice after moving, ignore 1 sword); 12 community scenarios retyped.
- Leader escape dice: full-strength warriors 4, barbarian chariots 3 (Leader FAQ).
- A camel evading a cavalry/chariot attack ignores one blue hit.
- A warrior's 2-hex charge may end next to an enemy leader (site rules 8).
Rulings confirmed by the site: 1, 3, 5, 6, 8, 9, 10; 2 not covered (kept); 7 kept, escape dice now weighed. Settled by Mark 4 Nov: elephant sword hits re-roll on re-rolls (the FAQ's 'one time only' note is wrong); Momentum Advance out of a fordable river only for a unit that started the turn there (base game / 2018 rule book, not the Exp 4 page). Hoplites count for Order Mounted / Mounted Charge eligibility (confirmed).
Images: the site offers nothing sharper than the module's art (cards are the same 400 × 585 at 256 colours).

## Mark's requests, 3 Nov 2026 (late) — done in 0.0.5
- Automatic ordering as in CCN UE (Orders.autoOrder); Line Command / Double Time order the linked foot group on one click (Orders.orderGroup).
- Leader casualty checks pause (Decision LEADER_CHECK, action ROLL, rolled by the other side) as requested for CCN UE.
- Combat window movable and closeable (BoardCanvas cwPos/cwClosedAt).
- Phases no longer end by themselves after a move or a battle (0.0.4).

## 4 Nov 2026 — 0.0.6 to 0.0.8
### Portraits and figures (0.0.7)
- Status strip: Caesar or Alexander show their CCA label portrait when they command (`BoardCanvas.sideEmblem`); otherwise the army's banner. No Tactician deck in CCA (Mark).
- **Figures view** (ViewOptions FIGURES, More... > Display options): each block drawn as its figure group on an ellipse base in the army's block colour (read off the sticker frame), back row + front row inside the hex (`figLayout`, `figHeight`: foot 0.82 R, mounted 0.96 R, chariot 0.86 R, elephant 1.08 R); attached leader stands above-left of the unit; loss animation uses the figure.
- Figure art: `tools/fig/cutout.py` makes `art/fig_<art>.png` (109 files, 2.6 MB) from the stickers: 4x Real-ESRGAN (anime 6B model, run by `tools/fig/esrgan.py`, weights loaded tensors-only from `/home/claude/models/anime6B.pth` = github.com/xinntao/Real-ESRGAN release v0.2.2.4), picture rectangle from the frame width and 3D side depth (`rect.py`), background removed by a per-row sky/sand model plus local-colour pockets with dark outlines as barriers, the corner weight symbol and the picture border line removed, overspill (elephants, chariots) kept; stored at 2x the sticker. Needs `pip install torch scikit-image scipy`. The block art is never changed (Mark: AI enlargement for the figures only). Weak spots: the rom2 (later Roman) set's low-contrast art, esp. rom2_elephant; bar_char; a sky gap by bar_inf_lt's shield. `tools/fig/compare.py` / `sheet.py` make review sheets.
### Expansion rules (0.0.8): 138 scenarios ready (was 107)
Scenario `option:` keys, set by `tools/scen/encode_rules.py` (recognises the published sentences, removes their TODO lines; keeps the rule text):
- `MARIUS:<side>`, `IMPERIAL:<side>` — Roman HI and MI: pilum, range 2, 1 die holding or moving (`Piece.pilum`). Roman side = art `rom*` or name "Roman"; "both armies" = both.
- `JULIAN:<side>` — as Marius, plus move 2 without battle (Double Time: 2 and battle).
- `LEADER_DIE:<name>` — +1 Close Combat die after the terrain maximum when that leader is attached (Julius Caesar Rule, Alexander). `LEADER_MOVE2:<name>` — a foot unit (not war machine) he leads moves 2 and battles (Caesar).
- `HOPLITE` — MI with "hop" in its art may be ordered by Order Mounted / Mounted Charge (+1 die on Mounted Charge). Hoplites count as eligible units for those cards' "none of this kind -> 1 unit of your choice" test (Mark confirmed 4 Nov).
- `FORDABLE_RIVERS` (all river hexes fordable), `FORD_NO_CAP` ("no battle dice reductions").
- `impassable:` from map labels reading "Impassable".
Not encoded: Outflanking (only the JB series, which has many other custom rules), "fordable at the bends only"/mixed rivers, off-board reserves (per scenario), Battle of Champions, banner blocks, ships, cliffs.
### Solo card systems (0.0.8), start-up options
Scenario browser > Play as "Both sides" > **Solo cards**: Open hands / CDG Solo System / Power of Three, plus **First Strike? (fog of war)**. Game options `SOLO:CDG`, `SOLO:PO3`, `FS_FOG` travel in the START action (replay-safe). Engine: `Solo.java` (state copied by restore like every Game field); decisions SOLO_FLIP, SOLO_KEEP, SOLO_FIRST_STRIKE.
- **CDG** (GMT CDG Solo System rules + Chris Crane's CCA playsheet, Pack 1): five slots A-E per side dealt face down, A and B face up; Command difference adds second cards (1: A; 2: A, D; 3: A, B, D; 4+: A, B, D, E). Fate Die faces (as the v4 module): AB, ABC, C/lowest, CDE, DE, Tactic/lowest. Order count per the playsheet (section: units it can order now; troop: matching units up to Command; leadership: leader's hex + linked units). Unplayable -> reroll; five face-up unplayable -> discard A, draw until playable, play it. Refill face down. First Strike in defence only when face up; its slot refilled. I Am Spartacus: face-down cards on both displays shuffled back and replaced face down. "Equal to Command" = the side's Command, not the cards on display. Playsheet scenario notes: option `CDG_DISPLAY:<diff>:<slots>` (006 Trasimenus 4:DE, 313 Brindisi Raid 3:ABD, 615 Phyle 4:E) sets the display difference and the larger side's second cards not refilled; hand growth then changes only Command. Hellespont (112, leader loss lowers Max Hand Size and discards second cards) is not yet encoded (the scenario's leader-loss rule is still TODO). Other Command changes (banner cards) add the table's next second card. Reviewed by an independent pass on 4 Nov; fixes in 0.0.9.
- **Power of Three** (Richard Borg; the v4 module's Help link, a Google Doc): 3 cards a side, play one, keep one (known), discard the rest, draw back to 3 (unseen until that side's turn). First Strike in hand is played first: a free strike with the unit's Battle Back dice (games from 0.1.62, `PO3_FS_BB`; attack dice before) by a unit next to an enemy unit (no Evade, no Battle Back, no advance or bonus combat, no card dice), else no effect — Mark confirmed 4 Nov. "Equal to Command" = scenario Command.
- **First Strike? fog of war** (Mark's v4.3 feature, both solo modes): known First Strikes (face up on a CDG display; the kept card in Po3) return to the deck and are replaced; then First Strike is played if one is in the defender's cards. If none, the defender answers again (stand / evade).
- UI: the hand column shows the CDG display (slots A-E, allowed slots' letters gold, a second card offset); prompt buttons "Turn up slot X", "Keep <card>"; Po3 First Strike by clicking the unit then the target.
- Tests: ScriptedRules 133 checks (incl. solo); Soak 2 games x 138 scenarios in each of SOLO:CDG, SOLO:CDG+FS_FOG, SOLO:PO3, SOLO:PO3+FS_FOG; UiSoak and ClickPlay in both modes; VASSAL harness.
- Mark will supply the rules sheets to validate against.

## EPIC (0.1.0, 4 Nov 2026)
Commands & Colors: Epic Ancients II (Expansion 5 rules, commandsandcolors.net "Epic Ancients 2" and "Epic Ancients II: Command Cards" pages), one Overall Commander a side.
- Battlefield: the v4 module's `cca_epicmap_hq.jpg` cropped to y 150..1372; 26 x 9; hex centres x = 111 + 132.5 (c-1) odd rows, 177 + 132.5 (c-1) even rows, y = 299 + 116.5 (r-1); section lines through long-row hexes 9 and 18 (`Board(26, 9)`). Converter: `cca_to_ue.py` switches to `EPIC_GRID` for Epic saves.
- Deck: `Card.epicCount` (100 cards; ORDER_1_*, COORDINATED_ADVANCE, PART_RANKS, RETIRE_REFORM are Epic-only); faces `epic_card_*.gif` (`CardFaces.epic`).
- Engine: `Epic.java`. Each card played is an Issue (card, effective card, sections, Army/Field, Inspired, cost). Sections may not overlap between issues; cost = sections covered (Inspired = 2); total <= 3. Ways to play: `Epic.plays(card)` -> "F:<secs>", "F:<secs>:I", "F:<secs>:C<n>" (Counter Attack of the opponent's n-th card last turn, mirrored), "A", "A:C<n>". Each ordered piece carries `orderCard`/`issue`/`oneUnit`; Moves and Combat read `g.cardOf(p)` / `g.oneUnit(p)` (standard game unchanged: orderCard null -> the turn's card). Field limits: troop cards 3, Mounted Charge / Move-Fire-Move / Double Time 4, Part Ranks / Retire and Reform 3; Army Command = hand size including the card. Field General's Initiative (sections whose Field issue ordered nothing; none after Coordinated Attack/Advance or a 3-section Line Command): weight symbol (camels count as light) orders a unit of that weight, helmet any unit or leader, flag a forced retreat, sword a block loss. Draws: min(2, Command - hand); Order One Unit: draw 3, keep min(2, Command - hand). First Strike +1 die. Epic Rally: anywhere, no leader. Retire and Reform: exactly 2 hexes toward the baseline, must move, +1 block, no battle; not elephants/chariots. Part Ranks: move 2 and battle, through friendly (unordered) units.
- Scenarios: 28 converted (EPIC01-16 GMT, MF11-22 Matteo Finotto); 23 ready. New keys/options: `campraid: <side> [per=N]`, `IMPASSABLE_HILLS`, `SPECIAL_SWORD:<name>`, `VICTORY_MARGIN:<n>`; special units generalised (`Piece.leaderHitsAlways/specialFlag/specialSword`, Skiritae move 2 and battle, Immortals bows range 3). Still TODO: EPIC14 Crimissos fordable at bends only; MF14 Xenophon's veterans; MF16 Chaeronea walled city; MF17 Poor Persian Leadership; MF20 named leaders.
- Not done: Epic-specific board zoom (the view fits the width; use + / wheel zoom). (The CDG Solo playsheet for Epic came in 0.1.215: see below.)
- Tests: ScriptedRules 167 (Epic: plays/costs, Inspired, field/army limits, initiative, draws, Counter Attack, First Strike, Retire and Reform, Part Ranks, camp raid); Soak and UiSoak all ready scenarios incl. Epic; ClickPlay EPIC01 and Issus; VASSAL harness on Cannae.

## EPIC TEAM PLAY (0.1.1, 4 Nov 2026)
Mark (4 Nov, 09:46): multiplayer essential; apply the CCN UE multiplayer decisions where they fit (hot seats). Rules: Epic Ancients II section 1 (players), 2-6 (commandsandcolors.net "Epic Ancients 2").
- Positions (`Seats`): 8 players O (Overall Commander), L, C, R; 6: O holds C too; 4: O holds C, F holds L and R; 2 and standard battles: one player holds every seat. Option `PLAYERS:n` (chooser: Players, Seat).
- Who acts (`Seats.forDecision/toFinish/pieceOk/ofPiece`): O plays cards, keeps (Order One Unit), shares out Army Command orders (`EPIC_ALLOT`, action `ALLOT|l|c|r`; troop cards only; each Field General orders within his share, checked like section cards), places Rally blocks, ends the order step for Army cards and every movement/combat phase. A Field General orders with the card issued to him (his section; a line hex belongs to either), rolls his initiative, moves/battles the pieces he ordered (`Piece.seat`, stamped when the card's orders close), answers for his section's units when attacked (retreat, flags, evade, advance, bonus combat); RESPOND also allows O (First Strike from his hand).
- As CCN UE (Mark's decisions 3 Nov): seats act at the same time within a phase; a Field General presses Finished (`NOTE|READY|side|pos`, logged, no state change); the Overall Commander ends the phase. Hot seat (`NOTE|SEAT|side|player|own|to`, `Game.hotSeats()`), toolbar "Seats". Seats with nobody in them are covered by the Overall Commander (`Seats.effective`).
- Hidden: the Overall Commander's hand (Field Generals see card backs). Played cards are public.
- Module: roster sides "Top", "Top Left", "Top Center", "Top Right", "Top Left+Right" (and Bottom); side button offers each army's seats; concede by the Overall Commander only; secure online dice and override answers by one client a side (`amResponder`: O, else C, L, R, F; COMMITQ asks the other side's responder for its commitment).
- Couriers: no rack in CCA; the rules' "by courier" is the communication limit (the Overall Commander may talk privately with one Field General). Left to the players in chat.
- 0.1.2 Commander's Guide (Mark, 4 Nov 11:10: "some CiCs are irrepressible alpha gamers"; a guide in all UE multiplayer variants, an in-game feature like Battle Notes): `ui/CommandersGuide` (More..., a Team play paragraph in the Battle Notes, a start-of-game log line, opens once by itself in a team game); keys `guide.*`. `NOTE|VISIT|side|pos` (Overall Commander, once a turn, side on turn; `Game.visits`, `visitedThisTurn`), button Visit... on his card/order/initiative prompts. Option `HISTORICAL_COMMAND` (browser checkbox, team games): guide text switches, no Visit. Shared spec for the other UE modules: project doc `claude/ue-commanders-guide.md`.
- Tests: ScriptedRules 206 (teamRules: positions, who acts at each step, allotment, Finished, hot seat, replay); MultiplayerTest (random team games, every step from a permitted seat, some seats empty: 138 games at 4/6/8 on the 23 ready Epic battles, replays identical); ClickPlay -Dteam=4/6/8 on Cannae (whole games through clicks from the right seat; wrong-seat clicks refused); VASSAL harness EPIC01 PLAYERS:8 solo (save/reload equal) and as "Top Left" (other seats' steps refused, hand hidden).

## 0.1.3 (4 Nov 2026): lessons from CCSB UE 0.0.5 and CCN UE 0.1.63 (Mark, 14:32)
- Licence/bug-report patch applied (LICENSE.txt, `vassal/BugReports.java`, `BugReports.install()`); reports open the shared tracker's form: `REPO = .../cc-ue-issues`, `FORM = cca-ue.yml`, fields environment/scenario/game-state/files/error. Help > Licence.
- Hidden-hand First Strike pause (CCSB `respondPossible`): `Combat.respondPossible` asks the defender whenever a First Strike copy is unaccounted for from the attacker's view; option `FS_PAUSE`, added by `Game.startAction` (new games only; old saves replay unchanged); off under solo card systems. UI: solo answers Stand by itself; "Stand; skip reactions this turn / until further notice" (only when nothing but Stand/First Strike is offered; More... "Ask me about reactions again").
- From CCSB: `LogIcons` (action icons, unit block, die faces, `TurnBar`), `GamePanel.appendLog` with the last action highlighted; `HandBar.size` (cards grow with the column to ZOOM_W 280, gap 4); `BoardCanvas.clearSpot` (combat window clear of the battle). Fix made here: the log pane tracks the viewport width and has no horizontal scroll bar (a turn bar wider than a narrowed column pushed one out) - worth porting back to CCSB.
- From CCN: Help menu (commandsandcolors.net / - Scenario / - Rules FAQ / BGG Game Page / Player Aids / Battle Notes / Licence), Seats under More... (`Controller.seats()`), chooser Format (Standard, Epic) and Length (by banners: <6, 6-8, 9-12, 13+) filters, preview turned to the army chosen and the seat's sections lit (`BoardCanvas.preview(g, w, flip, side, secs)`).
- Packaged from a clean clone (`git clone . tmp; ln -s art`), as the CCSB lessons advise.
- Tests: ScriptedRules 217; Soak 161 standard and 161 CDG+fog; MultiplayerTest 69; ClickPlay 001, EPIC01, EPIC01 team 8; UiSoak 161/161; VASSAL harness 001 (packaged 0.1.3).
- Mark (4 Nov, 15:04): Epic and other multiplayer formats are game-side, not core (an Epic CCM may share with Epic CCA); see project doc `claude/ue-repo-layout.md`. So the differences with CCN UE need no settling: CCA `Seats` (positions O/L/C/R/F, `NOTE|READY|side|pos`, `NOTE|SEAT|...`, `NOTE|VISIT|...`) vs CCN (`seatNow`/`epicSeat`, `SETTING|side|READY|seat`, SETTING HOTSEAT). Player structures differ by each game's rules (CCA 4 players: Overall Commander + Center / Left and Right; CCN 4: CIC + one sub-commander sharing; CCA 6: Center fixed to the Overall Commander, CCN 6: chosen).

## 0.1.4 (4 Nov 2026, PR #2: first build through the cc-ue-core workflow; branch claude/notes-history-0.1.4)
- Workflow from now on (cc-ue-core `docs/workflow.md`): branch `claude/<topic>`, one PR per build, Mark merges (Claude's merge is refused), tag after merge. Read cc-ue-core `CLAUDE.md`, `docs/CHANGES.md`, `docs/standards.md` at the start of each session. Core supplies `SeatControl`, `TableNotes`, `GuideWindow`, and `Fair`/`DiceService` (CCA's own service client never matched the service: secure service dice hidden, `ScenarioBrowser.SERVICE_DICE_OFFERED`, until the core release; Mark 18:35).
- Battle Notes as CCN UE with the Historical Background: `<code>.notes.txt` from `tools/scen/ccanet_history.py <pages> engine/src/ccaue/scenarios` (pages fetched from commandsandcolors.net/ancients/maps/<code>.html, not kept in git; MF Epic files use the MF code). 19 without: 207-214 (no own page), KB/KP/KR (404).
- Tour lights the terrain a special rule names (`GamePanel.ruleTerrain`, `terrainToken`, RAMPART).
- Mark's report (Epic Cannae, Army Order Light Troops, no units could be ordered): not reproduced in the engine, standalone clicks or real VASSAL (with his side change); `CCAHarness -DarmyTest`. Awaiting his details.

## 0.1.5 (4 Nov 2026): core thread's handover (project doc `claude/ue-results-game-handover.md`)
- PR #3 `claude/core-followups` (base: PR #2's branch): vassalengine.org-only licence wording; Soak/MultiplayerTest stop after 200 rejects in a row; `IssueReporter` + `BugReports` copied from CCM (shared files; `Host` holds CCA's specifics), Help > Report an issue (GitHub)...; module name "Commands & Colors: Ancients UE"; harness `-Dreport=true`.
- PR #4 `claude/results-recording` (base: PR #3's branch): results recording.
  - VASSAL layer: `ccaue.results.TimelineRecorder` (copied from core, shared file); `AutoLog.recorder`, `AutoLog.onBegin` -> `CCAUEModule.timelineBegan` (START made here: action 0 local; otherwise RESUME), `timelineAction(local)` after `actLocal` (L) and `receive`/`answerRoll` (R), `recordSeats()` at log start, after `claimSide` and after a hot-seat note ("*" = whole side).
  - Engine (recordings only): `Game.Roll.hitFaces/hits/flags` (Combat's battle roll: target weight face, SWORD when close and the attacker's swords hit, LEADER when helmets hit; vs a lone leader LEADER; leader checks LEADER), every other roll empty hit faces and hits -1; `Game.endReason` (banners, sudden-death, draw, concession).
  - Hooks: `results/src/ccaue/results/CCAResults.java` (not in `vassal/src` so the module still builds without core); `tools/results.sh summarise|soak` with `CORE=<cc-ue-core>` (VASSAL's xz jar on the class path for 3.8 logs: core PR #9).
  - Proof: `ResultsSoak` 322 random games: replayed winner = live winner every time; battle dice 61,248, luck -0.47 per 100 dice; faces that could hit as thrown -0.02 per 100 dice (the difference is hits the rules cancel: sword ignores, camel/elephant ignores, 277 here). Real logs: 3 VASSAL 3.8 vlogs summarised (with core PR #9).
  - For core: the summariser lists every "special" purpose title as unmapped (CCA: roll.marsh, roll.escape, roll.rampage are mapped to special deliberately); and luck counts rule cancellations as bad luck (-0.45 per 100 dice here) - perhaps report cancelled hits separately.
- Not done from the handover: core's `Fair`/`DiceService` (service dice stay hidden until the core release; Mark 18:35).

## 0.1.6 (6 Nov 2026): core v0.2.0, service dice, debug details (branch `claude/core-v0.2.0`)
- Core bumped to v0.2.0 (`tools/sync-core.sh v0.2.0`), as CCN's pilot (ccnapoleonics-ue #33): `Msg`, `GameError`, `Fair` and `Types.Side` deleted for `ccue.engine.*`; `Piece implements Msg.Ref`; `Action` delegates to `Wire`/`Draws`; `Game`'s static block sets `Fair.SERVICE_MODULE = "CCAue"`, `Fair.addKey(-Dccaue.diceKey)`, `Msg.english`. `package.sh` now puts `ccue/` classes in the .vmod and core/ in the source copy.
- Proof: 322 seeded games dumped with 0.1.5 replay identically on 0.1.6 (history and log), and new games are bit-identical; ScriptedRules, Soak (322 + 161 CDG), MultiplayerTest 69, ResultsSoak unchanged (-0.02 per 100 dice as thrown).
- Service dice: CCA's own client removed; core's `ccue.vassal.DiceService` with CCN's proof `n:signature` (numbers only rise, a gap = re-roll 'R'), `serviceHigh`, a refusal worded as CCN. `SERVICE_DICE_OFFERED = true`. `engine/test/.../ServiceRollTest` (from CCN): 166 and 141 checks pass on 001 and EPIC01 against the real worker (fairplay-service `src/index.js`) run locally with CCN's `dev-server.mjs` (MODULES CCNue,CCAue). The live service lists CCAue (0.1.2; key matches `Fair.LIVE_KEY`), but neither this container nor Mark's linked computer can reach it (proxy 403), so the first live game is Mark's.
- Debug details: `GamePanel.debugText` (as CCN 0.1.69), More... and Help > Copy debug details; `IssueReporter.Host.debug()` (default null) fills the form's `debug` box when the address stays within 5,000 characters (else a paste note) and puts them on the clipboard. Shared file touched: `IssueReporter.java` (candidate for core's IssueReporter).

## 0.1.7 (6 Nov 2026): MF Epic battles complete (branch `claude/mf-epic-rules`, on 0.1.6)
Mark (6 Nov, 02:36): work through the MF Epic scenarios and implement them in full, special rules included; then all official scenarios.
- Checked MF11-MF22 against their commandsandcolors.net pages (`/ancients/maps/MFnn.html`, text and set-up map `CCA_maps/MFnn.jpg`). The set-ups (from the v4 module) match the maps; the pages' unit tables do not count Epic set-ups (about half) and are not used.
- New rule keys (scenario `option:` lines; all in `Game`): `VETERANS:leader` with `special=Veterans` units (+1 Close Combat die in or beside the leader's hex, after the terrain maximum, as LEADER_DIE); `POOR_LEADERS:a,b,c` (helmets only for the attached unit: `Combat.leaderHelmets`; Leadership orders only the leader's hex: `Orders.leadershipValid`); `NAMED_LEADERS:a,b,...` (`Game.namedLeaderLost`: `commandCards(s)` = cards - lost, own turn `drawsLost` (Epic and standard draws), opponent's turn a random card discarded, both lost = sudden death).
- Optional rules: scenario key `optional:` (`Scenario.optionals`), start option `OPTIONAL_RULES` (browser "Optional rules" box), `Game.rules()` = options + optionals when chosen; `Game.option()` sees them too. Keys `LEADER_BANNERS:name=n`, `PHALANX_INFLEXIBLE:side` (HI with fewer than two adjacent friendly pieces: Close Combat capped at 3). 23 scenarios carry "Optional..." rule text; only MF17-19's are encoded so far.
- MF16: `CITY_WALL` was already impassable, no battle, blocking line of sight (the Fortified City Walls terrain page): TODO cleared.
- Tests: ScriptedRules 243 (mfEpicRules: veterans 3, satraps 4, named leaders 8, optional 6); Soak all 165 ready (330 games), MF Epics with OPTIONAL_RULES (36); MultiplayerTest on the 12 MF Epics; the 322 games of 0.1.5 still replay identically.
- Differences between the site and the v4 set-up, left as the v4 module and the map have them (for Mark): MF12 text says one Elite Argive, one Skiritae and three bronze units, the map shows two, two and six; MF14 text says two veterans and three bronze units, the map three and six; MF19 v4 "fordable with no battle dice reduction", site "fordable"; MF21 v4 "each camp hex may only be captured once", site "the camp may only be captured once" (two camp hexes on the map); MF22 v4 12 banners, site 14.

## 0.1.8 (6 Nov 2026): the official scenarios (branch `claude/official-scenarios`, on 0.1.7)
Mark (6 Nov, 02:36): "then go through all official scenarios". 158 of 171 official scenarios ready (all 262 of 552).
- Method: each scenario's TODOs read against its page (numbered scenarios from their real addresses, `pages.tsv`; the `/maps/<n>.html` short form can reach another page), encoded by hand with `tools/scen/encode.py` (opt=, optional=, line=, done=, drop=), new engine rules where needed, each with ScriptedRules checks, then Soak (standard, CDG, PO3, optional rules). Old games keep replaying identically (322-game dump).
- Scenario keys added (Scenario.java documents each): `placeleaders:`, `champions:`, `hold:` (terrain|hexes=, max=, more), `campraid:` (per=, banners=, min=, from=, hexes=), `exit:` (hexes=, foot, mounted, leaders, own, full), `reserve:` (own, stay, forest, section=, hexes=, follows=, banners=+n), `scalable:`, `hillalso:`, `nomounted:`, unit `army=`, `fixed`, `confine=`, leader `off ... place`. Options: IMPASSABLE_HILLS, ELEPHANT_FRIGHT[_ALL]:side, TACTICAL_FLEX:side[:open] (optional), HILL_CONTROL, SECTION_HOLD:side, SPARTACUS_SLAVE:side, DITCH, REAR_CUT:side, RIVER_CUT:side, STEEP_HILLS, RAMPART_BREAK:side, ARMIES:side, CALTROPS:side, LAAGER:side, MUST_EXIT:side, SUNSET (optional), GROVE:side, HILL_FOREST_STEEP, NAMED_LEADERS, POOR_LEADERS, VETERANS, LEADER_BANNERS, PHALANX_INFLEXIBLE.
- Decisions added: PLACE_LEADER (leaders placed before the first turn; also reinforcements that follow another group), CHAMPION_BLOCK (Battle of Champions survivors). UI: board clicks; ClickPlay covers both.
- Still open (13): 210 Rolling Fire; 310 Utica P1 (Numidians ordered by two dice, no cards); 401/406 Baggage Wagons (a movable non-unit piece); 407 Medway (first player by leader symbols, river fordable by light foot only, pontoon bridge); 604 passage through the hills; 608 the Thessalian cavalry changing sides; 610 Sphacteria (held ground below the ramparts: which sections?); 618 River Centrites (two-way retreats, sudden death across the river); C3i14 inactive Numidians; C3i17 Druids and river crossing; TW1 camp possession banners, the Carthaginian war machine; VV03 Roman first orders, Goth cavalry groups.
- Rulings taken (please confirm): 117 leaders are placed with a unit or on an empty hex next to one; 306 the recruits may still retreat; 603 "both sides gain one banner for every two Argive units in the forest" enforced as printed; 410/609/308 reserves follow their rule text (stay where set); 214/204 hold one banner however many camp hexes; 223 a rampart is torn down when a Roman unit ends a move or advance on it (passing through is not tracked); 116 Fright counts in Close Combat (both directions, battle back included); Roman Tactical Flexibility applies to battle back and to a First Strike made as one; Para Bellum series (413, C3i17, C3i18) are left to the players; 102 Himera's page on the site is a 404.

## Starting up and buttons by role (0.1.26–0.1.27; ccnapoleonics-ue #352, ccancients-ue #30)
- **Start-up (0.1.26):** front page (`StartPage`: Learn, New game, Join, Open); the chooser's Where (Here, Online, By email); `Lobby` hosts in one step (room `CCAUE <battle> - <host> - <yyMMdd>`, or the Direct Connection address), lists rooms for Join/Watch, opens recent games. VASSAL's own side prompt is taken out of the set-up steps on joining (`removeGameSetupStep(roster)`) and put back after the module's seat choice. Test: `harness/LobbyHarness.java` (roles host, join, watch, email; `-Dp2p=true`; `-DhostSide=Top` makes the joiner's side the first to move in Akragas).
- **Start (0.1.27, #30):** `engine/Starter.java` (game-neutral; a seeding candidate) picks the one seat that presses Start: the first-moving side's player, or its Overall Commander in team play (seats ranked O, C, L, R, F). A Guest Module there passes it to the other side's first full module; no full module anywhere: nobody may start. If nobody sits on the first-moving side yet (the computer, or the opponent not here), the other side's first seat starts. Solo and hot-seat: this module, as before. The set-out battle and its options travel to every client (`SetupCmd`, prefix `CCAUEU`, with the restore command, on set-out and on Resync; older modules ignore it), so the starting seat may be any client. START carries `BY:<side>:<pos>:<name>` and the log says "Start pressed by …" (games from 0.1.27). Guest detection is a seam (`isGuest`, always false) until #20.
- **Buttons by role** (2P: a two-player game; OC / FG: Epic team play's Overall Commander / a Field General; Obs: observer; Guest: the Guest Module, #20, not built yet):

| Control | 2P | OC | FG | Obs | Guest (#20) |
|---|---|---|---|---|---|
| Front page: Learn, New game, Join, Open | shown | shown | shown | shown | Learn, Join, Open (no New game) |
| Chooser: battle, side/seat, options, Where | shown (before the start, open to every seated player) | shown | shown | shown | hidden |
| Start game (prompt bar, tour's last page) | shown at the first-moving side; elsewhere greyed, hover "X (army) starts the game…" | shown at the first-moving side's OC; greyed elsewhere | greyed, hover names the OC | hidden | hidden |
| Show tour, Battle notes (before the start) | shown | shown | shown | shown | shown |
| Decision buttons (play, order, Done, Finish movement/combat, dice, allot, reactions) | shown when the decision is this seat's; otherwise none, and the prompt says whom we wait for | as 2P, by `Seats` | as 2P, by `Seats` (allotment and card play are the OC's: not shown) | none | as the seat |
| Card play buttons below the card | this side's hand only | OC only | not shown (hand hidden) | none | as the seat |
| Undo (button, Ctrl/Cmd+Z, PgUp) | shown; greyed after a reveal ("No undo…") or when the last step was the other seat's (hover names the army) | as 2P | as 2P | hidden | as 2P |
| Player Aids, Battle log | shown | shown | shown | shown | shown |
| More… › Override banners | shown (greyed before the start) | shown | shown | hidden | hidden |
| More… › Concede | shown | shown | greyed, hover "the Overall Commander concedes" | hidden | shown at the seat |
| More… › Seats (take an empty seat) | not listed (team play only) | shown | shown | hidden | shown |
| More… › Commander's Guide | team play only | shown | shown | shown | shown |
| More… › Flip the battlefield | hidden | hidden | hidden | shown | hidden |
| More… › Change side, display options, hand layout, record video, dice record, copy debug details | shown | shown | shown | shown | shown |
| VASSAL toolbar: Play online…, Player Aids, Resync | shown | shown | shown | shown | shown |

- **Tests (0.1.27):** MultiplayerTest's start rule (2, 4, 6, 8 players, each side first; all full, a Guest at the first-moving seat, every seat a Guest; nobody seated on the first-moving side: 25 checks, exactly one seat each time) plus 96 team games; LobbyHarness with three clients (host on the side that moves second, joiner first, a watcher): host's Start greyed and refused, joiner starts, the log line names him, the watcher has no Start, Undo, Override or Concede but has Flip; histories equal.

## The Guest Module (0.1.28, #20)
- **Build:** `tools/package.sh <ver> --guest` → `build/CCAncientsUltimate-Guest.vmod`: the same classes, name, version and scenario library, with the marker `ccaue/guest.txt` (`ccaue.ui.Edition.GUEST`); the check after packaging refuses the build without the marker. **0.1.29 (Mark, 14 Nov 2026): the Guest browses scenarios** (the library goes in, for browsing; #20's "no scenario data" is withdrawn): Browse scenarios on its front page and start screen opens the chooser with `browseOnly` (no Start at all from 0.1.30, per core's "The Guest Module" standard; Where disabled; a Back button). 0.1.28 Guests had no library. Release both builds together; no source bundle for the Guest.
- **In the Guest:** no New game, tours or computer player; no Start (hidden, and `startGame` refuses); front page Learn · Browse scenarios · Join · Open with the Guest line; the start screen (box picture, How to play, Tutorial, Start game ◉ Join on the server ○ Open a game file, Credits, Buy the game, Licence, Close), shown at start-up and from Help › About the CCAue Guest Module. `GMT_URL` is GMT's CCA 8th printing page (Mark, 15 Nov 2026); `HOW_TO_PLAY_URL` is the commandsandcolors.net page until the video is out. Tutorial opens the Learn dialog (FAQ, player aids, video): CCA has no scripted lessons yet.
- **Games carry their scenario:** `TextCmd` (`CCAUET\t<code>\t<Base64 UTF-8 text>[\t<Base64 battle notes>]`, notes from 0.1.30; `Scenarios.carryNotes`) goes just before the unchanged state line (`CCAUES`) in saves, logs, the joiner's state, Resync and undo. The issue proposed folding the text into a new state line; kept separate because core's log readers (results, film, ReplayAll) read `CCAUES`. A carried text wins over the library. A Guest opening a save from before 0.1.28 says so and asks for a Resync.
- **No computer player** (core standard (5)): a Guest opening a game with a computer seat declines it with a message.
- **Guests at the table:** each Guest Module sends `GuestCmd` (`CCAUEG`, not logged) every 4 s while a battle waits to start; full modules keep the set, so `Starter` passes Start over a Guest.
- **Left in the Guest (not split out):** the set-up classes (`ScenarioBrowser` also carries the seat names and labels used in play). Without the library and with the code paths shut they cannot set out a battle.
- **Tests:** two clients (full host, Guest joining on the first-moving side): Start passed to the host; 80 steps, histories equal. Email hand-off: the full module's turn opened, played and saved in the Guest, then reopened in the full module. A 0.1.26 save: loads in the full module; the Guest declines it with the message. Epic 4 seats (Cannae; full host, Guests at Roman O and Roman F): seats taken correctly, the host starts. **Team play online splits when two seats of one side act at the same moment** (also with three full modules, and in CCN): see "Next".

## Game fingerprints and recovery (0.1.31, #51)
- `vassal/TableCheck.java` (game-neutral; seeding candidate): short SHA-256 prints of the action list and of the game's state digest, the prints this client made by action count, and `compare` → SAME, BEHIND, LISTS_DIFFER, STATES_DIFFER. The game supplies `stateDigest()` (turn, active side, phase, deck, banners, hands, decision, every piece's hex, blocks, gone).
- After each action it sends online (`actLocal`, and the secure-roll answer) a client sends `CheckCmd` (`CCAUEK`: count, list print, state print, sender, name, version), to the others only, never logged; nothing goes into saves and no wire tag changed. An older client sends none and is not checked.
- **The table's order is the host's:** `hostId` is set by hosting (Lobby) and travels as `TableCmd HOST` (`CCAUEW`) with the joiner's state; without it, the seated player with the lowest id. BEHIND for 2.5 s → "lost"; LISTS_DIFFER → "crossed" (or, if this client failed to apply the action and the sender's version is newer, "update your module"); STATES_DIFFER → "bug" (a report file in CCAUE Logs/Reports). The host answers by sending his state to everyone (`sendAndLog`, once for a burst of asks about the same copy); others ask with `TableCmd SYNC`. After the host's copy arrives, the client names its own steps (`madeHere`) the host does not have.
- **Heartbeat:** every 5 s a client whose game has not moved for 8 s sends its fingerprints again, so a parting after the last move is found. A state difference (a bug) is reported and repaired once a session.
- Test hooks: `-Dccaue.test.dropAction=N` (the incoming action that would make the history N is dropped once), `-Dccaue.test.stateSalt=X` (this client's state print differs). LobbyHarness reports `RECOVERIES` and settles (8 s quiet) before writing its history.
- Results: Cannae at 4 seats, three clients (full, or two Guests, or with a dropped action, or a forced state difference): 5–14 crossings a game, all repaired; the three histories identical to the end (120, 120, 107, 120 steps). Two-player Akragas: no recoveries needed, histories equal.

## Main Room and Get the game (0.1.32, #43, #50)
- **#43:** `Lobby.inMainRoom()` (NodeClient's default room, else the name "Main Room"; never on Direct Connection) feeds `ScenarioBrowser.inMainRoom`; `updateStart()` greys Start with `ui.browser.mainRoom` except for Where: Online, and a 700 ms timer follows room changes. LobbyHarness role `mainroom`: Main Room/Here greyed, Online enabled, own room enabled, offline enabled.
- **#50:** no Play online or Resync on the toolbar (`playOnline()`, `resync()` and their strings gone). More… › Get the game from… (`Lobby.pullFrom`, VASSAL's `SynchAction`, as CCN's `OnlineTable.pullFrom`; host = the room's owner) and Join a game…. An action that fails with no fingerprints following in 4 s (an older sender) shows the out-of-step dialog with Get the game from the host. Test hook `-Dccaue.test.noCheck`; LobbyHarness `-DpullAtEnd`: a drifting joiner, and a drifting host, each recover by pulling; histories equal.

## Module versions (0.1.33, #47)
- `VersionCmd` (`CCAUEV\t<made>\t<min>`) goes first in every state sent or saved (`state()`); older modules ignore it. `minVersion(history)` reads the START options and steps: PLAYERS:n>2, ALLOT, NOTE 0.1.1; HISTORICAL_COMMAND 0.1.2; FS_PAUSE 0.1.3; DICE: 0.1.6; OPTIONAL_RULES 0.1.7; EPIC_R2 0.1.22; AI: 0.1.23; BY: 0.1.27. **Add a line here whenever a new start option or step type comes in.** A set-out battle is judged by the start it will have.
- `loadState` → `versionOk()`: too old → one message and dialog (Get the new module: `DOWNLOAD_URL`, the commandsandcolors.net page until there is a download page), then `refusedGame` ignores that table's state, steps and fingerprints until another game is opened.
- At the table: `CheckCmd` carries the version; a different one gives a one-line note per player. Join list: the host's version from VASSAL's player status (`SimpleStatus.getModuleVersion`).
- Test hook `-Dccaue.test.version`. Tests: a save needing 0.1.27 refused at 0.1.20 and 0.1.25, opened at 0.1.27; an older joiner refused once at join; a newer joiner (0.1.40) plays an older host's game, histories equal, one note each side; a 0.1.26 save opens.

## Side bars (0.1.34, #42)
- `GamePanel.StatusBar`: the hand as a card-back icon (`CardFaces.back()`, the Epic back in Epic) with the count, at the bar's outer end; no `clip` (ellipsis) for the name, the status line or the banner label: the commander, then the player's name, give way, fonts shrink to a floor; everything in the hover. Checked at 1440×875 with Shot: 001, 001 solo (CDG), EPIC03 (the longest side names), EPIC01 at 8 players, ML02 (the longest commander texts). In Epic the icon counts the side's hand; the Courier Rack's per-seat counts are not shown on the bar.

## Manual (#32, from CCN UE #282; stage 1 in 0.1.35)
- Mark, 14 Nov 2026: port CCN's Manual now. Online Start (#30): "guest waits, game opener does not" — already so (an empty first-moving side passes Start to the other side's first full module, the opener).
- Engine: `OVERRIDE|MANUAL|SIDE|1|2|0|reason` (on, on Supervised, back) → `Game.manual`, `supervised`, `anyManual()`; `OVERRIDE|ORDER|id|1|0`. Versions: 0.1.35.
- UI: More… › Manual (each army this player commands: canAct and canSeeHand); the badge in `GamePanel.manualBadge()`; the piece menu's Manual commands (`BoardCanvas.manual(op, args)`, no reason or agreement); the computer pauses (`computerSeatNow`). ManualTest; LobbyHarness role `manual`.
- **Stage 2 (0.1.36):** overrides `BACK|id|c,r`, `ROLL|n[|att|target]` (hits and flags counted, a reveal so secured online), `DRAWC`, `TAKEDISC`, `DISCARDC`, `DISCARDR`; `Game.diceByRules` (`Combat.diceByRules`, via a `Strike`); drag and drop in `BoardCanvas` (`manualDrag`, painted under the pointer); `manualAttacker` and `GamePanel.manualCombat`/`manualResult`; the hand's right-click `cardMenu`; the Manual tools in More… › Manual. CCN's keys (Stand, Retire and Reform) are CCN's own; not ported. Note: the game's pieces are rebuilt after a reveal, so hold ids, not `Piece` objects. LobbyHarness role `manual2`.
- **Stage 3 (0.1.37):** ViewOptions `MANUAL_CLICKOMATIC`, `MANUAL_HINTS`, `MANUAL_HOVER` and the session flag `correction`; `BoardCanvas.click` (Click-o-Matic, correction) and `manualMine`; Supervised (`MANUAL …|2`) with the monitor in `Overrides` (a move within the unit's movement, Leaders 3; the dice against `diceByRules`); `Game.returnCheck`, `resumeTurn`, `manualSpans` and `MANUAL|side|0|-|TURN:<side>` or `STAND` (games from 0.1.37; the 0.1.35 form `…|0|-` still replays unchecked); `PLAY_MANUAL` in the chooser (stripped from the START); the Override submenu and the banner override gone from the UI; results `manual: {actions, supervised}`. CCN's resume points at movement and at combat are not ported (CCA resumes at a turn's start or as it stands). CCA has no AI training data to mark. LobbyHarness role `manual3`.
- Earlier plan (CCN #372): Preferences › Game Manual, Click-o-Matic, correction mode, Supervised monitor, back-to-the-rules check and resume point, start in Manual, the old override menus removed, Manual marked in the log, results and AI data. Rules: Checked is not built in CCN either.

## The Guest Module hardened (0.1.38, Mark 14 Nov 2026)
- The 0.1.29–0.1.37 Guest was the full module plus a marker file: deleting `ccaue/guest.txt` unlocked it. Now `Edition.GUEST` means the class `ccaue.vassal.Setup` cannot be loaded (`Class.forName`; 0.1.38–0.1.39 asked for it as a resource, which VASSAL's module class loader does not serve, so the full module took itself for the Guest: fixed in 0.1.40, and `tools/package.sh` now runs `harness/loadcheck/LoadCheck` on each build under VASSAL's own loader): `Setup` (implementing `CCAUEModule.SetupHook`, found by name) holds set-out, Start, the secure-dice start, Online/By email and the email save; `tools/package.sh --guest` leaves it and `ccaue/ui/Standalone` out, drops `ccaue/scenarios/` and builds `ccaue/browse/` with `tools/java/ccaue/ui/BrowseCatalogue` (header lines, rule text, TODOs, `#units` counts, notes). From 0.1.41 no pictures (59 MB was too large, Mark 15 Nov 2026): `ccaue.ui.MapCache` fetches the scenario's page (`BattleNotes.scenarioUrl`), takes its largest picture (≥ 400 px wide) and keeps it in `<CCAUE Logs>/cache/<code>.jpg|png` (`.none` for a week when the page has no map; nothing kept when offline). Not yet tried against the live site from the build machine (no access): check on first use. `Scenarios.text()` is null in the Guest; `Scenarios.DIR` and `preview()` serve the catalogue. The check refuses any Setup/Standalone class, `ccaue/scenarios/` or unit/leader/terrain/river/tile line. Guest 59 MB (35 MB of previews).
- Still client-side: the Guest must run the whole engine (it replays the host's START), so a programmer could add a start; it is no longer a file change. A stronger lock would be owners' games registered with the dice service (not built).

## Help (0.1.41, as CCN UE)
- Help: Player Aids, Battle notes (greyed with no game), Community › (site, this scenario's page, Rules FAQ, BGG, VASSAL Module Support forum), Report an issue (GitHub)…, About (full: box picture, title line, Credits, Buy the game, Licence; Guest: the Guest screen). The buildFile's two loose links are gone. Not yet: Rules › (CCA carries no rule books) and Submit (GitHub) › (its scenario, variation and feature forms are not on cc-ue-issues yet). `LoadCheck -Dmenus=true` prints the Help menu as VASSAL shows it.

## Next
- Source: private GitHub repository **RiverWanderer-Vassal/ccancients-ue** (branch main). Builds: `build/CCAncientsUltimate.vmod` (VASSAL 3.8.0, Java 11), delivered to iCloud Drive `CCUE/CCA/`; `build/ccaue-src.bundle` (full git history) in `CCUE/CCA/src/` (core `docs/workflow.md`; Dropbox is no longer used).
- Module name "Commands & Colors: Ancients - UE", version 0.0.1 (builds 0.0.x).
- Scope: the Standard game. Every scenario the engine reports ready (`Scenario.ready()`, 107 of 524) can be started; the rest are listed in the browser on request (⚠, greyed) with their open TODOs, and cannot be started.

## Architecture (as CCN UE)
- `engine/` — `ccaue.engine` rules engine; a game is the scenario plus encoded actions with their dice and draws.
- `vassal/src/ccaue/ui` — Swing view, also runnable stand-alone (`Standalone`).
  - `GamePanel`: status strip (both armies, deciding side 62 %), prompt bar, hand column (W 84), right column (EAST_W 232): card table (card in play, deck, discards, I Am Spartacus / Rally dice with used ones dimmed), battle log, Undo / Player Aids / Battle notes / More….
  - `BoardCanvas`: the v4 board `cca_map_hq.jpg` (hex centres x = 109 + 132.5 (c−1) odd rows, 175 + 132.5 (c−1) even rows, y = 141 + 116 (r−1)); tiles 130 × 150 drawn at hex size, river/coast/wall/rampart tiles turned k × 60° clockwise (+3 when the board is turned); blocks are the stickers as they are (the block colour is in the art), foot two files, mounted/chariots/elephants one file; attached leader tucked in behind and clickable (its block may reach over the next hex: `leaderHexAt` gives it priority).
  - `ScenarioBrowser`: grouped by collection (base game, expansions, magazines, community), armies or century; search; preview; battle notes; side choice shows the armies ("Top: Carthaginian").
  - `Scenarios`: catalogue.tsv + `<code>.txt` + `<code>.notes.txt` from the class path or the module archive.
- `vassal/src/ccaue/vassal` — `CCAUEModule` (GameComponent, CommandEncoder; commands `CCAUEA/S/Q/Y`; saves carry the scenario code + history), `AutoLog` (Documents/CCAUE Logs/<name - date>/Game NNN.vlog), `DiceService` (app "CCAue"), `Tours`.
- Roster sides: `Top`, `Bottom`, `Solo` (+ observer). CCA armies change per scenario, so the roster names the two positions of the published set-up map; the module shows the army beside them.

## Engine additions made for the UI
- `Scenario.tiles` (the converter's `tile:` lines: walls, gates, rampart tiles); `Game.symbolsLeft()`.
- `ccaue_en.properties`: the `ui.*` keys (English only; Msg/Text kept for translations).

## Tests
- Engine: `ScriptedRules` 50 pass; `Soak 3 …/001.txt` OK.
- `harness/ccaue/ui/UiSoak`: all 524 previews draw; the 100 ready scenarios each play 60 random steps with the screen redrawn: 0 failures; no missing art.
- `harness/ccaue/ui/ClickPlay`: Akragas played to the end three times only through board clicks and prompt buttons (0 rejected clicks, replay identical); every ready scenario 250 steps (see build/clickplay_all.txt).
- `harness/CCAHarness` in VASSAL 3.8.0 under Xvfb at 1440 × 810: browser, set out, start, 400 actions through `CCAUEModule.act`, save, close, reload: identical history and log; auto-log written. Screenshots in build/shots/vassal.

## Dropped from CCN UE (not in CCA or not adaptable)
Tactician deck, EPIC courier rack, squares, national rules, Grand Battery / Combined Arms, objectives, catch-up, optional-rules menu, translated card faces, card-face choice, migrating old preference names.

## Open
1. EPIC, and the 417 scenarios still marked TODO (engine work).
2. Translations: only English bundles.
3. Sounds: the v4 module's WAVs only (Flip, Roll_Dice, Shuffle, move_foot); its MP3 hit sounds are not played (Java Sound has no MP3 decoder).
4. Community scenario pages: the "scenario page" link uses commandsandcolors.net/ancients/maps/<code>.html for three-digit codes — check the site's real address pattern.

## 0.1.42: unit states as outlines (UE standards sweep from CCN, Mark 15 Nov 2026)
- `BoardColours` (ui): the state colours and the fading hex outline; Help › Board colours lists them. `BoardCanvas.paintStates`
  draws them for the active side (ordered, moved, may still battle, lighter once moved, attacking, target dotted red,
  finished grey), from `Game.battleNow()` (the innermost `Combat.Battle`: attacker, defender, target hex; display only).
  The yellow base ring for ordered units and the 85% fade for units that battled are gone.
- `paintCameFrom` replaces the standing movement arrows: pointing at a moved piece in the movement or battle phase shows
  its start hex (dotted blue) and a dotted line (option ARROWS, relabelled).
- Harness: `-DstateShots=true` takes s1 (move, hover on a moved unit), s2 (combat choice) and s3 (in a battle).
- Remaining sweep releases: 0.1.43 dice sources named / tray default / card lands over its section; 0.1.44 log in side
  colours with coordinates, hand window docks by dragging; 0.1.45 seat record by name, one folder per game.

## 0.1.43–0.1.44: dice explained, cards landed, the log and the hand window (UE standards sweep)
- `Combat.Strike.dice` records `why` as it counts (base, full strength, the terrain maximum with what set it, camp,
  laager, leader's die, veterans, Epic First Strike, each card); `log.diceWhy` follows a roll when anything changed the
  count. The count is unchanged (ScriptedRules 342).
- `CardLanding` (ui): the Command card the log names as played lands over its section (namedFlank, else inspiredFlank,
  else the middle) from its player's edge; click or drop on the card table sends it off; drag moves it; not landed for
  this screen's own play from the hand window; nothing for jumps (key = BoardCanvas.gameKey).
- DICE_ON_BOARD off by default (the tray). HEX_COORDS Display option; `Board.coord` (A1 bottom left, Memoir '44 scheme as
  CCN). `Text.LOG` (the log pane: coordinates always), `Text.PLAIN` (the engine's own English log, which tests, replays and
  fingerprints compare: never coordinates), `Text.showCoords` (the option).
- Log names in side colours (`GamePanel.sideColours`, darkened to luminance <= 95 for the log's paper).
- Hand layout ROW (across the bottom); the window button in every layout but never in the window; `dockIfAtEdge` docks the
  window to BAND / COLUMN / ROW when dragged to the game's top / left / bottom edge. Harness `-DdockTest=true`,
  `-DhandLayout=…`, `-Dcoords=true`.

## 0.1.45: the seat record and one folder per game (UE standards sweep)
- Wire tag `CCAUEP` (`SeatsCmd`: roster side -> player name), set by `claimSide` and carried by `getRestoreCommand`;
  cleared in `loadState` only for another game (another scenario or another first action). `checkSeatOnJoin` (joining:
  a recorded holder at the table -> `seatClash`, watching; not at the table -> `askHolder`; your own name -> rejoin, and a
  free seat recorded under your name is taken). `seatOwnerSoon` asks offline. `seatClash` makes `canAct` false and stops
  `claimSide`/`changeSide`. Harness `-DseatTest=true` (offline "Are you …?" answered Yes).
- `AutoLog.nextFile`: "Game NNN/Game NNN.vlog" (numbers count loose files and folders); `Lobby.recentGames` lists both.
- The sweep is complete: CCA meets every row core took from CCN UE (cc-ue-core #114).

## 0.1.46: the GMT boxes (Mark, 15 Nov 2026)
- `Boxes` (ui): base, exp1, exp23, exp4, exp5, exp6 with their GMT pages and the boxes GMT says each needs (exp4 and exp5:
  base, 1, 2&3, exp5 also a second mounted map; exp6: base, 1; exp1, exp2&3: base). `Boxes.of(scenario)` by collection
  (community scenarios and magazines: none). Scenario browser `showBox`; Buy the game opens `Boxes.show`.
- Art: `art/box_base.jpg`, `box_exp1.jpg`, `box_exp23.jpg`, `box_exp4.jpg`, `box_exp5.jpg`, `box_exp6.jpg` (GMT covers Mark
  supplied, as sent; git-ignored like all art). Copies: iCloud CCUE/CCA/src/box-covers/.


## 0.1.69: Command now (#127)
- `Game.commandNow(s)` = scenario cards + `commandGained` (hand growth draws in `endTurn`, both the standard and solo
  branches; `bannerCards`) − `commandLost`. `returnCheck` uses `handCheck` in games with the start option `CMD_NOW`
  (added by `startAction`; minVersion 0.1.69): Epic, no more than the Command now; CDG, `Solo.displayCount`; PO3, 3 (on
  the side's own turn 1–3), less First Strikes played in defence; otherwise the Command now, less the card in play
  (`played != null` on the side's turn: another copy may still be in hand, which the old check missed), less First
  Strikes in defence. New keys `check.cardsDisplay`, `check.cardsPo3`. Games without `CMD_NOW` keep the old check.
- Not changed: `HeuristicBot.cardScore` still scores troop cards with `commandCards` (the bot thread's file; noted on #127).
- Tests: ManualTest `commandNow` (17 battle/mode cases, 136,578 positions, the check never objects in play by the rules;
  Trasimenus Manual round trip; a pre-0.1.69 start keeps the old check). 727 games recorded on 0.1.68 (534 with Manual
  round trips) replay identically.

## 0.1.70: damaged steps (#129)
- `Action.intArg`, `hex`, `side`, `card` are checked: a missing or unreadable argument throws `Action.bad()` (GameError
  `err.badStep`). Every argument read in the engine goes through them (`Side.valueOf(a.arg(i))`, `Card.valueOf(a.arg(i))`,
  `Integer.parseInt(a.arg(i))`, `Board.parse(a.arg(i))` replaced); `Game.piece` throws it for an unknown id; Overrides
  refuses a missing kind and a resume point other than STAND / TURN:TOP / TURN:BOTTOM; Start's `BY:` side is checked.
  Epic play strings were already checked against `plays()` before parsing. Accepted steps are unchanged.
- Test: `StepFuzzTest` (six cases: standard, CDG, PO3, Epic, Epic 8 seats; fuzzed steps on a copy must be refused with a
  GameError and leave the game as it was; ~6 min). On 0.1.69 it fails 105 times on 001 and 104 alone. 727 games recorded
  on 0.1.69 replay identically.
- Core candidate: the same checked accessors for every UE game's `Action` (noted in cc-ue-core `docs/seeding.md`).

## Rules review rulings (0.1.71, 18 Nov 2026)
Independent review by Fable (project doc `claude/cca-ue-rules-review.md`); Mark's answers on the "CCA UE rules review: open questions" page. New games carry the start marker `RV1` (`Game.RV1`); older games replay as played.
- Kept as they were: Epic Double Time uses the standard card wording everywhere (warriors 2 or 3 hexes, must engage); First Strike as the turn's card only when it is the only card; Light Chariot swords never hit; the elephant's mixed blocked retreat (one rear hex off the board or impassable, the other occupied) takes the losses in the occupied hex, as the engine already did.
- Mark: Battle Back optional (Decision BATTLE_BACK, RESPOND|BATTLE_BACK or NO_BATTLE_BACK); Counter Attack copying I Am Spartacus reshuffles; Part Ranks straight forward or back a hex at a time; Rampage order chosen by the causer, always offered (RAMPAGE_ORDER, SELECT_PIECE|id); ford/marsh advance only from the hex the unit started the turn in (`Piece.turnHex`), the Terrain Chart noted; Light War Machine range 5, move 2 (no battle after moving); City Gates (option `GATE:side`, gate side impassable to the city's enemy, no battle at a fortified city's gate) and Buildings (Expansion 6 page); 607 defection (option `DEFECT:side:kind:art`, Decision DEFECT); 612 bridge 12,7, `GATE:BOTTOM`; 621 `GATE:TOP`; JD89 Maeander RIVER; MF22 14 banners (the site takes precedence); EPIC02/04 `optional: LEGION_MOVE2:BOTTOM`; CDG second cards discarded when Command falls; Epic Initiative flag on an Elephant = Rampage + ElephantRetreat; hover text; Exp 6 sheet note.
- Settled since (Mark, 18 Nov 2026): Part Ranks moves every unit up to 2 hexes, mounted included, and need not move (0.1.72, `PR2`); 621 Corinth's gate is the Athenians' and 612 Amphipolis is a Spartan city (as built); no battle at a fortified city's gate (as built); MF19 Jaxartes fordable with no battle dice reduction (Matteo Finotto's original rules, MFxx Epic.zip of 2 Jul 2025; the site page lacks the words); Power of Three checked against its rules document: the standard game matches; its Epic notes are not used, as the solo systems are off for Epic.

## 0.1.81: dice in view, close-up returns (Mark, 18 Nov 2026)
- Mark: "dice should roll near the combat, not obscure it but not leaving the visible part of the screen, even during the zoom sequence. Zoom sequence should return to the user's previous display zoom level after it finishes."
- `BoardCanvas.viewAt/liveView/diceView`: the battlefield on screen in board units (above the shelf, clear of the zoom buttons). During the close-up the dice use the close-up's own view (`cuView`, the narrowest of the sequence); zooming out, its part still on screen. `clearSpot` searches only that view; the combat window is painted scaled (`k`: the player's own on-screen size, at least 360 px wide, at most half the view's width / two thirds of its height) and kept inside the live view each frame. Dice on the table are clamped the same way. The close-up's rolls show from phase 2 (zoomed in), not during the zoom-in.
- `closeUpCancel` now restores `cuSaved` (the player's zoom and pan) before the wheel / drag / zoom button acts; before, it left the close-up zoom.
- Test: `harness/ccaue/ui/DiceInViewCheck` (random games from random player zooms, frame by frame through 84 close-ups in both dice views, wheel turns mid close-up: rolls on screen every frame, the window never over the target, the view back to the player's). `CombatWindowCheck` runs with the close-up off.

## 0.1.91 (Mark, 19 Nov 2026): flags on the battlefield, combat as CCN, Finish combat says what is left
- Flags (Mark: "present the retreat options on screen … click on the unit itself to hold"): `BoardCanvas.flagEnds()` tries each IGNORE_FLAGS answer on a replayed copy off the event thread (up to ~1.3 s late in a long game; the buttons work meanwhile): a retreat with choices gives `retreatEnds()` with their paths, a forced one the unit's new hex. A click on a lit hex sends the answer and queues the steps (`retreatQueue`, as retreats in one go); the unit's click holds (max 1) or shows `ignoreMenu`. Test `harness/ccaue/ui/FlagsOnBoardCheck`.
- Combat as CCN (Mark: "the CCN style of combat (adapted for CCA, e.g. the dice icon) is a little smoother"): `paintDieCount` (CCA sword die with the count), `paintLeaderDie` (leader die on the leader while a check waits, clickable via `leaderDieAt`), the battle's dice leave `CHECK_CLEAR_MS` (2.2 s) after first shown once a check waits; `DICE_ON_BOARD` defaults to true, with a one-time switch for existing players (pref `ccaue.DICE_TABLE_091`).
- Finish combat (Mark: "too easy to end the turn with pending combats"): `GamePanel.endTurnCue` with core v0.16.0 `EndTurnCue` (red octagon "!" and the count of units that can still battle; green tick). Screenshots: `harness/ccaue/ui/CombatCuesShot`.
- Ordering (Mark: "double click ends ordering as does fulfilling all possible orders"): `Orders.orderDecisionOrEnd` ends ordering when the decision offers nothing (start marker `OA1`, games from 0.1.91); found waiting in random Epic games (a Field card with nothing to order; an Army play pre-ordered in full). Take-back was already as Mark describes (`canUnorder`). Test ScriptedRules `ordersEndThemselves` (random games of 5 scenarios).
- Core v0.16.0 standards rows for all of these (ordering: a docs-only core PR).

## 0.1.92 (Mark, 19 Nov 2026): Manual is the whole table
- Mark: "Why does the menu offer Manual (Macedonian)? I thought I asked for a manual mode that's all in … keep manual permissions/offs to the CiC roles, but anyone can do the actual corrections." Manual had been per army since #32 (as CCN UE #282).
- Engine: `OVERRIDE|MANUAL|ALL|1 or 2|reason` and `OVERRIDE|MANUAL|ALL|0|-|STAND or TURN:<side>` (`Overrides.manualAll`): every army on or back at once, each keeping its own span and return check; `Game.allManual()`. `minVersion`: a game with it needs 0.1.92. The per-army form still replays.
- UI: `Controller.commandsAny()` (a seat that sees a hand = the commander-in-chief) gates Play in Manual… and Back to the rules; `Controller.canCorrect(side)` lets anyone seated (`atTable()`) correct any piece while `allManual()`; hand tools stay with `canSeeHand`. Start in Manual sends the table form. Test `ManualTest.wholeTable`, `harness/ccaue/ui/ManualTableCheck` (commander-in-chief, Field General and observer seats).
- Core standards row "Manual is the whole table" (core PR #174, docs only).
- Water names (Mark: "water course / sea names should propagate to the full extent of the water feature … a CORE standard"): `Board.spreadWaterNames()` at `Scenario.buildBoard`: each connected river (RIVER, FORDABLE_RIVER; BRIDGE carries it on, keeps its own phrase) or sea (WATER, SEACOAST) takes the labels on it, or a water-word label on a dry hex touching only it; two names: nearest wins, ties unnamed. `Board.placeName` (hover) and `nameFrom` (Text.place, translated by the source hex's `label.<hex>` key). Labels that mark rather than name (Impassable, Exit, Victory, Road, Bridge, Ford, a trailing number) are not spread. `harness/ccaue/engine/WaterNames` lists the unclear ones: 0 of 83 scenarios with named water (862 hexes now named; 13 names were printed on the shore; Pylos' "Trireme 1–3" are not names).

## 0.1.90 (Mark, 19 Nov 2026): play buttons in the cards' colours
- Mark: "worth using the same colour/style as on the cards … Same for Fields". `GamePanel.paintPlay` (static, also used by the harness) draws the Army play in the Epic cards' Army label purple (#673f65, white serif "Army (n)") and Field plays in their Field orange (#f5a848, sections dark, unlit ones #fcd9a6). Colours sampled from `epic_card_order_light_troops.gif`. ClickPlay `-Dshot=file.png` saves the panel with a dual-use card lifted.

## 0.1.88 (19 Nov 2026): the module file replaced during a game
- Cause of Issus Game 008's skipped leader check and missing report (Mark's errorLog, 11:01–11:13): the 0.1.87 test builds were copied over `CCAncientsUltimate.vmod` while his game ran. VASSAL reads classes from the open file when first used, so `Combat$LeaderCheck`, `RetreatPaths` and `IssueReporter` failed (`NoClassDefFoundError` / `ZipFile invalid LOC header`). The rules were right.
- Core v0.15.2: `ModuleReplaced.is(thrown)` and `notice(...)`. `BugReports.report` checks it first and shows `ui.bug.moduleReplaced` (chat and a dialog, once) instead of a report. Deliveries now write `.CCAncientsUltimate.vmod.new` beside the module, check its md5 and `mv -f` it over (core `docs/workflow.md`), so a running VASSAL keeps reading the old copy.

## 0.1.87 (Mark, 19 Nov 2026): CCN's undo/redo, comment, battlefield window, Counter-Attack; errors report themselves
- Core v0.15.0/v0.15.1: `UndoRedo` (GamePanel's pair and keys; `CCAUEModule` implements canUndo/undoWhyNot/requestUndo with `Undo.refusal`, and Redo with `Undo.Redo`, cleared by `actLocal`), `CommentWindow` (TestReports.comment), `BattlefieldWindow` (prefs `ccaue/battleWindow`), `BoardButtons` (window and comment under the zoom), `CardStack.layered(..., 0.37f)` (CCA titles sit under the picture).
- Counter-Attack: `Game.counterAttackCopy(side)`; `CardFaces.counter(copy)` and `counterHover(g, side)`; the In Play area, its zoom, the hand hover and the landed card (`CardLanding.Play.copy`, from the following `log.counterBecomes`). `CardLanding.update` sends last turn's cards off before the own-window skip, so a card played from the player's hand window clears the bot's last card too.
- Epic Initiative: `roll.epicInitiative=Initiative ({0})` with `epic.short.*`; `BoardCanvas.initiativeRoll` hides the roll once history moves past it; `initDrag` clamps the die to its section's box.
- Errors (Mark: "it should have been reported on GitHub"): `BugReports.report` sends through the relay at once (`IssueReporter.autoSend`), once per fault signature, at most 3 a session, skipped with `-Dccaue.testReports=off` or `-Dccaue.noAutoReport`; the chat names the issue; the dialog only on failure. `accept()` no longer waits for the tracker's page. `IssueReporter.zip` runs every file through `TestReport.scrub` (VASSAL passwords and the home folder out; the saved game and the live log were sent unscrubbed before). Test: CCAHarness `-DbugTest` (a local relay: one report for the same fault twice, no dialog, no password in the zip). Possibly core: port with `relayModule` into core's IssueReporter.
- Dice repeated after Undo (Issus Game 008, Mark: "the game has now hit a loop"): `Game.replay` built games on `new Random(0)`, and `loadState` (every Undo, and any reload) uses it, so the local seeds ('L', games with no dice service) after each Undo were the same sequence (seen: the seeds of steps 77–86 again at 206–233). `replay(s, h)` now uses a SecureRandom (CCN's loadState already did); `replay(s, h, rng)` for a fixed one. Test: ScriptedRules `replayDrawsFresh`. The leader check Mark missed is the rule: a Leader symbol in Ranged Combat is no hit, and a check needs the leader's unit to lose a block.
- Mark's error in Issus Game 008 (0.1.84, 19 Nov 11:03) not yet found: the log replays in the engine and in the panel to the RESPOND for the Companions, and Stand/Evade there raise nothing; the trace is in his VASSAL errorLog.

## 0.1.82: Historical command hidden (Mark, 19 Nov 2026)
- Mark: the Historical command rule "isn't implemented as a game component at the moment, and maybe won't be"; hide the box until he decides. `ScenarioBrowser.OFFER_HISTORICAL = false` keeps the check box off the team row and out of the start options, and `CommandersGuide` drops the "optional historical rule" line. The engine's `HISTORICAL_COMMAND` option, its guide texts and tests stay; set the flag true to offer it again.

## 0.1.86 (Mark, 19 Nov 2026): Stay with a click
- `BoardCanvas.stayByClick`: in ADVANCE and BONUS_ATTACK, a click on the subject unit sends DECLINE; a click on another ordered unit of the side sends DECLINE and selects it when the next decision is COMBAT and it may fight. Prompts say so. Test `harness/ccaue/ui/StayClickCheck` (180 on the unit, 161 on another unit, 20 of them picked). Possibly core (UI convention): standards row to add with the next core release.

## 0.1.85 (Mark, 19 Nov 2026): the front door as CCN's, from core
- Mark: "small pic here and it's not reflected in the Help...About screen either. CCN had this right … The design rules SHOULD all be in core". The first start page shrank the picture: `StartPage.Picture.fit()` measured before layout (height 0, so 640 px or less) and was not re-measured. `StartPage` is gone.
- Core v0.14.0 `ccue.ui.FrontDoor` (from CCN's `showAbout`): `frontSpec(intro)` builds the page; `showFrontCard()` puts it in the module's window (start-up, after a game closes, Guest too); `showAbout()` opens it in a dialog with Close. What's new is this version's `CHANGELOG.txt` entry. `showGuestScreen` and `aboutLabel` removed.
- Core bump v0.10.1 → v0.14.0: `ccaue.ui.Pointer` and `Magnifier` dropped for core's (identical); Help › Privacy… (`ui.privacy.*` from CCN); `AutoLog.flush` runs `RosterScrub.scrubFile` once the game is over. CCA keeps its own `IssueReporter` (core's lacks `relayModule`, reports without a GitHub account): to port to core. Not yet: the Fair Play note under Start (privacy standard), "Don't display again".
- Test: `harness/FrontCheck` (picture 900×600 at start-up and in About).

## 0.1.84 (Mark, 19 Nov 2026): password leak
- In VASSAL, `GameModule.getUserId()` is the player's Password from Preferences. `Setup.beginGame` registered secure-dice games as `logName() + " — " + getUserId()`, stored by the dice service and shown on the public `/games/<id>/audit` page. The label is now `logName()` only (core `docs/fair-play.md`: scenario only).
- Request ids (ROLL, OVERRIDE, RESTART) now use `requestTag` (random per run) instead of `getUserId()`; the Lobby room falls back to `ui.lobby.anonHost`, not the id.
- Still `getUserId()`: comparisons with `PlayerRoster` `playerId` (host order, seats, guests, CheckCmd, TableCmd SYNC, GuestCmd). VASSAL itself sends that id to every player in its roster, so these add nothing new; replacing them needs our own seat id, possibly core (`SeatControl`).
- **Rule:** never send or show `GameModule.getUserId()` outside a comparison with roster ids.

## 0.1.83 (Mark, 19 Nov 2026)
- **Retreats in one go:** `Game.retreatEnds()` → `Combat.retreatEnds` walks the waiting `Retreat` / `ElephantRetreat` procedure (bestSteps / evadeSteps, a lone friendly leader ends it, a blocked retreat ends where it stands) without changing the game: end hex → the hexes to choose on the way (single-way steps are the engine's own). `ui/RetreatPaths` checks the first choice is among the decision's hexes. `BoardCanvas`: end hexes filled orange, other first steps dashed, the way drawn on hover; a click queues the steps (`retreatQueue`, `continueRetreat` from `GamePanel.refresh`, each after the previous move animation). Steps stay ordinary RETREAT actions: saves, logs, replays unchanged. A first version replayed the history per branch: up to 5.7 s at 1,500 actions; the walk takes ≤ 4 ms. Possibly core (UI half): noted for cc-ue-core seeding.
- Test `harness/ccaue/ui/RetreatOneGoCheck`: 848 retreat choices in random games (001-010, EPIC01), each end set compared with a brute-force search on copies early in each game (eliminated paths aside), and a click on a random end hex retreats the whole way (329 of several choices).
- Hover aid: heading only for a place label or accessible text; no popup on clear ground with no piece, label or ramparts.
- Side bar: one card back with the Command (`armyCommand`); "current / max" (max `commandNow`, or the `handgrow:` size) in Epic and handgrow scenarios; hover text Command only (`ui.panel.commandIcon`, `commandIconGrow`, `commandIconStd`).
- Dice stay put: board dice remember where each roll landed (`landedAt`, by roll); the combat window keeps its anchor and spot for a set of rolls (`cwAnchor`; `clearSpot` keyed on the rolls and the view, not the history).

## 0.1.93 (Mark, 19 Nov 2026): player clocks
- Mark: "Did we add a timer to side \"on turn\" - let's do it and make it a core feature". The standard "Player clocks" (16 Nov) had never been built; core v0.17.0 `ccue.engine.PlayerClocks` now holds the clock logic.
- `CCAUEModule.tickClocks()` (from `afterRefresh`): clocks are made when a game's first step is seen with an opponent present and at most 3 steps played (online from the start); keyed by scenario code + the START step. Each new step does `waitOn(decision side)`, which also ends a pause; `hold` while `BoardCanvas.busy()` or the game is over (also each second via `afterClockTick`). `toggleClocks` pauses or resumes and sends `ClocksCmd` (tag `CCAUEC`, older modules skip it) to the table; `getRestoreCommand` appends it so saves, logs and joiners get the times.
- UI: `Controller.clockText/clocksPaused/clocksPausedBy/toggleClocks`; `StatusBar` puts the clock after the player's name (`clockArea` is the click), "(paused)" with an outline; the hover says who paused. A 1 s Swing timer repaints the bars.
- Tests: `harness/ccaue/ui/ClocksBarCheck` (bar text, click to pause and resume, no clocks without them); LobbyHarness with `-Dclocks=true` (two VASSAL clients: both show the clocks, a second apart at most; the host pauses, the joiner sees it with the host's name).
- Leader lost (Mark: "short sad sound for a leader loss on LCC1 or in melee, very sad for a leader loss on 2 dice. CCN has example (lost temp banner)"): `Sounds.leaderLost(log, i)` on `log.leaderEliminated`: `snd_leader_lost_grave.wav` when the `log.leaderCheck` just before rolled 2 dice, else `snd_leader_lost.wav`; after `leaderGap()` (1.1 s with dice animations). Both synthesised by `tools/make_leader_sounds.py art` (CCN's banner-loss brass voice, pitched low; the lament over two drum beats); art is not committed, so run it when rebuilding art. Test `harness/ccaue/ui/LeaderSoundCheck` (random games of 11 scenarios: each loss's sound by its cause). Core standards row "A leader lost is mourned" (core #177).

## 0.1.94 (Mark, 19 Nov 2026): lessons from Epic Issus Game 010 (cc-ue-issues #37)
- Start marker `Game.EP3` (minVersion 0.1.94). Mark's in-game comments: boundary-hex orders depended on click order; "can't play a card to a section and do initiative roll"; Double Time "only auto do it if there's just exactly one group of up to four linked infantry in the section" and (19 Nov) "may split across 2 sections"; "Back to the Rules, should mean just that - just cancel the correction mode there and then"; "Corrections remain in the manual domain and should not be undoable".
- `Epic.toInitiative`: with EP3 a section any non-army issue covers never rolls (before: one whose card ordered a unit there).
- `Orders.rebalance/roomFor/moveToCard` (EP3 + EPIC_SEQ): on ORDER of p that cannot be added, find section card t for p's section holding a line-hex unit q (not moved) that another section card o has room for; q moves to o (`log.epicLineMoved`), t is reopened/switched to, p is ordered. `orderDecision` offers such p.
- Double Time (EP3): `Orders.doubleTimeGroup(g, first)`: foot candidates in `Epic.reach` (all sections the card may widen to), at most 4, all linked to first, `twoSections`, and one play/span covers them. `autoOrder` orders that group when the card begins (widening via `Epic.span`), else the player picks; the first click does the same check.
- Back to the rules: GamePanel no longer asks where play goes on (always `STAND`; `TURN:` stays valid in the engine for old games). `Overrides.ordersGoOn` (EP3) rebuilds the order decision with `orderDecisionOrEnd`, so an order step with nothing left ends (OA1). Game 010 at step 784 with EP3+OA1 goes on to Initiative instead of an empty order step.
- Undo: core v0.18.0 `Undo.refusal(..., fixed)`; `Game.stepCorrection(i)` (an OVERRIDE step); key `ui.undo.correction`.
- Tests: ScriptedRules `epicLessons` (boundary rebalance with and without EP3, initiative, Double Time standard and Epic across the line, back to the rules, stepCorrection).
- Initiative ruling (Mark, 19 Nov 2026, against the Epic II rule book p.2 "if units in the Field General's section do not receive any commands" and p.7 "any Field General that has not had any of his units in his section ordered by a Field Command card may ... act on his own initiative"): read word for word, a card issued to a section that orders nothing would still allow the roll. Mark: "it is not a house rule, I think it is a rule anomaly". So EP3 games treat the section as commanded once a Field card is issued to it: no Initiative there. Keep this if the rules are reviewed again; it is a ruling on an anomaly, not an optional rule.
## 0.1.96 (Mark, 20 Nov 2026): lessons from Epic Issus Game 011 (cc-ue-issues #38)
- Cause of Mark's two "bugs": turn 8 a second Done went in as COMBAT_DONE (units 14, 28 could battle); turn 11 Done twice with nothing ordered (Order One Left, Order Two Center), Clash of Shields ordered nobody, turn over. The same primary button stays under the pointer as the phase changes. `GamePanel.askWaste` (option ASK_BEFORE_WASTE) on ORDERS_DONE with 0 ordered and candidates, MOVES_DONE with idle ordered units (`idleAfterMoves`: tried on a copy, unmoved and not in the COMBAT decision), COMBAT_DONE with units that can battle. Headless: no question.
- EPIC_KEEP buttons: a pair shows "×k". `CardLanding.ordersBegun(side)` from `GamePanel.act`/`BoardCanvas.act` on ORDER/UNORDER/ORDERS_DONE in Epic. Restart items removed from More… (core standards row "Game over and what next", core #179).
- `Game.EP4` (minVersion 0.1.96): `Overrides` ROLL at a target counts LEADER faces as hits when close and `Combat.helmetsHit(g, at)` (the Strike's own rule, now static). Test ScriptedRules `manualLeaderHits`.
- Display: `BoardCanvas.paintDieCount` small parchment cell with `isoDie` (CCA colours) at the target's top right (x+0.42R, y-0.74R); attacker hex filled (255,226,60,120) with `BoardColours.ATTACKING_EDGE`.
- Open: Mark's "Leadership cards are also valid for order 1 unit in any section!" (turn 23) asked back; the 1-unit alternative already works within the card's section.

## 0.1.98 (20 Nov 2026): core v0.29.0 standards adopted
- Core bumped from v0.19.0 to v0.29.0 (v0.21.0 was withdrawn and skipped). `ccaue.ui.Boxes` keeps CCA's boxes (ids, art, what each needs) and hands them to core's `ccue.ui.Boxes` (Find a copy). BoardGameGeek ids come from BoardGameGeek's own pages: base 14105, Exp 1 22605, Exp 2 24089 (used for the 2 & 3 combo box), Exp 4 38928, Exp 5 38927, Exp 6 88853.
- The Module's About image (Mark, 22 Nov 2026): `aboutImage="ue_tile.png"` on the GameModule element (VASSAL 3.8.3+: the macOS Dock icon, VASSAL's own About and the setup wizard's sidebar), and the legacy About Screen names the same file so VASSAL 3.8.0–3.8.2 shows it too. `tools/build_ue_tile.py` makes it, square, from the base box cover (`art/box_base.jpg`): the cover's title and general framed on navy, a large "UE" lower left, the lower right left plain for VASSAL's Dock badge. `box cover.JPG` is no longer used. The About page keeps `about.png`.
- About: `ModuleAbout.install` (macOS app menu), `pictureUrl` (the Base Game at GMT), `footerRight` = `ModuleAbout.vassalBadge`, `whatsNewAll`, and `OneWindow` "cca.about". The About picture's boxes are not linked one by one yet: `tools/build_about.py` knows the fan (pivot 450,440, radius 318, angles ±48/±24/0, boxes 206 high, the base 232 high at 450,210), if Mark wants each box to open its own page as CCN does.
- Back to the rules: `GamePanel.rulesOnAt` asks for one OK or Cancel. With `Game.halfFought()` it goes on from the active side's turn (`TURN:`); otherwise it goes on as it stands. Per army, while another army stays in Manual, it goes on as it stands.
- Movement signs: `Moves.barsBattle` (now also used by `Moves.move`) and `Moves.signs`, reached through `Game.moveSigns`. `BoardCanvas.paintMoveSigns` draws them with core `MoveSigns`, behind option MOVE_SIGNS. Soak checks after each first move that the No Battle sign matches what the move set.
- Scenario browser "map stays put": nothing to do. CCA's tour runs on the game board and only highlights hexes, so the battlefield doesn't move and there are no tour cards.

## 0.1.99 (20 Nov 2026): core v0.30.2 (KeyRouter, DiceRecord, CloseUpCamera)
- `Boxes.aboutAreas()`: the About picture's boxes as `FrontDoor.Area`s, using the geometry of `tools/build_about.py`. `CCAUEModule.linkBoxes` finds the picture label on the built page and links it. Spec.pictureUrl is not used.
- `GamePanel.fnKeys` (core KeyRouter): F1 `PlayerAids.toggle`, F6 battlefield window or swap, F12 `finishKey` (the visible Done ordering, Finish movement or Finish combat button; a suppressed button does nothing), and Esc (GAME scope) for a picked card, then the aids. The old Esc input-map binding is gone.
- Dice record: `Game.stepTurn`, `stepIndex` ("t<turn>.<step>"), `serviceNAt` and `randomAt`. `GamePanel.diceRows` (as CCN's `DiceRecord.rows`) feeds core `DiceRecord.open`/`refresh` (key "cca.diceRecord"). The log shows the service number after the padlock, and the index at the end of the first line of each step that rolled or drew. `showLogLine` scrolls to the line and lights it. Check with `harness/ccaue/ui/DiceRecordCheck`.
- Close-up: `BoardCanvas.camera` (core CloseUpCamera). Its View reports the height above the Epic shelf and shifts panY by `shelfShift(z)`, because layoutView sits the board on the shelf while core centres it. `cuSaved`, `cuView` and `cuZ` stay CCA's, for where the dice show. A retreat out of a close-up calls `closeUpRetreat`, and `moveTimer` follows the unit. DiceInViewCheck passes: 84 close-ups, including EPIC01.
- Manual VB on the track: Overrides BANNERS adds a `banner.manual` entry to `bannerLog` (and `bannerInfo` via `noteBanner`) for each banner added, and drops the last entries for each one taken away. ScriptedRules `manualBannersOnTrack`.
- GMT links are printing-neutral (core standard, v0.30.2): `Boxes` and `CCAUEModule.GMT_URL`.
- Start page in the Main Room: `ScenarioBrowser.lobbyNote` (as CCN's) with Disconnect (`onDisconnect` = `Lobby.disconnect`). Mark could not start a computer game as the Persians: `harness/botstart/BotStartCheck` (the real start page in VASSAL, an army, Opponent Computer, Start) shows both armies start and the computer plays, so the Main Room is the likely cause.
- `CombatAnim.Kind` SLING (a shower of small stones) and JAVELIN (a few plain shafts), as `Sounds` picks its sound: bows VOLLEY, war machines STONE.
- Confirmed rolls (core docs/confirmed-rolls.md) is not built in CCA yet. It needs new engine decisions (CONFIRM/ACK) and a rule option, so it is proposed to Mark as its own piece of work.

## 0.1.100 (20 Nov 2026): videos from logs
- `GameFilm.read(Path)`: `GameLog.parse` over `SavedGame.flat(GameLog.decode(f))`, as CCN reads its logs. `GameLog.read` alone keeps VASSAL's escape on the saved state's nested entries, so the start action's last option (`~SL:…`) ended in `\`, the seeded deal differed, and Issus Game 012's film stopped at its first card ("That card is not in your hand"). ReplayAll reads the same way (its strip of a trailing `\` is gone).
- `film()`: the Videos folder sits beside the game's log (one folder a game); it was `AutoLog.folder(<name>)`, which made "Game 012/Videos" at the top of the logs.

## 0.1.101 (20 Nov 2026): Game ID names (CCN's standard of 16 Nov and 14 Nov)
- `CCAUEModule.gameKey(g)`: 6 hex of SHA-256 of `g.firstAction()` (the CONCEDE|START with its options and seed; CCN takes the first 6 of `LogTimes.key`). `logPlayer(s)`: "AI" for the computer's side, else the roster name, else the start's `BY:<side>:<seat>:<name>` option, else "Open". `AutoLog.names` supplies {code, TOP player, BOTTOM player, key}.
- `AutoLog.nextFile`: core `LogNames.name("CCA", ...key)` folder and `LogNames.session` (later sessions -2, -3); "Game NNN" only when there is no key. `AutoLog.fillOpen()` (from `flush`) renames an "Open" seat once taken, as CCN's. Companions (.times, .seats, .undo, exports) already follow the log's base name.
- `TestReports.key` is the game key when there is one.
- `Lobby.roomName(battle, host, taken)` = "<host>'s Game - <battle>" with " (n)" when taken (CCN `OnlineTable.roomName`); `Lobby.host` gets `m.battleName()` (the scenario's name without its date). `Lobby.rooms()` lists every room but the Main Room (`lobby(r)`); rooms named "CCAUE ..." by earlier versions still show.
- Possibly core (CCN marks them so too): the key from the first action and `roomName`.

## 0.1.102 (20 Nov 2026): VarRobot
- Mark: "make sure the bot is referred to as VarRobot". `CCAUEModule.BOT_NAME`; `playerName(s)` gives "VarRobot (AI)" for the computer's side (as CCN's `shownPlayer`), `logPlayer` "VarRobot"; `ui.ai.why` names it; strings `ui.ai.level.STANDARD`, `ui.ai.failed`, `ui.prefs.ai*`, `ui.comment.kind.bot`, `ui.browser.opponentTip`; TestReports' summary line.

## 0.1.103 (20 Nov 2026): no legacy continuation
- `GameState.loadGame()` is `loadGame(true)`, the legacy continuation (VASSAL 3.8 warns). `Lobby.showOpen`'s Other file… now calls `loadGame(false)` (as CCN's `openFile`); its recent list (`loadGameInBackground(File)`) was never continuation. `recentGames` looks in every game folder (not only "Game NNN"), and the list names the scenario's folder for a game's own folder.

## 0.1.104 (20 Nov 2026): server button menu; core v0.30.3
- Mark: "the Vassal server icon - CCN has made that easier to use / more transparent with dropdown options". Ported from CCN: `CCAUEModule.hookServerButton` (replaces `ChatServerControls.launch`'s listeners), `onlineMenu`, `ServerWindow`, `pinServerToolbar`, called from `updateRetire` (start and each connect). Keys `ui.online.*`, `ui.browser.joinGame`. BotStartCheck logs the button's tip and menu.
- Core v0.30.3 `Clicks.on` (press + release inside, not Swing's mouseClicked, which drops a click that moved a pixel): core's FrontDoor/Boxes/ModuleAbout/DiceRecord use it; CCA's scenario map zoom buttons too (double click to fit stays a mouseClicked).
## 0.1.105 (20 Nov 2026): black dice icon
- Mark: "Cca dice icon main colour should be black, white swords, green and red". `BoardCanvas.isoDie` (the target's dice-count icon): black faces with a grey edge, white crossed swords, a green circle (left side, was a blue triangle) and a red square (right side). Game-only.
## 0.1.106 (20 Nov 2026): blue until it attacks; core v0.30.4
- Core v0.30.4 standards (Mark, 20 Nov): `BoardCanvas.stateColour` gives the combat phase's "may still battle" ORDERED or MOVED; `BoardColours.BATTLE`/`BATTLE_MOVED` and keys `ui.colours.battle*` removed. Touches a shared standard (Unit states as outlines).
## 0.1.107 (20 Nov 2026): the bot's Army cards change; "How do you want to play?"
- Releases PR #178 (bot thread: Epic Army plays weighted by `W_ARMY` = 1.5, `-Dai.army`).
- Start panel "How do you want to play?" (Mark's go-ahead, 20 Nov 2026; mock-up `cca-start-vs-computer.png`): `ScenarioBrowser.Mode` (COMPUTER, TWO, SOLO, WATCH) and `setMode`, which set and hide the existing controls (side radios, opponent, Where, Players/Seat, Secure dice, Solo); VarRobot's level is its own combo (`botLevel`) kept in step with `opponent`. The last choice is the hidden module preference `ccaue.START_CHOICE` (mode|side|level; `ScenarioBrowser.loadChoice`/`storeChoice`). BotStartCheck picks the mode and takes `-Dshot=<png>`. Possibly core (seeding candidate): the mode-first chooser fits all four games.
## 0.1.108 (20 Nov 2026): the chooser's tours (as CCN UE); the commandsandcolors.net logo
- Mark: "add the tour / tutorial buttons and associated features that we have in the ccn ue module - and use the cc.net logo for the scenario page link". `ccaue.ui.Tour` (OBJECTIVES, TUTORIAL, UNITS, LEADERS, TERRAIN; steps {spec, text, card hex, short text, card kind}); `ScenarioBrowser` tour buttons, `tour(i)`, keys; `FitImage` lights `lit` hexes through `BoardCanvas.probe` (laid out as `preview`, `hexOutline`) and draws the step's hover card (`Tour.card`: core `Magnifier.piece`) on the side away from the lit hexes. Hidden in the Guest (its maps are pictures). `LogoButton` loads `ccaue/ui/ccnet_logo.png` (the site's logo, as CCN's `art_extra/ccnnet_logo.png`), copied into the build by package.sh and dev_build.sh. Not ported from CCN: two-phase water steps, the reserved card column, setup-sheet view. Possibly core: the tour bar and step model (seeding candidate with CCN).

## 0.1.109 (20 Nov 2026): hand count keeps the card played; Rules OFF strip; Save scenario (core standards, as CCN UE 0.1.209/0.1.210)
- `Game.handShown(Side)`: the hand plus the card played from it this turn (not in the END phase, not for the solo systems' cards; Epic adds `epic.playedCards`, as `armyCommand`). Used by the hand bar's three "Hand (n)" counts.
- `BoardCanvas.paintRulesOff`/`rulesStrip`: CCA had only the prompt's [Manual] badge; now a red edge and a strip at the top while `anyManual()`. A click calls `GamePanel.offerRulesBack` (Back to the rules for the table, or this player's armies), the hand cursor and the hover only for a player who `canTurnRulesOn`.
- Save scenario: engine `ScenarioWriter` (as CCN's: the scenario's own lines with the header and pieces written again; collection "My scenarios", official: no, no campaign; `saved(Scenario)`), `ccaue.vassal.UserScenarios` (Documents/CCAUE Scenarios; a core candidate with CCN's), `Scenarios.setUserTexts`/`reload` (the browser and `Scenarios.text` see them; set only in the Full module), `Controller.canSaveScenario`/`saveScenario`, the item in `GamePanel.manualMenu` (and a Manual sub-menu of its own before Start), `Game.beforeFirstCard()`. `BattleNotes.scenarioUrl` gives no page for a saved one; the browser groups them last. Round trip checked on all 552 scenarios (written, read back, same pieces). New scenario (the editor) waits for CCN's ScenarioEditor.

## 0.1.110 (20 Nov 2026): New scenario (core standards, as CCN UE 0.1.212)
- `ccaue.ui.ScenarioEditor`, ported from CCN's: edits the scenario's text lines and re-parses after each change. CCA's lines differ: `side: TOP Name cards= commander= colour= art=` (no nation: an army art set rom/grk/car/est/bar/spa and a block colour), `unit: SIDE KIND hex art=`, `leader: SIDE Name hex art=` (the hex is the third word). A new piece's art is the one the module's scenarios most often give that kind in that army's art set (`ScenarioEditor.art`). Board 13 9 or 26 9 (Epic). The terrain tool also clears river:, tile: and rampart: lines at the hex.
- `ScenarioBrowser.onNewScenario`/`newScenario()` (a New scenario… button above Start; Blank or a copy of the chosen battle); wired in `CCAUEModule` (Full only), saving through `UserScenarios` and redrawing the browser so it lists at once.
- `harness/ccaue/ui/EditorCheck` (xvfb): clicks place a hill, two units and a Leader with each army's art; the saved text plays; a copy of 001 keeps its battle.

## 0.1.111 (20 Nov 2026): the line of sight thread (core standards; as CCN UE 0.1.214)
- `ccaue.ui.LosThread` copied from CCN's (no game types; a core candidate, cc-ue-core seeding.md `LosThread`). `Combat.losBlockers` collects every blocking hex from the same line test as `los` (`blockedLine` with an out set; `blocks` holds the rule unchanged); `Combat.fortificationsProtect` is the Shift test: a CAMP or scalable wall always covers, a rampart side as `footCover` (adjacent: the shared side; else the side towards the attack), null when the hex has none. Both reached from the UI through `Game.losBlockers`/`fortificationsProtect` (Combat is package-private).
- `BoardCanvas`: `losMode`, `los`, `losShared` (fades after 12 s), drag in the first mouse adapter, the pan adapter stands aside; the eye at button 4 and the comment button drawn by CCA at 5 (core BoardButtons still puts COMMENT at 4, so CCA paints buttons 0–3 through core and the rest itself). Esc (GamePanel's key router) turns the tool off first. Wire `CCAUEH` (`LosCmd`, never logged; older modules skip it), sent with `Controller.shareLos`.
- `harness/ccaue/ui/LosCheck`: 50,624 hex pairs on five battlefields, the blockers agree with `los`; draws a thread and a shared one.

## 0.1.112 (20 Nov 2026): LoS thread update (core standard, cc-ue-core #206; as CCN UE 0.1.215)
- `LosThread` copied again (paint takes the crosses and a `fortified` flag; `fortTest` gone). `BoardCanvas.paintLosThread`: an x at the point on the line nearest each blocker's centre; `Game.fortificationsProtect(from, to)` (the origin's camp, wall or rampart side facing the far hex) dashes the line. Shift no longer read. The CCAUEH wire keeps its fourth field (always 0) so 0.1.111 still reads it.

## 0.1.113 (21 Nov 2026): the Guest Module's library name (core standards, "The Guest Module", cc-ue-core #207)
- `tools/package.sh --guest` adds a `<name lang="xx">…Ultimate Edition Guest</name>` for each VASSAL language (en da de es fr it ja ko nl pl zh) after the plain `<name>` in moduledata. The Module Manager shows `getLocalizedName`; saves, GameState and the server use the plain name and the buildFile's, which stay the full module's (renaming the plain name would make every Guest save warn in the full module). Checked with VASSAL's `MetaDataFactory`: full module localized = full name; Guest localized (en, de) = "…Guest", plain name unchanged.

## 0.1.114 (21 Nov 2026): Leaders tour card text
- `ui.tour.leaderCard` (0.1.108, shown by `Tour.card` for the Leaders tour) said "adds a sword hit"; corrected to the rule as `Combat.helmetsHit` plays it (attached or adjacent, not elephants; `leaderHitsAlways` specials; MF17 satraps) and `bolster` (attached: ignore one flag). No other text or engine code had it (grep of the strings, rule books and engine).

## Scenario special rules, batch 1 (22 Nov 2026): the official 13 that still had TODOs
Mark: "all scenarios need to be playable according to their special rules - this is a CORE rule." Rule keys added (tests: engine/test/ccaue/engine/SpecialRules.java; UI: harness SpecialRulesUiCheck):
- 608 Tanagra: unit `defect=SIDE/CARD/art` changes side when that side plays the card (a new piece, as RV1's defection).
- 210 Picenum: `ROLLING_FIRE:side` (Expansion 2 Rolling Fire; `ATTACK|id|ROLLING|h1|h2|h3`).
- 401, 406: `wagon: SIDE hex...`, `wagonexit: SIDE RIGHT|LEFT [banners=n]` (Expansion 4 Baggage Wagons).
- 407 Medway: `FIRST_BY_LEADERS` (who moves first by Leader symbols), `LIGHT_FORD` (river fordable by light foot only), the pontoon bridge as BRIDGE.
- 604 Thermopylae: `HILL_PASSAGE:side` (Passage through the Hills on a Leadership card).
- 610 Sphacteria: `hold: SIDE start hexes=...` (a unit counts once it is there at the start of its side's turn, while it stays).
- 618 River Centrites: `RIVER_RETREAT:side`, `ACROSS_WIN:side`, unit/leader `retreat=SIDE`.
- 310 Utica: `DICE_ORDERS:side` (no cards; two dice order the side; flag and swords chosen by the enemy).
- C3i17 Mona Insulis: leader `special=Druid`, `EMBOLDEN:side`, campraid.
- TW1 Rebel Camp: `hold: ... min=n` (camp banners for both sides).
- VV03 Adrianople: reserve `with=Group` (two groups called by one order), LAAGER, FIRST_ORDERS, campraid.
- C3i14 Himeras River: `WAKE_ORDER:side` (two orders activate a dormant unit; no move that turn), `WAKE_ALL:side`.
- Engine: Game.pump runs a step pushed when a turn ends inside phaseDecision (a turn that begins with a step).

Rulings taken where the scenario text is silent (for Mark to confirm):
- Rolling Fire: the unit must not have moved; the fire runs as far as it can and the player picks each step; friendly units in the path are hit too; nearest first; the firing unit always loses a block (it can be eliminated); Counter-Attack is a Tactic card, so no Rolling Fire with it.
- Baggage Wagons: a wagon never passes through an occupied hex; units may retreat and advance onto a wagon's hex; the raid is automatic; leaders are not "troops", so they do not ford Medway's river.
- Tanagra: a Counter-Attack played as Mounted Charge also brings the Thessalians over.
- Thermopylae: the passage counts as a 1-hex move; it is only to vacant hexes (not onto a lone friendly leader).
- Sphacteria: the area is every centre or left hex (Athenian view) from the rampart row to the Spartan baseline, including hexes to the right of the impassable hills.
- River Centrites: Carducians are the Armenian-side units that start below the river (they retreat to the bottom edge wherever they are later); Spartan leaders evade toward their own edge as usual; "completely across" excludes a ford hex.
- Utica: the Numidian player picks units for the colour and helmet dice, the Roman player for flag and swords (as the text says); "a full move" is the unit's normal movement; the Romans' Counter-Attack has no Numidian card to copy.
- Mona Insulis: a Druid beside a unit gives one flag ignored on top of any other bolster (attached leader, support); "Embolden" opens a section for the rest of the game once a Roman leader there starts a Roman turn across the river; a unit moving with its attached leader may always enter the river.
- Rebel Camp: possession is occupation now (a camp left empty no longer counts).
- Himeras River: a Leadership card may activate a Numidian too, the unit taking two of its linked orders; an attack declared on an inactive unit (before any evade) activates all of them.

## Scenario special rules, batch 2 (22 Nov 2026): community scenarios by plays
Keys added (tests in SpecialRules: towers, alesia, sargon):
- TT28 Thymbra: `special=Tower` on a war machine (moves and fires, range 4, sees over friendly units but not at an enemy beside one, never battles back or evades, flags have no effect, each symbol hit re-rolled once and may hit again: **Mark chose this reading, 22 Nov**; one banner for both towers), `special=Immortals` + `IMMORTAL_FLAG`, `NAMED_SKIP_DRAW` (a named leader lost always costs a draw).
- BS06 Megiddo: the BS07 keys (`impassable:`, `exit: ... start refuge banners=0`, `ROUT`, `LOOT`, `FORD_NO_CAP`). New: a side with a refuge exit that has no units left (on the board or to come) loses (`log.noUnitsLeft`).
- BS02, AC39: `exit: ... max=n` (at most n banners by exiting; later exits still leave, without a banner).
- BS05 Alesia V: reserves Labienus (own baseline) and Caesar (Gallic baseline) with `command=+1` (two cards drawn, command up one, at entry rather than turn end: same effect); `needs=Labienus` (Caesar's force only after Labienus' is in play, by a later card).
- BS04 Alesia IV: the ramparts as `scalable:` walls (war machines never enter a wall, so the two that start there can't return); `ENTRENCH`: broken hexes stop a moving unit or leader for the turn; every hex entered moving, retreating or evading rolls 2 dice, a hit per sword. **Ruling to confirm:** a lone leader is lost on any sword; a leader with the unit takes a leader check. Relief forces Trebonius and Anthony as own-baseline reserves (split by the off-board positions: left MI, MI, MC; right HC, AX, AX). The Julius Caesar rule (`LEADER_DIE/LEADER_MOVE2:Caesar`) was missing and is added.
- AC19: `START_CARD:SIDE=CARD`. **Ruling to confirm:** the Line Command is one of the Romans' 6 cards, not a seventh.
- BS08 Sargon: `CARD_AS:SIDE=A/B>C` (asked on playing: Double Time or Line Command as it is or as a Mounted Charge; decision CARD_AS, `RESPOND|AS_PLAYED` or `RESPOND|MOUNTED_CHARGE`); `TERROR:SIDE` (each flag that side's units roll in combat is rolled again once and the result added); `IMPASSABLE_HILLS`.
- AC07: Cumae as `impassable:`. AC08, DC04: the city hexes are already camp hexes. BR04: Silver Shields already in the engine. BS01, BS04, BS05: `campraid: TOP`. AC13 (3 players) and the Vassal notes dropped.
- Not yet: BS04's "may not move again that turn" is kept by marking the second move done (Epic/MOVE2 only).

## Scenario special rules, batch 3 (22 Nov 2026): community scenarios by plays, continued
- Hidden units (AC01, BR01; TT01 later): unit or leader `hidden` (alone) or `hidden=group` (revealed together). A hidden piece is never a target, and the enemy's board and hover don't show it; it is revealed when it moves or battles. `DISCOVER:side` (TT01) also reveals it when a unit of that side ends a move next to it, or could not have moved without passing next to it. **Ruling:** an enemy unit can't enter a hidden unit's hex (the hex is simply not offered).
- BR01: the hidden Messanian auxilia are `dormant` with `WAKE:TOP=4`, so they act from the Syracusans' 4th turn. **Ruling:** "using a left flank section card" is read as the normal section rule (they are in that section).
- BS10 Ulai River: `RIVER_DEATH:side` (that side's units retreating or evading into a river hex lose a block, and its leaders evading into one are lost); `WAR_CARTS:side` (its HCH roll one die less against HCH); `FOLLY:leader` (he can't detach from his HCH; if it retreats or evades from a roll with a sword in it, the unit is destroyed, then a 1-die leader check and evade); `COMBINED_ARMS:side` (MI next to light foot, and light foot next to MI, each ignore one sword and one flag); `TERROR`.
- AC04: `PELTASTS` (auxilia evade foot in Close Combat) and a reserve of 2 LC called by Mounted Charge or Order Mounted Troops.
- DC05: the marsh plays as forest (`terrain: FOREST`), drawn as marsh (`look: hex MARSH`), and doesn't block line of sight (`seethrough:`).
- AC31, AC32, AC05: the impassable seacoasts, mountain and sea as `impassable:`. AC02, AC35: the cities are already camps. AT01: `LEADER_DIE:Alexander` (Companions already marked). BR06: HOPLITE (the hoplite MI is marked). AC40: the Roman camp is `impassable:`, plus the Julius Caesar rule.
- AT02 Thebes: `zone: name hexes`; `FLAGS_NONE:who=zone`, `SWORD_IGNORE:who=zone`, `KEPT:who=zone:n:zone2` (who = a side or a special unit). Read from the site's map: rows are lettered from the Macedonian edge (A = row 9, so row "I" is the Theban baseline and "G5" is hex 5,3). The city is the walled area, rows 1 to 4. The Cadmea garrison is the AX on 7,1 (`special=Garrison`).
- TT01 Argentoratum (from the site's map): the regales is the WR on 6,2 (`special=Regales`: full strength until eliminated); the wheat field plays as clear (`look:` keeps its art) and `CALTROPS_ZONE:Caltrops=wheat` gives the two hidden LI the caltrops rule there; marsh units `hidden=marsh`; `DISCOVER:BOTTOM`; `NAMED_LEADERS:Juilian` (Command 6 to 5); `START_CARD:TOP=DOUBLE_TIME`; IMPERIAL. **Ruling:** the Vassal setup had a Hidden marker on the LC at 12,3 too; the rule names only the two light infantry, so the LC is visible.
- AC03 Haliartus: Thebans in the forests `hidden=left` / `hidden=right` (no discovery). Pausanias' army is a reserve called by an Inspired card (`deep=2`: it enters on the baseline or the row in front, in that card's section; the hex entered is its first hex of movement, and the whole force is ordered). **Ruling:** the site's map shows it in the centre on rows 8 and 9, so "deploy in the section" is read as those two rows. Also, a Leadership card with no leader in its section can now still call a reserve that names it.

## Scenario special rules, batch 4 (22 Nov 2026): AC09, BR07 and the common JD rules
- AC09 Caudine Forks: `zone: pass` (rows 4 to 6) with `HILLS_CUT:pass` (no unit or leader steps onto a hill from the pass, moving, retreating or evading, and none battles up into one in Close Combat; battling down is allowed). `FLEE_SIDEWAYS:BOTTOM`: Roman units retreat and evade sideways (left flank left, right flank right, the centre and the dotted-line hexes either way, kept for the whole retreat); one that must go on from the side edge leaves the battlefield and is lost (a banner for the Samnites, as an elimination). The Samnite army on rows 7 and 8 has `retreat=BOTTOM`. **Rulings:** "cannot battle uphill" covers Close Combat and ranged fire (Mark, 22 Nov 2026); a lone Roman leader still evades toward his own edge.
- BR07 Alesia: the Julius Caesar rule (`LEADER_DIE`/`LEADER_MOVE2:Caesar`); the relief army (3 MC, 2 AX, 3 WR, Vergasillaunus and Commius) is `reserve: Relief TOP own section=RIGHT LEADERSHIP_ANY,INSPIRED_RIGHT` (set on the Gallic baseline in their right section, the hex counting as the first of the move). **Ruling:** read as only Inspired Right Leadership and Leadership Any Section bring it in, in the right section (the site's map stages it above Mt. Rea, in that section). `STARVE:TOP=5:alesia`: from the Gauls' 5th turn, before the card, a die for each Gallic unit in the oppidum and camp, a hit on its own symbol. `hold: SIDE turn hexes=...`: the side with more units there at the start of its own turn takes the banner (from the enemy, if it had it) and keeps it until the start of its next turn; the Gauls start with it. `DITCH` plus `TRENCH`: the two broken hexes stop every unit, no war machine may enter, a unit entering may not battle that turn, and a unit in one battles out with 2 dice at most in Close Combat. The rampart hexes "on hill" are already hill hexes.
- JD common rules: Hypaspists (the one Macedonian MI, `special=Hypaspists`, with `SPECIAL_SWORD`, `FLAG_IGNORE` and the new `SPECIAL_MOVE2:Hypaspists`: 2 hexes and no battle); Numidian light cavalry (`special=Numidians`, `SPECIAL_SWORD` and `FLAG_IGNORE`); Companions and the Sacred Band were already marked; auxilia that "may not use missile fire" carry `nr`. New keys waiting for the Indian scenarios: `MUST_FLAG:name` (a cataphracted elephant must ignore one flag) and `ELEPHANT_LEADER_HIT:SIDE` (an elephant with a leader attached hits on one helmet). **Ruling:** JD40 says the Companions are the heavy cavalry, but the scenario has none; the marked MC is used.
- DC03 Hydaspes: `FLANK_MARCH:Coenus=MC`. With Coenus attached to the MC, not next to any enemy piece, and nothing ordered yet, a card that could order the MC if it stood in the Macedonian left section offers a "Flanking march" button; the unit and Coenus are set on a vacant hex of the left board edge (column 1 for the bottom side), ordered, and move and battle as usual; nothing else is ordered that turn; once a game. The card's automatic ordering waits while the march is open.
- MMcG01: bow camels now have missile weapons, range 3 as Light Bow Cavalry (found by the CCA UE thread).

## Scenario special rules, batch 5 (22 Nov 2026): AC17, AC20, AC34, BR02, BR05, BS09 and the Indian JD scenarios
- AC17: `LEADER_BANNERS:Adherbal=2`. AC20: `losewith: BOTTOM Metellus` (his loss ends the battle), and the left hill cluster is `impassable:` (the site's map labels only that one "Impassable Hills"; the right cluster holds Numidian units). AC34 Cyzicus: the rampart-drawn city wall hexes are `scalable:`, and the Roman units inside carry `confine=` the city (they can't leave it, and a retreat out of it is blocked).
- City walls a scenario makes `scalable:` on CITY_WALL tiles are now passable for the scalable-wall rules (`Board.open`) and may start with units on them (BR02 Gela, BR05 Motya, BS09). **Ruling:** BR02's seacoast hexes hold Syracusan units, so they play as land (the coast art stays).
- BR05 Motya: `capture: TOP BUILDINGS 1` (a town hex entered and stopped on, a banner kept, once per hex) and `VICTORY_CAPTURE:TOP` (the Syracusans win on banners only once one is from a town). The lagoon is water; the civilians already have 3 blocks.
- BS09 Lachish: the siege engines are the two WM, `special=Siege_Engine` (3 blocks): move 1 and may then fire with 1 die (2 standing), range 2, never evade, `FLAG_IGNORE` and `SPECIAL_SWORD`. `SIEGE_ASSAULT`: an ordered engine next to a wall hex since the start of its turn, not moved or battled, may assault it instead of battling (2 dice, a sword breaches it: the hex becomes clear ground and the Assyrians take a banner); `GATES_WIN:BOTTOM` (both gates breached win). `FIRE_WALLS:TOP`: a Canaanite unit on a wall hex sets an engine it battles on fire with any sword; at the end of each Assyrian turn a burning engine loses a block, unless it was ordered and neither moved nor battled (then the fire is doused). A board tag shows "On fire". The ramp is clear ground drawn as broken (`look:`) and `zone: ramp`; `WALL_RAMP:ramp:city` lets units enter a wall hex from outside the city only from a ramp hex. Plus `TERROR` and `COMBINED_ARMS`. **Rulings:** an engine assaults only a wall hex with no enemy unit on it (one on it is battled instead); an auxilia's sword that would hit anyway sets the fire unless the hit would destroy the engine (the rule gives the Canaanite player the choice); a unit on a breached hex stays there.
- JD Indian scenarios (JD35, 37, 38, 39, 41, 42, 43): `ELEPHANT_HORSE_OK:who` (who a side, army or special: those mounted units lose none of the usual penalties against elephants: the red square ignored, the elephant's extra flag, the double retreat); `ELEPHANT_LEADER_HIT:SIDE`; light infantry `nr`. JD37: Ambhi's garrison is `army=Garrison` with `ARMY_INTEGRITY` and the new `LEADER_ARMY:BOTTOM` (a Leadership card's leader orders only units of his own army); the two Greek elephants are `special=Greek_Elephant` with `UNIT_BANNERS:BOTTOM:Greek_Elephant=2` (UNIT_BANNERS now also takes a special name); hills and the city impassable. JD43: every elephant is cataphracted (`MUST_FLAG:Cataphract`). **Still open:** which elephants are cataphracted in JD35, 37, 38, 39, 41 and 42 is marked only on the site's maps, which this session could not reach; the other rules of JD41, 42 and 43 are next.

## Scenario special rules, batch 6 (22 Nov 2026): JD41, JD42, JD43 and the Caudine Forks ruling
- AC09 Caudine Forks: `HILLS_CUT` now also bars ranged fire from the pass up into a hill (Mark, 22 Nov 2026: "no battling uphill" covers both).
- JD41 Malayaketu: `BLANK_SECTION:LEFT` (the screen-left section is out of play: its hexes are `impassable:`; a section card for that flank, or Inspired Leadership for it, may be used for one other section, all its orders there; `Game.inFlank`). Night Rules: `RANGE_MAX:2` (every missile range at most 2, `Game.rangeOf`) and `RALLY_STACKED` (Rally restores only units with a leader attached). `SURPRISE:TOP` with `AMBUSH_SHOCK:BOTTOM=1`: in the Mauryans' first turn their attacks roll 1 more die, and the Nandans battle back with 1 fewer and may not play First Strike (no pause is offered either). `hold: TOP CAMP` for the camp banners.
- JD42 Revolt in the Provinces: `banners: 5` with `NO_BANNER_WIN:BOTTOM` (the Rebels win only by `losewith: TOP Chanakya`; their bar reads "Wins by objective" with no banner slots); `IMPASSABLE_HILLS`; the six rampart tiles are `impassable:` and the new `blocksight:` line; Chanakya is `confine=` the camp hexes; `CAMP_NO_HORSE` (mounted units other than elephants may not move or close combat into a camp; elephants stop on entering one and make no Momentum Advance into one). The seven units and Subandhu on the Mauryan left (board right, columns 11 to 13) are `dormant` (now on leader lines too) with `DORMANT_SAFE:TOP` (not attacked while asleep) and `WAKE_ROLL:TOP=LEADER` (at the end of each Mauryan turn, while any sleep, 1 die; a leader wakes them all).
- JD43 Suppression of the Khashas: `CAMP_CAPTURE:BOTTOM` (a Mauryan unit ending its turn on a camp hex captures it and is removed from play, no banner; all camps captured wins), `DECK_END_WIN:TOP` (drawing the deck's last card wins for the Khashans, checked after the camps), `NO_SPARTACUS_SHUFFLE`, `banners: 6`, `NO_BANNER_WIN:BOTTOM`. **Ruling:** a Mauryan unit ending on an already captured camp is removed too (the rule names no exception).
- The end-of-turn rules (BS09's fire, JD43's camps, JD42's wake roll) run once a turn through `Game.endTurnRules()`: the end of a turn is re-entered after X01's Line rally, which would have burned an engine twice.
- The cataphracted elephants of JD35, 37, 38, 39, 41 and 42, read from the site's maps (batch 9), are `special=Cataphract` with `MUST_FLAG:Cataphract`. They are JD35 all six Nandan, JD37 4,3 and 6,3, JD38 3,7, 4,7, 10,7 and 11,7, JD39 Kalingan 3,3, 4,3, 10,3 and 11,3 and Mauryan 6,7, 8,7, 6,8, 7,8 and 7,9, JD41 all three Mauryan, and JD42 2,2, 1,3, 3,3, 1,4 and 3,5.

## Scenario special rules, batch 7 (22 Nov 2026): the TT (Travis Taliaferro) scenarios, short rules
- Seas and the Meander, Saronic Gulf, Nile and Larnaca Bay are SEACOAST tiles, already impassable (TT02, TT05, TT08, TT39): the TODOs closed with no change.
- Leadership by army: `LEADERSHIP_ARMIES:SIDE` (a Leadership card orders the units of one army only; units carry `army=`, none an army too): TT18 (Thurian/Messapian by block colour), TT21 (Tarantine/Rhegian), TT29 (**ruling:** the horse archers are the Parthians, the rest the Hyrcanians). `LEADER_ARMY:SIDE` now reads a leader's `army=*` as leading every army: TT05 (Inaros all, Amyrtaeus the Egyptians, Charitimides the Greeks), TT41 (Charitimides the 4 Greek units), TT44 (Mentor the 4 Greek units).
- Flag-ignoring units by `special=` and `FLAG_IGNORE`: TT07 Spartan mercenaries (the one greek-hoplite block, with Brasidas), TT34 the vanguard lochos (**ruling:** the forward unit with Heloris), TT38 Messenian Heroes (**ruling:** the unit with Aristomenes; with `SPECIAL_MOVE2B`, 2 hexes and battle) and the King's Guard (the unit with Anaxander), TT49 the White and Bronze Shields (**ruling:** all six Macedonian heavy infantry). TT10: the Mendeans (the greek-hoplite blocks) on Mende's walls (`scalable:`) ignore a flag more (`WALL_FLAG:special`). TT17: `LEADER_AURA:Cleandridas` (his side's units with him or next to him ignore a flag). TT37: `BASELINE_FLAG:BOTTOM=CENTER` and `RALLY_DICE:BOTTOM=2` (Julia Maesa and Julia Soaemias), `CALTROPS` both sides.
- Named leaders (`NAMED_LEADERS`, with `NAMED_SKIP_DRAW` where the rule says the draw is skipped): TT17, TT19, TT24, TT27 (`NAMED_RAISE`: the side that loses its named leader needs a banner more), TT34, TT45, TT46, TT47, TT48. TT23: `losewith: BOTTOM Cyrus the Great`, `LEADER_TARGET:TOP=Cyrus_the_Great` (Tomyris's archers firing at Cyrus's unit always make the leader check), the Immortals (**ruling:** the medium infantry in front of Cyrus). TT26 and TT43 Immortals with `IMMORTAL_FLAG`.
- Objectives: TT04 `SEIZE:BOTTOM=7,1:keep` (the Shrine) and `CAMP_FULL:TOP` (the Carians on it battle at full strength); TT13 and TT11 `SEIZE` on each town hex (walls `scalable:` in TT13); TT15 `SEIZE:BOTTOM=8,9:start` with `SEIZE:TOP=8,9` (the new `:start` gives the Spartans the camp banner at the start; it changes hands each time the other side stops on it); TT40 and TT45 `capture: SIDE CAMP 1 clear`; TT36 `capture: TOP CAMP 1`.
- Hands: `handgrow:` now also brings a hand down: a side holding its size or more draws nothing (TT15 Boeotians 8 to 5); TT11, TT15, TT47 Spartans and Achaeans grow. TT11's two Acarnanian leaders are placed before the first turn (`placeleaders:`).
- TT20: the Tarantine reserve (`reserve: ... own banners=+1`, any Leadership card, its section). TT47: infantry exits on the three marked hexes for a banner each, cavalry and leaders may leave without one (`exit:` twice). TT30: scalable walls, `GATE_TRAP:TOP=5,1` (a Spartan unit on the open gate eliminates every Olynthian cavalry unit), the Mounted Charge opening as an optional rule (`START_CARD`, `FIRST_CARD`). TT36: `TOWN_DICE` (3 dice at most in Close Combat in a town hex, 2 firing out, 1 fewer firing in), `IMPASSABLE_HILLS`, `FORDABLE_RIVERS`. TT38: `FORCE_FLAG:Aristomenes:Kings_Guard` (a Spartan unit with no leader must take at least one flag from Aristomenes' unit), `ADVANCE_OMEN:Aristomenes=6,8` (advancing by the Pear Tree first needs a leader symbol or a sword). TT49: `ENTRENCH_LOSS:BOTTOM` (a hill's entrenchments go once a Spartan unit moves forward out of one, or a Macedonian unit stands in one at the end of its turn). TT15's units on Haliartos' walls made those walls `scalable:`.
- The open TT items, read from the site's maps (batch 9): TT04 Carian and Milesian armies (`LEADERSHIP_ARMIES:TOP`; the Milesians are the four purple blocks at 10,3, 11,3, 12,3 and 11,4); TT24 Immortals the medium infantry at 7,3 and TT25 at 6,8 (`IMMORTAL_FLAG`); TT25 Hyrcanians and Parthians (the Parthians are the seven horse blocks on the right); TT26 **ruling:** the four Greek units are the four orange infantry blocks (the map has two orange cavalry blocks too), led by the Spartan leader (`LEADER_ARMY:TOP`, the other leaders `army=*`); TT31 the four Libyan units and Adicran (`LEADER_ARMY:BOTTOM`); TT33 Messenians (orange) and Exiles (blue) (`LEADERSHIP_ARMIES:BOTTOM`); TT36 Seduni (purple) and Veragri (blue), and the three entrenched town hexes 5,6, 7,6 and 9,6 with ramparts on their river sides only; TT37 the Praetorian Guard is the heavy infantry at 8,4 (`special=Praetorian_Guard`: helmet hits and a flag ignored built in, plus `SPECIAL_MOVE2B` and `BACK_DICE=4`). TT03, TT11, TT12, TT35, TT06, TT14 and TT42: batches 8 and 9 below.

## Scenario special rules, batches 8 and 9 (22 Nov 2026): TT03, TT12, TT35, TT11, TT06, TT14, TT42
- TT03: `DEFECT_ROLL:TOP=n:leader[:newleader]` (the Curian nobles: from that turn the side rolls before its card; units marked `defect=TOP/ROLL/...` change sides with their new leader). TT35: the Italiote reserve from turn 5 on the left edge hexes. TT12: `GROVE_FIRE:BOTTOM:grove` (a zone that is set on fire and burns every unit in it, retreating or evading into it too).
- TT11 and TT14 ambush turn: `FLAGS_ALL:SIDE` or `FLAGS_ALL:SIDE=@army`: those units ignore no flags during the enemy's first turn. TT11: the highland barbarians (`army=highland`, the bar_ blocks). TT14: all the Persians.
- TT06 Malene: `exit: TOP leader=Histiaeus ships=5,9/6,9/7,9/8,9/9,9`. An Ionian unit next to a ship boards it with its last hex of movement for a banner, and that ship is then gone. Histiaeus may board alone and counts a banner of his own (also when he boards with a unit). The ships are labels: the coast stays impassable, so nothing else interacts with them. The Persian cavalry come in from turn 3 at 12,8 (`reserve: ... after=2 together hexes=12,8`), on the cards the rule names. **Ruling:** "Right Leadership" is Inspired Right (CCA has no plain one). `together`: once some have entered, the rest may come in only on that same turn.
- TT14 Pedasos: `BAGGAGE_TRAIN:BOTTOM`, where the baggage train is a 1-block light unit, `special=Baggage nr`, art baggage. It is ordered only by section cards, Order Mounted and Mounted Charge, and moves 2 but never onto a hill. It never attacks, fires or evades. Battling back it rolls 2 dice, and only its symbol hits count. Attacked, one sword in Close Combat takes it for a banner and nothing else counts. Light infantry swords never take it (bows and slings included; **ruling**: auxilia may). When it is taken, every Carian unit next to it ends its turn (no move, battle, advance or bonus), and the taker loses a block. A unit that may make a bonus Close Combat after attacking a unit next to the baggage must make it on the baggage. `handgrow: BOTTOM 4`. The Persian exit: `exit: BOTTOM leader=* hexes=1,1/.../1,9`, off the left edge for a banner a unit and a banner a leader (alone or with a unit).
- TT42 Mendesian Nile Mouth (map read from the site): row 1 is the beach, a zone and no longer SEACOAST. `BEACH:TOP:beach`: no unit retreats onto it, and a Persian unit still on it at the end of its turn loses 2 blocks, so one left there twice is gone. Two ship reserves (West at 3–5,1 by Leadership Any or Inspired Right; East at 10–12,1 by Leadership Any or Inspired Left), each with a leader, 2 light infantry and a light bow. They land with their first hex and battle that turn. `PELTAST_ARMS:Iphicratean` with `SPECIAL_MOVE2B:Iphicratean`: the four Iphicratean auxilia close with 2 dice (3 battling back), fire 1 die moved or not, and move 2 and battle. `END_HOLD:TOP=7,9@Greek`: a Greek unit ending its turn in the open gate gains a banner, once. `FIXED_FLAGS:BOTTOM`: the archers in the fortress (`fixed`) never move, evade, advance or retreat, and lose a block for each flag.
- The heuristic bot steers clear of a BEACH hex at the end of its move.

## Scenario special rules, batch 10 (22 Nov 2026): the Joe Bisio JB scenarios (JB01–JB16)
The JB scenarios share the X series' command rules, outflanking, Balearic slingers, Numidian horse, hoplites and Line Command limits, so they reuse the XRules keys (LEADER_SWORD, LEADER_SWORD_BOTH, HELMET_CAP, HELMET_CAP_LEADER, OUTFLANKED, SWORDS_FIRE, SWORDS_BACK, SPECIAL_RETREAT, SPECIAL_SWORD, BACK_DICE, LINE_MAX, LC_EVADE_ANY, AX_EVADE, FIRST_FIGHT, RALLY_MAX, ANY_RETREAT, ANY_EVADE, NO_EVADE, LEADER_TO_NEAREST, X_PHALANX, FORD_IN3, FORD_CAV_PLUS, OUTFLANK_ARMOUR). Row letters in the JB texts run A (row 9, the bottom side's baseline) to I (row 1). New keys, all in Game, Combat, Moves and Orders (none in XRules):
- JB01 Tribola: `MIN_MOVE:SIDE` (any card may be used to order one unit of the player's choice), `VILLAGE` (the buildings hexes: a defender ignores a sword and a flag and battles back with 1 more die; only an unmoved unit fires at it, with 1 die), unit token `javelin` (fires as light cavalry).
- JB06 Grumentum: `RELEASE:SIDE=CARDS` (cards a "/" list, LEADERSHIP for any Leadership card): after its first turn the side may play one to release its `dormant` units and leaders instead of the card's orders; they move up to 2 hexes and battle with 1 more die that turn (auxilia and medium infantry included). Under RELEASE an attack does not wake them. `HILL_BAR:SIDE=FLANK:n` (no move, retreat, evade or close combat into the hills of that flank in the side's first n turns, lifted by the enemy's release). `EVADE_THROUGH:special` (evade through a friendly unit in the first hex of the path). SPECIAL_SWORD now reads an underscore in a special's name as a space.
- JB08, JB09 Herdonia: the walls are `impassable:` hexes as drawn on the map. **Ruling:** JB09's "three (2)" banners for Hannibal is 2.
- JB10 Idistaviso: per-side banners, the Roman horse `special=Disciplined` (2 hexes a flag; the light horse hit swords battling back).
- JB11 Olympia: `TEMPLES` (the BUILDINGS hexes but the altar: no cavalry in or attacking them; a non-hoplite defender ignores a sword and a flag of Close Combat attacks and is fired on with 1 die; hoplites attack into them with 1 die fewer), `ALTAR=hex`, `OBJECTIVES:SIDE=hexes` (a banner for each hex the side's unit enters; an enemy re-entry takes it for good), `NO_CLOSE:a-b`, `FORD_MINUS`. A missile foot unit in a temple next to an enemy fires at it rather than close-combats (Game.adjFire; also the JB02 marines and the ships).
- JB12, JB13: the camps are `hold: TOP CAMP`. JB12's picked troops at 11,3 and 12,3 are `special=Picked` (FLAG_IGNORE and SPECIAL_SWORD).
- JB14 Messana II and JB16 Trimos River: free set-up (`off ... place=`, `placeleaders:`), the side moving first sets up second. JB14: `CAMP_PLAIN` (the camp has no combat effect), `HAND_GROW:SIDE=n/m` (an extra card at the end of the side's n-th and m-th turns; also JB03, JB05), ramparts read from the map. **Ruling:** JB16 gives no set-up, so each army sets up in its two baseline rows; its optional regimental rules are not in the text.
- JB16: `MACHINE_READY:KIND=SF` (a readiness die before a war machine fires; S sword, F flag fails it), `KIND_RANGE:KIND=n`, `SWORD_IMMUNE:special`, `BRIDGE_MINUS` (1 die fewer into or out of a bridge, no 2-dice maximum). The two bridges were CITY_WALL in the import and are now BRIDGE.
- JB02, JB03 Albintimilium: `special=Ship` (Game.ship): a medium infantry unit with art rom_ship that moves on WATER only, fires 3 hexes (into an adjacent seacoast hex too), never close-combats and is never attacked, and is not ordered by Line Command, Double Time or Leadership cards. Ordered and unmoved, it lands on an adjacent empty seacoast hex: a new medium infantry piece is placed there (no battle that turn) and the ship leaves play (**ruling**: the empty ship does nothing more in the rules that matters). `COAST_OPEN` (seacoast entered only from the hex next to it), `FIRE_ADJ:special`, `HILL_SHOT:special` (from a hill, fire over units on clear hexes), `CONTROL:SIDE=hexes` (a banner while its units were last into all of them), `CAMP_CAV_MINUS:SIDE`, `NO_SUPPORT:SIDE=n`, `SHIP_PANIC:SIDE=n`. Soak allows a ship on water.
- JB04 Amnias River: `ARMOUR_ROLL:special` (a die for each red hit; a flag or sword saves it), `SWORD_REROLL:special` (attacking swords rolled again, as an elephant's), `ROUGH` (broken ground: no mounted unit enters or close-combats into it; entered only from the hex next to it; foot battle back from it with up to 3 dice). `EVADE_ONLY:SIDE=KIND:NONE` bars that kind from evading at all. The optional phalanx arrival is not included.
- JB05 Teutoburg: `TEETH` (no cavalry across a rampart side; foot across it only as their whole move, with no battle after), `FOREST_FIGHT:SIDE`, the barricades as `hillalso:`, the Roman exits from column 1 (`exit: BOTTOM hexes=1,1/../1,9 start leaders`).

## Scenario special rules, batch 11 (22 Nov 2026): the Jim Duncan JD scenarios, first group
30 JD scenarios: JD03, 04, 06–19, 23, 25–29, 32, 49, 53, 90, 103, 105, 106, 140. Existing keys where they fit (IMPASSABLE_HILLS, `impassable:`, BANNER_HALF for the "both must be eliminated" pairs, UNIT_BANNERS, CAMP_PLAIN, FLAG_IGNORE and SPECIAL_SWORD, ARMIES, HAND_GROW, LEADER_KINDS, `banners: N SIDE=n`). New:
- `SURPRISE_DICE:SIDE` (JD08): only the +1 attack die of a surprise in the side's first turn. **Fix:** SURPRISE already takes the enemy's battle-back die and its First Strike, so JD41's extra `AMBUSH_SHOCK:BOTTOM=1` took two dice; it is gone (JD12 uses SURPRISE alone).
- `reserve: G SIDE at=N bar hexes=...` (JD07 Bomilcar): before the side's turn after its N-th, it places the group unit by unit on connected hexes of the list, its leaders with its foot; `bar`: until then the enemy may not enter those hexes. **Ruling:** "the board's edge on the Carthaginian right flank" and "this column" are column 1.
- `hold: SIDE CAMP empty` (JD10): a banner while the camp is there and no enemy unit is on it; with `campraid: TOP` the Macedonians remove it for theirs. **Ruling:** JD10's camp and hoplite rules are the tournament version the module carries; the site prints Macedon 6, Greece 7 banners without them, so with them both need 7 (the forum's tournament figure).
- `FREE_CARD:SIDE=CARD[:KINDS]` (JD11): the side's first turn is taken as that card (for those kinds only); no card is played or drawn.
- `VS_EL_MINUS:SIDE` (JD11): 1 die fewer in Close Combat against elephants. JD11's elephants are `special=War_Elephants` with `PLUS_DIE:War_Elephants=1`.
- `CARD_AS_ONCE:SIDE=A>B` (JD16 All Out Assault): CARD_AS, once a game (Coordinated Attack as Coordinated Advance, 2 units a section).
- `FOREST_BAR:SIDE=special` (JD17): no forest for that side until the enemy's special unit (the muleteers) has been ordered. `CAMP_END:SIDE[=n]` (JD17, JD25): a unit of the side ending its turn on a camp, n banners once.
- `WAKE_BEHIND:SIDE=n` (JD18): the dormant force wakes when a turn of its side starts n banners behind (an attack does not wake it). `LEADER_MOVED_CARDS:SIDE=Name` (JD18 Camillus): the end of the first turn he moved, a card more and the enemy loses one at random (XRules.discard).
- `DEVOTIO:SIDE[=Name]` (JD19, JD23): once a game, at the start of a turn 2 or more banners behind, a button sends the leader (within 4 hexes of a hex next to an enemy unit) to his death for a banner, none to the enemy; the next turn its units hit on helmets in Close Combat, and it ends with a card more. The bot uses it.
- `LEADER_JUMP:Name=a/b>c/d` (JD27 Scopas): ordered and unmoved on one of the first hexes, the leader may be set on one of the second (free of enemy units) and move on from there. `DEFECT_NEAR:Leader=special:art` (JD29 Craterus): once, the leader ending a move within 2 hexes and in sight of that enemy unit rolls a die; a helmet brings it over, ordered at once.
- JD14's optional rule (Ptolemy on an elephant) is not included. JD06's Iberians use rom2 auxilia art.

## Scenario special rules, batch 12 (22 Nov 2026): the Jim Duncan JD scenarios, second group
About 60 JD scenarios: JD33, 40, 44–48, 50–52, 54, 56, 57 (all but its river), 61, 63, 65, 66, 70, 72, 75–82 (the Maccabean revolt), 85–87, 92, 95–98, 108–111, 114–117, 119–122, 125–127, 133, 136, 137, 143–147, 150, 151 (and JD123/JD134 but for one unit each). New keys:
- `NO_EVADE_FIRST:SIDE=CAVALRY|KINDS`, `END_UNIT_ROWS:SIDE=n:a-b`, `NO_FIRE_ROW:SIDE=rows`, `RIVER_STUCK`, `SUPPORT_BAR:SIDE=r`, `SAFE_UNTIL_ORDERED:SIDE=special`, `LEADER_OFF_CHECK:Name`, `PLUS_VS_FOOT:special`, `RETREAT_ROW:SIDE=r` (toward that row and no further), `WAVER:SIDE=special` (JD54 Numidians), `TACTICAL_FLEX:SIDE:MI`, `CAMP_END:SIDE=n:burn`.
- Maccabees: `FREE_CARD:SIDE=ALL` (Ambush: every unit ordered, no card played or drawn), `RETREAT_SPLIT:SIDE=r` (JD75: from row r toward their own edge, beyond it toward the enemy's), `RAMPART_OFF_FIRST:SIDE` (JD77: no rampart cover in the enemy's first turn), `LOOSE_CHAIN:SIDE` (one vacant hex may be part of a chain for Line Command and Leadership), Judas' die as `optional: LEADER_DIE:Judas`, Eleazar `special=Eleazar` with LEADER_HITS and FLAG_IGNORE.
- `CLIFFS` (JD57): rampart sides are cliffs, with no movement, close combat, advance or retreat across them; fire crosses them and they give no cover. JD57's river "rampart facing D7 and D8" waits for the site map.
- `NO_DRAW:SIDE=a/b` (JD85 the tired Gauls), `KIND_RANGE:SIDE:KIND=0` (one side's auxilia do not fire), `BONUS_ORDER:SIDE=n:CARD:special` (JD86 Legio II: ordered by Double Time besides the card in turn n; pinned and safe before), `WAKE_ROLL_START:SIDE=FACE[:banner]` (JD95 flanking force: a die at the start of each turn, a banner when it comes), `LEADER_FULL:Leader=special` (JD108 Soldurii), `RIVER_CHECK` (JD109: the marsh check in fordable rivers, a helmet also hits), `PRE_CHECK:SIDE=KIND:n:FACE` (JD109 ox carts, before play).
- Reserves: `at=choose` (JD110: the player calls them in at the start of any turn with an "Call in the reserve" button; the bot calls at once), `at=choose:n` (from the n-th turn), `at=roll:FACE` (JD147 Cato: a die each turn), `when=fort` (JD151 Samians: once any unit has entered a rampart or camp hex), `loose` (any hexes of the list, not linked; leaders also with horse), `oneside` (loose, all on one half of the board, JD119).
- `TACTICAL_FLEX_NOT:special` (JD114, JD117 allied Greeks), `ORDER_CARDS:SIDE=special:CARDS:n[:Leader]` (JD121 Harpagus' defectors: only those cards, not before turn n+1, then they join), `SEE_OVER:special` (JD125 archery towers: fire over friends, never at an enemy next to a friendly unit unless the sight is clear; `RANGE:Archery_Tower=4`; they keep the war machine rules, no TT28 re-roll), `JULIAN_KIND:SIDE=HI` (JD133, JD134), `GROUP_BANNER:special` (JD136: one banner when the last is gone), `BANNER_ROLL:special=FACE` (JD146 Mucius), `DOSITHEUS:special=Leader` (JD127), a fixed unit may stand on a seacoast (JD134 ships, `fixed`, never attacked by `PINNED_SAFE`).
- Rulings to confirm: JD122's three Veterans are the hoplites at 8,8, 9,8, 10,8 (by Herippidas); JD143's 5-block heavy infantry is the one at 11,6 (the file had blocks=1); JD119's flanking force (2 MC, LC, a leader) is not on the file's board, so it is added off board; JD147's "stone wall" hexes are fordable rivers drawn as the wall. Optional set-ups (JD87 historical start is in as `optional:` cards; JD98, JD115 alternative set-ups) are not included.
- Left for the site maps: JD30 caltrops, JD62 banners, JD74 baggage, JD20, JD57 river, JD123 Agema, JD134 Carfulenus. The rest were done in batch 13.

## Scenario special rules, batch 13 (22 Nov 2026): the last JD scenarios
JD21, JD22, JD31, JD68, JD71, JD88, JD91, JD149. No JD scenario has a TODO line left. New keys:
- `TURN_FIGHT:SIDE=Leader` (JD149 Viriathus: once, when behind on banners, a card taken from the enemy and the camp's units released; +1 die for the turn), `TURNCOATS:SIDE=special:CARDS:n:old>new` (JD91: neither side may attack them; from turn n those cards try to order them, a sword turns them over to the enemy with the new art, a flag waits, anything else joins), `FIRST_CHOICE:SIDE=CARD:KIND[:hex]` (JD31 Alcetas: before any card, charge with the Mounted Charge or concede the first move and set up at the hex).
- Reserves: `at=rolls:FACE:from:auto` (JD22: from the side's turn "from", a die more each turn, sure on turn "auto"), `secret` (the entry hex picked from the list before the first card; not logged), `rally` (a free Rally on arrival, rallied units not ordered, then the card as usual), `gain=n` (banners won on arrival), `pool=P` (JD68: the groups roll together; on the face the player picks one, and the count starts again at 1 die), `when=woken`, `deadline=n`, `nearhill=n`, `apart` (JD88 Mago's ambush: once Hannibal wakes, within n turns, vacant hexes within n of a hill but not on one, units not next to each other).
- `WAKE_REACH:SIDE=OTHER:n` (JD88: the dormant side wakes when an OTHER turn ends with a unit on a hill or within n rows of its edge), `WAKE_AFTER:SIDE=group:OTHER:n` (Fabius wakes when the ambush is declared or at his n-th turn after), `HILL_BY:SIDE=n` (the enemy wins if no unit of the side has ended a turn on a hill by its n-th turn; the bot is drawn to the hills while it is open), `TURN_FIRE:SIDE=n:HILL` and `TURN_FIRE:SIDE=n:KIND` (JD71: at the start of each turn every enemy unit on a hill takes n dice of missile fire; the player may fire n dice at one enemy unit of the kind; the target's symbol hits and flags retreat it, with a leader or two supporting pieces ignoring one each, taken automatically), `KIND_VS_MINUS:SIDE=A:D` (JD71 chariots attack heavy infantry with a die fewer).
- Rulings to confirm: JD88 has no Hannibal in the file, so he is placed with the Numidians at 2,1 (held until the trigger with them); the Romans' trigger rows for JD88 are G, H and I (rows 1 to 3). JD68's Acrotatus must be placed with a Spartan unit (the "may" stay at his camp hex is not offered), and its reinforcements may use any vacant A-row hex. JD22's entry hexes are barred to the Samnites while Scipio waits, all three of them so the choice stays secret.

## Scenario special rules, batch 14 (22 Nov 2026): the community series
MM00-MM20 (not MM09's Argive Thousand or MM19), GB01-GB13, GI01-GI04, DG03/04/07/08, DC07/09/10/11, MF02/04/09, KR01/02, KP01/02, KB01, JT01, JR01. New keys:
- Combat: `HERO_CHECKS` (MM00: a blocked leader evades when his unit dies), `FLAG_IGNORE_ALL:special`, `KIND_VS_MINUS`, `HORSE_GODS:SIDE=KIND:CARD/CARD` (GI04), `RIVER_CHECK_HELMET` (split from RIVER_CHECK), `CAMP_AFTER_CAP` (DG04: the camp's die off after the hill's 3-dice cap), `FLAG_IGNORE_ZONE:who=zone`, `EL_VS_EL_RETREAT:SIDE` (DC09: that side's elephants against elephants do not re-roll swords and retreat 2 hexes a flag), optional `IMPETUOUS:SIDE=KIND` (DC09: after destroying a unit, 2 dice at the end of the battle and its bonus; a red symbol and it is lost with its leader, no banner; once a turn), `FIRE_CAP:SIDE=n` (KB01 shield roof).
- Special units: `SPECIAL_ADJ:special`, `SPECIAL_NEEDS:special=Leader` (their powers only next to / led by), `MOVE_AS_AX:special`.
- Movement: `CAMP_STOP:special` (DC11 the Ne'arin), `LEADER_RUSH:Name` (KR01 Boudica: unordered, she may move to a unit next to the enemy), `LIGHT_FORD_MOUNTED` (KR02), `RAMPART_EXIT_BAR:SIDE` (JT01: not from a rampart hex to a ford or broken hex), `HILL_SIGHT:SIDE:KIND` (JT01: from a hill they see every rampart hex), `FLANK_ANY`, `SIDE_RETREAT:SIDE=n`.
- Cards and leaders: `LEADER_LOSS_CARD:Name=n` and `:ALL`, `LEADER_GAIN_CARD:Name` (KR02 Claudius), `CARD_AS_ONCE:SIDE=ANY>CARD`, `CARD_AS_FEW:SIDE=CARD:turns:times[:+linked]` (KR02 the inspired centre +5), `REPLACE_LEADERS:SIDE`, `GO_TELL:SIDE`, `KIND_FIRE_FROM:SIDE:KIND=n` (KP02: the engine fires from the side's n-th turn).
- Victory: `OUTNUMBER_WIN:SIDE=hexes`, `WALL_TEAR:SIDE=hexes[:win]`, `DESERT_AT:SIDE=special:hexes|CAMP:art`; holds `foe` (enemy units count) and `any`.
- Reserves: `skip`, `must`, `room`, `bar=all`, `foecards=n`. Units: `of=n` (JR01: blocks=3 of=4, rallied back to 4). Orders: `defect=SIDE/CARD/art/full`.
- Rulings to confirm: DC10's "Steep Hills" and "Trachinian Cliffs" labels have no rule text and play as ordinary hills; DC09's "may not ignore sword hits" has nothing to cancel in the base rules; JT01's First Cohort is the HI at 10,8 (site map) and its Zealots keep the Immortals bow; MF09's chariot note is the base rule already.
- From the site maps (Claude in Chrome): JD123's Agema is the HI with Ptolemy at 3,7 (special=Agema, Carthaginian blocks); JD134's Carfulenus is the HI at 4,8; MM09's Argive Thousand is the MI at 4,4; JT01's First Cohort the HI at 10,8. JD57's river rampart is the 8,5 SE/SW cliff already in the file (D7 = 7,6, D8 = 8,6), so nothing more to add. Soak now allows `fixed` units on impassable hexes (JD134's ships).
- From the site's scenario pages: JD62 (8 banners; `DRAW_TIE:6/7`, a turn that ends level at those banners is a draw; the Silver Shields as special=Argyraspids on the silver block with SPECIAL_SWORD and FLAG_IGNORE, since the built-in Silver Shields hit on helmets; the Antigonid phalanxes `FLAG_IGNORE:Phalanx=5`) and JD20 (6 banners, `DRAW_TIE:4/5`, IMPASSABLE_HILLS, `TURN_FIRE:BOTTOM=2:MARSH`: the Athenian fleet's 2 dice at one Gallic unit in a marsh before the card, coloured symbols only).
- JD74's baggage train (the wagon at 8,7 on the map) needs its strength, which neither the file nor the site gives; parked with JD30 and GC05.
- JD30's caltrop rule is cut off on the site itself (it ends "although a retreat onto"), so it waits for Mark's copy.
- Left: ML01-ML06 (side baselines, decision asked), RH01-RH08 (Sumerian commander chariots), MM19, MM09's Argive Thousand, GC05 and the map-pending JD scenarios.

## Scenario special rules, batch 15 (22 Nov 2026): Alésia ML01–ML06 and side-edge baselines
Mark chose to build side-edge baselines for the Michaël Lagarde Alésia series.
- `edge: SIDE N|S|W|E` (Board.setEdge/edge/sideways): ML03 and ML04 have the Gauls (TOP) on the W edge and the Romans on the E; ML05 has them the other way. With a side on W or E, the baseline is the first/last hex of each row, retreat runs towards that edge (rearNeighbours by x), and sections are bands of rows (the top third, the middle, the bottom third), the top band the left of a W-edge side and the right of an E-edge side, as the map's L and R markers show. BoardCanvas paints both edge bands dark with each army's name pill at its edge. Normal boards are unchanged.
- Reserve `stream` (ML02, ML06): like `each` (a Section card orders units in one at a time onto the named hexes), but in file order, and they move on; the group's off-board leader comes in with its first unit (Moves). `prev=G` waits until the whole of group G has been ordered in.
- `TRENCH` (BR07, ML02, ML05): a trench now also stops movement (with BADLANDS in Moves.stops), and a unit attacking into a trench rolls its normal dice (only units in the trench are capped at 2).
- ML02: the map has the Gauls at the top, so the sides were swapped; 12 banners; the relief army always comes, in four groups by 1,1/1,2/1,3; turn holds for the camp by Mont Réa (3,3, 1 banner, Romans start) and the oppidum's eight camps (2 banners, Gauls start). ML03/ML04: each Roman camp the Gauls hold at the start of their turn is a banner. ML06: Gallic reinforcements by 4,9/5,9/6,9 (4 AX, 6 WR, then Vercingetorix and 6 MI), Roman group 1 (Labienus) by 12,6/13,5, group 2 (Trebonius, Anthony, Caesar) by 1,9/2,9; the camp by Mont Réa (2,6/3,6) 2 banners, Romans start.
- Optional (all ML): Julian legions; Caesar's leader rules where he is in the scenario. The "free positioning" game option is not offered (the scripted set-up is used). ML06 has Trebonius on the board (map) and in group 2 (text); both kept.

## Scenario special rules, batch 16 (22 Nov 2026): GC05 Marathon and MM19 River Centrites
- `LINE_RUN:SIDE=KIND` (GC05, the Athenian run): once a game, when the side plays Line Command it is offered the run (XRules.LineRun, a CARD_AS choice "The run"); its units of that kind the card orders move up to 3 hexes and may still battle, with 1 die fewer in Close Combat after moving 2 or 3. GC05 also: 6 banners for the Athenians and 4 for the Persians, START_CARD Line Command, the two warrior units as medium infantry (warrior art kept), the sea impassable (SEACOAST).
- MM19: `WAGON_WIN:SIDE` (destroying an enemy wagon wins), `CLASS_WIN:SIDE=n` (n enemy units of one class destroyed, light or heavy by weight; auxilia are light), `ESCORT_WIN:SIDE=h:l` (a turn ends with the side's wagon, h heavy and l light units on the enemy's river bank), `RETREAT_AWAY:SIDE` (a unit retreats and evades away from the edge its attacker retreats to). The Carducians have retreat=BOTTOM; banners are a tally only (NO_BANNER_WIN both sides).
- Ruling to confirm: MM19's map marks the Carducians' L and R sections from the bottom edge; all TOP units take their sections from the top edge.

## Scenario special rules, batch 17 (22 Nov 2026): RH01–RH08, the Sumerian commander chariots
From the variant page (commandsandcolors.net, Special Units, "Sumerian Commander Chariots"), option `COMMANDER_CHARIOTS` (XRules, "RH" block):
- Chariots only fire: 2 dice at 2 hexes, even after moving (Combat.rangedAllowed, Game.rangeOf, ranged dice); no Close Combat and no Battle Back.
- A leader on a chariot never leaves it (leaderTied); Line Command orders a chariot with its leader (Orders); a lone leader never ends on a friendly unit, no unit ends on a lone friendly leader, and a leader evading after his chariot is lost never joins a unit (cmdNoJoin in Moves.destinations and LeaderEvade).
- `exit: SIDE own leadersonly banners=0`: a lone ordered leader may leave by his own baseline, for no banner.
- The Duel of the Leaders (XRules.Duel): an ordered chariot with its leader that moved next to the enemy's chariot with its leader may "attack" it as a challenge. The defender accepts or refuses (refusing: the chariot evades and a random card is lost, the hand 1 smaller; with no evade it must accept). Dice: the side's Command (Game.commandNow), one more for the challenger; the most helmets wins; the loser's leader is lost (a banner) and his chariot retreats 2; a winning challenger may take the vacated hex; a tie does nothing.
- RH03/RH04: the Akkadian archers (LB, special=Akkadian_Archers) `RANGE:...=3` and `FIRE_PLUS1:special` (+1 ranged die). RH01/RH04/RH08: start holds on the walls/ramparts; scalable walls. RH01's map shows no ford, so the river is impassable throughout (ruling).
- HeuristicBot: accepts a duel only with the larger Command; makes the GC05 run. It does not seek MM19's escort objective (BotMatch shows MM19 as "stuck" for the bot as the Greeks).

## Films and the table: one look (Mark, 25 Nov 2026)
Mark: "as indeed most this video stuff is - it translates directly back in to the spec for the game and its animations,
and where generic - into core standards. see to it." Every visual and sound decision made for the battle films is the
game's own; BoardCanvas draws both, so most need nothing more. Where each stands (0.1.179):
- **At the table and in films (one drawing):** escape dice in the enemy unit's hex with the leader standing there; a
  leader escape's 2 s pause under a "Leader escape" legend before its dice (ESC_PAUSE, paintEscLegends); a leader lost
  on his check or in melee stays until the roll that took him has been read (leaderGhosts); figures face their way when
  moving, taking ground or breaking through; the leader's portrait medal on a standard in the figures view; the bow badge
  at the top right of the figures; the special unit shield (square, bronze, army colour, gold star): top right of the
  figures, top left of the front block with blocks; the First Strike card beside the action, clear of the units, the
  balloons and the dice, fading as its dice are thrown; units held outlined and blocks standing until their dice are read
  ("The board never runs ahead of the game").
- **Dice, at the table and in films (0.1.181; Mark, 26 Nov):** every roll lands beside the hex it concerns, never over
  either unit in the fight or under a balloon (diceSpot); a lost leader's casualty dice where he stood (lastSeen); a roll
  naming no hex beside the current fight, never at the board's centre.
- **Sounds, at the table too from 0.1.179:** a thud as each lost block falls (Sounds.at); an elimination is the low horn,
  not the crash (the films' option B, 24 Nov); melee clashes, chariot and cavalry impacts 8 dB down, elephants 10 dB
  (Sounds.trimDb, both); the escape's dice sound as they are thrown, after the legend.
- **Films only, by their nature:** the end (0.1.181): the summary over the dimmed battlefield, then the log and cards
  go and the credits roll up the strip below it (endStrip); the title card, story cards and intermissions (their headline names any fighting:
  manoeuvre, skirmishing, inconclusive melee, fighting; the battle's music fades in and out under them; a march while the
  arrows draw, snd_march.wav from tools/make_film_music.py), headlines over the battlefield, the larger dice, the
  cards-in-play strip (the First Strike card matches its size and sharpness in a film: BoardCanvas.fsCardH).
- **Answered (25 Nov):** live games offer the combat balloons as a Display option, off by default (0.1.180); the
  close-up camera stays an option of its own.
- **0.1.182 (Mark, 26 Nov 2026), table and films alike:**
  - Dust: 15% lighter, feathered to nothing at its edge, each puff drifting out and fading over the next hexes
    (BoardCanvas.paintDust, DUST_MS 1350).
  - First Strike: with balloons, the melee's balloon opens first and the card follows (fsAfterBalloon); the card goes
    as near the fight as it can without covering any of it: the units fighting, the balloons and their tails, the dice,
    and any other unit (balloonPlace with placeStrict/placeAvoid). The dice keep off the card. Just after the card is
    played the hex it strikes at (the attacker's) flashes three times in the target colour (FS_FLASH_MS 1200).
  - A card played is heard as one soft flip per card (log.plays and the Epic card lines, and First Strike before its
    own sound), 220 ms apart, at half a die roll's level (Sounds.trimDb −6 dB for Flip.wav); a draw is one flip.
- **0.1.183 (Mark, 26 Nov 2026), films:** a stretch left out that covers one turn has one heading for it and the turn
  the film picks up ("Turns 6–7: fighting", ui.film.segueHeadPair), and the log scroll opens with the headline and the
  banners on one line and the most telling line of the summary on the next (StoryReader.brief: the fighting and the
  fallen, else the banners won, else the moves); the card over the battlefield still tells the whole stretch. Turns are
  counted as the game log counts them: each player's turn is one, so the side that moves first has the odd turns.
- **0.1.197 (27 Nov 2026):** core v0.52.0; startDiscord sets c.moduleUrl = UeDiscordStatus.releasesPage("cca") (Get the module), findGameUrl left to core's FIND_A_GAME (the C&C Discord).
- **0.1.196 (Mark, 27 Nov 2026):** BoardCanvas.spotLeaders (leaders that are a showing roll's target, refreshed in
  paintCombatWindow / paintBoardDice; plus a LEADER_CHECK decision's subject) -> spotlit(l) -> paintSpotlight (radial
  gold glow 1.85 r, pulsing ring) under paintLeaderBadge's medal and the block in paintLeader. StatusBar: the flash
  digit (bigNum) is drawn after the slots, at 1 + 1.5 x grow (2.5x). Watermark colour (92,88,82).
  Frames.markAlpha: 1 over the opening (fading with the titles, or over the tour's last second), 0 in the battle
  parts and the end screens (no version in the credits either: Mark, 27 Nov 2026). Discord: CCAUEModule.startDiscord (core v0.51.0
  UeDiscordStatus; asset "cca", Boxes.forBattle/discordKey: own GMT box, Epic -> exp5, else the later box of the
  sides' block colours (gray/brown base, blue/tan exp1, green/red exp23, purple exp4, orange exp6); keys cca, cca1,
  cca2 (Exp 2 & 3 box), cca4, cca5, cca6; PNGs in /mnt/project-files/discord-art/). changed() after each action and
  each card shown. Core v0.49.0's ScreenLayouts is not adopted yet (CHANGES v0.49.0 steps still to do).
- **Side panels, standard boards only (0.1.214–0.1.216; Mark, 28–29 Nov 2026; core standards row "Battle film side
  panels", core #309):** GameFilm.layout() picks the side layout when the board is not Epic and the left gutter is at least
  230u wide (`-Dfilm.side=0` gives the old top bars). The left column: armyPanel (top army), battlePanel (battle name in gold
  and its date, then Boxes.of(scenario).cover()), armyPanel mirrored (bottom army: slots first, filling from the bottom row,
  then the count, then the army at the foot). Each panel: the army label, the army name (40u, fitted), "commander · player"
  (fairShare: each piece a fair share of the width, "…" past it; ellipsize), a gold border on turn, banner slots in two rows
  (sideSlots, which paintFlights targets). The card in play on the right (sideCardBox, paintSideCard); the strip full
  width. The board canvas is drawn BAND*scale taller than the battlefield area and shifted up (boardY, boardHpx), so the
  baseline bands and the players' scrolls on them fall outside the clip; flights, balloons and FilmTour.stops use boardY.
- **0.1.195 (Mark, 27 Nov 2026):** StatusBar draws the count as `vbShown` = have - pending (film flights still in the air;
  live heldBanners already taken off) and flashes it (`flashFrom`, FLASH_MS 1400: up to 3x, two gold pulses; a Swing
  timer repaints at the table, the film repaints every frame). GameFilm.noteBanners gives every banner won a flight
  (from the board's middle when no fallen unit). Sounds.varied/vary: melee +-12% rate, others +-8%, +-2.5 dB, melee
  start up to 60 ms in, 45% doubled (second take 80-260 ms behind, 35-55% level, capped at 1.1x the peak); table plays
  a varied WAV built on its own thread, films seed by (start, name). Toolbar Start Screen button removed. Watermark
  "cca-ue for Vassal <ver>" x1.5. FilmTour.stopSeconds = max(3 or 4 s, 0.5 + words / 3.5).
- **0.1.194 (Mark, 27 Nov 2026):** the battlefield tour (vassal/src/ccaue/ui/FilmTour.java; not the scenario browser's
  Tour): GameFilm.titles() computes the stops with the opening position's board (FilmTour.stops: each `rule:` line
  matched against the scenario's labels (water hexes by Board.placeName, named hills or woods flood-filled up to 12
  hexes), unit specials (stem, "Companions" -> "Companion") and leader names; the title is the capitalised phrase
  round the match; "Optional" rules only when optional rules are on, never in an Overview; stops with the same hexes
  merged; rules naming nothing are shown without hexes, except in an Overview, which keeps at most 4 located stops).
  FilmTour.play appends its frames after the title card (in 0.8 s, 3 s (Overview) or 4 s a stop with 0.4 s
  cross-fades, out 1 s). -Dtour=0 turns it off, -Dlevel=overview|extended|full sets its length (GameReport passes
  both; Make video passes extended/full). The intro music takes "|ext=ms" (GameFilm.decode): its body looped with
  0.5 s cross-fades before its 3 s closing fade. Title card style "V" (gold, 40) carries victoryLine (ui.film.target,
  targetSide, targetPair). Top bar: GamePanel.StatusBar keeps `dim` (the off-turn gradient, no gold edge, 30 px icon)
  but draws everything else at full size; the split is always 50/50.
- **0.1.193 (Mark, 27 Nov 2026):** seatsOf reads GameFilm.SEATS in a film (the log's CCAUEP seat record, then Vassal's
  player lines), so paintSeatScrolls runs in films too; paintScope puts the card band below the name band
  (max(BAND*scale, 24)) when the army has named seats.
- **0.1.192 (Mark, 27 Nov 2026):** figures order: turns ("Turns: A n, B m", "n turns each" when equal), orders used,
  bonus dice, First Strike (TOP army first), dice | luckiest, hits, objectives, blocks | leaders. firstStrikes returns
  {played, blocks taken, banners, effective, destroyed, pushed back}: effective = log.firstStrikeStops (destroyed when a
  log.eliminated of that piece came since the First Strike began, else pushed back), or blocks taken and no roll by a
  non-leader of the striker's side between the attacker's roll and the combat's end (the attacker side's next roll, the
  next log.firstStrike or log.turn): weakened (counted, not shown). Line: "<army> First Strikes (P): N attacks averted, N blocks taken, a banner
  won" ("<army> First Strike: attack averted, ..." for one), zero parts left out; averted = destroyed + pushed back.
  Blocks taken follow each piece's blocks through log.loses / log.rallied / log.eliminated (not the roll's hits).
- **0.1.192 retreat order (Mark, 27 Nov 2026; core "A retreat never shows before its attack", core #291):** quietRun
  notes each attack whose target left its hex (pushed(): pushedBy id -> attack mark index); its segue move (and a leader
  moving to the same hex) gets s[7] = that index. BoardCanvas.slide(): moves without s[7] slide from SEGUE_LEAD, the
  others from pushAt(nMoves,k) = attackAt+450, after the attack arrow and legend. firstMoves() counts only the first.
  BONUS_ATTACK is drawn as an attack by the last attacker (lastAtk); ADVANCE marks that attacker with its attack (taking
  ground waits for its attack). Checked on the Issus film, Macedonian turn 2 (Nabarzane's evade at ~1:06).
- **0.1.191 (Mark, 27 Nov 2026):** river names white, no halo (RIVER_WHITE); paintLabels first collects the river names'
  boxes (grown by 0.5 R / 0.7 R) and draws any other name that would meet one above its hex (baseline y - 0.92 R + ascent).
- **0.1.190 (Mark, 27 Nov 2026):** paintLabels draws each place name at LABEL_UNDER (0.3) alpha when its box (rotated for a
  river) overlaps a unit's or leader's hex square of 1.2 R (underFigures). Issus label "Mediterranean".
- **0.1.189 (Mark, 27 Nov 2026):** BoardCanvas.paintLabels: font R*PLACE_FONT (0.36, 27 px at R 75; was 14 px), labels
  clamped inside the board's width; a label on a river hex (RIVER/FORDABLE_RIVER) is drawn on the hex centre, rotated to
  the main axis of the river hexes within two steps (riverLine, kept upright). Film turns line: "N turns (M for side)"
  when the sides differ, "N turns each" only when equal.
- **0.1.188 (Mark, 26 Nov 2026):**
  - End figures (GameFilm.stats, also the report's and, in part, GameStats "Orders and cards"): order and lines as in the
    changelog. Orders used ("useful orders" until Mark renamed them, 26 Nov 2026) come from the engine's recording Game.ordersGiven/ordersUsed (ordersTally at turnStart and
    secondCardPhase: units with ordered set, used if moved, battled or fired; ordersNow adds the turn standing). Bonus
    dice from cards: "+n <Card>" parts of log.diceWhy, by the preceding log.roll's side (cardBonusDice). First Strike:
    firstStrikes reads log.firstStrike to the attacker's own roll: the striker's first roll's hits, its log.banner lines,
    log.firstStrikeStops. Objectives: banners less those for eliminations (objectiveBanners, ELIM_BANNERS). Luckiest:
    (hits - expected) / expected per side, the difference in points. Leader checks (roll.leaderCheck) are left out of
    the film's dice and hits; GameStats keeps its own luck row (GameFigures, which results use) unchanged.
  - Layout: "P" rows are two halves split on a tab, each half aligned on its first colon across the group (drawPairs);
    blocks | leaders lost, dice rolled | luckiest. Banners are left to the result line. Turns: sideTurns per side, plus
    one for the side moving when the game ended (g.turn() counts both sides' turns).
  - Epic Field General's Initiative die (GameFigures.initiative): a sword or flag is the OTHER side's hit, 2 of 6 faces
    expected, in the film, GameFigures.luck (results, report) and GameStats (row "Enemy Initiative dice"); not in dice
    rolled. A unit ordered on the die is in orders used (Epic sets p.ordered), never luck.
  - The result part (mode 1) fades in over 1.7 s (FPS*17/10) and runs a second longer.
  - Frames.markScale 1.5 on the end parts (titles mode >= 1).
- **0.1.187 (Mark, 26 Nov 2026):**
  - Film watermark (core #286): GameFilm.watermark stamps "cca-ue <version> for Vassal" in every frame (Frames.put), bottom right,
    in the cards' bottom pad (opaque grey, h/115 px). Core standards row "A film carries its module and version".
  - Segue moves: marks carry the piece id (s[6]; kind 3 = a leader going with its unit, no arrow). BoardCanvas.movingAt
    returns segueAtNow(id) during a film segue, so every moved piece is drawn from its old hex sliding to its new one in
    one move (SEGUE_LEAD 300 ms, SEGUE_MOVE 1100 ms, eased), each arrow's head just behind it; crosses and quiet-run
    attacks follow (attackAt, segueMs use the same constants). The march sound still plays under it.
- **0.1.186 (Mark, 26 Nov 2026; PR #313):**
  - Balloons are painted in two passes (paintBalloon's B_TAIL then B_BODY), so a body covers the other balloon's stem.
  - Escape legends: never in a balloon's scene (inBalloon); balloonPlace avoids their boxes (escLegend), and
    paintBalloonLayer draws them over the balloons.
  - combatHeld keeps the attack's highlights while a balloon is up (safety cap doubled then).
  - Sounds.firstStrikeLead = fsAfterBalloon: the First Strike flip and call wait for the card. Mark then asked for
    double the wait (fsAfterBalloon = 2 × (B_IN + 150), about 1.2 s) with the red hex outline flashing twice at 0.6 s
    (fsFlashAt, FS_FLASH_LEAD; fsShow[9]), before the card: the flash is a warning, "like the opponent in a real game
    saying 'hold on!'" (Mark).
- **0.1.184 (Mark, 26 Nov 2026):**
  - Films: a quiet stretch of two turns or fewer is no longer left out behind a story card that takes longer to read
    than the turns took to play. It plays through a turn at a time (GameFilm.quietRun): the moves as arrows, each attack
    as a dashed arrow with its result at the target ("miss", "1 hit", "2 hits, falls back", "eliminated";
    BoardCanvas.paintAttackMark), losses as crosses and banners flying, under the headline "Persian turn 3: skirmishing";
    the scroll gets that headline and the turn's most telling line. Then the action it was kept for plays in full.
    Longer stretches keep the story card.
  - Late balloons: an Overview stretch could start between an attack and its dice (its lead of three steps), so the
    balloon only opened with the dice; GameFilm.fromTheAttack moves such a start back to the attack, and a bonus Close
    Combat (BONUS_ATTACK) now opens its balloon as it is declared too (preZoom). At the table and in films a balloon
    also stays open while the defender answers (battleOpen counts a balloon as well as the close-up).
  - Turns are named as players and the scenario books name them (TurnRef): each side counts its own, its first is its
    opening turn ("the Macedonian opening turn", "Persian turn 3"); both sides' turns of one number together are "turn
    2" ("the opening turns"), and a side's turn with the other's next one is "Persian turn 2 and the Macedonian
    response" (Mark: concise, never like a score line). Films, reports, the story, game statistics and the game log's
    turn bars ("Persian — opening turn"); the game's running count and the log's references (t1.4.24) are unchanged.

## Tilted view: upright things drawn in several calls (0.1.198)
In the tilted view, each upright call through core `ProjectingGraphics` stands at its own centre, so the parts of one
thing drifted apart (a grey line across landed cards: the side strip drawn larger and lower than the card; Mark,
27 Nov 2026). Draw such a thing through `ug.anchored(<its centre>)` (core v0.53.0); `CardLanding.stand()` does this
for the landed card and its hint.

## Leaders: named or not, and lit themselves (0.1.199)
`Piece.named()`: a leader with the default leader name (`*_Leader`: Eastern_Leader, Roman_Leader…) is unnamed and
gets no label (0.1.200: titles such as Legatus or Pontic_General keep theirs) on the battlefield (Mark, 27 Nov 2026); the log keeps the stand-in. Film tour stops that name a leader
light `BoardCanvas.leaderMark()` (a circle round his badge or block), never his hex (Mark, 27 Nov 2026).

## The game's name: colon only in titles (0.1.201)
"Commands & Colors: Ancients" (with the colon) only in one-line titles and product names (window titles, menus, box
names, credits); inside a sentence "Commands & Colors Ancients" (`GameFilm.GAME_PROSE`; Mark, 27 Nov 2026). Core
standard "The game's name in a sentence".

## Films at 1440p (0.1.202)
GameFilm's default frame is 2560x1440 (-Dw/-Dh still override; every size scales from h/1080), x264 crf 21; the
film JVMs run with -Xmx2500m (part workers 2000m). Mark, 27 Nov 2026: "render in 1440p ... given the amount of fine
detail in the video". Core standard "Films at 1440p".

## Import a v4.3 game log (0.1.203)
Mark, 27 Nov 2026: "CCA module needs to be able to import a CCA log file and send it straight to video, as well as
ability to save the end result as a native CCA-ue vsav" ("CCA v4.3 logfile").
- `ccaue.legacy.V4Log` reads a v4.3 log without that module (core `SavedGame`/`Traits`/`LegacyPiece`): the start
  position, then each logged step's events (moves, state changes, adds, removes, chat; compound steps flattened).
  Hexes from the v4 grids (standard OffsetGrid(109,175,132.5,141,116), Epic (111,177,132.5,299,116.5)); off-board is null.
- `ccaue.legacy.V4Replay` is the director: it reads the turns from the chat ("Turn N", "plays", "rolls N dice",
  "evades", draws), the attacker and target markers (MarkerLevel 2/1), the ordered marks and each piece's timeline,
  then plays a UE game that answers each decision as the log did (orders, nearest legal hex for moves, attacks scored
  by markers and dice count, the log's dice fed through `Game.steerDie`, the deal and draws through `Game.steerCard`;
  both recorded in the action, so the save replays without steering). After each turn `sync` puts the battlefield
  back as the log had it with v4-tagged OVERRIDE steps (PLACE, BLOCKS, REMOVE, BACK, BANNERS; SWAPC for a card the
  hand did not hold, minVersion 0.1.203). The scenario: the Scenario piece's code, else the best set-up fit (≥ 0.6).
- `ccaue.vassal.V4Import` writes the native save (begin_save, CCAUEV, CCAUET, CCAUES, CCAUEP, end_save: what
  getRestoreCommand holds) beside the log as "<log> (UE).vsav" (.new then moved); Tools › Import a v4.3 game log… runs
  it off the Swing thread, then Make the video (report() with a preset: the look and music questions only) or Open.
  Headless: `java ccaue.vassal.V4Import <log> [<out.vsav>]`.
- Check: `harness/ccaue/vassal/V4ImportCheck.java [logs…]` (card names, steered deal, SWAPC, the save read back, and
  any logs given replayed whole). Other players' logs are never committed; the two Raphia league logs used are in
  /mnt/project-files/cca-dashboard/logs-2026-11/.
- Possibly core: the v4 log reader and the replay director's shape (seeding candidate "Legacy log import as a replay").
- 0.1.204 (Mark, 28 Nov 2026: the "rule slips" were mostly the import): ORDER passes (rolled as attacker, then marked,
  then moved before the first roll, then moved in the turn but not by a retreat), Leadership leader first, MOVE in the
  log's order (`firstMove`), `unitOf` (a marked leader is his unit), fresh markers (`Roll.freshAttacker/freshTarget`:
  a marker not put on again since the side's last roll counts less), RAMPAGE_ORDER from the log's rolls, card dice
  (`Roll.card`) for I Am Spartacus and Rally, evades between the previous roll and the attack's roll, bonus close
  combat from the next unused roll. Diagnostics: `-Dv4.why=true` (why a roll or move found no match) and
  `-Dv4.trace=TOP3` (every decision of that turn). Left: the dice stream mixes both sides' rolls in log order, so an
  attack the engine resolves differently (a battle back v4 did not have) takes the next roll's faces; Counter Attack
  copies of Darken the Sky order every missile unit, which the ordering passes do not read yet.
- 0.1.205 (Mark, 28 Nov 2026: "players make mistakes, just nothing like that many"): the dice of a First Strike
  (`passiveRoll`: the other side's roll before the attack's) and of an attack whose target answered first
  (`attackDice`, before RESPOND) are the log's, not random; `Roll.leaderCheck` (the roll after "Leader Casualty
  Check") is kept out of the combat's stream and taken by LEADER_CHECK with as many dice; IGNORE_FLAGS counts a flag as
  the unit's retreat hexes (`Game.retreatHexes`; light cavalry 4 a flag, 2 when evading or stopped by a lone leader:
  Mark, 28 Nov 2026); a unit marked but neither moved nor rolled is ordered last; a leader who went with his unit is
  not ordered (I Am Spartacus); `Roll.damaged` (the "damages <unit>" line after a roll) picks the target of a roll with
  no target marker (Rampage, bonus close combat, attack); an undone card play ("UNDO: * … plays") is forgotten;
  `lateActions()`: a player's attack made after he ended his turn counts in his turn; the other side's draws (a First
  Strike's) are steered too (`Turn.allDraws`). Engine: an elephant stops re-rolling swords once its target is sure to be
  destroyed (as v4; the result is the same). The two Raphia logs: 4 and 2 corrections (were 34 and 42 in 0.1.203); left in
  Raphia 1: a heavy cavalry that kept its place after its leader fell (likely the players') and an auxilia's retreat.
- 0.1.206 (Mark's Raphia film review, 28 Nov 2026): `bannerImage` takes the first art set of a two-set army
  ("est+spa" -> Eastern); `GameFilm.wrapLines` (headlines shrink to 0.8 then wrap; core rule "wrap, never truncate");
  `paintCards` keeps 3% of the height free on the right (room for Counter-Attack). First Strike: `paintFirstStrike`
  finds the defender's hex through `lastPos`/`lastSeen` when it has gone by the step's end. Rampage and a blocked
  elephant retreat: `roll.rampage` carries the elephant as its second argument, and `ElephantRetreat.blocked` shows each
  unit or leader in the path as a roll without dice (`roll.trampled`, display only, result = blocks lost);
  `CombatAnim.of` makes either a melee charge from the elephant (`light`: 40% of a melee's dust), so the balloon, dice
  and losses follow the usual sequence; `Sounds.battleSound` gives it the elephant charge. CCA only (the balloon is on
  hold as core; elephants are CCA's). Rules check: "a blocked elephant retreat shows each unit in its path".
- 0.1.208 (Mark, 28 Nov 2026): `GameFilm.pace()` (`-Dpace=slow|medium|fast`, 1.5/1.2/1.0 of the 0.1.207 holds; the
  report and video dialogs remember it as `pace`). `Game.Roll.again` (display and figures only): the index of an
  elephant's swords rolled again; `BoardCanvas.firstEnd/throwDelay` throw them after the first dice settle, on a row of
  their own with the `ui.board.swordAgain/swordsAgain` label. `BoardCanvas.rampagePhase`: rolls from the first
  `roll.rampage`/`roll.trampled` on are a phase after the attack's (dice cleared via `rampDiceFrom`, the attack's balloon
  closed, `balloonRing` on the elephant and its neighbours, `combatHold` = elephant + each target in turn, each roll's
  charge, dice and losses one after another; a later step of the same Rampage keeps the balloon). `V4Replay.rampageGuess`
  for unmarked Rampage rolls. `GameFilm.elephantLine` + `drawIconLine` (style "E": the side's `fig_<art>` left of the
  line); the end summary leaves 36 px (at 1080) above the credits strip.
- 0.1.224, **CCA standard: an elephant's Rampage and blocked retreat** (Mark, 29 Nov 2026; CCA only, elephants are
  not in the other games; live game and films alike): each Rampage roll's dice leave the board as the elephant charges at
  the next one (`rampagePhase` sets `rampDiceFrom` at each roll); a blocked retreat is announced over the elephant
  (`ui.balloon.blockedHead` + the `log.elephantBlocked` text, an `escLegends` entry with its own words in `x[6]`),
  read for `BLOCKED_READ` (1.8 s), then the elephant tramples each unit in its path and only then do their blocks fall
  (`lossTimes` takes a `roll.trampled` roll's hits from its result). The film's story names what each Rampage roll and
  the blocked retreat cost (`ui.story.rampageHit`, `ui.story.elBlocked`, headline `ui.story.head.elBlocked`).

## CDG SOLO SYSTEM IN EPIC (0.1.215, 29 Nov 2026)
Mark (29 Nov 2026): add CDG solo to CCA Epic. Source: CDG Solo System Pack 2 playsheet "Commands & Colors: Epic Ancients II" (Luc Boyer, Ken Kuhn), pages 1-2 of `CDG_Solo_System_Pack2_Playsheets.pdf` (project files `ccn-howto/cdg-solo-pack2/`). Game option `SOLO:CDG` on an Epic board (the browser's Solo cards box is now on for Epic; Power of Three is greyed there and plays open hands). Engine: `Solo` (Epic section), hooks in `Epic.playDecision`, `acceptPlay`, `plays` (Inspired), `endTurnDraw`.
- Setup as the standard CDG display; Max Hand Size marker = the side's Command (no other use); the variable hand size table for the difference.
- Card phase (cards first, EPIC_SEQ): the first card's Fate Die is rolled at once (rerolls, Tactic turn-ups and the five-face-up forced draw as standard, "playable" meaning an Epic play exists now). After a Field Command card the side may roll the Fate Die for another card (EPIC_PLAY option FATE, Action ROLL) or be Done; having rolled it may still be Done. A card the Fate result allows must be in `decision.cards`. Up to three Field Commands, one per section, or one Army Command card, as the Epic rules.
- Our readings (not spelt out on the playsheet, open to Mark): each further card has its own Fate Die roll (the CCN Epic/GB playsheet's "roll the Fate Die again"); Lowest order-count counts only cards with an Epic play now, a troop card at its best play (Army: up to the Command; Field: 3 of the type in one free section); the Random Card Selection Chart is for random card losses, so a random card loss in Epic CDG lowers the Max Hand Size marker as a named leader lost does (XRules.discard).
- Inspired Field General play: the allowed card plus a second face-up copy anywhere on the display; both slots refilled.
- Army Command = the Max Hand Size marker (`solo.level`), shown on the bar (`armyCommand`).
- Order One Unit (or a Counter Attack copying one): no draw three, keep two; its slot is refilled face up.
- End of turn: no Epic draws; every slot played from is refilled face down, First Strike slots too; I Am Spartacus reshuffles as the standard CDG one; a side that played exactly one card turns up one face-down card of its choice (SOLO_FLIP with `endFlip`, then the turn passes).
- Field General's Initiative, Counter Attack (the player picks the card to copy) and First Strike (face up only) are unchanged.
- UI: no staging of several cards in solo (`GamePanel.staging`); the prompt shows the Fate result; button "Roll the Fate Die for another card".
- Tests: ScriptedRules `epicCdg` (32 checks); Soak of all 49 Epic scenarios with SOLO:CDG (4 games each).


## Live play against a v4.3 player (Dec 2026)
Mark, 21 Dec 2026: "kick it off for CCAUE / CCA v4.3 integration" (the CCA side of CCN's v4 bridge; core `ccue.legacy` from v0.110.0).
- Join › **Legacy (v4.3)…** (`LegacyRooms`): the v4.3 rooms on the server (`V4RoomList`, module name "Commands & Colors Ancients"), Play in this room (the seat: Player 1 = top army, Player 2 = bottom), Host a v4.3 game (battles with a `<code>.vsav` set-up in v4.3's New Game menu, Epic left out). The v4.3 module comes from Vassal's module library, else asked for once (`ccaue/v4room` pref).
- The hidden v4.3 player (`V4Room`, launched by core `V4Child` with the silent sound stand-ins `ccaue/vassal/hush/*.bin`, built from `vassal/hush`, a copy of core's) sits at the UE player's seat; `V4Bridge` does the UE player's steps in v4.3 (`V4Play` bridge mode) and reads the room's log as it grows (`V4Replay.live`), sending UE "preview", "state" and "act" lines.
- Boardgame pace: each player moves their own pieces, rolls their own dice, takes their own hits, ends their own turn; nothing assumed for the v4.3 player. A UE stand against the v4.3 player's attack is not made in UE: it comes back from the room with the v4.3 dice. The v4.3 player's reaction to a UE attack: 8 s, then the attack goes on (the UE dice rolled in v4.3); no battle back after 15 s quiet (said in v4.3's chat). A unit holding under flags is said in the chat ("… holds, ignoring 1 flag"), which is how the reader knows.
- First Strike against a v4.3 attacker (0.1.315; Mark, 22 Dec 2026: "fix the FS and undo first"): UE sends the answer only (as a stand); the hidden player plays the card in v4.3 and rolls its dice there (`V4Bridge.firstStrike`, dice from a copy of its game). The reader (`V4Replay.fromQueue`) takes UE's roll first, then the attack's: the v4.3 roll already made (`lastAttack`) or the attacker's next one; held in `fsHeld` while the attacker's flags are settled, and set aside (stray, noted) if the attacker did not stay. An attack marked with no roll yet is read from its markers (`Turn.pendAttacker/pendTarget`), so a v4.3 player who waits gets the answer first. In the open turn a step that would need dice the log does not have yet waits for them (`needsDice`): the reader never makes up the v4.3 player's dice.
- Back (0.1.315): UE's own rule (core `Undo.refusal`) decides; the module sends "UNDO n" and the hidden player undoes its own v4.3 commands of that step, last first (`OwnLogger.undoTo`; not Vassal's Undo, which takes back the last command logged, maybe the other player's), drops the step from the reader's queue and says so in the room's chat. Too late once the v4.3 game has gone on: UE gets the room's game again. No Redo in v4.3 games.
- Tests: `harness/ccaue/vassal/LiveReadCheck` (cut logs), `tools/v43-bridge-test.sh <v4.3 vmod> [UE vmod]` (private server; the real module through `BridgeUe`, or two hidden players).
