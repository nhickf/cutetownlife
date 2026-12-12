package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Calendar
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.Villagers
import kotlinx.serialization.Serializable

/**
 * A tricycle franchise (CTL-1008, D-1503; [Player.franchise], [Action.BuyFranchise]), held [sinceDay] ([GameDate.day]):
 * it lets the player carry passengers and join the terminal line. [TransportTunables.franchiseSeasonPesos] is paid on
 * each season's first night after the day it was bought.
 */
@Serializable
data class Franchise(val sinceDay: Int)

/**
 * The terminal (CTL-1008; [GameState.terminal]), the village's jeep stop until the town map gives one: the [line] of
 * drivers (player ids, first come first), the passengers [done] today (passenger id -> the driver who took them, or
 * [RAF] when nobody in line did) and who [passedBy] each passenger still waiting. Cleared every night.
 */
@Serializable
data class Terminal(
    val line: List<String> = emptyList(),
    val done: Map<String, String> = emptyMap(),
    val passedBy: Map<String, List<String>> = emptyMap(),
)

/**
 * A passenger at the terminal (CTL-1008, [passengersAt]): its [id] ("ride-<day>-<hour>-<n>"), the present [villager]
 * riding, the village place it goes [to] (one of [RIDE_PLACES]), the minute it [arrives] and the [fare] after inflation.
 * It waits [TransportTunables.passengerWaitMinutes]; after that, or when every driver in line passed it, Raf takes it.
 */
@Serializable
data class Passenger(val id: String, val villager: String, val to: String, val arrives: Clock, val fare: Long)

/**
 * The tricycle franchise and the terminal's numbers (CTL-1008, D-1503), nested at [VehicleTunables.transport] since
 * Tunables' constructor has no slot left.
 */
@Serializable
data class TransportTunables(
    /** The franchise at the Village Hall (D-1503: ₱1,500), before inflation; [MoneyFlow.PERMITS], into the fund. */
    val franchisePesos: Long = 1_500,
    /** The franchise's fee each season's first night (D-1503: ₱150), before inflation; short cash becomes debt. */
    val franchiseSeasonPesos: Long = 150,
    /** Passengers arriving at the terminal an hour (D-1503). */
    val passengersPerHour: Int = 2,
    /** In a buyer wave's first hour ([rushHours]) the hour's passengers are this percent (×2). */
    val rushPercent: Int = 200,
    /** Extra passengers an hour on a rainy day. */
    val rainExtra: Int = 1,
    /** Extra passengers an hour on a payday ([Calendar.isPayday]). */
    val paydayExtra: Int = 1,
    /** The first hour passengers arrive (06:00). */
    val firstRide: Clock = Clock.at(6, 0),
    /** Passengers arrive until this time (20:00): the last hour is the one before it. */
    val lastRide: Clock = Clock.at(20, 0),
    /** A passenger waits this many minutes from arriving; then Raf, the AI driver, takes them. */
    val passengerWaitMinutes: Int = 60,
    /** A ride inside the village: the clock moves this many minutes, no stamina (D-1503: 3 min). */
    val rideMinutes: Int = 3,
    /** A ride's fare inside the village (D-1503: ₱15), before inflation ([MoneyFlow.FARES_EARNED]). */
    val fareVillagePesos: Long = 15,
    /** Labor XP a ride ([XpAction.DRIVE]). */
    val driveXp: Long = 6,
)

/** The terminal's place: the village's jeep stop (`use: stop`), until the town map gives a terminal (CTL-1008). */
const val TERMINAL_PLACE = "stop"

/** Raf, the AI tricycle driver: he takes the passengers nobody in line takes (CTL-1008). */
const val RAF = "raf"

/** The village places a passenger rides to (CTL-1008): `places` names on the village map. */
val RIDE_PLACES: List<String> =
    listOf("Market", "Plaza", "Hardware Store", "Eatery", "Cooperative", "Playground", "Fishing dock")

/** The transport numbers ([VehicleTunables.transport]). */
val Tunables.transport: TransportTunables get() = government.town.vehicles.transport

/** The franchise's price today: [TransportTunables.franchisePesos] after inflation. */
fun GameState.franchisePrice(): Long = inflated(tunables.transport.franchisePesos)

/** The franchise's season fee today: [TransportTunables.franchiseSeasonPesos] after inflation. */
fun GameState.franchiseSeasonPrice(): Long = inflated(tunables.transport.franchiseSeasonPesos)

/** A village ride's fare today: [TransportTunables.fareVillagePesos] after inflation. */
fun GameState.villageFare(): Long = inflated(tunables.transport.fareVillagePesos)

/**
 * The hours with a rush ([TransportTunables.rushPercent]): each buyer wave's first hour ([Tunables.buyerWaves]: 06:00,
 * 10:00 and 15:00 at the doc's numbers).
 */
fun Tunables.rushHours(): Set<Int> = buyerWaves.map { it.start.hour }.toSet()

/**
 * How many passengers arrive at the terminal in [hour] (CTL-1008): [TransportTunables.passengersPerHour], times
 * [TransportTunables.rushPercent] in a [rushHours] hour (rounded half up), plus [TransportTunables.rainExtra] on a
 * rainy day and [TransportTunables.paydayExtra] on a payday; 0 outside [TransportTunables.firstRide] to
 * [TransportTunables.lastRide].
 */
fun GameState.passengerCount(hour: Int): Int {
    val t = tunables.transport
    if (hour < t.firstRide.hour || hour >= t.lastRide.hour) return 0
    val base = if (hour in
        tunables.rushHours()
    ) {
        roundDiv(t.passengersPerHour.toLong() * t.rushPercent, 100).toInt()
    } else {
        t.passengersPerHour
    }
    val rain = if (weather == Weather.RAIN) t.rainExtra else 0
    val payday = if (Calendar.isPayday(date)) t.paydayExtra else 0
    return base + rain + payday
}

/**
 * The passengers arriving at the terminal in [hour] today (CTL-1008), earliest first: [passengerCount] of them, each a
 * present villager (not [RAF]), a place of [RIDE_PLACES] and a minute in the hour from its own stream (world seed,
 * day, hour), so the same whatever anyone does.
 */
fun GameState.passengersAt(hour: Int): List<Passenger> {
    val count = passengerCount(hour)
    if (count <= 0) return emptyList()
    val random = SeededRandom(mix(mix(mix(worldSeed, PASSENGER_STREAM), date.day), hour))
    val riders = Villagers.ALL.filter { it.present && it.id != RAF }
    val fare = villageFare()
    return List(count) { n ->
        val villager = riders[random.nextInt(0, riders.size)].id
        val to = RIDE_PLACES[random.nextInt(0, RIDE_PLACES.size)]
        val minute = random.nextInt(0, 60)
        Passenger("ride-${date.day}-$hour-$n", villager, to, Clock.at(hour, minute), fare)
    }.sortedWith(compareBy({ it.arrives.minutes }, { it.id }))
}

/** Today's passengers, hour by hour (CTL-1008). */
fun GameState.passengersToday(): List<Passenger> {
    val t = tunables.transport
    return (t.firstRide.hour until t.lastRide.hour).flatMap { passengersAt(it) }
}

/** Today's passenger with [id], or null. */
fun GameState.passenger(id: String): Passenger? {
    val hour = id.split('-').getOrNull(2)?.toIntOrNull() ?: return null
    return passengersAt(hour).firstOrNull { it.id == id }
}

/** True while [passenger] waits at [clock]: arrived, not yet gone to Raf for waiting too long. */
fun Tunables.waiting(passenger: Passenger, clock: Clock): Boolean =
    clock >= passenger.arrives && clock.minutes < passenger.arrives.minutes + transport.passengerWaitMinutes

/** The driver [passenger] is offered to: the first in line who hasn't passed it, or null (Raf's then). */
fun GameState.offeredTo(passenger: Passenger): String? {
    val passed = terminal.passedBy[passenger.id].orEmpty()
    return terminal.line.firstOrNull { it !in passed }
}

/**
 * The passengers waiting for [playerId] now (CTL-1008): arrived by their clock, still waiting, not taken and offered to
 * them (the first in line who hasn't passed it); earliest first. Empty when they aren't in line.
 */
fun GameState.ridesFor(playerId: String): List<Passenger> {
    if (playerId !in terminal.line) return emptyList()
    val clock = player(playerId).clock
    val t = tunables.transport
    val hours = (clock.hour - t.passengerWaitMinutes / 60 - 1)..clock.hour
    return hours.flatMap { passengersAt(it) }
        .filter { it.id !in terminal.done && tunables.waiting(it, clock) && offeredTo(it) == playerId }
}

/** [playerId]'s place in the terminal line (1 = first), or null when not in it. */
fun GameState.placeInLine(playerId: String): Int? = terminal.line.indexOf(playerId).takeIf { it >= 0 }?.plus(1)

/**
 * Why [Action.BuyFranchise] would be refused for [playerId], or null (CTL-1008): [Rejection.NotHere] at the quarry,
 * [Rejection.HallClosed] outside the Village Hall's hours, [Rejection.AlreadyFranchised], [Rejection.FranchisesCapped]
 * while the council's cap is full (CTL-1025), not enough cash.
 */
fun GameState.franchiseRefusal(playerId: String): Rejection? {
    val player = player(playerId)
    val g = tunables.government
    val price = franchisePrice()
    return when {
        player.mining.atQuarry -> Rejection.NotHere(VILLAGE_HALL_PLACE)
        !g.hallOpen(player.clock) -> Rejection.HallClosed(g.hallOpens, g.hallCloses)
        player.franchise != null -> Rejection.AlreadyFranchised
        franchisesCapped() -> Rejection.FranchisesCapped(tunables.government.town.pains.franchiseCap)
        player.cash < price -> Rejection.NotEnoughCash(needed = price, available = player.cash)
        else -> null
    }
}

/** [Action.BuyFranchise]: [franchisePrice] ([MoneyFlow.PERMITS], into the fund at night), an errand at the Hall. */
internal fun GameState.buyFranchise(actor: String): Outcome {
    franchiseRefusal(actor)?.let { return reject(it) }
    val price = franchisePrice()
    val today = date.day
    return spend(tunables.errandCost, actor) {
        it.copy(cash = it.cash - price, franchise = Franchise(sinceDay = today)).flow(MoneyFlow.PERMITS, -price)
    }
}

/**
 * The franchise's season fee [player] owes tonight (CTL-1008): [franchiseSeasonPrice] on a season's first night when the
 * franchise was bought before today, else 0.
 */
internal fun GameState.franchiseFeeTonight(player: Player): Long {
    val franchise = player.franchise ?: return 0L
    return if (date.dayOfSeason == 1 && franchise.sinceDay < date.day) franchiseSeasonPrice() else 0L
}

/**
 * Why [Action.JoinTerminal] at [at] would be refused for [playerId], or null (CTL-1008): [Rejection.NotHere] away from
 * [TERMINAL_PLACE] (or at the quarry), [Rejection.NeedsFranchise], [Rejection.NotOnTricycle] unless riding a tricycle,
 * [Rejection.AlreadyInLine].
 */
fun GameState.joinTerminalRefusal(playerId: String, at: String = TERMINAL_PLACE): Rejection? {
    val player = player(playerId)
    return when {
        at != TERMINAL_PLACE || player.mining.atQuarry -> Rejection.NotHere(TERMINAL_PLACE)
        player.franchise == null -> Rejection.NeedsFranchise
        player.riding != VehicleKind.TRICYCLE -> Rejection.NotOnTricycle
        playerId in terminal.line -> Rejection.AlreadyInLine
        else -> null
    }
}

/** [Action.JoinTerminal]: the player joins the end of the line; no clock. */
internal fun GameState.joinTerminal(actor: String, at: String): Outcome {
    joinTerminalRefusal(actor, at)?.let { return reject(it) }
    return Outcome(copy(terminal = terminal.copy(line = terminal.line + actor)))
}

/** [Action.LeaveTerminal]: out of the line; [Rejection.NotInLine] when not in it. No clock. */
internal fun GameState.leaveTerminal(actor: String): Outcome {
    if (actor !in terminal.line) return reject(Rejection.NotInLine)
    return Outcome(copy(terminal = terminal.copy(line = terminal.line - actor)))
}

/**
 * Why [playerId] can't take or pass passenger [id] now, or null (CTL-1008): [Rejection.NotInLine], [Rejection.RideGone]
 * for a passenger not here (unknown, not yet arrived, gone to Raf after waiting, or taken), [Rejection.NotFirst] when
 * it is offered to someone ahead of them (or Raf's: every driver in line passed it).
 */
fun GameState.rideRefusal(playerId: String, id: String): Rejection? {
    if (playerId !in terminal.line) return Rejection.NotInLine
    val passenger = passenger(id) ?: return Rejection.RideGone
    val clock = player(playerId).clock
    return when {
        id in terminal.done || !tunables.waiting(passenger, clock) -> Rejection.RideGone
        offeredTo(passenger) == null -> Rejection.RideGone
        offeredTo(passenger) != playerId -> Rejection.NotFirst
        else -> null
    }
}

/**
 * [Action.TakeRide]: the drive inside the village (CTL-1008): [TransportTunables.rideMinutes] on the clock, no stamina,
 * [villageFare] ([MoneyFlow.FARES_EARNED], a faucet), [XpAction.DRIVE] in Labor; the driver rejoins the end of the line.
 */
internal fun GameState.takeRide(actor: String, id: String): Outcome {
    rideRefusal(actor, id)?.let { return reject(it) }
    val passenger = checkNotNull(passenger(id))
    val t = tunables
    val outcome = spend(Cost(rideMinutes(), 0), actor) {
        it.copy(cash = it.cash + passenger.fare).flow(MoneyFlow.FARES_EARNED, passenger.fare)
            .gainXp(t, XpAction.DRIVE)
    }
    if (!outcome.accepted) return outcome
    val s = outcome.state
    // The night may have run (a ride that ends the day): its terminal is already a new one.
    if (s.date != date) return outcome
    val line = s.terminal.line - actor + actor
    return outcome.copy(
        state = s.copy(
            terminal = s.terminal.copy(
                line = line,
                done = s.terminal.done + (id to actor),
                passedBy = s.terminal.passedBy - id,
            ),
        ),
    )
}

/**
 * [Action.PassRide]: the passenger goes to the next in line who hasn't passed it, or to Raf when nobody is left
 * (CTL-1008). Costs nothing; no clock.
 */
internal fun GameState.passRide(actor: String, id: String): Outcome {
    rideRefusal(actor, id)?.let { return reject(it) }
    val passed = terminal.passedBy[id].orEmpty() + actor
    val left = terminal.line.any { it !in passed }
    val next = if (left) {
        terminal.copy(passedBy = terminal.passedBy + (id to passed))
    } else {
        terminal.copy(done = terminal.done + (id to RAF), passedBy = terminal.passedBy - id)
    }
    return Outcome(copy(terminal = next))
}

/**
 * The line after [actor]'s accepted [action] (CTL-1008): they keep their place unless they moved away ([Action.Walk],
 * a quarry trip), went to bed or passed out, got off the tricycle (or it broke or went back), or lost the franchise.
 */
internal fun GameState.terminalKept(actor: String, action: Action): GameState {
    if (actor !in terminal.line) return this
    val player = players.firstOrNull { it.id == actor } ?: return this
    val stays = action !is Action.Walk &&
        action !is Action.GoToQuarry &&
        player.bedtime == null &&
        player.riding == VehicleKind.TRICYCLE &&
        player.vehicles[VehicleKind.TRICYCLE]?.broken != true &&
        player.franchise != null &&
        !player.mining.atQuarry
    return if (stays) this else copy(terminal = terminal.copy(line = terminal.line - actor))
}

/** Salt for the passengers' own stream (CTL-1008). */
private const val PASSENGER_STREAM = 0x7121_C008
