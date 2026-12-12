package com.creativegrpcx.cutetownlife.feature.setup

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTownTheme
import com.creativegrpcx.cutetownlife.core.designsystem.ThemeMode
import com.creativegrpcx.cutetownlife.core.sim.IncidentLevel
import com.creativegrpcx.cutetownlife.core.sim.Politics
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat

/**
 * Renders the creation step's World row (CTL-1027: Politics and Incidents) to docs/screenshots/CTL-1027 in Light and
 * Dusk, portrait (412 wide) and landscape (915 wide), both tall so the whole form shows without scrolling.
 * No pack art: the portrait is a placeholder.
 */
class WorldCreateCtl1027ScreenshotTest {
    private val out = File(System.getProperty("screenshotsOut") ?: "build/screenshots", "CTL-1027").apply { mkdirs() }

    @Test
    fun createWithGrowingPains() {
        val state =
            CreateUiState(
                slot = 1,
                name = "Juan",
                politics = Politics.CLEAN,
                incidents = IncidentLevel.LOW,
                growingPains = false,
            )
        for (mode in listOf(ThemeMode.Light, ThemeMode.Dusk)) {
            for (portrait in listOf(true, false)) {
                val (width, height) = if (portrait) 412 to 2000 else 915 to 1900
                val png = ImageComposeScene(width = width, height = height, density = Density(1f)) {
                    CuteTownTheme(mode = mode) { CreateScreen(state, onAction = {}, onBack = {}) }
                }.use { it.render(0L).encodeToData(EncodedImageFormat.PNG)!!.bytes }
                val file = File(
                    out,
                    "create-world-${if (mode == ThemeMode.Light) "light" else "dusk"}-" +
                        "${if (portrait) "portrait" else "landscape"}.png",
                )
                file.writeBytes(png)
                assertTrue(file.length() > 0)
            }
        }
    }
}
