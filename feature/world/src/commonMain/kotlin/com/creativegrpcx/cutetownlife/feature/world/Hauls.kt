package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.render.Interactable
import com.creativegrpcx.cutetownlife.core.render.PixelPoint
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.HAUL_QUARRY
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Rejection
import com.creativegrpcx.cutetownlife.core.sim.Request
import com.creativegrpcx.cutetownlife.core.sim.RequestKind
import com.creativegrpcx.cutetownlife.core.sim.Tunables
import com.creativegrpcx.cutetownlife.core.sim.deliverRefusal
import com.creativegrpcx.cutetownlife.core.sim.haulCargoRefusal
import com.creativegrpcx.cutetownlife.core.sim.haulTripMinutes
import com.creativegrpcx.cutetownlife.core.sim.pickUpRefusal
import com.creativegrpcx.cutetownlife.core.sim.requestsTakenBy
import com.creativegrpcx.cutetownlife.core.sim.ridden
import com.creativegrpcx.cutetownlife.core.sim.vehicleSpec
import com.creativegrpcx.cutetownlife.core.ui.RIDE_A_VEHICLE
import com.creativegrpcx.cutetownlife.core.ui.RIDE_TO_HAUL
import com.creativegrpcx.cutetownlife.core.ui.cargoChip
import com.creativegrpcx.cutetownlife.core.ui.haulFitsLine
import com.creativegrpcx.cutetownlife.core.ui.haulLoadedLine
import com.creativegrpcx.cutetownlife.core.ui.haulNeedsCargo
import com.creativegrpcx.cutetownlife.core.ui.haulPlace
import com.creativegrpcx.cutetownlife.core.ui.notHereDetail
import com.creativegrpcx.cutetownlife.core.ui.tooSmallDetail

/*
 * Hauling on screen (CTL-1016, D-1503): a taken haul gets a one-tile `haul` interactable at the place it waits in
 * (until loaded) and then at the place it goes to: on the village map the place's walkable tile nearest its centre
 * (NeighbourPlaces.placeTile, as a lost thing's search spot), at the quarry the `arrive` spawn (where the jeep and the
 * road come in). Never in the collision grid. Its verb is Load, then Deliver.
 */

/** A haul spot's interactable kind; its `place` property is the haul's place (a village place's name or "quarry"). */
internal const val HAUL = "haul"

/** The quarry map's spawn a quarry haul is loaded at. */
internal const val HAUL_QUARRY_SPAWN = "arrive"

/** Haul spots' interactable ids, clear of the search spots' and the others. */
private const val HAUL_ID_BASE = 1_960_000

/** The place of a haul spot, or null. */
internal val Interactable.haulSpot: String? get() = if (kind == HAUL) properties["place"] else null

/** [player]'s taken haul, or null (the board holds at most one haul). */
internal fun GameState.myHaul(player: Player): Request? =
    requestsTakenBy(player.id).firstOrNull { it.kind == RequestKind.HAUL }

/** Where [player]'s haul is to be handled now: its from place until loaded, then its to place; null without one. */
internal fun GameState.haulStop(player: Player): String? = myHaul(player)?.let { if (it.pickedUp) it.to else it.place }

/** One-tile `haul` interactables on this map at [tiles] (place -> tile). */
internal fun TiledMap.haulThings(tiles: Map<String, Tile>): List<Interactable> =
    tiles.entries.mapIndexed { i, (place, tile) ->
        Interactable(HAUL_ID_BASE + i, place, HAUL, rectOf(tile), mapOf("use" to HAUL, "place" to place))
    }

/** The quarry's haul tile on [map] (the quarry map's [HAUL_QUARRY_SPAWN]), or null. */
internal fun quarryHaulTile(map: TiledMap): Tile? = map.spawns[HAUL_QUARRY_SPAWN]?.let(map::tileAt)

/**
 * The context button at a haul spot (CTL-1016): **Load** at the from place, then **Deliver** at the to place; Disabled
 * "Ride a vehicle" on foot, "Needs cargo" when the ridden vehicle holds less than the load (the toast says how much),
 * "Too late" past the day's end. Null when [place] isn't where [player]'s haul is handled now.
 */
internal fun GameState.haulVerb(player: Player, place: String): InReach? {
    val request = myHaul(player) ?: return null
    if (haulStop(player) != place) return null
    val t = tunables
    val loading = !request.pickedUp
    val refusal = if (loading) t.pickUpRefusal(player, request, place) else deliverRefusal(player, request, place)
    val blocked = when (refusal) {
        null -> null

        is Rejection.NotRiding -> Blocked("Ride a vehicle", RIDE_TO_HAUL)

        is Rejection.CargoTooSmall -> Blocked(
            "Needs cargo",
            player.ridden?.let { tooSmallDetail(request.count, it.kind, refusal.have) }
                ?: haulNeedsCargo(request.count),
        )

        is Rejection.NotHere -> Blocked("Not here", notHereDetail(refusal.villagerId))

        is Rejection.TooLate -> Blocked("Too late", "It's too late today to haul.")

        else -> Blocked("Not now", refusal.message())
    }
    val minutes = if (loading) t.requests.haulLoadMinutes else haulTripMinutes(player)
    return InReach(
        if (loading) Verb.Load else Verb.Deliver,
        blocked = blocked,
        cost = "${minutes.coerceAtLeast(1)} min",
    )
}

/** Whether the vehicle [player] rides holds [request]'s kg (CTL-1016's Fits my vehicle). */
internal fun Tunables.haulFits(player: Player, request: Request): Boolean = haulCargoRefusal(player, request) == null

/**
 * A haul card's cargo line (CTL-1016): loaded, "Loaded · deliver to Eatery"; riding, "Fits your tricycle (150 kg)" or
 * "Needs 120 kg of cargo"; on foot, "Ride a vehicle".
 */
internal fun Tunables.haulCargoLine(player: Player, request: Request): String {
    if (request.pickedUp && request.takenBy == player.id) return haulLoadedLine(request.to.orEmpty())
    val ridden = player.ridden ?: return RIDE_A_VEHICLE
    val cargo = vehicleSpec(ridden.kind)?.cargoKg ?: 0
    return if (cargo >= request.count) haulFitsLine(ridden.kind, cargo) else haulNeedsCargo(request.count)
}

/** The HUD's cargo chip (CTL-1016): "Cargo 120 / 150 kg" while [player]'s haul is loaded; null otherwise. */
internal fun GameState.cargoChipOf(player: Player): String? {
    val request = myHaul(player)?.takeIf { it.pickedUp } ?: return null
    val cargo = player.ridden?.let { tunables.vehicleSpec(it.kind)?.cargoKg }
    return cargoChip(request.count, cargo)
}

/**
 * The Map app's marks for [player]'s haul (CTL-1016): its from place until loaded (not the quarry, off this map) and
 * its to place, at their [tiles].
 */
internal fun GameState.haulMarks(player: Player, village: TiledMap, tiles: (String) -> Tile?): List<PixelPoint> {
    val request = myHaul(player) ?: return emptyList()
    val places = listOfNotNull(request.place.takeUnless { request.pickedUp }, request.to)
        .filter { it != HAUL_QUARRY }.distinct()
    return places.mapNotNull(tiles).map {
        val r = village.rectOf(it)
        PixelPoint(r.x + r.w / 2, r.y + r.h / 2)
    }
}

/** A haul's places as the card reads them. */
internal fun Request.haulRoute(): String =
    com.creativegrpcx.cutetownlife.core.ui.haulRoute(haulPlace(place.orEmpty()), haulPlace(to.orEmpty()))

/** Test tag of the HUD's cargo chip. */
const val CARGO_CHIP_TAG = "cargo-chip"

/** True when [tile] is this one-tile spot's tile or one of the eight around it (CTL-1016). */
internal fun Interactable.beside(map: TiledMap, tile: Tile): Boolean {
    val at = map.tileAt(PixelPoint(rect.x, rect.y))
    return kotlin.math.abs(at.x - tile.x) <= 1 && kotlin.math.abs(at.y - tile.y) <= 1
}
