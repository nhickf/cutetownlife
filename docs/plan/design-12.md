# Design sprint D12: collections and photos

The long game needs things to chase besides money. (Planned as D11, renumbered D12 because D11 is fishing and mining.) The design doc gives two (decided, Player experience and Content
unlocks): a **collection book** of every crop, fish, ore, gem, fossil and dish you find, with a silver and a gold page
for each, completing a set for a small permanent bonus; a **village museum** at the library (a town project, Nora
curates) where donated sets give cosmetics and reputation, and a **Hall of Fame** at the plaza; and **photo mode** from
the phone (the HUD hides and the clock stops, pan and zoom, poses, seasonal filters, frames and stickers, an album, the
phone's gallery and the share sheet, group photos, a festival photo contest, the Village Daily front page). Same loop:
one Figma page per ticket, notes under "D-120x result", one PR per ticket into `develop`.

| Id | Deliverable | Status |
|---|---|---|
| D-1201 | The collection book: the phone app, the pages by kind (crops, fish, mined, dishes), an entry (where, seasons, price, quality pages), what a not-found entry shows, the first-find card, a set complete and its bonus | done (PR #113, [Figma](https://www.figma.com/design/ZFzvCc8FGXAENkQCSLPba2), page "Collections (D-1201)") |
| D-1202 | The village museum and the Hall of Fame: the museum project, donating, the sets and their rewards, Nora at the museum, the museum room, the plaques wall at the plaza | done ([Figma](https://www.figma.com/design/ZFzvCc8FGXAENkQCSLPba2), page "Museum + Hall of Fame (D-1202)"; PR #121) |
| D-1203 | Photo mode: opening it, framing (pan, zoom), poses and emotes, filters, frames and stickers, the shutter, the album app, saving to the phone and sharing | done ([Figma](https://www.figma.com/design/ZFzvCc8FGXAENkQCSLPba2), page "Photo mode (D-1203)"; PR #123) |
| D-1204 | Photos in the village: group photos on a server, the festival photo contest, a photo on the Village Daily's front page, photos as furniture (a frame on the wall) | done ([Figma](https://www.figma.com/design/ZFzvCc8FGXAENkQCSLPba2), page "Photos in the village (D-1204)") |

**Order:** D-1201, D-1202, D-1203, D-1204.

## D-1201 result (done)

Figma page **Collections (D-1201)** (one section): two new icons (our own art, `our-art-v7`), the phone home with the
**Collection** app, the book on the Crops page, an entry, the Fish page with an entry not found yet, the first-find
card, and a set complete. All phone 2x.

- **The app:** **Collection** joins the phone home (`Icon/Collection`, "New" when something was added since you last
  looked). It uses the phone's sheet like the other apps (D-202).
- **Pages by kind:** four tabs, **Crops**, **Fish**, **Mined** (ores, gems and fossils) and **Dishes**, matching the
  design doc's list. Each page:
  - the set at the top ("Crop log · 5 of 24", a bar, and what completing it gives);
  - a grid of slots, five a row. A found entry shows its icon and a dot for your best quality (silver or gold); a
    not-found one shows "?". The page scrolls.
- **An entry** (tap a found slot): the icon at 2x, the name, what it is ("Crop · 9 days to grow"), when you first
  found it, the facts (seasons, today's wholesale range, how much you have grown, caught or found), the three
  **quality pages** (Normal, Silver, Gold; found or not yet) and its museum state (D-1202).
- **Not found yet** (PO decision): tapping a "?" shows where it lives and what it needs (the design doc's fish table:
  "Coast and pier · needs the fishing pier"), never its name or picture, so the book guides without spoiling. The
  legendary fish shows only "???".
- **First find:** a Positive toast ("New in your book: Milkfish") and, the first time only, a small card for 3
  seconds with the icon, where and its size or quality, and the set count ("Fish log 2 of 7"); tapping it opens the
  page. It never pauses play.
- **Set complete** (PO decision on the bonuses; the design doc says only "a small permanent bonus"; all are Tunables
  starting values):

  | Set | Bonus |
  |---|---|
  | Crop log | seeds 5% cheaper at the seed shop |
  | Fish log | rare fish chance +5% (adds to the Fisher's perk) |
  | Mined log (ores, gems, fossils) | +10% ore from each rock |
  | Dish log | meals restore 10% more stamina |

  A card says it once ("Crop log complete! … From now on seeds cost 5% less"). Gold pages for a whole set give a Hall
  of Fame plaque (D-1202).
- **Where things count:** the design doc's Discovery layer: fish, ores, gems, fossils and rare crops unlock by finding
  one first, personal per player (multiplayer too). The book carries over to the next generation (design doc).
- **Art:** `our-art-v7.json` = v6 plus a row at y 168: `Icon/Collection` (a green book with a gold star) and
  `Icon/Camera` (for D-1203), 16 x 16, drawn by `docs/design/tools/gen_d11_icons.py`; the PNG is on Drive in `Our art
  (icons, FX)`. Code-drawn: AI-made for the store question.
- **Dev notes:**
  - The book is per player state: for each item id, the first-found day and the best quality found. It is saved
    with the world, not computed from inventory history.
  - A find counts when the item enters your bag from a harvest, catch, mining or cooking, not from buying or a trade
    (so the book can't be bought).
  - Set bonuses are Tunables read where they apply (seed price, rare-fish roll, ore yield, meal stamina).
  - The catalog needs `collection` (crop, fish, mined, dish) on items, and `hint` text for not-found entries.
- **Placeholders:** fish have no icons yet (the fishing pack's fish come with the fishing ticket), so their slots show
  a short name; the list of 24 crops waits for the catalog.

## D-1202 result (done)

Figma page **Museum + Hall of Fame (D-1202)** (one section): our own art (`our-art-v12`) and a museum room mock, then
nine phone frames (2x). Rules are the design doc's (Player experience: the village museum, a town project at the
library where donated sets give a cosmetic and reputation and a full museum brings visitors who raise market demand;
the Hall of Fame at the plaza; Nora runs the library and the museum).

- **The museum project** (Village Hall, the D-1104 Donate tab): "Village museum, at the library: ₱18,500 of ₱40,000,
  lumber 30 of 60" (the sim sets the real target, like D-1102's Quarry road), what you give, and what it opens
  ("Nora's museum"). Donors go on its plaque (D-1104).
- **Nora at the museum** (the D-701 talk box): when you carry a find the museum lacks, she asks for it ("A milkfish!
  Our River and sea case has room for one. Will you give it to the museum?"), **Give** / **Not now**. Talking to her
  otherwise opens the museum sheet.
- **The sets** (PO decision; the doc names no sets): four in v1, one tab each, one of every find:
  - **River and sea**: the 7 fish (D-1101). Reward: a fishing hat.
  - **Under the hill**: coal, copper ore, iron ore, silver ore, quartz, amethyst (floors 1–20). Reward: a miner's
    helmet (looks only; the cave's hard hat is still bought).
  - **Smith's work**: copper, iron, steel and silver bars (D-1104). Reward: a leather apron.
  - **Harvest**: 6 crops at gold quality. Reward: a straw hat.
  - Gems (jade, ruby) and fossils come with floors 21–40; their cases stand empty (dimmed) until then.
- **Giving** (the museum sheet): the set's count and reward at the top ("River and sea · 5 of 7"), then each entry:
  **Given · Mara** (who gave it), **You have 1** (give it now), **Not found** (the book's hint applies, D-1201).
  "One of each, kept for good. A gold-quality find gets a gold rim in its case." **Give milkfish**. A gift leaves the
  bag and can't be taken back.
- **The museum room:** display cases (`Prop/Display case`) on a wood floor, one per set, each showing what has been
  given; the later sets' cases dimmed. After a gift a Positive toast: "Given: milkfish. River and sea 6 of 7."
  Context **Look** at a case lists its finds and who gave them.
- **A set complete** (the D-1201 card): "Set complete! River and sea: all 7 fish are in the museum." "For everyone who
  gave: a fishing hat (in your wardrobe), and people think better of you" (reputation). On a server **everyone who
  gave to the set** gets the reward, not only the last giver (PO decision: giving together stays friendly).
- **The museum is full** (every set open in the village complete): "Visitors come to see it: market demand in the
  village +5%" (PO decision on the size; a Tunable) and the **Complete museum** plaque for everyone who gave.
- **The book's entry** (D-1201) shows the museum state: "Museum: given by you, Rainy 9, year 2. In the Harvest set
  (4 of 6)."
- **The Hall of Fame** at the plaza (`Prop/Hall of Fame`, context **Read**): a sheet with **Everyone** and **Yours**:
  each plaque with who earned it, the not-yet ones dimmed. The design doc's list: complete museum, every fish caught,
  Tycoon rank, a term as Chief, 10 hearts with every villager, the regional fair; plus D-1201's gold pages for a whole
  set. In multiplayer every player's plaques show (design doc). Tap a plaque for who and when.
- **Art:** `our-art-v12.json` = v11 plus a row at y 256: `Prop/Display case` (32 x 24), `Prop/Hall of Fame` (48 x 32),
  `Icon/Museum`, `Cosmetic/Straw hat`, `Cosmetic/Fishing hat`, `Cosmetic/Miner helmet`, `Cosmetic/Leather apron`
  (16 x 16), drawn by `docs/design/tools/gen_museum.py`; the PNG is on Drive in `Our art (icons, FX)`. The packs have
  no museum furniture or these hats.
- **Dev notes:** the museum is world state (shared on a server): for each set, the entries given, by whom and when, and
  the quality. A gift is an action at the museum (only items in the bag; one per entry). Set rewards are cosmetics in
  the wardrobe (no stats). The visitors' demand bonus is a Tunable read by the village demand.
- **Placeholders:** Nora uses Grandma Pilar's sprite until the cast art; the museum room is a mock (the library's
  interior map comes with its map ticket); the plaza frame uses `Map/Village v1`.

## D-1203 result (done)

Figma page **Photo mode (D-1203)** (one section): nine phone frames (2x), no new art (the camera's controls are UI
drawn in Figma; poses, stickers and frames reuse `Icon/Camera`, the D-1004 emotes, the D-901 bunting and parol, the
ribbons, the heart and the star). Rules are the design doc's Photo mode (decided).

- **Opening it:** **Camera** joins the phone home (`Icon/Camera`, D-1201's icon). Opening it hides the HUD (clock,
  status, hotbar, joystick, name tags) and stops the clock; a chip at the top says **Clock stopped · 09:40**.
  - **On a server** the shared day can't stop (D-1003): the chip says **Clock running** instead, your character stands
    still and others keep moving (PO decision; the doc's "clock stops" is the offline rule).
- **Framing:** cream corner brackets mark the shot. Drag to pan around the area you are in (the camera can't leave the
  map you stand on), pinch or the **1x / 2x / 3x** chips to zoom. **x** closes; **Hide** hides the controls for a clean
  look (tap anywhere to bring them back).
- **The panel:** four tabs (**Pose**, **Filter**, **Frame**, **Stickers**), the shutter in the middle, the last photo at
  the left (opens the album).
  - **Pose:** a strip of slots: stand, wave, laugh, thumbs up, come here (the D-1004 emotes); the chosen emote shows
    over your character in the shot.
  - **Filter:** **None**, the season's own filter (**Dry sun** warm, **Rainy** cool, **Typhoon** grey, **Cool** soft;
    only the current season's shows, PO decision) and **Old** (faded).
  - **Frame:** None, Plain (a cream border) and **Bunting** (the festival bunting along the top); festival frames are
    added during their festivals (D-1204).
  - **Stickers:** heart, star, ribbon, parol, thumbs up: tap to place, drag to move, pinch to size, drag to the bin to
    remove; the selected one has a dashed box.
- **The shutter:** a white flash, then a card with the photo, "Saved to your album.", **Share**, **Save to phone** and
  **Take another**. Every photo goes to the album first.
- **The album** (the Camera app's **Album** tab, PO decision: one app, not two): photos grouped by season and year,
  three to a row; tap one for the photo with when and where ("At the farm · with Mara, Jun and Nita": who was in the
  shot), the **Mark** chips (**On** / **Off**: a small "Cute Town Life" in the corner of shared photos; default On),
  **Save** and **Share**. Long-press to delete. The album keeps up to 500 photos (PO decision; a Tunable).
- **Saving to the phone** (design doc): Android writes to the gallery (MediaStore) with no prompt. iOS asks once for
  the add-only Photos permission the first time you tap Save (the system's prompt; the purpose line "So the photos you
  take in the game can be kept in your phone's library"). Declined: the photo stays in the album and Share still works;
  Save says how to allow it in Settings. **Share** opens the system share sheet.
- **Desktop and controller** (D-802, D-803): mouse drag to pan, wheel to zoom, Space for the shutter, Esc to close,
  Tab for the next tab; on a controller the left stick pans, the triggers zoom, A takes the photo, B closes, LB/RB
  switch tabs.
- **Dev notes:** photo mode is a UI state over the renderer: the camera offset and zoom stay in Compose state (never a
  StateFlow per frame). Offline it pauses the action clock (no engine time passes); on a server it sends nothing. The
  shot is rendered off-screen at 2x the screen's pixels with integer scaling, the filter as a colour matrix, then frame
  and stickers drawn on top; saved as PNG in app storage with its metadata (day, place, players in the shot). Saving
  to the phone is expect/actual (MediaStore on Android, PHPhotoLibrary add-only on iOS, a file dialog on desktop).
- **Placeholders:** the album's photos are crops of the farm mock; the frames list will grow with D-1204.

## D-1204 result (done)

Figma page **Photos in the village (D-1204)** (one section): our own art (`our-art-v13`: the framed photos) and nine
phone frames (2x). Rules are the design doc's (Photo mode: group photos; In the game: festivals have a photo contest,
the Village Daily can put a player's photo on its front page).

- **Group photos (server):** in photo mode a **Group photo** button (servers only) asks the players nearby (in view of
  your camera) to pose; a toast says "Asked 2 players nearby to pose."
  - **The prompt** on their screens: "Group photo! Mara is taking a group photo near you. Pose for it? (10 s)",
    **Not now** / **Pose**. Pose opens their pose strip (D-1203); their chosen emote shows over them.
  - **Everyone posing:** the chip says **Group photo · 3 posing**; the shutter is the starter's. Everyone who posed
    gets the photo in their own album (PO decision), tagged with who was in it.
- **The festival photo contest** (PO decision: a photo contest at every festival, beside the festival's main contest;
  it uses D-901's judged contest sheet):
  - **Entering** at the contest table: "Enter one photo taken today at the festival. The villagers vote at 18:00: the
    festival in the shot, people in it, a frame or filter that fits." Today's festival photos to choose from (only
    ones taken today at the festival count), the chosen one's details ("10:20 at the plaza · 4 people · Bunting
    frame"), **Enter**. Free, one photo a player; the photo stays in your album.
  - **Results** (D-901's results card at the evening): 1st ₱500, 2nd ₱250, 3rd ₱100 from the Village Fund (PO
    decision; Tunables), reputation +3, and the winning photo hangs at the Village Hall until the next festival.
    Entrants are players and the villagers who take photos (Mika, the design doc's amateur photographer).
  - **Scoring** (for the engine): the photo's metadata is scored, not the pixels: festival decorations in the shot,
    the number of people in it, and a frame or filter (festival frames count most), plus a small seeded roll for the
    villagers' taste. So it is deterministic and the server can judge it.
- **The Village Daily:** a photo in the album has **Send to the Village Daily**: "The editor picks one reader photo for
  each Saturday's front page: ₱200 and your name under it. One photo a week." (PO decision; Tunables.) The Saturday
  edition then opens with **Reader's photo** and its credit ("harvest at the farm, by you. ₱200 paid."). Picked by a
  seeded roll among the week's entries, weighted like the contest score.
- **Photos as furniture:** **Frame it** in the album: **Small** (₱150) or **Large** (₱400), framed overnight by the
  Hardware Store (a sink) and in your furniture box the next morning as `Furniture/Photo frame (small/large)` with your
  photo inside. In **Decorate** (D-805) framed photos hang on walls only ("Framed photos hang on walls only. The green
  square shows where it goes."). Visitors see them (D-1003).
- **Art:** `our-art-v13.json` = v12 plus a row at y 288: `Furniture/Photo frame (small)` (16 x 16) and
  `Furniture/Photo frame (large)` (32 x 24), drawn by `docs/design/tools/gen_photo.py`; the PNG is on Drive in `Our
  art (icons, FX)`. In the game the frame's picture area shows the player's own photo, scaled down with nearest
  neighbour; the sprite's tiny farm scene is the look in the furniture box.
- **Dev notes:** a photo's metadata (day, place, festival, players and villagers in the shot, frame, filter) is saved
  with it; the contest and the Daily read only the metadata, so they live in core:sim and stay deterministic. A group
  photo on a server: the starter's client renders it and the server sends the file to each poser. A framed photo is a
  furniture item that points to a photo file; if the file is gone, it shows the sprite's scene.
- **Placeholders:** the contest frames sit on a plain backdrop (the plaza mock is D-901's); the photos are crops of the
  farm mock.
