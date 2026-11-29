# PO decisions

Decisions taken during the sprint loop (`scripts/sprint-loop.sh`) by the automated PO step (`/po-decide`), so the
loop doesn't stop for questions. Nhick and the PO in claude.ai read this file and may overrule any row: change the
ticket in the sprint file and add a row saying so. Rows marked `held for Nhick` were not decided.

| Date | PR | Ticket | Question | Decision | Why | What changed | By |
|---|---|---|---|---|---|---|---|
| 2026-11-29 | #62 | CTL-402 | With `stallCap` 35 the stall display may never pay back for a vendor alone (`UpgradesTest` pinned to cap 60); intended, or re-solve its price or effect? | Not intended: CTL-311's 5–10 day payback still holds. Measure it in the round 2 findings run and back-solve the display's price there if it's out of band; keep the × 1.15 effect. The pinned cap-60 test stays. | The payback depends on every E1–E5 change, so only the run after 402–408 measures it fairly; CTL-409 already back-solves numbers for PO approval. A price is the smallest lever. Design doc not read in this run (decided from the tickets and the PR). | CTL-409: new bullet and criterion (report the display payback, back-solved price if outside 5–10 days). | auto-PO |
