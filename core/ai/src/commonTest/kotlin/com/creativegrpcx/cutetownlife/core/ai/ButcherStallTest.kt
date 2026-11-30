package com.creativegrpcx.cutetownlife.core.ai

import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Balance
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Inventory
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Stall
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** CTL-509 (M11 follow-up): a butcher takes or keeps the stall only when what it would show pays the night's rent. */
class ButcherStallTest {
    private val t = Balance.DEFAULT.copy(stormTenthsPerSeason = emptyMap())

    private fun butcher(inventory: Inventory, stall: Stall?): GameState {
        val start = GameState.newButcher(seed = 1, t)
        val player: Player = start.players.single().copy(inventory = inventory, stall = stall)
        return start.copy(players = listOf(player))
    }

    private fun Brain.actions(): List<Action> = log.map { it.action }

    @Test
    fun aFewEggsGoWholesaleAndTheStallIsGivenUp() {
        val start = butcher(Inventory.of(ItemIds.EGG to 3L), Stall())
        assertFalse(start.butcherStallPays(start.players.single().id))
        val brain = ButcherBrain(Table(start), start.players.single().id)
        brain.playDay()

        assertTrue(brain.actions().none { it is Action.StockStall }, "${brain.actions()}")
        assertTrue(brain.actions().any { (it as? Action.SellWholesale)?.itemId == ItemIds.EGG }, "${brain.actions()}")
        assertTrue(Action.GiveUpStall in brain.actions(), "${brain.actions()}")
        assertEquals(0, brain.state.lastNight!!.players.single().rent, "no rent for a few eggs")
        assertEquals(emptyList(), brain.rejections)
    }

    @Test
    fun aFewEggsDontTakeTheStallAgain() {
        val start = butcher(Inventory.of(ItemIds.EGG to 3L), stall = null)
        val brain = ButcherBrain(Table(start), start.players.single().id)
        brain.playDay()

        assertTrue(Action.TakeStall !in brain.actions(), "${brain.actions()}")
        assertTrue(brain.actions().any { (it as? Action.SellWholesale)?.itemId == ItemIds.EGG }, "${brain.actions()}")
        assertEquals(emptyList(), brain.rejections)
    }

    @Test
    fun aBatchOfMeatKeepsTheStall() {
        val start = butcher(Inventory.of(ItemIds.PORK to 32L, ItemIds.EGG to 3L), Stall())
        assertTrue(start.butcherStallPays(start.players.single().id))
        val brain = ButcherBrain(Table(start), start.players.single().id)
        brain.playDay()

        val stocked = brain.actions().filterIsInstance<Action.StockStall>().map { it.itemId }
        assertTrue(ItemIds.PORK in stocked, "${brain.actions()}")
        assertTrue(ItemIds.EGG in stocked, "the eggs ride along with the meat: ${brain.actions()}")
        assertTrue(Action.GiveUpStall !in brain.actions(), "${brain.actions()}")
        assertEquals(t.stallRent, brain.state.lastNight!!.players.single().rent)
        assertEquals(emptyList(), brain.rejections)
    }

    @Test
    fun aFullCoopsEggsAloneDontPayTheRent() {
        val state = GameState.newButcher(seed = 1, t)
        assertFalse(state.eggsPay(t.livestock.coopCapacity))
        assertTrue(state.eggsPay(1_000))
    }
}
