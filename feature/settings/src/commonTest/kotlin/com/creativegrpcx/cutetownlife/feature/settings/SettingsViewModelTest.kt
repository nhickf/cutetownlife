package com.creativegrpcx.cutetownlife.feature.settings

import app.cash.turbine.test
import com.creativegrpcx.cutetownlife.core.model.DeviceSettings
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.UiScale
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

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {
    @BeforeTest
    fun mainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun reset() = Dispatchers.resetMain()

    private fun viewModel(
        settings: FakeSettingsRepository = FakeSettingsRepository(),
        saves: FakeSavesRepository = FakeSavesRepository(),
        game: FakeGameRepository = FakeGameRepository(saves),
    ) = SettingsViewModel(settings, saves, game)

    @Test
    fun eachToggleUpdatesTheRepository() = runTest {
        val repo = FakeSettingsRepository()
        val viewModel = viewModel(repo)
        viewModel.state.test {
            viewModel.onAction(SettingsAction.SetLargeText(true))
            assertEquals(DeviceSettings(largeText = true), repo.settings.value)
            viewModel.onAction(SettingsAction.SetLeftHanded(true))
            viewModel.onAction(SettingsAction.SetHighContrast(true))
            viewModel.onAction(SettingsAction.SetUiScale(UiScale.X3))
            viewModel.onAction(SettingsAction.SetFullscreen(true))
            val expected = DeviceSettings(
                largeText = true,
                leftHanded = true,
                highContrast = true,
                uiScale = UiScale.X3,
                fullscreen = true,
            )
            assertEquals(expected, repo.settings.value)
            assertEquals(5, repo.updates)
            assertEquals(expected, expectMostRecentItem().settings)
        }
    }

    @Test
    fun theWindowDecidesTheScalesOffered() = runTest {
        val viewModel = viewModel(FakeSettingsRepository())
        viewModel.state.test {
            viewModel.onAction(SettingsAction.Window(desktop = true, heightDp = 720))
            val small = expectMostRecentItem()
            assertEquals(true, small.desktop)
            assertEquals(listOf(UiScale.AUTO, UiScale.X2), small.scaleOptions)
            viewModel.onAction(SettingsAction.Window(desktop = true, heightDp = 1080))
            assertEquals(UiScale.entries, expectMostRecentItem().scaleOptions)
        }
    }

    @Test
    fun aStoredScaleThatDoesNotFitShowsAsAuto() = runTest {
        val repo = FakeSettingsRepository(DeviceSettings(uiScale = UiScale.X4))
        val viewModel = viewModel(repo)
        viewModel.state.test {
            viewModel.onAction(SettingsAction.Window(desktop = true, heightDp = 720))
            assertEquals(UiScale.AUTO, expectMostRecentItem().shownScale)
            assertEquals(UiScale.X4, repo.settings.value.uiScale)
        }
    }

    @Test
    fun aFailedWriteShowsAMessageUntilDismissed() = runTest {
        val repo = FakeSettingsRepository().apply { failWrites = true }
        val viewModel = viewModel(repo)
        viewModel.state.test {
            viewModel.onAction(SettingsAction.SetFullscreen(true))
            assertEquals("Couldn't save the setting.", expectMostRecentItem().message)
            viewModel.onAction(SettingsAction.DismissMessage)
            assertNull(expectMostRecentItem().message)
        }
    }

    // CTL-816: Settings · Saves, with a fake exporter standing in for the platform's dialogs.

    /** The platform dialogs: [exported] records each written file; [pickNext] is what the open dialog returns. */
    private class FakeExporter : SaveFileExporter {
        val exported = mutableListOf<Pair<String, ByteArray>>()
        var pickNext: FileResult = FileResult.Cancelled
        var exportResult: FileResult = FileResult.Exported

        override suspend fun export(fileName: String, bytes: ByteArray): FileResult {
            if (exportResult == FileResult.Exported) exported += fileName to bytes
            return exportResult
        }

        override suspend fun pick(): FileResult = pickNext
    }

    /** What the route does: opens the dialog the state asks for and hands the result back. */
    private suspend fun SettingsViewModel.runDialog(files: FakeExporter) {
        val request = assertNotNull(state.value.saves.request, "a dialog was asked for")
        onAction(SettingsAction.FileDone(files.run(request)))
    }

    @Test
    fun theSavesTabIsListed() = runTest {
        val viewModel = viewModel()
        viewModel.state.test {
            assertEquals(listOf(SettingsTab.Display, SettingsTab.Saves), awaitItem().tabs)
            viewModel.onAction(SettingsAction.SelectTab(SettingsTab.Saves))
            assertEquals(SettingsTab.Saves, expectMostRecentItem().tab)
        }
    }

    @Test
    fun exportingAFilledSlotWritesItsFile() = runTest {
        val saves = FakeSavesRepository(mapOf(2 to testCard(village = "San Isidro")))
        val viewModel = viewModel(saves = saves)
        val files = FakeExporter()
        viewModel.state.test {
            viewModel.onAction(SettingsAction.StartExport)
            val picker = expectMostRecentItem().saves
            assertEquals(SlotPicker.Export, picker.picker)
            assertEquals(listOf(false, true, false), picker.slots.map { it.enabled }, "only filled slots export")
            viewModel.onAction(SettingsAction.PickSlot(2))
            viewModel.runDialog(files)
            val done = expectMostRecentItem().saves
            assertNull(done.picker)
            assertNull(done.request)
            assertEquals("Save exported.", done.notice)
            val (name, bytes) = files.exported.single()
            assertEquals("cutetownlife-san-isidro-2.ctlsave", name)
            assertEquals("San Isidro", saves.readSaveFile(bytes)?.villageName, "the file holds slot 2's save")
        }
    }

    @Test
    fun anEmptySlotHasNothingToExportAndACancelledDialogChangesNothing() = runTest {
        val viewModel = viewModel(saves = FakeSavesRepository(mapOf(1 to testCard())))
        val files = FakeExporter().apply { exportResult = FileResult.Cancelled }
        viewModel.state.test {
            viewModel.onAction(SettingsAction.StartExport)
            viewModel.onAction(SettingsAction.PickSlot(3))
            assertNull(expectMostRecentItem().saves.request, "an empty slot isn't exported")
            viewModel.onAction(SettingsAction.PickSlot(1))
            viewModel.runDialog(files)
            val state = expectMostRecentItem()
            assertEquals(SavesUi(slots = state.saves.slots), state.saves)
            assertNull(state.message)
        }
    }

    @Test
    fun importingIntoAnEmptySlotFillsIt() = runTest {
        val saves = FakeSavesRepository(mapOf(1 to testCard()))
        val viewModel = viewModel(saves = saves)
        val file = saves.saveFile(testCard(name = "Ana", village = "Mabini"))
        val files = FakeExporter().apply { pickNext = FileResult.Picked(file) }
        viewModel.state.test {
            viewModel.onAction(SettingsAction.StartImport)
            assertEquals(FileRequest.Open, expectMostRecentItem().saves.request)
            viewModel.runDialog(files)
            val picker = expectMostRecentItem().saves
            assertEquals(SlotPicker.Import, picker.picker)
            assertEquals("Ana · Farmer", picker.importing.first())
            viewModel.onAction(SettingsAction.PickSlot(3))
            val done = expectMostRecentItem().saves
            assertNull(done.picker)
            assertEquals("Imported into slot 3.", done.notice)
            assertEquals(listOf(3 to testCard(name = "Ana", village = "Mabini")), saves.imported)
            assertTrue(done.slots[2].filled)
        }
    }

    @Test
    fun replacingAFilledSlotAsksFirst() = runTest {
        val saves = FakeSavesRepository(mapOf(1 to testCard(village = "Bagong Nayon", date = GameDate(14))))
        val viewModel = viewModel(saves = saves)
        val files = FakeExporter().apply { pickNext = FileResult.Picked(saves.saveFile(testCard(village = "Mabini"))) }
        viewModel.state.test {
            viewModel.onAction(SettingsAction.StartImport)
            viewModel.runDialog(files)
            viewModel.onAction(SettingsAction.PickSlot(1))
            val asking = expectMostRecentItem().saves
            assertEquals(1, asking.confirmReplace?.slot)
            assertEquals("Bagong Nayon, Year 1 · Dry 14", asking.confirmReplace?.title)
            assertTrue(saves.imported.isEmpty(), "nothing replaced before the answer")

            viewModel.onAction(SettingsAction.CancelReplace)
            val back = expectMostRecentItem().saves
            assertNull(back.confirmReplace)
            assertTrue(saves.imported.isEmpty())
            assertEquals(SlotPicker.Import, back.picker, "back to the picker")

            viewModel.onAction(SettingsAction.PickSlot(1))
            viewModel.onAction(SettingsAction.ConfirmReplace)
            assertEquals("Mabini", saves.imported.single().second.villageName)
            assertEquals(1, saves.imported.single().first)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun aFileThatIsNotASaveChangesNothing() = runTest {
        val saves = FakeSavesRepository(mapOf(1 to testCard()))
        val viewModel = viewModel(saves = saves)
        val files = FakeExporter().apply { pickNext = FileResult.Picked("a photo".encodeToByteArray()) }
        viewModel.state.test {
            val before = awaitItem().saves.slots
            viewModel.onAction(SettingsAction.StartImport)
            viewModel.runDialog(files)
            val state = expectMostRecentItem()
            assertEquals(NOT_A_SAVE, state.message)
            assertNull(state.saves.picker, "no slot is offered")
            assertEquals(before, state.saves.slots)
            assertTrue(saves.imported.isEmpty())
        }
    }

    @Test
    fun theGameBeingPlayedCannotBeReplaced() = runTest {
        val saves = FakeSavesRepository(mapOf(1 to testCard()))
        val game = FakeGameRepository(saves)
        game.open(1)
        val viewModel = viewModel(saves = saves, game = game)
        val files = FakeExporter().apply { pickNext = FileResult.Picked(saves.saveFile(testCard(village = "Mabini"))) }
        viewModel.state.test {
            viewModel.onAction(SettingsAction.StartImport)
            viewModel.runDialog(files)
            val slot = expectMostRecentItem().saves.slots.first()
            assertFalse(slot.enabled)
            assertEquals("Playing now: save and quit to replace it", slot.note)
            viewModel.onAction(SettingsAction.PickSlot(1))
            assertNull(viewModel.state.value.saves.confirmReplace)
            assertTrue(saves.imported.isEmpty())
            cancelAndIgnoreRemainingEvents()
        }
    }
}
