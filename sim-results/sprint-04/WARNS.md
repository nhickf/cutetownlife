# Sprint 4: what moved since sprint 3, what still warns

From the checks tables and Findings sections in this folder (CTL-409, 5 years × 5 seeds unless it says 8 years).
Each cause is a read, marked "traced" where it was measured and "likely" or "unknown" where it wasn't. No defaults
change in CTL-409; the proposals at the end wait for the PO.

## Verdicts that changed since `sim-results/sprint-03`

`butcher-low-cash` and `events-all` are new scenarios (no sprint 3 table). Four checks are new since sprint 3 and
have no old verdict: Income in every event (warns in all 18), Prices recover after events (passes in all 18: slowest
1 day), Things to spend on (warns in all 18) and Trade between players (warns in all 18). Money supply went from warn
to **report** in all 16 old scenarios: the settled CTL-407 rule (report-only), not a change in the economy.

| Scenario | Check | Sprint 3 | Sprint 4 | Measured then → now | Cause |
|---|---|---|---|---|---|
| `solo`, `solo-8y`, `solo-easy`, `solo-projects`, `la-nina`, `server-4`, `server-8`, `styles-farmer`, `styles-vendor` | No losing role | warn | pass | solo −₱4,947 → ₱7,854 (server-4 −₱5,577 → ₱10,281) | Traced: E1 (CTL-402) gives the butcher its permit and a ₱1,000 piglet, so its first season no longer loses. The median of seeds passes; single seeds still lose a season to an animal disease (below). |
| `server-4-live`, `solo-live` | No debt spiral | warn | pass | 19 seasons → 0 | Likely: the cheaper piglet and the feed reserve (CTL-402, CTL-403) keep the live-selling butcher out of debt; it still loses money (No losing role warns there). |
| `styles-vendor` | No debt spiral | pass | warn | 0 → 19 seasons, p4 VENDOR/IDLE | Traced (idle stall rent below): the idle vendor pays ₱100 rent on nights it doesn't play, with ₱2,000 to start (E1, was ₱6,000) instead of a cushion. |
| `styles-vendor` | Idle is safe | pass | warn | most debt ₱0 → ₱55,736 | The same idle vendor (expected to warn until Design Review M6, away rules). |
| `idle-server` | Tycoon pace | pass | warn | careful 3.4 y → 4.2 y | Likely: round 2's sinks (land tax, upkeep, the board fee) and the 12% wholesale spread slow the careful farmer. Not traced. |
| `styles-farmer` | Casual welcome | pass | warn | 57% → 50% (just under the 50% band once rounded) | Unknown: the casual farmer's year-1 net worth against the careful one's; not traced. |

## What still warns (5 years)

| Check | Where | Measured | Band | Read of the cause |
|---|---|---|---|---|
| Money supply (report) | all 18 | year 2 25–56%, year 3+ 15–21% | ≤ 25% / ≤ 12% | Settled report-only (CTL-407): no land tax in 0.5–3% reaches the band. Up 4–14 points in year 2 since sprint 3 in most scenarios. Likely: the household budget (E5) and festival days put more money in buyers' hands. Not traced. |
| No runaway player | 17 of 18 | 3.8–11.5×, ∞ in 8 | ≤ 3.0× | Mostly finite now (sprint 3: ∞ in 15): the butcher no longer starts below ₱0 gained (E1). Likely the worker's flat pay as the bottom (see Roles even). ∞: a player who gains ≤ ₱0 (the 11:00 vendor in `clock-skew`, idle players, the live butcher, latejoin's day-30 joiners). |
| No losing role | `clock-skew`, `server-4-live`, `solo-live` | −₱3,043 to −₱3,508 | ≥ ₱0 | The 11:00 vendor (never buys, pays rent), the live-selling butcher's first season (both by scenario design; CTL-315). |
| No exploit | `clock-skew`, `styles-vendor` | 2.12×, 3.74× | ≤ 2.0× | As sprint 3: the 05:00 vendor against late ones; the neighbor farmer (₱2,625/h) against 5 vendors on one market. |
| No debt spiral | `clock-skew`, `idle-server`, `styles-vendor` | 19–20 seasons | ≤ 1 | The 11:00 vendor; the idle butcher; the idle vendor. All three pay stall rent on an empty stall (below). |
| Same brain, any seat | `clock-skew`, `idle-server`, `latejoin` | 109%, 18%, 14% | ≤ 10% | As sprint 3: by design (delays), idle days drawn per actor, joiners arriving up to day 99. |
| Roles even | 15 | 87–94% off (184% in `styles-vendor`) | ±20% | As sprint 3: the worker's flat shift pay (₱119–165/h) against business income (₱1,060–1,830/h). The butcher moved closer to farmer and vendor (₱1,066/h against ₱1,385 and ₱1,455 in solo; sprint 3: ₱861, ₱1,790, ₱2,255). |
| Jobs vs business | 15 | 8–11% | 55–85% (advisory) | The same; advisory until M2. Sprint 3: 6–12%. |
| Early targets | 18 | solo: farmer ₱612 / ₱1,117, vendor ₱1,105 / ₱1,900, butcher −₱675 / ₱1,220, worker ₱644 / ₱892 | checks.json | The `pendingPo` texts in `Main.kt` (CTL-402) still hold: farmer week 1 over and days 24–30 under (the 12% spread), vendor week 1 over, butcher stocking its barn in week 1. latejoin reads ₱0 (joiners are measured from day 1, as in sprint 3). |
| Skill pace | 17 | L5 day 28, L8 day 147, farmer wet XP 61% (solo) | L5 25–35, L8 150–185, wet ≥ 80% | As sprint 3: L8 a few days early, the farmer's Rainy/Typhoon XP. |
| Focused XP a day | 17 | farmer 208–225 XP/day | 110–130 | As sprint 3 (one-role 215 then): the farmer's XP per plot with 10 plots. Other roles in band. |
| AI fair | 13 | farmer +23% to +54% | ±15% | As sprint 3: neighbors act first each day, so the neighbor farmer sells first. |
| Steady progress | 18 | 14–54 drops | 0 | As sprint 3; with events off solo goes 15 → 14 and server-4 22 → 19 (below): the drops aren't the events. |
| Something to look forward to | 18 | solo: years 1–2 21 d, longest 362 d | ≤ 14 d, ≤ 28 d | As sprint 3: after the plots and the tier 2 tools, nothing new for about a year. Likely the house upgrade comes late (careful buys at 1.5× its price); not traced. |
| Bad luck hurts, doesn't ruin | 18 | storms 5.5–43.1 good days | ≤ 2.0 (3.0 super) | Worse with board posting on (below). Single storms with a small "good day" make big ratios (solo seed 1: 359.5). |
| Tycoon pace | 18 | careful not reached in 5 y (idle-server 4.2 y) | 2.5–3.5 y | Sprint 3: 5.0 y (server-4). Likely round 2's sinks and spread; the 8-year run says when (below). |
| Income in every event | 18 | lowest −₱2,441 to −₱2,968 | > ₱0 | As PR #76: one-day festival and inflation windows land on butchers' and farmers' buying days, and the affected butcher in a disease can't sell its meat. The season measure below shows only the disease costs anyone a season. |
| Things to spend on | 18 | lowest 1–3% | ≥ 40% from year 2 | As CTL-407: the price ladder runs out after year 1 (plots, display, ice box, tools, house 1), and upkeep is small next to income. |
| Trade between players | 18 | 0–4.0% | ≥ 15% from season 3 | Below. |

## The CTL-409 measures

### Stall display payback (PO decision on PR #62)

`display-payback.txt`: a vendor alone (solo vendor game, the vendor brain, its own purchases off), with the display
from day 1 against without, gained net worth.

| Window | Extra a day (median of 5 seeds) | Payback at ₱3,000 | Price for 5–10 days |
|---|---|---|---|
| Days 1–28 | ₱46 | 65 days | ₱231–₱461 |
| Days 1–112 | ₱35 | 86 days | ₱174–₱348 |

Outside CTL-311's 5–10 days. In its first week the display is a net loss (−₱32 a day on seed 1): the extra sales go
into more stock the next day (effective listings, 1.5× yesterday's sales). Under `stallCap` 35 a lone vendor sells
most of what it shows, so 15% more buyer weight adds few sales; `UpgradesTest`'s 5–10 days is a stall showing every
good at the cap in contested waves, which the vendor brain doesn't do. The payback is the price over a gain the price
doesn't change, so the back-solve is the division (no `--solve` needed): **₱350** puts it at 7.5 days over season 1.

### Idle stall rent (PO decision on PR #63)

Nights a player paid stall rent with nothing on the stall when the night began, pooled over the seeds.

| Role | Typical | Over 5% of nights | Seasons ended in debt with one |
|---|---|---|---|
| Butcher (careful) | 3.8–4.8% (worst seat 3.9–6.3%) | `la-nina` 7.6% | 0 |
| Vendor (careful) | 0.8–1.9% | none | 0 |
| Vendor, 11:00 start (`clock-skew` p4) | 100% | yes | 100 (every season, every seed) |
| Vendor, idle style (`idle-server`, `styles-vendor`) | 57%, 23% of the role's nights (worst seat 86–100%) | yes | 96 in `styles-vendor` |
| Butcher, idle style (`idle-server`) | 100% | yes | 95 |
| Farmer, worker | 0 (no stall) | no | 0 |

The careful butcher crosses 5% in `la-nina` (more storm days with nothing ready), and three seats (late, idle) pay
rent on an empty stall every night and end seasons in debt. There is no action to give a stall up or skip a night,
so a brain can't avoid it. **Follow-up proposed** (below).

### Corn spoiled next to feed (PO decision on PR #64)

No butcher held corn in any scenario: corn came in 0 kg, eaten as feed 0 kg, spoiled next to feed 0 kg (0%). No
farmer brain grows corn, and the butcher never bought it, so the corn rule (CTL-404) never fired; likely wholesale
corn never cost less than the feed store (not traced). Only vendors held corn (bought wholesale to sell:
`clock-skew` 73,120 kg, `styles-vendor` 31,697 kg; 0–22 kg spoiled, never next to feed). Under 5%: **feed stays
first, no ticket**. Corn as feed is unused in play today.

### Events per kind and role (PO decision on PR #76)

Each `checks.txt` has the table: per kind and role, the careful players' net over the season each event starts in,
the same seasons with events off, and `event_income`'s window. Every season a careful player lost is listed with
the events in it. Across the 18 scenarios:

- **The affected butcher in an animal disease** loses its season, and is positive in the same season with events off:
  solo 1 of 5 seeds (−₱301), server-4 2 (−₱1,117, −₱1,880), server-8 1 (−₱6,768), solo-easy 2 (−₱320, −₱7,082),
  la-nina 1 (−₱3,783), latejoin 2 (−₱6,768, −₱6,895), events-all 2 (−₱5,066, −₱5,191), butcher-low-cash and
  solo-projects 1 each. The only event that costs a careful player a season by the doc's rule.
- **The live-selling butcher** (`solo-live`, `server-4-live`) loses most seasons with events on and off alike
  (CTL-315's spiral, now without debt); a fuel hike turns a few of its small positive seasons negative.
- **The 11:00 vendor** (`clock-skew`) loses every season, events or not (by design).
- No other kind (fuel hike, conflict, drought, bumper harvest, festival, inflation) costs any other careful player a
  season. Festivals and inflation show up in the losing list only because they fall in every season.
- `event_income`'s window stays negative for one-day festivals and inflation on butchers and farmers (the window is
  a buying day), as PR #76 found.

**Back-solved lever:** the disease's length, `eventDays.ANIMAL_DISEASE` (14 days now), on `solo` and `server-4`, 5
seeds, events on:

| Disease days | solo: seeds losing a season | server-4: seeds losing a season |
|---|---|---|
| 14 (default) | 1 (−₱301) | 2 (−₱1,117, −₱1,880) |
| 12 | 1 (−₱301) | 2 |
| 10 | 1 (−₱768) | 2 (−₱1,117, −₱1,561) |
| 9 | 1 (−₱768) | 2 |
| 8 | 0 | 1 (−₱1,561) |
| **7** | **0** (lowest ₱6,496) | **0** (lowest ₱5,029) |

`diseaseAffectedPercent` only changes how often a butcher is hit, not what a hit costs, so it can't stop a season
loss. At 7 days, the other seven scenarios where an affected butcher lost a season (`events-all`, `la-nina`,
`latejoin`, `server-8`, `solo-easy`, `butcher-low-cash`, `solo-projects`) have no careful losing season either: the
affected butcher's lowest season is ₱5,505 to ₱16,530, and No losing role passes on every seed. Proposal: **7 days**
(see the PR; no default changed).

### Events on and off, per seed (PO decision on PR #80)

| Scenario | No losing role, events on (seeds 1–5) | Events off | Steady progress on | Off |
|---|---|---|---|---|
| `solo` | ₱8,223, ₱7,854, ₱5,864, −₱301, ₱8,223 | ₱8,959, ₱7,854, ₱10,491, ₱8,750, ₱8,730 | 13, 14, 16, 15, 21 | 11, 13, 14, 15, 16 |
| `server-4` | ₱10,281, ₱10,281, −₱1,880, −₱1,117, ₱10,281 | ₱10,281, ₱10,281, ₱8,462, ₱9,317, ₱10,281 | 17, 25, 22, 21, 30 | 18, 14, 19, 24, 19 |
| `server-8` | ₱10,098, −₱6,768, ₱9,737, ₱10,098, ₱10,062 | ₱10,062, ₱8,346, ₱9,359, ₱10,062, ₱10,062 | 42, 45, 42, 46, 40 | 38, 40, 38, 44, 35 |

With events off No losing role passes on every seed; each losing seed with events on is the disease-affected
butcher. Steady progress warns either way; events add 1–3 drops at the median.

### Bad luck with board posting on and off (PO decision on PR #88)

Storms / super typhoons, good days lost (worst landfall), per seed:

| Scenario | Posting on (seeds 1–5) | Posting off (`brainOrderDays` 0) |
|---|---|---|
| `solo` | 359.5/6.7, 8.0/2.6, 52.2/20.4, 17.1/6.0, 10.3/8.5 (median 17.1/6.7) | 29.4/29.4, 9.0/5.9, 9.3/36.4, 6.3/6.0, 6.0/3.4 (median 9.0/6.0) |
| `server-4` | 11.9/30.4, 10.6/44.3, 6.0/6.3, 6.0/6.2, 28.5/9.8 (median 10.6/9.8) | 6.0/7.4, 6.0/6.0, 6.0/6.0, 12.2/6.0, 7.1/8.0 (median 6.0/6.0) |

Posting makes the storm measure worse in both (it warns either way). Likely: a board sale pays the night it's
filled, not the day of the harvest, so a farmer's daily income gets lumpier and a storm's "good day" baseline (the
median of the 14 days before) and the days after it swing more. Not traced. No switch is needed beyond
`brainOrderDays` 0, which this PR adds for the off runs (default 2, unchanged).

### Trade between players (PO decision on PR #88)

Share of business income from season 3 (median of seeds) and pesos traded, 5 years:

| Scenario | Share | Traded | | Scenario | Share | Traded |
|---|---|---|---|---|---|---|
| `solo` | 1.0% | ₱52,896 | | `server-4` | 0.8% | ₱51,895 |
| `solo-easy` | 1.0% | ₱50,199 | | `server-4-live` | 0.8% | ₱51,895 |
| `solo-hard` | 0.7% | ₱38,506 | | `server-8` | 2.1% | ₱263,984 |
| `solo-projects` | 0.5% | ₱32,434 | | `latejoin` | 1.8% | ₱221,460 |
| `solo-live` | 1.1% | ₱53,597 | | `idle-server` | 1.2% | ₱103,344 |
| `la-nina` | 0.7% | ₱34,983 | | `styles-farmer` | 1.2% | ₱91,662 |
| `events-all` | 1.0% | ₱52,305 | | `styles-vendor` | 4.0% | ₱486,806 |
| `butcher-low-cash` | 1.0% | ₱52,474 | | `clock-skew`, `one-role` | 0% | ₱0 (no farmer, or no vendor) |

Under 5% in `server-4` and `server-8`, so the choice between (a) farmers planting for the vendors' demand and (b)
vendor buy orders goes to Nhick and the PO. The per-good evidence (units over the run, all seeds):

| Good | server-4: farmers grew | vendors sold at stalls | off the board | server-8: farmers grew | vendors sold | off the board |
|---|---|---|---|---|---|---|
| cabbage | 144,625 | 13,466 | 2,917 | 152,300 | 32,364 | 16,437 |
| eggplant | 72,233 | 23,325 | 4,033 | 76,922 | 63,327 | 10,125 |
| tomato | 126,325 | 31,901 | 3,712 | 143,418 | 77,737 | 20,121 |
| rice | 29,558 | 863 | 206 | 19,568 | 1,450 | 178 |
| pork | 0 | 43,705 | 0 | 0 | 83,245 | 0 |
| chicken meat | 0 | 22,500 | 0 | 0 | 47,650 | 0 |
| egg / corn | 0 | 75 / 0 | 0 | 0 | 0 / 150 | 0 |

- Farmers already grow every vegetable the vendors sell, 1.2–34× over: (a) has little to add on *what* is grown.
  The board supplies 12–24% of the vendors' sales of a vegetable in server-4 and 12–51% in server-8; the rest the
  vendors buy wholesale.
- About half the vendors' units are meat (pork, chicken), which no player posts (only farmer brains post on the
  board); the vendors buy it wholesale. Vendor buy orders (b) are the only path for that half.
- Rough ceiling (units, not pesos): if every vegetable the vendors sold came off the board, server-4's share would
  be about 0.8% × 69.6k / 10.9k ≈ 5%, server-8's about 2.1% × 174.9k / 46.9k ≈ 8%. Farmers' wholesale sales of the
  surplus keep the denominator large, so 15% needs the meat or a smaller farm surplus.

## 8 years (`8y/`)

Every scenario for 8 years × 5 seeds (checks only). Against the 5-year tables, one verdict changes: `latejoin` Same
brain, any seat passes at 8 years (14% → 8%: the joiners catch up). Against sprint 3's own 8-year run (`solo-8y`):
No losing role warn → pass (−₱4,947 → ₱6,713) and Money supply warn → report; nothing else moved.

| Check | 8 years | Read |
|---|---|---|
| Tycoon pace | careful ₱1,000,000 at 5.9–7.2 y (solo 6.6 y, server-4 6.1 y, server-8 5.9 y; idle-server 4.2 y; clock-skew never); casual 7.7 y in styles-farmer | Band 2.5–3.5 y. Sprint 3's solo-8y: 5.7 y. Likely round 2's sinks and the 12% spread; slower by about a year. |
| Something to look forward to | longest gap 350–471 d (solo 471 d; sprint 3 476 d) | As at 5 years: nothing to buy for more than a year once the ladder runs out. |
| Steady progress | solo 31, server-4 41, server-8 72 drops | Grows with the years (each season against the one a year back). |
| AI fair | farmer +59% (server-4), +71% (solo) | Wider than at 5 years: the neighbor farmer's lead (acting first) compounds. |
| Trade between players | 0–3.7%: solo 0.8% (₱70,512), server-4 0.6% (₱80,340), server-8 1.9% (₱430,801), latejoin 1.9%, styles-vendor 3.7% (₱810,166), clock-skew and one-role 0% | Lower than at 5 years in most: farm output grows with plots and levels while the vendors' demand doesn't. Under 5% in server-4 and server-8 at both lengths. |
| Money supply (report) | year 2 38%, year 3+ 16–17% (solo, server-4, server-8) | As at 5 years. |
| Bad luck | solo storms 52.2 good days, server-4 11.0, server-8 18.9 | Warns, as at 5 years. |

Every other check reads as at 5 years (`8y/<scenario>/checks.txt`).
