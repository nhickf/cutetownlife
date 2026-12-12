package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import kotlinx.serialization.Serializable

/**
 * A player's rank by net worth (CTL-994, the design doc's Endgame): the highest reached, never lost
 * ([Player.rank]). The pesos each needs are [TownTunables.rankPesos], fixed milestones never inflated.
 */
@Serializable
enum class Rank {
    NEWCOMER,
    KNOWN_AT_MARKET,
    ENTREPRENEUR,
    VILLAGE_TYCOON,
}

/**
 * The growing town's numbers (CTL-994 on, sprint 25), nested at [GovernmentTunables.town] since the Tunables
 * constructor has no slot left. [rankPesos]: the net worth each [Rank] needs (fixed pesos, never inflated).
 * Town levels (CTL-995, [townLevelReached]): a Town needs [townPopulation] residents and [townProjects] built, a City
 * [cityPopulation] and [cityLegacyProjects] legacy projects ([ProjectSpec.legacy]) built; [growthPacePercent] multiplies
 * the season's growth by [GameState.growthPace]; [townJobStarts] are the town jobs' start times ([Job.townLevel]), apart
 * from [Tunables.shiftStarts] so the brains never see them.
 */
@Serializable
data class TownTunables(
    val rankPesos: Map<Rank, Long> = DEFAULT_RANK_PESOS,
    val townPopulation: Int = 300,
    val townProjects: List<TownProject> = DEFAULT_TOWN_PROJECTS,
    val cityPopulation: Int = 1_000,
    val cityLegacyProjects: Int = 3,
    val growthPacePercent: Map<GrowthPace, Int> = DEFAULT_GROWTH_PACE_PERCENT,
    val townJobStarts: Map<Job, List<Clock>> = DEFAULT_TOWN_JOB_STARTS,
    /** Each built legacy project adds this many percent to every day's demand (CTL-997: more visitors). */
    val legacyDemandPercent: Int = 2,
    /** The legacy projects open from Town level and this year on (CTL-997). */
    val legacyFromYear: Int = 2,
    /** The regional fair's day of Cool (CTL-998); entries are taken on the days before it. */
    val regionalFairDay: Int = 20,
    /** The score of the villager's entry the village sends to a category nobody entered (CTL-998). */
    val fairVillagerScore: Int = 50,
    /** The villager whose entry the village sends to each category nobody entered (CTL-998). */
    val fairVillagers: Map<FairCategory, String> = DEFAULT_FAIR_VILLAGERS,
    /** The AI villages' fair scores, from [fairAiScoreMin] to [fairAiScoreMax] (CTL-998). */
    val fairAiScoreMin: Int = 40,
    val fairAiScoreMax: Int = 90,
    /** What a category won pays into the Village Fund (CTL-998, [FundLine.FAIR_PRIZE]). */
    val fairPrizePesos: Long = 2_000,
    /** The reputation a player's winning entry earns (CTL-998). */
    val fairReputation: Int = 3,
    /** A win adds this many percent to every day's demand (CTL-998: more visitors) for [fairDemandDays] days. */
    val fairDemandPercent: Int = 5,
    val fairDemandDays: Int = 112,
    /**
     * The prize animal's score (CTL-1028, [animalFairScore]): [fairAnimalBase] + happiness × [fairHappinessPermille] ÷
     * 1,000 (30..90), + [fairFedBonus] when it ate yesterday and today.
     */
    val fairAnimalBase: Int = 30,
    val fairHappinessPermille: Int = 600,
    val fairFedBonus: Int = 10,
    /**
     * The best stall's score (CTL-1028, [stallFairScore]): [fairStallBase] + [fairRegularPoints] a regular + the units
     * sold yesterday ÷ [fairUnitsPerPoint], at most [fairStallMax].
     */
    val fairStallBase: Int = 30,
    val fairRegularPoints: Int = 2,
    val fairUnitsPerPoint: Int = 5,
    val fairStallMax: Int = 100,
    /** The places beyond the village and how to get there (CTL-1000, D-1501; [routeOpen]). */
    val routes: Map<Route, RouteSpec> = DEFAULT_ROUTES,
    /** The vehicles' numbers (CTL-1001, D-1502): the bicycle's price, wear, trip times and carry. */
    val vehicles: VehicleTunables = VehicleTunables(),
    /** Growing pains at City level (CTL-1024, D-1504): the host's switch, rising costs, traffic and pollution. */
    val pains: GrowingPainsTunables = GrowingPainsTunables(),
    /** Building upkeep and closures (CTL-1030, D-1504): the switch, the weekly share and the buildings that pay it. */
    val upkeep: UpkeepTunables = UpkeepTunables(),
    /**
     * The Town's police and firefighters (CTL-1032, D-1504): from [TownLevel.TOWN] the night's theft chance is taken ×
     * [policeTheftPercent] and the kitchen fire's × [firefighterFirePercent] (rounded down, after LOW's halving).
     */
    val policeTheftPercent: Int = 50,
    val firefighterFirePercent: Int = 50,
) {
    /** The percent [pace] multiplies the season's growth by; 100 for a pace missing from [growthPacePercent]. */
    fun pacePercent(pace: GrowthPace): Int = growthPacePercent[pace] ?: 100

    /** The net worth [rank] needs; a rank missing from [rankPesos] is never reached (NEWCOMER needs 0). */
    fun pesosFor(rank: Rank): Long? = rankPesos[rank] ?: if (rank == Rank.NEWCOMER) 0L else null

    /** The highest rank [netWorth] reaches. */
    fun rankFor(netWorth: Long): Rank =
        Rank.entries.lastOrNull { rank -> pesosFor(rank)?.let { netWorth >= it } == true } ?: Rank.NEWCOMER

    companion object {
        val DEFAULT_RANK_PESOS: Map<Rank, Long> = mapOf(
            Rank.NEWCOMER to 0L,
            Rank.KNOWN_AT_MARKET to 50_000L,
            Rank.ENTREPRENEUR to 250_000L,
            Rank.VILLAGE_TYCOON to 1_000_000L,
        )

        /** The three projects a Town needs (D-1504, the design doc's Town growth): road, public school, health center. */
        val DEFAULT_TOWN_PROJECTS: List<TownProject> =
            listOf(TownProject.QUARRY_ROAD, TownProject.PUBLIC_SCHOOL, TownProject.HEALTH_CENTER)

        val DEFAULT_GROWTH_PACE_PERCENT: Map<GrowthPace, Int> = mapOf(
            GrowthPace.SLOW to 50,
            GrowthPace.NORMAL to 100,
            GrowthPace.FAST to 150,
        )

        /**
         * Grandma Pilar brings a crop, Mel a dish (CTL-998), Carmen an animal and Rudy his stall (CTL-1028) when no
         * player entered.
         */
        val DEFAULT_FAIR_VILLAGERS: Map<FairCategory, String> = mapOf(
            FairCategory.CROP to "pilar",
            FairCategory.DISH to "mel",
            FairCategory.ANIMAL to "carmen",
            FairCategory.STALL to "rudy",
        )

        /**
         * The restaurant at 11:00 or 17:00, the repair shop at 08:00 or 13:00 (CTL-995), the barber shop at 09:00 or
         * 14:00 (CTL-1032).
         */
        val DEFAULT_TOWN_JOB_STARTS: Map<Job, List<Clock>> = mapOf(
            Job.RESTAURANT to listOf(Clock.at(11, 0), Clock.at(17, 0)),
            Job.REPAIR_SHOP to listOf(Clock.at(8, 0), Clock.at(13, 0)),
            Job.BARBER_SHOP to listOf(Clock.at(9, 0), Clock.at(14, 0)),
        )
    }
}

/**
 * Lifts each player's [Player.rank] to the highest its net worth reaches now ([GameState.netWorth]); a rank is never
 * lowered. Run at the end of each night, before [plaquesEarned] (the Tycoon plaque reads it). Returns the new state
 * and each player id whose rank rose tonight with the rank reached (the highest, when two were crossed at once).
 */
internal fun GameState.ranksReached(): Pair<GameState, Map<String, Rank>> {
    val town = tunables.government.town
    val ups = mutableMapOf<String, Rank>()
    val next = copy(
        players = players.map { player ->
            val reached = town.rankFor(netWorth(player.id))
            if (reached > player.rank) {
                ups[player.id] = reached
                player.copy(rank = reached)
            } else {
                player
            }
        },
    )
    return next to ups
}
