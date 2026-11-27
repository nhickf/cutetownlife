# Sprint 2: more ways to earn, balance gate (M1)

**Sprint goal:** fix the rules sprint 1 exposed, add animals, side jobs, skills, the cooperative and storms, and turn
the Balancing targets into a failing CI check for four roles.

Same rules as sprint 1 (pure core:sim, deterministic, typed rejections, money in `Long` pesos, tunables in
`Balance`).

## PO decisions from sprint 1 (CTL-108, PR #9, and earlier PRs)

| # | Question | Decision |
|---|---|---|
| 1 | Farmer can't meet the day-1 target | Targets are **7-day averages**, not single days: "week 1" = days 1–7, "day 30" = days 24–30. No starter goods: a new farmer earning from day 4–5 is the intended feel. |
| 2 | Regulars never grow for a vendor who sells out | Selling out is a good day. +1 regular on a Cheap or Fair day where the stall **still had stock when the morning wave ended (10:00)**, or wasn't stocked for the morning at all. Running out before 10:00 changes nothing. Premium: −1. Range 0–60. |
| 3 | A 15:00 restock beats the morning | Not intended. NPC vendors **restock at the start of every wave**: they bring 70% of that wave's demand (C per wave, not per day). |
| 4 | Balance check: one day or a weekly average | Weekly averages (see 1). CI checks the mean over 5 seeds against each range. |
| 5 | Player id on actions; one clock or one per player | Actions are wrapped as `PlayerAction(playerId, action)`. **One clock per player**; the date is shared by the world (the design doc: each player's clock moves with their own actions, the day resolves when all have slept). |
| 6 | Season check for crops; eggplant regrow | The season is checked **at planting only**: the crop's grow days and yield are fixed then. Eggplant's second harvest needs ceil(grow days / 2) watered days counted from the first harvest, same yield. |
| 7 | Pricing big wholesale trades | A lot is priced at the **average of the quote before and after** the trade (midpoint). One quote per lot, no unit-by-unit loop, and dumping still moves the price. |
| 8 | Vendor's +5% buyers | A bigger **share**: the vendor's buyer weight × 1.05. Village demand stays the same. |
| 9 | Rent a player can't pay | Cash never goes negative. Unpaid rent becomes **debt** to the Village Fund, paid first from the next income. After 3 unpaid days the stall is **suspended** (can't stock) until the debt is paid. Nothing else is taken. |

Doc fixes found while deciding (the doc is updated):
- Skill unlocks follow the item catalog: Farming 2 unlocks carrot and pumpkin (not cabbage and eggplant, which are
  day 1); Livestock 2 unlocks pigs; breeding is Livestock 6.
- The porter shift starts at **05:00** (the doc said 04:00, before the player wakes).
- Diminishing XP is per **day**: the same action repeated more than 30 times in a day gives half XP.

| Id | Title | Depends on | Status |
|---|---|---|---|
| CTL-201 | Sprint 1 rule fixes (decisions 2, 3, 6, 7, 8, 9) | — | done |
| CTL-202 | Player actions and one clock per player (decision 5) | 201 | done |
| CTL-203 | Animals: chickens and pigs | 202 | done |
| CTL-204 | Side jobs | 202 | done |
| CTL-205 | Skills and XP | 203, 204 | in review |
| CTL-206 | Cooperative: savings and micro-loans | 202 | todo |
| CTL-207 | Storms and typhoons | 202 | todo |
| CTL-208 | Butcher and worker bots, balance gate in CI | 205, 206, 207, 209 | todo |
| CTL-209 | Sell a live animal (PO decision from D-203) | 203 | todo |

---

## CTL-201: Sprint 1 rule fixes

**Scope:** decisions 2, 3, 6, 7, 8 and 9 above, each with its own test. No new systems.

**Acceptance criteria**
- [ ] Regulars: a Fair day selling out at 13:00 gives +1; selling out at 09:00 gives 0; a Premium day −1; capped
  at 60.
- [ ] NPC vendors bring 70% of each wave's demand at the start of that wave; a 15:00-only stall no longer sells
  more per kg listed than a 06:00 stall at the same tier (test with equal stock).
- [ ] A crop planted on the last Dry day keeps its Dry grow days and yield after the season changes.
- [ ] Eggplant: second harvest after 3 watered days (ceil(5 / 2)), counted from the first harvest.
- [ ] Selling 100 kg at once pays the midpoint of the quotes before and after; two 50 kg sales in a row pay about
  the same total (within ₱1 per kg).
- [ ] Vendor perk: buyer weight × 1.05 (test against a non-vendor with equal stock and tier).
- [ ] Rent with ₱0 cash adds ₱100 debt, cash stays 0; debt is paid first from the next income; 3 unpaid days
  suspend the stall (stocking is rejected with `StallSuspended`) until the debt is cleared.

---

## CTL-202: Player actions and one clock per player

**Scope**
- `PlayerAction(playerId: String, action: Action)` is what `reduce` takes; the single-player helpers pass `p1`.
- Each `Player` has its own `Clock` and stamina. `GameState.date` stays shared.
- `Sleep` marks that player asleep; the night resolves when **every** player is asleep (offline: at once).
- Rejections name the player. Unknown player id is a typed rejection.

**Acceptance criteria**
- [ ] Two players act at different clock times on the same day; the day resolves only after both sleep.
- [ ] A stall stocked by player 2 at 11:00 still gets the 46% share computed from player 2's stock time.
- [ ] Every sprint 1 test still passes through the single-player helpers (no behaviour change for one player).
- [ ] Old saves (version 1) load through a migration to version 2 that moves the clock and stamina onto `p1`.

---

## CTL-203: Animals: chickens and pigs

**Rules**
- Livestock permit ₱2,500 (₱250 renewal per season). The butcher starts with a coop and pen lease, a meat stall
  and ₱9,000 (`GameState.newButcher(seed)`), and pays 15% less for feed (core perk).
- Buy a chick ₱120 (day 1) or a piglet ₱2,500 (Livestock 2). Feed ₱25 per kg from the cooperative.
- Feeding all animals is one action: 15 min, 5 stamina, uses each animal's daily feed.
- *(tunable)* Chicken: adult after 7 fed days, eats 0.2 kg feed a day, lays 1 egg a day when fed and adult.
  Pig: ready after 21 fed days, eats 2 kg feed a day.
- Happiness 0–100: +10 for a fed day, −20 for an unfed day. An unfed day gives no egg and no growth. Animals never
  die from neglect.
- Butcher an animal: 30 min, 10 stamina. Yields *(tunable)*: adult chicken 1 kg chicken_meat, ready pig 32 kg
  pork (the prototype's tuned value).
- Coop capacity 8 chickens, pen capacity 2 pigs (bigger pens are sprint 3).

**Acceptance criteria**
- [ ] A chick fed every day lays its first egg on day 8; an unfed day delays it by one day.
- [ ] A pig fed for 21 days butchers into 32 kg of pork; feed cost for those days matches 21 × 2 kg × ₱25 (× 0.85
  for the butcher).
- [ ] Unfed animals lose happiness and produce nothing, but never die.
- [ ] Buying a piglet below Livestock 2 is rejected (skill comes from CTL-205; until then a `Balance` flag lets
  tests set the level).

---

## CTL-204: Side jobs

**Rules**
- A shift is 4 hours and 25 stamina (Labor 2: 10% less stamina). Pay is paid at once.
- Shifts start only at their start times, and the shift must end before 02:00:

| Job | Start times |
|---|---|
| Porter at the wholesale market | 05:00 |
| Construction helper | 07:00 or 13:00 |
| Delivery rider | any hour from 10:00 to 16:00 |
| Corner store helper | 08:00 or 14:00 |

- Pay by Labor level: ₱350 at level 1, rising ₱60 a level to ₱890 at level 10 *(tunable)*. The worker's core perk
  adds 15%. The worker starts with ₱1,500 (`GameState.newWorker(seed)`).
- One shift at a time; a shift can't overlap another action.

**Acceptance criteria**
- [ ] A porter shift at 05:00 ends at 09:00, costs 25 stamina and pays ₱350 at Labor 1 (₱402.5 → ₱403 for the
  worker, rounded half up).
- [ ] Starting a construction shift at 08:00 is rejected (`NotAStartTime`); a delivery shift at 16:00 is allowed,
  at 17:00 rejected.
- [ ] Labor 5 pays ₱590.

---

## CTL-205: Skills and XP

**Rules**
- 11 skills: Farming, Livestock, Business, Fishing, Mining, Labor, Trades, Tech, Public Service, Health, Cooking.
- XP to reach each level (total XP): 2: 100, 3: 350, 4: 1,000, 5: 3,500, 6: 7,500, 7: 13,000, 8: 20,000,
  9: 29,000, 10: 40,000. Cap at 10 for now (XP above it is kept for mastery stars later).
- XP per action *(tunable within the doc's 1–5 range)*: plant, water, feed 1; harvest, butcher, stock a stall 2;
  a wholesale trade 1; a side-job shift 30 (Labor). Good results +5 to +25: a sale at Premium price +5.
- The same action repeated more than 30 times in a day gives half XP for the rest of that day.
- Core role: +25% XP in its core skill (farmer Farming, vendor Business, butcher Livestock, worker Labor).
- Levels unlock things: Farming 2 carrot and pumpkin seeds, Livestock 2 pigs, Labor 2 −10% shift stamina,
  Business 2 −5% at the wholesale market (haggling). Use these four now; the other unlocks come with their systems.

**Acceptance criteria**
- [ ] 100 XP reaches level 2; 39,999 total is level 9; 40,000 is level 10.
- [ ] Watering 40 plots in one day gives 30 + 10 × 0.5 = 35 XP (35 × 1.25 for the farmer, rounded down).
- [ ] Each of the four unlocks is checked by a test that fails below the level and passes at it.
- [ ] CTL-203's test flag for Livestock 2 is removed.

---

## CTL-206: Cooperative: savings and micro-loans

**Rules**
- Savings: deposit and withdraw at the cooperative (open 08:00–17:00, 10 min, no stamina). 2% interest per
  season, paid on the last night of the season on the lowest balance held that season.
- Micro-loans up to ₱5,000, one at a time, 28 days at 5% total. The loan shows a fixed daily payment before it's
  taken: principal × 1.05 / 28, rounded up (₱5,000 → ₱188 a day). Payments come out at night, after rent.
- A missed payment (not enough cash) adds the payment to debt like rent and lowers the credit score by 1 (start
  10, range 0–10). Credit score below 7 halves the loan limit. A loan never takes the house or tools.

**Acceptance criteria**
- [ ] ₱10,000 saved all season earns ₱200 on the last night.
- [ ] A ₱5,000 loan charges ₱188 a night for 28 nights, then ends.
- [ ] Two missed payments lower the credit score to 8; at 6 the limit is ₱2,500.

---

## CTL-207: Storms and typhoons

**Rules**
- At night, after rolling tomorrow's weather, roll storms for the coming days. A storm is announced 2–3 days ahead
  (stored on the state, shown in the night summary), then lands.
- Frequency per season, normal year *(tunable)*: Rainy 2–3 storms; Typhoon season 2 storms and 2–3 typhoons;
  a super typhoon about once a year, in the Typhoon season, sometimes none. Dry and Cool: none.
- Effects on landfall, for crops still in the field:

| Strength | Crops in the field | Animals | Market |
|---|---|---|---|
| Storm | Yield −10% to −15% | Happiness −10 | Buyers −20% that day |
| Typhoon | Yield −30% to −50% | Outdoor animals produce nothing that day | Wholesale vegetable stock −30% |
| Super typhoon | Field crops destroyed | Happiness −40 | Market closed that day |

- Rolls use `SeededRandom` only. Climate years (La Niña, El Niño) are sprint 3.

**Acceptance criteria**
- [ ] Over 100 simulated years with fixed seeds, the average counts per season land within ±20% of the table.
- [ ] A crop harvested before landfall is untouched; one still in the field loses yield in the given range.
- [ ] Every storm is announced at least 2 days before it lands.

---

## CTL-208: Butcher and worker bots, balance gate in CI

**Scope**
- Update the farmer and vendor bots for the sprint 2 rules. Add a **ButcherBot** (raises chickens and pigs, sells
  eggs and meat at its stall) and a **WorkerBot** (side jobs only, best shifts by pay).
- Bots may use savings and loans if it helps them; storms are on.
- The report shows week-1 and days-24–30 averages per bot over 5 seeds.
- `:tools:sim-bots:test` fails when a bot's mean over the 5 seeds is outside its range.

**Targets (7-day averages of daily net, mean of 5 seeds)**

| Bot | Week 1 | Days 24–30 |
|---|---|---|
| Farmer | ₱300–500 | ₱1,800–2,500 |
| Vendor | ₱400–700 | ₱2,000–2,800 |
| Butcher | ₱0 or more | ₱2,000–2,800 |
| Worker | ₱350–500 | ₱700–900 |

**Acceptance criteria**
- [ ] The gate fails on purpose when a `Balance` value is pushed out of range (one test proves the gate works).
- [ ] All four bots pass, by tuning `Balance` values only. Any value moved is listed in the PR with old → new.
- [ ] If a target can't be met by tuning alone, the PR says which rule blocks it, and the gate for that bot is
  marked `pending PO` instead of being loosened.

---

## CTL-209: Sell a live animal

Found in design review (D-203): the design doc says "any animal can be sold or butchered", but CTL-203 only built
butchering. Selling live is for players who don't want to butcher (farmers, workers) or lack the stamina; the
butcher still earns far more per animal by cutting and selling the meat.

**Rules**
- Only a grown animal can be sold: an adult chicken (7 fed days) or a ready pig (21 fed days). The Sell button
  shows "Ready in N fed days" until then.
- The price follows the economy, not a fixed number: **live price = meat yield × today's wholesale sell price of that
  meat × `LIVE_SALE_SHARE`** *(tunable, 0.5)*, rounded down to whole pesos, using `Pricing.wholesaleSell` with the
  day's meat demand and supply. At base prices that is about ₱5,440 for a ready pig (32 kg pork at ₱340) and ₱100
  for an adult chicken (1 kg at ₱200); a glut of pork lowers it, a shortage raises it.
- Paid at once by the butcher shop (the AI butcher, or the stall's owner when a human plays the butcher; the money
  doesn't come out of their wallet in this sprint). The animal does not add to the day's meat supply.
- 5 min, 1 stamina. No skill needed. Gives Livestock XP like butchering does.
- Why half: a pig costs about ₱3,550 to raise (piglet ₱2,500 + 21 × 2 kg × ₱25 feed), so at base prices selling live
  leaves about ₱1,900 profit, while butchering the same pig gives 32 kg of pork worth about twice as much. The
  butcher role keeps a clear edge for its work, stamina and spoilage risk. A hen earns through eggs; its live price
  is a clearance price, not a profit.

**Acceptance criteria**
- [ ] Selling a ready pig pays `floor(32 × wholesaleSell(pork) × 0.5)` for that day; a day with more pork supply pays
  less. Selling a growing piglet is rejected with the fed days still needed.
- [ ] Selling an adult chicken pays the same formula with chicken meat; selling a chick is rejected.
- [ ] The phone/stall UI can ask the engine for today's live price before selling (a pure function, no side effects).
- [ ] `LIVE_SALE_SHARE` and the time and stamina cost live in `Balance`.

