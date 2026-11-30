# Design sprint D14: village politics and the news

The design doc's Village government, Corruption and scandals, the Reporter role and Village incidents (decided) give
the village a public life: elected offices (Chief, Council, Treasurer and the rest), elections each term, the Chief
picking town projects and setting quotas, a public ledger anyone can read, shady options for officials with evidence
left behind, reporters who investigate and publish, scandals and their fallout, small village incidents, and the
server setting (Clean, Drama, AI only). Same loop: one Figma page per ticket, notes under "D-140x result", one PR per
ticket into `develop`.

| Id | Deliverable | Status |
|---|---|---|
| D-1401 | Offices and elections: the offices at the Village Hall and who holds them, running for office, the campaign, voting day and the ballot, the results and taking office | in review |
| D-1402 | Being in office: the Chief's desk (projects, quotas, the budget), council votes, the honorarium, the public ledger as everyone sees it | todo |
| D-1403 | The reporter and the Village Daily: the reporter job, investigating (talking, the ledger, photographing evidence), the story builder, the editor, publishing and the pay | todo |
| D-1404 | Scandals and incidents: an official's shady option and the evidence it leaves, a scandal breaking (the paper, the hearing, the outcome), village incidents (at most one at a time), the server's Clean / Drama / AI only setting | todo |

**Order:** D-1401, D-1402, D-1403, D-1404.

## D-1401 result (in review)

Figma page **Offices + elections (D-1401)** (one section): nine phone frames (2x), no new art. Rules are the design
doc's Village government (decided): the Chief and 2–4 Councilors elected once a year, the Treasurer appointed by the
Chief, the Village Watch and the Health Worker applied for at the Hall; elections at the end of each year; any player
with 30+ days in the village can run; villagers vote on reputation (regulars served, gifts to the Fund, help given,
projects finished in your term); offline you run against AI candidates; office takes a sub-role slot while you serve.

- **The offices** (the Hall's desk, a sheet like D-1201's): who serves and until when ("Chief: Rosa (AI) · to Cool
  28", "Council: 3 seats · 3 AI councilors", "Treasurer (AI) · by the Chief", "Village Watch · apply", "Health Worker ·
  after training"), the line "Elections at the end of each year. 30 days in the village to run.", **Run for office**
  and **The Fund board** (the public ledger, D-1402). Rosa runs as the AI Chief until a player wins.
- **Running** (PO decisions): filing is free and closes on day 14 of the last season (Cool 14); voting day is the
  year's last day (Cool 28). The sheet shows the seat (**Village Chief** 1, **Councilor** 3 on a Village; 2–4 by town
  level) and your record as the villagers see it (days in the village with a check, regulars served, given to the
  Fund). **File · Councilor**. When the sub-role slots are full, a card says office takes one while you serve.
- **The campaign** (PO decision, kept small): you pick **one promise**, a project from the Chief's list (the road,
  the health center, the market roof...), which goes on your poster at the notice board and in the Village Daily's
  election page; a speech at the plaza on Cool 21 at 17:00 (a short scene, like D-1302's). The promise is a
  reputation bonus only if it gets built during your term ("projects finished in your term"); your record counts more
  than words.
- **Voting day:** the Hall is open 06:00–18:00; the ballot sheet: one vote for Chief, up to three for Council (the
  seats on the ballot), "Votes stay secret." **Cast your vote**. Players vote too; NPC villagers vote by reputation.
- **Results** at that night's card: "Chief: Rosa (58%). Council: you (41% of voters), Marco (AI), Lena (AI). Your term
  starts tomorrow." **Details** (every candidate's share) / **Take office**.
- **Taking office:** a short oath scene at the Hall with the Chief ("Serve the village, keep the books open, and mind
  the Fund. Ready?" **Take the oath**); toast "You took office: Councilor until Cool 28 next year." Council votes reach
  you by message (D-302); the Chief's desk is in the Hall (D-1402). A term as Chief earns the Hall of Fame plaque
  (D-1202).
- **Losing:** "Not this year. Rosa stays Chief. You had 31% of the votes. Your record carries over: run again next
  year." No cost.
- **On a server:** every player votes once; AI candidates fill empty places on the ballot only when fewer players run
  than there are seats.
- **Dev notes:** a vote count is deterministic (each NPC villager's vote from reputation scores plus a seeded tie
  break), so the server and the offline game agree; an office is a sub-role with a term end date.
- **Placeholders:** Rosa uses the market manager's sprite; the hall is the farm mock; sheet icons stand in for office
  badges; the promise prices are examples (projects come from the town's project list).
