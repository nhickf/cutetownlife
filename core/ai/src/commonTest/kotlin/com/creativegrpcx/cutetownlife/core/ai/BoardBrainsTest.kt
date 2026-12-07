package com.creativegrpcx.cutetownlife.core.ai

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Animal
import com.creativegrpcx.cutetownlife.core.sim.AnimalKind
import com.creativegrpcx.cutetownlife.core.sim.Balance
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Inventory
import com.creativegrpcx.cutetownlife.core.sim.OrderSide
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.PlayerAction
import com.creativegrpcx.cutetownlife.core.sim.Quality
import com.creativegrpcx.cutetownlife.core.sim.Wholesale
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.displayRoom
import com.creativegrpcx.cutetownlife.core.sim.reduce
import com.creativegrpcx.cutetownlife.core.sim.wholesaleMidPrice
import kotlin.math.floor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** CTL-408 (Design Review E4): farmers post on the marketplace board, vendors and butchers fill before wholesale. */
class BoardBrainsTest {
    private val t = Balance.DEFAULT.copy(stormTenthsPerSeason = emptyMap())

    private fun farmer(inventory: Inventory = Inventory()): Player =
        GameState.newFarmer(seed = 1, t).players.single().copy(inventory = inventory)

    private fun vendor(soldYesterday: Map<String, Long> = emptyMap()): Player =
        GameState.newVendor(seed = 1, t).players.single().copy(id = "p2", soldYesterday = soldYesterday)

    private fun world(vararg players: Player) = GameState(players = players.toList(), rngState = 1, tunables = t)

    private fun GameState.act(id: String, action: Action): GameState {
        val outcome = reduce(this, PlayerAction(id, action))
        assertNull(outcome.rejection, "$id $action")
        return outcome.state
    }

    @Test
    fun aFarmerPostsTodaysNormalHarvestUpToWhatTheVendorsSoldAndSellsTheRestWholesale() {
        val today = GameState.newFarmer(seed = 1, t).date
        val harvest = Inventory()
            .add(ItemIds.CABBAGE, 30, today)
            .add(ItemIds.CABBAGE, 5, today, Quality.SILVER)
        val start = world(farmer(harvest), vendor(soldYesterday = mapOf(ItemIds.CABBAGE to 12L)))
        val price = start.wholesaleMidPrice("p1", ItemIds.CABBAGE)
        val brain = FarmerBrain(Table(start), "p1")
        brain.playDay()

        val order = brain.state.board.single()
        assertEquals(OrderSide.SELL, order.side)
        // CTL-611: a day's sales for each day the order covers (no cabbage growing: the next harvest is days away).
        assertEquals(12L * t.brainOrderDays, order.quantity, "what the vendor sold yesterday, for the order's days")
        assertEquals(price, order.price, "the middle of the wholesale quotes")
        assertTrue(order.goods.all { it.quality == Quality.NORMAL }, "silver goes to the wholesale market")
        assertEquals(0, brain.state.players.first { it.id == "p1" }.inventory.count(ItemIds.CABBAGE))
        assertTrue(brain.rejections.isEmpty(), "${brain.rejections}")
    }

    @Test
    fun aFarmerWithNoVendorAroundSellsItAllWholesaleAsBefore() {
        val today = GameState.newFarmer(seed = 1, t).date
        val brain = FarmerBrain(Table(world(farmer(Inventory().add(ItemIds.CABBAGE, 30, today)))), "p1")
        brain.playDay()
        assertTrue(brain.state.board.isEmpty())
        assertTrue(brain.log.none { it.action is Action.PostOrder })
    }

    @Test
    fun withBrainOrderDaysZeroAFarmerPostsNothingAndSellsItAllWholesale() {
        val today = GameState.newFarmer(seed = 1, t).date
        val start = world(
            farmer(Inventory().add(ItemIds.CABBAGE, 30, today)),
            vendor(soldYesterday = mapOf(ItemIds.CABBAGE to 12L)),
        ).let { it.copy(tunables = it.tunables.copy(brainOrderDays = 0)) }
        val brain = FarmerBrain(Table(start), "p1")
        brain.playDay()
        assertTrue(brain.state.board.isEmpty())
        assertTrue(brain.log.none { it.action is Action.PostOrder })
        assertEquals(0, brain.state.players.first { it.id == "p1" }.inventory.count(ItemIds.CABBAGE))
        assertTrue(brain.rejections.isEmpty(), "${brain.rejections}")
    }

    /**
     * A butcher with [beyondStall] more kilos of today's pork than its stall can show today and tomorrow (its surplus,
     * CTL-885), and a vendor who sold 8; with [posting], butchers post sell orders (CTL-411, off by default since
     * CTL-501).
     */
    private fun butcherWithMeat(beyondStall: Long = 20, posting: Boolean = true): GameState {
        val today = GameState.newButcher(seed = 1, t).date
        val butcher = GameState.newButcher(seed = 1, t).players.single()
        val room = world(butcher).displayRoom(butcher.id, ItemIds.PORK)
        val meat = butcher.copy(inventory = Inventory().add(ItemIds.PORK, 2 * room + beyondStall, today))
        return world(meat, vendor(soldYesterday = mapOf(ItemIds.PORK to 8L)))
            .let { it.copy(tunables = it.tunables.copy(butcherPostsSellOrders = posting)) }
    }

    private fun GameState.porkListed(): Long = players.first { it.id == "p1" }.stall?.listings.orEmpty()
        .filter { it.itemId == ItemIds.PORK }.sumOf { it.quantity }

    /** The middle of the wholesale quotes for pork as a vendor meets them: 05:00, the market at its normal stock. */
    private fun GameState.morningMid(): Long {
        val normal = Wholesale.normalStock(t, population, ItemIds.PORK)
        val buy = Wholesale.buyPrice(t, population, ItemIds.PORK, normal, Clock.at(5, 0))
        val sell = Wholesale.sellPrice(t, population, ItemIds.PORK, normal)
        return floor((buy + sell) / 2 + 0.5).toLong()
    }

    @Test
    fun aButcherPostsTodaysMeatAtTheMorningMidpointUpToWhatTheVendorsSoldAndStallsTheRest() {
        val start = butcherWithMeat()
        val brain = ButcherBrain(Table(start), "p1")
        brain.playDay()

        val order = brain.state.board.single()
        assertEquals(OrderSide.SELL, order.side)
        assertEquals(ItemIds.PORK, order.itemId)
        assertEquals(8, order.quantity, "what the vendor sold yesterday")
        assertEquals(start.morningMid(), order.price, "the middle of the wholesale quotes a vendor meets")
        val quote = Wholesale.buyPrice(
            t,
            start.population,
            ItemIds.PORK,
            Wholesale.normalStock(t, start.population, ItemIds.PORK),
            Clock.at(5, 0),
        )
        assertTrue(order.price < quote, "a vendor fills it before buying wholesale")
        assertEquals(start.date.day + t.brainOrderDays - 1, order.lastDay)
        val room = start.displayRoom("p1", ItemIds.PORK)
        assertEquals(room, brain.state.porkListed(), "the stall shows its display room")
        assertTrue(brain.rejections.isEmpty(), "${brain.rejections}")
    }

    @Test
    fun aButcherKeepsWhatItsStallCanShowTodayAndTomorrowOffTheBoard() {
        val start = butcherWithMeat(beyondStall = 3)
        val brain = ButcherBrain(Table(start), "p1")
        brain.playDay()
        assertEquals(3, brain.state.board.single().quantity, "only what the stall can't show today or tomorrow")

        val none = butcherWithMeat(beyondStall = 0)
        val stalled = ButcherBrain(Table(none), "p1").apply { playDay() }
        assertTrue(stalled.state.board.isEmpty(), "${stalled.state.board}")
        assertEquals(none.displayRoom("p1", ItemIds.PORK), stalled.state.porkListed(), "the rest waits for tomorrow")
        assertTrue(brain.rejections.isEmpty() && stalled.rejections.isEmpty())
    }

    @Test
    fun afterTheVendorsEmptiedTheMarketAButcherStillPostsAtTheMorningMidpoint() {
        // The vendors bought the market's pork today: today's midpoint is far above tomorrow's 05:00 quote.
        val start = butcherWithMeat().let { it.copy(wholesaleStock = it.wholesaleStock + (ItemIds.PORK to 1L)) }
        val brain = ButcherBrain(Table(start), "p1")
        brain.playDay()
        val order = brain.state.board.single()
        assertEquals(start.morningMid(), order.price)
        assertTrue(order.price < start.wholesaleMidPrice("p1", ItemIds.PORK), "below today's emptied market")
        assertTrue(brain.rejections.isEmpty(), "${brain.rejections}")
    }

    @Test
    fun withBrainOrderDaysZeroAButcherPostsNothing() {
        val start = butcherWithMeat().let { it.copy(tunables = it.tunables.copy(brainOrderDays = 0)) }
        val brain = ButcherBrain(Table(start), "p1")
        brain.playDay()
        assertTrue(brain.state.board.isEmpty())
        assertTrue(brain.log.none { it.action is Action.PostOrder })
        assertTrue(brain.rejections.isEmpty(), "${brain.rejections}")
    }

    @Test
    fun aVendorFillsACheaperOrderBeforeBuyingWholesale() {
        // A farmer's cabbage at the board's lowest price, half the wholesale midpoint: the vendor's plan takes it first.
        val posted = world(farmer(Inventory.of(ItemIds.CABBAGE to 20L)), vendor())
        val cheap = (posted.wholesaleMidPrice("p1", ItemIds.CABBAGE) + 1) / 2
        val start = posted.act("p1", Action.PostOrder(ItemIds.CABBAGE, 20, cheap, days = 2))
        val farmerCash = start.players.first { it.id == "p1" }.cash
        val brain = VendorBrain(Table(start), "p2")
        brain.playDay()

        val fills = brain.log.filter { it.action is Action.FillOrder }
        assertTrue(fills.isNotEmpty(), "${brain.log.map { it.action }}")
        val bought = 20 - (brain.state.board.firstOrNull()?.quantity ?: 0L)
        assertEquals(farmerCash + bought * cheap, brain.state.players.first { it.id == "p1" }.cash)
        val firstFill = brain.log.indexOfFirst { it.action is Action.FillOrder }
        val cabbageBuy = brain.log.indexOfFirst { (it.action as? Action.BuyWholesale)?.itemId == ItemIds.CABBAGE }
        assertTrue(cabbageBuy == -1 || cabbageBuy > firstFill, "the board first")
        assertTrue(brain.rejections.isEmpty(), "${brain.rejections}")
    }

    @Test
    fun aButcherFillsCornBelowTheFeedPrice() {
        val butcher = GameState.newButcher(seed = 1, t).players.single().copy(
            id = "p2",
            animals = List(4) { Animal(it + 1, AnimalKind.CHICKEN) },
        )
        // Corn at the board's lowest price, half the wholesale midpoint: below the feed store's price a kilo.
        val posted = world(farmer(Inventory.of(ItemIds.CORN to 10L)), butcher)
        val cheap = (posted.wholesaleMidPrice("p1", ItemIds.CORN) + 1) / 2
        val start = posted.act("p1", Action.PostOrder(ItemIds.CORN, 10, price = cheap, days = 2))
        val brain = ButcherBrain(Table(start), "p2")
        brain.playDay()
        assertTrue(brain.log.any { it.action is Action.FillOrder }, "${brain.log.map { it.action }}")
        assertTrue(brain.log.none { it.action is Action.BuyFeed }, "the corn feeds the flock")
        assertTrue(brain.rejections.isEmpty(), "${brain.rejections}")
    }
}
