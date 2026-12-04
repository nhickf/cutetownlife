package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTownTheme
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat

/** Renders the cave floor, the cave-in prompt and the injury card (D-1103) to docs/screenshots/CTL-805, no atlas. */
class CaveScreenshotTest {
    private val out = File(System.getProperty("screenshotsOut") ?: "build/screenshots", "CTL-805").apply { mkdirs() }

    private fun shot(name: String, content: @Composable () -> Unit) {
        val png = ImageComposeScene(width = 960, height = 540, density = Density(1f)) {
            CuteTownTheme { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { content() } }
        }.use { it.render().encodeToData(EncodedImageFormat.PNG)!!.bytes }
        val file = File(out, "$name.png")
        file.writeBytes(png)
        assertTrue(file.length() > 0)
    }

    private val floor = CaveUi(
        floor = 7,
        rocks = List(10) { i ->
            CaveRockUi(broken = i < 3, ore = i % 3 == 0, ladder = i == 1)
        },
        chip = "Floor 7 · 7 rocks left",
        band = "Stone, Coal, Copper ore",
        lamp = true,
        elevator = false,
        ladderFound = true,
        deepest = false,
        safe = false,
        leave = "Back up · 5 min",
    )

    @Test
    fun rendersACaveFloor() = shot("cave-floor") { CaveFloorView(floor, {}) }

    @Test
    fun rendersTheCaveMouthSheet() = shot("cave-mouth") {
        CaveMouthSheetView(
            CaveMouthSheet(
                floors = listOf(1, 5, 10),
                worn = "You have: Hard hat, Lamp, 2 support beams",
                danger = "Danger: Mild (warnings, no injuries)",
                note = "Floors 1–20. Closed on typhoon days.",
            ),
        ) {}
    }

    @Test
    fun rendersTheCaveInPrompt() = shot("cave-in-prompt") {
        CaveInPrompt(
            CaveInUi(
                caption = "[The rock creaks]",
                text = "The rock creaks. Dust is falling. A cave-in may come on your next swing.",
                danger = "Keep swinging and you could be hurt.",
                shore = "Shore up (3 stamina, 1 beam)",
                canShore = false,
                shoreNote = "No support beams",
            ),
        ) {}
    }

    @Test
    fun rendersTheInjuryCard() = shot("injury-card") {
        InjuryCardView(
            InjuryCard(stamina = 20, dropped = listOf("2 Copper ore", "1 Coal"), fee = "₱120", canPay = true),
        ) {}
    }
}
