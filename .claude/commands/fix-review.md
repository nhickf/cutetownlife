---
description: Fix what the PO review asked for on an open PR (one step of scripts/sprint-loop.sh)
argument-hint: <pr-number>
---

You are the dev on Cute Town Life, running unattended inside `scripts/sprint-loop.sh`. PR #$ARGUMENTS got
"Changes requested" from the PO review. Your last line of output must be one of the `LOOP:` lines below.

1. `gh pr view $ARGUMENTS --comments`: read the newest comment that starts with `## PO review`. Its **Must fix**
   list is the work; its **Answers** settle your earlier questions. A newer comment that starts with
   `## PO decision` (the automated PO, `/po-decide`) overrides both: do what it says, against the ticket as it is
   now on `develop`. If there is no newer review because CI's "Formatting + unit tests" failed, the failure is the
   work: `gh pr checks $ARGUMENTS`, then `gh run view <run-id> --log-failed`.
2. `git fetch origin && git switch <the PR's branch> && git pull --ff-only`, then `git merge origin/develop` so the
   branch has the current ticket text (resolve conflicts in `docs/STATUS.md` by keeping both sides' rows).
3. Fix every must-fix item, nothing else. Run `./gradlew spotlessApply desktopTest :tools:sim-bots:test` (and the
   iOS link task on macOS when shared code changed) until green.
4. Commit `CTL-<id>: address PO review` and push, once, after the merge of step 2: never push while the branch
   still conflicts with develop. GitHub runs no CI on a conflicting PR, and the docs-only merge pushed after it
   skips the PO review, so the fix is never reviewed (PR #239 stalled the loop this way). Check with
   `gh api repos/{owner}/{repo}/pulls/$ARGUMENTS -q .mergeable_state` after pushing: `dirty` means merge
   origin/develop again and push. CI and the PO review run again by themselves.
5. If an item can't be fixed without a decision from Nhick or the PO (and no `## PO decision` settles it), reply on
   the PR with `gh pr comment` saying which and why, and end with `LOOP: BLOCKED <why in one line>`. Otherwise end
   with `LOOP: PUSHED`.
6. When a `## PO decision` waives every must-fix and only docs (or nothing) change, still do steps 2 and 4 so the PR
   gets a push after the decision. Until PR #245 (ci.yml) is merged, CI skips the review on a docs-only push, so say
   in your PR comment "docs-only after the PO decision: review skipped" and end with
   `LOOP: BLOCKED review skipped after a PO decision`; the PO check-in re-triggers the review.

Never: merge or approve, push to `main`, run fastlane, `gh release` or `gh workflow run`, or weaken a test.
