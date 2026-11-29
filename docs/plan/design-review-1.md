# Design Review round 1: decisions (copy of the design doc)

The Design Review tab in Claude Docs (24 issues from 2026-11-28) can't be read by the CLI or CI's PO review, so its
decisions are copied here. **The design doc is the source of truth;** the PO in claude.ai keeps this in step.
Last synced: 2026-11-29.

## Decided earlier (built in sprints 3–4)

B1–B8, M1, M3, M7, M8: see `docs/STATUS.md` ("Design Review round 1") and the sprint 3 tickets.

## Decided 2026-11-29: the items M2 meets

- **M4, stamina leaks.** After passing out, the healer charges 1% of net worth (at least ₱100, at most ₱1,500) and
  you wake with 90 stamina; resting instead wakes you with 70. Food restores stamina only up to the maximum, and
  only the first 3 meals a day give full value (later ones 25%). Max stamina = 100 + 10 per house stage. No shift
  or trip may end after 01:45 (the BPO night shift runs 19:30–01:30).
- **M11, week 1.** The butcher also starts with 2 laying hens (besides its free permit and ₱1,000 piglets). One
  switch rule: a full refund of the starter kit until day 7 or the role's first sale, whichever is later (at most
  day 14); 50% for the first switch after that. No incidents on days 1–7. Tutorial: eating on day 1, spoilage on
  day 2, storm warnings and insurance on day 4, the town project bar on day 5; loans shown, never offered. Grandma
  Pilar gives a 3-item goal for the first season. The Student allowance tapers to ₱75 a day for days 29–42.
- **M14, proposal numbers.** Frozen as tunable v1 defaults. Every random roll gets its odds as a tunable in the
  ticket that builds its feature (incidents, haggles, breakdowns, rare fish, breeding, cave-ins). Quality is a
  field on each stack (normal, silver, gold).
- **M2, jobs against business.** Income per hour = net income ÷ game minutes spent on actions and travel. The
  target is the highest pay band open at the settlement level: in the Village (Entry band) side jobs earn 35% ± 10%
  of a business per active hour; from Town, licensed jobs are measured against 55–85%. Salaries follow the wage
  index.
- **N1.** BPO work is a Town-level job.
- **N2.** Haggle prompts only while you're at your stall, at most 3 a day; the rest settle within the item's tier.

## Waiting for their milestone

M5 (ads on servers), M6 (away rules on servers), M9 (marriage money, asset prices, government caps), M10
(sub-roles; mining already runs at half scale, F2), M15 (tricycle). M12 and M13 were decided with fishing and
mining: see [fishing-mining.md](fishing-mining.md). Each is decided when its
feature's sprint is planned.

## Where they land

- Sprint 5, CTL-507: M4's healer and wake (engine), the butcher's hens, and M2's measure in the simulator.
- Sprint 6: CTL-607 (M11's tutorial order and first-season goal), CTL-604 (N2 haggling), CTL-606 (M4's meal cap),
  CTL-605 (the new healer on the pass-out screen). Later: the refund rule with role switching, "no incidents on
  days 1–7" when incidents arrive.
