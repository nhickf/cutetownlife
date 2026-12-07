package com.creativegrpcx.cutetownlife.core.ai

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Balance
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Inventory
import com.creativegrpcx.cutetownlife.core.sim.OrderSide
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.PlayerAction
import com.creativegrpcx.cutetownlife.core.sim.Tunables
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.reduce
import com.creativegrpcx.cutetownlife.core.sim.wholesaleMidPrice
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * CTL-883: the vendor's afternoon run. After every player's day it fills the board's sell orders for the meat, eggs
 * and fish it plans to list tomorrow, cheapest first, only units that keep through tomorrow; its 05:00 buy then buys
 * only what is still missing. Off, it does nothing new.
 */
class AfternoonBoardTest {
    private val on: Tunables = Balance.DEFAULT.copy(
        stormTenthsPerSeason = emptyMap(),
        boardBrains = Balance.DEFAULT.boardBrains.copy(vendorAfternoonBoard = true),
    )
    private val off: Tunables = on.copy(boardBrains = on.boardBrains.copy(vendorAfternoonBoard = false))
    private val today = GameDate(5)
    private val yesterday = GameDate(4)

    /** A seller (p1) holding [inventory]; a butcher, but any player may post. */
    private fun seller(inventory: Inventory, t: Tunables): Player =
        GameState.newButcher(seed = 1, t).players.single().copy(inventory = inventory)

    private fun vendor(t: Tunables, inventory: Inventory = Inventory()): Player =
        GameState.newVendor(seed = 1, t).players.single().copy(id = "p2", cash = 20_000, inventory = inventory)

    private fun GameState.act(id: String, action: Action): GameState {
        val outcome = reduce(this, PlayerAction(id, action))
        assertNull(outcome.rejection, "$id $action")
        return outcome.state
    }

    private fun GameState.player(id: String): Player = players.first { it.id == id }

    /** p1 posts [units] of [itemId] at the board's middle price plus [above], for [days] days. */
    private fun GameState.post(itemId: String, units: Long, above: Long = 0, days: Int = 2): GameState =
        act("p1", Action.PostOrder(itemId, units, wholesaleMidPrice("p1", itemId) + above, days))

    private fun world(t: Tunables, sellerHolds: Inventory, vendorHolds: Inventory = Inventory()) = GameState(
        date = today,
        players = listOf(seller(sellerHolds, t), vendor(t, vendorHolds)),
        rngState = 1,
        tunables = t,
    )

    private fun VendorBrain.afternoon(week: Map<String, Long>): VendorBrain = apply {
        noteSold(week)
        evening()
    }

    private val mixed = Inventory.of(
        ItemIds.PORK to 8L,
        ItemIds.EGG to 20L,
        ItemIds.TILAPIA to 6L,
        ItemIds.TOMATO to 10L,
        on = today,
    )

    private val week = mapOf(ItemIds.PORK to 6L, ItemIds.TILAPIA to 4L, ItemIds.TOMATO to 10L)

    private fun posted(t: Tunables) = world(t, mixed)
        .post(ItemIds.PORK, 8).post(ItemIds.EGG, 20).post(ItemIds.TILAPIA, 6).post(ItemIds.TOMATO, 10)

    @Test
    fun theRunFillsOnlyTheMeatEggsAndFishPlannedForTomorrow() {
        val brain = VendorBrain(Table(posted(on)), "p2").afternoon(week)

        val bag = brain.state.player("p2").inventory
        assertEquals(6, bag.count(ItemIds.PORK), "its best day of pork")
        assertEquals(4, bag.count(ItemIds.TILAPIA), "its best day of tilapia")
        assertEquals(0, bag.count(ItemIds.EGG), "it sold no eggs last week")
        assertEquals(0, bag.count(ItemIds.TOMATO), "crops come at 05:00, not in the afternoon")
        assertTrue(brain.rejections.isEmpty(), "${brain.rejections}")
    }

    @Test
    fun whatItHoldsComesOffTheRun() {
        val start = world(on, mixed, vendorHolds = Inventory.of(ItemIds.PORK to 2L, on = today)).post(ItemIds.PORK, 8)
        val brain = VendorBrain(Table(start), "p2").afternoon(mapOf(ItemIds.PORK to 6L))
        assertEquals(6, brain.state.player("p2").inventory.count(ItemIds.PORK), "2 held + 4 filled")
    }

    @Test
    fun theCheapestOrderFirst() {
        val start = world(on, mixed).post(ItemIds.PORK, 4).post(ItemIds.PORK, 4, above = 20)
        val cheap = start.board.minBy { it.price }
        val brain = VendorBrain(Table(start), "p2").afternoon(mapOf(ItemIds.PORK to 6L))

        assertTrue(brain.state.board.none { it.id == cheap.id }, "the cheap order went first: ${brain.state.board}")
        assertEquals(2, brain.state.board.single { it.itemId == ItemIds.PORK }.quantity, "2 of the dearer one")
    }

    @Test
    fun onlyUnitsThatKeepThroughTomorrowChangeHands() {
        // Pork keeps 2 days: yesterday's spoils tonight, today's keeps for tomorrow's stall.
        val holds = Inventory.of(ItemIds.PORK to 3L, on = yesterday).add(ItemIds.PORK, 5, today)
        val start = world(on, holds).post(ItemIds.PORK, 8)
        val brain = VendorBrain(Table(start), "p2").afternoon(mapOf(ItemIds.PORK to 10L))

        val bag = brain.state.player("p2").inventory
        assertEquals(5, bag.count(ItemIds.PORK), "only today's 5")
        assertEquals(5, bag.keeping(ItemIds.PORK, today, extraDays = 0), "all of them keep past tonight")
        assertTrue(brain.rejections.isEmpty(), "${brain.rejections}")
    }

    @Test
    fun offTheVendorFillsNothingInTheAfternoon() {
        assertFalse(Balance.DEFAULT.boardBrains.vendorAfternoonBoard, "off by default")
        val start = posted(off)
        val brain = VendorBrain(Table(start), "p2").afternoon(week)
        assertTrue(brain.log.none { it.action is Action.FillOrder }, "${brain.log.map { it.action }}")
        assertEquals(start, brain.state, "no action at all")
    }

    @Test
    fun theFiveOClockBuyTakesOnlyWhatIsStillMissing() {
        // Orders for a day: what the afternoon run doesn't take comes down tonight, so the 05:00 plan can't fill them.
        fun nextMorningWholesale(t: Tunables): Pair<Long, Long> {
            val table = Table(world(t, mixed).post(ItemIds.PORK, 8, days = 1))
            val brain = VendorBrain(table, "p2").afternoon(mapOf(ItemIds.PORK to 6L))
            val filled = brain.state.player("p2").inventory.count(ItemIds.PORK)
            brain.toBed()
            table.apply(PlayerAction("p1", Action.Sleep))
            brain.wake()
            brain.log.clear()
            brain.playDayAwake()
            val bought = brain.log.mapNotNull { it.action as? Action.BuyWholesale }
                .filter { it.itemId == ItemIds.PORK }.sumOf { it.quantity }
            return filled to bought
        }
        val (filledOn, boughtOn) = nextMorningWholesale(on)
        val (filledOff, boughtOff) = nextMorningWholesale(off)
        assertEquals(6, filledOn)
        assertEquals(0, filledOff)
        assertTrue(boughtOff > 0, "without the run the vendor buys its pork at 05:00")
        assertTrue(boughtOn < boughtOff, "with 6 held it buys less: $boughtOn vs $boughtOff")
    }
}
