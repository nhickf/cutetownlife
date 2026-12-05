package com.creativegrpcx.cutetownlife.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTownTheme
import com.creativegrpcx.cutetownlife.core.designsystem.PixelScale
import com.creativegrpcx.cutetownlife.core.designsystem.Primitives
import com.creativegrpcx.cutetownlife.core.model.UiScale
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat

/** Renders Settings · Saves (CTL-816) to docs/screenshots/CTL-816: the tab, the import slot picker, the desktop panel. */
class SavesScreenshotTest {
    private val out = File(System.getProperty("screenshotsOut") ?: "build/screenshots", "CTL-816").apply { mkdirs() }

    private fun shot(name: String, width: Int, height: Int, content: @Composable () -> Unit) {
        val png = ImageComposeScene(width = width, height = height, density = Density(1f)) {
            CuteTownTheme(scale = PixelScale(2)) { content() }
        }.use { it.render().encodeToData(EncodedImageFormat.PNG)!!.bytes }
        val file = File(out, "$name.png")
        file.writeBytes(png)
        assertTrue(file.length() > 0)
    }

    private val slots = listOf(
        SaveSlotUi(
            1,
            filled = true,
            lines = listOf("Juan · Farmer", "Bagong Nayon · Year 1 · Dry 14", "₱4,250 · 3 h 10 min"),
            title = "Bagong Nayon, Year 1 · Dry 14",
            note = "Asks before replacing",
        ),
        SaveSlotUi(2, filled = false, lines = listOf("Empty slot")),
        SaveSlotUi(
            3,
            filled = true,
            lines = listOf("Ana · Fisher", "Mabini · Year 2 · Rainy 3", "₱12,800 · 21 h 5 min"),
            title = "Mabini, Year 2 · Rainy 3",
            enabled = false,
            note = "Playing now: save and quit to replace it",
        ),
    )

    @Test
    fun rendersTheSavesTab() {
        shot("settings-saves-phone", 360, 800) {
            SettingsScreen(
                SettingsUiState(tab = SettingsTab.Saves, saves = SavesUi(slots = slots)),
                "0.1.0",
                {},
                {},
            )
        }
    }

    @Test
    fun rendersTheImportSlotPicker() {
        shot("settings-saves-import-picker", 360, 800) {
            val saves = SavesUi(
                slots = slots,
                picker = SlotPicker.Import,
                importing = listOf("Lito · Vendor", "San Isidro · Year 1 · Wet 20", "₱2,900 · 1 h 40 min"),
            )
            SettingsScreen(SettingsUiState(tab = SettingsTab.Saves, saves = saves), "0.1.0", {}, {})
        }
    }

    @Test
    fun rendersTheExportPickerOnDesktop() {
        shot("settings-saves-desktop-export", 1280, 720) {
            Box(Modifier.fillMaxSize().background(Primitives.Leaf500)) {
                val exportSlots = slots.map {
                    if (it.filled) {
                        it.copy(enabled = true, note = null)
                    } else {
                        it.copy(enabled = false, note = "Nothing to export")
                    }
                }
                val state = SettingsUiState(
                    desktop = true,
                    scaleOptions = UiScale.fitting(720),
                    saves = SavesUi(slots = exportSlots, picker = SlotPicker.Export),
                )
                SettingsScreen(state, "0.1.0", {}, {})
            }
        }
    }
}
