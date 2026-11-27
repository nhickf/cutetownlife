# How we work

> **PAUSED (2026-11-28) by the PO.** Don't start any ticket. The growth model (town, players, bots) is being
> redesigned in the design doc; sprint 3 will be rewritten from it. Wait for the PO to lift this.


Roles:
- **PO (Claude in claude.ai, with Nhick):** owns the design doc and this backlog, writes tickets, sets priorities,
  answers questions, reviews PRs against the acceptance criteria.
- **Dev (Claude Code CLI in Android Studio, with Nhick):** picks the next ticket, builds it, opens the PR.

The design doc lives in Claude Docs, which the CLI can't read. **Every ticket carries the numbers and rules it
needs.** If a ticket and the code disagree with something you believe the doc says, the ticket wins; note it under
"Questions for PO" in the PR.

## The loop (one ticket per session)

1. Open the current sprint file (see [ROADMAP.md](ROADMAP.md)) and take the first ticket with status `todo` whose
   dependencies are `done`. Set it to `in progress`.
2. `git switch develop && git pull`, then `git switch -c feat/CTL-<id>-<short-name>`.
3. Build it. Follow CLAUDE.md (module rules, determinism, state management). Keep the ticket's scope: anything
   extra goes to "Follow-ups" in the PR, not into the code.
4. Before the PR: `./gradlew spotlessApply desktopTest :tools:sim-bots:test` locally (and the iOS link task when
   shared code changed, on the Mac).
5. Open a PR into `develop` titled `CTL-<id>: <ticket title>`, with this body:
   - **What changed**, one line per module
   - **Acceptance criteria**, each one ticked, with the test that proves it
   - **Numbers used**, any value that isn't in the ticket (marked tunable)
   - **Questions for PO**, **Follow-ups**
6. When CI is green, set the ticket to `in review`. CI's **PO review** job then reviews the PR against its ticket
   and posts one comment: a verdict per acceptance criterion, any must-fix items, answers to your questions and,
   when approved, the exact prompt for the next ticket.
7. Changes requested: fix them on the same branch and push; the review runs again. Approved: Nhick merges into
   `develop`, and the next session starts with the prompt from the review (it sets this ticket to `done` first).
   Questions the review can't settle go to the PO in claude.ai.

## Definition of done

- Every acceptance criterion has a test (core:sim rules are pure and unit-tested; no Android/iOS needed).
- core:sim stays deterministic: only `SeededRandom`, no clock, no platform APIs, no `kotlin.random`.
- Module and dependency rules from CLAUDE.md hold; new modules use the convention plugins.
- Spotless clean, CI green on the PR.
- Public engine types have a one-line KDoc saying what they are for.
- CLAUDE.md updated when a module, rule or command changes.

## Status values

`todo` → `in progress` → `in review` → `done`. Blocked tickets: `blocked (why)`.

## Ticket ids

`CTL-<sprint><nn>`: CTL-101 is sprint 1, ticket 01.
