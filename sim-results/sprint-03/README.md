# Sprint 3 findings run (CTL-314)

Every scenario in `tools/sim-bots/scenarios/` on the final engine of sprint 3, 5 years × 5 seeds (560 days: a year is
4 seasons of 28 days), plus `solo-8y` at its own 8 years (896 days). Advisory: no check fails CI.

- **Engine:** commit `f171035` (develop with CTL-313 merged, PR #57). This branch adds only the `solo-8y` scenario
  file and the main-branch CI job; no engine or brain code changed.
- **Commands** (from `tools/sim-bots/`, after `./gradlew :tools:sim-bots:installDist`):
  - `build/install/sim-bots/bin/sim-bots world <every scenario but solo-8y> --years 5 --seeds 5`
  - `build/install/sim-bots/bin/sim-bots world solo-8y`
- **Run time:** 37 s for the 15 five-year scenarios and 3 s for solo-8y, on an Apple-silicon Mac.
- **Reproducible:** a second run from the same commit gave byte-identical CSVs (all 64 files) and identical checks
  tables (timing lines aside).
- **Per scenario:** `actors.csv`, `town.csv`, `goods.csv`, `milestones.csv` (each starts with its overrides line) and
  `checks.txt` (the world report: each seed's actors, refused actions, the checks table; timing lines left out).
- **solves/:** the `solve.csv` files kept from the sprint's back-solves, each with its overrides and solve line:
  - `solve308-yields.csv`, `solve308-yields.txt`: CTL-308, the butcher's early targets (no animal number reaches them).
  - `solve308-xp.csv`: CTL-308, `xpPerAction.FEED` for the butcher's focused XP.
  - `solve310-yield.csv`: CTL-310, `cropYieldPercent` for the farmer's days 24–30 (358%, not adopted: it breaks the
    plot payback).
  - `solve310-rent.csv`: CTL-310, `plotRentPerSeason` (out of range: rent can't reach the band).
  - `solve318.csv`: CTL-318, the XP table (`xpPerAction.SHIFT` and the others, focused XP).
  - CTL-317's own trial solves (the solver ticket) weren't kept; their results are in that PR's description.

| Scenario | Days × seeds | Overrides | Checks | Summary |
|---|---|---|---|---|
| `solo` | 560 days × 5 seeds | `{}` | 4 passed, 13 warned, 5 n/a | one human farmer and 4 Normal neighbors; the farmer leases to 10 plots by day 16, AI fair farmer +57% (neighbors act first) |
| `solo-easy` | 560 days × 5 seeds | `{}` | 4 passed, 13 warned, 5 n/a | solo with Easy neighbors; AI fair farmer +34% (order alone, Easy has no savings) |
| `solo-hard` | 560 days × 5 seeds | `{}` | 5 passed, 12 warned, 5 n/a | solo with Hard neighbors; AI fair farmer +62%, No losing role passes (P659), No runaway 216× |
| `solo-8y` | 896 days × 5 seeds | `{}` | 4 passed, 13 warned, 5 n/a | solo for 8 years (M8); careful tycoon pace 5.7 y (band 2.5–3.5), longest milestone gap 476 d, AI fair farmer +77% |
| `solo-projects` | 560 days × 5 seeds | `{}` | 4 passed, 13 warned, 5 n/a | solo with three small and three big town projects in its first two years (about 290 residents by year 2); otherwise as solo |
| `solo-live` | 560 days × 5 seeds | `{}` | 3 passed, 14 warned, 5 n/a | solo with the butcher selling pigs live; the butcher spirals into debt (19 seasons): hens lose money without pork |
| `la-nina` | 560 days × 5 seeds | `{"rainChancePercent":{"DRY":20,"RAINY":80,"TYPHOON":90,"COOL":50},"stormTenthsPerSeason":{"RAINY":{"STORM":40,"TYPHOON":10},"TYPHOON":{"STORM":30,"TYPHOON":40,"SUPER_TYPHOON":20},"COOL":{"STORM":10}}}` | 4 passed, 13 warned, 5 n/a | solo in a La Nina year (more rain and storms); bad luck 6.1 good days, farmer wet XP 45% |
| `server-4` | 560 days × 5 seeds | `{}` | 4 passed, 13 warned, 5 n/a | 4 humans (one per core role) and a neighbor farmer; AI fair farmer +43%, tycoon pace 5.0 y |
| `server-4-live` | 560 days × 5 seeds | `{}` | 3 passed, 14 warned, 5 n/a | server-4 with the butcher selling live; the same debt spiral as solo-live |
| `server-8` | 560 days × 5 seeds | `{}` | 5 passed, 12 warned, 5 n/a | 8 humans, no neighbors; farmer days 24–30 P2,246 in band, No exploit passes (1.55×) |
| `one-role` | 560 days × 5 seeds | `{}` | 7 passed, 8 warned, 7 n/a | farmers only; farmer focused XP 215, skill pace L5 day 19 / L8 day 103 |
| `latejoin` | 560 days × 5 seeds | `{}` | 5 passed, 12 warned, 5 n/a | a human joins every 14 days up to 8; early targets read P0 (the joiners are measured from day 1), money supply +49% in year 2 |
| `idle-server` | 560 days × 5 seeds | `{}` | 6 passed, 11 warned, 5 n/a | a server with idle humans; the idle butcher ends in debt (Idle is safe, No debt spiral) |
| `clock-skew` | 560 days × 5 seeds | `{}` | 4 passed, 11 warned, 7 n/a | 4 vendors 0/2/4/6 hours apart plus a dawn waiter (CTL-319); the 11:00 vendor never buys (market closes 10:00) |
| `styles-farmer` | 560 days × 5 seeds | `{}` | 7 passed, 13 warned, 2 n/a | 4 human farmers, one per play style, with the 4 neighbors |
| `styles-vendor` | 560 days × 5 seeds | `{}` | 6 passed, 14 warned, 2 n/a | 4 human vendors, one per play style, with the 4 neighbors; No exploit 3.67× (a neighbor farmer against the vendors) |
