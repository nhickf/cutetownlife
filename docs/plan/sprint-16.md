# Sprint 16: village life, part 8 (M3): the village builds and votes

Written 2026-12-09 by the PO check-in (the gap check is in [GAPS.md](GAPS.md)). The gap check found that **nothing
builds a town project in the game**: `GameState.build` and `completeProject` are only called by sim-bots scenarios,
so on a phone the quarry, the cave, the coast and the population jumps never arrive, and the Village Fund's Donate tab
is a placeholder. This batch closes that first (the design doc's Town projects (decided): "The Village Chief (a player
or an AI) picks the next town project ... funded by the Village Fund plus voluntary donations of money and materials
from any player. Every donor is listed on the finished building's plaque and gains reputation"), then the public
ledger and the offices and elections of D-1401 / D-1402. They follow sprint 15's CTL-931.

Sources: the design doc's Town projects (decided), Population (the jumps), Village government (decided), Story beat
"2. The road home" (the road is the first project); D-1401 and D-1402 ([design-14.md](design-14.md)); D-1104's
Village Fund sheet ([design-11.md](design-11.md)). Decisions: [DECISIONS.md](DECISIONS.md), rows of 2026-12-09 for
CTL-932 to CTL-937. Status lives in [../STATUS.md](../STATUS.md).

Every ticket is Linux-buildable. Figma: "Offices + elections (D-1401)" and "In office + ledger (D-1402)" frame the
offices, the ballot, the results card and the Fund board; the project sheet has no frame (PO, planned from D-1104's
Fund sheet and D-1402's "next project" list). Screenshots headless, Light and Dusk, portrait and landscape (CTL-872).

Rules for the whole sprint (as sprints 9 to 15):
- **Brains never donate, file for office or vote.** Every existing sim-bots scenario plays exactly as before: the
  30-day report and the world checks give the same numbers (say so in each engine PR). The AI Chief's projects are off
  in sim-bots worlds unless a scenario turns them on (CTL-932), because scenarios schedule their own projects.
- **No map changes.** Everything here uses objects the maps already have: the Village Hall's `chief-desk`, the `fund`
  shelf and the notice board. No placeholders this sprint.
- New numbers go in **one** new nested group, `Tunables.government` (`GovernmentTunables`);
  `Tunables.CONSTRUCTOR_SLOTS_LEFT` is 6. Each engine ticket takes the next free save version with its migration test.
- Every line of text ≤ 70 characters, English, sentence case.

## CTL-932: Town projects in the engine

Depends on nothing (Town.kt's `completeProject`, Fishing.kt's `TownProject` and `build`). Town projects (decided);
DECISIONS 2026-12-09 (CTL-932).

- `TownProject` grows to the Village level's list, in the AI Chief's order: `QUARRY_ROAD` ("Road repair", opens the
  quarry), `WAITING_SHED`, `FISHING_PIER` (opens the coast), `BASKETBALL_COURT`, `COVERED_MARKET`, `HEALTH_CENTER`,
  `PUBLIC_SCHOOL`. Existing saves keep the two old values by name.
- `GovernmentTunables.projects`: project → `ProjectSpec(costPesos, size, buildDays)`: road ₱15,000 MEDIUM 7 days
  (PO: the story's first project is priced small so it lands in the first season or two; its jump stays medium);
  waiting shed ₱15,000 SMALL 5; fishing pier ₱40,000 MEDIUM 10; basketball court ₱15,000 SMALL 5; covered market
  ₱40,000 MEDIUM 10; health center ₱100,000 BIG 14; public school ₱100,000 BIG 14. Costs are inflated like every
  price. `projectOrder` the list above; `fundReservePesos` 3,000; `aiChiefBuilds` true.
- `GameState.townProject: ProjectRun?` = (project, funded pesos, donors: player id → pesos given, startedOn,
  buildingFrom: day?, doneOn: day?). The night (a new `TOWN_PROJECT` NightStep right after the step that adds
  FUND_INCOME):
  1. no project running and `aiChiefBuilds`: the next unbuilt project in `projectOrder` starts (notice
     `PROJECT_STARTED` from VILLAGE_HALL to every human: project);
  2. while funding: everything in `villageFund` above `fundReservePesos` moves into `funded`, up to the cost
     (MoneyFlow.PROJECT_FUNDING, a transfer out of the fund); once `funded` = cost, `buildingFrom` = tomorrow and
     notice `PROJECT_FUNDED` (project, the day it's done);
  3. the night of `buildingFrom + buildDays - 1`: `build(project)` and `completeProject(size)`, `GameState.projects`
     keeps it, `townProject` = null, notice `PROJECT_FINISHED` (project), `NightSummary.projectFinished`.
  Funded pesos never go down (Design Review B8: "Village Fund project progress never goes down").
- `Action.Donate(pesos)`: refusals `NoProject`, `ProjectFullyFunded`, `InvalidQuantity`, `NotEnoughCash`; at most the
  pesos still missing; cash → `funded` (MoneyFlow.DONATION, a sink for the player and a want), the donor's total
  grows; reputation +1 per `donationReputationPesos` (1,000) given to this project, counted on the running total
  (a ₱600 and a ₱400 gift make one point). No clock or stamina (an errand at the fund shelf, as `SellToFund`).
- `Action.DonateGoods(itemId, kg)`: stone and gravel only (`NotDonatable` else), at the fund's own per-kg price
  (`fundPricePerKg`), the value added to `funded` and the donor's total like money, the goods leave the bag
  (MoneyFlow none: goods); same refusals.
- `projectProgress()` for the screens: project, funded, cost, percent, building days left, donors by amount.
- **sim-bots:** `World` sets `aiChiefBuilds` false unless the scenario's overrides set it; a new scenario
  `solo-chief.json` (the solo scenario with `government.aiChiefBuilds: true`, no scheduled projects, no
  `quarryOpensDay`) prints each project's funded and finished day (median of seeds, report only). The PR states the
  road's finished day; if it is past day 56, say so for the PO (don't change the costs in this ticket).
- Save: the next version: no project running, the government tunables at their defaults; a world that already holds
  `QUARRY_ROAD` / `FISHING_PIER` keeps them, and the AI Chief skips built projects.

**Acceptance criteria**
- [ ] Tests: the first project starts on the first night; the fund above the reserve moves in and never comes back;
  building starts the night it is funded and finishes after `buildDays` (quarry opens, population jump applied);
  the next project starts the night after; every Donate / DonateGoods refusal; reputation per ₱1,000 on the running
  total; donors listed; notices; save migration (including a save that already built the road).
- [ ] Bot report and every existing world check unchanged; `solo-chief` reported in the PR.

## CTL-933: Town projects on screen

Depends on CTL-932 (D-1104's Fund sheet, `OreViews.kt`; the Village Hall `chief-desk`; D-604's morning card).

- **The Fund sheet's Donate tab** (the `fund` shelf) stops being a placeholder: the project card on top (name, what it
  opens or "+20 residents", "₱9,200 of ₱15,000" and a `PixelProgressBar`, or "Building · done Dry 21"), the amount
  (−/+100, ₱500 / ₱1,000 / All missing, capped by cash), **Donate · ₱N** → `Donate`; a row each for stone and gravel
  in the bag ("Give 40 kg stone · worth ₱200") → `DonateGoods`; Disabled with the engine's refusals ("Fully funded",
  "Not enough cash"). Toast "Thank you! ₱1,000 to the road repair." and, when it earns one, "+1 reputation".
- **The chief desk** gets a **Projects** button beside Permits: the project sheet: the running project's card (as
  above, plus "Top donors" with the five biggest, yours marked), then **Next up**: the rest of `projectOrder` not
  built, each with its cost after inflation, size ("+10 residents") and what it opens; **Built**: the finished ones.
- **Where the bar shows:** the phone home's "Today in the village" card adds "Road repair: 61% funded" (or "building,
  3 days left") as one of its lines; the Village Daily's News adds the project's line each morning and "The road
  repair is finished." the morning after. This is the "town project bar" the day 5 tip names (keep the tip's words).
- **Morning card:** the morning after `PROJECT_FINISHED`, the first line "The road repair is finished. The jeep runs
  to the quarry now." (a line per project: the pier "Fishing at the coast is open.", the rest "The village grew: +N
  residents."). The three notices reach Messages through `NoticeTexts.kt`.
- The quarry stop's "No road" line keeps working; it now also says "Road repair: 61% funded".

**Acceptance criteria**
- [ ] VM tests: donate amounts and caps, goods rows, refusals as Disabled reasons, the project sheet's lists, the
  morning line, the Today and Village Daily lines; notice texts.
- [ ] Screenshots: the Donate tab (funding and building), the project sheet, the morning card; Light and Dusk,
  portrait and landscape.

## CTL-934: The Fund book in the engine

Depends on CTL-932 (the fund's flows already in the ledger: FUND_INCOME, FUND_SALES, CONTEST_PRIZE,
FESTIVAL_STALL_RENT, PROJECT_FUNDING). D-1402 "The public ledger".

- `GameState.fundBook: FundBook` = this season's and last season's totals per `FundLine` (In: stall and plot rent,
  permits, sales tax, land tax, board fees, festival stall rent, donations (money and goods' value, CTL-932);
  Out: stone and gravel bought, contest prizes, projects, honoraria (CTL-936)), plus up to 50 entries for the Out
  lines and donations (day, line, pesos, who: a player id or "village"), newest kept. The season's first night moves
  this season to last season. Opening and closing balances of each season.
- Every place the fund changes writes the book in the same step; a test sums the book against `villageFund` over a
  30-day solo run (they must agree to the peso).
- Save: the next version, an empty book whose opening balance is the fund as loaded.

**Acceptance criteria**
- [ ] Tests: each line from its source; the season roll; the 30-day sum check; the migration. Bot report unchanged.

## CTL-935: The Fund board on screen and on the phone

Depends on CTL-934 (D-1402's Fund board frames; the notice board pattern of CTL-823).

- The chief desk gets **The Fund board** (D-1401's button name): tabs **This season** / **Last season**; **In** and
  **Out** lines with their totals, the opening and closing balance; a tap on a line lists its entries ("Dry 12 · road
  repair · ₱6,400 · by the Chief"). Read-only.
- The phone's Bank app adds a **Village Fund** row (balance, this season in and out) that opens the same board, once
  the player has looked at it at the Hall (a `TutorialProgress`-style flag kept in slot.json, as `guideRead`).

**Acceptance criteria**
- [ ] VM tests: totals, tabs, the entries list, the phone row's unlock. Screenshots both places, both themes, both
  orientations.

## CTL-936: Offices and elections in the engine

Depends on CTL-932 (projects, the promise list) and CTL-934 (honoraria in the book). D-1401, D-1402's honorarium;
Village government (decided); DECISIONS 2026-12-09 (CTL-936).

- `GameState.offices: Offices` = chief and council seats, each a `Holder` (`Villager(id)` or `Player(id)`), and the
  term's last day. A new world: Chief Rosa, Council Ben, Iris and Dante (`councilSeats` 3 on a Village), the term
  ends on the year's last day (Cool 28).
- `FileForOffice(seat CHIEF | COUNCILOR, promise: TownProject?)` at the chief desk, 08:00–17:00 (`hallOpens`,
  `hallCloses`): refusals `NotHere`, `HallClosed`, `TooNew` (fewer than `daysToRun` 30 days in the village),
  `FilingClosed` (after `filingCloseDay` 14 of Cool), `AlreadyFiled`, `NotAProject` (a promise already built). Free.
  A player may run for one seat a year. Withdraw with `WithdrawCandidacy` before filing closes.
- `CastVote(chief: candidate?, council: up to councilSeats candidates)` on the term's last day, 06:00–18:00 at the
  hall: `NotVotingDay`, `PollsClosed`, `AlreadyVoted`, `NotACandidate`, `TooManyVotes`. Humans only.
- The night of the term's last day, a new `ELECTION` NightStep (before CASH_FLOWS): candidates are the filed players
  and the AI incumbents (an AI holds its seat on the ballot while fewer players run than seats, D-1401 "on a
  server"). Each present villager votes for Chief and for `councilSeats` councilors by score + a roll 0..`voteNoise`
  (10) from the world seed, the year and the villager (its own stream): a player's score is its reputation plus
  `promiseBonus` (10) when its promise was built in the year; Rosa's `aiChiefScore` 40, an AI councilor's
  `aiCouncilScore` 20. Each human's ballot adds one vote. Ties go to the incumbent, then the earlier filing. Results
  in `NightSummary.election` (`ElectionResult`: every candidate's votes and share, who won) and notice
  `ELECTION_RESULTS`; the new term starts the next morning (`Player.office` = seat and term end); losing costs nothing.
  With no player filed, the incumbents stay and no result is written.
- Honorarium: every Sunday's night in CASH_FLOWS, out of the fund (what it holds, the Chief first):
  `chiefHonorarium` ₱700, `councilorHonorarium` ₱400 to player office holders (MoneyFlow.HONORARIUM, a transfer; AI
  holders draw nothing). It goes in the Fund book (CTL-934).
- A player Chief has no desk powers until the next batch: the AI order still picks projects (say so in the PR).
- Brains never file or vote; sim-bots worlds have no filed player, so nothing changes. Save: the next version, the
  starting offices, nobody filed.

**Acceptance criteria**
- [ ] Tests: every filing and voting refusal; a solo election where reputation 45 beats a councilor and loses to Rosa
  at 30; the noise roll is fixed for a seed; ties; the term handover; the Sunday honorarium and a fund that can't pay
  it all; no election result without a filed player; the migration. Bot report unchanged.

## CTL-937: Offices and elections on screen

Depends on CTL-936 (D-1401's nine frames; CTL-896's scene player for the oath).

- The chief desk's **Offices** button: D-1401's offices sheet ("Chief: Rosa · to Cool 28", "Council: 3 seats" with
  the holders, "Elections at the end of each year. 30 days in the village to run.", your record: days in the village
  with a check, reputation, given to the Fund), **Run for office** → the filing sheet (seat chips, the promise picker
  from the projects not built, **File · Councilor**, Disabled with the engine's refusals) and **Withdraw**.
- The Calendar marks Cool 14 (filing closes) and Cool 28 (voting day) once the player has filed or is eligible
  (Mark/Festival stands in; a "Vote" detail line); Today and the morning card say "Voting day: the Hall is open
  6:00 to 18:00." on the day.
- **The ballot** on voting day (the chief desk's Vote button): one choice for Chief, up to three for Council, "Votes
  stay secret.", **Cast your vote** → `CastVote`.
- **Results** after that night's summary, before the landfall and morning cards: "Chief: Rosa (58%). Council: you
  (41%), Ben, Iris." with **Details** (every share) and, on a win, **Take office** → the oath scene (Rosa as
  SceneSpeaker.OFFICIANT's stand-in: "Serve the village, keep the books open, and mind the Fund. Ready?" **Take the
  oath**), toast "You took office: Councilor until Cool 28 next year." On a loss D-1401's "Not this year..." card.
- People: an office holder's row says "Councilor" / "Chief". The night summary's HONORARIUM line reads "Honorarium".

**Acceptance criteria**
- [ ] VM tests: the offices sheet, filing and its Disabled reasons, the calendar marks, the ballot limits, the results
  card in order with the other cards, the oath. Screenshots of each sheet and card, both themes and orientations.
