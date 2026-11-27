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
| D-201 | Title screen and save slots (3 offline slots: continue, new game, delete with confirm, empty slot), entry to Settings; the app icon (Android adaptive, iOS, desktop) | in review ([Figma](https://www.figma.com/design/ZFzvCc8FGXAENkQCSLPba2), page "Title + Saves (D-201)") |
| D-202 | In-game phone: home screen of apps (Village Daily, marketplace board, bank, map, messages, Village Guide), the Village Daily (prices, tomorrow's weather, news) and the Map | todo |
| D-203 | Animals: coop and pen sheet (feed, collect, happiness, growth, sell or butcher), buying animals | todo |
| D-204 | Jobs Board and a shift (job, start times, pay, stamina, hours), and the Skills screen (11 skills, levels, XP bars, next unlock) | todo |
| D-205 | Bank and cooperative on the phone: cash vs savings, deposit and withdraw, small loans (amount, interest, repayments, debt to the Village Fund) | todo |
| D-206 | Weather and bad nights: storm and typhoon warnings (Village Daily and on the day), the pass-out screen (pay the healer 5% or rest and wake at 70 stamina), the late-sleep notice | todo |
| D-207 | Settings: UI scale (desktop), text size, left-handed controls, high-contrast HUD, sound and music, language (English only for now), save backup | todo |

**Order:** D-201 first (first screen, needed by the saves epic), then D-202, then the rest in the order their engine
tickets land (203 animals, 204 jobs and skills, 205 cooperative, 206 storms), then D-207.

**Done when:** each frame is in Figma with its states, named components in the library, and Nhick has approved
it. Approved frames get a link in the matching M2 ticket.

## D-201 result (in review)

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
