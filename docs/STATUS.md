# Status

**The one place for ticket status.** The PO (claude.ai) and the dev (Claude Code CLI) both update this file; ticket
specs stay in the sprint files under [plan/](plan/). Status values: `todo` → `in progress` → `in review` → `done`,
or `blocked (why)`.

Last updated: 2026-11-28 by the PO.

## Now

- **Sprint:** 3, the world simulator → [plan/sprint-03.md](plan/sprint-03.md) (milestone M1)
- **Next ticket for the CLI:** **CTL-304** Play styles: careful, casual, greedy, idle
- **Waiting on the PO:** Design Review round 1 (design doc, Design Review tab). Settle **M3** and **M8** before
  CTL-305 starts, because they set the check bands. Settle **B5** before CTL-308, and **B7** and **M10** before
  CTL-310.

## Sprint 3 tickets

| Id | Title | Depends on | Status |
|---|---|---|---|
| **Part A: the simulator** | | | |
| CTL-301 | World runner: many players on one engine, scenarios as files | — | done |
| CTL-302 | Money ledger and CSV export | 301 | done (PR #35) |
| CTL-303 | What-if overrides and sweeps (tunables as data) | 301 | done (PR #38) |
| CTL-304 | Play styles: careful, casual, greedy, idle | 301 | in review (PR #40) |
| CTL-305 | Checks: not broken, balanced, satisfying (report) | 302, 304 | todo |
| **Part B: growth rules through the simulator** | | | |
| CTL-306 | NPC supply competes on price; effective listings | 305 | todo (rewritten 2026-11-28) |
| CTL-307 | Population, ratcheting size factor, wage index, late joiners | 306 | todo (rewritten 2026-11-28) |
| CTL-308 | Animal products in the markets, Livestock XP per animal | 307 | todo (B5 may change it) |
| CTL-309 | Side jobs: flat rates, two shifts a day, wage index | 305 | todo (rewritten 2026-11-28) |
| CTL-310 | Plot leasing and crop quality from Farming level | 307 | todo (B7, M10 may change it) |
| CTL-311 | Stall upgrades: display and ice box | 307 | todo |
| CTL-312 | Brains in core:ai: payback purchases and difficulty | 308, 309, 310, 311 | todo |
| CTL-313 | AI neighbors in the world | 312 | todo |
| CTL-314 | Findings run: all scenarios, 5 years, results committed | 313, 315 | todo |
| CTL-315 | Sell a live animal at a market-based price | 308 | todo |

Suggested order: 303 → 304 → 305 → 309 → 306 → 307 → 308/310/311 → 315 → 312 → 313 → 314.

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

Open: B3–B8, M2–M6, M8–M15, N1, N2.
