# Sprint 19: village life, part 11 (M3): photo mode, the album, photos in the village

Written 2026-12-09 by the PO check-in (the gap check is in [GAPS.md](GAPS.md), round of 2026-12-09, sixth). Photo
mode (D-1203) and its uses in the village (D-1204) give every day a small thing to do (a shot of the harvest, the
festival, a friend) and money a new use (framed photos on the wall). They follow sprint 18's CTL-949.

Sources: the design doc's "Photo mode" (decided), D-1203 and D-1204 ([design-12.md](design-12.md); their PO decisions
are kept). Decisions: [DECISIONS.md](DECISIONS.md), rows of 2026-12-09 for CTL-950–955 (the rules below restate them;
DECISIONS wins on a conflict). Status lives in [../STATUS.md](../STATUS.md).

Every ticket is Linux-buildable. Figma: page "Photo mode (D-1203)" (nine phone frames: opening it, framing, the four
tabs, the shutter card, the album, a photo, saving) and page "Photos in the village (D-1204)" (the contest entry and
results, the Daily's reader photo, Frame it, Decorate with a frame). Art exists: `Icon/Camera` and
`Furniture/Photo frame (small)` / `(large)` (our-art since v13); stickers reuse `Icon/Heart`, the D-1004 emotes, the
ribbons and the parol; nothing new to draw. Screenshots headless, Light and Dusk, portrait and landscape (CTL-872).

Rules for the whole sprint (as sprints 9 to 18):
- **Offline only.** Group photos (servers) wait for the server (M6); nothing here sends or receives over a network.
- **Brains never take, enter, send or frame photos.** No bot's play changes: each engine PR says the 30-day report and
  the world checks are unchanged.
- **The engine holds only a photo's metadata**, never pixels: the contest and the Daily read metadata, so they stay
  deterministic. Pixels are a PNG per photo in the save slot (`slot-N/photos/<id>.png`, core:saves `PhotoStore`,
  through a core:data `PhotoRepository`; features never touch core:saves). A missing file shows the frame sprite's own
  scene (framed) or a blank card "Photo missing" (album); never a crash.
- Photo numbers go in **one** new nested group, `Tunables.photos` (`PhotoTunables`): `CONSTRUCTOR_SLOTS_LEFT` 3 → 2
  with CTL-950 only. Save versions in build order: CTL-950 50, CTL-951 51, each with its migration test.
- **No map changes.** Every line of text ≤ 70 characters, English, sentence case. Words live in core:ui.
- Out of scope: group photos, Mika's photo walk heart event, photos as reporter evidence (D-1404's), the museum.

## CTL-950: Photos in the engine: the album and framed photos

D-1203, D-1204; DECISIONS 2026-12-09 (CTL-950–955).

- **Metadata** (`Photo` in core:sim): `id` ("photo-N", from a per-player counter), `day`, `clock`, `map` (map id),
  `place` (the `places` name it was taken in, or null), `festival` (the festival's name when taken on a festival day
  from the carts' opening (12:00) on the village map, else null), `people` (ids in the shot: players, villagers,
  children, the pet as "pet"; the screen sends them), `frame` (`PhotoFrame`: NONE, PLAIN, BUNTING, plus FESTIVAL
  offered only on a festival day), `filter` (`PhotoFilter`: NONE, SEASON, OLD), `stickers` (count, 0..8).
- **`Player.album`**: the player's photos, oldest first, at most `PhotoTunables.albumMax` (500).
- **`TakePhoto(photo fields)`**: no clock, no stamina (photo mode stops the clock offline). Refusals (`photoRefusal`):
  `AlbumFull`, `InvalidPhoto` (stickers out of range, FESTIVAL frame off a festival day, a person id that isn't a
  player, villager, child of the player or "pet"). Outcome carries the new id so the screen names its PNG.
  **`DeletePhoto(id)`**: `NoSuchPhoto`; a photo that is framed or entered in today's contest or this week's Daily is
  refused (`PhotoInUse`).
- **Framing** (D-1204): **`FramePhoto(id, size)`** (`FrameSize.SMALL` ₱150, `LARGE` ₱400, `PhotoTunables`, after
  inflation; `MoneyFlow.FURNITURE`, a sink and a want; no place needed: ordered from the album; refusals
  `NoSuchPhoto`, `NotEnoughCash`, `FramedAlready` for the same photo and size). The frame arrives in the furniture box
  the next morning (OVERNIGHT_JOBS): `FurnitureKind.PHOTO_FRAME_SMALL` (1 × 1) / `PHOTO_FRAME_LARGE` (2 × 1), sprites
  `Furniture/Photo frame (small)` / `(large)`, never sold at the Hardware Store. A frame remembers its photo:
  `Furnishings.framed: List<FramedPhoto(frameId, size, photoId, placement?)>` beside the box counts (keep the box map
  for every other kind).
- **Wall pieces:** `FurnitureKind.onWall` (the two frames). They are placed only on the room's back wall: `tileY` =
  the row above the room's first floor row, every footprint column above a floor tile and not above the door's column;
  they never block walking or paths (`KeepDoorPath` etc. ignore them), never overlap another wall piece
  (`SpotTaken`), and floor pieces never refuse because of them. New refusal `WallOnly` for a frame on the floor and a
  floor piece on the wall. A house upgrade's night moves frames by tile like the rest (the box when they don't fit).
- Net worth counts a frame at its price, like furniture.
- **Save 50:** empty albums, no frames, photo tunables at their defaults.

**Acceptance criteria**
- [ ] Tests: TakePhoto's refusals and the album cap; delete and PhotoInUse; FramePhoto's price after inflation, the
  frame in the box next morning with its photo id; WallOnly both ways; a frame never blocks a floor placement or a
  path; an upgrade moving a frame; the migration; `CONSTRUCTOR_SLOTS_LEFT` 2.
- [ ] The PR states the 30-day report and the world checks are unchanged (brains never photograph).

## CTL-951: The photo contest and the reader's photo in the engine

Depends on CTL-950. D-1204; DECISIONS 2026-12-09 (CTL-950–955).

- **The photo contest** at every festival (economy events on, not cancelled by a landed typhoon or super typhoon,
  like `foodCartsToday`), beside the festival's own contest, 12:00 to 18:00 at the same table.
  **`EnterPhoto(photoId)`**: free, one a player a festival; only a photo whose `festival` is today's. Refusals
  `NoContestToday`, `ContestCancelled`, `ContestClosed`, `AlreadyEntered`, `NotTodaysFestival`, `NoSuchPhoto`.
  `GameState.photoEntries` (today's), cleared each night.
- **Score** (`photoScore(state, player, photo)`, metadata only, previewable): festival in the shot 30; 6 a person up
  to 5 people (30); frame FESTIVAL 20, BUNTING 14, PLAIN 6; filter SEASON 6, OLD 4; plus a roll 0..10 from its own
  stream (world seed, day, player, photo id). Max 96.
- **Judged** in the night's CONTESTS step only when a human entered: Mika enters with 40..80 from the world seed and
  the day (the villager photographer; only while present); ranked by score, ties to the earlier entry. Prizes ₱500 /
  ₱250 / ₱100 out of the Village Fund in CASH_FLOWS after the main contest's (what it holds; `MoneyFlow.CONTEST_PRIZE`,
  `FundLine.CONTEST_PRIZES`), reputation 3 / 2 / 1, a Ribbon each. `NightSummary.photoContest` (the ContestResult
  shape), notice `PHOTO_CONTEST_RESULTS` from VILLAGE_HALL.
- **The winning photo hangs at the Village Hall** until the next festival's results: `GameState.hallPhoto`
  (playerId, photoId, festival, day), or Mika's (photoId null). A player's winning photo can't be deleted while it
  hangs (`PhotoInUse`).
- **The reader's photo** (the Village Daily): **`SendToDaily(photoId)`**, one a player a week (Monday to Saturday; the
  week's entry can be replaced until Friday's night), no place needed. Refusals `NoSuchPhoto`, `DailyClosed`
  (Saturday or Sunday). Friday night (CASH_FLOWS) the editor picks one of the week's entries, weighted by
  `photoScore` + 10, from its own stream (world seed, the week); the pick gets ₱200 (`PhotoTunables.readerPhotoPesos`,
  inflated; `MoneyFlow.READER_PHOTO`, a faucet) and `GameState.readerPhoto` (playerId, photoId, day = Saturday) for the
  Saturday paper; notice `READER_PHOTO_PICKED`; the rest get nothing and no notice. Entries clear after the pick.
- Numbers in `PhotoTunables`: prizes, fiesta × `fiestaPrizePercent` 200 as the main contest, reputation, scoring
  weights, Mika's band, the Daily's pay. **Save 51:** no entries, no hall or reader photo, tunables at defaults.

**Acceptance criteria**
- [ ] Tests: entering and every refusal; photoScore's parts and the roll's stream; judging only with a human entrant;
  Mika's entry; prizes from the Fund (a short Fund pays best first); the hall photo replaced at the next festival and
  PhotoInUse; the Daily's one-a-week rule, the Friday pick, ₱200 after inflation, the notice; the migration.
- [ ] The PR states the 30-day report and the world checks are unchanged.

## CTL-952: Photo words (text)

Depends on CTL-950, CTL-951. core:ui `PhotoTexts.kt`, as FestivalTexts / NewsTexts.

- Photo mode: the chip ("Clock stopped · 09:40"), the tab names (Pose, Filter, Frame, Stickers), filter names (None,
  the season's: "Dry sun", "Rainy", "Typhoon", "Cool"; "Old"), frame names (None, Plain, Bunting, the festival's
  "Fiesta frame" / "Christmas frame" / by festival), "Saved to your album.", "Album full: delete a photo first."
- The album: season headers ("Dry · Year 1"), a photo's line ("At the farm · with Mara, Jun and Nita": places by
  name, people by name, "and N more" past three; "Just you" when nobody), the Mark chip's words, the delete question,
  "Photo missing".
- Framing: "Frame it", "Small · ₱150", "Large · ₱400", "Framed overnight by the Hardware Store.", the morning line
  "Your framed photo is in your furniture box.", "Framed photos hang on walls only.".
- The contest: the rule (D-1204's text), an entry's details ("10:20 at the plaza · 4 people · Bunting frame"), the
  results words, the hall line "Winning photo, Fiesta · by Juan" (and Mika's).
- The Daily: "Send to the Village Daily", its rule, "Reader's photo", the credit ("Harvest at the farm, by Juan.
  ₱200 paid."), the notices' texts for `PHOTO_CONTEST_RESULTS` and `READER_PHOTO_PICKED`.
- Saving: "Saved to your phone's photos.", the iOS declined line ("Allow Cute Town Life in Settings, Photos."),
  the iOS purpose string (for Info.plist's `NSPhotoLibraryAddUsageDescription`, written by CTL-954).

**Acceptance criteria**
- [ ] Tests: every line ≤ 70 characters; the people line's three cases; a frame name per festival in
  `Calendar.festivals`; each notice kind has a text.

## CTL-953: Photo mode on screen

Depends on CTL-950, CTL-952. D-1203's frames.

- **Camera** is the phone's eleventh tile (`PhoneApp.Camera`, `Icon/Camera`); opening it closes the phone and enters
  photo mode (`WorldUiState.photo: PhotoModeUi`; holdsWalking; no pause menu over it; the VM sends no engine action
  while it is open, so the clock stops). Desktop: P opens it too.
- The HUD, hotbar, joystick and name tags hide; the chip at the top; cream corner brackets; drag to pan within the map
  you stand on (clamped like `cameraOrigin`), pinch or **1x / 2x / 3x** to zoom; mouse drag and wheel on desktop;
  **x** / Esc closes; **Hide** hides the controls until a tap. Camera offset and zoom stay in Compose state.
- The panel: **Pose** (stand, wave, laugh, thumbs up, come here: the D-1004 emote over your character), **Filter**
  (None, the season's, Old: a colour matrix), **Frame** (None, Plain, Bunting; the festival frame only on a festival
  day), **Stickers** (heart, star, ribbon, parol, thumbs up: tap to place, drag, pinch to size, drag to the bin; at most
  8). Tab on desktop cycles tabs, Space is the shutter.
- **The shutter:** render the framed area off-screen at 2× the screen's pixels with integer scaling (a
  `GraphicsLayer` → `ImageBitmap`), filter, then frame and stickers on top; PNG bytes via an expect/actual encoder in
  core:render; `TakePhoto` with the metadata (people = every actor whose foot tile is inside the shot), then
  `PhotoRepository.save(slot, id, png)`. White flash, then the card: the photo, "Saved to your album.", **Take
  another**, **Album** (CTL-954 fills it; until then Album is Disabled "Coming soon").
- **Errors:** AlbumFull's words on the card; a failed file write deletes the metadata again (DeletePhoto) and toasts.

**Acceptance criteria**
- [ ] VM tests: opening and closing, no action sent while open, each tab's state, sticker limit, the shutter's
  TakePhoto metadata (people in and out of the shot, the festival frame only on a festival day), AlbumFull.
- [ ] A core:data test of PhotoRepository on okio's FakeFileSystem (save, read, delete, missing file).
- [ ] Screenshots: photo mode with the Pose and Stickers tabs, the shutter card; Light and Dusk, portrait and
  landscape.

## CTL-954: The album, saving to the phone, Frame it and the Daily

Depends on CTL-951, CTL-953. D-1203's album frames, D-1204's Frame it and Daily frames.

- The Camera app's **Album** tab (in photo mode's panel and from the shutter card): photos grouped by season and year,
  three a row, newest first; a tap opens the photo with its line (CTL-952), **Mark** On / Off (a small "Cute Town Life"
  in the corner of saved and shared copies; a device setting in `DeviceSettings.photoMark`, default On), **Save**,
  **Share**, **Frame it** (Small / Large with the price; Disabled with the engine's refusal), **Send to the Village
  Daily** (Disabled "One a week" / "Sent this week"), **Enter the photo contest** only on a festival day for today's
  festival photos (sends EnterPhoto). Long-press (right-click on desktop) asks, then DeletePhoto and the file.
- **Saving and sharing** (expect/actual in core:ui, `rememberPhotoSaver`): Android MediaStore (Pictures/Cute Town
  Life, no prompt) and the share sheet through a FileProvider; iOS `PHPhotoLibrary` add-only (asked on the first Save;
  `NSPhotoLibraryAddUsageDescription` in `iosApp/iosApp/Info.plist`, not `iosApp/Configuration/`) and
  `UIActivityViewController`; desktop: a save file dialog, no Share. Declined on iOS: the CTL-952 line.
- The phone home's Camera tile shows the newest photo small once the album has one.

**Acceptance criteria**
- [ ] VM tests: grouping, the photo line, Mark stored, Frame it and its refusals, Send to the Daily's states, the
  contest button only on a festival day, delete asks and removes metadata and file.
- [ ] Screenshots: the album, a photo open, Frame it; Light and Dusk, portrait and landscape.
- [ ] The PR says the iOS actual compiles only in the manual iOS job and lists what Nhick checks on a device (the
  permission prompt, the gallery, the share sheet) under "Device checks for Nhick".

## CTL-955: Photos in the village on screen

Depends on CTL-951, CTL-954.

- **The contest table** (the festival's `use: contest`): the contest sheet gets a second tab **Photo contest**: the
  rule, today's festival photos to pick from with their details and `photoScore`'s preview hidden (only "Your photo is
  entered"), **Enter** → EnterPhoto; the results card after the main contest's results card (same pattern); the night
  summary's prize line.
- **The Village Hall** shows `hallPhoto`: the Hall's records shelf object gets a **Look** verb only while one hangs:
  a card with the photo (the player's PNG; Mika's shows `Furniture/Photo frame (large)`'s scene) and the hall line.
  No map change: the existing `use: fund` shelf gains the second verb through the context menu order (Fund first).
- **The Village Daily** on Saturday opens with **Reader's photo**: the picture and its credit; the morning card's line
  when it's yours.
- **Framed photos at home:** the box lists each frame with its photo small; Decorate shows the back-wall row as the
  only green spots for a frame (CTL-950's rule), the player's photo drawn inside the frame's picture area (nearest
  neighbour); a missing file shows the sprite's scene.

**Acceptance criteria**
- [ ] VM tests: the contest tab's states (no festival photo today, entered, closed), the results card order, Look only
  while a photo hangs, the Saturday paper with and without a reader photo, Decorate's wall spots.
- [ ] Screenshots: the photo contest tab, the results card, the Daily's reader photo, a framed photo on the wall;
  Light and Dusk, portrait and landscape.
