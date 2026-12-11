package com.creativegrpcx.cutetownlife.core.sim

import kotlinx.serialization.Serializable

/**
 * What a player can ride or push (CTL-1001, CTL-1002, D-1502). Each kind's numbers are a row of
 * [VehicleTunables.table]; a kind without a row isn't sold yet (the motorcycle and the tricycle until CTL-1004).
 */
@Serializable
enum class VehicleKind {
    /** A hand-pushed cart: walking pace, but 60 kg to carry. */
    KARITON,

    /** A bicycle from the Hardware Store: quicker trips, a bigger carry, wear on the days it is ridden. */
    BICYCLE,

    /** A motorcycle (CTL-1004): quick, fuel on the days it is ridden, a driver's license to ride it. */
    MOTORCYCLE,

    /** A tricycle (CTL-1004): bought or leased, 150 kg, fuel on the days it is ridden, a driver's license to ride it. */
    TRICYCLE,
}

/**
 * A vehicle as a player holds it ([Player.vehicles], CTL-1001, CTL-1002): its [kind], its [condition] 0..100 and the day
 * ([GameDate.day]) it was last [riddenOn] (null: never; wear comes the night after a ridden day). Which one the player
 * is on is [Player.riding]. A [leased] one (CTL-1004, [Player.lease]) is the owner's: it isn't counted in net worth or
 * the land tax, the player can't repair it, and its condition is back at 100 each night.
 */
@Serializable
data class Vehicle(
    val kind: VehicleKind,
    val condition: Int = 100,
    val riddenOn: Int? = null,
    val leased: Boolean = false,
)

/**
 * A vehicle leased from its owner (CTL-1004, D-1503; [Action.LeaseTricycle]): the [kind] and the day ([GameDate.day])
 * it was leased [since]. Raf's spare tricycle for now; player owners lease theirs in sprint 27. Each night while leased
 * the boundary ([VehicleSpec.leasePesosPerDay], inflated, [MoneyFlow.LEASE]) is paid.
 */
@Serializable
data class Lease(val kind: VehicleKind, val since: Int)

/**
 * A lease ended during the day (CTL-1004, [Action.EndLease]): the [kind] and the [day] ([GameDate.day]) it was held,
 * and whether it was [ridden] that day. That night still pays the day's boundary and, when ridden, its fuel; leasing
 * again the same day picks the day up again, so it is never charged twice. Cleared the night it is charged.
 */
@Serializable
data class LeaseEnded(val kind: VehicleKind, val day: Int, val ridden: Boolean)

/**
 * One kind's numbers (CTL-1002, D-1502): its [pricePesos] (before inflation), the [minutesAcross] the village, the
 * [cargoKg] a quarry trip carries with it, the [fuelPesosPerDay] a ridden day costs (CTL-1004 charges it), whether it
 * [needsLicense] (CTL-1004), the condition lost the night after a ridden day ([wearPerDay]), a quarry trip's
 * [quarryMinutes] each way, and the [leasePesosPerDay] when it can be leased (CTL-1004), else null.
 */
@Serializable
data class VehicleSpec(
    val pricePesos: Long,
    val minutesAcross: Int,
    val cargoKg: Int,
    val fuelPesosPerDay: Long = 0,
    val needsLicense: Boolean = false,
    val wearPerDay: Int,
    val quarryMinutes: Int,
    val leasePesosPerDay: Long? = null,
)

/**
 * The vehicles' numbers (CTL-1001, CTL-1002, D-1502), nested at [TownTunables.vehicles] since Tunables' constructor has
 * no slot left. Each kind's own numbers are a row of [table].
 */
@Serializable
data class VehicleTunables(
    /** Each sold kind's row; a kind missing here isn't sold ([Rejection.NotSold]). */
    val table: Map<VehicleKind, VehicleSpec> = DEFAULT_TABLE,
    /** A repair costs this percent of the price (rounded half up, then inflated). */
    val repairPercent: Int = 10,
    /** A vehicle below this condition is worn: it goes at walking pace. */
    val wornBelow: Int = 50,
    /** A vehicle counts for this percent of its price in net worth and the property value. */
    val valuePercent: Int = 50,
    /** Minutes to cross the village on foot (for the screen's travel times and riding speeds). */
    val footCrossMinutes: Int = 20,
    /** Tiles crossed on foot for one [Action.Walk] minute-step (the screen's walking cost). */
    val footTilesPerWalk: Int = 6,
    /** The driver's license test's fee (CTL-1003), before inflation; paid pass or fail ([MoneyFlow.PERMITS]). */
    val licensePesos: Long = 300,
    /** Questions asked a test, out of [LicenseQuiz.QUESTIONS] (CTL-1003). */
    val licenseQuestions: Int = 5,
    /** Right answers that pass the test (CTL-1003). */
    val licensePassScore: Int = 4,
    /** Minutes the test takes (CTL-1003); no stamina. */
    val licenseMinutes: Int = 15,
    /** A ridden day's fuel is this percent of the row's while a fuel hike (or a conflict overseas) runs (CTL-1004). */
    val fuelHikePercent: Int = 130,
) {
    companion object {
        /**
         * The doc's rows (D-1502): the kariton ₱600, walking pace (20 min), 60 kg, wear 1, the quarry at the walk's 60
         * min; the bicycle as CTL-1001 (₱1,200, 12 min, 30 kg, wear 2, quarry 25 min); the motorcycle (CTL-1004) ₱12,000,
         * 7 min, 40 kg, ₱20 fuel a ridden day, a license, wear 3, quarry 15 min; the tricycle (CTL-1004) ₱18,000 or leased
         * ₱300 a day, 8 min, 150 kg, ₱30 fuel a ridden day, a license, wear 3, quarry 18 min.
         */
        val DEFAULT_TABLE: Map<VehicleKind, VehicleSpec> = mapOf(
            VehicleKind.KARITON to VehicleSpec(
                pricePesos = 600,
                minutesAcross = 20,
                cargoKg = 60,
                wearPerDay = 1,
                quarryMinutes = 60,
            ),
            VehicleKind.BICYCLE to VehicleSpec(
                pricePesos = 1_200,
                minutesAcross = 12,
                cargoKg = 30,
                wearPerDay = 2,
                quarryMinutes = 25,
            ),
            VehicleKind.MOTORCYCLE to VehicleSpec(
                pricePesos = 12_000,
                minutesAcross = 7,
                cargoKg = 40,
                fuelPesosPerDay = 20,
                needsLicense = true,
                wearPerDay = 3,
                quarryMinutes = 15,
            ),
            VehicleKind.TRICYCLE to VehicleSpec(
                pricePesos = 18_000,
                minutesAcross = 8,
                cargoKg = 150,
                fuelPesosPerDay = 30,
                needsLicense = true,
                wearPerDay = 3,
                quarryMinutes = 18,
                leasePesosPerDay = 300,
            ),
        )
    }
}

/** [kind]'s row, or null when it isn't sold. */
fun Tunables.vehicleSpec(kind: VehicleKind): VehicleSpec? = government.town.vehicles.table[kind]

/** [kind]'s price before inflation (0 for a kind not sold). */
fun Tunables.vehiclePrice(kind: VehicleKind): Long = vehicleSpec(kind)?.pricePesos ?: 0L

/** [kind]'s price today, after inflation. */
fun GameState.vehiclePrice(kind: VehicleKind): Long = inflated(tunables.vehiclePrice(kind))

/** Repairing [kind] today: [VehicleTunables.repairPercent] of its price (rounded half up), after inflation. */
fun GameState.vehicleRepairPrice(kind: VehicleKind): Long =
    inflated(roundDiv(tunables.vehiclePrice(kind) * tunables.government.town.vehicles.repairPercent, 100))

/** True when [vehicle] is worn: below [VehicleTunables.wornBelow]. */
fun Tunables.vehicleWorn(vehicle: Vehicle): Boolean = vehicle.condition < government.town.vehicles.wornBelow

/** The vehicle the player is on right now, or null on foot. */
val Player.ridden: Vehicle? get() = riding?.let { vehicles[it] }

/** True while the player is on one of their vehicles. */
val Player.isRiding: Boolean get() = ridden != null

/** What [kind] counts for in net worth and the property value (uninflated): [VehicleTunables.valuePercent] of its price. */
internal fun Tunables.vehicleValue(kind: VehicleKind): Long =
    vehiclePrice(kind) * government.town.vehicles.valuePercent / 100

/** What all of [player]'s own vehicles count for in net worth and the property value (uninflated); a leased one 0. */
internal fun Tunables.vehiclesValue(player: Player): Long =
    player.vehicles.values.filterNot { it.leased }.sumOf { vehicleValue(it.kind) }

/** [Rejection.NeedsLicense] when riding [kind] needs a driver's license (CTL-1004) and [player] has none, else null. */
internal fun Tunables.licenseRefusal(player: Player, kind: VehicleKind): Rejection? =
    Rejection.NeedsLicense(kind).takeIf { vehicleSpec(kind)?.needsLicense == true && player.license == null }

/**
 * Why [Action.BuyVehicle] of [kind] would be refused for [playerId], or null: [Rejection.NotSold] (no row), the
 * Hardware Store closed, [Rejection.AlreadyOwnsVehicle] (one of each kind), not enough cash.
 */
fun GameState.buyVehicleRefusal(playerId: String, kind: VehicleKind): Rejection? {
    val player = player(playerId)
    if (tunables.vehicleSpec(kind) == null) return Rejection.NotSold(kind)
    val price = vehiclePrice(kind)
    return when {
        !tunables.hardwareStoreOpen(player.clock) -> Rejection.HardwareStoreClosed
        player.vehicles[kind]?.leased == true -> Rejection.Leasing(kind)
        kind in player.vehicles -> Rejection.AlreadyOwnsVehicle(kind)
        player.cash < price -> Rejection.NotEnoughCash(needed = price, available = player.cash)
        else -> null
    }
}

/**
 * Why [Action.RepairVehicle] of [kind] would be refused for [playerId], or null: the store closed,
 * [Rejection.NoVehicle] (none of that kind), [Rejection.LeasedVehicle] (the owner repairs a leased one, CTL-1004),
 * [Rejection.NotWorn] (condition already 100), not enough cash.
 */
fun GameState.repairVehicleRefusal(playerId: String, kind: VehicleKind): Rejection? {
    val player = player(playerId)
    val vehicle = player.vehicles[kind]
    return when {
        !tunables.hardwareStoreOpen(player.clock) -> Rejection.HardwareStoreClosed

        vehicle == null -> Rejection.NoVehicle

        vehicle.leased -> Rejection.LeasedVehicle

        vehicle.condition >= 100 -> Rejection.NotWorn

        else -> vehicleRepairPrice(kind).let {
            if (player.cash < it) Rejection.NotEnoughCash(needed = it, available = player.cash) else null
        }
    }
}

/** [Action.BuyVehicle]: the price ([MoneyFlow.VEHICLES]) and an errand at the Hardware Store; a fresh vehicle. */
internal fun GameState.buyVehicle(actor: String, kind: VehicleKind): Outcome {
    buyVehicleRefusal(actor, kind)?.let { return reject(it) }
    val price = vehiclePrice(kind)
    return spend(tunables.errandCost, actor) {
        it.copy(
            cash = it.cash - price,
            vehicles = it.vehicles + (kind to Vehicle(kind)),
        ).flow(MoneyFlow.VEHICLES, -price)
    }
}

/** [Action.RepairVehicle]: [kind] back to 100 for [vehicleRepairPrice] ([MoneyFlow.REPAIRS]), an errand. */
internal fun GameState.repairVehicle(actor: String, kind: VehicleKind): Outcome {
    repairVehicleRefusal(actor, kind)?.let { return reject(it) }
    val vehicle = player(actor).vehicles.getValue(kind)
    val price = vehicleRepairPrice(kind)
    return spend(tunables.errandCost, actor) {
        it.copy(cash = it.cash - price, vehicles = it.vehicles + (kind to vehicle.copy(condition = 100)))
            .flow(MoneyFlow.REPAIRS, -price)
    }
}

/**
 * [Action.RideVehicle]: on [kind] (switching from another), or off with null; no clock or stamina. Getting on marks
 * today ridden ([Vehicle.riddenOn]); [Rejection.NoVehicle] for a kind the player doesn't own, or getting off on foot;
 * [Rejection.NeedsLicense] for a motor vehicle without a driver's license (CTL-1004).
 */
internal fun GameState.rideVehicle(actor: String, kind: VehicleKind?): Outcome {
    val player = player(actor)
    if (kind == null) {
        if (player.riding == null) return reject(Rejection.NoVehicle)
        return Outcome(updatePlayer(actor) { it.copy(riding = null) })
    }
    val vehicle = player.vehicles[kind] ?: return reject(Rejection.NoVehicle)
    tunables.licenseRefusal(player, kind)?.let { return reject(it) }
    return Outcome(
        updatePlayer(actor) {
            it.copy(riding = kind, vehicles = it.vehicles + (kind to vehicle.copy(riddenOn = date.day)))
        },
    )
}

/**
 * A quarry trip's way ([Action.GoToQuarry], [Action.LeaveQuarry]) by [kind]: the minutes (its row's
 * [VehicleSpec.quarryMinutes], or walking pace when it is worn); or [Rejection.NoVehicle] without that kind, or
 * [Rejection.NeedsLicense] for a motor vehicle without a driver's license (CTL-1004).
 */
internal fun GameState.tripBy(player: Player, kind: VehicleKind): Pair<Int, Rejection?> {
    val vehicle = player.vehicles[kind]
    val spec = tunables.vehicleSpec(kind)
    if (vehicle == null || spec == null) return 0 to Rejection.NoVehicle
    tunables.licenseRefusal(player, kind)?.let { return 0 to it }
    val minutes = if (tunables.vehicleWorn(vehicle)) tunables.mining.walkMinutes else spec.quarryMinutes
    return minutes to null
}

/** [Player] with [kind] marked ridden today, for a trip by vehicle (what the player is riding unchanged). */
internal fun Player.markedRidden(kind: VehicleKind, day: Int): Player =
    vehicles[kind]?.let { copy(vehicles = vehicles + (kind to it.copy(riddenOn = day))) } ?: this

/** The kg a quarry trip by [kind] carries: its row's [VehicleSpec.cargoKg] (null: no row). */
internal fun Tunables.tripCargoKg(kind: VehicleKind): Int? = vehicleSpec(kind)?.cargoKg

/**
 * The night's wear (CTL-1001, CTL-1002; run in [NightStep.OVERNIGHT_JOBS]): each vehicle ridden today
 * ([Vehicle.riddenOn] is [day]) loses its row's [VehicleSpec.wearPerDay] condition, never below 0, but a leased one
 * is back at 100 (the owner keeps it up, CTL-1004); and every night the player gets off ([Player.riding] null).
 */
internal fun Player.vehicleOvernight(day: Int, t: Tunables): Player {
    if (vehicles.isEmpty() && riding == null) return this
    val worn = vehicles.mapValues { (kind, v) ->
        val wear = if (v.riddenOn == day) t.vehicleSpec(kind)?.wearPerDay ?: 0 else 0
        v.copy(condition = if (v.leased) 100 else (v.condition - wear).coerceAtLeast(0))
    }
    return copy(vehicles = worn, riding = null)
}

/**
 * Why [Action.LeaseTricycle] would be refused for [playerId], or null (CTL-1004): the Hardware Store closed,
 * [Rejection.Leasing] while one is leased, [Rejection.AlreadyOwnsVehicle] when the player owns a tricycle,
 * [Rejection.NotSold] when the table has no tricycle row with a lease price. Nothing is paid now: the boundary is paid
 * each night.
 */
fun GameState.leaseRefusal(playerId: String): Rejection? {
    val player = player(playerId)
    val kind = VehicleKind.TRICYCLE
    return when {
        tunables.vehicleSpec(kind)?.leasePesosPerDay == null -> Rejection.NotSold(kind)
        !tunables.hardwareStoreOpen(player.clock) -> Rejection.HardwareStoreClosed
        player.lease != null -> Rejection.Leasing(player.lease.kind)
        kind in player.vehicles -> Rejection.AlreadyOwnsVehicle(kind)
        else -> null
    }
}

/** The boundary a night for [kind] leased: its row's [VehicleSpec.leasePesosPerDay] after inflation (0: not leasable). */
fun GameState.leasePrice(kind: VehicleKind): Long = inflated(tunables.vehicleSpec(kind)?.leasePesosPerDay ?: 0L)

/**
 * A ridden day's fuel for [kind] today (CTL-1004): its row's [VehicleSpec.fuelPesosPerDay] after inflation, times
 * [VehicleTunables.fuelHikePercent] (rounded half up) while an event raising the fuel index runs ([raisesFuel]).
 */
fun GameState.fuelPrice(kind: VehicleKind): Long {
    val base = inflated(tunables.vehicleSpec(kind)?.fuelPesosPerDay ?: 0L)
    if (base == 0L || eventsToday.none { it.raisesFuel }) return base
    return roundDiv(base * tunables.government.town.vehicles.fuelHikePercent, 100)
}

/** [player]'s lease ended today ([Player.leaseEnded]), or null (CTL-1004). */
private fun GameState.endedToday(player: Player): LeaseEnded? = player.leaseEnded?.takeIf { it.day == date.day }

/**
 * Tonight's fuel for [player]: [fuelPrice] for each vehicle ridden today ([Vehicle.riddenOn], CTL-1004), and for a
 * lease ended today on a ridden day ([Player.leaseEnded]).
 */
internal fun GameState.fuelTonight(player: Player): Long {
    val ridden = player.vehicles.values.filter { it.riddenOn == date.day }.sumOf { fuelPrice(it.kind) }
    val ended = endedToday(player)?.takeIf { it.ridden && it.kind !in player.vehicles }?.let { fuelPrice(it.kind) }
    return ridden + (ended ?: 0L)
}

/**
 * Tonight's boundary for [player]'s lease ([leasePrice]) (CTL-1004): every night a lease is held, and the night of a
 * day a lease ended ([Player.leaseEnded]); once a night. 0 without either.
 */
internal fun GameState.leaseTonight(player: Player): Long {
    val kind = player.lease?.kind ?: endedToday(player)?.kind ?: return 0L
    return leasePrice(kind)
}

/** [Action.LeaseTricycle]: a leased tricycle in [Player.vehicles] and [Player.lease], an errand at the Hardware Store. */
internal fun GameState.leaseTricycle(actor: String): Outcome {
    leaseRefusal(actor)?.let { return reject(it) }
    val kind = VehicleKind.TRICYCLE
    val today = date.day
    // Leased again the day a lease ended: the same day, charged once (its ridden day keeps its fuel once too).
    val ended = player(actor).leaseEnded?.takeIf { it.day == today && it.kind == kind }
    return spend(tunables.errandCost, actor) {
        it.copy(
            vehicles =
                it.vehicles + (kind to Vehicle(kind, riddenOn = today.takeIf { ended?.ridden == true }, leased = true)),
            lease = Lease(kind, since = today),
            leaseEnded = it.leaseEnded.takeIf { ended == null },
        )
    }
}

/**
 * [Action.EndLease]: the leased vehicle goes back to its owner (off it first when riding it); no clock. Today is still
 * paid tonight: the boundary, and the fuel when it was ridden ([Player.leaseEnded]). [Rejection.NotLeasing] without a
 * lease.
 */
internal fun GameState.endLease(actor: String): Outcome {
    val lease = player(actor).lease ?: return reject(Rejection.NotLeasing)
    val today = date.day
    return Outcome(
        updatePlayer(actor) {
            it.copy(
                vehicles = it.vehicles - lease.kind,
                lease = null,
                leaseEnded = LeaseEnded(lease.kind, today, ridden = it.vehicles[lease.kind]?.riddenOn == today),
                riding = it.riding.takeUnless { r -> r == lease.kind },
            )
        },
    )
}
