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
import kotlin.test.assertTrue
import org.jetbrains.skia.Bitmap

class CharacterTest {
    private val village = File(System.getProperty("mapsDir"), "village-v1.tmj").let {
        TiledMap.parse("village-v1", it.readText())
    }

    @Test
    fun a_look_draws_body_then_eyes_clothes_hair_and_accessories() {
        val look = CharacterLook(listOf("hair/wavy-0", "acc/beard-7", "clothes/pants-1", "body/5", "clothes/basic-5"))
        assertEquals(
            listOf("body/5", "clothes/pants-1", "clothes/basic-5", "hair/wavy-0", "acc/beard-7"),
            look.drawOrder,
        )
        assertEquals(
            listOf("char/body/5/hoe-left", "char/hair/wavy-0/hoe-left"),
            CharacterLook(listOf("hair/wavy-0", "body/5")).sprites(CharacterPose.Hoe, CharacterFacing.Left),
        )
    }

    @Test
    fun the_layers_share_one_foot_point_and_idle_holds_the_first_walk_frame() {
        val look = CharacterLook(listOf("body/5", "hair/wavy-0"))
        val feet = PixelPoint(100, 200)
        val idle = characterSprites(-1, "player", look, CharacterPose.Idle, CharacterFacing.Up, feet)
        assertEquals(listOf("char/body/5/walk-up", "char/hair/wavy-0/walk-up"), idle.map { it.sprite })
        assertTrue(idle.all { it.frame == 0 && it.footY == 200 + CELL_FOOT_PAD })
        val walking = characterSprites(-1, "player", look, CharacterPose.Walk, CharacterFacing.Up, feet)
        assertTrue(walking.all { it.frame == null })
        // The pack draws the hoe facing down 8 px higher: the sprite goes 8 px lower so the feet stay put.
        val hoe = characterSprites(-1, "player", look, CharacterPose.Hoe, CharacterFacing.Down, feet)
        assertEquals(200 + CELL_FOOT_PAD + 8, hoe.first().footY)
        // The depth sort keeps the layers together and in order, even against something at the same foot.
        val other = MapSprite(-9, "other", "x", PixelRect(94, 185, 12, 18))
        val sorted = depthOrder(listOf(other) + walking)
        assertEquals(listOf("x", "char/body/5/walk-up", "char/hair/wavy-0/walk-up"), sorted.map { it.sprite })
    }

    @Test
    fun the_atlas_reads_its_named_looks() {
        val json = """{ "version": 2, "sprites": {}, "looks": { "teddy": ["body/6", "hair/buzzcut-7"] } }"""
        assertEquals(mapOf("teddy" to listOf("body/6", "hair/buzzcut-7")), Atlas.parseLooks(json))
        assertEquals(emptyMap(), Atlas.parseLooks("""{ "version": 1, "sprites": {} }"""))
        val atlas = Atlas(null, emptyMap(), looks = Atlas.parseLooks(json))
        assertEquals(CharacterLook(listOf("body/6", "hair/buzzcut-7")), CharacterLook.named(atlas, "teddy"))
    }

    /** A one-layer atlas: walk frame f of direction d is a solid colour of its own. */
    private fun walkAtlas(): Atlas {
        val image = ImageBitmap(256, 128)
        val canvas = Canvas(image)
        val paint = Paint()
        for (d in 0 until 4) {
            for (f in 0 until 8) {
                paint.color = cellColor(d, f)
                canvas.drawRect(f * 32f, d * 32f, f * 32f + 32f, d * 32f + 32f, paint)
            }
        }
        val sprites = CharacterFacing.entries.associate { facing ->
            CharacterLook.spriteName("body/1", "walk", facing) to
                AtlasSprite(0, facing.ordinal * 32, 256, 32, frames = 8, frameMs = 100)
        }
        return Atlas(image, sprites)
    }

    private fun cellColor(direction: Int, frame: Int) = Color(10 + frame * 30, 20 + direction * 60, 200)

    /** The colour drawn just above [feet] with the player [pose]d facing [facing] at [frame]. */
    private fun drawn(atlas: Atlas, facing: CharacterFacing, frame: Int?, timeMs: Long = 0): Int {
        val feet = village.spawns.getValue("player-start")
        val size = 64
        val look = CharacterLook(listOf("body/1"))
        val actors = characterSprites(-1, "player", look, CharacterPose.Walk, facing, feet, frame = frame)
        val origin = cameraOrigin(feet, size, size, village.pixelWidth, village.pixelHeight)
        return ImageComposeScene(size, size, density = Density(1f)) {
            CuteTownTheme { MapView(village, atlas, feet, Modifier.fillMaxSize(), actors = actors, unitPx = 1) }
        }.use { scene ->
            scene.render(0)
            val image = scene.render(timeMs * 1_000_000)
            Bitmap.makeFromImage(image).getColor(feet.x - origin.x, feet.y - 8 - origin.y)
        }
    }

    @Test
    fun the_player_walks_with_the_walk_frames_in_four_directions() {
        val atlas = walkAtlas()
        for (facing in CharacterFacing.entries) {
            for (frame in 0 until 8) {
                assertEquals(cellColor(facing.ordinal, frame).toArgb(), drawn(atlas, facing, frame), "$facing $frame")
            }
        }
        // Unpinned, the walk plays on the map's clock: 100 ms a frame.
        assertEquals(cellColor(2, 3).toArgb(), drawn(atlas, CharacterFacing.Right, frame = null, timeMs = 350))
    }

    @Test
    fun without_the_layers_the_player_is_a_placeholder_box() {
        val color = drawn(Atlas.Placeholder, CharacterFacing.Down, frame = 0)
        assertEquals(placeholderColor("char/body/1/walk-down").toArgb(), color)
    }
}
