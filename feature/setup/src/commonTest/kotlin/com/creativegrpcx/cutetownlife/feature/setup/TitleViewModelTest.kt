package com.creativegrpcx.cutetownlife.feature.setup

import app.cash.turbine.test
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.testing.FakeGameRepository
import com.creativegrpcx.cutetownlife.core.testing.FakeSavesRepository
import com.creativegrpcx.cutetownlife.core.testing.testCard
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

@OptIn(ExperimentalCoroutinesApi::class)
class TitleViewModelTest {
    @BeforeTest
    fun mainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun reset() = Dispatchers.resetMain()

    @Test
    fun firstLaunchShowsOnlyNewGameAndSettings() = runTest {
        val viewModel = TitleViewModel(FakeGameRepository(), FakeSavesRepository())
        viewModel.state.test {
            val state = expectMostRecentItem()
            assertFalse(state.loading)
            assertNull(state.continueGame)
            assertFalse(state.showSaves)
        }
    }

    @Test
    fun withASaveContinueShowsItsNameVillageAndDate() = runTest {
        val saves = FakeSavesRepository(mapOf(2 to testCard(date = GameDate(3))))
        val viewModel = TitleViewModel(FakeGameRepository(), saves)
        viewModel.state.test {
            val state = expectMostRecentItem()
            assertEquals(ContinueGame(2, "Juan · Bagong Nayon · Year 1 · Dry 3"), state.continueGame)
            assertTrue(state.showSaves)
        }
    }

    @Test
    fun playTogetherOpensHostOrJoin() = runTest {
        val viewModel = TitleViewModel(FakeGameRepository(), FakeSavesRepository())
        viewModel.state.test {
            viewModel.onAction(TitleAction.PlayTogether)
            assertEquals(SetupDestination.PlayTogether, expectMostRecentItem().destination)
        }
    }

    @Test
    fun settingsOpensTheSettingsScreen() = runTest {
        val viewModel = TitleViewModel(FakeGameRepository(), FakeSavesRepository())
        viewModel.state.test {
            viewModel.onAction(TitleAction.OpenSettings)
            assertEquals(SetupDestination.Settings, expectMostRecentItem().destination)
            viewModel.onAction(TitleAction.Navigated)
            assertNull(expectMostRecentItem().destination)
        }
    }

    @Test
    fun continueOpensTheMostRecentSlot() = runTest {
        val saves = FakeSavesRepository(
            mapOf(1 to testCard(name = "Ana"), 3 to testCard(name = "Juan")),
            last = 3,
        )
        val game = FakeGameRepository()
        val viewModel = TitleViewModel(game, saves)
        viewModel.state.test {
            assertEquals(3, expectMostRecentItem().continueGame?.slot)
            viewModel.onAction(TitleAction.Continue)
            assertEquals(SetupDestination.World(3), expectMostRecentItem().destination)
            assertEquals(listOf(3), game.opened)
            assertEquals(3, game.game.value?.slot)
            viewModel.onAction(TitleAction.Navigated)
            assertNull(expectMostRecentItem().destination)
        }
    }

    @Test
    fun newGameOpensCharacterCreationForTheFirstEmptySlot() = runTest {
        val saves = FakeSavesRepository(mapOf(1 to testCard()))
        val game = FakeGameRepository(saves)
        val viewModel = TitleViewModel(game, saves)
        viewModel.state.test {
            viewModel.onAction(TitleAction.NewGame)
            assertEquals(SetupDestination.Create(2), expectMostRecentItem().destination)
            // The game starts only once the character is made.
            assertTrue(game.newGames.isEmpty())
        }
    }

    @Test
    fun newGameWithEverySlotFilledOpensTheSaves() = runTest {
        val saves = FakeSavesRepository((1..3).associateWith { testCard() })
        val game = FakeGameRepository(saves)
        val viewModel = TitleViewModel(game, saves)
        viewModel.state.test {
            viewModel.onAction(TitleAction.NewGame)
            assertEquals(SetupDestination.Saves, expectMostRecentItem().destination)
            assertTrue(game.newGames.isEmpty())
        }
    }
}
