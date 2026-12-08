# Sprint 10: village life, part 2 (M3)

Written 2026-12-08 by the PO check-in (the gap check is in [GAPS.md](GAPS.md)). Sprint 9 leaves CTL-864 (in review),
CTL-867 and CTL-868; this batch queues after them. It gives the player more to do at home and in the village every
day: cooking at the kitchen counter, a chest that holds things, the festival food carts, and fixing things after a
storm. Romance, heart events, festival stalls for players and transport come in later batches.

Sources: the design doc's "Cooking (decided)" and its dish table (Cooking 2..8), Relationships, Festivals; design
sprints D9 ([design-09.md](design-09.md): D-903 Fix, D-904 food carts), D13 ([design-13.md](design-13.md): D-1301
eating), D8 (D-805 furniture). Decisions: [DECISIONS.md](DECISIONS.md), rows of 2026-12-08 for CTL-886 to CTL-892.
Status lives in [../STATUS.md](../STATUS.md).

Every ticket is Linux-buildable: no Figma frame is required (screens follow D-1301's eatery menu, D-805's furniture
sheets and D-903's board patterns; the PO noted the missing frames in DECISIONS), no pack files (new art is our art
drawn by script on top of `our-art-v23`; one art PR per ticket that needs it, the next free version number), screenshots
headless, portrait and landscape (CTL-872).

Rules for the whole sprint (as sprint 9):
- **Brains never cook, store, buy snacks or take Fix requests.** The sim-bots worlds play exactly as before: the
  30-day report and the world checks give the same numbers (say so in each engine PR).
- Every new roll uses its own stream (world seed, day, and the ticket's own salt), never the game's shared one.
- Every new number lives in `Tunables` in a nested group (few constructor slots left; `TunablesSlotsTest`).
- Each engine ticket bumps the save version once (after CTL-867's); older saves start empty for the new state.

## CTL-886: Cooking in the engine

Design doc "Cooking (decided)" and the dish table; DECISIONS 2026-12-08 (CTL-886).

- `Tunables.cooking` (`CookingTunables`): `minutes` 30 a batch, `stamina` 5 a batch, `xpPerPortion` 10 (XpAction
  `COOK`, skill COOKING), `goldStaminaPercent` 120, and the recipes (id → `Recipe(dish, ingredients: item → units,
  portions, level)`). Stand-ins until the doc's items exist: cabbage for potato, carrot with it.

  | Recipe (dish) | Ingredients | Portions | Cooking level | Ingredients ₱ (base) | Dishes ₱ (base) |
  |---|---|---|---|---|---|
  | `fried_egg_rice` | 1 kg rice, 4 eggs | 3 | 1 | 84 | 135 (1.6×) |
  | `vegetable_stew` | 1 kg eggplant, 1 kg pumpkin, 1 kg tomato | 4 | 2 | 230 | 380 (1.65×) |
  | `grilled_fish` | 1 kg tilapia, milkfish or round scad (any one) | 1 | 2 | 120–180 | 180 |
  | `chicken_soup` | 1 kg chicken meat, 1 kg carrot, 1 kg cabbage | 2 | 3 | 330 | 520 (1.58×) |
  | `braised_pork` (new DISH, ₱420, +40 stamina, keeps 2 days as the other dishes) | 2 kg pork, 1 kg carrot | 3 | 4 | 750 | 1,260 (1.68×) |

  Fruit shake (mango, milk), sweet rice cake (coconut milk, sugar), the seafood platter and the whole roast pig wait
  for their items; Mel still sells the shake.
- `Cook(recipe, batches)`: at a placed `KITCHEN_COUNTER` (the action carries no place; the screen sends it only at
  the counter, as `Sleep` at the bed; the engine checks the player owns a placed counter: `NoKitchen`). Refused:
  `RecipeLocked(level)` (Cooking level below the recipe's), `MissingIngredients`, `TooTired`, `TooLate` (the clock
  rule of other actions). Takes the ingredients oldest first, any quality, `minutes` and `stamina` per batch (worn
  rules don't apply), adds `portions × batches` of the dish to the bag as a fresh batch.
- **Quality:** the dish's quality is the lowest quality among its ingredients (gold only from all-gold
  ingredients). A gold dish restores `goldStaminaPercent` of its stamina (rounded down) when eaten (`Eat`); the meal
  cap rule is unchanged. Silver eats as normal.
- XP: `xpPerPortion` per portion in COOKING (the core-skill +25% doesn't apply: no role has COOKING as its core).
  `Tunables.skillUnlocks(COOKING)` (core:ui) lists the recipes by level.
- Dishes are gifts (Mel likes every DISH already) and count for Today's goals as "a meal" only when eaten.
- Save: the next version (nothing to migrate beyond the tunables at their defaults).

**Acceptance criteria**
- [ ] Engine tests: each recipe's ingredients, portions and level; batches; oldest first; the lowest-quality rule;
  a gold dish's stamina; every refusal (`NoKitchen` with the counter in the box, not placed); XP; save round trip.
- [ ] `./gradlew :core:sim:desktopTest :tools:sim-bots:test` green; the bot report unchanged.

## CTL-887: Cooking on screen

Depends on CTL-886. No Figma frame (PO, DECISIONS 2026-12-08): the sheet follows Mel's menu (D-1301) and the
Hardware Store's rows.

- The placed kitchen counter gets `use: cook` (Furniture.kt's `use`), the context button **Cook** (`Icon/Restaurant`),
  or Disabled with the reason (Too tired, Too late).
- **The cook sheet** (AdaptiveSheet): "Cooking N · next recipe at N+1"; a row per recipe, cheapest first: the dish's
  picture, name, "+25 stamina · 4 portions", the ingredients with have / need ("Eggplant 2 / 1 kg"), a batches
  stepper up to what the bag, stamina and clock allow, **Cook · 30 min**; locked recipes dimmed with "Cooking 3".
  Grilled fish shows which fish it will use (the oldest of the three kinds held).
- After cooking: "+4 vegetable stew" floats over the player, a toast "Cooked 4 vegetable stew · +40 Cooking XP".
- The bag's Food tab shows dishes with their quality star; the gold stamina in the row ("+48 stamina").
- Pilar's guide (CTL-857) gets no new day; the Hardware Store's Furniture tab's counter row says "Cook at home".
- Art: `Dish/Braised pork` (16 × 16, gen script beside `gen_food.py`).

**Acceptance criteria**
- [ ] ViewModel tests: Cook only at a placed counter; rows, locks, the stepper's max; the sent action; the toast.
- [ ] Headless screenshots (Light and Dusk, portrait and landscape) under `docs/screenshots/CTL-887/`: the sheet with
  one locked row, after cooking.

## CTL-888: The chest holds things (engine and screen)

D-805 (the chest is storage); DECISIONS 2026-12-08 (CTL-888).

- Engine: `Player.storage` (one store for the house, shared by every placed chest; a chest in the box doesn't
  count): batches as in the bag, so goods keep ageing and spoil there as in the bag (a fridge comes later).
  `Tunables.storage` (`StorageTunables`): `slotsPerChest` 24 (a slot is one item at one quality, any amount).
  `StoreItems(itemId, quality, amount)` and `TakeItems(itemId, quality, amount)`: no clock or stamina; refused
  `NoChest` (none placed), `StorageFull` (a new slot past `slotsPerChest × chests placed`), `NotInBag` /
  `NotInStorage`, `CantStore` (tools). Storing a chest in the box (CTL-856) is refused while storage would overflow
  (`StorageInUse`); the starter chest can't be stored as today. Net worth counts stored goods like the bag's.
  Save: the next version, empty storage.
- Screen: the chest's context button **Open** (`use: storage`, already mapped) opens the storage sheet: two grids,
  **Chest** ("12 of 24 slots") and **Bag**; tap a cell, an amount stepper (All), **Store** / **Take**; spoiling
  tomorrow marked as in the bag. Tools in the bag are dimmed.

**Acceptance criteria**
- [ ] Engine tests: store and take, slots across two chests, ageing and spoiling in storage, every refusal, the
  chest-in-the-box rule, net worth, save round trip; bot report unchanged.
- [ ] ViewModel tests and headless screenshots (Light and Dusk, portrait and landscape) under
  `docs/screenshots/CTL-888/`: the sheet with goods in both grids.

## CTL-889: Festival food carts and the Refreshed boost (engine)

D-904; DECISIONS 2026-12-08 (CTL-889).

- Catalog: a new category `SNACK` (eaten with `Eat`, counted as meals; keeps 1 day):

  | id | Name | Price | Stamina |
  |---|---|---|---|
  | `halo_halo` | Halo-halo | ₱60 | +12 |
  | `bibingka` | Bibingka | ₱50 | +10 |
  | `pork_bbq` | Pork barbecue | ₱80 | +15 |
  | `puto_bumbong` | Puto bumbong | ₱60 | +12 (Christmas Festival only) |

- `Tunables.festivalFood` (`FestivalFoodTunables`): `opens` 12:00, `closes` 21:00, `boostPercent` 10,
  `boostMinutes` 180, the menu prices above. `BuySnack(itemId, amount)` on a festival day (economy events on, no
  typhoon landfall that day) in those hours: into the bag at the price after inflation (`MoneyFlow.MEALS`, a sink).
  Refused: `NoFestivalToday`, `CartClosed`, `NotOnMenu`, `NotEnoughCash`.
- **Refreshed:** eating a snack sets `Player.boost = Boost(REFRESHED, until)` (clock + `boostMinutes`; eating
  another restarts it; one boost at a time; cleared at night). While it lasts, every action's stamina cost is
  `boostPercent` lower (rounded down, never below 1), after the worn-tool rule.
- Gifts: every villager likes a SNACK unless their tastes say otherwise (`VillagerTastes`: a default liked category).
- Save: the next version, no boost.

**Acceptance criteria**
- [ ] Engine tests: the menu and its days (puto bumbong only at Christmas), hours, landfall, inflation; Refreshed
  on stamina costs (rounding, worn tools, the minimum), restart, the night; the liked default; save round trip; bot
  report unchanged.

## CTL-890: The food cart on the plaza

Depends on CTL-889 (and CTL-868's plaza dressing; if it isn't merged, place the cart alone). No Figma beyond D-904.

- A map object `use: cart` at the plaza's east edge (gen script in `docs/design/tools/`), shown only on festival
  days from 12:00 to 21:00 (the Rainy Day Bazaar's cart too: it stands outside). Our art `Prop/Food cart` (32 × 32,
  a cart with an awning; the Christmas cart with a red bow, `Prop/Food cart christmas`) and the snacks'
  `Snack/Halo-halo`, `Snack/Bibingka`, `Snack/Pork barbecue`, `Snack/Puto bumbong` (16 × 16), `Icon/Refreshed`
  (8 × 8), one art PR.
- **The cart sheet:** the menu (picture, name, "+12 stamina", price after inflation), a stepper, **Buy · ₱N**, and
  "Snacks make you Refreshed: actions cost 10% less stamina for 3 hours." Refusals as the engine's.
- **The boost chip** under the stamina bar while Refreshed: `Icon/Refreshed` and "Refreshed until 16:40".
- The morning card on a festival day adds "Food carts at the plaza from 12:00."

**Acceptance criteria**
- [ ] ViewModel tests: the cart only on festival days in its hours; the sheet; the chip and its end time.
- [ ] Headless screenshots (Light and Dusk, portrait and landscape) under `docs/screenshots/CTL-890/`: the plaza with
  the cart, the sheet, the HUD with the chip.

## CTL-891: Fix requests in the engine (D-903)

Depends on CTL-865. DECISIONS 2026-12-08 (CTL-891).

- `RequestKind.FIX`: `Request.place` (a fix spot id) instead of an item (itemId empty, count 0). Fix spots
  (core:model `FixSpots`): `plaza-fence`, `market-roof`, `bridge-rail`, `hall-window`, `farm-fence`, each with a
  name ("the plaza fence") and the villager who posts it (Pilar, Rudy, Joel, Teddy, Carmen).
- `Tunables.requests` gains `fixAfterLandfallMin` 2, `fixAfterLandfallMax` 3 (the morning after a typhoon landfall),
  `fixChancePercent` 15 (one on any other morning), `fixPayMin` ₱300, `fixPayMax` ₱600 (rounded to ₱10),
  `fixDueDaysMin` 2, `fixDueDaysMax` 4, `fixMinutes` 60, `fixStamina` 15, `fixXp` 20 (Labor; the core-skill +25% as
  for BRING), `storm` flag on those after a landfall. At most one open request a spot; `maxOpen` and `maxTaken`
  count both kinds. Rolled from the request stream (world seed and day), only in a world with a human.
- `FinishRequest` for FIX: the action carries the spot (the screen sends it at the spot); refused `NotHere` (another
  spot), `TooTired`, `TooLate`; spends `fixMinutes` and `fixStamina`; pays (`REQUEST_PAY`), reputation +1,
  `friendship.request` points with the requester, Labor XP. Expiry as BRING (`REQUEST_EXPIRED`).
- Save: the next version (requests carry `place`, null before).

**Acceptance criteria**
- [ ] Engine tests: posting after a landfall and on calm days, one a spot, pay rounding, the storm flag; finishing
  (time, stamina, pay, XP, reputation, points), refusals; expiry; no requests without a human; save round trip;
  bot report unchanged.

## CTL-892: Fix requests on screen

Depends on CTL-891 and CTL-866.

- The five fix spots as map objects `use: fix`, `spot: <id>` (gen script; placeholder-free: a small `Prop/Broken
  fence` or `Prop/Broken roof` our-art decal shows while a FIX request is open there, nothing otherwise).
- The board's Requests cards for FIX: the requester, "Fix the plaza fence", pay, "1 h · 15 stamina · Labor", days
  left, a **Storm** tag (`Mark/Storm`) on storm ones; Take as BRING. The Map app marks taken spots.
- At a taken spot the context button reads **Fix** (`Icon/Repair`) or Disabled with why; doing it plays D-602's
  hammer effect, then the D-903 reward floats and the toast "Request done: Rudy paid ₱450."
- `Mark/Request` over a requester also for FIX (their own spot's requester).

**Acceptance criteria**
- [ ] ViewModel tests: cards, Take, the Fix button only at the taken spot, the sent action, the toast, the decal only
  while open.
- [ ] Headless screenshots (Light and Dusk, portrait and landscape) under `docs/screenshots/CTL-892/`: the board with
  a storm FIX card, the plaza fence with its decal and the Fix button.

## CTL-893: Balance: server-4's farmer climb and the butcher's festival window (diagnose, then smallest fix)

From the PO check-in of 2026-12-08, Simulation 47911667596 (develop at `aadb820`, after CTL-885; both board-brain
switches still off). Queued after CTL-892 (Nhick's queue rule: balance that doesn't break play goes behind the
planned tickets).

- **server-4:** Early targets' farmer climb reads **2.34×** (days 24–30 ₱1,969 / week 1 ₱840) against `climbMin` 2.5
  (it read 2.47× in 47874306193). Income in every event warns: **lowest −₱71**, the careful butcher over
  `festival_boom` (and `animal_disease`, affected), where the events-off twin does not lose.
- **butcher-low-cash** (regression scenario): No runaway **3.1×** (≤ 3.0×) and the vendor's super typhoon **3.1** good
  days (≤ 3.0). solo passes both (No runaway 2.4×; Bad luck within bands).

Steps:
1. Diagnose with `world server-4 --seeds 5 --years 2 --findings` (and the event windows in the findings): why the
   farmer's days 24–30 fell (crop choice, board / contract fills, plot leases) and what the butcher does in a festival
   boom window that its twin doesn't (stall rent with nothing to show, feed bought, a pork day moved).
2. Fix the smallest cause in the brains (core:ai) when it is a brain choice a player wouldn't make. Change an engine
   tunable only when the doc's numbers allow it and solo, server-4 and server-8 keep Roles even, No runaway, Bad luck
   and every role's Early targets. Never move a band or `climbMin`.
3. If nothing small fixes it, set the ticket `blocked (PO decision)` with the findings and the options measured.

**Acceptance criteria**
- [ ] The PR's table: server-4 and solo (and butcher-low-cash) before and after, median of 5 seeds × 2 years:
  farmer climb, Income in every event (lowest, losing windows), No runaway, Roles even, Bad luck, Early targets.
- [ ] server-4's farmer climb ≥ 2.5× and Income in every event passes, or the blocked note says why not.
- [ ] Tests for any brain change; `:tools:sim-bots:test` green.

**PO decision (claude.ai check-in, 2026-12-08), from [ctl-893-findings.md](ctl-893-findings.md):** option 1. The
butcher's festival window already passes (its twin loses the same windows). The farmer's climb is structural: days
24–30 are its 10-plot steady state and a bigger village pays its first week more, so the farmer's Early targets
readings become report only in the same servers as the vendor's and the butcher's (CTL-849), via `reportOnlyIn` on the
FARMER row of `tools/sim-bots/checks.json`. No band, `climbMin` or brain moves; solo still judges the climb (2.55×,
passes). Option A (tier 2 tools in `plotsByStamina`) is rejected: it breaks Roles even everywhere. The PO made the
one-line checks.json change itself (read at run time, the code already honours a role's `reportOnlyIn`); the ticket is
done with no PR.
