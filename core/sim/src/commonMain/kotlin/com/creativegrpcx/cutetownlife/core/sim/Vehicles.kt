package com.creativegrpcx.cutetownlife.core.sim

import kotlinx.serialization.Serializable

/** What a player can ride (CTL-1001, D-1502): the bicycle for now; more kinds come in sprint 26. */
@Serializable
enum class VehicleKind {
    /** A bicycle from the Hardware Store: quicker trips, a bigger carry, wear on the days it is ridden. */
    BICYCLE,
}

/**
 * A vehicle as a player holds it ([Player.vehicle], CTL-1001): its [kind], its [condition] 0..100, the day
 * ([GameDate.day]) it was last [riddenOn] (null: never; wear comes the night after a ridden day) and whether the
 * player is [riding] it right now (cleared every night: the player wakes at home).
 */
@Serializable
data class Vehicle(
    val kind: VehicleKind,
    val condition: Int = 100,
    val riddenOn: Int? = null,
    val riding: Boolean = false,
)

/**
 * The vehicles' numbers (CTL-1001, D-1502), nested at [TownTunables.vehicles] since Tunables' constructor has no slot
 * left.
 */
@Serializable
data class VehicleTunables(
    /** The bicycle's price at the Hardware Store (before inflation). */
    val bicyclePrice: Long = 1_200,
    /** Condition lost the night after a day the bicycle was ridden. */
    val bicycleWearPerDay: Int = 2,
    /** Minutes a quarry trip takes by bicycle, each way, free of fare (a worn bicycle takes the walking time). */
    val bicycleQuarryMinutes: Int = 25,
    /** A repair costs this percent of the price (rounded half up, then inflated). */
    val repairPercent: Int = 10,
    /** A vehicle below this condition is worn: it goes at walking pace. */
    val wornBelow: Int = 50,
    /** A vehicle counts for this percent of its price in net worth and the property value. */
    val valuePercent: Int = 50,
    /** Minutes to cross the village on foot (for the screen's travel times). */
    val footCrossMinutes: Int = 20,
    /** Minutes to cross the village by bicycle. */
    val bicycleCrossMinutes: Int = 12,
    /** The kg a bicycle lets a rider carry on a quarry trip. */
    val bicycleCargoKg: Int = 30,
    /** Tiles crossed on foot for one [Action.Walk] minute-step (the screen's walking cost). */
    val footTilesPerWalk: Int = 6,
    /** Tiles crossed by bicycle for one walking step. */
    val bicycleTilesPerWalk: Int = 10,
)

/** [kind]'s price before inflation. */
fun Tunables.vehiclePrice(kind: VehicleKind): Long = when (kind) {
    VehicleKind.BICYCLE -> government.town.vehicles.bicyclePrice
}

/** [kind]'s price today, after inflation. */
fun GameState.vehiclePrice(kind: VehicleKind): Long = inflated(tunables.vehiclePrice(kind))

/** Repairing [kind] today: [VehicleTunables.repairPercent] of its price (rounded half up), after inflation. */
fun GameState.vehicleRepairPrice(kind: VehicleKind): Long =
    inflated(roundDiv(tunables.vehiclePrice(kind) * tunables.government.town.vehicles.repairPercent, 100))

/** True when [vehicle] is worn: below [VehicleTunables.wornBelow]. */
fun Tunables.vehicleWorn(vehicle: Vehicle): Boolean = vehicle.condition < government.town.vehicles.wornBelow

/** True while the player is on their vehicle. */
val Player.riding: Boolean get() = vehicle?.riding == true

/** What [kind] counts for in net worth and the property value (uninflated): [VehicleTunables.valuePercent] of its price. */
internal fun Tunables.vehicleValue(kind: VehicleKind): Long =
    vehiclePrice(kind) * government.town.vehicles.valuePercent / 100

/**
 * Why [Action.BuyVehicle] of [kind] would be refused for [playerId], or null: the Hardware Store closed,
 * [Rejection.AlreadyOwnsVehicle] (one vehicle a player for now), not enough cash.
 */
fun GameState.buyVehicleRefusal(playerId: String, kind: VehicleKind): Rejection? {
    val player = player(playerId)
    val price = vehiclePrice(kind)
    return when {
        !tunables.hardwareStoreOpen(player.clock) -> Rejection.HardwareStoreClosed
        player.vehicle != null -> Rejection.AlreadyOwnsVehicle(player.vehicle.kind)
        player.cash < price -> Rejection.NotEnoughCash(needed = price, available = player.cash)
        else -> null
    }
}

/**
 * Why [Action.RepairVehicle] would be refused for [playerId], or null: the store closed, [Rejection.NoVehicle],
 * [Rejection.NotWorn] (condition already 100), not enough cash.
 */
fun GameState.repairVehicleRefusal(playerId: String): Rejection? {
    val player = player(playerId)
    val vehicle = player.vehicle
    return when {
        !tunables.hardwareStoreOpen(player.clock) -> Rejection.HardwareStoreClosed

        vehicle == null -> Rejection.NoVehicle

        vehicle.condition >= 100 -> Rejection.NotWorn

        else -> vehicleRepairPrice(vehicle.kind).let {
            if (player.cash < it) Rejection.NotEnoughCash(needed = it, available = player.cash) else null
        }
    }
}

/** [Action.BuyVehicle]: the price ([MoneyFlow.VEHICLES]) and an errand at the Hardware Store; a fresh vehicle. */
internal fun GameState.buyVehicle(actor: String, kind: VehicleKind): Outcome {
    buyVehicleRefusal(actor, kind)?.let { return reject(it) }
    val price = vehiclePrice(kind)
    return spend(tunables.errandCost, actor) {
        it.copy(cash = it.cash - price, vehicle = Vehicle(kind)).flow(MoneyFlow.VEHICLES, -price)
    }
}

/** [Action.RepairVehicle]: back to 100 for [vehicleRepairPrice] ([MoneyFlow.REPAIRS]), an errand. */
internal fun GameState.repairVehicle(actor: String): Outcome {
    repairVehicleRefusal(actor)?.let { return reject(it) }
    val vehicle = player(actor).vehicle!!
    val price = vehicleRepairPrice(vehicle.kind)
    return spend(tunables.errandCost, actor) {
        it.copy(cash = it.cash - price, vehicle = vehicle.copy(condition = 100)).flow(MoneyFlow.REPAIRS, -price)
    }
}

/** [Action.RideVehicle]: on or off, no clock or stamina. Getting on marks today ridden ([Vehicle.riddenOn]). */
internal fun GameState.rideVehicle(actor: String, on: Boolean): Outcome {
    val vehicle = player(actor).vehicle ?: return reject(Rejection.NoVehicle)
    return Outcome(
        updatePlayer(actor) {
            it.copy(
                vehicle = if (on) vehicle.copy(riding = true, riddenOn = date.day) else vehicle.copy(riding = false),
            )
        },
    )
}

/**
 * A quarry trip's way ([Action.GoToQuarry], [Action.LeaveQuarry]) by [kind]: the minutes (the bicycle's, or walking
 * pace when it is worn) and today marked ridden; or [Rejection.NoVehicle] without that kind.
 */
internal fun GameState.tripBy(player: Player, kind: VehicleKind): Pair<Int, Rejection?> {
    val vehicle = player.vehicle
    if (vehicle == null || vehicle.kind != kind) return 0 to Rejection.NoVehicle
    val minutes = if (tunables.vehicleWorn(vehicle)) {
        tunables.mining.walkMinutes
    } else {
        tunables.government.town.vehicles.bicycleQuarryMinutes
    }
    return minutes to null
}

/** [Player] with today marked ridden, for a trip by vehicle (riding unchanged). */
internal fun Player.ridden(day: Int): Player = copy(vehicle = vehicle?.copy(riddenOn = day))

/**
 * The night's wear (CTL-1001, run in [NightStep.OVERNIGHT_JOBS]): a vehicle ridden today ([Vehicle.riddenOn] is
 * [day]) loses [VehicleTunables.bicycleWearPerDay] condition, never below 0; and every night [Vehicle.riding] ends.
 */
internal fun Player.vehicleOvernight(day: Int, t: Tunables): Player {
    val v = vehicle ?: return this
    val wear = if (v.riddenOn == day) t.government.town.vehicles.bicycleWearPerDay else 0
    return copy(vehicle = v.copy(condition = (v.condition - wear).coerceAtLeast(0), riding = false))
}
