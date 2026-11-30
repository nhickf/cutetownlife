# Design sprint D15: transport and the growing town

The design doc's Transportation (the region map, trips, vehicles, cargo, transport jobs) and Town growth, Growth model
and Endgame sections (decided) are the M5 milestone on screen: getting around the region, owning a vehicle, the
tricycle and jeepney trades, hauling and boat trips, and the village growing into a town with its population, new
buildings and the late game (Tycoon, the next generation, legacy projects, the regional fair). Same loop: one Figma
page per ticket, notes under "D-150x result", one PR per ticket into `develop`.

| Id | Deliverable | Status |
|---|---|---|
| D-1501 | The region map and trips: the map (the village and the places beyond it), planning a trip (time, fare, what's open), riding there and back, arriving | in review |
| D-1502 | Vehicles: buying one (bicycle to jeepney), fuel and condition, repair parts, cargo space, parking, what a vehicle looks like in the world | todo |
| D-1503 | Transport jobs: the tricycle franchise and passengers, a jeepney route, hauling deliveries, boat trips; the pay and the Labor skill | todo |
| D-1504 | The growing town: town levels on screen (village to town), population and the town board, buildings that open, the late game (Tycoon, legacy projects, the next generation, the regional fair) | todo |

**Order:** D-1501, D-1502, D-1503, D-1504.

## D-1501 result (in review)

Figma page **Region map + trips (D-1501)** (one section): nine phone frames (2x), no new pixel art (the region map is
drawn in flat shapes in Figma until its art exists). Rules are the design doc's Transportation (decided): the village is
one walkable map (about 20 min across on foot); the places beyond are separate maps reached by a trip, each opening
with a town project: the coast and pier (fishing pier project, 30 min, ₱20), the quarry (quarry road project, 40 min,
₱25), the city (waiting shed and road repair: the jeep route, 60 min, ₱30 each way) and the island (a later update, 45
min by boat, ₱50); a trip plays as a short ride scene and moves the clock forward; with your own vehicle you pay fuel
instead of the fare; an area loads only when someone is there.

- **The map app** (D-202's Phone · Map) gets a second view, **Region** (the walkable village stays the default): the
  village in the middle with "you are here", roads to the places beyond, the sea and pier on the right, the city at the
  top, the quarry in the hills and the island offshore. A place that isn't open yet is faded and its label says why.
  Tapping a place selects it and the box under the map says how to get there: "City · 60 min by jeep · ₱30 each way",
  "Jeeps 06:00–18:00 from the waiting shed".
- **A place still closed:** "Quarry · opens with the quarry road", "Town project: ₱22,400 of ₱40,000" and "The council
  picks projects; the Fund pays for them." (D-1402's desk and board).
- **Planning a trip** (a sheet from the map or at the waiting shed): how you can go (**Jeep** ₱30 · 60 min; your own
  vehicle with its fuel and time, or "no vehicle"), what's open there and until when, when you arrive and the last
  ride home; **Now** or a later departure (**At 13:00**); **Ride the jeep · ₱30**. Jeeps leave every hour on the hour,
  06:00–18:00 (PO decision; the tricycle charges the same fare inside the area table).
- **The ride:** a short card over the dimmed world (the ride scene): "On the jeep to the City · 09:00 → 10:00 · ₱30
  paid" with a progress bar and **Skip to the City**; the clock moves by the trip's time either way. (The scene art,
  rice fields then the highway, comes with the area maps.)
- **Arriving:** the area map loads and a toast says when the last ride home leaves ("City · 10:00. The last jeep home
  leaves at 18:00.").
- **The last jeep:** a warning toast 30 minutes before it leaves ("17:30 · The last jeep home leaves in 30 min, from
  the terminal.").
- **Missed it** (PO decision): "Stay at the city inn (₱150, the first jeep at 06:00) or take a tricycle home now
  (₱120)." Both are sinks; sleeping at the inn counts as sleeping (the night runs as usual).
- **Going home with cargo:** the jeep carries what you can carry (20 kg on foot, 30 with the backpack); "Goods you
  bought keep aging on the way." More needs a vehicle (D-1502).
- **On a server:** the region map shows where other players are ("Kai is in the City · Lena at the Coast"); tapping a
  name sends a quick message (D-1004). Areas load only while someone is there.
- **Dev notes:** a trip is one action (`Travel(to, by)`) that charges the fare or fuel, moves the clock by the trip's
  minutes and changes the player's area; the departure times and the last ride are data per route, so new areas (the
  island) add rows, not code.
- **Placeholders:** the region map is flat shapes (art to come); arriving in the City uses the farm mock.
