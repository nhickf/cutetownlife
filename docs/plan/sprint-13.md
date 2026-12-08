# Sprint 13: village life, part 5 (M3): children, school, teaching

Written 2026-12-08 by the PO check-in (the gap check is in [GAPS.md](GAPS.md)). Sprint 12 gave the proposal, the
wedding, married life and the pet; this batch lets a married player start a family (a baby or an adopted child), see
the child grow from baby to teen over the in-game years, send them to school, teach them and give a teen a chore.
The young adult's choice (helper or own life) and the next generation (retiring into the child) come in a later batch
(the roadmap puts "children to young adult, next generation" after M3's "children (to teen)").

Sources: the design doc's "Children", "Married life" and "Next generation"; design sprint D13
([design-13.md](design-13.md): D-1304 family, "Starting a family", "The baby arrives", "Growing up", "Family on the
phone"); sprint 12 ([sprint-12.md](sprint-12.md)). Decisions: [DECISIONS.md](DECISIONS.md), rows of 2026-12-08 for
CTL-915 to CTL-919. Status lives in [../STATUS.md](../STATUS.md).

Every ticket is Linux-buildable: D-1304 has Figma frames (no Figma tools in the cloud: build from the notes below and
design-13.md). Art: `Furniture/Crib (baby)` exists (our-art v16); the child and teen figures and the child's bed are
new our art drawn by script in CTL-917 (art-dev, on top of the latest `our-art-vN.png`; no pack pixels). Screenshots
headless, Light and Dusk, portrait and landscape (CTL-872).

Rules for the whole sprint (as sprints 9 to 12):
- **Brains never start a family, teach or pay school fees.** The sim-bots worlds play exactly as before: the 30-day
  report and the world checks give the same numbers (say so in each engine PR).
- Every new roll (the baby's pronoun and name suggestion, the school subject) uses its own stream (world seed, day,
  player and the ticket's own salt), never the game's shared one.
- The family's numbers go into one new nested group `Tunables.family` (`FamilyTunables`): `CONSTRUCTOR_SLOTS_LEFT`
  goes down by one from whatever CTL-907 leaves (8 → 7) and `TunablesSlotsTest` says so.
- Each engine ticket bumps the save version once, to the next free number (35 after CTL-907); older saves start with
  no children, tunables at their defaults.
- Every line of text stays ≤ 70 characters, English, sentence case; a child's pronoun comes from the child's own
  `Pronoun`.
- Offline only the player's household has children (AI neighbours never). Shared parenting between two players waits
  for the server (M4).
- Maps: nothing in this sprint needs a new map object (CTL-913): the family lives in the house rooms, which are drawn
  from `Player.furniture`; school is off the map (the child is "at school" 08:00 to 15:00 on school days and is not
  drawn then).

## CTL-915: Children in the engine: starting a family, the baby, growing up

Depends on CTL-905 (married, moved in). Design doc "Children"; D-1304 "Starting a family", "The baby arrives",
"Growing up". Numbers: DECISIONS 2026-12-08 (CTL-915).

- **`Tunables.family` (`FamilyTunables`):** `babyDays` 14, `adoptDays` 7, `adoptionFeePesos` 500 (the Village Hall's
  paperwork; after inflation, `MoneyFlow.FAMILY`, a sink), `maxChildren` 3, `childTalkPoints` 20 (as a villager's
  talk), `childBedPesos` 1,200.
- **`Player.family`** (`Family`): `children: List<Child>`, `expecting: Expecting?` (kind BABY | ADOPT, arrives on a
  day). `Child(id "child-N", name, pronoun, birthday: GameDate, adopted, ageAtArrival)`; an adopted child arrives
  already a child (age 1 year), a baby at age 0. `Child.stage(today)`: BABY before the first birthday, CHILD to the
  second, TEEN to the third, YOUNG_ADULT from the third (the stage is only shown for now; its choice comes later).
  Years are `GameDate.DAYS_PER_YEAR` (112) days; the birthday is the arrival day (minus the age for an adopted child).
- **`StartFamily(kind)`**: married with the spouse moved in, not already expecting; refusals `NotMarried`,
  `NotMovedIn`, `AlreadyExpecting`, `FamilyFull` (children ≥ `maxChildren`), `NeedBiggerHouse` (children ≥ house
  level + 1: a family needs D-804's ladder), `NotEnoughCash` (ADOPT only). No clock or stamina. Sets `expecting` with
  the day `today + babyDays` or `today + adoptDays`.
- **Arrival:** the night's `OVERNIGHT_JOBS` step on the night before the day: the child joins `children` with a name
  rolled from a short list (`FamilyNames`, core:model: 12 names, 6 each pronoun; Luz, Mara, Tala, Ana, Isa, Lia; Paco,
  Nico, Tomi, Gabo, Enzo, Kiko) and a pronoun from the ticket's own stream; `PlayerNight.childArrived` (id). A baby
  brings a **crib**: `FurnitureKind.CRIB` (`Furniture/Crib (baby)`, 2 x 1, never sold, `hasUse` false), placed on the
  first free spot that passes `placementRefusal` (row by row from the top-left), else into the box.
- **`RenameChild(id, name)`** until the child's first birthday (`Names` rules; `TooOldToRename`, `InvalidName`), no
  clock.
- **Talk and gifts:** `Talk` and `GiveGift` accept a child's id like a villager's (once a day each, points from
  `Tunables.friendship`, `Friendship` kept in `Player.friendship` under the child's id). A child's tastes
  (`VillagerTastes.CHILD`): loves halo-halo and bibingka, likes every SNACK and DISH, dislikes ore and stone; a BABY
  can't be given gifts (`TooYoung`). Children are always "here" at home except at school (CTL-918 adds that).
- **The child's bed:** `FurnitureKind.CHILD_BED` (`Furniture/Child bed`, 1 x 2, Hardware Store, `childBedPesos`, a
  want). From the CHILD stage each child needs one placed: the night writes notice `NEEDS_BED` (child id) from
  `VILLAGE_HALL` on a child's birthday into CHILD when beds placed < children past BABY. No penalty (cozy).
- **On separation** (CTL-905's `Separate`): the children stay with the player; nothing else changes.
- **Save:** next free version; older saves start with an empty family.

**Acceptance criteria**
- [ ] Unit tests: every refusal; baby and adoption arrivals on the right morning with the fee charged once; the crib
  placed or boxed; stages across birthdays (baby at 0, child at 112 days, teen at 224, young adult at 336), an adopted
  child's stage from arrival; rename before and after the first birthday; talk and gifts to a child, `TooYoung`; the
  `NEEDS_BED` notice; `TunablesSlotsTest`; the save migration.
- [ ] The sim-bots 30-day report and the world checks give the same numbers (brains never call these actions).

## CTL-916: Family words (text)

Depends on CTL-915 (the ids and stages only; can be built alongside it against the spec). core:ui `FamilyTexts.kt`.

- `startFamilyCard(spouseName)`: "Start a family? A baby arrives in 14 days." / "Or adopt through the Village Hall: a
  child comes home in 7." (the days from the tunables), buttons Not now / Have a baby / Adopt · ₱500.
- `arrivalCard(child, adopted)`: "A baby girl! Her name is Luz." / "A baby boy! ..." (from the pronoun) or "Tala is
  home. Welcome to the family!"; "You can rename her until her first birthday."; the crib line "A crib was added to
  the house." and the boxed line "A crib is in your furniture box."
- `childGreeting(child, stage, weather)`: three lines a stage (BABY "(Luz giggles and reaches for you.)", CHILD,
  TEEN), and a line a `GiftReaction` for CHILD and TEEN (as VillagerLines).
- `stageUpLine(child, stage)`: the morning card's "Luz is a child now. She'll need a bed of her own." / "Luz is a teen
  now." / "Luz is a young adult now."
- The `NEEDS_BED` notice text; `FamilyStage.title()` (Baby, Child, Teen, Young adult).
- Every line ≤ 70 characters; a test checks the length and that each stage and reaction has lines.

**Acceptance criteria**
- [ ] Unit tests: lengths, pronouns (she / he) in every templated line, every stage and reaction covered.

## CTL-917: Children on screen: starting a family, the arrival, the child at home (D-1304)

Depends on CTL-915, CTL-916, CTL-906, CTL-908 (the Family group). Figma page "Family (D-1304)" (notes in design-13.md).

- **The bed:** with a moved-in spouse, the bed's context sheet (or a second button beside Sleep) offers **Family** →
  the start-family card (CTL-916's words) → `StartFamily(BABY | ADOPT)`; Disabled with the engine's refusal ("Needs a
  bigger house", "Family is full", "Not enough cash"). While expecting: "Luz arrives in 5 days" on the bed's sheet and
  in the Calendar's detail (the day marked with `Icon/Heart`).
- **The arrival:** the morning card's first line and a card: **Rename** (a name field, Names rules → `RenameChild`) /
  **Welcome, Luz**.
- **At home:** a baby is drawn in its crib (the crib sprite already holds a baby); a child or teen stands on a free tile
  beside their bed (or beside the player's bed without one), one still frame, never blocking walking, not drawn while
  at school (CTL-918). In reach the context button reads **Talk** → the talk box (portrait from the figure, name,
  "Child · 2 of 10" hearts and bar, the greeting, **Gift** (not for a baby), **Bye**; Teach joins in CTL-919).
- **Art (art-dev):** `Family/Child` (16 x 24) and `Family/Teen` (16 x 28) standing figures in two palettes, and
  `Furniture/Child bed` (16 x 32), drawn by a new `docs/design/tools/gen_children.py` on top of the latest our-art
  sheet into the next `our-art-v(N+1).png` + `.json` (earlier rects unchanged, a note line). The Hardware Store's
  Furniture tab lists the child's bed.
- **People app:** the Family group (CTL-908) lists the children under the spouse: name, stage, birthday, hearts; the
  profile shows the stage and "Grows up on Rainy 4" (the next birthday).
- **The morning card** names a stage change (`stageUpLine`) and the `NEEDS_BED` notice reaches Messages as any notice.

**Acceptance criteria**
- [ ] ViewModel tests: the Family button and its refusals, the sent actions, the arrival card and rename, the child
  drawn per stage (and not while at school once CTL-918 is in), Talk and Gift on a child, the People Family group.
- [ ] `SpriteNamesTest` passes with the new our-art names.
- [ ] Headless screenshots under `docs/screenshots/CTL-917/`: the start-family card, the arrival card, the baby in the
  crib, a child at home with the talk box, the Family group; Light and Dusk, portrait and landscape.

## CTL-918: School, teaching and the teen's chore in the engine

Depends on CTL-915. Design doc "Children go to the village school, which raises their own skills"; D-1304 "Growing
up". Numbers: DECISIONS 2026-12-08 (CTL-918).

- **`FamilyTunables`** gains `schoolFeePesos` 300 (each CHILD or TEEN, a season's first night, after inflation,
  `MoneyFlow.SCHOOL_FEE`, a sink; what cash can't cover becomes debt, as land tax), `schoolStartHour` 8,
  `schoolEndHour` 15, `schoolXp` 10, `teachXp` 15, `teachMinutes` 15.
- **School days:** Monday to Friday, never on a festival day (Calendar). A CHILD or TEEN is at school from 08:00 to
  15:00 on those days (`Child.atSchool(date, clock)`; `Talk`, `GiveGift` and `Teach` refuse `AtSchool` then). The
  night after a school day each child or teen gains `schoolXp` in that day's subject: Monday FARMING, Tuesday FISHING,
  Wednesday BUSINESS, Thursday COOKING, Friday a subject from the ticket's own stream (any of the four).
  `Child.skills: Map<Skill, Int>` (XP; levels from the same XP table as players).
- **`Teach(childId, skill)`:** CHILD or TEEN, not at school, once a day a child (`TaughtToday`), the player's own level
  in that skill ≥ 1 (`NothingToTeach`), `teachMinutes` and no stamina, `TooLate` as other errands; the child gains
  `teachXp`, and the player `friendship.talk` points with them (the day's talk counts as given).
- **The teen's chore:** `SetChore` takes an optional `childId`: a TEEN can be asked one chore (CTL-905's `Chore`:
  WATER_CROPS or FEED_ANIMALS, every day or just today; the same refusals plus `NotATeen`). The morning chore step runs
  the spouse's and then each teen's; the teen does half the plots or animals (rounded up) of what is left, and
  `MorningSummary` lists each chore's `ChoreResult` with who did it.
- **Save:** next free version; older saves' children have no skills, no chores.

**Acceptance criteria**
- [ ] Unit tests: school days and hours (festival, weekend, the hours' edges), the subjects, the fee on a season's
  first night (and as debt), `AtSchool` refusals, `Teach` and its refusals, the teen's chore with and without the
  spouse's, the migration.
- [ ] The sim-bots report and world checks unchanged.

## CTL-919: School and teaching on screen

Depends on CTL-917, CTL-918.

- The child's or teen's talk box gains **Teach** → a sheet of the player's skills at level ≥ 1 (the child's XP bar in
  each, "+15 XP · 15 min") → `Teach`; Disabled "Taught today" / "At school until 15:00" / "Too late".
- A teen's talk box gains **Chore** (CTL-906's chore sheet, the teen's name in its title) → `SetChore(childId = …)`.
- Not drawn at home during school hours; Talk at the house finds nobody then.
- The People profile adds the school skills (a row each with level and bar), "School fee ₱300 a season", the teen's
  chore line, and "At young adult: helper or her own life" (text only for now).
- The night summary's flows read "School fees" on a season's first night; the morning card's chore line names the
  teen ("Luz watered 3 plots.").

**Acceptance criteria**
- [ ] ViewModel tests: Teach and its refusals, the teen's Chore, the school-hours absence, the profile's school rows,
  the night summary's fee line.
- [ ] Headless screenshots under `docs/screenshots/CTL-919/`: the Teach sheet, a teen's chore sheet, the profile with
  school skills; Light and Dusk, portrait and landscape.
