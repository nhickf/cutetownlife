package com.creativegrpcx.cutetownlife.tools.simbots

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Pricing
import com.creativegrpcx.cutetownlife.core.sim.SeededRandom
import com.creativegrpcx.cutetownlife.core.sim.reduce
import kotlin.math.roundToLong

/** One simulated day: what the bot sold, at what price, and the cash it ended with. */
data class DayReport(val date: GameDate, val soldKg: Int, val pricePerKg: Double, val cashAfter: Long)

/**
 * The first balance bot: a tomato farmer who harvests a fixed amount every day and sells it all at the wholesale
 * market, where the village's supply swings from day to day. It drives the real [reduce] so the numbers come from
 * the same engine the game uses. More bots (vendor, butcher, fisher, jobs) follow as the engine grows.
 */
class FarmerBot(
    private val seed: Int,
    private val dailyHarvestKg: Int = 20,
    private val basePrice: Int = TOMATO_BASE_PRICE,
) {
    /** The engine state after the days played so far. */
    var state: GameState = GameState.new(seed)
        private set

    fun play(days: Int): List<DayReport> {
        val random = SeededRandom(seed)
        state = GameState.new(seed)
        return List(days) {
            val supply = random.nextInt(MIN_SUPPLY_KG, MAX_SUPPLY_KG).toDouble()
            val price = Pricing.wholesaleSell(basePrice, demand = VILLAGE_DEMAND_KG, supply = supply)
            val date = state.date
            state = reduce(state, Action.Pay((price * dailyHarvestKg).roundToLong())).state
            state = reduce(state, Action.Sleep).state
            DayReport(date, dailyHarvestKg, price, state.players.first().cash)
        }
    }

    companion object {
        const val TOMATO_BASE_PRICE = 80
        const val VILLAGE_DEMAND_KG = 100.0
        const val MIN_SUPPLY_KG = 50
        const val MAX_SUPPLY_KG = 150
    }
}
