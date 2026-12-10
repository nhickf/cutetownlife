# Sprint 24: M4 multiplayer, part 2 (the client and the screens)

Planned by the PO check-in, 2026-12-11 (GAPS.md, fifth round of 2026-12-10/11). Sprint 23 builds the engine's rules for
several humans and the protocol (`core:netplay`: messages, `HostSession`, discovery). This sprint puts multiplayer on
screen: the client, Play together, hosting, joining, the shared day, leaving with helpers, chat and the player card,
all Figma-designed in D10 ([design-10.md](design-10.md): D-1001 hosting, D-1002 joining, D-1003 the shared day,
D-1004 chat). Everything here is Linux-buildable: the host runs in the same process over a **loopback transport** until
the Ktor server (CTL-993) exists, so every screen is testable with fake devices.

Rules for the whole sprint:
- **Features never depend on `core:netplay`** (a source module). `core:data` wraps it: a feature sees only core:data's
  types (`ServerGames`, `HostedGame`, `JoinState`, `ChatLine`, ...), mapped from core:netplay's inside core:data.
- **The world screen stays one screen:** a server world is a `RunningGame` like a solo one. core:data's server game
  implements the same `GameRepository` contract (state from `StateChanged`, `act` sends `Act` and returns the
  `Accepted` outcome or the refusal), so feature:world needs no second code path; server-only things (other players,
  Sleeping…, chat) read `RunningGame.server: ServerInfo?` (null offline).
- **Determinism stays:** real time (ping, the timer, reconnect, bubble fades) lives in core:data / Compose state, never
  in core:sim.
- Screens: the headless screenshot rule, portrait and landscape (CTL-872), under `docs/screenshots/CTL-<n>/`.
- Art: pack sprites in `sprites.json` only (Nhick, 2026-12-10). The emotes are there (`Emote/Wave`, `Emote/Laugh`,
  `Emote/Thumbs up`, `Emote/Come here`, `Emote/Love` for the heart). There is no `Icon/Chat` since CTL-977c: the chat
  button uses `Emote/Wave` (a near sprite, PO). Player pictures are each player's look (`Player.look`, CTL-978).

Order: 985 → 986 → 987 → 988 → 989 → 990 → 991 → 992; 993 once CTL-983 is merged by Nhick.

## CTL-985: The game client in core:data

D-1002 (joining steps, losing the connection, the host stops), D-1003 (who the day waits for). Depends on 982.

- **Device id:** a random id made once and kept in `settings.json` beside the device settings (core:saves'
  `SettingsStore`: a `deviceId` field; missing → made and stored on first read). `SettingsRepository.deviceId()`.
- **`Transport`** (core:netplay): `send(ClientMessage)`, `incoming: Flow<ServerMessage>`, `close()`. **`LoopbackHost`**:
  runs a `HostSession` in this process and hands out a `Transport` per local device (tests open two or three). The Ktor
  transport (CTL-993) is the same interface.
- **`ServerGames`** (core:data, interface + internal impl, bound in `dataModule`):
  - `host(slot, HostSetup(maxPlayers, timer, who: WIFI | ADDRESS, password?, port 4040)): HostResult` opens the slot's
    save, `SetHost(deviceId, maxPlayers)` (a phone 4, a PC 8), starts the session (loopback until CTL-993) and joins the
    host's own device; `hosted: StateFlow<HostedGame?>` (world, join link, players with role, connected, ping ms, today:
    `Asleep` / `Up(clock)` / `Away(helpers)`), `kick(deviceId)`, `ban(deviceId)`, `unban(deviceId)`, `stopHosting()` (saves
    first, then `HostStopped` to every guest).
  - `join(target: JoinTarget(link | address+port), password?): Flow<JoinState>`: `Reaching`, `CheckingVersion`,
    `Loading`, `FirstVisit(worldName, date, size, residents)` (then `makeCharacter(name, role, look, pronoun)` sends
    `JoinWorld`), `InWorld`, or `Failed(CantReach | Full | OtherVersion(host) | WrongPassword | Banned)`.
  - While in a world: the running game in `GameRepository.game` (the shared contract above), `RunningGame.server`
    (`ServerInfo`: world name, host name, you are host, players, `dayWaitsFor`, timer end or null, connection
    `Connected | Lost(attempt) | GaveUp | HostStopped(hostName)`).
  - **Reconnect** (D-1002): on a dropped transport retry after 1, 2, 4, 8 and 15 s (30 s in all), input paused
    (`act` returns null while `Lost`); then `GaveUp`. Time is passed in (a `Clock` interface), so tests run instantly.
  - **Remembered passwords:** in memory for the app's run, per world id (the platform secure store is a device check
    for later, GAPS).
- `FakeServerGames` in core:testing (scripted states for screen tests).

**Acceptance criteria**
- [ ] Tests (loopback, 2 and 3 devices, a fake clock): host and join; first visit → character → in the world; each
  failure; two players act and see each other's state; both sleep → one night on both; a drop and a reconnect inside
  30 s, and `GaveUp` after; stop hosting → `HostStopped` on the guest; the device id is stable across reads.
- [ ] Offline play unchanged (`RunningGame.server` null; the existing GameRepository tests pass).

## CTL-986: Play together and the host setup

D-1001 (Figma page **Host (D-1001)**: the title, the host-or-join choice, the host setup). Depends on 985.

- **New module `feature:play`** (`cutetown.kmp.feature`), keys `PlayTogetherKey`, `HostSetupKey`, `HostingKey`,
  `JoinKey` (registered in the saved-state configuration), its Koin module in `AppModules.kt`.
- **Title:** **Play together** under New game (also on first launch).
- **Play together:** two cards, **Host a game** ("This device runs the village…", "Up to 4 players on a phone, 8 on a
  PC") and **Join a game**; the line "Everyone needs the same game version (v0.1.0)". On iOS the Host card is disabled:
  "iPhone and iPad can join. Host on Android or a PC." (`platformCanHost`, expect/actual).
- **Host setup:** World (the slot cards, or **New world** → character creation, `CreateKey`, then back here); Players
  2 / 3 / 4 (a PC also 5–8); Timer Off / 10 / 20 / 30 min; Who joins Wi-Fi / Address; Password (optional, 1–16
  characters); **World rules · Edit** → Settings' World tab for that slot (CTL-817 / CTL-960); **Start hosting** →
  `ServerGames.host` → `HostingKey`. Errors (the slot won't open) as a K toast.

**Acceptance criteria**
- [ ] ViewModel tests with `FakeServerGames` and `FakeSavesRepository`: the choices, iOS's disabled card, Start hosting
  sends the setup, the error.
- [ ] Screenshots: title, Play together (Android and iOS), host setup; portrait and landscape.

## CTL-987: The hosting screen

D-1001 (the hosting screen, the player menu, stop hosting, the PC host window). Depends on 986.

- **Join card:** a QR code of the join link (`ctl://join?h=…&p=4040&w=…&v=…`, never the password), the address and
  port, the world's name, Wi-Fi or Address, "Password on" / "No password".
- **QR:** a small pure-Kotlin encoder in core:ui (`QrCode.encode(text)`: byte mode, error correction M, versions 1–6,
  enough for a 120-byte link), drawn as whole art-px squares. No new library. Tests against known encodings (the
  reference matrices of 3 sample strings, written into the test).
- **Players (n of max):** your row (Host), each guest (picture from their look, name, role, ping dot: green < 80 ms,
  amber ≤ 200, red above) with a **···** menu: Kick (asks) / Ban (asks; `ServerGames.ban`); free places show the AI
  neighbour holding that role ("Farmer · AI"); **Banned** list with Unban.
- **Play** opens the world (`WorldKey(slot)`; the session keeps running); **Stop hosting** asks ("Everyone goes back to
  their title. The world saves first.") → `stopHosting()` → the title.
- **Desktop:** the same screen in the window's wide layout: the join card left, the players table right with "today"
  (Asleep, Up · 18:40, Away · helpers on), and a log of joins, leaves, saves, who slept and the timer (the last 50
  lines, `HostedGame.log`).

**Acceptance criteria**
- [ ] QR tests; ViewModel tests (players, kick / ban / unban, stop hosting, the log).
- [ ] Screenshots: hosting (phone, 3 of 4 players with an AI place), the player menu, the stop confirm, desktop.

## CTL-988: Joining a game

D-1002 (Figma page **Join (D-1002)**). Depends on 985, 984.

- **Join a game:** **Recent** (worlds you joined, "Mara (Vendor) · Dry 14", last played; kept by core:data in
  `settings.json`'s recent list, at most 5), **On this Wi-Fi** ("Searching", entries from CTL-984's listener while the
  screen is open: world, "Nhick's game", n of max, tags Password / Full / Needs v0.2.0, the last two disabled with why),
  the empty line ("Same Wi-Fi? Or use the code or the address."), **Scan code** (disabled "Coming soon" until the camera
  ticket, a device check), **Address**, **Join**.
- **Address:** host and port (default 4040), the line about forwarding the port over the internet.
- **Password sheet:** "Nhick set a password", the field, Remember for this game (on), Cancel / Join.
- **Joining card:** the four steps from `JoinState` and a bar; Cancel.
- **Errors:** one sheet each (can't reach: Try again; full: OK; other version: "Nhick's game is v0.2.0. Update, or ask
  the host."; wrong password: Try again; banned: OK).
- **First visit:** "Welcome to Sampaguita", the date and village size, who lives here (players with roles, the host,
  then AI neighbours), **Make my character** → the creator without its world settings (`CreateKey` with a join flag,
  feature:setup: the slot step and the world rows hidden) → `makeCharacter` → the world.
- **Welcome kit card** (joined after day 1): the starter kit and the join grant amount from the outcome.
- The `ctl://join` link opened from outside (Android intent filter, iOS URL scheme) is a later device ticket (GAPS).

**Acceptance criteria**
- [ ] ViewModel tests: discovery list (add, expire), each `JoinState`, each error sheet, password remembered, first
  visit → character → world, recent worlds.
- [ ] Screenshots: join list with three games (one password, one full, one other version), address, password,
  joining, the five errors, first visit, welcome kit.

## CTL-989: The shared day on screen

D-1003 (Figma page **Shared day (D-1003)**). Depends on 985.

- **Other players** drawn in the world from their look at the position the server last saw them on the same map, with
  the D-704 name tag "Mara · Vendor" (AI neighbours "Farmer · AI"; you have none); a tap opens their card (CTL-992; until
  then nothing). Toasts "Jun joined the game." / "Jun left the game.".
- **Crops are walk-through** (D-1003, PO decision, as decided in D10): planted tiles no longer block walking, offline too
  (`walk.blocked` drops planted plots; `findPath`'s blocked set too; Farming's "Planted tiles block walking" goes). Walking
  never harms a crop. Update CLAUDE.md's feature:world note.
- **Sleeping…** (servers only; offline keeps the night summary at once): going to bed shows everyone (Asleep, "Up ·
  18:40" by their own clock, Away), the host's timer when running ("Day ends 1:58"), **Phone**; the night summary
  follows when the night comes, with "Everyone slept." in its heading and a **Between players** section (board trades
  with other players: "Mara bought 20 kg tomato from your board order.", from the night's board lines with a player
  counterpart).
- **Timer chip** under the clock for players still up ("Day ends 1:58", Compose clock from `ServerInfo.timerEnd`) and a
  Warning toast at 2 minutes ("The others are asleep: 2 min left.").
- **Connection:** `Lost(n)` → a banner over the dimmed world ("Connection lost · Trying again (2)…"), input paused;
  `GaveUp` → a sheet "Can't reach Nhick's game" (Title / Try again); `HostStopped` → the title with a Warning toast
  "Nhick stopped hosting.".

**Acceptance criteria**
- [ ] Tests: other players' actors and tags, join / leave toasts, crops walkable (path through a planted plot),
  Sleeping… rows, the timer chip and the 2-minute toast, the banner, give-up sheet and host-stopped toast; offline
  unchanged otherwise.
- [ ] Screenshots: the plaza with two players, Sleeping…, the timer chip, connection lost, can't reach.

## CTL-990: Leaving with helpers, and while you were away

D-1003 (leaving the game, while you were away, after 7 days). Depends on 985, 980.

- **Pause menu → Leave game** (servers, guests; the host has Stop hosting, CTL-987): "Your house, stall and goods stay
  in Sampaguita. Who looks after things while you're away?", three ticks (Farmhand ₱120, Animal keeper ₱100, Stall
  keeper ₱150 + 5%, from `Tunables.helpers` after inflation, with what each does), the total a day and the wallet ("Pays
  for N days"), **Leave** → `HireHelpers` then `SetAway(true)` (via the session) → the title.
- **While you were away** (on rejoin, before the world, from `Outcome.awayNights`): the days missed, per night what the
  helpers did (watered, harvested, fed, eggs, listed) and their wages, Between players, the village's news; an **On
  hold** section after 7 days ("Helpers stopped after 7 days. Your crops stopped growing and the village fed your
  animals for free. Everything starts again today."); **Continue**.

**Acceptance criteria**
- [ ] Tests: the sheet's totals and days, the actions sent, the away card from 3 nights and from 9 (on hold).
- [ ] Screenshots: leave sheet, while you were away (short and on hold).

## CTL-991: Chat: the tray, bubbles and the log

D-1004 (Figma page **Chat (D-1004)**). Depends on 985, 981.

- **Chat button** under the phone button on servers only (`Emote/Wave` icon); desktop **T**. The tray slides up: Say,
  close, the five emotes as tiles (`Emote/Wave`, `Emote/Love`, `Emote/Laugh`, `Emote/Thumbs up`, `Emote/Come here`;
  desktop 1–5), the phrases as wrapping chips (Selling…, Need help?, Thanks!, See you at the market, Good morning!, Good
  night!). One tap sends and closes; refused by the limiter → a toast "One message every 2 seconds.".
- **Selling…:** pick a good from the bag (quality stars), price a unit with today's wholesale range beside it, the bubble
  preview, **Also post it on the board** (on; posts `PostOrder` sell, 1 day, the amount picked, the 3% fee shown), **Say
  it**.
- **Bubbles** over the speaker for 4 s (one at a time; a new one replaces), emotes icon only, an item phrase icon +
  stars + price; only for players on screen.
- **Small log** under the clock: the last 3 lines, fading after 10 s, joins and leaves grey; a tap opens the **chat
  log** (today's lines with times; **Find** on an item phrase opens the board's Orders at that player's order).
- `ChatLine` from core:data; never saved; muted players (CTL-992) left out.

**Acceptance criteria**
- [ ] Tests: tray sends each id, Selling… sends the chat and the order, the limiter toast, bubble replacement and
  expiry (Compose clock in the test), the log's 3 lines and fading, Find.
- [ ] Screenshots: tray, Selling…, bubbles in the plaza with the small log, chat log.

## CTL-992: A player's card and Players in the pause menu

D-1004 (the player card, players in the pause menu), D-1001 (kick and ban from the card). Depends on 989, 991.

- **Player card** (tap a player or their bubble): picture, name, role and the role's skill level, "In Sampaguita since
  Dry 2" (`joinedDay`), their Hall of Fame plaques (CTL-949), **their board orders** with Buy / Sell (fills, as the
  board's cards), **Wave** (sends the wave emote), **Mute** / Unmute (hides their bubbles and log lines for you only;
  kept per world id in `settings.json`), and for the host **Kick** / **Ban** (asks first).
- **Pause menu → Players** (servers): everyone with role and what they are doing (At the farm, At the market, At the
  quarry, Asleep, Away · helpers on: from their map and state), then the AI neighbours; a tap opens the card; the host
  also gets **Host screen** (`HostingKey`).

**Acceptance criteria**
- [ ] Tests: the card's rows, fill an order from it, Wave, Mute hides bubbles and lines and survives a reopen, host-only
  kick / ban, the Players list's activities.
- [ ] Screenshots: a player's card (guest and host view), Players in the pause menu.

## CTL-993: The Ktor server and client transport

D-1001 (hosting from a phone or a PC, the headless server). **Waits for CTL-983's library entries (Nhick merges).**

- `server` module (JVM): a Ktor CIO websocket server on the setup's port running `HostSession`; one JSON
  `ServerMessage` / `ClientMessage` a frame; the headless entry point (`server --save <file> --port 4040 --max 8
  --timer 20`) with a text log. The desktop app's host mode and the Android host use the same server code (`jvmMain` /
  `androidMain` of core:netplay or the module the dev picks; Android's foreground service and Wi-Fi lock are a device
  ticket for later).
- A Ktor client `Transport` (websockets) for joining; `ServerGames` picks it for an address or a found game.
- Ping: a `Ping` / `Pong` every 5 s (`HostedGame` players' ping).

**Acceptance criteria**
- [ ] `ktor-server-test-host` tests: hello / welcome over a real socket on 127.0.0.1, two clients play a day and sleep
  → one night, a dropped socket → reconnect, ping.
