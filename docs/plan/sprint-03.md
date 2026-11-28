# Sprint 3: the world simulator, and our growth decisions run through it (finishes M1)

**Sprint goal:** build a world simulator that plays years of Cute Town Life on the real engine, then run the design
doc's **Growth model** decisions through it, so we see what breaks before M2 builds on top. The output of this sprint
is **data and findings**, not tuned bots: CSVs, a report with checks, and a findings ticket that turns into design
doc decisions.

We want the game **not broken, balanced, and still satisfying**. Part A builds the tool and the checks for those
three. Part B codes each growth rule so the simulator can play it, and reports what it found. About four weeks of
evenings (19 tickets; Part A is done except CTL-305).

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
8 players 3.33), raised each season as more humans play (never lowered). NPC vendors and NPC farms **compete**:
they fill the market exactly until players hold most of it. The 4 AI
neighbors play by the same engine rules as players, with the same brains as the balance bots. Players grow in three
phases: money upgrades that pay back in 5–10 days (first season), skills (years 1–2), assets (year 2+).

## PO decisions carried over from CTL-208 (PR #28)

| # | Question | Decision |
|---|---|---|
| 1 | Butcher can't sell anything | Eggs, chicken meat and pork get village demand, sell at the stall and trade at the wholesale market. Livestock XP is **per animal fed** (1 XP each). |
| 2 | How should the farmer grow? | **Lease more plots** and **crop quality from Farming level**. |
| 3 | How should the vendor grow? | **Stall upgrades bought with money**: a display and the ice box. Second stall stays at Business 6. |
| 4 | Workers out-earn everyone | ~~One side-job shift a day; foreman +40%.~~ Replaced by Design Review M1 below. |

## PO decisions from Design Review round 1 (2026-11-28)

The design doc's Design Review tab has 24 issues from five reviewers. Decided (written into the doc as decided):

| Item | Decision | Ticket |
|---|---|---|
| B1 | Yields, project costs, plot rent and land tax the doc lacks are **back-solved by the simulator** from the Balancing targets as tunable defaults; the PO approves them. A Part B ticket that needs one that isn't in the ticket: propose it under "Numbers used" with the run that shows it. | 317, 308, 310, 315 |
| B2 | NPC supply = clamp(D − L, 25% D, D) on **effective listings**; neutral price = exactly base | 306 |
| B3 | One canonical night order (AI and helpers → stall sales → cash flows → production → ageing → overnight jobs → incidents → wholesale restock → weather queue → season-end → year-end). Sales settle at night; shoppers are visuals, haggles are seeded rolls. | 316 |
| B4 | Shared pools are used in real-time order; prices use the buyer's own hour (+5% after 06:00, +10% after 08:00); quarry nodes per player | 319 |
| B5 | **XP per action**, tuned so a focused day earns 110–130 XP in each skill (back-solved by the sim); automated work 50%; 50 XP tutorial bonus on day 1 | 318, 308 |
| B6 | Single sources for costs and unlocks. Plot action 5 min / 3 stamina; walk 1 min per 6 tiles; cast 20 min / 8; shift 240 min / 25; wholesale 05:00–10:00; second stall Business 6; deep sea Fishing 8; fertilizer Farming 2 | 316 |
| B7 | Fast vegetables (3–7 days, yields back-solved), slow staples: **rice 26 days** (Rainy → Typhoon), **corn 20** | 316, 310 |
| B8 | Early harvest on a typhoon warning (crops at ≥ 50% growth, 60% yield); super typhoon takes **at most 70%** of standing yield; projects never lose progress; "good day" = median daily net of the last 14 days | 316, 305 |
| M1 | Side jobs ₱280, foreman ₱400 at Labor 4, **2 shifts a day**, × the **town wage index** √(population ÷ starting population) | 309, 307 |
| M3 | Fairness on **net worth gained since day 1** (or join day). Net worth = cash + goods at wholesale + assets at 80% buy-back − debt. "Played well" = the careful bot. Every check is the **median of 5 seeds**. Milestones = skill level, unlock, rank, finished project or heart (purchases don't count). | 305 |
| M7 | The size factor **ratchets** each season from active humans; late-joiner kit | 307 |
| M8 | Money supply = all player and AI cash + deposits (the Village Fund apart); alarm at **25% a season in year 2, 12% from year 3**. More Town projects with doubled jumps, mastery stars in v1, an **8-year scenario** beside the 5-year default. Town on days 190–260, City on days 560–672. | 305, 314 |

Still open, and may change these tickets: **M2** (jobs vs business measure, salary index: CTL-305's "jobs vs business"
check stays advisory), **M6** (away rules: CTL-305's "idle is safe"), **M10** (sub-roles: CTL-310), M4, M5, M9, M11–M15,
N1, N2 (no sprint 3 ticket yet).

## PO answers to Part A questions (PRs #34, #35, #38, #40)

| PR | Question | Answer |
|---|---|---|
| #34 | `seeds` is a count | Yes, a count (1..N). Keep it. |
| #34 | Accept `FISHER` / `STUDENT` in scenarios? | Not yet. They fail as unknown until their brains exist. |
| #35 | Ledger invariant with loans | Both views as built are the definition: all flows = Δ(cash + savings − debt); all flows except loan principal = Δ(cash + savings − loans − debt). |
| #35 | Does waiting count as active time? | **No.** Active time = minutes on actions and travel (the Design Review M2 proposal). CTL-305 adds a `Wait` action that doesn't count, and the vendor bot uses it. |
| #35 | Column meanings (`income`, `players_listed`, `avg_price_to_base`) | Confirmed as written. |
| #38 | Sweep columns until CTL-305 | OK. CTL-305 adds its pass/warn and measured columns to the same row. |
| #38 | Tunables saved per world, defaults included | OK, intended: a world keeps the numbers it was created with. |
| #40 | Greedy has nothing to buy | Fine until upgrades exist (CTL-310, 311) and payback buying (CTL-312). |
| #40 | An idle vendor goes broke on stall rent | A real finding: it's what Design Review M6 (away rules) is about. Leave the rule; CTL-305's "idle is safe" check reports it. |
| #40 | Seat order matters among vendors | Yes, add it as a check in CTL-305 ("same brain, any seat"). |
| #40 | Greedy "sells everything" adds nothing | OK. |

## Tickets

**Status lives in [../STATUS.md](../STATUS.md)**, not here.

| Id | Title | Depends on |
|---|---|---|
| **Part A: the simulator** |  |  |
| CTL-301 | World runner: many players on one engine, scenarios as files | — |
| CTL-302 | Money ledger and CSV export | 301 |
| CTL-303 | What-if overrides and sweeps (tunables as data) | 301 |
| CTL-304 | Play styles: careful, casual, greedy, idle | 301 |
| CTL-305 | Checks: not broken, balanced, satisfying (report) | 302, 304 |
| CTL-317 | Back-solve: find the value that puts a check in its band | 305 |
| **Part B: growth rules through the simulator** |  |  |
| CTL-316 | Design Review numbers: night order, pacing costs, slow staples, storm caps | 305 |
| CTL-306 | NPC supply competes on price; effective listings | 305 |
| CTL-307 | Population, ratcheting size factor, wage index, late joiners | 306 |
| CTL-318 | XP per action, back-solved to 110–130 a focused day | 317 |
| CTL-308 | Animal products in the markets | 307, 318 |
| CTL-309 | Side jobs: flat rates, two shifts a day, wage index | 305 |
| CTL-310 | Plot leasing, crop yields and quality from Farming level | 307, 316, 317 |
| CTL-311 | Stall upgrades: display and ice box | 307 |
| CTL-315 | Sell a live animal at a market-based price (PO decision from D-203) | 308 |
| CTL-319 | Shared stock on servers: real-time order, price by own hour | 305 |
| CTL-312 | Brains in core:ai: payback purchases and difficulty | 308, 309, 310, 311, 318 |
| CTL-313 | AI neighbors in the world | 312 |
| CTL-314 | Findings run: all scenarios, 5 and 8 years, results committed | 313, 315, 316, 319 |

Suggested order: 305 → 317 → 316 → 309 → 306 → 307 → 318 → 308 / 310 / 311 → 315 → 319 → 312 → 313 → 314.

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

*Updated 2026-11-28 with Design Review M3, M8, B5, B8 and the Part A answers above.*

**Scope:** the report reads the CSVs and prints, per scenario, a **checks table**: each check's name, the measured
number, its band, and pass / warn / n/a. Checks are advisory this sprint (they never fail CI). Bands and definitions
live in `tools/sim-bots/checks.json` so the PO can change them without code. They come from the design doc's
Balancing targets and its "Health and satisfaction targets".

**Definitions (Design Review M3, decided)**
- **Every check is the median of the scenario's seeds** (5 by default), not the mean. The existing balance gate
  moves to the median too.
- **"Played well"** = the `CAREFUL` style.
- **Net worth** = cash + savings + goods in inventory at today's wholesale sell price + assets at 80% of what was paid
  − loans still owed − debt. Replaces today's `net_worth` column (upgrades at purchase price). Assets today: animals,
  coop and pen capacity, the ice box; later tickets add theirs.
- **Gained net worth** = net worth − net worth on the actor's first day (day 1, or its join day from CTL-307). The 3×
  line uses gained net worth, so starting kits don't trip it.
- **Active time** = minutes spent on actions and travel. Add an engine `Wait(minutes)` action that moves the clock and
  costs nothing but does **not** count as active; the vendor bot waits between stall rounds with it instead of
  `Walk` (PR #35 question 2). `active_hours` and income per hour use active time.
- **Milestones** = a skill level reached, an unlock (a new crop, animal, job band, stall), a rank, a finished project
  or a heart. **Purchases don't count.** Add `milestones` to `actors.csv` (count in the season) and log each one in
  `milestones.csv` (scenario, seed, day, actor, kind, what), so gaps can be measured.
- **Money supply** (M8) = all player and neighbor cash + deposits. The Village Fund is counted apart (when it
  exists). Every `MoneyFlow` kind is classed as a **faucet** (in from the town), a **sink** (out to the town) or a
  **transfer** (between actors); `town.csv` gets `faucets`, `sinks`, `transfers` per season.
- **Good day** (B8) = the actor's median daily net over the previous 14 days.

**1. Not broken**

| Check | Band |
|---|---|
| Price stability | Every good's season average stall price within 0.7–1.4× base |
| Money supply | Up no more than **25% a season in year 2** and **12% a season from year 3** (year 1 isn't checked: everyone starts at ₱1,500) |
| No runaway player | Top / bottom **gained** net worth ≤ 3× at day 30 and at each year end (humans; and humans + neighbors) |
| No losing role | No role's careful player loses money over a whole season |
| No exploit | No actor's income per active hour above 2× the scenario's median |
| No debt spiral | No actor's debt grows for 2 seasons in a row |
| Same brain, any seat | Two actors with the same role, style and difficulty end within 10% of each other's gained net worth (PR #40 question 3) |

**2. Balanced**

| Check | Band |
|---|---|
| Roles even | Each role's careful income per active hour within ±20% of the roles' median, from the end of season 1 |
| Jobs vs business | Side-job income per active hour 55–85% of business per hour (target about 70%). Advisory until Design Review M2 settles how it's measured. |
| Early targets | Week 1 and days 24–30 in the doc's ranges per role (the current bot targets, now the median of seeds) |
| Skill pace (B5) | A careful actor reaches level 5 in its core skill on days 25–35 and level 8 on days 150–185; a Farmer's Rainy and Typhoon XP is at least 80% of its Dry XP |
| AI fair | Neighbors on Normal within ±15% of a careful human of the same role (from CTL-313) |

**3. Satisfying**

| Check | Band |
|---|---|
| Steady progress | Year 1: each season's income ≥ the season before (the typhoon season may dip, but recovers the next); from year 2: each season ≥ the same season last year |
| Something to look forward to | Careful actor's median gap between milestones ≤ 7 days in season 1, ≤ 14 days in years 1–2; longest gap ≤ 28 days through year 6 (M8; years past the run print `n/a`) |
| Choices matter | Careful vs greedy net worth after 3 years within 30% of each other |
| Bad luck hurts, doesn't ruin (B8) | A storm's loss ÷ good-day income ≤ 2.0 (≤ 3.0 for a super typhoon), all seeds, `la-nina` included; income back to a good day within 7 days |
| Casual welcome | Casual net worth after year 1 at least 50% of careful |
| Idle is safe | An idle player is never in debt and keeps a positive income (expected to warn until Design Review M6) |
| Tycoon pace | Careful reaches ₱1,000,000 net worth in 2.5–3.5 years; casual in 4.5–6.5 |
| Town pace (M8) | Town on days 190–260, City on days 560–672 (`n/a` until promotion exists) |
| Phone-sized sessions (M3) | A careful actor makes at most 150 actions a day (median day per season) |

Checks that need a later rule (population, AI, promotion) print `n/a` until it lands.

**Acceptance criteria**
- [ ] Each check has a unit test with a hand-made CSV that passes it and one that warns.
- [ ] Net worth follows the definition above (test: a player holding 10 kg of tomato and a ₱4,000 ice box counts
      10 × today's wholesale sell price + ₱3,200).
- [ ] `Wait` moves the clock without stamina and without active time; the vendor bot's active hours drop and its
      income is unchanged (seed 1, 112 days).
- [ ] `milestones.csv` logs every skill level the bots reach; a purchase logs nothing.
- [ ] Every `MoneyFlow` kind is a faucet, a sink or a transfer; faucets − sinks = Δ money supply each season (test).
- [ ] The gate and every check use the median of seeds.
- [ ] `world` prints a checks table per scenario and a summary line: passed / warned / n/a. `sweep.csv` gains a
      pass/warn and a measured column per check.
- [ ] Changing a band in `checks.json` changes the verdict without a rebuild.
- [ ] The PR pastes the **baseline**: every scenario's checks table on today's engine. This is the "before" for Part B.

---

## CTL-317: Back-solve: find the value that puts a check in its band

**Why:** Design Review B1 and B5 decided that the numbers the doc lacks (yields, XP per action, project costs, plot
rent) are back-solved by the simulator from the Balancing targets, and the PO approves them. Sweeps show a curve; this
finds the value.

**Scope (tools)**
- `world <scenario> --solve <tunable> --for "<check>" [--in from..to]`: finds the value of one whole-number tunable that
  puts the check's measured number in the middle of its band, by bisection (the check must move one way as the value
  grows; if it doesn't over the range, say so and stop). For a map tunable, `--solve name.key` solves one entry.
- `--solve` can be given several times: the solver then works through them in order, re-running earlier ones once
  after the last (one pass of coordinate descent), and reports if the second pass moved any value more than 5%.
- Output: `solve.csv` (each try: value, measured, verdict) and a one-line result: `tomatoYieldKg = 14 → farmer days 24–30
  ₱2,140 (band 1,800–2,500), 9 runs`. The result is a proposal: it changes no default. A ticket that uses it writes the
  value into `Tunables` and lists it under "Numbers used" as back-solved.
- Each run is the scenario's full seeds and years unless `--seeds` / `--years` say otherwise.

**Acceptance criteria**
- [ ] On a hand-made monotone toy check, bisection finds the band's middle within one step.
- [ ] A real solve (`solo`, vendor days 24–30 by `stallRent` or any tunable that moves it) converges and the found value
      gives an in-band result when run with `--set`.
- [ ] A non-monotone or out-of-range case stops with a clear message, not a wrong answer.
- [ ] Two solves with the same inputs give the same value.

---

# Part B: growth rules through the simulator

Every Part B PR has a **Findings** section: the checks tables for `solo`, `server-4` and `server-8` (plus any
scenario named in the ticket) before and after, what changed and why, and any what-if runs tried.

## CTL-316: Design Review numbers: night order, pacing costs, slow staples, storm caps

*New 2026-11-28 (Design Review B3, B6, B7, B8).* Brings the engine in line with decisions that change numbers or the
night, before the growth rules are measured on top.

**Rules** *(numbers tunable)*
- **Night order (B3):** `endDay` follows the canonical order: AI neighbors and helpers (a no-op hook until CTL-313) →
  stall sales wave by wave → cash flows (rent, wages, feed, loans, contracts, paydays, tax; debt allowed) → production
  → ageing and spoilage (after sales: an item sold on its last shelf day counts as sold) → overnight jobs (hook) →
  incidents (hook) → wholesale restock → weather queue → season-end → year-end. Steps that don't exist yet are named
  hooks with a KDoc, so later tickets plug in without reordering.
- **Weather queue (B3):** each night rolls the weather for **day + 3**; a storm is announced as soon as it's rolled;
  tomorrow's forecast is confirmed. Replace today's "tomorrow only + a storm roll a few days out".
- **Pacing costs (B6):** plant, water and harvest one plot: 5 min, **3 stamina** each. Side-job shift 240 min / 25
  (unchanged). Wholesale market open **05:00–10:00** (it opens at the day's start today: keep that, and assert it).
- **Slow staples (B7):** rice **26 days** (planted in Rainy, harvested in Typhoon), corn **20 days**. Vegetables keep
  their 3–8 days. Their yields are back-solved in CTL-310.
- **Storm caps (B8):** a super typhoon takes **at most 70%** of standing yield (`stormCropLossPercent` SUPER_TYPHOON
  70..70; it no longer clears the plot). New action **`EarlyHarvest(plot)`**: allowed only while a typhoon or super
  typhoon is announced, on a crop at ≥ 50% of its growth; gives **60%** of its yield, plot cost as a harvest.
- The careful brains early-harvest when a typhoon or super typhoon is announced for tomorrow.

**Acceptance criteria**
- [ ] A golden test pins the night's order with one event per step (a sale on its last shelf day counts as sold,
      not spoiled).
- [ ] The weather for day + 3 is rolled each night, and a storm rolled tonight is in `stormWarnings` from tonight.
      The random stream changes, so results won't match old runs seed for seed; the PR says so.
- [ ] Plot actions cost 3 stamina; rice takes 26 days, corn 20.
- [ ] A super typhoon leaves a full-grown 10 kg crop with 3 kg; `EarlyHarvest` at 50% growth gives 6 kg; it's rejected
      with no warning, or below 50% growth (typed rejections).
- [ ] Findings: the farmer's early targets, "bad luck" for `solo` and `la-nina`, and the "steady progress" check
      across the typhoon season.

---

## CTL-306: NPC supply competes on price; effective listings

*Rewritten 2026-11-28 (Design Review B2).* The old rule (NPCs bring 90% of demand minus player listings, 10% floor)
kept every market about 10% short, so prices never fell as players listed more, and a big pile of listings could
crash a rival's price. Now NPC vendors **compete**: they fill the market exactly until players hold most of it.

**Rules** *(numbers tunable, through CTL-303 `Tunables`)*
- **Demand per wave:** D = the good's day demand × the wave's share × the day's demand multiplier. Multipliers
  multiply and the product is capped at **2.0×**. Only the storm multiplier exists today (`buyerPercent`); route it
  through one `demandMultiplier` so paydays and festivals can plug in later. NPC supply and price use this same D.
- **Effective listing** (per player, per good, for the day):
  **min(listed, max(1.5 × what that player sold of that good yesterday, 20), stall cap 60)**, in the good's unit,
  rounded half up. The allowance of 20 and the stall cap of 60 are per-good tunables with these defaults.
  Only effective stock is on display: it's what buyers can buy and what counts for supply and price. The rest stays
  in the player's inventory, unsold, and ages and spoils as normal. A listing's effective amount is fixed at
  stocking time for the day.
- **NPC supply:** at the start of each buyer wave, NPC vendors bring stock until their stock on display equals
  **clamp(D − L, 25% × D, D)**, where L = players' effective stock still unsold at that moment. NPC stock left from
  an earlier wave counts toward it, and NPCs never take stock away. They sell at the Fair tier. This replaces
  `NPC_VENDOR_SHARE_PERCENT` (70) and the doc's old 90% / 10% rule.
- **Price:** `Pricing.retail` stays as it is (base × clamp((D ÷ stock)^0.45, 0.55, 1.8)), now with stock = everything
  NPCs brought that day + all effective listings. So a market where players hold up to 75% of demand prices at **exactly base**.
- **Buyer split:** unchanged (`buyerWeight`: priceFactor^−4 × (1 + regulars / 60), ×1.05 for a vendor), applied to
  effective stock only.
- **Wholesale:** overnight, NPC farms top the stock back toward its normal level (1.2 days of demand) **minus what
  players sold into the market that day**, at the existing restock speed. The wholesale price formula is unchanged.

**Acceptance criteria**
- [ ] No player listing: NPCs bring exactly each wave's D and the day's reference price is 1.00× base for every good.
- [ ] Players' effective stock at 50% of a wave's D → NPCs bring 50%. At 80% → NPCs bring the 25% floor, and the
      price equals `Pricing.retail` with stock = 105% of D.
- [ ] Effective listing: a player who sold 0 yesterday and lists 100 kg shows 20; sold 30 → 45; sold 50 → 60 (cap).
      The unshown 40–80 kg stays in inventory and spoils on its normal schedule.
- [ ] Multipliers of 1.5 and 1.7 combine to 2.0× (capped); a storm day alone keeps today's storm effect.
- [ ] Wholesale: a day where players sold 60 kg of tomato makes the overnight NPC top-up 60 kg smaller.
- [ ] Dumper test: one player lists 500 kg of rice every day and a farmer lists 30 kg. Over 28 days the farmer's
      rice never sells below 0.85× base.
- [ ] Findings: `server-8` and `one-role` price stability, the vendor's week 1 against ₱400–700 (the review measured
      about ₱4,800 a day on the old rule), and sweeps of the NPC floor 0.15..0.35:0.05 and the stall cap 40..80:20.

---

## CTL-307: Population, ratcheting size factor, wage index, late joiners

*Rewritten 2026-11-28 (Design Review M7, M1).* The size factor used to be fixed at world creation, but the usual
server starts with the host alone and friends join later, so the 8-player overload came back. Now the factor only
ever goes up, as people actually play.

**Rules** *(tunable)*
- `GameState` gets `population` and `sizeFactor`, kept as a fraction (numerator over 3):
  **sizeFactor = (activeHumans + 2) / 3**, at least 1.0. Neighbors never count.
- **Ratchet:** on each season's first night, activeHumans = the number of human players with at least one action in
  the last 28 days. If that gives a bigger factor than the current one, the factor goes up; it never goes down.
  When it goes up, population × new ÷ old (rounded half up) and every ceiling is recomputed. At world creation it
  is set from the humans present (1 → 1.0, 2 → 1.33, 4 → 2.0, 8 → 3.33).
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
- **Town wage index** (Design Review M1; CTL-309 adds the field and reads it): on each season's first night, after
  growth and the ratchet, `wageIndexPermille` = round half up (1000 × √(population ÷ round half up(120 ×
  sizeFactor))). It's 1000 at the start and 1581 at 300 residents on a solo world. Never below 1000.
- **Late joiners:** a scenario actor may have `joinDay` (default 1). On that morning the player joins with the
  role's starter kit plus **25% of the median net worth of the players already in the world, capped at ₱50,000**,
  as cash (a new `MoneyFlow` kind, for example `JOIN_GRANT`). Plot cap, stall slots and quarry nodes scale with the
  factor in their own tickets; this ticket only exposes `sizeFactor`.

**Acceptance criteria**
- [ ] Starting population and village ceiling match the table for 1, 2, 4 and 8 humans.
- [ ] Ratchet: a world of 1 human where 3 more join on day 20 has factor 2.0 from the next season's first night,
      and its population and ceiling are doubled then. If those 3 stop playing, the factor stays 2.0.
- [ ] At 120 the demand table is exactly today's; at 300 every good's demand is 2.5× (rounded half up).
- [ ] Growth: prosperity 70 → +1, 100 → +3 residents per 120; 69 → 0; never above the ceiling; never down.
- [ ] Wage index: 1000 at 120 / 1.0, 1581 at 300 / 1.0, 1000 at 240 / 2.0.
- [ ] A day-30 joiner into a world whose median net worth is ₱8,000 gets the kit + ₱2,000; with a median of
      ₱400,000, the kit + ₱50,000.
- [ ] Save codec: population, size factor, prosperity and the wage index are saved; old saves load with
      120 / 1.0 / 1000.
- [ ] New scenario `latejoin.json`: 1 human Farmer on day 1, then one more human (cycling Vendor, Butcher, Worker,
      Farmer) every 14 days up to 8.
- [ ] Findings: the doc's pace check (`solo`, natural growth only, gains about 20 residents in 2 years), a
      `solo-projects.json` scenario with the three big and three small projects reaching 300 in about 2 years, the
      share of the town's spending players need as profit at day 30 for 1, 4 and 8 players (doc: 20–25%), and
      `latejoin`: residents per actor stay 20–35, prices 0.7–1.4× base, and each joiner reaches at least 33% of
      the median net worth within 28 days.

---

## CTL-318: XP per action, back-solved to 110–130 a focused day

*New 2026-11-28 (Design Review B5).* The level table needs about 120 XP a day, but XP is 1–5 per action and actions per
day differ about 10× by skill (a butcher earned about 12 a day). XP now comes from a per-action table tuned per skill.

**Rules** *(tunable)*
- `xpPerAction` covers every action that pays XP, per skill. Livestock pays **per animal fed** and **per product
  collected**, plus **60 per animal butchered**; Business pays **1 per unit sold** and **5 per haggle** (when haggles
  exist). The half-XP-past-30-repeats rule counts per unit (per animal fed, per unit sold).
- **Back-solve** each skill's values with CTL-317 so a focused careful actor of that core role earns **110–130 XP a
  day** in its core skill over days 1–28 (median of seeds). Propose the table under "Numbers used".
- **Automated work** pays 50% of the XP of the actions it replaces (an `automatedXpPercent` tunable; no automation
  exists yet, so it's a rule with a test on a fake automated action).
- **Tutorial bonus:** +50 XP in the core skill on day 1, so a new player reaches level 2 that day.
- The worker's and butcher's core perks (+25% in their skill) stay.

**Acceptance criteria**
- [ ] Feeding 8 chickens gives 8 × the per-animal-fed value; selling 10 units at the stall gives 10 Business XP.
- [ ] Day 1 ends at level 2 in the core skill for every role.
- [ ] Each core role's careful bot earns 110–130 core-skill XP a day over days 1–28 (median of 5 seeds).
- [ ] Findings: the "skill pace" check (level 5 on days 25–35, level 8 on days 150–185; Farmer Rainy and Typhoon XP
      ≥ 80% of Dry) and the solved table with its `solve.csv`.

---

## CTL-308: Animal products in the markets

*Updated 2026-11-28: Livestock XP moved to CTL-318 (Design Review B5, XP per action for every skill).*

**Rules**
- Demand at 120 residents *(tunable)*: egg 240 pieces a day, chicken_meat 25 kg, pork 35 kg. They sell at the stall
  like produce and trade at the wholesale market (same formulas, NPC supply from CTL-306).
- Animal yields the doc lacks (days to adult, feed kg a day, eggs a day, meat kg) are **back-solved** with CTL-317
  against the butcher's early targets (Design Review B1) and proposed under "Numbers used".
- Remove eggs from `NotTraded`; update `StallTest`.

**Acceptance criteria**
- [ ] A stall stocked with 30 eggs at 06:00 sells eggs against egg demand; wholesale buys and sells eggs and pork.
- [ ] Findings: butcher early targets (week 1 ₱0 or more, days 24–30 ₱2,000–2,800), the "roles even" check, and the
      back-solved animal yields with their `solve.csv`.

---

## CTL-309: Side jobs: flat rates, two shifts a day, wage index

*Rewritten 2026-11-28 (Design Review M1).* Side-job pay had three different numbers in the doc, and back-to-back
shifts let a worker out-earn a stall. This replaces sprint 3's "one shift a day, foreman +40%" (PR #28, decision 4).
Side-job pay now follows the economy through the town wage index.

**Rules** *(tunable)*
- **Rates:** ₱280 a 4-hour shift below Labor 4; **₱400 as foreman from Labor 4**. Other Labor levels no longer raise
  the rate (remove `SHIFT_PAY_PER_LEVEL`; keep the Labor stamina discount and the shift XP as they are).
- **Pay** = rate × `wageIndexPermille` ÷ 1000 × 1.15 for the worker's core perk × (100 + mini-game bonus) ÷ 100,
  computed in integers and **rounded half up once, at the end**. The mini-game bonus is 0 until mini-games exist
  (M2); keep it as a tunable with a max of 20.
- **Wage index:** add `wageIndexPermille` to `GameState` (saved, default 1000, old saves 1000). Pay reads it.
  CTL-307 updates it each season; until then it stays 1000.
- **Cap:** at most **2 side-job shifts a day** per player; a third is rejected (`ShiftLimitReached`, with the
  limit). Shifts still can't overlap, and each must start at one of `SHIFT_STARTS`.
- **Worker perk:** besides +15% pay, the worker's **first business permit costs 50%** (rounded half up; the
  `PERMITS` flow records what was actually paid). The old "job permits free" goes.

**Acceptance criteria**
- [ ] Pay table (test): Labor 1 worker ₱322; Labor 4 worker ₱460; Labor 4 farmer ₱400; Labor 4 worker at index
      1581 ₱727; Labor 1 farmer at index 1581 ₱443.
- [ ] Two shifts on the same day are accepted; a third is rejected with `ShiftLimitReached`; the next day two more
      are allowed.
- [ ] A worker's first permit costs half its price and the second costs full; a farmer pays full for both.
- [ ] An old save loads with index 1000 and the same pay as a new world.
- [ ] Findings: a ShiftStacker brain (2 shifts every day, nothing else) against the doc's side-job targets (week 1
      ₱450–650, days 24–30 ₱700–950), the worker's early targets, and "jobs vs business" for each of the 5 years
      (the doc's risk 2). Note in the PR which numbers move once CTL-307's index is live.

---

## CTL-310: Plot leasing, crop yields and quality from Farming level

*Updated 2026-11-28: crop days are set in CTL-316 (Design Review B7); yields are back-solved (B1). Design Review M10
(sub-roles at half scale) is still open and not in this ticket.*

**Rules** *(tunable)*
- Lease an extra plot at the Village Hall: ₱1,500 once (`UPGRADES`), plus plot rent per plot per season (`RENT`,
  charged on the season's first night; the doc's first guess is ₱150–400, back-solved here). Plot cap per player:
  Village 12 (Town 20, City 30 stored for later; CTL-307's ratchet scales it with the size factor). A farmer's 4
  starting plots count toward it. A 13th is rejected (`PlotCapReached`).
- **Yields (B1, B7):** kg per plot for every crop, back-solved with CTL-317 so the careful farmer's days 24–30 land in
  ₱1,800–2,500 with fast vegetables (several harvests a season) and slow rice and corn (one). Propose the table under
  "Numbers used".
- Quality at harvest: silver 5% + 3% a Farming level; gold 1% a level from Farming 3, 15% at Farming 10. Silver sells
  +25%, gold +50% at the stall and wholesale. Tracked per batch in the inventory; quality goods count toward the same
  good's demand.

**Acceptance criteria**
- [ ] The 13th plot is rejected; rent is charged per leased plot each season.
- [ ] Over 10,000 harvests at Farming 5, silver and gold shares match within 1 point.
- [ ] A gold tomato sells for 1.5× a normal one at the same stall and tier.
- [ ] An extra tomato plot pays back its ₱1,500 within 5–10 days at Farming 1 in its best season (test).
- [ ] Findings: farmer early targets (week 1 ₱300–500, days 24–30 ₱1,800–2,500), harvests per plot per season for
      each crop, `one-role` prices, `la-nina` worst season, and the solved yields and plot rent with `solve.csv`.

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

## CTL-319: Shared stock on servers: real-time order, price by own hour

*New 2026-11-28 (Design Review B4).* Each player keeps their own clock, so on a server a player could sit at 05:00
("full stock, normal price") while others buy everything.

**Rules** *(tunable)*
- Shared pools (wholesale stock, the stall's buyer waves, contests later) are used in **real-time order**: the order
  actions reach `reduce`. That's already true in the engine; this ticket pins it with tests and makes the price fair.
- **Wholesale buy price by the buyer's own hour:** +5% from 06:00, +10% from 08:00 (replaces the single late
  surcharge from 08:00).
- Quarry nodes are per player with a server rate cap (no quarry yet: note only).
- **World runner:** an actor may have `startDelayMinutes` (its first action of the day waits that long on its own
  clock) and `realTimeOrder` per day, so a scenario can model players acting at different real times.
- New scenario `clock-skew.json`: 4 vendors offset 0 / 2 / 4 / 6 hours, plus a `WaitAtDawn` style (waits at 05:00 until
  every other actor has acted, then buys).

**Acceptance criteria**
- [ ] Wholesale buy price at 05:30, 07:00 and 09:00 is base, +5% and +10%.
- [ ] In `clock-skew`, wholesale stock never goes below zero and the vendors' average buy price spread is under 15%.
- [ ] A `WaitAtDawn` actor earns at most 1.1× a normal careful actor of the same role.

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
- [ ] The play styles from CTL-304 move into `core:ai` with the brains.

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

## CTL-314: Findings run: all scenarios, 5 and 8 years, results committed

**Scope**
- Run every scenario file, 5 years × 5 seeds, on the final engine of this sprint, plus **`solo-8y.json`** (the solo
  world for 8 years, Design Review M8; it runs in this ticket and in the `main` job, not on every `develop` push).
- Commit the results to `sim-results/sprint-03/`: the CSVs per scenario (`actors`, `town`, `goods`, `milestones`), the
  checks tables, every `solve.csv` used in the sprint, and `README.md` with the git commit, the overrides, how long
  the run took, and a one-line summary per scenario.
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

*Design Review B1 (2026-11-28):* the doc's pig example only adds up if wholesale equals base. Treat the 32 kg meat
yield as the sim's first guess: the Findings say whether butchering still earns about twice a live sale, and propose
a back-solved meat yield if not.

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
