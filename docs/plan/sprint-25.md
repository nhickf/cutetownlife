# Sprint 25: M5 growth, part 1 (ranks, the growing town, the regional fair, the region map, the bicycle)

Planned by the PO check-in, 2026-12-11 (GAPS.md, second round of 2026-12-11). M4's screens finish with sprint 24 (the
Ktor server waits for CTL-983, Nhick's merge, and the Android / iOS network pieces need a device). This sprint starts M5
from the D15 designs ([design-15.md](design-15.md): D-1501 region map and trips, D-1502 vehicles, D-1504 the growing
town and the late game) and the design doc's Endgame (ranks by net worth). D-1503 (transport jobs) and the motor
vehicles follow in sprint 26. Everything here is Linux-buildable and needs no new map: buildings that a Town opens come
with Nhick's town map later; until then what opens is offices, titles, jobs on the jobs board and the late-game
projects.

Rules for the whole sprint:
- **No Tunables constructor slot is left** (`Tunables.CONSTRUCTOR_SLOTS_LEFT` 0, CTL-980). New numbers nest inside an
  existing group: put this sprint's in a new `TownTunables` at `GovernmentTunables.town` (ranks, levels, growth pace,
  legacy, fair) and the bicycle's in `MiningTunables`' neighbour of your choice or a `VehicleTunables` nested in an
  existing group; say where in the PR. `TunablesSlotsTest` must stay green.
- Each engine ticket takes the next save version with a migration (defaults, nothing earned) and a SaveCodec round
  trip test; every new action and refusal is `@Serializable` (`EveryActionTest`).
- Brains never use anything in this sprint, so the sim-bots worlds play unchanged (the Simulation run after each engine
  ticket must read the same checks).
- Screens: the headless screenshot rule, portrait and landscape (CTL-872), under `docs/screenshots/CTL-<n>/`.
- Art: pack sprites only (Nhick, 2026-12-10). No new sprite is needed: marks reuse `Mark/Festival`, plaques reuse the
  Hall of Fame rows, the region map is flat colour shapes (as the village Map app, CTL-820), and the bicycle has no
  sprite yet (the player is drawn on foot; a HUD chip says you ride).
- Words in core:ui (`TownTexts.kt`), every line ≤ 70 characters, English only.

Order: 994 → 995 → 996 → 997 → 998 → 999 → 1000 → 1001.

## CTL-994: Ranks by net worth, and Village Tycoon

Design doc Endgame (ranks), D-1504 (the rank-up toast, the Tycoon plaque). Engine and screen, S.

- `Rank` NEWCOMER (₱0), KNOWN_AT_MARKET (₱50,000), ENTREPRENEUR (₱250,000), VILLAGE_TYCOON (₱1,000,000):
  `TownTunables.rankPesos` (fixed pesos, never inflated: the doc's names are milestones). `Player.rank` is the highest
  reached, never falls; checked against `GameState.netWorth(id)` at the end of each night beside `plaquesEarned`
  (inside TOWN_PROJECT, the last step). `PlayerNight.rankUp: Rank?`, notice `RANK_UP` (rank name) from VILLAGE_HALL to
  humans. AI neighbours rank too (nothing reads it for them).
- `Plaque.TYCOON` comes alive (`comingLater` false): earned the night `Player.rank` reaches VILLAGE_TYCOON.
- Screen: the morning card's first line (`withRankUp`): "Net worth ₱1,000,000. A plaque goes up in the Hall of Fame."
  for Tycoon, else "You're Known at the Market now: net worth ₱50,000." (and Entrepreneur); the same words in Messages.
  People's "You" row adds the rank title; the Hall of Fame's Tycoon row is a normal row (earnedBy "Net worth
  ₱1,000,000").

**Acceptance criteria**
- [ ] Tests: each threshold crossed once, never falls when net worth drops, two ranks in one night give the higher,
  the Tycoon plaque, migration (everyone NEWCOMER; the next night lifts them), the morning line.
- [ ] Screenshots: the morning card with the Tycoon line, the Hall of Fame with Tycoon held.

## CTL-995: Town levels in the engine

D-1504 (village to town), design doc Town growth. Depends on —. M.

- `TownLevel` VILLAGE, TOWN, CITY: `GameState.townLevel` and `townLevelSince` (day). The night's town step (Town.kt,
  after the season's growth) promotes: VILLAGE → TOWN when population ≥ `townPopulation` 300 and QUARRY_ROAD (road
  repair), PUBLIC_SCHOOL and HEALTH_CENTER are built; TOWN → CITY when population ≥ `cityPopulation` 1,000 and
  `cityLegacyProjects` 3 legacy projects (CTL-997) are built. One level a night, never back down.
  `NightSummary.townLevelUp`, notice `TOWN_LEVEL` (level) from VILLAGE_HALL to humans.
- **The Chief is the Mayor from Town** (a title only: `Seat.CHIEF` stays; core:ui says "Mayor" when `townLevel` ≥ TOWN).
  New offices (Vice Mayor, council growth, police) wait for the town map.
- **Growth pace:** `GrowthPace` SLOW / NORMAL / FAST on `GameState.growthPace`, `growthPacePercent` 50 / 100 / 150
  multiplying the season's population growth (rounded half up); NORMAL by default and for older saves (bit-identical
  at 100). `SetGrowthPace(pace)`: humans only, no clock (HumansOnly); `NewGame(growthPace)`.
- **Town jobs:** `Job.RESTAURANT` (starts 11:00 or 17:00) and `Job.REPAIR_SHOP` (08:00 or 13:00), the side jobs' flat
  rate (`shiftPay`), Labor XP as the others; `WorkShift` refuses `JobNotOpen(level)` below TOWN. They are not in
  `shiftStarts` the brains read (`startsOf` reads a separate `townJobStarts`), so brains never work them.
- sim-bots: the world report prints the median day each scenario reaches Town (or "not in the run"), report only.

**Acceptance criteria**
- [ ] Tests: promotion with every condition and each one missing, one level a night, never down, growth pace 50 / 150
  vs 100, SetGrowthPace refusals, the town jobs' refusal and pay, the notice, migration (VILLAGE, NORMAL).
- [ ] The Simulation run after the merge reads the same checks.

## CTL-996: The town board and "We're a Town!" on screen

D-1504 (the town board, village to town, what opened). Depends on 995. M.

- At the Hall's chief desk **Town board** above the Fund board (`WorldUiState.townBoardButton`) → the town board sheet:
  "Bagong Nayon · Village", residents against the next level ("214 of 300"), the three required projects (built ✓, or
  the running project's `projectProgress` bar, or "Not started"), the growth pace line ("Normal pace: a Town in about
  two years"), "A Town opens a Mayor, two new jobs and the legacy projects."; **Give to the Fund** opens the Fund sheet's
  Donate tab; **Projects** opens the projects sheet (CTL-933). At Town the next level reads "City · 1,000 residents and
  3 legacy projects".
- **Level-up card** (`WorldUiState.townLevelUp`, after the set-complete card, before the landfall and morning cards):
  "We're a Town! 300 residents and three projects." / "New: Mayor Rosa, jobs at the restaurant and the repair shop,
  and the legacy projects." **See what opened** (the two jobs → Open the Jobs Board) / **OK**. The City card the same
  way.
- "Mayor" in the Offices sheet, People, council words and the Daily from Town (`chiefTitle(level)`).
- The jobs board lists the two town jobs, locked "Opens at Town level" before.
- Growth pace chips (Slow / Normal / Fast, a line each) in Settings → World (over a game) and character creation's World
  row → `SetGrowthPace` / `NewGame(growthPace)`.

**Acceptance criteria**
- [ ] Tests: the board's rows at Village and Town, the card's order among the night cards, Mayor words, the locked and
  open job cards, the pace chips send the action.
- [ ] Screenshots: the town board (Village, Town), the level-up card, the jobs board with the town jobs.

## CTL-997: Legacy projects

D-1504 (legacy projects), Design Review M8 (the late game). Depends on 995. Engine and screen, M.

- `TownProject` rows CENTRAL_PARK ("Central park", ₱200,000), OWN_FESTIVAL ("Our own festival", ₱250,000),
  FOUNDERS_STATUE ("Founder's statue", ₱300,000), SPORTS_COURT ("Sports fest court", ₱400,000), BEACH_RESORT ("Beach
  resort", ₱1,000,000); size BIG, buildDays 14, `ProjectSpec.legacy` true, inflated by `projectCost` as the others.
- Open from Town level and year 2 (`legacyOpen()`): before that they are `NotAProject` for ProposeChange, FileForOffice's
  promise and projectsNext. The AI Chief takes them after its village order, in the order listed (cheapest first),
  only while `legacyOpen()`.
- Effect: each built legacy project adds `legacyDemandPercent` 2 to every day's demand multiplier (more visitors),
  inside the existing cap. The project's donors are kept when it is built (`GameState.legacyDonors[project]`, by
  amount) for its plaque.
- Screen: the town board's **Legacy** tab from Town: a row each with the cost, Built / Building / Funding with its bar /
  "The council picks the next one"; a built row opens its plaque (donors, yours marked). The Chief's desk's next-project
  page lists them from `legacyOpen()`. Donating uses the Fund sheet as now.

**Acceptance criteria**
- [ ] Tests: closed before Town and year 2, the AI Chief's order, inflation, the demand bonus (one and two built, capped),
  donors kept, migration (no donors), the Legacy tab's rows and the plaque.
- [ ] Screenshots: the Legacy tab, a built project's plaque.

## CTL-998: The regional fair in the engine

D-1504 (the regional fair). Depends on 995. M.

- From TOWN, every **Cool 20** (`regionalFairDay`). This first fair has two categories, `FairCategory` CROP and DISH
  (prize animal, best stall and the basketball finals come later; DECISIONS 2026-12-11).
- `EnterRegionalFair(category, itemId, quality)` at the Village Hall in its hours on Cool 1..19 (refusals NotTown,
  NotHere, HallClosed, FairClosed (Cool 20 on), NotAnEntry (a catalog CROP / DISH), NotInBag, AlreadyEntered (one a
  category a player)): the freshest unit leaves the bag, scored by the festival contests' `judgedScore`.
  `GameState.fairEntries`; the village's entry in a category is the best score (ties to the earlier entry); none →
  the village sends a villager's entry at `fairVillagerScore` 50.
- Three AI villages (San Isidro, Malaya, Bagumbayan) score 40..90 a category from their own stream (world seed, year,
  village, category).
- The night of Cool 20 (`regionalFair()` in the CONTESTS step, after the photo contest): a ranking a category; a win
  pays `fairPrizePesos` 2,000 into the Village Fund (FundLine.FAIR_PRIZE, In; MoneyFlow.FAIR_PRIZE, a faucet to the fund)
  and gives the winning entrant reputation 3 and `Plaque.REGIONAL_FAIR` (comes alive); any win sets
  `GameState.fairWonOn` and `fairDemandPercent` 5 multiplies the demand for the next 112 days. `NightSummary.fair`
  (FairResult), notice `FAIR_RESULTS` to every human. Entries clear after the night.

**Acceptance criteria**
- [ ] Tests: closed below Town and outside the days, each refusal, the village's best entry, the villager default, the
  AI villages' determinism, a win's prize, plaque, reputation and demand window (ends after 112 days), a loss, migration.
- [ ] The Simulation run after the merge reads the same checks (no Town in the bots' worlds before year 2).

## CTL-999: The regional fair on screen

D-1504 (pick the entries, the fair is won). Depends on 998, 996. M.

- The town board's **Regional fair** row from Town: "Cool 20 · in the City · against 3 villages", each category with
  the village's entry ("Gold tomato · Mara · 86") or "A villager's entry", **Enter** → the entry sheet: the bag's crops
  or dishes as the contest sheet's judged rows (the engine's `judgedScore`, the best preselected) → EnterRegionalFair,
  Disabled with the refusal's words.
- Calendar: Cool 20 marked (`Mark/Festival`) from Town with "Regional fair"; Today the day before: "Regional fair
  tomorrow: enter at the Village Hall until 17:00."
- Results card (after the contest results, before the election's): each category's ranking; a win: "Best crop went to
  Bagong Nayon. More visitors all next year." / a loss: "San Isidro took best crop this year."; the plaque line for the
  winning entrant. The Hall of Fame's Regional fair row is a normal row. No trophy furniture yet (no art).

**Acceptance criteria**
- [ ] Tests: the row before and after entries, the entry sheet's refusals, the calendar mark only from Town, the results
  card's order and words.
- [ ] Screenshots: the fair row, the entry sheet, a won and a lost results card.

## CTL-1000: The region map in the Map app

D-1501 (the region map, places still closed). Depends on —. S.

- core:sim `Routes` data (`TownTunables.routes`): COAST (needs FISHING_PIER, 30 min, ₱20), QUARRY (QUARRY_ROAD, the
  mining tunables' 40 min and ₱25), CITY (WAITING_SHED and QUARRY_ROAD, 60 min, ₱30 each way), ISLAND (a later update,
  45 min by boat, ₱50); jeeps every hour 06:00–18:00. `routeOpen(route)`, read only (no new action: the quarry trip
  stays GoToQuarry).
- The Map app gets tabs **Village · Region** (Village stays the default): flat shapes (the village in the middle with
  "You are here", roads, the sea and pier right, the city top, the quarry in the hills, the island offshore); closed
  places faded. Select a place (chip or tap): "Quarry · 40 min by jeep · ₱25" and "Jeeps 06:00–18:00 from the jeep
  stop", "Travel from the jeep stop"; the coast and the city: "Its map comes in a later update." while open; closed:
  "Opens with the fishing pier" and the project's bar ("₱22,400 of ₱40,000"); the island "A later update".
- On a server: each place lists who is there from `ServerInfo.spots`' map ("Kai is at the Quarry"); a player in a room
  counts as the village.

**Acceptance criteria**
- [ ] Tests: routeOpen by projects, the place cards' lines (open, closed with progress, later), who-is-where.
- [ ] Screenshots: Region with the quarry selected, a closed place, landscape.

## CTL-1001: The bicycle

D-1502 (buying, your vehicle, riding, repairs). Depends on —. Engine and screen, M. The kariton, motor vehicles,
fuel, the license and breakdowns follow in sprint 26.

- Engine: `Upgrade`-like purchase `BuyVehicle(BICYCLE)` at the Hardware Store in its hours, ₱1,200 inflated
  (MoneyFlow.VEHICLES, a sink and a want), one bicycle a player (AlreadyOwned). `Player.vehicle = Vehicle(kind,
  condition 100, riddenOn)`. `RideVehicle(on)` (no clock; NoVehicle) marks today ridden; each night after a ridden day
  the condition drops `bicycleWearPerDay` 2 (floor 0). `RepairVehicle` at the Hardware Store: 10% of the price
  inflated (MoneyFlow.REPAIRS), back to 100 (NotWorn at 100). It counts in net worth and the land tax's property value
  at half its price (the doc's rule for owned things).
- The quarry by bicycle: `GoToQuarry(by = BICYCLE)` / `LeaveQuarry` take `bicycleQuarryMinutes` 25, free (walk 60, jeep
  40); NoVehicle without one.
- Screen: the Hardware Store's Tools tab gets the bicycle row ("30 kg · 12 min across the village", Buy · ₱1,200,
  Owned); the bag's **Vehicle** tab: condition bar, Ride / Get off (→ RideVehicle), "Repair at the Hardware Store ·
  ₱120"; riding outdoors the Walker moves 20/12 as fast and sends one Walk(1) per 10 tiles (6 on foot); below 50%
  condition it rides at walking pace ("Worn: repair it to ride fast"). Entering a room gets you off. HUD chip "On the
  bicycle" under the clock; first-ride toast "On the bicycle: 12 min across the village."; the trip sheet adds
  **Bicycle · 25 min · free**.

**Acceptance criteria**
- [ ] Tests: buy, refusals, wear only on ridden days, repair, net worth, the quarry trip's minutes, the Walk cadence
  riding and worn, getting off at a door.
- [ ] Screenshots: the Vehicle tab, the HUD chip outdoors, the trip sheet with the bicycle.
