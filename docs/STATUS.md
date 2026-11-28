# Status

**The one place for ticket status.** The PO (claude.ai) and the dev (Claude Code CLI) both update this file; ticket
specs stay in the sprint files under [plan/](plan/). Status values: `todo` → `in progress` → `in review` → `done`,
or `blocked (why)`.

Last updated: 2026-11-28 by the PO (Design Review round 1: all 8 blockers plus M1, M3, M7 and M8 decided).

## Now

- **Sprint:** 3, the world simulator → [plan/sprint-03.md](plan/sprint-03.md) (milestone M1)
- **Next ticket for the CLI:** **CTL-305** Checks (now with the M3 and M8 definitions and bands)
- **Waiting on the PO:** nothing blocks the CLI. Still open in the Design Review: M2, M4–M6, M9–M15, N1, N2
  (M10 may change CTL-310). The PO approves the back-solved numbers (B1, B5, B7) as their PRs land.

## Sprint 3 tickets

| Id | Title | Depends on | Status |
|---|---|---|---|
| **Part A: the simulator** | | | |
| CTL-301 | World runner: many players on one engine, scenarios as files | — | done |
| CTL-302 | Money ledger and CSV export | 301 | done (PR #35) |
| CTL-303 | What-if overrides and sweeps (tunables as data) | 301 | done (PR #38) |
| CTL-304 | Play styles: careful, casual, greedy, idle | 301 | done (PR #40) |
| CTL-305 | Checks: not broken, balanced, satisfying (report) | 302, 304 | todo (M3, M8 added 2026-11-28) |
| **Part B: growth rules through the simulator** | | | |
| CTL-306 | NPC supply competes on price; effective listings | 305 | todo (rewritten 2026-11-28) |
| CTL-307 | Population, ratcheting size factor, wage index, late joiners | 306 | todo (rewritten 2026-11-28) |
| CTL-308 | Animal products in the markets, Livestock XP per animal | 307, 317 | todo (XP from CTL-317) |
| CTL-309 | Side jobs: flat rates, two shifts a day, wage index | 305 | todo (rewritten 2026-11-28) |
| CTL-310 | Plot leasing and crop quality from Farming level | 307 | todo (M10 may change it) |
| CTL-311 | Stall upgrades: display and ice box | 307 | todo |
| CTL-312 | Brains in core:ai: payback purchases and difficulty | 308, 309, 310, 311, 319 | todo |
| CTL-313 | AI neighbors in the world | 312 | todo |
| CTL-314 | Findings run: all scenarios, 5 years, results committed | 313, 315 | todo |
| CTL-315 | Sell a live animal at a market-based price | 308 | todo |
| **Part C: rule fixes from Design Review round 1** | | | |
| CTL-316 | Night order and the weather queue (B3) | 305 | todo |
| CTL-317 | XP per action tuned per skill (B5) | 318 | todo |
| CTL-318 | Plot stamina and slow staple crops (B6, B7) | 316 | todo |
| CTL-319 | Storm loss cap and early harvest (B8) | 316 | todo |

Suggested order: 305 → 316 → 318 → 319 → 317 → 309 → 306 → 307 → 308/310/311 → 315 → 312 → 313 → 314.

## Design track

| Id | Title | Status |
|---|---|---|
| D3 | Calendar, market board, messages, first village map → [plan/design-03.md](plan/design-03.md) | in progress |

## Design Review round 1 (2026-11-28): decisions so far

| Item | Decision | Tickets |
|---|---|---|
| B1 | Missing yields and costs are back-solved by the simulator from the Balancing targets; the PO approves | 308, 310, 315 |
| B2 | NPC supply = clamp(D − L, 25% D, D), effective listings capped, neutral price = exactly base | 306 |
| M1 | Side jobs: ₱280 a shift, ₱400 foreman at Labor 4, max 2 shifts a day, × town wage index | 309, 307 |
| M7 | Size factor ratchets each season from active humans; late-joiner kit | 307 |
| B3 | Sales settle at night; one canonical night order; 3-day weather queue | 316 |
| B4 | Servers: shared stock in real-time order, price by the buyer's own hour | later (M4) |
| B5 | Per-action XP tuned per skill (110–130 a focused day); day-1 bonus; automation 50% | 317, 308 |
| B6 | One source for costs and unlocks; plot actions 5 min / 3 stamina | 318 |
| B7 | Fast vegetables, slow staples (rice 26 days, corn 20) | 318 |
| B8 | Super typhoon ≤ 70%; early harvest 60% at ≥ 50% growth; projects never set back | 319 |
| M3 | Fairness on net worth gained since day 1; net worth definition; median of 5 seeds | 305 |
| M8 | Money alarm 25% (year 2) / 12% (year 3+); more Town projects; mastery stars in v1; 8-year scenario | 305 |

Open: M2, M4–M6, M9–M15, N1, N2.
