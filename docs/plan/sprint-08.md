# Sprint 8: the economy fixes from sprint 7, mining on screen, the rest of M2 (M2)

Part A (written 2026-12-03 by the PO in claude.ai) settles what sprint 7 left with the PO and puts mining on screen
from the design track's D-1102 to D-1104 (done). Part B, the rest of the M2 screens (animals, jobs and skills, bank
and cooperative, the phone apps, storms, settings), is written from D-1704's screen check once it's done; the daily
PO check-in adds it here.

The decisions behind part A are in [DECISIONS.md](DECISIONS.md) (2026-12-03) and copied in
[economy-round-2.md](economy-round-2.md) and [fishing-mining.md](fishing-mining.md). Status lives in
[../STATUS.md](../STATUS.md). Tickets may be built by the cloud dev workflow (`dev-ticket.yml`, Linux, no iOS, no
Figma, no pack files): a ticket that needs one of those says how to stop.

Order: 801 · 802 · 803 (engine, any order) → 807 (after 801) → 804 → 805 → 806. Part B: see below.

## CTL-801: Feed corn is richer: 1 kg of corn feeds like 1.4 kg of feed (E4)

PO decision (PR #175's Finding 1): corn's price floor (middle ₱27.50) stays above the butcher's feed (₱21.25 after
its 15% discount), so no butcher ever buys a farmer's corn and "Inputs from players" can't move. Corn is the richer
feed, so it counts for more.

- `cornFeedKgPerKg` (new, in the livestock group): **1.4**. Feeding from corn uses 1 kg of corn per 1.4 kg of feed
  needed (rounded up to the gram). The butcher brain compares corn's price ÷ 1.4 with feed's price (at its discount)
  in every corn decision (buy wholesale, fill a board order, offer and sign a contract).
- Nothing else changes: feed ₱25, the 15% discount and corn's ₱55 base stay.

**Acceptance criteria**
- [ ] Engine tests: feeding 2.8 kg of need takes 2 kg of corn; with corn and feed both held, the cheaper per fed kg
      goes first.
- [ ] `server-4` and `server-8`: "Inputs from players" before/after, and the butchers' share of it (it was 0).

**PO note (2026-12-04, PR #186):** at 1.4 the price test passes for buy orders and board fills (₱27.50 × 1.03 fee
= ₱28.33 < ₱21.25 × 1.4 = ₱29.75), but the butchers' share of Inputs from players stayed 0% in server-4 and server-8.
The second criterion asks for the numbers, not a target, so CTL-801 is done once they are reported; finding why the
chain doesn't run is CTL-807. Note: buying corn *wholesale* still loses at 1.4 (the ask, ₱27.50 × 1.12 ≈ ₱30.80,
over 1.4 is ₱22.00 > ₱21.25), and that is fine: the point is corn from farmers.

## CTL-802: Roles even per full day; the fisher re-solved (F1)

PO decision (PR #178): at `fishKgPercent` 400 the fisher matches the others per active hour but earns
₱3,000–4,500 a day from about 4 hours of casting, so No runaway reads 7.8–9.2× and its week 1 is ₱3,008. Per active
hour flatters a role with few active hours. A careful bot plays its whole day, so the fair comparison is per day.

- "Roles even" compares each careful core role's **operating income per day** (median of seeds, from season 2)
  with the median role, ±20% as now. "Jobs vs business" (Design Review M2) keeps its per-active-hour measure.
- Back-solve `fishKgPercent` so the fisher lands inside Roles even per day; propose it in the PR. Then the
  fisher's Early targets use the farmer's bands and lose `pendingPo`.
- Report No runaway before/after.

**Acceptance criteria**
- [ ] `checks.json` and the report say "per day"; a unit test on a hand-made two-role run.
- [ ] `solo` and `server-4`: Roles even, No runaway and the fisher's Early targets reported with the solved value.

## CTL-803: Every mined good has a buyer (F2)

PO decision (PR #180): clay, silver ore, quartz and amethyst have prices but no buyer, so they sell nowhere.

- `hardwareBuys` adds **clay** (bricks and pottery). `junkshopBuys` adds **silver ore, quartz and amethyst** at
  **60%** of the wholesale formula (`junkshopPricePercent`, new) until the jeweler opens (a later ticket moves gems
  and silver to the jeweler at the full price).
- The miner brain sells them like the other ores.

**Acceptance criteria**
- [ ] Engine tests: each of the four sells at its buyer and price; nothing mined is left without a buyer (a test
      over the catalog's mined items).

## CTL-804: Mining on screen, part 1: the quarry (D-1102)

Figma page "Quarry (D-1102)"; notes in `design-11.md` under "D-1102 result". Without the Figma tools, build from the
notes and the tokens; the PR's screenshots are what Nhick compares.

- The Quarry road project's state on the map; the trip (jeep ₱25 or walk) from the village; the quarry pass at the
  Village Hall (or where D-1102 puts it); the open quarry's rock nodes (break with the pickaxe, the context button and
  D-603's targeting), the carry chip and the mine cart to quarry storage, collecting it later or paying delivery.
- The backpack goes on sale at the Hardware Store at **₱800** (+10 kg carry; inside the doc's ₱300–2,000 band).

**Acceptance criteria**
- [ ] ViewModel tests: a swing sends the engine's action and shows the yield; over the carry limit offers the cart;
      no pass shows why.
- [ ] Desktop screenshots in the PR (placeholders for art not in the atlas are fine).
      Screenshots rule (PO, 2026-12-04): render headless with Compose's `ImageComposeScene` (or
      `runComposeUiTest` + `captureToImage`) in a desktop test, no display needed; save the PNGs under
      `docs/screenshots/CTL-<n>/` and link them in the PR. Only ever without the atlas (pack art never goes in git):
      the cloud runner has none; on the Mac, upload to the PR instead of committing. If rendering fails on the runner,
      still commit the screenshot test (skipped on the runner, with the reason) so the push gets reviewed, and say
      why in the PR; the review then accepts the screenshots as deferred to Nhick's device pass (CTL-608).

## CTL-805: Mining on screen, part 2: the cave and cave-ins (D-1103, M12)

Figma page "Cave (D-1103)"; notes in `design-11.md` under "D-1103 result".

- A cave floor drawn from the engine's floor (rocks, the ladder once found, the elevator every 5 floors), the
  floor's band and "rocks left", stamina per swing by depth, closed on typhoon days.
- The cave-in warning: dust and a creak, then the prompt **Step back / Shore up / Keep swinging** with the clock
  waiting (no other action until answered); injured: carried out with the injury card. Danger Real / Mild / Off in
  the world settings (offline default Mild).

**Acceptance criteria**
- [ ] ViewModel tests: the warning blocks walking and other actions until answered; Mild never shows an injury.
- [ ] Desktop screenshots of a floor, the warning prompt and the injury card.
      Screenshots rule (PO, 2026-12-04): render headless with Compose's `ImageComposeScene` (or
      `runComposeUiTest` + `captureToImage`) in a desktop test, no display needed; save the PNGs under
      `docs/screenshots/CTL-<n>/` and link them in the PR. Only ever without the atlas (pack art never goes in git):
      the cloud runner has none; on the Mac, upload to the PR instead of committing. If rendering fails on the runner,
      still commit the screenshot test (skipped on the runner, with the reason) so the push gets reviewed, and say
      why in the PR; the review then accepts the screenshots as deferred to Nhick's device pass (CTL-608).

## CTL-806: Using what you mine: smelting, selling, donating (D-1104)

Figma page "Using ore (D-1104)"; notes in `design-11.md` under "D-1104 result".

- Ramon the blacksmith's counter: smelting overnight (4 ore + 1 coal, ₱30), collecting bars the next day.
- Selling at the Hardware Store and the junkshop (CTL-803's buyers and prices); selling stone and gravel to the
  Village Fund and donating them (the plaque and reputation, as D-1104 shows).
- The jeweler's screens wait for the jeweler ticket; leave them out.

**Acceptance criteria**
- [ ] ViewModel tests: an order left overnight comes back as bars; a sale to the fund refused when the fund can't pay
      shows why.
- [ ] Desktop screenshots in the PR.
      Screenshots rule (PO, 2026-12-04): render headless with Compose's `ImageComposeScene` (or
      `runComposeUiTest` + `captureToImage`) in a desktop test, no display needed; save the PNGs under
      `docs/screenshots/CTL-<n>/` and link them in the PR. Only ever without the atlas (pack art never goes in git):
      the cloud runner has none; on the Mac, upload to the PR instead of committing. If rendering fails on the runner,
      still commit the screenshot test (skipped on the runner, with the reason) so the push gets reviewed, and say
      why in the PR; the review then accepts the screenshots as deferred to Nhick's device pass (CTL-608).

## CTL-807: Why butchers still buy no farmers' corn (E4 diagnosis, CTL-801 follow-up)

PO decision (2026-12-04, PR #186's question): after CTL-801 corn beats feed on the board, yet butchers bought 0% of
their inputs from players in server-4 and server-8 (at `cornFeedPermille` 4,000 a butcher reaches 6%). Find the
broken link before changing any number. Engine and brains only; Linux-buildable.

- Trace the chain in `server-4` and `server-8` (3 seeds × 3 years, `--findings --daily`) and report, per season:
  1. butchers' corn buy orders posted and their kg; corn contracts offered by butchers;
  2. farmers' corn planted, harvested and held, and the corn sell orders they post;
  3. orders and contracts filled (kg, price), and the butchers' corn fed vs feed fed;
  4. the butchers' feed stock (kg, days of need) when they would post: a large stock bought ahead may leave no
     need for corn.
- If the break is a brain rule that works against CTL-801's intent (for example: feed is bought ahead before the corn
  checks run; farmers never plant corn because the plot-day test ignores buy orders and contracts; a butcher's order
  sized to zero), fix it in core:ai with the smallest change and a unit test. Change no tunable, price or doc rule;
  if one is needed, propose it in the PR's "Questions for PO" and stop there.

**Acceptance criteria**
- [ ] The findings table (links 1–4) in the PR, before and after any fix.
- [ ] If a brain fix lands: a unit test for it, and "Inputs from players" with the butchers' share in `server-4` and
      `server-8`, before and after. The 40% aim stays; this ticket need not reach it.

# Part B, batch 1 (written 2026-12-05 by the PO check-in)

From D-1704's screen check (`design-17.md`, "D-1704 result": Animals, Jobs + Skills and Bank done; the phone,
storms, settings and desktop pages follow in batch 2). Build from the notes there: they list where the Figma frames
and the engine differ, and the ticket builds the engine's version. All Linux-buildable; placeholder art (coloured
boxes, sprites by name) where the atlas has none, as in CTL-804.

Order: 808 → 809 (animals) · 810 → 811 (jobs, skills) · 812 (bank), the three lines in any order.

## CTL-808: Animals on screen, part 1: the cooperative's animal counter, the coop and the pen (D-203)

Figma page "Animals (D-203)" (61:2); D-1704's "Animals (D-203): edits" 1, 2 and 4.

- Carmen's counter (`COOP_ANIMALS`, today bait only, CTL-707) gets tabs **Animals · Feed · Bait**: the livestock
  permit (₱2,500 once, then ₱250 renewal each season: `BuyPermit`), chicks (₱120) and piglets (₱1,000, Livestock 2)
  with the room left ("Coop 5 of 8", "Pen 1 of 2": `BuyAnimal`), feed by the kg at ₱25 (the butcher's 15% off shown:
  `BuyFeed`), and the corn line "1 kg of corn feeds like 1.4 kg of feed". Prices after inflation, from the engine.
  Refusals show the engine's reason (no permit, no room, Livestock too low, not enough cash).
- Only a butcher keeps animals: for other roles the Animals tab says "Butchers keep animals" and lists nothing.
- The butcher's coop and pen on the village map: map objects `use: coop` and `use: pen` beside the butcher's lot,
  added by a new `docs/design/tools/gen_animals.py` (like `gen_ore.py`; placeholder sprites by name). In reach, the
  context button says **Feed all** (`FeedAnimals`; 15 min, 5 stamina; or the refusal: Nothing to feed, Not enough
  feed with the grams) and a tap opens the sheet: each animal with its age, fed days (7 for a hen to lay, 21 for a
  pig), hearts (`Animal.happiness`), "Coop needs 0.8 kg a day" (0.2 kg a hen, 2 kg a pig), feed held.
- No Collect button: the coop row says "Eggs come in overnight"; the morning card's first line names the eggs laid.

**Acceptance criteria**
- [ ] ViewModel tests: buying a chick with no permit shows the permit refusal; a non-butcher sees "Butchers keep
      animals"; Feed all sends `FeedAnimals` and shows the feed left; a full coop refuses with the room.
- [ ] Map test: `village-v1.tmj` has one `coop` and one `pen` object and stays parseable (`desktopTest`).
- [ ] Desktop screenshots: the counter's three tabs and the coop sheet.
      Screenshots rule (PO, 2026-12-04): render headless with Compose's `ImageComposeScene` (or
      `runComposeUiTest` + `captureToImage`) in a desktop test, no display needed; save the PNGs under
      `docs/screenshots/CTL-<n>/` and link them in the PR. Only ever without the atlas (pack art never goes in git).
      If rendering fails on the runner, commit the test skipped with the reason; the review then accepts the
      screenshots as deferred to Nhick's device pass (CTL-608).

## CTL-809: Animals on screen, part 2: butchering, the live sale, swine fever (D-203)

Figma page "Animals (D-203)"; D-1704's edits 3. Depends on 808.

- In the pen sheet, a grown animal's row offers **Butcher** (32 kg of pork for a pig; 30 min, 10 stamina:
  `Butcher(animalId)`) and **Sell live** (half the meat's wholesale price, 5 min, 1 stamina: `SellAnimal`), with the
  engine's yield and price shown before the tap; a growing one says "Ready in N fed days" (`StillGrowing`).
- The swine fever card while that event runs for the player (`salesBlocked`): "Keep feeding: it still grows" and
  "Not until <the event's last day + 1>"; pork rows in the stall and the wholesale sheets show the same line. No vet
  or vaccination line (not in the engine).
- The night summary's livestock lines (eggs laid, an animal that went hungry) if they aren't shown yet.

**Acceptance criteria**
- [ ] ViewModel tests: butchering adds pork to the bag and spends the time; a growing pig shows the fed days left;
      swine fever disables the pork sale with the date.
- [ ] Desktop screenshots: the pen sheet with a grown pig, the swine fever card.
      Screenshots rule (PO, 2026-12-04): render headless with Compose's `ImageComposeScene` (or
      `runComposeUiTest` + `captureToImage`) in a desktop test, no display needed; save the PNGs under
      `docs/screenshots/CTL-<n>/` and link them in the PR. Only ever without the atlas (pack art never goes in git).
      If rendering fails on the runner, commit the test skipped with the reason; the review then accepts the
      screenshots as deferred to Nhick's device pass (CTL-608).

## CTL-810: The jobs board and a shift (D-204)

Figma page "Jobs + Skills (D-204)" (69:2): Jobs Board, Shift in progress, Shift done, both shifts done, landscape;
D-1704's "Jobs + Skills (D-204): edits" 1, 3 and 4.

- A map object `use: jobs` (the jobs board on the plaza beside the Village Hall door; add it with a script in
  `docs/design/tools/`, placeholder sprite). The sheet: the clock, stamina, Labor level, the worker's +15%, "shift N
  of 2"; one row per job with its place and start times (porter, construction helper, delivery rider, corner store
  helper), the next start time and the engine's pay at the player's level and the wage index (`Tunables.shiftPay`),
  stamina (`shiftCost`, 10% less from Labor 2).
- Choosing a job: "Wait N min, then work" sends `Wait(n)` then `WorkShift(job)`; at a start time it is "Work".
  Refusals: past the last start ("Next: 05:00 tomorrow"), 2 shifts done (the "both shifts done today" frame), too
  tired, too late (must end by 02:00).
- The shift plays as a short working card (the clock runs to the end: Compose state only, no per-frame StateFlow),
  then the shift-done card: "+₱322 tonight" (pay comes with the night), stamina spent, Labor XP, and a level-up line
  when it happens (Labor 2: "Shifts now cost 10% less stamina"; Labor 4: "Foreman rate: ₱400 a shift").

**Acceptance criteria**
- [ ] ViewModel tests: a choice before a start time sends `Wait` then `WorkShift`; the third shift of a day shows the
      limit; the done card's pay equals `shiftPay` for the level and index; the night summary shows it as salary.
- [ ] Desktop screenshots: the board, the done card with a level-up, both shifts done.
      Screenshots rule (PO, 2026-12-04): render headless with Compose's `ImageComposeScene` (or
      `runComposeUiTest` + `captureToImage`) in a desktop test, no display needed; save the PNGs under
      `docs/screenshots/CTL-<n>/` and link them in the PR. Only ever without the atlas (pack art never goes in git).
      If rendering fails on the runner, commit the test skipped with the reason; the review then accepts the
      screenshots as deferred to Nhick's device pass (CTL-608).

## CTL-811: The skills panel (D-204)

Figma page "Jobs + Skills (D-204)": Skills, Skills · landscape; D-1704's edits 2 and 5. Depends on 810 only for the
shared level-up wording.

- Opened from the bag sheet's new **Skills** tab (the bag button already opens the bag, CTL-606). Eleven rows: level,
  XP to the next level (`Balance.XP_FOR_LEVEL`), the role's core skill marked ("core skill Labor gets +25% XP"),
  "not started" at 0 XP, "Got: …" for unlocks reached and "Next Lv N: …" for the next one.
- The unlock lines come from the engine's numbers, one place in `core:ui` that reads Tunables and the catalog:
  Farming (crops by `farmingLevel`), Livestock (piglets at `pigletLivestockLevel`), Business (wholesale discount at
  `haggleBusinessLevel`, the haggle counter's chance), Fishing (the river, traps, deep sea levels), Mining (the
  levels Mining uses), Labor (stamina at `laborStaminaLevel`, foreman at `foremanLaborLevel`). Skills with nothing
  that gives XP yet (Trades, Tech, Public Service, Health, Cooking) show no "Next" line.
- Tap a row for the detail: what gives its XP (from `xpPerAction`: "Side-job shift: 47 XP, +25% as your core skill")
  and every unlock.

**Acceptance criteria**
- [ ] Unit test: every unlock line's level equals the Tunables or catalog value it names (change a Tunable in the test,
      the line follows).
- [ ] ViewModel test: a worker's Labor row is marked core; a skill at 0 XP says "not started".
- [ ] Desktop screenshots: the panel (portrait and landscape) and one detail.
      Screenshots rule (PO, 2026-12-04): render headless with Compose's `ImageComposeScene` (or
      `runComposeUiTest` + `captureToImage`) in a desktop test, no display needed; save the PNGs under
      `docs/screenshots/CTL-<n>/` and link them in the PR. Only ever without the atlas (pack art never goes in git).
      If rendering fails on the runner, commit the test skipped with the reason; the review then accepts the
      screenshots as deferred to Nhick's device pass (CTL-608).

## CTL-812: The cooperative's bank counter, and the credit score comes back (D-205)

Figma page "Bank (D-205)" (72:2): Cooperative · deposit (portrait, landscape), Cooperative · loan; D-1704's
"Bank (D-205): matches". The phone's Bank app waits for the phone ticket (D-202).

- Engine (core:sim), PO decision 2026-12-05: **a loan paid off with no payment missed raises the credit score by 1**
  (up to `Balance.MAX_CREDIT_SCORE`, 10). `Loan` gets `missedAny: Boolean = false` (set by a short payment); the last
  payment of a loan with `missedAny == false` adds `Tunables.loanRepaidCreditBonus` (new, default 1). Save version
  bump with a migration only if the codec needs one (a defaulted field may not). Brains unchanged.
- The clerk at the `clerk-bank` spawn (`COOP_BANK`), open 08:00–17:00 (the button says Closed and the
  hours otherwise). Tabs **Save · Withdraw · Loan**. Save and Withdraw: cash and savings, the amount with a stepper and
  ₱500 / ₱1,500 / All chips, "After" lines, the warning "Tonight's rent and loan payment come from cash: keep at least
  ₱N in your wallet" (the loan's payment + tonight's rent), "10 min · no stamina" (`Deposit`, `Withdraw`).
- Loan: ₱1,000 / ₱2,500 / ₱5,000 chips up to the limit (`loanLimit`, halved below credit 7: "Limit (credit 9 / 10)"),
  "Each night, for 28 nights ₱188", in total and the interest (`loanDailyPayment`), the payments text from the frame,
  Borrow (`TakeLoan`); with a loan running, its progress ("9 of 28 paid · left ₱3,572") instead of the chips.
- The morning card's line after a missed payment: "Missed the ₱188 loan payment: it was added to your debt. Credit
  score 9."

**Acceptance criteria**
- [ ] Engine tests: a loan repaid with no miss raises the score by 1 (and not past 10); one with a miss doesn't; old
      saves load.
- [ ] ViewModel tests: a deposit over the cash is refused with the amounts; a second loan shows the running one; the
      closed counter shows the hours.
- [ ] Desktop screenshots: Save, Loan, a running loan.
      Screenshots rule (PO, 2026-12-04): render headless with Compose's `ImageComposeScene` (or
      `runComposeUiTest` + `captureToImage`) in a desktop test, no display needed; save the PNGs under
      `docs/screenshots/CTL-<n>/` and link them in the PR. Only ever without the atlas (pack art never goes in git).
      If rendering fails on the runner, commit the test skipped with the reason; the review then accepts the
      screenshots as deferred to Nhick's device pass (CTL-608).

## CTL-813: Storms on screen: weather FX, the storm icon, the landfall card (D-206)

Figma page "Weather + Nights (D-206)" (75:2): HUD · typhoon day, Morning after the typhoon, Night summary · storm
warning, Weather FX set; D-1704's "Weather + Nights (D-206): edits". Depends on nothing.

- Engine (core:sim), PO decision 2026-12-05: **a super typhoon also stops outdoor animals for a day.** In
  `NightStep.PRODUCTION`, `lay` is false for `TYPHOON` and `SUPER_TYPHOON`. Brains unchanged; sim-bots' checks
  re-run in CI (report what moves in the PR).
- Weather FX (core:render or feature:world, drawn above the actors, below the HUD; whole art px, no smoothing; in
  Compose state, never per frame in a StateFlow): rainy day `FX/Rain light` tiled over the view; storm day `FX/Rain
  heavy` + `FX/Wind` tiled, a few `FX/Leaf` and `FX/Splash` at seeded spots (from the day, not `kotlin.random`),
  `FX/Puddle` with `FX/Ripple` on open ground; typhoon and super typhoon days a dark tint (the Dusk token for the
  world tint, or the frame's tint if a token exists). Outdoor maps only (a map property `indoor` or the existing
  interior maps list); none in the cave. Missing sprites draw nothing.
- HUD: `WeatherIcon.Storm` ("Storm") on a storm day of any strength, drawn in code like Rain, in the storm colour.
- The landfall card (before the morning card, the first step or a tap puts it away; one per landfall), from
  `NightSummary.landfall` and the morning's state: title "The storm is here" / "The typhoon is here" / "The super
  typhoon is here"; "Your field": each crop still in the field with its plot count and "yield −N%"
  (`cropLossPercent`), or "Nothing was in the field"; "Animals": "Hens won't lay tonight" (typhoon and super
  typhoon), "Your animals are unhappy" when the storm lowers happiness, nothing for players without animals;
  "Village": storm "Fewer shoppers today", typhoon "The wholesale market has 30% fewer vegetables today", super
  typhoon "The market and the stalls are closed today". One button: OK.
- The night summary's storm warning adds the advice line: "Harvest ripe crops, or pick early (half grown or more)
  for 60% of the yield." (numbers from `Tunables`, not typed).

**Acceptance criteria**
- [ ] Engine test: no eggs on a super typhoon night; eggs on a storm night; old saves load.
- [ ] ViewModel tests: the landfall card's lines for each strength, with and without crops and animals; the HUD
      shows Storm on a storm day; the card shows once.
- [ ] A render test: the FX layer picks rain light on a rainy day, heavy + wind on a typhoon day, nothing indoors.
- [ ] Desktop screenshots: the landfall card (typhoon), the typhoon-day HUD with FX (placeholder boxes without the
      atlas are fine), the night summary with a warning.
      Screenshots rule (PO, 2026-12-04): render headless with Compose's `ImageComposeScene` (or
      `runComposeUiTest` + `captureToImage`) in a desktop test, no display needed; save the PNGs under
      `docs/screenshots/CTL-<n>/` and link them in the PR. Only ever without the atlas (pack art never goes in git).
      If rendering fails on the runner, commit the test skipped with the reason; the review then accepts the
      screenshots as deferred to Nhick's device pass (CTL-608).

