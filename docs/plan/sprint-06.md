# Sprint 6: the world on screen, part 2 (M2)

After sprint 5 the player can start a game, walk the village and sleep. Sprint 6 makes the first week playable:
characters in the atlas, the farm, the wholesale market and the Hardware Store, the stall with haggling, the night
summary and wake-up, eating, and character creation with the tutorial. Sprint 7 adds animals, jobs and skills, the
bank, the phone apps, storms on screen, settings and a device pass.

Status lives in [../STATUS.md](../STATUS.md). Rules as in sprint 5: build from the approved Figma frames (file
[Cute Town Life](https://www.figma.com/design/ZFzvCc8FGXAENkQCSLPba2), pages named per ticket) with the Figma MCP;
one `UiState` per screen; per-frame values in Compose state; engine changes are `Tunables` with tests; pack art only
through the atlas. The design notes for each page are in `docs/plan/design-0N.md` under "D-xxx result".
Decisions behind the numbers: [design-review-1.md](design-review-1.md) and [economy-round-2.md](economy-round-2.md).

Order: 601 (any time) · 602 → 603 → 604 · 605 · 606 · 601 → 607. All need sprint 5's CTL-506. 608 (Nhick, on a
device) after 602–607.
CTL-519 (sim, brain only) any time after 601; it doesn't block the screen tickets. CTL-611 (sim, brain only) after
609; it doesn't block them either.

## CTL-601: Characters in the atlas: Cozy People layers (atlas v2)

The player and every NPC are drawn from the Cozy People pack's layers (body, hair, clothes; walk and tool frames),
which atlas v1 doesn't have.

- Add a sprite list `docs/design/atlas/characters-v1.json` (pack `people`): every layer sheet the D-106 creator and
  the D-702 cast use, with frames and `frameMs` for idle, walk (4 directions) and the tool actions (D-602). Read the
  pack from `CTL_PACKS_DIR` (the unzipped packs on the Mac, outside the repo: `<dir>/people/...`); if it isn't set
  or the pack isn't there, end with `LOOP: BLOCKED CTL-601: needs the Cozy People pack unzipped into
  CTL_PACKS_DIR/people` (Nhick unzips `Characters/char1.zip` with `char1.z01`).
- `tools/atlas` reads the new list by default; a test with a fixture sheet checks the frames.
- `core:render`: a `Character` drawable composed from layer ids (the order body → clothes → hair), facing and
  frame from Compose state; the saves' portrait layer ids (CTL-502) use it.
- Bump `atlas.version` to 2 in the PR description's instructions (Nhick builds and uploads `Atlas/v2` and pins the
  SHA); the code works with v1 + placeholders until then.

**Acceptance criteria**
- [ ] The builder includes every `characters-v1.json` sprite; the fixture test checks a 4-frame walk.
- [ ] The player walks with the walk frames in 4 directions on desktop (placeholder boxes without v2).

## CTL-602: The farm: targeting, plant, water, harvest, tools on the hotbar

Figma: "Farm + Market (D-104)" (farm part), "Targeting (D-603)", "Feedback (D-601)", "Tool effects (D-602)",
"Hardware Store (D-401)" (tool condition on the hotbar), D-404's round 2 edits.

- The player's plots on the village map are interactables; the targeting rules of D-603 pick the tile in reach and
  highlight it; the context button shows Plant / Water / Harvest (or why it's disabled: no stamina, needs a tool,
  bag full, not ready).
- Plant opens the seed picker sheet (seeds you own, what's in season, days to grow); Water and Harvest act at once.
  All through the engine (`Plant`, `Water`, `Harvest`, `EarlyHarvest` on a typhoon warning), costs from the engine.
- Hotbar: the watering can and hoe with their condition (worn below 50 = +20% stamina, shown as on D-401).
- Floating text for items, XP, money and stamina (D-601); tool effect strips (D-602) timed to the action.
- Planted tiles block walking (D-1003's note).

**Acceptance criteria**
- [ ] ViewModel tests: the context verb for an empty, a growing, a dry and a ready plot; a worn tool shows the
      higher stamina cost; harvesting adds the yield and its quality to the bag.
- [ ] On desktop: plant, water, sleep, water again until ready, harvest (screenshots in the PR, or a ViewModel test
      running the same steps on the real engine). The on-device recording is CTL-608 (PO decision for #152).

## CTL-603: Wholesale market and Hardware Store: the counters and their sheets

Figma: "Farm + Market (D-104)" (market part), "Hardware Store (D-401)", "Economy events (D-403)" (event chip and
price arrows), "Talk (D-701)" (Shop and Bye only), "Shopkeepers (D-702)", D-404's edits, the rooms from D-502/D-503.

- Walking into the market and the Hardware Store rooms; the shopkeeper behind the counter (D-702's look, hours and
  closed lines); talking opens the talk box with **Shop** and **Bye** (gifts come in sprint 7).
- Wholesale sheet: buy and sell at the engine's prices (12% either side of the middle), today's stock, open hours
  (05:00–10:00), the event chip and price arrows when an economy event runs.
- Hardware Store sheet: tier 2 tools (₱800), repairs (10% of the tier price), stall display (₱1,200), ice box, house
  upgrade 1 (₱25,000), with the wish list's "N days of income" from D-402.

**Acceptance criteria**
- [ ] ViewModel tests: buying more than the stock or the cash allows is refused with the engine's reason; a closed
      counter shows the closed line; buying the house upgrade raises max stamina by 10.
- [ ] On desktop: sell a harvest at the market, buy a tier 2 hoe, see its lower stamina cost on the next plant
      (screenshots in the PR, or a ViewModel test running the same steps on the real engine). The on-device recording is
      CTL-608 (PO decision for #152).

## CTL-604: The stall and haggling (N2)

Figma: "Stall + Night (D-105)" (stall part), D-404's edits (stall cap 35, board orders shown on the stall).

- Stall sheet: items from the bag, amounts (up to the cap of 35 per good, the display's limit), Cheap / Fair /
  Premium; the stall's state during the buyer waves (shoppers are visuals; sales settle at night, Design Review B3).
- **Haggling (engine, Design Review N2):** about 1 shopper in 10 (`haggleChancePercent` 10) offers 85–95% of the
  tier price (`haggleOfferMinPercent` 85, `haggleOfferMaxPercent` 95). While the player is at their stall, up to 3
  a day (`hagglePromptsPerDay` 3) become a prompt: **Accept** (sale at the offer, +1 regular), **Counter** once at
  the midpoint (succeeds at 50% + 5% per Business level, at most 90%; seeded), or **Decline** (−1 regular when it
  happens more than twice a day). All other haggles settle automatically: accepted when the offer is inside the
  item's tier band. Each haggle pays `HAGGLE` XP (5). Rolls on the stall's own `SeededRandom` stream.

**Acceptance criteria**
- [ ] Engine tests: the prompt cap holds; auto-settled haggles stay inside the tier band; same seed, same haggles;
      the simulator's checks for `solo` move by less than 3% (haggles happen for bots too).
- [ ] On desktop: stock the stall, get a haggle prompt while standing at it, counter it (screenshots in the PR, or a
      ViewModel test running the same steps on the real engine). The on-device recording is CTL-608 (PO decision for
      #152).

## CTL-605: The night summary, the wake-up card, passing out

Figma: "Stall + Night (D-105)" (night summary), "Day edges (D-604)", "Weather + bad nights (D-206)" (pass-out),
"Upkeep + wish list (D-402)" (bills in the summary), "Economy events (D-403)" (the news on the wake card).

- Replaces sprint 5's placeholder night card: units sold, income, spoiled stock, costs (rent, feed, land tax,
  repairs), XP and level-ups, from `NightSummary`; then the morning card (date, weather, today's events and news).
- Passing out at 02:00: the pass-out screen with the healer (**1% of net worth, ₱100–1,500, wake at 90**, Design
  Review M4 and CTL-507) or rest (wake at 70). The late-sleep notice as on D-206.
- The first day of a season gets its card (D-604).
- The weekday (PO decision for #131; design doc, Season length: a season is four 7-day weeks, Monday to Sunday):
  `GameDate.weekday` in core:model, derived, not saved: day 1 of every season is a Monday, `(day − 1) mod 7`, the
  La Niña / El Niño extra week (days 29–35) too. The HUD date and the morning card read "Dry 14 · Sun" as D-103
  shows (three-letter English names).

**Acceptance criteria**
- [ ] ViewModel tests: the summary's lines add up to the day's cash change; the healer price shown equals the
      engine's fee.
- [ ] Model test: day 1 is Monday, day 7 Sunday, day 8 Monday, day 35 Sunday; the HUD shows the weekday.
- [ ] On desktop: a day with sales and a spoiled item, then a pass-out night (screenshots in the PR, or a ViewModel test
      running the same steps on the real engine). The on-device recording is CTL-608 (PO decision for #152).

## CTL-606: Eating (M4's meal cap)

- Engine: `Eat(itemId)` for food items (cooked dishes and eatery meals; each has `stamina` in the catalog).
  Stamina rises only up to max; the first 3 meals a day give full value, later ones 25% (`fullMealsPerDay` 3,
  `extraMealPercent` 25). Resets at night.
- The eatery: Mel's counter (D-702) sells meals (a ₱45 meal gives 15 stamina; the catalog's dishes and prices).
- Eat from the bag (the bag sheet) and at the eatery; floating stamina text (D-601).

**Acceptance criteria**
- [ ] Engine tests: the 4th meal gives 25%; eating at max stamina is refused with a reason; the count resets
      at night.
- [ ] On desktop: buy and eat a meal at the eatery when tired (screenshots in the PR, or a ViewModel test running the
      same steps on the real engine). The on-device recording is CTL-608 (PO decision for #152).

## CTL-607: Character creation and the tutorial week (M11)

Figma: "Character + Tutorial (D-106)". Decisions: [design-review-1.md](design-review-1.md), M11.

- Character creation: name, look (Cozy People layers from CTL-601, every D-106 option through CTL-610's palette
  swaps), role (the 4 roles the engine has: farmer,
  vendor, butcher, worker; Fisher and Student shown as "coming soon"), village name; replaces sprint 5's default
  "Juan".
- The tutorial: Grandma Pilar's tips as the D-106 overlay, in M11's order: day 1 moving, the context button and
  **eating**; day 2 **spoilage** and the stall; day 3 the wholesale market; day 4 **storm warnings** in the Village
  Daily; day 5 the **town project bar**; loans are shown in the Bank, never offered. Skippable with the confirm
  dialog.
- **First-season goal:** Grandma Pilar gives 3 goals for the role (farmer: harvest 50 kg, sell at the stall on 5
  days, save ₱5,000; vendor: sell 200 units, reach 15 regulars, save ₱8,000; butcher: collect 30 eggs, butcher one
  animal, save ₱6,000; worker: work 20 shifts, reach Labor 3, save ₱6,000), shown on the HUD's goal chip; done
  gives a small gift (a tier 2 tool or ₱1,000).
- The butcher starts with 2 laying hens (CTL-507).

**Acceptance criteria**
- [ ] ViewModel tests: creation validates the name (1–16 letters and spaces, a small word filter as a list in `core:common`);
      each tutorial step shows on its day and only once; a goal completes from engine state.
- [ ] On desktop: a new farmer goes from creation through day 2's tips (screenshots in the PR, or a ViewModel test
      running the same steps on the real engine). The on-device recording is CTL-608 (PO decision for #152).

## CTL-608: Device pass: the sprint 6 screens on a phone (recordings)

From the PO decision on PR #152 (DECISIONS.md, 2026-11-30): the unattended loop has no device, so the screen
tickets' on-device recordings come here. Nhick (or an interactive session with a device) runs them; the loop skips
this ticket and ends with `LOOP: BLOCKED CTL-608: needs a device` if it is the next one.

- Record on an Android phone (and the iOS simulator where it runs), one clip each, attached to this ticket's PR:
  602 plant, water, sleep, water again until ready, harvest; 603 sell a harvest at the market, buy a tier 2 hoe,
  see its lower stamina cost on the next plant; 604 stock the stall, get a haggle prompt, counter it; 605 a day
  with sales and a spoiled item, then a pass-out night; 606 buy and eat a meal at the eatery when tired; 607 a new
  farmer from creation through day 2's tips.
- Compare each screen with its Figma frame (the tickets name the pages); look fixes become tickets. This includes
  the character looks CTL-601 picked (Carmen, Rudy, Mel against D-702; Pilar on D-106's recipe, not D-701's
  placeholder; the player's default), which are recipes in `docs/design/atlas/characters-v1.json` (PO decision for #161).
- Fix only what breaks on the device (touch, scale, safe areas); anything bigger becomes a ticket.

**Acceptance criteria**
- [ ] The six recordings in the PR; each step works on a phone.
- [ ] The Figma comparison listed per screen, with a ticket for each difference to fix.

## CTL-519: Meat and egg supply contracts between vendors and butchers (E4, trade between players)

From the PO decisions on PR #149 (DECISIONS.md, 2026-11-30). After CTL-518, trade between players is 3.5% in
`server-4` and 4.1% in `server-8` (aim ≥ 15% from season 3). The PR shows that meat and eggs are about half of what a
vendor sells, and no contract covers them. A sim ticket that runs alongside the screen tickets: brain only (core:ai).
Contracts already take any item (Contracts.kt). Not part of this ticket: pricing offers against the seller's
alternative (f).

- A vendor offers contracts for the meat and eggs it sold last week, sized as for crops (`vendorContractSharePercent`
  of its average day, with CTL-518's top-ups), only while the world has a butcher. Days and lead come from the
  animals' cycle (eggs every night from laying hens; meat when an animal is ready) instead of a crop's growing days.
- A butcher signs what its herd can deliver at the offered price (the biggest part it can fill, CTL-513), keeps
  those units back from its stall and wholesale, and declines when the contract pays less after tax than its stall
  would (`butcherStallPays`, CTL-509). A short delivery pays the usual penalty.
- Vendors' meat and egg buy orders (CTL-508) count contracted units as incoming, as `contractIncoming` does for crops.

**Acceptance criteria**
- [ ] Brain tests: a vendor that sold eggs last week offers an egg contract when the world has a butcher, and none
      without one. A butcher signs only what its herd can deliver, keeps those units back and declines an offer
      priced below its stall. Same seed, same contracts.
- [ ] Trade between players reported for `server-4`, `server-8` and `solo`, before (CTL-518) and after, on the same
      10 seeds (1–10, 5 years), with the share through contracts split into crops and meat/eggs. If trade is still
      under 10%, the PR says what held it back.
- [ ] Roles even and No losing role no more than 5 points worse than CTL-518. No losing role's lowest careful season
      not lower. Butcher week 1 not lower. `--set brainContractDays=0` unchanged.

## CTL-520: Butcher week 1, closed: growing animals' feed counts with the animal, then a patient-role band

PO decision (claude.ai, 2026-11-30, on PR #138), final for this question: the butcher's week 1 is −₱94 a day after
CTL-515, all of it feed eaten by chicks and a piglet that don't earn yet.

- Operating income counts feed eaten by an animal that hasn't yet produced (laid, been butchered or sold) as part
  of that animal's value, like the animal's price (CTL-501 leaves assets bought out). From its first product on,
  its feed is a running cost as now. When an animal is sold or butchered, its counted feed leaves with it.
- Whatever is left after that is accepted: the design doc calls livestock "patient, big payouts". The butcher's
  Early target for week 1 becomes **≥ −₱100 a day**, with **days 8–14 ≥ ₱0** added as a new butcher target
  (`TARGETS` and `checks.json`). No starting feed, no change to play.
- auto-PO, 2026-11-30, on PR #169: the days 8–14 band is **≥ −₱10 a day**, not ₱0. With growing feed held, the
  careful butcher's days 8–14 come out at −₱8 (10 hens' feed ~₱35 a day against ~₱30 of wholesale eggs); closing
  that would need a change to play, which this ticket rules out.

**Acceptance criteria**
- [ ] A unit test: a chick's feed is counted with the chick until its first egg, then as cost.
- [ ] `solo` and `server-4`: the butcher's week 1 and days 8–14 reported; both inside the new bands (week 1
  ≥ −₱100, days 8–14 ≥ −₱10).
- [ ] No other role's checks move.

## CTL-521: Trade between players, measured on what roles buy (E4 measure)

PO decision (claude.ai, 2026-11-30): trade between players is 3.5–4.1% of **goods sold**, but most goods are sold to
NPC shoppers at stalls, so that share can't reach 15% however well players trade. What shows whether roles need each
other is where a role's **inputs** come from.

- New measure "Inputs from players": the share of what vendors, butchers (and later cooks) buy for their work that
  comes from other players (board fills, contracts) rather than the wholesale market or the feed store, by value,
  from season 3, in multiplayer scenarios. Aim **≥ 40%** in `server-4` and `server-8` (advisory).
- Keep "Trade between players" (share of goods sold) as a report-only line, so the two can be compared.

**Acceptance criteria**
- [ ] The new check in `checks.json` and the report; a unit test on a hand-made day (a vendor buying 10 kg from a
      player and 30 kg wholesale reads 25%).
- [ ] Both numbers reported for `server-4`, `server-8` and `solo` after CTL-519.

## CTL-611: Inputs from players toward 40%: vendors' contract volume, butchers' feed corn from farmers (E4)

From the auto-PO decision on PR #170 (DECISIONS.md, 2026-11-30). CTL-521's new measure reads 8.8% in `server-4`,
7.7% in `server-8` and 19.8% in `solo` (seasons 3–4, seeds 1–10), against an aim of ≥ 40% in the server worlds.
Butchers buy nothing from players, and vendors still buy ~90% of their stock wholesale. A sim ticket, brain only
(core:ai), that runs alongside the screen tickets; no design number changes (feed store price, spread, contract
rules stay as they are), and no meat contracts (held for Nhick, DECISIONS.md #162).

- First find out, and say in the PR, why feed corn from farmers doesn't beat the feed store for butchers in these
  runs, even though the design doc has a direct deal at the middle price saving both sides about 12% and the feed
  store following the fuel index. Then fix what the brains get wrong: the butcher's corn offers, buy orders and
  feed-corn contracts (CTL-404, CTL-501, CTL-511) and the farmer's choice to grow and sign for corn.
- Find out what keeps vendors' contracts and board fills at ~10% of what they buy in the server worlds (how many
  offers, how much each covers, how many farmers sign), and raise it with brain changes only. Brain numbers may move
  as `Tunables` (with tests).

**Acceptance criteria**
- [ ] Brain tests for each behaviour changed. Same seed, same actions.
- [ ] Inputs from players reported for `server-4`, `server-8` and `solo`, before (CTL-521) and after, on the same
      10 seeds (1–10, 1 year), split by role. Higher than CTL-521's in `server-4` and `server-8`. If still under
      40%, the PR says what held it back.
- [ ] Roles even and No losing role no more than 5 points worse than CTL-521. Butcher week 1 and days 8–14 still in
      their bands. `--set brainContractDays=0` and `--set brainOrderDays=0` still run.

## CTL-609: Tunables headroom: the livestock numbers become one nested group, with a save migration

From the PO decision on PR #159 (DECISIONS.md, 2026-11-30). `Tunables`' constructor sits at the JVM's 255-slot limit
(a `Long` takes two); CTL-606 only got in by turning two XP numbers into `Int`. The next new top-level number breaks
class loading (`ClassFormatError: Too many arguments`). An engine housekeeping ticket, no change to play.

- Move one existing family out of the top level into a nested `@Serializable` group, as `haggling` and `eating` are:
  the livestock numbers (`butcherStartingCash` through `porkYield`: permit, chick and piglet prices, coop and pen
  sizes, feed grams, yields), as `Tunables.livestock` (`LivestockTunables`). If another family frees more slots for
  less churn, the dev may pick it and say why in the PR.
- `SaveCodec`: a migration from version 8 that moves the old top-level keys into the nested object; `CURRENT_VERSION`
  goes up by one.
- What-ifs: `--set`, `--sweep`, `--solve` and scenario `overrides` keep working for the moved numbers (dotted names
  such as `livestock.chickPrice`, or the old flat names mapped, whichever the runner already supports for nested
  groups); scenario files and `tools/sim-bots/what-if/*.args` that use the old names are updated.
- KDoc on `Tunables` says how many slots are left.
- From the PO decision on PR #164: the first-season goal numbers (CTL-607's `FirstSeasonGoals` targets and
  `GIFT_PESOS`) move into `Tunables` as a nested group (`Tunables.goals`, `GoalTunables`), defaults unchanged.

**Acceptance criteria**
- [ ] A save written at version 8 (a test fixture) loads with the same livestock numbers; a new save round-trips.
- [ ] `FirstSeasonGoals` reads its targets and gift from `Tunables.goals`; `GoalsTest` passes unchanged.
- [ ] `solo`, `server-4` and `server-8` (seeds 1–10, 1 year) give the same CSVs before and after, byte for byte
      (no number changed).
- [ ] A what-if on a moved number (e.g. `chickPrice`) still changes the run.


## CTL-610: The creator's options as palette swaps in the atlas (CTL-601 follow-up)

From the PO decision on PR #161 (DECISIONS.md, 2026-11-30). D-106's creator (8 skins, 14 eyes, 15 hair × 14
colours, 11 tops × 10 colours, bottoms, shoes) is about 400 layer sheets, about 33M px with the 4 animations, against
4.2M px in one 2048 atlas. The design doc asks for "body, skin tone, hair, eyes and outfit from the Cozy People pack",
so every option stays; the atlas keeps one sheet per style and recolours it.

- `tools/atlas`: for each creator layer family, keep one sheet per style (colour 0) and derive a colour table per
  colour by comparing the pack's colour columns pixel by pixel (source colour → target colour). A colour that doesn't
  map one to one fails the build clearly. The tables go into `atlas.json` (built output on Drive, never in git). A
  list in `docs/design/atlas/` names the creator's families, styles and colours (D-106's options).
- `core:render`: `CharacterLook` takes a style and a colour per layer; the look's layers are recoloured once when the
  look is set (cached), never per frame. The named looks (player, Pilar, the shopkeepers) keep working.
- The atlas stays one 2048 sheet with room left (the builder fails over the limit, as now).
- Nhick builds the next atlas after this merges with the default lists. If atlas v2 isn't built yet, he builds this
  one instead, so the packs are cut once.

**Acceptance criteria**
- [ ] A fixture test: a style recoloured with its derived table equals the pack's sheet for that colour, pixel for
      pixel, for every animation and direction; a colour that doesn't map one to one fails with the layer named.
- [ ] Every D-106 option (skin, eyes, hair × colour, top × colour, bottom, shoes) resolves to sprites in a fixture
      atlas; the real build's size and free space are in the PR.
- [ ] `CharacterTest`: a recoloured look draws in the right colours, and recolouring happens once a look, not per frame.

## CTL-612: Plants on the farm: the crops' growth stages in the atlas

Found by the PO (2026-12-01): every crop draws as a placeholder box. `FarmViews.kt` asks for `crop/<id>/growing` and
`crop/<id>/ripe`, but no crop sprite was ever listed for the atlas (`sprites.json` has buildings, trees and props
only).

- Read the Cozy Farm pack in `CTL_PACKS_DIR/farm` (the loop may read it: Nhick's `.claude/settings.local.json`) and
  list in `docs/design/atlas/sprites.json` every growth stage of the game's seven crops (rice, tomato, eggplant,
  cabbage, corn, carrot, pumpkin), as `crop/<id>/<stage>` with stage 0 (seed or sprout) up to the pack's last stage
  (ripe), from the pack's crops sheet (its rows per crop; the assets notes say 5 frames each, rows tomato 1, cabbage
  8, rice 9, eggplant 10; confirm against the sheet). Also the tilled and watered soil if the pack has them.
- `FarmViews.kt`: draw the stage by growth: stage = floor(grown% × (stages − 1)), the last stage only when ripe;
  a withered or off-season look only if the pack has one (else nothing new). Quality doesn't change the sprite.
- A test that every crop in the catalog has its stages listed (so a new crop can't ship as a box).
- The PR says how big the atlas gets (the builder's size line) and asks Nhick to build atlas v3 with the default lists
  plus `--our-art-json docs/design/atlas/our-art-v19.json --our-art our-art-v19.png`, upload `Assets/Atlas/v3/`,
  and pin it.

**Acceptance criteria**
- [ ] Every catalog crop has stages in `sprites.json`; the test checks it.
- [ ] On desktop with the atlas built from the new lists, a planted tomato shows its stages as it grows and its
      ripe frame when ready (screenshots in the PR; boxes without v3 are expected).
