# Sprint 9: village life, part 1 (M3)

Written 2026-12-07 by the PO check-in (the first M3 batch; the gap check is in [GAPS.md](GAPS.md)). The villagers who
already stand in the world get friendship, talk and gifts; then requests and the festival contests. Romance, NPC
routines (walking their day), heart events and friendship with AI neighbours come in later batches.

Sources: the design doc's Relationships section ("NPC roster (decided)" and its "Friendship numbers" paragraph),
design sprints D7 ([design-07.md](design-07.md): D-701 to D-704) and D9 ([design-09.md](design-09.md): D-901 to
D-903), the Calendar (D-301, CTL-822). Decisions: [DECISIONS.md](DECISIONS.md), rows of 2026-12-07 for CTL-862 to
CTL-868. Status lives in [../STATUS.md](../STATUS.md).

Every ticket is Linux-buildable: no Figma, no pack files (new art is our art drawn by script, or looks made of layer
ids the atlas already lists), screenshots headless.

Rules for the whole sprint:
- **Brains never talk, gift, take requests or enter contests.** Requests and contests only run in a world with at
  least one human player (`players.any { it.human }`), so the sim-bots worlds (no humans) play exactly as before:
  the 30-day report and the world checks must give the same numbers (say so in each engine PR).
- Every new roll uses its own stream (world seed, day, and the ticket's own salt), never the game's shared one.
- Every new number lives in `Tunables` in a nested group (Tunables has few constructor slots left, CTL-854).

## The roster (decided; design doc "NPC roster", stand-ins by the PO 2026-12-07)

Twenty named villagers (the four marked AI in the doc are AI neighbours, players with a brain; their friendship is a
later batch). Seven stand in the world now (`present`); the other thirteen have their birthdays on the calendar's
data but can't be met yet. Tastes are catalog item ids (`core/sim/catalog/items.json`); a category name means every
item of it. Goods the doc names that the game doesn't have yet (sweet rice cake, jade, coffee, flowers,
strawberries, watermelon, gold bars, rubies, ...) are **stand-ins** below until those items exist; anything not
listed is neutral. Loved beats liked; disliked beats liked.

| id | Name | Role | Birthday | Present | Loves | Likes | Dislikes |
|---|---|---|---|---|---|---|---|
| `pilar` | Grandma Pilar | Chapel caretaker | Cool 16 | yes | `amethyst` (for jade), `rice` (for sweet rice cake) | every DISH | — |
| `teddy` | Teddy | Hardware Store owner | Typhoon 19 | yes | `iron_bar` | `stone`, `gravel`, `clay`, `copper_bar`, `silver_bar` | every FISH |
| `rudy` | Rudy | Wholesale market manager | Dry 17 | yes | `fruit_shake` (for cold drinks) | every CROP | — |
| `carmen` | Carmen | Cooperative manager | Typhoon 26 | yes | `fruit_shake` | `egg`, `corn` | — |
| `mel` | Mel | Eatery owner | Rainy 11 | yes | any CROP of GOLD quality | every DISH, `egg`, `chicken_meat`, `pork` | `clay` |
| `ramon` | Ramon | Blacksmith | Cool 2 | yes | `silver_bar` (for gold bars) | `copper_ore`, `iron_ore`, `silver_ore`, `coal`, `copper_bar`, `iron_bar` | — |
| `joel` | Joel | Tricycle dispatcher, junkshop | Dry 1 | yes | `grilled_fish` | `silver_ore`, `quartz`, `amethyst` | `pumpkin` |
| `rosa` | Rosa | Village Chief | Dry 5 | no | — | — | — |
| `ben` | Ben | Councilor | Rainy 21 | no | `pork` | — | `pumpkin` |
| `lita` | Lita | Village Health Worker | Cool 7 | no | `chicken_soup` | — | — |
| `tomas` | Tomas | Night watchman | Typhoon 4 | no | `grilled_fish` | — | — |
| `iris` | Iris | Librarian | Rainy 14 | no | — | — | — |
| `joy` | Joy | Day care teacher | Dry 13 | no | — | — | `coal` |
| `nora` | Nora | Village Daily editor | Typhoon 23 | no | — | — | — |
| `dante` | Dante | Carpenter | Cool 5 | no | — | — | every FISH |
| `ivy` | Ivy | Nurse | Typhoon 24 | no | `chicken_soup` | — | — |
| `paolo` | Paolo | Freelance developer | Typhoon 27 | no | — | — | — |
| `celine` | Celine | Baker | Cool 14 | no | `egg` | — | every FISH |
| `raf` | Raf | Tricycle driver | Rainy 1 | no | `grilled_fish` | — | — |
| `mika` | Mika | Junior reporter | Cool 26 | no | `amethyst` (for jade) | — | — |

No birthday falls on a festival or a payday (tested).

## CTL-862: Villagers and friendship in the engine

Design doc "NPC roster" and "Friendship numbers"; D-701, D-703. Depends on nothing.

- core:model: `Villager(id, name, role, birthday: GameDate-like (season, day), present)` and `Villagers.ALL` (the
  table above, as code like `Calendar.festivals`); `Calendar.birthdays` / `birthdaysOn(season, day)`. Tastes live in
  core:sim (`VillagerTastes`, they name catalog items): loves, likes, dislikes as item ids or categories, plus Mel's
  GOLD-quality-crop rule. `reactionTo(villager, itemId, quality)`: `LOVED`, `LIKED`, `NEUTRAL`, `DISLIKED`.
- `Tunables.friendship` (`FriendshipTunables`): `pointsPerHeart` 100, `maxPoints` 1,000, `talk` 20, `loved` 80,
  `liked` 45, `neutral` 20, `disliked` −100, `birthdayPercent` 200 (positive reactions only: a disliked gift on a
  birthday stays −100), `request` 100, `contest` 100.
- `Player.friendship: Map<String, Friendship>`: `points` (0..1,000), `met`, `talkedOn` (the day of the last talk),
  `giftedOn`, `seen` (item id → the reaction this player has seen, for the gift picker and the profile).
  `Player.reputation: Int` (0 up; raised by CTL-865 and CTL-867, nothing else yet). No decay.
- Actions (no clock, no stamina; the screen checks reach):
  - `Talk(villagerId)`: `met = true`; the first talk of a day gives `talk` points. Refused `NotHere` for a villager
    that isn't `present`.
  - `GiveGift(villagerId, itemId, quality)`: one unit from the bag (oldest batch of that quality first); the
    reaction's points (× `birthdayPercent` on their birthday when positive), clamped; `seen[itemId]` set; met.
    Refused: `NotHere`, `AlreadyGifted` (once a villager a day), `CantGive` (tools, bait, gear), `NotInBag`.
    The `Outcome` says the reaction, the points change and hearts before and after, and whether it was a birthday.
- Notices (CTL-858's inbox, `from = VILLAGE_HALL`): `BIRTHDAY_TOMORROW` (args: the villager id) the night before
  the birthday of every villager the player has met.
- Save: the next version; older saves start with no friendships and reputation 0.

**Acceptance criteria**
- [ ] Engine tests: the reaction table for each present villager (one loved, one liked, one disliked or neutral);
  Mel's GOLD rule; talk once a day; one gift a day; the birthday doubling (and a disliked gift not doubled); the clamp
  at 0 and 1,000; every refusal; the birthday notice only for met villagers; save round trip and migration.
- [ ] core:model test: no birthday on a festival or a payday, at most 6 a season, ids unique.
- [ ] `./gradlew :core:sim:desktopTest :tools:sim-bots:test` green; the PR says the bot report is unchanged.

## CTL-863: Talk and gifts on screen (D-701, D-702, D-703)

Figma pages "Talk (D-701)", "Cast (D-702)", "Gifts (D-703)". Depends on CTL-862.

- **The talk box** (D-701) for every present villager: portrait, name, role, hearts "N of 10" with a bar to the next
  heart; the line; choices **Gift** (hidden once they had a gift today), **Shop** at a counter in its hours (as
  today), **Bye**. Opening it sends `Talk` once a day. The existing counter talk boxes (Teddy, Rudy, Carmen, Mel)
  become this box.
- **Lines** (data, not code: one file in core:ui, `VillagerLines.kt`, English): per present villager a greeting
  for a clear day, a rainy day and a storm-warning day; a line per reaction (loved, liked, neutral, disliked); an
  "again" line after today's gift; and the birthday greeting. Write them in each villager's voice from the roster's
  "About" column in the design doc (copied here: Pilar warm and old-fashioned, Teddy careful with money, Rudy up at
  4 a.m. and knows every price, Carmen believes in a plan, Mel feeds the village, Ramon gruff, Joel knows every
  rumour). Short: one line each, ≤ 70 characters.
- **Who stands where:** Teddy, Rudy, Carmen and Mel at their counters as today. **Grandma Pilar** at a new `pilar`
  spawn beside the plaza fountain, 07:00–17:00 every day. **Ramon** beside the forge and **Joel** beside the
  junkshop in their engine hours (`blacksmithOpens..Closes`, the junkshop's). Spawns added by the gen scripts in
  `docs/design/tools/` (never edit composeApp's copies). Looks: add `ramon` and `joel` to `characters-v1.json`'s
  looks from layer ids it already lists (Ramon: dark skin, short dark hair, apron-like clothes; Joel: cap or short
  hair, shirt and pants) — no new pack rects. Outside their hours they are not drawn.
- **The context button** reads **Talk** on a villager in reach (D-603); a tap on one beside you talks.
- **The gift picker** (D-703): the bag sheet titled "A gift for <name>", same tabs and grid; tools Disabled; a banner
  on their birthday ("Her birthday today: a gift counts double"); the selected item's line says the reaction you've
  seen ("Loved last time") or nothing; **Give** and **Back**. Refusals toast the engine's reason.
- **Reactions:** the emote pops over their head for 1.5 s, the hearts line updates with a green "+N" or red "−N"
  (points shown as a share of a heart is fine: "+0.8"), then the reaction line.
- **Our art v21** (art-dev, `docs/design/tools/gen_emotes.py` on top of `our-art-v20.png`): `Emote/Love` (heart),
  `Emote/Smile`, `Emote/Flat`, `Emote/Frown` as 16 × 16 speech bubbles in the style of `Emote/Wave`, and
  `Prop/Contest table` (32 × 24, a table with a cloth and a ribbon, for CTL-868). Earlier rects unchanged; the note
  says what's new.

**Acceptance criteria**
- [ ] ViewModel tests: the talk box for a counter and for Pilar; Talk sent once a day; Gift hidden after a gift;
  the picker's birthday banner and seen line; each reaction's emote and line; Pilar only drawn in her hours.
- [ ] Headless screenshots (Light and Dusk, phone and landscape) under `docs/screenshots/CTL-863/`: the talk box with
  Pilar, the gift picker on a birthday, a loved reaction, Teddy's counter talk box.

## CTL-864: The People app and birthdays on the calendar (D-704, D-301)

Figma pages "People (D-704)", "Calendar (D-301)". Depends on CTL-862 (screens can land before or after CTL-863).

- The phone's **People** tile (`PhoneApp.People`, `Icon/Heart`; the home grid grows to 9 tiles): tabs **All** ·
  **Shops** · **AI** (AI: "AI neighbours come later." for now). A row per met villager: portrait, name, role,
  birthday, the hearts bar with the level. Unmet villagers don't show; empty: "Talk to people to meet them."
- **Profile** (tap a row; Back / Esc to the list first, then home): portrait, role, hearts bar ("4 of 10"),
  birthday; **Gifts**: loved / liked / disliked items this player has seen (`seen`), and "Gift given today" or not;
  **Their day** from 2 hearts: where they stand and when (the hours from CTL-863: "At the Hardware Store, 8:00 to
  18:00"), below 2 hearts "Get to know them better to learn their day."; **Heart events** 2, 4, 6, 8, 10 as locked
  rows "Coming later".
- **Calendar** (CTL-822): `Mark/Birthday` on the birthdays of present villagers (met or not; the village is small);
  the day detail names them ("Mel's birthday") and their loved gifts once seen. Wide layout as today.
- The morning card's line on a birthday of a met villager ("It's Mel's birthday today."), and the Messages thread
  shows CTL-862's `BIRTHDAY_TOMORROW` ("Mel's birthday is tomorrow.") with the notice texts in core:ui.

**Acceptance criteria**
- [ ] ViewModel tests: rows only for met villagers; tabs; profile below and above 2 hearts; seen gifts; calendar
  marks and detail; the morning line; the notice text.
- [ ] Headless screenshots (Light and Dusk, phone and wide) under `docs/screenshots/CTL-864/`: the list, a profile
  at 3 hearts, the calendar season with two birthdays.

## CTL-865: Requests in the engine (D-903)

D-903; DECISIONS 2026-12-07 (CTL-865). Depends on CTL-862.

- `Tunables.requests` (`RequestTunables`): `perDayMin` 1, `perDayMax` 3, `afterLandfall` +2, `maxOpen` 6,
  `maxTaken` 3, `countMin` 3, `countMax` 10, `payPercent` 150, `dueDaysMin` 1, `dueDaysMax` 5, `xp` 10.
- `GameState.requests`: `Request(id, kind = BRING, requester (villager id, present only), itemId, count, pay,
  postedOn, dueDay, takenBy?)`. Rolled each night for the next morning (only with a human in the world), from the
  world seed and the day: how many (1–3, +2 the morning after a landfall), up to `maxOpen` open; each a present
  villager, a good the wholesale market trades today (crops, eggs, meat, fish), a count, the due day. Pay = count ×
  the good's wholesale middle that day × `payPercent`, rounded to ₱10.
- Actions (no clock): `TakeRequest(id)` (refused `RequestGone`, `TooManyRequests` past `maxTaken`, `AlreadyTaken`),
  `DropRequest(id)` (back to the board, no penalty), `FinishRequest(id)`: the count of the good from the bag (any
  quality, oldest first; `NeedItems` otherwise), pays `pay` (`MoneyFlow.REQUEST_PAY`, a faucet), +`friendship.request`
  points with the requester, `reputation` +1, `xp` to the player's core skill (`XpAction.REQUEST`).
- At night a request past its due day leaves the board; a taken one writes a notice `REQUEST_EXPIRED` (args:
  requester, item) from `VILLAGE_HALL`. No hearts lost, nothing charged.
- Save: the next version; older saves start with no requests.

**Acceptance criteria**
- [ ] Engine tests: rolls are deterministic and bounded (per day, open, landfall bonus), none without a human; pay
  rounding; take / drop / finish and each refusal; the faucet line; friendship, reputation and XP; expiry and its
  notice; save round trip and migration.
- [ ] `./gradlew :core:sim:desktopTest :tools:sim-bots:test` green; the bot report unchanged.

## CTL-866: Requests on screen (D-903)

Figma page "Requests (D-903)". Depends on CTL-865 and CTL-863.

- **The jobs board** (CTL-810) gets tabs **Jobs** · **Requests** · **Mine (n)**. A request card: the requester's
  portrait and name, "Bring 5 tomatoes", the pay (`Glyph/Peso`, green), "You have 3", the days left ("Due tomorrow",
  "2 days left"). **Take it** (Disabled with "You have 3 requests" past the cap) and, under Mine, **Drop**.
- **The phone's Market board app** (CTL-825) gets a third tab **Requests** with the same cards and Take, so requests
  can be read and taken anywhere.
- **The request mark** (`Mark/Request`) floats over a drawn villager with an open request, and over the requester of
  one you took, until it's done.
- **Finishing:** the requester's talk box (CTL-863) offers **Give 5 tomatoes** first while the bag holds them →
  `FinishRequest`; float text (money, heart) over them and a toast "Request done: Mel paid ₱300."
- The morning card's line for an expired request ("Mel found her tomatoes elsewhere."), and the Messages notice text.

**Acceptance criteria**
- [ ] ViewModel tests: the three tabs; take, the cap, drop; the mark over the requester; Give in the talk box only
  with the items; the toast; the morning line.
- [ ] Headless screenshots (Light and Dusk) under `docs/screenshots/CTL-866/`: the Requests tab, Mine, the talk box
  with Give, the phone tab.

## CTL-867: Festival contests in the engine (D-901, D-902)

D-901, D-902; DECISIONS 2026-12-07 (CTL-867). Depends on CTL-862.

- core:model: each `Festival` gets its contest: `Contest(kind: JUDGED | PLAYED, name, organiser (villager id),
  entries)`:

  | Festival | Contest | Kind | Entries | Organiser |
  |---|---|---|---|---|
  | Summer Fruit Fair (Dry 10) | Best fruit | judged | `tomato`, `eggplant`, `pumpkin` (fruiting crops, until fruit exists) | Rudy |
  | Village Fiesta (Dry 22) | Best meat or eggs (prizes × 2) | judged | `egg`, `chicken_meat`, `pork` | Mel |
  | Planting Festival (Rainy 3) | Rice-planting race | played | — | Pilar |
  | Rainy Day Bazaar (Rainy 18) | Best catch | judged | every FISH | Carmen |
  | Rice Harvest Thanksgiving (Typhoon 6) | Best rice | judged | `rice` | Pilar |
  | Neighbors' Day (Typhoon 20) | Repair-and-help | played | — | Teddy |
  | Harvest Fair (Cool 12) | Best crop | judged | every CROP | Rudy |
  | Christmas Festival (Cool 25) | Lantern walk | played | — | Pilar |

- `Tunables.contest` (`ContestTunables`): `opens` 12:00, `closes` 18:00, `prizes` ₱800 / ₱400 / ₱200,
  `fiestaPrizePercent` 200, `reputation` 3 / 2 / 1, `judgedMinutes` 10, `playedMinutes` 60, `playedStamina` 10,
  `autoScore` 60, `maxPlayedScore` 104, `neighborScoreMin` 35, `neighborScoreMax` 85, quality points GOLD 60 /
  SILVER 40 / NORMAL 20, `freshnessMax` 16, `freshnessPerDay` 2, `care` 10.
- `EnterContest(itemId, quality)` for judged (the unit leaves the bag: the judges keep it) or `EnterContest(score)`
  for played (`score` 0..`maxPlayedScore`; Auto sends `autoScore`). Score of a judged entry: quality points +
  max(0, 16 − 2 × days since the batch arrived) + care 10. Refused: `NoContestToday`, `ContestClosed` (hours),
  `ContestCancelled` (a typhoon landfall that day), `AlreadyEntered`, `NotAnEntry`, `NotInBag`, `TooTired`.
- AI neighbours enter every contest held (when a human is in the world): a score rolled from the world seed, the day
  and the player, `neighborScoreMin..Max`; no goods, clock or stamina.
- Results in the night (a step before `CASH_FLOWS` writes them; prizes paid in `CASH_FLOWS`): ranked by score, ties
  to the earlier entry (neighbours count as entering at `closes`). The top three get the prize (× 2 at the Fiesta)
  out of `GameState.villageFund` (`MoneyFlow.CONTEST_PRIZE`, a transfer; a fund that runs short pays what it holds),
  reputation, and a ribbon (`Player.ribbons`: festival, year, place). Every human entrant gets
  `friendship.contest` points with the organiser. `NightSummary` gets the results (`ContestResult`: the top three
  with names and scores, the player's own place and score); a notice `CONTEST_RESULTS` from `VILLAGE_HALL`.
- Save: the next version; older saves start with no entries or ribbons.

**Acceptance criteria**
- [ ] Engine tests: each festival's contest and entries; the judged score (quality, freshness, care); played clamp
  and Auto; every refusal; the typhoon cancel; neighbour scores deterministic; ranking and ties; prizes from the fund
  (Fiesta × 2, a short fund); reputation, ribbons, organiser points; no contest without a human; save round trip.
- [ ] `./gradlew :core:sim:desktopTest :tools:sim-bots:test` green; the bot report unchanged.

## CTL-868: The festival day on screen (D-901, D-902)

Figma pages "Festival day (D-901)", "Contests (D-902)". Depends on CTL-867 (and CTL-863's `Prop/Contest table`;
draw a placeholder box if the atlas doesn't have it yet).

- **The plaza** on a festival day from 12:00: the festival's bunting (`Deco/Bunting`, `Deco/Bunting planting`,
  `... harvest`, `... christmas`; plain for the others) strung across it, `Deco/Parol` on the lamps at Christmas,
  and the **contest table** (map object `use: contest`, added by a gen script in `docs/design/tools/`). The Rainy
  Day Bazaar's table stands in the cooperative room. The HUD notice at noon: "The festival has started at the
  plaza." The Calendar's day detail and CTL-858's festival-tomorrow notice name the contest.
- **The contest sheet** (the context button **Talk** at the table): the contest's name, organiser and rule, the
  prizes, the hours ("Entries close at 18:00"). Judged: the bag's entries for this contest with their score
  preview from the engine's rule (quality, freshness, care), the best preselected, **Enter**. Played: the cost
  (60 min, 10 stamina), **Auto** (score 60) or **Play**. After entering: "You're entered. Results tonight."
  Refusals as the engine's reasons (Closed, Cancelled for the typhoon).
- **Play** (D-902, Compose state only): the timing bar, a marker sliding back and forth; tap (Space, click) over the
  zone: Perfect (6 px) +10, Good (24 px) +6, Miss 0; ten beats; +4 when stamina is above half; three Perfects in a
  row speed the marker up a little, a Miss slows it back. Dressed per contest (seedlings, lantern steps, hammer
  blows) with labels or simple shapes until art comes. The "Your run" card shows the score and what Auto would have
  given; **Enter score** sends `EnterContest(score)`.
- **Results:** after the night summary (and before the morning card), a card: the contest, the top three with
  `Icon/Ribbon first/second/third`, names and scores, your place and score, the prize and "+3 reputation"; OK, a tap
  or the first step closes it.

**Acceptance criteria**
- [ ] ViewModel tests: the plaza dressed only on festival days from 12:00; the sheet for a judged and a played
  contest; the score preview matches the engine; Auto; the mini-game's scoring as a pure function (beats → score);
  the results card.
- [ ] Headless screenshots (Light and Dusk, phone and landscape) under `docs/screenshots/CTL-868/`: the plaza on the
  Planting Festival, a judged sheet, the timing bar, the results card.
