# Sprint 8: the economy fixes from sprint 7, mining on screen, the rest of M2 (M2)

Part A (written 2026-12-03 by the PO in claude.ai) settles what sprint 7 left with the PO and puts mining on screen
from the design track's D-1102 to D-1104 (done). Part B, the rest of the M2 screens (animals, jobs and skills, bank
and cooperative, the phone apps, storms, settings), is written from D-1704's screen check once it's done; the daily
PO check-in adds it here.

The decisions behind part A are in [DECISIONS.md](DECISIONS.md) (2026-12-03) and copied in
[economy-round-2.md](economy-round-2.md) and [fishing-mining.md](fishing-mining.md). Status lives in
[../STATUS.md](../STATUS.md). Tickets may be built by the cloud dev workflow (`dev-ticket.yml`, Linux, no iOS, no
Figma, no pack files): a ticket that needs one of those says how to stop.

Order: 801 · 802 · 803 (engine, any order) → 807 (after 801) → 804 → 805 → 806.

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
