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
 * Renders the early-sleep question (CTL-876, D-206) to docs/screenshots/CTL-876: going to bed at 12:00 in the house
 * asks "Sleep now?" with Sleep and Not yet, on a phone (180 x 400 art px, x2) and in landscape. No pack art: the map's
 * tiles are placeholder boxes.
 */
class EarlySleepScreenshotTest {
    private val out = File(System.getProperty("screenshotsOut") ?: "build/screenshots", "CTL-876").apply { mkdirs() }
    private val docs = File(System.getProperty("screenshotsOut") ?: "../../docs/screenshots").parentFile

    private val hud = HudUi(
        time = "12:00",
        afterMidnight = false,
        date = "Dry 7 · Sun",
        weather = WeatherIcon.Clear,
        cash = "₱2,480",
        stamina = 64,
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

    @Composable
    private fun house() {
        val map = TiledMap.parse("house-1", File(docs, "design/maps/house-1.tmj").readText()).withFestival(null)
        Box(Modifier.fillMaxSize()) {
            MapView(map, Atlas.Placeholder, map.spawns.getValue("wake"), Modifier.fillMaxSize(), unitPx = 2)
            Box(Modifier.align(Alignment.TopStart).padding(8.dp)) { HudClock(hud) }
            Box(Modifier.align(Alignment.TopEnd).padding(8.dp)) { HudStatus(hud, {}) }
            SleepQuestion(EARLY_SLEEP) {}
        }
    }

    @Test
    fun rendersTheQuestionOnAPhone() {
        shot("early-sleep-phone", 360, 800) { house() }
    }

    @Test
    fun rendersTheQuestionInLandscape() {
        shot("early-sleep-landscape", 915, 412) { house() }
    }
}
