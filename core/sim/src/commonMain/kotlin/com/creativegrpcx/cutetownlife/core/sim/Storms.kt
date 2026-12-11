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

    /**
     * Field crops lose 70% (Design Review B8: at most 70%), animals −40 happiness and produce nothing that day (PO,
     * 2026-12-05), the market is closed that day.
     */
    SUPER_TYPHOON,
}

/**
 * A storm rolled at night: it lands on [landsOn] and is announced on the night of [announcedOn], when it was rolled
 * ([Tunables.weatherDaysAhead] days before the morning it lands, fewer in a game's first days). [cropLossPercent]
 * is the yield it takes from crops still in the field (100 would destroy them; a super typhoon takes at most 70).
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
 * The storm roll for the morning of [landsOn], made with that day's weather on the night of [announcedOn] (Design
 * Review B3: announced as soon as it's rolled). The chance comes from [landsOn]'s season
 * ([Tunables.stormTenthsPerSeason]); a day has at most one storm, and its crop loss is rolled now.
 */
internal fun rollStorm(t: Tunables, random: SeededRandom, landsOn: GameDate, announcedOn: GameDate): Storm? {
    val odds = t.stormTenthsPerSeason[landsOn.season].orEmpty()
    var roll = random.nextDouble() * GameDate.DAYS_PER_SEASON * 10
    val strength = StormStrength.entries.firstOrNull { strength ->
        val tenths = odds[strength] ?: 0
        (roll < tenths).also { roll -= tenths }
    } ?: return null
    val loss = t.stormCropLossPercent.getValue(strength)
    return Storm(
        strength = strength,
        landsOn = landsOn,
        announcedOn = announcedOn,
        cropLossPercent = random.nextInt(loss.from, loss.to + 1),
    )
}

/**
 * Landfall of [storm] on the morning it lands: crops still in the field lose yield (or are destroyed; an insured
 * player's lost kg become a claim, [stormClaim]), animals
 * lose happiness, and a typhoon takes 30% of the wholesale market's vegetable stock. Today's buyers and the market's
 * hours follow from [GameState.stormToday].
 */
internal fun GameState.landfall(storm: Storm): GameState {
    val happiness = tunables.stormHappiness.getValue(storm.strength)
    val stock = if (storm.strength == StormStrength.TYPHOON) {
        wholesaleStock.mapValues { (id, units) ->
            if (Catalog.item(id).category == ItemCategory.CROP) {
                (units * tunables.typhoonVegetableStockPercent + 50) / 100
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
            val plots = player.plots.map { it.hitBy(storm.cropLossPercent) }
            // An insured player's lost kg wait for tonight's payout (CTL-843).
            val claim = player.stormClaim(storm, plots)
            // Vehicles not under a carport lose condition in a typhoon (CTL-1005).
            tunables.withStormDamage(player, storm).copy(
                plots = plots,
                insuranceClaim = if (claim.isEmpty()) player.insuranceClaim else claim,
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
