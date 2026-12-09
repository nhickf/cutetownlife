package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.FurnitureKind
import com.creativegrpcx.cutetownlife.core.render.PixelRect
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import com.creativegrpcx.cutetownlife.core.sim.Furnishings
import com.creativegrpcx.cutetownlife.core.sim.Placement
import com.creativegrpcx.cutetownlife.core.sim.RoomGrid
import com.creativegrpcx.cutetownlife.core.sim.Tile as RoomTile
import com.creativegrpcx.cutetownlife.core.sim.placementRefusal
import com.creativegrpcx.cutetownlife.core.ui.photoRefusalLine
import kotlin.math.abs

/**
 * Decorate mode (CTL-856, D-805): your house's room ([map], drawn without the piece in hand), its [floor] tiles (the
 * faint grid), the furniture box ([box]: every piece not placed, with its count) and the piece in hand ([held]).
 */
data class DecorateUi(
    val map: TiledMap,
    val floor: Set<Tile>,
    val box: List<BoxPiece>,
    val held: HeldPiece? = null,
    /** CTL-955: the frames hung on the wall (less the one in hand), their photos drawn inside by the view. */
    val frames: List<HomeFrameUi> = emptyList(),
    /** CTL-955: the arrived frames in the box, each its own entry with its photo (not in [box]'s kind counts). */
    val frameBox: List<BoxFrame> = emptyList(),
    /** CTL-955: the back wall's tiles, drawn as the green spots while a frame is in hand. */
    val wall: Set<Tile> = emptySet(),
)

/** A kind of furniture waiting in the box: [count] of them. */
data class BoxPiece(val kind: FurnitureKind, val name: String, val sprite: String, val count: Int)

/**
 * The piece in hand: [kind] with its footprint's top-left at [tile], mirrored when [flipped]. [fromBox] when it came
 * out of the box (else it was picked up from where it stood). [refusal] is the engine's reason it can't stand here
 * (red; null is green), [storeBlocked] why Store is Disabled ("You need your bed", "Your things live here").
 */
data class HeldPiece(
    val kind: FurnitureKind,
    val name: String,
    val tile: Tile,
    val flipped: Boolean,
    val fromBox: Boolean,
    val refusal: String?,
    val storeBlocked: String?,
    /** CTL-955: the frame in hand ([FramedPhoto.frameId]) and its photo; null for furniture. */
    val frameId: String? = null,
    val photoId: String? = null,
) {
    /** Green: the engine's [placementRefusal] lets it stand here; Place is enabled. */
    val fits: Boolean get() = refusal == null

    /** The tiles it would cover, [FurnitureKind.width] × [FurnitureKind.depth] from [tile]. */
    val footprint: List<Tile>
        get() = (tile.y until tile.y + kind.depth).flatMap { y ->
            (tile.x until tile.x + kind.width).map { Tile(it, y) }
        }

    /** Its footprint in map pixels on [map]'s grid (the sprite's feet stand on its bottom centre). */
    fun rect(map: TiledMap): PixelRect = PixelRect(
        tile.x * map.tileWidth,
        tile.y * map.tileHeight,
        kind.width * map.tileWidth,
        kind.depth * map.tileHeight,
    )
}

/** What the view model keeps of a piece in hand: [kind], where it came from ([from]: a placed index, or the box). */
internal data class Held(
    val kind: FurnitureKind,
    val from: Int?,
    val tile: Tile,
    val flipped: Boolean,
    /** CTL-955: a photo frame in hand (its id); [from] is null then and [kind] is the frame's wall kind. */
    val frameId: String? = null,
) {
    /** The placement it would make. */
    val placement: Placement get() = Placement(kind, tile.x, tile.y, flipped)
}

/** The Store button's line when [index] can't go back in the box (D-805): the bed, the house's last chest. */
internal fun Furnishings.storeBlocked(index: Int?): String? {
    val piece = index?.let { placed.getOrNull(it) } ?: return null
    return when {
        piece.kind == FurnitureKind.BED -> STORE_BED
        piece.kind == FurnitureKind.CHEST && placed.count { it.kind == FurnitureKind.CHEST } == 1 -> STORE_CHEST
        else -> null
    }
}

/**
 * The Decorate view (CTL-856) of [furniture] with [held] in hand: [base] (your house's map as built, before any
 * placements) drawn with every placed piece but the one in hand, the floor, the box less a piece taken from it, and
 * the held piece's green or red from the engine's [placementRefusal].
 */
internal fun decorateUi(base: TiledMap, furniture: Furnishings, held: Held?): DecorateUi {
    val room = furniture.room
    val standing = furniture.placed.filterIndexed { i, _ -> held?.from == null || i != held.from }
    val box = FurnitureKind.entries.mapNotNull { kind ->
        val count = (furniture.box[kind] ?: 0) - if (held?.from == null && held?.kind == kind) 1 else 0
        if (count > 0) BoxPiece(kind, kind.label, kind.sprite, count) else null
    }
    // CTL-955: frames. The one in hand isn't on the wall or in the box while it is held.
    val inHand = held?.frameId
    val hungShown = furniture.hungFrames().filter { it.frameId != inHand }
    val frameInHand = inHand?.let { id -> furniture.framed.firstOrNull { it.frameId == id } }
    return DecorateUi(
        map = base.withFurniture(
            standing,
            hung = furniture.framed.filter { it.frameId != inHand }.mapNotNull { it.placement },
        ),
        floor = room.floor.map { Tile(it.x, it.y) }.toSet(),
        box = box,
        held = held?.let {
            HeldPiece(
                kind = it.kind,
                name = it.kind.label,
                tile = it.tile,
                flipped = it.flipped,
                fromBox = it.from == null && frameInHand?.placement == null,
                refusal = if (frameInHand != null) {
                    furniture.frameRefusal(frameInHand.frameId, it.kind, it.tile)?.let { r ->
                        photoRefusalLine(r) ?: r.message()
                    }
                } else {
                    placementRefusal(room, furniture.placed, it.placement, moving = it.from)?.message()
                },
                storeBlocked = furniture.storeBlocked(it.from),
                frameId = frameInHand?.frameId,
                photoId = frameInHand?.photoId,
            )
        },
        frames = hungShown,
        frameBox = furniture.boxedFrames().filter { it.frameId != inHand },
        wall = room.wall.map { Tile(it.x, it.y) }.toSet(),
    )
}

/**
 * Where a piece of [kind] taken out of the box first shows: the free spot nearest the room's middle where the rules
 * let it stand, else the middle itself (red).
 */
internal fun RoomGrid.startTile(placed: List<Placement>, kind: FurnitureKind): Tile {
    val cx = width / 2 - kind.width / 2
    val cy = (height + 1) / 2 - kind.depth
    val nearest = floor.sortedWith(compareBy({ abs(it.x - cx) + abs(it.y - cy) }, { it.y }, { it.x }))
        .firstOrNull { placementRefusal(this, placed, Placement(kind, it.x, it.y)) == null }
    return nearest?.let { Tile(it.x, it.y) } ?: Tile(cx, cy)
}

/**
 * The top-left tile of [kind]'s footprint when the finger (or the mouse) is on [pointer]: the pointer on its bottom
 * row, in the middle (left of it on an even width), so the piece sits under the finger.
 */
internal fun anchored(kind: FurnitureKind, pointer: Tile): Tile =
    Tile(pointer.x - (kind.width - 1) / 2, pointer.y - (kind.depth - 1))

/** The placed piece of [furniture] whose footprint covers [tile], or null. */
internal fun Furnishings.pieceAt(tile: Tile): Int? =
    placed.indexOfFirst { p -> p.footprint.any { it == RoomTile(tile.x, tile.y) } }.takeIf { it >= 0 }

/** The morning card's first line after the house grew and some pieces went back in the box (D-805). */
internal const val FURNITURE_BOXED_LINE = "Some furniture went back in the box."

/** The morning after a house grew: [boxed] puts [FURNITURE_BOXED_LINE] first, the lines at most [MORNING_LINES]. */
internal fun MorningCard.withFurnitureBoxed(boxed: Boolean): MorningCard =
    if (boxed) copy(today = (listOf(FURNITURE_BOXED_LINE) + today).take(MORNING_LINES)) else this

/** Store's Disabled line for the bed. */
internal const val STORE_BED = "You need your bed"

/** Store's Disabled line for the house's last chest. */
internal const val STORE_CHEST = "Your things live here"
