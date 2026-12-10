# Our-art inventory (CTL-975)

Every sprite in the latest our-art list, [`docs/design/atlas/our-art-v35.json`](../design/atlas/our-art-v35.json)
(245 sprites), for [art-packs.md](art-packs.md): CTL-976 (PO) adds the pack sprite for each row, CTL-977 switches the
atlas to them under the same names, so no code changes.

How the columns were filled:
- **Size**: the sprite's rect in the sheet; a strip says its frames.
- **What it shows**: from its name, the gen script that drew it and the our-art notes.
- **Drawn by**: the our-art version that first listed it and the script in `docs/design/tools/` that drew it (v1 was
  exported from Figma, no script).
- **Where the game uses it**: the code that names it in `feature/`, `core/` or `composeApp/` (main sources; the
  module and file, and the screen), and the maps in `docs/design/maps/*.tmj` whose objects name it as `sprite`.
  Names built at run time are listed where they are built (the tricycle's `vehicle-tricycle-right-<frame>-<layer>` in
  AmbientViews.kt). **unused** means nothing outside tests draws it: the game never shows it today, so CTL-976 can
  leave it out or pick it later; "tests only" names the tests that mention it. No sprite list
  (`sprites.json`, `interior-v1.json`, `characters-v1.json`, `cast-v1.json`) names an our-art sprite.
- Some code draws its own picture instead of the atlas one: `Glyph/Peso` (core:designsystem's Pixels.kt), and the
  phone tiles (PhoneViews.kt draws the camera and the collection book), so those sprites are unused.
- The maps' our-art objects (stall, jeep stop, forge, junkshop, coop door, pen gate, jobs board, notice board, contest
  table, food cart, bunting, parol, mine cart) are Nhick's to replace in the studio (art-packs.md, "Maps"); the rows
  still name the sprite, since CTL-977 swaps it under the same name.

| Group | Sprites | Used | Unused |
|---|---|---|---|
| World props and places | 39 | 23 | 16 |
| Furniture | 5 | 5 | 0 |
| Items and foods | 46 | 32 | 14 |
| Characters, life and vehicles | 96 | 18 | 78 |
| Effects | 16 | 11 | 5 |
| UI: icons, marks and emotes | 43 | 23 | 20 |
| **All** | **245** | **112** | **133** |

The vehicles (81 rows, v17) and the hat layers (12 rows, v20) are one row a sprite as the ticket asks; only the
tricycle's four right-facing frames are drawn (ambient life on the bridge).

## World props and places (39)

| Sprite | Size (px) | What it shows | Drawn by | Where the game uses it |
|---|---|---|---|---|
| `Deco/Bunting` | 48 x 12 | a sagging string of six flags (red, yellow, blue, green) | v4, gen_festival.py | `feature/world` Festival.kt (festival day: bunting per festival, food cart, results ribbons); `feature/world` PhotoMode.kt (photo mode: poses, stickers, frames); map village-v1.tmj |
| `Deco/Parol` | 16 x 16 | a parol, the Christmas star lantern | v4, gen_festival.py | `feature/world` PhotoMode.kt (photo mode: poses, stickers, frames); `feature/world` PhotoModeViews.kt (photo mode: sticker strip); map village-v1.tmj |
| `Deco/Bunting planting` | 48 x 12 | the bunting recoloured for the planting festival (greens) | v5, gen_festival.py | `feature/world` Festival.kt (festival day: bunting per festival, food cart, results ribbons) |
| `Deco/Bunting harvest` | 48 x 12 | the bunting recoloured for the harvest festival (orange, gold) | v5, gen_festival.py | `feature/world` Festival.kt (festival day: bunting per festival, food cart, results ribbons) |
| `Deco/Bunting christmas` | 48 x 12 | the bunting recoloured for Christmas | v5, gen_festival.py | `feature/world` Festival.kt (festival day: bunting per festival, food cart, results ribbons) |
| `Prop/Bangka` | 32 x 16 | the small bangka (outrigger boat) moored | v8, gen_fishing.py | **unused** |
| `Mark/Bite` | 8 x 12 | the bite mark (!) over the float | v8, gen_fishing.py | **unused** |
| `Prop/Mine cart` | 24 x 16 | a mine cart | v9, gen_mining.py | map quarry.tmj |
| `Tile/Cave floor` | 16 x 16 | cave floor tile | v10, gen_cave.py | **unused** |
| `Tile/Cave wall` | 16 x 16 | cave wall tile | v10, gen_cave.py | **unused** |
| `Prop/Ladder down` | 16 x 16 | a ladder going down a hole (cave) | v10, gen_cave.py | **unused** |
| `Prop/Elevator` | 16 x 24 | the cave elevator | v10, gen_cave.py | **unused** |
| `Mark/Ore glint` | 8 x 8 | a glint on an ore rock | v10, gen_cave.py | **unused** |
| `Prop/Plaque` | 16 x 16 | a donor plaque on a wall | v11, gen_smelt.py | **unused** |
| `Prop/Display case` | 32 x 24 | a museum display case | v12, gen_museum.py | **unused** |
| `Prop/Hall of Fame` | 48 x 32 | the Hall of Fame wall board | v12, gen_museum.py | `feature/world` HallOfFame.kt (plaza Hall of Fame board) |
| `Place/Chapel` | 64 x 80 | the chapel building | v18, gen_places.py | **unused** |
| `Place/Region map` | 164 x 132 | the region map (Map app's Region view) | v18, gen_places.py | **unused** |
| `Sign/Health center` | 34 x 15 | health-center sign board, laid over the pack bakery | v19, gen_town.py | **unused** |
| `Sign/Barber shop` | 54 x 19 | barber-shop sign board, laid over the pack arcade | v19, gen_town.py | **unused** |
| `Prop/Trophy` | 16 x 24 | the regional fair trophy | v19, gen_town.py | **unused** |
| `Prop/Founder statue` | 32 x 56 | the founder's statue | v19, gen_town.py | **unused** |
| `Prop/Legacy plaque` | 24 x 24 | a legacy plaque | v19, gen_town.py | **unused** |
| `Prop/Contest table` | 32 x 24 | the festival contest table | v21, gen_emotes.py | map cooperative.tmj; map village-v1.tmj |
| `prop/stall` | 32 x 32 | a market stall with an awning | v22, gen_props.py | `feature/world` FestivalStall.kt (festival stall slots (placeholder art)); map village-v1.tmj |
| `town/jeep-stop` | 32 x 32 | the jeep stop sign and bench | v22, gen_props.py | map quarry.tmj; map village-v1.tmj |
| `town/blacksmith` | 32 x 32 | the blacksmith's forge | v22, gen_props.py | map village-v1.tmj |
| `town/junkshop` | 32 x 32 | the junkshop stand | v22, gen_props.py | map village-v1.tmj |
| `farm/coop-door` | 32 x 24 | the chicken coop door | v22, gen_props.py | map village-v1.tmj |
| `farm/pen-gate` | 32 x 16 | the pig pen gate | v22, gen_props.py | map village-v1.tmj |
| `town/jobs-board` | 32 x 32 | the side-jobs board | v22, gen_props.py | map village-v1.tmj |
| `board/notice` | 16 x 32 | the Village Hall notice board (wall) | v22, gen_props.py | map village-hall.tmj |
| `quarry/rock` | 16 x 16 | a quarry rock node | v22, gen_props.py | `feature/world` Quarry.kt (quarry: rock nodes and the swing effect) |
| `Prop/Food cart` | 32 x 32 | the festival food cart | v25, gen_food_cart.py | `feature/world` Festival.kt (festival day: bunting per festival, food cart, results ribbons); map village-v1.tmj |
| `Prop/Food cart christmas` | 32 x 32 | the food cart dressed for Christmas | v25, gen_food_cart.py | `feature/world` Festival.kt (festival day: bunting per festival, food cart, results ribbons) |
| `Prop/Broken fence` | 16 x 16 | a broken fence decal (fix request) | v26, gen_fix.py | `feature/world` Requests.kt (fix and bring requests: Map app marks, fix decals and effect) |
| `Prop/Broken roof` | 16 x 16 | a broken roof decal (fix request) | v26, gen_fix.py | `feature/world` Requests.kt (fix and bring requests: Map app marks, fix decals and effect) |
| `Prop/Jeweler stand` | 32 x 32 | the jeweler's table with a purple cloth and a sign | v31, gen_jeweler_art.py | `feature/world` Jeweler.kt (traveling jeweler: stand and Gems / Rings tabs) |
| `Cave/Deep rock` | 16 x 16 | the quarry rock, darker (cave floors 21+) | v33, gen_deep_finds.py | `feature/world` Cave.kt (cave floors 21+: rocks) |

## Furniture (5)

| Sprite | Size (px) | What it shows | Drawn by | Where the game uses it |
|---|---|---|---|---|
| `Furniture/Photo frame (small)` | 16 x 16 | a small photo frame (wall) | v13, gen_photo.py | `core/model` FurnitureKind.kt (furniture: house, Decorate, Hardware Store Furniture tab) |
| `Furniture/Photo frame (large)` | 32 x 24 | a large photo frame (wall) | v13, gen_photo.py | `core/model` FurnitureKind.kt (furniture: house, Decorate, Hardware Store Furniture tab); `feature/world` HallPhoto.kt (Village Hall photo card) |
| `Furniture/Pet bed` | 16 x 16 | a round pet bed | v16, gen_family.py | `core/model` FurnitureKind.kt (furniture: house, Decorate, Hardware Store Furniture tab); `feature/world` Ambient.kt (ambient life on the village map) |
| `Furniture/Crib (baby)` | 32 x 24 | a crib with a baby in it | v16, gen_family.py | `core/model` FurnitureKind.kt (furniture: house, Decorate, Hardware Store Furniture tab) |
| `Furniture/Child bed` | 16 x 32 | a single child's bed | v28, gen_child_bed.py | `core/model` FurnitureKind.kt (furniture: house, Decorate, Hardware Store Furniture tab) |

## Items and foods (46)

| Sprite | Size (px) | What it shows | Drawn by | Where the game uses it |
|---|---|---|---|---|
| `Icon/Feed` | 16 x 16 | a sack of animal feed | v3, gen_icons.py | **unused** |
| `Icon/Crab trap` | 16 x 16 | a crab trap | v8, gen_fishing.py | **unused** |
| `Icon/Bait` | 16 x 16 | a bait tin | v8, gen_fishing.py | `feature/world` Cooperative.kt (cooperative counter: Bait tab) |
| `Icon/Quarry pass` | 16 x 16 | the quarry pass card | v9, gen_mining.py | **unused** |
| `Icon/Hard hat` | 16 x 16 | a mining hard hat | v10, gen_cave.py | **unused** |
| `Icon/Lamp` | 16 x 16 | a miner's lamp | v10, gen_cave.py | **unused** |
| `Icon/Support beam` | 16 x 16 | a wooden support beam | v10, gen_cave.py | **unused** |
| `Item/Copper bar` | 16 x 16 | a copper bar (ingot) | v11, gen_smelt.py | **unused** |
| `Item/Iron bar` | 16 x 16 | an iron bar (ingot) | v11, gen_smelt.py | **unused** |
| `Item/Steel bar` | 16 x 16 | a steel bar (ingot) | v11, gen_smelt.py | **unused** |
| `Item/Silver bar` | 16 x 16 | a silver bar (ingot) | v11, gen_smelt.py | **unused** |
| `Item/Gold bar` | 16 x 16 | a gold bar (ingot) | v11, gen_smelt.py | `feature/world` Jeweler.kt (traveling jeweler: stand and Gems / Rings tabs); gift picker Mining tab |
| `Item/Copper ring` | 16 x 16 | a copper ring | v11, gen_smelt.py | `feature/world` Ore.kt (forge: Jewelry tab and Craft section) |
| `Item/Engagement ring` | 16 x 16 | a silver ring with a stone (the simple ring) | v11, gen_smelt.py | `feature/world` Ore.kt (forge: Jewelry tab and Craft section) |
| `Item/Wedding bands` | 16 x 16 | a pair of wedding bands | v11, gen_smelt.py | `feature/world` Ore.kt (forge: Jewelry tab and Craft section) |
| `Cosmetic/Straw hat` | 16 x 16 | a straw hat (set reward) | v12, gen_museum.py | **unused** |
| `Cosmetic/Fishing hat` | 16 x 16 | a fishing hat (set reward) | v12, gen_museum.py | **unused** |
| `Cosmetic/Miner helmet` | 16 x 16 | a miner helmet (set reward) | v12, gen_museum.py | **unused** |
| `Cosmetic/Leather apron` | 16 x 16 | a leather apron (set reward) | v12, gen_museum.py | **unused** |
| `Dish/Fried egg with rice` | 16 x 16 | a plate of fried egg with rice | v14, gen_food.py | `feature/world` Cooking.kt (Kitchen sheet, bag Food tab, gift picker) |
| `Dish/Vegetable stew` | 16 x 16 | a bowl of vegetable stew | v14, gen_food.py | `feature/world` Cooking.kt (Kitchen sheet, bag Food tab, gift picker) |
| `Dish/Grilled fish` | 16 x 16 | a grilled fish on a plate | v14, gen_food.py | `feature/world` Cooking.kt (Kitchen sheet, bag Food tab, gift picker) |
| `Dish/Fruit shake` | 16 x 16 | a glass of fruit shake | v14, gen_food.py | `feature/world` Cooking.kt (Kitchen sheet, bag Food tab, gift picker) |
| `Dish/Chicken soup` | 16 x 16 | a bowl of chicken soup | v14, gen_food.py | `feature/world` Cooking.kt (Kitchen sheet, bag Food tab, gift picker) |
| `Item/Friendship bracelet` | 16 x 16 | a woven friendship bracelet | v15, gen_date.py | `feature/world` Ore.kt (forge: Jewelry tab and Craft section) |
| `Item/Pet treat` | 16 x 16 | a pet treat | v16, gen_family.py | `feature/world` Pets.kt (the pet at home, pet treat row) |
| `Dish/Braised pork` | 16 x 16 | a bowl of braised pork | v24, gen_braised_pork.py | `feature/world` Cooking.kt (Kitchen sheet, bag Food tab, gift picker) |
| `Snack/Halo-halo` | 16 x 16 | a glass of halo-halo | v25, gen_food_cart.py | `feature/world` FoodCart.kt (food cart sheet, bag Food tab) |
| `Snack/Bibingka` | 16 x 16 | a bibingka rice cake on a leaf | v25, gen_food_cart.py | `feature/world` FoodCart.kt (food cart sheet, bag Food tab) |
| `Snack/Pork barbecue` | 16 x 16 | pork barbecue sticks | v25, gen_food_cart.py | `feature/world` FoodCart.kt (food cart sheet, bag Food tab) |
| `Snack/Puto bumbong` | 16 x 16 | puto bumbong (purple rice cake) | v25, gen_food_cart.py | `feature/world` FoodCart.kt (food cart sheet, bag Food tab) |
| `Item/Fine ring` | 16 x 16 | a gold ring with a ruby (the fine ring) | v27, gen_fine_ring.py | `feature/world` Ore.kt (forge: Jewelry tab and Craft section) |
| `Dish/Sweet rice cake` | 16 x 16 | a sweet rice cake | v30, gen_pantry_art.py | `feature/world` Cooking.kt (Kitchen sheet, bag Food tab, gift picker) |
| `Dish/Seafood platter` | 16 x 16 | a seafood platter | v30, gen_pantry_art.py | `feature/world` Cooking.kt (Kitchen sheet, bag Food tab, gift picker) |
| `Item/Coconut milk` | 16 x 16 | a can of coconut milk | v30, gen_pantry_art.py | `feature/world` Pantry.kt (cooperative Pantry rows, chest, gift picker) |
| `Item/Sugar` | 16 x 16 | a bag of sugar | v30, gen_pantry_art.py | `feature/world` Pantry.kt (cooperative Pantry rows, chest, gift picker) |
| `Item/Ruby` | 16 x 16 | a red cut gem | v31, gen_jeweler_art.py | `feature/world` Jeweler.kt (traveling jeweler: stand and Gems / Rings tabs); gift picker Mining tab |
| `Dish/Whole roast pig` | 16 x 16 | a whole roast pig (lechon) on a banana leaf | v32, gen_roast_pig.py | `feature/world` Cooking.kt (Kitchen sheet, bag Food tab, gift picker) |
| `Mined/Gold ore` | 16 x 16 | a rock with gold flecks | v33, gen_deep_finds.py | `feature/world` PhoneCollection.kt (phone Collection app cells) |
| `Mined/Jade` | 16 x 16 | a piece of green jade | v33, gen_deep_finds.py | `feature/world` PhoneCollection.kt (phone Collection app cells) |
| `Mined/Shell fossil` | 16 x 16 | a shell fossil in stone | v33, gen_deep_finds.py | `feature/world` PhoneCollection.kt (phone Collection app cells) |
| `Mined/Fern fossil` | 16 x 16 | a fern fossil in stone | v33, gen_deep_finds.py | `feature/world` PhoneCollection.kt (phone Collection app cells) |
| `Upgrade/Extinguisher` | 16 x 16 | a red fire extinguisher | v34, gen_extinguisher.py | `feature/world` Shops.kt (Hardware Store Tools tab (extinguisher), Scorched chip) |
| `Item/Silver necklace` | 16 x 16 | a silver necklace | v35, gen_crafted_jewelry.py | `feature/world` Ore.kt (forge: Jewelry tab and Craft section) |
| `Item/Jade charm` | 16 x 16 | a jade charm on a cord | v35, gen_crafted_jewelry.py | `feature/world` Ore.kt (forge: Jewelry tab and Craft section) |
| `Item/Ruby ring` | 16 x 16 | a gold ring with a ruby (crafted) | v35, gen_crafted_jewelry.py | `feature/world` Ore.kt (forge: Jewelry tab and Craft section) |

## Characters, life and vehicles (96)

| Sprite | Size (px) | What it shows | Drawn by | Where the game uses it |
|---|---|---|---|---|
| `Pet/Cat` | 16 x 16 | a cat sitting | v16, gen_family.py | `feature/setup` CreateViewModel.kt (character creation: pet choice); `feature/world` Ambient.kt (ambient life on the village map); `feature/world` Pets.kt (the pet at home, pet treat row) |
| `Pet/Dog` | 16 x 16 | a dog sitting | v16, gen_family.py | `feature/setup` CreateViewModel.kt (character creation: pet choice); `feature/world` Ambient.kt (ambient life on the village map); `feature/world` Pets.kt (the pet at home, pet treat row) |
| `vehicle-kariton-right-0-back` | 24 x 16 | the kariton facing right, frame 0, back layer (rider between back and front) | v17, gen_vehicles.py | **unused** |
| `vehicle-kariton-right-1-back` | 24 x 16 | the kariton facing right, frame 1, back layer (rider between back and front) | v17, gen_vehicles.py | **unused** |
| `vehicle-kariton-down-0-back` | 16 x 16 | the kariton facing down, frame 0, back layer (rider between back and front) | v17, gen_vehicles.py | **unused** |
| `vehicle-kariton-down-1-back` | 16 x 16 | the kariton facing down, frame 1, back layer (rider between back and front) | v17, gen_vehicles.py | **unused** |
| `vehicle-kariton-up-0-back` | 16 x 16 | the kariton facing up, frame 0, back layer (rider between back and front) | v17, gen_vehicles.py | **unused** |
| `vehicle-kariton-up-1-back` | 16 x 16 | the kariton facing up, frame 1, back layer (rider between back and front) | v17, gen_vehicles.py | **unused** |
| `vehicle-kariton-icon` | 16 x 16 | the kariton: 16 x 16 HUD chip | v17, gen_vehicles.py | **unused** |
| `vehicle-bicycle-right-0-back` | 32 x 24 | the bicycle facing right, frame 0, back layer (rider between back and front) | v17, gen_vehicles.py | **unused** |
| `vehicle-bicycle-right-0-front` | 32 x 24 | the bicycle facing right, frame 0, front layer (rider between back and front) | v17, gen_vehicles.py | **unused** |
| `vehicle-bicycle-right-1-back` | 32 x 24 | the bicycle facing right, frame 1, back layer (rider between back and front) | v17, gen_vehicles.py | **unused** |
| `vehicle-bicycle-right-1-front` | 32 x 24 | the bicycle facing right, frame 1, front layer (rider between back and front) | v17, gen_vehicles.py | **unused** |
| `vehicle-bicycle-down-0-back` | 16 x 24 | the bicycle facing down, frame 0, back layer (rider between back and front) | v17, gen_vehicles.py | **unused** |
| `vehicle-bicycle-down-0-front` | 16 x 24 | the bicycle facing down, frame 0, front layer (rider between back and front) | v17, gen_vehicles.py | **unused** |
| `vehicle-bicycle-down-1-back` | 16 x 24 | the bicycle facing down, frame 1, back layer (rider between back and front) | v17, gen_vehicles.py | **unused** |
| `vehicle-bicycle-down-1-front` | 16 x 24 | the bicycle facing down, frame 1, front layer (rider between back and front) | v17, gen_vehicles.py | **unused** |
| `vehicle-bicycle-up-0-back` | 16 x 24 | the bicycle facing up, frame 0, back layer (rider between back and front) | v17, gen_vehicles.py | **unused** |
| `vehicle-bicycle-up-0-front` | 16 x 24 | the bicycle facing up, frame 0, front layer (rider between back and front) | v17, gen_vehicles.py | **unused** |
| `vehicle-bicycle-up-1-back` | 16 x 24 | the bicycle facing up, frame 1, back layer (rider between back and front) | v17, gen_vehicles.py | **unused** |
| `vehicle-bicycle-up-1-front` | 16 x 24 | the bicycle facing up, frame 1, front layer (rider between back and front) | v17, gen_vehicles.py | **unused** |
| `vehicle-bicycle-icon` | 16 x 16 | the bicycle: 16 x 16 HUD chip | v17, gen_vehicles.py | **unused** |
| `vehicle-motorcycle-right-0-back` | 36 x 24 | the motorcycle facing right, frame 0, back layer (rider between back and front) | v17, gen_vehicles.py | **unused** |
| `vehicle-motorcycle-right-0-front` | 36 x 24 | the motorcycle facing right, frame 0, front layer (rider between back and front) | v17, gen_vehicles.py | **unused** |
| `vehicle-motorcycle-right-1-back` | 36 x 24 | the motorcycle facing right, frame 1, back layer (rider between back and front) | v17, gen_vehicles.py | **unused** |
| `vehicle-motorcycle-right-1-front` | 36 x 24 | the motorcycle facing right, frame 1, front layer (rider between back and front) | v17, gen_vehicles.py | **unused** |
| `vehicle-motorcycle-down-0-back` | 18 x 24 | the motorcycle facing down, frame 0, back layer (rider between back and front) | v17, gen_vehicles.py | **unused** |
| `vehicle-motorcycle-down-0-front` | 18 x 24 | the motorcycle facing down, frame 0, front layer (rider between back and front) | v17, gen_vehicles.py | **unused** |
| `vehicle-motorcycle-down-1-back` | 18 x 24 | the motorcycle facing down, frame 1, back layer (rider between back and front) | v17, gen_vehicles.py | **unused** |
| `vehicle-motorcycle-down-1-front` | 18 x 24 | the motorcycle facing down, frame 1, front layer (rider between back and front) | v17, gen_vehicles.py | **unused** |
| `vehicle-motorcycle-up-0-back` | 18 x 24 | the motorcycle facing up, frame 0, back layer (rider between back and front) | v17, gen_vehicles.py | **unused** |
| `vehicle-motorcycle-up-0-front` | 18 x 24 | the motorcycle facing up, frame 0, front layer (rider between back and front) | v17, gen_vehicles.py | **unused** |
| `vehicle-motorcycle-up-1-back` | 18 x 24 | the motorcycle facing up, frame 1, back layer (rider between back and front) | v17, gen_vehicles.py | **unused** |
| `vehicle-motorcycle-up-1-front` | 18 x 24 | the motorcycle facing up, frame 1, front layer (rider between back and front) | v17, gen_vehicles.py | **unused** |
| `vehicle-motorcycle-icon` | 16 x 16 | the motorcycle: 16 x 16 HUD chip | v17, gen_vehicles.py | **unused** |
| `vehicle-tricycle-right-0-back` | 44 x 32 | the tricycle facing right, frame 0, back layer (rider between back and front) | v17, gen_vehicles.py | `feature/world` AmbientViews.kt (the tricycle crossing the bridge, built from TRICYCLE_SPRITE) |
| `vehicle-tricycle-right-0-front` | 44 x 32 | the tricycle facing right, frame 0, front layer (rider between back and front) | v17, gen_vehicles.py | `feature/world` AmbientViews.kt (the tricycle crossing the bridge) |
| `vehicle-tricycle-right-1-back` | 44 x 32 | the tricycle facing right, frame 1, back layer (rider between back and front) | v17, gen_vehicles.py | `feature/world` AmbientViews.kt (the tricycle crossing the bridge) |
| `vehicle-tricycle-right-1-front` | 44 x 32 | the tricycle facing right, frame 1, front layer (rider between back and front) | v17, gen_vehicles.py | `feature/world` AmbientViews.kt (the tricycle crossing the bridge) |
| `vehicle-tricycle-down-0-back` | 36 x 32 | the tricycle facing down, frame 0, back layer (rider between back and front) | v17, gen_vehicles.py | **unused** |
| `vehicle-tricycle-down-0-front` | 36 x 32 | the tricycle facing down, frame 0, front layer (rider between back and front) | v17, gen_vehicles.py | **unused** |
| `vehicle-tricycle-down-1-back` | 36 x 32 | the tricycle facing down, frame 1, back layer (rider between back and front) | v17, gen_vehicles.py | **unused** |
| `vehicle-tricycle-down-1-front` | 36 x 32 | the tricycle facing down, frame 1, front layer (rider between back and front) | v17, gen_vehicles.py | **unused** |
| `vehicle-tricycle-up-0-back` | 36 x 32 | the tricycle facing up, frame 0, back layer (rider between back and front) | v17, gen_vehicles.py | **unused** |
| `vehicle-tricycle-up-0-front` | 36 x 32 | the tricycle facing up, frame 0, front layer (rider between back and front) | v17, gen_vehicles.py | **unused** |
| `vehicle-tricycle-up-1-back` | 36 x 32 | the tricycle facing up, frame 1, back layer (rider between back and front) | v17, gen_vehicles.py | **unused** |
| `vehicle-tricycle-up-1-front` | 36 x 32 | the tricycle facing up, frame 1, front layer (rider between back and front) | v17, gen_vehicles.py | **unused** |
| `vehicle-tricycle-icon` | 16 x 16 | the tricycle: 16 x 16 HUD chip | v17, gen_vehicles.py | **unused** |
| `vehicle-multicab-right-0-back` | 48 x 32 | the multicab facing right, frame 0, back layer (rider between back and front) | v17, gen_vehicles.py | **unused** |
| `vehicle-multicab-right-1-back` | 48 x 32 | the multicab facing right, frame 1, back layer (rider between back and front) | v17, gen_vehicles.py | **unused** |
| `vehicle-multicab-down-0-back` | 28 x 32 | the multicab facing down, frame 0, back layer (rider between back and front) | v17, gen_vehicles.py | **unused** |
| `vehicle-multicab-down-1-back` | 28 x 32 | the multicab facing down, frame 1, back layer (rider between back and front) | v17, gen_vehicles.py | **unused** |
| `vehicle-multicab-up-0-back` | 28 x 32 | the multicab facing up, frame 0, back layer (rider between back and front) | v17, gen_vehicles.py | **unused** |
| `vehicle-multicab-up-1-back` | 28 x 32 | the multicab facing up, frame 1, back layer (rider between back and front) | v17, gen_vehicles.py | **unused** |
| `vehicle-multicab-icon` | 16 x 16 | the multicab: 16 x 16 HUD chip | v17, gen_vehicles.py | **unused** |
| `vehicle-jeepney-right-0-back` | 64 x 36 | the jeepney facing right, frame 0, back layer (rider between back and front) | v17, gen_vehicles.py | **unused** |
| `vehicle-jeepney-right-1-back` | 64 x 36 | the jeepney facing right, frame 1, back layer (rider between back and front) | v17, gen_vehicles.py | **unused** |
| `vehicle-jeepney-down-0-back` | 32 x 36 | the jeepney facing down, frame 0, back layer (rider between back and front) | v17, gen_vehicles.py | **unused** |
| `vehicle-jeepney-down-1-back` | 32 x 36 | the jeepney facing down, frame 1, back layer (rider between back and front) | v17, gen_vehicles.py | **unused** |
| `vehicle-jeepney-up-0-back` | 32 x 36 | the jeepney facing up, frame 0, back layer (rider between back and front) | v17, gen_vehicles.py | **unused** |
| `vehicle-jeepney-up-1-back` | 32 x 36 | the jeepney facing up, frame 1, back layer (rider between back and front) | v17, gen_vehicles.py | **unused** |
| `vehicle-jeepney-icon` | 16 x 16 | the jeepney: 16 x 16 HUD chip | v17, gen_vehicles.py | **unused** |
| `vehicle-bangka-right-0-back` | 48 x 16 | the bangka facing right, frame 0, back layer (rider between back and front) | v17, gen_vehicles.py | **unused** |
| `vehicle-bangka-right-0-front` | 48 x 16 | the bangka facing right, frame 0, front layer (rider between back and front) | v17, gen_vehicles.py | **unused** |
| `vehicle-bangka-right-1-back` | 48 x 16 | the bangka facing right, frame 1, back layer (rider between back and front) | v17, gen_vehicles.py | **unused** |
| `vehicle-bangka-right-1-front` | 48 x 16 | the bangka facing right, frame 1, front layer (rider between back and front) | v17, gen_vehicles.py | **unused** |
| `vehicle-bangka-icon` | 16 x 16 | the bangka: 16 x 16 HUD chip | v17, gen_vehicles.py | **unused** |
| `vehicle-motor-bangka-right-0-back` | 56 x 20 | the motor bangka facing right, frame 0, back layer (rider between back and front) | v17, gen_vehicles.py | **unused** |
| `vehicle-motor-bangka-right-0-front` | 56 x 20 | the motor bangka facing right, frame 0, front layer (rider between back and front) | v17, gen_vehicles.py | **unused** |
| `vehicle-motor-bangka-right-1-back` | 56 x 20 | the motor bangka facing right, frame 1, back layer (rider between back and front) | v17, gen_vehicles.py | **unused** |
| `vehicle-motor-bangka-right-1-front` | 56 x 20 | the motor bangka facing right, frame 1, front layer (rider between back and front) | v17, gen_vehicles.py | **unused** |
| `vehicle-motor-bangka-icon` | 16 x 16 | the motor bangka: 16 x 16 HUD chip | v17, gen_vehicles.py | **unused** |
| `char/acc/hat-straw/walk-down` | 256 x 32 (8 frames of 32 x 32) | straw hat as a character layer, walk facing down (8 frames, Cozy People grid) | v20, gen_town.py (v19 sheets cut as layers) | **unused** |
| `char/acc/hat-straw/walk-up` | 256 x 32 (8 frames of 32 x 32) | straw hat as a character layer, walk facing up (8 frames, Cozy People grid) | v20, gen_town.py (v19 sheets cut as layers) | **unused** |
| `char/acc/hat-straw/walk-right` | 256 x 32 (8 frames of 32 x 32) | straw hat as a character layer, walk facing right (8 frames, Cozy People grid) | v20, gen_town.py (v19 sheets cut as layers) | **unused** |
| `char/acc/hat-straw/walk-left` | 256 x 32 (8 frames of 32 x 32) | straw hat as a character layer, walk facing left (8 frames, Cozy People grid) | v20, gen_town.py (v19 sheets cut as layers) | **unused** |
| `char/acc/hat-fishing/walk-down` | 256 x 32 (8 frames of 32 x 32) | fishing hat as a character layer, walk facing down (8 frames, Cozy People grid) | v20, gen_town.py (v19 sheets cut as layers) | **unused** |
| `char/acc/hat-fishing/walk-up` | 256 x 32 (8 frames of 32 x 32) | fishing hat as a character layer, walk facing up (8 frames, Cozy People grid) | v20, gen_town.py (v19 sheets cut as layers) | **unused** |
| `char/acc/hat-fishing/walk-right` | 256 x 32 (8 frames of 32 x 32) | fishing hat as a character layer, walk facing right (8 frames, Cozy People grid) | v20, gen_town.py (v19 sheets cut as layers) | **unused** |
| `char/acc/hat-fishing/walk-left` | 256 x 32 (8 frames of 32 x 32) | fishing hat as a character layer, walk facing left (8 frames, Cozy People grid) | v20, gen_town.py (v19 sheets cut as layers) | **unused** |
| `char/acc/hat-miner/walk-down` | 256 x 32 (8 frames of 32 x 32) | miner hat as a character layer, walk facing down (8 frames, Cozy People grid) | v20, gen_town.py (v19 sheets cut as layers) | **unused** |
| `char/acc/hat-miner/walk-up` | 256 x 32 (8 frames of 32 x 32) | miner hat as a character layer, walk facing up (8 frames, Cozy People grid) | v20, gen_town.py (v19 sheets cut as layers) | **unused** |
| `char/acc/hat-miner/walk-right` | 256 x 32 (8 frames of 32 x 32) | miner hat as a character layer, walk facing right (8 frames, Cozy People grid) | v20, gen_town.py (v19 sheets cut as layers) | **unused** |
| `char/acc/hat-miner/walk-left` | 256 x 32 (8 frames of 32 x 32) | miner hat as a character layer, walk facing left (8 frames, Cozy People grid) | v20, gen_town.py (v19 sheets cut as layers) | **unused** |
| `Life/Bird` | 16 x 8 (2 frames of 8 x 8) | a bird perched | v23, gen_life.py | `feature/world` Ambient.kt (ambient life on the village map) |
| `Life/Bird fly` | 16 x 8 (2 frames of 8 x 8) | a bird flying | v23, gen_life.py | `feature/world` Ambient.kt (ambient life on the village map) |
| `Life/Butterfly` | 16 x 8 (2 frames of 8 x 8) | a butterfly | v23, gen_life.py | `feature/world` Ambient.kt (ambient life on the village map) |
| `Life/Firefly` | 32 x 8 (4 frames of 8 x 8) | a firefly blinking | v23, gen_life.py | `feature/world` Ambient.kt (ambient life on the village map) |
| `Life/Chicken` | 32 x 16 (2 frames of 16 x 16) | a hen pecking | v23, gen_life.py | `feature/world` Ambient.kt (ambient life on the village map) |
| `Life/Window glow` | 8 x 8 | a lit window glow | v23, gen_life.py | `feature/world` Ambient.kt (ambient life on the village map) |
| `Life/Cat asleep` | 16 x 16 | a cat asleep | v23, gen_life.py | `feature/world` Ambient.kt (ambient life on the village map) |
| `Life/Dog asleep` | 16 x 16 | a dog asleep | v23, gen_life.py | `feature/world` Ambient.kt (ambient life on the village map) |
| `Family/Child` | 16 x 24 | a child standing (palette 1) | v29, gen_children.py | `feature/world` Family.kt (children at home) |
| `Family/Child 2` | 16 x 24 | a child standing (palette 2) | v29, gen_children.py | `feature/world` Family.kt (children at home) |
| `Family/Teen` | 16 x 28 | a teen standing (palette 1) | v29, gen_children.py | `feature/world` Family.kt (children at home) |
| `Family/Teen 2` | 16 x 28 | a teen standing (palette 2) | v29, gen_children.py | `feature/world` Family.kt (children at home) |

## Effects (16)

| Sprite | Size (px) | What it shows | Drawn by | Where the game uses it |
|---|---|---|---|---|
| `FX/Rain light` | 64 x 64 | light rain streaks, a tileable overlay | v1, Figma export (v1) | `feature/world` Storms.kt (weather overlay on outdoor maps) |
| `FX/Rain heavy` | 64 x 64 | heavy rain streaks, a tileable overlay | v1, Figma export (v1) | `feature/world` Storms.kt (weather overlay on outdoor maps) |
| `FX/Wind` | 64 x 64 | wind streaks, a tileable overlay | v1, Figma export (v1) | `feature/world` Storms.kt (weather overlay on outdoor maps) |
| `FX/Splash` | 32 x 8 (4 frames of 8 x 8) | a water splash (watering, raindrops) | v1, Figma export (v1) | `feature/world` Feedback.kt (farm effect strips (water, plant, harvest)); `feature/world` StormViews.kt (weather overlay on outdoor maps) |
| `FX/Leaf` | 32 x 8 (4 frames of 8 x 8) | a leaf blown by the wind | v1, Figma export (v1) | `feature/world` StormViews.kt (weather overlay on outdoor maps) |
| `FX/Puddle` | 16 x 16 | a rain puddle on the ground | v1, Figma export (v1) | `feature/world` StormViews.kt (weather overlay on outdoor maps) |
| `FX/Ripple` | 48 x 16 (3 frames of 16 x 16) | a ripple on water | v1, Figma export (v1) | `feature/world` StormViews.kt (weather overlay on outdoor maps) |
| `FX/Drip` | 16 x 12 (4 frames of 4 x 12) | water dripping from a roof edge | v1, Figma export (v1) | **unused** |
| `FX/Dust` | 16 x 16 | a puff of soil dust (hoe hit) | v2, gen_fx.py | **unused** |
| `FX/Seed` | 24 x 8 (3 frames of 8 x 8) | seeds dropping into soil (plant) | v2, gen_fx.py | `feature/world` Feedback.kt (farm effect strips (water, plant, harvest)) |
| `FX/Pop` | 64 x 16 (4 frames of 16 x 16) | a crop popping up (harvest) | v2, gen_fx.py | `feature/world` Feedback.kt (farm effect strips (water, plant, harvest)); `feature/world` Quarry.kt (quarry: rock nodes and the swing effect) |
| `FX/Grain` | 48 x 8 (3 frames of 16 x 8) | grain falling (harvest of grain) | v2, gen_fx.py | **unused** |
| `FX/Sparkle` | 32 x 8 (4 frames of 8 x 8) | a sparkle (item picked up) | v2, gen_fx.py | `feature/world` FindRequests.kt (lost-thing search effect) |
| `FX/Chips wood` | 48 x 16 (3 frames of 16 x 16) | wood chips flying (axe hit) | v2, gen_fx.py | **unused** |
| `FX/Chips stone` | 48 x 16 (3 frames of 16 x 16) | stone chips flying (pickaxe hit) | v2, gen_fx.py | **unused** |
| `FX/Hammer` | 48 x 16 (3 frames of 16 x 16) | a hammer blow (fix done) | v26, gen_fix.py | `feature/world` Requests.kt (fix and bring requests: Map app marks, fix decals and effect) |

## UI: icons, marks and emotes (43)

| Sprite | Size (px) | What it shows | Drawn by | Where the game uses it |
|---|---|---|---|---|
| `Icon/Newspaper` | 16 x 16 | a folded newspaper: the Village Daily app tile | v1, Figma export (v1) | **unused** |
| `Icon/Board` | 16 x 16 | a pinned notice board: the Market board app tile | v1, Figma export (v1) | **unused** |
| `Icon/Coin` | 16 x 16 | a gold peso coin: the Bank app tile | v1, Figma export (v1) | **unused** (tests only: AtlasTest.kt) |
| `Icon/Map` | 16 x 16 | a folded map: the Map app tile | v1, Figma export (v1) | `feature/world` Hud.kt (HUD: context button icon / Refreshed chip) |
| `Icon/Envelope` | 16 x 16 | an envelope: the Messages app tile | v1, Figma export (v1) | **unused** |
| `Icon/Book` | 16 x 16 | a closed book: the Village Guide app tile | v1, Figma export (v1) | **unused** |
| `Icon/Calendar` | 16 x 16 | a calendar page: the Calendar app tile | v1, Figma export (v1) | **unused** |
| `Mark/Birthday` | 7 x 7 | a tiny cake: Calendar day marker | v1, Figma export (v1) | `feature/world` PhoneCalendar.kt (phone Calendar app: day markers) |
| `Mark/Festival` | 7 x 7 | a tiny flag: Calendar day marker | v1, Figma export (v1) | `feature/world` PhoneCalendar.kt (phone Calendar app: day markers) |
| `Mark/Payday` | 7 x 7 | a tiny coin: Calendar day marker | v1, Figma export (v1) | `feature/world` PhoneCalendar.kt (phone Calendar app: day markers) |
| `Mark/Storm` | 7 x 7 | a tiny storm cloud: Calendar day marker | v1, Figma export (v1) | `feature/world` PhoneCalendar.kt (phone Calendar app: day markers); `feature/world` RequestsViews.kt (request cards on the board) |
| `Mark/School` | 7 x 7 | Calendar day marker for school days (D-301) | v1, Figma export (v1) | **unused** |
| `Glyph/Peso` | 8 x 8 | the peso sign (₱) | v1, Figma export (v1) | **unused** |
| `Icon/Door` | 16 x 16 | a door: context button Enter | v3, gen_icons.py | `feature/world` Hud.kt (HUD: context button icon / Refreshed chip) |
| `Icon/Moon` | 16 x 16 | a crescent moon: context button Sleep | v3, gen_icons.py | `feature/world` Hud.kt (HUD: context button icon / Refreshed chip) |
| `Mark/Request` | 16 x 16 | a speech bubble with "!" (a villager has a request) | v3, gen_icons.py | `feature/world` Requests.kt (fix and bring requests: Map app marks, fix decals and effect) |
| `Icon/Ribbon first` | 16 x 16 | a blue rosette with two tails (first place) | v4, gen_festival.py | `feature/world` Festival.kt (festival day: bunting per festival, food cart, results ribbons); `feature/world` PhotoMode.kt (photo mode: poses, stickers, frames) |
| `Icon/Ribbon second` | 16 x 16 | the rosette in silver-cream (second place) | v4, gen_festival.py | `feature/world` Festival.kt (festival day: bunting per festival, food cart, results ribbons) |
| `Icon/Ribbon third` | 16 x 16 | the rosette in bronze (third place) | v4, gen_festival.py | `feature/world` Festival.kt (festival day: bunting per festival, food cart, results ribbons) |
| `Emote/Wave` | 16 x 16 | speech bubble with a waving hand | v6, gen_emotes.py | `feature/world` PhotoMode.kt (photo mode: poses, stickers, frames) |
| `Emote/Laugh` | 16 x 16 | speech bubble with a laughing face | v6, gen_emotes.py | `feature/world` PhotoMode.kt (photo mode: poses, stickers, frames) |
| `Emote/Thumbs up` | 16 x 16 | speech bubble with a thumbs up | v6, gen_emotes.py | `feature/world` PhotoMode.kt (photo mode: poses, stickers, frames) |
| `Emote/Come here` | 16 x 16 | speech bubble with a beckoning hand | v6, gen_emotes.py | `feature/world` PhotoMode.kt (photo mode: poses, stickers, frames) |
| `Icon/Chat` | 16 x 16 | a chat bubble: the chat button | v6, gen_emotes.py | **unused** |
| `Icon/Collection` | 16 x 16 | a book with a star: the Collection app tile | v7, gen_d11_icons.py | **unused** |
| `Icon/Camera` | 16 x 16 | a camera: the Camera app tile | v7, gen_d11_icons.py | **unused** |
| `Icon/Anvil` | 16 x 16 | an anvil (the forge) | v11, gen_smelt.py | **unused** |
| `Icon/Museum` | 16 x 16 | a museum building icon | v12, gen_museum.py | **unused** |
| `Icon/Heart` | 16 x 16 | a red heart | v15, gen_date.py | `feature/world` FamilyViews.kt (start-family card); `feature/world` PhoneCalendar.kt (phone Calendar app: day markers); `feature/world` PhonePeopleViews.kt (phone People app hearts); `feature/world` PhotoMode.kt (photo mode: poses, stickers, frames); `feature/world` TalkViews.kt (talk box hearts) |
| `Icon/School` | 16 x 16 | a school building icon | v19, gen_town.py | **unused** |
| `Icon/Health` | 16 x 16 | a health-center icon (cross) | v19, gen_town.py | **unused** |
| `Icon/Bank` | 16 x 16 | a bank icon | v19, gen_town.py | **unused** |
| `Icon/Restaurant` | 16 x 16 | a restaurant icon (plate and cutlery): context button Cook | v19, gen_town.py | `feature/world` Hud.kt (HUD: context button icon / Refreshed chip) |
| `Icon/Repair` | 16 x 16 | a repair icon (hammer): context button Fix | v19, gen_town.py | `feature/world` Hud.kt (HUD: context button icon / Refreshed chip) |
| `Icon/Barber` | 16 x 16 | a barber icon (scissors) | v19, gen_town.py | **unused** |
| `Icon/Statue` | 16 x 16 | a statue icon | v19, gen_town.py | **unused** |
| `Icon/Trophy` | 16 x 16 | a trophy icon | v19, gen_town.py | **unused** |
| `Icon/Plaque` | 16 x 16 | a plaque icon | v19, gen_town.py | **unused** |
| `Emote/Love` | 16 x 16 | speech bubble with a heart (gift loved) | v21, gen_emotes.py | `feature/world` RequestsViews.kt (request cards on the board); `feature/world` Talk.kt (gift reaction emote over a villager) |
| `Emote/Smile` | 16 x 16 | speech bubble with a smile (gift liked) | v21, gen_emotes.py | `feature/world` Talk.kt (gift reaction emote over a villager) |
| `Emote/Flat` | 16 x 16 | speech bubble with a flat face (gift neutral) | v21, gen_emotes.py | `feature/world` Talk.kt (gift reaction emote over a villager) |
| `Emote/Frown` | 16 x 16 | speech bubble with a frown (gift disliked) | v21, gen_emotes.py | `feature/world` Talk.kt (gift reaction emote over a villager) |
| `Icon/Refreshed` | 8 x 8 | a teal leaf with a small up arrow: the Refreshed chip (stands in for Sick too) | v25, gen_food_cart.py | `feature/world` Hud.kt (HUD: context button icon / Refreshed chip) |
