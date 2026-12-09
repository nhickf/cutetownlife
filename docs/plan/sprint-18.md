# Sprint 18: village life, part 10 (M3): the collection book, the Hall of Fame, the rest of the desk

Written 2026-12-09 by the PO check-in (the gap check is in [GAPS.md](GAPS.md), round of 2026-12-09, fifth). The
collection book (D-1201) was never built and gives every role a reason to try every crop, spot, floor and recipe:
something to chase each day. The Hall of Fame (D-1202) turns long goals into plaques. Then the last of the Chief's
desk (D-1402): the fiesta budget, the Treasurer and recall votes. They follow sprint 17's CTL-943.

Sources: the design doc's Discovery layer and "Collection book" (Player experience), D-1201 and D-1202
([design-12.md](design-12.md)), D-1402 ([design-14.md](design-14.md)). Decisions: [DECISIONS.md](DECISIONS.md), rows of
2026-12-09 for CTL-944–946, CTL-947–948 and CTL-949 (the rules below restate them; DECISIONS wins on a conflict).
Status lives in [../STATUS.md](../STATUS.md).

Every ticket is Linux-buildable. Figma: "Collections (D-1201)" frames the app, a page, an entry, a not-found entry,
the first-find card and a set complete; "Museum + Hall of Fame (D-1202)" frames the Hall of Fame sheet; "In office +
ledger (D-1402)" frames the desk (the fiesta budget and Treasurer rows) and the recall card. Art exists:
`Icon/Collection` (our-art since v7) and `Prop/Hall of Fame` (since v12). Screenshots headless, Light and Dusk,
portrait and landscape (CTL-872).

Rules for the whole sprint (as sprints 9 to 17):
- **Brains never propose, vote, recall or look at the book.** The book records for every player (sim-bots' actors are
  humans), so the set bonuses can reach bots: CTL-944's PR states the 30-day report and every world check before and
  after. A check that leaves its band is not tuned in that PR: say so, and the PO writes a balance ticket.
  CTL-947 and CTL-949 change no bot's play (the AI Chief's fiesta budget is ₱0; plaques have no effect).
- **No map changes but one placeholder** (CTL-949: the Hall of Fame object on the plaza, `placeholder=true`, as
  CLAUDE.md's map rule says; "Placeholders for Nhick" in the PR).
- The book's numbers go in **one** new nested group, `Tunables.collection` (`CollectionTunables`):
  `Tunables.CONSTRUCTOR_SLOTS_LEFT` drops from 4 to 3 with CTL-944 only. Government numbers extend
  `GovernmentTunables`. Save versions in build order: CTL-944 47, CTL-947 48, CTL-949 49, each with its migration test.
- Every line of text ≤ 70 characters, English, sentence case. Words live in core:ui.
- Out of scope: the museum (needs the library's room map: Nhick), photo mode (D-1203, next batch), scandals and
  hearings (D-1404), cosmetics as worn (atlas v3), gems and fossils (cave floors 21–40).

## CTL-944: The collection book in the engine

D-1201; DECISIONS 2026-12-09 (CTL-944–946).

- **Sets** (`CollectionSet`: `CROPS`, `FISH`, `MINED`, `DISHES`), entries derived from the catalog, never listed by
  hand: CROPS = every `CROP` (7); FISH = every `FISH` (7); MINED = what mining finds (node and cave rolls: stone,
  gravel, clay, coal, copper ore, iron ore, silver ore, quartz, amethyst; bars are smelted, gold bar and ruby aren't
  mined yet, so not entries); DISHES = every recipe's dish in `CookingTunables.recipes` (8 with the roast pig; Mel's
  fruit shake is bought, not cooked, so not an entry). `collectionSetOf(itemId)`, `collectionEntries(set)`.
- **Player.book**: item id → `BookEntry(firstFoundOn: day, best: Quality, count: Long)`. A find counts only when the
  item enters the bag from a **harvest** (and an early harvest), a **catch** (cast, trap, creel), **mining** (node or
  rock) or **cooking**; never buying, a board fill, a contract, a gift, a pet's find or the jeweler (so the book can't
  be bought). `count` adds units (kg or pieces) for the entry's facts; `best` keeps the highest quality seen.
- **Outcome.found**: the entries new today in this action (`NewFind(itemId, set, quality)`) and the sets completed by
  it, for the first-find card and the set card. `Player.setsComplete` (the day each set was completed).
- **Set bonuses** (`CollectionTunables`, read where they apply, only while that player's set is complete):
  `cropSeedDiscountPercent` 5 (seeds, `seedPrice` for that player, rounded half up), `fishRarePercent` 5 (added to a
  rare row's weight like the fisher's perk, and on top of it), `minedFindPercent` 110 (each node or rock find × 1.1,
  rounded down to whole kg as finds are now), `dishStaminaPercent` 110 (a DISH's stamina when eaten, after the gold
  rule, rounded down; snacks and Mel's menu are DISH too, so they count).
- `collectionProgress(player, set)` → (found, total, gold) for the screens; `bookEntry(player, itemId)`.
- Save 47: an empty book and no sets complete for every player (nothing is rebuilt from tallies);
  `CollectionTunables` at defaults.

**Acceptance criteria**
- [ ] Tests: each source counts (harvest, early harvest, cast, trap, node, rock, cook) and each non-source doesn't (buy,
  board fill, contract, gift, pet find, jeweler); `best` and `count`; the set lists from the catalog; Outcome.found
  and a set completing once; each bonus only with its set complete; the migration; `CONSTRUCTOR_SLOTS_LEFT` 3.
- [ ] The PR lists the bot report and the world checks before and after (see the sprint rules).

## CTL-945: Collection words (text)

Depends on CTL-944. D-1201. core:ui `CollectionTexts.kt`.

- `CollectionSet.title()`: "Crop log", "Fish log", "Mined log", "Dish log"; `setBonusLine(set, tunables)`: "Seeds cost
  5% less", "Rare fish bite 5% more often", "10% more from every rock", "Meals restore 10% more stamina" (numbers from
  the tunables).
- `entryKind(itemId)`: "Crop · 9 days to grow" (growDays), "Fish · pond and river" (the spots whose catch tables hold
  it, from core:sim's tables), "Mined · floors 1–10" / "Mined · quarry rocks" (from the floors' bands), "Dish ·
  Cooking 4" (the recipe's level).
- `notFoundHint(itemId)` (never the name): crops "Plant its seeds at the cooperative"; fish from the spot and its
  need ("Coast and pier · needs the fishing pier", "River · Fishing 2 and a bangka", "Deep sea · Fishing 8"; the
  giant grouper "???"); mined from where it lies ("Cave floors 11–20"); dishes "A recipe at Cooking 6".
- `firstFindToast(itemId)` "New in your book: milkfish"; `firstFindCard` (where, quality, "Fish log 2 of 7");
  `setCompleteCard(set)` ("Crop log complete!" + the bonus line "From now on seeds cost 5% less").
- Every line ≤ 70 characters (a test scans them all, as `NoticeTexts`' tests do).

**Acceptance criteria**
- [ ] Tests: a title, kind and hint for every entry of every set (no entry missing, no hint naming its item), the
  bonus lines follow the tunables, the length scan.

## CTL-946: The Collection app on screen

Depends on CTL-944 and CTL-945. D-1201's frames.

- The phone home's ninth tile **Collection** (`PhoneApp.Collection`, `Icon/Collection`; the 3 x 3 grid is full);
  "NEW" while something was found since the app was last opened (VM memory plus `TutorialProgress.bookSeenDay` in
  slot.json, as `guideRead`).
- `PhoneSheet.CollectionApp`: tabs **Crops · Fish · Mined · Dishes** (`SelectBookTab`), the set line "Crop log · 5 of
  7" with a bar and the bonus (or "Complete: seeds cost 5% less"), then a grid five a row: a found entry its item
  sprite (the bag's sprites; fish without one show the short name, D-1201's placeholder) and a silver / gold dot for
  `best`; a not-found one "?".
- An entry (`OpenBookEntry`): the sprite at 2x, name, `entryKind`, "First found Rainy 9, year 1", the count ("You have
  grown 120 kg"), the three quality pages (Normal, Silver, Gold: found or "Not yet"). A "?" shows only
  `notFoundHint`. Back / Esc to the grid first, then home.
- The first-find toast and, the first find of each set only, the card for 3 seconds (tap opens the entry; never pauses
  play, never over a night card); the set-complete card after the night cards (as the contest results).

**Acceptance criteria**
- [ ] VM tests: the tile and its NEW, each tab's line and grid, found / not found, an entry and a hint, the toast,
  the first card once a set, the set card's place in the card order.
- [ ] Screenshots: home with the tile, a page, an entry, a not-found entry, the first-find card, set complete; Light
  and Dusk, portrait and landscape.

## CTL-947: Fiesta budget, Treasurer and recall in the engine

Depends on CTL-938. D-1402; DECISIONS 2026-12-09 (CTL-947–948).

- **Fiesta budget.** `Change.FiestaBudget(pesos)` through `ProposeChange` (0..`fiestaBudgetMaxPesos` 5,000 in
  `fiestaBudgetStepPesos` 500; `OutOfRange` otherwise or unchanged). `GameState.fiestaBudget` (₱0 to start; passes
  apply from the next festival, no season wait). The night before each festival (the step that writes
  FESTIVAL_TOMORROW) the Fund pays it, only what it holds above `fundReservePesos` (`FundLine.FIESTA`, Out, an entry
  "by the Treasurer"; `MoneyFlow.FIESTA`, a sink). That festival's demand multiplier gains
  `fiestaDemandPercentPer500` 1 point per ₱500 actually paid (so +10% at ₱5,000), multiplied in with the festival boom
  and capped as now; its contest prizes are untouched. The AI Chief never changes it, so sim-bots worlds pay ₱0.
- **The Treasurer.** `Offices.treasurer: Holder` (starts `startingTreasurer` "carmen", the cooperative's clerk).
  `Change.Treasurer(holder)` (a present villager or a player with ≥ `treasurerMinReputation` 5 reputation;
  `NotEligible` otherwise, `OutOfRange` if unchanged); passing seats them at once. A player Treasurer is paid
  `treasurerSalaryPesos` 300 every Sunday with the honoraria, after the councilors (`FundLine.SALARIES`, Out;
  `MoneyFlow.HONORARIUM`). Fund entries out show "approved by <Treasurer>". The new Chief after an election keeps the
  Treasurer. No other powers yet (D-1404's hearings).
- **Recall.** `Action.AskRecall` by a human at the Hall in hall hours, not the Chief (`IsChief`, `NotHere`,
  `HallClosed`, `AlreadyAsked`, `NoPlayerChief`: only a player Chief can be recalled). Once
  `recallAskers` 3 distinct players asked, a recall opens: `GameState.recall` (`Recall(chief, opened, closesOn =
  opened + recallDays 7, votes)`), notice `RECALL_OPEN` to every human. `Action.RecallVote(keep: Boolean)` by any
  human other than the Chief, anywhere (`NoRecall`, `AlreadyVoted`). The night of `closesOn` it closes: recall
  passes when recall votes > keep votes among voters; the seat goes to the councilor with the most votes at the last
  election (`ElectionResult`; with none recorded, the starting Chief "rosa") until the term ends; `Player.office`
  follows; notice `RECALL_RESULT`. Solo worlds have one human, so a recall never opens there.
- `GovernmentTunables` adds the numbers above. Save 48: fiesta budget 0, Carmen Treasurer, no recall, no askers.

**Acceptance criteria**
- [ ] Tests: each new refusal; the fiesta budget paid the night before a festival, capped by the reserve, and its
  demand points; nothing paid at ₱0; a Treasurer change and the Sunday salary; the recall's three askers, the vote,
  pass and fail, the seat's successor; the notices; the migration.
- [ ] Bot report and every existing world check unchanged (state it in the PR).

## CTL-948: The fiesta budget, the Treasurer and recall on screen

Depends on CTL-939, CTL-940 and CTL-947. D-1402's frames.

- The Chief's desk gains two rows: **Fiesta budget** ("₱0 → ₱1,500 a festival", −₱500 / +₱500 Disabled at the ends,
  "Next festival: Rainy Day Bazaar, Rainy 14", "+3% buyers that day", **Send to the council**) and **Treasurer**
  (now: "Carmen"; a list of eligible villagers and players with reputation, pick one, **Send to the council**).
- The council card (CTL-940) and the result toast word them: "Chief Juan proposes a ₱1,500 fiesta budget." / "...
  Mara as Treasurer."; the Fund board's FIESTA and SALARIES lines; the Offices sheet lists the Treasurer.
- Recall: at the chief desk a non-Chief human sees **Ask for a recall** (Disabled with the engine's reason, and "2 of
  3 have asked"); an open recall reaches every human as a card in Messages' Village Hall thread ("Three players asked
  to recall Chief Juan. Vote by Rainy 20; a majority of voters removes the Chief.") **Keep** / **Recall**, then "You
  voted to keep."; the result through `NoticeTexts.kt`. Words in core:ui (`CouncilTexts.kt`).

**Acceptance criteria**
- [ ] VM tests: both rows and their limits, the proposal wording, the recall button and count, the card and its vote,
  the result.
- [ ] Screenshots: the desk with both rows, the fiesta budget, the Treasurer list, the recall card; Light and Dusk,
  portrait and landscape.

## CTL-949: The Hall of Fame

Depends on CTL-944 (and CTL-936 for the Chief plaque). D-1202's Hall of Fame frames.

- **Engine.** `Plaque` enum and `Player.plaques` (plaque → day earned), checked at the end of each night
  (`plaquesEarned`; once each, never taken back): `GOLD_CROPS`, `GOLD_FISH`, `GOLD_DISHES` (every entry of that set at
  gold in the book), `EVERY_FISH` (the fish set complete), `TERM_AS_CHIEF` (a player Chief whose term ends seated, at
  YEAR_END, or recalled never), `FRIEND_OF_ALL` (10 hearts with every present villager). Shown dimmed "Coming later":
  `COMPLETE_MUSEUM`, `TYCOON`, `REGIONAL_FAIR` (no rule yet). Notice `PLAQUE_EARNED` (plaque) from VILLAGE_HALL. Save
  49: no plaques (the night after loading awards what is already met).
- **Screen.** One placeholder map object on the village's `Plaza` place: `use: halloffame`, `placeholder=true`
  (MapNeeds names it; drawn as `Prop/Hall of Fame` while a placeholder). Verb **Read** → the Hall of Fame sheet: tabs
  **Everyone** / **Yours**; a row a plaque (name, what earns it, who earned it and when; not yet ones dimmed, the
  later three "Coming later"); a tap shows who and when. The morning card's first line "A plaque for you at the Hall
  of Fame: every fish caught." Words in core:ui (`HallOfFameTexts.kt`).

**Acceptance criteria**
- [ ] Tests: each plaque's rule and once only, the dimmed three, the notice, the migration; VM tests for the verb,
  the tabs, a row, the morning line; the map check passes with the placeholder listed.
- [ ] Screenshots: Everyone and Yours; Light and Dusk, portrait and landscape.
