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
| D-1601 | The cast from Cozy People layers: the romance candidates (Marco, Lena, Dante, Ivy, Paolo, Celine, Raf, Mika), Rosa, Nora, Teddy, the NPC kids (Bea, Jun) and a player's child at each stage (baby in the crib, child, teen), each as a layer recipe (body, hair, clothes, accessory) plus a portrait; the frames that used a stand-in swapped | in review |
| D-1602 | Vehicles: kariton, bicycle, motorcycle, tricycle, multicab, jeepney, small and motor bangka; the ridden ones in four directions with a two-frame bob, the player on them, the parked look, the HUD vehicle chip icon; D-1502 and D-1503 frames updated | todo |
| D-1603 | Places beyond the village: the region map drawn as pixel art (village, coast and pier, quarry, city, island), the waiting shed and terminal, the chapel and the Village Hall (outside and the room inside), the city street for arriving; D-1303, D-1401 and D-1501 frames updated | todo |
| D-1604 | The growing town and the wardrobe: the Town-level buildings (public school, health center, rural bank, restaurant, repair shop, barber shop), the regional fair trophy, the founder's statue and the legacy plaques; the D-1202 hats redrawn on the body's frame grid (four directions, walk frames) as D-1301 asked; D-1504 frames updated | todo |

**Order:** D-1601 first (its stand-ins are in the most frames), then D-1602, D-1603, D-1604.

**Source for D-1601:** the Cozy People pack is on Drive split in two (`Assets/Characters/char1.zip` + `char1.z01`,
each under the connector's 10 MB limit), joined and unzipped into a scratch folder outside the repo: bases, eyes,
hair, clothes and accessories as layer sheets on one frame grid, so a recipe is a list of layers.

## D-1601 result (in review)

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
