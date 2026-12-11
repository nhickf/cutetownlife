package com.creativegrpcx.cutetownlife.core.sim

import kotlinx.serialization.Serializable

/**
 * A player's offer to lease one of their tricycles to another player (CTL-1013, D-1503, [Action.OfferLease]): the
 * [owner], the [kind] and the boundary [pesos] a night (after inflation, as asked). In [GameState.leaseOffers] until
 * taken ([Action.LeaseTricycle] with fromPlayer) or withdrawn ([Action.WithdrawLease]).
 */
@Serializable
data class LeaseOffer(val owner: String, val kind: VehicleKind, val pesos: Long)

/**
 * One of the owner's tricycles out with another player (CTL-1013, [Player.leasedOut]): the [lessee], the boundary
 * [pesos] a night and the day ([GameDate.day]) it went out [since]. The vehicle itself rides with the lessee
 * ([Vehicle.owner]); when the lease ends it is [returned] here with its condition and is back at home the next morning
 * ([leaseReturned]).
 */
@Serializable
data class LeasedOutTricycle(
    val kind: VehicleKind,
    val lessee: String,
    val pesos: Long,
    val since: Int,
    val returned: Vehicle? = null,
)

/**
 * The tricycles [this] player owns (CTL-1013): the one at hand (not a leased one), the spares ([Player.fleet]) and those
 * leased out ([Player.leasedOut]), at most [VehicleTunables.fleetMax].
 */
val Player.tricyclesOwned: Int
    get() = (if (vehicles[VehicleKind.TRICYCLE]?.leased == false) 1 else 0) +
        fleet.count { it.kind == VehicleKind.TRICYCLE } +
        leasedOut.count { it.kind == VehicleKind.TRICYCLE }

/**
 * The tricycle [this] owner would hand to a lessee on [day] (CTL-1013), or null: a spare at home first (not broken),
 * else the one at hand when it is the owner's, not broken, not ridden today, not being ridden and not the hired driver's.
 */
fun Player.tricycleToLeaseOut(day: Int): Vehicle? {
    val kind = VehicleKind.TRICYCLE
    fleet.firstOrNull { it.kind == kind && !it.broken }?.let { return it }
    val atHand = vehicles[kind] ?: return null
    val busy = atHand.leased || atHand.broken || atHand.riddenOn == day || riding == kind || driver?.kind == kind
    return atHand.takeUnless { busy }
}

/** Why [this] player has no [kind] to use: [Rejection.LeasedOut] while one is leased out (CTL-1013), else [Rejection.NoVehicle]. */
internal fun Player.missingVehicle(kind: VehicleKind): Rejection =
    if (leasedOut.any { it.kind == kind }) Rejection.LeasedOut(kind) else Rejection.NoVehicle

/** The boundary a player may ask a night, after inflation (CTL-1013): [VehicleTunables.boundaryMinPesos]..max. */
fun GameState.boundaryRange(): LongRange {
    val numbers = tunables.government.town.vehicles
    return inflated(numbers.boundaryMinPesos)..inflated(numbers.boundaryMaxPesos)
}

/**
 * Why [Action.OfferLease] would be refused for [playerId], or null (CTL-1013): [Rejection.HumansOnly] (brains never
 * lease), [Rejection.NotSold] for a kind other than the tricycle, [Rejection.HardwareStoreClosed],
 * [Rejection.LeaseOffered] while an offer is open, [Rejection.NoVehicle] without a tricycle free to lease
 * ([tricycleToLeaseOut]), [Rejection.BoundaryOutOfRange] outside [boundaryRange].
 */
fun GameState.offerLeaseRefusal(playerId: String, kind: VehicleKind, pesosPerDay: Long): Rejection? {
    val player = player(playerId)
    val range = boundaryRange()
    return when {
        !player.human -> Rejection.HumansOnly
        kind != VehicleKind.TRICYCLE -> Rejection.NotSold(kind)
        !tunables.hardwareStoreOpen(player.clock) -> Rejection.HardwareStoreClosed
        leaseOffers.any { it.owner == playerId } -> Rejection.LeaseOffered
        player.tricycleToLeaseOut(date.day) == null -> Rejection.NoVehicle
        pesosPerDay !in range -> Rejection.BoundaryOutOfRange(range.first, range.last)
        else -> null
    }
}

/** [Action.OfferLease] (CTL-1013): the offer joins [GameState.leaseOffers]; an errand at the Hardware Store. */
internal fun GameState.offerLease(actor: String, kind: VehicleKind, pesosPerDay: Long): Outcome {
    offerLeaseRefusal(actor, kind, pesosPerDay)?.let { return reject(it) }
    val offered = spend(tunables.errandCost, actor)
    if (offered.rejection != null) return offered
    return offered.copy(state = offered.state.copy(leaseOffers = leaseOffers + LeaseOffer(actor, kind, pesosPerDay)))
}

/** [Action.WithdrawLease] (CTL-1013): the open offer comes down; no clock. [Rejection.NoLeaseOffer] without one. */
internal fun GameState.withdrawLease(actor: String): Outcome {
    if (leaseOffers.none { it.owner == actor }) return reject(Rejection.NoLeaseOffer)
    return Outcome(copy(leaseOffers = leaseOffers.filterNot { it.owner == actor }))
}

/**
 * The state after [lessee] took [owner]'s [offer] (CTL-1013): the owner's [tricycleToLeaseOut] leaves their spares (or
 * their hand) for [Player.leasedOut], and the offer comes down.
 */
internal fun GameState.withLeasedOut(owner: String, lessee: String, offer: LeaseOffer): GameState {
    val today = date.day
    return updatePlayer(owner) { p ->
        val spare = p.fleet.indexOfFirst { it.kind == offer.kind && !it.broken }
        val handedOver = if (spare >= 0) {
            p.copy(fleet = p.fleet.filterIndexed { i, _ -> i != spare })
        } else {
            p.copy(vehicles = p.vehicles - offer.kind)
        }
        handedOver.copy(leasedOut = p.leasedOut + LeasedOutTricycle(offer.kind, lessee, offer.pesos, since = today))
    }.copy(leaseOffers = leaseOffers - offer)
}

/**
 * The state after [lessee] ended the lease of [owner]'s tricycle (CTL-1013): [vehicle] (as the lessee held it) waits in
 * the owner's [LeasedOutTricycle.returned] for the night ([leaseReturned]).
 */
internal fun GameState.withReturned(owner: String, lessee: String, vehicle: Vehicle?): GameState =
    updatePlayer(owner) { p ->
        val i = p.leasedOut.indexOfFirst { it.lessee == lessee && it.returned == null }
        if (i < 0) return@updatePlayer p
        val out = p.leasedOut[i]
        val back = (vehicle ?: Vehicle(out.kind)).copy(leased = false, owner = null)
        p.copy(leasedOut = p.leasedOut.mapIndexed { j, o -> if (j == i) o.copy(returned = back) else o })
    }

/**
 * The night a returned tricycle is home again (CTL-1013; [NightStep.OVERNIGHT_JOBS], before the wear): each
 * [LeasedOutTricycle.returned] goes to [Player.vehicles] when none of its kind is at hand, else to the spares.
 */
internal fun Player.leaseReturned(): Player {
    val back = leasedOut.mapNotNull { it.returned }
    if (back.isEmpty()) return this
    var p = copy(leasedOut = leasedOut.filter { it.returned == null })
    back.forEach { v ->
        p = if (v.kind in p.vehicles) p.copy(fleet = p.fleet + v) else p.copy(vehicles = p.vehicles + (v.kind to v))
    }
    return p
}

/**
 * Tonight's boundaries between players (CTL-1013), from every lessee's [leaseChargesTonight] with an owner: player id ->
 * what they pay (negative) or are paid (positive), netted. The lessee's shortfall becomes their debt; the owner is paid
 * in full (paying their debt first). [MoneyFlow.BOUNDARY], a transfer.
 */
internal fun GameState.boundariesTonight(): Map<String, Long> {
    val net = mutableMapOf<String, Long>()
    players.forEach { lessee ->
        leaseChargesTonight(lessee).forEach { charge ->
            val owner = charge.owner ?: return@forEach
            if (players.none { it.id == owner }) return@forEach
            net[lessee.id] = (net[lessee.id] ?: 0L) - charge.pesos
            net[owner] = (net[owner] ?: 0L) + charge.pesos
        }
    }
    return net
}
