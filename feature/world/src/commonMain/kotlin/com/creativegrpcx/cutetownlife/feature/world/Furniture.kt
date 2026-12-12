package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.FurnitureKind
import com.creativegrpcx.cutetownlife.core.render.CollisionGrid
import com.creativegrpcx.cutetownlife.core.render.Interactable
import com.creativegrpcx.cutetownlife.core.render.MapSprite
import com.creativegrpcx.cutetownlife.core.render.PixelPoint
import com.creativegrpcx.cutetownlife.core.render.PixelRect
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Placement
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.furniturePrice
import com.creativegrpcx.cutetownlife.core.sim.furnitureSellPrice
import com.creativegrpcx.cutetownlife.core.sim.sellFurnitureRefusal
import com.creativegrpcx.cutetownlife.core.ui.BUILT_BY_YOU
import com.creativegrpcx.cutetownlife.core.ui.pesos
import com.creativegrpcx.cutetownlife.core.ui.sellFurnitureButton

/** What a piece of furniture is called on screen (D-805). */
val FurnitureKind.label: String
    get() = when (this) {
        FurnitureKind.BED -> "Bed"
        FurnitureKind.CHEST -> "Storage chest"
        FurnitureKind.CHAIR -> "Chair"
        FurnitureKind.SMALL_PLANT -> "Small plant"
        FurnitureKind.PLANT -> "Plant"
        FurnitureKind.TABLE -> "Table"
        FurnitureKind.WARDROBE -> "Wardrobe"
        FurnitureKind.KITCHEN_COUNTER -> "Kitchen counter"
        FurnitureKind.PET_BED -> "Pet bed"
        FurnitureKind.CRIB -> "Crib"
        FurnitureKind.CHILD_BED -> "Child bed"
        FurnitureKind.PHOTO_FRAME_SMALL -> "Small photo frame"
        FurnitureKind.PHOTO_FRAME_LARGE -> "Large photo frame"
        FurnitureKind.WORKBENCH -> "Workbench"
    }

/** "2 × 1": a piece's footprint in tiles, wide × deep. */
val FurnitureKind.footprintLabel: String get() = "$width × $depth"

/**
 * The map `use` a placed piece keeps from the map's starter objects (D-804): the bed sleeps, a chest is storage.
 * Other pieces have none yet (decorative until their engine tickets).
 */
internal val FurnitureKind.use: String?
    get() = when (this) {
        FurnitureKind.BED -> "sleep"

        FurnitureKind.CHEST -> "storage"

        FurnitureKind.KITCHEN_COUNTER -> "cook"

        // CTL-908: standing by the pet bed reaches the pet (Pets.kt; hidden while the pet isn't home).
        FurnitureKind.PET_BED -> PET

        // CTL-1017: a placed workbench (CTL-1019 gives it its verb).
        FurnitureKind.WORKBENCH -> "workbench"

        else -> null
    }

/**
 * The Furniture tab's rows (CTL-855, D-805): every kind the Hardware Store sells, cheapest first, with its footprint,
 * what the player owns and what waits in the box ([StoreRow.note]: "In your box" until placed).
 */
internal fun GameState.furnitureRows(
    player: Player,
    row: (item: StoreItem, name: String, line: String, price: Long, verb: String) -> StoreRow,
): List<StoreRow> = FurnitureKind.entries
    .mapNotNull { kind -> furniturePrice(kind)?.let { kind to it } }
    .sortedBy { (_, price) -> price }
    .flatMap { (kind, price) ->
        val owned = player.furniture.owned(kind)
        val boxed = player.furniture.box[kind] ?: 0
        val buy = row(
            StoreItem.Furniture(kind),
            kind.label,
            "${kind.footprintLabel} · Owned $owned",
            price,
            "Buy · ${pesos(price)}",
        )
            .copy(
                sprite = kind.sprite,
                note = when {
                    boxed == 1 && owned == 1 -> FURNITURE_IN_BOX
                    boxed > 0 -> "$FURNITURE_IN_BOX: $boxed"
                    kind == FurnitureKind.KITCHEN_COUNTER -> KITCHEN_NOTE
                    else -> null
                },
            )
        // CTL-1019: a piece you built, waiting in the box, goes back to the store: Sell · ₱N under "Built by you".
        val built = ((player.furniture.built[kind] ?: 0) > 0 && boxed > 0)
        val sellPrice = furnitureSellPrice(kind)
        if (!built || sellPrice == null) {
            listOf(buy)
        } else {
            val refusal = sellFurnitureRefusal(player, kind)
            listOf(
                buy,
                StoreRow(
                    item = StoreItem.SellBuilt(kind),
                    name = kind.label,
                    line = BUILT_BY_YOU,
                    price = "",
                    action = if (refusal == null) sellFurnitureButton(sellPrice) else refusal.shortWhy(),
                    enabled = refusal == null,
                    note = refusal?.message(),
                    sprite = kind.sprite,
                ),
            )
        }
    }

/** The row's line while a bought piece waits to be placed. */
internal const val FURNITURE_IN_BOX = "In your box"

/** The kitchen counter row's note (CTL-887). */
internal const val KITCHEN_NOTE = "Cook at home"

/**
 * Your house drawn from [placed] (CTL-855, D-805): the map's movable objects (`movable: true`, the starter bed and
 * chest) give way to the player's pieces, each its own `interior/` sprite on its footprint (feet on the footprint's
 * bottom centre, mirrored when flipped), the footprint blocking walking, and the bed's `sleep` and a chest's `storage`
 * where they stand. The `wake` spawn follows the bed: the first free tile beside it.
 */
internal fun TiledMap.withFurniture(
    placed: List<Placement>,
    hung: List<Placement> = emptyList(),
    scorched: Boolean = false,
): TiledMap {
    val movable = sprites.filter { it.isMovable }
    // A movable object's collider spans its sprite's width and ends on its bottom edge (gen_interior.py).
    val colliders = collision.filterNot { r ->
        movable.any { s -> r.x == s.rect.x && r.w == s.rect.w && r.bottom == s.rect.bottom }
    }
    val pieces = placed.mapIndexed { index, piece ->
        MapSprite(
            id = FURNITURE_ID_BASE + index,
            name = piece.kind.label,
            sprite = piece.kind.sprite,
            rect = footprintRect(piece),
            properties = mapOf(MOVABLE to "true"),
            flipped = piece.flipped,
            // CTL-966: a scorched kitchen counter under `overlay/scrim` at 30%.
            dim = if (scorched && piece.kind == FurnitureKind.KITCHEN_COUNTER) SCORCHED_DIM else 0f,
        )
    }
    // CTL-955: frames on the back wall are sprites only: no collider, no use, nothing to bump into.
    val frames = hung.mapIndexed { index, piece ->
        MapSprite(
            id = FURNITURE_ID_BASE + FRAME_ID_OFFSET + index,
            name = piece.kind.label,
            sprite = piece.kind.sprite,
            rect = footprintRect(piece),
        )
    }
    val uses = placed.mapIndexedNotNull { index, piece ->
        piece.kind.use?.let { use ->
            Interactable(FURNITURE_ID_BASE + index, piece.kind.label, use, footprintRect(piece), mapOf("use" to use))
        }
    }
    val furnished = TiledMap(
        id = id,
        width = width,
        height = height,
        tileWidth = tileWidth,
        tileHeight = tileHeight,
        properties = properties,
        tilesets = tilesets,
        layers = layers,
        sprites = sprites.filterNot { it.isMovable } + pieces + frames,
        collision = colliders + placed.map(::footprintRect),
        doors = doors,
        interactables = interactables.filterNot { it.properties[MOVABLE] == "true" } + uses,
        spawns = spawns,
        places = places,
        walkways = walkways,
    )
    val wake = placed.firstOrNull { it.kind == FurnitureKind.BED }?.let { furnished.besideBed(it) }
    return if (wake == null) furnished else furnished.withSpawn(WorldViewModel.WAKE_SPAWN, wake)
}

private val MapSprite.isMovable: Boolean get() = properties[MOVABLE] == "true"

/** [piece]'s footprint in map pixels. */
private fun TiledMap.footprintRect(piece: Placement) = PixelRect(
    piece.tileX * tileWidth,
    piece.tileY * tileHeight,
    piece.kind.width * tileWidth,
    piece.kind.depth * tileHeight,
)

/**
 * The first walkable tile beside [bed]'s footprint, its bottom row's sides first, then below it, then its top row's
 * sides; the spawn at its centre. Null when none is free (the engine's KeepBedPath keeps one).
 */
private fun TiledMap.besideBed(bed: Placement): PixelPoint? {
    val grid = CollisionGrid.of(this)
    val free = bedSideTiles(bed).firstOrNull { grid.isWalkable(it) && grid.doorAt(it) == null } ?: return null
    return PixelPoint(free.x * tileWidth + tileWidth / 2, free.y * tileHeight + tileHeight / 2)
}

/** The tiles beside [bed], in the order a person (and the pet, CTL-908) takes them: see [besideBed]. */
internal fun bedSideTiles(bed: Placement): List<Tile> {
    val left = bed.tileX - 1
    val right = bed.tileX + bed.kind.width
    val bottom = bed.tileY + bed.kind.depth - 1
    return listOf(Tile(left, bottom), Tile(right, bottom)) +
        (bed.tileX until right).map { Tile(it, bottom + 1) } +
        (bed.tileY until bottom).flatMap { listOf(Tile(left, it), Tile(right, it)) }
}

private fun TiledMap.withSpawn(name: String, at: PixelPoint) = TiledMap(
    id = id,
    width = width,
    height = height,
    tileWidth = tileWidth,
    tileHeight = tileHeight,
    properties = properties,
    tilesets = tilesets,
    layers = layers,
    sprites = sprites,
    collision = collision,
    doors = doors,
    interactables = interactables,
    spawns = spawns + (name to at),
    places = places,
    walkways = walkways,
)

/** A map object's `movable` property: the starter furniture the player's placements replace (D-804). */
private const val MOVABLE = "movable"

/** Placed pieces' sprite and interactable ids, clear of the maps' own object ids. */
private const val FURNITURE_ID_BASE = 100_000

/** Hung frames' sprite ids start this far past [FURNITURE_ID_BASE], clear of the placed pieces'. */
private const val FRAME_ID_OFFSET = 5_000

/** The scorched kitchen counter's tint: `overlay/scrim` at 30% (CTL-966). */
internal const val SCORCHED_DIM = 0.3f
