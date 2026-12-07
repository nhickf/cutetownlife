# Design sprint D17: art in the game, sound, and the sprint 8 screens

D16 drew the missing art, but the game can't show it yet. The atlas build still reads `our-art-v5.json` by default,
and the cast recipes (`cast-v1.json`) aren't looks in `characters-v1.json`. The village map has no chapel, no
waiting shed and no Town-level lots, and the plaza stall is placeholder boxes. Nothing has been planned for sound
beyond the volume sliders in Settings (D-207). Sprint 8 builds the rest of the M2 screens from pages drawn months
ago. D17 closes all three gaps.

Same loop as before: one Figma page per ticket where there is something to see, notes under "D-170x result", and one
PR per ticket into `develop`. Changes to `docs/design/atlas/` and `docs/design/maps/` run CI because the build reads
them. Those tickets keep the build green and leave the `tools/atlas` code alone. If a code change is needed, the
result names it as a CTL ticket for the PO.

**The packs come first** (D16's rule): only what the packs lack is drawn as our art, by a script in
`docs/design/tools/`. Pack-derived previews stay private: in Figma or in chat, never in git.

| Id | Deliverable | Status |
|---|---|---|
| D-1701 | The atlas lists for v2: every our-art sprite from v6 to v19 that a screen or map uses goes in the lists, with names the code can look up (`vehicle-*`, `Place/*`, `Sign/*`, `Town/*`, the hats as character layers). The fifteen D-1601 cast recipes become named looks in `characters-v1.json`, beside player, pilar, teddy, carmen, rudy and mel. Also a list of what atlas v2 holds and its size against the 2048 cap, plus the one-line change that makes `our-art-v19.json` the default (a CTL ticket, not done here) | in review |
| D-1702 | The village map, second version (`village-v2.tmj`, from `gen_village.py`): the chapel and waiting shed on the plaza road; the stall drawn from pack pieces (the summer pack's food cart or the town pack's market stall) instead of boxes; the Town-level lots (school, health center, rural bank, restaurant, repair shop, barber shop), each an object with a `townLevel` property so they appear as the town grows; the founder's statue spot and the plaque wall. `village-v1.tmj` stays until the app switches (a CTL ticket). Figma: the map preview at each town level | todo |
| D-1703 | Sound and music: a cue list for every screen and moment (title, each season by day and night, rain and typhoon, interiors, the night summary, festivals, a wedding, the cave, fishing, UI clicks and confirms, tools, coins, level-up, haggles), each cue with its loop or one-shot behaviour, priority, ducking and the Settings group it belongs to (Music, Sound effects or Ambience, D-207). Plus a mix sheet: target loudness, how cues fade, and which cues muffle indoors (D-504). The packs we have go against the list; anything missing becomes a shopping list with license notes. Written to `docs/design/audio/cues.json`, which the code reads later | done (2026-12-07; packs: shopping list) |
| D-1704 | Sprint 8 screens check: compare each screen sprint 8 builds (mining on screen, animals D-203, jobs and skills D-204, bank and cooperative D-205, the phone apps D-202, D-301 and D-302, storms D-206, settings D-207, and the desktop and controller additions from D-801 to D-805) with what the engine does now (Tunables, nested groups, contracts, the board, goals, eating, haggling). Each screen gets a verdict: it matches; it needs listed edits; or it needs a new frame, drawn on the ticket's Figma page. The result gives sprint 8's PO a table to write tickets from | done (2026-12-06; batch 3 tickets CTL-821 to CTL-828) |

**Order:** D-1701 first (it decides the names D-1702 places), then D-1702, then D-1704 (sprint 8 needs it before it
starts), then D-1703.

**Waiting on Nhick:** for D-1701 to show anything in the game, atlas v2 must be built from these lists, uploaded as
`Assets/Atlas/v2/` and pinned. For D-1703, the music and sound packs must be on Drive. The Assets folder has none
today (searched 2026-12-01), so the result starts as a shopping list unless the packs get uploaded first.

## Acceptance (every ticket)

- English only in game text. Names match the doc (the cast, places, buildings).
- No raw pack file or pack-derived image in git. Scripts, JSON lists and maps only.
- `./gradlew :tools:atlas:test` and `desktopTest` stay green when `docs/design/atlas/` or `docs/design/maps/` change
  (the map parser and atlas inputs are tested).
- The result names every follow-up CTL ticket it needs, with its one-line scope.

## D-1701 result (in review)

No Figma page: the ticket is lists only, and the looks are the D-1601 page's components.

**Already in atlas v2** (built and pinned 2026-12-01, commits cabbf1e and adf6931): our-art v1–v19 under their
existing names, the 11 adult cast looks and the beard layer. The names the code looks up for the D16 art:

| What | Atlas names |
|---|---|
| Vehicles (D-1602) | `vehicle-<id>-<direction>-<frame>-back` and `-front` (direction right, down, up; left is right mirrored; boats right only; frame 0 or 1), `vehicle-<id>-icon`. Rider and push offsets: our-art JSON `vehicles` |
| Places (D-1603) | `Place/Chapel`, `Place/Region map` |
| Town (D-1604) | `Sign/Health center`, `Sign/Barber shop` (where each board sits on its pack building: our-art JSON `signs`), `Prop/Trophy`, `Prop/Founder statue`, `Prop/Legacy plaque`, `Icon/School`, `Icon/Health`, `Icon/Bank`, `Icon/Restaurant`, `Icon/Repair`, `Icon/Barber`, `Icon/Statue`, `Icon/Trophy`, `Icon/Plaque` |
| Family (D-1304) | `Pet/Cat`, `Pet/Dog`, `Furniture/Pet bed`, `Item/Pet treat`, `Furniture/Crib (baby)` (the baby stage) |

**This PR, for atlas v3:**

- `characters-v1.json`: the layers `acc/glasses-0`, `acc/glasses-3` and `acc/earring_red-0`, added to Paolo, Nora and
  Mika as their recipes ask. All 12 adult and teen recipes now match `cast-v1.json` exactly.
- `our-art-v20.json`: v19's image with new names only. The three D-1604 hats are cut as character layers,
  `char/acc/hat-straw|hat-fishing|hat-miner/walk-<direction>` (8 frames, 100 ms, like the pack's walk). So a hat is
  one more layer id (`acc/hat-straw`), drawn last on any look. The `Hat layer/*` sheets are gone, so the pixels
  aren't packed twice. `our-art-v20.png` is byte-identical to v19's (SHA-256 `3c02f8c1…`): upload a copy under
  the new name.
- `characters-v1.json` `child`: the kids' looks (Bea, Jun, your child at the child stage) with the shortening
  recipe (`cut` 4 rows at row `at` 20 of every cell, the top moved down; gen_cast.py's `shorten`). The builder
  ignores the key until the CTL ticket below. The teen stage is a normal look (`teen-girl`), and the baby is the crib
  sprite.
- **Size:** the sprites add up to about 3.43 M px of the 4.19 M px a 2048 × 2048 atlas holds (82%; v2 was about 76%).
  Most of it is character strips 32 px tall, which shelf-pack tightly. If the build reports no free space anyway,
  the first thing to drop is the pick-up, water and hoe strips of the creator styles nobody wears yet.

**Build v3** the same way as v2, with `--version 3 --our-art <our-art-v20.png> --our-art-json
docs/design/atlas/our-art-v20.json`. Then upload `Assets/Atlas/v3/`, pin it, and check the build's free-space line.

**Follow-up CTL tickets (for the PO to schedule):**

1. *Atlas default lists:* `tools/atlas` Main.kt's default our-art JSON becomes `our-art-v20.json`, so a build needs no
   `--our-art-json` (the tests keep their v5 fixture).
2. *The child stage:* the builder reads `child`, cuts every layer a child look uses a second time with the shortening
   recipe (`char-child/<layer>/<animation>-<direction>`; creator layers keep their palettes) and writes the looks to
   atlas.json. core:render draws a look flagged child from those sprites. Bea, Jun and your child then show.
3. *Hats on screen:* core:render skips a layer that has no strip for the pose (the hats in pick-up, water and hoe)
   instead of drawing a placeholder box, and the wardrobe puts a worn hat last in the look. Hats for those three poses
   are design work for later (a D ticket), if missing them shows.

## D-1704 result (done)

Done by the PO daily check-ins, one or two pages a run, against `develop` (core:sim and core:ai as of 2026-12-04).
Verdicts: **matches**, **edits** (listed; the ticket builds the edited version, the Figma page is touched up later),
or **new frame**. Sprint 8 part B's tickets are written from this table once it is complete.

| Page | Verdict | Notes |
|---|---|---|
| Animals (D-203), Figma 61:2 | **edits** | See below. |
| Jobs + Skills (D-204), Figma 69:2 | **edits** | See below (checked 2026-12-05). |
| Bank (D-205), Figma 72:2 | **matches** | One engine follow-up (credit score recovery); see below (checked 2026-12-05). |
| Phone (D-202), Figma 55:2 | **edits** | See below (checked 2026-12-05). |
| Calendar (D-301), Board + Messages (D-302) | **edits** | See below (checked 2026-12-06). |
| Weather + Nights (D-206), Figma 75:2 | **edits** | Mostly built by CTL-605; weather FX and the landfall card missing. See below (checked 2026-12-05). |
| Settings (D-207), Figma 77:2 | **edits** | See below (checked 2026-12-05). |
| Desktop (D-802): pause menu, Controls | **matches** | Built as CTL-814 (checked 2026-12-05 from `design-08.md`; mouse play and hint switching batch 3). |
| Icons, Controller, House ladder, Decorate (D-801, D-803–D-805) | **edits** | See below (checked 2026-12-06). |

### Animals (D-203): edits

Matches the engine: coop 8 and pen 2 (`coopCapacity`, `penCapacity`), chick ₱120 and 7 fed days, piglet ₱1,000 at
Livestock 2 and 21 fed days, 0.2 kg / 2 kg of feed a day ("Coop needs 0.8 kg a day" for four hens), feed ₱25 with the
butcher's 15% off, the permit (₱2,500 once, ₱250 renewal each season), butchering 32 kg of pork for 30 min and 10
stamina, the live sale at half the meat's wholesale price for 5 min and 1 stamina, Feed all 15 min and 5 stamina
with Livestock XP per animal fed, "feed first, then corn", hearts (`Animal.happiness`), and swine fever blocking the
pork's sale for the affected players (`salesBlocked`).

Edits for the ticket:
1. The cooperative's corn line: "1 kg = 1 kg feed" becomes **"1 kg of corn feeds like 1.4 kg of feed"** (CTL-801).
2. **No Collect button**: the engine has no collect action; eggs reach the bag at night (each hen on a fed day). The
   coop's "Collect: 5 min" goes; the row says "Eggs come in overnight". Pinned actions in landscape: Feed all only.
3. Swine fever card: drop "a vet visit or the vaccination upgrade … sell at a premium afterwards" (none of it is in
   the engine). Keep "Keep feeding: it still grows" and the "Not until <date>" line from the event's last day.
4. Only a butcher has a coop and pen (the lease comes with the role; there is no lease action). Another role that
   buys the permit has no room, so the ticket shows the sheets for butchers only, and the cooperative's animal rows
   for others say "Butchers keep animals" until an engine ticket adds coop and pen leases (PO to decide when; not
   needed for M2).

### Jobs + Skills (D-204): edits

Matches the engine: the four side jobs and their start times (porter 05:00; construction 07:00 and 13:00; delivery
any hour 10:00–16:00; corner store 08:00 and 14:00), 4 h and 25 stamina a shift, at most 2 shifts a day, ₱280 a
shift (₱400 as foreman from Labor 4) × the wage index × 1.15 for the worker (₱322 at the base index), 10% less
stamina from Labor 2 (rounded half up: 23), the eleven skills at max level 10 with `Balance.XP_FOR_LEVEL` (350 XP for
level 3), the core skill's +25% XP, Farming 2's carrot and pumpkin seeds, Livestock 2's piglets, Business 2's 5% off
at the wholesale market.

Edits for the ticket:
1. **Pay comes tonight**, not at the end of the shift (`Player.wagesDue`, paid in the night's cash flows, debt
   first). The board's line "paid at the end" becomes "paid tonight"; the shift-done card shows "+322 tonight", and
   the night summary already carries it as salary.
2. **A shift gives 47 Labor XP** (`xpPerAction[SHIFT]`, back-solved in CTL-318), not 30: the Skills detail says
   "Side-job shift: 47 XP, +25% as your core skill".
3. **Waiting is the player's**: a shift starts only at a start time (`NotAStartTime`), so "You wait 20 min" sends
   `Wait(20)` then `WorkShift(job)`; the button shows the wait ("Wait 20 min, then work").
4. Drop "others can see you there" (multiplayer, M5) and the mini-game (the engine's `miniGameBonusPercent` stays 0
   until a mini-game ticket).
5. Trades, Tech, Public Service, Health and Cooking show "not started" with no "Next" line: nothing gives their XP
   yet.

### Bank (D-205): matches

Every number on the page is the engine's: the cooperative counter 08:00–17:00, 10 min and no stamina a visit
(`errandCost`), interest 2% of the season's lowest savings paid on its last night, a micro-loan up to ₱5,000 (₱2,500
below credit 7), one at a time, 28 nightly payments of principal × 1.05 ÷ 28 rounded up (₱188 for ₱5,000; ₱5,264 in
all), the payment after rent, a short one becomes debt and costs a credit point, the next income pays debt first and
withdrawn savings don't. The counter is the `clerk-bank` spawn at `COOP_BANK` in `cooperative.tmj`.

One engine gap, decided by the PO (2026-12-05, DECISIONS.md): **the credit score never comes back**. A loan paid off
with no payment missed raises it by 1 (up to 10). The doc's "raises interest" stays unbuilt (the limit is the only
effect) until a balance ticket wants it. The phone's Bank app (Phone · Bank frames) waits for the phone (D-202).

### Weather + Nights (D-206): edits

Five frames and the weather FX set. Already built (CTL-605, CTL-602): the night summary with storm warnings, the
01:30 toast, the "sleep after midnight" confirm, the pass-out choice, the morning card's storm line, and the wet
terrain on rainy days. The frames' pass-out numbers are old: the engine's (and CTL-605's) are Rest 70 stamina free,
Healer 90 stamina for 1% of net worth (₱100..₱1,500, Design Review M4); the screen keeps the engine's.

Not built yet (CTL-813):
1. **Weather FX on the world** (frame "HUD · typhoon day"; our art, already in the atlas since our-art v1: `FX/Rain
   light`, `FX/Rain heavy`, `FX/Wind` tileable 64 px, `FX/Splash`, `FX/Puddle`, `FX/Ripple`, `FX/Leaf`): rain light on
   rainy days, rain heavy + wind + leaves + splashes on storm days, a dark world tint on typhoon days. Outdoor maps only.
2. **A storm icon in the HUD** (WeatherIcon has Clear, Rain, Clear night only).
3. **The landfall card**: the frame says "Morning after the typhoon … what it did yesterday", but the engine's
   landfall is the morning the storm lands (`GameState.landfall`, crops hit then). So the card shows on the landfall
   morning, before the morning card: "The typhoon is here", your field (each crop still in the field: "yield −N%"),
   animals ("Hens won't lay tonight" on a typhoon or super typhoon; "Animals are unhappy" for a storm's −happiness),
   the village (typhoon: "The wholesale market has 30% fewer vegetables today"; super typhoon: "The market and the
   stalls are closed today"; storm: "Fewer shoppers today").
4. **The warning's advice**: the night summary's warning adds the frame's advice, "Harvest ripe crops, or pick early
   (half grown or more) for 60% of the yield."

One engine gap, decided by the PO (2026-12-05, DECISIONS.md and the design doc's storm table): **a super typhoon
also stops outdoor animals for a day**, as a typhoon does (the engine let hens lay through a super typhoon).


### Settings (D-207): edits

Display, Sound, Saves, the desktop panel and the two HUD variants (left-handed, high contrast). The engine has no
audio, no cloud saves and no haptics yet.

Edits for the tickets (CTL-815 to CTL-818):
1. **Sound** is not shown until audio exists (D-1703); **Cloud backup** (Play Games, iCloud) waits for Nhick (store
   accounts and a device); **Vibration** is left out until something vibrates (DECISIONS 2026-12-05).
2. **Add the world's cave danger** (Real / Mild / Off, `MiningTunables.danger`, offline default Mild): a third tab,
   **World**, shown only from a running game; the engine gets `SetCaveDanger` (refused while anyone is in the cave).
3. "Large" text follows D1's whole-scale rule (3 dp per art px); following the phone's font size at first is left to
   the device pass. Export / import use `SaveStore.exportSlot` / `importSlot` (CTL-502).
4. Desktop: Settings opens as the right side panel (220 art px); the key list is CTL-814's Controls list.

### Phone (D-202): edits

Home (six apps: Village Daily, Market board, Bank, Map, Messages, Village Guide), Village Daily and Map.

Matches the engine: the forecast (`GameState.forecast`, rain or clear), storm warnings (`stormWarnings`, announced
before landfall), event news (`NightSummary.news`), festival days from the calendar, the wholesale market's middle
prices, the map's places.

Edits for the tickets (CTL-819, CTL-820):
1. **"vs yesterday" needs yesterday's prices**: the engine keeps none; add them at night (save version 13).
2. **No player news and no outlook** yet ("Rosa opens a halo-halo stall", "Record harvest", "Tomorrow's prices:
   Business 4"): the engine has neither; the paper shows event news and festivals only.
3. **Messages, Market board, Bank and Village Guide** wait: no NPC messages in the engine; the board and bank apps
   follow D-302's check and the counters already built; the tiles show muted with "Coming soon".
4. The Map: no pinch zoom yet; hours from the engine's opening hours, walk minutes from the path.

### Calendar (D-301): edits

The grid, markers (`Mark/*`, our art in the atlas), day detail and landscape layout match what a calendar needs.
Against the engine:
1. **Festivals**: the engine booms on days 14 and 28 of every season (`Tunables.festivalDays`); the doc names two
   festivals a season on other days, never on a payday. The engine takes the doc's table (CTL-821).
2. **Paydays** (15, 28, stall demand ×1.3 in the doc) aren't built: CTL-821 adds them.
3. **No birthdays, no school**: no villagers' birthdays or school in the engine; those markers wait.
4. Added from the engine: land tax on the season's last night, and the player's own deadlines (board orders,
   contracts, the loan's last payment).

### Board + Messages (D-302): edits

1. The board's engine is complete (`PostOrder`, `FillOrder`, `CancelOrder`, the 3% fee, the 50–200% price band of
   CTL-410, goods and money held by the board) but **nothing is on screen**: CTL-823 and CTL-824 build it at the
   Village Hall, where the doc puts it until the town has internet. The frame's "allowed 12 to 48" is the engine's band.
2. The Prices tab's 7-day chart needs a price history: CTL-825 extends CTL-819's yesterday's middles to 7 days. The
   phone app is read-only (no internet yet).
3. **Supply contracts** (CTL-511/513) have no frame and no screen: CTL-826 adds a Contracts tab, planned from the doc.
4. **Messages** waits: the engine has no NPC threads, quick replies or hearts from them.

### Icons, Controller, House ladder, Decorate (D-801, D-803–D-805): edits

- **D-801 icons**: in the atlas since our-art v3 and used by the context button: matches.
- **D-803 controller**: needs gamepad input, which Compose Multiplatform doesn't give on desktop without a library (a
  new version pin, held for Nhick); waits. Keyboard rebinding waits with it (one Controls screen).
- **D-804 house ladder**: upgrade 1 is built; upgrade 2 isn't in the engine (CTL-828: ₱80,000, +10 max stamina,
  `house-3`). The mansion stays "Later".
- **D-805 decorate**: the engine has no furniture (owned pieces, placements, the reach rule); batch 4 builds the
  engine first, then the Decorate screen and the Hardware Store's Furniture tab (prices from D-805, in Tunables).

## D-1703 result (done, 2026-12-07 by the PO check-in)

- **The cue list:** [`docs/design/audio/cues.json`](../design/audio/cues.json), 82 cues: 20 music (title; each season
  by day and evening; storm days; home and shop interiors; the plaza's market and festivals, the Christmas Festival
  its own; cave, quarry, fishing; the night summary; the wedding for M3), 7 stingers (level-up, goal met, house
  built, new season, storm warning, rare catch, pass-out), 9 ambience loops (village day and night, rain, typhoon,
  river, sea, market crowd, cave, eatery) and 46 sound effects (UI, steps, tools, farm, animals, fishing, mining,
  forge, coins, stall and haggles, shifts, eating, bed and morning, thunder, Decorate, the board). Each cue has its
  Settings group (Music, Sound effects, Ambience: D-207), loop or one-shot, priority (1–3), variants, fades, ducking
  and what happens indoors (muffle or mute, D-504).
- **The mix sheet** is the file's `mix` block: music −18 LUFS, ambience −24 LUFS, sfx peaks −6 dBFS (UI −12);
  2 s music crossfades; indoors a 800 Hz low-pass and −10 dB over 300 ms; stingers duck music 8 dB; at most 8 sfx at
  once by priority; pitch ±5% on variants (UI randomness, never the engine's `SeededRandom`); OGG Vorbis 44.1 kHz.
- **Packs:** none on Drive, so [`docs/design/audio/SHOPPING.md`](../design/audio/SHOPPING.md) lists what to buy, by
  cue group, with the licence terms needed. Waiting on Nhick.
- **Follow-up tickets** (not queued until packs exist or the PO plans M2's last round):
  - Audio engine: `core:audio` (expect/actual players: Android SoundPool + MediaPlayer, iOS AVAudioEngine, desktop
    javax.sound / a small OGG decoder), reads `cues.json`, the mix rules, silent when a file is missing.
  - The Sound settings tab (D-207: Music, Sound effects, Ambience, Play in background, Mute all), stored in
    `DeviceSettings`.
  - Hooking the cues to the world screen's moments (one ticket per area: world and weather, farm and stall,
    fishing and mining, UI).
