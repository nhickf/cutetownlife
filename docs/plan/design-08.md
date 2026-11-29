# Design sprint D8: desktop, controller, missing icons, the house ladder

D-103 gave the desktop HUD its keycaps and D-207 left "the key list (rebinding later)" in Settings, but there is no
pause menu, no controller look, and no way to change a key. D-603 left two context-button icons to draw (door,
moon) plus the feed bag, and D-704 left the "has a request" bubble waiting for art. D5 drew a small starting house
and the upgraded `house-2`; nothing shows how the house grows after that. D8 closes those gaps. Same loop: one
Figma page per ticket, notes under "D-80x result", one PR per ticket into `develop`.

| Id | Deliverable | Status |
|---|---|---|
| D-801 | Missing icons: door (Enter), moon (Sleep), feed bag (Feed) and the request mark over a person, as our own art in `our-art-v3` | done (PR #89, [Figma](https://www.figma.com/design/ZFzvCc8FGXAENkQCSLPba2), page "Icons (D-801)") |
| D-802 | Desktop: the pause menu (Esc), the key help overlay, mouse play (hover, click to act in reach) and how the HUD hints switch between keyboard and mouse | done (PR #90, [Figma](https://www.figma.com/design/ZFzvCc8FGXAENkQCSLPba2), page "Desktop (D-802)") |
| D-803 | Controller: button glyphs (Xbox / PlayStation / generic), the focus ring through menus and sheets, and Settings → Controls with key and button rebinding | done (PR #91, [Figma](https://www.figma.com/design/ZFzvCc8FGXAENkQCSLPba2), page "Controller (D-803)") |
| D-804 | The house ladder: the starting house, upgrade 1 (`house-2`), upgrade 2 (a bigger room still), and where the house grows on the lot; how each step looks from outside | done (PR #93, [Figma](https://www.figma.com/design/ZFzvCc8FGXAENkQCSLPba2), page "House ladder (D-804)") |
| D-805 | Decorate mode: buying furniture, placing, moving and rotating it on the grid inside your house, the rules (keep the door and bed reachable), and where furniture comes from (Hardware Store, later player-made) | done (PR #95, [Figma](https://www.figma.com/design/ZFzvCc8FGXAENkQCSLPba2), page "Decorate (D-805)") |

**Order:** D-801 first (small, unblocks the context button art in CTL-401), then D-802, D-803, D-804, D-805.

## D-801 result (done)

Figma page **Icons (D-801)**: four components (our art, 16 x 16, pack palette, dark outline like the pack's item
icons), a 6x strip, the context button with each icon, and the request mark over Grandma Pilar.

| Component | Used for |
|---|---|
| `Icon/Door` | Context button **Enter** (a door in reach, D-603) |
| `Icon/Moon` | Context button **Sleep** (your bed in reach) |
| `Icon/Feed` | Context button **Feed** (an animal in reach with no product waiting) |
| `Mark/Request` | Over a person's head when they have a request for you (the requests feature) |

- **Collect** keeps the pack's `Icon/Egg` (Cozy Farm items); no new egg is drawn.
- **Request mark:** 1 art px above the head (where emotes sit, D-704), bobs 1 px every 600 ms. An emote wins while it
  shows; the mark comes back after. Tapping the person still opens Talk, where the request is the line.
- **Atlas:** `docs/design/atlas/our-art-v3.json` = v2 plus a row at y 120 with the four rects; v1 and v2 rects are
  unchanged. The PNG `our-art-v3.png` is on Drive in `Our art (icons, FX)` (our own art, but kept with the others).
  Drawn by `docs/design/tools/gen_icons.py` (`python3 -I gen_icons.py our-art-v2.png <out-dir>`); code-drawn, so it
  counts as AI-made for the store AI-content question, like v1 and v2.
- **Dev:** CTL-401 reads `our-art-v3.json` instead of v2 (same names, more sprites).

## D-802 result (done)

Figma page **Desktop (D-802)**: four desktop frames (1280 x 720 window at x2, 640 x 360 art px, the D-103 HUD) and
one new component, `Cursor/Pointer` (our art, 7 x 11, hot spot at the top-left pixel).

- **Pause menu (Esc):** the world dims (`#2B221C` at 60%) under a centred panel: **Paused**, then Resume (focused
  first), Settings, Controls, Save and quit (to the title), Quit to desktop, and the last autosave ("Saved Year 1,
  Dry 14, 06:40"). Esc again resumes. Offline the game clock stops; on a server it doesn't, so the title reads
  **Menu** and a line says "The town keeps going". Save and quit saves first, then goes to the title (D-201).
  Phones and tablets get the same menu from the system Back button (Android) and from a long press on the clock
  (both platforms), as a centred panel.
- **Controls (Pause → Controls, or F1 anywhere):** a two-column list, Keyboard and Mouse, each row a keycap and what
  it does. Keyboard: WASD or arrows move, E act (what the context button shows), 1-5 tools, B bag, Tab phone, Esc
  menu or close a panel, F1 this list. Mouse: Click acts on what you point at in reach, Right-click uses the held
  tool there, the Wheel picks the next or previous tool, and every HUD part is clickable (clock opens the calendar,
  wallet the money sheet, the phone, the slots). A line points to Settings → Controls (D-803). Esc goes back.
- **Mouse play:**
  - **In reach** (the D-603 reach: the tile you face and the eight around you): pointing at a target moves the
    D-603 cursor there (Ready, cream), the context button follows that target, and a small tag beside the pointer
    names the action ("Harvest"). Click does it, the same as E.
  - **Right-click** skips the action priority and uses the held tool on the pointed tile: with the watering can, a
    ripe tomato gets watered instead of harvested; with the hoe, an empty plot gets tilled even when a person stands
    beside it (where Talk would win). The tool's own rules still apply (Too tired, Watered, and so on).
  - **Out of reach:** no cursor bracket, the tag reads **Too far** (muted), and a click does nothing (no walking to
    the tile; click-to-walk is a later idea, not in v1). The context button keeps the keyboard target, the tile you
    face.
  - Over the HUD the pointer is the same arrow, buttons show their Hover state.
- **Hints follow the last input:** keyboard last used: keycaps on the hotbar (1-5, B), the context button (E) and
  the phone button (Tab), and the key help line reads "WASD move · E act · 1-5 tools · B bag · Tab phone · Esc
  menu". Mouse last used: the keycaps hide and the line reads "Click act · R-click tool · Wheel tools · Tab phone ·
  Esc menu". Gamepad: D-803.
- **Settings → Display:** a new **System cursor** toggle (Off / On, default Off) for players who want the OS pointer
  (accessibility, big cursors).
- **Placeholders:** the long-press-on-clock menu for touch, F1 as the help key, the tag's offset from the pointer.

## D-803 result (done)

Figma page **Controller (D-803)**: the `Pad glyph` component set (our art), a 4x preview, and four desktop frames:
the HUD with a controller, the pause menu with focus, and Settings → Controls for the keyboard and the controller.

- **`Pad glyph`** (Style = Xbox, PlayStation, Generic x Button = South, East, West, North, LB, RB, Start, Select,
  LS): face buttons are 11 x 11 dark discs (Xbox: coloured A B X Y; PlayStation: the four shapes in colour;
  Generic: cream A B X Y), shoulders 15 x 9 (LB/RB, or L1/R1), Start (three lines), Select (two squares), LS (a
  ring). **Style follows the pad** the platform reports: Xbox and XInput pads get Xbox, DualShock/DualSense get
  PlayStation, anything else (Switch Pro, generic USB) gets Generic. Settings can force a style.
- **Default layout (positions, so it works on every pad):**

  | Button | In the world | In menus and sheets |
  |---|---|---|
  | Left stick, D-pad | move (8 ways) | move the focus |
  | South (A / ✕) | act: what the context button shows | select |
  | East (B / ○) | cancel a held action | back / close |
  | West (X / □) | bag | the panel's second action (Sell all, Plant all) |
  | North (Y / △) | phone | — |
  | LB / RB | previous / next tool | previous / next tab |
  | Start | pause menu (D-802) | close the menu |
  | Select | the controls list | — |

- **HUD with a controller:** the keycaps become glyphs: South on the context button, North on the phone button, LB
  and RB at either end of the hotbar, West on the bag slot. The hint line reads "A act · LB RB tools · X bag · Y
  phone · Start menu" with glyphs in place of letters.
- **Focus:** every menu, sheet and panel opens with focus on its first useful choice (Resume in the pause menu, the
  selected tab's first row in a sheet). The focused control shows its `Focused` state (the D-101 1 px ring); the
  stick and D-pad move it in reading order, wrapping at the ends of a list, not across panels. LB/RB switch tabs.
  Hints under a menu: "A select · B back". Focus is only drawn when the last input was a controller or the
  keyboard; a mouse or touch hides it.
- **Settings → Controls** (a new tab after Sound; phones show it only when a controller or keyboard is connected):
  a Device choice (Keyboard / Controller), then the list of actions with their binding.
  - **Setting a binding:** select a row; it shows "Press a key..." and waits. Esc (or East on a pad) cancels.
    Keyboard rows take a key or a mouse button / the wheel; a pad row takes any button.
  - **Conflict:** if the new binding already belongs to another action, a line asks "Y is already Phone. Swap
    them?" with **Swap** (focused) and **Cancel**. No action is ever left without a binding; Move, Act and Menu
    can't be cleared.
  - **Controller extras** under Device: the connected pad's name, **Glyphs** (Auto / Xbox / PlayStation /
    Generic), **Swap A and B** (Off / On, for Nintendo-style pads), **Vibration** (Off / On).
  - **Reset to defaults** at the bottom, with the D-201 confirm dialog.
  - Saved per device on this install (preferences, `core:datastore`), not in the game save.
- **Replaces** D-207's "The key list (rebinding later)" on desktop Settings.
- **Placeholders:** the Select glyph's picture, whether West opens the bag or the second action in every sheet,
  the dead-zone setting (not shown; default 20%).

## D-804 result (done)

Figma page **House ladder (D-804)**: the house from outside at each step (2x), inside at each step (2x, art px),
the Hardware Store's House section, and the morning line after an upgrade. Pack art is drawn as private
colour-rect components (`Map/House 1..3 outside`, `Map/House 2..3 inside`, "(preview, pack art)").

**PO decision (2026-11-29): upgrades add space, not furniture.** The house comes with only what day one needs, the
bed (sleep) and one storage chest; everything else is furniture the player buys and places where they like
(Decorate mode, D-805). An upgrade makes the room bigger; whatever the player owns moves with them.

| Step | Outside (Cozy Farm buildings) | Inside | Price and effect |
|---|---|---|---|
| Start | `house/player` (63 x 73) | `house-1`, 8 x 7, one room: bed and chest | — |
| Upgrade 1 | `house/player-2` (71 x 73): same red house, wider, two windows | `house-2`, 11 x 8: the same room, bigger | ₱25,000 (decided, D-401): +10 max stamina, goods keep a day longer, more storage (the chest holds more) |
| Upgrade 2 | `house/player-3` (94 x 73): the red house with a side wing | `house-3`, 14 x 9: one big room | ₱80,000, +10 more max stamina (starting values, Tunables); needs upgrade 1 |
| Upgrade 3 | no pack art fits (the big town house says "Community Center") | — | the design doc's mansion, a legacy goal; not in v1, needs its own building |

- **Starter furniture:** the bed and the chest are ordinary furniture with `movable: true` in the maps; they start
  where the maps put them and can be moved like anything else. The `wake` spawn follows the bed.
- **When the house grows:** furniture keeps its place measured from the room's top-left corner; anything that would
  land on a wall or block the door goes into the furniture box (D-805) instead of being lost.
- **Changed from D-501:** `house-1` and `house-2` no longer have a table, chairs, rug, plant, wardrobe, second chest
  or kitchen corner. Those become furniture items (the economy plan already prices furniture at ₱300–2,000); the
  Kitchen set becomes a kitchen counter you place, `use: cook` where it stands.
- **Crops:** every step stops at the house's bottom edge (sheet row 111). The old `house/player` rect also caught
  the next sprite's post on the right and a doorstep patch under the door; both are gone (the village path already
  runs to the door).
- **Same lot, same centre:** the house grows in place on its lot (tiles 3-8, row 15); the coop next door is not
  touched. The village object for "Your house" carries `upgraded_sprite` (`house/player-2`) and
  `upgraded_sprite_2` (`house/player-3`); the engine swaps the sprite and rebuilds its collider by the usual rule
  (the bottom half, at most 48 px).
- **The door:** houses 1 and 2 keep the door at x 80. House 3's door sits left of centre, so the door rect gets
  `upgraded_door_x_2` = 68. The door's maps: `house-1`, then `upgraded_map` `house-2`, then `upgraded_map_2`
  `house-3`. The `house-door` spawn is unchanged.
- **One room at every step (PO, 2026-11-29):** no inner walls; the player divides the space with furniture if they
  want to. `Room.partition` stays in `gen_interior.py` for later buildings but no house uses it.
- **Where to buy:** the Hardware Store's House section (D-401): upgrade 1 shows **Owned** once bought; upgrade 2 shows
  its effects and **Buy**, or a disabled "Needs upgrade 1"; the mansion row says "Later". Land tax rises with the
  house's value on its own (Upgrades.kt).
- **When it happens:** bought today, built overnight. The next morning's day card adds "The builders finished
  overnight. Your house is bigger now."
- **Seasonal art:** the pack has autumn and snow versions of these houses; they follow the season like the other
  buildings, later.
- **Files:** `docs/design/maps/house-1.tmj`, `house-2.tmj` (furniture removed), `house-3.tmj` (new), `village-v1.tmj`
  and `atlas/sprites.json` regenerated, `gen_interior.py` and `gen_village.py` updated.
- **Dev note:** furniture placement needs engine state (what you own, where it stands, saved in `GameState`); that
  becomes a ticket after D-805 settles the rules.
- **Numbers:** upgrade 2's price and stamina are starting values; like every price they live in `Tunables` and get
  tuned with the balance bots, not decided here (PO, 2026-11-29).

## D-805 result (done)

Figma page **Decorate (D-805)**: two Decorate frames on the phone (moving a piece; a blocked placement), the
Hardware Store's Furniture tab, and the furniture as private colour-rect components (`Furniture/... (preview, pack
art)`). The room is house 2 with its starter bed and chest (D-804).

- **Opening it:** inside your own house only. A **Decorate** button sits under the wallet (desktop: key **F**,
  pad: **Select** held); it is hidden in other buildings and while a talk box or sheet is open. Offline the clock
  stops while you decorate; on a server it keeps running. Your character stands aside (hidden).
- **The view:** the camera zooms out until the whole room fits (house 2 at x1 on a phone; house 3 pans if it can't
  fit at x1). A faint grid (cream, 18%) shows the 16 px tiles over the floor. The HUD hides; the title "Decorate"
  and **Done** sit at the top.
- **The furniture box** (bottom panel): every piece you own that isn't placed, with a count. Tap a piece to pick it
  up; it follows your finger (desktop: the mouse; pad: the stick moves it a tile at a time).
- **Moving:** tap a placed piece to pick it up too. While held, a **footprint** shows under it, one tile deep and as
  wide as the piece (the table and chest 2 x 1, the kitchen counter 4 x 1): **green** where it can go, **red** where
  it can't. Under the room: **Flip** (mirror left to right; the pack has one facing per piece), **Store** (back to
  the box), **Place** (focused; Disabled while red). Desktop: click to place, right-click to store, R to flip.
- **The rules (red when broken):**
  - inside the floor (not on a wall, the wall face or the door tile);
  - not on top of another piece's footprint (rugs are the exception later: they go under things);
  - **the door must stay reachable:** the tile in front of the door stays free, and a walkable path (4-way, one
    tile wide) must join the door to the bed and to every piece with a `use` (bed, chest, kitchen counter). A red
    placement shows a Warning toast with the reason: "Keep a path to the door.", "Keep a path to your bed.",
    "That spot is taken.", "Not on the wall."
- **Done** saves the layout and returns to the room at the indoor zoom. Nothing is placed by accident: pieces still
  held when you press Done go back to the box.
- **The bed and chest** can be moved but never stored: there is always one bed and one chest in the house (Store is
  Disabled for them, with "You need your bed" / "Your things live here"). More chests can be bought; each adds the
  same storage.
- **Buying:** the Hardware Store gets a **Furniture** tab next to Tools and House. Starting prices (in the economy plan's ₱300–2,000
  band; they live in `Tunables` and get tuned with the balance bots, PO 2026-11-29): chair ₱300, small plant ₱300, plant ₱500, table ₱800, storage chest ₱1,000,
  wardrobe ₱1,500, kitchen counter ₱2,000 (it replaces the D-402 Kitchen set: you cook where you put it). Bought
  pieces go to the furniture box. Later, players in the trades make furniture and sell it on the board (economy
  plan), and the full Cozy Interior pack adds more pieces.
- **When the house grows** (D-804): placed pieces keep their tile from the room's top-left corner; any that would be
  on a wall, overlap or break the rules go to the box, and a line in the morning card says so ("Some furniture went
  back in the box.").
- **Data for the dev ticket:** the player owns furniture by kind and count; placed pieces are `{kind, tileX, tileY,
  flipped}` per house map, saved in `GameState` (deterministic, no rendering state). The reachability check is a
  flood fill on the room's tile grid, run when a piece is placed. Maps keep the starter bed and chest as the default
  layout (`movable: true`).
- **Placeholders:** the button spot, F as the key, Flip only (no rotation in the pack art).
