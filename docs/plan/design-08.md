# Design sprint D8: desktop, controller, missing icons, the house ladder

D-103 gave the desktop HUD its keycaps and D-207 left "the key list (rebinding later)" in Settings, but there is no
pause menu, no controller look, and no way to change a key. D-603 left two context-button icons to draw (door,
moon) plus the feed bag, and D-704 left the "has a request" bubble waiting for art. D5 drew a small starting house
and the upgraded `house-2`; nothing shows how the house grows after that. D8 closes those gaps. Same loop: one
Figma page per ticket, notes under "D-80x result", one PR per ticket into `develop`.

| Id | Deliverable | Status |
|---|---|---|
| D-801 | Missing icons: door (Enter), moon (Sleep), feed bag (Feed) and the request mark over a person, as our own art in `our-art-v3` | done (PR #89, [Figma](https://www.figma.com/design/ZFzvCc8FGXAENkQCSLPba2), page "Icons (D-801)") |
| D-802 | Desktop: the pause menu (Esc), the key help overlay, mouse play (hover, click to act in reach) and how the HUD hints switch between keyboard and mouse | in review ([Figma](https://www.figma.com/design/ZFzvCc8FGXAENkQCSLPba2), page "Desktop (D-802)") |
| D-803 | Controller: button glyphs (Xbox / PlayStation / generic), the focus ring through menus and sheets, and Settings → Controls with key and button rebinding | todo |
| D-804 | The house ladder: the starting house, upgrade 1 (`house-2`), upgrade 2 with a second room, and where the house grows on the lot; how each step looks from outside | todo |

**Order:** D-801 first (small, unblocks the context button art in CTL-401), then D-802, D-803, D-804.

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

## D-802 result (in review)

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
