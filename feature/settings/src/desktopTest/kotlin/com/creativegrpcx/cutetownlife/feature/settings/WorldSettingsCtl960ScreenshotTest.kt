package com.creativegrpcx.cutetownlife.feature.settings

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTownTheme
import com.creativegrpcx.cutetownlife.core.designsystem.ThemeMode
import com.creativegrpcx.cutetownlife.core.model.UiScale
import com.creativegrpcx.cutetownlife.core.sim.IncidentLevel
import com.creativegrpcx.cutetownlife.core.sim.MiningDanger
import com.creativegrpcx.cutetownlife.core.sim.Politics
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat

/** Renders Settings · World with the Politics and Incidents rows (CTL-960) to docs/screenshots/CTL-960. */
class WorldSettingsCtl960ScreenshotTest {
    private val out = File(System.getProperty("screenshotsOut") ?: "build/screenshots", "CTL-960").apply { mkdirs() }

    @Test
    fun theWorldTabWithPoliticsAndIncidents() {
        val state = SettingsUiState(
            tabs = SettingsTab.entries,
            tab = SettingsTab.World,
            world = WorldSettingsUi(MiningDanger.MILD, locked = false, Politics.DRAMA, IncidentLevel.LOW),
            scaleOptions = UiScale.entries,
        )
        for (mode in listOf(ThemeMode.Light, ThemeMode.Dusk)) {
            for (portrait in listOf(true, false)) {
                val (width, height) = if (portrait) 412 to 915 else 915 to 700
                val png = ImageComposeScene(width = width, height = height, density = Density(1f)) {
                    CuteTownTheme(mode = mode) { SettingsScreen(state, "0.1.0", {}, {}) }
                }.use { it.render(0L).encodeToData(EncodedImageFormat.PNG)!!.bytes }
                val file = File(
                    out,
                    "settings-world-${if (mode == ThemeMode.Light) "light" else "dusk"}-" +
                        "${if (portrait) "portrait" else "landscape"}.png",
                )
                file.writeBytes(png)
                assertTrue(file.length() > 0)
            }
        }
    }
}
