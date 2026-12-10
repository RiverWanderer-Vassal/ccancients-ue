# Responsiveness benchmark (CCA)
Design and results: cc-ue-core `docs/responsiveness.md`. It replays Mark's 8-player Epic Issus game of 21 Nov 2026 (log dcf127) through real VASSAL clients.
```
tools/dev_build.sh
tools/bench/run.sh quick <CCAncientsUltimate.vmod> /tmp/bench-quick     # 3 clients, steps 400-600, about 6 minutes
python3 ../cc-ue-core/tools/bench/compare.py tools/bench/baselines/quick-0.1.144.json /tmp/bench-quick/result.json
tools/bench/run.sh full  <vmod> /tmp/bench-full                          # 9 clients, the whole game, about 35 minutes
```
- Run **quick** on a change to `act`, the legality check, replays, LOS, undo, seats or sync. Run **full** on each new VASSAL release (against `full9-*.json`).
- The vmod supplies the art (GMT art is never committed). Its classes are overridden by `build/mod`.
- Baselines were made on a 4-core Linux cloud machine with VASSAL 3.8.1. `full9`/`full3` are 9 and 3 clients over the whole game, on 0.1.115 (as played) and 0.1.144. Compare only runs in the same mode on the same kind of machine.
- A new plan from another log: `java -cp build/mod:<VASSAL lib>/*:<classes of BenchPlan> ccaue.perf.BenchPlan <log.vlog> <log.times> <plan.tsv>`.
