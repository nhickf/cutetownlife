# Design sprint D2: the rest of the M2 screens

Runs alongside sprint 2 and the start of M2. D1 built the design system and the day-loop screens; D2 covers what
the vertical slice still needs: the first screen, the in-game phone, and the screens for what sprint 2 adds to the
engine (animals, side jobs, skills, the cooperative, storms).

**Who:** the PO designs in Figma (file "Cute Town Life", private), Nhick approves the look, the dev builds from the
approved frames with the Figma MCP in M2. Nothing in D2 is code.

**Rules for every frame** (same as D1)
- Pixel art on a 16 px grid at 1x; whole-number scales only; spacing in multiples of 4 px.
- Reuse the D1 variables, text styles and components (Panel, Button, Item slot, Tab, sheets, Summary line...) and
  the purchased packs' sprites (Cozy Farm, fishing, summer props, Cozy People 32 x 32 characters). New art only
  where a pack has none, in the D1 palette, and flagged.
- Portrait and landscape frames (phone 360x800 / 800x360 dp); tablet and desktop checks where the layout changes.
  In landscape and on desktop, sheets open as the right side panel.
- English only. Every interactive part has default, pressed, disabled, selected (where it applies), hover and
  focused states. Touch targets at least 24 art px.
- Numbers come from the design doc and the engine (`Balance`, `items.json`), not invented.

| Id | Deliverable | Status |
|---|---|---|
| D-201 | Title screen and save slots (3 offline slots: continue, new game, delete with confirm, empty slot), entry to Settings; the app icon (Android adaptive, iOS, desktop) | done ([Figma](https://www.figma.com/design/ZFzvCc8FGXAENkQCSLPba2), page "Title + Saves (D-201)") |
| D-202 | In-game phone: home screen of apps (Village Daily, marketplace board, bank, map, messages, Village Guide), the Village Daily (prices, tomorrow's weather, news) and the Map | done ([Figma](https://www.figma.com/design/ZFzvCc8FGXAENkQCSLPba2), page "Phone (D-202)") |
| D-203 | Animals: coop and pen sheet (feed, collect, happiness, growth, sell or butcher), buying animals | in review ([Figma](https://www.figma.com/design/ZFzvCc8FGXAENkQCSLPba2), page "Animals (D-203)") |
| D-204 | Jobs Board and a shift (job, start times, pay, stamina, hours), and the Skills screen (11 skills, levels, XP bars, next unlock) | todo |
| D-205 | Bank and cooperative on the phone: cash vs savings, deposit and withdraw, small loans (amount, interest, repayments, debt to the Village Fund) | todo |
| D-206 | Weather and bad nights: storm and typhoon warnings (Village Daily and on the day), the pass-out screen (pay the healer 5% or rest and wake at 70 stamina), the late-sleep notice | todo |
| D-207 | Settings: UI scale (desktop), text size, left-handed controls, high-contrast HUD, sound and music, language (English only for now), save backup | todo |

**Order:** D-201 first (first screen, needed by the saves epic), then D-202, then the rest in the order their engine
tickets land (203 animals, 204 jobs and skills, 205 cooperative, 206 storms), then D-207.

**Done when:** each frame is in Figma with its states, named components in the library, and Nhick has approved
it. Approved frames get a link in the matching M2 ticket.

## D-201 result (done)

Figma page **Title + Saves (D-201)**: title (with a save and first launch), saves, delete confirm, title and saves in
landscape, and the app icon.

- **Logo** (`Logo`, 149 x 98): "cute town life" built from the Cozy Farm pack's logo-maker letters on its wooden
  oval board (pack art; letters baseline-aligned with a 2 px overlap). 1x or whole-number scales only.
- **Title screen:** a town scene built only from pack sprites (`Scene/Title portrait` / `Scene/Title landscape`:
  a pine row on the horizon, the Market hall, a red-roof house, a dirt path to the market, trees, flowers,
  chickens; grass `leaf/500` and sky `water/200` match the pack), the player and Grandma Pilar in front of the
  market, the logo on top, and a menu: **Continue** (with "name · village · date" of the last save under it),
  **New game**, **Saves**, **Settings**, and "v0.1.0 · offline". First launch shows only New game and Settings.
  Landscape: logo and scene on the left, menu on the right. (Playing together on a server comes with M4.)
- **Saves:** up to 3 offline slots (`Save slot`: Filled, Hover, Focused, Empty). A card shows the character's
  portrait (`Character/Portrait player`, built from that save's Cozy People layers), "name · role", "village · year
  · date" and "cash · play time"; the empty slot has **New game**. Select a card, then **Play** or **Delete**
  (label in `status/danger`). A note says saves are backed up to Google Play Games / iCloud and can be exported in
  Settings. Landscape: Delete and Play move into the header and the list scrolls.
- **Delete confirm** (`Confirm dialog`, reusable): "Delete this save?" with what will be lost, **Keep** and
  **Delete**; Back or a scrim tap cancels. Use the same dialog for skipping the tutorial and leaving a server.
- **App icon** (`App icon/Art`, 36 x 36 art px): the player in front of a pack tree on sky and grass. Export by
  whole-number scale with no smoothing: Android adaptive foreground x3 = 108 dp (the player's head inside the safe
  circle), iOS 1024 = x28 (1008) on a sky-coloured tile, desktop 512 = x14 (504).

## D-202 result (done)

Figma page **Phone (D-202)**: phone home, Village Daily and Map, each in portrait (bottom sheet, like the Village
Guide) and landscape (right side panel over the world).

- **Home:** date and time, then six apps in a 3 x 2 grid (`App tile`): Village Daily, Market board, Bank, Map,
  Messages, Village Guide. Badges: "New" on the Village Daily until the morning paper is read, a count on Messages.
  Under the grid, **Today**: the latest storm warning and the newest message. Desktop: Tab opens, Esc closes.
- **Sub-screens** have a Back button (to the home) next to the title and keep Close.
- **Village Daily:** date and edition; weather tomorrow (`Weather icon` + one line on what it means for crops); a
  storm warning card (level, landing day, what to do) when there is one; **Market today**: one row per good
  (pack icon, name, price with `Glyph/Peso`, change vs yesterday in `status/positive` / `status/danger`); a one-line
  outlook (tomorrow's prices are a Business 4 unlock, so the line says so); **News**: category + headline cards
  (new business, record harvest, later elections and scandals). The sheet scrolls.
- **Map:** a schematic village map (forest, mine, market, plaza, chapel, your farm, beach, pier; river and sea),
  place labels as small chips, the selected place outlined in `selected/border`, a red pin for You. Tapping a place
  shows its card (hours, walking time, who is there). Pinch or scroll to zoom. Landscape: map left, card right.
- **New components:** `App tile` (Label, Icon swap, Badge on/off, Badge text) and six 16 x 16 app icons in the pack
  palette (new art, none in the packs): `Icon/Newspaper`, `Icon/Board`, `Icon/Coin`, `Icon/Map`, `Icon/Envelope`,
  `Icon/Book`.
- Out of scope here: the Market board, Bank and Messages screens (Bank is D-205; the board and messages come with
  their engine tickets). The real map is drawn from the world's Tiled map in M2; this frame fixes the look.

## D-203 result (in review)

Figma page **Animals (D-203)**: coop, pen with a pig selected, butcher confirm, and buying animals and feed (portrait),
plus the coop in landscape. Numbers are CTL-203's.

- **Coop and pen sheet** (opened at the coop or pen): tabs **Coop 4/8** and **Pen 2/2** (count / capacity). On top,
  the feed card: kg in storage, what the tab's animals eat a day (in `status/warning` when storage won't last the
  day) and **Buy**.
- **Animal row:** pack sprite (side view), name, stage ("Chick · 4 of 7 fed days", "Adult · day 23", "Ready · 21 of
  21 fed days"), happiness as a heart + `Progress bar` (High / Mid / Low), and on the right today's state: eggs
  waiting, Fed, Ready, or "No egg" after a missed meal. Animals never die, so there is no death state.
- **Actions:** **Feed all** (one action for every animal; the line under it shows 15 min · 5 stamina) and
  **Collect N**. They stay pinned at the bottom while the list scrolls (shown in landscape).
- **Selecting an animal** opens its card: what butchering gives (32 kg pork, 1 kg chicken meat), its cost (30 min ·
  10 stamina), **Butcher** and **Sell**. Butcher asks once with `Confirm dialog` ("Keep" / "Butcher").
- **Animals and feed** (cooperative counter): the livestock permit (valid until, ₱2,500 then ₱250 a season), Chick
  ₱120 and Piglet ₱2,500 (disabled with "Needs Livestock 2" below the skill), coop/pen space, and feed at ₱25/kg with a
  − / + stepper, a total and **Buy feed**; the butcher's 15% feed discount shows as a line.
- **New components:** `Animal/Chick`, `Animal/Piglet`, `Animal/Pig` (Cozy Farm animals, side frame), `Icon/Egg`,
  `Icon/Pork`, `Icon/Chicken meat` (Cozy Farm items). Adults chickens reuse `Scene/Chicken`.
- **Sell (decided by the PO, engine ticket CTL-209):** grown animals only, at **today's** price: half of what the
  meat would fetch at the wholesale market today (about ₱5,440 for a ready pig, ₱100 for a hen at base prices). The
  button shows today's price ("Sell 5,312"); a line says it changes with the meat market. A growing animal's Sell is
  disabled with "Ready in N fed days". 5 min · 1 stamina.
