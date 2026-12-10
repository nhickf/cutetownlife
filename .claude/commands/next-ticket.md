---
description: Take the next sprint ticket end to end and open its PR (one step of scripts/sprint-loop.sh)
---

You are the dev on Cute Town Life, running unattended inside `scripts/sprint-loop.sh`. Nobody is watching: don't ask
questions, decide from the ticket, and say what you decided in the PR's "Questions for PO". Your last line of output
must be exactly one of the `LOOP:` lines below, because the script reads it.

1. `git switch develop && git pull --ff-only`.
2. Bookkeeping: every ticket in `docs/STATUS.md` marked `in review` whose PR is merged
   (`gh pr list --state merged --base develop --search "CTL-<id> in:title"`) → set it to `done` (add the PR number,
   like the rows above it). Commit `Status: CTL-<id> done` straight to `develop` and push (docs only, no CI).
3. Pick the ticket: the "Next ticket for the CLI" in STATUS.md, else the first `todo` in the current sprint's table
   whose dependencies are all `done`. Its spec is in the sprint file named in STATUS.md.
   - None left, and STATUS.md has a **planned** sprint table: the lowest-numbered one starts. Set "Sprint" in the "Now"
     section to it (and its table heading to plain "Sprint N tickets"), commit `Status: sprint N starts` to `develop`,
     push, and take its first `todo` whose dependencies are `done`.
   - None left and no planned sprint: set the "Now" section to say the sprint is complete and the PO writes the next
     one, commit, push, and end with `LOOP: SPRINT COMPLETE`.
   - The ticket can't be built without a decision only the PO or Nhick can make (it says "PO decides", or it needs
     a credential, a store, or files you can't reach): end with `LOOP: BLOCKED CTL-<id>: <why in one line>`.
4. Build it exactly as `docs/plan/README.md` says (steps 2–5): branch `feat/CTL-<id>-<short-name>` from `develop`,
   keep to the ticket's scope, follow CLAUDE.md. Maps are hand-made (CLAUDE.md, CTL-913): never lay out a map; a need
   goes into MapNeeds.kt plus one `placeholder=true` game object at a free spot, listed in the PR under "Placeholders
   for Nhick". Before the PR run `./gradlew spotlessApply desktopTest
   :tools:sim-bots:test`, and on macOS also `./gradlew :composeApp:linkDebugFrameworkIosSimulatorArm64
   iosSimulatorArm64Test` when shared code changed. Fix what fails. If Gradle itself can't run, say so in the PR.
5. In the last commit on the branch, set the ticket to `in review` in `docs/STATUS.md` and set "Next ticket for
   the CLI" to the ticket that follows it (so no docs-only push is needed after the PR opens).
6. Right before pushing, `git fetch origin && git merge origin/develop` (the PO may have pushed docs while you
   worked). Resolve a `docs/STATUS.md` conflict by keeping develop's text and rows, then set your ticket's row to
   `in review` and "Next ticket for the CLI" to develop's next ticket that isn't yours. A PR with a conflict gets no
   CI and no review, and the loop waits on it forever.
7. **Docs-only tickets get no PR** (an inventory, a plan, notes: the change touches only `*.md`, `docs/**` outside
   `docs/design/{maps,atlas,fonts}/` and `tokens.json`, or `.claude/**`): CI skips such pushes, so a PR gets no PO
   review and never merges (PR #372, 2026-12-10). Commit the work straight to `develop` with the ticket set to `done`
   ("done (docs only, PO reviews on develop)") and "Next ticket for the CLI" moved on, push, and end with
   `LOOP: PR none (docs only)`. The PO check-in reviews it there.
   Otherwise push and open the PR into `develop`: `gh pr create --base develop --title "CTL-<id>: <ticket title>"` with the
   body from `docs/plan/README.md` step 5.
8. End with `LOOP: PR <number>`.

Never: run fastlane, `gh release` or `gh workflow run`; push to `main`; merge or approve a PR; read or print
credentials; skip or weaken a test to make it pass.
