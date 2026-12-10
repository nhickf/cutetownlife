package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.render.Door
import com.creativegrpcx.cutetownlife.core.render.TiledMap

/**
 * Your house on D-804's ladder (CTL-828), as the village map draws it. The map's house object names the sprite of each
 * step (`sprite`, `upgraded_sprite`, `upgraded_sprite_2`) and its door the interior and, for upgrade 2, the door's x
 * (`upgraded_door_x_2`: house-3's door sits left of centre). The house grows in place: the same lot, centre and bottom
 * edge, so its collider is rebuilt to the new width.
 */
internal fun TiledMap.withHouse(level: Int): TiledMap {
    if (level <= 0) return this
    val spriteKey = if (level >= 2) "upgraded_sprite_2" else "upgraded_sprite"
    val mapKey = if (level >= 2) "upgraded_map_2" else "upgraded_map"
    val grownDoors = doors.map { door ->
        val target = door.properties[mapKey] ?: return@map door
        val x = if (level >= 2) door.properties["upgraded_door_x_2"]?.toIntOrNull() else null
        door.copy(targetMap = target, rect = x?.let { door.rect.copy(x = it) } ?: door.rect)
    }
    // CTL-914: a map drawn in the studio builds the house from pieces, with no house sprite to grow; the door still
    // leads to the bigger interior.
    val house = sprites.firstOrNull { spriteKey in it.properties } ?: return withDoors(grownDoors)
    val name = house.properties.getValue(spriteKey)
    val spriteWidth = HOUSE_SPRITE_WIDTHS[name] ?: house.rect.w
    val centre = house.rect.x * 2 + house.rect.w // twice the centre, so an odd width keeps its half pixel
    val grown = house.rect.copy(x = (centre - spriteWidth) / 2, w = spriteWidth)
    val old = house.rect
    val colliders = collision.map { rect ->
        // The house's collider spans its sprite's width and ends on its bottom edge.
        if (rect.x == old.x && rect.w == old.w &&
            rect.bottom == old.bottom
        ) {
            rect.copy(x = grown.x, w = grown.w)
        } else {
            rect
        }
    }
    return TiledMap(
        id = id,
        width = width,
        height = height,
        tileWidth = tileWidth,
        tileHeight = tileHeight,
        properties = properties,
        tilesets = tilesets,
        layers = layers,
        sprites = sprites.map { if (it === house) it.copy(sprite = name, rect = grown) else it },
        collision = colliders,
        doors = grownDoors,
        interactables = interactables,
        spawns = spawns,
        places = places,
        walkways = walkways,
    )
}

private fun TiledMap.withDoors(grown: List<Door>): TiledMap = TiledMap(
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
    doors = grown,
    interactables = interactables,
    spawns = spawns,
    places = places,
    walkways = walkways,
)

/** The house sprites' widths in art px (sprites.json; all 73 tall), so a grown house keeps its lot's centre. */
internal val HOUSE_SPRITE_WIDTHS = mapOf("house/player" to 63, "house/player-2" to 71, "house/player-3" to 94)

/** The house's interior at each step of D-804's ladder. */
internal fun homeMapOf(level: Int): String = when {
    level >= 2 -> "house-3"
    level == 1 -> "house-2"
    else -> "house-1"
}

/** The morning line after the builders finished an upgrade overnight (D-804). */
internal const val HOUSE_BUILT_LINE = "The builders finished overnight. Your house is bigger now."

/**
 * The morning after a house upgrade was bought ([built]): the card's first line says the builders finished, ahead of
 * the others, the lines still at most [MORNING_LINES].
 */
internal fun MorningCard.withHouseBuilt(built: Boolean): MorningCard =
    if (built) copy(today = (listOf(HOUSE_BUILT_LINE) + today).take(MORNING_LINES)) else this
