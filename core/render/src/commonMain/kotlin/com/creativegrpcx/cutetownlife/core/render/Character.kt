package com.creativegrpcx.cutetownlife.core.render

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize

/** The way a character faces: the Cozy People sheets' four rows (down, up, right, left). */
enum class CharacterFacing(val key: String) {
    Down("down"),
    Up("up"),
    Right("right"),
    Left("left"),
}

/**
 * What a character is doing: the pack animation it plays (`characters-v1.json`). The pack has no idle, so [Idle]
 * holds the walk's first frame. [liftDown] and [liftSide] are how far up the pack draws the character in that
 * animation's frames (`info.txt`: water 5 px; hoe 8 px facing down, 1 px sideways), so the feet stay put.
 */
enum class CharacterPose(val animation: String, val liftDown: Int = 0, val liftSide: Int = 0, val liftUp: Int = 0) {
    Idle("walk"),
    Walk("walk"),
    PickUp("pickup"),
    Water("water", liftDown = 5, liftSide = 5, liftUp = 5),
    Hoe("hoe", liftDown = 8, liftSide = 1),
    ;

    /** The pack's lift for [facing]: how many px higher the character stands in these frames than in the walk. */
    fun lift(facing: CharacterFacing): Int = when (facing) {
        CharacterFacing.Down -> liftDown
        CharacterFacing.Up -> liftUp
        CharacterFacing.Left, CharacterFacing.Right -> liftSide
    }
}

/**
 * A character's look (CTL-601): Cozy People layer ids (`body/5`, `eyes/4`, `clothes/pants-1`, `hair/wavy-0`,
 * `acc/beard-7`), the same ids a save keeps as its portrait layers (CTL-502); [of] makes one from the creator's
 * style and colour choices (CTL-610). [drawOrder] puts them body → eyes → clothes → hair → accessories, keeping the
 * given order within a kind (clothes bottom first, then shoes). Draw it through [Atlas.prepare].
 */
data class CharacterLook(val layers: List<String>) {
    val drawOrder: List<String>
        get() = layers.sortedBy { layer ->
            KIND_ORDER.indexOf(layer.substringBefore('/')).let {
                if (it <
                    0
                ) {
                    99
                } else {
                    it
                }
            }
        }

    /** The atlas sprite names for [pose] facing [facing], back layer first. */
    fun sprites(pose: CharacterPose, facing: CharacterFacing): List<String> =
        drawOrder.map { spriteName(it, pose.animation, facing) }

    companion object {
        private val KIND_ORDER = listOf("body", "eyes", "clothes", "hair", "acc")

        /** A layer's sprite: `char/<layer>/<animation>-<direction>`, as tools/atlas cuts it. */
        fun spriteName(layer: String, animation: String, facing: CharacterFacing): String =
            "char/$layer/$animation-${facing.key}"

        /** The named look from the atlas (`atlas.json` "looks": the shopkeepers, Pilar, the default player), if any. */
        fun named(atlas: Atlas, name: String): CharacterLook? = atlas.looks[name]?.let(::CharacterLook)

        /**
         * A look from the creator's choices (CTL-610): a style and a colour per option group ([LookOption], indices
         * into [creator], the atlas's [Atlas.creator]), plus any [extra] layer ids (accessories). A choice out of
         * range is left out.
         */
        fun of(creator: List<CreatorFamily>, choices: List<LookOption>, extra: List<String> = emptyList()) =
            CharacterLook(
                choices.mapNotNull { choice ->
                    creator.firstOrNull { it.id == choice.family }?.layers?.getOrNull(choice.style)
                        ?.getOrNull(choice.colour)
                } + extra,
            )
    }
}

/** One creator choice (CTL-610): in the option group [family] (`skin`, `hair`, ...), [style] in [colour]. */
data class LookOption(val family: String, val style: Int, val colour: Int)

/**
 * A character standing with its feet at [feet] (map px) as map sprites, one a layer, back layer first, ready for
 * [MapView]'s actors (they share one foot point, so the depth sort keeps them together and in order). [look] is
 * prepared once ([Atlas.prepare]): recoloured creator layers draw from its image, plain ones from the atlas. [frame]
 * pins a frame (Compose state: [CharacterPose.Idle] pins 0); null plays the animation on the map's clock. Without
 * the layers in the atlas each draws as a placeholder box of [boxW] x [boxH], so the top layer's box shows.
 */
fun characterSprites(
    id: Int,
    name: String,
    look: PreparedLook,
    pose: CharacterPose,
    facing: CharacterFacing,
    feet: PixelPoint,
    frame: Int? = if (pose == CharacterPose.Idle) 0 else null,
    boxW: Int = BOX_W,
    boxH: Int = BOX_H,
): List<MapSprite> {
    // The sprite is drawn bottom-centred on the rectangle: the cell's empty rows under the feet, and the pack's
    // lift for this pose, go below the feet.
    val below = CELL_FOOT_PAD + pose.lift(facing)
    val rect = PixelRect(feet.x - boxW / 2, feet.y + below - boxH, boxW, boxH)
    return look.look.sprites(pose, facing).map { sprite ->
        val own = look.recoloured(sprite)
        MapSprite(id, name, sprite, rect, frame = frame, image = own?.let { look.image }, source = own)
    }
}

/**
 * A character's portrait (D-701, D-1601): the front idle frame cropped to head and shoulders, layer on layer, or a
 * placeholder box when the atlas lacks the layers. The saves' portrait layer ids (CTL-502) draw through this, once
 * prepared ([Atlas.prepare]).
 */
@Composable
fun CharacterPortrait(atlas: Atlas, look: PreparedLook, modifier: Modifier = Modifier) {
    val layers = look.look.sprites(CharacterPose.Idle, CharacterFacing.Down).mapNotNull { name ->
        val own = look.recoloured(name)
        if (own != null) look.image!! to own else atlas.image?.let { image -> atlas.sprites[name]?.let { image to it } }
    }
    if (layers.isEmpty()) {
        Box(modifier.background(placeholderColor(look.look.layers.lastOrNull().orEmpty())))
        return
    }
    Canvas(modifier) {
        for ((image, s) in layers) {
            drawImage(
                image = image,
                srcOffset = IntOffset(s.x + PORTRAIT_X, s.y + PORTRAIT_Y),
                srcSize = IntSize(PORTRAIT_SIZE, PORTRAIT_SIZE),
                dstSize = IntSize(size.width.toInt(), size.height.toInt()),
                filterQuality = FilterQuality.None,
            )
        }
    }
}

/**
 * A whole character standing (CTL-896's heart scenes): the idle frame facing [facing], uncropped (the 32 px cell),
 * layer on layer, or a placeholder box when the atlas lacks the layers. Prepared once ([Atlas.prepare]).
 */
@Composable
fun CharacterFigure(
    atlas: Atlas,
    look: PreparedLook,
    modifier: Modifier = Modifier,
    facing: CharacterFacing = CharacterFacing.Down,
) {
    val layers = look.look.sprites(CharacterPose.Idle, facing).mapNotNull { name ->
        val own = look.recoloured(name)
        if (own != null) look.image!! to own else atlas.image?.let { image -> atlas.sprites[name]?.let { image to it } }
    }
    if (layers.isEmpty()) {
        Box(modifier.background(placeholderColor(look.look.layers.lastOrNull().orEmpty())))
        return
    }
    Canvas(modifier) {
        for ((image, s) in layers) {
            drawImage(
                image = image,
                srcOffset = IntOffset(s.x, s.y),
                srcSize = IntSize(FIGURE_CELL, FIGURE_CELL),
                dstSize = IntSize(size.width.toInt(), size.height.toInt()),
                filterQuality = FilterQuality.None,
            )
        }
    }
}

/** A Cozy People cell's side, art px: a whole idle frame. */
const val FIGURE_CELL = 32

/** Empty rows under the feet in a 32 px Cozy People cell (a look number, measured by eye on the walk frames). */
const val CELL_FOOT_PAD = 3

/** The placeholder box a character draws as without its layers (sprint 5's player box). */
const val BOX_W = 12
const val BOX_H = 18

/** The head-and-shoulders crop of the 32 px front frame (D-1601's portraits: adults offset −16, −14 at 2x). */
private const val PORTRAIT_X = 4
private const val PORTRAIT_Y = 4
private const val PORTRAIT_SIZE = 24
