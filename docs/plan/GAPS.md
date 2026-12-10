# Gaps: what the current milestone still needs

Written by the PO check-ins: what M2 ("one playable year on a phone", [ROADMAP.md](ROADMAP.md)) needs against what is
built (STATUS.md, CLAUDE.md's module map, the code). Replaced each planning round; earlier rounds are listed at the
bottom. Size S/M/L; "cloud" = the Linux dev workflow can build it (no device, no unnamed pack art, no `.github/` or
release files).

## Round of 2026-12-11 (first): sprint 24 (M4 multiplayer, part 2)

Sprint 23 is done to CTL-980; CTL-981 is in review (#383), 982 and 984 to go, 983 waits for Nhick. Simulations
48568811826 and 48579879061 (after CTL-978, 979) read: unchanged, no balance ticket. Crops still block walking in
feature:world although D-1003 decided walk-through (now in CTL-989). Next: the client and every multiplayer screen,
over a loopback host so none waits on the Ktor libraries:

| Gap | Source | Size | Cloud | Ticket |
|---|---|---|---|---|
| The game client, device id, reconnect, a loopback host | D-1002, D-1003 | M | yes | CTL-985 |
| Play together, host setup | D-1001 | M | yes | CTL-986 |
| The hosting screen, QR, kick / ban, stop hosting, PC host window | D-1001 | M | yes | CTL-987 |
| Join list, address, password, joining, errors, first visit, welcome kit | D-1002 | L | yes | CTL-988 |
| Other players, crops walk-through, Sleeping…, timer chip, connection lost | D-1003 | M | yes | CTL-989 |
| Leave game with helpers, while you were away | D-1003 | S | yes | CTL-990 |
| Chat tray, Selling…, bubbles, log | D-1004 | M | yes | CTL-991 |
| Player card, Players in the pause menu, mute | D-1004 | S | yes | CTL-992 |
| The Ktor server and client transport, ping, headless server | D-1001 | M | after 983 | CTL-993 |
| Android foreground service and Wi-Fi lock, iOS local network, QR camera, `ctl://` links, passwords in secure storage | D-1001, D-1002 | M | device checks (Nhick) | sprint 25 |
| The museum, wardrobe, controller, sound packs, maps from the studio, device pass | see the third round | — | Nhick | Nhick |

## Earlier rounds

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
