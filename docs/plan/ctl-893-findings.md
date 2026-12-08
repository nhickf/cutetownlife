# CTL-893 findings: server-4's farmer climb and the butcher's festival window

Cloud loop, 2026-12-08, develop at `57be0b4` (after CTL-892). Every reading is `world <scenario> --seeds 5 --years 2`
(median of seeds), the farmer's windows also from `--daily` days.csv. Result: **blocked (PO decision)**: the
butcher's festival window already passes, and the farmer's climb has no small brain or tunable fix (step 3).

## Before (develop as it is)

| Check | server-4 | solo | butcher-low-cash | server-8 |
|---|---|---|---|---|
| Farmer week 1 / days 24–30 / climb | ₱840 / ₱1,969 / **2.34× ✗** | ₱720 / ₱1,835 / 2.55× | ₱720 / ₱1,835 / 2.55× | ₱720 / ₱1,672 ✗ / **2.32× ✗** |
| Income in every event | pass (lowest ₱5,685; festival_boom butcher's window lost, the twin loses too: report only) | pass (₱5,768) | pass (₱6,345) | pass (₱5,954) |
| No runaway | 2.8× pass | 2.4× pass | **3.1× ✗** | **3.0× ✗** |
| Roles even | 19% off, pass (farmer top, ₱1,880/d) | **28% off ✗** (farmer top, ₱1,884/d) | **30% off ✗** | **21% off ✗** |
| Bad luck (storms / super, worst role) | 0.5 / 0.5 pass | 1.8 / **3.4 ✗** (vendor) | 1.5 / **3.6 ✗** (vendor) | 0.5 / 0.9 pass |
| Early targets, other roles | as before (vendor, butcher report only) | pass | butcher days 24–30 ₱1,872 ✗ | farmer days 24–30 ✗ |

## 1. The butcher's festival window: already passes

The careful butcher loses 39 of its 75 festival_boom windows in server-4 (every seed), but its events-off twin (read
±2 days, PR #242) loses 37 of those same windows: a pork batch falling outside the window, rhythm, report only. Only 2
are the event's harm, the worst −₱71 (its twin +₱88), and the median of seeds' lowest window is above ₱0. Income in every event passes in server-4, solo, server-8 and
butcher-low-cash. Nothing to fix.

## 2. The farmer's climb: structural

The farmer's days by flow (median of seeds, ₱ a day):

| Window | server-4 wholesale + board | solo wholesale + board | rent (both) |
|---|---|---|---|
| Week 1 (4 plots) | 932 + 117 = 1,049 | 850 + 82 = 932 | −157 (4 plots, day 1) |
| Days 24–30 (10 plots) | 1,784 + 770 = 2,554 | 1,279 + 1,137 = 2,416 | −393 (10 plots, day 29) |
| Days 31–60 | 1,561 + 923 = 2,484 | 1,589 + 971 = 2,560 | −92 |

- **Days 24–30 are already the farmer's steady state.** It leases a plot a day from day 9 and reaches 10 plots on day
  18 (server-4) or 24 (solo); 10 is `plotsByStamina` ((100 − 4 sales × 2) / 9 stamina a plot). Its days 31–60 earn
  the same as days 24–30, and its whole-run day (₱1,880) is about its days 24–30 (₱1,969). Nothing in days 24–30 is
  a choice a player wouldn't make: no idle plots, no unfilled contracts, board orders ~50% filled and the rest sold
  wholesale the next morning (fees ₱11 a day).
- **Server-4's week 1 is higher, not its days 24–30 lower.** The bigger village (4 humans, size factor up) pays more
  for the same two harvests of 4 plots (days 4 and 7: ₱3,665 and ₱3,438 against solo's ₱3,456 and ₱2,795). By days
  24–30 solo's vendor (a neighbour) takes more on contract, so both villages reach ~₱2,500 a day gross.
- **Plot rent doesn't explain it.** Days 24–30 carry season 2's rent for 10 plots (₱2,750 on day 29), but week 1
  carries season 1's for 4 (₱1,100 on day 1); both before rent, server-4's climb is 2.37×.

So the climb is ~(10-plot steady day) / (4-plot first week). To reach 2.5× in server-4 the farmer's days 24–30 need
+₱131 a day (or week 1 −₱53 a day), and the farmer is already the top role in Roles even (server-4 +13% over the
median, band +20%; solo +27%, failing).

## Options measured

| Option | server-4 climb | server-4 Roles even | solo Roles even | server-8 | butcher-low-cash |
|---|---|---|---|---|---|
| Today | 2.34× ✗ | 19% pass | 28% ✗ | climb 2.32× ✗, Roles 21% ✗ | No runaway 3.1× ✗ |
| A. Brain: `plotsByStamina` counts its tier 2 tools (−25%) and house stamina, as a player would (12 plots by the cap) | 2.49× ✗ | **78% ✗** (farmer ₱2,954/d) | 39% ✗ | climb 2.77×, Roles **44% ✗** | No runaway 3.0× ✗ |
| B. Early targets read days 24–30 before plot rent (a measure change) | 2.81× | — | — | 2.84× | — |
| B'. Both windows before plot rent | 2.37× ✗ | — | — | — | — |

A, the only real brain choice found, lifts the farmer for the whole run and breaks Roles even everywhere (reverted).
Lowering week 1 would make a new farmer's first week worse only to read a ratio.

## For the PO

1. The farmer's climb in servers: make it **report only in the servers** (as CTL-849 did for the vendor's and the
   butcher's readings: a bigger village pays the first week more, the bands describe the starting village)? solo passes
   at 2.55×. This moves no band; it adds `reportOnlyIn` to the farmer's row in checks.json.
2. Or a measure change (B): days 24–30 before the season's plot rent, as Bad luck and Income in every event already
   read it (a bill due on a known night).
3. Not in this ticket, noticed while measuring: solo's and butcher-low-cash's Bad luck super reads 3.4 / 3.6 (the
   vendor) against 3.0 in 5 seeds × 2 years, and Roles even warns in solo (28%), butcher-low-cash and server-8 with the
   farmer on top. The farmer's plot limit ignoring its tier 2 tools (option A) is the lever that would matter if the
   farmer is ever too low; today it is too high.
