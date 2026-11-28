package com.creativegrpcx.cutetownlife.core.ai

import com.creativegrpcx.cutetownlife.core.model.Item
import com.creativegrpcx.cutetownlife.core.model.Season
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Balance
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Plot
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.SOLO_PLAYER_ID
import com.creativegrpcx.cutetownlife.core.sim.Skill
import com.creativegrpcx.cutetownlife.core.sim.StormStrength
import com.creativegrpcx.cutetownlife.core.sim.Tunables
import com.creativegrpcx.cutetownlife.core.sim.Wholesale
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.growDays
import com.creativegrpcx.cutetownlife.core.sim.level
import com.creativegrpcx.cutetownlife.core.sim.marketClosedByStorm
import com.creativegrpcx.cutetownlife.core.sim.stormWarnings
import com.creativegrpcx.cutetownlife.core.sim.yieldUnits

/**
 * A farmer with the starting 4 plots. Every morning it harvests what is ready, sells the whole harvest at the
 * wholesale market (before 08:00, so no late hours), replants empty plots with the best crop for the season and
 * waters every plot the rain hasn't. When a typhoon or super typhoon is announced for tomorrow, a careful or greedy
 * farmer first harvests early every crop far enough along (Design Review B8).
 */
class FarmerBrain(table: GameTable, playerId: String, style: Style = Style.CAREFUL, styleSeed: Int = 0) :
    Brain(table, playerId, style, styleSeed) {
    constructor(seed: Int) : this(Table(GameState.newFarmer(seed)), SOLO_PLAYER_ID)

    override val name = "Farmer"

    override fun planDay() {
        player.plots.forEachIndexed { i, plot -> if (plot is Plot.Ready) act(Action.Harvest(i)) }
        if (typhoonTomorrow() && (style == Style.CAREFUL || style == Style.GREEDY)) {
            val t = state.tunables
            player.plots.forEachIndexed { i, plot ->
                if (plot is Plot.Growing && plot.daysGrown * 100 / plot.daysNeeded >= t.earlyHarvestMinGrowthPercent) {
                    act(Action.EarlyHarvest(i))
                }
            }
        }
        // A super typhoon closes the market: the harvest waits for tomorrow.
        if (!state.marketClosedByStorm) {
            player.inventory.totals.forEach { (itemId, units) ->
                if (itemId in Wholesale.goods(state.tunables)) act(Action.SellWholesale(itemId, units))
            }
        }
        val crop =
            bestCrop(state.date.season, player.role, player.level(Skill.FARMING), state.tunables, state.population)
        player.plots.forEachIndexed { i, plot -> if (plot == Plot.Empty) act(Action.Plant(i, crop.id)) }
        player.plots.forEachIndexed { i, plot ->
            if (plot is Plot.Growing && !plot.wateredToday) act(Action.Water(i))
        }
    }

    /** True when a typhoon or super typhoon is announced to land tomorrow morning. */
    private fun typhoonTomorrow(): Boolean = state.stormWarnings.any {
        it.landsOn == state.date.next() &&
            (it.strength == StormStrength.TYPHOON || it.strength == StormStrength.SUPER_TYPHOON)
    }

    companion object {
        /**
         * The crop with the most wholesale pesos per plot-day in [season]: yield at the normal-stock sell price,
         * less the seed pack, over the days needed (eggplant's regrow counted). In-season crops win when there are
         * any, because off-season yields and days are worse; Typhoon has none, so it picks the best off-season one.
         * Only crops the farmer can plant at [farmingLevel] and the wholesale market trades count.
         */
        fun bestCrop(
            season: Season,
            role: Role?,
            farmingLevel: Int = 1,
            tunables: Tunables = Balance.DEFAULT,
            population: Int = tunables.basePopulation,
        ): Item = Catalog.crops.filter { crop ->
            crop.id in Wholesale.goods(tunables) && crop.crop!!.farmingLevel <= farmingLevel
        }.maxBy { crop ->
            val info = crop.crop!!
            val days = tunables.growDays(crop, season, role)
            val harvests = 1 + info.regrows
            val totalDays = days + info.regrows * ((days + 1) / 2)
            val price = Wholesale.sellPrice(
                tunables,
                population,
                crop.id,
                Wholesale.normalStock(tunables, population, crop.id),
            )
            (price * tunables.yieldUnits(crop, season) * harvests - info.seedPrice) / totalDays
        }
    }
}
