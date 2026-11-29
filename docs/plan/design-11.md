# Design sprint D11: fishing and mining

Fishing and mining are decided in the design doc (Activities → Fishing, and Mining in v1; copied in
[fishing-mining.md](fishing-mining.md)). Sprint 7 builds them in the engine; these pages are what CTL-705 (fishing on
screen) and sprint 8 (mining on screen) build from. Same loop as D10: one Figma page per ticket in
[Cute Town Life](https://www.figma.com/design/ZFzvCc8FGXAENkQCSLPba2), notes under "D-110x result", one PR per ticket
into `develop`. Pack art first (Cozy Fishing, Cozy Farm and Town); our own art only where the packs have none.

| Id | Deliverable | Status |
|---|---|---|
| D-1101 | Fishing: the pond and river spots on the map and their targeting, the cast and the timing bar (with Auto and Relaxed, like D-902's mini-games), the bite and the catch card (fish, kg, quality, XP, "new fish" for the collection), bait, crab traps (set and collect), the small bangka on the river, the fish in the bag and on the stall, the deep-sea trip card | done (PR #114, [Figma](https://www.figma.com/design/ZFzvCc8FGXAENkQCSLPba2), page "Fishing (D-1101)") |
| D-1102 | The quarry: the Quarry road project and the trip (jeep or walk), the open quarry's rock nodes, swinging, the carry limit and the mine cart to storage, the quarry pass | in review ([Figma](https://www.figma.com/design/ZFzvCc8FGXAENkQCSLPba2), page "Quarry (D-1102)") |
| D-1103 | The cave: a floor (rocks, the ladder, the elevator every 5 floors), the cave-in warning (dust, creak, the Step back / Shore up / Keep swinging prompt with the clock waiting), being injured and carried out, the hard hat and lamp, danger Real / Mild / Off in the host and world settings | todo |
| D-1104 | Using what you mine: the blacksmith (smelting overnight, upgrading tools with bars), selling to the Hardware Store, the junkshop and the Village Fund (with the plaque for donations), the jeweler (rings and bands, gems at +50% until floors 21–40) | todo |

**Order:** D-1101 first (sprint 7's CTL-705 waits on it), then D-1102 to D-1104 for sprint 8.

## D-1101 result (done)

Figma page **Fishing (D-1101)** (one section): the art (pack-art previews: the pond and dock from the village map, seven
fish, the tier 2 rod and the fish shadow; our own `our-art-v8`: the small bangka, the crab trap, the bait tin and the
bite mark), then nine phone frames (2x): facing the water, a bite and the timing bar, the catch card, a closed spot,
setting crab traps, collecting them, the small bangka, the deep-sea trip, and fish in the bag and on the stall. Numbers
are fishing-mining.md's (F1); all of them are Tunables.

- **Spots on the map** (D-303's places: the Fishing dock at the pond, the River): standing at the water's edge and
  facing it, the D-603 target shows the water tile in front and the context button says **Fish** with the rod icon.
  Fish shadows drift in the water (the pack's animated shadow), so it reads as a place to fish. The pond is open from
  day 1; the coast and pier stay off the map until the fishing pier project is built.
- **The cast:** tapping Fish casts (20 min, 8 stamina; the clock moves when the cast is done, like any action). The
  bobber floats; on a bite the `Mark/Bite` "!" pops over it and the **timing panel** slides in under the clock: "Bite!",
  the D-902 `Timing bar` (one pass, the marker sliding; the gold zone in the middle) and **Auto**. The context button
  becomes **Reel in** (tap it or anywhere to stop the marker).
  - A tap in the gold zone is a perfect catch (score ≥ 90): silver or gold by Fishing level, +5 XP. The good zone is a
    normal catch. A miss still lands the fish at normal quality (no fish lost: cozy).
  - **Auto** (and Settings → Fishing: Auto, for players who never want the bar) catches at normal quality only.
  - **Relaxed** (the D-902 setting) doubles the zones here too.
  - No bite (the rod's bite chance, +15 points with bait): a toast "Nothing bit. +1 XP".
- **The catch card** (a small card over the dimmed world, never a full screen): "Perfect catch!" when it was, the fish
  at 2x, its name and quality star, kg and quality in words, Fishing XP and the bag count, **New in your book** the
  first time (D-1201), and **Cast again**. Tapping anywhere closes it. With a full bag the fish waits on the dock (or in
  the boat) until there is room.
- **Closed spots** (the D-603 disabled button and a Warning toast with the reason): the river outside 05:00–19:00 or
  below Fishing 2, the coast without the pier, squid before Fishing 4 or outside 18:00–02:00, too tired.
- **Crab traps** (Fishing 5): at the river bank the context button says **Traps**. The sheet shows up to 4 traps (Set,
  Ready, or a locked slot to buy at ₱400 from the cooperative), bait (one tin each, ₱5), **Set trap**. A set trap floats
  on the water until morning. Next morning **Collect** shows a card with the crabs (40% each, 0.3–0.6 kg) and the XP;
  the traps are then empty, ready to set again.
- **The small bangka** (the Fisher's start, and the river from Fishing 2): at the bank, **Board** / **Leave**; on the
  water the joystick paddles and Fish works from the boat. Drawn as our art (`Prop/Bangka`, an outrigger seen from
  above); no pack has a boat.
- **The deep-sea trip** (Fishing 8, the boatman at the pier): a sheet with the fare (₱300), the time (2 hours), the
  hours (05:00–14:00), today's weather (no trips in a storm), what you can catch (tuna 1–4 kg; the giant grouper shows as
  "???" until Fishing 9) and **Go ₱300**. Out there casts work the same way.
- **Fish as goods:** fish sit in the bag like produce (the Item slot with quality), with a **freshness** line (2 days, 4
  with an ice box; amber on the last day). They list on the D-105 stall sheet, the D-302 board and the wholesale sheet
  like any good, and buyers take them after the staples. Spoiled fish show in the night summary like produce.
- **Art:** pack-art previews are private Figma components (never exported): `Map/Pond and dock`, `Fish/Tilapia`,
  `Fish/Milkfish`, `Fish/Round scad`, `Fish/Squid`, `Fish/Crab`, `Fish/Tuna`, `Fish/Giant grouper`, `Icon/Rod tier 2`,
  `Fx/Fish shadow` (Cozy Fishing: `fish_all.png` cells by the pack's `fish list.txt`, `inv_items.png` rods,
  `fish_shadow_transparent.png`). The pack has no milkfish, round scad or grouper, so the nearest look-alikes stand in
  (bonefish, mackerel, black drum); the atlas maps them in `sprites.json` when CTL-705 adds fishing.
  `our-art-v8.json` = v7 plus a row at y 184: `Prop/Bangka` (32 x 16), `Icon/Crab trap`, `Icon/Bait` (16 x 16),
  `Mark/Bite` (8 x 12), drawn by `docs/design/tools/gen_fishing.py`; the PNG is on Drive in `Our art (icons, FX)`.
- **For CTL-705:**
  - The cast sends `Cast(spot, timing)` with AUTO or the bar's 0..100 score; the screen only plays the bar, the engine
    rolls the catch.
  - The bite moment is presentation: the engine decides bite or no bite when the cast resolves. The screen plays the
    wait, the "!" and the bar, then shows the result.
  - A closed spot's reason comes from the engine's refusal, never from the UI.
- **Placeholders:** the boatman is the example character until the cast has him; the stand-in fish sprites above.

## D-1102 result (in review)

Figma page **Quarry (D-1102)** (one section): the art (pack-art previews: a dirt tile and two rock nodes from Cozy
Farm's tiles, stone, gravel and clay from Cozy Nature's rocks, and the open quarry built from them; our own
`our-art-v9`: the mine cart and the quarry pass), then seven phone frames (2x): the Quarry road project, going to the
quarry, the quarry pass, the open quarry, a swing, the carry limit and the mine cart, and quarry storage. Numbers are
fishing-mining.md's (F2) and the design doc's Transport table; all of them are Tunables.

- **Quarry road** (the town project that unlocks mining, design doc): the project sheet at the Village Hall (and in the
  Village Daily's project bar): what it opens (the quarry, a jeep and tricycle stop, mining), the Village Fund's
  progress toward the target (the sim sets the target; the frame shows a medium project's first guess), **Donate**.
  Until it is built the quarry isn't on the Map app and the stop isn't there.
- **Going there:** at the stop by the plaza (context **Travel**): **Jeep or tricycle** ₱25 and 40 min, or **Walk**,
  free and 60 min, each way. The trip plays as a short ride scene and moves the clock (design doc, Transport; the ride scene is drawn with transport).
- **The quarry pass** (₱1,000, at the Village Hall, yours for good): a sheet with the pass, the price and the line
  that mining is a side income ("it fits a Worker or a Farmer"). Without it, the rocks show the D-603 disabled button
  and the reason ("You need a quarry pass").
- **The open quarry:** a dusty yard under a rock face, with **10 rock nodes a day** for you (each player has their
  own on a server, design doc), back each morning. Facing a rock, the D-603 target outlines it and the context button
  says **Break** with the pickaxe. Two HUD chips while you are here: **Rocks today 7 of 10** and **Carry 12 / 20 kg**.
  The mine cart stands by the exit.
- **A swing** (5 min, 8 stamina): the D-602 stone chips, then the floating text (D-601) "+4 kg stone" with its icon
  and "Mining +3 XP". A rock gives 3–6 kg of stone, gravel or clay in one swing and is gone until tomorrow.
- **The carry limit:** you carry **20 kg** on foot (30 with a backpack; design doc, Transport). When a swing would go
  over, a Warning toast says "Bag full: 20 of 20 kg" and the find goes to the mine cart instead (nothing is lost). At
  the cart (context **Load cart**) a sheet lists what you have (stone, gravel, clay) and **Send all** or **Keep**;
  sent goods go to quarry storage.
- **Quarry storage** (context **Storage** at the cart): what the cart brought (it keeps; nothing spoils), **Take**
  what you can carry, or **Deliver** to your house for ₱20 per 50 kg started (the frame: 78 kg for ₱40), arriving the
  next morning. A kariton or a vehicle carries more (design doc, Transport; their screens come with transport).
- **Art:** pack-art previews are private Figma components (never exported): `Map/Dirt tile`, `Map/Rock node A/B`
  (Cozy Farm `tiles.png`, the grey rocks at 144,450 and 176,450 and the dirt at 96,96), `Mined/Stone`, `Mined/Gravel`,
  `Mined/Clay` (Cozy Nature's ROCKS row: chalk, pumice, mudstone stand in), and `Map/Quarry` assembled from them.
  `our-art-v9.json` = v8 plus a row at y 200: `Prop/Mine cart` (24 x 16) and `Icon/Quarry pass` (16 x 16), drawn by
  `docs/design/tools/gen_mining.py`; the PNG is on Drive in `Our art (icons, FX)`.
- **For sprint 8:** a swing sends one action per rock; the engine rolls the kg and the good and returns what went to
  the bag and what went to the cart. The carry limit and the per-day node count are engine state, so the chips read
  them, never count on the screen.
- **Placeholders:** the quarry is an assembled mock (a Tiled map comes with the quarry ticket); the project bar is drawn
  here as a sheet; the ride scene comes with transport.
