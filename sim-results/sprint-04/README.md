# Sprint 4 findings run (CTL-409)

Every scenario in `tools/sim-bots/scenarios/` on the final engine of sprint 4 (round 2: CTL-402 to CTL-408),
5 years × 5 seeds (560 days), and again for 8 years × 5 seeds (896 days) in `8y/`. Advisory: no check fails CI.

- **Engine:** develop at `c51e1f5` (CTL-408 merged, PR #88). This branch adds only measurements in
  `tools/sim-bots` (`--findings`, `payback`) and one off switch in `core:ai` (`brainOrderDays` 0: no brain posts on
  the board; default 2, unchanged). The pinned `solo` seed-1 save hash (`WorldTest`) is unchanged, so the watched
  runs are the same worlds.
- **Commands** (`./gradlew :tools:sim-bots:run --args="…"`):
  - `world --years 5 --seeds 5 --findings` (every scenario; `solo-8y` played for 5 years here)
  - `world --years 8 --seeds 5` (every scenario, in `8y/`; the checks only, no Findings section)
  - `payback` (the stall display, `display-payback.txt`)
- **Per scenario:** `actors.csv`, `town.csv`, `goods.csv`, `milestones.csv`, `events.csv` (each starts with its
  overrides line) and `checks.txt`: the world report (each seed's actors, refused actions), the checks table, then
  the **Findings** section. Timing lines are left out.
- **Findings** (`--findings`, CTL-409) plays each scenario twice more on the same seeds: once with every economy
  event off (`economyEvents` OFF and no scheduled events; the calendar's festivals and inflation are off too), once
  with no brain posting on the board (`brainOrderDays` 0). It reports, pooled over the seeds:
  - idle stall rent: nights a player paid stall rent with nothing on the stall when the night began, per role, and
    seasons it ended in debt with such a night;
  - corn: kilos that came into an inventory by day, eaten as feed (and on how many days), spoiled, and spoiled on a
    night the inventory also held feed;
  - events: each careful player's net (income before wants) over the whole season an event starts in, the same
    season with events off, and `event_income`'s window (event + 7 days, before wants and upkeep), per kind and
    role, affected butchers apart, then every losing season with the events that started in it;
  - No losing role and Steady progress per seed with events on and off; Bad luck and Trade between players per seed
    with board posting on and off;
  - trade per good: what farmers grew, what vendors sold at their stalls, what came off the board.
- See [WARNS.md](WARNS.md) for what moved since `sim-results/sprint-03` and what still warns.
