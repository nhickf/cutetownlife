# Sprint 5: the world on screen, part 1 (M2)

M1 is closed: the economy runs in Kotlin and the simulator measures it (sprints 1–4). M2 is one playable year on a
phone, built over sprints 5–7. Sprint 5 gets from the title screen into the village and back: saves, the design
system, the app shell, the renderer, walking with the HUD, and sleeping so the day resolves and autosaves. Sprint 6
adds the farm, market, stall and night summary sheets, character creation and the tutorial; sprint 7 the rest of
the M2 screens (animals, jobs, bank, storms, phone apps, settings) and a device pass.

Status lives in [../STATUS.md](../STATUS.md). Every UI ticket builds from the approved Figma frames (file
[Cute Town Life](https://www.figma.com/design/ZFzvCc8FGXAENkQCSLPba2), page named in the ticket) with the Figma MCP
(design-to-code), and follows CLAUDE.md's state management (one `UiState` StateFlow per screen, one `Action`,
navigation through callbacks; per-frame values in Compose state). Pack art only through the atlas (never committed);
without `CTL_ATLAS_DIR` everything draws the placeholder (CTL-401). Shared code runs on Android, iOS and desktop.

Order: 501, 507, 508, 513, 516 and 514 (any time; 514 before the next develop → main PR) · 502 → 504; 503 → 504; 505 → 506; 503 → 512 → 506. While CTL-503 waits for Figma access
(DECISIONS.md, 2026-11-30), 507 and 508 go first.

## CTL-501: Round 2 decisions: vendor buy orders, butcher posting off, display ₱1,200, operating income

From `docs/plan/DECISIONS.md` (2026-11-29, PO in claude.ai).

- **Vendor buy orders (E4, choice b):** each morning before the wholesale market, vendor and butcher brains post
  buy orders on the board for what they expect to need in the next 2 days (their recent sales, staples and feed
  corn), at the board's middle price (between wholesale buy and sell). Farmer brains fill open buy orders before
  they sell wholesale. Orders not filled by their end lapse, and the brain buys wholesale as before.
- `butcherPostsSellOrders` (new Tunable, Boolean), **default false**: the CTL-411 behaviour stays behind it.
- `stallDisplayPrice` **1,200**; the display's payback check (CTL-311) is "≤ 28 days" for a lone vendor.
- Role checks on **operating income**: "No losing role", "Roles even" and "Steady progress" leave out purchases of
  wants and assets (tools, upgrades, the house, animals bought), as milestones already do (Design Review M3).
  Upkeep, rent, feed, seeds and taxes stay in. Name it in `checks.json` and the report.

**Acceptance criteria**
- [ ] A unit test: a farmer with corn and an open buy order fills the order before selling wholesale.
- [ ] "Trade between players" is reported for `server-4` and `server-8` before/after; aim ≥ 15% from season 3,
      report it if not (no gate yet).
- [ ] With `butcherPostsSellOrders` false, the butcher's pay per hour is back to CTL-410's (±3%).
- [ ] A lone vendor's display pays back in ≤ 28 days in `solo`.
- [ ] `solo`: buying the house upgrade no longer makes "No losing role" or "Steady progress" warn.

## CTL-502: Saves: three slots, autosave, never lose a save (core:saves)

Design doc, Saves: autosave at every day resolution and whenever the app goes to the background; 3 offline slots;
every save has a version and old saves always load.

- `core:saves` (source module, `cutetown.kmp.library`): `SaveStore` with okio, one folder per slot under the
  platform's app data directory (expect/actual: Android `filesDir`, iOS Application Support, desktop
  `~/.cutetownlife/saves` or the OS app-data folder).
- A slot holds `world.json` (`SaveCodec`, versioned, migrations) and `slot.json`: character name, role, village
  name, year and date, cash, play time, and the portrait's layer ids (for the D-201 slot card).
- Writes are atomic: write `*.tmp`, fsync, rename; the previous good file is kept as `world.json.bak`. A save that
  fails to decode loads the `.bak` and says so (an error the UI can show), never crashes.
- `exportSlot(slot, sink)` / `importSlot(source, slot)` as one file (zip of the two files), for Settings later.
- Cloud backup (Play Games, iCloud) is a later ticket.

**Acceptance criteria**
- [ ] Round trip: a `GameState` after 30 simulated days saves and loads equal (a test in commonTest with a fake
      file system).
- [ ] A corrupted `world.json` loads from `.bak`; both corrupted is a clear error, and the slot stays listed.
- [ ] A save written by the previous `SaveCodec` version (a fixture in the test resources) loads.
- [ ] No source module depends on another; features can't see `core:saves` (the convention plugin's rule).

## CTL-503: Design system: tokens, font and components (core:designsystem)

Figma pages **Foundations** (D-101) and **Components** (D-102, frame "D-102 Review"), and the HUD's controls
(D-103) where they are components.

**Unblocked (PO in claude.ai, 2026-11-30): no Figma access needed.** The PO read the values from Figma into
[`docs/design/tokens.json`](../design/tokens.json): the 39 primitives, the 31 semantic colours in Light and Dusk
(plus `button/fill-hover` and `focus/ring`), the type scale (Jersey 10, Micro 5), spacing and the scale rules. The
components' shapes, sizes and states are in `design-01.md` under "D-102 result" (the table) and "D-103 result".
Build from those two. Generate the Kotlin tokens from `tokens.json` (a small Gradle task or a checked-in generated
file with a test that it matches the JSON), never by hand. If the Figma MCP tools happen to be available, compare
with the frames; if not, the catalog screenshots in the PR are what Nhick compares.

- `core:designsystem` (`cutetown.kmp.compose`): colour tokens from `docs/design/tokens.json` (modes Light and
  Dusk), the pixel font and type scale, spacing (4 px steps at 1×), and the **pixel scale**: 2 dp per art
  pixel on phones and tablets; on desktop `floor(window height in dp / 270)`, at least 2 (a setting later). Art is
  drawn at whole-number scales with no smoothing (`FilterQuality.None`).
- Components with every state from the frames (default, pressed, disabled, selected, hover and focus on desktop):
  9-slice panel (drawn from the tokens, not the atlas's UI sprites: PO decision, PR #122), buttons, bottom sheet that becomes a right side panel in
  landscape and on desktop, toast, tabs, item slot (quality shown by star shape as well as colour), quantity
  stepper, price-tier chips (Cheap / Fair / Premium), progress bars (stamina, growth).
- A desktop catalog window with every component and state (like Shin's design-system window), for review.

**Acceptance criteria**
- [ ] Compose UI tests (desktop) for the stepper's limits, the chips' single choice and the sheet/side-panel switch
      at the landscape breakpoint.
- [ ] Screenshots of the catalog window (light and dusk) attached to the PR (side by side with the Figma frames
      when the Figma tools are available).
- [ ] A test fails when a colour in the Kotlin tokens differs from `tokens.json`.
- [ ] Every component works with keyboard focus on desktop and has a content description for TalkBack/VoiceOver.

## CTL-504: App shell: Koin, navigation, the game repository, title and saves

Figma page **Title + Saves (D-201)**. Shin's patterns: `initKoin()` once per process (not inside a composable),
Navigation 3 back stacks with every key in the saved-state configuration.

- `core:data`: `GameRepository` (interface public, impl internal) holds the running `GameState` as a `StateFlow`,
  applies `PlayerAction`s through `reduce` on one serial dispatcher, runs the AI neighbors and the night, and
  autosaves through `SaveStore` after each night and when the app goes to the background (lifecycle hooks per
  platform). Exposes the night's `NightSummary` as an event the UI shows once.
- Navigation keys: `TitleKey`, `SavesKey`, `WorldKey(slot)`. The title shows Continue (last save's "name · village ·
  date"), New game, Saves, Settings (disabled until sprint 7); first launch shows New game and Settings only.
- Saves screen: 3 slots (`Save slot`: Filled, Empty, hover and focus), Play and Delete with the reusable confirm
  dialog. **New game** (until character creation in sprint 6): `GameState.newSolo` with a default farmer named
  "Juan" in "Bagong Nayon", saved to the chosen slot, then into the world.

**Acceptance criteria**
- [ ] ViewModel tests (fakes from `core:testing`, Turbine): title state on first launch and with a save; delete
      removes the slot after the confirm only; Continue opens the most recent slot.
- [ ] A JVM test drives `GameRepository` through a day and a night, and a new repository loads the autosave equal.
- [ ] The app runs on Android and desktop from title to the world placeholder; iOS links (on the Mac).

## CTL-505: Renderer: atlas, Tiled maps, camera, depth, collision (core:render)

- `core:render` (`cutetown.kmp.compose`): move CTL-401's `Atlas` and `Sprite` from `composeApp` into it (same
  behaviour: `files/atlas/` from `fetchAtlas`, or the placeholder when missing).
- Tiled JSON (`.tmj`) loader for `docs/design/maps/village-v1.tmj` and the interiors: tile layers (including the
  terrain sheet and its wet version on rainy days), object layers (collision, doors with their target map and spawn,
  interactables with a kind, spawns). Copy the maps into the app's resources at build time; never edit them by hand.
- A `Canvas` renderer: integer pixel scale from the design system, no smoothing, the camera follows a point and
  clamps to the map edges, sprites and tall tiles sorted by their foot y, animation frames from `frameMs`.
- A collision grid (tile size from the map) with `isWalkable(tile)` and a door/interactable lookup by position.
- Per-frame values (camera, animation time) stay in Compose state, never in a StateFlow.

**Acceptance criteria**
- [ ] Unit tests: the `.tmj` loader reads village-v1's layers, doors and spawns; collision matches the map's
      collision layer on 5 sampled tiles; depth order puts a sprite with a lower foot y behind.
- [ ] The desktop app draws the village with the placeholder when `CTL_ATLAS_DIR` is unset, and with the real
      atlas when it is set (screenshot of each in the PR).
- [ ] 60 fps on desktop and on a mid-range Android phone with the whole village on screen (frame time in the PR).

## CTL-506: Walk the village, the HUD, sleep to end the day (feature:world)

Figma page **HUD (D-103)** (portrait, landscape, tablet, desktop) and the hotbar addendum. Needs CTL-512 (the
pixel fonts and the Dusk hover and focus colours) first.

- `feature:world` (`cutetown.kmp.feature`): the world screen draws the map (CTL-505) and the player sprite.
- Moving: a floating joystick on the left; tap the ground to walk there (A* on the collision grid); WASD / arrow
  keys and click-to-walk on desktop. Walking costs engine time: one `Walk(1)` per 6 tiles walked (Design Review
  B6), applied as the player crosses each 6th tile. Doors move between maps (the village and your house).
- HUD bound to `GameRepository`: clock, date and season, weather, stamina bar, wallet; the phone button and the
  hotbar are drawn but open nothing yet ("coming soon" toast).
- Context button: shows the nearest interactable's verb from the map objects. Only **Sleep** (your bed, or the
  house door after 18:00) acts in this ticket: the night resolves, a placeholder night card shows the
  `NightSummary` totals (the D-105 sheet comes in sprint 6), the game autosaves, and the next morning starts.

**Acceptance criteria**
- [ ] ViewModel tests: walking 12 tiles advances the clock by 2 minutes; sleeping runs the night once and saves.
- [ ] On Android (portrait and landscape) and desktop: start a new game, walk to the house, go in, sleep, see the
      next morning; quit and Continue lands in the same day (screen recording in the PR).
- [ ] Pass-out at 02:00 works as the engine rules say (the wake choice is a simple dialog until sprint 7).

## CTL-507: Design Review round 1 leftovers in the engine: healer, wake, hens, the jobs measure

From [design-review-1.md](design-review-1.md) (M4, M11, M2; decided 2026-11-29).

- **Healer (M4):** after passing out, `WakeChoice.HEALER` costs 1% of net worth (`healerFeePermille` 10, at least
  `healerMinFee` 100, at most `healerMaxFee` 1,500) and wakes with `healerWakeStamina` 90 (was full); `REST` stays
  70. Net worth as Design Review M3 defines it.
- **Butcher's hens (M11):** a new butcher also starts with 2 adult laying hens (`butcherStartingHens` 2), so it
  has eggs to sell from day 2.
- **Jobs measure (M2):** in `tools/sim-bots`, income per hour = net income ÷ game minutes spent on actions and
  travel (not waiting or sleeping). `jobs_vs_business` compares the worker's side-job pay per active hour with the
  median business role's: band 25–45% (the Entry band, 35% ± 10%) while the town is a Village. Keep it advisory;
  report the number.

**Acceptance criteria**
- [ ] Unit tests: the healer fee at net worth ₱0, ₱50,000 and ₱1,000,000 is ₱100, ₱500 and ₱1,500; healer wake
      gives 90 stamina.
- [ ] `solo`: "Early targets" reports the butcher's week 1 average (before/after in the PR) and "No losing role"
      still passes. (The week 1 ≥ ₱0 target moved to CTL-509: DECISIONS.md, 2026-11-30, PR #115.)
- [ ] The checks table shows the new jobs measure for `solo` and `server-4` (before/after in the PR).
- [ ] An old save (fixture) loads: players keep their animals; only new games get the hens.

## CTL-508: Butchers fill vendors' meat and egg buy orders (E4 follow-up)

From `docs/plan/DECISIONS.md` (2026-11-30, PR #108). CTL-501's buy orders lifted trade between players to 2–5%;
half of what vendors sell is meat and eggs (CTL-409), which no player supplies through the board today.

- **Vendors (core:ai):** CTL-501's buy-order rule also covers egg, chicken meat and pork, but only while a butcher
  is in the world (the same reason crops need a farmer: an order nobody can fill only costs its fee). Same
  quantity rule (`soldYesterday × brainOrderDays` less held and open orders), price (`wholesaleMidPrice`), length
  and cash buffer.
- **Butchers (core:ai):** before selling meat or eggs wholesale, fill open buy orders for them, dearest first,
  while an order pays more than the wholesale sell quote (`Brain.sellToBuyOrders`, as farmers do). Filling costs
  the butcher no fee. `butcherPostsSellOrders` stays false.
- `brainOrderDays` 0 still switches every brain's board use off. No new Tunable unless the PR says why.

**Acceptance criteria**
- [ ] A unit test: a butcher with pork and an open pork buy order fills it before selling wholesale; one that
      pays less than wholesale is left.
- [ ] A unit test: a vendor posts no meat or egg buy order when no butcher is in the world.
- [ ] "Trade between players" is reported for `solo`, `server-4` and `server-8` before/after (CTL-501's numbers
      as before); aim ≥ 15% from season 3, report it if not (no gate yet). Still under 5% in `server-4` or
      `server-8`: say so in the PR, and choice (a) (farmers planting for vendors' demand) goes to Nhick and the PO.
- [ ] The butcher's operating income per hour is not below CTL-501's by more than 3% in any of the three.
- [ ] `payback` reported before/after: unchanged by this ticket (a vendor alone has no butcher). The ≤ 28 days
      target moved to CTL-510 (PO decision for PR #119: it read 43.0 days on `develop` before this PR).

## CTL-509: Butcher week 1: Early targets on operating income, no stall for a few eggs (M11 follow-up)

From `docs/plan/DECISIONS.md` (2026-11-30, PR #115). CTL-507 gave the butcher 2 laying hens, but its week 1 in
`solo` went from −₱575 to −₱612: week 1 counts the animals and feed stock bought, and with eggs to show the brain
keeps its stall at ₱100 a night for about ₱16 of eggs.

- **Early targets (tools/sim-bots):** week 1 and last week measure operating income, as CTL-501 did for "No losing
  role", "Roles even" and "Steady progress": purchases of wants and assets (tools, upgrades, the house, animals
  bought) are left out; upkeep, rent, feed, seeds and taxes stay in. The bands in `checks.json` stay as they are.
- **Butcher brain (core:ai):** take or keep the stall only when the goods it would list are expected to earn more
  than the night's rent (`stallRent`) at the stall price; otherwise sell them wholesale and leave the stall given up
  (CTL-412's errand). No new Tunable unless the PR says why.

**Acceptance criteria**
- [ ] A unit test: a butcher with only a few eggs (stall earnings below rent) sells them wholesale and gives up or
      doesn't take the stall; one with a batch of meat keeps it.
- [ ] `solo`: the butcher's week 1 average is ≥ ₱0 ("Early targets"), before/after for `solo` and `server-4`;
      "No losing role" still passes. Not reached: say what is left (feed stock, rent) and the band goes to Nhick
      and the PO; don't lower it here.
- [ ] Every role's Early targets before/after (`solo`, `server-4`), and the butcher's operating income per hour
      not below CTL-508's by more than 3%.

## CTL-510: The display's payback slipped to 43 days: find what moved it (E2 follow-up)

From `docs/plan/DECISIONS.md` (2026-11-30, PR #119). CTL-501 measured a lone vendor's stall display paying back
in 25.7 days (₱47 a day, `payback`, every seed). On `develop` at 2180298 it reads 43.0 days (₱28 a day), so it
moved after PR #108: the merges since are CTL-502 (saves), #109 (deterministic pow) and CTL-507 (healer, wake,
hens, the jobs measure; the likely one). `FindingsTest.aLoneVendorsDisplayPaysBackWithinOneSeason` still passes,
so that test doesn't measure what `payback` does.

- **Find the cause (tools/sim-bots, core:ai, core:sim):** run `payback` at 8aaef3a (PR #108's merge) and each
  merge after it to find the commit that moved it, then say in the PR what in that change costs the lone vendor
  ₱19 a day with the display.
- **Fix it at the cause** when the cause is a bug or a brain rule (a vendor's day, its wake time, the healer), not
  by changing the display: `stallDisplayPrice` stays ₱1,200 and the effect stays × 1.15 (Nhick's decision, row 32).
- **Make the test and the command agree:** the test fails when `payback` misses 28 days.
- If only a new display price or effect can reach ≤ 28 days (the run suggests ≤ ₱782), don't change it: report
  the back-solved value and it goes to Nhick and the PO.

**Acceptance criteria**
- [ ] The PR names the commit and the rule that moved `payback` from 25.7 to 43.0 days.
- [ ] `payback` ≤ 28 days for a lone vendor with `stallDisplayPrice` ₱1,200, or the back-solved price reported
      for Nhick and the PO.
- [ ] `FindingsTest.aLoneVendorsDisplayPaysBackWithinOneSeason` (or its replacement) fails at 43 days.
- [ ] No losing role and Roles even before/after (`solo`, `server-4`); the vendor's operating income per hour not
      below CTL-508's by more than 3%.

## CTL-511: Supply contracts: farmers grow for vendors (E4, choice a)

PO decision (claude.ai, 2026-11-30, on PR #119): trade between players is still 2–5% after buy orders and butchers
filling them, because farmers grow whatever they grow and sell it the day it's ripe. Choice **(a)**, built on the
design doc's **supply contracts** (Economy → Trading between players, decided v1): a fixed amount a day at a fixed
price for a set number of days, signed by both players; a missed delivery pays a small penalty. Meat and egg orders
above the middle price are **not** taken: that moves money to the butcher without making anyone need anyone.

- Engine: `OfferContract(to?, item, kgPerDay, price, days)` (to a player, or open on the board), `AcceptContract`,
  `CancelContract` (before it starts only). Each morning before the market, a running contract moves up to
  `kgPerDay` from the seller's inventory to the buyer at the price (as a board trade: `PLAYER_TO_PLAYER` /
  `BOARD_PURCHASES`, the 3% board fee once at signing, from the buyer). A short delivery pays the buyer
  `contractPenaltyPercent` (20) of the missing value; the buyer short of cash pays what it can and the rest is debt.
  Length 7–28 days; at most `maxContractsPerPlayer` (3) running per side.
- Vendor and butcher brains offer contracts for the goods they sold most last week (vendors: their staples and
  vegetables; butchers: corn as feed), about 80% of their average daily need, at the wholesale middle price, for 14
  days; they renew a contract that delivered well.
- Farmer brains accept open contracts they can fill from their plots (counting days to grow), plant for them first,
  then plant the rest as before; they keep the contract's kg back from the market.
- Report "Trade between players" for `server-4`, `server-8` and `solo` before/after, with the share of it that came
  through contracts.

**Acceptance criteria**
- [ ] Engine tests: a delivery moves goods and money once; a short delivery pays the penalty; the buyer's debt when
      short of cash; contracts end on their last day; same seed, same contracts.
- [ ] Trade between players reported; the aim is ≥ 15% from season 3 in `server-4` (advisory). If it's still under
      10%, the PR says which side held back (farmers' plots, vendors' offers, price) so the PO can decide the next
      lever.
- [ ] Roles even and No losing role don't get worse by more than 5 points; an old save loads.

## CTL-512: Design system follow-ups: the pixel fonts and Dusk hover and focus (CTL-503 follow-up)

From the PO decisions on PR #122 (DECISIONS.md, 2026-11-30). CTL-503 shipped on the platform font
(`PixelFonts.Fallback`) and with Light's `button/fill-hover` and `focus/ring` in Dusk; both must be right before
CTL-506's HUD is judged on looks.

- **Fonts:** bundle Jersey 10 and Micro 5 (Google Fonts, SIL Open Font License) as compose resources in
  `core:designsystem`, each with its `OFL.txt`, and set them in `PixelFonts` (the type scale stays as in
  `tokens.json`). They are not purchased assets: committing them is fine. If the session can't download them, stop
  with `LOOP: BLOCKED fonts: put Jersey10-Regular.ttf, Micro5-Regular.ttf and their OFL.txt in docs/design/fonts/`
  and take them from there once Nhick adds them.
- **Dusk hover and focus:** read Dusk `button/fill-hover` and `focus/ring` from Figma (D-102 Button, Dusk mode) into
  `docs/design/tokens.json` and drop the "use the Light ones in Dusk" fallback. With no Figma MCP tools in the
  session, the PO in claude.ai reads them into `tokens.json` first; if they aren't there when the ticket starts, do
  the fonts and stop with `LOOP: BLOCKED Dusk hover and focus not in tokens.json`.
- Regenerate the catalog screenshots (Light and Dusk).

**Acceptance criteria**
- [ ] The type scale renders in Jersey 10 / Micro 5 on desktop, Android and iOS (the catalog screenshots); the OFL
      texts ship with the fonts.
- [ ] `TokensTest` checks the Dusk hover and focus values against `tokens.json` (no Light fallback left).
- [ ] In the Dusk screenshot the Hover tab's label reads clearly on its fill.

## CTL-513: Contracts follow-up: partial signing, plots for contract demand, season-crossing contracts (E4)

From the PO decisions on PR #127 (DECISIONS.md, 2026-11-30). After CTL-511, trade between players is 3.1% in
`server-4` (aim ≥ 15%). The PR showed that farmers' plots hold it back: big offers (16–28 kg a night) go unsigned,
small ones are signed and delivered. Contracts that cross into a new season cause most missed deliveries and
penalties. Choice **(a)+(b)** from the PR. A cool store (c) and more farmers per vendor (d) are not part of this
ticket. Brain work only, plus the smallest engine change partial signing needs.

- **Partial signing (a):** a farmer may sign part of an open offer, in whole kg a night, at least
  `contractMinPartKg` (2). What's left stays open on the board for another farmer until the offer expires. Each part
  is its own contract (its own penalty, end and renewal); the buyer pays the 3% fee on the part signed. A part counts
  toward `maxContractsPerPlayer` on both sides. Vendors keep making one offer per crop.
- **Plots for contract demand (b):** the farmer's plot purchase rule counts the plots its signed contracts need
  (staggered groups included) as demand, so contracts can pay for new plots, under the same payback and reserve
  rules as today.
- **Season-crossing contracts:** a farmer declines a contract, or the part of one, whose days in the next season
  need a crop it can't plant then, or one that pays less a plot-day there than its best crop that season. Other
  contracts that cross a season are kept, sized for the slower season as now.
- Report Trade between players for `server-4`, `server-8` and `solo` before and after (the share through contracts),
  plus No losing role's lowest careful season.

**Acceptance criteria**
- [ ] Engine test: a part signing leaves the rest open, and the fee is paid on the part. Brain tests: a farmer signs
      part of an offer too big for its plots, a farmer buys a plot for contract demand, a farmer declines a contract
      it can't grow for in the next season. Same seed, same contracts.
- [ ] Trade between players reported; the aim is ≥ 15% from season 3 in `server-4` (advisory). If it's still under
      10%, the PR says what held it back.
- [ ] Roles even and No losing role are not more than 5 points worse than after CTL-511. No losing role's lowest
      careful season is reported against CTL-511's (server-4 ₱9,661, server-8 ₱11,060, solo ₱5,399) and is not
      lower. `--set brainContractDays=0` still gives the pre-CTL-511 numbers.

## CTL-514: Build follow-ups: the atlas test on Android, okio with kotlinx-datetime 0.7 (CTL-504 follow-up)

From the PO decisions on PR #128 (DECISIONS.md, 2026-11-30). Two build problems CTL-504 found and left alone. Neither
changes the game; both must be fixed before the next develop → main PR, whose full build runs the Android unit tests.

- **The atlas test on Android:** `AtlasTest.a_fetched_atlas_loads_its_sprites` (composeApp `commonTest`, from
  CTL-401) fails in `:composeApp:testDebugUnitTest` because `android.graphics.Bitmap` is not mocked on the JVM. Move
  it to `desktopTest` (or keep the image decoding out of the Android unit-test run another way); it must still run in
  `desktopTest`. If CTL-505 already did this, say so and skip it.
- **okio and kotlinx-datetime:** okio's `FakeFileSystem` 3.9.1 needs kotlinx-datetime 0.6 (`Clock`), but material3
  brings in 0.7.1, so composeApp's UI test uses a temp folder. Bump `okio` in `gradle/libs.versions.toml` to a
  release whose `FakeFileSystem` works with kotlinx-datetime 0.7, and switch `AppShellTest` to `FakeFileSystem`. If
  no okio release does, keep the temp folder and say why in the PR. (The PR touches `libs.versions.toml`, so it waits
  for Nhick's merge.)

**Acceptance criteria**
- [ ] `./gradlew :composeApp:testDebugUnitTest` passes; `AtlasTest` still runs in `desktopTest`.
- [ ] `AppShellTest` runs on `FakeFileSystem`, or the PR says which okio versions were tried and why none fit.
- [ ] `./gradlew testDebugUnitTest desktopTest` and `spotlessCheck` pass.

## CTL-515: Operating income counts held inputs: feed, seeds and feed corn at cost (butcher week 1)

PO decision (claude.ai, 2026-11-30, on PR #125): the butcher's week 1 ends at −₱145 a day, all of it feed bought on
days 1 and 4 for chicks that don't lay yet. That feed isn't lost: it sits in the barn. Operating income (CTL-501)
already leaves out assets bought; held **inputs** are the same kind of thing. So the measure changes, not the game:
no starting feed, no daily feed buying, no lower target.

- Operating income (used by Early targets, No losing role, Roles even and Steady progress) adds the change in held
  inputs, valued at what was paid for them (feed, feed corn, seeds, bait when fishing exists): bought and still held
  counts as kept, used or spoiled counts as spent. Goods held to sell are already in net worth; leave those as they
  are.
- Value held inputs first-in first-out at their purchase price (the ledger's `FEED_AND_SEED` flows give the cost).

**Acceptance criteria**
- [ ] A unit test: buying 10 kg of feed and using 3 kg the same day counts 3 kg as spent in that day's operating
      income; the rest counts the day it's used or spoils.
- [ ] `solo` and `server-4`: the butcher's week 1 average is reported before/after; ≥ ₱0 is the aim. If it's still
      below, the PR shows what's left and the PO decides (no target change in this ticket).
- [ ] No other role's Early targets move by more than ₱50 a day.

## CTL-516: Vendors offer contracts farmers can grow: in season, a slot left for parts (E4)

From the PO decisions on PR #134 (DECISIONS.md, 2026-11-30). After CTL-513, trade between players is 2.7% in
`server-4` and 3.7% in `server-8` (same 10 seeds; aim ≥ 15%). The PR's refusal log shows the blocker is now on the
vendor side: vendors offer for last week's sales, often a crop that is out of season for farmers or an offer that
crosses into the next season, so farmers decline it at every part size. And a vendor whose open offers fill its 3
contract slots leaves no room to split one. Choice **(e)+(g)** from the PR, brain only (core:ai), no engine change.
Pricing offers against the farmer's alternative (f) is not part of this ticket.

- **In season (e):** a vendor offers a crop only when, over each season the contract's nights fall in, a farmer
  would grow it at least as well a plot-day as that season's best crop sold wholesale (the same test CTL-513's
  farmers use to decline). Otherwise the offer is shortened to end on the season's last night, when that still
  leaves at least 7 nights; else that crop isn't offered until the next season.
- **A slot for parts (g):** a vendor keeps one of its `maxContractsPerPlayer` slots free while it has an open offer
  big enough to split (≥ 2 × `contractMinPartKg` kg a night), so a part can be signed.
- Report Trade between players for `server-4`, `server-8` and `solo` before (CTL-513, `11d5379`) and after, on the
  same 10 seeds (1–10, 5 years), plus the share through contracts and why it's still low if it is.

**Acceptance criteria**
- [ ] Brain tests: a vendor doesn't offer a crop that pays a farmer less a plot-day than the season's best crop; a
      vendor shortens an offer that would cross into the next season (and skips it under 7 nights); a vendor with an
      open splittable offer keeps a contract slot free. Same seed, same contracts.
- [ ] Trade between players reported on the matched 10 seeds; the aim is ≥ 15% from season 3 in `server-4`
      (advisory). If it's still under 10%, the PR says what held it back.
- [ ] Roles even and No losing role are not more than 5 points worse than CTL-513, and No losing role's lowest
      careful season is not lower, both on the same 10 seeds. `--set brainContractDays=0` still gives the
      pre-CTL-511 numbers. *PO decision on #140:* the lowest careful season is compared with `--set
      economyEvents=OFF` (events share the game's random stream, so any brain change rolls different events);
      the events-on numbers are reported, not judged. CTL-517 makes events independent of brain changes.

## CTL-517: Economy events seeded from the world seed and the season (balance comparisons)

From the PO decisions on PR #140 (DECISIONS.md, 2026-11-30). Economy events (Events.kt) are rolled from a stream that
brain actions advance, so a brain-only change rolls different events and moves the "lowest careful season" by
thousands of pesos (CTL-516: server-4 ₱12,856 → ₱8,872 with events on, ₱16,461 → ₱16,510 with events off). Roll each
season's events from a `SeededRandom` derived only from the world seed and the season index (and the event kind), so
two commits that differ only in brains roll the same events. Engine change in core:sim; the weather stays as it is.

- Same world seed, same season → same events, whatever the players did that season.
- Saves keep working: nothing new in the save beyond what the derivation needs (a SaveCodec migration only if a
  field changes).
- Expect every pinned number to move once; re-pin them in this PR and list the old and new values.

**Acceptance criteria**
- [ ] Engine test: two worlds with the same seed and different player actions roll the same events in the same
      seasons; a different seed rolls different ones. Same seed, same world (determinism tests pass).
- [ ] Events still follow their rules: own chance per season (Low halves, Off none), at most one running, none in a
      player's first season, festival days and New Year inflation unchanged.
- [ ] Check table for `solo`, `server-4`, `server-8` (10 seeds, 5 years) before and after, with events on; the
      re-pinned numbers listed. From this ticket on, "not lower" criteria are compared with events on again.

## CTL-518: More contract offers per vendor (E4, trade between players)

From the PO decisions on PR #140 (DECISIONS.md, 2026-11-30). After CTL-516, trade between players is still about 3%
in `server-4` (aim ≥ 15% from season 3); the PR shows offers are now the bottleneck (9–14 in two years). Brain only
(core:ai), no engine change. Not part of this ticket: pricing offers against the farmer's alternative (f), and meat
and egg contracts with butchers.

- A vendor offers for several crops at once, not only its top one: each crop it sold last week that passes
  CTL-516's in-season test (ContractFit.kt), most sold first, within `maxContractsPerPlayer` and still keeping
  CTL-516's slot for parts.
- The dev may also raise the offered share of a vendor's average day above 80% if the runs show it helps; the
  number goes in Tunables with the evidence in the PR.

**Acceptance criteria**
- [ ] Brain tests: a vendor with two in-season crops sold last week offers for both (slots allowing); it still
      skips a crop that fails the in-season test and still keeps a slot free for a splittable open offer. Same
      seed, same contracts.
- [ ] Trade between players reported for `server-4`, `server-8` and `solo` before (CTL-516) and after, same 10
      seeds (1–10, 5 years), with the share through contracts; if still under 10%, the PR says what held it back.
- [ ] Roles even and No losing role not more than 5 points worse than CTL-516, No losing role's lowest careful
      season not lower (with events off unless CTL-517 is merged), `--set brainContractDays=0` unchanged.
