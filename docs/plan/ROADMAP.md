# Roadmap

Milestones from the design doc's Build order. Sprints are about a week of evenings: 5–8 tickets, each one fits a
single CLI session.

| Milestone | Goal | Sprints | Status |
|---|---|---|---|
| M0 Web prototype | Visual reference only | — | done (frozen) |
| M1 Core sim + balance bots | The economy runs in Kotlin and the bots hit the Balancing targets | 1 ✓, 2 ✓, 3 ✓, 4 ✓ | done |
| M2 Offline vertical slice | One playable year on a phone: farm, stall, fishing, jobs, saves, tutorial | 5, 6, 7, 8 | **now** |
| M3 Village life | NPCs, dating, festivals, incidents, story, Cozy People characters | 6+ | later |
| M4 Multiplayer | Ktor server, host and join, helpers, day sync, trade | 23+ | next (sprint 23 planned 2026-12-10) |
| M5 Growth and release | Transport, mining cave, Town level, shop, ads, store release | 25+ | next (sprint 25 planned 2026-12-11) |

## Design track (parallel)

[design-01.md](design-01.md): the PO designs the pixel-UI design system and the first screens in Figma while
sprints 1–2 build the engine. M2 tickets link to the approved frames. **D1 done.**

[design-02.md](design-02.md): D2, the rest of the M2 screens (title and saves, the in-game phone, animals, jobs and
skills, bank and cooperative, storms and pass-out, settings). **D2 done.**

[design-03.md](design-03.md): D3, the rest of the phone (calendar, market board, messages), the first village map
in Tiled, and weather leftovers, ready before sprint 4 starts M2. **D3 done** when D-304 is merged.

[design-04.md](design-04.md): D4, economy round 2 on screen (Hardware Store, upkeep and wish list, economy events,
round 2 edits).

[design-05.md](design-05.md): D5, interiors: the room kit, your house, the Hardware Store, the cooperative and the
market, and how being inside looks on screen.

[design-06.md](design-06.md): D6, in-world feedback: floating text, tool and farm effects, targeting and the
context button, and the edges of the day.

[design-07.md](design-07.md): D7, shopkeepers and talking: the talk box, the cast behind the counters, gifts,
and people in the world.

[design-08.md](design-08.md): D8, desktop and controller (pause menu, key help, glyphs, rebinding), the missing
icons, and the house ladder.

[design-09.md](design-09.md): D9, festivals and requests: the festival day, contest mini-games, the service board and
requests, festival extras.

[design-10.md](design-10.md): D10, multiplayer: hosting a game, joining one, the shared day (sleeping, helpers,
other players in the world), and talking with emotes and quick phrases.

[design-11.md](design-11.md): D11, fishing and mining: spots and the cast, the quarry, the cave and cave-ins,
smelting and selling (sprints 7 and 8 build from it).

[design-12.md](design-12.md): D12, collections and photos: the collection book, the village museum and Hall of Fame,
photo mode, and photos in the village (group photos, the photo contest, the Village Daily).

[design-13.md](design-13.md): D13, the wardrobe and eating (M2 gaps), then family: dating, the proposal and the wedding,
the pet and children.

[design-14.md](design-14.md): D14, village politics and the news: offices and elections, being in office and the public
ledger, the reporter and the Village Daily, scandals and village incidents.

[design-15.md](design-15.md): D15, transport and the growing town: the region map and trips, vehicles, transport jobs,
town levels and the late game.

[design-16.md](design-16.md): D16, the missing art: the cast from Cozy People layers, vehicles, the places beyond the
village, the Town-level buildings and the hats on the frame grid.

[design-17.md](design-17.md): D17, the D16 art in the game (atlas v2 lists, the cast as looks, the village map
v2 with the Town-level lots), a check of the sprint 8 screens against the engine, and the sound and music cue list.

## Sprint 1: the day loop (M1) → [sprint-01.md](sprint-01.md)

The engine plays a full day: action clock and stamina, a farm, the wholesale market, a stall, and the night
resolution, with the farmer and vendor bots reporting their income.

## Sprint 2: more ways to earn, balance gate (M1) → [sprint-02.md](sprint-02.md)

Rule fixes from sprint 1, animals, side jobs, skills and XP, the cooperative, storms, and the Balancing targets as
a failing CI check for the farmer, vendor, butcher and worker.

## Sprint 3: the world simulator, and our growth decisions run through it (M1) → [sprint-03.md](sprint-03.md)

Sprint 2's bots are all `pending PO` because no rule lets income grow (PR #28). Sprint 3 first builds a world
simulator: many players on the real engine for 5 years, scenarios as files, play styles (careful, casual, greedy,
idle), CSV data, what-if overrides and sweeps, and checks for "not broken, balanced, satisfying". Then it codes the
Growth model's rules (NPC fill-the-gap, population, animal products, one shift a day, plot leasing and quality, stall
upgrades, AI neighbors in a new `core:ai`, selling live animals at a market price) and reports what the simulator finds. The output is findings that become
design doc decisions. About four weeks; M2 starts after the fixes they lead to.

## Sprint 4: economy round 2 (M1) → [sprint-04.md](sprint-04.md)

The findings and the what-if runs showed an economy that pays too much early, has nothing to spend on, never needs
players to trade, and grows its money supply ~33% a season whatever the tuning. Sprint 4 builds the design doc's
answers (Design Reviews E1–E5): core roles start with their permit, round 2 numbers, brains that keep feed money,
a 12% wholesale spread with corn as feed, an NPC household budget, economy events (fuel hike, conflict overseas,
drought, bumper harvest, animal disease, festival boom, inflation), tools with wear, house upgrade 1 and land tax,
and the marketplace board with a player-trade check. CTL-401 (the sprite atlas) runs alongside.

## Sprint 5: the world on screen, part 1 (M2) → [sprint-05.md](sprint-05.md)

From the title into the village and back: round 2's last decisions (vendor buy orders), saves, the design system,
the app shell with the game repository, the renderer, walking with the HUD, and sleeping to end and autosave the
day. Sprint 6: farm, market, stall and night sheets, character creation and the tutorial. Sprint 7: animals, jobs,
bank, storms, the phone apps, settings, and a device pass.

## Sprint 6: the world on screen, part 2 (M2) → [sprint-06.md](sprint-06.md)

The first week playable: characters in the atlas (v2), the farm, the wholesale market and Hardware Store, the stall
with haggling, the night summary and wake-up with passing out, eating with the meal cap, and character creation with
the tutorial week and Grandma Pilar's first-season goal.

## Sprint 7: fishing and mining (M2) → [sprint-07.md](sprint-07.md)

Fishing (the Fisher core role) and mining (a sub-role) in the engine and the simulator, each with its brain and
back-solved numbers (Design Reviews F1, F2, M12, M13), then fishing on screen. Sprint 8: mining on screen and the rest
of the M2 screens (animals, jobs and skills, bank, phone apps, storms, settings) and a device pass.

## Sprint 8: economy fixes, mining on screen, the rest of M2 → [sprint-08.md](sprint-08.md)

Part A: feed corn, roles compared per day (the fisher), buyers for every mined good, and mining on screen (quarry,
cave and cave-ins, smelting and selling). Part B: the remaining M2 screens from D-1704's check.

## Sprint 5–8: offline vertical slice (M2)

Planned as epics, broken into tickets one sprint ahead:
- **Saves** (core:saves): save files with okio, versions + migrations, autosave at day resolution.
- **App shell**: Koin (initKoin once per process), Navigation 3, core:designsystem basics, core:data repositories.
- **World renderer** (core:render): atlas, the village map from Tiled JSON, camera, depth sort, collision.
- **feature:world**: walk (joystick + tap), context button, HUD (clock, stamina, wallet), bottom sheets for the
  farm, market and stall.
- **feature:setup**: character creation and the tutorial week.
- **Night summary** screen and the in-game phone's first apps (calendar, prices).

## Open questions for Nhick

1. ~~Sprite atlas in the repo~~ **Decided:** the atlas lives on Drive (`Assets/Atlas/vN/`, generated and versioned),
   not in the repo; the build downloads the pinned version. The atlas script and download task are a sprint 4
   ticket (world renderer epic). See design-03.md.
2. **Sprint rhythm.** Planned as one week per sprint. Change it if your evenings say otherwise.
