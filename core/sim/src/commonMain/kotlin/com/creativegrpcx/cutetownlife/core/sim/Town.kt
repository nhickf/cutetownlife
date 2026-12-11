package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlinx.serialization.Serializable

/** [a] ÷ [b] rounded half up, for non-negative whole numbers. */
internal fun roundDiv(a: Long, b: Long): Long = (2 * a + b) / (2 * b)

/**
 * The village's demand for [itemId] per resident per day, in thousandths of a unit: the demand table
 * ([Tunables.villageDemand]) ÷ [Tunables.basePopulation], rounded half up, so the base population gives the table.
 */
fun Tunables.demandPerResidentMilli(itemId: String): Long =
    roundDiv(villageDemand.getValue(itemId) * 1_000, basePopulation.toLong())

/**
 * The village's daily demand for [itemId] at [population] residents: the table's demand per resident × population,
 * rounded half up once (so 300 residents give exactly 2.5× the table, 25 kg giving 63).
 */
fun Tunables.dailyDemand(itemId: String, population: Int): Long =
    roundDiv(villageDemand.getValue(itemId) * population, basePopulation.toLong())

/** Today's daily demand for [itemId], from the world's [GameState.population]. */
fun GameState.dailyDemand(itemId: String): Long = tunables.dailyDemand(itemId, population)

/** The size factor (Design Review M7) as a number: [GameState.sizeFactorThirds] ÷ 3. */
val GameState.sizeFactor: Double get() = sizeFactorThirds / 3.0

/** The size factor, in thirds, for [humans] active humans: (humans + 2) ÷ 3, at least 1.0. */
fun sizeFactorThirds(humans: Int): Int = maxOf(3, humans + 2)

/** A village's starting population at a size factor of [thirds] ÷ 3: base × factor, rounded half up (1 → 120, 8 → 400). */
fun Tunables.startingPopulation(thirds: Int): Int = roundDiv(basePopulation.toLong() * thirds, 3).toInt()

/** The village's population ceiling: 300 × the size factor, rounded half up (1 → 300, 8 → 1,000). */
val GameState.villageCeiling: Int get() = roundDiv(
    tunables.villageCeilingPerFactor.toLong() * sizeFactorThirds,
    3,
).toInt()

/** The town's ceiling (1,000 × the size factor): the population's cap from [TownLevel.TOWN] (CTL-995). */
val GameState.townCeiling: Int get() = roundDiv(tunables.townCeilingPerFactor.toLong() * sizeFactorThirds, 3).toInt()

/** The city's ceiling (3,000 × the size factor): the population's cap at [TownLevel.CITY] (CTL-995). */
val GameState.cityCeiling: Int get() = roundDiv(tunables.cityCeilingPerFactor.toLong() * sizeFactorThirds, 3).toInt()

/**
 * The world sized for the [humans] it starts with (Design Review M7): the size factor, the starting population and
 * the wholesale market's opening stock for that population. Neighbors never count.
 */
fun GameState.sizedFor(humans: Int): GameState {
    val thirds = sizeFactorThirds(humans)
    val population = tunables.startingPopulation(thirds)
    return copy(
        sizeFactorThirds = thirds,
        population = population,
        wholesaleStock = Wholesale.openingStock(tunables, population),
    )
}

/**
 * The town wage index in thousandths (Design Review M1): 1000 × √(population ÷ the starting population at today's size
 * factor), rounded half up, never below 1000; then × the inflation so far ([GameState.priceIndexPermille], E3).
 */
fun GameState.wageIndex(): Int {
    val start = tunables.startingPopulation(sizeFactorThirds)
    val index = (GameState.WAGE_INDEX_BASE * sqrt(population.toDouble() / start)).roundToInt()
    return inflated(maxOf(GameState.WAGE_INDEX_BASE, index).toLong()).toInt()
}

/**
 * Tonight's prosperity (0–100), four parts of 25: goods at fair prices (the share of [goods] whose day price is
 * within 0.85–1.15× base), jobs filled, no unpaid debts (the share of players without debt) and no storm damage
 * left unrepaired.
 */
fun GameState.prosperityTonight(goods: List<GoodDay>): Int {
    val t = tunables
    val fair = goods.count { good ->
        val ratio = good.price * 100 / Catalog.item(good.itemId).basePrice
        ratio >= t.fairPriceLowPercent && ratio <= t.fairPriceHighPercent
    }
    val fairPart = if (goods.isEmpty()) 25.0 else 25.0 * fair / goods.size
    // Jobs filled: full until job vacancies exist (they come with the town's employers).
    val jobsPart = 25.0
    val debtFree = if (players.isEmpty()) 25.0 else 25.0 * players.count { it.debt == 0L } / players.size
    // Storm damage left unrepaired: none until repairs exist (they come with town projects).
    val repairsPart = 25.0
    return (fairPart + jobsPart + debtFree + repairsPart).roundToInt()
}

/**
 * The town's part of the night ([NightStep.SEASON_END]). On a season's first night, for the season before: the size
 * factor ratchets up to what the humans active in the last [Tunables.activeHumanDays] days give (population and
 * ceilings follow), the population grows with the season's average prosperity, and the wage index is set. Then the
 * settlement may go up a level ([townLevelReached], CTL-995) and tonight's prosperity ([prosperityTonight]) is counted
 * towards the season's average.
 */
internal fun GameState.townOvernight(goods: List<GoodDay>): GameState {
    var state = this
    if (date.dayOfSeason == 1) {
        state = state.ratcheted().grown().let { it.copy(wageIndexPermille = it.wageIndex()) }
            .copy(prosperitySum = 0, prosperityNights = 0)
    }
    // Town levels (CTL-995): after the season's growth, one level a night when its conditions hold.
    state = state.townLevelReached().first
    val tonight = state.prosperityTonight(goods)
    return state.copy(
        prosperity = tonight,
        prosperitySum = state.prosperitySum + tonight,
        prosperityNights = state.prosperityNights + 1,
    )
}

/** The humans who acted in the last [Tunables.activeHumanDays] days, as of today. */
fun GameState.activeHumans(): Int =
    players.count { it.human && it.lastActiveDay > 0 && date.day - it.lastActiveDay < tunables.activeHumanDays }

/** The ratchet: a bigger factor from today's active humans raises it, and the population with it; it never falls. */
private fun GameState.ratcheted(): GameState {
    val thirds = sizeFactorThirds(activeHumans())
    if (thirds <= sizeFactorThirds) return this
    val population = roundDiv(population.toLong() * thirds, sizeFactorThirds.toLong()).toInt()
    return copy(sizeFactorThirds = thirds, population = population)
}

/**
 * Natural growth for the season just ended: 1% at prosperity 70 to 3% at 100, rounded down, then × the growth pace's
 * percent (CTL-995, rounded half up; 100 at NORMAL), capped at the level's [populationCeiling]; never down.
 */
private fun GameState.grown(): GameState {
    if (prosperityNights == 0) return this
    val average = (prosperitySum / prosperityNights).toInt()
    val t = tunables
    if (average < t.growthProsperityMin) return this
    val span = 100 - t.growthProsperityMin
    val permille =
        t.growthMinPermille + (t.growthMaxPermille - t.growthMinPermille) * (average - t.growthProsperityMin) / span
    val season = population.toLong() * permille / 1_000
    val residents = roundDiv(season * t.government.town.pacePercent(growthPace), 100)
    return copy(population = minOf(population + residents.toInt(), maxOf(population, populationCeiling)))
}

/** A finished town project's size (Design Review M8: the jumps). */
@Serializable
enum class ProjectSize { SMALL, MEDIUM, BIG }

/**
 * A finished project's population jump: +10 / +20 / +40 residents × the size factor (rounded half up), capped at the
 * level's ceiling ([populationCeiling]). The AI Chief's projects call it ([projectOvernight], CTL-932); scenarios
 * schedule it too.
 */
fun GameState.completeProject(size: ProjectSize): GameState {
    val t = tunables
    val perFactor = when (size) {
        ProjectSize.SMALL -> t.smallProjectResidents
        ProjectSize.MEDIUM -> t.mediumProjectResidents
        ProjectSize.BIG -> t.bigProjectResidents
    }
    val residents = roundDiv(perFactor.toLong() * sizeFactorThirds, 3).toInt()
    return copy(population = minOf(population + residents, maxOf(population, populationCeiling)))
}

/**
 * A player joining the world this morning ([player] with its role's starter kit): it gets
 * [Tunables.joinGrantPercent] of the median net worth of the players already here, at most
 * [Tunables.joinGrantMax], as cash ([MoneyFlow.JOIN_GRANT]). It acts from today, as a human or a neighbor
 * ([Player.human]).
 */
fun GameState.join(player: Player): GameState {
    require(players.none { it.id == player.id }) { "player ${player.id} is already in the world" }
    val worths = players.map { netWorth(it.id) }.sorted()
    val median = when {
        worths.isEmpty() -> 0L
        worths.size % 2 == 1 -> worths[worths.size / 2]
        else -> (worths[worths.size / 2 - 1] + worths[worths.size / 2]) / 2
    }
    val grant = (median.coerceAtLeast(0) * tunables.joinGrantPercent / 100).coerceAtMost(tunables.joinGrantMax)
    val joined = player.copy(cash = player.cash + grant, joinedDay = date.day).flow(MoneyFlow.JOIN_GRANT, grant)
    return copy(players = players + joined)
}
