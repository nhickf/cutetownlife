# Map studio: Nhick designs the village and the interiors by hand (2026-12-08)

Nhick (2026-12-08): "Can we create a studio where we can design the village and lay out the interior of the shops,
instead of AI-generated layouts? You just list the needed buildings and structures."

Decision (PO, claude.ai): **the studio is Tiled**, the map editor our maps already use (docs/design/maps/*.tmj),
made comfortable for hand design: the real sprites show in Tiled, every game object is a typed Tiled class with its
properties filled in, a check lists what each map still needs, and the desktop game reloads a map the moment it's
saved. Agents stop laying out maps: they list needs and drop placeholders; Nhick places things.

Order: CTL-909, 910, 911, 912, 913 go first (before CTL-902). Rules from now on are in CLAUDE.md ("Maps are hand-made").

## CTL-909: The studio kit (Tiled project, classes, the sprite tileset)

- `docs/design/maps/cutetownlife.tiled-project`: opens every map in Tiled with **custom classes** for each game
  object and their properties (defaults and enums): `sprite` (sprite: the atlas name), `door` (target_map,
  target_spawn, upgraded_map, upgraded_map_2, ...), `plot`, `fish`, `traps`, `fix`, `bridge`, `pier`, `blocked`
  (collision), `spawn` (point), `place` (area), `stall`, and any other `type` the code reads (read TiledMap.kt and
  feature:world; list them all).
- `docs/design/maps/atlas-sprites.tsj` (committed): an **image-collection tileset**, one tile per sprite name in the
  atlas lists (sprites.json, interior-v1.json, characters-v1.json looks' idle frame, our-art-vN.json), tile class
  `sprite`, property `sprite` = the name, the sprite's size. Its image paths point to `docs/design/maps/.studio/<name>.png`
  (git-ignored: pack art never goes in git).
- `./gradlew :tools:atlas:studio -PCTL_ATLAS_DIR=<assets clone>/atlas` (Nhick's Mac): cuts each sprite of the pinned
  atlas into `docs/design/maps/.studio/`, regenerates atlas-sprites.tsj when the atlas lists change, so Tiled shows the
  real art. Without the atlas it writes coloured, labelled placeholders (CI and agents).
- `docs/design/maps/STUDIO.md`: how to open the project in Tiled, place a building (Insert Tile from the sprite
  tileset), draw collision, add a door, a spawn, a place; how to run the check and the live reload.
- Acceptance: tests that the tileset lists every atlas name and the project lists every object type the code reads;
  the task runs in CI with placeholders.

## CTL-910: The game reads hand-placed tiles as sprites

- TiledMap.parse also reads **tile objects** (an object with a `gid` from atlas-sprites.tsj) as a MapSprite with the
  tile's `sprite` name, its position (Tiled's bottom-left origin for tile objects) and size, plus the object's own
  properties; flips honoured. The old form (rect + `sprite` property) keeps working.
- A one-off converter (`:tools:atlas:studio --convert`) rewrites every map's sprite objects as tile objects so they
  show in Tiled, without moving anything (test: the parsed maps are identical before and after).
- Acceptance: parse tests for both forms; every map converted; the screenshots unchanged.

## CTL-911: The map check and the needs list

- `docs/design/maps/NEEDS.md`: per map, **what the game needs**, generated from the code (doors and their targets,
  spawns the engine and the schedules name, places, plots, fish and fix spots, every interaction spot, the shopkeeper
  spots, the stalls, every building the villagers' homes and work places name) with what each is for and its size.
- `./gradlew :tools:atlas:mapcheck` and a desktop test: fail when a map misses a need, has a need twice, has a door
  whose path to the interior's spawn is blocked, a building with no collision, an object off the map, or a sprite
  name the atlas doesn't have. It lists objects marked `placeholder=true` as "for Nhick to place" (warning only).
- Acceptance: the check passes on today's maps; one broken copy of each case fails with a clear message.

## CTL-912: Live reload on desktop

- `./gradlew :composeApp:run -PmapsLive` (or a debug setting): the desktop app reads maps straight from
  docs/design/maps and reloads the current map when its file is saved in Tiled, keeping the player where they stand
  (or at the nearest walkable tile); the map check runs on reload and shows its problems in a small overlay.
- Acceptance: a desktop test that a changed file reloads the map; never on in release builds.

## CTL-913: Agents stop laying out maps (rules)

- CLAUDE.md "Maps are hand-made": agents never move, add or remove buildings, props, collision, decor or interior
  furniture layouts by their own design. A ticket that needs something new on a map adds it to NEEDS.md (through the
  code that generates it) and drops one object at a free spot with `placeholder=true` and a clear name, so the game
  works until Nhick places it. Doors, spawns and interaction spots tied to a placed object move with it.
- `.claude/agents/art-dev.md` and `ui-dev.md`, cloud-dev.md and next-ticket.md say the same; the PO review rejects a PR
  that rearranges a map beyond that.
- Acceptance: the rules in those files; the PO review prompt line (in .claude, not .github).
