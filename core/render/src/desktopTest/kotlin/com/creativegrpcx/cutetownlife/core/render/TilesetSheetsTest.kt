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
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlinx.coroutines.test.runTest
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat

/**
 * CTL-910: a map may use any pack sheet. The studio saves a new sheet as an embedded tileset with
 * `image: packs/<pack>/<path>`; the atlas's `sheets` names the copy beside it, and the renderer draws each tileset's
 * tiles from its own sheet, on any number of tile layers. Placeholder pixels drawn by the test, no pack art.
 */
class TilesetSheetsTest {
    private val out = File(System.getProperty("screenshotOut") ?: "build/screenshots").apply { mkdirs() }

    private val atlasJson = """
        {
          "version": 5,
          "sprites": {},
          "sheets": {
            "packs/farm/tiles/tiles.png": { "file": "farm-terrain.png", "wet": "farm-terrain-wet.png" },
            "packs/nature/tiles/grass.png": { "file": "sheet-nature-tiles-grass.png" },
            "packs/town/full/fences and walls.png": { "file": "sheet-town-full-fences_and_walls.png" },
            "packs/town/interior/interior.png": { "file": "interior.png" }
          }
        }
    """.trimIndent()

    /** Two tile layers over three tilesets: the farm terrain, grass and fences (a fence on the second layer). */
    private val map = TiledMap.parse(
        "studio",
        """
        {"width": 3, "height": 1, "tilewidth": 16, "tileheight": 16,
         "tilesets": [
          {"firstgid": 1, "name": "farm-terrain", "image": "packs/farm/tiles/tiles.png",
           "columns": 2, "tilecount": 2, "tilewidth": 16, "tileheight": 16},
          {"firstgid": 3, "name": "nature/tiles/grass", "image": "packs/nature/tiles/grass.png",
           "columns": 2, "tilecount": 2, "tilewidth": 16, "tileheight": 16},
          {"firstgid": 5, "name": "town/full/fences and walls", "image": "packs/town/full/fences and walls.png",
           "columns": 2, "tilecount": 2, "tilewidth": 16, "tileheight": 16}
         ],
         "layers": [
          {"type": "tilelayer", "name": "ground", "width": 3, "height": 1, "data": [1, 4, 3]},
          {"type": "tilelayer", "name": "decor", "width": 3, "height": 1, "data": [0, 0, 6]}
         ]}
        """.trimIndent(),
    )

    private val farm = Color(200, 120, 80)
    private val grassLeft = Color(40, 160, 60)
    private val grassRight = Color(90, 200, 90)
    private val fence = Color(110, 70, 30)

    /** A 32 x 16 sheet: tile 0 in [left], tile 1 in [right] (transparent when null). */
    private fun sheet(left: Color, right: Color?): ImageBitmap {
        val image = ImageBitmap(32, 16)
        val canvas = Canvas(image)
        val paint = Paint()
        paint.color = left
        canvas.drawRect(0f, 0f, 16f, 16f, paint)
        if (right != null) {
            paint.color = right
            canvas.drawRect(16f, 0f, 32f, 16f, paint)
        }
        return image
    }

    private val images = mapOf(
        "farm-terrain" to sheet(farm, farm),
        "sheet-nature-tiles-grass" to sheet(grassLeft, grassRight),
        // The fence's tile 1: its top half only, so the grass under it shows below.
        "sheet-town-full-fences_and_walls" to ImageBitmap(32, 16).also { image ->
            Canvas(image).drawRect(16f, 0f, 32f, 8f, Paint().apply { color = fence })
        },
    )

    private suspend fun atlas(): Atlas = Atlas.load(
        read = { path ->
            if (path == Atlas.JSON) atlasJson.encodeToByteArray() else path.substringAfterLast('/').encodeToByteArray()
        },
        decode = { bytes -> images[bytes.decodeToString().removeSuffix(".png")] ?: ImageBitmap(1, 1) },
    )

    @Test
    fun the_atlas_loads_every_sheet_its_json_names() = runTest {
        val atlas = atlas()
        assertEquals(
            setOf(
                "farm-terrain",
                "farm-terrain-wet",
                "interior",
                "sheet-nature-tiles-grass",
                "sheet-town-full-fences_and_walls",
            ),
            atlas.sheets.keys,
        )
        val grass = map.tilesets[1]
        assertSame(images["sheet-nature-tiles-grass"], atlas.sheet(grass, wet = false))
        // A pack sheet has no wet version: rain draws it dry.
        assertSame(images["sheet-nature-tiles-grass"], atlas.sheet(grass, wet = true))
        assertSame(atlas.sheets["farm-terrain-wet"], atlas.sheet(map.tilesets[0], wet = true))
        assertNull(atlas.sheet(Tileset(1, "x", 1, 1, 16, 16, image = "packs/none/x.png"), wet = false))
    }

    @Test
    fun an_atlas_from_before_ctl_910_finds_sheets_by_tileset_name() = runTest {
        val old = Atlas.load(
            read = { path ->
                if (path == Atlas.JSON) """{"version": 4, "sprites": {}}""".encodeToByteArray() else ByteArray(0)
            },
            decode = { ImageBitmap(1, 1) },
        )
        val terrain = map.tilesets[0]
        assertSame(old.sheets["farm-terrain"], old.sheet(terrain, wet = false))
        assertNull(old.sheet(map.tilesets[1], wet = false))
    }

    @Test
    fun the_renderer_draws_each_tileset_from_its_own_sheet() = runTest {
        val atlas = atlas()
        val (png, colours) = ImageComposeScene(48, 16, density = Density(1f)) {
            CuteTownTheme { MapView(map, atlas, PixelPoint(24, 8), Modifier.fillMaxSize(), unitPx = 1) }
        }.use { scene ->
            repeat(2) { scene.render(0) }
            val image = scene.render(0)
            val bitmap = Bitmap.makeFromImage(image)
            image.encodeToData(EncodedImageFormat.PNG)!!.bytes to
                listOf(PixelPoint(8, 8), PixelPoint(24, 8), PixelPoint(40, 4), PixelPoint(40, 12))
                    .map { bitmap.getColor(it.x, it.y) }
        }
        File(out, "ctl-910-tileset-sheets.png").writeBytes(png)
        assertEquals(
            listOf(farm, grassRight, fence, grassLeft).map { it.toArgb() },
            colours,
        )
    }
}
