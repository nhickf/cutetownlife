package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.FurnitureKind
import kotlinx.serialization.Serializable

/** Furniture prices at the Hardware Store (CTL-854, D-805's starting values). Nested in [Tunables.furniture]. */
@Serializable
data class FurnitureTunables(
    /**
     * Each kind's price before inflation; a kind not here (the bed) isn't for sale. The pet bed's is
     * [PetTunables.petBedPesos] (CTL-907), read through [furnitureBasePrice].
     */
    val prices: Map<FurnitureKind, Long> = mapOf(
        FurnitureKind.CHAIR to 300,
        FurnitureKind.SMALL_PLANT to 300,
        FurnitureKind.PLANT to 500,
        FurnitureKind.TABLE to 800,
        FurnitureKind.CHEST to 1_000,
        FurnitureKind.WARDROBE to 1_500,
        FurnitureKind.KITCHEN_COUNTER to 2_000,
        FurnitureKind.WORKBENCH to 2_500,
    ),
    /** The Trades numbers (CTL-1017): the course, building furniture, selling it, workbench repairs. */
    val trades: TradesTunables = TradesTunables(),
)

/** A tile on a room's 16 px grid, from the map's top-left corner. */
@Serializable
data class Tile(val x: Int, val y: Int)

/**
 * A piece standing in the house: [kind] with its footprint's top-left tile at ([tileX], [tileY]), mirrored left to
 * right when [flipped] (the footprint is the same either way).
 */
@Serializable
data class Placement(val kind: FurnitureKind, val tileX: Int, val tileY: Int, val flipped: Boolean = false) {
    /** The tiles this piece covers: [FurnitureKind.width] × [FurnitureKind.depth] from its top-left tile. */
    val footprint: List<Tile>
        get() = (tileY until tileY + kind.depth).flatMap { y ->
            (tileX until tileX + kind.width).map { x -> Tile(x, y) }
        }
}

/**
 * A house's one room as the engine sees it (D-804, D-805): the map's [width] × [height] tiles, the [floor] a piece may
 * stand on (not the walls, the wall face or the [door] tile), the [door] in the bottom wall and the starter layout
 * ([starter]: the bed and one chest where the map puts them, `movable: true`).
 */
data class RoomGrid(
    val map: String,
    val width: Int,
    val height: Int,
    val floor: Set<Tile>,
    val door: Tile,
    val starter: List<Placement>,
) {
    /** The floor tile in front of the door (inside, above it): it always stays free. */
    val doorFront: Tile get() = Tile(door.x, door.y - 1)

    /**
     * Where a wall piece ([FurnitureKind.onWall], CTL-950) may hang: the row above the first floor row, each tile above
     * a floor tile and not in the door's column.
     */
    val wall: Set<Tile>
        get() {
            val row = floor.minOf { it.y } - 1
            return floor.filter { it.y == row + 1 && it.x != door.x }.map { Tile(it.x, row) }.toSet()
        }

    /** [kind] at its [starter] tile beside [placed] if the rules allow, else on the first floor tile they do. */
    internal fun firstSpot(placed: List<Placement>, kind: FurnitureKind): Placement {
        val candidates = starter.filter { it.kind == kind } +
            floor.sortedWith(compareBy({ it.y }, { it.x })).map { Placement(kind, it.x, it.y) }
        return candidates.first { placementRefusal(this, placed, it) == null }
    }
}

/** The rooms of D-804's house ladder, by [Player.houseLevel]; a desktop test holds them to docs/design/maps. */
object HouseRooms {
    /** house-1 (8 × 7), house-2 (11 × 8) and house-3 (14 × 9): one room each, floor inside the walls below the face. */
    val rooms: List<RoomGrid> = listOf(
        room("house-1", 8, 7, door = Tile(3, 6), bed = Tile(5, 2), chest = Tile(2, 2)),
        room("house-2", 11, 8, door = Tile(5, 7), bed = Tile(8, 2), chest = Tile(5, 2)),
        room("house-3", 14, 9, door = Tile(4, 8), bed = Tile(11, 2), chest = Tile(5, 2)),
    )

    /** The room of house [level] (0..2). */
    fun of(level: Int): RoomGrid = rooms[level.coerceIn(0, rooms.lastIndex)]

    /** The bed and the chest where house [level]'s map puts them. */
    fun starter(level: Int): List<Placement> = of(level).starter

    /**
     * A one-room house: a 1-tile wall on the left, right and bottom, the wall top and a 2-tile wall face along the top
     * (rows 0 and 1), so the floor is columns 1..width-2 and rows 2..height-2.
     */
    private fun room(map: String, width: Int, height: Int, door: Tile, bed: Tile, chest: Tile) = RoomGrid(
        map = map,
        width = width,
        height = height,
        floor = (2..height - 2).flatMap { y -> (1..width - 2).map { x -> Tile(x, y) } }.toSet(),
        door = door,
        starter = listOf(
            Placement(FurnitureKind.BED, bed.x, bed.y),
            Placement(FurnitureKind.CHEST, chest.x, chest.y),
        ),
    )
}

/**
 * A player's furniture (CTL-854): the [box] (kind → count, bought or stored, not placed) and the [placed] pieces of
 * the house at [houseLevel] (the room they stand in: it follows [Player.houseLevel] the night an upgrade is built,
 * [grownTo]). A new player has the starter bed and chest placed and an empty box.
 */
@Serializable
data class Furnishings(
    val box: Map<FurnitureKind, Int> = emptyMap(),
    val placed: List<Placement> = HouseRooms.starter(0),
    val houseLevel: Int = 0,
    /**
     * The framed photos that have arrived (CTL-950, D-1204): each remembers its photo; hung on the wall when it has a
     * placement, else in the box. They are never in [box] or [placed].
     */
    val framed: List<FramedPhoto> = emptyList(),
    /** Frames ordered and not yet made: they come into [framed] (the box) the next morning. */
    val framing: List<FramedPhoto> = emptyList(),
    /** The number the next frame ordered takes ("frame-N"). */
    val nextFrame: Int = 1,
    /**
     * How many of the pieces owned (in the box or placed) the player built at a workbench, by kind (CTL-1017): they
     * count in net worth at [TradesTunables.sellPercent] of their base price ([builtValue]), not as bought.
     */
    val built: Map<FurnitureKind, Int> = emptyMap(),
) {
    /** The room [placed] stands in. */
    val room: RoomGrid get() = HouseRooms.of(houseLevel)

    /** The wall pieces hung, as placements (the framed photos with a spot). */
    val hung: List<Placement> get() = framed.mapNotNull { it.placement }

    /** How many of [kind] the player owns, in the box and placed (a frame: arrived, hung or not). */
    fun owned(kind: FurnitureKind): Int = if (kind.onWall) {
        framed.count { it.size.kind == kind }
    } else {
        (box[kind] ?: 0) + placed.count { it.kind == kind }
    }

    /**
     * The house grown to [level] (an upgrade built overnight): each piece keeps its tile from the room's top-left
     * corner; the bed first, then the chests, then the rest, any that breaks a rule in the new room goes to the box
     * (the bed and the last chest go to the new room's starter tiles instead). The second value is true when anything
     * went to the box.
     */
    fun grownTo(level: Int): Pair<Furnishings, Boolean> {
        if (level == houseLevel) return this to false
        val room = HouseRooms.of(level)
        val order = placed.sortedBy {
            if (it.kind ==
                FurnitureKind.BED
            ) {
                0
            } else if (it.kind == FurnitureKind.CHEST) {
                1
            } else {
                2
            }
        }
        val kept = mutableListOf<Placement>()
        val boxed = mutableMapOf<FurnitureKind, Int>()
        for (piece in order) {
            val fits = placementRefusal(room, kept, piece) == null
            val needed = piece.kind == FurnitureKind.BED ||
                (piece.kind == FurnitureKind.CHEST && kept.none { it.kind == FurnitureKind.CHEST })
            when {
                fits -> kept += piece
                needed -> kept += room.firstSpot(kept, piece.kind)
                else -> boxed[piece.kind] = (boxed[piece.kind] ?: 0) + 1
            }
        }
        val box = (this.box.keys + boxed.keys).associateWith { (this.box[it] ?: 0) + (boxed[it] ?: 0) }
        // Frames keep their wall tile too, in the order they hang; one that doesn't fit goes to the box (CTL-950).
        val hungThere = mutableListOf<Placement>()
        var frameBoxed = false
        val frames = framed.map { frame ->
            val spot = frame.placement ?: return@map frame
            if (placementRefusal(room, kept, spot, hung = hungThere) == null) {
                hungThere += spot
                frame
            } else {
                frameBoxed = true
                frame.copy(placement = null)
            }
        }
        return copy(box = box, placed = kept, houseLevel = level, framed = frames) to (boxed.isNotEmpty() || frameBoxed)
    }

    /**
     * What the pieces owned cost at base prices, less the starter bed and chest (never bought): an asset. A frame,
     * arrived or on order, counts at its framing price (CTL-950).
     */
    fun bought(t: Tunables): Long {
        val starter = HouseRooms.starter(0).map { it.kind }
        val pieces = FurnitureKind.entries.filter { !it.onWall }.sumOf { kind ->
            val count = (owned(kind) - starter.count { it == kind } - builtOwned(kind)).coerceAtLeast(0)
            count * (t.furnitureBasePrice(kind) ?: 0L)
        }
        return pieces + (framed + framing).sumOf { t.photos.framePesos(it.size) }
    }

    /** The built pieces of [kind] still owned: [built], never more than [owned]. */
    private fun builtOwned(kind: FurnitureKind): Int = (built[kind] ?: 0).coerceIn(0, owned(kind))

    /**
     * What the pieces built at a workbench are worth (CTL-1017): [TradesTunables.sellPercent] of each one's base price,
     * rounded down; net worth adds it as it is (bought pieces go through [bought]).
     */
    fun builtValue(t: Tunables): Long = FurnitureKind.entries.sumOf { kind ->
        builtOwned(kind) * (t.furnitureBasePrice(kind) ?: 0L)
    } * t.furniture.trades.sellPercent / 100

    companion object {
        /** The starter bed and chest of house [level], nothing in the box (a new player's, or an older save's). */
        fun starter(level: Int): Furnishings = Furnishings(placed = HouseRooms.starter(level), houseLevel = level)
    }
}

/**
 * Why [piece] can't stand in [room] beside [placed] (without `placed[moving]`, the piece being moved), or null when it
 * can. A wall piece ([FurnitureKind.onWall], CTL-950) is checked against the other wall pieces [hung] only: every tile
 * on [RoomGrid.wall] ([Rejection.WallOnly] otherwise), none on another's ([Rejection.SpotTaken]); floor pieces never
 * see wall pieces, but one on the wall row is [Rejection.WallOnly]. A floor piece's rules (D-805's, one refusal each,
 * checked in this order): [Rejection.NotOnFloor] (a wall, the wall face, the
 * door tile or outside), [Rejection.SpotTaken] (another footprint), [Rejection.KeepDoorPath] (the tile in front of
 * the door stays free), [Rejection.KeepBedPath] and [Rejection.KeepUsePath] (a 4-way walkable path from the door to
 * a tile beside the bed and beside every piece in use: a chest, the kitchen counter; CTL-871). The actions use it, and the Decorate screen's green and red too.
 */
fun placementRefusal(
    room: RoomGrid,
    placed: List<Placement>,
    piece: Placement,
    moving: Int? = null,
    hung: List<Placement> = emptyList(),
): Rejection? {
    val tiles = piece.footprint
    if (piece.kind.onWall) {
        if (tiles.any { it !in room.wall }) return Rejection.WallOnly
        return if (tiles.any { tile -> hung.any { tile in it.footprint } }) Rejection.SpotTaken else null
    }
    if (tiles.any { it in room.wall }) return Rejection.WallOnly
    val others = placed.filterIndexed { i, _ -> i != moving }
    if (tiles.any { it !in room.floor }) return Rejection.NotOnFloor
    val taken = others.flatMap { it.footprint }.toSet()
    if (tiles.any { it in taken }) return Rejection.SpotTaken
    if (room.doorFront in tiles) return Rejection.KeepDoorPath
    val layout = others + piece
    val reached = reachable(room, layout.flatMap { it.footprint }.toSet())
    fun reaches(p: Placement) = p.footprint.any { tile -> tile.neighbours().any { it in reached } }
    if (layout.filter { it.kind == FurnitureKind.BED }.any { !reaches(it) }) return Rejection.KeepBedPath
    layout.firstOrNull { it.kind != FurnitureKind.BED && it.kind.hasUse && !reaches(it) }?.let {
        return Rejection.KeepUsePath(it.kind)
    }
    return null
}

/** [placementRefusal] for [piece] in [Player]'s house as it stands. */
fun Player.placementRefusal(piece: Placement, moving: Int? = null): Rejection? =
    placementRefusal(furniture.room, furniture.placed, piece, moving, hung = furniture.hung)

/** The free floor tiles a 4-way walk from the door's front tile reaches, with [blocked] covered. */
private fun reachable(room: RoomGrid, blocked: Set<Tile>): Set<Tile> {
    val start = room.doorFront
    if (start !in room.floor || start in blocked) return emptySet()
    val seen = mutableSetOf(start)
    val queue = ArrayDeque(listOf(start))
    while (queue.isNotEmpty()) {
        queue.removeFirst().neighbours().filter { it in room.floor && it !in blocked && it !in seen }.forEach {
            seen += it
            queue += it
        }
    }
    return seen
}

private fun Tile.neighbours(): List<Tile> = listOf(Tile(x - 1, y), Tile(x + 1, y), Tile(x, y - 1), Tile(x, y + 1))

/**
 * [kind]'s price before inflation: [FurnitureTunables.prices], the pet bed's [PetTunables.petBedPesos] (CTL-907); null
 * for a kind that isn't for sale (the bed).
 */
fun Tunables.furnitureBasePrice(kind: FurnitureKind): Long? = when (kind) {
    FurnitureKind.PET_BED -> pets.petBedPesos
    FurnitureKind.CHILD_BED -> family.childBedPesos
    else -> furniture.prices[kind]
}

/** [kind]'s price today at the Hardware Store, after inflation; null for a kind that isn't for sale (the bed). */
fun GameState.furniturePrice(kind: FurnitureKind): Long? = tunables.furnitureBasePrice(kind)?.let { inflated(it) }

/** [Action.BuyFurniture]: into the box, at the Hardware Store's hours and errand cost ([MoneyFlow.FURNITURE]). */
internal fun GameState.buyFurniture(actor: String, kind: FurnitureKind): Outcome {
    val player = player(actor)
    val price = furniturePrice(kind) ?: return reject(Rejection.NotForSale(kind))
    return when {
        !tunables.hardwareStoreOpen(player.clock) -> reject(Rejection.HardwareStoreClosed)

        player.cash < price -> reject(Rejection.NotEnoughCash(needed = price, available = player.cash))

        else -> spend(tunables.errandCost, actor) {
            val box = it.furniture.box
            it.copy(cash = it.cash - price, furniture = it.furniture.copy(box = box + (kind to (box[kind] ?: 0) + 1)))
                .flow(MoneyFlow.FURNITURE, -price)
        }
    }
}

/** [Action.PlaceFurniture]: a piece from the box into the house, if [placementRefusal] allows. No clock or stamina. */
internal fun GameState.placeFurniture(actor: String, piece: Placement): Outcome {
    val player = player(actor)
    val inBox = player.furniture.box[piece.kind] ?: 0
    if (inBox < 1) return reject(Rejection.NotInBox(piece.kind))
    player.placementRefusal(piece)?.let { return reject(it) }
    val box = if (inBox == 1) player.furniture.box - piece.kind else player.furniture.box + (piece.kind to inBox - 1)
    return Outcome(
        updatePlayer(actor) { it.copy(furniture = it.furniture.copy(box = box, placed = it.furniture.placed + piece)) },
    )
}

/** [Action.MoveFurniture]: placed piece [index] to a new tile or facing, if [placementRefusal] allows. No clock. */
internal fun GameState.moveFurniture(actor: String, index: Int, tileX: Int, tileY: Int, flipped: Boolean): Outcome {
    val placed = player(actor).furniture.placed
    val old = placed.getOrNull(index) ?: return reject(Rejection.NoSuchPiece(index))
    val piece = old.copy(tileX = tileX, tileY = tileY, flipped = flipped)
    player(actor).placementRefusal(piece, moving = index)?.let { return reject(it) }
    return Outcome(
        updatePlayer(actor) {
            it.copy(furniture = it.furniture.copy(placed = placed.mapIndexed { i, p -> if (i == index) piece else p }))
        },
    )
}

/**
 * [Action.StoreFurniture]: placed piece [index] back to the box; never the bed or the last chest, nor a chest the
 * storage still needs ([Rejection.StorageInUse], CTL-888). No clock.
 */
internal fun GameState.storeFurniture(actor: String, index: Int): Outcome {
    val furniture = player(actor).furniture
    val piece = furniture.placed.getOrNull(index) ?: return reject(Rejection.NoSuchPiece(index))
    return when {
        piece.kind == FurnitureKind.BED -> reject(Rejection.NeedYourBed)

        piece.kind == FurnitureKind.CHEST && furniture.placed.count { it.kind == FurnitureKind.CHEST } == 1 ->
            reject(Rejection.NeedYourChest)

        player(actor).storageOverflowsWithout(index, tunables) -> reject(Rejection.StorageInUse)

        else -> Outcome(
            updatePlayer(actor) {
                val box = furniture.box + (piece.kind to (furniture.box[piece.kind] ?: 0) + 1)
                it.copy(
                    furniture = furniture.copy(
                        box = box,
                        placed = furniture.placed.filterIndexed { i, _ ->
                            i !=
                                index
                        },
                    ),
                )
            },
        )
    }
}

/** The night an upgrade is built: [Player]'s furniture moves into the bigger room ([Furnishings.grownTo]). */
internal fun Player.furnitureGrown(): Pair<Player, Boolean> {
    val (grown, boxed) = furniture.grownTo(houseLevel)
    return copy(furniture = grown) to boxed
}
