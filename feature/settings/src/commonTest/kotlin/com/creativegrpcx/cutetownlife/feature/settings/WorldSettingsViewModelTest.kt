package com.creativegrpcx.cutetownlife.feature.settings

import app.cash.turbine.test
import com.creativegrpcx.cutetownlife.core.sim.GrowthPace
import com.creativegrpcx.cutetownlife.core.sim.IncidentLevel
import com.creativegrpcx.cutetownlife.core.sim.MiningDanger
import com.creativegrpcx.cutetownlife.core.sim.Politics
import com.creativegrpcx.cutetownlife.core.testing.FakeGameRepository
import com.creativegrpcx.cutetownlife.core.testing.FakeSavesRepository
import com.creativegrpcx.cutetownlife.core.testing.FakeSettingsRepository
import com.creativegrpcx.cutetownlife.core.testing.testCard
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
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

/** CTL-817: Settings · World, the cave danger. */
@OptIn(ExperimentalCoroutinesApi::class)
class WorldSettingsViewModelTest {
    @BeforeTest
    fun mainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun reset() = Dispatchers.resetMain()

    private val saves = FakeSavesRepository(mapOf(1 to testCard()))

    private suspend fun running(): FakeGameRepository = FakeGameRepository(saves).also { it.open(1) }

    private fun viewModel(game: FakeGameRepository, fromGame: Boolean) =
        SettingsViewModel(FakeSettingsRepository(), saves, game, fromGame)

    @Test
    fun theWorldTabShowsOnlyOverARunningGame() = runTest {
        // From the title: no game, no World tab.
        val title = viewModel(FakeGameRepository(saves), fromGame = false)
        title.state.test {
            val state = expectMostRecentItem()
            assertEquals(listOf(SettingsTab.Display, SettingsTab.Saves), state.tabs)
            assertNull(state.world)
        }
        // A game running but Settings opened from the title (not the pause menu): still none.
        val notFromGame = viewModel(running(), fromGame = false)
        notFromGame.state.test {
            assertNull(expectMostRecentItem().world)
        }
        // From the pause menu without a running game: none.
        val noGame = viewModel(FakeGameRepository(saves), fromGame = true)
        noGame.state.test {
            assertFalse(SettingsTab.World in expectMostRecentItem().tabs)
        }
        // From the pause menu over a running game: World, with the world's danger (Mild offline).
        val paused = viewModel(running(), fromGame = true)
        paused.state.test {
            val state = expectMostRecentItem()
            assertEquals(listOf(SettingsTab.Display, SettingsTab.Saves, SettingsTab.World), state.tabs)
            val world = assertNotNull(state.world)
            assertEquals(MiningDanger.MILD, world.danger)
            assertFalse(world.locked)
            assertEquals(listOf("Real", "Mild", "Off"), world.choices.map { it.label })
            paused.onAction(SettingsAction.SelectTab(SettingsTab.World))
            assertEquals(SettingsTab.World, expectMostRecentItem().tab)
        }
    }

    @Test
    fun choosingADangerSendsTheAction() = runTest {
        val game = running()
        val viewModel = viewModel(game, fromGame = true)
        viewModel.state.test {
            viewModel.onAction(SettingsAction.SetCaveDanger(MiningDanger.OFF))
            assertEquals(MiningDanger.OFF, game.game.value!!.state.tunables.mining.danger)
            assertEquals(MiningDanger.OFF, expectMostRecentItem().world?.danger)
            viewModel.onAction(SettingsAction.SetCaveDanger(MiningDanger.REAL))
            assertEquals(MiningDanger.REAL, game.game.value!!.state.tunables.mining.danger)
            assertEquals(MiningDanger.REAL, expectMostRecentItem().world?.danger)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun choosingPoliticsSendsTheAction() = runTest {
        val game = running()
        val viewModel = viewModel(game, fromGame = true)
        viewModel.state.test {
            assertEquals(Politics.DRAMA, expectMostRecentItem().world?.politics)
            viewModel.onAction(SettingsAction.SetPolitics(Politics.CLEAN))
            assertEquals(Politics.CLEAN, game.game.value!!.state.tunables.drama.politics)
            assertEquals(Politics.CLEAN, expectMostRecentItem().world?.politics)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun choosingGrowthPaceSendsTheAction() = runTest {
        val game = running()
        val viewModel = viewModel(game, fromGame = true)
        viewModel.state.test {
            assertEquals(GrowthPace.NORMAL, expectMostRecentItem().world?.growthPace)
            viewModel.onAction(SettingsAction.SetGrowthPace(GrowthPace.FAST))
            assertEquals(GrowthPace.FAST, game.game.value!!.state.growthPace)
            assertEquals(GrowthPace.FAST, expectMostRecentItem().world?.growthPace)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun togglingGrowingPainsSendsTheAction() = runTest {
        val game = running()
        val viewModel = viewModel(game, fromGame = true)
        viewModel.state.test {
            assertEquals(true, expectMostRecentItem().world?.growingPains)
            viewModel.onAction(SettingsAction.SetGrowingPains(false))
            assertEquals(false, game.game.value!!.state.tunables.government.town.pains.enabled)
            assertEquals(false, expectMostRecentItem().world?.growingPains)
            viewModel.onAction(SettingsAction.SetGrowingPains(true))
            assertEquals(true, expectMostRecentItem().world?.growingPains)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun choosingIncidentsSendsTheActionAndKeepsPolitics() = runTest {
        val game = running()
        val viewModel = viewModel(game, fromGame = true)
        viewModel.state.test {
            assertEquals(IncidentLevel.NORMAL, expectMostRecentItem().world?.incidents)
            viewModel.onAction(SettingsAction.SetPolitics(Politics.AI_ONLY))
            viewModel.onAction(SettingsAction.SetIncidents(IncidentLevel.LOW))
            assertEquals(IncidentLevel.LOW, game.game.value!!.state.tunables.drama.incidents)
            assertEquals(Politics.AI_ONLY, game.game.value!!.state.tunables.drama.politics)
            val world = expectMostRecentItem().world
            assertEquals(IncidentLevel.LOW, world?.incidents)
            assertEquals(Politics.AI_ONLY, world?.politics)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun inTheCaveItIsLockedAndARefusalSaysWhy() = runTest {
        val game = running()
        game.update { s ->
            s.copy(players = s.players.map { if (it.human) it.copy(mining = it.mining.copy(floor = 2)) else it })
        }
        val viewModel = viewModel(game, fromGame = true)
        viewModel.state.test {
            assertTrue(expectMostRecentItem().world!!.locked)
            viewModel.onAction(SettingsAction.SetCaveDanger(MiningDanger.OFF))
            val state = expectMostRecentItem()
            assertEquals(MiningDanger.MILD, game.game.value!!.state.tunables.mining.danger)
            assertEquals("The cave danger can't change while you're in the cave.", state.message)
        }
    }
}
