package com.creativegrpcx.cutetownlife.core.sim

import kotlinx.serialization.Serializable

/**
 * A hired driver's numbers (CTL-1012, D-1503), nested at [VehicleTunables.driver] since Tunables' constructor has no
 * slot left.
 */
@Serializable
data class DriverTunables(
    /** The driver's wage a day (D-1503: ₱250), before inflation; paid first each night ([MoneyFlow.HELPER_WAGES]). */
    val driverWagePesos: Long = 250,
    /** The rides a hired tricycle driver gives a day, each paying [villageFare]. */
    val driverTricycleRides: Int = 8,
)

/** The vehicles a driver can be hired for (CTL-1012): the tricycle (its franchise) and the jeepney (its route). */
val DRIVEN_KINDS: Set<VehicleKind> = setOf(VehicleKind.TRICYCLE, VehicleKind.JEEPNEY)

/**
 * The driver a player hired (CTL-1012, [Action.HireDriver]) for their [kind], on day [since]. The driver works from the
 * day after hiring ([atWork]): from then the vehicle is out all day and the owner can't ride it.
 */
@Serializable
data class HiredDriver(val kind: VehicleKind, val since: Int) {
    /** True on [day] when the driver has the vehicle out (every day after the one they were hired on). */
    fun atWork(day: Int): Boolean = since < day
}

/** Why a hired driver stopped (CTL-1012, [DriverNight.stopped]). */
@Serializable
enum class DriverStopped {
    /** Cash couldn't cover the day's wage. */
    NO_MONEY,

    /** The player was away past [HelperTunables.maxAwayDays]: on hold, as the helpers (CTL-980). */
    AWAY_TOO_LONG,
}

/**
 * A hired driver's day (CTL-1012, [PlayerNight.driver]): the vehicle [kind], the tricycle's [rides] or the jeepney's
 * [trips] (the trip hours driven), the [fares] earned, the [wage] paid, and why the driver [stopped] tonight if they did
 * (then nothing else happened).
 */
@Serializable
data class DriverNight(
    val kind: VehicleKind,
    val rides: Int = 0,
    val trips: List<Int> = emptyList(),
    val fares: Long = 0,
    val wage: Long = 0,
    val stopped: DriverStopped? = null,
)

/** A hired driver's numbers ([VehicleTunables.driver]). */
val Tunables.drivers: DriverTunables get() = government.town.vehicles.driver

/** A hired driver's wage a day: [DriverTunables.driverWagePesos] after inflation. */
fun GameState.driverWage(): Long = inflated(tunables.drivers.driverWagePesos)

/** The vehicle [this] player's hired driver has out on [day], or null (CTL-1012): the owner can't use it then. */
fun Player.withDriver(day: Int): VehicleKind? = driver?.takeIf { it.atWork(day) }?.kind

/** [Rejection.WithDriver] when [kind] is out with [player]'s driver today (CTL-1012), else null. */
internal fun GameState.withDriverRefusal(player: Player, kind: VehicleKind): Rejection? =
    Rejection.WithDriver(kind).takeIf { player.withDriver(date.day) == kind }

/**
 * Why [Action.HireDriver] for [kind] would be refused for [playerId], or null (CTL-1012): [Rejection.HumansOnly] for an
 * AI neighbour, [Rejection.NoDriverFor] for a kind no driver drives (only the tricycle and the jeepney),
 * [Rejection.NoVehicle] without one owned (one on order doesn't count), [Rejection.LeasedVehicle] for a leased one,
 * [Rejection.NeedsFranchise] (the tricycle) or [Rejection.NeedsRouteFranchise] (the jeepney) without its franchise,
 * [Rejection.DriverHired] when the player has a driver already (one a player).
 */
fun GameState.hireDriverRefusal(playerId: String, kind: VehicleKind): Rejection? {
    val player = player(playerId)
    val vehicle = player.vehicles[kind]
    return when {
        !player.human -> Rejection.HumansOnly
        kind !in DRIVEN_KINDS -> Rejection.NoDriverFor(kind)
        vehicle == null -> Rejection.NoVehicle
        vehicle.leased -> Rejection.LeasedVehicle
        kind == VehicleKind.TRICYCLE && player.franchise == null -> Rejection.NeedsFranchise
        kind == VehicleKind.JEEPNEY && player.routeFranchise == null -> Rejection.NeedsRouteFranchise
        player.driver != null -> Rejection.DriverHired
        else -> null
    }
}

/**
 * [Action.HireDriver] (CTL-1012): [Player.driver] is a driver for [kind] from tomorrow (said through the phone: no
 * clock, no place, nothing paid now; the wage is paid each night the driver works).
 */
internal fun GameState.hireDriver(actor: String, kind: VehicleKind): Outcome {
    hireDriverRefusal(actor, kind)?.let { return reject(it) }
    val today = date.day
    return Outcome(updatePlayer(actor) { it.copy(driver = HiredDriver(kind, since = today)) })
}

/** [Action.FireDriver] (CTL-1012): the driver goes and the vehicle is the owner's again at once; [Rejection.NoDriver]. */
internal fun GameState.fireDriver(actor: String): Outcome {
    if (player(actor).driver == null) return reject(Rejection.NoDriver)
    return Outcome(updatePlayer(actor) { it.copy(driver = null) })
}

/** A note for the night: a driver stopped. Args as [NoticeKind.DRIVER_STOPPED]. */
internal data class DriverStop(val playerId: String, val args: List<String>)

/** The hired drivers' day (CTL-1012), in the night's [NightStep.AI_AND_HELPERS]. */
internal data class DriversNight(
    val state: GameState,
    val nights: Map<String, DriverNight>,
    val stops: List<DriverStop>,
)

/**
 * The hired drivers' day (CTL-1012), before the helpers: for every player whose driver is at work today
 * ([HiredDriver.atWork]), in player order. An away player past [HelperTunables.maxAwayDays] is on hold (CTL-980): the
 * driver stops (noted "7 days"). Else the wage ([driverWage], [MoneyFlow.HELPER_WAGES]) is paid first or, when cash
 * can't cover it, the driver stops (noted with the day) and does nothing. Then, unless the vehicle is broken down: a
 * tricycle driver gives [DriverTunables.driverTricycleRides] rides at [villageFare]; a jeepney driver drives every trip
 * hour nobody drove today (not on a [jeepneyStormDay]), [jeepneyRiders] both legs at [jeepneyFare]. Fares are
 * [MoneyFlow.FARES_EARNED]. A day with work counts as a ridden day ([Vehicle.riddenOn]): fuel tonight, wear and the
 * breakdown roll. No XP.
 */
internal fun GameState.driversAtWork(): DriversNight {
    val nights = mutableMapOf<String, DriverNight>()
    val stops = mutableListOf<DriverStop>()
    val today = date.day
    val driven = jeepneyTripsDriven().toMutableSet()
    val players = players.map { player ->
        val driver = player.driver?.takeIf { it.atWork(today) } ?: return@map player
        val kind = driver.kind
        if (player.onHold(tunables, today)) {
            stops += DriverStop(player.id, listOf(kind.name, "${tunables.helpers.maxAwayDays} days"))
            nights[player.id] = DriverNight(kind, stopped = DriverStopped.AWAY_TOO_LONG)
            return@map player.copy(driver = null)
        }
        val wage = driverWage()
        if (player.cash < wage) {
            stops += DriverStop(player.id, listOf(kind.name, today.toString()))
            nights[player.id] = DriverNight(kind, stopped = DriverStopped.NO_MONEY)
            return@map player.copy(driver = null)
        }
        var p = player.copy(cash = player.cash - wage).flow(MoneyFlow.HELPER_WAGES, -wage)
        var night = DriverNight(kind, wage = wage)
        val vehicle = p.vehicles[kind]
        if (vehicle != null && !vehicle.broken) {
            when (kind) {
                VehicleKind.TRICYCLE -> {
                    val rides = tunables.drivers.driverTricycleRides
                    night = night.copy(rides = rides, fares = rides * villageFare())
                }

                VehicleKind.JEEPNEY -> if (!jeepneyStormDay) {
                    val trips = tunables.jeepney.jeepneyTripHours.filter { it !in driven }.sorted()
                    driven += trips
                    val riders = trips.sumOf { jeepneyRiders(it, JeepneyLeg.OUT) + jeepneyRiders(it, JeepneyLeg.BACK) }
                    night = night.copy(trips = trips, fares = riders * jeepneyFare())
                    p = p.copy(tripsToday = p.tripsToday + trips)
                }

                else -> Unit
            }
            if (night.rides > 0 || night.trips.isNotEmpty()) {
                p = p.markedRidden(kind, today)
                    .copy(cash = p.cash + night.fares)
                    .flow(MoneyFlow.FARES_EARNED, night.fares)
            }
        }
        nights[player.id] = night
        p
    }
    return DriversNight(copy(players = players), nights, stops)
}
