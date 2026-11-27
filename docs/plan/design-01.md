# Design sprint D1: pixel-UI design system and the first screens

Runs in parallel with engine sprints 1–2, so the mockups are ready when M2 (sprint 3) starts building UI.

**Who:** the PO designs in Figma (file "Cute Town Life", private), Nhick approves the look, the dev (Claude CLI)
builds from the approved frames with the Figma MCP (design-to-code) in M2. Nothing in D1 is code.

**Rules for every frame**
- Pixel art on a 16 px grid, drawn at 1× and shown at whole-number scales (the renderer scales by integers,
  never smooths). Spacing in multiples of 4 px at 1×.
- Reuse the purchased packs' UI sprites and item icons (shubibubi Cozy packs). The Figma file stays private; the
  packs are licensed for in-game use only.
- Portrait first (360×800 dp phone frame), with a landscape and a foldable/tablet check for the HUD.
- English only. Text sizes readable at arm's length; quality shown by star shape as well as colour.
- Every interactive part has its states: default, pressed, disabled, and selected where it applies.

| Id | Deliverable | Status |
|---|---|---|
| D-101 | Foundations: palette (light and dusk), pixel font + type scale, spacing, icon grid | done ([Figma](https://www.figma.com/design/ZFzvCc8FGXAENkQCSLPba2), page Foundations) |
| D-102 | Components: 9-slice panel, buttons, bottom sheet, toast, tabs, item slot, quantity stepper, price-tier chips, progress bars | todo |
| D-103 | HUD + controls: clock, date and season, weather, stamina, wallet, phone button, joystick, context button (portrait and landscape) | todo |
| D-104 | Farm plot sheet (plant / water / harvest, seed picker) and wholesale market sheet (buy and sell, price, open hours) | todo |
| D-105 | Stall stocking (items, amounts, Cheap / Fair / Premium) and the night summary | todo |
| D-106 | Character creation and the tutorial overlay (Grandma Pilar's tips) | todo |

**Done when:** each frame is in Figma with its states, named components in the library, and Nhick has approved
it. Approved frames get a link in the matching M2 ticket.

## D-101 result (approved)

Figma file: [Cute Town Life](https://www.figma.com/design/ZFzvCc8FGXAENkQCSLPba2), page **Foundations**, frame
"D-101 Foundations". Local variables and text styles, so `get_variable_defs` returns the token names in M2.

- **Colour variables.** `Primitives` (39 colours sampled from the Cozy Farm pack: wood, parchment, cream, leaf,
  water, gauge, berry, gold, peach, stone, plus 3 alpha colours) and `Color` (31 semantic tokens, modes **Light**
  and **Dusk**). The UI switches to Dusk from 18:00; `overlay/world-tint` is the night tint the renderer fades in
  over the map. Code syntax: Android `CtlTheme.colors.<camelName>`, primitives `CtlPalette.<camelName>`.
- **Fonts** (Google Fonts, OFL): **Jersey 10** for Display 37.333/40 (font pixel = 2 art px) and Title 18.667/20
  (font pixel = 1 art px); **Micro 5** for Body and Label 11/12 (cap 5, x-height 4; Label is uppercase with 1 px
  tracking). Pixel fonts have one weight: emphasis is colour, never bold. Sizes are fractional on purpose, so each
  font pixel lands on a whole art pixel.
- **No ₱ in either font.** The peso sign is an 8x8 inline glyph (6 px tall, open bowl, two bars) drawn in
  `text/primary`. A renamed font build with ₱ added (allowed by the OFL) is a possible later replacement.
- **Spacing** `space/1..8` = 4, 8, 12, 16, 24, 32 art px. Grid: tile 16, glyph cell 8, touch minimum 24, outline 1.
- **UI scale, whole numbers only:** 2 dp per art px below a 600 dp short side, 3 at 600-799 dp, 4 at 800 dp and up.
  Layout width in art px = floor(width dp / scale), so a 360 x 800 dp phone is 180 x 400 art px. Same scale in
  portrait and landscape. A larger system font scale moves to the next whole UI scale, never to fractional sizes.
- **Icons:** 16x16 tile with a 14x14 keyline (1 px for the outline); inline glyphs in an 8x8 cell on the 12 px
  Body line.
- **Quality:** normal has no star; silver is the pack star recoloured to the stone ramp; gold is the pack star
  plus a 1 px sparkle, so the two differ by shape as well as colour (final star art in D-102).
- **Carried into D-102:** button labels keep the pack's cream letters but get the 1 px dark outline
  (`text/on-button-outline`), because cream on mid-wood alone is about 2:1 contrast.
