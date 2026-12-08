# Sprint 14: village life, part 6 (M3): the whole village, two new dishes

Written 2026-12-09 by the PO check-in (the gap check is in [GAPS.md](GAPS.md)). Sprints 9 to 13 brought thirteen of
the twenty villagers into the world, friendship, dating, marriage, the pet and children. This batch brings the last
seven (Rosa, Ben, Lita, Tomas, Iris, Joy, Nora) into the village with their days, words and heart events, so the
town is whole, and adds the design doc's sweet rice cake and seafood platter with a small pantry at the cooperative.
They follow sprint 13's CTL-918 and CTL-919.

Sources: the design doc's "NPC roster" (Rosa, Ben, Lita, Tomas; Iris, Joy, Nora), "Stand-ins and the first
villagers", the dish table ("Cooking"); sprint 9's roster ([sprint-09.md](sprint-09.md)); sprint 11's CTL-897 and
CTL-898 ([sprint-11.md](sprint-11.md)), which this batch copies for the seven. Decisions: [DECISIONS.md](DECISIONS.md),
rows of 2026-12-09 for CTL-920 to CTL-925. Status lives in [../STATUS.md](../STATUS.md).

Every ticket is Linux-buildable. No Figma frame is new: the villagers use D-701 to D-704 and D-1302 as built; the
Kitchen sheet and the cooperative's tabs exist (CTL-887, CTL-908). Screenshots headless, Light and Dusk, portrait and
landscape (CTL-872).

Rules for the whole sprint (as sprints 9 to 13):
- **Brains never cook, buy pantry goods, talk or give gifts.** The sim-bots worlds play exactly as before: the 30-day
  report and the world checks give the same numbers (say so in each engine PR).
- **Maps (CTL-913):** a new spawn or post is added through `MapNeeds.kt` (feature:world desktopTest), `needs.json` and
  `NEEDS.md` regenerated (`MapNeedsTest -PwriteNeeds=true`), and **one placeholder object** each (`placeholder=true`,
  no tiles, no collider, touching nothing) at a free spot; the PR lists them under "Placeholders for Nhick". Never
  run the `gen_*.py` map scripts.
- Every line of text ≤ 70 characters, English, sentence case; a villager's pronoun from `Villager.pronoun`.
- Stand-ins (goods the game doesn't have yet) are listed per villager below and replaced when the goods exist.

## CTL-920: The last seven villagers in the engine and their words

Depends on nothing (CTL-862, CTL-863, CTL-894 as built). Design doc "NPC roster"; DECISIONS 2026-12-09 (CTL-920).

- core:model: `present = true` for `rosa`, `ben`, `lita`, `tomas`, `iris`, `joy`, `nora` (all twenty present; the
  roster's order stays). The Planting Festival's contest organiser becomes `joy` (the roster: "Organizes the Planting
  Festival"); the others stay.
- Tastes (`VillagerTastes`, core:sim; the roster's loves and dislikes, stand-ins and likes by the PO):

  | id | Loves | Likes | Dislikes |
  |---|---|---|---|
  | `rosa` | `bibingka` (a rice cake, until CTL-924's sweet rice cake) | `rice`, every DISH | `copper_ore`, `iron_ore`, `coal` ("junk ore") |
  | `ben` | `braised_pork`, `fruit_shake` (for coffee) | `pork`, `pork_bbq` | `pumpkin` |
  | `lita` | `chicken_soup` | `vegetable_stew`, `grilled_fish`, `egg` | `fried_egg_rice`, `pork_bbq` (fried food) |
  | `tomas` | `grilled_fish` | every FISH, `pork` | every SNACK ("anything sweet"; wins over the default snack like) |
  | `iris` | `amethyst`, `quartz` (for fossils and old books) | every DISH | — |
  | `joy` | `fruit_shake` (for mango) | every SNACK, `egg` | `coal` |
  | `nora` | `fruit_shake` (for coffee) | every DISH, every SNACK | — |

- `HeartEvents.BY_VILLAGER` gets their five events each (2, 4, 6, 8, 10 hearts; 2 beats; `better` data), so
  `heartEventDue` works for all twenty. None is a romance candidate (`Villagers.ROMANCE` unchanged).
- core:ui `VillagerLines` for each (greetings clear / rainy / storm, a line per gift reaction, again, birthday,
  possessive), in character: Rosa the long-serving Chief who wants the road rebuilt; Ben loud, cheerful, Rosa's rival
  and oldest friend; Lita the health worker who worries about everyone (Ivy's mother); Tomas quiet, the night patrol,
  knows every secret and tells none; Iris the librarian who loves rare finds; Joy the day care teacher who will teach
  the player's children; Nora the Village Daily editor who hates being lied to.

**Acceptance criteria**
- [ ] Tests: all twenty present; the seven's tastes table-tested (Tomas dislikes a snack, Rosa loves bibingka);
  `HeartEvents` covers all twenty; every line ≤ 70 characters; no birthday on a festival or payday (still); the
  Planting contest's organiser is Joy.
- [ ] Bot report and world checks unchanged.

## CTL-921: Looks for Ben, Lita, Tomas, Iris and Joy (art)

Depends on nothing. Rosa and Nora have looks (D-1701); the other five don't.

- art-dev: add `ben`, `lita`, `tomas`, `iris`, `joy` to `docs/design/atlas/characters-v1.json`'s `looks`, each a list
  of existing layer ids only (body, eyes, clothes, shoes, hair, accessories, the creator's ids such as `body/5`,
  `hair/wavy-0`; no new pixels, nothing from a pack added to git). Pick from the roster: Ben a big cheerful councilor
  (a shirt, short hair), Lita older (grey or dark hair in a bun, a plain top), Tomas a dark jacket, short hair, Iris
  `acc/glasses-3` and long hair, Joy a bright top and a ponytail. Each look distinct from the other nineteen at a
  glance (different hair or top colour). The merge into develop builds the next atlas by itself (Build atlas).
- Note the five in the file's `note` line (CTL-921).

**Acceptance criteria**
- [ ] The atlas build's JSON check passes (every layer id exists); `SpriteNamesTest` green.
- [ ] Headless screenshot `docs/screenshots/CTL-921/looks.png`: the seven new villagers' `CharacterFigure` side by
  side (placeholders if the pinned atlas doesn't have them yet; say so in the PR).

## CTL-922: The seven walk their day on screen

Depends on CTL-920, CTL-921 (CTL-878's schedules, CTL-897's pattern). D-701, D-704.

- `SCHEDULED_VILLAGERS` gains the seven after the candidates, in roster order. Their days (`baseSchedule`, rest day
  Sunday as the others, lunch at the eatery 12:00–13:00 unless said, home stops `home-<id>`):
  - Rosa: the Village Hall 08:00–17:00 at the room's `chief` spawn (a new Haunt `CHIEF`: room `village-hall`, work, no
    counter), the plaza 17:00, home 20:00.
  - Ben: the Village Hall 09:00–12:00 (HALL), the market room 13:00–16:00 (MARKET_HALL, the market committee), the
    plaza 16:00, home 21:00 (in front of Ben's house).
  - Lita: a `lita` post beside Ivy's health desk 08:00–15:00 (Haunt `LITA_POST`, work), the plaza 15:00, home 19:00.
  - Tomas: home until 17:00 (he sleeps by day), the eatery 17:00, a `tomas` post on the plaza's south side 18:00 to
    the day's end (Haunt `WATCH`, work: rain doesn't move it). The schedule supports a stop past 21:00; if it doesn't
    yet, add that.
  - Iris: the Library 08:00–17:00 (LIBRARY; a second tile beside Paolo), home 19:00.
  - Joy: a `joy` post at the School's door 07:30–15:00 on school days (Mon–Fri, not a festival: CTL-918's rule; on
    other days the plaza 09:00), the Playground 15:00–17:00 (the place's nearest walkable tile), home 19:00.
  - Nora: the Village Hall 09:00, the plaza 11:00, the market room 14:00, the eatery 17:00, home 20:00.
  Festival and rain rules as `scheduleOf` gives the others.
- Map needs (CTL-913): spawns `home-rosa`, `home-ben`, `home-lita`, `home-tomas`, `home-iris`, `home-joy`,
  `home-nora`, and posts `lita`, `tomas`, `joy` on village-v1; each a placeholder object. The map check lists them as
  warnings for Nhick; the game walks them to the placeholder spots until he places them.
- They draw from their atlas looks (placeholder figures until the atlas has CTL-921's), stand and walk like the
  others, never block walking, talk and take gifts (no Shop button), play heart events (CTL-923's words; until then
  `heartScene` returns null and no offer shows). The People app lists them; the Calendar's birthday marks show.
- The Chief's desk (`chief-desk`, Permits) works as before; Rosa standing behind it doesn't change its hours.

**Acceptance criteria**
- [ ] Tests: each new schedule's stops reachable on the map (CTL-878's test), Tomas at his post at 22:00 on a rainy
  day, Joy at the School door on a weekday and not on Sunday, `MapNeedsTest` and the map check green (placeholders
  warn only), `InteriorPathsTest` green.
- [ ] Headless screenshots under `docs/screenshots/CTL-922/`: the Village Hall with Rosa and Ben, the plaza at night
  with Tomas, a talk box with Joy; Light and Dusk, portrait and landscape.
- [ ] PR lists "Placeholders for Nhick".

## CTL-923: Heart event scenes for the seven (text)

Depends on CTL-920. Copies CTL-898.

- core:ui `heartScene(id, hearts)` for the seven at 2, 4, 6, 8 and 10 hearts (35 scenes): setting, 2–4 opening
  lines, 2 beats whose better reply sits at `HeartEvents`' `better` index, the two closings. Friendship, not romance.
  Arcs (PO): Rosa the road and her retirement (10: she asks the player to keep the village going); Ben his feud with
  Rosa (8: why they never stopped being friends); Lita the check-up days and Ivy (10: she thanks you for looking after
  the village's health); Tomas the night (6: a secret he keeps for a neighbour, never told; 10: he shows you the
  village from the bridge at night); Iris the museum she dreams of (10: the first display); Joy the kids and the
  Planting Festival (mentions the player's children only when `Player.family` has one: two variants of one line);
  Nora the paper (8: a story she won't print because it would hurt someone).
- Every line ≤ 70 characters.

**Acceptance criteria**
- [ ] Tests: 35 scenes exist, each beat's better index matches `HeartEvents`, every line ≤ 70 characters, Joy's line
  with and without a child.
- [ ] Headless screenshot: one scene each for Tomas (Dusk tint) and Rosa (Day); portrait and landscape.

## CTL-924: Sweet rice cake, seafood platter and the pantry (engine)

Depends on nothing (CTL-886 cooking). Design doc dish table; DECISIONS 2026-12-09 (CTL-924).

- Catalog (`items.json`): `sweet_rice_cake` (DISH, ₱120, +20 stamina, keeps 3 days), `seafood_platter` (DISH, ₱900,
  +50, keeps 1 day); a new category `PANTRY` with `coconut_milk` (₱30 a can, keeps 5 days) and `sugar` (₱20 a kg,
  keeps 60 days). Pantry goods are not in the village demand (never traded), can be stored and gifted (neutral
  unless a taste says otherwise).
- Recipes (`Tunables.cooking.recipes`): `sweet_rice_cake` = 1 kg rice + 1 coconut milk + 1 kg sugar → 4 portions,
  Cooking 4; `seafood_platter` = 1 kg squid + 1 kg crab + 1 kg round scad → 2 portions, Cooking 6. Batch time and
  stamina as the other recipes.
- `BuyPantry(itemId, amount)` at the cooperative in its hours (as `BuyBait`: an errand, price after inflation,
  `MoneyFlow.PANTRY`, a new sink; refusals `CooperativeClosed`, `NotOnMenu` for a non-pantry id, `InvalidQuantity`,
  `NotEnoughCash`).
- Tastes: `pilar` and `rosa` love `sweet_rice_cake` (Pilar's `rice` stand-in becomes a like; Rosa keeps `bibingka` as
  a like); `tomas` dislikes it (sweet); `joy` likes it. The design doc's "festival favorite": every villager's likes
  include it unless they love or dislike it (as the snacks' default like).
- Save: the next free save version adds the two recipes to an older save's cooking tunables (any other saved value
  stays); its migration test.

**Acceptance criteria**
- [ ] Tests: both recipes cook from the right goods and refuse below their level; `BuyPantry`'s refusals and flow;
  the save migration; the tastes above; pantry goods never appear in the market's demand or the board's goods.
- [ ] Bot report and world checks unchanged (brains never cook or buy pantry goods).

## CTL-925: The new dishes and the pantry on screen

Depends on CTL-924 (CTL-887's Kitchen sheet, CTL-908's cooperative tabs).

- The Kitchen sheet lists the two recipes in its order (cheapest dish first), locked rows dimmed with "Cooking 4" /
  "Cooking 6", as the others.
- The cooperative's third tab becomes "Bait · Treats · Pantry": a Pantry section under the treats, a row each for
  coconut milk and sugar with its own stepper and Buy · ₱N (→ `BuyPantry`), the engine's refusal on a Disabled button;
  toast "Bought 2 coconut milk for ₱60.". Every role.
- The bag's Food tab shows the new dishes (their stamina); the gift picker and the chest take pantry goods (a "Pantry"
  group under Goods, or in Goods if the picker has no room; say which in the PR).
- Art (art-dev, our art drawn by script on the latest `our-art-vN.png`, no pack pixels): `Dish/Sweet rice cake`,
  `Dish/Seafood platter`, `Item/Coconut milk`, `Item/Sugar`, 16 x 16 each, in the palette of the existing dishes
  (CTL-887's braised pork); the next `our-art-v(N+1).png/json` with a note line.

**Acceptance criteria**
- [ ] VM tests: the pantry rows, Buy, refusals; the two Kitchen rows locked and unlocked.
- [ ] Headless screenshots under `docs/screenshots/CTL-925/`: the Kitchen sheet with both rows, the cooperative's
  Pantry section; Light and Dusk, portrait and landscape.
- [ ] `SpriteNamesTest` green.
