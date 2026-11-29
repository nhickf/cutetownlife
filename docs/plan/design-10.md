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
| D-1001 | Hosting: Play together on the title, host or join (and iPhone's join-only), the host setup (world, players, day timer, who can join, password, world rules), the host screen (QR, address, players with ping, AI neighbours in empty roles, kick and ban), stop hosting, the Android foreground notification, the PC host window | in review ([Figma](https://www.figma.com/design/ZFzvCc8FGXAENkQCSLPba2), page "Host (D-1001)") |
| D-1002 | Joining: games nearby (LAN), scanning the QR, typing an address, the password; connecting and its errors (full, other version, wrong password, banned, host gone); the first visit to a world (your character there, the late joiner's kit); losing the connection and coming back | todo |
| D-1003 | The shared day: other players in the world (name tag, what they are doing), sleeping and waiting (who is asleep, the host's timer), the night summary on a server, logging off with a helper (farmhand, animal keeper, stall keeper; wages, the 7-day stop), "while you were away" | todo |
| D-1004 | Talking and seeing each other: the emote and quick-phrase wheel (a phrase with an item and price), speech bubbles, the chat log, a player's card (role, level, plaques, their board orders), the player list in the pause menu | todo |

**Order:** D-1001, D-1002, D-1003, D-1004 (each builds on the one before).

## D-1001 result (in review)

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
