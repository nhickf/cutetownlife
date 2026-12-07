package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.designsystem.ToastType
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.EconomyEvent
import com.creativegrpcx.cutetownlife.core.sim.EconomyEventKind
import com.creativegrpcx.cutetownlife.core.sim.HeldTool
import com.creativegrpcx.cutetownlife.core.sim.Plot
import com.creativegrpcx.cutetownlife.core.sim.Tool
import com.creativegrpcx.cutetownlife.core.sim.Upgrade
import com.creativegrpcx.cutetownlife.core.sim.Wholesale
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.tool
import com.creativegrpcx.cutetownlife.core.sim.wholesaleBuyTotal
import com.creativegrpcx.cutetownlife.core.testing.FakeGameRepository
import com.creativegrpcx.cutetownlife.core.ui.pesos
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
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

/** The wholesale market and the Hardware Store through the world screen, on the real engine (CTL-603). */
@OptIn(ExperimentalCoroutinesApi::class)
class ShopsViewModelTest {
    @BeforeTest
    fun mainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun reset() = Dispatchers.resetMain()

    private val game = FakeGameRepository()

    /** The slot is open before each test, so a test can set its game up before the screen opens it (again). */
    @BeforeTest
    fun openTheSlot() = runTest { game.open(1) }

    private fun TestScope.world(): WorldViewModel {
        val viewModel = WorldViewModel(slot = 1, game = game, resources = TestMaps)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
        return viewModel
    }

    private val WorldViewModel.ui get() = state.value
    private val player get() = game.game.value!!.player
    private val engine get() = game.game.value!!.state

    /** Walks from the village through [door] (the market's at (2, 0), the store's at (4, 0)) to its counter. */
    private fun WorldViewModel.enter(door: Tile) {
        onAction(WorldAction.Moved(door))
    }

    /** At the counter: talk, then Shop. */
    private fun WorldViewModel.shop() {
        assertEquals(Verb.Talk, ui.inReach?.verb)
        onAction(WorldAction.Use)
        assertNotNull(ui.talk, "the talk box opens first")
        onAction(WorldAction.Shop)
    }

    private suspend fun waitUntil(hour: Int) {
        game.act(Action.Wait((hour - 5) * 60 - player.clock.minutes))
    }

    @Test
    fun theMarketCounterOpensRudysTalkBoxThenTheSheet() = runTest {
        val world = world()
        world.enter(MARKET_DOOR)
        assertEquals("market", world.ui.map?.id)
        assertEquals("Rudy", world.ui.clerk?.name, "Rudy stands at the counter while the market is open")
        world.onAction(WorldAction.Use)
        val talk = assertNotNull(world.ui.talk)
        assertEquals("Rudy", talk.name)
        assertEquals("Wholesale market manager", talk.role)
        assertNull(world.ui.market)

        world.onAction(WorldAction.Shop)
        assertNull(world.ui.talk)
        val sheet = assertNotNull(world.ui.market)
        assertEquals(MarketTab.Buy, sheet.tab)
        assertEquals(Tone.Info, sheet.tone)
        assertEquals(Wholesale.goods(engine.tunables).size, sheet.rows.size)
        assertEquals("10 min · 2 stamina · cash ${pesos(player.cash)}", sheet.cost)

        world.onAction(WorldAction.CloseSheet)
        assertNull(world.ui.market)
    }

    @Test
    fun buyingMoreThanTheStockIsRefusedWithTheEnginesReason() = runTest {
        game.update { s -> s.copy(players = s.players.map { if (it.human) it.copy(cash = 1_000_000) else it }) }
        val world = world()
        world.enter(MARKET_DOOR)
        world.shop()
        world.onAction(WorldAction.SelectGood(ItemIds.TOMATO))
        val stock = engine.wholesaleStock.getValue(ItemIds.TOMATO)
        assertEquals(stock, world.ui.market?.maxQuantity, "the stepper stops at the stock")
        val cash = player.cash

        world.onAction(WorldAction.SetQuantity(stock + 1))
        world.onAction(WorldAction.Trade)

        assertEquals("The market has only $stock tomato left.", world.ui.toast?.message)
        assertEquals(ToastType.Warning, world.ui.toast?.type)
        assertEquals(cash, player.cash, "nothing bought")
        assertEquals(stock, engine.wholesaleStock.getValue(ItemIds.TOMATO))
    }

    @Test
    fun buyingMoreThanTheCashAllowsIsRefusedWithTheEnginesReason() = runTest {
        game.update { s -> s.copy(players = s.players.map { if (it.human) it.copy(cash = 100) else it }) }
        val world = world()
        world.enter(MARKET_DOOR)
        world.shop()
        world.onAction(WorldAction.SelectGood(ItemIds.TOMATO))
        val max = assertNotNull(world.ui.market).maxQuantity
        assertTrue(max < engine.wholesaleStock.getValue(ItemIds.TOMATO), "cash, not stock, is the limit")
        assertTrue(engine.wholesaleBuyTotal(player.id, ItemIds.TOMATO, max) <= 100)

        world.onAction(WorldAction.SetQuantity(max + 1))
        val cost = engine.wholesaleBuyTotal(player.id, ItemIds.TOMATO, max + 1)
        world.onAction(WorldAction.Trade)

        assertEquals("That costs ${pesos(cost)}; you have ${pesos(100)}.", world.ui.toast?.message)
        assertEquals(100, player.cash)
        assertEquals(0, player.inventory.count(ItemIds.TOMATO))
    }

    @Test
    fun aBuyMovesTheSheetsTotalAndTheGoods() = runTest {
        val world = world()
        world.enter(MARKET_DOOR)
        world.shop()
        world.onAction(WorldAction.SelectGood(ItemIds.TOMATO))
        world.onAction(WorldAction.SetQuantity(10))
        val total = assertNotNull(world.ui.market?.total)
        val cash = player.cash
        world.onAction(WorldAction.Trade)

        assertEquals(10, player.inventory.count(ItemIds.TOMATO))
        assertEquals(total, pesos(cash - player.cash), "the sheet's total is what the engine charged")
        assertEquals(ToastType.Positive, world.ui.toast?.type)
        assertEquals(1, world.ui.market?.quantity, "the quantity starts again")
    }

    @Test
    fun aClosedCounterShowsTheClosedLine() = runTest {
        val world = world()
        waitUntil(11)
        world.enter(MARKET_DOOR)
        assertNull(world.ui.clerk, "the counter stands empty")
        val reach = assertNotNull(world.ui.inReach)
        assertEquals(Verb.Shop, reach.verb, "a closed counter keeps Shop, Disabled")
        val closed = assertNotNull(reach.blocked)
        assertEquals("Closed", closed.label)
        // CTL-878: a closed shop also says where its keeper is (Rudy is on the plaza from 10:00 to 12:00).
        assertEquals(
            "Rudy: Market's done for today. Come early! Open 05:00–10:00. Rudy is at the plaza until 12:00.",
            closed.detail,
        )

        world.onAction(WorldAction.Use)
        assertEquals(closed.detail, world.ui.toast?.message)
        assertEquals(ToastType.Warning, world.ui.toast?.type)
        assertNull(world.ui.talk)
        assertNull(world.ui.market)
    }

    @Test
    fun theStoreIsClosedWhileTeddyIsAtLunchAndSaysWhereHeIs() = runTest {
        // CTL-878: Teddy eats at the eatery 12:00-13:00; the store works only while he is behind the counter.
        waitUntil(12)
        game.act(Action.Wait(30))
        val world = world()
        world.enter(STORE_DOOR)
        assertNull(world.ui.clerk, "the counter stands empty while he is out")
        val closed = assertNotNull(world.ui.inReach?.blocked)
        assertEquals("Closed", closed.label)
        assertEquals("Teddy is at the eatery until 13:00.", closed.detail)
        world.onAction(WorldAction.Use)
        assertEquals(closed.detail, world.ui.toast?.message)
        assertNull(world.ui.store)

        // Back from lunch (the test village's walk takes under a minute): Talk, then Shop, as before.
        game.act(Action.Wait(35))
        assertEquals("Teddy", world.ui.clerk?.name)
        assertNull(world.ui.inReach?.blocked)
        world.shop()
        assertNotNull(world.ui.store)
    }

    @Test
    fun theHardwareStoreIsClosedBeforeEight() = runTest {
        val world = world()
        world.enter(STORE_DOOR)
        assertEquals("Closed", world.ui.inReach?.blocked?.label)
        assertEquals("Teddy: Closed for today. Back at eight! Open 08:00–18:00.", world.ui.inReach?.blocked?.detail)
    }

    @Test
    fun theTalkBoxSaysWhenTheCounterClosesSoon() = runTest {
        val world = world()
        game.act(Action.Wait(4 * 60 + 50))
        world.enter(MARKET_DOOR)
        world.onAction(WorldAction.Use)
        assertEquals("We close at 10:00. Quick, what do you need?", world.ui.talk?.line)
    }

    @Test
    fun buyingTheHouseUpgradeRaisesMaxStaminaBy10() = runTest {
        game.update { s -> s.copy(players = s.players.map { if (it.human) it.copy(cash = 30_000) else it }) }
        val world = world()
        waitUntil(8)
        world.enter(STORE_DOOR)
        world.shop()
        world.onAction(WorldAction.ChooseStoreTab(StoreTab.House))
        val row = assertNotNull(world.ui.store).rows.first()
        assertEquals("Buy · ${pesos(engine.tunables.houseUpgrade1Price)}", row.action)
        assertTrue(row.note!!.startsWith("Land tax +"), "the land tax it brings shows before buying")
        val before = assertNotNull(world.ui.hud).maxStamina

        world.onAction(WorldAction.BuyAtStore(StoreItem.Buy(Upgrade.HOUSE_UPGRADE_1)))

        assertEquals(before + 10, world.ui.hud?.maxStamina)
        assertEquals("Owned", world.ui.store?.rows?.first()?.action)
        assertEquals(30_000 - engine.tunables.houseUpgrade1Price, player.cash)
    }

    @Test
    fun theStoreSaysHowMuchMoreIsNeeded() = runTest {
        val world = world()
        waitUntil(8)
        world.enter(STORE_DOOR)
        world.shop()
        world.onAction(WorldAction.ChooseStoreTab(StoreTab.House))
        val row = assertNotNull(world.ui.store).rows.first()
        assertEquals("Need ${pesos(engine.tunables.houseUpgrade1Price - player.cash)} more", row.action)
        assertEquals(false, row.enabled)
    }

    @Test
    fun aWornToolsRepairCosts10PercentOfItsTier() = runTest {
        game.update { s ->
            s.copy(
                players = s.players.map {
                    if (it.human) it.copy(tools = it.tools + (Tool.HOE to HeldTool(condition = 30))) else it
                },
            )
        }
        val world = world()
        waitUntil(8)
        world.enter(STORE_DOOR)
        world.shop()
        val repair = world.ui.store!!.rows.single { it.item == StoreItem.Repair(Tool.HOE) }
        assertEquals(pesos(engine.tunables.toolTier1Price / 10), repair.price)
        assertTrue(repair.worn)
        assertEquals(30, repair.condition)
        world.onAction(WorldAction.BuyAtStore(repair.item))
        assertEquals(HeldTool.MAX_CONDITION, player.tool(Tool.HOE).condition)
    }

    @Test
    fun anEventShowsItsChipAndPriceArrows() = runTest {
        game.update { s ->
            s.copy(
                economyEvents = listOf(EconomyEvent(EconomyEventKind.FUEL_HIKE, startDay = 1, days = 3, strength = 30)),
            )
        }
        val world = world()
        world.enter(MARKET_DOOR)
        world.shop()
        val sheet = assertNotNull(world.ui.market)
        assertEquals("Fuel hike, day 1: goods from outside cost more", sheet.event)
        assertTrue(sheet.rows.all { it.trend == Trend.Up }, "fuel raises what the market charges for every good")
    }

    /**
     * The desktop steps on the real engine: sell a harvest at the market, buy a tier 2 hoe at the Hardware Store,
     * and the next plant costs less stamina.
     */
    @Test
    fun sellAHarvestBuyATier2HoeAndPlantForLess() = runTest {
        game.update { s ->
            s.copy(
                players = s.players.map {
                    if (it.human) {
                        it.copy(
                            plots = it.plots.toMutableList().also { p ->
                                p[0] = Plot.Ready(ItemIds.TOMATO, 3, 18, 0)
                            },
                        )
                    } else {
                        it
                    }
                },
            )
        }
        val world = world()
        world.onAction(WorldAction.Moved(Tile(13, 3)))
        val before = assertNotNull(world.ui.inReach)
        assertEquals(Verb.Plant, before.verb, "plot 1 is empty")
        assertEquals("5 min · 3 stamina", before.cost)
        game.act(Action.Harvest(0))
        val harvest = player.inventory.count(ItemIds.TOMATO)
        assertTrue(harvest > 0)

        // To the market: sell it all (the Sell tab starts at all you hold).
        world.enter(MARKET_DOOR)
        world.shop()
        world.onAction(WorldAction.ChooseMarketTab(MarketTab.Sell))
        world.onAction(WorldAction.SelectGood(ItemIds.TOMATO))
        val sell = assertNotNull(world.ui.market)
        assertEquals(harvest, sell.quantity)
        val cash = player.cash
        world.onAction(WorldAction.Trade)
        assertEquals(0, player.inventory.count(ItemIds.TOMATO))
        assertEquals(sell.total, pesos(player.cash - cash))
        assertEquals("Sold $harvest kg tomato for ${sell.total}.", world.ui.toast?.message)

        // To the Hardware Store at eight: the tier 2 hoe.
        world.onAction(WorldAction.CloseSheet)
        world.onAction(WorldAction.Bumped(Tile(2, 5)))
        assertEquals("village-v1", world.ui.map?.id)
        waitUntil(8)
        world.enter(STORE_DOOR)
        world.shop()
        val hoe = world.ui.store!!.rows.single { it.item == StoreItem.Buy(Upgrade.HOE_2) }
        assertEquals("Upgrade", hoe.action)
        assertEquals(pesos(800), hoe.price)
        world.onAction(WorldAction.BuyAtStore(hoe.item))
        assertEquals(2, player.tool(Tool.HOE).tier)
        assertEquals("Owned", world.ui.store!!.rows.single { it.item == hoe.item }.action)

        // Back on the farm: planting costs less.
        world.onAction(WorldAction.CloseSheet)
        world.onAction(WorldAction.Bumped(Tile(2, 5)))
        world.onAction(WorldAction.Moved(Tile(13, 3)))
        val after = assertNotNull(world.ui.inReach)
        assertEquals(Verb.Plant, after.verb)
        assertEquals("5 min · 2 stamina", after.cost)
    }

    private companion object {
        val MARKET_DOOR = Tile(2, 0)
        val STORE_DOOR = Tile(4, 0)
    }
}
