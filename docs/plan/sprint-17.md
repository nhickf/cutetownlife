# Sprint 17: village life, part 9 (M3): in office, and the news

Written 2026-12-09 by the PO check-in (the gap check is in [GAPS.md](GAPS.md), round of 2026-12-09, fourth). After
CTL-936 / 937 a player can win a seat, but an office holder has nothing to do. This batch gives the Chief a desk
(rates and the next project) and the council a vote (D-1402), then starts the reporter and the Village Daily's
good-news stories (D-1403). They follow sprint 16's CTL-937.

Sources: the design doc's Village government (decided) and Village Daily and Reporter (decided); D-1402 and D-1403
([design-14.md](design-14.md)); D-1204's paper and D-302's message cards. Decisions: [DECISIONS.md](DECISIONS.md),
rows of 2026-12-09 for CTL-938–940 and CTL-941–943 (the rules below restate them; DECISIONS wins on a conflict).
Status lives in [../STATUS.md](../STATUS.md).

Every ticket is Linux-buildable. Figma: "In office + ledger (D-1402)" frames the desk, a rate, the next project, the
council vote card and the result toast; "Reporter + Village Daily (D-1403)" frames the Notebook, evidence, the story
builder, the editor and page one. Screenshots headless, Light and Dusk, portrait and landscape (CTL-872).

Rules for the whole sprint (as sprints 9 to 16):
- **Brains never propose, vote, report or take leads.** Every existing sim-bots scenario plays exactly as before:
  the 30-day report and the world checks give the same numbers (say so in each engine PR). sim-bots worlds have no
  player in office, so the AI Chief starts projects directly as now.
- **No map changes, no placeholders.** The chief desk (Village Hall), the Fund board and Nora (she walks her day,
  Schedules.kt; the reporter finds her wherever she stands) are all there already.
- Government numbers extend the existing `GovernmentTunables`; the reporter's numbers go in **one** new nested group,
  `Tunables.news` (`NewsTunables`). `Tunables.CONSTRUCTOR_SLOTS_LEFT` is 5 and drops to 4 with CTL-941 only. Each
  engine ticket takes the next free save version (CTL-938: 45, CTL-941: 46, in build order) with its migration test.
- Every line of text ≤ 70 characters, English, sentence case. Words live in core:ui (as `NoticeTexts.kt`).
- Out of scope (later batches): fiesta budget, Treasurer and staff, recall votes, photo evidence (D-1203), scandal
  leads and hearings (D-1404), the reporter as a Jobs Board role with Public Service XP beyond what CTL-941 gives.

## CTL-938: The Chief's desk and council votes in the engine

Depends on CTL-934 (the Fund book) and CTL-936 (offices). D-1402; DECISIONS 2026-12-09 (CTL-938–940).

- **Rates.** `Rate` enum: `STALL_RENT` (Tunables' `stallRent`), `PLOT_RENT` (`plotRentPerSeason`), `SALES_TAX`
  (`salesTaxPercent`), `LAND_TAX` (`landTaxPermille`), `PERMITS` (the livestock permit and its renewal, the quarry
  pass; one rate for all permits). `GameState.rates: Map<Rate, Int>` = percent of the default, 100 each; the price
  used everywhere is the default × percent / 100 (rounded half up; percents and permilles too), then inflation as
  now. Each rate moves in `rateStepPercent` (10) steps within `rateMinPercent` 80 .. `rateMaxPercent` 120.
- **Proposals.** `Action.ProposeChange(change: Change)` by a **player Chief** at the chief desk in hall hours:
  `Change.Rate(rate, percent)` (the new percent from next season) or `Change.NextProject(project)` (an unbuilt
  project to start next, ahead of `projectOrder`). Refusals: `NotChief`, `NotHere`, `HallClosed`,
  `ProposalOpen` (one at a time), `OutOfRange` (outside 80..120 or not a 10 step, or unchanged), `NotAProject`
  (built, running or unknown). No clock or stamina. `GameState.proposal: Proposal?` = (id, change, by, day, votes:
  player id → yes/no).
- **Votes.** `Action.CouncilVote(proposalId, yes)` by a **player Councilor**, at any hour, anywhere (it comes as a
  message card): `NotCouncilor`, `NoSuchProposal`, `AlreadyVoted`. Humans only.
- **The night** (a `COUNCIL` NightStep after `ELECTION`): a proposal of today closes. Each **AI councilor** votes by
  the village's mood: on a project yes when tonight's prosperity ≥ `aiYesProsperity` (40); on a raise yes only while
  `villageFund` < `aiRaiseBelowFund` (₱5,000); on a cut yes only while it is ≥ that. A player Councilor who didn't
  vote abstains. Yes ≥ no passes (a tie passes: the Chief's casting vote). Result in `NightSummary.councilVote`
  (`CouncilResult`: change, yes, no, abstained, passed) and notice `COUNCIL_RESULT` from VILLAGE_HALL to every human.
  - A passed rate is stored as `pendingRates` and applied on the next season's first night (before CASH_FLOWS'
    rent); the Chief's reputation −1 per step raised, +1 per step lowered (`rateReputationPerStep` 1), applied when it
    passes; a failed one changes nothing.
  - A passed project becomes the next to start (it starts the night after the running one finishes, or tonight's
    TOWN_PROJECT step if none runs); a rejected project is skipped once in the AI order (`skippedOnce`).
- **The AI Chief with a player on the council.** When Rosa (or any AI) is Chief and a player holds a council seat,
  the AI Chief no longer starts the next project directly: it proposes it (`Change.NextProject`, by the AI Chief's id)
  the night the previous one finishes, and the council votes the next night as above; a rejection skips it once and
  the next unbuilt one is proposed. With no player on the council, it starts directly as now.
- `GovernmentTunables` adds `rateStepPercent` 10, `rateMinPercent` 80, `rateMaxPercent` 120, `aiYesProsperity` 40,
  `aiRaiseBelowFund` 5,000, `rateReputationPerStep` 1. `rateNow(rate)`, `rateNext(rate)`, `rateSeasonEstimate(rate)`
  (what it brings the Fund in a season at tonight's payers: stalls held, plots leased, last season's sales tax and
  land tax, permits bought last season) for the screens.
- Save 45: rates 100, nothing pending, no proposal, nothing skipped; `GovernmentTunables` new fields at defaults.

**Acceptance criteria**
- [ ] Tests: every ProposeChange and CouncilVote refusal; each rate's price at 80% and 120% (stall rent, plot rent,
  sales tax on a sale, land tax, both permits and the quarry pass); a rate applied only from next season's first
  night; reputation per step; AI councilors' three rules; abstain and the tie; a passed and a rejected project
  (skipped once); the AI Chief proposing when a player sits on the council and starting directly when none does; the
  notice; the migration.
- [ ] Bot report and every existing world check unchanged (state it in the PR).

## CTL-939: The Chief's desk on screen

Depends on CTL-937 (the chief desk's buttons) and CTL-938. D-1402's frames "The Chief's desk", "A rate", "The next
project".

- At the chief desk, a player Chief gets **Chief's desk** above Offices (others don't see it). The sheet: the Fund's
  balance on top, then a row each: **Next project** (the chosen one or "Rosa's order: Waiting shed"), **Stall rent**,
  **Plot rent**, **Sales tax**, **Land tax**, **Permits**, each "100% → 110% from Typhoon 1" when pending.
- **A rate** (a tap): now and next season as percent and pesos ("₱120 a night → ₱132"), "≈ ₱1,980 a season to the
  Fund · 15 pay it" (`rateSeasonEstimate`), **−10%** / **+10%** (Disabled past 80 / 120 with "At most ±20%"), the note
  "Villagers like lower rates; the Fund likes higher ones." and "Reputation −1 a step up, +1 a step down.";
  **Send to the council** → `ProposeChange`.
- **The next project** (a tap): the unbuilt projects with cost after inflation, size and what each opens, chips
  **Can pay now** / **All** (can pay: cost ≤ the Fund); **Send to the council**.
- While a proposal is open the sheet shows it ("Sent: Stall rent 110%. Votes close tonight.") and every Send is
  Disabled "One vote at a time". Refusals as Disabled reasons from the engine.
- The morning after the vote: the result toast "The council approved stall rent 110% (2–1). From Typhoon 1." /
  "The council turned down the market roof (1–2)."; the night summary of a rate's first night lists "New rates: stall
  rent 110%". `COUNCIL_RESULT` reaches Messages through `NoticeTexts.kt`.

**Acceptance criteria**
- [ ] VM tests: who sees the button, the rows, a rate's steps and limits, the estimate line, the project chips, the
  open-proposal state, the result toast.
- [ ] Screenshots: the desk, a rate, the next project, the open state; Light and Dusk, portrait and landscape.

## CTL-940: Council votes on screen

Depends on CTL-937 and CTL-938 (CTL-939 not needed; build either first). D-1402's frame "A council vote".

- A proposal opened today reaches each **player Councilor** as a message card in Messages' Village Hall thread
  (D-302): "Council vote. Chief Rosa proposes the market roof: ₱40,000 from the Fund. Votes close tonight; 1 of 3
  has voted." with **No** / **Yes** → `CouncilVote`; after voting the card says "You voted yes." Rate wording:
  "Chief Juan proposes stall rent 110% from next season."
- The phone's Messages tile badge and the HUD phone glow count an unvoted card as unread; Today in the village adds
  "Council vote today: the market roof" for a Councilor.
- The offices sheet (CTL-937) lists the open proposal and its votes so far for anyone.
- The result toast and notice as CTL-939's (shared code; whichever ticket lands second reuses it).

**Acceptance criteria**
- [ ] VM tests: the card's words for a project and a rate, the voted state, the badge, Today's line, the offices
  sheet's proposal row.
- [ ] Screenshots: the vote card before and after voting; Light and Dusk, portrait and landscape.

## CTL-941: The reporter in the engine (good-news stories)

Depends on CTL-932 (projects) and CTL-934 (the Fund book). D-1403; DECISIONS 2026-12-09 (CTL-941–943).

- **The job.** `Action.TakeReporterJob` while talking to Nora (`NotHere` when she isn't where the player is: the
  screen checks her place; the engine takes `villager = "nora"` and trusts `present`); `Player.reporter: Reporter?` =
  (credibility 0..10, starts `startCredibility` 5; leads; storyToday: day?). `QuitReporterJob`. Any role, a sub-role.
- **Leads.** `Lead(id, kind, subject, witness: villager id, day, expires, evidence: Set<Evidence>, done)`; `kind`:
  `PROJECT_STARTED`, `PROJECT_FINISHED`, `CONTEST_WINNER`, `RECORD_HARVEST` (a player harvested ≥
  `recordHarvestKg` 60 kg in a day), `WEDDING`, `TIP` (a villager's tip). The night (a `NEWS` NightStep after
  `COUNCIL`) writes each reporter a lead for each of tonight's events and, at `tipChancePercent` (15) from the news
  stream (world seed, day, player), one TIP about a random present villager's doing ("Lita's new recipe"). The
  witness is the event's villager (the project's: Rosa; a contest's organiser; a harvest's or wedding's: the nearest
  in Villagers' order who was there, else Pilar; a tip's: the villager). At most `maxLeads` 5 open (oldest dropped),
  each `leadDays` 7.
- **Evidence.** `Action.NoteEvidence(leadId, Evidence.WITNESS)` while talking to the lead's witness (once a lead);
  `Evidence.LEDGER` for project leads only, at the Fund board (the screen sends it from the line's entries). Refusals
  `NoSuchLead`, `WrongWitness`, `NotALedgerLead`, `AlreadyNoted`. No clock or stamina.
- **Filing.** `Action.FileStory(leadId, bold: Boolean)` while talking to Nora: `NoSuchLead`, `NotEnoughEvidence`
  (good news needs 1 piece; Nora refuses with no cost), `StoryToday` (one a day). Accepted: the lead is done, the
  story runs in tomorrow's paper (`GameState.stories`: the last 7 days, Story(day, leadKind, subject, by, page)).
  Page one if no other story runs tomorrow, else inside. Pay that night in CASH_FLOWS: `pageOnePesos` 600 or
  `insidePesos` 250, × (100 + `credibilityBonusPercent` 5 × credibility, at most +50) / 100, bold × 120 / 100,
  MoneyFlow.STORY_PAY (a faucet: the paper's ads), Public Service XP `storyXp` 15. A story that holds (all good-news
  stories with their evidence hold) +1 credibility; a bold story with only one piece is weak: −2 credibility (and
  still paid). Notice `STORY_RUNS` from a new `NoticeFrom.DAILY` (Nora) to the reporter.
- `NewsTunables`: `startCredibility` 5, `maxCredibility` 10, `recordHarvestKg` 60, `tipChancePercent` 15, `maxLeads` 5,
  `leadDays` 7, `pageOnePesos` 600, `insidePesos` 250, `credibilityBonusPercent` 5, `maxBonusPercent` 50,
  `boldPercent` 120, `boldWeakCredibility` −2, `storyXp` 15. Pesos inflated like every price.
- Save 46: nobody a reporter, no stories, news tunables at their defaults.

**Acceptance criteria**
- [ ] Tests: each lead kind from its event; the tip roll fixed for a seed; the 5-lead cap and 7-day expiry; every
  refusal; page one vs inside; the pay with credibility 0, 5, 10 and bold; credibility up and the bold weak penalty;
  one story a day; the notice; the migration.
- [ ] Bot report and every existing world check unchanged (state it in the PR).

## CTL-942: Reporter words (text)

Depends on CTL-941. core:ui, a `NewsTexts.kt` like `NoticeTexts.kt`.

- Nora's job pitch ("Got a nose for news? I pay for every story that runs.") and her answers: taken, quit, a story
  that runs ("One witness, and it checks out. Page one tomorrow."), inside ("Good. It runs inside tomorrow."), not
  enough ("Not enough yet. Bring one more piece."), one a day ("One story a day. Come back tomorrow.").
- A lead's notebook line per kind ("Record harvest at Juan's · easy", "The road repair starts · easy"), a witness's
  line when noted (one per kind, in the villager's voice where `VillagerLines` has one, else generic), and a headline
  and two-line body per kind for the paper, facts-only and bold ("Road repair begins" / "ROAD AT LAST!"), with
  {name}, {project}, {kg}, {villager} templates; the byline "By {reporter}".
- The `STORY_RUNS` notice and the `NoticeFrom.DAILY` title ("Village Daily", initial "D").

**Acceptance criteria**
- [ ] Tests: every kind has a notebook line, a witness line, both headlines and a body; every line ≤ 70 characters
  after filling the longest names; no template left unfilled.

## CTL-943: The reporter on screen

Depends on CTL-941 and CTL-942. D-1403's frames (Notebook, evidence, story builder, editor, page one).

- **Nora's talk box** adds **Work** (no reporter job) → the pitch with **Take the job** / **Not now**; a reporter's
  box adds **Story** → the story builder: the open leads with evidence checks, **Facts only** / **Bold headline**
  ("Pays 20% more; a weak story costs credibility."), **Send to Nora** → `FileStory`; her answer shows in the box,
  refusals as Disabled reasons.
- **Evidence in the world:** the witness's talk box shows **Note it** for an open lead naming them → `NoteEvidence`,
  toast "Evidence: a witness (1 of 1 for a good-news story)."; the Fund board's entries list (CTL-935) shows **Note
  it** on a project lead's line for a reporter.
- **The phone:** a **Notebook** app tile (the home's next free cell; only for a reporter, else muted "Coming soon"
  as before): Open / Published tabs, each lead's line, days left, evidence chips, credibility "Credibility 6 / 10".
- **The Village Daily** opens with the day's story: headline, byline, body; a second story inside under it. The
  phone's Village Daily tile shows NEW on a story morning (as now).
- The night summary's STORY_PAY line reads "Story pay"; the morning card's first line "Your story is on page one."

**Acceptance criteria**
- [ ] VM tests: Work and Story in Nora's box, Note it only for the right witness or ledger line, the builder's
  states, the Notebook tabs, the paper with one and two stories, the summary and morning lines.
- [ ] Screenshots: Nora's pitch, the story builder, Note it, the Notebook, page one; Light and Dusk, portrait and
  landscape.
