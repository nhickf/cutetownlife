package com.creativegrpcx.cutetownlife.feature.setup

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTownTheme
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat

/** Renders the title with Play together (CTL-986, D-1001) to docs/screenshots/CTL-986: first launch and with a save. */
class TitleCtl986ScreenshotTest {
    private val out = File(System.getProperty("screenshotsOut") ?: "build/screenshots", "CTL-986").apply { mkdirs() }

    @Test
    fun titleWithPlayTogether() {
        val states = mapOf(
            "first-launch" to TitleUiState(loading = false),
            "with-save" to TitleUiState(
                loading = false,
                continueGame = ContinueGame(1, "Juan · Bagong Nayon · Year 1 · Dry 14"),
                showSaves = true,
            ),
        )
        for ((name, state) in states) {
            for (portrait in listOf(true, false)) {
                val (width, height) = if (portrait) 412 to 915 else 915 to 412
                val png = ImageComposeScene(width = width, height = height, density = Density(1f)) {
                    CuteTownTheme { TitleScreen(state, "0.1.0") {} }
                }.use { it.render(0L).encodeToData(EncodedImageFormat.PNG)!!.bytes }
                val file = File(out, "title-$name-${if (portrait) "portrait" else "landscape"}.png")
                file.writeBytes(png)
                assertTrue(file.length() > 0)
            }
        }
    }
}
