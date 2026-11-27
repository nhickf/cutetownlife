# Sprint 3: growth rules, balance gate on (finishes M1)

> **PAUSED (2026-11-28) by the PO.** Don't start any ticket. The growth model (town, players, bots) is being
> redesigned in the design doc; sprint 3 will be rewritten from it. Wait for the PO to lift this.


**Sprint goal:** every bot passes the balance gate with no `pending PO` left. Sprint 2 built the systems, but each
bot was blocked by a missing rule (PR #28): nothing lets income grow in the first month, butchers can't sell, and
workers out-earn farmers. This sprint adds those rules, then tunes.

Same rules as sprints 1–2 (pure core:sim, deterministic, typed rejections, `Long` pesos, tunables in `Balance`).
**Each ticket removes its bot's `pendingPo` and tunes that bot into range in the same PR.** If a bot still can't
reach its range by tuning alone, the PR says why and keeps `pendingPo` with the new reason.

## PO decisions from CTL-208 (PR #28)

| # | Question | Decision |
|---|---|---|
| 1 | Butcher can't sell anything; pigs unlock too slowly | Eggs, chicken meat and pork get village demand, sell at the stall and trade at the wholesale market. Livestock XP is earned **per animal fed** (1 XP each), not per feed action. |
| 2 | How should the farmer grow? | **Lease more plots** (the doc's farm lot lease) and **quality from Farming level** (the doc: quality comes from skill). |
| 3 | How should the vendor grow? | **Stall upgrades bought with money**, on top of regulars: a display upgrade for more buyers and the ice box from the catalog. Second stall stays at Business 6. |
| 4 | Workers out-earn everyone | **One side-job shift a day.** Labor 4's "foreman pay" (already in the doc's unlocks) is +40% pay. |
| 5 | Gate on right away? | Yes, per bot, in the ticket that lands its rule. |

The principle behind 2–3 is the doc's balancing target "an upgrade pays for itself in 5–10 days of normal play".
Early growth comes from things bought with money; skills keep growing over the 3-year pace.

| Id | Title | Depends on | Status |
|---|---|---|---|
| CTL-301 | Animal products in the markets, Livestock XP per animal (butcher gate) | — | todo |
| CTL-302 | Side jobs: one shift a day, foreman pay (worker gate) | — | todo |
| CTL-303 | Plot leasing and crop quality from Farming level (farmer gate) | — | todo |
| CTL-304 | Stall upgrades and the ice box (vendor gate) | — | todo |
| CTL-305 | Bots buy upgrades by payback, 112-day report | 301, 302, 303, 304 | todo |

---

## CTL-301: Animal products in the markets, Livestock XP per animal

**Rules**
- Add to the village demand table *(tunable)*: egg 240 pieces a day, chicken_meat 25 kg, pork 35 kg. They sell at
  the stall like produce (waves, tiers, regulars) and trade at the wholesale market (normal stock 1.2 days of
  demand, same formulas).
- Feeding gives 1 Livestock XP **per animal fed** (8 chickens = 8 XP). The diminishing rule (half XP past 30
  repeats in a day) counts per animal fed.
- Remove eggs from `NotTraded`; update `StallTest` accordingly.

**Acceptance criteria**
- [ ] A stall stocked with 30 eggs at 06:00 sells eggs against egg demand; wholesale buys and sells eggs and pork.
- [ ] Feeding 8 chickens gives 8 Livestock XP (10 for the butcher, +25%).
- [ ] With 8 chickens fed daily, the butcher reaches Livestock 2 (100 XP) by about day 10.
- [ ] ButcherBot: `pendingPo` removed; mean of 5 seeds in range (week 1 ₱0 or more, days 24–30 ₱2,000–2,800).

---

## CTL-302: Side jobs: one shift a day, foreman pay

**Rules**
- A player can work **one side-job shift per day** (`ShiftAlreadyWorkedToday` rejection for a second).
- Labor 4 unlocks foreman pay: +40% on side-job pay. Order: base by level, × 1.4 at Labor 4+, × 1.15 for the
  worker's core perk, rounded half up.

**Acceptance criteria**
- [ ] A second shift on the same day is rejected; the next day it's allowed.
- [ ] Labor 4 worker: base ₱530 × 1.4 × 1.15 = ₱853.
- [ ] WorkerBot: `pendingPo` removed; week 1 ₱350–500 and days 24–30 ₱700–900 (mean of 5 seeds).

---

## CTL-303: Plot leasing and crop quality from Farming level

**Rules**
- Lease an extra plot at the Village Hall: ₱1,500 once, plus ₱150 rent per plot per season (charged on the season's
  first night, like other renewals) *(tunable)*. Up to 12 plots at the Village level. The 4 starting plots of a
  farmer are included in the 12.
- Quality: at harvest, each crop rolls silver or gold. Chance by Farming level *(tunable)*: silver 5% + 3% a level,
  gold 1% a level from Farming 3 (Farming 10 is the doc's "gold-quality harvests" unlock: gold 15% there). Silver
  sells for +25%, gold +50% (the doc's Quality rule) at the stall and the wholesale market.
- Quality is tracked per batch in the inventory, so a kg of gold tomatoes is not a kg of normal tomatoes.

**Acceptance criteria**
- [ ] Leasing the 13th plot is rejected; rent is charged per leased plot each season.
- [ ] Over 10,000 harvests at Farming 5 the silver and gold shares match the table within 1 point.
- [ ] A gold tomato sells for 1.5× a normal one at the same stall and tier.
- [ ] Payback: an extra tomato plot pays back its ₱1,500 within 5–10 days at Farming 1 in its best season (test).
- [ ] FarmerBot: `pendingPo` removed; in range (week 1 ₱300–500, days 24–30 ₱1,800–2,500).

---

## CTL-304: Stall upgrades and the ice box

**Rules** *(prices tunable)*
- **Stall display:** ₱3,000, buyer weight × 1.15 for that stall. One per stall.
- **Ice box:** ₱4,000 (from the catalog), +2 shelf days for goods in that player's stall and storage.
- Bought at the Hardware Store (08:00–18:00), 10 min, no stamina. Upgrades are owned by the player and saved.

**Acceptance criteria**
- [ ] With equal stock and tier, a stall with the display sells about 15% more of a contested wave.
- [ ] With an ice box, tomatoes last 5 days (3 + 2).
- [ ] Payback test: the display pays back within 5–10 days for a vendor selling a full morning wave.
- [ ] VendorBot: `pendingPo` removed; in range (week 1 ₱400–700, days 24–30 ₱2,000–2,800).

---

## CTL-305: Bots buy upgrades by payback, 112-day report

**Scope**
- One shared rule for every bot: buy an upgrade (plot, display, ice box, animals) when its expected payback is
  5–10 days or less and the bot keeps a week of costs in cash.
- The report adds a full-year run (112 days) per bot: cash on the last day, upgrades bought, skill levels reached.
  It prints, it doesn't gate (year targets come with the M2 tuning).
- Bots may use savings when they hold cash they won't spend for a season.

**Acceptance criteria**
- [ ] All four gates still pass with the shared purchase rule.
- [ ] The year report prints and a test pins its determinism per seed.
- [ ] No bot's net worth after 112 days is more than 3× another's (the doc's multiplayer fairness target, used
  here as a warning line in the report, not a gate).
