# Gaps: what the current milestone still needs

Written by the PO check-ins: what M2 ("one playable year on a phone", [ROADMAP.md](ROADMAP.md)) needs against what is
built (STATUS.md, CLAUDE.md's module map, the code). Replaced each planning round; earlier rounds are listed at the
bottom. Size S/M/L; "cloud" = the Linux dev workflow can build it (no device, no unnamed pack art, no `.github/` or
release files).

## Round of 2026-12-08: sprint 10 (M3 village life, part 2)

Sprint 9 has CTL-864 in review and CTL-867, CTL-868 left; the playtest round 1 tickets (CTL-869 to CTL-880) and the
balance tickets to CTL-885 are merged. Simulations 47861835800 (after CTL-865) and 47874306193 (after CTL-880) read:
unchanged against 47848156533 (requests and Today's goals don't move the bots); solo's butcher days 24–30 reads
₱1,872 against its band and server-4's farmer climb 2.47× (seed noise around 2.5×); the long-standing warns (Things to
spend on, Inputs from players, Tycoon pace, Something to look forward to, Steady progress) wait for their systems.
Simulation 47924051488 (after CTL-867, contests; brains never enter one) read 2026-12-08: every report line the same as
47911667596, as expected; nothing new to queue.

Simulation 47911667596 (after CTL-885, board-brain switches off) read by the next check-in: solo's butcher days 24–30
now passes; server-4's farmer climb fell to 2.34× and Income in every event warns (butcher, festival_boom, −₱71);
butcher-low-cash reads No runaway 3.1× and the vendor's super typhoon 3.1 → CTL-893 (diagnose, smallest fix), queued
after CTL-892.

| Gap | Source | Size | Cloud | Ticket |
|---|---|---|---|---|
| Cooking at the kitchen counter (recipes, Cooking skill, gold dishes) | Design doc Cooking, dish table | M + M | yes | CTL-886, CTL-887 |
| The chest holds things | D-805 | M | yes | CTL-888 |
| Festival food carts, snacks, the Refreshed boost | D-904 | M + M | yes | CTL-889, CTL-890 |
| Fix requests (storm repair work) | D-903 | M + M | yes | CTL-891, CTL-892 |
| server-4 farmer climb 2.34×, butcher event window | Simulation 47911667596 | S–M | yes | CTL-893 |
| Heart events (2–10 hearts) for the seven present villagers | Design doc Relationships, D-1302 | L | yes (text scenes) | next batch |
| Romance candidates in the world, dating | D-1302 | L | yes (looks from the atlas's layers) | next batch |
| Festival stalls for players, the traveling jeweler | D-904 | L | yes | next batch |
| Things to spend on, Tycoon pace: vehicles + fuel | D-1502, PR #261 Q1 | L | yes | transport batch |
| More recipes (fruit shake, sweet rice cake, seafood platter, roast pig): their items | Design doc dish table | S each | yes | with the items |
| Wardrobe and cosmetics | D-1301 | M | no until atlas v3 (hats; Nhick) | Nhick |
| Village government, elections, Village Daily reporter | D14 | L | yes | later M3 |
| Children, school; pets | D13 | L | yes | later M3 |
| Controller | D-803 | L | no: gamepad library pin (Nhick) | Nhick |
| Sound and music | D-1703 | M | cue list yes; packs need Nhick | design track |
| Atlas v4 with our-art v22–v24 (Build atlas never ran after auto-merges) | PO check-in 2026-12-08, PR #294 | S | no (`.github/`; Nhick merges, then runs Build atlas once) | Nhick |
| Atlas v3, village-v2; device pass | D-1701, D-1702, CTL-608 | S–M | no (Nhick) | Nhick |

## Earlier rounds

- 2026-12-07 (second): M3 begins, sprint 9 (CTL-862 to CTL-868) and balance CTL-881 to CTL-885; all done but 864, 867, 868.
- 2026-12-07 (second, follow-up): sprint-09.md was missing from that round's commit; committed by the next check-in, CTL-862 back to todo.

- 2026-12-07 (first): sprint 8 part B batch 4, CTL-854 to CTL-861 (furniture, Decorate, Village Guide, notices, the brains' wish list, two balance tickets); all done but CTL-861.

- 2026-12-06: sprint 8 part B batch 3, CTL-821 to CTL-828 (festivals, calendar, board, contracts, market and bank apps, house upgrade 2) and balance CTL-829 to CTL-853; all done but CTL-847.
- 2026-12-05 (second): sprint 8 part B batch 2, CTL-814 to CTL-820 (pause menu, settings, saves, cave danger, high contrast, phone).
- 2026-12-05 (first): sprint 8 part B batch 1, CTL-808 to CTL-813 (animals, jobs, skills, bank, storms); all done.
- (none before 2026-12-05; sprints 5–8 part A were planned in claude.ai)
