package com.creativegrpcx.cutetownlife.core.ai

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Animal
import com.creativegrpcx.cutetownlife.core.sim.AnimalKind
import com.creativegrpcx.cutetownlife.core.sim.Balance
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Inventory
import com.creativegrpcx.cutetownlife.core.sim.Stall
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.displayLimit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** CTL-833: a butcher keeps its eggs for the next pork day instead of selling them wholesale below a hen's feed. */
class ButcherEggsTest {
    private val t = Balance.DEFAULT.copy(stormTenthsPerSeason = emptyMap())
    private val ready = t.livestock.pigReadyFedDays
    private val today = GameDate(20)

    /**
     * A butcher on [today] with its two hens, one pig [porkIn] fed days from ready and [eggs] as (laid on, units).
     * It has butchered [butchered] animals before (eggs are held only from the first, PO on PR #223).
     */
    private fun butcher(porkIn: Int?, vararg eggs: Pair<Int, Long>, butchered: Int = 1): GameState {
        val start = GameState.newButcher(seed = 1, t)
        val player = start.players.single()
        val hens = player.animals.map { it.copy(fedDays = t.livestock.chickenAdultFedDays) }
        val pig = porkIn?.let { Animal(id = 99, kind = AnimalKind.PIG, fedDays = ready - it) }
        val inventory = eggs.fold(Inventory()) { inv, (day, units) -> inv.add(ItemIds.EGG, units, GameDate(day)) }
        val butcher = player.copy(
            animals = hens + listOfNotNull(pig),
            inventory = inventory,
            stall = Stall(),
            livestockPermit = true,
            feedGrams = 100_000,
            tally = player.tally.copy(animalsButchered = butchered),
        )
        return start.copy(date = today, players = listOf(butcher))
    }

    private fun Brain.actions(): List<Action> = log.map { it.action }

    private fun Brain.wholesaleEggs(): Long =
        actions().filterIsInstance<Action.SellWholesale>().filter { it.itemId == ItemIds.EGG }.sumOf { it.quantity }

    @Test
    fun freshEggsWaitForThePorkDayAndOldOnesStillSell() {
        // Eggs keep 14 days: laid on day 19 they keep 13 more mornings; laid on day 8, 2 (today and tomorrow).
        val start = butcher(porkIn = 3, 19 to 6L, 8 to 4L)
        val id = start.players.single().id
        assertEquals(6, start.eggsHeldForPork(id), "the fresh batch waits, the old one doesn't")
        assertEquals(4, start.butcherSurplus(id, ItemIds.EGG), "held eggs are no vendor's surplus")

        val brain = ButcherBrain(Table(start), id)
        brain.playDay()

        assertEquals(4, brain.wholesaleEggs(), "only the old eggs go wholesale: ${brain.actions()}")
        assertTrue(brain.actions().none { it is Action.StockStall }, "${brain.actions()}")
        assertEquals(emptyList(), brain.rejections)
    }

    @Test
    fun eggsThatWouldDropBelowThreeDaysBeforeThePorkDayStillSell() {
        // Laid on day 10: 4 mornings left today, 2 on the morning before a pork day 3 days on.
        val start = butcher(porkIn = 3, 10 to 5L)
        assertEquals(0, start.eggsHeldForPork(start.players.single().id))
        // The same eggs wait for a pork day tomorrow (4 mornings left today ≥ 3).
        assertEquals(5, butcher(porkIn = 1, 10 to 5L).eggsHeldForPork(start.players.single().id))
    }

    @Test
    fun heldEggsDontTakeTheStallOnTheirOwn() {
        // A full display of eggs would pay the rent; held for the pork, they don't take the stall on the days between.
        val start = butcher(porkIn = 2, 19 to t.displayLimit(ItemIds.EGG, 0))
        val id = start.players.single().id
        assertTrue(start.eggsPay(t.displayLimit(ItemIds.EGG, 0).toInt()), "a full display pays the rent alone")
        assertEquals(t.displayLimit(ItemIds.EGG, 0), start.eggsHeldForPork(id))
        assertFalse(start.butcherStallPays(id))

        // On the pork day (pork held) nothing is held back: the stall shows the eggs with the pork.
        val porkDay = start.copy(
            players = start.players.map { it.copy(inventory = it.inventory.add(ItemIds.PORK, 32, today)) },
        )
        assertEquals(0, porkDay.eggsHeldForPork(id))
        assertTrue(porkDay.butcherStallPays(id))
    }

    @Test
    fun withoutAPigTheEggsGoAsBefore() {
        val start = butcher(porkIn = null, 19 to 6L)
        assertEquals(0, start.eggsHeldForPork(start.players.single().id))
        val brain = ButcherBrain(Table(start), start.players.single().id)
        brain.playDay()
        assertEquals(6, brain.wholesaleEggs(), "${brain.actions()}")
    }

    @Test
    fun heldEggsAreShownWithThePorkOnThePorkDay() {
        val start = butcher(porkIn = 2, 19 to 6L)
        val brain = ButcherBrain(Table(start), start.players.single().id)

        brain.playDay() // day 20: the pig is fed (ready - 1)
        brain.playDay() // day 21: fed again, ready tomorrow
        assertEquals(0, brain.wholesaleEggs(), "the eggs wait: ${brain.actions()}")
        assertTrue(brain.actions().none { it is Action.StockStall }, "${brain.actions()}")

        brain.log.clear()
        brain.playDay() // day 22: the pork day
        assertTrue(brain.actions().any { it is Action.Butcher }, "${brain.actions()}")
        val stocked = brain.actions().filterIsInstance<Action.StockStall>()
        assertTrue(stocked.any { it.itemId == ItemIds.PORK }, "${brain.actions()}")
        val eggs = stocked.filter { it.itemId == ItemIds.EGG }.sumOf { it.quantity }
        assertTrue(eggs >= 6, "the held eggs (and the hens' since) go on the stall with the pork: ${brain.actions()}")
        assertEquals(0, brain.wholesaleEggs(), "${brain.actions()}")
        assertEquals(emptyList(), brain.rejections)
    }

    @Test
    fun beforeTheFirstAnimalIsButcheredTheEggsGoAsBefore() {
        // A pig is coming, but the butcher hasn't butchered anything yet: its eggs aren't held.
        val start = butcher(porkIn = 2, 19 to 6L, butchered = 0)
        val id = start.players.single().id
        assertEquals(0, start.eggsHeldForPork(id))
        assertEquals(6, start.butcherSurplus(id, ItemIds.EGG), "the eggs are a vendor's surplus as before")

        val brain = ButcherBrain(Table(start), id)
        brain.playDay()
        assertEquals(6, brain.wholesaleEggs(), "${brain.actions()}")
        assertEquals(emptyList(), brain.rejections)
    }
}
