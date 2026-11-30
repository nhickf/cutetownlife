# Design sprint D17: art in the game, sound, and the sprint 8 screens

D16 drew the missing art, but the game can't show it yet. The atlas build still reads `our-art-v5.json` by default,
and the cast recipes (`cast-v1.json`) aren't looks in `characters-v1.json`. The village map has no chapel, no
waiting shed and no Town-level lots, and the plaza stall is placeholder boxes. Nothing has been planned for sound
beyond the volume sliders in Settings (D-207). Sprint 8 builds the rest of the M2 screens from pages drawn months
ago. D17 closes all three gaps.

Same loop as before: one Figma page per ticket where there is something to see, notes under "D-170x result", and one
PR per ticket into `develop`. Changes to `docs/design/atlas/` and `docs/design/maps/` run CI because the build reads
them. Those tickets keep the build green and leave the `tools/atlas` code alone. If a code change is needed, the
result names it as a CTL ticket for the PO.

**The packs come first** (D16's rule): only what the packs lack is drawn as our art, by a script in
`docs/design/tools/`. Pack-derived previews stay private: in Figma or in chat, never in git.

| Id | Deliverable | Status |
|---|---|---|
| D-1701 | The atlas lists for v2: every our-art sprite from v6 to v19 that a screen or map uses goes in the lists, with names the code can look up (`vehicle-*`, `Place/*`, `Sign/*`, `Town/*`, the hats as character layers). The fifteen D-1601 cast recipes become named looks in `characters-v1.json`, beside player, pilar, teddy, carmen, rudy and mel. Also a list of what atlas v2 holds and its size against the 2048 cap, plus the one-line change that makes `our-art-v19.json` the default (a CTL ticket, not done here) | in progress: the PO added 11 adult cast looks (marco, lena, dante, ivy, paolo, celine, raf, mika, rosa, nora, teen-girl) and `acc/beard-0` to `characters-v1.json` for atlas v2, built with `our-art-v19`; left for this ticket: the children (bea, jun, child-girl need the child body), glasses and the red earring as acc layers, the hats, the v2 contents list |
| D-1702 | The village map, second version (`village-v2.tmj`, from `gen_village.py`): the chapel and waiting shed on the plaza road; the stall drawn from pack pieces (the summer pack's food cart or the town pack's market stall) instead of boxes; the Town-level lots (school, health center, rural bank, restaurant, repair shop, barber shop), each an object with a `townLevel` property so they appear as the town grows; the founder's statue spot and the plaque wall. `village-v1.tmj` stays until the app switches (a CTL ticket). Figma: the map preview at each town level | todo |
| D-1703 | Sound and music: a cue list for every screen and moment (title, each season by day and night, rain and typhoon, interiors, the night summary, festivals, a wedding, the cave, fishing, UI clicks and confirms, tools, coins, level-up, haggles), each cue with its loop or one-shot behaviour, priority, ducking and the Settings group it belongs to (Music, Sound effects or Ambience, D-207). Plus a mix sheet: target loudness, how cues fade, and which cues muffle indoors (D-504). The packs we have go against the list; anything missing becomes a shopping list with license notes. Written to `docs/design/audio/cues.json`, which the code reads later | todo |
| D-1704 | Sprint 8 screens check: compare each screen sprint 8 builds (mining on screen, animals D-203, jobs and skills D-204, bank and cooperative D-205, the phone apps D-202, D-301 and D-302, storms D-206, settings D-207, and the desktop and controller additions from D-801 to D-805) with what the engine does now (Tunables, nested groups, contracts, the board, goals, eating, haggling). Each screen gets a verdict: it matches; it needs listed edits; or it needs a new frame, drawn on the ticket's Figma page. The result gives sprint 8's PO a table to write tickets from | todo |

**Order:** D-1701 first (it decides the names D-1702 places), then D-1702, then D-1704 (sprint 8 needs it before it
starts), then D-1703.

**Waiting on Nhick:** for D-1701 to show anything in the game, atlas v2 must be built from these lists, uploaded as
`Assets/Atlas/v2/` and pinned. For D-1703, the music and sound packs must be on Drive. The Assets folder has none
today (searched 2026-12-01), so the result starts as a shopping list unless the packs get uploaded first.

## Acceptance (every ticket)

- English only in game text. Names match the doc (the cast, places, buildings).
- No raw pack file or pack-derived image in git. Scripts, JSON lists and maps only.
- `./gradlew :tools:atlas:test` and `desktopTest` stay green when `docs/design/atlas/` or `docs/design/maps/` change
  (the map parser and atlas inputs are tested).
- The result names every follow-up CTL ticket it needs, with its one-line scope.
