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
import com.creativegrpcx.cutetownlife.core.model.DeviceSettings
import com.creativegrpcx.cutetownlife.core.model.UiScale
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat

/** Renders the settings screen (CTL-815, D-207) to docs/screenshots/CTL-815: phone, phone with large text, desktop. */
class SettingsScreenshotTest {
    private val out = File(System.getProperty("screenshotsOut") ?: "build/screenshots", "CTL-815").apply { mkdirs() }

    private fun shot(name: String, width: Int, height: Int, scale: PixelScale, content: @Composable () -> Unit) {
        val png = ImageComposeScene(width = width, height = height, density = Density(1f)) {
            CuteTownTheme(scale = scale) { content() }
        }.use { it.render().encodeToData(EncodedImageFormat.PNG)!!.bytes }
        val file = File(out, "$name.png")
        file.writeBytes(png)
        assertTrue(file.length() > 0)
    }

    @Test
    fun rendersThePhoneScreen() {
        shot("settings-display-phone", 360, 800, PixelScale(2)) {
            SettingsScreen(SettingsUiState(), "0.1.0", {}, {})
        }
    }

    @Test
    fun rendersThePhoneScreenWithLargeText() {
        shot("settings-display-phone-large", 360, 800, PixelScale(3)) {
            SettingsScreen(SettingsUiState(settings = DeviceSettings(largeText = true)), "0.1.0", {}, {})
        }
    }

    @Test
    fun rendersTheDesktopPanel() {
        shot("settings-desktop", 1280, 720, PixelScale(2)) {
            Box(Modifier.fillMaxSize().background(Primitives.Leaf500)) {
                val state = SettingsUiState(
                    settings = DeviceSettings(uiScale = UiScale.X2),
                    desktop = true,
                    scaleOptions = UiScale.fitting(720),
                )
                SettingsScreen(state, "0.1.0", {}, {})
            }
        }
    }
}
