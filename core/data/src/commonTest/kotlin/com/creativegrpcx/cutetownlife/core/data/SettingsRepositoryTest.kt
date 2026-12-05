package com.creativegrpcx.cutetownlife.core.data

import com.creativegrpcx.cutetownlife.core.model.DeviceSettings
import com.creativegrpcx.cutetownlife.core.model.UiScale
import com.creativegrpcx.cutetownlife.core.saves.SettingsStore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem

/** CTL-815: settings change at once and are on storage for the next start. */
class SettingsRepositoryTest {
    private val fs = FakeFileSystem()
    private val root = "/data/saves".toPath()

    @Test
    fun anUpdateAppliesAndIsStored() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val repository = DefaultSettingsRepository(SettingsStore(fs, root), dispatcher)
        assertEquals(DeviceSettings(), repository.settings.value)

        assertTrue(repository.update { it.copy(leftHanded = true) })
        assertTrue(repository.update { it.copy(uiScale = UiScale.X3) })
        val expected = DeviceSettings(leftHanded = true, uiScale = UiScale.X3)
        assertEquals(expected, repository.settings.value)

        val again = DefaultSettingsRepository(SettingsStore(fs, root), dispatcher)
        assertEquals(expected, again.settings.value)
    }
}
