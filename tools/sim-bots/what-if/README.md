# What-if runs

Each `*.args` file is one experiment: the arguments to `:tools:sim-bots:run` (`world …`, see `WorldCommand.USAGE`).
Push a branch named `sim/<anything>` and the *What-if sweeps* workflow runs every file as its own job, in parallel,
and uploads `what-if-<file>` artifacts (the report text plus `build/sim/`). Nothing here changes a default:
`--set` and `--sweep` only apply to that run. A sweep writes `build/sim/<scenario>/sweep.csv`, one row per value.

Batch 1 (sprint 3 findings): money sinks (01–03, 08), town growth speed (04), the butcher's first season (05–06),
worker pay (07), and a baseline (09) to compare the sinks package against.
