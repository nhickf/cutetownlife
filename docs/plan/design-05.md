# Design sprint D5: interiors

The village map (D-303) stops at the doors: the house, the stores and the market are sprites with nothing inside,
and the store sheets (D-104, D-203, D-401) open with no room or shopkeeper behind them. The world renderer epic
(sprints 5–7) needs every map the offline slice walks into. D5 draws the rooms in Tiled from the Cozy Town
interior sheet, with the same rules as the village: a generator in `docs/design/tools/`, maps in
`docs/design/maps/`, sprite rects in `docs/design/atlas/`, previews private (they show pack art: chat or Drive
only, never git). One PR per ticket into `develop`, notes here under "D-50x result".

| Id | Deliverable | Status |
|---|---|---|
| D-501 | Interior kit (walls, floors, furniture rects, room generator) and your house: the starting house and house upgrade 1, the door to and from the village | in review |
| D-502 | Hardware Store: a lot on the village map (it has none yet) and its room, with the counter where the D-401 sheet opens | todo |
| D-503 | Cooperative and wholesale market rooms: counters, feed and animal corner, the Bank window (D-205) | todo |
| D-504 | Inside, on screen: the door fade, the storage chest sheet (house storage, D-401 "more storage"), the bed's Sleep prompt, interior HUD rules (no weather overlay indoors) | todo |

**Order:** D-501 first (the kit), then D-502 and D-503 (rooms on the kit), D-504 any time after D-501.

**Packs:** Cozy Town's `interior/interior.png` has walls, floors, kitchens, shop counters and shelves, and one bed
(the blacksmith's metal bed). The free Cozy Interior sample is too small to use. The full Cozy Interior pack
(bedrooms, more beds and homey furniture) is already on the list before release (cute-town-assets); with it the
house gets a wooden bed and more choice, by changing rects in the kit, not the maps.

## D-501 result (in review)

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
