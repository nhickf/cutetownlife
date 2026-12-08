package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.data.GameRepository
import com.creativegrpcx.cutetownlife.core.designsystem.ToastType
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Outcome
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Quality
import com.creativegrpcx.cutetownlife.core.sim.Rejection
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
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

/**
 * The pantry on screen (CTL-925): the cooperative's Bait · Treats · Pantry tab (a row and a stepper a good, Buy,
 * the engine's refusals), and pantry goods in the gift picker's Goods tab and the chest, on the real engine.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class PantryViewModelTest {
    @BeforeTest
    fun mainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun reset() = Dispatchers.resetMain()

    private class Recording(private val fake: FakeGameRepository) : GameRepository by fake {
        val sent = mutableListOf<Action>()

        override suspend fun act(action: Action): Outcome? {
            if (action !is Action.ClaimDailyGoal) sent += action
            return fake.act(action)
        }
    }

    private val fake = FakeGameRepository()
    private val game = Recording(fake)

    @BeforeTest
    fun openTheSlot() = runTest { fake.open(1) }

    private fun TestScope.world(): WorldViewModel {
        val viewModel = WorldViewModel(slot = 1, game = game, resources = TestMaps)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
        return viewModel
    }

    private val WorldViewModel.ui get() = state.value
    private val player get() = fake.game.value!!.player
    private val engine get() = fake.game.value!!.state

    private fun human(change: (Player) -> Player) {
        fake.update { s -> s.copy(players = s.players.map { if (it.human) change(it) else it }) }
    }

    private suspend fun at(clock: Clock) {
        fake.act(Action.Wait(clock.minutes - player.clock.minutes))
        game.sent.clear()
    }

    private fun WorldViewModel.openPantry(): List<PantryRow> {
        onAction(WorldAction.Moved(COOP_DOOR))
        onAction(WorldAction.Use)
        onAction(WorldAction.Shop)
        onAction(WorldAction.ChooseCoopTab(CoopTab.Bait))
        game.sent.clear() // opening the counter talks to Carmen
        return assertNotNull(ui.coop).pantry
    }

    private fun List<PantryRow>.row(id: String) = single { it.itemId == id }

    @Test
    fun theThirdTabListsCoconutMilkAndSugarUnderTheTreats() = runTest {
        human { it.copy(cash = 1_000) }
        at(Clock.at(9, 0))
        val rows = world().openPantry()

        assertEquals("Bait · Treats · Pantry", CoopTab.Bait.label)
        assertEquals(listOf(ItemIds.COCONUT_MILK, ItemIds.SUGAR), rows.map { it.itemId })
        val milk = rows.row(ItemIds.COCONUT_MILK)
        assertEquals("Coconut milk", milk.name)
        assertEquals("Item/Coconut milk", milk.icon)
        assertEquals("${pesos(30)} a can", milk.price)
        assertEquals("Have 0", milk.has)
        assertEquals(1, milk.quantity)
        assertEquals(1_000L / 30, milk.maxQuantity, "what the cash covers")
        assertEquals("Buy · ${pesos(30)}", milk.button)
        assertTrue(milk.canBuy)
        assertNull(milk.why)
        val sugar = rows.row(ItemIds.SUGAR)
        assertEquals("Sugar", sugar.name)
        assertEquals("Item/Sugar", sugar.icon)
        assertEquals("${pesos(20)} a kg", sugar.price)
        assertEquals("Have 0 kg", sugar.has)
    }

    @Test
    fun everyRoleSeesThePantry() = runTest {
        human { it.copy(cash = 1_000, role = Role.FISHER) }
        at(Clock.at(9, 0))
        assertEquals(2, world().openPantry().size)
    }

    @Test
    fun eachGoodHasItsOwnStepperAndBuySendsBuyPantry() = runTest {
        human { it.copy(cash = 1_000) }
        at(Clock.at(9, 0))
        val world = world()
        world.openPantry()

        world.onAction(WorldAction.SetPantryAmount(ItemIds.COCONUT_MILK, 2))
        val milk = assertNotNull(world.ui.coop).pantry.row(ItemIds.COCONUT_MILK)
        assertEquals(2, milk.quantity)
        assertEquals(pesos(60), milk.total)
        assertEquals("Buy · ${pesos(60)}", milk.button)
        assertEquals(1, world.ui.coop?.pantry?.row(ItemIds.SUGAR)?.quantity, "sugar's stepper is its own")
        assertEquals(1, world.ui.coop?.treats?.quantity, "so is the treats'")

        world.onAction(WorldAction.BuyPantry(ItemIds.COCONUT_MILK))

        assertEquals(listOf<Action>(Action.BuyPantry(ItemIds.COCONUT_MILK, 2)), game.sent.toList())
        assertEquals(2, player.inventory.count(ItemIds.COCONUT_MILK))
        assertEquals(1_000L - 60, player.cash)
        assertEquals("Bought 2 coconut milk for ${pesos(60)}.", world.ui.toast?.message)
        assertEquals(ToastType.Positive, world.ui.toast?.type)
        val after = assertNotNull(world.ui.coop).pantry.row(ItemIds.COCONUT_MILK)
        assertEquals("Have 2", after.has)
        assertEquals(1, after.quantity, "the stepper resets")
    }

    @Test
    fun sugarIsBoughtByTheKg() = runTest {
        human { it.copy(cash = 1_000) }
        at(Clock.at(9, 0))
        val world = world()
        world.openPantry()
        world.onAction(WorldAction.SetPantryAmount(ItemIds.SUGAR, 3))
        world.onAction(WorldAction.BuyPantry(ItemIds.SUGAR))

        assertEquals(listOf<Action>(Action.BuyPantry(ItemIds.SUGAR, 3)), game.sent.toList())
        assertEquals(3, player.inventory.count(ItemIds.SUGAR))
        assertEquals("Bought 3 kg sugar for ${pesos(60)}.", world.ui.toast?.message)
        assertEquals("Have 3 kg", world.ui.coop?.pantry?.row(ItemIds.SUGAR)?.has)
    }

    @Test
    fun notEnoughCashDisablesBuyWithTheEnginesReason() = runTest {
        human { it.copy(cash = 10) }
        at(Clock.at(9, 0))
        val world = world()
        val milk = world.openPantry().row(ItemIds.COCONUT_MILK)

        assertFalse(milk.canBuy)
        assertEquals(Rejection.NotEnoughCash(needed = 30, available = 10).message(), milk.why)
        world.onAction(WorldAction.BuyPantry(ItemIds.COCONUT_MILK))
        assertTrue(game.sent.isEmpty(), "a Disabled row sends nothing")
        assertEquals(milk.why, world.ui.toast?.message)
        assertEquals(ToastType.Warning, world.ui.toast?.type)
        assertEquals(0, player.inventory.count(ItemIds.COCONUT_MILK))
    }

    @Test
    fun aClosedCooperativeDisablesBuy() = runTest {
        human { it.copy(cash = 1_000) }
        at(Clock.at(9, 0))
        val rows = engine.coopSheet(player.copy(clock = Clock.at(6, 0)), CoopTab.Bait, null).pantry

        assertTrue(rows.none { it.canBuy })
        assertEquals("The cooperative is closed.", rows.row(ItemIds.SUGAR).why)
    }

    @Test
    fun aRefusedBuyToastsThePantrysReason() {
        assertEquals("The cooperative doesn't sell that.", Rejection.NotOnMenu(ItemIds.RICE).pantryReason())
        assertNull(Rejection.CooperativeClosed.pantryReason(), "the shared words")
    }

    // The gift picker and the chest take pantry goods.

    @Test
    fun pantryGoodsAreGivenFromTheGoodsTab() = runTest {
        human { it.copy(inventory = it.inventory.add(ItemIds.COCONUT_MILK, 1, engine.date)) }
        val picker = assertNotNull(engine.giftPicker(player, "pilar", GiftTab.Goods, null))
        val cell = picker.cells.single { it.itemId == ItemIds.COCONUT_MILK }
        assertTrue(cell.enabled)
        assertEquals("Coconut milk", cell.name)
        assertTrue(assertNotNull(engine.giftPicker(player, "pilar", GiftTab.Food, null)).cells.isEmpty())
    }

    @Test
    fun theChestTakesPantryGoods() = runTest {
        human { it.copy(inventory = it.inventory.add(ItemIds.SUGAR, 2, engine.date)) }
        val sheet = engine.storageSheet(player, StorageView(itemId = ItemIds.SUGAR, quality = Quality.NORMAL))
        val cell = sheet.bag.single { it.itemId == ItemIds.SUGAR }
        assertTrue(cell.enabled)
        assertEquals(2, cell.count)
    }

    private companion object {
        val COOP_DOOR = Tile(9, 0)
    }
}
