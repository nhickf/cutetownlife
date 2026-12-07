package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.Villagers as Roster
import com.creativegrpcx.cutetownlife.core.render.Interactable
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import com.creativegrpcx.cutetownlife.core.sim.GameState

/**
 * When Grandma Pilar stands at her `pilar` spawn beside the plaza fountain (CTL-863): from 07:00 until 17:00, every
 * day. This is the ticket's schedule, not an engine number.
 */
val PILAR_FROM: Clock = Clock.at(7, 0)

/** Until when Grandma Pilar stands there (exclusive); see [PILAR_FROM]. */
val PILAR_UNTIL: Clock = Clock.at(17, 0)

/** An interactable's `use` for a standing villager (synthesised from the people on the map, never in a .tmj). */
internal const val VILLAGER = "villager"

/** The property naming the villager on a [VILLAGER] interactable. */
internal const val VILLAGER_PROPERTY = "villager"

/** The villager a [VILLAGER] interactable is, or null for any other. */
val Interactable.villagerId: String?
    get() = if (kind == VILLAGER) properties[VILLAGER_PROPERTY] else null

/** The map spawn a villager who stands outside a counter is at; its hours are [standsAt]. */
internal enum class Standing(val villagerId: String, val spawn: String) {
    PILAR("pilar", "pilar"),
    RAMON("ramon", "ramon"),
    JOEL("joel", "joel"),
    ;

    /**
     * Whether they stand at [clock]: Pilar 07:00-17:00 ([PILAR_FROM], [PILAR_UNTIL]), Ramon in the forge's engine
     * hours, Joel in the junkshop's (`clock >= opens && clock < closes`).
     */
    fun standsAt(state: GameState, clock: Clock): Boolean = when (this) {
        PILAR -> clock >= PILAR_FROM && clock < PILAR_UNTIL
        RAMON -> clock >= state.tunables.mining.blacksmithOpens && clock < state.tunables.mining.blacksmithCloses
        JOEL -> clock >= state.tunables.mining.junkshopOpens && clock < state.tunables.mining.junkshopCloses
    }
}

/**
 * The villagers standing on [map] at [clock] outside a counter: each at the spawn of their name while their hours
 * last, drawn from the named look of their id (a placeholder box without it). Outside their hours, or on a map
 * without the spawn, nobody stands there. They don't block walking (the tile under them stays open, as a clerk's).
 */
fun GameState.standingOn(map: TiledMap, clock: Clock): List<ClerkUi> = Standing.entries
    .filter { it.standsAt(this, clock) }
    .mapNotNull { who ->
        val villager = Roster.byId(who.villagerId) ?: return@mapNotNull null
        map.spawns[who.spawn]?.let { ClerkUi(villager.name, villager.id, it, villager.id, standing = true) }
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
