# Design sprint D7: shopkeepers and talking

D-603 made **Talk** the first thing the context button does when a person is in reach, and D5 put a `clerk` spot
behind every counter, but nothing shows what talking looks like, who stands behind the counters, or how a gift
lands. D7 designs it from the design doc's Relationships rules (friendship 0–10 hearts, grown by talking, liked
gifts, requests and working together; one gift per person per day; loved gifts give the most hearts, disliked
gifts lose one; a birthday gift counts double). Same loop: one Figma page per ticket, notes under "D-70x result",
one PR per ticket into `develop`. Characters are Cozy People sprites drawn as private colour-rect components.

| Id | Deliverable | Status |
|---|---|---|
| D-701 | The talk box: portrait, name and role, hearts, the line, and the choices (Gift, Shop at a counter, Bye); a loved gift with its emote | done (PR #83, [Figma](https://www.figma.com/design/ZFzvCc8FGXAENkQCSLPba2), page "Talk (D-701)") |
| D-702 | The cast behind the counters: a Cozy People look for each shop owner (Hardware Store, cooperative, wholesale market, eatery), where they stand, their opening hours and what they say when closed | done (PR #85, [Figma](https://www.figma.com/design/ZFzvCc8FGXAENkQCSLPba2), page "Cast (D-702)") |
| D-703 | Gifts: picking a gift from the bag, the reactions (love, like, neutral, dislike), the birthday double, "already had a gift today" | done (PR #84, [Figma](https://www.figma.com/design/ZFzvCc8FGXAENkQCSLPba2), page "Gifts (D-703)") |
| D-704 | People in the world: the emote bubbles over heads, name tags on tap, AI neighbours (CTL-313) walking their day, and the profile with hearts and the routine at 2 hearts | done (PR #86, [Figma](https://www.figma.com/design/ZFzvCc8FGXAENkQCSLPba2), page "People (D-704)") |

**Order:** D-701 first (every conversation uses it), then D-703, D-702, D-704.

**PO decision (D-702, decided 2026-11-29):** the shop owners are **Teddy** (Hardware Store), **Carmen**
(cooperative manager), **Rudy** (wholesale market manager) and **Mel** (eatery). Their hours are still proposals.

## D-701 result (done)

Figma page **Talk (D-701)**: four frames and private components (`Char/Grandma Pilar`,
`Char/Hardware Store owner`, `Emote/Love`, `Map/Hardware Store with owner`).

- **Talk box** (a panel at the bottom, full width less 4 px a side): a 32 x 32 portrait (the character's sprite at
  2x, head and shoulders), the name in the Title font, the role under it, and the hearts ("2 of 10" with the heart
  icon). Then the line, wrapped, and the choice buttons in one row. While it is open the joystick, hotbar and
  context button hide; the HUD stays.
- **Choices:** **Gift** (opens the gift picker, D-703; hidden once they've had a gift today), **Shop** for a
  shopkeeper at their counter (opens that counter's sheet: D-104, D-203, D-205, D-401), **Bye**. Talking once a day
  is what gives the talk heart; tapping Talk again the same day gives another line, no heart.
- **Lines:** one short line per conversation, about now: the weather, a storm coming, their routine, a request.
  Tapping the box shows the next line if there is one. Words come from the NPC's data, never in code.
- **A loved gift:** the emote bubble (Cozy People emoticons, `Emote/Love`) pops over their head for 1.5 s, the
  hearts go up with a green "+1", and they answer with a thank-you line ("Sweet rice cake! You remembered.").
- **Shopkeeper:** the Hardware Store owner behind the counter (the room at the indoor zoom, D-504), with **Shop**,
  **Gift** and **Bye**. Shopkeepers have hearts like everyone else.
- **Landscape:** the box is centred at the bottom, 260 px wide, so the two people stay in view above it.
- **Placeholders:** the lines, and Grandma Pilar's look (grey bob and a violet dress until a
  character sheet is decided in D-702).

## D-703 result (done)

Figma page **Gifts (D-703)**: the gift picker on Grandma Pilar's birthday, the four reactions, and the talk box
after a gift.

- **Picker:** **Gift** in the talk box opens the Bag sheet titled "A gift for <name>", same tabs and grid; tools
  are Disabled (they can't be given). A banner on their birthday: "Her birthday today: a gift counts double". The
  selected item's line says whether you've given it to them before and what they love, when you know it (the
  Calendar's birthday detail shows loved gifts, D-301; a reaction you've seen is remembered). **Give** and **Back**.
- **Reactions** (the doc's rules: loved gives the most hearts, disliked loses one, one gift per person per day):
  | Reaction | Emote | Hearts | Example line |
  |---|---|---|---|
  | Loved | heart | +1 heart (the most) | "Sweet rice cake! You remembered." |
  | Liked | smile | toward the next heart | "Oh, that's nice of you." |
  | Neutral | flat | a little | "Thank you." |
  | Disliked | frown | −1 heart | "Oh. I don't really... thank you anyway." |

  The emote pops over their head for 1.5 s, the hearts line updates with a green "+1" or a red "−1", and the line
  is the NPC's own. On their birthday everything counts double and a loved gift gives an extra heart (doc).
- **After a gift:** the talk box loses **Gift** for the rest of the day and the line thanks you again ("Thank you
  again for the rice cake, dear. On my birthday, too!").
- **Placeholders:** the points behind "toward the next heart" and "a little" (the doc gives only loved = most and
  disliked = −1 heart), and every line.

## D-702 result (done)

Figma page **Cast (D-702)**: the people behind the counters (Cozy People looks, private components) and the talk
box at closing time.

| Name (decided) | Role (doc) | Where | Hours (proposal) | When closed |
|---|---|---|---|---|
| Teddy | Hardware Store owner | behind the counter, `clerk` spawn (D-502) | 08:00–18:00, every day (the doc and the engine; PO decision for #154) | "Closed for today. Back at eight!" |
| Carmen | Cooperative manager | the Bank window, `clerk-bank` (D-503); a clerk runs Animals and feed (`clerk-animals`) | 08:00–16:00, Monday to Friday | "The cooperative opens at eight." |
| Rudy | Wholesale market manager | inside the market counter, `clerk` (D-503) | 05:00–10:00, every day (D-104, decided) | "Market's done for today. Come early!" |
| Mel | Eatery owner | the eatery counter (the map already says "Eatery (Mel)") | 06:00–20:00, every day | "Kitchen's closed, sorry!" |

- **Looks:** one Cozy People combination each (body, eyes, clothes, hair colour), fixed per character so a player
  learns who is who; Grandma Pilar keeps the grey bob and violet dress from D-701.
- **Open hours:** the owner stands at their spot and **Shop** works. In the last 20 minutes the line says so ("We
  close at five. Quick, what do you need?"), and an open sheet stays usable until you close it.
- **Closed:** the door still opens but the counter is empty; facing it, the context button is Disabled with
  **Closed**, and tapping it shows the owner's closed line with the hours as a toast (D-603). The owner follows
  their routine elsewhere (home, the plaza, church on Sunday: the doc's NPC schedules, D-704).
- **Needs the PO:** the three proposed hours (only the market's hours are decided). The names are approved.
  **PO decision for #154 (2026-11-30):** the Hardware Store keeps the design doc's 08:00–18:00, every day (the
  engine's `hardwareOpens` / `hardwareCloses`); its closing-soon line says six, not five. Where the doc names a
  shop's hours (it gives the eatery 06:00–21:00), the doc's hours win over these proposals.

## D-704 result (done)

Figma page **People (D-704)**: name tags in the world, the **People** app (list and profile) and the phone home
with its ninth tile.

- **Name tags:** tapping a person who isn't in reach shows a small tag over their head for 2 s: the name, and for
  AI neighbours their role and "AI" ("Nita · Farmer · AI", the doc's AI marker). Tapping the tag opens their
  profile. In reach, the context button reads **Talk** (D-603) and no tag is needed. Desktop: hovering shows the
  tag.
- **AI neighbours** (CTL-313: real players with a brain) walk their day like anyone: to their plots, the market,
  their stall. They can be talked to and given gifts like NPCs, and they show in the People app under **AI**.
- **People app** (phone, `Icon/Heart`, the ninth tile in the 3 x 3 grid): tabs All / Shops / AI; a row per person
  you've met: portrait, name, role, birthday, and a hearts bar with the level number. Unmet people don't show.
- **Profile:** portrait, role, hearts bar ("4 of 10"), birthday; **Gifts** (what they love and dislike once you
  know it, and today's gift); **Their day**, shown from 2 hearts (the doc: their routine shows in their profile at
  2 hearts) with the rainy-day and Sunday changes; **Heart events** at 2, 4, 6, 8 and 10 hearts, seen or next.
- **Emotes** stay for reactions (D-703); a "has a request" bubble waits for the requests feature and new art.
- **Placeholders:** the routine times, the heart-event names, Teddy's birthday (not in the doc) and Mel's (Rainy 11,
  from the D-301 example season).

