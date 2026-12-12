# Gaps: what the current milestone still needs

Written by the PO check-ins: what M2 ("one playable year on a phone", [ROADMAP.md](ROADMAP.md)) needs against what is
built (STATUS.md, CLAUDE.md's module map, the code). Replaced each planning round; earlier rounds are listed at the
bottom. Size S/M/L; "cloud" = the Linux dev workflow can build it (no device, no unnamed pack art, no `.github/` or
release files).

## Round of 2026-12-12 (third): sprint 30 (M5 growth, part 6: upkeep and closures, the Town's services, Health and Tech unlocks)

Sprint 29 is done to CTL-1027; CTL-1028 is in review (PR #431) and CTL-1029 remains (2 todo, so the queue needed a
batch). CTL-993 still waits for CTL-983 (Nhick). No playtest ticket is open. Simulation 48961788290 read: unchanged (as 48952389624)
(same checks table as 48949241044).

The gap check against D-1504 (Town growth) and the Skills section found building upkeep and closures, the Town's
police, fire station and barber shop, and Health and Tech unlocks with no code.

| Gap | Source | Size | Cloud | Ticket |
|---|---|---|---|---|
| Building upkeep and closures | D-1504 ("A building closes") | M | yes | CTL-1030, CTL-1031 |
| The Town's barber shop, police, firefighters | design doc Town growth, D-1504 | S | yes | CTL-1032, CTL-1033 |
| Health and Tech level unlocks | design doc Skills; CTL-1023 | M | yes | CTL-1034 |
| The fair's trophy at the Hall | D-1504 ("Hang the trophy") | S | needs pack trophy art | Nhick (art), then a ticket |
| Other courses and professions (teaching, BPO, nurse) | design doc Jobs, Training | L | City map / later update | later |
| Players delivering supply contracts by vehicle | D-1503 | S | yes, but nights deliver automatically: no need yet | later |
| The basketball finals | design doc Regional fair | M | needs the court map | Nhick (map), then a ticket |
| Boat trips and the motor bangka | D-1503 | M | needs the coast map | Nhick (coast map), then a ticket |
| Cosmetic shop, rewarded ads, starter bundle | Build order v1 | L | store SDK pins and licences | Nhick |
| City, coast and island maps, town buildings, vehicle and trophy art | D-1501–D-1504 | — | Nhick (maps, packs) | Nhick |
| The Ktor server; device network pieces; museum, wardrobe, controller, sound packs, device pass | see the first round | — | Nhick | Nhick |

After sprint 30 the cloud-buildable list is nearly empty: the next round should check playtest-readiness (PLAYTEST.md).

## Earlier rounds

- 2026-12-12 (second): sprint 29, CTL-1024 to CTL-1029 (growing pains, the fair's prize animal and best stall); 1024–1027 done.
- 2026-12-12 (first): sprint 28, CTL-1017 to CTL-1023 (Trades, repair requests, player mechanics, rain, Health and Tech XP); 1017–1021 done.
- 2026-12-11 (fourth): sprint 27, CTL-1010 to CTL-1016 (Town vehicles, the jeepney, drivers, leasing out, hauling); 1010–1014 done.
- 2026-12-11 (third): sprint 26, CTL-1002 to CTL-1009 (vehicles, the license, the tricycle); 1002–1006 done.
- 2026-12-11 (second): sprint 25, CTL-994 to CTL-1001 (ranks, town levels, legacy projects, the regional fair, the region map, the bicycle); 994–998 done.
- 2026-12-11 (first): sprint 24, CTL-985 to CTL-993 (the client and every multiplayer screen); 985–989 done.
- 2026-12-10 (fourth): sprint 23, CTL-978 to CTL-984 (joining, away players, helpers, the protocol, the host loop, discovery); 978–980 done.
- 2026-12-10 (third): sprint 22, CTL-969 to CTL-974 (jewelry crafting, the young adult's choice, the next generation); all done but 973, 974.
- 2026-12-10 (second): sprint 21, CTL-962 to CTL-968 (the deep cave, fire, the Watch and Health Worker posts); all done but 966–968.
- 2026-12-10 (first): sprint 20, CTL-956 to CTL-961 (world settings, theft, sickness, lost items, scandals); all done but 960, 961.
- 2026-12-09 (sixth): sprint 19, CTL-950 to CTL-955 (photo mode, the album, photos in the village); all done but 954, 955.
- 2026-12-09 (fifth): sprint 18, CTL-944 to CTL-949 (the collection book, fiesta budget, Treasurer and recall, the Hall of Fame); 944–946 done.
- 2026-12-09 (fourth): sprint 17, CTL-938 to CTL-943 (the Chief's desk, council votes, the reporter); all done but 942, 943.
- 2026-12-09 (third): sprint 16, CTL-932 to CTL-937 (town projects, the Fund book and board, offices and elections); 932–934 done.
- 2026-12-09 (second): sprint 15, CTL-926 to CTL-931 (festival stalls, the jeweler, the roast pig); all done but 931.
- 2026-12-09 (first): sprint 14, CTL-920 to CTL-925 (the last seven villagers, the pantry dishes); all done but 924, 925.
- 2026-12-08 (fourth): sprint 13, CTL-915 to CTL-919 (children, school); all done but 918, 919.
- 2026-12-08 (third): sprint 12, CTL-901 to CTL-908 (proposal, wedding, married life, the pet); all done but 907, 908.
- 2026-12-08 (second): sprint 11, CTL-894 to CTL-900 (heart events, the six candidates, dating); all done but 899, 900.
- 2026-12-08 (first): sprint 10, CTL-886 to CTL-892 (cooking, the chest, food carts, Fix requests) and balance CTL-893; all done but 892, 893.

- 2026-12-07 (second): M3 begins, sprint 9 (CTL-862 to CTL-868) and balance CTL-881 to CTL-885; all done but 864, 867, 868.
- 2026-12-07 (second, follow-up): sprint-09.md was missing from that round's commit; committed by the next check-in, CTL-862 back to todo.

- 2026-12-07 (first): sprint 8 part B batch 4, CTL-854 to CTL-861 (furniture, Decorate, Village Guide, notices, the brains' wish list, two balance tickets); all done but CTL-861.

- 2026-12-06: sprint 8 part B batch 3, CTL-821 to CTL-828 (festivals, calendar, board, contracts, market and bank apps, house upgrade 2) and balance CTL-829 to CTL-853; all done but CTL-847.
- 2026-12-05 (second): sprint 8 part B batch 2, CTL-814 to CTL-820 (pause menu, settings, saves, cave danger, high contrast, phone).
- 2026-12-05 (first): sprint 8 part B batch 1, CTL-808 to CTL-813 (animals, jobs, skills, bank, storms); all done.
- (none before 2026-12-05; sprints 5–8 part A were planned in claude.ai)
