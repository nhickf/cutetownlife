package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.ItemCategory
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import kotlinx.serialization.Serializable

/** How hard a storm hits on landfall (the design doc's table). */
@Serializable
enum class StormStrength {
    /** Field crops lose 10–15% of their yield, animals −10 happiness, stall buyers −20% that day. */
    STORM,

    /** Field crops lose 30–50%, animals produce nothing that day, wholesale vegetable stock −30%. */
    TYPHOON,

    /** Field crops are destroyed, animals −40 happiness, the market is closed that day. */
    SUPER_TYPHOON,
}

/**
 * A storm rolled at night: it lands on [landsOn] and is announced on the night of [announcedOn], 2–3 days before
 * the morning it lands. [cropLossPercent] is the yield it takes from crops still in the field (100: destroyed).
 */
@Serializable
data class Storm(
    val strength: StormStrength,
    val landsOn: GameDate,
    val announcedOn: GameDate,
    val cropLossPercent: Int,
)

/** The storms already announced (as of this morning) and still to land, soonest first: what the UI shows. */
val GameState.stormWarnings: List<Storm> get() = storms.filter { it.announcedOn < date }

/** True when a super typhoon has closed the market today (stalls and the wholesale market). */
val GameState.marketClosedByStorm: Boolean get() = stormToday?.strength == StormStrength.SUPER_TYPHOON

/**
 * Tonight's storm roll, after the weather: one roll for the landing day [Balance.STORM_MAX_LEAD_DAYS] after
 * [tomorrow], by that day's season ([Balance.STORM_TENTHS_PER_SEASON]). A storm that forms is announced tonight or
 * the next night (2–3 days ahead) and gets its crop loss now. Every landing day is rolled exactly once.
 */
internal fun rollStorm(random: SeededRandom, tomorrow: GameDate): Storm? {
    val landsOn = GameDate(tomorrow.day + Balance.STORM_MAX_LEAD_DAYS)
    val odds = Balance.STORM_TENTHS_PER_SEASON[landsOn.season].orEmpty()
    var roll = random.nextDouble() * GameDate.DAYS_PER_SEASON * 10
    val strength = StormStrength.entries.firstOrNull { strength ->
        val tenths = odds[strength] ?: 0
        (roll < tenths).also { roll -= tenths }
    } ?: return null
    val lead = random.nextInt(Balance.STORM_MIN_LEAD_DAYS, Balance.STORM_MAX_LEAD_DAYS + 1)
    val loss = Balance.STORM_CROP_LOSS_PERCENT.getValue(strength)
    return Storm(
        strength = strength,
        landsOn = landsOn,
        announcedOn = GameDate(landsOn.day - lead - 1),
        cropLossPercent = random.nextInt(loss.first, loss.last + 1),
    )
}

/**
 * Landfall of [storm] on the morning it lands: crops still in the field lose yield (or are destroyed), animals
 * lose happiness, and a typhoon takes 30% of the wholesale market's vegetable stock. Today's buyers and the market's
 * hours follow from [GameState.stormToday].
 */
internal fun GameState.landfall(storm: Storm): GameState {
    val happiness = Balance.STORM_HAPPINESS.getValue(storm.strength)
    val stock = if (storm.strength == StormStrength.TYPHOON) {
        wholesaleStock.mapValues { (id, units) ->
            if (Catalog.item(id).category == ItemCategory.CROP) {
                (units * Balance.TYPHOON_VEGETABLE_STOCK_PERCENT + 50) / 100
            } else {
                units
            }
        }
    } else {
        wholesaleStock
    }
    return copy(
        wholesaleStock = stock,
        players = players.map { player ->
            player.copy(
                plots = player.plots.map { it.hitBy(storm.cropLossPercent) },
                animals = player.animals.map {
                    it.copy(happiness = (it.happiness + happiness).coerceIn(0, Balance.MAX_HAPPINESS))
                },
            )
        },
    )
}

/** A crop in the field keeps (100 − [lossPercent])% of its yield, rounded half up; at 100% the plot is cleared. */
private fun Plot.hitBy(lossPercent: Int): Plot {
    if (this == Plot.Empty || lossPercent <= 0) return this
    if (lossPercent >= 100) return Plot.Empty
    val keep = 100 - lossPercent
    return when (this) {
        is Plot.Growing -> copy(yieldUnits = (yieldUnits * keep + 50) / 100)
        is Plot.Ready -> copy(yieldUnits = (yieldUnits * keep + 50) / 100)
        Plot.Empty -> this
    }
}
