package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.FurnitureKind
import com.creativegrpcx.cutetownlife.core.render.PixelRect
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.sim.FrameSize
import com.creativegrpcx.cutetownlife.core.sim.FramedPhoto
import com.creativegrpcx.cutetownlife.core.sim.Furnishings
import com.creativegrpcx.cutetownlife.core.sim.Placement
import com.creativegrpcx.cutetownlife.core.sim.Tile as RoomTile
import com.creativegrpcx.cutetownlife.core.sim.placementRefusal

/**
 * A framed photo hanging on the wall of your house (CTL-955, D-1204): frame [frameId] holding photo [photoId], its
 * [size], on wall tile ([tileX], [tileY]) (the footprint's left tile; the large frame covers the next one too).
 */
data class HomeFrameUi(val frameId: String, val photoId: String, val size: FrameSize, val tileX: Int, val tileY: Int) {
    /** The atlas sprite of the frame. */
    val sprite: String get() = size.kind.sprite
}

/** An arrived frame waiting in the furniture box: its own entry, with its photo ([photoId]) small. */
data class BoxFrame(val frameId: String, val photoId: String, val size: FrameSize, val name: String) {
    /** The atlas sprite of the frame. */
    val sprite: String get() = size.kind.sprite
}

/** The frames that hang on the wall, in the order they were made. */
internal fun Furnishings.hungFrames(): List<HomeFrameUi> = framed.mapNotNull { f ->
    f.placement?.let { HomeFrameUi(f.frameId, f.photoId, f.size, it.tileX, it.tileY) }
}

/** The arrived frames that are not hung: the box's frame entries. */
internal fun Furnishings.boxedFrames(): List<BoxFrame> = framed.filter { it.placement == null }
    .map { BoxFrame(it.frameId, it.photoId, it.size, it.size.kind.label) }

/** The hung frame whose footprint covers [tile], or null. */
internal fun Furnishings.frameAt(tile: Tile): FramedPhoto? =
    framed.firstOrNull { f -> f.placement?.footprint?.any { it == RoomTile(tile.x, tile.y) } == true }

/**
 * Why [frame]'s kind can't hang with its top-left at [tile] (the engine's [placementRefusal] against the other hung
 * frames: [Rejection.WallOnly] off the back wall row, [Rejection.SpotTaken] on another frame), or null: green.
 */
internal fun Furnishings.frameRefusal(frameId: String, kind: FurnitureKind, tile: Tile) = placementRefusal(
    room,
    placed,
    Placement(kind, tile.x, tile.y),
    hung = framed.filter { it.frameId != frameId }.mapNotNull { it.placement },
)

/** Where a frame out of the box first shows: the first wall tile (left to right) it may hang on, else the first. */
internal fun Furnishings.frameStartTile(frame: FramedPhoto): Tile {
    val kind = frame.size.kind
    val wall = room.wall.sortedWith(compareBy({ it.y }, { it.x }))
    val spot = wall.firstOrNull { frameRefusal(frame.frameId, kind, Tile(it.x, it.y)) == null } ?: wall.first()
    return Tile(spot.x, spot.y)
}

/** A frame's sprite size when the atlas lacks the sprite: the pack frames, small 14 × 16, large 26 × 25 (CTL-977b). */
internal fun FrameSize.defaultSpriteSize(): Pair<Int, Int> = when (this) {
    FrameSize.SMALL -> 14 to 16
    FrameSize.LARGE -> 26 to 25
}

/**
 * The frame's picture area inside its sprite, in sprite px from the sprite's top-left: the opening the player's
 * photo is drawn into. CTL-977b: sized for the town pack's frames (the small wood frame 14 × 16 with a 2 px border,
 * the large pinned photo 26 × 25 with a 3 px border and the pin's 4 px on top); a guess from the sizes alone, the
 * PO checks it against the pack.
 */
internal fun FrameSize.pictureArea(): PixelRect = when (this) {
    FrameSize.SMALL -> PixelRect(2, 2, 10, 12)
    FrameSize.LARGE -> PixelRect(3, 4, 20, 18)
}
