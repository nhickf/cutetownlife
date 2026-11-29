# Design sprint D8: desktop, controller, missing icons, the house ladder

D-103 gave the desktop HUD its keycaps and D-207 left "the key list (rebinding later)" in Settings, but there is no
pause menu, no controller look, and no way to change a key. D-603 left two context-button icons to draw (door,
moon) plus the feed bag, and D-704 left the "has a request" bubble waiting for art. D5 drew a small starting house
and the upgraded `house-2`; nothing shows how the house grows after that. D8 closes those gaps. Same loop: one
Figma page per ticket, notes under "D-80x result", one PR per ticket into `develop`.

| Id | Deliverable | Status |
|---|---|---|
| D-801 | Missing icons: door (Enter), moon (Sleep), feed bag (Feed) and the request mark over a person, as our own art in `our-art-v3` | in review ([Figma](https://www.figma.com/design/ZFzvCc8FGXAENkQCSLPba2), page "Icons (D-801)") |
| D-802 | Desktop: the pause menu (Esc), the key help overlay, mouse play (hover, click to act in reach) and how the HUD hints switch between keyboard and mouse | todo |
| D-803 | Controller: button glyphs (Xbox / PlayStation / generic), the focus ring through menus and sheets, and Settings → Controls with key and button rebinding | todo |
| D-804 | The house ladder: the starting house, upgrade 1 (`house-2`), upgrade 2 with a second room, and where the house grows on the lot; how each step looks from outside | todo |

**Order:** D-801 first (small, unblocks the context button art in CTL-401), then D-802, D-803, D-804.

## D-801 result (in review)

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
