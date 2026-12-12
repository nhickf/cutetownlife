package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.sim.DRIVEN_KINDS
import com.creativegrpcx.cutetownlife.core.sim.DriverNight
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.JeepneyLeg
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Rejection
import com.creativegrpcx.cutetownlife.core.sim.TownLevel
import com.creativegrpcx.cutetownlife.core.sim.Vehicle
import com.creativegrpcx.cutetownlife.core.sim.VehicleKind
import com.creativegrpcx.cutetownlife.core.sim.driverWage
import com.creativegrpcx.cutetownlife.core.sim.hireDriverRefusal
import com.creativegrpcx.cutetownlife.core.sim.jeepney
import com.creativegrpcx.cutetownlife.core.sim.jeepneyFare
import com.creativegrpcx.cutetownlife.core.sim.jeepneyRiders
import com.creativegrpcx.cutetownlife.core.sim.jeepneyTripAt
import com.creativegrpcx.cutetownlife.core.sim.jeepneyTripMinutes
import com.creativegrpcx.cutetownlife.core.sim.jeepneyTripRefusal
import com.creativegrpcx.cutetownlife.core.sim.routeFranchisePrice
import com.creativegrpcx.cutetownlife.core.sim.routeFranchiseRefusal
import com.creativegrpcx.cutetownlife.core.sim.routeFranchiseSeasonPrice
import com.creativegrpcx.cutetownlife.core.ui.DRIVER_HIRED
import com.creativegrpcx.cutetownlife.core.ui.LET_DRIVER_GO
import com.creativegrpcx.cutetownlife.core.ui.NO_MORE_TRIPS
import com.creativegrpcx.cutetownlife.core.ui.ROUTE_FRANCHISE_TITLE
import com.creativegrpcx.cutetownlife.core.ui.STORM_DAY
import com.creativegrpcx.cutetownlife.core.ui.TRIP_TAKEN
import com.creativegrpcx.cutetownlife.core.ui.driveTripLabel
import com.creativegrpcx.cutetownlife.core.ui.driverNightLine
import com.creativegrpcx.cutetownlife.core.ui.franchiseBuyButton
import com.creativegrpcx.cutetownlife.core.ui.hireDriverButton
import com.creativegrpcx.cutetownlife.core.ui.jeepneyTripTitle
import com.creativegrpcx.cutetownlife.core.ui.jeepneyTripsLine
import com.creativegrpcx.cutetownlife.core.ui.nextTripLabel
import com.creativegrpcx.cutetownlife.core.ui.routeFranchiseCostLine
import com.creativegrpcx.cutetownlife.core.ui.routeFranchiseTripsLine
import com.creativegrpcx.cutetownlife.core.ui.vehicleArrivedLine

/*
 * The jeepney on screen (CTL-1015, D-1503): the route franchise card at the chief desk, the jeep stop's Drive button and
 * the trip card, a hired driver on the bag's vehicle cards, and the night's jeepney and driver lines. The rules are
 * core:sim's (Jeepney.kt CTL-1011, Drivers.kt CTL-1012), the words core:ui's (TransportTexts.kt).
 */

/** Whether the chief desk shows **Route franchise** for [player]: from Town, with a jeepney owned, until held. */
internal fun GameState.routeFranchiseOffered(player: Player): Boolean =
    townLevel >= TownLevel.TOWN && VehicleKind.JEEPNEY in player.vehicles && player.routeFranchise == null

/**
 * The route franchise card (CTL-1015): "₱5,000 at the Hall, then ₱500 a season.", "Drive Village–City: trips at 6, 9,
 * 12, 15 and 18.", **Get it · ₱5,000** Disabled with [routeFranchiseRefusal]'s words.
 */
internal fun GameState.routeFranchiseCard(player: Player): FranchiseCardUi {
    val price = routeFranchisePrice()
    return FranchiseCardUi(
        title = ROUTE_FRANCHISE_TITLE,
        lines = listOf(
            routeFranchiseCostLine(price, routeFranchiseSeasonPrice()),
            routeFranchiseTripsLine(tunables.jeepney.jeepneyTripHours),
        ),
        buyButton = franchiseBuyButton(price),
        blocked = routeFranchiseRefusal(player.id)?.message(),
        route = true,
    )
}

/** A trip hour as the screen says it: 9 -> "9:00". */
internal fun tripTime(hour: Int): String = Clock.at(hour, 0).short()

/**
 * The jeep stop's context button for the jeepney (CTL-1015), or null when the stop stays Travel (not on the jeepney,
 * no route franchise, at the quarry): **Drive 9:00 trip** inside a trip's boarding minutes, else Disabled "Next trip
 * 12:00" / "No trips" (the day's last has left) / "Trip taken" / "Storm" / "Broken", with the engine's words in the
 * toast.
 */
internal fun GameState.jeepneyVerb(player: Player): InReach? {
    if (player.mining.atQuarry || player.riding != VehicleKind.JEEPNEY || player.routeFranchise == null) return null
    val refusal = jeepneyTripRefusal(player.id) ?: run {
        val hour = tunables.jeepneyTripAt(player.clock) ?: return null
        return InReach(
            Verb.DriveTrip,
            label = driveTripLabel(tripTime(hour)),
            cost = "${tunables.jeepney.jeepneyTripMinutes / 60} h · no stamina",
        )
    }
    val label = when (refusal) {
        is Rejection.NoTripNow -> refusal.next?.let { nextTripLabel(it.short()) } ?: NO_MORE_TRIPS
        is Rejection.TripDone -> TRIP_TAKEN
        Rejection.StormDay -> STORM_DAY
        is Rejection.Broken -> "Broken"
        else -> "Can't drive"
    }
    return InReach(Verb.DriveTrip, blocked = Blocked(label, refusal.message()))
}

/**
 * The trip card (CTL-1015) for the trip leaving at [hour]: "Village → City → Village · 2 h · 14 riders out" and a bar
 * the screen fills over [DRIVE_BAR_MS] (Compose state) before [WorldAction.DriveJeepneyTrip] is sent.
 */
data class JeepneyTripCardUi(val hour: Int, val title: String)

/** The trip card for the trip leaving at [hour] today. */
internal fun GameState.jeepneyTripCard(hour: Int): JeepneyTripCardUi =
    JeepneyTripCardUi(hour, jeepneyTripTitle(jeepneyTripMinutes(), jeepneyRiders(hour, JeepneyLeg.OUT)))

/** The jeepney trips [player] drove one day (VM memory, CTL-1015): their [count] and the fares they took in. */
data class JeepneyDay(val count: Int, val pesos: Long)

/** The trips [player] drove today (before the night's driver adds any) and their fares. */
internal fun GameState.jeepneyDay(player: Player): JeepneyDay {
    val trips = player.tripsToday
    val pesos = trips.sumOf { jeepneyRiders(it, JeepneyLeg.OUT) + jeepneyRiders(it, JeepneyLeg.BACK) } * jeepneyFare()
    return JeepneyDay(trips.size, pesos)
}

/**
 * The driver button on a vehicle card (CTL-1015), for a tricycle or a jeepney the player owns (not leased): **Let go**
 * while its driver is hired, else **Hire a driver · ₱250 a day** Disabled with [hireDriverRefusal]'s words; null for
 * other kinds.
 */
internal fun GameState.driverButton(player: Player, vehicle: Vehicle): VehicleButton? {
    if (vehicle.kind !in DRIVEN_KINDS || vehicle.leased) return null
    if (player.driver?.kind == vehicle.kind) return VehicleButton(LET_DRIVER_GO, enabled = true)
    val refusal = hireDriverRefusal(player.id, vehicle.kind)
    return VehicleButton(hireDriverButton(driverWage()), refusal == null, refusal?.message())
}

/** The card's line while a driver is hired for [vehicle] (CTL-1015). */
internal fun Player.driverLine(vehicle: Vehicle): String? = DRIVER_HIRED.takeIf { driver?.kind == vehicle.kind }

/** The night's jeepney line (CTL-1015): "Jeepney trips · 3" with their fares; null without one. */
internal fun jeepneyLine(day: JeepneyDay?): SummaryLine? = day?.takeIf { it.count > 0 }
    ?.let { SummaryLine(jeepneyTripsLine(it.count), it.pesos, LineKind.Income) }

/**
 * The night's driver line (CTL-1015): "Driver: 8 rides · ₱120 − ₱250 wage" with what it nets; null when the driver
 * didn't work (stopped: no wage paid).
 */
internal fun driverLine(night: DriverNight?): SummaryLine? = night?.takeIf { it.wage > 0 }?.let {
    val net = it.fares - it.wage
    SummaryLine(
        driverNightLine(it.kind, it.rides, it.trips.size, it.fares, it.wage),
        net,
        if (net >= 0) LineKind.Income else LineKind.Cost,
    )
}

/** The morning card with "Your jeepney arrived from the City." first, the morning a Town vehicle came (CTL-1015). */
internal fun MorningCard.withVehicleArrived(kind: VehicleKind?): MorningCard =
    kind?.let { copy(today = (listOf(vehicleArrivedLine(it)) + today).take(MORNING_LINES)) } ?: this

/** Test tags of the jeepney's parts. */
const val ROUTE_FRANCHISE_BUTTON_TAG = "route-franchise-button"
const val JEEPNEY_TRIP_CARD_TAG = "jeepney-trip-card"
