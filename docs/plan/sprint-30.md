# Sprint 30: M5 growth, part 6 (building upkeep and closures, the Town's services, Health and Tech unlocks)

Planned by the PO check-in, 2026-12-12 (GAPS.md, round of 2026-12-12, third). Sprint 29 ends with CTL-1029. The gap
check against the design doc's Town growth (D-1504) and Skills found three rules with no code:

- **Building upkeep and closures (D-1504):** "never back down a level, but buildings close while the town's money is
  short": "the health center closes until it's paid back. Its jobs pause." It reopens the night the Fund covers it.
- **The Town's services:** the Town opens "police and fire station ... and barber shop and their jobs"
  ("Firefighters come with the Town level"). CTL-995 opened the restaurant and repair shop jobs only.
- **Health and Tech level unlocks:** "each level unlocks something small and useful". CTL-1023 gave both skills XP;
  `skillUnlocks` still says "Unlocks come in a later update." for them.

The numbers the doc leaves open are the PO's (DECISIONS 2026-12-12, sprint 30).

Rules for the whole sprint (as sprints 26 to 29):
- **No Tunables constructor slot is left.** Upkeep numbers nest in a new `UpkeepTunables` at
  `Tunables.government.town.upkeep` (core:sim, new `Upkeep.kt`); the Town services' in `TownTunables`; Health's in
  `DramaTunables`, Tech's in `PhotoTunables`. `TunablesSlotsTest` stays green.
- Each engine ticket takes the next save version (90 onward, after CTL-1028's 89) with a migration (defaults, nothing
  closed) and a SaveCodec round trip; every new action and refusal is `@Serializable` (`EveryActionTest`).
- **Brains never notice any of it.** sim-bots' `World` plays `upkeep.enabled = false` unless a scenario's overrides set
  an `government.town.upkeep` key (as `World.painsIn` / `haulsIn`), so the Simulation run after each engine ticket must
  read the same checks. The Town services' job (barber) is not in `townJobStarts`'s brain-read starts (as CTL-995's).
- Costs are inflated like other prices.
- **Art: pack art only** (2026-12-10). No new sprite lists, no new map art (CTL-913).
- Screens: the headless screenshot rule, portrait and landscape (CTL-872), under `docs/screenshots/CTL-<n>/`.
- Words in core:ui (`TownTexts.kt`, `SkillLines.kt`), every line ≤ 70 characters, English only.

Order (after 1028, 1029): 1030 → 1031 → 1032 → 1033 → 1034.

## CTL-1030: Building upkeep and closures (engine)

D-1504 ("A building closes"). Engine, M. Depends on CTL-932, CTL-934, CTL-1024.

- `UpkeepTunables(enabled = true, permillePerWeek = 5, buildings = [PUBLIC_SCHOOL, HEALTH_CENTER, NEW_TERMINAL,
  WASTE_FACILITY, AFFORDABLE_HOUSING])`: only built buildings that do something cost upkeep. A week's upkeep is
  `projectCost(p)` (inflated) × 5 ‰, half up: ₱500 for the school and the health center, ₱750 the terminal, ₱600 the
  waste facility, ₱1,000 affordable housing (at no inflation).
- Sunday nights in CASH_FLOWS, after the honoraria and post pay: each built upkeep building in `projectOrder` pays its
  week out of the Village Fund (`fundMoved(FundLine.UPKEEP, …, FundBook.VILLAGE, project)`, a new Out line with
  entries; `MoneyFlow.UPKEEP`, a sink no player carries). One the Fund can't cover in full pays nothing and closes:
  `GameState.closedBuildings: Map<TownProject, ClosedBuilding(since, owed)>`, `owed` = that week. A closed building's
  later Sundays add their week to `owed` instead of paying.
- TOWN_PROJECT, before the project funding: each closed building in `projectOrder` whose `owed` the Fund covers is paid
  (same line) and reopens. Upkeep and arrears come before the AI Chief's funding; the ₱3,000 reserve doesn't shield
  upkeep.
- `buildingOpen(p)` = built and not closed. While closed: PUBLIC_SCHOOL — no school-day XP (`withSchoolDay` skips) and
  no school fee on a season's first night; HEALTH_CENTER — `WorkShift(HEALTH_DESK)` refused `BuildingClosed(HEALTH_CENTER)`
  (only at Town or City: in a Village the desk has no building); NEW_TERMINAL / WASTE_FACILITY / AFFORDABLE_HOUSING —
  the growing pain they fix reads as unfixed (`traffic()`, `polluted()`, `risingCosts()` use `buildingOpen`).
- Notices to humans from VILLAGE_HALL: `BUILDING_CLOSED` (project, owed) and `BUILDING_REOPENED` (project);
  `NightSummary.closures` (closed and reopened tonight). Never back down a level; town levels count built projects
  whether open or not.
- `upkeepWeek(): List<UpkeepLine(project, pesos)>` and `upkeepDue()` for the screens. `SetUpkeep(on)` is not added:
  the switch is the tunable (sim-bots only).
- Save version 90: upkeep tunables at their defaults, nothing closed.

**Acceptance criteria**
- [ ] Engine tests: each week's amounts, the order, a short Fund closes the first it can't cover and pays the next,
  arrears grow, reopening the night they're covered, each closure's effect, the Fund book entries, notices, never a
  level down; migration; sim-bots' World plays it off (the Simulation run's checks unchanged).

## CTL-1031: Upkeep and closures on screen

D-1504 (planned from the town board and the Fund board; no Figma frame for upkeep: DECISIONS). Screen, M. Depends on
1030, CTL-996, CTL-935.

- The town board's Town tab: an **Upkeep** section from Town ("Every Sunday from the Fund: ₱1,000", a row a building
  "Health center · ₱500 a week" or "Closed · owes ₱1,000" in `statusDanger`).
- A warning toast the morning after a closure and the Village Daily's news line: "The health center is closed until
  the Fund pays ₱500. Its jobs pause." (`buildingClosedLine`); reopened: "The health center is open again."
  Both notices reach Messages' Village Hall thread.
- The Fund board's Out lines include Upkeep with its entries ("Rainy 7 · health center · ₱500").
- The jobs board's Health desk card while closed: Disabled "Health center closed" (the engine's refusal words); the
  Chief's desk home shows "Upkeep this Sunday: ₱1,000" (`upkeepDue`).
- The night summary's village lines add "Upkeep: ₱1,000 from the Fund" and a closure line.

**Acceptance criteria**
- [ ] VM tests; screenshots (portrait and landscape) of the town board's Upkeep section with a closed building, the
  closure toast and the Fund board's Upkeep entries.

## CTL-1032: The Town's services: the barber shop, police and firefighters (engine)

Design doc Town growth ("police and fire station ... barber shop and their jobs"; "Firefighters come with the Town
level"), D-1504. Engine, S. Depends on CTL-995, CTL-956, CTL-965.

- `Job.BARBER_SHOP` at 09:00 or 14:00, `townLevel` TOWN (a side job like the restaurant; `JobNotOpen(TOWN)` below it),
  in `townJobStarts`, never in `shiftStarts` (brains never work it). Its pay and stamina are the side jobs' table's
  CORNER_STORE row.
- `TownTunables.policeTheftPercent = 50` and `firefighterFirePercent = 50`: from Town level, `incidentChances` takes
  the theft and fire chances × 50% (rounded down, after LOW's halving). A Watch patrol still stops thefts outright.
- Save version 91: the two numbers at their defaults, the barber's starts in a saved `townJobStarts` (saved rows kept).

**Acceptance criteria**
- [ ] Engine tests: the barber refused below Town and worked at Town, the chances halved at Town and not in a Village,
  LOW and Town together; migration; brains never work it.

## CTL-1033: The Town's services on screen

D-1504 ("What opened"). Screen, S. Depends on 1032, CTL-996.

- The level-up card's "New:" lines name the barber shop, the police and the firefighters (`townLevelUpNew`, two
  lines, each ≤ 70 characters); **See what opened** lists the barber shop's job.
- The jobs board lists the barber shop (below Town: "Opens at Town level").
- The incident morning lines at Town add "The police patrol the village now." once (the morning after the level-up,
  with the card) — no other change.

**Acceptance criteria**
- [ ] VM tests; screenshots (portrait and landscape) of the level-up card and the jobs board with the barber.

## CTL-1034: Health and Tech level unlocks

Design doc Skills ("each level unlocks something small and useful"); CTL-1023. Engine + core:ui words, M. Depends on
CTL-1023, CTL-956, CTL-951.

Health (numbers in `DramaTunables`; the level is the player's Health level):
- Health 2: your healer fees (pass-out HEALER, `TreatSickness`, `TreatInjury`) × 80%, half up (`healthFeePercent` 80).
- Health 3: your colds last one night less, at least one (`healthColdDaysLess` 1).
- Health 5: a Health desk shift pays × 120% (`healthDeskPayPercent` 120; the Fund still pays only what it holds).
- Health 7: HEALER wakes you with +10 stamina, up to max (`healthWakeBonus` 10).

Tech (numbers in `PhotoTunables`; the player's Tech level):
- Tech 2: photo XP for the first 8 photos a day (`techPhotoXpPerDay` 8).
- Tech 3: 2 more stickers a photo (`techStickerBonus` 2).
- Tech 4: the Daily's reader photo pays you × 150% (`techReaderPhotoPercent` 150).
- Tech 6: your photo contest entries score +5 (`techContestBonus` 5).

- core:ui `skillUnlocks(HEALTH)` / `(TECH)` list these (levels and numbers read from the Tunables), replacing
  `UNLOCKS_LATER` for both; the skills panel shows them with no screen change.
- Save version 92: the new numbers at their defaults.

**Acceptance criteria**
- [ ] Engine tests: each unlock below and at its level; core:ui `SkillLinesTest` for both skills; migration; the
  skills panel screenshot (portrait and landscape) of the Health detail.
