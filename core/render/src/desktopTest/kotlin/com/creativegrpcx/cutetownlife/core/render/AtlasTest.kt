package com.creativegrpcx.cutetownlife.core.render

import androidx.compose.ui.graphics.ImageBitmap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class AtlasTest {
    private val json = """
        {
          "version": 1,
          "sprites": {
            "FX/Splash": { "x": 0, "y": 88, "w": 32, "h": 8, "frames": 4, "frameMs": 80 },
            "FX/Rain light": { "x": 40, "y": 0, "w": 64, "h": 64, "tileable": true },
            "house/player": { "x": 105, "y": 0, "w": 63, "h": 73 }
          }
        }
    """.trimIndent()

    @Test
    fun parses_atlas_json() {
        val sprites = Atlas.parse(json)
        assertEquals(AtlasSprite(0, 88, 32, 8, frames = 4, frameMs = 80), sprites["FX/Splash"])
        assertEquals(8, sprites.getValue("FX/Splash").frameWidth)
        assertTrue(sprites.getValue("FX/Rain light").tileable)
        assertEquals(AtlasSprite(105, 0, 63, 73), sprites["house/player"])
    }

    @Test
    fun no_fetched_atlas_falls_back_to_placeholders() = runTest {
        val atlas = Atlas.load(read = { throw IllegalStateException("missing resource $it") })
        assertSame(Atlas.Placeholder, atlas)
        assertTrue(atlas.isPlaceholder)
        // A broken atlas.json is no better than none.
        assertSame(Atlas.Placeholder, Atlas.load(read = { "{".encodeToByteArray() }))
    }

    @Test
    fun a_fetched_atlas_loads_its_sprites() = runTest {
        val image = ImageBitmap(1, 1)
        val atlas = Atlas.load(read = { json.encodeToByteArray() }, decode = { image })
        assertSame(image, atlas.image)
        assertEquals(3, atlas.sprites.size)
        assertEquals(Atlas.SHEETS.toSet(), atlas.sheets.keys)
    }

    @Test
    fun tilesets_find_their_sheets_and_the_wet_terrain() = runTest {
        val dry = ImageBitmap(1, 1)
        val wet = ImageBitmap(2, 2)
        val interior = ImageBitmap(3, 3)
        val images = mapOf("farm-terrain" to dry, "farm-terrain-wet" to wet, "interior" to interior)
        val atlas = Atlas.load(
            read = { path ->
                if (path == Atlas.JSON) json.encodeToByteArray() else path.substringAfterLast('/').encodeToByteArray()
            },
            decode = { bytes -> images[bytes.decodeToString().removeSuffix(".png")] ?: dry },
        )
        assertSame(dry, atlas.sheet("farm-terrain", wet = false))
        assertSame(wet, atlas.sheet("farm-terrain", wet = true))
        // Interiors have no wet sheet: rain changes nothing indoors.
        assertSame(interior, atlas.sheet("town-interior", wet = true))
        assertNull(atlas.sheet("unknown", wet = false))
    }

    @Test
    fun a_missing_sheet_leaves_only_that_sheet_out() = runTest {
        val image = ImageBitmap(1, 1)
        val atlas = Atlas.load(
            read = { path -> if (path.endsWith("-wet.png")) error("not fetched") else json.encodeToByteArray() },
            decode = { image },
        )
        assertFalse(atlas.isPlaceholder)
        assertEquals(setOf("farm-terrain", "interior"), atlas.sheets.keys)
        assertSame(image, atlas.sheet("farm-terrain", wet = true))
    }

    @Test
    fun placeholder_colours_are_steady_per_name() {
        assertEquals(placeholderColor("Icon/Coin"), placeholderColor("Icon/Coin"))
        assertNotEquals(placeholderColor("Icon/Coin"), placeholderColor("house/player"))
    }
}
