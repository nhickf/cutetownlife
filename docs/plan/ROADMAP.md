# Roadmap

Milestones from the design doc's Build order. Sprints are about a week of evenings: 5–8 tickets, each one fits a
single CLI session.

| Milestone | Goal | Sprints | Status |
|---|---|---|---|
| M0 Web prototype | Visual reference only | — | done (frozen) |
| M1 Core sim + balance bots | The economy runs in Kotlin and the bots hit the Balancing targets | 1, 2 | **now** |
| M2 Offline vertical slice | One playable year on a phone: farm, stall, jobs, saves, tutorial | 3, 4, 5 | next |
| M3 Village life | NPCs, dating, festivals, incidents, story, Cozy People characters | 6+ | later |
| M4 Multiplayer | Ktor server, host and join, helpers, day sync, trade | later | later |
| M5 Growth and release | Transport, mining cave, Town level, shop, ads, store release | later | later |

## Design track (parallel)

[design-01.md](design-01.md): the PO designs the pixel-UI design system and the first screens in Figma while
sprints 1–2 build the engine. M2 tickets link to the approved frames.

## Sprint 1: the day loop (M1) → [sprint-01.md](sprint-01.md)

The engine plays a full day: action clock and stamina, a farm, the wholesale market, a stall, and the night
resolution, with the farmer and vendor bots reporting their income.

## Sprint 2: more ways to earn, balance gate (M1)

Planned, tickets written at the end of sprint 1:
- Animals: chickens and pigs (feed, eggs, growth, butcher), livestock permit.
- Side jobs: shifts with fixed start times and pay by Labor level.
- Skills and XP: the 11 skills, XP table, half XP after 30 repeats of the same action in a season.
- Cooperative: savings and micro-loans (fixed daily payment).
- Weather and storms: daily weather by season, storm damage table, rain waters crops.
- Butcher and side-job bots; the bots' day-1 and day-30 targets become CI failures instead of a report.

## Sprint 3–5: offline vertical slice (M2)

Planned as epics, broken into tickets one sprint ahead:
- **Saves** (core:saves): save files with okio, versions + migrations, autosave at day resolution.
- **App shell**: Koin (initKoin once per process), Navigation 3, core:designsystem basics, core:data repositories.
- **World renderer** (core:render): atlas, the village map from Tiled JSON, camera, depth sort, collision.
- **feature:world**: walk (joystick + tap), context button, HUD (clock, stamina, wallet), bottom sheets for the
  farm, market and stall.
- **feature:setup**: character creation and the tutorial week.
- **Night summary** screen and the in-game phone's first apps (calendar, prices).

## Open questions for Nhick

1. **Sprite atlas in the repo.** The game build needs the sprites. Can a processed atlas (PNG + JSON, generated from
   the packs) live in this private repo, or should the build pull it from your Drive? Needed before sprint 3.
2. **Sprint rhythm.** Planned as one week per sprint. Change it if your evenings say otherwise.
