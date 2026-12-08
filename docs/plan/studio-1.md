# Map studio: Nhick designs the village and the interiors by hand, with the packs (2026-12-08)

Nhick (2026-12-08): "A studio where we can manually design the village using the packs, then we use that as the game
map and the interiors, instead of AI-generated layouts. You just list the needed buildings and structures."

Decision (PO, claude.ai): **the studio is Tiled on Nhick's Mac, with the purchased packs loaded as tilesets.** He
paints the ground, paths, water and fences and places buildings, trees, props and furniture straight from the pack
sheets (and our art), adds the game objects (doors, spawns, plots...) from the needs list, saves, and pushes. **The
map is then the source of truth:** the Build atlas workflow cuts every pack tile the maps use into the atlas, and the
game draws the map exactly as designed. Pack images never enter git: only Tiled's tileset files (names, tile sizes,
paths) are committed; the sheets live in the private assets repo and in a git-ignored local folder.

Order: CTL-909 to CTL-914 go first (before CTL-902). From CTL-913 agents never lay out maps.

**Update (2026-12-08, later): the studio is a web app, built by the PO in claude.ai, not Tiled.** It lives in the
private assets repo (`studio/`), published by GitHub Pages (only that folder; the packs load in the browser through
the GitHub API with the designer's token). It saves maps as .tmj to the `design/maps` branch of this repo. New pack
sheets appear in a map as **embedded tilesets** named `<pack>/<sheet>` with `image: packs/<pack>/<path inside the
pack>` (the same form as `farm-terrain` and `town-interior` today), on tile layers; extra tile layers may carry the
`tall` bool. So **CTL-909 and CTL-912 are done by the web studio (closed)**; CTL-910 becomes: the atlas build copies
every pack sheet any map's tilesets name (whole sheets, like farm-terrain.png and interior.png now), and the game
loads each tileset's sheet by its image path; CTL-914 is triggered by commits on `design/maps`.

## CTL-909: The studio kit (Tiled project, the packs as tilesets, game object classes)

- `tools/studio/setup` (a Gradle task or script, run once on the Mac): unzips the original pack zips from a local
  clone of `nhickf/cutetownlife-assets` (`original/*.zip`, same mapping as build-atlas.yml) into the git-ignored
  `docs/design/maps/.packs/<pack>/`, and copies our-art's latest PNG next to them.
- `docs/design/maps/tilesets/*.tsj` (committed, metadata only): one Tiled tileset per pack sheet (16×16 grid, the
  sheet's columns and size; image path `../.packs/<pack>/<file>.png`), named `<pack>/<file>`; sheets that hold whole
  objects (buildings, trees, furniture) also get an image-collection tileset cut by the same task, so a building is
  one click. Our art is a tileset too. `tilesets/README.md` lists every sheet and what's on it (from file names;
  agents can't see the pixels).
- `docs/design/maps/cutetownlife.tiled-project`: custom classes for every game object type the code reads (sprite,
  door with its target_map / target_spawn / upgraded_* properties, plot, fish, traps, fix, bridge, pier, blocked,
  spawn, place, stall, and any other `type` TiledMap.kt and feature:world read), with defaults and enums.
- `docs/design/maps/STUDIO.md`: install Tiled, run setup, open the project, paint layers (ground, paths, decor, tall),
  place pieces, draw collision, add doors/spawns/places from NEEDS.md, save, run the check, push.
- Acceptance: CI test that every committed tileset's image path is inside `.packs/` or our-art (never a committed
  PNG of pack art), and that the project lists every object type the code reads.

## CTL-910: The atlas comes from the maps

- Build atlas (and `tools/atlas`) scans every map's tile layers and tile objects, resolves each used gid to its pack
  sheet and tile, and cuts exactly those tiles into the atlas (keyed `<pack>/<file>#<tileId>`), alongside the existing
  lists. A map that uses a new pack tile needs no list edit: the next atlas build adds it.
- The game's TiledMap/MapView draw any tileset's tiles through those atlas keys (tile layers, tile objects with
  flips, `tall` layers depth-sorted by foot y); the farm-terrain tileset becomes one case of this.
- When a sheet is missing at build time, the build fails with the list of sheets, never a silent box.
- Acceptance: a test map using two pack sheets builds an atlas with exactly the used tiles; the renderer draws them
  (desktop screenshot with placeholder pixels in CI).

## CTL-911: The needs list and the map check

- `docs/design/maps/NEEDS.md`: per map, what the game needs, generated from the code: doors and their targets, the
  spawns the engine and the schedules name (villager homes and work spots, neighbours' stalls and plots, shopkeepers),
  places, farm plots, fishing and trap spots, fix spots, interaction spots, stalls, and the buildings those name, with
  what each is for and its size in tiles.
- `./gradlew :tools:atlas:mapcheck` + a desktop test: fail when a map misses a need, has one twice, has a door whose
  path to the interior's spawn is blocked, a building with no collision, an object off the map, or a tile whose sheet
  isn't listed; warn on objects marked `placeholder=true` ("for Nhick to place").

## CTL-912: Live preview on desktop

- `./gradlew :composeApp:run -PmapsLive`: the desktop game reads maps from docs/design/maps and draws pack tiles
  straight from `.packs/` (no atlas build while designing), reloads the current map when Tiled saves it (player kept
  on the nearest walkable tile), and shows the map check's problems in a small overlay. Never in release builds.

## CTL-913: Agents stop laying out maps

- CLAUDE.md "Maps are hand-made": agents never move, add or remove ground, buildings, props, decor, collision or
  furniture by their own design. A ticket that needs something new on a map adds it to NEEDS.md (through the code
  that generates it) and drops one game object at a free spot with `placeholder=true`, so the game works until Nhick
  places it. .claude/agents, cloud-dev.md and next-ticket.md say the same; the PO review rejects a PR that does more.

## CTL-914: Taking in Nhick's maps

- When Nhick pushes redesigned maps, the loop adapts the code to them (renamed spawns, moved stalls, new doors) and
  never edits the maps' art: the map check is the contract. The PO writes this ticket per handover with the check's
  output.

**New maps from the studio (2026-12-08):** the studio can start an empty map (village or interior, any size). Its map
properties say `kind` (village / interior) and, when it takes another map's place, `replaces` (e.g. `village-v2`
replaces `village-v1`). CTL-914's hand-over then points the game at the new map (the old one stays in git until the
new one passes the map check), and a brand-new interior gets its door wired from the village. Layers of a new map:
ground, paths, decor, tall (tall: true) for art; objects, collision, spawns, places, doors, bridges for the game
(interiors: ground, walls, decor, tall; objects, collision, spawns, doors).


**Pieces (2026-12-08):** the studio cuts each pack sheet into pieces (houses, trees, stalls, furniture) and drops them
on the grid. A dropped piece is written as its tiles on a tile layer (`tall` for pieces 2+ tiles high, else
`decor`), plus an `objects` entry of type `piece` (properties `sheet`, `tile` = "x,y,w,h" in the sheet, `layer`,
`collision`) so the studio can move or delete it as one, plus a `collision` rectangle with an int property `piece`
(the piece's object id). CTL-910: the game must ignore `piece` objects (they are editor bookkeeping; the tiles and
the collision rectangle are what count) and keep reading collision rectangles with extra properties as blocked.

## The studio's output feeds the app and, later, the server (Nhick, 2026-12-08)

The studio stays internal (ours only). What it produces is a map file (.tmj): saved to `design/maps` for the app's
build, or downloaded (**Download**) to hand to a server or a test build. Players never get the studio or the packs;
they get maps, drawn with the art the app already ships.

### CTL-915: Every studio sheet is in the atlas

- The atlas carries every pack sheet the studio offers (its sections and its ground list: buildings, nature, town,
  farm props, interior, beach, summer, winter, animals, the ground sheets), whole, not only the tiles today's maps
  use. Then any map the studio makes, including one a server sends later, draws on every build of the app.
- The sheet list is one file in the repo (`docs/design/atlas/studio-sheets.json`, the same paths as the studio's
  SECTIONS and GROUND), read by tools/atlas; a test fails when a map names a sheet that isn't on it.
- Note the app-size change in the PR (the atlas grows).

### CTL-916: Load a map file at runtime (debug builds)

- Debug builds get "Load map file" (desktop: a file picker; Android/iOS: the system file picker) that loads a .tmj
  in place of the village or an interior, runs the map check, shows its problems, and plays it without a rebuild.
  So a map from the studio can be tried on a phone the same day. Release builds never show it.

### Later (with the multiplayer server): the server hands out the village

- A server's config names its village map file; clients receive the map (tile data only) when they join and draw it
  with their own atlas. The map check runs on the server at start; a map that fails it doesn't start.

