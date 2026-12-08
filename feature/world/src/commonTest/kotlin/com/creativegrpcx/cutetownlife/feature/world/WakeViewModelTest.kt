package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.WakeChoice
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

/**
 * CTL-869: after a night the player walks again. Sleep → the night summary → the next day's card → a step, from the
 * house, night after night (Dry 7 → Dry 8 among them), after a save loaded at night and after passing out; and the one
 * walking lock ([holdsWalking]) goes when each screen that holds it closes. The touch side (the joystick steering the
 * WalkState of the latest arrival) is WakeWalkTest in desktopTest.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class WakeViewModelTest {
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

    private fun human(change: (Player) -> Player) =
        game.update { s -> s.copy(players = s.players.map { if (it.human) change(it) else it }) }

    /** In through the house door at (6, 2): the house's door spawn (3, 5). */
    private fun WorldViewModel.goHome() {
        for (x in 2..6) onAction(WorldAction.Moved(Tile(x, 2)))
        assertEquals("house-1", ui.map?.id)
    }

    /** The night's cards put away as a player would: Sleep on the summary, OK on a landfall, the card's tap. */
    private fun WorldViewModel.throughTheCards() {
        assertNotNull(ui.night, "the night summary shows")
        onAction(WorldAction.DismissNight)
        if (ui.landfall != null) onAction(WorldAction.DismissLandfall)
        assertNotNull(ui.morning, "then the morning card")
        onAction(WorldAction.DismissMorning)
        // A stray at the door from play day 3 (CTL-908) is a card too: answered with Not now.
        if (ui.stray != null) onAction(WorldAction.PostponeStray)
    }

    /** Free to walk: no lock, and a step is heard (the tile follows, the morning card is gone). */
    private fun WorldViewModel.stepsTo(tile: Tile) {
        assertFalse(ui.holdsWalking, "nothing holds walking: $ui")
        onAction(WorldAction.Moved(tile))
        assertEquals(tile, ui.tile, "the step is heard")
        assertNull(ui.morning)
    }

    @Test
    fun sleepingAtHomeNightAfterNightWakesFreeToWalk() = runTest {
        val world = world()
        world.goHome()
        // Beside the bed, as the player was on Dry 7 at 12:00 in the recording.
        world.onAction(WorldAction.Moved(Tile(4, 4)))
        world.onAction(WorldAction.Moved(Tile(4, 3)))
        for (day in 1..9) {
            game.act(Action.Wait(Clock.at(12, 0).minutes - game.game.value!!.player.clock.minutes))
            assertEquals(Verb.Sleep, world.ui.inReach?.verb, "day $day: the bed is in reach")
            val before = assertNotNull(world.ui.arrival)
            world.onAction(WorldAction.Use)
            // Before 18:00 the bed asks first (CTL-876).
            assertNotNull(world.ui.lateSleep, "day $day: sleeping at noon asks")
            world.onAction(WorldAction.ConfirmLateSleep(sleep = true))

            assertEquals(GameDate(day + 1), game.game.value!!.state.date, "one night")
            val woke = assertNotNull(world.ui.arrival)
            assertEquals("house-1", woke.mapId)
            assertTrue(woke.serial > before.serial, "a new arrival on the same map: the walker starts afresh")
            assertEquals(Tile(4, 3), world.ui.tile, "woken beside the bed")
            if (day == 7) assertEquals("Dry 8 · Mon", world.ui.morning?.title, "the first week's end")
            world.throughTheCards()
            world.stepsTo(Tile(4, 4))
            world.stepsTo(Tile(4, 3))
        }
    }

    @Test
    fun aSaveLoadedAtNightSleepsAndWakesFreeToWalk() = runTest {
        // The game as a save left it at 23:00, opened from the title.
        game.open(1)
        human { it.copy(clock = Clock.at(23, 0)) }
        val world = world()
        assertEquals("village-v1", world.ui.map?.id)
        // The house door from 18:00 is Sleep.
        for (x in 2..5) world.onAction(WorldAction.Moved(Tile(x, 2)))
        assertEquals(Verb.Sleep, world.ui.inReach?.verb)
        world.onAction(WorldAction.Use)

        assertEquals(GameDate(2), game.game.value!!.state.date)
        assertEquals("house-1", world.ui.map?.id)
        world.throughTheCards()
        world.stepsTo(Tile(4, 4))
        // And the next night, from the bed this time (at 05:00, so it asks first: CTL-876).
        world.stepsTo(Tile(4, 3))
        world.onAction(WorldAction.Use)
        world.onAction(WorldAction.ConfirmLateSleep(sleep = true))
        world.throughTheCards()
        world.stepsTo(Tile(4, 4))
    }

    @Test
    fun passingOutWakesFreeToWalkAfterTheChoice() = runTest {
        val world = world()
        world.goHome()
        game.act(Action.Wait(Clock.DAY_LENGTH - game.game.value!!.player.clock.minutes - 1))
        // The last minute walked: passed out at 02:00.
        for (x in 2..6) world.onAction(WorldAction.Moved(Tile(x, 4)))
        assertEquals(GameDate(2), game.game.value!!.state.date)
        assertNotNull(world.ui.wake)
        assertTrue(world.ui.holdsWalking, "the choice holds walking")
        world.onAction(WorldAction.DismissNight)
        world.onAction(WorldAction.ChooseWake(WakeChoice.REST))
        if (world.ui.landfall != null) world.onAction(WorldAction.DismissLandfall)
        world.onAction(WorldAction.DismissMorning)
        world.stepsTo(Tile(4, 4))
    }

    @Test
    fun eachScreenThatHoldsWalkingLetsGoWhenItCloses() = runTest {
        val world = world()
        world.goHome()
        assertFalse(world.ui.holdsWalking)

        // The pause menu.
        world.onAction(WorldAction.OpenPause)
        assertTrue(world.ui.holdsWalking)
        world.onAction(WorldAction.Resume)
        world.stepsTo(Tile(3, 4))

        // The late-sleep notice: Not yet.
        world.onAction(WorldAction.Moved(Tile(4, 3)))
        game.act(Action.Wait(Clock.at(1, 0).minutes - game.game.value!!.player.clock.minutes))
        world.onAction(WorldAction.Use)
        assertNotNull(world.ui.lateSleep)
        assertTrue(world.ui.holdsWalking)
        world.onAction(WorldAction.ConfirmLateSleep(sleep = false))
        world.stepsTo(Tile(4, 4))

        // The late-sleep notice: Sleep, then the night summary and the morning card.
        world.onAction(WorldAction.Moved(Tile(4, 3)))
        world.onAction(WorldAction.Use)
        world.onAction(WorldAction.ConfirmLateSleep(sleep = true))
        assertTrue(world.ui.holdsWalking, "the night summary holds walking")
        world.throughTheCards()
        world.stepsTo(Tile(4, 4))
    }
}
