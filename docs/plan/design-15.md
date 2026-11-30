# Design sprint D15: transport and the growing town

The design doc's Transportation (the region map, trips, vehicles, cargo, transport jobs) and Town growth, Growth model
and Endgame sections (decided) are the M5 milestone on screen: getting around the region, owning a vehicle, the
tricycle and jeepney trades, hauling and boat trips, and the village growing into a town with its population, new
buildings and the late game (Tycoon, the next generation, legacy projects, the regional fair). Same loop: one Figma
page per ticket, notes under "D-150x result", one PR per ticket into `develop`.

| Id | Deliverable | Status |
|---|---|---|
| D-1501 | The region map and trips: the map (the village and the places beyond it), planning a trip (time, fare, what's open), riding there and back, arriving | in review |
| D-1502 | Vehicles: buying one (bicycle to jeepney), fuel and condition, repair parts, cargo space, parking, what a vehicle looks like in the world | in review |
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

## D-1502 result (in review)

Figma page **Vehicles (D-1502)** (one section): nine phone frames (2x), no new art (vehicle sprites are still to
come). Rules are the design doc's Vehicles: speed and cargo (decided): on foot 20 min across the village and 20 kg (30
with the backpack); kariton ₱600, 60 kg; bicycle ₱1,200, 12 min, less stamina, 30 kg; motorcycle ₱12,000, 7 min, 40 kg
and 1 passenger, ₱20 fuel a day used, a driver's license; tricycle ₱18,000 or leased ₱300 a day, 8 min, 150 kg or 3
passengers, ₱30 fuel, license and a franchise to carry passengers; multicab ₱60,000 (Town), 400 kg, ₱50 fuel; jeepney
₱120,000 (Town), 16 passengers or 300 kg, ₱80 fuel, a professional license and a route franchise; small bangka (fisher
kit or ₱4,000) and motor bangka (₱30,000 after the pier, ₱60 fuel a trip); the driver's license is a short quiz at the
Village Hall (₱300), the professional one a harder test at Town; every vehicle has a condition bar and breaks down
more often below half; a mechanic (Trades) or the repair shop fixes it; rain slows bicycles and karitons on dirt
roads; vehicles left outside in a typhoon can be damaged unless parked in a garage or a covered terminal.

- **Buying** (PO decision on where): Teddy at the Hardware Store sells the kariton, the bicycle, the motorcycle and
  the tricycle (and leases tricycles); the multicab and the jeepney come from the City motor shop once the village is
  a Town (shown greyed "Town" until then); boats at the pier. The sheet lists each vehicle with its cargo, time and
  price; **Buy** / **Lease**; "Prices follow the fuel index." A motor vehicle without a license shows "License needed"
  on its button and links to the test.
- **The license test:** at the Village Hall, "₱300: 5 quick questions about the road. Pass with 4." **Take the test ·
  ₱300**; one question a screen with three answers ("How many passengers can a tricycle carry?"); a failed test can be
  retaken the next day (the fee again, PO decision).
- **Your vehicle** (a **Vehicle** tab in the bag, PO decision): condition with a bar, fuel ("₱20 a day used", paid at
  night for the days you rode), cargo in use, where it's parked (and whether that's covered), the license; **Ride** /
  **Park**; **Find a mechanic**.
- **Riding:** getting on is the context button next to the parked vehicle; the HUD shows a small vehicle chip and the
  walk speed changes; a toast the first time ("On the bicycle: 12 min across the village, less stamina."). One Walk
  action per tiles crossed scales with the vehicle's speed (D-103's rule).
- **A breakdown** (a seeded roll once the condition is under half, rising as it falls; PO numbers in the M14 list):
  "Broke down. Condition was 38%. Walk it home, or ask a mechanic to come (a ₱250 service request)." **Walk it home** /
  **Call a mechanic**.
- **Repairs** at the repair shop or by a player mechanic (the request goes to the service board): parts (a spark plug
  ₱120) plus labor (₱150), ready later that day; **Repair · ₱270**. Repairs bring the condition to 100%; condition drops
  a little with each day ridden (PO number).
- **Parking:** a warning toast the evening before a typhoon ("Typhoon tomorrow: park the tricycle in a garage or the
  covered terminal, or it may be damaged."). Damage is a condition hit, never a lost vehicle.
- **Cargo:** loading a vehicle is a sheet with what's in the bag and its kg against the limit ("120 of 150 kg"); over
  the limit, the last item stays behind; goods age as usual on the way.
- **Dev notes:** a vehicle is an owned asset with condition, fuel used and a parking spot; its speed and cargo come
  from the vehicle table (data), its fuel is a sink at night, and its value counts in net worth and the land tax's
  property value (like tools, E2).
- **Placeholders:** no vehicle sprites yet (frame 5 shows the player on foot); sheet icons stand in for vehicle icons.
