package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.render.Interactable
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.render.TiledMap

/** An interactable's `use` for a standing villager (synthesised from the people on the map, never in a .tmj). */
internal const val VILLAGER = "villager"

/** The property naming the villager on a [VILLAGER] interactable. */
internal const val VILLAGER_PROPERTY = "villager"

/** The villager a [VILLAGER] interactable is, or null for any other. */
val Interactable.villagerId: String?
    get() = if (kind == VILLAGER) properties[VILLAGER_PROPERTY] else null

/**
 * The villagers on [map] outside a counter (CTL-878): every scheduled villager drawn there now ([villagersAt]: at
 * Pilar's fountain, Ramon's forge, Joel's junkshop, the plaza, lunch in the eatery, or walking between them), from the
 * named look of their id (a placeholder box without it). Behind a counter they are [clerksOn]'s. They don't block
 * walking (the tile under them stays open, as a clerk's).
 */
fun standingOn(map: TiledMap, villagers: List<VillagerUi>): List<ClerkUi> = villagers
    .filter { it.mapId == map.id && !it.atCounter }
    .mapNotNull { v ->
        v.at?.let {
            ClerkUi(v.name, v.villagerId, it, v.villagerId, standing = true, facing = v.facing, walking = v.walking)
        }
    }

/** A one-tile [VILLAGER] interactable at each standing person's spawn: what [inReach] sees of them. */
internal fun TiledMap.villagerThings(people: List<ClerkUi>): List<Interactable> = people.filter { it.standing }
    .mapIndexed { index, person ->
        val tile = tileAt(person.at)
        Interactable(
            id = VILLAGER_ID_BASE + index,
            name = person.name,
            kind = VILLAGER,
            rect = rectOf(tile),
            properties = mapOf(VILLAGER_PROPERTY to person.villagerId, "use" to VILLAGER),
        )
    }

/** The standing person on [tile], if any. */
internal fun TiledMap.villagerAt(people: List<ClerkUi>, tile: Tile): ClerkUi? =
    people.firstOrNull { it.standing && tileAt(it.at) == tile }

/** Synthesised interactables take ids from here, clear of any map object's. */
private const val VILLAGER_ID_BASE = 1_000_000
