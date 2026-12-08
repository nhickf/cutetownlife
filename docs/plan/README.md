# How we work

Roles:
- **PO (Claude in claude.ai, with Nhick):** owns the design doc and this backlog, writes tickets, sets priorities,
  answers questions, reviews PRs against the acceptance criteria.
- **Dev (Claude Code CLI in Android Studio, with Nhick):** picks the next ticket, builds it, opens the PR.

The design doc lives in Claude Docs, which the CLI can only search (read-only; ids in CLAUDE.md). **Every ticket carries the numbers and rules it
needs.** Round 2's economy decisions are copied in [economy-round-2.md](economy-round-2.md), the Design Review
tab's in [design-review-1.md](design-review-1.md), and fishing and mining in [fishing-mining.md](fishing-mining.md). If a ticket and the code disagree with something you believe the doc says, the ticket wins; note it under
"Questions for PO" in the PR.

## The loop (one ticket per session)

1. Open [../STATUS.md](../STATUS.md): take the ticket it names as next (or the first `todo` whose dependencies are
   `done`) and set it to `in progress` there. Its spec is in the current sprint file (see [ROADMAP.md](ROADMAP.md)).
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
   - **Placeholders for Nhick**, when the ticket needs something new on a map: each `placeholder=true` object
     dropped (map, layer, name) and what it is for. Maps are hand-made (CLAUDE.md, CTL-913): nothing else on a map changes.
6. When CI is green, set the ticket to `in review` in STATUS.md. CI's **PO review** job then reviews the PR against its ticket
   and posts one comment: a verdict per acceptance criterion, any must-fix items, answers to your questions and,
   when approved, the exact prompt for the next ticket.
7. Changes requested: fix them on the same branch and push; the review runs again. Approved: CI merges it into
   `develop` (Nhick merges the held kinds listed in CLAUDE.md), and the next session starts with the prompt from the
   review (it sets this ticket to `done` in STATUS.md first).

**Unattended:** `scripts/sprint-loop.sh` on the Mac runs this loop ticket after ticket with the CLI's
`/next-ticket` and `/fix-review` commands, until the sprint is done or something needs Nhick (it sends a macOS
notification). In that mode the ticket goes to `in review` in the PR's last commit, so no docs-only push follows.
   Questions the review can't settle go to the PO in claude.ai. In the unattended loop the automated PO
   (`/po-decide`) settles them instead, and blocked tickets too; every decision is a row in
   [DECISIONS.md](DECISIONS.md) for the PO in claude.ai to read or overrule.

## Definition of done

- Every acceptance criterion has a test (core:sim rules are pure and unit-tested; no Android/iOS needed).
- core:sim stays deterministic: only `SeededRandom`, no clock, no platform APIs, no `kotlin.random`.
- Module and dependency rules from CLAUDE.md hold; new modules use the convention plugins.
- Spotless clean, CI green on the PR.
- Public engine types have a one-line KDoc saying what they are for.
- CLAUDE.md updated when a module, rule or command changes.

## Status values

Status lives only in [docs/STATUS.md](../STATUS.md); sprint files hold the specs.

`todo` → `in progress` → `in review` → `done`. Blocked tickets: `blocked (why)`.

## Ticket ids

`CTL-<sprint><nn>`: CTL-101 is sprint 1, ticket 01.
