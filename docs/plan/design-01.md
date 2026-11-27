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
| D-101 | Foundations: palette (light and dusk), pixel font + type scale, spacing, icon grid | todo |
| D-102 | Components: 9-slice panel, buttons, bottom sheet, toast, tabs, item slot, quantity stepper, price-tier chips, progress bars | todo |
| D-103 | HUD + controls: clock, date and season, weather, stamina, wallet, phone button, joystick, context button (portrait and landscape) | todo |
| D-104 | Farm plot sheet (plant / water / harvest, seed picker) and wholesale market sheet (buy and sell, price, open hours) | todo |
| D-105 | Stall stocking (items, amounts, Cheap / Fair / Premium) and the night summary | todo |
| D-106 | Character creation and the tutorial overlay (Grandma Pilar's tips) | todo |

**Done when:** each frame is in Figma with its states, named components in the library, and Nhick has approved
it. Approved frames get a link in the matching M2 ticket.
