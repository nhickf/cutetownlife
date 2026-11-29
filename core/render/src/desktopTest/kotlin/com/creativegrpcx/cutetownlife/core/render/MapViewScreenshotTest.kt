package com.creativegrpcx.cutetownlife.core.render

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTownTheme
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.EncodedImageFormat

/**
 * Renders the village to PNGs in core/render/build/screenshots: the whole map and the camera's view at the start,
 * dry and wet, with the placeholder atlas and, when it was fetched, the real one. The real-atlas images show
 * purchased art: they stay in build/, never in git. Also prints the software-rendered frame time of the whole
 * village (a CPU upper bound; the GPU numbers come from the running app).
 */
class MapViewScreenshotTest {
    private val out = File(System.getProperty("screenshotOut") ?: "build/screenshots").apply { mkdirs() }
    private val village = File(System.getProperty("mapsDir"), "village-v1.tmj").let {
        TiledMap.parse("village-v1", it.readText())
    }

    private fun fetchedAtlas(): Atlas? {
        val dir = File(System.getProperty("atlasDir") ?: return null)
        if (!File(dir, "atlas.png").isFile) return null
        val resources = dir.parentFile.parentFile
        return runBlocking { Atlas.load(read = { File(resources, it).readBytes() }) }
            .takeUnless { it.isPlaceholder }
    }

    private fun render(atlas: Atlas, width: Int, height: Int, unit: Int, wet: Boolean, name: String) {
        val png = ImageComposeScene(width, height, density = Density(1f)) {
            CuteTownTheme {
                val start = village.spawns.getValue("player-start")
                MapView(village, atlas, start, Modifier.fillMaxSize(), wet, unitPx = unit)
            }
        }.use { it.render().encodeToData(EncodedImageFormat.PNG)!!.bytes }
        File(out, "$name.png").writeBytes(png)
        assertTrue(File(out, "$name.png").length() > 0)
    }

    private fun shots(atlas: Atlas, kind: String) {
        render(atlas, village.pixelWidth, village.pixelHeight, 1, wet = false, "village-$kind")
        render(atlas, village.pixelWidth, village.pixelHeight, 1, wet = true, "village-$kind-wet")
        // A phone in landscape at 2 art px a unit: the camera on the player's start, clamped at the west edge.
        render(atlas, 800, 360, 2, wet = false, "village-$kind-camera")
    }

    @Test
    fun renders_the_village_with_placeholders() = shots(Atlas.Placeholder, "placeholder")

    @Test
    fun renders_the_village_with_the_fetched_atlas() {
        val atlas = fetchedAtlas() ?: return println("MapViewScreenshotTest: no fetched atlas, no real-atlas shots")
        shots(atlas, "atlas")
    }

    @Test
    fun frame_time_with_the_whole_village_on_screen() {
        val atlas = fetchedAtlas() ?: Atlas.Placeholder
        // The whole village at 2 screen px an art px (2048 x 1536): every sprite and tile in view.
        ImageComposeScene(village.pixelWidth * 2, village.pixelHeight * 2, density = Density(1f)) {
            CuteTownTheme { MapView(village, atlas, PixelPoint(512, 384), Modifier.fillMaxSize(), unitPx = 2) }
        }.use { scene ->
            repeat(30) { scene.render(it * 16_666_667L) }
            val frames = 300
            val start = System.nanoTime()
            repeat(frames) { scene.render((30 + it) * 16_666_667L) }
            val ms = (System.nanoTime() - start) / 1e6 / frames
            val kind = if (atlas.isPlaceholder) "placeholder" else "atlas"
            println("MapView frame time (software raster, 2048 x 1536, $kind): ${"%.2f".format(ms)} ms")
        }
    }
}
