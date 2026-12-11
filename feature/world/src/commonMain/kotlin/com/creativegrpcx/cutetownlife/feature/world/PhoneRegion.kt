package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.render.PixelPoint
import com.creativegrpcx.cutetownlife.core.render.PixelRect
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Route
import com.creativegrpcx.cutetownlife.core.sim.TownProject
import com.creativegrpcx.cutetownlife.core.sim.projectProgress
import com.creativegrpcx.cutetownlife.core.sim.routeFare
import com.creativegrpcx.cutetownlife.core.sim.routeMinutes
import com.creativegrpcx.cutetownlife.core.sim.routeMissing
import com.creativegrpcx.cutetownlife.core.sim.routeOpen
import com.creativegrpcx.cutetownlife.core.sim.routeSpec
import com.creativegrpcx.cutetownlife.core.ui.COUNCIL_PICKS
import com.creativegrpcx.cutetownlife.core.ui.LATER_UPDATE
import com.creativegrpcx.cutetownlife.core.ui.MAP_LATER
import com.creativegrpcx.cutetownlife.core.ui.REGION_HINT
import com.creativegrpcx.cutetownlife.core.ui.REGION_VILLAGE
import com.creativegrpcx.cutetownlife.core.ui.ROUTE_PROJECT_NOT_STARTED
import com.creativegrpcx.cutetownlife.core.ui.TRAVEL_FROM_STOP
import com.creativegrpcx.cutetownlife.core.ui.YOU_ARE_HERE
import com.creativegrpcx.cutetownlife.core.ui.dayLabel
import com.creativegrpcx.cutetownlife.core.ui.pesos
import com.creativegrpcx.cutetownlife.core.ui.ridesLine
import com.creativegrpcx.cutetownlife.core.ui.routeClosedTitle
import com.creativegrpcx.cutetownlife.core.ui.routeOpensWithLine
import com.creativegrpcx.cutetownlife.core.ui.routeProjectLine
import com.creativegrpcx.cutetownlife.core.ui.routeTripLine
import com.creativegrpcx.cutetownlife.core.ui.title
import com.creativegrpcx.cutetownlife.core.ui.whoIsAtLine

/** The Map app's two views (CTL-1000): the walkable village (the default) and the region around it. */
enum class MapTab(val label: String) { Village("Village"), Region("Region") }

/** A place on the region map: the village (no route) or a place a route leads to. */
enum class RegionPlace(val route: Route?) {
    VILLAGE(null),
    COAST(Route.COAST),
    QUARRY(Route.QUARRY),
    CITY(Route.CITY),
    ISLAND(Route.ISLAND),
    ;

    val title: String get() = route?.title() ?: REGION_VILLAGE

    companion object {
        fun of(route: Route?): RegionPlace = entries.first { it.route == route }
    }
}

/** How the region map colours a shape (flat colours until the region has art, D-1501's placeholders). */
enum class RegionKind { Village, Town, Hills, Shore, Island }

/**
 * A place on the region map: its [rect] in [REGION_WIDTH] x [REGION_HEIGHT] units, [open] (closed ones are faded) and
 * its chip's [label] ("Quarry", "Coast · Opens with the fishing pier", "Village · You are here").
 */
data class RegionPlaceUi(
    val place: RegionPlace,
    val rect: PixelRect,
    val kind: RegionKind,
    val open: Boolean,
    val label: String,
)

/** A road (or, [boat], the boat's way) from [from] to [to] on the region map. */
data class RegionRoad(val from: PixelPoint, val to: PixelPoint, val boat: Boolean = false)

/**
 * A selected place's card: [title] ("Quarry · 40 min by jeep · ₱25", "Coast · opens with the fishing pier"), its
 * [lines], a running project's [progress] (0..1, null without one) and [who] is there on a server.
 */
data class RegionCard(
    val place: RegionPlace,
    val title: String,
    val lines: List<String>,
    val progress: Float? = null,
    val who: List<String> = emptyList(),
)

/**
 * The Map app's Region view (CTL-1000, D-1501): the sea, the [roads] and the [places] in flat shapes, [you] at your
 * place, the [selected] place's [card] or the [hint], and on a server [who] is where ("Kai is at the Quarry").
 */
data class RegionMap(
    val width: Int,
    val height: Int,
    val sea: PixelRect,
    val roads: List<RegionRoad>,
    val places: List<RegionPlaceUi>,
    val you: RegionPlace,
    val selected: RegionPlace?,
    val card: RegionCard?,
    val hint: String?,
    val who: List<String>,
)

internal const val REGION_WIDTH = 160
internal const val REGION_HEIGHT = 120

/** The region's layout (D-1501): the village in the middle, the city at the top, the quarry in the hills, the sea right. */
private val REGION_SEA = PixelRect(122, 0, 38, 120)
private val REGION_RECTS: Map<RegionPlace, PixelRect> = mapOf(
    RegionPlace.VILLAGE to PixelRect(60, 52, 36, 24),
    RegionPlace.CITY to PixelRect(56, 6, 44, 20),
    RegionPlace.QUARRY to PixelRect(8, 30, 34, 22),
    RegionPlace.COAST to PixelRect(104, 54, 18, 22),
    RegionPlace.ISLAND to PixelRect(138, 90, 16, 12),
)
private val REGION_ROADS = listOf(
    RegionRoad(PixelPoint(78, 52), PixelPoint(78, 26)),
    RegionRoad(PixelPoint(60, 60), PixelPoint(42, 44)),
    RegionRoad(PixelPoint(96, 64), PixelPoint(104, 64)),
    RegionRoad(PixelPoint(122, 70), PixelPoint(140, 92), boat = true),
)

private fun RegionPlace.kind(): RegionKind = when (this) {
    RegionPlace.VILLAGE -> RegionKind.Village
    RegionPlace.CITY -> RegionKind.Town
    RegionPlace.QUARRY -> RegionKind.Hills
    RegionPlace.COAST -> RegionKind.Shore
    RegionPlace.ISLAND -> RegionKind.Island
}

/** Where a map id lies on the region (CTL-1000): the quarry and the cave at the quarry, every other map (rooms too) the village. */
internal fun regionOf(mapId: String?): RegionPlace = when (mapId) {
    QUARRY_MAP, CAVE -> RegionPlace.QUARRY
    else -> RegionPlace.VILLAGE
}

/** A route's state on the region map: open, a later update, or closed with the projects it still needs. */
private fun GameState.isOpen(place: RegionPlace): Boolean = place.route?.let { routeOpen(it) } ?: true

/** "₱22,400 of ₱40,000", "building · done Dry 21", or "not started" for one project a closed place needs. */
private fun GameState.projectStatus(project: TownProject): Pair<String, Float?> {
    val running = projectProgress()?.takeIf { it.project == project }
        ?: return ROUTE_PROJECT_NOT_STARTED to null
    running.doneOn?.let { return "building · done ${GameDate(it).dayLabel}" to 1f }
    return "${pesos(running.funded)} of ${pesos(running.cost)}" to running.percent / PERCENT_F
}

private const val PERCENT_F = 100f

/** [place]'s card (no [who]): the way there when open, the projects it waits for when closed, or a later update. */
internal fun GameState.regionCard(place: RegionPlace, youAt: RegionPlace): RegionCard {
    val route = place.route
        ?: return RegionCard(
            place,
            if (youAt ==
                place
            ) {
                "$REGION_VILLAGE · $YOU_ARE_HERE"
            } else {
                REGION_VILLAGE
            },
            emptyList(),
        )
    val spec = tunables.routeSpec(route)
    val trip = routeTripLine(route, tunables.routeMinutes(route), routeFare(route), spec.mode)
    if (spec.laterUpdate) return RegionCard(place, trip, listOf(LATER_UPDATE))
    if (routeOpen(route)) {
        val rides = ridesLine(route, spec.mode, spec.firstRide, spec.lastRide)
        val more = when {
            youAt == place -> YOU_ARE_HERE
            route == Route.QUARRY -> TRAVEL_FROM_STOP
            else -> MAP_LATER
        }
        return RegionCard(place, trip, listOf(rides, more))
    }
    val missing = routeMissing(route)
    val statuses = missing.map { it to projectStatus(it) }
    return RegionCard(
        place = place,
        title = routeClosedTitle(route, missing),
        lines = statuses.map { (project, status) -> routeProjectLine(project, status.first) } + COUNCIL_PICKS,
        progress = statuses.firstNotNullOfOrNull { it.second.second },
    )
}

/**
 * The Region view for [player] at [youAt], [selected]'s card. [elsewhere] is each other player's map id on a server
 * (ServerInfo.spots), empty offline: who is where, by the players' names.
 */
internal fun GameState.regionMap(
    player: Player,
    youAt: RegionPlace,
    selected: RegionPlace?,
    elsewhere: Map<String, String> = emptyMap(),
): RegionMap {
    val at = elsewhere.filterKeys { it != player.id }.mapNotNull { (id, map) ->
        players.firstOrNull { it.id == id }?.let { it.name to regionOf(map) }
    }.sortedBy { it.first }
    val places = RegionPlace.entries.map { place ->
        val open = isOpen(place)
        val route = place.route
        val label = when {
            place == youAt -> "${place.title} · $YOU_ARE_HERE"
            route == null || open -> place.title
            tunables.routeSpec(route).laterUpdate -> "${place.title} · $LATER_UPDATE"
            else -> "${place.title} · ${routeOpensWithLine(routeMissing(route))}"
        }
        RegionPlaceUi(place, REGION_RECTS.getValue(place), place.kind(), open, label)
    }
    val card = selected?.let { place ->
        regionCard(place, youAt).copy(who = at.filter { it.second == place }.map { whoIsAtLine(it.first, place.route) })
    }
    return RegionMap(
        width = REGION_WIDTH,
        height = REGION_HEIGHT,
        sea = REGION_SEA,
        roads = REGION_ROADS,
        places = places,
        you = youAt,
        selected = card?.place,
        card = card,
        hint = if (card == null) REGION_HINT else null,
        who = at.map { whoIsAtLine(it.first, it.second.route) },
    )
}
