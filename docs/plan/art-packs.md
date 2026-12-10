# Art: pack art only (Nhick, 2026-12-10)

Nhick: drawn-by-us art ("our art", made by the `docs/design/tools/gen_*.py` scripts) doesn't fit the purchased packs.
From now on every sprite comes from the packs: the closest pack sprite, or a near one reused (another colour, a
similar object), never a new drawing. The rule is in CLAUDE.md ("Art direction") and `.claude/agents/art-dev.md`.
These tickets go before the sprint tickets (Nhick's ordering rule: his own asks first).

The packs are rich in exactly what the our-art sheets drew: items and foods (farm `ui/items.png`, town
`items_inventory.png`, fishing `Fish Forage Items/`, the winter and summer globals), furniture (`town/interior`,
`interior-free`), props and signs (`town/tiles`, `farm/tiles`, summer, winter), building parts (`farm/Buildings`).

## CTL-975 — Inventory of our-art sprites (dev)

List every sprite in the latest `docs/design/atlas/our-art-vN.json` in `docs/plan/art-packs-inventory.md`, one row
each: sprite name, size in px, what it shows (from its name and the gen script that drew it), and where the game uses
it (grep the code, the sprite lists and the maps: file and screen). Group the rows: world props, furniture, items
and foods, characters and life, UI. Nothing else changes: no art, no code. Done when every our-art sprite has a row.

## CTL-976 — Pick the pack sprite for each one (PO)

The PO (who can open the packs) fills a "pack sprite" column in the inventory: pack, file and rectangle of the
closest pack sprite, or "reuse <other sprite name>" when a near one already in the atlas fits. Blocked on the PO until
CTL-975 is done.

## CTL-977 — Switch the atlas to the pack sprites (dev)

For every inventory row with a pack sprite: add the sprite under the same name to `sprites.json` /
`interior-v1.json` (pack, file, rect from the inventory), and remove it from the our-art list, so no code changes.
When no our-art sprite is left in use, the atlas build stops reading our-art (keep the old PNGs in git, unused).
Screenshots before and after of the screens that show them (headless, as the PO rule says). Done when the atlas has
no our-art sprite in use and the build passes.

**PO, 2026-12-10: in parts.** CTL-976 fills the inventory's "Pack sprites picked" section part by part, so CTL-977
switches what is picked now (part 1: items, foods, rings, pets, carts, the jeep stop, some icons) and a later ticket
(CTL-977b) the rest. Notes for part 1:
- New pack keys: `fishing`, `winter` and `summer` join `farm` and `town` in the lists' `sources` (the maps already use
  `fishing` and `summer`; if the build's packs directory has no `winter`, end BLOCKED naming it, don't guess).
- A pick of another size than the our-art sprite: draw it at its own size; where a screen lays it in a 16 x 16 slot
  (item cells, the bag, the gift picker) all part 1 items are 16 x 16. The jeep stop and the food carts are map art,
  drawn where the map object stands (anchored at the object's bottom centre as now); if a test pins their size,
  update the test.
- "reuse X" rows: the same pack rect under the row's own name (the code names stay).
- `FX/*` stays our art (no pack has effects). The our-art list keeps only the rows not yet picked.
- Done for part 1 when every part 1 row draws from a pack and the build passes; screenshots of the bag's Food tab,
  the Kitchen, the forge's Jewelry tab, the jeweler and the pet at home, before and after.

**PO, 2026-12-10 19:00: part 2.** CTL-977b switches the inventory's "Part 2" rows the same way (after CTL-977, same
rules); CTL-977c the rows of part 3 once the PO picks them. Notes for part 2:
- New pack key `nature` (`nature full/`); if the build's packs directory lacks it, end BLOCKED naming it.
- Map props (stall, junkshop, forge, coop door, pen gate, contest table, jeweler stand, Hall of Fame) draw at their pack
  size, anchored at the object's bottom centre as now; the map objects stay where Nhick put them (no map edits).
- Strips whose frames grow from 8 to 16 px (birds) and the firefly's single frame: change only the frame width / count
  constants beside their draw code, and the tests that pin them.
- The child bed and the crib reuse the bed: screenshot the house with a child and a baby; if a piece overhangs a
  wall or the door path, say so in the PR (no new art, no footprint change).
- Done when every part 2 row draws from a pack and the build passes; screenshots of the plaza on a festival day
  (bunting, stalls, jeweler, contest table, Hall of Fame), the quarry rocks, a deep cave floor, the house with frames,
  pet bed, child bed and crib, and the village with birds and chickens, before and after.

## Maps

Old atlas pictures on `village-v1` that were our art (world props since our-art v22) are replaced by Nhick in the
studio, with pack pieces; agents don't touch maps (CTL-913).
