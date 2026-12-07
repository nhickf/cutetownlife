# Gaps: what the current milestone still needs

Written by the PO check-ins: what M2 ("one playable year on a phone", [ROADMAP.md](ROADMAP.md)) needs against what is
built (STATUS.md, CLAUDE.md's module map, the code). Replaced each planning round; earlier rounds are listed at the
bottom. Size S/M/L; "cloud" = the Linux dev workflow can build it (no device, no unnamed pack art, no `.github/` or
release files).

## Round of 2026-12-07 (sprint 8 part B, batch 4)

Batch 3 (CTL-821 to CTL-828) and the balance tickets up to CTL-853 are done; CTL-847 (insurance on screen) is the
only one open.

| Gap | Source | Size | Cloud | Ticket |
|---|---|---|---|---|
| Furniture: owning, buying, placing with the reach rule (engine, save) | D-805 | M | yes | CTL-854 |
| The Hardware Store's Furniture tab; the house drawn from placements | D-805 | S | yes | CTL-855 |
| Decorate mode screen | D-805 | M | yes | CTL-856 |
| Village Guide app | D-106, D-202 | S | yes | CTL-857 |
| Messages: notices from the Village Hall and the Cooperative (engine + screen) | D-302 (M2 slice; DECISIONS) | M | yes | CTL-858 |
| Balance: Things to spend on 1–2% (≥ 40% from year 2); Tycoon pace not reached / 4.0 y (2.5–3.5) | Simulation 47720414995 | M | yes | CTL-859 (brains buy upgrade 2 and furniture; report, then a PO decision) |
| Balance (Simulation 47744653139, after CTL-828): Jobs vs business passes in the village (28–31%), warns in servers (14–22%) | CTL-852 measure | S | yes | CTL-860 (judged in the village) |
| Balance: Inputs from players 13% village, 2% servers (≥ 40%); butcher 0% | CTL-521 | M | yes | CTL-861 (findings, then fix) |
| Balance: Something to look forward to 21 d (≤ 14), longest ~260 d; Steady progress 13–43 drops; server-4 Roles even 22% (farmer) | Simulation 47744653139; 47750268739 after CTL-854 identical (brains buy no furniture yet) | M | yes | re-read after CTL-859 (new wants and their milestones), then tickets |
| Villagers' message threads, quick replies, hearts | D-302, D-13xx | L | yes, after an NPC engine | M3 |
| Storage chests, the wardrobe, cooking at the kitchen counter | D-805, D-1301 | M | yes | M3 |
| Controller (glyphs, focus, rebinding) | D-803 | L | no: a gamepad library pin (Nhick) | Nhick |
| Sound and music; the Sound settings tab | D-1703 | M | cue list yes; packs need Nhick | design track |
| Cloud backup (Play Games, iCloud) | D-207 | M | no (store accounts, device) | Nhick |
| The app on atlas v3 (`our-art-v19.json`) and `village-v2.tmj` | D-1701, D-1702 | S | atlas build needs Nhick | Nhick |
| A device pass of one played year | CTL-608 | M | no (Nhick) | CTL-608 |

After batch 4 the M2 screens the cloud can build are done; the next round checks playtest-readiness (PLAYTEST.md)
against the open balance warns.

## Earlier rounds

- 2026-12-06: sprint 8 part B batch 3, CTL-821 to CTL-828 (festivals, calendar, board, contracts, market and bank apps, house upgrade 2) and balance CTL-829 to CTL-853; all done but CTL-847.
- 2026-12-05 (second): sprint 8 part B batch 2, CTL-814 to CTL-820 (pause menu, settings, saves, cave danger, high contrast, phone).
- 2026-12-05 (first): sprint 8 part B batch 1, CTL-808 to CTL-813 (animals, jobs, skills, bank, storms); all done.
- (none before 2026-12-05; sprints 5–8 part A were planned in claude.ai)
