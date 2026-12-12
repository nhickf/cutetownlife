# CLAUDE.md

Guidance for Claude Code when working in this repository.

## Start here

The work is planned as tickets in [docs/plan/](docs/plan/README.md): read `docs/plan/README.md` for the loop
(one ticket per session, branch from `develop`, PR back to `develop`) and take the next ticket named in
`docs/STATUS.md` (the one place for ticket status; specs are in the current sprint file under `docs/plan/`). Tickets carry the design doc's numbers, because the doc itself lives in
Claude Docs.

**Cloud runs** ("Dev ticket (cloud)"): an Opus chief reads the ticket and briefs subagents in `.claude/agents/`
(engine-dev, ui-dev, art-dev, screenshots; Sonnet), runs them in parallel where their files don't overlap, then
integrates, runs the build and opens the PR. CI's PO review (Opus) judges the PR against the ticket.
The cloud run's behaviour lives in `.claude/commands/cloud-dev.md` (the workflow only picks next / fix), so it can be
improved without touching `.github/`. After every engine change on develop the **Simulation** workflow runs the
world and the bot balance report; the PO check-in reads it.
The chief must **never start a subagent in the background** (`run_in_background: true`) and never end its turn while
a subagent is still working: a cloud run is one turn, so ending it to wait kills the run and loses the work (this
lost two CTL-810 runs on 2026-12-05). Run subagents in the foreground; for parallel slices, put several Agent calls
in one message and wait for all of them. Commit and push the branch before the run ends, whatever state it's in.

## What this is

**Cute Town Life**: a cozy 2D (¾ top-down, pixel art) town life sim for Android and iOS, with desktop for
development and as a PC host. A small-community economy (farming, market stalls, animals, fishing, mining, jobs,
government, family), played offline or on a self-hosted multiplayer server.
Kotlin Multiplatform + Compose Multiplatform, shared code in `commonMain`.
Application / bundle ID: `com.creativegrpcx.cutetownlife` (permanent once shipped). Base package: the same.

The architecture follows Shin (`nhickf/projectanime`): same toolchain, convention plugins, dependency rules and
state management. When in doubt, copy what Shin does.

**Source of truth for rules and numbers:** the design doc "Cute Town Life — Game Mechanics Design" (Claude Docs:
container `{"kind":"project","id":"84de0513-9a7f-428c-b7c5-dfe48d5b7b39"}`, prose node `8c0cd4b7-b053`; read it with
`payload {"kind":"search","text":"..."}` and `engine: "prose"`, never whole, and never edit it from the CLI).
Code follows the doc; balance targets become tests in `tools/sim-bots`. English only in game text.

Hard rules:
- **Purchased asset packs** (shubibubi pixel art, music) are licensed for in-game use only. Never commit the raw
  packs, never publish them, never put them in a public place. This repo stays private.
  The original pack zips live only on Drive and in the private repo `nhickf/cutetownlife-assets` (`original/`), and
  the built atlases in its `atlas/vN/`. Only the *Build atlas* workflow (`build-atlas.yml`, secret
  `CTL_ASSETS_TOKEN`) checks that repo out; no Claude step ever does.
- **Atlas is automatic:** a merge into develop that changes `docs/design/atlas/**` (sprite lists, our-art list or
  PNG) builds the next atlas version and pins `gradle/atlas.properties` on develop. Never edit
  that pin by hand. To add art in a ticket:
  - **Art direction (Nhick, 2026-12-10): pack art only.** Drawn-by-us sprites ("our art", the gen_*.py scripts) don't
    fit the packs and are no longer added. Every sprite the game needs comes from the purchased packs: the closest
    pack sprite (the packs hold many items, foods, furniture, props, signs and decorations: farm `ui/items.png`, town
    `items_inventory.png`, fishing `Fish Forage Items/`, winter and summer globals, interior sheets), or pack pieces
    combined in a sprite list. When nothing in the packs fits, reuse a near one (another colour, a similar object)
    rather than drawing. Existing our-art sprites are being replaced: docs/plan/art-packs.md. Never add a new
    `our-art-vN` version.
  - *Pack sprites*: add them to `sprites.json` / `interior-v1.json` / `characters-v1.json` only when the pack, file
    and rectangle are known from a design note (agents can't see the packs). Otherwise end the ticket BLOCKED
    ("needs pack sprite rects") and the PO gets them.
- **Maps are hand-made (CTL-913):** Nhick lays out every map in the web studio (docs/plan/studio-1.md);
  the maps in `docs/design/maps/*.tmj` are his design. Agents never move, add or remove ground, buildings, props,
  decor, collision, walkways or furniture on a map by their own design, and never run the `docs/design/tools/gen_*.py`
  scripts that write maps (gen_village, gen_interior, gen_quarry, gen_board, ...: history, kept to read). A ticket that
  needs something new on a map:
  1. adds the need through the code that generates the list (feature:world's desktopTest `MapNeeds.kt`), then regenerates
     `docs/design/maps/needs.json` and `NEEDS.md` (`MapNeedsTest -PwriteNeeds=true`, see Build);
  2. drops **one game object** for it (the spawn, door, place or `use` object the need names) at a free spot of the
     map with the bool property `placeholder=true`: no tiles, no studio piece, no collision rectangle, touching no
     other object of its layer and no collision rectangle. The map check fails anything else and lists each
     placeholder as a warning "for Nhick to place"; the game works with it until he does;
  3. says so in the PR ("Placeholders for Nhick"). Only CTL-914 hand-overs adapt the code to a map Nhick pushed.
  The PO review rejects a PR that edits a map's art or layout beyond this.
- **Determinism:** game rules use only `SeededRandom` (core:sim). Never `kotlin.random`, the clock or platform
  APIs inside core:sim.
- Never commit keystores, `.p8` files, service-account JSON or passwords.

## Build

```bash
./gradlew :composeApp:assembleDebug
./gradlew testDebugUnitTest desktopTest           # all multiplatform modules, JVM
./gradlew :core:sim:desktopTest                   # one module
./gradlew :tools:sim-bots:run                     # balance bots, prints a season report
./gradlew :tools:sim-bots:run --args="world solo --seeds 1 --years 1"   # world runner: scenarios/*.json
                                                  # CSVs to tools/sim-bots/build/sim/<scenario>/; --daily adds days.csv
                                                  # and prices.csv
                                                  # what-ifs: --set name=value (repeatable), --overrides file.json,
                                                  # --sweep name=from..to:step (writes sweep.csv, one row a value)
                                                  # back-solve: --solve tunable[.key] --for "check[: measure]"
                                                  # [--in from..to] (repeatable; writes solve.csv, changes no default)
                                                  # every world run also plays a storms-off twin (Bad luck, CTL-837)
                                                  # --findings: also plays each scenario with events off and board
                                                  # posting off and prints CTL-409's findings (idle stall rent, corn,
                                                  # events per kind and role, on/off per seed, trade per good;
                                                  # CTL-837: and with storms off: each role's storm cost against
                                                  # that twin, income by season, Bad luck at the same landfall days)
./gradlew :tools:sim-bots:run --args="payback"    # the stall display's payback for a vendor alone
./gradlew :tools:atlas:run --args="build --packs <dir> --our-art <png> --out <dir>"   # sprite atlas from the packs
                                                  # (out stays outside the repo; prints the manifest SHA-256 to pin)
./gradlew :tools:atlas:mapcheck                   # checks docs/design/maps against docs/design/maps/needs.json (CTL-911)
./gradlew :feature:world:desktopTest --tests '*MapNeedsTest*' -PwriteNeeds=true   # regenerates needs.json + NEEDS.md
./gradlew :composeApp:fetchAtlas -PCTL_ATLAS_DIR=<cutetownlife-assets clone>/atlas   # pinned atlas -> app resources
./gradlew :composeApp:run                         # desktop app
./gradlew :core:designsystem:run                  # design-system catalog window (Light and Dusk)
./gradlew :composeApp:linkDebugFrameworkIosSimulatorArm64 iosSimulatorArm64Test   # macOS only
./gradlew spotlessApply                           # format every .kt / .kts (ktlint)
./gradlew spotlessCheck                           # what CI runs
```

Toolchain (same pins as Shin): Kotlin 2.3.0, AGP 8.13.0 (stay on 8.x), Compose Multiplatform 1.10.3,
Gradle 8.14.3, JDK 17. All versions live in `gradle/libs.versions.toml`; never hardcode one in a module.
Formatting: Spotless + ktlint, rules in `.editorconfig` (120 columns, trailing commas kept).

## Module map

Done so far marked ✓; the rest arrive pass by pass (design doc, Build order).

```
build-logic/convention   ✓ cutetown.kmp.library | .kmp.compose | .kmp.feature
build-logic/release-kit  ✓ mobile-release-kit convention (one app-version, signing; secrets prefix CTL)
composeApp               ✓ Android app (CuteTownApplication starts Koin; CTL-872: no orientation lock, the activity handles
                           rotation / fold / resize itself via configChanges, OrientationTest), desktop main(), iOS
                           MainViewController (Info.plist: portrait and landscape); initKoin
                           once per process with a platform module (the SaveLocation); App(): CuteTownTheme + the
                           Navigation 3 back stack (TitleKey, SavesKey, CreateKey(slot), WorldKey(slot), SettingsKey(fromGame); every key in the saved-state
                           configuration; entering a world leaves only the title under it); autosave on ON_STOP and on
                           closing the desktop window. App(windowHeight) reads SettingsRepository (CTL-815): the theme's
                           scale (DeviceSettings.pixelScale: phones 2, Large text 3; desktop Auto = PixelScale.desktop or
                           the chosen x2..x4, never above the fit) and the world's leftHanded; desktop main() puts the
                           window in Fullscreen from the setting. appModule provides feature:world's WorldResources and feature:setup's SetupResources (Res.readBytes).
                           Resources: files/atlas/ (fetchAtlas, git-ignored) and files/maps/*.tmj, which
                           syncAppResources copies from docs/design/maps at build time (never edit the copies)
iosApp                   ✓ SwiftUI shell (KMP wizard template, as in Shin)
core/model               ✓ pure data: calendar (GameDate.weekday, derived: every season starts on a Monday; CTL-821:
                           Calendar.festivals, the doc's two named festivals a season, Festival(season, day, name, contest; CTL-867: Contest(kind
                           JUDGED | PLAYED, name, organiser, entries as ContestGood.One / .Every(category), fiesta),
                           Calendar.contestOn(date)),
                           never on a payday; Calendar.paydays 15 and 28, festivalOn(date), isPayday(date)) and
                           action clock, items, ids; FurnitureKind (CTL-854: sprite, footprint width x depth,
                           hasUse). Villagers (CTL-862): Villager(id, name, role, birthday: SeasonDay, present),
                           Villagers.ALL (the sprint 9 roster, 20; the original 7 first; CTL-897: 13 present; CTL-920: all 20 present, the Planting contest run by Joy; the six romance
                           candidates too, Villagers.ROMANCE: dante, ivy, paolo, celine, raf, mika; CTL-900: Villager.pronoun,
                           Pronoun SHE / HE with subject, objective, possessive), Calendar.birthdays /
                           birthdaysOn(season, day | date). No project deps   <- the center
core/common              ✓ AppFeatures flags and small utilities; Names (CTL-607): a character's and a village's
                           name, 1–16 letters and spaces, no word from a small blocked list
core/sim                 ✓ the game engine: reduce(state, PlayerAction) -> Outcome, SeededRandom (mulberry32), Pricing,
                           Tunables (every tunable number, carried and saved by GameState; Balance.DEFAULT = the doc's),
                           MoneyFlow ledger (every peso tagged, each kind a faucet, sink or transfer; day totals in
                           the NightSummary), netWorth (Design Review M3),
                           the night as NightStep in the canonical order (Design Review B3; hooks for later steps),
                           side jobs (Design Review M1): flat rate x wage index, 2 shifts a day, wages paid at night,
                           the stall market (Design Review B2): NPC vendors top each wave up to clamp(D - L, 25% D, D),
                           players show effective listings (1.5x yesterday's sales, 20..60), one demand multiplier,
                           the NPC household budget (Design Review E5): residents x spend per resident x wage index a
                           day, spent wave by wave, staples first, fewer units (cheapest first) when prices rise,
                           the town (Design Review M7): population, ratcheting size factor, prosperity, growth,
                           projects, wage index, late joiners with a join grant (Town.kt),
                           XP per unit (Design Review B5: per plot, animal fed, egg, unit sold, shift; back-solved; CTL-835: a rain
                           night pays automatedXpPercent (50) of WATER's XP per rain-watered growing plot, Farm.rainXp),
                           animal products (egg, chicken meat, pork) in the village demand: stall and wholesale,
                           wholesale spread 12% either side of the middle price, corn as animal feed (Design Review E4; CTL-801: 1 kg of corn
                           feeds like 2 kg, Tunables.livestock.cornFeedPermille 2,000 since CTL-881, whole kg of corn),
                           AI neighbors (CTL-313): real players flagged isNeighbor with a Difficulty, not counted
                           toward the size factor; GameState.newSolo (human + 4 neighbors) and newServer (neighbors
                           fill empty core roles),
                           economy events (Design Review E3, Events.kt): fuel hike, conflict overseas, drought, bumper
                           harvest, animal disease, each rolled per season at its own chance (Low halves, Off none), at
                           most one running, rolled from GameState.worldSeed and the season alone (CTL-517: the weather
                           never moves, nor do they when brains change), none in a player's
                           first season; the weather (rain, then storms) from GameState.worldSeed and the day alone
                           (weatherSeed, CTL-850), never the game's shared stream; festival booms on core:model's Calendar.festivals (CTL-821; EventNews.festival
                           names it) and New Year inflation from the calendar; announced in NightSummary.news;
                           paydays (15, 28) put the day's demand multiplier at Tunables.calendar.paydayDemandPercent
                           (130, CalendarTunables), multiplied with storm and festival and capped,
                           the early harvest (Design Review B8, Farm.kt): EarlyHarvest while a typhoon is announced,
                           60% of the yield, from earlyHarvestMinGrowth(): 50% grown, 25% while a super typhoon is
                           (superEarlyHarvestMinGrowthPercent, CTL-837); FarmerBrain, the field and stormAdvice read it,
                           things to spend on (Design Review E2, Upgrades.kt): watering can and hoe with condition
                           (worn below 50: +20% stamina; RepairTool 10% of the tier price), tier 2 tools (-25% stamina),
                           HOUSE_UPGRADE_1 (+10 max stamina, goods keep a day longer), HOUSE_UPGRADE_2 (CTL-828: +10
                           more, Tunables.house HouseTunables: upgrade2Price ₱80,000, upgrade2Stamina 10; refused
                           NeedsHouseUpgrade1 without upgrade 1; Player.houseLevel 0..2), land tax each season's last
                           night (landTaxPermille of the property value: house and its upgrades, tools; MoneyFlow.LAND_TAX),
                           the marketplace board (Design Review E4, Board.kt): PostOrder (sell or buy, 1..7 days) and
                           FillOrder; the board holds a sell order's goods (they age there) and a buy order's money
                           (Player.boardCash), a 3% fee at posting (MoneyFlow.BOARD_FEE, a sink), trades as the
                           transfers PLAYER_TO_PLAYER (in) and BOARD_PURCHASES (out); orders come down on their last night,
                           or earlier by CancelOrder (the poster only, fee kept); each fill logs a BoardTrade (CTL-989: order,
                           side, item, units, pesos, the other player, posted) on both players (Player.boardTradesToday),
                           which the night copies to PlayerNight.boardTrades and clears; a fill hands over only units that keep one more night
                           at the buyer, oldest of those first (CTL-853, keepingForFill: a sell order's goods age on the
                           board with no extra days, a buy order's at the fewer of filler's and poster's; more is
                           NotEnoughFresh; spoiling units stay and spoil where they are); an order's price lies in
                           boardMinPricePercent..boardMaxPricePercent (50..200) of the wholesale midpoint (CTL-410),
                           GiveUpStall / TakeStall (CTL-412): an errand at the village hall; no stall rent from the
                           night it is given up, listed goods back to the inventory; taken again for the nightly rent; a vendor that starts after the market closes works side jobs,
                           supply contracts (CTL-511, Contracts.kt): OfferContract (to a player or open; kg a night,
                           price, 7..28 nights, startsIn), AcceptContract (the buyer pays the 3% board fee; or a part of
                           ≥ contractMinPartKg (2) kg a night, its own contract, the rest left open, CTL-513), CancelContract
                           (before the first delivery day); deliveries in the night's CASH_FLOWS step as board trades
                           (CTL-848: only units that keep past that night at both ends, Inventory.keeping with the fewer
                           of their shelfExtraDays, oldest of those first; the rest stay and spoil with the seller), a
                           short one pays contractPenaltyPercent (20) of the missing value (MoneyFlow.CONTRACT_PENALTY, a
                           transfer), the buyer's shortfall becomes debt; at most maxContractsPerPlayer (3) a side,
                           passing out (Design Review M4, CTL-507): REST wakes with 70, HEALER with 90 for 1% of net
                           worth (₱100..₱1,500; what cash can't cover becomes debt); a new butcher starts with 2 adult
                           laying hens (livestock.butcherStartingHens, M11),
                           stall haggling (Design Review N2, CTL-604, Haggles.kt): each unit a stall sells is a haggler
                           at chancePercent (10), offering 85–95% of the tier price, rolled per unit from the world
                           seed, day, player and listing; TendStall(minutes) waits at the stall and the first haggler
                           becomes Player.haggle (at most 3 prompts a day), AnswerHaggle: Accept (offer, +1 regular),
                           Counter once at the midpoint (50% + 5% a Business level, ≤ 90%; else the shopper leaves),
                           Decline (leaves; −1 regular past 2 a day); the rest settle at night inside the tier band
                           (halfway to the neighbouring tiers) or at the tier price; 5 HAGGLE XP each. Its numbers are
                           one nested tunable, Tunables.haggling (HaggleTunables): Tunables' constructor has
                           Tunables.CONSTRUCTOR_SLOTS_LEFT (2, CTL-950) of the JVM's 255 slots left (a Long takes two;
                           TunablesSlotsTest measures it), so new groups of numbers come nested. The livestock numbers
                           are Tunables.livestock (LivestockTunables, CTL-609; save version 9 moved them); what-ifs
                           name a nested field or map entry dotted (`--set livestock.chickPrice=150`, `cropYieldKg.rice`),
                           eating (Design Review M4, CTL-606, Eating.kt): food is a catalog item with `stamina` (DISH,
                           Mel's five dishes); Eat(itemId) from the bag, OrderMeal(itemId, eatHere) at the eatery
                           (06:00–21:00, catalog price after inflation, MoneyFlow.MEALS, a sink); stamina only up to
                           max (StaminaFull refuses at max), the first 3 meals a day full value, later 25% rounded down
                           (Player.mealsToday, reset at night); numbers nested in Tunables.eating (EatingTunables),
                           first-season goals (CTL-607, Design Review M11, Goals.kt): Player.tally counts what a player
                           has done (kg harvested, stall sale days, units sold, eggs laid, animals butchered or sold
                           live, shifts, whole kg of fish into the bag; read by nothing else), FirstSeasonGoals.of(role)
                           gives 3 goals a role (the fisher's, CTL-708: 60 kg of fish, Fishing 3, ₱6,000),
                           goalProgress() measures them from the state; ClaimGoalGift (once, all met, first season):
                           a farmer a tier 2 tool it lacks, a fisher the tier 2 rod (ROD_2) it lacks, anyone else
                           ₱1,000 (MoneyFlow.GOAL_GIFT, a faucet). Only
                           humans claim it (the world screen, automatically); its numbers are Tunables.goals
                           (GoalTunables: byRole, giftPesos; CTL-609),
                           fishing (Design Review F1, CTL-701, Fishing.kt): Role.FISHER (GameState.newFisher: ₱3,000,
                           a bamboo rod = Tool.ROD in Player.tools, the license and the small bangka in Player.fishing,
                           FishingGear); Cast(spot, timing, bait): POND / RIVER (Fishing 2, the bangka) / COAST (the
                           FISHING_PIER town project, GameState.projects) / DEEP_SEA (Fishing 8, while DeepSeaTrip's 2
                           hours last, ₱300, MoneyFlow.FARES), each with hours and a catch table; bites at the rod
                           tier's chance (60/70/80) + 15 with bait (BuyBait at the cooperative); CastTiming.Score ≥ 90
                           lands silver or gold by Fishing level, Auto normal; the fisher's perk +5 on rare rows; every
                           roll from the cast's own stream (world seed, day, player, castsToday), never the game's.
                           Fish kg are whole in the bag; part kilos wait in the creel and round half up at night.
                           Crab traps (Fishing 5, BuyTrap ₱400, at most 4, SetTrap, CollectTraps the next morning;
                           rolled in OVERNIGHT_JOBS). Upgrade.ROD_2 (₱800); XpAction CAST (1) and CATCH (13). Fish are
                           in the village demand, and households buy them after the staples (budget ₱600 a resident);
                           numbers in Tunables.fishing (FishingTunables); every catch's grams (a trap's crab too) are
                           fishKgPercent (110, back-solved for Roles even per day, CTL-802; was 400 per active hour) of the rolled grams,
                           mining (Design Reviews F2, M12, M13, CTL-703, Mining.kt; numbers in Tunables.mining,
                           MiningTunables; Player.mining, MiningGear): BuyQuarryPass (₱1,000, PERMITS), GoToQuarry /
                           LeaveQuarry (jeep 40 min ₱25 FARES, or walk 60 min) once the QUARRY_ROAD project is built
                           (sim-bots: a scenario's quarryOpensDay); MineNode (10 open-quarry nodes a day, 5 min / 8
                           stamina, 3–6 kg stone, gravel or clay); EnterCave(floor 1 or an elevator floor, every 5th
                           reached), MineRock, DescendLadder, LeaveCave: caveFloor(player, n) is rolled from the world
                           seed, day, player and floor (8–12 rocks, M13's bands, 15% ladder a rock), +1 stamina a
                           swing per 10 floors, closed on typhoon days; cave-ins (caveInBasisPoints: 0.5% + 0.1% per
                           10 floors, ×1.5 Rainy / Typhoon, ÷2 hard hat) set MiningGear.warning (the lamp: before the
                           swing), and only StepBack, ShoreUp (a support beam: the floor safe today) or KeepSwinging go
                           through; only KeepSwinging injures, with danger REAL (MiningDanger; MILD default, OFF):
                           carried out at 20 stamina, up to 30% of the trip's finds dropped, no mining until a day of
                           rest (wakes at half stamina) or TreatInjury (the healer's fee); a 20 kg carry a trip (+10
                           backpack), the rest to quarry storage (CollectQuarryStorage, DeliverQuarryStorage ₱20 per
                           50 kg); SellToHardware / SellToJunkshop (the wholesale formula at normal stock,
                           MoneyFlow.SHOP_SALES), SellToFund (stone ₱5, gravel ₱4 a kg out of GameState.villageFund,
                           MoneyFlow.FUND_SALES; the fund takes in each night's FUND_INCOME: rent, taxes, permits, board
                           fees), Smelt (4 ore + 1 kg coal + ₱30 → a bar the next morning, MoneyFlow.SMELTING),
                           BuyBackpack (CTL-804, Hardware Store, Tunables.mining.backpackPrice ₱800, +10 kg carry);
                           BuyMiningGear (support beam, hard hat, lamp); XpAction.MINE (8) a swing; own streams only;
                           every find (node or rock) is mineKgPercent (2,150, back-solved, CTL-704; re-solved CTL-838, CTL-839) of the units rolled,
                           a rock from floor 11 down deepFindPercent (38, CTL-839; findPercent(floor)) of that again,
                           the deep cave (CTL-962): floors 40 (bands from 21: iron, silver, gold ore, amethyst, jade; from 31:
                           silver, gold ore, jade, ruby, shell and fern fossil; MiningTunables.wholeFinds, the fossils, always
                           1 unit, never scaled), floor 40 the bottom (DeepestFloor); gold ore smelts to a gold bar; the
                           junkshop buys gold ore, jade and the fossils at its 60%; none traded; the miner brain stays above
                           brainMaxFloor (20, a what-if lever),
                           every mined good has a buyer (CTL-803): clay at the Hardware Store; silver ore, quartz and
                           amethyst at the junkshop at junkshopPricePercent (60) of the wholesale formula (coal only smelts),
                           SetCaveDanger(danger) (CTL-817): the world's Tunables.mining.danger, no clock or stamina, humans
                           only (HumansOnly), refused while any player is in the cave (DangerLocked); saved with the tunables,
                           the cooperative (Cooperative.kt): Deposit / Withdraw / TakeLoan (one loan, 28 nightly
                           payments; a short one is debt and −1 credit, Loan.missedAny); a loan paid off with no miss
                           raises the credit score by loanRepaidCreditBonus (1, up to 10; CTL-812),
                           crop insurance (CTL-843, Insurance.kt; Tunables.insurance, InsuranceTunables): BuyCropInsurance
                           at the bank window in the cooperative's hours on a season's days 1..buyByDay (3), premiumPerPlot
                           by the season's storm risk (Rainy ₱180, Typhoon ₱700; auto-PO on #239) × the plots leased,
                           inflated (MoneyFlow.INSURANCE_PREMIUM, a sink); one a season (AlreadyInsured, TooLateToInsure,
                           NothingToInsure, NoStormRisk: no premium for the season, no debt); Player.insuredSeason (the season's
                           first day); on landfall an insured player's lost kg per crop become Player.insuranceClaim, paid
                           that same night first in CASH_FLOWS: payoutPercent (50) of kg × wholesale middle
                           (MoneyFlow.INSURANCE_PAYOUT, a faucet; PlayerNight.insurancePayout),
                           SaveCodec (GameState <-> versioned JSON, migrations; version 10: fishing, older worlds keep
                           their markets; version 11: mining; version 12: the fisher's goals, the fish tally at 0;
                           version 13: GameState.yesterdayMiddles, CTL-819: each wholesale good's middle
                           (wholesaleMiddle: the board midpoint as the market opens) kept each night before the restock,
                           for the Village Daily's "vs yesterday"; older saves start empty; version 14: CTL-821, the
                           saved festivalDays dropped, the festivals are code; version 15:
                           CTL-839, older mining tunables get deepFindPercent 100, their deep floors as they were; version 16: CTL-843,
                           insurance tunables at their defaults, nobody insured; version 17: CTL-825,
                           yesterdayMiddles became GameState.middleHistory, each good's middle as the market opened on the
                           last 7 days, today's last, written at the end of each night (middleHistory(id),
                           yesterdayMiddle(id)); older saves start from yesterday's; version 18: CTL-828, house
                           tunables at their defaults, nobody has upgrade 2; version 19: CTL-854, furniture tunables at
                           their defaults, each player the starter bed and chest of its house level; version 20: CTL-858,
                           Player.inbox and noticesReadUpTo, empty for older saves; version 21: CTL-862, no friendships,
                           reputation 0, friendship tunables at their defaults; version 22: CTL-881, a saved cornFeedPermille of
                           1,400 (the old default) becomes 2,000, any other value stays; version 23: CTL-865, no requests, request tunables at
                           their defaults; version 24: CTL-880, no Today's goals (rolled before the first action), daily
                           tunables at their defaults; version 25: CTL-867, no contest entries or ribbons, contest
                           tunables at their defaults; version 26: CTL-886, cooking tunables at their defaults; version 27: CTL-888,
                           empty storage, storage tunables at their defaults; version 28: CTL-889, nobody Refreshed,
                           festivalFood tunables at their defaults; version 29: CTL-891, saved requests are BRINGs with no
                           place, fix tunables at their defaults; version 30: CTL-894, no heart events seen or played,
                           relationship tunables at their defaults; version 31: CTL-899, nobody dating, the dating
                           numbers at their defaults; version 32: CTL-901, nobody engaged, no bands ordered, the ring
                           numbers at their defaults; version 33: CTL-902, nobody married, no wedding day set, the
                           wedding numbers at their defaults; version 34: CTL-905, no chores asked, no Player.morning, choreHour 6;
                           version 35: CTL-907, no pet, no stray offered or answered, pet numbers at their defaults; version 36: CTL-915, no children, nobody expecting, family numbers at their defaults; version 37: CTL-918, children with no school skills, never taught, no chores, the school numbers at their defaults; version 38: CTL-924, the sweet rice cake's and the seafood platter's recipes join the saved cooking recipes, any saved recipe of that id kept; version 39: CTL-926, festival stall tunables at their defaults, none rented; version 40: CTL-928, jewelerPercent 150, the gold bar and the ruby join a saved junkshopBuys / junkshopReducedGoods; version 41: CTL-930, the whole roast pig's recipe joins the saved cooking recipes, any saved recipe of that id kept; version 42: CTL-932, no project running, the government tunables at their defaults, built projects kept by name; version 43: CTL-934, an empty Fund book opening at the fund as loaded; version 44: CTL-936, the starting offices to the save's year's end, nobody filed or in office, the government's election numbers at their defaults; version 45: CTL-938, rates 100, nothing pending, no proposal, nothing skipped, the council numbers at their defaults; version 46: CTL-941, nobody a reporter, no stories, each player's harvestMark at its harvest tally, news tunables at their defaults; version 47: CTL-944, an empty book and no sets complete for every player, collection tunables at their defaults; version 48: CTL-947, fiesta budget 0, Carmen Treasurer, no recall or askers, no election kept, the new government numbers at their defaults; version 49: CTL-949, no plaques; version 50: CTL-950, empty albums, no frames, photo tunables at their defaults; version 51: CTL-951, no photo entries, no hall or reader photo, nothing sent to the Daily, the new photo numbers at their defaults; version 52: CTL-956, drama tunables at their defaults (DRAMA, NORMAL), nobody sick, no door lock; version 53: CTL-957, no FINDs, the drama's lost-thing numbers at their defaults; version 54: CTL-958, no skims or scandals, no caught officials, nobody under a scandal, a receipt on every saved Fund book entry, the scandal numbers at their defaults; version 55: CTL-962, saved mining tunables get floors 40, the bands from 21 and 31 appended, the junkshop's deep goods and gold ore's smelt (saved values of the same key kept), brainMaxFloor 20; version 56: CTL-965, fire tunables at their defaults, nobody scorched, no extinguisher, cookedOn none; version 57: CTL-967, nobody in a post, no post shifts or pay due, nobody on duty, the post numbers at their defaults; version 58: CTL-969, the crafting recipes and the festival stalls' crafted pools at their defaults; version 59: CTL-971, no child has a future or moved out, ownLifeReputation and letterPesos at their defaults; version 60: CTL-973, generation 1, no elders, lastChildNumber 0, the three retire numbers at their defaults; version 61: CTL-978, no device ids, looks or pronouns, no host, no bans, maxPlayers 8; version 62: CTL-979, nobody away; version 63: CTL-980, no helpers, no away nights, no last listing, helper tunables at their defaults; version 64: CTL-989, no board trades today; version 65: CTL-994, everyone a Newcomer, town tunables at their defaults; version 66: CTL-995, a Village since day 1 at the NORMAL pace, no legacy project, town tunables at their defaults; version 67: CTL-997, the legacy rows join the saved projects and projectOrder (saved rows kept), no legacy donors; version 68: CTL-998, no fair entries, never won, the fair's town numbers at their defaults; version 69: CTL-1000, the routes at their defaults; version 70: CTL-1001, nobody owns a vehicle, the vehicle numbers at their defaults; version 71: CTL-1002, a saved vehicle moves into Player.vehicles (its riding flag to Player.riding), the saved bicycle numbers become the table's bicycle row; version 72: CTL-1003, nobody licensed or tested, the license numbers at their defaults; version 73: CTL-1004, nobody leasing or with a lease ended, fuelHikePercent 130, the motorcycle's and the tricycle's rows join a saved vehicle table (saved rows kept); version 74: CTL-1005, nothing broken, the breakdown, mechanic and storm numbers at their defaults; version 75: CTL-1008, nobody franchised, an empty terminal, the transport numbers at their defaults; version 76: CTL-1010, nothing on order, no license professional, the multicab's and the jeepney's rows join a saved vehicle table (saved rows kept, Village, not professional), the professional test's numbers at their defaults; version 77: CTL-1011, no route franchise, no trips today, the jeepney numbers at their defaults; version 78: CTL-1012, no hired drivers, the driver numbers at their defaults; version 79: CTL-1013, no lease offers, spares or tricycles leased out, no vehicle or lease with an owner, the boundary and fleet numbers at their defaults; version 80: CTL-1014, no hauls, the haul numbers at their defaults; version 81: CTL-1017, nobody enrolled, nothing built, the trades numbers at their defaults, the workbench's price joins a saved furniture.prices (saved prices kept); version 82: CTL-1018, the repair numbers at their defaults (saved requests keep their kinds); version 83: CTL-1021, saved requests have no fromPlayer; version 84: CTL-1022, the saved table's KARITON and BICYCLE rows rainSlowed (saved values kept), rainSlowPercent 150; version 85: CTL-1023, the photo XP numbers at their defaults, nobody's photoXpToday, saved XP kept; version 86: CTL-1024, the City projects join the saved projects and projectOrder (saved rows kept), pains tunables at their defaults (on), nothing running; version 87: CTL-1025, no franchise cap, no traffic since, trafficCapNights 7; version 88: CTL-1026, an empty minedKg ring, no clean-up turns or cleanUntil, no quarry quota, nothing mined today; version 89: CTL-1028, carmen (ANIMAL) and rudy (STALL) join a saved fairVillagers (saved entries kept), the score numbers at their defaults, no animal fedYesterday; version 90: CTL-1030, upkeep tunables at their defaults, nothing closed; version 91: CTL-1032, the barber shop's starts join a saved townJobStarts (saved rows kept), policeTheftPercent and firefighterFirePercent at their defaults; version 92: CTL-1034, the Health and Tech unlock numbers at their defaults)
                           joining a server world (CTL-978, D-1002, Join.kt): Player.deviceId (null offline and for AI
                           neighbours; GameState.playerFor(deviceId)), Player.look (creator layer ids) and Player.pronoun;
                           world actions (act applies them first, no acting player, nothing counted): JoinWorld(deviceId,
                           name, role, look, pronoun?) -> a human with the role's starter kit (starterPlayer, Neighbors.kt),
                           the next free p<N>, joinedDay today, on day 1 no grant, later the join grant (join); joinRefusal:
                           Banned, AlreadyJoined, WorldFull(maxPlayers: humans only), InvalidName; an AI neighbour of the
                           same role stays. SetHost(deviceId, maxPlayers = DEFAULT_MAX_PLAYERS 8; PHONE_HOST_MAX_PLAYERS 4)
                           -> GameState.hostDeviceId / maxPlayers. Ban / Unban(deviceId) by the host's player (isHost),
                           asleep or awake, no clock: banRefusal NotHost, CantBanHost, AlreadyBanned; unbanRefusal NotHost,
                           NotBanned; GameState.banned; a banned player's things stay. Kicks are the server's
                           the shared day (CTL-979, D-1003, Away.kt): Player.away = AwaySince(day) (null: here); world actions
                           SetAway(deviceId, away) (true keeps the first day, false clears; NoSuchDevice) and TimeUp(deviceId)
                           (the host's timer: to bed at the player's own clock, never passing out, through a wake choice or a
                           cave-in warning; NoSuchDevice, Asleep). nightDue: every player asleep or away and a human here
                           (or no humans); nightIfDue tucks an away player still up in at their clock (usual wake rules),
                           then endDay; Sleep, passing out, TimeUp and SetAway(true) check it. Every human away: no night.
                           dayWaitsFor(state): humans neither asleep nor away. Offline unchanged (nobody ever away)
                           helpers while away (CTL-980, D-1003, Helpers.kt; Tunables.helpers, HelperTunables: farmhandPesos 120,
                           animalKeeperPesos 100, stallKeeperPesos 150 a night (inflated), stallKeeperCutPercent 5, stallKeeperSalesPercent
                           70, maxAwayDays 7; the constructor's last slot, CONSTRUCTOR_SLOTS_LEFT 0): HireHelpers(farmhand, animalKeeper,
                           stallKeeper) (humans only, no clock; all false clears) -> Player.helpers. Player.lastListed (LastListed: the day
                           and each good's last tier, written by StockStall). AI_AND_HELPERS (helpersAtWork), away players only: past
                           maxAwayDays away nights the player is on hold (helpers cleared, notice HELPERS_STOPPED "7 days"; PRODUCTION skips
                           them: no growth, feed, eggs or hunger); else the wages first (MoneyFlow.HELPER_WAGES, a sink) or, short of cash,
                           they stop (HELPERS_STOPPED, the day) and do nothing; the stall keeper lists lastListed at its tiers up to the
                           display room from the bag then storage (all day; not when suspended, closed by a super typhoon or blocked), the
                           farmhand harvests Ready plots (NORMAL, drought share, regrowth) into storage (the bag without a chest or slot) and
                           waters every growing plot, the animal keeper feeds hungry animals from the feed stock (eggs come in at
                           PRODUCTION). StallSales: a kept stall (stallKept) sells stallKeeperSalesPercent of its units (rounded down) and
                           never haggles; after STALL_SALES its cut (stallKeeperCuts, half up). PlayerNight.helpers (HelperNight: awayDay,
                           watered, harvested, fed, eggs, listed, wages, stopped, onHold); Player.awayNights keeps each away night (at most
                           maxAwayDays + 1); SetAway(false) returns them as Outcome.awayNights and clears them. No XP, tally, book or tool
                           wear for helpers' work. Brains never hire; offline nobody is away, so nothing runs
                           heart events (CTL-894, HeartEvents.kt; Tunables.relationships, RelationshipTunables:
                           heartEventHearts 2/4/6/8/10, heartEventMinutes 30, heartEventPoints 20, goodReplyPoints 30):
                           HeartEvents.BY_VILLAGER (fixed data, all twenty villagers (CTL-897 added the six romance candidates, CTL-920 the last seven; their words CTL-923): HeartEvent(villager, hearts,
                           beats 2, better = each beat's better reply index)); Friendship.heartEventsSeen (thresholds);
                           Tunables.heartEventDue(player, villager): the lowest threshold ≤ hearts not seen, with an event,
                           else null (hearts never wait). Action.PlayHeartEvent(villager, replies): NotHere, NoHeartEventDue,
                           HeartEventToday (Player.heartEventOn, one a day), InvalidReplies(beats), TooLate; 30 min, no
                           stamina, 20 + 30 a better reply (capped), the threshold seen; Outcome.heartEvent
                           (HeartEventResult). Brains never play one
                           dating (CTL-899, Dating.kt; Tunables.relationships: askOutHearts 8, courtingGiftPercent 150,
                           datePoints 80, dateMinutes 120, dateStartHour 18, dateEndHour 21, dinnerPesos 190, braceletPesos
                           250, braceletThreadPesos 60, braceletMinutes 10, braceletMiningLevel 2): catalog JEWELRY
                           (friendship_bracelet ₱250, keeps forever, not in the village demand, so never traded);
                           BuyBracelet (forge hours, an errand, braceletPrice after inflation) and MakeBracelet (Mining 2,
                           1 quartz + braceletThreadPrice, 10 min; SkillTooLow, NotEnoughGoods), both MoneyFlow.JEWELRY (a
                           sink and a want). reactionTo: JEWELRY loved by Villagers.ROMANCE, liked by the rest. GiveGift of
                           jewelry by a human to a candidate at ≥ askOutHearts, not yet the partner, asks out
                           (GiftResult.askedOut; Player.partner = Partner(villager, since, lastDate)); a kind no is the
                           refusal DatingSomeoneElse(villager, playerDates: the player's partner, or null when another
                           player dates them): nothing taken, no gift used. Jewelry to the partner: courting
                           (GiftResult.courting, × courtingGiftPercent). GoOnDate(villager, DatePlace RIVERSIDE_SUNSET /
                           EATERY_DINNER (dinnerPrice, MoneyFlow.MEALS, mealsToday + 1, the eatery's hours) /
                           PLAZA_STROLL, replies): NotDating, DateToday (Partner.lastDate), TooEarlyForDate,
                           TooLateForDate (starts before dateEndHour), NotFree (ROMANCE_POST_UNTIL, held to feature:world's
                           schedules by SchedulesTest), EateryClosed, NotEnoughCash, InvalidReplies; 120 min, no stamina,
                           datePoints + goodReplyPoints a reply matching dateBetter(seed, day, player, villager, place) (its
                           own stream), capped; Outcome.date (DateResult). Brains never date
                           rings and the proposal (CTL-901, Rings.kt; Tunables.relationships: proposeHearts 10, simpleRingPesos
                           3,000, fineRingPesos 6,000, ringMiningLevel 5, ringMakePesos 300, ringMakeMinutes 30, bandsMakePesos
                           200, bandsOrderPesos 2,500): catalog JEWELRY simple_ring, fine_ring, wedding_bands (the pair one
                           item; keep forever, never traded); at the forge, MoneyFlow.JEWELRY, prices after inflation:
                           BuyRing(RingTier SIMPLE | FINE) (an errand), MakeRing (Mining 5, 1 silver bar + 1 amethyst +
                           ringMakePrice) and MakeBands (Mining 5, 2 silver bars + bandsMakePrice), 30 min ending by the
                           forge's closing, no stamina; OrderBands (anyone, bandsOrderPrice now, Player.bandsOrder = the day,
                           the bands in the bag the next morning in OVERNIGHT_JOBS; BandsOrdered while one waits). Refusals
                           BlacksmithClosed, SkillTooLow, NotEnoughGoods, NotEnoughCash. GiveGift of a ring to the partner at
                           ≥ proposeHearts hearts before the gift, not yet engaged, proposes (isProposing; always yes): the
                           ring taken, courting points, Player.engaged = Engagement(villager, ring, since),
                           GiftResult.proposed; a ring elsewhere is jewelry (ask out or a gift). BreakUp (NoPartner):
                           partner and engagement cleared, friendship kept, the ring not returned, no clock. Brains never
                           buy rings or propose
                           the wedding (CTL-902, Wedding.kt; Tunables.relationships: weddingLeadDays 7, weddingStartHour 10,
                           weddingEndHour 12, weddingMinutes 120, simple / fine WeddingReputation 10 / 20 and WeddingGuests
                           12 / 24, fineWeddingDemandPercent 115, weddingMissedDays 3): SetWeddingDay(day, WeddingPlace PLAZA |
                           VILLAGE_HALL) while engaged, no clock, again to move it: NotEngaged, TooSoon(earliest: today + 7),
                           FestivalDay (Calendar.festivalOn), BirthdayDay (the partner's), DayTaken (another player's wedding;
                           one a world a day), NeedBands (wedding_bands in the bag); Engagement.day / .place; weddings(),
                           weddingToday(id), weddingDayRefusal. HoldWedding(place) on the day: NotWeddingDay, NotHere(place),
                           TooEarlyForWedding before 10:00, TooLateForWedding from 12:00, NeedBands; 120 min, no stamina, the
                           bands taken, Player.spouse = Spouse(villager, since, ring, movedIn), partner and engagement cleared,
                           reputation by the ring, Friendship.married; Outcome.wedding (WeddingResult: villager, ring, guests,
                           reputation). A fine ring's day (set for today or held today, fineWeddingToday) multiplies the
                           demand by 115 (demandMultiplierPercent, capped). INCIDENTS moves a wedding missed today to the
                           first allowed day ≥ 3 on (notice WEDDING_MOVED: villager, day); WEATHER_QUEUE writes
                           WEDDING_TOMORROW (villager, place) for its eve; OVERNIGHT_JOBS moves the spouse in the night after
                           (movedIn, a PLANT in the furniture box, PlayerNight.spouseMovedIn; the bed shared). A married
                           player asks nobody out, and nobody asks their spouse out (DatingSomeoneElse); jewelry to the spouse
                           is a gift. Brains never marry
                           married life (CTL-905, Chore.kt; Tunables.relationships.choreHour 6, choreTime): SetChore(chore
                           WATER_CROPS | FEED_ANIMALS, everyDay) for a moved-in spouse, no clock (choreRefusal: NotMarried,
                           NotMovedIn, NoCropsToWater with no plot planted, NoAnimals); Spouse.chore / choreEveryDay /
                           choreDoneOn (one a day). The morning step after the rain (endDay's withChoresDone): water every
                           growing plot not watered (the can wears per plot) or feed each hungry animal while the feed
                           stock covers it (corn untouched); no stamina, clock or XP; a just-today chore clears after;
                           Player.morning = MorningSummary(date, chore: ChoreResult(chore, done, short)), null on a morning
                           without one. Asked before 06:00 on a day without one done, it runs at once as today's; from
                           06:00, tomorrow. Separate (NotMarried): spouse cleared, friendship kept (married false), nothing
                           charged, the plant stays in the box. Brains never ask chores
                           the pet (CTL-907, Pets.kt; Tunables.pets, PetTunables: treatPesos 40, careMinutes 5, findChancePercent
                           10, neglectDays 7, strayDay 3, petBedPesos 300): catalog pet_treat (PET_FOOD ₱40, keeps 30 days, not
                           in the village demand); FurnitureKind.PET_BED (1 x 1, hasUse, our art `Furniture/Pet bed`), priced by
                           petBedPesos through Tunables.furnitureBasePrice (not in furniture.prices). Player.pet = Pet(kind CAT |
                           DOG, name, caredOn, lastCaredOn, atPilar); newSolo(pet: PetChoice, petName) and core:data's NewGame
                           give the human one (Names rules, else PetKind.defaultName Mochi / Bantay) with a pet bed in the box.
                           The stray: the morning step after the chores (withPetMornings) offers a human with no pet, none
                           offered and none answered Player.strayOffer (strayKind: its own stream, world seed and player) from
                           their strayDay-th play day (joinedDay counts 1; a migrated save's the next morning); AdoptStray(name)
                           (NoStray, BadPetName) -> the pet with a bed, DeclineStray: strayAnswered, no other. BuyPetTreat(amount)
                           at the cooperative's hours, an errand, inflated, MoneyFlow.PETS (a sink). CarePet(itemId, quality):
                           1 pet treat, fish, chicken meat or pork (isPetFood), oldest of that quality; careMinutes, no stamina;
                           careRefusal NoPet, PetAway, CaredToday, NotFood, NotInBag (TooLate from spend). The morning after a
                           care day petFind (world seed, day, player) at findChancePercent: a dog 1 of DOG_FINDS (quartz, copper
                           ore, amethyst), a cat 1 kg tilapia, into the bag and MorningSummary.petFind. INCIDENTS: neglectDays
                           nights without care (the day's from lastCaredOn) -> atPilar and notice PET_AT_PILAR (name).
                           BringPetHome (Pilar present, PetNotAway, a pet treat; counts as care, careMinutes). Brains never keep
                           pets; sim-bots' actors are humans, so each is offered the stray and leaves it waiting
                           children (CTL-915, Family.kt; Tunables.family, FamilyTunables: babyDays 14, adoptDays 7, adoptionFeePesos
                           500, maxChildren 3, childTalkPoints 20, childBedPesos 1,200): Player.family = Family(children: List<Child>,
                           expecting: Expecting(kind BABY | ADOPT, arrivesOn: day)); Child(id "child-N", name, pronoun, birthday = the
                           arrival day, adopted, ageAtArrival 0 or 1); ageYears / stage(today) FamilyStage BABY, CHILD, TEEN, YOUNG_ADULT
                           (a year is 112 days; an adopted child is CHILD on arrival), isBirthday, renamable. StartFamily(kind): refusals
                           in order NotMarried, NotMovedIn, AlreadyExpecting, FamilyFull, NeedBiggerHouse (children >= houseLevel + 1),
                           NotEnoughCash (ADOPT: inflated fee, MoneyFlow.FAMILY, a sink, paid once now); startFamilyRefusal for the screen;
                           no clock or stamina. The night before arrivesOn (OVERNIGHT_JOBS, withArrival) the child joins: pronoun then a
                           name from core:model's FamilyNames (6 + 6, not one of the player's children's) from its own stream (world seed,
                           arrival day, player); PlayerNight.childArrived (id); a baby brings FurnitureKind.CRIB (2 x 1, never sold) on the
                           first spot that passes placementRefusal (row by row from the top-left) else the box (PlayerNight.cribBoxed).
                           RenameChild(id, name): NoSuchChild, InvalidName(problem), TooOldToRename from the first birthday at home.
                           Talk / GiveGift take a child's id (checked before villagers; friendship kept under it): talk gives
                           childTalkPoints once a day; gifts by VillagerTastes.CHILD (loves halo-halo and bibingka, likes SNACK and DISH,
                           dislikes MINED; childReactionTo), TooYoung for a BABY, the child's birthday doubles, never courting.
                           FurnitureKind.CHILD_BED (1 x 2, childBedPesos via furnitureBasePrice, no use); the night writes NoticeKind
                           NEEDS_BED (args: child id, name) from VILLAGE_HALL the morning a child turns CHILD or an adopted one arrives
                           while placed child's beds < children past BABY; no penalty. Separate keeps the children. Brains never start
                           a family or buy a child's bed
                           school and teaching (CTL-918, School.kt; FamilyTunables: schoolFeePesos 300, schoolStartHour 8, schoolEndHour
                           15, schoolXp 10, teachXp 15, teachMinutes 15): isSchoolDay(date) Monday to Friday, never Calendar.festivalOn;
                           Child.inSchool (CHILD or TEEN), Child.atSchool(date, clock, t) 08:00 up to 15:00 (Talk, GiveGift and Teach
                           refuse AtSchool(id, until)); schoolSubject(date, player): Mon FARMING, Tue FISHING, Wed BUSINESS, Thu COOKING,
                           Fri one of SCHOOL_SUBJECTS from its own stream (world seed, day, player); the night after a school day
                           (OVERNIGHT_JOBS, withSchoolDay) each pupil gains schoolXp in it (Child.skills XP, Child.level by levelFor).
                           schoolFee(player): inflated schoolFeePesos a pupil, on a season's first night in CASH_FLOWS (MoneyFlow.SCHOOL_FEE,
                           a sink; what cash can't cover becomes debt). Teach(childId, skill), teachRefusal: NoSuchChild, NotSchoolAge,
                           AtSchool, TaughtToday (Child.taughtOn), NothingToTeach (the player has 0 XP in it); TooLate from spend; 15 min, no
                           stamina, +teachXp, and it is the day's talk (talkedWithChild: childTalkPoints unless talked today). The teen's
                           chore: SetChore(chore, everyDay, childId) (setTeenChore; teenChoreRefusal NoSuchChild, NotATeen, NoCropsToWater,
                           NoAnimals; no spouse needed); Child.chore / choreEveryDay / choreDoneOn; the morning step runs the spouse's,
                           then each TEEN's: half (rounded up) of the plots not watered or animals not fed that are left; ChoreResult.childId
                           (null = the spouse), MorningSummary.teenChores and .chores. Brains never teach or have children
                           the young adult's choice (CTL-971, Family.kt; FamilyTunables: ownLifeReputation 2, letterPesos 300):
                           Child.future (Future HELPER | OWN_LIFE, null until chosen), Child.movedOutOn (the first morning away;
                           movedOut), Family.atHome. ChooseFuture(childId, future), chooseFutureRefusal: NoSuchChild, NotYoungAdult,
                           AlreadyChosen; no clock, stamina or money; no deadline. A HELPER (isHelper: YOUNG_ADULT, not moved out)
                           takes SetChore(childId) as a teen does and does all that is left, after the spouse's and the teens'; no
                           pay or XP. OWN_LIFE: OVERNIGHT_JOBS (withMovedOut) sets movedOutOn = tomorrow, clears the chore,
                           population +1 each (never past max(population, villageCeiling)), reputation +2, notice MOVED_OUT (child
                           id, name) from NoticeFrom.FAMILY; a moved-out child refuses Talk / GiveGift / Teach / SetChore with
                           MovedOut(id), pays no school fee and frees their bed (childrenNeedingBeds). A season's last night in
                           CASH_FLOWS (withLetters, before the loan) each moved-out child sends letterPesos() inflated
                           (MoneyFlow.FAMILY_GIFT, a faucet, debt first), notice FAMILY_LETTER (child id, name, pesos).
                           startFamilyRefusal's FamilyFull / NeedBiggerHouse count Family.atHome. feature:world words the two
                           notices by pronoun since CTL-972 (core:ui's Notice.text() is the fallback). Brains never choose
                           the next generation (CTL-973, Family.kt; FamilyTunables: inheritPercent 25, retireFriendshipPercent 50,
                           retireReputationPercent 50): Retire(childId), retireRefusal: NoSuchChild, MovedOut, NotYoungAdult, InOffice
                           (Player.office, a seat or the Treasurer's), RecallOpen (any recall running); no clock, stamina or money. The
                           same player id plays on: name = the child's, Player.generation + 1 (1 to start); everything owned kept; each
                           skill's XP = the child's + 25% of the parent's, rounded down; friendships keep 50% of points, met and seen
                           (heart events, talks, gifts, married reset; the child's own entry dropped); reputation 50%; reporter null
                           (filed stories still pay); partner, engaged, bandsOrder, spouse cleared; Player.elders = Elders(name,
                           spouseVillagerId?, since). Siblings stay as they are; Family.lastChildNumber keeps the numbers given, so
                           nextChildId() never repeats one. Brains never retire
                           cooking (CTL-886, Cooking.kt; Tunables.cooking, CookingTunables: 30 min and 5 stamina a batch,
                           xpPerPortion 10 (XpAction.COOK, Skill COOKING; Tunables.xpFor), goldStaminaPercent 120, recipes
                           id -> Recipe(dish, ingredients as Ingredient(anyOf, units), portions, level): fried egg rice,
                           vegetable stew, grilled fish (any of tilapia / milkfish / round scad), chicken soup, braised
                           pork (catalog DISH ₱420, +40)): Action.Cook(recipe, batches) at a placed KITCHEN_COUNTER (the
                           screen sends it there; NoKitchen with it in the box), cookRefusal: UnknownRecipe,
                           InvalidQuantity, NoKitchen, RecipeLocked(level), MissingIngredients, TooTired, TooLate; each
                           batch takes its ingredients oldest first (nextOfAnyOf for an any-of line) and makes a fresh
                           batch of the lowest quality among them; Eat(itemId, quality?) eats the oldest of that quality,
                           a GOLD dish restores goldStaminaPercent (foodStamina), the meal cap unchanged. Brains never cook
                           the chest holds things (CTL-888, Storage.kt; Tunables.storage, StorageTunables: slotsPerChest 24):
                           Player.storage, one Inventory for the house shared by every placed chest (storageSlots =
                           chestsPlaced × 24; a slot is one item at one quality, storageSlotsUsed); StoreItems / TakeItems
                           (itemId, quality, amount; oldest first, the batches keep their days; no clock or stamina);
                           storeRefusal / takeRefusal: InvalidQuantity, CantStore (tools, cantStore), NoChest, NotInBag,
                           StorageFull (a new slot past the slots; more of a slot in use always fits), NotInStorage;
                           StoreFurniture refuses a chest while the others couldn't hold storage's slots (StorageInUse);
                           stored goods age and spoil in the AGEING step as in the bag (shelfExtraDays, counted in
                           PlayerNight.spoiled) and count in net worth. Brains never store
                           festival food carts (CTL-889, D-904, FestivalFood.kt; Tunables.festivalFood,
                           FestivalFoodTunables: 12:00 to 21:00, boostPercent 10, boostMinutes 180, menu snack -> ₱, festivalOnly
                           puto bumbong -> "Christmas Festival"): catalog SNACK (halo-halo ₱60 +12, bibingka ₱50 +10, pork
                           barbecue ₱80 +15, puto bumbong ₱60 +12; keep 1 day); foodCartsToday (a festival, economy events on,
                           no typhoon or super typhoon landed), snackMenu() (prices after inflation); BuySnack(itemId, amount),
                           an errand ending by closes, MoneyFlow.MEALS: NoFestivalToday, CartClosed, NotOnMenu, InvalidQuantity,
                           NotEnoughCash. Eat of a snack is a meal and sets Player.boost = Boost(REFRESHED, clock + 180, ≤ 02:00;
                           another restarts it; cleared each morning); while refreshed() spend takes boostedStamina: 10% less,
                           rounded down, never below 1 (0 stays 0), after the worn-tool rule (cookRefusal and a played contest's
                           TooTired read it too). VillagerTastes.DEFAULT_LIKES: every villager likes a SNACK unless they love or
                           dislike it. Brains never buy snacks
                           festival contests (CTL-867, D-901, D-902, Contests.kt; Tunables.contest, ContestTunables: 12:00
                           to 18:00, prizes ₱800 / 400 / 200, × fiestaPrizePercent 200 at the Fiesta, reputation 3 / 2 / 1,
                           judged 10 min, played 60 min and 10 stamina, Auto 60, played ≤ 104, neighbours 35..85, judged =
                           quality points GOLD 60 / SILVER 40 / NORMAL 20 + max(0, 16 − 2 × days old) + care 10):
                           EnterContest(itemId, quality) for a judged contest (the freshest unit of that quality leaves the
                           bag; judgedScore(player, item, quality) previews it) or EnterContest(score = n) for a played one
                           (null = Auto; playedScore clamps); NoContestToday, ContestCancelled (a typhoon or super typhoon
                           landed), ContestClosed, AlreadyEntered, NotAnEntry, NotInBag, TooTired; GameState.contestEntries
                           (today's). The night's CONTESTS step (before CASH_FLOWS) judges it only when a human entered
                           (brains never do, so sim-bots worlds never hold one): every AI neighbour enters with a score from
                           the world seed, day and player, at closes; ranked by score, ties to the earlier entry; top three
                           get reputation and a Ribbon (Player.ribbons), human entrants friendship.contest points with the
                           organiser; prizes out of GameState.villageFund in CASH_FLOWS (what it holds, best place first;
                           MoneyFlow.CONTEST_PRIZE, a transfer); NightSummary.contest (ContestResult: ranking, top,
                           placeOf); notice CONTEST_RESULTS from VILLAGE_HALL to every human
                           friendship (CTL-862, Friendship.kt; Tunables.friendship, FriendshipTunables: pointsPerHeart
                           100, maxPoints 1,000, talk 20, loved 80 / liked 45 / neutral 20 / disliked -100, birthdayPercent
                           200 on positive gifts only, request 100, contest 100): VillagerTastes (loves / likes / dislikes as
                           Taste.Item, .Category or GoldCrop, Mel's), reactionTo(villager, itemId, quality) -> GiftReaction
                           (loved, then disliked, then liked, else neutral); Player.friendship (villager id -> Friendship:
                           points, met, talkedOn, giftedOn, seen item -> reaction) and Player.reputation (0 up; nothing
                           raises it yet); Action.Talk (present villagers only, NotHere; the day's first talk gives points),
                           Action.GiveGift(villager, item, quality) (one unit of that quality, oldest first; AlreadyGifted
                           once a villager a day, CantGive tools, NotInBag; Outcome.gift: GiftResult with the reaction,
                           points change and hearts before and after, birthday); no clock, stamina or rolls; the night
                           writes BIRTHDAY_TOMORROW (villager id) from VILLAGE_HALL for met villagers, arriving on the eve
                           requests (CTL-865, D-903, Requests.kt; Tunables.requests, RequestTunables: 1–3 a morning,
                           +2 the morning after a landfall, ≤ 6 on the board, ≤ 3 taken a player, count 3–10, pay 150%
                           of the wholesale middle rounded half up to ₱10, due in 1–5 days, 10 XP): GameState.requests
                           (Request(id, kind BRING, requester (a present villager), itemId, count, pay, postedOn, dueDay,
                           takenBy?)), rolled after the night (withRequestsRolled, at the opening middles) from the world
                           seed and the day only (requestSeed), only in a world with a human (sim-bots' actors are
                           humans: requests are posted there too, but no brain takes one, so the play is unchanged);
                           TakeRequest (RequestGone, AlreadyTaken, TooManyRequests), DropRequest (no penalty),
                           FinishRequest (NotYourRequest, NeedItems: the count from the bag, any quality, oldest first;
                           pay MoneyFlow.REQUEST_PAY, a faucet, debt first; +friendship.request points with the requester,
                           reputation +1, xp in the core skill via gainBonusXp, so +25%); no clock or stamina; the night's
                           INCIDENTS step drops requests whose dueDay is tonight, a taken one writing REQUEST_EXPIRED
                           (requester, item) from VILLAGE_HALL; no hearts lost, nothing charged.
                           Fix requests (CTL-891): RequestKind.FIX with Request.place, a core:model FixSpots id
                           (plaza-fence pilar, market-roof rudy, bridge-rail joel, hall-window teddy, farm-fence carmen;
                           itemId "", count 0), Request.storm; rolled before the BRINGs from their own salt inside
                           requestSeed: fixAfterLandfallMin..Max (2..3) the morning after a typhoon or super typhoon
                           landed, else one at fixChancePercent (15); one a spot; ₱300..600 in ₱10, due 2..4 days;
                           maxOpen / maxTaken count both kinds. FinishRequest(id, spot) at the spot: fixRefusal NotHere
                           (place), TooTired, TooLate; fixMinutes 60, fixStamina 15 (spend: may pass out after), the
                           BRING's pay, points and reputation, fixXp 20 Labor (gainBonusXp). REQUEST_EXPIRED args
                           (requester, "", place). feature:world shows them since CTL-892
                           Today's goals (CTL-880, DailyGoals.kt; Tunables.daily, DailyGoalTunables: perDay 3, pesos 100,
                           xp 15 core, villagerPoints 10 with fromVillager pilar, bonusPesos 250, pool kind -> (target,
                           reward)): Player.daily (DailyGoals(day, goals, bonusClaimed)); each morning after the requests
                           (withDailyGoalsRolled) and before a human's first action if missing (act), perDay kinds that
                           fit (dailyGoalFits: water needs plots, target ≤ plots; sell to a villager a stall (a haggle
                           answered with a sale); fish a rod and license; mining the road and pass; feed animals; a request
                           one on the board; talk 2, gift, shift, meal always), from the world seed, player and day only;
                           never for AI neighbors. dailyGoalsOf(id) = today's, rolled if not yet kept. Accepted actions
                           count (countDaily, in act); ClaimDailyGoal(index) pays once (NoSuchDailyGoal, DailyGoalNotDone,
                           DailyGoalClaimed): MoneyFlow.DAILY_GOAL (a faucet), core XP, or Pilar's points; the last claim
                           the bonus too. Only the world screen claims (brains never), so sim worlds play the same
                           village notices (CTL-858, Notices.kt; Night.kt writes them): Player.inbox (Notice(day, from,
                           kind, args), day = the morning they arrive; the newest MAX_NOTICES_KEPT 50 kept), NoticeFrom
                           (VILLAGE_HALL, COOPERATIVE), NoticeKind (STORM_WARNING, FESTIVAL_TOMORROW, LAND_TAX_DUE on day
                           27's night, CONTRACT_DELIVERED / _SHORT, ORDER_ENDED (not a cancel), LOAN_MISSED,
                           INSURANCE_PAID, REQUEST_EXPIRED (CTL-865); args documented per kind), Action.ReadNotices(from) sets
                           Player.noticesReadUpTo[from] to today, unreadNotices(from?); no rolls, no clock
                           furniture (CTL-854, D-805, Furniture.kt; prices in Tunables.furniture, FurnitureTunables):
                           Player.furniture (Furnishings: the box, kind -> count, and the placed pieces, Placement(kind,
                           tileX, tileY, flipped) = the footprint's top-left tile, in the room of its houseLevel);
                           HouseRooms (RoomGrid a house level: house-1 8 x 7, house-2 11 x 8, house-3 14 x 9; floor,
                           door, the starter bed and chest; HouseRoomsTest holds them to docs/design/maps and the
                           footprints to interior-v1.json); BuyFurniture (Hardware Store hours and errand,
                           MoneyFlow.FURNITURE, a sink and a want, out of operating income; the bed isn't sold),
                           PlaceFurniture / MoveFurniture / StoreFurniture (no clock); placementRefusal(room, placed,
                           piece, moving): NotOnFloor, SpotTaken, KeepDoorPath, KeepBedPath, KeepUsePath(kind) (a 4-way
                           path from the door's front tile to a tile beside the bed, every chest and the kitchen counter,
                           FurnitureKind.hasUse; CTL-871), the Decorate screen's green and red; NeedYourBed / NeedYourChest; a house upgrade's night (OVERNIGHT_JOBS) moves the
                           pieces into the bigger room by tile, the rest to the box (PlayerNight.furnitureBoxed); bought
                           furniture counts in net worth like an upgrade
                           the pantry (CTL-924, Pantry.kt; DECISIONS 2026-12-09): catalog PANTRY coconut_milk (₱30 a can, keeps 5)
                           and sugar (₱20 a kg, keeps 60), pantryGoods / isPantry, not in the village demand (never traded),
                           stored and given (neutral unless a taste says otherwise); BuyPantry(itemId, amount) at the
                           cooperative's hours, an errand, pantryPrice after inflation, MoneyFlow.PANTRY (a sink); pantryRefusal:
                           NotOnMenu (not a pantry good), InvalidQuantity, CooperativeClosed, NotEnoughCash. Dishes sweet_rice_cake
                           (₱120, +20, keeps 3) = 1 kg rice + 1 coconut milk + 1 kg sugar -> 4, Cooking 4, and seafood_platter
                           (₱900, +50, keeps 1) = 1 kg each squid, crab, round scad -> 2, Cooking 6 (CookingTunables.PANTRY_RECIPES,
                           in DEFAULT_RECIPES). Tastes: Pilar and Rosa love the sweet rice cake (Pilar's rice and Rosa's bibingka
                           stand-ins became likes), Tomas dislikes it, every other villager likes it (VillagerTastes.DEFAULT_LIKES,
                           the "festival favorite"). Brains never cook or buy pantry goods
                           festival stalls (CTL-926, D-904, FestivalStalls.kt; Tunables.festivalStalls, FestivalStallTunables: slots
                           4, rentPesos 150, buyerPercent 170, poolPercent 30, ownGoodsPercent 170, ownGoods festival name -> item ids
                           or category names, roastPigPool 2 / roastPigFiestaPool 4): on foodCartsToday() in the carts' hours;
                           GameState.festivalStalls (FestivalStall(slot, playerId, listings)), cleared each night. RentFestivalStall(slot):
                           festivalStallRefusal NoFestivalToday, StallClosed, NoSuchSlot, SlotTaken, AlreadyRented (one a player a day),
                           NotEnoughCash; an errand, festivalStallRent() inflated, MoneyFlow.FESTIVAL_STALL_RENT (a transfer, in
                           FUND_INCOME). StockFestivalStall(itemId, quantity, tier) as stockStall, no display limit (NoFestivalStall,
                           StallClosed, NotSellable: festivalSellable = the village demand's goods and whole_roast_pig); UnstockFestivalStall
                           (itemId) back to the bag, no clock. The night's CASH_FLOWS first (festivalStallsSettled): each good's
                           festivalPool (day demand × the day's multiplier × 30% × 1.7, × 1.7 for isFestivalOwnGood; the roast pig fixed)
                           split by stock (rounded down, the remainder to the earliest stocked) at the stall market's price of the day ×
                           tier (the pig at its catalog price), stall tax; StallSale.festival, PlayerNight.festivalSales, TOWN_BUYERS and
                           SALES_TAX; unsold home with their days. The player's own stall and the market are untouched. Brains never rent
                           the traveling jeweler (CTL-928, D-904, D-1104; Jeweler.kt): catalog MINED gold_bar (₱2,200) and ruby (₱900),
                           nothing mines them yet, never traded (not in the village demand), the junkshop buys both at its 60%
                           (junkshopBuys, junkshopReducedGoods); jewelerStockToday() = foodCartsToday(); JEWELER_GOODS (bracelet, simple
                           and fine ring, wedding bands, gold bar, ruby), jewelerPrice = FestivalStallTunables.jewelerPercent (150) of the
                           catalog price, rounded, after inflation; jewelerMenu(). BuyFromJeweler(itemId, amount), jewelerRefusal:
                           NoFestivalToday, JewelerClosed (the carts' hours, cartOpen), NotOnMenu, InvalidQuantity, NotEnoughCash; an errand,
                           MoneyFlow.JEWELRY. Its rings and bands are Ramon's items (ask out, propose, wed). Tastes: Ramon loves the gold
                           bar (silver bar a like), Celine and Ivy love the ruby, DEFAULT_LIKES has both (a child still dislikes MINED).
                           Brains never buy from it
                           jewelry crafting (CTL-969, D-1104, Crafting.kt; RelationshipTunables.crafted: item id -> CraftSpec(ingredients,
                           pesos, minutes, miningLevel)): catalog JEWELRY copper_ring ₱600 (1 copper bar + 1 quartz + ₱50, Mining 3),
                           silver_necklace ₱1,800 (2 silver bars + ₱100, Mining 5), jade_charm ₱1,800 (1 jade + 1 silver bar + ₱150,
                           Mining 6), ruby_ring ₱4,500 (1 ruby + 1 gold bar + ₱200, Mining 6, 45 min; others 30) = CRAFTED_JEWELRY, keep
                           forever, never traded, not proposal rings. CraftJewelry(itemId) at the forge, one piece a call, craftRefusal:
                           NotOnMenu, BlacksmithClosed, SkillTooLow, NotEnoughGoods (oldest first), NotEnoughCash, TooLate (ends by the
                           forge's closing); craftPrice inflated, MoneyFlow.JEWELRY, no stamina, XpAction.MINE × 2. Festival stalls sell
                           them (festivalSellable) from fixed pools like the roast pig (FestivalStallTunables.craftedPool 2, craftedFiestaPool
                           4) at catalog price × tier. Tastes: a villager's own love now wins over the jewelry rule (Pilar and Mika the jade
                           charm, Ramon, Celine and Ivy the ruby ring, Rosa the silver necklace), DEFAULT_LIKES has the four, a child is
                           neutral to them. Brains never craft
                           the whole roast pig (CTL-930, DECISIONS 2026-12-09): catalog whole_roast_pig (ItemCategory.ROAST, new; PIECE,
                           ₱6,000, keeps 1 day, no stamina: Eat refuses NotFood; not in the village demand, so never traded; a
                           festival stall sells it from its fixed pool, 2 a festival, 4 at the Village Fiesta, at the catalog price ×
                           tier). Recipe (CookingTunables.ROAST_RECIPES) 12 kg pork -> 1, Cooking 8; Recipe's optional maxBatches 1
                           (more is InvalidQuantity), minutes 240 and stamina 20 (minutesOf / staminaOf; null: the cooking tunables'
                           30 and 5). Tastes: Ben and Mel love it, DEFAULT_LIKES has it. Brains never roast one
                           town projects (CTL-932, Projects.kt; Tunables.government, GovernmentTunables: projects TownProject ->
                           ProjectSpec(costPesos, size, buildDays), projectOrder, fundReservePesos 3,000, aiChiefBuilds true,
                           donationReputationPesos 1,000): TownProject is the Village list in the AI Chief's order (QUARRY_ROAD "Road
                           repair" ₱15,000 MEDIUM 7, WAITING_SHED 15,000 SMALL 5, FISHING_PIER 40,000 MEDIUM 10, BASKETBALL_COURT
                           15,000 SMALL 5, COVERED_MARKET 40,000 MEDIUM 10, HEALTH_CENTER and PUBLIC_SCHOOL 100,000 BIG 14), costs
                           inflated (projectCost). GameState.townProject: ProjectRun(project, funded, donors, startedOn, buildingFrom,
                           doneOn = buildingFrom + buildDays − 1). The night's last step TOWN_PROJECT: the fund takes in FUND_INCOME
                           (moved there from the morning, the same pesos), then projectOvernight: a project whose doneOn is tonight is
                           built (build + completeProject, NightSummary.projectFinished, notice PROJECT_FINISHED); else none running
                           and aiChiefBuilds: the next unbuilt of projectOrder starts (PROJECT_STARTED); a funding one takes the fund
                           above the reserve up to the cost (never back); cost met: buildingFrom = tomorrow (PROJECT_FUNDED: project,
                           doneOn). MoneyFlow.PROJECT_FUNDING (a transfer; no player carries it until CTL-934's Fund book).
                           Donate(pesos): donateRefusal NoProject, ProjectFullyFunded, InvalidQuantity, NotEnoughCash; at most what is
                           missing (projectMissing), MoneyFlow.DONATION (a sink and a want); DonateGoods(itemId, kg): NotDonatable (stone
                           and gravel only), then the same with NotEnoughGoods, valued at fundPricePerKg, no more kg than covers what is
                           missing; both no clock or stamina; reputation +1 per 1,000 of the donor's running total to the project.
                           projectProgress() (funded, cost, percent, buildingDaysLeft, donors by amount), projectsNext(). Brains never
                           donate; sim-bots worlds have the AI Chief off unless a scenario's overrides turn it on
                           the Fund book (CTL-934, D-1402, FundBook.kt): GameState.fundBook = FundBook(thisSeason, lastSeason, entries):
                           FundSeason(firstDay, opening, lines: FundLine -> pesos; totalIn, totalOut, closing); FundLine In RENT, PERMITS,
                           SALES_TAX, LAND_TAX, BOARD_FEES, FESTIVAL_STALL_RENT (FUND_INCOME_LINES, totals only), DONATIONS; Out
                           STONE_AND_GRAVEL, CONTEST_PRIZES, PROJECTS, HONORARIA (CTL-936); the Out lines and donations keep FundEntry(day,
                           line, pesos, who: player id or FundBook.VILLAGE, project?), the newest MAX_ENTRIES 50. Every change to
                           villageFund goes through fundMoved(line, pesos, who, project?); a donation is in on DONATIONS and out on
                           PROJECTS by the donor (donationBooked: the fund unchanged). The night that turns the season rolls the book
                           (rolled: this season to last, the new one opens at its closing). FundBookRunTest (core:ai): 30 solo days,
                           the book's closing equals villageFund every night
                           offices and elections (CTL-936, D-1401, Elections.kt; GovernmentTunables: councilSeats 3, startingChief
                           rosa, startingCouncil ben / iris / dante, hallOpens 08:00, hallCloses 17:00, daysToRun 30, filingCloseDay 14,
                           pollsOpen 06:00, pollsClose 18:00, voteNoise 10, promiseBonus 10, aiChiefScore 40, aiCouncilScore 20,
                           chiefHonorariumPesos 700, councilorHonorariumPesos 400): GameState.offices = Offices(chief, council: Holder
                           (Holder.Villager(id) | Holder.Player(id)), termEnds = the year's last day, candidates: Candidacy(playerId,
                           Seat CHIEF | COUNCILOR, promise?, filedOn), ballots: Ballot); Player.office = Office(seat, termEnds).
                           FileForOffice(seat, promise) (fileRefusal: NotHere("village-hall") at the quarry, HallClosed, TooNew(daysInVillage,
                           today counted), FilingClosed after filingCloses() (Cool 14), AlreadyFiled, NotAProject (built or unknown)),
                           WithdrawCandidacy (NotFiled, FilingClosed), CastVote(chief?, council) (voteRefusal: HumansOnly, NotHere,
                           NotVotingDay (votingToday(): the term's last day with a player filed), PollsClosed, AlreadyVoted,
                           NotACandidate (off ballotFor(seat) or twice), TooManyVotes); all free, no clock or stamina. ballotFor(seat): the
                           race's AI incumbents (kept while fewer players filed than 1 + councilSeats, or fewer run in the race than its
                           seats), then the filed players. The night's ELECTION step (after CONTESTS) on the term's last day: election()
                           (null with nobody filed): each present villager rolls 0..voteNoise per candidate from its own stream (world seed,
                           year, villager; voteRoll) on the score (reputation + promiseBonus when the promise is built; Rosa 40, AI
                           councilors 20), a Chief and councilSeats councilors; human ballots one vote each; ties to the incumbent, then
                           the earlier filing; NightSummary.election (ElectionResult: RaceResult a seat, CandidateVotes with percent of
                           the voters), notice ELECTION_RESULTS to every human. YEAR_END (withNewTerm): the winners seated (an unwon seat
                           back to its starting villager), else the incumbents stay; termEnds + 112; Player.office follows. Sunday nights
                           in CASH_FLOWS (honorariaPaid, after the contest prizes): out of the fund, the Chief first, to player holders only
                           (MoneyFlow.HONORARIUM, a transfer; FundLine.HONORARIA). A player Chief has no desk powers yet (the AI order
                           still picks projects). Brains never file or vote
                           the Chief's desk and the council (CTL-938, D-1402, Council.kt; GovernmentTunables: rateStepPercent 10,
                           rateMinPercent 80, rateMaxPercent 120, aiYesProsperity 40, aiRaiseBelowFund 5,000, rateReputationPerStep 1):
                           Rate STALL_RENT, PLOT_RENT, SALES_TAX, LAND_TAX, PERMITS (livestock permit, renewal, quarry pass);
                           GameState.rates (percent of the default, 100 each), pendingRates; rated(rate, pesos) half up, then inflation as
                           before (stallRentNow, plotRentNow, quarryPassPrice, Tunables.salesTax(income, ratePercent), landTax: bit-identical
                           at 100); rateNow / rateNext / rateSeasonEstimate(rate, percent) -> RateEstimate(pesos, payers). ProposeChange(Change.Rate
                           | Change.NextProject) by the player Chief (proposeRefusal: NotChief, NotHere, HallClosed, ProposalOpen, OutOfRange,
                           NotAProject); GameState.proposal (Proposal: id, change, by, day, votes); CouncilVote(proposalId, yes) by a player
                           Councilor, any hour (councilVoteRefusal: HumansOnly, NotCouncilor, NoSuchProposal, AlreadyVoted). NightStep.COUNCIL
                           after ELECTION (councilVoteClosed): AI councilors by mood, unvoted players abstain, a tie passes; a passed rate is
                           pending until the next season's first night (applied in AI_AND_HELPERS, NightSummary.newRates), the player Chief's
                           reputation −1 a step up, +1 down; a passed project is chosenProject (starts when none runs), a rejected one
                           skippedOnce; NightSummary.councilVote (CouncilResult), notice COUNCIL_RESULT. An AI Chief with a player on the
                           council proposes its next project (voted the next night) instead of starting it. Brains never propose or vote
                           the reporter (CTL-941, D-1403, Reporter.kt; Tunables.news, NewsTunables: startCredibility 5, maxCredibility 10,
                           recordHarvestKg 60, tipChancePercent 15, maxLeads 5, leadDays 7, pageOnePesos 600, insidePesos 250,
                           credibilityBonusPercent 5 (≤ maxBonusPercent 50), boldPercent 120, boldWeakCredibility −2, storyXp 15; the
                           constructor's slots left 4): TakeReporterJob(villager = NORA) (takeReporterRefusal: HumansOnly, NotHere: not Nora
                           or not present, AlreadyReporter), QuitReporterJob (NotAReporter); Player.reporter = Reporter(credibility, leads,
                           storyToday, nextLead); Lead("lead-N", LeadKind PROJECT_STARTED | PROJECT_FINISHED | CONTEST_WINNER | RECORD_HARVEST |
                           WEDDING | TIP, subject, witness, day, expires = day + leadDays, evidence: Evidence WITNESS | LEDGER, done).
                           NightStep.NEWS after COUNCIL (newsWritten): expired leads dropped, a lead a reporter for tonight's judged
                           contest's winner (witness the organiser), each player's day harvest ≥ 60 kg (tally less Player.harvestMark, moved
                           each night; witness Pilar), each wedding held today (Pilar), and a TIP at 15% from its own stream (newsSeed: world
                           seed, day, player) about a present villager (subject and witness); project leads (witness Rosa) come from
                           TOWN_PROJECT (projectLeadsWritten), the night's last step; at most maxLeads open, oldest dropped. NoteEvidence(leadId,
                           evidence, villager?) (noteEvidenceRefusal: NotAReporter, NoSuchLead, WrongWitness, NotALedgerLead (LEDGER for project
                           leads only; the screen sends it from the Fund board), AlreadyNoted). FileStory(leadId, bold, villager = NORA)
                           (fileStoryRefusal: NotAReporter, NotHere, NoSuchLead, NotEnoughEvidence (1 piece), StoryToday): the lead done, a Story
                           (day = tomorrow, leadKind, subject, by, Page ONE when no other story runs tomorrow else INSIDE, bold, evidence,
                           pesos) in GameState.stories (the last 7 days). CASH_FLOWS (storiesPaid, after the honoraria): storyPay(page,
                           credibility, bold) = inflated base × min(100 + 5 × cred, 150)% × 120% if bold, half up, MoneyFlow.STORY_PAY (a
                           faucet), +15 Public Service XP; then credibility +1, or −2 for a bold story with one piece, in 0..10; notice
                           STORY_RUNS (lead kind, subject, page, pesos) from NoticeFrom.DAILY (the Village Daily, Nora). Brains never report
                           the collection book (CTL-944, D-1201, Collection.kt; Tunables.collection, CollectionTunables:
                           cropSeedDiscountPercent 5, fishRarePercent 5, minedFindPercent 110, dishStaminaPercent 110):
                           CollectionSet CROPS (catalog CROP, 7), FISH (catalog FISH, 7), MINED (the node and floor tables'
                           finds, 9: no bars, gold bar or ruby), DISHES (the default recipes' dishes, 8 with the roast pig;
                           no fruit shake); collectionEntries(set), collectionSetOf(id). Player.book (id -> BookEntry(
                           firstFoundOn, best, count)) and Player.setsComplete (set -> day), written only by bookFound from
                           Harvest / EarlyHarvest, a cast's or trap's landed fish (the creel's kg join count at night),
                           MineNode / MineRock finds (storage overflow too) and Cook; never a purchase, trade, gift or pet
                           find. Outcome.found (NewFind) and setsCompleted from act()'s before/after diff. Bonuses while the
                           player's set is complete: seedPrice(player, crop) 95% half up (plant), +5 on rare rows' weight
                           (pickCatch), mined finds × 1.1 rounded down (Mining's found), DISH and SNACK stamina × 1.1 rounded
                           down after the gold rule and before the meal cap (mealValue). collectionProgress(player, set),
                           bookEntry(player, id). Brains never read it; it records for them too
                           the fiesta budget, the Treasurer and recall (CTL-947, D-1402, Recall.kt, Council.kt; GovernmentTunables:
                           fiestaBudgetMaxPesos 5,000, fiestaBudgetStepPesos 500, fiestaDemandPercentPer500 1, startingTreasurer
                           carmen, treasurerMinReputation 5, treasurerSalaryPesos 300, recallAskers 3, recallDays 7): Change.FiestaBudget
                           (pesos) and Change.Treasurer(holder) through ProposeChange (BudgetOutOfRange: outside 0..max, off the step or
                           unchanged; SameTreasurer; NotEligible: not a present villager nor a player with reputation ≥ 5); AI
                           councilors vote a budget raise yes while the fund holds ≥ aiRaiseBelowFund (a cut yes below it), a Treasurer
                           always yes; a pass applies that night (GameState.fiestaBudget; Offices.treasurer, kept by withNewTerm).
                           WEATHER_QUEUE, with FESTIVAL_TOMORROW: fiestaPaid pays the budget, at most the fund above fundReservePesos
                           (FundLine.FIESTA by the Treasurer, MoneyFlow.FIESTA a sink no player carries; GameState.fiestaSpent,
                           NightSummary.fiestaPaid); that festival's demandMultiplierPercent multiplies fiestaDemandPercent() (100 + 1 a
                           ₱500 paid). FundEntry.approvedBy: the Treasurer's id on every money-out entry. honorariaPaid adds a player
                           Treasurer's salary after the councilors (FundLine.SALARIES, MoneyFlow.HONORARIUM). AskRecall (askRecallRefusal:
                           HumansOnly, NoPlayerChief, IsChief, NotHere, HallClosed, RecallOpen, AlreadyAsked; GameState.recallAskers) opens
                           GameState.recall = Recall(chief, opened, closesOn = +7, votes) at the third asker; RecallVote(keep)
                           (recallVoteRefusal: HumansOnly, NoRecall, IsChief, AlreadyVoted), anywhere. COUNCIL step: RECALL_OPEN (chief,
                           closesOn) the night it opened, recallClosed on closesOn: recall > keep passes, recallSuccessor (the top councilor
                           of GameState.lastElection still seated, else rosa) is Chief, their council seat to the election's next councilor
                           (else a starting one), Player.office follows; NightSummary.recall (RecallResult), RECALL_RESULT ("passed" |
                           "kept", chief, recall, keep, successor). COUNCIL_RESULT's kind "fiesta" (pesos) and "treasurer" (holder id).
                           withNewTerm keeps the election as lastElection and clears a recall. Brains never propose, ask or vote
                           the Hall of Fame (CTL-949, D-1201, HallOfFame.kt): enum Plaque GOLD_CROPS, GOLD_FISH, GOLD_DISHES, EVERY_FISH,
                           TERM_AS_CHIEF, FRIEND_OF_ALL, COMPLETE_MUSEUM, TYCOON, REGIONAL_FAIR (Plaque.comingLater: the last three, no
                           rule, never awarded); Player.plaques (Plaque -> the day earned, once, never taken back; no tunables). Rules,
                           met at the end of each night (plaquesEarned(termChief), inside TOWN_PROJECT, the last step): every entry of
                           CROPS / FISH / DISHES at best GOLD in Player.book; CollectionSet.FISH in setsComplete; 10 hearts (maxPoints /
                           pointsPerHeart) with every present villager; the player seated Chief when YEAR_END begins on the term's last
                           night (captured before withNewTerm; a recalled Chief never, a recall successor who sits to the end does).
                           NoticeKind.PLAQUE_EARNED (args: the Plaque name; from VILLAGE_HALL, to humans, one a plaque) and
                           PlayerNight.plaques (tonight's, for the morning card); GameState.plaqueHolders(plaque) -> (Player, day)
                           pairs, earliest day first then id. Brains ignore it; AI neighbours earn plaques too
                           ranks by net worth (CTL-994, Ranks.kt; GovernmentTunables.town = TownTunables, the sprint 25 numbers'
                           home: rankPesos NEWCOMER 0, KNOWN_AT_MARKET 50,000, ENTREPRENEUR 250,000, VILLAGE_TYCOON 1,000,000, never
                           inflated): Player.rank, the highest reached, never falls; ranksReached() in TOWN_PROJECT before
                           plaquesEarned; PlayerNight.rankUp (the highest when two are crossed), notice RANK_UP (rank name, pesos)
                           to humans; Plaque.TYCOON earned at VILLAGE_TYCOON. core:ui TownTexts.kt (Rank.title, rankUpLine);
                           feature:world's morning card withRankUp (the Tycoon's line replaces its plaque line) and People's
                           "You · Entrepreneur · Village Watch"
                           town levels (CTL-995, TownLevels.kt; TownTunables: townPopulation 300, townProjects QUARRY_ROAD / PUBLIC_SCHOOL /
                           HEALTH_CENTER, cityPopulation 1,000, cityLegacyProjects 3, growthPacePercent SLOW 50 / NORMAL 100 / FAST 150,
                           townJobStarts): TownLevel VILLAGE / TOWN / CITY, GameState.townLevel and townLevelSince (the first day at it);
                           townOvernight (SEASON_END, after the season's growth) runs townLevelReached: one level a night when
                           nextTownLevelMet, never down; NightSummary.townLevelUp, notice TOWN_LEVEL (level name) to humans.
                           ProjectSpec.legacy, legacyProjectsBuilt(). populationCeiling is the
                           level's (village / town / city ceiling) for growth, project jumps and moving-out children. GrowthPace on
                           GameState.growthPace multiplies the season's growth (half up); SetGrowthPace (HumansOnly, no clock),
                           core:data NewGame(growthPace). Job.RESTAURANT (11:00, 17:00) and Job.REPAIR_SHOP (08:00, 13:00): Job.townLevel
                           TOWN, WorkShift refuses JobNotOpen(level) below it, else a side job; startsOf reads townJobStarts, not
                           shiftStarts, so brains never work them. CTL-1032: Job.BARBER_SHOP (09:00, 14:00), TOWN, likewise
                           (core:ai TownJobsBrainTest); from Town incidentChances(townLevel) takes theft × TownTunables.policeTheftPercent
                           (50) and fire × firefighterFirePercent (50), rounded down after LOW's halving (a Watch patrol still stops thefts). core:ui TownTexts: TownLevel.title, chiefTitle(level) ("Mayor" from
                           Town), townLevelLine. sim-bots' world report: "Town level (report only)", the median first day at Town
                           legacy projects (CTL-997, D-1504; GovernmentTunables.LEGACY_PROJECTS, in DEFAULT_PROJECTS and the default
                           projectOrder after the village seven, cheapest first): TownProject CENTRAL_PARK ₱200,000, OWN_FESTIVAL 250,000,
                           FOUNDERS_STATUE 300,000, SPORTS_COURT 400,000, BEACH_RESORT 1,000,000, BIG, 14 days, legacy (isLegacy).
                           legacyOpen(): townLevel ≥ TOWN and year ≥ TownTunables.legacyFromYear (2); projectOpen(p) (a village one
                           always, a legacy one while open) gates projectsNext, nextToStart (the AI Chief), ProposeChange's and
                           FileForOffice's NotAProject. Each built one adds TownTunables.legacyDemandPercent (2) to the day's demand
                           (legacyDemandPercent(): 100 + 2 × built, null with none; in demandMultiplierPercent, capped).
                           GameState.legacyDonors (project -> ProjectDonor list, biggest first) written the night one is built
                           growing pains (CTL-1024, D-1504, GrowingPains.kt; TownTunables.pains, GrowingPainsTunables: enabled true,
                           risingCostsPercent 115, and CTL-1025's / CTL-1026's traffic, pollution and clean-up numbers): painsActive() =
                           CITY and enabled. SetGrowingPains(on): HumansOnly, on a server the host's player only (NotHost), no clock.
                           TownProject NEW_TERMINAL ₱150,000, WASTE_FACILITY 120,000, AFFORDABLE_HOUSING 200,000, BIG 14 days
                           (GovernmentTunables.CITY_PROJECTS, ProjectSpec.townLevel CITY: projectOpen only at City), last in the
                           default projectOrder. Rising costs (risingCosts(): painsActive and no affordable housing; risenCost):
                           stallRentNow, plotRentNow (after the rate) and the land tax's property value (before inflation) × 115%
                           half up. GameState.painsRunning (what ran after last night); TOWN_PROJECT's painsOvernight (after the
                           project) -> NightSummary.pains (PainsNight: risingCosts, traffic, polluted, started, ended; null when
                           nothing), notice GROWING_PAIN (GrowingPain.key "costs" | "traffic" | "pollution", "started" | "ended") to
                           humans; core:ui growingPainLine. Brains never switch them; sim-bots' World plays them off (World.painsIn)
                           traffic and the franchise cap (CTL-1025, GrowingPains.kt; GrowingPainsTunables trafficThreshold 4,
                           trafficPercent 125, franchiseCap 3, trafficCapNights 7): trafficCount() = tricycle and route franchises
                           held + players' motor vehicles (isMotor; at hand, fleet spares, leased from a player; not Raf's, not on
                           order); traffic() while painsActive, no NEW_TERMINAL, GameState.franchiseCap off and the count ≥ 4
                           (trafficWithoutCap ignores the cap). trafficMinutes(m) × 125% rounded up: rideMinutes() (TakeRide),
                           jeepneyTripMinutes() (DriveJeepneyTrip), haulTripMinutes(player) (a haul's delivery on a motor vehicle
                           not worn; GameState.deliverRefusal) and tripBy's motor quarry trips; walking, bicycles, karitons and worn
                           vehicles unchanged. GrowingPain.TRAFFIC in painsNow; GameState.trafficSince (the start night).
                           Change.CapFranchises(on) through ProposeChange (NoGrowingPains below a City with pains on,
                           CapUnchanged); AI councilors: on yes while traffic(), off yes while !trafficWithoutCap(); passed sets
                           franchiseCap at once (traffic ends that night); COUNCIL_RESULT kind "franchiseCap", "on" | "off". The AI
                           villager Chief with a player on the council proposes it (aiChiefCapProposal, in TOWN_PROJECT after
                           painsOvernight) once traffic ran trafficCapNights nights and no proposal is open. franchisesCapped(): cap on,
                           painsActive and franchises held (both kinds) ≥ 3 -> BuyFranchise / BuyRouteFranchise refused
                           FranchisesCapped(3)
                           pollution and the clean-up drive (CTL-1026, GrowingPains.kt; GrowingPainsTunables pollutionKg 2,000, pollutionDays
                           28, pollutionBitePercent 10, pollutionSickPercent 2, cleanUpJoins 5, cleanUpDays 28, cleanUpMinutes 60,
                           cleanUpStamina 10, cleanUpXp 20, cleanUpOpens 06:00 / cleanUpCloses 17:00, quarryQuotaKg 60,
                           pollutionLegacyProjects 2): MiningGear.minedGramsToday (every node / rock find, carried or stored; reset each
                           morning); GameState.minedKg, the last 28 days' kg mined by everyone (withMinedKgLogged in TOWN_PROJECT before
                           painsOvernight, half up). polluted(): painsActive, no WASTE_FACILITY, not cleanHolding (date.day < cleanUntil)
                           and minedKgTotal ≥ 2,000 or (no quarryQuota and ≥ 2 legacy projects built); GrowingPain.POLLUTION in painsNow.
                           While polluted: GameState.biteChancePercent(player, spot, bait) −10 points at POND / RIVER (pollutedWater) and
                           their rare rows weigh 0 in pickCatch; incidentChances(polluted) +2 to the cold (LOW halves, OFF none).
                           JoinCleanUp(place) (cleanUpRefusal: NotPolluted, NotHere("River") off CLEAN_UP_PLACE or at the quarry,
                           CleanedToday, CleanUpClosed(06:00, 17:00) unless the hour fits, TooTired): 60 min, 10 stamina, +20 Public
                           Service (gainBonusXp), +1 reputation; GameState.cleanUpJoins (CleanUpJoin(playerId, day), this season's
                           counted: cleanUpJoinsThisSeason); the 5th sets cleanUntil = today + 28 and clears them. Change.QuarryQuota(on)
                           through ProposeChange (NoGrowingPains, QuotaUnchanged); AI councilors on yes while polluted, off yes while it
                           wouldn't come back without it; passed sets GameState.quarryQuota; COUNCIL_RESULT kind "quarryQuota". While on
                           (and painsActive) MineNode / MineRock / KeepSwinging are refused QuotaReached(60) once minedGramsToday ≥ 60 kg
                           (the crossing find lands whole). Brains never join or propose; sim worlds play pains off
                           building upkeep and closures (CTL-1030, D-1504, Upkeep.kt; TownTunables.upkeep, UpkeepTunables: enabled
                           true, permillePerWeek 5, buildings PUBLIC_SCHOOL / HEALTH_CENTER / NEW_TERMINAL / WASTE_FACILITY /
                           AFFORDABLE_HOUSING): upkeepOf(p) = projectCost × 5 ‰ half up (₱500 school and health center, 750 terminal, 600
                           waste facility, 1,000 housing at no inflation); upkeepWeek() (UpkeepLine a built one, projectOrder), upkeepDue()
                           (open ones' weeks + closed ones' owed). Sunday nights in CASH_FLOWS after the honoraria and post pay (upkeepPaid):
                           each open one's week out of the Fund (FundLine.UPKEEP by FundBook.VILLAGE with the project; MoneyFlow.UPKEEP, a
                           sink no player carries; the reserve no shield); one the Fund can't cover pays nothing and closes
                           (GameState.closedBuildings: ClosedBuilding(since, owed = that week)), the next still tried; a closed one's
                           Sundays add to owed. TOWN_PROJECT after the day's FUND_INCOME, before the project (arrearsPaid): each closed
                           one the Fund covers is paid and reopens. NightSummary.closures (BuildingClosures closed / reopened, net: closed
                           and paid back the same night reads as paid), notices BUILDING_CLOSED (project, owed) / BUILDING_REOPENED
                           (project) to humans. buildingOpen(p) = built and (upkeep off or not closed), buildingClosed(p): a closed school
                           gives no school-day XP and no fee; a closed health center refuses WorkShift(HEALTH_DESK) BuildingClosed from
                           Town; risingCosts / traffic / polluted read buildingOpen. Levels never go down (projects stays built).
                           sim-bots' World plays upkeep off unless a scenario's overrides set a government.town.upkeep key (World.upkeepIn)
                           the regional fair (CTL-998, D-1504, Fair.kt; TownTunables: regionalFairDay 20 (of Cool), fairVillagerScore 50,
                           fairVillagers CROP pilar / DISH mel, fairAiScoreMin..Max 40..90, fairPrizePesos 2,000 (not inflated),
                           fairReputation 3, fairDemandPercent 5, fairDemandDays 112): FairCategory CROP | DISH (a catalog CROP / DISH),
                           FairVillage HOME, SAN_ISIDRO, MALAYA, BAGUMBAYAN. EnterRegionalFair(category, itemId, quality), fairEntryRefusal:
                           NotTown, NotHere("village-hall") at the quarry, HallClosed, FairClosed (outside Cool 1..19), NotAnEntry, NotInBag,
                           AlreadyEntered (one a category a player); the freshest unit leaves the bag, judgedScore (the contests'), no clock
                           or stamina; GameState.fairEntries. villageFairEntry(category): the best score, ties to the earlier entry.
                           aiFairScore(village, category) from its own stream (world seed, year, village, category). regionalFair() in
                           CONTESTS after the photo contest, on Cool 20 from Town: a FairCategoryResult a category (the village's entry or
                           the villager's at 50 against the three AI villages; a tie keeps the village ahead); a win pays fairPrizePesos into
                           the fund (FundLine.FAIR_PRIZE, In, by the entrant or FundBook.VILLAGE; MoneyFlow.FAIR_PRIZE, a faucet no player
                           carries), +3 reputation to a player entrant, whose Plaque.REGIONAL_FAIR (live) comes in plaquesEarned(termChief,
                           fairWinners); any win sets GameState.fairWonOn and fairDemandPercent() 105 on the 112 days after it (in
                           demandMultiplierPercent, capped). NightSummary.fair (FairResult), notice FAIR_RESULTS (four args a category:
                           category, the village's place, the winning FairVillage, the winning player id) to every human; entries clear on
                           the fair's night. core:ui TownTexts FairVillage.title, FairCategory.title and the notice's words. Brains never enter
                           the prize animal and best stall (CTL-1028, Fair.kt; TownTunables fairAnimalBase 30, fairHappinessPermille 600,
                           fairFedBonus 10, fairStallBase 30, fairRegularPoints 2, fairUnitsPerPoint 5, fairStallMax 100; fairVillagers
                           ANIMAL carmen, STALL rudy): FairCategory ANIMAL / STALL (itemCategory null: EnterRegionalFair of any item is
                           NotAnEntry). EnterRegionalFairAnimal(animalId) (fairAnimalRefusal: the desk's NotTown, NotHere, HallClosed,
                           FairClosed, then NoSuchAnimal, NotGrown, AlreadyEntered) scores animalFairScore: 30 + happiness (0..100) × 600 ÷
                           1,000 + 10 when Animal.fedYesterday (set by the night from fedToday) and fedToday; FairEntry.animalId / animalKind
                           (itemId ""), FairPlace.animalKind; the animal stays home, animalAtTheFair: Butcher / SellAnimal refused
                           AtTheFair(id) until the fair's night clears the entries. EnterRegionalFairStall (fairStallRefusal: the desk's,
                           NoStall, AlreadyEntered) scores stallFairScore: 30 + 2 a regular + units in Player.soldYesterday ÷ 5, ≤ 100.
                           Both no clock or stamina; ranking, prize, reputation, plaque, demand and FAIR_RESULTS (four args a category,
                           all four) as CTL-998. feature:world shows them since CTL-1029
                           the routes (CTL-1000, D-1501, Routes.kt; TownTunables.routes: Route -> RouteSpec(needs, minutes?, farePesos?,
                           mode JEEP | BOAT, laterUpdate, firstRide 06:00, lastRide 18:00, everyMinutes 60)): COAST (FISHING_PIER, 30 min,
                           ₱20), QUARRY (QUARRY_ROAD; null minutes and fare = MiningTunables.tripMinutes / tripFare), CITY (WAITING_SHED and
                           QUARRY_ROAD, 60 min, ₱30 each way), ISLAND (boat, 45 min, ₱50, a later update). routeOpen, routeMissing,
                           routeMinutes, routeFare (inflated); read only, no action (the quarry trip stays GoToQuarry)
                           the bicycle (CTL-1001, D-1502, Vehicles.kt; TownTunables.vehicles, VehicleTunables: bicyclePrice 1,200,
                           bicycleWearPerDay 2, bicycleQuarryMinutes 25, repairPercent 10, wornBelow 50, valuePercent 50, foot / bicycle
                           CrossMinutes 20 / 12, bicycleCargoKg 30, foot / bicycleTilesPerWalk 6 / 10): Player.vehicle = Vehicle(kind
                           VehicleKind.BICYCLE, condition, riddenOn, riding). BuyVehicle(kind) at the Hardware Store (buyVehicleRefusal:
                           HardwareStoreClosed, AlreadyOwnsVehicle (one a player), NotEnoughCash; inflated, MoneyFlow.VEHICLES a sink and a
                           want), RideVehicle(on) (NoVehicle; no clock; on marks riddenOn today), RepairVehicle (repairVehicleRefusal:
                           HardwareStoreClosed, NoVehicle, NotWorn; vehicleRepairPrice 10% inflated, MoneyFlow.REPAIRS, back to 100).
                           OVERNIGHT_JOBS (vehicleOvernight): a day ridden −2 condition (floor 0), riding cleared. GoToQuarry / LeaveQuarry
                           (walk, by = BICYCLE): free, 25 min (walkMinutes when worn, vehicleWorn), marks ridden. Net worth and the land
                           tax's property value count it at valuePercent of its price. Brains never buy one
                           the vehicle table (CTL-1002, D-1502): VehicleKind KARITON, BICYCLE, MOTORCYCLE, TRICYCLE; VehicleTunables.table
                           kind -> VehicleSpec(pricePesos, minutesAcross, cargoKg, fuelPesosPerDay, needsLicense, wearPerDay, quarryMinutes,
                           leasePesosPerDay?): kariton ₱600, 20 min, 60 kg, wear 1, quarry 60; bicycle ₱1,200, 12, 30 kg, wear 2, quarry 25;
                           a kind without a row is refused Rejection.NotSold (the motor rows come in CTL-1004). Player.vehicles (one of each
                           kind, AlreadyOwnsVehicle(kind)) and Player.riding: VehicleKind? (one at a time; Player.ridden / isRiding);
                           RideVehicle(kind?) (null gets off), RepairVehicle(kind). GoToQuarry(by = kind) sets MiningGear.tripCargoKg: the
                           trip carries max(carry + backpack, the row's cargoKg) (carryGrams), cleared on leaving, injury and the morning.
                           Net worth and the property value count every vehicle at valuePercent. feature:world's Vehicle tab shows the ridden
                           one, else the bicycle, else the first owned; speeds and the Walk cadence from the ridden row (CTL-1006 lists all)
                           rain (CTL-1022, Vehicles.kt): VehicleSpec.rainSlowed (kariton, bicycle), VehicleTunables.rainSlowPercent 150;
                           GameState.wetToday (rain or a storm, the HUD's wet rule); rainMinutes / crossMinutes / quarryTripMinutes:
                           a rain-slowed row's minutes × 150% rounded up on a wet day (bicycle quarry 25 → 38, across 12 → 18; kariton
                           60 → 90, 20 → 30); tripBy reads it; motor rows, walking and a worn vehicle (walking pace) unchanged. Hauls
                           keep the dry minutes. feature:world: tilesPerWalk / ridingSpeedFactor(wet), the chip "On the bicycle ·
                           rain, slower" (rainSlowsRide), the trip row's "· rain", the Vehicles tab's "Slower in the rain"
                           the driver's license test (CTL-1003, D-1502, License.kt; VehicleTunables licensePesos 300, licenseQuestions 5,
                           licensePassScore 4, licenseMinutes 15): LicenseQuiz.QUESTIONS, 10 QuizQuestion(id, answers 3, correct) (the
                           words are core:ui's licenseQuestion(id), CTL-1006); licenseQuestions(state, player): 5 of them from their own
                           stream (world seed, day, player), the same all day. TakeLicenseTest(answers) at the Village Hall in its hours
                           (licenseRefusal: NotHere("village-hall") at the quarry, HallClosed, AlreadyLicensed, TestedToday, NotEnoughCash;
                           then InvalidAnswers(5), TooLate): licensePrice() inflated (MoneyFlow.PERMITS, into the fund), 15 min, no
                           stamina, paid pass or fail; ≥ 4 right -> Player.license = License(sinceDay); Player.licenseTestedOn (one try a
                           day); Outcome.licenseTest (LicenseTestResult(score, passed); core:netplay's ActResult carries it). Brains never
                           take it
                           Town vehicles and the professional license (CTL-1010, D-1502; Vehicles.kt, License.kt): VehicleKind MULTICAB
                           (₱60,000, 6 min, 400 kg, fuel ₱50, needsLicense, wear 3, quarry 15) and JEEPNEY (₱120,000, 8 min, 300 kg, fuel
                           ₱80, wear 3, quarry 20, VehicleSpec.professional), VehicleSpec.townLevel TOWN for both (VILLAGE the rest;
                           VehicleTunables.TOWN_KINDS, orderedFromCity). BuyVehicle of one below its level is Rejection.NotTown; from Town
                           it is paid now (MoneyFlow.VEHICLES) and ordered from the City: Player.vehicleOrder = VehicleOrder(kind, day),
                           Rejection.VehicleOrdered(kind) for the same kind or another Town vehicle while it waits; OVERNIGHT_JOBS
                           (vehicleArrived, after the wear) puts it in Player.vehicles, PlayerNight.vehicleArrived, notice VEHICLE_ARRIVED
                           (kind; core:ui vehicleArrivedNotice). An order counts in net worth and the property value already.
                           TakeLicenseTest(answers, professional = true) (proLicenseRefusal: NotHere("village-hall"), HallClosed,
                           NeedsLicense(JEEPNEY) without the driver's license, NotTown, AlreadyLicensed, TestedToday (shared with the
                           driver's test), NotEnoughCash; InvalidAnswers(8)): proLicensePesos ₱800 inflated (PERMITS), 8 of
                           LicenseQuiz.PRO_QUESTIONS (pro-1..pro-12, words with CTL-1015) from their own stream (proLicenseQuestions),
                           pass at 7, 30 min, no stamina -> License.professional. Riding or a quarry trip by the jeepney without it is
                           NeedsLicense(JEEPNEY) (licenseRefusal). feature:world's shop lists only Village rows until CTL-1015. Brains
                           never order one
                           the jeepney route (CTL-1011, D-1503, Jeepney.kt; VehicleTunables.jeepney, JeepneyTunables: routeFranchisePesos
                           5,000, routeFranchiseSeasonPesos 500, jeepneyTripHours 6 / 9 / 12 / 15 / 18, jeepneyBoardMinutes 15,
                           jeepneyTripMinutes 120, jeepneyRidersBase 6, jeepneyRidersSpread 2, jeepneyPeakHours 6 / 18, jeepneyPeakExtra 4,
                           jeepneyPaydayExtra 3, jeepneyPerPlayerExtra 2, jeepneySeats 16, jeepneyTripXp 20): BuyRouteFranchise at the
                           Village Hall (routeFranchiseRefusal: NotHere("village-hall") at the quarry, HallClosed, NotTown, NoVehicle
                           without a jeepney (an order doesn't count), AlreadyRouteFranchised, NotEnoughCash; an errand,
                           routeFranchisePrice inflated, MoneyFlow.PERMITS into the fund) -> Player.routeFranchise (Franchise); CASH_FLOWS
                           on a season's first night routeFranchiseFeeTonight (inflated 500, PERMITS, debt when short) unless bought that
                           day. DriveJeepneyTrip(at) (jeepneyTripRefusal: NotHere("stop") unless at == TERMINAL_PLACE and not at the
                           quarry, NoVehicle, NotOnJeepney, Broken(JEEPNEY), NeedsLicense(JEEPNEY) without License.professional,
                           NeedsRouteFranchise, StormDay (a typhoon or super typhoon today), NoTripNow(next: the next trip hour's Clock or
                           null after the last; jeepneyTripAt: the first 15 min of a trip hour), TripDone(hour) when any player's
                           Player.tripsToday holds it (one jeepney a trip; jeepneyTripsDriven), TooLate): 120 min, no stamina;
                           jeepneyRiders(hour, leg JeepneyLeg OUT | BACK): base 6 ± a roll of 2 from its own stream (world seed, day,
                           hour, leg), +4 at 06:00 / 18:00, +3 payday, +2 a human past the first, 0..16; each pays jeepneyFare() =
                           routeFare(CITY) (MoneyFlow.FARES_EARNED); +20 Labor (gainBonusXp, XpAction.DRIVE's skill, no repeat
                           halving); Player.tripsToday (cleared each morning); Outcome.jeepneyTrip (JeepneyTripResult: hour, out, back,
                           pesos; core:netplay's ActResult carries it). The AI jeep runs the rest (nothing computed). Brains never drive
                           hired drivers (CTL-1012, D-1503, Drivers.kt; VehicleTunables.driver, DriverTunables: driverWagePesos 250,
                           driverTricycleRides 8): HireDriver(kind) by phone, no clock or place (hireDriverRefusal: HumansOnly,
                           NoDriverFor (not TRICYCLE / JEEPNEY), NoVehicle (an order doesn't count), LeasedVehicle, NeedsFranchise /
                           NeedsRouteFranchise, DriverHired: one a player) -> Player.driver = HiredDriver(kind, since); FireDriver
                           (NoDriver) gives the vehicle back at once. From the day after hiring (atWork, Player.withDriver(day)) the
                           vehicle is out: RideVehicle and a quarry trip by it are Rejection.WithDriver(kind) (so no terminal line or
                           jeepney trip). AI_AND_HELPERS, before the helpers (driversAtWork): on hold (CTL-980's maxAwayDays) the
                           driver stops (notice DRIVER_STOPPED kind, "7 days"); else driverWage() inflated first (MoneyFlow.HELPER_WAGES)
                           or, short, it stops (DRIVER_STOPPED kind, the day) and does nothing; unless broken: a tricycle 8 rides ×
                           villageFare(), a jeepney every trip hour nobody drove today (not on jeepneyStormDay; joins tripsToday),
                           riders both legs × jeepneyFare(); MoneyFlow.FARES_EARNED, no XP; work marks the vehicle ridden (fuel,
                           wear, breakdown roll). PlayerNight.driver (DriverNight: kind, rides, trips, fares, wage, stopped).
                           core:ui driverStoppedNotice. Brains never hire
                           leasing a tricycle to another player and a fleet (CTL-1013, D-1503, Fleet.kt; VehicleTunables boundaryMinPesos
                           200, boundaryMaxPesos 400, fleetMax 3): OfferLease(kind = TRICYCLE, pesosPerDay) at the Hardware Store in its
                           hours, an errand (offerLeaseRefusal: HumansOnly, NotSold (not a tricycle), HardwareStoreClosed, LeaseOffered (one
                           open offer a player), NoVehicle (no tricycle free: tricycleToLeaseOut = a spare not broken, else the one at hand
                           when the owner's, not broken, not ridden today, not being ridden, not the driver's), BoundaryOutOfRange(min, max)
                           of boundaryRange() inflated) -> GameState.leaseOffers (LeaseOffer(owner, kind, pesos)); WithdrawLease (NoLeaseOffer;
                           no clock). LeaseTricycle(fromPlayer?) (a data class now; null = Raf's as CTL-1004): leaseRefusal adds
                           AlreadyOwnsVehicle while the player owns any tricycle (spare or leased out), OfferGone (no such offer, the owner
                           gone or nothing free); the tricycle (a spare first) moves to the lessee as Vehicle(leased, owner = id) with its
                           condition, Lease(owner, pesos), the owner's Player.leasedOut (LeasedOutTricycle(kind, lessee, pesos, since,
                           returned?)), the offer down. The owner rides / takes to the quarry none of it: Rejection.LeasedOut(kind)
                           (missingVehicle). CASH_FLOWS: boundariesTonight() (leaseChargesTonight: the lease held and one ended today)
                           netted a player: the lessee charged (debt when short), the owner earns (debt first), MoneyFlow.BOUNDARY (a
                           transfer), PlayerNight.boundary; Raf's stays LEASE. Fuel is the lessee's; a player's leased tricycle wears and
                           rolls breakdowns as the owner's (Vehicle.fromShop: only Raf's is back at 100 and never breaks), storms hit it
                           under the lessee's roof, the lessee may CallMechanic, RepairVehicle stays LeasedVehicle. EndLease: that day still
                           paid (LeaseEnded owner / pesos), the vehicle waits in LeasedOutTricycle.returned and is home the next morning
                           (OVERNIGHT_JOBS leaseReturned, before the wear: to vehicles, else the spares). The fleet: Player.fleet (spare
                           tricycles past the one in vehicles, each its own condition; only that one is ridden); BuyVehicle(TRICYCLE) again
                           adds a spare up to fleetMax owned (tricyclesOwned: at hand, spares, leased out), Rejection.FleetFull(3); spares
                           wear, break down (own stream), take storm damage and are repaired (repairTarget: the one at hand first); net worth
                           and the property value count spares and those leased out for the owner, never the lessee. Brains never lease
                           motor vehicles, fuel and leasing (CTL-1004, D-1502, D-1503, Vehicles.kt): the table's MOTORCYCLE row ₱12,000,
                           7 min, 40 kg, fuel ₱20 a ridden day, needsLicense, wear 3, quarry 15; TRICYCLE ₱18,000, 8 min, 150 kg, fuel ₱30,
                           needsLicense, wear 3, quarry 18, leasePesosPerDay 300. Bought without a license; RideVehicle and GoToQuarry /
                           LeaveQuarry(by) of a needsLicense kind without Player.license are Rejection.NeedsLicense(kind). CASH_FLOWS
                           after the school fee: fuelTonight (fuelPrice of each vehicle with riddenOn today: inflated, × fuelHikePercent
                           130 half up while an event raisesFuel: a fuel hike or a conflict overseas; MoneyFlow.FUEL, a sink, debt when
                           short) and leaseTonight (MoneyFlow.LEASE, a sink, debt when short); PlayerNight.fuel / .lease. LeaseTricycle
                           (leaseRefusal: NotSold without a lease price, HardwareStoreClosed, Leasing(kind), AlreadyOwnsVehicle; an errand,
                           nothing paid now) -> Player.lease = Lease(kind, since) and a Vehicle(leased = true); EndLease (NotLeasing; no
                           clock; off it when riding it; that day still pays: Player.leaseEnded = LeaseEnded(kind, day, ridden), its
                           boundary and a ridden day's fuel that night, once even when leased again the same day). A leased vehicle: BuyVehicle of its kind Leasing, RepairVehicle LeasedVehicle,
                           condition back to 100 each night, not in net worth or the property value (vehiclesValue). Brains never buy,
                           lease or ride one
                           breakdowns, the mechanic and storms (CTL-1005, D-1502, Vehicles.kt; VehicleTunables breakdownBelow 50,
                           breakdownPermillePerPoint 5, breakdownLaborPermillePerLevel 5, motorPartsPesos 120, motorLabourPesos 150,
                           mechanicPesos 250, mechanicMinutes 30, mechanicOpens 06:00 / mechanicCloses 20:00, typhoonDamage 20,
                           superTyphoonDamage 35, carportHouseLevel 1): OVERNIGHT_JOBS after the wear (vehicleBreakdowns): each vehicle
                           ridden today, not leased or broken, below 50 rolls 0..999 from its own stream (breakdownSeed: world seed, day,
                           player, kind) against breakdownPermille (5 a point under 50, less 5 a Labor level past 1, floor 0) ->
                           Vehicle.broken, PlayerNight.vehiclesBroke, notice VEHICLE_BROKE (kind, condition). A broken one: RideVehicle and
                           a quarry trip by it are Rejection.Broken(kind). RepairVehicle (vehicleRepairPrice: bicycle / kariton 10% of the
                           price, a motor one (isMotor: fuel above 0) parts + labour ₱270; inflated) clears broken. CallMechanic(kind)
                           (mechanicRefusal: NoVehicle, LeasedVehicle, NotBroken, InCave, MechanicClosed(opens, closes) unless the 30 min
                           wait lies in 06:00..20:00, NotEnoughCash): mechanicPrice = 250 + the parts (vehiclePartsPesos) inflated,
                           MoneyFlow.REPAIRS, 30 min, no stamina, repaired on the spot. Storms: WEATHER_QUEUE writes VEHICLE_STORM
                           (strength, carport) on a typhoon's or super typhoon's eve to each owner of a vehicle not leased; landfall takes
                           typhoonDamage / superTyphoonDamage off each owned vehicle (floor 0, never lost) unless hasCarport (houseLevel ≥
                           1); PlayerNight.vehicleDamage (vehicleStormDamage). core:ui VehicleTexts.kt (VEHICLE_MAX_LINE 70: the two
                           notices). Brains own no vehicle, so nothing breaks for them
                           the tricycle franchise and passengers (CTL-1008, D-1503, Transport.kt; VehicleTunables.transport,
                           TransportTunables: franchisePesos 1,500, franchiseSeasonPesos 150, passengersPerHour 2, rushPercent 200,
                           rainExtra 1, paydayExtra 1, firstRide 06:00, lastRide 20:00, passengerWaitMinutes 60, rideMinutes 3,
                           fareVillagePesos 15, driveXp 6): BuyFranchise at the Village Hall (franchiseRefusal: NotHere("village-hall")
                           at the quarry, HallClosed, AlreadyFranchised, NotEnoughCash; an errand, franchisePrice inflated,
                           MoneyFlow.PERMITS into the fund) -> Player.franchise = Franchise(sinceDay); CASH_FLOWS on a season's first
                           night charges franchiseFeeTonight (inflated 150, PERMITS, debt when short) unless bought that day.
                           GameState.terminal = Terminal(line: player ids, done: passenger id -> driver or RAF, passedBy), cleared
                           each night. JoinTerminal(at) (joinTerminalRefusal: NotHere("stop") unless at == TERMINAL_PLACE "stop" and not
                           at the quarry, NeedsFranchise, NotOnTricycle, AlreadyInLine; no clock), LeaveTerminal (NotInLine); act()
                           drops the actor from the line (terminalKept) after Walk, GoToQuarry, bed or passing out, getting off the
                           tricycle, a broken tricycle, no franchise. passengersAt(hour): passengerCount (2, × rushPercent in each
                           buyer wave's first hour (rushHours: 06, 10, 15), + 1 rain, + 1 payday, 06:00–20:00; 34 a plain day) from
                           its own stream (world seed, day, hour): Passenger(id "ride-<day>-<hour>-<n>", a present villager not raf,
                           to one of RIDE_PLACES (village `places` names), arrives, fare = villageFare() inflated); a passenger waits
                           60 min, then Raf has it. offeredTo: the first in line who hasn't passed it; ridesFor(player), placeInLine.
                           TakeRide(id) / PassRide(id) (rideRefusal: NotInLine, RideGone (unknown, not arrived, waited out, taken, or
                           every driver passed: Raf's), NotFirst): a ride is rideMinutes on the clock, no stamina, the fare
                           (MoneyFlow.FARES_EARNED, a faucet), XpAction.DRIVE (Labor; xpFor reads driveXp), the end of the line;
                           a pass goes to the next, the last pass to RAF. Brains never buy a franchise or drive
                           hauling (CTL-1014, D-1503, Hauling.kt; RequestTunables haulChancePercent 40, haulKgMin..Max 40..300,
                           haulCentavosPerKg 150 / haulAreaCentavosPerKg 300 (from the quarry), haulMinPesos 20, haulDueDaysMin..Max 1..2,
                           haulLoadMinutes 10, haulXp 10): RequestKind.HAUL (itemId a by-the-kg village demand good, count kg in 10s,
                           Request.place from HAUL_FROM = RIDE_PLACES + HAUL_QUARRY "quarry", Request.to one of HAUL_TO = RIDE_PLACES,
                           pickedUp); rolled after the FINDs, before the BRINGs, from its own salt inside requestSeed, one on the board at a
                           time, a human in the world; haulPay half up to ₱10, not inflated. PickUpHaul(id, spot) (pickUpRefusal: NotAHaul,
                           HaulLoaded, NotHere(from; "quarry" only while at the quarry, a village place only while not), NotRiding,
                           CargoTooSmall(needed, have: the ridden row's cargoKg), TooLate): 10 min, no stamina, the goods never in the bag.
                           FinishRequest(id, spot = to) (deliverRefusal: HaulNotLoaded, NotHere(to), NotRiding, CargoTooSmall, TooLate):
                           haulMinutes = the ridden row's minutesAcross ÷ 2 (footCrossMinutes when worn), no stamina, the BRING's pay,
                           points and reputation, haulXp Labor (gainBonusXp). DropRequest of a loaded haul: HaulLoaded. Expiry as any
                           request, REQUEST_EXPIRED args (requester, item, from, to). Supply contracts aren't hauled yet. feature:world
                           shows HAUL cards since CTL-1016. Brains never haul (HaulBrainTest)
                           the Trades (CTL-1017, Trades.kt; FurnitureTunables.trades, TradesTunables: coursePesos 1,500, courseLaborLevel 2,
                           classes 3, classStart 18:00, classLateMinutes 30, classMinutes 120, classStamina 5, classXp 40, courseDays 14,
                           builds, buildStamina 10, buildXpPerLumber 15, sellPercent 60, workbenchRepairPercent 50 / Xp 20 / Minutes 30):
                           catalog CRAFTED lumber ₱60 and spare_parts ₱120 (keep forever, never traded); BuyMaterial(itemId, amount) at
                           the Hardware Store (materialRefusal: NotOnMenu, InvalidQuantity, HardwareStoreClosed, NotEnoughCash; an errand,
                           inflated, MoneyFlow.MATERIALS a sink). EnrolCourse (enrolRefusal: NotHere("village-hall") at the quarry,
                           HallClosed, SkillTooLow(LABOR, 2), AlreadyEnrolled, AlreadyCertified, NotEnoughCash; an errand, coursePrice
                           inflated, MoneyFlow.COURSES a sink and a want) -> Player.trades = TradesCourse(enrolledOn, classesDone,
                           lastClassOn, certifiedOn). AttendClass (classRefusal: NotHere at the quarry, NotEnrolled, AlreadyCertified,
                           ClassToday, NoClassNow(18:00, tomorrow) outside 18:00..18:29 (classOpenAt), TooTired, TooLate): 120 min, 5
                           stamina, +40 Trades XP plain (gainPlainXp); the third certifies (isTradesCertified). INCIDENTS (coursesLapsed):
                           an unfinished course on its last day's night (enrolledOn + 13) lapses, Player.trades null, notice COURSE_LAPSED.
                           FurnitureKind.WORKBENCH (2 x 1, hasUse, interior/table-wood) ₱2,500 in furniture.prices; hasWorkbench (placed).
                           BuildFurniture(kind) (buildRefusal: NotOnMenu(kind name) without a BuildSpec, NoWorkbench, NotCertified,
                           SkillTooLow(TRADES, level), NotEnoughGoods lumber then iron bars, TooTired, TooLate): BuildSpec(lumber,
                           ironBars, minutes, level) chair / pet bed 2 lumber 60 min Trades 1, table 4 / 90 / 2, child bed 6 / 120 / 3,
                           chest 5 + 1 iron bar / 120 / 3, wardrobe 8 / 150 / 4; 10 stamina, 15 Trades XP a lumber; into the box and
                           Furnishings.built (kind -> count). SellFurniture(kind) (sellFurnitureRefusal: CantSell (bed, crib, frames, no
                           price, the last chest), NotInBox, HardwareStoreClosed; an errand): furnitureSellPrice = 60% of the inflated
                           price, MoneyFlow.SHOP_SALES, a built piece first. Net worth: built pieces at 60% of the base price
                           (Furnishings.builtValue), out of bought(). RepairTool(tool, atWorkbench = true) (repairToolAtWorkbench:
                           NoWorkbench, NotCertified, NoRod, NothingToRepair, NotEnoughCash): workbenchRepairPrice half the Hardware
                           Store's, 30 min, no stamina, no hours, +20 Trades XP. Brains never touch it (core:ai TradesBrainTest)
                           repair requests (CTL-1018, Repairs.kt; RequestTunables repairChancePercent 35, repairAfterLandfall 1,
                           repairPayMin..Max 300..700, repairPayPerLevel 100, repairDueDaysMin..Max 2..4, repairMinutes 60,
                           repairStamina 10, repairXp 30): RequestKind.REPAIR (itemId a RepairThing id of REPAIR_THINGS: radio,
                           electric_fan, door_hinge (Trades 1), water_pump, roof_gutter (2), wiring (3), each a RepairTrade WIRING |
                           CARPENTRY | PLUMBING; data, not catalog items; Request.place one of RIDE_PLACES, count 0). Rolled each
                           morning after the FINDs, before the hauls, from its own salt inside requestSeed, only while a human
                           isTradesCertified: one at 35%, +1 after a typhoon or super typhoon landfall, one a thing on the board,
                           within maxOpen; repairPay = ₱300..700 in ₱10 + 100 a level past 1, not inflated. Anyone may take one;
                           FinishRequest(id, spot = the place): repairRefusal NotCertified, SkillTooLow(TRADES, level), NotHere(place),
                           NotEnoughGoods(spare_parts), TooTired, TooLate; 60 min, 10 stamina, 1 spare part, the BRING's pay, points
                           and reputation, 30 Trades XP plain. Expiry as any request (REQUEST_EXPIRED: requester, thing, place).
                           feature:world shows them since CTL-1020. Brains never repair (RepairBrainTest)
                           player mechanics (CTL-1021, PlayerMechanics.kt; RequestTunables vehicleRepairMotorLevel 2, vehicleRepairDueDays
                           2): AskForMechanic(kind) by a broken vehicle's owner (askForMechanicRefusal: NoVehicle, NotBroken, MechanicAsked,
                           NoMechanic without another human isTradesCertified; no clock or money) posts a REPAIR with Request.fromPlayer =
                           requester = the owner, itemId vehicleRepairId ("vehicle:<KIND>", vehicleOfRepair), place TERMINAL_PLACE,
                           pay playerMechanicPay (mechanicPrice less the inflated parts, ₱250), due in 2 days, rolled by nobody;
                           TakeRequest by the owner is OwnRequest. FinishRequest(id, "stop"): RequestGone when the owner's vehicle isn't
                           broken, then repairRefusal (repairLevel: Trades 2 a motor vehicle, 1 bicycle / kariton); 60 min, 10 stamina, a
                           spare part, the pay (PLAYER_TO_PLAYER; the owner charged at once, BOARD_PURCHASES, debt when short), 30 Trades
                           XP plain; the owner's vehicle 100 and not broken, notice VEHICLE_FIXED (kind, mechanic id, pesos) dated today.
                           The owner's accepted RepairVehicle / CallMechanic takes the request down (mechanicAskDown)
                           Health and Tech XP (CTL-1023): Post.skill (WATCH Public Service, HEALTH_WORKER Health) takes a post
                           shift's XP; Tech, plain (gainPlainXp): PhotoTunables photoXp 2 for each of the first photoXpPerDay 5
                           accepted TakePhoto a day (Player.photoXpToday, cleared each night), readerPhotoXp 30 for the Daily's
                           pick, contestXp 30 / 20 / 10 for the photo contest's places; the healer gives none. core:ui xpSources
                           lists every skill's ways in (Public Service: the Watch, stories; Health: the desk; Tech: photos),
                           UNLOCKS_LATER for a skill with no unlocks
                           Health and Tech unlocks (CTL-1034, SkillPerks.kt): Health (DramaTunables) 2 healer fees × 80% half up
                           (healerFee(player, netWorth), healerFeeFor: pass-out HEALER, TreatSickness, TreatInjury), 3 colds a
                           night shorter, at least one (coldDays), 5 a Health desk shift pays × 120% (postShiftPay(player, post);
                           the Fund still pays what it holds), 7 the healer wakes +10 up to the most (healerWake); Tech
                           (PhotoTunables) 2 photo XP for the first 8 a day (photoXpPerDay(player)), 3 two more stickers
                           (maxStickers(player)), 4 the reader photo pays × 150% after inflation (readerPhotoPay), 6 contest entries
                           +5 (photoEntryScore; the reader pick weighs photoScore alone). core:ui skillUnlocks(HEALTH / TECH) reads
                           the levels and numbers; UNLOCKS_LATER stays for Mining and Public Service
                           photos (CTL-950, D-1203, D-1204, Photos.kt; Tunables.photos, PhotoTunables: albumMax 500, maxStickers 8,
                           frameSmallPesos 150, frameLargePesos 400): metadata only, never pixels (a PNG per id in the save slot, later
                           tickets). Photo(id "photo-N" from Player.photosTaken, day, clock, map, place?, festival?, people, frame
                           PhotoFrame NONE | PLAIN | BUNTING | FESTIVAL, filter PhotoFilter NONE | SEASON | OLD, stickers); Player.album
                           oldest first. TakePhoto(map, place, people, frame, filter, stickers): no clock or stamina; the engine adds day,
                           clock and festival (photoFestival: photoFestivalDay() = Calendar.festivalOn with economy events on, on
                           VILLAGE_MAP "village-v1" from festivalFood.opens 12:00); photoRefusal AlbumFull, then InvalidPhoto(PhotoProblem
                           MAP | STICKERS | FESTIVAL_FRAME (off a festival day) | PERSON: not a player, present villager, the player's
                           child or Photo.PET "pet" with a pet, or twice); Outcome.photoId. DeletePhoto(id): NoSuchPhoto, PhotoInUse while
                           framed or on order (photoInUse). FramePhoto(id, FrameSize SMALL | LARGE): framePrice inflated, MoneyFlow.FURNITURE,
                           no clock; NoSuchPhoto, FramedAlready (that photo and size, made or on order), NotEnoughCash; into
                           Furnishings.framing, OVERNIGHT_JOBS moves it to Furnishings.framed (FramedPhoto(frameId "frame-N", size,
                           photoId, placement?); null = in the box; never in box / placed) and PlayerNight.framesArrived.
                           FurnitureKind.PHOTO_FRAME_SMALL (1 x 1) / _LARGE (2 x 1), onWall, never sold (furnitureBasePrice null).
                           RoomGrid.wall: the row above the first floor row, above floor tiles, not the door's column. HangFrame(frameId,
                           x, y) / StoreFrame(frameId) (NoSuchFrame; no clock); placementRefusal(..., hung): a wall piece off the wall
                           and a floor piece on it are WallOnly, wall pieces SpotTaken only by each other, never blocking a floor piece
                           or a path. grownTo keeps frames by tile, the rest to the box (furnitureBoxed). Furnishings.bought counts
                           frames (made or on order) at their base price. Brains never take, frame or hang photos
                           the photo contest and the reader's photo (CTL-951, D-1204, PhotoContest.kt; PhotoTunables: contestPrizes
                           500 / 250 / 100, fiestaPrizePercent 200, contestReputation 3 / 2 / 1, festivalPoints 30, personPoints 6,
                           maxPeople 5, framePoints FESTIVAL 20 / BUNTING 14 / PLAIN 6, filterPoints SEASON 6 / OLD 4, rollMax 10,
                           mikaScoreMin..Max 40..80, readerPhotoPesos 200, readerWeightBonus 10): photoContestToday() =
                           photoFestivalDay(); EnterPhoto(photoId) free, no clock, at the main contest's hours (enterPhotoRefusal:
                           NoContestToday, ContestCancelled, ContestClosed, AlreadyEntered, NoSuchPhoto, NotTodaysFestival: the photo's
                           festival and day must be today's); GameState.photoEntries (PhotoEntry with the score at entry). photoScore(
                           playerId, photo): metadata only, festival 30, 6 a person (the pet isn't one) up to 5, frame, filter, a roll
                           0..10 from its own stream (world seed, day, player, photo id). The night's CONTESTS step after the main
                           contest (photoContestResults(fund left after the main prizes)), only with a human entrant: Mika (MIKA, while
                           present) enters 40..80 from the world seed and the day at the closing; ties to the earlier entry; places
                           1..3 to players get prizes (Mika takes none; a short fund pays best first), reputation and Ribbon(photo =
                           true); GameState.hallPhoto (HallPhoto: winner id or "mika" with photoId null, festival, day) until the next
                           judged photo contest; NightSummary.photoContest (ContestResult, contest PHOTO_CONTEST, organiser mika),
                           notice PHOTO_CONTEST_RESULTS (CONTEST_RESULTS' args); prizes paid in CASH_FLOWS after the main contest's
                           (contestPrizesPaid). SendToDaily(photoId) Monday to Friday (sendToDailyRefusal: NoSuchPhoto, DailyClosed),
                           replacing the player's entry (GameState.dailyEntries); Friday night in CASH_FLOWS readerPhotoPicked: one
                           entry weighted by photoScore + 10 from its own stream (world seed, week), inflated readerPhotoPesos
                           (MoneyFlow.READER_PHOTO, a faucet, debt first), GameState.readerPhoto (ReaderPhoto, day = Saturday),
                           NightSummary.readerPhoto, notice READER_PHOTO_PICKED (photo id, pesos) from DAILY; entries clear.
                           GameState.photoInUse(player, id): framed, entered today, sent this week, printed this week, or hanging at
                           the Hall (DeletePhoto's PhotoInUse). Brains never enter or send photos
                           world drama, theft and sickness (CTL-956, D-1404, Drama.kt; Tunables.drama, DramaTunables: politics Politics
                           CLEAN | DRAMA (default) | AI_ONLY (nothing reads it yet), incidents IncidentLevel NORMAL | LOW (halves, rounded
                           down) | OFF, incidentQuietDays 7, theftChancePercent 4, theftPercent 20, theftMaxUnits 10, doorLockPrice 1,200,
                           sickChancePercent 2 (Rainy, Typhoon), sickSkippedMealsPercent 4, sickDays 2, sickStamina 20, sickStaminaFloor
                           10, sickTreatMinutes 30; the constructor's slots left 1). SetWorldDrama(politics?, incidents?): humans only, no
                           clock. INCIDENTS (incidentsNight): colds whose until is tonight end; each human (never isNeighbor) past play day
                           7 gets one roll 0..99 from its own stream (incidentSeed: world seed, day, player): below theft a theft, below
                           theft + sick a cold (incidentChances: theft only with goods held and no Player.doorLock, a dog at home halves).
                           Theft: the chest's goods if any, else the bag's (never tools or jewelry, never cash); the good with most units
                           (ties lowest id) loses 20% rounded down, 1..10, oldest first; PlayerNight.theft (Theft), notice THEFT (item,
                           units). Cold: Player.sick = Sickness(since = tomorrow, until = tonight + sickDays), PlayerNight.sick, notice SICK
                           (until); maxStamina − 20, at least 10 (wakes and wake choices capped at it). TreatSickness: an errand of 30 min,
                           healerFee (MoneyFlow.HILOT), NotSick, NotEnoughCash (no debt), TooLate; clears it, stamina not refilled.
                           Upgrade.DOOR_LOCK (Hardware Store, inflated, MoneyFlow.UPGRADES; property and net worth). Brains never buy the
                           lock or treat a cold; sim-bots worlds play incidents Off and politics Clean
                           fire (CTL-965, Drama.kt; DramaTunables: fireChancePercent 1, fireDryPercent 1, fireCookedPercent 2,
                           extinguisherPrice 800, scorchStamina 10, fireRepairMinutes 30, fireRepairPesos 500): the INCIDENTS roll's
                           third outcome after theft and a cold (IncidentChances.fire): only with a placed kitchen counter, no
                           Player.extinguisher and not scorched; +Dry, +cooked when Player.cookedOn (the last accepted Cook's day) is
                           tonight's; LOW halves, OFF none. Player.scorched = Scorch(since = tomorrow): Cook refuses KitchenScorched,
                           maxStamina − scorchStamina (with a cold too, never below sickStaminaFloor); never cash, goods, tools or
                           furniture; PlayerNight.fire, notice FIRE (no args). Upgrade.FIRE_EXTINGUISHER (Hardware Store, inflated,
                           MoneyFlow.UPGRADES; property and net worth). RepairKitchen: NotScorched, HardwareStoreClosed (the 30 min
                           errand ends by closing), NotEnoughCash (no debt); kitchenRepairPrice() inflated, MoneyFlow.REPAIRS, no
                           stamina, clears it at once. sim-bots' incident report adds Fires (the brains keep their counter boxed: 0)
                           the public posts (CTL-967, D-1401, Posts.kt; GovernmentTunables: postMinReputation 5, postShiftPesos 300,
                           postReputationShifts 5, postShiftStarts WATCH_PATROL 18:00, HEALTH_DESK 08:00 / 13:00): Post WATCH | HEALTH_WORKER
                           (Post.job; Job.post), Player.post / postShifts / postPayDue. ApplyForPost(post) (applyForPostRefusal: HumansOnly,
                           NotHere("village-hall"), HallClosed, ReputationTooLow(5, have), HasPost; one a player, any number a post; free),
                           LeavePost (NoPost; any time). Job WATCH_PATROL / HEALTH_DESK: WorkShift refuses NotYourPost without the post;
                           Tunables.startsOf(job) reads shiftStarts or the post's starts (the brains read only shiftStarts, so they never
                           see a post's shift); a normal shift (time, stamina, the 2-a-day cap shared), the shift's XP in Public Service
                           (gainBonusXp), +1 reputation every 5 (postShifts); a Health desk shift cures the worker's cold, no fee;
                           GameState.onDuty (post -> the day last worked; postWorked). Pay postShiftPay() = 300 × wage index ÷ 1000 half up,
                           due tonight: CASH_FLOWS after the honoraria (postPayPaid) out of the Village Fund, what it holds above 0, the
                           rest dropped (never debt): FundLine.SALARIES, MoneyFlow.HONORARIUM, PlayerNight.postPay. INCIDENTS: a Watch
                           patrol today -> no theft for any human, a desk shift -> no cold; NightSummary.watchOnDuty / healthDeskOpen.
                           feature:world's jobs board lists only side jobs until CTL-968. Brains never apply (PostsBrainTest)
                           lost things (CTL-957, D-1404, Requests.kt; DramaTunables: lostChancePercent 10, findPayMin..Max 200..400,
                           findDueDaysMin..Max 2..3, findMinutes 30, findStamina 5, findXp 10): RequestKind.FIND (itemId one of
                           LOST_THINGS camera, keys, hat, scarf, notebook, ball; count 0; place one of FIND_PLACES Plaza, Playground,
                           River, Fishing dock: village `places` names, MapNeeds holds the map to them). Rolled each morning after the
                           FIXes and before the BRINGs from its own salt inside requestSeed at Tunables.lostChancePercent() (LOW halves,
                           OFF none), only while no FIND is on the board and maxOpen has room, a human in the world; pay in ₱10, due
                           2..3 days. FinishRequest(id, spot = the place): fixRefusal (NotHere(place), TooTired, TooLate) with
                           placeCost(request), the BRING's pay, points and reputation, findXp in the core skill (gainBonusXp), then
                           tipLeadsWritten(requester): a TIP lead (subject and witness the requester) for every reporter. Expiry as any
                           request (REQUEST_EXPIRED: requester, thing, place). feature:world hides FIND cards until CTL-960
                           scandals (CTL-958, D-1404, D-1403, Scandals.kt; DramaTunables: skimPercent 10, skimDelayDays 2,
                           aiSkimChancePercent 20, scandalLeadDays 14, scandalFairPieces 2 / scandalStrongPieces 3, scandalPayPercent
                           200, finePercent 50, scandalReputation 15, scandalSalesDays 7, scandalDemandPercent 80, aiCaughtLimit 2).
                           SkimProject (skimRefusal: NotChief, NotHere, HallClosed, NoProject (none building), AlreadySkimmed,
                           PoliticsClean (not DRAMA), FundEmpty): skimPesos = 10% of projectCost rounded to ₱10, at most the fund,
                           into cash (MoneyFlow.SKIM, a transfer), a FundLine.PROJECTS entry by the Chief with FundEntry.receipt false,
                           doneOn + 2, ProjectRun.skim (Skim: by, pesos, day, clock); no clock or stamina. The AI villager Chief
                           skims the night a project's cost is met (aiSkimmed in projectOvernight) at 20% from aiSkimSeed (world
                           seed, project), not in CLEAN, to nobody. Each skim is a GameState.scandals Scandal (official, project,
                           pesos, day, clock, witness = skimWitness(): a villager Treasurer else JOEL, storyOn, evidence, heard).
                           TOWN_PROJECT writes LeadKind.SCANDAL leads (scandalLeadsWritten; Lead.project / pesos, open 14 days) for
                           every reporter. Evidence LEDGER, WITNESS and PHOTO (NoteEvidence(photoId); photoProofRefusal: an album
                           photo on the "village-hall" map or in the "Village Hall" place, after the skim, else NotProof). FileStory
                           needs 2 pieces (NotEnoughEvidence(2, n)), always Page.ONE, Story.project, scandalFiled; pay
                           scandalStoryPay = 200% of storyPay(ONE). NEWS: norasScandalStories runs an unfiled skim by NORA (2
                           pieces, unpaid) the morning after the lead's last day. COUNCIL, before the recall: hearingsHeld on the
                           story's day: strong (3) returns pesos + 50% into FundLine.FINES (a player: charge, debt when short,
                           MoneyFlow.FINE a sink; an AI's from nowhere); a player official −15 reputation (floor 0), Player.scandalUntil
                           = tonight + 7 (stall buyerWeight × 80%, scandalBuyerPercent), a player Chief's recall opens (none open);
                           an AI official Offices.caught + 1, caughtOut at 2: off ballotFor, and withNewTerm seats the top AI
                           councilor / a starting (else present) villager instead. NightSummary.hearing (HearingResult), notice
                           HEARING (official, project, pesos, fine). Brains never skim or report; sim-bots worlds play CLEAN
                           Catalog: catalog/items.json -> GeneratedCatalog.kt at build time (never edit it)
core/ai                  ✓ the brains (Brain, one per role: Farmer, Vendor, Butcher, Worker, Fisher) and the play styles: they
                           propose actions for a player id that the caller applies with reduce (GameTable). The
                           balance bots and the game's AI neighbors run the same brains (brainFor). Neighbors drives
                           every neighbor's day at the start of the day, before humans act. Deterministic (SeededRandom)
                           Every purchase keeps the herd's feed in cash (feedReserve: reserveCostDays, or until a new
                           animal first earns), so a brain never buys an animal it can't feed (CTL-403)
                           The butcher buys wholesale corn as feed when it costs less than the feed store (CTL-404)
                           The wish list (CTL-407): repair worn tools, then tier 2 tools (farmers), then house upgrade
                           1, one a day, each only when the reserve stays in cash (careful: house at 1.5x its price);
                           CTL-859: then house upgrade 2 (careful 1.5x too), then FURNITURE_WANTS one piece a day (table,
                           chair, chair, plant, small plant, wardrobe, kitchen counter, a second chest; kept in the box;
                           furnitureWants() overridable, the ShiftStacker buys none)
                           The board (CTL-408): farmers post today's normal-quality harvest at the wholesale midpoint
                           for brainOrderDays, up to what vendors sold of it yesterday; vendors (in their plan) and
                           butchers (corn, below feed) fill other players' orders before buying wholesale;
                           brainOrderDays 0: no brain posts (a run with the board switched off, CTL-409)
                           Butchers post too (CTL-411) with butcherPostsSellOrders (default off, CTL-501): today's meat
                           and last night's eggs, up to what vendors sold of each yesterday, at the midpoint a vendor
                           meets (05:00, the market at its normal stock)
                           Buy orders (CTL-501, E4 choice b): after its morning stall a vendor posts buy orders for
                           the crops it sold yesterday x brainOrderDays (less held and open orders) at the midpoint,
                           only with a farmer in the world; a butcher posts one for feed corn only while it costs less
                           than feed; farmers fill buy orders (dearest first, above the wholesale quote) before selling
                           Meat and eggs (CTL-508): butchers fill vendors' buy orders the same way, but only with what
                           their stall won't sell (butcherSurplus: spoils tonight, or beyond today's and tomorrow's
                           room); vendors post them only while a butcher has such a surplus
                           Idle stall (CTL-412): a brain gives its stall up when it stands empty for stallIdleDays
                           nights (default 1: tonight; a butcher between batches, the idle style's off days) and takes
                           it again before its next listing
                           Butcher stall (CTL-509): a butcher takes or keeps its stall only when what it would show
                           earns more after tax than the night's rent (butcherStallPays); a few eggs go wholesale
                           Supply contracts (CTL-511): a vendor offers for the crops it sold most last week (80% of its
                           average day, brainContractDays 14, starting when a crop planted on signing is ready + 2),
                           a butcher for feed corn while corn beats feed; both renew one that delivered ≥ 90%; farmers
                           sign what they can grow (plots free, staggered when the crop keeps less than it grows, pays
                           more a plot-day than their best crop), plant for it first, keep its kg back;
                           CTL-513: farmers sign the biggest part they can fill, count one plot more when the purchase
                           rule would lease it for the contract (and lease it: signed contract plots are plot demand),
                           and decline what pays less in the next season than that season's best crop; each part renews
                           on its own; brainContractDays 0: no brain offers one
                           CTL-516: a vendor offers a crop only when a farmer would grow it at least as well a plot-day
                           as the season's best crop in each season the nights fall in (ContractFit.kt, the farmers'
                           own test); else shortened to the season's last night (≥ contractMinDays) or not offered;
                           it keeps a contract slot free while an open offer can be split (≥ 2 × contractMinPartKg)
                           CTL-518: a vendor offers for each crop it sold last week (most sold first) for
                           vendorContractSharePercent (100) of its average day, and tops a crop up with the rest once
                           its signed contracts still delivering when a new one would start cover less than
                           brainContractTopUpPercent (100) of that; none while an offer for the crop is open
                           CTL-519 (AnimalContracts.kt): vendors offer for the meat and eggs they sold last week too
                           (sized as for crops, eggs from 1 night + slack for brainContractDays, meat contractMinDays),
                           only while the world has a butcher and at most what a butcher would sign; a butcher signs
                           what its herd delivers night by night (eggs laid at night, pork the morning a pig is ready,
                           shelf days counted) at a price at least its stall's after tax (wholesale while its eggs
                           don't pay the stall), and keeps those units back (contractKeep); pork, 2 days' shelf in
                           batches, can't fill 7 nights, so meat contracts don't happen yet
                           CTL-604: brains never tend the stall (no prompts; their haggles settle at night), and the
                           vendor's forecasts run without haggles (a day's rolls aren't foreseen)
                           CTL-611: a seller's board orders are sized by the vendors' best day of the last week (each
                           brain remembers 7 days; vendors turn two goods a day over, so yesterday alone often said
                           none), times the days a farmer's order covers (boardDays: until its next harvest of the
                           crop, ≤ brainOrderDays, ≤ the mornings it still keeps); a vendor's crop buy orders by its
                           own best day of the week, only while a farmer holds the crop or has it ready within
                           brainOrderDays. Feed corn never beats feed at the default numbers (corn's wholesale middle
                           ≥ ₱27.50, feed ₱21.25 for a butcher), so butchers' corn paths stay idle
                           FisherBrain (CTL-702): the open spot whose bite is worth most (pond, river from Fishing 2,
                           the coast once the pier is built), Auto casts, until 20 min before wholesale closes and again
                           after selling, keeping stamina for the errands; sells to buy orders, then its stall when what
                           it shows pays the rent (the butcher's rule; it takes one then), then yesterday's fish
                           wholesale and today's on the board for a day; bait when a bite's gain pays for it; the tier 2
                           rod and crab traps (Fishing 5, Purchase.Trap) through the purchase rule
                           The miner sub-role (CTL-704, Miner.kt; brainFor(miner = true), Brain.miner; farmers and
                           workers only): after its role's plan, with the stamina left; Purchase.QuarryPass through the
                           purchase rule on what a trip would earn; jeep or walk (more an hour), dives the cave from the
                           deepest elevator toward the floor worth most a point of stamina, nodes when the cave is closed
                           or the floor runs out; sells to the fund, the Hardware Store, the junkshop (smelts junkshop ore
                           when a bar pays more); full loads of storage delivered; careful steps back from a warning,
                           GREEDY keeps swinging; no backpack or gear; a worker with the
                           pass skips a shift that costs its trip more than it pays (Miner.ratherMine, PO on #181)
                           CTL-807: a butcher's corn contract starts at most contractMaxStartDays (28) nights on while
                           corn grows in that (cornContractLead; off-season 27 + 2 slack had dropped every offer)
                           CTL-833 (eggsHeldForPork): a butcher keeps fresh eggs home for its next pork day (a pig ready
                           to butcher) while they keep ≥ 3 days up to the day before it, at most one egg display (20);
                           no wholesale or buy-order sale and they don't take the stall alone; on the pork day the
                           stall shows them with the pork, oldest first. Older eggs go as before, and so do all eggs until
                           its first animal is butchered (tally.animalsButchered ≥ 1; PO on #223: Early targets)
                           CTL-836: the vendor lists Tunables.vendorGoodsPerDay goods a day (2, as before; a what-if
                           lever: 3 lifts its days 24–30 but its whole year too, see PR)
                           CTL-848: a vendor offers and renews contracts only for goods it listed at its stall in the
                           last 7 days (noteListed / listedLastWeek; renewContracts' renewable); a butcher's herd
                           model delivers a unit until the night before it spoils
                           CTL-845: the farmer's conflict rice only when rice planted today is ready by the
                           conflict's last day (off-season rice had held 9 of 10 plots 35 nights past it)
                           CTL-843: the farmer buys crop insurance at the bank window (waits for 08:00) on the first of
                           a season's buy days in a season with a typhoon or super typhoon chance (stormTenthsPerSeason),
                           when the premium leaves the purchase rule's reserve in cash; never in a Rainy (storms only) or
                           calm season
                           CTL-861: FarmerBrain.declines (ContractDecline, ContractFit.kt): why it left each open buy
                           offer unsigned on its last look (pays less, next season, plots, slots, ...); only the bots'
                           findings read it
                           CTL-882: a vendor's offer shortened to the season's last night counts from the farmer's
                           earliest signing day (tomorrow, offerNights); the fisher posts only fish a vendor could
                           fill at its next 05:00 look (postToBoard's fillOn: keeping past tomorrow's night; today's
                           2-day fish never, so it posts none)
                           CTL-884: a want (buyAWant) counts savings: when cash + savings covers the price and the
                           reserve (and careful's 1.5× for a house), the brain withdraws the difference at the cooperative
                           (in its hours, with the Hardware Store still open after the errand) and buys
                           CTL-883 (Tunables.boardBrains, BoardBrainTunables.vendorAfternoonBoard, off by default): the
                           vendor's afternoon run, VendorBrain.eveningErrand: after every player's day (Brain.playDayAwake,
                           then evening and toBed; World and Neighbors split the day only while it is on), from the last
                           buyer wave's end, it fills sell orders for the meat, eggs and fish it plans to list tomorrow
                           (tomorrowsNeed: the best day of its last week less bag, stall leftovers that keep and tonight's
                           deliveries), cheapest first, below tomorrow's 05:00 wholesale quote; the fisher posts with
                           fillOn today then. Casual and idle styles skip it
                           CTL-885 (ButcherBrain.postSurplus): with butcherPostsSellOrders a butcher posts only its
                           butcherSurplus (what its stall won't sell today or tomorrow) less what buy orders took, never
                           contract units or eggs held for a pork day; 1-day orders while vendorAfternoonBoard is on, else
                           brainOrderDays (Brain.postToBoard's orderDays)
                           StepLog (CTL-877, StepLog.kt): a GameTable around another that only watches: each accepted action
                           becomes a Step(playerId, date, from, until, action); the brains play the same through it
core/netplay             ✓ source (CTL-981): what a server and a client say, no networking yet (Ktor and LAN discovery
                           follow). May depend only on core:sim, core:ai, core:model and core:common (checked in its
                           build file); core:sim's build file now checks it depends only on core:model and core:common.
                           Messages (JSON through Wire: encode, decodeClient / decodeServer -> null for text that isn't
                           one; sealed kinds in `type`): ClientMessage Hello(gameVersion, protocolVersion, deviceId,
                           password?), Act(action, seq), Chat(ChatMessage), Bye; ServerMessage Welcome(worldId, worldName,
                           you: player id or null on a first visit, state), Refused(RefusedReason Full | OtherVersion(host:
                           Versions) | WrongPassword | Banned | NoPassword), Accepted(seq, ActResult: the Outcome without
                           its state; toOutcome(state), Outcome.toActResult / toReply(seq)), Rejected(seq, Rejection),
                           StateChanged(state: the full state in v1, ~32 KB for a new server world), Chat(from, message),
                           Bye. PROTOCOL_VERSION 1, DEFAULT_PORT 4040. core:sim's Action and Rejection (and GiftResult,
                           HeartEventResult, DateResult, WeddingResult, NewFind) are @Serializable: every new action or
                           refusal needs @Serializable (EveryActionTest builds each subtype by reflection and fails
                           without it). joinCheck(hello, Versions): any version difference is OtherVersion;
                           joinCheck(hello, HostInfo(versions, password?), state): version, Banned, NoPassword /
                           WrongPassword, Full (humans >= maxPlayers; a device already playing always comes back).
                           Chat (D-1004): ChatId (5 emotes, 6 phrases; never text), ChatMessage(id, item?, quality?,
                           price?), chatRefusal (SELLING needs a catalog item, a quality and a price > 0, the rest none),
                           ChatLimiter (one line every 2 s a player; time passed in, immutable: refusal / sent / forget).
                           JoinLink(host, port, worldId, version): format / parse `ctl://join?h=&p=&w=&v=`, values
                           percent-encoded, any other key (a password) refused
                           The host loop (CTL-982, HostSession.kt): HostSession(start, HostConfig(worldId, worldName, versions,
                           password?, dayTimer DayTimer OFF / TEN / TWENTY / THIRTY, reconnectMillis 30 s), WorldStore) holds the
                           world on a core:ai Table; each call returns Outgoing(to device, ServerMessage) and takes `now` millis (no
                           clock reads; not thread-safe: the transport calls it serially). onHello -> Welcome / Refused (joinCheck);
                           an away player's hello sends SetAway(false), its away nights in Welcome.awayNights. onAct: only the
                           device's own player (SetHost / TimeUp and JoinWorld / SetAway naming another device are Rejection.NotYours,
                           the host's only; no player yet: only JoinWorld, else NoSuchDevice), Accepted / Rejected to the sender,
                           StateChanged to every device. onChat: chatRefusal + ChatLimiter, relayed to every device (sender too),
                           never applied or saved. onDisconnect keeps the player for the grace; onTick past it sends SetAway(true);
                           Bye is away at once. The day timer starts when the first human sleeps, ServerMessage.TimerWarning
                           (millisLeft, waitingFor) once at 2 min left, TimeUp for every dayWaitsFor player at the end. After each
                           night WorldStore.save, then the neighbours' morning (core:ai Neighbors), only while the world has a human
                           LAN discovery (CTL-984, D-1002; Announcement.kt, GamesNearby.kt, Discovery.kt): Announcement (worldId,
                           worldName, hostName, players, maxPlayers, gameVersion, protocolVersion, password on / off, port, app
                           "cutetownlife"; texts capped 32 / 24 / 16 chars, no control chars, fitName; encode / decode as UTF-8
                           JSON, ≤ MAX_ANNOUNCEMENT_BYTES 512, unknown keys ignored, decode never throws), tagFor(local Versions):
                           NearbyTag NeedsVersion, Full, Password (the first two not joinable), null = open. GamesNearby
                           (immutable, time passed in): heard(Heard(address, announcement), now) adds or refreshes a host address
                           and game port, list(now) / expired(now) drop it NEARBY_EXPIRES_MILLIS 5 s after its last announcement;
                           gamesNearby(heard, now) the list as a Flow (expiry ticks once a second). expect object Discovery:
                           announce(current, port = DISCOVERY_PORT 4041, address = 255.255.255.255) once a second until cancelled,
                           listen(port): Flow<Heard>; desktop (and the server) plain UDP broadcast (SO_REUSEADDR); Android and iOS
                           stubs (available false) until sprint 24
                           Transport (CTL-985, Transport.kt): send(ClientMessage), incoming: Flow<ServerMessage> (one collector; ends
                           when the connection closes), suspend close(). LoopbackHost(session, now, onChange): a HostSession in this
                           process; connect() gives a Transport per local device, Outgoing routed by device, one call at a time (a
                           lock); tick(), drop(device) (a network drop), kick(device) (Bye, then onBye), stop() (Bye to all, no new
                           connections), read { session }
                           Where players stand (CTL-989): ClientMessage.Moved(PlayerSpot(map, x, y)) (a tile); HostSession.onMoved keeps
                           the last spot a player (lastSpots, never saved) and passes ServerMessage.Moved(playerId, spot) to every other
                           device; Welcome.spots carries them all
core/saves               ✓ source: SaveStore (okio), 3 slots as slot-N/ under SaveLocation (lastSaved(): the slot
                           written last, kept in last-slot beside them) (Android filesDir/saves,
                           iOS Application Support/saves, desktop ~/.cutetownlife/saves): world.json (SaveCodec,
                           versioned, migrations) + slot.json (SlotInfo, the slot card). Atomic writes (tmp, fsync,
                           rename); the previous good world kept as world.json.bak and loaded when world.json doesn't
                           decode (LoadResult says so; never throws). exportSlot / importSlot: one stored zip; peek reads an exported file's card (CTL-816).
                           SettingsStore (CTL-815): the device settings (core:model DeviceSettings: largeText, leftHanded,
                           highContrast, uiScale AUTO/X2/X3/X4 with UiScale.fitting(height), fullscreen) as settings.json
                           beside the slots; atomic write, missing or unreadable -> defaults, never throws.
                           PhotoStore (CTL-953): a photo's PNG as slot-N/photos/<id>.png, atomic writes, read, delete (a missing file counts as deleted)
                           May depend only on core:sim (checked in its build file); tests use okio's FakeFileSystem
                           The late-game save (CTL-1037): desktopTest LateGameSaveTest builds one world with every optional
                           system in use (its comment lists them; add the next system there), round-trips it through
                           SaveCodec and SaveStore; `-PwriteLateGame=true` writes saves/late-game-v<N>.json. OldSaveTest's
                           theLateGameSaveLoads loads late-game-v92.json: every later save version must migrate it
core/database              source: Room (collections book, notification schedule)
core/datastore             source: preferences
core/data                ✓ repositories; interfaces public, impls internal (dataModule). PhotoRepository (CTL-953): save / read / delete a
                           photo's PNG by (slot, id) over core:saves' PhotoStore (FakePhotoRepository in core:testing). GameRepository (CTL-504): the
                           running game as a StateFlow, actions through reduce on one serial dispatcher, the neighbors'
                           day each morning (when any is still awake), the night's NightSummary once on `nights`, autosave
                           after each night; newGame (until sprint 6: farmer "Juan" in "Bagong Nayon"), open, save,
                           close. RunningGame.saved (SavedAt: date and clock of what the slot holds, CTL-814). RunningGame.neighborSteps (CTL-877): today's
                           AI-neighbor actions as NeighborStep(playerId, from, until, action), written by core:ai's StepLog (a
                           GameTable that only watches) each morning; empty for a save opened after the neighbors played. SavesRepository: the 3 slots (SaveSlot, SlotCard) and the last saved (Continue), delete; exportFile / readSaveFile / importFile (CTL-816: a save file as bytes; never imports over the game in play).
                           CTL-607: newGame(slot, NewGame(name, village, role, look)); RunningGame.look (layer ids) and
                           .tutorial (TutorialProgress: tips seen, skipped, the guide's read days, CTL-857), kept in slot.json with the portrait layers;
                           updateTutorial saves it
                           SettingsRepository (CTL-815): settings as a StateFlow<DeviceSettings>, update { } stores them
                           CTL-974: GameRepository.updateLook(look) replaces the running game's look and saves it (slot.json's portrait
                           layers); FakeGameRepository too
                           Playing together (CTL-985, ServerGames.kt, DefaultServerGames.kt; core:data depends on core:netplay, features
                           see only core:data's types): SettingsRepository.deviceId() (DeviceSettings.deviceId, 32 hex made once and kept
                           in settings.json). ServerGames (dataModule; FakeServerGames in core:testing): host(slot, HostSetup(maxPlayers
                           PHONE_MAX_PLAYERS 4 / PC_MAX_PLAYERS 8, HostTimer, HostReach WIFI | ADDRESS, password?, port 4040)) ->
                           HostResult: loads the slot, binds the save's human to this device, SetHost, a HostSession behind a
                           LoopbackHost at 127.0.0.1:port (LoopbackNetwork, until CTL-993), saved into the slot each night, ticked
                           each second, and the host's own device joins through it; hosted: StateFlow<HostedGame?> (world id "w" +
                           worldSeed hex, join link, players: HostedPlayer(device, connected, pingMillis 0 / null, today PlayerToday
                           Asleep | Up(clock) | Away(helpers)), banned); kick, ban / unban (the host's Action.Ban, then a kick),
                           stopHosting (saves, Bye to all, the game ends here). join(JoinTarget.Link | Address, password?):
                           Flow<JoinState> Reaching, CheckingVersion, Loading, FirstVisit(worldName, date, players, maxPlayers,
                           residents) until makeCharacter(name, role, look, pronoun) sends JoinWorld, InWorld, or Failed(JoinFailure
                           CantReach | Full | OtherVersion | WrongPassword | NeedsPassword | Banned); passwords remembered per world id
                           for the run. A server world is a RunningGame like a solo one (DefaultGameRepository.attach: act sends Act
                           and returns the outcome on the host's next StateChanged; nights from a StateChanged's new date; save: the
                           host saves its slot, a guest true; close leaves (a host stops hosting)); RunningGame.server: ServerInfo
                           (world, hostName, youAreHost, players, dayWaitsFor, timerEndsAt from the TimerWarning, connection
                           Connected | Lost(attempt) | GaveUp | HostStopped(hostName)); a guest's slot is RunningGame.SERVER_SLOT
                           (-1). Reconnect (D-1002): a drop retries after 1, 2, 4, 8 and 15 s, act returns null while Lost, then
                           GaveUp. Real time through WallClock (SystemWallClock; tests the scheduler's). composeApp provides
                           GameVersion(AppVersion.NAME). A kick reads as HostStopped (no kick message yet)
                           CTL-987: HostedGame.address, .neighbours (HostedNeighbour: the AI players holding roles) and .log
                           (HostLogLine(atMillis, date, HostEvent): Started, Joined, CameBack, Left (never the host's own
                           connection), Slept, WentAway, Saved (the night), TimerStarted, Kicked, Banned, Unbanned; the last
                           LOG_LINES 50, diffed from each change of the session); HostedPlayer.look
                           CTL-988: join(target, password, remember) keeps a password for the world (this run) only when remember;
                           JoinTarget.Address.worldId; gamesNearby(): Flow<List<NearbyWorld>> (core:netplay's discovery behind an
                           injectable listen, NearbyStatus Open / Password / Full / NeedsVersion; a failing listener ends empty);
                           recentWorlds (core:model DeviceSettings.recentWorlds: RecentWorld, newest first, MAX_RECENT_WORLDS 5,
                           written on InWorld, refreshed on leaving); FirstVisit.hostName / people (WorldPerson: host, players, AI
                           neighbours); InWorld(kit: WelcomeKit?) after day 1 (cash, the JOIN_GRANT flow, goods, tools, plots, animals)
                           CTL-989: GameRepository.moved(map, x, y) (a server world sends ClientMessage.Moved; offline nothing) and
                           ServerInfo.spots (PlayerAt(map, x, y) by player id: where the host last saw each player);
                           GameRepository.reconnect() tries again after GaveUp. FakeGameRepository: moves, reconnects, updateServer,
                           sendNight
                           CTL-990: ServerInfo.awayNights (the Welcome's away nights, PlayerNight a night, kept until
                           GameRepository.awayNightsSeen()); FakeGameRepository: acted (every action given), refuseWith, awaySeen
                           CTL-991 (Chat.kt): GameRepository.say(ChatSaid(say: ChatSay, item?, quality?, price?)) -> ChatSent Sent |
                           TooSoon(waitMillis) (core:netplay's ChatLimiter, checked on the device) | NotConnected | Invalid (chatRefusal);
                           ChatSay mirrors core:netplay's ChatId (EMOTES, PHRASES). ServerInfo.chat: today's ChatLine(id, playerId, name,
                           event ChatEvent SAID | JOINED | LEFT, said?, atMillis, clock: this player's game clock), oldest first, at most
                           MAX_CHAT_LINES 200, cleared when the day turns; joins and leaves from the other humans' away changes. Never
                           saved. FakeGameRepository: said, sayWith, chatLine(playerId, event, said?, atMillis)
core/domain                use cases shared by 2+ features (not created yet; the feature plugin adds it once it exists)
core/designsystem        ✓ pixel-UI theme + components (CTL-503): colour tokens generated at build time from
                           docs/design/tokens.json (CtlColors, Light, Dusk and High contrast, CTL-818; Primitives; Spacing; never
                           edit them by hand, TokensTest checks them), ThemeMode.of(timeOfDay, highContrast): the
                           High-contrast HUD setting wins over the time of day (App passes it to CuteTownTheme), the type scale (CTL-874: `text`,
                           Micro 5 at 16.5 art px, sentence case, PixelText's default for every panel, sheet, card and toast,
                           never below tokens' minTextArtPx; `paragraph` with more line spacing for rules text, PixelParagraph,
                           at most maxLineArtPx wide; `body` / `label` only for buttons, chips, tabs, keycaps and the HUD:
                           feature:world's PanelTextStylesTest scans the features), PixelScale (2 dp per art px on phones;
                           desktop max(2, floor(window height / 270))), CuteTownTheme / CuteTown.colors|type|scale.
                           Components drawn in art px from the tokens: PixelPanel (Panel, Inset), PixelButton,
                           PixelProgressBar, QualityStar, ItemSlot, QuantityStepper, PriceTierChips, PixelTabs,
                           PixelToast + ToastState/ToastHost, ConfirmDialog (D-201, reusable), AdaptiveSheet (bottom in portrait, 180 px side panel in
                           landscape and on desktop (LocalDesktopSheets false: tests lay sheets out as on a phone); an optional pinned footer, CTL-808; sideWidth widens the panel, CTL-822), SegmentedChoice (CTL-815: two-or-more chips,
                           one selected; the settings' toggles), PesoGlyph. Catalog window: ./gradlew :core:designsystem:run (every mode side by side).
                           The pixel fonts (Jersey 10, Micro 5, SIL OFL; PixelFonts.bundled(), CuteTownTheme's default):
                           syncDesignResources copies docs/design/fonts into the module's resources at build time as
                           font/*.ttf and files/licenses/<font>-OFL.txt (never edit the copies)
core/render              ✓ the world on screen (CTL-505): encodePng(ImageBitmap) expect/actual (CTL-953: Android Bitmap, desktop and iOS Skia) and
                           decodePng (Png.kt); Atlas (CTL-401; Atlas.load(read) with the app's Res reader:
                           atlas.png/json and the tileset sheets farm-terrain(-wet) and interior; anything missing ->
                           placeholders, coloured boxes; CTL-910: plus every sheet atlas.json's `sheets` names,
                           Atlas.tilesetSheets, and sheet(tileset, wet) finds a tileset's by its Tileset.image, by name
                           for an older atlas), Sprite(atlas, name); TiledMap.parse (.tmj: tile layers, a
                           `tall` layer joins the depth sort, sprites, collision, doors, interactables = objects with
                           `use`, spawns, places, walkways = the `bridges` layer's rects, type bridge or pier, CTL-870);
                           CollisionGrid (a tile is blocked when a collision rect covers its centre or a tile has
                           `blocked` (every water tile, edges too: docs/design/tools/gen_water.py) and no walkway holds
                           its centre; doorAt / interactableAt); cameraOrigin (follows, clamps,
                           centres small maps); depthOrder (foot y); MapView (Canvas: flat layers cached in one image,
                           wet terrain on rainy days, or just the wetTiles given (watered plots), ground decals (CTL-706:
                           drawn with the ground, outside the depth sort, so under every actor) and map sprites with
                           `ground` (MapSprite.onGround: the bridge, the dock; CTL-870) after them, whole px per art px
                           from the design system, no smoothing, frameMs animation in Compose state; a MapSprite's
                           `frame` pins one frame, for effects that play once); FrameMeter (frame time read-out)
                           Characters (CTL-601, Character.kt): CharacterLook (Cozy People layer ids such as body/5,
                           clothes/pants-1, hair/wavy-0; drawn body → eyes → clothes → hair → acc; the saves' portrait
                           layer ids), CharacterPose (Idle = the walk's first frame, Walk, PickUp, Water, Hoe; the
                           pack's lift per pose), CharacterFacing; characterSprites() gives one MapSprite a layer
                           (char/<layer>/<animation>-<direction>), placeholder boxes without them; CharacterPortrait;
                           CharacterFigure (CTL-896: the whole idle frame, any facing);
                           Atlas.looks = atlas.json's named looks (player, pilar, teddy, carmen, rudy, mel)
                           The creator's look logic (CTL-974, CreatorLooks.kt): LookRow, creatorChoices, creatorRows, stepCreatorStyle /
                           stepCreatorColour, shared by feature:setup's creator and feature:world's next-generation look sheet
                           Palette swaps (CTL-610, Recolour.kt): Atlas.layers (creator layer id -> index sheet and
                           palette) and Atlas.creator (option groups; CharacterLook.of(creator, LookOption(family,
                           style, colour))); Atlas.prepare(look) recolours a look's creator layers once into an image
                           of its own (remember it; never per frame) -> PreparedLook, which characterSprites and
                           CharacterPortrait take; MapSprite.image/source draw from it; plain layers from the atlas
core/ui                  ✓ shared composables and labels that take core:model types (GameDate.label, dayWeekLabel
                           "Dry 14 · Sun", pesos, playTime, itemName); the skills' wording (CTL-811, SkillLines.kt; core:ui
                           depends on core:sim for it): Tunables.skillUnlocks(skill) (each unlock's level read from the
                           Tunables and the catalog: seeds by farmingLevel, gold, piglets, the wholesale discount and the
                           haggle counter's chance a level, fishing spots / rows / traps, Labor's stamina and foreman),
                           xpSources (xpPerAction, "+25% as your core skill"), Skill.title, XpAction.title;
                           the Controls key list (Controls.kt: KEYBOARD_CONTROLS, MOUSE_CONTROLS, REBINDING_LATER; the
                           pause menu's and desktop Settings'); the notice texts (CTL-858,
                           NoticeTexts.kt: Notice.text() a kind, English, wording shared with the night summary; CTL-862's
                           "Mel's birthday is tomorrow."; NoticeFrom.title,
                           subtitle, initial); what villagers say (CTL-863, VillagerLines.kt: villagerLines(id): greetings
                           clear / rainy / storm, a line per GiftReaction, again, birthday, possessive; ≤ 70 characters);
                           heart scenes (CTL-895, HeartEventTexts.kt: heartScene(id, hearts) -> HeartScene: setting,
                           2–4 opening SceneLines (SceneSpeaker VILLAGER / YOU), 2 SceneBeats (line, 2 replies, better =
                           core:sim's HeartEvent.better), closingBetter / closingOther picked by the last beat's reply,
                           closing(replies); the seven present villagers' 35 and, CTL-898, the six romance candidates' 30 (8 hints at
                           Ramon's friendship bracelets, 10 the confession), CTL-923, the last seven's 35 (friendship;
                           HeartEventTextsSeven.kt; heartScene(id, hearts, hasChild): Joy's 6 has one line in two variants,
                           feature:world passes Player.family's children), every line ≤ 70 characters);
                           date words (CTL-900, DateTexts.kt): dateScene(villagerId, place, better) -> HeartScene (a place's
                           setting, 2 opening lines, 2 beats whose better reply names something the partner loves or likes,
                           placed at core:sim's dateBetter index; the closing), DatePlace.title(), ASK_OUT_YES, askOutNo;
                           marriage words (CTL-903, MarriageTexts.kt; the six candidates): proposalScene(id, ring, where?)
                           (2 opening lines, one beat with two warm replies, better 0, the yes line as the closing, the fine
                           ring's names it, HeartScene.after = the partner's last line), weddingScene(id, place, ring, guests)
                           (Grandma Pilar as SceneSpeaker.OFFICIANT at both places: the setting and her opening count the
                           guests, her beat "Put on the band" (SceneBeat.speaker), the partner's vow as the closing, her last
                           line in after), WeddingPlace.title(), movedInLine, spouseGreeting(id, GreetingWeather),
                           choreLines(id, core:sim Chore) -> ChoreLines(asked, done, short), separationCard(id); the
                           WEDDING_TOMORROW / WEDDING_MOVED notice words. feature:world plays `after` from CTL-904
                           reporter words (CTL-942, NewsTexts.kt; core:sim's LeadKind, Page): Nora's NORA_PITCH, NORA_TAKEN,
                           NORA_QUIT, noraFiledLine(page, ledger), NORA_NOT_ENOUGH, NORA_ONE_A_DAY, BOLD_NOTE; newsFacts(kind, subject,
                           playerName, kg) -> NewsFacts ({name} {project} {kg} {villager}, capitals {NAME} {Project} {PROJECT}
                           {VILLAGER}); leadNotebookLine (" · easy"), witnessLine (Rosa's and Pilar's voices, a TIP's villager in
                           theirs: a tip each of the 20), storyHeadline(kind, bold) (bold in capitals), storyBody (two lines),
                           storyByline; the STORY_RUNS notice names the story (storyTopic); every line ≤ NEWS_MAX_LINE 70
                           collection words (CTL-945, CollectionTexts.kt; core:sim's CollectionSet): CollectionSet.title()
                           ("Crop log"), setBonusLine(set, CollectionTunables) (numbers from the tunables), entryKind(id,
                           tunables) ("Crop · 4 days to grow", "Fish · pond and river", "Mined · floors 11–20", "Dish · Cooking 4":
                           from the catalog, catch tables, the river's traps, node and floor bands, recipes), notFoundHint(id)
                           (never the name; the rarest fish "???"), firstFindToast, firstFindCard(NewFind, CollectionProgress),
                           setCompleteCard(set, tunables), Quality.title(); every line ≤ COLLECTION_MAX_LINE 70
                           Hall of Fame words (CTL-949, HallOfFameTexts.kt; core:sim's Plaque): Plaque.title() ("Gold harvest", "Every fish
                           caught", "A term as Chief", ...), earnedBy(), COMING_LATER, plaqueMorningLine ("A plaque for you at the Hall of
                           Fame: every fish caught."; also the PLAQUE_EARNED notice), plaqueWhoLine(name, date) ("Mara · Rainy 9, year 1");
                           every line ≤ HALL_MAX_LINE 70
                           QR codes (CTL-987, QrCode.kt; core:ui depends on core:designsystem for it): QrCode.encode(text, mask?)
                           -> QrMatrix (byte mode, error correction M, versions 1–7, MAX_BYTES 122; the mask by the standard's
                           penalty rules; QrCodeTest holds three reference matrices from python-qrcode), QrCodeView(text,
                           moduleArtPx 2, quietZone 4) draws whole art-px squares
                           incident and scandal words (CTL-959, DramaTexts.kt; core:sim's Politics, IncidentLevel, Theft, Evidence,
                           DramaTunables): Politics / IncidentLevel .title and .line (POLITICS_LABEL, INCIDENTS_LABEL), theftMorningLine
                           (chest or bag), THEFT_PREVENTION, sickMorningLine, seeHealerButton, FEELING_BETTER; FIND words findLine ("Mika
                           lost her camera by the river."), findTitle, findPlacePhrase, findCostLine, findDoneToast; the skim card
                           (PROJECT_FUNDS_ROW, skimCardLines naming the evidence, KEEP_IT_CLEAN, skimButton, skimToast); scandal stories
                           (scandalFacts / newsFacts(project, pesos), NewsFacts.pesos; storyHeadline / storyBody(strong): fair "Questions
                           over ₱1,500 from the road repair fund", strong "Chief Rosa skimmed ₱1,500 from the ..."; scandalStrong,
                           NORA_BYLINE, HEARING_TONIGHT), evidence (Evidence.title, scandalEvidenceLine, scandalEvidenceToast, NO_RECEIPT,
                           USE_AS_EVIDENCE, WONT_RUN_AGAIN), hearingScene(project, pesos, fine, strong) (a HeartScene, one reply "Pay back
                           and the fine" / "Accept"), hearingPaidToast, hearingFairToast, scandalSalesToast; the THEFT, SICK and HEARING
                           notices and a FIND's REQUEST_EXPIRED; every line ≤ DRAMA_MAX_LINE 70
                           family words (CTL-916, FamilyTexts.kt; core:sim's Child, FamilyStage): FamilyStage.title() (Baby,
                           Child, Teen, Young adult), startFamilyCard(spouseName, FamilyTunables, adoptionFee) (the days and
                           the fee from the tunables; Not now / Have a baby / Adopt · ₱500), arrivalCard(child, adopted,
                           cribBoxed) (headline by pronoun, rename line, crib placed / boxed), childGreeting(child, stage,
                           GreetingWeather) (every stage; a baby's in brackets), childGiftLine (a GiftReaction a stage past
                           BABY, null for a baby), stageUpLine (the morning card's), needsBedNotice(name) (the NEEDS_BED
                           notice, no pronoun in its args); templates {name} {Sub} {obj} {pos}; every line ≤ 70 characters
core/notifications         local notifications (expect/actual)
core/billing               Store interface + rewarded ads
core/testing             ✓ fakes of core:data (FakeGameRepository on the real engine: neighbors go straight to bed, a
                           night autosaves, update() sets a test's state up; open() starts with the tutorial skipped
                           unless openTutorial says otherwise, newGame with a fresh one; saves, closes, failSaves;
                           FakeSavesRepository, testCard; CTL-877: playNeighbors = true plays the real brains each morning
                           and fills neighborSteps, updateSteps sets them). CTL-1035 (desktopMain): BrainPlayer(repository, role,
                           style, seed), a core:ai GameTable over GameRepository.act (runBlocking): playDay (wake, the day,
                           evening, bed; returns the nights sent), playDays(n, onNight), actedLastDay, refused. core:data's
                           desktopTest PlayedYearTest plays each role's year (seed 7, 112 days to New Year's morning) on
                           DefaultGameRepository over a FakeFileSystem SaveStore, reopening every 7 nights
feature/setup            ✓ the title and the saves screens (D-201): TitleViewModel, SavesViewModel, TitleKey, SavesKey;
                           character creation (CTL-607, D-106): CreateKey(slot), CreateViewModel: name and village
                           (core:common's Names), the look from the atlas's creator (style and colour per option
                           group, starting at the "player" look; none without a creator), the role (5, Fisher from
                           CTL-705; Student coming soon); New game on the title or the saves opens it. SetupResources (the
                           app's Res) reads atlas.json
feature/world            ✓ the world screen (CTL-506, D-103): WorldKey(slot), WorldViewModel, WorldRoute; maps through
                           WorldResources (the app's Res). Walking: floating joystick (touch, left half; right half and the context button bottom-left when left-handed, CTL-815), tap or click
                           to walk (findPath: A* on the CollisionGrid), WASD / arrows; the player and the shopkeepers
                           drawn from their Cozy People looks (CTL-601: walk frames facing the last move, idle still); one Walk(1) per 6 tiles crossed
                           (WorldAction.Moved per tile, never per frame); doors change maps (your house: house-1, house-2
                           after upgrade 1). HUD: clock, date, weather, wallet, stamina, phone, hotbar (phone, bag and
                           slots toast "coming soon"). Context button: inReach (nearest thing or door within a tile);
                           Sleep (bed, or the house door from 18:00) ends the day, the night card shows the totals,
                           you wake at home; passing out asks Healer or Rest
                           The pause menu (CTL-814, D-802; Pause.kt, PauseViews.kt): WorldAction.Back (Esc, and the
                           system Back that App's NavDisplay forwards as WorldRoute's backPresses) goes back from the
                           Controls list, closes a prompt or sheet, resumes, else opens the menu (also a long press on the
                           HUD clock); never over a haggle, a cave-in, the pass-out choice or the night summary. Paused
                           (scrim overlay/scrim): Resume, Settings (WorldRoute's onOpenSettings: SettingsKey(fromGame) over the
                           menu, CTL-815), Controls (F1 anywhere),
                           Save and quit (GameRepository.save, then close and the title; a failed save stays), Quit to
                           desktop (App's onQuit, desktop only), "Saved Year 1, Dry 14, 06:40" from RunningGame.saved;
                           every other action waits while it is open
                           The farm (CTL-602, Farming.kt): the village's 30 plot objects (`use: plot`, `plot: N` =
                           player.plots[N]; gen_village.py), only leased ones show; the plot in reach is the tile in
                           front (facing = the last step), else the 8 around; D-603's verbs (Harvest, Pick early with
                           the hoe on a typhoon warning, Water with the can, Plant) or the reason (Too tired, Too
                           late, Needs can, Watered, No seeds) on a Disabled button, a tap toasts the numbers; costs
                           from the engine (worn tools +20%); Plant opens the seed picker (D-104); a tap on a plot
                           beside you acts; crops are walk-through (CTL-989); a crop draws as `crop/<id>/<stage>` (CTL-612:
                           CROP_STAGES 6, the seeds then the pack's 5 frames, by grown %, the last only when ripe;
                           `-wet` on a watered day; sprites.json lists them, CropStagesTest checks every catalog crop); `soil/tilled` (CTL-706)
                           under every leased plot as a ground decal, the plot outlines only while the atlas lacks it
                           (tilled means leased: the engine has no tilling); floats (D-601) and effect strips (D-602)
                           from the player before and after; the hotbar shows each tool's condition (D-401)
                           The counters (CTL-603, Shops.kt): a map object `use: shop`, `shop: WHOLESALE_MARKET` or
                           `HARDWARE_STORE`; the shopkeeper (Rudy, Teddy; D-702) stands at the room's `clerk` spawn
                           while the engine's hours are open, else the button says Closed and a tap toasts the closed
                           line; the talk box (Shop, Bye; D-701), then the sheet: wholesale Buy / Sell at the engine's
                           prices and totals (hours line, event chip and price arrows, D-403), the Hardware Store's
                           Tools / Stall / House with "N days of income" (D-402); refusals toast the engine's reason
                           Your stall (CTL-604, Selling.kt, StallViews.kt): a map object `use: stall` (the village's on
                           the plaza; placeholder art); the sheet shows the buyer wave, what is on display and sold so
                           far, your board orders, the bag's goods (up to the day's display room), Cheap / Fair /
                           Premium with the day's ≈ price, Stock, and Tend (30 min for a haggler); the haggle prompt
                           (Accept, Counter, Decline) freezes walking until answered
                           The night (CTL-605, Nights.kt, NightViews.kt): a pass-out screen first (D-206: the
                           engine's healer fee, Tunables.healerFee, or Rest), then the night summary (D-105: stall
                           sales, tax and rent, the day's other flows and their total = the day's change in money,
                           goods back or spoiled, XP, level-ups and regulars since the day started, storm warnings,
                           cash now, tomorrow, the wake line), then the morning card (D-604: date and weekday,
                           weather, at most 3 lines; a season's first day gets the season card); the first step or
                           a tap puts it away. Bed after midnight asks first, and before 18:00 too (CTL-876: "Sleep now? The rest of the
                           day is skipped.", Sleep / Not yet; sleepAsks, EARLY_SLEEP, SleepQuestion); a toast at 01:30. One walking lock,
                           WorldUiState.holdsWalking (CTL-869: night cards, talk, haggle, cast, shift, cave, pause);
                           the Walker's gestures are keyed on its WalkState, new each arrival (same map too)
                           Eating (CTL-606, Eating.kt, EatingViews.kt): Mel's counter in the eatery room (`shop:
                           EATERY`; the talk box says Menu), the menu sheet (dish, +stamina, price; Eat here · ₱N or
                           Take away), the bag sheet's Food tab (the bag button; other tabs later); the 4th meal asks
                           first (Not now / Eat anyway); "+N stamina" floats over the player, "Meals today: N of 3"
                           The tutorial (CTL-607, Tutorial.kt, TutorialViews.kt): the player drawn in the look made at
                           creation; Grandma Pilar's tips (TutorialStep, each on its play day, once: day 1 moving, the
                           context button, eating, the goals; 2 spoilage, the stall; 3 the market; 4 storm warnings;
                           5 the town project), above the hotbar, never over a night card, Skip tutorial asks first;
                           the HUD's goal chip under the clock opens the goals panel; all three met claims the gift"
                           Fishing (CTL-705, D-1101, Fishing.kt, FishingViews.kt): map objects `use: fish` with `spot:
                           POND | RIVER` (the village's pond and river, gen_village.py) and `use: traps` (the river's
                           west bank); the D-603 target is the water tile in front; Fish or the engine's refusal
                           (castRefusal: no rod or license, the level, the bangka, the hours; then Too late, Too tired);
                           a cast plays the wait, the bite and the timing bar in Compose state (timingScore: 100 in the
                           middle) and sends nothing until Reel in (the context button or E) sends Cast(spot,
                           Score(n)) or Auto sends AUTO (a miss sends 0); a bite shows the catch card (Cast again),
                           none a toast. Traps sheet (trapRefusal; Set trap, Collect); the rod on the hotbar; the
                           Hardware Store's Tools tab has the rod's rows and the crab trap (Fishing 5)
                           The cooperative's counter (CTL-707, Cooperative.kt): `shop: COOP_ANIMALS`, Carmen at the
                           `clerk-animals` spawn (Counter.clerkSpawn) in the engine's cooperative hours; its sheet sells
                           bait only until sprint 8's animals (price after inflation, stepper, Buy -> BuyBait; the engine
                           refuses what the cash can't cover); the timing panel says how much bait the bag holds
                           The quarry (CTL-804, Quarry.kt, QuarryViews.kt): map objects `use: stop` (the jeep stop in the village, the exit
                           in the quarry: Travel opens the trip sheet, Jeep ₱25 / 40 min or Walk free / 60 min, the engine's
                           GoToQuarry / LeaveQuarry; the map changes with it: `quarry.tmj`, spawn `arrive`, back at `stop-door`),
                           `use: rock` with `node` 0..9 (Break = MineNode; the first `nodesToday` rocks are hidden and
                           drawn as actors, never counted here), `use: cart` (Storage sheet: Take, Deliver ₱20 per 50 kg) and the
                           village hall's `chief-desk` (Permits: the quarry pass sheet). HUD chips "Rocks today N of 10" and
                           "Carry N / 20 kg" while in the quarry; a swing over the carry toasts "Bag full" (the engine put the rest
                           in storage). The stop is Disabled with the reason (No road / No pass / Hurt). The backpack row is on the
                           Hardware Store's Tools tab once the road is built or the pass held. `docs/design/tools/gen_quarry.py`
                           writes quarry.tmj and adds the stop to village-v1.tmj (placeholder art: no tiles, sprites by name)
                           The cave (CTL-805, Cave.kt, CaveViews.kt, D-1103): the quarry's `use: cave` mouth (Enter -> the cave
                           sheet: Floor 1 and the elevator floors reached, gear, the world's danger line; Closed on typhoon
                           days, Hurt) -> EnterCave; in the cave WorldUiState.cave (CaveUi from the engine's caveFloor: rocks,
                           the ladder only under a broken rock, the "Floor N · M rocks left" chip, safe today) replaces the
                           context button's target (Break = MineRock, Down = DescendLadder once a ladder showed) and "Back up"
                           = LeaveCave; a pending warning (CaveInUi) freezes walking and the VM drops every action but
                           StepBack / ShoreUp / KeepSwinging (the engine refuses the rest too); a swing that hurts (Real only)
                           shows InjuryCard (dropped ore, Health Worker = TreatInjury, Rest a day) and wakes the player in the
                           village at the stop. Floor art is placeholder (coloured squares) until the atlas has cave tiles.
                           CTL-964: the mouth's chips wrap in rows of five ("Start at floor:", numbers; caveFloorRows) to 40;
                           from DEEP_FLOOR 21 (CaveUi.deep) rocks draw `Cave/Deep rock` under overlay/scrim at 20%; floor 40
                           never shows a ladder and its chip adds "· Bottom"; the forge's empty line names gold ore; the
                           jeweler's note becomes "Gems and gold come from floors 21–40 too." on both tabs once
                           reachedDeepFloors (in the cave there, an elevator past 21, a rock broken there, or a deep-only find)
                           Using ore (CTL-806, Ore.kt, OreViews.kt, D-1104): map objects `use: blacksmith` (Ramon's forge,
                           Smelt: a row per ore held, as many bars as ore, coal and cash allow -> Smelt(ore, bars); what is
                           in the furnace; the morning card's first line says the bars are in the bag), `use: junkshop`
                           (Joel) and `use: fund` (the Village Hall's records shelf; tabs Sell and Donate, Donate a
                           placeholder until the engine has gifts); the Hardware Store's fourth tab, Sell. Each sell row
                           sells all held at the engine's price (SellToHardware / SellToJunkshop / SellToFund); a fund
                           that can't pay disables the row with why. `docs/design/tools/gen_ore.py` puts the forge and
                           the junkshop beside the jeep stop (placeholder sprites) and the fund on the hall's shelf
                           Animals (CTL-808, Animals.kt, AnimalsViews.kt, D-203): Carmen's counter has tabs Animals · Feed
                           · Bait (CoopTab; Cooperative.kt): the livestock permit (BuyPermit), chick and piglet with the room
                           ("Coop 2 of 8"; BuyAnimal, at the engine's uninflated prices), feed by the kg (BuyFeed, the
                           butcher's 15% off) and the corn line; for other roles the Animals tab says "Butchers keep
                           animals". Map objects `use: coop` and `use: pen` in front of the butcher's lot
                           (`docs/design/tools/gen_animals.py`): the context button is Feed all (FeedAnimals, or
                           feedAllBlocked's reason), a tap in reach opens the AnimalsSheet (rows with fed days, fed today,
                           hearts; needs a day, feed held; "Eggs come in overnight"; Feed all pinned in the sheet's
                           footer); butchers only. The morning card's first line names the eggs laid (withEggs)
                           CTL-809: a grown animal's row has Butcher (the engine's yield, 30 min / 10 stamina) and Sell
                           live (livePrice, 5 min / 1 stamina), each Disabled with the reason; a growing one says "Ready
                           in N fed days". While an animal disease blocks the player's meat (saleBan: the event's last
                           day + 1), the sheet shows its card (Keep feeding, Not until <date>) and the live sale, the
                           stall and the wholesale rows say "Swine fever: no pork sales until <date>." The night
                           summary's Animals section: eggs laid, animals that went hungry (livestockLines)
                           Side jobs (CTL-810, Jobs.kt, JobsViews.kt, D-204): the map object `use: jobs` (the jobs board
                           west of the Village Hall door, `docs/design/tools/gen_jobs.py`, placeholder sprite); the sheet
                           (jobsBoard: clock, stamina, Labor, the worker's +15%, "Shift N of 2"; a card a job with its
                           start chips, the engine's shiftPay and shiftCost, "paid tonight"); the button is Work at a
                           start, "Wait N min, then work" (sends Wait(n) then WorkShift) before one, else Disabled with
                           why (Worked today, Next: 05:00 tomorrow, Too tired, Too late); a worked shift plays the working
                           card (Compose state, Skip), then the done card (pay tonight, stamina, Labor XP, Labor 2 / 4
                           level-up lines from the Tunables, the XP bar)
                           The skills panel (CTL-811, Skills.kt, SkillsViews.kt, D-204): the bag sheet's tabs Food ·
                           Skills (BagTab); skillsPanel: the core skill's header, eleven rows (level, "112 / 350 XP to Lv
                           3" and bar, "Got: …", "Next Lv N: …"; "not started" at 0 XP, one line), a tap opens the detail
                           (what gives its XP, the repeats rule, every unlock; Back) in place of the list. The shift's
                           level-up lines read the same skillUnlocks
                           The bank window (CTL-812, Bank.kt, BankViews.kt, D-205): `shop: COOP_BANK` in the
                           cooperative, Carmen at `clerk-bank` (clerksOn: a clerk per open counter, one Carmen; the
                           bank window wins), 08:00–17:00; tabs Save · Withdraw · Loan (BankTab, bankSheet): cash and
                           savings, the amount (−/+100, ₱500 / ₱1,500 / All), the after lines, the warning when cash
                           after a deposit won't cover tonight's loan payment and stall rent (tonightsBills); the loan's
                           sizes up to loanLimit, nightly payment, total and interest, Borrow, or the running loan's
                           progress; the morning card's first line after a missed payment (withMissedPayment)
                           Storms (CTL-813, Storms.kt, StormViews.kt, D-206): WeatherIcon.Storm on a storm day (HUD and
                           morning card; the ground is wet then too, HudUi.wet); the landfall card (landfallCard: your
                           field's crops and the loss, hens and happiness, the village) after the night summary and before
                           the morning card, once a landfall (OK, a tap or the first step); the night summary's warning adds
                           stormAdvice (Tunables' early-harvest numbers); weatherFx (outdoor maps only, OUTDOOR_MAPS, none in
                           the cave): rain light, or heavy rain + wind with leaves, splashes and puddles at fxSpots (seeded
                           by the day, open ground), the Dusk world tint on typhoon days; drawn above the actors by
                           WeatherFxLayer (Compose clock), puddles as ground decals; missing FX sprites draw nothing
                           The phone (CTL-819, D-202; Phone.kt, PhoneViews.kt): the phone button or Tab opens the phone
                           sheet (AdaptiveSheet; WorldUiState.phone: PhoneSheet.Home or .Paper): the home's title
                           ("Dry 9 · Year 1 · 5:00"), six app tiles (PhoneApp; only the Village Daily opens, the rest
                           muted, "Coming soon"), Today (storm warnings, the running event's chip); the Village Daily
                           (Back to home): tomorrow's weather from the forecast, storm warnings, Market today (each crop's
                           wholesaleMiddle and the change vs yesterdayMiddle(id)), News (the night's event news, festival
                           days). Unread: the VM's day the paper was read (not saved): the tile's NEW badge and the
                           phone button's glow (WorldUiState.phoneGlow) until it is opened, again each morning
                           The Map app (CTL-820, PhoneMap.kt, PhoneMapViews.kt; PhoneSheet.MapApp): village-v1.tmj drawn
                           small (flat colours by place kind, collision rects as buildings; placeholder), the `places` as
                           chips (a tap on the map or a chip: SelectMapPlace), a red pin at you (in a room: the village
                           side of its door; none in the quarry). The card: "Market · open 5:00 to 10:00" or "Closed now
                           · opens 8:00 [tomorrow]" from the counters' hours (Market, Hardware Store, Eatery, Cooperative;
                           other places the name only), "N min walk" (findPath to a door in the place, else its nearest
                           walkable tile, at TILES_PER_WALK_MINUTE), the plaza's "N stalls open now" during buyer waves
                           The Calendar app (CTL-822, D-301; PhoneCalendar.kt, PhoneCalendarViews.kt; PhoneSheet.CalendarApp):
                           the home's second tile (3 x 3 grid, empty cells after the seventh; its badge counts today's
                           entries); `<` season `>` from this season to three on (PageCalendar), Mo–Su, 28 cells with up to
                           two markers (Mark/Festival, Mark/Payday, Mark/Storm from the atlas, glyphs without it; festivals
                           only with economy events on), past shaded, today outlined, SelectCalendarDay's detail: festival,
                           payday, storm warning, land tax on day 28 (landTax now), the player's board orders' and signed
                           contracts' last days and the loan's last payment; "Next payday: …". Wide (the side panel at
                           CALENDAR_SIDE_WIDTH, AdaptiveSheet's sideWidth): grid left, detail right. CTL-864: Mark/Birthday
                           on present villagers' birthdays (met or not), the detail "Mel's birthday" and "Loves …" once
                           seen. No school yet
                           The marketplace board (CTL-823, D-302; MarketBoard.kt, MarketBoardViews.kt): the map object
                           `use: board` on the Village Hall's west wall (`docs/design/tools/gen_board.py`, run after
                           gen_interior.py; placeholder sprite `board/notice`), no hours, nothing sent to look. The sheet
                           (WorldUiState.board from boardView: tab, filter, each card's stepper, the Post form): tabs Orders ·
                           Post · Mine (Contracts CTL-826); Orders: chips All / Selling / Buying, a card per other player's
                           order (Sells / Wants, who, days left, price, the wholesale quote beside it), the stepper up to
                           fillMax (what is left that keeps past tonight, CTL-853, and the cash, or the bag) and Buy / Sell -> FillOrder; Mine: own orders,
                           Take down asks (WorldUiState.takeDown, ConfirmDialog) -> CancelOrder. Post (CTL-824, postSheet / PostForm): I sell
                           (bag goods the market trades, amount and qualities) / I want (every traded good), chips; amount
                           (I sell up to the bag, I want up to wantMax: cash for quantity × price + boardFee); price from
                           wholesaleMidPrice, clamped to the band (priceBand: boardMin/MaxPricePercent, "Allowed ₱N to ₱M");
                           days 1 / 3 / 7; "Earns ₱N if all of it sells" / "Holds ₱N until filled", the fee line,
                           Post · fee ₱N -> PostOrder, then Mine The night summary's
                           PLAYER_TO_PLAYER and BOARD_PURCHASES lines read "Board sales" and "Board purchases"
                           Contracts (CTL-826, BoardContracts.kt, BoardContractsViews.kt): the board's tabs Orders · Post ·
                           Contracts · Mine (the tab row scrolls on phones); Contracts: the slots line, open offers to anyone
                           or to you (a card each: terms, first delivery, fee and who pays it, the penalty line, a kg-a-night
                           stepper from contractMinPartKg to the offer: Sign / Sign part -> AcceptContract(id, part)), Offer a
                           contract (ContractsView.offering: OfferForm, I buy / I deliver, good, kg a night, price in the
                           board's band, nights contractMinDays..contractMaxDays, starts in 1..contractMaxStartDays, open to
                           anyone -> OfferContract); Mine lists the player's contracts too (MyContractCard: nights, delivered,
                           tonight's delivery against the bag; Cancel only before the first delivery -> CancelContract); full
                           slots (maxContractsPerPlayer a side) disable Sign and Offer with why. The night summary's contract
                           lines come from PlayerNight.contracts (core:sim ContractNight, each contract's night for the seller
                           and the buyer): "Contract: delivered 6 kg tomato", "Contract: short 2 kg tomato · penalty"
                           The Market board app (CTL-825, D-302; PhoneMarket.kt, PhoneMarketViews.kt; PhoneSheet.MarketApp):
                           the phone's Market board tile; tabs Prices · Orders (SelectMarketTab). Prices: a row per good the
                           wholesale market trades (priceRows: crops, eggs, meat, fish), today's wholesaleMiddle, a 7-bar chart
                           from middleHistory (today's bar is the live middle; BarTone Up `status/positive`, Down `status/danger`
                           by today vs yesterdayMiddle, else `inset/border`) and the change; a tap (SelectMarketGood) opens the
                           large chart with a weekday and price a bar, Back / Esc to the list first, then home; "Tomorrow's prices
                           · Business 4" is a locked row. Orders: every order on the board as a read-only PhoneOrderCard (no
                           stepper, no button) and "Post and fill orders at the Village Hall board"
                           The house ladder (CTL-828, D-804; House.kt): the Hardware Store's House tab lists upgrade 1,
                           upgrade 2 (Buy · ₱80,000, or Disabled "Needs upgrade 1") and the mansion ("Later"); an
                           upgrade shows from the next morning (builtHouse: the day's start), when the morning card's
                           first line says "The builders finished overnight. Your house is bigger now."; the village map
                           (withHouse) swaps the house sprite (upgraded_sprite, _2), re-centres it and its collider, and
                           moves the door (upgraded_door_x_2); the door leads to house-1 / house-2 / house-3
                           The Bank app (CTL-827, D-205; PhoneBank.kt, PhoneBankViews.kt; PhoneSheet.BankApp): read only:
                           cash, savings, "Interest: 2% of the lowest savings this season, paid on <season> 28" and the
                           amount so far (savingsInterest of the lowest), the loan (amount, nightly payment, a bar of nights
                           paid, what's left) or "No loan", credit N / 10 (amber below 10, red below goodCreditScore), debt
                           (red above 0); Deposit / Withdraw disabled with the counter's hours. The morning after a missed
                           payment (the VM's MissedPayment from the night, not saved) a red card on top
                           Crop insurance (CTL-847, Bank.kt InsurePart): the bank window's fourth tab Insure (the tab row
                           scrolls to the chosen tab on phones): "Covers Rainy · Year 1", "₱180 a plot · 4 plots · ₱720"
                           (the engine's inflated premiumPerPlot for the season × plots leased), what it pays back, "Until
                           Rainy 3", the engine's insuranceRefusal as the status line (insuranceRefusalLine; Buy disabled),
                           Buy · ₱N -> BuyCropInsurance; once bought "Insured for this season". The payout reads "Insurance
                           pays ₱N tonight" on the landfall card and "Insurance paid" in the next night summary
                           Furniture (CTL-855, D-805; Furniture.kt): the Hardware Store's fifth tab Furniture (after House;
                           the tab row scrolls on phones): a row a kind for sale, cheapest first (picture, name, "2 × 1 ·
                           Owned N", price after inflation, days of income, Buy · ₱N -> BuyFurniture; "In your box" while
                           bought pieces wait). Your house (the map of Player.furniture.room) is drawn from the placements
                           (TiledMap.withFurniture): the maps' `movable` objects and their colliders give way to each piece's
                           `interior/` sprite on its footprint (MapSprite.flipped mirrors it), the footprint blocks walking,
                           the bed keeps `use: sleep` and a chest `storage` where they stand, and the `wake` spawn moves to the
                           first free tile beside the bed
                           Decorate mode (CTL-856, D-805; Decorate.kt, DecorateViews.kt): the Decorate button under the wallet
                           (WorldUiState.canDecorate: your own house, no talk box or sheet; desktop F) opens WorldUiState.decorate
                           (DecorateUi: the room without the piece in hand, the floor grid, the box, HeldPiece); HUD and player
                           hidden, the room zoomed out to fit (never below 1 dp an art px, panning to the piece otherwise).
                           TakeFromBox / DecorateTap (picks a placed piece up, or places) / HoverPiece (once a tile; the drag
                           stays in Compose state) / FlipPiece (R) / PlacePiece / StorePiece (right-click); green and red are
                           the engine's placementRefusal, a red Place toasts it; Store Disabled for the bed and the last chest;
                           only PlaceFurniture / MoveFurniture / StoreFurniture reach the engine. Done (CloseDecorate; Esc and
                           Back first) drops a piece in hand and redraws the room (a piece on the player sends them to `wake`).
                           The morning card's first line when the night boxed furniture (FURNITURE_BOXED_LINE)
                           Today (CTL-880, Today.kt, TodayViews.kt, PhoneToday.kt): the HUD's Today chip under the clock
                           ("Today 1/3", "Today ✓"; was the first-season "Goals 1/3") opens the Today sheet (todayFor:
                           a row per goal: label, where to go, progress bar, reward; the bonus line; in the first season
                           Pilar's goals and gift under it). The VM claims a finished goal at once (ClaimDailyGoal; not
                           asleep, before the wake choice or over a cave-in) and toasts it. The phone home's "Today in
                           the village" card (villageToday: open requests and one due today, birthdays, a festival,
                           payday, the biggest price rise ≥ 20% vs yesterday, a contract due tonight; at most 5 lines;
                           "A quiet day in the village.")
                           The Village Guide app (CTL-857, D-106; PhoneGuide.kt, PhoneGuideViews.kt; PhoneSheet.GuideApp):
                           a row per tutorial day (TutorialStep's days, GUIDE_DAYS): "Day 1 · Getting around" New / Read,
                           or "Day 4" Locked until that play day (a skipped tutorial fills it too); OpenGuideDay(day)
                           shows the day's tips (tipLines, Pilar's portrait) and saves it read in
                           TutorialProgress.guideRead (slot.json guideRead); Back / Esc to the list first, then home; the
                           tile's NEW while a reached day is unread
                           The Messages app (CTL-858, D-302; PhoneMessages.kt, PhoneMessagesViews.kt; PhoneSheet.MessagesApp): a thread a
                           sender with notices (NoticeFrom: Village Hall "V", Cooperative "C"; avatar colour from the status tokens),
                           newest first; the list row: name, the newest notice's day, its text, unread rows in selected/*; a thread:
                           "Notices from the Village Hall", left-side bubbles under day separators, newest at the bottom, no reply
                           row. OpenMessagesThread(from) selects it and sends ReadNotices(from) (only when something is unread);
                           CloseMessagesThread / Back go to the list first, then home. Wide (the side panel at MESSAGES_SIDE_WIDTH):
                           threads left, the conversation right (the first thread until one is picked). The home's Messages tile
                           badge counts unread notices (null at 0) and "Today" shows the newest notice dated today
                           (PhoneHome.message). Empty: "No messages yet."
                           The People app (CTL-864, D-704; PhonePeople.kt, PhonePeopleViews.kt; PhoneSheet.PeopleApp): the
                           home's eighth tile; tabs All · Shops (SHOPKEEPERS) · AI ("AI neighbours come later."); a row per
                           met villager (portrait, name, role, birthday, "N of 10" and the bar); empty "Talk to people to
                           meet them." OpenPerson(id) opens the profile (Back / Esc to the list first, then home): gifts
                           seen (loves / likes / dislikes), "Gift given today", their day from THEIR_DAY_HEARTS (2): each
                           stop away from home today (scheduleOf, "At the Hardware Store, 8:00 to 12:00"), heart events
                           2..10 locked "Coming later". The morning card names a met villager's birthday (birthdayLines)
                           Heart events on screen (CTL-896, D-1302; HeartScenes.kt, HeartSceneViews.kt): TalkUi.heart
                           (HeartOfferUi: "Teddy looks like he wants to talk.", Spend time · 30 min on its own row, Disabled
                           "Too late") while core:sim's heartEventDue has one, none played today and core:ui has its words;
                           StartHeartScene sets WorldUiState.heartScene (HeartSceneUi: core:ui's HeartScene, SceneTint Day /
                           Sunset from 17:00 / Dusk from 19:00): HUD and hotbar hide, holdsWalking, no pause, other actions
                           wait (inHeartScene); HeartSceneView draws the tint, the setting band, both CharacterFigures and the
                           text box; the line and replies are Compose state (HeartSceneRun, shownAt: opening, a step a beat,
                           the closing that answers the last reply), tap / E / Space / Enter goes on, 1 / 2 reply; past the
                           closing FinishHeartScene(replies) -> PlayHeartEvent, TalkUi.spent ("+0.8 hearts", the love
                           bubble) and "Spent time with Teddy"; Back asks "Leave the scene?" (ConfirmLeaveScene, nothing
                           sent). The People profile's heart events: Seen, Next, "At 6 hearts" (heartEventRows)
                           Talk and gifts (CTL-863, D-701 to D-703; Talk.kt, TalkViews.kt, Villagers.kt): one talk box for
                           every present villager (TalkUi: portrait look, name, role, "N of 10" hearts and a bar to the
                           next, the line, Gift unless gifted today, Shop / Menu only at a counter, Bye). Counter owners
                           (Shopkeeper.villagerId: rudy, teddy, mel, carmen) at their counters; Grandma Pilar at
                           the village's `pilar` spawn, Ramon at `ramon` and Joel at `joel`, as their schedules say
                           (CTL-878, below; standingOn; in clerks with standing = true; they don't block walking;
                           docs/design/tools/gen_villagers.py). In reach an
                           open counter or a standing villager reads Verb.Talk (a tap beside one talks); opening the box
                           sends Action.Talk once a day. Gift opens the GiftPicker ("A gift for <name>", tabs Goods / Food
                           / Mining / Tools, a cell per item and quality, tools Disabled, the birthday banner, the seen
                           line) -> GiveGift; the reaction (ReactionUi: Emote/Love | Smile | Flat | Frown popped 1.5 s
                           over their head by EmoteBubble, "+0.8" / "−1" hearts, their reaction line) shows in the box.
                           The words are core:ui's VillagerLines
                           The six romance candidates (CTL-897): Dante, Ivy, Paolo, Celine, Raf and Mika walk their days
                           too (SCHEDULED_VILLAGERS after the seven; Haunt DANTE_POST, IVY_POST, CELINE_POST, LIBRARY,
                           BRIDGE at the village spawns dante, ivy, celine, library, bridge; MARKET_HALL a visit to the
                           market room, no counter; homes home-<id>, gen_schedules.py); they talk and take gifts (core:ui
                           VillagerLines), no Shop button; their heart events are data in core:sim, the words core:ui's (CTL-898)
                           The last seven (CTL-922): Rosa, Ben, Lita, Tomas, Iris, Joy and Nora after the six (SCHEDULED_VILLAGERS, 20);
                           Haunt CHIEF (the hall's `chief` spawn, Haunt.roomSpawn; the desk's Permits button wins), LITA_POST,
                           WATCH (Tomas from 18:00 to the day's end, rain or festival), JOY_POST (DayKind.schoolDay: isSchoolDay),
                           PLAYGROUND (Dest.place: the `Playground` place's walkable tile nearest its centre); spawns lita, tomas,
                           joy and home-<id> are placeholders on village-v1 for Nhick
                           Dating on screen (CTL-900, D-1302; Dating.kt, DatingViews.kt): Ramon's sheet has tabs Smelt · Jewelry
                           (ForgeTab; jewelrySheet: the bracelet, Buy · ₱250 -> BuyBracelet, Make · 1 quartz + ₱60 ->
                           MakeBracelet, Disabled "Mining 2" / "No quartz" / cash / closed). Give of jewelry to a candidate at
                           ≥ askOutHearts not yet the partner (asksOut) first shows WorldUiState.askOut (AskOutDialog: "Ask Ivy
                           out?", Not now / Ask her out, Villager.pronoun); a yes puts ASK_OUT_YES in the box and toasts "You and
                           Ivy are dating", DatingSomeoneElse puts askOutNo there (bracelet kept). The partner's talk box: "Dating"
                           by the hearts, "Nurse · dating you", Date in the Shop slot -> WorldUiState.dateSheet (DateSheetUi: three
                           places, "Meet at 18:00" before then, Ask · <place>, Disabled Date today / Too late / Eatery closed /
                           Not enough cash). Ask plays CTL-896's scene (HeartSceneUi.date, waitMinutes; core:ui dateScene at
                           dateBetter's indexes, Sunset tint at the riverside); past the closing Wait(n) then GoOnDate, toast
                           "Date with Ivy: hearts up". People: the partner first, "Dating you", the profile's datingLines
                           The proposal and the wedding on screen (CTL-904, D-1303; Proposal.kt, ProposalViews.kt, Wedding.kt,
                           WeddingViews.kt): the forge's Jewelry tab lists JewelrySheet.rows (bracelet, Simple / Fine ring ->
                           BuyRing, Make a simple ring -> MakeRing, Make the bands -> MakeBands, Order the bands -> OrderBands,
                           "Ordered" while Player.bandsOrder waits; Disabled with the engine's reasons). A ring given to the partner
                           at proposeHearts (proposes(): isProposing's rule) asks first (WorldUiState.propose, "Propose to Ivy?"),
                           then GiveGift and core:ui proposalScene as a HeartSceneUi (proposal = the ring; nothing sent after it),
                           toast "You and Ivy are engaged". Scenes play HeartScene.after line by line and draw SceneSpeaker.OFFICIANT
                           as Grandma Pilar (hasOfficiant). TalkUi.bond: Dating / Engaged / Married. The engaged partner's talk box
                           has Wedding -> WorldUiState.weddingSheet (place chips, the season grid with days the lead or
                           weddingDayRefusal refuses dimmed and why, the bands line, Set · Rainy 12, plaza -> SetWeddingDay).
                           CalendarMark.Wedding (Icon/Heart; in the legend only while a day is set), the Calendar's and Today's
                           "Your wedding with Ivy · 10:00, plaza". On the day Verb.Wedding wins the context button at the place
                           (the village's `Plaza` place, or the village-hall room; Disabled "From 10:00" before) -> weddingScene with
                           weddingGuests(ring) guests (weddingGuestTiles: open ground nearest the place, Ambient's rule) -> HoldWedding,
                           "Married! You both wear the wedding bands now.". The morning card's movedInLine; a moved-in spouse's
                           home is the `house-door` spawn (villagersAt(spouse)). People: the spouse first, "Married · since Rainy 12";
                           the partner's profile has Break up (ConfirmDialog) -> BreakUp. Art: Item/Fine ring (our-art v27,
                           gen_fine_ring.py)
                           Married life on screen (CTL-906, D-1303; MarriedLife.kt, MarriedLifeViews.kt): the moved-in spouse's talk
                           box greets with core:ui's spouseGreeting (greetingWeather) and has Chore in the Date slot (TalkUi.chore;
                           the engine dates only a partner) -> WorldUiState.choreSheet (ChoreSheetUi: Water the crops / Feed the
                           animals, Disabled with choreRefusal's reason "No crops planted" / "No animals", Every day / Just today,
                           "Asked: ...", "Today at 6:00" before 06:00 on a day without one done, else "Tomorrow at 6:00", Ask ->
                           SetChore; the box then says choreLines' asked). The morning card's first line from Player.morning's
                           ChoreResult (choreMorningLine: the done line and "Watered 6 plots." / "Fed 3 animals.", or the short line
                           and "Fed 1, 2 without feed."). People: the spouse's profile adds "Chore: ..." / "No chore asked" and
                           Separate -> SeparateDialog (core:ui separationCard) -> Action.Separate, toast "Ivy went back home."
                           The pet on screen (CTL-908, D-1304; Pets.kt, PetViews.kt): in your own house the pet (Player.homePet ->
                           WorldUiState.homePet: HomePetUi) stands on the first free tile in front of the placed pet bed (or beside
                           your bed, not on the wake tile, while the bed is in the box), `Pet/Cat` / `Pet/Dog` as one depth-sorted
                           still actor (never in the collision grid, never blocking; none in the village or while atPilar); the pet
                           bed's `use` is `pet` (hidden while the pet isn't home) and the pet's tile is a one-tile PET interactable.
                           Verb.Pet ("Pet", 5 min; Disabled "Cared today", a tap beside it too) opens WorldUiState.petCare (PetCareUi
                           from petCareSheet: a row per pet food in the bag, treats then fish then meat, SelectPetFood; **Feed and pet
                           · 5 min** -> CarePet, Disabled "Cared today" / "No pet food"); on accept the sheet closes, `Emote/Love` pops
                           over the pet (WorldUiState.petEmote) and "Mochi purrs. Petted and fed today: happy." toasts ("Bantay wags.").
                           The cooperative's third tab is "Bait · Treats": a pet treat row under the bait with its own stepper
                           (SetTreatAmount, BuyPetTreat, "Bought 3 pet treats for ₱120."), every role. The Furniture tab lists the
                           pet bed (₱300). The stray: the morning card's first line "A stray dog is waiting by your door.", then (the
                           night and morning cards away) WorldUiState.stray (StrayUi: picture, name field prefilled with the default,
                           **Name it** -> AdoptStray, a refused name under the field, toast "Bantay is home."; **Not now**: the first
                           time the card goes for the day and returns the next morning with "It won't wait another day.", then it
                           sends DeclineStray; the day is VM memory (StrayView.postponedOn), not saved, so a restart shows the card
                           as new; it holds walking). The morning card's pet lines (withPet, before the chore's): "Bantay dug up an
                           amethyst." / "Mochi brought you a tilapia." from Player.morning.petFind, and every morning while the pet
                           stays with her "Mochi is staying with Grandma Pilar. Bring a pet treat to take Mochi home.". Pilar's talk
                           box has **Take Mochi home** on its own row (TalkUi.takeHome; Disabled "Needs a pet treat") ->
                           BringPetHome, toast "Mochi is home again.". People: the All tab's **Family** group (PhonePeople.family:
                           FamilyRowUi, the spouse then the pet with "Cared today" / "N days since care" / "With Grandma Pilar").
                           Children on screen (CTL-917, D-1304; Family.kt, FamilyViews.kt): in your own house at your bed with the spouse
                           moved in (Player.familyButtonShown; the Sleep target with a thing, never the door) WorldUiState.familyButton
                           is **Family** above the context button -> OpenFamily -> WorldUiState.startFamily (StartFamilyUi from core:ui's
                           startFamilyCard: title, lines, **Not now** / **Have a baby** / **Adopt · ₱500**, each of the last two Disabled
                           with startFamilyRefusal's words "Needs a bigger house" / "Family is full" / "Not enough cash" / "Moves in
                           tonight"; HaveBaby / Adopt -> Action.StartFamily, toast "Your baby arrives in 14 days."); while expecting the
                           card is the expectingLine ("Your baby arrives in 5 days." / "Your child comes home tomorrow.", no name: it is
                           rolled the night before) and **Close**; CalendarMark.Arrival (Icon/Heart) marks the day, its detail row
                           "Your baby arrives" / "Your child comes home", in the legend only while expecting. The arrival: the morning
                           card's first line is core:ui's arrivalCard headline (withFamily, which also adds stageUpLine for a stage change
                           not on the arrival day), then WorldUiState.childArrival (ArrivalUi, after the night, landfall and morning
                           cards and the stray's; ArrivalView = the typed name, its error, the welcomed ids and the night's cribBoxed,
                           VM memory, not saved; Back doesn't answer it): name field -> **Rename** -> RenameChild (refused: the Names
                           words under the field; accepted: toast "Renamed to Mara.") and **Welcome, Luz** (SetChildName, RenameChild,
                           WelcomeChild). At home WorldUiState.homeChildren (HomeChildUi, Player.homeChildren): a BABY in the first
                           placed crib is not drawn (the crib's sprite holds it; its footprint is the child's one interactable); a CHILD /
                           TEEN / YOUNG_ADULT stands on the first free tile in front of the Nth placed CHILD_BED (petBedTiles) or beside
                           your bed (not the wake tile, the pet's or another child's), one still frame (CTL-977c: the atlas looks
                           `child-girl` / `teen-girl` for odd child numbers, `child-boy` / `teen-boy` for even ones), a depth-sorted actor (childActors), never in the collision grid;
                           atSchool(child) is the hook CTL-918 sets. In reach the context button is Verb.Talk (CHILD_KIND interactable, a
                           tap beside too) -> the talk box (childTalkUi: TalkUi.figure as the portrait, role "Child", hearts "2 of 10",
                           childGreeting or childGiftLine, **Gift** not for a baby, **Bye**; Talk / GiveGift by the child's id, the gift
                           picker "A gift for Mara"). People: familyRows has FamilyKind.Child rows after the spouse ("Child · born Dry 3" /
                           "Adopted · Child", "2 of 10"); a tap -> OpenPerson(child id) -> PhonePeople.child (ChildProfile: stage, "Born" /
                           "Came home", hearts, "Grows up on Rainy 4"); the NEEDS_BED notice reaches Messages as any notice
                           School on screen (CTL-919, School.kt, SchoolViews.kt): a CHILD / TEEN at school (core:sim
                           Child.atSchool, the player's clock) isn't in homeChildren (not drawn, nothing to talk to; a talk
                           toasts "At school until 15:00"). Their talk box has **Teach** (TalkUi.teach) -> WorldAction.OpenTeach
                           -> WorldUiState.teachSheet (TeachSheetUi from teachSheet: "Teach Luz", a TeachRowUi per skill the
                           player has XP in: the child's level and bar, "+15 XP · 15 min", Disabled "Taught today" / "At school
                           until 15:00" / "Too late") -> TeachSkill(skill) -> Action.Teach, toast "Taught Luz Farming · +15 XP".
                           A TEEN's box has **Chore** -> the CTL-906 chore sheet ("A chore for Luz", teenChoreRefusal's reasons)
                           -> SetChore(childId). withChore adds a line a teen chore ("Luz watered 3 plots."). The child's
                           profile: ChildProfile.school (SchoolProfileUi: the four subjects' rows, "School fee ₱300 a season",
                           the teen's chore line, "At young adult: helper or her own life"). The night's SCHOOL_FEE reads
                           "School fees"
                           The young adult's choice on screen (CTL-972, D-1304; YoungAdult.kt, YoungAdultViews.kt; core:ui FamilyTexts
                           futureChoiceCard and the letter words): the morning a child turns YOUNG_ADULT (stage-up line), after the night,
                           landfall, morning, stray and arrival cards, WorldUiState.futureChoice (FutureChoiceUi from futureChoiceFor(FutureView):
                           "Luz is a young adult now.", the question, **Help at home** / **Own life** / **Later**; Own life asks first
                           (confirming: "Luz moves out tonight. She'll write each season.", **Not yet** / **Move out**; Back = Not yet) ->
                           Action.ChooseFuture, toasts helperChosenToast / ownLifeChosenToast). Later (FutureView.later, VM memory, not saved)
                           puts **Future** in the child's talk box (TalkUi.future, while Child.choosing) -> OpenFuture ends the talk and opens
                           the card. A helper's talk box: role "Helper", **Chore** (canAskTeen takes helpers; ChoreSheetUi.note "Does every
                           plot left" / "Feeds every animal left"); the morning line as the teen's. A moved-out child isn't in homeChildren
                           (Family.atHome); People's row "Lives in the village · since Rainy 4", "Helper · Young adult"; the profile's
                           SchoolProfileUi.future (futureLine). Player.noticeText words MOVED_OUT / FAMILY_LETTER by pronoun in Messages (the
                           Family thread, "F") and Today; the night summary splits FAMILY_GIFT into "Letter from Luz" a child (lettersOn, the
                           morning's FAMILY_LETTER notices); the morning card's first line "A letter from Luz with ₱300." (withLetters)
                           The next generation on screen (CTL-974, D-1304; Retire.kt, RetireViews.kt; core:ui FamilyTexts' retire words): the
                           bed's Family button also shows with a young adult at home (no spouse needed); StartFamilyUi.canStart (married),
                           retireIntro and retire (RetireOptionUi a candidate: "Retire", "Retire as Luz" with two or more, Disabled "Finish
                           your term first" / "A recall is open" from retireRefusal) -> OpenRetire -> WorldUiState.retire (RetireCardUi:
                           "Retire and play as Luz?", Passes on / Changes, Not now / Retire) -> ConfirmRetire -> Action.Retire, then
                           WorldUiState.lookSheet (LookSheetUi from the atlas's creator, read lazily through WorldResources, starting from
                           the parent's look; StepLookStyle / StepLookColour; FinishLook (Done or Back) -> GameRepository.updateLook) and
                           WorldUiState.newGeneration ("Generation 2 · Luz", "Your parents retired to the old house."; no creator: straight
                           to it). RetireView is VM memory. Pilar's first talk after retiring (Player.elders, talkedOn null, captured in the
                           visit) says pilarNewGenerationGreeting. People's Family group: FamilyKind.Elders ("Retired · with Ivy") after
                           the spouse; children who arrived before Elders.since read "Sibling · Teen"
                           Villagers walk their day (CTL-878; Schedules.kt): baseSchedule(id, restDay) per present villager
                           (ScheduleStop(at, Haunt, arriveBy): home, counter or post, lunch at the eatery, the plaza, home;
                           work starts arriveBy the engine's opening), scheduleOf(id, dayKind): a festival day (economy
                           events on) puts every non-work stop from 12:00 on the plaza and home at 21:00, rain or not; else
                           rain or a storm moves the plaza to the eatery and Pilar's fountain to the Village Hall; Sunday
                           (restDay) adds a 07:00 plaza gathering (the chapel's stand-in) and rest afternoons for Pilar and
                           Rudy. villagersAt walks them on NeighbourPlaces' paths (homes `home-<id>`,
                           docs/design/tools/gen_schedules.py; a place the map lacks: no walk). A counter works only while
                           its keeper is behind it (clerksOn, closedWith: "Teddy is at the eatery until 13:00."; after
                           hours the closed line adds where they are out); the forge and the junkshop likewise (awayFrom).
                           The screen slides walking villagers (villagerActors, NeighbourMotion)
                           The shared day (CTL-989, D-1003; SharedDay.kt, SharedDayViews.kt): on a server (RunningGame.server)
                           WorldUiState.otherPlayers (OtherPlayerUi: the other humans up, not away or asleep, on the map shown at
                           ServerInfo.spots' tile, their look, the name tag "Mara · Vendor" (NameTag); the VM sends
                           GameRepository.moved on each tile crossed and each arrival); toasts "Jun joined the game." / "Jun left
                           the game." (presenceChanges between two server states); Sleeping… (SleepingUi: every human Asleep / "Up ·
                           18:40" / Away, the timer, Phone; input held but the phone) after bed until the night comes; the night
                           sheet's heading "Everyone slept." and Between players (betweenPlayers from PlayerNight.boardTrades);
                           WorldUiState.timerChip "Day ends 1:58" (TimerUi: 2:00 counted down in Compose from the warning) and
                           the Warning toast "The others are asleep: 2 min left."; Lost(n) the banner "Connection lost · Trying
                           again (2)…" over the dimmed world, input held; GaveUp CantReachSheet (Title = LeaveToTitle, Try again
                           -> GameRepository.reconnect); HostStopped closes the game, WorldRoute's onHostStopped -> the title's
                           Warning notice "Nhick stopped hosting." (TitleRoute notice)
                           Leaving and away (CTL-990, D-1003; Leaving.kt, LeavingViews.kt): the pause menu's **Leave game** for a
                           server guest (PauseMenu.leaveGame; the host has Stop hosting) -> PauseMenu.leave (LeaveSheetUi from
                           leaveSheet: the intro naming the village, a HelperRowUi a helper with helperWages' inflated price
                           "₱150 a day + 5%", ticked first for what the player has (plots, animals, a stall), ToggleHelper; the
                           total a day, "Wallet ₱N · pays for N days", the 7-day line); **Leave** (ConfirmLeave) -> HireHelpers,
                           then SetAway(this device, true), then close and the title; a refusal or a lost connection keeps the
                           game (LEAVE_FAILED toast). WorldUiState.awayCard (AwayCardUi from awayCard(ServerInfo.awayNights)): the
                           days missed, a night each (dated back from yesterday by awayDay; watered, harvested, fed, eggs, listed,
                           stall sales, wages), the wages in all, a money stop, Between players, the Daily's news, On hold
                           (onHoldLine) when a night was on hold; it holds the world and the pause menu until **Continue**
                           (CloseAwayCard -> awayNightsSeen)
                           Chat (CTL-991, D-1004; Chat.kt, ChatViews.kt): WorldUiState.chatView (ChatView: tray, selling: SellingForm?,
                           log) and chat (ChatUi: active, button, tray, selling, log, bubbles, recent), servers only. The chat button
                           under the phone button (`Emote/Wave`; T) -> OpenChat: the tray (ChatTrayView: Say, Close, five emote tiles,
                           keys 1–5, the phrase chips) -> Say(ChatSay) -> GameRepository.say, closes; TooSoon toasts "One message every 2
                           seconds." (the tray stays). Selling… (SellingSheetView, GameState.sellingSheet: a bag good the board sells and
                           its quality, amount, price in the board's band, the wholesale range, the bubble preview, Also post it on the
                           board with the fee) -> SaySelling: say, then a 1-day PostOrder sell when on. Bubbles (ChatBubbles: the newest
                           SAID line a speaker on screen, 4 s) and the small log under the clock (ChatSmallLog: the last 3, each gone 10 s
                           after it came) expire in Compose state (ChatFade), never the StateFlow; lines there when the world opens don't
                           replay. The chat log (ChatLogSheetView: times, joins and leaves grey) -> FindChatOrder: the board's Orders at
                           the speaker's newest open sell order of that good (BoardView.focus, OrderCard.focused "Their order", first).
                           chatBubbles / recentChat / chatUi take muted (CTL-992 fills it)
                           A player's card and Players (CTL-992, D-1004, D-1001; PlayerCard.kt, PlayerCardViews.kt): a tap on another
                           player (feet tile or the two above: playerTapped) or their bubble -> OpenPlayerCard -> WorldUiState.playerCard
                           (playerCard(running, PlayerCardView, muted, canHost): look, name, role "Vendor" / "Farmer · AI", the core
                           skill "Business 4", "In Sampaguita since Dry 2" (joinedDay), Hall of Fame plaque titles, their open board
                           orders as the board's OrderCards (internal orderCard / OrderCardView; SetCardOrderAmount, FillCardOrder ->
                           FillOrder, no place needed), Wave (says ChatSay.WAVE), Mute / Unmute (DeviceSettings.mutedPlayers: world id
                           -> player ids, settings.json; withMuted / mutedIn; the chat's muted set), the host's Kick / Ban
                           (WorldViewModel's sixth parameter serverGames: ServerGames?; AskHostMove -> the inline question ->
                           AnswerHostMove -> ServerGames.kick / ban by Player.deviceId)); servers only, never your own or an AI's
                           Wave / Mute / Kick. The pause menu's **Players** (PauseMenu.playersButton / players: PlayersUi): humans you
                           first (activityOf: Away · helpers on, Asleep, In the cave, else placeActivity from the map id or the
                           village's `places`), then the AI neighbours (neighbourActivity); a row opens the card over the list (Back
                           to the list, then the menu); the host's **Host screen** -> WorldRoute's onOpenHostScreen (App pops back to
                           the HostingKey under the world)
                           Landscape (CTL-872, RotationTest, LandscapeScreenshotTest at 915 x 412): the HUD in the corners,
                           the hotbar along the bottom, moved bottom-left while a side sheet is open (WorldUiState.sheetOpen;
                           beside the context button when left-handed); the night summary's Sleep pinned under its lines
                           Interiors (CTL-871, InteriorPathsTest): from each room's `door` spawn the tile in front of every
                           counter (across from its `clerk*` / `chief` spawn) is walked to and the context button there
                           reaches it, and every interaction spot is reachable; the Village Hall's council tables leave an
                           aisle in front of the Chief's desk (gen_hall_aisle.py)
                           Sprite names (CTL-873, SpriteNamesTest): every map's `sprite` / `upgraded_sprite(_2)` and every
                           `"Prefix/name"` literal in feature:world, core:render and FurnitureKind must be in sprites.json,
                           interior-v1.json or the highest our-art-vN.json (no coloured boxes); the world props that were
                           boxes (stall, jeep stop, forge, junkshop, coop door, pen gate, jobs board, notice board, quarry
                           rock) are our art since v22 (docs/design/tools/gen_props.py)
                           The context button's label (CTL-875, Hud.kt, ContextLabelsTest): a word a line at the largest
                           of Micro 5 11..7 art px that fits the circle (contextLabelScale, core:designsystem's
                           TextStyle.shrunkTo); "Not yours" is a lock glyph (NOT_YOURS; the toast explains). The test
                           measures every Verb, every Blocked("…") label in the sources and the held tools' names;
                           CTL-1020: Blocked(CONSTANT, …) labels too (resolved from feature:world's and core:ui's const vals),
                           and the icon (Fix, Repair, Cook, Search, Sleep, Enter) shows only when the words fit under it
                           (contextIconFits), else the words go alone
                           Map needs (CTL-911, desktopTest MapNeeds.kt, MapNeedsTest): what each map must hold, from the code's
                           constants (spawns of Haunt / Dest, nb-*, home-<id>, clerk*, the doors and their return spawns, `use`
                           objects with their keys, plots from cityPlotCap, quarry nodes from nodesPerDay, FixSpots, the places
                           the code names, bridge and pier), written to docs/design/maps/needs.json (the map check's input) and
                           NEEDS.md; the test fails when they differ (-PwriteNeeds=true rewrites them) or a need isn't met once
                           Ambient life (CTL-879, Ambient.kt, AmbientViews.kt): ambientLife(map, grid, worldSeed, day, clock, weather,
                           storm, inCave) -> AmbientLife (null in a room or the cave; WorldUiState.ambient, memoised by the VM per
                           hour), no engine state: each kind picked on open ground (walkable, no door, nothing to use, no plot, under no standing map sprite) from
                           its own SplitMix stream of the world seed, day and map (Storms.kt's hash, shared). Day 05:00-17:59, night
                           from 18:00. Birds (14, dry days, none in a storm; flee within 48 px for 2 s, back after 30 s, Compose
                           state), the cat's and dog's beds within 4 tiles of the `house-door` and `pilar` spawns (awake in the
                           `Plaza` on dry days, else asleep on the bed), 3 chickens within 3 tiles of the `use: coop` object (no
                           storm), butterflies (8, clear days 07:00-16:59), fireflies (30, clear nights), lit windows on `house/` and
                           `building/` sprites at night (WINDOW_SPOTS fractions, a guess to tune), the tricycle every 45 s at 48 px/s
                           on the bridge's middle row (06:00-19:59, no storm); the quarry gets birds and butterflies only. The night
                           tint (Primitives.AlphaNight35) unless the weather's own tint is on (typhoon days). AmbientLayer draws it
                           after MapView and before WeatherFxLayer and never touches walk.blocked, the grid, inReach or taps
                           (AmbientWalkTest, AmbientTest); art our-art v23 `Life/*` (gen_life.py)
                           The festival day (CTL-868, D-901, D-902; Festival.kt, FestivalViews.kt): map objects tagged
                           `festival` (bunting, parol, table; docs/design/tools/gen_contest.py: the plaza's strings, the
                           lamps' parols, the contest table `use: contest` `at: plaza`, and `at: indoor` in the cooperative
                           for the Rainy Day Bazaar) shown by TiledMap.withFestival(festivalDress(date, clock)) only on a
                           festival day from 12:00 (bunting per festival, parols at Christmas); the maps the VM loads are
                           dressed (cached per dress), tests that parse the real maps call withFestival(null). A toast at
                           noon ("The festival has started at the plaza.", or the contest cancelled); the contest sheet
                           (Verb.Talk at the table; WorldUiState.contest / contestView): rule, prizes, hours; judged rows
                           with the engine's judgedScore, the best preselected, Enter; played: Auto (60) or Play, the timing
                           bar in Compose state (ContestRunState; beatAt: Perfect 6 px +10, Good 24 px +6; contestRunScore
                           + 4 rested; nextSpeed) and the "Your run" card -> EnterContest(score); the results card
                           (contestResultsCard from NightSummary.contest, ribbons) after the night summary, before the
                           landfall and morning cards. core:ui FestivalTexts (festivalVenue, the contest named in the
                           Calendar's detail and the festival-tomorrow notice)
                           Cooking (CTL-887, Cooking.kt, CookingViews.kt): a placed kitchen counter has `use: cook`
                           (Furniture.kt; one in the box doesn't), Verb.Cook (Icon/Restaurant; cookVerb: Too tired, Too
                           late) opens the Kitchen sheet (WorldUiState.cook from cookSheet(player, cookBatches)): "Cooking
                           N · next recipe at N+1", a CookRow a recipe, cheapest dish first (dishSprite, "+25 stamina · 4
                           portions", have / need lines, an any-of line naming the oldest fish held; locked rows dimmed with
                           "Cooking 3"), a stepper up to maxBatches (ingredients, stamina, clock), Cook · 30 min ->
                           Action.Cook; floats and "Cooked 4 vegetable stew · +40 Cooking XP". The bag's Food tab has a row
                           per food and quality (QualityStar; gold stamina from mealValue) and Eat sends the quality. The
                           Hardware Store's counter row notes "Cook at home". Art: Dish/Braised pork (our-art v24,
                           docs/design/tools/gen_braised_pork.py)
                           The pantry (CTL-925, Pantry.kt): the cooperative's third tab "Bait · Treats · Pantry" (the tab
                           row scrolls on phones) lists a PantryRow a pantry good under the treats (pantryRows: price a can /
                           a kg after inflation, its own stepper SetPantryAmount, Buy · ₱N -> BuyPantry, Disabled with the
                           engine's pantryRefusal), toast "Bought 2 coconut milk for ₱60."; the Kitchen sheet lists the sweet
                           rice cake (Cooking 4) and the seafood platter (Cooking 6); pantry goods sit in the gift picker's
                           Goods tab and the chest. Art: Dish/Sweet rice cake, Dish/Seafood platter, Item/Coconut milk,
                           Item/Sugar (our-art v30, gen_pantry_art.py)
                           The chest (CTL-888, Storage.kt, StorageViews.kt): a placed chest's `use: storage` is Verb.Open,
                           which opens the chest sheet (WorldUiState.storageView / storage from storageSheet(player, view)):
                           "Chest · 12 of 24 slots" and its cells, then Bag (a cell an item and quality; tools dimmed, a
                           batch that spoils tonight in red, "Spoils tonight" under the stepper); SelectStorage,
                           SetStorageAmount (the stepper, All), MoveStorage -> StoreItems / TakeItems; the engine's
                           storeRefusal / takeRefusal disable the button with why; the sheet stays open after a move
                           The food cart (CTL-890, D-904; FoodCart.kt, FoodCartViews.kt; docs/design/tools/gen_food_cart_map.py): the village's
                           map object "Food cart" (32 x 32 at (680, 232), the plaza's east edge, no collider) `use: foodcart` (not `cart`, the
                           quarry's) `festival: cart`, shown by withFestival only while FestivalDress.cart (the VM's dressNow: foodCartsToday()
                           and the clock 12:00 to 21:00, re-dressed as the clock passes either; the Rainy Day Bazaar's too, it stands outside);
                           sprite `Prop/Food cart`, `Prop/Food cart christmas` at the Christmas Festival (cartSprite). Verb.Snacks ("Snacks";
                           a tap beside it too) opens WorldUiState.foodCartView / foodCart (foodCartSheet: SnackRow a snackMenu() entry,
                           `Snack/*` picture, "+12 stamina", price after inflation; SelectSnack, SetSnackAmount 1..cash (≤ 20), BuySnack ->
                           Action.BuySnack, "Bought 2 halo-halo"; Buy · ₱N Disabled with the engine's NoFestivalToday / CartClosed /
                           NotEnoughCash line; the Refreshed note from the tunables). The HUD's Refreshed chip under the stamina bar
                           (HudUi.refreshedUntil "16:40", `Icon/Refreshed`); the bag's Food tab lists snacks (snackSprite); the morning card's
                           "Food carts at the plaza from 12:00." right after the festival boom line
                           Festival stalls (CTL-927, D-904; FestivalStall.kt, FestivalStallViews.kt): the village's four map objects
                           `use: festivalstall` `slot: 0..3` `festival: stall` (placeholders for Nhick on the plaza; MapNeeds names them),
                           shown by withFestival while FestivalDress.cart and drawn as `prop/stall` while `placeholder=true`
                           (festivalStallSprites). Verb.Rent (festivalStallVerb): a free slot asks (WorldUiState.rentStall, RentStallUi
                           "Rent this stall for ₱150? Unsold goods come home tonight.", Not now / Rent · ₱150 -> RentFestivalStall, toast
                           "Festival stall 1 is yours today for ₱150.", the sheet opens), Disabled "Taken" (an AI neighbour's: its name) /
                           "Rented one" / the rent when cash is short / "Closed"; your slot is Verb.Stall -> the festival stall sheet
                           (WorldUiState.festivalStallView / festivalStall from festivalStallSheet: hours, listings with Take back ->
                           UnstockFestivalStall, the bag's festivalSellable goods with "≈ N buyers today" (festivalPool) and the "Festival
                           goods sell more" tag (isFestivalOwnGood), tiers, stepper, Stock -> StockFestivalStall); a tap beside acts too.
                           WorldUiState.festivalVendors: a still neighbour look behind each shown slot nobody rented (festivalVendorActors).
                           The night summary's "Festival stall · Pork · 6 of 8" a good (festivalSaleLines, PlayerNight.festivalSales; unsold
                           back to the bag), the rent "Festival stall rent"; the Calendar's festival detail and Today's festival line add
                           "Rent a festival stall from 12:00" (FESTIVAL_STALL_LINE; Today only on a food-cart day)
                           The traveling jeweler (CTL-929, D-904, D-1104; Jeweler.kt, JewelerViews.kt): the village's map object
                           "Jeweler" `use: jeweler` `festival: cart` (a placeholder for Nhick on the plaza; MapNeeds names it), shown
                           by withFestival while FestivalDress.cart and drawn as `Prop/Jeweler stand` while `placeholder=true`
                           (jewelerSprites; our-art v31, gen_jeweler_art.py, with `Item/Ruby`); the jeweler (atlas look `jeweler`,
                           characters-v1.json; not a villager: no talk, no hearts, never blocking) stands behind it
                           (WorldUiState.jewelerAt, jewelerFeet, jewelerActor). Verb.Jeweler (a tap beside too; outside its hours
                           it toasts the engine's NoFestivalToday / JewelerClosed) opens WorldUiState.jewelerView / jeweler
                           (jewelerSheet: tabs JewelerTab.Rings (bracelet, simple and fine ring, wedding bands, the note "Ramon makes
                           these for less. Mining 2 and 5 make your own.") and Gems (gold bar, ruby); a JewelRow each with picture,
                           what it is for, jewelerPrice; SelectJewelerTab, SelectJewel, SetJewelAmount 1..cash (≤ MAX_JEWELS 10),
                           BuyJewel -> Action.BuyFromJeweler, Disabled with jewelerRefusal's words); toast "Bought a simple ring for
                           ₱4,500." (jewelerBoughtToast). The gift picker's Mining tab lists gold bars and rubies
                           The whole roast pig (CTL-931, Cooking.kt, Eating.kt): the Kitchen lists it last ("4 h · 20 stamina ·
                           sells at festival stalls", locked "Cooking 8"; maxBatches honours Recipe.maxBatches and the recipe's own
                           minutes / stamina, so the stepper stays at 1; "Cook · 4 h"); the bag's Food tab shows it (FoodRow.edible
                           false, NOT_EATEN_LINE) with no Eat (BagSheet.eatShown); the gift picker's Food tab holds ROAST; the
                           festival stall sheet lists it with the Fiesta's tag. Art: Dish/Whole roast pig (our-art v32, gen_roast_pig.py)
                           Crafting on screen (CTL-970, Ore.kt, OreViews.kt; core:ui JewelryTexts.kt): the forge's Jewelry tab ends with
                           a Craft section (CRAFT_SECTION, CRAFT_INTRO): JewelrySheet.craft, a CraftRow a CRAFTED_JEWELRY piece (sprite,
                           name, craftedLine, recipe "1 jade + 1 silver bar + ₱150" (craftPrice), "Mining 6 · 30 min", have lines "Jade
                           1 / 1", Craft · ₱N -> WorldAction.CraftJewelry -> Action.CraftJewelry, Disabled with craftRefusal's words
                           Forge closed / Mining N / No jade / Need 2 silver bars / Not enough cash / Too late); toast craftedToast
                           "Crafted a jade charm. +16 Mining XP". The festival stall sheet lists the four at catalog price × tier
                           (≈ 2 / 4 buyers); the gift picker's Mining tab holds them (GiftTab.holds(category, itemId)). Art:
                           Item/Silver necklace, Item/Jade charm, Item/Ruby ring (our-art v35, gen_crafted_jewelry.py; Copper ring v11)
                           Town projects on screen (CTL-933, TownProjects.kt, TownProjectsViews.kt): the Fund sheet's Donate tab
                           (DonateUi from donateUi: ProjectCardUi "₱9,200 of ₱15,000" and a bar, or "Building · done Dry 21";
                           −/+100, ₱500 / ₱1,000 / All missing (SetDonateAmount, capped by cash and projectMissing), Donate · ₱N ->
                           Action.Donate; a GoodsDonationRow a stone / gravel held "Give 40 kg stone · worth ₱200" -> DonateGoods;
                           Disabled with donateWhy: No project / Fully funded / Not enough cash), toast "Thank you! ₱1,000 to the
                           road repair. +1 reputation"; at the chief desk WorldUiState.projectsButton (**Projects** above Permits)
                           -> OpenProjects -> ProjectSheetUi (card, Top donors (five, yours marked), Next up with inflated cost,
                           "+N residents" (projectResidents) and what it opens, Built). projectBarLine ("Road repair: 61%
                           funded", "building, 3 days left") in Today in the village, the Village Daily's news (projectNews, with
                           "The road repair is finished." the morning after) and the quarry stop's No road line; the morning card's
                           first line withProjectFinished (projectFinishedLine)
                           The Fund board (CTL-935, D-1402; FundBoard.kt, FundBoardViews.kt): at the chief desk **Fund board** above
                           Projects (WorldUiState.fundBoardButton) -> OpenFundBoard -> WorldUiState.fundBoardView / fundBoard
                           (fundBoard(viewer, FundBoardView): tabs This season / Last season (disabled in a world's first season),
                           "Rainy · Year 1", "Opened with ₱N", In and Out a row a FundLine with the season's total, totals, "Balance
                           now" / "Closed with"; SelectFundTab, SelectFundLine -> FundEntriesUi: the season's entries newest first
                           "Rainy 2 · road repair · ₱6,400 · by the Chief" (by you / by <name>; money out "to"), lines without entries
                           say only their total is kept; FundBoardBack / Esc back to the lines). Read only. Opening it at the Hall sets
                           TutorialProgress.fundBoardSeen (slot.json fundBoardSeen); from then the phone's Bank app has the Village
                           Fund row (PhoneBank.fund: "Village Fund ₱N", "This season: in ₱N · out ₱N") -> OpenPhoneFundBoard ->
                           PhoneSheet.FundBoardApp, its Back to the Bank app
                           Offices and elections (CTL-937, D-1401; Offices.kt, OfficesViews.kt, ElectionResults.kt): at the chief desk
                           **Offices** above the Fund board (WorldUiState.officesButton) -> OpenOffices -> officesView / offices
                           (GameState.officesSheet(player, OfficesView(page Home | Filing | Ballot, seat, promise, chief, council)): the
                           Chief and council with term ends, the 30-days line, your record (days ✓, reputation, given to the Fund = your
                           DONATIONS entries in the Fund book), Run for office -> Filing (seat chips, promise from the unbuilt projects,
                           File · Councilor -> FileForOffice, Disabled with fileRefusal), Withdraw -> WithdrawCandidacy; on votingToday
                           Vote -> Ballot (PickCandidate: one Chief, up to councilSeats, "Votes stay secret.", Cast your vote -> CastVote,
                           Disabled with voteRefusal); OfficesBack / Esc. CalendarMark.Election (Mark/Festival stands in) on filingCloses()
                           and termEnds once filed or eligible; Today and the morning card "Voting day: the Hall is open 6:00 to 18:00.".
                           WorldUiState.electionResults (electionResultsCard from NightSummary.election) after the contest results and
                           before the landfall and morning cards: headline, Details, a win's Take office -> the oath (oathSceneUi: Rosa
                           as the scene's villager, "Take the oath"; nothing sent; toast "You took office: Councilor until Cool 28 next
                           year."), a loss's "Not this year..." card. People: an office-holding villager's role adds " · Councilor"
                           (roleWithOffice)
                           The Chief's desk (CTL-939, D-1402; ChiefDesk.kt, ChiefDeskViews.kt): at the chief desk a player Chief
                           (isPlayerChief) gets **Chief's desk** above Offices (WorldUiState.chiefDeskButton) -> OpenChiefDesk ->
                           chiefDeskView / chiefDesk (GameState.chiefDesk(player, ChiefDeskView(page Home | Rate | Project, rate,
                           percent draft, project, canPayOnly))): "Village Fund ₱N", the open proposal ("Sent: Stall rent 110%. Votes
                           close tonight."), rows Next project ("Rosa's order: Road repair" / "Chosen: …") and the five rates ("100% →
                           110% from Typhoon 1" while pending). A rate (OpenDeskRate): "100% → 110%", "₱100 a night → ₱110"
                           (rateAmount), the rateSeasonEstimate line, −10% / +10% (StepDeskRate; Disabled "At most ±20%"), the notes,
                           Send to the council -> ProposeChange (deskWhy: "One vote at a time", "Pick a new rate", hall hours). The
                           next project (OpenDeskProject): chips Can pay now / All (FilterDeskProjects), rows with inflated cost, size,
                           residents, opens (SelectDeskProject). ChiefDeskBack / Esc to the rows. The morning after a vote
                           WorldUiState.councilToast waits for the night, results, landfall and morning cards, then toasts the
                           COUNCIL_RESULT words (+ " From Typhoon 1." for a passed rate; councilResultToast); a rate's first night
                           adds NightSheet.village "New rates: stall rent 110%" (newRatesLine)
                           Council votes (CTL-940, D-1402; CouncilVotes.kt, core:ui CouncilTexts.kt): a player Councilor gets
                           councilVoteCard (CouncilVoteCard: "Council vote.", "Chief Rosa proposes the covered market: ₱40,000
                           from the Fund." / "... stall rent 110% from next season.", "Votes close tonight; 1 of 3 has voted.")
                           pinned on top of Messages' Village Hall thread (the thread exists for it alone), **No** / **Yes** ->
                           VoteOnProposal -> CouncilVote, then "You voted yes."; unvoted it counts one unread (messagesBadge,
                           the thread row) and glows the phone (councilVoteWaiting); Today in the village "Council vote today:
                           the covered market" (councilVoteToday); OfficesUi.proposal (proposalRows) for anyone: the vote,
                           the proposal and "Votes so far: 1 yes, 0 no · 2 to vote tonight"
                           The fiesta budget, the Treasurer and recall (CTL-948, D-1402; ChiefDesk.kt, CouncilVotes.kt, Offices.kt,
                           core:ui CouncilTexts.kt): the desk's last rows **Fiesta budget** ("₱1,000 a festival") and **Treasurer**
                           ("Carmen"); DeskPage.Fiesta (FiestaSheetUi: "₱0 → ₱1,500 a festival", −₱500 / +₱500 StepDeskBudget, Disabled
                           "₱0 to ₱5,000" at the ends, nextFestival() "Next festival: …", "+3% buyers that day", Send) and
                           DeskPage.Treasurer (TreasurerSheetUi: "Now: Carmen", treasurerChoices(): players with the reputation, most
                           first, then present villagers; SelectDeskTreasurer, Send). Council words name a player Treasurer
                           (treasurerOf; Change.subject(treasurer)); the Offices sheet's "Treasurer: Carmen" and, under a player
                           Chief, its Recall box ("2 of 3 have asked", **Ask for a recall** -> AskRecall, Disabled with the engine's
                           reason; "Recall vote open · closes Rainy 19"). recallCard: pinned in the Village Hall thread for every human
                           (Keep / Recall -> VoteOnRecall -> RecallVote, "You voted to keep."; the Chief's card has no buttons),
                           counted in the badge and the glow; the morning toast recallResultToast when no council result took the
                           slot. The Fund board's FIESTA entries read "by Carmen", money out "· approved by Carmen" (FundEntry.approvedBy)
                           The reporter on screen (CTL-943, D-1403; Reporter.kt, ReporterViews.kt): Nora's talk box has **Work** (TalkUi.work, no
                           reporter job) -> the pitch in the box (TalkUi.pitch, NORA_PITCH, **Take the job** / **Not now**) -> TakeReporterJob; a
                           reporter's has **Story** (TalkUi.story) -> WorldUiState.storyBuilder (GameState.storyBuilder(player, StoryVisit(selected,
                           bold)): "Credibility 6 / 10", a LeadUi an open lead (leadNotebookLine, days left, evidence chips), **Facts only** /
                           **Bold headline** with BOLD_NOTE, "Pays ₱N" (storyPay on tomorrow's page), **Send to Nora** -> FileStory (Disabled with
                           fileStoryRefusal's reason), **Quit job** -> QuitReporterJob; Nora's answer (noraFiledLine, NORA_NOT_ENOUGH, NORA_ONE_A_DAY)
                           is the box's line. A witness's box has **Note it** (TalkUi.noteIt, the first open lead naming them without WITNESS) ->
                           NoteEvidence(WITNESS), witnessLine in the box, toast "Evidence: a witness (1 of 1 for a good-news story)."; the Hall's Fund
                           board entries (PROJECTS / DONATIONS lines; FundEntriesUi.noteIt, never the phone's copy) note LEDGER on the first open
                           project lead without it. The phone's ninth tile **Notebook** (PhoneApp.Notebook; muted "Coming soon" for non-reporters):
                           PhoneSheet.NotebookApp (phoneNotebook(player, tab)), tabs Open / Published (the player's stories with page and pay). The
                           Village Daily opens with today's stories (VillageDaily.stories, paperStories(): page one, then inside; storyHeadline,
                           storyByline, storyBody; RECORD_HARVEST's kg is recordHarvestKg). The morning card's "Your story is on page one." /
                           "Your story runs inside today." (withStory); the night's STORY_PAY reads "Story pay"
                           The Collection app (CTL-946, D-1201; PhoneCollection.kt, PhoneCollectionViews.kt): the phone's tenth tile
                           Collection (PhoneApp.Collection; a fourth tile row), NEW while a book entry's firstFoundOn is past
                           TutorialProgress.bookSeenDay (slot.json bookSeenDay, set on opening) or a find came this session
                           (WorldUiState.bookFresh). PhoneSheet.CollectionApp (GameState.phoneBook(player, BookView(set, open))):
                           tabs Crops · Fish · Mined · Dishes (SelectBookTab), "Crop log · 5 of 7", a bar, setBonusLine or "Complete:
                           ...", a grid five a row (BookCellUi: bookSprite (crop's ripe frame, dishSprite; fish and mined: the first
                           4 letters of the name stand in), a silver / gold star for best; "?"). OpenBookEntry(id) -> BookEntryUi:
                           found: picture, name, entryKind, "First found Dry 9, year 1", "You have grown 120 kg", the three quality
                           pages (found = at or below BookEntry.best); not found: only notFoundHint. Back / Esc to the grid, then
                           home. A collector on the running game diffs Player.book: a Positive firstFindToast (FIND_TOAST_DELAY_MS
                           after the action's own toast) and, for a set's first entry, WorldUiState.firstFind (FirstFindUi, 3 s,
                           FIRST_FIND_MS, held while night cards are up; OpenFirstFind opens its entry). The sets completed on the day
                           that ended (Player.setsComplete) become WorldUiState.setComplete after the election results and before
                           the landfall and morning cards (DismissSetComplete, or the first step)
                           The Hall of Fame (CTL-949, D-1201; HallOfFame.kt, HallOfFameViews.kt): the village's map object "Hall of Fame"
                           `use: halloffame` (48 x 32, a placeholder for Nhick in the Plaza, no `festival` property: it stands every day;
                           MapNeeds names it), drawn as `Prop/Hall of Fame` while `placeholder=true` (hallOfFameSprites). Verb.Read ("Read";
                           a tap beside too) -> WorldUiState.hallOfFameView / hallOfFame (GameState.hallOfFameSheet(viewer, HallOfFameView(tab,
                           plaque)) -> HallOfFameUi): tabs Everyone · Yours (SelectHallTab), a PlaqueRowUi per Plaque in enum order (title,
                           earnedBy, status: the first holder "Mara · Rainy 9, year 1 · +1 more" ("You" for the viewer), "Nobody yet"; Yours:
                           your day or "Not yet"; the three comingLater "Coming later"; not held = dimmed); SelectPlaque opens every holder
                           (plaqueHolders, earliest first) in place of the list, Back / Esc to the list first, then closes; read only, no
                           engine action. The morning card's first lines are plaqueMorningLine for each plaque in PlayerNight.plaques
                           (withPlaques). HallOfFameSheetView(ui, onAction, layout) is the composable the screenshots render
                           Photo mode (CTL-953, D-1203; PhotoMode.kt, PhotoModeViews.kt): the phone's eleventh tile Camera (PhoneApp.Camera,
                           a camera glyph) and P on desktop -> WorldAction.OpenPhotoMode -> WorldUiState.photo (PhotoModeUi: tab, pose, filter,
                           frame, stickers (PhotoStickerUi: kind, x / y as fractions of the shot, scale) and selected, controlsHidden, the strips'
                           filters / frames (the festival frame only while photoFestivalDay() is set), the chip clockStoppedChip, card:
                           PhotoCardUi); holdsWalking, no pause menu, and the VM drops every action but its own (inPhotoMode) so nothing
                           reaches the engine and the clock stops. Back closes the card, then the selection, then the mode (ClosePhotoMode).
                           Actions SelectPhotoTab / CyclePhotoTab (Tab) / PickPose / PickFilter / PickFrame / AddSticker (at most
                           photos.maxStickers, a toast past it) / MoveSticker / ResizeSticker / SelectSticker / RemoveSticker (the bin) /
                           HidePhotoControls / ShowPhotoControls / Shutter(shot: PixelRect in map px, png) / TakeAnother / PhotoCardAlbum
                           (Disabled "Coming soon" until CTL-954). The camera (pan, zoom 1x..3x, a sticker drag, the flash) is
                           PhotoCameraState in Compose state, never the StateFlow: the Walker looks at feet + pan (clampFocus, MapView's
                           unitPx = unit x zoom); drag, pinch, wheel and the 1x / 2x / 3x chips; the world, its colour-matrix filter
                           (photoFilterMatrix), the pose emote, the frame and the stickers are recorded into one GraphicsLayer
                           (PhotoShotOverlay) and the controls (PhotoModeView: brackets, chip, x, Hide, panel, shutter, sticker handles, bin,
                           card) draw over it, never in the shot. Shutter: the layer's image cut to the shot at 2x with whole pixels
                           (scaledShot), encodePng, then TakePhoto(map, place = the `places` rect holding the shot's middle, people =
                           peopleInShot: the player, clerks / villagers, neighbours, the pet (Photo.PET) and home children whose foot tile
                           middle is in the shot, frame, filter, stickers.size); accepted -> PhotoRepository.save(slot, id, png) and the card
                           (SAVED_TO_ALBUM, the picture); AlbumFull -> the card says ALBUM_FULL; a write that fails or no PNG -> DeletePhoto
                           and a PHOTO_NOT_SAVED toast. WorldViewModel's fourth parameter photos defaults to a no-op store
                           The album (CTL-954, Album.kt, AlbumViews.kt, PhotoMark.kt): PhotoTab.ALBUM, the shutter card's Album and the
                           panel's last-photo thumbnail open PhotoModeUi.album (AlbumUi, an AdaptiveSheet over photo mode): albumGroups by
                           season and year, newest first, three a row, 15 a page (Show older); PNGs read through PhotoRepository into
                           AlbumFiles (a missing file: "Photo missing"). A photo open: its line, Mark On / Off (DeviceSettings.photoMark,
                           default On, through WorldViewModel's fifth parameter settings: SettingsRepository?), Save / Share pinned in the
                           footer (the VM sets AlbumUi.request: PhotoFileRequest; WorldRoute runs core:ui's rememberPhotoSaver(), markedPng
                           when the Mark is on, then PhotoFileDone), Frame it (Small / Large, core:sim frameRefusal's words, FramePhoto),
                           Send to the Village Daily (Disabled Sent this week / One a week / Monday to Friday; SendToDaily), Enter the
                           photo contest only for today's festival photos (enterPhotoRefusal; EnterPhoto), Delete (long press, right-click
                           or the button; ConfirmDialog, DeletePhoto then the file). These take no clock, so they pass inPhotoMode. The
                           phone's Camera tile shows the newest photo (PhoneTile.picture). core:ui PhotoSaver (expect/actual): Android
                           MediaStore (Pictures/Cute Town Life; API < 29 the app's own Pictures, scanned) and ACTION_SEND of that
                           content URI, iOS PHPhotoLibrary add-only and UIActivityViewController (Info.plist
                           NSPhotoLibraryAddUsageDescription), desktop a save file dialog, no Share
                           Photos in the village (CTL-955; PhotoContest.kt, PhotoContestViews.kt, HallPhoto.kt, HallPhotoViews.kt,
                           ReaderPhoto.kt, FramedPhotos.kt, FramedPhotosViews.kt): WorldUiState.photoFiles (AlbumFiles, loadPhotoFiles) holds
                           PNGs shown outside the album. The contest sheet's second tab Photo contest (ContestView.photoTab, photoContestTab:
                           rule, prizes, today's festival photos, no score shown; SelectContestTab / SelectContestPhoto / EnterContestPhoto ->
                           EnterPhoto); WorldUiState.photoContestResults after the main results card, before the election's; the night's
                           "Photo contest prize" line split out of CONTEST_PRIZE. At the Hall's `use: fund` shelf, while hallPhoto hangs,
                           Look above the context button (hallPhotoButton -> OpenHallPhoto -> hallPhotoCard: your PNG, else the large frame's
                           scene). The Saturday Daily opens with VillageDaily.readerPhoto (ReaderPhotoUi); morning lines withReaderPhoto,
                           withFrameArrived. Decorate lists each arrived frame (DecorateUi.frameBox, TakeFrame), a frame in hand is green only
                           on RoomGrid.wall (HangFrame; StoreFrame), WorldUiState.homeFrames and FramePhotosLayer draw the photo inside a hung
                           frame (FrameSize.pictureArea, nearest neighbour)
                           Incidents on screen (CTL-960, Incidents.kt, FindRequests.kt): the morning card's first lines from
                           PlayerNight's theft / sick (withIncidents, after withChore in the chain: theftMorningLine + THEFT_PREVENTION,
                           sickMorningLine); HudUi.sickUntil, the Sick chip under the stamina bar ("Sick · until 06:00 Rainy 13", the
                           morning after Sickness.until; Icon/Refreshed) -> OpenSickCard -> WorldUiState.sickCard (SickCardUi,
                           SickCardPanel: the line, See the healer · ₱N -> TreatSickness, Disabled "Not enough cash" / "Too late"; Not
                           now), toast FEELING_BETTER. The Hardware Store's Tools tab: Door lock -> BuyUpgrade(DOOR_LOCK), Owned. FIND
                           cards on the board (RequestCard.find / where = findLine, findTitle, findCostLine); a one-tile `search`
                           interactable on each FIND's place tile (NeighbourPlaces.placeTile: the walkable tile nearest the place's
                           centre) -> Verb.Search (findVerb: Not taken / Taken / Too tired / Too late) -> FinishRequest(id, place),
                           FX/Sparkle, the pay float, findDoneToast; the Map app marks a taken FIND's tile (findMarks)
                           Fire on screen (CTL-966, Incidents.kt, Cooking.kt, Shops.kt): withIncidents(theft, sick, drama, fire) adds
                           core:ui's fireMorningLine + FIRE_PREVENTION after a theft's or a cold's lines (PlayerNight.fire); HudUi.scorched,
                           the Scorched chip under the stamina bar (`Upgrade/Extinguisher`) -> OpenScorchedCard -> WorldUiState.scorchedCard
                           (ScorchedCardUi: SCORCHED_LINE, scorchedStaminaLine; Not now / Back). The Kitchen sheet still opens while scorched:
                           CookSheet.scorched (SCORCHED_LINE) and every row's Cook Disabled "Scorched". The Tools tab: Fire extinguisher (our art
                           v34, gen_extinguisher.py) -> BuyUpgrade(FIRE_EXTINGUISHER); while scorched StoreItem.RepairKitchen "Kitchen repair"
                           (repairKitchenButton, Disabled Closed / Too late / Need ₱N more, repairBlocked) -> RepairKitchen, toast REPAIRED_TOAST.
                           Your house draws a scorched kitchen counter under `overlay/scrim` at 30% (withFurniture(scorched), core:render's
                           MapSprite.dim: the scrim over the sprite's own pixels), redrawn when a fire or repair changes it
                           The posts on screen (CTL-968, Offices.kt, Jobs.kt; core:ui PostTexts.kt): the Offices sheet's Posts
                           section (OfficesUi.posts, PostRowUi a Post: Post.title, postLine, "Reputation 5 needed", holders "Tomas
                           and you" (Post.villagerHolder: Tomas, Ivy, then players), **Apply** -> WorldAction.ApplyForPost ->
                           Action.ApplyForPost, Disabled with the refusal ("Reputation 5 needed (you have 3)", "One post at a time"),
                           toast appliedToast; **Leave** -> AskLeavePost -> WorldUiState.leavePost (LeavePostDialog, ConfirmDialog) ->
                           LeavePost, toast leftToast). The jobs board's JobsBoard.post: "Your post" first (the post's job card:
                           startsOf, "₱300 from the Fund", "· Public Service XP", the side jobs' button rules; allRows), then "Side
                           jobs"; a post shift's card reads "+₱300 tonight from the Fund" and Public service XP. The night summary
                           splits PlayerNight.postPay out of HONORARIUM as "Watch shift (Fund)" / "Health desk (Fund)" and adds the
                           village lines WATCH_ON_DUTY_LINE / HEALTH_DESK_OPEN_LINE (NightSummary.watchOnDuty / healthDeskOpen);
                           Today in the village "Your Watch shift: 18:00" while unworked (postShiftToday: postPayDue 0, a start
                           left); People's All tab "You · Village Watch" (PhonePeople.you)
                           Scandals on screen (CTL-961, Hearing.kt, ChiefDesk.kt, Reporter.kt): a player Chief's desk in DRAMA, a
                           project building and unskimmed, has the last row Project funds -> OpenDeskSkim -> DeskPage.Skim
                           (ChiefDeskUi.skim: SkimSheetUi, skimCardLines; Keep it clean = ChiefDeskBack, Skim ₱N -> SkimProject,
                           skimToast). A SCANDAL lead's chips Ledger / Witness / Photo and LeadUi.note (scandalEvidenceLine);
                           scandal facts carry the lead's / story's project and the scandal's pesos, strong by evidence, Nora's
                           stories NORA_BYLINE; scandalEvidenceToast for its pieces; the Fund board tags receipt-less entries
                           No receipt and Note it prefers that project's lead. Photo mode's card has Use as evidence
                           (PhotoCardUi.evidence) when the shot proves an open SCANDAL lead -> UsePhotoAsEvidence ->
                           NoteEvidence(PHOTO, photoId). The morning a scandal story runs toasts HEARING_TONIGHT (WorldUiState
                           .hearingToast, after the council toast). NightSummary.hearing for the player official waits as
                           WorldUiState.hearing until the summary, results and set cards are gone, then plays hearingScene as a
                           HeartSceneUi (hearing set: nothing sent; the senior villager councilor, else Rosa), then the outcome
                           and scandalSalesToast. People: PersonProfile.caught (WONT_RUN_AGAIN) for caughtOut villagers
                           Fix requests (CTL-892, Requests.kt, RequestsViews.kt; docs/design/tools/gen_fix_spots.py): the village's five
                           map objects `use: fix` `spot: <FixSpots id>` (16 x 16, no sprite or collider; the bridge rail stands at the
                           bridge's west foot, since the River fishing spot covers the bridge and would win the button); the board's
                           cards show FIX too (RequestCard.fix / .storm: "Fix the plaza fence", the cost line "1 h · 15 stamina · Labor"
                           for "You have N", a Storm tag = Mark/Storm + "Storm" in statusWarning), requestMarks and the phone home's
                           counts cover both kinds, giveOffer stays BRING. fixSpotsShown (spots of every FIX on the board,
                           WorldUiState.fixSpots) hides the other fix objects from reach and draws fixDecals (`Prop/Broken fence` /
                           `Prop/Broken roof` by FIX_DECALS, ground decals under the actors, only when the atlas has them, ids from
                           -1500) while one is open or taken. Verb.Fix (Icon/Repair; fixVerb): Fix at a spot you took, Disabled "Too
                           tired" / "Too late" from the engine's fixRefusal, "Not taken" while open, "Taken" by another player;
                           Fix sends FinishRequest(id, spot), plays `FX/Hammer` on the spot, floats the pay and XP and toasts "Request
                           done: Rudy paid ₱450." The Map app marks the spots you took (PhoneMap.fixMarks: `Mark/Request`, or a
                           statusWarning dot without it)
                           Upkeep and closures on screen (CTL-1031, D-1504; Upkeep.kt, core:ui TownTexts' upkeep words): the town
                           board's Town tab from Town has the Upkeep section (TownBoardUi.upkeep, upkeepSection: "Every Sunday from the
                           Fund: ₱1,000", a row a built upkeep building "₱500 a week" or "Closed · owes ₱1,000" in statusDanger); the
                           Fund board's Out line "Upkeep" lists "Rainy 7 · health center · ₱500" (the village named nobody); the Chief's
                           desk home ChiefDeskUi.upkeep "Upkeep this Sunday: ₱N" (upkeepDue); the jobs board's Health desk card from Town
                           while the health center is closed: Disabled "Health center closed" (healthDeskClosed); the Daily's and the away
                           card's upkeepNews (buildingClosedLine now, buildingReopenedLine last night), the BUILDING_CLOSED / _REOPENED
                           notices in the same words; the night's village lines nightUpkeepLines ("Upkeep: ₱N from the Fund" from the
                           night's FundLine.UPKEEP entries, closures); WorldUiState.closureToast, a Warning after the hearing toast
                           The regional fair on screen (CTL-999, D-1504; RegionalFair.kt, RegionalFairViews.kt, core:ui TownTexts' fair
                           words): the town board's third tab Fair from Town (TownBoardTab.Fair, TownBoardUi.fair: FairRowUi "Cool 20 · in the
                           City · against 3 villages", the entries' status, a category each with the village's entry "Gold tomato · Mara · 86"
                           or "A villager's entry", Yours, **Enter** -> OpenFairEntry -> TownBoardView.fairEntry: the entry sheet in the board
                           (fairEntrySheet: the contest sheet's ContestRowView rows by judgedScore, the best preselected, SelectFairEntry,
                           EnterFair -> EnterRegionalFair, Disabled with fairRefusalLine), Back to the Fair tab. CalendarMark.Fair (Mark/Festival)
                           on Cool 20 from Town (isFairDay); Today the day before (fairTomorrow). WorldUiState.fairResults (fairResultsCard from
                           NightSummary.fair, every human: rankings, won / lost lines, +3 reputation and the plaque line for a winning entrant)
                           after the contests' results, before the election's
                           The prize animal and best stall on screen (CTL-1029; RegionalFair.kt, Animals.kt, core:ui TownTexts' fair words):
                           the Fair tab's four categories; FairCategoryRowUi.preview ("Your best pig · 91" by animalFairScore, "Your
                           stall · 62" by stallFairScore), .parts ("12 regulars +24 · 40 sold yesterday +8"), .blocked (fairAnimalRefusal /
                           fairStallRefusal in fairRefusalLine's words: "No grown animals", "No stall to enter", the desk's) Disabling Enter.
                           The animal's Enter -> OpenFairEntry(ANIMAL): the picker (FairEntrySheetUi.animals: FairAnimalRowUi "Pig 3", score,
                           "Happiness 85 · fed two days +10", hearts; best preselected; SelectFairAnimal -> TownBoardView.fairAnimal) -> EnterFair
                           -> EnterRegionalFairAnimal; the stall's Enter -> WorldAction.EnterFairStall -> EnterRegionalFairStall; toasts
                           fairEnteredToast with fairEntryName ("Hen", "Stall"). The coop / pen sheet: AnimalRowUi.atFair "At the fair on
                           Cool 20", Butcher and Sell live Disabled "At the fair" (animalAtTheFair). The results card names "Pig · You" /
                           "Stall · You" on the village's row of the four rankings
                           The region map (CTL-1000, D-1501; PhoneRegion.kt, PhoneRegionViews.kt): the Map app's tabs Village · Region
                           (MapTab, SelectMapTab; PhoneScreen.Map.tab / .region, PhoneMap.tab / .region). RegionMap from regionMap(player,
                           youAt, selected, elsewhere): flat shapes in 160 x 120 units (the sea right, roads, RegionPlace VILLAGE / COAST /
                           QUARRY / CITY / ISLAND; closed ones faded, their chips "Coast · Opens with the fishing pier"), the pin at you
                           (regionOf(map id): quarry and cave = QUARRY, every other map the village), SelectRegionPlace -> RegionCard: open
                           "Quarry · 40 min by jeep · ₱25", "Jeeps 06:00–18:00 from the jeep stop", "Travel from the jeep stop" (coast /
                           city "Its map comes in a later update."); closed "Coast · opens with the fishing pier", each missing project's
                           line ("Fishing pier: ₱22,400 of ₱40,000" and the bar, building, not started), COUNCIL_PICKS; the island "A later
                           update". On a server ServerInfo.spots' map ids give "Kai is at the Quarry" (card and under the map; a room counts
                           as the village). Words in core:ui TownTexts (Route.title, routeTripLine, ridesLine, whoIsAtLine, ...)
                           The bicycle on screen (CTL-1001, Vehicles.kt): the Hardware Store's Tools tab row StoreItem.Vehicle ("30 kg · 12
                           min across the village", Buy · ₱1,200, Owned) and StoreItem.RepairVehicle; the bag's BagTab.Vehicle (VehiclePanel
                           from vehiclePanel(player, indoors): condition bar, Ride / Get off -> WorldAction.Ride -> RideVehicle, "Ride outdoors"
                           indoors, the worn and repair lines); riding (HudUi.riding, speedFactor 20/12 unless worn) the walker moves faster
                           and tilesPerWalk sends one Walk(1) per 10 tiles (6 on foot or worn); a door into a room sends RideVehicle(false);
                           the HUD clock's "On the bicycle" chip; firstRideToast (VM memory); the trip sheet's TravelSheet.bicycle ->
                           Travel(walk, by = BICYCLE)
                           Vehicles on screen (CTL-1006, D-1502; Shops.kt, Vehicles.kt, core:ui VehicleTexts.kt): the Hardware Store's
                           StoreTab.Vehicles after Furniture (the bicycle left Tools): a row a kind the table sells ("60 kg · 20 min
                           across the village · no fuel", "40 kg · 7 min · ₱20 fuel a day ridden" from fuelPrice), Buy · ₱N / Owned,
                           LICENSE_NEEDED under a motor row without a license (it still buys), StoreItem.Lease (Lease · ₱300 a day ->
                           LeaseTricycle; End lease asks: StoreSheet.endLease, ConfirmEndLease -> EndLease), repair rows for each owned
                           vehicle below 100 or broken; StoreSheet.note FUEL_INDEX_LINE while a fuel event runs. The bag's Vehicle tab
                           (VehiclePanel: license line, a VehicleCard an owned or leased vehicle: condition bar amber below 50 / red
                           broken, fuel, cargo, parkedLine (carport), Ride / Get off (Disabled Broken down / License needed / Ride
                           outdoors), WorldAction.RepairVehicle, WorldAction.CallMechanic while broken, each Disabled with the engine's
                           words). HudUi.ridingChip "On the motorcycle"; one first-ride toast a kind; TravelSheet.vehicle /
                           vehicleKind (was .bicycle): the ridden vehicle's row, else the bicycle's; the night's VEHICLES line "Vehicles"
                           The license test, breakdowns and storms on screen (CTL-1007, D-1502; License.kt, LicenseViews.kt,
                           Breakdowns.kt, core:ui VehicleTexts' licenseQuestion(id): the ten questions' words, answers at the
                           engine's LicenseQuiz indexes): at the chief desk **License test** (WorldUiState.licenseButton, unlicensed,
                           on top of the desk's stack) -> OpenLicenseTest -> licenseTest (LicenseTestUi from licenseTestUi(player,
                           LicenseView): Intro "₱300: 5 quick questions about the road. Pass with 4.", Take the test · ₱300 Disabled with
                           licenseRefusal's words -> StartLicenseTest; Questions one a screen, answers in Compose state (LicenseQuizRun)
                           -> SubmitLicenseTest(answers) -> TakeLicenseTest; Result licenseResultLine), CloseLicenseTest / Back. The
                           morning after a breakdown (PlayerNight.vehiclesBroke) the card's first line brokeDownMorningLine
                           (withBreakdowns, last in the chain), then WorldUiState.breakdown (BreakdownCardUi, VM memory brokeDownKinds,
                           while still broken): Walk it home (WalkItHome) / Call a mechanic · ₱N (CallMechanic; before 06:00
                           "Wait N min, then call" -> WaitForMechanic: Wait then call). VEHICLE_STORM worded by the player's one
                           vehicle (Player.stormNoticeText; vehicleStormNotice(strength, carport, kind?)) in Messages and as a Warning
                           toast from 18:00 on the eve, once; LandfallCard.vehicles "Tricycle −20% condition" (PlayerNight.vehicleDamage)
                           Driving the tricycle (CTL-1009, D-1503; Transport.kt, TransportViews.kt, core:ui VehicleTexts' terminal words):
                           at the chief desk **Tricycle franchise** (WorldUiState.franchiseButton until Player.franchise, on top of the
                           desk's stack) -> OpenFranchise -> franchiseCard (FranchiseCardUi: "₱1,500 at the Village Hall, then ₱150 a
                           season.", Get it · ₱1,500 Disabled with franchiseRefusal's words) -> BuyFranchise, toast FRANCHISE_BOUGHT.
                           The jeep stop (`use: stop`) is terminalVerb before stopVerb: on a tricycle with a franchise Verb.JoinLine
                           (JoinTerminal("stop"), toast joinedLineToast "You're 2nd in line, behind Mara. Rainy days bring more
                           riders."), in line Verb.WaitRider (Wait to the next arrival, ≤ 60 min; Disabled "No riders" after the day's
                           last); HudUi.lineChip "Line · 2nd"; leaving the line the same day toasts LEFT_LINE. WorldUiState.passengerCard
                           (passengerCard(player, driving): ridesFor's first, "Celine, to the market." / "₱15 inside the village; she
                           pays when you arrive.", Pass -> PassRide (passedToast: next driver / Raf), Take her -> WorldUiState.driving
                           (VM memory) -> the drive card "To the market · 3 min", Drive fills a bar over DRIVE_BAR_MS in Compose state,
                           then DriveRide -> TakeRide, toast "+₱15 · +6 Labor XP"; Back: drive card -> passenger, passenger -> Pass). The
                           night summary's Transport section (NightSheet.transport / transportNet, transportLines: "Tricycle rides · 9"
                           with FARES_EARNED, Fuel, Tricycle lease, "Transport net"; the rides from the VM's ridesByDay, terminal.done)
                           only on a day with a ride; moneyLines include it
                           Town vehicles and the jeepney on screen (CTL-1015, D-1502, D-1503; Jeepney.kt, core:ui TransportTexts.kt): the
                           Vehicles tab lists the multicab and the jeepney (townVehicleRow): below Town greyed TOWN_ONLY "Town", at Town
                           **Order · ₱60,000** with FROM_THE_CITY (or the refusal), ORDERED while Player.vehicleOrder waits, toast
                           orderedToast; the morning card's first line vehicleArrivedLine (withVehicleArrived, PlayerNight.vehicleArrived).
                           The desk's license button is **Professional test** once licensed from Town (licenseTestOffered;
                           LicenseView.professional: proLicenseIntro, proLicenseQuestion pro-1..12 at the engine's indexes,
                           TakeLicenseTest(professional = true), proLicenseResultLine). **Route franchise** (routeFranchiseOffered: Town, a
                           jeepney, not held) -> the franchise card with FranchiseCardUi.route -> BuyRouteFranchise. The jeep stop on the
                           jeepney with the route franchise is jeepneyVerb before terminalVerb: Verb.DriveTrip with InReach.label "Drive
                           9:00 trip" (the context button reads label before the verb's), Disabled "Next trip 12:00" / "No trips" / "Trip
                           taken" / "Storm"; Use -> WorldUiState.jeepneyTrip (jeepneyTripTitle, a bar over DRIVE_BAR_MS from the start,
                           Back stays) -> WorldAction.DriveJeepneyTrip -> Action.DriveJeepneyTrip("stop"), toast rideDoneToast. The bag's
                           tricycle / jeepney card: driverButton (**Hire a driver · ₱250 a day** -> HireDriver, **Let go** -> FireDriver),
                           "Driver hired", Ride Disabled WITH_DRIVER while the driver has it out. The night's transport section adds
                           "Jeepney trips · 3" (the VM's jeepneyByDay: JeepneyDay from Player.tripsToday) and the driver's line
                           (PlayerNight.driver: "Driver: 8 rides · ₱120 − ₱250 wage", net; its wage out of Today's helper wages)
                           Hauling and leasing out on screen (CTL-1016, D-1503; Hauls.kt, LeasingOut.kt, core:ui HaulTexts.kt): the jobs
                           board's Requests tab has chips All · Deliveries (RequestFilter; ChooseRequestFilter) and on Deliveries Fits my
                           vehicle · All (ChooseDeliveriesFit; default Fits while riding): a HAUL card "Haul 120 kg rice", "Market →
                           Eatery", the pay, the requester, the cargo line (haulCargoLine: "Fits your tricycle (150 kg)" green / "Needs
                           120 kg of cargo" / "Ride a vehicle"), Take it; a loaded one of yours reads Loaded (no Drop). Requester marks
                           skip hauls (marked()). A taken haul's stop (haulStop: from until loaded, then to) gets a one-tile `haul`
                           interactable (haulThings) at the village place's tile (NeighbourPlaces.placeTile) or the quarry's `arrive`
                           spawn; on or beside it Verb.Load / Verb.Deliver win the context button (haulVerb: Disabled "Ride a vehicle",
                           "Needs cargo" with tooSmallDetail, "Too late") -> PickUpHaul(id, place) / FinishRequest(id, place), toasts
                           haulLoadedToast / haulDoneToast; HudUi.cargoChip "Cargo 120 / 150 kg" while loaded; the Map app marks both
                           places (haulMarks, in fixMarks). The Hardware Store's Vehicles tab: the tricycle row Buy another · ₱18,000
                           with "Fleet 2 of 3" (Owned at fleetMax); other players' LeaseOffers as StoreItem.Lease(kind, from) rows
                           ("Mara's tricycle", Lease · ₱250 a day -> LeaseTricycle(from)) before Raf's; Lease it out (StoreItem.LeaseOut,
                           StoreRow.stepper BoundaryStepperUi: −₱50 / +₱50 inside boundaryRange, StepLeaseBoundary; Offer · ₱300 a day ->
                           OfferLease) while tricycleToLeaseOut, then Offered · ₱300 a day · Withdraw (StoreItem.WithdrawLease ->
                           WithdrawLease); "Leased to Kai · ₱300 a day" (StoreItem.LeasedTo). The night: "Deliveries" out of REQUEST_PAY
                           (the VM's haulPayByDay) and "Boundary from Kai" / "Boundary to Mara" a lease (boundaryParts from the evening
                           state, boundaryByDay) when they add up to the BOUNDARY flow
                           The Trades on screen (CTL-1019, Trades.kt, TradesViews.kt, core:ui TradesTexts.kt): the Hardware Store's Tools
                           tab ends with Materials (StoreItem.Material: lumber `interior/chair-wood` (LUMBER_SPRITE; `Icon/Support beam` isn't
                           in the lists), spare parts `Icon/Repair`; StoreRow.amount stepper SetMaterialAmount, Buy · ₱N -> BuyMaterial); the
                           Furniture tab lists the workbench and, for built pieces in the box, "Built by you" Sell · ₱N (StoreItem.SellBuilt ->
                           SellFurniture). At the chief desk **Trades course** tops the stack until certified (WorldUiState.tradesButton) ->
                           OpenTradesCourse -> tradesCourse (TradesCourseUi: intro and Enrol · ₱1,500 Disabled with enrolRefusal, or "Classes 1
                           of 3 · next: today 18:00" and "Finish by"; EnrolTradesCourse -> EnrolCourse). From 18:00 to 18:30, enrolled with no
                           class today, the desk's verb is Verb.Class (classVerb) -> AttendClass, classDoneToast / CERTIFIED_TOAST; Today's
                           "Trades class at 18:00" (tradesClassLine). A placed workbench's `use: workbench` is Verb.Build (Disabled "Not
                           certified") -> WorldUiState.workbench (WorkbenchUi: header, a WorkbenchRow a BuildSpec with have lines, locked
                           "Trades 3", Build · 1 h -> BuildPiece -> BuildFurniture, builtToast; Repair tools: RepairRow -> RepairAtBench ->
                           RepairTool(atWorkbench = true)). core:ui skillUnlocks / xpSources(TRADES): the course, builds and repair things
                           Repair requests on screen (CTL-1020, RepairRequests.kt; core:ui TradesTexts' repair words): the board's REPAIR
                           cards (RequestCard.repair: repairTitle "Fix Rosa's water pump", repairLine "At the plaza · 1 h · 10 stamina · 1
                           spare part · Trades 2", the Trades tag (`Icon/Repair`) beside the name, RequestCard.note NEEDS_TRADES_COURSE while
                           not certified; Take still works). A one-tile `repair` interactable (repairThings) at the place's tile
                           (NeighbourPlaces.placeTile) for each place where you took a REPAIR (repairPlaces) -> Verb.Repair (Icon/Repair;
                           repairVerb: Disabled with repairRefusal's words Not certified / Trades 2 / No part / Too tired / Too late;
                           repairAt: the first repair there the engine accepts) -> FinishRequest(id, place), FX/Hammer, the pay float,
                           repairDoneToast; the Map app marks them (repairMarks, in fixMarks)
feature/settings         ✓ the settings screen (CTL-815, D-207): SettingsKey(fromGame), SettingsViewModel, SettingsRoute
                           (opened from the title's Settings and the pause menu); tabs Display and Saves; phones:
                           Text and buttons Normal / Large, Left-handed, Language, the version; desktop: the right side
                           panel (220 art px): Window (UI scale Auto / x2..x4, only what the window height fits;
                           Fullscreen), Display, the Controls key list. Toggles are SegmentedChoice chips. No Sound or
                           Vibration rows yet; High-contrast HUD On draws the UI in ThemeMode.HighContrast (CTL-818)
                           Saves (CTL-816, SaveFiles.kt, SavesViews.kt): the Saves tab (phone) or section (desktop):
                           Export picks a filled slot -> SavesRepository.exportFile (the game in play saved first) ->
                           the platform save dialog, `cutetownlife-<village>-<slot>.ctlsave`; Import: the open dialog ->
                           readSaveFile (not a save: "That file isn't a Cute Town Life save", nothing changes) -> the
                           slot picker (the game in play disabled; a filled slot asks with ConfirmDialog) -> importFile.
                           The dialogs are SaveFileExporter (rememberSaveFileExporter: desktop AWT FileDialog, Android
                           CreateDocument / OpenDocument, iOS UIDocumentPickerViewController); the VM asks for one as
                           SavesUi.request and the route hands back FileDone(FileResult)
                           World (CTL-817): the third tab (desktop: a section), only when the pause menu opened Settings over a
                           running game (SettingsViewModel's fromGame, a Koin parameter from SettingsKey.fromGame): Cave
                           danger Real / Mild / Off with a line each (WorldSettingsUi) -> the engine's SetCaveDanger; the
                           chips locked while a player is in the cave; the cave sheet's danger line reads the same tunable
                           CTL-960: the World tab and character creation's World row also set Politics and Incidents (SegmentedChoice,
                           core:ui DramaTexts' titles and lines) -> SetWorldDrama / NewGame(politics, incidents), defaults Drama / Normal
feature/play             ✓ playing together (CTL-986, D-1001): PlayTogetherKey, HostSetupKey(slot?), HostingKey(slot), JoinKey
                           (playModule). The title's Play together (under New game) -> Play together: Host a game / Join a game
                           cards and "Everyone needs the same game version (v0.1.0)"; HostPlatform (expect platformHost: Android
                           4 players, PC 8, iOS can't host: the card disabled, "iPhone and iPad can join. Host on Android or a
                           PC."). Host setup (HostSetupViewModel): World (the saves, the last picked; New world -> CreateKey(slot,
                           forHosting = true), back here with it picked), Players 2..max, Timer Off / 10 / 20 / 30, Who joins Wi-Fi
                           / Address, Password (empty none, at most 16), World rules · Edit (opens the slot as the running game,
                           then SettingsKey(fromGame = true); Back closes it), Start hosting -> ServerGames.host -> HostingKey
                           (only the title under it); a refusal is a Danger toast
                           The hosting screen (CTL-987, D-1001; HostingViewModel.kt, HostingScreen.kt): the join card (core:ui's
                           QrCodeView of HostedGame.joinLink, never the password; the address and port, the world, Wi-Fi / Address,
                           Password on / No password); Players (n of max): the host's row, then guests (picture from the look through
                           the atlas, PlayResources = the app's Res; an initial square without it), role, the ping dot (PingTone:
                           < 80 ms positive, ≤ 200 warning, above danger, null Offline) and "···" (Kick / Ban, each a ConfirmDialog
                           -> ServerGames.kick / ban); free places show HostedGame.neighbours ("Butcher · AI"), else "Open place";
                           Banned with Unban; Play -> WorldKey; Stop hosting asks ("Everyone goes back to their title. The world
                           saves first.") -> stopHosting -> the title. Landscape / desktop (the PC host window): join card, buttons
                           and the log left (HostedGame.log newest first, "Dry 14 · Mara joined"), the players table with Today
                           (Asleep, Up · 18:40, Away · helpers on) right
                           Joining (CTL-988, D-1002; JoinViewModel.kt, JoinScreen.kt): Recent (ServerGames.recentWorlds, "Mara (Vendor) ·
                           Dry 14", last played) -> join(Address(address, port, worldId)); On this Wi-Fi (gamesNearby() collected only
                           while the screen is subscribed: "Searching", world, "Nhick's game", n of max, tags Password / Full / Needs
                           vX, the last two disabled with why), the empty line, Scan code (Disabled "Coming soon"), Address (host and
                           port 1..65535, default 4040), Join. The password sheet ("Nhick set a password", Remember for this game ->
                           join's remember), the joining card (four steps and a bar, Cancel), one error sheet a JoinFailure
                           (JoinUiState.errorFor; NeedsPassword opens the password sheet), First visit (people: the host, players, AI
                           neighbours) -> Make my character -> CreateKey(SERVER_SLOT, forJoining = true) (feature:setup: no village,
                           pet or World rows; ServerGames.makeCharacter -> SetupDestination.Joined, back to Join); the join keeps
                           running in viewModelScope under the creator; InWorld(kit) -> the Welcome kit card (Start playing) or
                           straight to WorldKey(SERVER_SLOT)
feature/<name>             phone, host, photo, collections, shop
server                     Ktor game server, runs core:sim
tools/sim-bots           ✓ JVM: plays seasons/years with bots on the real engine, checks Balancing targets
                           World runner: many players on one engine, scenarios as JSON in tools/sim-bots/scenarios/
                           (a scenario's "overrides" are tunable name -> value; reports and CSVs start with them)
                           The solo scenarios' fifth seat and server-4's neighbor are a Fisher (CTL-702; a Farmer
                           stood in before)
                           Actors may join late ("joinDay"); scenarios may schedule town "projects" ({day, size})
                           and economy "events" ({kind, day, days?, strength?, item?}; events-all.json: one of each)
                           Play styles per actor ("style"): CAREFUL, CASUAL, GREEDY, IDLE, WAIT_AT_DAWN, layered on each
                           role's brain in core:ai; their numbers are Tunables (casual*, idle*), their rolls the actor's own
                           CSV export: actors.csv, town.csv, goods.csv, milestones.csv, events.csv (+ days.csv and
                           prices.csv with --daily; days.csv stock_spoiled: what a vendor's stock that spoiled cost, CTL-848)
                           Checks: every world run prints a checks table (median of seeds, advisory), bands in
                           tools/sim-bots/checks.json (read at run time, no rebuild); sweep.csv gets check_<id> columns;
                           a check marked "reportOnly" is measured but gets verdict "report" (Money supply, CTL-407)
                           No losing role, Roles even (per day, CTL-802), Steady progress (CTL-501) and Early targets (CTL-509) measure operating income: income
                           less upgrades and animals bought; upkeep, rent and taxes stay in; held inputs (feed, a
                           butcher's feed corn) count when used, first in first out at cost (HeldInputs, CTL-515;
                           days.csv inputs_held / inputs_kept, actors.csv inputs_kept); feed eaten by an animal that
                           hasn't produced (a chick, a pig) stays held with it and leaves when it is butchered or sold
                           (CTL-520); a vendor's stock (bag, stall, its sell orders) is held the same way, spent when sold,
                           spoiled or thrown away (CTL-842; a night's deliveries held before its sales and spoilage, CTL-846); the butcher's Early targets: week 1 ≥ −₱100, days 8–14 ≥ −₱10; the fisher's and the
                           vendor's their own (CTL-834, CTL-840): week 1 ₱700–1,200, days 24–30 ₱1,200–1,800; the worker's
                           week 1 the same ₱700–1,200 (CTL-844: side jobs from day 1), days 24–30 ₱1,200–1,800 (CTL-851; the perk 19); the farmer's week 1
                           ₱600–900 and a climb, days 24–30 ≥ climbMin (2.5) × week 1 (CTL-841); the vendor's and the butcher's
                           readings are report only in the servers their `reportOnlyIn` lists (server-4, server-4-live, server-8,
                           idle-server, latejoin), printed with demand per stall (CTL-849; SeedTables.scenario, Measure.reportOnly)
                           The 30-day bot report (`run`, BalanceGateTest) averages each day's cash change less
                           MoneyFlow.UPGRADES too (DayReport.operatingNet, CTL-834)
                           `payback`: the stall display (₱1,200) pays back within 28 days for a vendor alone, bought
                           on day 1 and measured over the first season (DisplayPayback.paysBack, the test's verdict
                           too); the year table under it is report only (CTL-510)
                           Jobs vs business (Design Review M2, CTL-507; CTL-852): the worker's side-job pay per shift
                           hour (actors.csv shift_hours) over the median business role's operating income per working
                           hour (working_hours: first action to bed, waiting included), 25–45% in the Village
                           (advisory); the old per-active-hour reading and each role's hours a day in the detail;
                           CTL-860: report only in the servers its band's reportOnlyIn lists (as Early targets'), the
                           detail names the median business role
                           Trade between players (CTL-408): board sales over goods sold from season 3 (report only
                           since CTL-521); its detail shows the share through supply contracts (actors.csv
                           contract_sales, CTL-511), split into crops and meat and eggs (the butchers' deliveries, CTL-519)
                           Things to spend on (CTL-407; CTL-884): judged from year 2; the detail adds the whole run per
                           role and the year each role's careful actors bought house upgrade 1 and 2 (milestones.csv)
                           Inputs from players (CTL-521): what vendors and butchers buy from players (board purchases)
                           over all they buy for their work (also wholesale and feed), by value, ≥ 40% from season 3
                           (advisory; aim in server-4 and server-8); its detail splits it by role
                           Mining (CTL-704): actors may be miners ("miner": true, a farmer or a worker); scenarios
                           miner-worker and miner-farmer (quarry from day 29, danger REAL); actors.csv miner,
                           mining_hours, mining_income (the mining actions' clock time and money), mining_trips,
                           mining_injuries, mining_days_lost; checks Heeding warnings is safe (careful injured < 1% of
                           trips), Ignoring warnings costs little (greedy ≤ 2 days lost an injury), Mining pays (careful
                           mining an hour 60–90% of the median non-miner role; CTL-839: non-WORKER miners only, the
                           worker-miner's reading in the detail); Jobs vs business leaves mining hours out;
                           quarry_pass (actors.csv, days.csv): the pass is an asset, out of operating income (PO, #181)
                           Bad luck (CTL-829): on operating income before scheduled upkeep (land tax, repairs, crop
                           insurance's premium (CTL-843; its payout is income), and
                           days.csv's plot_rent, a season's first night), the 7 days' shortfall below good days netted;
                           CTL-837 (PO on #232): each storm against its storms-off twin (SeedTables.twin: every world
                           run plays the same seeds with stormTenthsPerSeason empty, stormTwins; run time doubles;
                           --solve only when bad_luck is a target, sweeps never: n/a there): the 7 days from landfall,
                           twin less storm run, in the twin's good days (28 days' mean, ≤ ₱0 skipped); storms ≤ 2.0 and
                           super ≤ 3.0 every role (median over actors and seeds), the 7th day's mean shortfall ≤ 0.33
                           (maxLastDay) every role (median of seeds), not back = roles above it. CTL-831's calm-window
                           reading (p90 storm less p90 calm) prints in the detail, report only. Income in every event
                           reads the same income
                           Income in every event (CTL-845): each event's window (event + 7 d) against the
                           events-off twin (eventTwins, SeedTables.eventTwin: every world run plays the same seeds with
                           economy events off, the findings' events-off run too; --solve only when event_income is a
                           target, sweeps never: n/a there); a window the twin also loses (≤ ₱0) is the role's rhythm,
                           report only; the findings print each window against the twin and a ±1..3 d phase reading
                           Town projects (CTL-932): World(aiChief = false) turns the AI Chief off unless the scenario's overrides set
                           government.aiChiefBuilds (World.aiChiefIn); scenario solo-chief.json turns it on (no scheduled projects, no
                           quarryOpensDay) and the world report prints each project's median funded and finished night (projectReport,
                           World.projectDays; report only)
                           Incidents (CTL-956): World plays drama.incidents OFF and drama.politics CLEAN unless the scenario's overrides
                           set them (World.dramaIn -> DramaKept, Tunables.withDrama); the 30-day bot report (BOT_TUNABLES) and `payback`
                           too. solo-incidents.json turns incidents on; World.incidents counts each player's thefts, units and sick days
                           and the world report prints them per role (incidentReport, report only)
                           Growing pains (CTL-1024): World plays government.town.pains.enabled false unless a scenario's overrides set a
                           government.town.pains key (World.painsIn, Tunables.withPains)
                           Hauls (CTL-1014): World plays requests.haulChancePercent 0 unless a scenario's overrides set it (World.haulsIn,
                           Tunables.withHauls): a haul only takes a BRING's room and moves request ids (haulsLeaveTheBrainsPlayAsItWas)
                           Findings (CTL-409): WatchedTable sees every action (corn in and fed, harvests, board fills)
                           and the evening state; days.csv gets idle_stall, feed_held and corn columns
                           Storms on and off (CTL-837, Findings.stormCosts = BadLuck.roleCosts): the findings print each
                           role's storm cost against the twin, income by season both ways, and Bad luck on the twin
                           at the storm run's landfall days
                           Feed corn chain (CTL-807, CornWatch): days.csv's corn_* / feed_* chain columns (orders,
                           contracts, plantings, fills, deliveries, feed stock, the corn price at feeding); the
                           findings print it per season (links 1-4: butchers' orders, farmers' corn, trades, feed stock)
                           Board sell orders (CTL-882, PostWatch, World.sellPosts): the findings print each role's
                           and good's sell orders posted, units, listing fees and units filled
                           Inputs by good (CTL-861, DayWatch.bought, OfferWatch): the findings print what vendors and
                           butchers bought by channel (wholesale, feed store, board both ways, contract; units and
                           pesos, the share from players by value, each good's share of all) and every buy offer (made,
                           price, signed, came down with the farmers' reasons)
tools/atlas              ✓ JVM, no UI deps: builds the atlas (CTL-401) from the packs + our art + the sprite lists in
                           docs/design/atlas/ (sprites.json, interior-v1.json, characters-v1.json, our-art-v5.json;
                           characters-v1.json lists layers x animations, expanded to one strip a direction, and its
                           looks go into atlas.json; pack `people` = Cozy People's Character v.2; its `families` are
                           the D-106 creator (CTL-610, Palettes.kt): each style cut once as an index sheet (a pixel's
                           index = its colours across all the style's columns; the pack's colours share no one base)
                           and each colour a table index -> ARGB, atlas.json `layers` (id -> sheet, palette) and
                           `creator` (option groups, layer ids); the build prints size and free space): atlas.png/json
                           (shelf-packed, 1 px gap, power of two, max 2048), farm-terrain(-wet).png (wet recipe ported
                           from wet_terrain.py), interior.png, manifest.json (SHA-256s). Deterministic bytes. Lives on
                           Drive (Atlas/vN), never in git; gradle/atlas.properties pins the version and manifest SHA.
                           `fetch` verifies and copies it (what :composeApp:fetchAtlas runs). Tests draw fixtures.
                           CTL-910 (MapSheets.kt): `build --maps <dir>` (default docs/design/maps) copies every pack sheet
                           the maps' embedded tilesets name (`image: packs/<pack>/<path>`, as the web studio saves them)
                           whole as `sheet-<pack>-<path>.png` (flat; the farm terrain and interior keep their names);
                           atlas.json `sheets`: image path -> { file, wet? }; sheets the packs lack fail the build, all
                           listed with their maps; an external tileset (`source`) fails too
                           CTL-911 (MapCheck.kt): `mapcheck [--maps <dir>] [--needs <json>]` (`./gradlew :tools:atlas:mapcheck`)
                           checks the maps against docs/design/maps/needs.json: errors for a need missing or there twice
                           (`many` allows more), a door whose target map / spawn is missing, whose spawn is blocked or walks to
                           no door back out, or that the map's entry spawn (player-start, door, arrive) can't walk to (a door
                           counts as reached from a tile beside it: the player bumps into it), a `building/` / `house/` sprite
                           with no collision rect, a studio `piece` with collision=true and no rect with its `piece` id, a
                           game object not wholly on the map (art may hang over the edge, not lie wholly off), a gid in no
                           tileset or an external tileset; warnings for `placeholder=true` objects (CTL-913: errors for a placeholder that is art (a tile object or a
                           `piece`), a collision rectangle, or touches another object of its layer or a collision rect). Walkability mirrors
                           core:render's CollisionGrid in plain JVM code. MapCheckTest's theRealMapsPass runs it on the repo
```

## Dependency rules

Enforced by `KmpFeatureConventionPlugin` (the build fails on a violation):
- A feature never depends on `core:netplay`, `core:saves`, `core:database` or `core:datastore`.
- A feature never depends on another feature. Cross-feature navigation goes through `composeApp`.

By convention:
- `core:model` has no project dependencies. `core:sim` depends only on `core:model` and `core:common`, so the
  phone, the server and the bots run the same engine.
- `core:ai` depends only on `core:sim`, `core:model` and `core:common` (enforced in `core/ai/build.gradle.kts`: the
  build fails on any other project dependency), so the game's AI neighbors and the bots run the same brains.
- Source modules never depend on each other. Only `composeApp` depends on everything.
- `server` and `tools/sim-bots` never depend on UI modules.

## State management

Same as Shin: one immutable `UiState` per screen as a `StateFlow` (`stateIn(WhileSubscribed(5_000))`), one sealed
`Action` handled by `onAction`, navigation through callbacks into `*Route` composables, snackbars as state.
No custom Reducer/BaseViewModel in the UI. The engine's `reduce` is domain code in core:sim. Per-frame values
(player position, camera, animation) stay in renderer/Compose state, never in a StateFlow per frame.

## Release builds

Set up with [mobile-release-kit](https://github.com/nhickf/mobile-release-kit) for Android and desktop; the iOS
lanes and workflow are the next release-kit step now that `iosApp` exists. Store setup and the per-release checklist: `docs/release/SETUP.md`.

- **One version source:** `app-version` in `gradle/libs.versions.toml` (versionCode = major × 10000 + minor × 100
  + patch). Every store upload needs a bump.
- **Signing (Android):** `CTL_KEYSTORE_FILE`, `CTL_KEYSTORE_PASSWORD`, `CTL_KEY_ALIAS`, `CTL_KEY_PASSWORD` as Gradle
  properties or env; keys live in `~/.secrets/cutetownlife/` and CI secrets only. Without all four the release
  build is unsigned.
- **R8:** `composeApp/proguard-rules.pro` (app rules) + `composeApp/proguard-release-kit.pro` (kit rules). Test a
  rule change with a real release build on a device.
- **fastlane** (`bundle exec fastlane …`, config from `fastlane/.env.default` + a git-ignored `fastlane/.env`):
  `android internal` (build + Play internal track), `android promote to:<track>` (local only; production needs
  `confirm:true`), `doctor`.
- **Workflows (manual, main only):** *Release (Android)* (`release-android.yml`, signed AAB + R8 mapping, optional
  upload to internal) and *Desktop packages* (`desktop-packages.yml`, unsigned .dmg / .msi / .deb). Both refuse to
  run on any branch but `main`, and `android internal` refuses locally too (`release_branch!` in the Fastfile;
  `RELEASE_BRANCH` overrides). Google requires the first AAB to be uploaded by hand in Play Console.
- Claude asks before any fastlane, `gh release` or `gh workflow run` command and never runs store uploads on its own.
- The kit's Fastfile test: `GITHUB_REF_NAME=main ruby <kit>/tests/fastfile_harness.rb fastlane/Fastfile` (the
  harness runs outside git, so it needs the branch set).

## iOS app

- `iosApp/` follows the KMP wizard template, like Shin: `iOSApp.swift` and `ContentView.swift` host
  `MainViewControllerKt.MainViewController()` with `.ignoresSafeArea()` (Compose pads for the system bars itself).
- Open `iosApp/iosApp.xcodeproj` in Xcode and run the `iosApp` scheme on a simulator. The "Compile Kotlin
  Framework" build phase runs `./gradlew :composeApp:embedAndSignAppleFrameworkForXcode`, so the first build takes
  a while (Kotlin/Native toolchain download).
- `Configuration/Config.xcconfig` holds `BUNDLE_ID`, `APP_NAME` (display name "Cute Town Life") and `TEAM_ID`.
  `TEAM_ID` stays empty in the repo (simulator); set it locally to run on a device and don't commit it.
  The product is `CuteTownLife.app`.
- `Configuration/Version.xcconfig` is generated by `./gradlew :composeApp:syncIosVersion`; the Xcode build fails
  while it is out of step with `app-version` (`checkIosVersion`).
- No app icon or launch art yet: the asset catalog has an empty `AppIcon` (Xcode warns) and a plain
  `LaunchBackground` colour. iOS 16.0 minimum, arm64 only (device and Apple-silicon simulator).

## Branches

- `develop` is the daily branch. Work on `develop` (or a short branch merged into it); never commit to `main`
  directly.
- `main` is for builds and version bumps. It is only updated from `develop` through a PR `develop -> main`, and
  only when a build is wanted. To release, bump `app-version` (and run `./gradlew :composeApp:syncIosVersion`) as
  the last commit on `develop`, then open the PR. Release workflows build from `main`.

## CI

- `CI` workflow, per branch:
  - `develop` (push or PR): quick checks only, Spotless + JVM unit tests (`desktopTest`, `:tools:sim-bots:test`).
    No APK, no jar.
  - PR `develop -> main`: the checks, then the full build: Android debug APK, desktop jar, Android unit tests
    and the sim-bots run. A PR into `main` fails unless it comes from `develop`. The merge doesn't build again.
  - PR into `develop`, after the checks pass: the **PO review** job (claude-code-action, `CLAUDE_CODE_OAUTH_TOKEN`
    secret) reviews the PR against its ticket and comments the verdict and the next ticket's prompt. The review
    itself never pushes or merges; a step after it **merges an approved PR into develop** unless the PR touches
    `.github/`, `fastlane/`, `build-logic/release-kit/`, `iosApp/Configuration/`, `gradle/libs.versions.toml` or
    `Gemfile*`, is labelled `hold`, or got new commits during the review: those wait for Nhick.
  - `scripts/sprint-loop.sh` (on the Mac) runs a sprint unattended: `/next-ticket` builds the next ticket and opens
    its PR, `/fix-review <pr>` answers a "Changes requested", and the loop waits for the merge before the next one.
    It stops when the sprint is done, a ticket is blocked, or a PR needs Nhick. Logs in `build/sprint-loop/`.
  - Changes to only Markdown, `docs/` or `.claude/` don't run CI, except the design files the build reads
    (`docs/design/maps/`, `docs/design/atlas/`, `docs/design/fonts/`, `docs/design/tokens.json`).
  - The iOS job is manual (Run workflow, or the `ios` label on a PR).
- `Dev ticket (cloud)` workflow (`dev-ticket.yml`): the sprint loop in GitHub Actions (Linux) for when the Mac is off.
  After every CI run, every 2 hours and on demand it does one step: build the next ticket (`/next-ticket`), fix a
  "Changes requested" or failed checks (`/fix-review`), or wait. Tickets that need Figma, the packs, a device or a
  decision are set `blocked` and the next one goes on; the PO in claude.ai resolves them. Don't run it and the Mac
  loop at the same time (both would take the same ticket).
- `Simulation` workflow (`simulation.yml`): manual only (Actions → Simulation → Run workflow, any branch, with the world
  runner's arguments, default `world`); reports and CSVs as an artifact. No scheduled or per-push simulation runs; CI
  keeps only the fast `:tools:sim-bots:test` and, on PRs into `main`, the 30-day bot balance report.
- `What-if sweeps` workflow: push a `sim/<name>` branch with experiments in `tools/sim-bots/what-if/*.args`; each runs
  as its own job and the results are committed back to that branch under `sim-results/<name>/` (see that README).
- Cloud sessions may not reach Maven Central / Google Maven / the Gradle plugin portal. When Gradle can't resolve
  dependencies locally, push a branch and use CI as the build of record.
