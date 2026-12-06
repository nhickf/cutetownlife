# Gaps: what the current milestone still needs

Written by the PO check-ins: what M2 ("one playable year on a phone", [ROADMAP.md](ROADMAP.md)) needs against what is
built (STATUS.md, CLAUDE.md's module map, the code). Replaced each planning round; earlier rounds are listed at the
bottom. Size S/M/L; "cloud" = the Linux dev workflow can build it (no device, no unnamed pack art, no `.github/` or
release files).

## Round of 2026-12-06 (sprint 8 part B, batch 3)

| Gap | Source | Size | Cloud | Ticket |
|---|---|---|---|---|
| Festivals on the doc's days (never on paydays), payday ×1.3 demand | Design doc calendar, stall demand; D-1704 | S | yes | CTL-821 |
| Calendar app | D-301 | M | yes | CTL-822 |
| The marketplace board on screen (fill, take down, post) | D-302, doc "Town marketplace board" | M | yes | CTL-823, CTL-824 |
| Market board app: prices, 7-day chart (price history in the engine) | D-302 | S | yes | CTL-825 |
| Supply contracts on screen | CTL-511/513, doc contracts | M | yes | CTL-826 |
| Bank app on the phone | D-205 | S | yes | CTL-827 |
| House upgrade 2 | D-804 | S | yes | CTL-828 |
| Furniture: owning, buying (Hardware Store tab), placing with the reach rule (engine) | D-805 | M | yes | batch 4 |
| Decorate mode screen | D-805 | M | yes | batch 4 |
| Messages app (needs NPC threads and hearts in the engine) | D-302, D-13xx | L | yes, after an engine ticket | batch 4+ |
| Controller (glyphs, focus, rebinding) | D-803 | L | no: a gamepad library pin (Nhick) | Nhick |
| Village Guide app | D-202 | S | yes | batch 4 |
| Sound and music; the Sound settings tab | D-1703 | M | cue list yes; packs need Nhick | later |
| Cloud backup (Play Games, iCloud) | D-207 | M | no (store accounts, device) | Nhick |
| The app on atlas `our-art-v19.json` and `village-v2.tmj` | D-1701, D-1702 | S | yes, once D-1701/D-1702 merge | later |
| A device pass of one played year | CTL-608 | M | no (Nhick) | CTL-608 |
| Balance: Bad luck ~68 good days a storm (band ≤ 2.0); after CTL-829 5.5 (worst storm vs 14-day median) | Simulation 2026-12-05 / 47583348630, `bad_luck` | M | yes | CTL-829 done; measure CTL-831 |
| Balance: Focused XP farmer 223 / fisher 148 (110–130); Skill pace L8 day 146 (150–185) | Simulation 47583348630, `focused_xp`, `skill_pace` | S | yes | CTL-832 done: farmer 118, fisher 115, L8 day 170 (Simulation 47597012571) |
| Balance: farmer wet XP 57–68% (≥ 80%): rain waters, so no WATER XP | Simulation 47597012571, `skill_pace` | S | yes | CTL-835 done: 86–96% (Simulation 47622490187) |
| Balance: vendor days 24–30 ₱1,447–1,586 (₱2,000–2,800), week 1 ₱932 above band | Simulation 47597012571, `early_targets` | S | yes | CTL-836 diagnosed (PR #228); PO decided Q1: the vendor's own bands ₱700–1,200 / ₱1,200–1,800 → CTL-840 done (vendor passes in solo and server-4, Simulation 47634161265; was in review: solo passes, ₱932 / ₱1,467; server-4 ₱1,410 / ₱1,895 above both tops, reported); Q2: the vendor-only margin is intended |
| Balance: Bad luck not back in 7 d 2–3 (0); farmer 3.9–4.4 good days a storm | Simulation 47597012571 (CTL-831's measure), `bad_luck` | M | yes | CTL-837 diagnosed (in review): with no storm at all the check reads not back 1–2 and the farmer 1.9–2.4 at the same landfall days (season and vendor stock buys); against a storms-off twin the farmer's storms cost 1.6–1.9, super 3.4–4.4; no brain change helps; PO decision applied (twin measure, super floor 25%): storms 1.3–1.6 and not back 0 pass, farmer super 3.6 / 4.4 > 3.0 (insurance next; the window misses the early pick sold the day before) |
| Balance: farmer week 1 ₱750 (solo, server-4), ₱705–871 elsewhere (was ₱300–500; PO 2026-12-06: own band ₱600–900 + climb ≥ 2.5×) | Simulation 47634161265, `early_targets` | S | yes | CTL-841 (in review: solo ₱750 → ₱2,259, 3.01×; server-4 ₱871 → ₱2,299, 2.64×, both pass) |
| Balance: server-8 vendor week 1 ₱2,376 / days 24–30 ₱2,517 above its own bands (big village, more demand a vendor) | Simulation 47634161265, `early_targets` | S | yes | report only; re-read after CTL-841 |
| Balance: butcher eggs sold wholesale below their feed | PR #220 follow-up | S | yes | CTL-833 done: butcher week 1 −₱3, days 8–14 −₱7/−₱8 (pass, Simulation 47611968711) |
| Balance: Mining pays 113% / 164% (60–90%); miner-worker Roles even 316% off, No runaway 6.2× | Simulation 47611968711, `mining_pay` (miner-farmer, miner-worker) | S | yes | CTL-838 done: miner-farmer 75%; miner-worker 145%, No runaway 4.3× (Simulation 47622490187) → CTL-839 |
| Balance: the fisher's Early targets pending PO | `early_targets` | S | yes | CTL-834 |
| Balance: Roles even 39% off (butcher ₱925/d, worker ₱1,126/d vs median ₱1,515/d) | Simulation 2026-12-05, `roles_even` | M | yes | CTL-830 done: 14% off in the village (Simulation 47591716155) |
| Balance: Things to spend on 1–2% (band ≥ 40% from year 2); Tycoon pace not reached | `wants_upkeep`, Tycoon pace | L | yes | after furniture (batch 4) and CTL-828: re-measure, then a ticket |
| Balance: Jobs vs business 12% (25–45%), Inputs from players 12.0% (≥ 40%), Something to look forward to (21 d, ≤ 14) | advisory checks; re-read after CTL-830 (Simulation 47591716155): unchanged | M | yes | unchanged in Simulation 47693256336 (after CTL-850); Jobs vs business → CTL-852 (measure first); Inputs from players and Something to look forward to after it |

| Balance: the farmer's super typhoon 3.6–4.5 good days (≤ 3.0) with the 25% early-pick floor | Simulation 47649237252, `bad_luck` | M | yes | CTL-843 (crop insurance), screen CTL-847 |
| Balance: the worker's week 1 ₱862 (₱469–670) | Simulation 47649237252, `early_targets` | S | yes | CTL-844 in review: worker week 1 band ₱700–1,200, ₱862 passes in solo and server-4 |
| Balance: Income in every event lowest −₱213 (solo) / −₱411 (server-4), butcher and farmer across festival booms | Simulation 47649237252 | M | yes | CTL-845 |
| Balance: vendor solo days 24–30 ₱1,188 (₱1,200–1,800) after CTL-842; server-4 ₱1,719 / ₱1,966 above | Simulation 47649237252, `early_targets` | S | yes | CTL-846 |
| Balance: the butcher's days 24–30 above ₱2,800 in server-4 / server-8 (₱3,130–3,182) | Simulation 47649237252 | S | yes | report; after CTL-845 |
| Balance after CTL-844: the worker's week 1 ₱862 passes its own band (₱700–1,200) everywhere; nothing else moved (solo's butcher days 24–30 ₱1,926 just under ₱2,000, as before) | Simulation 47656261037 | — | — | read 2026-12-06; no new ticket |
| Balance after CTL-843 (crop insurance): solo, server-4, server-8, la-nina pass Bad luck (farmer super 1.6 / 2.8 / 1.3 / 1.9 good days) and Roles even (16–20%); events-all warns at the edge: Roles even 21% off (band 20%), farmer's day 7 short 0.34 (≤ 0.33), Income in every event −₱203 (festival boom, animal disease: butcher) | Simulation 47670272654 | S | yes | read 2026-12-07; events-all goes with CTL-845 (event harm); re-read after it, no new ticket |
| Balance after CTL-846: solo vendor ₱1,054 / ₱1,217 passes (thin); server-4 ₱1,719 / ₱1,835 and server-8 ₱1,969 / ₱1,988 above (demand per stall); events-all and Income in every event as before (CTL-845 in review) | Simulation 47676496772 | S | yes | read 2026-12-07; CTL-848, CTL-849 |
| Balance after CTL-850 (weather from the world seed): solo vendor days 24–30 ₱1,185 (CTL-848 in review: ₱1,498); events-all Roles even 20% at the edge, 22% with CTL-848 (worker ₱1,433); Jobs vs business 11–15% everywhere | Simulation 47693256336, PR #244 | S | yes | read 2026-12-07; CTL-851 (worker perk), CTL-852 (measure), CTL-853 (board fills keep, #244 Q4) |
| Balance after CTL-849 (Early targets servers report only): solo Roles even 17% (worker ₱1,511/d), events-all 22% (worker ₱1,433/d); server-4 Roles even warns on the farmer above the median (₱2,052 vs ₱1,679), not the worker; the other warns as before (Jobs vs business 11%, Inputs from players 12–13%, Things to spend on 1–2%, Tycoon pace, regression scenarios' No runaway) | Simulation 47710068141 | S | yes | read 2026-12-07; CTL-851 decided (perk 18, worker band ₱1,200–1,800); server-4 farmer: re-read after CTL-852/853, ticket if it still warns |

## Earlier rounds

- 2026-12-05 (second): sprint 8 part B batch 2, CTL-814 to CTL-820 (pause menu, settings, saves, cave danger, high contrast, phone).
- 2026-12-05 (first): sprint 8 part B batch 1, CTL-808 to CTL-813 (animals, jobs, skills, bank, storms); all done.
- (none before 2026-12-05; sprints 5–8 part A were planned in claude.ai)
