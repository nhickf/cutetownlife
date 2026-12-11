# Sprint 28: M5 growth, part 4 (Trades: the course, the workbench, repair requests; rain on the road; the last dead skills)

Planned by the PO check-in, 2026-12-12 (GAPS.md, round of 2026-12-12). Sprint 27 ends with hauling and leasing out on
screen (CTL-1016). The gap check found three of the eleven skills with no way to earn XP: **Trades**, **Tech** and
**Health** (the Skills panel shows them "not started" forever). The design doc's Trades (decided): "Repairs, wiring and
plumbing come in as service requests from villagers and players. Furniture is built at a workbench from lumber … and sold
at stalls or the marketplace board. Players can furnish their own houses with it"; Jobs: "Trades … need a vocational
course and practice in the Labor skill"; Vehicles: "a mechanic (Trades skill) or the repair shop fixes it. This gives
mechanics steady service requests"; Tool wear: "a repair at the smithy, or by a Trades player". This sprint builds that
path, gives Health and Tech their sources, and adds the doc's "rain slows bicycles and karitons".

Rules for the whole sprint (as sprints 26 and 27):
- **No Tunables constructor slot is left.** Trades numbers nest in a new `TradesTunables` at `Tunables.furniture.trades`
  (core:sim Furniture.kt); repair requests in `Tunables.requests` (`RequestTunables`); rain in `VehicleTunables`.
  `TunablesSlotsTest` stays green.
- Each engine ticket takes the next save version (81 onward) with a migration (defaults, nobody enrolled, nothing built)
  and a SaveCodec round trip; every new action and refusal is `@Serializable` (`EveryActionTest`).
- **Brains never enrol, build, repair or take a REPAIR request**, and REPAIR requests are rolled only while a human in the
  world holds the Trades certificate, so the sim-bots worlds play unchanged (the Simulation run after each engine ticket
  must read the same checks).
- Prices are inflated like other shop prices.
- **Art: pack art only** (2026-12-10). Lumber shows the atlas's existing `Icon/Support beam` (a wooden beam, the nearest
  thing); spare parts show `Icon/Repair`; the workbench draws `interior/table-wood` (the nearest pack piece). No new
  sprite lists, no our-art.
- No new map art (CTL-913). The classes are at the Village Hall (the chief desk's room); a workbench is furniture in your
  house. A placed object a ticket needs follows the placeholder rule.
- Screens: the headless screenshot rule, portrait and landscape (CTL-872), under `docs/screenshots/CTL-<n>/`.
- Words in core:ui (`TradesTexts.kt` new), every line ≤ 70 characters, English only.

Order (after 1015, 1016): 1017 → 1018 → 1019 → 1020 → 1021 → 1022 → 1023.

## CTL-1017: Lumber, the Trades course and the workbench (engine)

Design doc Trades (decided), Jobs (training), Tool wear. Engine, M. Depends on — (CTL-854 furniture, CTL-888 storage).

- **Catalog:** `lumber` (ItemCategory.CRAFTED, PIECE, ₱60, keeps forever, not in the village demand, never traded; stored
  and given like other goods) and `spare_parts` (CRAFTED, PIECE, ₱120: the doc's spark plug, keeps forever, never traded).
  `BuyMaterial(itemId, amount)` at the Hardware Store in its hours, an errand, inflated, `MoneyFlow.MATERIALS` (a sink);
  refusals `NotOnMenu`, `InvalidQuantity`, `HardwareStoreClosed`, `NotEnoughCash`.
- **The Trades course** (`TradesTunables`: coursePesos 1,500, courseLaborLevel 2, classes 3, classStart 18:00,
  classLateMinutes 30, classMinutes 120, classStamina 5, classXp 40, courseDays 14):
  `EnrolCourse` at the Village Hall in the hall's hours (`NotHere("village-hall")` at the quarry, `HallClosed`,
  `SkillTooLow(LABOR, 2)`, `AlreadyEnrolled`, `AlreadyCertified`, `NotEnoughCash`): the fee inflated now
  (`MoneyFlow.COURSES`, a sink and a want, into nobody's pocket), `Player.trades = TradesCourse(enrolledOn, classesDone,
  lastClassOn, certifiedOn?)`. `AttendClass` at the Village Hall from 18:00 up to 18:30 (`NotEnrolled`, `AlreadyCertified`,
  `ClassToday` (one a day), `NoClassNow(next: 18:00 today or tomorrow)`, `TooTired`, `TooLate`): 120 min, 5 stamina, +40
  Trades XP (plain `gainXp`, not the core-skill bonus). The third class sets `certifiedOn` (3 × 40 = Trades 2). A course
  not finished within 14 days of enrolling lapses the night after its last day (classes kept as XP; enrol again pays
  again; notice `COURSE_LAPSED` from VILLAGE_HALL). `isTradesCertified`.
- **The workbench:** `FurnitureKind.WORKBENCH` (2 x 1, hasUse, sprite `interior/table-wood`), ₱2,500 in
  `furniture.prices` (bought by anyone at Teddy's, `BuyFurniture`). A placed one has `use: workbench`.
- **Building furniture:** `BuildFurniture(kind)` at a placed workbench (the screen sends it there; `NoWorkbench` while it
  is in the box), certified only (`NotCertified`). `TradesTunables.builds` kind → `BuildSpec(lumber, ironBars, minutes,
  level)`: CHAIR 2 / 0 / 60 / 1; PET_BED 2 / 0 / 60 / 1; TABLE 4 / 0 / 90 / 2; CHILD_BED 6 / 0 / 120 / 3; CHEST 5 / 1 / 120
  / 3; WARDROBE 8 / 0 / 150 / 4. 10 stamina a build; `buildXpPerLumber` 15 Trades XP a lumber used (a chest 75 + 0 for
  the bar). Refusals in order: `NotOnMenu` (no BuildSpec), `NoWorkbench`, `NotCertified`, `SkillTooLow(TRADES, level)`,
  `NotEnoughGoods`, `TooTired`, `TooLate`. The piece goes to the furniture box; `Furnishings.built` counts them by kind.
- **Selling furniture:** `SellFurniture(kind)` at the Hardware Store in its hours, one piece from the box (never the bed, a
  crib, a frame or the last chest: `CantSell`; `NotInBox`): `sellPercent` 60 of the inflated base price
  (`MoneyFlow.SHOP_SALES`). A table sells for ₱480 against ₱240 of lumber and 90 minutes; a wardrobe ₱900 against ₱480 and
  150 minutes (₱100–170 an hour before XP, the doc's mining curve at the start).
- **Net worth:** a built piece counts at `sellPercent` of its base price (bought ones stay at their base price);
  `Furnishings.bought` and `netWorth` say which.
- **Tool repair by a Trades player:** `RepairTool(tool, atWorkbench = true)` at a placed workbench, certified: half the
  smithy's price (`workbenchRepairPercent` 50 of `RepairTool`'s 10%), +20 Trades XP, 30 min, no Hardware Store hours.
- Save version 81: `Player.trades` null, `Furnishings.built` empty, the trades tunables at their defaults.

**Acceptance criteria**
- [ ] Tests: buying lumber and parts (each refusal, inflation); the course's refusals in order, the fee, three classes on
  three days, the 18:30 cut-off, `ClassToday`, certification at the third, the lapse night and its notice; every build
  refusal in order, a build's lumber, bar, minutes, stamina, XP and the box; selling a built and a bought piece, `CantSell`;
  net worth with a built piece; the workbench tool repair's price and XP; migration and round trip; `EveryActionTest`;
  a 30-day solo world plays the same with and without the change (no brain touches it).

## CTL-1018: Repair requests from villagers (engine)

Design doc Trades (decided): "Repairs, wiring and plumbing come in as service requests from villagers". Engine, M.
Depends on 1017, CTL-891 (FIX requests), CTL-957 (FIND).

- `RequestKind.REPAIR`: `Request.itemId` one of `REPAIR_THINGS` (data, not catalog items): radio (wiring, Trades 1),
  electric fan (wiring, 1), door hinge (carpentry, 1), water pump (plumbing, 2), roof gutter (carpentry, 2), wiring (3);
  `Request.place` one of `RIDE_PLACES` (village `places` names, as FIND and hauls); `Request.count` 0.
- Rolled each morning after the FINDs and before the hauls, from its own salt inside `requestSeed`, at
  `repairChancePercent` 35 (+1 request the morning after a typhoon or super typhoon landfall: "after a storm, repair
  requests fill the board"), only while some human in the world `isTradesCertified`, one REPAIR per `REPAIR_THINGS` entry
  at a time, within `maxOpen`; pay `repairPayMin..Max` ₱300..700 in ₱10 (+100 a Trades level the thing needs past 1), not
  inflated; due `repairDueDaysMin..Max` 2..4.
- `FinishRequest(id, spot)` of a REPAIR: `repairRefusal` in order `NotCertified`, `SkillTooLow(TRADES, level)`,
  `NotHere(place)`, `NotEnoughGoods` (1 `spare_parts`), `TooTired`, `TooLate`; 60 min (`repairMinutes`), 10 stamina
  (`repairStamina`), the part taken, the pay (`MoneyFlow.REQUEST_PAY`), the requester's points and reputation as a BRING,
  `repairXp` 30 Trades XP (plain `gainXp`). Taking it needs nothing (anyone may take it; finishing needs the skill).
- Expiry as any request (`REQUEST_EXPIRED` args: requester, thing, place). `REPAIR_EXPIRED` isn't a new kind.
- feature:world hides REPAIR cards (`List<Request>.shown()`) until CTL-1020.
- Save version 82: nothing to migrate but the tunables' defaults (saved requests keep their kinds).

**Acceptance criteria**
- [ ] Tests: no REPAIR rolled without a certified human (a sim world unchanged); the roll from its own salt (same seed,
  same board), the landfall extra, one per thing, the pay steps and due days; each refusal in order; a finish's part,
  minutes, stamina, pay, points, reputation and XP; expiry; `RequestBrainTest`-style check that brains never take one.

## CTL-1019: The Trades course, lumber and the workbench on screen

Design doc Trades, D-402 (Hardware Store tabs), D-805 (furniture), D-204 (skills). Screen, M. Depends on 1017.

- **Hardware Store:** a Materials row group on the Tools tab: lumber and spare parts (picture, "₱60 a piece", stepper,
  Buy · ₱N → `BuyMaterial`, Disabled with the engine's refusal words). The Furniture tab lists the workbench (₱2,500) and,
  for each kind with built pieces in the box, **Sell · ₱N** (`SellFurniture`; "Built by you" under the name).
- **The course at the Hall:** **Trades course** above the chief desk's other buttons while not certified (the desk's
  stack, as the license test) → a card (`TradesCourseUi`): "Learn a trade. ₱1,500, then three evening classes at the
  Hall, 18:00 to 20:00, within 14 days. Needs Labor 2.", **Enrol · ₱1,500** (Disabled with the refusal's words),
  while enrolled "Classes 1 of 3 · next: today 18:00", **Close**. From 18:00 to 18:30 the context button at the desk is
  `Verb.Class` ("Class", 2 h) → `AttendClass`, toast "Class done · +40 Trades XP"; the third toasts "You're a certified
  tradesperson. Build furniture at a workbench and take repair requests." Today in the village: "Trades class at 18:00"
  on a day with a class left and none attended.
- **The workbench:** a placed workbench's `use: workbench` is `Verb.Build` (Disabled "Not certified" before the course)
  → the Workbench sheet (`WorkbenchUi`): "Trades N · next piece at N+1", a row a BuildSpec (picture, name, "2 lumber · 60
  min · 10 stamina", "Lumber 3 / 2", locked rows dimmed "Trades 3"), **Build · 1 h** → `BuildFurniture`, toast "Built a
  table · +60 Trades XP. It's in your furniture box."; a Repair tools section (each worn tool: condition, "₱N · 30 min",
  **Repair** → `RepairTool(atWorkbench = true)`).
- **Skills:** core:ui `skillUnlocks(TRADES)` (the course, each BuildSpec's level, the repair things' levels from 1018's
  data) and `xpSources(TRADES)` (classes, builds, repairs); the Skills panel's Trades row stops reading "not started"
  once it has XP.
- Words in core:ui `TradesTexts.kt`.

**Acceptance criteria**
- [ ] VM tests: the shop rows and their actions, the desk button and card in each state, the class verb's window, the
  workbench sheet's rows, locks and actions, the sell rows; screenshots (portrait and landscape) of the course card, the
  workbench sheet and the Furniture tab with Sell.

## CTL-1020: Repair requests on screen

D-903 (requests board), CTL-892 (Fix on screen) and CTL-960 (Find on screen) as the pattern. Screen, S. Depends on 1018, 1019.

- The board shows REPAIR cards (`RequestCard.repair`): "Fix Rosa's water pump", "At the plaza · 1 h · 10 stamina ·
  1 spare part · Trades 2", the pay; a Trades tag (`Icon/Repair`) beside the requester. Not certified: the card reads "Needs
  the Trades course" and Take still works (D-903: taking is free).
- A one-tile `repair` interactable at the place's tile (`NeighbourPlaces.placeTile`, as FIND) while a REPAIR there is
  taken by you → `Verb.Repair` (Icon/Repair; Disabled with `repairRefusal`'s words: "Trades 2", "Needs a spare part",
  "Too tired", "Too late") → `FinishRequest(id, place)`, `FX/Hammer`, the pay float, toast "Request done: Rosa paid ₱520 ·
  +30 Trades XP". The Map app marks taken REPAIRs (as `findMarks`).
- Words in `TradesTexts.kt` (repairLine, repairTitle, repairCostLine, repairDoneToast; each thing's name and verb).

**Acceptance criteria**
- [ ] VM tests: cards, the verb and its disabled reasons, the finish, the Map mark; screenshots of the board with a
  REPAIR card and the verb at the place (portrait and landscape).

## CTL-1021: Player mechanics for other players' vehicles

Design doc Vehicles ("a mechanic (Trades skill) or the repair shop fixes it. This gives mechanics steady service
requests"), D-1502. Engine and screen, M. Depends on 1018, 1020, CTL-1005.

- `AskForMechanic(kind)` by the owner of a broken vehicle (`NoVehicle`, `NotBroken`, `MechanicAsked`): a REPAIR request
  with `Request.fromPlayer = owner`, `itemId = "vehicle:<KIND>"`, `place` the jeep stop (`TERMINAL_PLACE`, "the vehicle is
  pushed to the stop"), pay = the engine's `mechanicPrice(kind)` less the parts (the owner pays the parts as the part the
  mechanic brings), due 2 days, rolled by nobody. Only in a world with another certified human (`NoMechanic`); the
  owner's own request can't be taken by the owner (`OwnRequest`).
- Finishing it (`repairRefusal`, Trades 2 for a motor vehicle, 1 for a bicycle or kariton, 1 spare part): the vehicle's
  `broken` clears and its condition goes to 100; the owner is charged the pay at once (`MoneyFlow.PLAYER_TO_PLAYER` to the
  mechanic, debt when short), the mechanic gets it and 30 Trades XP; notice `VEHICLE_FIXED` (kind, mechanic) to the owner.
  The owner may still `CallMechanic` or `RepairVehicle` meanwhile; the request then comes down (`RequestGone`).
- Screen: the breakdown card (CTL-1007) gets **Ask a player · ₱N** on a server with a certified player; the board's
  card "Fix Mara's tricycle"; the context button at the stop as 1020; core:ui words.
- Save version 83: `Request.fromPlayer` null for saved requests.

**Acceptance criteria**
- [ ] Engine tests: each refusal, the transfer and debt, the vehicle fixed, the request down after the owner's own
  repair, the notice; VM tests and screenshots of the breakdown card with the new button and the board card.

## CTL-1022: Rain slows bicycles and karitons

Design doc Vehicles ("rain slows bicycles and karitons on dirt roads"), D-1502. Engine and screen, S. Depends on 1002, 1006.

- `VehicleSpec.rainSlowed` (true for KARITON and BICYCLE), `VehicleTunables.rainSlowPercent` 150. On a day whose weather
  is rainy or a storm (the HUD's wet days, `HudUi.wet`'s rule), a rain-slowed ride's quarry trip takes
  `quarryMinutes × 150%` rounded up (bicycle 25 → 38, kariton 60 → 90) and the village crossing reads
  `minutesAcross × 150%` (bicycle 12 → 18). Motor vehicles and walking are unchanged. A worn bicycle stays at the walking
  numbers (it is already as slow as walking).
- Screen: the walker's speed factor and `tilesPerWalk` follow the rain-adjusted crossing (bicycle 10 → 7 tiles a Walk);
  the riding chip "On the bicycle · rain, slower"; the trip sheet's bicycle row shows the rain minutes; the Vehicles tab
  row adds "Slower in the rain".
- Save version 84: the saved vehicle table's KARITON and BICYCLE rows get `rainSlowed = true` (saved values otherwise
  kept), `rainSlowPercent` 150.

**Acceptance criteria**
- [ ] Engine tests: a rainy and a dry quarry trip by bicycle and kariton, a motorcycle unchanged, the worn case;
  migration. VM tests for the speed factor and the chip; screenshots of the chip and the trip sheet on a rainy day.

## CTL-1023: Health and Tech skills earn XP

Design doc Skills and Jobs ("Health (… health worker)", "creative jobs (designer, photographer) stay under Tech"). Engine
and words, S. Depends on CTL-967 (posts), CTL-950 to CTL-955 (photos).

- **Health:** a Health desk shift (`Job.HEALTH_DESK`) gives its shift XP in **Health** instead of Public Service (the Watch
  stays Public Service); treating your own cold or injury at the healer gives no XP. `Job.skill` (or the post's skill
  map) says which.
- **Tech** (`Tunables.photos`, `PhotoTunables`: photoXp 2 for each of the first photoXpPerDay 5 accepted `TakePhoto` a day;
  readerPhotoXp 30 when the Daily picks yours; contestXp 30 / 20 / 10 for 1st / 2nd / 3rd in the photo contest), plain
  `gainXp`.
- core:ui `skillUnlocks` / `xpSources` for HEALTH and TECH (what gives XP; "Unlocks come in a later update" for their
  levels), so no skill reads "not started" with no way in.
- Save version 85: the photo tunables' new fields at their defaults; saved XP stays where it is.

**Acceptance criteria**
- [ ] Tests: a Health desk shift's XP lands in Health; the photo XP cap a day, the reader photo and contest XP; the
  skills lines for all eleven skills non-empty; migration; a sim world unchanged (brains never take posts or photos).
