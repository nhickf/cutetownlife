package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.render.CollisionGrid
import com.creativegrpcx.cutetownlife.core.render.PixelPoint
import com.creativegrpcx.cutetownlife.core.render.PixelRect
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.RequestKind
import com.creativegrpcx.cutetownlife.core.sim.marketClosedByStorm
import com.creativegrpcx.cutetownlife.core.sim.requestsTakenBy
import kotlin.math.abs

/** How the Map app (CTL-820) colours a place: water, a field, open ground, woods, a building. */
enum class PlaceKind { Water, Field, Open, Woods, Wood, Building }

/** A place on the Map app: its [name] and [rect] in map pixels (the map's `places` layer), drawn as its [kind]. */
data class MapPlaceUi(val name: String, val rect: PixelRect, val kind: PlaceKind)

/**
 * A tapped place's card: [title] "Market · open 5:00 to 10:00" (or "Closed now · opens 5:00"; only the name for a
 * place without hours), the [walk] from you ("12 min walk"; null when you are away from the village or it can't be
 * reached) and, for the plaza, the [stalls] line.
 */
data class PlaceCard(
    val name: String,
    val title: String,
    val walk: String?,
    val stalls: String? = null,
    val rent: String? = null,
)

/**
 * The Map app (CTL-820, D-202): the village drawn small ([width] x [height] map pixels, the [places] coloured by
 * kind, the [blocks] (buildings, walls) over them), [you] at the player's tile (null away from the village), the
 * [selected] place and its [card], or the [hint].
 */
data class PhoneMap(
    val width: Int,
    val height: Int,
    val places: List<MapPlaceUi>,
    val blocks: List<PixelRect>,
    val you: PixelPoint?,
    /** The centres of the fix spots whose request you took (CTL-892): the request mark, or a dot. */
    val fixMarks: List<PixelPoint>,
    val selected: String?,
    val card: PlaceCard?,
    val hint: String?,
    /** The view shown (CTL-1000): the village (default) or the region. */
    val tab: MapTab = MapTab.Village,
    /** The Region view, only while [tab] is [MapTab.Region]. */
    val region: RegionMap? = null,
)

internal const val MAP_HINT = "Tap a place for its hours."

/** The village places whose hours are a counter's (the cooperative: its two counters keep the same hours). */
private val PLACE_COUNTERS = mapOf(
    "Market" to Counter.WHOLESALE_MARKET,
    "Hardware Store" to Counter.HARDWARE_STORE,
    "Eatery" to Counter.EATERY,
    "Cooperative" to Counter.COOP_BANK,
)

/** The place whose card tells the stalls (the market stalls stand on it). */
internal const val PLAZA = "Plaza"

/** How a place is drawn, from its name (placeholder colours until the map has art of its own). */
internal fun placeKind(name: String): PlaceKind = when {
    name in setOf("River", "Pond", "Sea", "Beach") -> PlaceKind.Water
    name == "Your farm" -> PlaceKind.Field
    name in setOf("Plaza", "Playground") -> PlaceKind.Open
    name == "Forest" -> PlaceKind.Woods
    name in setOf("Bridge", "Fishing dock") -> PlaceKind.Wood
    else -> PlaceKind.Building
}

/** "5:00": a clock as the phone prints it, no leading zero. */
internal fun Clock.short(): String = "$hour:${minute.toString().padStart(2, '0')}"

private fun GameState.opens(counter: Counter): Clock = when (counter) {
    Counter.WHOLESALE_MARKET -> Clock.DAY_START
    Counter.HARDWARE_STORE -> tunables.hardwareOpens
    Counter.EATERY -> tunables.eating.eateryOpens
    Counter.COOP_ANIMALS, Counter.COOP_BANK -> tunables.cooperativeOpens
}

private fun GameState.closes(counter: Counter): Clock = when (counter) {
    Counter.WHOLESALE_MARKET -> tunables.wholesaleCloses
    Counter.HARDWARE_STORE -> tunables.hardwareCloses
    Counter.EATERY -> tunables.eating.eateryCloses
    Counter.COOP_ANIMALS, Counter.COOP_BANK -> tunables.cooperativeCloses
}

/**
 * Where the player stands on the [village] map: their [tile] on it, or, in a room, the village side of the room's
 * door (`target_spawn` of the door back to the village); null where no door leads back (the quarry, the cave).
 */
internal fun youOnVillage(village: TiledMap, current: TiledMap?, tile: Tile?): Tile? = when {
    current == null || tile == null -> null

    current.id == village.id -> tile

    else -> current.doors.firstOrNull { it.targetMap == village.id }
        ?.let { village.spawns[it.targetSpawn] }
        ?.let { village.tileAt(it) }
}

/**
 * The walk in minutes from [from] to [place] on the village's [grid], at the world's pace ([TILES_PER_WALK_MINUTE]
 * tiles a minute, rounded up): to a door inside the place when it has one, else the walkable tile in it (or next to
 * it) nearest to you. 0 when you are in it; null when no path gets there.
 */
internal fun walkMinutes(map: TiledMap, grid: CollisionGrid, from: Tile, place: PixelRect): Int? {
    val inside = { t: Tile -> map.rectOf(t).intersects(place) }
    if (inside(from)) return 0
    val x0 = place.x.floorDiv(map.tileWidth)
    val y0 = place.y.floorDiv(map.tileHeight)
    val x1 = (place.right - 1).floorDiv(map.tileWidth)
    val y1 = (place.bottom - 1).floorDiv(map.tileHeight)
    val distance = { t: Tile -> abs(t.x - from.x) + abs(t.y - from.y) }
    val ring = (y0 - 1..y1 + 1).flatMap { y -> (x0 - 1..x1 + 1).map { x -> Tile(x, y) } }
        .filter { it.x in 0 until grid.width && it.y in 0 until grid.height }
    val doors = ring.filter { inside(it) && grid.doorAt(it) != null }
    val goals = doors.ifEmpty {
        ring.filter { inside(it) && grid.isWalkable(it) }.ifEmpty { ring.filter { grid.isWalkable(it) } }
    }.sortedWith(compareBy(distance, Tile::y, Tile::x))
    // The nearest few goals by straight distance: the first that a path reaches.
    for (goal in goals.take(MAX_GOALS)) {
        val path = findPath(grid, from, goal) ?: continue
        return (path.size + TILES_PER_WALK_MINUTE - 1) / TILES_PER_WALK_MINUTE
    }
    return null
}

private const val MAX_GOALS = 8

/** "Market · open 5:00 to 10:00", "Market · Closed now · opens 5:00 tomorrow", or the name alone (no hours). */
internal fun GameState.placeTitle(name: String, clock: Clock): String {
    val counter = PLACE_COUNTERS[name] ?: return name
    if (isOpen(counter, clock)) return "$name · open ${opens(counter).short()} to ${closes(counter).short()}"
    if (counter == Counter.WHOLESALE_MARKET && marketClosedByStorm) return "$name · Closed today · storm"
    val day = if (clock < opens(counter)) "" else " tomorrow"
    return "$name · Closed now · opens ${opens(counter).short()}$day"
}

/**
 * The plaza's line from the engine's stalls: while buyers come (the first wave's start to the last one's end), how
 * many players' stalls show goods; else when buyers come again.
 */
internal fun GameState.stallsLine(clock: Clock): String {
    val waves = tunables.buyerWaves
    val start = waves.minOf { it.start }
    val end = waves.maxOf { it.end }
    if (marketClosedByStorm) return "Stalls shut today · storm"
    if (clock < start || clock >= end) {
        val day = if (clock < start) "" else " tomorrow"
        return "Stalls closed now · buyers from ${start.short()}$day"
    }
    val open = players.count { p -> p.stall?.listings?.any { it.quantity > 0 } == true }
    return when (open) {
        0 -> "No stalls open now"
        1 -> "1 stall open now"
        else -> "$open stalls open now"
    }
}

/**
 * The Map app for [player] on the [village] map ([you]: their tile there, or null), with [selected]'s card. Lost things
 * you took are marked at their [searchTile] like fix spots (CTL-960).
 */
internal fun GameState.phoneMap(
    player: Player,
    village: TiledMap,
    grid: CollisionGrid,
    you: Tile?,
    selected: String?,
    searchTile: (String) -> Tile? = { null },
): PhoneMap {
    val place = selected?.let { village.places[it] }
    val card = place?.let {
        val minutes = you?.let { from -> walkMinutes(village, grid, from, it) }
        PlaceCard(
            name = selected,
            title = placeTitle(selected, player.clock),
            walk = minutes?.let { m -> if (m == 0) "You're here" else "$m min walk" },
            stalls = if (selected == PLAZA) stallsLine(player.clock) else null,
            rent = if (selected == PLAZA) stallRentLine() else null,
        )
    }
    return PhoneMap(
        width = village.pixelWidth,
        height = village.pixelHeight,
        places = village.places.map { (name, rect) -> MapPlaceUi(name, rect, placeKind(name)) },
        blocks = village.collision,
        fixMarks = fixMarks(player, village) + findMarks(player, village, searchTile),
        you = you?.let { village.rectOf(it) }?.let { PixelPoint(it.x + it.w / 2, it.y + it.h / 2) },
        selected = card?.name,
        card = card,
        hint = if (card == null) MAP_HINT else null,
    )
}

/** The centres of the village's fix spots whose request [player] took (CTL-892); open or others' ones aren't marked. */
internal fun GameState.fixMarks(player: Player, village: TiledMap): List<PixelPoint> {
    val mine = requestsTakenBy(player.id).filter { it.kind == RequestKind.FIX }.mapNotNull { it.place }.toSet()
    return village.interactables.filter { it.fixSpot in mine }.map {
        PixelPoint(it.rect.x + it.rect.w / 2, it.rect.y + it.rect.h / 2)
    }
}
