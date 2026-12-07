# Gaps: what the current milestone still needs

Written by the PO check-ins: what M2 ("one playable year on a phone", [ROADMAP.md](ROADMAP.md)) needs against what is
built (STATUS.md, CLAUDE.md's module map, the code). Replaced each planning round; earlier rounds are listed at the
bottom. Size S/M/L; "cloud" = the Linux dev workflow can build it (no device, no unnamed pack art, no `.github/` or
release files).

## Round of 2026-12-07 (second): M3 begins, sprint 9

Batch 4 (CTL-854 to CTL-859) and CTL-860 are merged; CTL-861 is the only sprint 8 ticket left. M2's cloud-buildable
screens are done. Playtest-ready (the roadmap's systems before the first release: v1 in the design doc's Build order,
M3–M5) is far off: villagers, dating, family, government, transport, multiplayer and the shop are not built. So the
loop goes on into M3.

| Gap | Source | Size | Cloud | Ticket |
|---|---|---|---|---|
| Villagers (roster, birthdays, tastes) and friendship points; reputation | Design doc Relationships, NPC roster | M | yes | CTL-862 |
| Talk box with hearts and gifts; Pilar in the world; reaction emotes (our art v21) | D-701, D-702, D-703 | M | yes | CTL-863 |
| People app; birthdays on the calendar | D-704, D-301 | S | yes | CTL-864 |
| Requests (Bring) in the engine and on the board | D-903 | M + M | yes | CTL-865, CTL-866 |
| Festival contests (judged and played), prizes, ribbons; the festival afternoon on screen | D-901, D-902 | L + M | yes | CTL-867, CTL-868 |
| Balance: Inputs from players 13% / 0–2% (≥ 40%) | CTL-521 | M | yes | CTL-861 |
| Balance after CTL-859/861 (Simulation 47788559533): corn chain closed, contract signing day, meat and fish via the board, wants from savings | PRs #261, #263 | S–M | yes | CTL-881 to CTL-884 |
| Balance after CTL-883 (Simulation 47848156533; 47861835800 after CTL-865 and 47874306193 after CTL-880 read 2026-12-08: unchanged, requests and Today's goals don't move the bots; latejoin's Early targets read ₱0 because nobody has played days 1–30 yet, report only): Inputs from players 14% / 2%; the butcher posts only its surplus; watch the farmer's climb (server-4 2.34×, la-nina 2.19×) | PR #272 | S | yes | CTL-885 (after playtest) |
| Things to spend on 1–3%, Tycoon pace: a recurring money use (vehicles + fuel) | D-1502, PR #261 Q1 | L | yes | with transport (M3 later batch) |
| NPC routines (villagers walking their day), heart events, romance candidates, dating | Design doc NPC schedules, D-704, D13 | L | yes | sprint 9 part B / sprint 10 |
| Festival extras: festival stalls, food carts and boosts, the jeweler | D-904 | M | yes | sprint 10 |
| Cooking (recipes, the kitchen counter), Cater requests; storage chests, the wardrobe | D-1301, D-805 | M | yes | sprint 10 |
| Fix requests, storm repair work | D-903 | S | yes | after routines |
| Village government, elections, Village Daily reporter | D14 | L | yes | later M3 |
| Children, school | D13 | L | yes | later M3 |
| Controller | D-803 | L | no: gamepad library pin (Nhick) | Nhick |
| Sound and music | D-1703 | M | cue list yes; packs need Nhick | design track |
| Atlas v3, village-v2; device pass | D-1701, D-1702, CTL-608 | S–M | no (Nhick) | Nhick |

## Earlier rounds

- 2026-12-07 (second, follow-up): sprint-09.md was missing from that round's commit; committed by the next check-in, CTL-862 back to todo.

- 2026-12-07 (first): sprint 8 part B batch 4, CTL-854 to CTL-861 (furniture, Decorate, Village Guide, notices, the brains' wish list, two balance tickets); all done but CTL-861.

- 2026-12-06: sprint 8 part B batch 3, CTL-821 to CTL-828 (festivals, calendar, board, contracts, market and bank apps, house upgrade 2) and balance CTL-829 to CTL-853; all done but CTL-847.
- 2026-12-05 (second): sprint 8 part B batch 2, CTL-814 to CTL-820 (pause menu, settings, saves, cave danger, high contrast, phone).
- 2026-12-05 (first): sprint 8 part B batch 1, CTL-808 to CTL-813 (animals, jobs, skills, bank, storms); all done.
- (none before 2026-12-05; sprints 5–8 part A were planned in claude.ai)
