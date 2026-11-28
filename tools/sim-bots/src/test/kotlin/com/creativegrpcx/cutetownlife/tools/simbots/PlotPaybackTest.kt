package com.creativegrpcx.cutetownlife.tools.simbots

import com.creativegrpcx.cutetownlife.core.ai.Brain
import com.creativegrpcx.cutetownlife.core.ai.Table
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Balance
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Plot
import com.creativegrpcx.cutetownlife.core.sim.Skill
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.level
import com.creativegrpcx.cutetownlife.core.sim.marketClosedByStorm
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * CTL-310: an extra tomato plot pays back its lease within 5–10 days at Farming 1 in its best season (Dry). Measured
 * in the engine: a farmer who grows only tomatoes, with one plot more against one plot less, over the Dry season, the
 * plot's rent and the market's price impact included. The median of 5 seeds, and every seed in the band.
 */
class PlotPaybackTest {
    /** A farmer that grows tomatoes on every plot and sells each harvest at the wholesale market the same morning. */
    private class TomatoFarmer(table: Table) : Brain(table, "p1") {
        override val name = "Tomato farmer"

        override fun planDay() {
            player.plots.forEachIndexed { i, plot -> if (plot is Plot.Ready) act(Action.Harvest(i)) }
            val held = player.inventory.count(ItemIds.TOMATO)
            if (held > 0 && !state.marketClosedByStorm) act(Action.SellWholesale(ItemIds.TOMATO, held))
            player.plots.forEachIndexed { i, plot -> if (plot == Plot.Empty) act(Action.Plant(i, ItemIds.TOMATO)) }
            player.plots.forEachIndexed { i, plot ->
                if (plot is Plot.Growing &&
                    !plot.wateredToday
                ) {
                    act(Action.Water(i))
                }
            }
        }
    }

    private fun cash(seed: Int, plots: Int): Long {
        val start = GameState.newFarmer(seed, Balance.DEFAULT.copy(farmerStartingPlots = plots))
        val bot = TomatoFarmer(Table(start)).apply { play(28) }
        assertTrue(bot.rejections.isEmpty(), "${bot.rejections}")
        return bot.state.players.single().cash
    }

    @Test
    fun anExtraTomatoPlotPaysBackInFiveToTenDays() {
        val paybacks = SEEDS.map { seed -> Balance.DEFAULT.plotLeasePrice / ((cash(seed, 5) - cash(seed, 4)) / 28.0) }
        assertTrue(median(paybacks)!! in 5.0..10.0, "$paybacks")
        assertTrue(paybacks.all { it in 5.0..10.0 }, "every seed: $paybacks")
        // At Farming 1 when it starts (the tutorial bonus is 50 of the 100 Farming 2 needs).
        assertTrue(GameState.newFarmer(1).players.single().level(Skill.FARMING) == 1)
    }
}
