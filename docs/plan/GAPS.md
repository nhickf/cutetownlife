# Gaps: what the current milestone still needs

Written by the PO check-ins: what M2 ("one playable year on a phone", [ROADMAP.md](ROADMAP.md)) needs against what is
built (STATUS.md, CLAUDE.md's module map, the code). Replaced each planning round; earlier rounds are listed at the
bottom. Size S/M/L; "cloud" = the Linux dev workflow can build it (no device, no unnamed pack art, no `.github/` or
release files).

## Round of 2026-12-08 (second): sprint 11 (M3 village life, part 3)

Sprint 10 is done but CTL-892 (Fix requests on screen) and the balance ticket CTL-893. Simulation 47949694728 (after
CTL-888, the chest) read: every check and report line the same as 47924051488, as expected (brains never cook or
store). The long-standing warns (Things to spend on, Inputs from players, Tycoon pace, Something to look forward to,
Steady progress, No runaway in butcher-low-cash) wait for their systems. Simulation 47954733508 (after CTL-890) read: unchanged. Simulation 47965292789 (after CTL-891) read: unchanged. Simulation 47973808617 (after the CTL-893 decision) read: unchanged; the farmer's server Early targets now print as report. CI on develop after the atlas v4 pin failed once on AmbientWalkTest (a timing flake: the PR runs after it passed); watched.
Watched, no ticket yet: CTL-893's 5 seeds × 2 years put solo's Roles even at 28% (the farmer on top) and the vendor's
Bad luck super at 3.4; the Simulation workflow's runs don't show either failing. A ticket if they do.

| Gap | Source | Size | Cloud | Ticket |
|---|---|---|---|---|
| Fix requests on screen; server-4 farmer climb, butcher event window | D-903; Simulation 47911667596 | M; S–M | yes | CTL-892, CTL-893 (done: report only in servers, PO 2026-12-08) |
| Heart events (2–10 hearts) for the seven present villagers: engine, text, screen | Design doc Relationships, D-1302 | M + M + M | yes | CTL-894, CTL-895, CTL-896 |
| The six villager romance candidates in the village (tastes, lines, schedules, homes) | Design doc Romance candidates, sprint 9 roster | M | yes (looks in the atlas) | CTL-897 |
| Their heart event scenes | D-1302 | M | yes | CTL-898 |
| The friendship bracelet, asking out, dates | D-1302, Jewelry | M + M | yes | CTL-899, CTL-900 |
| The proposal and the wedding (rings, bands, the chapel), the spouse's chore | D-1303 | L | yes (rings need gold bars: crafting decision) | next batch |
| The pet (cat or dog at creation, the stray), its bed and care | D-1304 | M | yes (our-art v16; walk frames by script) | next batch |
| Children, school; the next generation | D-1304, D13 | L | yes | later M3 |
| Festival stalls for players, the traveling jeweler | D-904 | L | yes | next batch |
| Things to spend on, Tycoon pace: vehicles + fuel | D-1502, PR #261 Q1 | L | yes | transport batch |
| More recipes (fruit shake, sweet rice cake, seafood platter, roast pig): their items | Design doc dish table | S each | yes | with the items |
| The remaining seven villagers (Rosa, Ben, Lita, Tomas, Iris, Joy, Nora) | Roster | M | yes (Rosa, Nora looks; others need looks from layers) | with government |
| Wardrobe and cosmetics | D-1301 | M | no until atlas v3 (hats; Nhick) | Nhick |
| Village government, elections, Village Daily reporter | D14 | L | yes | later M3 |
| Controller | D-803 | L | no: gamepad library pin (Nhick) | Nhick |
| Sound and music | D-1703 | M | cue list yes; packs need Nhick | design track |
| Atlas v4 with our-art v22–v24 | PR #294 | S | no (`.github/`; Nhick) | Nhick |
| Atlas v3, village-v2; device pass | D-1701, D-1702, CTL-608 | S–M | no (Nhick) | Nhick |

## Earlier rounds

- 2026-12-08 (first): sprint 10, CTL-886 to CTL-892 (cooking, the chest, food carts, Fix requests) and balance CTL-893; all done but 892, 893.

- 2026-12-07 (second): M3 begins, sprint 9 (CTL-862 to CTL-868) and balance CTL-881 to CTL-885; all done but 864, 867, 868.
- 2026-12-07 (second, follow-up): sprint-09.md was missing from that round's commit; committed by the next check-in, CTL-862 back to todo.

- 2026-12-07 (first): sprint 8 part B batch 4, CTL-854 to CTL-861 (furniture, Decorate, Village Guide, notices, the brains' wish list, two balance tickets); all done but CTL-861.

- 2026-12-06: sprint 8 part B batch 3, CTL-821 to CTL-828 (festivals, calendar, board, contracts, market and bank apps, house upgrade 2) and balance CTL-829 to CTL-853; all done but CTL-847.
- 2026-12-05 (second): sprint 8 part B batch 2, CTL-814 to CTL-820 (pause menu, settings, saves, cave danger, high contrast, phone).
- 2026-12-05 (first): sprint 8 part B batch 1, CTL-808 to CTL-813 (animals, jobs, skills, bank, storms); all done.
- (none before 2026-12-05; sprints 5–8 part A were planned in claude.ai)
