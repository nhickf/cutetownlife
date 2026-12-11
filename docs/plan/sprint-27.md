# Sprint 27: M5 growth, part 3 (Town vehicles, the jeepney, hauling, a tricycle fleet)

Planned by the PO check-in, 2026-12-11 (GAPS.md, fourth round of 2026-12-11). Sprint 26 ends with the tricycle on
screen (CTL-1009). This sprint finishes D-1502 and D-1503 as far as the village map allows: the multicab and the jeepney
(Town), the professional license, the jeepney route and a hired driver, leasing your tricycle to another player (the
boundary, the fleet path), and hauling deliveries on the requests board. Boat trips wait for the coast map (Nhick);
player mechanics (a Trades skill) come later.

Rules for the whole sprint (as sprint 26):
- **No Tunables constructor slot is left.** Every number nests in `VehicleTunables` (core:sim Vehicles.kt) or, for
  hauling, `Tunables.requests` (`RequestTunables`). `TunablesSlotsTest` stays green.
- Each engine ticket takes the next save version with a migration (defaults, nothing owned beyond what the save had)
  and a SaveCodec round trip; every new action and refusal is `@Serializable` (`EveryActionTest`).
- **Brains never buy, ride, lease, drive or haul**, so the sim-bots worlds play unchanged (the Simulation run after each
  engine ticket must read the same checks). Hauling requests are rolled only in a world with a human, like BRINGs.
- Prices are inflated like other shop prices; fuel and wages are night sinks in CASH_FLOWS, debt first.
- No new map art (CTL-913). **No City map yet:** the City motor shop is Teddy's Hardware Store counter, which takes the
  order and has the vehicle there the next morning (an "order from the City"); the professional test is at the Village
  Hall (the Town Hall from Town). The jeepney route starts at the village's jeep stop (`use: stop`), the terminal.
  A placed object a ticket needs follows the placeholder rule. No vehicle sprites (the HUD chip stands in).
- Screens: the headless screenshot rule, portrait and landscape (CTL-872), under `docs/screenshots/CTL-<n>/`.
- Words in core:ui (`VehicleTexts.kt`, `TransportTexts.kt` new), every line ≤ 70 characters, English only.

Order: 1010 → 1011 → 1012 → 1013 → 1014 → 1015 → 1016.

## CTL-1010: The multicab, the jeepney and the professional license (engine)

D-1502 (buying, the professional license). Engine, M. Depends on 1004, 1003.

- Two more rows in `VehicleTunables.table`: **MULTICAB** ₱60,000, 6 min across, 400 kg, fuel ₱50 a ridden day,
  needsLicense, wear 3, quarry 15, no lease; **JEEPNEY** ₱120,000, 8 min, 300 kg, fuel ₱80, needsLicense, wear 3, quarry
  20, no lease. `VehicleSpec.townLevel` (TOWN for both, VILLAGE for the rest) and `VehicleSpec.professional` (the
  jeepney: true).
- **Ordered from the City:** `BuyVehicle` of a Town vehicle below Town is `NotTown` (the fair's refusal); at Town it is paid now
  (MoneyFlow.VEHICLES) and arrives in OVERNIGHT_JOBS (`Player.vehicleOrder = VehicleOrder(kind, day)`;
  `VehicleOrdered` while one waits; PlayerNight.vehicleArrived; notice VEHICLE_ARRIVED (kind)). The other kinds stay
  bought on the spot.
- **Professional license:** `TakeLicenseTest(answers, professional = true)` from Town, after the driver's license
  (`NeedsLicense` first, `NotTown`): `proLicensePesos` ₱800 inflated (PERMITS), `proLicenseQuestions` 8 of
  `LicenseQuiz.PRO_QUESTIONS` (12 more questions as data, ids `pro-1..pro-12`), pass with `proLicensePassScore` 7,
  30 min, one try a day (shared with the driver's test). `Player.license.professional` (a `License` field, false by
  default). Riding or a quarry trip by the jeepney without it is `NeedsLicense(JEEPNEY)` (the multicab needs only the
  driver's license).
- `proLicenseQuestions(state, player)` from its own stream, as `licenseQuestions`.

**Acceptance criteria**
- [ ] Tests: the two rows; NotTown below Town; order, pay, the morning arrival, VehicleOrdered; the pro test's
  refusals, pass and fail, the shared daily try; the jeepney's NeedsLicense with only a driver's license; net worth
  and the property value with a multicab; migration and round trip.

## CTL-1011: The jeepney route franchise and its trips (engine)

D-1503 (a jeepney route). Engine, M. Depends on 1010, 1008.

- `BuyRouteFranchise` at the Village Hall in its hours, from Town (`NotTown`), owning a jeepney (`NoVehicle`):
  `routeFranchisePesos` ₱5,000 inflated, then `routeFranchiseSeasonPesos` ₱500 each season's first night (PERMITS,
  fund income, short cash becomes debt). `Player.routeFranchise`.
- **Trips:** `jeepneyTripHours` 6, 9, 12, 15, 18 (the jeep route's hours, D-1501). `DriveJeepneyTrip` at the jeep stop
  on the jeepney with the professional license and the route franchise, within `jeepneyBoardMinutes` 15 after a trip
  hour (`NoTripNow(next)`, `TripDone` for a trip hour already driven today by anyone in the world: one jeepney a trip;
  `Player.tripsToday`). A trip is the round trip Village–City: `jeepneyTripMinutes` 120 (the clock moves, no stamina,
  the player is back at the stop), not on a typhoon or super typhoon day (`StormDay`).
- **Riders:** `jeepneyRiders(state, hour, leg)` from its own stream (world seed, day, hour, leg OUT / BACK): base
  `jeepneyRidersBase` 6, +4 at 06:00 and 18:00, +3 on paydays, +2 for each human in the world past the first, capped
  at `jeepneySeats` 16. Fare: the CITY route's fare (`routeFare(CITY)`, ₱30 inflated) a rider a leg,
  MoneyFlow.FARES_EARNED; `jeepneyTripXp` 20 Labor (XpAction.DRIVE). Outcome.jeepneyTrip (riders out, back, pesos).
- The AI jeep runs the trips nobody drives (nothing to compute: the route's jeeps already run, D-1501).
- Payback note in the PR: the jeepney + franchise against 5 trips a day at these numbers (expect a season or more; the
  doc wants it to be a tycoon path, not a quick win).

**Acceptance criteria**
- [ ] Tests: the franchise and its season fee; every refusal; one jeepney a trip; riders stable per seed, hour and leg,
  each modifier and the cap; fare, XP and the clock; storm days; migration.

## CTL-1012: Hired drivers (engine)

D-1503 (Hire a driver). Engine, S. Depends on 1011.

- `HireDriver(kind)` for an owned TRICYCLE (with the franchise) or JEEPNEY (with the route franchise): `Player.driver =
  HiredDriver(kind, since)`; `FireDriver`. No clock, no place (said through the phone). Refusals `NoVehicle`,
  `NeedsFranchise`, `DriverHired`. One driver a player.
- **The driver's day** (AI_AND_HELPERS, before the stall keeper): the vehicle is out all day (the owner can't ride it:
  `WithDriver(kind)`; it doesn't join the terminal line). Wage `driverWagePesos` ₱250 a day inflated first
  (MoneyFlow.HELPER_WAGES, a sink); short of cash the driver stops (notice DRIVER_STOPPED) and does nothing. A tricycle
  driver earns `driverTricycleRides` 8 rides × the village fare; a jeepney driver drives every trip hour nobody drove,
  riders as CTL-1011 (both legs). Fuel for the day as a ridden day; wear as a ridden day (and the breakdown roll).
  No XP. PlayerNight.driver (DriverNight: rides or trips, fares, wage).
- On a server an away player's helpers can include the driver (CTL-980's hold rule applies after `maxAwayDays`).

**Acceptance criteria**
- [ ] Tests: hire / fire refusals; the wage first and the stop when short; the tricycle's and the jeepney's day; the
  vehicle unusable while out; fuel and wear; the hold rule while away; migration.

## CTL-1013: Leasing your tricycle to another player (engine)

D-1503 (the boundary system, the fleet path). Engine, M. Depends on 1004.

- `OfferLease(kind = TRICYCLE, pesosPerDay)` at the Hardware Store in its hours, for an owned, unleased, not-driven
  tricycle: `pesosPerDay` within `boundaryMinPesos` 200..`boundaryMaxPesos` 400 (default suggestion the shop's ₱300).
  `GameState.leaseOffers` (owner, kind, pesos). `WithdrawLease` while no one leases it.
- `LeaseTricycle(fromPlayer = id)` takes a player's offer instead of the shop's (same refusals as CTL-1004, plus
  `OfferGone`): the vehicle moves to the lessee as `Vehicle(leased = true, owner = id)`; the owner can't ride it
  (`LeasedOut`). Each night in CASH_FLOWS the lessee pays the boundary to the owner (MoneyFlow.BOUNDARY, a transfer
  between players; debt first when short); fuel is the lessee's, wear and the breakdown roll hit the owner's vehicle
  (the lessee may call the mechanic; repair rows stay the owner's). `EndLease` returns it to the owner the next morning.
- **A fleet:** a player may own up to `fleetMax` 3 tricycles (`Player.vehicles` keeps one entry a kind; add
  `Vehicle.count` for TRICYCLE, or a `Player.fleet: List<Vehicle>`; pick the smaller change and say which in the PR):
  `BuyVehicle(TRICYCLE)` again buys the next, `FleetFull` at 3; only one is ridden; the others can be leased out.
- Offline (no other human) nothing changes: brains never lease.

**Acceptance criteria**
- [ ] Tests: offer and withdraw refusals; leasing from a player; the nightly boundary both ways and debt; fuel to the
  lessee, wear to the owner; end and return; buying a second and third tricycle, FleetFull; net worth counts the
  owner's fleet, never the lessee's lease; migration.

## CTL-1014: Hauling deliveries (engine)

D-1503 (Hauling). Engine, M. Depends on 1002.

- `RequestKind.HAUL` on the requests board: `Request.place` (from: a village `places` name or "quarry"), `Request.to`
  (a village place name), `itemId` a good from the village demand, `count` kg (`haulKgMin` 40..`haulKgMax` 300 in 10s).
  Rolled each morning after the FINDs and before the BRINGs from its own salt inside requestSeed: `haulChancePercent`
  40, one at a time on the board, a human in the world, maxOpen as today; pay `haulPerKgPesos` ₱1.50 a kg inside the
  village (at least `haulMinPesos` ₱20), `haulAreaPerKgPesos` ₱3 a kg when from is the quarry, rounded to ₱10, due
  1..2 days; the requester is a present villager.
- `TakeRequest` as today. `PickUpHaul(id)` at the from place riding a vehicle whose `cargoKg` holds the kg
  (`NotHere(place)`, `CargoTooSmall(needed, have)`, `NotRiding`); the goods ride on the vehicle (not the bag,
  `Request.pickedUp`), 10 min. `FinishRequest(id, spot = to)` delivers: the vehicle's `minutesAcross` ÷ 2 (the quarry
  pick-up includes its quarry trip as today's GoToQuarry), the pay, points and reputation as a BRING, `haulXp` 10 Labor
  (gainBonusXp). Expiry as any request; a picked-up haul that expires returns the goods to nobody (they were the
  villager's) and writes REQUEST_EXPIRED.
- Supply contracts (CTL-511) are not delivered by players yet: leave that rule for later and say so in the PR.

**Acceptance criteria**
- [ ] Tests: the roll (chance, one at a time, kg range, pay rounding, quarry rate); pick-up refusals; delivery time
  by vehicle, pay, XP; expiry before and after pick-up; brains never take one; migration.

## CTL-1015: Town vehicles, the professional test and the jeepney on screen

D-1502, D-1503 (Figma frames buying, the license test, a jeepney route). Screen, M. Depends on 1010, 1011, 1012, 1007,
1009.

- The Hardware Store's Vehicles tab lists the multicab and the jeepney: below Town greyed with "Town" (the doc's "shown
  greyed until then"); at Town **Order · ₱60,000** with "From the City motor shop · here tomorrow", then "Ordered ·
  arrives tomorrow". The morning card's first line "Your jeepney arrived from the City."
- The chief desk's **License test** button reads **Professional test** once licensed (from Town, hidden below it):
  "₱800: 8 questions. Pass with 7. It lets you drive a jeepney." and the CTL-1007 flow with 8 screens.
- At the chief desk **Route franchise** (from Town, with a jeepney): "₱5,000 at the Hall, then ₱500 a season. Drive
  Village–City: trips at 6, 9, 12, 15 and 18." **Get it · ₱5,000**.
- At the jeep stop on the jeepney the context button is **Drive 9:00 trip** inside the boarding window, else Disabled
  "Next trip 12:00" / "Trip taken" / "Storm"; the drive card "Village → City → Village · 2 h · 14 riders out" with a
  bar (1 s, Compose), then "+₱780 · +20 Labor XP".
- The bag's Vehicle tab: on a tricycle or jeepney card **Hire a driver · ₱250 a day** / **Driver hired · Let go**.
  The night summary's transport lines add "Jeepney trips · 3 · ₱1,920", "Driver: 8 rides · ₱120 − ₱250 wage".

**Acceptance criteria**
- [ ] Tests (VM): the Town rows and order state, the pro test flow, the route franchise card, the trip button's states
  and card, hire / fire, the night lines.
- [ ] Screenshots: the Vehicles tab at Town, a pro test question, the trip card, the night summary's transport lines.

## CTL-1016: Hauling and leasing out on screen

D-1503 (Hauling, a day of driving). Screen, M. Depends on 1013, 1014, 1015.

- The requests board gets a **Deliveries** chip beside the request kinds with **Fits my vehicle** / **All** (fits: the
  ridden vehicle's cargo holds the kg): a HAUL card "Haul 120 kg rice · Market → Eatery · ₱180 · Rosa", Take.
- The context button at a taken haul's from place: **Load** (Disabled "Needs 120 kg of cargo" / "Ride a vehicle"),
  then at its to place **Deliver** (Verb.Fix's pattern), toast "Delivered: Rosa paid ₱180. +10 Labor XP"; the Map app
  marks both places (findMarks' pattern); the HUD chip "Cargo 120 / 150 kg".
- The Hardware Store's Vehicles tab: on an owned tricycle not ridden **Lease it out** (a boundary stepper ₱200..₱400 by
  ₱50) → OfferLease; "Offered · ₱300 a day · Withdraw"; "Leased to Kai · ₱300 a day". The lease row lists players'
  offers first ("Mara's tricycle · ₱250 a day") then the shop's. **Buy another** on the tricycle row until 3 ("Fleet 2
  of 3").
- Night lines: "Boundary from Kai · +₱300" / "Boundary to Mara · −₱250"; Haul pay "Deliveries".

**Acceptance criteria**
- [ ] Tests (VM): the Deliveries filter, load / deliver states, the cargo chip, offer / withdraw / leased-to rows, the
  offers list, the fleet row, the night lines.
- [ ] Screenshots: the Deliveries board, the Load button with the cargo chip, the Vehicles tab with a lease offer.
