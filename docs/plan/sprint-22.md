# Sprint 22: village life, part 14 (M3): jewelry crafting, the young adult's choice, the next generation

Written 2026-12-10 by the PO check-in (the gap check is in [GAPS.md](GAPS.md), round of 2026-12-10, third). The last
offline M3 gaps: crafting jewelry from the deep cave's jade, gold and rubies (the doc's Jewelry table: copper ring,
silver necklace, jade charm, ruby ring), and the end of the family line the doc promises (a young adult helps at home
or starts their own life; retiring into a young adult to keep playing). They follow sprint 21's CTL-968.

Sources: the design doc's "Mining" (Jewelry table: "Gems are cut at a crafting bench (Mining 6) into rings, necklaces
and charms. Jewelry sells at the gift market and festivals and makes a loved birthday gift"), "Dating, marriage and
family" (Children: "A young adult can join your business as a helper, or move out and start their own life in the
village, adding to the town's population"), "Long game" (1. Next generation: "you can retire and keep playing as
them. It is always optional"), D-1104, D-1304. Decisions: [DECISIONS.md](DECISIONS.md), the two rows of 2026-12-10 for
CTL-969–970 and CTL-971–974 (the rules below restate them; DECISIONS wins on a conflict). Status lives in
[../STATUS.md](../STATUS.md).

Every ticket is Linux-buildable. No Figma frames for these: the screens follow the forge's Jewelry tab (CTL-904), the
festival stall sheet (CTL-927), the Family card and arrival card (CTL-917), the chore sheet (CTL-906 / CTL-919), the
People profiles (CTL-864 / CTL-917), Messages (CTL-858) and character creation's look picker (CTL-607); noted in
DECISIONS. Screenshots headless, Light and Dusk, portrait and landscape (CTL-872).

Rules for the whole sprint (as sprints 9 to 21):
- **Brains don't change their play.** Brains never craft jewelry, choose a child's future or retire (they have no
  children). Each engine PR says the 30-day report and the world checks are unchanged.
- **No new top-level Tunables group** (`CONSTRUCTOR_SLOTS_LEFT` stays 1): crafting goes in `RelationshipTunables`
  (beside the ring numbers), the family's in `FamilyTunables`. Save versions in build order: CTL-969 58, CTL-971 59,
  CTL-973 60 (CTL-967 is 57), each with its migration test.
- Every roll uses its own stream (world seed, day, player, a salt), never the game's. (None is planned.)
- **No map changes.** Every line of text ≤ 70 characters, English, sentence case. Words live in core:ui.
- Out of scope: a crafting bench as its own furniture (the forge stands in), the gift market (M5 city trade), a
  helper running the stall or fishing for you, grandchildren's own families before the retiree marries again,
  multiplayer retiring (M4).

## CTL-969: Jewelry crafting in the engine

Design doc Jewelry table; D-1104; DECISIONS 2026-12-10 (CTL-969–970).

- **Catalog** (JEWELRY, PIECE, keep forever, not in the village demand: never on the board or the market stall):
  `copper_ring` ₱600, `silver_necklace` ₱1,800, `jade_charm` ₱1,800, `ruby_ring` ₱4,500 (0.01–0.05 kg).
- **`RelationshipTunables.crafted`**: item id -> `CraftSpec(ingredients: List<Ingredient>, pesos, minutes,
  miningLevel)`:
  - `copper_ring`: 1 copper bar + 1 quartz, ₱50, 30 min, Mining 3;
  - `silver_necklace`: 2 silver bars, ₱100, 30 min, Mining 5;
  - `jade_charm`: 1 jade + 1 silver bar, ₱150, 30 min, Mining 6;
  - `ruby_ring`: 1 ruby + 1 gold bar, ₱200, 45 min, Mining 6.
- **`Action.CraftJewelry(itemId)`** at the forge (Ramon's hours, as `MakeRing`): `craftRefusal`: `NotOnMenu` (not in
  `crafted`), `BlacksmithClosed`, `SkillTooLow(level)`, `NotEnoughGoods` (oldest first), `NotEnoughCash`, `TooLate`
  (ends by the forge's closing); the pesos inflated (`craftPrice(itemId)`), `MoneyFlow.JEWELRY`; no stamina;
  +`XpAction.MINE` × 2 Mining XP a piece (`gainXp`). One piece a call.
- **Selling:** `festivalSellable` adds the four; each has a fixed festival pool like the roast pig
  (`FestivalStallTunables.craftedPool` 2 a piece a festival, `craftedFiestaPool` 4 at the Village Fiesta), sold at the
  catalog price × tier; the junkshop and the jeweler never buy them.
- **Gifts:** any JEWELRY already asks out / courts (CTL-899); none of the four is a proposal ring (`RingTier` stays
  SIMPLE / FINE). Tastes: Pilar and Mika love the jade charm, Ramon, Celine and Ivy love the ruby ring, Rosa loves the
  silver necklace; every other adult villager likes all four (`DEFAULT_LIKES`); a child stays neutral to JEWELRY.
- **Collection:** no new set (jewelry is made, not found).
- **Save 58:** saved relationship tunables get `crafted` at its defaults, the festival stall tunables the two pools.

**Acceptance criteria**
- [ ] Tests: each recipe crafts (goods oldest first, the price inflated, the clock, the XP), every refusal in order,
  festival stall pools (normal and Fiesta, unsold home), tastes (the loves, a default like, a child), save 58
  migration; the 30-day report and the world checks unchanged (said in the PR).

## CTL-970: Jewelry crafting on screen

Depends on CTL-969. No Figma frame: the forge's Jewelry tab (CTL-904).

- The forge's **Jewelry** tab gets a **Craft** section under Ramon's rings: a `CraftRow` a piece (picture, name, "1
  jade + 1 silver bar + ₱150", "Mining 6 · 30 min", have / need lines), **Craft · ₱150** -> `CraftJewelry`, Disabled
  with `craftRefusal`'s words ("Mining 6", "No jade", "Not enough cash", "Forge closed", "Too late"); toast "Crafted a
  jade charm. +16 Mining XP".
- The festival stall sheet lists the four with "≈ 2 buyers today" (4 at the Fiesta); the gift picker's Mining tab
  (or a Jewelry group if one exists) holds them; the night summary's festival line names them.
- **Art:** our art drawn by script (art-dev, `docs/design/tools/gen_crafted_jewelry.py` on the latest our-art sheet):
  `Item/Copper ring`, `Item/Silver necklace`, `Item/Jade charm`, `Item/Ruby ring`, 16 × 16, the existing ring's
  outline style.
- Words in core:ui (`JewelryTexts` or the existing dating words): each piece's line ("A green charm on a silver
  chain."), ≤ 70 characters.

**Acceptance criteria**
- [ ] VM tests (rows, refusals, the toast); SpriteNamesTest passes; screenshots (the Jewelry tab with the Craft
  section, a refused row, the festival stall listing a ruby ring), Light and Dusk, portrait and landscape.

## CTL-971: The young adult's choice in the engine

D-1304; DECISIONS 2026-12-10 (CTL-971–974).

- **`Child.future`**: `Future.HELPER | OWN_LIFE`, null until chosen; `Child.movedOutOn: Int?` (a day).
- **`Action.ChooseFuture(childId, future)`**: `chooseFutureRefusal`: `NoSuchChild`, `NotYoungAdult` (stage below
  YOUNG_ADULT), `AlreadyChosen`; no clock, stamina or money. No deadline: an unchosen young adult lives at home as
  before and may be asked again any day.
- **Helper:** `SetChore(chore, everyDay, childId)` takes a TEEN or a HELPER (`teenChoreRefusal` says `NotATeen` only
  for the others); a helper's chore in the morning step does **all** the plots not watered or animals not fed that are
  left (a teen does half), after the spouse's and the teens'. No pay, no XP. A helper keeps talks and gifts at home.
- **Own life:** the night after the choice (OVERNIGHT_JOBS) the child moves out: `movedOutOn` = tomorrow,
  `GameState.population` +1 (never above the village's ceiling), the player's reputation
  +`FamilyTunables.ownLifeReputation` (2), notice `MOVED_OUT` (child id, name) from the new `NoticeFrom.FAMILY`. A
  moved-out child: never at home, no chores, no school fee, frees their child's bed, and Talk / GiveGift / Teach
  refuse `MovedOut(id)`. On each season's first morning (CASH_FLOWS of the season's last night) every moved-out child
  sends `FamilyTunables.letterPesos` (300, inflated; `MoneyFlow.FAMILY_GIFT`, a faucet, debt first) with a notice
  `FAMILY_LETTER` (child id, name, pesos) from FAMILY.
- `startFamilyRefusal`'s `FamilyFull` and `NeedBiggerHouse` count only children still at home.
- **Save 59:** children with no future, nobody moved out, family tunables' `ownLifeReputation` and `letterPesos` at
  their defaults.

**Acceptance criteria**
- [ ] Tests: choose (each refusal), the helper's full chore after the teens' and the spouse's, moving out (the
  population and its ceiling, reputation, the notice, the bed, the refusals), the season's letter (inflated, debt
  first), startFamily counting only children at home, save 59 migration; 30-day report and world checks unchanged.

## CTL-972: The young adult's choice on screen

Depends on CTL-971. No Figma frame: the arrival card (CTL-917), the chore sheet (CTL-906 / CTL-919), People
(CTL-917), Messages (CTL-858).

- The morning a child turns YOUNG_ADULT (the stage-up line already shows), after the night, landfall, morning and
  arrival cards, `WorldUiState.futureChoice` (FutureChoiceUi): "Luz is a young adult now.", "Stay and help at home, or
  a life of her own in the village?", **Later** / **Help at home** / **Own life** (own life asks first: "Luz moves out
  tonight. She'll write each season."). Later puts the choice on the child's talk box (**Future**) until chosen.
- A helper's talk box: role "Helper", **Chore** (the CTL-919 sheet, "A chore for Luz", the full-chore note "Does
  every plot left"); the morning card's chore line as the teen's ("Luz watered 6 plots.").
- A moved-out child isn't drawn at home; People's Family group shows "Lives in the village · since Rainy 4"; the
  child profile adds the future line.
- Messages gets a **Family** thread (NoticeFrom.FAMILY, an "F" avatar) with MOVED_OUT and FAMILY_LETTER; the night
  summary's FAMILY_GIFT reads "Letter from Luz"; the morning card "A letter from Luz with ₱300." (core:ui words
  ≤ 70 characters, by pronoun).

**Acceptance criteria**
- [ ] VM tests (the card's order, Later then Future in the talk box, both choices, the helper's chore sheet, the
  moved-out child gone from home, the Family thread); screenshots (the choice card, the own-life confirm, a helper's
  talk box, People with a moved-out child, the Family thread), Light and Dusk, portrait and landscape.

## CTL-973: The next generation in the engine

The doc's Long game, 1. Next generation; DECISIONS 2026-12-10 (CTL-971–974).

- **`Action.Retire(childId)`**: `retireRefusal`: `NoSuchChild`, `NotYoungAdult`, `MovedOut`, `InOffice` (the player
  holds an office or the Treasurer's seat: finish the term or wait), `OpenRecall`; no clock. Optional, any day, at
  home (the screen sends it from the bed).
- **The young adult becomes the player** (same player id, so the save, the Hall of Fame, the Fund book and other
  players' references stay valid): `Player.name` = the child's name, `Player.pronoun` (if the player has one) the
  child's, `Player.generation` +1 (default 1). Kept as they are: cash, savings, loan, debt, credit, house and
  furniture, plots and crops, animals, tools, the stall, inventory and storage, board orders and contracts, the
  collection book, plaques, ribbons, the album, the pet, the role.
- **Skills:** each skill's XP = the child's XP + `FamilyTunables.inheritPercent` (25) % of the parent's, rounded down.
- **Friendship and standing:** every villager's points × `retireFriendshipPercent` (50) %, rounded down; `met` kept;
  heart events seen, `talkedOn`, `giftedOn` cleared; reputation × `retireReputationPercent` (50) %; the reporter job
  ends (stories already filed still pay).
- **The parents retire:** `partner`, `engaged`, `spouse`, the chore and `bandsOrder` cleared; `Player.elders =
  Elders(name, spouseVillagerId?, since)`; the spouse leaves the house (the bed stays). The other children stay home
  as the household's (siblings: their stages, school and chores unchanged; `startFamilyRefusal` counts them).
- Today's goals re-rolled the next morning as usual; the tutorial isn't shown again.
- **Save 60:** generation 1, no elders, the three family numbers at their defaults.

**Acceptance criteria**
- [ ] Tests: retire (each refusal), what carries over field by field, skills inherited, friendship and reputation
  halved, the parents cleared and the elders set, siblings kept, references by player id intact (Fund book, Hall of
  Fame), save 60 migration; 30-day report and world checks unchanged.

## CTL-974: The next generation on screen

Depends on CTL-972, CTL-973. No Figma frame: the Family card (CTL-917) and character creation's look picker
(CTL-607).

- The bed's **Family** card (CTL-917) shows **Retire** while a young adult who hasn't moved out is at home (Disabled
  with `retireRefusal`'s words "Finish your term first", "A recall is open"); a picker when there are two.
- **Retire** -> the retire card: "Retire and play as Luz?", what passes on (house, money, business, the book) and what
  changes ("Skills: Luz's, plus a quarter of yours", "Friends remember the family: half the hearts"), **Not now** /
  **Retire**.
- Then the **look** sheet for the new generation: the creator's option groups from the atlas (style and colour per
  group, starting from the parent's look), as character creation does; the look saved to the slot
  (`GameRepository.updateLook(look)` in core:data, slot.json; `FakeGameRepository` too). feature:world reuses the
  creator logic through a shared helper in core:ui or core:render if it must move out of feature:setup (no feature ->
  feature dependency).
- A **new generation card**: "Generation 2 · Luz", "Your parents retired to the old house."; Pilar's next greeting
  names it. People's Family group lists the elders ("Retired") and the siblings.
- Words in core:ui (`FamilyTexts`), ≤ 70 characters, by pronoun.

**Acceptance criteria**
- [ ] VM tests (Retire shown and disabled, the confirm, the look saved, the card, People after retiring); a
  core:data test for `updateLook`; screenshots (the retire card, the look sheet, the new generation card, People),
  Light and Dusk, portrait and landscape.
