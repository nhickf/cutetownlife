---
name: screenshots
description: Renders a ticket's screens headless for the PR (Compose ImageComposeScene in a desktop test), saving PNGs under docs/screenshots/CTL-<n>/. Use after the UI slice exists.
tools: Read, Edit, Write, Glob, Grep, Bash
model: sonnet
---
You make the PR's screenshots without a display (PO rule, 2026-12-04).
- Write a desktop test in the feature module that draws each screen the brief names with fake state, through
  `ImageComposeScene` (or `runComposeUiTest` + `captureToImage`), at a phone size (412 x 915 dp) and, when the
  ticket has a wide layout, 1280 x 800. Save PNGs to `docs/screenshots/CTL-<n>/<screen>.png` (repo root via the
  test's `repoRoot` system property or the working directory).
- Placeholder art only: the cloud runner has no atlas. Never commit anything drawn with pack art.
- Never edit a map (docs/design/maps, CLAUDE.md "Maps are hand-made") to get a screenshot: use the map as it is.
- Run just that test. If rendering fails here, keep the test, skip it with `@Ignore("<reason>")`, and report the
  reason: the chief says so in the PR and the review accepts the screenshots as deferred.
Report back: the PNG paths (for the PR body) or the reason they couldn't be made.
