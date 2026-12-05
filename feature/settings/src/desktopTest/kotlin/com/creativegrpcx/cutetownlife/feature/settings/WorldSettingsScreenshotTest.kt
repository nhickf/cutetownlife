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
import com.creativegrpcx.cutetownlife.core.sim.MiningDanger
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat

/** Renders Settings · World (CTL-817) to docs/screenshots/CTL-817: the phone tab, locked in the cave, the desktop panel. */
class WorldSettingsScreenshotTest {
    private val out = File(System.getProperty("screenshotsOut") ?: "build/screenshots", "CTL-817").apply { mkdirs() }

    private fun shot(name: String, width: Int, height: Int, content: @Composable () -> Unit) {
        val png = ImageComposeScene(width = width, height = height, density = Density(1f)) {
            CuteTownTheme(scale = PixelScale(2)) { content() }
        }.use { it.render().encodeToData(EncodedImageFormat.PNG)!!.bytes }
        val file = File(out, "$name.png")
        file.writeBytes(png)
        assertTrue(file.length() > 0)
    }

    private fun state(locked: Boolean = false, desktop: Boolean = false) = SettingsUiState(
        tabs = SettingsTab.entries,
        tab = SettingsTab.World,
        world = WorldSettingsUi(MiningDanger.MILD, locked),
        desktop = desktop,
        scaleOptions = if (desktop) UiScale.fitting(720) else UiScale.entries,
    )

    @Test
    fun rendersTheWorldTab() {
        shot("settings-world-phone", 360, 800) { SettingsScreen(state(), "0.1.0", {}, {}) }
    }

    @Test
    fun rendersTheWorldTabLockedInTheCave() {
        shot("settings-world-locked", 360, 800) { SettingsScreen(state(locked = true), "0.1.0", {}, {}) }
    }

    @Test
    fun rendersTheDesktopPanelsWorldSection() {
        shot("settings-world-desktop", 1280, 1400) {
            Box(Modifier.fillMaxSize().background(Primitives.Leaf500)) {
                SettingsScreen(state(desktop = true), "0.1.0", {}, {})
            }
        }
    }
}
