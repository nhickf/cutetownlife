package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.data.NeighborStep
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.ItemUnit
import com.creativegrpcx.cutetownlife.core.render.CharacterFacing
import com.creativegrpcx.cutetownlife.core.render.CollisionGrid
import com.creativegrpcx.cutetownlife.core.render.Interactable
import com.creativegrpcx.cutetownlife.core.render.PixelPoint
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.FishingSpot
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Job
import com.creativegrpcx.cutetownlife.core.sim.OrderSide
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.StallSales
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.isNeighbor
import com.creativegrpcx.cutetownlife.core.ui.itemName
import com.creativegrpcx.cutetownlife.core.ui.pesos
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/*
 * The AI neighbours in the world (CTL-877): where each one is drawn at a clock, from the steps its brain played today
 * ([NeighborStep]). Pure and deterministic: the same state, steps and clock give the same answer; the engine is only
 * read. A neighbour walks the map's paths ([findPath], [TILES_PER_WALK_MINUTE] tiles a minute) to the place its next
 * action happens, leaving at the step's start and arriving after the walk, or at the step's end when the step is
 * shorter than the walk (a 0-minute step takes one minute to arrive: the walk is interpolated, never a jump).
 */

/** The neighbours' outdoor spots in village-v1.tmj (docs/design/tools/gen_neighbours.py) take this many stalls. */
internal const val NEIGHBOUR_STALLS = 4

/** The `nb-home-N` spots a neighbour walks off to at night. */
internal const val NEIGHBOUR_HOMES = 4

/** Something a neighbour is doing, for the talk box's line ([neighbourLine]). */
enum class ActivityKind {
    SELLING,
    FISHING,
    SHIFT,
    SHOPPING,
    FIELD,
    ANIMALS,
    TRAPS,
    SMELTING,
    JUNKSHOP,
    QUARRY,
    WALKING,
    HOME,
    IDLE,
}

/**
 * What a neighbour is doing: its [kind], and what the line needs of it: the [place] ("the market") of a visit or walk,
 * the [spot] fished, the shift's [job] and when it [until] ends.
 */
data class Activity(
    val kind: ActivityKind,
    val place: String = "",
    val spot: FishingSpot? = null,
    val job: Job? = null,
    val until: Clock? = null,
)

/**
 * A neighbour at a clock. [place] is where its brain's action happens (the destination while it [walking]): "stall",
 * "farm", "pond", "market", "home" ...; [mapId] the map it is drawn on (the village while it is outdoors or walking, a
 * building's or the quarry's map while it is inside), null when it isn't on a map (at home, in the cave); [at] its
 * feet on the map being shown (null when [mapId] isn't that map); [facing] the way it looks.
 */
data class NeighbourUi(
    val playerId: String,
    val name: String,
    val role: Role?,
    val index: Int,
    val place: String,
    val mapId: String?,
    val at: PixelPoint?,
    val facing: CharacterFacing,
    val walking: Boolean,
    val activity: Activity,
)

/**
 * The village's map for the neighbours: its collision grid, the tiles reachable from the player's start, and the paths
 * found between spots (cached: the same walk is asked for on every clock change). One per village map.
 */
class NeighbourPlaces(val village: TiledMap, val grid: CollisionGrid) {
    private val paths = HashMap<Pair<Tile, Tile>, List<Tile>?>()
    private val rings = HashMap<Tile, List<Tile>>()
    private val placeTiles = HashMap<String, Tile?>()
    private var roomSpots: Pair<TiledMap, List<Tile>>? = null

    private val reachable: Set<Tile> by lazy {
        val start = village.spawns["player-start"]?.let(village::tileAt) ?: return@lazy emptySet()
        val seen = mutableSetOf(start)
        val queue = ArrayDeque(listOf(start))
        while (queue.isNotEmpty()) {
            val t = queue.removeFirst()
            for (next in neighboursOf(t)) {
                if (grid.isWalkable(next) && seen.add(next)) queue.addLast(next)
            }
        }
        seen
    }

    internal fun path(from: Tile, to: Tile): List<Tile>? = paths.getOrPut(from to to) { findPath(grid, from, to) }

    private val spawnTiles = HashMap<String, Tile?>()

    /**
     * The tile of the village's spawn called [name], or, when the studio put it where nobody can walk (a fenced garden,
     * CTL-914), the reachable tile nearest it (ties by row, then column; no door), as [placeTile] does for places.
     */
    private fun spawnTile(name: String): Tile? = spawnTiles.getOrPut(name) {
        val spawn = village.spawns[name]?.let(village::tileAt) ?: return@getOrPut null
        if (spawn in reachable || reachable.isEmpty()) return@getOrPut spawn
        reachable.filter { grid.doorAt(it) == null }
            .minWithOrNull(compareBy({ abs(it.x - spawn.x) + abs(it.y - spawn.y) }, { it.y }, { it.x }))
            ?: spawn
    }

    /** [Dest]'s tile on the village (indoors: the building's door): `rank` > 0 moves it aside for another neighbour. */
    internal fun tileOf(dest: Dest, rank: Int): Tile? {
        val base = when {
            dest.objectName != null -> objectTile(dest.objectName)

            dest.place != null -> placeTile(dest.place)

            dest.spawn != null -> spawnTile(dest.spawn)?.let { spawn ->
                val moved = Tile(spawn.x + dest.dx, spawn.y + dest.dy)
                if ((dest.dx != 0 || dest.dy != 0) && moved in reachable) moved else spawn
            }

            else -> null
        } ?: return null
        if (rank == 0 || dest.hidden || dest.room != null) return base
        return ring(base).getOrNull(rank - 1) ?: base
    }

    /** The reachable walkable tiles around [base], nearest first (ties by row, then column). */
    private fun ring(base: Tile): List<Tile> = rings.getOrPut(base) {
        val found = mutableListOf<Tile>()
        for (dy in -RING..RING) {
            for (dx in -RING..RING) {
                val d = abs(dx) + abs(dy)
                val tile = Tile(base.x + dx, base.y + dy)
                if (d in 1..RING && tile in reachable && grid.doorAt(tile) == null) found += tile
            }
        }
        found.sortedWith(compareBy({ abs(it.x - base.x) + abs(it.y - base.y) }, { it.y }, { it.x }))
    }

    /**
     * The reachable tile nearest the centre of the village's place called [name] (ties by row, then column), kept; also
     * the search spot of a lost thing there (CTL-960).
     */
    internal fun placeTile(name: String): Tile? = placeTiles.getOrPut(name) {
        val r = village.places[name] ?: return@getOrPut null
        val centre = village.tileAt(PixelPoint(r.x + r.w / 2, r.y + r.h / 2))
        reachable.filter { grid.doorAt(it) == null }
            .minWithOrNull(compareBy({ abs(it.x - centre.x) + abs(it.y - centre.y) }, { it.y }, { it.x }))
    }

    /** The tile a neighbour stands on to use the village object called [name]: the first walkable one beside it. */
    private fun objectTile(name: String): Tile? {
        val thing = village.interactables.firstOrNull { it.name == name } ?: return null
        val r = thing.rect
        val tw = village.tileWidth
        val th = village.tileHeight
        val column = (r.x + r.w / 2) / tw
        val row = (r.y + r.h / 2) / th
        return listOf(
            Tile(column, r.bottom / th),
            Tile(r.x / tw - 1, row),
            Tile(column, (r.y - 1).floorDiv(th)),
            Tile((r.right) / tw, row),
        ).firstOrNull { it in reachable }
    }

    /** The free tiles of [room] near its counters or its entrance ([roomSpotsOf]), kept for the room last asked for. */
    internal fun spotsIn(room: TiledMap, roomGrid: CollisionGrid): List<Tile> {
        roomSpots?.takeIf { it.first === room }?.let { return it.second }
        return roomSpotsOf(room, roomGrid).also { roomSpots = room to it }
    }

    private companion object {
        const val RING = 4
    }
}

private fun neighboursOf(t: Tile) =
    listOf(Tile(t.x - 1, t.y), Tile(t.x + 1, t.y), Tile(t.x, t.y - 1), Tile(t.x, t.y + 1))

/**
 * Where a neighbour may stand in [room] (a building or the quarry): the walkable tiles its entrance (`door`, the
 * quarry's `arrive`) reaches, nearest the first counter's front (else the entrance) first, leaving out the entrance
 * tile, the tile in front of every counter (the player's spot, CTL-871), the objects and the doors.
 */
internal fun roomSpotsOf(room: TiledMap, grid: CollisionGrid): List<Tile> {
    val entrance = (room.spawns["door"] ?: room.spawns["arrive"])?.let(room::tileAt) ?: return emptyList()
    val tw = room.tileWidth
    val th = room.tileHeight
    // The tile across each counter from its clerk (InteriorPathsTest): where the player stands to use it.
    val fronts = room.spawns.entries.filter { it.key.startsWith("clerk") || it.key == "chief" }.sortedBy { it.key }
        .mapNotNull { (_, at) ->
            room.interactables.filter { at.x in it.rect.x until it.rect.right && it.rect.bottom > at.y }
                .minByOrNull { it.rect.y }
                ?.let { Tile(at.x / tw, (it.rect.bottom + th - 1) / th) }
        }
    val reached = mutableSetOf(entrance)
    val queue = ArrayDeque(listOf(entrance))
    while (queue.isNotEmpty()) {
        for (next in neighboursOf(queue.removeFirst())) {
            if (grid.isWalkable(next) && reached.add(next)) queue.addLast(next)
        }
    }
    val focus = fronts.firstOrNull() ?: entrance
    return reached.filter { tile ->
        tile != entrance && tile !in fronts && grid.doorAt(tile) == null &&
            room.interactables.none { it.rect.intersects(room.rectOf(tile)) }
    }.sortedWith(compareBy({ abs(it.x - focus.x) + abs(it.y - focus.y) }, { it.y }, { it.x }))
}

/**
 * A place a neighbour goes to. Outdoors it is a [spawn] of the village (or the tile beside the [objectName] object, moved
 * [dx], [dy] tiles); with a [room] it is a building (or the quarry) entered at the village's [spawn] door and stood in
 * on that map; [hidden] places (home, the cave) draw nothing. A [place] (CTL-922) is one of the village's `places`
 * rectangles, stood in at its walkable tile nearest the rectangle's centre.
 */
internal data class Dest(
    val key: String,
    val label: String,
    val spawn: String? = null,
    val objectName: String? = null,
    val dx: Int = 0,
    val dy: Int = 0,
    val room: String? = null,
    val hidden: Boolean = false,
    val place: String? = null,
) {
    /** What decides who shares a spot: neighbours at the same one stand on different tiles. */
    val spotKey: String get() = room ?: "$spawn/$objectName/$dx/$dy/$place"
}

private val AT_MARKET = Dest("market", "the market", "market-door", room = "market")
private val AT_COOPERATIVE = Dest("cooperative", "the cooperative", "coop-door", room = "cooperative")
private val AT_HARDWARE = Dest("hardware", "the Hardware Store", "hardware-door", room = "hardware-store")
private val AT_HALL = Dest("hall", "the Village Hall", "hall-door", room = "village-hall")
private val AT_EATERY = Dest("eatery", "the eatery", "eatery-door", room = "eatery")
private val AT_PORTER = Dest("porter", "the market", "market-door", dx = 2, dy = 1)
private val AT_JOBS = Dest("jobs", "the jobs board", "nb-jobs")
private val AT_FARM = Dest("farm", "the field", "nb-farm")
private val AT_ANIMALS = Dest("animals", "the animal pens", "nb-animals")
private val AT_POND = Dest("pond", "the pond", "nb-pond")
private val AT_RIVER = Dest("river", "the river", "nb-river")
private val AT_PIER = Dest("pier", "the pier", "nb-pier")
private val AT_TRAPS = Dest("traps", "the crab traps", objectName = "Crab traps")
private val AT_FORGE = Dest("forge", "the forge", objectName = "Blacksmith")
private val AT_JUNKSHOP = Dest("junkshop", "the junkshop", objectName = "Junkshop")
private val AT_JEEP_STOP = Dest("stop", "the jeep stop", "stop-door")
private val AT_QUARRY = Dest("quarry", "the quarry", "stop-door", room = "quarry")
private val AT_CAVE = Dest("cave", "the cave", "stop-door", room = "cave", hidden = true)

private fun stallOf(index: Int) = Dest("stall", "the stall", "nb-stall-${index % NEIGHBOUR_STALLS + 1}")

private fun homeOf(index: Int) = Dest("home", "home", "nb-home-${index % NEIGHBOUR_HOMES + 1}", hidden = true)

/** Where [action] happens for the neighbour at [index], or null when it doesn't go anywhere (it stays put). */
internal fun destOf(action: Action, index: Int): Dest? = when (action) {
    is Action.Plant, is Action.Water, is Action.Harvest, is Action.EarlyHarvest, Action.LeasePlot -> AT_FARM

    is Action.StockStall, is Action.TendStall, is Action.AnswerHaggle -> stallOf(index)

    is Action.BuyWholesale, is Action.SellWholesale -> AT_MARKET

    Action.FeedAnimals, is Action.Butcher -> AT_ANIMALS

    is Action.BuyAnimal, is Action.BuyFeed, is Action.BuyBait, Action.BuyPermit, is Action.Deposit, is Action.Withdraw,
    is Action.TakeLoan, Action.BuyCropInsurance, is Action.SellAnimal,
    -> AT_COOPERATIVE

    is Action.BuyUpgrade, is Action.RepairTool, is Action.BuyFurniture, is Action.SellToHardware, Action.BuyTrap,
    Action.BuyBackpack, is Action.BuyMiningGear,
    -> AT_HARDWARE

    Action.GiveUpStall, Action.TakeStall, is Action.PostOrder, is Action.FillOrder, is Action.CancelOrder,
    is Action.OfferContract, is Action.AcceptContract, is Action.CancelContract, Action.BuyQuarryPass,
    is Action.SellToFund,
    -> AT_HALL

    is Action.OrderMeal -> AT_EATERY

    is Action.WorkShift -> if (action.job == Job.PORTER) AT_PORTER else AT_JOBS

    is Action.Cast -> when (action.spot) {
        FishingSpot.POND -> AT_POND
        FishingSpot.RIVER -> AT_RIVER
        else -> AT_PIER
    }

    Action.DeepSeaTrip -> AT_PIER

    Action.SetTrap, Action.CollectTraps -> AT_TRAPS

    is Action.Smelt -> AT_FORGE

    is Action.SellToJunkshop -> AT_JUNKSHOP

    is Action.GoToQuarry, Action.MineNode, Action.CollectQuarryStorage, Action.DeliverQuarryStorage,
    Action.LeaveCave, Action.StepBack, Action.ShoreUp, Action.KeepSwinging,
    -> AT_QUARRY

    is Action.EnterCave, Action.MineRock, Action.DescendLadder -> AT_CAVE

    is Action.LeaveQuarry -> AT_JEEP_STOP

    else -> null
}

/** One leg of a neighbour's day: from [depart] (clock minutes) go to [dest], arriving by [deadline] (null: no limit). */
private class Target(
    val depart: Int,
    val dest: Dest,
    val deadline: Int?,
    val step: NeighborStep?,
    val instant: Boolean = false,
)

/**
 * The legs of [player]'s day (the neighbour at [index]) from its [steps]: a step that happens somewhere else is a leg
 * to it; an idle step with a stall stocked within the buyer waves is a leg to the stall. After its last step: the stall
 * until the last wave ends when it has goods on it, then home; else straight home. With no [steps] (a save loaded
 * mid-day): the stall during the buyer waves when it has goods, else home, with no walking.
 */
private fun targetsOf(state: GameState, player: Player, index: Int, steps: List<NeighborStep>): List<Target> {
    val waves = state.tunables.buyerWaves
    val opens = waves.first().start.minutes
    val closes = waves.last().end.minutes
    val listed = player.stall?.listings.orEmpty().isNotEmpty()
    val stall = stallOf(index)
    val home = homeOf(index)
    if (steps.isEmpty()) {
        return if (listed) {
            listOf(Target(opens, stall, null, null, instant = true), Target(closes, home, null, null, instant = true))
        } else {
            emptyList()
        }
    }
    val out = mutableListOf<Target>()
    var stocked = false
    var sleepAt = steps.last().until.minutes
    for (step in steps) {
        when (step.action) {
            Action.Sleep -> {
                sleepAt = step.from.minutes
                continue
            }

            is Action.StockStall -> stocked = true

            Action.GiveUpStall -> stocked = false

            else -> Unit
        }
        val dest =
            destOf(step.action, index) ?: stall.takeIf { stocked && listed && step.from.minutes in opens until closes }
        if (dest != null) out += Target(step.from.minutes, dest, max(step.until.minutes, step.from.minutes + 1), step)
    }
    if (stocked && listed && sleepAt < closes) {
        out += Target(sleepAt, stall, null, null)
        out += Target(closes, home, null, null)
    } else {
        out += Target(sleepAt, home, null, null)
    }
    return out
}

/** A neighbour resolved at a clock: [dest] (where it is or is heading), the [walk] under way, if any. */
private class Resolved(
    val dest: Dest,
    val step: NeighborStep?,
    val from: Tile?,
    val at: Tile?,
    val walk: Pair<List<Tile>, Double>?,
)

private fun resolve(
    places: NeighbourPlaces,
    targets: List<Target>,
    rank: (Dest) -> Int,
    minutes: Int,
    index: Int,
): Resolved {
    var place = homeOf(index)
    var placeStep: NeighborStep? = null
    var free = 0.0
    fun tile(dest: Dest) = places.tileOf(dest, if (dest.hidden) 0 else rank(dest))
    for (target in targets) {
        val dest = target.dest
        if (dest.key == place.key && dest.spotKey == place.spotKey) {
            if (minutes > target.depart) placeStep = target.step ?: placeStep
            continue
        }
        val depart = max(target.depart.toDouble(), free)
        if (minutes <= depart) break
        val goal = tile(dest)
        // An outdoor place the map doesn't have is skipped: the neighbour stays where it is.
        if (goal == null && dest.room == null && !dest.hidden) continue
        val start = tile(place)
        val path = if (start != null && goal != null && !target.instant) places.path(start, goal) else null
        val walkMinutes = (path?.size ?: 0).toDouble() / TILES_PER_WALK_MINUTE
        val took = target.deadline?.let { min(walkMinutes, max(it - depart, 1.0)) } ?: walkMinutes
        val arrives = depart + took
        if (path != null && minutes < arrives) {
            return Resolved(dest, target.step, start, null, path to ((minutes - depart) / took))
        }
        place = dest
        placeStep = target.step
        free = arrives
    }
    return Resolved(place, placeStep, null, tile(place), null)
}

/** The point [fraction] (0..1) of the way along [path] from [start], and the way it faces there. */
private fun along(map: TiledMap, start: Tile, path: List<Tile>, fraction: Double): Pair<PixelPoint, CharacterFacing> {
    val tiles = listOf(start) + path
    val scaled = fraction.coerceIn(0.0, 1.0) * path.size
    val i = min(scaled.toInt(), path.size - 1)
    val local = scaled - i
    val a = tiles[i]
    val b = tiles[i + 1]
    fun centre(t: Tile) = PixelPoint(t.x * map.tileWidth + map.tileWidth / 2, t.y * map.tileHeight + map.tileHeight / 2)
    val ca = centre(a)
    val cb = centre(b)
    val point = PixelPoint(
        (ca.x + (cb.x - ca.x) * local).roundToInt(),
        (ca.y + (cb.y - ca.y) * local).roundToInt(),
    )
    val facing = when {
        b.x > a.x -> CharacterFacing.Right
        b.x < a.x -> CharacterFacing.Left
        b.y < a.y -> CharacterFacing.Up
        else -> CharacterFacing.Down
    }
    return point to facing
}

/** The way a neighbour stands at [dest] (water is to the east at the river, to the south at the pond and pier). */
private fun restFacing(dest: Dest): CharacterFacing = if (dest.key ==
    "river"
) {
    CharacterFacing.Right
} else {
    CharacterFacing.Down
}

private fun activityOf(dest: Dest, step: NeighborStep?, minutes: Int, walking: Boolean): Activity = when {
    dest.key == "home" -> Activity(ActivityKind.HOME)

    walking -> Activity(ActivityKind.WALKING, place = dest.label)

    else -> when (dest.key) {
        "stall" -> Activity(ActivityKind.SELLING)

        "farm" -> Activity(ActivityKind.FIELD)

        "animals" -> Activity(ActivityKind.ANIMALS)

        "pond" -> Activity(ActivityKind.FISHING, spot = FishingSpot.POND)

        "river" -> Activity(ActivityKind.FISHING, spot = FishingSpot.RIVER)

        "pier" -> Activity(ActivityKind.FISHING, spot = FishingSpot.COAST)

        "porter", "jobs" ->
            (step?.action as? Action.WorkShift)?.takeIf { minutes < step.until.minutes }
                ?.let { Activity(ActivityKind.SHIFT, job = it.job, until = step.until) }
                ?: Activity(ActivityKind.IDLE, place = dest.label)

        "traps" -> Activity(ActivityKind.TRAPS)

        "forge" -> Activity(ActivityKind.SMELTING)

        "junkshop" -> Activity(ActivityKind.JUNKSHOP)

        "quarry", "stop", "cave" ->
            Activity(ActivityKind.QUARRY, place = if (step?.action is Action.GoToQuarry) OFF_TO_QUARRY else "")

        else -> Activity(ActivityKind.SHOPPING, place = dest.label)
    }
}

/**
 * Every AI neighbour of [state] at [clock]: where it is, whether it walks, and what it does. [steps] are today's
 * accepted actions ([NeighborStep]); [places] the village; [current] and [currentGrid] the map being shown (the village
 * or a building or the quarry), the only one [NeighbourUi.at] is set for. Neighbours inside a building show on its map
 * on a free tile near the counter, each its own. Deterministic.
 */
fun neighboursAt(
    state: GameState,
    steps: List<NeighborStep>,
    places: NeighbourPlaces,
    current: TiledMap,
    currentGrid: CollisionGrid,
    clock: Clock,
): List<NeighbourUi> {
    val neighbours = state.players.filter { it.isNeighbor }
    val targets = neighbours.mapIndexed { i, p -> targetsOf(state, p, i, steps.filter { it.playerId == p.id }) }

    // Who stands where: a neighbour's rank among those who ever use the same spot (the first gets the spot itself).
    fun rankOf(index: Int, dest: Dest): Int =
        (0 until index).count { other -> targets[other].any { it.dest.spotKey == dest.spotKey } }
    return neighbours.mapIndexed { index, player ->
        val rank = { dest: Dest -> rankOf(index, dest) }
        val at = resolve(places, targets[index], rank, clock.minutes, index)
        val dest = at.dest
        val walking = at.walk != null
        var mapId: String? = null
        var point: PixelPoint? = null
        var facing = restFacing(dest)
        val village = places.village
        when {
            at.walk != null -> {
                mapId = village.id
                val (path, fraction) = at.walk
                val (p, f) = along(village, checkNotNull(at.from), path, fraction)
                facing = f
                if (current.id == village.id) point = p
            }

            dest.hidden -> Unit

            dest.room != null -> {
                mapId = dest.room
                if (current.id == dest.room) {
                    val spots = places.spotsIn(current, currentGrid)
                    spots.getOrNull(rank(dest) % max(spots.size, 1))?.let {
                        point = PixelPoint(
                            it.x * current.tileWidth + current.tileWidth / 2,
                            it.y * current.tileHeight + current.tileHeight / 2,
                        )
                    }
                }
            }

            else -> {
                mapId = village.id
                if (current.id == village.id) {
                    point = at.at?.let {
                        PixelPoint(
                            it.x * village.tileWidth + village.tileWidth / 2,
                            it.y * village.tileHeight + village.tileHeight / 2,
                        )
                    }
                }
            }
        }
        NeighbourUi(
            playerId = player.id,
            name = player.name,
            role = player.role,
            index = index,
            place = dest.key,
            mapId = mapId,
            at = point,
            facing = facing,
            walking = walking,
            activity = activityOf(dest, at.step, clock.minutes, walking),
        )
    }
}

/** A neighbour's role in a word: "Vendor". */
fun Role?.neighbourRole(): String = this?.name?.lowercase()?.replaceFirstChar { it.uppercase() } ?: "Neighbour"

/**
 * What a neighbour says it is doing, at most [NEIGHBOUR_LINE_MAX] characters, English: "Selling tilapia today, ₱38 a
 * kg" (its first stall listing, priced as the stall sheet prices a tier), "Fishing at the pond", "On a porter shift
 * until 09:00", "Buying at the market", "Feeding my animals", "Heading home", "Off to the quarry".
 */
fun neighbourLine(state: GameState, neighbour: NeighbourUi): String {
    val activity = neighbour.activity
    return when (activity.kind) {
        ActivityKind.SELLING -> state.players.firstOrNull {
            it.id == neighbour.playerId
        }?.let { sellingLine(state, it) }
            ?: "Minding my stall"

        ActivityKind.FISHING -> when (activity.spot) {
            FishingSpot.POND -> "Fishing at the pond"
            FishingSpot.RIVER -> "Fishing at the river"
            else -> "Fishing off the pier"
        }

        ActivityKind.SHIFT -> "On a ${activity.job.shiftName()} shift until ${activity.until}"

        ActivityKind.SHOPPING -> when (activity.place) {
            "the market" -> "Buying at the market"
            "the cooperative" -> "Busy at the cooperative"
            "the Hardware Store" -> "Shopping at the Hardware Store"
            "the Village Hall" -> "At the Village Hall"
            "the eatery" -> "Having a meal at the eatery"
            else -> "Running an errand"
        }

        ActivityKind.FIELD -> "Working the field"

        ActivityKind.ANIMALS -> "Feeding my animals"

        ActivityKind.TRAPS -> "Checking the crab traps"

        ActivityKind.SMELTING -> "Smelting ore at the forge"

        ActivityKind.JUNKSHOP -> "Selling ore at the junkshop"

        ActivityKind.QUARRY -> if (activity.place == OFF_TO_QUARRY) "Off to the quarry" else "Mining at the quarry"

        ActivityKind.WALKING -> "On my way to ${activity.place}"

        ActivityKind.HOME -> "Heading home"

        ActivityKind.IDLE -> "Taking a breather"
    }
}

/** [Activity.place] of a neighbour who has just taken the jeep: it is off to the quarry, not yet mining. */
private const val OFF_TO_QUARRY = "off"

/** Longest a [neighbourLine] runs. */
const val NEIGHBOUR_LINE_MAX = 70

private fun Job?.shiftName(): String = when (this) {
    Job.PORTER -> "porter"
    Job.CONSTRUCTION -> "construction"
    Job.DELIVERY -> "delivery"
    Job.CORNER_STORE -> "corner store"
    Job.WATCH_PATROL -> "watch patrol"
    Job.HEALTH_DESK -> "health desk"
    Job.RESTAURANT -> "restaurant"
    Job.REPAIR_SHOP -> "repair shop"
    Job.BARBER_SHOP -> "barber shop"
    null -> "side-job"
}

/** "Selling tilapia today, ₱38 a kg": the player's first stall listing at its tier's price (the stall sheet's). */
private fun sellingLine(state: GameState, player: Player): String {
    val listing = player.stall?.listings?.firstOrNull() ?: return "Minding my stall"
    val t = state.tunables
    val listed = player.stall?.listings.orEmpty().filter { it.itemId == listing.itemId }.sumOf { it.quantity }
    val price = (StallSales.referencePrice(t, listing.itemId, listed) * listing.tier.priceFactor(t)).roundToLong()
    val unit = if (Catalog.item(listing.itemId).unit == ItemUnit.KG) "kg" else "pc"
    return "Selling ${itemName(listing.itemId).lowercase()} today, ${pesos(price)} a $unit"
}

/** What the neighbour's talk box offers beside Bye. */
enum class NeighbourButton(val label: String) {
    /** The player holds an open board order: the phone's Market board app, on its Orders tab. */
    Orders("Their orders"),

    /** Only an open contract offer: a toast says where it is. */
    Offer("Their offer"),
}

/**
 * The neighbour's talk box (CTL-877): their engine [name], [role], today's [line] and the [button] to their open
 * order or offer, if any. [playerId] says who; the screen draws their look as the map does. Nothing goes to the engine.
 */
data class NeighbourTalkUi(
    val playerId: String,
    val index: Int,
    val name: String,
    val role: String,
    val line: String,
    val button: NeighbourButton?,
)

/** The talk box for [neighbour], with the line it would say now; the order or offer button as [state]'s board has them. */
fun GameState.neighbourTalkUi(neighbour: NeighbourUi): NeighbourTalkUi {
    val orders = board.any { it.playerId == neighbour.playerId }
    val offers = contracts.any { it.offeredBy == neighbour.playerId && !it.signed }
    val offer = contracts.firstOrNull { it.offeredBy == neighbour.playerId && !it.signed }
    val base = neighbourLine(this, neighbour)
    val line = if (!orders &&
        offer != null
    ) {
        offerLine(base, offer.side, offer.itemId, offer.kgPerDay, offer.price)
    } else {
        base
    }
    return NeighbourTalkUi(
        playerId = neighbour.playerId,
        index = neighbour.index,
        name = neighbour.name,
        role = neighbour.role.neighbourRole(),
        line = line,
        button = when {
            orders -> NeighbourButton.Orders
            offers -> NeighbourButton.Offer
            else -> null
        },
    )
}

/** The line when the neighbour only has a contract offer: kept within [NEIGHBOUR_LINE_MAX] by dropping the activity. */
private fun offerLine(base: String, side: OrderSide, itemId: String, kgPerDay: Long, price: Long): String {
    val verb = if (side == OrderSide.BUY) "Want" else "Can deliver"
    val offer = "$verb $kgPerDay kg ${itemName(itemId).lowercase()} a day at ${pesos(price)}"
    val both = "$base. $offer"
    return if (both.length <= NEIGHBOUR_LINE_MAX) both else offer
}

/** An interactable's `use` for a neighbour in reach (synthesised from the people drawn, never in a .tmj). */
internal const val NEIGHBOUR = "neighbour"

/** The property naming the player on a [NEIGHBOUR] interactable. */
internal const val NEIGHBOUR_PROPERTY = "neighbour"

/** The neighbour's player id on a [NEIGHBOUR] interactable, or null for any other. */
val Interactable.neighbourId: String?
    get() = if (kind == NEIGHBOUR) properties[NEIGHBOUR_PROPERTY] else null

/** A one-tile [NEIGHBOUR] interactable under each neighbour drawn on this map: what [inReach] sees of them (Talk). */
internal fun TiledMap.neighbourThings(neighbours: List<NeighbourUi>): List<Interactable> = neighbours.mapNotNull { n ->
    val at = n.at ?: return@mapNotNull null
    Interactable(
        id = NEIGHBOUR_ID_BASE + n.index,
        name = n.name,
        kind = NEIGHBOUR,
        rect = rectOf(tileAt(at)),
        properties = mapOf(NEIGHBOUR_PROPERTY to n.playerId, "use" to NEIGHBOUR),
    )
}

/** The neighbour drawn on [tile], if any. */
internal fun TiledMap.neighbourAt(neighbours: List<NeighbourUi>, tile: Tile): NeighbourUi? =
    neighbours.firstOrNull { n -> n.at?.let { tileAt(it) } == tile }

/** Synthesised ids, clear of the map objects' and the villagers' (Villagers.kt). */
private const val NEIGHBOUR_ID_BASE = 2_000_000
