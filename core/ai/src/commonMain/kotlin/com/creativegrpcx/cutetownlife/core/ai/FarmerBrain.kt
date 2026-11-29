package com.creativegrpcx.cutetownlife.core.ai

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Item
import com.creativegrpcx.cutetownlife.core.model.Season
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Balance
import com.creativegrpcx.cutetownlife.core.sim.Difficulty
import com.creativegrpcx.cutetownlife.core.sim.EconomyEventKind
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.MoneyFlow
import com.creativegrpcx.cutetownlife.core.sim.OrderSide
import com.creativegrpcx.cutetownlife.core.sim.Plot
import com.creativegrpcx.cutetownlife.core.sim.Quality
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.SOLO_PLAYER_ID
import com.creativegrpcx.cutetownlife.core.sim.Skill
import com.creativegrpcx.cutetownlife.core.sim.StormStrength
import com.creativegrpcx.cutetownlife.core.sim.Tunables
import com.creativegrpcx.cutetownlife.core.sim.Wholesale
import com.creativegrpcx.cutetownlife.core.sim.boardFee
import com.creativegrpcx.cutetownlife.core.sim.boardOrders
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.eventsAhead
import com.creativegrpcx.cutetownlife.core.sim.eventsToday
import com.creativegrpcx.cutetownlife.core.sim.growDays
import com.creativegrpcx.cutetownlife.core.sim.level
import com.creativegrpcx.cutetownlife.core.sim.marketClosedByStorm
import com.creativegrpcx.cutetownlife.core.sim.plotCap
import com.creativegrpcx.cutetownlife.core.sim.seedPrice
import com.creativegrpcx.cutetownlife.core.sim.stormWarnings
import com.creativegrpcx.cutetownlife.core.sim.wholesaleMidPrice
import com.creativegrpcx.cutetownlife.core.sim.yieldUnits

/**
 * A farmer with the starting 4 plots. Every morning it harvests what is ready, sells the whole harvest at the
 * wholesale market (before 08:00, so no late hours), replants empty plots with the best crop for the season and
 * waters every plot the rain hasn't. When a typhoon or super typhoon is announced for tomorrow, a careful or greedy
 * farmer first harvests early every crop far enough along (Design Review B8). Economy events (Design Review E3): in
 * its one rule: while a conflict overseas is announced or running it plants rice on half its empty plots (rounded
 * up), when it may plant rice. The marketplace board (Design Review E4, CTL-408): part of today's harvest goes up as
 * a sell order at the middle of the wholesale quotes ([wholesaleMidPrice]) for [Tunables.brainOrderDays] days, as
 * much as the vendors sold of it yesterday ([sellHarvest]); what comes back unsold is sold wholesale the next morning.
 * With [Tunables.brainOrderDays] 0 it posts nothing (CTL-409: the board switched off for a run).
 */
class FarmerBrain(
    table: GameTable,
    playerId: String,
    style: Style = Style.CAREFUL,
    styleSeed: Int = 0,
    difficulty: Difficulty? = null,
) : Brain(table, playerId, style, styleSeed, difficulty) {
    constructor(seed: Int) : this(Table(GameState.newFarmer(seed)), SOLO_PLAYER_ID)

    override val name = "Farmer"

    override fun planDay() {
        noteYesterdaysPlotProfit()
        player.plots.forEachIndexed { i, plot -> if (plot is Plot.Ready) act(Action.Harvest(i)) }
        if (typhoonTomorrow() && (style == Style.CAREFUL || style == Style.GREEDY)) {
            val t = state.tunables
            player.plots.forEachIndexed { i, plot ->
                if (plot is Plot.Growing && plot.daysGrown * 100 / plot.daysNeeded >= t.earlyHarvestMinGrowthPercent) {
                    act(Action.EarlyHarvest(i))
                }
            }
        }
        val crop =
            bestCrop(state.date.season, player.role, player.level(Skill.FARMING), state.tunables, state.population)
        val empty = player.plots.indices.filter { player.plots[it] == Plot.Empty }
        val rice = if (preferRice()) (empty.size + 1) / 2 else 0
        val seeds = rice * (if (rice > 0) state.seedPrice(ItemIds.RICE) else 0L) +
            (empty.size - rice) * state.seedPrice(crop.id)
        sellHarvest(seeds)
        empty.forEachIndexed { n, i -> act(Action.Plant(i, if (n < rice) ItemIds.RICE else crop.id)) }
        player.plots.forEachIndexed { i, plot ->
            if (plot is Plot.Growing && !plot.wateredToday) act(Action.Water(i))
        }
    }

    /**
     * The harvest goes out: goods held from before today are sold wholesale first, then part of today's harvest goes
     * on the board ([boardShare]) while the cash left after the fee still buys today's [seeds] (the board pays
     * later), and the rest is sold wholesale. A super typhoon closes the market: only the board takes goods then.
     */
    private fun sellHarvest(seeds: Long) {
        val t = state.tunables
        val open = !state.marketClosedByStorm
        val goods = player.inventory.batches.keys.filter { it in Wholesale.goods(t) }
        goods.forEach { itemId ->
            val older = player.inventory.batches.getValue(itemId).filter { it.acquiredOn != state.date }
            if (open && older.isNotEmpty()) act(Action.SellWholesale(itemId, older.sumOf { it.quantity }))
            // Oldest first, then normal quality first: what goes up now is today's normal units.
            val units = minOf(boardShare(itemId), player.inventory.count(itemId))
            val price = state.wholesaleMidPrice(playerId, itemId)
            if (t.brainOrderDays > 0 && units > 0 && player.cash - t.boardFee(units, price) >= seeds) {
                act(Action.PostOrder(itemId, units, price, t.brainOrderDays))
            }
            val left = player.inventory.count(itemId)
            if (open && left > 0) act(Action.SellWholesale(itemId, left))
        }
    }

    /**
     * How much of today's harvest of [itemId] goes on the board: its normal-quality units (silver and gold pay more
     * at the wholesale market, the board pays one price a unit), at most what the other players who are vendors sold
     * of it yesterday, less what is already up for sale on the board.
     */
    private fun boardShare(itemId: String): Long {
        val normal = player.inventory.batches[itemId].orEmpty()
            .filter { it.acquiredOn == state.date && it.quality == Quality.NORMAL }.sumOf { it.quantity }
        val wanted = state.players.filter { it.id != playerId && it.role == Role.VENDOR }
            .sumOf { it.soldYesterday[itemId] ?: 0L }
        val up = state.boardOrders(itemId, OrderSide.SELL).sumOf { it.quantity }
        return minOf(normal, wanted - up).coerceAtLeast(0)
    }

    /** The one rule for a conflict overseas: rice while one is announced or running, if rice may be planted. */
    private fun preferRice(): Boolean {
        val conflict = (state.eventsToday + state.eventsAhead).any { it.kind == EconomyEventKind.CONFLICT_OVERSEAS }
        val rice = Catalog.crops.firstOrNull { it.id == ItemIds.RICE }?.crop ?: return false
        return conflict && rice.farmingLevel <= player.level(Skill.FARMING)
    }

    /** One more plot while under the cap and a day's stamina still covers it, plus the ice box. */
    override fun purchaseOptions(): List<Purchase> {
        val more = player.plots.size < minOf(state.plotCap(), plotsByStamina(state.tunables))
        return super.purchaseOptions() + if (more) listOf(Purchase.Plot) else emptyList()
    }

    /** A plot's share of yesterday's farm profit (sales less seeds), less its rent spread over the season. */
    private fun noteYesterdaysPlotProfit() {
        val night = state.lastNight?.players?.firstOrNull { it.playerId == playerId } ?: return
        if (player.plots.isEmpty()) return
        val farm = listOf(MoneyFlow.WHOLESALE_SELL, MoneyFlow.TOWN_BUYERS, MoneyFlow.FEED_AND_SEED)
            .sumOf { night.flows[it] ?: 0L }
        val rent = state.tunables.plotRentPerSeason.toDouble() / GameDate.DAYS_PER_SEASON
        noteGain(Purchase.Plot, farm.toDouble() / player.plots.size - rent)
    }

    /** True when a typhoon or super typhoon is announced to land tomorrow morning. */
    private fun typhoonTomorrow(): Boolean = state.stormWarnings.any {
        it.landsOn == state.date.next() &&
            (it.strength == StormStrength.TYPHOON || it.strength == StormStrength.SUPER_TYPHOON)
    }

    companion object {
        /**
         * The most plots a day's stamina covers when every plot is harvested, replanted and watered on the same day,
         * with [SALES_A_DAY] wholesale sales on top.
         */
        fun plotsByStamina(t: Tunables): Int {
            val perPlot = t.harvestCost.stamina + t.plantCost.stamina + t.waterCost.stamina
            return (Balance.MAX_STAMINA - SALES_A_DAY * t.wholesaleTradeCost.stamina) / perPlot
        }

        /** Wholesale sales a farmer's day allows for in [plotsByStamina]. */
        private const val SALES_A_DAY = 4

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
