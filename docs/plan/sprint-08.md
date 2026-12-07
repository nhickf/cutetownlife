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


# Part B, batch 2 (written 2026-12-05 by the PO check-in)

From D-1704's checks of Settings (D-207), the Phone (D-202) and the Desktop pause menu (D-802) (`design-17.md`,
"D-1704 result"). Device settings are kept in a small JSON file beside the save slots (`core:saves`, okio; no new
dependency, DECISIONS 2026-12-05). Sound waits for audio (D-1703), cloud backup and vibration wait (DECISIONS
2026-12-05). Calendar (D-301), Board + Messages (D-302), and the rest of D-801 to D-805 follow in batch 3.

Order: 814 (pause menu) → 815 (settings shell, Display) → 816 (Saves tab) · 817 (cave danger) · 818 (high contrast),
any order after 815; 819 → 820 (phone), any time.

Every ticket with a screen: headless screenshots under `docs/screenshots/CTL-<n>/` (`ImageComposeScene` in a desktop
test, never with atlas art); if rendering fails on the runner, commit the test skipped with the reason and the review
accepts them as deferred to Nhick's device pass (CTL-608).

## CTL-814: The pause menu (D-802)

Figma page "Desktop (D-802)" (146:2), the pause menu and Controls frames; `design-08.md`, "D-802 result". Depends on nothing.

- Replaces "Esc saves and quits". Esc (desktop), the system Back button (Android) and a long press on the HUD clock
  (all platforms) open the menu; Esc again, or Resume, closes it. A sheet or prompt that is open closes first (Esc
  keeps closing sheets as now). The haggle and cave-in prompts can't be paused out of (the menu doesn't open while
  one waits).
- The world dims (`#2B221C` at 60%, or the nearest token) under a centred `PixelPanel`: **Paused**; Resume (focused
  first), Settings (opens CTL-815's settings; until it merges, disabled with "coming soon"), Controls, Save and quit
  (saves through `GameRepository.save`, then the title), Quit to desktop (desktop only; saves first), and the last
  autosave line "Saved Year 1, Dry 14, 06:40" (the slot card's time).
- Offline the game clock only moves with actions, so pausing needs no engine change; walking input is ignored while
  the menu is open.
- **Controls** (from the menu, or F1 anywhere on desktop): the key list from D-802, two columns, Keyboard and Mouse,
  only what the game does today (WASD or arrows move, E act, 1-5 tools, B bag, Tab phone, Esc menu or close, F1 this
  list; click acts in reach). "Rebinding comes later." Esc or Back goes back.

**Acceptance criteria**
- [ ] ViewModel tests: Esc with a sheet open closes the sheet; with none it opens the menu; Esc again resumes; Save and
      quit saves once and navigates to the title; the menu doesn't open during a haggle or cave-in prompt.
- [ ] Screenshots: the menu over the village (desktop 640 x 360 art px, phone 180 x 400), the Controls list.

## CTL-815: Settings, part 1: the settings screen, Display, and the desktop window (D-207)

Figma page "Settings (D-207)" (77:2): Settings · Display, Desktop · Settings (UI scale), HUD · left-handed;
`design-02.md`, "D-207 result"; D-1704's "Settings (D-207): edits". Depends on 814 for the pause menu's entry.

- **Store:** `SettingsStore` in `core:saves` (okio, `settings.json` under `SaveLocation`, atomic write like the slots;
  a missing or unreadable file gives the defaults, never throws) and `SettingsRepository` in `core:data` (a
  `StateFlow<DeviceSettings>`, `update { }`). `DeviceSettings` (core:model): `largeText` (Boolean), `leftHanded`,
  `highContrast` (stored now, used by CTL-818), `uiScale` (desktop: AUTO, X2, X3, X4), `fullscreen` (desktop).
- **Screen:** a new `feature/settings` (Settings key, `SettingsViewModel`, `SettingsRoute`), opened from the title's
  Settings button (enabled now) and the pause menu. Tabs: Display and Saves (Saves is CTL-816's; until then the tab
  is hidden). Sound is **not shown** until audio exists (D-1703).
- **Display:** Text and buttons Normal / Large (Large = 3 dp per art px on phones and tablets, `PixelScale(3)`; the
  first value stays Normal: following the phone's font size is left to the device pass); Left-handed Off / On (swaps
  the joystick's half and the context button's corner; hotbar and phone button stay); High-contrast HUD Off / On
  (stored; CTL-818 draws it; until then the row is hidden); Language "English · only one"; the version line from
  the generated app version. **No Vibration row** (nothing vibrates yet).
- **Desktop:** Settings opens as the right side panel (220 art px). Window: UI scale Auto / x2 / x3 / x4 (Auto =
  `PixelScale.desktop`, max(2, floor(window height / 270)); options above what the window height fits are hidden),
  Fullscreen Off / On (the Compose window's placement). The key list as in CTL-814, "Rebinding comes later."
- Toggles are two-option segmented chips (a `SegmentedChoice` component in core:designsystem, in the catalog).
- `App()` reads the settings: `CuteTownTheme` gets the chosen scale; the world screen takes `leftHanded`.

**Acceptance criteria**
- [ ] `SettingsStore` tests (FakeFileSystem): round trip, missing file → defaults, corrupt file → defaults.
- [ ] ViewModel tests: each toggle updates the repository; the desktop scale list hides what doesn't fit 720 px.
- [ ] Screenshots: Settings · Display (phone), the desktop side panel, the HUD left-handed.

## CTL-816: Settings, part 2: export and import a save (D-207 Saves)

Figma frame "Settings · Saves" (77:283), without its Cloud backup block (DECISIONS 2026-12-05). Depends on 815.

- The Saves tab: "Save files": "Export a save to move it to another device or the desktop app; import puts it in an
  empty slot." Buttons **Export** and **Import**; under them "Importing never replaces a save without asking."
- Export: pick a filled slot (the slot cards, D-201 style) → `SaveStore.exportSlot` → a platform save dialog
  (`expect`/`actual` `SaveFileExporter`: desktop `FileDialog`/`JFileChooser`, Android `ACTION_CREATE_DOCUMENT`, iOS
  `UIDocumentPickerViewController` for export). File name `cutetownlife-<village>-<slot>.ctlsave`.
- Import: a platform open dialog → pick an empty slot (filled slots ask first with `ConfirmDialog`: "Replace <village>,
  Year 1 Dry 14?") → `SaveStore.importSlot`. A file that doesn't decode shows "That file isn't a Cute Town Life save"
  and changes nothing.
- Only iOS's picker can't be tested on the runner: write it, compile it in CI's iOS job when Nhick runs it, and say
  so in the PR.

**Acceptance criteria**
- [ ] ViewModel tests with a fake exporter: export of a filled slot, import into an empty slot, replace asks first,
      a bad file changes nothing.
- [ ] Screenshots: the Saves tab, the slot picker for import.

## CTL-817: The cave danger setting (M12, D-1103)

D-1704's "Settings (D-207): edits" 2; `fishing-mining.md` (danger Real / Mild / Off, offline default Mild). Depends on
815.

- Engine: `SetCaveDanger(danger: MiningDanger)` (core:sim), no clock or stamina, sets `tunables.mining.danger`.
  Refused (`DangerLocked`) while any player is inside the cave. Offline any human player may set it (a solo world has
  one); servers later make it the host's. No save version change (the field is already saved).
- Screen: a third settings tab **World**, shown only when opened from a running game (the pause menu): "Cave danger"
  Real / Mild / Off with one line each: Real "A cave-in can hurt you: you're carried out and lose part of the trip's
  finds"; Mild "Cave-ins only scare you"; Off "No cave-ins". Under it: "This world only. Saved with the world." The
  cave sheet's danger line (CTL-805) reads the same value.
- Brains: unchanged (they read the tunable).

**Acceptance criteria**
- [ ] Engine tests: the setting changes `caveInBasisPoints` (0 with Off); refused while in the cave; a save round trip
      keeps it.
- [ ] ViewModel test: the World tab shows only in a running game and sends the action.
- [ ] Screenshot: Settings · World.

## CTL-818: The high-contrast HUD (D-207)

Figma frame "HUD · high contrast (Dusk, rain)" (77:1334); `design-02.md`: "High contrast = a third mode of the Color
collection". Depends on 815.

- `docs/design/tokens.json`: a third mode **High contrast** next to Light and Dusk: panels `cream/100`, borders and
  text `wood/900`, status colours `leaf/700`, `gauge/rust`, `berry/800`; every other token as in Light. Regenerate
  `CtlColors` (build time, as now); `TokensTest` covers the third mode. (A tokens change is a design file the build
  reads, so CI runs; it touches no pinned version.)
- `CuteTownTheme(mode)` gets the mode: High contrast when `DeviceSettings.highContrast` is on, whatever the time of
  day; the world's own tint (day, dusk, typhoon) is unchanged. The Settings row from CTL-815 shows now.
- The design-system catalog window shows the third mode.

**Acceptance criteria**
- [ ] `TokensTest` passes with three modes; a theme test: high contrast wins over Dusk.
- [ ] Screenshots: the HUD in rain at dusk, normal and high contrast; a sheet (the bag) in high contrast.

## CTL-819: The phone, part 1: home and the Village Daily (D-202)

Figma page "Phone (D-202)" (55:2): Phone · home, Phone · Village Daily (portrait and landscape); D-1704's "Phone
(D-202): edits". Depends on nothing.

- The phone button (and Tab on desktop) opens the phone sheet (`AdaptiveSheet`) instead of the "coming soon" toast.
  Home: "Rainy 9 · Year 1 · 6:10", six app tiles: **Village Daily**, Market board, Bank, Map, Messages, Village Guide.
  Only Village Daily opens in this ticket; Map is CTL-820; the others toast "Coming soon" with the tile drawn muted.
  "Today": each announced storm (`stormWarnings`: "Storm warning · level N" from its strength, "Lands on <date>.
  Harvest before then."), and the running economy event's news line. The NEW badge on Village Daily and a glow on the
  phone button while today's paper is unread (unread state in Compose/ViewModel state, reset each morning; not saved).
- Village Daily (Back to home): "<date> · Year N · morning edition"; **Weather tomorrow** from `GameState.forecast`
  (icon and one line: rain "Rain all day · crops get watered for free", clear "Clear"); storm warnings as on home;
  **Market today** vs yesterday: each crop the wholesale market sells, today's middle price and the change since
  yesterday. The engine keeps no yesterday's prices: add `GameState.yesterdayMiddles: Map<ItemId, Int>` written in
  the night before prices move (save version 13, older saves start empty and show no change); **News**: the night's
  `EventNews` and festival days from the calendar. No "Outlook" line and no player news (new business, record
  harvest) yet: the engine has neither.
- Landscape: the sheet as the right side panel (frames "… · landscape").

**Acceptance criteria**
- [ ] Engine test: yesterday's middles are recorded each night; a version 12 save loads.
- [ ] ViewModel tests: the tiles that open and those that toast; the storm and weather lines from the state; the
      NEW badge clears when the paper is opened and returns the next morning.
- [ ] Screenshots: phone home, Village Daily, both portrait, Village Daily landscape.

## CTL-820: The phone, part 2: the Map (D-202)

Figma frame "Phone · Map" (55:1675) and its landscape frame. Depends on 819.

- The Map app: the village map drawn small from `village-v1.tmj` (the renderer at one art px per tile pixel ÷ 4, or a
  flat colour per tile layer when that is cheaper; placeholder art is fine), labels from the map's `places`, a "You"
  marker at the player's tile. Tap (or click) a label: "<Place> · open 6:00 to 18:00" from the engine's hours for that
  place (closed places "Closed now · opens 06:00"), and "N min walk" from the A* path length (`findPath`) at the
  walking pace the world screen uses. "Stalls open now" for the plaza from the engine's stalls. Places with no hours
  (your farm, the river) show only the walk.
- "Tap a place for its hours." (No pinch zoom yet.)

**Acceptance criteria**
- [ ] ViewModel tests: hours and the walk for the market, a closed place, a place without hours.
- [ ] Screenshots: the Map (portrait and landscape) with the market selected.

# Part B, batch 3 (written 2026-12-06 by the PO check-in)

From D-1704's last checks (`design-17.md`, "D-1704 result": Calendar D-301, Board + Messages D-302, and D-801,
D-803 to D-805). The biggest gap they found: **the marketplace board and supply contracts have no screen at all**
(the engine has had `PostOrder`, `FillOrder`, `CancelOrder` and the contract actions since sprints 4–5, and the AI
neighbors use them every day), so a human can't trade with a neighbor. This batch builds it, the calendar (with the
engine's festivals and paydays brought in line with the design doc), the phone's Bank and Market apps, and house
upgrade 2. Furniture and Decorate (D-805), the controller (D-803, needs a gamepad library pin: Nhick) and Messages
(needs NPC threads in the engine) follow in batch 4.

Order: 821 → 822 (calendar); 823 → 824 → 826 (board, then contracts); 825 after 819 and 823; 827 after 819; 828 any
time. Every new number nests in a Tunables group (`Tunables.CONSTRUCTOR_SLOTS_LEFT`, CTL-812). Save versions: each
ticket that changes the save takes **the next version** at merge time (819 takes 13), with a migration test.

Every ticket with a screen: headless screenshots under `docs/screenshots/CTL-<n>/` (`ImageComposeScene` in a desktop
test, never with atlas art); if rendering fails on the runner, commit the test skipped with the reason and the review
accepts them as deferred to Nhick's device pass (CTL-608).

## CTL-821: The calendar in the engine: the doc's festivals and paydays

Design doc "Season length, festivals and NPC life (decided)" and the stall demand row ("payday ×1.3, festival ×1.7,
storm ×0.8, capped at 2.0×"). Depends on nothing. Engine only (core:model, core:sim).

- Today `Tunables.festivalDays` = 14 and 28 in every season, and day 28 is also a payday, which the doc forbids. The
  doc's calendar, two festivals a season, never on a payday:

  | Season | Market fair | Town festival |
  |---|---|---|
  | Dry | Summer Fruit Fair, day 10 | Village Fiesta, day 22 |
  | Rainy | Planting Festival, day 3 | Rainy Day Bazaar, day 18 |
  | Typhoon | Rice Harvest Thanksgiving, day 6 | Neighbors' Day, day 20 |
  | Cool | Harvest Fair, day 12 | Christmas Festival, day 25 |

- core:model: `Festival(season, day, name)` and `Calendar.festivals` (the table), `Calendar.paydays` = 15 and 28,
  `Calendar.festivalOn(date)`, `Calendar.isPayday(date)`. Pure data, no rules.
- core:sim: the festival boom (`EconomyEventKind.FESTIVAL_BOOM`, announced the day before as now) comes from
  `Calendar.festivals` instead of `Tunables.festivalDays` (remove the field; nested numbers only from here on).
  Each festival keeps today's single boost (`festivalBoostPercent`); per-festival goods, contests and prizes come
  with the festival tickets later. `EventNews` names the festival ("Planting Festival tomorrow").
- **Paydays:** `demandMultiplierPercent()` adds `Tunables.calendar.paydayDemandPercent` (130) on days 15 and 28,
  multiplied with the others and capped by `maxDemandMultiplierPercent` as now. A new nested group
  `CalendarTunables(paydayDemandPercent = 130)`.
- Save: the next version; older saves drop `festivalDays` (the calendar is code, not save data).
- Brains: unchanged. Run `:tools:sim-bots:run` and the world scenarios on the branch and put the checks table in the
  PR; if a check that passed on develop now fails, say which and by how much (the PO writes the balance ticket; don't
  re-solve numbers here).

**Acceptance criteria**
- [ ] Tests: each season's two festival days boom and no other day does; no festival falls on 15 or 28; a payday's
      multiplier is 130, a payday storm's 130 × 80 / 100 = 104, a capped day stays at the cap; the news names the
      festival; an older save loads without `festivalDays`.
- [ ] The PR carries the sim-bots checks table before and after.

## CTL-822: The Calendar app on the phone (D-301)

Figma page "Calendar (D-301)"; `design-03.md` "D-301 result"; D-1704's "Calendar (D-301): edits". Depends on 821 and
819 (the phone).

- The phone home gets the **Calendar** tile (second, after Village Daily; the grid becomes 3 × 3 with the six
  tiles of CTL-819 plus Calendar; two empty cells). Its badge counts today's entries.
- Season grid: `<` Rainy · Year 1 `>` (page through this season and the next three; not into the past), Mo–Su header
  (every season starts on a Monday, `GameDate.weekday`), 4 rows of 7 cells, day number and up to two 7 × 7 markers:
  `Mark/Festival`, `Mark/Payday`, `Mark/Storm` (our art, already in the atlas). Past days shaded, today a 2 px
  `selected/border`, the selected day `selected/fill`. Legend under the grid.
- Day detail (tap a day): "Rainy 11 · Thu · in 2 days", then one row per entry: a festival (name and "more shoppers
  at the stalls"), a payday ("Payday · more shoppers at the stalls"), a storm warning from `stormWarnings` ("Typhoon ·
  level 3 · harvest before it lands"), **land tax** on the season's last night ("Land tax tonight · ₱N", the
  engine's amount for the player now), and the player's own: a board order's or contract's last day, the loan's last
  payment. A line under it: "Next payday: Rainy 15 · in 4 days".
- **No birthdays and no school days**: the engine has no villagers' birthdays or school yet (DECISIONS 2026-12-06);
  `Mark/Birthday` and `Mark/School` stay unused until those tickets.
- Landscape: grid left, day detail right.

**Acceptance criteria**
- [ ] ViewModel tests: markers for a season (two festivals, two paydays, a storm), the land tax entry on day 28, the
      badge count, paging limits.
- [ ] Screenshots: the Calendar portrait with a day selected, landscape, the phone home with the Calendar tile.

## CTL-823: The marketplace board, part 1: Orders and Mine (D-302)

Figma page "Board + Messages (D-302)": Market board · Orders, · Mine; `design-03.md` "D-302 result"; design doc "Town
marketplace board". Depends on nothing (the engine is built: `Board.kt`).

- **Where:** the board stands in the Village Hall (the doc: "at the Village Hall, and on the phone once the town has
  internet"). Add a map object `use: board` on the hall's west wall in `village-hall.tmj` (through its generator in
  `docs/design/tools/`, as `gen_ore.py` did for the fund; placeholder sprite `board/notice`, drawn as a box until
  art exists). Open any time the hall is open; no clock cost to look.
- **Sheet** (`AdaptiveSheet`), tabs **Orders · Mine** (Post is CTL-824, Contracts CTL-826; hidden until then):
  - Orders: chips All / Selling / Buying; a card per open order of another player (good icon and name, "Sells 20 kg
    tomato" or "Wants 10 kg cabbage", who, "2 days left", price per unit, and the wholesale quote beside it: "market
    buys at ₱N" / "market sells at ₱N"). One action per card: on a sell order **Buy** with a stepper up to what is left
    and what cash covers ("Buy 5 kg · ₱N"); on a buy order **Sell** up to what is left and what the bag holds
    ("Sell 3 kg · ₱N"). Sends `FillOrder(orderId, quantity)`; refusals toast the engine's reason.
  - Mine: the player's own open orders (what's left, held goods or held money, last day) with **Take down** →
    `CancelOrder` (ConfirmDialog: "The 3% fee isn't refunded.").
  - Empty states: "No orders right now. Neighbors post in the morning."
- The night summary already shows board sales (`PLAYER_TO_PLAYER`, `BOARD_PURCHASES`); check the lines read "Board
  sales" / "Board purchases".

**Acceptance criteria**
- [ ] ViewModel tests: the list filters; Buy is capped by what's left and cash, Sell by the bag; FillOrder is sent
      with the stepper's amount; Take down asks then sends CancelOrder; a neighbor's order shows after the
      neighbors' morning.
- [ ] Screenshots: Orders (portrait, landscape), Mine.

## CTL-824: The marketplace board, part 2: post an order (D-302)

Figma frame "Market board · post an order"; D-1704 "Board + Messages: edits" 1. Depends on 823.

- The **Post** tab: I sell / I want; the good (bag goods with amount and quality for I sell; every good the market
  trades for I want); amount (stepper; I sell up to the bag, I want up to what cash covers at the price); price per
  unit (stepper, starts at the wholesale midpoint, kept inside the engine's band:
  `boardMinPricePercent`..`boardMaxPricePercent` of the midpoint, the line "allowed ₱12 to ₱48"); days 1 / 3 / 7;
  the result line ("Earns ₱N if all of it sells" / "Holds ₱N until filled") and the fee ("3% fee · ₱8 to the Village
  Fund"). **Post · fee 8** → `PostOrder`. Goods (or money) leave the bag (wallet) at once; "Unsold goods come back
  to your bag when the order comes down."
- Refusals from the engine toast (price out of band, not enough cash for the fee).

**Acceptance criteria**
- [ ] ViewModel tests: the price starts at the midpoint and stops at the band's ends; the fee is `boardFee`; the
      amount is capped; PostOrder carries side, good, quantity, price and days.
- [ ] Screenshots: Post (I sell, I want).

## CTL-825: The phone's Market board app: prices and a 7-day chart (D-302)

Figma frames "Market board · Prices" and the good's chart; D-1704 "Board + Messages: edits" 2. Depends on 819 and 823.

- Engine: CTL-819's yesterday's middles become a **7-day history** (`GameState.middleHistory: Map<ItemId,
  List<Int>>`, today's last, at most 7, written at night; yesterday's middle = the history's second-to-last). Save:
  the next version; older saves start from yesterday's middle only.
- The phone tile **Market board** opens: **Prices** (each good the wholesale market trades: today's middle, a 7-bar
  chart, today's bar green up / red down, the rest `inset/border`, the change); tap a good for its large chart.
  "Tomorrow's prices · Business 4" shows locked (nothing unlocks it yet). **Orders**: the board's orders read-only
  (CTL-823's cards without buttons), with "Post and fill orders at the Village Hall board" (no internet in the
  village yet, design doc).

**Acceptance criteria**
- [ ] Engine tests: the history keeps 7 days, oldest dropped; an older save loads.
- [ ] ViewModel tests: up / down colours, the locked forecast, read-only orders.
- [ ] Screenshots: Prices, a good's chart.

## CTL-826: Supply contracts at the board

No Figma frame (DECISIONS 2026-12-06: planned from the design doc's contracts, CTL-511/513, and CTL-823's cards).
Depends on 824.

- The board sheet's **Contracts** tab: open offers (good, kg a night, price, nights, starts on, who; open or "to you")
  with **Sign** (all of it) or **Sign part** (a stepper from `contractMinPartKg` (2) to the offer, the rest stays
  open), each showing "fee ₱N (3%)" and the penalty line "A short delivery pays 20% of what's missing." →
  `AcceptContract(id, kgPerDay)`.
- **Offer a contract** (button on the tab): I buy (a vendor or butcher needing goods) or I deliver; good, kg a night,
  price (the board's band), nights 7..28, starts in (days), to anyone (open) → `OfferContract`.
- Mine: the player's contracts (signed and offered): delivered so far, nights left, tonight's delivery and whether
  the bag holds it ("Tonight: 6 kg tomato · you have 4"); **Cancel** before the first delivery → `CancelContract`.
  At most `maxContractsPerPlayer` (3): the button says so when full.
- The night summary's contract lines (deliveries, penalties) read "Contract: delivered 6 kg tomato · ₱N" and
  "Contract: short 2 kg · penalty ₱N".

**Acceptance criteria**
- [ ] ViewModel tests: Sign part leaves the rest open; Cancel only before the first delivery; the slot limit; the
      offer form's bands.
- [ ] Screenshots: Contracts (open offers), Offer a contract, Mine with a contract.

## CTL-827: The phone's Bank app (D-205)

Figma frame "Phone · Bank" (Bank (D-205), 72:2); `design-02.md` "D-205 result". Depends on 819.

- The **Bank** tile opens a read-only page: cash and savings; "Interest: 2% of the lowest savings this season, paid on
  <season> 28" and the amount so far (the engine's `lowestSavings` × the rate, as `Cooperative.kt` pays it); the loan (amount, nightly payment, a
  bar of nights paid, what's left) or "No loan"; credit score N/10; debt (red when above 0). Deposit / Withdraw are
  disabled with "At the cooperative counter, 08:00 to 17:00 (10 min, no stamina)".
- The morning after a missed payment: the red card from the frame (how much, the debt, the new credit score; "Your
  next income pays the debt first").

**Acceptance criteria**
- [ ] ViewModel tests: with and without a loan, debt red, the missed-payment card on the morning after.
- [ ] Screenshots: Bank with a loan, the missed-payment card.

## CTL-828: House upgrade 2 (D-804)

Figma page "House ladder (D-804)"; `design-08.md` "D-804 result". Depends on nothing.

- Engine: `Upgrade.HOUSE_UPGRADE_2`, refused (`NeedsHouseUpgrade1`) without upgrade 1; price and effect in a nested
  group `HouseTunables(upgrade2Price = 80_000, upgrade2Stamina = 10)` (starting values, D-804); +10 more max stamina
  (`maxStamina`), the property value (land tax) counts it. `Player.houseUpgrade2`; save: the next version.
- Built overnight as upgrade 1 is: the next morning's card adds "The builders finished overnight. Your house is
  bigger now." (for both upgrades).
- World: the village's house object uses `upgraded_sprite_2` (`house/player-3`) and the door `upgraded_door_x_2` (68)
  and `upgraded_map_2` (`house-3`) after upgrade 2 (the map file and sprite exist; gen scripts set the properties).
- Hardware Store's House tab: upgrade 1 **Owned** once bought; upgrade 2 with its effects and **Buy · ₱80,000** and
  "N days of income", or Disabled "Needs upgrade 1"; the mansion row "Later".
- Brains: unchanged (their wish list stops at upgrade 1).

**Acceptance criteria**
- [ ] Engine tests: refused without upgrade 1; max stamina 120 with both; land tax counts it; a save round trip.
- [ ] ViewModel test: the House tab's three rows in each state; the morning line.
- [ ] Screenshots: the House tab (upgrade 1 owned), house-3 inside (placeholder art).

## Balance, from the Simulation run of 2026-12-05 (run 47562647463, develop at CTL-819)

Written by the PO check-in on 2026-12-06. These two go **before** CTL-821 (top of the queue): the playtest needs the
balance checks passing, and both readings are the same in every 560-day scenario, so they are not seed noise.

## CTL-829: Bad luck: find why a storm now costs ~68 good days

The check "Bad luck hurts, doesn't ruin" (`bad_luck`, band ≤ 2.0 good days, ≤ 3.0 for a super typhoon, back within
7 days) reads **storms 68.0 good days, super 57.1, 6 not back in 7 days** in `solo` (server-4 69.3 / 42.5, server-8
70.7 / 36.2, la-nina 75.1 / 53.7; clock-skew, 112 days, reads 4.0 / 2.4). It read 9.0 → 17.1 in CTL-408 (2026-11-29).
A loss of two months of income from one storm is either a measuring fault or a rule that ruins players; the doc
says storms hurt but never ruin.

- Find the cause first: run `solo` and `server-4` (all seeds) with `--daily`, and bisect the measure across the
  changes since CTL-408 (CTL-802's per-day measure, CTL-807, CTL-813's super typhoon stopping animals, the fisher,
  mining). Say in the PR which change moved it and by how much, per role.
- If it is the measure (e.g. a "good day" baseline taken per active hour after CTL-802, a window that runs into the
  next season, upkeep or land tax counted as harm against DECISIONS 2026-11-29 #80), fix the measure in `Checks.kt`
  with a unit test on a hand-made run. Don't change the band.
- If it is a rule (crops, animals or stalls lost for longer than the storm table says), fix the rule to match the
  design doc's storm table; a number the doc doesn't give is back-solved with `--solve <tunable> --for "bad_luck"`
  and proposed in the PR (a new number gets a DECISIONS row from the PO).
- No other check may get worse by more than 10% (report Roles even, No runaway, Early targets before/after).

**Acceptance criteria**
- [ ] The PR names the cause, with the bisect table (change → solo storms / super good days).
- [ ] `solo`, `server-4`, `server-8`: Bad luck within its band, or the PR shows what is left and why (a PO question).
- [ ] A unit test pins the measure on a hand-made storm (one role, known loss).

## CTL-830: Roles even: lift the butcher and the worker

"Roles even" (±20% of the median role's operating income a day, careful bots, from season 2) reads **39% off** in
`solo`: butcher ₱925/d, worker ₱1,126/d, fisher ₱1,515/d (the median), vendor ₱1,812/d, farmer ₱1,937/d. The same
shape holds in server-4 (45%), server-8 (46%) and solo-8y (38%). Band at the median ₱1,515: ₱1,212–1,818.

- Raise the two low roles; don't touch the band and don't lower the farmer first (players should want every role).
- Worker: back-solve `shiftRate` (now 280; search 280..420) so the worker lands inside the band; `foremanRate` (400)
  moves by the same percentage, rounded to ₱5. Jobs vs business (advisory, 10% now) is reported before/after.
- Butcher: read `--findings` first (idle stall, feed held, eggs and meat unsold, the stall-pays rule). Fix a brain
  rule if one works against the butcher's own income (as CTL-807 did); then, only if still below the band,
  back-solve one number in this order: `livestock.coopCapacity` (8; 8..16), else `livestock.butcherFeedDiscountPercent`
  (15; 15..40). Keep butcher week 1 ≥ −₱100 and days 8–14 ≥ −₱10 (Early targets).
- If the median moves so the farmer ends above +20%, report it; trimming the farmer is a PO question in the PR, not
  part of this ticket.
- Every changed number: the design doc gets it from the PO; the PR lists old → new.

**Acceptance criteria**
- [ ] `solo`, `server-4`, `server-8`: worker and butcher within ±20% of the median role a day (median of 5 seeds).
- [ ] No runaway, Early targets, Money supply and Bad luck reported before/after; none worse by more than 10%.
- [ ] Tests: `TunablesTest` pins the new defaults; a brain-rule fix gets its own unit test.

**PO decision (2026-12-06, PR #220 Q1–Q3):** keep `livestock.penCapacity` 4 with `xpPerAction.FEED` 5 and `BUTCHER` 40
(the coop and the discount can't reach the band). Scale the worker's bands with the rates (×1.34): `checks.json` WORKER
week 1 [469, 670], days 24–30 [938, 1206]; `ShiftStackerTest` side-job targets week 1 ₱603–871, days 24–30 ₱938–1,273.
Allowed exceptions to AC 2: solo Bad luck (a measurement effect, fixed by CTL-831), the worker's week 1 (out of band
before and after), the butcher's days 24–30 above band in server-4 / server-8, Income in every event (lowest).

## Balance, batch 2 (written 2026-12-06 by the PO check-in, from Simulation run 47583348630, develop at CTL-829)

The PO decided PR #220's Q1–Q3 (CTL-830 goes on with pen 4 and the worker's bands ×1.34) and PR #219's Q1–Q2 (the
Bad luck measure). These four go after CTL-830 and before CTL-822, in this order. Each reports Roles even, No runaway,
Early targets and Bad luck before/after; none may get worse by more than 10% unless the PR asks the PO.

## CTL-831: Bad luck reads the storm's harm, not lumpy income (measure)

CTL-829 (PR #219) moved the check onto operating income before scheduled upkeep: storms now read **5.5 good days**
in `solo` (super 3.3, 4 not back in 7 days), against ≤ 2.0 / ≤ 3.0. PR #219 showed why: the check takes each seed's
*single worst* storm window against a 14-day median, and in `solo` the worst *calm* window reads as much as the worst
storm (farmer 7.0 calm vs 6.3 storm); the median storm window reads 0–0.4. Batch earners (the butcher) have a median
day ≤ ₱0 and are skipped, or, at 4 pigs (CTL-830), read a gap between batches as storm loss (PR #220 Q3).
PO decision (DECISIONS 2026-12-06): the check measures the storm's harm in excess of the actor's ordinary swings.

- In `Checks.kt`, per actor: compute the loss (good days, as now) for every storm window and for every calm window of
  the same length (no landfall in it or the 7 days before); the actor's storm loss = **p90 of its storm windows minus
  p90 of its calm windows**, floored at 0. The check reads the median over actors and seeds of that, per storm kind
  (normal, super). "Not back within 7 d" counts actors whose excess stays above 0 on day 7.
- **Good day** for every actor: the mean operating income a day over the 28 days before the window (was the 14-day
  median). An actor whose 28-day mean is ≤ ₱0 is skipped and counted in the detail ("n skipped").
- Move "Income in every event" onto the same operating income before upkeep (`stormWindowIncome`; PR #219's follow-up).
- Don't change the bands. If storms still read above 2.0 after this, the PR shows per role which storm table row does
  it (crops lost, hens, stall days) and asks the PO; don't change a rule in this ticket.

**Acceptance criteria**
- [ ] `ChecksTest`: a hand-made farmer whose calm windows lose 1.0 good day at p90 and storm windows 2.5 reads 1.5;
  a hand-made butcher (pork every 22 days) with no storm reads 0, and a storm that kills a ready pig reads > 0.
- [ ] `solo`, `server-4`, `server-8` (5 seeds): before/after table for Bad luck (storms, super, not back) per role, and
  Income in every event (lowest).
- [ ] The note in `checks.json` describes the new measure.

## CTL-832: Focused XP: the farmer and the fisher back in 110–130 a day

The run reads Focused XP (core XP a day, days 1–28) **farmer 223, fisher 148** against 110–130; the vendor (121), the
worker (119) and the butcher (129; 122 after CTL-830) are in. Skill pace reads L8 on day **146** (band 150–185), which
the farmer's fast XP likely pulls early.

- Farmer: back-solve one number for PLANT, WATER and HARVEST together (now 15 each; keep them equal) with
  `--solve xpPerAction.PLANT --for "focused_xp: farmer"` style runs (move all three) so the farmer reads ~120.
- Fisher: back-solve `xpPerAction.CATCH` (13) so the fisher reads ~120; CAST stays 1.
- Report Skill pace (L5 day, L8 day, farmer wet XP %) before/after; L5 must stay inside 25–35. If L8 is still below 150,
  say so (a PO question), don't move other XP.
- XP numbers are in the design doc's XP table: list old → new in the PR; the PO updates the doc.

**Acceptance criteria**
- [ ] `solo`, `server-4`: farmer and fisher Focused XP inside 110–130 (median of 5 seeds); the other roles unchanged.
- [ ] Skill pace L5 inside 25–35; L8 reported.
- [ ] `TunablesTest` pins the new XP; the skills panel's tests (`SkillLines`) updated where they print the numbers.

## CTL-833: The butcher holds its eggs for pork days (brain)

PR #220 (CTL-830) found the butcher sells eggs wholesale at about ₱3.75 each, below a hen's ₱4.25 of feed a day,
because its stall doesn't pay for eggs alone (`butcherStallPays`). Eggs keep 14 days.

- `core:ai`: a butcher keeps eggs (no wholesale sale) while they have ≥ 3 days of shelf left and a pork day (a pig
  ready to butcher) is within their shelf days; on a day it shows pork at its stall it lists the held eggs too (oldest
  first, up to the display room). Eggs with < 3 days left go as now (buy orders, contracts, wholesale).
- `butcherStallPays` counts the held eggs it would show with the pork.
- No tunable changes. A unit test for the rule (held, then shown on the pork day; old eggs still sold).

**Acceptance criteria**
- [ ] `ButcherBrainTest` (or the existing butcher tests) covers keep / show / sell-old.
- [ ] `solo`, `server-4`: butcher ₱/day before/after (expect about +₱25), eggs spoiled per season (must not rise by
  more than 10% of eggs laid).

**PO decision (2026-12-06, PR #223 Q1–Q2):** the butcher holds eggs only once it has butchered its first animal
(`Player.tally`'s animals butchered ≥ 1); before that its eggs go as before the ticket, so its first two weeks (Early
targets, days 8–14 ≥ −₱10) are what they were. The missing +₱25 a day is the finding: no egg price or display
change chases it (Roles even passes). Rewrap the `eggsHeldForPork` KDoc to 120 columns.
- [ ] `solo`, `server-4`: Butcher days 8–14 back at or above −₱10 (before/after in the PR); ₱/day and eggs spoiled
  reported again.

## CTL-834: The fisher's own Early targets

The fisher's Early targets were copied from the farmer's (week 1 ₱300–500, days 24–30 ₱1,800–2,500) and print
"Fisher pending PO". The fisher starts with its rod, license and bangka and earns from day 1 (week 1 ≈ ₱1,000–1,100);
days 24–30 swing ₱1,000–2,600 by seed (median ≈ ₱1,340). PO decision (DECISIONS 2026-12-06): the fisher gets bands
of its own, tied to Roles even rather than to the farmer's start.

- `checks.json` FISHER: week 1 **[700, 1200]**, days 24–30 **[1200, 1800]** (±20% of the long-run median role a day,
  ₱1,515). Remove the "Fisher pending PO" line and its `pendingPo` handling for the fisher.
- No tunable changes. If the fisher's days 24–30 median stays below ₱1,200, report it; don't tune in this ticket.

**Acceptance criteria**
- [ ] `ChecksTest` (or `ChecksJsonTest`) reads the new FISHER bands; the report no longer prints "pending PO".
- [ ] `solo`, `server-4`: the fisher's Early targets before/after.

## CTL-835: The farmer's wet-season XP: rain waters, so rain pays half the watering XP (balance)

Simulation 47597012571 (after CTL-832) reads Skill pace "farmer wet XP" **68% (solo), 58% (server-4), 57%
(village-only)** against the doc's ≥ 80% of Dry; it was 57–68% in every run since 2026-12-05 and CTL-832 (a ratio) can't
move it. Likely cause: `Farm.kt` sets `wateredToday = weather == Weather.RAIN`, so on rain days the farmer gets no
WATER XP, a third of its farming XP. The doc already says automated work pays 50% of the XP of the actions it replaces.

PO decision (DECISIONS 2026-12-06): rain is the village's sprinkler. At night, each growing plot the rain watered pays
its owner 50% of `xpPerAction.WATER` (4 XP at today's 8; whole XP, rounded down per night's total), as Farming XP
through the normal XP path (core-role +25% applies; the anti-grind counter doesn't count it). No other number changes.

- First confirm the cause: print the careful farmer's Farming XP by action (PLANT, WATER, HARVEST, rain) for Dry,
  Rainy and Typhoon, seeds 1–5, `solo`, before the change; put the table in the PR.
- If WATER isn't the gap (the ratio stays below 75% with the rain XP), say what is and ask the PO; don't tune other XP.
- The night summary's XP line counts the rain XP (no new UI).

**Acceptance criteria**
- [ ] `core:sim` test: a rain night pays 50% of WATER XP per rain-watered growing plot; a clear night pays nothing extra.
- [ ] `solo`, `server-4`: farmer wet XP ≥ 80%; Focused XP (days 1–28) and Skill pace L5 / L8 still in band (before/after).

## CTL-836: The vendor's days 24–30 below its Early target (balance)

Simulation 47597012571 reads the vendor's days 24–30 at **₱1,586 (solo), ₱1,447 (server-4)** and **₱893
(vendor-only)** against the doc's ₱2,000–2,800, while its week 1 is above band (₱932 against ₱400–700). The vendor
peaks early and falls back, so a vendor's first season feels like a slide. Bands stay as they are (never lower a target
to pass).

- Diagnose first: the careful vendor's day-by-day income, units sold, regulars, display room and the buyer waves, days
  1–35 (`--daily`, seeds 1–5, `solo` and the vendor-only scenario); say what limits days 24–30 (stock it can buy, display
  room, demand share, prices).
- Then the smallest fix in the vendor's brain (`core:ai`) if the brain leaves money on the table (e.g. stall
  upgrades it can afford, crops it under-buys). A tunable change only if the brain is already right; then name the
  tunable, back-solve it, and keep Roles even within ±20%.
- Report every role's Early targets and Roles even before/after; none may get worse by more than 10%.

**Acceptance criteria**
- [ ] The diagnosis table in the PR.
- [ ] `solo`, `server-4`: vendor days 24–30 ≥ ₱2,000 (median of 5 seeds), or the PR names why it can't and asks the PO.
- [ ] A unit test for any brain rule added.

## CTL-837: Bad luck: actors not back within 7 days of a storm (balance)

After CTL-831's measure, storms read 0.1–0.3 good days (pass) but "not back in 7 d" is **2 (solo), 3 (server-4)**
against 0, and the farmer alone reads 3.9–4.4 good days a storm (vendor 1.7–2.2). The farmer is the role a storm hits by
design; the doc's answer is the early harvest on a warning and insurance.

- Diagnose: for each actor not back, its role, the storm, what it lost (crops flattened, hens, stall days) and whether
  the brain picked early (`FarmerBrain`'s `earlyHarvestMinGrowthPercent`) on the warning.
- Smallest fix in the brains first (pick early more often when the loss beats the early-harvest penalty; replant the
  day after); no change to storm damage numbers unless the brain is right, and then ask the PO in the PR.

**Acceptance criteria**
- [ ] Diagnosis in the PR.
- [ ] `solo`, `server-4`: "not back in 7 d" 0 (median of seeds), the farmer's storms ≤ 2.0 good days; other checks no
  more than 10% worse.

**PO decision (2026-12-06, PR #232 Q1–Q2, claude.ai check-in).** The diagnosis shows CTL-831's calm-window measure reads
the season and the vendor's stock buys as storm harm; a measure should read what it claims.
- **Q1 measure: the storms-off twin.** `bad_luck` reads each storm against the same seed played with no storm
  (`Findings.stormCosts`, moved into `Checks.kt`): per careful actor, the 7 days from each landfall less the same days
  in the twin, in the twin's good days (its 28-day mean before; ≤ ₱0 skipped). Storms and super: median over actors and
  seeds of each role, every role ≤ 2.0 / ≤ 3.0. **Back within a week:** the 7th day's mean shortfall against the twin
  ≤ **0.33** good day per role (median of seeds); "not back" counts roles above it, must be 0. Every world run plays
  the twin (run time doubles; accepted). Sweeps and `--solve` may skip the twin when `bad_luck` isn't the target. CTL-831's
  calm-window reading moves to the check's detail, report only.
- **Q2 the farmer's super typhoon: the early-pick floor drops on a super typhoon warning.** New tunable
  `superEarlyHarvestMinGrowthPercent` **25** (one Int slot; `earlyHarvestMinGrowthPercent` 50 stays for every other
  storm; yield stays 60%, losses unchanged). `Farm.kt`'s early harvest uses it when the announced storm is a super
  typhoon; `FarmerBrain` picks every plot at or above it on that warning; the night summary's `stormAdvice` and the
  field's Pick early / Too early follow the engine. Older saves take 25 (no migration beyond the default). If the
  farmer's super still reads > 3.0 in either scenario at 25, report it; insurance is the next lever (a later ticket),
  not a lower floor.
- **Acceptance (replaces AC 2):** `solo`, `server-4`: `bad_luck` on the twin passes (storms ≤ 2.0, super ≤ 3.0 every
  role, not back 0); other checks no more than 10% worse; `FarmTest` pins the super floor (24% refused, 25% picked on a
  super warning, 49% refused on a typhoon warning); a ChecksTest pins the twin measure and the 0.33 day-7 rule.

## CTL-838: Mining pays too much: miners above the 60–90% band (balance)

Simulation 47611968711 (after CTL-833) reads **Mining pays 113% (miner-farmer: mining ₱908/h, roles ₱792/h) and 164%
(miner-worker: ₱2,187/h, roles ₱1,299/h)** against the band 60–90% (`checks.json` `mining_pay`, Design Review F2). The
careful miner-worker reads ₱6,894 a day (Roles even 316% off), the miner-farmer ₱4,243 (160% off), and No runaway
4.5× / 6.2×. CTL-704 back-solved `mining.mineKgPercent` 2,350 to 81% before CTL-803 gave clay, silver ore, quartz and
amethyst buyers and CTL-804 put the backpack on sale; the extra buyers pushed it out.

- Diagnose first: the careful miners' mining income by buyer (fund, Hardware Store, junkshop, smelting) and by good,
  per trip and per hour, before/after; say which buyer carries the excess.
- Fix: back-solve `mining.mineKgPercent` (`--solve mining.mineKgPercent --for "mining_pay" --in 600..2350`, both
  scenarios) to put **both** miner scenarios inside 60–90%, aiming at 75%. If one value can't hold both (the carry cap
  makes income non-linear), take the value that puts miner-worker at ≤ 90% and report miner-farmer; don't change the
  fund's or the junkshop's prices in this ticket (ask the PO in the PR if the diagnosis says a buyer is the problem).
- Update the KDoc on `mineKgPercent`, CLAUDE.md's "(2,350, back-solved, CTL-704)" and `docs/plan/fishing-mining.md`
  with the new value.

**Acceptance criteria**
- [ ] The diagnosis table in the PR.
- [ ] `miner-farmer` and `miner-worker`: Mining pays inside 60–90% (median of 5 seeds), or the PR says why not.
- [ ] Heeding warnings is safe and Ignoring warnings costs little still pass; Roles even in the non-mining scenarios
  unchanged.
- [ ] Tests that pin the old value updated; `:tools:sim-bots:test` and `desktopTest` green.

## CTL-839: The miner-worker: deep floors pay far more an hour than the rest (balance)

PR #226 Q1, decided by the PO (DECISIONS 2026-12-06). Simulation 47622490187 (after CTL-835, `mineKgPercent` 1,564):
**miner-worker Mining pays 145% (₱1,833/h vs roles ₱1,300/h), its worker ₱5,762 a day (Roles even 247% off), No
runaway 4.3×**; miner-farmer Mining pays 75% (pass) but No runaway 3.1×. CTL-838's diagnosis: silver bars and iron ore
from floors 11–20 are 67% of the miner-worker's gross (48% of the miner-farmer's); the worker reaches them more often.
A worker mines only when a trip beats its shift (`Miner.ratherMine`), so its mining per hour is ≥ ~105% of the median
by construction whenever it mines: Mining pays can't read 60–90% for it, whatever the drop multiplier.

Decision: (1) the measure: `mining_pay` reads careful miners whose core role is **not** WORKER (the band says what a
side activity pays beside a business); the worker-miner's reading prints in the check's detail only. (2) the real harm,
a miner earning 3–4× everyone, is fixed at its source: the deep floors.

- Diagnose first: careful miners' mining ₱ per hour by floor band (open quarry nodes, cave 1–5, 6–10, 11–15, 16–20,
  21+), both miner scenarios, at today's defaults: a table in the PR.
- Fix: a new nested tunable `mining.deepFindPercent` (default 100: no change), applied on top of `mineKgPercent` to every
  rock's find from floor 11 down. Back-solve it on `miner-worker` for **No runaway ≤ 3.0×** (aim 2.5×; `--solve
  mining.deepFindPercent --for "no_runaway" --in 20..100`). Then re-check `miner-farmer`: if Mining pays left 60–90%,
  re-solve `mineKgPercent` on it for 75% (`--in 1000..2350`). No buyer's price changes; `ratherMine` unchanged.
- Save version: the new tunable defaults to 100 in older saves (they keep what they had; CTL-838's pattern in
  `OldSaveTest`).
- Update `checks.json`'s `mining_pay` note, the KDoc, CLAUDE.md's mining line and `docs/plan/fishing-mining.md`.

**Acceptance criteria**
- [ ] The floor-band table in the PR.
- [ ] `miner-worker` and `miner-farmer`: No runaway ≤ 3.0× (median of 5 seeds); `miner-farmer` Mining pays 60–90%.
- [ ] `mining_pay` skips WORKER-core miners; its detail prints the worker-miner's reading; a sim-bots test pins it.
- [ ] Heeding warnings is safe and Ignoring warnings costs little still pass; the non-mining scenarios' CSVs unchanged.
- [ ] `:tools:sim-bots:test` and `desktopTest` green.

## CTL-840: The vendor's own Early targets (checks)

PR #228 Q1, decided by the PO (DECISIONS 2026-12-06). CTL-836's diagnosis: from week 2 the vendor is at its steady
state (its best good fills `stallCap` 35, plus one more good), so its days 24–30 equal its year (solo ₱1,467 vs ₱1,446 a
day; server-4 ₱1,895 vs ₱1,732). The farmer-shaped band ₱2,000–2,800 would put it 30–85% above the long-run median
role, which Roles even (±20%) forbids; Roles even is the higher rule. Like the fisher (CTL-834), the vendor gets bands
of its own, ±20% of the long-run median role a day (₱1,515).

- `checks.json` VENDOR: week 1 **[700, 1200]**, days 24–30 **[1200, 1800]**; add the vendor to the check's note.
- No tunable changes; `vendorGoodsPerDay` stays 2. If a scenario's vendor stays outside the new bands (server-4 read
  ₱1,410 / ₱1,895 at CTL-836), report it; don't tune in this ticket.
- Not a ticket: the dead `noteGain(DISPLAY, …)` path (PR #228 follow-up) waits until the display matters.

**Acceptance criteria**
- [ ] `ChecksTest` (or `ChecksJsonTest`) reads the new VENDOR bands.
- [ ] `solo`, `server-4`: the vendor's Early targets before/after in the PR.

## CTL-841: The farmer's week 1 above its Early target (balance)

Written 2026-12-06 by the PO check-in from Simulation 47634161265 (develop at CTL-840). The farmer's week 1 reads
**₱750 a day (solo, server-4), ₱867 (server-8), ₱705–871 in the other village scenarios** against the doc's
₱300–500, in every run since at least 47611968711; its days 24–30 pass (₱2,259). The farmer is the role whose first
season should feel like a climb from little to a living (doc, Balancing: Early targets). Not an allowed exception
(the worker's week 1 and the butcher's days 24–30 are, DECISIONS 2026-12-06 #220); the band stays (never lower a target
to pass).

- Diagnose first: the careful farmer's operating income days 1–7 by source (crop sales by crop and channel: stall,
  wholesale, board, contracts; side-job shifts; goal gift; other MoneyFlow kinds) and its spending on inputs (seeds,
  plot lease, rent), `--daily`, seeds 1–5, `solo` and `server-4`. Say which source carries the excess over ₱500.
- Then, by what the diagnosis finds:
  - **Side-job shifts** (the farmer works while its first crops grow, since CTL-802's full day): that is the design
    (Design Review M1: side jobs are for every role). Don't tune; report the farmer's week 1 with and without shifts and
    ask the PO in the PR whether the band reads crops only.
  - **Crop income** (a fast crop's first harvest, the starting seeds, early prices): the smallest change in the
    farmer's brain first if it does something a careful new farmer couldn't (e.g. sells at prices a first-week stall
    can't reach); a tunable only if the brain is right: name it, back-solve it for week 1 ≈ ₱450, and keep days 24–30
    in ₱1,800–2,500 and Roles even within ±20%.
  - **Anything else** (a gift, a faucet counted wrong): fix the measure or the rule, smallest first.
- Report every role's Early targets, Roles even and Focused XP before/after; none may get worse by more than 10%.

**Acceptance criteria**
- [ ] The diagnosis table in the PR.
- [ ] `solo`, `server-4`: farmer week 1 in ₱300–500 (median of 5 seeds), or the PR names why not and asks the PO (the
  side-job branch above).
- [ ] Farmer days 24–30 stays in ₱1,800–2,500; a unit test for any brain rule added; `:tools:sim-bots:test` and
  `desktopTest` green.

**Findings (2026-12-06, cloud loop; blocked for a PO decision).** Develop at ec98d10, `world <scenario> --seeds 5
--years 1 --daily`, careful farmer, days 1–7, median of seeds 1–5, pesos a day:

| Source | solo | server-4 |
|---|---|---|
| Wholesale crop sales (tomato) | +880 | +931 |
| Board (sell orders to the vendor) | +82 | +117 |
| Stall, contracts, side-job shifts, goal gift | 0 | 0 |
| Plot rent (the season's ₱1,100 for 4 plots, night 1) | −157 | −157 |
| Seeds | −51 | −51 |
| Board fee | −4 | −4 |
| **Operating income (Early targets)** | **+750** | **+871** |
| (left out: upgrades, the tier 2 tools ₱800 on days 1 and 7) | (−229) | (−229) |

The excess is **crop income**, not shifts: the farmer works no shift in week 1 (20–100 active minutes a day). Its
4 plots plant tomato on day 1 (Dry's best crop, 4 days × the farmer's 90%, rounded down = 3 days, 25 kg a plot) and
sell 100 kg wholesale at ~₱34/kg on day 4 and again on day 7: ~₱840 a plot-harvest, 8 in the week. Nothing in that
is beyond a careful new farmer (the seeds, the price and the wholesale counter are open to anyone on day 1), so no
brain change. With 4 starting plots, ₱450 needs ~₱570 a plot-harvest (−32%), and any rule that cuts a plot's take
cuts days 24–30 too (the farmer has 8 plots by day 12).

Every single tunable fails a constraint (solo, 5 seeds; before → after):

| Tunable | Farmer week 1 | Farmer days 24–30 | Farmer Focused XP | Roles even | Bad luck super (farmer) |
|---|---|---|---|---|---|
| baseline | ₱750 ✗ | ₱2,259 | 118 | 41% off | 1.7 |
| `farmerStartingPlots` 3 | ₱555 ✗ | ₱1,787 ✗ | 93 ✗ | 30% | 4.3 ✗ |
| `farmerStartingPlots` 2 | ₱407 | ₱2,266 | 90 ✗ (−24%) | 30% | 5.3 ✗ |
| `cropYieldPercent` 90 | ₱679 ✗ | ₱2,091 | 115 | 32% | – |
| `cropYieldPercent` 80 | ₱566 ✗ | ₱1,594 ✗ | 105 ✗ | 12% | – |
| `cropYieldPercent` 70 | ₱491 | ₱897 ✗ | 68 ✗ | 60% | – |
| `plotRentPerSeason` 575 | ₱578 ✗ | ₱1,813 | 109 ✗ | 27% | – |
| `plotRentPerSeason` 875 | ₱407 | ₱1,393 ✗ | 94 ✗ | 24% | – |
| plots 2 + `xpPerAction` PLANT/WATER/HARVEST 11 | ₱407 | ₱2,266 | 124 | 35% | 4.9 ✗ |

Server-4 with plots 2 + XP 11: week 1 ₱440, but days 24–30 ₱1,086 ✗, Focused XP 76 ✗, Bad luck storms 2.1 ✗. (Sweeps
play no storms twin, so their Bad luck reads n/a: "–".) Other roles move by under 10% in every row. Server-4 baseline:
week 1 ₱871, days 24–30 ₱2,299, Focused XP 121, Roles even 29%, Bad luck super 5.2 ✗ (already above 3.0 before any
change).

**Question for the PO:** with 4 starting plots at the back-solved yields (CTL-310: a plot pays its ₱1,500 lease back in
5–10 days, so it nets ₱150–300 a day), week 1 can't be ₱300–500 unless the first week alone is cut. Which one?
(a) read the farmer's week 1 band as ₱600–900, as the fisher and the vendor got bands of their own (CTL-834, CTL-840);
(b) 2 starting plots plus farmer XP re-solved, with the farmer's super typhoon cost (4.9–5.3) and server-4's days
24–30 as follow-ups; (c) a first-week rule (e.g. a starting seed or lease rule) the doc names. No tunable was changed.

**Decision (2026-12-06, PO check-in): option (a), with the climb kept as a measure.** The diagnosis shows the excess is
4 back-solved plots doing what any careful new farmer can do on day 1; every lever that cuts week 1 breaks days 24–30,
Focused XP or Bad luck. What the ₱300–500 band was there to say is "a climb from little to a living", and the farmer
climbs ~3× (solo ₱750 → ₱2,259, server-4 ₱871 → ₱2,299). So, as for the fisher (CTL-834) and the vendor (CTL-840), the
farmer gets a week 1 band that fits its start, and the climb becomes its own condition so the target still measures
what it claims:

- `checks.json` FARMER: week 1 **[600, 900]**, days 24–30 **[1800, 2500]** (unchanged), and a new `climbMin` **2.5**:
  the farmer's days 24–30 median over its week 1 median (median of seeds) must be ≥ 2.5. The check reads `climbMin`
  for any role that has it (only the farmer for now); a role without it is unchanged. Add the farmer and the climb to
  the check's note.
- No tunable or brain changes. Server-4's farmer Bad luck super (5.2 before CTL-837's measure) is read from the next
  Simulation run, not here.
- Design doc Balancing table updated (Farmer week 1 ₱600–900, days 24–30 ≥ 2.5× week 1).

**Acceptance criteria (replace the ones above)**
- [ ] `ChecksTest` / `ChecksJsonTest` read FARMER's new bands and `climbMin`; a unit test where a farmer at ₱800 → ₱1,900
  fails the climb (2.4×) and ₱750 → ₱2,259 passes.
- [ ] `solo`, `server-4`: every role's Early targets before/after in the PR (no other role's verdict changes).
- [ ] `:tools:sim-bots:test` and `desktopTest` green.

## CTL-842: The vendor's stock counted when it is sold (checks)

PR #232 follow-up, written 2026-12-06 by the PO check-in. The vendor's operating income expenses wholesale and board
purchases the day they are bought and sells the stock over the next days, so every window check (Early targets, Bad
luck, Income in every event) reads its buying days as losses. Feed got the same fix in CTL-515 (held inputs).

- Count a vendor's bought stock as a held input (`HeldInputs`, first in first out at cost): it leaves operating income
  when the units are sold, spoil or are thrown away, not when bought. Report-only change to the measure; no rule,
  brain or tunable changes.
- `days.csv` / `actors.csv`: the held stock in the existing `inputs_held` / `inputs_kept` columns.

**Acceptance criteria**
- [ ] A sim-bots test: a vendor buys 20 units on day 1 and sells 10 on day 2 and 10 on day 3; its day 1 operating
  income is ₱0 from the purchase, days 2–3 each carry half the cost.
- [ ] `solo`, `server-4`: the vendor's Early targets, Roles even and Bad luck before/after in the PR; other roles' CSVs
  unchanged.

## CTL-843: Crop insurance at the cooperative (balance: the farmer's super typhoon)

Written 2026-12-06 by the PO check-in from Simulation 47649237252 (after CTL-837, CTL-841, CTL-842). With the 25%
early-pick floor on a super typhoon (CTL-837), `bad_luck` on the storms-off twin still reads the farmer's super at
**3.6 (solo), 4.4 (server-4), 3.1–4.5 elsewhere** against ≤ 3.0; every other role passes. CTL-837's decision named
insurance as the next lever, not a lower floor. The doc already has it ("the cooperative offers crop insurance before
the season (a small premium that pays back part of the lost harvest)"); this ticket gives it numbers and puts it in
the engine and the farmer's brain. The screen is CTL-847.

- **Engine (core:sim, `Insurance.kt`):** `BuyCropInsurance` at the cooperative's bank window (its hours), on a season's
  days 1–`buyByDay` (3), for that season. Premium = `premiumPerPlot` (**₱120**) × the plots the player leases when it
  buys (inflation applies, like other prices); `MoneyFlow.INSURANCE_PREMIUM` (a sink). One policy a season
  (`AlreadyInsured`); refused after day 3 (`TooLateToInsure`) and without cash (no debt). `Player.insuredSeason`
  (the season and year it covers).
- **Payout:** on a storm's landfall night (any storm, not only a super), an insured player gets `payoutPercent`
  (**50**) of the lost harvest's value: for each of its plots the kg the storm took (the yield the crop would have
  given less what is left) × the crop's wholesale middle that night. `MoneyFlow.INSURANCE_PAYOUT` (a faucet), paid in
  the night's CASH_FLOWS step after the storm step; the night summary and the landfall card's numbers (CTL-813's
  `landfallCard`) get the line "Insurance paid ₱N".
- Numbers nested in `Tunables.insurance` (`InsuranceTunables`: premiumPerPlot 120, payoutPercent 50, buyByDay 3; one
  constructor slot). Save version 16: `Player.insuredSeason` null, the tunables at their defaults.
- **Checks:** the premium is scheduled upkeep for `bad_luck` and Income in every event (as land tax: out of the window
  income); the payout is income. Every other check sees both.
- **FarmerBrain:** buys on day 1 of a season whose `stormTenthsPerSeason` is above 0, when the purchase rule's
  reserve stays in cash; never in a season with no storm chance.
- If 50% leaves the farmer's super above 3.0 in solo or server-4, back-solve `payoutPercent` within 50..75 with
  `--solve insurance.payoutPercent --for "bad_luck"`; above 75 report it in the PR (the PO decides).
- **Premium by the season's storm risk (auto-PO on PR #239, 2026-12-06):** at a flat ₱120 the farmer got back 3.8–4.4×
  its premiums (Rainy ~1.5×, Typhoon ~6.6×), a steady faucet that put server-4's Roles even at 23%. `premiumPerPlot`
  becomes a map by season, `{RAINY: 180, TYPHOON: 700}` (about break-even at 50% from PR #239's numbers; inflation
  still applies); a season without an entry has no policy (refused, `NoStormRisk`). FarmerBrain buys only in a season
  with a typhoon or super typhoon chance (`stormTenthsPerSeason` TYPHOON or SUPER_TYPHOON above 0): a Rainy season's
  storms take 10–15% and pass Bad luck uninsured. If `bad_luck`, Roles even or the farmer's climb miss with 700,
  back-solve `insurance.premiumPerPlot.TYPHOON` within 500..900 and report it.

**Acceptance criteria**
- [ ] `InsuranceTest`: buy on day 3, refused day 4, refused twice, refused without cash; payout = 50% of the
  flattened kg × middle on a landfall night; no payout uninsured or with no crops; the next season isn't covered.
- [ ] Save migration test (15 → 16).
- [ ] `solo`, `server-4`: `bad_luck` passes (the farmer's super ≤ 3.0); the farmer's operating income per season with
  storms off no more than 3% lower; Roles even, Early targets, Focused XP no more than 10% worse, and none that passed
  on develop fails (server-4's Roles even ≤ 20%, the farmer's climb ≥ 2.5); the farmer's payouts ÷ premiums over 5
  seeds × 5 years reported (aim 0.8–1.5); before/after in the PR.
- [ ] CLAUDE.md's module map (core:sim, core:ai) and the design doc's numbers stay in step (the PO updated the doc
  2026-12-06).

## CTL-844: The worker's own week 1 band (checks)

Written 2026-12-06 by the PO check-in. The worker's week 1 reads **₱862** in every scenario (deterministic: side jobs
only) against ₱469–670; CTL-830 allowed it as an exception and nothing has ticketed it since. Like the fisher (CTL-834)
and the vendor (CTL-840), the worker earns from day 1 with no setup; its week 1 isn't a start-up week.

- `checks.json` `early_targets`: **WORKER week1 [700, 1200]** (the band of the other day-1 earners); `lastWeek`
  [938, 1206] unchanged. The note says why (CTL-844). No rule, brain or tunable changes.
- `ShiftStackerTest`'s side-job week 1 target (₱603–871) stays: it measures a non-worker's side jobs.
- Design doc Balancing table: the PO updated the worker's week 1 row 2026-12-06.

**Acceptance criteria**
- [ ] A ChecksTest pins the worker's new week 1 band.
- [ ] `solo`, `server-4`: the worker's Early targets pass; no other check changes.

## CTL-845: Income in every event: read the event's harm (measure, then fix)

Written 2026-12-06 by the PO check-in from Simulation 47649237252. "Income in every event" (careful net over each
event + 7 days > ₱0) warns in every scenario: lowest **−₱213 (solo), −₱411 (server-4)**; losing cases are the butcher
in animal disease, bumper harvest, festival boom and inflation, and the farmer in festival boom and inflation. A
festival boom raises demand, so a loss across it points at lumpy income (the butcher's pork days, the farmer's harvest
days), the same trap CTL-831 and CTL-837 fixed for Bad luck.

- **Diagnose** each losing case (role × event): the window's income in the event run and in the events-off twin that
  `--findings` already plays (same seed, same days).
- **Measure (decided):** the check reads each event window against the events-off twin, as `bad_luck` does against
  the storms-off twin: a case fails when the careful actor's net over the window is ≤ ₱0 **and** below the twin's
  net over the same days. A window the twin also loses is the role's rhythm, not the event's harm: it prints in the
  detail, report only. The twin is the existing findings run, played by every world run (run time grows; accepted, as
  for CTL-837).
- **Fix what's left:** a case the event causes (e.g. inflation raising feed faster than meat prices) gets the
  smallest rule fix in the engine or the brain; write which in the PR. No band change.

**Acceptance criteria**
- [ ] Diagnosis table in the PR (role × event: event-run net, twin net, cause).
- [ ] A ChecksTest pins the twin rule (a window the twin also loses passes; one only the event run loses fails).
- [ ] `solo`, `server-4`: Income in every event passes; other checks no more than 10% worse.

**Amended 2026-12-07 (PO check-in, PR #242):** (1) the twin is read **±2 days** (`phaseDays = 2`): a window passes
when the twin's net over the same window shifted by up to 2 days in either direction is also ≤ ₱0 or not above the
event run's; ChecksTest pins it (a twin batch 2 days off passes, 3 days off fails). An event costing a day or two of a
batch's timing is rhythm, as Bad luck accepted. checks.json's note names the gap the review noted (a twin at ≤ ₱0
passes whatever the event run lost). (2) Solo Bad luck super 1.6 → 2.4 is **accepted** for this ticket: it stays in
its band, the same storms cost the same, and the change is which storms land, because the weather draws on the
game's shared stream; CTL-850 seeds the weather from the world seed and the day.

## CTL-846: The vendor's Early targets after CTL-842 (balance)

Written 2026-12-06 by the PO check-in from Simulation 47649237252. Counting the vendor's stock when sold (CTL-842)
moved its readings: solo days 24–30 **₱1,586 → ₱1,188** (band ₱1,200–1,800), week 1 ₱932 → ₱1,054; server-4 week 1
**₱1,719**, days 24–30 **₱1,966** (above ₱700–1,200 / ₱1,200–1,800). A measure that moves when goods are counted
should move income between days, not lose ₱400 a day at steady state.

- **Diagnose first:** solo days 24–30 before/after CTL-842, day by day: purchases, units sold, cost released, stock
  held at day 30 and how it leaves later (sold, spoiled, thrown away). If cost is released twice or too early (e.g.
  spoiled stock expensed and also counted at cost when bought), fix the measure and its test.
- If the measure is right, the vendor's days 24–30 in solo is its steady state; the smallest brain fix in the vendor's
  buying (overbuying that later spoils); no tunable or band change without asking the PO in the PR.
- server-4's vendor above band: report why (demand a vendor in a 4-player village); the PO decides with the numbers.

**Acceptance criteria**
- [ ] Diagnosis in the PR, with the day-by-day table.
- [ ] `solo`: the vendor's Early targets pass; `server-4` reported; other roles unchanged.

## CTL-847: Crop insurance on screen (D-205)

Written 2026-12-06 by the PO check-in; no Figma frame (planned from D-205's bank window and the doc). Depends on
CTL-843.

- The bank window (CTL-812, `BankTab`) gets a fourth tab **Insure**: the season covered, "₱N a plot · N plots ·
  ₱total" (the engine's premium by the season's storm risk: Rainy ₱180, Typhoon ₱700, inflated; no policy in Dry or
  Cool: "No storms expected this season", `NoStormRisk`), "Pays back half of what a storm takes from your field", the buy-by line ("Until Dry 3"), Buy →
  `BuyCropInsurance`; once bought, "Insured for this season". Refusals as the engine says (too late, already, cash).
- The night summary and the landfall card show the payout line from the engine.
- Grandma Pilar's day 4 tip (storm warnings) adds "The cooperative sells crop insurance on a season's first 3 days."
- Headless screenshots (Light and Dusk) of the Insure tab before and after buying, and the landfall card with a payout.

**Acceptance criteria**
- [ ] ViewModel tests for the tab (price, too late, bought).
- [ ] Screenshots under `docs/screenshots/CTL-847/`.

## CTL-848: Contract deliveries that keep, and a vendor that doesn't overbuy (balance)

Written 2026-12-07 by the PO check-in from PR #241's questions 1 and 2 (Simulation 47676496772: the vendor's solo
days 24–30 pass at **₱1,217** against ₱1,200; about ₱570 a day of that window is spoiled stock).

- **Engine (core:sim, the night's CASH_FLOWS step):** a supply contract delivery hands over only units that keep at
  least one more night, the oldest of those first. Units that would spoil that night stay with the seller (they spoil
  there) and don't count toward the delivery; a delivery short for that reason pays the penalty like any other short
  one. Design doc updated (Supply contracts, rev 327). No save migration (no new state).
- **Brain (core:ai, VendorBrain / AnimalContracts):**
  (a) a vendor offers or renews a contract (crop, egg) only for a good it listed at its stall in the last 7 days;
  (b) before buying a good wholesale or on the board, the vendor counts tonight's signed contract deliveries of it.
- No tunable or band changes.

**Acceptance criteria**
- [ ] Engine test: a seller holding a batch that spoils tonight and a fresh batch delivers from the fresh batch only;
  holding only the spoiling batch is a short delivery with the penalty.
- [ ] Brain tests for (a) and (b).
- [ ] `solo`: the vendor's spoiled stock a year and its Early targets reported before and after (days 24–30 must not
  fall); every check that passed on develop still passes (solo, server-4, la-nina, events-all). Farmers' Roles even
  reading reported.

## CTL-849: Early targets judge the starting village; servers report the vendor and butcher (sim-bots)

Written 2026-12-07 by the PO check-in from PR #241's question 3. Simulation 47676496772: the vendor's week 1 /
days 24–30 are ₱1,719 / ₱1,835 in server-4 (one vendor, size factor 2.0) and ₱1,969 / ₱1,988 in server-8 (two
vendors, size factor ~4: the same demand per stall); the butcher's days 24–30 ₱3,130 / ₱3,182 against ≤ ₱2,800.
Their income tracks demand per stall, which grows with the village; the bands describe a new player's first month in
the starting (solo) village. Roles even and No runaway still judge servers (server-4 Roles even 20%).

- `checks.json`: the Early targets entry gets a per-role `reportOnlyIn` list of scenario ids (the vendor's and the
  butcher's bands: `server-4`, `server-4-live`, `server-8`, `idle-server`, `latejoin` when it has more than one human).
  Those readings print with verdict `report` and the demand per stall (size factor ÷ the role's stalls) beside them.
- No band changes; solo-type scenarios unchanged.

**Acceptance criteria**
- [ ] Test: a vendor reading above band in a `reportOnlyIn` scenario gives `report`, in `solo` still `warn`.
- [ ] The checks table's footnote says why (this ticket); server-4's Early targets row no longer warns on the vendor or
  butcher alone.

## CTL-850: The weather and storms from the world seed and the day (determinism for balance comparisons)

Written 2026-12-07 by the PO check-in from PR #242 (CTL-845). The fix run showed that `NightStep.WEATHER_QUEUE`
(`Night.kt`) rolls rain and `rollStorm` from the game's shared `SeededRandom`, which the brains' choices also advance:
CTL-845's rice fix moved *which* super typhoons land in solo seeds 1, 2 and 4 (seed 4: 2 landfalls → 5), so Bad luck
super went 1.6 → 2.4 with the farmer no worse at the same storms. CTL-517 fixed this for economy events; the weather
needs the same, or no brain change can be judged on storm checks.

- `WEATHER_QUEUE` rolls each new forecast day `on` from its own stream: `SeededRandom(mix(mix(worldSeed,
  WEATHER_STREAM), on.day))` (a new stream constant beside `EVENT_STREAM`), rain then `rollStorm` from it, in that
  order. The game's shared stream is no longer advanced by the weather.
- No save version: forecasts and storms already rolled stay in the save; days rolled from tonight on use the new
  stream. Keep KDoc on `Night.kt`'s step saying so (as Game.kt says for CTL-517).
- No tunable or band changes. This moves every scenario's weather once, so the PR prints the before/after checks table
  for `solo` and `server-4` (seeds as CI) and lists anything that moves more than 10%; a check that newly fails gets a
  note, not a fix, in this ticket (the PO reads the next Simulation run).

**Acceptance criteria**
- [ ] Test (core:sim): two games with the same world seed whose players act differently (one plants, one waits) get the
  same forecast and the same storms for the next 60 days.
- [ ] Test: the weather for a day doesn't depend on which night rolled it (a forecast rolled `weatherDaysAhead` early
  equals one rolled the night before).
- [ ] Existing storm, rain and save tests pass (update expected weather where a test pinned a specific roll, saying so).
- [ ] PR body: the checks table before and after for `solo` and `server-4`.


## CTL-851: Roles even: the worker back within 20% after CTL-848 (balance)

Written 2026-12-07 by the PO check-in from PR #244's question 1. After CTL-848 the vendor no longer wastes its stock, so
events-all's median role moves to the butcher (₱1,852 a day) and the careful worker (₱1,433) is 22% below it (band
20%). On develop the worker sat at the edge already (events-all 20%, solo 15%).

- Back-solve `Tunables.workerPayBonusPercent` (15, the worker's core perk on shift pay) with `--solve
  workerPayBonusPercent --for "roles_even" --in 15..35` over `solo`, `server-4`, `events-all` and `la-nina` (seeds as
  CI); take the smallest value that passes Roles even in all four (expected about 20). Leave `shiftRate`,
  `foremanRate` and every band as they are (they pay business players' shifts too).
- Update the KDoc on `workerPayBonusPercent` and `Jobs.kt` (the "× 1.15 for the worker" line) with the new number.
  The PO check-in updates the design doc's worker perk after merge (the PR names the value).
- Depends on CTL-848 (merged), since the median it is measured against moves with it.

**Acceptance criteria**
- [ ] `solve.csv` (or the PR body) shows the back-solve; the chosen value passes Roles even in the four scenarios.
- [ ] The worker's Early targets (week 1 ₱700–1,200, days 24–30 ₱938–1,206) still pass in `solo`; if days 24–30
  would go above, say so in the PR and stop at the largest value that passes both (the PO decides).
- [ ] Every check that passed on develop still passes; Jobs vs business reported before and after.
- [ ] Existing job pay tests updated to the new perk, each saying why it moved.

**PO decision (2026-12-07, claude.ai check-in, on the back-solve in DECISIONS.md):** no perk value passes both
criteria because the worker's days 24–30 band (₱938–1,206) is the old wage band scaled ×1.34 (CTL-830), not a target
of its own. Like the vendor and the fisher (CTL-834, CTL-840), the worker earns from day 1 with no setup, so its days
24–30 band becomes theirs: **₱1,200–1,800** (±20% of the long-run median role); week 1 stays ₱700–1,200. Then:
- Set `workerPayBonusPercent` to **18** (the back-solve's smallest value passing Roles even in events-all; solo and
  la-nina pass 15..35). No solve needed again; run `solo`, `server-4`, `events-all`, `la-nina` and report.
- `tools/sim-bots/checks.json`: WORKER `lastWeek` [1200, 1800]; extend the note ("its days 24–30 at the vendor's and
  fisher's band, CTL-851"). Update `ShiftStackerTest`'s side-job days 24–30 target only if it now fails, saying why.
- **Server-4 is out of this ticket:** its miss is the farmer above the median (₱2,052 vs ₱1,679), not the worker. It
  is noted in GAPS.md; the PO reads it again after CTL-852 and CTL-853.
- Acceptance as above, with criterion 1 read for `solo`, `events-all` and `la-nina`, and criterion 2 read with the new
  band. The design doc already says ×1.18 and the new band (rev 330).

## CTL-852: Jobs vs business: one way to count a working day (measure)

Written 2026-12-07 by the PO check-in. Jobs vs business (Design Review M2, CTL-507) reads 11–15% in every scenario
(band 25–45%): jobs ₱142–175 an active hour, business ₱982–1,656 an active hour. A business role's ~₱1,850 a day over
₱1,390 an hour is about 1.3 active hours a day: its time at the stall, tending animals between actions and waiting for
the market isn't counted, while the worker's 4-hour shift is. Roles even moved to per day for the same reason
(CTL-802).

- Diagnose first: print, per role, the active hours a day as counted now and the working day (clock from the first
  action to going to bed, less sleep and pass-out time: the careful bot's whole day, as CTL-802), median of seeds,
  for `solo` and `server-4`.
- Change `jobs_vs_business` to count both sides by the same working day: the worker's shift pay per working hour of a
  shift (4 h) vs the median business role's operating income per working hour. Keep the band (25–45%); the old
  reading prints in the detail line, report only.
- No tunable or band changes; if the new reading is still outside the band, the PR says by how much and why, and the
  PO decides (a band question for the design doc's M2, not this ticket).

**Acceptance criteria**
- [ ] ChecksTest: a business actor that waits 3 h at its stall counts those hours in the new reading, not in the old.
- [ ] The PR body: per role, active hours and working hours a day, and Jobs vs business both ways, for `solo` and
  `server-4`.
- [ ] checks.json's note says how hours are counted (this ticket).

## CTL-853: Board fills hand over goods that keep (engine)

Written 2026-12-07 by the PO check-in from PR #244's question 4 (DECISIONS 2026-12-07). CTL-848 made supply contract
deliveries take only units that keep at least one more night; the board's `FillOrder` of a sell order still hands
over whatever the order holds, so a buyer can pay for goods that spoil that night.

- **Engine (core:sim, Board.kt):** filling a sell order takes only the order's units that keep at least one more
  night at the buyer (the same test as CTL-848's `Inventory.keeping` / `shelfExtraDays`, the fewer extra days of
  seller and buyer), oldest of those first. The rest stay on the board and spoil there as now. `FillOrder` asking for
  more than the keeping units is refused with a new reason `NotEnoughFresh(keeping)`; the world screen's board sheet
  (`fillMax`) caps the stepper at the keeping units. Buy orders (the filler hands over goods) follow the same rule on
  the filler's side.
- **Brain (core:ai):** fills ask only for keeping units (use the same helper). `FarmerBrain.sellSpoiling` stays.
- Design doc updated (Supply contracts and the board, rev 328; economy-round-2.md too). No save migration (no new state).

**Acceptance criteria**
- [ ] Engine tests: a sell order holding a batch that spoils tonight and a fresh batch fills from the fresh one only;
  asking for more is `NotEnoughFresh`; a buy order filled with spoiling units only is refused the same way.
- [ ] feature:world test: the board card's stepper stops at the keeping units.
- [ ] `solo` and `server-4`: every check that passed on develop still passes; Trade between players and Inputs from
  players reported before and after.

## Sprint 8 part B, batch 4 (written 2026-12-07 by the PO check-in)

From the gap check of 2026-12-07 ([GAPS.md](GAPS.md)): furniture and Decorate (D-805), the Village Guide (D-106,
D-202), Messages as Village Hall notices (D-302; villagers' threads and hearts are M3), and the brains' wish list
for the house ladder and furniture (the Things to spend on and Tycoon pace warns). The controller (D-803) still
waits for Nhick's gamepad library pin.

## CTL-854: Furniture in the engine (D-805)

Figma page "Decorate (D-805)"; `design-08.md` "D-805 result". Depends on CTL-828.

- core:model: `FurnitureKind` — `BED` (starter, not sold), `CHEST`, `CHAIR`, `SMALL_PLANT`, `PLANT`, `TABLE`,
  `WARDROBE`, `KITCHEN_COUNTER`, each with its sprite (`interior/bed-metal`, `chest-wood`, `chair-wood`,
  `plant-small`, `plant`, `table-wood`, `wardrobe`, `kitchen-counter`; `interior-v1.json`) and a footprint of
  ceil(sprite width / 16) tiles wide and 1 deep, the bed 2 deep: bed 2 × 2, chest 2 × 1, chair 1 × 1, small plant
  1 × 1, plant 1 × 1, table 2 × 1, wardrobe 2 × 1, kitchen counter 4 × 1. A test checks the widths against
  `interior-v1.json`.
- Prices in a nested group `Tunables.furniture` (`FurnitureTunables`, D-805's starting values): chair ₱300, small
  plant ₱300, plant ₱500, table ₱800, chest ₱1,000, wardrobe ₱1,500, kitchen counter ₱2,000; inflated like the
  Hardware Store's other prices.
- The rooms: `HouseRooms` in core:sim, one `RoomGrid` per house level (house-1 8 × 7, house-2 11 × 8, house-3
  14 × 9): the floor tiles and the door tile, as data. A desktop test reads `docs/design/maps/house-N.tmj` and fails
  when a grid differs from its map.
- `Player.furniture`: the box (kind → count) and the placed pieces of the current house (`Placement(kind, tileX,
  tileY, flipped)`). A new player gets the bed and one chest placed at its map's default tiles; every default
  layout must pass the rules (move a map's bed or chest with the gen script if one doesn't).
- Actions (at the Hardware Store's hours and errand cost for buying, as the other Hardware Store purchases;
  placing takes no clock or stamina):
  - `BuyFurniture(kind)` → the box; `MoneyFlow.FURNITURE`, a sink, out of operating income like `UPGRADES` and
    counted as a want in Things to spend on. `BED` isn't for sale.
  - `PlaceFurniture(kind, tileX, tileY, flipped)` from the box; `MoveFurniture(index, tileX, tileY, flipped)`;
    `StoreFurniture(index)`.
  - Refusals, one a rule: `NotOnFloor` (a wall, the wall face, the door tile or outside), `SpotTaken` (another
    footprint), `KeepDoorPath` (the tile in front of the door must stay free), `KeepBedPath` / `KeepUsePath` (a
    4-way walkable path from the door to the bed and to every chest), `NeedYourBed` (the bed can't be stored),
    `NeedYourChest` (the last chest can't be stored). One pure function, `placementRefusal(...)`, used by the
    actions and exported for the Decorate screen, so the screen's green and red always match the engine.
- Extra chests, the wardrobe and the kitchen counter are decorative for now (no storage, wardrobe or cooking in the
  engine yet; their tickets come with M3's D-1301 and cooking). DECISIONS row.
- The house grows (upgrade 1 or 2 built in the morning): each placed piece keeps its tile from the room's top-left
  corner; any that breaks a rule in the new room goes to the box, and `NightSummary`/the morning gets a flag
  `furnitureBoxed` (the screen's line comes in CTL-856).
- Save: the next version; older saves get the default bed and chest for their house level and an empty box.
- Brains: unchanged here (CTL-859).

**Acceptance criteria**
- [ ] Engine tests: every refusal; the path rule with a table across the door path; bed and last chest can't be
  stored, a second chest can; buying refused out of hours, without cash; the house growing keeps valid pieces and
  boxes the rest; a save round trip and the migration from the previous version.
- [ ] The rooms test against the three house maps; the footprint test against `interior-v1.json`.
- [ ] `./gradlew :core:sim:desktopTest :tools:sim-bots:test` green.

## CTL-855: Furniture on screen: the Hardware Store's Furniture tab and the house drawn from placements

Figma page "Decorate (D-805)" (the Furniture tab frame). Depends on CTL-854.

- The Hardware Store's sheet gets a **Furniture** tab after House: a row a kind (sprite, name, footprint "2 × 1",
  price after inflation, "Owned N"), **Buy · ₱N** → `BuyFurniture`; the engine's refusals toast. "N days of
  income" as the other tabs. Bought pieces go to the box: the row says "In your box" until placed.
- Inside your house the movable map objects (`movable: true`: the starter bed and chest) are replaced by the
  player's placements: each drawn with its `interior/*` sprite (mirrored when flipped; a placeholder box when the
  atlas lacks it), its footprint blocks walking, and the bed's `use: sleep` works where the bed stands (the context
  button and the "Sleep" rule as before). Chests keep the map's `use: storage` behaviour (none yet).
- `docs/design/tools/`: if CTL-854 moved a default bed or chest, the gen script that writes the house maps moves
  the objects too (never edit the copies under composeApp).

**Acceptance criteria**
- [ ] ViewModel tests: the tab's rows, owned counts, a refusal; the bed found where it was placed; a placed table
  blocks walking.
- [ ] Headless screenshots (Light and Dusk) under `docs/screenshots/CTL-855/`: the Furniture tab, house-2 with a
  table and two chairs placed (placeholder or pack art as the atlas has it).

## CTL-856: Decorate mode (D-805)

Figma page "Decorate (D-805)" (moving a piece; a blocked placement). Depends on CTL-855.

- A **Decorate** button under the wallet, only inside your own house and only when no talk box or sheet is open;
  desktop key **F**. Offline nothing passes on the clock (placing costs none).
- The view: the room zoomed out to fit (house 2 at ×1 on a phone; house 3 pans when it can't fit), a faint grid
  (cream, 18%) over the floor's 16 px tiles, the HUD hidden, the player hidden, "Decorate" and **Done** at the top.
- The furniture box (bottom panel, `AdaptiveSheet` side panel in landscape and on desktop): every piece in the box
  with its count. Tap one (or a placed piece) to pick it up; it follows the finger or the mouse, snapped to tiles.
  Under it its footprint, green where `placementRefusal` says yes, red otherwise.
- **Flip**, **Store** (Disabled for the bed "You need your bed" and the last chest "Your things live here"),
  **Place** (Disabled while red). Desktop: click places, right-click stores, R flips. A tap on red toasts the
  reason: "Keep a path to the door.", "Keep a path to your bed.", "That spot is taken.", "Not on the wall."
- **Done** sends nothing more and returns to the room at the indoor zoom; a piece still held goes back where it was
  (or to the box if it came from there). Per-frame drag position stays in Compose state; only Place / Move / Store
  reach the engine.
- The morning card's first line when `furnitureBoxed`: "Some furniture went back in the box."
- Esc / system Back leaves Decorate (as Done) before it opens the pause menu.

**Acceptance criteria**
- [ ] ViewModel tests: the button only in your house; pick up, red and green from the engine's rule, place, flip,
  store refused for the bed; Done with a held piece; Back leaves Decorate first; the morning line.
- [ ] Headless screenshots (Light and Dusk, phone and desktop width) under `docs/screenshots/CTL-856/`: moving a
  piece (green), a blocked placement (red with the toast), the box panel.

## CTL-857: The Village Guide app (D-106, D-202)

Figma page "Character + Tutorial (D-106)" (the Village Guide on the phone) and "Phone (D-202)". Depends on nothing.

- The phone's Village Guide tile opens `PhoneSheet.GuideApp` (Back to home): one row per tutorial day (the
  `TutorialStep`s grouped by their play day): "Day 1 · Getting around" etc., with **New** (reached, not opened),
  **Read**, or locked ("Day 4") until that play day. A tap opens the day's tips again with Pilar's portrait, as the
  tip panel shows them; Back to the list first, then home.
- A skipped tutorial still fills the guide: every reached day can be read.
- The tile's badge: NEW while a reached day is unread. Opening a day marks it read in `TutorialProgress` (saved in
  slot.json as the tips are).
- The tile is no longer muted.

**Acceptance criteria**
- [ ] ViewModel tests: rows on day 1 and day 5; skipped tutorial; read marks; the badge.
- [ ] Headless screenshots (Light and Dusk) under `docs/screenshots/CTL-857/`: the list on day 3, a day opened.

## CTL-858: Village notices: the Messages app's first threads (engine and screen)

Figma page "Board + Messages (D-302)" (thread list, a conversation, landscape). Depends on nothing. Villagers'
threads, quick replies and hearts are M3 (NPCs): this ticket gives Messages the notices the engine already knows.

- Engine (core:sim): `Player.inbox`, a list of `Notice(day, from, kind, args)` written in the night's steps, at most
  50 kept (oldest dropped), and `Player.noticesReadUpTo` (the day). `from` is `VILLAGE_HALL` or `COOPERATIVE`.
  Kinds: a storm warning (the day it's announced), a festival tomorrow, land tax due tomorrow (day 27, with the
  amount), a contract delivered or short (CTL-826's lines), a board order taken down at its end with goods or money
  back, a missed loan payment, the crop insurance payout. `ReadNotices` marks them read (no clock). Brains never
  read. Save: the next version, older saves start with an empty inbox.
- Screen: the phone's Messages tile opens `PhoneSheet.MessagesApp`: the thread list (an avatar letter on a colour,
  Village Hall / Cooperative, the day, the last line; unread threads in `selected/*`), a thread's notices as
  their-side bubbles with day separators, no reply row (a line "Notices from the Village Hall" under the title).
  Landscape and desktop: threads left, the conversation right. Opening a thread sends `ReadNotices`. The tile's
  badge counts unread notices; the phone home's Today shows the newest one.
- The notice texts live in core:ui (English), one function a kind, reusing the night summary's wording.

**Acceptance criteria**
- [ ] Engine tests: each kind written on its night; the cap of 50; read marks; a save round trip and migration.
- [ ] ViewModel tests: threads, unread badge, opening marks read, Today's line.
- [ ] Headless screenshots (Light and Dusk, portrait and landscape) under `docs/screenshots/CTL-858/`.

## CTL-859: The brains' wish list: house upgrade 2 and furniture (balance, report)

Depends on CTL-854. GAPS: Things to spend on 1–2% (band ≥ 40% of income from year 2) and Tycoon pace (careful not
reached / 4.0 y) waited for furniture and upgrade 2.

- core:ai's wish list (CTL-407) continues after house upgrade 1: **house upgrade 2**, then furniture one piece a day
  in this order: table, chair, chair, plant, small plant, wardrobe, kitchen counter, a second chest (a set of
  ₱7,700 at base prices). Each only when the purchase rule's reserve stays in cash (careful: house at 1.5× its
  price, as upgrade 1). Brains don't place furniture (it stays in the box).
- sim-bots: nothing changes in the checks. Report in the PR, from a world run (solo, server-4, events-all; 5 seeds,
  2 years): Things to spend on per role, Tycoon pace, Roles even, No runaway, Steady progress, before and after.
- If Things to spend on is still far below 40% (expected: the ladder is ~₱90,000 a player against ~₱500,000 a
  year), the PR says what share each want takes and lists the doc's other money uses not built yet (the PO decides
  the next step; no target changes here).

**Acceptance criteria**
- [ ] core:ai tests: the order; upgrade 2 waits for the reserve; one furniture piece a day; careful's 1.5×.
- [ ] `:tools:sim-bots:test` green; the before/after table in the PR.

## CTL-860: Jobs vs business judged in the starting village (checks)

No dependency. Source: Simulation 47744653139 (after CTL-828), read by the PO check-in 2026-12-07. After CTL-852 the
check passes in the village scenarios (solo 28%, events-all 28%, la-nina 31%, butcher-low-cash 31%) but warns in the
servers: server-4 22%, server-8 14%, latejoin 14%. Without a fisher (server-8, latejoin) the median business role a
working hour is the farmer's or the butcher's short day (farmer 1.4 h, butcher 0.6 h a day: ₱1,412–1,429/h), so the
reading follows which roles the world holds, not what a shift pays.

- `checks.json`: `jobs_vs_business` gets `"reportOnlyIn": ["server-4", "server-4-live", "server-8", "idle-server",
  "latejoin"]` (the Early targets list, CTL-849). In those scenarios the verdict is `report`; the band (25–45%) stays.
  A whole check marked reportOnlyIn reuses `Measure.reportOnly` / `SeedTables.scenario`.
- The detail line also names the business roles the median came from and their working hours (it prints the hours
  already; add which role is the median).
- The note says why: the band describes the starting village; servers are judged by Roles even and No runaway.

**Acceptance criteria**
- [ ] ChecksTest: `jobs_vs_business` reads `report` in a scenario named in reportOnlyIn and pass/warn elsewhere.
- [ ] `:tools:sim-bots:test` green; no band changes; the PR quotes solo and server-8 lines from a world run (2 seeds is
  enough).

## CTL-861: Inputs from players: why the butcher buys nothing from players (findings, then the smallest fix)

No dependency (runs beside batch 4). Source: Simulation 47744653139. Inputs from players reads 12–14% in the village
scenarios (vendor 13–14%, **butcher 0%**) and 1.6% / 2.0% in server-4 / server-8 (the aim: ≥ 40% from season 3,
advisory, server-4 and server-8; CTL-521). CTL-801 (1 kg corn feeds like 1.4 kg) and CTL-807 (the corn contract's
start) were meant to open the butcher's corn path, yet no butcher input comes from a player.

- Run `world solo server-4 --findings --daily --seeds 5 --years 2` and print the feed corn chain per season (CTL-807's
  links 1–4: the butchers' orders and contract offers, the farmers' corn plantings, the trades, the feed stock), with
  the corn price at feeding against feed's ₱21.25 ÷ 1.4. Name the first link that stays at zero and why (the
  brain's test that says no, with its numbers).
- Same for the vendors in server-4: per crop, what they bought wholesale, on the board and by contract; contract
  offers made, signed, declined and the reason for each decline (the farmer's plot-day test, no free plot, slots).
- If the broken link is a brain bug (a test that compares the wrong prices, a reserve that never clears, an order
  posted when no farmer can fill it), fix it in core:ai with the smallest change and a test, and give the before/after
  of Inputs from players, Roles even and No runaway in solo and server-4.
- If it needs a rule or a number (a price, a discount, the 40% aim), change nothing: the PR lists the options with
  their effect from a `--set` what-if each, for the PO.

**Acceptance criteria**
- [ ] The findings tables in the PR (both questions).
- [ ] Any core:ai change has a test; `:tools:sim-bots:test` green; no checks.json band changes.
