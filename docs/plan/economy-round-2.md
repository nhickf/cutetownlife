# Economy round 2: Design Reviews E1–E5 (copy of the design doc)

The design doc lives in Claude Docs, which the CLI and CI's PO review can't read. This file copies its round 2
decisions so they can. **The design doc is the source of truth;** the PO in claude.ai keeps this copy in step. Last
synced: 2026-11-29 (after sprint 4; DECISIONS.md rows for #92, #96 and #80).

## E1: Simulator findings, round 2

- Core roles start holding their permit (a core role's permit is free); starting cash unchanged; renewals apply.
- Piglets ₱1,000 (from ₱2,500). Stall cap 35 units a day (from 60). Vendor starting cash ₱2,000 (from ₱6,000).
- Brains keep feed money for the animals they have before buying more (the AI butcher's debt spiral).
- Ruled out: higher sales tax, stall rent or plot rent, and less NPC demand (no effect on money growth).
- Stall display ₱1,200, paying back within a season (≤ 28 days) for a lone vendor.
- Role checks use operating income: buying wants and assets isn't a loss (as milestones, Design Review M3).
- Still open: the worker's income per hour against the business roles (Design Review M2).

## E2: Things to spend on

A price ladder, priced against income (exact numbers back-solved, B1): weeks 1–2 tools, backpack, kariton, bicycle,
furniture, clothes (₱300–2,000); seasons 1–2 stall display, ice box, a second plot, chickens, motorcycle, kitchen
set (₱3,000–12,000); seasons 3–4 house upgrade 1, tricycle, generator, fridge (₱25,000–40,000); year 2 house
upgrade 2, greenhouse, motor bangka, pigs, a wedding (₱60,000–120,000); year 3 on a second house or land, jeepney,
shop building, big project donations (₱120,000–400,000); endgame legacy projects (₱200,000–1,000,000).

Upkeep: tool wear (worn tools cost more stamina; repair ≈ 10% of the price), vehicle fuel (follows the fuel index)
and a service each season (2% of the price), land tax each season (1% of property value, to the Village Fund),
school fees, comfort spending (meals out, barber, festival stalls, gifts). A phone wish list shows the next three
unaffordable wants and their cost in days of income. Check: from year 2, wants and upkeep ≥ 40% of a careful
player's income (advisory first).

## E3: Economy events

Announced in the Village Daily ahead of time, at most one big event at a time, none in a player's first season,
host setting Normal / Low / Off. Fuel price hike (about yearly, fuel +30–60%, outside goods +10–20%), conflict
overseas (news only; every 2–3 years: fuel and fertilizer +40–80%, rice demand +30%, NPC spending −10%), drought
(one Dry season in three: vegetable yield −20% without irrigation), bumper harvest (one crop's supply +50%, price
0.6–0.7×), animal disease (swine fever or bird flu: affected farms can't sell that meat, demand −40%), festival
boom and tourist season (demand +30–100%), yearly inflation (tools, seeds, furniture +3–5%, wage index follows).
Events act only through the price formulas (prices stay 0.5–2.0× base) and never make a careful player lose money
for a whole season. The Village Chief can answer with a policy paid by the Village Fund (fuel subsidy, rice price
cap, free vaccination). AI neighbors react with simple rules. Checks: a careful player's income stays above ₱0
during any event; prices return to the normal band within 2 weeks of its end.

## E4: Roles that need each other

The wholesale spread is 12% each way (was 5%), so a direct deal between players at the middle price pays both sides
better. Goods from outside (NPC vendors, the wholesale market's outside stock, the feed store) follow the fuel
index; players' goods don't. Animals eat feed or corn (1 kg corn = 1 kg feed). Chains: farmer → feed and produce;
butcher → meat and eggs; fisher → fish; miner → stone, clay, metal, gems; trades → furniture, tools, repairs;
transport → moves goods for a fee; worker → staffs projects and businesses; student → tutoring, then licensed jobs;
government → taxes, policies, the fund. Check: in multiplayer, trade between players ≥ 15% of business income from
season 3 (advisory first). Vendors and butchers post buy orders for the next 2 days at the middle price and farmers
fill them before selling wholesale; butchers' own sell posting is a switch, off by default. Supply contracts (2026-11-30): vendors and butchers
offer 14-day contracts at the middle price; farmers accept what their plots can fill and plant for them first.
A delivery hands over only units that keep at least one more night, oldest of those first (2026-12-07, CTL-848). A board fill does the same: the buyer gets only units that keep one more night; spoiling units stay on the board (2026-12-07, CTL-853).

## E5: NPC household budget (corrected after PR #68)

Villagers shop from a daily budget: residents × spend per resident (₱415, just above the base-price basket) × the
wage index; needs first (rice, corn, egg, then the rest); when goods cost more than the budget they buy fewer units,
cheapest first. The budget is a **cap that binds when prices rise** (events), not the lever for money growth: PR #68
showed no spend per resident moves the money-supply check, because cutting a faucet scales gains and supply
together. Money growth is handled by sinks that grow with wealth (E2: land tax, upkeep, the wants ladder) in
CTL-407; if those can't reach the band, "Money supply" becomes report-only, because prices in this engine come from
goods, not money, so a large money supply causes no inflation. What matters is that money has uses (the E2 check).

## Changes after sprint 7 (2026-12-03)

- Feed corn: 1 kg of corn feeds like 2 kg of feed (was 1.4; PO 2026-12-07, CTL-881) (`cornFeedKgPerKg`), so a farmer's corn can beat the feed store
  for a butcher (CTL-801). Meat stays on buy orders; no meat contracts.

