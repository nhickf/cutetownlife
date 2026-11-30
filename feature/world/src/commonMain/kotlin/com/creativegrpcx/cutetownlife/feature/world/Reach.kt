package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.render.Door
import com.creativegrpcx.cutetownlife.core.render.Interactable
import com.creativegrpcx.cutetownlife.core.render.PixelRect
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.render.TiledMap

/** From this time the house door offers Sleep instead of Enter (CTL-506). */
val SLEEP_AT_DOOR_FROM: Clock = Clock.at(18, 0)

/** What the context button does with the thing in reach. Open and Use don't act yet. */
enum class Verb(val label: String) {
    Sleep("Sleep"),
    Enter("Enter"),
    Open("Open"),
    Shop("Shop"),

    /** Your market stall: the stall sheet (CTL-604). */
    Stall("Stall"),
    Use("Use"),
    Plant("Plant"),
    Water("Water"),
    Harvest("Harvest"),

    /** An early harvest while a typhoon is announced (Design Review B8). */
    PickEarly("Pick early"),

    /** Cast at a fishing spot (D-1101): the timing bar follows. */
    Fish("Fish"),

    /** The crab traps on the river bank (D-1101). */
    Traps("Traps"),

    /** While a cast's bar runs: stop the marker (D-1101). */
    ReelIn("Reel in"),
}

/** Why the context button can't act (D-603): [label] on the button, [detail] in the Warning toast a tap shows. */
data class Blocked(val label: String, val detail: String)

/**
 * The thing in reach of the player and what the context button does with it: an [interactable] (a plot when [plot]
 * is set, the index into the player's plots) or a [door]. [blocked] says why it can't happen now (the button is
 * Disabled and the cursor red); [cost] is the action's time and stamina ("5 min · 3 stamina").
 */
data class InReach(
    val verb: Verb,
    val interactable: Interactable? = null,
    val door: Door? = null,
    val plot: Int? = null,
    val blocked: Blocked? = null,
    val cost: String? = null,
)

/**
 * The interactable (not a plot) or door nearest the player's [tile] (its centre to the thing's nearest edge) among
 * those touching it or the 8 tiles around it, and its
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
    // Plots have their own reach and verbs (plotInReach).
    val things = map.interactables.filter { it.kind != PLOT && it.rect.intersects(reach) }.map { thing ->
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
    STALL -> Verb.Stall
    FISH -> Verb.Fish
    TRAPS -> Verb.Traps
    else -> Verb.Use
}
