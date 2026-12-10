package com.creativegrpcx.cutetownlife.feature.setup

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTownTheme
import com.creativegrpcx.cutetownlife.core.sim.Role
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat

/** Renders the creator in join mode (CTL-988) to docs/screenshots/CTL-988/create-join.png. No pack art. */
class CreateJoinCtl988ScreenshotTest {
    private val out = File(System.getProperty("screenshotsOut") ?: "build/screenshots", "CTL-988").apply { mkdirs() }

    @Test
    fun createJoin() {
        val state = CreateUiState(joining = true, name = "Mara", role = Role.VENDOR)
        val png = ImageComposeScene(width = 412, height = 1100, density = Density(1f)) {
            CuteTownTheme { CreateScreen(state, onAction = {}, onBack = {}) }
        }.use { it.render(0L).encodeToData(EncodedImageFormat.PNG)!!.bytes }
        val file = File(out, "create-join.png")
        file.writeBytes(png)
        assertTrue(file.length() > 0)
    }
}
