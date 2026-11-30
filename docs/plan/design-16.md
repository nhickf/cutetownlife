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
| D-1601 | The cast from Cozy People layers: the romance candidates (Marco, Lena, Dante, Ivy, Paolo, Celine, Raf, Mika), Rosa, Nora, Teddy, the NPC kids (Bea, Jun) and a player's child at each stage (baby in the crib, child, teen), each as a layer recipe (body, hair, clothes, accessory) plus a portrait; the frames that used a stand-in swapped | todo |
| D-1602 | Vehicles: kariton, bicycle, motorcycle, tricycle, multicab, jeepney, small and motor bangka; the ridden ones in four directions with a two-frame bob, the player on them, the parked look, the HUD vehicle chip icon; D-1502 and D-1503 frames updated | todo |
| D-1603 | Places beyond the village: the region map drawn as pixel art (village, coast and pier, quarry, city, island), the waiting shed and terminal, the chapel and the Village Hall (outside and the room inside), the city street for arriving; D-1303, D-1401 and D-1501 frames updated | todo |
| D-1604 | The growing town and the wardrobe: the Town-level buildings (public school, health center, rural bank, restaurant, repair shop, barber shop), the regional fair trophy, the founder's statue and the legacy plaques; the D-1202 hats redrawn on the body's frame grid (four directions, walk frames) as D-1301 asked; D-1504 frames updated | todo |

**Order:** D-1601 first (its stand-ins are in the most frames), then D-1602, D-1603, D-1604.

**Source for D-1601:** the Cozy People pack is on Drive split in two (`Assets/Characters/char1.zip` + `char1.z01`,
each under the connector's 10 MB limit), joined and unzipped into a scratch folder outside the repo: bases, eyes,
hair, clothes and accessories as layer sheets on one frame grid, so a recipe is a list of layers.
