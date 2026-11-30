package com.creativegrpcx.cutetownlife.core.ai

import com.creativegrpcx.cutetownlife.core.model.ItemCategory
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Balance
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Inventory
import com.creativegrpcx.cutetownlife.core.sim.OrderSide
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.PlayerAction
import com.creativegrpcx.cutetownlife.core.sim.Plot
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * CTL-611 (Design Review E4): farmers' sell orders cover the vendors until their next harvest, sized by the vendors'
 * best day of the last week; vendors' crop buy orders too, and only while a farmer can fill them.
 */
class InputsFromPlayersTest {
    // A village without fish (CTL-701): a vendor's spare cash goes to the crops these tests are about, not tilapia.
    private val t = Balance.DEFAULT.copy(
        stormTenthsPerSeason = emptyMap(),
        villageDemand = Balance.DEFAULT.villageDemand.filterKeys { Catalog.item(it).category != ItemCategory.FISH },
    )

    private fun farmer(inventory: Inventory = Inventory(), plots: List<Plot>? = null): Player {
        val base = GameState.newFarmer(seed = 1, t).players.single()
        return base.copy(inventory = inventory, plots = plots ?: base.plots)
    }

    private fun vendor(soldYesterday: Map<String, Long> = emptyMap()): Player =
        GameState.newVendor(seed = 1, t).players.single().copy(id = "p2", soldYesterday = soldYesterday)

    private fun world(vararg players: Player) = GameState(players = players.toList(), rngState = 1, tunables = t)

    private fun growing(cropId: String, daysLeft: Int) = Plot.Growing(
        cropId,
        daysGrown = 10 - daysLeft,
        wateredToday = false,
        daysNeeded = 10,
        yieldUnits = 25,
        regrowsLeft = 0,
    )

    private fun todaysCabbage(units: Long): Inventory =
        Inventory().add(ItemIds.CABBAGE, units, GameState.newFarmer(1, t).date)

    @Test
    fun aFarmerWhoseNextCabbageIsDaysAwayPostsTheVendorsSalesForEachDayTheOrderRuns() {
        val start = world(farmer(todaysCabbage(60)), vendor(soldYesterday = mapOf(ItemIds.CABBAGE to 12L)))
        val brain = FarmerBrain(Table(start), "p1")
        assertEquals(t.brainOrderDays, brain.boardDays(ItemIds.CABBAGE), "cabbage keeps 3 days, none growing")
        brain.playDay()
        assertEquals(12L * t.brainOrderDays, brain.state.board.single().quantity)
    }

    @Test
    fun aFarmerWhoseNextCabbageIsReadyTomorrowPostsOneDay() {
        val plots = listOf(growing(ItemIds.CABBAGE, daysLeft = 1), Plot.Empty, Plot.Empty, Plot.Empty)
        val start = world(farmer(todaysCabbage(60), plots), vendor(soldYesterday = mapOf(ItemIds.CABBAGE to 12L)))
        val brain = FarmerBrain(Table(start), "p1")
        assertEquals(1, brain.boardDays(ItemIds.CABBAGE))
        brain.playDay()
        assertEquals(12, brain.state.board.single { it.side == OrderSide.SELL }.quantity)
    }

    @Test
    fun aFarmerNeverCoversMoreDaysThanTheGoodsKeep() {
        // Tomato keeps 3 days: posted today, it is on a vendor's stall on at most the next 2 mornings.
        val brain =
            FarmerBrain(Table(world(farmer(), vendor()).let { it.copy(tunables = t.copy(brainOrderDays = 7)) }), "p1")
        assertEquals(2, brain.boardDays(ItemIds.TOMATO))
    }

    /** Both players go to bed, the night runs, and the brains wake. */
    private fun Table.night(vararg brains: Brain) {
        brains.forEach {
            if (state.players.first { p -> p.id == it.playerId }.bedtime ==
                null
            ) {
                apply(PlayerAction(it.playerId, Action.Sleep))
            }
        }
        state.players.filter { p -> p.bedtime == null }.forEach { apply(PlayerAction(it.id, Action.Sleep)) }
        brains.forEach { it.wake() }
    }

    private fun Table.setVendorSales(sold: Map<String, Long>) = update { state ->
        state.copy(players = state.players.map { if (it.id == "p2") it.copy(soldYesterday = sold) else it })
    }

    private fun Table.giveFarmer(inventory: Inventory) = update { state ->
        state.copy(players = state.players.map { if (it.id == "p1") it.copy(inventory = inventory) else it })
    }

    @Test
    fun aFarmerRemembersAWeekOfTheVendorsSalesSoAVendorsDayOffStillGetsAnOrder() {
        val table = Table(world(farmer(), vendor()))
        val brain = FarmerBrain(table, "p1")
        brain.playDay()
        table.night()
        table.setVendorSales(mapOf(ItemIds.CABBAGE to 12L)) // the vendor sold cabbage on day 1
        brain.playDay() // noted
        table.night()
        assertEquals(emptyMap(), table.state.players.first { it.id == "p2" }.soldYesterday, "none sold on day 2")
        table.giveFarmer(Inventory().add(ItemIds.CABBAGE, 60, table.state.date))
        brain.playDay()
        val order = table.state.board.single { it.side == OrderSide.SELL && it.itemId == ItemIds.CABBAGE }
        assertEquals(12L * brain.boardDays(ItemIds.CABBAGE), order.quantity, "the vendor's best day of the week")
    }

    @Test
    fun aVendorPostsNoCropBuyOrderWhenNoFarmerCanFillItInTime() {
        val sold = mapOf(ItemIds.CABBAGE to 12L)
        // Nothing held, the cabbage still days away: the order would only cost its fee.
        val late = listOf(growing(ItemIds.CABBAGE, daysLeft = t.brainOrderDays + 1), Plot.Empty, Plot.Empty, Plot.Empty)
        val none = VendorBrain(Table(world(farmer(plots = late), vendor(sold))), "p2").apply { playDay() }
        assertTrue(none.state.board.none { it.side == OrderSide.BUY }, "${none.state.board}")
        // Ready within the order's days: posted.
        val soon = listOf(growing(ItemIds.CABBAGE, daysLeft = t.brainOrderDays), Plot.Empty, Plot.Empty, Plot.Empty)
        val posted = VendorBrain(Table(world(farmer(plots = soon), vendor(sold))), "p2").apply { playDay() }
        assertEquals(ItemIds.CABBAGE, posted.state.board.single { it.side == OrderSide.BUY }.itemId)
    }

    @Test
    fun aVendorPostsACropBuyOrderForItsBestDayOfTheWeekAfterADayWithoutIt() {
        val table = Table(world(farmer(Inventory.of(ItemIds.CABBAGE to 200L)), vendor()))
        val brain = VendorBrain(table, "p2")
        brain.playDay()
        table.night()
        table.setVendorSales(mapOf(ItemIds.CABBAGE to 12L))
        brain.playDay() // remembers day 1's cabbage
        table.update { state -> state.copy(board = emptyList()) } // that order filled, say
        table.night()
        table.setVendorSales(emptyMap()) // nothing sold of it on day 2
        brain.playDay()
        assertTrue(
            table.state.board.any { it.side == OrderSide.BUY && it.itemId == ItemIds.CABBAGE && it.playerId == "p2" },
            "${table.state.board}",
        )
    }

    @Test
    fun theSameSeedGivesTheSameActions() {
        fun play(): List<Any> {
            val table = Table(world(farmer(), vendor()))
            val farmer = FarmerBrain(table, "p1")
            val vendor = VendorBrain(table, "p2")
            repeat(30) {
                farmer.playDay()
                vendor.playDay()
                farmer.wake()
                vendor.wake()
            }
            return farmer.log + vendor.log
        }
        assertEquals(play(), play())
    }
}
