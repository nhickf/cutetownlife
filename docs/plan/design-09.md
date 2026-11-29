# Design sprint D9: festivals and requests

The calendar shows festivals (D-301) and the engine already gives a festival day its demand boost
(`FESTIVAL_BOOM`), but nothing shows what a festival is like to play, and `Mark/Request` (D-801) waits for the
requests feature. D9 designs both from the design doc: two festivals a season (a market fair and a town festival,
never on a payday), contests with prizes from the Village Fund, a ribbon and reputation; and the service board,
where villagers post paid requests that also grow friendship. Same loop: one Figma page per ticket, notes under
"D-90x result", one PR per ticket into `develop`.

| Id | Deliverable | Status |
|---|---|---|
| D-901 | The festival day: the plaza dressed for it, the notices before and on the day, entering a contest (judged and played), the results and prizes, the storm clash; the festival art (bunting, parol, ribbons) | done (PR #97, [Figma](https://www.figma.com/design/ZFzvCc8FGXAENkQCSLPba2), page "Festival day (D-901)") |
| D-902 | Contest mini-games: one shared pattern (a timing bar) used by the rice-planting race, the lantern walk and the repair-and-help contest; Auto's average score; judged contests' scoring shown | done (PR #99, [Figma](https://www.figma.com/design/ZFzvCc8FGXAENkQCSLPba2), page "Contests (D-902)") |
| D-903 | The service board and requests: the board (plaza and phone app), a request card (who, what, pay, skill or license, deadline), taking one, the request mark over the person, finishing it (deliver or do), the reward (pay, XP, hearts, reputation), storm repair requests | done (PR #100, [Figma](https://www.figma.com/design/ZFzvCc8FGXAENkQCSLPba2), page "Requests (D-903)") |
| D-904 | Festival extras: festival stalls for players, the traveling jeweler, comfort buys with short buffs, each festival's own decorations, the Christmas parols on houses | in review ([Figma](https://www.figma.com/design/ZFzvCc8FGXAENkQCSLPba2), page "Festival extras (D-904)") |

**Order:** D-901 first (it frames the rest), then D-903, D-902, D-904.

## D-901 result (done)

Figma page **Festival day (D-901)**: the festival art (our own, `our-art-v4`), the plaza on a festival afternoon
(2x), two contest sheets (judged and played), the results card, the notices, and the festival calendar.

- **The calendar** (design doc, decided): Dry 10 Summer Fruit Fair, Dry 22 Village Fiesta, Rainy 3 Planting
  Festival, Rainy 18 Rainy Day Bazaar, Typhoon 6 Rice Harvest Thanksgiving, Typhoon 20 Neighbors' Day, Cool 12
  Harvest Fair, Cool 25 Christmas Festival (New Year on Cool 27). Never on a payday (15, 28).
- **The day:** mornings stay a normal market. From the Afternoon window the plaza changes: `Deco/Bunting` strung
  across it, festival stalls (players and NPC vendors; D-904), the **contest table** with today's prize ribbon on
  it, and more people about (NPC routines move to the plaza, D-704). The Rainy Day Bazaar is indoors (the
  cooperative room, D-503). The Christmas Festival adds `Deco/Parol` on the lamp posts. Festival music plays at the
  plaza (design doc: festival songs).
- **Notices:** the day before, the Village Daily headline, a line on the phone home and a local notification
  ("Planting Festival tomorrow!"; design doc: Notifications). On the day, the D-403 HUD notice at noon ("The
  festival has started at the plaza."). The calendar's day detail (D-301) names the contest.
- **Entering a contest:** talk to the contest table (context button **Talk** → the contest sheet; D-603). Two
  kinds:
  - **Judged** (best fruit, rice, crop, dish, stall, animal): pick one entry from the bag (item slots with their
    quality; the best is preselected), see the rule ("quality first, then size"), **Enter**. The judges keep the
    entry. Free, uses the Afternoon window.
  - **Played** (rice-planting race, lantern walk, repair-and-help): the rule, the cost (the window and stamina),
    **Auto** (an average score, design doc) or **Play** (the D-902 mini-game).
  - One entry per contest per player. Entries close when the Evening window starts.
- **Results** come at the start of the Evening window, as a card: the top three with ribbons (`Icon/Ribbon
  first/second/third`), prize money from the Village Fund (starting values in `Tunables`: ₱800 / ₱400 / ₱200, doubled at the Village
  Fiesta), reputation (+3 / +2 / +1). Every entrant gets +1 hearts with the organiser. AI neighbours enter too and
  can win.
- **The ribbon** goes to your furniture box (D-805) as a piece you can hang at home; its tooltip names the festival
  and the year. Ribbons count toward the collections book later.
- **Storm clash:** if a typhoon is forecast, the Village Chief (an NPC until players hold the office) moves the
  festival up to 3 days later; the Village Daily and the calendar move it, and a Warning toast says so the day it
  was due. A plain storm only thins the crowd (the engine's storm buyer percent).
- **Dev notes:** the engine's festival days are still `Tunables.festivalDays` ("until core:model has a festival
  calendar"); this calendar is the one to put in core:model (eight festivals, each with its contest kind and its
  goods for the two-day demand rise). The Christmas Festival's New Year on Cool 27 is the same day as the yearly
  inflation step.
- **Art:** `our-art-v4.json` = v3 plus a row at y 136: `Deco/Bunting` (48 x 12), `Deco/Parol` (16 x 16) and the
  three ribbons (16 x 16), drawn by `docs/design/tools/gen_festival.py`; the PNG is on Drive in `Our art (icons,
  FX)`. Code-drawn, so it counts as AI-made for the store AI-content question. The festival stalls use the farm
  pack's market stall for now (it says "Market"; a plain stall is wanted, D-904).
- **Placeholders:** the contest table (a drawn table until D-904 picks a
  pack prop).

## D-902 result (done)

Figma page **Contests (D-902)**: the `Timing bar` component (Width = Normal, Relaxed) and its `Marker`, two frames
of the rice-planting race on the phone, the "Your run" card, and the judged contest's score breakdown.

- **One mini-game for every played contest:** a marker slides back and forth along the timing bar; tap anywhere
  (desktop Space or a click, pad South) when it is over the zone. **Perfect** (green, 6 px) +10, **Good** (yellow,
  24 px) +6, **Miss** +0. Ten beats a run, so a run scores 0–100 plus a small rested bonus (stamina above half: +4).
  Three Perfects in a row speed the marker up a little; a Miss slows it back.
- **Each contest dresses it differently**, same rules:
  - **Rice-planting race** (Planting Festival): each hit plants a seedling in your row; the AI neighbours' rows
    fill beside yours at their own pace (their score comes from their difficulty, D-704).
  - **Lantern walk** (Neighbors' Day, and the Christmas parol contest's walk): each hit is a step; a Miss makes the
    lantern flicker.
  - **Repair-and-help** (Neighbors' Day): each hit is a hammer blow on a fence board.
- **Auto** (design doc: "an average score"): **60**, the same for everyone, no stamina cost beyond the window. The
  "Your run" card shows what Auto would have given, so playing is a choice, not a chore. Entrants are ranked by
  score when the results come (D-901).
- **Relaxed timing:** Settings → **Contests: Normal / Relaxed** doubles both zones (accessibility; no score
  penalty). The bar's Width variant shows it.
- **Judged contests** (no mini-game) score 0–100 from the entry itself, shown on the results card: **quality**
  (Gold 60, Silver 40, normal 20), **freshness** (16 picked today, 2 less for each day it waited), **care** (up to 10:
  the share of the crop's days it was watered, or the animal's days it was fed). Ties go to the earlier entry. A
  dish's quality comes from its ingredients (cooking, later); a stall is judged on its display and stock (D-904).
- **Determinism:** the mini-game runs in the UI; only its final score goes to the engine (`EnterContest(score)`),
  so a server checks one number in range, and AI scores come from SeededRandom.
- **Placeholders:** the seedling (the rice icon until the crop sheet's first rice stage is cut), the speed-up
  rule, the numbers (Tunables).

## D-903 result (done)

Figma page **Requests (D-903)**: the board's Requests tab, a request's detail, finishing a delivery in the talk box,
and the done and expired messages.

- **Where requests live:** the village board at the plaza (D-204's Jobs Board) gets tabs: **Jobs** (shifts, as
  before), **Requests** and **Mine (n)**. The phone's board app shows the same tabs, so requests can be read
  anywhere; taking one works from both.
- **A request card:** the requester's portrait and name, what they want, the pay (`Glyph/Peso`, green), what it
  needs (an item and count, a skill level, or a licence) and the days left. A **Storm** tag marks repair work after
  a typhoon (design doc: repair and cleanup requests fill the board). Requests you can't take yet stay on the list,
  dimmed, with what they need, so they show what a skill opens up.
- **Kinds (design doc: services, catering, hauling):** **Bring** (items to a person: "Bring 5 tomatoes"), **Fix**
  (work at a place: fences, roofs, after storms; Labor or Trades), **Cater** (cooked food for an event; Cooking), and
  later **Haul** (vehicles) and licensed work (check-ups). Villagers post one to three a day, more after a storm;
  each lasts 1–5 days.
- **Detail and taking:** the requester's line in their own words, then pay (paid on completion), what it needs and
  what you have, the cost (window and stamina for Fix), the due day, and the reward (+1 heart, skill XP). **Take
  it** or **Later**. Up to three taken at once ("Mine (3)"; Take is disabled with "You have 3 requests" past that).
  On a server a taken request leaves everyone else's list.
- **The request mark** (`Mark/Request`, D-801) floats over a villager with an open request you could take, and over
  the requester of one you took, until it's done. The map app marks the place for Fix requests.
- **Finishing:**
  - **Bring:** talk to the requester with the items in your bag; the talk box (D-701) offers **Give tomatoes**
    first (D-603's Talk stays the button). Quality doesn't matter unless the card says so ("good quality").
  - **Fix:** walk to the marked place; the context button reads **Fix** (`Icon/Hammer`) with the window and stamina
    cost; doing it plays the D-602 hammer effect and finishes the request.
  - **Cater:** hand the dishes over on the event day (cooking, later).
- **Reward:** float text over the requester (D-601: money, heart, XP), then a Positive toast "Request done: Nita
  paid ₱300." Reputation +1 for each finished request (design doc: reputation from service requests).
- **Expired:** the request leaves your list at night with a morning card line ("Nita found her tomatoes
  elsewhere."). No hearts are lost and nothing is charged: a missed request only misses the reward.
- **Players posting requests** (design doc: hauling between players) use the same card; posting puts the pay in
  escrow like a board buy order (CTL-408's `boardCash`). Designed with Haul, later.
- **Dev notes:** a request is `{id, kind, requester, wants (item + count | skill + level | place), pay, dueDay,
  takenBy?}`; villagers' requests are rolled each morning from SeededRandom (more after a storm); finishing is an
  engine action (`FinishRequest`) checked against the bag, the skill and the place. Pay is a faucet
  (MoneyFlow `REQUEST_PAY`) for villager requests and a transfer for player ones.
- **Placeholders:** the requesters' portraits (all Grandma Pilar's for now), the request counts and pay
  (Tunables).

## D-904 result (in review)

Figma page **Festival extras (D-904)**: the Village Fiesta afternoon with the festival stall slots (2x), renting a
slot, a food cart's comfort buys and the boost chip on the HUD, the traveling jeweler, and the decorations by
festival. New components: three bunting colourways (our art, `our-art-v5`) and the food cart (Cozy Town food
truck, open window; private colour-rect preview).

- **Festival stalls for players** (design doc: extra stall slots): dashed slots on the plaza, numbered. Talk to the
  contest table's clerk or tap a free slot to rent it for the afternoon and evening: rent to the Village Fund
  (starting value ₱150), today's buyers ×1.7 and the festival's own goods higher still (the Fiesta's meat ×1.7),
  stocked with the D-105 stall sheet. One festival stall per player; your own stall stays open in the morning;
  unsold goods come home at night. NPC vendors take the slots nobody rents.
- **Food carts** (design doc: comfort spending): the pack's food trucks, parked at the plaza edge. Snacks restore
  stamina now and may add one short boost: **Refreshed** (actions cost 10% less stamina until the next window). One
  boost at a time; a chip under the stamina bar shows it with its end time. Snacks bought here are liked as gifts by
  everyone (D-703), so they double as small presents. Starting menu: halo-halo, bibingka, pork barbecue, puto
  bumbong (prices are Tunables). The Christmas Festival's cart wears its bow (the pack's red-bow truck).
- **The traveling jeweler** (design doc: at every festival, +50%): a stall with a purple cloth; rings, necklaces
  and charms with what each is for (a proposal later, a loved birthday gift). Ramon the blacksmith, the City jeweler
  and the crafting bench (Mining 6) are cheaper; the sheet says so.
- **Decorations by festival:** the rainbow bunting for the Fiesta and the Fruit Fair; green and yellow for the
  Planting Festival and the Thanksgiving; orange and gold for the Harvest Fair and Neighbors' Day; red, green and
  cream for Christmas. Christmas also puts a **parol** by every house door and on the lamp posts from the first day
  of the Cool season to New Year; the player's house gets one too (a free decoration in the furniture box from Cool
  1). The Rainy Day Bazaar hangs its bunting inside the cooperative room.
- **Art:** `our-art-v5.json` = v4 plus `Deco/Bunting planting`, `Deco/Bunting harvest`, `Deco/Bunting christmas`
  after the v4 pieces on the same row (`gen_festival.py <v3.png> <out> v5`; v4's output is unchanged). The PNG is on
  Drive in `Our art (icons, FX)`. Code-drawn: AI-made for the store question. The food carts are pack art (Cozy
  Town buildings sheet, the food trucks' open frames) and stay private.
- **Dev notes:** a festival stall is a stall with `festivalDay` and its own rent (MoneyFlow `FESTIVAL_STALL_RENT`, a
  transfer to the Village Fund); snacks are consumables with `stamina` and an optional `boost` (kind + until window);
  the jeweler is a shop with a price multiplier of 150%.
- **Placeholders:** the jeweler's stand (a drawn table) and the jeweler's look (Pilar's sprite for now).
