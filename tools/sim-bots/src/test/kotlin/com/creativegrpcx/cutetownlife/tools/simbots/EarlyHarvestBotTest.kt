package com.creativegrpcx.cutetownlife.tools.simbots

import com.creativegrpcx.cutetownlife.core.ai.FarmerBrain
import com.creativegrpcx.cutetownlife.core.ai.Style
import com.creativegrpcx.cutetownlife.core.ai.Table
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Plot
import com.creativegrpcx.cutetownlife.core.sim.SOLO_PLAYER_ID
import com.creativegrpcx.cutetownlife.core.sim.Storm
import com.creativegrpcx.cutetownlife.core.sim.StormStrength
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class EarlyHarvestBotTest {
    /** A farmer on day 57 with four tomato plots half grown and a [strength] landing on day [landsOn]. */
    private fun farm(strength: StormStrength, landsOn: Int): GameState {
        val half = Plot.Growing(
            ItemIds.TOMATO,
            2,
            wateredToday = false,
            daysNeeded = 4,
            yieldUnits = 18,
            regrowsLeft = 0,
        )
        return GameState.newFarmer(seed = 1).let { start ->
            start.copy(
                date = GameDate(57),
                storms = listOf(Storm(strength, GameDate(landsOn), announcedOn = GameDate(55), cropLossPercent = 40)),
                players = start.players.map { it.copy(plots = List(4) { half }) },
            )
        }
    }

    private fun earlyHarvests(state: GameState, style: Style): Int =
        FarmerBrain(Table(state), SOLO_PLAYER_ID, style, 1).apply { play(1) }
            .log.count { it.action is Action.EarlyHarvest && it.date == GameDate(57) }

    @Test
    fun theCarefulFarmerHarvestsEarlyWhenATyphoonLandsTomorrow() {
        assertEquals(4, earlyHarvests(farm(StormStrength.TYPHOON, landsOn = 58), Style.CAREFUL))
        assertEquals(4, earlyHarvests(farm(StormStrength.SUPER_TYPHOON, landsOn = 58), Style.GREEDY))
        // Not for a plain storm, not two days ahead, and not when playing casually.
        assertEquals(0, earlyHarvests(farm(StormStrength.STORM, landsOn = 58), Style.CAREFUL))
        assertEquals(0, earlyHarvests(farm(StormStrength.TYPHOON, landsOn = 59), Style.CAREFUL))
        assertEquals(0, earlyHarvests(farm(StormStrength.TYPHOON, landsOn = 58), Style.CASUAL))
    }

    @Test
    fun theHarvestIsSoldAndThePlotsReplanted() {
        val bot = FarmerBrain(Table(farm(StormStrength.TYPHOON, landsOn = 58)), SOLO_PLAYER_ID).apply { play(1) }
        val day = bot.log.filter { it.date == GameDate(57) }.map { it.action }
        assertTrue(day.any { it is Action.SellWholesale && it.itemId == ItemIds.TOMATO }, "$day ${bot.rejections}")
        assertEquals(4, day.count { it is Action.Plant })
        assertEquals(0, bot.rejections.size)
    }
}
