# Gaps: what the current milestone still needs

Written by the PO check-ins: what M2 ("one playable year on a phone", [ROADMAP.md](ROADMAP.md)) needs against what is
built (STATUS.md, CLAUDE.md's module map, the code). Replaced each planning round; earlier rounds are listed at the
bottom. Size S/M/L; "cloud" = the Linux dev workflow can build it (no device, no unnamed pack art, no `.github/` or
release files).

## Round of 2026-12-10 (fourth): sprint 23 (M4 multiplayer, part 1)

Sprint 22 is done but CTL-973 (in progress) and CTL-974. Simulations 48477733242 and 48492425821 (after CTL-969 to
CTL-971) read: the known warnings stand and nothing new (Money supply year 2 48%, report only; No runaway 3.1x in one
scenario; Early targets: the butcher's days 24–30 ₱1,872 just under in solo; Bad luck super 3.1 for the vendor; Tycoon
pace, Things to spend on, Inputs from players, Something to look forward to). No balance ticket: none breaks play.
Nhick's art direction (pack art only) is CTL-975 to 977: the PO picked part 1 (CTL-976), CTL-977 switches it.
M3 is complete offline; the next milestone is M4:

| Gap | Source | Size | Cloud | Ticket |
|---|---|---|---|---|
| Pack sprites for the 112 used our-art rows | art-packs.md | M | PO picks, cloud switches | CTL-976 (PO), 977, 977b, 977c |
| Joining a server world, bans, max players | D-1002, design doc Multiplayer | M | yes | CTL-978 |
| Away players, the day timer's end | D-1003 | M | yes | CTL-979 |
| Helpers while away, on hold after 7 days | D-1003 | M | yes | CTL-980 |
| The protocol, chat ids, join link | D-1001, D-1002, D-1004 | M | yes | CTL-981 |
| The host loop (server logic without the network) | D-1001, D-1003 | M | yes | CTL-982 |
| Server libraries | — | S | needs Nhick's merge | CTL-983 |
| LAN discovery | D-1001, D-1002 | S | yes (JVM; phones later) | CTL-984 |
| The Ktor server, the client, reconnect | D-1001, D-1002 | M + M | yes after 983 | sprint 24 |
| Play together, host setup and screen, join screens, Sleeping, chat tray, player card | D-1001 to D-1004 | L | yes | sprint 24–25 |
| Android foreground service, iOS local network, QR camera | D-1001, D-1002 | M | device checks (Nhick) | sprint 25 |
| The museum, wardrobe, controller, sound packs, maps from the studio, device pass | see the third round | — | Nhick | Nhick |

## Earlier rounds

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
