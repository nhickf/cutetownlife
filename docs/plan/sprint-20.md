# Sprint 20: village life, part 12 (M3): incidents and scandals

Written 2026-12-10 by the PO check-in (the gap check is in [GAPS.md](GAPS.md), round of 2026-12-10). Village
incidents and the corruption storyline (D-1404) give the village things that happen to you (a theft, a cold, a lost
camera) and give the reporter (CTL-941) and the council (CTL-938, CTL-947) the scandals they were built for. They
follow sprint 19's CTL-955.

Sources: the design doc's "Village incidents" and "Corruption and scandals" (decided), D-1404 and D-1403
([design-14.md](design-14.md); their PO decisions are kept). Decisions: [DECISIONS.md](DECISIONS.md), the row of
2026-12-10 for CTL-956–961 (the rules below restate it; DECISIONS wins on a conflict). Status lives in
[../STATUS.md](../STATUS.md).

Every ticket is Linux-buildable. Figma: page "Scandals + incidents (D-1404)" (the skim card, the bribe offer, page
one, the hearing, the outcome, the recall card, the incident cards, the settings). The bribe offer frame is out of
scope (below). Art: nothing new to draw; the hearing reuses the oath scene (CTL-937), the sick chip reuses
`Icon/Refreshed` tinted `status/danger` until art exists, the lock row reuses the Hardware Store's tool row picture.
Screenshots headless, Light and Dusk, portrait and landscape (CTL-872).

Rules for the whole sprint (as sprints 9 to 19):
- **Offline only.** Bribes between players, players' incidents on each other and the Village Watch job wait for the
  server (M4/M6). Players never steal from each other.
- **Brains never skim, report or answer incidents.** The sim-bots worlds play with incidents **Off** and politics
  **Clean** unless a scenario's overrides set `drama.incidents` / `drama.politics` (as `government.aiChiefBuilds`), so
  each engine PR says the 30-day report and the world checks are unchanged.
- All numbers go in **one** new nested group, `Tunables.drama` (`DramaTunables`): `CONSTRUCTOR_SLOTS_LEFT` 2 → 1 with
  CTL-956 only; CTL-957 and CTL-958 add fields to it. Save versions in build order: CTL-956 52, CTL-957 53, CTL-958 54,
  each with its migration test.
- Every incident and scandal roll uses its own stream (world seed, day, player, a salt), never the game's.
- **No map changes.** Every line of text ≤ 70 characters, English, sentence case. Words live in core:ui.
- Out of scope: fire (needs the extinguisher upgrade and building repairs; later), bribes, kickbacks and ghost
  projects (multiplayer), the Village Watch and Health Worker jobs, medicine, the clinic.

## CTL-956: World settings, theft and sickness in the engine

D-1404; design doc "Village incidents"; DECISIONS 2026-12-10 (CTL-956–961).

- **Settings** in `DramaTunables`: `politics: Politics` (`CLEAN`, `DRAMA`, `AI_ONLY`; default `DRAMA`, the doc's
  offline default) and `incidents: IncidentLevel` (`NORMAL`, `LOW`, `OFF`; default `NORMAL`). **`SetWorldDrama(politics?,
  incidents?)`**: humans only (`HumansOnly`), no clock or stamina, saved with the tunables (as `SetCaveDanger`).
- **When:** the night's INCIDENTS step, per human player (not `isNeighbor`), at most one incident a player a night,
  never in the player's first `incidentQuietDays` (7) play days (`joinedDay` counts 1). Chances below are NORMAL; LOW
  halves them (rounded down), OFF none. One roll a player a night decides which (theft first, then sickness).
- **Theft** (`theftChancePercent` 4): only when the player holds goods (not tools, not jewelry, not furniture) in the
  chest (`Player.storage`) or, with none stored, in the bag. Takes from the good with the most units:
  `theftPercent` (20) of its units rounded down, at least 1, at most `theftMaxUnits` (10), oldest first. Never cash
  or tools. **Prevented** by `Upgrade.DOOR_LOCK` (Hardware Store, `doorLockPrice` ₱1,200, after inflation, a want, an
  asset like the tools: never stolen again); a dog at home (`Player.pet` DOG, not `atPilar`) halves the chance
  (rounded down). `PlayerNight.theft` (itemId, units), notice `THEFT` (item, units) from VILLAGE_HALL.
- **Sickness** (`sickChancePercent` 2 in the Rainy and Typhoon seasons, 0 otherwise; `+sickSkippedMealsPercent` 4
  in any season when `mealsToday` was 0): `Player.sick = Sickness(since, until = day + sickDays (2))`; while sick max
  stamina is `−sickStamina` (20) lower (wakes with the lower max; floor 10). Clears itself the morning after `until`.
  **`TreatSickness`** (no place, an errand of `sickTreatMinutes` 30): pays `Tunables.healerFee(netWorth)` (the
  healer's, `MoneyFlow.HEALER`), clears it at once (max back, stamina not refilled). Refusals `NotSick`,
  `NotEnoughCash` (no debt here: a cold is not an emergency), `TooLate`. `PlayerNight.sick`, notice `SICK` (until).
- `MorningSummary` gets nothing new: the screen reads `PlayerNight`.
- **sim-bots:** `World` sets `drama.incidents = OFF` and `drama.politics = CLEAN` unless the scenario's overrides set
  them (`World.dramaIn`, as `aiChiefIn`); new scenario `solo-incidents.json` (solo, incidents NORMAL): its report
  prints thefts, units and sick days per role (report only).
- **Save 52:** drama tunables at their defaults (DRAMA, NORMAL), nobody sick, no lock.

**Acceptance criteria**
- [ ] Tests: the quiet week; one incident a night; LOW halves and OFF none; theft's target, amount, cap, oldest first,
  never tools or cash; the lock prevents, the dog halves; sickness by season and skipped meals, the lower max, the
  floor, the clearing morning; TreatSickness's fee and refusals; SetWorldDrama humans only; the migration;
  `CONSTRUCTOR_SLOTS_LEFT` 1.
- [ ] The PR states the 30-day report and the world checks are unchanged (worlds play with incidents Off).

## CTL-957: Lost items in the engine

Depends on CTL-956. The doc's "Lost item or pet: a small search quest on the service board"; D-1404's lost camera.

- **`RequestKind.FIND`**: a villager lost something at a place. Rolled with the morning's requests (its own salt in
  `requestSeed`), after the FIX requests and before the BRINGs, at `lostChancePercent` (10) a morning while
  incidents aren't OFF (LOW halves) and no FIND is open; only in a world with a human (as requests). The requester is
  a present villager; the item is one of `LOST_THINGS` (core:sim: camera, keys, hat, scarf, notebook, ball) by its
  own roll; `Request.place` is one of the village map's `places` names the code already names (Plaza, Playground,
  the river and the pond spots' places; a list `FIND_PLACES` in core:sim, checked by feature:world's MapNeeds so a
  missing place fails a test, not the game); pay `findPayMin..Max` ₱200..400 in ₱10, due 2..3 days; counts in
  `maxOpen` / `maxTaken`.
- **`FinishRequest(id, spot = place)`** at the place: `findMinutes` 30, `findStamina` 5, the BRING's points and
  reputation, `findXp` 10 in the core skill (gainBonusXp). Refusals as FIX's: `NotHere(place)`, `TooTired`,
  `TooLate`. A FIND past its due day leaves like any request (REQUEST_EXPIRED with the place).
- A finished FIND writes a TIP-kind lead for every reporter (subject: the requester, witness: the requester), as a
  witnessed incident is a story tip (D-1404); none when nobody is a reporter.
- **Save 53:** no FINDs; the new drama numbers at their defaults.

**Acceptance criteria**
- [ ] Tests: the roll's chance, LOW, OFF, one open at a time, a human needed; the place from FIND_PLACES; finishing at
  the place and each refusal; pay, points, XP; expiry; the reporter's lead; the migration; MapNeedsTest names
  FIND_PLACES.
- [ ] The PR states the 30-day report and the world checks are unchanged.

## CTL-958: Scandals in the engine: the skim, the story, the hearing

Depends on CTL-956. D-1404, D-1403; the design doc's "Corruption and scandals".

- **The skim** (politics DRAMA; AI_ONLY for AI officials only; CLEAN none):
  - **A player Chief**, once per project, while it is funded and building (`ProjectRun.buildingFrom` set, not
    done): **`SkimProject`** at the chief desk in the Hall's hours (`NotChief`, `NotHere`, `HallClosed`,
    `NoProject`, `AlreadySkimmed`, `PoliticsClean`): `skimPercent` (10) of the project's cost, rounded to ₱10, from the
    Fund to the player's cash (`FundLine.PROJECTS` entry by the Chief with `receipt = false`, `MoneyFlow.SKIM`, a
    transfer); the project's `doneOn` moves `skimDelayDays` (2) later ("built smaller"). `ProjectRun.skim` (who,
    pesos, day).
  - **The AI Chief** (Rosa or a seated villager Chief) skims on the night a project's cost is met, at
    `aiSkimChancePercent` (20) from its own stream (world seed, project); the pesos leave the Fund to nobody
    (`MoneyFlow.SKIM` from the Fund, a sink); same `ProjectRun.skim`.
  - Every skim leaves its evidence in the state: the Fund book entry without a receipt (`FundEntry.receipt`), a
    witness (`skimWitness`: the Treasurer if a villager, else Joel), and the place to photograph (the Village Hall).
- **The lead:** the night of a skim every reporter gets `LeadKind.SCANDAL` (subject: the official's id; project;
  pesos; witness as above; `expires` = day + `scandalLeadDays` 14). New `Evidence.PHOTO`: `NoteEvidence(leadId, PHOTO,
  photoId)` with a photo whose `map` is the village hall's room or whose `place` is "Village Hall", taken after the
  skim (`NotProof` otherwise). A SCANDAL lead's strength = pieces noted (LEDGER on its Fund board entry, WITNESS,
  PHOTO); `FileStory` needs 2 (fair) or 3 (strong); Nora refuses 1 (`NotEnoughEvidence`). Pay: page one always,
  `scandalPayPercent` (200) of the page-one pay. A bold story on a fair scandal runs; a weak one never.
- **Nora's own story:** a skim no player reporter filed by the lead's last day runs on its own the next morning with
  2 pieces (fair), by Nora (`Story.by = "nora"`), so a player Chief's skim can't stay hidden forever, and a solo player
  without the reporter job still sees the storyline.
- **The hearing** the night after the story runs (a new step part of COUNCIL): strong → the official returns the
  pesos plus `finePercent` (50) to the Fund (`FundLine.FINES` in; a player pays from cash, what it can't cover
  becomes debt, `MoneyFlow.FINE`; an AI official's comes from nowhere, a faucet into the Fund only); fair → no
  claw-back. Both: a player official's reputation `−scandalReputation` (15, floor 0) and `Player.scandalUntil` = day +
  `scandalSalesDays` (7) during which the player's stall buyers are `scandalDemandPercent` (80) of normal (in the stall
  market's per-player demand, after the display weight); a player Chief's recall opens on its own
  (`GameState.recall`, as at the third asker, CTL-947). An AI official: `Offices.caught[villagerId] + 1`; caught
  `aiCaughtLimit` (2) times, they don't run again (an AI Chief seat at the year's end goes to the top AI councilor; a
  councilor's to a starting one not caught). `NightSummary.hearing` (HearingResult: official, pesos, fine, strong),
  notice `HEARING` (official, project, pesos, fine) to every human.
- **Save 54:** no skims, no caught officials, no scandal; receipts true on every saved entry.

**Acceptance criteria**
- [ ] Tests: SkimProject's refusals and money, the delay, the receipt-less entry; the AI skim's chance and stream,
  none in CLEAN, AI_ONLY skips players; the lead and its three pieces, PHOTO's proof rule; FileStory's 2 / 3 and pay;
  Nora's own story; the hearing both ways (fine, debt, reputation, sales −20% for 7 days, the recall); an AI caught
  twice; FundBookRunTest still holds; the migration.
- [ ] The PR states the 30-day report and the world checks are unchanged (sim-bots worlds play CLEAN).

## CTL-959: Incident and scandal words (text)

Depends on CTL-956, CTL-957, CTL-958. core:ui `DramaTexts.kt`, as NewsTexts.

- Settings: "Politics" with Clean / Drama / AI only and a line each (D-1404's); "Incidents" with Normal / Low / Off.
- Incidents: the morning lines ("Overnight: 4 kg tomatoes went missing from your chest." / "... from your bag.", the
  prevention line "A door lock or a dog keeps thieves away."), sickness ("You caught a cold. −20 max stamina until
  Rainy 12.", "See the healer · ₱N", "Feeling better."), the THEFT / SICK / HEARING notice texts.
- FIND requests: "Mika lost her camera by the river." per thing and place, the board card's cost line, the done toast.
- The skim card (D-1404's words with the project and pesos, the evidence named: "It leaves a gap in the ledger, a
  witness and a photo at the Hall."), **Keep it clean** / **Skim ₱1,500**.
- Scandal stories: a headline per strength ("Chief skimmed ₱1,500 from the road fund"), the body naming the evidence,
  Nora's own byline, the hearing scene (the senior councilor's lines, strong and fair outcomes), the outcome toasts
  ("Returned ₱1,500 and a ₱750 fine to the Fund. Reputation −15.", "Villagers buy less at your stall for 7 days."),
  `leadNotebookLine` for SCANDAL ("The road fund · hard"), the PHOTO evidence toast.

**Acceptance criteria**
- [ ] Tests: every line ≤ 70 characters; a FIND line per thing in LOST_THINGS; each new notice kind has a text; the
  headline per strength.

## CTL-960: Incidents on screen

Depends on CTL-956, CTL-957, CTL-959.

- **Settings:** the creation screen (CreateKey) gets a "World" step row: Politics and Incidents chips (SegmentedChoice,
  defaults Drama / Normal); Settings' World tab (CTL-817, over a running game) gets the same two rows ->
  `SetWorldDrama`.
- **Theft and sickness:** the morning card's first lines from `PlayerNight.theft` / `.sick` (withIncidents, before the
  chore's); a HUD chip "Sick · until 06:00 Rainy 12" under the stamina bar (like Refreshed) that opens a small card
  (the lines, **See the healer · ₱N** -> TreatSickness, Disabled with its refusal; **Not now**); toast "Feeling
  better.".
- **The lock:** the Hardware Store's Tools tab lists "Door lock · ₱1,200" (days of income, Owned) -> BuyUpgrade.
- **FIND requests:** the board's cards show them (the thing, the place, "30 min · 5 stamina"); the place's walkable
  tile nearest its centre is the search spot (as PLAYGROUND's), `Verb.Search` there for a taken FIND (Disabled "Too
  tired" / "Too late", "Not taken"), `FX/Sparkle` or nothing without it, the pay float, toast "Found it! Mika paid
  ₱300."; the Map app marks it like a fix spot.

**Acceptance criteria**
- [ ] VM tests for each action and refusal; screenshots (creation world row, the Settings rows, the morning card with
  a theft, the sick card, the door lock row, a FIND card and the Search button), Light and Dusk, portrait and
  landscape.

## CTL-961: Scandals on screen

Depends on CTL-958, CTL-959, CTL-960.

- **The Chief's desk:** while a project is building and not skimmed, a row **Project funds** opens the skim card
  (D-1404's frame: **Keep it clean** first and default, closes; **Skim ₱N** -> SkimProject, toast "₱1,500 is in your
  pocket."). No card in CLEAN.
- **The Notebook:** SCANDAL leads with three evidence chips (Ledger, Witness, Photo) and "2 of 3 for a fair story,
  3 for a strong one"; the Fund board's receipt-less entry shows "No receipt" and **Note it** (as CTL-943's ledger);
  the witness's talk box **Note it**; photo mode's card (CTL-953) shows **Use as evidence** when the shot proves an open
  SCANDAL lead -> NoteEvidence(PHOTO, id), toast "Evidence: a photo (3 of 3 for a strong story).".
- **Page one** of the Village Daily shows the scandal story with its byline; the morning toast "Hearing tonight at the
  Hall." the day it runs.
- **The hearing:** after the night summary, before the landfall and morning cards, a HearingScene from the oath scene
  (CTL-937; the senior councilor as the speaker; strong or fair lines; one button **Pay back and the fine** /
  **Accept**); the outcome toasts; the recall card already exists (CTL-948).
- People: an AI official caught twice reads "Won't run again" on their profile.

**Acceptance criteria**
- [ ] VM tests; screenshots (the skim card, the Notebook with a scandal lead, the photo's evidence button, page one,
  the hearing both ways), Light and Dusk, portrait and landscape.
