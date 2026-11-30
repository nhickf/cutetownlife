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
| D-1503 | Transport jobs: the tricycle franchise and passengers, a jeepney route, hauling deliveries, boat trips; the pay and the Labor skill | in review |
| D-1504 | The growing town: town levels on screen (village to town), population and the town board, buildings that open, the late game (Tycoon, legacy projects, the next generation, the regional fair) | in review |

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

## D-1503 result (in review)

Figma page **Transport jobs (D-1503)** (one section): nine phone frames (2x), no new art. Rules are the design doc's
transport jobs (decided): the tricycle franchise from the Village Hall (₱1,500, then ₱150 a season) and the terminal
line; NPC passengers at the terminal and stops, more at the buyer waves, school times, paydays and on rainy days; a
ride is a short drive (tap to auto-drive) paying ₱15 inside the village or the area fare outside; leasing is the
boundary system (₱300 a day to the owner, a player owner keeps it, so a fleet is a tycoon path); owning should pay back
in about 15 days of full driving against leasing; players can ride another player's tricycle (the fare goes to that
driver) and an AI tricycle is always there; the jeepney route franchise (₱5,000, Village–City, Town and City) runs on a
schedule with up to 16 riders, driven by the owner or a hired driver; hauling and delivery from the service board and
supply contracts, paid by weight and distance (a delivery rider on a bicycle or motorcycle, a hauler on a multicab);
boat trips after the pier in the Dry and Cool seasons, cancelled by the Daily's storm warning.

- **The franchise:** a card at the Hall: "₱1,500 at the Village Hall, then ₱150 a season. It lets you carry passengers
  and join the terminal line." **Get it · ₱1,500**.
- **The terminal line:** park at the terminal and you join the line; a toast says where you are ("you're 2nd in line,
  behind Raf. Rainy days bring more riders."). Riders go to the first in line; Raf (the NPC driver) and the AI
  tricycle fill in when no player drives.
- **A passenger:** "Celine, to the market. ₱15 inside the village; she pays when you arrive." **Pass** / **Take her**.
  Passing costs nothing but the rider goes to the next in line.
- **The drive:** "To the market · Tap to auto-drive · 3 min." with a progress bar; **Drive** (auto-drive along the
  road; the clock moves by the drive's time, like D-1501's ride).
- **A day of driving** (the night card's transport lines, also on the phone): rides in the village, fares to other
  areas, a boundary from a player who leases your second tricycle ("+₱300: the fleet path"), fuel at night, the net.
- **A jeepney route** (Town): the route franchise, the trips (06 · 09 · 12 · 15 · 18, the same hours as D-1501's jeeps),
  the fare, riders a trip, **Drive** or **Hire a driver** (a helper with a daily wage, ₱250 here as a PO number).
  "More players with city jobs means more fares."
- **Hauling** (the service board's **Deliveries**): requests with from → to, kg and pay; **Fits my vehicle** / **All**.
  Pay (PO numbers; Tunables): ₱1.50 a kg inside the village (₱20 at least), ₱3 a kg to another area. Delivering on a
  supply contract (CTL-511) counts as the farmer's delivery.
- **Boat trips:** the pier's sheet with today's trips (deep-sea fishing ₱120 a seat, PO number), who's booked, the fuel
  (₱60 a trip), the island as a later update; **Start the 07:00 · ₱600**. A storm warning cancels the day's trips
  ("Booked fishers get their fare back.").
- **Labor skill:** driving, hauling and boat trips give Labor XP per ride or delivery (the per-unit rule of B5; the
  numbers come from the sim). Mechanics (Trades) get repair requests from breakdowns (D-1502).
- **Dev notes:** passengers are seeded arrivals per stop and hour (the wave, school and payday curves), assigned to the
  first driver in line; a ride, a delivery and a boat trip are actions with their minutes and pay, so AI drivers (the
  brains) and players run the same rules.
- **Placeholders:** no tricycle, jeepney or bangka sprites yet; the world frames use the farm mock.

## D-1504 result (in review)

Figma page **Growing town + late game (D-1504)** (one section): nine phone frames (2x), no new art. Rules are the
design doc's Town growth (the levels: Village at the start; Town at 300 residents and 3 town projects (road, public
school, health center) with a Mayor, Vice Mayor, Town Council, police and fire station, the public school, health
center, rural bank, restaurant, repair shop and barber shop and their jobs; City at 1,000 residents and 3 big projects;
growth pace Slow / Normal / Fast, on Normal a Town in about two years and a City in five to six; a job opens only when
its building exists; never back down a level, but buildings close while the town's money is short) and the Endgame
(ranks by net worth up to Village Tycoon at ₱1,000,000; the late game of Design Review M8: Town-level legacy projects
from year 2; legacy projects ₱200,000–₱1,000,000 paid from the Fund and donations (central park, founder's statue,
beach resort, a sports venue with the league finals, your own festival); the regional fair from Town level, Cool 20 in
the City, against 3 AI villages; growing pains at City level, reported in the Daily; the next generation is D-1304).

- **The town board** (at the Hall, a sheet): the village's name and level ("Bagong Nayon · Village"), the residents
  against the next level ("214 of 300"), each required project as built or with its Fund progress, the growth pace;
  "A Town opens a mayor, police, a school, a rural bank and new jobs." **Next level** / **Projects**; **Give to the
  Fund** (a donation, a transfer to the Fund; donors are listed on the project's plaque).
- **Village to Town:** the morning after the last condition is met, a card: "We're a Town! 300 residents and three
  projects. New: a Mayor and council, police, a fire station, a public school, a health center, a rural bank, a
  restaurant, a repair shop and a barber." **See what opened**. The next election fills the new offices (the Village
  Chief becomes the Mayor until then, PO decision).
- **What opened:** each new place with its job; **Open the Jobs Board** (D-204). New buildings appear on the village
  map the same morning.
- **A building closes** (a warning toast) while the Fund can't pay a building's upkeep: "the health center closes
  until it's paid back. Its jobs pause." It reopens the night the Fund covers it.
- **Village Tycoon:** a rank-up toast at the night ("Net worth ₱1,000,000. A plaque goes up in the Hall of Fame."); the
  earlier ranks (Known at the Market ₱50k, Entrepreneur ₱250k) use the same toast.
- **Legacy projects** (the sheet from the town board once they open): each project with its cost (PO numbers inside
  the doc's ₱200,000–₱1,000,000: central park ₱200,000, founder's statue ₱300,000, the sports fest court ₱400,000, your
  own festival ₱250,000, the beach resort ₱1,000,000); **Donate** / **Vote** (the council picks the next one as for any
  project); **Donate · ₱10,000**. The statue ends the founder's story; donors' names go on each plaque.
- **The regional fair** (Cool 20, a trip to the City): pick who enters for the village in best crop, best dish, prize
  animal, best stall and the basketball finals (players and NPC villagers, the best of each by default); **Send our
  entries**. Judged like the festival contests (D-901), against 3 AI villages.
- **The fair is won:** "Best crop and best stall went to Bagong Nayon. A trophy for the Village Hall, and more tourists
  all next year." **Hang the trophy** (the trophy is furniture at the Hall; the win is a Hall of Fame plaque).
- **Growing pains (City):** the Daily and a warning toast name the problem and its fix ("Traffic: trips are 25% slower
  until the council builds a terminal or caps franchises."); pollution and the others follow the same pattern.
- **Dev notes:** the town level is part of the town state (Town.kt's population and projects); promotion runs in the
  night's town step; each level's buildings, offices and jobs are data, so the Province capital (a later update) adds
  rows; ranks read netWorth at the night.
- **Placeholders:** no town-level art yet (new buildings, the trophy, the statue); world frames use the farm mock.
