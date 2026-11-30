package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.WakeChoice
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

@OptIn(ExperimentalCoroutinesApi::class)
class WorldViewModelTest {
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

    private val WorldViewModel.ui get() = state.value

    /** Walks [tiles] tiles east along [row] from column [fromX] (the start is (1, 2); the house door is at (6, 2)). */
    private fun WorldViewModel.walkEast(tiles: Int, fromX: Int = 1, row: Int = 2) {
        for (x in fromX + 1..fromX + tiles) onAction(WorldAction.Moved(Tile(x, row)))
    }

    @Test
    fun opensInTheVillageWithTheHud() = runTest {
        val world = world()
        assertEquals("village-v1", world.ui.map?.id)
        assertEquals(Tile(1, 2), world.ui.tile)
        val hud = assertNotNull(world.ui.hud)
        assertEquals("05:00", hud.time)
        assertEquals("Dry 1", hud.date)
        assertEquals(pesos(game.game.value!!.player.cash), hud.cash)
        assertEquals(WeatherIcon.Clear, hud.weather)
    }

    @Test
    fun walking12TilesAdvancesTheClockBy2Minutes() = runTest {
        val world = world()
        world.walkEast(5, row = 4)
        assertEquals(Clock(0), game.game.value!!.player.clock, "5 tiles: no minute yet")
        world.walkEast(1, fromX = 6, row = 4)
        assertEquals(Clock(1), game.game.value!!.player.clock, "the 6th tile is a minute")
        world.walkEast(6, fromX = 7, row = 4)
        assertEquals(Clock(2), game.game.value!!.player.clock)
        assertEquals("05:02", world.ui.hud?.time)
    }

    @Test
    fun theSameTileTwiceIsOneTile() = runTest {
        val world = world()
        repeat(12) { world.onAction(WorldAction.Moved(Tile(2, 2))) }
        assertEquals(Clock(0), game.game.value!!.player.clock)
    }

    @Test
    fun theHouseDoorOffersEnterByDayAndSleepFrom18() = runTest {
        val world = world()
        // (5, 2) is next to the door at (6, 2).
        world.walkEast(4)
        assertEquals(Verb.Enter, world.ui.inReach?.verb)
        game.act(Action.Wait(SLEEP_AT_DOOR_FROM.minutes))
        assertEquals(Verb.Sleep, world.ui.inReach?.verb)
    }

    @Test
    fun walkingIntoTheDoorGoesHomeAndBackOut() = runTest {
        val world = world()
        world.walkEast(5)
        assertEquals("house-1", world.ui.map?.id)
        assertEquals(Tile(3, 5), world.ui.tile, "at the house's door spawn")
        world.onAction(WorldAction.Bumped(Tile(3, 6)))
        assertEquals("village-v1", world.ui.map?.id)
        assertEquals(Tile(5, 3), world.ui.tile, "at the village's house-door spawn")
    }

    @Test
    fun sleepingRunsTheNightOnceAndSaves() = runTest {
        val world = world()
        world.walkEast(5)
        // In the house, beside the bed.
        world.onAction(WorldAction.Moved(Tile(4, 4)))
        world.onAction(WorldAction.Moved(Tile(5, 3)))
        assertEquals(Verb.Sleep, world.ui.inReach?.verb)
        world.onAction(WorldAction.Use)

        assertEquals(GameDate(2), game.game.value!!.state.date)
        assertEquals(1, game.saves, "the night autosaves once")
        val card = assertNotNull(world.ui.night)
        assertEquals("Night of Dry 1", card.title)
        assertEquals("house-1", world.ui.map?.id)
        assertEquals(Tile(2, 2), world.ui.tile, "woken at the house's wake spawn")
        assertEquals("05:00", world.ui.hud?.time)

        world.onAction(WorldAction.DismissNight)
        assertNull(world.ui.night)
        assertEquals(1, game.saves)
        assertEquals(GameDate(2), game.game.value!!.state.date, "one night, not two")
    }

    @Test
    fun passingOutAt2RunsTheNightAndAsksHowToWake() = runTest {
        val world = world()
        game.act(Action.Wait(Clock.DAY_LENGTH - 1))
        assertEquals("01:59", world.ui.hud?.time)
        assertTrue(world.ui.hud!!.afterMidnight)
        world.walkEast(6, row = 4)

        assertEquals(GameDate(2), game.game.value!!.state.date)
        assertNotNull(world.ui.night)
        val wake = assertNotNull(world.ui.wake, "passing out asks how to wake")
        assertEquals(70, wake.restStamina)
        assertEquals(90, wake.healerStamina)
        // 1% of a new farmer's net worth is under the ₱100 floor.
        assertEquals("₱100", wake.healerFee)

        world.onAction(WorldAction.DismissNight)
        world.onAction(WorldAction.ChooseWake(WakeChoice.REST))
        assertNull(world.ui.wake)
        assertEquals(70, game.game.value!!.player.stamina)
    }

    @Test
    fun otherVerbsAndTheHotbarSayComingSoon() = runTest {
        val world = world()
        world.onAction(WorldAction.OpenPhone)
        assertEquals("The phone is coming soon", world.ui.toast?.message)
        world.onAction(WorldAction.ToastShown)
        world.onAction(WorldAction.Hold(1))
        assertEquals(1, world.ui.held)
        assertEquals("Watering can: coming soon", world.ui.toast?.message)
    }
}
