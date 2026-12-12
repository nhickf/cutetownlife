package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.common.NameProblem
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.FurnitureKind
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Pronoun
import kotlinx.serialization.Serializable

/** The whole world at one moment. Immutable: every change goes through [reduce]. Saved as-is by [SaveCodec]. */
@Serializable
data class GameState(
    val date: GameDate = GameDate.FIRST,
    /** One player for now; a list so multiplayer doesn't reshape saves later. */
    val players: List<Player>,
    /** The [SeededRandom] state, saved so a loaded game rolls the same numbers. */
    val rngState: Int,
    /**
     * The seed the world was created with; it never changes. Economy events roll from it and the season alone
     * ([eventSeed], CTL-517). Saves from before it load the stream's state as it stood, which is as fixed.
     */
    val worldSeed: Int = rngState,
    /** The world's numbers, fixed when it is created (what-if overrides included); old saves load the defaults. */
    val tunables: Tunables = Balance.DEFAULT,
    /**
     * The town wage index in thousandths (1000 = 1.0): side-job pay follows it ([shiftPay]). CTL-307 moves it each
     * season; until then it stays 1000, which old saves load with.
     */
    val wageIndexPermille: Int = WAGE_INDEX_BASE,
    /** The village's residents (Design Review M7): demand follows them ([dailyDemand]). */
    val population: Int = tunables.basePopulation,
    /** The size factor in thirds (3 = 1.0): set for the humans at creation, it only ratchets up ([sizeFactor]). */
    val sizeFactorThirds: Int = 3,
    /** Last night's prosperity, 0–100 ([prosperityTonight]). */
    val prosperity: Int = 0,
    /** This season's nightly prosperity so far, summed, and the nights counted: growth reads the average. */
    val prosperitySum: Long = 0,
    val prosperityNights: Int = 0,
    /** Units of each good at the wholesale market, shared by every player. */
    val wholesaleStock: Map<String, Long> = Wholesale.openingStock(tunables, population),
    /** Units of each good players sold into the wholesale market today (the NPC farms' top-up is that much less). */
    val wholesaleSoldToday: Map<String, Long> = emptyMap(),
    /** Today's weather, confirmed the night before from the [forecast]. Day 1 is clear. */
    val weather: Weather = Weather.CLEAR,
    /** The weather rolled for today and the coming days, soonest first ([Tunables.weatherDaysAhead] ahead). */
    val forecast: List<Forecast> = emptyList(),
    /** What the last night resolved, for the UI and the bots; null before the first night. */
    val lastNight: NightSummary? = null,
    /** Storms rolled and still to land, soonest first, announced or not yet ([stormWarnings] are the announced). */
    val storms: List<Storm> = emptyList(),
    /** The storm that landed this morning, if any; its buyer and market effects last the day. */
    val stormToday: Storm? = null,
    /** Every economy event rolled or scheduled so far, past ones kept, by start day (Design Review E3). */
    val economyEvents: List<EconomyEvent> = emptyList(),
    /** Inflation so far in thousandths (1000 = none): seed, upgrade and permit prices follow it ([inflated]). */
    val priceIndexPermille: Int = WAGE_INDEX_BASE,
    /** The marketplace board's open orders, oldest first (CTL-408, [BoardOrder]). */
    val board: List<BoardOrder> = emptyList(),
    /** The id the next order posted on the board gets. */
    val nextOrderId: Int = 1,
    /** Supply contracts offered and signed, oldest first (CTL-511, [Contract]); ended ones are gone. */
    val contracts: List<Contract> = emptyList(),
    /** The id the next contract offered gets. */
    val nextContractId: Int = 1,
    /** The town projects finished so far (CTL-701: the fishing pier opens the coast). */
    val projects: Set<TownProject> = emptySet(),
    /**
     * The Village Fund's pesos (CTL-703): it pays for stone and gravel sold to it ([Action.SellToFund]) and takes in
     * each night's rent, taxes, permits and board fees ([FUND_INCOME]). Counted apart from the money supply.
     */
    val villageFund: Long = tunables.mining.villageFundStart,
    /**
     * Each wholesale good's middle price ([wholesaleMiddle]) as the market opened on each of the last
     * [MIDDLE_HISTORY_DAYS] days, oldest first and today's last, written at the end of each night (CTL-825; CTL-819
     * kept yesterday's only). Read it through [middleHistory] (today's middle while a new world has none) and
     * [yesterdayMiddle]. A save before version 17 starts from yesterday's middle only.
     */
    val middleHistory: Map<String, List<Long>> = emptyMap(),
    /**
     * The villagers' requests on the board (CTL-865, D-903), open or taken, oldest first: rolled each night for the
     * morning ([withRequestsRolled]) in a world with a human player; due ones leave at night. A save before version
     * 23 starts with none.
     */
    val requests: List<Request> = emptyList(),
    /** The id the next request posted gets. */
    val nextRequestId: Int = 1,
    /**
     * Today's festival contest entries (CTL-867, [Action.EnterContest]), in the order they came; judged and cleared
     * at night ([contestResults]). A save before version 25 has none.
     */
    val contestEntries: List<ContestEntry> = emptyList(),
    /** Today's photo contest entries (CTL-951, [Action.EnterPhoto]); judged and cleared at night. */
    val photoEntries: List<PhotoEntry> = emptyList(),
    /** The winning photo that hangs at the Village Hall until the next judged photo contest (CTL-951), or null. */
    val hallPhoto: HallPhoto? = null,
    /** This week's photos sent to the Village Daily (CTL-951, [Action.SendToDaily]); picked and cleared Friday night. */
    val dailyEntries: List<DailyEntry> = emptyList(),
    /** The reader's photo the Village Daily last picked (CTL-951), or null. */
    val readerPhoto: ReaderPhoto? = null,
    /**
     * Today's rented festival stalls (CTL-926, [Action.RentFestivalStall]), by slot; settled and cleared at night
     * ([festivalStallsSettled]). A save before version 39 has none.
     */
    val festivalStalls: List<FestivalStall> = emptyList(),
    /**
     * The town project being funded or built (CTL-932, [ProjectRun]): the AI Chief starts one at night
     * ([projectOvernight]), the Village Fund and donations ([Action.Donate], [Action.DonateGoods]) fund it. Null when
     * none runs. A save before version 42 has none.
     */
    val townProject: ProjectRun? = null,
    /**
     * The Village Fund's public book (CTL-934, [FundBook]): this and last season's lines, opening and closing, and the
     * newest payments. Every change to [villageFund] writes it ([fundMoved]). A save before version 43 opens an empty
     * book at the fund as loaded.
     */
    val fundBook: FundBook = FundBook.opened(villageFund, date),
    /**
     * The village government (CTL-936, [Offices]): the Chief, the council, the term's last day, this term's candidates
     * and ballots. A save before version 44 starts with the starting holders to its year's last day, nobody filed.
     */
    val offices: Offices = Offices.starting(tunables.government, date),
    /**
     * The rates the village charges (CTL-938, [Rate]), each a percent of its default: 100 is the default, within
     * [GovernmentTunables.rateMinPercent]..[GovernmentTunables.rateMaxPercent]. A rate missing reads 100.
     */
    val rates: Map<Rate, Int> = Rate.entries.associateWith { 100 },
    /** Rates the council passed that start on the next season's first night (CTL-938), then join [rates]. */
    val pendingRates: Map<Rate, Int> = emptyMap(),
    /** The change the council votes on tonight (CTL-938), or null when none is open. */
    val proposal: Proposal? = null,
    /** The id the next [Proposal] gets (CTL-938). */
    val nextProposalId: Int = 1,
    /** A project the council chose to start next, ahead of the order (CTL-938); starts when none runs. */
    val chosenProject: TownProject? = null,
    /** Projects the council turned down, skipped once in the AI Chief's order (CTL-938). */
    val skippedOnce: Set<TownProject> = emptySet(),
    /** The stories that run in the Village Daily (CTL-941): the last 7 days', filed a day before they run. */
    val stories: List<Story> = emptyList(),
    /**
     * What the Village Fund pays toward each festival (CTL-947, [Change.FiestaBudget]): 0 to start, the council sets it
     * from 0 to [GovernmentTunables.fiestaBudgetMaxPesos]; paid the night before each festival ([fiestaPaid]).
     */
    val fiestaBudget: Long = 0,
    /** The fiesta budget the Fund last paid (CTL-947): the festival's day and the pesos; its demand reads it that day. */
    val fiestaSpent: FiestaSpend? = null,
    /** The recall of the player Chief being voted on (CTL-947, [Recall]), or null. */
    val recall: Recall? = null,
    /** The players who asked for a recall of the Chief in office (CTL-947), in order; cleared when one opens. */
    val recallAskers: List<String> = emptyList(),
    /** The last election's results (CTL-947): a recall's seat goes to its top councilor still on the council. */
    val lastElection: ElectionResult? = null,
    /** Every skim of a town project (CTL-958, [Scandal]), oldest first: its lead, its story and its hearing. */
    val scandals: List<Scandal> = emptyList(),
    /** Each post's last day ([GameDate.day]) a shift of it was worked (CTL-967): that night's guards read it. */
    val onDuty: Map<Post, Int> = emptyMap(),
    /**
     * The device that hosts this world (CTL-978, [Action.SetHost]): set when a save is first hosted; only its player
     * bans and unbans ([Action.Ban]). Null offline and in a save never hosted.
     */
    val hostDeviceId: String? = null,
    /** Devices the host banned (CTL-978): they can't join again; their house, stall and goods stay. */
    val banned: Set<String> = emptySet(),
    /** The most humans the world takes (CTL-978, [Action.JoinWorld]): 8, 4 on a phone host (the server sets it). */
    val maxPlayers: Int = DEFAULT_MAX_PLAYERS,
    /** The settlement's level (CTL-995, [townLevelReached]): a Village at the start, never back down. */
    val townLevel: TownLevel = TownLevel.VILLAGE,
    /** The day [townLevel] was reached (CTL-995); 1 for a Village from the start. */
    val townLevelSince: Int = 1,
    /** How fast the population grows each season (CTL-995, [Action.SetGrowthPace]); NORMAL by default. */
    val growthPace: GrowthPace = GrowthPace.NORMAL,
    /** Each built legacy project's donors by amount, the biggest first (CTL-997), for its plaque. */
    val legacyDonors: Map<TownProject, List<ProjectDonor>> = emptyMap(),
    /**
     * This year's regional fair entries (CTL-998, [Action.EnterRegionalFair]), in the order they came; cleared on the
     * fair's night.
     */
    val fairEntries: List<FairEntry> = emptyList(),
    /** The fair's night the village last won a category (CTL-998), for [fairDemandPercent]; null before any win. */
    val fairWonOn: Int? = null,
    /** The tricycle terminal's line and today's passengers taken or passed (CTL-1008); cleared every night. */
    val terminal: Terminal = Terminal(),
    /** Tricycles players offer to lease to another player (CTL-1013, [Action.OfferLease]); one open offer an owner. */
    val leaseOffers: List<LeaseOffer> = emptyList(),
    /** The growing pains running after last night (CTL-1024, [painsOvernight]), so each starts and ends once. */
    val painsRunning: Set<GrowingPain> = emptySet(),
    /**
     * The council's franchise cap (CTL-1025, [Change.CapFranchises]): while on, traffic doesn't run and no franchise is
     * sold past [GrowingPainsTunables.franchiseCap] in a City with growing pains on.
     */
    val franchiseCap: Boolean = false,
    /** The day ([GameDate.day]) whose night traffic started (CTL-1025), null while it doesn't run; the AI Chief's clock. */
    val trafficSince: Int? = null,
    /**
     * The kg mined by every player on each of the last [GrowingPainsTunables.pollutionDays] days (CTL-1026), oldest
     * first, today's appended at night ([withMinedKgLogged]); pollution reads their sum.
     */
    val minedKg: List<Long> = emptyList(),
    /** This season's clean-up drive turns (CTL-1026, [Action.JoinCleanUp]): who joined on which day; cleared at the goal. */
    val cleanUpJoins: List<CleanUpJoin> = emptyList(),
    /** The day ([GameDate.day]) pollution may return from (CTL-1026): the clean-up drive held it off until then. */
    val cleanUntil: Int? = null,
    /** The council's quarry quota (CTL-1026, [Change.QuarryQuota]): each player's kg mined a day is capped while on. */
    val quarryQuota: Boolean = false,
    /**
     * The town's buildings closed for want of upkeep (CTL-1030, [upkeepPaid]): each since when, and what it owes. One
     * reopens the night the Village Fund covers its [ClosedBuilding.owed] ([arrearsPaid]).
     */
    val closedBuildings: Map<TownProject, ClosedBuilding> = emptyMap(),
) {
    companion object {
        /**
         * A new game's players get the tutorial bonus in their core skill ([withTutorialBonus]) and the permit their
         * core role needs ([withRolePermit]).
         */
        private fun GameState.withTutorialBonuses(): GameState =
            copy(players = players.map { it.withTutorialBonus(tunables).withRolePermit() })

        const val STARTING_CASH = 1_500L

        /** The wage index of a town at its starting size: 1.0, in thousandths. */
        const val WAGE_INDEX_BASE = 1_000

        /** A new game with one player at 05:00 on day 1. */
        fun new(seed: Int, tunables: Tunables = Balance.DEFAULT): GameState = GameState(
            players = listOf(Player(id = "p1", name = "Player", cash = STARTING_CASH)),
            rngState = seed,
            tunables = tunables,
        ).withTutorialBonuses()

        /** A new game whose player is a vendor, with the vendor's cash, a stall lease and starting regulars. */
        fun newVendor(seed: Int, tunables: Tunables = Balance.DEFAULT): GameState = GameState(
            players = listOf(
                Player(
                    id = "p1",
                    name = "Player",
                    cash = tunables.vendorStartingCash,
                    role = Role.VENDOR,
                    stall = Stall(),
                    regulars = tunables.vendorStartingRegulars,
                ),
            ),
            rngState = seed,
            tunables = tunables,
        ).withTutorialBonuses()

        /**
         * A new game whose player is a butcher: the butcher's cash, a coop and pen lease, a meat stall, the
         * livestock permit and [LivestockTunables.butcherStartingHens] adult laying hens (Design Review M11).
         */
        fun newButcher(seed: Int, tunables: Tunables = Balance.DEFAULT): GameState = GameState(
            players = listOf(
                Player(
                    id = SOLO_PLAYER_ID,
                    name = "Player",
                    cash = tunables.livestock.butcherStartingCash,
                    role = Role.BUTCHER,
                    stall = Stall(),
                    coopCapacity = tunables.livestock.coopCapacity,
                    penCapacity = tunables.livestock.penCapacity,
                    animals = List(tunables.livestock.butcherStartingHens) { i ->
                        Animal(
                            id = i + 1,
                            kind = AnimalKind.CHICKEN,
                            fedDays = tunables.livestock.chickenAdultFedDays,
                            happiness = tunables.startingHappiness,
                        )
                    },
                ),
            ),
            rngState = seed,
            tunables = tunables,
        ).withTutorialBonuses()

        /** A new game whose player is a worker, who earns from side jobs. */
        fun newWorker(seed: Int, tunables: Tunables = Balance.DEFAULT): GameState = GameState(
            players = listOf(
                Player(id = SOLO_PLAYER_ID, name = "Player", cash = tunables.workerStartingCash, role = Role.WORKER),
            ),
            rngState = seed,
            tunables = tunables,
        ).withTutorialBonuses()

        /**
         * A new game whose player is a fisher (Design Review F1): the fisher's cash, a bamboo rod, the fishing license
         * and the small bangka for the river.
         */
        fun newFisher(seed: Int, tunables: Tunables = Balance.DEFAULT): GameState = GameState(
            players = listOf(
                Player(
                    id = SOLO_PLAYER_ID,
                    name = "Player",
                    cash = tunables.fishing.fisherStartingCash,
                    role = Role.FISHER,
                    tools = mapOf(Tool.ROD to HeldTool()),
                    fishing = FishingGear(smallBangka = true),
                ),
            ),
            rngState = seed,
            tunables = tunables,
        ).withTutorialBonuses()

        /** A new game whose player is a farmer, with the farmer's cash and leased plots. */
        fun newFarmer(seed: Int, tunables: Tunables = Balance.DEFAULT): GameState = GameState(
            players = listOf(
                Player(
                    id = "p1",
                    name = "Player",
                    cash = tunables.farmerStartingCash,
                    role = Role.FARMER,
                    plots = List(tunables.farmerStartingPlots) { Plot.Empty },
                ),
            ),
            rngState = seed,
            tunables = tunables,
        ).withTutorialBonuses()
    }
}

/**
 * One person in the village. [inventory] holds whole units (kg for KG items, pieces for PIECE items) in dated
 * batches; there are no fractional kg in the state. [iceBox] keeps goods [Tunables.iceBoxExtraDays] longer.
 * [clock] is the player's time today. [mustChooseWake] is set the morning after passing out, until
 * [Action.ChooseWake] is played; every other activity is refused until then. [plots] are addressed by index.
 * [stall] is null without a stall lease; [regulars] are buyers who favour this player's stall.
 * [debt] is owed to the Village Fund (rent the player couldn't pay); income pays it first. [unpaidRentDays] counts
 * nights rent went unpaid since the debt was last cleared; at [Tunables.suspendAfterUnpaidDays] the stall is
 * suspended until the debt is paid. Cash never goes negative. [bedtime] is set once the player is asleep for the
 * night; the night resolves when every player has one. Livestock: [animals] live in a leased coop and pen
 * ([coopCapacity] chickens, [penCapacity] pigs, 0 without a lease), buying them needs the [livestockPermit], and
 * [feedGrams] is the feed in stock. [skillMilliXp] is XP per skill in thousandths (see [xp] and [level]), and
 * [actionsToday] counts today's repeats of each XP activity (cleared at night). At the cooperative: [savings] (kept
 * apart from cash, so rent and debt never touch them), [lowestSavings] is the lowest nightly balance this season
 * (null until the first night of the season), [loan] is the micro-loan being repaid, and [creditScore] runs
 * 0..[Balance.MAX_CREDIT_SCORE]. The ledger: [flowsToday] and [flowsSeason] total each [MoneyFlow] so far today
 * and this season (a day's totals go to [PlayerNight.flows] at night, then start again), [lastSeasonFlows] holds the
 * season before's, and [activeMinutesToday] is the clock time spent on actions and travel today (sleep and [Action.Wait] aren't).
 * Side jobs: [shiftsToday] counts today's shifts (at most [Tunables.maxShiftsADay]), [wagesDue] is their pay, paid
 * at night, and [permitsBought] counts business permits bought (the worker's first costs less). The stall's
 * effective listings: [soldYesterday] is what the player sold of each good yesterday and [shownToday] what they put
 * on display of it today ([displayLimit]). [human] is false for an AI neighbor (it never counts towards the size
 * factor); [lastActiveDay] is the last day the player did anything but sleep (the ratchet counts recent humans).
 */
@Serializable
data class Player(
    val id: String,
    val name: String,
    val cash: Long,
    val stamina: Int = Balance.MAX_STAMINA,
    val inventory: Inventory = Inventory(),
    val clock: Clock = Clock.DAY_START,
    val mustChooseWake: Boolean = false,
    val role: Role? = null,
    val plots: List<Plot> = emptyList(),
    val stall: Stall? = null,
    val regulars: Int = 0,
    val iceBox: Boolean = false,
    /** The stall display (CTL-311): buyers weigh this player's stall × [Tunables.stallDisplayWeightPercent]. */
    val stallDisplay: Boolean = false,
    val debt: Long = 0,
    val unpaidRentDays: Int = 0,
    val bedtime: Bedtime? = null,
    val livestockPermit: Boolean = false,
    val coopCapacity: Int = 0,
    val penCapacity: Int = 0,
    val animals: List<Animal> = emptyList(),
    val feedGrams: Long = 0,
    val skillMilliXp: Map<Skill, Long> = emptyMap(),
    val actionsToday: Map<XpAction, Int> = emptyMap(),
    val savings: Long = 0,
    val lowestSavings: Long? = null,
    val loan: Loan? = null,
    val creditScore: Int = Balance.MAX_CREDIT_SCORE,
    val flowsToday: Map<MoneyFlow, Long> = emptyMap(),
    val flowsSeason: Map<MoneyFlow, Long> = emptyMap(),
    val lastSeasonFlows: Map<MoneyFlow, Long> = emptyMap(),
    val activeMinutesToday: Int = 0,
    val shiftsToday: Int = 0,
    val wagesDue: Long = 0,
    val permitsBought: Int = 0,
    val soldYesterday: Map<String, Long> = emptyMap(),
    val shownToday: Map<String, Long> = emptyMap(),
    val human: Boolean = true,
    /** How well this player's brain decides, for an AI neighbor ([isNeighbor]); null for a human. */
    val difficulty: Difficulty? = null,
    val lastActiveDay: Int = 0,
    /** The day the player joined the world (1 from the start): no economy event starts in their first season. */
    val joinedDay: Int = 1,
    /** The tools held, by kind; a tool not in the map is a fresh tier 1 one ([tool]). */
    val tools: Map<Tool, HeldTool> = emptyMap(),
    /** House upgrade 1 (CTL-407): more max stamina ([maxStamina]) and goods keep a day longer at home. */
    val houseUpgrade1: Boolean = false,
    /** House upgrade 2 (CTL-828, D-804): more max stamina still ([maxStamina]); bought only after upgrade 1. */
    val houseUpgrade2: Boolean = false,
    /** Pesos the marketplace board holds for this player's buy orders (CTL-408): still theirs, not cash to spend. */
    val boardCash: Long = 0,
    /** The haggler waiting for an answer at the stall (CTL-604, [Action.AnswerHaggle]); null when nobody is. */
    val haggle: Haggle? = null,
    /** Today's answered haggle prompts; they settle with the night's stall sales ([Haggling.settle]). */
    val haggleDeals: List<HaggleDeal> = emptyList(),
    /** Haggle prompts made today, at most [Tunables.hagglePromptsPerDay]. */
    val hagglePromptsToday: Int = 0,
    /** Meals eaten today (CTL-606): after [EatingTunables.fullMealsPerDay] they restore less ([mealValue]). */
    val mealsToday: Int = 0,
    /** What the player has done since joining (CTL-607): the first-season goals read it ([goalProgress]). */
    val tally: Tally = Tally(),
    /** True once the first-season goals' gift is taken ([Action.ClaimGoalGift]). */
    val goalGiftClaimed: Boolean = false,
    /** The player's fishing: license, bangka, traps, the creel and today's casts (CTL-701). */
    val fishing: FishingGear = FishingGear(),
    /** The player's mining: the quarry pass, where they are at the quarry or in the cave, carry and storage (CTL-703). */
    val mining: MiningGear = MiningGear(),
    /** The first day of the season the player's crop insurance covers (CTL-843, [insuredOn]); null: never bought. */
    val insuredSeason: GameDate? = null,
    /**
     * Kg per crop a storm took this morning from an insured player's field ([stormClaim]); paid tonight at the
     * wholesale middle ([insurancePayout]) and cleared.
     */
    val insuranceClaim: Map<String, Long> = emptyMap(),
    /** The player's furniture (CTL-854, D-805): the box and the pieces placed in the house. */
    val furniture: Furnishings = Furnishings(),
    /** The Village Hall's and the Cooperative's notices (CTL-858), oldest first, at most [MAX_NOTICES_KEPT]. */
    val inbox: List<Notice> = emptyList(),
    /** Per thread, the last day ([GameDate.day]) whose notices are read ([Action.ReadNotices]); absent: none read. */
    val noticesReadUpTo: Map<NoticeFrom, Int> = emptyMap(),
    /** Per villager id, this player's friendship with them (CTL-862); absent: never met. */
    val friendship: Map<String, Friendship> = emptyMap(),
    /** The player's standing in the village (CTL-862): 0 up, raised by requests and contests; nothing lowers it. */
    val reputation: Int = 0,
    /** Today's goals (CTL-880, [dailyGoalsOf]): rolled each morning for humans; null before the first roll. */
    val daily: DailyGoals? = null,
    /** The contest ribbons won (CTL-867), oldest first. */
    val ribbons: List<Ribbon> = emptyList(),
    /**
     * The house's storage (CTL-888): one store shared by every placed chest ([storageSlots]), batches as in the bag,
     * so goods age and spoil there too.
     */
    val storage: Inventory = Inventory(),
    /** A short boost (CTL-889): Refreshed from a festival snack until its time ([refreshed]); cleared at night. */
    val boost: Boost? = null,
    /** The day ([GameDate.day]) of the player's last heart event (CTL-894): one a day; null when none yet. */
    val heartEventOn: Int? = null,
    /** The romance candidate this player dates (CTL-899); null: single. Only humans date (AI neighbours never). */
    val partner: Partner? = null,
    /** The engagement to the partner (CTL-901); null: not engaged. */
    val engaged: Engagement? = null,
    /** The day ([GameDate.day]) the wedding bands were ordered from Ramon (CTL-901); null: no order waiting. */
    val bandsOrder: Int? = null,
    /** The villager this player married (CTL-902); null: not married. Only humans marry (AI neighbours never). */
    val spouse: Spouse? = null,
    /** What happened at the start of today (CTL-905): the spouse's chore, the pet's find; null when nothing did. */
    val morning: MorningSummary? = null,
    /** The player's pet (CTL-907); null: none. Only humans keep one (brains never adopt). */
    val pet: Pet? = null,
    /** The stray waiting by the door (CTL-907, [Action.AdoptStray] / [Action.DeclineStray]); null: none. */
    val strayOffer: PetKind? = null,
    /** True once a stray was adopted or declined (CTL-907): no other stray comes. */
    val strayAnswered: Boolean = false,
    /** The player's children and the one on the way (CTL-915). Only humans start a family. */
    val family: Family = Family(),
    /** The seat this player holds and its term's last day (CTL-936); null: no office. */
    val office: Office? = null,
    /** The reporter job (CTL-941); null: none. Only humans take it (brains never report). */
    val reporter: Reporter? = null,
    /** [Tally.harvestedKg] as the last night found it (CTL-941): the day's harvest is the tally less this. */
    val harvestMark: Long = 0,
    /** The collection book (CTL-944): item id to what was found; only harvests, catches, mining and cooking add. */
    val book: Map<String, BookEntry> = emptyMap(),
    /** The day each [CollectionSet] was completed (CTL-944); its bonus works from then on. */
    val setsComplete: Map<CollectionSet, Int> = emptyMap(),
    /** The Hall of Fame's plaques earned, each with the day ([GameDate.day]) it was earned (CTL-949); never taken back. */
    val plaques: Map<Plaque, Int> = emptyMap(),
    /** The highest rank by net worth reached (CTL-994, [ranksReached]); never falls. */
    val rank: Rank = Rank.NEWCOMER,
    /** The player's photos (CTL-950), oldest first, at most [PhotoTunables.albumMax]; metadata only. */
    val album: List<Photo> = emptyList(),
    /** Photos taken so far: the next is "photo-(N+1)", so ids never repeat after a delete. */
    val photosTaken: Int = 0,
    /** Photos today that gave Tech XP (CTL-1023), up to [PhotoTunables.photoXpPerDay]; cleared each night. */
    val photoXpToday: Int = 0,
    /** A door lock bought at the Hardware Store (CTL-956, [Upgrade.DOOR_LOCK]): no thief comes. */
    val doorLock: Boolean = false,
    /** A cold (CTL-956): while set, [maxStamina] is lower; clears the morning after [Sickness.until] or by [Action.TreatSickness]. */
    val sick: Sickness? = null,
    /** A fire extinguisher bought at the Hardware Store (CTL-965, [Upgrade.FIRE_EXTINGUISHER]): no kitchen fire. */
    val extinguisher: Boolean = false,
    /** A scorched kitchen after a night's fire (CTL-965); null: none. Cleared only by [Action.RepairKitchen]. */
    val scorched: Scorch? = null,
    /** The day ([GameDate.day]) of the player's last accepted [Action.Cook] (CTL-965); null: never cooked. */
    val cookedOn: Int? = null,
    /** The player's vehicles, one of each kind at most (CTL-1002, [Vehicle]); empty: none. */
    val vehicles: Map<VehicleKind, Vehicle> = emptyMap(),
    /** The kind the player is riding right now (CTL-1002; one at a time), null: on foot. Cleared every night. */
    val riding: VehicleKind? = null,
    /** The player's driver's license (CTL-1003, [Action.TakeLicenseTest]); null: none. */
    val license: License? = null,
    /** The day ([GameDate.day]) of the player's last license test (CTL-1003): one try a day; null: never tried. */
    val licenseTestedOn: Int? = null,
    /** The vehicle the player leases (CTL-1004, [Action.LeaseTricycle]); null: none. It is in [vehicles], leased. */
    val lease: Lease? = null,
    /** A lease ended today (CTL-1004, [Action.EndLease]): that day's boundary and fuel are still paid tonight. */
    val leaseEnded: LeaseEnded? = null,
    /** The player's tricycle franchise (CTL-1008, [Action.BuyFranchise]); null: none. */
    val franchise: Franchise? = null,
    /** A Town vehicle ordered from the City and paid (CTL-1010, [Action.BuyVehicle]); null: none. Arrives tonight. */
    val vehicleOrder: VehicleOrder? = null,
    /** The player's jeepney route franchise (CTL-1011, [Action.BuyRouteFranchise]); null: none. */
    val routeFranchise: Franchise? = null,
    /** The jeepney trip hours this player drove today (CTL-1011, [Action.DriveJeepneyTrip]); cleared every morning. */
    val tripsToday: List<Int> = emptyList(),
    /** The driver hired for the tricycle or the jeepney (CTL-1012, [Action.HireDriver]); null: none. */
    val driver: HiredDriver? = null,
    /**
     * The player's spare tricycles at home (CTL-1013, the fleet): those past the one in [vehicles], each with its own
     * condition. Only the one in [vehicles] is ridden; spares are leased out first. Never more than
     * [VehicleTunables.fleetMax] tricycles owned in all ([tricyclesOwned]).
     */
    val fleet: List<Vehicle> = emptyList(),
    /** The player's tricycles leased to other players (CTL-1013, [LeasedOutTricycle]); still the owner's. */
    val leasedOut: List<LeasedOutTricycle> = emptyList(),
    /** The player's Trades course (CTL-1017, [Action.EnrolCourse]); null: never enrolled, or the course lapsed. */
    val trades: TradesCourse? = null,
    /**
     * After a scandal's hearing (CTL-958): through this day ([GameDate.day]) the player's stall buyers are
     * [DramaTunables.scandalDemandPercent] of normal ([scandalBuyerPercent]); null: no scandal.
     */
    val scandalUntil: Int? = null,
    /** The public post the player holds (CTL-967, [Action.ApplyForPost]); null: none. Only humans apply. */
    val post: Post? = null,
    /** Post shifts worked so far (CTL-967): every [GovernmentTunables.postReputationShifts]th adds 1 reputation. */
    val postShifts: Int = 0,
    /** Today's post shifts' pay, paid tonight out of the Village Fund (CTL-967, [postPayPaid]); never debt. */
    val postPayDue: Long = 0,
    /** Which generation of the family plays (CTL-973): 1 to start, +1 each [Action.Retire]. */
    val generation: Int = 1,
    /** The retired parents (CTL-973, [Action.Retire]); null until the first retirement. */
    val elders: Elders? = null,
    /**
     * The device a server knows this human by (CTL-978, [GameState.playerFor]); null offline and for AI neighbours.
     */
    val deviceId: String? = null,
    /**
     * The character's look as the creator's layer ids (CTL-978, core:render's CharacterLook): set for a player who
     * joined a server world ([Action.JoinWorld]), so the others draw them; empty offline (the slot keeps it there).
     */
    val look: List<String> = emptyList(),
    /** How the village speaks of this player (CTL-978, [Action.JoinWorld]); null: never chosen (offline so far). */
    val pronoun: Pronoun? = null,
    /**
     * Since when this human is away from a server world (CTL-979, [Action.SetAway]); null: here. An away player doesn't
     * hold the day up ([nightDue]). Never set offline.
     */
    val away: AwaySince? = null,
    /** The helpers hired for while away (CTL-980, [Action.HireHelpers]); null: none. Cleared when they stop. */
    val helpers: Helpers? = null,
    /** What the player listed on the last day they stocked the stall (CTL-980): the stall keeper lists it. */
    val lastListed: LastListed? = null,
    /**
     * Each away night's [PlayerNight] (CTL-980), oldest first, at most [HelperTunables.maxAwayDays] + 1 kept;
     * [Action.SetAway] back hands them over ([Outcome.awayNights]) and clears them.
     */
    val awayNights: List<PlayerNight> = emptyList(),
    /**
     * The board trades with other players made today (CTL-989): each accepted [Action.FillOrder] adds one for the
     * filler and one for the poster. The night copies them to [PlayerNight.boardTrades] and clears them.
     */
    val boardTradesToday: List<BoardTrade> = emptyList(),
) {
    /** True while unpaid rent keeps the stall from being stocked, after [Tunables.suspendAfterUnpaidDays] nights. */
    fun stallSuspended(tunables: Tunables): Boolean = debt > 0 && unpaidRentDays >= tunables.suspendAfterUnpaidDays

    /** [amount] pesos of income: debt is paid first, the rest goes to cash. Clearing the debt lifts a suspension. */
    fun earn(amount: Long): Player {
        val toDebt = minOf(debt, amount.coerceAtLeast(0))
        val left = debt - toDebt
        return copy(cash = cash + amount - toDebt, debt = left, unpaidRentDays = if (left == 0L) 0 else unpaidRentDays)
    }
}

/** When a player went to bed (their own clock), and whether they passed out instead of sleeping. */
@Serializable
data class Bedtime(val at: Clock, val passedOut: Boolean)

/** How a player who passed out recovers the next morning. */
enum class WakeChoice {
    /** Pay the healer (a share of net worth, with a floor and a cap) and wake with more stamina than resting. */
    HEALER,

    /** Free, but wake with less stamina. */
    REST,
}

/** Everything a player (or a bot) can do, as the acting player of a [PlayerAction]. Grows one action at a time. */
@Serializable
sealed interface Action {
    /**
     * Go to bed. Once every player is asleep the night resolves and everyone wakes at 05:00, with less stamina
     * for those who went to bed after midnight.
     */
    @Serializable
    data object Sleep : Action

    /** Spend [minutes] on the clock without stamina, for walking between places (the caller knows the distance). */
    @Serializable
    data class Walk(val minutes: Int) : Action

    /**
     * Let [minutes] pass doing nothing (waiting for a shop to open or a stall round): like [Walk], but it isn't
     * active time ([Player.activeMinutesToday]).
     */
    @Serializable
    data class Wait(val minutes: Int) : Action

    /** Plant [cropId] on the empty [plot], paying the seed pack. */
    @Serializable
    data class Plant(val plot: Int, val cropId: String) : Action

    /** Water the crop on [plot], so it grows tonight. */
    @Serializable
    data class Water(val plot: Int) : Action

    /** Harvest the ready crop on [plot] into the inventory. */
    @Serializable
    data class Harvest(val plot: Int) : Action

    /** Lease one more plot at the Village Hall, up to the plot cap. */
    @Serializable
    data object LeasePlot : Action

    /** Buy [upgrade] at the Hardware Store. */
    @Serializable
    data class BuyUpgrade(val upgrade: Upgrade) : Action

    /**
     * Repair [tool] at the Hardware Store, back to full condition; [atWorkbench]: at the player's own placed workbench by
     * a Trades-certified player for half the price (CTL-1017, [repairToolAtWorkbench]).
     */
    @Serializable
    data class RepairTool(val tool: Tool, val atWorkbench: Boolean = false) : Action

    /** Harvest the growing crop on [plot] early, for part of its yield, while a typhoon is announced. */
    @Serializable
    data class EarlyHarvest(val plot: Int) : Action

    /** Buy [quantity] units of [itemId] at the wholesale market, at the current quote. */
    @Serializable
    data class BuyWholesale(val itemId: String, val quantity: Long) : Action

    /** Sell [quantity] units of [itemId] from the inventory to the wholesale market, at the current quote. */
    @Serializable
    data class SellWholesale(val itemId: String, val quantity: Long) : Action

    /** Move [quantity] units of [itemId] from the inventory onto the stall at [tier]; they sell at night. */
    @Serializable
    data class StockStall(val itemId: String, val quantity: Long, val tier: Tier) : Action

    /**
     * Give the stall lease back at the village hall (CTL-412): no stall rent from tonight, and anything listed today
     * comes back to the inventory. Regulars, the display and the ice box stay the player's.
     */
    @Serializable
    data object GiveUpStall : Action

    /** Take a stall lease at the village hall; it costs the nightly stall rent from tonight, as every lease does. */
    @Serializable
    data object TakeStall : Action

    /**
     * Stand at the stall for up to [minutes] (CTL-604): the first haggler meanwhile becomes a prompt
     * ([Player.haggle]) and the tending stops there, while the day's prompts last.
     */
    @Serializable
    data class TendStall(val minutes: Int) : Action

    /** Answer the haggler waiting at the stall ([Player.haggle]); the sale settles with the night's. */
    @Serializable
    data class AnswerHaggle(val answer: HaggleAnswer) : Action

    /**
     * Eat one [itemId] from the bag (CTL-606): food restores its stamina, up to the maximum ([staminaFromMeal]). The
     * oldest unit of [quality] (CTL-886: a GOLD dish restores more), or the oldest of any quality when it is null.
     */
    @Serializable
    data class Eat(val itemId: String, val quality: Quality? = null) : Action

    /**
     * Cooks [batches] of recipe [recipe] ([CookingTunables.recipes]) at the player's placed kitchen counter (CTL-886;
     * the screen sends it only at the counter, as [Sleep] at the bed): [cook].
     */
    @Serializable
    data class Cook(val recipe: String, val batches: Int = 1) : Action

    /** Order one [itemId] off the eatery's menu: eaten there when [eatHere], else taken away into the bag. */
    @Serializable
    data class OrderMeal(val itemId: String, val eatHere: Boolean) : Action

    /** Buys [amount] of the snack [itemId] from a festival food cart (CTL-889, [buySnack]) into the bag. */
    @Serializable
    data class BuySnack(val itemId: String, val amount: Long = 1) : Action

    /**
     * Buys [amount] of [itemId] from the traveling jeweler on a festival afternoon (CTL-928, [buyFromJeweler]) into the
     * bag.
     */
    @Serializable
    data class BuyFromJeweler(val itemId: String, val amount: Long = 1) : Action

    /** Gives [pesos] (at most what is still missing) to the running town project (CTL-932, [donate]). */
    @Serializable
    data class Donate(val pesos: Long) : Action

    /** Gives [kg] of stone or gravel to the running town project at the fund's price (CTL-932, [donateGoods]). */
    @Serializable
    data class DonateGoods(val itemId: String, val kg: Long) : Action

    /**
     * Files to run for [seat] in this term's election at the chief desk (CTL-936, [fileForOffice]), promising the town
     * project [promise] (or none).
     */
    @Serializable
    data class FileForOffice(val seat: Seat, val promise: TownProject? = null) : Action

    /** Takes the player's candidacy back before filing closes (CTL-936, [withdrawCandidacy]). */
    @Serializable
    data object WithdrawCandidacy : Action

    /**
     * The player Chief proposes [change] to the council at the chief desk in hall hours (CTL-938, [proposeChange]); it
     * is voted on tonight. No clock or stamina.
     */
    @Serializable
    data class ProposeChange(val change: Change) : Action

    /** A player councilor votes on the open proposal [proposalId], at any hour (CTL-938, [councilVote]). */
    @Serializable
    data class CouncilVote(val proposalId: Int, val yes: Boolean) : Action

    /**
     * A human asks for a recall of the player Chief at the chief desk in hall hours (CTL-947, [askRecall]); once
     * [GovernmentTunables.recallAskers] distinct players asked, a recall opens. No clock or stamina.
     */
    @Serializable
    data object AskRecall : Action

    /** A human other than the Chief votes on the open recall, anywhere: [keep] the Chief, or recall them (CTL-947). */
    @Serializable
    data class RecallVote(val keep: Boolean) : Action

    /**
     * Takes the reporter job from Nora ([villager], CTL-941, [takeReporterJob]); any role, humans only. No clock or
     * stamina.
     */
    @Serializable
    data class TakeReporterJob(val villager: String = NORA) : Action

    /** Gives the reporter job up (CTL-941, [quitReporterJob]). */
    @Serializable
    data object QuitReporterJob : Action

    /**
     * Notes [evidence] on lead [leadId] (CTL-941, [noteEvidence]): a [Evidence.WITNESS] needs [villager] to be the lead's
     * witness; a [Evidence.LEDGER] is for project leads (the screen sends it from the Fund board). No clock or stamina.
     */
    @Serializable
    data class NoteEvidence(
        val leadId: String,
        val evidence: Evidence,
        val villager: String? = null,
        /** The album photo noted as [Evidence.PHOTO] (CTL-958); null for the other pieces. */
        val photoId: String? = null,
    ) : Action

    /**
     * Files a story on lead [leadId] with Nora ([villager], CTL-941, [fileStory]); it runs tomorrow, [bold] or facts only.
     * One a day. No clock or stamina.
     */
    @Serializable
    data class FileStory(val leadId: String, val bold: Boolean = false, val villager: String = NORA) : Action

    /**
     * Casts a ballot on voting day at the hall (CTL-936, [castVote]): [chief] (or none) and up to
     * [GovernmentTunables.councilSeats] [council] candidates.
     */
    @Serializable
    data class CastVote(val chief: Holder? = null, val council: List<Holder> = emptyList()) : Action

    /** Rents festival stall [slot] on the plaza for the afternoon (CTL-926, [rentFestivalStall]). */
    @Serializable
    data class RentFestivalStall(val slot: Int) : Action

    /** Puts [quantity] of [itemId] from the bag on the player's festival stall at [tier] (CTL-926). */
    @Serializable
    data class StockFestivalStall(val itemId: String, val quantity: Long, val tier: Tier) : Action

    /** Takes every listing of [itemId] off the player's festival stall back to the bag (CTL-926). */
    @Serializable
    data class UnstockFestivalStall(val itemId: String) : Action

    /** The morning after passing out: pick how to recover. */
    @Serializable
    data class ChooseWake(val choice: WakeChoice) : Action

    /** Buy the livestock permit at the village hall, needed before buying animals. */
    @Serializable
    data object BuyPermit : Action

    /** Buy a chick or a piglet; it needs room in the coop or the pen. */
    @Serializable
    data class BuyAnimal(val kind: AnimalKind) : Action

    /** Buy [kg] of animal feed at the cooperative into the feed stock. */
    @Serializable
    data class BuyFeed(val kg: Long) : Action

    /** Feed every animal not yet fed today, from the feed stock. */
    @Serializable
    data object FeedAnimals : Action

    /** Butcher the grown animal [animalId] into meat. */
    @Serializable
    data class Butcher(val animalId: Int) : Action

    /** Sell the grown animal [animalId] live to the butcher shop, at [livePrice]. */
    @Serializable
    data class SellAnimal(val animalId: Int) : Action

    /** Work one 4-hour shift of [job], starting now; the clock must be on one of the job's start times. */
    @Serializable
    data class WorkShift(val job: Job) : Action

    /** Move [amount] pesos of cash into savings at the cooperative. */
    @Serializable
    data class Deposit(val amount: Long) : Action

    /** Move [amount] pesos of savings back to cash at the cooperative. */
    @Serializable
    data class Withdraw(val amount: Long) : Action

    /** Borrow [amount] pesos from the cooperative, repaid at night by [loanDailyPayment] for [Tunables.loanDays] nights. */
    @Serializable
    data class TakeLoan(val amount: Long) : Action

    /**
     * Buy crop insurance at the cooperative's bank window (CTL-843) for this season: on its first
     * [InsuranceTunables.buyByDay] days, [insurancePremium] in cash.
     */
    @Serializable
    data object BuyCropInsurance : Action

    /**
     * Post an order on the marketplace board: sell (or, [side] BUY, want) [quantity] units of [itemId] at [price]
     * pesos a unit for [days] days, today included; the listing fee is paid now ([boardFee]).
     */
    @Serializable
    data class PostOrder(
        val itemId: String,
        val quantity: Long,
        val price: Long,
        val days: Int,
        val side: OrderSide = OrderSide.SELL,
    ) : Action

    /** Fill [quantity] units of another player's board order [orderId]: buy from a sell order, sell into a buy order. */
    @Serializable
    data class FillOrder(val orderId: Int, val quantity: Long) : Action

    /** Take the player's own open board order [orderId] down early: goods or held money back, the fee stays paid. */
    @Serializable
    data class CancelOrder(val orderId: Int) : Action

    /**
     * Offer a supply contract at the Village Hall (CTL-511): [kgPerDay] units of [itemId] a night at [price] pesos a
     * unit for [days] nights, the first [startsIn] nights after it is signed; [side] BUY: the offerer buys. Made to
     * player [to] only, or (null) open on the board.
     */
    @Serializable
    data class OfferContract(
        val itemId: String,
        val kgPerDay: Long,
        val price: Long,
        val days: Int,
        val to: String? = null,
        val side: OrderSide = OrderSide.BUY,
        val startsIn: Int = 1,
    ) : Action

    /**
     * Sign the open contract offer [contractId], all of it or (CTL-513) a part of [kgPerDay] a night, at least
     * [Tunables.contractMinPartKg]: the rest stays open. The buyer pays the board fee on what is signed now
     * ([contractFee]).
     */
    @Serializable
    data class AcceptContract(val contractId: Int, val kgPerDay: Long? = null) : Action

    /** Take down an open offer of one's own, or end a signed contract before its first delivery day. */
    @Serializable
    data class CancelContract(val contractId: Int) : Action

    /**
     * Cast a line at [spot] (CTL-701, Design Review F1), timed by the mini-game or [CastTiming.Auto]; with [bait], one
     * piece of bait from the bag for a better bite.
     */
    @Serializable
    data class Cast(val spot: FishingSpot, val timing: CastTiming = CastTiming.Auto, val bait: Boolean = false) :
        Action

    /** Buy [count] pieces of bait at the cooperative. */
    @Serializable
    data class BuyBait(val count: Long) : Action

    /** Buy one crab trap at the Hardware Store (from Fishing 5). */
    @Serializable
    data object BuyTrap : Action

    /** Set one crab trap in the river; it is collected the next morning. */
    @Serializable
    data object SetTrap : Action

    /** Collect what the crab traps caught overnight. */
    @Serializable
    data object CollectTraps : Action

    /** Take the motor bangka out to the deep sea (from Fishing 8): deep-sea casts for the trip's length. */
    @Serializable
    data object DeepSeaTrip : Action

    /** Buy the quarry pass at the village hall (CTL-703), needed to go to the quarry. */
    @Serializable
    data object BuyQuarryPass : Action

    /** Buy the backpack at the Hardware Store (CTL-804): 10 kg more to carry on a quarry trip, for good. */
    @Serializable
    data object BuyBackpack : Action

    /** Go to the quarry: by jeep for the fare, or on foot ([walk]) for longer. */
    @Serializable
    data class GoToQuarry(val walk: Boolean = false, val by: VehicleKind? = null) : Action

    /** Come back from the quarry to the village, as [GoToQuarry] went (out of the cave first). */
    @Serializable
    data class LeaveQuarry(val walk: Boolean = false, val by: VehicleKind? = null) : Action

    /**
     * Buy a [kind] of vehicle at the Hardware Store (CTL-1001, CTL-1002): [Tunables.vehiclePrice] after inflation
     * ([MoneyFlow.VEHICLES]), an errand. One of each kind a player; a kind with no row in [VehicleTunables.table] is
     * [Rejection.NotSold].
     */
    @Serializable
    data class BuyVehicle(val kind: VehicleKind) : Action

    /**
     * Get on the player's [kind] of vehicle, or off ([kind] null) (CTL-1002); no clock, no stamina. One ridden at a
     * time: getting on another kind switches. Getting on marks today ridden.
     */
    @Serializable
    data class RideVehicle(val kind: VehicleKind?) : Action

    /** Repair the player's [kind] of vehicle at the Hardware Store, back to 100 (CTL-1001, [MoneyFlow.REPAIRS]). */
    @Serializable
    data class RepairVehicle(val kind: VehicleKind) : Action

    /**
     * Call a mechanic out for the player's broken-down [kind] of vehicle (CTL-1005, [mechanicRefusal]): anywhere outdoors
     * from 06:00 to 20:00, [mechanicPrice] ([MoneyFlow.REPAIRS]), a 30-minute wait, repaired on the spot.
     */
    @Serializable
    data class CallMechanic(val kind: VehicleKind) : Action

    /**
     * Ask a Trades-certified player to fix the player's broken-down [kind] of vehicle (CTL-1021, [askForMechanicRefusal]):
     * a REPAIR request on the board at the jeep stop, paid by the owner when a mechanic finishes it ([askForMechanic]).
     */
    @Serializable
    data class AskForMechanic(val kind: VehicleKind) : Action

    /**
     * Take the driver's license test at the Village Hall (CTL-1003): [answers] (an answer index each) to today's
     * [licenseQuestions] in order. The fee is paid pass or fail; one try a day ([licenseRefusal]). [professional]
     * (CTL-1010): the professional test instead, from Town after the driver's license ([proLicenseQuestions],
     * [proLicenseRefusal]); the day's one try is shared.
     */
    @Serializable
    data class TakeLicenseTest(val answers: List<Int>, val professional: Boolean = false) : Action

    /**
     * Lease Raf's spare tricycle at the Hardware Store (CTL-1004, D-1503): a leased tricycle in [Player.vehicles], the
     * boundary paid each night while leased ([MoneyFlow.LEASE]); an errand, nothing paid now ([leaseRefusal]).
     * [fromPlayer] (CTL-1013): take that player's [LeaseOffer] instead, the boundary paid to them ([MoneyFlow.BOUNDARY]).
     */
    @Serializable
    data class LeaseTricycle(val fromPlayer: String? = null) : Action

    /**
     * Offer one of the player's own tricycles to lease to another player at [pesosPerDay] a night (CTL-1013, D-1503,
     * [offerLeaseRefusal]): at the Hardware Store in its hours, an errand; one open offer a player.
     */
    @Serializable
    data class OfferLease(val kind: VehicleKind = VehicleKind.TRICYCLE, val pesosPerDay: Long) : Action

    /** Take the player's open lease offer down while no one leases it (CTL-1013); no clock. */
    @Serializable
    data object WithdrawLease : Action

    /** Give the leased vehicle back (CTL-1004): any time, no clock; nothing is charged from tonight. */
    @Serializable
    data object EndLease : Action

    /**
     * Buy the tricycle franchise at the Village Hall (CTL-1008, D-1503, [franchiseRefusal]): [franchisePrice]
     * ([MoneyFlow.PERMITS]), then [TransportTunables.franchiseSeasonPesos] each season's first night; an errand.
     */
    @Serializable
    data object BuyFranchise : Action

    /**
     * Buy the jeepney route franchise at the Village Hall (CTL-1011, D-1503, [routeFranchiseRefusal]): from Town, owning
     * a jeepney; [routeFranchisePrice] ([MoneyFlow.PERMITS]), then [JeepneyTunables.routeFranchiseSeasonPesos] each
     * season's first night; an errand.
     */
    @Serializable
    data object BuyRouteFranchise : Action

    /**
     * Drive the jeepney's round trip Village–City [at] the jeep stop ([TERMINAL_PLACE], CTL-1011, [jeepneyTripRefusal]):
     * in a trip's boarding minutes, on the jeepney, with the professional license and the route franchise; the trip's
     * minutes, the riders' fares and Labor XP ([Outcome.jeepneyTrip]).
     */
    @Serializable
    data class DriveJeepneyTrip(val at: String) : Action

    /**
     * Hire a driver for the owned tricycle (with its franchise) or jeepney (with the route franchise) (CTL-1012, D-1503,
     * [hireDriverRefusal]); said through the phone: no clock, no place. From tomorrow the vehicle is out all day with
     * the driver, who is paid [DriverTunables.driverWagePesos] each night ([driversAtWork]).
     */
    @Serializable
    data class HireDriver(val kind: VehicleKind) : Action

    /** Let the hired driver go (CTL-1012): the vehicle is the owner's again at once; no clock. */
    @Serializable
    data object FireDriver : Action

    /**
     * Join the end of the terminal line [at] the jeep stop ([TERMINAL_PLACE], CTL-1008) while riding a tricycle with a
     * franchise ([joinTerminalRefusal]); no clock. Moving away, going to bed or getting off clears the place.
     */
    @Serializable
    data class JoinTerminal(val at: String) : Action

    /** Leave the terminal line (CTL-1008); no clock. */
    @Serializable
    data object LeaveTerminal : Action

    /**
     * Take passenger [id] (CTL-1008, [rideRefusal]): only the first in line it is offered to; the drive's minutes, the
     * fare and Labor XP, then the end of the line again.
     */
    @Serializable
    data class TakeRide(val id: String) : Action

    /** Pass passenger [id] to the next in line, or to Raf when nobody is left (CTL-1008, [rideRefusal]); free. */
    @Serializable
    data class PassRide(val id: String) : Action

    /** Swing at one of today's open-quarry rock nodes. */
    @Serializable
    data object MineNode : Action

    /** Go down into the cave at [floor]: 1, or an elevator floor reached before. */
    @Serializable
    data class EnterCave(val floor: Int = 1) : Action

    /** Swing at the next rock of the cave floor the player is on. */
    @Serializable
    data object MineRock : Action

    /** Take the ladder down, once a broken rock showed it. */
    @Serializable
    data object DescendLadder : Action

    /** Climb out of the cave to the quarry. */
    @Serializable
    data object LeaveCave : Action

    /** Answer a cave-in warning: step back out of the cave. */
    @Serializable
    data object StepBack : Action

    /** Answer a cave-in warning: shore the floor up with a support beam. */
    @Serializable
    data object ShoreUp : Action

    /** Answer a cave-in warning: keep swinging (only this can injure). */
    @Serializable
    data object KeepSwinging : Action

    /** Take what fits in this trip's carry out of the quarry storage. */
    @Serializable
    data object CollectQuarryStorage : Action

    /** Have the quarry storage delivered to the bag, for a fee per 50 kg. */
    @Serializable
    data object DeliverQuarryStorage : Action

    /** Sell [quantity] of [itemId] (stone, gravel, bars) to the Hardware Store. */
    @Serializable
    data class SellToHardware(val itemId: String, val quantity: Long) : Action

    /** Sell [quantity] pieces of ore [itemId] to the junkshop. */
    @Serializable
    data class SellToJunkshop(val itemId: String, val quantity: Long) : Action

    /** Sell [kg] of stone or gravel to the Village Fund for its projects. */
    @Serializable
    data class SellToFund(val itemId: String, val kg: Long) : Action

    /** Have [bars] bars smelted from ore [oreId] at the blacksmith; they are ready the next morning. */
    @Serializable
    data class Smelt(val oreId: String, val bars: Long) : Action

    /** Buy [count] of the mining gear [itemId] (support beams; a hard hat, a lamp) at the Hardware Store. */
    @Serializable
    data class BuyMiningGear(val itemId: String, val count: Long = 1) : Action

    /**
     * Set this world's cave danger (Design Review M12, CTL-817): [MiningTunables.danger]. A world setting, no clock or
     * stamina; refused while any player is in the cave. Offline any human may set it (servers later: the host).
     */
    @Serializable
    data class SetCaveDanger(val danger: MiningDanger) : Action

    /** See the healer about a mining injury, instead of a day of rest. */
    @Serializable
    data object TreatInjury : Action

    /**
     * A device the server doesn't know yet joins the world (CTL-978, D-1002, [joinWorld]): a new human playing [role]
     * with its starter kit, named [name] ([Names.clean]), drawn as [look], spoken of by [pronoun]. A world action:
     * the acting player is ignored (the server sends it for nobody yet). After day 1 the join grant comes with it
     * ([join]). An AI neighbour of the same role stays. Refused [joinRefusal].
     */
    @Serializable
    data class JoinWorld(
        val deviceId: String,
        val name: String,
        val role: Role,
        val look: List<String> = emptyList(),
        val pronoun: Pronoun? = null,
    ) : Action

    /**
     * The server hosts this world on [deviceId] (CTL-978): [GameState.hostDeviceId], and at most [maxPlayers] humans
     * ([DEFAULT_MAX_PLAYERS], [PHONE_HOST_MAX_PLAYERS] on a phone). A world action, as [JoinWorld]; no refusal.
     */
    @Serializable
    data class SetHost(val deviceId: String, val maxPlayers: Int = DEFAULT_MAX_PLAYERS) : Action

    /**
     * The host bans [deviceId] (CTL-978, D-1001): it can't join again; its player's house, stall and goods stay. Only
     * the host's player ([GameState.hostDeviceId]); no clock. Refused [banRefusal]. Kicking is the server's.
     */
    @Serializable
    data class Ban(val deviceId: String) : Action

    /** The host lifts [deviceId]'s ban (CTL-978); no clock. Refused [unbanRefusal]. */
    @Serializable
    data class Unban(val deviceId: String) : Action

    /**
     * [deviceId]'s player left the game, timed out after the reconnect, or came back (CTL-979, D-1003): [away] true sets
     * [Player.away] (kept from the first day away), false clears it. A world action the server sends, as [JoinWorld]; no
     * clock. An away player doesn't hold the day up: going away may resolve the night ([nightDue]). Refused
     * [Rejection.NoSuchDevice].
     */
    @Serializable
    data class SetAway(val deviceId: String, val away: Boolean) : Action

    /**
     * The host's day timer ran out for [deviceId]'s player (CTL-979, D-1003): their day ends at their own clock, as if
     * they went to bed then (never passing out; the usual wake rules). A world action the server sends. Refused
     * [Rejection.NoSuchDevice], [Rejection.Asleep].
     */
    @Serializable
    data class TimeUp(val deviceId: String) : Action

    /**
     * The helpers that work while the player is away from a server world (CTL-980, D-1003): any combination; all false
     * dismisses them. No clock. Humans only ([Rejection.HumansOnly]). They work only on away nights ([helpersAtWork]).
     */
    @Serializable
    data class HireHelpers(val farmhand: Boolean, val animalKeeper: Boolean, val stallKeeper: Boolean) : Action

    /**
     * Set this world's drama (CTL-956): [DramaTunables.politics] and / or [DramaTunables.incidents], whichever is not
     * null. A world setting for humans only, no clock or stamina, saved with the tunables.
     */
    @Serializable
    data class SetWorldDrama(val politics: Politics? = null, val incidents: IncidentLevel? = null) : Action

    /**
     * Set this world's growth pace (CTL-995, [GameState.growthPace]): the season's population growth × its
     * [TownTunables.growthPacePercent]. A world setting for humans only ([Rejection.HumansOnly]), no clock or stamina.
     */
    @Serializable
    data class SetGrowthPace(val pace: GrowthPace) : Action

    /**
     * Switch growing pains on or off (CTL-1024, [GrowingPainsTunables.enabled]): a world setting for humans only
     * ([Rejection.HumansOnly]), on a server the host's player only ([Rejection.NotHost]); no clock or stamina.
     */
    @Serializable
    data class SetGrowingPains(val on: Boolean) : Action

    /**
     * Joins the clean-up drive at the river (CTL-1026, [joinCleanUp]): [place] is where the player stands (the village
     * `places` name, "River" for the drive), while polluted, in its hours, once a player a day.
     */
    @Serializable
    data class JoinCleanUp(val place: String) : Action

    /**
     * Enters [itemId] of [quality] from the bag in the regional fair's [category] (CTL-998, [enterRegionalFair]): at
     * the Village Hall in its hours on Cool 1..19 from Town, one a category a player; the judges keep the unit.
     */
    @Serializable
    data class EnterRegionalFair(
        val category: FairCategory,
        val itemId: String,
        val quality: Quality = Quality.NORMAL,
    ) : Action

    /**
     * Enters a grown animal of the player's in the regional fair's prize animal (CTL-1028, [enterRegionalFairAnimal]):
     * the hours and days of [EnterRegionalFair]; the animal stays home but can't be butchered or sold until the fair's
     * night ([Rejection.AtTheFair]).
     */
    @Serializable
    data class EnterRegionalFairAnimal(val animalId: Int) : Action

    /**
     * Enters the player's stall in the regional fair's best stall (CTL-1028, [enterRegionalFairStall]): the hours and
     * days of [EnterRegionalFair], scored by [stallFairScore].
     */
    @Serializable
    data object EnterRegionalFairStall : Action

    /**
     * See the healer about a cold (CTL-956, [Player.sick]): the healer's fee ([healerFee], [MoneyFlow.HILOT]), no debt,
     * [DramaTunables.sickTreatMinutes], no stamina. Clears the cold at once; stamina isn't refilled.
     */
    @Serializable
    data object TreatSickness : Action

    /**
     * Repair a scorched kitchen at the Hardware Store (CTL-965, [Player.scorched]): in its hours, an errand of
     * [DramaTunables.fireRepairMinutes], [kitchenRepairPrice] ([MoneyFlow.REPAIRS]), no debt, no stamina. Clears it at
     * once; the stamina isn't refilled.
     */
    @Serializable
    data object RepairKitchen : Action

    /**
     * Apply for a public [post] at the Village Hall (CTL-967, [applyForPost]): humans only, in the Hall's hours, with
     * [GovernmentTunables.postMinReputation] reputation, one post a player. Free; no clock or stamina.
     */
    @Serializable
    data class ApplyForPost(val post: Post) : Action

    /** Give the post up (CTL-967, [leavePost]), any time and anywhere. */
    @Serializable
    data object LeavePost : Action

    /**
     * Skim the town project being built (CTL-958, [skimProject]): the player Chief at the chief desk in the Hall's hours,
     * once a project; [DramaTunables.skimPercent] of its cost from the Village Fund into cash ([MoneyFlow.SKIM]), a
     * Fund book entry without a receipt, and the project finishes [DramaTunables.skimDelayDays] later. No clock or
     * stamina.
     */
    @Serializable
    data object SkimProject : Action

    /** Take Grandma Pilar's gift for meeting every first-season goal (CTL-607, [claimGoalGift]); once a player. */
    @Serializable
    data object ClaimGoalGift : Action

    /**
     * Take the reward of Today's goal [index] once it is done (CTL-880, [claimDailyGoal]); the last one claimed brings
     * the bonus for all of them. Only humans claim (the world screen, automatically); brains never do.
     */
    @Serializable
    data class ClaimDailyGoal(val index: Int) : Action

    /** Money in (positive) or out (negative) for the acting player, already priced by the caller. */
    @Serializable
    data class Pay(val amount: Long) : Action

    /** Buys a piece of [kind] at the Hardware Store into the furniture box (CTL-854); the bed isn't for sale. */
    @Serializable
    data class BuyFurniture(val kind: FurnitureKind) : Action

    /** Places a [kind] from the box with its top-left tile at ([tileX], [tileY]); no clock or stamina. */
    @Serializable
    data class PlaceFurniture(val kind: FurnitureKind, val tileX: Int, val tileY: Int, val flipped: Boolean = false) :
        Action

    /** Moves placed piece [index] ([Furnishings.placed]) to ([tileX], [tileY]), facing as [flipped]; no clock. */
    @Serializable
    data class MoveFurniture(val index: Int, val tileX: Int, val tileY: Int, val flipped: Boolean = false) : Action

    /**
     * Puts placed piece [index] back in the box; never the bed or the last chest, nor a chest whose slots storage
     * still needs (CTL-888). No clock.
     */
    @Serializable
    data class StoreFurniture(val index: Int) : Action

    /**
     * Takes a photo (CTL-950, D-1203) on [map] in [place], with [people] in the shot (the screen sends them), [frame],
     * [filter] and [stickers]; the engine adds the day, the clock and the festival. No clock or stamina. The outcome's
     * [Outcome.photoId] names the PNG.
     */
    @Serializable
    data class TakePhoto(
        val map: String,
        val place: String? = null,
        val people: List<String> = emptyList(),
        val frame: PhotoFrame = PhotoFrame.NONE,
        val filter: PhotoFilter = PhotoFilter.NONE,
        val stickers: Int = 0,
    ) : Action

    /** Deletes [photoId] from the album, unless it is in use (framed). No clock (CTL-950). */
    @Serializable
    data class DeletePhoto(val photoId: String) : Action

    /** Orders a [size] frame for [photoId] from the album (CTL-950, D-1204); in the furniture box next morning. */
    @Serializable
    data class FramePhoto(val photoId: String, val size: FrameSize) : Action

    /** Hangs the arrived frame [frameId] on the back wall at ([tileX], [tileY]), or moves it there. No clock. */
    @Serializable
    data class HangFrame(val frameId: String, val tileX: Int, val tileY: Int) : Action

    /** Takes the frame [frameId] off the wall into the furniture box. No clock. */
    @Serializable
    data class StoreFrame(val frameId: String) : Action

    /** Enters [photoId], taken at today's festival, in today's photo contest (CTL-951). Free, no clock. */
    @Serializable
    data class EnterPhoto(val photoId: String) : Action

    /** Sends [photoId] to this week's Village Daily (CTL-951), replacing the week's earlier one. Free, no clock. */
    @Serializable
    data class SendToDaily(val photoId: String) : Action

    /** Moves [amount] of [itemId] of [quality] from the bag into the house's chests (CTL-888, [storeItems]). */
    @Serializable
    data class StoreItems(val itemId: String, val quality: Quality, val amount: Long) : Action

    /** Moves [amount] of [itemId] of [quality] from the house's chests into the bag (CTL-888, [takeItems]). */
    @Serializable
    data class TakeItems(val itemId: String, val quality: Quality, val amount: Long) : Action

    /** Marks the [from] thread's notices up to today read (CTL-858, [Player.noticesReadUpTo]); no clock or stamina. */
    @Serializable
    data class ReadNotices(val from: NoticeFrom) : Action

    /** Talks to the villager [villagerId] (CTL-862): met, and the day's first talk gives points. No clock or stamina. */
    @Serializable
    data class Talk(val villagerId: String) : Action

    /**
     * Gives one [itemId] of [quality] from the bag to the villager [villagerId] (CTL-862), once a villager a day:
     * their reaction's friendship points ([Outcome.gift]). No clock or stamina.
     */
    @Serializable
    data class GiveGift(val villagerId: String, val itemId: String, val quality: Quality = Quality.NORMAL) : Action

    /** Takes the open request [requestId] off the board (CTL-865), up to [RequestTunables.maxTaken] at once. No clock. */
    @Serializable
    data class TakeRequest(val requestId: Int) : Action

    /** Puts the player's request [requestId] back on the board for anyone (CTL-865); no penalty. No clock. */
    @Serializable
    data class DropRequest(val requestId: Int) : Action

    /**
     * Hands over the goods of the player's request [requestId] (CTL-865): paid, friendship with the requester,
     * reputation and XP ([finishRequest]). No clock or stamina; the screen checks reach. A fix request (CTL-891) is
     * done at its fix spot: the screen sends the [spot] the player stands at; it takes time and stamina.
     */
    @Serializable
    data class FinishRequest(val requestId: Int, val spot: String? = null) : Action

    /**
     * Loads the player's haul [requestId] (CTL-1014, D-1503; [pickUpHaul]) at its from place: the screen sends the
     * [spot] the player stands at (a village `places` name, or [HAUL_QUARRY] at the quarry). The goods ride on the
     * vehicle the player is riding; 10 min, no stamina. [FinishRequest] at the haul's [Request.to] delivers them.
     */
    @Serializable
    data class PickUpHaul(val requestId: Int, val spot: String? = null) : Action

    /**
     * Enters today's festival contest (CTL-867, D-901, D-902; [enterContest]), once a contest: a judged one with one
     * [itemId] of [quality] from the bag (the judges keep it), a played one with the run's [score] (null: Auto).
     */
    @Serializable
    data class EnterContest(val itemId: String? = null, val quality: Quality = Quality.NORMAL, val score: Int? = null) :
        Action

    /**
     * Plays the heart event due with the villager [villagerId] (CTL-894, [playHeartEvent]): the screen played the
     * scene and sends the [replies] picked, one 0/1 a beat. Once a day; [RelationshipTunables.heartEventMinutes].
     */
    @Serializable
    data class PlayHeartEvent(val villagerId: String, val replies: List<Int>) : Action

    /** Buys Ramon's friendship bracelet at the forge (CTL-899, [buyBracelet]): [braceletPrice], an errand. */
    @Serializable
    data object BuyBracelet : Action

    /**
     * Makes a friendship bracelet at the forge (CTL-899, [makeBracelet]): Mining 2, one quartz and the thread's
     * [braceletThreadPrice]; [RelationshipTunables.braceletMinutes].
     */
    @Serializable
    data object MakeBracelet : Action

    /**
     * A date with the partner [villagerId] at [place] (CTL-899, [goOnDate]): the screen played the scene and sends
     * the [replies] picked, one 0/1 a beat. Once a day, 18:00 to 21:00; [RelationshipTunables.dateMinutes].
     */
    @Serializable
    data class GoOnDate(val villagerId: String, val place: DatePlace, val replies: List<Int>) : Action

    /** Buys Ramon's ready-made ring of [tier] at the forge (CTL-901, [buyRing]): [ringPrice], an errand. */
    @Serializable
    data class BuyRing(val tier: RingTier) : Action

    /**
     * Makes a simple ring at the forge (CTL-901, [makeRing]): Mining 5, a silver bar, an amethyst and
     * [ringMakePrice]; [RelationshipTunables.ringMakeMinutes].
     */
    @Serializable
    data object MakeRing : Action

    /**
     * Makes the wedding bands at the forge (CTL-901, [makeBands]): Mining 5, two silver bars and [bandsMakePrice];
     * [RelationshipTunables.ringMakeMinutes].
     */
    @Serializable
    data object MakeBands : Action

    /** Orders the wedding bands from Ramon (CTL-901, [orderBands]): [bandsOrderPrice] now, in the bag next morning. */
    @Serializable
    data object OrderBands : Action

    /**
     * Crafts one piece of jewelry [itemId] at the forge (CTL-969, [craftJewelry]): its [CraftSpec] goods, Mining level,
     * [craftPrice] and minutes; refused by [craftRefusal].
     */
    @Serializable
    data class CraftJewelry(val itemId: String) : Action

    /** Ends dating or an engagement (CTL-901, [breakUp]): nothing lost, no clock. */
    @Serializable
    data object BreakUp : Action

    /**
     * Sets or moves the wedding to [day] at [place] while engaged (CTL-902, [setWeddingDay]): at least
     * [RelationshipTunables.weddingLeadDays] days out, never a festival, the partner's birthday or a day taken, the
     * bands in the bag. No clock.
     */
    @Serializable
    data class SetWeddingDay(val day: GameDate, val place: WeddingPlace) : Action

    /**
     * Holds the wedding at [place] on its day (CTL-902, [holdWedding]): from [RelationshipTunables.weddingStartHour]
     * and before [RelationshipTunables.weddingEndHour]; [RelationshipTunables.weddingMinutes].
     */
    @Serializable
    data class HoldWedding(val place: WeddingPlace) : Action

    /**
     * Asks the moved-in spouse to do [chore] each morning ([everyDay]) or just once (CTL-905, [setChore]): at
     * [RelationshipTunables.choreTime], today when asked before then, else tomorrow. No clock. CTL-918: with [childId],
     * asks that teen instead ([setTeenChore]): half of what is left after the spouse's.
     */
    @Serializable
    data class SetChore(val chore: Chore, val everyDay: Boolean, val childId: String? = null) : Action

    /** The spouse leaves (CTL-905, [separate]): friendship kept, nothing lost, no clock. */
    @Serializable
    data object Separate : Action

    /** Buys [amount] pet treats at the cooperative's animals counter (CTL-907, [buyPetTreat]). */
    @Serializable
    data class BuyPetTreat(val amount: Long) : Action

    /**
     * Buys [amount] of the pantry good [itemId] (coconut milk, sugar) at the cooperative (CTL-924, [buyPantry]): an
     * errand in its hours, the catalog price after inflation, [MoneyFlow.PANTRY].
     */
    @Serializable
    data class BuyPantry(val itemId: String, val amount: Long) : Action

    /** Feeds and pets the pet with one [itemId] of [quality] from the bag (CTL-907, [carePet]): once a day. */
    @Serializable
    data class CarePet(val itemId: String, val quality: Quality = Quality.NORMAL) : Action

    /** Takes the stray offered in as the pet, named [name] (CTL-907, [adoptStray]). */
    @Serializable
    data class AdoptStray(val name: String) : Action

    /** Sends the stray offered away for good (CTL-907, [declineStray]). */
    @Serializable
    data object DeclineStray : Action

    /** Takes the pet home from Grandma Pilar with a pet treat (CTL-907, [bringPetHome]). */
    @Serializable
    data object BringPetHome : Action

    /** Starts a family: a baby or an adoption on its way (CTL-915, [startFamily]). */
    @Serializable
    data class StartFamily(val kind: FamilyKind) : Action

    /** Renames the child [childId] to [name] before its first birthday at home (CTL-915, [renameChild]). */
    @Serializable
    data class RenameChild(val childId: String, val name: String) : Action

    /** Teaches the child [childId] [skill] (CTL-918, [teach]): once a day a child, 15 min, no stamina. */
    @Serializable
    data class Teach(val childId: String, val skill: Skill) : Action

    /**
     * Chooses the young adult [childId]'s [future] (CTL-971, [chooseFuture]): help at home or a life of their own (moving
     * out tonight). Once; no clock, stamina or money.
     */
    @Serializable
    data class ChooseFuture(val childId: String, val future: Future) : Action

    /**
     * Retires and plays on as the young adult [childId] (CTL-973, [retire]): same player id, everything owned kept,
     * skills inherited in part, friendships and reputation halved, the parents become [Player.elders]. No clock.
     */
    @Serializable
    data class Retire(val childId: String) : Action

    /** Buys [amount] of the material [itemId] (lumber, spare parts) at the Hardware Store (CTL-1017, [buyMaterial]). */
    @Serializable
    data class BuyMaterial(val itemId: String, val amount: Long) : Action

    /** Enrols on the Trades course at the Village Hall, paying its fee now (CTL-1017, [enrolCourse]). */
    @Serializable
    data object EnrolCourse : Action

    /** Attends today's Trades class at the Village Hall, 18:00 to 18:30 (CTL-1017, [attendClass]). */
    @Serializable
    data object AttendClass : Action

    /** Builds one [kind] at the placed workbench into the furniture box (CTL-1017, [buildFurniture]). */
    @Serializable
    data class BuildFurniture(val kind: FurnitureKind) : Action

    /** Sells one [kind] from the furniture box to the Hardware Store (CTL-1017, [sellFurniture]). */
    @Serializable
    data class SellFurniture(val kind: FurnitureKind) : Action
}

/** Why [reduce] refused an action. The state is unchanged when one is returned. */
@Serializable
sealed interface Rejection {
    /** The action needs [needed] stamina and the player has [available]. */
    @Serializable
    data class NotEnoughStamina(val needed: Int, val available: Int) : Rejection

    /** The action would end after 02:00. */
    @Serializable
    data class TooLate(val wouldEndAt: Int) : Rejection

    /** The player passed out and has to play [Action.ChooseWake] first. */
    @Serializable
    data object WakeChoicePending : Rejection

    /** [Action.ChooseWake] when the player didn't pass out. */
    @Serializable
    data object NoWakeChoicePending : Rejection

    /** A walk of zero or negative minutes. */
    @Serializable
    data object InvalidMinutes : Rejection

    /** The action costs [needed] pesos and the player has [available]. */
    @Serializable
    data class NotEnoughCash(val needed: Long, val available: Long) : Rejection

    /** The player has no plot with this index. */
    @Serializable
    data class NoSuchPlot(val plot: Int) : Rejection

    /** Planting needs an empty plot. */
    @Serializable
    data class PlotNotEmpty(val plot: Int) : Rejection

    /** [itemId] isn't a crop in the catalog. */
    @Serializable
    data class NotACrop(val itemId: String) : Rejection

    /** Only a growing crop can be watered. */
    @Serializable
    data class NothingToWater(val plot: Int) : Rejection

    /** The crop was already watered today. */
    @Serializable
    data class AlreadyWatered(val plot: Int) : Rejection

    /** The plot has nothing ready to harvest. */
    @Serializable
    data class NotReady(val plot: Int) : Rejection

    /** The player already leases [cap] plots, the most the village allows. */
    @Serializable
    data class PlotCapReached(val cap: Int) : Rejection

    /** The player already owns [upgrade]; each is bought once. */
    @Serializable
    data class AlreadyOwned(val upgrade: Upgrade) : Rejection

    /** House upgrade 2 needs house upgrade 1 first (CTL-828). */
    @Serializable
    data object NeedsHouseUpgrade1 : Rejection

    /** [tool] is in full condition: there is nothing to repair. */
    @Serializable
    data class NothingToRepair(val tool: Tool) : Rejection

    /** The Hardware Store is closed (it takes visits from 08:00 that end by 18:00). */
    @Serializable
    data object HardwareStoreClosed : Rejection

    /** The player already owns a vehicle of this [kind] (CTL-1001, CTL-1002: one of each kind a player). */
    @Serializable
    data class AlreadyOwnsVehicle(val kind: VehicleKind) : Rejection

    /** The Hardware Store doesn't sell this [kind] of vehicle yet: no row in [VehicleTunables.table] (CTL-1002). */
    @Serializable
    data class NotSold(val kind: VehicleKind) : Rejection

    /** The player has no vehicle of the kind needed (CTL-1001). */
    @Serializable
    data object NoVehicle : Rejection

    /** The vehicle is in full condition: nothing to repair (CTL-1001). */
    @Serializable
    data object NotWorn : Rejection

    /** Riding a [kind] of vehicle needs a driver's license (CTL-1004); buying one doesn't. */
    @Serializable
    data class NeedsLicense(val kind: VehicleKind) : Rejection

    /** The player leases a [kind] of vehicle already (CTL-1004): end the lease first. */
    @Serializable
    data class Leasing(val kind: VehicleKind) : Rejection

    /** A leased vehicle is its owner's to repair (CTL-1004). */
    @Serializable
    data object LeasedVehicle : Rejection

    /** The player leases nothing (CTL-1004). */
    @Serializable
    data object NotLeasing : Rejection

    /** The player's [kind] is leased out to another player (CTL-1013): the owner can't use it until it comes back. */
    @Serializable
    data class LeasedOut(val kind: VehicleKind) : Rejection

    /** The lease offer was taken or withdrawn, or the owner has no tricycle free to hand over (CTL-1013). */
    @Serializable
    data object OfferGone : Rejection

    /** The player owns [max] tricycles already (CTL-1013, [VehicleTunables.fleetMax]). */
    @Serializable
    data class FleetFull(val max: Int) : Rejection

    /** The player has a lease offer open already (CTL-1013): one at a time. */
    @Serializable
    data object LeaseOffered : Rejection

    /** The player has no open lease offer to withdraw (CTL-1013). */
    @Serializable
    data object NoLeaseOffer : Rejection

    /** A lease offer's boundary must lie in [min]..[max] pesos a night, after inflation (CTL-1013). */
    @Serializable
    data class BoundaryOutOfRange(val min: Long, val max: Long) : Rejection

    /** The player holds the tricycle franchise already (CTL-1008). */
    @Serializable
    data object AlreadyFranchised : Rejection

    /** The player has a driver already (CTL-1012): one a player. */
    @Serializable
    data object DriverHired : Rejection

    /** The player has no driver to let go (CTL-1012). */
    @Serializable
    data object NoDriver : Rejection

    /** No driver drives [kind] (CTL-1012): drivers are hired for the tricycle and the jeepney. */
    @Serializable
    data class NoDriverFor(val kind: VehicleKind) : Rejection

    /** The [kind] is out all day with the player's hired driver (CTL-1012). */
    @Serializable
    data class WithDriver(val kind: VehicleKind) : Rejection

    /** The player holds the jeepney route franchise already (CTL-1011). */
    @Serializable
    data object AlreadyRouteFranchised : Rejection

    /** Driving the jeepney route needs the route franchise from the Village Hall (CTL-1011). */
    @Serializable
    data object NeedsRouteFranchise : Rejection

    /** The jeepney's trips are driven on the jeepney (CTL-1011). */
    @Serializable
    data object NotOnJeepney : Rejection

    /** No jeepney trip boards now (CTL-1011): the [next] trip's time today, or null after the day's last has left. */
    @Serializable
    data class NoTripNow(val next: Clock?) : Rejection

    /** The jeepney trip leaving at [hour] was driven today already (CTL-1011): one jeepney a trip. */
    @Serializable
    data class TripDone(val hour: Int) : Rejection

    /** The jeepney stays home on a typhoon's or a super typhoon's day (CTL-1011). */
    @Serializable
    data object StormDay : Rejection

    /** Carrying passengers needs the tricycle franchise from the Village Hall (CTL-1008). */
    @Serializable
    data object NeedsFranchise : Rejection

    /** The terminal line is for drivers on a tricycle (CTL-1008). */
    @Serializable
    data object NotOnTricycle : Rejection

    /** The player is in the terminal line already (CTL-1008). */
    @Serializable
    data object AlreadyInLine : Rejection

    /** The player isn't in the terminal line (CTL-1008). */
    @Serializable
    data object NotInLine : Rejection

    /** The passenger goes to a driver ahead in the line (CTL-1008). */
    @Serializable
    data object NotFirst : Rejection

    /** The passenger isn't waiting: not arrived yet, taken, or gone with Raf (CTL-1008). */
    @Serializable
    data object RideGone : Rejection

    /** The player's [kind] of vehicle has broken down (CTL-1005): repair it first. */
    @Serializable
    data class Broken(val kind: VehicleKind) : Rejection

    /** The mechanic comes out only for a broken-down vehicle (CTL-1005); the player's [kind] runs. */
    @Serializable
    data class NotBroken(val kind: VehicleKind) : Rejection

    /** The player already asked the players for a mechanic for this [kind] (CTL-1021): the request is on the board. */
    @Serializable
    data class MechanicAsked(val kind: VehicleKind) : Rejection

    /** No other human in the world holds the Trades certificate to fix it (CTL-1021). */
    @Serializable
    data object NoMechanic : Rejection

    /** The player posted request [requestId] themselves (CTL-1021): someone else takes it. */
    @Serializable
    data class OwnRequest(val requestId: Int) : Rejection

    /** No mechanic answers outside [opens] to [closes] (CTL-1005); the wait ends by [closes]. */
    @Serializable
    data class MechanicClosed(val opens: Clock, val closes: Clock) : Rejection

    /** A Town vehicle ordered from the City waits for tonight (CTL-1010): the [kind] ordered; one order at a time. */
    @Serializable
    data class VehicleOrdered(val kind: VehicleKind) : Rejection

    /** The player already holds a driver's license (CTL-1003), or the professional one for that test (CTL-1010). */
    @Serializable
    data object AlreadyLicensed : Rejection

    /** The player took the license test today already: again tomorrow (CTL-1003). */
    @Serializable
    data object TestedToday : Rejection

    /** The license test needs one answer in range for each of its [questions] (CTL-1003). */
    @Serializable
    data class InvalidAnswers(val questions: Int) : Rejection

    /** An early harvest needs a growing crop on [plot]. */
    @Serializable
    data class NotGrowing(val plot: Int) : Rejection

    /** An early harvest is only allowed while a typhoon or super typhoon is announced. */
    @Serializable
    data object NoTyphoonWarning : Rejection

    /** The crop on [plot] is only [grownPercent]% grown, short of what an early harvest needs. */
    @Serializable
    data class TooEarly(val plot: Int, val grownPercent: Int) : Rejection

    /**
     * The market is closed: wholesale trades stop at 10:00, and a super typhoon closes the stalls and the wholesale
     * market for the day.
     */
    @Serializable
    data object MarketClosed : Rejection

    /** The wholesale market doesn't trade [itemId]. */
    @Serializable
    data class NotTraded(val itemId: String) : Rejection

    /** A trade of zero or fewer units. */
    @Serializable
    data class InvalidQuantity(val quantity: Long) : Rejection

    /** The market holds only [available] units of [itemId]. */
    @Serializable
    data class NotEnoughStock(val itemId: String, val available: Long) : Rejection

    /** The player holds only [available] units of [itemId]. */
    @Serializable
    data class NotEnoughGoods(val itemId: String, val available: Long) : Rejection

    /**
     * A board fill asked for more units of [itemId] than the [keeping] that keep at least one more night at the
     * buyer (CTL-853); the rest spoil tonight where they are.
     */
    @Serializable
    data class NotEnoughFresh(val itemId: String, val keeping: Long) : Rejection

    /** The player has no stall lease. */
    @Serializable
    data object NoStall : Rejection

    /** The player already leases a stall; one each. */
    @Serializable
    data object HasStall : Rejection

    /** Tending the stall needs something on display. */
    @Serializable
    data object NothingOnStall : Rejection

    /** A haggler is still waiting for an answer ([Action.AnswerHaggle]). */
    @Serializable
    data object HagglePending : Rejection

    /** No haggler is waiting at the stall. */
    @Serializable
    data object NoHagglePending : Rejection

    /** No player with [playerId] is in the game. */
    @Serializable
    data class UnknownPlayer(val playerId: String) : Rejection

    /** The player is asleep until the night resolves (everyone else is still awake). */
    @Serializable
    data object Asleep : Rejection

    /** The player already holds a livestock permit. */
    @Serializable
    data object AlreadyHasPermit : Rejection

    /** Buying animals needs a livestock permit. */
    @Serializable
    data object NoLivestockPermit : Rejection

    /** The action needs level [needed] in [skill]. */
    @Serializable
    data class SkillTooLow(val skill: Skill, val needed: Int) : Rejection

    /** The coop or pen holds only [capacity] of this kind (0 without a lease). */
    @Serializable
    data class NoRoom(val kind: AnimalKind, val capacity: Int) : Rejection

    /** The player keeps no animals. */
    @Serializable
    data object NothingToFeed : Rejection

    /** Every animal was already fed today. */
    @Serializable
    data object AlreadyFed : Rejection

    /** Feeding needs [neededGrams] of feed and the stock plus the corn held has [availableGrams]. */
    @Serializable
    data class NotEnoughFeed(val neededGrams: Long, val availableGrams: Long) : Rejection

    /** The player has no animal with this id. */
    @Serializable
    data class NoSuchAnimal(val animalId: Int) : Rejection

    /** The animal isn't grown yet (an adult chicken, or a pig after 21 fed days). */
    @Serializable
    data class NotGrown(val animalId: Int) : Rejection

    /** The animal can't be sold live yet: it needs [fedDaysNeeded] more fed days. */
    @Serializable
    data class StillGrowing(val animalId: Int, val fedDaysNeeded: Int) : Rejection

    /** [job] shifts don't start at [at]. */
    @Serializable
    data class NotAStartTime(val job: Job, val at: Clock) : Rejection

    /** A deposit, withdrawal or loan of zero or fewer pesos. */
    @Serializable
    data class InvalidAmount(val amount: Long) : Rejection

    /** The cooperative is closed (it takes visits from 08:00 that end by 17:00). */
    @Serializable
    data object CooperativeClosed : Rejection

    /** The withdrawal is [needed] pesos and savings hold [available]. */
    @Serializable
    data class NotEnoughSavings(val needed: Long, val available: Long) : Rejection

    /** One loan at a time: [loan] is still being repaid. */
    @Serializable
    data class LoanOutstanding(val loan: Loan) : Rejection

    /** The player's crop insurance already covers this season (CTL-843). */
    @Serializable
    data object AlreadyInsured : Rejection

    /** Crop insurance is sold only on a season's first [buyByDay] days. */
    @Serializable
    data class TooLateToInsure(val buyByDay: Int) : Rejection

    /** No leased plots: there is no field to insure. */
    @Serializable
    data object NothingToInsure : Rejection

    /** This season has no crop insurance: no premium for it in [InsuranceTunables.premiumPerPlot] (no storm risk). */
    @Serializable
    data object NoStormRisk : Rejection

    /** The loan of [amount] is over the player's [limit] (halved by a low credit score). */
    @Serializable
    data class OverLoanLimit(val amount: Long, val limit: Long) : Rejection

    /** Unpaid rent has suspended the stall; paying the debt lifts it. */
    @Serializable
    data class StallSuspended(val debt: Long) : Rejection

    /** The player already shows [limit] units of [itemId] today, the most their stall may show of it. */
    @Serializable
    data class DisplayFull(val itemId: String, val limit: Long) : Rejection

    /** The player already worked [limit] side-job shifts today, the most a day allows. */
    @Serializable
    data class ShiftLimitReached(val limit: Int) : Rejection

    /** An animal disease keeps this player from selling [itemId] (stall, wholesale or live) today. */
    @Serializable
    data class SalesBlocked(val itemId: String) : Rejection

    /** A board order stays up 1 to [max] days. */
    @Serializable
    data class InvalidDays(val days: Int, val max: Int) : Rejection

    /** No open board order has this id (it filled, or came down). */
    @Serializable
    data class NoSuchOrder(val orderId: Int) : Rejection

    /** A player can't fill their own board order. */
    @Serializable
    data class OwnOrder(val orderId: Int) : Rejection

    /** Only the player who posted board order [orderId] can take it down. */
    @Serializable
    data class NotYourOrder(val orderId: Int) : Rejection

    /** A board order's [price] must lie in [min]..[max], half to twice the good's wholesale midpoint by default. */
    @Serializable
    data class PriceOutOfRange(val price: Long, val min: Long, val max: Long) : Rejection

    /** A contract's length (or its start, in days after signing) must lie in [min]..[max]. */
    @Serializable
    data class InvalidContractDays(val days: Int, val min: Int, val max: Int) : Rejection

    /** A contract can't be offered to oneself. */
    @Serializable
    data object ContractWithSelf : Rejection

    /** The player already has [max] contracts, offered or signed, on this side. */
    @Serializable
    data class TooManyContracts(val max: Int) : Rejection

    /** A part signed of an offer must be [min]..[max] a night (CTL-513): at least the smallest part, less than all. */
    @Serializable
    data class InvalidContractPart(val kgPerDay: Long, val min: Long, val max: Long) : Rejection

    /** No open offer (or, to cancel, no contract) has this id. */
    @Serializable
    data class NoSuchContract(val contractId: Int) : Rejection

    /** A player can't sign their own offer. */
    @Serializable
    data class OwnContract(val contractId: Int) : Rejection

    /** The offer was made to another player. */
    @Serializable
    data class NotOfferedToYou(val contractId: Int) : Rejection

    /** Only the two sides of contract [contractId] can cancel it. */
    @Serializable
    data class NotYourContract(val contractId: Int) : Rejection

    /** Contract [contractId] has reached its first delivery day: it can't be cancelled any more. */
    @Serializable
    data class ContractStarted(val contractId: Int) : Rejection

    /** [itemId] can't be eaten (by the player, or by the pet: CTL-907's pet treat, fish, chicken meat, pork). */
    @Serializable
    data class NotFood(val itemId: String) : Rejection

    /** Stamina is already at the player's maximum [max]: food restores only up to it. */
    @Serializable
    data class StaminaFull(val max: Int) : Rejection

    /** The eatery doesn't serve [itemId]. */
    @Serializable
    data class NotOnMenu(val itemId: String) : Rejection

    /** The eatery is closed (it takes orders from 06:00 that end by 21:00). */
    @Serializable
    data object EateryClosed : Rejection

    /** No food carts today (CTL-889): not a festival day, economy events off, or a typhoon landed. */
    @Serializable
    data object NoFestivalToday : Rejection

    /** The food carts sell from [opens] while a visit ends by [closes] (CTL-889). */
    @Serializable
    data class CartClosed(val opens: Clock, val closes: Clock) : Rejection

    /** The traveling jeweler sells from [opens] while a visit ends by [closes] (CTL-928): the food carts' hours. */
    @Serializable
    data class JewelerClosed(val opens: Clock, val closes: Clock) : Rejection

    /** No town project is running to give to (CTL-932). */
    @Serializable
    data object NoProject : Rejection

    /** The running town project has all it costs (CTL-932): the builders are on it. */
    @Serializable
    data object ProjectFullyFunded : Rejection

    /** [itemId] can't be given to a town project (CTL-932): stone and gravel only. */
    @Serializable
    data class NotDonatable(val itemId: String) : Rejection

    /** The festival stalls open from [opens] and a visit ends by [closes] (CTL-926): the food carts' hours. */
    @Serializable
    data class StallClosed(val opens: Clock, val closes: Clock) : Rejection

    /** There is no festival stall [slot] (CTL-926). */
    @Serializable
    data class NoSuchSlot(val slot: Int) : Rejection

    /** Festival stall [slot] is already rented today (CTL-926). */
    @Serializable
    data class SlotTaken(val slot: Int) : Rejection

    /** The player already rented a festival stall today (CTL-926): one a player a day. */
    @Serializable
    data object AlreadyRented : Rejection

    /** The player hasn't rented a festival stall today (CTL-926). */
    @Serializable
    data object NoFestivalStall : Rejection

    /** [itemId] can't be sold at a festival stall (CTL-926): goods never traded, and snacks. */
    @Serializable
    data class NotSellable(val itemId: String) : Rejection

    /** The first-season goals aren't all met, or the first season is over. */
    @Serializable
    data object GoalsNotMet : Rejection

    /** The first-season goals' gift was already taken. */
    @Serializable
    data object GiftClaimed : Rejection

    /** Today has no goal [index] (CTL-880). */
    @Serializable
    data class NoSuchDailyGoal(val index: Int) : Rejection

    /** Today's goal [index] is only [done] of [target] so far. */
    @Serializable
    data class DailyGoalNotDone(val index: Int, val done: Int, val target: Int) : Rejection

    /** Today's goal [index] was already paid. */
    @Serializable
    data class DailyGoalClaimed(val index: Int) : Rejection

    /** Fishing needs a rod. */
    @Serializable
    data object NoRod : Rejection

    /** Fishing needs a fishing license. */
    @Serializable
    data object NoFishingLicense : Rejection

    /** The river (and its traps) needs the small bangka. */
    @Serializable
    data object NoBangka : Rejection

    /** [spot] is closed: outside its hours, or (the coast) until the fishing pier is built. */
    @Serializable
    data class SpotClosed(val spot: FishingSpot) : Rejection

    /** Deep-sea casts need a trip out ([Action.DeepSeaTrip]) with time left for the cast. */
    @Serializable
    data object NotAtSea : Rejection

    /** The player is out on a deep-sea trip already. */
    @Serializable
    data object AlreadyAtSea : Rejection

    /** A timing score must lie in 0..100. */
    @Serializable
    data class InvalidTiming(val score: Int) : Rejection

    /** The player already owns [max] crab traps, the most allowed. */
    @Serializable
    data class TrapLimit(val max: Int) : Rejection

    /** All [owned] crab traps are set already today. */
    @Serializable
    data class NoTrapToSet(val owned: Int) : Rejection

    /** The crab traps hold nothing to collect. */
    @Serializable
    data object NothingInTraps : Rejection

    /** The quarry is closed until the quarry road is built. */
    @Serializable
    data object QuarryClosed : Rejection

    /** Going to the quarry needs the quarry pass. */
    @Serializable
    data object NoQuarryPass : Rejection

    /** The player holds the quarry pass already. */
    @Serializable
    data object AlreadyHasQuarryPass : Rejection

    /** The player owns the backpack already. */
    @Serializable
    data object AlreadyHasBackpack : Rejection

    /** The player is at the quarry already. */
    @Serializable
    data object AlreadyAtQuarry : Rejection

    /** That is done at the quarry. */
    @Serializable
    data object NotAtQuarry : Rejection

    /** All [max] of today's open-quarry nodes are mined. */
    @Serializable
    data class NoNodesLeft(val max: Int) : Rejection

    /** The player is down in the cave: that is done at the quarry. */
    @Serializable
    data object InCave : Rejection

    /** That is done in the cave. */
    @Serializable
    data object NotInCave : Rejection

    /** The cave is closed while a typhoon or super typhoon is over the village. */
    @Serializable
    data object CaveClosed : Rejection

    /** No elevator stop at [floor] reached yet (floor 1, or every fifth floor once reached). */
    @Serializable
    data class NoElevator(val floor: Int) : Rejection

    /** The ladder down hasn't shown up under a rock on this floor yet. */
    @Serializable
    data object NoLadder : Rejection

    /** [max] is the deepest floor open. */
    @Serializable
    data class DeepestFloor(val max: Int) : Rejection

    /** Every rock on this floor is broken. */
    @Serializable
    data object NoRocksLeft : Rejection

    /** A cave-in warning waits: only Step back, Shore up or Keep swinging. */
    @Serializable
    data object CaveInWarning : Rejection

    /** No cave-in warning to answer. */
    @Serializable
    data object NoCaveInWarning : Rejection

    /** Injured in a cave-in: no mining until the next morning or the healer. */
    @Serializable
    data object Injured : Rejection

    /** The player isn't injured. */
    @Serializable
    data object NotInjured : Rejection

    /** The player has no cold to treat (CTL-956). */
    @Serializable
    data object NotSick : Rejection

    /** The kitchen isn't scorched: nothing to repair (CTL-965). */
    @Serializable
    data object NotScorched : Rejection

    /** [Action.Cook] while the kitchen is scorched by a fire (CTL-965): repair it first. */
    @Serializable
    data object KitchenScorched : Rejection

    /** The running project was skimmed already (CTL-958): once a project. */
    @Serializable
    data object AlreadySkimmed : Rejection

    /** The world plays politics Clean, or AI only for players (CTL-958): no skims. */
    @Serializable
    data object PoliticsClean : Rejection

    /** The Village Fund holds nothing to skim (CTL-958). */
    @Serializable
    data object FundEmpty : Rejection

    /** The photo isn't proof of the skim (CTL-958): missing, not at the Village Hall, or taken before the skim. */
    @Serializable
    data class NotProof(val photoId: String?) : Rejection

    /** The quarry storage is empty. */
    @Serializable
    data object StorageEmpty : Rejection

    /** Nothing more fits in this trip's carry. */
    @Serializable
    data object CarryFull : Rejection

    /** The junkshop is closed. */
    @Serializable
    data object JunkshopClosed : Rejection

    /** The blacksmith is closed. */
    @Serializable
    data object BlacksmithClosed : Rejection

    /** The Village Fund holds [available] pesos and the sale is [needed]. */
    @Serializable
    data class FundCantPay(val needed: Long, val available: Long) : Rejection

    /** One [itemId] is enough: the player holds one already. */
    @Serializable
    data class AlreadyHeld(val itemId: String) : Rejection

    /** The cave danger can't change while a player is down in the cave. */
    @Serializable
    data object DangerLocked : Rejection

    /** That is a world setting: only a human player sets it, never an AI neighbor. */
    @Serializable
    data object HumansOnly : Rejection

    /** The host banned this device (CTL-978): it can't join this world. */
    @Serializable
    data object Banned : Rejection

    /** The world holds [max] humans already (CTL-978, [GameState.maxPlayers]). */
    @Serializable
    data class WorldFull(val max: Int) : Rejection

    /** This device has a player in the world already (CTL-978): it plays them. */
    @Serializable
    data object AlreadyJoined : Rejection

    /** Only the host's player bans and unbans (CTL-978, [GameState.hostDeviceId]). */
    @Serializable
    data object NotHost : Rejection

    /** The host's own device can't be banned (CTL-978). */
    @Serializable
    data object CantBanHost : Rejection

    /** That device is banned already (CTL-978). */
    @Serializable
    data object AlreadyBanned : Rejection

    /** That device isn't banned (CTL-978). */
    @Serializable
    data object NotBanned : Rejection

    /** No player in the world plays from [deviceId] (CTL-979, [GameState.playerFor]). */
    @Serializable
    data class NoSuchDevice(val deviceId: String) : Rejection

    /**
     * The host's, never the engine's (CTL-982): a device sent a world action only the server sends ([Action.SetHost],
     * [Action.TimeUp]) or one about another device ([Action.JoinWorld], [Action.SetAway]).
     */
    @Serializable
    data object NotYours : Rejection

    /** [kind] isn't sold (the bed comes with the house). */
    @Serializable
    data class NotForSale(val kind: FurnitureKind) : Rejection

    /** No [kind] in the furniture box to place. */
    @Serializable
    data class NotInBox(val kind: FurnitureKind) : Rejection

    /** No placed piece at [index]. */
    @Serializable
    data class NoSuchPiece(val index: Int) : Rejection

    /** A framed photo hangs only on the back wall, and a floor piece never does (CTL-950). */
    @Serializable
    data object WallOnly : Rejection

    /** The album holds [PhotoTunables.albumMax] photos already (CTL-950). */
    @Serializable
    data object AlbumFull : Rejection

    /** The photo's fields aren't allowed: [problem] says which (CTL-950). */
    @Serializable
    data class InvalidPhoto(val problem: PhotoProblem) : Rejection

    /** No photo [photoId] in the album (CTL-950). */
    @Serializable
    data class NoSuchPhoto(val photoId: String) : Rejection

    /**
     * Photo [photoId] is framed, entered in today's photo contest, sent to or printed in this week's Daily, or hangs
     * at the Village Hall, so it stays in the album (CTL-950, CTL-951).
     */
    @Serializable
    data class PhotoInUse(val photoId: String) : Rejection

    /** Photo [photoId] wasn't taken at today's festival, so it can't enter the photo contest (CTL-951). */
    @Serializable
    data class NotTodaysFestival(val photoId: String) : Rejection

    /** The Village Daily takes reader photos Monday to Friday only (CTL-951). */
    @Serializable
    data object DailyClosed : Rejection

    /** Photo [photoId] already has a [size] frame, made or on order (CTL-950). */
    @Serializable
    data class FramedAlready(val photoId: String, val size: FrameSize) : Rejection

    /** No arrived frame [frameId] (CTL-950): on order frames come the next morning. */
    @Serializable
    data class NoSuchFrame(val frameId: String) : Rejection

    /** A piece stands only on the floor: not on a wall, the wall face, the door tile or outside the room. */
    @Serializable
    data object NotOnFloor : Rejection

    /** Another piece's footprint is there. */
    @Serializable
    data object SpotTaken : Rejection

    /** The tile in front of the door must stay free. */
    @Serializable
    data object KeepDoorPath : Rejection

    /** A walkable path from the door to the bed must stay. */
    @Serializable
    data object KeepBedPath : Rejection

    /**
     * A walkable path from the door to every piece in use (a chest, the kitchen counter; CTL-871) must stay: [kind] is
     * the first piece it would cut off.
     */
    @Serializable
    data class KeepUsePath(val kind: FurnitureKind) : Rejection

    /** The bed can't be stored: there is always one in the house. */
    @Serializable
    data object NeedYourBed : Rejection

    /** The last chest can't be stored: there is always one in the house. */
    @Serializable
    data object NeedYourChest : Rejection

    /** Storage needs a chest placed in the house (CTL-888). */
    @Serializable
    data object NoChest : Rejection

    /** Every one of the chests' [slots] slots holds something else: a new item or quality doesn't fit. */
    @Serializable
    data class StorageFull(val slots: Int) : Rejection

    /** The chests hold fewer than the units asked of [itemId] of [quality]. */
    @Serializable
    data class NotInStorage(val itemId: String, val quality: Quality) : Rejection

    /** [itemId] can't go in a chest: tools. */
    @Serializable
    data class CantStore(val itemId: String) : Rejection

    /** The chest can't go in the box: the other chests' slots can't hold what storage keeps (CTL-888). */
    @Serializable
    data object StorageInUse : Rejection

    /**
     * The villager [villagerId] doesn't stand in the world (not present yet, or no such villager); for a fix request
     * (CTL-891) [villagerId] is the fix spot the player has to be at.
     */
    @Serializable
    data class NotHere(val villagerId: String) : Rejection

    /** [villagerId] already had a gift from this player today. */
    @Serializable
    data class AlreadyGifted(val villagerId: String) : Rejection

    /** [itemId] can't be a gift: tools, bait and gear. */
    @Serializable
    data class CantGive(val itemId: String) : Rejection

    /** The bag holds no [itemId] of [quality]. */
    @Serializable
    data class NotInBag(val itemId: String, val quality: Quality) : Rejection

    /** No request [requestId] is on the board (finished, or past its due day). */
    @Serializable
    data class RequestGone(val requestId: Int) : Rejection

    /** Request [requestId] is taken already. */
    @Serializable
    data class AlreadyTaken(val requestId: Int) : Rejection

    /** The player holds [max] requests already, the most at once. */
    @Serializable
    data class TooManyRequests(val max: Int) : Rejection

    /** Request [requestId] isn't this player's: take it first. */
    @Serializable
    data class NotYourRequest(val requestId: Int) : Rejection

    /** The request needs [needed] of [itemId] and the bag holds [held]. */
    @Serializable
    data class NeedItems(val itemId: String, val needed: Long, val held: Long) : Rejection

    /** A haul (CTL-1014) needs [needed] kg of cargo and the vehicle ridden holds [have] kg. */
    @Serializable
    data class CargoTooSmall(val needed: Long, val have: Int) : Rejection

    /** A haul (CTL-1014) is loaded and delivered riding a vehicle. */
    @Serializable
    data object NotRiding : Rejection

    /** Request [requestId] isn't a haul (CTL-1014): nothing to load. */
    @Serializable
    data class NotAHaul(val requestId: Int) : Rejection

    /** The haul [requestId] is loaded already (CTL-1014): deliver it; it can't be loaded again or dropped. */
    @Serializable
    data class HaulLoaded(val requestId: Int) : Rejection

    /** The haul [requestId] isn't loaded yet (CTL-1014): pick it up at its from place first. */
    @Serializable
    data class HaulNotLoaded(val requestId: Int) : Rejection

    /** No festival contest today (CTL-867). */
    @Serializable
    data object NoContestToday : Rejection

    /** Today's contest takes entries from [opens] until [closes] only. */
    @Serializable
    data class ContestClosed(val opens: Clock, val closes: Clock) : Rejection

    /** A typhoon landed today: the contest is cancelled. */
    @Serializable
    data object ContestCancelled : Rejection

    /** The player entered today's contest already. */
    @Serializable
    data object AlreadyEntered : Rejection

    /** [itemId] isn't one of today's judged contest's goods (empty: no item given). */
    @Serializable
    data class NotAnEntry(val itemId: String) : Rejection

    /** A played contest or a cooking batch (CTL-886) needs [needed] stamina and the player has [available]. */
    @Serializable
    data class TooTired(val needed: Int, val available: Int) : Rejection

    /** [Action.Cook] needs a kitchen counter placed in the player's house (one in the box doesn't do). */
    @Serializable
    data object NoKitchen : Rejection

    /** There is no recipe [recipe] ([CookingTunables.recipes]). */
    @Serializable
    data class UnknownRecipe(val recipe: String) : Rejection

    /** The recipe needs Cooking [level]. */
    @Serializable
    data class RecipeLocked(val level: Int) : Rejection

    /** The bag lacks the ingredients for the batches of [recipe] asked for. */
    @Serializable
    data class MissingIngredients(val recipe: String) : Rejection

    /** No heart event is due with [villagerId] (CTL-894, [heartEventDue]). */
    @Serializable
    data class NoHeartEventDue(val villagerId: String) : Rejection

    /** The player had a heart event today already: one a day (CTL-894). */
    @Serializable
    data object HeartEventToday : Rejection

    /** The replies aren't one 0 or 1 for each of the event's [beats] (CTL-894). */
    @Serializable
    data class InvalidReplies(val beats: Int) : Rejection

    /**
     * A kind no to an ask (CTL-899): the player dates [playerDates] already, or (null) [villagerId] dates another
     * player. The jewelry stays in the bag and no gift is used today.
     */
    @Serializable
    data class DatingSomeoneElse(val villagerId: String, val playerDates: String?) : Rejection

    /** The player doesn't date [villagerId] (CTL-899). */
    @Serializable
    data class NotDating(val villagerId: String) : Rejection

    /** [villagerId] keeps their post until [until] (CTL-899): no date before then. */
    @Serializable
    data class NotFree(val villagerId: String, val until: Clock) : Rejection

    /** Dates start from [starts] (CTL-899, [RelationshipTunables.dateStartHour]). */
    @Serializable
    data class TooEarlyForDate(val starts: Clock) : Rejection

    /** Dates start before [ends] (CTL-899, [RelationshipTunables.dateEndHour]). */
    @Serializable
    data class TooLateForDate(val ends: Clock) : Rejection

    /** The player went on a date today already: one a day (CTL-899). */
    @Serializable
    data object DateToday : Rejection

    /** The wedding bands are ordered already and not ready yet (CTL-901): one order at a time. */
    @Serializable
    data object BandsOrdered : Rejection

    /** The player dates nobody (CTL-901): nothing to break up. */
    @Serializable
    data object NoPartner : Rejection

    /** The player isn't engaged (CTL-902): no wedding to set or hold. */
    @Serializable
    data object NotEngaged : Rejection

    /** The wedding is set at least [RelationshipTunables.weddingLeadDays] days out: [earliest] or later (CTL-902). */
    @Serializable
    data class TooSoon(val earliest: GameDate) : Rejection

    /** [festival] falls on that day (CTL-902): no wedding on a festival day. */
    @Serializable
    data class FestivalDay(val festival: String) : Rejection

    /** That day is [villagerId]'s birthday (CTL-902): no wedding then. */
    @Serializable
    data class BirthdayDay(val villagerId: String) : Rejection

    /** Another player's wedding is set for [day] (CTL-902): one a world a day. */
    @Serializable
    data class DayTaken(val day: GameDate) : Rejection

    /** The wedding bands aren't in the bag (CTL-902): needed to set the day and to hold the wedding. */
    @Serializable
    data object NeedBands : Rejection

    /** The wedding isn't today (CTL-902): it is set for [day], or not set (null). */
    @Serializable
    data class NotWeddingDay(val day: GameDate?) : Rejection

    /** Weddings start from [starts] (CTL-902, [RelationshipTunables.weddingStartHour]). */
    @Serializable
    data class TooEarlyForWedding(val starts: Clock) : Rejection

    /** Weddings start before [ends] (CTL-902, [RelationshipTunables.weddingEndHour]). */
    @Serializable
    data class TooLateForWedding(val ends: Clock) : Rejection

    /** The player isn't married (CTL-905): no chore to ask, nobody to separate from. */
    @Serializable
    data object NotMarried : Rejection

    /** [villagerId] hasn't moved in yet (CTL-905): they do chores from the morning after the wedding. */
    @Serializable
    data class NotMovedIn(val villagerId: String) : Rejection

    /** No plot is planted (CTL-905): nothing for the spouse to water. */
    @Serializable
    data object NoCropsToWater : Rejection

    /** The player keeps no animals (CTL-905): nothing for the spouse to feed. */
    @Serializable
    data object NoAnimals : Rejection

    /** The player has no pet (CTL-907). */
    @Serializable
    data object NoPet : Rejection

    /** [name] stays with Grandma Pilar (CTL-907): bring it home first ([Action.BringPetHome]). */
    @Serializable
    data class PetAway(val name: String) : Rejection

    /** [name] is home, not with Grandma Pilar (CTL-907): nothing to bring home. */
    @Serializable
    data class PetNotAway(val name: String) : Rejection

    /** [name] was cared for today already (CTL-907): once a day. */
    @Serializable
    data class CaredToday(val name: String) : Rejection

    /** No stray is waiting (CTL-907). */
    @Serializable
    data object NoStray : Rejection

    /** The pet's name can't be used (CTL-907): core:common's [problem]. */
    @Serializable
    data class BadPetName(val problem: NameProblem) : Rejection

    /** A child is already on the way (CTL-915). */
    @Serializable
    data object AlreadyExpecting : Rejection

    /** The house holds [FamilyTunables.maxChildren] children already (CTL-915). */
    @Serializable
    data object FamilyFull : Rejection

    /** One child more than the house level allows (CTL-915): children must stay under house level + 1. */
    @Serializable
    data object NeedBiggerHouse : Rejection

    /** The player has no child [childId] (CTL-915). */
    @Serializable
    data class NoSuchChild(val childId: String) : Rejection

    /** A name can't be used (CTL-915): core:common's [problem]. */
    @Serializable
    data class InvalidName(val problem: NameProblem) : Rejection

    /** [childId] has had their first birthday at home: the name stays (CTL-915). */
    @Serializable
    data class TooOldToRename(val childId: String) : Rejection

    /** [childId] is a baby (CTL-915): no gifts yet. */
    @Serializable
    data class TooYoung(val childId: String) : Rejection

    /** [childId] is at school until [until] (CTL-918): no talk, gift or teaching then. */
    @Serializable
    data class AtSchool(val childId: String, val until: Clock) : Rejection

    /** [childId] was taught today already (CTL-918): once a day. */
    @Serializable
    data class TaughtToday(val childId: String) : Rejection

    /** The player hasn't started [skill] (CTL-918): nothing to teach in it. */
    @Serializable
    data class NothingToTeach(val skill: Skill) : Rejection

    /** [childId] isn't of school age (CTL-918): only a CHILD or a TEEN is taught. */
    @Serializable
    data class NotSchoolAge(val childId: String) : Rejection

    /** [childId] isn't a teen (CTL-918): only a TEEN takes a chore (CTL-971: or a young adult helping at home). */
    @Serializable
    data class NotATeen(val childId: String) : Rejection

    /** [childId] isn't a young adult yet (CTL-971): only a YOUNG_ADULT chooses a future. */
    @Serializable
    data class NotYoungAdult(val childId: String) : Rejection

    /** [childId]'s future is chosen already (CTL-971): once. */
    @Serializable
    data class AlreadyChosen(val childId: String) : Rejection

    /** [childId] has moved out to a life of their own (CTL-971): no talks, gifts, teaching or chores at home. */
    @Serializable
    data class MovedOut(val childId: String) : Rejection

    /** The player holds an office or the Treasurer's seat (CTL-973): finish the term before retiring. */
    @Serializable
    data object InOffice : Rejection

    /** The chief desk is open from [opens] up to [closes] (CTL-936). */
    @Serializable
    data class HallClosed(val opens: Clock, val closes: Clock) : Rejection

    /** A player runs after [needed] days in the village; they have lived [days] (CTL-936). */
    @Serializable
    data class TooNew(val needed: Int, val days: Int) : Rejection

    /** Filing for this term's election closed after [closedOn] (CTL-936). */
    @Serializable
    data class FilingClosed(val closedOn: GameDate) : Rejection

    /** The player filed already this term (CTL-936): one seat a year. */
    @Serializable
    data object AlreadyFiled : Rejection

    /** The player hasn't filed this term (CTL-936): nothing to withdraw. */
    @Serializable
    data object NotFiled : Rejection

    /** [project] can't be promised: it is built already, or not a project of the list (CTL-936). */
    @Serializable
    data class NotAProject(val project: TownProject) : Rejection

    /** Voting is on [day], the term's last, and only when a player filed (CTL-936). */
    @Serializable
    data class NotVotingDay(val day: GameDate) : Rejection

    /** The polls are open from [opens] up to [closes] (CTL-936). */
    @Serializable
    data class PollsClosed(val opens: Clock, val closes: Clock) : Rejection

    /** The player voted already this election (CTL-936) or on this proposal (CTL-938). */
    @Serializable
    data object AlreadyVoted : Rejection

    /** Only the player Chief proposes changes to the council (CTL-938). */
    @Serializable
    data object NotChief : Rejection

    /** A proposal is open already (CTL-938): one at a time. */
    @Serializable
    data object ProposalOpen : Rejection

    /**
     * [percent] isn't a rate for [rate] (CTL-938): it is outside [min]..[max], not a multiple of [step] from 100, or the
     * rate is at [percent] already.
     */
    @Serializable
    data class OutOfRange(val rate: Rate, val percent: Int, val min: Int, val max: Int, val step: Int) : Rejection

    /** Only a player councilor votes on a proposal (CTL-938). */
    @Serializable
    data object NotCouncilor : Rejection

    /** No open proposal has the id [id] (CTL-938). */
    @Serializable
    data class NoSuchProposal(val id: Int) : Rejection

    /**
     * [pesos] isn't a fiesta budget (CTL-947): outside 0..[max], not a multiple of [step], or the budget is [pesos]
     * already.
     */
    @Serializable
    data class BudgetOutOfRange(val pesos: Long, val max: Long, val step: Long) : Rejection

    /** [holder] is the Treasurer already (CTL-947). */
    @Serializable
    data class SameTreasurer(val holder: Holder) : Rejection

    /**
     * [holder] can't be Treasurer (CTL-947): not a present villager, nor a player in the village with at least
     * [minReputation] reputation.
     */
    @Serializable
    data class NotEligible(val holder: Holder, val minReputation: Int) : Rejection

    /** The Chief can't ask for their own recall or vote on it (CTL-947). */
    @Serializable
    data object IsChief : Rejection

    /** Only a player Chief can be recalled (CTL-947): the Chief is a villager. */
    @Serializable
    data object NoPlayerChief : Rejection

    /** A post needs [needed] reputation; the player has [have] (CTL-967). */
    @Serializable
    data class ReputationTooLow(val needed: Int, val have: Int) : Rejection

    /** The player holds [post] already (CTL-967): one post a player. */
    @Serializable
    data class HasPost(val post: Post) : Rejection

    /** The player holds no post (CTL-967): nothing to leave. */
    @Serializable
    data object NoPost : Rejection

    /** [post]'s shift is only for a player holding it (CTL-967). */
    @Serializable
    data class NotYourPost(val post: Post) : Rejection

    /** [project]'s building is closed for want of upkeep (CTL-1030): its work pauses until the Fund pays it back. */
    @Serializable
    data class BuildingClosed(val project: TownProject) : Rejection

    /** This town job opens at [level] (CTL-995, [Job.townLevel]); the settlement isn't there yet. */
    @Serializable
    data class JobNotOpen(val level: TownLevel) : Rejection

    /** The regional fair takes entries only from Town level (CTL-998); a Town vehicle and its license too (CTL-1010). */
    @Serializable
    data object NotTown : Rejection

    /**
     * The council capped franchises (CTL-1025, [GameState.franchiseCap]): [cap] franchises are held in the village
     * already, so none is sold.
     */
    @Serializable
    data class FranchisesCapped(val cap: Int) : Rejection

    /** Growing pains' changes go to the council only in a City with growing pains on (CTL-1025). */
    @Serializable
    data object NoGrowingPains : Rejection

    /** The franchise cap is already [on] (CTL-1025): the proposal would change nothing. */
    @Serializable
    data class CapUnchanged(val on: Boolean) : Rejection

    /** The quarry quota is already [on] (CTL-1026): the proposal would change nothing. */
    @Serializable
    data class QuotaUnchanged(val on: Boolean) : Rejection

    /** The council's quarry quota (CTL-1026): [kg] mined today already, so no more mining until tomorrow. */
    @Serializable
    data class QuotaReached(val kg: Int) : Rejection

    /** The clean-up drive runs only while the river is polluted (CTL-1026). */
    @Serializable
    data object NotPolluted : Rejection

    /** The player joined the clean-up drive today already (CTL-1026): once a player a day. */
    @Serializable
    data object CleanedToday : Rejection

    /** The clean-up drive meets from [opens] and ends by [closes] (CTL-1026). */
    @Serializable
    data class CleanUpClosed(val opens: Clock, val closes: Clock) : Rejection

    /** The regional fair takes entries on Cool 1..19 only (CTL-998). */
    @Serializable
    data object FairClosed : Rejection

    /** The animal is entered in this year's regional fair (CTL-1028): it can't be butchered or sold before the fair. */
    @Serializable
    data class AtTheFair(val animalId: Int) : Rejection

    /** The player asked for this recall already (CTL-947). */
    @Serializable
    data object AlreadyAsked : Rejection

    /** A recall is open already (CTL-947): vote on it instead. */
    @Serializable
    data object RecallOpen : Rejection

    /** No recall is open (CTL-947). */
    @Serializable
    data object NoRecall : Rejection

    /** The player is a reporter already (CTL-941). */
    @Serializable
    data object AlreadyReporter : Rejection

    /** Only a reporter does that (CTL-941). */
    @Serializable
    data object NotAReporter : Rejection

    /** No open lead has the id [id]: unknown, filed or expired (CTL-941). */
    @Serializable
    data class NoSuchLead(val id: String) : Rejection

    /** Lead [id]'s witness is [expected]; that isn't who the player talked to (CTL-941). */
    @Serializable
    data class WrongWitness(val id: String, val expected: String) : Rejection

    /** A ledger shows only a town project's lead (CTL-941). */
    @Serializable
    data class NotALedgerLead(val id: String) : Rejection

    /** [evidence] is noted on lead [id] already (CTL-941). */
    @Serializable
    data class AlreadyNoted(val id: String, val evidence: Evidence) : Rejection

    /** Good news needs [needed] pieces of evidence; the lead has [have] (CTL-941). Nothing is charged. */
    @Serializable
    data class NotEnoughEvidence(val needed: Int, val have: Int) : Rejection

    /** A story was filed today: one a day (CTL-941). */
    @Serializable
    data object StoryToday : Rejection

    /** [id] isn't on that race's ballot, or was chosen twice (CTL-936). */
    @Serializable
    data class NotACandidate(val id: String) : Rejection

    /** At most [max] council votes a ballot (CTL-936). */
    @Serializable
    data class TooManyVotes(val max: Int) : Rejection

    /** Not on the Trades course (CTL-1017). */
    @Serializable
    data object NotEnrolled : Rejection

    /** On the Trades course already (CTL-1017). */
    @Serializable
    data object AlreadyEnrolled : Rejection

    /** The Trades course is done: the player is certified (CTL-1017). */
    @Serializable
    data object AlreadyCertified : Rejection

    /** A Trades class was attended today: one a day (CTL-1017). */
    @Serializable
    data object ClassToday : Rejection

    /** No class lets players in now; the next starts at [next], today or [tomorrow] (CTL-1017). */
    @Serializable
    data class NoClassNow(val next: Clock, val tomorrow: Boolean) : Rejection

    /** No workbench placed in the house (one in the box doesn't count; CTL-1017). */
    @Serializable
    data object NoWorkbench : Rejection

    /** Only a Trades-certified player may do this (CTL-1017). */
    @Serializable
    data object NotCertified : Rejection

    /** The Hardware Store doesn't buy [kind] (the bed, a crib, a frame or the last chest; CTL-1017). */
    @Serializable
    data class CantSell(val kind: FurnitureKind) : Rejection
}

/**
 * What [reduce] returns: the next state, or the same state and the [rejection] that refused the action.
 * [playerId] names the player whose action was refused when [reduce] was given a [PlayerAction]; [gift] says
 * what a gift did, [heartEvent] what a heart event did, [date] what a date did.
 */
data class Outcome(
    val state: GameState,
    val rejection: Rejection? = null,
    val playerId: String? = null,
    /** What an accepted [Action.GiveGift] did (CTL-862); null for every other action. */
    val gift: GiftResult? = null,
    /** What an accepted [Action.PlayHeartEvent] did (CTL-894); null for every other action. */
    val heartEvent: HeartEventResult? = null,
    /** What an accepted [Action.GoOnDate] did (CTL-899); null for every other action. */
    val date: DateResult? = null,
    /** What an accepted [Action.HoldWedding] did (CTL-902); null for every other action. */
    val wedding: WeddingResult? = null,
    /** The book entries this accepted action found for the first time (CTL-944), for the first-find card. */
    val found: List<NewFind> = emptyList(),
    /** The collection sets this accepted action completed (CTL-944). */
    val setsCompleted: List<CollectionSet> = emptyList(),
    /** The id of the photo an accepted [Action.TakePhoto] took (CTL-950), for its PNG; null for every other action. */
    val photoId: String? = null,
    /**
     * The away nights an accepted [Action.SetAway] back handed over (CTL-980, [Player.awayNights]), for "While you were
     * away"; empty for every other action.
     */
    val awayNights: List<PlayerNight> = emptyList(),
    /** What an accepted [Action.TakeLicenseTest] did (CTL-1003); null for every other action. */
    val licenseTest: LicenseTestResult? = null,
    /** What an accepted [Action.DriveJeepneyTrip] did (CTL-1011); null for every other action. */
    val jeepneyTrip: JeepneyTripResult? = null,
) {
    /** True when the action went through. */
    val accepted: Boolean get() = rejection == null
}

/** An [action] by the player with [playerId]: what [reduce] takes, so every player acts on their own clock. */
data class PlayerAction(val playerId: String, val action: Action)

/** The id of the player in a one-player game ([GameState.new], [GameState.newFarmer], ...). */
const val SOLO_PLAYER_ID = "p1"

/**
 * The engine's single entry point: the same function runs offline, on the server and in the bots. Each player
 * acts on their own clock and stamina; the date is shared and the night resolves once every player is asleep.
 */
fun reduce(state: GameState, action: PlayerAction): Outcome {
    val outcome = act(state, action.playerId, action.action)
    return if (outcome.rejection != null) outcome.copy(playerId = action.playerId) else outcome
}

/** The one-player shortcut: [action] by [SOLO_PLAYER_ID]. A refusal needs no player id, so it carries none. */
fun reduce(state: GameState, action: Action): Outcome = act(state, SOLO_PLAYER_ID, action)

private fun act(state: GameState, actor: String, action: Action): Outcome {
    // World actions (CTL-978) are the server's: no acting player, no day's goals, no activity counted.
    when (action) {
        is Action.JoinWorld -> return state.joinWorld(action)

        is Action.SetHost -> return Outcome(state.copy(hostDeviceId = action.deviceId, maxPlayers = action.maxPlayers))

        // The host's ban list works asleep or awake and costs no clock.
        is Action.Ban -> return state.ban(actor, action.deviceId).let {
            if (it.accepted) it else it.copy(state = state)
        }

        is Action.Unban -> return state.unban(actor, action.deviceId)

        is Action.SetAway -> return state.setAway(action.deviceId, action.away)

        is Action.TimeUp -> return state.timeUp(action.deviceId)

        else -> Unit
    }
    // Today's goals (CTL-880) are rolled before a human's first action of the day if the night didn't (day 1, old saves).
    val rolled = if (state.players.any { it.id == actor }) state.withDailyGoalsFor(actor) else state
    val outcome = actOn(rolled, actor, action)
    if (outcome.rejection != null) return outcome.copy(state = state)
    // Moving away, bed or getting off clears a place in the terminal line (CTL-1008).
    if (action == Action.Sleep) return outcome.copy(state = outcome.state.terminalKept(actor, action))
    // The player was active today (the size factor's ratchet counts recent humans); a night may already have run.
    val counted = if (outcome.state.date == state.date) outcome.state.countDaily(actor, action) else outcome.state
    val after = counted.updatePlayer(actor) { it.copy(lastActiveDay = state.date.day) }.terminalKept(actor, action)
    val (found, sets) = newFinds(
        state.players.firstOrNull { it.id == actor },
        after.players.firstOrNull {
            it.id ==
                actor
        },
    )
    return outcome.copy(state = after, found = found, setsCompleted = sets)
}

private fun actOn(state: GameState, actor: String, action: Action): Outcome {
    val player = state.players.firstOrNull { it.id == actor } ?: return state.reject(Rejection.UnknownPlayer(actor))
    if (player.bedtime != null && action !is Action.Pay) return state.reject(Rejection.Asleep)
    if (player.mustChooseWake && action !is Action.ChooseWake && action !is Action.Pay) {
        return state.reject(Rejection.WakeChoicePending)
    }
    // A cave-in warning holds the clock until it is answered (Design Review M12).
    if (player.mining.warning && !action.answersCaveIn()) return state.reject(Rejection.CaveInWarning)
    return when (action) {
        Action.Sleep -> Outcome(state.goToBed(actor, passedOut = false))

        is Action.Walk ->
            if (action.minutes <
                1
            ) {
                state.reject(Rejection.InvalidMinutes)
            } else {
                state.spend(Cost(action.minutes, 0), actor)
            }

        is Action.Wait ->
            if (action.minutes < 1) {
                state.reject(Rejection.InvalidMinutes)
            } else {
                state.spend(Cost(action.minutes, 0), actor, active = false)
            }

        is Action.Plant -> state.plant(actor, action.plot, action.cropId)

        is Action.Water -> state.water(actor, action.plot)

        is Action.Harvest -> state.harvest(actor, action.plot)

        is Action.EarlyHarvest -> state.earlyHarvest(actor, action.plot)

        Action.LeasePlot -> state.leasePlot(actor)

        is Action.BuyUpgrade -> state.buyUpgrade(actor, action.upgrade)

        is Action.RepairTool -> if (action.atWorkbench) {
            state.repairToolAtWorkbench(actor, action.tool)
        } else {
            state.repairTool(actor, action.tool)
        }

        is Action.BuyWholesale -> state.buyWholesale(actor, action.itemId, action.quantity)

        is Action.SellWholesale -> state.sellWholesale(actor, action.itemId, action.quantity)

        is Action.StockStall -> state.stockStall(actor, action.itemId, action.quantity, action.tier)

        Action.GiveUpStall -> state.giveUpStall(actor)

        Action.TakeStall -> state.takeStall(actor)

        is Action.TendStall -> state.tendStall(actor, action.minutes)

        is Action.AnswerHaggle -> state.answerHaggle(actor, action.answer)

        is Action.Eat -> state.eat(actor, action.itemId, action.quality)

        is Action.Cook -> state.cook(actor, action.recipe, action.batches)

        is Action.OrderMeal -> state.orderMeal(actor, action.itemId, action.eatHere)

        is Action.BuySnack -> state.buySnack(actor, action.itemId, action.amount)

        is Action.BuyFromJeweler -> state.buyFromJeweler(actor, action.itemId, action.amount)

        is Action.Donate -> state.donate(actor, action.pesos)

        is Action.DonateGoods -> state.donateGoods(actor, action.itemId, action.kg)

        is Action.FileForOffice -> state.fileForOffice(actor, action.seat, action.promise)

        Action.WithdrawCandidacy -> state.withdrawCandidacy(actor)

        is Action.CastVote -> state.castVote(actor, action.chief, action.council)

        is Action.ProposeChange -> state.proposeChange(actor, action.change)

        is Action.CouncilVote -> state.councilVote(actor, action.proposalId, action.yes)

        Action.AskRecall -> state.askRecall(actor)

        is Action.RecallVote -> state.recallVote(actor, action.keep)

        is Action.TakeReporterJob -> state.takeReporterJob(actor, action.villager)

        is Action.QuitReporterJob -> state.quitReporterJob(actor)

        is Action.NoteEvidence ->
            state.noteEvidence(actor, action.leadId, action.evidence, action.villager, action.photoId)

        is Action.FileStory -> state.fileStory(actor, action.leadId, action.bold, action.villager)

        is Action.RentFestivalStall -> state.rentFestivalStall(actor, action.slot)

        is Action.StockFestivalStall -> state.stockFestivalStall(actor, action.itemId, action.quantity, action.tier)

        is Action.UnstockFestivalStall -> state.unstockFestivalStall(actor, action.itemId)

        is Action.ChooseWake -> state.chooseWake(actor, action.choice)

        Action.BuyPermit -> state.buyPermit(actor)

        is Action.BuyAnimal -> state.buyAnimal(actor, action.kind)

        is Action.BuyFeed -> state.buyFeed(actor, action.kg)

        Action.FeedAnimals -> state.feedAnimals(actor)

        is Action.Butcher -> state.butcher(actor, action.animalId)

        is Action.SellAnimal -> state.sellAnimal(actor, action.animalId)

        is Action.WorkShift -> state.workShift(actor, action.job)

        is Action.Deposit -> state.deposit(actor, action.amount)

        is Action.Withdraw -> state.withdraw(actor, action.amount)

        is Action.TakeLoan -> state.takeLoan(actor, action.amount)

        Action.BuyCropInsurance -> state.buyCropInsurance(actor)

        is Action.PostOrder ->
            state.postOrder(actor, action.itemId, action.quantity, action.price, action.days, action.side)

        is Action.FillOrder -> state.fillOrder(actor, action.orderId, action.quantity)

        is Action.CancelOrder -> state.cancelOrder(actor, action.orderId)

        is Action.OfferContract -> state.offerContract(actor, action)

        is Action.AcceptContract -> state.acceptContract(actor, action.contractId, action.kgPerDay)

        is Action.CancelContract -> state.cancelContract(actor, action.contractId)

        Action.ClaimGoalGift -> state.claimGoalGift(actor)

        is Action.ClaimDailyGoal -> state.claimDailyGoal(actor, action.index)

        is Action.Cast -> state.cast(actor, action.spot, action.timing, action.bait)

        is Action.BuyBait -> state.buyBait(actor, action.count)

        Action.BuyTrap -> state.buyTrap(actor)

        Action.SetTrap -> state.setTrap(actor)

        Action.CollectTraps -> state.collectTraps(actor)

        Action.DeepSeaTrip -> state.deepSeaTrip(actor)

        Action.BuyQuarryPass -> state.buyQuarryPass(actor)

        Action.BuyBackpack -> state.buyBackpack(actor)

        is Action.GoToQuarry -> state.goToQuarry(actor, action.walk, action.by)

        is Action.BuyVehicle -> state.buyVehicle(actor, action.kind)

        is Action.RideVehicle -> state.rideVehicle(actor, action.kind)

        is Action.RepairVehicle -> state.repairVehicle(actor, action.kind).mechanicAskDown(actor, action.kind)

        is Action.CallMechanic -> state.callMechanic(actor, action.kind).mechanicAskDown(actor, action.kind)

        is Action.AskForMechanic -> state.askForMechanic(actor, action.kind)

        is Action.TakeLicenseTest -> state.takeLicenseTest(actor, action.answers, action.professional)

        Action.BuyFranchise -> state.buyFranchise(actor)

        is Action.JoinTerminal -> state.joinTerminal(actor, action.at)

        Action.LeaveTerminal -> state.leaveTerminal(actor)

        is Action.TakeRide -> state.takeRide(actor, action.id)

        is Action.PassRide -> state.passRide(actor, action.id)

        Action.BuyRouteFranchise -> state.buyRouteFranchise(actor)

        is Action.DriveJeepneyTrip -> state.driveJeepneyTrip(actor, action.at)

        is Action.HireDriver -> state.hireDriver(actor, action.kind)

        Action.FireDriver -> state.fireDriver(actor)

        is Action.LeaseTricycle -> state.leaseTricycle(actor, action.fromPlayer)

        is Action.OfferLease -> state.offerLease(actor, action.kind, action.pesosPerDay)

        Action.WithdrawLease -> state.withdrawLease(actor)

        Action.EndLease -> state.endLease(actor)

        is Action.LeaveQuarry -> state.leaveQuarry(actor, action.walk, action.by)

        Action.MineNode -> state.mineNode(actor)

        is Action.EnterCave -> state.enterCave(actor, action.floor)

        Action.MineRock -> state.mineRock(actor)

        Action.DescendLadder -> state.descendLadder(actor)

        Action.LeaveCave -> state.leaveCave(actor)

        Action.StepBack -> state.stepBack(actor)

        Action.ShoreUp -> state.shoreUp(actor)

        Action.KeepSwinging -> state.keepSwinging(actor)

        Action.CollectQuarryStorage -> state.collectQuarryStorage(actor)

        Action.DeliverQuarryStorage -> state.deliverQuarryStorage(actor)

        is Action.SellToHardware -> state.sellMined(actor, MinedShop.HARDWARE, action.itemId, action.quantity)

        is Action.SellToJunkshop -> state.sellMined(actor, MinedShop.JUNKSHOP, action.itemId, action.quantity)

        is Action.SellToFund -> state.sellToFund(actor, action.itemId, action.kg)

        is Action.Smelt -> state.smelt(actor, action.oreId, action.bars)

        is Action.BuyMiningGear -> state.buyMiningGear(actor, action.itemId, action.count)

        Action.TreatInjury -> state.treatInjury(actor)

        is Action.SetWorldDrama -> state.setWorldDrama(actor, action.politics, action.incidents)

        is Action.SetGrowthPace -> state.setGrowthPace(actor, action.pace)

        is Action.SetGrowingPains -> state.setGrowingPains(actor, action.on)

        is Action.JoinCleanUp -> state.joinCleanUp(actor, action.place)

        is Action.EnterRegionalFair -> state.enterRegionalFair(actor, action.category, action.itemId, action.quality)

        is Action.EnterRegionalFairAnimal -> state.enterRegionalFairAnimal(actor, action.animalId)

        Action.EnterRegionalFairStall -> state.enterRegionalFairStall(actor)

        Action.TreatSickness -> state.treatSickness(actor)

        Action.RepairKitchen -> state.repairKitchen(actor)

        is Action.ApplyForPost -> state.applyForPost(actor, action.post)

        Action.LeavePost -> state.leavePost(actor)

        Action.SkimProject -> state.skimProject(actor)

        is Action.SetCaveDanger -> state.setCaveDanger(actor, action.danger)

        // World actions never get here ([act] applies them first).
        is Action.JoinWorld -> state.joinWorld(action)

        is Action.SetHost -> Outcome(state.copy(hostDeviceId = action.deviceId, maxPlayers = action.maxPlayers))

        is Action.Ban -> state.ban(actor, action.deviceId)

        is Action.Unban -> state.unban(actor, action.deviceId)

        is Action.SetAway -> state.setAway(action.deviceId, action.away)

        is Action.TimeUp -> state.timeUp(action.deviceId)

        is Action.HireHelpers -> state.hireHelpers(actor, action)

        is Action.BuyFurniture -> state.buyFurniture(actor, action.kind)

        is Action.PlaceFurniture ->
            state.placeFurniture(actor, Placement(action.kind, action.tileX, action.tileY, action.flipped))

        is Action.MoveFurniture -> state.moveFurniture(actor, action.index, action.tileX, action.tileY, action.flipped)

        is Action.StoreFurniture -> state.storeFurniture(actor, action.index)

        is Action.TakePhoto -> state.takePhoto(actor, action)

        is Action.DeletePhoto -> state.deletePhoto(actor, action.photoId)

        is Action.FramePhoto -> state.framePhoto(actor, action.photoId, action.size)

        is Action.HangFrame -> state.hangFrame(actor, action.frameId, action.tileX, action.tileY)

        is Action.StoreFrame -> state.storeFrame(actor, action.frameId)

        is Action.EnterPhoto -> state.enterPhoto(actor, action.photoId)

        is Action.SendToDaily -> state.sendToDaily(actor, action.photoId)

        is Action.StoreItems -> state.storeItems(actor, action.itemId, action.quality, action.amount)

        is Action.TakeItems -> state.takeItems(actor, action.itemId, action.quality, action.amount)

        is Action.ReadNotices -> Outcome(
            state.updatePlayer(actor) {
                it.copy(noticesReadUpTo = it.noticesReadUpTo + (action.from to state.date.day))
            },
        )

        is Action.Talk -> state.talk(actor, action.villagerId)

        is Action.GiveGift -> state.giveGift(actor, action.villagerId, action.itemId, action.quality)

        is Action.TakeRequest -> state.takeRequest(actor, action.requestId)

        is Action.DropRequest -> state.dropRequest(actor, action.requestId)

        is Action.FinishRequest -> state.finishRequest(actor, action.requestId, action.spot)

        is Action.PickUpHaul -> state.pickUpHaul(actor, action.requestId, action.spot)

        is Action.EnterContest -> state.enterContest(actor, action)

        is Action.PlayHeartEvent -> state.playHeartEvent(actor, action.villagerId, action.replies)

        Action.BuyBracelet -> state.buyBracelet(actor)

        Action.MakeBracelet -> state.makeBracelet(actor)

        is Action.GoOnDate -> state.goOnDate(actor, action.villagerId, action.place, action.replies)

        is Action.BuyRing -> state.buyRing(actor, action.tier)

        Action.MakeRing -> state.makeRing(actor)

        Action.MakeBands -> state.makeBands(actor)

        Action.OrderBands -> state.orderBands(actor)

        is Action.CraftJewelry -> state.craftJewelry(actor, action.itemId)

        Action.BreakUp -> state.breakUp(actor)

        is Action.SetWeddingDay -> state.setWeddingDay(actor, action.day, action.place)

        is Action.HoldWedding -> state.holdWedding(actor, action.place)

        is Action.SetChore -> if (action.childId != null) {
            state.setTeenChore(actor, action.chore, action.everyDay, action.childId)
        } else {
            state.setChore(actor, action.chore, action.everyDay)
        }

        Action.Separate -> state.separate(actor)

        is Action.BuyPetTreat -> state.buyPetTreat(actor, action.amount)

        is Action.BuyPantry -> state.buyPantry(actor, action.itemId, action.amount)

        is Action.CarePet -> state.carePet(actor, action.itemId, action.quality)

        is Action.AdoptStray -> state.adoptStray(actor, action.name)

        Action.DeclineStray -> state.declineStray(actor)

        Action.BringPetHome -> state.bringPetHome(actor)

        is Action.StartFamily -> state.startFamily(actor, action.kind)

        is Action.RenameChild -> state.renameChild(actor, action.childId, action.name)

        is Action.Teach -> state.teach(actor, action.childId, action.skill)

        is Action.ChooseFuture -> state.chooseFuture(actor, action.childId, action.future)

        is Action.Retire -> state.retire(actor, action.childId)

        is Action.BuyMaterial -> state.buyMaterial(actor, action.itemId, action.amount)

        Action.EnrolCourse -> state.enrolCourse(actor)

        Action.AttendClass -> state.attendClass(actor)

        is Action.BuildFurniture -> state.buildFurniture(actor, action.kind)

        is Action.SellFurniture -> state.sellFurniture(actor, action.kind)

        is Action.Pay -> Outcome(state.updatePlayer(actor) { it.paid(action.amount) })
    }
}

/**
 * Charges [cost] to the player [actor] and applies the activity's [effect]. Refused if it would end after 02:00 or
 * needs more stamina than is left. Ending exactly at 02:00 or at 0 stamina is allowed: the activity still happens,
 * then the player passes out (and the night resolves once everyone is asleep). The minutes count as active time
 * unless [active] is false ([Action.Wait]).
 */
internal fun GameState.spend(
    cost: Cost,
    actor: String = SOLO_PLAYER_ID,
    active: Boolean = true,
    effect: (Player) -> Player = { it },
): Outcome {
    val player = player(actor)
    val endsAt = player.clock.minutes + cost.minutes
    if (endsAt > Clock.DAY_LENGTH) return reject(Rejection.TooLate(endsAt))
    // CTL-889: Refreshed takes its share off every action's stamina, after the worn-tool rule.
    val stamina = tunables.boostedStamina(player, cost.stamina)
    if (stamina > player.stamina) return reject(Rejection.NotEnoughStamina(stamina, player.stamina))
    val after = effect(
        player.copy(
            clock = player.clock + cost.minutes,
            stamina = player.stamina - stamina,
            activeMinutesToday = player.activeMinutesToday + if (active) cost.minutes else 0,
        ),
    )
    val state = updatePlayer(actor) { after }
    val passesOut = after.clock == Clock.DAY_END || after.stamina == 0
    return Outcome(if (passesOut) state.goToBed(actor, passedOut = true) else state)
}

/**
 * [actor] goes to bed (or passes out) at their clock time; the night runs when nobody is left awake but those away
 * ([nightIfDue], CTL-979).
 */
internal fun GameState.goToBed(actor: String, passedOut: Boolean): GameState =
    updatePlayer(actor) { it.copy(bedtime = Bedtime(it.clock, passedOut)) }.nightIfDue()

/**
 * What the healer charges a player worth [netWorth] ([GameState.netWorth]): [Tunables.healerFeePermille] of it,
 * rounded half up, between [Tunables.healerMinFee] and [Tunables.healerMaxFee] (Design Review M4).
 */
fun Tunables.healerFee(netWorth: Long): Long =
    roundDiv(netWorth.coerceAtLeast(0) * healerFeePermille, 1_000).coerceIn(healerMinFee, healerMaxFee)

private fun GameState.chooseWake(actor: String, choice: WakeChoice): Outcome {
    val player = player(actor)
    if (!player.mustChooseWake) return reject(Rejection.NoWakeChoicePending)
    val woken = when (choice) {
        // What cash can't cover becomes debt, as rent does.
        WakeChoice.HEALER -> tunables.healerFee(netWorth(actor)).let { fee ->
            player.charge(fee, unpaidRent = false)
                .copy(stamina = minOf(tunables.healerWakeStamina, player.maxStamina(tunables)))
                .flow(MoneyFlow.HILOT, -fee)
        }

        WakeChoice.REST -> player.copy(stamina = minOf(tunables.restStamina, player.maxStamina(tunables)))
    }
    return Outcome(updatePlayer(actor) { woken.copy(mustChooseWake = false) })
}

internal fun GameState.reject(rejection: Rejection): Outcome = Outcome(this, rejection)

/** [Action.Pay]: money in pays debt first ([Player.earn]); money out comes from cash. */
private fun Player.paid(amount: Long): Player =
    (if (amount > 0) earn(amount) else copy(cash = cash + amount)).flow(MoneyFlow.OTHER, amount)

/** The player with [id]; callers have checked it exists. */
internal fun GameState.player(id: String): Player = players.first { it.id == id }

/** The state with the player [id] changed. */
internal fun GameState.updatePlayer(id: String, change: (Player) -> Player): GameState =
    copy(players = players.map { if (it.id == id) change(it) else it })
