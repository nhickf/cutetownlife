# Design sprint D11: fishing and mining

Fishing and mining are decided in the design doc (Activities → Fishing, and Mining in v1; copied in
[fishing-mining.md](fishing-mining.md)). Sprint 7 builds them in the engine; these pages are what CTL-705 (fishing on
screen) and sprint 8 (mining on screen) build from. Same loop as D10: one Figma page per ticket in
[Cute Town Life](https://www.figma.com/design/ZFzvCc8FGXAENkQCSLPba2), notes under "D-110x result", one PR per ticket
into `develop`. Pack art first (Cozy Fishing, Cozy Farm and Town); our own art only where the packs have none.

| Id | Deliverable | Status |
|---|---|---|
| D-1101 | Fishing: the pond and river spots on the map and their targeting, the cast and the timing bar (with Auto and Relaxed, like D-902's mini-games), the bite and the catch card (fish, kg, quality, XP, "new fish" for the collection), bait, crab traps (set and collect), the small bangka on the river, the fish in the bag and on the stall, the deep-sea trip card | done (PR #114, [Figma](https://www.figma.com/design/ZFzvCc8FGXAENkQCSLPba2), page "Fishing (D-1101)") |
| D-1102 | The quarry: the Quarry road project and the trip (jeep or walk), the open quarry's rock nodes, swinging, the carry limit and the mine cart to storage, the quarry pass | done ([Figma](https://www.figma.com/design/ZFzvCc8FGXAENkQCSLPba2), page "Quarry (D-1102)"; PR #117) |
| D-1103 | The cave: a floor (rocks, the ladder, the elevator every 5 floors), the cave-in warning (dust, creak, the Step back / Shore up / Keep swinging prompt with the clock waiting), being injured and carried out, the hard hat and lamp, danger Real / Mild / Off in the host and world settings | done ([Figma](https://www.figma.com/design/ZFzvCc8FGXAENkQCSLPba2), page "Cave (D-1103)"; PR #118) |
| D-1104 | Using what you mine: the blacksmith (smelting overnight, upgrading tools with bars), selling to the Hardware Store, the junkshop and the Village Fund (with the plaque for donations), the jeweler (rings and bands, gems at +50% until floors 21–40) | in review ([Figma](https://www.figma.com/design/ZFzvCc8FGXAENkQCSLPba2), page "Using ore (D-1104)") |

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

## D-1102 result (done)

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

## D-1103 result (done)

Figma page **Cave (D-1103)** (one section): the art (pack-art previews: coal, copper ore, iron ore, silver ore,
quartz and amethyst from Cozy Nature, and a cave floor mock; our own `our-art-v10`), then nine phone frames (2x).
Rules are fishing-mining.md's (F2, M12, M13) and the design doc's Mining section; every number is a Tunable.

- **The cave mouth** (at the quarry, under the rock face; context **Enter**): a sheet **The cave**: floors 1–20,
  what you wear (hard hat, lamp, support beams held), **Start at** chips (Floor 1 and every elevator floor you have
  saved), the world's danger in words ("Danger: Mild (warnings, no injuries)") and "Closed on typhoon days". **Go down**.
  The quarry pass covers the cave too; on typhoon and super typhoon days Enter is the D-603 disabled button with the reason.
- **A floor:** dark earth between rock walls, 8–12 rocks (rolled by the engine from the day's seed and the player, so
  the same player gets the same floor that day). The lamp throws a warm circle of light around you; the rest of the
  floor fades to dark at the edges. Rocks with ore show the `Mark/Ore glint` sparkle. The HUD chip says **Floor 7 · 9
  rocks left** with the floor band's ore icon, and the carry chip stays from D-1102. Facing a rock: **Break** with the
  pickaxe (5 min, 8 stamina, +1 stamina per swing per 10 floors).
- **A find and the ladder:** a rock gives its floor band's finds (M13: floors 1–10 stone, coal, copper ore; 11–14 iron
  ore, quartz; 15–20 iron ore, silver ore, amethyst) as the D-601 floating text ("+1 copper ore", "Mining +4 XP"). Any
  rock can hide the ladder (15%): the broken rock leaves `Prop/Ladder down`, a Positive toast "A ladder! Floor 8 is
  below." and the context button **Down**. No ladder after the last rock means the floor is done; ride up or walk back.
- **The elevator** (floors 5, 10, 15, 20; saved per player): `Prop/Elevator` stands on those floors (context **Ride**).
  Its sheet has **Go to** chips: Quarry and every saved floor; floors not reached yet are dimmed ("Floor 15 opens when
  you reach it"). The ride is free.
- **The cave-in warning** (M12; never without it): on the swing that rolls a cave-in, dust falls (`FX/Dust`, three
  puffs over you), the screen shakes a little and the creak plays, with the caption **[The rock creaks]** (design doc,
  Accessibility). The clock stops and a chip under it says **Clock waits**. The prompt card (over the dimmed world,
  the floor still visible above it): "The rock creaks. Dust is falling. A cave-in may come on your next swing." and
  three full-width buttons: **Step back**, **Shore up (2 beams)** (disabled with "No support beams" when you have
  none), **Keep swinging**. Under Real the card adds "keep swinging and you could be hurt".
  - **Step back:** you leave the spot, the warning ends and the rock stays (break it later; the next swing rolls
    afresh). **Shore up:** a beam goes up over the rock (`Icon/Support beam` drawn in the world), a Positive toast
    "Shored up. Floor 7 is safe today." and the floor chip says **safe today** (design doc: a beam makes a floor safe
    for the day). **Keep swinging:** under Real the next swing can bring the cave-in; under Mild nothing happens and
    the rock breaks as usual.
  - **The lamp** shows the same warning one swing earlier (the dust starts on the swing before), so a lamp-wearer gets
    an extra safe swing to choose.
- **Hurt in a cave-in** (Real only, after Keep swinging): a fade to black, then you wake at the cave mouth with **20
  stamina**. A card "Hurt in a cave-in": "You were carried out to the quarry with 20 stamina. You dropped some ore.",
  the list of what was dropped (up to 30% of this trip's ore, rounded down per item, never tools or other items) and
  the treatment, two full-width buttons: **Health Worker ₱75** (pre-selected when you can pay) and **Rest a day**
  (tomorrow you wake at half stamina). The day goes on after the card; mining insurance (design doc) shows as a line
  "Insurance paid back ₱…" when it lands.
- **Mining gear** (Hardware Store counter, D-401/D-502): **Hard hat** (cave-ins half as likely) and **Lamp** (the
  warning one swing earlier), each bought once and worn on every trip; **Support beam** shows "Blacksmith": beams are
  crafted (Mining 3: 2 lumber and an iron bar) or made by Ramon to order (D-1104). Owned gear shows **Owned** instead of a price.
- **Mining danger** (Settings → World, host only, D-403's segmented control): **Real / Mild / Off** with the line "Real:
  a cave-in can hurt you (carried out, some ore lost). Mild: warnings, nobody gets hurt. Off: no cave-ins." and "Only
  the host can change this; it applies from the next swing. A new offline world starts on Mild." The host setup's
  **World rules → Edit** (D-1001) opens this tab, so a server sets it before it starts. Off removes the warning too
  (no dust, no prompt).
- **Art:** pack-art previews are private Figma components (never exported): `Mined/Coal`, `Mined/Copper ore`,
  `Mined/Iron ore`, `Mined/Silver ore`, `Mined/Quartz`, `Mined/Amethyst` (Cozy Nature, same rows as D-1102's stone)
  and `Map/Cave floor`, assembled from our cave tiles and D-1102's rocks. `our-art-v10.json` = v9 plus a row at y 216:
  `Tile/Cave floor`, `Tile/Cave wall`, `Prop/Ladder down` (16 x 16), `Prop/Elevator` (16 x 24), `Mark/Ore glint`
  (8 x 8), `FX/Dust`, `Icon/Hard hat`, `Icon/Lamp`, `Icon/Support beam` (16 x 16), drawn by
  `docs/design/tools/gen_cave.py`; the PNG is on Drive in `Our art (icons, FX)`. No pack has cave tiles, so the floor
  and wall are ours.
- **For sprint 8 (CTL-703/704):** the warning is engine state on the player; while it is pending the UI sends only
  `StepBack`, `ShoreUp` or `KeepSwinging` and shows nothing else (the clock is the engine's, so it really waits). The
  card's danger line, the dropped list and the treatment price come from the engine's outcome, never computed on screen.
- **Numbers this ticket had to pick (PO, change freely; CTL-704 back-solves prices):** hard hat ₱600 and lamp ₱900
  (the frames' placeholders); the Health Worker fee uses the pass-out healer's rule (Design Review M4, CTL-507: 1% of net
  worth, ₱100 to ₱1,500; the frame's ₱75 is from before M4), since the doc only says "a fee"; "Step back" ends the warning and leaves the rock (the doc says "leave
  the spot"); "Rest a day" means waking at half stamina tomorrow; the quarry pass also opens the cave.
- **Placeholders:** the cave floor is an assembled mock (floors are generated, so there is no Tiled map per floor; the
  floor builder comes with CTL-703's screen ticket); the Hardware Store room behind the gear sheet is the D-502 tint;
  the HUD's stamina bar isn't lowered to 20 in the injured frame.

## D-1104 result (in review)

Figma page **Using ore (D-1104)** (one section): the art (pack-art previews: jade and ruby from Cozy Nature; our own
`our-art-v11`), then ten phone frames (2x). Rules are fishing-mining.md's (F2), the design doc's Mining section, item
catalog and Family section; every number is a Tunable. The shops' sheets use the D-401 tabbed sheet; the room behind
each is the placeholder tint until its map ticket.

- **The blacksmith** (Ramon, the design doc's cast; his shop's place on the map comes with its map ticket). Three tabs:
  - **Smelt:** "Ramon smelts overnight: 4 ore and 1 coal make a bar. ₱30 a bar." A list of what you carry that can be
    smelted: each ore with how many bars it makes ("Copper ore 9 → 2 bars", "Silver ore 2 (need 4)" with a dash), and
    coal needed against coal held. "Ready tomorrow from 06:00. Leftover ore stays in your bag." **Smelt · ₱90**
    (disabled with the reason when coal or money is short). The night's overnight-jobs step (design doc, the night
    order) finishes it.
  - **Ready next morning:** the Smelt tab shows "Your bars are ready." with the bars, "Mining +6 XP for smelting" and
    **Collect**; uncollected bars wait at the shop (they never spoil).
  - **Upgrade:** tier 3 is Ramon's (tier 2 stays at the Hardware Store, D-401): the tool chips (pickaxe, hoe, watering
    can, rod), the upgrade's price and bars (the doc's steel row: ₱5,000 and 5 steel bars, Skill 6, −40% stamina and
    better quality), what you hold against what it needs, and "Ramon keeps the tool for a day" (design doc).
    **Upgrade** is disabled until the bars, the money and the skill are all there.
  - **Make:** orders collected the next day: **Steel bar** (an iron bar and coal), **Support beam** (2 lumber and an
    iron bar) and **Ring to order** (a bar and a gem, design doc: "bring the bar and the gem and pay a fee"), each with
    Ramon's fee.
- **Selling** (wholesale-formula prices, design doc: the price falls as more comes in that day and recovers overnight;
  the sheet shows today's bid):
  - **Hardware Store → Sell** (a fourth tab on D-401's sheet, Teddy): stone, gravel and bars, each with kg or count and
    today's price, **All / Choose** and **Sell · ₱…**.
  - **Junkshop** (Joel, the design doc's cast; he runs it beside the tricycle line): low ore and coal. A line points
    silver ore, gems and gold to the city traders (with the jeep route) and bars to the Hardware Store.
- **The Village Fund** (Village Hall; tabs **Sell** and **Donate**):
  - **Sell:** stone ₱5/kg and gravel ₱4/kg, fixed, paid out of the fund (a transfer, not new money), with **In the fund
    now ₱…**. When the fund can't pay, the sheet says so and buys nothing (CTL-703).
  - **Donate:** the current project's progress in money and materials ("Seawall: ₱38,200 of ₱60,000, stone 410 of 800
    kg"), what you give (stone, gravel, money), "Gifts aren't paid back. Your name goes on the seawall's plaque, and
    people think better of you" (reputation, design doc) and **Donate**.
- **The donor plaque:** every finished project gets `Prop/Plaque` by its entrance (context **Read**). Its sheet: the
  project, when it was built, and every donor with what they gave, biggest gift first (players by name, AI neighbors
  by role, the Village Fund last). The Hall of Fame stays D-1202's.
- **The jeweler** (the traveling jeweler at festivals, D-904, and the City jeweler; tabs **Rings** and **Gems**): made
  pieces at +50% while gold, jade and ruby lie below floor 20: copper ring ₱600, engagement ring (simple) ₱4,500,
  wedding bands (pair) ₱7,500, gold bar ₱3,300, ruby ₱1,350 (the doc's base × 1.5). "Or bring a bar and a gem to Ramon
  (Make tab) and pay only his fee. Wedding bands need 2 gold bars." **Buy**.
- **Art:** pack-art previews are private Figma components (never exported): `Mined/Jade` and `Mined/Ruby` (Cozy
  Nature, the gem row at 48,160 and 144,160). `our-art-v11.json` = v10 plus a row at y 240 (16 x 16 each):
  `Item/Copper bar`, `Item/Iron bar`, `Item/Steel bar`, `Item/Silver bar`, `Item/Gold bar`, `Item/Copper ring`,
  `Item/Engagement ring`, `Item/Wedding bands`, `Prop/Plaque`, `Icon/Anvil`, drawn by
  `docs/design/tools/gen_smelt.py`; the PNG is on Drive in `Our art (icons, FX)`. No pack has bars or rings.
- **For sprint 8 (CTL-703):** every price on these sheets is the engine's quote at the moment the sheet opens
  (`SellToHardware`, `SellToJunkshop`, `SellToFund`, smelting); the sheet never computes one. Smelting and orders are
  overnight jobs keyed to the player; the Ready state reads them.
- **Numbers this ticket had to pick (PO, change freely):** Ramon's fees for a steel bar (₱40), a support beam (₱60) and
  a ring to order (₱300); the tier 3 upgrade uses the doc's steel row as written (₱5,000 and 5 steel bars); bars
  uncollected wait at the shop; coal sells at the junkshop.
- **Placeholders:** the blacksmith's, the junkshop's and the jeweler's rooms (the tint); the seawall as the current
  project (the doc names the seawall among stone's uses); the sample prices are today's bids for a quiet day.
