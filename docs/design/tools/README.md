# docs/design/tools

Scripts that draw **our art** (`gen_*.py` that write `docs/design/atlas/our-art-vN.png` / `.json`) are still how
art-dev adds a sprite: read the latest our-art sheet, write the next version.

Scripts that write **maps** (`docs/design/maps/*.tmj`: gen_village, gen_interior, gen_quarry, gen_water, gen_board,
gen_jobs, gen_ore, gen_animals, gen_contest, gen_fix_spots, gen_food_cart_map, gen_hall_aisle, gen_neighbours,
gen_schedules, gen_villagers) are **history since CTL-913**: Nhick lays out every map by hand in the web studio, and
running one would overwrite his design. Keep them to read how a map came to be; never run them. A ticket that needs
something new on a map adds the need in feature:world's `MapNeeds.kt` and drops one `placeholder=true` game object
(CLAUDE.md "Maps are hand-made").
