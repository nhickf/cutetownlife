# Sprint 23: M4 multiplayer, part 1 (the engine and the protocol)

Planned by the PO check-in, 2026-12-10. M3 is complete offline once sprint 22 is done ([GAPS.md](GAPS.md)); the next
milestone in the [roadmap](ROADMAP.md) is **M4 Multiplayer** (Ktor server, host and join, helpers, day sync, trade).
Its four screens were designed in D10 ([design-10.md](design-10.md): D-1001 hosting, D-1002 joining, D-1003 the shared
day, D-1004 chat). This sprint builds what every screen stands on, all Linux-buildable and testable without a device:
the engine's rules for a world with several humans (joining, away players and helpers, the day timer's end), and the
protocol a server and a client speak. The server module and the screens follow in sprint 24.

Rules for the whole sprint:
- **Determinism stays:** nothing real-time goes into core:sim. A server turns real time (the day timer, a dropped
  connection) into ordinary actions (`TimeUp`, `SetAway`) that the engine applies like any other.
- **One engine everywhere:** the same `reduce` on a phone and a server; a world moves between them as a save.
- Save versions: each ticket that changes `GameState` takes the next free `SaveCodec` version (CTL-973 takes 60) with
  a migration and its test.
- Dependency rules as CLAUDE.md: `core:netplay` is a source module (features never depend on it); `core:sim` never
  depends on it.
- **New library entries** (`ktor-server-*`, websockets) touch `gradle/libs.versions.toml`, which only Nhick merges:
  that is CTL-983, kept apart so the rest of the sprint never waits on it.

Order: 978 → 979 → 980 → 981 → 982 → 984; 983 any time (it waits for Nhick's merge).

## CTL-978: Joining a server world in the engine

D-1002 (first visit, welcome kit); the design doc's Multiplayer (late joiners, join grant: `Town.kt`'s
`joinGrantPercent` 25, `joinGrantMax` ₱50,000, already Tunables).

- **`Player.deviceId: String?`** (null offline and for AI neighbours): the device player id a server knows a human by.
  `GameState.playerFor(deviceId)`.
- **`Action.JoinWorld(deviceId, name, role, look, pronoun?)`** (a world action, not a player's; applied by a server
  for a device it doesn't know yet): adds a human with that role's starter kit and, after day 1, the join grant
  (the existing late-joiner path in `Town.kt`), `joinedDay` = today. Refusals (`joinRefusal`): `Banned`,
  `WorldFull(max)` (humans only count; `GameState.maxPlayers`, default 8, 4 for a phone host: the server sets it),
  `AlreadyJoined`, `InvalidName(problem)` (core:common `Names`). **An AI neighbour holding the same role stays**
  (D-1002, PO decision): nobody is removed.
- **Bans and kicks:** `Action.Ban(deviceId)` / `Unban(deviceId)` (host only: `GameState.hostDeviceId`, set when a save
  is first hosted, `SetHost(deviceId)`), `GameState.banned: Set<String>`. A banned player's house, stall and goods
  stay (D-1001); they can't join again. Kick is the server's (a disconnect), not the engine's.
- **Save:** next version: `deviceId` null for every player, no host, no bans, `maxPlayers` 8.

**Acceptance criteria**
- [ ] Tests: join on day 1 (kit, no grant) and on day 30 (kit + the grant, ≤ ₱50,000), each refusal, the neighbour of
  the same role stays, ban / unban (host only), a banned device's join refused, the migration.
- [ ] 30-day report and world checks unchanged (sim-bots never join).

## CTL-979: The shared day in the engine: away players and the timer's end

D-1003 (who the day waits for, the timer's end). The engine already resolves the night once every player is asleep.

- **`Player.away: AwaySince?`** (the day they left; null = here). `Action.SetAway(deviceId, away: Boolean)` (a world
  action the server sends when a player leaves the game, times out after the 30 s reconnect, or comes back). An away
  player **doesn't hold the day up**: the night resolves once every human who isn't away is asleep (AI neighbours
  finish their day at its start, as now). A world with every human away doesn't advance (nothing to wait for, nothing
  played).
- **`Action.TimeUp(deviceId)`** (the server's, when the host's day timer runs out): ends that player's day at their own
  clock, as if they went to bed then; it never counts as passing out; the wake rules are the usual ones (after
  midnight 90 stamina, D-206).
- **`dayWaitsFor(state): List<PlayerId>`** (connected humans not asleep, not away) for the Sleeping screen and the
  server's timer.
- **Save:** next version: nobody away.

**Acceptance criteria**
- [ ] Tests: two humans, one asleep and one away → the night resolves; one up → it waits; TimeUp at 22:10 and at 01:30
  (wake stamina as D-206); TimeUp never passes out; everyone away → no night; `dayWaitsFor`; the migration.
- [ ] Offline play unchanged (one human, never away): 30-day report and world checks unchanged.

## CTL-980: Helpers while a player is away

D-1003 ("Leaving the game", "While you were away", "After 7 days away"); the design doc's helper rates.

- **`Action.HireHelpers(farmhand, animalKeeper, stallKeeper)`** (the player, before leaving; booleans, any
  combination; no clock). `Player.helpers`.
- **`Tunables.helpers` (`HelperTunables`):** `farmhandPesos` 120, `animalKeeperPesos` 100, `stallKeeperPesos` 150 a
  day, `stallKeeperCutPercent` 5 (of the stall's sales), `stallKeeperSalesPercent` 70, `maxAwayDays` 7 (new
  DECISIONS row; the design doc's numbers).
- **A night step on servers only** (players with `away` and helpers; offline never has one): the farmhand waters every
  growing plot and harvests ripe ones into storage (never plants, never sells; storage full: into the bag); the animal
  keeper feeds from the feed stock and collects eggs (no breeding, no butchering); the stall keeper lists what the
  player last listed at their tiers from the bag and storage, never haggles, and the night's buyers take
  `stallKeeperSalesPercent` of what they would have. Wages are paid that night: `MoneyFlow.HELPER_WAGES` (a sink).
  **No money left:** the helpers stop and leave a note (notice `HELPERS_STOPPED`, args: the day). Contract deliveries
  go on from stock, as offline.
- **From the 8th away day the player is on hold:** helpers stop (notice `HELPERS_STOPPED`, args "7 days"), crops don't
  count growth days, animals are fed free (no feed used, no hunger), the stall stays closed; nothing else runs for
  them.
- **While you were away:** each away night's `PlayerNight` is kept in `Player.awayNights` (at most `maxAwayDays` + 1,
  oldest dropped) until the player comes back (`SetAway(false)` hands them to the screen and clears them).
- **Save:** next version: no helpers, no away nights, the helper numbers at their defaults.

**Acceptance criteria**
- [ ] Tests: each helper's night (watered, harvested into storage, fed, eggs, stall at 70%), wages and the stop when
  money runs out, the 8th day's hold (growth and feed frozen), awayNights kept and cleared, offline unchanged, the
  migration.
- [ ] 30-day report and world checks unchanged.

## CTL-981: The protocol: core:netplay messages

D-1001 / D-1002 dev notes (join check, version), D-1004 dev notes (chat).

- **New module `core:netplay`** (KMP, `cutetown.kmp.library`; depends on core:sim, core:ai (CTL-982's host loop), core:model,
  core:common and kotlinx-serialization only; add it to settings.gradle.kts). No networking yet: messages, codecs and pure rules.
- **Messages** (`@Serializable`, one sealed `ClientMessage` and one `ServerMessage`, JSON): `Hello(gameVersion,
  protocolVersion, deviceId, password?)`; `Welcome(worldId, worldName, you: PlayerId?, state)` (null `you` = first
  visit, D-1002) or `Refused(reason: Full | OtherVersion(host) | WrongPassword | Banned | NoPassword)`;
  `Act(action, seq)` → `Accepted(seq, outcome)` / `Rejected(seq, refusal)`; `StateChanged(state or a delta)` (a full
  state is fine for v1; note its size in the PR); `Chat`; `Bye`. `PROTOCOL_VERSION` 1.
- **Actions on the wire:** `Action` (core:sim) becomes serializable (a sealed hierarchy with class discriminators) or a
  `WireAction` mirror in core:netplay maps both ways; the dev picks and says why in the PR. A round-trip test covers
  every `Action` subtype (a test that fails when a new action has no serializer).
- **Version check** `joinCheck(hello, host)`: any difference in game or protocol version is `OtherVersion`.
- **Chat** (D-1004): `ChatMessage(id: ChatId, item?, quality?, price?)`; `ChatId` the five emotes (WAVE, HEART, LAUGH,
  THUMBS_UP, COME_HERE) and the six phrases (SELLING, NEED_HELP, THANKS, SEE_YOU_AT_MARKET, GOOD_MORNING, GOOD_NIGHT);
  never free text; `SELLING` needs an item, quality and price, the others none (`chatRefusal`). `ChatLimiter`: one
  message every 2 seconds a player (time passed in, pure).
- **Join link** (D-1001): `JoinLink.parse("ctl://join?h=…&p=…&w=…&v=…")` / `format`; never a password. Default port
  **4040** (new DECISIONS row).

**Acceptance criteria**
- [ ] Tests: every message and every action round-trips through JSON; join check (same, other game version, other
  protocol); chat refusals and the limiter; join link parse / format (bad links refused).
- [ ] Module rules: core:sim and features don't depend on core:netplay.

## CTL-982: A world on a server, without the network: the host loop

The server's game logic as plain Kotlin, so sprint 24's Ktor server only moves messages.

- **`HostSession`** (core:netplay, JVM-free common code): holds the world's `GameState`, a password, `maxPlayers`, the
  day timer (Off / 10 / 20 / 30 min, D-1001; it **starts when the first player sleeps**), and the connected devices.
  `onHello` → Welcome / Refused; `onAct(deviceId, Act)` applies `reduce` for that device's player only (a device can't
  act for another: `NotYours`), serially; `onDisconnect(deviceId)` → after `reconnectSeconds` (30) `SetAway(true)`;
  `onTick(now)` fires `TimeUp` for every player still up when the timer ends and warns at 2 minutes left
  (`TimerWarning`); after each night it saves through a `WorldStore` interface (core:saves' SaveStore in the apps).
- **Chat:** checked (`chatRefusal`, `ChatLimiter`), relayed to every device, never applied to the engine, never saved.
- **AI neighbours** play each morning as offline (core:ai `Neighbors`), before humans act.
- Time is passed in (`now: Long` millis); no clock reads, so it is fully testable.

**Acceptance criteria**
- [ ] Tests with two and three fake devices: hello / refusals (full, version, password, banned), acting only for
  yourself, a full day where both sleep → one night, the timer from the first sleeper (TimeUp at the end, the warning
  at 2 min), a drop and a reconnect inside 30 s (not away) and after (away, the day goes on), chat relayed and
  rate-limited, a save after each night.

## CTL-983: Server libraries (for Nhick to merge)

- Add to `gradle/libs.versions.toml`, on the existing `ktor` version (3.1.3): `ktor-server-core`, `ktor-server-cio`,
  `ktor-server-websockets`, `ktor-server-test-host`, `ktor-client-websockets`. Nothing else; no module uses them yet.
- One small PR; the auto-merge skips `libs.versions.toml`, so it waits for Nhick (say so in the PR). It blocks only
  sprint 24's server module.

**For Nhick (PO check-in 2026-12-11): no PR exists.** The loop and the PO may not edit `libs.versions.toml`, so add
these under `[libraries]`, next to the other ktor lines, and push to develop:

```toml
ktor-server-core = { module = "io.ktor:ktor-server-core", version.ref = "ktor" }
ktor-server-cio = { module = "io.ktor:ktor-server-cio", version.ref = "ktor" }
ktor-server-websockets = { module = "io.ktor:ktor-server-websockets", version.ref = "ktor" }
ktor-server-test-host = { module = "io.ktor:ktor-server-test-host", version.ref = "ktor" }
ktor-client-websockets = { module = "io.ktor:ktor-client-websockets", version.ref = "ktor" }
```

Then set CTL-983 `done` and CTL-993 `todo` in STATUS.md.

**Acceptance criteria**
- [ ] The build passes with the entries unused.

## CTL-984: Games nearby: LAN discovery

D-1001 / D-1002 (Wi-Fi games, "Searching"); dev notes: one UDP broadcast everywhere.

- **`core:netplay`'s `Discovery`:** `expect`/`actual`: the JVM (desktop and the server) announces and listens with a
  UDP broadcast on port 4041 once a second while hosting / while the Join screen is open; Android and iOS are stubs that
  return nothing until sprint 24 (Android NSD or the same UDP with a multicast lock; iOS needs the local network
  permission, a device check for Nhick).
- **Announcement** (`@Serializable`, ≤ 512 bytes): world id and name, host name, players n of max, game and protocol
  version, password on / off, port. The Join list's tags come from it (Password, Full, Needs v…: D-1002).
- Entries vanish 5 s after the last announcement.

**Acceptance criteria**
- [ ] Tests: the announcement's codec and size; the listener's list (add, refresh, expire after 5 s, time passed in);
  on the JVM a loopback test (announce and hear it on 127.0.0.1) that skips when the sandbox has no UDP.
