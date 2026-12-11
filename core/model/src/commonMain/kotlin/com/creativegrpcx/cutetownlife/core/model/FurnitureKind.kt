package com.creativegrpcx.cutetownlife.core.model

import kotlinx.serialization.Serializable

/**
 * A piece of furniture (D-805, CTL-854): its [sprite] in the atlas (interior-v1.json) and its footprint on the room's
 * 16 px grid, [width] tiles wide and [depth] deep: ceil(sprite width / 16) wide and 1 deep, the bed 2 deep (DECISIONS
 * 2026-12-07). [hasUse] marks a piece the door must keep a path to (the bed, a chest, the kitchen counter: the house's stove,
 * CTL-871; the pet bed, CTL-907). [onWall] marks a piece that hangs on the room's back wall instead of standing on the
 * floor (the framed photos, CTL-950): it never blocks walking or a path.
 */
@Serializable
enum class FurnitureKind(
    val sprite: String,
    val width: Int,
    val depth: Int = 1,
    val hasUse: Boolean = false,
    val onWall: Boolean = false,
) {
    /** The starter bed (sleep): never sold, never stored. */
    BED("interior/bed-metal", width = 2, depth = 2, hasUse = true),

    /** A storage chest: one comes with the house and can't be stored; more can be bought (decorative for now). */
    CHEST("interior/chest-wood", width = 2, hasUse = true),

    CHAIR("interior/chair-wood", width = 1),

    SMALL_PLANT("interior/plant-small", width = 1),

    PLANT("interior/plant", width = 1),

    TABLE("interior/table-wood", width = 2),

    /** Decorative until the wardrobe (D-1301) comes to the engine. */
    WARDROBE("interior/wardrobe", width = 2),

    /** The house's stove: decorative until cooking comes to the engine, but kept in reach of the door (CTL-871). */
    KITCHEN_COUNTER("interior/kitchen-counter", width = 4, hasUse = true),

    /** The pet's bed (CTL-907, our art): the pet stands in front of it, so the door keeps a path to it. */
    PET_BED("Furniture/Pet bed", width = 1, hasUse = true),

    /** The baby's crib (CTL-915, our art v16): comes with a baby, never sold; 2 x 1. */
    CRIB("Furniture/Crib (baby)", width = 2),

    /** A child's bed (CTL-915, our art): 1 x 2, sold at the Hardware Store; each child from the CHILD stage needs one. */
    CHILD_BED("Furniture/Child bed", width = 1, depth = 2),

    /** A framed photo, small (CTL-950, D-1204, our art v13): 1 x 1 on the back wall; only from framing a photo. */
    PHOTO_FRAME_SMALL("Furniture/Photo frame (small)", width = 1, onWall = true),

    /** A framed photo, large (CTL-950, D-1204, our art v13): 2 x 1 on the back wall; only from framing a photo. */
    PHOTO_FRAME_LARGE("Furniture/Photo frame (large)", width = 2, onWall = true),

    /**
     * The Trades workbench (CTL-1017): 2 x 1, sold at the Hardware Store; a certified player builds furniture and repairs
     * tools at a placed one, so the door keeps a path to it. Drawn as the pack's wooden table (pack art only).
     */
    WORKBENCH("interior/table-wood", width = 2, hasUse = true),
}
