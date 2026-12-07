package com.creativegrpcx.cutetownlife.core.ai

import com.creativegrpcx.cutetownlife.core.model.ItemCategory
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Animal
import com.creativegrpcx.cutetownlife.core.sim.AnimalKind
import com.creativegrpcx.cutetownlife.core.sim.Balance
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Inventory
import com.creativegrpcx.cutetownlife.core.sim.OrderSide
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.PlayerAction
import com.creativegrpcx.cutetownlife.core.sim.Tunables
import com.creativegrpcx.cutetownlife.core.sim.Wholesale
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.displayRoom
import com.creativegrpcx.cutetownlife.core.sim.feedPrice
import com.creativegrpcx.cutetownlife.core.sim.reduce
import com.creativegrpcx.cutetownlife.core.sim.wholesaleMidPrice
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * CTL-501 (Design Review E4, choice b): vendors and butchers post buy orders, farmers fill them before wholesale.
 * CTL-508: vendors post them for meat and eggs too while a butcher is in the world, and butchers fill them.
 */
class BuyOrdersTest {
    // A village without fish (CTL-701): a vendor's spare cash goes to the crops these tests are about, not tilapia.
    private val t = Balance.DEFAULT.copy(
        stormTenthsPerSeason = emptyMap(),
        villageDemand = Balance.DEFAULT.villageDemand.filterKeys { Catalog.item(it).category != ItemCategory.FISH },
    )

    private fun farmer(inventory: Inventory = Inventory()): Player =
        GameState.newFarmer(seed = 1, t).players.single().copy(inventory = inventory)

    private fun vendor(soldYesterday: Map<String, Long> = emptyMap()): Player =
        GameState.newVendor(seed = 1, t).players.single().copy(id = "p2", soldYesterday = soldYesterday)

    private fun world(vararg players: Player, tunables: Tunables = t) =
        GameState(players = players.toList(), rngState = 1, tunables = tunables)

    private fun GameState.act(id: String, action: Action): GameState {
        val outcome = reduce(this, PlayerAction(id, action))
        assertNull(outcome.rejection, "$id $action")
        return outcome.state
    }

    private fun GameState.player(id: String): Player = players.first { it.id == id }

    @Test
    fun aFarmerWithCornFillsAnOpenBuyOrderBeforeSellingWholesale() {
        val posted = world(farmer(Inventory.of(ItemIds.CORN to 10L)), vendor())
        val price = posted.wholesaleMidPrice("p2", ItemIds.CORN)
        val start = posted.act("p2", Action.PostOrder(ItemIds.CORN, 6, price, days = 2, side = OrderSide.BUY))
        val brain = FarmerBrain(Table(start), "p1")
        brain.playDay()

        val fill = brain.log.indexOfFirst { it.action is Action.FillOrder }
        val sale = brain.log.indexOfFirst { (it.action as? Action.SellWholesale)?.itemId == ItemIds.CORN }
        assertTrue(fill >= 0, "${brain.log.map { it.action }}")
        assertTrue(sale == -1 || fill < sale, "the buy order first: ${brain.log.map { it.action }}")
        assertTrue(brain.state.board.isEmpty(), "filled: ${brain.state.board}")
        assertEquals(6, brain.state.player("p2").inventory.count(ItemIds.CORN))
        assertEquals(0, brain.state.player("p2").boardCash, "the money the order held went to the farmer")
        assertEquals(0, brain.state.player("p1").inventory.count(ItemIds.CORN), "the other 4 sold wholesale")
        assertTrue(brain.rejections.isEmpty(), "${brain.rejections}")
    }

    @Test
    fun aFarmerLeavesABuyOrderThatPaysLessThanTheWholesaleMarket() {
        val posted = world(farmer(Inventory.of(ItemIds.CORN to 10L)), vendor())
        val low = (posted.wholesaleMidPrice("p2", ItemIds.CORN) + 1) / 2 // the board's lowest price
        val start = posted.act("p2", Action.PostOrder(ItemIds.CORN, 6, low, days = 2, side = OrderSide.BUY))
        val brain = FarmerBrain(Table(start), "p1")
        brain.playDay()
        assertTrue(brain.log.none { it.action is Action.FillOrder })
        assertEquals(6, brain.state.board.single().quantity)
        assertTrue(brain.rejections.isEmpty(), "${brain.rejections}")
    }

    @Test
    fun aVendorPostsBuyOrdersForTheNextDaysCropsAtTheMiddlePrice() {
        // A farmer holding cabbage can fill it (CTL-611).
        val start = world(
            farmer(Inventory.of(ItemIds.CABBAGE to 30L)),
            vendor(soldYesterday = mapOf(ItemIds.CABBAGE to 12L, ItemIds.PORK to 5L)),
        )
        val brain = VendorBrain(Table(start), "p2")
        brain.playDay()

        val posts = brain.log.filter { (it.action as? Action.PostOrder)?.side == OrderSide.BUY }
        val order = brain.state.board.single()
        assertEquals(1, posts.size, "cabbage only: no butcher to fill meat (CTL-508)")
        assertEquals(OrderSide.BUY, order.side)
        assertEquals(ItemIds.CABBAGE, order.itemId)
        assertTrue(order.quantity in 1..12L * t.brainOrderDays, "${order.quantity}")
        assertEquals(start.date.day + t.brainOrderDays - 1, order.lastDay)
        assertEquals(order.quantity * order.price, brain.state.player("p2").boardCash)
        // The middle price: above what the wholesale market pays, below what it charges a vendor.
        val stock = Wholesale.normalStock(t, start.population, ItemIds.CABBAGE)
        val sell = Wholesale.sellPrice(t, start.population, ItemIds.CABBAGE, stock)
        val buy = Wholesale.buyPrice(t, start.population, ItemIds.CABBAGE, stock, posts.single().at)
        assertTrue(order.price > sell && order.price < buy, "$sell < ${order.price} < $buy")
        // Posted after the morning's stall: today's goods were already bought and listed.
        val stocked = brain.log.indexOfFirst { it.action is Action.StockStall }
        assertTrue(stocked in 0 until brain.log.indexOf(posts.single()), "${brain.log.map { it.action }}")
        assertTrue(brain.rejections.isEmpty(), "${brain.rejections}")
    }

    @Test
    fun aVendorWhoseOpenOrderStillWantsTheNextDaysPostsNoMore() {
        val posted = world(farmer(), vendor(soldYesterday = mapOf(ItemIds.CABBAGE to 12L)))
        val price = posted.wholesaleMidPrice("p2", ItemIds.CABBAGE)
        val units = 12L * t.brainOrderDays
        val start = posted.act("p2", Action.PostOrder(ItemIds.CABBAGE, units, price, days = 2, side = OrderSide.BUY))
        val brain = VendorBrain(Table(start), "p2")
        brain.playDay()
        assertEquals(start.board, brain.state.board, "the open order already wants the next days' cabbage")
        assertTrue(brain.rejections.isEmpty(), "${brain.rejections}")
    }

    @Test
    fun withBrainOrderDaysZeroAVendorPostsNoBuyOrder() {
        val start = world(
            farmer(),
            vendor(soldYesterday = mapOf(ItemIds.CABBAGE to 12L)),
            tunables = t.copy(brainOrderDays = 0),
        )
        val brain = VendorBrain(Table(start), "p2")
        brain.playDay()
        assertTrue(brain.state.board.isEmpty())
        assertTrue(brain.rejections.isEmpty(), "${brain.rejections}")
    }

    @Test
    fun aVendorWithNoFarmerAroundPostsNoBuyOrder() {
        // No one would fill it: the fee and the money held would be lost for nothing (a lone vendor's game).
        val brain = VendorBrain(Table(world(vendor(soldYesterday = mapOf(ItemIds.CABBAGE to 12L)))), "p2")
        brain.playDay()
        assertTrue(brain.state.board.isEmpty())
        assertTrue(brain.rejections.isEmpty(), "${brain.rejections}")
    }

    @Test
    fun byDefaultAButcherPostsNoSellOrders() {
        assertFalse(Balance.DEFAULT.butcherPostsSellOrders)
        val today = GameState.newButcher(seed = 1, t).date
        val butcher = GameState.newButcher(seed = 1, t).players.single()
            .let { it.copy(inventory = Inventory().add(ItemIds.PORK, 80, today)) }
        val brain = ButcherBrain(Table(world(butcher, vendor(soldYesterday = mapOf(ItemIds.PORK to 8L)))), "p1")
        brain.playDay()
        assertTrue(brain.state.board.none { it.side == OrderSide.SELL }, "${brain.state.board}")
        assertTrue(brain.rejections.isEmpty(), "${brain.rejections}")
    }

    /** Two pigs and a full coop, with exactly today's feed: after feeding, none is left for the next days. */
    private fun butcherWithAFullHerd(): Player {
        val butcher = GameState.newButcher(seed = 1, t).players.single()
        val animals = List(2) { Animal(it + 1, AnimalKind.PIG) } +
            List(butcher.coopCapacity) { Animal(it + 3, AnimalKind.CHICKEN) }
        return butcher.copy(id = "p2", animals = animals, feedGrams = animals.sumOf { it.feedGrams(t) })
    }

    @Test
    fun aButcherPostsACornBuyOrderOnlyWhileCornCostsLessThanFeed() {
        // CTL-881: a kilo of corn feeds like 2 kg of feed, so the ceiling is the feed that 2 kg cost (with the board's
        // fee). Scarce corn (a tenth of the normal stock) is above it: the feed store stays cheaper.
        val t0 = world(farmer(), butcherWithAFullHerd())
        val normalCorn = t0.wholesaleStock.getValue(ItemIds.CORN)
        fun ceilingHolds(state: GameState) = state.wholesaleMidPrice("p2", ItemIds.CORN) * (100 + t.boardFeePercent) *
            1_000 < state.feedPrice(state.player("p2"), 1) * 100 * t.livestock.cornFeedPermille
        val scarce = t0.copy(wholesaleStock = t0.wholesaleStock + (ItemIds.CORN to normalCorn / 10))
        assertTrue(!ceilingHolds(scarce), "scarce corn is above the ceiling")
        val brain = ButcherBrain(Table(scarce), "p2").apply { playDay() }
        assertTrue(brain.state.board.none { it.side == OrderSide.BUY }, "${brain.state.board}")
        assertTrue(brain.rejections.isEmpty(), "${brain.rejections}")

        // At the normal stock corn's middle price is above a kilo of feed but below the 2 kg a kilo of corn replaces:
        // the butcher now wants corn at the usual price too (the corn chain can close, PR #263).
        val normal = t0
        assertTrue(normal.wholesaleMidPrice("p2", ItemIds.CORN) > normal.feedPrice(normal.player("p2"), 1))
        assertTrue(ceilingHolds(normal), "corn at its normal stock is under the new ceiling")
        val usual = ButcherBrain(Table(normal), "p2").apply { playDay() }
        assertEquals(ItemIds.CORN, usual.state.board.single { it.side == OrderSide.BUY }.itemId)

        // A corn glut at the wholesale market puts its middle price below feed: the butcher wants the next days' corn.
        val glut = normal.copy(wholesaleStock = normal.wholesaleStock + (ItemIds.CORN to 100_000L))
        assertTrue(glut.wholesaleMidPrice("p2", ItemIds.CORN) * 103 < glut.feedPrice(glut.player("p2"), 1) * 100)
        val cheap = ButcherBrain(Table(glut), "p2").apply { playDay() }
        val order = cheap.state.board.single()
        assertEquals(OrderSide.BUY, order.side)
        assertEquals(ItemIds.CORN, order.itemId)
        val daily = glut.player("p2").animals.sumOf { it.feedGrams(t) }
        val perKg = t.livestock.cornFeedPermille // CTL-881: a kilo of corn feeds like 2 kg of feed
        assertEquals((daily * t.brainOrderDays + perKg - 1) / perKg, order.quantity, "the herd's need, in kilos")
        assertTrue(cheap.rejections.isEmpty(), "${cheap.rejections}")
    }

    /** A butcher (p1) holding [units] of each of [goods], all from today. */
    private fun butcher(units: Long, vararg goods: String): Player {
        val start = GameState.newButcher(seed = 1, t)
        val butcher = start.players.single()
        val inventory = goods.fold(Inventory()) { held, itemId -> held.add(itemId, units, start.date) }
        return butcher.copy(inventory = inventory)
    }

    @Test
    fun aButcherFillsAPorkBuyOrderBeforeSellingAndKeepsWhatItsStallShows() {
        val posted = world(butcher(80, ItemIds.PORK), vendor().copy(cash = 50_000))
        val price = posted.wholesaleMidPrice("p2", ItemIds.PORK)
        val start = posted.act("p2", Action.PostOrder(ItemIds.PORK, 30, price, days = 2, side = OrderSide.BUY))
        val room = start.displayRoom("p1", ItemIds.PORK)
        // Today's room and tomorrow's (pork keeps 2 days) leave at least 30 kg the stall won't sell.
        assertTrue(room in 1L..25L, "the stall can't show all 80 kg in two days: $room")
        assertEquals(80 - 2 * room, start.butcherSurplus("p1", ItemIds.PORK))
        val brain = ButcherBrain(Table(start), "p1")
        brain.playDay()

        val actions = brain.log.map { it.action }
        val fill = actions.indexOfFirst { it is Action.FillOrder }
        val sale = actions.indexOfFirst {
            (it as? Action.SellWholesale)?.itemId == ItemIds.PORK || (it as? Action.StockStall)?.itemId == ItemIds.PORK
        }
        assertTrue(fill >= 0 && fill < sale, "the buy order first: $actions")
        assertTrue(brain.state.board.isEmpty(), "filled: ${brain.state.board}")
        assertEquals(30, brain.state.player("p2").inventory.count(ItemIds.PORK))
        val listed = brain.state.player("p1").stall!!.listings.filter { it.itemId == ItemIds.PORK }
        assertEquals(room, listed.sumOf { listing -> listing.batches.sumOf { it.quantity } }, "the stall still full")
        assertTrue(brain.rejections.isEmpty(), "${brain.rejections}")
    }

    @Test
    fun aButcherLeavesAPorkBuyOrderThatPaysLessThanTheWholesaleMarket() {
        val posted = world(butcher(80, ItemIds.PORK), vendor().copy(cash = 50_000))
        val low = (posted.wholesaleMidPrice("p2", ItemIds.PORK) + 1) / 2 // the board's lowest price
        val start = posted.act("p2", Action.PostOrder(ItemIds.PORK, 30, low, days = 2, side = OrderSide.BUY))
        val brain = ButcherBrain(Table(start), "p1")
        brain.playDay()
        assertTrue(brain.log.none { it.action is Action.FillOrder }, "${brain.log.map { it.action }}")
        assertEquals(30, brain.state.board.single().quantity)
        assertTrue(brain.rejections.isEmpty(), "${brain.rejections}")
    }

    @Test
    fun aButcherKeepsForItsStallThePorkItWillSellThere() {
        // 30 kg: today's room and tomorrow's take it all, and the stall pays more than the order.
        val posted = world(butcher(30, ItemIds.PORK), vendor().copy(cash = 50_000))
        val price = posted.wholesaleMidPrice("p2", ItemIds.PORK)
        val start = posted.act("p2", Action.PostOrder(ItemIds.PORK, 10, price, days = 2, side = OrderSide.BUY))
        assertEquals(0, start.butcherSurplus("p1", ItemIds.PORK))
        val brain = ButcherBrain(Table(start), "p1")
        brain.playDay()
        assertTrue(brain.log.none { it.action is Action.FillOrder }, "${brain.log.map { it.action }}")
        assertEquals(10, brain.state.board.single().quantity)
        assertTrue(brain.rejections.isEmpty(), "${brain.rejections}")
    }

    @Test
    fun aVendorPostsMeatAndEggBuyOrdersOnlyWithAButcherInTheWorld() {
        val sold = mapOf(ItemIds.PORK to 5L, ItemIds.EGG to 10L, ItemIds.CHICKEN_MEAT to 4L)
        val alone = VendorBrain(Table(world(farmer(), vendor(soldYesterday = sold))), "p2").apply { playDay() }
        assertTrue(alone.state.board.isEmpty(), "no butcher to fill them: ${alone.state.board}")
        assertTrue(alone.rejections.isEmpty(), "${alone.rejections}")

        // A butcher whose stall will sell all it has fills none either.
        val selling = world(butcher(0), vendor(soldYesterday = sold).copy(cash = 50_000))
        val idle = VendorBrain(Table(selling), "p2").apply { playDay() }
        assertTrue(idle.state.board.isEmpty(), "no surplus to fill them: ${idle.state.board}")

        val goods = arrayOf(ItemIds.PORK, ItemIds.EGG, ItemIds.CHICKEN_MEAT)
        val start = world(butcher(500, *goods), vendor(soldYesterday = sold).copy(cash = 50_000)) // the orders' money
        goods.forEach { assertTrue(start.butcherSurplus("p1", it) > 0, it) }
        val brain = VendorBrain(Table(start), "p2").apply { playDay() }
        val orders = brain.state.board.filter { it.side == OrderSide.BUY && it.playerId == "p2" }
        assertEquals(sold.keys, orders.map { it.itemId }.toSet(), "${brain.state.board}")
        orders.forEach { order ->
            assertTrue(order.quantity in 1..sold.getValue(order.itemId) * t.brainOrderDays, "$order")
        }
        assertTrue(brain.rejections.isEmpty(), "${brain.rejections}")
    }
}
