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
| D-203 | Animals: coop and pen sheet (feed, collect, happiness, growth, sell or butcher), buying animals | done ([Figma](https://www.figma.com/design/ZFzvCc8FGXAENkQCSLPba2), page "Animals (D-203)") |
| D-204 | Jobs Board and a shift (job, start times, pay, stamina, hours), and the Skills screen (11 skills, levels, XP bars, next unlock) | done ([Figma](https://www.figma.com/design/ZFzvCc8FGXAENkQCSLPba2), page "Jobs + Skills (D-204)") |
| D-205 | Bank and cooperative on the phone: cash vs savings, deposit and withdraw, small loans (amount, interest, repayments, debt to the Village Fund) | done ([Figma](https://www.figma.com/design/ZFzvCc8FGXAENkQCSLPba2), page "Bank (D-205)") |
| D-206 | Weather and bad nights: storm and typhoon warnings (Village Daily and on the day), the pass-out screen (pay the healer 5% or rest and wake at 70 stamina), the late-sleep notice | done ([Figma](https://www.figma.com/design/ZFzvCc8FGXAENkQCSLPba2), page "Weather + Nights (D-206)") |
| D-207 | Settings: UI scale (desktop), text size, left-handed controls, high-contrast HUD, sound and music, language (English only for now), save backup | in review ([Figma](https://www.figma.com/design/ZFzvCc8FGXAENkQCSLPba2), page "Settings (D-207)") |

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

## D-203 result (done)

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
- **Sell (decided by the PO, engine ticket CTL-315 in sprint 3):** grown animals only, at **today's** price: half of
  what the meat would fetch at the wholesale market today (about ₱5,440 for a ready pig, ₱100 for a hen at base
  prices). The button shows today's price ("Sell 5,312"); a line says it changes with the meat market. A growing
  animal's Sell is disabled with "Ready in N fed days". 5 min · 1 stamina.

## D-204 result (done)

Figma page **Jobs + Skills (D-204)**: Jobs Board, a shift in progress, shift done with a level up, and Skills, in
portrait, plus the Jobs Board and Skills in landscape. Numbers are CTL-204 and CTL-205's; the example player is a
Worker at Labor 1, 12:40.

- **Jobs Board** (the board at the plaza): a header line with the time, stamina, Labor level and the worker's +15%;
  one card per job (pack or app icon, name, where, pay with `Glyph/Peso`) with its start times as chips: past times
  disabled, the chosen one in `selected/*`, the delivery rider's hourly window as one chip per hour. A job with no
  start left today says "Next: 05:00 tomorrow". The chosen shift's card at the bottom: job and hours, where to be,
  4 h · 25 stamina · paid at the end, and **Take the 13:00 shift**.
- **Starting early (decided, no engine change):** the engine only starts a shift on a start time
  (`WorkShift`, CTL-204) and has `Walk(minutes)` for time that costs no stamina. So there is no booking: when the
  player is early, the button reads **Wait, start 13:00** and the app sends `Walk(20)` then `WorkShift`. Two
  actions the engine already has, no reservation to save, cancel or break on a storm or a pass-out. On the start
  time it reads **Start shift**; it is disabled when stamina is too low or no start is left today.
- **Working:** a panel over the dimmed world with the job, the hours, the current time and a progress bar;
  **Watch** (time runs fast, the character works on the site, other players see it) or **Skip** to the end.
- **Shift done:** pay (+₱403, with the worker perk named), stamina −25, Labor XP +37 (core +25%), and a level-up
  card when it happens ("Labor level 2! Shifts now cost 10% less stamina", the new XP bar, 112 / 350 to level 3).
- **Skills:** all 11 skills, the core skill highlighted with "(core)" and its +25% in the header. A started skill
  shows its bar and the next unlock; a skill at 0 XP is one line, "not started", so the list stays short. The four
  unlocks that exist now are named (Farming 2 seeds, Livestock 2 pigs, Business 2 −5% wholesale, Labor 2 −10%
  stamina). Tapping a skill opens its card (landscape shows it beside the list): level, XP to the next level, what
  earns XP, and the unlock ladder.
- **New component:** `Icon/Gem` (Mining, Cozy Farm items). Skill icons reuse pack art: Cabbage, Chick, Coin, Rod,
  Gem, Bag, Hammer, Phone, Star, Heart, Egg.

## D-205 result (done)

Figma page **Bank (D-205)**: the Bank app on the phone, a missed payment morning, and the cooperative counter
(deposit, loan) in portrait, plus the deposit in landscape. Numbers are CTL-206's; the engine's `Deposit`,
`Withdraw` and `TakeLoan` actions and its debt rule (income pays debt first) are what the screens call.

- **Bank on the phone** (read-only, any time): cash vs savings, the season's interest so far ("2% of the lowest
  savings this season, paid on Rainy 28"), the loan (amount, nightly payment, a bar for nights paid, what's left),
  credit score /10 and debt to the Village Fund. Deposit / Withdraw are disabled with "at the cooperative counter,
  08:00 to 17:00 (10 min, no stamina)".
- **Cooperative counter:** tabs Deposit, Withdraw, Loan. Deposit / Withdraw: your money, the amount with − / + and
  quick picks (500, 1,500, All), the balances after, and a warning when the cash left won't cover tonight's rent and
  loan payment. Button "Deposit 1,500", 10 min · no stamina.
- **Loan:** amount chips up to the limit (the limit names the credit score, and halves below 7), then what you pay
  back shown before you borrow: each night (₱188 for ₱5,000), the total and the interest; a warning card with the
  missed-payment rule (it becomes debt, −1 credit, a loan never takes the house or tools). One loan at a time: with a
  loan running, this tab shows it instead.
- **Missed payment:** the next morning's Bank shows a red card (how much, debt, the new credit score), the debt and
  credit in red/amber, and that the next income pays the debt first; withdrawing savings doesn't pay debt but
  protects tonight's payment. There is no "pay debt" button because the engine has no such action.
- Landscape: the counter as a wide panel, two columns (your money and the amount on the left, the result and the
  button on the right).

## D-206 result (done)

Figma page **Weather + Nights (D-206)**: storm warning in the night summary, the HUD on a typhoon day, the morning
after landfall, the 01:30 warning, sleeping after midnight, and passing out. Numbers are CTL-207's and sprint 1's
(day 05:00–02:00, late sleep 90, rest 70, healer 5% capped at ₱500).

- **Warning ahead:** the night summary gets a **Storm warning** section (in `status/danger`) when a storm is
  announced: strength, landing day ("Rainy 11, in 3 days") and what it does; the Village Daily (D-202) carries the
  same card every morning until landfall; the tomorrow line shows tomorrow's weather icon.
- **On the day:** the HUD clock shows `Weather=Typhoon`, the world is darker with rain, and a toast says what
  changes ("Typhoon today: animals stay in"). A super typhoon adds "Market closed today".
- **Morning after:** a panel lists what the storm did, grouped as Your field (per crop: yield −40%, or "harvested,
  safe"), Animals and Village (market stock and prices), then OK. Nothing is shown for a storm that did nothing to
  you.
- **Late nights:** at 01:30 a toast "Bed by 02:00 or you pass out". Choosing Sleep after midnight asks once with
  `Confirm dialog`: "It's past midnight, so you wake at 05:00 with 90 stamina instead of 100." (**Not yet** / **Sleep**).
- **Passed out** (02:00 or 0 stamina): a dark screen, "You passed out", who brought you home, and two choices as
  cards: **Pay the healer** (5% of cash shown in pesos, never more than ₱500, wake with 100) or **Rest** (free, wake
  with 70). The healer is pre-selected only when you can afford it; the button names the choice.

## D-206 addendum: our own weather effects

The packs have no rain or wind, so the effects are our own, drawn in the pack palette (colour variables, no new
colours) on the Components page; the typhoon frame in **Weather + Nights (D-206)** uses them over the town scene.
They are AI-drawn like the phone app icons, so the store "AI content" question applies (decide before release).

- **Overlays (64 x 64, tileable, top world layer, under the HUD):** `FX/Rain light` (near-vertical, sparse),
  `FX/Rain heavy` (slanted, denser; a typhoon stacks two offset copies), `FX/Wind` (streaks with a curl, scrolled
  left fast).
- **Ground and air sprites:** `FX/Splash` (4 frames 8 x 8), `FX/Puddle` (16 x 16), `FX/Ripple` (3 frames 16 x 16),
  `FX/Leaf` (4 frames 8 x 8, tumbling; brown in the Cool season).
- **By strength (renderer):** rain = light overlay; storm = heavy + wind + darker tint + splashes; typhoon = two heavy
  layers + wind + leaves + puddles + the darkest tint; lightning is a one-frame white flash in code.

## D-207 result (in review)

Figma page **Settings (D-207)**: Settings with tabs Display, Sound and Saves (phone portrait), the desktop Settings
panel with UI scale, and two HUD variants (left-handed, high contrast).

- **Display:** *Text and buttons* Normal / Large. Large is the next whole UI scale (3 dp per art px on phones and
  tablets), never a fractional size, so every screen must also fit 120 x 266 art px portrait; the first value follows
  the phone's font size (D1 rule). *Left-handed* swaps the joystick and the context button (hotbar and phone button
  stay). *Vibration*. *High-contrast HUD*. *Language*: English only for now.
- **High contrast = a third mode of the Color collection, `High contrast`** (next to Light and Dusk): light panels
  (`cream/100`), `wood/900` borders and text, darker status colours (`leaf/700`, `gauge/rust`, `berry/800`). The HUD
  and sheets switch to it whatever the time of day; the world keeps its own day/dusk tint (that is the renderer's
  job, not a UI token).
- **Sound:** Music, Sound effects and Ambience volumes (− bar +), Play in background, Mute all.
- **Saves:** cloud backup each morning (Google Play Games on Android, iCloud on iPhone) with the last backup time
  and **Back up now**; **Export** / **Import** a save file (import goes into an empty slot and never replaces a
  save without asking). Server games are saved on the server.
- **Desktop:** Settings opens as the right side panel. *UI scale* Auto / x2 / x3 / x4: Auto = max(2, floor(window
  height / 270)); the options stop at what fits the screen. *Fullscreen*. The key list (rebinding later).
- Toggles are two-option segmented chips (Off / On) so they work with touch, mouse and keyboard the same way.

## Aligned with sprint 3 (Growth model)

Sprint 3 changed rules that D2 screens show. The frames are updated to match:

- **Animals (D-203):** feeding gives 1 Livestock XP per animal fed (CTL-308), so the Feed all line reads
  "15 min · 5 stamina · +4 XP" (+25% for the butcher). Eggs, chicken meat and pork sell at the stall and at the
  wholesale market like produce, so collected eggs go to the bag and show in the stall and market lists.
- **Jobs (D-204), re-aligned with the rewritten CTL-309 (Design Review M1):** flat rates, ₱280 a shift below Labor 4
  and ₱400 as foreman from Labor 4, times the town wage index and the worker's +15% (Labor 1 worker ₱322, Labor 4
  worker ₱460); Labor levels no longer raise the rate. **Two shifts a day**: the header counts "shift 1 of 2", and the
  frame "Jobs Board · both shifts done today" disables every start with **Worked today** after the second. The
  worker perk is now also a half-price first business permit (shown where permits are bought).
- **Skills (D-204):** the Labor ladder lists Lv 4 as the foreman rate (₱400 instead of ₱280); Farming lists quality
  from Lv 3 (gold chance) per CTL-310.

