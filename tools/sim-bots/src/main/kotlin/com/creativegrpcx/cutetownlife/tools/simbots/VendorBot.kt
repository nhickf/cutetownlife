package com.creativegrpcx.cutetownlife.tools.simbots

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Batch
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.SOLO_PLAYER_ID
import com.creativegrpcx.cutetownlife.core.sim.Stall
import com.creativegrpcx.cutetownlife.core.sim.StallListing
import com.creativegrpcx.cutetownlife.core.sim.StallSales
import com.creativegrpcx.cutetownlife.core.sim.Tier
import com.creativegrpcx.cutetownlife.core.sim.Wholesale
import com.creativegrpcx.cutetownlife.core.sim.marketClosedByStorm

/**
 * A vendor. At 05:00 it picks, within its cash, the goods and amounts the stall forecast says pay best, buys them
 * at the wholesale market, and has them on the stall at Fair by 06:00. When the forecast says a listing will be
 * (nearly) sold out by 15:00, it also buys a reserve, and at 15:00 it checks the day's sales so far
 * ([StallSales.soldBy]) and puts the reserve out if the morning listing really sold out. Leftovers count as worth
 * nothing in the plan, so it doesn't over-buy goods that spoil; what it still holds goes out first the next day.
 */
class VendorBot(table: Table, playerId: String, style: Style = Style.CAREFUL, styleSeed: Int = 0) :
    Bot(table, playerId, style, styleSeed) {
    constructor(seed: Int, start: GameState = GameState.newVendor(seed)) : this(Table(start), SOLO_PLAYER_ID)

    override val name = "Vendor"

    override fun planDay() {
        if (state.marketClosedByStorm) return // a super typhoon closes the market for the day
        val chosen = choose(player.cash - CASH_BUFFER)
        chosen.forEach { if (it.toBuy > 0) act(Action.BuyWholesale(it.itemId, it.toBuy)) }
        chosen.forEach { act(Action.StockStall(it.itemId, it.morning, Tier.FAIR)) }

        if (chosen.none { it.reserve > 0 } || player.clock >= RESTOCK_AT) return
        act(Action.Wait(RESTOCK_AT.minutes - player.clock.minutes)) // waiting at the stall isn't active time
        val soldOut = StallSales.soldBy(state, RESTOCK_AT)
            .filter { it.playerId == playerId && it.sold >= it.stocked * SOLD_OUT_SHARE }
            .map { it.itemId }
            .toSet()
        chosen.filter { it.reserve > 0 && it.itemId in soldOut }.forEach { plan ->
            val units = minOf(plan.reserve, player.inventory.count(plan.itemId))
            if (units > 0) act(Action.StockStall(plan.itemId, units, Tier.FAIR))
        }
    }

    /** Today's plans within [budget]: the most profitable good, then the next, up to [GOODS_BY_SIX]. */
    private fun choose(budget: Long): List<Plan> {
        val chosen = mutableListOf<Plan>()
        var left = budget
        repeat(GOODS_BY_SIX) {
            val best = (Wholesale.goods(state.tunables) - chosen.map { it.itemId }.toSet())
                .mapNotNull { plan(it, left) }
                .filter { it.profit > 0 }
                .maxByOrNull { it.profit } ?: return@repeat
            left -= best.cost
            chosen += best
        }
        return chosen
    }

    /** More cash buys a bigger plan today: the forecast profit of [extraCash] more budget. */
    override fun extraDailyProfit(extraCash: Long): Long {
        if (state.marketClosedByStorm) return 0
        val budget = player.cash - CASH_BUFFER
        return choose(budget + extraCash).sumOf { it.profit } - choose(budget).sumOf { it.profit }
    }

    /**
     * One good's plan: [morning] units on the stall by 06:00, a [reserve] for the 15:00 restock, [toBuy] of them
     * bought now for [cost], and the profit the forecast expects.
     */
    private data class Plan(
        val itemId: String,
        val morning: Long,
        val reserve: Long,
        val toBuy: Long,
        val cost: Long,
        val profit: Long,
    )

    /** The most profitable plan for [itemId] that costs at most [budget], or null if none fits. */
    private fun plan(itemId: String, budget: Long): Plan? {
        val held = player.inventory.count(itemId)
        val stock = state.wholesaleStock.getValue(itemId)
        val demand = state.tunables.villageDemand.getValue(itemId)

        fun candidate(morning: Long, reserve: Long): Plan? {
            val toBuy = (morning + reserve - held).coerceAtLeast(0)
            if (toBuy > stock) return null
            val cost = if (toBuy == 0L) 0L else Wholesale.buyTotal(state.tunables, itemId, stock, toBuy, player.clock)
            if (cost > budget) return null
            return Plan(itemId, morning, reserve, toBuy, cost, forecast(itemId, morning, reserve) - cost)
        }

        return (STEP..demand * 2 step STEP).flatMap { morning ->
            val canRestock = RESTOCK_AT.minutes + state.tunables.stallSetupCost.minutes <= dayEnds.minutes
            val reserves = if (canRestock &&
                soldOutByThree(itemId, morning)
            ) {
                (0L..demand step STEP).toList()
            } else {
                listOf(0L)
            }
            reserves.mapNotNull { candidate(morning, it) }
        }.maxByOrNull { it.profit }
    }

    /** Whether [morning] units listed at 06:00 would be (nearly) gone by 15:00 today. */
    private fun soldOutByThree(itemId: String, morning: Long): Boolean {
        val sale = StallSales.soldBy(trial(listOfNotNull(listing(itemId, morning, Clock.at(6, 0)))), RESTOCK_AT)
        return sale.single().sold >= morning * SOLD_OUT_SHARE
    }

    /**
     * Income less tax if [morning] units of [itemId] were on the stall at Fair from 06:00 and [reserve] more from
     * the end of the 15:00 restock.
     */
    private fun forecast(itemId: String, morning: Long, reserve: Long): Long {
        val listings = listOfNotNull(
            listing(itemId, morning, Clock.at(6, 0)),
            listing(itemId, reserve, RESTOCK_AT + state.tunables.stallSetupCost.minutes),
        )
        if (listings.isEmpty()) return 0
        return StallSales.resolve(trial(listings)).sales.sumOf { it.income - it.tax }
    }

    private fun trial(listings: List<StallListing>): GameState =
        state.copy(players = listOf(player.copy(stall = Stall(listings))))

    private fun listing(itemId: String, units: Long, from: Clock): StallListing? =
        if (units > 0) StallListing(itemId, listOf(Batch(units, state.date)), Tier.FAIR, from) else null

    private companion object {
        val RESTOCK_AT: Clock = Clock.at(15, 0)

        /** A buy (10 min) and a stocking (15 min) per good: two goods fit between 05:00 and 06:00. */
        const val GOODS_BY_SIX = 2

        /**
         * A listing counts as sold out at 15:00 once this share is gone: buyers split by remaining stock, so the
         * last units of a stall go slowly and an exact sell-out by 15:00 almost never happens.
         */
        const val SOLD_OUT_SHARE = 0.9

        /** Cash kept back for the night's rent. */
        const val CASH_BUFFER = 200L

        const val STEP = 5L
    }
}
