package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.data.GameRepository
import com.creativegrpcx.cutetownlife.core.data.NewGame
import com.creativegrpcx.cutetownlife.core.designsystem.ToastType
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Outcome
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.TownProject
import com.creativegrpcx.cutetownlife.core.sim.build
import com.creativegrpcx.cutetownlife.core.testing.FakeGameRepository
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

/** The open quarry through the world screen, on the real engine (CTL-804, D-1102). */
@OptIn(ExperimentalCoroutinesApi::class)
class QuarryViewModelTest {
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
    fun aNewWorker() = runTest {
        fake.newGame(1, NewGame(role = Role.WORKER))
        fake.update { it.copy(players = it.players.map { p -> if (p.human) p.copy(stamina = 500) else p }) }
    }

    private fun TestScope.world(): WorldViewModel {
        val viewModel = WorldViewModel(slot = 1, game = game, resources = TestMaps)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
        return viewModel
    }

    private val WorldViewModel.ui get() = state.value
    private val player get() = fake.game.value!!.player

    private fun human(change: (Player) -> Player) {
        fake.update { s -> s.copy(players = s.players.map { if (it.human) change(it) else it }) }
    }

    private fun roadAndPass() {
        fake.update { it.build(TownProject.QUARRY_ROAD) }
        human { it.copy(mining = it.mining.copy(pass = true)) }
    }

    private suspend fun at(clock: Clock) {
        game.act(Action.Wait(clock.minutes - player.clock.minutes))
        game.sent.clear()
    }

    /** The village stop's sheet: stand beside the stop, press the context button. */
    private fun WorldViewModel.atTheStop() {
        onAction(WorldAction.Moved(BY_THE_STOP))
        assertEquals(Verb.Travel, ui.inReach?.verb)
    }

    /** Takes the jeep to the quarry and stands by the first rock. */
    private fun WorldViewModel.toTheRocks() {
        atTheStop()
        onAction(WorldAction.Use)
        assertNotNull(ui.travel)
        onAction(WorldAction.Travel(walk = false))
        assertEquals("quarry", ui.map?.id)
        onAction(WorldAction.Moved(BY_THE_ROCK))
        assertEquals(Verb.Break, ui.inReach?.verb)
    }

    @Test
    fun withoutTheRoadOrThePassTheStopSaysWhy() = runTest {
        at(Clock.at(6, 0))
        val world = world()
        world.atTheStop()
        assertEquals("No road", world.ui.inReach?.blocked?.label)

        fake.update { it.build(TownProject.QUARRY_ROAD) }
        world.onAction(WorldAction.Moved(Tile(13, 3)))
        world.onAction(WorldAction.Moved(BY_THE_STOP))
        assertEquals("No pass", world.ui.inReach?.blocked?.label)
        assertTrue(world.ui.inReach?.blocked?.detail.orEmpty().contains("₱1,000"))

        // Using it toasts the reason and sends nothing.
        world.onAction(WorldAction.Use)
        assertNull(world.ui.travel)
        assertEquals(ToastType.Warning, world.ui.toast?.type)
        assertTrue(game.sent.none { it is Action.GoToQuarry })
    }

    @Test
    fun theQuarryPassIsBoughtFromItsSheet() = runTest {
        at(Clock.at(9, 0))
        val world = world()
        val sheet = fake.game.value!!.state.passSheet(player)
        assertEquals("₱1,000", sheet.price)
        assertTrue(sheet.canBuy)
        world.onAction(WorldAction.BuyPass)
        assertEquals(listOf<Action>(Action.BuyQuarryPass), game.sent)
        assertTrue(player.mining.pass)
        assertEquals("Quarry pass bought for ₱1,000. It is yours for good.", world.ui.toast?.message)
        assertEquals("Yours for good.", fake.game.value!!.state.passSheet(player).status)
        assertFalse(fake.game.value!!.state.passSheet(player).canBuy)
    }

    @Test
    fun theJeepTakesYouToTheQuarryAndASwingBreaksARock() = runTest {
        roadAndPass()
        at(Clock.at(6, 0))
        val world = world()
        world.atTheStop()
        world.onAction(WorldAction.Use)
        val trip = assertNotNull(world.ui.travel)
        assertEquals("Jeep or tricycle · ₱25 · 40 min", trip.jeep)
        assertEquals("Walk · free · 60 min", trip.walk)

        world.onAction(WorldAction.Travel(walk = false))
        assertEquals(listOf<Action>(Action.GoToQuarry(walk = false)), game.sent)
        assertEquals("quarry", world.ui.map?.id)
        assertEquals(Clock.at(6, 40), player.clock)
        assertEquals(QuarryChips("Rocks today 10 of 10", "Carry 0 / 20 kg"), world.ui.quarry)
        assertEquals(3, world.ui.rocks.size)

        world.onAction(WorldAction.Moved(BY_THE_ROCK))
        assertEquals(Verb.Break, world.ui.inReach?.verb)
        assertEquals("5 min · 8 stamina", world.ui.inReach?.cost)
        val stamina = player.stamina
        world.onAction(WorldAction.Use)

        // One swing sends the engine's action and shows the yield: the rock is gone, the counts are the engine's.
        assertEquals(Action.MineNode, game.sent.last())
        assertEquals(1, player.mining.nodesToday)
        assertEquals(stamina - 8, player.stamina)
        assertEquals(2, world.ui.rocks.size)
        assertEquals("Rocks today 9 of 10", world.ui.quarry?.rocks)
        val floats = assertNotNull(world.ui.feedback).floats
        assertTrue(floats.any { it.kind == FloatKind.Item }, "the find rises over the player")
        assertTrue(floats.any { it.kind == FloatKind.Xp && it.label == "Mining XP" })
        // The mined rock no longer takes the context button.
        assertNull(world.ui.inReach)
    }

    @Test
    fun aFindOverTheCarryLimitGoesToTheCartAndTheCartOffersIt() = runTest {
        roadAndPass()
        at(Clock.at(6, 0))
        val world = world()
        world.toTheRocks()
        world.onAction(WorldAction.Use)

        // A swing is far more than 20 kg at the default numbers: the bag fills, the rest rides the cart.
        assertEquals("Carry 20 / 20 kg", world.ui.quarry?.carry)
        val stored = player.mining.storage.values.sum()
        assertTrue(stored > 0)
        assertEquals("Bag full: 20 of 20 kg. $stored kg went to the mine cart.", world.ui.toast?.message)
        assertEquals(ToastType.Warning, world.ui.toast?.type)

        // At the cart: what it holds, no room to take, and delivery for ₱20 per 50 kg started.
        world.onAction(WorldAction.Moved(BY_THE_CART))
        assertEquals(Verb.Cart, world.ui.inReach?.verb)
        world.onAction(WorldAction.Use)
        val cart = assertNotNull(world.ui.cart)
        assertEquals(1, cart.holds.size)
        assertFalse(cart.canTake, "the carry is full")
        assertTrue(cart.canDeliver)
        val price = 20L * ((stored + 49) / 50)
        assertEquals("Deliver · ₱$price", cart.deliver)

        val cash = player.cash
        world.onAction(WorldAction.DeliverStorage)
        assertEquals(Action.DeliverQuarryStorage, game.sent.last())
        assertEquals(cash - price, player.cash)
        assertTrue(player.mining.storage.isEmpty())
        assertEquals(listOf("Nothing in storage."), world.ui.cart?.holds)
    }

    @Test
    fun theExitTakesYouHomeAgain() = runTest {
        roadAndPass()
        at(Clock.at(6, 0))
        val world = world()
        world.toTheRocks()
        world.onAction(WorldAction.Moved(BY_THE_EXIT))
        assertEquals(Verb.Travel, world.ui.inReach?.verb)
        world.onAction(WorldAction.Use)
        assertEquals("Back to the village", world.ui.travel?.title)
        world.onAction(WorldAction.Travel(walk = true))
        assertEquals(Action.LeaveQuarry(walk = true), game.sent.last())
        assertEquals("village-v1", world.ui.map?.id)
        assertNull(world.ui.quarry)
        assertFalse(player.mining.atQuarry)
    }

    @Test
    fun noRocksLeftIsTheReasonOnTheButton() = runTest {
        roadAndPass()
        at(Clock.at(6, 0))
        val world = world()
        world.toTheRocks()
        human { it.copy(mining = it.mining.copy(nodesToday = 10)) }
        // Standing by a rock that the engine counts gone (node 0 is the first of today's ten).
        world.onAction(WorldAction.Moved(Tile(4, 4)))
        world.onAction(WorldAction.Moved(BY_THE_ROCK))
        assertNull(world.ui.inReach, "every node is mined out, so none is in reach")
        assertEquals("Rocks today 0 of 10", world.ui.quarry?.rocks)
    }

    @Test
    fun theBackpackIsOnSaleOnceTheQuarryOpens() = runTest {
        at(Clock.at(9, 0))
        val state = fake.game.value!!.state
        assertTrue(state.storeSheet(player, StoreTab.Tools).rows.none { it.item == StoreItem.Backpack })
        roadAndPass()
        val sheet = fake.game.value!!.state.storeSheet(player, StoreTab.Tools)
        val row = assertNotNull(sheet.rows.firstOrNull { it.item == StoreItem.Backpack })
        assertEquals("Backpack", row.name)
        assertEquals("₱800", row.price)
        val world = world()
        world.onAction(WorldAction.Moved(Tile(4, 0)))
        assertEquals("hardware-store", world.ui.map?.id)
        world.onAction(WorldAction.Use)
        world.onAction(WorldAction.Shop)
        val backpack = assertNotNull(world.ui.store).rows.single { it.item == StoreItem.Backpack }
        world.onAction(WorldAction.BuyAtStore(backpack.item))
        assertTrue(player.mining.backpack)
        assertEquals(Action.BuyBackpack, game.sent.last())
    }

    private companion object {
        val BY_THE_STOP = Tile(13, 4)
        val BY_THE_ROCK = Tile(4, 3)
        val BY_THE_CART = Tile(7, 4)
        val BY_THE_EXIT = Tile(2, 4)
    }
}
