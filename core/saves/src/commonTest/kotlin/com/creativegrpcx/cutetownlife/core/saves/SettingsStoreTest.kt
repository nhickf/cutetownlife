package com.creativegrpcx.cutetownlife.core.saves

import com.creativegrpcx.cutetownlife.core.model.DeviceSettings
import com.creativegrpcx.cutetownlife.core.model.UiScale
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem

/** CTL-815: the device settings beside the slots; never throws, defaults when there is nothing to read. */
class SettingsStoreTest {
    private val fs = FakeFileSystem()
    private val root = "/data/saves".toPath()
    private val store = SettingsStore(fs, root)

    @AfterTest
    fun noFileLeftOpen() = fs.checkNoOpenFiles()

    @Test
    fun roundTrip() {
        val settings = DeviceSettings(
            largeText = true,
            leftHanded = true,
            highContrast = true,
            uiScale = UiScale.X3,
            fullscreen = true,
        )
        assertEquals(WriteResult.Done, store.save(settings))
        assertEquals(settings, store.load())
        assertEquals(settings, SettingsStore(fs, root).load())
        assertFalse(fs.exists(root / "settings.json.tmp"))
    }

    @Test
    fun missingFileGivesTheDefaults() {
        assertEquals(DeviceSettings(), store.load())
    }

    @Test
    fun corruptFileGivesTheDefaults() {
        fs.createDirectories(root)
        fs.write(root / "settings.json") { writeUtf8("{\"largeText\": tru") }
        assertEquals(DeviceSettings(), store.load())
        fs.write(root / "settings.json") { writeUtf8("{\"uiScale\": \"X9\"}") }
        assertEquals(DeviceSettings(), store.load())
    }

    @Test
    fun unknownFieldsAreIgnored() {
        fs.createDirectories(root)
        fs.write(root / "settings.json") { writeUtf8("{\"leftHanded\": true, \"vibration\": true}") }
        assertEquals(DeviceSettings(leftHanded = true), store.load())
    }

    @Test
    fun theDesktopScalesAWindowFits() {
        assertEquals(listOf(UiScale.AUTO, UiScale.X2), UiScale.fitting(720))
        assertEquals(listOf(UiScale.AUTO, UiScale.X2, UiScale.X3), UiScale.fitting(810))
        assertEquals(UiScale.entries, UiScale.fitting(1080))
        assertEquals(listOf(UiScale.AUTO, UiScale.X2), UiScale.fitting(400))
    }
}
