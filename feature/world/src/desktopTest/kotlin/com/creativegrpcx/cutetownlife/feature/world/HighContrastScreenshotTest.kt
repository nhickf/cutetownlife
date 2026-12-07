package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTownTheme
import com.creativegrpcx.cutetownlife.core.designsystem.DuskColors
import com.creativegrpcx.cutetownlife.core.designsystem.Primitives
import com.creativegrpcx.cutetownlife.core.designsystem.ThemeMode
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.render.CollisionGrid
import com.creativegrpcx.cutetownlife.core.render.MapView
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import com.creativegrpcx.cutetownlife.core.render.cameraOrigin
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import java.io.File
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image

/**
 * Renders the high-contrast HUD (CTL-818, D-207; Figma "HUD · high contrast (Dusk, rain)") to
 * docs/screenshots/CTL-818: the HUD in rain at dusk in the Dusk mode and in High contrast (the setting wins over the
 * time of day; the world keeps its own dusk tint), and the bag sheet in High contrast. No pack art: the map's tiles
 * are placeholder boxes; the rain comes from our own art sheet (in git).
 */
class HighContrastScreenshotTest {
    private val out = File(System.getProperty("screenshotsOut") ?: "build/screenshots", "CTL-818").apply { mkdirs() }
    private val docs = File(System.getProperty("screenshotsOut") ?: "../../docs/screenshots").parentFile

    private fun shot(name: String, mode: ThemeMode, width: Int, height: Int, content: @Composable () -> Unit) {
        val png = ImageComposeScene(width = width, height = height, density = Density(1f)) {
            CuteTownTheme(mode = mode) { content() }
        }.use { it.render(TIME_NS).encodeToData(EncodedImageFormat.PNG)!!.bytes }
        val file = File(out, "$name.png")
        file.writeBytes(png)
        assertTrue(file.length() > 0)
    }

    private val hud = HudUi(
        time = "18:40",
        afterMidnight = false,
        date = "Rainy 9 · Tue",
        weather = WeatherIcon.Rain,
        cash = "₱1,250",
        stamina = 32,
        maxStamina = 100,
        wet = true,
    )

    /** The village in the rain at dusk, the HUD over it: Dusk, or High contrast when [highContrast] is on. */
    private fun rainAtDusk(name: String, highContrast: Boolean) {
        val village = TiledMap.parse(
            "village-v1",
            File(docs, "design/maps/village-v1.tmj").readText(),
        ).withFestival(null)
        val atlas = ourArtAtlas()
        val fx = assertNotNull(weatherFx(village.id, rain = true, storm = null, day = 9, inCave = false))
        val spots = fxSpots(village, CollisionGrid.of(village), fx.seed)
        val state = GameState.newSolo(seed = 1, role = Role.FARMER)
        val player = state.players.first { it.human }
        val width = 915
        val height = 412
        val unit = 2
        val focus = village.spawns.getValue("player-start")
        val camera = cameraOrigin(focus, width / unit, height / unit, village.pixelWidth, village.pixelHeight)
        val mode = ThemeMode.of(timeOfDay = ThemeMode.Dusk, highContrast = highContrast)
        shot(name, mode, width, height) {
            Box(Modifier.fillMaxSize()) {
                MapView(village, atlas, focus, Modifier.fillMaxSize(), wet = true, unitPx = unit)
                WeatherFxLayer(fx, spots, village, atlas, camera, unit)
                // The world's own dusk tint: the same in both modes.
                Box(Modifier.fillMaxSize().background(DuskColors.overlayWorldTint))
                Box(Modifier.align(Alignment.TopStart).padding(8.dp)) { HudClock(hud) }
                Box(Modifier.align(Alignment.TopEnd).padding(8.dp)) { HudStatus(hud, {}) }
                Box(Modifier.align(Alignment.BottomCenter).padding(8.dp)) {
                    Hotbar(hotbarOf(state, player), held = 0, keyHints = false, onHold = {}, onBag = {})
                }
            }
        }
    }

    @Test
    fun rendersTheHudInRainAtDusk() = rainAtDusk("hud-rain-dusk", highContrast = false)

    @Test
    fun rendersTheHudInRainAtDuskHighContrast() = rainAtDusk("hud-rain-dusk-high-contrast", highContrast = true)

    @Test
    fun rendersTheBagHighContrast() {
        val start = GameState.newSolo(seed = 1, role = Role.FARMER)
        val human = start.players.first { it.human }.let {
            it.copy(
                inventory = it.inventory
                    .add("fried_egg_rice", 2, start.date)
                    .add("vegetable_stew", 1, start.date)
                    .add("fruit_shake", 1, start.date),
            )
        }
        val state = start.copy(players = start.players.map { if (it.id == human.id) human else it })
        shot("bag-high-contrast", ThemeMode.HighContrast, width = 412, height = 915) {
            Box(Modifier.fillMaxSize().background(Primitives.Leaf500), contentAlignment = Alignment.BottomCenter) {
                BagSheetView(state.bagSheet(human, null), null) {}
            }
        }
    }

    /** Our own art (in git) as the atlas: the rain draws for real, everything else stays a placeholder. */
    private fun ourArtAtlas(): Atlas {
        val dir = File(docs, "design/atlas")
        val json = File(dir, "our-art-v20.json").readText()
        val image = Image.makeFromEncoded(File(dir, "our-art-v20.png").readBytes()).toComposeImageBitmap()
        val fx = Atlas.parse(json).filterKeys { it.startsWith("FX/") }
        return Atlas(image = image, sprites = fx)
    }

    private companion object {
        /** Half a second in: the rain has moved off its first row. */
        const val TIME_NS = 500_000_000L
    }
}
