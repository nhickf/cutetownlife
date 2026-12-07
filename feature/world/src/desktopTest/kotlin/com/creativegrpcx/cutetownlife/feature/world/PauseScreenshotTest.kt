package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTownTheme
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.render.MapView
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat

/**
 * Renders the pause menu (CTL-814, D-802) to docs/screenshots/CTL-814: over the village on desktop (640 x 360 art px,
 * x2) with Quit to desktop, on a phone (180 x 400 art px, x2) without it, and the Controls list. No pack art: the
 * map's tiles are placeholder boxes.
 */
class PauseScreenshotTest {
    private val out = File(System.getProperty("screenshotsOut") ?: "build/screenshots", "CTL-814").apply { mkdirs() }
    private val docs = File(System.getProperty("screenshotsOut") ?: "../../docs/screenshots").parentFile

    private val menu = PauseMenu(saved = "Saved Year 1, Dry 14, 06:40")

    private val hud = HudUi(
        time = "06:52",
        afterMidnight = false,
        date = "Dry 14 · Sun",
        weather = WeatherIcon.Clear,
        cash = "₱2,480",
        stamina = 76,
        maxStamina = 100,
    )

    private fun shot(name: String, width: Int, height: Int, content: @Composable () -> Unit) {
        // Density 1: 2 screen px per art px, as the theme's default scale (x2).
        val png = ImageComposeScene(width = width, height = height, density = Density(1f)) {
            CuteTownTheme { content() }
        }.use { it.render().encodeToData(EncodedImageFormat.PNG)!!.bytes }
        val file = File(out, "$name.png")
        file.writeBytes(png)
        assertTrue(file.length() > 0)
    }

    /** The village under the HUD, as the world screen draws it, with [overlay] on top. */
    @Composable
    private fun village(overlay: @Composable () -> Unit) {
        val map = TiledMap.parse("village-v1", File(docs, "design/maps/village-v1.tmj").readText()).withFestival(null)
        Box(Modifier.fillMaxSize()) {
            MapView(map, Atlas.Placeholder, map.spawns.getValue("player-start"), Modifier.fillMaxSize(), unitPx = 2)
            Box(Modifier.align(Alignment.TopStart).padding(8.dp)) { HudClock(hud) }
            Box(Modifier.align(Alignment.TopEnd).padding(8.dp)) { HudStatus(hud, {}) }
            overlay()
        }
    }

    @Test
    fun rendersTheMenuOnDesktop() {
        shot("pause-desktop", 1280, 720) { village { PauseOverlay(menu, quitToDesktop = true, onAction = {}) } }
    }

    @Test
    fun rendersTheMenuOnAPhone() {
        shot("pause-phone", 360, 800) { village { PauseOverlay(menu, quitToDesktop = false, onAction = {}) } }
    }

    @Test
    fun rendersTheControlsList() {
        shot("controls-desktop", 1280, 720) {
            village { PauseOverlay(menu.copy(controls = true), quitToDesktop = true, onAction = {}) }
        }
        shot("controls-phone", 360, 800) {
            village { PauseOverlay(menu.copy(controls = true), quitToDesktop = false, onAction = {}) }
        }
    }
}
