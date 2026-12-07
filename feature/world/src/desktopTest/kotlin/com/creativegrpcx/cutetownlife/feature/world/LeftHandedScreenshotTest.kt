package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTownTheme
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat

/**
 * Renders the world screen's HUD on a phone (180 x 400 art px, x2) right- and left-handed (CTL-815, D-207) to
 * docs/screenshots/CTL-815: left-handed, the context button takes the bottom-left corner; the hotbar and the phone
 * button stay. No pack art: the map's tiles are placeholder boxes.
 */
class LeftHandedScreenshotTest {
    private val out = File(System.getProperty("screenshotsOut") ?: "build/screenshots", "CTL-815").apply { mkdirs() }
    private val docs = File(System.getProperty("screenshotsOut") ?: "../../docs/screenshots").parentFile

    private fun state(): WorldUiState {
        val map = TiledMap.parse("village-v1", File(docs, "design/maps/village-v1.tmj").readText()).withFestival(null)
        val spawn = map.spawns.getValue("player-start")
        return WorldUiState(
            loading = false,
            hud = HudUi(
                time = "06:52",
                afterMidnight = false,
                date = "Dry 14 · Sun",
                weather = WeatherIcon.Clear,
                cash = "₱2,480",
                stamina = 76,
                maxStamina = 100,
            ),
            map = map,
            arrival = Arrival(map.id, spawn, serial = 1),
            inReach = InReach(Verb.Enter),
        )
    }

    private fun shot(name: String, leftHanded: Boolean) {
        val world = state()
        // Density 1: 2 screen px per art px, as the theme's default scale (x2).
        val png = ImageComposeScene(width = 360, height = 800, density = Density(1f)) {
            CuteTownTheme { WorldScreen(world, onAction = {}, leftHanded = leftHanded) }
        }.use { it.render().encodeToData(EncodedImageFormat.PNG)!!.bytes }
        val file = File(out, "$name.png")
        file.writeBytes(png)
        assertTrue(file.length() > 0)
    }

    @Test
    fun rendersTheHudBothWays() {
        shot("hud-right-handed", leftHanded = false)
        shot("hud-left-handed", leftHanded = true)
    }
}
