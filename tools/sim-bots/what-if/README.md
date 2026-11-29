# What-if runs

Each `*.args` file in this folder is one experiment: the arguments to `:tools:sim-bots:run` (`world …`, see
`WorldCommand.USAGE`). A value that is JSON (a map like `villageDemand`) goes in an `--overrides <file>.json` next to
the args (paths are relative to `tools/sim-bots/`), because Gradle's `--args` drops the quotes.

Push a branch named `sim/<anything>` and the *What-if sweeps* workflow (`.github/workflows/what-if.yml`) runs every
args file as its own job, in parallel, fails a job whose run fails, and commits each experiment's report and CSVs to
`sim-results/<anything>/<experiment>/` on the same branch. A sweep writes `sweep.csv`, one row per value.

Nothing here changes a default: `--set`, `--overrides` and `--sweep` only apply to that run. A result worth keeping
becomes a design doc decision and a ticket. On `develop` this folder holds no experiments.

Past rounds: `sim/what-if-1` (money sinks, growth speed, butcher and worker costs) and `sim/what-if-2` (starter
permit, savings interest, NPC demand, stall cap, crop yield, rule packages). Their findings are in the design doc,
"Simulator findings, round 2" (Design Review E1).
