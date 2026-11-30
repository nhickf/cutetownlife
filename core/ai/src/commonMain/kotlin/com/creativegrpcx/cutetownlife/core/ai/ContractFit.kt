package com.creativegrpcx.cutetownlife.core.ai

import com.creativegrpcx.cutetownlife.core.model.Season
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Wholesale
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.growDays
import com.creativegrpcx.cutetownlife.core.sim.seedPrice
import com.creativegrpcx.cutetownlife.core.sim.wholesaleSellFactor
import com.creativegrpcx.cutetownlife.core.sim.yieldUnits

/**
 * How a contract's kg grow: a crop takes [grow] days and a harvest covers [every] nights (its grow days, or its shelf
 * life when the crop keeps less long), so [groups] plantings of [group] plots each, [every] days apart, keep the
 * deliveries going: [plots] in all.
 */
internal class Supply(val grow: Int, val every: Int, val group: Int, val groups: Int) {
    val plots: Int get() = group * groups
}

/** How [kgPerDay] of crop [itemId] a night grow in [season] for a player of [role] ([Supply]). */
internal fun GameState.contractSupply(itemId: String, kgPerDay: Long, season: Season, role: Role?): Supply {
    val t = tunables
    val crop = Catalog.item(itemId)
    val grow = t.growDays(crop, season, role)
    val every = minOf(grow, crop.shelfDays ?: grow).coerceAtLeast(1)
    val perPlot = t.yieldUnits(crop, season).coerceAtLeast(1)
    val group = ((kgPerDay * every + perPlot - 1) / perPlot).toInt()
    return Supply(grow, every, group, (grow + every - 1) / every)
}

/** What a seller gets a unit for [itemId] at the wholesale market now (the day's event prices included). */
internal fun GameState.wholesaleSellQuote(itemId: String): Double = Wholesale.sellPrice(
    tunables,
    population,
    itemId,
    wholesaleStock.getValue(itemId),
    wholesaleSellFactor(itemId),
)

/**
 * What a contract for [kgPerDay] of [itemId] a night at [price] earns a plot-day grown as [supply] in [season]: its kg
 * at its price, the rest of the harvest wholesale, less the seeds.
 */
internal fun GameState.contractPlotDayPesos(
    itemId: String,
    kgPerDay: Long,
    price: Long,
    supply: Supply,
    season: Season,
): Double {
    val crop = Catalog.item(itemId)
    val harvest = supply.plots * tunables.yieldUnits(crop, season).toDouble()
    val sold = minOf(harvest, kgPerDay * supply.grow.toDouble())
    val pesos = sold * price + (harvest - sold) * wholesaleSellQuote(itemId) - supply.plots * seedPrice(itemId)
    return pesos / (supply.plots * supply.grow)
}

/**
 * Whether a contract for [kgPerDay] of [itemId] a night at [price], grown as [supply], earns a farmer of
 * [farmingLevel] at least as much a plot-day, at today's wholesale quotes and [season]'s yields, as that season's best
 * crop sold wholesale ([FarmerBrain.bestCrop]). The test a farmer signs by (CTL-513) and a vendor offers by (CTL-516).
 */
internal fun GameState.contractPaysBetter(
    itemId: String,
    kgPerDay: Long,
    price: Long,
    supply: Supply,
    season: Season,
    role: Role?,
    farmingLevel: Int,
): Boolean {
    val t = tunables
    val best = FarmerBrain.bestCrop(season, role, farmingLevel, t, population)
    val bestPesos = wholesaleSellQuote(best.id) * t.yieldUnits(best, season) - seedPrice(best.id)
    return contractPlotDayPesos(itemId, kgPerDay, price, supply, season) >= bestPesos / t.growDays(best, season, role)
}
