# Design sprint D10: multiplayer

M4 (Ktor server, host and join, helpers, day sync, trade) is the engine's "later", but its screens can be settled
now, so `server` and `core:netplay` are built against a known flow. The design doc (Multiplayer and AI neighbors,
decided) gives the rules: one engine on the phone and on the host's server, so a world moves between them as a save;
a host runs the server on a PC, a Raspberry Pi or an Android phone (iOS joins, never hosts); friends join by QR code,
IP or LAN discovery; up to 8 players, 4 on a phone host; AI neighbours fill empty roles; the host sees each player's
ping and can kick or ban; each player's clock runs on their own actions and the day resolves when everyone sleeps or
the host's timer runs out; offline players hire a helper; chat is emotes and quick phrases only. Same loop: one Figma
page per ticket, notes under "D-100x result", one PR per ticket into `develop`.

| Id | Deliverable | Status |
|---|---|---|
| D-1001 | Hosting: Play together on the title, host or join (and iPhone's join-only), the host setup (world, players, day timer, who can join, password, world rules), the host screen (QR, address, players with ping, AI neighbours in empty roles, kick and ban), stop hosting, the Android foreground notification, the PC host window | done (PR #103, [Figma](https://www.figma.com/design/ZFzvCc8FGXAENkQCSLPba2), page "Host (D-1001)") |
| D-1002 | Joining: games nearby (LAN), scanning the QR, typing an address, the password; connecting and its errors (full, other version, wrong password, banned, host gone); the first visit to a world (your character there, the late joiner's kit); losing the connection and coming back | done (PR #104, [Figma](https://www.figma.com/design/ZFzvCc8FGXAENkQCSLPba2), page "Join (D-1002)") |
| D-1003 | The shared day: other players in the world (name tag, what they are doing), sleeping and waiting (who is asleep, the host's timer), the night summary on a server, logging off with a helper (farmhand, animal keeper, stall keeper; wages, the 7-day stop), "while you were away" | done (PR #107, [Figma](https://www.figma.com/design/ZFzvCc8FGXAENkQCSLPba2), page "Shared day (D-1003)") |
| D-1004 | Talking and seeing each other: the emote and quick-phrase tray (a phrase with an item and price; a wheel on controllers), speech bubbles, the chat log, a player's card (role, level, plaques, their board orders), the player list in the pause menu | done (PRs #110, #111, [Figma](https://www.figma.com/design/ZFzvCc8FGXAENkQCSLPba2), page "Chat (D-1004)") |

**Order:** D-1001, D-1002, D-1003, D-1004 (each builds on the one before).

## D-1001 result (done)

Figma page **Host (D-1001)** (one section): the title with Play together, the host-or-join choice (and its iPhone
version), the host setup, the hosting screen, the player menu (kick and ban), the stop-hosting confirm, the Android
notification while hosting (all phone 2x), and the PC host window (640 x 360, 2x).

- **Title** (D-201): **Play together** sits under New game, also on first launch. The version line stays ("v0.1.0").
- **Play together:** two cards. **Host a game** ("This device runs the village…", up to 4 players on a phone, 8 on a
  PC) and **Join a game** (D-1002). A line says everyone needs the same game version. On iPhone and iPad the Host card
  is disabled with the reason (design doc: iOS can join, not host) and points to Android or a PC.
- **Host setup:**
  - **World:** one of your offline saves (slot cards' name and date) or **New world** (character creation, D-106,
    then the creator's settings). Hosting a save makes it a server world; it stays in its slot and can still be played
    alone later (the design doc: a world moves between phone and server as a save; AI neighbours take the roles of
    players who aren't there).
  - **Game:** Players 2 / 3 / 4 (a PC also offers 5 to 8), Timer Off / 10 / 20 / 30 minutes, Who joins **Wi-Fi** (LAN
    only, found by discovery) or **Address** (anyone who has the address; the host forwards the port on their own
    router, no relay in v1), Password (optional).
  - **The day timer starts when the first player sleeps** (PO decision: a timer from the start of the day would cut
    short whoever plays slowest). Off means the day waits for everyone. Players who haven't slept when it ends keep
    what they did (design doc).
  - **World rules → Edit** opens Settings, World tab (D-403): events, incidents, growth pace, climate years, mining
    danger, politics. The same settings, so a server keeps the world's own.
  - **Start hosting.**
- **Hosting screen:**
  - The **join card**: a QR code (drawn at run time), the address and port, the world's name, Wi-Fi or Address,
    password on or off.
  - **Players (n of max):** your row (host), each guest with role and ping (green under 80 ms, amber to 200, red
    above), and a "···" menu; free places show the AI neighbour holding that role.
  - **Play** goes into the world (the server keeps running); **Stop hosting** asks first.
  - Players can be watched from the pause menu too (D-1004).
- **Player menu:** Kick (leaves now, can join again) or Ban (can't join this world again; the ban list is part of
  the world save, unban from the host screen). Their house, stall and goods stay, and their helper keeps working
  (D-1003).
- **Stop hosting:** guests go back to their title screen with a notice (D-1002); the world saves first, and the day
  carries on from there next time it is hosted. Everyone's progress lives in that world, on the host's device.
- **Android notification:** while hosting, a foreground-service notification: "Hosting Sampaguita", "3 of 4 players
  · Day 14 · 2 asleep", actions **Open** and **Stop hosting** (which opens the app's confirm). It can't be swiped
  away.
- **PC host window:** the join card on the left, a players table (name, role, ping, today: asleep, at work, done; a
  "···" menu for kick and ban; AI neighbours listed), and a log (joins, saves, who slept, the timer) on the right.
  Closing the window stops the server (with the same confirm). This is the desktop app's host mode; a headless
  `server` for a Raspberry Pi is the same engine with a text log and a config file.
- **Dev notes:**
  - The QR holds a join link, for example `ctl://join?h=192.168.1.23&p=4040&w=<world id>&v=0.1.0`, never the
    password. Port 4040 is a placeholder: pick a default and let the host change it.
  - LAN discovery: Android NSD, Apple Bonjour (iOS 14+ needs `NSLocalNetworkUsageDescription` and
    `NSBonjourServices` in Info.plist, and shows the local network prompt the first time), JmDNS or a UDP broadcast on
    desktop. Or one UDP broadcast everywhere, which needs the same iOS local network permission.
  - Phone host: a foreground service with a type that Play accepts for a local game server. `dataSync` is limited
    to 6 hours a day on Android 15, enough for an evening but worth knowing; `connectedDevice` or `specialUse` need a
    Play declaration. Hold a Wi-Fi lock while hosting. Ask for notification permission (Android 13+) before hosting.
  - Hosting cap: 4 on a phone, 8 on a PC (design doc). AI neighbours fill empty core roles (`GameState.newServer`).
- **Placeholders:** every player's picture is the example character (the Cozy People pack's player sprites come with
  character creation); the notification's small icon waits for the app icon's monochrome version.

## D-1002 result (done)

Figma page **Join (D-1002)** (one section): games nearby, scanning the code, typing an address, the password, joining,
the errors, the first visit, the welcome kit (all phone 2x), then losing the connection, giving up, and the title after
the host stops.

- **Join a game** (from Play together):
  - **Recent:** worlds you have played on, with your character there ("Mara (Vendor) · Dry 14") and when you last
    played; one tap goes straight in when the host is up.
  - **On this Wi-Fi:** games found by discovery while the screen is open ("Searching"): the world, "Nhick's game",
    players n of max, and a tag: Password, Full or Needs v0.2.0 (the last two greyed out, with the reason).
  - A line for when nothing shows (same Wi-Fi, or use the code or the address), **Scan code**, **Address**, and
    **Join** for the selected game.
- **Scan the code:** the camera with a viewfinder; it joins on its own once it reads the host's QR (D-1001). The
  first time, the system asks for the camera; without it, Address still works. The same link scanned with the phone's
  own camera opens the game at this step.
- **Type an address:** address and port (both on the host's screen). A line says that over the internet the host
  forwards the port first (no relay in v1, D-1001).
- **Password:** a sheet with the world's name and the host ("Nhick set a password"), the field, **Remember for this
  game** (on by default), Cancel and Join.
- **Joining:** a card with the steps (reaching the game, same version, loading the village, your character) and a
  bar; Cancel.
- **When it can't join:** one sheet at a time, each with what happened and what to do: can't reach the game (Try
  again), full (OK), different version (Update, or ask the host), wrong password (Try again), banned (OK). The page
  shows all five together.
- **First visit:** "Welcome to Sampaguita", the date and the village size, **who lives here** (players with their
  roles and the host, then the AI neighbours), and **Make my character** (D-106's steps; the creator's world settings
  are skipped, they are the host's). Any role is open, several players can share one.
- **An AI neighbour stays when a player takes their role** (PO decision): neighbours are part of the cast (design
  doc), and the town's size factor already grows with the number of players, so the market makes room.
- **Welcome kit** (only when you join after day 1): the role's starter kit and the **join grant** ("A quarter of the
  middle player's net worth, up to ₱50,000", design doc and `Town.kt`; the numbers are Tunables). Grandma Pilar's
  tutorial runs for you alone.
- **Losing the connection:** a banner over the dimmed world ("Connection lost · Trying again (2)…"); input pauses,
  because only the host's world counts and nothing is played offline. When it is back, play goes on where your clock
  was. After 30 seconds, a sheet: "Can't reach Nhick's game", everything up to your last action is saved on the host,
  **Title** or **Try again**.
- **The host stops:** guests land on the title with a Warning toast, "Nhick stopped hosting." (D-1001's confirm).
- **Dev notes:**
  - A player on a server is a device player id (made once, kept in the app's preferences) plus their character in
    that world, so the same phone rejoins as the same character. Moving a character to another phone comes later.
  - The join check sends the game version and a protocol version; any difference is "Different version".
  - The QR's `ctl://join?...` link needs an Android intent filter and an iOS URL scheme so the system camera opens the
    game.
  - Remembered passwords live in the platform's secure storage (Android Keystore, iOS Keychain), per world, never in a
    save.
  - Discovery runs only while the Join screen is open (battery). iOS shows the local network prompt the first time
    (D-1001's notes).
  - Reconnect: retry with backoff for 30 seconds before the sheet; a player who drops counts as offline for the day
    timer and the helper rules (D-1003) only after they leave or time out.
- **Placeholders:** players' pictures are the example character; the AI neighbours use Pilar's portrait.

## D-1003 result (done)

Figma page **Shared day (D-1003)** (one section): other players in the world, waiting for the others after you
sleep, the night summary on a server, the day timer running, leaving with a helper, and coming back (a short absence
and one past 7 days). All phone 2x.

- **Other players in the world:** each has the D-704 name tag with their name and role ("Mara · Vendor"); AI
  neighbours keep "Farmer · AI". Your own character has no tag. Tapping a player opens their card (D-1004). A toast
  says when someone joins or leaves ("Jun joined the game."). Each player sees the others where they are on the
  viewer's own clock (design doc: NPC positions follow each viewer's clock; players are shown where the server last
  saw them).
- **Crops are walk-through** (PO decision, as in Stardew Valley; it replaces "nobody walks on crops" from PR #107):
  everyone (you, other players, AI neighbours, NPCs) walks across planted tiles, and walking never harms a crop. No
  collision change: the D-303 collision stays buildings, trunks and water. If trellis crops (beans, grapes) or giant
  crops arrive later, those block walking, like in Stardew. NPC routines still keep to the paths.
- **Waiting for the others:** going to bed on a server shows **Sleeping…** instead of the night summary: everyone with
  Asleep or "Up · 18:40" (their own clock), the host's timer if it is running, and **Phone** (the phone and the chat
  still work). Sleeping can't be undone: the bed ends your day, as offline.
- **Who the day waits for** (PO decision): players who are connected and awake. A player who left (with or without a
  helper) doesn't hold the day up, and a dropped connection stops holding it after the 30-second reconnect (D-1002).
  AI neighbours finish their day at its start (core:ai `Neighbors`), so they never wait.
- **The day timer** (D-1001: it starts when the first player sleeps): players still up see a timer chip under the
  clock ("Day ends 1:58") and a Warning toast at 2 minutes ("The others are asleep: 2 min left.").
- **When the timer ends and you are still up** (PO decision): your day ends at the time on your clock, as if you went
  to bed then. You keep what you did (design doc), and the wake rules are the usual ones (after midnight you wake with
  90 stamina, D-206); it never counts as passing out.
- **Night summary on a server:** the D-105 summary, with "Everyone slept." in its heading and a **Between players**
  section (board trades with other players: "Mara bought 20 kg tomato from your board order."). Everything else is
  the same as offline.
- **Leaving the game** (pause menu → **Leave game**; the host has Stop hosting instead, D-1001): "Your house, stall and
  goods stay in Sampaguita. Who looks after things while you're away?", then the design doc's three helpers, each
  ticked on its own:
  - Farmhand: waters and harvests into storage, never plants or sells.
  - Animal keeper: feeds, collects eggs and milk, no breeding.
  - Stall keeper: opens your stall at your prices, never haggles, sells about 70% of what you would.
  The sheet shows the total per day and the wallet. Helpers stop when the money runs out (and leave a note) or after 7
  days away. The design doc's day rates (₱120, ₱100, ₱150 + 5%) are Tunables starting values.
- **While you were away** (on rejoin, before the world): the days you missed, what the helpers did and their wages,
  **Between players**, and the village's news. Each night's full summary stays in the Village Daily archive.
- **After 7 days away:** an **On hold** section ("Helpers stopped after 7 days. Your crops stopped growing and the
  village fed your animals for free. Everything starts again today."), and **Work** for a job with a schedule (design
  doc: a warning after 3 missed shifts, the job lost after 7, skill levels kept).
- **Dev notes:**
  - The timer is real time, so it lives in `server`, never in core:sim (determinism): when it runs out the server
    applies an end-of-day action for each player still up, at their clock.
  - Helpers act in the night for players who are away (a night step on servers only); their wages are a MoneyFlow
    sink (`HELPER_WAGES`, a new kind). From the 8th away day the player is frozen: crop growth days don't count and
    animal feed costs nothing.
  - "While you were away" sums the away nights' `PlayerNight` records, so the server keeps them until the player
    comes back.
  - Missed contract deliveries still count unless the farmhand has stock to hand over (design doc).
- **Placeholders:** players use the example character in the world (the Cozy People sprites come with character
  creation).

## D-1004 result (done)

Figma page **Chat (D-1004)** (one section): the chat art (our own, `our-art-v6`), the chat tray, the **Selling…**
phrase, bubbles in the world with the small log, the full chat log, a player's card, and the players list in the pause
menu, then the controller-only wheel. All phone 2x.

- **The rule** (design doc, decided): emotes and a tray of quick phrases, shown as speech bubbles over the character
  and in a small chat log. No free text and no voice in v1, so the game needs no chat moderation.
- **Chat tray** (PO decision, after review: a wheel fights both thumbs on a phone, the finger hides it, and it has
  no room to grow; the design doc's Chat line now says tray). A new HUD button under the phone button (`Icon/Chat`),
  on servers only. Tap it and a tray slides up over the bottom of the screen: **Say**, a close button, the five emotes
  as big tiles (wave, heart, laugh, thumbs up, come here), then the phrases as chips: **Selling…**, "Need help?",
  "Thanks!", "See you at the market", "Good morning!", "Good night!". One tap sends and closes the tray; the world stays
  visible above it, lightly dimmed. Room for more phrases later: the chips wrap.
- **Desktop and controller:** T opens the same tray (1–5 send the emotes, the mouse picks a phrase). On a controller
  the wheel stays (Figma: "the wheel (controller only)"): hold the right shoulder, aim with the right stick, let go
  (D-803), because a stick picks a direction without covering anything.
- **Selling…** (design doc: a phrase can carry an item and a price): pick a good from your bag, its quality shows as
  stars, set the price per unit (with today's wholesale range beside it), see the bubble, **Say it**. **Also post it on
  the board** (on by default) posts a matching sell order (3% fee, D-302), so the phrase turns into trade between
  players: the sim found that trade far below its 15% check (CTL-408 to CTL-411).
- **Bubbles:** over the speaker for 4 seconds (one at a time; a new one replaces the old). Emotes show the icon
  alone. An item phrase shows the item icon, stars and price. Bubbles only show for players on screen; everyone
  else's land in the log.
- **Small log:** the last 3 lines under the clock, fading after 10 seconds; joins and leaves are grey. Tapping it opens
  the **chat log**: today's lines with times, and **Find** on an item phrase, which opens the board at that order.
- **A player's card** (tap a player or their bubble): their picture, name, role and the role's skill level, "In
  Sampaguita since Dry 2", their Hall of Fame plaques (design doc), and **their board orders** with **Buy** / **Sell**
  (fills the order, D-302). **Wave** sends the wave emote to them; **Mute** hides their bubbles and log lines for you
  only (kept per world). The host also gets Kick and Ban here (D-1001).
- **Players in the pause menu:** everyone with role and what they are doing (At the farm, At the market, Asleep, Away ·
  helpers on), then the AI neighbours; tap for the card. The host also gets **Host screen**.
- **Art:** `our-art-v6.json` = v5 plus a row at y 152: `Emote/Wave`, `Emote/Laugh`, `Emote/Thumbs up`, `Emote/Come
  here` and `Icon/Chat` (16 x 16 each), drawn by `docs/design/tools/gen_emotes.py`; the heart emote is `Icon/Heart`.
  The PNG is on Drive in `Our art (icons, FX)`. Code-drawn: AI-made for the store question.
- **Dev notes:**
  - A chat message is an id from a fixed list (an emote or a phrase), with an optional item, quality and price, never
    text. The server checks it and passes it on. It never goes through core:sim and is not saved with the world (the
    log is today's only).
  - Rate limit: at most one message every 2 seconds per player, from the server.
  - The board post from **Selling…** is a normal `PostOrder`.
  - The atlas tool reads our art's sprite list (`docs/design/atlas/our-art-v5.json` today): moving it to
    `our-art-v6.json` is the next atlas version.
- **Placeholders:** players' pictures are the example character; no Hall of Fame plaques exist yet.
