package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.render.Interactable
import com.creativegrpcx.cutetownlife.core.render.PixelPoint
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import com.creativegrpcx.cutetownlife.core.sim.Cost
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Rejection
import com.creativegrpcx.cutetownlife.core.sim.RequestKind
import com.creativegrpcx.cutetownlife.core.sim.fixRefusal
import com.creativegrpcx.cutetownlife.core.sim.requestsTakenBy

/*
 * Lost things on screen (CTL-960, D-1404): a FIND request's place is one of the village's `places`; its search spot is
 * the place's walkable tile nearest its centre (NeighbourPlaces.placeTile, the rule PLAYGROUND uses). While a FIND is
 * on the board the village map gets a one-tile `search` interactable there (never in the collision grid), whose verb
 * is Search.
 */

/** A search spot's interactable kind; its `place` property is the village place's name. */
internal const val SEARCH = "search"

/** The effect that plays on the spot when a thing is found (our art; a missing sprite draws nothing). */
internal const val FIND_FX = "FX/Sparkle"

/** Search spots' interactable ids, clear of the pet's and the children's. */
private const val SEARCH_ID_BASE = 1_950_000

/** The place of a search spot, or null. */
internal val Interactable.searchPlace: String? get() = if (kind == SEARCH) properties["place"] else null

/** The places of every FIND request on the board, taken or not, in the board's order. */
internal fun GameState.findPlaces(): List<String> =
    requests.filter { it.kind == RequestKind.FIND }.mapNotNull { it.place }.distinct()

/** One-tile `search` interactables on this map at [tiles] (place name -> tile). */
internal fun TiledMap.searchThings(tiles: Map<String, Tile>): List<Interactable> =
    tiles.entries.mapIndexed { i, (place, tile) ->
        Interactable(SEARCH_ID_BASE + i, place, SEARCH, rectOf(tile), mapOf("use" to SEARCH, "place" to place))
    }

/**
 * The context button at a search spot (CTL-960): **Search** at the place of a lost thing [player] took, Disabled with
 * why when too tired or too late; "Not taken" while the request is open, "Taken" when another player has it.
 */
internal fun GameState.findVerb(player: Player, place: String): InReach {
    val request = requests.firstOrNull { it.kind == RequestKind.FIND && it.place == place }
    val cost = Cost(tunables.drama.findMinutes, tunables.drama.findStamina)
    val blocked = when {
        request == null -> Blocked("Not taken", "Nobody lost anything here.")

        request.takenBy == null -> Blocked("Not taken", "Take ${requesterOf(request)} request at the jobs board first.")

        request.takenBy != player.id -> Blocked("Taken", "Someone else is looking here.")

        else -> when (tunables.fixRefusal(player, request, place)) {
            is Rejection.TooTired -> Blocked("Too tired", "Searching takes ${cost.stamina} stamina.")

            is Rejection.TooLate -> Blocked(
                "Too late",
                "Searching takes ${minutesLabel(cost.minutes)}; it's too late today.",
            )

            else -> null
        }
    }
    return InReach(Verb.Search, blocked = blocked, cost = costLabel(cost))
}

/** The search spots' centres for the Map app: the places of the lost things [player] took, at their [tiles]. */
internal fun GameState.findMarks(player: Player, village: TiledMap, tiles: (String) -> Tile?): List<PixelPoint> =
    requestsTakenBy(player.id).filter { it.kind == RequestKind.FIND }.mapNotNull { it.place }.distinct()
        .mapNotNull(tiles).map {
            val r = village.rectOf(it)
            PixelPoint(r.x + r.w / 2, r.y + r.h / 2)
        }
