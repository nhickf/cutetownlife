# Fishing and mining: Design Reviews F1, F2, M12, M13 (copy of the design doc)

Copied from the design doc (Activities → "Fishing" and "Mining in v1: rules and numbers", decided 2026-11-30) so the
CLI and CI's PO review can read them. **The design doc is the source of truth.** Every number is a Tunable starting
point; the simulator back-solves them against the checks named here (Design Review B1).

## F1: Fishing (core role Fisher, and a sub-role)

- A cast: 20 min, 8 stamina. Bite chance: bamboo rod 60%, tier 2 70%, tier 3 80%; bait (₱5 a cast, cooperative)
  +15 points. A cast without a bite pays 1 XP.
- Timing mini-game: a perfect catch gives silver or gold quality (by Fishing level, as crops) and +5 XP. Auto
  catches at normal quality only.
- Fisher's start: ₱3,000, bamboo rod, free fishing license (core role), the small bangka for the river; core perk
  rare fish +5%.
- Fish keep 2 days (+2 ice box); sold at the stall, the board and the wholesale market; in the village demand; the
  household budget buys them after the staples.
- Spots:

| Spot | Opens | Hours | Catch (on a bite) |
|---|---|---|---|
| Village pond | Day 1 | 05:00–02:00 | Tilapia 0.3–0.8 kg |
| River (small bangka) | Fishing 2 | 05:00–19:00 | Milkfish 0.5–1.5 kg (70%), tilapia (30%) |
| Coast and pier | Fishing pier project | Any | Round scad 0.2–0.5 kg; squid 0.3–0.8 kg at night (18:00–02:00) from Fishing 4 |
| Crab traps | Fishing 5 | Set by day, collected next morning | Up to 4 traps (₱400 each); 40% hold a crab, 0.3–0.6 kg |
| Deep sea (motor bangka trip ₱300, 2 h) | Fishing 8 | 05:00–14:00 | Tuna 1–4 kg; giant grouper 1% (₱2,000) from Fishing 9 |

- Base prices per kg (Item catalog): tilapia ₱120, milkfish ₱180, round scad ₱160, squid ₱280, crab ₱350, tuna ₱400.
- The rod wears like the hoe and watering can (worn below 50: +20% stamina; repair 10% of its price).
- Checks: a careful fisher within ±20% of the median core role per active hour (Roles even); the farmer's Early
  targets for week 1 and days 24–30.

## F2: Mining in v1 (sub-role; with M12 and M13)

- Quarry pass ₱1,000; opens with the Quarry road project. Trip 40 min and ₱25 each way (walking 60 min, free).
- Open quarry: 10 rock nodes a day per player (half scale for a sub-role, M10), respawn each morning; a swing is
  5 min and 8 stamina; a node gives 3–6 kg of stone, gravel or clay.
- Cave floors 1–20 in v1 (21–40 later): 8–12 rocks a floor, each with its floor's finds and a 15% ladder chance;
  an elevator saves every 5 floors; +1 stamina per swing per 10 floors.
- **M13:** floors 1–10 stone, coal, copper ore; 11–14 iron ore, quartz; 15–20 iron ore, silver ore, amethyst.
  Jade, gold, ruby, rare fossils on 21–40; until then the jeweler and city traders sell gems and gold at +50%.
  **Floors 21–40 (decided 2026-12-10, CTL-962):** 21–30 iron 25, silver 40, gold ore 15, amethyst 12, jade 8;
  31–40 silver 30, gold ore 30, jade 20, ruby 10, shell fossil 6, fern fossil 4 (fossils 1 unit); gold ore ₱500
  (smelts to a gold bar), jade ₱600, fossils ₱1,000 / ₱1,500; floor 40 is the bottom; brains stay on 1–20.
- **M12:** cave-in roll per swing 0.5% + 0.1% per 10 floors (×1.5 Rainy and Typhoon, ÷2 with a hard hat). Always a
  warning first; the next prompt offers Step back, Shore up (a support beam) or Keep swinging, with the clock
  waiting; only Keep swinging can injure (injured: carried out at 20 stamina, drop up to 30% of the trip's ore;
  treatment as the Mining section). The lamp warns a swing earlier. Offline default danger: Mild.
- Carrying: item weights; the rest by mine cart to quarry storage, collected or delivered (₱20 per 50 kg).
- Selling: Hardware Store (stone, gravel, bars) and junkshop (low ore) at wholesale-formula prices; the Village
  Fund buys stone ₱5 / gravel ₱4 per kg for projects (a transfer out of the fund). Smelting: 4 ore + 1 coal → a
  bar overnight at the blacksmith (₱30).
- Base prices (Item catalog): stone ₱5, gravel ₱4, clay ₱6 per kg; coal ₱15/kg; copper ore ₱40 → bar ₱180; iron
  ore ₱60 → bar ₱280; silver ore ₱150 → bar ₱650; quartz ₱80, amethyst ₱300 each. Ore 2 kg, bars 1 kg.
- Checks: heeding warnings, injured on < 1% of trips; ignoring them, ≤ 2 good mining days lost a trip; mining
  per active hour 60–90% of the median core role.

## Changes after sprint 7 (2026-12-03)

- Roles even compares operating income **per day**; `fishKgPercent` is re-solved for it (CTL-802).
- Buyers: the Hardware Store also buys clay; the junkshop buys silver ore, quartz and amethyst at 60% of the
  wholesale formula until the jeweler opens (CTL-803). The backpack (+10 kg carry) costs ₱800 (CTL-804).


## Changes after sprint 8 (2026-12-06)

- Every find is `mining.mineKgPercent` **1,564** of the units rolled (CTL-838; CTL-704 had 2,350, before CTL-803's
  buyers): the miner-farmer reads Mining pays 75%. The miner-worker stays above 60–90%: a worker mines only when a
  trip beats its shift, so no drop multiplier puts it in the band (below ~1,108 it nearly stops mining). PO 2026-12-06 (CTL-839): Mining pays reads non-WORKER miners only; the
  deep floors (11+) get their own `mining.deepFindPercent`, back-solved for No runaway ≤ 3.0× in both miner scenarios.
- CTL-839: a rock from floor 11 down finds `mining.deepFindPercent` **38** of that again (the deep floors' iron and
  silver carried two thirds of the miners' income), and `mining.mineKgPercent` is re-solved to **2,150** for the
  miner-farmer's Mining pays (73%). Both miner scenarios read No runaway 2.5× (was 4.3× / 3.1×). Mining pays judges
  miners whose core role isn't WORKER; the worker-miner's reading (74%) prints in its detail. Saves before version 15
  keep their deep floors as they were (`deepFindPercent` 100).
