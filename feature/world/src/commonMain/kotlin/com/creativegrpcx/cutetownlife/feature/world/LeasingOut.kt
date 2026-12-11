package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.VehicleKind
import com.creativegrpcx.cutetownlife.core.sim.boundaryRange
import com.creativegrpcx.cutetownlife.core.sim.fuelPrice
import com.creativegrpcx.cutetownlife.core.sim.leasePrice
import com.creativegrpcx.cutetownlife.core.sim.leaseRefusal
import com.creativegrpcx.cutetownlife.core.sim.offerLeaseRefusal
import com.creativegrpcx.cutetownlife.core.sim.tricycleToLeaseOut
import com.creativegrpcx.cutetownlife.core.sim.vehicleSpec
import com.creativegrpcx.cutetownlife.core.ui.LEASE_IT_OUT
import com.creativegrpcx.cutetownlife.core.ui.LEASE_OUT_LINE
import com.creativegrpcx.cutetownlife.core.ui.WITHDRAW
import com.creativegrpcx.cutetownlife.core.ui.backTomorrowLine
import com.creativegrpcx.cutetownlife.core.ui.boundaryDown
import com.creativegrpcx.cutetownlife.core.ui.boundaryFromLine
import com.creativegrpcx.cutetownlife.core.ui.boundaryRangeLine
import com.creativegrpcx.cutetownlife.core.ui.boundaryToLine
import com.creativegrpcx.cutetownlife.core.ui.boundaryUp
import com.creativegrpcx.cutetownlife.core.ui.leaseButton
import com.creativegrpcx.cutetownlife.core.ui.leaseOfferedLine
import com.creativegrpcx.cutetownlife.core.ui.leaseOutButton
import com.creativegrpcx.cutetownlife.core.ui.leasedToLine
import com.creativegrpcx.cutetownlife.core.ui.pesos
import com.creativegrpcx.cutetownlife.core.ui.playerLeaseLine
import com.creativegrpcx.cutetownlife.core.ui.playersVehicle

/*
 * Leasing your tricycle to another player on screen (CTL-1016, D-1503): the Hardware Store's Vehicles tab offers it
 * (a boundary stepper), withdraws the offer, shows who leases it, and lists the other players' offers before Raf's;
 * the night summary names each boundary.
 */

/** The boundary stepper's step, pesos (CTL-1016: ₱200..₱400 by ₱50). */
internal const val BOUNDARY_STEP = 50L

/**
 * The lease-out row's boundary stepper (CTL-1016): the [value] asked a day, the buttons' words and whether each can
 * step, and the allowed [range] line.
 */
data class BoundaryStepperUi(
    val value: Long,
    val down: String,
    val up: String,
    val canDown: Boolean,
    val canUp: Boolean,
    val range: String,
)

/** The boundary to ask (CTL-1016): the one [chosen] on the stepper, else Raf's, inside [boundaryRange]. */
internal fun GameState.leaseBoundary(chosen: Long?): Long {
    val range = boundaryRange()
    return (chosen ?: leasePrice(VehicleKind.TRICYCLE)).coerceIn(range.first, range.last)
}

/** The boundary one step from [current] (CTL-1016), inside [boundaryRange]. */
internal fun GameState.steppedBoundary(current: Long, up: Boolean): Long {
    val range = boundaryRange()
    return (current + if (up) BOUNDARY_STEP else -BOUNDARY_STEP).coerceIn(range.first, range.last)
}

/** A player's name in this world, or their id. */
private fun GameState.nameOf(playerId: String): String = players.firstOrNull { it.id == playerId }?.name ?: playerId

/**
 * The Vehicles tab's lease-out rows for [player] (CTL-1016): the open offer ("Offered · ₱300 a day", **Withdraw**), else
 * **Lease it out** with the boundary stepper and **Offer · ₱300 a day** while a tricycle of theirs is free to lease
 * ([tricycleToLeaseOut]: owned, not ridden today, not broken); then each tricycle out with another player ("Leased to
 * Kai · ₱300 a day", or "Back from Kai tomorrow morning").
 */
internal fun GameState.leaseOutRows(player: Player, open: Boolean, boundary: Long?): List<StoreRow> {
    val kind = VehicleKind.TRICYCLE
    val name = vehicleName(kind)
    val offer = leaseOffers.firstOrNull { it.owner == player.id }
    val offering = when {
        offer != null -> StoreRow(
            StoreItem.WithdrawLease,
            LEASE_IT_OUT,
            leaseOfferedLine(offer.pesos),
            "${pesos(offer.pesos)} a day",
            WITHDRAW,
            enabled = true,
        )

        player.human && player.tricycleToLeaseOut(date.day) != null -> {
            val asked = leaseBoundary(boundary)
            val range = boundaryRange()
            val refusal = offerLeaseRefusal(player.id, kind, asked)
            StoreRow(
                StoreItem.LeaseOut(kind),
                LEASE_IT_OUT,
                LEASE_OUT_LINE,
                "${pesos(asked)} a day",
                leaseOutButton(asked),
                enabled = open && refusal == null,
                note = refusal?.message(),
                stepper = BoundaryStepperUi(
                    value = asked,
                    down = boundaryDown(BOUNDARY_STEP),
                    up = boundaryUp(BOUNDARY_STEP),
                    canDown = asked > range.first,
                    canUp = asked < range.last,
                    range = boundaryRangeLine(range.first, range.last),
                ),
            )
        }

        else -> null
    }
    val out = player.leasedOut.filter { it.kind == kind }.map {
        val lessee = nameOf(it.lessee)
        val line = if (it.returned != null) backTomorrowLine(lessee) else leasedToLine(lessee, it.pesos)
        StoreRow(StoreItem.LeasedTo(it.lessee), name, line, "${pesos(it.pesos)} a day", "Leased out", enabled = false)
    }
    return listOfNotNull(offering) + out
}

/**
 * The other players' lease offers as lease rows (CTL-1016), before Raf's: "Mara's tricycle", its condition, cargo and fuel,
 * "₱250 a day", **Lease · ₱250 a day** (Disabled with [leaseRefusal]'s words). None while [player] leases one.
 */
internal fun GameState.playerLeaseRows(
    player: Player,
    kind: VehicleKind,
    open: Boolean,
    license: String?,
): List<StoreRow> {
    if (player.lease != null) return emptyList()
    val spec = tunables.vehicleSpec(kind) ?: return emptyList()
    return leaseOffers.filter { it.kind == kind && it.owner != player.id && players.any { p -> p.id == it.owner } }
        .map { offer ->
            val refusal = leaseRefusal(player.id, offer.owner)
            StoreRow(
                StoreItem.Lease(kind, offer.owner),
                playersVehicle(nameOf(offer.owner), kind),
                playerLeaseLine(
                    players.firstOrNull { it.id == offer.owner }?.tricycleToLeaseOut(date.day)?.condition ?: 100,
                    spec.cargoKg,
                    fuelPrice(kind),
                ),
                "${pesos(offer.pesos)} a day",
                leaseButton(offer.pesos),
                enabled = open && refusal == null,
                note = listOfNotNull(license, refusal?.message()).joinToString(" · ").ifEmpty { null },
            )
        }
}

/** One boundary tonight between [playerName] and the player (CTL-1016): + from a lessee, − to an owner. */
data class BoundaryPart(val playerName: String, val pesos: Long) {
    /** "Boundary from Kai" / "Boundary to Mara". */
    fun label(): String = if (pesos >= 0) boundaryFromLine(playerName) else boundaryToLine(playerName)
}

/**
 * The boundaries [me] is paid or pays tonight between players (CTL-1016), as core:sim's boundariesTonight counts them
 * (the lease held and one ended today, each once; Raf's lease is the LEASE flow, not here): a part a lease.
 */
internal fun GameState.boundaryParts(me: Player): List<BoundaryPart> {
    fun charges(p: Player): List<Pair<String, Long>> = listOfNotNull(
        p.lease?.let { lease -> lease.owner?.let { it to (lease.pesos ?: leasePrice(lease.kind)) } },
        p.leaseEnded?.takeIf { it.day == date.day }?.let { ended ->
            ended.owner?.let { it to (ended.pesos ?: leasePrice(ended.kind)) }
        },
    ).filter { (owner, _) -> players.any { it.id == owner } }
    val paid = charges(me).map { (owner, pesos) -> BoundaryPart(nameOf(owner), -pesos) }
    val earned = players.filter { it.id != me.id }.flatMap { lessee ->
        charges(lessee).filter { it.first == me.id }.map { (_, pesos) -> BoundaryPart(lessee.name, pesos) }
    }
    return earned + paid
}
