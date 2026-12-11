# Sprint 26: M5 growth, part 2 (vehicles and the tricycle)

Planned by the PO check-in, 2026-12-11 (GAPS.md, third round of 2026-12-11). Sprint 25 ends with the bicycle
(CTL-1001), which adds `Player.vehicle`, `BuyVehicle`, `RideVehicle`, `RepairVehicle` and the bag's Vehicle tab. This
sprint grows that into the design doc's Vehicles and the first transport job, from [design-15.md](design-15.md) D-1502
and D-1503. The multicab, the jeepney, the jeepney route, hauling and boat trips follow in sprint 27 (multicab and
jeepney need the Town's motor shop; boat trips need the pier map).

Rules for the whole sprint:
- **No Tunables constructor slot is left.** Every number here nests in the vehicle group CTL-1001 created (a
  `VehicleTunables`; if CTL-1001 put the bicycle's numbers elsewhere, move them into one `VehicleTunables` nested in an
  existing group in CTL-1002 and say where in the PR). `TunablesSlotsTest` stays green.
- Each engine ticket takes the next save version with a migration (defaults, nothing owned beyond what the save had)
  and a SaveCodec round trip; every new action and refusal is `@Serializable` (`EveryActionTest`).
- **Brains never buy, ride, lease or drive** anything in this sprint, so the sim-bots worlds play unchanged (the
  Simulation run after each engine ticket must read the same checks).
- Prices are inflated like other shop prices; fuel is a night sink paid in CASH_FLOWS, debt first like stall rent.
- No new map art (Nhick lays out maps, CTL-913). The **terminal** is the village's jeep stop (`use: stop`) until the
  town map gives one: the tricycle line forms there. No new sprites: the player is drawn on foot with the HUD vehicle
  chip (CTL-1001); sheet rows reuse existing icons. A placed object a ticket needs follows the placeholder rule.
- Screens: the headless screenshot rule, portrait and landscape (CTL-872), under `docs/screenshots/CTL-<n>/`.
- Words in core:ui (`VehicleTexts.kt`, new), every line ≤ 70 characters, English only.

Order: 1002 → 1003 → 1004 → 1005 → 1006 → 1007 → 1008 → 1009.

## CTL-1002: The vehicle table, more than one vehicle, and the kariton

D-1502 (buying, cargo). Engine, M. Depends on 1001.

- `VehicleKind` KARITON, BICYCLE, MOTORCYCLE, TRICYCLE with a data row each in `VehicleTunables.table`
  (`VehicleSpec(pricePesos, minutesAcross, cargoKg, fuelPesosPerDay, needsLicense, wearPerDay, quarryMinutes,
  leasePesosPerDay?)`): kariton ₱600, 20 min (walking pace), 60 kg, no fuel, no license, wear 1, quarry 60 (walk);
  bicycle as CTL-1001 (₱1,200, 12, 30 kg, wear 2, quarry 25). Motorcycle and tricycle rows are filled in CTL-1004
  (until then not sold: `BuyVehicle` refuses `NotSold`).
- `Player.vehicles: Map<VehicleKind, Vehicle>` (one of each kind), `Player.riding: VehicleKind?` (at most one at a
  time). The migration moves CTL-1001's single `Player.vehicle` into the map. `BuyVehicle(kind)`, `RideVehicle(kind?)`
  (null gets off), `RepairVehicle(kind)` take the kind; refusals as CTL-1001 plus `AlreadyOwned(kind)`.
- **Cargo:** going to the quarry riding a vehicle makes the trip's carry its `cargoKg` instead of 20 kg (30 with the
  backpack; the higher of the two). A kariton is pushed, so `GoToQuarry(by = KARITON)` takes the walk's 60 min.
- Net worth and the land tax count each vehicle at half its price (as CTL-1001).

**Acceptance criteria**
- [ ] Tests: the table's rows, buying each sold kind, one of each, switching rides, the migration from a 1001 save,
  the quarry carry with each vehicle and with the backpack, net worth with two vehicles.

## CTL-1003: The driver's license test (engine)

D-1502 (the license test). Engine, S. Depends on —.

- `LicenseQuiz` in core:sim: 10 questions as data (`QuizQuestion(id, answers 3, correct index)`); the words live in
  core:ui (`licenseQuestion(id)`, CTL-1006 writes them; the engine needs only ids and the correct index, as
  `HeartEvent.better`). `licenseQuestions(state, player)`: 5 of the 10, from their own stream (world seed, day,
  player), the same all day.
- `TakeLicenseTest(answers: List<Int>)` at the Village Hall in its hours (08:00–17:00, the hall's `NotHere` /
  `HallClosed`): `VehicleTunables.licensePesos` ₱300 inflated (MoneyFlow.PERMITS, into the fund as FUND_INCOME, like
  the quarry pass), 15 min, no stamina. Pass with `licensePassScore` 4 of 5 → `Player.license = License(sinceDay)`;
  fail: the fee is kept, `TestedToday` until tomorrow. Refusals: `AlreadyLicensed`, `TestedToday`,
  `InvalidAnswers(5)`, `NotEnoughCash`, `TooLate`. `Outcome.licenseTest` (score, passed).
- `licenseRefusal(state, player)` for the screen.

**Acceptance criteria**
- [ ] Tests: the 5 questions are stable within a day and differ across days and players, pass at 4 and 5, fail at 3,
  the fee and the fund line, one try a day, the hall's hours, migration (nobody licensed).

## CTL-1004: The motorcycle and the tricycle: buying, leasing, fuel

D-1502 (buying, fuel), D-1503 (leasing). Engine, M. Depends on 1002, 1003.

- Rows: **motorcycle** ₱12,000, 7 min, 40 kg, fuel ₱20 a ridden day, license, wear 3, quarry 15 min; **tricycle**
  ₱18,000 or **leased** ₱300 a day, 8 min, 150 kg, fuel ₱30 a ridden day, license, wear 3, quarry 18 min.
- `RideVehicle(MOTORCYCLE | TRICYCLE)` without `Player.license` is refused `NeedsLicense`; buying is allowed without
  one (the screen says "License needed").
- **Fuel:** each night after a day a motor vehicle was ridden (`Vehicle.riddenOn` today), CASH_FLOWS charges its
  `fuelPesosPerDay` inflated, × `fuelHikePercent` 130 while a fuel hike event runs (MoneyFlow.FUEL, a sink; short cash
  becomes debt). `PlayerNight.fuel`.
- **Leasing** (AI owner Raf's spare tricycle; player owners lease theirs in sprint 27): `LeaseTricycle` at the
  Hardware Store in its hours (`AlreadyOwned` if you own one, `Leasing` if leased): `Player.lease = Lease(kind
  TRICYCLE, since)` gives a tricycle in `vehicles` with `leased = true`; each night while leased pays the boundary
  `leasePesosPerDay` ₱300 inflated (MoneyFlow.LEASE, a sink; debt when short); `EndLease` (any time, no clock) returns
  it. A leased tricycle doesn't count in net worth or the land tax, can't be repaired by the player (the owner's:
  condition resets to 100 each night) and can't break down.
- Owning pays back against leasing in about 15 days of full driving with CTL-1008's fares (check in that ticket's PR).

**Acceptance criteria**
- [ ] Tests: prices, the license refusal, fuel only after ridden days and during a fuel hike, debt when short, lease
  start / boundary / end, net worth without the leased one, migration (no lease).

## CTL-1005: Breakdowns, the mechanic, and storms

D-1502 (breakdowns, repairs, parking). Engine, M. Depends on 1002.

- **Wear** as each row's `wearPerDay` after a ridden day (floor 0). **Breakdown roll** each night after a ridden day
  while condition < 50: chance `breakdownPercentPerPoint` 1 per 2 points under 50 (38% → 6%, 10% → 20%), less
  `breakdownLaborPerLevel` 0.5 a Labor level (floor 0), from its own stream (world seed, day, player, kind).
  `Vehicle.broken = true`, notice `VEHICLE_BROKE` (kind, condition) to the player; it can't be ridden
  (`Broken`) until repaired. Rolled at night so the day's riding is never cut short (PO decision: no mid-ride events).
- **Repairs:** `RepairVehicle(kind)` at the Hardware Store: bicycle and kariton 10% of the price; motor vehicles parts
  ₱120 + labour ₱150 = ₱270; all inflated (MoneyFlow.REPAIRS); condition 100, not broken. **Call a mechanic**
  `CallMechanic(kind)` anywhere outdoors in 06:00–20:00: `mechanicPesos` ₱250 + the parts, 30 min wait, repaired on
  the spot (MoneyFlow.REPAIRS). Player mechanics wait for the Trades skill (later).
- **Storms:** the eve of a typhoon landfall, notice `VEHICLE_STORM` to each owner of a vehicle. On landfall each owned
  vehicle loses `typhoonDamage` 20 condition (super typhoon 35) unless covered: **a carport comes with house upgrade 1**
  (PO decision: `houseLevel ≥ 1` covers every vehicle parked at home; the town's covered terminal comes with the town
  map). Never a lost vehicle. `PlayerNight.vehicleDamage`.

**Acceptance criteria**
- [ ] Tests: wear per kind, no roll at ≥ 50, the chance curve and the Labor reduction on fixed seeds, broken refuses
  riding, both repairs and their prices, the mechanic's hours, typhoon damage with and without the carport, the eve
  notice, migration.

## CTL-1006: Vehicles on screen: the shop, your vehicles, fuel

D-1502 (Figma page "Vehicles (D-1502)", frames buying and your vehicle). Screen, M. Depends on 1002, 1004.

- The Hardware Store gets a **Vehicles** tab after Furniture (the bicycle row moves there from Tools): a row each for
  kariton, bicycle, motorcycle, tricycle ("60 kg · 20 min across the village · no fuel", "40 kg · 7 min · ₱20 fuel a
  day ridden"), **Buy · ₱N** / **Owned**, the tricycle's **Lease · ₱300 a day** / **Leasing · End lease** (asks with
  ConfirmDialog), "License needed" under motor rows without one (the button still buys), "Prices follow the fuel
  index." while a fuel hike runs.
- The bag's **Vehicle** tab lists every owned vehicle: condition bar (amber below 50, red when broken: "Broken down"),
  fuel line, cargo, "Covered at home" / "Not covered" (carport), the license line ("Driver's license · since Rainy 4"
  or "No license: test at the Village Hall"); **Ride** / **Get off**, **Repair at the Hardware Store · ₱N**, **Call a
  mechanic · ₱N** when broken (Disabled with the engine's reasons).
- Riding speeds come from the table: the Walker moves `20 / minutesAcross` as fast and sends one `Walk(1)` per
  `6 × 20 / minutesAcross` tiles rounded (CTL-1001's rule); the HUD chip names the vehicle ("On the motorcycle").
  First-ride toast per kind ("On the tricycle: 8 min across the village.").
- The night summary's lines "Fuel" and "Tricycle lease"; the quarry trip sheet lists the ridden vehicle's row.

**Acceptance criteria**
- [ ] Tests (VM): the tab rows and their buttons, lease confirm, the Vehicle tab per state, speeds and Walk cadence for
  each kind, the night lines.
- [ ] Screenshots: the Vehicles tab (with and without a license), the Vehicle tab with two vehicles one broken.

## CTL-1007: The license test, breakdowns and storm warnings on screen

D-1502 (Figma frames the license test, a breakdown, parking). Screen, S. Depends on 1003, 1005, 1006.

- At the chief desk a **License test** button above Permits (hidden once licensed): the intro card "₱300: 5 quick
  questions about the road. Pass with 4." **Take the test · ₱300** (Disabled with `licenseRefusal`'s words); one
  question a screen with three answers (core:ui `licenseQuestion(id)`: 10 questions and answers, e.g. "How many
  passengers can a tricycle carry?" 3); answers stay in Compose state until the fifth, then `TakeLicenseTest`;
  the result card "4 of 5: you passed. Drive safe!" / "2 of 5: try again tomorrow."
- The morning after `VEHICLE_BROKE`: the morning card's first line "Your motorcycle broke down. Condition was 38%."
  and a card **Walk it home** (closes) / **Call a mechanic · ₱370** (→ CallMechanic).
- `VEHICLE_STORM` reads "Typhoon tomorrow: park at home under the carport, or the tricycle may be damaged." (toast in
  the evening and in Messages); the landfall card adds "Tricycle −20% condition" lines.

**Acceptance criteria**
- [ ] Tests: the test flow (5 screens, result), the morning card and its buttons, the storm words, the landfall line.
- [ ] Screenshots: a question screen, the pass card, the breakdown card.

## CTL-1008: The tricycle franchise and passengers (engine)

D-1503 (the franchise, the terminal line, a passenger, the drive). Engine, M. Depends on 1004.

- `BuyFranchise` at the Village Hall in its hours: `franchisePesos` ₱1,500 inflated, then `franchiseSeasonPesos` ₱150
  each season's first night (MoneyFlow.PERMITS, fund income; short cash becomes debt). `Player.franchise`.
- `JoinTerminal` at the jeep stop while riding a tricycle with a franchise (`NotHere("stop")`, `NeedsFranchise`,
  `NotOnTricycle`): `GameState.terminalLine` (player ids, first come first). `LeaveTerminal`, or moving away, or the
  day ending clears your place.
- **Passengers:** `passengersAt(state, hour)`: seeded arrivals (world seed, day, hour) of `passengersPerHour` 2,
  ×2 in buyer-wave hours, +1 on rainy days and paydays, between 06:00 and 20:00; each `Passenger(id, villager (a
  present one), to: a village place name, fare)`. A passenger goes to the first in line; `TakeRide(id)` (only the
  first in line; `NotFirst`, `RideGone`) or `PassRide(id)` (it goes to the next; to Raf, the AI driver, when nobody is
  left). A ride is `rideMinutes` 3 inside the village (no stamina), the clock moves, fare `fareVillagePesos` ₱15
  inflated (MoneyFlow.FARES_EARNED, a faucet), XpAction.DRIVE `driveXp` 6 Labor, and you rejoin the end of the line.
- Payback check in the PR: owning vs leasing over 15 full driving days at these numbers (a day = 06:00–20:00 in line).

**Acceptance criteria**
- [ ] Tests: the franchise and its season fee, joining and the line order, arrivals stable per seed and hour and their
  multipliers, take / pass / Raf, fare and XP, the clock, migration.

## CTL-1009: Driving the tricycle on screen

D-1503 (Figma frames the franchise card, the line, a passenger, the drive, a day of driving). Screen, M. Depends on
1006, 1008.

- At the chief desk **Tricycle franchise** (hidden once held): "₱1,500 at the Village Hall, then ₱150 a season. It lets
  you carry passengers and join the terminal line." **Get it · ₱1,500**.
- At the jeep stop while on a tricycle with a franchise the context button is **Join line**; the toast "You're 2nd in
  line, behind Raf. Rainy days bring more riders."; HUD chip "Line · 2nd".
- A passenger card when you're first: "Celine, to the market. ₱15 inside the village; she pays when you arrive."
  **Pass** / **Take her** (pronoun from `Villager.pronoun`); the drive card "To the market · 3 min" with a bar and
  **Drive** (sends TakeRide; the bar fills over 1 s in Compose state), then "+₱15 · +6 Labor XP".
- The night summary's transport lines: "Tricycle rides · 9 · ₱135", fuel, the lease, the net.

**Acceptance criteria**
- [ ] Tests (VM): the franchise card, join, the card when first, take and pass, the night lines.
- [ ] Screenshots: the franchise card, a passenger card, the night summary's transport lines.
