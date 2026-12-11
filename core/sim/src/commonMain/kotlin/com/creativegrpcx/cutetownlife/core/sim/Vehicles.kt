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

    /** A motorcycle (CTL-1004: its row, fuel and the license). */
    MOTORCYCLE,

    /** A tricycle (CTL-1004: its row, fuel, the license and the lease). */
    TRICYCLE,
}

/**
 * A vehicle as a player holds it ([Player.vehicles], CTL-1001, CTL-1002): its [kind], its [condition] 0..100 and the day
 * ([GameDate.day]) it was last [riddenOn] (null: never; wear comes the night after a ridden day). Which one the player
 * is on is [Player.riding].
 */
@Serializable
data class Vehicle(val kind: VehicleKind, val condition: Int = 100, val riddenOn: Int? = null)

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
) {
    companion object {
        /**
         * The doc's rows (D-1502): the kariton ₱600, walking pace (20 min), 60 kg, wear 1, the quarry at the walk's 60
         * min; the bicycle as CTL-1001 (₱1,200, 12 min, 30 kg, wear 2, quarry 25 min). The motorcycle and the tricycle
         * come in CTL-1004.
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

/** What all of [player]'s vehicles count for in net worth and the property value (uninflated). */
internal fun Tunables.vehiclesValue(player: Player): Long = player.vehicles.keys.sumOf { vehicleValue(it) }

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
        kind in player.vehicles -> Rejection.AlreadyOwnsVehicle(kind)
        player.cash < price -> Rejection.NotEnoughCash(needed = price, available = player.cash)
        else -> null
    }
}

/**
 * Why [Action.RepairVehicle] of [kind] would be refused for [playerId], or null: the store closed,
 * [Rejection.NoVehicle] (none of that kind), [Rejection.NotWorn] (condition already 100), not enough cash.
 */
fun GameState.repairVehicleRefusal(playerId: String, kind: VehicleKind): Rejection? {
    val player = player(playerId)
    val vehicle = player.vehicles[kind]
    return when {
        !tunables.hardwareStoreOpen(player.clock) -> Rejection.HardwareStoreClosed

        vehicle == null -> Rejection.NoVehicle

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
 * today ridden ([Vehicle.riddenOn]); [Rejection.NoVehicle] for a kind the player doesn't own, or getting off on foot.
 */
internal fun GameState.rideVehicle(actor: String, kind: VehicleKind?): Outcome {
    val player = player(actor)
    if (kind == null) {
        if (player.riding == null) return reject(Rejection.NoVehicle)
        return Outcome(updatePlayer(actor) { it.copy(riding = null) })
    }
    val vehicle = player.vehicles[kind] ?: return reject(Rejection.NoVehicle)
    return Outcome(
        updatePlayer(actor) {
            it.copy(riding = kind, vehicles = it.vehicles + (kind to vehicle.copy(riddenOn = date.day)))
        },
    )
}

/**
 * A quarry trip's way ([Action.GoToQuarry], [Action.LeaveQuarry]) by [kind]: the minutes (its row's
 * [VehicleSpec.quarryMinutes], or walking pace when it is worn); or [Rejection.NoVehicle] without that kind.
 */
internal fun GameState.tripBy(player: Player, kind: VehicleKind): Pair<Int, Rejection?> {
    val vehicle = player.vehicles[kind]
    val spec = tunables.vehicleSpec(kind)
    if (vehicle == null || spec == null) return 0 to Rejection.NoVehicle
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
 * ([Vehicle.riddenOn] is [day]) loses its row's [VehicleSpec.wearPerDay] condition, never below 0; and every night the
 * player gets off ([Player.riding] null).
 */
internal fun Player.vehicleOvernight(day: Int, t: Tunables): Player {
    if (vehicles.isEmpty() && riding == null) return this
    val worn = vehicles.mapValues { (kind, v) ->
        val wear = if (v.riddenOn == day) t.vehicleSpec(kind)?.wearPerDay ?: 0 else 0
        v.copy(condition = (v.condition - wear).coerceAtLeast(0))
    }
    return copy(vehicles = worn, riding = null)
}
