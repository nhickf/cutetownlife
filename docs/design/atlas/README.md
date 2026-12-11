# Atlas inputs

What the Build atlas workflow (`.github/workflows/build-atlas.yml`) reads to build sprite atlas vN:

- `sprites.json`, `interior-v1.json`, `characters-v1.json`, `cast-v1.json`: pack sprite lists (pack, file, rect).
  Pack pixels never live in git; only these lists do.
- `our-art-vN.png` + `our-art-vN.json`: our own art, drawn by scripts in `docs/design/tools/`. The highest N is used.

Any push to develop that changes this folder builds the next atlas and pins `gradle/atlas.properties`. Never edit
that pin by hand.

- Maps' sheets: the atlas also copies every pack sheet a map's tilesets name (CTL-910). A map that starts using a new
  sheet needs an atlas build: change this folder in the same PR (as the village-v1 hand-over of 2026-12-10 did).
- 2026-12-11: village-v1 from the studio (design/maps 66caf6b4) also names GM2 grass_transparent and sand_transparent.
