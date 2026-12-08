# Sprint 12: village life, part 4 (M3): the proposal, the wedding, married life, the pet

Written 2026-12-08 by the PO check-in (the gap check is in [GAPS.md](GAPS.md)). Sprint 11 gave heart events and
dating; this batch lets a dating player propose, hold the wedding, live with the spouse (a daily chore), and keep a
pet. Children and the next generation come in the next batch (D-1304's rest).

Sources: the design doc's "Jewelry, rings and marriage", "Married life", "Pets"; design sprint D13
([design-13.md](design-13.md): D-1303 proposal and wedding, D-1304 family), D11's D-1104 (rings and bands art),
sprint 11 ([sprint-11.md](sprint-11.md)). Decisions: [DECISIONS.md](DECISIONS.md), rows of 2026-12-08 for CTL-901 to
CTL-908. Status lives in [../STATUS.md](../STATUS.md).

Every ticket is Linux-buildable: D-1303 and D-1304 have Figma frames (no Figma tools in the cloud: build from the
notes below and design-13.md); art exists in our art (`Item/Engagement ring`, `Item/Wedding bands`, `Pet/Cat`,
`Pet/Dog`, `Furniture/Pet bed`, `Item/Pet treat`; v16 / v20); the one new piece (`Item/Fine ring`) is our art drawn
by script in CTL-904. Screenshots headless, Light and Dusk, portrait and landscape (CTL-872).

Rules for the whole sprint (as sprints 9 to 11):
- **Brains never propose, marry, set chores or keep pets.** The sim-bots worlds play exactly as before: the 30-day
  report and the world checks give the same numbers (say so in each engine PR). Rings, bands and pet treats are never
  in the village demand (as JEWELRY).
- Every new roll uses its own stream (world seed, day, player, and the ticket's own salt), never the game's shared one.
- Marriage numbers go into `Tunables.relationships` (`RelationshipTunables`); the pet's into one new nested group
  `Tunables.pets` (`PetTunables`, CTL-907): `CONSTRUCTOR_SLOTS_LEFT` goes 9 → 8 and `TunablesSlotsTest` says so.
- Each engine ticket bumps the save version once, to the next free number (31 now; CTL-901 is 32 if built first);
  older saves start empty for the new state, tunables at their defaults.
- Every line of text a villager says stays ≤ 70 characters, English, sentence case; no line assumes the player's
  gender (the villager's pronoun comes from `Villager.pronoun`).
- Offline only the player marries (AI neighbours never). Marriage between players waits for the server (M4).

## CTL-901: Rings, bands and the proposal in the engine

Depends on CTL-899. Design doc "Jewelry, rings and marriage"; D-1303. Numbers: DECISIONS 2026-12-08 (CTL-901).

- **Catalog** (JEWELRY, keep forever, not in the village demand): `simple_ring` (₱3,000), `fine_ring` (₱6,000),
  `wedding_bands` (₱2,500; the pair is one item).
- **Ramon's forge** (the forge's hours and errand, prices after inflation, `MoneyFlow.JEWELRY`):
  - `BuyRing(tier)`: SIMPLE or FINE, ready-made.
  - `MakeRing`: with Mining `ringMiningLevel` 5, a simple ring from 1 `silver_bar` + 1 `amethyst` + `ringMakePesos`
    ₱300, `ringMakeMinutes` 30.
  - `MakeBands`: Mining 5, 2 `silver_bar` + `bandsMakePesos` ₱200, 30 min, into the bag at once.
  - `OrderBands`: anyone, `bandsOrderPesos` ₱2,500 paid now; `Player.bandsOrder` = the day; the bands are in the bag
    the next morning (OVERNIGHT_JOBS; one order at a time, `BandsOrdered`).
  - Refused: the forge's hours (`ShopClosed` as Smelt), `SkillTooLow`, `NotEnoughGoods`, `NotEnoughCash`,
    `TooLate`, `BandsOrdered`.
- **Proposing:** `GiveGift` of a ring (`simple_ring` or `fine_ring`) to the partner (`Player.partner`) at
  `proposeHearts` 10 hearts is a proposal: always yes. The ring is taken, the gift's points apply (courting 150%),
  `Player.engaged = Engagement(villager, ring: RingTier, since)`; `Outcome.gift.proposed = true`. A ring to anyone
  else, or below 10 hearts, is a loved gift (JEWELRY's taste) and no proposal. Engaged players can't ask anyone else
  out; `GoOnDate` keeps working.
- **Break up** (`BreakUp`, from dating or engaged, no clock): `Player.partner` and `engaged` cleared; nothing lost
  (friendship kept, the ring is not returned). One line of the doc's separation, the married one is CTL-905.
- `RelationshipTunables` gains `proposeHearts` 10, `simpleRingPesos` 3,000, `fineRingPesos` 6,000,
  `ringMiningLevel` 5, `ringMakePesos` 300, `ringMakeMinutes` 30, `bandsMakePesos` 200, `bandsOrderPesos` 2,500.
- Save: the next version (no engagement, no band order).

**Acceptance criteria**
- [ ] Engine tests: buying both rings, making a ring and the bands (level, goods, cash, hours, clock), ordering the
  bands (paid, in the bag next morning, one at a time), the proposal at 9 and 10 hearts, to the partner only, the
  ring taken, the engagement set; a ring to a non-partner is a gift; break up from dating and engaged; save round
  trip and the migration.
- [ ] `./gradlew :core:sim:desktopTest :tools:sim-bots:test` green; the bot report unchanged.

## CTL-902: The wedding in the engine (the day, moving in)

Depends on CTL-901. D-1303. Numbers: DECISIONS 2026-12-08 (CTL-902).

- `SetWeddingDay(day, place)` while engaged: place `PLAZA` (the chapel's stand-in) or `VILLAGE_HALL`; the day at least
  `weddingLeadDays` 7 days out, never a festival day (`Calendar.festivalOn`), never the partner's or the player's
  birthday (the player's: none yet), at most one wedding a world a day. Needs `wedding_bands` in the bag at setting.
  Refused: `NotEngaged`, `TooSoon`, `FestivalDay`, `BirthdayDay`, `DayTaken`, `NeedBands`. `Engagement.day/place`.
  Setting again before the day moves it (same rules).
- **The day:** `Wedding(villager, ring)` from `weddingStartHour` 10:00 to `weddingEndHour` 12:00. `HoldWedding` at the
  place in those hours (`NotHere`, `NotWeddingDay`, `TooEarly`, `TooLate`): `weddingMinutes` 120 on the clock, the
  bands taken, `Player.spouse = Spouse(villager, since)`, partner and engagement cleared, reputation
  `+weddingReputation` (simple 10 / fine 20), the villager's friendship marked `married`; `Outcome.wedding`
  (`WeddingResult`: villager, ring, guests 12 / 24, reputation). A fine ring's day sets the village demand multiplier
  to `fineWeddingDemandPercent` 115 that day (multiplied with storm, festival and payday, capped as they are).
- **Missed:** the day ends without the wedding → the night moves it to the first allowed day ≥ `weddingMissedDays` 3
  on; nothing lost. A notice `WEDDING_MOVED` (VILLAGE_HALL; args villager, new day).
- **Notices:** `WEDDING_TOMORROW` (VILLAGE_HALL, args villager, place) on the eve, as BIRTHDAY_TOMORROW.
- **Moving in:** the morning after, `Spouse.movedIn = true`, and the spouse's piece (a `PLANT`) goes to the furniture
  box (`PlayerNight.spouseMovedIn`). The spouse sleeps in the player's bed (no second bed).
- `RelationshipTunables` gains `weddingLeadDays` 7, `weddingStartHour` 10, `weddingEndHour` 12, `weddingMinutes` 120,
  `simpleWeddingReputation` 10, `fineWeddingReputation` 20, `simpleWeddingGuests` 12, `fineWeddingGuests` 24,
  `fineWeddingDemandPercent` 115, `weddingMissedDays` 3.
- Save: the next version (nobody married).

**Acceptance criteria**
- [ ] Engine tests: every refusal of setting the day (7 days, festival, birthday, taken, bands), moving it; holding it
  (place, hours, clock), the result by ring, reputation, the demand multiplier on a fine day only, the missed day moved
  with its notice, the eve notice, moving in the next morning with the plant in the box; save round trip and the
  migration.
- [ ] `./gradlew :core:sim:desktopTest :tools:sim-bots:test` green; the bot report unchanged (brains never marry, so
  the demand multiplier never fires in sim worlds).

## CTL-903: Proposal and wedding words (text)

Depends on CTL-901. core:ui, `MarriageTexts.kt` (beside `DateTexts.kt`), for each of the six candidates:

- `proposalScene(villagerId, ring)` → `HeartScene` (CTL-895's shape): a setting (where you stand), 2 opening lines, one
  beat whose two replies are both warm (better = 0), the yes line, the closing. The fine ring's scene names the ring.
- `weddingScene(villagerId, place, ring)` → `HeartScene`: Grandma Pilar speaks (at both places until a Chief exists),
  2 opening lines (Pilar), one beat ("Put on the band": two replies, both warm), the partner's vow line, Pilar's
  closing; the guest line counts 12 or 24.
- `movedInLine(villagerId)` ("Ivy moved in. Her things are in the house."), `spouseGreeting(villagerId, weather)`
  (clear / rainy / storm, as greetings), `choreLines(villagerId, chore)` (asked, done in the morning), the separation
  card's text, the notice texts for WEDDING_TOMORROW and WEDDING_MOVED (`NoticeTexts`).

**Acceptance criteria**
- [ ] A test: every candidate has every scene and line, no empty line, every line ≤ 70 characters.
- [ ] The PR lists one proposal and one wedding scene in full for the PO review.

## CTL-904: The proposal and the wedding on screen (D-1303)

Depends on CTL-900, CTL-902, CTL-903. Figma page "Proposal + wedding (D-1303)" (notes in design-13.md).

- **The forge's Jewelry tab** (CTL-900) gains the rings and bands: Simple ring · ₱3,000, Fine ring · ₱6,000, Make a
  simple ring (Mining 5 · 1 silver bar + 1 amethyst + ₱300), Make the bands (Mining 5 · 2 silver bars + ₱200), Order
  the bands · ₱2,500 ("Ready tomorrow morning"; "Ordered" while waiting). Disabled with the engine's reasons.
- **Proposing:** a ring in the gift picker for the partner at 10 hearts asks first: "Propose to Ivy? At 10 hearts Ivy
  says yes. A finer ring makes a bigger wedding: more guests, more reputation." **Not now** / **Propose**. Then CTL-896's
  scene with `proposalScene` and the love emote; toast "You and Ivy are engaged".
- **Setting the day:** the partner's talk box shows **Wedding** (in the Date slot's row); the wedding sheet
  (AdaptiveSheet): place chips (The plaza · The Village Hall), the day picker (the calendar's month grid from CTL-822,
  disallowed days dimmed with why on tap), the bands line ("In bag", or "Make or order the bands at Ramon's forge"),
  **Set · Rainy 12, plaza** → `SetWeddingDay`. The Calendar marks the day with the heart icon (`Icon/Heart`, PO row for
  CTL-904) and the detail "Your wedding with Ivy · 10:00, plaza"; the phone's Today card names it.
- **The day:** from 10:00 the context button at the place reads **Wedding** → the scene (`weddingScene`): guests stand
  around the place (the present villagers' looks, up to 12 or 24 standing on walkable tiles around it, from the
  Ambient picker's open-ground rule), Pilar in front; after the closing `HoldWedding`; toast "Married! You both wear
  the wedding bands now." The hearts row reads **Married**.
- **Moving in:** the morning card's first line is `movedInLine`; from then the spouse's schedule ends at your house
  door (home = your house) and the People app puts them first with "Married · since Rainy 12".
- **Break up** (CTL-901): the People profile of the partner (dating or engaged) has **Break up** with a ConfirmDialog
  ("You stay friends. The ring is not returned.").
- Art: `Item/Engagement ring` is the simple ring; draw `Item/Fine ring` (16 x 16, a gold band and a red stone, the
  engagement ring's shape) as our art on top of the highest `our-art-vN` with a script in `docs/design/tools/`, commit
  the next `our-art-v(N+1).png/json` (earlier rects unchanged, a note line).

**Acceptance criteria**
- [ ] ViewModel tests: the jewelry rows and reasons, the propose card only for the partner at 10 hearts, the sheet's
  allowed and disallowed days and the bands line, the sent actions, the wedding button only on the day in the hours at
  the place, the guests count, the morning line, break up.
- [ ] Headless screenshots under `docs/screenshots/CTL-904/`: the Jewelry tab, the propose card, the wedding sheet, a
  wedding scene beat with guests, the calendar's wedding day; Light and Dusk, portrait and landscape.

## CTL-905: Married life in the engine: the spouse's chore, separation

Depends on CTL-902. D-1303's "A daily chore" and "Separation". Numbers: DECISIONS 2026-12-08 (CTL-905).

- `SetChore(chore, everyDay)` for a moved-in spouse (no clock): `WATER_CROPS` or `FEED_ANIMALS` (Mind the stall waits
  for M4's helpers); `Spouse.chore`, `Spouse.choreEveryDay`; `Just today` (everyDay false) clears after the morning it
  runs. One chore a day: setting after 06:00 runs tomorrow. Refused: `NotMarried`, `NotMovedIn`, `NothingToWater`
  (no planted plot), `NoAnimals`.
- **At 06:00** (the morning steps, before any action): WATER_CROPS waters every planted plot that isn't watered (as
  WATER, with the player's watering can: no can, no chore; the can's condition wears as the player's would); FEED_ANIMALS
  feeds the herd as `FeedAnimals` from the player's feed stock (what the stock covers). No stamina, clock or XP for the
  player; `MorningSummary.chore` (`ChoreResult`: chore, plots watered or animals fed, short = what lacked).
- **Separate** (`Separate`, no clock): spouse cleared, the friendship kept (no longer `married`), no money or reputation
  cost, the spouse's plant stays in the box; the spouse goes home (their old schedule).
- Save: the next version (no chores).

**Acceptance criteria**
- [ ] Engine tests: every refusal; watering (planted only, the can's wear, no can), feeding (stock, short), every day
  vs just today, set after 06:00 runs tomorrow, the morning result; separation keeps friendship and costs nothing; save
  round trip and the migration.
- [ ] `./gradlew :core:sim:desktopTest :tools:sim-bots:test` green; the bot report unchanged.

## CTL-906: Married life on screen

Depends on CTL-904, CTL-905.

- The spouse's talk box: `spouseGreeting`, **Chore** (in the Date slot), Gift, Bye; Date stays for the evening.
- The chore sheet: Water the crops / Feed the animals (Disabled with the engine's reason), **Every day** / **Just
  today**, **Ask** → `SetChore`; "Tomorrow at 6:00" after 06:00. The talk line `choreLines(asked)`.
- The morning card's line from `MorningSummary.chore` (`choreLines(done)`, "watered 6 plots", or what lacked).
- The People profile: "Married · since Rainy 12", the chore, **Separate** with a ConfirmDialog using CTL-903's text.

**Acceptance criteria**
- [ ] ViewModel tests: the chore button only for a moved-in spouse, the sheet's options and reasons, the sent action,
  the morning line, separate.
- [ ] Headless screenshots under `docs/screenshots/CTL-906/`: the spouse's talk box, the chore sheet, the morning card
  with the chore line, the profile; Light and Dusk, portrait and landscape.

## CTL-907: The pet in the engine

Depends on nothing. Design doc "Pets"; D-1304. Numbers: DECISIONS 2026-12-08 (CTL-907, and the pet bed row of this
check-in).

- `PetTunables` (`Tunables.pets`): `treatPesos` 40, `careMinutes` 5, `findChancePercent` 10, `neglectDays` 7,
  `strayDay` 3, `petBedPesos` 300.
- **Catalog:** `pet_treat` (category `PET_FOOD`, ₱40, keeps 30 days, not in the village demand). `BuyPetTreat(amount)`
  at the cooperative's animals counter (its hours, an errand, after inflation, `MoneyFlow.PETS`, a sink).
- `FurnitureKind.PET_BED` (1 x 1, `hasUse` true so KeepUsePath keeps it reachable), sold at the Hardware Store for
  `petBedPesos` (FurnitureTunables' price map gets it), sprite `Furniture/Pet bed`.
- `Player.pet: Pet(kind CAT | DOG, name, caredOn, lastCaredOn, atPilar)` or null. `GameState.newSolo` (and NewGame)
  take the pet choice (`PetChoice` CAT / DOG / NONE, name by core:common's Names); a chosen pet comes with a pet bed
  in the box.
- **The stray:** a human with no pet and no stray answered gets `Player.strayOffer = kind` (rolled CAT or DOG from its
  own stream) the morning of their `strayDay`-th play day, or the first morning after a migration when that day passed.
  `AdoptStray(name)` makes it the pet (with a pet bed in the box); `DeclineStray` clears the offer for good.
- **Care:** `CarePet(itemId, quality)` beside the pet (the screen sends it there): 1 `pet_treat`, or 1 unit of any
  FISH, `chicken_meat` or `pork` from the bag (oldest first); `careMinutes` on the clock, no stamina; once a day
  (`CaredToday`); refused `NoPet`, `PetAway`, `NotFood`, `NotInBag`, `TooLate`.
- **Perk:** the morning after a care day, at `findChancePercent` from its own stream (seed, day, player): a dog finds 1
  of `quartz`, `copper_ore`, `amethyst` (equal odds); a cat brings 1 kg `tilapia`; into the bag,
  `MorningSummary.petFind`. The dog's guarding and the cat's mice wait for theft and pests.
- **Neglect:** `neglectDays` 7 nights without care → `atPilar = true` and a notice `PET_AT_PILAR` (VILLAGE_HALL, args
  pet name). `BringPetHome` while talking to Pilar (present, `NotHere`) takes 1 `pet_treat` and sets `atPilar` false,
  counts as care. Pets never die or get hurt.
- Save: the next version (no pet; the stray rule offers one to existing players).

**Acceptance criteria**
- [ ] Engine tests: the pet chosen at a new game with its bed, the stray's day (new game and migrated save), adopt and
  decline, every care refusal, the foods, once a day, the find's own stream and odds (same seed → same finds; a test
  over many days near 10%), neglect after 7 nights and the notice, bringing it home; the treat purchase; the pet bed's
  price and placement; save round trip and the migration; `TunablesSlotsTest` at 8.
- [ ] `./gradlew :core:sim:desktopTest :tools:sim-bots:test` green; the bot report unchanged (brains have no pets).

## CTL-908: The pet on screen (D-1304)

Depends on CTL-907. Figma page "Family (D-1304)" (notes in design-13.md).

- **Character creation** (feature:setup, CTL-607): a **Pet** step after the role: Cat · Dog · None chips with
  `Pet/Cat` / `Pet/Dog`, a name field (default "Mochi" for the cat, "Bantay" for the dog; Names rules), "With none, a
  stray may find you in the first week." `NewGame` carries it.
- **At home:** the pet stands on the tile in front of its placed pet bed (or beside the player's bed while the pet bed
  is in the box), one still frame (no walk frames yet), never blocking walking. In reach the context button reads
  **Pet** → the care sheet: the foods the bag holds (pet treat, fish, meat), **Feed and pet · 5 min** → `CarePet`; the
  love emote over the pet, "Mochi purrs. Petted and fed today: happy." Disabled "Cared today". The cat purrs, the dog
  wags (the line only).
- **The cooperative's** Bait tab becomes **Bait · Treats**: the pet treat with a stepper → `BuyPetTreat`. The Hardware
  Store's Furniture tab lists the pet bed.
- **The stray:** the morning card's first line "A stray dog is waiting by your door." and a card: **Name it** (field)
  / **Not now** (keeps the offer one more morning, then `DeclineStray`) → `AdoptStray`.
- **The find:** the morning card's line "Bantay dug up an amethyst." / "Mochi brought you a tilapia."
- **Neglect:** the morning card "Mochi is staying with Grandma Pilar. Bring a pet treat to take Mochi home."; Pilar's
  talk box shows **Take Mochi home** (Disabled "Needs a pet treat") → `BringPetHome`.
- **People app:** a **Family** group at the top: the spouse (CTL-906) and the pet (name, kind, "Cared today" or the
  days since).

**Acceptance criteria**
- [ ] ViewModel tests: the creation step and `NewGame`, the pet drawn at home, the Pet verb and its sheet, the sent
  actions, the stray card, the find and neglect lines, Pilar's button, the Family group.
- [ ] Headless screenshots under `docs/screenshots/CTL-908/`: the creation step, the pet at home with the Pet button,
  the care sheet, the stray card, the Family group; Light and Dusk, portrait and landscape.
