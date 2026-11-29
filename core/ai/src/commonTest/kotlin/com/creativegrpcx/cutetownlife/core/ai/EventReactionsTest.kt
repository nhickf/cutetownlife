package com.creativegrpcx.cutetownlife.core.ai

import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.AnimalKind
import com.creativegrpcx.cutetownlife.core.sim.Balance
import com.creativegrpcx.cutetownlife.core.sim.EconomyEvent
import com.creativegrpcx.cutetownlife.core.sim.EconomyEventKind
import com.creativegrpcx.cutetownlife.core.sim.EventFrequency
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Plot
import com.creativegrpcx.cutetownlife.core.sim.SOLO_PLAYER_ID
import com.creativegrpcx.cutetownlife.core.sim.Weather
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** CTL-406: the one rule each brain has for an economy event (Design Review E3). */
class EventReactionsTest {
    private val t = Balance.DEFAULT.copy(economyEvents = EventFrequency.OFF, stormTenthsPerSeason = emptyMap())

    @Test
    fun aButcherStocksFeedForAnAnnouncedFuelHike() {
        val hike = EconomyEvent(EconomyEventKind.FUEL_HIKE, startDay = 5, days = 14, strength = 20, announcedOn = 0)
        fun feedAfterDay1(events: List<EconomyEvent>): Long {
            val brain = ButcherBrain(seed = 1, start = GameState.newButcher(seed = 1, t).copy(economyEvents = events))
            brain.play(1)
            assertEquals(emptyList(), brain.rejections)
            return brain.state.players.single().feedGrams
        }
        val daily = t.coopCapacity * t.chickenFeedGrams
        val stocked = feedAfterDay1(listOf(hike))
        // After the first day's feeding, enough is left for every day from tomorrow (day 2) to the hike's end.
        assertTrue(stocked >= daily * (hike.endDay - 2 + 1), "$stocked g")
        assertTrue(stocked > feedAfterDay1(emptyList()), "more than a normal week")
    }

    @Test
    fun aButcherBuysNoAnimalsOfADiseasedKind() {
        val disease = EconomyEvent(EconomyEventKind.ANIMAL_DISEASE, 1, 14, 40, ItemIds.CHICKEN_MEAT)
        val brain =
            ButcherBrain(seed = 1, start = GameState.newButcher(seed = 1, t).copy(economyEvents = listOf(disease)))
        brain.play(1)
        assertEquals(emptyList(), brain.rejections)
        assertEquals(0, brain.state.players.single().animals.count { it.kind == AnimalKind.CHICKEN })
    }

    @Test
    fun aFarmerPlantsRiceOnHalfItsPlotsInAConflict() {
        val conflict =
            EconomyEvent(EconomyEventKind.CONFLICT_OVERSEAS, startDay = 3, days = 21, strength = 15, announcedOn = 0)
        val start = GameState.newFarmer(seed = 1, t).copy(economyEvents = listOf(conflict))
        val brain = FarmerBrain(Table(start), SOLO_PLAYER_ID)
        brain.play(1)
        val planted = brain.log.mapNotNull { (it.action as? Action.Plant)?.cropId }
        assertEquals(2, planted.count { it == ItemIds.RICE })
        assertEquals(2, planted.count { it != ItemIds.RICE })
    }

    @Test
    fun aFarmerWatersTwiceInADrought() {
        val drought = EconomyEvent(EconomyEventKind.DROUGHT, startDay = 1, days = 14, strength = 20)
        val start = GameState.newFarmer(seed = 1, t).copy(economyEvents = listOf(drought), weather = Weather.CLEAR)
        val brain = FarmerBrain(Table(start), SOLO_PLAYER_ID)
        brain.play(1)
        assertEquals(emptyList(), brain.rejections)
        assertEquals(2 * start.players.single().plots.size, brain.log.count { it.action is Action.Water })
        // So every plot grew a day.
        assertTrue(brain.state.players.single().plots.all { it is Plot.Growing && it.daysGrown == 1 })
    }
}
