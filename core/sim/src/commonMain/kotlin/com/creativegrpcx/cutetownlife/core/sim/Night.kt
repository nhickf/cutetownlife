package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Calendar
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import kotlinx.serialization.Serializable

/** A day's weather. Rain waters every plot that day. Storms are rolled on top of it ([Storm]). */
@Serializable
enum class Weather {
    /** No rain: crops need watering. */
    CLEAR,

    /** Every growing plot is watered for the day. */
    RAIN,
}

/**
 * One player's night: stall [sales], the [rent] charged, the units [spoiled] per item, and the [debt] owed to the
 * Village Fund afterwards (rent or loan payments the player couldn't pay). [loanPayment] is the loan payment due
 * tonight (paid or added to debt), [interest] the savings interest paid on the season's last night and [landTax] the
 * land tax charged then (CTL-407). [flows] are
 * the day's money totals by [MoneyFlow] (the night's included) and [activeMinutes] the clock time spent on actions.
 * [contractSales] is what the player's supply-contract deliveries earned tonight (CTL-511; in [flows] as
 * [MoneyFlow.PLAYER_TO_PLAYER] with the board's sales). [insurancePayout] is what crop insurance paid tonight for the
 * storm that landed this morning (CTL-843; in [flows] as [MoneyFlow.INSURANCE_PAYOUT]). [contracts] are tonight's
 * deliveries of the player's signed contracts, as the seller or the buyer (CTL-826). [furnitureBoxed]: the house grew
 * tonight and some furniture went back in the box (CTL-854). [spouseMovedIn]: the spouse married today moved in
 * tonight (CTL-902).
 */
@Serializable
data class PlayerNight(
    val playerId: String,
    val sales: List<StallSale>,
    val rent: Long,
    val spoiled: Map<String, Long>,
    val debt: Long = 0,
    val loanPayment: Long = 0,
    val interest: Long = 0,
    val landTax: Long = 0,
    val flows: Map<MoneyFlow, Long> = emptyMap(),
    val activeMinutes: Int = 0,
    val contractSales: Long = 0,
    val insurancePayout: Long = 0,
    val contracts: List<ContractNight> = emptyList(),
    /** True when a house upgrade built tonight sent furniture back to the box (CTL-854, [Furnishings.grownTo]). */
    val furnitureBoxed: Boolean = false,
    /** True when the spouse moved in tonight, their plant in the furniture box (CTL-902, [spouseMovesIn]). */
    val spouseMovedIn: Boolean = false,
    /** The id of the child who arrives tomorrow morning (CTL-915, [withArrival]); null: none. */
    val childArrived: String? = null,
    /** True when the baby's crib went to the furniture box: the room had no free spot (CTL-915). */
    val cribBoxed: Boolean = false,
    /** Tonight's festival stall sales (CTL-926, [festivalStallsSettled]), one a listing, each `festival = true`. */
    val festivalSales: List<StallSale> = emptyList(),
    /** The Hall of Fame plaques this player earned tonight (CTL-949, [plaquesEarned]), for the morning card. */
    val plaques: List<Plaque> = emptyList(),
    /** The rank this player reached tonight (CTL-994, [ranksReached]): the highest when two were crossed; null: none. */
    val rankUp: Rank? = null,
    /** The frames ordered yesterday that came into the furniture box tonight (CTL-950, [framesArrived]). */
    val framesArrived: List<String> = emptyList(),
    /** What a thief took from the house tonight (CTL-956, [incidentsNight]); null: nothing. */
    val theft: Theft? = null,
    /** The cold the player caught tonight (CTL-956, [incidentsNight]); null: none. */
    val sick: Sickness? = null,
    /** True when a kitchen fire scorched the player's kitchen tonight (CTL-965, [incidentsNight]). */
    val fire: Boolean = false,
    /** Today's post shifts' pay out of the Village Fund tonight (CTL-967, [postPayPaid]); in [flows] as HONORARIUM. */
    val postPay: Long = 0,
    /** An away player's night (CTL-980, [helpersAtWork]): what the helpers did, or the hold; null while here. */
    val helpers: HelperNight? = null,
    /** The hired driver's day (CTL-1012, [driversAtWork]); null without a driver at work. */
    val driver: DriverNight? = null,
    /** The board trades this player made with other players today (CTL-989), for "Between players". */
    val boardTrades: List<BoardTrade> = emptyList(),
    /** Tonight's fuel for the motor vehicles ridden today (CTL-1004, [fuelTonight]); in [flows] as FUEL. */
    val fuel: Long = 0,
    /** Tonight's boundary for a leased vehicle (CTL-1004, [leaseTonight]); in [flows] as LEASE. */
    val lease: Long = 0,
    /**
     * Tonight's boundaries between players (CTL-1013, [boundariesTonight]): paid to the owner (positive) or by the lessee
     * (negative); in [flows] as BOUNDARY.
     */
    val boundary: Long = 0,
    /** The vehicle ordered from the City that arrived tonight (CTL-1010, [vehicleArrived]); null: none. */
    val vehicleArrived: VehicleKind? = null,
    /** The vehicles that broke down tonight after a ridden day (CTL-1005, [vehicleBreakdowns]). */
    val vehiclesBroke: List<VehicleKind> = emptyList(),
    /** The condition each vehicle lost to this morning's landfall (CTL-1005, [vehicleStormDamage]); empty: none. */
    val vehicleDamage: Map<VehicleKind, Int> = emptyMap(),
)

/**
 * What happened on the night of [night], for the UI and the bots. [weatherTomorrow] is the next day's weather,
 * [stormWarnings] the storms announced so far and still to land, and [landfall] the storm landing tomorrow morning.
 * [goods] is the day's stall market, one entry per good the village buys. [news] is the night's economy news
 * (Design Review E3): events announced tonight, starting tomorrow or over today. [contest] is tonight's festival contest
 * results (CTL-867), null when none was held. [projectFinished] is the town project finished tonight, open from the
 * morning (CTL-932), null when none.
 */
@Serializable
data class NightSummary(
    val night: GameDate,
    val players: List<PlayerNight>,
    val weatherTomorrow: Weather,
    val stormWarnings: List<Storm> = emptyList(),
    val landfall: Storm? = null,
    val goods: List<GoodDay> = emptyList(),
    val news: List<EventNews> = emptyList(),
    val contest: ContestResult? = null,
    val projectFinished: TownProject? = null,
    /** Tonight's election results (CTL-936), null when no election was held. */
    val election: ElectionResult? = null,
    /** How the council voted tonight (CTL-938), null when no proposal closed. */
    val councilVote: CouncilResult? = null,
    /** The rates that took effect tonight, on a season's first night (CTL-938), each a percent of its default. */
    val newRates: Map<Rate, Int> = emptyMap(),
    /** How tonight's recall vote ended (CTL-947), null when none closed. */
    val recall: RecallResult? = null,
    /** What the Village Fund paid toward tomorrow's festival tonight (CTL-947), 0 when nothing. */
    val fiestaPaid: Long = 0,
    /** Tonight's photo contest results (CTL-951), null when none was judged. */
    val photoContest: ContestResult? = null,
    /** The reader's photo the Village Daily picked tonight, a Friday (CTL-951), null when none. */
    val readerPhoto: ReaderPhoto? = null,
    /** Tonight's scandal hearing (CTL-958), null when none was held. */
    val hearing: HearingResult? = null,
    /** True when a Watch patrol was worked today: no thefts tonight (CTL-967). */
    val watchOnDuty: Boolean = false,
    /** True when a health desk shift was worked today: no colds tonight (CTL-967). */
    val healthDeskOpen: Boolean = false,
    /** The level the settlement reached tonight (CTL-995, [townLevelReached]), from the morning; null when none. */
    val townLevelUp: TownLevel? = null,
    /** Tonight's regional fair results (CTL-998, [regionalFair]), null when no fair was held. */
    val fair: FairResult? = null,
    /** Tonight's growing pains (CTL-1024, [painsOvernight]), null when none runs, starts or ends. */
    val pains: PainsNight? = null,
    /** The town buildings that closed or reopened tonight (CTL-1030, [upkeepPaid], [arrearsPaid]); null when none. */
    val closures: BuildingClosures? = null,
)

/** One day's weather in the forecast: rolled [Tunables.weatherDaysAhead] days ahead, then confirmed. */
@Serializable
data class Forecast(val date: GameDate, val weather: Weather)

/**
 * The steps of a night, in the design doc's canonical order (Design Review B3). [endDay] runs them in this order;
 * a step whose system doesn't exist yet is a named hook that does nothing, so later tickets plug in without
 * reordering the night.
 */
enum class NightStep {
    /**
     * AI neighbors and helpers act (hook until CTL-313). On a season's first night it also puts the rates the council
     * passed into force ([pendingRatesApplied], CTL-938), before the day's stall sales and its rent: a rate passed on
     * day N applies from the next season's first night (that day's sales tax, rent and plot rent, and that season's land
     * tax).
     */
    AI_AND_HELPERS,

    /** Stall sales settle, wave by wave: income less tax, unsold goods back to the inventory, stalls cleared. */
    STALL_SALES,

    /**
     * Today's festival contest is judged (CTL-867, [contestResults]): AI neighbours' scores, the ranking, ribbons,
     * reputation and the organiser's points; the prizes are paid in [CASH_FLOWS]. Then the photo contest (CTL-951)
     * and, on its day from Town, the regional fair (CTL-998, [regionalFair]), whose prizes go straight to the fund.
     */
    CONTESTS,

    /**
     * The night of the term's last day (CTL-936, [election]): the villagers' and the humans' votes are counted when a
     * player filed; the results go in the summary and the notices, and the new term starts in [YEAR_END].
     */
    ELECTION,

    /**
     * The council's vote (CTL-938, [councilVoteClosed]): the proposal whose day is tonight closes, the AI councilors vote
     * by the village's mood and a player councilor who didn't vote abstains. A passed rate waits for the next season's
     * first night ([GameState.pendingRates]); a passed project becomes the next to start, in [TOWN_PROJECT] tonight if
     * none runs. Every human gets the result as a notice. Then the recall (CTL-947): one opened today is announced to
     * every human, one whose last day is tonight closes ([recallClosed]). Before the recall, the hearings (CTL-958,
     * [hearingsHeld]) of the scandals whose story ran today; a player Chief's opens a recall tonight.
     */
    COUNCIL,

    /**
     * The reporters' news (CTL-941, [newsWritten]): leads that ran out go, tonight's events (the contest's winner, record
     * harvests, weddings) and a tip at its chance become leads, at most [NewsTunables.maxLeads] open. Nothing happens
     * with no reporter. The project leads come from [TOWN_PROJECT], which runs last. Then Nora runs the scandals no
     * reporter filed in time herself (CTL-958, [norasScandalStories]); the scandal leads come from [TOWN_PROJECT] too.
     */
    NEWS,

    /**
     * The festival stalls sell (CTL-926, [festivalStallsSettled]: unsold goods home), then crop insurance pays for this
     * morning's landfall (CTL-843), then the contest's prizes (CTL-867), then wages for the day's shifts (debt first), then
     * stall rent and, on a season's first night, plot rent, on its last
     * night land tax, then loan payments; then supply contracts deliver ([contractsOvernight], CTL-511), so the goods
     * are at the buyer's before the market opens.
     */
    CASH_FLOWS,

    /** Crops grow if watered; fed animals grow, and adult chickens lay (not on a typhoon or super typhoon day). */
    PRODUCTION,

    /**
     * Goods age and spoil, after the sales: an item sold on its last shelf day counts as sold. Goods on the marketplace
     * board age the same way, then orders whose last day is tonight come down (goods and money back to the poster).
     */
    AGEING,

    /**
     * Work that runs overnight: crab traps set today catch (CTL-701), the blacksmith smelts (CTL-703), the builders
     * finish a house upgrade bought today and the furniture moves into the bigger room (CTL-854), Ramon's ordered
     * bands are ready (CTL-901), a spouse married today moves in (CTL-902), and a young adult who chose a life of their
     * own moves out (CTL-971).
     */
    OVERNIGHT_JOBS,

    /**
     * Incidents (CTL-956): colds that have run their days end, then a human player past their quiet first week may
     * lose goods to a thief, catch a cold or have a kitchen fire (CTL-965), one roll a night from its own stream
     * ([incidentsNight]). Requests past their due day leave the board (CTL-865); a wedding missed today moves on
     * (CTL-902); a pet left without care too long goes to Grandma Pilar (CTL-907); the morning's new ones are rolled after the night, at the opening prices
     * ([withRequestsRolled]).
     */
    INCIDENTS,

    /**
     * NPC farms top the wholesale stock back toward normal, less what players sold into it today (toward more during
     * a bumper harvest).
     */
    WHOLESALE_RESTOCK,

    /**
     * The weather for [Tunables.weatherDaysAhead] days ahead is rolled (rain, then a storm, which is announced at
     * once); tomorrow's forecast is confirmed. Each new day rolls from its own stream, [weatherSeed]: the world seed
     * and that day only (CTL-850), so what the players do never moves the weather, nor does the night that rolls it.
     * No save version: forecasts and storms already rolled stay as saved; days rolled from tonight on use the stream.
     */
    WEATHER_QUEUE,

    /**
     * Savings count tonight's balance; on a season's last night interest is paid, the livestock permit renews and
     * the coming season's economy events are rolled ([rollEvents]). Then the town ([townOvernight]): tonight's
     * prosperity, and on a season's first night the size factor's ratchet, natural growth and the wage index.
     */
    SEASON_END,

    /**
     * The term's last night (CTL-936, [withNewTerm]): the election's winners take their seats from the morning, or the
     * incumbents stay; the next term ends a year later.
     */
    YEAR_END,

    /**
     * The Village Fund takes in the day's rent, taxes, permits and fees ([FUND_INCOME]; CTL-703, in the morning until
     * CTL-932: the same pesos), then the town project's night ([projectOvernight], CTL-932): a project finished tonight
     * opens, else the AI Chief starts the next, and the fund above its reserve moves into the one being funded.
     */
    TOWN_PROJECT,
}

/**
 * The night: every [NightStep] in order, then the date moves on, a storm landing that morning makes landfall, the
 * clock goes back to 05:00 and rain waters the plots for the new day. The [NightSummary] is kept on the state.
 */
internal fun GameState.endDay(): GameState {
    val night = Night(this)
    NightStep.entries.forEach(night::run)
    // The morning's requests are rolled last, at the prices the market opens at (CTL-865).
    // The spouse's chore at 06:00, after the rain watered the plots (CTL-905).
    // The pets' finds and the stray after them (CTL-907).
    return night.morning().withChoresDone().withPetMornings().withTodayInHistory().withRequestsRolled(
        afterLandfall = stormToday != null,
        typhoonLanded = stormToday?.strength.let { it == StormStrength.TYPHOON || it == StormStrength.SUPER_TYPHOON },
    )
        // Today's goals after the requests, so a request goal fits only with one on the board (CTL-880).
        .withDailyGoalsRolled()
}

/** One night in progress: [run] does a step on [state]; what the summary needs is kept as the steps run. */
private class Night(private val evening: GameState) {
    var state = evening
    private val t = evening.tunables
    private val date = evening.date
    private val tomorrow = date.next()
    private val newSeason = tomorrow.season != date.season
    private val random = SeededRandom(evening.rngState)
    private var sales: List<StallSale> = emptyList()
    private var festivalSales: List<StallSale> = emptyList()
    private var goods: List<GoodDay> = emptyList()
    private val rent = mutableMapOf<String, Long>()
    private val landTax = mutableMapOf<String, Long>()
    private val loanPayment = evening.players.associate { it.id to (it.loan?.dailyPayment ?: 0L) }
    private val interest = mutableMapOf<String, Long>()
    private val spoiled = mutableMapOf<String, Map<String, Long>>()
    private var contractSales: Map<String, Long> = emptyMap()
    private var contractNights: Map<String, List<ContractNight>> = emptyMap()
    private val insurancePayout = mutableMapOf<String, Long>()
    private val furnitureBoxed = mutableSetOf<String>()
    private val spouseMovedIn = mutableSetOf<String>()
    private val arrivals = mutableMapOf<String, ChildArrival>()
    private var contest: ContestResult? = null
    private var photoContest: ContestResult? = null
    private var fair: FairResult? = null
    private var readerPhoto: ReaderPhoto? = null
    private var hearing: HearingResult? = null
    private var projectFinished: TownProject? = null
    private var election: ElectionResult? = null
    private var councilVote: CouncilResult? = null
    private var newRates: Map<Rate, Int> = emptyMap()
    private var recall: RecallResult? = null
    private var fiestaPaid: Long = 0
    private val termEnds = evening.date.day == evening.offices.termEnds
    private var termChief: String? = null
    private val plaquesTonight = mutableMapOf<String, List<Plaque>>()
    private val ranksTonight = mutableMapOf<String, Rank>()
    private var townLevelUp: TownLevel? = null
    private var pains: PainsNight? = null
    private var closedTonight: List<TownProject> = emptyList()
    private var closures: BuildingClosures? = null
    private val framesTonight = mutableMapOf<String, List<String>>()
    private var thefts: Map<String, Theft> = emptyMap()
    private var sicknesses: Map<String, Sickness> = emptyMap()
    private var fires: Set<String> = emptySet()
    private var postPay: Map<String, Long> = emptyMap()
    private val fuel = mutableMapOf<String, Long>()
    private val lease = mutableMapOf<String, Long>()
    private val boundary = mutableMapOf<String, Long>()
    private val vehiclesBroke = mutableMapOf<String, List<VehicleKind>>()
    private val vehiclesArrived = mutableMapOf<String, VehicleKind>()
    private var helperNights: Map<String, HelperNight> = emptyMap()
    private var driverNights: Map<String, DriverNight> = emptyMap()

    /** Tonight's notices per player, in the order of the steps (CTL-858); they reach the inbox in [morning]. */
    private val notices = mutableMapOf<String, MutableList<Notice>>()

    private fun notify(playerId: String, from: NoticeFrom, kind: NoticeKind, vararg args: Any) {
        notices.getOrPut(playerId) { mutableListOf() } += Notice(tomorrow.day, from, kind, args.map { it.toString() })
    }

    fun run(step: NightStep) {
        when (step) {
            NightStep.AI_AND_HELPERS -> {
                val (applied, rates) = state.pendingRatesApplied()
                state = applied
                newRates = rates
                // The hired drivers' day, before the helpers (CTL-1012).
                val drivers = state.driversAtWork()
                state = drivers.state
                driverNights = drivers.nights
                drivers.stops.forEach { stop ->
                    notify(stop.playerId, NoticeFrom.VILLAGE_HALL, NoticeKind.DRIVER_STOPPED, *stop.args.toTypedArray())
                }
                // The helpers of players away from a server world (CTL-980); offline nobody is away.
                val helpers = state.helpersAtWork()
                state = helpers.state
                helperNights = helpers.nights
                helpers.stops.forEach { stop ->
                    notify(
                        stop.playerId,
                        NoticeFrom.VILLAGE_HALL,
                        NoticeKind.HELPERS_STOPPED,
                        *stop.args.toTypedArray(),
                    )
                }
            }

            NightStep.STALL_SALES -> {
                val day = StallSales.resolve(state, withGoods = true)
                state = day.state
                sales = day.sales
                goods = day.goods
                // The stall keeper takes its cut of the sales (CTL-980).
                val (cut, cuts) = state.stallKeeperCuts(sales)
                state = cut
                cuts.forEach { (id, pesos) ->
                    helperNights[id]?.let { helperNights = helperNights + (id to it.copy(wages = it.wages + pesos)) }
                }
                // Tonight's sales set tomorrow's effective listings; today's display starts again.
                players { player ->
                    val sold = sales.filter { it.playerId == player.id }.groupBy { it.itemId }
                        .mapValues { (_, ofItem) -> ofItem.sumOf { it.sold } }
                    player.copy(soldYesterday = sold, shownToday = emptyMap())
                }
            }

            NightStep.CONTESTS -> {
                val (judged, result) = state.contestResults()
                state = judged
                contest = result
                if (result != null) {
                    val winner = result.ranking.first()
                    state.players.filter { it.human }.forEach { player ->
                        val mine = result.placeOf(player.id)
                        notify(
                            player.id,
                            NoticeFrom.VILLAGE_HALL,
                            NoticeKind.CONTEST_RESULTS,
                            result.contest,
                            winner.name,
                            winner.score,
                            mine?.place ?: 0,
                            mine?.score ?: 0,
                            mine?.prize ?: 0L,
                        )
                    }
                }
                // The photo contest beside it (CTL-951), its prizes out of what the main contest's leave in the fund.
                val mainPrizes = result?.ranking?.sumOf { it.prize } ?: 0L
                val (photoJudged, photos) = state.photoContestResults(state.villageFund - mainPrizes)
                state = photoJudged
                photoContest = photos
                photos?.let { photoResult ->
                    val winner = photoResult.ranking.first()
                    state.players.filter { it.human }.forEach { player ->
                        val mine = photoResult.placeOf(player.id)
                        notify(
                            player.id,
                            NoticeFrom.VILLAGE_HALL,
                            NoticeKind.PHOTO_CONTEST_RESULTS,
                            photoResult.contest,
                            winner.name,
                            winner.score,
                            mine?.place ?: 0,
                            mine?.score ?: 0,
                            mine?.prize ?: 0L,
                        )
                    }
                }
                // The regional fair, on its day from Town (CTL-998): a prize for each category won into the fund.
                val (fairJudged, fairResult) = state.regionalFair()
                state = fairJudged
                fair = fairResult
                fairResult?.let { result ->
                    val args = result.categories.flatMap { category ->
                        listOf(
                            category.category.name,
                            category.home.place.toString(),
                            category.ranking.first().village.name,
                            category.winningPlayer.orEmpty(),
                        )
                    }.toTypedArray()
                    state.players.filter { it.human }.forEach { player ->
                        notify(player.id, NoticeFrom.VILLAGE_HALL, NoticeKind.FAIR_RESULTS, *args)
                    }
                }
            }

            NightStep.ELECTION -> if (termEnds) {
                election = state.election()
                election?.let { result ->
                    val councilIds = result.council.winners.map { it.id }.toTypedArray()
                    state.players.filter { it.human }.forEach { player ->
                        val me = Holder.Player(player.id)
                        val ran = state.offices.candidates.firstOrNull { it.playerId == player.id }?.seat
                        val share = ran?.let { seat -> result.race(seat).tally.firstOrNull { it.holder == me } }
                        notify(
                            player.id,
                            NoticeFrom.VILLAGE_HALL,
                            NoticeKind.ELECTION_RESULTS,
                            result.chief.winners.firstOrNull()?.id.orEmpty(),
                            result.chief.tally.firstOrNull()?.percent ?: 0,
                            result.wonBy(me)?.name.orEmpty(),
                            share?.percent ?: 0,
                            *councilIds,
                        )
                    }
                }
            }

            NightStep.COUNCIL -> {
                val (voted, result) = state.councilVoteClosed()
                state = voted
                councilVote = result
                result?.let { vote ->
                    val kind = when (vote.change) {
                        is Change.Rate -> "rate"
                        is Change.NextProject -> "project"
                        is Change.FiestaBudget -> "fiesta"
                        is Change.Treasurer -> "treasurer"
                        is Change.CapFranchises -> "franchiseCap"
                        is Change.QuarryQuota -> "quarryQuota"
                    }
                    val what = when (val change = vote.change) {
                        is Change.Rate -> change.rate.name
                        is Change.NextProject -> change.project.name
                        is Change.FiestaBudget -> change.pesos.toString()
                        is Change.Treasurer -> change.holder.id
                        is Change.CapFranchises -> if (change.on) "on" else "off"
                        is Change.QuarryQuota -> if (change.on) "on" else "off"
                    }
                    val percent = (vote.change as? Change.Rate)?.percent?.toString().orEmpty()
                    state.players.filter { it.human }.forEach { player ->
                        notify(
                            player.id,
                            NoticeFrom.VILLAGE_HALL,
                            NoticeKind.COUNCIL_RESULT,
                            kind,
                            what,
                            percent,
                            vote.yes,
                            vote.no,
                            vote.abstained,
                            if (vote.passed) "passed" else "rejected",
                            vote.by,
                        )
                    }
                }
                // A scandal whose story ran today has its hearing (CTL-958); a player Chief's may open a recall.
                val (heard, hearings) = state.hearingsHeld()
                state = heard
                hearing = hearings.firstOrNull()
                hearings.forEach { h ->
                    state.players.filter { it.human }.forEach {
                        notify(
                            it.id,
                            NoticeFrom.VILLAGE_HALL,
                            NoticeKind.HEARING,
                            h.official.id,
                            h.project.name,
                            h.pesos,
                            h.fine,
                        )
                    }
                }
                // A recall opened today reaches every human; one whose last day is tonight closes (CTL-947).
                val humans = state.players.filter { it.human }
                state.recall?.takeIf { it.opened == date.day }?.let { open ->
                    humans.forEach {
                        notify(it.id, NoticeFrom.VILLAGE_HALL, NoticeKind.RECALL_OPEN, open.chief, open.closesOn)
                    }
                }
                val (closed, ended) = state.recallClosed()
                state = closed
                recall = ended
                ended?.let { r ->
                    humans.forEach {
                        notify(
                            it.id,
                            NoticeFrom.VILLAGE_HALL,
                            NoticeKind.RECALL_RESULT,
                            if (r.passed) "passed" else "kept",
                            r.chief,
                            r.recallVotes,
                            r.keepVotes,
                            r.successor?.id.orEmpty(),
                        )
                    }
                }
            }

            NightStep.NEWS -> state = state.newsWritten(contest).norasScandalStories()

            NightStep.CASH_FLOWS -> {
                // The festival stalls sell after the stall market, at its prices of the day (CTL-926).
                val festival = state.festivalStallsSettled(goods)
                state = festival.state
                festivalSales = festival.sales
                // Crop insurance pays for this morning's landfall at tonight's middles, before the bills (CTL-843).
                val claims = state
                // The day before the season's last night: the Village Hall says what the land tax will be (CTL-858).
                if (tomorrow.next().season != tomorrow.season) {
                    state.players.forEach { player ->
                        val tax = state.landTax(player)
                        if (tax > 0) notify(player.id, NoticeFrom.VILLAGE_HALL, NoticeKind.LAND_TAX_DUE, tax)
                    }
                }
                players { claimant ->
                    val paid = claims.insurancePayout(claimant)
                    insurancePayout[claimant.id] = paid
                    if (paid > 0) notify(claimant.id, NoticeFrom.COOPERATIVE, NoticeKind.INSURANCE_PAID, paid)
                    claims.insurancePaid(claimant)
                }
                // The contest's prizes out of the Village Fund, before the bills (CTL-867).
                contest?.let { state = state.contestPrizesPaid(it) }
                // The photo contest's prizes after the main contest's (CTL-951).
                photoContest?.let { state = state.contestPrizesPaid(it) }
                // Sunday's honoraria to player office holders, out of the Village Fund (CTL-936).
                state = state.honorariaPaid()
                // The post shifts' pay, out of the Village Fund after the honoraria (CTL-967).
                val (posted, postPaid) = state.postPayPaid()
                state = posted
                postPay = postPaid
                // Sunday's building upkeep, out of the Village Fund after the honoraria and post pay (CTL-1030).
                val (kept, shut) = state.upkeepPaid()
                state = kept
                closedTonight = shut
                // The Village Daily pays the stories that run tomorrow (CTL-941).
                // Friday night the Village Daily picks the week's reader photo (CTL-951).
                val beforePick = state
                val (picked, pick) = state.readerPhotoPicked()
                state = picked
                readerPhoto = pick
                pick?.let {
                    notify(
                        it.playerId,
                        NoticeFrom.DAILY,
                        NoticeKind.READER_PHOTO_PICKED,
                        it.photoId,
                        beforePick.readerPhotoPay(it.playerId),
                    )
                }
                val (storied, ran) = state.storiesPaid()
                state = storied
                ran.forEach {
                    notify(
                        it.by,
                        NoticeFrom.DAILY,
                        NoticeKind.STORY_RUNS,
                        it.leadKind.name,
                        it.subject,
                        it.page.name,
                        it.pesos,
                    )
                }
                // The boundaries between players (CTL-1013), from the leases as they stand before anyone's bills.
                val boundaries = state.boundariesTonight()
                players { player ->
                    val due = if (player.stall != null) state.stallRentNow() else 0L
                    // Plot rent (CTL-310): per leased plot, on a season's first night; unpaid, it's debt like a loan's.
                    val plotRent = if (date.dayOfSeason == 1) state.plotRentNow() * player.plots.size else 0L
                    rent[player.id] = due + plotRent
                    // Land tax (CTL-407): on a season's last night, on the property as it stands; unpaid, it's debt.
                    val tax = if (newSeason) state.landTax(player) else 0L
                    landTax[player.id] = tax
                    // School fees (CTL-918): each child or teen's, on a season's first night; unpaid, it's debt.
                    val schoolFee = if (date.dayOfSeason == 1) state.schoolFee(player) else 0L
                    // Fuel for the motor vehicles ridden today and a lease's boundary (CTL-1004); unpaid, they're debt.
                    val fuelDue = state.fuelTonight(player)
                    val leaseDue = state.leaseTonight(player)
                    // The tricycle franchise's season fee (CTL-1008); unpaid, it's debt.
                    val franchiseFee = state.franchiseFeeTonight(player)
                    // The jeepney route franchise's season fee (CTL-1011); unpaid, it's debt.
                    val routeFee = state.routeFranchiseFeeTonight(player)
                    val boundaryNet = boundaries[player.id] ?: 0L
                    fuel[player.id] = fuelDue
                    lease[player.id] = leaseDue
                    boundary[player.id] = boundaryNet
                    val billed = player.paidWages().charge(due).flow(MoneyFlow.RENT, -due)
                        .charge(plotRent, unpaidRent = false).flow(MoneyFlow.RENT, -plotRent)
                        .charge(tax, unpaidRent = false).flow(MoneyFlow.LAND_TAX, -tax)
                        .charge(schoolFee, unpaidRent = false).flow(MoneyFlow.SCHOOL_FEE, -schoolFee)
                        .charge(fuelDue, unpaidRent = false).flow(MoneyFlow.FUEL, -fuelDue)
                        .charge(leaseDue, unpaidRent = false).flow(MoneyFlow.LEASE, -leaseDue)
                        .let {
                            if (boundaryNet <
                                0
                            ) {
                                it.charge(-boundaryNet, unpaidRent = false)
                            } else {
                                it.earn(boundaryNet)
                            }
                        }
                        .flow(MoneyFlow.BOUNDARY, boundaryNet)
                        .charge(franchiseFee, unpaidRent = false).flow(MoneyFlow.PERMITS, -franchiseFee)
                        .charge(routeFee, unpaidRent = false).flow(MoneyFlow.PERMITS, -routeFee)
                        .copy(leaseEnded = null)
                    // A moved-out child's letter on the season's first morning, before the loan (CTL-971).
                    val (lettered, writers) = if (newSeason) state.withLetters(billed) else billed to emptyList()
                    writers.forEach {
                        notify(
                            player.id,
                            NoticeFrom.FAMILY,
                            NoticeKind.FAMILY_LETTER,
                            it.id,
                            it.name,
                            state.letterPesos(),
                        )
                    }
                    val paid = lettered.loanPaid(t)
                    if (paid.debt > lettered.debt) {
                        notify(
                            player.id,
                            NoticeFrom.COOPERATIVE,
                            NoticeKind.LOAN_MISSED,
                            billed.loan?.dailyPayment ?: 0L,
                            paid.debt - lettered.debt,
                            paid.creditScore,
                        )
                    }
                    paid
                }
                // Supply contracts deliver once the night's bills are paid (CTL-511).
                val contractNight = state.contractsOvernight(date)
                state = contractNight.state
                contractSales = contractNight.sales
                contractNights = contractNight.deliveries
                state.players.forEach { player ->
                    contractNights[player.id].orEmpty().forEach { c ->
                        val role = if (c.seller) "seller" else "buyer"
                        if (c.missing > 0) {
                            notify(
                                player.id,
                                NoticeFrom.VILLAGE_HALL,
                                NoticeKind.CONTRACT_SHORT,
                                c.itemId,
                                c.units,
                                c.missing,
                                c.penalty,
                                role,
                            )
                        } else if (c.units > 0) {
                            notify(
                                player.id,
                                NoticeFrom.VILLAGE_HALL,
                                NoticeKind.CONTRACT_DELIVERED,
                                c.itemId,
                                c.units,
                                c.pesos,
                                role,
                            )
                        }
                    }
                }
            }

            NightStep.PRODUCTION -> {
                // A typhoon or a super typhoon keeps outdoor animals from laying that day (PO, 2026-12-05; CTL-813).
                val lay = state.stormToday?.strength.let {
                    it != StormStrength.TYPHOON && it != StormStrength.SUPER_TYPHOON
                }
                // Rain is the village's sprinkler (CTL-835): the plots it watered pay half the watering XP first.
                val rained = state.weather == Weather.RAIN
                players { p ->
                    // A player on hold (CTL-980): crops count no days, animals neither eat nor grow nor go hungry.
                    if (p.onHold(t, date.day)) return@players p
                    val watered = if (rained) p.rainXp(t) else p
                    val grown = watered.copy(plots = p.plots.map { it.grownOvernight() }).animalsOvernight(t, date, lay)
                    helperNights[p.id]?.let { night ->
                        val eggs = grown.tally.eggsCollected - p.tally.eggsCollected
                        helperNights = helperNights + (p.id to night.copy(eggs = eggs))
                    }
                    grown
                }
            }

            NightStep.AGEING -> {
                players { evening ->
                    // Part kilos in the creel join the bag first, so they age with the day's catch (CTL-701).
                    val player = evening.creelEmptied(date)
                    val (kept, gone) = player.inventory.spoil(date, player.shelfExtraDays(t))
                    // The chests keep no fresher than the bag (CTL-888): their goods age and spoil the same way.
                    val (stored, goneStored) = player.storage.spoil(date, player.shelfExtraDays(t))
                    spoiled[player.id] = if (goneStored.isEmpty()) {
                        gone
                    } else {
                        (gone.keys + goneStored.keys).associateWith { (gone[it] ?: 0L) + (goneStored[it] ?: 0L) }
                    }
                    player.copy(inventory = kept, storage = stored)
                }
                // The board's goods age too; orders whose time is up come down after (CTL-408).
                val (after, onBoard, ended) = state.boardOvernight(date)
                state = after
                ended.forEach { order ->
                    val back = if (order.side == OrderSide.BUY) order.quantity * order.price else 0L
                    notify(
                        order.playerId,
                        NoticeFrom.VILLAGE_HALL,
                        NoticeKind.ORDER_ENDED,
                        order.side.name,
                        order.itemId,
                        order.quantity,
                        back,
                    )
                }
                onBoard.forEach { (id, gone) ->
                    val mine = spoiled[id].orEmpty().toMutableMap()
                    gone.forEach { (itemId, units) -> mine[itemId] = (mine[itemId] ?: 0L) + units }
                    spoiled[id] = mine
                }
            }

            // Crab traps set today catch overnight (CTL-701); the blacksmith's bars are ready (CTL-703); a house
            // upgrade is built and the furniture moves in (CTL-854); wedding bands ordered from Ramon are ready (CTL-901);
            // the spouse married today moves in (CTL-902).
            NightStep.OVERNIGHT_JOBS -> {
                players { player ->
                    val jobsDone = state.bandsOrderedOvernight(state.smeltedOvernight(state.trapsOvernight(player)))
                    val (moved, boxed) = jobsDone.furnitureGrown()
                    if (boxed) furnitureBoxed += player.id
                    // Frames ordered from the album come into the box (CTL-950).
                    val (framedIn, frames) = moved.framesArrived()
                    if (frames.isNotEmpty()) framesTonight[player.id] = frames
                    val (home, movedIn) = framedIn.spouseMovesIn()
                    if (movedIn) spouseMovedIn += player.id
                    // A school day's XP for the pupils (CTL-918), then a child arrives tomorrow morning (CTL-915).
                    val (family, arrival) = state.withArrival(state.withSchoolDay(home))
                    if (arrival != null) arrivals[player.id] = arrival
                    // A vehicle ridden today wears; nobody is still riding in the morning (CTL-1001). Then a worn one
                    // ridden today may break down (CTL-1005).
                    // A tricycle back from a lease is home first (CTL-1013), so its ridden day wears it too.
                    val (rested, broke) = state.vehicleBreakdowns(
                        family.leaseReturned().vehicleOvernight(date.day, state.tunables),
                        date.day,
                    )
                    if (broke.isNotEmpty()) {
                        vehiclesBroke[player.id] = broke.map { it.kind }
                        broke.forEach {
                            notify(
                                player.id,
                                NoticeFrom.VILLAGE_HALL,
                                NoticeKind.VEHICLE_BROKE,
                                it.kind.name,
                                it.condition,
                            )
                        }
                    }
                    // A Town vehicle ordered from the City today is there in the morning (CTL-1010), after the wear.
                    val (arrivedHome, arrived) = rested.vehicleArrived()
                    if (arrived != null) {
                        vehiclesArrived[player.id] = arrived
                        notify(player.id, NoticeFrom.VILLAGE_HALL, NoticeKind.VEHICLE_ARRIVED, arrived.name)
                    }
                    arrivedHome
                }
                // A young adult who chose a life of their own moves out (CTL-971).
                val (moved, movers) = state.withMovedOut()
                state = moved
                movers.forEach { (id, child) ->
                    notify(id, NoticeFrom.FAMILY, NoticeKind.MOVED_OUT, child.id, child.name)
                }
            }

            // Requests past their due day leave the board; a taken one tells its taker (CTL-865).
            NightStep.INCIDENTS -> {
                val (after, expired) = state.requestsExpired(date)
                state = after
                expired.forEach { request ->
                    notify(
                        request.takenBy!!,
                        NoticeFrom.VILLAGE_HALL,
                        NoticeKind.REQUEST_EXPIRED,
                        request.requester,
                        request.itemId,
                        *listOfNotNull(request.place, request.to).toTypedArray(),
                    )
                }
                // A wedding set for today and not held moves on; nothing is lost (CTL-902).
                val (rescheduled, weddings) = state.missedWeddingsMoved()
                state = rescheduled
                weddings.forEach { (player, day) ->
                    notify(
                        player.id,
                        NoticeFrom.VILLAGE_HALL,
                        NoticeKind.WEDDING_MOVED,
                        player.engaged!!.villagerId,
                        day.day,
                    )
                }
                // A pet left without care too long stays with Grandma Pilar (CTL-907).
                val (petsAway, gone) = state.neglectedPetsAway()
                state = petsAway
                gone.forEach { notify(it.id, NoticeFrom.VILLAGE_HALL, NoticeKind.PET_AT_PILAR, it.pet!!.name) }
                // A child turning CHILD with no bed of their own to go to (CTL-915).
                state.players.forEach { player ->
                    state.childrenNeedingBeds(player).forEach {
                        notify(player.id, NoticeFrom.VILLAGE_HALL, NoticeKind.NEEDS_BED, it.id, it.name)
                    }
                }
                // Colds end; a thief, a cold or a kitchen fire (CTL-965) may come to a human's house, one a night
                // (CTL-956).
                val incidents = state.incidentsNight(date)
                state = incidents.state
                thefts = incidents.thefts
                sicknesses = incidents.sicknesses
                thefts.forEach { (id, theft) ->
                    notify(id, NoticeFrom.VILLAGE_HALL, NoticeKind.THEFT, theft.itemId, theft.units)
                }
                sicknesses.forEach { (id, cold) -> notify(id, NoticeFrom.VILLAGE_HALL, NoticeKind.SICK, cold.until) }
                fires = incidents.fires
                fires.forEach { notify(it, NoticeFrom.VILLAGE_HALL, NoticeKind.FIRE) }
                // An unfinished Trades course past its days lapses (CTL-1017).
                val (lapsedState, lapsed) = state.coursesLapsed(date)
                state = lapsedState
                lapsed.forEach { notify(it, NoticeFrom.VILLAGE_HALL, NoticeKind.COURSE_LAPSED) }
            }

            // The term's last night: the new term starts tomorrow (CTL-936).
            NightStep.YEAR_END -> if (termEnds) {
                // Who sits as Chief at the term's end earns the plaque, before the seats change (CTL-949).
                termChief = (state.offices.chief as? Holder.Player)?.id
                state = state.withNewTerm(election)
            }

            NightStep.TOWN_PROJECT -> {
                // The Village Fund takes in the day's rent, taxes, permits and fees (CTL-703).
                // Each flow on its own line of the Fund book (CTL-934).
                FUND_INCOME_LINES.forEach { (flow, line) ->
                    val pesos = state.players.sumOf { p -> -(p.flowsToday[flow] ?: 0L) }
                    state = state.fundMoved(line, pesos, FundBook.VILLAGE)
                }
                // Closed buildings paid back before the project's funding (CTL-1030); the reserve doesn't shield them.
                val (repaid, reopenedTonight) = state.arrearsPaid()
                state = repaid
                // A building that closed on Sunday's bills and was paid back from tonight's income reads as paid.
                val closedNet = closedTonight.filter { it !in reopenedTonight }
                val reopenedNet = reopenedTonight.filter { it !in closedTonight }
                if (closedNet.isNotEmpty() || reopenedNet.isNotEmpty()) {
                    closures = BuildingClosures(closedNet, reopenedNet)
                }
                state.players.filter { it.human }.forEach { human ->
                    closedNet.forEach {
                        notify(
                            human.id,
                            NoticeFrom.VILLAGE_HALL,
                            NoticeKind.BUILDING_CLOSED,
                            it.name,
                            state.closedBuildings[it]?.owed ?: 0L,
                        )
                    }
                    reopenedNet.forEach {
                        notify(human.id, NoticeFrom.VILLAGE_HALL, NoticeKind.BUILDING_REOPENED, it.name)
                    }
                }
                val night = state.projectOvernight()
                state = night.state
                projectFinished = night.finished
                state = state.projectLeadsWritten(night.started, night.finished)
                // Every skim made today, by a player Chief or the AI Chief, is a lead for every reporter (CTL-958).
                state = state.scandalLeadsWritten()
                val humans = state.players.filter { it.human }
                night.finished?.let { project ->
                    humans.forEach { notify(it.id, NoticeFrom.VILLAGE_HALL, NoticeKind.PROJECT_FINISHED, project.name) }
                }
                night.started?.let { project ->
                    humans.forEach { notify(it.id, NoticeFrom.VILLAGE_HALL, NoticeKind.PROJECT_STARTED, project.name) }
                }
                night.funded?.let { run ->
                    humans.forEach {
                        notify(
                            it.id,
                            NoticeFrom.VILLAGE_HALL,
                            NoticeKind.PROJECT_FUNDED,
                            run.project.name,
                            run.doneOn!!,
                        )
                    }
                }
                // Growing pains (CTL-1024), after the town level (SEASON_END) and tonight's project: a City's rising
                // costs end the night affordable housing is built. Today's kg mined join the pollution's days first
                // (CTL-1026).
                val (pained, painsTonight) = state.withMinedKgLogged().painsOvernight()
                // Traffic that has run a week: the AI Chief asks a council with a player for the cap (CTL-1025).
                state = pained.aiChiefCapProposal()
                pains = painsTonight
                painsTonight?.let { night ->
                    val changes = night.started.map { it to "started" } + night.ended.map { it to "ended" }
                    changes.forEach { (pain, how) ->
                        humans.forEach {
                            notify(it.id, NoticeFrom.VILLAGE_HALL, NoticeKind.GROWING_PAIN, pain.key, how)
                        }
                    }
                }
                // Ranks by net worth (CTL-994), before the plaques: the Tycoon plaque reads the rank.
                val (ranked, ups) = state.ranksReached()
                state = ranked
                ranksTonight.putAll(ups)
                ups.forEach { (id, rank) ->
                    if (state.player(id).human) {
                        notify(
                            id,
                            NoticeFrom.VILLAGE_HALL,
                            NoticeKind.RANK_UP,
                            rank.name,
                            state.tunables.government.town.pesosFor(rank) ?: 0L,
                        )
                    }
                }
                // The Hall of Fame: plaques met tonight, last of all (CTL-949).
                val held = state.players.associate { it.id to it.plaques.keys }
                state = state.plaquesEarned(termChief, fair?.winners.orEmpty())
                state.players.forEach { player ->
                    val earned = player.plaques.keys.filter { it !in held.getValue(player.id) }
                    if (earned.isEmpty()) return@forEach
                    plaquesTonight[player.id] = earned
                    if (player.human) {
                        earned.forEach { notify(player.id, NoticeFrom.VILLAGE_HALL, NoticeKind.PLAQUE_EARNED, it.name) }
                    }
                }
            }

            NightStep.WHOLESALE_RESTOCK -> state = state.copy(
                wholesaleStock = state.wholesaleStock.mapValues { (id, stock) ->
                    val sold = state.wholesaleSoldToday[id] ?: 0
                    Wholesale.drifted(t, state.population, id, stock, sold, state.bumperStockPercent(id))
                },
                wholesaleSoldToday = emptyMap(),
            )

            NightStep.WEATHER_QUEUE -> {
                var forecast = state.forecast.filter { it.date > date }
                var storms = state.storms
                for (day in tomorrow.day..date.day + t.weatherDaysAhead) {
                    val on = GameDate(day)
                    if (forecast.any { it.date == on }) continue
                    // The day's own stream (CTL-850): rain, then the storm, never the game's shared stream.
                    val weatherRandom = SeededRandom(state.weatherSeed(on))
                    val rain = weatherRandom.nextDouble() * 100 < t.rainChancePercent.getValue(on.season)
                    forecast = forecast + Forecast(on, if (rain) Weather.RAIN else Weather.CLEAR)
                    val storm = rollStorm(t, weatherRandom, landsOn = on, announcedOn = date)
                    if (storm != null && storms.none { it.landsOn == on }) storms = storms + storm
                }
                // New storms are announced to everyone, and tomorrow's festival (CTL-858).
                storms.filter { it.announcedOn == date && state.storms.none { old -> old.landsOn == it.landsOn } }
                    .forEach { storm ->
                        state.players.forEach { player ->
                            notify(
                                player.id,
                                NoticeFrom.VILLAGE_HALL,
                                NoticeKind.STORM_WARNING,
                                storm.strength.name,
                                storm.landsOn.day,
                                storm.cropLossPercent,
                            )
                        }
                    }
                if (t.calendarEvents(tomorrow).any { it.kind == EconomyEventKind.FESTIVAL_BOOM }) {
                    val name = Calendar.festivalOn(tomorrow)?.name
                    // The fiesta budget, out of the Fund above its reserve, for tomorrow's festival (CTL-947).
                    val before = state.villageFund
                    state = state.fiestaPaid(tomorrow.day)
                    fiestaPaid = before - state.villageFund
                    if (name != null) {
                        state.players.forEach {
                            notify(it.id, NoticeFrom.VILLAGE_HALL, NoticeKind.FESTIVAL_TOMORROW, name)
                        }
                    }
                }
                // A met villager's birthday the day after tomorrow: the notice arrives on its eve (CTL-862).
                Calendar.birthdaysOn(tomorrow.next()).forEach { villager ->
                    state.players.filter { it.friendshipWith(villager.id).met }.forEach {
                        notify(it.id, NoticeFrom.VILLAGE_HALL, NoticeKind.BIRTHDAY_TOMORROW, villager.id)
                    }
                }
                // A typhoon landing the day after tomorrow: each vehicle owner hears on its eve (CTL-1005).
                storms.filter { it.landsOn == tomorrow.next() && it.harmsVehicles() }.forEach { storm ->
                    state.players.filter { p -> p.vehicles.values.any { !it.leased } }.forEach {
                        notify(
                            it.id,
                            NoticeFrom.VILLAGE_HALL,
                            NoticeKind.VEHICLE_STORM,
                            storm.strength.name,
                            t.hasCarport(it),
                        )
                    }
                }
                // A wedding the day after tomorrow: the notice arrives on its eve (CTL-902).
                state.weddings().filter { it.day == tomorrow.next() }.forEach {
                    notify(
                        it.playerId,
                        NoticeFrom.VILLAGE_HALL,
                        NoticeKind.WEDDING_TOMORROW,
                        it.villagerId,
                        it.place.name,
                    )
                }
                state =
                    state.copy(
                        forecast = forecast.sortedBy {
                            it.date.day
                        },
                        storms = storms.sortedBy { it.landsOn.day },
                    )
            }

            NightStep.SEASON_END -> {
                players { player ->
                    val before = player.savings
                    val renewal = state.livestockPermitRenewal()
                    val renewed = if (newSeason && player.livestockPermit) {
                        player.charge(renewal, unpaidRent = false).flow(MoneyFlow.PERMITS, -renewal)
                    } else {
                        player
                    }
                    renewed.savingsOvernight(t, date).also { interest[player.id] = it.savings - before }
                }
                // The coming season's events, from the world seed and the season (the weather's stream is left as
                // it is, and what the players did never moves them).
                if (newSeason) {
                    val rolled = state.rollEvents(state.eventSeed(tomorrow), date, tomorrow)
                    state = state.copy(economyEvents = state.economyEvents + rolled)
                }
                // The town: prosperity tonight; on a season's first night the ratchet, growth and the wage index.
                val levelBefore = state.townLevel
                state = state.townOvernight(goods)
                if (state.townLevel != levelBefore) {
                    townLevelUp = state.townLevel
                    state.players.filter { it.human }.forEach {
                        notify(it.id, NoticeFrom.VILLAGE_HALL, NoticeKind.TOWN_LEVEL, state.townLevel.name)
                    }
                }
            }
        }
    }

    /**
     * The new day: the summary is kept, the date moves on, a storm lands, the events starting today take effect
     * ([eventStarts]), everyone wakes, rain waters the plots.
     */
    fun morning(): GameState {
        val weather = state.forecast.first { it.date == tomorrow }.weather
        val landfall = state.storms.firstOrNull { it.landsOn == tomorrow }
        val summary = NightSummary(
            night = date,
            players = state.players.map { player ->
                PlayerNight(
                    playerId = player.id,
                    sales = sales.filter { it.playerId == player.id },
                    rent = rent.getValue(player.id),
                    landTax = landTax.getValue(player.id),
                    spoiled = spoiled.getValue(player.id),
                    debt = player.debt,
                    loanPayment = loanPayment.getValue(player.id),
                    interest = interest.getValue(player.id),
                    flows = player.flowsToday,
                    activeMinutes = player.activeMinutesToday,
                    contractSales = contractSales[player.id] ?: 0L,
                    contracts = contractNights[player.id].orEmpty(),
                    insurancePayout = insurancePayout[player.id] ?: 0L,
                    furnitureBoxed = player.id in furnitureBoxed,
                    spouseMovedIn = player.id in spouseMovedIn,
                    childArrived = arrivals[player.id]?.childId,
                    cribBoxed = arrivals[player.id]?.cribBoxed == true,
                    festivalSales = festivalSales.filter { it.playerId == player.id },
                    plaques = plaquesTonight[player.id].orEmpty(),
                    rankUp = ranksTonight[player.id],
                    framesArrived = framesTonight[player.id].orEmpty(),
                    theft = thefts[player.id],
                    sick = sicknesses[player.id],
                    fire = player.id in fires,
                    postPay = postPay[player.id] ?: 0L,
                    helpers = helperNights[player.id],
                    driver = driverNights[player.id],
                    boardTrades = player.boardTradesToday,
                    fuel = fuel[player.id] ?: 0L,
                    lease = lease[player.id] ?: 0L,
                    boundary = boundary[player.id] ?: 0L,
                    vehiclesBroke = vehiclesBroke[player.id].orEmpty(),
                    vehicleArrived = vehiclesArrived[player.id],
                    vehicleDamage = landfall?.let { t.vehicleStormDamage(player, it) }.orEmpty(),
                )
            },
            weatherTomorrow = weather,
            stormWarnings = state.storms.filter { it.announcedOn <= date && it.landsOn > tomorrow },
            landfall = landfall,
            goods = goods,
            news = state.newsTonight(date),
            contest = contest,
            projectFinished = projectFinished,
            election = election,
            councilVote = councilVote,
            newRates = newRates,
            recall = recall,
            fiestaPaid = fiestaPaid,
            photoContest = photoContest,
            readerPhoto = readerPhoto,
            hearing = hearing,
            watchOnDuty = evening.postWorked(Post.WATCH, date.day),
            healthDeskOpen = evening.postWorked(Post.HEALTH_WORKER, date.day),
            townLevelUp = townLevelUp,
            fair = fair,
            pains = pains,
            closures = closures,
        )
        val stormed = if (landfall != null) state.landfall(landfall) else state
        // The rolled or scheduled events starting tomorrow, then the calendar's, each with a seed of its own.
        val starting = stormed.economyEvents.filter { it.startDay == tomorrow.day } + t.calendarEvents(tomorrow)
        val landed = starting.fold(stormed) { s, event -> s.eventStarts(event, s.eventStartSeed(event)) }
        // The Village Fund took in the day's rent, taxes, permits and fees in TOWN_PROJECT (CTL-703, CTL-932).
        return landed.copy(
            date = tomorrow,
            rngState = random.state,
            weather = weather,
            lastNight = summary,
            storms = landed.storms.filter { it.landsOn > tomorrow },
            stormToday = landfall,
            // The terminal line and its passengers are a day's (CTL-1008).
            terminal = Terminal(),
            // The season turns: the Fund book's this season becomes last season (CTL-934).
            fundBook = if (newSeason) landed.fundBook.rolled(tomorrow.day) else landed.fundBook,
            players = landed.players.map { player ->
                // An away player keeps each away night for "While you were away" (CTL-980).
                val awayNight = summary.players.firstOrNull { it.playerId == player.id && it.helpers != null }
                val awayNights = if (awayNight == null) {
                    player.awayNights
                } else {
                    (player.awayNights + awayNight).takeLast(t.helpers.maxAwayDays + 1)
                }
                val rain = weather == Weather.RAIN
                val plots = if (rain) player.plots.map { it.rainedOn() } else player.plots
                player.copy(
                    inbox = (player.inbox + notices[player.id].orEmpty()).takeLast(MAX_NOTICES_KEPT),
                    clock = Clock.DAY_START,
                    plots = plots,
                    bedtime = null,
                    actionsToday = emptyMap(),
                    photoXpToday = 0,
                    shiftsToday = 0,
                    haggle = null,
                    haggleDeals = emptyList(),
                    hagglePromptsToday = 0,
                    mealsToday = 0,
                    boost = null,
                    fishing = player.fishing.copy(castsToday = 0, atSeaUntil = null),
                    awayNights = awayNights,
                    boardTradesToday = emptyList(),
                    tripsToday = emptyList(),
                )
                    .wokenUp(t, player.bedtime)
                    .miningMorning()
                    .ledgerOvernight(newSeason)
            },
        )
    }

    private fun players(change: (Player) -> Player) {
        state = state.copy(players = state.players.map(change))
    }
}

/**
 * The morning after [bedtime]: full stamina after a night that started before midnight, less after a late one,
 * and a pending wake choice (stamina 0) after passing out. No bedtime (a night forced on a player still awake)
 * counts as passing out at 02:00.
 */
private fun Player.wokenUp(t: Tunables, bedtime: Bedtime?): Player = when {
    bedtime == null || bedtime.passedOut -> copy(stamina = 0, mustChooseWake = true)
    bedtime.at.isAfterMidnight -> copy(stamina = minOf(t.lateSleepStamina, maxStamina(t)))
    else -> copy(stamina = maxStamina(t))
}

/**
 * Charges [amount] from cash; the part cash can't cover becomes debt. For rent ([unpaidRent]) it also counts as an
 * unpaid night towards suspending the stall.
 */
internal fun Player.charge(amount: Long, unpaidRent: Boolean = true): Player {
    if (amount <= 0) return this
    val paid = minOf(cash.coerceAtLeast(0), amount)
    val unpaid = amount - paid
    if (unpaid == 0L) return copy(cash = cash - paid)
    val nights = if (unpaidRent) unpaidRentDays + 1 else unpaidRentDays
    return copy(cash = cash - paid, debt = debt + unpaid, unpaidRentDays = nights)
}

/** The day's ledger is in the [NightSummary]; a new day starts at 0, and a new season moves the season's totals. */
private fun Player.ledgerOvernight(newSeason: Boolean): Player = copy(
    flowsToday = emptyMap(),
    activeMinutesToday = 0,
    flowsSeason = if (newSeason) emptyMap() else flowsSeason,
    lastSeasonFlows = if (newSeason) flowsSeason else lastSeasonFlows,
)
