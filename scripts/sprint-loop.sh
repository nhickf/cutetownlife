#!/usr/bin/env bash
# Runs the sprint unattended on your machine: the Claude CLI builds the next ticket and opens its PR, CI's PO
# review approves or asks for changes, CI merges what it approves, and the loop moves on, until the sprint is done,
# a ticket is blocked, or a PR needs Nhick (held paths, failed merge, too many review rounds).
#
#   scripts/sprint-loop.sh            # until the sprint is done (at most 12 tickets)
#   MAX_TICKETS=1 scripts/sprint-loop.sh
#
# Needs: claude (logged in), gh (logged in), run from the repo root. Stop any time with Ctrl-C: the next run picks
# up where this one stopped (an open PR is waited on, not started again).
set -uo pipefail

MAX_TICKETS=${MAX_TICKETS:-12}
MAX_ROUNDS=${MAX_ROUNDS:-3}           # review rounds per PR before it stops for Nhick
REVIEW_TIMEOUT_MIN=${REVIEW_TIMEOUT_MIN:-60}
LOG_DIR=${LOG_DIR:-build/sprint-loop}
mkdir -p "$LOG_DIR"

# The CLI's tools for unattended runs. The project's own deny/ask rules (.claude/settings.json) still apply, so
# fastlane, gh release and gh workflow run stay refused. --allowedTools takes every argument after it, so the
# prompt goes before these options (step passes it first).
CLAUDE_OPTS=(--permission-mode acceptEdits
  --allowedTools "Read" "Edit" "Write" "Glob" "Grep" "Bash(./gradlew:*)" "Bash(git:*)" "Bash(gh pr:*)"
  "Bash(gh api:*)" "Bash(gh run view:*)" "Bash(ls:*)" "Bash(mkdir:*)" "Bash(python3:*)")

say() { printf '\n[%s] %s\n' "$(date +%H:%M)" "$*"; }
notify() {
  say "$*"
  command -v osascript >/dev/null && osascript -e "display notification \"$*\" with title \"Cute Town Life sprint\"" || true
}

# Runs one CLI step, keeps its log, and prints its LOOP: line.
step() {
  local name=$1; shift
  local log="$LOG_DIR/$(date +%Y%m%d-%H%M%S)-$name.log"
  claude -p "$@" "${CLAUDE_OPTS[@]}" | tee "$log" >&2
  grep -E '^LOOP: ' "$log" | tail -n 1
}

open_pr() {
  gh pr list --state open --base develop --json number,title \
    -q '[.[] | select(.title | test("^CTL-[0-9]+:"))] | first | .number // empty'
}

# The newest "## PO review" comment written after the PR's head commit, or nothing yet.
latest_review() {
  local pr=$1 pushed
  pushed=$(gh pr view "$pr" --json commits -q '.commits | last | .committedDate')
  gh api "repos/{owner}/{repo}/issues/$pr/comments" --paginate \
    -q "[.[] | select(.created_at >= \"$pushed\") | select(.body | startswith(\"## PO review\"))] | last | .body // empty" \
    | head -n 1
}

wait_for_review() {
  local pr=$1 waited=0 verdict
  while [ "$waited" -lt "$REVIEW_TIMEOUT_MIN" ]; do
    state=$(gh pr view "$pr" --json state -q .state)
    [ "$state" = "MERGED" ] && { echo MERGED; return; }
    verdict=$(latest_review "$pr")
    if [ -n "$verdict" ]; then
      case "$verdict" in
        *"Changes requested"*) echo CHANGES; return ;;
        *Approved*)
          # CI merges right after it comments; give it a few minutes.
          for _ in 1 2 3 4 5 6; do
            sleep 30
            [ "$(gh pr view "$pr" --json state -q .state)" = "MERGED" ] && { echo MERGED; return; }
          done
          echo HELD; return ;;
      esac
    fi
    failed=$(gh pr checks "$pr" --json name,bucket \
      -q '[.[] | select(.name == "Formatting + unit tests" and .bucket == "fail")] | length' 2>/dev/null || echo 0)
    [ "${failed:-0}" -gt 0 ] && { echo CHECKS_FAILED; return; }
    sleep 60; waited=$((waited + 1))
  done
  echo TIMEOUT
}

tickets=0
while [ "$tickets" -lt "$MAX_TICKETS" ]; do
  git switch -q develop && git pull -q --ff-only

  pr=$(open_pr)
  if [ -z "$pr" ]; then
    say "Starting the next ticket"
    line=$(step next-ticket "/next-ticket")
    case "$line" in
      "LOOP: PR "*) pr=${line#LOOP: PR } ;;
      "LOOP: SPRINT COMPLETE") notify "Sprint complete. Ask the PO in claude.ai for the next sprint."; exit 0 ;;
      *) notify "Stopped: ${line:-the CLI ended without a LOOP line (see $LOG_DIR)}"; exit 1 ;;
    esac
  else
    say "Waiting on open PR #$pr"
  fi

  rounds=0
  while :; do
    result=$(wait_for_review "$pr")
    case "$result" in
      MERGED) say "PR #$pr merged"; tickets=$((tickets + 1)); break ;;
      CHANGES|CHECKS_FAILED)
        rounds=$((rounds + 1))
        if [ "$rounds" -gt "$MAX_ROUNDS" ]; then notify "PR #$pr still not approved after $MAX_ROUNDS rounds: needs Nhick."; exit 1; fi
        say "PR #$pr: $result, fixing (round $rounds)"
        line=$(step fix-review "/fix-review $pr")
        [ "$line" = "LOOP: PUSHED" ] || { notify "Stopped on PR #$pr: ${line:-no LOOP line}"; exit 1; } ;;
      HELD) notify "PR #$pr is approved but held for you to merge (see its comments). Run the loop again after."; exit 0 ;;
      TIMEOUT) notify "No PO review on PR #$pr after $REVIEW_TIMEOUT_MIN min: check CI."; exit 1 ;;
    esac
  done
done
notify "Did $tickets tickets (MAX_TICKETS). Run again to continue."
