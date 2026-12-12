# Sprint 29: M5 growth, part 5 (growing pains at City level, the fair's prize animal and best stall)

Planned by the PO check-in, 2026-12-12 (GAPS.md, round of 2026-12-12, second). Sprint 28 ends with CTL-1023. The gap
check against the design doc's "Regional fair and growing pains" (Town levels, D-1504) found two rules with no code:

- **Growing pains (at City level):** "success brings problems for the elected government to manage, reported in the
  Village Daily: **Traffic:** too many vehicles make trips 25% slower until the Council builds a new terminal or caps
  tricycle franchises. **Pollution:** the quarry and new businesses lower the river's fish and raise sickness, until a
  clean-up drive, a waste facility or a quarry quota fixes it. **Rising costs:** rent and land prices rise with
  prosperity, until the town builds affordable housing. The host can switch growing pains off."
- **The regional fair:** "best crop, best dish, prize animal, best stall and the basketball finals". CTL-998 built crop
  and dish; this sprint adds prize animal and best stall. The basketball finals stay later (no court map or mini-game).

The numbers the doc leaves open are the PO's (DECISIONS 2026-12-12, sprint 29).

Rules for the whole sprint (as sprints 26 to 28):
- **No Tunables constructor slot is left.** Growing-pains numbers nest in a new `GrowingPainsTunables` at
  `Tunables.government.town.pains` (core:sim, new `GrowingPains.kt`); the fair's in `TownTunables`. `TunablesSlotsTest`
  stays green.
- Each engine ticket takes the next save version (86 onward, after CTL-1023's 85) with a migration (defaults, nothing
  active, pains **on** for existing worlds) and a SaveCodec round trip; every new action and refusal is `@Serializable`
  (`EveryActionTest`).
- **Brains never join a clean-up, enter the fair or propose.** sim-bots' `World` plays `pains.enabled = false` unless a
  scenario's overrides set it (as `World.dramaIn` / `haulsIn`), so the Simulation run after each engine ticket must read
  the same checks.
- Growing pains act only while `townLevel == CITY` and `pains.enabled`. Nothing changes for a Village or a Town.
- Prices and costs are inflated like other prices.
- **Art: pack art only** (2026-12-10). No new sprite lists. No new map art (CTL-913): a spot a ticket needs follows the
  placeholder rule (one game object, `placeholder=true`, listed for Nhick).
- Screens: the headless screenshot rule, portrait and landscape (CTL-872), under `docs/screenshots/CTL-<n>/`.
- Words in core:ui (`TownTexts.kt`, or a new `PainsTexts.kt`), every line ≤ 70 characters, English only.

Order (after 1022, 1023): 1024 → 1025 → 1026 → 1027 → 1028 → 1029.

## CTL-1024: Growing pains: the switch, the City projects and rising costs (engine)

Design doc Town levels ("Growing pains", "Rising costs"), D-1504. Engine, S/M. Depends on CTL-995, CTL-997.

- `GrowingPainsTunables` at `TownTunables.pains`: `enabled` true, `risingCostsPercent` 115, `trafficThreshold` 4,
  `trafficPercent` 125, `pollutionKg` 2,000, `pollutionDays` 28, `pollutionBitePercent` 10, `pollutionSickPercent` 2,
  `cleanUpJoins` 5, `cleanUpDays` 28, `cleanUpMinutes` 60, `cleanUpStamina` 10, `cleanUpXp` 20, `quarryQuotaKg` 60,
  `franchiseCap` 3 (CTL-1025 and CTL-1026 use the rest).
- `SetGrowingPains(on)`: humans only (`HumansOnly`), no clock; on a server the host's player only (`NotHost`, as `Ban`).
  `GameState.painsActive()` = CITY and enabled.
- Three City projects (`TownProject`, `ProjectSpec.townLevel` CITY: `projectOpen` true only at CITY): `NEW_TERMINAL`
  "New terminal" ₱150,000 BIG 14, `WASTE_FACILITY` "Waste facility" ₱120,000 BIG 14, `AFFORDABLE_HOUSING` "Affordable
  housing" ₱200,000 BIG 14 (+ the BIG project's residents). Added to `DEFAULT_PROJECTS` and the end of the default
  `projectOrder` (after the legacy ones), so the AI Chief reaches them in that order; a player Chief picks them through
  `Change.NextProject` as any.
- **Rising costs:** while `painsActive()` and `AFFORDABLE_HOUSING` isn't built, `plotRentNow`, `stallRentNow` and the
  land tax's property value are × `risingCostsPercent` (half up, after the council rate and before inflation).
  `GameState.risingCosts()` true then; `NightSummary.pains` (`PainsNight`: risingCosts, traffic, polluted, and what
  started or ended tonight) written in TOWN_PROJECT after the town level; notice `GROWING_PAIN` (kind "costs" | "traffic"
  | "pollution", "started" | "ended") from VILLAGE_HALL to humans when one starts or ends.
- Save version 86: pains tunables at their defaults (enabled true), the three rows join a saved projects table and
  projectOrder (saved rows kept).

**Acceptance criteria**
- [ ] Engine tests: nothing at Village or Town; rents and land tax × 115% at CITY, back to normal the night affordable
  housing is built and with the switch off; the refusals; the notice once on start and once on end; the projects closed
  below CITY; migration; `TunablesSlotsTest` green.
- [ ] sim-bots: `World` plays pains off unless a scenario's overrides set them; Simulation reads the same checks.

## CTL-1025: Traffic and the franchise cap (engine)

Design doc Growing pains ("Traffic"), D-1503, D-1504. Engine, M. Depends on 1024, CTL-1008, CTL-1011, CTL-1014.

- `trafficCount()` = tricycle franchises held + jeepney route franchises held + motor vehicles owned by players
  (`isMotor`, not leased from Raf). `GameState.traffic()` while `painsActive()`, `NEW_TERMINAL` not built, the franchise
  cap off, and `trafficCount() ≥ trafficThreshold` (4).
- While traffic: a tricycle ride's `rideMinutes`, a jeepney trip's `jeepneyTripMinutes`, a haul's `haulMinutes` and a
  motor vehicle's quarry trip are × `trafficPercent` (125%, rounded up). Walking, bicycles and karitons are unchanged
  (they go around).
- `Change.CapFranchises(on)` through `ProposeChange` by the player Chief (the AI Chief proposes it with a player on the
  council when traffic has run 7 nights; AI councilors vote yes while traffic is on): passed, `GameState.franchiseCap` is
  on and traffic ends that night; `BuyFranchise` / `BuyRouteFranchise` are then refused `FranchisesCapped(cap)` while
  franchises held ≥ `franchiseCap` (3). Turning it off goes through the council the same way.
- Save version 87: no cap.

**Acceptance criteria**
- [ ] Engine tests: the count, each slowed time and the unchanged ones, the cap's vote, refusal and the traffic's end,
  the new terminal ending it, nothing below CITY; migration; a sim world unchanged.

## CTL-1026: Pollution and the clean-up drive (engine)

Design doc Growing pains ("Pollution"), D-1504. Engine, M. Depends on 1024, CTL-956 (sickness), CTL-701, CTL-703.

- `GameState.minedKg` (the last `pollutionDays` (28) days' kg mined by every player, a 28-entry ring written at night).
  `polluted()` while `painsActive()`, `WASTE_FACILITY` not built, no clean-up holding (below), and the 28 days' kg ≥
  `pollutionKg` (2,000) or the quarry quota is off and the town has ≥ 2 legacy projects ("new businesses").
- While polluted: POND and RIVER bite chances − `pollutionBitePercent` (10 points) and their rare rows' weight 0; the
  night's cold roll adds `pollutionSickPercent` (2) for humans (the drama setting still halves or turns it off).
- **Clean-up drive:** `JoinCleanUp` at the river (`place` "River", the village `places` name; `NotHere` elsewhere),
  06:00–17:00, once a player a day (`CleanedToday`), `cleanUpMinutes` 60, `cleanUpStamina` 10, `cleanUpXp` 20 Public
  Service (`gainBonusXp`), reputation +1; refused `NotPolluted` when not polluted. At `cleanUpJoins` (5) joins in a
  season (players × days), `GameState.cleanUntil` = tonight + `cleanUpDays` (28): pollution ends and doesn't return
  before then; the joins reset.
- `Change.QuarryQuota(on)` through the council (AI councilors yes while polluted): while on, a player's mined kg a day
  is capped at `quarryQuotaKg` (60): `MineNode` / `MineRock` refused `QuotaReached(60)` once reached (the find that
  crosses it lands whole). `GameState.quarryQuota`.
- Save version 88: empty ring, no clean-up, no quota.

**Acceptance criteria**
- [ ] Engine tests: the ring and threshold, the fishing and sickness effects, each clean-up refusal, five joins clearing
  it for 28 days, the quota's vote and refusal, the waste facility ending it; migration; a sim world unchanged.

## CTL-1027: Growing pains on screen

D-1504 (no Figma frame; planned from the Chief's desk, Village Daily and World settings patterns, DECISIONS). Screen, M.
Depends on 1024, 1025, 1026, CTL-939, CTL-948, CTL-960.

- **Village Daily:** a news line a pain while it runs ("Traffic: rides take longer until the town acts.", "The river is
  dirty: fewer fish, more colds.", "Rents are up with the town's prosperity.") and one the morning it ends; the
  `GROWING_PAIN` notice's words in Messages.
- **Today in the village:** "Clean-up drive at the river: 3 of 5 joined" while polluted.
- **Chief's desk:** rows Franchise cap (On / Off) and Quarry quota (On / Off) at CITY, each proposing its Change with the
  existing sheet pattern (a line saying what it does and the pain it fixes); the council vote card words for both.
- **The river:** while polluted, the river `places` tile gets a one-tile `cleanup` interactable (as FIND's search spot):
  Verb.CleanUp ("Clean up", `Icon/Repair` stand-in; Disabled "Done today" / "Too tired" / "Too late") → `JoinCleanUp`,
  toast "Thank you! The river is a little cleaner. 3 of 5 joined."; `FX/Sparkle`.
- **World settings** (the World tab and creation's World row): "Growing pains" On / Off → `SetGrowingPains`, line "At
  City level: traffic, pollution and rising costs".
- The Hardware Store's and the Map app's rent lines show "· City prices" while rising costs run; the night summary's
  village line names a pain that started or ended.

**Acceptance criteria**
- [ ] VM tests for each piece; screenshots (portrait and landscape) of the desk rows, the clean-up button and toast, the
  Daily with a pain, the World setting.

## CTL-1028: The regional fair: prize animal and best stall (engine)

Design doc Town levels ("prize animal, best stall"), D-1504. Engine, M. Depends on CTL-998, CTL-808, CTL-604.

- `FairCategory.ANIMAL` and `FairCategory.STALL` (no item category: `itemCategory` nullable; `NotAnEntry` for an item on
  them).
- `EnterRegionalFairAnimal(animalId)`: a grown animal the player owns (`NoSuchAnimal`, `NotGrown`); score
  `30 + happiness × 6 ÷ 10` (happiness clamped 0..100; 30..90) + 10 when it ate yesterday and today. The animal stays
  home; until the fair's night `ButcherAnimal` / `SellAnimalLive` refuse it `AtTheFair`.
- `EnterRegionalFairStall`: a player with a stall (`NoStall`); score `30 + 2 × regulars + units sold yesterday ÷ 5`,
  capped 100 (`Player.stallUnitsYesterday` added if the engine doesn't keep it, written in STALL_SALES).
- The rest as CTL-998: one entry a category a player, Village Hall hours, Cool 1..19, the best entry is the village's,
  else the villager's at `fairVillagerScore` 50 (`fairVillagers` ANIMAL carmen, STALL rudy); the same prize, reputation,
  plaque and demand on a win; `FAIR_RESULTS` carries four args a category for all four.
- Save version 89: the two villagers join a saved `fairVillagers` (saved entries kept).

**Acceptance criteria**
- [ ] Engine tests: each refusal, both scores, the animal locked until the night, ranking with four categories, the
  notice args; migration; brains never enter.

## CTL-1029: The fair's prize animal and best stall on screen

D-1504 (planned from CTL-999's Fair tab). Screen, S. Depends on 1028, CTL-999.

- The town board's Fair tab lists four categories: Prize animal ("Your best hen · 78", **Enter** → a picker of grown
  animals with their scores and happiness, → `EnterRegionalFairAnimal`) and Best stall ("Your stall · 64", **Enter** →
  `EnterRegionalFairStall`, the score's two parts shown), each Disabled with the engine's refusal words.
- The animals sheet marks an entered animal "At the fair on Cool 20" and its Butcher / Sell live rows Disabled
  "At the fair".
- The fair results card shows the four rankings.

**Acceptance criteria**
- [ ] VM tests; screenshots (portrait and landscape) of the Fair tab with four categories, the animal picker and the
  results card.
