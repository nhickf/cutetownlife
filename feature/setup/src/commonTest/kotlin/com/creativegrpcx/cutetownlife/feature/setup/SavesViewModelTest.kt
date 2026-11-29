package com.creativegrpcx.cutetownlife.feature.setup

import app.cash.turbine.test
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
class SavesViewModelTest {
    @BeforeTest
    fun mainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun reset() = Dispatchers.resetMain()

    @Test
    fun cardsShowNameRoleVillageDateCashAndPlayTime() = runTest {
        val saves = FakeSavesRepository(mapOf(1 to testCard(cash = 2_350, playTimeSeconds = 3_900)))
        val viewModel = SavesViewModel(FakeGameRepository(), saves)
        viewModel.state.test {
            val slots = expectMostRecentItem().slots
            assertEquals(
                SlotUi(
                    1,
                    filled = true,
                    lines = listOf("Juan · Farmer", "Bagong Nayon · Year 1 · Dry 3", "₱2,350 · 1h 05m"),
                ),
                slots[0],
            )
            assertEquals(SlotUi(2, filled = false, lines = listOf("Empty slot")), slots[1])
            assertEquals(3, slots.size)
        }
    }

    @Test
    fun deleteRemovesTheSlotOnlyAfterTheConfirm() = runTest {
        val saves = FakeSavesRepository(mapOf(1 to testCard(), 2 to testCard(name = "Ana")))
        val viewModel = SavesViewModel(FakeGameRepository(), saves)
        viewModel.state.test {
            viewModel.onAction(SavesAction.Select(2))
            viewModel.onAction(SavesAction.Delete)
            val asking = expectMostRecentItem()
            assertEquals(2, asking.confirmDelete)
            assertTrue(asking.slots[1].filled)
            assertTrue(saves.deleted.isEmpty())

            // Keep (or Back, or the scrim) cancels: nothing is deleted.
            viewModel.onAction(SavesAction.CancelDelete)
            val kept = expectMostRecentItem()
            assertNull(kept.confirmDelete)
            assertTrue(kept.slots[1].filled)
            assertTrue(saves.deleted.isEmpty())

            viewModel.onAction(SavesAction.Delete)
            viewModel.onAction(SavesAction.ConfirmDelete)
            val deleted = expectMostRecentItem()
            assertEquals(listOf(2), saves.deleted)
            assertFalse(deleted.slots[1].filled)
            assertTrue(deleted.slots[0].filled)
            assertNull(deleted.confirmDelete)
            assertNull(deleted.selected)
        }
    }

    @Test
    fun deleteAndPlayNeedAFilledSlotSelected() = runTest {
        val saves = FakeSavesRepository(mapOf(1 to testCard()))
        val game = FakeGameRepository()
        val viewModel = SavesViewModel(game, saves)
        viewModel.state.test {
            viewModel.onAction(SavesAction.Select(2))
            viewModel.onAction(SavesAction.Delete)
            viewModel.onAction(SavesAction.Play)
            val state = expectMostRecentItem()
            assertFalse(state.canPlay)
            assertNull(state.confirmDelete)
            assertNull(state.destination)
            assertTrue(game.opened.isEmpty())
        }
    }

    @Test
    fun playOpensTheSelectedSlotAndNewGameFillsAnEmptyOne() = runTest {
        val saves = FakeSavesRepository(mapOf(1 to testCard()))
        val game = FakeGameRepository(saves)
        val viewModel = SavesViewModel(game, saves)
        viewModel.state.test {
            viewModel.onAction(SavesAction.Select(1))
            viewModel.onAction(SavesAction.Play)
            assertEquals(SetupDestination.World(1), expectMostRecentItem().destination)
            assertEquals(listOf(1), game.opened)
            viewModel.onAction(SavesAction.Navigated)

            viewModel.onAction(SavesAction.NewGame(3))
            val started = expectMostRecentItem()
            assertEquals(SetupDestination.World(3), started.destination)
            assertEquals(listOf(3), game.newGames)
            assertTrue(started.slots[2].filled)
        }
    }
}
