package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import kotlinx.serialization.Serializable

/**
 * The places beyond the village (CTL-1000, D-1501): each a separate area reached by a trip, opening with town
 * projects ([RouteSpec.needs]). Read only for now: the quarry trip stays [Action.GoToQuarry]; the coast, the city and
 * the island get their maps (and a travel action) in later updates.
 */
@Serializable
enum class Route {
    COAST,
    QUARRY,
    CITY,
    ISLAND,
}

/** How a route is travelled: the jeep from the village, or a boat (the island). */
@Serializable
enum class RouteMode { JEEP, BOAT }

/**
 * One route's terms (CTL-1000, [TownTunables.routes]): the projects it [needs] built, the trip's [minutes] and
 * [farePesos] each way (before inflation; null minutes or fare: the quarry's, [MiningTunables.tripMinutes] and
 * [MiningTunables.tripFare], so the trip and the map never disagree), its [mode], and [laterUpdate] for a place a
 * later update opens (never open now). Rides leave every [everyMinutes] from [firstRide] to [lastRide].
 */
@Serializable
data class RouteSpec(
    val needs: List<TownProject> = emptyList(),
    val minutes: Int? = null,
    val farePesos: Long? = null,
    val mode: RouteMode = RouteMode.JEEP,
    val laterUpdate: Boolean = false,
    val firstRide: Clock = Clock.at(6, 0),
    val lastRide: Clock = Clock.at(18, 0),
    val everyMinutes: Int = 60,
)

/** The routes' defaults (D-1501): the coast with the pier, the quarry with the road, the city with both shed and road. */
val DEFAULT_ROUTES: Map<Route, RouteSpec> = mapOf(
    Route.COAST to RouteSpec(needs = listOf(TownProject.FISHING_PIER), minutes = 30, farePesos = 20),
    Route.QUARRY to RouteSpec(needs = listOf(TownProject.QUARRY_ROAD)),
    Route.CITY to RouteSpec(
        needs = listOf(TownProject.WAITING_SHED, TownProject.QUARRY_ROAD),
        minutes = 60,
        farePesos = 30,
    ),
    Route.ISLAND to RouteSpec(minutes = 45, farePesos = 50, mode = RouteMode.BOAT, laterUpdate = true),
)

/** [route]'s terms; a route missing from [TownTunables.routes] is a later update. */
fun Tunables.routeSpec(route: Route): RouteSpec = government.town.routes[route] ?: RouteSpec(laterUpdate = true)

/** The trip's minutes each way: the spec's, or the quarry trip's ([MiningTunables.tripMinutes]). */
fun Tunables.routeMinutes(route: Route): Int = routeSpec(route).minutes ?: mining.tripMinutes

/** The fare each way today, after inflation: the spec's, or the quarry trip's ([MiningTunables.tripFare]). */
fun GameState.routeFare(route: Route): Long = inflated(tunables.routeSpec(route).farePesos ?: tunables.mining.tripFare)

/** The projects [route] still needs built, in the spec's order (empty once open or for a later update). */
fun GameState.routeMissing(route: Route): List<TownProject> = tunables.routeSpec(route).needs.filter { it !in projects }

/** Whether [route] is open: not a later update, and every project it needs is built. */
fun GameState.routeOpen(route: Route): Boolean = !tunables.routeSpec(route).laterUpdate && routeMissing(route).isEmpty()
