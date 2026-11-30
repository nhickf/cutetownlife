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
| D-1402 | Being in office: the Chief's desk (projects, quotas, the budget), council votes, the honorarium, the public ledger as everyone sees it | in review |
| D-1403 | The reporter and the Village Daily: the reporter job, investigating (talking, the ledger, photographing evidence), the story builder, the editor, publishing and the pay | in review |
| D-1404 | Scandals and incidents: an official's shady option and the evidence it leaves, a scandal breaking (the paper, the hearing, the outcome), village incidents (at most one at a time), the server's Clean / Drama / AI only setting | in review |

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
  badges; the promise prices use the sim's first project guesses (small ₱15,000, medium ₱40,000, big ₱100,000;
  Design Review B1).

## D-1402 result (in review)

Figma page **In office + ledger (D-1402)** (one section): nine phone frames (2x), no new art. Rules are the design
doc's Village government (decided): the Chief picks the next town project, sets permit and rent rates (and the two
taxes) within ±20% from next season, sets the fiesta budget and appoints staff; Councilors vote on the Chief's
proposals and a majority blocks one; officials spend only the Village Fund; every peso in and out is on the public
board at the Hall; any 3 players can call a recall vote.

- **The Chief's desk** (at the Hall, a sheet): the Fund's balance on top, then what the Chief can change: **Next
  project**, **Sales tax**, **Stall rent** (and the other rates), **Fiesta budget**, **Treasurer**. Changes are
  gathered and **Send to the council** sends them as one vote. "Rate changes: at most ±20%, from next season."
- **A rate:** now and from next season as a percentage of the default (100% → 110%), what it would bring the Fund a
  season, how many pay it; **-10%** / **+10%** steps, never past ±20% of the season's rate; "Villagers like lower
  rates; the Fund likes higher ones." (PO decision: lower rates raise the Chief's reputation a little, higher ones
  lower it, so the trade-off is felt at the next election.)
- **The next project:** the town's project list with costs (the sim's first guesses: small ₱15,000, medium ₱40,000,
  big ₱100,000), **Can pay now** / **All**; a project starts once the council approves it and the Fund can pay.
- **A council vote** reaches each Councilor as a message card (D-302): "Council vote. Chief Rosa proposes the market
  roof: ₱15,000 from the Fund. Votes close tonight; 1 of 3 has voted." **No** / **Yes**. A vote closes at the night;
  a Councilor who doesn't vote counts as abstaining (PO decision). A tie passes (the Chief's casting vote, PO
  decision). AI councilors vote by the village's mood (prosperity, the Fund's balance).
- **The result** as a toast: "The council approved the market roof (3–0). Building starts tomorrow." The Treasurer
  releases the money that night and it shows on the board.
- **The honorarium** (PO numbers; Tunables): paid every Sunday from the Fund, Chief ₱700, Councilor ₱400; the
  Treasurer a salary; the Village Watch and Health Worker per shift (D-204's jobs). It shows on the board like every
  other peso (a transfer in the MoneyFlow ledger, Fund to player).
- **The public ledger** (the Fund board at the Hall, and on the phone once read there): **In** (permits and rent,
  sales tax, land tax, gifts) and **Out** (honoraria, salaries, fiesta, projects) for **This season** / **Last
  season**, the balance at the bottom; tap a line for who, when and who approved it. This is what reporters read
  (D-1403).
- **Appointing staff:** the Treasurer from players and AI villagers by reputation; the council can block it.
- **A recall vote:** once 3 players ask, every player gets a card ("Three players asked to recall Chief Juan. Vote by
  Rainy 20; a majority of voters removes the Chief.") **Keep** / **Recall**. A recalled Chief's seat goes to the
  Councilor with the most votes at the last election until the next one (PO decision). Offline there is no recall by
  players; a scandal can open one (D-1404).
- **Dev notes:** the Fund is a ledger account in core:sim; every change the Chief proposes is a `ProposeChange`
  action, council votes are actions too, and the night applies what passed (rates from the next season's first
  night), so the server, the phone and the bots agree.
- **Placeholders:** sheet icons stand in for tax, project and staff badges; frames 5 and 6 stand on the farm mock.

## D-1403 result (in review)

Figma page **Reporter + Village Daily (D-1403)** (one section): nine phone frames (2x), no new art. Rules are the
design doc's Village Daily and Reporter (decided): Reporter is a Jobs Board role (Public Service skill) paid per
story; reporters investigate by talking to villagers, checking the public ledger and photographing evidence; a story
needs enough evidence before the editor (Nora) runs it; a false or weak story costs the reporter's credibility; ads
in the paper pay reporters; a story tip (loved by Nora and Mika) counts as a loved gift.

- **Getting the job:** at the Jobs Board, or by talking to Nora at the Daily (**Work**: "Got a nose for news? I pay
  for every story that runs."). Like every Jobs Board role it can be a sub-role.
- **Leads** (a **Notebook** tab in the phone, PO decision): the leads the reporter knows about, each with a rough
  difficulty ("The fiesta line · board vs cost", "Record harvest at Lena's · easy", "Who took the quarry stone? ·
  hard"); **Open** / **Published**. Leads come from the ledger (a line that doesn't match its paper trail), from
  villagers' story tips, from incidents (D-1404) and from the day's news (records, new businesses). Easy leads are
  good-news stories with one piece of evidence; scandal leads need three.
- **Evidence, three kinds** (the doc's): **the ledger** (on the Fund board, a line whose receipts at the Hall don't
  add up: "₱2,000 of the fiesta line has no receipt." **Note it**), **a witness** (a villager who saw it; talking adds
  **Note it** to the talk box; toast "Evidence: a witness (2 of 3 for a strong story).") and **a photo** (photo mode,
  D-1203, at the place; a chip names what the shot proves: "Evidence: receipt").
- **The story builder:** the headline question, the evidence with checks, the strength (**weak** 1, **fair** 2,
  **strong** 3 for a scandal), **Facts only** or **Bold headline** (a bold headline pays a little more and costs more
  credibility if the story is weak; PO decision), **Send to Nora**.
- **The editor:** strong enough runs ("A gap in the books, a witness and the receipt. That holds. Page one
  tomorrow."); not enough comes back with what's missing ("Not enough yet. Bring one more piece.") and costs nothing.
  Nora only refuses; running a weak story is something a player can force only with **Bold headline** on a fair one.
- **Page one:** the next morning's Daily (D-1204's paper) opens with the story and the reporter's name ("By Juan"),
  and a line from the Hall ("The Treasurer will explain the fiesta line at a hearing on Rainy 17.", D-1404).
- **Pay** (PO numbers; Tunables): ₱600 for page one, ₱250 inside, paid by the Daily from ads; credibility up for a
  story that holds, down for one that doesn't. Credibility raises the pay (up to +50%) and makes villagers talk more
  readily. The Investigation bonus (the reporter perk in the skills table) finds evidence faster.
- **Offline** the politics default is Drama with AI officials, so solo players get the reporter storyline: the AI
  officials make shady moves (D-1404) for the reporter to find.
- **Dev notes:** evidence is a set of flags on a lead (ledger gap, witness, photo); the shady act that creates the
  lead also places its evidence (the ledger line without receipt, the witness's dialogue, the place to photograph),
  all seeded, so the story is the same on every device.
- **Placeholders:** Nora uses the cooperative manager's sprite; talk frames stand in the hardware store mock; the
  newspaper keeps D-1204's farm photo; the receipt shot is the farm mock.

## D-1404 result (in review)

Figma page **Scandals + incidents (D-1404)** (one section): nine phone frames (2x), no new art. Rules are the design
doc's Corruption and scandals and Village incidents (decided): officials can skim the Fund (up to 10% of a project),
take kickbacks, accept bribes or report ghost projects; every shady act leaves evidence (a ledger gap, a witness, a
paper trail), more for a bigger act; a published scandal drops the official's reputation and their sales for a while,
opens a recall vote and, with strong evidence, claws the money back with a fine; a weak story hurts the reporter
instead; the politics setting is Clean, Drama or AI only (offline: Drama with AI officials); incidents at most one a
player a day, none in week 1, Normal / Low / Off; players never steal from each other; incidents appear in the Daily
and help requests go to the service board as paid work.

- **A shady option** (Drama only, offered where the act happens): on the Chief's desk when a project's money is
  released, a card: "Skim 10%? ₱1,500 of the market roof goes to you; the roof gets built smaller. It leaves a gap in
  the ledger and a paper trail at the Hall." **Keep it clean** (first, the default) / **Skim ₱1,500**. The card always
  names the evidence it leaves (PO decision: no hidden traps). Kickbacks show when awarding a project; ghost projects
  when marking one finished.
- **A bribe offer** reaches an official as a message from a player or an AI villager: "An offer from Lena. ₱2,000 if
  her stall rent goes down next season. Taking it leaves a witness." **Refuse** / **Take it**. Players can offer
  bribes only to officials, only in Drama.
- **The scandal breaks** when a reporter's strong story runs (D-1403): page one names the official and the evidence
  ("Chief skimmed ₱1,500 from the roof fund: the ledger, a builder and a receipt show it. By Mika.") and the box says
  "Hearing today. The council hears the Chief at the Hall at 10:00. A recall vote opens."
- **The hearing** (PO decision, kept to one scene): the most senior other official (a Councilor) reads the outcome:
  with strong evidence, "Return the ₱1,500 and a ₱750 fine to the Fund." **Pay back and the fine** (a 50% fine, PO
  number; Tunables; what cash can't cover becomes debt, like the healer). With fair evidence, no claw-back: only the
  reputation and the recall vote.
- **The outcome:** toast "Returned ₱1,500 and a ₱750 fine to the Fund. Reputation −15." and "Villagers buy less at
  your stall for 7 days." (−20% demand, PO numbers). A clean rest of the term wins it back.
- **The recall vote** opens on its own (D-1402's card): "The Daily showed Chief Juan skimmed the roof fund. Vote by
  Rainy 24..." Offline, NPC villagers vote by reputation.
- **AI officials** (Drama and AI only) make shady moves on a seeded roll, scaled by their style, and leave the same
  evidence, so solo players get the reporter storyline; an AI official caught twice doesn't run again (PO decision).
- **Incidents** (the doc's table, at most one a player a day, none on days 1–7): the night card or a morning toast
  says what happened and what prevents it. **Theft** ("Overnight: 4 kg of tomatoes went missing from your stall. The
  Village Watch was off duty. A dog at the stall, or a Watch patrol, keeps thieves away."), **fire** (a fire
  extinguisher upgrade; firefighters at Town), **lost item or pet** (a help request on the service board: "Mika lost
  her camera by the river. ₱300 on the service board to whoever finds it." **Later** / **Take the job**). Witnessing
  one gives a story tip for a reporter (a loved gift for Nora and Mika).
- **The setting** (world settings, set by the creator or the host; changing it later needs the host): **Politics**:
  **Clean** (no shady options), **Drama** (everything), **AI only** (only AI officials can be corrupt, players
  investigate); **Incidents**: **Normal** / **Low** / **Off**. In Clean there are no scandal leads, but reporters
  still write good-news stories.
- **Dev notes:** every shady act is an action that writes its evidence into the state (ledger entry without receipt,
  witness flag on an NPC, a photographable spot) on a seeded stream of its own; the setting gates which actions
  exist, so a Clean server never shows the cards.
- **Placeholders:** the hearing uses the oath scene (farm mock, market manager sprite); the paper keeps D-1204's farm
  photo.
