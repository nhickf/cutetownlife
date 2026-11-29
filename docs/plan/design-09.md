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
| D-902 | Contest mini-games: one shared pattern (a timing bar) used by the rice-planting race, the lantern walk and the repair-and-help contest; Auto's average score; judged contests' scoring shown | in review ([Figma](https://www.figma.com/design/ZFzvCc8FGXAENkQCSLPba2), page "Contests (D-902)") |
| D-903 | The service board and requests: the board (plaza and phone app), a request card (who, what, pay, skill or license, deadline), taking one, the request mark over the person, finishing it (deliver or do), the reward (pay, XP, hearts, reputation), storm repair requests | todo |
| D-904 | Festival extras: festival stalls for players, the traveling jeweler, comfort buys with short buffs, each festival's own decorations, the Christmas parols on houses | todo |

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
  first/second/third`), prize money from the Village Fund (proposal: ₱800 / ₱400 / ₱200, doubled at the Village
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
- **Placeholders:** the prize money, the reputation numbers, the contest table (a drawn table until D-904 picks a
  pack prop).

## D-902 result (in review)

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
