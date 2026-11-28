# Status

**The one place for ticket status.** The PO (claude.ai) and the dev (Claude Code CLI) both update this file; ticket
specs stay in the sprint files under [plan/](plan/). Status values: `todo` → `in progress` → `in review` → `done`,
or `blocked (why)`.

Last updated: 2026-11-28 by the PO.

## Now

- **Sprint:** 3, the world simulator → [plan/sprint-03.md](plan/sprint-03.md) (milestone M1)
- **Next ticket for the CLI:** **CTL-314** Findings run: all scenarios, 5 and 8 years, results committed
- **Waiting on the PO:** Design Review **M2** (jobs-vs-business measure; CTL-305 keeps that check advisory),
  **M6** (away rules; "idle is safe" will warn until then), **M10** (sub-roles; before any sub-role ticket). The rest
  (M4, M5, M9, M11–M15, N1, N2) have no sprint 3 ticket.

## Sprint 3 tickets

| Id | Title | Depends on | Status |
|---|---|---|---|
| **Part A: the simulator** | | | |
| CTL-301 | World runner: many players on one engine, scenarios as files | — | done (PR #34) |
| CTL-302 | Money ledger and CSV export | 301 | done (PR #35) |
| CTL-303 | What-if overrides and sweeps (tunables as data) | 301 | done (PR #38) |
| CTL-304 | Play styles: careful, casual, greedy, idle | 301 | done (PR #40) |
| CTL-305 | Checks: not broken, balanced, satisfying (report) | 302, 304 | done (PR #43) |
| CTL-317 | Back-solve: find the value that puts a check in its band | 305 | done (PR #44) |
| **Part B: growth rules through the simulator** | | | |
| CTL-316 | Design Review numbers: night order, pacing costs, slow staples, storm caps | 305 | done (PR #45) |
| CTL-306 | NPC supply competes on price; effective listings | 305 | done (PR #47) |
| CTL-307 | Population, ratcheting size factor, wage index, late joiners | 306 | done (PR #48) |
| CTL-318 | XP per action, back-solved to 110–130 a focused day | 317 | done (PR #49) |
| CTL-308 | Animal products in the markets | 307, 318 | done (PR #50) |
| CTL-309 | Side jobs: flat rates, two shifts a day, wage index | 305 | done (PR #46) |
| CTL-310 | Plot leasing, crop yields and quality from Farming level | 307, 316, 317 | done (PR #52) |
| CTL-311 | Stall upgrades: display and ice box | 307 | done (PR #53) |
| CTL-315 | Sell a live animal at a market-based price | 308 | done (PR #54) |
| CTL-319 | Shared stock on servers: real-time order, price by own hour | 305 | done (PR #55) |
| CTL-312 | Brains in core:ai: payback purchases and difficulty | 308, 309, 310, 311, 318 | done (PR #56) |
| CTL-313 | AI neighbors in the world | 312 | done (PR #57) |
| CTL-314 | Findings run: all scenarios, 5 and 8 years, results committed | 313, 315, 316, 319 | in review (PR #58) |

Suggested order: 305 → 317 → 316 → 309 → 306 → 307 → 318 → 308 / 310 / 311 → 315 → 319 → 312 → 313 → 314.

## Sprint 4 (draft, starts M2)

| Id | Title | Depends on | Status |
|---|---|---|---|
| CTL-401 | Sprite atlas: build it from the packs, fetch it into the app → [plan/sprint-04.md](plan/sprint-04.md) | — | todo |

## Design track

| Id | Title | Status |
|---|---|---|
| D3 | Calendar, market board, messages, first village map → [plan/design-03.md](plan/design-03.md) | done |
| D3+ | Map app redrawn from the real village map; map places and spawns fixed to the redone layout | in review |

## Design Review round 1 (2026-11-28): decisions so far

| Item | Decision | Tickets |
|---|---|---|
| B1 | Missing yields and costs are back-solved by the simulator from the Balancing targets; the PO approves | 317, 308, 310, 315 |
| B2 | NPC supply = clamp(D − L, 25% D, D), effective listings capped, neutral price = exactly base | 306 |
| B3 | One canonical night order; sales settle at night; weather rolled for day + 3 | 316 |
| B4 | Shared pools in real-time order; wholesale price by the buyer's own hour (+5% from 06:00, +10% from 08:00) | 319 |
| B5 | XP per action tuned to 110–130 a focused day per skill; automation 50%; 50 XP on day 1 | 318 |
| B6 | Plot action 5 min / 3 stamina; walk 1 min per 6 tiles; cast 20 / 8; shift 240 / 25; wholesale 05:00–10:00; second stall Business 6; deep sea Fishing 8; fertilizer Farming 2 | 316 |
| B7 | Fast vegetables, slow staples (rice 26 days, corn 20) | 316, 310 |
| B8 | Early harvest on a typhoon warning (60%); super typhoon at most −70%; projects never lose progress | 316, 305 |
| M1 | Side jobs: ₱280 a shift, ₱400 foreman at Labor 4, max 2 shifts a day, × town wage index | 309, 307 |
| M3 | Fairness on net worth gained since day 1; net worth definition; careful = played well; median of 5 seeds; milestones exclude purchases | 305 |
| M7 | Size factor ratchets each season from active humans; late-joiner kit | 307 |
| M8 | Money-supply alarm 25% (year 2) / 12% (year 3+); more Town projects; mastery stars in v1; 8-year scenario | 305, 314 |

Open: M2, M4–M6, M9–M15, N1, N2.
