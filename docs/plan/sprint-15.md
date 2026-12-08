# Sprint 15: village life, part 7 (M3): the festival afternoon for players

Written 2026-12-09 by the PO check-in (the gap check is in [GAPS.md](GAPS.md)). Festivals already have the dressed
plaza, contests, food carts and the Refreshed boost (CTL-867, CTL-868, CTL-889, CTL-890). This batch gives the player
something to sell and buy there: **festival stalls** players rent for the afternoon, the **traveling jeweler** with
gold bars and rubies, and the doc's **whole roast pig**, a Cooking 8 dish made for the Village Fiesta's stalls.
They follow sprint 14's CTL-924 and CTL-925.

Sources: D-904 ([design-09.md](design-09.md), "Festival extras"), D-1104's jeweler ([design-11.md](design-11.md)),
the design doc's dish table ("Whole roast pig: a pig, 4 hours, ₱6,000, feeds a festival, Cooking 8, sells at the
Village Fiesta"), "You don't have to mine" (the traveling jeweler at every festival, +50%) and "Comfort spending"
(festival stalls). Decisions: [DECISIONS.md](DECISIONS.md), rows of 2026-12-09 for CTL-926 to CTL-931. Status lives in
[../STATUS.md](../STATUS.md).

Every ticket is Linux-buildable. Figma: D-904's page "Festival extras (D-904)" frames the stall slots and the jeweler;
the sheets reuse the stall sheet (CTL-604), the food cart sheet (CTL-890) and the Kitchen (CTL-887). Screenshots
headless, Light and Dusk, portrait and landscape (CTL-872).

Rules for the whole sprint (as sprints 9 to 14):
- **Brains never rent a festival stall, buy from the jeweler or cook.** The sim-bots worlds play exactly as before:
  the 30-day report and the world checks give the same numbers (say so in each engine PR).
- **When a festival afternoon happens** is one rule, the food carts' (`foodCartsToday()`: a festival day, economy
  events on, no typhoon or super typhoon landed), 12:00 to 21:00 (`Tunables.festivalFood`'s hours). Stalls and the
  jeweler read the same function; don't copy it.
- **Maps (CTL-913):** new map objects go through `MapNeeds.kt` (feature:world desktopTest), `needs.json` and
  `NEEDS.md` regenerated (`MapNeedsTest -PwriteNeeds=true`), and **one placeholder object** each (`placeholder=true`,
  no tiles, no collider, touching nothing) at a free spot of the plaza; the PR lists them under "Placeholders for
  Nhick". Never run the `gen_*.py` map scripts.
- New numbers are nested tunables (`Tunables.CONSTRUCTOR_SLOTS_LEFT` is 7): one new group, `Tunables.festivalStalls`
  (`FestivalStallTunables`), holds the stall and roast pig numbers; the jeweler's go there too (`jewelerPercent`).
- Every line of text ≤ 70 characters, English, sentence case.

## CTL-926: Festival stalls in the engine

Depends on nothing (CTL-889's `foodCartsToday`, the stall code in `Stall.kt`). D-904; DECISIONS 2026-12-09 (CTL-926).

- `FestivalStallTunables`: `slots` 4, `rentPesos` 150 (after inflation), `buyerPercent` 170 (D-904: "today's buyers
  × 1.7"), `poolPercent` 30 (the share of a good's day demand that shops at festival stalls), `ownGoodsPercent` 170
  (the festival's own goods, D-904: "the Fiesta's meat × 1.7"), `ownGoods`: festival name → item ids or categories:
  Summer Fruit Fair → tomato, eggplant, pumpkin (fruit stand-ins, as its contest); Village Fiesta → pork,
  chicken_meat, egg, whole_roast_pig; Rainy Day Bazaar → every FISH; Rice Harvest Thanksgiving → rice; Harvest Fair →
  every CROP; the other three none.
- `GameState.festivalStalls`: today's rented slots (slot 0..slots-1 → player id and its listings), cleared each night.
- `RentFestivalStall(slot)`: refusals in order `NoFestivalToday` (not `foodCartsToday()`), `StallClosed` (outside
  12:00 to 21:00), `SlotTaken`, `AlreadyRented` (one a player a day), `NotEnoughCash`; an errand (no stamina), rent
  `MoneyFlow.FESTIVAL_STALL_RENT` (a transfer into `GameState.villageFund`, counted in the night's FUND_INCOME).
  `festivalStallRefusal(player, slot)` for the screen.
- `StockFestivalStall(itemId, quantity, tier)`: as `stockStall` (the same tiers, oldest batches first, no display
  limit beyond the bag), only on the player's rented slot; `UnstockFestivalStall(itemId)` returns a listing to the
  bag. Goods that are never traded (pantry, jewelry, pet food, tools) are refused `NotSellable`; snacks too.
- Sales settle at night in CASH_FLOWS after the stall market, as `StallSale`s marked `festival = true`: for each good,
  the pool = its day demand × `poolPercent` × `buyerPercent` (× `ownGoodsPercent` when it is the festival's own),
  shared among the rented slots in proportion to their stock of it (whole units, the remainder to the earliest
  stocked), at the tier price of the day's market (the same price function as the stall); stall tax as the stall;
  `whole_roast_pig` has no day demand, so its pool is fixed: `roastPigPool` 2 a festival, 4 at the Village Fiesta.
  Unsold goods go back to the bag with their days. `PlayerNight.festivalSales` for the night summary; the ledger's
  `STALL_SALES` takes them (no new faucet kind).
- The player's own stall is untouched: it sells its morning and its waves as before.
- Save: the next free save version adds the tunables at their defaults and no rented slots; its migration test.

**Acceptance criteria**
- [ ] Tests: every refusal in order; rent reaches the village fund; the pool and its split between two players
  (proportional, remainder rule); the own-goods multiplier at the Fiesta and not at Neighbors' Day; unsold goods home
  with their days; nothing rentable on a landfall festival or with events off; the save migration.
- [ ] Bot report and world checks unchanged (brains never rent).

## CTL-927: Festival stalls on screen

Depends on CTL-926 (CTL-604's stall sheet, CTL-890's food cart pattern). D-904.

- Map: four objects `use: festivalstall` `slot: 0..3` `festival: stall` on the plaza, shown by `withFestival` only
  while the food carts are (`FestivalDress.cart`); placeholders for Nhick (CTL-913), each drawn with the existing
  `prop/stall` sprite while it is a placeholder, nothing else new. `MapNeeds.kt` names them.
- Verb: a free slot reads **Rent** (Disabled with `festivalStallRefusal`'s words: "Taken", "Rented one", "₱150"
  when cash is short); a confirm "Rent this stall for ₱150? Unsold goods come home tonight." → `RentFestivalStall`;
  your slot reads **Stall** and opens the festival stall sheet: the stall sheet's layout (CTL-604), the bag's
  sellable goods, Cheap / Fair / Premium with today's ≈ price, Stock → `StockFestivalStall`, a listing's Take back →
  `UnstockFestivalStall`, a "Festival goods sell more" tag on the festival's own goods. Another player's slot reads
  "Taken" (or its owner's name for an AI neighbour's: none rent yet). A slot no one rented shows an NPC vendor at it
  (the D-904 rule "NPC vendors take the slots nobody rents"), a still `nb-*` look, nothing to do.
- The night summary's sales section adds "Festival stall" lines (units and pesos a good); the rent is in the
  day's flows as "Festival stall rent".
- The Calendar's festival detail and Today's festival line add "Rent a festival stall from 12:00".

**Acceptance criteria**
- [ ] VM tests: Rent and its refusals, the sheet's rows and Stock, Take back, the night summary lines.
- [ ] `MapNeedsTest`, the map check (placeholders warn only), `SpriteNamesTest` green.
- [ ] Headless screenshots under `docs/screenshots/CTL-927/`: the plaza on the Village Fiesta with the slots, the
  rent confirm, the festival stall sheet; Light and Dusk, portrait and landscape. PR lists "Placeholders for Nhick".

## CTL-928: The traveling jeweler in the engine (gold bars and rubies)

Depends on nothing (CTL-899 / CTL-901's jewelry). D-904, D-1104; DECISIONS 2026-12-09 (CTL-928).

- Catalog: `gold_bar` (MINED, PIECE, ₱2,200) and `ruby` (MINED, PIECE, ₱900), the design doc's bases; not in the
  village demand (never on stalls or the board); the junkshop buys them at its 60% (CTL-803's "every mined good has a
  buyer"). Nothing mines them yet (floors 21–40 come later).
- `jewelerStockToday()` = `foodCartsToday()`; the menu: `friendship_bracelet`, `simple_ring`, `fine_ring`,
  `wedding_bands`, `gold_bar`, `ruby`, each at `jewelerPercent` (150) of its catalog price, after inflation.
- `BuyFromJeweler(itemId, amount)`: refusals `NoFestivalToday`, `JewelerClosed` (outside 12:00 to 21:00),
  `NotOnMenu`, `InvalidQuantity`, `NotEnoughCash`; an errand, `MoneyFlow.JEWELRY` (the sink Ramon's sales use).
  Bought rings and bands work like Ramon's (asking out, proposing, the wedding).
- Tastes: `ramon` loves `gold_bar` (the doc's; his `silver_bar` stand-in becomes a like); `celine` and `ivy` love
  `ruby`; everyone else likes gold bars and rubies unless a taste says otherwise (a jewelry-like default, as
  `JEWELRY`'s). The child's tastes keep MINED disliked.
- Save: the next free save version (after CTL-926's) adds `jewelerPercent`; its migration test.

**Acceptance criteria**
- [ ] Tests: the menu and its prices with inflation; every refusal; a bought simple ring proposes as Ramon's; the
  tastes above; gold bars and rubies never in the market's demand or the board's goods; the junkshop's price.
- [ ] Bot report and world checks unchanged.

## CTL-929: The traveling jeweler on screen

Depends on CTL-928 (CTL-890's food cart sheet, CTL-904's jewelry rows). D-904, D-1104.

- Map: one object `use: jeweler` `festival: cart` on the plaza (a placeholder for Nhick, CTL-913), shown with the
  carts; sprite `Prop/Jeweler stand` (our art: a 32 x 32 table with a purple cloth and a small sign, drawn by script on
  the latest `our-art-vN.png` with `Item/Ruby` 16 x 16, a red cut gem; `our-art-v(N+1).png/json`, a note line; no
  pack pixels). The jeweler stands behind it: a new look `jeweler` in `characters-v1.json` from existing layer ids
  only (an older traveller: a hat or `acc/` piece, a long coat colour none of the twenty wear), not a villager (no
  talk box, no hearts).
- Verb **Jeweler** opens the jeweler sheet (the food cart sheet's layout): tabs **Rings** (bracelet, simple ring, fine
  ring, wedding bands) and **Gems** (gold bar, ruby); a row each with its picture, what it is for ("Ask someone out",
  "Propose", "For the wedding", "A gift Ramon loves", "A gift Celine and Ivy love"), the price, a stepper, Buy · ₱N →
  `BuyFromJeweler`, the engine's refusal on a Disabled button; the line "Ramon makes these for less. Mining 2 and 5
  make your own." under Rings; toast "Bought a simple ring for ₱4,500.".
- The gift picker's Mining tab shows gold bars and rubies; the bag shows them.

**Acceptance criteria**
- [ ] VM tests: the sheet's rows and tabs, Buy, refusals, closed outside the festival afternoon.
- [ ] `SpriteNamesTest`, `MapNeedsTest` and the map check green.
- [ ] Headless screenshots under `docs/screenshots/CTL-929/`: the jeweler at the Christmas Festival, both tabs; Light
  and Dusk, portrait and landscape. PR lists "Placeholders for Nhick".

## CTL-930: The whole roast pig in the engine

Depends on CTL-926 (its pool), CTL-886 (cooking). Design doc dish table; DECISIONS 2026-12-09 (CTL-930).

- Catalog: `whole_roast_pig` (category `ROAST`, new; PIECE, ₱6,000, keeps 1 day, no `stamina`): not edible (`Eat`
  refuses `NotFood`), not in the village demand, sold only at a festival stall (CTL-926's fixed pool), giftable
  (everyone likes it; Ben and Mel love it).
- Recipe `whole_roast_pig` = 12 kg pork → 1, Cooking 8, one batch only (`Recipe.maxBatches` 1), and its own time and
  stamina: `Recipe.minutes` 240 and `Recipe.stamina` 20 (new optional fields; the other recipes keep the cooking
  tunables' 30 min and 5). `cookRefusal` gains nothing new (the clock and stamina rules cover 4 hours).
- Its numbers: 12 kg pork is ₱4,080 at the catalog price; at the Fiesta's festival stall the pig sells at the Fair
  tier ≈ ₱6,000, a day's cooking and selling for about ₱1,900 more than the pork. Write that in the PR.
- Save: the next free save version adds the recipe to an older save's cooking tunables; its migration test.

**Acceptance criteria**
- [ ] Tests: the recipe at Cooking 8 and refused at 7, 4 hours and 20 stamina, one batch; `Eat` refuses it; it
  sells only through a festival stall (2 a festival, 4 at the Fiesta); the tastes; the migration.
- [ ] Bot report and world checks unchanged.

## CTL-931: The whole roast pig on screen

Depends on CTL-927, CTL-930 (CTL-887's Kitchen sheet).

- The Kitchen lists it last ("4 h · 20 stamina · sells at festival stalls"), locked "Cooking 8", the stepper fixed at
  1. The festival stall sheet shows it with the "Festival goods sell more" tag at the Fiesta; the bag shows it (no
  Eat button); the gift picker's Food tab has it.
- Art: `Dish/Whole roast pig` (our art, 16 x 16 in the dishes' palette, by script on the latest our-art sheet, the
  next version with a note line).

**Acceptance criteria**
- [ ] VM tests: the Kitchen row locked and unlocked, the bag without Eat.
- [ ] `SpriteNamesTest` green.
- [ ] Headless screenshots under `docs/screenshots/CTL-931/`: the Kitchen with the row, the festival stall sheet with
  a roast pig; Light and Dusk, portrait and landscape.
