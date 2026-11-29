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
| D-1202 | The village museum and the Hall of Fame: the museum project, donating, the sets and their rewards, Nora at the museum, the museum room, the plaques wall at the plaza | in review ([Figma](https://www.figma.com/design/ZFzvCc8FGXAENkQCSLPba2), page "Museum + Hall of Fame (D-1202)") |
| D-1203 | Photo mode: opening it, framing (pan, zoom), poses and emotes, filters, frames and stickers, the shutter, the album app, saving to the phone and sharing | todo |
| D-1204 | Photos in the village: group photos on a server, the festival photo contest, a photo on the Village Daily's front page, photos as furniture (a frame on the wall) | todo |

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

## D-1202 result (in review)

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
