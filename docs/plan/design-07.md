# Design sprint D7: shopkeepers and talking

D-603 made **Talk** the first thing the context button does when a person is in reach, and D5 put a `clerk` spot
behind every counter, but nothing shows what talking looks like, who stands behind the counters, or how a gift
lands. D7 designs it from the design doc's Relationships rules (friendship 0–10 hearts, grown by talking, liked
gifts, requests and working together; one gift per person per day; loved gifts give the most hearts, disliked
gifts lose one; a birthday gift counts double). Same loop: one Figma page per ticket, notes under "D-70x result",
one PR per ticket into `develop`. Characters are Cozy People sprites drawn as private colour-rect components.

| Id | Deliverable | Status |
|---|---|---|
| D-701 | The talk box: portrait, name and role, hearts, the line, and the choices (Gift, Shop at a counter, Bye); a loved gift with its emote | in review ([Figma](https://www.figma.com/design/ZFzvCc8FGXAENkQCSLPba2), page "Talk (D-701)") |
| D-702 | The cast behind the counters: a Cozy People look for each shop owner (Hardware Store, cooperative, wholesale market, eatery), where they stand, their opening hours and what they say when closed | todo |
| D-703 | Gifts: picking a gift from the bag, the reactions (love, like, neutral, dislike), the birthday double, "already had a gift today" | todo |
| D-704 | People in the world: the emote bubbles over heads, name tags on tap, AI neighbours (CTL-313) walking their day, and the profile with hearts and the routine at 2 hearts | todo |

**Order:** D-701 first (every conversation uses it), then D-703, D-702, D-704.

**PO decision needed (D-702):** the design doc names the shop and service owners only by role ("Hardware Store
owner", "cooperative manager", "wholesale market manager"). They need names before D-702; until then the screens
say the role.

## D-701 result (in review)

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
- **Placeholders:** the owner's name (PO), the lines, and Grandma Pilar's look (grey bob and a violet dress until a
  character sheet is decided in D-702).
