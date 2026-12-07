package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.data.GameRepository
import com.creativegrpcx.cutetownlife.core.data.NewGame
import com.creativegrpcx.cutetownlife.core.designsystem.ToastType
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.CastTiming
import com.creativegrpcx.cutetownlife.core.sim.FishingSpot
import com.creativegrpcx.cutetownlife.core.sim.Outcome
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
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

/** Bait at the cooperative's animals and feed counter through the world screen, on the real engine (CTL-707). */
@OptIn(ExperimentalCoroutinesApi::class)
class CooperativeViewModelTest {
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
    fun aNewFisher() = runTest { fake.newGame(1, NewGame(role = Role.FISHER)) }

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

    private suspend fun at(clock: Clock) {
        game.act(Action.Wait(clock.minutes - player.clock.minutes))
        game.sent.clear()
    }

    /** Into the cooperative, talk to Carmen at the animals and feed counter, then Shop. */
    private fun WorldViewModel.openCounter(): CoopSheet {
        onAction(WorldAction.Moved(COOP_DOOR))
        assertEquals("cooperative", ui.map?.id)
        assertEquals("Carmen", ui.clerk?.name, "she stands at clerk-animals while the cooperative is open")
        assertEquals(Verb.Talk, ui.inReach?.verb)
        assertNull(ui.inReach?.blocked)
        onAction(WorldAction.Use)
        val talk = assertNotNull(ui.talk)
        assertEquals("Carmen", talk.name)
        assertEquals("Shop", talk.shop)
        onAction(WorldAction.Shop)
        return assertNotNull(ui.coop)
    }

    @Test
    fun buyingFiveBaitFillsTheBagAndTheNextCastIsBaited() = runTest {
        at(Clock.at(9, 0))
        assertEquals(0, player.inventory.count(ItemIds.BAIT))
        val world = world()
        assertEquals(CoopTab.Animals, world.openCounter().tab, "the Animals tab opens first")
        world.onAction(WorldAction.ChooseCoopTab(CoopTab.Bait))
        val sheet = assertNotNull(world.ui.coop)
        assertEquals(CoopTab.Bait, sheet.tab)
        assertEquals("Bait", sheet.bait.name)
        assertEquals("Icon/Bait", sheet.bait.icon)
        assertEquals("₱5 each", sheet.bait.price, "the engine's price after inflation")
        assertEquals("Have 0", sheet.bait.has)
        assertEquals("Open 08:00–17:00.", sheet.hours)
        assertEquals(Tone.Info, sheet.tone)
        assertEquals(1, sheet.bait.quantity)
        assertEquals(3_000 / 5L, sheet.bait.maxQuantity, "the stepper stops at what the cash covers")
        assertTrue(sheet.canBuy)

        world.onAction(WorldAction.SetQuantity(5))
        assertEquals("₱25", world.ui.coop?.bait?.total)
        world.onAction(WorldAction.BuyBait)

        assertEquals(listOf<Action>(Action.Talk("carmen"), Action.BuyBait(5)), game.sent)
        assertEquals(5, player.inventory.count(ItemIds.BAIT))
        assertEquals(3_000 - 25L, player.cash)
        assertEquals("Bought 5 bait for ₱25.", world.ui.toast?.message)
        assertEquals(ToastType.Positive, world.ui.toast?.type)
        assertEquals("Have 5", world.ui.coop?.bait?.has)
        assertEquals(1, world.ui.coop?.bait?.quantity, "the quantity resets after a purchase")

        // Out to the pond: the cast is baited, says how many pieces the bag holds, and uses one.
        world.onAction(WorldAction.CloseSheet)
        world.onAction(WorldAction.Bumped(ROOM_DOOR))
        assertEquals("village-v1", world.ui.map?.id)
        world.onAction(WorldAction.Moved(BY_THE_POND))
        assertEquals("20 min · 8 stamina · 1 bait", world.ui.inReach?.cost)
        world.onAction(WorldAction.Use)
        val casting = assertNotNull(world.ui.casting)
        assertTrue(casting.bait)
        assertEquals("Baited · 5 bait in the bag", casting.baitLine)
        world.onAction(WorldAction.AutoCast)
        assertEquals(Action.Cast(FishingSpot.POND, CastTiming.Auto, bait = true), game.sent.last())
        assertEquals(4, player.inventory.count(ItemIds.BAIT))
    }

    @Test
    fun withoutTheMoneyTheEnginesRefusalShows() = runTest {
        at(Clock.at(9, 0))
        human { it.copy(cash = 10) }
        val world = world()
        val sheet = world.openCounter()
        world.onAction(WorldAction.ChooseCoopTab(CoopTab.Bait))
        assertEquals(2, world.ui.coop?.bait?.maxQuantity)
        assertTrue(sheet.canBuy, "the engine decides; its refusal says why")

        world.onAction(WorldAction.SetQuantity(5))
        world.onAction(WorldAction.BuyBait)

        assertEquals(listOf<Action>(Action.Talk("carmen"), Action.BuyBait(5)), game.sent)
        assertEquals("That costs ₱25; you have ₱10.", world.ui.toast?.message)
        assertEquals(ToastType.Warning, world.ui.toast?.type)
        assertEquals(0, player.inventory.count(ItemIds.BAIT))
        assertEquals(10, player.cash)
    }

    @Test
    fun theCounterIsClosedBeforeEight() = runTest {
        val world = world()
        world.onAction(WorldAction.Moved(COOP_DOOR))
        assertEquals("cooperative", world.ui.map?.id)
        assertNull(world.ui.clerk, "Carmen isn't at the counter yet")
        val closed = assertNotNull(world.ui.inReach?.blocked)
        assertEquals("Closed", closed.label)
        assertEquals("Carmen: The cooperative opens at eight. Open 08:00–17:00.", closed.detail)
        world.onAction(WorldAction.Use)
        assertNull(world.ui.talk)
        assertFalse(game.sent.any { it is Action.BuyBait })
    }

    private companion object {
        val COOP_DOOR = Tile(9, 0)
        val ROOM_DOOR = Tile(2, 5)
        val BY_THE_POND = Tile(17, 4)
    }
}
