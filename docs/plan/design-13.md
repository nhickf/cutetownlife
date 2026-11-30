# Design sprint D13: the wardrobe, eating, and family

Two M2 screens still have no frames, and M3 (Village life) starts with relationships. The wardrobe is where D-1202's
set rewards go ("in your wardrobe") and where festival prizes and shop cosmetics are worn; eating is sprint 6's
CTL-606 (M4's meal cap: eat from the bag and at Mel's eatery). The design doc's Relationships, Romance candidates,
Pets and Marriage between players sections give the rest (decided): hearts with every villager (D-703), dating a
romance candidate, the proposal and the wedding (wedding bands, D-1104), a spouse and children at home, a pet chosen
at character creation, and marriage between players on a server. Same loop: one Figma page per ticket, notes under
"D-130x result", one PR per ticket into `develop`.

| Id | Deliverable | Status |
|---|---|---|
| D-1301 | The wardrobe and eating: the wardrobe (outfits and cosmetics, where each came from, wearing them, what others see), eating from the bag and at the eatery (stamina, the meal cap) | done (#133) |
| D-1302 | Dating: who can be dated, the hearts that open it, asking someone out, a date (an outing with a small scene), being a couple, the heart events on screen | done (#135) |
| D-1303 | The proposal and the wedding: the engagement ring, proposing, the wedding day at the chapel (guests, the vows, the bands), the spouse moving in; marriage between players on a server | done (#137) |
| D-1304 | Family life: the pet (chosen at character creation, its bed and care), a child (arrival, growing up, helping), the family on the phone (People), and the next generation (the endgame's hand-over) | done (#139) |

**Order:** D-1301 first (CTL-606 needs it), then D-1302, D-1303, D-1304.

## D-1301 result (done)

Figma page **Wardrobe + eating (D-1301)** (one section): nine phone frames (2x). New art: five dishes (`our-art-v14`).
Rules are the design doc's Cosmetics and M4's meals (decided).

- **The wardrobe** is furniture (₱1,500, D-805) in your house; standing at it, the context button says **Change**.
  - **The sheet** (AdaptiveSheet): tabs **Hats**, **Tops**, **Bottoms**, **Accessories**; your character large at the
    top as a preview; a grid of slots. An owned item shows where it came from under its name ("Fishing hat · Museum
    set: fish", "Straw hat · Spring festival"); a faded silhouette is one you don't own yet, with how to get it
    ("Complete the miner set at the museum"). **Wear** / **Take off**; the preview changes before you leave.
  - **Wearing it** closes the sheet with a toast ("Wearing the fishing hat"). Cosmetics are looks only (no stamina,
    no luck) and belong to the account; everyone sees what everyone wears, on the map and in photos (D-1203).
- **Eating from the bag:** the bag's **Food** tab lists dishes and raw food with their stamina
  ("+25 stamina"); a line at the top counts **Meals today: 1 of 3 at full value**. Selected food: **Give**, **Sell**,
  **Eat**.
  - **The fourth meal** asks first: "Already had 3 meals today. This one gives +6 stamina, not +25." **Not now** /
    **Eat anyway** (M4: meals after the third give 25%, rounded down).
  - **Stamina full:** **Eat** is disabled with "Stamina is full" (food restores only up to the maximum, 100 + 10 per
    house stage).
- **Mel's eatery:** talking to Mel (Eatery owner, her hearts, D-703) has **Menu**, **Gift**, **Bye**.
  - **The menu:** fried egg with rice ₱45 (+15), vegetable stew ₱95 (+25), fruit shake ₱70 (+20), grilled fish ₱180
    (+30), chicken soup ₱260 (+35). **Eat here** (eaten now, counts as a meal) or **Take away** (into the bag, eaten
    later). The button shows the price: **Order · ₱95**. The peso goes to Mel's eatery (a sink offline; on a server the
    eatery's owner, if a player runs it).
  - **After eating:** "+25 stamina" floats over your character and a toast says **Meals today: 2 of 3**.
- **Art:** `our-art-v14.json` = v13 plus a row at y 312: `Dish/Fried egg with rice`, `Dish/Vegetable stew`,
  `Dish/Grilled fish`, `Dish/Fruit shake`, `Dish/Chicken soup` (16 x 16 each), drawn by
  `docs/design/tools/gen_food.py`; the PNG is on Drive in `Our art (icons, FX)`.
- **Dev notes (CTL-606):** the meal count is per player per day, reset at the night; `EatFood(item)` in core:sim
  checks the count and the maximum, so the bag and the eatery share one rule. A cosmetic is an account item, not an
  inventory item; what a player wears is part of the player state sent to others.
  - **Hats sit on the head, not on a fixed spot:** the head moves between walk frames and directions (it bobs a
    pixel while walking, and faces four ways), so a hat drawn at one fixed offset floats or sinks. Each cosmetic is
    drawn on the body's own 32 x 32 frame grid (one cell per direction and frame, like the pack's character layers)
    and layered over the body cell for cell, so it follows the head with no offsets in code. Where a cosmetic is a
    single 16 x 16 icon (the furniture-box look), the renderer needs a head-anchor table per body frame instead; the
    frame grid is the preferred route. The brim sits about 6 px below the top of the head (on the forehead).
- **Placeholders:** Mel's talk frame stands on the hardware store's background (the eatery inside isn't drawn yet).

## D-1302 result (done)

Figma page **Dating (D-1302)** (one section): nine phone frames (2x). New art: the friendship bracelet and a heart
icon (`our-art-v15`). Rules are the design doc's Relationships and Jewelry, rings and marriage (decided).

- **Who:** the eight romance candidates (Marco, Lena, Dante, Ivy, Paolo, Celine, Raf, Mika); any player can date any of
  them. NPC kids are never candidates.
- **Asking out (8 hearts):** give a friendship bracelet or any jewelry from the bag. At 8 hearts the bag asks first:
  "Ask Ivy out? Jewelry given at 8 hearts asks Ivy to date you. She dates one person at a time." **Not now** / **Ask her
  out**. Below 8 hearts jewelry is just a gift (no card).
  - **Yes:** the talk box line ("A bracelet? For me? ...Yes."), "Dating" beside the hearts, toast "You and Ivy are
    dating".
  - **Already dating someone** (another player): a kind no ("I'm seeing someone. Still friends?"); the bracelet stays
    with you (PO decision: the gift is handed back, no hearts lost).
- **While dating:** the talk box gets **Date** in place of the shop or job button; the role line reads "Nurse · dating
  you". Jewelry counts as a courting gift (1.5x hearts), still one gift a day.
- **Planning a date** (PO decisions): **Date** opens a sheet: three places (**Beach at sunset** free, **Dinner at the eatery** ₱190, you pay for both, **Stroll at the plaza** free), **Today
  18:00** or **Tomorrow**, and **Ask · Beach at sunset**. The partner is free after their work (their day in the
  profile); one date a day; a date takes two hours of the clock.
- **The date:** a small scene at the place: the HUD hides, a dark band at the top, the sunset tint, and two talk beats
  where you pick a reply. The replies don't fail: each beat's better answer (from the person's likes) adds a little
  more.
- **After:** toast "Date with Ivy: hearts up" and the hearts move: a date is worth a loved gift, a good reply a bit
  more (PO decision; Tunables).
- **Heart events** stay the design doc's (2, 4, 6, 8, 10 hearts), played as the same small scene; the profile (D-704)
  lists them: "2, 4, 6, 8 hearts: seen · 10 hearts: next. Then you can propose." The profile also shows "dating you",
  their day and the last date.
- **On a server:** another player gives you jewelry at 8 hearts and you get a card: "Kai asks you out. Date Kai?
  Saying no gives the bracelet back." **Not now** / **Yes, date Kai**. Both have to agree, as for marriage.
- **Art:** `our-art-v15.json` = v14 plus a row at y 328: `Item/Friendship bracelet` and `Icon/Heart` (16 x 16), drawn
  by `docs/design/tools/gen_date.py`; the PNG is on Drive in `Our art (icons, FX)`. The bracelet is a catalog item from the
  design doc's jewelry table: thread and 1 quartz, ₱250, crafted from Mining 2.
- **Dev notes:** dating is a relationship state (none, dating, engaged, married) on the pair; an NPC holds at most one
  partner, so an ask checks it. A date is an action that spends two clock hours and runs a scripted scene with seeded
  reply scoring, so it stays in core:sim.
- **Placeholders:** Ivy uses Nita's sprite and Raf the hardware store owner's; frame 4 stands in the hardware store
  mock; the beach is the farm mock with a sunset tint.

## D-1303 result (done)

Figma page **Proposal + wedding (D-1303)** (one section): nine phone frames (2x), no new art (the engagement ring and
the wedding bands are D-1104's). Rules are the design doc's Jewelry, rings and marriage, Married life and Marriage
between players (decided).

- **Proposing (10 hearts):** give an engagement ring from the bag. The bag asks first: "Propose to Ivy? At 10 hearts
  Ivy says yes. A finer ring makes a bigger wedding: more guests, more reputation." **Not now** / **Propose**.
  - **The proposal** plays as D-1302's small scene (where you stand, the HUD hidden, the love emote): she always says
    yes ("Is that... a ring? Yes. Of course yes!"). The two replies are both warm; the first opens the wedding sheet.
  - **The ring sets the size** (the doc's rings): simple (silver and an amethyst, ₱3,000) about 12 guests and
    reputation +10; fine (gold and a ruby, ₱6,000) about 24 guests and reputation +20, and the wedding day lifts
    market demand like a small festival (PO numbers; Tunables).
- **Setting the day:** a sheet with the place (**The chapel** or **The Village Hall**, both free), the day (the
  first is 7 days out so the village can come; any later free day, never a festival day or a birthday of either
  spouse), and a check that the **Wedding bands (pair)** are in the bag ("In bag"; the button stays disabled
  without them, "Make the bands at the anvil: 2 gold bars, Mining 7"). **Set · Rainy 12, chapel**. The Village Daily
  announces it the next morning, and it shows in the calendar (D-301).
- **The wedding:** at 10:00 on the day, as a town event: guests stand in rows, Grandma Pilar (the chapel caretaker)
  speaks, **Put on the band**. The clock stops during the scene. At the Village Hall the Village Chief speaks instead (Rosa, the AI Chief, until a player wins an election).
- **Married:** toast "Married! You both wear the wedding bands now." The bands are a cosmetic on both, for the rest of
  the game, never sold in a shop (the wardrobe, D-1301, shows them as always worn). The hearts row reads **Married**.
- **Moving in:** the spouse moves into your house the next morning ("Ivy moved in. Her things are in the house.");
  their bed space and one furniture piece of theirs appear (Decorate, D-805, can move them).
- **A daily chore** (an NPC spouse): talking to them gives **Chore**: **Water the crops**, **Feed the animals** or
  **Mind the stall** (done by 09:00; the stall until 17:00, sales go to you). **Every day** or **Just today**; one
  chore a day.
- **Between players:** the proposer gives the ring and the other gets a card: "Kai proposes. Marry Kai? You share a
  house; a joint account is your choice later." **Not now** / **Yes, marry Kai**. Both agree to the day; the wedding
  is a town event on the server. The house and the optional joint account follow the doc (the server owns the
  household; either spouse can run it while the other is offline).
- **Separation** (no frame): from the spouse's profile, a confirm card that says what happens (the doc's split: the
  joint account 50/50, the house to whoever owned it, children stay in the house, no money or reputation cost).
- **Dev notes:** the wedding is a calendar event like a festival (it blocks that day for other weddings on a server)
  and its guest count comes from the ring tier; the chore is a scheduled action the spouse runs in the morning with
  the player's tools and stock, through `reduce`, so it stays deterministic.
- **Placeholders:** Ivy uses Nita's sprite; the beach and the chapel are the farm mock; guests are pack villagers;
  frame 7 stands in the hardware store mock.

## D-1304 result (done)

Figma page **Family (D-1304)** (one section): nine phone frames (2x). New art: the cat, the dog, a pet bed, a pet
treat and a crib with a baby (`our-art-v16`). Rules are the design doc's Pets, Children and Next generation
(decided).

- **The pet** is chosen at character creation (D-106: cat, dog or none; with none, a stray shows up in the first
  week). It lives at home with its own **pet bed** (furniture, placed with Decorate). Standing next to it, the context
  button says **Pet** (the pet's sprite as its icon).
  - **Daily care:** pet it and feed it (a pet treat or any fish or meat from the bag; PO decision); "Mochi purrs.
    Petted and fed today: happy." with the love emote. The doc's perks stay: a dog guards the house and stall and
    sometimes digs up an item on a walk; a cat keeps mice out of storage and sometimes brings a fish.
  - **Neglect:** pets never die or get hurt. After 7 days without care the pet stays with a neighbor (Lita) and a card
    says so in the morning: "Mochi is at Lita's... Visit Lita with a pet treat to bring Mochi home." **OK** / **Show
    on map**. More pets come later from the village; pet skins are cosmetics (D-1301's wardrobe gets a **Pets** tab).
- **Starting a family** (married, either spouse can ask): a card from the bed: "Start a family? A baby arrives in 14
  days. Or adopt through the Village Hall: a child comes home in 7." **Not now** / **Have a baby** / **Adopt** (PO
  numbers; Tunables). On a server both spouses have to agree.
- **The baby arrives** in the morning: "A baby girl! Name: Luz. You can rename her until her first birthday."
  **Rename** / **Welcome, Luz**. A crib appears in the house ("Luz is home. A crib was added to the house."). Each
  child needs a bed of their own from the child stage, so a bigger family needs a bigger house (D-804's ladder).
- **Growing up:** baby, child, teen and young adult over about three years; the child's birthday marks the next
  stage (the doc's calendar). A child goes to the village school (a fee each season; ₱300 here, PO number for the
  Family upkeep line) and gains skills there. Talking to them: **Teach** (one skill a day, a little XP for them),
  **Gift**, **Bye**; hearts as with anyone. A teen can take one simple chore (like the spouse's, D-1303).
- **Family on the phone:** People (D-704) gets a **Family** group at the top; the child's profile shows the stage,
  school skills, the teen chore, the school fee and "At young adult: helper or her own life".
- **Young adult:** they choose (with you) to join your business as a helper or to move out into their own life in the
  village (adds to the population).
- **The next generation:** with a young adult child (year 5 at the earliest), the phone's Settings or the bed offers
  "Retire and play as Luz? Luz starts each skill at half of yours (rounded down), plus what she learned at school.
  You and Ivy stay in the village. Always optional." **Not now** / **Retire**. With no child, an apprentice (an adopted
  child or a young NPC you mentored to 8 hearts) can take over. On a server a player spouse can retire at the same
  time or keep playing.
- **Art:** `our-art-v16.json` = v15 plus a row at y 344: `Pet/Cat`, `Pet/Dog`, `Furniture/Pet bed`, `Item/Pet treat`
  (16 x 16 each) and `Furniture/Crib (baby)` (32 x 24), drawn by `docs/design/tools/gen_family.py`; the PNG is on Drive
  in `Our art (icons, FX)`. The pets need walk frames in four directions before they follow the player (the same
  frame-grid rule as the cosmetics, D-1301).
- **Dev notes:** a child is a household member with a stage, birthday, hearts and school skills; growth and school XP
  run in the night steps; retiring swaps the controlled character and copies skills at half (floor) plus school, so
  it is one `reduce` action and saves stay valid.
- **Placeholders:** Luz uses the player example sprite (child bases still to come); frame 7 stands in the hardware
  store mock.
