package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.sim.BoardOrder
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.OrderSide
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.wholesaleMiddle
import com.creativegrpcx.cutetownlife.core.testing.FakeGameRepository
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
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

/** The phone's Market board app (CTL-825, D-302). */
@OptIn(ExperimentalCoroutinesApi::class)
class PhoneMarketViewModelTest {
    @BeforeTest
    fun mainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun reset() = Dispatchers.resetMain()

    private val game = FakeGameRepository()

    private fun TestScope.world(): WorldViewModel {
        val viewModel = WorldViewModel(slot = 1, game = game, resources = TestMaps)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
        return viewModel
    }

    private val WorldViewModel.market get() = (state.value.phone as PhoneSheet.MarketApp).market

    private fun state(change: (GameState) -> GameState) = game.update(change)

    private fun WorldViewModel.openMarket() {
        onAction(WorldAction.OpenPhone)
        onAction(WorldAction.OpenPhoneApp(PhoneApp.MarketBoard))
    }

    /** Tomato rose by 2 today (a week of history, today's last), cabbage fell by 3, rice stayed. */
    private fun risingAndFalling(): Triple<Long, Long, Long> {
        val s = game.game.value!!.state
        val tomato = s.wholesaleMiddle(ItemIds.TOMATO)
        val cabbage = s.wholesaleMiddle(ItemIds.CABBAGE)
        val rice = s.wholesaleMiddle(ItemIds.RICE)
        state {
            it.copy(
                middleHistory = mapOf(
                    ItemIds.TOMATO to listOf(30L, 31L, 32L, 33L, 34L, tomato - 2, tomato),
                    ItemIds.CABBAGE to listOf(cabbage + 3, cabbage),
                    ItemIds.RICE to listOf(rice, rice),
                ),
            )
        }
        return Triple(tomato, cabbage, rice)
    }

    @Test
    fun theTileOpensThePricesWithEveryTradedGood() = runTest {
        val world = world()
        world.openMarket()
        val market = world.market
        assertEquals(PhoneMarketTab.Prices, market.tab)
        assertNull(market.selected)
        val ids = market.rows.map { it.itemId }
        assertTrue(ItemIds.TOMATO in ids, "crops")
        assertTrue(ItemIds.PORK in ids, "meat, eggs and fish too, not only crops")
        assertTrue(market.rows.all { it.bars.size == 1 && it.change == null && it.move == PriceMove.Flat })
        val home = world.state.value.phone
        assertTrue(home is PhoneSheet.MarketApp)
    }

    @Test
    fun aRisingPriceHasAGreenBarAndAFallingOneARedBar() = runTest {
        val world = world()
        val (tomato, cabbage, rice) = risingAndFalling()
        world.openMarket()
        val rows = world.market.rows.associateBy { it.itemId }

        val up = rows.getValue(ItemIds.TOMATO)
        assertEquals("₱$tomato", up.price)
        assertEquals("+₱2", up.change)
        assertEquals(PriceMove.Up, up.move)
        assertEquals(7, up.bars.size)
        assertEquals(BarTone.Up, up.bars.last().tone)
        assertEquals("₱$tomato", up.bars.last().price, "today's bar is the price shown")
        assertTrue(up.bars.last().today)
        assertTrue(up.bars.dropLast(1).all { it.tone == BarTone.Plain && !it.today })
        assertEquals(100, up.bars.maxOf { it.height })

        val down = rows.getValue(ItemIds.CABBAGE)
        assertEquals("−₱3", down.change)
        assertEquals(PriceMove.Down, down.move)
        assertEquals(BarTone.Down, down.bars.last().tone)
        assertEquals("₱${cabbage + 3}", down.bars.first().price)
        assertEquals(BarTone.Plain, down.bars.first().tone)

        val flat = rows.getValue(ItemIds.RICE)
        assertEquals("±₱0", flat.change)
        assertEquals(PriceMove.Flat, flat.move)
        assertEquals(BarTone.Plain, flat.bars.last().tone, "flat today is a plain bar too")
        assertEquals("₱$rice", flat.price)
    }

    @Test
    fun theForecastIsLockedAtBusinessFour() = runTest {
        val world = world()
        world.openMarket()
        val forecast = world.market.forecast
        assertEquals("Tomorrow's prices · Business 4", forecast?.title)
        assertEquals("Locked", forecast?.note)
        // Nothing to tap: no action targets it, and the Orders tab has none.
        world.onAction(WorldAction.SelectMarketTab(PhoneMarketTab.Orders))
        assertNull(world.market.forecast)
    }

    @Test
    fun theOrdersAreReadOnlyWithTheVillageHallLine() = runTest {
        val world = world()
        world.openMarket()
        world.onAction(WorldAction.SelectMarketTab(PhoneMarketTab.Orders))
        assertEquals("No orders on the board.", world.market.empty)
        assertEquals("Post and fill orders at the Village Hall board", world.market.footer)

        val s = game.game.value!!.state
        val me = s.players.first { it.human }
        val neighbor = s.players.first { !it.human }
        val last = s.date.day + 2
        state {
            it.copy(
                board = listOf(
                    BoardOrder(1, neighbor.id, OrderSide.SELL, ItemIds.TOMATO, 20, 30, last),
                    BoardOrder(2, me.id, OrderSide.BUY, ItemIds.CABBAGE, 10, 25, s.date.day),
                ),
            )
        }
        val market = world.market
        assertNull(market.empty)
        assertEquals("Post and fill orders at the Village Hall board", market.footer)
        val byId = market.orders.associateBy { it.orderId }
        val sells = byId.getValue(1)
        assertEquals("Sells 20 kg tomato", sells.title)
        assertEquals(neighbor.name, sells.who)
        assertEquals("3 days left", sells.left)
        assertEquals("₱30/kg", sells.price)
        assertTrue(sells.market.startsWith("market sells at ₱"), sells.market)
        assertTrue(!sells.mine)

        val wants = byId.getValue(2)
        assertEquals("Wants 10 kg cabbage", wants.title)
        assertEquals("You", wants.who)
        assertEquals("last day", wants.left)
        assertTrue(wants.market.startsWith("market buys at ₱"), wants.market)
        assertTrue(wants.mine)
    }

    @Test
    fun aGoodOpensItsChartAndBackReturnsToTheList() = runTest {
        val world = world()
        risingAndFalling()
        world.openMarket()
        world.onAction(WorldAction.SelectMarketGood(ItemIds.TOMATO))
        assertEquals(ItemIds.TOMATO, world.market.selected?.itemId)
        assertEquals(7, world.market.selected?.bars?.size)

        // Esc from the large chart: back to the list first, then home.
        world.onAction(WorldAction.Back)
        assertTrue(world.state.value.phone is PhoneSheet.MarketApp)
        assertNull(world.market.selected)
        world.onAction(WorldAction.Back)
        assertTrue(world.state.value.phone is PhoneSheet.Home)

        world.onAction(WorldAction.OpenPhoneApp(PhoneApp.MarketBoard))
        world.onAction(WorldAction.SelectMarketGood(ItemIds.RICE))
        world.onAction(WorldAction.SelectMarketGood(null))
        assertNull(world.market.selected)
        world.onAction(WorldAction.PhoneBackToHome)
        assertTrue(world.state.value.phone is PhoneSheet.Home)
    }
}
