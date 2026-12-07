package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.data.GameRepository
import com.creativegrpcx.cutetownlife.core.data.NewGame
import com.creativegrpcx.cutetownlife.core.designsystem.ToastType
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Batch
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.OrderSide
import com.creativegrpcx.cutetownlife.core.sim.Outcome
import com.creativegrpcx.cutetownlife.core.sim.PlayerAction
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Wholesale
import com.creativegrpcx.cutetownlife.core.sim.boardFee
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.reduce
import com.creativegrpcx.cutetownlife.core.sim.wholesaleMidPrice
import com.creativegrpcx.cutetownlife.core.testing.FakeGameRepository
import com.creativegrpcx.cutetownlife.core.ui.pesos
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

/** The marketplace board at the Village Hall through the world screen, on the real engine (CTL-823, D-302). */
@OptIn(ExperimentalCoroutinesApi::class)
class BoardViewModelTest {
    @BeforeTest
    fun mainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun reset() = Dispatchers.resetMain()

    /** The fake repository, recording every action the screen sends the engine. */
    private class Recording(private val fake: FakeGameRepository) : GameRepository by fake {
        val sent = mutableListOf<Action>()

        override suspend fun act(action: Action): Outcome? {
            // Today's auto-claim (CTL-880) is not what these tests send.
            if (action !is Action.ClaimDailyGoal) sent += action
            return fake.act(action)
        }
    }

    private val fake = FakeGameRepository()
    private val game = Recording(fake)

    @BeforeTest
    fun aNewFarmer() = runTest { fake.newGame(1, NewGame(role = Role.FARMER)) }

    private fun TestScope.world(): WorldViewModel {
        val viewModel = WorldViewModel(slot = 1, game = game, resources = TestMaps)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
        return viewModel
    }

    private val WorldViewModel.ui get() = state.value
    private val player get() = fake.game.value!!.player
    private val state get() = fake.game.value!!.state

    private fun idOf(role: Role): String = state.players.first { !it.human && it.role == role }.id

    private fun nameOf(id: String): String = state.players.first { it.id == id }.name

    /** Sets the human's cash and puts [goods] in their bag. */
    private fun human(cash: Long, vararg goods: Pair<String, Long>) = fake.update { s ->
        s.copy(
            players = s.players.map { p ->
                if (!p.human) return@map p
                goods.fold(p.copy(cash = cash)) { q, (item, n) -> q.copy(inventory = q.inventory.add(item, n, s.date)) }
            },
        )
    }

    /**
     * The neighbors' morning (core:ai drives it in the game; the fake puts them straight to bed): neighbor [id] wakes,
     * posts [quantity] of [itemId] on [side] at the wholesale midpoint (+[above] pesos) through the engine, and goes back
     * to bed. Returns the order's id.
     */
    private fun neighborPosts(id: String, side: OrderSide, itemId: String, quantity: Long, above: Long = 0): Int {
        var orderId = -1
        fake.update { s ->
            val awake = s.copy(
                players = s.players.map { p ->
                    if (p.id != id) return@map p
                    val stocked = if (side == OrderSide.SELL) p.inventory.add(itemId, quantity, s.date) else p.inventory
                    p.copy(bedtime = null, cash = p.cash + 10_000, inventory = stocked)
                },
            )
            orderId = awake.nextOrderId
            val price = awake.wholesaleMidPrice(id, itemId) + above
            val posted =
                reduce(awake, PlayerAction(id, Action.PostOrder(itemId, quantity, price, days = 3, side = side)))
            assertNull(posted.rejection, "the neighbor's order")
            reduce(posted.state, PlayerAction(id, Action.Sleep)).state
        }
        return orderId
    }

    private fun GameState.order(id: Int) = board.firstOrNull { it.id == id }

    /** Through the test village's door to the ore row (it stands in for the Village Hall), then the board's sheet. */
    private fun WorldViewModel.openBoard(): BoardSheet {
        onAction(WorldAction.Moved(ORE_ROW_DOOR))
        assertEquals("ore-row", ui.map?.id)
        onAction(WorldAction.Moved(BY_THE_BOARD))
        assertEquals(Verb.Board, ui.inReach?.verb)
        assertNull(ui.inReach?.blocked)
        onAction(WorldAction.Use)
        val sheet = assertNotNull(ui.board)
        assertEquals(BoardTab.Orders, sheet.tab)
        assertEquals(BoardFilter.All, sheet.filter)
        return sheet
    }

    @Test
    fun aNeighborsOrderShowsAfterTheNeighborsMorning() = runTest {
        val world = world()
        val empty = world.openBoard()
        assertEquals(emptyList(), empty.orders)
        assertEquals("No orders right now. Neighbors post in the morning.", empty.empty)
        assertTrue(game.sent.isEmpty(), "looking costs nothing")

        val fisher = idOf(Role.FISHER)
        val id = neighborPosts(fisher, OrderSide.SELL, ItemIds.TILAPIA, 6)

        val card = world.ui.board?.orders?.single()
        assertNotNull(card)
        assertEquals(id, card.orderId)
        assertEquals("Sells 6 kg tilapia", card.title)
        assertEquals(nameOf(fisher), card.who)
        assertEquals("3 days left", card.left)
        assertTrue(card.market.startsWith("market sells at ₱"), card.market)
        assertNull(world.ui.board?.empty)
    }

    @Test
    fun theChipsFilterSellAndBuyOrdersAndYourOwnAreUnderMine() = runTest {
        val sell = neighborPosts(idOf(Role.FISHER), OrderSide.SELL, ItemIds.TILAPIA, 6)
        val buy = neighborPosts(idOf(Role.VENDOR), OrderSide.BUY, ItemIds.CABBAGE, 10)
        human(3_000, ItemIds.TOMATO to 8L)
        game.act(Action.PostOrder(ItemIds.TOMATO, 8, state.wholesaleMidPrice("p1", ItemIds.TOMATO), days = 7))
        val world = world()
        val all = world.openBoard()
        assertEquals(setOf(sell, buy), all.orders.map { it.orderId }.toSet(), "your own order isn't among them")
        val wants = all.orders.single { it.orderId == buy }
        assertEquals("Wants 10 kg cabbage", wants.title)
        assertTrue(wants.market.startsWith("market buys at ₱"), wants.market)

        world.onAction(WorldAction.ChooseBoardFilter(BoardFilter.Selling))
        assertEquals(listOf(sell), world.ui.board?.orders?.map { it.orderId })
        world.onAction(WorldAction.ChooseBoardFilter(BoardFilter.Buying))
        assertEquals(listOf(buy), world.ui.board?.orders?.map { it.orderId })

        world.onAction(WorldAction.ChooseBoardTab(BoardTab.Mine))
        val mine = assertNotNull(world.ui.board?.mine?.single())
        assertTrue(mine.title.startsWith("Selling 8 kg tomato at ₱"), mine.title)
        assertEquals("Held on the board: 8 kg tomato", mine.holds)
        assertTrue(mine.left.endsWith("7 days left"), mine.left)
        assertNull(world.ui.board?.empty)
    }

    @Test
    fun buyIsCappedByWhatIsLeftAndTheCashAndSendsTheSteppersAmount() = runTest {
        val fisher = idOf(Role.FISHER)
        val id = neighborPosts(fisher, OrderSide.SELL, ItemIds.TILAPIA, 20)
        val price = state.order(id)!!.price
        human(price * 7 + price / 2)
        val world = world()
        val card = world.openBoard().orders.single()
        assertEquals(7, card.max, "the cash covers 7")
        assertEquals(7, card.amount, "the stepper starts at the most")

        human(price * 100)
        assertEquals(20, world.ui.board?.orders?.single()?.max, "what is left caps it")

        world.onAction(WorldAction.SetOrderAmount(id, 5))
        val five = world.ui.board!!.orders.single()
        assertEquals("Buy 5 kg · ${pesos(price * 5)}", five.button)
        val cashBefore = player.cash
        val fisherCash = state.players.first { it.id == fisher }.cash

        world.onAction(WorldAction.FillBoardOrder(id))

        assertEquals(listOf<Action>(Action.FillOrder(id, 5)), game.sent)
        assertEquals(cashBefore - price * 5, player.cash)
        assertEquals(5, player.inventory.count(ItemIds.TILAPIA))
        assertEquals(15, state.order(id)?.quantity)
        assertEquals(fisherCash + price * 5, state.players.first { it.id == fisher }.cash, "the poster is paid")
        assertEquals("Bought 5 kg tilapia from ${nameOf(fisher)} for ${pesos(price * 5)}.", world.ui.toast?.message)
        assertEquals(15, world.ui.board?.orders?.single()?.amount, "the stepper starts over at the most")
    }

    @Test
    fun theStepperStopsAtTheUnitsThatKeepPastTonight() = runTest {
        // 4 kg of tilapia from day 1 (it keeps 2 days: they spoil tonight, day 2) and 6 kg caught today (CTL-853).
        val id = neighborPosts(idOf(Role.FISHER), OrderSide.SELL, ItemIds.TILAPIA, 4)
        fake.update { s ->
            s.copy(
                date = GameDate(2),
                board = s.board.map {
                    if (it.id != id) it else it.copy(quantity = 10, goods = it.goods + Batch(6, GameDate(2)))
                },
            )
        }
        human(100_000)
        val world = world()
        val card = world.openBoard().orders.single()
        assertEquals("Sells 10 kg tilapia", card.title)
        assertEquals(6, card.max, "only the 6 kg that keep")
        assertEquals(6, card.amount)
        world.onAction(WorldAction.SetOrderAmount(id, 9))
        assertEquals(6, world.ui.board?.orders?.single()?.amount, "the stepper can't go past them")

        world.onAction(WorldAction.FillBoardOrder(id))

        assertEquals(listOf<Action>(Action.FillOrder(id, 6)), game.sent)
        assertEquals(listOf(Batch(6, GameDate(2))), player.inventory.batches[ItemIds.TILAPIA])
        val spoiling = world.ui.board!!.orders.single()
        assertEquals("Sells 4 kg tilapia", spoiling.title)
        assertEquals(0, spoiling.max)
        assertFalse(spoiling.enabled)
        assertEquals(SPOILS_TONIGHT, spoiling.why)
    }

    @Test
    fun withNoCashTheBuyButtonIsOffAndSaysWhy() = runTest {
        val id = neighborPosts(idOf(Role.FISHER), OrderSide.SELL, ItemIds.TILAPIA, 4)
        human(0)
        val world = world()
        val card = world.openBoard().orders.single()
        assertEquals(id, card.orderId)
        assertEquals(0, card.max)
        assertFalse(card.enabled)
        assertEquals("You need ₱${state.order(id)!!.price} for one kg; you have ₱0.", card.why)

        world.onAction(WorldAction.FillBoardOrder(id))
        assertTrue(game.sent.isEmpty())
        assertEquals(ToastType.Warning, world.ui.toast?.type)
    }

    @Test
    fun sellIsCappedByTheBagAndPaysFromTheMoneyTheBoardHolds() = runTest {
        val vendor = idOf(Role.VENDOR)
        val id = neighborPosts(vendor, OrderSide.BUY, ItemIds.CABBAGE, 10)
        val price = state.order(id)!!.price
        val world = world()
        val none = world.openBoard().orders.single()
        assertEquals(0, none.max)
        assertFalse(none.enabled)
        assertEquals("You have no cabbage to sell.", none.why)

        human(500, ItemIds.CABBAGE to 4L)
        val card = world.ui.board!!.orders.single()
        assertEquals(4, card.max, "the bag holds 4 of the 10")
        assertTrue(card.enabled)
        world.onAction(WorldAction.SetOrderAmount(id, 3))
        assertEquals("Sell 3 kg · ${pesos(price * 3)}", world.ui.board?.orders?.single()?.button)
        val held = state.players.first { it.id == vendor }.boardCash

        world.onAction(WorldAction.FillBoardOrder(id))

        assertEquals(listOf<Action>(Action.FillOrder(id, 3)), game.sent)
        assertEquals(500 + price * 3, player.cash)
        assertEquals(1, player.inventory.count(ItemIds.CABBAGE))
        assertEquals(7, state.order(id)?.quantity)
        assertEquals(held - price * 3, state.players.first { it.id == vendor }.boardCash)
        assertEquals("Sold 3 kg cabbage to ${nameOf(vendor)} for ${pesos(price * 3)}.", world.ui.toast?.message)
    }

    @Test
    fun anOrderGoneMeanwhileLeavesTheListAndSendsNothing() = runTest {
        val id = neighborPosts(idOf(Role.FISHER), OrderSide.SELL, ItemIds.TILAPIA, 4)
        human(5_000)
        val world = world()
        world.openBoard()
        val card = world.ui.board!!.orders.single()
        // Filled by someone else between the look and the tap: the screen still sends it, the engine refuses.
        fake.update { s -> s.copy(board = s.board.filter { it.id != id }) }
        assertEquals(emptyList(), world.ui.board?.orders)
        world.onAction(WorldAction.FillBoardOrder(card.orderId))
        assertTrue(game.sent.isEmpty(), "a card no longer on the board sends nothing")
    }

    @Test
    fun takeDownAsksFirstThenSendsCancelOrderAndTheGoodsComeBack() = runTest {
        human(3_000, ItemIds.TOMATO to 8L)
        val price = state.wholesaleMidPrice("p1", ItemIds.TOMATO)
        game.act(Action.PostOrder(ItemIds.TOMATO, 8, price, days = 3))
        val id = state.board.single().id
        assertEquals(0, player.inventory.count(ItemIds.TOMATO))
        game.sent.clear()
        val world = world()
        world.openBoard()
        world.onAction(WorldAction.ChooseBoardTab(BoardTab.Mine))

        world.onAction(WorldAction.TakeDownOrder(id))
        val ask = assertNotNull(world.ui.takeDown)
        assertEquals(
            "Take this order down? The goods come back to your bag. The 3% fee isn't refunded.",
            ask.message,
        )
        assertTrue(game.sent.isEmpty(), "nothing goes before the answer")
        world.onAction(WorldAction.ConfirmTakeDown(takeDown = false))
        assertNull(world.ui.takeDown)
        assertTrue(game.sent.isEmpty())
        assertEquals(id, state.board.single().id)

        world.onAction(WorldAction.TakeDownOrder(id))
        world.onAction(WorldAction.Back)
        assertNull(world.ui.takeDown, "Back keeps it up")
        assertNotNull(world.ui.board, "and the sheet stays")

        world.onAction(WorldAction.TakeDownOrder(id))
        world.onAction(WorldAction.ConfirmTakeDown(takeDown = true))
        assertEquals(listOf<Action>(Action.CancelOrder(id)), game.sent)
        assertTrue(state.board.isEmpty())
        assertEquals(8, player.inventory.count(ItemIds.TOMATO))
        assertEquals("Order down: 8 kg tomato back in your bag.", world.ui.toast?.message)
        assertEquals(emptyList(), world.ui.board?.mine)
        assertEquals(NO_ORDERS_OF_YOURS, world.ui.board?.empty)
    }

    @Test
    fun theNightSummaryNamesBoardSalesAndPurchases() = runTest {
        val buy = neighborPosts(idOf(Role.VENDOR), OrderSide.BUY, ItemIds.CABBAGE, 10)
        val sell = neighborPosts(idOf(Role.FISHER), OrderSide.SELL, ItemIds.TILAPIA, 4)
        human(5_000, ItemIds.CABBAGE to 2L)
        val world = world()
        world.openBoard()
        world.onAction(WorldAction.FillBoardOrder(buy))
        world.onAction(WorldAction.FillBoardOrder(sell))
        assertEquals(2, game.sent.size)
        world.onAction(WorldAction.CloseSheet)
        assertNull(world.ui.board)

        game.act(Action.Sleep)

        val labels = world.ui.night?.today.orEmpty().map { it.label }
        assertTrue("Board sales" in labels, labels.toString())
        assertTrue("Board purchases" in labels, labels.toString())
    }

    /** The board's Post tab (CTL-824). */
    private fun WorldViewModel.openPost(): PostSheet {
        openBoard()
        onAction(WorldAction.ChooseBoardTab(BoardTab.Post))
        return assertNotNull(ui.board?.post)
    }

    private val WorldViewModel.post get() = assertNotNull(ui.board?.post)

    @Test
    fun thePriceStartsAtTheMidpointAndStopsAtTheBandsEnds() = runTest {
        human(3_000, ItemIds.TOMATO to 8L)
        val world = world()
        val post = world.openPost()
        val mid = state.wholesaleMidPrice("p1", ItemIds.TOMATO)
        val min = (mid * state.tunables.boardMinPricePercent + 99) / 100
        val max = mid * state.tunables.boardMaxPricePercent / 100
        assertEquals(OrderSide.SELL, post.side)
        assertEquals(ItemIds.TOMATO, post.selected)
        assertEquals(mid, post.price, "the price starts at the wholesale midpoint")
        assertEquals(min, post.minPrice)
        assertEquals(max, post.maxPrice)
        assertEquals("Allowed ${pesos(min)} to ${pesos(max)} · market middle ${pesos(mid)}", post.band)

        world.onAction(WorldAction.SetPostPrice(1))
        assertEquals(min, world.post.price, "the band's low end")
        world.onAction(WorldAction.SetPostPrice(max + 50))
        assertEquals(max, world.post.price, "the band's high end")
        assertTrue(game.sent.isEmpty(), "choosing sends nothing")
    }

    @Test
    fun iSellIsCappedByTheBagAndTheFeeIsTheBoardFee() = runTest {
        human(3_000, ItemIds.TOMATO to 8L, ItemIds.CABBAGE to 3L)
        val world = world()
        val post = world.openPost()
        assertEquals(listOf("Cabbage", "Tomato"), post.goods.map { it.name }, "the bag's goods the market trades")
        assertEquals("8 kg in your bag · 8 normal", post.goods.last().line)
        world.onAction(WorldAction.SelectPostGood(ItemIds.TOMATO))
        assertEquals(8, world.post.maxQuantity)
        assertEquals(8, world.post.quantity, "I sell starts at all of it")
        world.onAction(WorldAction.SetPostAmount(20))
        assertEquals(8, world.post.quantity, "no more than the bag holds")

        world.onAction(WorldAction.SetPostAmount(5))
        val five = world.post
        val fee = state.tunables.boardFee(5, five.price)
        assertEquals(fee, five.feePesos)
        assertEquals("3% fee · ${pesos(fee)} to the Village Fund", five.fee)
        assertEquals("Post · fee ${pesos(fee)}", five.button)
        assertEquals("Earns ${pesos(5 * five.price)} if all of it sells", five.result)
        assertEquals("Unsold goods come back to your bag when the order comes down.", five.note)
        assertTrue(five.enabled)
    }

    @Test
    fun iWantIsCappedByWhatCashCoversAtThePriceWithTheFee() = runTest {
        human(1_000)
        val world = world()
        assertEquals(NOTHING_TO_POST, world.openPost().empty, "an empty bag has nothing to sell")
        world.onAction(WorldAction.ChoosePostSide(OrderSide.BUY))
        val want = world.post
        assertEquals(Wholesale.goods(state.tunables).size, want.goods.size, "every good the market trades")
        world.onAction(WorldAction.SelectPostGood(ItemIds.CABBAGE))
        val cabbage = world.post
        assertEquals(1, cabbage.quantity, "I want starts at one")
        val price = cabbage.price
        val max = cabbage.maxQuantity
        assertTrue(max * price + state.tunables.boardFee(max, price) <= 1_000, "the cash covers the most")
        assertTrue((max + 1) * price + state.tunables.boardFee(max + 1, price) > 1_000, "and not one more")
        world.onAction(WorldAction.SetPostAmount(10_000))
        assertEquals(max, world.post.quantity)
        assertEquals("Holds ${pesos(max * price)} until filled", world.post.result)

        world.onAction(WorldAction.SetPostPrice(cabbage.maxPrice))
        assertTrue(world.post.maxQuantity < max, "a dearer price covers fewer")
    }

    @Test
    fun postOrderCarriesSideGoodQuantityPriceAndDays() = runTest {
        human(3_000, ItemIds.TOMATO to 8L)
        val world = world()
        world.openPost()
        val price = world.post.price + 2
        world.onAction(WorldAction.SetPostAmount(5))
        world.onAction(WorldAction.SetPostPrice(price))
        world.onAction(WorldAction.ChoosePostDays(7))
        val fee = world.post.feePesos

        world.onAction(WorldAction.PostBoardOrder)

        assertEquals(listOf<Action>(Action.PostOrder(ItemIds.TOMATO, 5, price, 7, OrderSide.SELL)), game.sent)
        assertEquals(3, player.inventory.count(ItemIds.TOMATO), "the goods leave the bag at once")
        assertEquals(3_000 - fee, player.cash)
        val order = state.board.single()
        assertEquals(5, order.quantity)
        assertEquals(state.date.day + 6, order.lastDay)
        assertEquals(BoardTab.Mine, world.ui.board?.tab, "Mine shows the new order")
        assertEquals(
            "Posted: Selling 5 kg tomato at ${pesos(price)}/kg for 7 days. Fee ${pesos(fee)}.",
            world.ui.toast?.message,
        )
        assertEquals(ToastType.Positive, world.ui.toast?.type)
    }

    @Test
    fun aBuyOrderHoldsItsMoneyAtOnce() = runTest {
        human(2_000)
        val world = world()
        world.openPost()
        world.onAction(WorldAction.ChoosePostSide(OrderSide.BUY))
        world.onAction(WorldAction.SelectPostGood(ItemIds.CABBAGE))
        world.onAction(WorldAction.SetPostAmount(10))
        world.onAction(WorldAction.ChoosePostDays(1))
        val post = world.post
        assertEquals("Money not spent comes back to your wallet when the order comes down.", post.note)

        world.onAction(WorldAction.PostBoardOrder)

        assertEquals(
            listOf<Action>(Action.PostOrder(ItemIds.CABBAGE, 10, post.price, 1, OrderSide.BUY)),
            game.sent,
        )
        assertEquals(2_000 - 10 * post.price - post.feePesos, player.cash)
        assertEquals(10 * post.price, player.boardCash)
        assertEquals(OrderSide.BUY, state.board.single().side)
    }

    @Test
    fun withoutCashForTheFeeNothingIsSentAndItSaysWhy() = runTest {
        human(0, ItemIds.TOMATO to 8L)
        val world = world()
        val post = world.openPost()
        assertFalse(post.enabled)
        assertEquals("The fee is ${pesos(post.feePesos)}; you have ₱0.", post.why)
        world.onAction(WorldAction.PostBoardOrder)
        assertTrue(game.sent.isEmpty())
        assertEquals(ToastType.Warning, world.ui.toast?.type)
        assertEquals(post.why, world.ui.toast?.message)
    }

    @Test
    fun theEnginesRefusalToasts() = runTest {
        human(3_000, ItemIds.TOMATO to 8L)
        val world = world()
        world.openPost()
        // 01:55: the 10-minute errand runs past 02:00, so the engine refuses the post.
        fake.update { s ->
            s.copy(players = s.players.map { if (it.human) it.copy(clock = Clock(Clock.DAY_LENGTH - 5)) else it })
        }
        assertTrue(world.post.enabled)

        world.onAction(WorldAction.PostBoardOrder)

        assertEquals(1, game.sent.size, "the screen asks the engine")
        assertTrue(state.board.isEmpty())
        assertEquals(8, player.inventory.count(ItemIds.TOMATO), "nothing left the bag")
        assertEquals(ToastType.Warning, world.ui.toast?.type)
        assertEquals("It's too late for that. Go to bed.", world.ui.toast?.message)
        assertEquals(BoardTab.Post, world.ui.board?.tab)
    }

    private companion object {
        val ORE_ROW_DOOR = Tile(11, 0)
        val BY_THE_BOARD = Tile(11, 2)
    }
}
