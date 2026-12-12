package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.Villagers as Roster
import com.creativegrpcx.cutetownlife.core.sim.DriverNight
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.MoneyFlow
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.VehicleKind
import com.creativegrpcx.cutetownlife.core.sim.franchisePrice
import com.creativegrpcx.cutetownlife.core.sim.franchiseRefusal
import com.creativegrpcx.cutetownlife.core.sim.franchiseSeasonPrice
import com.creativegrpcx.cutetownlife.core.sim.joinTerminalRefusal
import com.creativegrpcx.cutetownlife.core.sim.passengersToday
import com.creativegrpcx.cutetownlife.core.sim.placeInLine
import com.creativegrpcx.cutetownlife.core.sim.rideMinutes
import com.creativegrpcx.cutetownlife.core.sim.ridesFor
import com.creativegrpcx.cutetownlife.core.sim.transport
import com.creativegrpcx.cutetownlife.core.ui.DRIVE_BUTTON
import com.creativegrpcx.cutetownlife.core.ui.FRANCHISE_NOT_NOW
import com.creativegrpcx.cutetownlife.core.ui.FRANCHISE_TITLE
import com.creativegrpcx.cutetownlife.core.ui.FRANCHISE_WHAT
import com.creativegrpcx.cutetownlife.core.ui.PASSENGER_TITLE
import com.creativegrpcx.cutetownlife.core.ui.PASS_RIDE
import com.creativegrpcx.cutetownlife.core.ui.TRANSPORT_NET
import com.creativegrpcx.cutetownlife.core.ui.driveTitle
import com.creativegrpcx.cutetownlife.core.ui.franchiseBuyButton
import com.creativegrpcx.cutetownlife.core.ui.franchiseCostLine
import com.creativegrpcx.cutetownlife.core.ui.joinedLineToast
import com.creativegrpcx.cutetownlife.core.ui.lineChip
import com.creativegrpcx.cutetownlife.core.ui.nextRiderLine
import com.creativegrpcx.cutetownlife.core.ui.noRidersLine
import com.creativegrpcx.cutetownlife.core.ui.passengerFareLine
import com.creativegrpcx.cutetownlife.core.ui.passengerLine
import com.creativegrpcx.cutetownlife.core.ui.takeRideButton
import com.creativegrpcx.cutetownlife.core.ui.tricycleRidesLine

/*
 * Driving the tricycle on screen (CTL-1009, D-1503): the franchise card at the chief desk, Join line at the jeep stop,
 * the HUD's line chip, the passenger card when you're first, the drive card, and the night's transport lines. The
 * rules are core:sim's (Transport.kt, CTL-1008), the words core:ui's (VehicleTexts.kt).
 */

/**
 * The franchise card (CTL-1009): [title], [lines] (the price and the season fee, what it is for), [buyButton]
 * ("Get it · ₱1,500") Disabled with [blocked] (the engine's refusal in words), and [notNow]. [route]: the jeepney's
 * route franchise card (CTL-1015), whose buttons send the route's actions.
 */
data class FranchiseCardUi(
    val title: String,
    val lines: List<String>,
    val buyButton: String,
    val blocked: String?,
    val notNow: String = FRANCHISE_NOT_NOW,
    val route: Boolean = false,
)

/** [player]'s franchise card, from the engine's prices and [franchiseRefusal]. */
internal fun GameState.franchiseCard(player: Player): FranchiseCardUi {
    val price = franchisePrice()
    return FranchiseCardUi(
        title = FRANCHISE_TITLE,
        lines = listOf(franchiseCostLine(price, franchiseSeasonPrice()), FRANCHISE_WHAT),
        buyButton = franchiseBuyButton(price),
        blocked = franchiseRefusal(player.id)?.message(),
    )
}

/**
 * The passenger card (CTL-1009) for the passenger [passengerId] offered to you: [title], [lines] ("Celine, to the market.",
 * "₱15 inside the village; she pays when you arrive."), **Pass** ([passButton]) and **Take her** ([takeButton]). Once
 * taken, [drive] is the drive card instead.
 */
data class PassengerCardUi(
    val passengerId: String,
    val title: String,
    val lines: List<String>,
    val passButton: String,
    val takeButton: String,
    val drive: DriveCardUi? = null,
)

/** The drive card (CTL-1009): "To the market · 3 min", a bar the screen fills over [DRIVE_BAR_MS], and **Drive**. */
data class DriveCardUi(val title: String, val button: String = DRIVE_BUTTON)

/** How long the drive card's bar takes to fill before TakeRide is sent (Compose state). */
const val DRIVE_BAR_MS = 1_000

/**
 * The card for the first passenger offered to [player] ([ridesFor]), or null; [driving] is the passenger id the player
 * chose to take (VM memory): its drive card.
 */
internal fun GameState.passengerCard(player: Player, driving: String?): PassengerCardUi? {
    val passenger = ridesFor(player.id).let { rides -> rides.firstOrNull { it.id == driving } ?: rides.firstOrNull() }
        ?: return null
    val villager = Roster.byId(passenger.villager)
    val name = villager?.name ?: passenger.villager
    val subject = villager?.pronoun?.subject ?: "they"
    val objective = villager?.pronoun?.objective ?: "them"
    return PassengerCardUi(
        passengerId = passenger.id,
        title = PASSENGER_TITLE,
        lines = listOf(passengerLine(name, passenger.to), passengerFareLine(passenger.fare, subject)),
        passButton = PASS_RIDE,
        takeButton = takeRideButton(objective),
        drive = if (passenger.id == driving) {
            DriveCardUi(driveTitle(passenger.to, rideMinutes()))
        } else {
            null
        },
    )
}

/** The HUD chip while in the terminal line (CTL-1009): "Line · 2nd"; null out of it. */
internal fun GameState.lineChipOf(player: Player): String? = placeInLine(player.id)?.let(::lineChip)

/**
 * The jeep stop's context button for the terminal (CTL-1009), or null when the stop is the quarry trip's ([stopVerb]):
 * on a tricycle with a franchise, out of the line, **Join line**; in it with nobody offered yet, **Wait** for the next
 * rider (Disabled "No riders" after the day's last). Off the tricycle or without a franchise the stop stays Travel.
 */
internal fun GameState.terminalVerb(player: Player): InReach? {
    if (player.mining.atQuarry) return null
    val inLine = placeInLine(player.id) != null
    if (!inLine) {
        if (player.franchise == null || player.riding != VehicleKind.TRICYCLE) return null
        val refusal = joinTerminalRefusal(player.id) ?: return InReach(Verb.JoinLine)
        return InReach(Verb.JoinLine, blocked = Blocked("Can't join", refusal.message()))
    }
    val wait = nextRiderMinutes(player)
    if (wait == null) {
        val t = tunables.transport
        val why = noRidersLine(t.firstRide.short(), t.lastRide.short())
        return InReach(Verb.WaitRider, blocked = Blocked("No riders", why))
    }
    return InReach(Verb.WaitRider, cost = nextRiderLine(wait))
}

/**
 * The minutes until the next passenger arrives after [player]'s clock (at most [MAX_RIDER_WAIT], at least 1), or null
 * when none is left today.
 */
internal fun GameState.nextRiderMinutes(player: Player): Int? {
    val now = player.clock.minutes
    val next = passengersToday().firstOrNull { it.arrives.minutes > now && it.id !in terminal.done } ?: return null
    return (next.arrives.minutes - now).coerceIn(1, MAX_RIDER_WAIT)
}

/** The longest one **Wait** in line goes on (CTL-1009); press again for more. */
internal const val MAX_RIDER_WAIT = 60

/** The toast after joining: [player]'s place and who is just ahead (a player's name). */
internal fun GameState.joinedToast(player: Player): String? {
    val place = placeInLine(player.id) ?: return null
    val ahead = terminal.line.getOrNull(place - 2)?.let { id -> players.firstOrNull { it.id == id }?.name }
    return joinedLineToast(place, ahead)
}

/**
 * The night summary's transport lines (CTL-1009, D-1503) from the night's [flows] and the [rides] driven: "Tricycle
 * rides · 9 · +₱135", then (CTL-1015) "Jeepney trips · 3" with the trips' fares ([jeepney]) and the hired [driver]'s
 * "Driver: 8 rides · ₱120 − ₱250 wage", then the fuel and the lease; empty on a day without a ride, a trip or a driver at
 * work (fuel and lease stay in Today then). The tricycle's line keeps the fares the other two don't.
 */
internal fun transportLines(
    flows: Map<MoneyFlow, Long>,
    rides: Int,
    jeepney: JeepneyDay? = null,
    driver: DriverNight? = null,
): List<SummaryLine> {
    val fares = flows[MoneyFlow.FARES_EARNED] ?: 0L
    val jeepneyLine = jeepneyLine(jeepney)
    val driverLine = driverLine(driver)
    if (fares == 0L && rides == 0 && jeepneyLine == null && driverLine == null) return emptyList()
    val tricycle = fares - (jeepneyLine?.amount ?: 0L) - (driverLine?.let { driver?.fares } ?: 0L)
    return buildList {
        if (rides > 0 || tricycle != 0L) add(SummaryLine(tricycleRidesLine(rides), tricycle, LineKind.Income))
        jeepneyLine?.let(::add)
        driverLine?.let(::add)
        TRANSPORT_COSTS.forEach { (kind, label) ->
            flows[kind]?.takeIf { it != 0L }?.let { add(SummaryLine(label, it, LineKind.Cost)) }
        }
    }
}

/** The transport section's net: what the lines add up to. */
internal fun transportNet(lines: List<SummaryLine>): SummaryLine? = lines.takeIf { it.isNotEmpty() }
    ?.let { SummaryLine(TRANSPORT_NET, it.sumOf { line -> line.amount ?: 0L }, LineKind.Total) }

/** The flows the transport section takes out of Today, with their labels. */
internal val TRANSPORT_COSTS: List<Pair<MoneyFlow, String>> =
    listOf(MoneyFlow.FUEL to "Fuel", MoneyFlow.LEASE to "Tricycle lease")

/** The flows the transport section shows (CTL-1009). */
internal val TRANSPORT_FLOWS: Set<MoneyFlow> = setOf(MoneyFlow.FARES_EARNED) + TRANSPORT_COSTS.map { it.first }

/** Test tags of the transport cards' parts. */
const val FRANCHISE_BUTTON_TAG = "franchise-button"
const val FRANCHISE_CARD_TAG = "franchise-card"
const val FRANCHISE_BUY_TAG = "franchise-buy"
const val FRANCHISE_BLOCKED_TAG = "franchise-blocked"
const val PASSENGER_CARD_TAG = "passenger-card"
const val PASSENGER_PASS_TAG = "passenger-pass"
const val PASSENGER_TAKE_TAG = "passenger-take"
const val DRIVE_BUTTON_TAG = "drive-button"
const val LINE_CHIP_TAG = "line-chip"
