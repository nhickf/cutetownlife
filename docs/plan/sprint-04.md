# Sprint 4: economy round 2 (closes M1), plus the sprite atlas

The sprint 3 findings and about 30 what-if runs (`sim/what-if-1`, `sim/what-if-2`) showed an economy that is too easy
early, has nothing to spend on, never makes players need each other (₱0 traded between players in five years), and
whose money supply grows ~33% a season whatever the tuning. The design doc now has the answers, **Design Reviews
E1–E5** (Economy → Things to spend on, Economy events, Roles that need each other, NPC household budget; Growth
model → Simulator findings, round 2). This sprint builds them in `core:sim` / `core:ai` and measures them in
`tools/sim-bots`. CTL-401 (the art pipeline) runs alongside; M2's screens move to sprints 5–7.

Status lives in [../STATUS.md](../STATUS.md). Every ticket: new numbers are `Tunables` (defaults = the doc's), the
engine stays deterministic (`SeededRandom` only), save format bumps with a migration when `GameState` changes, and
the PR description pastes the before/after of the checks table for `solo` and `server-4`.

Order: 402 → 403 → 404 → 405 → 406 → 407 → 408 → 409 → 410 → 411 → 412; 401 any time.

## CTL-402: Round 2 numbers: core role permit, piglets, stall cap, vendor cash (E1)

- A new player whose core role needs a permit starts holding it (`livestockPermit = true` for the butcher; the same
  rule for every future role permit). No charge, starting cash unchanged; the season renewal still applies.
  `BuyPermit` stays for a player adding a second role.
- Defaults: `pigletPrice` 1,000 (was 2,500), `stallCap` 35 (was 60), `vendorStartingCash` 2,000 (was 6,000).
- The balance report's `TARGETS` keep their ranges; update the `pendingPo` texts that no longer hold.

**Acceptance criteria**
- [ ] A new solo game's butcher holds the permit on day 1 and has ₱9,000; nothing is charged for it.
- [ ] `world solo` matches `sim-results/what-if-2/50-recommended` within 1% on the butcher's worst season and
      the vendor's 5-year net worth (same seeds); "No losing role" and "No debt spiral" pass.
- [ ] A save from before this change loads and keeps its players' permits as they were.

## CTL-403: Brains keep feed money before buying animals (E1)

What-if 40 (free permit + ₱1,000 piglets + ₱6,500 cash) put the AI butcher in debt for 20 seasons: it bought
animals it couldn't feed. Every brain that buys animals (or anything with a daily cost) keeps the next
`reserveCostDays` of upkeep for what it already owns, plus the new purchase's, before it buys.

**Acceptance criteria**
- [ ] A regression scenario `butcher-low-cash.json` (butcher with ₱6,500 and ₱1,000 piglets) has "No debt
      spiral" pass and the butcher's net worth positive at the end of every year, 5 seeds.
- [ ] A unit test: a butcher brain with cash for exactly one piglet but not its 7 days of feed does not buy it.

## CTL-404: Wholesale spread 12%, corn as feed (E4, part 1)

- `wholesaleBuySurchargePercent` / `wholesaleSellDiscountPercent` (new names for today's ±5%), defaults 12.
- Animals can eat corn from the player's inventory, 1 kg corn = 1 kg feed (feed store first only if no corn, or a
  brain choice by price). The butcher brain buys corn when corn's price is below feed's.
- A sweep `--sweep wholesaleSellDiscountPercent=5..15:5` in the PR shows the farmer and vendor incomes.

**Acceptance criteria**
- [ ] Buying then selling the same good at the wholesale market the same hour loses about 24%.
- [ ] `FeedAnimals` uses corn when there is no feed; the ledger shows no feed purchase that day.
- [ ] "Early targets": the vendor's week 1 average falls toward its range (report the number; no gate yet).

## CTL-405: NPC household budget (E5)

- Each day: `budget = residents × householdSpendPerResident × wageIndex` (new tunable; festivals and later events
  multiply it). Buyers spend it across the three waves in the waves' shares, needs first (staples, then the rest).
  When the goods they'd buy cost more than the wave's budget, they buy fewer units, cheapest offers first.
- Unspent budget is not saved: tomorrow's budget is computed fresh.
- `householdSpendPerResident` = 415 (PO decision on PR #68): just above the base-price basket (₱412.58 a resident),
  so the budget is a cap that binds when prices rise (CTL-406 events), not a faucet cut. The back-solve showed no
  value in 25..1000 moves "Money supply" (33–36% in year 2): without a sink that grows with wealth, cutting a faucet
  scales gains and supply together. That criterion moves to CTL-407. Staples: rice, corn, egg (a tunable).

**Acceptance criteria**
- [ ] A unit test: with prices doubled, NPC units bought fall and NPC money paid never exceeds the budget.
- [ ] "Price stability" still passes in `solo` and `server-4`; the PR reports "Money supply" before/after (no gate,
      moved to CTL-407 by the PO decision on PR #68).

## CTL-406: Economy events (E3)

- `EconomyEvent(kind, startDay, days, strength)` scheduled from `SeededRandom` at the start of each season (at
  most one running, none in a player's first season), or from a scenario's `"events"` list. Host setting
  Normal / Low / Off (a tunable).
- Kinds and effects (numbers are tunables, defaults from the doc's table): `FUEL_HIKE` (fuel index → feed store and
  outside wholesale stock prices), `CONFLICT_OVERSEAS` (fuel, fertilizer, rice demand +30%, NPC budget −10%),
  `DROUGHT` (Dry season: crops need two waterings, vegetable yield −20%), `BUMPER_HARVEST` (one crop's wholesale
  stock +50%), `ANIMAL_DISEASE` (pork or chicken: affected sales blocked, demand −40%), `FESTIVAL_BOOM` (NPC budget
  and demand +30–100% on festival days), `INFLATION` (seed, upgrade and permit prices +3–5% each New Year, wage
  index follows).
- A news item per event (announced N days ahead) in the day's `NightSummary`, so the UI and the Village Daily can
  show it later. AI brains react with one rule each (stock feed before a fuel hike, prefer rice in a conflict).
- Scenario `events-all.json`: every kind once in 5 years.
- **Settled ahead (PO in claude.ai, 2026-11-29)**, so these need no question:
  - Frequency per season roll (Normal; Low halves each, Off none): `FUEL_HIKE` 25%, `CONFLICT_OVERSEAS` 10%,
    `DROUGHT` 33% at the start of each Dry season only, `BUMPER_HARVEST` 30% at the start of the season after a
    Rainy season, `ANIMAL_DISEASE` 8%. Strength and length are rolled uniformly inside the doc's ranges. Lead time
    (news): fuel 3 days, conflict 5, drought 7, bumper 2, disease 3.
  - The one-at-a-time cap covers those five. `FESTIVAL_BOOM` and `INFLATION` are calendar effects outside the
    cap: festival days are days 14 and 28 of each season until core:model has a festival calendar (×1.5 NPC
    budget and demand that day); inflation applies on day 1 of each year after the first (+4%, tunable).
  - Fuel index (1.0 normally): feed store price × index; the wholesale market's buy price × (1 + (index − 1) / 2),
    its sell price unchanged; side-job pay and players' own goods unchanged.
  - Fertilizer and irrigation aren't in the engine: skip the fertilizer part of a conflict and the "two waterings"
    of a drought (yield −20% for vegetables only, rice and corn untouched). Add them with those features.
  - Animal disease: pick pork or chicken (50/50); each butcher-type player is affected with 50% chance; affected
    players can't sell that meat (stall, wholesale, live) for the event; demand for it × 0.6 for everyone.
  - Conflict: rice demand × 1.3 and the NPC budget × 0.9 for the event.
  - Brain reactions, one each: the butcher buys up to 14 days of feed during a fuel hike's warning (inside the
    reserve rule); the farmer plants rice in free plots during a conflict. No other reactions in this ticket.
  - Check "income above ₱0": a careful player's net summed over the event's days plus the 7 days after it.
    Check "prices return": every good's average price inside 0.7–1.4× base by the 14th day after the end.

**Acceptance criteria**
- [ ] New checks (advisory): a careful player's income stays above ₱0 in every event; prices return to
      0.7–1.4× within 14 days after an event ends.
- [ ] Same seed, same events; `Off` schedules none; the checks table for `events-all` is in the PR.

## CTL-407: Things to spend on: tools, upkeep, house upgrade 1, land tax (E2, part 1)

- Tools with condition: the watering can, hoe and pickaxe each have tier 1 (start) and tier 2 (price from the doc's
  ladder, saves stamina). Condition drops per use; under 50% an action costs +20% stamina; `RepairTool` costs 10% of
  the price.
- `HOUSE_UPGRADE_1` (₱25,000 starting point: more storage, +10 max stamina) and land tax each season, 1% of the
  property value, into the Village Fund.
- Brains buy from a wish list: the next affordable want with payback or comfort value, keeping the reserve rule.
- **Settled ahead (PO in claude.ai, 2026-11-29)**, so these need no question:
  - Tools in this ticket: watering can (Water) and hoe (Plant, Harvest) only; the pickaxe waits for mining. Tier 2
    costs ₱800 each and saves 25% of that action's stamina. Condition starts at 100 and drops 1 per use; below 50
    the action costs +20% stamina; `RepairTool` costs 10% of the tool's tier price and restores 100 (tier 1 counts
    as ₱400). Only farmers use tools today; other roles get their upkeep from land tax and the house.
  - `HOUSE_UPGRADE_1` ₱25,000: +10 max stamina and +1 day before goods at home spoil (stacks with the ice box).
  - Property value = the house (starter ₱20,000, + ₱25,000 for upgrade 1) + upgrades and tools at their price.
    Land tax = `landTaxPermille` (default 10 = 1%) of it each season, paid on the season's last night into the
    Village Fund like rent (unpaid becomes debt, same rules).
  - Wish list brain rule: buy the cheapest want not yet owned when cash ≥ its price + the reserve; careful brains
    also need cash ≥ 1.5 × the price for the house upgrade. Order: tier 2 tools, then the house upgrade.
  - Land tax is a sink (`MoneyFlow.LAND_TAX`), charged like plot rent (unpaid becomes debt). The engine has no
    Village Fund balance yet (rent is a sink too); routing both into a Fund comes with the government feature
    (PO decision on PR #80).
  - The checks' income (PO decision on PR #80): No losing role, Roles even, Early targets, Income in every event,
    Steady progress and Bad luck leave `MoneyFlow.UPGRADES` out (net worth counts upgrades at 80%, like M3's
    milestones). Bad luck and Income in every event (window checks: harm from a storm or event) also leave out
    the scheduled upkeep, `LAND_TAX` and `REPAIRS`; season-long checks keep upkeep in. Things to spend on
    measures spending on its own.
  - If "Money supply" can't reach its band with the land tax back-solved inside 0.5–3% a season: don't stop. The
    PO's call (2026-11-29): in this engine prices come from goods, not from money, so a growing money supply can't
    cause inflation; what matters is that money has uses. "Money supply" then becomes **report-only** in
    `checks.json`, and the gate for this ticket is the wants-and-upkeep spending check (≥ 40% from year 2) plus
    "Price stability". Use the back-solved land tax if it lands inside 0.5–3%, else keep 1%.

**Acceptance criteria**
- [ ] New check (advisory): from year 2, spending on wants and upkeep ≥ 40% of a careful player's income; report it.
- [ ] Tycoon pace and the role checks don't get worse than CTL-405's run by more than 10% (report both). A check
      outside 10% is met when the PR shows it is within 10% with `economyEvents=OFF` on both sides (the moved
      event stream, measured in CTL-409), as PR #80 does for No losing role and Steady progress.
- [ ] "Money supply" (moved from CTL-405, PO decision on PR #68) passes in `solo` and `server-4` (≤ 25% a season
      in year 2, ≤ 12% from year 3). The wealth-scaled sinks (land tax, upkeep) are the lever: if the defaults don't
      reach the band, back-solve the land tax percent with `--solve ... --for "money_supply: year 2"` and propose
      it in the PR (PO approves). If no value in 0.5–3% reaches it, follow "Settled ahead" above (report-only), and
      report the sweep.

## CTL-408: Marketplace board and the player-trade check (E4, part 2)

- The board in the engine: `PostOrder(item, quantity, price, days, side)`, `FillOrder(orderId, quantity)`; goods and
  money move through board storage; a 3% fee to the Village Fund (doc: Trading between players).
- Brains use it: a farmer posts sell orders at the midpoint of wholesale buy and sell; vendors and butchers fill them
  before buying wholesale.
- New check (advisory): in `server-4` and `server-8`, trade between players ≥ 15% of business income from season 3.

**Acceptance criteria**
- [ ] A unit test: an order filled by another player moves goods and money once, the fee to the fund.
- [ ] The player-trade check reports > 0 in `server-4`; ₱0 in `solo` is expected (neighbors count as players, so
      report it there too).

## CTL-409: Round 2 findings run

Run every scenario for 5 and 8 years after 402–408, commit `sim-results/sprint-04/` like CTL-314, and write
`WARNS.md`: which checks moved, and what still warns. Update the design doc numbers the back-solves found (the PO
approves them in the PR).
- The stall display under `stallCap` 35 (PO decision on PR #62): measure its payback for a vendor alone with the new
  defaults. If it falls outside CTL-311's 5–10 days, back-solve the display's price (`--solve`) into that band and
  propose it here; the effect (× 1.15) stays.
- Idle stall rent (PO decision on PR #63): count the nights a brain paid stall rent with nothing listed, per role
  and scenario. A role that does it on more than 5% of its nights, or in a season it ends in debt, gets a follow-up
  ticket (a brain rule to give up or skip the stall); otherwise no rule.
- Corn spoiled while feed was held (PO decision on PR #64): count, per role and scenario, the kilos of corn that
  spoiled in an inventory that also held feed, and how often animals ate corn. If spoiled corn is over 5% of the
  corn a role held, propose a follow-up ticket for corn-first feeding; otherwise feed stays first.
- Event income (PO decision on PR #76): `event_income` stays as written (event + 7 days, every careful player) and
  reported. Add a second measure, the doc's rule "never make a careful player lose money for a whole season": each
  careful player's net over the season an event starts in, with festival and inflation (calendar effects) counted
  in their season like the rest. Report both per kind and role, with the affected butchers shown apart. If a careful
  player loses over a whole season in an event (the affected butcher in a disease included), back-solve the
  smallest lever (`--solve` on the disease's days or `diseaseAffectedPercent`) and propose it; no default changes
  without the PO's approval in the PR.
- The moved event stream (PO decision on PR #80): CTL-407 moved the event rolls, so solo's No losing role
  (₱8,431 → ₱5,327) and Steady progress (15 → 18 drops) moved by more than 10% with events on, but not with
  them off. Report both checks with events on and off across all seeds, so a real regression shows apart from the
  stream.
- Trade between players (PO decision on PR #88): report `player_trade` (share and pesos) in every scenario, 5 and
  8 years. The 15% band stays (it is the doc's E4 check). Build no new trade rule here. If the share is under 5% in
  `server-4` or `server-8`, the PR asks Nhick and the PO to choose between (a) farmers planting for the vendors'
  demand and (b) vendor buy orders, with the per-good overlap (what farmers grew against what vendors sold) as the
  evidence.
- Bad luck and the board (PO decision on PR #88): report "Bad luck hurts, doesn't ruin" with board posting on and
  off, in `solo` and `server-4`, across all seeds. If an off switch is needed, make it a Tunable (for example
  `brainOrderDays` = 0 means no brain posts), default unchanged.

**Acceptance criteria**
- [ ] Results committed; the PR lists every check whose verdict changed since `sim-results/sprint-03`.
- [ ] The PR reports Trade between players in every scenario and Bad luck with board posting on and off (PO
      decision on PR #88).
- [ ] The PR reports the display's payback in days under the new defaults, and a back-solved price if it is outside
      5–10 days (no default changed without the PO's approval in the PR).
- [ ] The PR reports idle stall-rent nights per role (PO decision on PR #63) and proposes a ticket if a role is over
      5% of its nights or ends a season in debt with them.
- [ ] The PR reports corn eaten as feed and corn spoiled next to feed per role (PO decision on PR #64), and proposes
      a corn-first ticket if spoiled corn is over 5% of the corn a role held.
- [ ] The PR reports `event_income` and the season measure per event kind and role (PO decision on PR #76), and a
      back-solved lever for any event in which a careful player loses over a whole season.

## CTL-410: Board follow-ups: take an order down, price limits (E4, part 3)

From the PO decision on PR #88 (CTL-408 follow-ups). The fee stays a sink like plot rent and land tax.
- `CancelOrder(orderId)`: the poster takes an open order down early. Its goods (sell) or held money (buy) go back
  as on the last night; the fee isn't refunded. Only the poster may cancel (else `NoSuchOrder` / a new rejection).
- Price limits on `PostOrder`, against feeding an alt account: an order's price must lie between
  `boardMinPriceFactor` × and `boardMaxPriceFactor` × the good's wholesale midpoint (`wholesaleMidPrice`), defaults
  0.5 and 2.0 (the D-302 proposal: half to twice the wholesale price). Outside it: a new rejection. Both are Tunables.
- Brains: no change needed (farmers post at the midpoint), but the brains' tests still pass.
- Save format: bump only if `GameState` changes.

**Acceptance criteria**
- [ ] A unit test: a cancelled sell order returns its goods, a cancelled buy order its money, the fee stays paid,
      and another player can't cancel it.
- [ ] A unit test: an order priced below half or above twice the midpoint is refused; one at either limit is posted.
- [ ] `world solo` and `world server-4` checks are unchanged (same seeds), or the PR names why.

## CTL-411: Shorter animal disease, butchers on the board (E3, E4 follow-ups)

From the PO decision on PR #92 (CTL-409 findings).
- `eventDays.ANIMAL_DISEASE` 14 → **7** (CTL-409's back-solve: the largest length with no careful losing season in
  any scenario). The other event lengths stay.
- Butchers post on the board like farmers (CTL-408's rule): today's normal-quality meat and eggs at the wholesale
  midpoint for `brainOrderDays`, up to what vendors sold of that good yesterday. `brainOrderDays` 0 still means no
  brain posts. Vendors fill them before buying wholesale (their existing rule). The doc's chain "butcher → meat and
  eggs" (E4); CTL-409 found half of the vendors' units are meat, which no player posted.
- No other default changes. The display price and the (a) / (b) trade choice wait for Nhick and the PO.

**Acceptance criteria**
- [ ] A unit test: a butcher with meat and a vendor who sold that meat yesterday posts a sell order at the midpoint;
      with `brainOrderDays` 0 it posts nothing.
- [ ] `world solo` and `world server-4`: no disease-affected careful butcher loses over a whole season (the CTL-409
      season measure), checks table before/after in the PR.
- [ ] The PR reports Trade between players in `server-4` and `server-8` against `sim-results/sprint-04/`. If it is
      still under 5%, the PR says so for Nhick and the PO's (a) / (b) choice; nothing else is built here.

## CTL-412: Give up the stall (idle stall rent)

From the PO decision on PR #92: CTL-409's idle-stall table crossed PR #63's thresholds (la-nina butcher 7.6% of its
nights; idle and late seats 23–100% and in debt), and there is no action to stop paying stall rent.
- Engine: `GiveUpStall`: the stall's rent stops from that night; anything listed comes back to the player's
  inventory. Taking a stall again later costs the usual price (PO decision on PR #102: the nightly rent
  from that night; no one-off lease price). Save format bump only if `GameState` changes.
- Brains: give the stall up when nothing will be listed for `stallIdleDays` days (a Tunable, the dev's reasoned
  default): the butcher between batches, the idle style on its off days, a vendor that can't reach the market. Take
  it again when there is stock to list.

**Acceptance criteria**
- [ ] A unit test: after `GiveUpStall` no rent is charged that night, listed goods return, and a stall can be taken
      again.
- [ ] The CTL-409 idle-stall measure is under 5% of every careful role's nights in every scenario.
- [ ] `world solo` and `world server-4` checks before/after in the PR; No debt spiral named for the idle and late
      seats.
- [ ] The PR reports the Roles-even butcher row (pay per hour) before/after in `solo`, `server-4` and `server-8`
      (PO decision on PR #96: butchers keep posting on the board; CTL-411 already took 16–19% off that row).

## CTL-401: Sprite atlas: build it from the packs, fetch it into the app

The design track (D3) left the inputs for the art pipeline: `docs/design/atlas/sprites.json` (pack sprites: pack,
file, rectangle), `docs/design/atlas/our-art-v3.json` (our own art sheet), `docs/design/tools/wet_terrain.py` (the
wet terrain recipe) and the village map `docs/design/maps/village-v1.tmj`. D5 adds `docs/design/atlas/interior-v1.json`
(furniture rects on the Cozy Town interior sheet) and the interior maps (`maps/house-*.tmj`, tileset
`packs/town/interior/interior.png`): merge its sprites like `sprites.json`, and ship the interior sheet's tiles the
same way as the farm terrain. Decided in D3: **the atlas lives on
Drive, not in git** (`Apps/Farming Sim/Assets/Atlas/vN/`); the repo pins which version the app uses.

**Part 1: the atlas builder (`tools/atlas`, JVM, no UI deps, like `tools/sim-bots`)**
- Inputs: `--packs <dir>` (the unzipped packs, e.g. a local copy of Drive `Packs (raw, never share)`), `--our-art
  <png>` (Drive `Our art (icons, FX)/our-art-v1.png`), and the JSON files above from the repo. Output: `--out <dir>`.
- Output, all in one version folder:
  - `atlas.png`: every sprite from `sprites.json` and `our-art-v3.json`, shelf-packed (sorted by height then name),
    1 px transparent gap, power-of-two size, at most 2048 x 2048.
  - `atlas.json`: `{ version, sprites: { name: { x, y, w, h, frames?, frameMs?, tileable? } } }`; names exactly as
    in the inputs (`house/player`, `FX/Rain heavy`, `Icon/Calendar`…).
  - `farm-terrain.png` (the Cozy Farm terrain sheet as is, for the map's tile layer) and `farm-terrain-wet.png` (the
    same sheet through the wet recipe, ported to Kotlin: dirt × 0.86 with +6 blue, grass × 0.95, the sheen
    diagonal), same size and tile numbers.
  - `manifest.json`: file names, sizes and SHA-256 of each file, and the input versions.
- **Deterministic:** the same inputs give byte-identical files (no timestamps in PNG metadata).
- The builder never writes into the repo; the PO uploads the output folder to Drive as `Atlas/vN`.

**Part 2: fetching the atlas into the app**
- `gradle/atlas.properties` (committed): `atlas.version=1` and the manifest's SHA-256.
- Gradle task `:composeApp:fetchAtlas`: copies the pinned version from `CTL_ATLAS_DIR` (a local folder, e.g. Drive
  for desktop's `Atlas/`) into the app's resources under `files/atlas/`, verifies every SHA-256 against the
  manifest, and fails with a clear message on a missing folder or a mismatch. The copied files are git-ignored.
- Builds and unit tests without `CTL_ATLAS_DIR` still pass: the app falls back to a placeholder (coloured
  rectangles with the sprite name) so CI and new machines work. Downloading in CI (a Drive credential as a secret)
  is a later ticket, before the first store build.

**Rules**
- Never commit pack art or anything made from it (the atlas, the wet sheet, previews). `.gitignore` covers
  `**/files/atlas/` and `tools/atlas/build/`.
- Tests use small fixture images drawn in the test, never pack files.

**Acceptance criteria**
- [ ] Running the builder twice on the same inputs gives identical SHA-256 for every output file.
- [ ] Every name in `sprites.json`, `our-art-v3.json` and `interior-v1.json` is in `atlas.json` with the same size; no two rectangles
      overlap; the atlas is at most 2048 x 2048.
- [ ] `farm-terrain-wet.png` has the same size as the source; a fixture dirt pixel and grass pixel come out at the
      recipe's values.
- [ ] `fetchAtlas` copies and verifies the pinned version; a changed byte fails with the file name; no
      `CTL_ATLAS_DIR` skips with a warning and the placeholder is used.
- [ ] `git status` stays clean after a build with the atlas fetched.
