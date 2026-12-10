# AI opponent (CCA)

The design for all four UE games is in cc-ue-core `docs/ai-opponent.md`. The framework is core's `ccue.ai` (v0.3.0); this file covers what is CCA's own.

## First level: `ccaue.engine.HeuristicBot`
- **What it is.** A heuristic player for the standard two-player game, implementing `ccue.ai.Bot<Game, Action>`. It answers every decision kind and explains each choice (`reason()`). It sees only its own hand.
- **What it does at each decision:**

  | Decision | How it chooses |
  |---|---|
  | **Cards** | By what the card could order: units in the named sections, troop types up to the Command count, a leader's group, the Tactic's effect (Clash of Shields for units in contact, Darken the Sky for missile units, Rally for lost blocks, Counter Attack as the mirrored last card). First Strike is kept for the reaction. |
  | **Orders** | The units with the most potential (the best strike reachable this turn, or a weak unit's escape). |
  | **Moves** | Each hex's best strike, less what the enemy could put on the unit there, plus support and ground gained. A unit moved beyond its battle allowance does not count its strike. |
  | **Battles** | Expected hits (capped at the blocks) plus the chance of a banner, less the battle back. Close Combat against a unit that may evade is worth less. |
  | **Defender** | First Strike when its battle back would hurt first; evasion when standing would cost clearly more than evading (light units evade). |
  | **Other choices** | All flags ignored that may be. Retreats and evasions to the safest step, near friends. Leaders go onto friendly units. Momentum Advances and bonus Close Combats only when they gain. Rally picks the unit with most blocks lost. |
- **Dice and hits.** Dice counts come from the engine itself (`Combat.Strike.dice`, with the unit placed on the hex being judged). Hit chances come from the die: the target's colour; swords in Close Combat for units that hit on them, less what the target ignores; helmets with a leader attached or beside.
- **Epic** (two-player: the bot holds a whole side, Overall Commander and Field Generals together) has a first level, written by the CCA thread at Mark's request (13 Nov 2026) for the bot thread to take on: `epicPlay` scores each way to play each card by what it could order in its sections (`playScore`), takes an Army play when it beats the best set of Field plays in separate sections, and adds Field plays while one is worth 0.6 or more; `epicInitiative` always rolls and picks the unit by potential (order), least to lose (retreat) or most blocks for least potential (loss); `epicKeep` keeps the card worth most. Orders never widen a card by accident (the spans are chosen when it is played) and use every die when the dice rule says so; Retire and Reform units move first. `BotMatch -Depic=true` includes the Epic scenarios.
- **The solo card systems** (`g.solo`) get a random legal answer for now, with an empty reason.
- **Settings.** The weights are system properties: `-Dai.danger=0.6 -Dai.support=0.15 -Dai.closer=0.08 -Dai.banner=2.5 -Dai.back=0.9 -Dai.minAttack=-0.3 -Dai.urge=0.03 -Dai.urgeFrom=8`.

## Adapter: `ccaue.engine.AiRules`
`ccue.ai.Rules<Game, Action>`: the decision in hand, apply, history, the random player, and the replay check.

## Measuring: `ccaue.engine.BotMatch` (engine/test)
```
java -cp <classes> ccaue.engine.BotMatch [games per scenario and side] [--scen all|001,002...] [--vs random|<Bot class>] [--opts A,B]
```
Core's `ccue.ai.Match` plays the games. The bot sits on each side in turn, in every ready standard-board scenario. Every game must end and replay identically. The run reports random fallbacks by decision and the bot's choices by kind.

`HeuristicBotV1` (engine/test) is the frozen yardstick: a change to the bot should beat it clearly over both sides. Two identical bots win 50%.

**First results (6 Nov 2026), one game per scenario and side against random:**
- 233 ready scenarios, 466 games: the bot won 465 and 1 had no winner.
- 0 stuck, 0 failed, 0 replay differences; 0 random fallbacks in 90,497 choices.
- Median 20 turns per side; 426 s.

**Tuning (6 Nov 2026),** 20 games against the yardstick on scenarios 001–010 (both sides):

| Setting | Bot won | Turns per side |
|---|---|---|
| Default | 45% (two identical bots: noise around 50%) | 24 |
| `-Dai.danger=0.35 -Dai.closer=0.15` (less fear, more pull forward) | 40% | 19 |
| `-Dai.minAttack=-0.8 -Dai.back=0.6` (bolder attacks) | 40% | 28 |

No setting beats the default, and the yardstick ignores these properties.

**Against the players** (tournament logs: 1,720 standard games from the article pages and the forum round threads, modules v3.2 to v4.3; v3 logs give only cards, dice and turns):

| Habit | Players | Bot (bot against bot, 001–040) |
|---|---|---|
| Turns per side (median) | 9 | 24 (20 with urgency) |
| Targets at 4 blocks | 49% | 30% |
| Targets at 1 or 2 blocks | 25% | 38% |
| Light units evading a sure Close Combat (attacker without missiles) | 21% | 48% |
| First Strike per 100 sure Close Combats | 5.4 | 9.1 |
| Mounted attacks on foot | 56% | 65% |

- **Evasion and First Strike like the players** (evade only when standing costs at least a block more; First Strike only for 1.3 hits or a 30% banner): the bot won 35% of 60 games against the yardstick. It is weaker, so this was not kept.
- **Urgency** (kept): after its 8th turn the bot's pull toward the enemy grows by `ai.urge` 0.03 a turn (`-Dai.urge`, `-Dai.urgeFrom`). It won 50% of 60 games against the yardstick, the median fell from 24 to 20 turns a side, and nothing got stuck. Without it, two cautious bots once faced each other for 3,000 turns in 002 Crimissos River. Stronger settings (0.06 from turn 6: 48%; 0.1 from turn 5: 40%) were no better.
- **Against random, with urgency:** 465 of 466 won in 233 scenarios; 0 stuck; 0 fallbacks; median 18 turns a side.

The rest of the players' pace is left to the look-ahead, as in CCN.

## Tried after the Yukibot games (8 Dec 2026, not kept)
Varrobot v Yukibot on Akragas ended 5-5. Three habits from those games were tried against main's bot (paired games, every ready scenario):
- **Keeping strong cards** (a card's usual worth, the mean `cardScore` over every hand in 3,594 games, subtracted when choosing what to play, at 0.3 / 0.6 / 1.0): 51%, 50%, 51% of 2,396 games each; Akragas 50% of 400.
- **No order for a unit that would only stand** (its base worth is what its best move gains, up to 0.1, instead of a flat 0.1): ordered units that neither moved nor fought fell from 20.0% to 17.2%, strength 50% of 1,198; Akragas 51% of 400.
- Both together: 47% on Akragas (400 games), 50% Epic (1,296), 50% standard.
None is stronger, so none was kept. Long-odds Light Troops shots cost nothing in Close Combat terms (no battle back); they come from the card choice, which the first item covers. As in November, weight changes land at 50% in mirror games: the gains need look-ahead (Next, 2).

## Scenario objectives (9 Dec 2026, kept)
Yukibot took Ilerda's banner hillock by turn 2 in every game as Pompeian; Varrobot ignored hold: and campraid: rules. `objective()` adds to a hex's value its held-objective banners (own side 1 per banner, denying the enemy's 0.8) and 0.6 for an enemy camp hex a camp raid needs, times `ai.hold` (1.0). Paired against the old bot: 309 Ilerda 56% of 600 (BETTER), the 65 objective scenarios 52% of 1,300 (0.5: 51%, 2.0: 50%; Ilerda at 2.0: 46%), all scenarios 49% of 2,396.

## Closing in and ganging up (9 Dec 2026, not kept)
From the Yukibot Ilerda logs (Yukibot: 9 Close Combats a game to Varrobot's 5-6; 9-14% of its attacks on a target already hit that turn). Paired against 0.1.301, every scenario, 1,198 games each: danger discounted when the unit strikes first (`ai.strike` 0.3: 48%, 0.6: 48%); a bonus for a target another ordered unit can also hit or that is already weakened (`ai.focus` 0.3: 50%, 0.7: 49%). Mirror games don't reward Yukibot's style; the yardstick for these is Yukibot itself.

## Turn planner: `ccaue.engine.TurnPlanner` (0.1.302, the Standard level)
From the Fable review of 9 Dec 2026 ("Find why Varrobot loses to Yukibot"): the bot never planned a turn as a whole. Its card score, unit potential, hex value and attack value disagreed, so it ordered units for attacks the move step then refused; weight changes alone stay at 50% in mirror games (above).
- **What it does.** At each card choice of the standard game it plays every card in hand, in each of three stances, out on private copies (`GameCopy`, about 1 ms each): its own turn, the enemy's reply and its own next turn, 6 times with different dice and with the enemy hand and deck dealt again from the cards it has not seen (no peeking). Each end position scores banners x4 plus blocks, less 0.08 a hex for heavy units far from the enemy; a finished game scores ±1000. It plays the card and stance with the best mean, and the rest of the turn is `HeuristicBot` in that stance.
- **Stances** (`HeuristicBot.stance`): 0 the plain bot; 1 assault (danger 0.25, back 0.6, closer 0.25, minAttack -1, legions with pila close in, `W_FOCUS` 0.6: a close combat counts the chance friends still to fight finish the target); 2 advance together (danger 0.35, closer 0.3, support 0.3, pila close in). The enemy in a rollout plays stance 1. The weights are now per bot, with the plain bot's defaults unchanged.
- **Where.** Standard two-player games only; Epic, the solo card systems and card choices with options keep `HeuristicBot`. The computer seat calls it off the display thread; the rollouts run on up to 3 threads (cores - 1, at most 4), about 0.75 s of one core per card choice.
- **Replays.** All randomness comes from the Random the seat gives it, each rollout with its own seed: the same answers on one thread or four (`PlannerReplay`, run with `-Dai.plan.threads=1` and `=4`).
- **Why not core's `Lookahead`.** Its rollout policy is chosen per side; here the stance is part of the candidate. A core extension (a rollout policy per candidate) is a seeding candidate.
- **Settings.** `-Dai.plan.samples=6 -Dai.plan.plies=3 -Dai.plan.threads=N -Dai.plan.off=true` (the plain bot).
- **Measured.** `PlannerMatch <code> <games a side>` plays it paired against the frozen 0.1.301 bot (`HeuristicBot0301`). Results: below.

## Next
1. **Learn more from tournament games:** targets (players attack full units far more), and fit the evaluation to the players' choices.
2. **Look-ahead beyond the card:** the turn planner (above) chooses the card and the turn's stance. `GameCopy` makes the copies it needs; core's `ccue.ai.Lookahead` could take the per-unit choices too once it lets the candidate choose the rollout policy.
3. **Epic and the solo card systems.**
