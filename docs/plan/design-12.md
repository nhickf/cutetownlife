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
| D-1201 | The collection book: the phone app, the pages by kind (crops, fish, mined, dishes), an entry (where, seasons, price, quality pages), what a not-found entry shows, the first-find card, a set complete and its bonus | in review ([Figma](https://www.figma.com/design/ZFzvCc8FGXAENkQCSLPba2), page "Collections (D-1201)") |
| D-1202 | The village museum and the Hall of Fame: the museum project, donating, the sets and their rewards, Nora at the museum, the museum room, the plaques wall at the plaza | todo |
| D-1203 | Photo mode: opening it, framing (pan, zoom), poses and emotes, filters, frames and stickers, the shutter, the album app, saving to the phone and sharing | todo |
| D-1204 | Photos in the village: group photos on a server, the festival photo contest, a photo on the Village Daily's front page, photos as furniture (a frame on the wall) | todo |

**Order:** D-1201, D-1202, D-1203, D-1204.

## D-1201 result (in review)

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
