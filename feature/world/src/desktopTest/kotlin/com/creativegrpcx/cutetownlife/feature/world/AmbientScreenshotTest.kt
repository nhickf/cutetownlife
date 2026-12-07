package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTownTheme
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.render.CollisionGrid
import com.creativegrpcx.cutetownlife.core.render.MapView
import com.creativegrpcx.cutetownlife.core.render.PixelPoint
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import com.creativegrpcx.cutetownlife.core.render.cameraOrigin
import com.creativegrpcx.cutetownlife.core.sim.Weather
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image

/**
 * Renders the ambient life (CTL-879) to docs/screenshots/CTL-879: the village by day and night, the coop, the
 * tricycle on its road and a rainy day with the weather FX. The map's pack tiles stay placeholder boxes (the pack
 * art never leaves the private repo); the atlas is our own art v23 (in git), filtered to Life/, Pet/, FX/, the
 * tricycle and the pet bed, so the creatures, glows and FX draw for real.
 */
class AmbientScreenshotTest {
    private val docs = File(System.getProperty("screenshotsOut") ?: "../../docs/screenshots").parentFile
    private val out = File(docs, "screenshots/CTL-879").apply { mkdirs() }
    private val village = TiledMap.parse(
        "village-v1",
        File(docs, "design/maps/village-v1.tmj").readText(),
    ).withFestival(null)
    private val grid = CollisionGrid.of(village)
    private val atlas = ourArtAtlas()

    private fun render(name: String, width: Int, height: Int, times: List<Long>, body: @Composable () -> Unit) {
        val png = ImageComposeScene(width = width, height = height, density = Density(1f)) {
            CuteTownTheme { Box(Modifier.fillMaxSize()) { body() } }
        }.use { scene ->
            var image = scene.render(times.first())
            times.drop(1).forEach { image = scene.render(it) }
            image.encodeToData(EncodedImageFormat.PNG)!!.bytes
        }
        val file = File(out, "$name.png")
        file.writeBytes(png)
        assertTrue(file.length() > 0)
    }

    private fun life(clock: Clock, weather: Weather = Weather.CLEAR) =
        assertNotNull(ambientLife(village, grid, WORLD_SEED, DAY, clock, weather, null, false))

    private fun scene(
        name: String,
        width: Int,
        height: Int,
        focus: PixelPoint,
        life: AmbientLife,
        rain: Boolean = false,
        times: List<Long> = listOf(0L, HALF_SECOND),
    ) {
        val camera = cameraOrigin(focus, width / UNIT, height / UNIT, village.pixelWidth, village.pixelHeight)
        val fx = if (rain) weatherFx(village.id, rain = true, storm = null, DAY, inCave = false) else null
        val spots = fx?.let { fxSpots(village, grid, it.seed) }
        render(name, width, height, times) {
            MapView(village, atlas, focus, Modifier.fillMaxSize(), wet = rain, unitPx = UNIT)
            AmbientLayer(life, village, atlas, camera, UNIT, FAR)
            if (fx != null) WeatherFxLayer(fx, spots, village, atlas, camera, UNIT)
        }
    }

    private fun both(name: String, focus: PixelPoint, life: AmbientLife) {
        scene("$name-landscape", 915, 412, focus, life)
        scene("$name-portrait", 412, 915, focus, life)
    }

    @Test
    fun villageByDay() {
        val life = life(Clock(240))
        assertTrue(life.birds.isNotEmpty() && life.butterflies.isNotEmpty() && life.pets.isNotEmpty())
        assertTrue(!life.night && !life.tinted)
        // Focus on the first perch: the birds are spread over the whole village.
        val perch = village.rectOf(life.birds.first())
        both("village-day", PixelPoint(perch.x + perch.w / 2, perch.bottom), life)
    }

    @Test
    fun villageByNight() {
        val life = life(Clock(930))
        assertTrue(life.night && life.tinted)
        assertTrue(life.windows.isNotEmpty() && life.fireflies.isNotEmpty())
        assertTrue(life.pets.all { it.asleep })
        both("village-night", village.spawns.getValue("pilar"), life)
    }

    @Test
    fun farmByDay() {
        val life = life(Clock(240))
        assertTrue(life.chickens.isNotEmpty())
        // The butcher's coop on the farm (`use: coop`), not the Cooperative's door.
        val coop = village.interactables.first { it.kind == COOP_USE }.rect
        scene("farm-day-landscape", 915, 412, PixelPoint(coop.x + coop.w / 2, coop.y), life)
    }

    @Test
    fun tricycleOnItsRoad() {
        val life = life(Clock(240))
        val road = assertNotNull(life.tricycle)
        assertEquals(tricycleRoad(village, grid), road.row)
        val width = atlas.sprites.getValue("$TRICYCLE_SPRITE-0-back").frameWidth
        val bridgeX = 800
        // East pass (an even pass) when the tricycle's x is the bridge's: travelled = bridgeX + width px.
        val target = (bridgeX + width) * 1000L / TRICYCLE_SPEED
        val period = TRICYCLE_PERIOD_MS * 2L
        val nowMs = ((target - road.phaseMs) % period + period) % period
        val focus = PixelPoint(bridgeX, (road.row * village.tileHeight) + village.tileHeight / 2)
        scene("tricycle-landscape", 915, 412, focus, life, times = listOf(0L, nowMs * 1_000_000L))
    }

    @Test
    fun villageInTheRain() {
        val life = life(Clock(240), Weather.RAIN)
        assertTrue(life.birds.isEmpty() && life.butterflies.isEmpty())
        assertTrue(life.pets.isNotEmpty() && life.pets.all { it.asleep })
        scene("village-rain-day-landscape", 915, 412, village.spawns.getValue("pilar"), life, rain = true)
    }

    private fun ourArtAtlas(): Atlas {
        val dir = File(docs, "design/atlas")
        val image = Image.makeFromEncoded(File(dir, "our-art-v23.png").readBytes()).toComposeImageBitmap()
        val keep = listOf("Life/", "Pet/", "FX/", "vehicle-tricycle-")
        val sprites = Atlas.parse(File(dir, "our-art-v23.json").readText())
            .filterKeys { name -> keep.any(name::startsWith) || name == PET_BED }
        return Atlas(image = image, sprites = sprites)
    }

    private companion object {
        const val WORLD_SEED = 1
        const val DAY = 3
        const val UNIT = 2
        const val HALF_SECOND = 500_000_000L

        /** The player's feet, far outside the view: no bird flees. */
        val FAR = PixelPoint(-5_000, -5_000)
    }
}
