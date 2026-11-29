# Design sprint D5: interiors

The village map (D-303) stops at the doors: the house, the stores and the market are sprites with nothing inside,
and the store sheets (D-104, D-203, D-401) open with no room or shopkeeper behind them. The world renderer epic
(sprints 5–7) needs every map the offline slice walks into. D5 draws the rooms in Tiled from the Cozy Town
interior sheet, with the same rules as the village: a generator in `docs/design/tools/`, maps in
`docs/design/maps/`, sprite rects in `docs/design/atlas/`, previews private (they show pack art: chat or Drive
only, never git). One PR per ticket into `develop`, notes here under "D-50x result".

| Id | Deliverable | Status |
|---|---|---|
| D-501 | Interior kit (walls, floors, furniture rects, room generator) and your house: the starting house and house upgrade 1, the door to and from the village | done (PR #70) |
| D-502 | Hardware Store: a lot on the village map (it has none yet) and its room, with the counter where the D-401 sheet opens | done (PR #71) |
| D-503 | Cooperative and wholesale market rooms: counters, feed and animal corner, the Bank window (D-205) | done (PR #73) |
| D-504 | Inside, on screen: the door fade, the storage chest sheet (house storage, D-401 "more storage"), the bed's Sleep prompt, interior HUD rules (no weather overlay indoors) | done (PR #74, [Figma](https://www.figma.com/design/ZFzvCc8FGXAENkQCSLPba2), page "Inside (D-504)") |

**Order:** D-501 first (the kit), then D-502 and D-503 (rooms on the kit), D-504 any time after D-501.

**Packs:** Cozy Town's `interior/interior.png` has walls, floors, kitchens, shop counters and shelves, and one bed
(the blacksmith's metal bed). The free Cozy Interior sample is too small to use. The full Cozy Interior pack
(bedrooms, more beds and homey furniture) is already on the list before release (cute-town-assets); with it the
house gets a wooden bed and more choice, by changing rects in the kit, not the maps.

## D-501 result (done)

**Kit** (`docs/design/tools/gen_interior.py`, run `CTL_PREVIEW=<private dir> python3 -I gen_interior.py docs/design`):

- A room is a rectangle of tiles on the interior sheet (`packs/town/interior/interior.png`, 139 x 65 tiles, used
  directly as the Tiled tileset `town-interior`):
  - `ground`: the floor (2 x 2 repeating pattern: wood, parquet…) and a **2-tile wall face** along the top row
    pair (plain, or a window 2 tiles wide);
  - `walls`: the **wall-top outline** drawn over the edge tiles: 4 corners, top, bottom, left and right pieces
    (one colour family, `wood`, for now). The bottom edge leaves a **1-tile gap for the door**;
  - `objects`: furniture as sprite objects (`sprite` = a rect name in `atlas/interior-v1.json`, `use` = what the
    context button does: `sleep`, `storage`, `cook`; `needs` = an item that must be owned to show it);
  - `collision`: the wall face rows, the side columns, the bottom row except the door, and the bottom 16 px of
    each piece of furniture (rugs don't block);
  - `spawns`: `door` (just inside the door); `doors`: the door tile, with `target_map` and `target_spawn`.
- Sprites are found by alpha bounding box inside a tile rect, so changing a pack means changing one line.
  `atlas/interior-v1.json` lists the rects; **CTL-401's atlas builder merges it** with `sprites.json` and
  `our-art-v1.json`.

**Your house** (`maps/house-1.tmj`, `maps/house-2.tmj`):

> **Changed by D-804 (2026-11-29):** the houses now come with only the bed and the storage chest; the other
> furniture listed below becomes furniture the player buys and places (Decorate mode, D-805). See design-08.md.

- **Starting house**, 8 x 7 tiles (6 x 4 to walk in): a window, the **bed** (`use: sleep`), a **storage chest**
  (`use: storage`), a table with two chairs, a rug, a plant. The door is in the bottom wall.
- **House upgrade 1** (₱25,000, D-401), 11 x 8: two windows, the bed, **two storage chests** ("more storage"), a
  wardrobe, the table, rug and plant, and a **kitchen corner** that appears once the Kitchen set (a wish-list item,
  D-402) is bought (`needs: KITCHEN_SET`, `use: cook`).
- **Doors:** the village map gets a `doors` layer and a `house-door` spawn below the house's front door. The house's
  door rect points at `house-1`, or `house-2` (`upgraded_map`) once the upgrade is bought; inside, the door leads
  back to `house-door`. `gen_village.py` writes the same, so the village can be regenerated.
- **Open:** the bed is the blacksmith's metal bed until the full Cozy Interior pack is in; storage slots per chest
  are still a placeholder (D-401).

## D-502 result (done)

- **On the village map:** the Hardware Store gets the Cozy Town blacksmith's house (green roof, horseshoe sign) on a
  new lot east of the main street, next to the playground (tiles 40–46, front on row 43). The south street now runs
  on east of the main street (to tile 46, grass before the river), with a 2-tile path to the door. New: a
  `Hardware Store` place, a `hardware-door` spawn and a door rect leading to `hardware-store`. Regenerated with
  `gen_village.py`; the rest of the map is unchanged apart from the grass variants that follow the new street.
- **The room** (`maps/hardware-store.tmj`, 10 x 8 tiles, teal wall, parquet floor): two windows, a shelf on each
  side of the back wall, the **counter** in the middle with a hammer, tongs and gloves on it, two barrels of nails,
  a plant. The counter has `use: shop` and `shop: HARDWARE_STORE`: facing it, the context button reads **Shop** and
  opens the D-401 sheet. A `clerk` spawn behind the counter is where the shopkeeper stands (an NPC from the Cozy
  People pack, M3; until then the counter works with nobody behind it).
- **Kit additions:** a 1-tile floor (`parquet`, `planks`) next to the 2 x 2 wood, a shop counter, barrels, small
  tools to dress a counter, a small plant, and a `depth` property for things that sit on furniture (added to the
  bottom edge when depth-sorting, so the tools draw on top of the counter).
- **Placeholders:** the shelves are kitchen cabinets until a tool rack is found or drawn; the store's hours and
  the clerk's name are open (M3 NPC routines).

## D-503 result (done)

Both buildings were already on the village map (D-303); they get rooms, door rects and spawns (`market-door`
already existed, `coop-door` is new). A counter is a sprite with `use: shop` and a `shop` id, so the context button
reads **Shop** and opens that sheet; a `clerk-*` spawn behind it is where the shopkeeper stands (M3 NPCs).

- **Cooperative** (`maps/cooperative.tmj`, 12 x 8, green wall, wood floor, two windows): two counters side by side,
  **Animals and feed** on the left (`shop: COOP_ANIMALS`, the D-203 sheet) with two feed bins beside it, and the
  **Bank window** on the right (`shop: COOP_BANK`, the D-205 Deposit / Withdraw / Loan sheet), with two chairs to
  wait on and a plant. The phone's Bank app stays read-only and says "at the cooperative counter" (D-205).
- **Wholesale market** (`maps/market.tmj`, 10 x 8, teal wall, plank floor, a window): a vegetable shelf and a meat
  shelf on the back wall (Cozy Town's labelled market shelves), the **market counter** in the middle with the clerk
  inside the U (`shop: WHOLESALE_MARKET`, the D-104 Buy / Sell sheet), and a crate by each wall.
- **Hours:** the market's door stays open 05:00–10:00 (D-104); outside the hours the counter's sheet shows its
  closed state. The cooperative's hours are open (no rule in the doc yet).
- **Placeholders:** feed bins and crates are barrels, and the shop counters are bare, until the farm pack's sacks
  and crates are added to the kit.

## D-504 result (done)

Figma page **Inside (D-504)**. Behind the frames is `Map/House 1 (preview, pack art)`, the D-501 starting house
drawn as colour rects at 1 art px (private: it is pack art; regenerate from `gen_interior.py`, never export).

- **Going through a door** (3 frames): at the door the context button reads **Enter** (doors are a `doors` rect:
  walking into it or pressing the button both work). Then a fade: the world goes to the indoor backdrop colour in 0.3 s,
  the place name shows in the middle ("Your house", "Hardware Store"…), and the new map fades in over 0.3 s at its
  `target_spawn`. The HUD stays; the controls dim during the fade and take no input. Leaving is the same, back to
  the village spawn.
- **Inside, the HUD:** no weather overlay (no rain, no dusk tint) and no weather particles; the clock keeps the
  weather icon, so the player still knows it's raining. Rain and wind sound muffled (Settings → Sound, D-207).
  Lights are on, so evening rooms don't darken.
- **Indoor zoom (revised after review):** at real outdoor scale a small room fills less than half a portrait
  screen (about 11 x 25 tiles show), so **interiors draw one whole step closer**: 3 dp per art px on phones and
  tablets where outdoors uses 2 (desktop: the outdoor scale + 1). Still a whole-number scale, the same step as the
  Large text setting (D-207); with Large on, indoors goes one further step (4 dp). The camera follows the player
  inside, clamped to the room, so a room wider or taller than the screen scrolls a little and a smaller one stays
  centred. The starting house stays small on purpose (the upgrade is the thing to save for).
- **Indoor backdrop:** outside a room's walls there is no black void: the screen is filled with a dark wood brown
  (`#2B221C`, darker than the wall trim), the same colour as the door fade, so the room reads as part of the
  house.
- **The bed:** the context button reads **Sleep**. A small prompt: "Sleep now? It's 21:10. You wake at 05:00 with
  full stamina. The night summary comes first." with **Not yet** / **Sleep**. Sleep goes to the night summary
  (D-105). Before 18:00 the prompt says the day ends early and stays the same otherwise (no nap rule yet).
- **The storage chest:** the Bag sheet with two grids: **Chest** (its slots, "5 of 12") and **Your bag**. Tap an
  item in either to move it (**Take out** / **Put in**), **All** moves the whole stack. The filter tabs (All, Tools,
  Seeds, Goods) apply to both. Goods keep ageing in the chest like in the bag (no fridge effect; an ice box is a
  stall upgrade, D-401). House upgrade 1's second chest is a separate chest.
- **Placeholders:** 12 slots per chest (D-401 left storage open); the 0.3 s fade times; muffled-sound level.

