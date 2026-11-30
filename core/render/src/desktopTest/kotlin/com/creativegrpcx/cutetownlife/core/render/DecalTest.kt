package com.creativegrpcx.cutetownlife.core.render

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTownTheme
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import org.jetbrains.skia.Bitmap

/** Ground decals (CTL-706): drawn with the ground, so an actor standing on one is always on top. */
class DecalTest {
    private val village = File(System.getProperty("mapsDir"), "village-v1.tmj").let {
        TiledMap.parse("village-v1", it.readText())
    }
    private val soil = Color(120, 80, 40)
    private val person = Color(30, 60, 200)

    /** Soil fills a 16 px tile; the person is 8 x 12 beside it. */
    private fun atlas(): Atlas {
        val image = ImageBitmap(32, 16)
        val canvas = Canvas(image)
        val paint = Paint()
        paint.color = soil
        canvas.drawRect(0f, 0f, 16f, 16f, paint)
        paint.color = person
        canvas.drawRect(16f, 0f, 32f, 16f, paint)
        return Atlas(image, mapOf("soil/tilled" to AtlasSprite(0, 0, 16, 16), "person" to AtlasSprite(16, 0, 8, 12)))
    }

    /** The colours at [points] (map px) with [decals] and [actors] drawn round the player's start. */
    private fun colours(decals: List<MapSprite>, actors: List<MapSprite>, points: List<PixelPoint>): List<Int> {
        val feet = village.spawns.getValue("player-start")
        val size = 64
        val origin = cameraOrigin(feet, size, size, village.pixelWidth, village.pixelHeight)
        return ImageComposeScene(size, size, density = Density(1f)) {
            CuteTownTheme {
                MapView(
                    village,
                    atlas(),
                    feet,
                    Modifier.fillMaxSize(),
                    actors = actors,
                    unitPx = 1,
                    decals = decals,
                )
            }
        }.use { scene ->
            repeat(2) { scene.render(0) }
            val bitmap = Bitmap.makeFromImage(scene.render(0))
            points.map { bitmap.getColor(it.x - origin.x, it.y - origin.y) }
        }
    }

    @Test
    fun a_decal_draws_under_an_actor_standing_on_its_tile() {
        val tile = village.rectOf(village.tileAt(village.spawns.getValue("player-start")))
        val decal = MapSprite(-400, "soil", "soil/tilled", tile)
        // Feet in the tile's middle: above the tile's bottom edge, where a depth-sorted decal would sort later.
        val standing = MapSprite(-1, "player", "person", PixelRect(tile.x + 4, tile.y - 4, 8, 12))
        val onPerson = PixelPoint(tile.x + 6, tile.y + 4)
        val onSoil = PixelPoint(tile.x + 1, tile.y + 14)

        assertEquals(
            listOf(person.toArgb(), soil.toArgb()),
            colours(listOf(decal), listOf(standing), listOf(onPerson, onSoil)),
        )
        // The same soil in the depth sort would cover the player's feet: the test tells the two apart.
        assertEquals(soil.toArgb(), colours(emptyList(), listOf(standing, decal), listOf(onPerson)).single())
    }
}
