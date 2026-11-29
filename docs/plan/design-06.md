# Design sprint D6: in-world feedback

Every action in the offline slice (sprints 5–7) changes something the player should see at once: an item in the bag,
XP, money, stamina, a tile that is now wet or tilled. The sheets and the HUD are designed (D1–D5); the moment in
the world between pressing the button and the result is not. D6 designs it, with the same loop: one Figma page per
ticket, notes here under "D-60x result", one PR per ticket into `develop`. Backdrops that show pack art are drawn
as private colour-rect components in Figma (they are never exported or published).

| Id | Deliverable | Status |
|---|---|---|
| D-601 | Floating feedback: item, XP, money and stamina-cost text over the world, how several merge and stack, the level-up moment | done (PR #78, [Figma](https://www.figma.com/design/ZFzvCc8FGXAENkQCSLPba2), page "Feedback (D-601)") |
| D-602 | Tool and farm effects: till, water, plant, harvest, feed and collect, drawn as small effect strips in our own art (like the weather effects, D-206), timed to the Cozy People tool animations | done (PR #81, [Figma](https://www.figma.com/design/ZFzvCc8FGXAENkQCSLPba2), page "Effects (D-602)") |
| D-603 | Targeting and the context button: which tile or object is in reach, its highlight, the button's icon and label for every action, and why it is disabled (no stamina, closed, needs a tool, bag full) | done (PR #79, [Figma](https://www.figma.com/design/ZFzvCc8FGXAENkQCSLPba2), page "Targeting (D-603)") |
| D-604 | Day edges: falling asleep into the night summary, the morning wake-up card (date, weather, today's events), the first day of a season | in review ([Figma](https://www.figma.com/design/ZFzvCc8FGXAENkQCSLPba2), page "Day edges (D-604)") |

**Order:** D-601 first (every action uses it), then D-603 (the button that starts every action), D-602, D-604.
The pass-out screen, late-sleep notice and storm warnings are already designed (D-206).

## D-601 result (done)

Figma page **Feedback (D-601)**: a `Float` component set and four frames over a farm backdrop
(`Map/Farm field (preview, pack art)`, private).

- **Float** (component set, `Kind` = Item, XP, Money, Cost; a `Text` property): world-space text in the Body font
  with a 1 art px dark outline (`#2B221C`) so it reads on grass, dirt or crops. Item: cream with the item's icon
  ("+1 Cabbage"). XP: green with the star ("+4 Farming XP"). Money: gold with the coin ("+₱630"). Cost: red
  ("−3"). The sign and the label always say what it is, so colour is never the only signal.
- **Where:** items and XP rise from just above the player's head (centred on the player, not the tile, so they
  never hide the next plot). Money rises from under the wallet in the HUD, and the wallet's number changes at the
  same moment. A stamina cost shows under the stamina bar while the bar drops.
- **Motion:** each float rises 12 art px over 0.8 s and fades over the last 0.3 s. A new float pushes older ones
  up by one line (14 px) and they fade faster; at most 3 show at once. The same kind within 0.5 s merges into one
  ("+1 Cabbage", "+1 Cabbage" → "+2 Cabbage"), so harvesting a row doesn't fill the screen.
- **Level up:** "Farming 2!" in the Title font, gold with the outline, over the player with four stars, for 1.5 s,
  and a Positive toast that names the unlock ("Farming 2: fertilizer unlocked", the doc's skill unlocks). The shift
  screen's level-up (D-204) stays as it is; this is for levels gained in the world.
- **Settings:** floats follow Text and buttons (Normal / Large, D-207) like the rest of the UI. A "Reduce motion"
  option (later, Settings → Display) shows them in place without rising.
- **Placeholders:** the timings (0.8 s, 0.3 s, 0.5 s merge, 1.5 s level-up) and the colours of the four kinds,
  until a device test.

## D-603 result (done)

Figma page **Targeting (D-603)**: a `Cursor` component set and four frames (private plot-row backdrops with the
Cozy People farmer facing right).

- **Reach:** the one tile in front of the player's feet, in the direction they face, and any object whose
  footprint touches that tile (a counter, a bed, a door, an animal, a person). Touch: tapping a tile next to the
  player turns them to face it and acts, the same as the button. Desktop: E, or a click on an adjacent tile.
  Gamepad: A.
- **Cursor:** an 18 x 18 corner bracket, one art px outside the target tile (or around an object's footprint),
  cream when the action can happen, red when it can't, with a gentle 1 px pulse. Hidden when nothing is in reach.
- **What the button does, first match wins:**

  | In reach | Label | Icon |
  |---|---|---|
  | a person | Talk | speech bubble (Cozy People emoticons) |
  | a door | Enter | door (to draw, our art) |
  | a counter | Shop | `Icon/Coin` |
  | your bed | Sleep | moon (to draw) |
  | a storage chest | Open | `Icon/Bag` |
  | your stall | Stall | `Icon/Board` |
  | a ripe crop | Harvest | the crop's icon |
  | an animal | Feed, or Collect when it has a product | feed bag, egg |
  | an empty plot, seeds held | Plant | the seed packet |
  | the held tool's tile | Till (hoe), Water (can), Chop (axe), Break (pickaxe), Fish (rod) | the tool |

  So a ripe tomato is **Harvest** whatever you hold (D-103), and the held tool only decides when nothing else is
  in reach. The animal pen and plot sheets (D-104, D-203) still open from Feed / Plant when there is a choice.
- **Disabled, with the reason as the label** (tap the button for a Warning toast with the numbers):
  **Too tired** ("watering needs 2, you have 1"), **Bag full** ("sell or store something first"), **Closed**
  (with the hours), **Not ripe** ("ripe in 3 days"), **Watered** (already today), **No seeds**, **Needs a permit**.
  The cursor turns red. With nothing in reach the button shows the held tool, Disabled, with no label.
- **Placeholders:** the door and moon icons (our own art, D-206 style), the pulse timing.

## D-602 result (done)

Figma page **Effects (D-602)**: the effect components (our art, 1x, same names as in the atlas) with a 6x strip,
and three world frames: till, water, harvest.

| Effect | Frames | Plays on | Starts at |
|---|---|---|---|
| `FX/Dust` (soil puff) | 4 x 16 x 8, 100 ms | Till | HOE frame 3, when the blade hits; the tile turns tilled at the same frame |
| `FX/Splash` (v1) + wet soil | 4 x 8 x 8, 80 ms | Water | WATER frame 2; the tile turns wet (`wet_terrain.py`) when the splash ends |
| `FX/Seed` (seed drops, soil closes) | 3 x 8 x 8, 120 ms | Plant | PICK UP frame 2 |
| `FX/Pop` (leaf bits and a glint) | 4 x 16 x 16, 90 ms | Harvest | PICK UP frame 3; the crop sprite goes and the item float (D-601) rises |
| `FX/Grain` (grain scattered) | 3 x 16 x 8, 120 ms | Feed | PICK UP frame 2, at the trough |
| `FX/Sparkle` (four-point twinkle) | 4 x 8 x 8, 100 ms | Collect (egg) | PICK UP frame 4, on the item in hand |
| `FX/Chips wood` / `FX/Chips stone` | 3 x 16 x 16, 80 ms | Chop / Break | AXE / PICKAXE frame 4 (the 60 ms hit frame) |

- Frame timings come from the Cozy People pack (`info.txt`: HOE 200/150/200/200/200 ms, WATER 300/600, PICK UP
  150/150/100/100/150, AXE and PICKAXE 100/100/250/60/100). The result of an action (tilled, wet, harvested)
  appears on the effect's start frame, not when the animation ends, so the game never looks a beat late.
- Effects draw on the world layer above the tile and below the player when they are behind the player's feet,
  above otherwise (the same depth sort as sprites). They play once and never loop.
- **Art:** drawn in code (`docs/design/tools/gen_fx.py`) in the pack palette, so they count as AI-made like the v1
  weather effects. `our-art-v2.png` (v1 plus a new row) is on Drive in `Our art (icons, FX)`;
  `docs/design/atlas/our-art-v2.json` lists every rect with frames, timing and cue. The atlas builder (CTL-401)
  reads v2 from now on (v1 rects are unchanged).
- **Placeholders:** the effects are a first pass at 1x; the tilled-soil look in the frame is a stand-in for the
  farm pack's tilled tile.

## D-604 result (in review)

Figma page **Day edges (D-604)**: falling asleep, the morning day card, the first day of a season, and the day card
in landscape, all over the starting house at the indoor zoom (D-504).

- **Falling asleep:** after **Sleep** (the bed prompt, D-504, or the late-sleep confirm, D-206) the world fades
  in 0.5 s to the indoor backdrop colour, with "Rainy 8 is done" and "Saving the day…" in the middle. The game
  autosaves here (the day's resolution, M2 saves epic); the line shows for at least 0.6 s even when the save is
  quicker, then the night summary (D-105) opens. If the save fails, a Danger toast "Couldn't save. Try again"
  waits for a tap and the night summary still opens. A pass-out goes to the D-206 screen instead.
- **Morning:** **Sleep** on the night summary fades the house back in at 05:00 (or the late-sleep wake time) with
  the player at the new `wake` spawn beside the bed (added to `house-1` and `house-2` by `gen_interior.py`). The
  **day card** sits over the room: the date and weekday in the Title font with today's weather icon and line
  (the forecast confirmed the night before), then **Today**, at most three lines in this order: a storm warning,
  a festival, a payday, birthdays, an economy event starting (D-403), board orders or messages for you. The rest
  stays in the phone (Calendar, Messages). The card goes on a tap or the first move, and the clock starts then,
  so nobody loses morning minutes reading it. HUD and controls stay visible behind it; the context button shows
  the held tool, Disabled, with nothing in reach.
- **First day of a season:** the day card becomes the season card: the season's name and "Year 1 · day 1 of 28",
  **Last season** (money earned, from the ledger, and the best seller by units), **This season** (one line from the
  doc about the season, the Calendar for its festivals), and "Land tax and permits were paid last night" (D-402).
  On Dry 1 (New Year) it adds the inflation line ("Prices from the city rose 4%", D-403).
- **Landscape:** the card is centred at the top between the clock and the wallet, 200 px wide.
- **Placeholders:** the fade times, the recap numbers in the frame, the season lines (one per season, to write with
  the doc's season descriptions).

