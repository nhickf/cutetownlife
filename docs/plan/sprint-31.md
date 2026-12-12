# Sprint 31: playtest readiness (a played year end to end, a late-game save, every screen over a year)

Planned by the PO check-in, 2026-12-12 (GAPS.md, round of 2026-12-12, fourth). Sprint 30 ends with CTL-1034. The gap
check found no rule left that the cloud can build before the first playtest (the rest waits for Nhick: maps, pack art,
the server libraries, store SDKs, sound). What playtest-ready still lacks is proof: nothing yet plays a whole year
through the same paths a phone uses (GameRepository, SaveStore, the world screen's view builders), and no save holds
every late-game system at once. This sprint adds that proof. It changes no rule or number.

Rules for the whole sprint:
- **No game rule changes.** A test that finds a bug fixes it in the same ticket (smallest fix, its own test) and names it
  in the PR under "Found and fixed". A bug too big for the ticket: leave the test `@Ignore`d with the ticket number of a
  new `todo` row the dev adds to STATUS.md under this sprint, and say so in the PR.
- No save version change (none of these tickets adds state).
- Tests run in `desktopTest` (JVM) and stay under 3 minutes each on CI; a slow run is cut to fewer days with the reason
  in the PR, never skipped.
- The shared driver lives in `core:testing` (a test dependency, may use `core:ai`), so core:data and feature:world use
  the same played year.
- Screens: the headless screenshot rule, portrait and landscape (CTL-872), under `docs/screenshots/CTL-<n>/`.

Order (after 1034): 1037 → 1035 → 1036.

## CTL-1035: A played year through GameRepository and the saves

Playtest readiness (ROADMAP M2: "one playable year on a phone ... saves"). core:testing + core:data tests, M. Depends on
CTL-504, CTL-877.

- `core:testing` `BrainPlayer(repository: GameRepository, role: Role, style = CAREFUL, seed)`: a `GameTable` whose
  actions go through `GameRepository.act` (`runBlocking` is fine on the JVM) and whose state is the repository's
  running game, driving the human's day with core:ai's `brainFor(role, …)` (`playDay`: wake choice, the day, bed).
  `playDays(n, onNight: (NightSummary) -> Unit)`.
- core:data desktopTest `PlayedYearTest`, one test per role (Farmer, Vendor, Butcher, Worker, Fisher), world seed 7:
  `DefaultGameRepository` over a real `SaveStore` on okio's `FakeFileSystem`, `newGame(slot 1, NewGame(...))`, then 113
  days (a year and New Year's morning). Every 7th night: `save()`, `close()`, `open(1)`, and the reopened `GameState`
  equals the one before closing (SaveCodec's equality), the slot card's date equals the state's.
- Asserted each night: exactly one `NightSummary` on `nights`, the date one day on, no exception, no NaN or negative
  stamina; a refused action is fine (brains try things), but the human acts at least once every day.
- At the end: year 2, day 1; the human's net worth above its start for Farmer, Vendor, Worker and Fisher (the butcher's
  herd counts in net worth: above its start too); `world.json` at most 2 MB (`MAX_YEAR_SAVE_BYTES`); the PR lists each
  role's save size, net worth and the test's time.

**Acceptance criteria**
- [ ] `BrainPlayer` in core:testing with a unit test (one day played through a FakeGameRepository).
- [ ] `PlayedYearTest`: five roles, a year each, reopen every 7 nights, all asserts above; green on CI.
- [ ] PR: per role save size, net worth start → end, time; "Found and fixed" if anything was.

## CTL-1036: Every screen through a played year

Playtest readiness. feature:world tests, M. Depends on CTL-1035.

- feature:world desktopTest `PlayedYearScreensTest`: a `WorldViewModel` on a `FakeGameRepository(playNeighbors = true)`
  (the real engine) whose human is played by CTL-1035's `BrainPlayer` (Vendor, world seed 7) for 113 days.
- After every night, with the VM's state collected: dismiss the night, landfall, results and morning cards as the screen
  does (their actions), then open and close in turn the phone home and every app the player can open (Village Daily, Map
  both tabs, Calendar, Market board both tabs, Bank, Messages and the first thread, People and the first profile, Village
  Guide, Collection and each tab, Camera / album), the bag's tabs, the Today sheet and the pause menu with Players
  hidden offline. Each must build its UI state without an exception, and every visible string must be at most its
  module's line limit (70, or the context-button fit for labels; reuse the existing limit tests' helpers).
- Headless screenshots (portrait and landscape) of the night summary and the morning card on each season's first
  morning (4 seasons + New Year), and of the phone home on day 113: `docs/screenshots/CTL-1036/`.

**Acceptance criteria**
- [ ] `PlayedYearScreensTest` green on CI within 3 minutes.
- [ ] The screenshots committed; PR lists anything found and fixed.

## CTL-1037: A late-game save that holds everything

Playtest readiness; guards every later migration. core:saves desktopTest + a fixture, S. Depends on CTL-1034 (the last
save version of sprint 30).

- desktopTest `LateGameSaveTest` builds, through `reduce` where an action exists (direct state only where none does, and
  commented), one `GameState` with every optional system in use: a player Chief with an open proposal and a recall
  asked; a married player with a moved-in spouse, a teen with a chore, a moved-out child (a letter due) and generation 2
  elders; a pet; a bicycle, a leased-out tricycle and a spare, a hired jeepney driver, a vehicle on order, both
  franchises; a reporter with leads, evidence and a story; a scandal; photos, a hung frame, a contest entry, a Daily
  entry; regional fair entries (crop and animal); a closed building and pains running; an away player with helpers and
  away nights; board orders both sides, a supply contract, a loan, crop insurance; one request of every `RequestKind`;
  the chest with goods; a Trades course and a built piece.
- SaveCodec round trip equals; encode → decode → encode gives the same bytes; `SaveStore` write and load returns it.
- The encoded save is committed as `core/saves/src/desktopTest/resources/saves/late-game-v<N>.json` (N = the version
  when built), and `OldSaveTest` loads it: from then every new save version must migrate it (as the older fixtures).

**Acceptance criteria**
- [ ] `LateGameSaveTest` green; the fixture committed and loaded by `OldSaveTest`.
- [ ] A short comment at the top of the test lists which systems it covers, so the next system added is added there.
