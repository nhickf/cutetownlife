package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.designsystem.ToastType
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Haggle
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Tier
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.testing.FakeGameRepository
import com.creativegrpcx.cutetownlife.core.ui.KEYBOARD_CONTROLS
import com.creativegrpcx.cutetownlife.core.ui.MOUSE_CONTROLS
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

/** CTL-814 (D-802): Esc / Back, the pause menu, Controls, Save and quit. */
@OptIn(ExperimentalCoroutinesApi::class)
class PauseViewModelTest {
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

    @Test
    fun escWithASheetOpenClosesTheSheetNotTheMenu() = runTest {
        val world = world()
        world.onAction(WorldAction.OpenBag)
        assertNotNull(world.ui.bag)

        world.onAction(WorldAction.Back)
        assertNull(world.ui.bag, "Esc closes the sheet")
        assertNull(world.ui.pause, "and doesn't open the menu")

        world.onAction(WorldAction.Back)
        assertNotNull(world.ui.pause, "with nothing open, Esc opens the menu")
    }

    @Test
    fun escOpensTheMenuAndEscAgainResumes() = runTest {
        val world = world()
        world.onAction(WorldAction.Back)
        val menu = assertNotNull(world.ui.pause)
        assertFalse(menu.controls)
        assertEquals("Saved Year 1, Dry 1, 05:00", menu.saved, "the slot's game time")

        world.onAction(WorldAction.Back)
        assertNull(world.ui.pause)

        world.onAction(WorldAction.OpenPause)
        assertNotNull(world.ui.pause, "a long press on the clock opens it too")
        world.onAction(WorldAction.Resume)
        assertNull(world.ui.pause)
        assertFalse(world.ui.left)
        assertEquals(0, game.saves, "pausing and resuming don't save")
    }

    @Test
    fun settingsOpensOverTheMenu() = runTest {
        val world = world()
        world.onAction(WorldAction.OpenSettings)
        assertFalse(world.ui.openSettings, "Settings is the menu's: nothing opens without it")

        world.onAction(WorldAction.Back)
        world.onAction(WorldAction.OpenSettings)
        assertTrue(world.ui.openSettings, "the route opens the settings screen (CTL-815)")
        world.onAction(WorldAction.SettingsOpened)
        assertFalse(world.ui.openSettings)
        assertNotNull(world.ui.pause, "the menu waits under the settings")
    }

    @Test
    fun walkingAndActingWaitWhileTheMenuIsOpen() = runTest {
        val world = world()
        val clock = game.game.value!!.player.clock
        world.onAction(WorldAction.Back)
        repeat(12) { world.onAction(WorldAction.Moved(Tile(2 + it, 4))) }
        world.onAction(WorldAction.OpenBag)
        assertEquals(clock, game.game.value!!.player.clock, "no Walk sent")
        assertNull(world.ui.bag)
        assertEquals(Tile(1, 2), world.ui.tile)
    }

    @Test
    fun saveAndQuitSavesOnceThenGoesToTheTitle() = runTest {
        val world = world()
        world.onAction(WorldAction.Back)
        world.onAction(WorldAction.SaveAndQuit)
        world.onAction(WorldAction.SaveAndQuit)

        assertEquals(1, game.saves, "saved once through GameRepository.save")
        assertEquals(1, game.closes)
        assertTrue(world.ui.left, "the route goes back to the title")
        assertFalse(world.ui.exit)
        assertNull(game.game.value)
    }

    @Test
    fun quitToDesktopSavesFirstThenAsksToExit() = runTest {
        val world = world()
        world.onAction(WorldAction.Back)
        world.onAction(WorldAction.QuitToDesktop)
        assertEquals(1, game.saves)
        assertTrue(world.ui.left)
        assertTrue(world.ui.exit)
    }

    @Test
    fun aSaveThatFailsKeepsTheGameRunning() = runTest {
        val world = world()
        game.failSaves = true
        world.onAction(WorldAction.Back)
        world.onAction(WorldAction.SaveAndQuit)
        assertFalse(world.ui.left)
        assertEquals(0, game.closes)
        val menu = assertNotNull(world.ui.pause, "the menu stays")
        assertFalse(menu.saving)
        assertEquals(ToastType.Warning, world.ui.toast?.type)
    }

    @Test
    fun theSavedLineFollowsTheLastSave() = runTest {
        val world = world()
        world.onAction(WorldAction.Moved(Tile(2, 2)))
        game.act(Action.Walk(100))
        game.save()
        world.onAction(WorldAction.Back)
        assertEquals("Saved Year 1, Dry 1, 06:40", world.ui.pause?.saved)
    }

    @Test
    fun theMenuDoesNotOpenDuringAHagglePrompt() = runTest {
        val world = world()
        human {
            it.copy(
                haggle = Haggle(listing = 0, unit = 1, itemId = ItemIds.TOMATO, tier = Tier.FAIR, offerPercent = 90),
            )
        }
        assertNotNull(world.ui.haggle)

        world.onAction(WorldAction.Back)
        world.onAction(WorldAction.OpenPause)
        world.onAction(WorldAction.OpenControls)
        assertNull(world.ui.pause, "a haggler waits for an answer")
        assertNotNull(world.ui.haggle)
    }

    @Test
    fun theMenuDoesNotOpenDuringACaveIn() = runTest {
        val world = world()
        human { it.copy(mining = it.mining.copy(warning = true)) }
        assertNotNull(world.ui.caveIn)

        world.onAction(WorldAction.Back)
        world.onAction(WorldAction.OpenPause)
        world.onAction(WorldAction.OpenControls)
        assertNull(world.ui.pause, "a cave-in waits for an answer")
        assertNotNull(world.ui.caveIn)
    }

    @Test
    fun controlsFromTheMenuGoBackToTheMenu() = runTest {
        val world = world()
        world.onAction(WorldAction.Back)
        world.onAction(WorldAction.OpenControls)
        val list = assertNotNull(world.ui.pause)
        assertTrue(list.controls)
        assertTrue(list.controlsFromMenu)

        world.onAction(WorldAction.Back)
        val menu = assertNotNull(world.ui.pause, "Back returns to the menu")
        assertFalse(menu.controls)
    }

    @Test
    fun f1OpensControlsAnywhereAndBackReturnsToTheGame() = runTest {
        val world = world()
        world.onAction(WorldAction.OpenControls)
        val list = assertNotNull(world.ui.pause)
        assertTrue(list.controls)
        assertFalse(list.controlsFromMenu)

        world.onAction(WorldAction.Back)
        assertNull(world.ui.pause, "F1's list goes straight back to the game")
    }

    @Test
    fun theControlsListHasOnlyWhatTheGameDoesToday() {
        assertEquals(
            listOf("WASD / Arrows", "E", "1-5", "B", "Tab", "Esc", "F1"),
            KEYBOARD_CONTROLS.map { it.key },
        )
        assertTrue(MOUSE_CONTROLS.all { it.key == "Click" }, "no right-click or wheel yet (D-802's mouse play)")
    }
}
