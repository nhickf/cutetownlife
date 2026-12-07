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
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.decodeToImageBitmap
import org.jetbrains.skia.Bitmap

/**
 * Frames rendered at each time before a pixel is read (see `drawn`). 3 let a slow CI runner launch the map's clock
 * on the timed frame (PR #239: the unpinned walk drew frame 0); 10 gives a late launch room.
 */
private const val SETTLE_FRAMES = 10

/**
 * The test walk's whole cycle (8 frames of 100 ms). The clock settles at whole cycles before the timed frame, so
 * wherever the map's clock takes its start among them, timeMs past it draws the same frame (PR #258: CI's clock
 * started after the frames at 0 and the walk drew the wrong frame again).
 */
private const val WALK_CYCLE_MS = 800L

@OptIn(ExperimentalResourceApi::class)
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
        val look = Atlas.Placeholder.prepare(CharacterLook(listOf("body/5", "hair/wavy-0")))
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
    private fun drawn(
        atlas: Atlas,
        facing: CharacterFacing,
        frame: Int?,
        timeMs: Long = 0,
        look: PreparedLook = atlas.prepare(CharacterLook(listOf("body/1"))),
    ): Int {
        val feet = village.spawns.getValue("player-start")
        val size = 64
        val actors = characterSprites(-1, "player", look, CharacterPose.Walk, facing, feet, frame = frame)
        val origin = cameraOrigin(feet, size, size, village.pixelWidth, village.pixelHeight)
        return ImageComposeScene(size, size, density = Density(1f)) {
            CuteTownTheme { MapView(village, atlas, feet, Modifier.fillMaxSize(), actors = actors, unitPx = 1) }
        }.use { scene ->
            // Frames at whole walk cycles (0, 800, 1600 ms) launch the map's clock and give it its start, whichever
            // of them it lands on; frames at timeMs past the last then move it there and draw it. A frame at the
            // same time never moves the clock, so the repeats only let a late launch or a late redraw land, however
            // the scene schedules them (CI drew the timed frame before the clock had moved).
            for (cycle in 0L..2L) repeat(SETTLE_FRAMES) { scene.render(cycle * WALK_CYCLE_MS * 1_000_000) }
            val at = (2 * WALK_CYCLE_MS + timeMs) * 1_000_000
            repeat(SETTLE_FRAMES - 1) { scene.render(at) }
            val image = scene.render(at)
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

    /**
     * A creator atlas (CTL-610): the index sheet `hair/wavy` whose walk cell (direction d, frame f) is index d * 8 + f
     * everywhere, and the layers hair/wavy-0 and hair/wavy-3, each colouring index i its own way.
     */
    private fun creatorAtlas(): Atlas {
        val image = ImageBitmap(256, 128)
        val canvas = Canvas(image)
        val paint = Paint()
        for (d in 0 until 4) {
            for (f in 0 until 8) {
                paint.color = Color(indexToColourIndex(d * 8 + f))
                canvas.drawRect(f * 32f, d * 32f, f * 32f + 32f, d * 32f + 32f, paint)
            }
        }
        val sprites = CharacterFacing.entries.associate { facing ->
            CharacterLook.spriteName("hair/wavy", "walk", facing) to
                AtlasSprite(0, facing.ordinal * 32, 256, 32, frames = 8, frameMs = 100)
        }
        val layers = (0..3).associate { colour ->
            "hair/wavy-$colour" to AtlasLayer("hair/wavy", List(32) { creatorColour(colour, it) })
        }
        return Atlas(image, sprites, layers = layers)
    }

    /** An index sheet's pixel for index [i] (the builder's `0xFF000000 or (i + 1)`). */
    private fun indexToColourIndex(i: Int): Long = 0xFF000000L or (i + 1L)

    private fun creatorColour(colour: Int, index: Int) =
        Color(40 + colour * 50, 5 + index * 7, 90 + colour * 10).toArgb()

    @Test
    fun a_recoloured_look_draws_in_its_colours_in_every_direction_and_frame() {
        val atlas = creatorAtlas()
        val look = atlas.prepare(CharacterLook(listOf("hair/wavy-3")))
        for (facing in CharacterFacing.entries) {
            for (frame in 0 until 8) {
                assertEquals(
                    creatorColour(3, facing.ordinal * 8 + frame),
                    drawn(atlas, facing, frame, look = look),
                    "$facing $frame",
                )
            }
        }
        // Another colour of the same style draws in its own colours from the same index sheet.
        val other = atlas.prepare(CharacterLook(listOf("hair/wavy-0")))
        assertEquals(creatorColour(0, 2 * 8 + 5), drawn(atlas, CharacterFacing.Right, 5, look = other))
    }

    @Test
    fun a_look_is_recoloured_once_not_per_frame() {
        val atlas = creatorAtlas()
        var decodes = 0
        val look = atlas.prepare(CharacterLook(listOf("hair/wavy-3", "body/1"))) {
            decodes++
            it.decodeToImageBitmap()
        }
        assertEquals(1, decodes)
        // Many frames and poses later: still the one image, and drawing never decodes again.
        val feet = PixelPoint(50, 50)
        val images = (0 until 60).flatMap { t ->
            val facing = CharacterFacing.entries[t % 4]
            characterSprites(-1, "player", look, CharacterPose.Walk, facing, feet).mapNotNull { it.image }
        }.toSet()
        assertEquals(1, images.size)
        repeat(3) { drawn(atlas, CharacterFacing.Down, it, look = look) }
        assertEquals(1, decodes)
        // body/1 isn't a creator layer here: it draws from the atlas by name, with no image of its own.
        val sprites = characterSprites(-1, "player", look, CharacterPose.Walk, CharacterFacing.Down, feet)
        assertEquals(listOf(null, look.image), sprites.map { it.image })
        // A look with no creator layers, or a placeholder atlas, makes no image at all.
        atlas.prepare(CharacterLook(listOf("body/1"))) {
            decodes++
            it.decodeToImageBitmap()
        }
        Atlas.Placeholder.prepare(CharacterLook(listOf("hair/wavy-3"))) {
            decodes++
            it.decodeToImageBitmap()
        }
        assertEquals(1, decodes)
    }

    @Test
    fun the_atlas_reads_the_creators_layers_and_options_and_a_look_comes_from_choices() {
        val json = """
            { "version": 3, "sprites": {},
              "layers": { "hair/bob-1": { "sheet": "hair/bob", "palette": ["ff102030", "00000000"] } },
              "creator": {
                "skin": { "styles": ["body"], "colours": 2, "layers": [["body/1", "body/2"]] },
                "hair": { "styles": ["bob", "wavy"], "colours": 2, "colourNames": ["Black", "Blonde"],
                          "layers": [["hair/bob-0", "hair/bob-1"], ["hair/wavy-0", "hair/wavy-1"]] }
              } }
        """.trimIndent()
        assertEquals(
            mapOf("hair/bob-1" to AtlasLayer("hair/bob", listOf(0xFF102030.toInt(), 0))),
            Atlas.parseLayers(json),
        )
        val creator = Atlas.parseCreator(json)
        assertEquals(listOf("skin", "hair"), creator.map { it.id })
        assertEquals(listOf("Black", "Blonde"), creator[1].colourNames)
        assertEquals(emptyList(), creator[0].colourNames)
        val look = CharacterLook.of(
            creator,
            listOf(LookOption("skin", 0, 1), LookOption("hair", 1, 0), LookOption("hair", 5, 0)),
            extra = listOf("acc/beard-7"),
        )
        assertEquals(CharacterLook(listOf("body/2", "hair/wavy-0", "acc/beard-7")), look)
        assertEquals(emptyMap(), Atlas.parseLayers("""{ "version": 1, "sprites": {} }"""))
    }

    @Test
    fun the_stored_png_decodes_to_the_same_pixels() {
        val pixels = IntArray(300 * 250) { i -> if (i % 7 == 0) 0 else (0xFF shl 24) or (i * 2_654_435 and 0xFFFFFF) }
        val image = encodePng(300, 250, pixels).decodeToImageBitmap()
        val back = IntArray(pixels.size)
        image.readPixels(back)
        for (i in pixels.indices) assertEquals(pixels[i], back[i], "pixel $i")
    }

    @Test
    fun without_the_layers_the_player_is_a_placeholder_box() {
        val color = drawn(Atlas.Placeholder, CharacterFacing.Down, frame = 0)
        assertEquals(placeholderColor("char/body/1/walk-down").toArgb(), color)
    }
}
