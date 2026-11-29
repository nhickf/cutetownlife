# Design sprint D6: in-world feedback

Every action in the offline slice (sprints 5–7) changes something the player should see at once: an item in the bag,
XP, money, stamina, a tile that is now wet or tilled. The sheets and the HUD are designed (D1–D5); the moment in
the world between pressing the button and the result is not. D6 designs it, with the same loop: one Figma page per
ticket, notes here under "D-60x result", one PR per ticket into `develop`. Backdrops that show pack art are drawn
as private colour-rect components in Figma (they are never exported or published).

| Id | Deliverable | Status |
|---|---|---|
| D-601 | Floating feedback: item, XP, money and stamina-cost text over the world, how several merge and stack, the level-up moment | done (PR #78, [Figma](https://www.figma.com/design/ZFzvCc8FGXAENkQCSLPba2), page "Feedback (D-601)") |
| D-602 | Tool and farm effects: till, water, plant, harvest, feed and collect, drawn as small effect strips in our own art (like the weather effects, D-206), timed to the Cozy People tool animations | todo |
| D-603 | Targeting and the context button: which tile or object is in reach, its highlight, the button's icon and label for every action, and why it is disabled (no stamina, closed, needs a tool, bag full) | in review ([Figma](https://www.figma.com/design/ZFzvCc8FGXAENkQCSLPba2), page "Targeting (D-603)") |
| D-604 | Day edges: falling asleep into the night summary, the morning wake-up card (date, weather, today's events), the first day of a season | todo |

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

## D-603 result (in review)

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

