# Sprint 3: world simulator, then the growth rules (finishes M1)

**Sprint goal:** the economy grows the way the design doc's **Growth model** says, and we can prove it. First a
world simulator that plays 5 game years on the real engine for a solo world, a 4-player and an 8-player server.
Then the growth rules, each one checked against the simulator's curves before it merges. At the end every bot passes
the balance gate with AI neighbors on, and the simulator's alarms are a CI gate.

This sprint is about two weeks of evenings (10 tickets). Same rules as sprints 1–2: pure core:sim, deterministic
(`SeededRandom` only), typed rejections, `Long` pesos, every number in `Balance` and marked tunable.

**Every growth-rule PR (CTL-303 to CTL-310) pastes the world simulator's season table for solo, 4 and 8 players,
before and after the change, under "Numbers used".** A rule that sets off a new alarm says why in "Questions for PO".

## The growth model in one paragraph (from the design doc, decided)

The town's demand sets how much money there is to earn. Demand = demand per resident × population. The village
starts at 120 residents, scaled by server size: **size factor = (humans + 2) / 3** (1 player 1.0, 2 players 1.33,
4 players 2.0, 8 players 3.33), fixed when the world is created. NPC vendors and NPC farms **fill the gap** players
leave, so a new player always finds room and a big player takes share from the NPCs first. The 4 AI neighbors play by
the same engine rules as players, with the same brains as the balance bots. Players grow in three phases: money
upgrades that pay back in 5–10 days (first season), skills (years 1–2), assets (year 2+).

## PO decisions carried over from CTL-208 (PR #28)

| # | Question | Decision |
|---|---|---|
| 1 | Butcher can't sell anything; pigs unlock too slowly | Eggs, chicken meat and pork get village demand, sell at the stall and trade at the wholesale market. Livestock XP is earned **per animal fed** (1 XP each). |
| 2 | How should the farmer grow? | **Lease more plots** and **crop quality from Farming level**. |
| 3 | How should the vendor grow? | **Stall upgrades bought with money**: a display for more buyers and the ice box. Second stall stays at Business 6. |
| 4 | Workers out-earn everyone | **One side-job shift a day.** Labor 4's foreman pay is +40%. |
| 5 | Gate on right away? | Yes, per bot, in the ticket that lands its rule. |

## Tickets

| Id | Title | Depends on | Status |
|---|---|---|---|
| CTL-301 | World simulator: many actors on one engine, 5-year runs (solo, 4, 8 players) | — | todo |
| CTL-302 | World simulator: money ledger, season report and alarms | 301 | todo |
| CTL-303 | NPC vendors and NPC farms fill the gap | 302 | todo |
| CTL-304 | Population, size factor, ceilings and demand per resident | 303 | todo |
| CTL-305 | Animal products in the markets, Livestock XP per animal (butcher gate) | 304 | todo |
| CTL-306 | Side jobs: one shift a day, foreman pay (worker gate) | 302 | todo |
| CTL-307 | Plot leasing and crop quality from Farming level (farmer gate) | 304 | todo |
| CTL-308 | Stall upgrades: display and ice box (vendor gate) | 304 | todo |
| CTL-309 | Brains in core:ai: payback purchases and difficulty | 305, 306, 307, 308 | todo |
| CTL-310 | AI neighbors in the world, gates measured with neighbors on, alarms gate CI | 309 | todo |

Suggested order: 301 → 302 → 306 (independent) → 303 → 304 → 305/307/308 in any order → 309 → 310.

---

## CTL-301: World simulator: many actors on one engine, 5-year runs

**Why:** the doc's rule is that the simulator is built before the growth rules, so they're tuned against real
curves. This ticket is the runner; CTL-302 adds the money ledger and the report.

**Scope**
- New in `tools/sim-bots`: a `World` runner that plays one `GameState` with many players, each driven by a brain,
  through `reduce(state, PlayerAction(id, action))`. The current `Bot` classes become brains that act for a given
  player id (solo `Bot.play` keeps working on top of this, so `BalanceGateTest` doesn't change).
- A day: every actor plans its day in a fixed order (by player id), then sleeps; the night runs once when all are
  asleep (the engine already waits for everyone). Actor order rotates by one each day so no actor always shops first.
- Actors are tagged `HUMAN` or `NEIGHBOR`. In this ticket both use the same brains on Normal; the tag only counts
  toward the size factor later (CTL-304) and the fairness line.
- **Scenarios** (v1), each 5 years = 560 days, seeds 1–5:

  | Scenario | Humans | Neighbors | Roles in order (repeat as needed) |
  |---|---|---|---|
  | `solo` | 1 Farmer | 4: Vendor, Butcher, Worker, Farmer | — |
  | `server-4` | 4: Farmer, Vendor, Butcher, Worker | 1 Farmer (the empty 5th role; Fisher has no brain yet) | — |
  | `server-8` | 8: Farmer, Vendor, Butcher, Worker, ×2 | 0 | — |

- `./gradlew :tools:sim-bots:run --args="world"` runs all scenarios; `--args="world solo 1"` runs one scenario and one
  seed. The existing season report stays the default with no args.
- Speed budget: the full run (3 scenarios × 5 seeds × 560 days) finishes in under 3 minutes on CI; if it can't,
  the PR says what's slow, and CI runs seeds 1–2 only.

**Acceptance criteria**
- [ ] A world with 2 farmers and 1 vendor plays 10 days; each actor's actions are logged under its own player id and
      the night runs exactly once a day.
- [ ] Same scenario and seed twice → identical final `GameState` (test pins a hash of the save for `solo`, seed 1,
      day 112).
- [ ] The solo `Bot.play` results for the four bots are unchanged (existing BotsTest and BalanceGateTest pass as is).
- [ ] All three scenarios run 560 days for seed 1 with zero engine rejections caused by actor ordering (a rejection
      the brain could have avoided is a brain bug; list any left in the PR).

---

## CTL-302: World simulator: money ledger, season report and alarms

**Rules (engine, core:sim)**
- Every peso that changes hands is tagged with a `MoneyFlow` kind. In from outside the players: `TOWN_BUYERS`
  (stall sales to residents), `WHOLESALE_SELL`, `SALARY` (side jobs), `LOAN_OUT`, `SAVINGS_INTEREST`, `HILOT_REFUND`
  if any. Out to outside: `WHOLESALE_BUY`, `RENT`, `PERMITS`, `UPGRADES` (catalog purchases), `LOAN_INTEREST`,
  `LOAN_REPAY`, `HILOT`, `FEED_AND_SEED`. Between players (trade, joint accounts later): `PLAYER_TO_PLAYER`, which
  nets to zero. Names may change to fit the code; the PR lists the final set.
- `GameState` keeps a running total per kind for the current season (saved, reset on the season's first morning, the
  last season's totals kept in `lastSeasonFlows` for the report).

**Simulator report: one row per season per scenario (mean of the seeds)**
- Population and prosperity (fixed 120 / `n/a` until CTL-304).
- Per good: demand, supply (players + NPCs), average stall price ÷ base, NPC vendors' share of units sold.
- Money supply: total players' cash + savings − loans, the season's in and out by `MoneyFlow`, and the % change.
- Per actor: net worth (cash + savings − loans − debt + owned upgrades at purchase price), and the top/bottom ratio
  (humans only, and humans + neighbors).
- Income per hour of the day's active time: job vs business, per role.
- Worst season per role (net cash change).

**Alarms (doc: "Known risks and the world simulator")**, printed under each scenario, one line each:
- A good's average price outside 0.7–1.4× base for a whole season.
- Money supply up more than 10% in a season.
- Top/bottom net worth over 3×.
- A role losing money for a whole season.
- A town stuck (no population change) for 2 years (active from CTL-304).
- Job income per hour above 85% or below 55% of business income per hour (the doc targets about 70%; risk 2).

In this sprint alarms **print, they don't fail CI**, until CTL-310 turns them into a gate.

**Acceptance criteria**
- [ ] Ledger invariant, property test over 112 days of every bot: the sum of all `MoneyFlow` totals equals the change
      in total player cash + savings − loans, to the peso, every day.
- [ ] `PLAYER_TO_PLAYER` nets to zero in a 2-player test that trades (or the test is skipped with a note if no
      player-to-player trade exists yet).
- [ ] The season table prints for `solo`, `server-4`, `server-8` and a test pins its text for `solo`, seed 1, year 1.
- [ ] Each alarm has a unit test with a hand-made season row that trips it and one that doesn't.
- [ ] CI's `develop` job runs `world solo 1` (one seed, 1 year) as part of `:tools:sim-bots:test`; the full run is
      in the `main` build job beside the season report. The PR pastes the full baseline report (this is the
      "before" every later PR compares against).

---

## CTL-303: NPC vendors and NPC farms fill the gap

**Rules** *(tunable)*
- Replace the fixed `NPC_VENDOR_SHARE_PERCENT = 70`. At the start of each buyer wave, NPC vendors bring, for each
  good: **max(floor × waveDemand, fill × waveDemand − playersListed)**, with fill = 90% and floor = 10%. Rounded half
  up to whole units. `playersListed` is what all players have on display for that good at the wave's start.
- NPC vendors keep selling at the Fair tier with their current buyer weight.
- Wholesale overnight: NPC farms top the stock back toward its normal level (1.2 days of demand) **minus what players
  sold into the market that day**, at the existing restock speed. So players selling a lot of a good push NPC farms
  out before they push the price down.

**Acceptance criteria**
- [ ] With no player listing, NPCs bring 90% of each wave's demand.
- [ ] With players listing 50% of a wave, NPCs bring 40%; with players at 85% or more, NPCs bring the 10% floor.
- [ ] Wholesale: a day where players sold 60 kg of tomato into the market makes the overnight NPC top-up 60 kg
      smaller than on a day with no player sales (same starting stock).
- [ ] Simulator, `server-8`: no good's average price is below 0.7× base in any season of year 1 (it was the risk the
      doc's back-of-envelope run found). If it is, the PR says which good and why.
- [ ] The four solo bots stay in or near their current numbers; the PR shows the report before and after.

---

## CTL-304: Population, size factor, ceilings and demand per resident

**Rules** *(tunable)*
- `GameState` gets `population` and a `sizeFactor` fixed at world creation from the number of human players:
  **(humans + 2) / 3**, kept as a fraction (numerator over 3) so no `Double` rounding drifts. Players joining later
  don't change it.
- Starting population = round half up (120 × sizeFactor): 1 → 120, 2 → 160, 4 → 240, 8 → 400.
- Demand per resident per day = the current village table ÷ 120 (rice 1.0 kg, tomato 0.833 kg …); keep it in
  milli-units per resident so 120 residents give exactly today's table. Daily demand of a good = round half up
  (per-resident × population). The wholesale normal stock follows (1.2 days of the new demand).
- **Ceilings:** Village up to 300 × sizeFactor (1 → 300, 8 → 1,000). Town (1,000 × f) and City (3,000 × f in v1) are
  stored for later but no promotion happens in this sprint (promotion needs projects).
- **Natural growth**, on the season's first night: if prosperity ≥ 70, population grows by 1% + 2% × (prosperity − 70)
  / 30, so 1% at 70 and 3% at 100, rounded down to whole residents, capped at the ceiling. Below 70: no change. It
  never shrinks.
- **Prosperity** (0–100), computed each night, the season's average used for growth. Four parts, 25 points each:
  1. Goods at fair prices: share of goods whose day's average stall price is within 0.85–1.15× base, × 25.
  2. Jobs filled: 25 until job vacancies exist (later), then the share filled.
  3. No unpaid debts to the Village Fund: 25 × share of players with `debt == 0`.
  4. No storm damage left unrepaired: 25 until repairs exist (later).
  Parts 2 and 4 are placeholders, each marked in `Balance` with a KDoc saying which system replaces them.
- **Project jumps:** an engine function `completeProject(size)` adds +10 / +20 / +40 × sizeFactor residents (small,
  medium, big), capped at the ceiling. No action calls it yet; it's here so the simulator can test the pace check.

**Acceptance criteria**
- [ ] Starting population and the village ceiling match the table above for 1, 2, 4 and 8 humans.
- [ ] At population 120 the demand table is exactly today's; at 300 every good's demand is 2.5× (rounded half up).
- [ ] Growth: prosperity 70 → +1, 100 → +3 residents per 120; 69 → 0; never above the ceiling; never down.
- [ ] Pace check (doc): `solo` with natural growth only gains 15–30 residents in 2 years (8 seasons), mean of 5 seeds.
      Add a simulator scenario `solo-projects` that calls `completeProject` for the three big Town projects and
      three small ones over 2 years and reaches 300 (± one season).
- [ ] Simulator: `server-8` starts at 400 residents; at day 30 the four roles' day-30 income needs 20–25% of the
      town's spending as profit (the doc's check). The PR prints that share for 1, 4 and 8 players.
- [ ] Save codec: population, size factor and the season's prosperity are saved; old saves load with 120 / 1.0.

---

## CTL-305: Animal products in the markets, Livestock XP per animal (butcher gate)

**Rules**
- Add to the demand table at 120 residents *(tunable)*: egg 240 pieces a day, chicken_meat 25 kg, pork 35 kg (so per
  resident: 2 eggs, 0.208 kg, 0.292 kg). They sell at the stall like produce (waves, tiers, regulars, NPC fill-the-gap)
  and trade at the wholesale market (normal stock 1.2 days of demand, same formulas).
- Feeding gives 1 Livestock XP **per animal fed** (8 chickens = 8 XP). The diminishing rule (half XP past 30 repeats
  in a day) counts per animal fed.
- Remove eggs from `NotTraded`; update `StallTest`.

**Acceptance criteria**
- [ ] A stall stocked with 30 eggs at 06:00 sells eggs against egg demand; wholesale buys and sells eggs and pork.
- [ ] Feeding 8 chickens gives 8 Livestock XP (10 for the butcher, +25%).
- [ ] With 8 chickens fed daily, the butcher reaches Livestock 2 (100 XP) by about day 10.
- [ ] ButcherBot: `pendingPo` removed; mean of 5 seeds in range (week 1 ₱0 or more, days 24–30 ₱2,000–2,800).
- [ ] Simulator: egg, chicken and pork prices stay within 0.7–1.4× base in `server-8` (two butchers there).

---

## CTL-306: Side jobs: one shift a day, foreman pay (worker gate)

**Rules**
- A player can work **one side-job shift per day** (`ShiftAlreadyWorkedToday` rejection for a second).
- Labor 4 unlocks foreman pay: +40% on side-job pay. Order: base by level, × 1.4 at Labor 4+, × 1.15 for the worker's
  core perk, rounded half up.
- Salaries don't grow with population in this sprint. The simulator's job-vs-business line (risk 2) shows how far
  they drift; the fix is a PO decision after CTL-310.

**Acceptance criteria**
- [ ] A second shift on the same day is rejected; the next day it's allowed.
- [ ] Labor 4 worker: base ₱530 × 1.4 × 1.15 = ₱853.
- [ ] WorkerBot: `pendingPo` removed; week 1 ₱350–500 and days 24–30 ₱700–900 (mean of 5 seeds).
- [ ] The PR prints job vs business income per hour for each year of `solo` (no gate).

---

## CTL-307: Plot leasing and crop quality from Farming level (farmer gate)

**Rules** *(tunable)*
- Lease an extra plot at the Village Hall: ₱1,500 once, plus ₱150 rent per plot per season (charged on the season's
  first night, like other renewals). **Plot cap per player by settlement level:** Village 12 (Town 20 and City 30 are
  stored for later). A farmer's 4 starting plots count toward the 12.
- Leasing goes through `MoneyFlow.UPGRADES` (the one-time fee) and `RENT` (the season rent).
- Quality: at harvest each crop rolls normal, silver or gold. Chance by Farming level: silver 5% + 3% a level; gold
  1% a level from Farming 3, and 15% at Farming 10 (the doc's "gold-quality harvests" unlock). Silver sells for +25%,
  gold +50% at the stall and the wholesale market.
- Quality is tracked per batch in the inventory, so a kg of gold tomatoes is not a kg of normal tomatoes. Quality
  goods count toward the same good's demand.

**Acceptance criteria**
- [ ] Leasing the 13th plot is rejected (`PlotCapReached`); rent is charged per leased plot each season.
- [ ] Over 10,000 harvests at Farming 5 the silver and gold shares match the table within 1 point.
- [ ] A gold tomato sells for 1.5× a normal one at the same stall and tier.
- [ ] Payback: an extra tomato plot pays back its ₱1,500 within 5–10 days at Farming 1 in its best season (test).
- [ ] FarmerBot: `pendingPo` removed; in range (week 1 ₱300–500, days 24–30 ₱1,800–2,500).
- [ ] Simulator, `server-8` (two farmers + neighbors leasing): vegetable prices stay within 0.7–1.4× base in year 1.

---

## CTL-308: Stall upgrades: display and ice box (vendor gate)

**Rules** *(prices tunable)*
- **Stall display:** ₱3,000, buyer weight × 1.15 for that stall. One per stall.
- **Ice box:** ₱4,000, sets the existing `Player.iceBox` (+2 shelf days, `Balance.ICE_BOX_EXTRA_DAYS`, already in the
  night's spoilage).
- Bought at the Hardware Store (08:00–18:00), 10 min, no stamina. Owned by the player and saved. Purchases go
  through `MoneyFlow.UPGRADES`. Buying one you own is rejected (`AlreadyOwned`).

**Acceptance criteria**
- [ ] With equal stock and tier, a stall with the display sells about 15% more of a contested wave.
- [ ] With an ice box, tomatoes last 5 days (3 + 2).
- [ ] Payback test: the display pays back within 5–10 days for a vendor selling a full morning wave.
- [ ] VendorBot: `pendingPo` removed; in range (week 1 ₱400–700, days 24–30 ₱2,000–2,800).

---

## CTL-309: Brains in core:ai: payback purchases and difficulty

**Why:** the doc says AI neighbors use the same logic as the balance bots, so the bots that test the economy are the
neighbors you compete with. The game (and later the server) needs them at runtime, so they can't live in `tools`.

**Scope**
- New module **`core:ai`** (KMP, convention plugin, depends on `core:sim` and `core:model` only, no UI, no platform
  APIs, deterministic with `SeededRandom`). It holds a `Brain` per role: `planDay(state, playerId): List<Action>` or
  an equivalent that only proposes actions; the caller applies them with `reduce`. Move the four bots' decision logic
  here; `tools/sim-bots` keeps the runners, report and gates and depends on `core:ai`. Update CLAUDE.md's module
  table and dependency rules.
- **One shared purchase rule** for every brain: buy an upgrade (plot lease, display, ice box, animals, coop) when its
  expected payback is within the difficulty's limit and the brain keeps a week of its costs in cash after buying.
  Expected payback = price ÷ expected extra profit a day, from the brain's own last 7 days.
- **Difficulty** changes how well a brain decides, never what it may do *(tunable)*:

  | | Easy | Normal | Hard |
  |---|---|---|---|
  | Buys an upgrade when payback is within | 15 days | 10 days | as soon as it pays back within the season |
  | Pricing mistakes | tier off by one on 25% of listings | 10% | none |
  | Uses savings | no | idle cash it won't spend for a season | same as Normal |

- The 112-day year report per bot (cash on the last day, upgrades bought, skill levels reached) prints; it doesn't
  gate.

**Acceptance criteria**
- [ ] `core:ai` builds for every target and has no dependency outside `core:sim`, `core:model`, `core:common`
      (a Gradle check or test that fails on a forbidden dependency).
- [ ] The four solo gates still pass with the brains moved and the shared purchase rule on (Normal).
- [ ] A test with a fixed state: Hard buys the display on the first day it pays back; Normal waits until payback is
      ≤ 10 days; Easy until ≤ 15; none buys when it would leave less than a week of costs.
- [ ] Same seed, same difficulty → same actions (determinism test per brain).
- [ ] Year report prints and a test pins its determinism per seed.

---

## CTL-310: AI neighbors in the world, gates measured with neighbors on, alarms gate CI

**Rules**
- A new solo world (a `GameState.newSolo(seed, role, difficulty)` beside the existing `newFarmer`/`newVendor`/…
  factories) creates the human plus **4 AI neighbors** (Vendor, Butcher, Worker, Farmer until a Fisher
  brain exists) as real players flagged `isNeighbor`, on a difficulty chosen at world creation (default Normal).
  Neighbors don't count toward the size factor.
- A server world fills **empty core roles** with neighbors the same way (`server-4` gets 1, `server-8` none). When a
  human later joins into a neighbor's role, the neighbor stays (it isn't removed or replaced) in this sprint.
- Neighbors are driven by `core:ai` at the start of each day before the humans act (offline game) and by the
  simulator in tools. The app wiring is M2.

**Balance gate (doc: "How this changes balancing")**
- The four bots' week-1 and days 24–30 targets are now measured **in the `solo` world** (population 120, 4 neighbors
  on Normal), not alone. Retune within the rules; any bot that can't reach its range gets `pendingPo` with the reason.

**Simulator**
- Add scenario `solo-hard` (neighbors on Hard).
- **Alarms become a CI gate** for `solo`, `server-4` and `server-8` on the `main` build job: a tripped alarm fails the
  run unless it's listed in a `WAIVED_ALARMS` table with a PO reason (the same pattern as `pendingPo`). The `develop`
  job still runs the short `world solo 1`.

**Acceptance criteria**
- [ ] A new solo world has 5 players, 4 flagged as neighbors, size factor 1.0 and population 120.
- [ ] A neighbor's actions go through `reduce` like a human's (a test shows a neighbor rejected for an action a human
      would be rejected for).
- [ ] All four balance gates pass in the `solo` world (or carry a `pendingPo` the PR explains).
- [ ] `solo-hard`: top/bottom net worth (humans + neighbors) after 5 years is printed; the 3× line is an alarm here.
- [ ] Alarm gate: a test with a forced price crash fails the gate; adding it to `WAIVED_ALARMS` passes it.
- [ ] The PR pastes the full 5-year report for all four scenarios and lists every alarm left, waived or not.

---

## After this sprint (not in scope)

The doc's other risks get their own scenarios once the systems they need exist: idle server (risk 3), everyone on one
role (5), La Niña year (6), next-generation saves (7), rewarded ads (8). Town projects you can build, promotion to
Town, and job vacancies for prosperity come with M3/M5.
