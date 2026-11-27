# Design sprint D1: pixel-UI design system and the first screens

Runs in parallel with engine sprints 1–2, so the mockups are ready when M2 (sprint 3) starts building UI.

**Who:** the PO designs in Figma (file "Cute Town Life", private), Nhick approves the look, the dev (Claude CLI)
builds from the approved frames with the Figma MCP (design-to-code) in M2. Nothing in D1 is code.

**Rules for every frame**
- Pixel art on a 16 px grid, drawn at 1× and shown at whole-number scales (the renderer scales by integers,
  never smooths). Spacing in multiples of 4 px at 1×.
- Reuse the purchased packs' UI sprites and item icons (shubibubi Cozy packs). The Figma file stays private; the
  packs are licensed for in-game use only.
- Phone, tablet and desktop are all release targets. Every screen gets a portrait frame (phone 360×800 dp) and a
  landscape frame (phone 800×360 dp); the HUD and sheets also get a tablet and a desktop window check. In landscape
  and on desktop, sheets open as a side panel on the right.
- English only. Text sizes readable at arm's length; quality shown by star shape as well as colour.
- Every interactive part has its states: default, pressed, disabled, selected where it applies, and for desktop
  hover and focused (keyboard / gamepad focus ring).

| Id | Deliverable | Status |
|---|---|---|
| D-101 | Foundations: palette (light and dusk), pixel font + type scale, spacing, icon grid | done ([Figma](https://www.figma.com/design/ZFzvCc8FGXAENkQCSLPba2), page Foundations) |
| D-102 | Components: 9-slice panel, buttons, bottom sheet, toast, tabs, item slot, quantity stepper, price-tier chips, progress bars | done ([Figma](https://www.figma.com/design/ZFzvCc8FGXAENkQCSLPba2), page Components, frame "D-102 Review") |
| D-103 | HUD + controls: clock, date and season, weather, stamina, wallet, phone button, joystick, context button. Portrait, landscape, tablet and desktop (mouse + keyboard: no joystick, key hints on the context button). Side-panel version of the bottom sheet for landscape and desktop | done ([Figma](https://www.figma.com/design/ZFzvCc8FGXAENkQCSLPba2), page "HUD (D-103)") |
| D-104 | Farm plot sheet (plant / water / harvest, seed picker) and wholesale market sheet (buy and sell, price, open hours) | done ([Figma](https://www.figma.com/design/ZFzvCc8FGXAENkQCSLPba2), page "Farm + Market (D-104)") |
| D-105 | Stall stocking (items, amounts, Cheap / Fair / Premium) and the night summary | done ([Figma](https://www.figma.com/design/ZFzvCc8FGXAENkQCSLPba2), page "Stall + Night (D-105)") |
| D-106 | Character creation and the tutorial overlay (Grandma Pilar's tips) | done ([Figma](https://www.figma.com/design/ZFzvCc8FGXAENkQCSLPba2), page "Character + Tutorial (D-106)") |

**Status: D1 complete (all six tickets approved, 27 Nov 2026).** The HUD follow-up (hotbar + bag) is done too.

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
- **UI scale, whole numbers only (revised with the platform decision):** phones and tablets always use 2 dp per art
  px, in either orientation, so bigger screens show more map rather than bigger tiles. Desktop starts at
  max(2, floor(window height dp / 270)) and the player can change it in Settings. Layout size in art px =
  floor(window dp / scale): a 360 x 800 dp phone is 180 x 400 portrait and 400 x 180 landscape. A larger system font
  scale moves to the next whole UI scale, never to fractional sizes. Variables: `ui-scale/touch` = 2,
  `ui-scale/desktop-divisor` = 270.
- **Icons:** 16x16 tile with a 14x14 keyline (1 px for the outline); inline glyphs in an 8x8 cell on the 12 px
  Body line.
- **Quality:** normal has no star; silver is the pack star recoloured to the stone ramp; gold is the pack star
  plus a 1 px sparkle, so the two differ by shape as well as colour (final star art in D-102).
- **Carried into D-102:** button labels keep the pack's cream letters but get the 1 px dark outline
  (`text/on-button-outline`), because cream on mid-wood alone is about 2:1 contrast.

## D-102 result (approved)

Figma page **Components**: one component set per part, every visual property bound to the D-101 variables, so a
frame switches between Light and Dusk by mode alone. Frame **D-102 Review** shows every state as instances in both
modes, plus a 180 x 400 phone with the bottom sheet over the scrim.

| Component | Variants / properties | Notes for M2 |
|---|---|---|
| Panel | Style = Panel, Inset | Notched 1 px corners; edges stretch like a 9-slice. Panel has a 2 px bottom shade, Inset a 1 px top shade. |
| Button | State = Default, Pressed, Disabled, Hover, Focused; text `Label` | Min height 24. Default has a 2 px lip; Pressed drops it and moves the label 1 px down. Cream label with a 1 px dark outline. |
| Progress bar | Level = High, Mid, Low, Critical | 80 x 6 default, any width. Value width = floor((w - 2) x fraction). Level from 75 / 40 / 15 % thresholds. |
| Quality star | Tier = Silver, Gold | 8 x 8 corner badge. Gold adds a sparkle pixel (shape difference). Normal shows nothing. |
| Item slot | State = Empty, Filled, Selected, Disabled, Hover, Focused x Quality (sparse); `Icon` swap, `Quantity`, `Show quantity` | 24 x 24, icon at 4,4, quantity bottom-right with a 1 px outline. Selected uses the gold frame. |
| Quantity stepper | State = Default, At min, At max; text `Amount` | Minus and plus are Button instances; disabled at the bounds (stock, cash, carry weight). Hold-to-repeat is code. |
| Price chip | Tier = Cheap, Fair, Premium x State = Default, Hover, Focused, Selected, Disabled | One, two or three peso marks, so the tier reads without colour. Body text so all three fit in 164 px. |
| Tab | State = Default, Pressed, Selected, Disabled, Hover, Focused; text `Label` | Selected joins the panel below (sheet overlaps tabs by 1 px, tabs drawn on top) and has a gold top line. |
| Toast | Type = Info, Positive, Warning, Danger; text `Message` | 164 px wide, 3 px accent bar; message must make sense without colour. Auto-hide 3 s; Danger waits for a tap. |
| Bottom sheet | one component | Full layout width (180), optional tabs, title + close, content. Max 70 % of screen height, content scrolls; back gesture or scrim tap closes. |

Desktop states: Hover uses `button/fill-hover` (or a darker edge on chips and slots); Focused adds a 1 px
`focus/ring` outside the control, distinct from the gold selection frame.

Also: `Glyph/Peso` (8 x 8) and `Icon/Tomato` (pack sprite, the pattern for every 16 x 16 item icon).

## D-103 result (approved)

Figma page **HUD (D-103)**: 8 frames, all in art px at 1x. New components on the Components page.

| Frame | Size (art px) | Notes |
|---|---|---|
| Phone portrait, Light and Dusk (rain) | 180 x 400 | Safe area top 12, bottom 8 |
| Phone landscape, closed and side panel open | 400 x 180 | Safe area left/right 16 (cutout side), bottom 6 |
| Tablet portrait / landscape | 400 x 640 / 640 x 400 | Same anchors, more map |
| Desktop 1280 x 720 window (x2), closed and side panel open (Dusk) | 640 x 360 | No joystick, key hints |

**Layout (all sizes):** 4 art px margin inside the safe area. Top-left `HUD/Clock`; top-right `HUD/Status` with the
`Phone button` 4 px below it; bottom-left floating `Joystick` (touch only); bottom-right `Context button`. Toasts
sit under the top HUD. Left-handed setting mirrors joystick and context button. Every element is anchored to its
corner, so wider screens only add map in the middle.

| Component | Variants / properties | Notes for M2 |
|---|---|---|
| HUD/Clock | `Time`, `Date`, `Weather` swap | 24 h time (day runs 05:00-02:00). "Dry 14 · Thu" = season, day of season 1-28, weekday. Time turns `status/warning` after 00:00. |
| HUD/Status | `Amount` | Peso glyph + amount (thousands separators), heart + stamina Progress bar (48 px). Tap shows exact stamina as a toast. |
| Weather icon | Clear, Cloudy, Rain, Typhoon, Clear night | 16 x 16, new art in the pack palette. Clear night (moon) after 18:00. Code has CLEAR and RAIN today. |
| Joystick | State = Idle, Active | 48 px (96 dp), floating: appears where the thumb lands in the left half. Knob travel 16 px. Hidden for keyboard / gamepad. |
| Context button | Platform = Touch, Desktop x State = Default, Pressed, Disabled (+ Hover on desktop); `Icon` swap, `Action` text | Round, 34 px across + label. Icon and label follow what is in reach; Disabled when nothing is. Desktop shows the E keycap. |
| Phone button | State = Default, Pressed, Notification, Hover; `Key hint` boolean | 24 x 24. Red badge for unread messages / the morning paper. Desktop shows Tab. |
| Keycap | `Key` text | Desktop hints; shown when the last input was a keyboard. |
| Side panel | one component | Landscape and desktop sheet: 180 px wide, full height, docked right; padding adds the safe-area inset. Tabs under the title. Right HUD cluster hides while it is open; the map stays walkable. |

**Desktop keys (proposal):** WASD or arrows move, E act, Tab phone, Esc menu / close panel, 1-9 tools.
**New art (palette only, not from the packs):** weather icons and the phone icon. Heart and tomato are pack sprites.

## D-104 result (approved)

Figma page **Farm + Market (D-104)**: 7 portrait frames and 2 landscape side-panel frames. The example is a farmer
on Dry 14 with ₱2,500 (the starting cash in `Balance`), prices from `Pricing` at normal stock.

**Plot sheet** (opens from the context button on a plot; title "Plot N · <state>"):
- *Empty:* "Choose a seed" list of `Seed row`s, then "5 min · 2 stamina" and **Plant**. Each row's meta is computed
  for this plot today: days after season and the farmer perk, yield after the off-season cut, "best now" or
  "off-season" (`status/warning`). Locked seeds are Disabled with the unlock ("Unlocks at Farming 3" for rice).
  Example numbers: tomato 3 days / 18 kg, corn 4 / 20, cabbage 4 / 10 off-season, eggplant 7 / 11 x2 (regrows once).
- *Growing:* crop icon, "Day 2 of 3 · harvest on Dry 16" with a High-level Progress bar, then status lines
  ("Needs water today", "Rain tomorrow: 10%", "Unwatered days do not count toward growth"). **Water** and
  **All (n)** for every plot that needs it; the cost line sits above the buttons.
- *Ready:* "Ready to harvest", yield and "keeps N days once picked" (shelf days), a hint to sell before 10:00,
  **Harvest** and **All (n)** (5 min · 3 stamina per plot).

**Wholesale market sheet** (tabs Buy / Sell; one `Market row` per good, tap to select, footer sets the amount):
- Hours line at the top: "Open until 10:00. Buying costs 10% more from 08:00." (`status/info`); 08:00-10:00 it
  switches to "Late hours: buy prices +10% until 10:00." (`status/warning`) and the prices shown include it;
  after 10:00 "Closed for today. Last trade is before 10:00." (`status/danger`), every row and button Disabled.
- Row: icon, name, "Stock: plenty / low / sold out" (low in `status/warning`; sold out = Disabled), price per kg
  with the Trend glyph since yesterday, "Have N". Sell tab: sell prices, "Market wants: some / a lot", rows you hold
  none of are Disabled.
- Footer: Quantity stepper (bounded by cash, stock, or what you hold) with "Total" / "You get" and the amount,
  then "10 min · 2 stamina · cash N" and **Buy** / **Sell**. Example: 10 kg tomato at ₱42 = ₱420; selling 18 kg at
  ₱38 = ₱684.
- Landscape: the Buy / Sell tabs replace the title in the header row so 2-3 rows show above the footer; the list
  scrolls. Tablet and desktop show more rows.

**Changes to earlier tickets:** Light-mode `status/warning` now uses `gauge/rust` and `status/info` uses
`water/700`, because the brighter colours were too faint as text on wood. Sheets may reach 75% of the screen height
(the market with 5 goods needs it); content scrolls past that.

**New components:** `Seed row` and `Market row` (Default, Hover, Selected, Disabled), `Trend` (Up, Down, Flat),
crop icons (`Icon/Corn`, `Icon/Cabbage`, `Icon/Eggplant`, `Icon/Rice`) and seed packets (`Seed/*`) from the pack.
The pack has no rice or cabbage: rice uses its wheat sprite and cabbage its lettuce sprite.

## D-105 result (approved)

Figma page **Stall + Night (D-105)**: stall stocking and stall-open (portrait), the night summary (portrait and
landscape, Dusk) and the landscape stocking editor. The example is a player who bought 30 kg tomato (₱42) and
20 kg cabbage (₱32) at 06:30 and opened the stall at 07:00.

**Stall stocking** (context button at your stall; sheet "Your stall"):
- Top line from `StallSales.reachableShare`: "Morning rush until 10:00. Open now and you meet 88% of today's buyers."
- "Your goods": one `Market row` per good in the bag (trend hidden): "Have 30 kg · keeps 3 days" (spoiling today in
  `status/warning`), the price at the chosen tier, and "List N".
- Editor for the selected good: three `Price chip`s, a line explaining the tier (Cheap = 88% of today's price, more
  buyers, regulars grow; Fair = today's price, regulars stay; Premium = 115%, fewer buyers, regulars drift away),
  the Quantity stepper (bounded by what you hold), "If all sell ₱N", then "15 min · 3 stamina · rent 100 tonight"
  and **Open stall**. Example: tomato Fair ₱85, cabbage Cheap ₱55 (reference price with NPC vendors at 70%).
- Landscape: the list (same layout as the seed picker) drills into a one-good editor ("< Tomato"), so it fits 180 px.

**Stall open** (same entry, later in the day): per listing a Progress bar of sold / listed from
`StallSales.soldBy`, with a note ("Sold out by 09:20. Try Premium or stock more." when `soldOutInMorning`; otherwise
when the next buyer wave comes). **Restock** returns to stocking. There is no close-stall action: unsold goods go
back to the bag at night.

**Night summary** (after going to bed; full panel in Dusk, from `NightSummary` / `PlayerNight`):
- Stall: one `Summary line` per sale ("Tomato · Fair · 30 of 30 +2,550"), sales tax 2%, stall rent.
- Today: what was bought at the market and the day's profit.
- Goods: what went back to the bag and what spoiled (`status/danger`).
- Regulars: old → new, with the reason.
- "Cash now" (Total line), tomorrow's date and weather icon, "Wake at 05:00 with full stamina" (or the late-sleep /
  pass-out wake value) and **Sleep**. Unpaid rent shows as a Cost line "Owed to the Village Fund".
- Landscape: two columns (stall and goods left; today, cash, tomorrow and Sleep right).

**Changes to earlier tickets:** Dusk `status/danger` now uses `peach/400` (berry red was too faint on dark wood).
**New component:** `Summary line` (Kind = Plain, Income, Cost, Total; `Label`, `Amount`, `Show peso`).

## D-106 result (approved)

Figma page **Character + Tutorial (D-106)**: the four character-creation steps (portrait), the Look step in
landscape, Grandma Pilar's day-1 tip with a spotlight (portrait and landscape) and the Village Guide on the phone.

**Character creation** (full screen, panel background; step tabs You / Look / Role / Home, "N of 4", Back / Next,
Start on the last step; later steps are Disabled tabs until reached):
- *You:* Name (`Text field`, 1-16 characters: letters, numbers, space, hyphen, apostrophe), pronouns He / She /
  They (`Choice chip`), birthday = season chips + day 1-28 (`Option picker`), with "Friends get a reminder the day
  before. Gifts count double on your birthday."
- *Look:* the character preview from the Cozy People pack at x2 (x3 in landscape), then `Option picker`s in three
  groups: Body (Skin: 8 tones, Eyes: 14 colours), Hair (Style: 15, Colour: 14), Clothes (Top: 11 everyday tops,
  Colour: 10). Values use the pack's own names ("Brown", "Ponytail", "Overalls", "Blue"); arrows wrap around and a
  swipe on the preview does the same. Pickers instead of colour swatches: 16 px swatches are under the 24 art px
  touch minimum, and 14 hair colours don't fit a phone row. Landscape: the options list scrolls beside the preview.
- *Role:* six `Role card`s (Farmer 2,500 / Vendor 6,000 / Butcher 9,000 / Fisher 3,000 / Worker 1,500 /
  Student 1,000), each with what it starts with and its perk; the list scrolls.
- *Home:* pet Cat / Dog / None ("A stray may show up in your first week"), house colour, a summary of the choices,
  "You can switch your role for free until the end of week 1." and **Start**.
- Landscape: preview left, pickers right, Back / Next in the header row.
- Out of scope here: the world creator's settings (village name, pace, climate years, etc.) belong to the setup /
  host screens.

**Tutorial** (`Tip panel`): Grandma Pilar's portrait, name, "Day 1 · tip 2 of 4", up to three lines of text, "Skip
tutorial" (confirms once) and **Got it**. A tip that asks for an action also moves on when the player does it. The
screen dims (`overlay/scrim`) except a hole around the control or place the tip is about, outlined in
`selected/border`. The panel goes on the side away from the hole and the thing it mentions. Each player has their
own tutorial on a server.

**Village Guide** (phone): one row per tutorial day, Read / New / locked until that day, tap to read again.

**New components:** `Text field`, `Choice chip`, `Option picker`, `Swatch` (house colour only), `Role card`,
`Tip panel`, `Character/Player example`, `Character/Pilar`, `Character/Portrait Pilar`, role icons (`Icon/Bag`, `Icon/Hammer`, `Icon/Cow card`,
`Icon/Rod` from the fishing pack, `Icon/Star`).

**Follow-up for D-103 (HUD):** the hotbar and bag are now in the D-103 frames (see "D-103 addendum"); there is no item wheel.

**Cozy People pack (characters), as used in D-106:** in Drive as split parts (Characters/char1.z01 + char1.zip;
join with `zip -s 0`). Characters use a **32 x 32 frame** (the world stays on 16 px tiles); every sheet is 256 px
per colour column with the same frame grid, so layers stack 1:1: body (`characters/char1-8`, the 8 skin tones),
`eyes/eyes.png` (14 colours, plus blush and lipstick), clothes (tops, `pants`, `skirt`, `shoes`; 10 colours each),
`hair/*` (15 styles x 14 colours) and `acc/*` (hats, glasses, earrings, beard, masks). Animations are in
`separate/` (walk, carry, hoe, water, axe, pickaxe, fish, pickup, hurt, die, ...); frame timings are in `info.txt`.
Festival outfits and accessories (clown, pumpkin, witch, spooky, skull; hats, masks) suit festivals and the cosmetic
shop. Grandma Pilar = tone 5, brown eyes, grey french curls, red dress, shoes.

## D-103 addendum: hotbar and bag (no item wheel)

Added to page **HUD (D-103)** and the Components page. Decided with Nhick: **no item wheel** (the design doc's
Controls section is updated to match).

- **Hotbar** (`Hotbar`, Platform = Touch, Desktop): 5 `Item slot`s, 2 px apart (128 x 24). The held slot is
  Selected; tap a slot to hold it. Stackables (seeds) show their count. Desktop: keycaps 1-5, number keys and the
  mouse wheel switch the held slot; B opens the bag.
- **Held-tool slot + Bag:** in the simpler HUD the hotbar is hidden at rest. One `Item slot` next to the context
  button shows the held tool; tapping it pops up the 5 hotbar slots plus a **Bag** slot (`Icon/Bag`), and they close
  after a pick. Frames: "Simple · portrait · hotbar open".
- **Bag sheet** ("Simple · bag open"): tabs All / Tools / Seeds / Goods, a 6-column grid of `Item slot`s (quality
  stars and counts), the selected item's name and details, **To hotbar** and **Hold**.
- **Context button:** shows what is in reach first (a ripe plant is Harvest whatever you hold); otherwise the held
  tool's action (Water with the watering can, Hoe with the hoe). Long-press does nothing special.
- **Tool icons** (`Tool/Hoe`, `Tool/Watering can`, `Tool/Axe`, `Tool/Pickaxe`): side-view frames of the Cozy People
  tool sprites, wood tier; the pack also has copper, silver and gold for the three tool tiers. Fishing rod:
  `Icon/Rod` from the fishing pack.
- **Simpler HUD (proposal, under review):** frames "Simple · ..." replace the clock card, status panel and phone
  button with one 24 px `HUD/Strip` (weather, time, date, wallet, stamina, phone) and hide the joystick until a
  thumb lands. Not decided yet; the original D-103 frames stay until it is.
