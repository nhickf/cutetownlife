package com.creativegrpcx.cutetownlife.tools.simbots

import com.creativegrpcx.cutetownlife.core.ai.Style
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Rejection
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * CTL-319 (Design Review B4): players on a server keep their own clocks. In `clock-skew`, four vendors act in real
 * time 0, 2, 4 and 6 hours apart on their own clocks, and a fifth waits at 05:00 until they have all acted.
 */
class ClockSkewTest {
    private val runs by lazy { runWorld(Scenarios.named("clock-skew"), seeds = 5, years = 1, daily = true) }

    /** What an actor paid at the wholesale market against the goods' base price (1.0: base). */
    private fun WorldRun.buyPriceToBase(actor: Actor): Double? {
        val buys = actor.bot.log.map { it.action }.filterIsInstance<Action.BuyWholesale>()
        val base = buys.sumOf { it.quantity * Catalog.item(it.itemId).basePrice }
        if (base == 0L) return null
        val paid = -recorder.days.records().filter { it["actor"] == actor.playerId }
            .sumOf { it.getValue("flow_wholesale_buy").toLong() }
        return paid.toDouble() / base
    }

    private fun WorldRun.gained(playerId: String): Long =
        recorder.days.records().last { it["actor"] == playerId }.getValue("gained_net_worth").toLong()

    @Test
    fun theScenarioSkewsTheClocksAndTheRealTimeOrder() {
        val scenario = Scenarios.named("clock-skew")
        assertEquals(listOf(0, 120, 240, 360, 0), scenario.actors.map { it.startDelayMinutes })
        assertEquals(listOf(1, 2, 3, 4, null), scenario.actors.map { it.realTimeOrder })
        assertEquals(Style.WAIT_AT_DAWN, scenario.actors.last().style)
        val world = runs.first().world
        // Every day the same real-time order, the dawn waiter last.
        (0..9).forEach { day ->
            assertEquals(listOf("p1", "p2", "p3", "p4", "p5"), world.order(day).map { it.playerId })
        }
        // Each actor's first action of the day starts on its own clock: 05:00 + its delay.
        val firsts = world.seats.associate { actor ->
            actor.playerId to
                actor.bot.log.filter { it.action !is Action.Wait }.groupBy { it.date }.values.minOf { it.first().at }
        }
        assertEquals(Clock.at(5, 0), firsts["p1"])
        assertTrue(firsts.getValue("p2") >= Clock.at(7, 0) && firsts.getValue("p3") >= Clock.at(9, 0), "$firsts")
        assertTrue(runs.all { run -> run.world.seats.all { it.bot.rejections.isEmpty() } })
    }

    @Test
    fun theStockNeverGoesBelowZeroAndTheBuyPriceSpreadIsUnderFifteenPercent() {
        runs.forEach { run ->
            assertTrue(run.world.state.wholesaleStock.values.all { it >= 0 }, "${run.world.state.wholesaleStock}")
            // The engine refuses any buy beyond the stock (WholesaleTest.sharedStockGoesInTheOrderActionsReachTheEngine),
            // so no vendor was ever refused for it either.
            assertTrue(
                run.world.seats.none { actor ->
                    actor.bot.rejections.any { it.second is Rejection.NotEnoughStock }
                },
            )
            val ratios = run.world.seats.mapNotNull { run.buyPriceToBase(it) }
            assertTrue(ratios.size >= 3, "$ratios") // the 11:00 vendor finds the market closed (it shuts at 10:00)
            val spread = ratios.max() / ratios.min() - 1
            assertTrue(spread < 0.15, "seed ${run.seed}: $ratios")
        }
    }

    @Test
    fun aDawnWaiterEarnsAtMostOnePointOneTimesACarefulVendor() {
        // p5 waits at 05:00 for everyone; p1 is the careful vendor that also plays from 05:00, but first.
        val ratio = median(runs.map { it.gained("p5").toDouble() / it.gained("p1") })!!
        assertTrue(ratio <= 1.1, "$ratio")
    }
}
