# Sprint 7: fishing and mining (M2)

Fisher is one of the starting roles, but the engine has neither fishing nor mining (the simulator seats a farmer in
the fisher's chair). Sprint 7 builds both in the engine and the simulator first, so the economy stays measured, then
puts fishing on screen. Mining's screens follow in sprint 8 with the design track's D11 frames, alongside the rest
of the M2 screens (animals, jobs, bank, phone apps, storms, settings, a device pass).

Rules and numbers: [fishing-mining.md](fishing-mining.md) (Design Reviews F1, F2, M12, M13). Every number is a
Tunable; new items go into `core/sim/catalog/items.json`; engine rules stay deterministic (`SeededRandom` streams of
their own, so adding fishing doesn't move the weather or the events). Status lives in [../STATUS.md](../STATUS.md).

Order: 701 → 702 → 705 → 707 → 708 · 703 → 704 · 706 last. 705 needs the design track's D-1101.

## CTL-701: Fishing in the engine (F1)

- Items: tilapia, milkfish, round scad, squid, crab, tuna, giant grouper (category `FISH`, prices and shelf days
  from fishing-mining.md), bait.
- `Role.FISHER` (start ₱3,000, bamboo rod, license held, small bangka), its perk (rare fish +5%).
- Actions: `Cast(spot, timing)` (timing = AUTO or a 0..100 score from the mini-game; ≥ 90 counts as perfect),
  `SetTrap` / `CollectTraps`, `DeepSeaTrip`. Spots and their opening rules, hours and catch tables as in the
  spots table; the pier is a named town project flag (`FISHING_PIER`), the coast closed until it is built.
- The rod with tiers and condition, like the CTL-407 tools (tier 2 rod ₱800).
- Fish in `villageDemand` (start per 120 residents: tilapia 40, milkfish 25, round scad 25, squid 10, crab 6,
  tuna 10 kg a day) and in the household budget's needs after the staples. Fishing XP per cast and catch
  (`xpPerAction`), back-solved later with CTL-318's tool.

**Acceptance criteria**
- [ ] Engine tests: bite chance by rod and bait; a perfect timing gives silver or gold by Fishing level, AUTO never
      does; spots refuse before their level or hours; traps pay next morning; fish spoil after 2 days.
- [ ] Same seed, same catches; the weather and the events are unchanged by fishing (stream test).
- [ ] An old save loads (no fish, no fisher).

## CTL-702: The fisher brain, its seat in the worlds, back-solved catches (F1)

- `FisherBrain` in `core:ai`: pond on day 1, the river from Fishing 2, traps from Fishing 5; sells to the stall
  when it holds one, else the board and the wholesale market; bait when it pays back; the reserve rule.
- Scenarios: the fisher seat (solo's fifth actor and the servers' core roles) gets the fisher instead of the
  farmer stand-in. `TARGETS` and `checks.json`: the fisher's Early targets as the farmer's.
- Back-solve the catch sizes (one multiplier, `fishKgPercent`) so the careful fisher lands inside Roles even
  (±20% of the median core role per active hour). Propose the value in the PR.

**Acceptance criteria**
- [ ] `solo` and `server-4` checks before/after in the PR; Roles even's fisher row inside ±20% with the solved value.
- [ ] Price stability still passes with fish in the markets.

## CTL-703: Mining in the engine (F2, M12, M13)

- Items: stone, gravel, clay, coal, copper ore and bar, iron ore and bar, silver ore and bar, quartz, amethyst,
  support beam, hard hat, lamp (prices from fishing-mining.md; ore 2 kg, bars 1 kg).
- The quarry pass (a permit, ₱1,000) and the `QUARRY_ROAD` project flag (or the scenario's `quarryOpensDay`); the
  trip (40 min, ₱25 each way; walking 60 min).
- Open quarry: 10 nodes a day per player, swing 5 min / 8 stamina, 3–6 kg a node.
- Cave floors 1–20: a floor rolled from the day's seed and the player (8–12 rocks, finds by floor band as M13, 15%
  ladder per rock), elevators every 5 floors (saved per player), +1 stamina per swing per 10 floors, closed on
  typhoon and super typhoon days.
- Cave-ins (M12): the roll per swing; a warning state on the player; while it's pending only `StepBack`,
  `ShoreUp` (uses a support beam) or `KeepSwinging` are allowed; injury as F2. Host setting `miningDanger`
  REAL / MILD / OFF, default MILD offline.
- Carrying: a carry limit (20 kg, +10 with the backpack); overflow to quarry storage; `CollectQuarryStorage`,
  delivery ₱20 per 50 kg.
- Selling: `SellToHardware` (stone, gravel, bars), `SellToJunkshop` (ore), `SellToFund` (stone ₱5, gravel ₱4 per kg,
  out of the Village Fund; refused when the fund can't pay). Smelting at the blacksmith overnight (4 ore + 1 coal,
  ₱30). New ledger kinds where needed.

**Acceptance criteria**
- [ ] Engine tests: floor finds by band; the ladder roll; the warning blocks other actions and only Keep swinging
      can injure; MILD never injures; storage and delivery; selling to the fund moves money out of the fund.
- [ ] Same seed and player, same floor; an old save loads.

## CTL-704: The miner sub-role brain, back-solved drops (F2, M12)

- A miner layer for the worker and farmer brains (sub-role: quarry pass bought when it pays back, mining on days
  with spare stamina; careful heeds every warning, greedy keeps swinging).
- Scenarios `miner-worker.json`, `miner-farmer.json` (quarry open from day 29).
- Checks: heeding warnings, injured on < 1% of trips; ignoring them, ≤ 2 good mining days lost a trip; mining per
  active hour 60–90% of the median core role. Back-solve one drop multiplier (`mineKgPercent`) for the last one and
  propose it in the PR.
- PO decision for #180: clay, silver ore, quartz and amethyst have no buyer yet and count ₱0 (the solve runs
  without them; re-solve once the doc names a buyer). Coal counts only through smelting (the doc's one use). The
  backpack isn't on sale in sprint 7: the brain never buys it and carries 20 kg.

**Acceptance criteria**
- [ ] The three checks reported for both scenarios with the solved value; no other check gets worse by more than 5%.

## CTL-705: Fishing on screen

Figma: the design track's **D-1101** page (fishing: spots, the cast and its timing bar with Auto, the catch card,
traps) and the existing sheets for selling (D-104, D-105). If D-1101 isn't done yet, end with
`LOOP: BLOCKED CTL-705: needs D-1101`.

- The pond and river as interactables on the village map (D-603 targeting: Fish); the cast with the timing bar or
  Auto (a setting); the catch card (fish, kg, quality, XP); traps at the river from Fishing 5.
- Fish in the bag, the stall, the board and the wholesale sheet; their 2-day spoilage shown like produce.

**Acceptance criteria**
- [ ] ViewModel tests: a perfect timing score sends the engine a perfect cast; Auto sends AUTO; a closed spot shows
      why.
- [ ] On device: a new fisher catches tilapia at the pond and sells it (recording in the PR).

## CTL-706: Tilled soil under empty plots: a ground-decal layer (CTL-612 follow-up)

Added by the PO decision for #176. A polish ticket: take it after 701–704 (it doesn't block fishing or mining).

- core:render's `MapView`: a ground-decal layer drawn with the flat layers, under every actor and outside the depth
  sort, so a decal never covers the player's feet on a walkable tile.
- `soil/tilled` in `docs/design/atlas/sprites.json` from one of Cozy Farm `tiles/tiles.png`'s dirt patches (x 128–191,
  y 144–159; pick the one that reads as tilled at 1x). feature:world draws it under each leased plot (empty or
  planted: the crop cells carry their own mound on top) and drops the plot outlines once the sprite is in the atlas
  (`WorldScreen.TILLED_SOIL` already switches them off).
- No engine change: the design doc has no tilling action, so "tilled" means leased.

**Acceptance criteria**
- [ ] Render tests: a decal draws under an actor standing on its tile; without `soil/tilled` in the atlas the
      outlines stay.
- [ ] `sprites.json` lists `soil/tilled`; the atlas still fits 2048 (the build's line in the PR). The on-screen check
      waits for Nhick's next atlas build, as in CTL-612.

## CTL-707: Bait at the cooperative's counter (CTL-705 follow-up)

Added by the PO decision for #179. The design doc sells bait at the cooperative (₱5 a cast) and the engine has
`BuyBait` there, but no counter on screen sells it, so a player can't bait a cast.

- The cooperative's `COOP_ANIMALS` counter ("animals and feed") opens a sheet with a **Bait** row: the price after
  inflation from the engine, a quantity stepper (QuantityStepper), the total, Buy → `BuyBait(count)`; refusals toast
  the engine's reason. The animals and feed rows come with sprint 8's animal screens; until then the sheet holds bait
  only. D-1101's bait tin (`Icon/Bait`) where the atlas has it, else the name.
- The timing panel's "Baited" and the cost line's "· 1 bait" stay as CTL-705 built them; the panel shows how many
  pieces are in the bag.
- No engine change. The crab trap stays at the Hardware Store, where the engine sells it.

**Acceptance criteria**
- [ ] ViewModel tests: buying 5 bait at the cooperative sends `BuyBait(5)` and the bag holds 5; without the money the
      engine's refusal shows; the next cast is baited and uses one.

## CTL-708: The fisher's first-season goals (M11, CTL-705 follow-up)

Added by the PO decision for #179. M11 gives every starting role Grandma Pilar's 3 goals; the fisher has none, so
CTL-705 hides its goal chip.

- `GoalTunables.byRole[FISHER]`: **catch 60 kg of fish**, **reach Fishing 3**, **save ₱6,000** (the butcher's and the
  worker's savings goal). New `GoalKind`s `FISH_KG` (a new `Tally` field: whole kg landed, traps included, default 0
  so old saves load) and `FISHING_LEVEL`.
- The gift: the tier 2 rod (`ROD_2`) when the fisher doesn't own it, else `giftPesos`, like the farmer's tool.
- feature:world shows the fisher's goal chip again (CTL-705's hide stays for any role without goals).
- The numbers are provisional: the fisher's income per day is held for Nhick (#178). When that's decided, the PO
  revisits these three with the new catch sizes.

**Acceptance criteria**
- [ ] Engine tests: the three goals complete from engine state; ClaimGoalGift gives a fisher the tier 2 rod, or
      ₱1,000 once it owns one; an old save loads with a zero fish tally.
- [ ] The PR reports the play day on which a careful and a casual fisher in `solo` meet each goal (median of seeds).
