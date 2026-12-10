package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.render.CollisionGrid
import com.creativegrpcx.cutetownlife.core.render.PixelPoint
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import com.creativegrpcx.cutetownlife.core.render.onGround
import com.creativegrpcx.cutetownlife.core.sim.StormStrength
import com.creativegrpcx.cutetownlife.core.sim.Weather
import kotlin.math.abs

/** The two village pets. */
enum class PetKind(val awake: String, val asleep: String) {
    CAT("Pet/Cat", "Life/Cat asleep"),
    DOG("Pet/Dog", "Life/Dog asleep"),
}

/** A pet: its [bed] tile, where it is [at] while awake, and whether it sleeps on the bed now. */
data class PetSpot(val kind: PetKind, val bed: Tile, val at: Tile, val asleep: Boolean)

/** The road the tricycle drives: map [row] (its bottom edge is where the wheels are) and its [phaseMs] in the cycle. */
data class TricycleRoad(val row: Int, val phaseMs: Int)

/**
 * The little life drawn over the world (CTL-879), with no engine state: everything is picked from the world seed, the
 * day and the map, so the same town on the same day has the same life. Every spot is open ground (walkable, no door,
 * nothing to use, no plot); the layer only draws and never blocks a tile. [night] is from 18:00 on, [tinted] says the
 * layer draws the night tint itself (not on typhoon days: the weather's tint is already there), [seed] is the day's
 * hash for animation phases. [windows] are map px.
 */
data class AmbientLife(
    val night: Boolean,
    val birds: List<Tile> = emptyList(),
    val pets: List<PetSpot> = emptyList(),
    val chickens: List<Tile> = emptyList(),
    val butterflies: List<Tile> = emptyList(),
    val fireflies: List<Tile> = emptyList(),
    val windows: List<PixelPoint> = emptyList(),
    val tricycle: TricycleRoad? = null,
    val tinted: Boolean = false,
    val seed: Int = 0,
)

/**
 * The ambient life on [map] for [worldSeed] and [day] at [clock], or null indoors (a room) and in the cave. Each kind
 * is picked from its own hash stream, so the weather only switches kinds on and off and never moves them. The quarry
 * gets birds and butterflies; the village everything.
 */
internal fun ambientLife(
    map: TiledMap,
    grid: CollisionGrid,
    worldSeed: Int,
    day: Int,
    clock: Clock,
    weather: Weather,
    storm: StormStrength?,
    inCave: Boolean,
): AmbientLife? {
    if (map.id !in OUTDOOR_MAPS || inCave) return null
    val village = map.id == WorldViewModel.VILLAGE
    val hour = clock.hour
    val night = clock.isAfterMidnight || hour >= NIGHT_FROM_HOUR
    val daytime = !night && hour >= DAY_FROM_HOUR
    val rain = weather == Weather.RAIN
    val clear = !rain && storm == null
    val seed = (worldSeed.toLong() * DAY_MIX + day).hashCode()
    val open = openTiles(map, grid)
    fun stream(salt: Int) = SplitMix(seed.toLong() * 0x9E3779B97F4A7C15uL.toLong() + map.id.hashCode() + salt)
    fun pick(salt: Int, n: Int, from: List<Tile> = open): List<Tile> {
        if (from.isEmpty()) return emptyList()
        val hash = stream(salt)
        val picked = LinkedHashSet<Tile>()
        var tries = 0
        while (picked.size < n && tries++ < n * PICK_TRIES) picked += from[hash.nextIndex(from.size)]
        return picked.toList()
    }

    val birds = if (daytime && !rain && storm == null) pick(SALT_BIRDS, BIRDS) else emptyList()
    val butterflies = if (daytime && clear && hour in BUTTERFLY_HOURS) {
        pick(SALT_BUTTERFLIES, BUTTERFLIES)
    } else {
        emptyList()
    }
    val fireflies = if (village && night && clear) pick(SALT_FIREFLIES, FIREFLIES) else emptyList()
    val pets = if (village) petsOf(map, open, ::pick, daytime && clear) else emptyList()
    val chickens = if (village && daytime && storm == null) {
        map.interactables.firstOrNull { it.kind == COOP_USE }?.let { coop ->
            val centre = map.tileAt(PixelPoint(coop.rect.x + coop.rect.w / 2, coop.rect.y + coop.rect.h / 2))
            pick(SALT_CHICKENS, CHICKENS, open.filter { near(it, centre, CHICKEN_RADIUS) })
        }.orEmpty()
    } else {
        emptyList()
    }
    val windows = if (village && night) windowSpots(map) else emptyList()
    return AmbientLife(
        night = night,
        birds = birds,
        pets = pets,
        chickens = chickens,
        butterflies = butterflies,
        fireflies = fireflies,
        windows = windows,
        tricycle = if (village && hour in TRICYCLE_HOURS && storm == null) {
            tricycleRoad(map, grid)?.let { TricycleRoad(it, stream(SALT_TRICYCLE).nextIndex(TRICYCLE_PERIOD_MS)) }
        } else {
            null
        },
        tinted = night && (storm == null || storm == StormStrength.STORM),
        seed = seed,
    )
}

/**
 * Open ground: walkable, no door, nothing to use (a plot is an interactable too), and under no standing map sprite
 * (a roof, a tree's crown): the layer draws above the map, so a creature there would sit on the roof.
 */
internal fun openTiles(map: TiledMap, grid: CollisionGrid): List<Tile> {
    val standing = map.sprites.filter { !it.onGround }.map { it.rect }
    return buildList {
        for (y in 0 until map.height) {
            for (x in 0 until map.width) {
                val tile = Tile(x, y)
                val r = map.rectOf(tile)
                val centre = PixelPoint(r.x + r.w / 2, r.y + r.h / 2)
                if (grid.isWalkable(tile) && grid.doorAt(tile) == null && grid.interactableAt(tile) == null &&
                    standing.none { centre in it }
                ) {
                    add(tile)
                }
            }
        }
    }
}

private fun near(a: Tile, b: Tile, radius: Int): Boolean = abs(a.x - b.x) <= radius && abs(a.y - b.y) <= radius

/** The cat's bed by the house door, the dog's by Pilar's spot on the plaza; each awake on the plaza on a dry day. */
private fun petsOf(
    map: TiledMap,
    open: List<Tile>,
    pick: (Int, Int, List<Tile>) -> List<Tile>,
    awake: Boolean,
): List<PetSpot> {
    val plaza = map.places[PLAZA]
    val inPlaza = open.filter { tile ->
        val r = map.rectOf(tile)
        plaza != null && PixelPoint(r.x + r.w / 2, r.y + r.h / 2) in plaza
    }
    return listOf(
        Triple(PetKind.CAT, CAT_SPAWN, SALT_CAT),
        Triple(PetKind.DOG, DOG_SPAWN, SALT_DOG),
    ).mapNotNull { (kind, spawn, salt) ->
        val centre = map.spawns[spawn]?.let(map::tileAt) ?: return@mapNotNull null
        val bed = pick(salt, 1, open.filter { near(it, centre, PET_BED_RADIUS) }).firstOrNull()
            ?: return@mapNotNull null
        val roaming = pick(salt + 1, 1, inPlaza).firstOrNull()
        PetSpot(kind, bed, at = roaming ?: bed, asleep = !awake || roaming == null)
    }
}

/**
 * The main road: the rows that are walkable from edge to edge and cross a bridge walkway (the bridge is three tiles
 * wide), the middle one, which is the row the bridge's path runs along; null when there is none.
 */
internal fun tricycleRoad(map: TiledMap, grid: CollisionGrid): Int? {
    val rows = (0 until map.height).filter { y ->
        val row = map.rectOf(Tile(0, y))
        (0 until map.width).all { grid.isWalkable(Tile(it, y)) } &&
            map.walkways.any { it.kind == "bridge" && it.rect.y <= row.y && it.rect.bottom >= row.bottom }
    }
    return rows.getOrNull(rows.size / 2)
}

/**
 * Where lit windows glow after dark: two spots on each `house/` or `building/` sprite, as fractions of its width and
 * height from the top left. [WINDOW_SPOTS] is by sprite name; [DEFAULT_WINDOWS] (the pair at 0.3 and 0.7 of the
 * width, 0.62 down) is a guess to tune against the pack art.
 *
 * CTL-914: a studio map draws its buildings as tiles (no sprite), so a door outside every such sprite lights the
 * wall beside it instead: [DOOR_WINDOW_DX] art px to either side of the door's middle, [DOOR_WINDOW_DY] above its
 * top edge (also a guess to tune).
 */
internal fun windowSpots(map: TiledMap): List<PixelPoint> {
    val buildings = map.sprites.filter { it.sprite.startsWith("house/") || it.sprite.startsWith("building/") }
    val onSprites = buildings.flatMap { s ->
        (WINDOW_SPOTS[s.sprite] ?: DEFAULT_WINDOWS).map { (fx, fy) ->
            PixelPoint(s.rect.x + (s.rect.w * fx).toInt(), s.rect.y + (s.rect.h * fy).toInt())
        }
    }
    val byDoors = map.doors
        .filter { door -> buildings.none { it.rect.intersects(door.rect) } }
        .flatMap { door ->
            val mid = door.rect.x + door.rect.w / 2
            val y = door.rect.y - DOOR_WINDOW_DY
            listOf(PixelPoint(mid - DOOR_WINDOW_DX, y), PixelPoint(mid + DOOR_WINDOW_DX, y))
        }
    return onSprites + byDoors
}

internal const val DOOR_WINDOW_DX = 24
internal const val DOOR_WINDOW_DY = 8

/** Per sprite name, the window spots (fractions of its rect); none named yet. */
internal val WINDOW_SPOTS: Map<String, List<Pair<Float, Float>>> = emptyMap()
internal val DEFAULT_WINDOWS = listOf(0.3f to 0.62f, 0.7f to 0.62f)

/** Day is 05:00 to 17:59, night from 18:00 (and after midnight). */
internal const val DAY_FROM_HOUR = 5
internal const val NIGHT_FROM_HOUR = 18

/** How many of each, and the hours the rarer ones are about. */
internal const val BIRDS = 14
internal const val CHICKENS = 3
internal const val BUTTERFLIES = 8
internal const val FIREFLIES = 30
internal val BUTTERFLY_HOURS = 7..16
internal val TRICYCLE_HOURS = 6..19

/** The tricycle comes by every this many real ms, at this many art px a second. */
internal const val TRICYCLE_PERIOD_MS = 45_000
internal const val TRICYCLE_SPEED = 48

/** Birds flee when the player's feet are this close (art px), fly for [BIRD_FLIGHT_MS] and return after [BIRD_BACK_MS]. */
internal const val BIRD_SCARE_PX = 48
internal const val BIRD_FLIGHT_MS = 2_000L
internal const val BIRD_FLY_PX_PER_S = 60
internal const val BIRD_BACK_MS = 30_000L

/** Radii in tiles around the things the creatures keep to. */
internal const val CHICKEN_RADIUS = 3
internal const val PET_BED_RADIUS = 4

/** Map names and the sprites. */
internal const val COOP_USE = "coop"
internal const val CAT_SPAWN = "house-door"
internal const val DOG_SPAWN = "pilar"
internal const val PET_BED = "Furniture/Pet bed"
internal const val CHICKEN = "Life/Chicken"
internal const val BIRD = "Life/Bird"
internal const val BIRD_FLY = "Life/Bird fly"
internal const val BUTTERFLY = "Life/Butterfly"
internal const val FIREFLY = "Life/Firefly"
internal const val WINDOW_GLOW = "Life/Window glow"
internal const val TRICYCLE_SPRITE = "vehicle-tricycle-right"

private const val DAY_MIX = 1_000_003L
private const val PICK_TRIES = 12
private const val SALT_BIRDS = 11
private const val SALT_BUTTERFLIES = 23
private const val SALT_FIREFLIES = 37
private const val SALT_CHICKENS = 41
private const val SALT_TRICYCLE = 53
private const val SALT_CAT = 60
private const val SALT_DOG = 70
