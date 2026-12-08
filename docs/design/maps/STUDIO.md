# The map studio (CTL-909)

The village and the interiors are painted by hand in [Tiled](https://www.mapeditor.org/) with the purchased packs,
and the maps in this folder are the game's maps. This page is the how-to. The ticket plan is in
[docs/plan/studio-1.md](../../plan/studio-1.md).

**Pack images never go into git.** The setup unzips the packs into `docs/design/maps/.packs/`, which git ignores.
Only Tiled's tileset files (`tilesets/*.tsj`: a name, the tile size, the columns and the image's path) are
committed. A CI test fails when a committed tileset points outside `.packs/`, or when a PNG sits in this folder.

## 1. Install Tiled

Tiled 1.10 or newer (free; `brew install --cask tiled` on the Mac). The project's tilesets use Tiled 1.9's
sub-rectangle tiles, so older versions can't open the `.objects.tsj` files.

## 2. Run the setup (once, and again after a pack or our-art change)

```bash
git clone git@github.com:nhickf/cutetownlife-assets.git ~/cutetownlife-assets   # private; the original zips
tools/studio/setup ~/cutetownlife-assets
```

It does three things:

- Unzips every `original/*.zip` into `docs/design/maps/.packs/<pack>/` with the same zip -> pack names as the
  Build atlas workflow (`farm`, `town`, `nature`, `fishing`, `winter`, `interior-free`, `summer`; `people`, the
  characters, is unzipped but gets no tileset: the game draws them). A zip's own top folder ("full version/") is
  dropped, so `farm/tiles/tiles.png` is the same path the atlas lists use.
- Copies our latest art (`docs/design/atlas/our-art-vN.png`, the highest N) to `.packs/our-art/our-art.png`.
- Writes the tilesets into `tilesets/` (and `tilesets/README.md`, a table of every sheet):
  - `<pack>/<sheet>.tsj`: the whole sheet on the 16 x 16 grid. Paint ground, paths, water and fences with these.
  - `<pack>/<sheet>.objects.tsj`: sheets that hold whole things (buildings, houses, trees, furniture, the interior
    sheet, the summer pack, our art) cut into one tile per piece, so a building is one click. Pieces the atlas lists
    already name carry `list_name` (`house/player`, `interior/bed-metal`); the rest were found by their outline.

Rerunning it is safe: a grid tileset keeps everything you added in Tiled (terrains, wang sets, tile properties such
as `blocked`); only its name, image and size are rewritten. An objects tileset keeps every piece's id (maps name
pieces by id) and adds new pieces after the old ones. **Commit `tilesets/` after a run**; never `.packs/`.

## 3. Open the project

Open `docs/design/maps/cutetownlife.tiled-project` (File > Open File or Project). It holds the **classes** for every
game object the code reads, so you pick a class instead of typing properties. The maps and tilesets are in its
folder list.

## 4. Paint a map

Layers, bottom to top (names matter; the game reads them by name):

| Layer | Kind | What goes on it |
|---|---|---|
| `ground` | tile layer | grass, dirt, sand, water, floors |
| `paths` | tile layer | paths, the plaza's paving, rugs |
| `decor` | tile layer | flowers, small things you walk past; flat |
| `tall` | tile layer, class `tall` | tiles that stand up (tree tops, lamp posts): they sort with the player by their foot |
| `objects` | object layer | buildings, trees and furniture (tile objects from an `.objects.tsj`), and every game object |
| `collision` | object layer | rectangles you can't walk through (class `blocked`) |
| `spawns` | object layer | points (class `spawn`); the name is the id the code uses (`house-door`, `clerk`, `home-mel`) |
| `places` | object layer | rectangles (class `place`) the Map app names (`Plaza`, `Market`) |
| `doors` | object layer | class `door`: `target_map` (the map's file name without `.tmj`) and `target_spawn` |
| `bridges` | object layer | class `bridge` or `pier`: walkable over water |

Water: in the grid tileset, select the water tiles and add the bool property `blocked` = true (the farm tiles
already have the village's 15). A blocked tile is never walkable unless a `bridges` rectangle holds it.

Game objects (on `objects`): pick the class that names what it does (`plot`, `fish`, `shop`, `stall`, `sleep`,
`storage`, `board`, `jobs`, `stop`, `rock`, `fix`...). The class is its use. Give it a `sprite` to draw an atlas
sprite on it, or use class `sprite` with a `use` for something drawn and used. What each class needs:

| Class | Set |
|---|---|
| `plot` | `plot`: the player's plot number, 0..29 |
| `fish` | `spot`: POND, RIVER, COAST or DEEP_SEA |
| `fix` | `spot`: one of the five fix spots |
| `shop` | `shop`: the counter (WHOLESALE_MARKET, HARDWARE_STORE, EATERY, COOP_ANIMALS, COOP_BANK) |
| `rock` | `node`: 0..9 |
| `contest` / `foodcart` | `festival` (table, cart); a contest table also `at` (plaza or indoor) |
| `sleep`, `storage`, `cook` | `movable` = true when the piece is the player's furniture |
| `door` | `target_map`, `target_spawn`; the player's house door also `upgraded_map`, `upgraded_map_2`, `upgraded_door_x_2` |
| `sprite` | `sprite` (an atlas name); optional `use`, `ground` (drawn under everyone), `depth`, `festival` |

**A grey property is a class default and is not saved.** Every property the table lists must be set (shown in
bold); an enum left at `unset` is missing. The list of what each map needs (doors, spawns, plots, spots) comes in
`NEEDS.md` (CTL-911), and the map check then tells you what is missing.

Tile objects (a building from an `.objects.tsj`) need the atlas cut from the maps (CTL-910) before the game draws
them; until then the game draws only the `sprite` objects and the `farm-terrain` / `town-interior` layers. Tilesets
can be referenced by the map (Tiled's default) once CTL-910 lands; until then keep a map's tilesets embedded
(Map > Embed tileset) if you want to run it in the game.

## 5. Save, check, push

Save as JSON (`.tmj`) in this folder; the game loads `docs/design/maps/*.tmj` at build time. Run the tests
(`./gradlew :core:render:desktopTest :feature:world:desktopTest`; the map check `:tools:atlas:mapcheck` comes with
CTL-911), commit the maps and `tilesets/`, and push to a branch.
