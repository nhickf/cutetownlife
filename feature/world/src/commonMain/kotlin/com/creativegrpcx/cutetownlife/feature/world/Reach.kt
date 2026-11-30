package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.render.Door
import com.creativegrpcx.cutetownlife.core.render.Interactable
import com.creativegrpcx.cutetownlife.core.render.PixelRect
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.render.TiledMap

/** From this time the house door offers Sleep instead of Enter (CTL-506). */
val SLEEP_AT_DOOR_FROM: Clock = Clock.at(18, 0)

/** What the context button does with the thing in reach. Only [Sleep] and [Enter] act so far. */
enum class Verb(val label: String) {
    Sleep("Sleep"),
    Enter("Enter"),
    Open("Open"),
    Shop("Shop"),
    Use("Use"),
}

/** The thing in reach of the player and what the context button does with it: an [interactable] or a [door]. */
data class InReach(val verb: Verb, val interactable: Interactable? = null, val door: Door? = null)

/**
 * The interactable or door nearest the player's [tile] (its centre to the thing's nearest edge) among those touching
 * it or the 8 tiles around it, and its
 * verb at [clock]: a bed is Sleep, your house's door is Sleep from [SLEEP_AT_DOOR_FROM] and Enter before, other
 * doors Enter. Null when nothing is in reach.
 */
fun inReach(map: TiledMap, tile: Tile, clock: Clock): InReach? {
    val reach = PixelRect(
        (tile.x - 1) * map.tileWidth,
        (tile.y - 1) * map.tileHeight,
        3 * map.tileWidth,
        3 * map.tileHeight,
    )
    val cx = tile.x * map.tileWidth + map.tileWidth / 2
    val cy = tile.y * map.tileHeight + map.tileHeight / 2
    // To the rectangle's nearest edge, not its centre: a wide bed is as near as the chest you stand beside.
    val distance = { r: PixelRect ->
        val dx = maxOf(r.x - cx, 0, cx - (r.right - 1))
        val dy = maxOf(r.y - cy, 0, cy - (r.bottom - 1))
        dx * dx + dy * dy
    }
    val things = map.interactables.filter { it.rect.intersects(reach) }.map { thing ->
        distance(thing.rect) to InReach(verbOf(thing.kind), interactable = thing)
    }
    val doors = map.doors.filter { it.rect.intersects(reach) }.map { door ->
        val home = door.targetMap.startsWith(HOUSE_MAP_PREFIX)
        distance(door.rect) to InReach(if (home && clock >= SLEEP_AT_DOOR_FROM) Verb.Sleep else Verb.Enter, door = door)
    }
    // Ties go to things before doors, then the map's order; minBy keeps the first of equals.
    return (things + doors).minByOrNull { it.first }?.second
}

/** Maps whose id starts with this are your house (house-1, house-2, ...). */
internal const val HOUSE_MAP_PREFIX = "house-"

private fun verbOf(kind: String): Verb = when (kind) {
    "sleep" -> Verb.Sleep
    "storage" -> Verb.Open
    "shop" -> Verb.Shop
    else -> Verb.Use
}
