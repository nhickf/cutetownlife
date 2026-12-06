package com.creativegrpcx.cutetownlife.core.ai

import com.creativegrpcx.cutetownlife.core.model.Season
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Balance
import com.creativegrpcx.cutetownlife.core.sim.EconomyEvent
import com.creativegrpcx.cutetownlife.core.sim.EconomyEventKind
import com.creativegrpcx.cutetownlife.core.sim.EventFrequency
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.SOLO_PLAYER_ID
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.growDays
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** CTL-406: the one rule each brain has for an economy event (Design Review E3). */
class EventReactionsTest {
    private val t = Balance.DEFAULT.copy(economyEvents = EventFrequency.OFF, stormTenthsPerSeason = emptyMap())

    @Test
    fun aButcherStocksFeedForAnAnnouncedFuelHike() {
        val hike = EconomyEvent(EconomyEventKind.FUEL_HIKE, startDay = 5, days = 10, strength = 20, announcedOn = 0)
        fun feedAfterDay1(events: List<EconomyEvent>): Long {
            val brain = ButcherBrain(seed = 1, start = GameState.newButcher(seed = 1, t).copy(economyEvents = events))
            brain.play(1)
            assertEquals(emptyList(), brain.rejections)
            return brain.state.players.single().feedGrams
        }
        val daily = t.livestock.coopCapacity * t.livestock.chickenFeedGrams
        val stocked = feedAfterDay1(listOf(hike))
        // After the first day's feeding, enough is left for every day from tomorrow (day 2) to the hike's end.
        assertTrue(stocked >= daily * (hike.endDay - 2 + 1), "$stocked g")
        assertTrue(stocked > feedAfterDay1(emptyList()), "more than a normal week")
        // A longer hike: at most 14 days' feed bought ahead (Tunables.fuelHikeFeedDays).
        val long = feedAfterDay1(listOf(hike.copy(days = 30)))
        assertTrue(long <= daily * t.fuelHikeFeedDays, "$long g")
    }

    @Test
    fun aButcherADiseaseAffectsOffersNoneOfThatMeat() {
        fun stocked(affected: List<String>): List<String> {
            val disease =
                EconomyEvent(EconomyEventKind.ANIMAL_DISEASE, 1, 14, 40, ItemIds.CHICKEN_MEAT, affected = affected)
            val start = GameState.newButcher(seed = 1, t).let { state ->
                state.copy(
                    economyEvents = listOf(disease),
                    players = state.players.map {
                        it.copy(inventory = it.inventory.add(ItemIds.CHICKEN_MEAT, 3, on = state.date))
                    },
                )
            }
            val brain = ButcherBrain(seed = 1, start = start)
            brain.play(1)
            assertEquals(emptyList(), brain.rejections)
            return brain.log.mapNotNull { (it.action as? Action.StockStall)?.itemId }
        }
        assertTrue(ItemIds.CHICKEN_MEAT !in stocked(listOf(SOLO_PLAYER_ID)))
        assertTrue(ItemIds.CHICKEN_MEAT in stocked(emptyList()))
    }

    /** What a new farmer plants on day 1 with a conflict overseas from day 3 that lasts [days]. */
    private fun plantedInConflict(days: Int): List<String> {
        val conflict =
            EconomyEvent(EconomyEventKind.CONFLICT_OVERSEAS, startDay = 3, days = days, strength = 15, announcedOn = 0)
        val start = GameState.newFarmer(seed = 1, t).copy(economyEvents = listOf(conflict))
        val brain = FarmerBrain(Table(start), SOLO_PLAYER_ID)
        brain.play(1)
        return brain.log.mapNotNull { (it.action as? Action.Plant)?.cropId }
    }

    /** The nights rice planted on day 1 (Dry, off-season for rice) needs for a farmer. */
    private val riceNights = t.growDays(Catalog.crops.single { it.id == ItemIds.RICE }, Season.DRY, Role.FARMER)

    @Test
    fun aFarmerPlantsRiceOnHalfItsPlotsInAConflict() {
        // The conflict runs past the day rice planted today is ready (day 1 + riceNights ≤ its last day, 2 + days).
        val planted = plantedInConflict(days = riceNights)
        assertEquals(2, planted.count { it == ItemIds.RICE })
        assertEquals(2, planted.count { it != ItemIds.RICE })
    }

    @Test
    fun aFarmerPlantsNoRiceThatRipensAfterTheConflict() {
        // CTL-845: a conflict that ends the day before rice planted today is ready: rice would sell at normal
        // demand, so the farmer plants its best crop on every plot.
        val planted = plantedInConflict(days = riceNights - 2)
        assertEquals(4, planted.size)
        assertEquals(0, planted.count { it == ItemIds.RICE })
    }
}
