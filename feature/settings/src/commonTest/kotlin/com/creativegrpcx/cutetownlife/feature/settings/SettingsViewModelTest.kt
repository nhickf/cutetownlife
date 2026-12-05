package com.creativegrpcx.cutetownlife.feature.settings

import app.cash.turbine.test
import com.creativegrpcx.cutetownlife.core.model.DeviceSettings
import com.creativegrpcx.cutetownlife.core.model.UiScale
import com.creativegrpcx.cutetownlife.core.testing.FakeSettingsRepository
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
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

    @Test
    fun eachToggleUpdatesTheRepository() = runTest {
        val repo = FakeSettingsRepository()
        val viewModel = SettingsViewModel(repo)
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
        val viewModel = SettingsViewModel(FakeSettingsRepository())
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
        val viewModel = SettingsViewModel(repo)
        viewModel.state.test {
            viewModel.onAction(SettingsAction.Window(desktop = true, heightDp = 720))
            assertEquals(UiScale.AUTO, expectMostRecentItem().shownScale)
            assertEquals(UiScale.X4, repo.settings.value.uiScale)
        }
    }

    @Test
    fun aFailedWriteShowsAMessageUntilDismissed() = runTest {
        val repo = FakeSettingsRepository().apply { failWrites = true }
        val viewModel = SettingsViewModel(repo)
        viewModel.state.test {
            viewModel.onAction(SettingsAction.SetFullscreen(true))
            assertEquals("Couldn't save the setting.", expectMostRecentItem().message)
            viewModel.onAction(SettingsAction.DismissMessage)
            assertNull(expectMostRecentItem().message)
        }
    }
}
