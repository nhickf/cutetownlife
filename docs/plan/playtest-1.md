# Playtest round 1: fixes from Nhick's phone (2026-12-07)

Written 2026-12-07 by the PO (claude.ai) from Nhick's two screen recordings of the 2026-12-06 debug APK (atlas v3) on
a Galaxy Z Flip 8 and his notes. These go **before** sprint 9's remaining tickets: a game that traps the player or
lets them walk on water can't be playtested. Status lives in [../STATUS.md](../STATUS.md); decisions in
[DECISIONS.md](DECISIONS.md) (rows of 2026-12-07 for CTL-869 to CTL-876).

Every ticket is Linux-buildable (no device): reproduce with a test first (the bug fails it), then fix. Screens get
headless screenshots, now also in landscape where the ticket says so.

What the recordings showed working, so don't break it: farming, the jobs board and a shift (paid at night), walking
the town, the shopkeepers' talk boxes, the Junkshop, Quarry pass and Hardware Store panels, sleeping and the day
summary, the next morning's card.

## CTL-869: Stuck after sleeping (P0)

Nhick: "after night 7 the player wakes up on day 8 but can't move." Recording 2: slept at home on Dry 7 at 12:00,
the summary and the "Dry 8 · Mon" card showed, then the joystick and the context button did nothing.

- Find why input stays dead after the night: the day card or summary still holding input, a modal flag not cleared,
  a movement lock from Sleep / Enter not released, the player left "inside" with no room, or the world screen's
  state not rebuilt for the new day. Check the pass-out path and waking inside the house too.
- Acceptance: a test that plays sleep → summary → next day's card → move, from the house, and the player moves
  (ViewModel / world state), for several days in a row including day 7 → 8 (the first week's end) and a save loaded
  at night. No other screen keeps a lock after it closes (test the shared lock, if there is one).

## CTL-870: Water and the bridge (collision)

Nhick: "the player was able to walk in the water" and "the user can't cross the bridge." Recording 1: the river
west of the plaza, and its bridge.

- Water tiles block; bridge tiles over water are walkable and win over the water under them (the map's collision
  layer or the tile properties, whichever the village map uses). Check every water body and bridge on the village
  map, and the beach / fishing edge (fishing still works from the bank).
- Acceptance: tests walk the player into water from each side (blocked) and across each bridge end to end
  (passes); a map test lists every bridge and checks a walkable path across it. No other tile changes.

## CTL-871: Furniture in front of a shop counter

Nhick: "the shop is blocked by the furniture." Shop interiors: a counter or the shopkeeper can't be reached, or the
door path is blocked.

- Every interior keeps a walkable path from the door to the tile in front of each counter / shopkeeper and to every
  interaction spot. Shop furniture (fixed or placed) never sits on those tiles; Decorate (CTL-856) refuses a
  placement that would cut any of them, at home too (door to bed, stove, storage).
- Acceptance: a test over every interior checks those paths (fails before the fix); a Decorate test refuses a
  blocking placement with a short message.

## CTL-872: Landscape on phones and foldables

Nhick: "no landscape on mobile." Android locks portrait (`android:screenOrientation="portrait"`).

- Allow landscape on Android (`fullSensor`, or remove the lock) and iOS (the app's Info.plist supported orientations,
  not iosApp/Configuration). Keep the game's state across a rotation (no restart of the day, no lost dialog).
- The HUD and panels lay out for landscape: clock and money in the corners, the tool bar along the bottom, the
  joystick bottom left and the context button bottom right, panels as a side sheet or centred card at most 480dp
  wide; the phone app fits the height. The camera shows more of the world sideways, same zoom.
- Acceptance: headless screenshots of the world HUD, a shop panel, the jobs board, the phone and the day summary at
  915 x 412 dp (and the portrait ones unchanged); a test rotates the activity's state holder and keeps it.

## CTL-873: Coloured boxes in the world (missing sprites)

Recordings: purple, pink and blue rectangles on the ground by the fountain, the market, the farm entrance and the
house: names the world draws that the atlas doesn't have (stalls, signs, mats or markers), drawn as placeholders.

- Find every sprite name the world, the map and the interiors ask for that atlas v3's manifest doesn't list. For
  each: the pack sprite with its pack, file and rect if a design note or Figma names it; otherwise our art drawn by
  script (art-dev), in the pack palette. The atlas rebuilds itself after the merge.
- Add a test that fails when the world or the map refers to a sprite name missing from the atlas lists, so a new
  one can't slip in again.
- Acceptance: the test, and a list in the PR of each name and what it now draws.

## CTL-874: Small text you can read on a phone

Recordings: the Junkshop rules, the job details, the shopkeeper lines and the stamina / XP lines are tiny all-caps
pixel text, hard to read on the Flip.

- Secondary and body text in panels: the body type size from docs/design/tokens.json at least one step up, in
  sentence case (not all caps), and never below a minimum (a token, not a number in a screen). Headings stay pixel
  style. Long rules text gets line spacing and a max line length.
- Acceptance: screenshots of the Junkshop, the jobs board, a talk box and the shift-done card, portrait and
  landscape; a test that panel text styles use the tokens.

## CTL-875: The context button's labels

Recordings: "NOT YOURS", "ENTERED", "SMELT" barely fit the round button.

- Labels are one short word where possible (Enter, Jobs, Smelt, Shop, Water, Sleep, Open; "Not yours" becomes an
  icon with a toast that explains). The text shrinks to fit, never clips; the round button stays the same size.
- Acceptance: screenshots of every label the button can show; a test that each label fits.

## CTL-876: Sleeping early asks first

Recording 2: sleeping at 12:00 ends the day with no warning (half the day lost).

- Sleep before 18:00 asks "Sleep now? The rest of the day is skipped." with Sleep and Not yet. From 18:00 it sleeps
  at once as now. The pass-out at 02:00 is unchanged.
- Acceptance: a test for both sides of 18:00 and a screenshot of the prompt.

## Part 2: the town feels empty and there's nothing to do (Nhick, 2026-12-07)

Recordings: the player is the only person walking; the AI neighbours (players with a brain) are simulated but not
drawn, the seven present villagers stand still at their counters, and after the morning chores the day has no pull.
Sprint 9 already brings talk and gifts (CTL-863) and requests (CTL-865, CTL-866); those move up, and these join them.

### CTL-877: The AI neighbours live in the world

- Draw every AI neighbour as a character in the world (their look from the character creator / cast looks), at the
  place their brain's action happens: their farm plot, their stall at the market (open hours), the jobs site, the
  quarry, the pier, the wholesale market, home at night. They walk between places on the map's paths (no teleport),
  at the time the engine does the action, and stand at the spot while it runs.
- Tap one: a talk box with their name, role, today's line from what they're doing ("Selling corn today, ₱38 a kg")
  and, when they hold an open order or contract, a button to it.
- Engine untouched (rendering and pathing only); brains' worlds give the same numbers.
- Acceptance: a test that each neighbour's drawn place matches its brain's action through a day; screenshots of the
  market with neighbours at their stalls and the farm road at 07:00.

### CTL-878: Villagers walk their day (pulled forward from sprint 9 part B)

- Each present villager gets a schedule (design doc NPC schedules; the PO's stand-ins where the doc is silent): home,
  work hours at their counter (the shop still works only while they're there), a lunch spot, the plaza or chapel in
  the evening, home at night. Weather moves them indoors; festival days follow the festival.
- Walking uses the same pathing as CTL-877. A closed shop says where its keeper is ("Teddy is at the eatery until
  13:00").
- Acceptance: schedule tests per villager over a weekday, a rest day and a rainy day; screenshots of the plaza at
  18:00.

### CTL-879: A little life everywhere

- Ambient life drawn by the world, no engine state: birds that fly off when you walk near, a cat and a dog with a
  sleeping spot, chickens pecking in coops, a tricycle that passes on the main road now and then, butterflies on dry
  days, fireflies on clear nights, lit windows after 18:00. Our art by script where the atlas has nothing (art-dev),
  pack sprites only with known rects.
- Seeded from the world seed and the day (same town, same day, same life), never the engine's random.
- Acceptance: screenshots by day and night; a test that the ambient layer never blocks the player or a tile.

### CTL-880: Something to do every day

- The HUD's "Goals 0/3" becomes Today: three small goals picked each morning from a pool that fits what the player
  has unlocked (water 10 plants, sell to a villager, catch any fish, finish a shift, talk to two villagers, deliver a
  request, put something in the collection...), with a small reward each (₱, XP or a friendship point) and a bonus
  for all three. Tap Today for the list with where to go.
- The phone's home gets a "Today in the village" card: open requests, a villager's birthday, a festival or market
  day, a price spike on the board, a contract due.
- Goal and reward numbers go in Tunables (nested); brains don't get goals (sim worlds unchanged).
- Acceptance: tests that goals fit the player's unlocks and pay once; screenshots of Today and the phone card.

**Queue order after part 1's P0 fixes:** CTL-869, 870, 871, 873, then 877, 878, 863 (talk and gifts), 865 and 866
(requests), 880, then 872, 874, 875, 876, 879, then the rest of sprint 9 (864, 867, 868).
