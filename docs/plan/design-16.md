# Design sprint D16: the missing art

D13–D15 finished every screen in the roadmap, but many frames still borrow art: Ivy wears Nita's sprite, Rosa the
market manager's, the child is the player example, there are no vehicles, the region map is flat shapes and the town
buildings, the chapel and the trophy don't exist yet. D16 draws them, so the atlas can carry them and the frames can
swap their placeholders. Same loop: one Figma page per ticket (the sprites as components, then the D13–D15 frames that
used a stand-in updated), notes under "D-160x result", one PR per ticket into `develop`.

**The rule for every ticket:** the purchased packs come first (shubibubi Cozy Farm, Cozy Town, Cozy People, fishing,
nature, winter, interior). Each ticket starts by listing what the packs already have for it; only what they lack is
drawn as our art, in the packs' palette and outline, by a script in `docs/design/tools/` that appends a row to the
our-art sheet (`our-art-vN.json`, the PNG on Drive). Pack previews stay private Figma components, never in git.

| Id | Deliverable | Status |
|---|---|---|
| D-1601 | The cast from Cozy People layers: the romance candidates (Marco, Lena, Dante, Ivy, Paolo, Celine, Raf, Mika), Rosa, Nora, Teddy, the NPC kids (Bea, Jun) and a player's child at each stage (baby in the crib, child, teen), each as a layer recipe (body, hair, clothes, accessory) plus a portrait; the frames that used a stand-in swapped | done (PR #155) |
| D-1602 | Vehicles: kariton, bicycle, motorcycle, tricycle, multicab, jeepney, small and motor bangka; the ridden ones in four directions with a two-frame bob, the player on them, the parked look, the HUD vehicle chip icon; D-1502 and D-1503 frames updated | done (PR #158) |
| D-1603 | Places beyond the village: the region map drawn as pixel art (village, coast and pier, quarry, city, island), the waiting shed and terminal, the chapel and the Village Hall (outside and the room inside), the city street for arriving; D-1303, D-1401 and D-1501 frames updated | done (PR #160) |
| D-1604 | The growing town and the wardrobe: the Town-level buildings (public school, health center, rural bank, restaurant, repair shop, barber shop), the regional fair trophy, the founder's statue and the legacy plaques; the D-1202 hats redrawn on the body's frame grid (four directions, walk frames) as D-1301 asked; D-1504 frames updated | in review |

**Order:** D-1601 first (its stand-ins are in the most frames), then D-1602, D-1603, D-1604.

**Source for D-1601:** the Cozy People pack is on Drive split in two (`Assets/Characters/char1.zip` + `char1.z01`,
each under the connector's 10 MB limit), joined and unzipped into a scratch folder outside the repo: bases, eyes,
hair, clothes and accessories as layer sheets on one frame grid, so a recipe is a list of layers.

## D-1601 result (done)

Figma page **Cast (D-1601)** (one section): fifteen components `Char/<Name> (pack art, Cozy People layers)`, each the
front frame (32×32 art px) of a sheet composed from the pack's layers, shown at 2x with name and role and once more at
1x as the main components. No our-art: everything is pack layers, so nothing goes on the our-art sheet.

- **What the pack has** (Character v.2): 8 bases (skin tones, light to dark), eyes (14 colours), 15 hair styles (14
  colours), clothes (basic, floral, overalls, sailor, sailor bow, skirt, sporty, stripe, suit, pants, pants suit,
  dress, shoes; 10 colours), accessories (beard, glasses, sunglasses, earrings, the cowboy, lucky, pumpkin and witch
  hats, masks). Every layer is a 256×1568 sheet per colour on one 32×32 grid (walk: 8 frames × 4 rows, down, up, right,
  left), so stacking layers cell by cell gives every animation at once. No child body and no baby.
- **Recipes:** `docs/design/atlas/cast-v1.json`, one entry per character: base, eyes, clothes (bottom first), shoes,
  hair (style, colour), accessories, and `stage: child` for kids. `docs/design/tools/gen_cast.py <Character v.2 dir>
  <recipes.json> <out-dir>` writes each full sheet plus a preview. The sheets are pack-derived: they go to the atlas
  build (or Drive), never git.
- **The cast:** Marco (Fisher, AI), Lena (Farmer, AI; also Councilor Lena), Dante (Carpenter, beard), Ivy (Nurse), Paolo
  (Freelance developer, glasses), Celine (Baker), Raf (Tricycle driver), Mika (Junior reporter, red earring), Rosa
  (Village Chief, purple suit, grey midi wave), Nora (Village Daily editor, brown suit, glasses), Teddy (Hardware Store,
  overalls, grey beard), the NPC kids Bea and Jun, and Luz as a child and as a teen.
- **Kids (our edit, in the script):** the adult body with 4 torso rows cut in every frame (head and feet kept), so a
  child stands 4 px shorter on the same grid. The teen uses the adult body. The baby stays D-1304's crib (our art, v16).
- **Portraits:** the same component at 2x in the 32 px portrait box, cropped to head and shoulders (adults offset −16,
  −14; kids −16, −22). No separate portrait art.
- **Frames swapped:** Ivy for Nita's sprite in D-1302 and D-1303 (and the spouse in D-1304's baby frame), Raf in D-1302,
  Rosa in D-1401's oath, Nora in D-1403, Lena in D-1404's hearing, Teddy for the hardware store owner in D-1303,
  D-1401, D-1403 and D-1404, Luz child and teen in D-1304; each page's placeholder note updated. Nita in D-1501–D-1504
  is the AI neighbour herself and stays.
- **For D-1604:** the pack hats (cowboy, lucky, pumpkin, witch) already sit on the body's grid in four directions; the
  D-1202 hats it lacks are drawn to the same grid.

## D-1602 result (done)

Figma page **Vehicles art (D-1602)** (one section): every vehicle at 2x in right, down and up with its HUD chip, the
riders composed from the D-1601 cast, and the main components at 1x (`Vehicle/<id>-<direction>`, `Vehicle/<id>-icon`,
`Vehicle/ride-…`).

- **What the packs have:** nothing that fits. The summer pack's sailboat and food carts (popcorn, ice cream) and the
  town pack's train carts are the only vehicles; none is a kariton, a bike or a bangka. So all eight are our art.
- **Our art, v17:** `docs/design/tools/gen_vehicles.py <our-art-v16.png> <out-dir>` draws them into rows under v16
  (the sheet widens to 512 px; earlier rects unchanged), `docs/design/atlas/our-art-v17.json` lists the 70 new rects
  plus a `vehicles` table. The script fills flat shapes in the pack palette (a darker shade under each) and traces the
  pack's dark outline round each layer.
- **Directions and frames:** right, down and up; left is right mirrored at load time. Two frames each: the bob (the
  body 1 px up, the wheel spokes turned). Boats go right and left only.
- **Layers and the rider:** a ridden vehicle has a `back` layer (under the rider) and a `front` layer (over the rider:
  handlebars, the near wheel, the fairing, the hull). The rider is the cast sheet's walk frame 0 of the same direction
  at the `rider` offset in the JSON. The tricycle's sidecar sits on the far side of the bike so the driver shows. The
  multicab and the jeepney hide the driver. The kariton is pushed: the player walks and the cart sits at the `push`
  offset in front.
- **Sizes (art px, right view):** kariton 24×16, bicycle 32×24, motorcycle 36×24, tricycle 44×32, multicab 48×32,
  jeepney 64×36, small bangka 48×16, motor bangka 56×20; down and up views are narrower (16–36 px).
- **Parked** is frame 0 with no rider. **The HUD chip** is a 16×16 side view of each vehicle, shown under the clock
  while riding.
- **Frames updated:** D-1502 frame 1 (Teddy's list shows the vehicle icons), frame 5 (Ivy, standing in for the player,
  on the bicycle, plus the HUD chip), frame 8 (the tricycle parked before the typhoon); D-1503 frame 2 (Raf's tricycle
  first in line, yours behind), frame 9 (the motor bangka kept ashore). The farm mock still stands in for the road,
  the terminal and the pier (D-1603), and bakes in the player on foot in frame 5.
- **Drive:** `our-art-v17.png` (it carries v1–v16 too) goes to `Assets/Atlas`; v16 was never uploaded, so v17 replaces
  it there.

## D-1603 result (done)

Figma page **Places (D-1603)** (one section): the plaza (Village Hall, chapel, waiting shed on the road), the city
street where the jeep arrives, the coast and pier, the Village Hall room inside and the region map, all at 2x, with the
main components at 1x (`Place/…`, `Map/Village Hall room (preview, pack art)`).

- **What the packs have, and what they stand for** (pack previews stay private Figma components):
  - **Village Hall:** the Cozy Town community center.
  - **Waiting shed:** the town tiles' bus stop.
  - **Terminal:** the town tiles' Town Station platform.
  - **City street:** the SUPAM store and the cinema on a grey street.
  - **Pier:** the fishing pack's dock on sand and sea.
  - **Village Hall room:** built from the Cozy Town interior sheet like the other rooms (below).
- **What they lack, drawn as our art (v18):** the chapel and the region map. `docs/design/tools/gen_places.py
  <our-art-v17.png> <out-dir>` draws them into a row under v17 (`docs/design/atlas/our-art-v18.json`), with the same
  fill-then-outline method as the vehicles.
  - **The chapel** (64×80): white walls, a red roof, a bell tower with a cross, an arched door, two windows.
  - **The region map** (164×132, the size of the Map app's map area): laid out under D-1501's labels. The quarry in the
    hills is top left, the city top middle, the coast and pier on the right, the village with its rice fields bottom
    left, the island offshore bottom right. Roads run from the village to each. Labels stay UI text. A place that isn't
    open is faded by a 55% overlay in the frame, not in the art.
- **The Village Hall room** is a real map: `village_hall()` in `docs/design/tools/gen_interior.py` writes
  `docs/design/maps/village-hall.tmj` (14×9, teal walls with four windows, parquet). It holds:
  - the Chief's desk with `use: chief-desk` and a `chief` spawn behind it;
  - the council table (the middle one `use: council`) with six councilor seats;
  - public seats on both sides, a records shelf and two plants.

  The door links to `village-v1` / `hall-door`; the village map gets that door when the hall is placed (the build
  tickets). The other rooms regenerate byte for byte.
- **Frames updated:**
  - D-1303: frame 2, the proposal on the beach (sand, sea, the pier; the player beside Ivy), and frame 4, the wedding at
    the chapel.
  - D-1401: frames 6 and 7, the oath and in office in the Village Hall room.
  - D-1501: frames 1, 2 and 8, the region map art; frames 5 and 6, arriving and the last jeep on the city street (the
    player is Ivy's sprite standing in).

  Each page's placeholder note is updated.
- **Drive:** `our-art-v18.png` (v1–v17 included) goes to `Assets/Atlas`.

## D-1604 result (in review)

Figma page **Town art + hats (D-1604)** (one section): the six Town-level buildings on a street, the trophy, the statue,
a legacy plaque, the nine icons, and each hat as its layer sheet and worn by a cast body, all at 2–3x, with the main
components at 1x.

- **All six buildings are pack art** (each building's door GIF, frame 0; the GIFs give the door animation too):
  - the public school is the Cozy Town school, the rural bank the library, the restaurant the pub, the repair shop the
    blacksmith;
  - the health center is the bakery and the barber shop the arcade (PO: reuse the packs so the town looks of a piece,
    not drawn buildings that stand out). For these two only a sign board is ours: a plain board with the name in
    Micro 5 (the UI's pixel font, 5 px capitals, hard-edged) drawn over the building's own sign. The health center's
    board ("HEALTH CENTER" in red with a red cross) covers the bakery's bread medallion in the gable; the barber's
    ("BARBER SHOP" with a red, white and blue stripe) covers the arcade's panel. `our-art-v19.json` `signs` gives each
    board's building and where its top-left goes in that building's frame.
- **Our art (v19):** `docs/design/tools/gen_town.py <our-art-v18.png> <out-dir>` draws into rows under v18
  (`docs/design/atlas/our-art-v19.json`):
  - the two sign boards (34×15 and 54×19);
  - the regional fair trophy (16×24), the founder's statue (32×56, grey stone on a plinth with a bronze plaque), a
    legacy plaque on its stand (24×24);
  - 16×16 icons for the town board and its sheets: school, health center, bank, restaurant, repair, barber, statue,
    trophy, plaque.
- **The D-1202 hats on the frame grid** (straw hat, fishing hat, miner helmet), as D-1301 asked:
  - **Format:** each hat is a layer sheet (256×128) on the Cozy People walk grid, 8 frames × down, up, right, left,
    the same cells as the pack's own hat layers (`Hat layer/<name>`). A hat is stacked on a character cell by cell
    like hair, so it follows the head.
  - **Placement:** the head bobs 0, −1, −2, 0 px over each 4 walk frames in every direction (measured on the pack's
    `hat_cowboy`), and each hat sits on that bob with its brim about 5 px into the head.
  - **Views:** front, back and side; left is the side view mirrored. The miner helmet's lamp shows at the front and
    on the side.
  - **Pack hats:** the cowboy, lucky, pumpkin and witch hats already work this way.

  The leather apron is a top, not a hat, and stays as drawn.
- **D-1504 frames updated:**
  - The town board (frame 1) and "What opened" (frame 3) show the building icons; legacy projects (frame 6) shows the
    statue icon.
  - "We won the fair" (frame 8) shows the trophy.
  - "A building closes" (frame 4) shows the health center and the barber shop on a street.
  - "Village Tycoon" (frame 5) shows the legacy plaques.
  - "Growing pains" (frame 9) shows the bank and the restaurant.
  - The player in the world frames is Ivy's sprite standing in; the page's placeholder note is updated.
- **Drive:** `our-art-v19.png` (v1–v18 included) goes to `Assets/Atlas`.

