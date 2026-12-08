# Studio tilesets

Written by the studio setup (`tools/studio/setup`, CTL-909); see `../STUDIO.md`. Metadata only: each
`.tsj` points at its sheet under the git-ignored `../.packs/`, where the setup unzips the packs. A
`.objects.tsj` is the same sheet cut into whole pieces (buildings, trees, furniture) as sub-rectangles;
`list_name` on a piece is the name the atlas lists already give it. Agents can't see the pixels, so
"what's on it" is the file name and the listed names.

| Tileset | Size (px) | Grid tiles | Pieces | Listed names |
|---|---|---|---|---|
| `farm/tiles/tiles` | 864 x 800 | 54 x 50 | 3 | tree/round, tree/pine, soil/tilled |
| `our-art/our-art` | 512 x 1227 | 32 x 76 | 223 | Icon/Newspaper, Icon/Board, Icon/Coin, Icon/Map, Icon/Envelope, Icon/Book, … (223) |
| `town/interior/interior` | 2224 x 1040 | 139 x 65 | 20 | interior/bed-metal, interior/chest-wood, interior/wardrobe, interior/table-wood, interior/chair-wood, interior/rug-oval, … (20) |
