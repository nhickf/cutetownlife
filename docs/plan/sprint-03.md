# Sprint 3: the world simulator, and our growth decisions run through it (finishes M1)

**Sprint goal:** build a world simulator that plays years of Cute Town Life on the real engine, then run the design
doc's **Growth model** decisions through it, so we see what breaks before M2 builds on top. The output of this sprint
is **data and findings**, not tuned bots: CSVs, a report with checks, and a findings ticket that turns into design
doc decisions.

We want the game **not broken, balanced, and still satisfying**. Part A builds the tool and the checks for those
three. Part B codes each growth rule so the simulator can play it, and reports what it found. About three weeks of
evenings (14 tickets).

Same engine rules as sprints 1–2: pure core:sim, deterministic (`SeededRandom` only), typed rejections, `Long` pesos.

## How findings work (read this before any Part B ticket)

- A growth-rule ticket is done when the rule is coded, tested, and its **Findings** are in the PR: the checks table
  and alarms for the standard scenarios, before and after the change.
- The dev may try numbers with **what-if overrides** (CTL-303) and propose new defaults, with the run that shows
  why. The dev does **not** change a rule to make a check pass. A problem no number fixes goes to "Questions for PO".
- **Balance gates are advisory this sprint.** A bot out of range gets `pendingPo` with what the simulator showed; it
  doesn't block the PR. Checks print, they don't fail CI.
- The PO reads the findings, decides (number problem → pick from what-if runs; rule problem → change the design),
  writes it into the design doc, and the next ticket carries the decision.

## The growth model in one paragraph (from the design doc, decided)

The town's demand sets how much money there is to earn: demand = demand per resident × population. The village
starts at 120 residents, scaled by server size with **size factor = (humans + 2) / 3** (1 player 1.0, 4 players 2.0,
8 players 3.33), fixed when the world is created. NPC vendors and NPC farms **fill the gap** players leave. The 4 AI
neighbors play by the same engine rules as players, with the same brains as the balance bots. Players grow in three
phases: money upgrades that pay back in 5–10 days (first season), skills (years 1–2), assets (year 2+).

## PO decisions carried over from CTL-208 (PR #28)

| # | Question | Decision |
|---|---|---|
| 1 | Butcher can't sell anything | Eggs, chicken meat and pork get village demand, sell at the stall and trade at the wholesale market. Livestock XP is **per animal fed** (1 XP each). |
| 2 | How should the farmer grow? | **Lease more plots** and **crop quality from Farming level**. |
| 3 | How should the vendor grow? | **Stall upgrades bought with money**: a display and the ice box. Second stall stays at Business 6. |
| 4 | Workers out-earn everyone | **One side-job shift a day.** Labor 4's foreman pay is +40%. |

## Tickets

| Id | Title | Depends on | Status |
|---|---|---|---|
| **Part A: the simulator** | | | |
| CTL-301 | World runner: many players on one engine, scenarios as files | — | done |
| CTL-302 | Money ledger and CSV export | 301 | done |
| CTL-303 | What-if overrides and sweeps (tunables as data) | 301 | in progress |
| CTL-304 | Play styles: careful, casual, greedy, idle | 301 | todo |
| CTL-305 | Checks: not broken, balanced, satisfying (report) | 302, 304 | todo |
| **Part B: growth rules through the simulator** | | | |
| CTL-306 | NPC vendors and NPC farms fill the gap | 305 | todo |
| CTL-307 | Population, size factor, ceilings, demand per resident | 306 | todo |
| CTL-308 | Animal products in the markets, Livestock XP per animal | 307 | todo |
| CTL-309 | Side jobs: one shift a day, foreman pay | 305 | todo |
| CTL-310 | Plot leasing and crop quality from Farming level | 307 | todo |
| CTL-311 | Stall upgrades: display and ice box | 307 | todo |
| CTL-312 | Brains in core:ai: payback purchases and difficulty | 308, 309, 310, 311 | todo |
| CTL-313 | AI neighbors in the world | 312 | todo |
| CTL-314 | Findings run: all scenarios, 5 years, results committed | 313, 315 | todo |
| CTL-315 | Sell a live animal at a market-based price (PO decision from D-203) | 308 | todo |

Suggested order: 301 → 302 → 303 → 304 → 305 → 309 → 306 → 307 → 308/310/311 → 315 → 312 → 313 → 314.

---

# Part A: the simulator

## CTL-301: World runner: many players on one engine, scenarios as files

**Scope**
- New in `tools/sim-bots`: a `World` runner that plays one `GameState` with many players, each driven by a brain,
  through `reduce(state, PlayerAction(id, action))`. The current bots become brains that act for a given player id;
  the solo `Bot.play` keeps working on top of this, so `BalanceGateTest` doesn't change.
- A day: every actor plans its day, then sleeps; the night runs once when all are asleep (the engine already waits).
  Actor order rotates by one each day so no actor always shops first.
- Each actor has `kind` (`HUMAN` or `NEIGHBOR`), `role` and `style` (CTL-304; `CAREFUL` until then).
- **Scenarios are JSON files** in `tools/sim-bots/scenarios/`, read at run time, so the PO can add one without a
  ticket. Fields: `name`, `years`, `seeds`, `actors` (list of `{kind, role, style, difficulty}`), `overrides`
  (CTL-303, a map of tunable name → value), `notes`. Unknown fields or names fail with a clear error.
- Starting scenarios (more come in CTL-304 and later tickets):

  | File | Actors | Years × seeds |
  |---|---|---|
  | `solo.json` | 1 human Farmer + 4 neighbors: Vendor, Butcher, Worker, Farmer | 5 × 5 |
  | `server-4.json` | 4 humans: Farmer, Vendor, Butcher, Worker + 1 neighbor Farmer | 5 × 5 |
  | `server-8.json` | 8 humans: the four roles twice | 5 × 5 |

  Fisher and Student have no brain yet; a Farmer fills their seat. Until CTL-313 neighbors are just actors with the
  `NEIGHBOR` tag.
- CLI: `./gradlew :tools:sim-bots:run --args="world"` runs every scenario file; `--args="world solo"` one scenario;
  `--args="world solo --seeds 1 --years 1"` a quick run. The existing season report stays the default with no args.
- Speed budget: `solo` 5 years × 5 seeds in under 1 minute on CI. If it's slower, the PR says what's slow.

**Acceptance criteria**
- [ ] A world with 2 farmers and 1 vendor plays 10 days; each actor's actions are logged under its own player id and
      the night runs exactly once a day.
- [ ] Same scenario and seed twice → identical final `GameState` (test pins a hash of the save for `solo`, seed 1,
      day 112).
- [ ] A scenario file with an unknown role or field fails with a message naming the file and the field.
- [ ] The solo bots' results are unchanged (existing BotsTest and BalanceGateTest pass as is).
- [ ] All three scenarios run 560 days for seed 1; any rejection a brain could have avoided is listed in the PR.

---

## CTL-302: Money ledger and CSV export

**Rules (engine, core:sim)**
- Every peso that changes hands is tagged with a `MoneyFlow` kind. In: `TOWN_BUYERS` (stall sales to residents),
  `WHOLESALE_SELL`, `SALARY`, `LOAN_OUT`, `SAVINGS_INTEREST`. Out: `WHOLESALE_BUY`, `RENT`, `PERMITS`, `UPGRADES`,
  `LOAN_INTEREST`, `LOAN_REPAY`, `HILOT`, `FEED_AND_SEED`. Between players: `PLAYER_TO_PLAYER` (nets to zero). Names
  may change to fit the code; the PR lists the final set.
- `GameState` keeps per-player running totals per kind for the current day and season (saved; the season's totals
  move to `lastSeasonFlows` on the season's first morning).
- Each player tracks **active minutes** per day (clock time spent on actions, not sleeping), for income per hour.

**CSV export** (tools), written to `build/sim/<scenario>/` on every world run:
- `actors.csv`: one row per actor per season per seed: scenario, seed, year, season, actor id, kind, role, style,
  cash, savings, loans, debt, net worth (cash + savings − loans − debt + owned upgrades at purchase price), income,
  active hours, income per hour, upgrades bought, skill levels, milestones (CTL-305).
- `town.csv`: one row per season per seed: population, prosperity, money supply (all players' cash + savings −
  loans), flows by kind.
- `goods.csv`: one row per good per season per seed: demand, supplied by players, supplied by NPCs, average stall
  price ÷ base, NPC share of units sold.
- `days.csv` (only with `--daily`): one row per actor per day, for zooming into a problem.
- Plain CSV with a header row, UTF-8, `.` decimals, no locale formatting, so it opens in Sheets and in a dashboard.

**Acceptance criteria**
- [ ] Ledger invariant, property test over 112 days of every bot: the sum of a player's `MoneyFlow` totals equals the
      change in their cash + savings − loans, to the peso, every day.
- [ ] `PLAYER_TO_PLAYER` nets to zero (or the test is skipped with a note if no player-to-player trade exists yet).
- [ ] `world solo --seeds 1 --years 1` writes the three CSVs; a test pins the header rows and the first data row.
- [ ] Two runs with the same seed write byte-identical CSVs.

---

## CTL-303: What-if overrides and sweeps (tunables as data)

**Why:** to decide from results, we must try numbers without a code change: "what if NPCs fill 85% instead of 90%?"

**Rules (engine, core:sim)**
- Every tunable number in `Balance` becomes a field of a `Tunables` data class with today's values as defaults.
  `GameState` carries its `Tunables` (saved with the world, so a server keeps the numbers it was created with); the
  engine reads numbers only from there. Fixed facts that aren't tuning (minutes in an hour, days in a season) stay
  constants. `Balance` keeps a `DEFAULT` instance so existing tests change as little as possible.
- Each tunable has a stable name (for example `npcFillPercent`), used by overrides.

**Tools**
- Overrides from a scenario's `overrides` map, from `--set name=value` (repeatable) or `--overrides file.json`.
  An unknown name or wrong type fails with the list of valid names.
- **Sweeps:** `--sweep name=from..to:step` runs the scenario once per value and writes `sweep.csv`: the value, then
  the checks from CTL-305 (pass/warn and the measured number) for each value.
- Every report and CSV starts with the overrides used, so a result can always be reproduced.

**Acceptance criteria**
- [ ] Every number previously in `Balance` that the doc marks tunable is a `Tunables` field (the PR lists any that
      stay constants and why).
- [ ] With no overrides, all existing tests and the solo bot results are unchanged.
- [ ] `--set` on one tunable changes the result in the expected direction (test: a higher stall buyer share gives
      the vendor bot more sales).
- [ ] A save made with overrides loads with the same overrides; old saves load with the defaults.
- [ ] A sweep over 3 values writes 3 rows to `sweep.csv`.

---

## CTL-304: Play styles: careful, casual, greedy, idle

**Why:** a game is broken when one way of playing beats every other, and you only see that by running different
styles side by side.

**Scope** (styles are brain settings, layered on each role's brain)

| Style | Plays | Decides |
|---|---|---|
| `CAREFUL` | Full day (today's bots) | Plans ahead, sells at good tiers, buys upgrades by payback |
| `CASUAL` | About half the day (in bed by 14:00 game time), skips 1 day in 7 | Tier off by one on 25% of listings, buys upgrades late (payback ≤ 15 days) |
| `GREEDY` | Full day | Always takes the fastest payback, borrows when a loan's payback beats its interest, sells everything every day |
| `IDLE` | Logs in 1 day in 7, plays a short morning | Keeps the business ticking: plants or stocks, then sleeps |

- A style is deterministic per seed (any "mistake" is rolled from the run's `SeededRandom` stream for that actor).
- New scenario files: `styles-farmer.json` (one human per style, all Farmers, 4 neighbors), `styles-vendor.json`
  (same with Vendors), `idle-server.json` (8 humans, 6 of them `IDLE`), `one-role.json` (8 human Farmers),
  `la-nina.json` (`solo` with storm and rain chances raised by override; the PR shows the override values).

**Acceptance criteria**
- [ ] Each style shows its behavior in a 7-day test: casual's last action is before 14:00, idle acts on 1 day in 7,
      greedy takes a loan when the test sets one up to pay off.
- [ ] Same seed and style → same actions.
- [ ] The new scenario files run 1 year × 1 seed without crashing.

---

## CTL-305: Checks: not broken, balanced, satisfying

**Scope:** the report reads the CSVs and prints, per scenario, a **checks table**: each check's name, the measured
number, its band, and pass / warn. Checks are advisory this sprint (they never fail CI). Bands live in
`tools/sim-bots/checks.json` so the PO can change them without code. They come from the design doc's Balancing
targets (the health and satisfaction ones are a proposal there).

**Milestones** (used by the satisfying checks): an upgrade bought, a skill level reached, an unlock (a new crop,
animal, job band, stall), or a net worth step (each doubling from ₱1,500). Logged per actor in `actors.csv`.

**1. Not broken**

| Check | Band |
|---|---|
| Price stability | Every good's season average stall price within 0.7–1.4× base |
| Money supply | From year 2 on, up no more than 10% a season (year 1 growth is expected: everyone starts at ₱1,500) |
| No runaway player | Top / bottom net worth ≤ 3× at day 30 and at each year end (humans; and humans + neighbors) |
| No losing role | No role's careful player loses money over a whole season |
| No exploit | No actor's income per active hour above 2× the scenario's median |
| No debt spiral | No actor's debt grows for 2 seasons in a row |

**2. Balanced**

| Check | Band |
|---|---|
| Roles even | Each role's careful income per hour within ±20% of the roles' mean, from the end of season 1 |
| Jobs vs business | Side-job income per hour 55–85% of business per hour (target about 70%) |
| Early targets | Week 1 and days 24–30 in the doc's ranges per role (the current bot targets) |
| AI fair | Neighbors on Normal within ±15% of a careful human of the same role (from CTL-313) |

**3. Satisfying**

| Check | Band |
|---|---|
| Steady progress | Year 1: each season's income ≥ the season before (the typhoon season may dip, but recovers the next); from year 2: each season ≥ the same season last year |
| Something to look forward to | Careful player's median gap between milestones ≤ 7 days in season 1, ≤ 14 days in years 1–2; longest gap ≤ 28 days in years 1–3 |
| Choices matter | Careful vs greedy net worth after 3 years within 30% of each other |
| Bad luck hurts, doesn't ruin | A storm day costs at most 2 good days of income, and income is back to its pre-storm 7-day average within 7 days |
| Casual welcome | Casual net worth after year 1 at least 50% of careful |
| Idle is safe | An idle player is never in debt and keeps a positive income |
| Tycoon pace | Careful reaches ₱1,000,000 net worth in 2.5–3.5 years; casual in 4.5–6.5 (doc: about 3, and 5+ relaxed) |

Checks that need a later rule (population, AI) print `n/a` until it lands.

**Acceptance criteria**
- [ ] Each check has a unit test with a hand-made CSV that passes it and one that warns.
- [ ] `world` prints a checks table per scenario and a summary line: passed / warned / n/a.
- [ ] Changing a band in `checks.json` changes the verdict without a rebuild.
- [ ] The PR pastes the **baseline**: every scenario's checks table on today's engine. This is the "before" for Part B.

---

# Part B: growth rules through the simulator

Every Part B PR has a **Findings** section: the checks tables for `solo`, `server-4` and `server-8` (plus any
scenario named in the ticket) before and after, what changed and why, and any what-if runs tried.

## CTL-306: NPC vendors and NPC farms fill the gap

**Rules** *(tunable)*
- Replace the fixed NPC share (70%). At the start of each buyer wave, NPC vendors bring, for each good:
  **max(floor × waveDemand, fill × waveDemand − playersListed)**, fill = 90%, floor = 10%, rounded half up.
  `playersListed` is what all players have on display for that good at the wave's start. NPCs sell at the Fair tier.
- Wholesale overnight: NPC farms top the stock back toward its normal level (1.2 days of demand) **minus what players
  sold into the market that day**, at the existing restock speed.

**Acceptance criteria**
- [ ] With no player listing, NPCs bring 90% of each wave's demand; with players at 50%, 40%; at 85% or more, the
      10% floor.
- [ ] Wholesale: a day where players sold 60 kg of tomato makes the overnight NPC top-up 60 kg smaller.
- [ ] Findings include `server-8` and `one-role` price stability, and a sweep of `npcFillPercent` 80..95:5.

---

## CTL-307: Population, size factor, ceilings, demand per resident

**Rules** *(tunable)*
- `GameState` gets `population` and a `sizeFactor` fixed at world creation from the number of human players:
  **(humans + 2) / 3**, kept as a fraction (numerator over 3). Players joining later don't change it.
- Starting population = round half up (120 × sizeFactor): 1 → 120, 2 → 160, 4 → 240, 8 → 400.
- Demand per resident per day = the current village table ÷ 120, kept in milli-units per resident so 120 residents
  give exactly today's table. Daily demand = round half up (per resident × population). The wholesale normal stock
  follows.
- **Ceilings:** Village 300 × sizeFactor (1 → 300, 8 → 1,000). Town 1,000 × f and City 3,000 × f are stored for later;
  no promotion in this sprint (promotion needs projects).
- **Natural growth** on the season's first night: if the season's average prosperity ≥ 70, population grows by
  1% + 2% × (prosperity − 70) / 30 (1% at 70, 3% at 100), rounded down, capped at the ceiling. Below 70: no change.
  It never shrinks.
- **Prosperity** (0–100) each night, four parts of 25 points:
  1. Goods at fair prices: share of goods with the day's average stall price within 0.85–1.15× base, × 25.
  2. Jobs filled: 25 until job vacancies exist.
  3. No unpaid debts to the Village Fund: 25 × share of players with no debt.
  4. No storm damage left unrepaired: 25 until repairs exist.
  Parts 2 and 4 are placeholders, each with a KDoc naming the system that replaces it.
- **Project jumps:** `completeProject(size)` adds +10 / +20 / +40 × sizeFactor residents, capped at the ceiling. No
  action calls it yet; scenarios can schedule it (a `projects` list of `{day, size}` in the scenario file).

**Acceptance criteria**
- [ ] Starting population and village ceiling match the table for 1, 2, 4 and 8 humans.
- [ ] At 120 the demand table is exactly today's; at 300 every good's demand is 2.5× (rounded half up).
- [ ] Growth: prosperity 70 → +1, 100 → +3 residents per 120; 69 → 0; never above the ceiling; never down.
- [ ] Save codec: population, size factor and prosperity are saved; old saves load with 120 / 1.0.
- [ ] Findings: the doc's pace check (`solo`, natural growth only, gains about 20 residents in 2 years), a
      `solo-projects.json` scenario with the three big and three small projects reaching 300 in about 2 years, and
      the share of the town's spending players need as profit at day 30 for 1, 4 and 8 players (doc: 20–25%).

---

## CTL-308: Animal products in the markets, Livestock XP per animal

**Rules**
- Demand at 120 residents *(tunable)*: egg 240 pieces a day, chicken_meat 25 kg, pork 35 kg. They sell at the stall
  like produce and trade at the wholesale market (same formulas, NPC fill-the-gap).
- Feeding gives 1 Livestock XP **per animal fed**; the half-XP-past-30-repeats rule counts per animal fed.
- Remove eggs from `NotTraded`; update `StallTest`.

**Acceptance criteria**
- [ ] A stall stocked with 30 eggs at 06:00 sells eggs against egg demand; wholesale buys and sells eggs and pork.
- [ ] Feeding 8 chickens gives 8 Livestock XP (10 for the butcher, +25%).
- [ ] With 8 chickens fed daily, the butcher reaches Livestock 2 (100 XP) by about day 10.
- [ ] Findings: butcher early targets (week 1 ₱0 or more, days 24–30 ₱2,000–2,800) and the "roles even" check.

---

## CTL-309: Side jobs: one shift a day, foreman pay

**Rules**
- One side-job shift per day per player (`ShiftAlreadyWorkedToday` for a second).
- Labor 4 unlocks foreman pay: +40%. Order: base by level, × 1.4 at Labor 4+, × 1.15 for the worker's core perk,
  rounded half up. Salaries don't grow with population in this sprint.

**Acceptance criteria**
- [ ] A second shift on the same day is rejected; the next day it's allowed.
- [ ] Labor 4 worker: base ₱530 × 1.4 × 1.15 = ₱853.
- [ ] Findings: worker early targets (week 1 ₱350–500, days 24–30 ₱700–900) and "jobs vs business" for each of the
      5 years (the doc's risk 2: salaries stay flat while businesses grow).

---

## CTL-310: Plot leasing and crop quality from Farming level

**Rules** *(tunable)*
- Lease an extra plot at the Village Hall: ₱1,500 once (`UPGRADES`), plus ₱150 rent per plot per season (`RENT`,
  charged on the season's first night). Plot cap per player: Village 12 (Town 20, City 30 stored for later). A
  farmer's 4 starting plots count toward it. A 13th is rejected (`PlotCapReached`).
- Quality at harvest: silver 5% + 3% a Farming level; gold 1% a level from Farming 3, 15% at Farming 10. Silver sells
  +25%, gold +50% at the stall and wholesale. Tracked per batch in the inventory; quality goods count toward the same
  good's demand.

**Acceptance criteria**
- [ ] The 13th plot is rejected; rent is charged per leased plot each season.
- [ ] Over 10,000 harvests at Farming 5, silver and gold shares match within 1 point.
- [ ] A gold tomato sells for 1.5× a normal one at the same stall and tier.
- [ ] An extra tomato plot pays back its ₱1,500 within 5–10 days at Farming 1 in its best season (test).
- [ ] Findings: farmer early targets (week 1 ₱300–500, days 24–30 ₱1,800–2,500), `one-role` prices, `la-nina`
      worst season.

---

## CTL-311: Stall upgrades: display and ice box

**Rules** *(prices tunable)*
- **Stall display:** ₱3,000, buyer weight × 1.15 for that stall, one per stall.
- **Ice box:** ₱4,000, sets the existing `Player.iceBox` (+2 shelf days, already in the night's spoilage).
- Bought at the Hardware Store (08:00–18:00), 10 min, no stamina, `UPGRADES`. Buying one you own: `AlreadyOwned`.

**Acceptance criteria**
- [ ] With equal stock and tier, a stall with the display sells about 15% more of a contested wave.
- [ ] With an ice box, tomatoes last 5 days (3 + 2).
- [ ] The display pays back within 5–10 days for a vendor selling a full morning wave (test).
- [ ] Findings: vendor early targets (week 1 ₱400–700, days 24–30 ₱2,000–2,800) and "something to look forward to".

---

## CTL-312: Brains in core:ai: payback purchases and difficulty

**Why:** the doc says AI neighbors use the same logic as the balance bots, and the game needs them at runtime, so
they can't live in `tools`.

**Scope**
- New module **`core:ai`** (KMP, convention plugin, depends only on `core:sim`, `core:model`, `core:common`;
  deterministic with `SeededRandom`). One `Brain` per role that proposes actions for a player id; the caller applies
  them with `reduce`. Move the bots' decision logic and the play styles here; `tools/sim-bots` keeps the runner,
  CSVs, checks and gates. Update CLAUDE.md's module table and dependency rules.
- **One shared purchase rule:** buy an upgrade (plot lease, display, ice box, animals, coop) when expected payback
  (price ÷ expected extra profit a day, from the brain's last 7 days) is within the limit, and a week of costs stays
  in cash after buying.
- **Difficulty** (for neighbors) changes how well a brain decides, never what it may do *(tunable)*:

  | | Easy | Normal | Hard |
  |---|---|---|---|
  | Buys an upgrade when payback is within | 15 days | 10 days | anything that pays back within the season |
  | Pricing mistakes | tier off by one on 25% of listings | 10% | none |
  | Uses savings | no | idle cash it won't spend for a season | same as Normal |

**Acceptance criteria**
- [ ] `core:ai` builds for every target and depends on nothing outside the three modules (a Gradle check or test that
      fails on a forbidden dependency).
- [ ] The solo bot results and checks are unchanged by the move alone (before turning the purchase rule on).
- [ ] Fixed-state test: Hard buys the display the first day it pays back within the season; Normal waits for ≤ 10
      days; Easy for ≤ 15; none buys when it would leave less than a week of costs.
- [ ] Same seed and difficulty → same actions.
- [ ] Findings: the checks with the purchase rule on (upgrades are the start-up phase's growth).

---

## CTL-313: AI neighbors in the world

**Rules**
- A new solo world (`GameState.newSolo(seed, role, difficulty)` beside the existing `newFarmer` / `newVendor` / …
  factories) creates the human plus **4 AI neighbors** (Vendor, Butcher, Worker, Farmer until Fisher and Student
  brains exist) as real players flagged `isNeighbor`. Neighbors don't count toward the size factor.
- A server world fills empty core roles with neighbors the same way. A human who joins later doesn't remove one.
- Neighbors are driven by `core:ai` at the start of each day before humans act; the app wiring is M2.
- New scenarios: `solo-easy.json`, `solo-hard.json`.

**Acceptance criteria**
- [ ] A new solo world has 5 players, 4 flagged as neighbors, size factor 1.0, population 120.
- [ ] A neighbor is rejected for the same action a human would be (a test).
- [ ] Findings: "AI fair" for Easy, Normal and Hard, and the 3× line with humans + neighbors (the doc's risk 4: Hard
      neighbors out-growing players).

---

## CTL-314: Findings run: all scenarios, 5 years, results committed

**Scope**
- Run every scenario file, 5 years × 5 seeds, on the final engine of this sprint.
- Commit the results to `sim-results/sprint-03/`: the three CSVs per scenario, the checks tables, and `README.md`
  with the git commit, the overrides, how long the run took, and a one-line summary per scenario.
- In the PR: every warn across all scenarios in one table (check, scenario, measured, band), and the dev's read of
  the likely cause for each. No fixes in this ticket.
- Add a CI job on PRs into `main` that runs `world --seeds 2` and uploads the CSVs as an artifact.

**Acceptance criteria**
- [ ] `sim-results/sprint-03/` holds results for every scenario file and the README.
- [ ] Rerunning with the same commit gives byte-identical CSVs (the PR says it was checked).
- [ ] The PR's warn table lists every warn, with a cause or "unknown".

**After it merges (PO, in claude.ai):** build a dashboard from the CSVs (income per role over 5 years, prices, the
rich-to-poor gap, milestone gaps), sort each warn into a number problem (pick from what-if runs) or a rule problem
(design decision), write the decisions into the design doc, and plan the fix tickets at the start of sprint 4.

---

## CTL-315: Sell a live animal at a market-based price

Found in design review (D-203): the design doc says "any animal can be sold or butchered", but CTL-203 only built
butchering. This was planned as CTL-209 in sprint 2 and got lost (its commit landed after PR #25 merged). It waits
for CTL-308 so meat has a wholesale price. Same findings rules as the other Part B tickets.

**Rules**
- Only a grown animal can be sold: an adult chicken (7 fed days) or a ready pig (21 fed days).
- **Live price = meat yield × today's wholesale sell price of that meat × `LIVE_SALE_SHARE`** *(tunable, 0.5)*,
  rounded down to whole pesos (`Pricing.wholesaleSell` with the day's meat demand and supply). About ₱5,440 for a
  ready pig and ₱100 for a hen at base prices; a glut lowers it, a shortage raises it. The animal does not add to
  the day's meat supply.
- Paid at once by the butcher shop. 5 min, 1 stamina, no skill needed; Livestock XP like butchering.
- Why half: a pig costs about ₱3,550 to raise, so selling live leaves about ₱1,900; butchering and selling the pork
  earns about twice that, which keeps the butcher's edge.

**Acceptance criteria**
- [ ] Selling a ready pig pays `floor(32 × wholesaleSell(pork) × 0.5)` for that day; more pork supply pays less.
- [ ] Selling a growing piglet or a chick is rejected with the fed days still needed.
- [ ] A pure function returns today's live price for the UI before selling.
- [ ] `LIVE_SALE_SHARE`, the time and the stamina cost live in `Balance`.
- [ ] Findings: the butcher and a farmer with pigs, `solo` and `server-4`, with and without live selling; a sweep of
  `LIVE_SALE_SHARE` 0.4..0.6:0.1 (does selling live undercut the butcher role?).

---

## After this sprint (not in scope)

Scenarios for systems that don't exist yet: next generation saves (risk 7), rewarded ads (risk 8), Town projects you
can build and promotion to Town, job vacancies and storm repairs for prosperity, Fisher and Student brains.
