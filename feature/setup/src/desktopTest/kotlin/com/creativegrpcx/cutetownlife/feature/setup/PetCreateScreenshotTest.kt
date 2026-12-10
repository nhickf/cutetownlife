package com.creativegrpcx.cutetownlife.feature.setup

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTownTheme
import com.creativegrpcx.cutetownlife.core.designsystem.ThemeMode
import com.creativegrpcx.cutetownlife.core.sim.PetChoice
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat

/**
 * Renders the creation step's Pet panel (CTL-908) to docs/screenshots/CTL-908 in Light and Dusk, portrait (412 wide) and
 * landscape (915 wide), both tall (1250 / 1000 dp) so the whole form, Pet panel included, shows without scrolling: a cat named Mochi, and None with the stray note.
 * No pack art: the portrait and the pet pictures are placeholders.
 */
class PetCreateScreenshotTest {
    private val out = File(System.getProperty("screenshotsOut") ?: "build/screenshots", "CTL-908").apply { mkdirs() }

    private fun shot(name: String, state: CreateUiState) {
        for (mode in listOf(ThemeMode.Light, ThemeMode.Dusk)) {
            for (portrait in listOf(true, false)) {
                val (width, height) = if (portrait) 412 to 1250 else 915 to 1000
                val png = ImageComposeScene(width = width, height = height, density = Density(1f)) {
                    CuteTownTheme(mode = mode) { CreateScreen(state, onAction = {}, onBack = {}) }
                }.use { it.render(0L).encodeToData(EncodedImageFormat.PNG)!!.bytes }
                val file = File(
                    out,
                    "$name-${if (mode == ThemeMode.Light) "light" else "dusk"}-${if (portrait) "portrait" else "landscape"}.png",
                )
                file.writeBytes(png)
                assertTrue(file.length() > 0)
            }
        }
    }

    private val base = CreateUiState(slot = 1, name = "Juan")

    @Test
    fun createWithACat() = shot("create-cat", base.copy(pet = PetChoice.CAT, petName = "Mochi"))

    @Test
    fun createWithNoPet() = shot("create-none-stray-note", base.copy(pet = PetChoice.NONE))
}
