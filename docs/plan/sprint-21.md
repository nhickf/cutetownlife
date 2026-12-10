# Sprint 21: village life, part 13 (M3): the deep cave, fire, and the Watch and Health Worker posts

Written 2026-12-10 by the PO check-in (the gap check is in [GAPS.md](GAPS.md), round of 2026-12-10, second). Three
cloud-buildable gaps left from the earlier rounds: cave floors 21–40 (jade, gold, ruby, fossils: the villagers'
stand-in tastes and the jeweler's "+50% until floors 21–40" have waited for them since sprint 9), fire (the last
offline incident, out of scope in sprint 20), and the Village Watch and Health Worker (the doc's two public jobs, a
daily thing to do for players with reputation). They follow sprint 20's CTL-961.

Sources: the design doc's "Mining" (Design Review M13: "Jade, gold, ruby and rare fossils stay on floors 21–40"),
"Village incidents" (fire: "a fire extinguisher upgrade, firefighters once the village is a Town"), "Village
government" (Village Watch, Health Worker), D-1104, D-1201, D-1401, D-1404 ([design-11.md](design-11.md),
[design-12.md](design-12.md), [design-14.md](design-14.md)). Decisions: [DECISIONS.md](DECISIONS.md), the row of
2026-12-10 for CTL-962–968 (the rules below restate it; DECISIONS wins on a conflict). Status lives in
[../STATUS.md](../STATUS.md).

Every ticket is Linux-buildable. No Figma frames for these: the screens follow the built cave sheet (D-1103), the
Hardware Store tabs (D-402), the Kitchen sheet (CTL-887), the jobs board (D-204) and the Offices sheet (CTL-937);
noted in DECISIONS. Screenshots headless, Light and Dusk, portrait and landscape (CTL-872).

Rules for the whole sprint (as sprints 9 to 20):
- **Brains don't change their play.** The miner brain stays on floors 1–20 (`MiningTunables.brainMaxFloor` 20, a
  what-if lever); brains never apply for a post or meet a fire (incidents are humans only, and sim-bots worlds play
  incidents Off). Each engine PR says the 30-day report and the world checks are unchanged.
- **No new top-level Tunables group** (`CONSTRUCTOR_SLOTS_LEFT` stays 1): the deep floors go in `MiningTunables`,
  fire in `DramaTunables`, the posts in `GovernmentTunables`. Save versions in build order: CTL-962 55, CTL-965 56,
  CTL-967 57, each with its migration test.
- Every roll uses its own stream (world seed, day, player, a salt), never the game's.
- **No map changes.** Every line of text ≤ 70 characters, English, sentence case. Words live in core:ui.
- Out of scope: firefighters (Town level, M5), fire spreading to other buildings, the museum (the library's room
  map is Nhick's), jewelry crafting with jade or gold (the jade charm, the ruby ring: later), the clinic and medicine.

## CTL-962: Cave floors 21–40 in the engine

Design Review M13; D-1103, D-1104; DECISIONS 2026-12-10 (CTL-962–968).

- **Catalog** (MINED, PIECE): `gold_ore` ₱500, 2.0 kg (4 ore + 1 kg coal + ₱30 smelt to a `gold_bar`, as silver);
  `jade` ₱600, 0.2 kg; `shell_fossil` ₱1,000 and `fern_fossil` ₱1,500, 0.5 kg each. None in the village demand
  (never traded on the board or at a stall), as amethyst.
- **`MiningTunables.floors`** 20 → **40**; two new bands (shares in percent):
  - `FloorBand(21)`: iron ore 25, silver ore 40, gold ore 15, amethyst 12, jade 8;
  - `FloorBand(31)`: silver ore 30, gold ore 30, jade 20, ruby 10, shell fossil 6, fern fossil 4 (a fossil is always
    1 unit, never scaled up: `MiningFind(..., min 1, max 1)` and `findPercent` doesn't apply to fossils:
    `MiningTunables.wholeFinds` = the two fossils).
  - Everything else follows the existing rules: elevators every 5 floors (25, 30, 35, 40), +1 stamina a swing per 10
    floors, the cave-in chance per 10 floors (floor 40: 0.9%), `deepFindPercent` from floor 11, closed on typhoon days.
    Floor 40 has no ladder (`DescendLadder` refuses `BottomFloor`).
- **Buyers:** the junkshop buys gold ore, jade and both fossils at its 60% (`junkshopBuys`); `Smelt` takes gold ore
  (`smeltsTo` gold ore -> gold bar). The jeweler keeps selling gold bars and rubies at 150%.
- **Brains:** `MiningTunables.brainMaxFloor` 20: the miner's `targetFloor()` and its descent read
  `min(floors, brainMaxFloor)`. sim-bots: one what-if line in the PR (`--set mining.brainMaxFloor=40` on
  miner-worker and miner-farmer, Mining pays reported, report only; no default changes).
- **Collection:** the MINED set takes the floor tables' new finds (gold ore, jade, ruby, both fossils: 14 entries).
  A set already complete stays complete (`setsComplete` keeps its day; plaques are never taken back), its bonus kept.
- **Save 55:** saved mining tunables get `floors` 40, the two bands appended after the saved ones, `brainMaxFloor` 20,
  the new junkshop goods and the gold smelt added (any saved value of the same key kept); everything else unchanged.

**Acceptance criteria**
- [ ] `caveFloor` tests for floors 21, 31 and 40 (finds from the right band, fossils always 1, the seed rule);
  `DescendLadder` on 40 refuses; elevator 40 reached and entered; smelt gold ore; the junkshop's prices; the miner
  brain never goes below 20 by default and does with `brainMaxFloor` 40; save 55 migration test; the 30-day report
  unchanged.

## CTL-963: Deep finds: art, tastes and words

Depends on CTL-962.

- **Art (our art, art-dev by script on the latest our-art sheet):** `Mined/Gold ore`, `Mined/Jade`, `Mined/Shell
  fossil`, `Mined/Fern fossil` (16 × 16, the existing `Mined/*` style: an outlined lump with the material's colours;
  the ruby reuses `Item/Ruby`), and `Cave/Deep rock` (the rock tinted darker for floors 21+). No pack pixels.
- **Tastes (core:sim `VillagerTastes`), the stand-ins retired:** Pilar and Mika **love** jade (amethyst becomes a
  like for both); Iris **loves** both fossils (amethyst and quartz become likes); Ramon keeps loving the gold bar and
  likes gold ore; `DEFAULT_LIKES` adds jade; a child still dislikes MINED. Update sprint-09's roster note in the PR.
- **Words (core:ui):** `itemName` for the four new goods; `CollectionTexts.entryKind` "Mined · floors 21–40" /
  "Mined · floors 31–40", `notFoundHint` (never the name; fossils "Something old, deep down."); the cave sheet's
  "Floor 25 · elevator" lines need nothing new. The People profile reads the new loves.

**Acceptance criteria**
- [ ] SpriteNamesTest passes with the new names; taste tests (Pilar, Mika, Iris, Ramon, a child); word tests ≤ 70
  characters; the Collection app's Mined tab screenshot with the new cells (found and not found).

## CTL-964: The deep cave on screen

Depends on CTL-962, CTL-963.

- The cave sheet lists every elevator floor reached up to 40 (two rows of chips on phones); the floor chip "Floor 33 ·
  9 rocks left"; floors 21+ draw `Cave/Deep rock` and the darker cave tint (`overlay/scrim` at 20%) while the atlas has
  no deep tiles; floor 40's broken rocks never show a ladder and the chip adds "Bottom".
- The forge's Smelt tab lists gold ore; the junkshop's Sell tab lists gold ore, jade and fossils (the engine's prices);
  the gift picker's Mining tab holds them.
- The jeweler sheet's note changes to "Gems and gold come from floors 21–40 too." once the player reached floor 21.

**Acceptance criteria**
- [ ] VM tests (elevator chips to 40, the bottom floor, smelt and sell rows); screenshots (cave sheet with deep
  elevators, floor 33, the junkshop rows), Light and Dusk, portrait and landscape.

## CTL-965: Fire in the engine

Village incidents; D-1404; DECISIONS 2026-12-10 (CTL-962–968).

- **When:** the INCIDENTS step's one roll a player a night (CTL-956) gets a third outcome after theft and sickness:
  **fire**, only for a human whose house has a **placed kitchen counter**, past `incidentQuietDays`. Chance
  (`DramaTunables`): `fireChancePercent` 1, `+fireDryPercent` 1 in the Dry season, `+fireCookedPercent` 2 when the
  player cooked that day (`Player.cookedOn` = the day of the last accepted `Cook`). LOW halves (rounded down), OFF
  none.
- **Prevented** by `Upgrade.FIRE_EXTINGUISHER` (Hardware Store, `extinguisherPrice` ₱800 after inflation, a want, an
  asset in property and net worth, never lost).
- **Effect:** `Player.scorched = Scorch(since)`: `Cook` refuses `KitchenScorched`; max stamina `−scorchStamina` (10)
  while scorched (with a cold too, never below the floor 10). Never cash, goods, tools or furniture.
- **`RepairKitchen`** at the Hardware Store in its hours, an errand of `fireRepairMinutes` 30: `fireRepairPesos` ₱500
  after inflation, `MoneyFlow.REPAIRS`; refusals `NotScorched`, `HardwareClosed`, `NotEnoughCash` (no debt), `TooLate`.
  Clears it at once (max back, stamina not refilled).
- `PlayerNight.fire` (true), notice `FIRE` from VILLAGE_HALL (no args).
- **Save 56:** fire tunables at their defaults, nobody scorched, no extinguisher, `cookedOn` none.

**Acceptance criteria**
- [ ] Tests: the chances (base, Dry, cooked, LOW, OFF, quiet days, no counter, the extinguisher), one incident a
  night, the stream rule, Cook refused, the stamina cap with a cold, RepairKitchen and each refusal; save 56 migration
  test; solo-incidents' report adds fires per role; the 30-day report unchanged.

## CTL-966: Fire on screen

Depends on CTL-965.

- **Words (core:ui `DramaTexts`):** `fireMorningLine` ("A kitchen fire in the night. Nobody was hurt."),
  `FIRE_PREVENTION` ("An extinguisher from the Hardware Store stops kitchen fires."), `SCORCHED_LINE` ("Your kitchen
  is scorched: repair it at the Hardware Store."), `repairKitchenButton(pesos)`, `REPAIRED_TOAST` ("Your kitchen is
  good as new."), the FIRE notice.
- The morning card's first lines (withIncidents, after a theft's or a cold's); a HUD chip "Scorched" under the stamina
  bar (like Sick) opening a card with the lines and **Not now**; the Kitchen sheet shows SCORCHED_LINE and Cook
  Disabled "Scorched".
- The Hardware Store's Tools tab: "Fire extinguisher · ₱800" (days of income, Owned) -> BuyUpgrade, and while
  scorched a "Kitchen repair · ₱500" row -> RepairKitchen (Disabled with the refusal).
- **Art:** `Upgrade/Extinguisher` (our art by script, 16 × 16, red canister); the scorched counter reuses the kitchen
  counter sprite with a `overlay/scrim` 30% tint.

**Acceptance criteria**
- [ ] VM tests; screenshots (the morning card with a fire, the Scorched card, the Kitchen sheet scorched, the
  extinguisher and repair rows), Light and Dusk, portrait and landscape.

## CTL-967: The Village Watch and Health Worker posts in the engine

Village government; D-1401, D-204; DECISIONS 2026-12-10 (CTL-962–968).

- **`Post`** `WATCH`, `HEALTH_WORKER`. **`ApplyForPost(post)`** at the Village Hall in its hours (`hallOpens` ..
  `hallCloses`), no clock or stamina: refusals `HumansOnly`, `NotHere("village-hall")`, `HallClosed`,
  `ReputationTooLow(postMinReputation 5)`, `HasPost` (one post a player). **`LeavePost`** (`NoPost`), any time.
  `Player.post`. Any number of players may hold the same post (Tomas and Ivy keep theirs; they are villagers).
- **Shifts:** two new `Job`s, `WATCH_PATROL` (starts 18:00) and `HEALTH_DESK` (08:00 or 13:00), each a normal shift
  (the shift's minutes and stamina, the 2-shifts-a-day cap shared with side jobs); `WorkShift` refuses `NotYourPost`
  without the post. Pay `postShiftPesos` ₱300 × wage index ÷ 1000 (no role perk, no foreman), **out of the Village
  Fund** in CASH_FLOWS after the honoraria (`FundLine.SALARIES`, `MoneyFlow.HONORARIUM`, a transfer); a Fund short of
  it pays what it holds above 0 (the player's pay is never debt). XP: the shift's XP in **Public Service**
  (`gainBonusXp`, the core-skill rule as usual), not Labor. Reputation +1 every `postReputationShifts` (5) post shifts
  (`Player.postShifts`).
- **What the posts do:** a Watch patrol worked today → no theft that night for any human (`incidentChances`); a
  Health Desk shift worked today → no sickness that night for any human, and a sick player who works one is cured at
  the shift's end (no fee). Both show in `NightSummary.village` lines' data (`watchOnDuty`, `healthDeskOpen`).
- **Save 57:** nobody holds a post, `postShifts` 0, the new government numbers at their defaults.

**Acceptance criteria**
- [ ] Tests: apply and each refusal, leave, the shifts' times and cap, pay from the Fund (short Fund, Fund line and
  entry), Public Service XP, reputation every 5, the theft and sickness guards, the self-cure; save 57 migration test;
  brains never apply; the 30-day report unchanged.

## CTL-968: The posts on screen

Depends on CTL-967.

- **Words (core:ui `OfficesTexts` or a new `PostTexts`):** `Post.title` ("Village Watch", "Health Worker"),
  `postLine` ("Night patrols keep thieves away. ₱300 a shift from the Fund." / "A morning or afternoon at the health
  desk keeps colds away."), `appliedToast`, `leftToast`, the night summary's "Watch shift (Fund)" / "Health desk
  (Fund)" pay lines and the village line "The Watch was on duty: no thefts tonight.".
- **The Offices sheet** (CTL-937) gets a **Posts** section: a row a post (title, line, "Reputation 5 needed", who holds
  it: "Tomas and you"), **Apply** -> ApplyForPost (Disabled with the refusal), **Leave** -> LeavePost (ConfirmDialog).
- **The jobs board** (CTL-810) lists "Your post" first when the player holds one: the post's job card with its starts,
  pay "from the Fund", Public Service XP, the same Work / Wait / Disabled button rules.
- People: the player's own profile line "Village Watch"; Today in the village "Your Watch shift: 18:00" while unworked.

**Acceptance criteria**
- [ ] VM tests; screenshots (the Offices Posts section, the jobs board with a post card, the night summary's Fund pay
  line), Light and Dusk, portrait and landscape.
