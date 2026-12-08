# Sprint 11: village life, part 3 (M3): heart events and dating

Written 2026-12-08 by the PO check-in (the gap check is in [GAPS.md](GAPS.md)). Sprint 10 leaves CTL-892 and the
balance ticket CTL-893; this batch queues after them. Friendship (CTL-862 to CTL-864) gives hearts but nothing happens
when they fill: this batch adds the design doc's heart events (2, 4, 6, 8, 10 hearts), brings the six romance
candidates who are villagers into the village, and lets the player ask one out and go on dates. The proposal, the
wedding, the pet and children come in a later batch (D-1303, D-1304).

Sources: the design doc's Relationships, "Romance candidates" and "Jewelry, rings and marriage"; design sprint D13
([design-13.md](design-13.md): D-1302 dating), D7 ([design-07.md](design-07.md): D-701 talk box, D-703 hearts,
D-704 People), sprint 9's roster ([sprint-09.md](sprint-09.md)). Marco and Lena are AI neighbours in the doc's table,
not villagers: they date through the server's rules later (M4). Decisions: [DECISIONS.md](DECISIONS.md), rows of
2026-12-08 for CTL-894 to CTL-900. Status lives in [../STATUS.md](../STATUS.md).

Every ticket is Linux-buildable: D-1302's frames exist for dating; heart events use D-1302's "small scene" (no frame of
their own: the PO noted it in DECISIONS); no pack files (the six candidates' looks are already in atlas.json's `looks`:
dante, ivy, paolo, celine, raf, mika; new art is our art drawn by script on top of the highest `our-art-vN`, one
version per ticket that needs it); screenshots headless, Light and Dusk, portrait and landscape (CTL-872).

Rules for the whole sprint (as sprints 9 and 10):
- **Brains never watch heart events, ask anyone out or go on dates.** The sim-bots worlds play exactly as before: the
  30-day report and the world checks give the same numbers (say so in each engine PR).
- Every new roll uses its own stream (world seed, day, player, and the ticket's own salt), never the game's shared one.
- Every new number lives in one new nested group, `Tunables.relationships` (`RelationshipTunables`, added by CTL-894;
  CTL-899 adds its fields to it): `CONSTRUCTOR_SLOTS_LEFT` is 10.
- Each engine ticket bumps the save version once (after CTL-891's 29); older saves start empty for the new state.
- Every line of text a villager says stays ≤ 70 characters (as `VillagerLines`), English, sentence case.

## CTL-894: Heart events in the engine

Design doc Relationships (heart events at 2, 4, 6, 8 and 10 hearts); D-1302 ("played as the same small scene").
Depends on nothing.

- `RelationshipTunables` (`Tunables.relationships`): `heartEventHearts` [2, 4, 6, 8, 10], `heartEventMinutes` 30,
  `heartEventPoints` 20 (for watching), `goodReplyPoints` 30 (a beat's better reply; 2 beats, so a scene gives 20..80
  points: at most a loved gift's 80).
- `HeartEvents` (core:sim, data only): for each villager with events (the seven present now; CTL-897 adds the six), a
  `HeartEvent(villager, hearts, beats = 2, better: List<Int>)` per threshold: `better[i]` is the index (0 or 1) of
  beat i's better reply. Fixed data, no rolls (the text ticket CTL-895 writes the replies to match it).
- `Friendship.heartEventsSeen: Set<Int>` (the thresholds seen). `heartEventDue(player, villager)`: the lowest
  threshold ≤ the villager's hearts not yet seen, or null. Hearts never wait for an event (gifts and talk fill them as
  now); a player who jumped two thresholds sees the lower event first, the next one another day.
- `Action.PlayHeartEvent(villager, replies: List<Int>)`: the screen plays the scene first and sends the replies picked.
  Refused: `NotHere` (not a present villager), `NoHeartEventDue`, `HeartEventToday` (one heart event a day per player,
  `Player.heartEventOn` = the day), `InvalidReplies` (not one 0/1 a beat), `TooLate` (the clock rule of other
  actions). Accepted: `heartEventMinutes` on the clock, no stamina; points `heartEventPoints` + `goodReplyPoints` a
  better reply (the friendship cap applies); the threshold marked seen; `Outcome.heartEvent` (`HeartEventResult`: the
  villager, threshold, points change, hearts before and after).
- Save: version 30, `heartEventsSeen` empty and `heartEventOn` null for older saves; the tunables at their defaults.

**Acceptance criteria**
- [ ] Engine tests: due thresholds (none, the lowest unseen, two jumped), every refusal, points for 0/1/2 better
  replies, the cap, one a day, the clock; `HeartEvents` holds 5 events for each of the seven present villagers, each
  with 2 beats; save round trip and the v29 → v30 migration.
- [ ] `./gradlew :core:sim:desktopTest :tools:sim-bots:test` green; the bot report unchanged.

## CTL-895: Heart event scenes for the seven villagers (text)

Depends on CTL-894. core:ui, `HeartEventTexts.kt` (beside `VillagerLines.kt`): the words for the 35 scenes of
Grandma Pilar, Teddy, Rudy, Carmen, Mel, Ramon and Joel.

- Each scene: `setting` (one line: where and when, e.g. "The plaza fountain, after the market closes"), 2–4 opening
  lines (who says each: the villager or "you"), 2 beats (the villager's line, then two replies the player picks), and
  one closing line per reply quality (better / other). The better reply's index matches CTL-894's `better`.
- Content: each villager's events grow with the hearts: 2 a first real talk, 4 their work's trouble, 6 something from
  their past, 8 a favour or a secret, 10 what the player means to them (friendship, not romance: these seven are not
  romance candidates). Draw on the roster (roles, birthdays, loves) and the town's systems they run (Rudy's market,
  Carmen's loans, Teddy's tools, Mel's eatery, Ramon's forge, Joel's tricycles, Pilar's chapel and garden). Cozy, warm,
  never sad without comfort; no romance lines; Filipino village flavour (po, ate, kuya where natural), English only.
- The better reply is kind and listens; the other is never rude, just less attentive.

**Acceptance criteria**
- [ ] A test: every `HeartEvents` entry has text, 2 beats of 2 replies, every line ≤ 70 characters, no empty line.
- [ ] The PR lists two scenes in full for the PO review.

## CTL-896: Heart events on screen

Depends on CTL-894, CTL-895. D-1302's small scene; D-701's talk box; D-704's profile.

- **The offer:** talking to a villager with `heartEventDue` and no heart event today: after the greeting the talk box
  shows a heart line ("Teddy looks like he wants to talk.") and a **Spend time · 30 min** button beside Gift and Bye
  (`Icon/Heart`, our-art v15). Disabled with "Too late" by the clock rule.
- **The scene** (`WorldUiState.heartScene`, Compose state for the line index): the HUD and hotbar hide, a dark band
  across the top with the setting line, the world tinted (sunset tint from 17:00, the Dusk tint after 19:00), the
  villager's look and the player standing in front of the camera's centre; a text box at the bottom with the speaker's
  name and portrait; a tap (or E / Space / Enter) advances; at a beat, two reply chips (1 / 2 on desktop). After the
  closing line the scene sends `PlayHeartEvent(villager, replies)`; the hearts bar fills with "+0.6" and the toast
  "Spent time with Teddy". Back / Esc asks "Leave the scene? You can see it another day." (nothing sent).
- Walking, other actions and the pause menu wait while it plays (`holdsWalking`); never over a night card.
- **People app (CTL-864):** the profile's heart events read "2 hearts: seen · 4 hearts: next" (seen, next, then
  locked "At 6 hearts"); the "Coming later" text goes.
- **Village Guide (CTL-857):** no new day; Pilar's day 5 tip list gets "Friends have stories to share as your hearts
  grow." only if it fits the existing tips' length rule, else nothing.

**Acceptance criteria**
- [ ] ViewModel tests: the offer only when due and not today; the scene's lines and beats; the sent replies; Leave
  sends nothing; the profile's seen / next / locked.
- [ ] Headless screenshots under `docs/screenshots/CTL-896/`: the talk box with the offer, a scene line, a beat with
  the two replies, the profile; Light and Dusk, portrait and landscape.

## CTL-897: Six romance candidates come to the village

Depends on nothing (CTL-878's schedules, CTL-863's talk). Design doc "Romance candidates"; sprint 9's roster.

- core:model: `present = true` for `dante`, `ivy`, `paolo`, `celine`, `raf`, `mika` (the roster's order stays; the
  test "the present first" becomes "the original seven first"). `Villagers.ROMANCE` = those six (core:model), used by CTL-899.
- Tastes (`VillagerTastes`, core:sim), the roster's loves and dislikes plus these likes (PO, DECISIONS 2026-12-08):

  | id | Loves | Likes | Dislikes |
  |---|---|---|---|
  | `dante` | — (wood comes later) | `stone`, `clay`, `iron_bar`, every DISH | every FISH |
  | `ivy` | `chicken_soup` | every DISH, `egg` | `coal` |
  | `paolo` | `fruit_shake` (for coffee) | every SNACK, `braised_pork` | `clay` |
  | `celine` | `egg` | `rice`, `corn` (for flour), every SNACK | every FISH |
  | `raf` | `grilled_fish` | every FISH, `pork` | `clay` |
  | `mika` | `amethyst` (for jade) | `quartz`, every SNACK | `coal` |

- core:ui `VillagerLines` for each (greetings clear / rainy / storm, a line per gift reaction, again, birthday,
  possessive), as the seven have.
- Their day (`Schedules.kt`, `baseSchedule`), rest day Sunday as the others, lunch at the eatery 12:00–13:00:
  Dante at a `dante` post outside the Hardware Store 08:00–16:00 (he builds for Teddy); Ivy at an `ivy` post beside the
  Village Hall door 08:00–17:00 (the health desk); Paolo at the Library 09:00–15:00, then the plaza; Celine at a
  `celine` post on the plaza by the market 06:00–12:00 (the morning bread), then home; Raf at the Bridge 06:00–18:00
  (his tricycle); Mika the plaza 09:00, the Village Hall 11:00, the market 14:00, the plaza 16:00. Home at 20:00
  (Raf's at his house, `Raf's house`). Festival and rain rules as `scheduleOf` gives the others.
- Map: `docs/design/tools/gen_schedules.py` gains `home-dante`, `home-ivy`, `home-paolo`, `home-celine`, `home-mika`
  (near the School and the Playground, the west houses) and `home-raf` (in front of Raf's house), and the posts
  `dante`, `ivy`, `celine` (same checks: walkable, reachable, on no other spawn, door or use); run it and commit the
  map. `InteriorPathsTest` and the map tests stay green.
- They draw from their atlas looks (`Atlas.looks`), stand and walk like the seven, never block walking, talk and take
  gifts (no Shop button: none keeps a counter). The People app lists them; the calendar's birthday marks appear for
  them (present villagers).
- `HeartEvents` (CTL-894) gets their five events each (`better` data), so `heartEventDue` works for them; their text
  is CTL-898.

**Acceptance criteria**
- [ ] Tests: the six present, tastes table-tested, each schedule's stops reachable on the map (as CTL-878's test), no
  birthday on a festival or payday (still), `HeartEvents` covers all thirteen.
- [ ] Headless screenshots under `docs/screenshots/CTL-897/`: the plaza with Celine and Mika, a talk box with Ivy;
  Light and Dusk, portrait and landscape.
- [ ] Bot report unchanged (villagers don't touch the economy).

## CTL-898: Heart event scenes for the six candidates (text)

Depends on CTL-895, CTL-897. The same file and rules as CTL-895 for Dante, Ivy, Paolo, Celine, Raf and Mika (30
scenes). These six are romance candidates: 2 and 4 are friendship; 6 warms up; 8 is the moment they hope you'll ask
(a hint at the bracelet: "Ramon makes friendship bracelets, you know."); 10 is the confession, written so it reads well
whether or not you are dating them (no line assumes the player's gender). Mika's 6 is the doc's photo walk (no camera
yet: she shows you her favourite spots).

**Acceptance criteria**
- [ ] CTL-895's test covers all thirteen villagers.
- [ ] The PR lists two scenes in full for the PO review.

## CTL-899: Dating in the engine

Depends on CTL-894, CTL-897. D-1302; design doc "Jewelry, rings and marriage". Rules and numbers (PO, DECISIONS
2026-12-08):

- **The friendship bracelet**: a new catalog category `JEWELRY` and the item `friendship_bracelet` (₱250, keeps
  forever, not traded on the market or the board; a gift). Ramon sells it ready-made at the forge
  (`BuyBracelet`, the forge's hours and errand, price after inflation, `MoneyFlow.JEWELRY`, a sink and a want); a player
  with Mining 2 can make one there instead from 1 `quartz` + `braceletThreadPesos` ₱60 (`MakeBracelet`, 10 min,
  `MoneyFlow.JEWELRY`). Crafting at an anvil comes with the doc's crafting; then the forge's sale stays.
- **Asking out:** `GiveGift` of any JEWELRY item to a `Villagers.ROMANCE` villager at ≥ `askOutHearts` 8 hearts is an
  ask (`Outcome.gift.askedOut`): yes when the villager dates nobody and the player dates nobody else; the bracelet is
  taken, the gift's points apply. Otherwise (`DatingSomeoneElse`, the player already dating another) a kind no: the
  bracelet stays in the bag, no points, no gift used today. Below 8 hearts jewelry is a loved gift (as every
  villager's taste of JEWELRY: loved by the six, liked by the rest).
- `Player.partner: Partner(villager, since, lastDate)` (null = single); offline only the player can date (AI
  neighbours never). A courting gift: JEWELRY given to the partner gives `courtingGiftPercent` 150 of its points.
- **A date:** `GoOnDate(villager, place)` with the partner: places `RIVERSIDE_SUNSET` (free; the doc's beach until the
  coast map), `EATERY_DINNER` (₱190 after inflation, `MoneyFlow.MEALS`, counts as a meal for the player, Mel's
  hours), `PLAZA_STROLL` (free); only from `dateStartHour` 18:00 to 21:00 and when the partner's schedule has them free
  (not at their post); `dateMinutes` 120 on the clock, no stamina; one a day (`DateToday`). The scene's 2 beats:
  `dateBetter(seed, day, player, villager, place)` rolls each beat's better reply index from its own stream; the
  replies come with the action (`replies`, as `PlayHeartEvent`). Points `datePoints` 80 + `goodReplyPoints` a better
  reply. Refused: `NotDating`, `NotFree`, `TooEarly`, `TooLate`, `DateToday`, `NotEnoughCash`, `InvalidReplies`.
- `RelationshipTunables` gains `askOutHearts` 8, `courtingGiftPercent` 150, `datePoints` 80, `dateMinutes` 120,
  `dateStartHour` 18, `dateEndHour` 21, `dinnerPesos` 190, `braceletPesos` 250, `braceletThreadPesos` 60,
  `braceletMinutes` 10, `braceletMiningLevel` 2.
- Notices: none. Breaking up comes with the proposal batch (D-1303's separation).
- Save: version 31 (no partner, the new tunables at their defaults).

**Acceptance criteria**
- [ ] Engine tests: buying and making the bracelet (level, quartz, cash, hours), the ask at 7 and 8 hearts, the kind
  no, the courting gift, every date refusal, the date's points and dinner's meal and money, one a day, the roll's own
  stream (same seed → same better indexes; another player's dates don't move it), save round trip and v30 → v31.
- [ ] `./gradlew :core:sim:desktopTest :tools:sim-bots:test` green; the bot report unchanged (JEWELRY is never in the
  village demand; brains never buy it).

## CTL-900: Dating on screen

Depends on CTL-896, CTL-899. D-1302's frames (Figma page "Dating (D-1302)").

- **The forge** (CTL-806's sheet): a **Jewelry** tab: the friendship bracelet, **Buy · ₱250**, and **Make · 1 quartz +
  ₱60** (Disabled "Mining 2" below the level, "No quartz" without one).
- **Asking out:** in the gift picker (CTL-863), JEWELRY at ≥ 8 hearts to a candidate first asks: "Ask Ivy out? Jewelry
  given at 8 hearts asks Ivy to date you. She dates one person at a time." **Not now** / **Ask her out** (pronouns from
  the roster: add `pronoun` to `Villager`, she / he, the six's from the doc). Yes: the talk box line ("A bracelet? For
  me? ...Yes."), "Dating" beside the hearts, toast "You and Ivy are dating". The kind no: "I'm seeing someone. Still
  friends?" and the bracelet stays.
- **Date** in the talk box for the partner (in place of Gift's neighbour slot), the role line "Nurse · dating you";
  the **date sheet** (AdaptiveSheet): the three places (Riverside at sunset · free, Dinner at the eatery · ₱190, Stroll
  at the plaza · free), **Ask · Riverside at sunset**; before 18:00 it reads "Meet at 18:00" and sends `Wait` then
  `GoOnDate` (as the jobs board's wait); Disabled with why (Date today, Too late, She's working until 17:00).
- **The date scene** reuses CTL-896's scene (place tint: sunset for the riverside), text from core:ui `DateTexts.kt`:
  per place 2 opening lines and 2 beats, the better reply naming something the partner loves or likes (their tastes),
  the closing line; the toast "Date with Ivy: hearts up".
- **People app:** the partner's profile shows "Dating you · since Rainy 4", the last date; the list puts the partner
  first.
- Art: `Item/Friendship bracelet` and `Icon/Heart` exist (our-art v15).

**Acceptance criteria**
- [ ] ViewModel tests: the jewelry tab's buttons and reasons, the ask card only at ≥ 8 hearts for candidates, yes and
  no, the Date button only for the partner, the date sheet's wait and refusals, the sent actions, the profile.
- [ ] Headless screenshots under `docs/screenshots/CTL-900/`: the forge's Jewelry tab, the ask card, the date sheet, a
  date beat, the profile; Light and Dusk, portrait and landscape.
