package com.creativegrpcx.cutetownlife.tools.simbots

import com.creativegrpcx.cutetownlife.core.ai.ButcherBrain
import com.creativegrpcx.cutetownlife.core.ai.WorkerBrain
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Animal
import com.creativegrpcx.cutetownlife.core.sim.AnimalKind
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Storm
import com.creativegrpcx.cutetownlife.core.sim.StormStrength
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class NewBotsTest {
    @Test
    fun theWorkerWorksTheDaysTwoShiftsWithoutPassingOut() {
        val bot = WorkerBrain(seed = 1).apply { play(30) }
        val byDay = bot.log.filter { it.action is Action.WorkShift }.groupBy { it.date }
        assertEquals(30, byDay.size)
        byDay.values.forEach { shifts ->
            // At most 2 a day (Design Review M1): the 05:00 porter shift and the 10:00 delivery.
            assertEquals(listOf(Clock.at(5, 0), Clock.at(10, 0)), shifts.map { it.at })
        }
        assertTrue(bot.log.none { it.action is Action.ChooseWake })
    }

    @Test
    fun theButcherBuysThePermitFillsTheCoopAndFeedsEveryDay() {
        val bot = ButcherBrain(seed = 1).apply { play(30) }
        val player = bot.state.players.single()
        assertTrue(player.livestockPermit)
        assertEquals(player.coopCapacity, player.animals.count { it.kind == AnimalKind.CHICKEN })
        // It feeds every day while it can pay for feed. Since CTL-318 it reaches Livestock 2 on day 1 and buys a pig,
        // and with nothing it makes sellable (CTL-308) rent and feed empty its cash by the third week.
        val fedDays = bot.log.filter { it.action == Action.FeedAnimals }.map { it.date.day }
        assertEquals((1..fedDays.size).toList(), fedDays)
        assertTrue(fedDays.size >= 14, "$fedDays")
        assertTrue(player.animals.any { it.kind == AnimalKind.PIG })
    }

    @Test
    fun onASuperTyphoonDayTheButcherOnlyFeeds() {
        val pig = Animal(id = 1, kind = AnimalKind.PIG, fedDays = 21)
        val start = GameState.newButcher(seed = 1).let { state ->
            val player = state.players.single()
            state.copy(
                stormToday = Storm(StormStrength.SUPER_TYPHOON, GameDate(1), GameDate(1), 100),
                players = listOf(
                    player.copy(
                        livestockPermit = true,
                        animals = listOf(pig),
                        inventory = player.inventory.add(ItemIds.EGG, 5, on = GameDate(1)),
                    ),
                ),
            )
        }
        val bot = ButcherBrain(seed = 1, start = start).apply { play(1) }
        val day1 = bot.log.filter { it.date == GameDate(1) }.map { it.action }
        assertTrue(day1.none { it is Action.Butcher || it is Action.StockStall || it is Action.SellWholesale }, "$day1")
        assertTrue(Action.FeedAnimals in day1)
        assertEquals(emptyList(), bot.rejections)
    }

    @Test
    fun theButcherNeverTriesToSellWhatTheMarketDoesNotTake() {
        SEEDS.forEach { seed ->
            val bot = ButcherBrain(seed).apply { play(60) }
            assertEquals(emptyList(), bot.rejections, "seed $seed")
        }
    }
}
