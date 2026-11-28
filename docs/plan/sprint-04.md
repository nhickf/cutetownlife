# Sprint 4 (draft): the world on screen, part 1 (starts M2)

**Status: draft.** Only the tickets the design track already knows are here; the PO writes the rest of the sprint
(world renderer, player movement, HUD wiring) when sprint 3 closes. Status lives in [../STATUS.md](../STATUS.md).

## CTL-401: Sprite atlas: build it from the packs, fetch it into the app

The design track (D3) left the inputs for the art pipeline: `docs/design/atlas/sprites.json` (pack sprites: pack,
file, rectangle), `docs/design/atlas/our-art-v1.json` (our own art sheet), `docs/design/tools/wet_terrain.py` (the
wet terrain recipe) and the village map `docs/design/maps/village-v1.tmj`. Decided in D3: **the atlas lives on
Drive, not in git** (`Apps/Farming Sim/Assets/Atlas/vN/`); the repo pins which version the app uses.

**Part 1: the atlas builder (`tools/atlas`, JVM, no UI deps, like `tools/sim-bots`)**
- Inputs: `--packs <dir>` (the unzipped packs, e.g. a local copy of Drive `Packs (raw, never share)`), `--our-art
  <png>` (Drive `Our art (icons, FX)/our-art-v1.png`), and the JSON files above from the repo. Output: `--out <dir>`.
- Output, all in one version folder:
  - `atlas.png`: every sprite from `sprites.json` and `our-art-v1.json`, shelf-packed (sorted by height then name),
    1 px transparent gap, power-of-two size, at most 2048 x 2048.
  - `atlas.json`: `{ version, sprites: { name: { x, y, w, h, frames?, frameMs?, tileable? } } }`; names exactly as
    in the inputs (`house/player`, `FX/Rain heavy`, `Icon/Calendar`…).
  - `farm-terrain.png` (the Cozy Farm terrain sheet as is, for the map's tile layer) and `farm-terrain-wet.png` (the
    same sheet through the wet recipe, ported to Kotlin: dirt × 0.86 with +6 blue, grass × 0.95, the sheen
    diagonal), same size and tile numbers.
  - `manifest.json`: file names, sizes and SHA-256 of each file, and the input versions.
- **Deterministic:** the same inputs give byte-identical files (no timestamps in PNG metadata).
- The builder never writes into the repo; the PO uploads the output folder to Drive as `Atlas/vN`.

**Part 2: fetching the atlas into the app**
- `gradle/atlas.properties` (committed): `atlas.version=1` and the manifest's SHA-256.
- Gradle task `:composeApp:fetchAtlas`: copies the pinned version from `CTL_ATLAS_DIR` (a local folder, e.g. Drive
  for desktop's `Atlas/`) into the app's resources under `files/atlas/`, verifies every SHA-256 against the
  manifest, and fails with a clear message on a missing folder or a mismatch. The copied files are git-ignored.
- Builds and unit tests without `CTL_ATLAS_DIR` still pass: the app falls back to a placeholder (coloured
  rectangles with the sprite name) so CI and new machines work. Downloading in CI (a Drive credential as a secret)
  is a later ticket, before the first store build.

**Rules**
- Never commit pack art or anything made from it (the atlas, the wet sheet, previews). `.gitignore` covers
  `**/files/atlas/` and `tools/atlas/build/`.
- Tests use small fixture images drawn in the test, never pack files.

**Acceptance criteria**
- [ ] Running the builder twice on the same inputs gives identical SHA-256 for every output file.
- [ ] Every name in `sprites.json` and `our-art-v1.json` is in `atlas.json` with the same size; no two rectangles
      overlap; the atlas is at most 2048 x 2048.
- [ ] `farm-terrain-wet.png` has the same size as the source; a fixture dirt pixel and grass pixel come out at the
      recipe's values.
- [ ] `fetchAtlas` copies and verifies the pinned version; a changed byte fails with the file name; no
      `CTL_ATLAS_DIR` skips with a warning and the placeholder is used.
- [ ] `git status` stays clean after a build with the atlas fetched.
