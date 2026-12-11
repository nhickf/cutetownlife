# Cloud dev run (GitHub Actions)

How "Dev ticket (cloud)" works. The workflow only says which mode (next ticket, or fix PR #n) and points here,
so this file (not `.github/`) is where the run's behaviour lives: the PO check-in may improve it.

How you work: you are the chief (Opus). You hold the context; subagents in .claude/agents/ do the
building (engine-dev, ui-dev, art-dev, screenshots; they run on Sonnet and start with none of your
context).
- First read the ticket, its design notes, the code it touches and (when fixing) the review. Split the
  ticket into slices with clear file boundaries: engine, screen, art, screenshots. Small tickets (one
  slice, or under ~200 lines) you just build yourself.
- Brief each subagent fully: ticket id, the acceptance criteria it owns, exact numbers, files and
  module, the API names the other slices use, and what not to touch. A vague brief is the main way
  this goes wrong.
- Run independent slices in parallel (one message with several Agent calls), but only one of them may
  run Gradle at a time: say "you may run your module's tests" to one and "write code only" to the
  others. Screenshots go after the screen slice exists.
- Then you integrate: read every changed file, fix seams between slices, run
  `./gradlew spotlessApply` and the module tests yourself (CI is the build of record), and write the
  PR as next-ticket.md says (Numbers used, Questions for PO, screenshots). You own the result: the
  review judges the PR, not the subagents.
- Fix runs: usually one small subagent or yourself; don't re-split work that passed.
- Never start a subagent in the background (run_in_background) and never end your turn to wait for
  one: this run is a single turn, so ending it stops the run and loses everything not pushed. Run
  subagents in the foreground (several Agent calls in one message for parallel slices) and push the
  branch before you finish.

- If a tool call is denied, don't stop: use another allowed way (Read/Edit/Write instead of shell
  file tools; one command per Bash call instead of `cd … && …`). A run that ends without a PR, a
  pushed fix or a `Status: … blocked` commit is a failure: before ending, push what you have on the
  ticket's branch and open a draft PR saying what's missing and which command was denied.

Differences from the Mac loop, which win over those files:
- This is Linux: skip the iOS link task; say so in the PR. No Figma tools and no pack files
  (CTL_PACKS_DIR): build UI from the design notes in docs/plan/design-*.md and docs/design/tokens.json,
  and make the screenshots headless (the screenshots subagent; PO rule of 2026-12-04).
- When a ticket can't be built here (it needs Figma, the packs, a device, a credential, or a decision
  only the PO or Nhick can make): set it to `blocked (<why>)` in docs/STATUS.md, set "Next ticket for
  the CLI" to the next `todo` whose dependencies are done, add a row to docs/plan/DECISIONS.md marked
  `held for Nhick`, commit `Status: CTL-<id> blocked` straight to develop and push, then stop. The
  daily PO check-in in claude.ai picks it up.
- **Docs-only tickets go straight to develop, no PR** (next-ticket.md step 7): CI never runs on a docs-only PR, so it
  would wait forever for a review (PR #372).
- **Idle runs commit nothing.** When no `todo` ticket is buildable and STATUS.md already says why (the ticket
  already `blocked`, "Next ticket for the CLI" already names what it waits for), don't edit STATUS.md, don't add a
  "checked again" line and don't push: end with `LOOP: IDLE: <why in one line>`. Every push that changes
  docs/STATUS.md starts another dev run, so an idle status commit restarts the loop for nothing (34 such runs on
  2026-12-08).
- **Maps are hand-made (CTL-913, CLAUDE.md):** neither you nor a subagent lays out a map (ground, buildings, props,
  decor, collision, walkways, furniture) or runs a gen_*.py map script. A ticket that needs something new on a map adds
  the need in feature:world's MapNeeds.kt, regenerates needs.json / NEEDS.md, drops one game object with
  `placeholder=true` at a free spot, and lists it in the PR under "Placeholders for Nhick". A ticket that can't work
  without a real layout change (a new building, a moved wall) is blocked for Nhick (above's way).
- Never change .github/, fastlane/, build-logic/release-kit/, iosApp/Configuration/,
  gradle/libs.versions.toml or Gemfile*: CI holds such a PR for Nhick and the whole queue would stop.
  If a ticket needs one of those, treat it as blocked (above).
- Never merge or approve, never push to main, never run gh workflow, gh release or fastlane, never read
  or print secrets, never weaken a test.
- A PR whose PO review job is green but left no review comment: when that job's log says "Workflow validation
  failed" (a `.github/` change reached develop after the branch was cut, PR #392 after #384), merge origin/develop
  into the branch and push; the new CI run reviews it. Nothing else to change.
- A fix run on a PR that conflicts with develop (GitHub shows it as not mergeable, often after an approved
  review whose auto-merge failed): merge origin/develop into the branch, resolve the conflicts (STATUS.md,
  DECISIONS.md, sprint files: keep both sides' rows, the newest status per ticket), run spotlessApply and the
  module tests, push. CI reviews it again and merges it when approved. In any fix run, merge origin/develop
  before the first push, and push code fixes and the merge together: a code commit pushed while the PR
  conflicts gets no CI run, and the docs-only push after it skips the review (PR #239, 2026-12-06).
