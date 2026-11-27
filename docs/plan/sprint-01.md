# Sprint 1: the day loop (M1)

**Sprint goal:** core:sim plays a full day end to end (wake, act on the action clock, farm, buy and sell at the
wholesale market, stock a stall, sleep, resolve the night), and tools/sim-bots reports the farmer's and vendor's
day-1 and day-30 income against the Balancing targets.

Everything in this sprint lives in `core:model`, `core:sim` and `tools:sim-bots`. No UI.

Rules for every ticket here:
- Pure Kotlin in `commonMain`, deterministic, only `SeededRandom` for chance.
- New player actions are cases of the sealed `Action` and are handled by `reduce`. An invalid action (not enough
  cash, shop closed, no stamina) returns the state unchanged plus a typed rejection, never throws.
- Money is `Long` pesos. Prices from `Pricing` are rounded half up to whole pesos when money moves.
- Values marked *(tunable)* are starting points for balancing; put them in one `Balance` object in core:sim so
  sprint 2 can tune them in one place.

| Id | Title | Depends on | Status |
|---|---|---|---|
| CTL-101 | Item catalog as data | — | done |
| CTL-102 | Serializable game state and save envelope | 101 | in progress |
| CTL-103 | Action clock, stamina and sleep | 102 | todo |
| CTL-104 | Farm plots: plant, water, grow, harvest | 103 | todo |
| CTL-105 | Wholesale market | 103 | todo |
| CTL-106 | Market stall and buyer waves | 105 | todo |
| CTL-107 | Night resolution and spoilage | 104, 106 | todo |
| CTL-108 | Farmer and vendor bots with a balance report | 107 | todo |

---

## CTL-101: Item catalog as data

**Why:** every price, weight and shelf life comes from one data file, so content updates don't need code changes.

**Scope**
- `core/sim/catalog/items.json`: the items below, with `id`, `category`, `basePrice`, `weightKg`, `shelfDays`
  (null = never spoils), and for seeds `seedPrice`, `growDays`, `bestSeason`, `yieldKgPerPlot`.
- A Gradle task in core:sim that turns the JSON into a generated Kotlin source (`GeneratedCatalog.kt`) at build
  time, wired into commonMain (same pattern as release-kit's `generateAppVersion`). core:sim reads no files at
  runtime.
- `Catalog` with `item(id)`, `all`, `crops`. Unknown id fails fast in tests, not at runtime in the game.
- Extend `core:model` `Item` with an optional `CropInfo` (seedPrice, growDays, bestSeason, yieldKgPerPlot).

**Items for this sprint** (prices per kg unless noted)

| id | Base price | Seed pack | Grow days | Best season | Keeps (days) | Yield kg/plot *(tunable)* |
|---|---|---|---|---|---|---|
| rice | 52 | 40 | 6 | RAINY | 30 | 40 |
| tomato | 80 | 30 | 4 | DRY | 3 | 18 |
| eggplant | 90 | 35 | 5 | RAINY | 4 | 16 |
| cabbage | 60 | 25 | 3 | COOL | 3 | 14 |
| corn | 55 | 30 | 5 | DRY | 5 | 20 |
| egg | 8 each | — | — | — | 14 | — |
| chicken_meat | 200 | — | — | — | 2 | — |
| pork | 340 | — | — | — | 2 | — |

Weights: crops and meat 1 kg per kg; an egg weighs 0.06 kg. Eggplant also regrows once after harvest (store as
`regrows = 1`; the behaviour is CTL-104).

**Acceptance criteria**
- [ ] `Catalog.item("tomato").basePrice == 80` and every row above round-trips from JSON to `Item`.
- [ ] Changing a value in `items.json` changes the generated code on the next build (no hand-edited Kotlin).
- [ ] A test fails if two items share an id or a crop is missing grow days.

**Out of scope:** the rest of the doc's catalog (fish, mined goods, dishes). They come with their systems.

---

## CTL-102: Serializable game state and save envelope

**Why:** saves, the server and the bots all exchange the same state, so it must serialize from day one.

**Scope**
- Add kotlinx.serialization to core:model and core:sim (catalog entries already exist in the version catalog).
- `GameState` and everything in it is `@Serializable`. `GameDate` serializes as its day number.
- `SaveEnvelope(version: Int, state: GameState)` and `SaveCodec.encode/decode` (JSON) in core:sim.
  `CURRENT_VERSION = 1`. A `migrations` map from version to `(JsonObject) -> JsonObject`, empty for now.
- `Item` gets a `unit: ItemUnit` (`KG` or `PIECE`, PO decision from CTL-101's review). `basePrice` is per unit;
  `weightKg` is the weight of one unit. Eggs are `PIECE`; crops and meat are `KG`. Add the field to
  `items.json` and the generator, defaulting to `KG` when absent.
- Every quantity in the engine is a whole number of units (`Long`): whole kg for `KG` items, pieces for `PIECE`.
  No fractional kg anywhere in the state.
- `GameState` gains a `Player` (id, name, cash, stamina, inventory: `Map<itemId, Long>` in units) and
  `rngState`. One player for now; keep `players: List<Player>` so multiplayer doesn't reshape it later.

**Acceptance criteria**
- [ ] encode → decode returns an equal state, for a fresh game and after 10 days of a bot.
- [ ] Decoding a version-0 save with a test migration upgrades it (proves the migration path).
- [ ] Decoding a save with a newer version than `CURRENT_VERSION` returns a typed error.
- [ ] `Catalog.item("egg").unit == PIECE` and `Catalog.item("tomato").unit == KG`.

**Out of scope:** writing files (core:saves, sprint 3).

---

## CTL-103: Action clock, stamina and sleep

**Why:** time only moves when the player acts; every activity costs minutes and stamina.

**Rules (from the doc)**
- The day runs 05:00–02:00. Store time as minutes since 05:00 (0..1260).
- Stamina is 0..100. Costs: plant/water/harvest one plot 5 min, 2 stamina (harvest 3); one wholesale buy or sell
  10 min, 2; set up or restock the stall 15 min, 3; walking costs time only (callers pass minutes).
- Sleep before midnight: wake at 05:00 with 100. Sleep between 00:00 and 02:00: wake with 90.
- Pass out at 02:00 or at 0 stamina: the day ends. On waking the player chooses `Healer` (pay 5% of cash, capped at
  ₱500, wake with 100) or `Rest` (free, wake with 70). Model it as a pending choice on the next morning.
- An action that would go past 02:00 is rejected, except Sleep.

**Scope:** `Clock` value type, `Action.Sleep`, `Action.Walk(minutes)`, `Action.ChooseWake(Healer|Rest)`, stamina
and time costs applied in `reduce`, typed rejections (`NotEnoughStamina`, `TooLate`).

**Acceptance criteria**
- [ ] Table tests for every cost above.
- [ ] Sleeping at 23:30 wakes with 100; at 00:30 with 90; reaching 02:00 forces the pass-out choice.
- [ ] Healer with ₱20,000 cash costs ₱500 (cap); with ₱2,000 costs ₱100.

**Note for PO decision:** the doc's intro says watering takes 10 min and a market trip 30 min; the detailed table
says 5 and 10. Use the table.

---

## CTL-104: Farm plots: plant, water, grow, harvest

**Rules**
- A farmer starts with 4 leased plots and ₱2,500 (`GameState.newFarmer(seed)`); other roles start with 0 plots.
- `Plant(plot, cropId)` costs the seed pack price; `Water(plot)`; `Harvest(plot)` adds `yieldKgPerPlot` kg to the
  inventory when the crop is ready.
- A crop grows one day per night if it was watered that day (rain waters every plot: weather comes in CTL-107).
- Off-season (current season ≠ best season): grows 50% slower (needs 1.5× the days, rounded up) and yields 30% less.
- Farmer core perk: crops grow 10% faster (multiply the day count by 0.9 and round down, minimum 1). Apply the
  off-season factor first, then the perk.
- Eggplant regrows once: after the first harvest it needs half its grow days again (rounded up), then the plot
  empties after the second harvest.
- Plot states: Empty, Growing(cropId, daysGrown, wateredToday), Ready(cropId).

**Acceptance criteria**
- [ ] Tomato planted on Dry day 1 and watered daily is ready on day 5 (4 grow days), and on day 4 for the farmer.
- [ ] Rice planted in the Dry season by a non-farmer needs 9 days and yields 28 kg (8 days for the farmer).
- [ ] An unwatered day doesn't grow the crop and never kills it.
- [ ] Eggplant gives two harvests, then the plot is empty.

---

## CTL-105: Wholesale market

**Rules**
- Each good has a stock level. The normal stock R is 1.2 days of village demand. Village demand per day
  *(tunable)*: rice 120 kg, tomato 100, eggplant 80, cabbage 90, corn 70.
- Price = `Pricing.wholesale(base, demand = R, supply = stock)`; buying uses `wholesaleBuy` (+5%), selling
  `wholesaleSell` (−5%).
- Open 03:00–10:00. Before 05:00 is never reached by players (they wake at 05:00), so: 05:00–08:00 normal prices,
  08:00–10:00 prices +10%. Closed otherwise.
- `BuyWholesale(itemId, kg)` and `SellWholesale(itemId, kg)`: 10 min and 2 stamina each, cash and stock move.
- Each night stock drifts back toward R by 30% of the gap *(tunable)*.

**Acceptance criteria**
- [ ] With stock = R, tomato buys at ₱46 and sells at ₱42 (rounded half up from 46.2 and 41.8).
- [ ] Selling 100 kg of tomatoes lowers the next quote; buying raises it.
- [ ] A buy at 09:00 costs 10% more than at 07:00 with the same stock; a buy at 10:30 is rejected.
- [ ] Drift: stock 0 → 36 kg after one night when R = 120 kg (30% of the gap).

---

## CTL-106: Market stall and buyer waves

**Rules**
- A vendor starts with a stall lease and ₱6,000 (`GameState.newVendor(seed)`); stall rent is ₱100 a day (charged in
  CTL-107). The vendor's core perk: starts with 10 regulars and +5% buyers.
- `StockStall(itemId, kg, tier)` moves goods from inventory to the stall and records the game time it was stocked.
  Tiers: Cheap (price −12%), Fair, Premium (+15%), applied to the day's retail reference price.
- Retail reference price = `Pricing.retail(base, demand = D, competitorStock = C, ownStock = L)` where D is the
  village's daily demand (same table as CTL-105), C is what NPC vendors bring *(tunable: 70% of D)*, L is everything
  players listed.
- Buyers come in three waves: morning 06:00–10:00 (50% of D), midday 10:00–15:00 (20%), afternoon 15:00–19:00
  (30%). A stall only sells to the part of the day after it was stocked: whole waves that start later, plus the
  rest of a wave already running, prorated by the time left (stocked at 11:00 → 4/5 of midday + all of afternoon
  = 46% of D, matching the doc's "at most 50%").
- Within a wave, buyers split between all sellers (players and NPC vendors) by weight
  `stock × priceMultiplier^-4 × (1 + regulars / 60)` (the prototype's formula; priceMultiplier is the tier factor).
- Regulars: +1 for each day a player sells at Cheap or Fair with no stockout, −1 for a Premium day (min 0, max 60).
- Sales tax 2% of stall income.
- Sales are computed at night (CTL-107) by `StallSales.resolve(...)`, a pure function that this ticket provides.

**Acceptance criteria**
- [ ] A stall stocked at 06:00 can reach 100% of D; at 11:00, 46%; at 19:00 or later, nothing.
- [ ] With one player and NPC vendors equal in stock and tier, the player gets about half the wave (weights test).
- [ ] Cheap sells more units than Fair, Fair more than Premium, at the same stock.
- [ ] Unsold stock goes back to the player's inventory (it keeps aging).

---

## CTL-107: Night resolution and spoilage

**Rules:** `Action.Sleep` runs the resolution in exactly this order (the doc's order):
1. Stall sales resolve against the day's demand (`StallSales.resolve`).
2. Rent (stall ₱100/day), wages and animal feed are paid.
3. Crops grow if watered.
4. Goods age; spoiled goods are removed. Shelf life from the catalog; an ice box adds 2 days (an `iceBox` flag on
   the player, bought later; default false). Track age per batch (FIFO), not per item type.
5. Wholesale stock drifts back toward normal.
6. Tomorrow's weather is rolled: Dry season 10% rain, Rainy 60%, Typhoon 70%, Cool 30% *(tunable)*. Rain waters
   every plot that day. (Storm damage is sprint 2.)
- The result is a `NightSummary` (units sold and income per item, costs, spoiled kg, weather tomorrow), kept on the
  state for the UI and the bots.

**Acceptance criteria**
- [ ] A test pins the order: spoilage happens after sales, so goods sold on their last day count as sold.
- [ ] Tomatoes bought on day 1 are gone after the night of day 3 (3 days), or day 5 with an ice box.
- [ ] The same seed gives the same weather sequence and the same summary.

---

## CTL-108: Farmer and vendor bots with a balance report

**Why:** the first real balance check of the engine against the doc's targets.

**Scope**
- Replace the toy `FarmerBot` with bots that only use `reduce`:
  - **FarmerBot:** plants the best in-season crop on all plots, waters daily, harvests, sells at the wholesale
    market before 08:00; replants.
  - **VendorBot:** buys at the wholesale market before 06:00 what it expects to sell, stocks the stall at Fair by
    06:00, restocks at 15:00 if the morning sold out.
- `:tools:sim-bots:run` prints a table per bot and seed: day-1 net, day-30 net (cash change that day), cash on
  day 30, and the target range. Run 5 seeds.

**Targets (design doc, Balancing)**

| Bot | Day 1 net | Day 30 net |
|---|---|---|
| Farmer | ₱300–500 | ₱1,800–2,500 |
| Vendor | ₱400–700 | ₱2,000–2,800 |

**Acceptance criteria**
- [ ] The report prints and CI runs it. This sprint it **reports**, it doesn't fail the build; sprint 2 turns the
  targets into a failing check.
- [ ] Bots are deterministic per seed (test).
- [ ] The PR lists each bot's numbers against the targets, and which `Balance` values would move them.

**Expected:** a farmer with only 4 plots and no upgrades will likely miss the day-30 target. That's useful
information for sprint 2 (more plots, upgrades), not a bug to hide.
