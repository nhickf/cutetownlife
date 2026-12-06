package com.creativegrpcx.cutetownlife.core.ai

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Balance
import com.creativegrpcx.cutetownlife.core.sim.Batch
import com.creativegrpcx.cutetownlife.core.sim.Contract
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Inventory
import com.creativegrpcx.cutetownlife.core.sim.OrderSide
import com.creativegrpcx.cutetownlife.core.sim.PlayerAction
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.reduce
import com.creativegrpcx.cutetownlife.core.sim.wholesaleMidPrice
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * CTL-848: the vendor counts tonight's contract deliveries before it buys a reserve, and a farmer fills buy orders
 * only with goods that keep another night at the buyer (what would spoil goes wholesale first).
 */
class DeliveriesThatKeepTest {
    private val t = Balance.DEFAULT.copy(stormTenthsPerSeason = emptyMap())
    private val farmer = GameState.newFarmer(seed = 1, t).players.single()
    private val vendor = GameState.newVendor(seed = 1, t).players.single().copy(id = "p2")

    private fun world(vararg contracts: Contract) =
        GameState(players = listOf(farmer, vendor), rngState = 1, tunables = t, contracts = contracts.toList())

    /** What the vendor bought of [itemId] wholesale and listed at 14:45 on day 1. */
    private fun VendorBrain.tilapia(): Pair<Long, Long> {
        val bought = log.mapNotNull { it.action as? Action.BuyWholesale }.filter { it.itemId == ItemIds.TILAPIA }
            .sumOf { it.quantity }
        val restock = log.filter { it.at >= Clock.at(14, 45) }.mapNotNull { it.action as? Action.StockStall }
            .filter { it.itemId == ItemIds.TILAPIA }.sumOf { it.quantity }
        return bought to restock
    }

    @Test
    fun aVendorBuysNoReserveThatTonightsDeliveryCovers() {
        // Day 1 alone: 15 kg of tilapia on the stall and a 5 kg reserve for the 15:00 wave, 20 kg bought.
        assertEquals(20L to 5L, VendorBrain(Table(world()), "p2").apply { playDay() }.tilapia())
        // A contract brings 10 kg of tilapia tonight: a reserve left in the bag would wait beside them, so none is
        // bought; the plan puts its 20 kg out in the morning instead and nothing stays in the bag.
        val price = world().wholesaleMidPrice("p2", ItemIds.TILAPIA)
        val contract =
            Contract(1, "p2", OrderSide.BUY, ItemIds.TILAPIA, 10, price, 14, 1, 1, signedBy = "p1", firstDay = 1)
        val brain = VendorBrain(Table(world(contract).copy(nextContractId = 2)), "p2").apply { playDay() }
        assertEquals(20L to 0L, brain.tilapia())
        assertEquals(0, brain.state.players.first { it.id == "p2" }.inventory.count(ItemIds.TILAPIA))
        assertTrue(brain.rejections.isEmpty(), "${brain.rejections}")
    }

    @Test
    fun aFarmerFillsABuyOrderWithTomatoesThatKeepAndSellsTheSpoilingOnesWholesale() {
        // Day 3: 10 kg of tomatoes from day 1 (they spoil tonight) and 10 kg from today; the vendor wants 10 kg on
        // the board at a price above the wholesale quote.
        val day3 = GameDate(3)
        val held = Inventory().addAll(ItemIds.TOMATO, listOf(Batch(10, GameDate(1)), Batch(10, day3)))
        val start = world().copy(date = day3, players = listOf(farmer.copy(inventory = held), vendor))
        val price = start.wholesaleMidPrice("p2", ItemIds.TOMATO) * 3 / 2
        val outcome = reduce(start, PlayerAction("p2", Action.PostOrder(ItemIds.TOMATO, 10, price, 3, OrderSide.BUY)))
        assertNull(outcome.rejection)
        val brain = FarmerBrain(Table(outcome.state), "p1").apply { playDay() }
        val sold = brain.log.map { it.action }
        val wholesale = sold.indexOfFirst { it is Action.SellWholesale && it.itemId == ItemIds.TOMATO }
        val fill = sold.indexOfFirst { it is Action.FillOrder }
        assertTrue(wholesale in 0 until fill, "$sold")
        assertEquals(Action.SellWholesale(ItemIds.TOMATO, 10), sold[wholesale])
        assertEquals(
            listOf(Batch(10, day3)),
            brain.state.players.first { it.id == "p2" }.inventory.batches[ItemIds.TOMATO],
        )
    }
}
