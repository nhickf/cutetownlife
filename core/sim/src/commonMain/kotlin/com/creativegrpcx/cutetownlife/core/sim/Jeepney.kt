package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Calendar
import com.creativegrpcx.cutetownlife.core.model.Clock
import kotlinx.serialization.Serializable

/**
 * The jeepney route's numbers (CTL-1011, D-1503), nested at [VehicleTunables.jeepney] since Tunables' constructor has no
 * slot left.
 */
@Serializable
data class JeepneyTunables(
    /** The route franchise at the Village Hall (D-1503: ₱5,000), before inflation; [MoneyFlow.PERMITS], into the fund. */
    val routeFranchisePesos: Long = 5_000,
    /** The route franchise's fee each season's first night (₱500), before inflation; short cash becomes debt. */
    val routeFranchiseSeasonPesos: Long = 500,
    /** The hours a trip leaves the jeep stop (the jeep route's hours, D-1501). */
    val jeepneyTripHours: List<Int> = listOf(6, 9, 12, 15, 18),
    /** A trip boards in the first this-many minutes of its hour (06:00 to 06:14); after that it has left. */
    val jeepneyBoardMinutes: Int = 15,
    /** The round trip Village–City and back: the clock moves this many minutes, no stamina. */
    val jeepneyTripMinutes: Int = 120,
    /** Riders on a leg before the modifiers. */
    val jeepneyRidersBase: Int = 6,
    /** Each leg's own roll moves the base by up to this many riders either way (−2..+2). */
    val jeepneyRidersSpread: Int = 2,
    /** The hours with extra riders (the first and the last trip: people going to work and coming home). */
    val jeepneyPeakHours: List<Int> = listOf(6, 18),
    /** Extra riders on a leg in a [jeepneyPeakHours] hour. */
    val jeepneyPeakExtra: Int = 4,
    /** Extra riders on a leg on a payday ([Calendar.isPayday]). */
    val jeepneyPaydayExtra: Int = 3,
    /** Extra riders on a leg for each human in the world past the first. */
    val jeepneyPerPlayerExtra: Int = 2,
    /** A jeepney's seats: riders on a leg never pass this. */
    val jeepneySeats: Int = 16,
    /** Labor XP a trip (the skill of [XpAction.DRIVE]); a bonus, not halved by repeats. */
    val jeepneyTripXp: Long = 20,
)

/** A leg of the jeepney's round trip (CTL-1011): to the City, then back to the village. */
@Serializable
enum class JeepneyLeg { OUT, BACK }

/**
 * What an accepted [Action.DriveJeepneyTrip] did (CTL-1011, [Outcome.jeepneyTrip]): the trip [hour], the riders [out]
 * and [back], and the fares earned ([pesos]).
 */
@Serializable
data class JeepneyTripResult(val hour: Int, val out: Int, val back: Int, val pesos: Long)

/** The jeepney route's numbers ([VehicleTunables.jeepney]). */
val Tunables.jeepney: JeepneyTunables get() = government.town.vehicles.jeepney

/** The route franchise's price today: [JeepneyTunables.routeFranchisePesos] after inflation. */
fun GameState.routeFranchisePrice(): Long = inflated(tunables.jeepney.routeFranchisePesos)

/** The route franchise's season fee today: [JeepneyTunables.routeFranchiseSeasonPesos] after inflation. */
fun GameState.routeFranchiseSeasonPrice(): Long = inflated(tunables.jeepney.routeFranchiseSeasonPesos)

/** A jeepney rider's fare a leg today: the City route's fare ([routeFare], ₱30 inflated). */
fun GameState.jeepneyFare(): Long = routeFare(Route.CITY)

/**
 * The riders on [leg] of the trip leaving at [hour] today (CTL-1011): [JeepneyTunables.jeepneyRidersBase] moved by a roll
 * of up to [JeepneyTunables.jeepneyRidersSpread] either way from its own stream (world seed, day, hour, leg), plus
 * [JeepneyTunables.jeepneyPeakExtra] in a peak hour, [JeepneyTunables.jeepneyPaydayExtra] on a payday and
 * [JeepneyTunables.jeepneyPerPlayerExtra] for each human past the first; between 0 and [JeepneyTunables.jeepneySeats].
 * The same whatever anyone does.
 */
fun GameState.jeepneyRiders(hour: Int, leg: JeepneyLeg): Int {
    val j = tunables.jeepney
    val random = SeededRandom(mix(mix(mix(mix(worldSeed, JEEPNEY_STREAM), date.day), hour), leg.ordinal))
    val roll = random.nextInt(-j.jeepneyRidersSpread, j.jeepneyRidersSpread + 1)
    val peak = if (hour in j.jeepneyPeakHours) j.jeepneyPeakExtra else 0
    val payday = if (Calendar.isPayday(date)) j.jeepneyPaydayExtra else 0
    val humans = players.count { !it.isNeighbor }
    val others = (humans - 1).coerceAtLeast(0) * j.jeepneyPerPlayerExtra
    return (j.jeepneyRidersBase + roll + peak + payday + others).coerceIn(0, j.jeepneySeats)
}

/** The trip hours driven today by anyone in the world (CTL-1011: one jeepney a trip). */
fun GameState.jeepneyTripsDriven(): Set<Int> = players.flatMap { it.tripsToday }.toSet()

/**
 * The trip boarding at [clock], or null (CTL-1011): a [JeepneyTunables.jeepneyTripHours] hour whose first
 * [JeepneyTunables.jeepneyBoardMinutes] minutes hold [clock].
 */
fun Tunables.jeepneyTripAt(clock: Clock): Int? = jeepney.jeepneyTripHours.firstOrNull { hour ->
    clock.minutes - Clock.at(hour, 0).minutes in 0 until jeepney.jeepneyBoardMinutes
}

/** The next trip hour that still boards after [clock] today, as a clock time, or null when the day's last has left. */
fun Tunables.nextJeepneyTrip(clock: Clock): Clock? =
    jeepney.jeepneyTripHours.map { Clock.at(it, 0) }.sorted().firstOrNull { it > clock }

/** True on a typhoon's or a super typhoon's day: the jeepney stays home (CTL-1011). */
val GameState.jeepneyStormDay: Boolean
    get() = stormToday?.strength.let { it == StormStrength.TYPHOON || it == StormStrength.SUPER_TYPHOON }

/**
 * Why [Action.BuyRouteFranchise] would be refused for [playerId], or null (CTL-1011): [Rejection.NotHere] at the quarry,
 * [Rejection.HallClosed] outside the Village Hall's hours, [Rejection.NotTown] below Town, [Rejection.NoVehicle]
 * without a jeepney (one on order doesn't count yet), [Rejection.AlreadyRouteFranchised], [Rejection.FranchisesCapped]
 * while the council's cap is full (CTL-1025), not enough cash.
 */
fun GameState.routeFranchiseRefusal(playerId: String): Rejection? {
    val player = player(playerId)
    val g = tunables.government
    val price = routeFranchisePrice()
    return when {
        player.mining.atQuarry -> Rejection.NotHere(VILLAGE_HALL_PLACE)
        !g.hallOpen(player.clock) -> Rejection.HallClosed(g.hallOpens, g.hallCloses)
        townLevel < TownLevel.TOWN -> Rejection.NotTown
        VehicleKind.JEEPNEY !in player.vehicles -> Rejection.NoVehicle
        player.routeFranchise != null -> Rejection.AlreadyRouteFranchised
        franchisesCapped() -> Rejection.FranchisesCapped(g.town.pains.franchiseCap)
        player.cash < price -> Rejection.NotEnoughCash(needed = price, available = player.cash)
        else -> null
    }
}

/** [Action.BuyRouteFranchise]: [routeFranchisePrice] ([MoneyFlow.PERMITS], into the fund at night), an errand. */
internal fun GameState.buyRouteFranchise(actor: String): Outcome {
    routeFranchiseRefusal(actor)?.let { return reject(it) }
    val price = routeFranchisePrice()
    val today = date.day
    return spend(tunables.errandCost, actor) {
        it.copy(cash = it.cash - price, routeFranchise = Franchise(sinceDay = today)).flow(MoneyFlow.PERMITS, -price)
    }
}

/**
 * The route franchise's season fee [player] owes tonight (CTL-1011): [routeFranchiseSeasonPrice] on a season's first
 * night when the franchise was bought before today, else 0.
 */
internal fun GameState.routeFranchiseFeeTonight(player: Player): Long {
    val franchise = player.routeFranchise ?: return 0L
    return if (date.dayOfSeason == 1 && franchise.sinceDay < date.day) routeFranchiseSeasonPrice() else 0L
}

/**
 * Why [playerId] can't drive the jeepney's trip from [at] now, or null (CTL-1011): [Rejection.NotHere] away from the jeep
 * stop ([TERMINAL_PLACE]) or at the quarry, [Rejection.NoVehicle] without a jeepney, [Rejection.NotOnJeepney] unless
 * riding it, [Rejection.Broken], [Rejection.NeedsLicense] (JEEPNEY) without the professional license,
 * [Rejection.NeedsRouteFranchise], [Rejection.StormDay] on a typhoon or super typhoon day, [Rejection.NoTripNow] outside
 * a trip's boarding minutes (naming the next, or null after the last), [Rejection.TripDone] when that trip was driven
 * today by anyone.
 */
fun GameState.jeepneyTripRefusal(playerId: String, at: String = TERMINAL_PLACE): Rejection? {
    val player = player(playerId)
    val jeepney = player.vehicles[VehicleKind.JEEPNEY]
    val trip = tunables.jeepneyTripAt(player.clock)
    return when {
        at != TERMINAL_PLACE || player.mining.atQuarry -> Rejection.NotHere(TERMINAL_PLACE)
        jeepney == null -> Rejection.NoVehicle
        player.riding != VehicleKind.JEEPNEY -> Rejection.NotOnJeepney
        jeepney.broken -> Rejection.Broken(VehicleKind.JEEPNEY)
        player.license?.professional != true -> Rejection.NeedsLicense(VehicleKind.JEEPNEY)
        player.routeFranchise == null -> Rejection.NeedsRouteFranchise
        jeepneyStormDay -> Rejection.StormDay
        trip == null -> Rejection.NoTripNow(tunables.nextJeepneyTrip(player.clock))
        trip in jeepneyTripsDriven() -> Rejection.TripDone(trip)
        else -> null
    }
}

/**
 * [Action.DriveJeepneyTrip] (CTL-1011): the round trip Village–City and back from the jeep stop,
 * [JeepneyTunables.jeepneyTripMinutes] on the clock and no stamina; [jeepneyRiders] each leg pay [jeepneyFare]
 * ([MoneyFlow.FARES_EARNED], a faucet) and [JeepneyTunables.jeepneyTripXp] Labor. The trip hour joins
 * [Player.tripsToday]: nobody drives it again today. [Outcome.jeepneyTrip] says what it did.
 */
internal fun GameState.driveJeepneyTrip(actor: String, at: String): Outcome {
    jeepneyTripRefusal(actor, at)?.let { return reject(it) }
    val hour = checkNotNull(tunables.jeepneyTripAt(player(actor).clock))
    val out = jeepneyRiders(hour, JeepneyLeg.OUT)
    val back = jeepneyRiders(hour, JeepneyLeg.BACK)
    val pesos = (out + back) * jeepneyFare()
    val t = tunables
    val outcome = spend(Cost(jeepneyTripMinutes(), 0), actor) {
        it.copy(cash = it.cash + pesos, tripsToday = it.tripsToday + hour)
            .flow(MoneyFlow.FARES_EARNED, pesos)
            .gainBonusXp(t, XpAction.DRIVE.skill, t.jeepney.jeepneyTripXp)
    }
    return if (outcome.accepted) outcome.copy(jeepneyTrip = JeepneyTripResult(hour, out, back, pesos)) else outcome
}

/** Salt for the jeepney riders' own stream (CTL-1011). */
private const val JEEPNEY_STREAM = 0x7121_C011
