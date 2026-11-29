# Design sprint D4: economy round 2 on screen

Round 2 of the Design Review (E1–E5, decided in the design doc; engine tickets CTL-402 to CTL-408 in
[sprint-04.md](sprint-04.md)) adds things players see: tools that wear and get repaired, stall and house upgrades,
upkeep and land tax, a wish list, economy events, the 12% wholesale spread, corn as feed and trading on the
marketplace board. D4 puts them in Figma before the M2 screens are built, with the same loop as D1 to D3: one page
per ticket, portrait and landscape, notes here under "D-40x result", one PR per ticket into `develop`.

| Id | Deliverable | Status |
|---|---|---|
| D-401 | Hardware Store (tools: tier 2 and repair; stall display and ice box; house upgrade 1) and tool condition on the hotbar (worn = +20% stamina) | done ([Figma](https://www.figma.com/design/ZFzvCc8FGXAENkQCSLPba2), page "Hardware Store (D-401)") |
| D-402 | Upkeep and the wish list: land tax and repairs in the night summary and the Bank, upcoming bills, and a wish list (the next thing to save for) | in review ([Figma](https://www.figma.com/design/ZFzvCc8FGXAENkQCSLPba2), page "Upkeep + Wish list (D-402)") |
| D-403 | Economy events: the Village Daily headline and the announcement days ahead, a HUD notice on the day, an event chip and price arrows on the market screens, the host setting Normal / Low / Off | in review ([Figma](https://www.figma.com/design/ZFzvCc8FGXAENkQCSLPba2), page "Economy events (D-403)") |
| D-404 | Round 2 updates to existing screens: piglet ₱1,000 and the butcher's permit held from day 1 (D-203), corn as feed (D-203), buy and sell prices 12% apart at the wholesale market (D-104), stall cap 35 (D-105), board orders at the wholesale midpoint (D-302) | in review ([Figma](https://www.figma.com/design/ZFzvCc8FGXAENkQCSLPba2), edits on the D-104, D-105, D-203, D-302 and D-403 pages) |

**Order:** D-401 and D-402 first (CTL-407 builds them), then D-403 (CTL-406), then D-404 (small edits, any time).

## D-401 result (done)

Figma page **Hardware Store (D-401)**. Rules from CTL-407 / CTL-311 and the doc's price ladder; the store is open
08:00–18:00 and buying takes 10 min, no stamina (CTL-311).

- **Tabs Tools / Stall / House.** One row per item: icon, name, what it does in one line, the price with
  `Glyph/Peso`, and the action ("Upgrade", "Repair", "Buy", "Owned").
- **Tools:** each tool shows its tier and its **condition** as a bar (green, amber under 50%, with "+20% stamina"
  in `status/warning` when worn). Repair costs 10% of the tool's price and fills the bar; tier 2 saves stamina.
  **Placeholders until CTL-407 sets them:** tier-2 prices (hoe ₱600, watering can ₱800, inside the doc's ₱300–2,000
  band) and repair costs (₱30 / ₱40, 10% of a tier-1 value of ₱300 / ₱400). The effect line says only "less stamina
  on every plot" because the doc doesn't give the saving yet.
- **Stall:** display ₱3,000 (+15% buyers at that stall), ice box ₱4,000 (+2 shelf days); "Owned" once bought.
- **House:** house upgrade 1, ₱25,000: more storage (a bigger chest; slot count from CTL-407) and +10 max stamina
  (100 → 110), and the land tax it brings, shown before buying (1% of the property value a season; ₱250 in the
  frame). Short of money, the button says how much more is needed ("Need 16,550 more"); **Add to wish list**
  sends it to D-402's wish list. Builders finish overnight.
- **Landscape:** the store as a wide panel; rows in two columns.
- **Hotbar:** each tool slot gets a 1 px condition bar under the icon; a worn tool's bar turns amber and the
  first use that day shows a toast "Worn hoe: +20% stamina. Repair at the Hardware Store".

## D-402 result (in review)

Figma page **Upkeep + Wish list (D-402)**: the night summary at the end of a season, the Bank with bills, the Wish
list app (portrait and landscape) and the phone home with its tile. Rules from CTL-407 and the doc's price ladder
("Keeps costing": tool wear, fuel, feed, plot rent, land tax, upkeep, school fees).

- **End of season in the night summary:** a section that names what left for the Village Fund (land tax, permit
  renewals), any worn tool to repair before the next season, and the top wish with how much is saved.
- **Bank, "Bills coming up":** tonight's loan payment, the season-end land tax (1% of the property value) and
  permit renewals, each with its day, and **Keep for this season** (their total) so the player knows what cash to
  hold back. A **Repairs** card lists worn tools with their repair price. Bills come out of cash at night; short
  cash becomes debt to the Village Fund, like a missed loan payment (D-205). Plot rent joins the list once CTL-310's
  leasing has a price; fuel and school fees once vehicles and school exist.
- **Wish list (new phone app, `Icon/Star`):** what you have (cash + savings), then one card per wish with its
  price, why it's worth it (payback days, or comfort), and a bar of how much is saved. The first affordable wish
  sits on top in `selected/*` with a button to the store that sells it. **Ideas for this stage** come from the
  price ladder for the player's season (weeks 1–2: tools, backpack, bicycle; seasons 1–2: stall upgrades, a second
  plot, chickens, kitchen set…), so there is always a next thing to want. The top wish shows in the night summary.
  The badge counts wishes you can afford now.
- **Phone home:** Wish list joins as the eighth app.
- **Landscape:** the wish list as a wide panel, cards in two columns.

## D-403 result (in review)

Figma page **Economy events (D-403)**, from the doc's Economy events table and CTL-406. Every event uses the same
four places, so a new kind needs only words:

- **Announced (Village Daily):** a `status/warning` card under the weather, "Coming up · <event>", with the day it
  starts, how long it lasts, what gets dearer or cheaper and one thing to do now (the doc's "How players respond"
  column). The outlook line repeats it in market terms. The days ahead come from the doc (fuel hike 3, conflict 5,
  drought 7, bumper harvest 2, animal disease 3). Storms keep their red card; events are orange so the two never
  look alike. A conflict overseas shows only as news ("Oil up abroad"), never as a war on screen.
- **First day (HUD):** a `Warning` toast, "<event> starts today: <biggest change>". Once, on the first morning.
- **While it runs (markets):** an event chip under the opening hours, "<event>, day N: <what it changes>", and the
  price arrows show the effect (fuel hike: corn and rice, the goods brought from outside, go up; bumper harvest:
  that crop goes down). The chip pushes the list down a row; the list scrolls.
- **Animal disease:** the same chip on the butcher's and the Animals screens; Sell and Butcher for the affected
  animal are disabled with the reason ("Swine fever: pork can't be sold until Cool 12"). Drawn in D-404
  ("Pen · swine fever").
- **Host setting:** Settings gets a **World** tab for the host (solo: the player): Economy events and Incidents,
  each Normal / Low / Off. Off: none; festivals stay in the calendar. A change starts next season, and an event
  already running finishes (CTL-406 schedules events at the start of a season). Other players don't see the tab.
- **Placeholders:** "+15%" for outside stock (the doc gives +10–20%), "Low = fewer and milder" (no number yet:
  CTL-406 picks it), and the prices in the frames.

## D-404 result (in review)

Round 2 numbers on the screens that already exist (edited in place, so the pages stay the reference):

- **Animals (D-203):** the Livestock permit card says "Held from day 1 for your role" with ₱250 a season, renewed
  at season end (CTL-402; buying it for a second role stays ₱2,500 and shows only to players without it). Piglet
  ₱1,000. **Corn as feed** (CTL-404): coops and pens show "Feed 3.4 kg · corn 6 kg" and how many days that lasts;
  Feed all uses feed first, then corn from the bag (1 kg = 1 kg), and the store says so under the feed card.
  New frame **Pen · swine fever** (the D-403 animal disease): the event chip, Butcher and Sell disabled with the end
  day, and what to do (keep feeding, a vet visit or the vaccination upgrade; healthy farms sell at a premium after).
- **Wholesale market (D-104):** buy and sell prices sit 12% either side of the middle price (CTL-404): tomato
  ₱45 to buy and ₱35 to sell around a middle of ₱40, and the same for every good and frame (late hours +10% on top).
  The opening line says it: "Buying costs 12% over the middle price…", "Selling pays 12% under the middle price…".
- **Stall (D-105):** the price line adds "Shows up to 35 a good" (CTL-402 `stallCap`); the example lists 35 of
  40 kg. The 1.5x-of-yesterday allowance (at least 20) stays out of the copy; the night summary's "30 of 30" sold
  already tells the player what showed.
- **Market board (D-302):** the post-an-order price starts at the wholesale middle and the hint names both sides
  ("Wholesale: buy 27, sell 21. The middle, 24, suits you both."), fee 3% of the total. AI neighbors' orders sit at
  the middle too and show the wholesale range ("wholesale 21–27"), as CTL-408's farmer brain posts them. The Prices
  tab is headed "Today, middle price".
- **Economy events (D-403):** the two market frames use the same new prices.

