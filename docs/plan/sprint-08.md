# Sprint 8: the economy fixes from sprint 7, mining on screen, the rest of M2 (M2)

Part A (written 2026-12-03 by the PO in claude.ai) settles what sprint 7 left with the PO and puts mining on screen
from the design track's D-1102 to D-1104 (done). Part B, the rest of the M2 screens (animals, jobs and skills, bank
and cooperative, the phone apps, storms, settings), is written from D-1704's screen check once it's done; the daily
PO check-in adds it here.

The decisions behind part A are in [DECISIONS.md](DECISIONS.md) (2026-12-03) and copied in
[economy-round-2.md](economy-round-2.md) and [fishing-mining.md](fishing-mining.md). Status lives in
[../STATUS.md](../STATUS.md). Tickets may be built by the cloud dev workflow (`dev-ticket.yml`, Linux, no iOS, no
Figma, no pack files): a ticket that needs one of those says how to stop.

Order: 801 · 802 · 803 (engine, any order) → 804 → 805 → 806.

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
